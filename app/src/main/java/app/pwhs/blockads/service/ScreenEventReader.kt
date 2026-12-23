package app.pwhs.blockads.service

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import app.pwhs.blockads.ui.appmanagement.data.AppDataUsageProvider
import timber.log.Timber

/** Reads [ScreenEvent]s from Android. Needs the Usage access permission. */
class ScreenEventReader(private val context: Context) {

    /** Events in the time range, oldest first, or null when they can't be read. */
    fun read(fromMs: Long, toMs: Long): List<ScreenEvent>? {
        if (!AppDataUsageProvider.hasUsageStatsPermission(context)) return null
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        return try {
            manager.queryEvents(fromMs, toMs)?.let(::toScreenEvents)
        } catch (e: Exception) {
            Timber.w(e, "Could not read usage events")
            null
        }
    }

    private fun toScreenEvents(events: UsageEvents): List<ScreenEvent> = buildList {
        val event = UsageEvents.Event()
        while (events.getNextEvent(event)) {
            screenEventTypes(event.eventType).forEach { type ->
                add(ScreenEvent(type, event.timeStamp, event.packageName.orEmpty(), event.className.orEmpty()))
            }
        }
    }

    companion object {
        // Compile-time copies of UsageEvents.Event constants added in Android 10.
        private const val ACTIVITY_STOPPED = 23
        private const val DEVICE_STARTUP = 27

        @Suppress("DEPRECATION")
        internal fun screenEventTypes(
            eventType: Int,
            sdk: Int = Build.VERSION.SDK_INT,
        ): List<ScreenEvent.Type> = when (eventType) {
            // Same values as ACTIVITY_RESUMED and ACTIVITY_PAUSED on Android 10+.
            UsageEvents.Event.MOVE_TO_FOREGROUND -> listOf(ScreenEvent.Type.RESUMED)
            UsageEvents.Event.MOVE_TO_BACKGROUND ->
                // Before Android 10 there is no "stopped" event, so a pause means the app left.
                if (sdk >= Build.VERSION_CODES.Q) listOf(ScreenEvent.Type.PAUSED)
                else listOf(ScreenEvent.Type.PAUSED, ScreenEvent.Type.STOPPED)
            ACTIVITY_STOPPED -> listOf(ScreenEvent.Type.STOPPED)
            DEVICE_STARTUP -> listOf(ScreenEvent.Type.DEVICE_STARTUP)
            else -> emptyList()
        }
    }
}
