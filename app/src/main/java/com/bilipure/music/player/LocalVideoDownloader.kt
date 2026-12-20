package com.bilipure.music.player

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.bilipure.music.core.network.BiliHttpClient
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.BiliVideoQualityOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer

enum class LocalVideoKind(
    val label: String,
    val shortLabel: String,
    val desc: String,
    val ext: String,
    val mimeType: String,
    val usesVideoQuality: Boolean,
) {
    FULL_MP4(
        label = "完整视频 (MP4)",
        shortLabel = "完整视频",
        desc = "无损合并高清画面与原声，保存至相册 Movies/MikuMiku",
        ext = "mp4",
        mimeType = "video/mp4",
        usesVideoQuality = true,
    ),
    VIDEO_ONLY_MP4(
        label = "无声视频 (仅画面 MP4)",
        shortLabel = "仅画面",
        desc = "仅下载纯净画面流，适合剪辑素材或壁纸",
        ext = "mp4",
        mimeType = "video/mp4",
        usesVideoQuality = true,
    ),
    AUDIO_M4A(
        label = "仅提取音频 (M4A)",
        shortLabel = "仅音频",
        desc = "无损提取原声轨，保存至 Music/MikuMiku",
        ext = "m4a",
        mimeType = "audio/mp4",
        usesVideoQuality = false,
    ),
    COVER_JPG(
        label = "高清封面图 (JPG)",
        shortLabel = "封面图",
        desc = "下载视频原始高清封面，保存至相册 Pictures/MikuMiku",
        ext = "jpg",
        mimeType = "image/jpeg",
        usesVideoQuality = false,
    ),
}

data class LocalVideoDownloadResult(
    val displayName: String,
    val relativeFolder: String,
    val kind: LocalVideoKind,
    val qualityLabel: String,
    val sizeBytes: Long,
)

/**
 * Native Android local video downloader for Little TV:
 * - Downloads Bilibili DASH video/audio streams with automatic CDN mirror fallback
 * - Losslessly muxes video + audio into a standard MP4 via Android's native MediaExtractor + MediaMuxer
 * - Exports cleanly via MediaStore into Movies/LiteMusic, Music/LiteMusic, or Pictures/LiteMusic
 */
class LocalVideoDownloader(
    private val context: Context,
    private val http: BiliHttpClient,
) {
    suspend fun downloadVideo(
        video: BiliVideoItem,
        option: BiliVideoQualityOption,
        kind: LocalVideoKind,
        onProgress: (stage: String, progress: Float) -> Unit = { _, _ -> },
    ): Result<LocalVideoDownloadResult> = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "video_dl_tmp").apply { mkdirs() }
        val stamp = System.currentTimeMillis()
        val videoRaw = File(tempDir, "v_$stamp.m4s")
        val audioRaw = File(tempDir, "a_$stamp.m4s")
        val muxedOut = File(tempDir, "out_$stamp.${kind.ext}")

        try {
            val safeTitle = video.title
                .replace(Regex("""[\\/:*?"<>|]"""), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(56)
                .ifBlank { video.bvid }
            val safeQuality = option.label.replace(Regex("""[\\/:*?"<>|\s]+"""), "")

            when (kind) {
                LocalVideoKind.COVER_JPG -> {
                    val coverUrl = video.coverUrl.trim()
                    if (coverUrl.isBlank()) error("该视频暂无可下载的封面图")
                    onProgress("正在下载高清封面图…", 0.25f)
                    downloadFromCandidates(
                        urls = listOf(coverUrl),
                        dest = muxedOut,
                        useBiliHeaders = false,
                    ) { frac -> onProgress("正在下载高清封面图…", 0.2f + frac * 0.7f) }
                    onProgress("正在保存到相册 Pictures/MikuMiku…", 0.94f)
                    val fileName = "${safeTitle}_封面.jpg"
                    exportToPublicStore(
                        source = muxedOut,
                        displayName = fileName,
                        mimeType = kind.mimeType,
                        targetBucket = PublicBucket.PICTURES,
                    )
                    onProgress("下载完成", 1f)
                    return@withContext Result.success(
                        LocalVideoDownloadResult(
                            displayName = fileName,
                            relativeFolder = "Pictures/MikuMiku",
                            kind = kind,
                            qualityLabel = "高清原图",
                            sizeBytes = muxedOut.length(),
                        )
                    )
                }

                LocalVideoKind.AUDIO_M4A -> {
                    val audioUrls = (listOf(option.audioUrl) + option.audioBackups).filter { it.isNotBlank() }.distinct()
                    if (audioUrls.isEmpty()) error("当前流为合并格式，请切换为「完整视频」下载")
                    onProgress("正在下载原声音轨…", 0.06f)
                    downloadFromCandidates(
                        urls = audioUrls,
                        dest = audioRaw,
                        useBiliHeaders = true,
                    ) { frac -> onProgress("正在下载音频 ${(frac * 100).toInt()}%…", 0.06f + frac * 0.74f) }

                    onProgress("正在封装标准 M4A…", 0.84f)
                    val readyFile = if (remuxSingleTrack(audioRaw, muxedOut, wantVideo = false)) muxedOut else audioRaw
                    onProgress("正在保存到 Music/MikuMiku…", 0.94f)
                    val fileName = "${safeTitle}.m4a"
                    exportToPublicStore(
                        source = readyFile,
                        displayName = fileName,
                        mimeType = kind.mimeType,
                        targetBucket = PublicBucket.MUSIC,
                    )
                    onProgress("下载完成", 1f)
                    return@withContext Result.success(
                        LocalVideoDownloadResult(
                            displayName = fileName,
                            relativeFolder = "Music/MikuMiku",
                            kind = kind,
                            qualityLabel = "原声音轨",
                            sizeBytes = readyFile.length(),
                        )
                    )
                }

                LocalVideoKind.VIDEO_ONLY_MP4 -> {
                    val videoUrls = (listOf(option.videoUrl) + option.videoBackups).filter { it.isNotBlank() }.distinct()
                    if (videoUrls.isEmpty()) error("未获取到可下载的视频流")
                    onProgress("正在下载画面流 (${option.label})…", 0.05f)
                    downloadFromCandidates(
                        urls = videoUrls,
                        dest = videoRaw,
                        useBiliHeaders = true,
                    ) { frac -> onProgress("正在下载画面 ${(frac * 100).toInt()}%…", 0.05f + frac * 0.75f) }

                    onProgress("正在封装无声 MP4…", 0.84f)
                    val readyFile = if (remuxSingleTrack(videoRaw, muxedOut, wantVideo = true)) muxedOut else videoRaw
                    onProgress("正在保存到 Movies/MikuMiku…", 0.95f)
                    val fileName = "${safeTitle}_${safeQuality}_仅画面.mp4"
                    exportToPublicStore(
                        source = readyFile,
                        displayName = fileName,
                        mimeType = kind.mimeType,
                        targetBucket = PublicBucket.MOVIES,
                    )
                    onProgress("下载完成", 1f)
                    return@withContext Result.success(
                        LocalVideoDownloadResult(
                            displayName = fileName,
                            relativeFolder = "Movies/MikuMiku",
                            kind = kind,
                            qualityLabel = option.label,
                            sizeBytes = readyFile.length(),
                        )
                    )
                }

                LocalVideoKind.FULL_MP4 -> {
                    val videoUrls = (listOf(option.videoUrl) + option.videoBackups).filter { it.isNotBlank() }.distinct()
                    val audioUrls = (listOf(option.audioUrl) + option.audioBackups).filter { it.isNotBlank() }.distinct()
                    if (videoUrls.isEmpty()) error("未获取到可下载的视频流")

                    val finalFile: File
                    if (option.isMuxedDurl || audioUrls.isEmpty()) {
                        onProgress("正在下载视频 (${option.label})…", 0.05f)
                        downloadFromCandidates(
                            urls = videoUrls,
                            dest = muxedOut,
                            useBiliHeaders = true,
                        ) { frac -> onProgress("正在下载视频 ${(frac * 100).toInt()}%…", 0.05f + frac * 0.85f) }
                        finalFile = muxedOut
                    } else {
                        onProgress("正在下载视频画面 (${option.label})…", 0.04f)
                        downloadFromCandidates(
                            urls = videoUrls,
                            dest = videoRaw,
                            useBiliHeaders = true,
                        ) { frac -> onProgress("正在下载视频画面 ${(frac * 100).toInt()}%…", 0.04f + frac * 0.62f) }

                        onProgress("正在下载配套原声音轨…", 0.68f)
                        downloadFromCandidates(
                            urls = audioUrls,
                            dest = audioRaw,
                            useBiliHeaders = true,
                        ) { frac -> onProgress("正在下载音轨 ${(frac * 100).toInt()}%…", 0.68f + frac * 0.14f) }

                        onProgress("正在无损合并音视频为 MP4…", 0.85f)
                        if (!muxVideoAndAudioToMp4(videoRaw, audioRaw, muxedOut)) {
                            error("音视频合并封装失败，请切换较低清晰度（如 1080P/720P）重试")
                        }
                        finalFile = muxedOut
                    }

                    onProgress("正在保存到相册 Movies/MikuMiku…", 0.95f)
                    val fileName = "${safeTitle}_${safeQuality}.mp4"
                    exportToPublicStore(
                        source = finalFile,
                        displayName = fileName,
                        mimeType = kind.mimeType,
                        targetBucket = PublicBucket.MOVIES,
                    )
                    onProgress("下载完成", 1f)
                    return@withContext Result.success(
                        LocalVideoDownloadResult(
                            displayName = fileName,
                            relativeFolder = "Movies/MikuMiku",
                            kind = kind,
                            qualityLabel = option.label,
                            sizeBytes = finalFile.length(),
                        )
                    )
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            runCatching { videoRaw.delete() }
            runCatching { audioRaw.delete() }
            runCatching { muxedOut.delete() }
        }
    }

    private suspend fun downloadFromCandidates(
        urls: List<String>,
        dest: File,
        useBiliHeaders: Boolean,
        onFraction: (Float) -> Unit,
    ) {
        val client = if (useBiliHeaders) http.mediaClient else http.externalClient
        var lastErr: Throwable? = null
        for (url in urls) {
            currentCoroutineContext().ensureActive()
            try {
                val req = Request.Builder().url(url).get().build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val body = resp.body ?: error("响应体为空")
                    val total = body.contentLength()
                    body.byteStream().use { input ->
                        FileOutputStream(dest).use { out ->
                            val buf = ByteArray(32 * 1024)
                            var readSoFar = 0L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                readSoFar += n
                                if (total > 0L) {
                                    onFraction((readSoFar.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                            out.flush()
                        }
                    }
                }
                if (dest.exists() && dest.length() > 1024L) return
            } catch (ce: CancellationException) {
                runCatching { dest.delete() }
                throw ce
            } catch (e: Throwable) {
                lastErr = e
                runCatching { dest.delete() }
            }
        }
        throw (lastErr ?: IllegalStateException("文件下载失败，请稍后重试"))
    }

    private fun muxVideoAndAudioToMp4(videoFile: File, audioFile: File, outFile: File): Boolean {
        val vExtractor = MediaExtractor()
        val aExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            vExtractor.setDataSource(videoFile.absolutePath)
            val vTrackIdx = findTrackIndex(vExtractor, "video/") ?: return false
            vExtractor.selectTrack(vTrackIdx)
            val vFormat = vExtractor.getTrackFormat(vTrackIdx)

            aExtractor.setDataSource(audioFile.absolutePath)
            val aTrackIdx = findTrackIndex(aExtractor, "audio/")
            val aFormat = aTrackIdx?.let {
                aExtractor.selectTrack(it)
                aExtractor.getTrackFormat(it)
            }

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxVideoTrack = muxer.addTrack(vFormat)
            val muxAudioTrack = if (aFormat != null) muxer.addTrack(aFormat) else -1
            muxer.start()

            copySamples(vExtractor, muxer, muxVideoTrack, bufferCapacity = 1024 * 1024)
            if (muxAudioTrack >= 0) {
                copySamples(aExtractor, muxer, muxAudioTrack, bufferCapacity = 256 * 1024)
            }

            muxer.stop()
            outFile.exists() && outFile.length() > 4096L
        } catch (_: Throwable) {
            runCatching { outFile.delete() }
            false
        } finally {
            runCatching { muxer?.release() }
            runCatching { vExtractor.release() }
            runCatching { aExtractor.release() }
        }
    }

    private fun remuxSingleTrack(srcFile: File, outFile: File, wantVideo: Boolean): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            extractor.setDataSource(srcFile.absolutePath)
            val prefix = if (wantVideo) "video/" else "audio/"
            val trackIdx = findTrackIndex(extractor, prefix) ?: return false
            extractor.selectTrack(trackIdx)
            val format = extractor.getTrackFormat(trackIdx)
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxTrack = muxer.addTrack(format)
            muxer.start()
            copySamples(extractor, muxer, muxTrack, bufferCapacity = if (wantVideo) 1024 * 1024 else 256 * 1024)
            muxer.stop()
            outFile.exists() && outFile.length() > 4096L
        } catch (_: Throwable) {
            runCatching { outFile.delete() }
            false
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun findTrackIndex(extractor: MediaExtractor, mimePrefix: String): Int? {
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(mimePrefix, ignoreCase = true)) return i
        }
        return null
    }

    private fun copySamples(
        extractor: MediaExtractor,
        muxer: MediaMuxer,
        muxTrackIndex: Int,
        bufferCapacity: Int,
    ) {
        val buffer = ByteBuffer.allocateDirect(bufferCapacity)
        val info = MediaCodec.BufferInfo()
        var lastPts = -1L
        while (true) {
            info.offset = 0
            val sampleSize = extractor.readSampleData(buffer, 0)
            if (sampleSize < 0) break
            info.size = sampleSize
            val rawPts = extractor.sampleTime.coerceAtLeast(0L)
            info.presentationTimeUs = if (rawPts <= lastPts) lastPts + 1L else rawPts
            lastPts = info.presentationTimeUs
            var flags = 0
            val sampleFlags = extractor.sampleFlags
            if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                flags = flags or MediaCodec.BUFFER_FLAG_KEY_FRAME
            }
            info.flags = flags
            muxer.writeSampleData(muxTrackIndex, buffer, info)
            extractor.advance()
        }
    }

    private enum class PublicBucket { MOVIES, MUSIC, PICTURES }

    private fun exportToPublicStore(
        source: File,
        displayName: String,
        mimeType: String,
        targetBucket: PublicBucket,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val (collection, relPath) = when (targetBucket) {
                PublicBucket.MOVIES -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MOVIES}/MikuMiku"
                PublicBucket.MUSIC -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MUSIC}/MikuMiku"
                PublicBucket.PICTURES -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/MikuMiku"
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: error("无法在系统媒体库创建目标文件")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    copyFileToStream(source, out)
                } ?: error("无法打开目标文件写入流")
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            val baseDir = when (targetBucket) {
                PublicBucket.MOVIES -> context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                PublicBucket.MUSIC -> context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
                PublicBucket.PICTURES -> context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
            } ?: context.filesDir
            val folder = File(baseDir, "MikuMiku").apply { mkdirs() }
            val dst = File(folder, displayName)
            FileOutputStream(dst).use { out -> copyFileToStream(source, out) }
        }
    }

    private fun copyFileToStream(source: File, out: OutputStream) {
        FileInputStream(source).use { input ->
            val buf = ByteArray(32 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
            }
            out.flush()
        }
    }
}
