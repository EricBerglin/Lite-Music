package com.eric.changheng.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight native AudioTrack synthesizer for Changheng's 8 built-in generated ambient sounds
 * and the warm harmonic completion chime.
 */
class ProceduralNoiseVoice(private val kind: String) {

  private val running = AtomicBoolean(false)
  @Volatile private var gain: Float = 0.5f
  private var worker: Thread? = null

  fun start(initialGain: Float) {
    gain = initialGain.coerceIn(0f, 1f)
    if (!running.compareAndSet(false, true)) return
    worker = thread(start = true, isDaemon = true, name = "ch-noise-$kind") {
      renderLoop()
    }
  }

  fun setVolume(v: Float) {
    gain = v.coerceIn(0f, 1f)
  }

  fun stop() {
    running.set(false)
    worker?.interrupt()
    worker = null
  }

  private fun renderLoop() {
    val sampleRate = 24_000
    val minBuf = AudioTrack.getMinBufferSize(
      sampleRate,
      AudioFormat.CHANNEL_OUT_MONO,
      AudioFormat.ENCODING_PCM_16BIT,
    ).coerceAtLeast(4096)

    val track = runCatching {
      AudioTrack.Builder()
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        )
        .setAudioFormat(
          AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        )
        .setBufferSizeInBytes(minBuf * 2)
        .setTransferMode(AudioTrack.MODE_STREAM)
        .build()
    }.getOrNull() ?: return

    val chunk = ShortArray(2048)
    val rng = Random(kind.hashCode().toLong() xor System.nanoTime())
    var lp1 = 0f
    var lp2 = 0f
    var brown = 0f
    var phase = 0.0
    var smoothGain = 0f

    try {
      track.play()
      while (running.get()) {
        val target = gain
        for (i in chunk.indices) {
          smoothGain += (target - smoothGain) * 0.002f
          val w = rng.nextFloat() * 2f - 1f
          phase += 1.0 / sampleRate
          val sample = when (kind) {
            "gen:white" -> {
              lp1 += 0.35f * (w - lp1)
              lp1 * 0.35f
            }
            "gen:brown" -> {
              brown = (brown + 0.03f * w).coerceIn(-1f, 1f) * 0.992f
              brown * 0.85f
            }
            "gen:rain" -> {
              lp1 += 0.22f * (w - lp1)
              val drop = if (rng.nextFloat() > 0.9975f) (rng.nextFloat() * 0.45f) else 0f
              (lp1 * 0.55f + drop) * 0.72f
            }
            "gen:ocean" -> {
              brown = (brown + 0.04f * w).coerceIn(-1f, 1f) * 0.99f
              val swell = (0.45 + 0.45 * sin(2.0 * PI * 0.11 * phase)).toFloat()
              brown * swell * 0.95f
            }
            "gen:stream" -> {
              lp1 += 0.28f * (w - lp1)
              lp2 += 0.08f * (lp1 - lp2)
              val babble = (0.75 + 0.25 * sin(2.0 * PI * 0.7 * phase)).toFloat()
              (lp1 - lp2 * 0.5f) * babble * 0.65f
            }
            "gen:wind" -> {
              lp1 += 0.06f * (w - lp1)
              val gust = (0.50 + 0.45 * sin(2.0 * PI * 0.16 * phase + sin(phase * 0.3))).toFloat()
              lp1 * gust * 1.15f
            }
            "gen:fire" -> {
              brown = (brown + 0.025f * w).coerceIn(-1f, 1f) * 0.993f
              val crackle = if (rng.nextFloat() > 0.9985f) (rng.nextFloat() * 2f - 1f) * 0.7f else 0f
              (brown * 0.65f + crackle * 0.55f)
            }
            "gen:night" -> {
              lp1 += 0.08f * (w - lp1)
              val chirpGate = if (sin(2.0 * PI * 0.65 * phase) > 0.55) 1f else 0f
              val pulse = (0.5 + 0.5 * sin(2.0 * PI * 18.0 * phase)).toFloat()
              val cricket = sin(2.0 * PI * 4200.0 * phase).toFloat() * chirpGate * pulse * 0.09f
              lp1 * 0.28f + cricket
            }
            else -> {
              lp1 += 0.2f * (w - lp1)
              lp1 * 0.4f
            }
          }
          val scaled = (sample * smoothGain).coerceIn(-0.98f, 0.98f)
          chunk[i] = (scaled * Short.MAX_VALUE).toInt().toShort()
        }
        val written = track.write(chunk, 0, chunk.size)
        if (written < 0) break
      }
    } catch (_: InterruptedException) {
      // clean shutdown
    } finally {
      runCatching {
        track.pause()
        track.flush()
        track.release()
      }
    }
  }
}

object CompletionChime {
  fun play() {
    thread(start = true, isDaemon = true, name = "ch-chime") {
      val sr = 24_000
      val durSec = 1.4
      val n = (sr * durSec).toInt()
      val pcm = ShortArray(n)
      val freqs = doubleArrayOf(523.25, 659.25, 783.99, 1046.50)
      val offsets = doubleArrayOf(0.0, 0.14, 0.28, 0.42)
      for (i in 0 until n) {
        val t = i.toDouble() / sr
        var acc = 0.0
        for (k in freqs.indices) {
          val dt = t - offsets[k]
          if (dt >= 0.0) {
            val env = exp(-dt * 4.2) * (1.0 - exp(-dt * 90.0))
            acc += sin(2.0 * PI * freqs[k] * dt) * env * 0.24
          }
        }
        pcm[i] = (acc.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
      }
      runCatching {
        val track = AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build()
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(sr)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build()
          )
          .setBufferSizeInBytes(pcm.size * 2)
          .setTransferMode(AudioTrack.MODE_STATIC)
          .build()
        track.write(pcm, 0, pcm.size)
        track.play()
        Thread.sleep(1550L)
        track.release()
      }
    }
  }
}
