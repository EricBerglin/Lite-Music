package com.bilipure.music.core.ai

import com.bilipure.music.core.music.HeartbeatRecommendationEngine
import com.bilipure.music.core.music.MusicCandidate
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.network.asArr
import com.bilipure.music.core.network.asObj
import com.bilipure.music.core.network.asPrim
import com.bilipure.music.core.network.int
import com.bilipure.music.core.network.long
import com.bilipure.music.core.network.str
import com.bilipure.music.core.recommend.ContentSimilarity
import com.bilipure.music.core.recommend.InMemoryRecommendationStore
import com.bilipure.music.core.recommend.RecContentType
import com.bilipure.music.core.recommend.RecommendationConfig
import com.bilipure.music.core.recommend.RecommendationEngine
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import java.util.concurrent.ConcurrentHashMap
import com.bilipure.music.domain.model.AiMatchedSongItem
import com.bilipure.music.domain.model.AiRecognizedSong
import com.bilipure.music.domain.model.AiRecommendedItem
import com.bilipure.music.domain.model.ArticleCurationResult
import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.BiliArticleItem
import com.bilipure.music.domain.model.BiliVideoAiContext
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.ExactMatchResult
import com.bilipure.music.domain.model.ExactVersionPref
import com.bilipure.music.domain.model.HomeAiCurationResult
import com.bilipure.music.domain.model.HomeCuratedPlaylist
import com.bilipure.music.domain.model.HomeMoodTab
import com.bilipure.music.domain.model.ImportedPlaylist
import com.bilipure.music.domain.model.ImportedSong
import com.bilipure.music.domain.model.LittleTvTab
import com.bilipure.music.domain.model.Track
import com.bilipure.music.domain.model.DeepSeekModel
import com.bilipure.music.domain.model.VideoAiChatMessage
import com.bilipure.music.domain.model.VideoAiThinkingDepth
import com.bilipure.music.domain.model.VideoCurationResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

data class AiSimilarDiscoveryResult(
    val tasteProfile: String,
    val recommendations: List<AiRecommendedItem>,
)

/**
 * Core DeepSeek AI music engine for BiliPure:
 * 1. 1:1 Playlist Migration (NetEase/QQ -> Bilibili with AI candidate curation)
 * 2. AI Similar Song Expansion (analyzes imported playlist DNA -> recommends & finds on Bilibili)
 * 3. AI Music Recommendation (by mood/scene prompt or listening history)
 * 4. AI Lyric Song Recognition (extracts true song/artist from noisy Bilibili video titles/descriptions)
 */
class BiliAiMusicService(
    private val deepSeek: DeepSeekClient,
    private val biliApi: BiliApiService,
    val recommendationEngine: RecommendationEngine = RecommendationEngine(InMemoryRecommendationStore()),
) {
    val aiRecommendationCalibrator: com.bilipure.music.core.recommendation.AiRecommendationCalibrator =
        com.bilipure.music.core.recommendation.AiRecommendationCalibrator(deepSeek = deepSeek)

    val unifiedRecommendationEngine: com.bilipure.music.core.recommendation.UnifiedRecommendationEngine =
        com.bilipure.music.core.recommendation.UnifiedRecommendationEngine(
            legacyEngine = recommendationEngine,
            aiCalibrator = aiRecommendationCalibrator,
        )

    fun isAiConfigured(): Boolean = deepSeek.isConfigured()

    val videoAdDetector: VideoAdDetector = VideoAdDetector(deepSeek)
    @Volatile private var lastVideoAiEnhanceMs: Long = 0L
    @Volatile private var lastArticleAiEnhanceMs: Long = 0L

    private class TopicReservoir(
        var feedbackHash: Int,
        var nextRecallPage: Int,
        var nextDynamicOffset: String = "",
        var summaryHint: String = "",
        var usedAi: Boolean = false,
        var updatedAtMs: Long = System.currentTimeMillis(),
        val queue: ArrayDeque<BiliArticleItem> = ArrayDeque(),
    )

    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val topicReservoirs = ConcurrentHashMap<ArticleTopicTab, TopicReservoir>()
    private val activePrefetchJobs = ConcurrentHashMap<ArticleTopicTab, Job>()
    private val backgroundRefillMutex = Mutex()
    private var primaryPrewarmJob: Job? = null

    /**
     * Synchronously pops up to [count] ready posts from the rolling background reservoir (up to 150 posts).
     * Always re-verifies every queued item against the latest SQLite persistent exposure store & session
     * dispatched set right before delivery so stale cached entries NEVER reappear!
     */
    fun popReservoirBatch(
        topic: ArticleTopicTab,
        count: Int = COLUMN_PAGE_SIZE,
        feedbackProfile: ArticleFeedbackProfile,
        activeFeedIds: Set<Long>,
    ): Pair<Int, ArticleCurationResult>? {
        val reservoir = topicReservoirs[topic] ?: return null
        val fbHash = feedbackProfile.hashCode()
        val hiddenIds = feedbackProfile.hiddenArticleIds.toSet()
        val activeIdStrings = activeFeedIds.map { it.toString() }.toHashSet()
        synchronized(reservoir) {
            if (reservoir.feedbackHash != fbHash) {
                reservoir.queue.clear()
                return null
            }
            if (System.currentTimeMillis() - reservoir.updatedAtMs > RecommendationConfig.COLUMN_RESERVOIR_TTL_MS) {
                reservoir.queue.clear()
                return null
            }
            // Re-validate every cached item against latest persistent exposures + session dispatched IDs + similarity!
            val picked = ArrayList<BiliArticleItem>(count)
            val batchFps = ArrayList<ContentSimilarity.ContentFingerprint>(count)
            val authorCounts = HashMap<String, Int>()
            while (picked.size < count && reservoir.queue.isNotEmpty()) {
                val candidate = reservoir.queue.removeFirst()
                val cid = candidate.canonicalRecId
                val sid = candidate.secondaryRecId
                if (candidate.id in activeFeedIds || candidate.id in hiddenIds) continue
                if (cid in activeIdStrings || (sid.isNotBlank() && sid in activeIdStrings)) continue
                if (recommendationEngine.shouldBlockCandidate(
                        type = RecContentType.ARTICLE,
                        contentId = cid,
                        secondaryId = sid,
                        title = candidate.title,
                        authorMid = candidate.authorMid,
                        coverUrl = candidate.coverUrl,
                    )
                ) {
                    continue
                }
                val fp = ContentSimilarity.fingerprintOf(
                    contentId = cid,
                    title = candidate.title,
                    secondaryId = sid,
                    authorMid = candidate.authorMid,
                    coverUrl = candidate.coverUrl,
                )
                if (batchFps.any { ContentSimilarity.isNearDuplicate(fp, it) }) continue
                val aKey = if (candidate.authorMid > 0L) "mid:${candidate.authorMid}" else candidate.authorName.lowercase()
                if ((authorCounts[aKey] ?: 0) >= RecommendationConfig.MAX_SAME_AUTHOR_IN_10) continue
                // Avoid adjacent same-author cards
                if (picked.lastOrNull()?.let {
                        (if (it.authorMid > 0L) "mid:${it.authorMid}" else it.authorName.lowercase()) == aKey
                    } == true && reservoir.queue.size >= 4
                ) {
                    reservoir.queue.addLast(candidate)
                    continue
                }
                authorCounts[aKey] = (authorCounts[aKey] ?: 0) + 1
                batchFps += fp
                picked += candidate
            }
            if (picked.size < (count / 2).coerceAtLeast(6)) {
                // Too few left to deliver a full batch; put back and let live multi-wave fetch + refill handle it
                for (i in picked.lastIndex downTo 0) {
                    reservoir.queue.addFirst(picked[i])
                }
                return null
            }
            // Mark ONLY as dispatched in this session (State 2) — NOT persisted as exposed until visible >= 1s!
            recommendationEngine.markDispatchedBatch(
                RecContentType.ARTICLE,
                picked.map { it.canonicalRecId to it.secondaryRecId },
            )
            val deliveredPage = (reservoir.nextRecallPage - 1).coerceAtLeast(1)
            return deliveredPage to ArticleCurationResult(
                articles = picked,
                summaryHint = reservoir.summaryHint.ifBlank {
                    "已为你精选 ${picked.size} 篇全新高质图文"
                },
                usedAi = reservoir.usedAi,
                nextDynamicOffset = reservoir.nextDynamicOffset,
                hasMore = true,
            )
        }
    }

    fun getReservoirSize(topic: ArticleTopicTab): Int {
        val r = topicReservoirs[topic] ?: return 0
        return synchronized(r) { r.queue.size }
    }

    /**
     * Pops a ready batch immediately; if the splash/background refiller is currently mid-flight
     * on its first batch for [topic], waits briefly for it to land instead of firing duplicate API calls.
     */
    suspend fun popOrAwaitReservoirBatch(
        topic: ArticleTopicTab,
        count: Int = COLUMN_PAGE_SIZE,
        feedbackProfile: ArticleFeedbackProfile,
        activeFeedIds: Set<Long>,
        maxWaitMs: Long = 3_200L,
    ): Pair<Int, ArticleCurationResult>? {
        popReservoirBatch(topic, count, feedbackProfile, activeFeedIds)?.let { return it }
        if (activePrefetchJobs[topic]?.isActive != true) return null
        val deadline = System.currentTimeMillis() + maxWaitMs
        while (System.currentTimeMillis() < deadline && activePrefetchJobs[topic]?.isActive == true) {
            delay(80L)
            popReservoirBatch(topic, count, feedbackProfile, activeFeedIds)?.let { return it }
        }
        return popReservoirBatch(topic, count, feedbackProfile, activeFeedIds)
    }

    fun invalidateColumnPrefetch(topic: ArticleTopicTab? = null) {
        if (topic == null) {
            primaryPrewarmJob?.cancel()
            primaryPrewarmJob = null
            topicReservoirs.clear()
            activePrefetchJobs.values.forEach { it.cancel() }
            activePrefetchJobs.clear()
        } else {
            topicReservoirs.remove(topic)
            activePrefetchJobs.remove(topic)?.cancel()
        }
    }

    // =========================================================================
    // Little TV (小电视) — 80-Video Rolling Reservoir & Multi-Channel Engine
    // =========================================================================

    private class VideoTabReservoir(
        var nextRecallPage: Int = 1,
        var summaryHint: String = "",
        var usedAi: Boolean = false,
        var updatedAtMs: Long = System.currentTimeMillis(),
        val queue: ArrayDeque<BiliVideoItem> = ArrayDeque(),
    )

    private val videoReservoirs = ConcurrentHashMap<LittleTvTab, VideoTabReservoir>()
    private val activeVideoPrefetchJobs = ConcurrentHashMap<LittleTvTab, Job>()
    private val videoRefillMutex = Mutex()

    fun invalidateVideoPrefetch(tab: LittleTvTab? = null) {
        if (tab == null) {
            videoReservoirs.clear()
            activeVideoPrefetchJobs.values.forEach { it.cancel() }
            activeVideoPrefetchJobs.clear()
        } else {
            videoReservoirs.remove(tab)
            activeVideoPrefetchJobs.remove(tab)?.cancel()
        }
    }

    fun popVideoReservoirBatch(
        tab: LittleTvTab,
        count: Int = VIDEO_PAGE_SIZE,
        activeBvids: Set<String> = emptySet(),
    ): Pair<Int, VideoCurationResult>? {
        val reservoir = videoReservoirs[tab] ?: return null
        synchronized(reservoir) {
            if (System.currentTimeMillis() - reservoir.updatedAtMs > RecommendationConfig.VIDEO_RESERVOIR_TTL_MS) {
                reservoir.queue.clear()
                return null
            }
            val picked = ArrayList<BiliVideoItem>(count)
            val batchFps = ArrayList<ContentSimilarity.ContentFingerprint>(count)
            val authorCounts = HashMap<String, Int>()
            while (picked.size < count && reservoir.queue.isNotEmpty()) {
                val item = reservoir.queue.removeFirst()
                if (item.bvid in activeBvids) continue
                if (recommendationEngine.shouldBlockCandidate(
                        type = RecContentType.VIDEO,
                        contentId = item.bvid,
                        secondaryId = if (item.aid > 0L) "aid:${item.aid}" else "",
                        title = item.title,
                        authorMid = item.authorMid,
                        durationSec = item.durationSec,
                        coverUrl = item.coverUrl,
                    )
                ) {
                    continue
                }
                val fp = ContentSimilarity.fingerprintOf(
                    contentId = item.bvid,
                    title = item.title,
                    secondaryId = if (item.aid > 0L) "aid:${item.aid}" else "",
                    authorMid = item.authorMid,
                    durationSec = item.durationSec,
                    coverUrl = item.coverUrl,
                )
                if (batchFps.any { ContentSimilarity.isNearDuplicate(fp, it) }) continue
                val aKey = if (item.authorMid > 0L) "mid:${item.authorMid}" else item.authorName.lowercase()
                if ((authorCounts[aKey] ?: 0) >= RecommendationConfig.MAX_SAME_AUTHOR_IN_10) continue
                if (picked.lastOrNull()?.let {
                        (if (it.authorMid > 0L) "mid:${it.authorMid}" else it.authorName.lowercase()) == aKey
                    } == true && reservoir.queue.size >= 4
                ) {
                    reservoir.queue.addLast(item)
                    continue
                }
                authorCounts[aKey] = (authorCounts[aKey] ?: 0) + 1
                batchFps += fp
                picked += item
            }
            if (picked.size < (count / 2).coerceAtLeast(5)) {
                for (i in picked.lastIndex downTo 0) {
                    reservoir.queue.addFirst(picked[i])
                }
                return null
            }
            // Mark ONLY as dispatched in this session (State 2) — NOT persisted as exposed until visible >= 1s!
            recommendationEngine.markDispatchedBatch(
                RecContentType.VIDEO,
                picked.map { it.bvid to (if (it.aid > 0L) "aid:${it.aid}" else "") },
            )
            val pageMark = reservoir.nextRecallPage
            return pageMark to VideoCurationResult(
                videos = picked,
                summaryHint = reservoir.summaryHint,
                usedAi = reservoir.usedAi,
                hasMore = true,
            )
        }
    }

    fun ensureVideoReservoirFilled(
        tab: LittleTvTab,
        startPage: Int = 1,
        seenBvids: Set<String> = emptySet(),
        targetPoolSize: Int = VIDEO_RESERVOIR_TARGET,
    ) {
        if (tab == LittleTvTab.FOLLOWING || tab == LittleTvTab.RANKING) return
        val reservoir = videoReservoirs.computeIfAbsent(tab) {
            VideoTabReservoir(nextRecallPage = startPage.coerceAtLeast(1))
        }
        val currentSize = synchronized(reservoir) {
            if (reservoir.nextRecallPage < startPage) reservoir.nextRecallPage = startPage
            reservoir.queue.size
        }
        if (currentSize >= targetPoolSize) return
        if (activeVideoPrefetchJobs[tab]?.isActive == true) return

        val job = prefetchScope.launch {
            try {
                recommendationEngine.ensureInitialized()
                var rounds = 0
                val maxRounds = 4 // Progressive background replenishment (up to 80 videos) without burst load
                while (rounds < maxRounds) {
                    if (biliApi.isRiskControlActive()) break
                    val (sizeNow, pageToFetch, queuedBvids, queuedTitles) = synchronized(reservoir) {
                        val bvids = reservoir.queue.map { it.bvid }.toSet()
                        val titles = reservoir.queue.map { ContentSimilarity.normalizeTitle(it.title) }
                            .filter { it.length >= 6 }.toSet()
                        Quad4(reservoir.queue.size, reservoir.nextRecallPage, bvids, titles)
                    }
                    if (sizeNow >= targetPoolSize) break
                    if (rounds > 0) {
                        val pauseMs = if (sizeNow >= VIDEO_PAGE_SIZE * 2) RecommendationConfig.BACKGROUND_REFILL_BATCH_DELAY_MS else 900L
                        delay(pauseMs)
                        if (biliApi.isRiskControlActive()) break
                    }
                    rounds++

                    val batch = videoRefillMutex.withLock {
                        if (biliApi.isRiskControlActive()) null
                        else runCatching {
                            curateLittleTvVideos(
                                tab = tab,
                                page = pageToFetch,
                                excludeBvids = seenBvids + queuedBvids,
                                activeBvids = queuedBvids,
                                targetCount = (targetPoolSize - sizeNow).coerceAtMost(24),
                                isBackgroundPrefetch = true,
                            )
                        }.getOrNull()
                    } ?: break

                    if (batch.videos.isEmpty()) break
                    val addedCount = synchronized(reservoir) {
                        val existingBvids = reservoir.queue.map { it.bvid }.toHashSet()
                        val existingTitles = queuedTitles.toHashSet()
                        var added = 0
                        for (v in batch.videos) {
                            if (reservoir.queue.size >= targetPoolSize) break
                            if (!existingBvids.add(v.bvid)) continue
                            val tKey = ContentSimilarity.normalizeTitle(v.title)
                            if (tKey.length >= 6 && !existingTitles.add(tKey)) continue
                            reservoir.queue.addLast(v)
                            added++
                        }
                        reservoir.nextRecallPage =
                            if (pageToFetch >= RecommendationConfig.MAX_VIDEO_RECALL_PAGE) 1 else pageToFetch + 1
                        if (batch.summaryHint.isNotBlank()) reservoir.summaryHint = batch.summaryHint
                        reservoir.usedAi = batch.usedAi
                        reservoir.updatedAtMs = System.currentTimeMillis()
                        added
                    }
                    if (addedCount == 0) break
                }
            } finally {
                activeVideoPrefetchJobs.remove(tab)
            }
        }
        activeVideoPrefetchJobs[tab] = job
    }

    private data class Quad4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    /**
     * Multi-channel video recommendation & strict anti-duplicate engine for Little TV:
     * - Persistent SQLite dedup (20,000 videos) + 0% same-session duplicate guarantee
     * - NEVER backfills seen/blocked videos to pad counts; uses bounded multi-wave fallback instead
     * - 6-channel weighted recall on HOME; topic-faithful deep-paginated recall on dedicated partitions
     * - 100% local multi-factor ranking (Interest 35% + Freshness 20% + Log-Quality 15% + Author 10% +
     *   Diversity 10% + Exploration 10%) + SimHash/Jaccard dedup + author/category diversity caps
     */
    suspend fun curateLittleTvVideos(
        tab: LittleTvTab,
        page: Int = 1,
        excludeBvids: Set<String> = emptySet(),
        activeBvids: Set<String> = emptySet(),
        targetCount: Int = VIDEO_PAGE_SIZE,
        isBackgroundPrefetch: Boolean = false,
    ): VideoCurationResult = coroutineScope {
        recommendationEngine.ensureInitialized()

        // Dedicated chronological Following-UP feed (never applies recommendation history shielding!)
        if (tab == LittleTvTab.FOLLOWING) {
            val followingPage = runCatching {
                biliApi.getFollowingVideoUpdates(page = page.coerceAtLeast(1)).getOrNull()
            }.getOrNull()
            val list = followingPage?.videos.orEmpty()
            return@coroutineScope VideoCurationResult(
                videos = list,
                summaryHint = if (list.isNotEmpty()) "关注 UP 主最新投稿" else "暂无关注 UP 主更新",
                usedAi = false,
                hasMore = followingPage?.hasMore ?: false,
            )
        }

        // Dedicated ordered Bilibili All-Category Ranking (全区排行榜 TOP 100)
        if (tab == LittleTvTab.RANKING) {
            val ranked = runCatching { biliApi.getVideoAllRanking() }.getOrDefault(emptyList())
            return@coroutineScope VideoCurationResult(
                videos = ranked,
                summaryHint = if (ranked.isNotEmpty()) "B 站全区排行榜" else "暂未获取到全区排行榜",
                usedAi = false,
                hasMore = false,
            )
        }

        val isGuestMode = !biliApi.isBiliLoggedIn()
        val extraBlocked = excludeBvids + activeBvids
        val recallTimeoutMs = if (isBackgroundPrefetch) 9_000L else 12_000L
        val interestKeywords = recommendationEngine.getTopInterestKeywords(limit = 8)
        val interestAuthorMids = recommendationEngine.getTopInterestAuthorMids(limit = 6)

        val explorationKeywords = listOf(
            "纪录片 高分 人文",
            "冷知识 科普 涨知识",
            "独立游戏 评测 宝藏",
            "摄影 航拍 4K 风景",
            "美食 探店 深夜食堂",
            "音乐 现场 Live 治愈",
            "历史 深度 解析 长视频",
            "手工 制作 创意 DIY",
        )
        val explorationRids = listOf(1, 36, 129, 119, 188, 160, 181, 4, 211, 217)

        fun toRankable(v: BiliVideoItem, channelBoost: Double): RecommendationEngine.RankableCandidate<BiliVideoItem> =
            RecommendationEngine.RankableCandidate(
                item = v,
                contentType = RecContentType.VIDEO,
                contentId = v.bvid,
                secondaryId = if (v.aid > 0L) "aid:${v.aid}" else "",
                title = v.title,
                authorMid = v.authorMid,
                authorName = v.authorName,
                category = v.tname.ifBlank { tab.label },
                coverUrl = v.coverUrl,
                durationSec = v.durationSec,
                publishTimeSec = v.publishTimeSec,
                viewCount = v.viewCount,
                likeCount = v.likeCount,
                replyCount = v.replyCount,
                channelBoost = channelBoost,
            )

        suspend fun recallVideoWave(waveIdx: Int): List<RecommendationEngine.RankableCandidate<BiliVideoItem>> =
            coroutineScope {
                val wavePage = ((page + waveIdx * 2 - 1) % RecommendationConfig.MAX_VIDEO_RECALL_PAGE) + 1
                val orders = listOf("pubdate", "totalrank", "click", "stow")
                val out = ArrayList<RecommendationEngine.RankableCandidate<BiliVideoItem>>()

                if (tab == LittleTvTab.HOME) {
                    // Multi-channel Home recall matching 35% Personalized / 25% Local Interest /
                    // 15% Recent Fresh / 10% Popular Quality / 10% Similar Creator / 5% Exploration
                    val chPersonalized = async {
                        withTimeoutOrNull(recallTimeoutMs) {
                            runCatching { biliApi.getVideoHomeFeed(page = wavePage) }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    val chLocalInterest = async {
                        withTimeoutOrNull(recallTimeoutMs) {
                            val kwPool = if (interestKeywords.isNotEmpty()) interestKeywords else tab.seedQueries
                            val q = kwPool[(wavePage + waveIdx) % kwPool.size]
                            val searchPage = ((wavePage - 1) % 30) + 1
                            runCatching {
                                biliApi.searchVideos(
                                    keyword = q,
                                    page = searchPage,
                                    order = orders[(wavePage + waveIdx) % orders.size],
                                )
                            }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    val chRecentFresh = async {
                        if (isBackgroundPrefetch && waveIdx == 0) emptyList()
                        else withTimeoutOrNull(recallTimeoutMs) {
                            val qPool = (interestKeywords + tab.seedQueries).distinct()
                            val q = qPool[(wavePage + waveIdx + 1) % qPool.size]
                            runCatching {
                                biliApi.searchVideos(
                                    keyword = q,
                                    page = ((wavePage - 1) % 25) + 1,
                                    order = "pubdate",
                                )
                            }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    val chPopular = async {
                        if (waveIdx > 0 || isBackgroundPrefetch) emptyList()
                        else withTimeoutOrNull(recallTimeoutMs) {
                            runCatching { biliApi.getVideoPopularFeed(page = ((wavePage - 1) % 15) + 1) }
                                .getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    val chSimilarOrExplore = async {
                        withTimeoutOrNull(recallTimeoutMs) {
                            if (interestAuthorMids.isNotEmpty() && (wavePage + waveIdx) % 2 == 0) {
                                val mid = interestAuthorMids[(wavePage + waveIdx) % interestAuthorMids.size]
                                val profile = runCatching { biliApi.getArtistProfile(mid) }.getOrNull()
                                profile?.tracks.orEmpty().take(8).map { t ->
                                    BiliVideoItem(
                                        bvid = t.bvid,
                                        aid = t.aid,
                                        cid = t.cid,
                                        title = t.title,
                                        coverUrl = t.coverUrl,
                                        authorName = t.artist,
                                        authorMid = t.artistMid,
                                        durationSec = t.durationSec,
                                        viewCount = t.playCount,
                                        tname = "推荐UP",
                                    )
                                }
                            } else if (waveIdx >= 1 || isGuestMode) {
                                val rid = explorationRids[(wavePage + waveIdx + (0..3).random()) % explorationRids.size]
                                runCatching { biliApi.getVideoRegionFeed(regionRid = rid, page = ((wavePage - 1) % 25) + 1) }
                                    .getOrDefault(emptyList())
                                    .ifEmpty {
                                        val eq = explorationKeywords[(wavePage + waveIdx) % explorationKeywords.size]
                                        runCatching { biliApi.searchVideos(eq, page = ((wavePage - 1) % 20) + 1, order = "pubdate") }
                                            .getOrDefault(emptyList())
                                    }
                            } else {
                                val eq = explorationKeywords[(wavePage + waveIdx) % explorationKeywords.size]
                                runCatching { biliApi.searchVideos(eq, page = ((wavePage - 1) % 20) + 1, order = "totalrank") }
                                    .getOrDefault(emptyList())
                            }
                        }.orEmpty()
                    }

                    // Channel boosts gently reflect target mix weights while letting multi-factor ranker unify them
                    chPersonalized.await().forEach { out += toRankable(it, 0.06 * RecommendationConfig.CHANNEL_PERSONALIZED) }
                    chLocalInterest.await().forEach { out += toRankable(it, 0.08 * RecommendationConfig.CHANNEL_LOCAL_INTEREST) }
                    chRecentFresh.await().forEach { out += toRankable(it, 0.06 * RecommendationConfig.CHANNEL_RECENT_FRESH) }
                    chPopular.await().forEach { out += toRankable(it, 0.04 * RecommendationConfig.CHANNEL_POPULAR_QUALITY) }
                    chSimilarOrExplore.await().forEach { out += toRankable(it, 0.05 * (RecommendationConfig.CHANNEL_SIMILAR_CREATOR + RecommendationConfig.CHANNEL_EXPLORATION)) }
                } else {
                    // Topic-dedicated partitions: STRICT topic relevance (never pollute Dance/Miku/AI/ACG/Study/Kichiku!)
                    val primaryDef = async {
                        withTimeoutOrNull(recallTimeoutMs) {
                            runCatching {
                                when (tab) {
                                    LittleTvTab.STUDY -> biliApi.getVideoRegionFeed(regionRid = 36, page = wavePage)
                                    LittleTvTab.DANCE -> biliApi.getVideoRegionFeed(regionRid = 129, page = wavePage)
                                    LittleTvTab.KICHIKU -> biliApi.getVideoRegionFeed(regionRid = 119, page = wavePage)
                                    LittleTvTab.MIKU, LittleTvTab.AI_CONTENT -> {
                                        val q = tab.seedQueries[(wavePage + waveIdx - 1) % tab.seedQueries.size]
                                        biliApi.searchVideos(
                                            keyword = q,
                                            page = ((wavePage - 1) % 30) + 1,
                                            order = orders[(wavePage + waveIdx) % orders.size],
                                        )
                                    }
                                    LittleTvTab.HOME, LittleTvTab.FOLLOWING, LittleTvTab.RANKING -> emptyList()
                                }
                            }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    val secondaryDef = async {
                        withTimeoutOrNull(recallTimeoutMs) {
                            val pool = tab.seedQueries
                            if (pool.isEmpty()) emptyList()
                            else {
                                val q = pool[(wavePage + waveIdx + 1) % pool.size]
                                val ord = if (waveIdx >= 1) "pubdate" else orders[(wavePage + waveIdx + 2) % orders.size]
                                runCatching {
                                    biliApi.searchVideos(
                                        keyword = q,
                                        page = ((wavePage + waveIdx) % 30) + 1,
                                        order = ord,
                                    )
                                }.getOrDefault(emptyList())
                            }
                        }.orEmpty()
                    }

                    primaryDef.await().forEach { out += toRankable(it, 0.03) }
                    secondaryDef.await().forEach { out += toRankable(it, 0.02) }
                }

                // Filter unusable / ultra-short ad clips
                out.filter { c ->
                    c.contentId.isNotBlank() && c.coverUrl.isNotBlank() && c.durationSec !in 1..15
                }
            }

        // Bounded multi-wave recall (Steps 1~5 of exhaustion fallback — NEVER backfills seen/blocked items!)
        val accumulated = ArrayList<RecommendationEngine.RankableCandidate<BiliVideoItem>>()
        var rankedFresh = emptyList<BiliVideoItem>()
        val maxWaves = if (isBackgroundPrefetch) 2 else RecommendationConfig.MAX_FALLBACK_WAVES

        for (wave in 0 until maxWaves) {
            if (wave > 0 && biliApi.isRiskControlActive()) break
            accumulated += recallVideoWave(wave)
            rankedFresh = recommendationEngine.rankAndDiversify(
                candidates = accumulated,
                targetCount = targetCount,
                isComprehensiveHome = (tab == LittleTvTab.HOME),
                extraBlockedIds = extraBlocked,
            )
            if (rankedFresh.size >= targetCount) break
        }

        // Step 6 & 7: Allow returning fewer genuine fresh items; if truly 0, report cleanly instead of repeating!
        if (rankedFresh.isEmpty()) {
            return@coroutineScope VideoCurationResult(
                videos = emptyList(),
                summaryHint = "暂时没有更多全新视频，稍后再来看看",
                usedAi = false,
                hasMore = false,
            )
        }

        // Strictly non-blocking first screen: NEVER stall curateLittleTvVideos() waiting on LLM HTTP latency!
        // Optional AI semantic calibration runs asynchronously via `aiRecommendationCalibrator` on non-visible/upcoming batches.
        val finalVideos = rankedFresh
        val usedAi = false
        val summaryHint = if (isGuestMode) {
            "游客探索模式 · 已为你精选 ${rankedFresh.size} 个全新视频"
        } else {
            "已为你精选 ${rankedFresh.size} 个全新「${tab.label}」视频"
        }

        // Foreground delivery marks State 2 (dispatched in this session), NOT persistent exposure!
        if (!isBackgroundPrefetch) {
            recommendationEngine.markDispatchedBatch(
                RecContentType.VIDEO,
                finalVideos.map { it.bvid to (if (it.aid > 0L) "aid:${it.aid}" else "") },
            )
        }

        VideoCurationResult(
            videos = finalVideos,
            summaryHint = summaryHint,
            usedAi = usedAi,
            hasMore = finalVideos.size >= (targetCount / 3).coerceAtLeast(3),
        )
    }

    /**
     * Staggered background pre-warmer for all other primary capsule tabs (用户日常 / 空间动态 /
     * 游戏专区 / 二次元 / 游戏攻略 / 科技数码). Runs gently right after the 2.2s splash screen
     * so tapping ANY top tab for the very first time opens in 0ms, and then expands that active
     * tab's reservoir up to 90 posts!
     */
    fun prewarmSecondaryPrimaryTabs(
        excludeTopic: ArticleTopicTab,
        tasteHints: List<String>,
        feedbackProfile: ArticleFeedbackProfile,
        seedDynamicMids: List<Long>,
        seenIds: Set<Long>,
    ) {
        primaryPrewarmJob?.cancel()
        val tabsToWarm = listOf(
            ArticleTopicTab.DAILY,
            ArticleTopicTab.DYNAMICS,
            ArticleTopicTab.STUDY,
            ArticleTopicTab.ACG,
            ArticleTopicTab.GAME,
            ArticleTopicTab.TECH,
            ArticleTopicTab.ALL,
        ).filterNot { it == excludeTopic }

        primaryPrewarmJob = prefetchScope.launch {
            // Wait until splash + initial 30-post fast fill settle before politely warming secondary tabs
            delay(4_500L)
            for (tab in tabsToWarm) {
                if (biliApi.isRiskControlActive()) break
                if (getReservoirSize(tab) >= COLUMN_PAGE_SIZE) continue
                ensureColumnReservoirFilled(
                    topic = tab,
                    tasteHints = tasteHints,
                    startPage = 1,
                    feedbackProfile = feedbackProfile,
                    seedDynamicMids = seedDynamicMids,
                    seenIds = seenIds,
                    dynamicOffset = "",
                    targetPoolSize = COLUMN_PAGE_SIZE,
                )
                activePrefetchJobs[tab]?.join()
                if (biliApi.isRiskControlActive()) break
                // Polite 1.5s spacing between secondary tabs so request cadence stays human-like
                delay(1_500L)
            }
        }
    }

    /**
     * Silently fills and maintains a rolling reservoir of [targetPoolSize] (45) curated posts per topic
     * in the background. Runs during splash screen startup and immediately after every 15-post delivery
     * so both pull-to-refresh and scroll-down infinite browsing draw from the exact same algorithm at 0ms!
     */
    fun ensureColumnReservoirFilled(
        topic: ArticleTopicTab,
        tasteHints: List<String>,
        startPage: Int,
        feedbackProfile: ArticleFeedbackProfile,
        seedDynamicMids: List<Long>,
        seenIds: Set<Long>,
        dynamicOffset: String = "",
        targetPoolSize: Int = COLUMN_RESERVOIR_TARGET,
    ) {
        val fbHash = feedbackProfile.hashCode()
        val reservoir = topicReservoirs.computeIfAbsent(topic) {
            TopicReservoir(
                feedbackHash = fbHash,
                nextRecallPage = startPage.coerceAtLeast(1),
                nextDynamicOffset = dynamicOffset,
            )
        }
        val currentSize = synchronized(reservoir) {
            if (reservoir.feedbackHash != fbHash) {
                reservoir.queue.clear()
                reservoir.feedbackHash = fbHash
                reservoir.nextRecallPage = startPage.coerceAtLeast(1)
                reservoir.nextDynamicOffset = dynamicOffset
            } else {
                if (reservoir.nextRecallPage < startPage) {
                    reservoir.nextRecallPage = startPage
                }
                if (reservoir.nextDynamicOffset.isBlank() && dynamicOffset.isNotBlank()) {
                    reservoir.nextDynamicOffset = dynamicOffset
                }
            }
            reservoir.queue.size
        }
        if (currentSize >= targetPoolSize) return
        if (activePrefetchJobs[topic]?.isActive == true) return

        val job = prefetchScope.launch {
            try {
                var rounds = 0
                val maxRounds = 10 // Progressive background refill up to 150 posts with gentle anti-risk-control pacing
                while (rounds < maxRounds) {
                    if (biliApi.isRiskControlActive()) break
                    val (sizeNow, pageToFetch, offsetToFetch, queuedIds, queuedTitles) = synchronized(reservoir) {
                        if (reservoir.feedbackHash != fbHash) {
                            return@launch
                        }
                        val ids = reservoir.queue.map { it.id }.toSet()
                        val titles = reservoir.queue.map { ContentSimilarity.normalizeTitle(it.title) }.filter { it.length >= 6 }.toSet()
                        Tuple5(reservoir.queue.size, reservoir.nextRecallPage, reservoir.nextDynamicOffset, ids, titles)
                    }
                    if (sizeNow >= targetPoolSize) break

                    // Two-speed adaptive anti-risk-control pacing (never blocks first screen!)
                    if (rounds > 0) {
                        val pauseMs = if (sizeNow >= 30) RecommendationConfig.BACKGROUND_REFILL_BATCH_DELAY_MS else 700L
                        delay(pauseMs)
                        if (biliApi.isRiskControlActive()) break
                    }
                    rounds++

                    // Global serialization across all background tabs: zero concurrent bursts against Bilibili!
                    val batchResult = backgroundRefillMutex.withLock {
                        if (biliApi.isRiskControlActive()) {
                            null
                        } else {
                            runCatching {
                                curateBiliArticles(
                                    topic = topic,
                                    tasteHints = tasteHints,
                                    page = pageToFetch,
                                    feedbackProfile = feedbackProfile,
                                    seedDynamicMids = seedDynamicMids,
                                    excludeIds = seenIds + queuedIds,
                                    activeFeedIds = queuedIds,
                                    dynamicOffset = offsetToFetch,
                                    targetCount = COLUMN_PAGE_SIZE,
                                    isAppend = false,
                                    isBackgroundPrefetch = true,
                                )
                            }.getOrNull()
                        }
                    } ?: break

                    if (batchResult.articles.isEmpty()) break

                    val addedCount = synchronized(reservoir) {
                        if (reservoir.feedbackHash != fbHash) return@launch
                        val existingIds = reservoir.queue.map { it.id }.toHashSet()
                        val existingTitles = queuedTitles.toHashSet()
                        var added = 0
                        for (item in batchResult.articles) {
                            if (reservoir.queue.size >= targetPoolSize) break
                            if (!existingIds.add(item.id)) continue
                            val tKey = ContentSimilarity.normalizeTitle(item.title)
                            if (tKey.length >= 6 && !existingTitles.add(tKey)) continue
                            reservoir.queue.addLast(item)
                            added++
                        }
                        reservoir.nextRecallPage =
                            if (pageToFetch >= RecommendationConfig.MAX_COLUMN_RECALL_PAGE) 1 else pageToFetch + 1
                        if (batchResult.nextDynamicOffset.isNotBlank()) {
                            reservoir.nextDynamicOffset = batchResult.nextDynamicOffset
                        }
                        if (batchResult.summaryHint.isNotBlank()) {
                            reservoir.summaryHint = batchResult.summaryHint
                        }
                        reservoir.usedAi = batchResult.usedAi
                        reservoir.updatedAtMs = System.currentTimeMillis()
                        added
                    }
                    if (addedCount == 0) break
                }
            } finally {
                activePrefetchJobs.remove(topic)
            }
        }
        activePrefetchJobs[topic] = job
    }

    private data class Tuple5<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)

    /**
     * Parses ultra-compact DeepSeek JSON picks `{"h":"导语","p":[[id,"标签"],...]}` (120 output tokens -> ~1s!)
     * while remaining backward-compatible with object arrays `{"picks":[{"id":...,"tag":...}]}`.
     */
    private fun parseCompactAiPicks(
        obj: JsonObject,
        byId: Map<Long, BiliArticleItem>,
        fallbackTag: String,
    ): Pair<String, List<BiliArticleItem>> {
        val hint = obj.str("h").ifBlank { obj.str("summary_hint") }.trim()
        val rawArr = obj["p"].asArr() ?: obj["picks"].asArr() ?: emptyList()
        val picks = rawArr.mapNotNull { el ->
            val tuple = el.asArr()
            if (tuple != null && tuple.isNotEmpty()) {
                val id = tuple[0].asPrim()?.longOrNull ?: tuple[0].asPrim()?.contentOrNull?.toLongOrNull() ?: return@mapNotNull null
                val base = byId[id] ?: return@mapNotNull null
                val tag = tuple.getOrNull(1)?.asPrim()?.contentOrNull?.trim().orEmpty().take(8)
                    .ifBlank { base.categoryName.ifBlank { fallbackTag } }
                val reason = tuple.getOrNull(2)?.asPrim()?.contentOrNull?.trim().orEmpty().take(48)
                    .ifBlank { buildLocalArticleReason(base) }
                base.copy(aiTag = tag, aiReason = reason)
            } else {
                val p = el.asObj() ?: return@mapNotNull null
                val base = byId[p.long("id")] ?: return@mapNotNull null
                val tag = p.str("tag").trim().take(8).ifBlank { base.categoryName.ifBlank { fallbackTag } }
                val reason = p.str("reason").trim().take(48).ifBlank { buildLocalArticleReason(base) }
                base.copy(aiTag = tag, aiReason = reason)
            }
        }.distinctBy { it.id }
        return hint to picks
    }
    /**
     * Searches Bilibili for a single imported song and uses DeepSeek (when configured)
     * to select the cleanest, highest-quality original audio version while filtering out
     * 鬼畜 / 解说 / reaction / clips. Falls back gracefully to local scoring if no API key.
     */
    suspend fun matchSongToBilibili(song: ImportedSong): AiMatchedSongItem {
        val primaryQuery = listOf(song.title, song.artist.substringBefore("/").trim())
            .filter { it.isNotBlank() }
            .joinToString(" ")
        var candidates = runCatching { biliApi.searchTracks(primaryQuery, page = 1) }
            .getOrDefault(emptyList())
            .filter { it.durationSec in 30..900 }
            .take(6)

        if (candidates.isEmpty() && song.artist.isNotBlank()) {
            candidates = runCatching { biliApi.searchTracks(song.title, page = 1) }
                .getOrDefault(emptyList())
                .filter { it.durationSec in 30..900 }
                .take(6)
        }

        if (candidates.isEmpty()) {
            return AiMatchedSongItem(
                source = song,
                candidates = emptyList(),
                selectedIndex = 0,
                aiConfidence = 0,
                aiReason = "B 站暂未搜到合适音频",
                isChecked = false,
                usedAi = false,
            )
        }

        if (deepSeek.isConfigured()) {
            val aiPick = runCatching { pickBestCandidateWithAi(song, candidates) }.getOrNull()
            if (aiPick != null) {
                return AiMatchedSongItem(
                    source = song,
                    candidates = candidates,
                    selectedIndex = aiPick.first.coerceIn(0, candidates.lastIndex),
                    aiConfidence = aiPick.second.coerceIn(0, 100),
                    aiReason = aiPick.third,
                    isChecked = aiPick.second >= 40,
                    usedAi = true,
                )
            }
        }

        val (bestIdx, score, reason) = pickBestCandidateLocally(song, candidates)
        return AiMatchedSongItem(
            source = song,
            candidates = candidates,
            selectedIndex = bestIdx,
            aiConfidence = score,
            aiReason = reason,
            isChecked = true,
            usedAi = false,
        )
    }

    private suspend fun pickBestCandidateWithAi(
        song: ImportedSong,
        candidates: List<Track>,
    ): Triple<Int, Int, String> {
        val candLines = candidates.mapIndexed { idx, t ->
            "[$idx] 标题: ${t.title} | UP主: ${t.artist} | 时长: ${t.durationSec}秒 | 播放: ${t.playCount} | 标签: ${t.qualityTags.joinToString(",")}"
        }.joinToString("\n")

        val systemPrompt = """
            你是专业的 B 站音乐音源筛选专家。
            任务：从候选 B 站视频中，为目标歌曲挑选最适合听歌的音频版本。
            偏好规则（严格遵守）：
            1. 优先选择：官方 MV、Hi-Res/无损/高音质、纯享版、原版音频、时长与目标歌曲接近（±20秒内）。
            2. 坚决排除或大幅降分：鬼畜、恶搞、解说、Reaction、教学、混剪、片段试听、变速/DJ/Nightcore、卡点视频。
            3. 如果没有官方原版，可退而选择高口碑翻唱或优质 Live 现场，并在 reason 中注明。
            必须只返回严格 JSON：{"bestIndex": 0, "confidence": 92, "reason": "不超过20字的简短中文理由"}
        """.trimIndent()

        val userPrompt = """
            目标歌曲：${song.title}
            歌手：${song.artist.ifBlank { "未知" }}
            目标时长：${if (song.durationSec > 0) "${song.durationSec}秒" else "未知"}

            B 站候选列表：
            $candLines
        """.trimIndent()

        val obj = deepSeek.chatJson(systemPrompt, userPrompt, maxTokens = 240)
        val idx = obj.int("bestIndex", 0).coerceIn(0, candidates.lastIndex)
        val conf = obj.int("confidence", 80).coerceIn(0, 100)
        val reason = obj.str("reason").ifBlank { "DeepSeek AI 优选匹配" }
        return Triple(idx, conf, reason)
    }

    private fun pickBestCandidateLocally(
        song: ImportedSong,
        candidates: List<Track>,
    ): Triple<Int, Int, String> {
        val noiseKeywords = listOf("鬼畜", "恶搞", "解说", "reaction", "教学", "教程", "扒谱", "混剪", "dj版", "变速", "0.8x", "1.2x")
        val qualityKeywords = listOf("hi-res", "无损", "官方", "mv", "纯享", "完整版", "flac", "杜比")
        val titleLower = song.title.lowercase()
        val artistLower = song.artist.substringBefore("/").trim().lowercase()

        var bestIdx = 0
        var bestScore = Int.MIN_VALUE
        candidates.forEachIndexed { idx, t ->
            val rawLower = t.title.lowercase()
            var score = 50
            if (rawLower.contains(titleLower)) score += 28
            if (artistLower.isNotBlank() && (rawLower.contains(artistLower) || t.artist.lowercase().contains(artistLower))) {
                score += 18
            }
            if (song.durationSec > 0 && t.durationSec > 0) {
                val diff = abs(song.durationSec - t.durationSec)
                when {
                    diff <= 8 -> score += 22
                    diff <= 20 -> score += 12
                    diff > 90 -> score -= 24
                }
            }
            if (qualityKeywords.any { rawLower.contains(it) } || t.qualityTags.any { it == "Hi-Res" || it == "Dolby" }) {
                score += 12
            }
            if (noiseKeywords.any { rawLower.contains(it) }) {
                score -= 45
            }
            if (score > bestScore) {
                bestScore = score
                bestIdx = idx
            }
        }
        val normConf = bestScore.coerceIn(30, 95)
        return Triple(bestIdx, normConf, "本地智能匹配（配置 DeepSeek API 后更精准）")
    }

    /**
     * Mode B: Analyzes an imported NetEase/QQ playlist with DeepSeek and discovers
     * 10 fresh similar songs on Bilibili.
     */
    suspend fun discoverSimilarFromPlaylist(
        playlist: ImportedPlaylist,
        count: Int = 10,
        onProgress: ((Int, Int, String) -> Unit)? = null,
    ): AiSimilarDiscoveryResult {
        val sampleSongs = playlist.songs.take(30)
            .joinToString("\n") { s -> "- ${s.title}${if (s.artist.isNotBlank()) " - ${s.artist}" else ""}" }

        val systemPrompt = """
            你是顶级音乐推荐官。用户导入了一个歌单，请你分析它的曲风、情绪、语种、配器与氛围特征，
            然后推荐 $count 首风格高度契合、耐听且在 B 站容易搜到高音质资源的【新歌曲】（不要重复原歌单里已有的歌）。
            必须严格返回 JSON：
            {
              "tasteProfile": "不超过35字的歌单口味画像总结",
              "songs": [
                {"title": "歌名", "artist": "歌手", "reason": "15字以内推荐理由"}
              ]
            }
        """.trimIndent()

        val userPrompt = """
            歌单名称：${playlist.name}
            来源平台：${playlist.platform.label}
            包含歌曲（节选）：
            $sampleSongs
        """.trimIndent()

        onProgress?.invoke(0, count, "DeepSeek 正在分析歌单口味并挑选相似歌曲…")
        val obj = deepSeek.chatJson(systemPrompt, userPrompt, maxTokens = 1600)
        val profile = obj.str("tasteProfile").ifBlank { "风格契合的精选延伸歌单" }
        val songObjs = obj["songs"].asArr().orEmpty().mapNotNull { it.asObj() }.take(count)

        val resolved = mutableListOf<AiRecommendedItem>()
        songObjs.forEachIndexed { idx, s ->
            val title = s.str("title").trim()
            val artist = s.str("artist").trim()
            val reason = s.str("reason").trim().ifBlank { "风格与原歌单高度契合" }
            if (title.isBlank()) return@forEachIndexed
            onProgress?.invoke(idx + 1, songObjs.size, "正在 B 站匹配：$title")
            val match = matchSongToBilibili(ImportedSong(title = title, artist = artist))
            resolved += AiRecommendedItem(
                title = title,
                artist = artist,
                reason = reason,
                matchedTrack = match.selectedTrack,
                candidates = match.candidates,
            )
        }
        return AiSimilarDiscoveryResult(tasteProfile = profile, recommendations = resolved)
    }

    /**
     * AI Music Recommendation from a natural language prompt or user's listening history.
     */
    suspend fun recommendByPromptOrHistory(
        prompt: String,
        historySeeds: List<Track>,
        count: Int = 8,
        onProgress: ((Int, Int, String) -> Unit)? = null,
    ): AiSimilarDiscoveryResult {
        val seedText = historySeeds.take(15).joinToString("\n") {
            "- ${it.cleanTitle.ifBlank { it.title }} (${it.artist})"
        }
        val systemPrompt = """
            你是私人 AI 音乐推荐师，擅长为听众精准选曲并在 B 站找到高质量音源。
            请推荐 $count 首契合用户需求的真实存在的热门或宝藏好歌（避免重复用户最近听过的歌）。
            必须严格返回 JSON：
            {
              "tasteProfile": "不超过35字的本次推荐主题描述",
              "songs": [
                {"title": "歌名", "artist": "歌手", "reason": "15字以内推荐理由"}
              ]
            }
        """.trimIndent()

        val userPrompt = buildString {
            if (prompt.isNotBlank()) {
                appendLine("用户需求：$prompt")
            } else {
                appendLine("请根据我最近的听歌口味，推荐风格契合但新鲜耐听的好歌。")
            }
            if (seedText.isNotBlank()) {
                appendLine("\n用户最近听过/收藏的参考歌曲：")
                appendLine(seedText)
            }
        }

        onProgress?.invoke(0, count, "DeepSeek 正在为你定制歌单…")
        val obj = deepSeek.chatJson(systemPrompt, userPrompt, maxTokens = 1400)
        val profile = obj.str("tasteProfile").ifBlank { "AI 专属推荐歌单" }
        val songObjs = obj["songs"].asArr().orEmpty().mapNotNull { it.asObj() }.take(count)

        val resolved = mutableListOf<AiRecommendedItem>()
        songObjs.forEachIndexed { idx, s ->
            val title = s.str("title").trim()
            val artist = s.str("artist").trim()
            val reason = s.str("reason").trim().ifBlank { "DeepSeek 为你精选" }
            if (title.isBlank()) return@forEachIndexed
            onProgress?.invoke(idx + 1, songObjs.size, "正在 B 站查找音源：$title")
            val match = matchSongToBilibili(ImportedSong(title = title, artist = artist))
            resolved += AiRecommendedItem(
                title = title,
                artist = artist,
                reason = reason,
                matchedTrack = match.selectedTrack,
                candidates = match.candidates,
            )
        }
        return AiSimilarDiscoveryResult(tasteProfile = profile, recommendations = resolved)
    }

    /**
     * AI Lyric Recognition: extracts the real canonical song title & original artist
     * from a messy Bilibili video title + uploader + video description so lyric providers
     * can find exact synced bilingual lyrics.
     */
    suspend fun recognizeSongForLyrics(track: Track): AiRecognizedSong {
        val desc = runCatching { biliApi.getVideoDetail(track.bvid).desc.take(360) }.getOrDefault("")
        val systemPrompt = """
            你是音乐元信息识别专家。用户正在 B 站听一个音乐视频，但 B 站标题往往夹杂字幕组、设备测评、鬼畜描述或情绪文案，导致无法搜索歌词。
            请根据视频标题、UP主和简介，识别出这首歌真正的【标准原曲歌名】和【原唱歌手名】。
            注意：
            - 不要把 B 站搬运号/字幕组名字当成歌手（如“闻声音乐”“青柠字幕组”“日落fm”都不是原唱）。
            - 歌名保持原语种（英文歌保留英文名，日文歌保留日文或常见名），去掉【MV】【Hi-Res】【中英字幕】等一切修饰词。
            必须严格返回 JSON：
            {"songTitle": "真实歌名", "artist": "真实原唱（不确定可留空）", "note": "简短识别说明"}
        """.trimIndent()

        val userPrompt = """
            视频标题：${track.title}
            分P标题：${track.pageTitle}
            UP主：${track.artist}
            视频简介：$desc
        """.trimIndent()

        val obj = deepSeek.chatJson(systemPrompt, userPrompt, maxTokens = 260)
        val songTitle = obj.str("songTitle").trim().ifBlank { track.cleanTitle.ifBlank { track.title } }
        val artist = obj.str("artist").trim()
        val note = obj.str("note").trim()
        return AiRecognizedSong(songTitle = songTitle, artist = artist, note = note)
    }

    /**
     * AI Home Curation: analyzes user's local playlists, favorites, and listening history
     * via DeepSeek to synthesize 3 tailored editorial playlists ("每日私人推荐", "AI 歌单延伸",
     * "臻品氛围精选") and resolves playable Bilibili tracks in parallel.
     */
    suspend fun curateHomePlaylists(
        playlistSnapshots: List<Pair<String, List<Track>>>,
        favorites: List<Track>,
        history: List<Track>,
        mood: HomeMoodTab = HomeMoodTab.ALL,
    ): HomeAiCurationResult {
        val tasteContext = buildString {
            if (playlistSnapshots.isNotEmpty()) {
                appendLine("用户自建/导入歌单：")
                playlistSnapshots.take(5).forEach { (name, tracks) ->
                    val samples = tracks.take(8).joinToString("、") {
                        "${it.cleanTitle.ifBlank { it.title }}(${it.artist})"
                    }
                    appendLine("- 《$name》(${tracks.size}首)：$samples")
                }
            }
            if (favorites.isNotEmpty()) {
                appendLine("我喜欢的音乐：")
                appendLine(
                    favorites.take(12).joinToString("、") {
                        "${it.cleanTitle.ifBlank { it.title }}(${it.artist})"
                    }
                )
            }
            if (history.isNotEmpty()) {
                appendLine("最近播放记录：")
                appendLine(
                    history.take(12).joinToString("、") {
                        "${it.cleanTitle.ifBlank { it.title }}(${it.artist})"
                    }
                )
            }
            if (mood != HomeMoodTab.ALL) {
                appendLine("当前用户选中的首页曲风筛选：${mood.label}")
            }
        }.ifBlank {
            "新用户，暂无听歌记录。请结合当前筛选「${mood.label}」推荐华语高口碑经典、治愈日系与 Hi-Res 现场佳作。"
        }

        val systemPrompt = """
            你是 MikuMiku 的首席 AI 音乐策展人。
            请深度分析用户的歌单结构、收藏歌曲与听歌偏好，生成 3 个个性化的首页「为你精选」编辑歌单。
            要求：
            1. 第 1 个歌单定位为「每日私人推荐」（深度贴合用户整体品味，给出 6 首不重复的好歌）；
            2. 第 2 个歌单定位为「歌单品味延伸」（围绕用户某个歌单或主要流派延展，起一个有画面感的中文歌单名，给出 5 首宝藏曲目）；
            3. 第 3 个歌单定位为「臻品现场/氛围精选」（如深夜治愈、Hi-Res 现场或纯音放松，给出 5 首耐听曲目）；
            4. 所推荐的歌曲必须真实存在，且容易在 B 站搜到高质量原版/Live/纯享音源，避免重复用户列表中已有的歌。
            必须严格返回 JSON：
            {
              "tasteSummary": "不超过28字的听歌品味洞察（例如：偏爱温柔华语旋律与日系治愈人声）",
              "playlists": [
                {
                  "title": "不超过10字的歌单标题",
                  "subtitle": "不超过14字的副标题（如 专属口味 · 深度契合）",
                  "tag": "简短标签（如 AI私人定制 / 歌单延伸 / 臻品氛围）",
                  "songs": [
                    {"title": "歌名", "artist": "歌手"}
                  ]
                }
              ]
            }
        """.trimIndent()

        val obj = deepSeek.chatJson(systemPrompt, tasteContext, maxTokens = 2000)
        val summary = obj.str("tasteSummary").trim().ifBlank { "AI 已根据你的歌单与听歌习惯完成定制" }
        val rawPlaylists = obj["playlists"].asArr().orEmpty().mapNotNull { it.asObj() }.take(3)

        val semaphore = Semaphore(4)
        val curated = coroutineScope {
            rawPlaylists.mapIndexed { idx, pObj ->
                async {
                    val title = pObj.str("title").trim().ifBlank {
                        when (idx) {
                            0 -> "每日私人推荐"
                            1 -> "AI 歌单延伸"
                            else -> "臻品氛围精选"
                        }
                    }
                    val subtitle = pObj.str("subtitle").trim().ifBlank { "专属口味 · AI 精选" }
                    val tag = pObj.str("tag").trim().ifBlank { "AI 定制" }
                    val songPairs = pObj["songs"].asArr().orEmpty().mapNotNull { el ->
                        val s = el.asObj() ?: return@mapNotNull null
                        val st = s.str("title").trim()
                        if (st.isBlank()) null else ImportedSong(title = st, artist = s.str("artist").trim())
                    }.take(6)

                    val resolvedTracks = songPairs.map { song ->
                        async {
                            semaphore.withPermit {
                                resolveFastBiliTrack(song)
                            }
                        }
                    }.awaitAll().filterNotNull().distinctBy { it.uniqueKey }

                    if (resolvedTracks.isEmpty()) null else HomeCuratedPlaylist(
                        id = "ai_home_${mood.id}_$idx",
                        title = title,
                        subtitle = "${resolvedTracks.size}首 · $subtitle",
                        tag = tag,
                        coverUrl = resolvedTracks.first().coverUrl,
                        tracks = resolvedTracks,
                        isAiGenerated = true,
                    )
                }
            }.awaitAll().filterNotNull()
        }

        return HomeAiCurationResult(
            tasteSummary = summary,
            playlists = curated,
            isAiGenerated = curated.isNotEmpty(),
        )
    }

    private suspend fun resolveFastBiliTrack(song: ImportedSong): Track? {
        val query = listOf(song.title, song.artist.substringBefore("/").trim())
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val candidates = runCatching { biliApi.searchTracks(query, page = 1) }
            .getOrDefault(emptyList())
            .filter { it.durationSec in 40..720 }
            .take(5)
        if (candidates.isEmpty()) return null
        val (bestIdx, _, _) = pickBestCandidateLocally(song, candidates)
        return candidates.getOrNull(bestIdx) ?: candidates.first()
    }

    /**
     * Dedicated DeepSeek Heartbeat Mode (心动模式) Recommendation Engine:
     * Deeply analyzes the user's Red-Heart Playlist (红心歌单) DNA — vocal timbre, mood,
     * language mix, era, and arrangement style — and generates fresh high-affinity tracks
     * resolved on Bilibili, gracefully supplementing with Bilibili related-track recall.
     */
    private var heartbeatEngine: HeartbeatRecommendationEngine = HeartbeatRecommendationEngine()

    fun attachHeartbeatEngine(engine: HeartbeatRecommendationEngine) {
        heartbeatEngine = engine
    }

    /**
     * P0 Heartbeat Mode Recommendation Pipeline:
     * 1. Builds full Red-Heart taste profile locally + stratified 35/25/20/10/10 sampling (never sends whole playlist to AI).
     * 2. Multi-channel recall: DeepSeek semantic suggestions (verified for playability & title/artist)
     *    + Bilibili related tracks from 6 stratified seeds + favorite artist / genre / mood searches.
     * 3. Strict quality filtering, multi-layer BV + canonical song dedup, 45/25/15/10/5 taste-first scoring,
     *    and non-adjacent artist spacing. Never backfills with unrelated random hot tracks!
     */
    suspend fun recommendHeartbeatTracks(
        redHeartTracks: List<Track>,
        currentTrack: Track? = null,
        excludeBvids: Set<String> = emptySet(),
        excludeCanonicalKeys: Set<String> = emptySet(),
        desiredCount: Int = 10,
        allowAi: Boolean = true,
    ): List<Track> = coroutineScope {
        val seeds = redHeartTracks.distinctBy { it.bvid }

        // Cold-start fallback ONLY when user has zero Red-Heart songs and no current track
        if (seeds.isEmpty() && currentTrack == null) {
            val coldPool = runCatching { biliApi.getOfficialMusicToplistCandidates() }.getOrDefault(emptyList())
                .filter { heartbeatEngine.qualityFilter.isQualifiedSingle(it) && it.track.bvid !in excludeBvids }
                .map { it.track }
            return@coroutineScope heartbeatEngine.ranker.arrangeWithArtistSpacing(
                tracks = coldPool,
                limit = desiredCount,
                maxPerArtist = 2,
            )
        }

        val plan = heartbeatEngine.prepareRecallPlan(
            redHeartTracks = seeds,
            currentTrack = currentTrack,
        )

        // Channel 1 (optional): DeepSeek semantic recommendations (strictly skipped when allowAi = false, e.g. background worker!)
        val aiJob = async {
            if (!allowAi || !deepSeek.isConfigured() || plan.stratifiedPromptSample.isEmpty()) {
                return@async emptyList<MusicCandidate>()
            }
            val seedLines = plan.stratifiedPromptSample.mapIndexed { idx, t ->
                val title = t.cleanTitle.ifBlank { t.title }.take(36)
                val artist = heartbeatEngine.classifier.extractRealArtist(MusicCandidate(track = t)).take(18)
                "${idx + 1}. 《$title》 - $artist"
            }.joinToString("\n")

            val systemPrompt = """
你是顶级音乐推荐算法专家，负责「心动模式」专属推荐引擎。
任务：结合用户完整红心歌单画像与分层代表样本，推荐 ${desiredCount + 2} 首用户没听过、但听完极愿意加入红心歌单的高质量单曲。
要求：
1. 必须高度贴合红心歌单真实品味（歌手/语种/曲风/情绪/年代/版本偏好），优先宝藏单曲与高匹配度新发现。
2. 严禁重复红心歌单已有的歌曲或同一首歌的不同版本。
3. 歌曲必须真实存在、在 B 站有完整高音质单曲音源，禁止推荐合集、串烧或教学视频。
4. 严格输出纯 JSON：
{"songs":[{"title":"歌名","artist":"歌手"}]}
            """.trimIndent()

            val userPrompt = buildString {
                appendLine("【完整红心歌单长期画像】")
                appendLine(plan.snapshot.toCompactPromptSummary())
                appendLine()
                appendLine("【分层代表样本（${plan.stratifiedPromptSample.size}/${seeds.size}首）】")
                appendLine(seedLines)
                if (currentTrack != null) {
                    appendLine("当前正在听：《${currentTrack.cleanTitle.ifBlank { currentTrack.title }}》 - ${currentTrack.artist}")
                }
            }

            val aiObj = runCatching {
                deepSeek.chatJson(systemPrompt, userPrompt, maxTokens = 900)
            }.getOrNull() ?: return@async emptyList<MusicCandidate>()

            val aiSongs = aiObj["songs"].asArr().orEmpty().mapNotNull { el ->
                val s = el.asObj() ?: return@mapNotNull null
                val st = s.str("title").trim()
                if (st.isBlank()) null else ImportedSong(title = st, artist = s.str("artist").trim())
            }.take(desiredCount + 2)

            val sem = Semaphore(4)
            aiSongs.map { song ->
                async {
                    sem.withPermit {
                        val resolved = resolveFastBiliTrack(song) ?: return@withPermit null
                        MusicCandidate(
                            track = resolved,
                            realSinger = song.artist,
                            uploaderName = resolved.artist,
                        )
                    }
                }
            }.awaitAll().filterNotNull()
        }

        // Channel 2: Bilibili related tracks from up to 6 stratified seeds
        val relatedJob = async {
            val sem = Semaphore(3)
            plan.relatedSeedTracks.map { seed ->
                async {
                    sem.withPermit {
                        runCatching { biliApi.getRelatedTracks(seed.bvid) }
                            .getOrDefault(emptyList())
                            .map { MusicCandidate(track = it) }
                    }
                }
            }.awaitAll().flatten()
        }

        // Channel 3: Multi-channel local search (rotating page 1..3 so consecutive Heartbeat prefetches keep finding new tracks!)
        val searchJob = async {
            val sem = Semaphore(2)
            val basePage = ((System.currentTimeMillis() / 30_000L) % 3L).toInt() + 1
            plan.searchQueries.mapIndexed { idx, query ->
                async {
                    sem.withPermit {
                        val page = ((basePage + idx - 1) % 3) + 1
                        val pageRes = runCatching { biliApi.searchMusicCandidates(query, page = page) }
                            .getOrDefault(emptyList())
                        if (pageRes.isNotEmpty() || page == 1) pageRes
                        else runCatching { biliApi.searchMusicCandidates(query, page = 1) }.getOrDefault(emptyList())
                    }
                }
            }.awaitAll().flatten()
        }

        val aiCandidates = aiJob.await()
        val relatedCandidates = relatedJob.await()
        val searchCandidates = searchJob.await()

        val heartNormalizedTitles = seeds.mapNotNull { t ->
            heartbeatEngine.qualityFilter.identify(MusicCandidate(track = t)).canonicalTitle.takeIf { it.length >= 2 }
        }.toSet()
        val heartCanonicals = seeds.map { heartbeatEngine.qualityFilter.canonicalKeyForTrack(it) }.toSet()

        var ranked = heartbeatEngine.rankNewRecommendations(
            plan = plan,
            aiCandidates = aiCandidates,
            relatedCandidates = relatedCandidates,
            searchCandidates = searchCandidates,
            excludeBvids = excludeBvids + seeds.map { it.bvid },
            excludeCanonicalKeys = excludeCanonicalKeys + heartCanonicals,
            excludeNormalizedTitles = heartNormalizedTitles,
            desiredCount = desiredCount,
        )

        // Channel 4 (guaranteed non-search rescue): if user has a large Red-Heart library or search rate-limited,
        // supplement from official music toplist & zone ranking strictly excluding ALL favorited songs!
        if (ranked.size < desiredCount) {
            val backupPool = coroutineScope {
                val topJob = async { runCatching { biliApi.getOfficialMusicToplistCandidates() }.getOrDefault(emptyList()) }
                val rankJob = async { runCatching { biliApi.getMusicZoneRankingCandidates() }.getOrDefault(emptyList()) }
                topJob.await() + rankJob.await()
            }
            if (backupPool.isNotEmpty()) {
                val alreadyPickedBvids = ranked.map { it.bvid }.toSet()
                val alreadyPickedCanon = ranked.map { heartbeatEngine.qualityFilter.canonicalKeyForTrack(it) }.toSet()
                val extra = heartbeatEngine.rankNewRecommendations(
                    plan = plan,
                    aiCandidates = emptyList(),
                    relatedCandidates = emptyList(),
                    searchCandidates = backupPool,
                    excludeBvids = excludeBvids + seeds.map { it.bvid } + alreadyPickedBvids,
                    excludeCanonicalKeys = excludeCanonicalKeys + heartCanonicals + alreadyPickedCanon,
                    excludeNormalizedTitles = heartNormalizedTitles,
                    desiredCount = desiredCount - ranked.size,
                )
                ranked = (ranked + extra).distinctBy { it.bvid }.take(desiredCount)
            }
        }
        ranked
    }

    /**
     * Exact Single-Track Precision Source Finder (精确匹配):
     * Searches Bilibili with version-targeted queries and asks DeepSeek to strictly lock
     * onto the single best matching audio track for the requested version preference.
     * Includes dedicated 4-stage official label vault engines for:
     * -「索尼音乐中国」(UID 486906719)
     * -「环球音乐中国」(UID 669334488)
     */
    suspend fun matchExactSingleTrack(
        songTitle: String,
        artist: String,
        pref: ExactVersionPref,
    ): ExactMatchResult {
        when (pref) {
            ExactVersionPref.SONY_MUSIC_CHINA -> {
                return matchOfficialLabelExact(songTitle = songTitle, artist = artist, vault = SONY_VAULT)
            }
            ExactVersionPref.UNIVERSAL_MUSIC_CHINA -> {
                return matchOfficialLabelExact(songTitle = songTitle, artist = artist, vault = UNIVERSAL_VAULT)
            }
            else -> Unit
        }
        val cleanTitle = songTitle.trim()
        val cleanArtist = artist.trim()
        val baseQuery = listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" ")
        val focusedQuery = "$baseQuery ${pref.searchHint}".trim()

        val firstBatch = runCatching { biliApi.searchTracks(focusedQuery, page = 1) }
            .getOrDefault(emptyList())
            .filter { it.durationSec in 35..1200 }
        val fallbackBatch = if (firstBatch.size < 6) {
            runCatching { biliApi.searchTracks(baseQuery, page = 1) }
                .getOrDefault(emptyList())
                .filter { it.durationSec in 35..1200 }
        } else {
            emptyList()
        }

        val candidates = (firstBatch + fallbackBatch)
            .distinctBy { it.uniqueKey }
            .take(8)

        if (candidates.isEmpty()) {
            return ExactMatchResult(
                songTitle = cleanTitle,
                artist = cleanArtist,
                pref = pref,
                candidates = emptyList(),
                selectedIndex = 0,
                confidence = 0,
                verdict = "B 站暂未检索到符合该版本要求的音频，请尝试更换关键词或放宽版本偏好",
                usedAi = false,
            )
        }

        if (deepSeek.isConfigured()) {
            val aiPick = runCatching {
                val candLines = candidates.mapIndexed { idx, t ->
                    "[$idx] 标题: ${t.title} | UP主: ${t.artist} | 时长: ${t.durationSec}秒 | 播放: ${t.playCount} | 标签: ${t.qualityTags.joinToString(",")}"
                }.joinToString("\n")

                val systemPrompt = """
                    你是顶级 B 站音乐精确锁源专家。
                    用户正在查找一首指定版本的单曲，请你严格根据用户的版本偏好从候选 B 站视频中锁定唯一最佳音源。
                    用户当前版本要求（${pref.label}）：${pref.aiRequirement}
                    通用排除规则：坚决排除鬼畜、恶搞、解说、Reaction、教学扒谱、卡点混剪、变速 Nightcore、残缺片段。
                    必须只返回严格 JSON：{"bestIndex": 0, "confidence": 96, "verdict": "不超过32字的中文判定结论"}
                """.trimIndent()

                val userPrompt = """
                    目标歌曲：$cleanTitle
                    原唱歌手：${cleanArtist.ifBlank { "未指定" }}
                    版本偏好：${pref.label}

                    候选列表：
                    $candLines
                """.trimIndent()

                val obj = deepSeek.chatJson(systemPrompt, userPrompt, maxTokens = 320)
                val idx = obj.int("bestIndex", 0).coerceIn(0, candidates.lastIndex)
                val conf = obj.int("confidence", 85).coerceIn(0, 100)
                val verdict = obj.str("verdict").trim().ifBlank { "DeepSeek 已锁定最契合「${pref.label}」的音源" }
                Triple(idx, conf, verdict)
            }.getOrNull()

            if (aiPick != null) {
                return ExactMatchResult(
                    songTitle = cleanTitle,
                    artist = cleanArtist,
                    pref = pref,
                    candidates = candidates,
                    selectedIndex = aiPick.first,
                    confidence = aiPick.second,
                    verdict = aiPick.third,
                    usedAi = true,
                )
            }
        }

        // Local precision fallback scoring
        val prefKeywords = pref.searchHint.lowercase().split(" ").filter { it.isNotBlank() }
        val (baseIdx, baseScore, _) = pickBestCandidateLocally(
            ImportedSong(title = cleanTitle, artist = cleanArtist),
            candidates,
        )
        var bestIdx = baseIdx
        var bestScore = baseScore
        candidates.forEachIndexed { idx, t ->
            val raw = "${t.title} ${t.artist}".lowercase()
            var s = 55
            if (raw.contains(cleanTitle.lowercase())) s += 20
            if (cleanArtist.isNotBlank() && raw.contains(cleanArtist.lowercase())) s += 15
            if (prefKeywords.any { raw.contains(it) }) s += 15
            if (s > bestScore) {
                bestScore = s
                bestIdx = idx
            }
        }
        return ExactMatchResult(
            songTitle = cleanTitle,
            artist = cleanArtist,
            pref = pref,
            candidates = candidates,
            selectedIndex = bestIdx.coerceIn(0, candidates.lastIndex),
            confidence = bestScore.coerceIn(45, 94),
            verdict = "已按「${pref.label}」完成本地智能筛选（配置 DeepSeek API 后启用深度锁源）",
            usedAi = false,
        )
    }

    private data class OfficialLabelVault(
        val pref: ExactVersionPref,
        val mid: Long,
        val officialName: String,
        val shortName: String,
        val familyKeywords: List<String>,
        val matrixHint: String,
    )

    /**
     * Dedicated 4-Stage Precision Matching Engine for Official Major-Label Bilibili Vaults
     * (「索尼音乐中国」UID 486906719 & 「环球音乐中国」UID 669334488):
     * 1. Direct official space recall inside the label's UID (title + title/artist) in parallel with label-anchored global search
     * 2. Anti-teaser / anti-interview / full-song filtering & label-priority weighted pre-ranking
     * 3. DeepSeek Official-Vault Verification Prompt (clearly tagging official vault tracks vs matrix vs fallback)
     * 4. High-precision local label scoring fallback when DeepSeek is not configured
     */
    private suspend fun matchOfficialLabelExact(
        songTitle: String,
        artist: String,
        vault: OfficialLabelVault,
    ): ExactMatchResult {
        val cleanTitle = songTitle.trim()
        val cleanArtist = artist.trim()
        val baseQuery = listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" ")

        // Stage 1: Parallel direct official label space vault search + label-anchored Bilibili search
        val (spaceTitleHits, spaceFullHits, globalLabelHits) = coroutineScope {
            val job1 = async {
                biliApi.searchArtistSpaceTracks(
                    mid = vault.mid,
                    keyword = cleanTitle,
                    fallbackArtistName = vault.officialName,
                    page = 1,
                    pageSize = 20,
                )
            }
            val job2 = async {
                if (cleanArtist.isNotBlank()) {
                    biliApi.searchArtistSpaceTracks(
                        mid = vault.mid,
                        keyword = "$cleanTitle $cleanArtist",
                        fallbackArtistName = vault.officialName,
                        page = 1,
                        pageSize = 15,
                    )
                } else {
                    emptyList()
                }
            }
            val job3 = async {
                runCatching {
                    biliApi.searchTracks("$baseQuery ${vault.officialName}", page = 1)
                }.getOrDefault(emptyList())
            }
            Triple(job1.await(), job2.await(), job3.await())
        }

        val primaryPool = (spaceFullHits + spaceTitleHits + globalLabelHits)
            .filter { it.durationSec in 50..900 }
            .distinctBy { it.uniqueKey }

        val hasStrongLabelFullTrack = primaryPool.any {
            isOfficialVaultTrack(it, vault) && it.durationSec in 95..600 && !isTeaserOrNoise(it.title)
        }

        // Only query general official master fallback if the label vault doesn't have a clear full-length match
        val fallbackOfficialPool = if (!hasStrongLabelFullTrack) {
            runCatching {
                biliApi.searchTracks("$baseQuery 官方 MV 原版", page = 1)
            }.getOrDefault(emptyList())
                .filter { it.durationSec in 75..900 }
        } else {
            emptyList()
        }

        val merged = (primaryPool + fallbackOfficialPool).distinctBy { it.uniqueKey }
        if (merged.isEmpty()) {
            return ExactMatchResult(
                songTitle = cleanTitle,
                artist = cleanArtist,
                pref = vault.pref,
                candidates = emptyList(),
                selectedIndex = 0,
                confidence = 0,
                verdict = "${vault.officialName}曲库与全站均未检索到该曲目，请检查歌名或歌手拼写",
                usedAi = false,
            )
        }

        // Stage 2: Dedicated Label-Priority Weighted Pre-Ranking (ensures official full songs always lead over teasers/covers)
        val scored = merged
            .map { t -> t to scoreOfficialLabelCandidate(t, cleanTitle, cleanArtist, vault) }
            .sortedByDescending { it.second }
        val candidates = scored.take(10).map { it.first }
        val scoreByKey = scored.associate { it.first.uniqueKey to it.second }

        // Stage 3: Dedicated DeepSeek Official Label Vault Verification
        if (deepSeek.isConfigured()) {
            val aiPick = runCatching {
                val candLines = candidates.mapIndexed { idx, t ->
                    val sourceBadge = when {
                        isOfficialVaultTrack(t, vault) -> "【${vault.officialName}官方库✓】"
                        isOfficialFamilyTrack(t, vault) -> "【${vault.shortName}官方矩阵】"
                        else -> "【全站兜底】"
                    }
                    "[$idx] $sourceBadge 标题: ${t.title} | UP主: ${t.artist} | 时长: ${t.durationSec}秒 | 播放: ${t.playCount} | 标签: ${t.qualityTags.joinToString(",")}"
                }.joinToString("\n")

                val systemPrompt = """
                    你是 MikuMiku 专精「${vault.officialName}（UID ${vault.mid}）」曲库的顶级锁源专家。
                    ${vault.officialName}拥有海量高质量官方正版 MV、Official Audio、官方歌词版与 Live 完整音源。
                    请严格按照以下优先级从候选中锁定唯一最佳音源：
                    1. 最高优先级：标记为【${vault.officialName}官方库✓】且为「完整单曲」（时长通常 ≥ 110 秒，涵盖官方 MV / Official Audio / 歌词版 / 完整 Live）。
                    2. 次优先级：标记为【${vault.shortName}官方矩阵】（${vault.matrixHint}）的官方完整单曲。
                    3. 严格排除（哪怕来自官方号也必须跳过）：30~80 秒 MV 预告片、Teaser、花絮、幕后、专访、宣传片、串烧合集，以及任何非官方翻唱、鬼畜、变速、解说。
                    4. 降级策略：若${vault.shortName}官方库中确实没有收录该歌的完整单曲，才从【全站兜底】挑选最接近官方正版母带的完整版，并在 verdict 中注明「${vault.shortName}库未收录，已锁全站官方版」。
                    必须只返回严格 JSON：{"bestIndex": 0, "confidence": 97, "verdict": "不超过32字的中文判定结论"}
                """.trimIndent()

                val userPrompt = """
                    目标歌曲：$cleanTitle
                    原唱歌手：${cleanArtist.ifBlank { "未指定" }}
                    专享通道：${vault.officialName}官方库优先匹配

                    候选列表（已按${vault.shortName}官方权重预排序）：
                    $candLines
                """.trimIndent()

                val obj = deepSeek.chatJson(systemPrompt, userPrompt, maxTokens = 320)
                val idx = obj.int("bestIndex", 0).coerceIn(0, candidates.lastIndex)
                val conf = obj.int("confidence", 92).coerceIn(0, 100)
                val chosen = candidates[idx]
                val defaultVerdict = if (isOfficialVaultTrack(chosen, vault)) {
                    "已精准锁定${vault.officialName}官方正版完整音源"
                } else {
                    "${vault.shortName}官方库未收录完整版，已锁定最佳正版音源"
                }
                val verdict = obj.str("verdict").trim().ifBlank { defaultVerdict }
                Triple(idx, conf, verdict)
            }.getOrNull()

            if (aiPick != null) {
                return ExactMatchResult(
                    songTitle = cleanTitle,
                    artist = cleanArtist,
                    pref = vault.pref,
                    candidates = candidates,
                    selectedIndex = aiPick.first,
                    confidence = aiPick.second,
                    verdict = aiPick.third,
                    usedAi = true,
                )
            }
        }

        // Stage 4: Local High-Precision Label Scoring Fallback
        val bestTrack = candidates.first()
        val rawScore = scoreByKey[bestTrack.uniqueKey] ?: 80
        val confidence = when {
            isOfficialVaultTrack(bestTrack, vault) && bestTrack.durationSec >= 95 -> (88 + (rawScore - 140) / 14).coerceIn(90, 98)
            isOfficialFamilyTrack(bestTrack, vault) -> 89
            else -> (65 + rawScore / 6).coerceIn(60, 88)
        }
        val verdict = when {
            isOfficialVaultTrack(bestTrack, vault) -> "已直连${vault.officialName}官方曲库，锁定正版完整音源"
            isOfficialFamilyTrack(bestTrack, vault) -> "已锁定${vault.shortName}官方矩阵正版完整音源"
            else -> "${vault.officialName}库暂未收录该曲，已自动切换全站最佳官方音源"
        }
        return ExactMatchResult(
            songTitle = cleanTitle,
            artist = cleanArtist,
            pref = vault.pref,
            candidates = candidates,
            selectedIndex = 0,
            confidence = confidence,
            verdict = verdict,
            usedAi = false,
        )
    }

    private fun isOfficialVaultTrack(t: Track, vault: OfficialLabelVault): Boolean {
        return t.artistMid == vault.mid || t.artist.contains(vault.officialName)
    }

    private fun isOfficialFamilyTrack(t: Track, vault: OfficialLabelVault): Boolean {
        val up = t.artist.lowercase()
        return vault.familyKeywords.any { up.contains(it) }
    }

    private fun isTeaserOrNoise(title: String): Boolean {
        val lower = title.lowercase()
        val noise = listOf(
            "预告", "teaser", "trailer", "花絮", "幕后", "专访", "采访", "宣传片",
            "vlog", "合集", "串烧", "歌单", "盘点", "翻唱", "鬼畜", "恶搞",
            "reaction", "解说", "教学", "扒谱", "变速", "nightcore", "dj版", "试听片段",
        )
        return noise.any { lower.contains(it) }
    }

    private fun scoreOfficialLabelCandidate(
        t: Track,
        cleanTitle: String,
        cleanArtist: String,
        vault: OfficialLabelVault,
    ): Int {
        val titleLower = t.title.lowercase()
        val artistLower = t.artist.lowercase()
        val targetTitle = cleanTitle.lowercase()
        val targetArtist = cleanArtist.lowercase()
        val normalizedTargetTitle = targetTitle.replace(Regex("[\\s\\p{Punct}（）()【】《》]"), "")
        val normalizedTitle = titleLower.replace(Regex("[\\s\\p{Punct}（）()【】《》]"), "")

        var score = 0
        when {
            isOfficialVaultTrack(t, vault) -> score += 135
            isOfficialFamilyTrack(t, vault) -> score += 75
        }
        if (targetTitle.isNotBlank()) {
            when {
                titleLower.contains(targetTitle) -> score += 45
                normalizedTargetTitle.isNotBlank() && normalizedTitle.contains(normalizedTargetTitle) -> score += 38
                else -> score -= 25
            }
        }
        if (targetArtist.isNotBlank()) {
            if (titleLower.contains(targetArtist) || artistLower.contains(targetArtist)) {
                score += 28
            }
        }
        // Full single-track duration sweet spot vs short MV teaser penalty
        score += when (t.durationSec) {
            in 135..440 -> 26
            in 95..134 -> 12
            in 441..600 -> 8
            in 50..94 -> -55
            else -> -30
        }
        val officialMusicSignals = listOf("mv", "official", "官方", "audio", "lyric", "歌词版", "纯享", "完整版", "hi-res", "无损", "杜比", "4k", "原版")
        if (officialMusicSignals.any { titleLower.contains(it) } || t.qualityTags.any { it == "Hi-Res" || it == "Dolby" }) {
            score += 18
        }
        if (isTeaserOrNoise(t.title)) {
            score -= 95
        }
        if (t.playCount >= 50_000L) score += 8
        return score
    }

    // =========================================================================
    // DeepSeek Bilibili Graphic Column Curation & Smart Search (B站图文专栏)
    // =========================================================================

    /**
     * Multi-channel recall + DeepSeek intelligent filtering/curation for Bilibili Graphic Columns.
     * Supports broad general interests (音乐/二次元/游戏/科技/生活随笔) and returns magazine-ready picks
     * with concise AI recommendation reasons & tags. Falls back cleanly when DeepSeek is not configured.
     */
    suspend fun curateBiliArticles(
        topic: ArticleTopicTab,
        tasteHints: List<String> = emptyList(),
        page: Int = 1,
        feedbackProfile: ArticleFeedbackProfile = ArticleFeedbackProfile(),
        seedDynamicMids: List<Long> = emptyList(),
        excludeIds: Set<Long> = emptySet(),
        activeFeedIds: Set<Long> = emptySet(),
        dynamicOffset: String = "",
        targetCount: Int = COLUMN_PAGE_SIZE,
        isAppend: Boolean = false,
        isBackgroundPrefetch: Boolean = false,
        markSessionDispatch: Boolean = true,
        includeCommunityDynamics: Boolean = true,
        allowOptionalAi: Boolean = true,
        dropSingleKeywordSpam: Boolean = true,
    ): ArticleCurationResult = coroutineScope {
        recommendationEngine.ensureInitialized()

        val isGuestMode = !biliApi.isBiliLoggedIn()
        val hiddenIds = feedbackProfile.hiddenArticleIds.toSet()
        val extraBlockedIdStrings = buildSet {
            hiddenIds.forEach { add(it.toString()) }
            activeFeedIds.forEach { add(it.toString()) }
            excludeIds.forEach { add(it.toString()) }
        }
        val blockedAuthors = feedbackProfile.dislikedAuthors.map { it.lowercase() }.toSet()
        val mutedWords = feedbackProfile.mutedKeywords.map { it.lowercase() }.filter { it.isNotBlank() }
        val interestKeywords = recommendationEngine.getTopInterestKeywords(limit = 8)
        val interestAuthorMids = recommendationEngine.getTopInterestAuthorMids(limit = 8)

        fun passesUserFilters(item: BiliArticleItem): Boolean {
            if (dropSingleKeywordSpam && isLowQualityArticle(item)) return false
            if (!dropSingleKeywordSpam && item.title.trim().length < 2 && item.imageUrls.isEmpty() && item.fullBodyText.isBlank()) return false
            if (!ArticleRelevance.accepts(topic, item)) return false
            if (item.id in hiddenIds || item.id in activeFeedIds) return false
            if (item.authorName.lowercase() in blockedAuthors) return false
            if (mutedWords.isNotEmpty()) {
                val hay = "${item.title} ${item.summary} ${item.categoryName} ${item.fullBodyText}".lowercase()
                if (mutedWords.any { hay.contains(it) }) return false
            }
            return true
        }

        fun toRankable(a: BiliArticleItem, channelBoost: Double): RecommendationEngine.RankableCandidate<BiliArticleItem> =
            RecommendationEngine.RankableCandidate(
                item = a,
                contentType = RecContentType.ARTICLE,
                contentId = a.canonicalRecId,
                secondaryId = a.secondaryRecId,
                title = a.title,
                authorMid = a.authorMid,
                authorName = a.authorName,
                category = a.categoryName.ifBlank { topic.label },
                coverUrl = a.coverUrl,
                publishTimeSec = a.publishTimeSec,
                viewCount = a.viewCount,
                likeCount = a.likeCount,
                replyCount = a.replyCount,
                imageCount = a.imageUrls.size,
                tags = a.tags,
                channelBoost = channelBoost + ArticleRelevance.boost(topic, a),
            )

        // Dedicated AcFun (A站) ACG article feed for 「二次元」 tab (native cards + native reader, zero WebView)
        if (topic == ArticleTopicTab.ACG) {
            val batch = runCatching {
                com.bilipure.music.core.network.AcFunArticleService.fetchAcgArticleFeed(
                    page = page,
                    cursorToken = dynamicOffset,
                    limitPerRealm = 6,
                )
            }.getOrElse { err ->
                return@coroutineScope ArticleCurationResult(
                    articles = emptyList(),
                    summaryHint = "A 站二次元文章加载失败：${err.message ?: "请检查网络后重试"}",
                    usedAi = false,
                    nextDynamicOffset = dynamicOffset,
                    hasMore = false,
                )
            }
            val filtered = batch.items.filter { item ->
                if (item.id in hiddenIds || item.id in activeFeedIds || item.id in excludeIds) return@filter false
                if (item.authorName.lowercase() in blockedAuthors) return@filter false
                if (mutedWords.isNotEmpty()) {
                    val hay = "${item.title} ${item.summary} ${item.categoryName}".lowercase()
                    if (mutedWords.any { hay.contains(it) }) return@filter false
                }
                true
            }
            return@coroutineScope ArticleCurationResult(
                articles = filtered.take(targetCount.coerceAtLeast(15)),
                summaryHint = if (filtered.isNotEmpty()) {
                    "已为你加载 ${filtered.size} 篇 A 站二次元图文（动漫杂谈 / 美图 / 漫画 / COS）"
                } else {
                    "暂未获取到新的 A 站二次元文章"
                },
                usedAi = false,
                nextDynamicOffset = batch.nextCursorToken,
                hasMore = batch.hasMore,
            )
        }

        // Dedicated Bilibili Space Dynamics (空间动态) recall pipeline with true cursor pagination & ZERO duplicate backfill
        if (topic == ArticleTopicTab.DYNAMICS) {
            val creatorBatch = if (isBackgroundPrefetch) 3 else 5
            val mergedMids = (interestAuthorMids + seedDynamicMids).distinct().take(16)
            var nextOff = dynamicOffset
            val accumulatedDyn = ArrayList<RecommendationEngine.RankableCandidate<BiliArticleItem>>()
            var rankedDyn = emptyList<BiliArticleItem>()
            val maxWaves = if (isBackgroundPrefetch) 2 else RecommendationConfig.MAX_FALLBACK_WAVES

            for (wave in 0 until maxWaves) {
                if (wave > 0 && biliApi.isRiskControlActive()) break
                val (waveRaw, waveNextOff) = runCatching {
                    biliApi.getSpaceDynamicsFeed(
                        seedMids = mergedMids,
                        page = page + wave,
                        dynamicOffset = nextOff,
                        spaceCreatorBatchSize = creatorBatch,
                    )
                }.getOrDefault(emptyList<BiliArticleItem>() to "")
                if (waveNextOff.isNotBlank()) nextOff = waveNextOff
                waveRaw.filter { passesUserFilters(it) }.forEach { accumulatedDyn += toRankable(it, 0.03) }
                rankedDyn = recommendationEngine.rankAndDiversify(
                    candidates = accumulatedDyn,
                    targetCount = targetCount,
                    isComprehensiveHome = false,
                    extraBlockedIds = extraBlockedIdStrings,
                )
                if (rankedDyn.size >= targetCount) break
            }

            if (rankedDyn.isEmpty()) {
                return@coroutineScope ArticleCurationResult(
                    articles = emptyList(),
                    summaryHint = if (isAppend) "" else "暂时没有更多全新空间动态，稍后再来看看",
                    usedAi = false,
                    nextDynamicOffset = nextOff,
                    hasMore = false,
                )
            }

            val finalDyn = rankedDyn.map { item ->
                item.copy(
                    aiTag = item.aiTag.ifBlank { item.categoryName.ifBlank { "空间动态" } },
                    aiReason = item.aiReason.ifBlank { buildLocalArticleReason(item) },
                )
            }
            if (!isBackgroundPrefetch && markSessionDispatch) {
                recommendationEngine.markDispatchedBatch(
                    RecContentType.ARTICLE,
                    finalDyn.map { it.canonicalRecId to it.secondaryRecId },
                )
            }
            return@coroutineScope ArticleCurationResult(
                articles = finalDyn,
                summaryHint = if (isGuestMode) "游客探索 · 已为你精选 ${finalDyn.size} 条全新图文动态"
                else "已为你整理 ${finalDyn.size} 条全新 B 站图文动态",
                usedAi = false,
                nextDynamicOffset = nextOff,
                hasMore = finalDyn.size >= (targetCount / 3).coerceAtLeast(3),
            )
        }

        // Helper to recall 1 wave of Bilibili columns across multi-channel sources with deep pagination (1..60)
        suspend fun recallColumnWave(wavePage: Int, waveIdx: Int): List<RecommendationEngine.RankableCandidate<BiliArticleItem>> =
            coroutineScope {
                val safePage = ((wavePage - 1).coerceAtLeast(0) % RecommendationConfig.MAX_COLUMN_RECALL_PAGE) + 1
                val seedPool = topic.seedQueries
                val explorePool = listOf("影评", "美食探店", "摄影", "历史科普", "独立游戏", "书评", "数码评测", "动漫杂谈")
                val rotatedQueries = buildList {
                    if (topic == ArticleTopicTab.ALL) {
                        // Home multi-channel: mix local interest keywords + feedback tags + topic seeds + exploration
                        val localPool = (interestKeywords + feedbackProfile.likedTags + feedbackProfile.likedAuthors).distinct()
                        if (localPool.isNotEmpty()) {
                            add(localPool[(safePage + waveIdx - 1) % localPool.size] to (0.08 * RecommendationConfig.CHANNEL_LOCAL_INTEREST))
                        }
                        if (seedPool.isNotEmpty()) {
                            add(seedPool[(safePage + waveIdx) % seedPool.size] to (0.05 * RecommendationConfig.CHANNEL_PERSONALIZED))
                        }
                        if (!isBackgroundPrefetch) {
                            add(explorePool[(safePage + waveIdx) % explorePool.size] to (0.05 * RecommendationConfig.CHANNEL_EXPLORATION))
                        }
                    } else if (seedPool.isNotEmpty()) {
                        // Dedicated category: strictly use topic's own seed keywords to preserve theme purity!
                        val offset = ((safePage + waveIdx - 1) * 2) % seedPool.size
                        add(seedPool[offset % seedPool.size] to 0.03)
                        if (!isBackgroundPrefetch && seedPool.size > 1) {
                            add(seedPool[(offset + 1) % seedPool.size] to 0.02)
                        }
                    }
                }.distinctBy { it.first }

                val primarySort = when {
                    waveIdx >= 1 -> 2 // Deeper fallback waves prioritize newest fresh articles (`sort = 2`)
                    topic == ArticleTopicTab.DAILY -> if (safePage % 2 == 1) 2 else 0
                    topic == ArticleTopicTab.GAME_ZONE -> if (safePage % 2 == 1) 1 else 2
                    safePage % 3 == 0 -> 2
                    safePage % 3 == 2 -> 1
                    else -> 0
                }
                val recDeferred = async {
                    withTimeoutOrNull(5_500L) {
                        runCatching {
                            biliApi.getArticleRecommends(
                                cid = topic.biliCid,
                                page = safePage,
                                pageSize = 30,
                                sort = primarySort,
                            )
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                }
                val extraChannelDeferred = async {
                    withTimeoutOrNull(5_500L) {
                        when {
                            // On Home (ALL), always mix harvested rotating UP space dynamics + live Topic dynamics (polite batch during background prefetch too!)
                            includeCommunityDynamics && topic == ArticleTopicTab.ALL && waveIdx == 0 -> {
                                val mids = (interestAuthorMids + seedDynamicMids).distinct().take(8)
                                runCatching {
                                    biliApi.getSpaceDynamicsFeed(
                                        seedMids = mids,
                                        page = ((safePage - 1) % 24) + 1,
                                        dynamicOffset = "",
                                        spaceCreatorBatchSize = if (isBackgroundPrefetch) 2 else 4,
                                    ).first
                                }.getOrDefault(emptyList())
                            }
                            // On Daily / Game / Tech / Food / Pets tabs, blend everyday Bilibili users' Topic Dynamics on Wave 0!
                            includeCommunityDynamics && waveIdx == 0 && (topic == ArticleTopicTab.DAILY || topic == ArticleTopicTab.GAME_ZONE || topic == ArticleTopicTab.GAME || topic == ArticleTopicTab.TECH || topic == ArticleTopicTab.FOOD || topic == ArticleTopicTab.PETS) -> {
                                val hint = when (topic) {
                                    ArticleTopicTab.DAILY, ArticleTopicTab.FOOD, ArticleTopicTab.PETS -> "daily"
                                    ArticleTopicTab.GAME_ZONE, ArticleTopicTab.GAME -> "game"
                                    else -> "tech"
                                }
                                runCatching {
                                    biliApi.getTopicDynamicsFeed(
                                        page = ((safePage - 1) % 20) + 1,
                                        topicBatchSize = 1,
                                        categoryHint = hint,
                                    )
                                }.getOrDefault(emptyList())
                            }
                            waveIdx >= 1 || (safePage == 1 && !isAppend && topic == ArticleTopicTab.GAME_ZONE) -> {
                                val rankCid = if (topic == ArticleTopicTab.GAME_ZONE || topic == ArticleTopicTab.GAME) 1 else topic.biliCid.coerceAtLeast(0)
                                runCatching { biliApi.getArticleRankList(cid = rankCid) }.getOrDefault(emptyList())
                            }
                            else -> {
                                runCatching {
                                    biliApi.getArticleRecommends(
                                        cid = topic.biliCid,
                                        page = safePage + 1,
                                        pageSize = 25,
                                        sort = if (primarySort == 2) 0 else 2,
                                    )
                                }.getOrDefault(emptyList())
                            }
                        }
                    }.orEmpty()
                }

                val searchOrders = listOf("pubdate", "totalrank", "click", "attention")
                val searchPageNum = ((safePage + waveIdx - 1) % 35) + 1
                val searchDeferreds = rotatedQueries.mapIndexed { idx, (q, boost) ->
                    async {
                        val order = if (waveIdx >= 1) "pubdate" else searchOrders[(safePage + idx) % searchOrders.size]
                        val list = withTimeoutOrNull(5_500L) {
                            runCatching {
                                biliApi.searchArticles(
                                    keyword = q,
                                    page = searchPageNum,
                                    order = order,
                                    categoryId = if (topic == ArticleTopicTab.DAILY) 3 else if (topic == ArticleTopicTab.GAME || topic == ArticleTopicTab.GAME_ZONE) 1 else 0,
                                )
                            }.getOrDefault(emptyList())
                        }.orEmpty()
                        list to boost
                    }
                }

                val combined = ArrayList<RecommendationEngine.RankableCandidate<BiliArticleItem>>()
                recDeferred.await().filter { passesUserFilters(it) }.forEach {
                    combined += toRankable(it, 0.06 * RecommendationConfig.CHANNEL_PERSONALIZED)
                }
                extraChannelDeferred.await().filter { passesUserFilters(it) }.forEach {
                    combined += toRankable(it, 0.05 * RecommendationConfig.CHANNEL_RECENT_FRESH)
                }
                searchDeferreds.forEach { def ->
                    val (items, boost) = def.await()
                    items.filter { passesUserFilters(it) && (topic == ArticleTopicTab.ALL || ArticleRelevance.score(topic, it) > 0) }.forEach {
                        combined += toRankable(it, boost)
                    }
                }
                combined
            }

        // Bounded multi-wave recall (NEVER backfills seen/blocked posts just to pad targetCount!)
        val accumulated = ArrayList<RecommendationEngine.RankableCandidate<BiliArticleItem>>()
        var rankedFresh = emptyList<BiliArticleItem>()
        val maxWaves = if (isBackgroundPrefetch) 2 else RecommendationConfig.MAX_FALLBACK_WAVES

        for (wave in 0 until maxWaves) {
            if (wave > 0 && biliApi.isRiskControlActive()) break
            accumulated += recallColumnWave(page + wave * 2, wave)
            rankedFresh = recommendationEngine.rankAndDiversify(
                candidates = accumulated,
                targetCount = targetCount,
                isComprehensiveHome = (topic == ArticleTopicTab.ALL),
                extraBlockedIds = extraBlockedIdStrings,
            )
            if (rankedFresh.size >= targetCount) break
        }

        // Extra deep-page + rank-list rescue wave when normal waves got empty or all-seen
        if (rankedFresh.isEmpty() && !isBackgroundPrefetch && !biliApi.isRiskControlActive()) {
            val rescueItems = coroutineScope {
                val randomDeepPage = (5..24).random()
                val d1 = async {
                    withTimeoutOrNull(5_500L) {
                        runCatching {
                            biliApi.getArticleRecommends(cid = topic.biliCid, page = randomDeepPage, pageSize = 30, sort = 2)
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                }
                val d2 = async {
                    withTimeoutOrNull(5_500L) {
                        runCatching {
                            biliApi.getArticleRankList(cid = topic.biliCid.coerceAtLeast(0))
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                }
                val d3 = async {
                    withTimeoutOrNull(5_500L) {
                        runCatching {
                            biliApi.getArticleRecommends(cid = topic.biliCid, page = (1..12).random(), pageSize = 30, sort = 1)
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                }
                (d1.await() + d2.await() + d3.await())
                    .filter { passesUserFilters(it) }
                    .map { toRankable(it, 0.04) }
            }
            if (rescueItems.isNotEmpty()) {
                accumulated += rescueItems
                rankedFresh = recommendationEngine.rankAndDiversify(
                    candidates = accumulated,
                    targetCount = targetCount,
                    isComprehensiveHome = (topic == ArticleTopicTab.ALL),
                    extraBlockedIds = extraBlockedIdStrings,
                )
            }
        }

        // Anti-blank safeguard ONLY on initial load / pull-to-refresh (!isAppend):
        // if Bilibili DID return valid articles but every single one fell inside the 3-day exposure window,
        // gracefully surface the oldest-seen non-disliked articles so the user NEVER stares at a dead empty screen!
        var usedCooldownRelaxation = false
        if (rankedFresh.isEmpty() && !isAppend && !isBackgroundPrefetch && accumulated.isNotEmpty()) {
            val relaxed = accumulated
                .asSequence()
                .map { it.item }
                .distinctBy { it.canonicalRecId }
                .filter { art ->
                    art.canonicalRecId !in extraBlockedIdStrings &&
                        !recommendationEngine.isPermanentlyDisliked(RecContentType.ARTICLE, art.canonicalRecId, art.secondaryRecId)
                }
                .sortedBy { art ->
                    recommendationEngine.getLastExposedAtMs(RecContentType.ARTICLE, art.canonicalRecId, art.secondaryRecId)
                }
                .take(targetCount)
                .toList()
            if (relaxed.isNotEmpty()) {
                rankedFresh = relaxed
                usedCooldownRelaxation = true
            }
        }

        if (rankedFresh.isEmpty()) {
            return@coroutineScope ArticleCurationResult(
                articles = emptyList(),
                summaryHint = when {
                    isAppend -> ""
                    biliApi.isRiskControlActive() -> "请求暂时受限，请稍后重试"
                    accumulated.isEmpty() -> "暂未获取到图文，请稍后重试"
                    else -> "暂时没有更多全新图文内容，稍后再来看看"
                },
                usedAi = false,
                hasMore = false,
            )
        }

        var finalArticles = rankedFresh.map { item ->
            item.copy(
                aiTag = item.aiTag.ifBlank { item.categoryName.ifBlank { topic.label } },
                aiReason = item.aiReason.ifBlank { buildLocalArticleReason(item) },
            )
        }
        var usedAi = false
        var summaryHint = if (isGuestMode) {
            "游客探索模式 · 已为你精选 ${finalArticles.size} 篇全新图文"
        } else {
            "已为你精选 ${finalArticles.size} 篇全新 B 站高质图文"
        }

        // Optional lightweight DeepSeek curation enhancement (strictly throttled, never runs on routine refresh or prefetch!)
        val nowMs = System.currentTimeMillis()
        val optionalAiAllowed = allowOptionalAi &&
            !isBackgroundPrefetch &&
            !isGuestMode &&
            deepSeek.isConfigured() &&
            finalArticles.size >= 8 &&
            (nowMs - lastArticleAiEnhanceMs >= RecommendationConfig.OPTIONAL_AI_COOLDOWN_MS)

        if (optionalAiAllowed) {
            lastArticleAiEnhanceMs = nowMs
            val candidateLines = finalArticles.take(18).mapIndexed { idx, a ->
                val imgFlag = if (a.imageUrls.size >= 3) "多图" else if (a.coverUrl.isNotBlank()) "有图" else "纯文"
                "${idx + 1}. id=${a.id} | [${a.categoryName.ifBlank { "专栏" }}][$imgFlag] ${a.title.take(42)}"
            }.joinToString("\n")
            val systemPrompt = """
你是 B 站图文专栏编辑。请为下方已筛选好的候选图文生成精简看点标签，优先主题相关、有实际参考价值的内容，避免营销与标题党。只能选择已有 id，不得编造或重复。
严格输出极简 JSON：{"h":"10~18字导语","p":[[id,"2~4字标签"]]}
            """.trimIndent()
            val aiObj = withTimeoutOrNull(3_200L) {
                runCatching {
                    deepSeek.chatJson(systemPrompt, "栏目：${topic.label}\n$candidateLines", maxTokens = 280)
                }.getOrNull()
            }
            if (aiObj != null) {
                val byId = finalArticles.associateBy { it.id }
                val (hintText, aiPicks) = parseCompactAiPicks(aiObj, byId, topic.label)
                if (aiPicks.isNotEmpty()) {
                    val pickedIds = aiPicks.map { it.id }.toHashSet()
                    val tagged = aiPicks.associateBy { it.id }
                    finalArticles = finalArticles.map { tagged[it.id] ?: it }
                    if (hintText.isNotBlank()) summaryHint = hintText
                    usedAi = true
                }
            }
        }

        // Foreground delivery marks State 2 (dispatched in this session), NOT persistent exposure!
        if (!isBackgroundPrefetch && markSessionDispatch) {
            recommendationEngine.markDispatchedBatch(
                RecContentType.ARTICLE,
                finalArticles.map { it.canonicalRecId to it.secondaryRecId },
            )
        }

        ArticleCurationResult(
            articles = finalArticles,
            summaryHint = summaryHint,
            usedAi = usedAi,
            hasMore = finalArticles.size >= (targetCount / 3).coerceAtLeast(3),
        )
    }

    /**
     * Deduplicates candidates by ID + normalized title fingerprint (catches near-duplicate reposts)
     * and enforces an author diversity cap so no single UP author floods a batch.
     */
    private fun deduplicateAndDiversify(
        items: List<BiliArticleItem>,
        maxPerAuthor: Int = 2,
    ): List<BiliArticleItem> {
        val seenIds = HashSet<Long>()
        val seenTitleKeys = HashSet<String>()
        val authorCounts = HashMap<String, Int>()
        val result = ArrayList<BiliArticleItem>(items.size)
        for (item in items) {
            if (!seenIds.add(item.id)) continue
            val titleKey = normalizeTitleForDedup(item.title)
            if (titleKey.length >= 6 && !seenTitleKeys.add(titleKey)) continue
            val authorKey = item.authorMid.takeIf { it > 0L }?.toString() ?: item.authorName.lowercase()
            val curCount = authorCounts[authorKey] ?: 0
            if (curCount >= maxPerAuthor) continue
            authorCounts[authorKey] = curCount + 1
            result += item
        }
        return result
    }

    private fun normalizeTitleForDedup(title: String): String {
        return title.lowercase()
            .replace(Regex("[\\s\\p{Punct}【】（）()《》“”‘’！!？?，,。.—\\-~·]"), "")
            .take(18)
    }

    private fun padToTargetCount(
        aiPicks: List<BiliArticleItem>,
        rankedPool: List<BiliArticleItem>,
        targetCount: Int,
        fallbackTag: String,
    ): List<BiliArticleItem> {
        if (aiPicks.size >= targetCount) return aiPicks.take(targetCount)
        val usedIds = aiPicks.map { it.id }.toHashSet()
        val extra = rankedPool
            .asSequence()
            .filterNot { it.id in usedIds }
            .take(targetCount - aiPicks.size)
            .map { item ->
                item.copy(
                    aiTag = item.aiTag.ifBlank { item.categoryName.ifBlank { fallbackTag } },
                    aiReason = item.aiReason.ifBlank { buildLocalArticleReason(item) },
                )
            }
            .toList()
        return aiPicks + extra
    }

    /**
     * DeepSeek-powered Bilibili Graphic Column Search with infinite pagination & anti-duplicate filtering.
     */
    suspend fun aiSearchBiliArticles(
        query: String,
        page: Int = 1,
        excludeIds: Set<Long> = emptySet(),
        targetCount: Int = 15,
    ): ArticleCurationResult = coroutineScope {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) {
            return@coroutineScope ArticleCurationResult(
                articles = emptyList(),
                summaryHint = "",
                usedAi = false,
                hasMore = false,
            )
        }

        val safePage = page.coerceAtLeast(1)
        var usedAi = false
        var aiIntro = ""

        // Launch primary Bilibili search IN PARALLEL with DeepSeek query expansion (eliminates sequential LLM wait!)
        val primarySearchDeferred = async {
            withTimeoutOrNull(7000L) {
                runCatching {
                    biliApi.searchArticles(keyword = cleanQuery, page = safePage, order = "totalrank")
                }.getOrDefault(emptyList())
            }.orEmpty()
        }
        val expandedQueriesDeferred = if (safePage == 1 && deepSeek.isConfigured()) {
            async {
                val expandPrompt = """
你是 B 站图文专栏检索专家。把用户搜索词提炼为 2 个最适合 B 站专栏检索的精准中文关键词（2~10字）。
严格返回 JSON：{"q":["词1","词2"],"i":"10~18字检索意图"}
                """.trimIndent()
                withTimeoutOrNull(2200L) {
                    runCatching {
                        deepSeek.chatJson(expandPrompt, "用户想看：$cleanQuery", maxTokens = 120)
                    }.getOrNull()
                }
            }
        } else {
            null
        }

        val expandObj = expandedQueriesDeferred?.await()
        val extraQueries = if (expandObj != null) {
            val arr = expandObj["q"].asArr() ?: expandObj["queries"].asArr() ?: emptyList()
            aiIntro = expandObj.str("i").ifBlank { expandObj.str("intent") }.trim()
            val list = arr.mapNotNull { it.asPrim()?.contentOrNull?.trim() }
                .filter { it.isNotBlank() && !it.equals(cleanQuery, ignoreCase = true) }
                .distinct()
                .take(2)
            if (list.isNotEmpty()) usedAi = true
            list
        } else {
            emptyList()
        }

        val extraSearchDeferreds = extraQueries.mapIndexed { idx, kw ->
            async {
                withTimeoutOrNull(5500L) {
                    runCatching {
                        biliApi.searchArticles(
                            keyword = kw,
                            page = safePage,
                            order = if ((safePage + idx) % 2 == 1) "click" else "pubdate",
                        )
                    }.getOrDefault(emptyList())
                }.orEmpty()
            }
        }

        val fetched = (primarySearchDeferred.await() + extraSearchDeferreds.awaitAll().flatten())
            .filterNot { isLowQualityArticle(it) || it.id in excludeIds }

        val deduped = deduplicateAndDiversify(fetched, maxPerAuthor = 3)

        if (deduped.isEmpty()) {
            return@coroutineScope ArticleCurationResult(
                articles = emptyList(),
                summaryHint = if (safePage > 1) "" else "未在 B 站专栏找到「$cleanQuery」相关图文，换个关键词试试吧",
                usedAi = usedAi,
                hasMore = false,
            )
        }

        val candidates = deduped
            .sortedByDescending { scoreArticleLocally(it, ArticleTopicTab.ALL) }
            .take(26)

        if (safePage > 1 || !deepSeek.isConfigured()) {
            val plain = candidates.take(targetCount).map { item ->
                item.copy(
                    aiTag = item.categoryName.ifBlank { "专栏" },
                    aiReason = buildLocalArticleReason(item),
                )
            }
            return@coroutineScope ArticleCurationResult(
                articles = plain,
                summaryHint = if (safePage == 1) "找到 ${plain.size} 篇与「$cleanQuery」相关的 B 站图文专栏" else "",
                usedAi = false,
                hasMore = plain.size >= 8,
            )
        }

        val candidateLines = candidates.mapIndexed { idx, a ->
            val imgFlag = if (a.imageUrls.size >= 3) "多图" else if (a.coverUrl.isNotBlank()) "有图" else "纯文"
            "${idx + 1}. id=${a.id} | [${a.categoryName.ifBlank { "专栏" }}][$imgFlag] ${a.title} | UP:${a.authorName} | 阅:${a.viewCount} 赞:${a.likeCount} | 摘要:${a.summary.take(64)}"
        }.joinToString("\n")

        val rerankPrompt = """
你是 B 站图文专栏智能检索引擎。从候选中挑出最契合用户搜索、图文质量最高的 10~15 篇按相关度排序。
要求：只能选候选已有 id，不能编造。严格输出极简 JSON：
{"h":"10~20字导语","p":[[id,"2~4字标签"],[id,"2~4字标签"]]}
        """.trimIndent()

        val rerankObj = withTimeoutOrNull(3600L) {
            runCatching {
                deepSeek.chatJson(
                    rerankPrompt,
                    "用户搜索：$cleanQuery\n候选专栏：\n$candidateLines",
                    maxTokens = 300,
                )
            }.getOrNull()
        }

        if (rerankObj != null) {
            val byId = candidates.associateBy { it.id }
            val (hintText, picks) = parseCompactAiPicks(rerankObj, byId, "精选")
            if (picks.isNotEmpty()) {
                val hint = hintText.ifBlank { aiIntro.ifBlank { "DeepSeek 为你精选了 ${picks.size} 篇「$cleanQuery」高质专栏" } }
                return@coroutineScope ArticleCurationResult(
                    articles = picks,
                    summaryHint = hint,
                    usedAi = true,
                )
            }
        }

        val fallback = candidates.take(15).map { item ->
            item.copy(
                aiTag = item.categoryName.ifBlank { "专栏" },
                aiReason = buildLocalArticleReason(item),
            )
        }
        ArticleCurationResult(
            articles = fallback,
            summaryHint = aiIntro.ifBlank { "已为你检索到 ${fallback.size} 篇「$cleanQuery」相关专栏" },
            usedAi = usedAi,
        )
    }

    /**
     * Generates a concise, natural, curiosity-sparking related search query (4~14 chars)
     * for the bottom "相关搜索·xxx" bar of a Bilibili graphic column.
     * Returns null when DeepSeek is not configured or fails, allowing instant local fallback.
     */
    suspend fun suggestRelatedArticleSearch(
        title: String,
        excerpt: String,
        categoryName: String,
    ): String? {
        if (!deepSeek.isConfigured()) return null
        val prompt = """
你是社区内容推荐专家。请根据这篇 B 站图文专栏的标题和摘录，提炼 1 个读者看完这篇帖子后最想继续搜索的「相关搜索词」（4~14个字，自然精炼，类似「GPW5与GPW3对比」「龙舌兰与威士忌混喝」「阿戈尔最优摆法」，不要带书名号、引号或「相关搜索」前缀）。
严格输出 JSON：{"query":"相关搜索词"}
        """.trimIndent()
        val userText = buildString {
            appendLine("分类：${categoryName.ifBlank { "专栏" }}")
            appendLine("标题：$title")
            if (excerpt.isNotBlank()) appendLine("摘录：${excerpt.take(260)}")
        }
        return runCatching {
            val obj = deepSeek.chatJson(prompt, userText, maxTokens = 96)
            obj.str("query")
                .trim()
                .removePrefix("相关搜索")
                .removePrefix("·")
                .removePrefix("：")
                .removePrefix(":")
                .trim('"', '“', '”', '《', '》', ' ')
                .take(16)
                .takeIf { it.length >= 2 }
        }.getOrNull()
    }

    private fun isLowQualityArticle(item: BiliArticleItem): Boolean {
        val title = item.title.trim()
        if (title.length < 4) return true
        val lower = title.lowercase()
        val spamKeywords = listOf(
            "抽奖", "中奖名单", "开奖公示", "刷课", "代写", "招兼职", "免费领", "加vx", "加微信", "公众号",
            "淘宝优惠券", "拼多多助力", "网赚", "刷单", "外挂", "破解版下载",
        )
        if (spamKeywords.any { lower.contains(it) }) return true
        return false
    }

    private fun scoreArticleLocally(
        item: BiliArticleItem,
        topic: ArticleTopicTab,
        feedback: ArticleFeedbackProfile = ArticleFeedbackProfile(),
    ): Int {
        var score = 0
        if (feedback.hasAnyPreference) {
            val hay = "${item.title} ${item.summary} ${item.categoryName} ${item.aiTag}".lowercase()
            if (feedback.likedAuthors.any { it.equals(item.authorName, ignoreCase = true) }) score += 42
            if (feedback.likedTags.any { hay.contains(it.lowercase()) }) score += 30
            if (feedback.dislikedTags.any { hay.contains(it.lowercase()) }) score -= 48
            if (feedback.dislikedAuthors.any { it.equals(item.authorName, ignoreCase = true) }) score -= 90
        }
        if (item.imageUrls.size >= 3) score += 45
        else if (item.coverUrl.isNotBlank()) score += 28
        if (item.summary.length >= 24) score += 18
        if (item.title.length in 8..38) score += 12
        score += when {
            item.likeCount >= 2000L -> 35
            item.likeCount >= 500L -> 24
            item.likeCount >= 100L -> 14
            item.likeCount >= 20L -> 6
            else -> 0
        }
        score += when {
            item.viewCount >= 50_000L -> 25
            item.viewCount >= 10_000L -> 16
            item.viewCount >= 2_000L -> 8
            else -> 0
        }
        if (topic != ArticleTopicTab.ALL) {
            val cat = (item.categoryName + " " + item.title + " " + item.summary).lowercase()
            when (topic) {
                ArticleTopicTab.OTHER -> Unit
                ArticleTopicTab.DAILY -> {
                    val dailySignals = listOf(
                        "日常", "生活", "校园", "吐槽", "分享", "记录", "美食", "萌宠", "猫", "狗",
                        "旅行", "游记", "打工", "宿舍", "大学", "随拍", "摄影", "经历", "趣事", "朋友", "家里",
                    )
                    if (dailySignals.any { cat.contains(it) }) score += 32
                    // Heybox-style daily posts thrive on lively comment discussion & real photos
                    if (item.replyCount >= 30L) score += 22 else if (item.replyCount >= 10L) score += 12
                    if (item.imageUrls.size >= 2) score += 14
                    val dryNewsPenalty = listOf("财报", "融资", "公告", "官方通知", "版本更新日志")
                    if (dryNewsPenalty.any { cat.contains(it) }) score -= 24
                }
                ArticleTopicTab.GAME -> {
                    val guideSignals = listOf("攻略", "一图流", "保姆级", "教程", "配队", "配装", "打法", "全收集", "路线", "机制", "技巧")
                    if (guideSignals.any { cat.contains(it) }) score += 34
                    if (cat.contains("游戏") || item.categoryName.contains("游戏")) score += 14
                }
                ArticleTopicTab.GAME_ZONE -> {
                    val zoneSignals = listOf(
                        "steam", "独立游戏", "评测", "主机", "switch", "ps5", "任天堂", "单机", "剧情",
                        "世界观", "体验", "安利", "盘点", "杂谈", "新游", "大作", "游戏", "方舟", "原神", "鸣潮", "崩铁", "黑神话",
                    )
                    if (zoneSignals.any { cat.contains(it) }) score += 32
                    if (item.replyCount >= 20L) score += 16
                    // Gently de-duplicate dry pure-walkthrough guides so 游戏专区 stays distinct from 游戏攻略
                    val pureGuideSignals = listOf("一图流", "保姆级攻略", "配队表", "全收集路线", "作业抄")
                    if (pureGuideSignals.any { cat.contains(it) }) score -= 18
                }
                ArticleTopicTab.ACG -> {
                    val hit = listOf("动画", "番", "漫画", "轻小说", "二次元", "声优", "漫评")
                    if (hit.any { cat.contains(it) }) score += 26
                }
                ArticleTopicTab.TECH -> {
                    val hit = listOf("科技", "数码", "ai", "手机", "电脑", "软件", "开源", "芯片", "评测")
                    if (hit.any { cat.contains(it) }) score += 26
                }
                ArticleTopicTab.MOVIES -> {
                    val hit = listOf("电影", "影视", "影评", "剧", "纪录片", "导演", "佳片", "豆瓣")
                    if (hit.any { cat.contains(it) }) score += 28
                }
                ArticleTopicTab.FOOD -> {
                    val hit = listOf("美食", "探店", "吃", "食谱", "做饭", "甜品", "火锅", "咖啡", "奶茶", "餐厅")
                    if (hit.any { cat.contains(it) }) score += 28
                }
                ArticleTopicTab.PETS -> {
                    val hit = listOf("猫", "狗", "萌宠", "宠物", "喵", "汪", "修勾", "小猫", "养宠")
                    if (hit.any { cat.contains(it) }) score += 30
                }
                ArticleTopicTab.HISTORY -> {
                    val hit = listOf("历史", "人文", "考古", "文物", "朝代", "博物馆", "科普", "古代", "世界史")
                    if (hit.any { cat.contains(it) }) score += 28
                }
                ArticleTopicTab.PHOTOGRAPHY -> {
                    val hit = listOf("摄影", "相机", "镜头", "胶片", "扫街", "调色", "风光", "照片", "构图")
                    if (hit.any { cat.contains(it) }) score += 28
                }
                ArticleTopicTab.ILLUSTRATION -> {
                    val hit = listOf("画师", "插画", "二创", "绘画", "oc", "板绘", "同人", "约稿", "厚涂")
                    if (hit.any { cat.contains(it) }) score += 28
                }
                ArticleTopicTab.NOVEL -> {
                    val hit = listOf("小说", "轻小说", "短篇", "书单", "读书", "文学", "同人文", "故事")
                    if (hit.any { cat.contains(it) }) score += 28
                }
                ArticleTopicTab.STUDY -> {
                    val hit = listOf("笔记", "学习", "英语", "效率", "方法", "总结", "教程", "考研", "考试", "技巧")
                    if (hit.any { cat.contains(it) }) score += 28
                }
                ArticleTopicTab.AUTO_SPORTS -> {
                    val hit = listOf("汽车", "车评", "试驾", "新能源", "健身", "增肌", "跑步", "骑行", "运动", "篮球", "足球")
                    if (hit.any { cat.contains(it) }) score += 28
                }
                ArticleTopicTab.DYNAMICS -> {
                    if (item.imageUrls.isNotEmpty()) score += 24
                    if (item.replyCount >= 10L) score += 16
                    if (item.isOriginal) score += 12
                }
                ArticleTopicTab.ALL -> Unit
            }
        }
        return score
    }

    // =========================================================================
    // DeepSeek Video Intelligence — Starter Questions & Multi-Turn Video Q&A
    // =========================================================================

    /**
     * Generates 3 sharp, content-specific starter questions for the video AI sheet
     * (like YouTube Ask AI), grounded in the video's real transcript/chapters/title.
     */
    suspend fun generateVideoStarterQuestions(ctx: BiliVideoAiContext): List<String> {
        val fallback = buildFallbackVideoQuestions(ctx)
        if (!deepSeek.isConfigured()) return fallback

        val sysPrompt = """
你是 B 站视频智能助手。请根据下方视频的真实信息，生成 3 个观众最想立刻追问的具体、有吸引力的简短中文问题（每个 8~18 字，以问号结尾，直击视频核心内容，不要空泛）。
严格输出 JSON：{"q":["问题1？","问题2？","问题3？"]}
        """.trimIndent()
        val compactInfo = ctx.buildPromptContext().take(2400)
        val obj = withTimeoutOrNull(6_500L) {
            runCatching { deepSeek.chatJson(sysPrompt, compactInfo, maxTokens = 260) }.getOrNull()
        } ?: return fallback

        val parsed = obj["q"].asArr().orEmpty()
            .mapNotNull { it.asPrim()?.contentOrNull?.trim()?.takeIf { q -> q.length in 5..30 } }
            .distinct()
            .take(3)
        return if (parsed.size >= 3) parsed else (parsed + fallback).distinct().take(3)
    }

    private fun buildFallbackVideoQuestions(ctx: BiliVideoAiContext): List<String> {
        val out = mutableListOf<String>()
        ctx.chapters.take(2).forEach { ch ->
            val clean = ch.title.trim().take(14)
            if (clean.length >= 3) out += "「$clean」这部分讲了什么？"
        }
        val defaults = listOf(
            "这个视频的核心观点和结论是什么？",
            "视频里提到了哪些关键细节或案例？",
            "这个视频最值得关注的核心看点是什么？",
        )
        return (out + defaults).distinct().take(3)
    }

    /**
     * Multi-turn DeepSeek video Q&A grounded in real Bilibili subtitles, official chapters/summary,
     * description, sampled danmaku, and top comments.
     * Routes directly to the user-selected DeepSeek model (`V4-flash` / `V4-pro` / `R1` / `V3`)
     * and thinking depth (`LOW` / `MEDIUM` / `HIGH`) without inserting inline timestamp jumps.
     */
    suspend fun askAboutVideo(
        ctx: BiliVideoAiContext,
        history: List<VideoAiChatMessage>,
        question: String,
        isSummaryRequest: Boolean = false,
        model: DeepSeekModel = DeepSeekModel.V4_FLASH,
        thinkingDepth: VideoAiThinkingDepth = VideoAiThinkingDepth.MEDIUM,
    ): String {
        val promptCtx = ctx.buildPromptContext()
        val sysPrompt = buildString {
            appendLine("你是 MikuMiku 内置的 DeepSeek 视频智能分析助手。用户正在观看 B 站视频，并向你提问。")
            appendLine("核心原则：")
            appendLine("1. 严格基于下方提供的视频真实资料（标题、简介、官方概要、章节、字幕逐字稿、弹幕、热评）准确作答，不得编造视频里没有出现过的细节；如果资料中未提及某点，请坦诚说明。")
            appendLine("2. 语言自然、清晰、有条理，适合手机小屏阅读。避免输出冗长复杂的 Markdown 表格或多余符号。")
            appendLine("3. 不要在正文、要点或结论中插入任何 [MM:SS]、(MM:SS)、【MM:SS】 等时间戳或时间跳转标记，直接输出干净连贯的纯文字分析内容。")
            when (thinkingDepth) {
                VideoAiThinkingDepth.LOW -> {
                    appendLine("4. 【当前思考深度：低】请用最精炼、直击重点的表达作答，控制在 3~4 条简短要点内，快速给出明确结论。")
                }
                VideoAiThinkingDepth.MEDIUM -> {
                    appendLine("4. 【当前思考深度：中】保持结构清晰、信息准确且篇幅适中，兼顾核心观点、关键论据与代表性细节。")
                }
                VideoAiThinkingDepth.HIGH -> {
                    appendLine("4. 【当前思考深度：高】请进行深入、系统的逻辑拆解：不仅提炼表层结论，还要结合字幕上下文、关键数据/案例、弹幕与评论区观点，剖析背后逻辑、隐含细节与值得延伸思考的角度。")
                }
            }
            if (isSummaryRequest) {
                appendLine("5. 本次为「总结视频」请求，请按如下清晰结构输出（全文不附带时间戳）：")
                appendLine("   • 核心结论（2~3 句话提炼全片精华）")
                appendLine("   • 内容要点（3~6 条精炼概括，条理清晰）")
                appendLine("   • 一句话看点 / 适合人群")
            }
            appendLine()
            appendLine("=== 以下是本视频的真实上下文资料 ===")
            append(promptCtx)
        }

        val turns = mutableListOf<Pair<String, String>>()
        // Keep last 8 non-error messages for multi-turn conversational memory
        history.filterNot { it.isError }.takeLast(8).forEach { msg ->
            turns += (if (msg.isUser) "user" else "assistant") to msg.text
        }
        turns += "user" to question

        val rawReply = deepSeek.chatConversation(
            systemPrompt = sysPrompt,
            turns = turns,
            maxTokens = thinkingDepth.maxTokens,
            overrideModel = model,
            thinkingDepth = thinkingDepth,
            temperature = when (thinkingDepth) {
                VideoAiThinkingDepth.LOW -> 0.35
                VideoAiThinkingDepth.MEDIUM -> 0.45
                VideoAiThinkingDepth.HIGH -> 0.55
            },
        )
        return stripInlineTimestamps(
            rawReply
                .replace(Regex("""(?m)^#{1,4}\s*"""), "")
                .replace("**", "")
                .trim()
        )
    }

    /**
     * Strips any residual `[MM:SS]` / `【MM:SS】` / `(MM:SS)` inline time-jump markers that
     * the model might echo from raw transcript context so conclusions read cleanly.
     */
    private fun stripInlineTimestamps(text: String): String {
        val bracketedTimeRegex = Regex(
            """\s*(?:\[|【|\(|（)\s*\d{1,2}:\d{2}(?::\d{2})?(?:\s*[-~—至到]\s*\d{1,2}:\d{2}(?::\d{2})?)?\s*(?:\]|】|\)|）)\s*"""
        )
        return text
            .replace(bracketedTimeRegex, " ")
            .replace(Regex("""[ \t]{2,}"""), " ")
            .replace(Regex("""(?m)^\s*([•·\-*]\s*)[：:]\s*"""), "$1")
            .replace(Regex("""(?m)[ \t]+$"""), "")
            .trim()
    }

    private fun buildLocalArticleReason(item: BiliArticleItem): String {
        return when {
            item.likeCount >= 1000L && item.imageUrls.size >= 3 -> "高赞多图长文 · 社区口碑精选"
            item.likeCount >= 500L -> "社区热议高赞图文 · 值得一读"
            item.imageUrls.size >= 3 -> "图文并茂 · 精选多图专栏"
            item.viewCount >= 10_000L -> "高阅读人气专栏 · 推荐细品"
            else -> "B 站精选图文 · 沉浸阅读"
        }
    }

    /**
     * Uses configured DeepSeek (or any OpenAI-compatible AI provider configured in Settings)
     * to semantically filter and re-rank candidate videos against the active Algorithm Studio profile.
     *
     * P0 Fix: Explicitly rejected candidates (`decision == REJECT` with confidence >= 0.65) are
     * STRICTLY dropped and NEVER appended back via `remaining`!
     */
    suspend fun rerankVideosForAlgorithmCard(
        candidates: List<BiliVideoItem>,
        selectedCategories: Set<String>,
        profile: com.bilipure.music.core.recommendation.RecommendationProfile =
            com.bilipure.music.core.recommendation.RecommendationProfileStore.activeProfile.value,
    ): List<BiliVideoItem> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        if (!deepSeek.isConfigured() || candidates.size < 3) {
            return@withContext candidates
        }
        val effectiveProfile = if (selectedCategories.isNotEmpty() && profile.positiveVideoCategories().isEmpty()) {
            profile.copy(videoCategoryStrengths = selectedCategories.associateWith { 75 })
        } else {
            profile
        }
        val batch = aiRecommendationCalibrator.calibrateVideoBatch(candidates, effectiveProfile)
        if (batch.assessedById.isEmpty()) return@withContext candidates

        val kept = ArrayList<BiliVideoItem>()
        val demoted = ArrayList<BiliVideoItem>()
        val unevaluated = ArrayList<BiliVideoItem>()

        for (video in candidates) {
            if (video.bvid in batch.rejectedIds) {
                // Strictly dropped — NEVER re-append rejected clickbait / off-topic items!
                continue
            }
            val assess = batch.assessedById[video.bvid]
            if (assess == null) {
                unevaluated.add(video)
            } else {
                val tagged = if (assess.reason.isNotBlank()) {
                    video.copy(aiTag = "AI 校准 · ${assess.reason}")
                } else {
                    video
                }
                when (assess.decision) {
                    com.bilipure.music.core.recommendation.AiRecommendationCalibrator.AiDecision.KEEP -> kept.add(tagged)
                    com.bilipure.music.core.recommendation.AiRecommendationCalibrator.AiDecision.DEMOTE -> demoted.add(tagged)
                    com.bilipure.music.core.recommendation.AiRecommendationCalibrator.AiDecision.REJECT -> Unit
                }
            }
        }
        val sortedKept = kept.sortedByDescending { batch.assessedById[it.bvid]?.relevance ?: 0.5 }
        val sortedDemoted = demoted.sortedByDescending { batch.assessedById[it.bvid]?.relevance ?: 0.3 }
        (sortedKept + sortedDemoted + unevaluated).distinctBy { it.bvid }
    }

    companion object {
        const val COLUMN_PAGE_SIZE = RecommendationConfig.COLUMN_PAGE_SIZE
        const val COLUMN_RESERVOIR_TARGET = RecommendationConfig.COLUMN_RESERVOIR_TARGET
        const val VIDEO_PAGE_SIZE = RecommendationConfig.VIDEO_PAGE_SIZE
        const val VIDEO_RESERVOIR_TARGET = RecommendationConfig.VIDEO_RESERVOIR_TARGET
        const val SONY_MUSIC_CHINA_MID: Long = 486906719L
        const val UNIVERSAL_MUSIC_CHINA_MID: Long = 669334488L

        private val SONY_VAULT = OfficialLabelVault(
            pref = ExactVersionPref.SONY_MUSIC_CHINA,
            mid = SONY_MUSIC_CHINA_MID,
            officialName = "索尼音乐中国",
            shortName = "索尼",
            familyKeywords = listOf("索尼音乐", "sony music", "the first take"),
            matrixHint = "索尼音乐娱乐 / Sony Music / THE FIRST TAKE",
        )

        private val UNIVERSAL_VAULT = OfficialLabelVault(
            pref = ExactVersionPref.UNIVERSAL_MUSIC_CHINA,
            mid = UNIVERSAL_MUSIC_CHINA_MID,
            officialName = "环球音乐中国",
            shortName = "环球",
            familyKeywords = listOf("环球音乐", "universal music", "umg", "republic records", "宝丽金", "polygram", "interscope", "def jam", "capitol"),
            matrixHint = "Universal Music / UMG / 宝丽金 / Republic / Interscope / Def Jam",
        )
    }
}
