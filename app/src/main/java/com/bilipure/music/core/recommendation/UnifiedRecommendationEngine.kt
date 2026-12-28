package com.bilipure.music.core.recommendation

import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LiveRepository
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.recommend.RecommendationEngine
import com.bilipure.music.core.video.acfun.AcFunVideoService
import com.bilipure.music.domain.model.BiliVideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Unified Multi-Platform On-Device Recommendation Engine for MikuMiku.
 *
 * Powers BOTH Default Mode and Custom Algorithm Studio profiles through ONE consistent pipeline:
 *   Multi-source Recall (independent per-platform/category/keyword pagination cursors)
 *   → Normalize Identity (`ContentIdentity`)
 *   → Hard Rules Filtering (platform toggles, excluded categories, exclude keywords, duration/age bounds)
 *   → Global Deduplication & Cooldown (`GlobalDeduplicationManager`)
 *   → Multi-Feature Classification (`ContentClassifier`)
 *   → 3-Tier User Interest + Explicit Interest + Normalized Quality Scoring
 *   → Optional Async AI Semantic Calibration (`AiRecommendationCalibrator`, strictly non-blocking!)
 *   → MMR Diversity Re-Ranking + Deficit Round Robin Platform/Live Mix Scheduling (`FeedMixScheduler`)
 *   → Explainable Reasons + Real Diagnostics + Genuine Exposure & Watch Feedback Loop
 */
class UnifiedRecommendationEngine(
    val legacyEngine: RecommendationEngine,
    val dedupManager: GlobalDeduplicationManager = GlobalDeduplicationManager(legacyEngine),
    val interestManager: UserInterestManager = UserInterestManager(legacyEngine),
    val mixScheduler: FeedMixScheduler = FeedMixScheduler(),
    val aiCalibrator: AiRecommendationCalibrator? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    data class RecallBatchResult(
        val items: List<FeedMixScheduler.MixedFeedItem>,
        val hasMore: Boolean,
        val emptyReason: String? = null,
        val recallLatencyMs: Long = 0L,
    )

    data class DiagnosticsSnapshot(
        val activeProfileName: String,
        val recallCountsByPlatform: Map<String, Int>,
        val lastRecallLatencyMs: Long,
        val hardFilteredCount: Int,
        val dedupFilteredCount: Int,
        val targetLiveRatioPercent: Int,
        val actualLiveRatioPercent: Int,
        val actualVideoPlatformShares: Map<String, Double>,
        val aiMetrics: AiRecommendationCalibrator.CalibratorMetrics?,
        val recentWindowSampleCount: Int = 0,
        val actualCombinedPlatformShares: Map<String, Double> = emptyMap(),
    )

    // Independent per-(platform:key:sort) pagination cursors (eliminates shared algoRecallPage bug!)
    private val recallCursors = ConcurrentHashMap<String, Int>()
    private val liveCursors = ConcurrentHashMap<LivePlatform, Int>()

    // Real diagnostic counters
    private val recallCountsByPlatform = ConcurrentHashMap<String, Int>()
    private val hardFilteredCount = AtomicInteger(0)
    private val dedupFilteredCount = AtomicInteger(0)
    private val lastRecallLatencyMs = AtomicLong(0L)

    // Category -> Bilibili native rid mapping for genuine partition recall (not just keyword search!)
    private val biliRidByCategory = mapOf(
        "番剧" to 13,
        "国创" to 167,
        "综艺" to 71,
        "动画" to 1,
        "鬼畜" to 119,
        "舞蹈" to 129,
        "娱乐" to 5,
        "科技数码" to 188,
        "美食" to 211,
        "汽车" to 223,
        "体育运动" to 234,
        "vlog" to 160,
        "电影" to 23,
        "电视剧" to 11,
        "纪录片" to 177,
        "游戏" to 4,
        "音乐" to 3,
        "影视" to 181,
        "知识" to 36,
        "资讯" to 202,
        "时尚美妆" to 155,
        "动物" to 217,
    )

    fun resetPaginationForProfileSwitch() {
        recallCursors.clear()
        liveCursors.clear()
        mixScheduler.resetWindows()
        dedupManager.resetSessionOnProfileSwitch()
    }

    fun nextCursor(key: String, maxPage: Int = 40): Int {
        val next = recallCursors.compute(key) { _, prev ->
            val p = (prev ?: 0) + 1
            if (p > maxPage) 1 else p
        } ?: 1
        return next
    }

    /**
     * Multi-source recall + unified scoring + dedup + MMR + DRR video/live mixing.
     * Uses `supervisorScope` with independent per-source timeouts so a slow/failing platform
     * NEVER blocks fast sources!
     */
    suspend fun fetchUnifiedHomeBatch(
        profile: RecommendationProfile,
        biliApi: BiliApiService,
        acFunService: AcFunVideoService,
        liveRepositories: List<Pair<LivePlatform, LiveRepository>>,
        targetCount: Int = 18,
        liveRatioPercent: Int = profile.homeLiveRatioPercent,
        legacySeedVideos: List<BiliVideoItem> = emptyList(),
        extraExcludeBvids: Set<String> = emptySet(),
    ): RecallBatchResult = withContext(Dispatchers.IO) {
        if (!profile.hasAnyEnabledSource()) {
            return@withContext RecallBatchResult(
                items = emptyList(),
                hasMore = false,
                emptyReason = "当前方案已关闭全部视频与直播来源，请在「算法工作室」至少启用一个平台。",
            )
        }

        val startMs = clockMs()
        legacyEngine.ensureInitialized()

        val rawVideosByPlatform = ConcurrentHashMap<String, MutableList<BiliVideoItem>>()
        val rawLivesByPlatform = ConcurrentHashMap<LivePlatform, MutableList<LiveRoom>>()

        val enableBili = profile.isVideoPlatformEnabled("bilibili")
        val enableAcFun = profile.isVideoPlatformEnabled("acfun")
        val wantLives = liveRatioPercent > 0 && profile.enabledLivePlatforms().isNotEmpty()

        val posCats = profile.positiveVideoCategories()
        val orderedCats = posCats.entries.sortedByDescending { it.value }.map { it.key }
        val learnedKws = interestManager.getTopLearnedKeywords(profile, limit = 6)

        supervisorScope {
            // 1. Bilibili video recall (only if enabled!)
            val biliJob = if (enableBili) {
                async {
                    val bag = ArrayList<BiliVideoItem>()
                    // Include legacy seed videos only if they pass Bilibili platform check
                    bag.addAll(legacySeedVideos.filter { ContentIdentity.videoPlatformOf(it) == "bilibili" })

                    if (profile.isDefaultMode && orderedCats.isEmpty()) {
                        // Default mode: recall 2 parallel home pages + learned interest so dual-column always has abundant fresh videos
                        val pHome1 = nextCursor("bili:home", 30)
                        val pHome2 = nextCursor("bili:home", 30)
                        val homeJob1 = async {
                            withTimeoutOrNull(7_000L) {
                                runCatching { biliApi.getVideoHomeFeed(page = pHome1) }.getOrDefault(emptyList())
                            }.orEmpty()
                        }
                        val homeJob2 = async {
                            withTimeoutOrNull(7_000L) {
                                runCatching { biliApi.getVideoHomeFeed(page = pHome2) }.getOrDefault(emptyList())
                            }.orEmpty()
                        }
                        bag.addAll(homeJob1.await())
                        bag.addAll(homeJob2.await())

                        val kw = (profile.includeKeywords + learnedKws).firstOrNull()
                        if (!kw.isNullOrBlank()) {
                            val pKw = nextCursor("bili:kw:$kw", 25)
                            val kwRes = withTimeoutOrNull(6_000L) {
                                runCatching { biliApi.searchVideos(keyword = kw, page = pKw, order = "totalrank") }
                                    .getOrDefault(emptyList())
                            }.orEmpty()
                            bag.addAll(kwRes)
                        }
                    } else {
                        // Custom mode: weighted round-robin over ALL selected categories (NOT random 3 with shared cursor!)
                        val selectedSlots = pickWeightedCategories(posCats, maxSlots = 4)
                        val subJobs = selectedSlots.map { cat ->
                            async {
                                val rid = biliRidByCategory[cat]
                                val spec = AlgorithmCardStore.ALL_VIDEO_CATEGORIES.firstOrNull { it.label == cat }
                                val list = ArrayList<BiliVideoItem>()
                                // Channel A: Native Bilibili region feed when rid is known (fresh & high precision!)
                                if (rid != null) {
                                    val pRid = nextCursor("bili:rid:$rid", 30)
                                    val reg = withTimeoutOrNull(5_500L) {
                                        runCatching { biliApi.getVideoRegionFeed(regionRid = rid, page = pRid) }
                                            .getOrDefault(emptyList())
                                    }.orEmpty()
                                    list.addAll(reg)
                                }
                                // Channel B: Category search with independent per-category cursor & rotating sort order
                                val query = spec?.searchQuery ?: cat
                                val pSearch = nextCursor("bili:cat_search:$cat", 25)
                                val sortOrder = when (pSearch % 3) {
                                    1 -> "totalrank"
                                    2 -> "pubdate"
                                    else -> "click"
                                }
                                val searched = withTimeoutOrNull(5_500L) {
                                    runCatching { biliApi.searchVideos(keyword = query, page = pSearch, order = sortOrder) }
                                        .getOrDefault(emptyList())
                                }.orEmpty()
                                list.addAll(searched.take(12))
                                list
                            }
                        }
                        // Also recall user's custom includeKeywords explicitly
                        val kwJobs = profile.includeKeywords.take(2).map { kw ->
                            async {
                                val pKw = nextCursor("bili:inc_kw:$kw", 25)
                                withTimeoutOrNull(5_500L) {
                                    runCatching { biliApi.searchVideos(keyword = kw, page = pKw, order = "totalrank") }
                                        .getOrDefault(emptyList())
                                }.orEmpty().take(10)
                            }
                        }
                        subJobs.forEach { bag.addAll(it.await()) }
                        kwJobs.forEach { bag.addAll(it.await()) }

                        // If user selected no specific categories OR category recall was sparse in non-strict mode, supplement from home feed
                        if (selectedSlots.isEmpty() || (bag.size < targetCount && profile.strictness != RecommendationStrictness.STRICT)) {
                            val pHome = nextCursor("bili:home", 30)
                            val homeRes = withTimeoutOrNull(6_000L) {
                                runCatching { biliApi.getVideoHomeFeed(page = pHome) }.getOrDefault(emptyList())
                            }.orEmpty()
                            bag.addAll(homeRes)
                        }
                    }
                    rawVideosByPlatform["bilibili"] = bag
                    recallCountsByPlatform.merge("bilibili", bag.size, Int::plus)
                }
            } else null

            // 2. AcFun video recall (only if enabled! Independent pagination across search + channels + periods!)
            val acFunJob = if (enableAcFun) {
                async {
                    val bag = ArrayList<BiliVideoItem>()
                    val periods = listOf("DAY", "THREE_DAYS", "WEEK")
                    val pRank = nextCursor("acfun:rank", 9)
                    val period = periods[(pRank - 1) % periods.size]
                    val channelIds = listOf("", "155", "1", "58", "123", "59", "70", "60", "201")
                    val chId = channelIds[(pRank - 1) % channelIds.size]
                    val rankList = withTimeoutOrNull(6_000L) {
                        runCatching { acFunService.fetchChannelVideosById(channelId = chId, rankPeriod = period, limit = 25) }
                            .getOrDefault(emptyList())
                    }.orEmpty()
                    bag.addAll(rankList)

                    // Real paginated keyword search on AcFun for user's top selected categories or include keywords
                    val acQueries = (profile.includeKeywords + orderedCats).distinct().take(2)
                    for (q in acQueries) {
                        val pAc = nextCursor("acfun:search:$q", 20)
                        val searched = withTimeoutOrNull(5_500L) {
                            runCatching { acFunService.searchVideos(keyword = q, page = pAc) }
                                .getOrDefault(emptyList())
                        }.orEmpty()
                        bag.addAll(searched.take(12))
                    }
                    rawVideosByPlatform["acfun"] = bag
                    recallCountsByPlatform.merge("acfun", bag.size, Int::plus)
                }
            } else null

            // 3. Multi-platform Live recall (only enabled platforms, independent timeout per platform!)
            val liveJobs = if (wantLives) {
                liveRepositories
                    .filter { (plat, _) -> profile.isLivePlatformEnabled(plat) }
                    .map { (plat, repo) ->
                        async {
                            val page = liveCursors.compute(plat) { _, prev ->
                                val next = (prev ?: 0) + 1
                                if (next > 5) 1 else next
                            } ?: 1
                            val rooms = withTimeoutOrNull(4_500L) {
                                runCatching { repo.getRecommendedRooms(page = page).rooms }
                                    .getOrDefault(emptyList())
                            }.orEmpty()
                            if (rooms.isNotEmpty()) {
                                rawLivesByPlatform[plat] = rooms.toMutableList()
                                recallCountsByPlatform.merge("live_${plat.name.lowercase(Locale.ROOT)}", rooms.size, Int::plus)
                            }
                        }
                    }
            } else emptyList()

            biliJob?.await()
            acFunJob?.await()
            liveJobs.forEach { it.await() }
        }

        val mixed = rankAndMixCandidates(
            rawVideosByPlatform = rawVideosByPlatform,
            rawLivesByPlatform = rawLivesByPlatform,
            profile = profile,
            liveRatioPercent = liveRatioPercent,
            targetCount = targetCount,
            extraExcludeBvids = extraExcludeBvids,
        )

        val elapsed = (clockMs() - startMs).coerceAtLeast(0L)
        lastRecallLatencyMs.set(elapsed)

        RecallBatchResult(
            items = mixed,
            hasMore = mixed.isNotEmpty(),
            emptyReason = if (mixed.isEmpty()) {
                if (profile.strictness == RecommendationStrictness.STRICT) {
                    "当前严格模式下暂时没有更多符合条件的全新内容，可下拉重试或调宽规则"
                } else {
                    "暂时没有更多全新推荐内容，稍后再来看看"
                }
            } else null,
            recallLatencyMs = elapsed,
        )
    }

    /**
     * Pure deterministic pipeline (unit-testable without network!):
     * Hard filter → Global dedup → Classify → Score → MMR → DRR Mix.
     */
    fun rankAndMixCandidates(
        rawVideosByPlatform: Map<String, List<BiliVideoItem>>,
        rawLivesByPlatform: Map<LivePlatform, List<LiveRoom>>,
        profile: RecommendationProfile,
        liveRatioPercent: Int = profile.homeLiveRatioPercent,
        targetCount: Int = 18,
        extraExcludeBvids: Set<String> = emptySet(),
        aiAssessments: Map<String, AiRecommendationCalibrator.AiItemAssessment> = emptyMap(),
    ): List<FeedMixScheduler.MixedFeedItem> {
        val nowMs = clockMs()
        val nowSec = nowMs / 1000L
        val cooldown = GlobalDeduplicationManager.CooldownPolicy(
            exposedDays = profile.cooldownExposedDays,
            watch10sDays = profile.cooldownWatch10sDays,
            watch50pDays = profile.cooldownWatch50pDays,
            completeDays = profile.cooldownCompleteDays,
        )
        val excludeKwSet = profile.excludeKeywords.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.toSet()
        val blockedAuthorSet = profile.blockedAuthors.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.toSet()
        val preferredAuthorSet = profile.preferredAuthors.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.toSet()
        val positiveCats = profile.positiveVideoCategories()
        val excludedCats = profile.excludedVideoCategories()

        val scoredVideosByPlat = LinkedHashMap<String, List<FeedMixScheduler.ScoredVideo>>()
        val batchSeenCanonical = HashSet<String>()

        for ((platKey, list) in rawVideosByPlatform) {
            if (!profile.isVideoPlatformEnabled(platKey)) continue
            val scoredList = ArrayList<FeedMixScheduler.ScoredVideo>()
            for (video in list) {
                if (video.bvid.isBlank() || video.title.isBlank()) continue
                if (video.bvid in extraExcludeBvids) continue
                val actualPlat = ContentIdentity.videoPlatformOf(video)
                if (!profile.isVideoPlatformEnabled(actualPlat)) {
                    hardFilteredCount.incrementAndGet()
                    continue
                }
                val canonicalId = ContentIdentity.canonicalVideoId(video)
                if (!batchSeenCanonical.add(canonicalId)) continue

                // Hard rule 1: duration & publish age bounds
                if (profile.minDurationSec > 0 && video.durationSec > 0 && video.durationSec < profile.minDurationSec) {
                    hardFilteredCount.incrementAndGet()
                    continue
                }
                if (profile.maxDurationSec > 0 && video.durationSec > profile.maxDurationSec) {
                    hardFilteredCount.incrementAndGet()
                    continue
                }
                if (profile.maxPublishAgeDays > 0 && video.publishTimeSec > 0L) {
                    val ageDays = (nowSec - video.publishTimeSec) / 86400L
                    if (ageDays > profile.maxPublishAgeDays) {
                        hardFilteredCount.incrementAndGet()
                        continue
                    }
                }
                if (video.authorName.trim().lowercase(Locale.ROOT) in blockedAuthorSet) {
                    hardFilteredCount.incrementAndGet()
                    continue
                }

                // Hard rule 2: AI explicit rejection must NEVER be re-admitted!
                val aiAssess = aiAssessments[video.bvid]
                if (aiAssess != null && aiAssess.decision == AiRecommendationCalibrator.AiDecision.REJECT && aiAssess.confidence >= 0.65) {
                    hardFilteredCount.incrementAndGet()
                    continue
                }

                // Hard rule 3: Global dedup & cooldown
                val (blocked, _) = dedupManager.isVideoBlocked(
                    video = video,
                    cooldown = cooldown,
                    extraExcludeKeywords = excludeKwSet,
                )
                if (blocked) {
                    dedupFilteredCount.incrementAndGet()
                    continue
                }

                // Multi-feature classification (never uses aiTag!)
                val cls = ContentClassifier.classifyVideo(video)

                // Hard rule 4: Explicitly excluded category (strength == 0)
                if (cls.primaryCategory in excludedCats && cls.confidence >= 0.50) {
                    hardFilteredCount.incrementAndGet()
                    continue
                }

                // Explicit interest match score [0..1]
                val (explicitScore, matchedCatName, matchedKeyword) = computeExplicitVideoMatch(
                    video = video,
                    cls = cls,
                    profile = profile,
                    positiveCats = positiveCats,
                )

                // Strictness enforcement: in STRICT mode with selected categories/keywords, NEVER admit unrelated 0-match items!
                val hasExplicitScope = !profile.isDefaultMode && (positiveCats.isNotEmpty() || profile.includeKeywords.isNotEmpty())
                if (hasExplicitScope && profile.strictness == RecommendationStrictness.STRICT) {
                    if (explicitScore < profile.strictness.minConfidence * 0.55) {
                        hardFilteredCount.incrementAndGet()
                        continue
                    }
                }

                // Quality & freshness
                val quality = ContentQualityScorer.scoreVideo(video, nowSec)
                // Quality requirement gate
                val minQualityThreshold = (profile.qualityRequirement / 100.0) * 0.42
                if (quality.qualityScore < minQualityThreshold && quality.clickbaitRisk + quality.marketingRisk > 0.35) {
                    hardFilteredCount.incrementAndGet()
                    continue
                }

                // 3-tier learned behavior interest
                val behaviorScore = interestManager.scoreVideoInterest(profile, video, cls)
                val authorAffinity = interestManager.scoreAuthorAffinity(
                    profile,
                    ContentIdentity.canonicalAuthorId(video),
                    video.authorMid,
                ).let { base ->
                    if (video.authorName.trim().lowercase(Locale.ROOT) in preferredAuthorSet) {
                        maxOf(base, 0.95)
                    } else base
                }
                val durationPref = interestManager.scoreDurationPreference(profile, video.durationSec)

                // Weighted unified scoring formula (normalized to [0..1])
                val wExplicit = if (profile.isDefaultMode) 0.0 else 0.30 * (profile.interestMatchStrength / 70.0).coerceIn(0.5, 1.5)
                val wBehavior = if (profile.isDefaultMode) 0.38 else 0.20
                val wQuality = 0.15 * (0.6 + 0.8 * (profile.qualityRequirement / 100.0))
                val wFresh = 0.10 * (0.5 + 1.0 * (profile.freshnessPreference / 100.0))
                val wPop = 0.05 * (0.5 + 1.0 * (profile.popularityPreference / 100.0))
                val wAuthor = 0.10
                val wDuration = 0.05
                val wAi = if (aiAssess != null) 0.10 * (profile.aiCalibrationStrength / 60.0).coerceIn(0.3, 1.8) else 0.0
                val totalW = (wExplicit + wBehavior + wQuality + wFresh + wPop + wAuthor + wDuration + wAi).coerceAtLeast(0.01)

                var finalScore = (
                    explicitScore * wExplicit +
                        behaviorScore * wBehavior +
                        quality.qualityScore * wQuality +
                        quality.freshnessScore * wFresh +
                        quality.popularityScore * wPop +
                        authorAffinity * wAuthor +
                        durationPref * wDuration +
                        (aiAssess?.relevance ?: 0.5) * wAi
                    ) / totalW

                if (aiAssess != null) {
                    if (aiAssess.decision == AiRecommendationCalibrator.AiDecision.DEMOTE) finalScore *= 0.65
                    finalScore -= (aiAssess.clickbaitRisk * 0.15 + aiAssess.marketingRisk * 0.20)
                }

                val isExplore = hasExplicitScope && explicitScore < 0.25
                val reason = buildExplainableVideoReason(
                    aiAssess = aiAssess,
                    matchedCat = matchedCatName,
                    matchedKw = matchedKeyword,
                    authorPreferred = video.authorName.trim().lowercase(Locale.ROOT) in preferredAuthorSet,
                    behaviorScore = behaviorScore,
                    authorAffinity = authorAffinity,
                    freshness = quality.freshnessScore,
                    isExplore = isExplore,
                    primaryCategory = cls.primaryCategory,
                )

                scoredList.add(
                    FeedMixScheduler.ScoredVideo(
                        video = video,
                        classification = cls,
                        relevanceScore = finalScore.coerceIn(0.0, 1.0),
                        reasonText = reason,
                        isExploration = isExplore,
                        aiCalibrated = aiAssess != null,
                    ),
                )
            }

            if (scoredList.isNotEmpty()) {
                scoredVideosByPlat[platKey] = mixScheduler.rerankWithMmr(
                    candidates = scoredList,
                    targetCount = targetCount.coerceAtLeast(15),
                    profile = profile,
                )
            }
        }

        // Score live rooms per enabled platform
        val scoredLivesByPlat = LinkedHashMap<LivePlatform, List<FeedMixScheduler.ScoredLive>>()
        val posLiveInterests = profile.positiveLiveInterests()
        val excLiveInterests = profile.excludedLiveInterests()

        for ((plat, rooms) in rawLivesByPlatform) {
            if (!profile.isLivePlatformEnabled(plat) || rooms.isEmpty()) continue
            val maxHeat = rooms.maxOfOrNull { it.viewerCount ?: it.popularity ?: 0L } ?: 10_000L
            val scoredLives = ArrayList<FeedMixScheduler.ScoredLive>()
            for (room in rooms) {
                if (!room.status.isLive) continue
                val (blocked, _) = dedupManager.isLiveRoomBlocked(room, extraExcludeKeywords = excludeKwSet)
                if (blocked) {
                    dedupFilteredCount.incrementAndGet()
                    continue
                }
                val cls = ContentClassifier.classifyLiveRoom(room)
                if (cls.primaryCategory in excLiveInterests && cls.confidence >= 0.5) {
                    hardFilteredCount.incrementAndGet()
                    continue
                }
                val explicitLive = if (posLiveInterests.isEmpty()) {
                    0.55
                } else {
                    var best = 0.0
                    for ((interest, strength) in posLiveInterests) {
                        val c = cls.confidenceFor(interest)
                        if (c > 0.0) best = maxOf(best, c * (strength / 100.0))
                    }
                    best
                }
                if (posLiveInterests.isNotEmpty() && profile.strictness == RecommendationStrictness.STRICT && explicitLive < 0.35) {
                    hardFilteredCount.incrementAndGet()
                    continue
                }
                val anchorAff = interestManager.scoreAuthorAffinity(
                    profile,
                    ContentIdentity.canonicalLiveAnchorId(room),
                    room.anchorUid,
                )
                val qScore = ContentQualityScorer.scoreLiveRoom(room, maxHeat, anchorAff)
                val total = (explicitLive * 0.50 + qScore * 0.35 + anchorAff * 0.15).coerceIn(0.0, 1.0)
                val reason = when {
                    posLiveInterests.containsKey(cls.primaryCategory) -> "你选择了「${cls.primaryCategory}」直播"
                    anchorAff >= 0.72 -> "来自你偏好的主播"
                    else -> "${plat.displayName} 热门在播"
                }
                scoredLives.add(FeedMixScheduler.ScoredLive(room, cls, total, reason))
            }
            if (scoredLives.isNotEmpty()) {
                scoredLivesByPlat[plat] = scoredLives.sortedByDescending { it.relevanceScore }
            }
        }

        val mixed = mixScheduler.scheduleMixedBatch(
            videosByPlatform = scoredVideosByPlat,
            livesByPlatform = scoredLivesByPlat,
            profile = profile,
            liveRatioPercent = liveRatioPercent,
            targetTotalCount = targetCount,
        )

        // Mark dispatched in session immediately so concurrent callers never double-dispatch
        for (item in mixed) {
            when (item) {
                is FeedMixScheduler.MixedFeedItem.VideoEntry -> dedupManager.markVideoDispatched(item.video)
                is FeedMixScheduler.MixedFeedItem.LiveEntry -> dedupManager.markLiveRoomDispatched(item.room)
            }
        }
        return mixed
    }

    fun diagnosticsSnapshot(profile: RecommendationProfile): DiagnosticsSnapshot = DiagnosticsSnapshot(
        activeProfileName = profile.name,
        recallCountsByPlatform = recallCountsByPlatform.toMap(),
        lastRecallLatencyMs = lastRecallLatencyMs.get(),
        hardFilteredCount = hardFilteredCount.get(),
        dedupFilteredCount = dedupFilteredCount.get(),
        targetLiveRatioPercent = profile.homeLiveRatioPercent,
        actualLiveRatioPercent = (mixScheduler.actualLiveRatioInWindow() * 100.0).toInt(),
        actualVideoPlatformShares = mixScheduler.actualVideoPlatformShares(),
        aiMetrics = aiCalibrator?.metrics(),
        recentWindowSampleCount = mixScheduler.recentWindowSize(),
        actualCombinedPlatformShares = mixScheduler.actualCombinedPlatformShares(),
    )

    private fun computeExplicitVideoMatch(
        video: BiliVideoItem,
        cls: ContentClassifier.ClassificationResult,
        profile: RecommendationProfile,
        positiveCats: Map<String, Int>,
    ): Triple<Double, String?, String?> {
        var bestCatScore = 0.0
        var bestCatName: String? = null
        for ((cat, strength) in positiveCats) {
            val conf = cls.confidenceFor(cat)
            if (conf > 0.0) {
                val weighted = conf * (0.4 + 0.6 * (strength / 100.0))
                if (weighted > bestCatScore) {
                    bestCatScore = weighted
                    bestCatName = cat
                }
            }
        }
        val titleDescLower = "${video.title} ${video.desc} ${video.tname}".lowercase(Locale.ROOT)
        var matchedKw: String? = null
        for (kw in profile.includeKeywords) {
            val clean = kw.trim().lowercase(Locale.ROOT)
            if (clean.isNotBlank() && titleDescLower.contains(clean)) {
                matchedKw = kw.trim()
                break
            }
        }
        val kwScore = if (matchedKw != null) 0.90 else 0.0
        return Triple(maxOf(bestCatScore, kwScore).coerceIn(0.0, 1.0), bestCatName, matchedKw)
    }

    private fun buildExplainableVideoReason(
        aiAssess: AiRecommendationCalibrator.AiItemAssessment?,
        matchedCat: String?,
        matchedKw: String?,
        authorPreferred: Boolean,
        behaviorScore: Double,
        authorAffinity: Double,
        freshness: Double,
        isExplore: Boolean,
        primaryCategory: String,
    ): String = when {
        aiAssess != null && aiAssess.reason.isNotBlank() -> "AI 校准 · ${aiAssess.reason}"
        matchedKw != null -> "命中你关注的「$matchedKw」"
        authorPreferred -> "来自你偏好的作者"
        matchedCat != null -> "你选择了「$matchedCat」"
        authorAffinity >= 0.72 -> "来自你常看的作者"
        behaviorScore >= 0.72 -> "根据你近期观看兴趣推荐"
        isExplore -> "来自新领域探索 · $primaryCategory"
        freshness >= 0.90 -> "当前「$primaryCategory」最新发布"
        else -> "「$primaryCategory」优质推荐"
    }

    private fun pickWeightedCategories(positiveCats: Map<String, Int>, maxSlots: Int): List<String> {
        if (positiveCats.isEmpty()) return emptyList()
        val sorted = positiveCats.entries.sortedByDescending { it.value }.map { it.key }
        if (sorted.size <= maxSlots) return sorted
        // Always include top-2 highest-strength categories + rotate remaining categories fairly via cursor
        val fixed = sorted.take(2)
        val rest = sorted.drop(2)
        val rot = nextCursor("cat_rotation", rest.size.coerceAtLeast(1)) - 1
        val extras = (0 until (maxSlots - fixed.size)).map { idx ->
            rest[(rot + idx) % rest.size]
        }
        return (fixed + extras).distinct()
    }
}
