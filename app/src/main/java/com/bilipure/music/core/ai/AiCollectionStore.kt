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

/**
 * Strictly separates concise AI Analysis (AI 分析 · 简短速览) from comprehensive AI Summary (AI 总结 · 深度长文).
 */
@Serializable
enum class AiCollectionKind(
    val id: String,
    val labelZh: String,
    val shortBadge: String,
    val descriptionZh: String,
) {
    ANALYSIS(
        id = "analysis",
        labelZh = "AI 分析",
        shortBadge = "简短分析",
        descriptionZh = "简明看点拆解、背景要点与评论风向",
    ),
    SUMMARY(
        id = "summary",
        labelZh = "AI 总结",
        shortBadge = "深度总结",
        descriptionZh = "结构化长篇梳理、关键论据与可执行要点",
    );

    companion object {
        fun fromId(raw: String?): AiCollectionKind =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: ANALYSIS
    }
}

@Serializable
data class AiCollectionChatTurn(
    val role: String, // "user" or "assistant"
    val content: String,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class AiCollectionRecord(
    val id: String,
    val kind: AiCollectionKind,
    val title: String,
    val sourceType: String = "video", // "video", "article", "web"
    val sourceId: String = "",
    val authorName: String = "",
    val content: String,
    val contextBrief: String = "",
    val modelLabel: String = "",
    val followUps: List<AiCollectionChatTurn> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = createdAtMs,
)

/**
 * Thread-safe persistent on-device store for Settings -> 「AI 收藏」.
 * Stores AI Analysis (简短) and AI Summary (长篇) separately, together with persisted
 * multi-turn DeepSeek follow-up conversations so users can reopen any record and continue chatting.
 */
object AiCollectionStore {

    private const val FILE_NAME = "miku_ai_collections_v1.json"
    private const val MAX_RECORDS = 200
    private const val MAX_TURNS_PER_RECORD = 40

    private val lock = Any()
    @Volatile
    private var initialized = false
    private val _records = MutableStateFlow<List<AiCollectionRecord>>(emptyList())
    val records: StateFlow<List<AiCollectionRecord>> = _records.asStateFlow()

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            _records.value = loadFromFile(file)
            initialized = true
        }
    }

    fun saveOrUpdate(
        context: Context,
        kind: AiCollectionKind,
        sourceId: String,
        title: String,
        authorName: String,
        content: String,
        contextBrief: String = "",
        modelLabel: String = "",
        sourceType: String = "video",
        initialFollowUps: List<AiCollectionChatTurn> = emptyList(),
    ): AiCollectionRecord {
        ensureInitialized(context)
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        return saveOrUpdateToFile(
            file = file,
            kind = kind,
            sourceId = sourceId,
            title = title,
            authorName = authorName,
            content = content,
            contextBrief = contextBrief,
            modelLabel = modelLabel,
            sourceType = sourceType,
            initialFollowUps = initialFollowUps,
        )
    }

    fun appendFollowUpTurn(
        context: Context,
        recordId: String,
        userQuestion: String,
        assistantReply: String,
    ): AiCollectionRecord? {
        ensureInitialized(context)
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        return appendFollowUpTurnToFile(file, recordId, userQuestion, assistantReply)
    }

    fun delete(context: Context, recordId: String) {
        ensureInitialized(context)
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        synchronized(lock) {
            val next = _records.value.filterNot { it.id == recordId }
            _records.value = next
            writeToFile(file, next)
        }
    }

    fun clearByKind(context: Context, kind: AiCollectionKind?) {
        ensureInitialized(context)
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        synchronized(lock) {
            val next = if (kind == null) emptyList() else _records.value.filterNot { it.kind == kind }
            _records.value = next
            writeToFile(file, next)
        }
    }

    // ---- File-backed pure methods (directly unit-testable without Android Context!) ----

    internal fun resetForTests(initial: List<AiCollectionRecord> = emptyList()) {
        synchronized(lock) {
            _records.value = initial
            initialized = true
        }
    }

    internal fun saveOrUpdateToFile(
        file: File,
        kind: AiCollectionKind,
        sourceId: String,
        title: String,
        authorName: String,
        content: String,
        contextBrief: String = "",
        modelLabel: String = "",
        sourceType: String = "video",
        initialFollowUps: List<AiCollectionChatTurn> = emptyList(),
        nowMs: Long = System.currentTimeMillis(),
    ): AiCollectionRecord = synchronized(lock) {
        val cleanContent = content.trim()
        val cleanTitle = title.trim().ifBlank { "未命名内容" }
        val cleanSourceId = sourceId.trim()
        val current = _records.value.toMutableList()
        val existingIdx = if (cleanSourceId.isNotBlank()) {
            current.indexOfFirst { it.kind == kind && it.sourceId == cleanSourceId }
        } else {
            -1
        }
        val saved = if (existingIdx >= 0) {
            val prev = current.removeAt(existingIdx)
            prev.copy(
                title = cleanTitle,
                authorName = authorName.trim().ifBlank { prev.authorName },
                content = cleanContent,
                contextBrief = contextBrief.trim().ifBlank { prev.contextBrief },
                modelLabel = modelLabel.trim().ifBlank { prev.modelLabel },
                followUps = if (initialFollowUps.isNotEmpty()) {
                    initialFollowUps.takeLast(MAX_TURNS_PER_RECORD)
                } else {
                    prev.followUps
                },
                updatedAtMs = nowMs,
            )
        } else {
            AiCollectionRecord(
                id = "${kind.id}_${nowMs}_${UUID.randomUUID().toString().take(8)}",
                kind = kind,
                title = cleanTitle,
                sourceType = sourceType,
                sourceId = cleanSourceId,
                authorName = authorName.trim(),
                content = cleanContent,
                contextBrief = contextBrief.trim(),
                modelLabel = modelLabel.trim(),
                followUps = initialFollowUps.takeLast(MAX_TURNS_PER_RECORD),
                createdAtMs = nowMs,
                updatedAtMs = nowMs,
            )
        }
        current.add(0, saved)
        val trimmed = current.take(MAX_RECORDS)
        _records.value = trimmed
        writeToFile(file, trimmed)
        saved
    }

    internal fun appendFollowUpTurnToFile(
        file: File,
        recordId: String,
        userQuestion: String,
        assistantReply: String,
        nowMs: Long = System.currentTimeMillis(),
    ): AiCollectionRecord? = synchronized(lock) {
        val current = _records.value.toMutableList()
        val idx = current.indexOfFirst { it.id == recordId }
        if (idx < 0) return@synchronized null
        val prev = current.removeAt(idx)
        val updatedTurns = (
            prev.followUps +
                AiCollectionChatTurn(role = "user", content = userQuestion.trim(), createdAtMs = nowMs) +
                AiCollectionChatTurn(role = "assistant", content = assistantReply.trim(), createdAtMs = nowMs + 1L)
            ).takeLast(MAX_TURNS_PER_RECORD)
        val next = prev.copy(
            followUps = updatedTurns,
            updatedAtMs = nowMs,
        )
        current.add(0, next)
        _records.value = current
        writeToFile(file, current)
        next
    }

    private val jsonCodec = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    internal fun loadFromFile(file: File): List<AiCollectionRecord> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) return emptyList()
            jsonCodec.decodeFromString<List<AiCollectionRecord>>(raw)
                .filter { it.id.isNotBlank() && it.content.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    internal fun writeToFile(file: File, list: List<AiCollectionRecord>) {
        runCatching {
            file.parentFile?.mkdirs()
            val encoded = jsonCodec.encodeToString(list)
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(encoded, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(encoded, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }
}
