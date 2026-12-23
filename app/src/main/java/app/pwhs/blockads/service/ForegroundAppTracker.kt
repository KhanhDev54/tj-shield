package app.pwhs.blockads.service

/** A change in what is on screen, as Android's usage events report it. */
data class ScreenEvent(
    val type: Type,
    val timestamp: Long,
    val packageName: String = "",
    val className: String = "",
) {
    enum class Type { RESUMED, PAUSED, STOPPED, DEVICE_STARTUP }
}

/**
 * Tells when each app was last on screen, by replaying usage events.
 * [queryEvents] returns null when the events can't be read.
 */
class ForegroundAppTracker(
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val queryEvents: (fromMs: Long, toMs: Long) -> List<ScreenEvent>?,
) {
    companion object {
        private const val FIRST_LOOKBACK_MS = 24 * 60 * 60 * 1000L

        // Events can be stored slightly late; replaying a few again gives the same state.
        private const val OVERLAP_MS = 2_000L
        private const val MIN_REFRESH_INTERVAL_MS = 500L
    }

    // package -> activity class -> true while resumed, false once paused
    private val openActivities = HashMap<String, HashMap<String, Boolean>>()
    private val leftAt = HashMap<String, Long>()
    private var lastQueryMs: Long? = null
    private var hasEvents = false

    /**
     * How long [packageName] has been off screen: 0 while it is on screen, or
     * null when that is unknown.
     */
    @Synchronized
    fun timeOffScreenMs(packageName: String): Long? {
        val now = nowMs()
        if (!refresh(now)) return null
        if (openActivities.containsKey(packageName)) return 0L
        val left = leftAt[packageName] ?: return Long.MAX_VALUE
        return (now - left).coerceAtLeast(0L)
    }

    private fun refresh(now: Long): Boolean {
        val last = lastQueryMs
        if (last != null && now - last in 0 until MIN_REFRESH_INTERVAL_MS) return hasEvents
        val from = if (last == null) now - FIRST_LOOKBACK_MS else minOf(last, now) - OVERLAP_MS
        val events = queryEvents(from, now) ?: return false
        if (events.isNotEmpty()) hasEvents = true
        // Before the first event the lookback window stays open.
        if (hasEvents) lastQueryMs = now
        events.forEach(::apply)
        return hasEvents
    }

    private fun apply(event: ScreenEvent) {
        val pkg = event.packageName
        when (event.type) {
            ScreenEvent.Type.RESUMED -> openActivities.getOrPut(pkg) { HashMap() }[event.className] = true
            ScreenEvent.Type.PAUSED -> openActivities[pkg]?.computeIfPresent(event.className) { _, _ -> false }
            ScreenEvent.Type.STOPPED -> onStopped(event)
            ScreenEvent.Type.DEVICE_STARTUP -> {
                openActivities.keys.forEach { leftAt[it] = event.timestamp }
                openActivities.clear()
            }
        }
    }

    private fun onStopped(event: ScreenEvent) {
        val activities = openActivities[event.packageName] ?: return
        // Still resumed: a new instance of the same screen started before the old one stopped.
        if (activities[event.className] != false) return
        activities.remove(event.className)
        if (activities.isEmpty()) {
            openActivities.remove(event.packageName)
            leftAt[event.packageName] = event.timestamp
        }
    }
}
