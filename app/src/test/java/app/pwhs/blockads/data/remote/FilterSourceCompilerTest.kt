package app.pwhs.blockads.data.remote

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.pwhs.blockads.testutil.ShadowGoSeq
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tunnel.Tunnel
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowGoSeq::class], instrumentedPackages = ["go", "tunnel"])
class FilterSourceCompilerTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dir = File(context.filesDir, "remote_filters").apply { mkdirs() }
    private var compiledSource = ""
    private var compile: (trie: File, bloom: File) -> Long = { trie, bloom ->
        trie.writeText("new trie")
        bloom.writeText("new bloom")
        2L
    }

    @Before
    fun setUp() {
        mockkStatic(Tunnel::class)
        every { Tunnel.compileFilterList(any(), any(), any()) } answers {
            compiledSource = File(firstArg<String>()).readText()
            compile(File(secondArg<String>()), File(thirdArg<String>()))
        }
        file("trie").writeText("old trie")
        file("bloom").writeText("old bloom")
        file("css").writeText("old css")
    }

    @After
    fun tearDown() = unmockkAll()

    private fun file(ext: String) = File(dir, "7.$ext")

    private suspend fun compileFrom(vararg urls: String = arrayOf("https://lists.test/a.txt"), handler: MockRequestHandler) =
        runCatching { FilterSourceCompiler(context, HttpClient(MockEngine(handler))).compile(urls.toList(), 7) }

    private fun assertOldFilterKept() {
        assertEquals("old trie", file("trie").readText())
        assertEquals("old bloom", file("bloom").readText())
        assertEquals("old css", file("css").readText())
        assertEquals(setOf("7.trie", "7.bloom", "7.css"), dir.list()!!.toSet())
    }

    @Test
    fun `a successful compile replaces the files and drops stale sidecars`() = runTest {
        val result = compileFrom("https://lists.test/a.txt", "https://lists.test/b.txt") { respond("||ads.test^") }

        assertEquals(2, result.getOrThrow())
        assertEquals("||ads.test^\n||ads.test^\n", compiledSource)
        assertEquals("new trie", file("trie").readText())
        assertEquals("new bloom", file("bloom").readText())
        assertFalse(file("css").exists())
        assertEquals(setOf("7.trie", "7.bloom"), dir.list()!!.toSet())
    }

    @Test
    fun `a gzip response is unpacked before compiling`() = runTest {
        val body = ByteArrayOutputStream().also { out ->
            GZIPOutputStream(out).use { it.write("||ads.test^".toByteArray()) }
        }.toByteArray()

        val result = compileFrom { respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentEncoding, "gzip")) }

        assertTrue("$result", result.isSuccess)
        assertEquals("||ads.test^\n", compiledSource)
    }

    @Test
    fun `an HTTP error keeps the old filter`() = runTest {
        assertTrue(compileFrom { respond("nope", HttpStatusCode.NotFound) }.isFailure)
        assertOldFilterKept()
    }

    @Test
    fun `a web page served as success keeps the old filter`() = runTest {
        val result = compileFrom {
            respond("<html>Sign in</html>", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/html; charset=utf-8"))
        }

        assertTrue(result.isFailure)
        assertOldFilterKept()
    }

    @Test
    fun `a compiler failure keeps the old filter`() = runTest {
        compile = { trie, _ -> trie.writeText("half"); throw IllegalStateException("no valid rules") }

        assertTrue(compileFrom { respond("junk") }.isFailure)
        assertOldFilterKept()
    }
}
