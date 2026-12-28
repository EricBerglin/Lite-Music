package com.bilipure.music.core.recommendation

import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.recommend.ContentSimilarity
import com.bilipure.music.domain.model.BiliVideoItem
import java.util.Locale

/**
 * Unified Feed Mix & Diversity Scheduler:
 * 1. Deficit Round Robin (DRR) with 100-item sliding window for:
 *    - Video vs Live mix ratio (replaces hardcoded 1-in-5 / 1-in-10)
 *    - Per-platform relative weights (B站 / A站 videos; B站 / 虎牙 / 斗鱼 / A站 / YouTube / Twitch lives)
 * 2. Lightweight MMR (Maximal Marginal Relevance) greedy diversity re-ranking:
 *    `MMR = λ * relevance - (1 - λ) * maxSimilarity`
 *    plus configurable author & topic consecutive spacing caps.
 * 3. When a source's inventory is exhausted, gracefully reallocates remaining quota to active
 *    sources with available inventory (NEVER recycles duplicates via modulo!).
 */
class FeedMixScheduler {

    sealed class MixedFeedItem {
        abstract val stableKey: String
        abstract val platformKey: String
        abstract val reasonText: String

        data class VideoEntry(
            val video: BiliVideoItem,
            val primaryCategory: String,
            val score: Double,
            override val reasonText: String,
            val isExploration: Boolean = false,
            val aiCalibrated: Boolean = false,
        ) : MixedFeedItem() {
            override val stableKey: String get() = video.bvid
            override val platformKey: String get() = ContentIdentity.videoPlatformOf(video)
        }

        data class LiveEntry(
            val room: LiveRoom,
            val primaryCategory: String,
            val score: Double,
            override val reasonText: String,
        ) : MixedFeedItem() {
            override val stableKey: String get() = "live_card_${room.globalId}"
            override val platformKey: String get() = room.platform.name.lowercase(Locale.ROOT)
        }
    }

    data class ScoredVideo(
        val video: BiliVideoItem,
        val classification: ContentClassifier.ClassificationResult,
        val relevanceScore: Double,
        val reasonText: String,
        val isExploration: Boolean = false,
        val aiCalibrated: Boolean = false,
    )

    data class ScoredLive(
        val room: LiveRoom,
        val classification: ContentClassifier.ClassificationResult,
        val relevanceScore: Double,
        val reasonText: String,
    )

    // 100-item sliding window history for real ratio telemetry & deficit tracking
    private val recentTypesWindow = ArrayDeque<String>() // "video" | "live"
    private val recentVideoPlatformWindow = ArrayDeque<String>()
    private val recentLivePlatformWindow = ArrayDeque<String>()
    private val windowLock = Any()

    companion object {
        private const val WINDOW_SIZE = 100
    }

    fun resetWindows() {
        synchronized(windowLock) {
            recentTypesWindow.clear()
            recentVideoPlatformWindow.clear()
            recentLivePlatformWindow.clear()
        }
    }

    fun recentWindowSize(): Int = synchronized(windowLock) { recentTypesWindow.size }

    fun actualLiveRatioInWindow(): Double = synchronized(windowLock) {
        if (recentTypesWindow.isEmpty()) return 0.0
        recentTypesWindow.count { it == "live" }.toDouble() / recentTypesWindow.size.toDouble()
    }

    fun actualVideoPlatformShares(): Map<String, Double> = synchronized(windowLock) {
        if (recentVideoPlatformWindow.isEmpty()) return emptyMap()
        val total = recentVideoPlatformWindow.size.toDouble()
        recentVideoPlatformWindow.groupingBy { it }.eachCount().mapValues { it.value / total }
    }

    fun actualCombinedPlatformShares(): Map<String, Double> = synchronized(windowLock) {
        val total = recentTypesWindow.size
        if (total == 0) return emptyMap()
        val counts = LinkedHashMap<String, Int>()
        recentVideoPlatformWindow.forEach { p ->
            val label = when (p.lowercase(Locale.ROOT)) {
                "bilibili" -> "B站"
                "acfun" -> "AcFun"
                else -> p
            }
            counts[label] = (counts[label] ?: 0) + 1
        }
        recentLivePlatformWindow.forEach { p ->
            val label = when (p.lowercase(Locale.ROOT)) {
                "bilibili" -> "B站"
                "huya" -> "虎牙"
                "douyu" -> "斗鱼"
                "acfun" -> "AcFun"
                "youtube" -> "YouTube"
                "twitch" -> "Twitch"
                else -> p
            }
            counts[label] = (counts[label] ?: 0) + 1
        }
        val denom = counts.values.sum().coerceAtLeast(1).toDouble()
        counts.entries
            .sortedByDescending { it.value }
            .associate { it.key to (it.value / denom) }
    }

    /**
     * Applies lightweight MMR greedy re-ranking + author/topic consecutive limits on scored videos.
     * `MMR = λ * relevance - (1 - λ) * maxSimilarity`
     */
    fun rerankWithMmr(
        candidates: List<ScoredVideo>,
        targetCount: Int,
        profile: RecommendationProfile,
    ): List<ScoredVideo> {
        if (candidates.isEmpty() || targetCount <= 0) return emptyList()

        // λ defaults to 0.80, lowering slightly when user wants higher exploration/diversity
        val lambda = (0.85 - (profile.exploreRatioPercent / 100.0) * 0.25).coerceIn(0.65, 0.90)
        val maxConsecAuthor = profile.maxConsecutiveSameAuthor.coerceIn(1, 5)
        val maxConsecTopic = profile.maxConsecutiveSameTopic.coerceIn(1, 5)

        val remaining = candidates.sortedByDescending { it.relevanceScore }.toMutableList()
        val fps = HashMap<String, ContentSimilarity.ContentFingerprint>(remaining.size)
        for (c in remaining) {
            val cid = ContentIdentity.canonicalVideoId(c.video)
            fps[cid] = ContentSimilarity.fingerprintOf(
                contentId = cid,
                secondaryId = ContentIdentity.secondaryVideoId(c.video),
                title = c.video.title,
                authorMid = c.video.authorMid,
                durationSec = c.video.durationSec,
                coverUrl = c.video.coverUrl,
            )
        }

        val picked = ArrayList<ScoredVideo>(targetCount.coerceAtMost(remaining.size))
        val pickedFps = ArrayList<ContentSimilarity.ContentFingerprint>(targetCount.coerceAtMost(remaining.size))
        val authorCounts = HashMap<String, Int>()
        val topicCounts = HashMap<String, Int>()

        while (picked.size < targetCount && remaining.isNotEmpty()) {
            val scanLimit = remaining.size.coerceAtMost(32)
            var bestIdx = -1
            var bestMmr = Double.NEGATIVE_INFINITY

            for (i in 0 until scanLimit) {
                val cand = remaining[i]
                val authorKey = ContentIdentity.canonicalAuthorId(cand.video)
                val topicKey = cand.classification.primaryCategory

                // Check consecutive author cap
                val consecAuthor = countTrailing(picked) { ContentIdentity.canonicalAuthorId(it.video) == authorKey }
                if (consecAuthor >= maxConsecAuthor) continue

                val authorIn10 = picked.takeLast(9).count { ContentIdentity.canonicalAuthorId(it.video) == authorKey }
                if (authorIn10 >= 2) continue

                // Compute max similarity against already selected items
                val fp = fps[ContentIdentity.canonicalVideoId(cand.video)]!!
                val maxSim = ContentSimilarity.softSimilarityPenalty(fp, pickedFps)

                var mmr = lambda * cand.relevanceScore - (1.0 - lambda) * maxSim

                // Topic consecutive & fatigue penalty
                val consecTopic = countTrailing(picked) { it.classification.primaryCategory == topicKey }
                if (consecTopic >= maxConsecTopic) {
                    mmr -= 0.35
                } else if (consecTopic >= 1) {
                    mmr -= 0.08
                }
                val authorFreq = authorCounts[authorKey] ?: 0
                if (authorFreq >= 1) mmr -= 0.06 * authorFreq

                val topicFreq = topicCounts[topicKey] ?: 0
                if (topicFreq >= 3) mmr -= 0.03 * (topicFreq - 2)

                if (mmr > bestMmr) {
                    bestMmr = mmr
                    bestIdx = i
                }
            }

            // If all top-32 hit consecutive author cap, scan further down before relaxing
            if (bestIdx < 0) {
                for (i in scanLimit until remaining.size) {
                    val cand = remaining[i]
                    val authorKey = ContentIdentity.canonicalAuthorId(cand.video)
                    val consecAuthor = countTrailing(picked) { ContentIdentity.canonicalAuthorId(it.video) == authorKey }
                    if (consecAuthor < maxConsecAuthor) {
                        bestIdx = i
                        break
                    }
                }
            }
            if (bestIdx < 0) break // Respect author cap rather than spamming same creator

            val chosen = remaining.removeAt(bestIdx)
            picked.add(chosen)
            fps[ContentIdentity.canonicalVideoId(chosen.video)]?.let { pickedFps.add(it) }
            val aKey = ContentIdentity.canonicalAuthorId(chosen.video)
            authorCounts[aKey] = (authorCounts[aKey] ?: 0) + 1
            topicCounts[chosen.classification.primaryCategory] =
                (topicCounts[chosen.classification.primaryCategory] ?: 0) + 1
        }
        return picked
    }

    /**
     * Deficit Round Robin (DRR) platform-weighted mixing of videos and live rooms.
     * - Allocates slots across enabled video platforms proportional to their configured weights.
     * - Allocates live slots proportional to [liveRatioPercent] and live platform weights.
     * - Never recycles exhausted live rooms; skips live slot gracefully if live stock runs out.
     */
    fun scheduleMixedBatch(
        videosByPlatform: Map<String, List<ScoredVideo>>,
        livesByPlatform: Map<LivePlatform, List<ScoredLive>>,
        profile: RecommendationProfile,
        liveRatioPercent: Int,
        targetTotalCount: Int,
    ): List<MixedFeedItem> {
        if (targetTotalCount <= 0) return emptyList()

        // Filter queues strictly to enabled platforms only
        val videoQueues = LinkedHashMap<String, ArrayDeque<ScoredVideo>>()
        val videoWeights = LinkedHashMap<String, Double>()
        for ((plat, list) in videosByPlatform) {
            if (!profile.isVideoPlatformEnabled(plat) || list.isEmpty()) continue
            val w = profile.videoPlatformWeight(plat).coerceAtLeast(1).toDouble()
            videoQueues[plat] = ArrayDeque(list)
            videoWeights[plat] = w
        }

        val liveQueues = LinkedHashMap<LivePlatform, ArrayDeque<ScoredLive>>()
        val liveWeights = LinkedHashMap<LivePlatform, Double>()
        for ((plat, list) in livesByPlatform) {
            if (!profile.isLivePlatformEnabled(plat) || list.isEmpty()) continue
            val w = profile.livePlatformWeight(plat).coerceAtLeast(1).toDouble()
            liveQueues[plat] = ArrayDeque(list)
            liveWeights[plat] = w
        }

        val clampedLivePct = liveRatioPercent.coerceIn(0, 100)
        val hasVideos = videoQueues.values.any { it.isNotEmpty() }
        val hasLives = liveQueues.values.any { it.isNotEmpty() }
        if (!hasVideos && !hasLives) return emptyList()

        val targetLiveFrac = when {
            clampedLivePct >= 100 || !hasVideos -> if (hasLives) 1.0 else 0.0
            clampedLivePct <= 0 || !hasLives -> 0.0
            else -> clampedLivePct / 100.0
        }

        // Compute initial deficits from the 100-item sliding window
        val videoDeficits = HashMap<String, Double>()
        val liveDeficits = HashMap<LivePlatform, Double>()
        videoQueues.keys.forEach { videoDeficits[it] = 0.0 }
        liveQueues.keys.forEach { liveDeficits[it] = 0.0 }

        var liveDeficit = 0.0
        val totalVideosAvailable = videoQueues.values.sumOf { it.size }
        val maxLiveAllowed = when {
            targetLiveFrac >= 1.0 -> targetTotalCount
            targetLiveFrac <= 0.0 -> 0
            totalVideosAvailable == 0 -> 0
            else -> {
                val proportionalCap = kotlin.math.floor(totalVideosAvailable * (targetLiveFrac / (1.0 - targetLiveFrac))).toInt()
                val batchCap = kotlin.math.ceil(targetTotalCount * targetLiveFrac).toInt()
                minOf(proportionalCap, batchCap).coerceAtLeast(if (totalVideosAvailable >= 4) 1 else 0)
            }
        }
        var emittedLiveCount = 0
        var lastWasLive = false
        val result = ArrayList<MixedFeedItem>(targetTotalCount)

        while (result.size < targetTotalCount) {
            val anyVideoLeft = videoQueues.values.any { it.isNotEmpty() }
            val anyLiveLeft = emittedLiveCount < maxLiveAllowed && liveQueues.values.any { it.isNotEmpty() }
            if (!anyVideoLeft && !anyLiveLeft) break
            // In mixed video+live mode, never dump trailing live rooms once videos run out!
            if (!anyVideoLeft && targetLiveFrac < 1.0) break

            val pickLive = when {
                !anyLiveLeft -> false
                targetLiveFrac >= 1.0 -> true
                targetLiveFrac <= 0.0 -> false
                lastWasLive && targetLiveFrac < 0.5 -> false
                else -> {
                    liveDeficit += targetLiveFrac
                    if (liveDeficit >= 1.0) {
                        liveDeficit -= 1.0
                        true
                    } else {
                        false
                    }
                }
            }

            if (pickLive) {
                val chosenPlat = pickNextPlatformByDeficit(liveQueues, liveWeights, liveDeficits)
                val nextLive = chosenPlat?.let { liveQueues[it]?.removeFirstOrNull() }
                if (nextLive != null) {
                    result.add(
                        MixedFeedItem.LiveEntry(
                            room = nextLive.room,
                            primaryCategory = nextLive.classification.primaryCategory,
                            score = nextLive.relevanceScore,
                            reasonText = nextLive.reasonText,
                        ),
                    )
                    emittedLiveCount++
                    lastWasLive = true
                    recordWindow("live", nextLive.room.platform.name.lowercase(Locale.ROOT), isLive = true)
                    continue
                }
            }

            // Pick next video via DRR across enabled video platforms
            val chosenVideoPlat = pickNextPlatformByDeficit(videoQueues, videoWeights, videoDeficits)
            val nextVideo = chosenVideoPlat?.let { videoQueues[it]?.removeFirstOrNull() }
            if (nextVideo != null) {
                result.add(
                    MixedFeedItem.VideoEntry(
                        video = nextVideo.video,
                        primaryCategory = nextVideo.classification.primaryCategory,
                        score = nextVideo.relevanceScore,
                        reasonText = nextVideo.reasonText,
                        isExploration = nextVideo.isExploration,
                        aiCalibrated = nextVideo.aiCalibrated,
                    ),
                )
                lastWasLive = false
                recordWindow("video", ContentIdentity.videoPlatformOf(nextVideo.video), isLive = false)
            } else if (anyLiveLeft && targetLiveFrac >= 1.0) {
                val fallbackPlat = pickNextPlatformByDeficit(liveQueues, liveWeights, liveDeficits)
                val fallbackLive = fallbackPlat?.let { liveQueues[it]?.removeFirstOrNull() } ?: break
                result.add(
                    MixedFeedItem.LiveEntry(
                        room = fallbackLive.room,
                        primaryCategory = fallbackLive.classification.primaryCategory,
                        score = fallbackLive.relevanceScore,
                        reasonText = fallbackLive.reasonText,
                    ),
                )
                emittedLiveCount++
                lastWasLive = true
                recordWindow("live", fallbackLive.room.platform.name.lowercase(Locale.ROOT), isLive = true)
            } else {
                break
            }
        }
        return result
    }

    private fun <K, V> pickNextPlatformByDeficit(
        queues: Map<K, ArrayDeque<V>>,
        weights: Map<K, Double>,
        deficits: MutableMap<K, Double>,
    ): K? {
        val activeKeys = queues.entries.filter { it.value.isNotEmpty() }.map { it.key }
        if (activeKeys.isEmpty()) return null
        if (activeKeys.size == 1) return activeKeys.first()

        val totalWeight = activeKeys.sumOf { weights[it] ?: 1.0 }.coerceAtLeast(1.0)
        var bestKey: K? = null
        var bestDeficit = Double.NEGATIVE_INFINITY
        for (k in activeKeys) {
            val share = (weights[k] ?: 1.0) / totalWeight
            val updated = (deficits[k] ?: 0.0) + share
            deficits[k] = updated
            if (updated > bestDeficit) {
                bestDeficit = updated
                bestKey = k
            }
        }
        if (bestKey != null) {
            deficits[bestKey] = (deficits[bestKey] ?: 0.0) - 1.0
        }
        return bestKey
    }

    private fun recordWindow(type: String, platform: String, isLive: Boolean) {
        synchronized(windowLock) {
            recentTypesWindow.addLast(type)
            while (recentTypesWindow.size > WINDOW_SIZE) recentTypesWindow.removeFirst()
            if (isLive) {
                recentLivePlatformWindow.addLast(platform)
                while (recentLivePlatformWindow.size > WINDOW_SIZE) recentLivePlatformWindow.removeFirst()
            } else {
                recentVideoPlatformWindow.addLast(platform)
                while (recentVideoPlatformWindow.size > WINDOW_SIZE) recentVideoPlatformWindow.removeFirst()
            }
        }
    }

    private inline fun <T> countTrailing(list: List<T>, predicate: (T) -> Boolean): Int {
        var count = 0
        for (i in list.lastIndex downTo 0) {
            if (predicate(list[i])) count++ else break
        }
        return count
    }
}
