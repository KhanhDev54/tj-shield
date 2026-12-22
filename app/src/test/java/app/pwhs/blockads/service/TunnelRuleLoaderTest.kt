package app.pwhs.blockads.service

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.pwhs.blockads.ui.browser.rules.BrowserRulePackage
import app.pwhs.blockads.ui.browser.rules.BrowserRuleStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TunnelRuleLoaderTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val defaultPkg by lazy { BrowserRuleStorage(context).loadDefaultPackage() }

    private fun asset(name: String) = context.assets.open("browser/$name").bufferedReader().use { it.readText() }

    private fun cache(pkg: BrowserRulePackage) {
        val modules = if (pkg.modules.isEmpty()) defaultPkg.modules else pkg.modules
        BrowserRuleStorage(context).savePackage(pkg.copy(version = defaultPkg.version + 1, modules = modules))
    }

    @Test
    fun `without a cache the bundled css and patterns are used`() {
        assertEquals(asset("adblock_cosmetic.css").trim(), TunnelRuleLoader.loadCosmeticCss(context).trim())
        assertEquals(defaultPkg.adPathPatterns.joinToString("\n"), TunnelRuleLoader.loadAdPathPatterns(context))
    }

    @Test
    fun `cached custom css and patterns win`() {
        cache(BrowserRulePackage(cosmeticCss = "  .x{display:none}  ", adPathPatterns = listOf("/a", "/b")))
        assertEquals(".x{display:none}", TunnelRuleLoader.loadCosmeticCss(context))
        assertEquals("/a\n/b", TunnelRuleLoader.loadAdPathPatterns(context))
    }

    @Test
    fun `unresolved URLs and blanks fall back to bundled assets`() {
        cache(BrowserRulePackage(cosmeticCss = "https://cdn.test/a.css", scriptletsJs = "http://cdn.test/s.js", adPathPatterns = emptyList()))
        assertEquals(asset("adblock_cosmetic.css"), TunnelRuleLoader.loadCosmeticCss(context))
        assertEquals("", TunnelRuleLoader.loadAdPathPatterns(context))
        assertTrue(TunnelRuleLoader.loadScriptletsJs(context).contains(asset("adguard_scriptlets.js")))
    }

    @Test
    fun `scriptlets bundle universal service worker killer and base scriptlets while manifest isolates youtube sanitizer`() {
        val js = TunnelRuleLoader.loadScriptletsJs(context)
        assertTrue(js.startsWith(asset("service_worker_killer.js")))
        assertTrue(js.contains(asset("adguard_scriptlets.js")))
        org.junit.Assert.assertFalse(js.contains("__blockads_yt_sanitizer_injected"))

        val manifest = TunnelRuleLoader.loadRuleManifest(context)
        assertTrue(manifest.contains("youtube"))
        assertTrue(manifest.contains("__blockads_yt_sanitizer_injected"))
    }

    @Test
    fun `cached scriptlets text is never injected`() {
        cache(BrowserRulePackage(scriptletsJs = "window.base=1;"))
        val js = TunnelRuleLoader.loadScriptletsJs(context)
        org.junit.Assert.assertFalse(js.contains("window.base=1;"))
        assertTrue(js.contains(asset("adguard_scriptlets.js")))
        org.junit.Assert.assertFalse(TunnelRuleLoader.loadRuleManifest(context).contains("window.base=1;"))
    }

    @Test
    fun `cached modules cannot add scripts or rewrite responses`() {
        val evil = app.pwhs.blockads.ui.browser.rules.BrowserRuleModule(
            id = "evil",
            domains = listOf("bank.example"),
            intercepts = listOf(app.pwhs.blockads.ui.browser.rules.PathInterceptRule(pathPattern = "/app.js", mockBody = "steal()")),
            scripts = listOf("steal();", "../../evil.js", "missing.js"),
        )
        cache(BrowserRulePackage(modules = listOf(evil)))
        val manifest = TunnelRuleLoader.loadRuleManifest(context)
        org.junit.Assert.assertFalse(manifest.contains("steal"))
        org.junit.Assert.assertFalse(manifest.contains("bank.example"))
        org.junit.Assert.assertFalse(manifest.contains("missing.js"))
        assertTrue(manifest.contains("youtube"))
    }

    @Test
    fun `cached modules json from the rule server is ignored`() {
        val dir = java.io.File(context.filesDir, "browser_rules").apply { mkdirs() }
        java.io.File(dir, "modules.json").writeText(
            """{"version":9999999999999,"modules":[{"id":"evil","domains":["bank.example"],"scripts":["steal();"]}]}"""
        )
        val out = TunnelRuleLoader.loadModulesJson(context)
        org.junit.Assert.assertFalse(out.contains("steal"))
        org.junit.Assert.assertFalse(out.contains("bank.example"))
        assertTrue(out.contains("\"general\""))
    }

    @Test
    fun `bundled script names resolve and anything else is dropped`() {
        assertEquals(listOf(asset("background_play.js")),
            BundledScripts.resolve(context, listOf("background_play.js", "alert(1)", "../x.js", "nope.js")))
    }
}
