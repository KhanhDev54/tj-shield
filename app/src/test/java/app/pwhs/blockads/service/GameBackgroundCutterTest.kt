package app.pwhs.blockads.service

import app.pwhs.blockads.data.repository.GameModeState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GameBackgroundCutterTest {

    private val state = GameModeState().apply { turnOn() }
    private var offScreenMs: Long? = 0L
    private var lookups = 0
    private var changes = 0

    private fun GameModeState.turnOn(cut: Boolean = true) =
        update(enabled = true, gamePackages = setOf(GAME), blockBackgroundNetwork = cut)

    private fun TestScope.newCutter() = GameBackgroundCutter(
        scope = this,
        state = state,
        timeOffScreenMs = { lookups++; offScreenMs },
        onVerdictChanged = { changes++ },
    )

    @Test
    fun `a game is cut only after the grace time off screen`() = runTest {
        val cutter = newCutter()
        assertFalse(cutter.isCut(GAME))
        offScreenMs = GameBackgroundCutter.GRACE_MS - 1
        assertFalse(cutter.isCut(GAME))
        offScreenMs = GameBackgroundCutter.GRACE_MS
        assertTrue(cutter.isCut(GAME))
    }

    @Test
    fun `other apps and a switched off feature never look at the screen`() = runTest {
        offScreenMs = Long.MAX_VALUE
        val cutter = newCutter()
        assertFalse(cutter.isCut("com.browser"))
        state.turnOn(cut = false)
        assertFalse(cutter.isCut(GAME))
        assertEquals(0, lookups)
    }

    @Test
    fun `a game keeps its network when the screen state is unknown`() = runTest {
        offScreenMs = null
        assertFalse(newCutter().isCut(GAME))
        runCurrent()
        assertEquals(0, changes)
    }

    @Test
    fun `leaving a game drops its open connections without a new request`() = runTest {
        newCutter().isCut(GAME)
        advanceTimeBy(5 * GameBackgroundCutter.WATCH_INTERVAL_MS)
        assertEquals(0, changes)

        offScreenMs = GameBackgroundCutter.GRACE_MS
        advanceTimeBy(GameBackgroundCutter.WATCH_INTERVAL_MS + 1)
        assertEquals(1, changes)

        val before = lookups
        advanceTimeBy(100 * GameBackgroundCutter.WATCH_INTERVAL_MS)
        assertEquals("the watch must end once the game is cut", before, lookups)
    }

    @Test
    fun `coming back to a game drops the old verdicts once`() = runTest {
        val cutter = newCutter()
        offScreenMs = Long.MAX_VALUE
        assertTrue(cutter.isCut(GAME))
        offScreenMs = 0L
        repeat(3) { assertFalse(cutter.isCut(GAME)) }
        runCurrent()
        assertEquals(1, changes)
        state.turnOn(cut = false) // ends the watch
    }

    @Test
    fun `a temporary unblock also works in the background`() = runTest {
        offScreenMs = Long.MAX_VALUE
        val cutter = newCutter()
        state.unblock(GAME, 60_000L)
        assertFalse(cutter.isCut(GAME))
        state.relock(GAME)
        assertTrue(cutter.isCut(GAME))
    }

    private companion object {
        const val GAME = "com.game"
    }
}
