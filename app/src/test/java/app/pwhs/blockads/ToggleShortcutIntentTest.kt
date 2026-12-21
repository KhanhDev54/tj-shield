package app.pwhs.blockads

import android.content.ComponentName
import android.content.Intent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ToggleShortcutIntentTest {

    private fun intent(className: String?, action: String? = MainActivity.ACTION_TOGGLE_SHORTCUT) =
        Intent(action).apply { className?.let { component = ComponentName("com.tjshield.app", it) } }

    @Test
    fun `the launcher shortcut alias toggles protection`() {
        assertTrue(MainActivity.isToggleShortcutIntent(intent(MainActivity.TOGGLE_SHORTCUT_ALIAS)))
    }

    @Test
    fun `another app addressing the exported MainActivity cannot toggle protection`() {
        assertFalse(MainActivity.isToggleShortcutIntent(intent(MainActivity::class.java.name)))
        assertFalse(MainActivity.isToggleShortcutIntent(intent(null)))
    }

    @Test
    fun `other actions on the alias do nothing`() {
        assertFalse(MainActivity.isToggleShortcutIntent(intent(MainActivity.TOGGLE_SHORTCUT_ALIAS, Intent.ACTION_MAIN)))
        assertFalse(MainActivity.isToggleShortcutIntent(null))
    }
}
