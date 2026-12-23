package app.pwhs.blockads.data.remote

import android.content.Context
import app.pwhs.blockads.data.remote.api.CustomFilterException
import app.pwhs.blockads.utils.ZipUtils
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.jvm.javaio.toInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.zip.GZIPInputStream

/** Downloads raw filter lists from their publishers and compiles them on the device. */
class FilterSourceCompiler(
    private val context: Context,
    private val client: HttpClient
) {
    companion object {
        private const val REMOTE_FILTERS_DIR = "remote_filters"
        private const val MAX_SOURCE_BYTES = 64L * 1024 * 1024
        private val CORE_EXTENSIONS = listOf("trie", "bloom")
        private val SIDECAR_EXTENSIONS = listOf("css", "scriptlets", "modules.json")
    }

    /** Replaces the compiled files of [filterId] and returns the rule count; on failure they stay as they were. */
    suspend fun compile(urls: List<String>, filterId: Long): Int = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, REMOTE_FILTERS_DIR).apply { mkdirs() }
        val stage = "compile_${filterId}_${System.nanoTime()}"
        val source = File(dir, "$stage.txt")
        try {
            source.outputStream().use { output ->
                val budget = longArrayOf(MAX_SOURCE_BYTES)
                for (url in urls) {
                    download(url, output, budget)
                    output.write('\n'.code)
                }
            }
            val ruleCount = tunnel.Tunnel.compileFilterList(
                source.absolutePath,
                File(dir, "$stage.trie").absolutePath,
                File(dir, "$stage.bloom").absolutePath
            ).toInt()
            publish(dir, stage, filterId)
            ruleCount
        } finally {
            source.delete()
            (CORE_EXTENSIONS + SIDECAR_EXTENSIONS).forEach { File(dir, "$stage.$it").delete() }
        }
    }

    private suspend fun download(url: String, output: OutputStream, budget: LongArray) {
        Timber.d("Downloading raw filter: $url")
        client.prepareGet(url) { header(HttpHeaders.AcceptEncoding, "gzip") }.execute { response ->
            if (!response.status.isSuccess()) {
                throw CustomFilterException("Download failed for $url: HTTP ${response.status.value}")
            }
            // A captive portal answers 200 with a web page, which must not replace a working filter.
            if (response.contentType()?.match(ContentType.Text.Html) == true) {
                throw CustomFilterException("Download failed for $url: got a web page")
            }
            val gzipped = response.headers[HttpHeaders.ContentEncoding].equals("gzip", ignoreCase = true)
            response.bodyAsChannel().toInputStream().use { raw ->
                ZipUtils.copyCapped(if (gzipped) GZIPInputStream(raw) else raw, output, budget)
            }
        }
    }

    // The engine memory-maps these files, so they are swapped by rename and never rewritten in place.
    private fun publish(dir: File, stage: String, filterId: Long) {
        for (ext in CORE_EXTENSIONS) {
            if (File(dir, "$stage.$ext").length() == 0L) throw IOException("Compiler wrote no .$ext file")
        }
        for (ext in CORE_EXTENSIONS + SIDECAR_EXTENSIONS) {
            val staged = File(dir, "$stage.$ext")
            val target = File(dir, "$filterId.$ext")
            if (!staged.exists()) {
                target.delete()
            } else if (!staged.renameTo(target)) {
                throw IOException("Could not replace ${target.name}")
            }
        }
    }
}
