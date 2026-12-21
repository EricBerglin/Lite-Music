package com.bilipure.music.core.novel

import java.util.concurrent.ConcurrentHashMap

/**
 * Sliding-window BookSource Health & Cooldown Manager:
 * - Tracks per-source content success rate, chapter completeness, text quality, timeliness, and speed.
 * - Triggers exponential cooldown backoff on consecutive failures so flaky sites never stall reading.
 */
class NovelSourceHealthManager(
    private val persist: (NovelSourceHealth) -> Unit = {},
    initialSnapshots: Map<String, NovelSourceHealth> = emptyMap(),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val stats = ConcurrentHashMap<String, NovelSourceHealth>().apply {
        putAll(initialSnapshots)
    }

    fun getHealth(sourceId: String): NovelSourceHealth =
        stats[sourceId] ?: NovelSourceHealth(sourceId = sourceId)

    fun score(sourceId: String): Double = getHealth(sourceId).computeScore(clockMs())

    fun isInCooldown(sourceId: String): Boolean = getHealth(sourceId).cooldownUntilMs > clockMs()

    fun recordSuccess(
        sourceId: String,
        latencyMs: Long,
        textQuality: Double = 1.0,
        chapterCompleteness: Double = 1.0,
    ) {
        val prev = getHealth(sourceId)
        val attempts = (prev.contentAttempts + 1).coerceAtMost(40)
        val successes = if (prev.contentAttempts >= 40) {
            ((prev.contentSuccesses * 39 / 40) + 1).coerceAtMost(40)
        } else {
            prev.contentSuccesses + 1
        }
        val blendedLatency = if (prev.contentAttempts == 0) latencyMs else ((prev.avgLatencyMs * 3 + latencyMs) / 4)
        val updated = prev.copy(
            contentAttempts = attempts,
            contentSuccesses = successes,
            avgChapterCompleteness = (prev.avgChapterCompleteness * 0.7 + chapterCompleteness * 0.3).coerceIn(0.0, 1.0),
            avgTextQuality = (prev.avgTextQuality * 0.7 + textQuality * 0.3).coerceIn(0.0, 1.0),
            avgLatencyMs = blendedLatency.coerceAtLeast(1L),
            consecutiveFailures = 0,
            cooldownUntilMs = 0L,
            lastCheckedAtMs = clockMs(),
            lastError = "",
        )
        stats[sourceId] = updated
        persist(updated)
    }

    fun recordFailure(sourceId: String, error: String) {
        val prev = getHealth(sourceId)
        val attempts = (prev.contentAttempts + 1).coerceAtMost(40)
        val successes = if (prev.contentAttempts >= 40) (prev.contentSuccesses * 39 / 40) else prev.contentSuccesses
        val failures = prev.consecutiveFailures + 1
        // Exponential backoff cooldown starting after 2 consecutive failures: 30s -> 60s -> 120s -> 300s
        val cooldown = if (failures >= 2) {
            val backoffMs = (30_000L shl (failures - 2).coerceAtMost(3)).coerceAtMost(300_000L)
            clockMs() + backoffMs
        } else {
            0L
        }
        val updated = prev.copy(
            contentAttempts = attempts,
            contentSuccesses = successes,
            consecutiveFailures = failures,
            cooldownUntilMs = cooldown,
            lastCheckedAtMs = clockMs(),
            lastError = error.take(120),
        )
        stats[sourceId] = updated
        persist(updated)
    }

    fun resetCooldown(sourceId: String) {
        val prev = getHealth(sourceId)
        val updated = prev.copy(consecutiveFailures = 0, cooldownUntilMs = 0L)
        stats[sourceId] = updated
        persist(updated)
    }
}

/**
 * Intelligent Book Source Selector & Safe Chapter Alignment Matcher:
 * - Ranks alternate bindings by health score (skipping sources in failure cooldown).
 * - Matches chapters across sources by extracted chapter number + normalized title + neighbor context.
 * - NEVER blindly maps by raw array index; flags `needsUserConfirmation = true` when match confidence < 0.70.
 */
object NovelSourceSelector {

    private val ARABIC_NUM_REGEX = Regex("""第\s*(\d+)\s*[章节回卷集部]|chapter\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val CHINESE_NUM_REGEX = Regex("""第\s*([零〇一二两三四五六七八九十百千万]+)\s*[章节回卷集部]""")

    fun rankAlternateSources(
        bindings: List<NovelSourceBinding>,
        currentSourceId: String,
        healthManager: NovelSourceHealthManager,
    ): List<NovelSourceBinding> {
        return bindings
            .filter { it.sourceId != currentSourceId && it.supportsContent }
            .sortedWith(
                compareBy<NovelSourceBinding> { if (healthManager.isInCooldown(it.sourceId)) 1 else 0 }
                    .thenByDescending { healthManager.score(it.sourceId) }
                    .thenByDescending { it.chapterCount }
            )
    }

    fun matchChapterOnSwitch(
        currentChapterTitle: String,
        prevChapterTitle: String?,
        nextChapterTitle: String?,
        targetChapters: List<NovelChapter>,
    ): NovelChapterSwitchMatch? {
        if (targetChapters.isEmpty()) return null
        val curNum = extractChapterNumber(currentChapterTitle)
        val curClean = normalizeChapterTitle(currentChapterTitle)

        var bestIdx = -1
        var bestScore = 0f

        targetChapters.forEachIndexed { idx, cand ->
            var score = 0f
            val candNum = extractChapterNumber(cand.title)
            val candClean = normalizeChapterTitle(cand.title)

            if (curClean.isNotBlank() && curClean == candClean) {
                score += 0.72f
            } else if (curClean.length >= 2 && candClean.length >= 2 && (candClean.contains(curClean) || curClean.contains(candClean))) {
                score += 0.50f
            } else {
                score += (NovelDeduplicator.bigramSimilarity(curClean, candClean) * 0.45).toFloat()
            }

            if (curNum != null && candNum != null) {
                if (curNum == candNum) score += 0.45f
                else if (kotlin.math.abs(curNum - candNum) <= 1) score += 0.10f
                else score -= 0.25f
            }

            // Neighbor title confirmation bonus
            if (!prevChapterTitle.isNullOrBlank() && idx > 0) {
                val prevNorm = normalizeChapterTitle(prevChapterTitle)
                val targetPrevNorm = normalizeChapterTitle(targetChapters[idx - 1].title)
                if (prevNorm.isNotBlank() && prevNorm == targetPrevNorm) score += 0.15f
            }
            if (!nextChapterTitle.isNullOrBlank() && idx + 1 < targetChapters.size) {
                val nextNorm = normalizeChapterTitle(nextChapterTitle)
                val targetNextNorm = normalizeChapterTitle(targetChapters[idx + 1].title)
                if (nextNorm.isNotBlank() && nextNorm == targetNextNorm) score += 0.15f
            }

            if (score > bestScore) {
                bestScore = score
                bestIdx = idx
            }
        }

        if (bestIdx < 0) return null
        val clamped = bestScore.coerceIn(0f, 1f)
        return NovelChapterSwitchMatch(
            targetChapterIndex = bestIdx,
            targetChapterTitle = targetChapters[bestIdx].title,
            confidence = clamped,
            needsUserConfirmation = clamped < 0.70f,
        )
    }

    fun extractChapterNumber(title: String): Int? {
        val m1 = ARABIC_NUM_REGEX.find(title)
        if (m1 != null) {
            return (m1.groupValues[1].ifBlank { m1.groupValues[2] }).toIntOrNull()
        }
        val m2 = CHINESE_NUM_REGEX.find(title)
        if (m2 != null) {
            return parseChineseNumber(m2.groupValues[1])
        }
        return null
    }

    fun normalizeChapterTitle(title: String): String {
        val simp = NovelDeduplicator.toSimplified(title)
        return simp
            .replace(Regex("""第\s*[\d零〇一二两三四五六七八九十百千万]+\s*[章节回卷集部]"""), "")
            .replace(Regex("""chapter\s*\d+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""[\s:：\-—_·•.,，。!?！？()（）\[\]【】]+"""), "")
            .lowercase()
            .trim()
    }

    internal fun parseChineseNumber(raw: String): Int? {
        val digits = mapOf(
            '零' to 0, '〇' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3,
            '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9,
        )
        val units = mapOf('十' to 10, '百' to 100, '千' to 1000, '万' to 10000)
        var total = 0
        var section = 0
        var num = 0
        var seen = false
        for (ch in raw) {
            val d = digits[ch]
            val u = units[ch]
            when {
                d != null -> {
                    num = d
                    seen = true
                }
                u != null -> {
                    seen = true
                    if (u == 10000) {
                        section = (section + num) * 10000
                        total += section
                        section = 0
                        num = 0
                    } else {
                        val effective = if (num == 0 && u == 10 && section == 0) 1 else num
                        section += effective * u
                        num = 0
                    }
                }
            }
        }
        return if (seen) total + section + num else null
    }
}
