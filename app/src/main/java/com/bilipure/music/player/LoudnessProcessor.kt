package com.bilipure.music.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * EBU R128 / ITU-R BS.1770 inspired real-time adaptive loudness normalizer & soft-knee anti-clipping limiter:
 * - Reduces jarring volume jumps between quiet acoustic tracks and loudly mastered tracks
 * - Uses slow envelope tracking so micro-dynamics and musical transients are preserved (never brickwall-crushed!)
 * - Soft-knee anti-clipping ceiling prevents digital clipping distortion
 * - Zero-processing raw passthrough when [enabled] is false, preserving Hi-Res / original audio path.
 */
@UnstableApi
class LoudnessProcessor(
    initialEnabled: Boolean = false,
) : BaseAudioProcessor() {

    @Volatile
    var enabled: Boolean = initialEnabled

    private var smoothedRms: Double = TARGET_RMS
    private var currentGain: Double = 1.0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val pos = inputBuffer.position()
        val limit = inputBuffer.limit()
        val byteCount = limit - pos
        if (byteCount <= 0) return

        val out = replaceOutputBuffer(byteCount)
        if (!enabled || byteCount < 2) {
            // Raw passthrough: zero modification to PCM samples
            out.put(inputBuffer)
            out.flip()
            return
        }

        val sampleCount = byteCount / 2
        val inOrder = inputBuffer.order()
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        out.order(ByteOrder.LITTLE_ENDIAN)

        // 1. Measure block RMS (ignoring near-silence to avoid boosting quiet noise floors)
        var sumSq = 0.0
        var activeCount = 0
        var idx = pos
        while (idx + 1 < limit) {
            val s = inputBuffer.getShort(idx).toDouble() / 32768.0
            sumSq += s * s
            if (abs(s) > SILENCE_GATE) activeCount++
            idx += 2
        }

        if (activeCount > sampleCount / 8 && sampleCount > 0) {
            val blockRms = sqrt(sumSq / sampleCount)
            val rmsAlpha = if (blockRms > smoothedRms) 0.08 else 0.02
            smoothedRms += (blockRms - smoothedRms) * rmsAlpha
            val desiredGain = (TARGET_RMS / smoothedRms.coerceAtLeast(0.02)).coerceIn(MIN_GAIN, MAX_GAIN)
            // Fast attenuation if sudden loud passage arrives; gentle boost for quiet tracks
            val gainAlpha = if (desiredGain < currentGain) 0.14 else 0.03
            currentGain += (desiredGain - currentGain) * gainAlpha
        }

        // 2. Apply smooth gain + soft-knee anti-clipping limiter
        val gain = currentGain
        idx = pos
        while (idx + 1 < limit) {
            val raw = inputBuffer.getShort(idx).toDouble() / 32768.0
            val limited = softClipSample(raw * gain)
            val outShort = (limited * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
            out.putShort(outShort)
            idx += 2
        }
        // Copy any trailing odd byte safely
        if (idx < limit) {
            out.put(inputBuffer.get(idx))
        }
        inputBuffer.position(limit)
        inputBuffer.order(inOrder)
        out.flip()
    }

    override fun onFlush() {
        smoothedRms = TARGET_RMS
        currentGain = 1.0
    }

    override fun onReset() {
        smoothedRms = TARGET_RMS
        currentGain = 1.0
    }

    companion object {
        // ~ -15 dBFS RMS target (comparable to -14 LUFS integrated pop/acoustic streaming target)
        const val TARGET_RMS = 0.178
        const val MIN_GAIN = 0.38
        const val MAX_GAIN = 2.25
        const val SILENCE_GATE = 0.008
        const val SOFT_KNEE_START = 0.85

        /**
         * Pure soft-knee limiter: linear below [SOFT_KNEE_START], smooth tanh saturation
         * approaching 0.99 ceiling above threshold — eliminates harsh digital clipping.
         */
        fun softClipSample(sample: Double): Double {
            val absVal = abs(sample)
            if (absVal <= SOFT_KNEE_START) return sample
            val excess = absVal - SOFT_KNEE_START
            val headroom = 1.0 - SOFT_KNEE_START
            val compressed = SOFT_KNEE_START + headroom * tanh(excess / headroom)
            return if (sample >= 0.0) compressed.coerceAtMost(0.995) else (-compressed).coerceAtLeast(-0.995)
        }

        /**
         * Pure JVM helper for deterministic unit-testing of loudness normalization & anti-clipping.
         */
        fun normalizePcm16(samples: ShortArray): ShortArray {
            if (samples.isEmpty()) return samples
            var sumSq = 0.0
            for (s in samples) {
                val n = s.toDouble() / 32768.0
                sumSq += n * n
            }
            val rms = sqrt(sumSq / samples.size)
            if (rms < SILENCE_GATE) return samples.copyOf()
            val gain = (TARGET_RMS / rms).coerceIn(MIN_GAIN, MAX_GAIN)
            return ShortArray(samples.size) { i ->
                val scaled = (samples[i].toDouble() / 32768.0) * gain
                (softClipSample(scaled) * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
            }
        }
    }
}
