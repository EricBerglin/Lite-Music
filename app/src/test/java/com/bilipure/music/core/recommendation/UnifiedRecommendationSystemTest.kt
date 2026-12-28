package com.bilipure.music.core.recommendation

import com.bilipure.music.core.ai.DeepSeekClient
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.live.LiveRoomStatus
import com.bilipure.music.core.recommend.InMemoryRecommendationStore
import com.bilipure.music.core.recommend.RecommendationEngine
import com.bilipure.music.domain.model.BiliVideoItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedRecommendationSystemTest {

    private fun makeVideo(
        bvid: String,
        title: String,
        tname: String = "科技",
        authorName: String = "测试UP",
        authorMid: Long = bvid.hashCode().toLong().and(0xFFFFL) + 100L,
        durationSec: Int = 420,
        viewCount: Long = 20_000L,
        likeCount: Long = 1_200L,
        sourcePlatform: String = "bilibili",
        aiTag: String = "",
    ) = BiliVideoItem(
        bvid = bvid,
        aid = authorMid + 10_000L,
        cid = authorMid + 20_000L,
        title = title,
        desc = "",
        coverUrl = "https://i0.hdslb.com/bfs/archive/$bvid.jpg",
        authorName = authorName,
        authorMid = authorMid,
        durationSec = durationSec,
        viewCount = viewCount,
        likeCount = likeCount,
        replyCount = 120L,
        publishTimeSec = 1_750_000_000L,
        tname = tname,
        aiTag = aiTag,
        sourcePlatform = sourcePlatform,
    )

    private fun makeLive(
        platform: LivePlatform,
        roomId: String,
        title: String = "精彩直播 $roomId",
        areaName: String = "英雄联盟",
        anchorName: String = "主播_$roomId",
        viewerCount: Long = 15_000L,
    ) = LiveRoom(
        platform = platform,
        roomId = roomId,
        title = title,
        anchorName = anchorName,
        anchorUid = roomId.hashCode().toLong().and(0xFFFFL) + 10L,
        areaName = areaName,
        coverUrl = "https://img.example.com/$roomId.jpg",
        status = LiveRoomStatus.LIVE,
        viewerCount = viewerCount,
    )

    private fun createEngine(nowMs: () -> Long = { 1_750_000_000_000L }): UnifiedRecommendationEngine {
        val store = InMemoryRecommendationStore()
        val legacy = RecommendationEngine(store, clock = nowMs)
        legacy.loadFromStoreSync()
        return UnifiedRecommendationEngine(
            legacyEngine = legacy,
            dedupManager = GlobalDeduplicationManager(legacy, clockMs = nowMs),
            interestManager = UserInterestManager(legacy, clockMs = nowMs),
            clockMs = nowMs,
        )
    }

    @Test
    fun acFunOnlyProfileStrictlyBlocksBilibiliAndLives() {
        val engine = createEngine()
        val profile = RecommendationProfile(
            isDefaultMode = false,
            strictness = RecommendationStrictness.BALANCED,
            videoPlatforms = mapOf(
                "bilibili" to PlatformWeightConfig(enabled = false, weight = 0),
                "acfun" to PlatformWeightConfig(enabled = true, weight = 100),
            ),
            livePlatforms = LivePlatform.entries.associate { it.name to PlatformWeightConfig(enabled = false, weight = 0) },
            homeLiveRatioPercent = 0,
        )
        val bili = (1..5).map { makeVideo("BV_B$it", "B站测试视频 $it", sourcePlatform = "bilibili") }
        val acfun = (1..5).map { makeVideo("ac$it", "A站精选视频 $it 独立标题编号${it * 19}", sourcePlatform = "acfun") }
        val lives = mapOf(LivePlatform.BILIBILI to listOf(makeLive(LivePlatform.BILIBILI, "1001")))

        val out = engine.rankAndMixCandidates(
            rawVideosByPlatform = mapOf("bilibili" to bili, "acfun" to acfun),
            rawLivesByPlatform = lives,
            profile = profile,
            liveRatioPercent = 0,
            targetCount = 10,
        )
        assertTrue(out.isNotEmpty())
        assertTrue(out.all { it is FeedMixScheduler.MixedFeedItem.VideoEntry && it.platformKey == "acfun" })
    }

    @Test
    fun pureLiveModeNeverRecyclesExhaustedRoomsViaModulo() {
        val engine = createEngine()
        val profile = RecommendationProfile(
            isDefaultMode = false,
            homeLiveRatioPercent = 100,
            videoPlatforms = mapOf(
                "bilibili" to PlatformWeightConfig(enabled = false, weight = 0),
                "acfun" to PlatformWeightConfig(enabled = false, weight = 0),
            ),
            livePlatforms = mapOf(
                LivePlatform.HUYA.name to PlatformWeightConfig(enabled = true, weight = 60),
                LivePlatform.DOUYU.name to PlatformWeightConfig(enabled = true, weight = 40),
            ),
        )
        val lives = mapOf(
            LivePlatform.HUYA to listOf(makeLive(LivePlatform.HUYA, "h1"), makeLive(LivePlatform.HUYA, "h2")),
            LivePlatform.DOUYU to listOf(makeLive(LivePlatform.DOUYU, "d1")),
        )
        // Ask for 10 items when only 3 unique live rooms exist -> MUST return 3, NEVER recycle via modulo!
        val out = engine.rankAndMixCandidates(
            rawVideosByPlatform = emptyMap(),
            rawLivesByPlatform = lives,
            profile = profile,
            liveRatioPercent = 100,
            targetCount = 10,
        )
        assertEquals(3, out.size)
        assertEquals(3, out.map { it.stableKey }.toSet().size)
    }

    @Test
    fun strictModeDropsZeroScoreOffTopicVideos() {
        val engine = createEngine()
        val profile = RecommendationProfile(
            isDefaultMode = false,
            strictness = RecommendationStrictness.STRICT,
            homeLiveRatioPercent = 0,
            videoCategoryStrengths = mapOf("科技数码" to 95, "娱乐" to 0),
        )
        val candidates = listOf(
            makeVideo("BV_TECH1", "骁龙旗舰芯片深度评测与功耗测试", tname = "数码"),
            makeVideo("BV_TECH2", "Kotlin Android 实战开发架构教程", tname = "科技"),
            makeVideo("BV_OFF1", "明星综艺搞笑名场面大合集", tname = "娱乐"),
            makeVideo("BV_OFF2", "深夜烧烤摊探店吃播", tname = "美食"),
        )
        val out = engine.rankAndMixCandidates(
            rawVideosByPlatform = mapOf("bilibili" to candidates),
            rawLivesByPlatform = emptyMap(),
            profile = profile,
            liveRatioPercent = 0,
            targetCount = 10,
        )
        val bvids = out.mapNotNull { (it as? FeedMixScheduler.MixedFeedItem.VideoEntry)?.video?.bvid }
        assertTrue("BV_TECH1" in bvids)
        assertTrue("BV_TECH2" in bvids)
        assertFalse("BV_OFF1" in bvids)
        assertFalse("BV_OFF2" in bvids)
    }

    @Test
    fun multiFeatureClassifierDisambiguatesCommonPitfalls() {
        // 1. 游戏手机评测 -> 科技数码, NOT 游戏实况
        val phoneReview = makeVideo("BV_P1", "最新游戏手机评测：散热续航与屏幕实测开箱", tname = "数码")
        val cls1 = ContentClassifier.classifyVideo(phoneReview)
        assertEquals("科技数码", cls1.primaryCategory)
        assertTrue(cls1.confidenceFor("游戏") < 0.35)

        // 2. AI 翻唱 -> 音乐, NOT 科技数码
        val aiCover = makeVideo("BV_P2", "【AI翻唱】初音未来演唱经典神曲现场版", tname = "翻唱")
        val cls2 = ContentClassifier.classifyVideo(aiCover)
        assertEquals("音乐", cls2.primaryCategory)
        assertTrue(cls2.confidenceFor("科技数码") < 0.30)

        // 3. Author nickname alone ("科技美学") + AI tag ("AI 精选 · 科技") must NOT force a cooking video into 科技数码
        val cooking = makeVideo(
            bvid = "BV_P3",
            title = "家常红烧肉秘制食谱教程",
            tname = "美食制作",
            authorName = "科技数码达人",
            aiTag = "AI 精选 · 科技数码",
        )
        val cls3 = ContentClassifier.classifyVideo(cooking)
        assertEquals("美食", cls3.primaryCategory)

        // 4. Math exam live stream -> 科技学习, NOT 娱乐聊天
        val studyLive = makeLive(LivePlatform.BILIBILI, "901", title = "考研高数数学刷题自习室直播", areaName = "学习")
        val cls4 = ContentClassifier.classifyLiveRoom(studyLive)
        assertEquals("科技学习", cls4.primaryCategory)
        assertTrue(cls4.confidenceFor("娱乐聊天") < 0.30)
    }

    @Test
    fun watchTimeAccumulatorRejectsSeekInflationAndCountsRealPlayback() {
        var monoClock = 10_000L
        val acc = WatchTimeAccumulator(monotonicClockMs = { monoClock })
        // 100s video
        acc.startSession("bilibili:video:BV_SEEK", durationMs = 100_000L, initialMediaPosMs = 0L)
        acc.onPlaybackState(isPlaying = true, isBuffering = false, mediaPosMs = 0L)

        // Play genuinely for 5 seconds (0s -> 5s)
        for (sec in 1..5) {
            monoClock += 1_000L
            acc.onHeartbeat(sec * 1_000L)
        }
        // User scrubs directly to 95s (skipping 90s of video!)
        acc.onSeekStart(5_000L)
        monoClock += 500L
        acc.onSeekEnd(95_000L)
        // Play 2 more seconds (95s -> 97s)
        for (sec in 96..97) {
            monoClock += 1_000L
            acc.onHeartbeat(sec * 1_000L)
        }
        // Pause for 30 seconds -> must NOT count!
        acc.onPlaybackState(isPlaying = false, isBuffering = false, mediaPosMs = 97_000L)
        monoClock += 30_000L

        val snap = acc.snapshot(97_000L)
        assertEquals(7_000L, snap.effectiveWatchMs)
        assertTrue("Coverage must stay low (~8%), not 97%! Got ${snap.coverageRatio}", snap.coverageRatio < 0.15f)
    }

    @Test
    fun drrPlatformRatioStaysWithinFivePercentOver100Items() {
        val scheduler = FeedMixScheduler()
        val profile = RecommendationProfile(
            isDefaultMode = false,
            homeLiveRatioPercent = 0,
            videoPlatforms = mapOf(
                "bilibili" to PlatformWeightConfig(enabled = true, weight = 70),
                "acfun" to PlatformWeightConfig(enabled = true, weight = 30),
            ),
        )
        val biliScored = (1..90).map { i ->
            val v = makeVideo("BV_$i", "B站独立视频$i", sourcePlatform = "bilibili")
            FeedMixScheduler.ScoredVideo(v, ContentClassifier.classifyVideo(v), 0.8, "测试")
        }
        val acScored = (1..50).map { i ->
            val v = makeVideo("ac$i", "A站独立视频$i", sourcePlatform = "acfun")
            FeedMixScheduler.ScoredVideo(v, ContentClassifier.classifyVideo(v), 0.8, "测试")
        }

        val mixed = scheduler.scheduleMixedBatch(
            videosByPlatform = mapOf("bilibili" to biliScored, "acfun" to acScored),
            livesByPlatform = emptyMap(),
            profile = profile,
            liveRatioPercent = 0,
            targetTotalCount = 100,
        )
        assertEquals(100, mixed.size)
        val biliCount = mixed.count { it.platformKey == "bilibili" }
        val acCount = mixed.count { it.platformKey == "acfun" }
        assertTrue("Expected ~70 Bilibili (±5), got $biliCount", biliCount in 65..75)
        assertTrue("Expected ~30 AcFun (±5), got $acCount", acCount in 25..35)
    }

    @Test
    fun crossPlatformRepostDedupProtectsSeriesEpisodes() {
        val engine = createEngine()
        val biliOriginal = makeVideo("BV_ORIG", "【深度评测】RTX 5090 实测性能功耗全面解析", durationSec = 600, sourcePlatform = "bilibili")
        val acRepost = makeVideo("ac9991", "RTX 5090 实测性能功耗全面解析", durationSec = 602, sourcePlatform = "acfun")
        val ep2 = makeVideo("ac9992", "RTX 5090 实测性能功耗全面解析 第2集", durationSec = 610, sourcePlatform = "acfun")

        engine.dedupManager.markVideoDispatched(biliOriginal)
        assertTrue(engine.dedupManager.isVideoBlocked(acRepost).first)
        assertFalse(engine.dedupManager.isVideoBlocked(ep2).first)
    }

    @Test
    fun aiValidationDropsExplicitRejectsAndIgnoresUnknownOrDuplicateIds() {
        val calibrator = AiRecommendationCalibrator(deepSeek = null)
        val v0 = makeVideo("BV_KEEP", "Kotlin 协程原理深度解析")
        val v1 = makeVideo("BV_REJECT", "震惊！不看后悔的带货视频")
        val idMap = mapOf("v0" to v0, "v1" to v1)

        val rawJson = """
            {
              "items": [
                {"id":"v0","category":"科技数码","topics":["Kotlin"],"relevance":0.95,"confidence":0.92,"clickbaitRisk":0.05,"marketingRisk":0.0,"decision":"keep","reason":"干货教程"},
                {"id":"v0","category":"科技数码","topics":[],"relevance":0.10,"confidence":0.99,"clickbaitRisk":0.9,"marketingRisk":0.9,"decision":"reject","reason":"重复ID应被忽略"},
                {"id":"v1","category":"娱乐","topics":[],"relevance":0.12,"confidence":0.88,"clickbaitRisk":0.92,"marketingRisk":0.85,"decision":"reject","reason":"标题党带货"},
                {"id":"v999","category":"科技数码","topics":[],"relevance":0.99,"confidence":0.99,"clickbaitRisk":0.0,"marketingRisk":0.0,"decision":"keep","reason":"伪造ID应被拒绝"}
              ]
            }
        """.trimIndent()
        val parsed = calibrator.parseAndValidateAssessments(Json.parseToJsonElement(rawJson).jsonObject, idMap)
        assertEquals(2, parsed.size)
        assertEquals(AiRecommendationCalibrator.AiDecision.KEEP, parsed["BV_KEEP"]?.decision)
        assertEquals(AiRecommendationCalibrator.AiDecision.REJECT, parsed["BV_REJECT"]?.decision)
        assertFalse(parsed.containsKey("v999"))
    }

    @Test
    fun profileExportAndParseJsonRoundTripIsSanitized() {
        val orig = RecommendationProfilePresets.focusStudy().copy(
            name = "我的学习方案",
            homeLiveRatioPercent = 12,
            includeKeywords = listOf("Kotlin", "Android"),
            excludeKeywords = listOf("带货", "八卦"),
        )
        val exported = orig.toExportJson()
        val restored = RecommendationProfileStore.parseProfileJson(exported)
        assertTrue(restored != null)
        assertEquals("我的学习方案", restored!!.name)
        assertEquals(12, restored.homeLiveRatioPercent)
        assertEquals(RecommendationStrictness.STRICT, restored.strictness)
        assertEquals(listOf("Kotlin", "Android"), restored.includeKeywords)
        assertEquals(listOf("带货", "八卦"), restored.excludeKeywords)
        assertEquals(0, restored.videoCategoryStrengths["娱乐"])
        assertEquals(95, restored.videoCategoryStrengths["科技数码"])
    }
}
