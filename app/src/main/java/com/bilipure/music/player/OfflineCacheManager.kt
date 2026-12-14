package com.bilipure.music.player

import android.content.Context
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.network.BiliHttpClient
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.core.storage.LibraryRepository
import com.bilipure.music.core.storage.OfflineRecord
import com.bilipure.music.domain.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

/**
 * Downloads Bilibili DASH audio streams for offline listening with progress tracking.
 */
class OfflineCacheManager(
    context: Context,
    private val http: BiliHttpClient,
    private val api: BiliApiService,
    private val library: LibraryRepository,
    private val prefs: AppPreferences,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val offlineDir = File(context.filesDir, "offline_audio").apply { mkdirs() }

    // track.uniqueKey -> progress in 0f..1f
    private val _downloadingProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val downloadingProgress: StateFlow<Map<String, Float>> = _downloadingProgress.asStateFlow()

    fun isCached(track: Track): Boolean = library.getOfflineFile(track) != null

    fun downloadTrack(track: Track, onComplete: ((Result<File>) -> Unit)? = null) {
        val key = track.uniqueKey
        if (_downloadingProgress.value.containsKey(key)) return
        if (isCached(track)) {
            library.getOfflineFile(track)?.let { onComplete?.invoke(Result.success(it)) }
            return
        }

        updateProgress(key, 0.02f)
        scope.launch {
            val result = runCatching {
                val effectiveTrack = if (track.cid <= 0L) {
                    val detail = api.getVideoDetail(track.bvid)
                    track.copy(cid = detail.cid, aid = detail.aid, durationSec = detail.durationSec)
                } else {
                    track
                }
                val stream = api.resolveAudioStream(
                    bvid = effectiveTrack.bvid,
                    cid = effectiveTrack.cid,
                    preferredQuality = prefs.audioQuality.value,
                )
                val ext = if (stream.qualityId == 30251 || stream.mimeType.contains("flac", true)) "flac" else "m4a"
                val safeName = effectiveTrack.uniqueKey.replace(Regex("[^A-Za-z0-9_-]"), "_")
                val partFile = File(offlineDir, "$safeName.$ext.part")
                val finalFile = File(offlineDir, "$safeName.$ext")

                val urls = listOf(stream.url) + stream.backupUrls
                var downloaded = false
                var lastErr: Throwable? = null
                for (candidateUrl in urls) {
                    try {
                        val req = Request.Builder().url(candidateUrl).get().build()
                        http.mediaClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) error("HTTP ${resp.code}")
                            val body = resp.body ?: error("Empty response body")
                            val totalBytes = body.contentLength()
                            body.byteStream().use { input ->
                                FileOutputStream(partFile).use { output ->
                                    val buffer = ByteArray(16 * 1024)
                                    var readSoFar = 0L
                                    var read: Int
                                    while (input.read(buffer).also { read = it } != -1) {
                                        output.write(buffer, 0, read)
                                        readSoFar += read
                                        if (totalBytes > 0L) {
                                            updateProgress(key, (readSoFar.toFloat() / totalBytes.toFloat()).coerceIn(0.05f, 0.99f))
                                        }
                                    }
                                    output.flush()
                                }
                            }
                        }
                        downloaded = true
                        break
                    } catch (e: Throwable) {
                        lastErr = e
                        partFile.delete()
                    }
                }
                if (!downloaded) throw (lastErr ?: IllegalStateException("音频下载失败"))

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
                library.saveOfflineRecord(
                    OfflineRecord(
                        track = effectiveTrack,
                        filePath = finalFile.absolutePath,
                        qualityLabel = stream.qualityLabel,
                        fileSizeBytes = finalFile.length(),
                        downloadedAt = System.currentTimeMillis(),
                    )
                )
                finalFile
            }
            removeProgress(key)
            onComplete?.invoke(result)
        }
    }

    private fun updateProgress(key: String, progress: Float) {
        _downloadingProgress.value = _downloadingProgress.value + (key to progress)
    }

    private fun removeProgress(key: String) {
        _downloadingProgress.value = _downloadingProgress.value - key
    }
}
