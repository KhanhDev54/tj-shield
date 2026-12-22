package app.pwhs.blockads.service

import android.content.Context
import timber.log.Timber

/**
 * JavaScript that TJ Shield injects into web pages, read only from the APK's
 * assets/browser folder.
 *
 * Injected scripts run inside every filtered page, so a script name from a rule
 * package resolves to the bundled file of that name and nothing else. A name that
 * is not a plain `*.js` file in assets/browser, or any inline script text, is dropped.
 */
object BundledScripts {

    private val SCRIPT_NAME = Regex("^[A-Za-z0-9_-]+\\.js$")

    /** The bundled script [name] (e.g. `youtube_sanitizer.js`), or null if there is none. */
    fun read(context: Context, name: String): String? {
        if (!SCRIPT_NAME.matches(name)) return null
        return readAsset(context, "browser/$name")
    }

    /** Resolves script names to bundled script text, dropping anything that is not a bundled script. */
    fun resolve(context: Context, refs: List<String>): List<String> = refs.mapNotNull { ref ->
        read(context, ref.trim()).also {
            if (it == null) Timber.w("Dropping script that is not bundled with the app: %s", ref.take(80))
        }
    }

    fun readAsset(context: Context, path: String): String? = runCatching {
        context.assets.open(path).bufferedReader().use { it.readText() }
    }.getOrNull()
}
