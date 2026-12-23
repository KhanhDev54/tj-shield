package app.pwhs.blockads.service

import android.app.usage.UsageEvents
import app.pwhs.blockads.service.ScreenEvent.Type.DEVICE_STARTUP
import app.pwhs.blockads.service.ScreenEvent.Type.PAUSED
import app.pwhs.blockads.service.ScreenEvent.Type.RESUMED
import app.pwhs.blockads.service.ScreenEvent.Type.STOPPED
import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenEventReaderTest {

    @Test
    fun `android 10 and later report stops separately`() {
        assertEquals(listOf(RESUMED), types(UsageEvents.Event.ACTIVITY_RESUMED, sdk = 29))
        assertEquals(listOf(PAUSED), types(UsageEvents.Event.ACTIVITY_PAUSED, sdk = 29))
        assertEquals(listOf(STOPPED), types(UsageEvents.Event.ACTIVITY_STOPPED, sdk = 29))
        assertEquals(listOf(DEVICE_STARTUP), types(UsageEvents.Event.DEVICE_STARTUP, sdk = 29))
        assertEquals(emptyList<ScreenEvent.Type>(), types(UsageEvents.Event.CONFIGURATION_CHANGE, sdk = 29))
    }

    @Test
    fun `before android 10 a pause means the app left`() {
        assertEquals(listOf(PAUSED, STOPPED), types(UsageEvents.Event.ACTIVITY_PAUSED, sdk = 28))
    }

    private fun types(eventType: Int, sdk: Int) = ScreenEventReader.screenEventTypes(eventType, sdk)
}
