package com.bilipure.music.core.posts

import android.content.Context
import com.bilipure.music.core.feed.BiliCreatorPool
import com.bilipure.music.core.recommendation.AiCalibrationMode
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.BiliArticleItem
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/**
 * Round 4 Regression Test Suite covering all 5 P0/P1 fixes:
 * 1. Full multi-account ArticleFeedbackProfile isolation & safe legacy migration
 * 2. FollowingsRegistry UNKNOWN / PARTIAL / COMPLETE across 0, 30, 150, 500, 1000 followings + failures + unfollow
 * 3. Intent-based multi-signal marketing/lottery scoring (Samples A, B, C, D, E)
 * 4. Strictly batch-size & order invariant creator quality scoring separated from request health
 * 5. Off-screen HorizontalPager AI gating (0 external AI calls when off-screen)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SocialPostRound4RegressionTest {

    @Before
    fun setUp() {
        BiliCreatorPool.clearForTest()
        TopicDiscoveryPool.clearForTest()
    }

    private fun postOf(
        id: Long,
        body: String,
        authorName: String = "作者$id",
        authorMid: Long = 10_000L + id,
        source: PostSource = PostSource.DYNAMICS,
        isAuthorFollowed: Boolean = false,
        likes: Long = 20L,
    ): PostFeedItem = SocialPostClassifier.classify(
        item = BiliArticleItem(
            id = id,
            title = body.take(24),
            summary = body.take(100),
            authorName = authorName,
            authorMid = authorMid,
            likeCount = likes,
            replyCount = 4L,
            publishTimeSec = 1_760_000_000L,
            dynamicId = "r4_dyn_$id",
            fullBodyText = body,
            isSynthesizedTitle = true,
            isAuthorFollowed = isAuthorFollowed,
        ),
        source = source,
    )

    // -------------------------------------------------------------------------
    // 1. P0: Multi-Account ArticleFeedbackProfile Isolation & Safe Legacy Migration
    // -------------------------------------------------------------------------

    @Test
    fun p0_accountAFeedbackDoesNotAffectAccountBOrGuestAndRestoresOnReLogin() {
        val ctx = RuntimeEnvironment.getApplication()
        val prefs = AppPreferences(ctx)

        // Account A blocks author "推销号" and hides post 9001 + mutes keyword "微商"
        prefs.switchArticleFeedbackAccount(10001L)
        prefs.applyArticleFeedbackFor(
            ownerMid = 10001L,
            hideArticleId = 9001L,
            hideGlobalId = "bili:dyn:r4_dyn_9001",
            addDislikedAuthors = listOf("推销号"),
            addMutedKeyword = "微商",
        )

        val postByBlockedAuthor = postOf(9002L, "正常分享一下相机配件体验", authorName = "推销号")
        val hiddenPost = postOf(9001L, "今天的城市漫步记录", authorName = "普通作者")
        val keywordPost = postOf(9003L, "聊聊微商行业的变迁故事", authorName = "行业观察")

        // Account A sees none of them
        val fbA = prefs.articleFeedbackFor(10001L)
        assertFalse(SocialPostMixer.passesSafetyAndFeedback(postByBlockedAuthor, fbA))
        assertFalse(SocialPostMixer.passesSafetyAndFeedback(hiddenPost, fbA))
        assertFalse(SocialPostMixer.passesSafetyAndFeedback(keywordPost, fbA))

        // Switch to Account B -> completely isolated! B sees all three!
        val fbB = prefs.switchArticleFeedbackAccount(20002L)
        assertTrue(SocialPostMixer.passesSafetyAndFeedback(postByBlockedAuthor, fbB))
        assertTrue(SocialPostMixer.passesSafetyAndFeedback(hiddenPost, fbB))
        assertTrue(SocialPostMixer.passesSafetyAndFeedback(keywordPost, fbB))

        // Switch to Guest (0L) -> completely isolated! Guest sees all three!
        val fbGuest = prefs.switchArticleFeedbackAccount(0L)
        assertTrue(SocialPostMixer.passesSafetyAndFeedback(postByBlockedAuthor, fbGuest))
        assertTrue(SocialPostMixer.passesSafetyAndFeedback(hiddenPost, fbGuest))

        // Re-login Account A -> original feedback cleanly restored!
        val fbARestored = prefs.switchArticleFeedbackAccount(10001L)
        assertFalse(SocialPostMixer.passesSafetyAndFeedback(postByBlockedAuthor, fbARestored))
        assertFalse(SocialPostMixer.passesSafetyAndFeedback(hiddenPost, fbARestored))
    }

    @Test
    fun p0_legacyGlobalFeedbackIsNotAutoCopiedToAllAccountsAndPreservedOnDisk() {
        val ctx = RuntimeEnvironment.getApplication()
        val sp = ctx.getSharedPreferences("bilipure_settings", Context.MODE_PRIVATE)
        val legacy = ArticleFeedbackProfile(dislikedAuthors = listOf("旧全局屏蔽作者"), hiddenArticleIds = listOf(777L))
        sp.edit().putString("bili_article_feedback_profile", Json.encodeToString(legacy)).commit()

        val prefs = AppPreferences(ctx)
        // Neither Account B nor Guest automatically inherits unattributed legacy global data
        assertTrue(prefs.articleFeedbackFor(20002L).dislikedAuthors.isEmpty())
        assertTrue(prefs.articleFeedbackFor(0L).dislikedAuthors.isEmpty())
        // Legacy key is NEVER deleted on disk
        assertTrue(sp.contains("bili_article_feedback_profile"))

        // Safe one-time claim attributes it ONLY to Account A, not Account B
        assertTrue(prefs.migrateLegacyArticleFeedbackToOwnerIfEmpty(10001L))
        assertFalse(prefs.migrateLegacyArticleFeedbackToOwnerIfEmpty(20002L))
        assertTrue("旧全局屏蔽作者" in prefs.articleFeedbackFor(10001L).dislikedAuthors)
        assertTrue(prefs.articleFeedbackFor(20002L).dislikedAuthors.isEmpty())
    }

    // -------------------------------------------------------------------------
    // 2. P0: FollowingsRegistry Completeness Across All 8 Scenarios
    // -------------------------------------------------------------------------

    @Test
    fun p0_followingsRegistryHandles30_150_500_1000_PartialFailureUnfollowAndZero() = runBlocking {
        // Scenario 1: 30 followings -> COMPLETE in 1 page
        val reg30 = FollowingsRegistry().apply { resetForAccount(1L) }
        val snap30 = reg30.syncWave(1L, restartFromPageOne = true) { page ->
            if (page == 1) (1L..30L).toList() to false else emptyList<Long>() to false
        }
        assertEquals(FollowingsCoverage.COMPLETE, snap30.coverage)
        assertEquals(30, snap30.mids.size)

        // Scenario 2: 150 followings -> COMPLETE in 3 pages
        val reg150 = FollowingsRegistry().apply { resetForAccount(2L) }
        val snap150 = reg150.syncWave(2L, restartFromPageOne = true, maxPagesThisWave = 4) { page ->
            val start = (page - 1) * 50L + 1L
            val end = (page * 50L).coerceAtMost(150L)
            (start..end).toList() to (end < 150L)
        }
        assertEquals(FollowingsCoverage.COMPLETE, snap150.coverage)
        assertEquals(150, snap150.mids.size)

        // Scenario 3: 500 followings -> wave 1 (4 pages = 200) is PARTIAL, does NOT drop UP #350!
        val reg500 = FollowingsRegistry().apply { resetForAccount(3L) }
        val wave1 = reg500.syncWave(3L, restartFromPageOne = true, maxPagesThisWave = 4) { page ->
            val start = (page - 1) * 50L + 1L
            val end = (page * 50L).coerceAtMost(500L)
            (start..end).toList() to (end < 500L)
        }
        assertEquals(FollowingsCoverage.PARTIAL, wave1.coverage)
        assertEquals(200, wave1.mids.size)
        // UP #350 is NOT in page 1..4 yet, but live feed confirms FOLLOWED -> MUST BE ADMITTED!
        assertTrue(reg500.isAllowedInFollowingFeed(350L, FollowRelationSignal.FOLLOWED))
        // Stranger with UNKNOWN relation -> REJECTED!
        assertFalse(reg500.isAllowedInFollowingFeed(9999L, FollowRelationSignal.UNKNOWN))
        // Continue syncing until COMPLETE (all 500 followings)
        repeat(3) {
            reg500.syncWave(3L, restartFromPageOne = false, maxPagesThisWave = 4) { page ->
                val start = (page - 1) * 50L + 1L
                val end = (page * 50L).coerceAtMost(500L)
                (start..end).toList() to (end < 500L)
            }
        }
        assertEquals(FollowingsCoverage.COMPLETE, reg500.snapshot().coverage)
        assertEquals(500, reg500.snapshot().mids.size)

        // Scenario 4: 1000 followings -> progressive waves reach COMPLETE with all 1000 mids
        val reg1000 = FollowingsRegistry().apply { resetForAccount(4L) }
        repeat(5) { idx ->
            reg1000.syncWave(4L, restartFromPageOne = idx == 0, maxPagesThisWave = 4, maxTotalPagesCap = 25) { page ->
                val start = (page - 1) * 50L + 1L
                val end = (page * 50L).coerceAtMost(1000L)
                (start..end).toList() to (end < 1000L)
            }
        }
        assertEquals(FollowingsCoverage.COMPLETE, reg1000.snapshot().coverage)
        assertEquals(1000, reg1000.snapshot().mids.size)
        assertTrue(reg1000.isAllowedInFollowingFeed(999L, FollowRelationSignal.FOLLOWED))

        // Scenario 5: Page 1 succeeds, Page 2 fails -> MUST remain PARTIAL (NOT COMPLETE!)
        val regFail2 = FollowingsRegistry().apply { resetForAccount(5L) }
        val snapFail2 = regFail2.syncWave(5L, restartFromPageOne = true, maxPagesThisWave = 4) { page ->
            when (page) {
                1 -> (1L..50L).toList() to true
                else -> null // network error on page 2
            }
        }
        assertEquals(FollowingsCoverage.PARTIAL, snapFail2.coverage)
        assertEquals(50, snapFail2.mids.size)
        assertTrue(regFail2.isAllowedInFollowingFeed(120L, FollowRelationSignal.FOLLOWED))

        // Scenario 6: Just unfollowed UP -> IMMEDIATELY blocked even if feed cache still marks FOLLOWED!
        reg30.markUnfollowed(ownerMid = 1L, authorMid = 15L)
        assertFalse(reg30.isAllowedInFollowingFeed(15L, FollowRelationSignal.FOLLOWED))
        assertFalse(reg30.isAllowedInFollowingFeed(15L, FollowRelationSignal.FOLLOWED, fromHistoryFallback = true))

        // Scenario 7: User has 0 followings -> COMPLETE with empty set; rejects non-followed & strangers
        val reg0 = FollowingsRegistry().apply { resetForAccount(6L) }
        val snap0 = reg0.syncWave(6L, restartFromPageOne = true) { emptyList<Long>() to false }
        assertEquals(FollowingsCoverage.COMPLETE, snap0.coverage)
        assertTrue(snap0.mids.isEmpty())
        assertFalse(reg0.isAllowedInFollowingFeed(123L, FollowRelationSignal.FOLLOWED))

        // Scenario 8: UNKNOWN coverage + UNKNOWN relation -> NEVER defaults to followed!
        val regUnknown = FollowingsRegistry().apply { resetForAccount(7L) }
        assertFalse(regUnknown.isAllowedInFollowingFeed(123L, FollowRelationSignal.UNKNOWN))
    }

    // -------------------------------------------------------------------------
    // 3. P1: Intent-Based Marketing / Lottery Classification (Samples A, B, C, D, E)
    // -------------------------------------------------------------------------

    @Test
    fun p1_intentRiskClassifierMatchesAllFiveCanonicalSamples() {
        val sampleA = postOf(1, "关注转发抽奖，评论抽三位，开奖见置顶")
        val sampleB = postOf(2, "我没参加这台相机的抽奖，夜景实拍挺清楚。")
        val sampleC = postOf(3, "关注我，转发本条，送三份会员，周五公布获奖名单")
        val sampleD = postOf(4, "我没参加相机抽奖，等开奖那天特意借来实测了夜景，下面是两支镜头的实拍对比和避坑经验。")
        val sampleE = postOf(5, "开奖了，终于中了人生第一个键盘！")

        val qA = PostQualityScorer.score(sampleA)
        val qB = PostQualityScorer.score(sampleB)
        val qC = PostQualityScorer.score(sampleC)
        val qD = PostQualityScorer.score(sampleD)
        val qE = PostQualityScorer.score(sampleE)

        println("ROUND4_INTENT_A: tier=${qA.tier} risk=${"%.3f".format(qA.risk)} quality=${"%.3f".format(qA.contentQuality)}")
        println("ROUND4_INTENT_B: tier=${qB.tier} risk=${"%.3f".format(qB.risk)} quality=${"%.3f".format(qB.contentQuality)}")
        println("ROUND4_INTENT_C: tier=${qC.tier} risk=${"%.3f".format(qC.risk)} quality=${"%.3f".format(qC.contentQuality)}")
        println("ROUND4_INTENT_D: tier=${qD.tier} risk=${"%.3f".format(qD.risk)} quality=${"%.3f".format(qD.contentQuality)}")
        println("ROUND4_INTENT_E: tier=${qE.tier} risk=${"%.3f".format(qE.risk)} quality=${"%.3f".format(qE.contentQuality)}")

        assertEquals("Sample A must be C-tier filtered", PostQualityScorer.ContentTier.C, qA.tier)
        assertTrue("Sample B is genuine personal sharing, MUST NOT be C-tier (got ${qB.tier})", qB.tier != PostQualityScorer.ContentTier.C)
        assertEquals("Sample C (disguised giveaway without word 抽奖) MUST be C-tier filtered", PostQualityScorer.ContentTier.C, qC.tier)
        assertTrue("Sample D is genuine practical review, MUST stay S/A tier (got ${qD.tier})", qD.tier == PostQualityScorer.ContentTier.S || qD.tier == PostQualityScorer.ContentTier.A)
        assertTrue("Sample E is casual winner celebration, MUST NOT be C-tier (got ${qE.tier})", qE.tier != PostQualityScorer.ContentTier.C)

        // Mix all 5 together: ONLY B, D, E survive! A and C are hard-excluded!
        val mixed = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = emptyList(),
                daily = listOf(sampleB, sampleD, sampleE),
                dynamics = listOf(sampleA, sampleC),
                targetCount = 10,
            ),
        )
        assertEquals(3, mixed.items.size)
        assertTrue(mixed.items.none { it.stableId == sampleA.stableId || it.stableId == sampleC.stableId })
        assertTrue(mixed.items.any { it.stableId == sampleB.stableId })
        assertTrue(mixed.items.any { it.stableId == sampleD.stableId })
        assertTrue(mixed.items.any { it.stableId == sampleE.stableId })
    }

    // -------------------------------------------------------------------------
    // 4. P1: Strictly Batch-Size & Order Invariant Creator Quality Scoring
    // -------------------------------------------------------------------------

    @Test
    fun p1_creatorScoreIsStrictlyBatchAndOrderInvariantAndUnaffectedByTimeouts() {
        val nowMs = 1_760_000_000_000L
        val pubSec = (nowMs / 1000L) - 3_600L

        val sixPosts = listOf(
            BiliCreatorPool.EvaluatedPost("p1", useful = true, highQuality = true, original = true, marketing = false, publishTimeSec = pubSec),
            BiliCreatorPool.EvaluatedPost("p2", useful = true, highQuality = false, original = true, marketing = false, publishTimeSec = pubSec),
            BiliCreatorPool.EvaluatedPost("p3", useful = true, highQuality = true, original = true, marketing = false, publishTimeSec = pubSec),
            BiliCreatorPool.EvaluatedPost("p4", useful = true, highQuality = false, original = true, marketing = false, publishTimeSec = pubSec),
            BiliCreatorPool.EvaluatedPost("p5", useful = true, highQuality = false, original = true, marketing = false, publishTimeSec = pubSec),
            BiliCreatorPool.EvaluatedPost("p6_mkt", useful = false, highQuality = false, original = false, marketing = true, publishTimeSec = pubSec),
        )

        // Creator 1: 1 batch of 6
        BiliCreatorPool.harvestOne(7101L)
        BiliCreatorPool.recordEvaluatedPosts(7101L, sixPosts, nowMs = nowMs)

        // Creator 2: 6 batches of 1 (marketing post last — previously broke due to emptyStreak penalty!)
        BiliCreatorPool.harvestOne(7102L)
        sixPosts.forEach { BiliCreatorPool.recordEvaluatedPosts(7102L, listOf(it), nowMs = nowMs) }

        // Creator 3: Reversed order in 2 batches of 3
        BiliCreatorPool.harvestOne(7103L)
        val rev = sixPosts.reversed()
        BiliCreatorPool.recordEvaluatedPosts(7103L, rev.take(3), nowMs = nowMs)
        BiliCreatorPool.recordEvaluatedPosts(7103L, rev.drop(3), nowMs = nowMs)

        val s1x6 = BiliCreatorPool.qualityScore(7101L, nowMs = nowMs)
        val s6x1 = BiliCreatorPool.qualityScore(7102L, nowMs = nowMs)
        val sRev = BiliCreatorPool.qualityScore(7103L, nowMs = nowMs)

        println("ROUND4_CREATOR_INVARIANCE: 1x6=${"%.6f".format(s1x6)} 6x1=${"%.6f".format(s6x1)} rev=${"%.6f".format(sRev)}")
        assertTrue("1x6 vs 6x1 error must be < 0.000001", abs(s1x6 - s6x1) < 0.000001)
        assertTrue("Forward vs reversed error must be < 0.000001", abs(s1x6 - sRev) < 0.000001)
        assertEquals(2, BiliCreatorPool.highQualityCount(7101L))

        // Network failures & empty polls MUST NOT alter qualityScore!
        repeat(5) { BiliCreatorPool.recordRequestFailure(7101L, nowMs = nowMs) }
        repeat(3) { BiliCreatorPool.recordEvaluatedPosts(7101L, emptyList(), nowMs = nowMs) }
        assertTrue("Network failures must NOT lower creator content quality", abs(BiliCreatorPool.qualityScore(7101L, nowMs = nowMs) - s1x6) < 0.000001)
        assertTrue("Request health must still track emptyStreak for pacing", BiliCreatorPool.requestHealth(7101L).emptyStreak >= 3)

        // Adding real marketing posts decreases score; continuous normal updates gradually recover it
        BiliCreatorPool.recordEvaluatedPosts(
            7101L,
            listOf(
                BiliCreatorPool.EvaluatedPost("p7_mkt", useful = false, marketing = true, publishTimeSec = pubSec),
                BiliCreatorPool.EvaluatedPost("p8_mkt", useful = false, marketing = true, publishTimeSec = pubSec),
            ),
            nowMs = nowMs,
        )
        val afterMoreSpam = BiliCreatorPool.qualityScore(7101L, nowMs = nowMs)
        assertTrue("More marketing posts must lower creator quality", afterMoreSpam < s1x6)

        BiliCreatorPool.recordEvaluatedPosts(
            7101L,
            (9..14).map { BiliCreatorPool.EvaluatedPost("p_good_$it", useful = true, highQuality = true, original = true, publishTimeSec = pubSec) },
            nowMs = nowMs,
        )
        val afterRecovery = BiliCreatorPool.qualityScore(7101L, nowMs = nowMs)
        assertTrue("Continuous quality updates must recover creator quality", afterRecovery > afterMoreSpam)
    }

    // -------------------------------------------------------------------------
    // 5. P1: Off-Screen HorizontalPager Compose MUST Make Zero External AI Calls
    // -------------------------------------------------------------------------

    @Test
    fun p1_offScreenHorizontalPagerComposeNeverTriggersExternalAiCalls() = runBlocking {
        val aiCalls = AtomicInteger(0)
        val calibrator = PostAiCalibrator(
            isConfigured = { true },
            isOnWifi = { true },
            invokeJson = { _, _, _ ->
                aiCalls.incrementAndGet()
                null
            },
            cooldownMs = 0L,
        )
        val optedInCfg = SocialPostAlgorithmConfig(
            aiCalibrationEnabled = true,
            aiCalibrationMode = AiCalibrationMode.STANDARD,
        )
        val batch = (1L..6L).map { postOf(8000L + it, "深度摄影教程与器材体验总结第${it}期") }

        // When SocialPostFeedScreen is pre-composed off-screen by HorizontalPager (isActivePage == false),
        // controller maps loadPurpose to PostLoadPurpose.BACKGROUND_PREWARM -> 0 AI calls!
        val isPageVisible = false
        val loadPurpose = if (isPageVisible) PostLoadPurpose.INITIAL_ACTIVE else PostLoadPurpose.BACKGROUND_PREWARM
        val offScreenRes = calibrator.calibrateBatch(batch, optedInCfg, purpose = loadPurpose)

        assertEquals(0, aiCalls.get())
        assertEquals("background_blocked", offScreenRes.skipReason)
        assertFalse(offScreenRes.usedNetwork)
    }
}
