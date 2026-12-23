package app.pwhs.blockads.data.remote

import android.content.Context
import app.pwhs.blockads.data.entities.FilterList
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsChannel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream

data class DownloadedFilterPaths(
    val bloomPath: String?,
    val triePath: String?,
    val cssPath: String?,
    val scriptletPath: String?,
    val modulesPath: String? = null
)

class FilterDownloadManager(
    private val context: Context,
    private val client: HttpClient,
    private val sourceCompiler: FilterSourceCompiler = FilterSourceCompiler(context, client)
) {
    companion object {
        /** Compiling a larger list needs several hundred MB of memory, which can get the VPN process killed. */
        const val MAX_ON_DEVICE_RULES = 500_000
    }

    private val filterDir = File(context.filesDir, "remote_filters").apply { 
        if (!exists()) mkdirs() 
    }

    /**
     * Provides the filter files (.bloom, .trie, and optional .css / .scriptlets).
     * Built-in lists are compiled here from their publisher; the BlockAds server is the fallback.
     */
    suspend fun downloadFilterList(
        filter: FilterList,
        forceUpdate: Boolean = false
    ): Result<DownloadedFilterPaths> = withContext(Dispatchers.IO) {
        try {
            val bloomFile = File(filterDir, "${filter.id}.bloom")
            val trieFile = File(filterDir, "${filter.id}.trie")
            val cssFile = File(filterDir, "${filter.id}.css")
            val scriptletFile = File(filterDir, "${filter.id}.scriptlets")
            val modulesFile = File(filterDir, "${filter.id}.modules.json")

            fun filesOnDisk() = DownloadedFilterPaths(
                bloomPath = bloomFile.absolutePath,
                triePath = trieFile.absolutePath,
                cssPath = cssFile.takeIf { it.exists() && it.length() > 0 }?.absolutePath,
                scriptletPath = scriptletFile.takeIf { it.exists() && it.length() > 0 }?.absolutePath,
                modulesPath = modulesFile.takeIf { it.exists() && it.length() > 0 }?.absolutePath
            )

            if (!forceUpdate && bloomFile.exists() && bloomFile.length() > 0 && trieFile.exists() && trieFile.length() > 0) {
                Timber.d("Filter ${filter.id} already cached locally")
                return@withContext Result.success(filesOnDisk())
            }

            if (compileFromPublisher(filter)) {
                return@withContext Result.success(filesOnDisk())
            }

            val zipUrl = when {
                filter.url.contains(".zip") -> filter.url
                filter.bloomUrl.contains(".bloom") -> filter.bloomUrl.replace(".bloom", ".zip")
                filter.trieUrl.contains(".trie") -> filter.trieUrl.replace(".trie", ".zip")
                else -> ""
            }

            if (zipUrl.isNotEmpty()) {
                val zipSuccess = downloadAndExtractZip(zipUrl, bloomFile, trieFile, cssFile, scriptletFile, modulesFile)
                if (zipSuccess && bloomFile.exists() && trieFile.exists()) {
                    return@withContext Result.success(filesOnDisk())
                }
            }

            val bloomPath = if (filter.bloomUrl.isNotEmpty()) downloadFile(filter.bloomUrl, bloomFile, forceUpdate) else null
            val triePath = if (filter.trieUrl.isNotEmpty()) downloadFile(filter.trieUrl, trieFile, forceUpdate) else null

            var cssPath: String? = null
            if (filter.cssUrl.isNotEmpty()) {
                cssPath = downloadFile(filter.cssUrl, cssFile, forceUpdate)
            }

            var scriptletPath: String? = null
            if (filter.scriptletsUrl.isNotEmpty()) {
                scriptletPath = downloadFile(filter.scriptletsUrl, scriptletFile, forceUpdate)
            }

            if (bloomPath != null && triePath != null) {
                Result.success(DownloadedFilterPaths(bloomPath, triePath, cssPath, scriptletPath))
            } else {
                Result.failure(Exception("Failed to download core filter files (.bloom or .trie) for ${filter.id}"))
            }
        } catch (e: Exception) {
            Timber.e(e, "Error downloading filter list ${filter.id}")
            Result.failure(e)
        }
    }

    private suspend fun compileFromPublisher(filter: FilterList): Boolean {
        if (!filter.isBuiltIn || filter.ruleCount > MAX_ON_DEVICE_RULES) return false
        if (!filter.originalUrl.startsWith("https://")) return false
        return try {
            sourceCompiler.compile(listOf(filter.originalUrl), filter.id)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Publisher download failed for ${filter.name}, falling back to the BlockAds server")
            false
        }
    }

    private suspend fun downloadAndExtractZip(
        url: String,
        bloomFile: File,
        trieFile: File,
        cssFile: File,
        scriptletFile: File,
        modulesFile: File
    ): Boolean = withContext(Dispatchers.IO) {
        val tempZip = File(filterDir, "temp_${System.currentTimeMillis()}.zip")
        try {
            Timber.d("Downloading filter zip from $url")
            val response = client.get(url)
            if (response.status.value !in 200..299) {
                Timber.e("HTTP ${response.status.value} downloading zip $url")
                return@withContext false
            }

            val channel = response.bodyAsChannel()
            FileOutputStream(tempZip).use { output ->
                val buffer = ByteArray(16 * 1024)
                var bytesRead: Int
                while (channel.readAvailable(buffer).also { bytesRead = it } >= 0) {
                    if (bytesRead > 0) output.write(buffer, 0, bytesRead)
                }
            }

            // Extract every entry to a staging file first, so a corrupt zip never truncates
            // the filter that is already cached and in use.
            val staged = linkedMapOf<File, File>()
            val budget = longArrayOf(app.pwhs.blockads.utils.ZipUtils.MAX_EXTRACTED_BYTES)
            java.util.zip.ZipFile(tempZip).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val targetFile = when {
                        entry.name.endsWith(".bloom") -> bloomFile
                        entry.name.endsWith(".trie") -> trieFile
                        entry.name.endsWith(".css") -> cssFile
                        entry.name.endsWith(".scriptlets") -> scriptletFile
                        entry.name.endsWith(".modules.json") -> modulesFile
                        else -> null
                    }
                    targetFile?.let { out ->
                        val stage = File(out.parentFile, "${out.name}.extract")
                        staged[out] = stage
                        zip.getInputStream(entry).use { input ->
                            FileOutputStream(stage).use { output ->
                                app.pwhs.blockads.utils.ZipUtils.copyCapped(input, output, budget)
                            }
                        }
                    }
                }
            }
            try {
                for ((target, stage) in staged) {
                    if (!stage.renameTo(target)) {
                        stage.copyTo(target, overwrite = true)
                    }
                }
            } finally {
                staged.values.forEach { it.delete() }
            }
            Timber.d("Successfully extracted zip for filter")
            true
        } catch (e: Exception) {
            Timber.e(e, "Failed to download and extract filter zip: $url")
            listOf(bloomFile, trieFile, cssFile, scriptletFile, modulesFile).forEach {
                File(it.parentFile, "${it.name}.extract").delete()
            }
            false
        } finally {
            tempZip.delete()
        }
    }

    /**
     * Downloads a single file from the given URL and saves it to [destFile].
     * Uses a temporary file during download to prevent partial corruption.
     */
    private suspend fun downloadFile(url: String, destFile: File, forceUpdate: Boolean): String? {
        // Custom filters use "local://" sentinel URLs — files are already on disk
        if (url.startsWith("local://")) {
            return if (destFile.exists() && destFile.length() > 0) destFile.absolutePath else null
        }

        if (!forceUpdate && destFile.exists() && destFile.length() > 0) {
            Timber.d("File already exists: ${destFile.name}")
            return destFile.absolutePath
        }

        return try {
            Timber.d("Downloading from $url to ${destFile.name}")
            val response = client.get(url)
            if (response.status.value !in 200..299) {
                Timber.e("HTTP ${response.status.value} downloading $url")
                return null
            }
            val channel = response.bodyAsChannel()

            val tempFile = File(destFile.parent, "${destFile.name}.tmp")
            withContext(Dispatchers.IO) {
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(8 * 1024)
                    var bytesRead: Int
                    while (channel.readAvailable(buffer).also { bytesRead = it } >= 0) {
                        if (bytesRead > 0) {
                            output.write(buffer, 0, bytesRead)
                        }
                    }
                }
            }

            if (tempFile.renameTo(destFile)) {
                Timber.d("Successfully downloaded to ${destFile.absolutePath}")
                destFile.absolutePath
            } else {
                Timber.e("Failed to rename temp file to ${destFile.name}")
                tempFile.delete()
                null
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to download $url")
            null
        }
    }

    /**
     * Reads a downloaded CSS file containing cosmetic rules (`##selector`, `domain##selector`,
     * or bare selectors) and returns normalized AdBlock cosmetic lines for the Go CosmeticStore.
     */
    fun getInjectableCss(file: File): String {
        if (!file.exists() || file.length() == 0L) {
            return ""
        }

        val cssBuilder = StringBuilder()
        try {
            file.forEachLine { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("!") || (trimmed.startsWith("#") && !trimmed.startsWith("##"))) {
                    return@forEachLine
                }
                if (trimmed.contains("#@#") || trimmed.contains("##+js") || trimmed.contains("##^")) {
                    return@forEachLine
                }
                if (trimmed.contains("##")) {
                    cssBuilder.append(trimmed).append("\n")
                } else if (trimmed.contains("{")) {
                    cssBuilder.append(trimmed).append("\n")
                } else {
                    cssBuilder.append("##").append(trimmed).append("\n")
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Error reading CSS file ${file.absolutePath}")
            return ""
        }
        return cssBuilder.toString()
    }
}
