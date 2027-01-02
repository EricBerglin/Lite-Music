package com.bilipure.music.core.ai

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.bilipure.music.domain.model.DeepSeekModel
import com.bilipure.music.domain.model.VideoAiThinkingDepth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

enum class VoiceCallPhase {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    MUTED,
    ERROR,
}

data class VoiceCallUiState(
    val isActive: Boolean = false,
    val phase: VoiceCallPhase = VoiceCallPhase.IDLE,
    val isMuted: Boolean = false,
    val audioLevel: Float = 0f,
    val liveUserText: String = "",
    val liveReasoningText: String = "",
    val liveThinkingMs: Long = 0L,
    val liveAssistantText: String = "",
    val statusHint: String = "",
    val turnCount: Int = 0,
)

/**
 * Pure, unit-testable incremental sentence splitter for streaming TTS playback.
 * Emits speakable Chinese/English clauses as soon as sentence punctuation arrives so voice playback
 * begins on the very first sentence without waiting for the entire LLM response to finish.
 */
internal class VoiceSentenceChunker {
    private var emittedChars = 0

    fun reset() {
        emittedChars = 0
    }

    fun consume(fullTextSoFar: String): List<String> {
        if (fullTextSoFar.length <= emittedChars) return emptyList()
        val out = mutableListOf<String>()
        var cursor = emittedChars
        while (cursor < fullTextSoFar.length) {
            val splitIdx = findNextSentenceBoundary(fullTextSoFar, cursor)
            if (splitIdx < 0) break
            val raw = fullTextSoFar.substring(cursor, splitIdx + 1)
            cursor = splitIdx + 1
            val clean = sanitizeForSpeech(raw)
            if (clean.isNotBlank()) out.add(clean)
        }
        emittedChars = cursor
        return out
    }

    fun flushRemainder(fullText: String): List<String> {
        if (fullText.length <= emittedChars) return emptyList()
        val raw = fullText.substring(emittedChars)
        emittedChars = fullText.length
        val clean = sanitizeForSpeech(raw)
        return if (clean.isNotBlank()) listOf(clean) else emptyList()
    }

    private fun findNextSentenceBoundary(text: String, start: Int): Int {
        for (i in start until text.length) {
            val ch = text[i]
            val segLen = i - start + 1
            val isStrongEnd = ch == '。' || ch == '！' || ch == '？' || ch == '；' || ch == '\n'
            val isAsciiEnd = (ch == '.' || ch == '!' || ch == '?') &&
                (i + 1 >= text.length || text[i + 1].isWhitespace())
            val isLongComma = (ch == '，' || ch == ',') && segLen >= 28
            if ((isStrongEnd || isAsciiEnd) && segLen >= 4) {
                return i
            }
            if (isLongComma) {
                return i
            }
        }
        return -1
    }

    companion object {
        fun sanitizeForSpeech(raw: String): String = raw
            .replace(Regex("""```[\s\S]*?```"""), " 代码片段 ")
            .replace(Regex("""[*#`~>|_\[\]]"""), " ")
            .replace(Regex("""^\s*[-•·]\s*""", RegexOption.MULTILINE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}

/**
 * Hands-free continuous Voice Call controller combining:
 * 1. Android system [SpeechRecognizer] (real-time partial transcript + RMS audio level)
 * 2. [DeepSeekClient.chatConversationStream] (live Chain-of-Thought + streaming answer)
 * 3. Android [TextToSpeech] (sentence-by-sentence low-latency playback + auto re-listen)
 */
class DeepSeekVoiceCallController(
    private val context: Context,
    private val deepSeekClient: DeepSeekClient,
    private val scope: CoroutineScope,
    private val getHistoryTurns: () -> List<Pair<String, String>>,
    private val getModelAndDepth: () -> Pair<DeepSeekModel, VideoAiThinkingDepth>,
    private val onTurnCompleted: (userText: String, assistantText: String, reasoning: String, thinkingMs: Long) -> Unit,
) {
    private val _state = MutableStateFlow(VoiceCallUiState())
    val state: StateFlow<VoiceCallUiState> = _state.asStateFlow()

    private val chunker = VoiceSentenceChunker()
    private val pendingUtterances = AtomicInteger(0)
    private val utteranceSeq = AtomicInteger(0)

    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady = false
    @Volatile
    private var streamFinished = true

    private var activeStreamJob: Job? = null
    private var restartListenJob: Job? = null
    private var speakingPulseJob: Job? = null

    fun startCall() {
        ensureTtsInitialized()
        _state.value = VoiceCallUiState(
            isActive = true,
            phase = VoiceCallPhase.LISTENING,
            isMuted = false,
            statusHint = "正在聆听，请直接说话…",
        )
        startListeningOnMain()
    }

    fun endCall() {
        activeStreamJob?.cancel()
        activeStreamJob = null
        restartListenJob?.cancel()
        restartListenJob = null
        speakingPulseJob?.cancel()
        speakingPulseJob = null
        pendingUtterances.set(0)
        streamFinished = true
        stopTtsPlayback()
        scope.launch(Dispatchers.Main) {
            destroyRecognizerOnMain()
        }
        _state.value = VoiceCallUiState(isActive = false, phase = VoiceCallPhase.IDLE)
    }

    fun toggleMute() {
        val current = _state.value
        if (!current.isActive) return
        val nextMuted = !current.isMuted
        if (nextMuted) {
            restartListenJob?.cancel()
            scope.launch(Dispatchers.Main) {
                runCatching { recognizer?.cancel() }
            }
            _state.update {
                it.copy(
                    isMuted = true,
                    phase = if (it.phase == VoiceCallPhase.LISTENING) VoiceCallPhase.MUTED else it.phase,
                    audioLevel = 0f,
                    statusHint = "已静音，点击麦克风恢复聆听",
                )
            }
        } else {
            _state.update { it.copy(isMuted = false) }
            if (current.phase == VoiceCallPhase.MUTED || current.phase == VoiceCallPhase.ERROR || current.phase == VoiceCallPhase.IDLE) {
                startListeningOnMain()
            }
        }
    }

    /**
     * Immediately interrupts current DeepSeek thinking / TTS playback and opens the mic.
     */
    fun interruptAndListen() {
        if (!_state.value.isActive) return
        activeStreamJob?.cancel()
        activeStreamJob = null
        restartListenJob?.cancel()
        restartListenJob = null
        speakingPulseJob?.cancel()
        speakingPulseJob = null
        pendingUtterances.set(0)
        streamFinished = true
        stopTtsPlayback()
        _state.update {
            it.copy(
                isMuted = false,
                phase = VoiceCallPhase.LISTENING,
                liveUserText = "",
                audioLevel = 0f,
                statusHint = "已打断，请直接说话…",
            )
        }
        startListeningOnMain()
    }

    fun release() {
        endCall()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ttsReady = false
    }

    private fun ensureTtsInitialized() {
        if (tts != null) return
        val appCtx = context.applicationContext
        tts = TextToSpeech(appCtx) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                runCatching {
                    val res = tts?.setLanguage(Locale.SIMPLIFIED_CHINESE)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts?.setLanguage(Locale.CHINESE)
                    }
                    tts?.setSpeechRate(1.06f)
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _state.update { s ->
                                if (s.isActive && s.phase != VoiceCallPhase.SPEAKING) {
                                    s.copy(phase = VoiceCallPhase.SPEAKING, statusHint = "DeepSeek 正在回答（点击可打断）")
                                } else s
                            }
                            startSpeakingPulse()
                        }

                        override fun onDone(utteranceId: String?) {
                            onOneUtteranceFinished()
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            onOneUtteranceFinished()
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            onOneUtteranceFinished()
                        }
                    })
                }
            }
        }
    }

    private fun onOneUtteranceFinished() {
        val remaining = pendingUtterances.decrementAndGet().coerceAtLeast(0)
        if (remaining == 0 && streamFinished && _state.value.isActive) {
            speakingPulseJob?.cancel()
            _state.update { it.copy(audioLevel = 0f) }
            if (!_state.value.isMuted) {
                scheduleListenRestart(delayMs = 360L, hint = "请继续说话…")
            } else {
                _state.update { it.copy(phase = VoiceCallPhase.MUTED, statusHint = "已静音，点击麦克风继续") }
            }
        }
    }

    private fun startSpeakingPulse() {
        if (speakingPulseJob?.isActive == true) return
        speakingPulseJob = scope.launch {
            var tick = 0
            while (_state.value.isActive && _state.value.phase == VoiceCallPhase.SPEAKING) {
                val wave = 0.25f + 0.35f * kotlin.math.abs(kotlin.math.sin(tick * 0.45)).toFloat()
                _state.update { it.copy(audioLevel = wave) }
                tick++
                delay(75L)
            }
            _state.update { if (it.phase != VoiceCallPhase.LISTENING) it.copy(audioLevel = 0f) else it }
        }
    }

    private fun enqueueSpeakSentence(sentence: String) {
        if (!ttsReady || sentence.isBlank() || !_state.value.isActive) return
        val id = "ds_voice_${utteranceSeq.incrementAndGet()}"
        pendingUtterances.incrementAndGet()
        runCatching {
            tts?.speak(sentence, TextToSpeech.QUEUE_ADD, null, id)
        }.onFailure {
            pendingUtterances.decrementAndGet()
        }
    }

    private fun stopTtsPlayback() {
        runCatching { tts?.stop() }
        pendingUtterances.set(0)
    }

    private fun scheduleListenRestart(delayMs: Long, hint: String) {
        restartListenJob?.cancel()
        restartListenJob = scope.launch {
            delay(delayMs)
            val s = _state.value
            if (!s.isActive || s.isMuted) return@launch
            _state.update {
                it.copy(
                    phase = VoiceCallPhase.LISTENING,
                    liveUserText = "",
                    statusHint = hint,
                )
            }
            startListeningOnMain()
        }
    }

    private fun startListeningOnMain() {
        scope.launch(Dispatchers.Main) {
            if (!_state.value.isActive || _state.value.isMuted) return@launch
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                _state.update {
                    it.copy(
                        phase = VoiceCallPhase.ERROR,
                        audioLevel = 0f,
                        statusHint = "当前设备未启用系统语音识别服务，请在系统设置开启语音输入后重试",
                    )
                }
                return@launch
            }
            destroyRecognizerOnMain()
            val sr = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
            if (sr == null) {
                _state.update {
                    it.copy(
                        phase = VoiceCallPhase.ERROR,
                        statusHint = "无法初始化语音识别，请检查麦克风权限",
                    )
                }
                return@launch
            }
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.update {
                        if (it.isActive) it.copy(phase = VoiceCallPhase.LISTENING, statusHint = "正在聆听，请直接说话…") else it
                    }
                }

                override fun onBeginningOfSpeech() {
                    _state.update {
                        if (it.isActive) it.copy(statusHint = "正在收音…") else it
                    }
                }

                override fun onRmsChanged(rmsdB: Float) {
                    if (!_state.value.isActive || _state.value.phase != VoiceCallPhase.LISTENING) return
                    val normalized = ((rmsdB - 1f) / 10f).coerceIn(0f, 1f)
                    _state.update { it.copy(audioLevel = normalized) }
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    _state.update {
                        if (it.isActive && it.phase == VoiceCallPhase.LISTENING) {
                            it.copy(audioLevel = 0.08f, statusHint = "识别中…")
                        } else it
                    }
                }

                override fun onError(error: Int) {
                    val s = _state.value
                    if (!s.isActive || s.isMuted) return
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                        -> {
                            // Quietly keep listening in hands-free mode
                            _state.update { it.copy(audioLevel = 0f, statusHint = "没听清，随时可以直接说话…") }
                            scheduleListenRestart(delayMs = 420L, hint = "正在聆听，请直接说话…")
                        }
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            _state.update {
                                it.copy(
                                    phase = VoiceCallPhase.ERROR,
                                    audioLevel = 0f,
                                    statusHint = "缺少麦克风权限，请在系统设置授予录音权限",
                                )
                            }
                        }
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                            scheduleListenRestart(delayMs = 600L, hint = "正在聆听，请直接说话…")
                        }
                        else -> {
                            _state.update {
                                it.copy(
                                    phase = VoiceCallPhase.ERROR,
                                    audioLevel = 0f,
                                    statusHint = "语音识别暂时不可用（错误码 $error），点击中间按钮重试",
                                )
                            }
                        }
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotBlank() && _state.value.isActive) {
                        _state.update { it.copy(liveUserText = partial) }
                    }
                }

                override fun onResults(results: Bundle?) {
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (!_state.value.isActive) return
                    if (spoken.isBlank()) {
                        scheduleListenRestart(delayMs = 400L, hint = "正在聆听，请直接说话…")
                        return
                    }
                    handleSpokenUserTurn(spoken)
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "zh-CN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1450L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            }
            runCatching {
                sr.startListening(intent)
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        phase = VoiceCallPhase.ERROR,
                        audioLevel = 0f,
                        statusHint = "启动语音识别失败：${err.message ?: "请检查系统语音服务"}",
                    )
                }
            }
        }
    }

    private fun destroyRecognizerOnMain() {
        runCatching {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    private fun handleSpokenUserTurn(userSpoken: String) {
        activeStreamJob?.cancel()
        restartListenJob?.cancel()
        stopTtsPlayback()
        chunker.reset()
        streamFinished = false

        _state.update {
            it.copy(
                phase = VoiceCallPhase.THINKING,
                audioLevel = 0.14f,
                liveUserText = userSpoken,
                liveReasoningText = "",
                liveThinkingMs = 0L,
                liveAssistantText = "",
                statusHint = "DeepSeek 正在思考…",
            )
        }

        val (model, depth) = getModelAndDepth()
        val historyTurns = getHistoryTurns()

        activeStreamJob = scope.launch {
            val sysPrompt = buildString {
                appendLine("你是 MikuMiku 内置的 DeepSeek 实时语音通话助手。")
                appendLine("请用自然、口语化、像真人对话一样的简体中文回复，尽量简洁清晰、避免大段列表符号和复杂 Markdown，适合直接语音朗读。")
            }
            val turns = buildList {
                historyTurns.takeLast(12).forEach { add(it) }
                add("user" to userSpoken)
            }

            try {
                val reply = deepSeekClient.chatConversationStream(
                    systemPrompt = sysPrompt,
                    turns = turns,
                    maxTokens = 1600,
                    overrideModel = model,
                    thinkingDepth = depth,
                    onStreamUpdate = { reasoningSoFar, contentSoFar, thinkingMs ->
                        val cleanDisplay = contentSoFar.replace("**", "")
                        val newClauses = chunker.consume(cleanDisplay)
                        newClauses.forEach { enqueueSpeakSentence(it) }
                        _state.update { s ->
                            if (!s.isActive) s else s.copy(
                                phase = if (pendingUtterances.get() > 0 || cleanDisplay.isNotBlank()) {
                                    VoiceCallPhase.SPEAKING
                                } else {
                                    VoiceCallPhase.THINKING
                                },
                                liveReasoningText = reasoningSoFar,
                                liveThinkingMs = thinkingMs,
                                liveAssistantText = cleanDisplay,
                                statusHint = when {
                                    cleanDisplay.isNotBlank() -> "DeepSeek 正在回答（点击可打断）"
                                    reasoningSoFar.isNotBlank() -> "DeepSeek 深度思考中…"
                                    else -> "DeepSeek 正在思考…"
                                },
                            )
                        }
                    },
                )

                val finalClean = reply.content.replace("**", "").trim()
                val remainder = chunker.flushRemainder(finalClean)
                remainder.forEach { enqueueSpeakSentence(it) }
                streamFinished = true

                onTurnCompleted(userSpoken, finalClean, reply.reasoning, reply.thinkingDurationMs)
                _state.update {
                    it.copy(
                        liveReasoningText = reply.reasoning,
                        liveThinkingMs = reply.thinkingDurationMs,
                        liveAssistantText = finalClean,
                        turnCount = it.turnCount + 1,
                    )
                }

                // If TTS wasn't ready or nothing was queued, smoothly return to listening after brief pause
                if (pendingUtterances.get() == 0 && _state.value.isActive) {
                    if (!_state.value.isMuted) {
                        scheduleListenRestart(delayMs = 900L, hint = "请继续说话…")
                    } else {
                        _state.update { it.copy(phase = VoiceCallPhase.MUTED, statusHint = "已静音，点击麦克风继续") }
                    }
                }
            } catch (ce: CancellationException) {
                streamFinished = true
                throw ce
            } catch (err: Exception) {
                streamFinished = true
                _state.update {
                    it.copy(
                        phase = VoiceCallPhase.ERROR,
                        audioLevel = 0f,
                        statusHint = err.message ?: "请求失败，点击中间按钮重试",
                    )
                }
            }
        }
    }
}
