package app.pwhs.blockads.service

import app.pwhs.blockads.service.ScreenEvent.Type.DEVICE_STARTUP
import app.pwhs.blockads.service.ScreenEvent.Type.PAUSED
import app.pwhs.blockads.service.ScreenEvent.Type.RESUMED
import app.pwhs.blockads.service.ScreenEvent.Type.STOPPED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ForegroundAppTrackerTest {

    private var now = 100_000_000L
    private val events = mutableListOf<ScreenEvent>()
    private var readable = true
    private var queries = 0

    private val tracker = ForegroundAppTracker({ now }) { from, to ->
        queries++
        if (readable) events.filter { it.timestamp in from..to } else null
    }

    private fun event(type: ScreenEvent.Type, pkg: String = GAME, cls: String = "Main") {
        now += 1_000
        events += ScreenEvent(type, now, pkg, cls)
    }

    @Test
    fun `a game is on screen until its activity stops`() {
        event(RESUMED)
        assertEquals(0L, tracker.timeOffScreenMs(GAME))
        // Paused but still visible, e.g. under a payment sheet of another app.
        event(PAUSED)
        event(RESUMED, "com.android.vending")
        assertEquals(0L, tracker.timeOffScreenMs(GAME))
        event(STOPPED)
        now += 5_000
        assertEquals(5_000L, tracker.timeOffScreenMs(GAME))
        event(RESUMED)
        assertEquals(0L, tracker.timeOffScreenMs(GAME))
    }

    @Test
    fun `moving between screens of one game keeps it on screen`() {
        event(RESUMED, cls = "Menu")
        event(PAUSED, cls = "Menu")
        event(RESUMED, cls = "Level")
        event(STOPPED, cls = "Menu")
        assertEquals(0L, tracker.timeOffScreenMs(GAME))
    }

    @Test
    fun `a screen reopened before its old copy stops stays on screen`() {
        event(RESUMED)
        event(PAUSED)
        event(RESUMED)
        event(STOPPED)
        assertEquals(0L, tracker.timeOffScreenMs(GAME))
        event(PAUSED)
        event(STOPPED)
        now += 1_000
        assertEquals(1_000L, tracker.timeOffScreenMs(GAME))
    }

    @Test
    fun `a restart of the phone closes every app`() {
        event(RESUMED)
        event(DEVICE_STARTUP, pkg = "android")
        now += 3_000
        assertEquals(3_000L, tracker.timeOffScreenMs(GAME))
    }

    @Test
    fun `an app that never came up is long gone`() {
        event(RESUMED, "com.other")
        assertEquals(Long.MAX_VALUE, tracker.timeOffScreenMs(GAME))
    }

    @Test
    fun `unknown while events can not be read or none exist`() {
        assertNull(tracker.timeOffScreenMs(GAME))
        event(RESUMED)
        readable = false
        now += 1_000
        assertNull(tracker.timeOffScreenMs(GAME))
        readable = true
        assertEquals(0L, tracker.timeOffScreenMs(GAME))
    }

    @Test
    fun `a burst of connections reads the events once`() {
        event(RESUMED)
        repeat(50) { tracker.timeOffScreenMs(GAME) }
        assertEquals(1, queries)
    }

    private companion object {
        const val GAME = "com.game"
    }
}
