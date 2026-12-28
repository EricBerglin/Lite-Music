package com.bilipure.music.core.recommendation

import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.recommend.ContentSimilarity
import com.bilipure.music.core.recommend.RecBehaviorType
import com.bilipure.music.core.recommend.RecContentType
import com.bilipure.music.core.recommend.RecommendationEngine
import com.bilipure.music.domain.model.BiliVideoItem
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

/**
 * 3-tier User Interest Learning System powering BOTH Default and Custom Algorithm modes:
 * - Long-term interest (30-day half-life, weight 0.55) — shared or per-profile
 * - Short-term interest (3-day half-life, weight 0.30) — isolated per algorithm profile
 * - Session interest (current browsing session, weight 0.15) — decays as user moves on
 *
 * Also handles:
 * - Duration-normalized incremental video watch milestones (30% / 50% / 90%, never double-counted)
 * - Auto-preview vs active click distinction
 * - Separate live stream watch feedback (10s / 30s / 2m / 5m / follow / revisit)
 * - Explainable interest profile snapshot for 「我的兴趣画像」 UI & AI bias calibration.
 */
class UserInterestManager(
    private val legacyEngine: RecommendationEngine,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private data class TimedSignal(
        val score: Double,
        val updatedAtMs: Long,
        val eventCount: Int,
    )

    data class InterestProfileSnapshot(
        val topCategories: List<Pair<String, Double>>,
        val topKeywords: List<Pair<String, Double>>,
        val topAuthors: List<Pair<String, Double>>,
        val platformExposureCounts: Map<String, Int>,
        val categoryExposureCounts: Map<String, Int>,
        val totalEffectiveWatches: Int,
        val totalFastSwipes: Int,
        val totalLikesOrFavs: Int,
        val totalNegativeFeedbacks: Int,
        val isLearningPaused: Boolean,
    )

    companion object {
        const val DAY_MS = 24L * 60L * 60L * 1000L
        const val LONG_TERM_HALF_LIFE_DAYS = 30.0
        const val SHORT_TERM_HALF_LIFE_DAYS = 3.0
        const val SESSION_HALF_LIFE_MIN = 25.0

        const val W_LONG = 0.55
        const val W_SHORT = 0.30
        const val W_SESSION = 0.15

        private const val MAX_SCORE_ABS = 120.0
    }

    // (dimension, key) -> long-term signal
    private val longTermSignals = ConcurrentHashMap<Pair<String, String>, TimedSignal>()
    // (profileId, dimension, key) -> short-term signal (isolated per algorithm profile!)
    private val shortTermSignals = ConcurrentHashMap<Triple<String, String, String>, TimedSignal>()
    // (dimension, key) -> current session signal
    private val sessionSignals = ConcurrentHashMap<Pair<String, String>, TimedSignal>()

    // Milestone guard per canonical content ID so 30% / 50% / 90% are credited incrementally without double-counting
    private val highestWatchMilestone = ConcurrentHashMap<String, Int>()
    private val liveVisitCounts = ConcurrentHashMap<String, Int>()

    // Real local telemetry counters for 「我的兴趣画像」 & AI bias analysis (zero fabricated numbers!)
    private val platformExposureCounts = ConcurrentHashMap<String, Int>()
    private val categoryExposureCounts = ConcurrentHashMap<String, Int>()
    @Volatile private var totalEffectiveWatches = 0
    @Volatile private var totalFastSwipes = 0
    @Volatile private var totalLikesOrFavs = 0
    @Volatile private var totalNegativeFeedbacks = 0
    @Volatile var isLearningPaused: Boolean = false

    fun recordExposureTelemetry(platform: String, category: String) {
        if (platform.isNotBlank()) {
            platformExposureCounts.merge(platform.lowercase(Locale.ROOT), 1, Int::plus)
        }
        if (category.isNotBlank()) {
            categoryExposureCounts.merge(category.trim(), 1, Int::plus)
        }
    }

    /**
     * Records accurate watch feedback from [WatchTimeAccumulator.WatchSnapshot].
     * Applies duration normalization so 15s short clips don't unfairly dominate 20m documentaries,
     * and scales down auto-preview weight to 0.25x compared to active clicks.
     */
    fun recordVideoWatchFeedback(
        profile: RecommendationProfile,
        video: BiliVideoItem,
        snapshot: WatchTimeAccumulator.WatchSnapshot,
    ) {
        if (isLearningPaused || !profile.autoLearnBehavior) return
        val cid = ContentIdentity.canonicalVideoId(video)
        val classification = ContentClassifier.classifyVideo(video)
        val previewScale = if (snapshot.isAutoPreview) 0.25 else 1.0

        // Duration normalization factor: 15s clips ~0.65x, 3m-20m ~1.0x, 30m+ ~1.18x
        val durSec = (snapshot.durationMs / 1000L).toInt().coerceAtLeast(video.durationSec)
        val durationNorm = when {
            durSec in 1..30 -> 0.65
            durSec in 31..120 -> 0.85
            durSec in 121..1200 -> 1.0
            durSec > 1200 -> 1.18
            else -> 0.90
        }

        // Incremental milestone credit: 30% -> +3, 50% -> +5 (delta +2), 90% -> +8 (delta +3)
        val targetTier = when {
            snapshot.coverageRatio >= 0.90f && snapshot.effectiveWatchMs >= 4_000L -> 3
            snapshot.coverageRatio >= 0.50f && snapshot.effectiveWatchMs >= 4_000L -> 2
            snapshot.coverageRatio >= 0.30f && snapshot.effectiveWatchMs >= 3_000L -> 1
            else -> 0
        }
        val prevTier = highestWatchMilestone[cid] ?: 0
        var deltaWeight = 0.0
        if (targetTier > prevTier) {
            highestWatchMilestone[cid] = targetTier
            val tierScore = mapOf(0 to 0.0, 1 to 3.0, 2 to 5.0, 3 to 8.0)
            deltaWeight += (tierScore[targetTier]!! - tierScore[prevTier]!!) * durationNorm * previewScale
            totalEffectiveWatches++
        }
        if (snapshot.replayCount > 0 && !snapshot.isAutoPreview) {
            deltaWeight += 5.0 * snapshot.replayCount.coerceAtMost(2)
        }

        if (deltaWeight != 0.0) {
            applySignals(
                profileId = profile.id,
                category = classification.primaryCategory,
                authorId = ContentIdentity.canonicalAuthorId(video),
                keywords = ContentSimilarity.extractKeywords(video.title, classification.primaryCategory),
                durationBucket = ContentSimilarity.durationBucket(durSec),
                weight = deltaWeight,
            )
        }

        // Also persist cooldown metadata in legacy SQLite store (using REAL effectiveWatchMs & coverageRatio!)
        if (!snapshot.isAutoPreview && snapshot.effectiveWatchMs >= 2_000L) {
            legacyEngine.recordVideoWatchProgress(
                bvid = video.bvid,
                title = video.title,
                authorMid = video.authorMid,
                category = classification.primaryCategory,
                coverUrl = video.coverUrl,
                durationSec = durSec,
                watchedMs = snapshot.effectiveWatchMs,
            )
        }
    }

    /** Records explicit card / player user feedback (like, favorite, follow, fast swipe, less similar, dislike). */
    fun recordExplicitVideoAction(
        profile: RecommendationProfile,
        video: BiliVideoItem,
        action: String,
        firstFrameRendered: Boolean = true,
    ) {
        if (isLearningPaused || !profile.autoLearnBehavior) return
        val classification = ContentClassifier.classifyVideo(video)
        val weight = when (action) {
            "fast_swipe" -> {
                if (!firstFrameRendered) 0.0 else {
                    totalFastSwipes++
                    -1.0
                }
            }
            "click" -> 2.0
            "more_like_this" -> 6.0
            "like" -> { totalLikesOrFavs++; 8.0 }
            "favorite" -> { totalLikesOrFavs++; 12.0 }
            "follow_author" -> 15.0
            "less_like_this" -> { totalNegativeFeedbacks++; -8.0 }
            "dislike" -> { totalNegativeFeedbacks++; -14.0 }
            "block_author" -> { totalNegativeFeedbacks++; -20.0 }
            else -> 0.0
        }
        if (weight == 0.0) return

        // Single fast swipe must NOT heavily penalize an entire category!
        val catScale = if (action == "fast_swipe") 0.35 else 1.0
        val authorScale = if (action == "fast_swipe") 0.25 else 1.0
        applySignals(
            profileId = profile.id,
            category = classification.primaryCategory,
            authorId = ContentIdentity.canonicalAuthorId(video),
            keywords = ContentSimilarity.extractKeywords(video.title, classification.primaryCategory),
            durationBucket = ContentSimilarity.durationBucket(video.durationSec),
            weight = weight,
            categoryScale = catScale,
            authorScale = authorScale,
        )

        val legacyBehavior = when (action) {
            "fast_swipe" -> RecBehaviorType.FAST_SWIPE
            "click" -> RecBehaviorType.CLICK
            "like" -> RecBehaviorType.LIKE
            "favorite" -> RecBehaviorType.FAVORITE
            "dislike", "block_author" -> RecBehaviorType.DISLIKE
            else -> null
        }
        if (legacyBehavior != null) {
            legacyEngine.recordBehavior(
                type = RecContentType.VIDEO,
                contentId = video.bvid,
                behavior = legacyBehavior,
                title = video.title,
                authorMid = video.authorMid,
                category = classification.primaryCategory,
                secondaryId = ContentIdentity.secondaryVideoId(video),
                coverUrl = video.coverUrl,
                durationSec = video.durationSec,
            )
        }
    }

    /** Separate live watch feedback: 10s / 30s / 2m / 5m / follow / revisit. */
    fun recordLiveWatchFeedback(
        profile: RecommendationProfile,
        room: LiveRoom,
        effectiveWatchMs: Long,
        followed: Boolean = false,
        disliked: Boolean = false,
    ) {
        if (isLearningPaused || !profile.autoLearnBehavior) return
        val anchorId = ContentIdentity.canonicalLiveAnchorId(room)
        val cls = ContentClassifier.classifyLiveRoom(room)
        val visits = liveVisitCounts.merge(anchorId, 1, Int::plus) ?: 1

        var weight = when {
            disliked -> { totalNegativeFeedbacks++; -12.0 }
            followed -> 14.0
            effectiveWatchMs >= 300_000L -> 10.0
            effectiveWatchMs >= 120_000L -> 6.5
            effectiveWatchMs >= 30_000L -> 3.5
            effectiveWatchMs >= 10_000L -> 1.5
            else -> 0.0
        }
        if (!disliked && visits >= 2 && effectiveWatchMs >= 10_000L) {
            weight += 3.0 // revisit bonus
        }
        if (weight == 0.0) return

        applySignals(
            profileId = profile.id,
            category = "live:${cls.primaryCategory}",
            authorId = anchorId,
            keywords = ContentSimilarity.extractKeywords(room.title, cls.primaryCategory),
            durationBucket = "",
            weight = weight,
        )
    }

    /** Computes combined 3-tier interest score in `[0.0, 1.0]` for a candidate video under [profile]. */
    fun scoreVideoInterest(
        profile: RecommendationProfile,
        video: BiliVideoItem,
        classification: ContentClassifier.ClassificationResult,
    ): Double {
        val now = clockMs()
        val catScore = combinedScore(profile, "category", classification.primaryCategory, now)
        val authorScore = combinedScore(profile, "author", ContentIdentity.canonicalAuthorId(video), now)
        val kws = ContentSimilarity.extractKeywords(video.title, classification.primaryCategory)
        val kwScore = if (kws.isEmpty()) 0.0 else kws.sumOf { combinedScore(profile, "keyword", it, now) } / kws.size
        val durBucket = ContentSimilarity.durationBucket(video.durationSec)
        val durScore = if (durBucket != "unknown") combinedScore(profile, "duration", durBucket, now) else 0.0

        // Also blend legacy SQLite learned scores so existing user history is respected immediately
        val legacyCat = if (profile.shareLongTermInterest) {
            legacyEngine.getInterestScore("category", classification.primaryCategory, now) * 0.35
        } else 0.0
        val legacyAuthor = if (profile.shareLongTermInterest && video.authorMid > 0L) {
            legacyEngine.getInterestScore("author", video.authorMid.toString(), now) * 0.25
        } else 0.0

        val raw = (catScore + legacyCat) * 0.42 + kwScore * 0.33 + (authorScore + legacyAuthor) * 0.17 + durScore * 0.08
        return sigmoid(raw / 12.0)
    }

    fun scoreAuthorAffinity(profile: RecommendationProfile, authorId: String, authorMid: Long = 0L): Double {
        val now = clockMs()
        val modern = combinedScore(profile, "author", authorId, now)
        val legacy = if (profile.shareLongTermInterest && authorMid > 0L) {
            legacyEngine.getInterestScore("author", authorMid.toString(), now) * 0.4
        } else 0.0
        return sigmoid((modern + legacy) / 10.0)
    }

    fun scoreDurationPreference(profile: RecommendationProfile, durationSec: Int): Double {
        val bucket = ContentSimilarity.durationBucket(durationSec)
        if (bucket == "unknown") return 0.5
        val raw = combinedScore(profile, "duration", bucket, clockMs())
        return sigmoid(raw / 8.0)
    }

    fun getTopLearnedKeywords(profile: RecommendationProfile, limit: Int = 8): List<String> {
        val now = clockMs()
        val keys = HashSet<String>()
        longTermSignals.keys.filter { it.first == "keyword" }.forEach { keys.add(it.second) }
        shortTermSignals.keys.filter { it.first == profile.id && it.second == "keyword" }.forEach { keys.add(it.third) }
        sessionSignals.keys.filter { it.first == "keyword" }.forEach { keys.add(it.second) }
        val scored = keys.map { k -> k to combinedScore(profile, "keyword", k, now) }
            .filter { it.second > 0.8 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
        return if (scored.size >= limit || !profile.shareLongTermInterest) {
            scored
        } else {
            (scored + legacyEngine.getTopInterestKeywords(limit)).distinct().take(limit)
        }
    }

    /**
     * Returns top learned interests for a single timeframe tier (real local data only):
     * - tier 0: Long-term (30-day half-life)
     * - tier 1: Short-term (3-day half-life, isolated per profile)
     * - tier 2: Current session
     */
    fun buildTierTopInterests(
        profile: RecommendationProfile,
        tier: Int,
        limit: Int = 6,
    ): List<Pair<String, Double>> {
        val now = clockMs()
        val scored = when (tier) {
            0 -> {
                val map = LinkedHashMap<String, Double>()
                longTermSignals.entries
                    .filter { it.key.first == "category" }
                    .forEach { (k, sig) ->
                        val v = decayDays(sig, now, LONG_TERM_HALF_LIFE_DAYS)
                        if (v > 0.25) map[k.second] = v
                    }
                if (map.isEmpty() && profile.shareLongTermInterest) {
                    AlgorithmCardStore.ALL_VIDEO_CATEGORIES.forEach { spec ->
                        val lv = legacyEngine.getInterestScore("category", spec.label, now)
                        if (lv > 0.3) map[spec.label] = lv
                    }
                }
                map.entries.map { it.key to it.value }
            }
            1 -> shortTermSignals.entries
                .filter { it.key.first == profile.id && it.key.second == "category" }
                .map { it.key.third to decayDays(it.value, now, SHORT_TERM_HALF_LIFE_DAYS) }
                .filter { it.second > 0.25 }
            else -> sessionSignals.entries
                .filter { it.key.first == "category" }
                .map { (k, sig) ->
                    val ageMin = ((now - sig.updatedAtMs).coerceAtLeast(0L)).toDouble() / 60_000.0
                    k.second to (sig.score * 0.5.pow(ageMin / SESSION_HALF_LIFE_MIN))
                }
                .filter { it.second > 0.2 }
        }
        return scored.sortedByDescending { it.second }.take(limit)
    }

    fun buildProfileSnapshot(profile: RecommendationProfile): InterestProfileSnapshot {
        val now = clockMs()
        fun collectTop(dim: String, limit: Int): List<Pair<String, Double>> {
            val keys = HashSet<String>()
            longTermSignals.keys.filter { it.first == dim }.forEach { keys.add(it.second) }
            shortTermSignals.keys.filter { it.first == profile.id && it.second == dim }.forEach { keys.add(it.third) }
            sessionSignals.keys.filter { it.first == dim }.forEach { keys.add(it.second) }
            return keys.map { k -> k to combinedScore(profile, dim, k, now) }
                .filter { it.second > 0.3 }
                .sortedByDescending { it.second }
                .take(limit)
        }
        return InterestProfileSnapshot(
            topCategories = collectTop("category", 10),
            topKeywords = collectTop("keyword", 12),
            topAuthors = collectTop("author", 8),
            platformExposureCounts = platformExposureCounts.toMap(),
            categoryExposureCounts = categoryExposureCounts.toMap(),
            totalEffectiveWatches = totalEffectiveWatches,
            totalFastSwipes = totalFastSwipes,
            totalLikesOrFavs = totalLikesOrFavs,
            totalNegativeFeedbacks = totalNegativeFeedbacks,
            isLearningPaused = isLearningPaused,
        )
    }

    fun clearRecentInterest(profileId: String) {
        sessionSignals.clear()
        shortTermSignals.keys.filter { it.first == profileId }.forEach { shortTermSignals.remove(it) }
    }

    fun resetAllLearnedInterest() {
        longTermSignals.clear()
        shortTermSignals.clear()
        sessionSignals.clear()
        highestWatchMilestone.clear()
        platformExposureCounts.clear()
        categoryExposureCounts.clear()
        totalEffectiveWatches = 0
        totalFastSwipes = 0
        totalLikesOrFavs = 0
        totalNegativeFeedbacks = 0
    }

    private fun applySignals(
        profileId: String,
        category: String,
        authorId: String,
        keywords: List<String>,
        durationBucket: String,
        weight: Double,
        categoryScale: Double = 1.0,
        authorScale: Double = 1.0,
    ) {
        val now = clockMs()
        val cleanCat = category.trim().lowercase(Locale.ROOT)
        if (cleanCat.isNotBlank()) {
            accumulateAllTiers(profileId, "category", cleanCat, weight * categoryScale, now)
        }
        if (authorId.isNotBlank()) {
            accumulateAllTiers(profileId, "author", authorId, weight * authorScale, now)
        }
        for (kw in keywords.take(8)) {
            val clean = kw.trim().lowercase(Locale.ROOT)
            if (clean.length in 2..16) {
                accumulateAllTiers(profileId, "keyword", clean, weight * 0.65, now)
            }
        }
        if (durationBucket.isNotBlank() && durationBucket != "unknown" && weight > 0) {
            accumulateAllTiers(profileId, "duration", durationBucket, weight * 0.4, now)
        }
    }

    private fun accumulateAllTiers(
        profileId: String,
        dim: String,
        key: String,
        delta: Double,
        nowMs: Long,
    ) {
        longTermSignals.compute(dim to key) { _, prev ->
            TimedSignal(((prev?.score ?: 0.0) + delta).coerceIn(-MAX_SCORE_ABS, MAX_SCORE_ABS), nowMs, (prev?.eventCount ?: 0) + 1)
        }
        shortTermSignals.compute(Triple(profileId, dim, key)) { _, prev ->
            TimedSignal(((prev?.score ?: 0.0) + delta).coerceIn(-MAX_SCORE_ABS, MAX_SCORE_ABS), nowMs, (prev?.eventCount ?: 0) + 1)
        }
        sessionSignals.compute(dim to key) { _, prev ->
            TimedSignal(((prev?.score ?: 0.0) + delta).coerceIn(-MAX_SCORE_ABS, MAX_SCORE_ABS), nowMs, (prev?.eventCount ?: 0) + 1)
        }
    }

    private fun combinedScore(profile: RecommendationProfile, dim: String, rawKey: String, nowMs: Long): Double {
        val key = rawKey.trim().lowercase(Locale.ROOT)
        val longVal = if (profile.shareLongTermInterest) {
            longTermSignals[dim to key]?.let { decayDays(it, nowMs, LONG_TERM_HALF_LIFE_DAYS) } ?: 0.0
        } else 0.0
        val shortVal = shortTermSignals[Triple(profile.id, dim, key)]?.let {
            decayDays(it, nowMs, SHORT_TERM_HALF_LIFE_DAYS)
        } ?: 0.0
        val sessVal = sessionSignals[dim to key]?.let {
            val ageMin = ((nowMs - it.updatedAtMs).coerceAtLeast(0L)).toDouble() / 60_000.0
            it.score * 0.5.pow(ageMin / SESSION_HALF_LIFE_MIN)
        } ?: 0.0

        return if (profile.shareLongTermInterest) {
            W_LONG * longVal + W_SHORT * shortVal + W_SESSION * sessVal
        } else {
            0.67 * shortVal + 0.33 * sessVal
        }
    }

    private fun decayDays(sig: TimedSignal, nowMs: Long, halfLifeDays: Double): Double {
        val ageDays = ((nowMs - sig.updatedAtMs).coerceAtLeast(0L)).toDouble() / DAY_MS.toDouble()
        return sig.score * 0.5.pow(ageDays / halfLifeDays)
    }

    private fun sigmoid(x: Double): Double = 1.0 / (1.0 + exp(-x.coerceIn(-12.0, 12.0)))
}
