package com.bilipure.music.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.audiofx.Equalizer
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.flac.FlacExtractor
import androidx.media3.extractor.flv.FlvExtractor
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.extractor.ogg.OggExtractor
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.wav.WavExtractor
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.bilipure.music.BiliPureApp
import com.bilipure.music.MainActivity
import com.bilipure.music.domain.model.EqPreset
import com.bilipure.music.domain.model.EqualizerBandState

/**
 * Foreground MediaSessionService powering background playback, Android notification
 * & lock-screen controls, Bluetooth AVRCP, audio focus, and hardware Equalizer DSP.
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var equalizer: Equalizer? = null
    private var loudnessProcessor: LoudnessProcessor? = null
    private var currentAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val app = application as BiliPureApp

        val okHttpFactory = OkHttpDataSource.Factory(app.httpClient.mediaClient)
        val dataSourceFactory = DefaultDataSource.Factory(this, okHttpFactory)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val loudness = LoudnessProcessor(initialEnabled = app.preferences.loudnessNormalizationEnabled.value)
        loudnessProcessor = loudness
        val audioSink = DefaultAudioSink.Builder(this)
            .setAudioProcessors(arrayOf(loudness))
            .build()

        // Audio-only RenderersFactory & ExtractorsFactory:
        // Strips video/subtitle/image extractors & video/camera renderers via R8 without affecting
        // any audio codec (Bilibili DASH m4s/AAC/FLAC Hi-Res/Dolby, MP4, MP3, OGG, WAV, MKV, FLV).
        val audioOnlyRenderersFactory = RenderersFactory { eventHandler, _, audioListener, _, _ ->
            arrayOf(
                MediaCodecAudioRenderer(
                    this,
                    MediaCodecSelector.DEFAULT,
                    /* enableDecoderFallback = */ true,
                    eventHandler,
                    audioListener,
                    audioSink,
                )
            )
        }
        val audioExtractorsFactory = ExtractorsFactory {
            arrayOf(
                FragmentedMp4Extractor(SubtitleParser.Factory.UNSUPPORTED, FragmentedMp4Extractor.FLAG_EMIT_RAW_SUBTITLE_DATA),
                Mp4Extractor(SubtitleParser.Factory.UNSUPPORTED, Mp4Extractor.FLAG_EMIT_RAW_SUBTITLE_DATA),
                FlacExtractor(),
                Mp3Extractor(),
                OggExtractor(),
                WavExtractor(),
                MatroskaExtractor(SubtitleParser.Factory.UNSUPPORTED, MatroskaExtractor.FLAG_EMIT_RAW_SUBTITLE_DATA),
                FlvExtractor(),
            )
        }

        // 6-minute / 48 MB mega-buffer with fast 900ms startup for snappy click-to-play & screen-off reliability
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 60_000,
                /* maxBufferMs = */ 360_000,
                /* bufferForPlaybackMs = */ 900,
                /* bufferForPlaybackAfterRebufferMs = */ 2_000,
            )
            .setTargetBufferBytes(48 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()

        val player = ExoPlayer.Builder(this, audioOnlyRenderersFactory)
            .setMediaSourceFactory(ProgressiveMediaSource.Factory(dataSourceFactory, audioExtractorsFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                attachEqualizer(audioSessionId)
            }
        })

        exoPlayer = player
        attachEqualizer(player.audioSessionId)

        // Wrap ExoPlayer so notification / headset Next & Prev invoke BiliPure's queue coordinator
        val forwardingPlayer = object : ForwardingPlayer(player) {
            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands().buildUpon()
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .build()
            }

            override fun isCommandAvailable(command: Int): Boolean {
                return when (command) {
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    -> true
                    else -> super.isCommandAvailable(command)
                }
            }

            override fun hasNextMediaItem(): Boolean = true
            override fun hasPreviousMediaItem(): Boolean = true

            override fun seekToNext() {
                onRemoteSkipNext?.invoke()
            }

            override fun seekToNextMediaItem() {
                onRemoteSkipNext?.invoke()
            }

            override fun seekToPrevious() {
                if (currentPosition > 5000L) {
                    seekTo(0L)
                } else {
                    onRemoteSkipPrevious?.invoke()
                }
            }

            override fun seekToPreviousMediaItem() {
                onRemoteSkipPrevious?.invoke()
            }
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        mediaSession = MediaSession.Builder(this, forwardingPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()

        activeService = this
        app.playerController.onEqualizerAttached(readEqualizerBands())
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = exoPlayer
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        if (activeService === this) activeService = null
        runCatching { equalizer?.release() }
        equalizer = null
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        exoPlayer = null
        super.onDestroy()
    }

    @Synchronized
    private fun attachEqualizer(sessionId: Int) {
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId == 0) return
        currentAudioSessionId = sessionId
        val app = application as BiliPureApp
        runCatching { equalizer?.release() }
        equalizer = null
        // Only attach hardware Equalizer DSP when EQ is actually enabled; avoids screen-off Hi-Res/DSP glitches
        if (app.preferences.eqEnabled.value) {
            equalizer = runCatching {
                Equalizer(0, sessionId).apply {
                    this.enabled = true
                    applyStoredSettings(this, app)
                }
            }.getOrNull()
        }
        app.playerController.onEqualizerAttached(readEqualizerBands())
    }

    private fun applyStoredSettings(eq: Equalizer, app: BiliPureApp) {
        val preset = app.preferences.eqPreset.value
        val range = eq.bandLevelRange
        val minMb = range[0].toInt()
        val maxMb = range[1].toInt()
        val numBands = eq.numberOfBands.toInt()

        if (preset == EqPreset.CUSTOM) {
            val saved = app.preferences.loadCustomEqLevels()
            for (i in 0 until numBands) {
                val level = saved.getOrElse(i) { 0 }.coerceIn(minMb, maxMb)
                runCatching { eq.setBandLevel(i.toShort(), level.toShort()) }
            }
        } else {
            applyPresetCurve(eq, preset)
        }
    }

    private fun applyPresetCurve(eq: Equalizer, preset: EqPreset) {
        val range = eq.bandLevelRange
        val minMb = range[0].toInt()
        val maxMb = range[1].toInt()
        val maxGain = (maxMb * 0.65f).toInt().coerceAtLeast(300)
        val numBands = eq.numberOfBands.toInt()
        for (i in 0 until numBands) {
            val curveIdx = if (numBands <= 1) 0 else ((i.toFloat() / (numBands - 1)) * (preset.curve.size - 1)).toInt()
            val factor = preset.curve.getOrElse(curveIdx) { 0f }
            val targetMb = (factor * maxGain).toInt().coerceIn(minMb, maxMb)
            runCatching { eq.setBandLevel(i.toShort(), targetMb.toShort()) }
        }
    }

    fun setLoudnessNormalizationEnabled(enabled: Boolean) {
        loudnessProcessor?.enabled = enabled
    }

    fun setEqualizerEnabled(enabled: Boolean): List<EqualizerBandState> {
        if (enabled) {
            if (equalizer == null && currentAudioSessionId != C.AUDIO_SESSION_ID_UNSET && currentAudioSessionId != 0) {
                val app = application as BiliPureApp
                equalizer = runCatching {
                    Equalizer(0, currentAudioSessionId).apply {
                        this.enabled = true
                        applyStoredSettings(this, app)
                    }
                }.getOrNull()
            } else {
                runCatching { equalizer?.enabled = true }
            }
        } else {
            // Completely release unused AudioEffect when EQ is disabled so screen-off Hi-Res DSP stays rock-solid
            runCatching { equalizer?.enabled = false }
            runCatching { equalizer?.release() }
            equalizer = null
        }
        return readEqualizerBands()
    }

    fun applyEqualizerPreset(preset: EqPreset): List<EqualizerBandState> {
        equalizer?.let { eq ->
            if (preset != EqPreset.CUSTOM) {
                applyPresetCurve(eq, preset)
            }
        }
        return readEqualizerBands()
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int): List<EqualizerBandState> {
        equalizer?.let { eq ->
            val range = eq.bandLevelRange
            val clamped = levelMb.coerceIn(range[0].toInt(), range[1].toInt())
            runCatching { eq.setBandLevel(bandIndex.toShort(), clamped.toShort()) }
        }
        return readEqualizerBands()
    }

    fun readEqualizerBands(): List<EqualizerBandState> {
        val eq = equalizer ?: return defaultVirtualBands()
        return runCatching {
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()
            val count = eq.numberOfBands.toInt()
            (0 until count).map { idx ->
                val hz = eq.getCenterFreq(idx.toShort()) / 1000
                val label = if (hz >= 1000) "${hz / 1000}kHz" else "${hz}Hz"
                EqualizerBandState(
                    bandIndex = idx,
                    centerFreqHz = hz,
                    label = label,
                    levelMb = eq.getBandLevel(idx.toShort()).toInt(),
                    minMb = minMb,
                    maxMb = maxMb,
                )
            }
        }.getOrElse { defaultVirtualBands() }
    }

    private fun defaultVirtualBands(): List<EqualizerBandState> = listOf(
        EqualizerBandState(0, 60, "60Hz", 0, -1500, 1500),
        EqualizerBandState(1, 230, "230Hz", 0, -1500, 1500),
        EqualizerBandState(2, 910, "910Hz", 0, -1500, 1500),
        EqualizerBandState(3, 3600, "3.6kHz", 0, -1500, 1500),
        EqualizerBandState(4, 14000, "14kHz", 0, -1500, 1500),
    )

    companion object {
        @Volatile
        var activeService: PlaybackService? = null

        @Volatile
        var onRemoteSkipNext: (() -> Unit)? = null

        @Volatile
        var onRemoteSkipPrevious: (() -> Unit)? = null
    }
}
