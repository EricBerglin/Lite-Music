package com.bilipure.music.core.novel

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

data class NovelTtsUiState(
    val isReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val isPaused: Boolean = false,
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val voiceName: String = "",
    val availableVoices: List<String> = emptyList(),
    val currentSentenceIndex: Int = 0,
    val totalSentences: Int = 0,
    val sleepTimerRemainingSec: Int = 0,
    val errorMessage: String? = null,
)

/**
 * Native Android TextToSpeech Controller for MikuMiku Novel Reader:
 * - Supports speech rate, pitch, system voice selection, sentence tracking, auto chapter advance, and sleep timer.
 * - Coordinates AudioFocus cleanly with MikuMiku's background music playback (pauses music on TTS start,
 *   never leaves dangling focus locks on stop/release).
 */
class NovelTtsController(
    context: Context,
    private val onPauseMusicIfNeeded: () -> Unit = {},
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var tts: TextToSpeech? = null
    private var sentences: List<String> = emptyList()
    private var onChapterFinishedCallback: (() -> Unit)? = null
    private var sleepTimerJob: Job? = null
    private var focusRequest: AudioFocusRequest? = null

    private val _state = MutableStateFlow(NovelTtsUiState())
    val state: StateFlow<NovelTtsUiState> = _state.asStateFlow()

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            pause()
        }
    }

    fun initialize(speechRate: Float = 1.0f, pitch: Float = 1.0f, voiceName: String = "") {
        if (tts != null) return
        _state.value = _state.value.copy(speechRate = speechRate, pitch = pitch, voiceName = voiceName)
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                val langRes = engine.setLanguage(Locale.SIMPLIFIED_CHINESE)
                if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale.getDefault())
                }
                engine.setSpeechRate(speechRate.coerceIn(0.5f, 2.5f))
                engine.setPitch(pitch.coerceIn(0.5f, 1.8f))
                val voices = runCatching {
                    engine.voices.orEmpty()
                        .filter { it.locale.language == "zh" || it.locale.language == "en" }
                        .map { it.name }
                        .sorted()
                        .take(24)
                }.getOrDefault(emptyList())
                if (voiceName.isNotBlank()) {
                    runCatching {
                        engine.voices?.firstOrNull { it.name == voiceName }?.let { engine.voice = it }
                    }
                }
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        scope.launch {
                            val idx = utteranceId?.removePrefix("seg_")?.toIntOrNull() ?: return@launch
                            if (!_state.value.isSpeaking) return@launch
                            val nextIdx = idx + 1
                            if (nextIdx < sentences.size) {
                                speakSentence(nextIdx)
                            } else {
                                _state.value = _state.value.copy(isSpeaking = false, isPaused = false)
                                onChapterFinishedCallback?.invoke()
                            }
                        }
                    }

                    @Deprecated("Deprecated in Android API")
                    override fun onError(utteranceId: String?) {
                        scope.launch {
                            _state.value = _state.value.copy(isSpeaking = false, errorMessage = "系统语音朗读中断")
                        }
                    }
                })
                _state.value = _state.value.copy(isReady = true, availableVoices = voices, errorMessage = null)
            } else {
                _state.value = _state.value.copy(isReady = false, errorMessage = "未检测到可用的系统 TTS 语音引擎")
            }
        }
    }

    fun startReading(
        chapterText: String,
        startFromCharOffset: Int = 0,
        onChapterFinished: () -> Unit,
    ) {
        if (tts == null) initialize()
        onChapterFinishedCallback = onChapterFinished
        val trimmed = chapterText.trim()
        if (trimmed.isBlank()) return

        val split = splitIntoSentences(trimmed)
        if (split.isEmpty()) return
        sentences = split

        // Map charOffset to nearest sentence index
        var acc = 0
        var startIdx = 0
        for ((idx, s) in split.withIndex()) {
            if (acc + s.length >= startFromCharOffset) {
                startIdx = idx
                break
            }
            acc += s.length
        }

        onPauseMusicIfNeeded()
        requestAudioFocus()
        _state.value = _state.value.copy(
            isSpeaking = true,
            isPaused = false,
            currentSentenceIndex = startIdx,
            totalSentences = split.size,
            errorMessage = null,
        )
        speakSentence(startIdx)
    }

    fun pause() {
        runCatching { tts?.stop() }
        _state.value = _state.value.copy(isSpeaking = false, isPaused = sentences.isNotEmpty())
        abandonAudioFocus()
    }

    fun resume() {
        if (sentences.isEmpty()) return
        onPauseMusicIfNeeded()
        requestAudioFocus()
        _state.value = _state.value.copy(isSpeaking = true, isPaused = false)
        speakSentence(_state.value.currentSentenceIndex.coerceIn(0, sentences.lastIndex))
    }

    fun stop() {
        sleepTimerJob?.cancel()
        runCatching { tts?.stop() }
        sentences = emptyList()
        _state.value = _state.value.copy(
            isSpeaking = false,
            isPaused = false,
            currentSentenceIndex = 0,
            totalSentences = 0,
            sleepTimerRemainingSec = 0,
        )
        abandonAudioFocus()
    }

    fun updateRateAndPitch(rate: Float, pitch: Float) {
        val safeRate = rate.coerceIn(0.5f, 2.5f)
        val safePitch = pitch.coerceIn(0.5f, 1.8f)
        tts?.setSpeechRate(safeRate)
        tts?.setPitch(safePitch)
        _state.value = _state.value.copy(speechRate = safeRate, pitch = safePitch)
        if (_state.value.isSpeaking) {
            speakSentence(_state.value.currentSentenceIndex)
        }
    }

    fun selectVoice(name: String) {
        val engine = tts ?: return
        runCatching {
            engine.voices?.firstOrNull { it.name == name }?.let { engine.voice = it }
        }
        _state.value = _state.value.copy(voiceName = name)
        if (_state.value.isSpeaking) {
            speakSentence(_state.value.currentSentenceIndex)
        }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _state.value = _state.value.copy(sleepTimerRemainingSec = 0)
            return
        }
        var remaining = minutes * 60
        _state.value = _state.value.copy(sleepTimerRemainingSec = remaining)
        sleepTimerJob = scope.launch {
            while (remaining > 0) {
                delay(1_000L)
                remaining--
                _state.value = _state.value.copy(sleepTimerRemainingSec = remaining)
            }
            pause()
        }
    }

    fun release() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
    }

    private fun speakSentence(index: Int) {
        val engine = tts ?: return
        val sentence = sentences.getOrNull(index) ?: return
        _state.value = _state.value.copy(currentSentenceIndex = index)
        engine.speak(sentence, TextToSpeech.QUEUE_FLUSH, null, "seg_$index")
    }

    private fun splitIntoSentences(text: String): List<String> {
        val raw = text.split(Regex("(?<=[。！？!?\\n])"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val merged = ArrayList<String>()
        val buf = StringBuilder()
        for (seg in raw) {
            if (buf.length + seg.length > 180 && buf.isNotEmpty()) {
                merged += buf.toString()
                buf.clear()
            }
            buf.append(seg)
        }
        if (buf.isNotEmpty()) merged += buf.toString()
        return merged
    }

    private fun requestAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusListener)
                .build()
            focusRequest = req
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { am.abandonAudioFocusRequest(it) }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(focusListener)
        }
    }
}
