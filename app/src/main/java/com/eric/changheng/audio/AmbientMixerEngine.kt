package com.eric.changheng.audio

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.eric.changheng.model.AmbientSoundItem
import com.eric.changheng.model.AmbientSoundSource
import com.eric.changheng.model.AmbientTrackMix
import java.io.File
import kotlin.math.pow

/**
 * Multi-track native ambient mixer supporting up to 4 concurrent tracks:
 * - Bundled offline .ogg assets (asset:///audio/filename.ogg) via ExoPlayer
 * - Imported local phone audio files (MP3/M4A/WAV/FLAC/OGG) via ExoPlayer
 * - 8 built-in procedural generated sounds via native AudioTrack synthesizer
 */
class AmbientMixerEngine(private val context: Context) {

  private val mainHandler = Handler(Looper.getMainLooper())
  private val exoPlayers = linkedMapOf<String, ExoPlayer>()
  private val generatedVoices = linkedMapOf<String, ProceduralNoiseVoice>()
  private var isPlaying = false

  fun sync(
    shouldPlay: Boolean,
    tracks: List<AmbientTrackMix>,
    masterPercent: Int,
    catalog: Map<String, AmbientSoundItem>,
  ) {
    runOnMain {
      if (!shouldPlay || tracks.isEmpty()) {
        stopAllInternal()
        return@runOnMain
      }
      isPlaying = true
      val capped = tracks.take(4)
      val wantedIds = capped.map { it.id }.toSet()

      // Stop and release removed tracks
      val removedExo = exoPlayers.keys.filter { it !in wantedIds }
      removedExo.forEach { id ->
        exoPlayers.remove(id)?.let { p ->
          runCatching { p.stop(); p.release() }
        }
      }
      val removedGen = generatedVoices.keys.filter { it !in wantedIds }
      removedGen.forEach { id ->
        generatedVoices.remove(id)?.stop()
      }

      // Smooth multi-track anti-clipping gain scaling: master / n^0.7
      val master = (masterPercent.coerceIn(0, 100) / 100f)
      val activeNonZeroCount = capped.count { it.volume > 0 }.coerceAtLeast(1)
      val mixScale = (master / activeNonZeroCount.toDouble().pow(0.7).toFloat()).coerceIn(0f, 1f)

      for (tr in capped) {
        val item = catalog[tr.id] ?: continue
        val trackVol = (tr.volume.coerceIn(0, 100) / 100f) * mixScale
        when (item.source) {
          AmbientSoundSource.GENERATED -> {
            val voice = generatedVoices.getOrPut(tr.id) { ProceduralNoiseVoice(tr.id) }
            voice.start(trackVol)
            voice.setVolume(trackVol)
          }
          AmbientSoundSource.RECORDING,
          AmbientSoundSource.SYNTH,
          AmbientSoundSource.IMPORTED -> {
            val uri = resolveUri(item) ?: continue
            val player = exoPlayers.getOrPut(tr.id) { createLoopingPlayer(uri) }
            player.volume = trackVol
            if (!player.isPlaying) {
              player.playWhenReady = true
            }
          }
        }
      }
    }
  }

  fun evict(soundId: String) {
    runOnMain {
      exoPlayers.remove(soundId)?.let { p ->
        runCatching { p.stop(); p.release() }
      }
      generatedVoices.remove(soundId)?.stop()
    }
  }

  fun stopAll() {
    runOnMain { stopAllInternal() }
  }

  fun release() {
    runOnMain { stopAllInternal() }
  }

  private fun stopAllInternal() {
    isPlaying = false
    exoPlayers.values.forEach { p ->
      runCatching { p.stop(); p.release() }
    }
    exoPlayers.clear()
    generatedVoices.values.forEach { it.stop() }
    generatedVoices.clear()
  }

  private fun resolveUri(item: AmbientSoundItem): Uri? {
    return when {
      item.assetFile != null -> {
        val rel = item.assetFile.removePrefix("/")
        val path = if (rel.startsWith("audio/")) rel else "audio/$rel"
        Uri.parse("asset:///$path")
      }
      item.localFilePath != null -> {
        val f = File(item.localFilePath)
        if (f.exists()) Uri.fromFile(f) else null
      }
      else -> null
    }
  }

  private fun createLoopingPlayer(uri: Uri): ExoPlayer {
    val attrs = AudioAttributes.Builder()
      .setUsage(C.USAGE_MEDIA)
      .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
      .build()
    return ExoPlayer.Builder(context)
      .setAudioAttributes(attrs, /* handleAudioFocus = */ false)
      .build().apply {
        repeatMode = Player.REPEAT_MODE_ONE
        setMediaItem(MediaItem.fromUri(uri))
        prepare()
        playWhenReady = true
      }
  }

  private fun runOnMain(block: () -> Unit) {
    if (Looper.myLooper() == Looper.getMainLooper()) {
      block()
    } else {
      mainHandler.post(block)
    }
  }
}
