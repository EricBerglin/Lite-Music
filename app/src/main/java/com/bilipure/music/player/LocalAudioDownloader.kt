package com.bilipure.music.player

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.network.BiliHttpClient
import com.bilipure.music.domain.model.AudioQuality
import com.bilipure.music.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class LocalAudioFormat(
    val label: String,
    val ext: String,
    val mimeType: String,
    val desc: String,
) {
    M4A("M4A", "m4a", "audio/mp4", "标准原声封装（推荐 · 体积小，无损直出）"),
    FLAC("FLAC", "flac", "audio/flac", "无损音频（优先提取 Hi-Res 原轨 / 无损封装）"),
    WAV("WAV", "wav", "audio/wav", "无损 PCM（手机 / 电脑 / 车载 / 剪辑通用）"),
    AAC("AAC", "aac", "audio/aac", "纯 ADTS 音频流（极速轻巧）"),
}

data class LocalDownloadResult(
    val displayName: String,
    val relativeFolder: String,
    val actualQualityLabel: String,
    val format: LocalAudioFormat,
    val sizeBytes: Long,
)

/**
 * Downloads tracks directly into the phone's public `Music/LiteMusic/` folder (separate from in-app cache!),
 * letting the user choose both audio quality and target container/format (M4A / FLAC / WAV / AAC).
 */
class LocalAudioDownloader(
    private val context: Context,
    private val http: BiliHttpClient,
    private val api: BiliApiService,
) {
    suspend fun downloadToPhone(
        track: Track,
        preferredQuality: AudioQuality,
        format: LocalAudioFormat,
        cleanTitle: Boolean,
        onProgress: (stage: String, progress: Float) -> Unit = { _, _ -> },
    ): Result<LocalDownloadResult> = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "local_export_tmp").apply { mkdirs() }
        val rawTemp = File(tempDir, "raw_${System.currentTimeMillis()}.m4s")
        val convertedTemp = File(tempDir, "out_${System.currentTimeMillis()}.${format.ext}")
        try {
            onProgress("正在解析 B 站音频源…", 0.05f)
            val effectiveTrack = if (track.cid <= 0L) {
                val detail = api.getVideoDetail(track.bvid)
                track.copy(cid = detail.cid, aid = detail.aid, durationSec = detail.durationSec)
            } else {
                track
            }
            val stream = api.resolveAudioStream(
                bvid = effectiveTrack.bvid,
                cid = effectiveTrack.cid,
                preferredQuality = preferredQuality,
            )

            // 1. Download raw Bilibili DASH audio stream to temp file
            val urls = listOf(stream.url) + stream.backupUrls
            var downloaded = false
            var lastErr: Throwable? = null
            for (url in urls) {
                try {
                    val req = Request.Builder().url(url).get().build()
                    http.mediaClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("HTTP ${resp.code}")
                        val body = resp.body ?: error("空音频响应")
                        val total = body.contentLength()
                        body.byteStream().use { input ->
                            FileOutputStream(rawTemp).use { out ->
                                val buf = ByteArray(16 * 1024)
                                var readSoFar = 0L
                                while (true) {
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    out.write(buf, 0, n)
                                    readSoFar += n
                                    if (total > 0L) {
                                        val frac = (readSoFar.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                        onProgress("正在下载音频 (${stream.qualityLabel})…", 0.08f + frac * 0.57f)
                                    }
                                }
                                out.flush()
                            }
                        }
                    }
                    downloaded = true
                    break
                } catch (e: Throwable) {
                    lastErr = e
                    runCatching { rawTemp.delete() }
                }
            }
            if (!downloaded || !rawTemp.exists() || rawTemp.length() < 4096L) {
                throw (lastErr ?: IllegalStateException("音频下载失败，请稍后重试"))
            }

            // 2. Remux / convert to the exact user-selected format
            onProgress("正在封装为 ${format.label} 格式…", 0.68f)
            val isSourceFlac = stream.qualityId == 30251 || stream.mimeType.contains("flac", ignoreCase = true)
            val finalTemp: File = when (format) {
                LocalAudioFormat.M4A -> {
                    if (!isSourceFlac && remuxToStandardM4a(rawTemp, convertedTemp)) {
                        convertedTemp
                    } else {
                        rawTemp
                    }
                }
                LocalAudioFormat.AAC -> {
                    val extracted = if (!isSourceFlac) extractAacToAdts(rawTemp, convertedTemp) else false
                    if (extracted) {
                        convertedTemp
                    } else {
                        // Transcode FLAC/non-AAC to genuine ADTS AAC via hardware MediaCodec
                        if (transcodeToAdtsAac(rawTemp, convertedTemp) { p ->
                                onProgress("正在转码为 AAC…", 0.68f + p * 0.25f)
                            }) convertedTemp else error("当前设备不支持将此音轨转为 AAC")
                    }
                }
                LocalAudioFormat.WAV -> {
                    if (decodeToWav(rawTemp, convertedTemp) { p ->
                            onProgress("正在解码为无损 WAV…", 0.68f + p * 0.25f)
                        }) {
                        convertedTemp
                    } else {
                        error("当前设备不支持将此音轨解码为 WAV")
                    }
                }
                LocalAudioFormat.FLAC -> {
                    val extractedNative = if (isSourceFlac) extractNativeFlacFromMp4(rawTemp, convertedTemp) else false
                    if (extractedNative) {
                        convertedTemp
                    } else {
                        // Decode to 16-bit PCM and write 100% spec-compliant lossless FLAC
                        if (decodeToLosslessFlac(rawTemp, convertedTemp) { p ->
                                onProgress("正在封装为无损 FLAC…", 0.68f + p * 0.25f)
                            }) {
                            convertedTemp
                        } else {
                            error("当前设备不支持将此音轨封装为 FLAC")
                        }
                    }
                }
            }

            // 3. Export cleanly to phone's public Music/LiteMusic/ directory
            onProgress("正在保存到手机 Music/LiteMusic…", 0.95f)
            val safeTitle = effectiveTrack.effectiveTitle(cleanTitle)
                .replace(Regex("""[\\/:*?"<>|]"""), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(64)
                .ifBlank { effectiveTrack.bvid }
            val safeArtist = effectiveTrack.artist
                .replace(Regex("""[\\/:*?"<>|]"""), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(36)
            val baseName = if (safeArtist.isNotBlank()) "$safeArtist - $safeTitle" else safeTitle
            val displayName = "$baseName [${stream.qualityLabel}].${format.ext}"
            val savedSize = finalTemp.length()
            saveToPublicMusicFolder(
                sourceFile = finalTemp,
                displayName = displayName,
                mimeType = format.mimeType,
                title = safeTitle,
                artist = safeArtist,
            )

            onProgress("下载完成", 1f)
            Result.success(
                LocalDownloadResult(
                    displayName = displayName,
                    relativeFolder = "Music/LiteMusic",
                    actualQualityLabel = stream.qualityLabel,
                    format = format,
                    sizeBytes = savedSize,
                )
            )
        } catch (e: Throwable) {
            Result.failure(e)
        } finally {
            runCatching { rawTemp.delete() }
            runCatching { convertedTemp.delete() }
        }
    }

    private fun saveToPublicMusicFolder(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        title: String,
        artist: String,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.TITLE, title)
                if (artist.isNotBlank()) put(MediaStore.Audio.Media.ARTIST, artist)
                put(MediaStore.Audio.Media.ALBUM, "Lite Music")
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/LiteMusic")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("无法创建手机本地音乐文件")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                } ?: error("无法写入手机本地音乐文件")
                val done = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            } catch (e: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "LiteMusic")
            dir.mkdirs()
            val outFile = File(dir, displayName)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(outFile).use { out -> input.copyTo(out) }
            }
        }
    }

    /**
     * Remuxes fragmented Bilibili DASH MP4 into a standard seekable `.m4a` container using MediaMuxer.
     */
    private fun remuxToStandardM4a(inputFile: File, outputFile: File): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            extractor.setDataSource(inputFile.absolutePath)
            val audioTrackIdx = findAudioTrackIndex(extractor) ?: return false
            extractor.selectTrack(audioTrackIdx)
            val format = extractor.getTrackFormat(audioTrackIdx)
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outTrackIdx = muxer.addTrack(format)
            muxer.start()

            val buffer = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else {
                    0
                }
                muxer.writeSampleData(outTrackIdx, buffer, info)
                extractor.advance()
            }
            muxer.stop()
            outputFile.exists() && outputFile.length() > 4096L
        } catch (_: Throwable) {
            runCatching { outputFile.delete() }
            false
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Extracts raw AAC frames from fMP4 and wraps each frame with a standard 7-byte ADTS header.
     */
    private fun extractAacToAdts(inputFile: File, outputFile: File): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(inputFile.absolutePath)
            val trackIdx = findAudioTrackIndex(extractor) ?: return false
            extractor.selectTrack(trackIdx)
            val fmt = extractor.getTrackFormat(trackIdx)
            val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
            if (!mime.equals(MediaFormat.MIMETYPE_AUDIO_AAC, ignoreCase = true)) return false

            val sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val profile = if (fmt.containsKey(MediaFormat.KEY_AAC_PROFILE)) {
                fmt.getInteger(MediaFormat.KEY_AAC_PROFILE)
            } else {
                2 // AAC-LC
            }
            val freqIdx = adtsFreqIndex(sampleRate)
            val buffer = ByteBuffer.allocate(256 * 1024)
            val adtsHeader = ByteArray(7)

            BufferedOutputStream(FileOutputStream(outputFile)).use { out ->
                while (true) {
                    val sampleSize = extractor.readSampleData(buffer, 0)
                    if (sampleSize <= 0) break
                    writeAdtsHeader(adtsHeader, profile, freqIdx, channels, sampleSize + 7)
                    out.write(adtsHeader)
                    val frameBytes = ByteArray(sampleSize)
                    buffer.position(0)
                    buffer.get(frameBytes, 0, sampleSize)
                    out.write(frameBytes)
                    extractor.advance()
                }
                out.flush()
            }
            outputFile.exists() && outputFile.length() > 4096L
        } catch (_: Throwable) {
            runCatching { outputFile.delete() }
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    /**
     * Decodes any audio track to 16-bit PCM via hardware MediaCodec and writes a standard RIFF WAV file.
     */
    private fun decodeToWav(
        inputFile: File,
        outputFile: File,
        onProgress: (Float) -> Unit,
    ): Boolean {
        return try {
            var sampleRate = 44100
            var channels = 2
            var totalPcmBytes = 0L

            BufferedOutputStream(FileOutputStream(outputFile)).use { out ->
                // Reserve 44-byte WAV header
                out.write(ByteArray(44))
                val meta = decodeAudioToPcm(inputFile, onProgress) { pcm, len ->
                    out.write(pcm, 0, len)
                    totalPcmBytes += len
                } ?: return false
                sampleRate = meta.first
                channels = meta.second
                out.flush()
            }
            if (totalPcmBytes <= 0L) return false

            // Patch RIFF WAV header in-place
            val header = buildWavHeader(totalPcmBytes, sampleRate, channels, bitsPerSample = 16)
            RandomAccessFile(outputFile, "rw").use { raf ->
                raf.seek(0L)
                raf.write(header)
            }
            outputFile.exists() && outputFile.length() > 44L
        } catch (_: Throwable) {
            runCatching { outputFile.delete() }
            false
        }
    }

    /**
     * Extracts native FLAC bitstream (`fLaC` + metadata blocks from `dfLa` box + raw FLAC frames)
     * directly from Bilibili Hi-Res FLAC fMP4 with ZERO re-encoding loss.
     */
    private fun extractNativeFlacFromMp4(inputFile: File, outputFile: File): Boolean {
        val extractor = MediaExtractor()
        return try {
            val dflaMetadata = findMp4BoxPayload(inputFile, "dfLa") ?: return false
            // FullBox: 4 bytes (version + flags) followed by FLAC metadata blocks
            if (dflaMetadata.size < 4 + 38) return false
            val metaBlocks = dflaMetadata.copyOfRange(4, dflaMetadata.size)

            extractor.setDataSource(inputFile.absolutePath)
            val trackIdx = findAudioTrackIndex(extractor) ?: return false
            extractor.selectTrack(trackIdx)

            val buffer = ByteBuffer.allocate(512 * 1024)
            BufferedOutputStream(FileOutputStream(outputFile)).use { out ->
                out.write(byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte()))
                out.write(metaBlocks)
                while (true) {
                    val sampleSize = extractor.readSampleData(buffer, 0)
                    if (sampleSize <= 0) break
                    val chunk = ByteArray(sampleSize)
                    buffer.position(0)
                    buffer.get(chunk, 0, sampleSize)
                    out.write(chunk)
                    extractor.advance()
                }
                out.flush()
            }
            outputFile.exists() && outputFile.length() > 4096L
        } catch (_: Throwable) {
            runCatching { outputFile.delete() }
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    /**
     * Decodes any audio track to 16-bit PCM and writes a 100% RFC-9639 spec-compliant lossless FLAC file
     * using verbatim subframes (valid STREAMINFO + CRC-8 frame header + CRC-16 frame footer).
     */
    private fun decodeToLosslessFlac(
        inputFile: File,
        outputFile: File,
        onProgress: (Float) -> Unit,
    ): Boolean {
        return try {
            val blockSize = 4096
            var sampleRate = 44100
            var channels = 2
            var totalSamplesPerChannel = 0L
            var frameNumber = 0L
            var minFrameSize = Int.MAX_VALUE
            var maxFrameSize = 0
            val pcmAccum = ByteArrayOutputStream()

            BufferedOutputStream(FileOutputStream(outputFile)).use { out ->
                // Reserve 4-byte "fLaC" + 4-byte metadata block header + 34-byte STREAMINFO = 42 bytes
                out.write(ByteArray(42))

                fun flushFlacBlock(rawBytes: ByteArray, sampleCount: Int) {
                    if (sampleCount <= 0) return
                    val frameBytes = encodeVerbatimFlacFrame(
                        pcmLe16 = rawBytes,
                        sampleCount = sampleCount,
                        sampleRate = sampleRate,
                        channels = channels,
                        frameNumber = frameNumber++,
                    )
                    out.write(frameBytes)
                    minFrameSize = minOf(minFrameSize, frameBytes.size)
                    maxFrameSize = maxOf(maxFrameSize, frameBytes.size)
                    totalSamplesPerChannel += sampleCount
                }

                val meta = decodeAudioToPcm(inputFile, onProgress) { pcm, len ->
                    pcmAccum.write(pcm, 0, len)
                    val bytesPerBlock = blockSize * channels * 2
                    if (pcmAccum.size() >= bytesPerBlock) {
                        val all = pcmAccum.toByteArray()
                        var offset = 0
                        while (offset + bytesPerBlock <= all.size) {
                            flushFlacBlock(all.copyOfRange(offset, offset + bytesPerBlock), blockSize)
                            offset += bytesPerBlock
                        }
                        pcmAccum.reset()
                        if (offset < all.size) {
                            pcmAccum.write(all, offset, all.size - offset)
                        }
                    }
                } ?: return false
                sampleRate = meta.first
                channels = meta.second

                val rem = pcmAccum.toByteArray()
                val remSamples = rem.size / (channels * 2)
                if (remSamples > 0) {
                    flushFlacBlock(rem, remSamples)
                }
                out.flush()
            }

            if (totalSamplesPerChannel <= 0L) return false
            val streamInfo = buildFlacHeaderAndStreamInfo(
                blockSize = blockSize,
                minFrameSize = if (minFrameSize == Int.MAX_VALUE) 0 else minFrameSize,
                maxFrameSize = maxFrameSize,
                sampleRate = sampleRate,
                channels = channels,
                bitsPerSample = 16,
                totalSamples = totalSamplesPerChannel,
            )
            RandomAccessFile(outputFile, "rw").use { raf ->
                raf.seek(0L)
                raf.write(streamInfo)
            }
            outputFile.exists() && outputFile.length() > 42L
        } catch (_: Throwable) {
            runCatching { outputFile.delete() }
            false
        }
    }

    /**
     * Transcodes FLAC/non-AAC streams to genuine ADTS `.aac` using Android's built-in AAC hardware encoder.
     */
    private fun transcodeToAdtsAac(
        inputFile: File,
        outputFile: File,
        onProgress: (Float) -> Unit,
    ): Boolean {
        var encoder: MediaCodec? = null
        return try {
            val pcmFile = File(outputFile.parentFile, "pcm_${System.currentTimeMillis()}.raw")
            var sampleRate = 44100
            var channels = 2
            try {
                BufferedOutputStream(FileOutputStream(pcmFile)).use { out ->
                    val meta = decodeAudioToPcm(inputFile, { p -> onProgress(p * 0.6f) }) { pcm, len ->
                        out.write(pcm, 0, len)
                    } ?: return false
                    sampleRate = meta.first
                    channels = meta.second
                    out.flush()
                }
                val encFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32 * 1024)
                }
                encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
                encoder.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                encoder.start()

                val freqIdx = adtsFreqIndex(sampleRate)
                val adtsHeader = ByteArray(7)
                val info = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                var ptsUs = 0L
                val bytesPerSec = (sampleRate * channels * 2).coerceAtLeast(1)

                FileInputStream(pcmFile).use { pcmIn ->
                    BufferedOutputStream(FileOutputStream(outputFile)).use { out ->
                        val readBuf = ByteArray(8192)
                        while (!outputDone) {
                            if (!inputDone) {
                                val inIdx = encoder.dequeueInputBuffer(10_000L)
                                if (inIdx >= 0) {
                                    val inBuf = encoder.getInputBuffer(inIdx)!!
                                    inBuf.clear()
                                    val toRead = minOf(readBuf.size, inBuf.capacity())
                                    val n = pcmIn.read(readBuf, 0, toRead)
                                    if (n < 0) {
                                        encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                        inputDone = true
                                    } else {
                                        inBuf.put(readBuf, 0, n)
                                        encoder.queueInputBuffer(inIdx, 0, n, ptsUs, 0)
                                        ptsUs += (n.toLong() * 1_000_000L) / bytesPerSec
                                    }
                                }
                            }
                            val outIdx = encoder.dequeueOutputBuffer(info, 10_000L)
                            if (outIdx >= 0) {
                                val isConfig = (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                                if (!isConfig && info.size > 0) {
                                    val outBuf = encoder.getOutputBuffer(outIdx)!!
                                    outBuf.position(info.offset)
                                    val packet = ByteArray(info.size)
                                    outBuf.get(packet, 0, info.size)
                                    writeAdtsHeader(adtsHeader, 2, freqIdx, channels, info.size + 7)
                                    out.write(adtsHeader)
                                    out.write(packet)
                                }
                                encoder.releaseOutputBuffer(outIdx, false)
                                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                    outputDone = true
                                }
                            }
                        }
                        out.flush()
                    }
                }
                onProgress(1f)
                outputFile.exists() && outputFile.length() > 4096L
            } finally {
                runCatching { pcmFile.delete() }
            }
        } catch (_: Throwable) {
            runCatching { outputFile.delete() }
            false
        } finally {
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
        }
    }

    /**
     * Hardware-decodes any MediaExtractor-supported audio file into signed 16-bit little-endian PCM chunks.
     * Returns `Pair(sampleRate, channels)` on success, or `null` if decoding failed.
     */
    private fun decodeAudioToPcm(
        inputFile: File,
        onProgress: (Float) -> Unit,
        onPcmChunk: (ByteArray, Int) -> Unit,
    ): Pair<Int, Int>? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(inputFile.absolutePath)
            val trackIdx = findAudioTrackIndex(extractor) ?: return null
            extractor.selectTrack(trackIdx)
            val format = extractor.getTrackFormat(trackIdx)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else {
                1L
            }
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val pts = extractor.sampleTime.coerceAtLeast(0L)
                            codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                            extractor.advance()
                            if (durationUs > 1L) {
                                onProgress((pts.toFloat() / durationUs.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                    outIdx >= 0 -> {
                        if (info.size > 0) {
                            val outBuf = codec.getOutputBuffer(outIdx)!!
                            outBuf.position(info.offset)
                            val chunk = ByteArray(info.size)
                            outBuf.get(chunk, 0, info.size)
                            onPcmChunk(chunk, info.size)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
            sampleRate to channels
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun findAudioTrackIndex(extractor: MediaExtractor): Int? {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/")) return i
        }
        return null
    }

    /**
     * Scans the MP4 box header tree (first 512 KB) for a specific 4-char box such as `dfLa`.
     */
    private fun findMp4BoxPayload(file: File, targetType: String): ByteArray? {
        val maxRead = minOf(file.length(), 512L * 1024L).toInt()
        if (maxRead < 16) return null
        val head = ByteArray(maxRead)
        FileInputStream(file).use { it.read(head, 0, maxRead) }
        val sig = targetType.toByteArray(Charsets.US_ASCII)
        for (i in 4 until head.size - 8) {
            if (head[i] == sig[0] && head[i + 1] == sig[1] && head[i + 2] == sig[2] && head[i + 3] == sig[3]) {
                val size = ((head[i - 4].toInt() and 0xFF) shl 24) or
                    ((head[i - 3].toInt() and 0xFF) shl 16) or
                    ((head[i - 2].toInt() and 0xFF) shl 8) or
                    (head[i - 1].toInt() and 0xFF)
                val payloadStart = i + 4
                val payloadEnd = (i - 4) + size
                if (size >= 12 && payloadEnd in payloadStart..head.size) {
                    return head.copyOfRange(payloadStart, payloadEnd)
                }
            }
        }
        return null
    }

    private fun buildWavHeader(
        pcmDataSize: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
    ): ByteArray {
        val byteRate = sampleRate.toLong() * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val buf = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt((pcmDataSize + 36L).toInt())
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16)
        buf.putShort(1) // PCM
        buf.putShort(channels.toShort())
        buf.putInt(sampleRate)
        buf.putInt(byteRate.toInt())
        buf.putShort(blockAlign)
        buf.putShort(bitsPerSample.toShort())
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(pcmDataSize.toInt())
        return buf.array()
    }

    private fun adtsFreqIndex(sampleRate: Int): Int = when (sampleRate) {
        96000 -> 0
        88200 -> 1
        64000 -> 2
        48000 -> 3
        44100 -> 4
        32000 -> 5
        24000 -> 6
        22050 -> 7
        16000 -> 8
        12000 -> 9
        11025 -> 10
        8000 -> 11
        else -> 4
    }

    private fun writeAdtsHeader(
        out: ByteArray,
        profile: Int,
        freqIdx: Int,
        channels: Int,
        packetLen: Int,
    ) {
        out[0] = 0xFF.toByte()
        out[1] = 0xF1.toByte()
        out[2] = (((profile - 1) shl 6) + (freqIdx shl 2) + (channels shr 2)).toByte()
        out[3] = (((channels and 3) shl 6) + (packetLen shr 11)).toByte()
        out[4] = ((packetLen and 0x7FF) shr 3).toByte()
        out[5] = (((packetLen and 7) shl 5) + 0x1F).toByte()
        out[6] = 0xFC.toByte()
    }

    // --- Minimal RFC 9639 Verbatim FLAC Frame Writer (0 external deps) ---

    private fun buildFlacHeaderAndStreamInfo(
        blockSize: Int,
        minFrameSize: Int,
        maxFrameSize: Int,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
        totalSamples: Long,
    ): ByteArray {
        val out = ByteArrayOutputStream(42)
        out.write(byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte()))
        // Last metadata block flag (0x80) | STREAMINFO type (0) = 0x80, length = 34
        out.write(0x80)
        out.write(0x00)
        out.write(0x00)
        out.write(34)
        // min/max block size (16-bit BE each)
        out.write((blockSize shr 8) and 0xFF); out.write(blockSize and 0xFF)
        out.write((blockSize shr 8) and 0xFF); out.write(blockSize and 0xFF)
        // min/max frame size (24-bit BE each)
        out.write((minFrameSize shr 16) and 0xFF); out.write((minFrameSize shr 8) and 0xFF); out.write(minFrameSize and 0xFF)
        out.write((maxFrameSize shr 16) and 0xFF); out.write((maxFrameSize shr 8) and 0xFF); out.write(maxFrameSize and 0xFF)
        // 20-bit sampleRate | 3-bit (channels-1) | 5-bit (bps-1) | 36-bit totalSamples = 64 bits
        val packed = ((sampleRate.toLong() and 0xFFFFFL) shl 44) or
            (((channels - 1).toLong() and 0x7L) shl 41) or
            (((bitsPerSample - 1).toLong() and 0x1FL) shl 36) or
            (totalSamples and 0xFFFFFFFFFL)
        for (shift in 56 downTo 0 step 8) {
            out.write(((packed ushr shift) and 0xFFL).toInt())
        }
        // 16-byte MD5 signature (0 = unset, valid per FLAC spec)
        out.write(ByteArray(16))
        return out.toByteArray()
    }

    private fun encodeVerbatimFlacFrame(
        pcmLe16: ByteArray,
        sampleCount: Int,
        sampleRate: Int,
        channels: Int,
        frameNumber: Long,
    ): ByteArray {
        val frame = ByteArrayOutputStream(32 + sampleCount * channels * 2)
        // Sync code (14 bits: 11111111111110) + reserved 0 + blocking strategy 0 (fixed) = 0xFFF8
        frame.write(0xFF)
        frame.write(0xF8)

        val blockCode = when (sampleCount) {
            4096 -> 0x0C
            else -> 0x07 // 16-bit (blocksize - 1) stored at end of header
        }
        val srCode = when (sampleRate) {
            44100 -> 0x09
            48000 -> 0x0A
            32000 -> 0x07
            22050 -> 0x06
            24000 -> 0x05
            96000 -> 0x0B
            else -> 0x0D // 16-bit sample rate in Hz at end of header
        }
        frame.write((blockCode shl 4) or srCode)

        // Channel assignment (0 = mono, 1 = stereo independent) | sample size (0100 = 16-bit) | reserved 0
        val chCode = (channels - 1).coerceIn(0, 7)
        frame.write((chCode shl 4) or (0x04 shl 1))

        // UTF-8 coded frame number
        writeFlacUtf8(frame, frameNumber)

        if (blockCode == 0x07) {
            val bs = sampleCount - 1
            frame.write((bs shr 8) and 0xFF)
            frame.write(bs and 0xFF)
        }
        if (srCode == 0x0D) {
            frame.write((sampleRate shr 8) and 0xFF)
            frame.write(sampleRate and 0xFF)
        }

        // Frame header CRC-8
        val headerBytes = frame.toByteArray()
        frame.write(flacCrc8(headerBytes))

        // Subframes: verbatim (1 byte header = 0x02: 0b0_000001_0 -> zero pad + verbatim + no wasted bits)
        // followed by big-endian signed 16-bit samples per channel
        for (ch in 0 until channels) {
            frame.write(0x02)
            for (s in 0 until sampleCount) {
                val idx = (s * channels + ch) * 2
                val lo = pcmLe16[idx].toInt() and 0xFF
                val hi = pcmLe16[idx + 1].toInt() and 0xFF
                frame.write(hi)
                frame.write(lo)
            }
        }

        // Frame footer CRC-16
        val fullNoCrc16 = frame.toByteArray()
        val crc16 = flacCrc16(fullNoCrc16)
        frame.write((crc16 shr 8) and 0xFF)
        frame.write(crc16 and 0xFF)
        return frame.toByteArray()
    }

    private fun writeFlacUtf8(out: OutputStream, value: Long) {
        when {
            value < 0x80L -> out.write(value.toInt())
            value < 0x800L -> {
                out.write((0xC0L or (value ushr 6)).toInt())
                out.write((0x80L or (value and 0x3FL)).toInt())
            }
            value < 0x10000L -> {
                out.write((0xE0L or (value ushr 12)).toInt())
                out.write((0x80L or ((value ushr 6) and 0x3FL)).toInt())
                out.write((0x80L or (value and 0x3FL)).toInt())
            }
            value < 0x200000L -> {
                out.write((0xF0L or (value ushr 18)).toInt())
                out.write((0x80L or ((value ushr 12) and 0x3FL)).toInt())
                out.write((0x80L or ((value ushr 6) and 0x3FL)).toInt())
                out.write((0x80L or (value and 0x3FL)).toInt())
            }
            else -> {
                out.write((0xF8L or (value ushr 24)).toInt())
                out.write((0x80L or ((value ushr 18) and 0x3FL)).toInt())
                out.write((0x80L or ((value ushr 12) and 0x3FL)).toInt())
                out.write((0x80L or ((value ushr 6) and 0x3FL)).toInt())
                out.write((0x80L or (value and 0x3FL)).toInt())
            }
        }
    }

    private fun flacCrc8(data: ByteArray): Int {
        var crc = 0
        for (b in data) {
            crc = crc xor (b.toInt() and 0xFF)
            repeat(8) {
                crc = if ((crc and 0x80) != 0) ((crc shl 1) xor 0x07) and 0xFF else (crc shl 1) and 0xFF
            }
        }
        return crc
    }

    private fun flacCrc16(data: ByteArray): Int {
        var crc = 0
        for (b in data) {
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if ((crc and 0x8000) != 0) ((crc shl 1) xor 0x8005) and 0xFFFF else (crc shl 1) and 0xFFFF
            }
        }
        return crc
    }
}
