package com.bilipure.music.core.ai

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class DeepSeekChatMessage(
    val id: String = UUID.randomUUID().toString().take(12),
    val role: String, // "user" or "assistant"
    val content: String,
    val reasoning: String = "",
    val thinkingDurationMs: Long = 0L,
    val modelLabel: String = "",
    val agentSummary: String = "",
    val videoCards: List<AgentVideoCard> = emptyList(),
    val trackCards: List<AgentTrackCard> = emptyList(),
    val liveCards: List<AgentLiveCard> = emptyList(),
    val actionChips: List<AgentActionChip> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class DeepSeekChatThread(
    val id: String = "ds_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}",
    val title: String = "新对话",
    val messages: List<DeepSeekChatMessage> = emptyList(),
    val updatedAtMs: Long = System.currentTimeMillis(),
)

/**
 * Local JSON persistence for the 2F X/Grok-style DeepSeek AI Assistant chat history.
 */
object DeepSeekChatStore {

    private const val FILE_NAME = "miku_deepseek_chats_v1.json"
    private const val MAX_THREADS = 60
    private const val MAX_MESSAGES_PER_THREAD = 60

    private val lock = Any()
    @Volatile
    private var initialized = false
    private val _threads = MutableStateFlow<List<DeepSeekChatThread>>(emptyList())
    val threads: StateFlow<List<DeepSeekChatThread>> = _threads.asStateFlow()

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            _threads.value = loadFromFile(file)
            initialized = true
        }
    }

    fun saveTurn(
        context: Context,
        threadId: String?,
        userText: String,
        assistantText: String,
        modelLabel: String,
        reasoning: String = "",
        thinkingDurationMs: Long = 0L,
        agentSummary: String = "",
        videoCards: List<AgentVideoCard> = emptyList(),
        trackCards: List<AgentTrackCard> = emptyList(),
        liveCards: List<AgentLiveCard> = emptyList(),
        actionChips: List<AgentActionChip> = emptyList(),
    ): DeepSeekChatThread {
        ensureInitialized(context)
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        return saveTurnToFile(
            file = file,
            threadId = threadId,
            userText = userText,
            assistantText = assistantText,
            modelLabel = modelLabel,
            reasoning = reasoning,
            thinkingDurationMs = thinkingDurationMs,
            agentSummary = agentSummary,
            videoCards = videoCards,
            trackCards = trackCards,
            liveCards = liveCards,
            actionChips = actionChips,
        )
    }

    internal fun resetForTests(initial: List<DeepSeekChatThread> = emptyList()) {
        synchronized(lock) {
            _threads.value = initial
            initialized = true
        }
    }

    internal fun saveTurnToFile(
        file: File,
        threadId: String?,
        userText: String,
        assistantText: String,
        modelLabel: String,
        reasoning: String = "",
        thinkingDurationMs: Long = 0L,
        agentSummary: String = "",
        videoCards: List<AgentVideoCard> = emptyList(),
        trackCards: List<AgentTrackCard> = emptyList(),
        liveCards: List<AgentLiveCard> = emptyList(),
        actionChips: List<AgentActionChip> = emptyList(),
        now: Long = System.currentTimeMillis(),
    ): DeepSeekChatThread {
        return synchronized(lock) {
            val current = _threads.value.toMutableList()
            val idx = if (!threadId.isNullOrBlank()) current.indexOfFirst { it.id == threadId } else -1
            val userMsg = DeepSeekChatMessage(role = "user", content = userText.trim(), createdAtMs = now)
            val botMsg = DeepSeekChatMessage(
                role = "assistant",
                content = assistantText.trim(),
                reasoning = reasoning.trim(),
                thinkingDurationMs = thinkingDurationMs.coerceAtLeast(0L),
                modelLabel = modelLabel,
                agentSummary = agentSummary.trim(),
                videoCards = videoCards,
                trackCards = trackCards,
                liveCards = liveCards,
                actionChips = actionChips,
                createdAtMs = now + 1L,
            )
            val updated = if (idx >= 0) {
                val prev = current.removeAt(idx)
                prev.copy(
                    messages = (prev.messages + userMsg + botMsg).takeLast(MAX_MESSAGES_PER_THREAD),
                    updatedAtMs = now,
                )
            } else {
                DeepSeekChatThread(
                    title = userText.trim().replace("\n", " ").take(24).ifBlank { "新对话" },
                    messages = listOf(userMsg, botMsg),
                    updatedAtMs = now,
                )
            }
            current.add(0, updated)
            val trimmed = current.take(MAX_THREADS)
            _threads.value = trimmed
            writeToFile(file, trimmed)
            updated
        }
    }

    fun deleteThread(context: Context, threadId: String) {
        ensureInitialized(context)
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        synchronized(lock) {
            val next = _threads.value.filterNot { it.id == threadId }
            _threads.value = next
            writeToFile(file, next)
        }
    }

    fun clearAll(context: Context) {
        ensureInitialized(context)
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        synchronized(lock) {
            _threads.value = emptyList()
            writeToFile(file, emptyList())
        }
    }

    private val jsonCodec = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    internal fun loadFromFile(file: File): List<DeepSeekChatThread> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) return emptyList()
            jsonCodec.decodeFromString<List<DeepSeekChatThread>>(raw)
                .filter { it.id.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun writeToFile(file: File, threads: List<DeepSeekChatThread>) {
        runCatching {
            file.parentFile?.mkdirs()
            val encoded = jsonCodec.encodeToString(threads)
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(encoded, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(encoded, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }
}
