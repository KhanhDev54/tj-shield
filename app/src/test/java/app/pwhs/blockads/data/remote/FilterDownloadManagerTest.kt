package app.pwhs.blockads.data.remote

import android.content.Context
import app.pwhs.blockads.data.entities.FilterList
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class FilterDownloadManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val filter = FilterList(
        id = 7,
        name = "EasyList",
        url = "https://easylist.to/easylist/easylist.txt",
        bloomUrl = "https://cdn.example/easylist.bloom",
        trieUrl = "https://cdn.example/easylist.trie",
    )

    private val builtIn = filter.copy(
        isBuiltIn = true,
        originalUrl = "https://easylist.to/easylist/easylist.txt",
    )
    private val requested = mutableListOf<String>()
    private val compiler = mockk<FilterSourceCompiler>()

    private fun manager(filesDir: File, zipBody: ByteArray): FilterDownloadManager {
        val context = mockk<Context> { every { this@mockk.filesDir } returns filesDir }
        val client = HttpClient(
            MockEngine { request ->
                requested += request.url.toString()
                if (request.url.encodedPath.endsWith(".zip")) respond(zipBody, HttpStatusCode.OK)
                else respondError(HttpStatusCode.NotFound)
            }
        )
        return FilterDownloadManager(context, client, compiler)
    }

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, data) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    /** Sets the first entry's deflate block type to the reserved value, so inflating it throws. */
    private fun corruptFirstEntry(zip: ByteArray): ByteArray {
        val nameLen = (zip[26].toInt() and 0xff) or ((zip[27].toInt() and 0xff) shl 8)
        val extraLen = (zip[28].toInt() and 0xff) or ((zip[29].toInt() and 0xff) shl 8)
        return zip.copyOf().also { it[30 + nameLen + extraLen] = (it[30 + nameLen + extraLen].toInt() or 0x06).toByte() }
    }

    @Test
    fun `a zip that fails to extract leaves the cached filter intact`() = runTest {
        val filesDir = tempFolder.newFolder()
        val cache = File(filesDir, "remote_filters").apply { mkdirs() }
        File(cache, "7.trie").writeText("good trie")
        File(cache, "7.bloom").writeText("good bloom")
        val broken = corruptFirstEntry(zipOf("a.trie" to "new trie".toByteArray(), "a.bloom" to "new bloom".toByteArray()))

        val result = manager(filesDir, broken).downloadFilterList(filter, forceUpdate = true)

        assertTrue(result.isFailure)
        assertEquals("good trie", File(cache, "7.trie").readText())
        assertEquals("good bloom", File(cache, "7.bloom").readText())
    }

    @Test
    fun `a good zip replaces the cached filter`() = runTest {
        val filesDir = tempFolder.newFolder()
        val cache = File(filesDir, "remote_filters").apply { mkdirs() }
        File(cache, "7.trie").writeText("old trie")
        val zip = zipOf("a.trie" to "new trie".toByteArray(), "a.bloom" to "new bloom".toByteArray())

        val result = manager(filesDir, zip).downloadFilterList(filter, forceUpdate = true)

        assertEquals(File(cache, "7.trie").absolutePath, result.getOrThrow().triePath)
        assertEquals("new trie", File(cache, "7.trie").readText())
        assertEquals("new bloom", File(cache, "7.bloom").readText())
    }

    @Test
    fun `a built-in list is compiled from its publisher without contacting the server`() = runTest {
        val filesDir = tempFolder.newFolder()
        coEvery { compiler.compile(listOf(builtIn.originalUrl), 7) } returns 10

        val result = manager(filesDir, ByteArray(0)).downloadFilterList(builtIn, forceUpdate = true)

        assertEquals(File(filesDir, "remote_filters/7.trie").absolutePath, result.getOrThrow().triePath)
        assertEquals(emptyList<String>(), requested)
    }

    @Test
    fun `a built-in list falls back to the server when its publisher is down`() = runTest {
        val filesDir = tempFolder.newFolder()
        coEvery { compiler.compile(any(), any()) } throws java.io.IOException("down")
        val zip = zipOf("a.trie" to "server trie".toByteArray(), "a.bloom" to "server bloom".toByteArray())

        val result = manager(filesDir, zip).downloadFilterList(builtIn, forceUpdate = true)

        assertTrue(result.isSuccess)
        assertEquals("server trie", File(filesDir, "remote_filters/7.trie").readText())
    }

    @Test
    fun `a list too large for the device still comes from the server`() = runTest {
        val filesDir = tempFolder.newFolder()
        val zip = zipOf("a.trie" to "server trie".toByteArray(), "a.bloom" to "server bloom".toByteArray())
        val huge = builtIn.copy(ruleCount = FilterDownloadManager.MAX_ON_DEVICE_RULES + 1)

        assertTrue(manager(filesDir, zip).downloadFilterList(huge, forceUpdate = true).isSuccess)

        coVerify(exactly = 0) { compiler.compile(any(), any()) }
    }
}
