package com.bilipure.music.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import kotlin.math.sqrt

/**
 * Zero-permission real-time PCM audio energy analyzer attached directly to Media3's AudioSink.
 * Samples 16-bit PCM frames before output and emits smoothed normalized audio loudness (0f..1f)
 * to drive the audio-reactive wavy progress bar at 60fps.
 */
@UnstableApi
class AudioLevelProcessor : BaseAudioProcessor() {

    private var smoothedLevel = 0f
    private var lastEmitNs = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        // Pass through 16-bit PCM unchanged; fall back gracefully for other encodings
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

        // Sample PCM-16 energy on a throttled cadence (~45-60Hz) without extra allocations
        val nowNs = System.nanoTime()
        if (nowNs - lastEmitNs >= 18_000_000L && byteCount >= 4) {
            lastEmitNs = nowNs
            val sampleCount = byteCount / 2
            val step = (sampleCount / 128).coerceAtLeast(1)
            var sumSq = 0.0
            var count = 0
            var i = pos
            while (i + 1 < limit) {
                val lo = inputBuffer.get(i).toInt() and 0xFF
                val hi = inputBuffer.get(i + 1).toInt()
                val sample = (hi shl 8) or lo
                val norm = sample / 32768.0
                sumSq += norm * norm
                count++
                i += step * 2
            }
            if (count > 0) {
                val rms = sqrt(sumSq / count).toFloat()
                // Perceptual boost curve so typical -18dB..-6dB music spans 0.15..1.0 expressively
                val boosted = (rms * 3.4f).coerceIn(0f, 1f)
                val alpha = if (boosted > smoothedLevel) 0.52f else 0.18f
                smoothedLevel += (boosted - smoothedLevel) * alpha
                _audioEnergy.value = smoothedLevel
            }
        }

        // Copy audio bytes transparently to output buffer
        val out = replaceOutputBuffer(byteCount)
        out.put(inputBuffer)
        out.flip()
    }

    override fun onFlush() {
        smoothedLevel = 0f
        _audioEnergy.value = 0f
    }

    override fun onReset() {
        smoothedLevel = 0f
        _audioEnergy.value = 0f
    }

    companion object {
        private val _audioEnergy = MutableStateFlow(0f)
        val audioEnergy: StateFlow<Float> = _audioEnergy.asStateFlow()

        fun reset() {
            _audioEnergy.value = 0f
        }
    }
}
