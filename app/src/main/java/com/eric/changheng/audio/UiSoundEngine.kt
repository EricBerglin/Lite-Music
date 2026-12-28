package com.eric.changheng.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

enum class UiSoundKind {
  PAGE,
  CONFIRM,
  WATER_DROP,
  COMPLETE,
  REST_END,
  ALARM,
}

/**
 * Crisp native low-latency UI & notification sound synthesizer matching Changheng's
 * original starTone / waterSound / chime frequencies and harmonic envelopes.
 */
object UiSoundEngine {

  private const val SAMPLE_RATE = 24_000
  @Volatile private var lastUiSoundAt = 0L

  private val pagePcm: ShortArray by lazy { renderHarmonicNotes(doubleArrayOf(1046.5), 0.07, 0.14, 0.14) }
  private val confirmPcm: ShortArray by lazy { renderHarmonicNotes(doubleArrayOf(784.0, 1174.7), 0.065, 0.15, 0.16) }
  private val waterPcm: ShortArray by lazy { renderWaterDrop() }
  private val completePcm: ShortArray by lazy { renderHarmonicNotes(doubleArrayOf(659.3, 880.0, 1174.7, 1318.5), 0.14, 0.50, 0.28) }
  private val restEndPcm: ShortArray by lazy { renderHarmonicNotes(doubleArrayOf(880.0, 659.3, 523.3), 0.15, 0.45, 0.25) }
  private val alarmPcm: ShortArray by lazy { renderHarmonicNotes(doubleArrayOf(880.0, 1046.5, 880.0, 1318.5), 0.18, 0.36, 0.32) }

  fun play(kind: UiSoundKind, enabled: Boolean) {
    if (!enabled) return
    val isUi = kind == UiSoundKind.PAGE || kind == UiSoundKind.CONFIRM
    val now = System.currentTimeMillis()
    if (isUi) {
      if (now - lastUiSoundAt < 90L) return
      lastUiSoundAt = now
    }
    val pcm = when (kind) {
      UiSoundKind.PAGE -> pagePcm
      UiSoundKind.CONFIRM -> confirmPcm
      UiSoundKind.WATER_DROP -> waterPcm
      UiSoundKind.COMPLETE -> completePcm
      UiSoundKind.REST_END -> restEndPcm
      UiSoundKind.ALARM -> alarmPcm
    }
    val usage = if (isUi) AudioAttributes.USAGE_ASSISTANCE_SONIFICATION else AudioAttributes.USAGE_NOTIFICATION_EVENT
    thread(start = true, isDaemon = true, name = "ch-snd-${kind.name}") {
      runCatching {
        val track = AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(usage)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build()
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(SAMPLE_RATE)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build()
          )
          .setBufferSizeInBytes(pcm.size * 2)
          .setTransferMode(AudioTrack.MODE_STATIC)
          .build()
        track.write(pcm, 0, pcm.size)
        track.play()
        val durMs = (pcm.size * 1000L / SAMPLE_RATE) + 80L
        Thread.sleep(durMs)
        track.release()
      }
    }
  }

  private fun renderHarmonicNotes(
    freqs: DoubleArray,
    gapSec: Double,
    noteDurSec: Double,
    peakVol: Double,
  ): ShortArray {
    val totalSec = (freqs.size - 1) * gapSec + noteDurSec + 0.04
    val n = (SAMPLE_RATE * totalSec).toInt().coerceAtLeast(1024)
    val out = ShortArray(n)
    for (i in 0 until n) {
      val t = i.toDouble() / SAMPLE_RATE
      var acc = 0.0
      for (k in freqs.indices) {
        val dt = t - k * gapSec
        if (dt in 0.0..noteDurSec) {
          val attack = (dt / 0.008).coerceIn(0.0, 1.0)
          val decay = exp(-dt * (5.2 / noteDurSec.coerceAtLeast(0.12)))
          val env = attack * decay
          val f = freqs[k]
          acc += (sin(2.0 * PI * f * dt) + 0.16 * sin(2.0 * PI * f * 2.0 * dt)) * env * peakVol
        }
      }
      out[i] = (acc.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
    }
    return out
  }

  private fun renderWaterDrop(): ShortArray {
    val totalSec = 0.48
    val n = (SAMPLE_RATE * totalSec).toInt()
    val out = ShortArray(n)
    val starts = doubleArrayOf(0.0, 0.16)
    val f0 = doubleArrayOf(1200.0, 1500.0)
    val f1 = doubleArrayOf(520.0, 700.0)
    val phases = doubleArrayOf(0.0, 0.0)
    for (i in 0 until n) {
      val t = i.toDouble() / SAMPLE_RATE
      var acc = 0.0
      for (k in 0..1) {
        val dt = t - starts[k]
        if (dt in 0.0..0.24) {
          val ratio = (dt / 0.16).coerceIn(0.0, 1.0)
          val freq = f0[k] * (f1[k] / f0[k]).pow(ratio)
          phases[k] += 2.0 * PI * freq / SAMPLE_RATE
          val env = (dt / 0.01).coerceIn(0.0, 1.0) * exp(-dt * 16.0)
          acc += sin(phases[k]) * env * 0.28
        }
      }
      out[i] = (acc.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
    }
    return out
  }
}
