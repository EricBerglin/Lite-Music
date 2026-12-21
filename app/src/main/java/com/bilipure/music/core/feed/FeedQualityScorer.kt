package com.bilipure.music.core.feed

import kotlin.math.exp
import kotlin.math.ln

/**
 * 100-Point Cross-Platform Quality & Popularity Scorer:
 * - Log-transforms raw counts (`ln(1 + x)`) + within-platform percentile normalization so
 *   Bilibili (5000 likes), Zhihu (2000 upvotes), V2EX (200 replies), and Bangumi (8.3 rating) compete fairly.
 * - Bayesian smoothing for low-sample engagement rates & Bangumi ratings (`(v/(v+m))*R + (m/(v+m))*C`).
 * - Re-normalizes available signals + applies data-confidence weight for RSS platforms lacking like/view counts
 *   (NEVER treats missing metrics as 0 or invents fake counts!).
 */
class FeedQualityScorer(
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {

    private val sourceCredibility: Map<FeedPlatform, Double> = mapOf(
        FeedPlatform.BILIBILI to 0.90,
        FeedPlatform.ZHIHU to 0.92,
        FeedPlatform.GCORES to 0.94,
        FeedPlatform.CHUAPP to 0.95,
        FeedPlatform.ITHOME to 0.88,
        FeedPlatform.IFANR to 0.92,
        FeedPlatform.V2EX to 0.87,
        FeedPlatform.BANGUMI to 0.93,
    )

    fun scoreBatch(items: List<FeedItem>): List<FeedItem> {
        if (items.isEmpty()) return emptyList()
        val nowSec = clockMs() / 1000L

        // Compute within-platform log-metric reference distributions for fair percentile normalization
        val byPlatform = items.groupBy { it.platform }
        val platformStats = byPlatform.mapValues { (_, list) -> buildPlatformDistribution(list) }

        return items.map { item ->
            val stats = platformStats[item.platform] ?: PlatformDistribution()
            val (quality, popularity) = computeScores(item, stats, nowSec)
            item.copy(
                qualityScore = quality,
                popularityScore = popularity,
            )
        }
    }

    private data class PlatformDistribution(
        val logLikes: List<Double> = emptyList(),
        val logFavs: List<Double> = emptyList(),
        val logViews: List<Double> = emptyList(),
        val logComments: List<Double> = emptyList(),
    )

    private fun buildPlatformDistribution(list: List<FeedItem>): PlatformDistribution = PlatformDistribution(
        logLikes = list.mapNotNull { it.likeCount?.takeIf { v -> v >= 0L }?.let { v -> ln(1.0 + v) } }.sorted(),
        logFavs = list.mapNotNull { it.favoriteCount?.takeIf { v -> v >= 0L }?.let { v -> ln(1.0 + v) } }.sorted(),
        logViews = list.mapNotNull { it.viewCount?.takeIf { v -> v > 0L }?.let { v -> ln(1.0 + v) } }.sorted(),
        logComments = list.mapNotNull { it.commentCount?.takeIf { v -> v >= 0L }?.let { v -> ln(1.0 + v) } }.sorted(),
    )

    private fun computeScores(
        item: FeedItem,
        dist: PlatformDistribution,
        nowSec: Long,
    ): Pair<Double, Double> {
        val freshnessScore = computeFreshness100(item.publishTimeSec, nowSec, item.platform)
        val contentQuality100 = computeContentRichness100(item)

        // Special domain-accurate formula for Bangumi Anime Subjects (Bayesian rating confidence + doing count)
        if (item.platform == FeedPlatform.BANGUMI) {
            val rawScore = item.ratingScore
            val votes = item.ratingCount ?: 0
            val bayesianRating = if (rawScore != null && rawScore > 0.0) {
                val m = 45.0
                val priorC = 6.7
                ((votes / (votes + m)) * rawScore + (m / (votes + m)) * priorC)
            } else {
                6.5
            }
            val rating100 = ((bayesianRating - 3.0) / 6.5 * 100.0).coerceIn(25.0, 98.0)
            val doing100 = item.viewCount?.let { combineAbsoluteAndPercentile(ln(1.0 + it), dist.logViews, anchorLog = ln(1.0 + 3000.0)) } ?: 55.0
            val pop = (rating100 * 0.55 + doing100 * 0.35 + freshnessScore * 0.10).coerceIn(0.0, 100.0)
            val qual = (rating100 * 0.50 + doing100 * 0.25 + contentQuality100 * 0.15 + freshnessScore * 0.10).coerceIn(0.0, 100.0)
            return qual to pop
        }

        // Dedicated Zhihu Hot RSS scoring when official like/comment counts are unavailable:
        // Hot rank (40% relative weight) + Freshness (15%) + Content Quality (10%), re-normalized over available signals
        // (Personal Interest 25% + Novelty/Diversity 10% are combined in FeedDiversityEngine; rank is NEVER faked as likes!)
        if (item.platform == FeedPlatform.ZHIHU &&
            item.contentType == FeedContentType.QUESTION &&
            item.likeCount == null &&
            item.heatRank != null && item.heatRank > 0
        ) {
            val rank100 = (100.0 - (item.heatRank - 1) * 1.65).coerceIn(52.0, 99.0)
            // Available weights sum = 0.40 + 0.15 + 0.10 = 0.65 -> normalize cleanly
            val qual = ((rank100 * 0.40 + freshnessScore * 0.15 + contentQuality100 * 0.10) / 0.65).coerceIn(40.0, 95.0)
            val pop = (rank100 * 0.80 + freshnessScore * 0.20).coerceIn(45.0, 98.0)
            return qual to pop
        }

        // Zhihu Daily editorial scoring (never forces a hot list rank)
        if (item.platform == FeedPlatform.ZHIHU && item.contentType == FeedContentType.DAILY) {
            val qual = (contentQuality100 * 0.52 + freshnessScore * 0.28 + 92.0 * 0.20) * 0.94
            val pop = (freshnessScore * 0.50 + contentQuality100 * 0.50) * 0.76
            return qual.coerceIn(45.0, 92.0) to pop.coerceIn(30.0, 76.0)
        }

        // Dynamic weight re-normalization across actually present metrics (never penalize null metrics as 0!)
        // Target weights when all present: Like 25%, Fav 20%, View 15%, Comment 15%, EngagementRate 10%, Freshness 10%, Quality 5%
        var weightedSum = 0.0
        var totalWeight = 0.0
        var heatSum = 0.0
        var heatWeight = 0.0

        val likeScore = item.likeCount?.let { likes ->
            val anchor = when (item.platform) {
                FeedPlatform.ZHIHU -> ln(1.0 + 2500.0)
                else -> ln(1.0 + 5000.0)
            }
            combineAbsoluteAndPercentile(ln(1.0 + likes.coerceAtLeast(0L)), dist.logLikes, anchor)
        }
        if (likeScore != null) {
            weightedSum += likeScore * 0.25; totalWeight += 0.25
            heatSum += likeScore * 0.35; heatWeight += 0.35
        }

        val favScore = item.favoriteCount?.let { favs ->
            combineAbsoluteAndPercentile(ln(1.0 + favs.coerceAtLeast(0L)), dist.logFavs, ln(1.0 + 1800.0))
        }
        if (favScore != null) {
            weightedSum += favScore * 0.20; totalWeight += 0.20
            heatSum += favScore * 0.25; heatWeight += 0.25
        }

        val viewScore = item.viewCount?.takeIf { it > 0L }?.let { views ->
            combineAbsoluteAndPercentile(ln(1.0 + views), dist.logViews, ln(1.0 + 60_000.0))
        }
        if (viewScore != null) {
            weightedSum += viewScore * 0.15; totalWeight += 0.15
            heatSum += viewScore * 0.20; heatWeight += 0.20
        }

        val commentScore = item.commentCount?.let { replies ->
            val anchor = when (item.platform) {
                FeedPlatform.V2EX -> ln(1.0 + 180.0)
                FeedPlatform.ZHIHU -> ln(1.0 + 400.0)
                else -> ln(1.0 + 350.0)
            }
            combineAbsoluteAndPercentile(ln(1.0 + replies.coerceAtLeast(0L)), dist.logComments, anchor)
        }
        if (commentScore != null) {
            weightedSum += commentScore * 0.15; totalWeight += 0.15
            heatSum += commentScore * 0.20; heatWeight += 0.20
        }

        // Official Hot Rank bonus (Zhihu Hot List / V2EX Hot Topics)
        val rankScore = item.heatRank?.takeIf { it > 0 }?.let { rank ->
            (100.0 - (rank - 1) * 1.6).coerceIn(58.0, 99.0)
        }
        if (rankScore != null) {
            weightedSum += rankScore * 0.22; totalWeight += 0.22
            heatSum += rankScore * 0.35; heatWeight += 0.35
        }

        // Bayesian-smoothed engagement rate when both viewCount and like/fav/comment exist
        val vCount = item.viewCount
        if (vCount != null && vCount > 0L && (item.likeCount != null || item.favoriteCount != null || item.commentCount != null)) {
            val interactions = (item.likeCount ?: 0L) + (item.favoriteCount ?: 0L) * 1.5 + (item.commentCount ?: 0L) * 2.0
            // Prior smoothing (+800 pseudo-views at 3% rate) avoids tiny-sample distortion
            val smoothedRate = (interactions + 24.0) / (vCount.toDouble() + 800.0)
            val rate100 = (ln(1.0 + smoothedRate * 80.0) / ln(1.0 + 8.0) * 100.0).coerceIn(20.0, 98.0)
            weightedSum += rate100 * 0.10; totalWeight += 0.10
        }

        // Always available: Freshness + Content richness
        if (item.capabilities.providesRealHeatMetrics && totalWeight > 0.0) {
            weightedSum += freshnessScore * 0.10; totalWeight += 0.10
            weightedSum += contentQuality100 * 0.05; totalWeight += 0.05
            val quality = (weightedSum / totalWeight).coerceIn(0.0, 100.0)
            val popularity = if (heatWeight > 0.0) {
                (heatSum / heatWeight * 0.85 + freshnessScore * 0.15).coerceIn(0.0, 100.0)
            } else {
                quality * 0.85
            }
            return quality to popularity
        }

        // RSS media without raw heat metrics: re-normalized editorial quality + credibility + freshness
        // Capped slightly with a data-confidence factor (0.93) so missing metrics never artificially beat true viral hits
        val cred100 = (sourceCredibility[item.platform] ?: 0.85) * 100.0
        val editorialQuality = (contentQuality100 * 0.48 + freshnessScore * 0.28 + cred100 * 0.24) * 0.93
        val editorialPop = (freshnessScore * 0.55 + contentQuality100 * 0.45) * 0.72
        return editorialQuality.coerceIn(35.0, 91.0) to editorialPop.coerceIn(25.0, 74.0)
    }

    private fun combineAbsoluteAndPercentile(logVal: Double, sortedPlatformVals: List<Double>, anchorLog: Double): Double {
        val absolute = (logVal / anchorLog.coerceAtLeast(1.0) * 92.0).coerceIn(15.0, 98.0)
        if (sortedPlatformVals.size < 4) return absolute
        val rankIdx = sortedPlatformVals.indexOfLast { it <= logVal }.coerceAtLeast(0)
        val percentile = ((rankIdx + 1).toDouble() / sortedPlatformVals.size.toDouble()) * 100.0
        return (absolute * 0.55 + percentile * 0.45).coerceIn(15.0, 99.0)
    }

    private fun computeFreshness100(publishSec: Long, nowSec: Long, platform: FeedPlatform): Double {
        if (publishSec <= 0L) return 62.0
        val ageHours = ((nowSec - publishSec).coerceAtLeast(0L)) / 3600.0
        val halfLifeHours = when (platform) {
            FeedPlatform.ITHOME, FeedPlatform.V2EX -> 30.0
            FeedPlatform.ZHIHU, FeedPlatform.IFANR -> 54.0
            FeedPlatform.GCORES, FeedPlatform.CHUAPP -> 96.0
            FeedPlatform.BANGUMI -> 240.0
            FeedPlatform.BILIBILI -> 72.0
        }
        return (35.0 + 65.0 * exp(-ageHours / halfLifeHours)).coerceIn(30.0, 100.0)
    }

    private fun computeContentRichness100(item: FeedItem): Double {
        var score = 58.0
        if (item.title.length in 10..48) score += 8.0
        if (item.summary.length >= 60) score += 10.0
        if (item.availableBodyHtml.length >= 400) score += 10.0
        if (item.coverUrl.isNotBlank() || item.imageUrls.isNotEmpty()) score += 8.0
        if (item.authorName.isNotBlank()) score += 3.0
        if (item.biliExtra?.isOriginal == true) score += 5.0
        return score.coerceIn(40.0, 98.0)
    }
}

/**
 * Specialized Hot List (热门榜) ranker that strictly prioritizes items backed by real heat metrics
 * (Bilibili likes/views/favs, Zhihu hot rank/upvotes, V2EX hot replies, Bangumi score+votes).
 */
class FeedPopularityRanker {

    fun rankForHotList(items: List<FeedItem>, limit: Int = 30): List<FeedItem> {
        if (items.isEmpty()) return emptyList()
        val withRealHeat = items.filter {
            it.capabilities.providesRealHeatMetrics || (it.heatRank != null && it.heatRank > 0)
        }
        val primary = withRealHeat.sortedByDescending {
            it.popularityScore * 0.72 + it.qualityScore * 0.28
        }
        if (primary.size >= limit) return primary.take(limit)
        val primaryIds = primary.map { it.globalId }.toHashSet()
        val supplemental = items.asSequence()
            .filter { it.globalId !in primaryIds }
            .sortedByDescending { it.qualityScore * 0.65 + it.popularityScore * 0.35 }
            .take(limit - primary.size)
            .toList()
        return primary + supplemental
    }
}
