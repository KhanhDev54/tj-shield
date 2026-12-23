package app.pwhs.blockads.data.repository

import android.content.pm.ApplicationInfo
import app.pwhs.blockads.data.datastore.prefs.GameModePreferences
import app.pwhs.blockads.data.datastore.prefs.newPreferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GameModeStateTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `nothing is a game while game mode is off`() {
        val state = GameModeState()
        state.update(enabled = false, gamePackages = setOf("com.game"))
        assertFalse(state.isGameApp("com.game"))
    }

    @Test
    fun `only chosen packages are games when game mode is on`() {
        val state = GameModeState()
        state.update(enabled = true, gamePackages = setOf("com.game"))
        assertTrue(state.isGameApp("com.game"))
        assertFalse(state.isGameApp("com.browser"))
        assertFalse(state.isGameApp(""))
    }

    @Test
    fun `the background cut needs both game mode and its own switch`() {
        val state = GameModeState()
        assertFalse(state.backgroundCutActive.value)
        state.update(enabled = true, gamePackages = setOf("com.game"))
        assertFalse(state.backgroundCutActive.value)
        state.update(enabled = true, gamePackages = setOf("com.game"), blockBackgroundNetwork = true)
        assertTrue(state.backgroundCutActive.value)
        state.update(enabled = false, gamePackages = setOf("com.game"), blockBackgroundNetwork = true)
        assertFalse(state.backgroundCutActive.value)
    }

    @Test
    fun `unblock lasts for the given time and relock ends it`() {
        var now = 1_000L
        val state = GameModeState(nowMs = { now })

        assertEquals(121_000L, state.unblock("com.game", 120_000L))
        assertTrue(state.isUnblocked("com.game"))
        assertFalse(state.isUnblocked("com.other"))

        now = 120_999L
        assertTrue(state.isUnblocked("com.game"))
        now = 121_000L
        assertFalse(state.isUnblocked("com.game"))
        assertEquals(null, state.unblockedUntil("com.game"))

        state.unblock("com.game", 120_000L)
        state.relock("com.game")
        assertFalse(state.isUnblocked("com.game"))
    }

    @Test
    fun `turning game mode off or removing the game ends a running unblock`() {
        val state = GameModeState(nowMs = { 1_000L })
        state.update(enabled = true, gamePackages = setOf("com.game", "com.other"))
        state.unblock("com.game", 120_000L)
        state.unblock("com.other", 120_000L)

        state.update(enabled = true, gamePackages = setOf("com.other"))
        assertFalse(state.isUnblocked("com.game"))
        assertTrue(state.isUnblocked("com.other"))

        state.update(enabled = false, gamePackages = setOf("com.other"))
        assertFalse(state.isUnblocked("com.other"))
    }

    @Test
    fun `bind uses detected games until the user picks a list`() = runBlocking {
        val prefs = GameModePreferences(tempFolder.newPreferencesDataStore())
        val detector = GameAppDetector {
            listOf(ApplicationInfo().apply {
                packageName = "com.detected.game"
                category = ApplicationInfo.CATEGORY_GAME
            })
        }
        val state = GameModeState()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            state.bind(scope, prefs, detector)

            prefs.setEnabled(true)
            awaitUntil { state.isGameApp("com.detected.game") }

            prefs.setSelectedPackages(setOf("com.picked.game"))
            awaitUntil { state.isGameApp("com.picked.game") }
            assertFalse(state.isGameApp("com.detected.game"))

            prefs.setEnabled(false)
            awaitUntil { !state.enabled }
            assertEquals(setOf("com.picked.game"), state.gamePackages)
            assertFalse(state.isGameApp("com.picked.game"))
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `a game installed later is picked up when packages change`() = runBlocking {
        val prefs = GameModePreferences(tempFolder.newPreferencesDataStore())
        val installed = mutableListOf("com.first.game")
        val detector = GameAppDetector {
            installed.toList().map { pkg ->
                ApplicationInfo().apply {
                    packageName = pkg
                    category = ApplicationInfo.CATEGORY_GAME
                }
            }
        }
        // A counter, so a change is not lost if it lands before collection starts.
        val changes = MutableStateFlow(0)
        val state = GameModeState()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            state.bind(scope, prefs, detector, changes.map { })
            prefs.setEnabled(true)
            awaitUntil { state.isGameApp("com.first.game") }
            assertFalse(state.isGameApp("com.new.game"))

            installed += "com.new.game"
            changes.value++
            awaitUntil { state.isGameApp("com.new.game") }

            // A list the user picked is kept as is.
            prefs.setSelectedPackages(setOf("com.first.game"))
            awaitUntil { !state.isGameApp("com.new.game") }
            installed += "com.third.game"
            changes.value++
            delay(200)
            assertEquals(setOf("com.first.game"), state.gamePackages)
        } finally {
            scope.cancel()
        }
    }

    private suspend fun awaitUntil(condition: () -> Boolean) {
        withTimeout(5_000) {
            while (!condition()) delay(10)
        }
    }
}
