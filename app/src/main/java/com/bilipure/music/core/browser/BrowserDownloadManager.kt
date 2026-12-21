package com.bilipure.music.core.browser

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Unified Browser Download Center with:
 * - Dedicated isolated OkHttp client (ZERO Bilibili cookies, ZERO cross-domain cookie leakage!)
 * - Real-time progress, speed (B/s), ETA, HTTP Range resume (`206 Partial Content`), pause, cancel & retry
 * - Strict separation from music cache & music downloads (`filesDir/browser_downloads/`)
 * - Never auto-downloads or auto-installs APKs
 * - Emits completion events for supported ebooks (`.epub`, `.pdf`, `.txt`) for one-tap `[加入书架]` import!
 */
class BrowserDownloadManager(
    private val context: Context,
    private val database: BrowserDatabase,
    private val privacyManager: BrowserPrivacyManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Strictly isolated OkHttpClient — never attaches BiliCookieJar or app API keys!
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val downloadsDir: File = File(context.filesDir, DOWNLOADS_DIR_NAME).apply { mkdirs() }
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _downloads = MutableStateFlow<List<BrowserDownloadItem>>(emptyList())
    val downloads: StateFlow<List<BrowserDownloadItem>> = _downloads.asStateFlow()

    private val _completedEbookEvents = MutableSharedFlow<BrowserDownloadItem>(extraBufferCapacity = 4)
    val completedEbookEvents: SharedFlow<BrowserDownloadItem> = _completedEbookEvents.asSharedFlow()

    fun loadSavedDownloads() {
        _downloads.value = database.listDownloads()
    }

    fun downloadsDirectoryPath(): String = downloadsDir.absolutePath

    /**
     * Starts a confirmed download task. Only sends same-origin WebView cookies (if non-incognito)
     * strictly to the exact matching host — NEVER leaks cookies across domains!
     */
    fun enqueueDownload(
        confirm: PendingDownloadConfirm,
        customFileName: String = confirm.suggestedFileName,
        isIncognito: Boolean = false,
    ): BrowserDownloadItem {
        val safeName = sanitizeUniqueFileName(customFileName.ifBlank { confirm.suggestedFileName })
        val targetFile = File(downloadsDir, safeName)
        val item = BrowserDownloadItem(
            id = UUID.randomUUID().toString(),
            url = confirm.url,
            fileName = safeName,
            mimeType = confirm.mimeType.ifBlank { guessMimeType(safeName) },
            savePath = targetFile.absolutePath,
            sourceHost = confirm.sourceHost.ifBlank { BrowserUrlHandler.extractHost(confirm.url) },
            totalBytes = confirm.contentLength,
            downloadedBytes = 0L,
            status = BrowserDownloadStatus.QUEUED,
            supportsResume = false,
        )
        upsertAndPublish(item)
        launchDownloadJob(item, userAgent = confirm.userAgent, isIncognito = isIncognito)
        return item
    }

    fun pauseDownload(id: String) {
        activeJobs.remove(id)?.cancel()
        val current = _downloads.value.firstOrNull { it.id == id } ?: return
        if (current.status == BrowserDownloadStatus.DOWNLOADING || current.status == BrowserDownloadStatus.QUEUED) {
            upsertAndPublish(
                current.copy(
                    status = BrowserDownloadStatus.PAUSED,
                    speedBytesPerSec = 0L,
                    etaSeconds = -1L,
                    updatedAtMs = System.currentTimeMillis(),
                )
            )
        }
    }

    fun resumeOrRetryDownload(id: String, isIncognito: Boolean = false) {
        val current = _downloads.value.firstOrNull { it.id == id } ?: return
        if (current.status == BrowserDownloadStatus.DOWNLOADING) return
        val queued = current.copy(
            status = BrowserDownloadStatus.QUEUED,
            errorMessage = "",
            updatedAtMs = System.currentTimeMillis(),
        )
        upsertAndPublish(queued)
        launchDownloadJob(queued, userAgent = DEFAULT_MOBILE_UA, isIncognito = isIncognito)
    }

    fun cancelDownload(id: String) {
        activeJobs.remove(id)?.cancel()
        val current = _downloads.value.firstOrNull { it.id == id } ?: return
        runCatching { File("${current.savePath}.part").delete() }
        upsertAndPublish(
            current.copy(
                status = BrowserDownloadStatus.CANCELLED,
                speedBytesPerSec = 0L,
                etaSeconds = -1L,
                updatedAtMs = System.currentTimeMillis(),
            )
        )
    }

    fun deleteDownloadRecord(id: String, deleteLocalFile: Boolean = false) {
        activeJobs.remove(id)?.cancel()
        val current = _downloads.value.firstOrNull { it.id == id }
        if (current != null && deleteLocalFile) {
            runCatching { File(current.savePath).delete() }
            runCatching { File("${current.savePath}.part").delete() }
        }
        database.deleteDownload(id)
        _downloads.value = _downloads.value.filterNot { it.id == id }
    }

    fun openDownloadedFile(hostContext: Context, item: BrowserDownloadItem): Result<Unit> = runCatching {
        val file = File(item.savePath)
        require(file.exists() && file.length() > 0L) { "文件不存在或已被移除" }
        // Never auto-invoke APK installer from browser download without explicit user awareness
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val mime = item.mimeType.ifBlank { guessMimeType(item.fileName) }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        hostContext.startActivity(Intent.createChooser(intent, "打开文件"))
    }

    fun contentUriFor(item: BrowserDownloadItem): Uri? {
        val file = File(item.savePath)
        if (!file.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    }

    private fun launchDownloadJob(
        initial: BrowserDownloadItem,
        userAgent: String,
        isIncognito: Boolean,
    ) {
        activeJobs[initial.id]?.cancel()
        val job = scope.launch {
            val finalFile = File(initial.savePath)
            val partFile = File("${initial.savePath}.part")
            var currentItem = initial
            try {
                if (!BrowserUrlHandler.isSafeWebUrl(initial.url)) {
                    throw IllegalArgumentException("仅支持 HTTP/HTTPS 链接下载")
                }

                val existingBytes = if (partFile.exists()) partFile.length() else 0L
                val reqBuilder = Request.Builder()
                    .url(initial.url)
                    .header("User-Agent", userAgent.ifBlank { DEFAULT_MOBILE_UA })

                if (existingBytes > 0L) {
                    reqBuilder.header("Range", "bytes=$existingBytes-")
                }

                // Strictly scoped same-origin cookies from isolated browser profile (never cross-domain!)
                val targetHost = BrowserUrlHandler.extractRawHost(initial.url)
                if (!isIncognito && targetHost.isNotBlank()) {
                    val sameOriginCookie = runCatching {
                        privacyManager.getCookieManagerFor(isIncognito = false).getCookie(initial.url)
                    }.getOrNull()
                    if (!sameOriginCookie.isNullOrBlank()) {
                        reqBuilder.header("Cookie", sameOriginCookie)
                    }
                }

                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("服务器返回 HTTP ${resp.code}")
                    }
                    val body = resp.body ?: throw IllegalStateException("响应内容为空")
                    val isPartial = resp.code == 206
                    val acceptRanges = resp.header("Accept-Ranges").orEmpty().contains("bytes", ignoreCase = true)
                    val contentLen = body.contentLength()
                    val totalBytes = when {
                        isPartial && contentLen > 0L -> existingBytes + contentLen
                        !isPartial && contentLen > 0L -> contentLen
                        else -> currentItem.totalBytes
                    }
                    var downloaded = if (isPartial) existingBytes else 0L
                    if (!isPartial && partFile.exists()) {
                        runCatching { partFile.delete() }
                    }

                    currentItem = currentItem.copy(
                        totalBytes = totalBytes,
                        downloadedBytes = downloaded,
                        supportsResume = isPartial || acceptRanges,
                        status = BrowserDownloadStatus.DOWNLOADING,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    upsertAndPublish(currentItem)

                    var windowStartMs = System.currentTimeMillis()
                    var windowBytes = 0L
                    var lastPublishMs = windowStartMs

                    FileOutputStream(partFile, isPartial).use { out ->
                        body.byteStream().use { input ->
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read < 0) break
                                out.write(buf, 0, read)
                                downloaded += read
                                windowBytes += read

                                val now = System.currentTimeMillis()
                                val elapsed = now - lastPublishMs
                                if (elapsed >= 250L) {
                                    val speedElapsed = (now - windowStartMs).coerceAtLeast(1L)
                                    val speedBps = (windowBytes * 1000L) / speedElapsed
                                    val etaSec = if (totalBytes > 0L && speedBps > 0L) {
                                        ((totalBytes - downloaded).coerceAtLeast(0L) / speedBps)
                                    } else -1L
                                    currentItem = currentItem.copy(
                                        downloadedBytes = downloaded,
                                        speedBytesPerSec = speedBps,
                                        etaSeconds = etaSec,
                                        updatedAtMs = now,
                                    )
                                    publishInMemoryOnly(currentItem)
                                    lastPublishMs = now
                                    if (now - windowStartMs >= 2_000L) {
                                        windowStartMs = now
                                        windowBytes = 0L
                                    }
                                }
                            }
                        }
                    }

                    if (finalFile.exists()) finalFile.delete()
                    if (!partFile.renameTo(finalFile)) {
                        partFile.copyTo(finalFile, overwrite = true)
                        partFile.delete()
                    }

                    val completed = currentItem.copy(
                        totalBytes = finalFile.length(),
                        downloadedBytes = finalFile.length(),
                        speedBytesPerSec = 0L,
                        etaSeconds = 0L,
                        status = BrowserDownloadStatus.COMPLETED,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    upsertAndPublish(completed)
                    if (completed.isSupportedEbook) {
                        _completedEbookEvents.tryEmit(completed)
                    }
                }
            } catch (ce: CancellationException) {
                // Pause/cancel updates state explicitly; persist current downloaded bytes
                if (partFile.exists()) {
                    val saved = currentItem.copy(
                        downloadedBytes = partFile.length(),
                        speedBytesPerSec = 0L,
                        etaSeconds = -1L,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    database.upsertDownload(saved)
                }
                throw ce
            } catch (t: Throwable) {
                val failed = currentItem.copy(
                    downloadedBytes = if (partFile.exists()) partFile.length() else currentItem.downloadedBytes,
                    speedBytesPerSec = 0L,
                    etaSeconds = -1L,
                    status = BrowserDownloadStatus.FAILED,
                    errorMessage = t.message?.take(120) ?: "下载失败，请稍后重试",
                    updatedAtMs = System.currentTimeMillis(),
                )
                upsertAndPublish(failed)
            } finally {
                activeJobs.remove(initial.id)
            }
        }
        activeJobs[initial.id] = job
    }

    private fun upsertAndPublish(item: BrowserDownloadItem) {
        database.upsertDownload(item)
        publishInMemoryOnly(item)
    }

    private fun publishInMemoryOnly(item: BrowserDownloadItem) {
        val current = _downloads.value
        val idx = current.indexOfFirst { it.id == item.id }
        _downloads.value = if (idx >= 0) {
            current.toMutableList().apply { this[idx] = item }
        } else {
            listOf(item) + current
        }
    }

    private fun sanitizeUniqueFileName(raw: String): String {
        val clean = raw.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").trim().take(120)
            .ifBlank { "file_${System.currentTimeMillis()}" }
        var candidate = clean
        var suffix = 1
        val dotIdx = clean.lastIndexOf('.')
        val base = if (dotIdx > 0) clean.substring(0, dotIdx) else clean
        val ext = if (dotIdx > 0) clean.substring(dotIdx) else ""
        while (File(downloadsDir, candidate).exists()) {
            candidate = "${base}_($suffix)$ext"
            suffix++
        }
        return candidate
    }

    private fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "epub" -> "application/epub+zip"
            "pdf" -> "application/pdf"
            "txt" -> "text/plain"
            "apk" -> "application/vnd.android.package-archive"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
    }

    companion object {
        private const val DOWNLOADS_DIR_NAME = "browser_downloads"
        const val DEFAULT_MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
