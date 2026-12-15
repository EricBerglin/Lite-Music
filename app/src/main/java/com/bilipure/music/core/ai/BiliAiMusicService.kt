package com.bilipure.music.core.ai

import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.network.asArr
import com.bilipure.music.core.network.asObj
import com.bilipure.music.core.network.asPrim
import com.bilipure.music.core.network.int
import com.bilipure.music.core.network.long
import com.bilipure.music.core.network.str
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
) {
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
     * Synchronously pops up to [count] (default 15) ready, DeepSeek-curated posts from the
     * 45-post background reservoir (0ms instant delivery!).
     * Caller should immediately invoke [ensureColumnReservoirFilled] to silently replenish back to 45.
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
        synchronized(reservoir) {
            if (reservoir.feedbackHash != fbHash) {
                reservoir.queue.clear()
                return null
            }
            if (System.currentTimeMillis() - reservoir.updatedAtMs > 15 * 60 * 1000L) {
                reservoir.queue.clear()
                return null
            }
            // Drop any hidden or already-on-screen items from the head
            val picked = ArrayList<BiliArticleItem>(count)
            val seenTitles = HashSet<String>()
            while (picked.size < count && reservoir.queue.isNotEmpty()) {
                val candidate = reservoir.queue.removeFirst()
                if (candidate.id in activeFeedIds || candidate.id in hiddenIds) continue
                val tKey = normalizeTitleForDedup(candidate.title)
                if (tKey.length >= 6 && !seenTitles.add(tKey)) continue
                picked += candidate
            }
            if (picked.size < (count / 2).coerceAtLeast(6)) {
                // Too few left to deliver a full batch; put back and let live fetch + refill handle it
                for (i in picked.lastIndex downTo 0) {
                    reservoir.queue.addFirst(picked[i])
                }
                return null
            }
            val deliveredPage = (reservoir.nextRecallPage - 1).coerceAtLeast(1)
            return deliveredPage to ArticleCurationResult(
                articles = picked,
                summaryHint = reservoir.summaryHint.ifBlank {
                    if (reservoir.usedAi) "DeepSeek 已为你精选 ${picked.size} 篇全新高质图文"
                    else "已为你整理 ${picked.size} 篇全新 B 站高质图文"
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
     * Pops a ready 15-post batch immediately; if the splash/background refiller is currently mid-flight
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
    // Little TV (小电视) — 15-Video Rolling Reservoir & Curation Engine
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
            if (System.currentTimeMillis() - reservoir.updatedAtMs > 12 * 60 * 1000L) {
                reservoir.queue.clear()
                return null
            }
            val picked = ArrayList<BiliVideoItem>(count)
            val seenTitles = HashSet<String>()
            while (picked.size < count && reservoir.queue.isNotEmpty()) {
                val item = reservoir.queue.removeFirst()
                if (item.bvid in activeBvids) continue
                val tKey = normalizeTitleForDedup(item.title)
                if (tKey.length >= 6 && !seenTitles.add(tKey)) continue
                picked += item
            }
            if (picked.size < (count / 2).coerceAtLeast(5)) {
                for (i in picked.lastIndex downTo 0) {
                    reservoir.queue.addFirst(picked[i])
                }
                return null
            }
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
                var rounds = 0
                while (rounds < 2) {
                    if (biliApi.isRiskControlActive()) break
                    val (sizeNow, pageToFetch, queuedBvids, queuedTitles) = synchronized(reservoir) {
                        val bvids = reservoir.queue.map { it.bvid }.toSet()
                        val titles = reservoir.queue.map { normalizeTitleForDedup(it.title) }.filter { it.length >= 6 }.toSet()
                        Quad4(reservoir.queue.size, reservoir.nextRecallPage, bvids, titles)
                    }
                    if (sizeNow >= targetPoolSize) break
                    if (rounds > 0) {
                        delay(2_200L)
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
                                targetCount = targetPoolSize - sizeNow,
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
                            val tKey = normalizeTitleForDedup(v.title)
                            if (tKey.length >= 6 && !existingTitles.add(tKey)) continue
                            reservoir.queue.addLast(v)
                            added++
                        }
                        reservoir.nextRecallPage = if (pageToFetch >= 20) 1 else pageToFetch + 1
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
     * Same multi-channel recall + strict anti-duplicate + DeepSeek compact curation (or guest random mode)
     * as the article column engine, tuned for the 4 Little TV tabs (`主页 / 二次元 / 学习 / 初音未来`)
     * with a lightweight 15-video pool.
     */
    suspend fun curateLittleTvVideos(
        tab: LittleTvTab,
        page: Int = 1,
        excludeBvids: Set<String> = emptySet(),
        activeBvids: Set<String> = emptySet(),
        targetCount: Int = VIDEO_PAGE_SIZE,
        isBackgroundPrefetch: Boolean = false,
    ): VideoCurationResult = coroutineScope {
        val isGuestRandom = !biliApi.isBiliLoggedIn()
        val safePage = if (isGuestRandom) (1..10).random() else page.coerceAtLeast(1)
        val softExclude = excludeBvids + activeBvids

        fun deduplicateVideos(list: List<BiliVideoItem>, maxPerAuthor: Int = 2): List<BiliVideoItem> {
            val seenBv = HashSet<String>()
            val seenTitle = HashSet<String>()
            val authorCounts = HashMap<String, Int>()
            val out = ArrayList<BiliVideoItem>(list.size)
            for (v in list) {
                if (v.bvid.isBlank() || v.coverUrl.isBlank()) continue
                if (v.durationSec in 1..15) continue // Skip ultra-short ad clips
                if (!seenBv.add(v.bvid)) continue
                val tKey = normalizeTitleForDedup(v.title)
                if (tKey.length >= 6 && !seenTitle.add(tKey)) continue
                val aKey = v.authorMid.takeIf { it > 0L }?.toString() ?: v.authorName.lowercase()
                val cur = authorCounts[aKey] ?: 0
                if (cur >= maxPerAuthor) continue
                authorCounts[aKey] = cur + 1
                out += v
            }
            return out
        }

        val primaryDef = async {
            withTimeoutOrNull(4500L) {
                runCatching {
                    when (tab) {
                        LittleTvTab.HOME -> biliApi.getVideoHomeFeed(page = safePage)
                        LittleTvTab.ACG -> biliApi.getVideoRegionFeed(regionRid = 1, page = safePage)
                        LittleTvTab.STUDY -> biliApi.getVideoRegionFeed(regionRid = 36, page = safePage)
                        LittleTvTab.MIKU -> {
                            val q = if (isGuestRandom) tab.seedQueries.random()
                            else tab.seedQueries[(safePage - 1) % tab.seedQueries.size]
                            val orders = listOf("totalrank", "click", "pubdate", "stow")
                            biliApi.searchVideos(
                                keyword = q,
                                page = ((safePage - 1) % 10) + 1,
                                order = orders[safePage % orders.size],
                            )
                        }
                    }
                }.getOrDefault(emptyList())
            }.orEmpty()
        }

        val secondaryDef = async {
            withTimeoutOrNull(4500L) {
                runCatching {
                    val pool = tab.seedQueries
                    val pickedQuery = if (isGuestRandom) pool.random()
                    else pool[(safePage + 1) % pool.size]
                    val orders = listOf("totalrank", "click", "pubdate")
                    biliApi.searchVideos(
                        keyword = pickedQuery,
                        page = ((safePage - 1) % 8) + 1,
                        order = orders[(safePage + 1) % orders.size],
                    )
                }.getOrDefault(emptyList())
            }.orEmpty()
        }

        val rawPool = buildList {
            addAll(primaryDef.await())
            if (!isBackgroundPrefetch || size < targetCount + 4) {
                addAll(secondaryDef.await())
            }
        }

        var fresh = deduplicateVideos(rawPool.filterNot { it.bvid in softExclude })
        if (fresh.size < targetCount) {
            fresh = deduplicateVideos(fresh + rawPool.filterNot { it.bvid in activeBvids })
        }
        if (fresh.isEmpty()) {
            return@coroutineScope VideoCurationResult(
                videos = emptyList(),
                summaryHint = "暂时没有拉取到新的视频，下拉刷新试试",
                usedAi = false,
                hasMore = false,
            )
        }

        if (isGuestRandom) {
            val randomized = fresh.shuffled().take(targetCount)
            return@coroutineScope VideoCurationResult(
                videos = randomized,
                summaryHint = "游客随机推送 · 已为你挑选 ${randomized.size} 个 B 站视频",
                usedAi = false,
                hasMore = true,
            )
        }

        // Local quality ranking
        val ranked = fresh.sortedByDescending { v ->
            var s = 0L
            s += (v.viewCount / 2500L).coerceAtMost(80L)
            s += (v.likeCount / 200L).coerceAtMost(60L)
            if (v.durationSec in 90..3600) s += 25L
            if (v.authorAvatar.isNotBlank()) s += 10L
            s
        }.take(24)

        if (!deepSeek.isConfigured() || isBackgroundPrefetch) {
            val picked = ranked.take(targetCount)
            return@coroutineScope VideoCurationResult(
                videos = picked,
                summaryHint = "已为你精选 ${picked.size} 个「${tab.label}」视频",
                usedAi = false,
                hasMore = true,
            )
        }

        val candLines = ranked.mapIndexed { idx, v ->
            "${idx + 1}. bv=${v.bvid} | ${v.title.take(44)} | UP:${v.authorName} | 播:${v.viewCount} | 时长:${v.durationSec}s"
        }.joinToString("\n")
        val sysPrompt = """
你是「小电视」B 站视频精选主编。从候选中剔除低质水视频与重复题材，挑出恰好 $targetCount 个（不足则全选）最值得看的高质量视频并排序。
当前分区：${tab.label}。只能选择候选已有 bv，不得编造或重复。
严格输出极简 JSON：{"h":"10~18字导语","p":[["BV号","2~4字标签"]]}
        """.trimIndent()
        val aiObj = withTimeoutOrNull(3600L) {
            runCatching {
                deepSeek.chatJson(sysPrompt, "候选视频：\n$candLines", maxTokens = 280)
            }.getOrNull()
        }
        if (aiObj != null) {
            val byBv = ranked.associateBy { it.bvid }
            val picks = (aiObj["p"].asArr() ?: emptyList()).mapNotNull { el ->
                val tuple = el.asArr() ?: return@mapNotNull null
                val bv = tuple.getOrNull(0)?.asPrim()?.contentOrNull?.trim().orEmpty()
                val base = byBv[bv] ?: return@mapNotNull null
                val tag = tuple.getOrNull(1)?.asPrim()?.contentOrNull?.trim().orEmpty().take(8)
                base.copy(aiTag = tag)
            }.distinctBy { it.bvid }
            if (picks.isNotEmpty()) {
                val used = picks.map { it.bvid }.toHashSet()
                val finalList = (picks + ranked.filterNot { it.bvid in used }).take(targetCount)
                return@coroutineScope VideoCurationResult(
                    videos = finalList,
                    summaryHint = aiObj.str("h").ifBlank { "DeepSeek 已为你精选 ${finalList.size} 个视频" },
                    usedAi = true,
                    hasMore = true,
                )
            }
        }

        val fallback = ranked.take(targetCount)
        VideoCurationResult(
            videos = fallback,
            summaryHint = "已为你整理 ${fallback.size} 个「${tab.label}」视频",
            usedAi = false,
            hasMore = true,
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
            ArticleTopicTab.GAME_ZONE,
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
                val maxRounds = 7 // Fills 0 -> 90 (6x15) on cold launch, or 75 -> 90 in 1 round after pop
                while (rounds < maxRounds) {
                    if (biliApi.isRiskControlActive()) break
                    val (sizeNow, pageToFetch, offsetToFetch, queuedIds, queuedTitles) = synchronized(reservoir) {
                        if (reservoir.feedbackHash != fbHash) {
                            return@launch
                        }
                        val ids = reservoir.queue.map { it.id }.toSet()
                        val titles = reservoir.queue.map { normalizeTitleForDedup(it.title) }.filter { it.length >= 6 }.toSet()
                        Tuple5(reservoir.queue.size, reservoir.nextRecallPage, reservoir.nextDynamicOffset, ids, titles)
                    }
                    if (sizeNow >= targetPoolSize) break

                    // Two-speed adaptive anti-risk-control pacing:
                    // - < 30 posts in pool: fast warm (0ms for first batch during splash, 500ms for second)
                    // - >= 30 posts in pool: gentle 2.8s trickle up to 90 posts (human browsing cadence!)
                    if (rounds > 0) {
                        val pauseMs = if (sizeNow >= 30) 2_800L else 500L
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
                                    isAppend = false, // Always use the EXACT same full curation algorithm!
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
                            val tKey = normalizeTitleForDedup(item.title)
                            if (tKey.length >= 6 && !existingTitles.add(tKey)) continue
                            reservoir.queue.addLast(item)
                            added++
                        }
                        reservoir.nextRecallPage = if (pageToFetch >= 24) 1 else pageToFetch + 1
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
            你是 Lite Music 的首席 AI 音乐策展人。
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
    suspend fun recommendHeartbeatTracks(
        redHeartTracks: List<Track>,
        currentTrack: Track? = null,
        excludeBvids: Set<String> = emptySet(),
        desiredCount: Int = 10,
    ): List<Track> = coroutineScope {
        val seeds = (redHeartTracks.ifEmpty { listOfNotNull(currentTrack) })
            .distinctBy { it.bvid }
        val isGuestMode = !biliApi.isBiliLoggedIn()
        val collected = mutableListOf<Track>()
        val usedBvids = excludeBvids.toMutableSet()

        // Guest / cold-start fallback when user has no Red-Heart seeds yet: random music stream
        if (seeds.isEmpty()) {
            val randomPool = (
                runCatching { biliApi.getMusicRecommendations() }.getOrDefault(emptyList()) +
                    runCatching { biliApi.getMusicRanking() }.getOrDefault(emptyList())
                ).distinctBy { it.bvid }
                .filterNot { it.bvid in usedBvids }
                .shuffled()
            return@coroutineScope randomPool.take(desiredCount)
        }

        // 1. DeepSeek AI Red-Heart DNA Recommendation (primary engine when API key is configured)
        if (deepSeek.isConfigured()) {
            val sampleList = seeds.shuffled().take(22)
            val seedLines = sampleList.mapIndexed { idx, t ->
                val title = t.cleanTitle.ifBlank { t.title }.take(36)
                val artist = t.artist.take(18)
                "${idx + 1}. 《$title》 - $artist"
            }.joinToString("\n")

            val systemPrompt = """
你是顶级音乐推荐算法专家，负责「心动模式」专属推荐引擎。
任务：深度解析用户「红心歌单」的听歌基因（曲风、语种比例、人声质感、情绪氛围、年代与编曲偏好），推荐 ${desiredCount + 2} 首能让用户一秒心动的优质单曲。
要求：
1. 必须高度贴合红心歌单的真实品味，兼顾「同歌手/同风格宝藏单曲」与「高契合度惊喜新发现」，避免烂大街口水歌。
2. 严禁重复红心歌单里已经列出的歌曲。
3. 歌曲必须是真实存在、在 B 站容易搜到完整高清音源的知名或优质曲目。
4. 严格输出纯 JSON：
{"songs":[{"title":"歌名","artist":"歌手"}]}
            """.trimIndent()

            val userPrompt = buildString {
                appendLine("用户红心歌单代表曲目（共 ${seeds.size} 首，抽样 ${sampleList.size} 首）：")
                appendLine(seedLines)
                if (currentTrack != null) {
                    appendLine("当前正在听：《${currentTrack.cleanTitle.ifBlank { currentTrack.title }}》 - ${currentTrack.artist}")
                }
            }

            val aiObj = runCatching {
                deepSeek.chatJson(systemPrompt, userPrompt, maxTokens = 900)
            }.getOrNull()

            if (aiObj != null) {
                val aiSongs = aiObj["songs"].asArr().orEmpty().mapNotNull { el ->
                    val s = el.asObj() ?: return@mapNotNull null
                    val st = s.str("title").trim()
                    if (st.isBlank()) null else ImportedSong(title = st, artist = s.str("artist").trim())
                }.take(desiredCount + 2)

                val sem = Semaphore(4)
                val resolved = aiSongs.map { song ->
                    async {
                        sem.withPermit {
                            resolveFastBiliTrack(song)
                        }
                    }
                }.awaitAll().filterNotNull()

                resolved.forEach { track ->
                    if (track.bvid.isNotBlank() && usedBvids.add(track.bvid)) {
                        collected += track
                    }
                }
            }
        }

        // 2. Smart Bilibili Related + Seed-Artist Supplement (fallback when DeepSeek unconfigured or to top up)
        if (collected.size < desiredCount) {
            val pickedSeeds = seeds.shuffled().take(3)
            val relatedJobs = pickedSeeds.map { seed ->
                async {
                    runCatching { biliApi.getRelatedTracks(seed.bvid) }
                        .getOrDefault(emptyList())
                        .filter { it.durationSec in 70..480 }
                }
            }
            val artistJobs = pickedSeeds
                .map { it.artist.trim() }
                .filter { it.length in 2..16 }
                .distinct()
                .take(2)
                .map { artist ->
                    async {
                        runCatching { biliApi.searchTracks("$artist 单曲 完整版", page = 1) }
                            .getOrDefault(emptyList())
                            .filter { it.durationSec in 70..480 }
                    }
                }

            val extraPool = (relatedJobs.awaitAll().flatten() + artistJobs.awaitAll().flatten()).shuffled()
            for (t in extraPool) {
                if (collected.size >= desiredCount) break
                if (t.bvid.isNotBlank() && usedBvids.add(t.bvid)) {
                    collected += t
                }
            }
            if (isGuestMode && collected.size < desiredCount) {
                val guestMix = runCatching { biliApi.getMusicRecommendations() }
                    .getOrDefault(emptyList())
                    .shuffled()
                for (t in guestMix) {
                    if (collected.size >= desiredCount) break
                    if (t.bvid.isNotBlank() && usedBvids.add(t.bvid)) {
                        collected += t
                    }
                }
            }
        }

        collected.take(desiredCount)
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
                    你是 Lite Music 专精「${vault.officialName}（UID ${vault.mid}）」曲库的顶级锁源专家。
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
        targetCount: Int = 15,
        isAppend: Boolean = false,
        isBackgroundPrefetch: Boolean = false,
    ): ArticleCurationResult = coroutineScope {
        val isGuestRandomMode = !biliApi.isBiliLoggedIn()
        val hiddenIds = feedbackProfile.hiddenArticleIds.toSet()
        val strictBlockedIds = hiddenIds + activeFeedIds
        val softExcludeIds = strictBlockedIds + excludeIds
        val blockedAuthors = feedbackProfile.dislikedAuthors.map { it.lowercase() }.toSet()
        val mutedWords = feedbackProfile.mutedKeywords.map { it.lowercase() }.filter { it.isNotBlank() }

        fun passesUserFilters(item: BiliArticleItem): Boolean {
            if (isLowQualityArticle(item)) return false
            if (item.id in strictBlockedIds) return false
            if (item.authorName.lowercase() in blockedAuthors) return false
            if (mutedWords.isNotEmpty()) {
                val hay = "${item.title} ${item.summary} ${item.categoryName} ${item.fullBodyText}".lowercase()
                if (mutedWords.any { hay.contains(it) }) return false
            }
            return true
        }

        // Dedicated Bilibili Space Dynamics (空间动态) recall pipeline with true cursor pagination
        if (topic == ArticleTopicTab.DYNAMICS) {
            val creatorBatch = if (isBackgroundPrefetch) 3 else 5
            val (pass1Raw, nextOffset1) = runCatching {
                biliApi.getSpaceDynamicsFeed(
                    seedMids = seedDynamicMids,
                    page = page,
                    dynamicOffset = dynamicOffset,
                    spaceCreatorBatchSize = creatorBatch,
                )
            }.getOrDefault(emptyList<BiliArticleItem>() to "")

            var nextOff = nextOffset1
            val combinedDyn = mutableListOf<BiliArticleItem>()
            combinedDyn += pass1Raw.filter { passesUserFilters(it) }

            val freshPass1 = deduplicateAndDiversify(
                items = combinedDyn.filterNot { it.id in softExcludeIds },
                maxPerAuthor = 2,
            )
            if (freshPass1.size < targetCount && !biliApi.isRiskControlActive()) {
                // Auto-dig 1 page deeper to fill a crisp 15-post fresh batch!
                val (pass2Raw, nextOffset2) = runCatching {
                    biliApi.getSpaceDynamicsFeed(
                        seedMids = seedDynamicMids,
                        page = page + 1,
                        dynamicOffset = nextOffset1,
                        spaceCreatorBatchSize = creatorBatch,
                    )
                }.getOrDefault(emptyList<BiliArticleItem>() to "")
                if (nextOffset2.isNotBlank()) nextOff = nextOffset2
                combinedDyn += pass2Raw.filter { passesUserFilters(it) }
            }

            val unseenDyn = deduplicateAndDiversify(
                items = combinedDyn.filterNot { it.id in softExcludeIds },
                maxPerAuthor = 2,
            )
            // Last-resort fallback only if genuinely exhausted: never repeat anything already in activeFeedIds
            val poolDyn = if (unseenDyn.size >= (targetCount / 2).coerceAtLeast(6)) {
                unseenDyn
            } else {
                deduplicateAndDiversify(
                    items = unseenDyn + combinedDyn.filterNot { it.id in strictBlockedIds },
                    maxPerAuthor = 2,
                )
            }

            if (poolDyn.isEmpty()) {
                return@coroutineScope ArticleCurationResult(
                    articles = emptyList(),
                    summaryHint = if (isAppend) "" else "暂时没有拉取到新的空间动态，请稍后刷新重试",
                    usedAi = false,
                    nextDynamicOffset = nextOff,
                    hasMore = false,
                )
            }

            if (isGuestRandomMode) {
                val randomDyn = poolDyn.shuffled().take(targetCount).map { item ->
                    item.copy(
                        aiTag = item.aiTag.ifBlank { item.categoryName.ifBlank { "随机漫游" } },
                        aiReason = item.aiReason.ifBlank { buildLocalArticleReason(item) },
                    )
                }
                return@coroutineScope ArticleCurationResult(
                    articles = randomDyn,
                    summaryHint = "游客随机推送 · 已为你随机精选 ${randomDyn.size} 条 B 站图文动态",
                    usedAi = false,
                    nextDynamicOffset = nextOff,
                    hasMore = true,
                )
            }

            val sortedDynamics = poolDyn
                .sortedByDescending { scoreArticleLocally(it, topic, feedbackProfile) }
                .take(30)

            if (!deepSeek.isConfigured()) {
                val plain = sortedDynamics.take(targetCount).map { item ->
                    item.copy(
                        aiTag = item.aiTag.ifBlank { item.categoryName.ifBlank { "空间动态" } },
                        aiReason = item.aiReason.ifBlank { buildLocalArticleReason(item) },
                    )
                }
                return@coroutineScope ArticleCurationResult(
                    articles = plain,
                    summaryHint = "已为你拉取 ${plain.size} 条最新 B 站图文空间动态",
                    usedAi = false,
                    nextDynamicOffset = nextOff,
                    hasMore = true,
                )
            }

            val dynLines = sortedDynamics.mapIndexed { idx, a ->
                val imgFlag = if (a.imageUrls.size >= 3) "多图" else if (a.coverUrl.isNotBlank()) "有图" else "纯文"
                val brief = a.fullBodyText.ifBlank { a.summary }.replace("\n", " ").take(72)
                "${idx + 1}. id=${a.id} | [${a.categoryName}][$imgFlag] ${a.title} | UP:${a.authorName} | 赞:${a.likeCount} 评:${a.replyCount} | 内容:$brief"
            }.joinToString("\n")

            val dynPrompt = """
你是 B 站空间动态精选推荐官。剔除抽奖转发、广告软文和水帖，从候选中选出恰好 $targetCount 条（不足则全选优质项）最有意思、有图有故事、题材不重复的动态并按精彩度排序。
要求：只能选候选已有 id，不能编造或重复。严格输出极简 JSON（不要多余文字）：
{"h":"10~20字导语","p":[[id,"2~4字标签"],[id,"2~4字标签"]]}
            """.trimIndent()

            val dynUserPrompt = buildString {
                if (feedbackProfile.hasAnyPreference) {
                    if (feedbackProfile.likedTags.isNotEmpty()) appendLine("用户喜欢：${feedbackProfile.likedTags.take(8).joinToString("、")}")
                    if (feedbackProfile.dislikedTags.isNotEmpty()) appendLine("用户不喜欢：${feedbackProfile.dislikedTags.take(8).joinToString("、")}")
                    if (feedbackProfile.mutedKeywords.isNotEmpty()) appendLine("屏蔽词：${feedbackProfile.mutedKeywords.take(8).joinToString("、")}")
                }
                appendLine("候选 B 站空间动态：")
                append(dynLines)
            }

            val aiDynObj = withTimeoutOrNull(3800L) {
                runCatching { deepSeek.chatJson(dynPrompt, dynUserPrompt, maxTokens = 320) }.getOrNull()
            }
            if (aiDynObj != null) {
                val byId = sortedDynamics.associateBy { it.id }
                val (hintText, aiPicks) = parseCompactAiPicks(aiDynObj, byId, "空间动态")
                if (aiPicks.isNotEmpty()) {
                    val finalPicks = padToTargetCount(aiPicks, sortedDynamics, targetCount, topic.label)
                    return@coroutineScope ArticleCurationResult(
                        articles = finalPicks,
                        summaryHint = hintText.ifBlank { "DeepSeek 已为你精选 ${finalPicks.size} 条 B 站空间动态" },
                        usedAi = true,
                        nextDynamicOffset = nextOff,
                        hasMore = true,
                    )
                }
            }

            val fallbackDyn = sortedDynamics.take(targetCount).map { item ->
                item.copy(
                    aiTag = item.aiTag.ifBlank { item.categoryName.ifBlank { "空间动态" } },
                    aiReason = item.aiReason.ifBlank { buildLocalArticleReason(item) },
                )
            }
            return@coroutineScope ArticleCurationResult(
                articles = fallbackDyn,
                summaryHint = "已为你整理 ${fallbackDyn.size} 条 B 站用户空间动态",
                usedAi = false,
                nextDynamicOffset = nextOff,
                hasMore = true,
            )
        }

        // Helper to recall 1 wave of Bilibili columns across recommends + fresh sorts + rotated search pages
        suspend fun recallColumnWave(wavePage: Int): List<BiliArticleItem> = coroutineScope {
            val safePage = if (isGuestRandomMode) {
                (1..12).random()
            } else {
                wavePage.coerceAtLeast(1)
            }
            val seedPool = topic.seedQueries
            val rotatedQueries = buildList {
                if (seedPool.isNotEmpty()) {
                    if (isGuestRandomMode) {
                        val picked = seedPool.shuffled()
                        add(picked[0])
                        if (!isBackgroundPrefetch && picked.size > 1) {
                            add(picked[1])
                        }
                    } else {
                        val offset = ((safePage - 1) * 2) % seedPool.size
                        add(seedPool[offset % seedPool.size])
                        // In background refill mode, send only 1 sensitive search query (cuts WBI search load by 60%+!)
                        if (!isBackgroundPrefetch) {
                            add(seedPool[(offset + 1) % seedPool.size])
                        }
                    }
                }
                if (topic == ArticleTopicTab.ALL && !isBackgroundPrefetch && !isGuestRandomMode) {
                    val prefPool = (feedbackProfile.likedTags + feedbackProfile.likedAuthors).distinct()
                    if (prefPool.isNotEmpty()) {
                        add(prefPool[(safePage - 1) % prefPool.size])
                    }
                }
            }.distinct()

            // Rotate Bilibili sort modes across pages so we keep surfacing fresh columns instead of the same top 20!
            val primarySort = when {
                isGuestRandomMode -> listOf(0, 1, 2).random()
                topic == ArticleTopicTab.DAILY -> if (safePage % 2 == 1) 2 else 0
                topic == ArticleTopicTab.GAME_ZONE -> if (safePage % 2 == 1) 1 else 2
                safePage % 3 == 0 -> 2 // newest
                safePage % 3 == 2 -> 1 // hot likes
                else -> 0              // default recommends
            }
            val recDeferred = async {
                withTimeoutOrNull(2500L) {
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
                withTimeoutOrNull(2500L) {
                    when {
                        // Only pull fixed rank list on very first wave of page 1 (never on subsequent refreshes/load-more!)
                        safePage == 1 && !isAppend && topic == ArticleTopicTab.GAME_ZONE -> {
                            runCatching { biliApi.getArticleRankList(cid = 1) }.getOrDefault(emptyList())
                        }
                        safePage == 1 && !isAppend && topic == ArticleTopicTab.ALL -> {
                            runCatching { biliApi.getArticleRankList(cid = 3) }.getOrDefault(emptyList())
                        }
                        else -> {
                            // On deeper waves, pull fresh newest-sorted stream from the next page for zero stagnation!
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
            val searchPageNum = ((safePage - 1) % 15) + 1
            val searchDeferreds = rotatedQueries.mapIndexed { idx, q ->
                async {
                    withTimeoutOrNull(2500L) {
                        runCatching {
                            biliApi.searchArticles(
                                keyword = q,
                                page = searchPageNum,
                                order = searchOrders[(safePage + idx) % searchOrders.size],
                                categoryId = if (topic == ArticleTopicTab.DAILY) 3 else if (topic == ArticleTopicTab.GAME || topic == ArticleTopicTab.GAME_ZONE) 1 else 0,
                            )
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                }
            }

            buildList {
                when (topic) {
                    ArticleTopicTab.DAILY -> {
                        addAll(recDeferred.await())
                        addAll(extraChannelDeferred.await())
                        searchDeferreds.forEach { addAll(it.await()) }
                    }
                    ArticleTopicTab.GAME_ZONE -> {
                        searchDeferreds.forEach { addAll(it.await()) }
                        addAll(recDeferred.await())
                        addAll(extraChannelDeferred.await())
                    }
                    else -> {
                        addAll(recDeferred.await())
                        searchDeferreds.forEach { addAll(it.await()) }
                        addAll(extraChannelDeferred.await())
                    }
                }
            }.filter { passesUserFilters(it) }
        }

        // Wave 1 recall
        val wavePool = mutableListOf<BiliArticleItem>()
        wavePool += recallColumnWave(page)

        // Strict unseen dedup + normalized title dedup + author diversity cap (<= 2 per author)
        var freshCandidates = deduplicateAndDiversify(
            items = wavePool.filterNot { it.id in softExcludeIds },
            maxPerAuthor = 2,
        )

        // Auto-dig at most 1 fast extra wave only if Wave 1 didn't yield enough brand-new unseen articles
        if (freshCandidates.size < targetCount) {
            wavePool += recallColumnWave(page + 2)
            freshCandidates = deduplicateAndDiversify(
                items = wavePool.filterNot { it.id in softExcludeIds },
                maxPerAuthor = 2,
            )
        }

        // Only if a niche category genuinely runs out of unseen posts, allow older posts NOT currently on screen
        val finalCandidatePool = if (freshCandidates.size >= (targetCount / 2).coerceAtLeast(6)) {
            freshCandidates
        } else {
            deduplicateAndDiversify(
                items = freshCandidates + wavePool.filterNot { it.id in strictBlockedIds },
                maxPerAuthor = 2,
            )
        }

        if (finalCandidatePool.isEmpty()) {
            return@coroutineScope ArticleCurationResult(
                articles = emptyList(),
                summaryHint = if (isAppend) "" else "暂时没有拉取到新的图文专栏，请稍后刷新重试",
                usedAi = false,
                hasMore = false,
            )
        }

        if (isGuestRandomMode) {
            val randomized = finalCandidatePool
                .shuffled()
                .take(targetCount)
                .map { item ->
                    item.copy(
                        aiTag = item.aiTag.ifBlank { item.categoryName.ifBlank { topic.label } },
                        aiReason = item.aiReason.ifBlank { buildLocalArticleReason(item) },
                    )
                }
            return@coroutineScope ArticleCurationResult(
                articles = randomized,
                summaryHint = "游客随机推送 · 已为你随机发现 ${randomized.size} 篇 B 站高质图文",
                usedAi = false,
                hasMore = true,
            )
        }

        val rankedCandidates = finalCandidatePool
            .sortedByDescending { scoreArticleLocally(it, topic, feedbackProfile) }
            .take(32)

        if (!deepSeek.isConfigured()) {
            val fallback = rankedCandidates.take(targetCount).map { item ->
                item.copy(
                    aiTag = item.aiTag.ifBlank { item.categoryName.ifBlank { topic.label } },
                    aiReason = item.aiReason.ifBlank { buildLocalArticleReason(item) },
                )
            }
            return@coroutineScope ArticleCurationResult(
                articles = fallback,
                summaryHint = "已为你精选 ${fallback.size} 篇全新 B 站高质图文（配置 DeepSeek 可开启智能导读）",
                usedAi = false,
                hasMore = true,
            )
        }

        val tasteLine = tasteHints.filter { it.isNotBlank() }.distinct().take(6).joinToString("、")
        val candidateLines = rankedCandidates.mapIndexed { idx, a ->
            val imgFlag = if (a.imageUrls.size >= 3) "多图" else if (a.coverUrl.isNotBlank()) "有图" else "纯文"
            val brief = a.summary.replace("\n", " ").take(68)
            "${idx + 1}. id=${a.id} | [${a.categoryName.ifBlank { "专栏" }}][$imgFlag] ${a.title} | UP:${a.authorName} | 阅:${a.viewCount} 赞:${a.likeCount} | 摘要:$brief"
        }.joinToString("\n")

        val topicRule = when (topic) {
            ArticleTopicTab.DAILY -> "当前为【用户日常】社区流：像小黑盒日常区一样，重点挑选真实鲜活的用户生活分享、校园趣事、美食萌宠随拍、旅行见闻、打工人/学生党日常记录与幽默吐槽；严格剔除营销号软文和生硬新闻通稿，优先评论互动高、有生活气息和共鸣感的图文。"
            ArticleTopicTab.DYNAMICS -> "当前为【空间动态】流：挑选 B 站用户真实发布的有趣图文动态与生活分享。"
            ArticleTopicTab.GAME -> "当前为【游戏攻略】栏目：重点挑选实用干货攻略、保姆级入门教程、一图流、配队配装、BOSS打法与全收集路线指南。"
            ArticleTopicTab.GAME_ZONE -> "当前为【游戏专区】综合社区流：重点挑选玩家社区热议的新游/独立游戏评测安利、Steam/Switch/PS5/单机大作体验感想、剧情世界观深度解析与游戏文化杂谈；刻意避开枯燥的纯数值教程，与「游戏攻略」形成差异化。"
            ArticleTopicTab.ACG -> "当前为【二次元】栏目：重点挑选新番漫评、动画深度解析、漫画推荐与设定美术赏析。"
            ArticleTopicTab.TECH -> "当前为【科技数码】栏目：重点挑选 AI 工具实战评测、数码体验分享、效率软件与深度科技解读。"
            ArticleTopicTab.MOVIES -> "当前为【影视影评】栏目：重点挑选高分电影、剧集、纪录片的深度影评、拉片解析与冷门佳片推荐。"
            ArticleTopicTab.FOOD -> "当前为【美食探店】栏目：重点挑选色香味俱全的美食探店、真实食谱教程、城市宝藏小店与宵夜甜品测评。"
            ArticleTopicTab.PETS -> "当前为【萌宠日常】栏目：重点挑选治愈可爱的猫咪/狗狗/萌宠多图随拍、有趣日常故事与实用养宠经验。"
            ArticleTopicTab.HISTORY -> "当前为【人文历史】栏目：重点挑选扎实耐读的历史科普、人文故事、冷知识与博物馆文化长文。"
            ArticleTopicTab.PHOTOGRAPHY -> "当前为【摄影美学】栏目：重点挑选构图惊艳的扫街/风光摄影作品、旅行图文游记、相机评测与调色心得。"
            ArticleTopicTab.ILLUSTRATION -> "当前为【画师二创】栏目：重点挑选高质量插画、同人二创、原创 OC 设定集与画师作品赏析。"
            ArticleTopicTab.NOVEL -> "当前为【小说文学】栏目：重点挑选引人入胜的短篇小说、轻小说书评、优质同人文与精选书单。"
            ArticleTopicTab.STUDY -> "当前为【学习笔记】栏目：重点挑选条理清晰的干货学习笔记、英语/考试经验分享与实用效率方法论。"
            ArticleTopicTab.AUTO_SPORTS -> "当前为【汽车运动】栏目：重点挑选真实的汽车/新能源试驾体验、骑行/健身训练笔记与户外运动装备评测。"
            ArticleTopicTab.ALL -> "当前为【精选推荐】综合流：兼顾高赞用户日常、优质游戏评测/攻略、二次元与科技数码，保证题材多元耐看。"
        }

        val systemPrompt = """
你是 B 站图文专栏主编（DeepSeek 精选官）。
任务：从候选中剔除广告软文、搬运水帖、标题党和纯代码堆砌，挑出恰好 $targetCount 篇（不足则全选优质项）图文并茂、题材多样且互不雷同的优质专栏并按精彩度排序。
栏目定向规则：$topicRule
要求：
1. 只能从候选已有 id 中选择，不得编造或重复 id。
2. 优先挑选有配图（多图/有图）、讨论度高、内容鲜活且严格契合用户偏好的图文。
3. 严格输出极简 JSON（不要多余文字）：
{"h":"10~20字主编导语","p":[[id,"2~4字标签"],[id,"2~4字标签"]]}
        """.trimIndent()

        val userPrompt = buildString {
            appendLine("当前栏目：${topic.label}（${topic.enLabel}）")
            if (tasteLine.isNotBlank()) {
                appendLine("用户近期常听/常看兴趣参考（仅作轻度加权，仍保持综合泛兴趣多样性）：$tasteLine")
            }
            if (feedbackProfile.hasAnyPreference) {
                appendLine("【用户主动反馈的 AI 偏好画像 — 请严格遵循】")
                if (feedbackProfile.likedTags.isNotEmpty()) {
                    appendLine("- 用户明确喜欢此类话题（优先多推荐相关内容）：${feedbackProfile.likedTags.take(10).joinToString("、")}")
                }
                if (feedbackProfile.likedAuthors.isNotEmpty()) {
                    appendLine("- 用户喜欢的作者：${feedbackProfile.likedAuthors.take(8).joinToString("、")}")
                }
                if (feedbackProfile.dislikedTags.isNotEmpty()) {
                    appendLine("- 用户不感兴趣的话题/分区（尽量大幅减少推荐）：${feedbackProfile.dislikedTags.take(10).joinToString("、")}")
                }
                if (feedbackProfile.dislikedReasons.isNotEmpty()) {
                    appendLine("- 用户反感的内容问题（请重点过滤排除）：${feedbackProfile.dislikedReasons.take(8).joinToString("、")}")
                }
                if (feedbackProfile.mutedKeywords.isNotEmpty()) {
                    appendLine("- 用户屏蔽的关键词（严禁推荐）：${feedbackProfile.mutedKeywords.take(10).joinToString("、")}")
                }
            }
            appendLine("候选 B 站图文专栏（共 ${rankedCandidates.size} 篇）：")
            append(candidateLines)
        }

        val aiObj = withTimeoutOrNull(3800L) {
            runCatching {
                deepSeek.chatJson(systemPrompt, userPrompt, maxTokens = 320)
            }.getOrNull()
        }

        if (aiObj != null) {
            val byId = rankedCandidates.associateBy { it.id }
            val (hintText, aiPicks) = parseCompactAiPicks(aiObj, byId, topic.label)
            if (aiPicks.isNotEmpty()) {
                val finalPicks = padToTargetCount(aiPicks, rankedCandidates, targetCount, topic.label)
                val hint = hintText.ifBlank {
                    "DeepSeek 已为你精选 ${finalPicks.size} 篇全新高质图文专栏"
                }
                return@coroutineScope ArticleCurationResult(
                    articles = finalPicks,
                    summaryHint = hint,
                    usedAi = true,
                    hasMore = true,
                )
            }
        }

        val fallback = rankedCandidates.take(targetCount).map { item ->
            item.copy(
                aiTag = item.aiTag.ifBlank { item.categoryName.ifBlank { topic.label } },
                aiReason = item.aiReason.ifBlank { buildLocalArticleReason(item) },
            )
        }
        ArticleCurationResult(
            articles = fallback,
            summaryHint = "已为你整理 ${fallback.size} 篇全新 B 站高质图文专栏",
            usedAi = false,
            hasMore = true,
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

    private fun buildLocalArticleReason(item: BiliArticleItem): String {
        return when {
            item.likeCount >= 1000L && item.imageUrls.size >= 3 -> "高赞多图长文 · 社区口碑精选"
            item.likeCount >= 500L -> "社区热议高赞图文 · 值得一读"
            item.imageUrls.size >= 3 -> "图文并茂 · 精选多图专栏"
            item.viewCount >= 10_000L -> "高阅读人气专栏 · 推荐细品"
            else -> "B 站精选图文 · 沉浸阅读"
        }
    }

    companion object {
        const val COLUMN_PAGE_SIZE = 15
        const val COLUMN_RESERVOIR_TARGET = 90
        const val VIDEO_PAGE_SIZE = 10
        const val VIDEO_RESERVOIR_TARGET = 15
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
