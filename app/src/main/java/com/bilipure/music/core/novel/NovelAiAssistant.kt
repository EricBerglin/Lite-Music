package com.bilipure.music.core.novel

import com.bilipure.music.core.ai.DeepSeekClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Optional AI Reading Assistant powered by MikuMiku's existing [DeepSeekClient]:
 * 1. **AI 前情回顾**: Strictly summarizes ONLY chapters up to [currentChapterIndex] (NEVER reads unread chapters -> zero spoilers!).
 * 2. **AI 人物关系**: Extracts characters, roles, relationships, factions, and key events strictly from read chapters.
 * 3. **AI 小说推荐**: Re-ranks ONLY real candidate books fetched from active sources (NEVER fabricates non-existent books!).
 * - Completely optional: if API key is not configured or user has not granted consent, returns a clean friendly error.
 */
class NovelAiAssistant(
    private val deepSeekClient: DeepSeekClient,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun isAiConfigured(): Boolean = deepSeekClient.isConfigured()

    suspend fun generateStoryRecap(
        bookTitle: String,
        currentChapterIndex: Int,
        readChapters: List<NovelChapterContent>,
    ): Result<NovelAiRecapResult> = runCatching {
        check(deepSeekClient.isConfigured()) { "尚未配置 AI API Key，请前往设置页配置后使用" }
        // STRICT ANTI-SPOILER GUARD: hard-filter to <= currentChapterIndex!
        val safeRead = readChapters
            .filter { it.chapterIndex <= currentChapterIndex && it.text.isNotBlank() }
            .sortedBy { it.chapterIndex }
            .takeLast(6)
        check(safeRead.isNotEmpty()) { "暂无已读章节正文可供回顾" }

        val excerptBuilder = StringBuilder()
        for (ch in safeRead) {
            excerptBuilder.append("【第${ch.chapterIndex + 1}章 ${ch.chapterTitle}】\n")
            excerptBuilder.append(ch.text.take(1_100)).append("\n\n")
        }
        val latest = safeRead.last()
        val systemPrompt = """
            你是专业的小说阅读助手。用户正在阅读《$bookTitle》，当前仅读到第${latest.chapterIndex + 1}章「${latest.chapterTitle}」。
            严格遵守防剧透原则：你只能根据下面提供的已读章节文本进行总结，严禁提及任何后续剧情或你记忆中的未读情节！
            请仅输出严格 JSON：{"summary":"200字以内精炼剧情回顾","keyPlotPoints":["要点1","要点2","要点3"]}
        """.trimIndent()

        val raw = deepSeekClient.chatJson(
            systemPrompt = systemPrompt,
            userPrompt = excerptBuilder.toString().take(7_000),
            maxTokens = 700,
        )
        val obj = raw ?: error("AI 未返回有效的回顾结果")
        val summary = obj["summary"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        val points = obj["keyPlotPoints"]?.jsonArray.orEmpty()
            .mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
            .filter { it.isNotBlank() }
        NovelAiRecapResult(
            throughChapterIndex = latest.chapterIndex,
            throughChapterTitle = latest.chapterTitle,
            summary = summary.ifBlank { "已完成前情回顾分析。" },
            keyPlotPoints = points,
        )
    }

    suspend fun analyzeCharacters(
        bookTitle: String,
        currentChapterIndex: Int,
        readChapters: List<NovelChapterContent>,
    ): Result<NovelAiCharacterGraph> = runCatching {
        check(deepSeekClient.isConfigured()) { "尚未配置 AI API Key，请前往设置页配置后使用" }
        val safeRead = readChapters
            .filter { it.chapterIndex <= currentChapterIndex && it.text.isNotBlank() }
            .sortedBy { it.chapterIndex }
            .takeLast(8)
        check(safeRead.isNotEmpty()) { "暂无已读章节可供提取人物关系" }

        val excerptBuilder = StringBuilder()
        for (ch in safeRead) {
            excerptBuilder.append("【${ch.chapterTitle}】\n").append(ch.text.take(900)).append("\n\n")
        }
        val systemPrompt = """
            你是严谨的小说人物关系整理助手。请仅依据下面已读文本整理《$bookTitle》的人物与事件，严禁剧透未读内容！
            仅输出严格 JSON：
            {"characters":[{"name":"姓名","role":"身份","relationships":"与其他角色的关系","factionOrLocation":"所属势力或地点"}],"keyEvents":["已发生的重要事件1","事件2"]}
        """.trimIndent()

        val raw = deepSeekClient.chatJson(
            systemPrompt = systemPrompt,
            userPrompt = excerptBuilder.toString().take(7_500),
            maxTokens = 900,
        )
        val obj = raw ?: error("AI 未返回有效的人物关系")
        val chars = obj["characters"]?.jsonArray.orEmpty().mapNotNull { el ->
            val co = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val name = co["name"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            if (name.isBlank()) return@mapNotNull null
            NovelAiCharacterEntry(
                name = name,
                role = co["role"]?.jsonPrimitive?.contentOrNull.orEmpty().trim(),
                relationships = co["relationships"]?.jsonPrimitive?.contentOrNull.orEmpty().trim(),
                factionOrLocation = co["factionOrLocation"]?.jsonPrimitive?.contentOrNull.orEmpty().trim(),
            )
        }
        val events = obj["keyEvents"]?.jsonArray.orEmpty()
            .mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
            .filter { it.isNotBlank() }
        NovelAiCharacterGraph(
            throughChapterIndex = safeRead.last().chapterIndex,
            characters = chars,
            keyEvents = events,
        )
    }

    /**
     * Re-ranks ONLY genuine existing candidate books fetched from active sources.
     * NEVER generates or invents fictional book titles!
     */
    suspend fun rerankRealCandidates(
        tasteSummary: String,
        realCandidates: List<NovelBook>,
    ): List<NovelBook> {
        if (!deepSeekClient.isConfigured() || realCandidates.size <= 3) return realCandidates
        val byId = realCandidates.associateBy { it.unifiedId }
        val promptList = realCandidates.take(20).joinToString("\n") { b ->
            "${b.unifiedId} | ${b.title} | ${b.author} | ${b.category.labelZh} | ${b.intro.take(60)}"
        }
        val systemPrompt = """
            根据读者阅读偏好，从以下真实存在的候选书单中选出最契合的 8 本并按推荐度降序排列。
            严禁编造列表之外的任何书名或 ID！
            仅输出严格 JSON：{"ids":["unifiedId1","unifiedId2"]}
        """.trimIndent()
        val obj = runCatching {
            deepSeekClient.chatJson(
                systemPrompt = systemPrompt,
                userPrompt = "读者偏好：$tasteSummary\n\n候选书单：\n$promptList",
                maxTokens = 300,
            )
        }.getOrNull() ?: return realCandidates

        val pickedIds = obj["ids"]?.jsonArray.orEmpty()
            .mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
            .filter { it in byId }
            .distinct()
        if (pickedIds.isEmpty()) return realCandidates

        val pickedBooks = pickedIds.mapNotNull { byId[it] }
        val remainder = realCandidates.filterNot { it.unifiedId in pickedIds }
        return pickedBooks + remainder
    }
}
