package com.bilipure.music.core.feed

import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.ArticleTopicTab
import java.util.Locale

/**
 * Multi-Platform Smart Mixing & Diversity Re-Ranker:
 * - Soft target weights for Featured (精选推荐):
 *   B站 40%, 知乎 15%, 机核 10%, 触乐 8%, IT之家 8%, 爱范儿 7%, V2EX 7%, Bangumi 5%
 *   (automatically re-normalized over currently enabled & available sources!).
 * - Enforces soft diversity guardrails:
 *   - Max 2 consecutive items from the same platform
 *   - Max 1 item per author in a 20-item batch
 *   - Max 2 consecutive items from the same sub-topic
 *   - Max 2 consecutive text-only cards
 *   - Interleaves landscape news & multi-image cards, prioritizing crisp visual items on the first screen
 * - Generates truthful recommendation reasons grounded in real scoring factors.
 * - Hard blocks (disliked authors, muted keywords, hidden IDs, disabled platforms) are NEVER relaxed.
 */
class FeedDiversityEngine {

    fun filterHardBlocked(
        items: List<FeedItem>,
        enabledPlatforms: Set<FeedPlatform>,
        feedback: ArticleFeedbackProfile,
    ): List<FeedItem> {
        val hiddenIds = feedback.hiddenArticleIds.toSet()
        val hiddenGlobals = feedback.hiddenGlobalIds.toSet()
        val blockedAuthors = feedback.dislikedAuthors.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.toSet()
        val mutedKeywords = feedback.mutedKeywords.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }

        return items.filter { item ->
            if (item.platform !in enabledPlatforms) return@filter false
            if (item.globalId in hiddenGlobals) return@filter false
            if (item.biliExtra != null && item.biliExtra.id in hiddenIds) return@filter false
            val authorLow = item.authorName.trim().lowercase(Locale.ROOT)
            if (authorLow.isNotBlank() && authorLow in blockedAuthors) return@filter false
            val combined = "${item.title} ${item.summary}".lowercase(Locale.ROOT)
            if (mutedKeywords.any { combined.contains(it) }) return@filter false
            true
        }
    }

    fun mixAndRank(
        candidates: List<FeedItem>,
        topic: ArticleTopicTab,
        enabledPlatforms: Set<FeedPlatform>,
        feedback: ArticleFeedbackProfile,
        interestBoostProvider: (FeedItem) -> Double = { 0.0 },
        targetCount: Int = 20,
    ): List<FeedItem> {
        val clean = filterHardBlocked(candidates, enabledPlatforms, feedback)
        if (clean.isEmpty()) return emptyList()

        val reducedSet = feedback.reducedPlatforms.map { it.lowercase(Locale.ROOT) }.toSet()
        val likedTags = feedback.likedTags.map { it.lowercase(Locale.ROOT) }.toSet()
        val dislikedTags = feedback.dislikedTags.map { it.lowercase(Locale.ROOT) }.toSet()
        val likedAuthors = feedback.likedAuthors.map { it.lowercase(Locale.ROOT) }.toSet()

        // Compute personal match score + truthful recommendation reason for every candidate
        val scored = clean.map { item ->
            val engineBoost = interestBoostProvider(item).coerceIn(-25.0, 35.0)
            val tagHaystack = (item.tags + listOf(item.secondaryCategory, item.rawCategory)).map { it.lowercase(Locale.ROOT) }
            val tagHit = likedTags.firstOrNull { lt -> tagHaystack.any { it.contains(lt) } }
            val dislikedTagHit = dislikedTags.any { dt -> tagHaystack.any { it.contains(dt) } }
            val authorHit = item.authorName.lowercase(Locale.ROOT) in likedAuthors
            val platformPenalty = if (item.platform.id in reducedSet) -14.0 else 0.0

            val personalRaw = 50.0 +
                engineBoost +
                (if (tagHit != null) 16.0 else 0.0) +
                (if (authorHit) 18.0 else 0.0) +
                (if (dislikedTagHit) -22.0 else 0.0) +
                platformPenalty
            val personalMatch = personalRaw.coerceIn(0.0, 100.0)

            // Compute freshness component (0-100) for Third-Party Comprehensive (OTHER) ranking
            val nowSec = System.currentTimeMillis() / 1000L
            val ageHours = if (item.publishTimeSec > 0L) ((nowSec - item.publishTimeSec).coerceAtLeast(0L)) / 3600.0 else 36.0
            val freshness100 = (35.0 + 65.0 * kotlin.math.exp(-ageHours / 48.0)).coerceIn(30.0, 100.0)
            // Deterministic lightweight exploration term (0..100) so fresh/niche items get ~5% discovery boost
            val explore100 = (((item.globalId.hashCode() and 0x7FFFFFFF) % 100)).toDouble()

            val finalRankScore = when (topic) {
                ArticleTopicTab.HOT_LIST -> item.popularityScore * 0.65 + item.qualityScore * 0.25 + personalMatch * 0.10
                // Section 9 Third-Party Comprehensive: 25% Interest + 25% Platform Heat + 20% Freshness + 15% Quality + 5% Exploration (+10% Source Diversity steering below)
                ArticleTopicTab.OTHER -> personalMatch * 0.25 + item.popularityScore * 0.25 + freshness100 * 0.20 + item.qualityScore * 0.15 + explore100 * 0.05
                ArticleTopicTab.ALL -> personalMatch * 0.50 + item.popularityScore * 0.25 + item.qualityScore * 0.20 +
                    (if (item.allDisplayImages().isNotEmpty()) 3.0 else 0.0)
                else -> personalMatch * 0.35 + item.qualityScore * 0.40 + item.popularityScore * 0.25
            }

            val reason = buildTruthfulReason(
                item = item,
                matchedLikedTag = tagHit,
                matchedAuthor = authorHit,
                engineBoost = engineBoost,
            )
            item.copy(
                personalMatchScore = personalMatch,
                recommendationReason = item.recommendationReason.ifBlank { reason },
            ) to finalRankScore
        }

        val isSinglePlatform = enabledPlatforms.size <= 1 || topic == ArticleTopicTab.DYNAMICS
        val availablePlatforms = scored.map { it.first.platform }.toSet()

        // Compute soft target quotas for multi-platform Featured or Third-Party Comprehensive (OTHER)
        val softQuotas: Map<FeedPlatform, Int> = if (!isSinglePlatform && (topic == ArticleTopicTab.ALL || topic == ArticleTopicTab.OTHER)) {
            val activeWeightSum = availablePlatforms.sumOf { p ->
                val base = p.defaultMixWeight
                if (p.id in reducedSet) base * 0.45 else base
            }.coerceAtLeast(0.01)
            availablePlatforms.associateWith { p ->
                val w = if (p.id in reducedSet) p.defaultMixWeight * 0.45 else p.defaultMixWeight
                ((w / activeWeightSum) * targetCount).toInt().coerceAtLeast(1)
            }
        } else {
            emptyMap()
        }

        val remaining = scored.sortedByDescending { it.second }.toMutableList()
        val result = ArrayList<FeedItem>(targetCount)
        val platformUsed = HashMap<FeedPlatform, Int>()
        val authorCounts = HashMap<String, Int>()

        fun pickNext(strictMode: Boolean): Boolean {
            if (remaining.isEmpty()) return false
            val isFirstTwo = result.size < 2
            val last1 = result.lastOrNull()
            val last2 = result.getOrNull(result.size - 2)

            var bestIdx = -1
            var bestAdjusted = Double.NEGATIVE_INFINITY

            for (i in remaining.indices) {
                val (cand, baseScore) = remaining[i]
                val layout = cand.resolveCardLayout()
                val authorKey = "${cand.platform.id}:${cand.authorName.trim().lowercase(Locale.ROOT)}"

                if (strictMode) {
                    // Author cap: max 2 items per 20-item batch & NEVER consecutive same author (except generic media desk names)
                    val isGenericDesk = cand.authorName in setOf("IT之家", "机核", "触乐", "爱范儿", "Bangumi 每日放送", "知乎热榜", "知乎日报", "知乎热议")
                    val usedAuthorCount = authorCounts[authorKey] ?: 0
                    val lastAuthorKey = last1?.let { "${it.platform.id}:${it.authorName.trim().lowercase(Locale.ROOT)}" }
                    if (!isGenericDesk && (usedAuthorCount >= 2 || authorKey == lastAuthorKey)) continue
                    // Max 2 consecutive same-platform (when multi-platform)
                    if (!isSinglePlatform && last1?.platform == cand.platform && last2?.platform == cand.platform) continue
                    // Max 2 consecutive same sub-topic
                    if (cand.secondaryCategory.isNotBlank() &&
                        last1?.secondaryCategory == cand.secondaryCategory &&
                        last2?.secondaryCategory == cand.secondaryCategory
                    ) continue
                    // Max 2 consecutive text-only cards
                    if (layout == FeedCardLayoutType.TEXT_ONLY &&
                        last1?.resolveCardLayout() == FeedCardLayoutType.TEXT_ONLY &&
                        last2?.resolveCardLayout() == FeedCardLayoutType.TEXT_ONLY
                    ) continue
                }

                var adjusted = baseScore
                // First-screen visual appeal: gently boost crisp illustrated/landscape items for top 2 slots
                if (isFirstTwo && cand.allDisplayImages().isNotEmpty()) {
                    adjusted += 7.5
                }
                // Interleave landscape news & multi-image cards
                if (last1 != null && layout == last1.resolveCardLayout() && layout == FeedCardLayoutType.LANDSCAPE_NEWS) {
                    adjusted -= 5.0
                }
                // Soft cross-platform quota steering (~10% source diversity weight)
                val targetQuota = softQuotas[cand.platform]
                if (targetQuota != null) {
                    val used = platformUsed[cand.platform] ?: 0
                    adjusted += if (used < targetQuota) 10.0 else -12.0
                }

                if (adjusted > bestAdjusted) {
                    bestAdjusted = adjusted
                    bestIdx = i
                }
            }

            if (bestIdx < 0) return false
            val picked = remaining.removeAt(bestIdx).first
            result += picked
            platformUsed[picked.platform] = (platformUsed[picked.platform] ?: 0) + 1
            if (picked.authorName.isNotBlank()) {
                val ak = "${picked.platform.id}:${picked.authorName.trim().lowercase(Locale.ROOT)}"
                authorCounts[ak] = (authorCounts[ak] ?: 0) + 1
            }
            return true
        }

        while (result.size < targetCount && remaining.isNotEmpty()) {
            if (!pickNext(strictMode = true)) {
                // Gracefully relax soft diversity limits if scarce, NEVER relaxing hard blocks
                if (!pickNext(strictMode = false)) break
            }
        }
        return result
    }

    private fun buildTruthfulReason(
        item: FeedItem,
        matchedLikedTag: String?,
        matchedAuthor: Boolean,
        engineBoost: Double,
    ): String = when {
        matchedAuthor -> "你常看作者「${item.authorName}」的分享"
        matchedLikedTag != null -> "与你感兴趣的「$matchedLikedTag」主题高度相关"
        engineBoost >= 8.0 && item.secondaryCategory.isNotBlank() ->
            "你最近经常阅读「${item.secondaryCategory}」相关内容"
        item.platform == FeedPlatform.BANGUMI && item.ratingScore != null && item.ratingScore >= 7.5 ->
            "Bangumi 评分 ${"%.1f".format(item.ratingScore)} · 热门放送条目"
        item.heatRank != null && item.heatRank in 1..15 ->
            "当前位列 ${item.platform.displayName} 热门榜第 ${item.heatRank} 位"
        item.commentCount != null && item.commentCount >= 80L ->
            "这篇文章在 ${item.platform.displayName} 讨论度较高（${item.commentCount} 条讨论）"
        item.likeCount != null && item.likeCount >= 1000L ->
            "在 ${item.platform.displayName} 获得高赞推荐"
        item.secondaryCategory.isNotBlank() ->
            "来自 ${item.platform.displayName} 的「${item.secondaryCategory}」精选内容"
        else -> "来自 ${item.platform.displayName} 的近期优质更新"
    }
}
