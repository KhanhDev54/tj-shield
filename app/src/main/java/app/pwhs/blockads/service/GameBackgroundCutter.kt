package app.pwhs.blockads.service

import app.pwhs.blockads.data.repository.GameModeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Decides when a game in Game Mode must be offline because it is not on
 * screen. When that can't be known, the game keeps its network.
 *
 * [onVerdictChanged] runs when a game's earlier verdicts are out of date, so
 * the tunnel can drop them and close connections that are still open.
 */
class GameBackgroundCutter(
    private val scope: CoroutineScope,
    private val state: GameModeState,
    private val timeOffScreenMs: (packageName: String) -> Long?,
    private val onVerdictChanged: () -> Unit,
) {
    companion object {
        /** Time to answer a message or pay in another app before the game goes offline. */
        const val GRACE_MS = 60_000L
        const val WATCH_INTERVAL_MS = 10_000L
    }

    private val cutGames: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val watchedGames: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Called for every new connection and DNS query, so other apps must return at once. */
    fun isCut(packageName: String): Boolean {
        if (!appliesTo(packageName)) return false
        val offScreenMs = timeOffScreenMs(packageName) ?: return false
        if (mustCut(packageName, offScreenMs)) {
            cutGames += packageName
            return true
        }
        if (cutGames.remove(packageName)) scope.launch { onVerdictChanged() }
        watch(packageName)
        return false
    }

    private fun appliesTo(packageName: String) =
        state.backgroundCutActive.value && state.isGameApp(packageName)

    private fun mustCut(packageName: String, offScreenMs: Long) =
        offScreenMs >= GRACE_MS && !state.isUnblocked(packageName)

    // Runs only while a game is online, so nothing polls when no game is in use.
    private fun watch(packageName: String) {
        if (!watchedGames.add(packageName)) return
        scope.launch {
            try {
                while (appliesTo(packageName)) {
                    delay(WATCH_INTERVAL_MS)
                    val offScreenMs = timeOffScreenMs(packageName) ?: break
                    if (mustCut(packageName, offScreenMs)) break
                }
            } finally {
                watchedGames.remove(packageName)
            }
            onVerdictChanged()
        }
    }
}
