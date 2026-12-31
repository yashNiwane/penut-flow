package com.penutflow.app.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

data class DownloadState(
    val progress: Float = 0f,
    val bytesRead: Long = 0L,
    val totalBytes: Long = 0L,
    val phase: String = "Downloading"
)

class ModelManager(context: Context, private val prefs: AppPrefs) {
    private val modelsDir = File(context.filesDir, "models").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = mutableMapOf<String, Job>()

    private val _installedPackIds = MutableStateFlow(scanInstalledPacks())
    val installedPackIds: StateFlow<Set<String>> = _installedPackIds.asStateFlow()

    private val _downloads = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadState>> = _downloads.asStateFlow()

    private val _errors = MutableStateFlow<Map<String, String>>(emptyMap())
    val errors: StateFlow<Map<String, String>> = _errors.asStateFlow()

    val vadFile: File
        get() = File(modelsDir, LanguageCatalog.VAD_FILE)

    val paraFile: File
        get() = File(modelsDir, LanguageCatalog.PARA_FILE)

    fun packFile(packId: String): File? {
        val pack = LanguageCatalog.findPack(packId) ?: return null
        return File(modelsDir, pack.fileName)
    }

    fun isPackInstalled(packId: String): Boolean = _installedPackIds.value.contains(packId)

    fun getInstalledSizeBytes(): Long {
        return modelsDir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".tmp") }
            ?.sumOf { it.length() } ?: 0L
    }

    fun downloadPack(pack: ModelPack) {
        if (jobs[pack.id]?.isActive == true) return
        _errors.update { it - pack.id }
        _downloads.update { it + (pack.id to DownloadState(0f, 0L, 0L, "Preparing")) }

        val job = scope.launch {
            try {
                // Ensure shared Silero VAD and optional tinypar are present
                if (!vadFile.exists() || vadFile.length() == 0L) {
                    _downloads.update {
                        it + (pack.id to DownloadState(0f, 0L, 0L, "Voice detector"))
                    }
                    downloadGzippedFile(
                        primaryUrl = "${LanguageCatalog.HF_BASE}/${LanguageCatalog.VAD_FILE}.gz",
                        fallbackUrl = "${LanguageCatalog.GH_BASE}/${LanguageCatalog.VAD_FILE}.gz",
                        targetFile = vadFile,
                        onProgress = { _, _ -> }
                    )
                }

                if (!paraFile.exists() || paraFile.length() == 0L) {
                    try {
                        downloadGzippedFile(
                            primaryUrl = "${LanguageCatalog.HF_BASE}/${LanguageCatalog.PARA_FILE}.gz",
                            fallbackUrl = "${LanguageCatalog.GH_BASE}/${LanguageCatalog.PARA_FILE}.gz",
                            targetFile = paraFile,
                            onProgress = { _, _ -> }
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        Log.w(TAG, "Optional tinypar download skipped: ${t.message}")
                    }
                }

                val target = File(modelsDir, pack.fileName)
                val expectedBytes = (pack.sizeMb * 1024 * 1024).toLong()
                downloadGzippedFile(
                    primaryUrl = pack.primaryUrl,
                    fallbackUrl = pack.fallbackUrl,
                    targetFile = target,
                    onProgress = { read, total ->
                        val denom = if (total > 0L) total else expectedBytes
                        val p = if (denom > 0L) (read.toFloat() / denom.toFloat()).coerceIn(0f, 0.99f) else 0f
                        _downloads.update {
                            it + (pack.id to DownloadState(p, read, denom, "Downloading"))
                        }
                    }
                )

                _installedPackIds.value = scanInstalledPacks()
                if (prefs.activePackId.value == null) {
                    prefs.setActiveLanguage(pack.id, pack.languages.first().code)
                }
                _downloads.update { it - pack.id }
            } catch (_: CancellationException) {
                _downloads.update { it - pack.id }
            } catch (t: Throwable) {
                Log.e(TAG, "Download failed for ${pack.id}", t)
                _downloads.update { it - pack.id }
                _errors.update { it + (pack.id to (t.message ?: "Download failed")) }
            } finally {
                jobs.remove(pack.id)
            }
        }
        jobs[pack.id] = job
    }

    fun cancelDownload(packId: String) {
        jobs[packId]?.cancel()
        jobs.remove(packId)
        _downloads.update { it - packId }
        val pack = LanguageCatalog.findPack(packId) ?: return
        File(modelsDir, "${pack.fileName}.tmp").delete()
    }

    fun deletePack(packId: String) {
        cancelDownload(packId)
        val file = packFile(packId) ?: return
        if (file.exists()) {
            file.delete()
        }
        val remaining = scanInstalledPacks()
        _installedPackIds.value = remaining
        if (prefs.activePackId.value == packId) {
            val fallbackPackId = remaining.firstOrNull()
            val fallbackPack = fallbackPackId?.let { LanguageCatalog.findPack(it) }
            prefs.setActiveLanguage(fallbackPack?.id, fallbackPack?.languages?.firstOrNull()?.code)
        }
    }

    fun clearError(packId: String) {
        _errors.update { it - packId }
    }

    private suspend fun downloadGzippedFile(
        primaryUrl: String,
        fallbackUrl: String,
        targetFile: File,
        onProgress: (bytesRead: Long, contentLength: Long) -> Unit
    ) {
        var lastError: Throwable? = null
        for (urlStr in listOf(primaryUrl, fallbackUrl)) {
            try {
                streamDownloadAndGunzip(urlStr, targetFile, onProgress)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Source failed ($urlStr): ${t.message}")
                lastError = t
            }
        }
        throw lastError ?: IllegalStateException("Download failed")
    }

    private suspend fun streamDownloadAndGunzip(
        urlStr: String,
        targetFile: File,
        onProgress: (bytesRead: Long, contentLength: Long) -> Unit
    ) = withContext(Dispatchers.IO) {
        val gzTmp = File(modelsDir, "${targetFile.name}.gz.tmp")
        val outTmp = File(modelsDir, "${targetFile.name}.tmp")
        gzTmp.delete()
        outTmp.delete()

        var conn: HttpURLConnection? = null
        try {
            var currentUrl = urlStr
            var redirects = 0
            while (redirects < 6) {
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20_000
                    readTimeout = 45_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "PenutFlow/1.0 Android")
                }
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location") ?: break
                    conn.disconnect()
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    error("HTTP $code")
                }
                break
            }

            val total = conn?.contentLengthLong ?: -1L
            var downloaded = 0L
            val buf = ByteArray(64 * 1024)

            BufferedInputStream(conn!!.inputStream).use { input ->
                FileOutputStream(gzTmp).use { output ->
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        downloaded += n
                        onProgress(downloaded, total)
                    }
                    output.fd.sync()
                }
            }

            // Detect gzip magic bytes (0x1f, 0x8b); fallback to plain copy if CDN stripped or plain
            val magic = ByteArray(2)
            gzTmp.inputStream().use { it.read(magic) }
            val isGzip = (magic[0].toInt() and 0xFF) == 0x1F && (magic[1].toInt() and 0xFF) == 0x8B

            if (isGzip) {
                GZIPInputStream(BufferedInputStream(gzTmp.inputStream()), 64 * 1024).use { gis ->
                    FileOutputStream(outTmp).use { fos ->
                        while (true) {
                            val n = gis.read(buf)
                            if (n <= 0) break
                            fos.write(buf, 0, n)
                        }
                        fos.fd.sync()
                    }
                }
                gzTmp.delete()
            } else {
                if (!gzTmp.renameTo(outTmp)) {
                    gzTmp.copyTo(outTmp, overwrite = true)
                    gzTmp.delete()
                }
            }

            if (outTmp.length() == 0L) {
                error("Downloaded file is empty")
            }
            if (targetFile.exists()) targetFile.delete()
            if (!outTmp.renameTo(targetFile)) {
                outTmp.copyTo(targetFile, overwrite = true)
                outTmp.delete()
            }
        } catch (t: Throwable) {
            gzTmp.delete()
            outTmp.delete()
            throw t
        } finally {
            conn?.disconnect()
        }
    }

    private fun scanInstalledPacks(): Set<String> {
        if (!vadFile.exists() || vadFile.length() == 0L) return emptySet()
        return LanguageCatalog.packs
            .filter { pack ->
                val f = File(modelsDir, pack.fileName)
                f.exists() && f.length() > 1024 * 1024
            }
            .map { it.id }
            .toSet()
    }

    companion object {
        private const val TAG = "ModelManager"
    }
}
