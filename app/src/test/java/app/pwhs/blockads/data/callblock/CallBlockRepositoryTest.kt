package app.pwhs.blockads.data.callblock

import app.pwhs.blockads.data.datastore.prefs.CallBlockPreferences
import app.pwhs.blockads.data.datastore.prefs.newPreferencesDataStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CallBlockRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val dao = FakeCallBlockDao()
    private lateinit var prefs: CallBlockPreferences
    private lateinit var repository: CallBlockRepository

    @Before
    fun setUp() {
        prefs = CallBlockPreferences(tempFolder.newPreferencesDataStore())
        repository = CallBlockRepository(dao, prefs)
    }

    @Test
    fun `adding a rule stores its canonical form`() = runBlocking {
        repository.addRule("+8424*", CallRuleAction.BLOCK).getOrThrow()

        assertEquals(listOf("024*" to CallRuleType.PREFIX), dao.rulesState.value.map { it.pattern to it.type })
    }

    @Test
    fun `adding the same rule twice keeps one copy`() = runBlocking {
        repository.addRule("024*", CallRuleAction.BLOCK).getOrThrow()
        assertTrue(repository.addRule("+8424*", CallRuleAction.BLOCK).isSuccess)

        assertEquals(1, dao.rulesState.value.size)
    }

    @Test
    fun `invalid rule is not stored`() = runBlocking {
        val result = repository.addRule("09*", CallRuleAction.BLOCK)

        assertEquals(CallRuleError.TOO_FEW_FIXED_DIGITS, (result.exceptionOrNull() as InvalidCallRuleException).error)
        assertTrue(dao.rulesState.value.isEmpty())
    }

    @Test
    fun `always allow lets a number through a block rule`() = runBlocking {
        repository.addRule("024*", CallRuleAction.BLOCK)
        assertEquals(CallBlockDecision.Block(CallBlockReason.RULE, "024*"), repository.decide("02411112222", isContact = false))

        repository.alwaysAllow("02411112222")

        assertEquals(CallBlockDecision.Allow, repository.decide("02411112222", isContact = false))
    }

    @Test
    fun `switched off blocking decides nothing`() = runBlocking {
        repository.addRule("024*", CallRuleAction.BLOCK)
        prefs.setEnabled(false)

        assertNull(repository.decide("02411112222", isContact = false))
    }

    @Test
    fun `unknown number blocking follows the preference`() = runBlocking {
        assertEquals(CallBlockDecision.Allow, repository.decide("0981234567", isContact = false))
        prefs.setBlockUnknownNumbers(true)

        assertEquals(
            CallBlockDecision.Block(CallBlockReason.UNKNOWN_NUMBER),
            repository.decide("0981234567", isContact = false),
        )
    }

    @Test
    fun `blocked call log keeps only the newest entries`() = runBlocking {
        val block = CallBlockDecision.Block(CallBlockReason.UNKNOWN_NUMBER)
        repeat(CallBlockRepository.LOG_KEPT + 5) { repository.recordBlocked("09000000$it", block) }

        assertEquals(CallBlockRepository.LOG_KEPT, dao.callsState.value.size)
    }
}
