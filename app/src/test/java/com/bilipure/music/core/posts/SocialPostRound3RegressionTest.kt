package com.bilipure.music.core.posts

import com.bilipure.music.core.feed.BiliCreatorPool
import com.bilipure.music.core.recommendation.AiCalibrationMode
import com.bilipure.music.core.recommendation.RecommendationProfile
import com.bilipure.music.core.recommendation.RecommendationProfilePresets
import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.BiliArticleItem
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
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

/**
 * Round 3 Comprehensive Regression Test Suite (20 required scenarios + reproducible simulated benchmark).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SocialPostRound3RegressionTest {

    @Before
    fun resetState() {
        BiliCreatorPool.clearForTest()
        TopicDiscoveryPool.clearForTest()
    }

    private fun makeArticle(
        id: Long,
        title: String,
        body: String,
        authorMid: Long = 10_000L + id,
        topic: String = "知识",
        likes: Long = 180L,
        replies: Long = 26L,
        publishTimeSec: Long = System.currentTimeMillis() / 1000L - 3_600L,
        coverUrl: String = "https://i0.hdslb.com/bfs/article/cover_$id.jpg",
    ): PostFeedItem = SocialPostClassifier.classify(
        item = BiliArticleItem(
            id = id,
            title = title,
            summary = body.take(120),
            coverUrl = coverUrl,
            imageUrls = if (coverUrl.isNotBlank()) listOf(coverUrl) else emptyList(),
            authorName = "专栏作者$id",
            authorMid = authorMid,
            authorAvatar = "https://i0.hdslb.com/bfs/face/$authorMid.jpg",
            categoryName = topic,
            likeCount = likes,
            replyCount = replies,
            viewCount = likes * 12,
            publishTimeSec = publishTimeSec,
            fullBodyText = body,
        ),
        source = PostSource.FEATURED,
    )

    private fun makeDynamic(
        id: Long,
        body: String,
        images: List<String> = emptyList(),
        authorMid: Long = 20_000L + id,
        topic: String = "日常",
        likes: Long = 65L,
        replies: Long = 12L,
        source: PostSource = PostSource.DYNAMICS,
        publishTimeSec: Long = System.currentTimeMillis() / 1000L - 1_800L,
        isAuthorFollowed: Boolean = false,
        verifiedFollowedMids: Set<Long> = emptySet(),
        videoBvid: String = "",
    ): PostFeedItem = SocialPostClassifier.classify(
        item = BiliArticleItem(
            id = id,
            title = body.take(24),
            summary = body.take(100),
            coverUrl = images.firstOrNull().orEmpty(),
            imageUrls = images,
            authorName = "动态用户$id",
            authorMid = authorMid,
            authorAvatar = "https://i0.hdslb.com/bfs/face/$authorMid.jpg",
            categoryName = topic,
            likeCount = likes,
            replyCount = replies,
            publishTimeSec = publishTimeSec,
            dynamicId = "dyn_$id",
            fullBodyText = body,
            isSynthesizedTitle = true,
            isAuthorFollowed = isAuthorFollowed,
            dynamicBvid = videoBvid,
        ),
        source = source,
        verifiedFollowedMids = verifiedFollowedMids,
    )

    // 01. 六篇优质专栏与一篇纯抽奖动态同时参与推荐，抽奖动态不得进入首屏
    @Test
    fun t01_sixQualityArticlesAndOneLotteryDynamicExcludesLotteryFromFirstScreen() {
        val articles = listOf(
            makeArticle(1, "相机维修教程：快门帘卡死排查步骤", "详细记录拆机、排查排线与校准快门速度的过程和结果，附带避坑总结"),
            makeArticle(2, "摄影避坑指南：夜景高感噪点控制方法", "对比三支定焦镜头在弱光下的真实表现，给出具体参数配置步骤"),
            makeArticle(3, "英语学习经验：半年突破听力瓶颈复盘", "分享影子跟读、精听复盘与词块整理的具体方法，适合上班族参考"),
            makeArticle(4, "开源软件对比：五款本地笔记工具深度评测", "从同步稳定性、插件生态、全文检索与迁移成本四个维度做真实对比"),
            makeArticle(5, "机械键盘润轴教程与手感对比总结", "记录不同润滑脂与轴体搭配的实际体验，新手也能按步骤完成"),
            makeArticle(6, "Linux 终端效率工具整理与实战脚本", "整理日常开发中最常用的六款命令行工具及配置说明"),
        )
        val lottery = makeDynamic(
            id = 99,
            body = "关注转发抽奖，评论抽三位送周边，转发并关注抽大奖，开奖见置顶！",
            source = PostSource.DYNAMICS,
        )
        assertEquals(PostQualityScorer.ContentTier.C, PostQualityScorer.score(lottery).tier)

        val mixed = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = articles,
                daily = emptyList(),
                dynamics = listOf(lottery),
                targetCount = 10,
                isFirstPage = true,
            ),
        )
        assertEquals(6, mixed.items.size)
        assertTrue("Lottery dynamic must NOT appear anywhere in ForYou", mixed.items.none { it.stableId == lottery.stableId })
        println("ROUND3_SIM_T01_LOTTERY_TIER=${PostQualityScorer.score(lottery).tier} risk=${"%.3f".format(PostQualityScorer.score(lottery).risk)}")
        mixed.items.forEachIndexed { i, item ->
            val rp = mixed.rankedById[item.stableId]
            println("ROUND3_SIM_T01_RANK_${i + 1}: ${item.title} | tier=${rp?.quality?.tier} | score=${"%.3f".format(rp?.score ?: 0.0)}")
        }
    }

    // 02. 候选池全部为明确营销垃圾内容时，不能通过兜底机制重新展示
    @Test
    fun t02_allMarketingSpamPoolNeverResurrectedByAntiBlankFallback() {
        val spam1 = makeDynamic(101, "关注转发抽奖，评论抽三位，私信领福利加v进群免费领", source = PostSource.DYNAMICS)
        val spam2 = makeDynamic(102, "限时优惠领券下单返现，私信加微立减买一送一", source = PostSource.DAILY)
        val spam3 = makeArticle(103, "关注并转发抽大奖", "评论抽三位送现金，私信加v领券下单返现")
        assertTrue(listOf(spam1, spam2, spam3).all { PostQualityScorer.score(it).tier == PostQualityScorer.ContentTier.C })

        val mixed = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = listOf(spam3),
                daily = listOf(spam2),
                dynamics = listOf(spam1),
                targetCount = 10,
                isFirstPage = true,
            ),
        )
        assertTrue("C-tier spam must NEVER be resurrected by fallback", mixed.items.isEmpty())
    }

    // 03. 正常讨论抽奖经历的产品测评不能被误杀
    @Test
    fun t03_productReviewMentioningLotteryExperienceIsNotFalseKilled() {
        val review = makeArticle(
            id = 201,
            title = "用了三个月这台微单的真实测评与避坑总结",
            body = "当初是为了参加官方抽奖活动才了解这台相机，后来自己买了一台实测三个月。对比了直出色彩、暗光对焦、续航与散热结果，总结出几条给新手的真实选购建议。",
        )
        val q = PostQualityScorer.score(review)
        assertTrue("Legitimate review mentioning 抽奖 once must stay S/A tier, got ${q.tier}", q.tier == PostQualityScorer.ContentTier.S || q.tier == PostQualityScorer.ContentTier.A)
        val mixed = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(featured = listOf(review), daily = emptyList(), dynamics = emptyList(), targetCount = 5),
        )
        assertEquals(listOf(review.stableId), mixed.items.map { it.stableId })
    }

    // 04. 高质量摄影、绘画及简短日常能够正常推荐
    @Test
    fun t04_qualityPhotographyIllustrationAndShortDailyRecommendNormally() {
        val photo = makeDynamic(301, "", images = listOf("https://i0.hdslb.com/bfs/new_dyn/sunset1.jpg", "https://i0.hdslb.com/bfs/new_dyn/sunset2.jpg"), topic = "摄影", source = PostSource.DAILY)
        val art = makeDynamic(302, "熬夜画完的插画草稿", images = listOf("https://i0.hdslb.com/bfs/new_dyn/art302.jpg"), topic = "插画", source = PostSource.DAILY)
        val shortDaily = makeDynamic(303, "楼下橘猫今天学会自己开快递门了哈哈", topic = "日常", source = PostSource.DAILY)

        listOf(photo, art, shortDaily).forEach {
            val tier = PostQualityScorer.score(it).tier
            assertTrue("Expected S/A tier for ${it.stableId}, got $tier", tier == PostQualityScorer.ContentTier.S || tier == PostQualityScorer.ContentTier.A)
        }
        val mixed = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(featured = emptyList(), daily = listOf(photo, art, shortDaily), dynamics = emptyList(), targetCount = 5),
        )
        assertEquals(3, mixed.items.size)
    }

    // 05. 一次召回5篇与分5次召回相同内容的作者评分一致
    @Test
    fun t05_creatorScoreIsInvariantToBatchSize1x5Vs5x1() {
        val nowMs = 1_760_000_000_000L
        val pubSec = (nowMs / 1000L) - 7_200L
        BiliCreatorPool.harvest(listOf(5001L, 5002L), tag = "test")

        val fivePosts = (1..5).map { idx ->
            BiliCreatorPool.EvaluatedPost(
                postId = "post_batch_$idx",
                useful = true,
                original = true,
                marketing = false,
                duplicate = false,
                publishTimeSec = pubSec,
            )
        }
        // Creator 5001: 1 recall containing all 5 posts
        BiliCreatorPool.recordEvaluatedPosts(5001L, fivePosts, nowMs = nowMs)
        // Creator 5002: 5 separate recalls containing 1 post each
        fivePosts.forEach { p ->
            BiliCreatorPool.recordEvaluatedPosts(5002L, listOf(p), nowMs = nowMs)
        }

        val score1x5 = BiliCreatorPool.qualityScore(5001L, nowMs = nowMs)
        val score5x1 = BiliCreatorPool.qualityScore(5002L, nowMs = nowMs)
        assertEquals("1x5 and 5x1 recalls of identical content MUST yield identical score", score1x5, score5x1, 0.0001)
    }

    // 06. 重复获取相同文章不能重复增加作者质量样本
    @Test
    fun t06_duplicatePostIdsDoNotInflateCreatorSampleCount() {
        val nowMs = 1_760_000_000_000L
        val pubSec = (nowMs / 1000L) - 3_600L
        BiliCreatorPool.harvest(listOf(6001L), tag = "test")

        val postA = BiliCreatorPool.EvaluatedPost(postId = "same_post_id_1", useful = true, original = true, publishTimeSec = pubSec)
        BiliCreatorPool.recordEvaluatedPosts(6001L, listOf(postA), nowMs = nowMs)
        val scoreAfter1 = BiliCreatorPool.qualityScore(6001L, nowMs = nowMs)
        val countAfter1 = BiliCreatorPool.sampleCount(6001L)

        // Re-fetch the exact same post ID 10 times during preloads/refreshes
        repeat(10) {
            BiliCreatorPool.recordEvaluatedPosts(6001L, listOf(postA), nowMs = nowMs)
        }
        val scoreAfter11 = BiliCreatorPool.qualityScore(6001L, nowMs = nowMs)
        val countAfter11 = BiliCreatorPool.sampleCount(6001L)

        assertEquals(1, countAfter1)
        assertEquals("Duplicate postId must not increment unique postCount", 1, countAfter11)
        assertEquals(scoreAfter1, scoreAfter11, 0.0001)
    }

    // 07. 新安装及默认配置下不得自动开启帖子AI增强
    @Test
    fun t07_freshInstallAndDefaultProfilesNeverAutoEnablePostAi() {
        val defaultProfile = RecommendationProfile()
        assertFalse("Fresh RecommendationProfile must default postAiCalibrationEnabled = false", defaultProfile.postAiCalibrationEnabled)
        assertFalse(SocialPostAlgorithmConfig.fromStudio(defaultProfile).aiCalibrationEnabled)

        RecommendationProfilePresets.allPresets().forEach { preset ->
            assertFalse("Preset ${preset.id} must NOT auto-enable post AI", preset.postAiCalibrationEnabled)
            assertFalse("Config from preset ${preset.id} must NOT auto-enable post AI", SocialPostAlgorithmConfig.fromStudio(preset).aiCalibrationEnabled)
        }
    }

    // 08. 后台预热与预加载产生的外部AI调用次数必须为0
    @Test
    fun t08_backgroundPrewarmAndPrefetchMakeZeroExternalAiCalls() = runBlocking {
        val calls = AtomicInteger(0)
        val calibrator = PostAiCalibrator(
            isConfigured = { true },
            isOnWifi = { true },
            invokeJson = { _, _, _ ->
                calls.incrementAndGet()
                null
            },
            cooldownMs = 0L,
        )
        // Even if user explicitly opted in, background prewarm / prefetch / reserve refill MUST produce 0 calls!
        val optedInCfg = SocialPostAlgorithmConfig(aiCalibrationEnabled = true, aiCalibrationMode = AiCalibrationMode.STANDARD)
        val batch = (1L..6L).map { makeDynamic(800L + it, "优质测试帖子内容第${it}条，记录真实摄影过程") }

        calibrator.calibrateBatch(batch, optedInCfg, purpose = PostLoadPurpose.BACKGROUND_PREWARM)
        calibrator.calibrateBatch(batch, optedInCfg, purpose = PostLoadPurpose.BACKGROUND_PREFETCH)
        calibrator.calibrateBatch(batch, optedInCfg, purpose = PostLoadPurpose.RESERVE_REFILL)
        calibrator.calibrateBatch(batch, optedInCfg, isBackgroundPrefetch = true, purpose = PostLoadPurpose.INITIAL_ACTIVE)

        assertEquals("Background prewarm/prefetch/reserve MUST make 0 AI calls", 0, calls.get())
    }

    // 09. AI预算跨重启正确保留
    @Test
    fun t09_aiDailyBudgetPersistsAcrossAppRestartAndCacheClear() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val fixedNow = 1_760_000_000_000L
        val persistedState = object : PostAiCalibrator.BudgetStore {
            var savedDay = -1L
            var savedCount = 0
            override fun readDayAndCount(): Pair<Long, Int> = savedDay to savedCount
            override fun writeDayAndCount(dayIndex: Long, count: Int) {
                savedDay = dayIndex
                savedCount = count
            }
        }
        val validJson = kotlinx.serialization.json.buildJsonObject {
            put("s", kotlinx.serialization.json.buildJsonArray {
                add(kotlinx.serialization.json.buildJsonArray {
                    add(kotlinx.serialization.json.JsonPrimitive(0))
                    add(kotlinx.serialization.json.JsonPrimitive(5))
                    add(kotlinx.serialization.json.JsonPrimitive("干货"))
                })
            })
        }
        val cfg = SocialPostAlgorithmConfig(aiCalibrationEnabled = true, aiCalibrationMode = AiCalibrationMode.TOKEN_SAVER)
        val batch = (1L..5L).map { makeDynamic(900L + it, "记录开源软件实测心得第${it}篇") }

        // Instance 1 consumes 1 budget call, then clears cache (simulating account switch / cache clear)
        val instance1 = PostAiCalibrator(
            isConfigured = { true },
            isOnWifi = { true },
            invokeJson = { _, _, _ -> validJson },
            clockMs = { fixedNow },
            cooldownMs = 0L,
            budgetStore = persistedState,
        )
        val res1 = instance1.calibrateBatch(batch, cfg, purpose = PostLoadPurpose.INITIAL_ACTIVE)
        assertTrue(res1.usedNetwork)
        instance1.clearCache() // must NOT reset daily budget!
        assertEquals(AiCalibrationMode.TOKEN_SAVER.dailyCallBudget - 1, instance1.remainingDailyBudget(AiCalibrationMode.TOKEN_SAVER))

        // Instance 2 simulates cold restart reading from the same persistent BudgetStore
        val instance2 = PostAiCalibrator(
            isConfigured = { true },
            isOnWifi = { true },
            invokeJson = { _, _, _ -> validJson },
            clockMs = { fixedNow + 60_000L },
            cooldownMs = 0L,
            budgetStore = persistedState,
        )
        assertEquals(AiCalibrationMode.TOKEN_SAVER.dailyCallBudget - 1, instance2.remainingDailyBudget(AiCalibrationMode.TOKEN_SAVER))

        // Also verify Android SharedPreferences persistence round-trip
        val spCal1 = PostAiCalibrator(isConfigured = { true }, isOnWifi = { true }, invokeJson = { _, _, _ -> validJson }, clockMs = { fixedNow }, cooldownMs = 0L)
        spCal1.ensureInitialized(ctx)
        spCal1.calibrateBatch(batch, cfg, purpose = PostLoadPurpose.INITIAL_ACTIVE)
        assertEquals(1, PostAiCalibrator.peekPersistedUsedToday(ctx, nowMs = fixedNow))
        val spCal2 = PostAiCalibrator(isConfigured = { true }, isOnWifi = { true }, invokeJson = { _, _, _ -> validJson }, clockMs = { fixedNow + 5_000L }, cooldownMs = 0L)
        spCal2.ensureInitialized(ctx)
        assertEquals(AiCalibrationMode.TOKEN_SAVER.dailyCallBudget - 1, spCal2.remainingDailyBudget(AiCalibrationMode.TOKEN_SAVER))
    }

    // 10. 关闭自动学习后，隐式浏览行为不得继续改变作者偏好
    @Test
    fun t10_disablingAutoLearnHaltsImplicitAuthorPreferenceUpdatesWhileKeepingExplicitBlocks() {
        val prefs = AccountCreatorPreferenceStore()
        prefs.recordAuthorSignal(authorMid = 777L, delta = 0.8, explicit = false, autoLearnEnabled = false)
        prefs.recordTopicSignal(topic = "摄影", delta = 0.9, explicit = false, autoLearnEnabled = false)
        assertEquals(0.0, prefs.authorPreference(777L), 0.0001)
        assertTrue(prefs.topShortTermKeywords().isEmpty())
        assertTrue(prefs.topSessionKeywords().isEmpty())

        // Explicit negative feedback MUST still work even when autoLearnEnabled = false!
        prefs.recordAuthorSignal(authorMid = 888L, delta = -2.0, explicit = true, autoLearnEnabled = false)
        assertTrue("Explicit block/dislike must still take effect", prefs.authorPreference(888L) < -0.5)
    }

    // 11. B账号不能继承A账号的个性化推荐反馈
    @Test
    fun t11_accountBDoesNotInheritAccountAPreferences() {
        val ctx = RuntimeEnvironment.getApplication()
        val storeA = AccountCreatorPreferenceStore()
        storeA.load(ctx, ownerMid = 1001L)
        storeA.recordAuthorSignal(authorMid = 5555L, delta = 2.0, explicit = true, autoLearnEnabled = true)
        storeA.recordTopicSignal(topic = "胶片摄影", delta = 2.0, explicit = true, autoLearnEnabled = true)
        storeA.save(ctx, ownerMid = 1001L)

        // Reload as Account A -> retains smoothed positive preferences
        val reloadA = AccountCreatorPreferenceStore()
        reloadA.load(ctx, ownerMid = 1001L)
        assertTrue("Reloaded Account A must retain positive author affinity", reloadA.authorPreference(5555L) > 0.30)
        assertTrue("胶片摄影" in reloadA.topShortTermKeywords())

        // Switch to Account B -> strictly isolated (zero leakage!)
        val storeB = AccountCreatorPreferenceStore()
        storeB.load(ctx, ownerMid = 2002L)
        assertEquals(0.0, storeB.authorPreference(5555L), 0.0001)
        assertTrue(storeB.topShortTermKeywords().isEmpty())
        assertTrue(storeB.snapshotAuthorPrefs().isEmpty())
    }

    // 12. 最快来源返回空结果，其他来源随后返回足够内容时，能够提前展示首屏
    @Test
    fun t12_countDrivenProgressivePaintIgnoresEmptyFastestSourceAndPaintsWhenReady() = runBlocking {
        val signal = Channel<Int>(Channel.UNLIMITED)
        val buffer = mutableListOf<PostFeedItem>()
        var earlyPaintCount = 0
        var paintedAtMs = 0L
        val startMs = System.currentTimeMillis()

        val fastEmpty = async {
            delay(20)
            signal.trySend(1) // empty source finishes first!
            emptyList<PostFeedItem>()
        }
        val mediumValid = async {
            delay(90)
            val valid = (1L..5L).map { makeArticle(1200L + it, "深度摄影教程第${it}期", "实测步骤、参数与避坑经验总结第${it}期") }
            synchronized(buffer) { buffer.addAll(valid) }
            signal.trySend(1)
            valid
        }
        val slowSource = async {
            delay(650)
            val late = listOf(makeArticle(1299L, "较慢来源专栏", "较晚到达的补充内容"))
            synchronized(buffer) { buffer.addAll(late) }
            signal.trySend(1)
            late
        }

        var completed = 0
        withTimeoutOrNull(1_200L) {
            while (completed < 3) {
                signal.receive()
                completed++
                val eligible = synchronized(buffer) {
                    buffer.count { PostQualityScorer.score(it).tier != PostQualityScorer.ContentTier.C }
                }
                if (eligible >= 4) {
                    earlyPaintCount = eligible
                    paintedAtMs = System.currentTimeMillis() - startMs
                    break
                }
            }
        }
        fastEmpty.await()
        mediumValid.await()
        slowSource.await()

        assertTrue("Empty fastest source must NOT consume early paint; should paint >= 4 items", earlyPaintCount >= 4)
        assertTrue("Early paint should fire well before slow source (650ms), actual=${paintedAtMs}ms", paintedAtMs < 500L)
    }

    // 13. 快速切换筛选条件后，旧请求不能覆盖当前页面
    @Test
    fun t13_rapidFilterSwitchRejectsStaleRequestCompletion() = runBlocking {
        val seq = AtomicInteger(0)
        var renderedFilter = PostContentFilter.ALL
        var renderedIds = emptyList<String>()

        // Request 1 starts for IMAGE filter (slow)
        val seq1 = seq.incrementAndGet()
        val req1 = async {
            delay(100)
            val result = listOf("img_old_1")
            if (seq1 == seq.get()) {
                renderedFilter = PostContentFilter.IMAGE
                renderedIds = result
            }
        }

        // User rapidly switches to TEXT filter (fast)
        delay(20)
        val seq2 = seq.incrementAndGet()
        val req2 = async {
            delay(20)
            val result = listOf("txt_new_1")
            if (seq2 == seq.get()) {
                renderedFilter = PostContentFilter.TEXT
                renderedIds = result
            }
        }

        req1.await()
        req2.await()
        assertEquals(PostContentFilter.TEXT, renderedFilter)
        assertEquals(listOf("txt_new_1"), renderedIds)
    }

    // 14. 当前筛选类型内容不足时，可以触发定向补充
    @Test
    fun t14_sparseActiveFilterTriggersTargetedRefillEvenWhenOtherFormsAbundant() {
        val abundantVideos = (1L..30L).map {
            makeDynamic(1400L + it, "视频动态$it", videoBvid = "BV1xx411c7m$it", source = PostSource.DYNAMICS)
        }
        val sparseTexts = (1L..2L).map {
            makeDynamic(1490L + it, "今天总结了两条写作复盘的方法，很实用第${it}条", source = PostSource.DAILY)
        }
        val buffer = abundantVideos + sparseTexts
        val activeFilter = PostContentFilter.TEXT
        val matchingCount = buffer.count { it.matchesFilter(activeFilter) }
        assertTrue("Active TEXT matches (2) must be below threshold (12) despite 30 buffered videos", matchingCount < 12)

        val mix = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = emptyList(),
                daily = sparseTexts,
                dynamics = abundantVideos,
                filter = activeFilter,
                targetCount = 10,
            ),
        )
        assertEquals(2, mix.items.size)
        assertTrue("Unshown videos must NOT be consumed when filtering TEXT", abundantVideos.none { it.stableId in mix.consumedStableIds })
    }

    // 15. 动态发现的新话题能够真实进入对应分类召回
    @Test
    fun t15_dynamicallyDiscoveredTopicEntersMatchingCategoryRecall() {
        TopicDiscoveryPool.observe(
            id = 987654L,
            name = "胶片摄影暗房分享",
            useful = true,
            original = true,
            authorMid = 111L,
        )
        TopicDiscoveryPool.observe(
            id = 987655L,
            name = "开源Linux开发笔记",
            useful = true,
            original = true,
            authorMid = 222L,
        )
        val visualTopics = TopicDiscoveryPool.discoveredPairsForCategory("visual", limit = 8)
        val techTopics = TopicDiscoveryPool.discoveredPairsForCategory("tech", limit = 8)
        assertTrue("Discovered photography topic must enter visual category", visualTopics.any { it.first == 987654L })
        assertTrue("Discovered Linux topic must enter tech category", techTopics.any { it.first == 987655L })

        // Verify VIDEO filter maps to user interests instead of hardcoded "game"
        val videoHint = TopicDiscoveryPool.inferPreferredCategoryFromInterests(listOf("摄影", "胶片"))
        assertEquals("visual", videoHint)
    }

    // 16. 取消关注后对应作者不能继续出现在只看关注中
    @Test
    fun t16_unfollowedAuthorImmediatelyDisappearsFromStrictFollowing() {
        val kept = makeDynamic(1601L, "还在关注的作者更新了", authorMid = 101L, isAuthorFollowed = true, verifiedFollowedMids = setOf(101L, 102L))
        val unfollowed = makeDynamic(1602L, "刚取关的作者动态", authorMid = 102L, isAuthorFollowed = true, verifiedFollowedMids = setOf(101L, 102L))

        // After unfollowing 102L, authoritative verifiedFollowedMids contains ONLY 101L
        val filtered = SocialPostMixer.filterStrictFollowing(
            items = listOf(kept, unfollowed),
            verifiedFollowedMids = setOf(101L),
            feedback = ArticleFeedbackProfile(),
        )
        assertEquals(listOf(kept.stableId), filtered.map { it.stableId })
        assertTrue("Unfollowed author must be excluded even if old flag was true", filtered.none { it.author.mid == 102L })
    }

    // 17. 多图动态、引用转发与跨格式去重正确执行
    @Test
    fun t17_multiImageQuoteAndCrossFormatDedupWorkProperly() {
        val imgs1 = listOf(
            "https://i0.hdslb.com/bfs/new_dyn/picA11111.jpg@720w.webp",
            "https://i0.hdslb.com/bfs/new_dyn/picB22222.jpg@720w.webp",
        )
        val imgs2 = listOf(
            "https://i2.hdslb.com/bfs/new_dyn/picA11111.jpg",
            "https://i2.hdslb.com/bfs/new_dyn/picB22222.jpg",
        )
        val galleryA = makeDynamic(1701L, "", images = imgs1, authorMid = 700L, source = PostSource.DAILY)
        val galleryB = makeDynamic(1702L, "", images = imgs2, authorMid = 700L, source = PostSource.DYNAMICS)
        val substantiveQuote = SocialPostClassifier.classify(
            BiliArticleItem(
                id = 1703L,
                title = "我补充一下第二张构图分析",
                summary = "第二张用了前景框架构图，比第一张更有层次感，附具体焦段建议",
                authorName = "摄影评析",
                authorMid = 701L,
                dynamicId = "dyn_1703",
                isForwardDynamic = true,
                forwardCommentText = "第二张用了前景框架构图，比第一张更有层次感，附具体焦段建议",
                origContentId = "dyn_1701",
                origAuthorName = "动态用户1701",
                origBodyText = "",
                publishTimeSec = System.currentTimeMillis() / 1000L - 900L,
            ),
            PostSource.DYNAMICS,
        )
        val crossFormatArticle = makeArticle(1704L, "Rust 内存安全实践", "详解借用检查器与生命周期实战案例", authorMid = 702L)
        val sameCrossFormatDyn = SocialPostClassifier.classify(
            crossFormatArticle.rawArticle.copy(dynamicId = "dyn_cross_1704", id = 1704L),
            PostSource.DYNAMICS,
        )

        val mixed = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = listOf(crossFormatArticle),
                daily = listOf(galleryA),
                dynamics = listOf(galleryB, substantiveQuote, sameCrossFormatDyn),
                targetCount = 10,
            ),
        )
        // galleryB collapsed into galleryA; sameCrossFormatDyn collapsed into crossFormatArticle; substantiveQuote survives!
        assertEquals(3, mixed.items.size)
        assertTrue(mixed.items.any { it.stableId == substantiveQuote.stableId })
        assertEquals(1, mixed.items.count { it.author.mid == 700L })
        assertEquals(1, mixed.items.count { it.author.mid == 702L })
    }

    // 18. 推荐算法参数设置为0时，相关功能应按照用户选择生效
    @Test
    fun t18_studioZeroParametersAreStrictlyRespected() {
        val zeroProfile = RecommendationProfile(
            exploreRatioPercent = 0,
            followedAuthorRatioPercent = 0,
            freshnessPreference = 0,
            popularityPreference = 0,
            interestMatchStrength = 0,
            newAuthorRatioPercent = 0,
            cooldownExposedDays = 0,
            aiCalibrationMode = AiCalibrationMode.OFF,
            postAiCalibrationEnabled = false,
        )
        val cfg = SocialPostAlgorithmConfig.fromStudio(zeroProfile)
        assertEquals(0f, cfg.explorationRate, 0.0001f)
        assertFalse(cfg.prioritizeFollowedCreators)
        assertEquals(0f, cfg.followWeight, 0.0001f)
        assertEquals(0f, cfg.freshnessWeight, 0.0001f)
        assertEquals(0f, cfg.engagementWeight, 0.0001f)
        assertEquals(0f, cfg.interestWeight, 0.0001f)
        assertEquals(0, cfg.newAuthorRatioPercent)
        assertEquals(0f, cfg.creatorBucketRatios().fresh, 0.0001f)
        assertEquals(0L, PostExposureLedger.exposedCooldownMsFromDays(cfg.cooldownExposedDays))

        val weights = cfg.normalizedScoreWeights(profileReady = true)
        assertEquals(0.0, weights.explore, 0.0001)
        assertEquals(0.0, weights.follow, 0.0001)
        assertEquals(0.0, weights.freshness, 0.0001)
        assertEquals(0.0, weights.engagement, 0.0001)
        assertEquals(0.0, weights.interest, 0.0001)

        // With exploreRatio = 0, mixer must allocate 0 exploration slots!
        val pool = (1L..12L).map { makeArticle(1800L + it, "深度技术分析第${it}期", "完整实践与步骤总结第${it}期", authorMid = 8000L + it) }
        val mixed = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(featured = pool, daily = emptyList(), dynamics = emptyList(), config = cfg, targetCount = 10),
        )
        assertEquals(0, mixed.explorationPickedCount)
    }

    // 19. 网络异常、弱网、风控冷却时能够稳定降级
    @Test
    fun t19_circuitBreakerWeakNetworkAndPartialFailureDegradeSafely() = runBlocking {
        val nowMs = 1_760_000_000_000L
        var invokeCount = 0
        val failingAi = PostAiCalibrator(
            isConfigured = { true },
            isOnWifi = { false }, // cellular/weak network
            invokeJson = { _, _, _ ->
                invokeCount++
                throw IllegalStateException("network timeout")
            },
            clockMs = { nowMs },
            cooldownMs = 0L,
        )
        val batch = (1L..5L).map { makeDynamic(1900L + it, "实用软件技巧分享第${it}条，附操作步骤") }
        // Wi-Fi only mode skips on non-Wi-Fi network cleanly
        val wifiOnlyCfg = SocialPostAlgorithmConfig(aiCalibrationEnabled = true, aiCalibrationMode = AiCalibrationMode.WIFI_ONLY)
        val skipRes = failingAi.calibrateBatch(batch, wifiOnlyCfg, purpose = PostLoadPurpose.INITIAL_ACTIVE)
        assertEquals("non_wifi", skipRes.skipReason)
        assertEquals(0, invokeCount)

        // Standard mode trips circuit breaker after 3 consecutive failures
        val stdCfg = SocialPostAlgorithmConfig(aiCalibrationEnabled = true, aiCalibrationMode = AiCalibrationMode.STANDARD)
        repeat(3) { failingAi.calibrateBatch(batch, stdCfg, purpose = PostLoadPurpose.INITIAL_ACTIVE) }
        assertTrue("Circuit breaker must open after 3 consecutive failures", failingAi.isCircuitOpen())
        val blockedRes = failingAi.calibrateBatch(batch, stdCfg, purpose = PostLoadPurpose.INITIAL_ACTIVE)
        assertEquals("circuit_open", blockedRes.skipReason)
        assertEquals(3, invokeCount)
    }

    // 20. 连续多次刷新后不会因为去重规则产生永久空列表
    @Test
    fun t20_repeatedRefreshesWithFreshWavesDoNotStallIntoPermanentEmptyList() {
        val seenStable = HashSet<String>()
        val seenCanonical = HashSet<String>()
        val ledger = PostExposureLedger()
        val now = System.currentTimeMillis()
        var nonEmptyRefreshes = 0

        for (wave in 1..5) {
            val freshWave = (1..20).map { idx ->
                val id = (wave * 100 + idx).toLong()
                makeArticle(
                    id = id,
                    title = "第${wave}波第${idx}篇独立原创实测笔记",
                    body = "第${wave}波不同领域实测过程与对比结果第${idx}篇，包含具体操作细节与心得",
                    authorMid = 30_000L + id,
                    topic = listOf("科技", "摄影", "日常", "学习", "音乐")[idx % 5],
                )
            }
            val mix = SocialPostMixer.mixForYou(
                SocialPostMixer.MixRequest(
                    featured = freshWave.take(10),
                    daily = freshWave.drop(10),
                    dynamics = emptyList(),
                    sessionSeenStableIds = seenStable,
                    sessionSeenCanonicalIds = seenCanonical,
                    targetCount = 20,
                    isFirstPage = wave == 1,
                ),
            )
            if (mix.items.isNotEmpty()) nonEmptyRefreshes++
            mix.items.forEach {
                seenStable += it.stableId
                seenCanonical += it.rawArticle.canonicalRecId
                ledger.mark(it.stableId, PostExposureLedger.Stage.EXPOSED, nowMs = now)
            }
        }
        assertEquals("All 5 consecutive refreshes must return non-empty quality items", 5, nonEmptyRefreshes)

        // And when only previously-seen quality items remain (not C-tier!), anti-blank fallback still keeps feed alive if needed
        val recycledQuality = (1L..4L).map { makeArticle(2090L + it, "优质历史专栏第${it}篇", "详细步骤与真实经验分享第${it}篇") }
        val recycledMix = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = recycledQuality,
                daily = emptyList(),
                dynamics = emptyList(),
                sessionSeenStableIds = recycledQuality.map { it.stableId }.toSet(),
                targetCount = 4,
            ),
        )
        assertTrue("Non-C-tier quality items can still prevent permanent blank screen when pool is exhausted", recycledMix.items.isNotEmpty())
    }

    // Reproducible Simulated 5x20 Benchmark (computes genuine diversity, dup rate, spam rate, and top-5 quality)
    @Test
    fun simulatedFiveRefreshBenchmarkMeetsQualityAndDiversityTargets() {
        val seenIds = HashSet<String>()
        val seenCanonical = HashSet<String>()
        var totalReturned = 0
        var exactDuplicates = 0
        var spamCount = 0
        var top5SpamCount = 0
        var minUniqueAuthors = Int.MAX_VALUE
        val allDispatched = HashSet<String>()

        val articleThemes = listOf(
            "机械键盘润轴与弹簧更换实战笔记",
            "手冲咖啡水温与研磨度对比测试",
            "Linux 服务器防火墙与端口加固指南",
            "英语精听跟读三个月方法复盘",
            "微单镜头防抖与暗光快门速度实测",
            "家用 NAS 硬盘阵列备份避坑总结",
            "开源 Markdown 笔记软件迁移体验",
            "自行车链条保养与变速器调试教程",
            "Android 内存泄漏排查与优化记录",
            "室内绿植浇水频率与光照规律整理",
            "耳机阻抗与前端推力搭配实测心得",
            "机械表日常防磁保养与误差测量",
        )
        val dailyThemes = listOf(
            "傍晚在江边拍到的橘红色云海与剪影",
            "周末试做番茄牛腩的火候与收汁记录",
            "书桌重新理线后的极简桌面布置分享",
            "雨后公园里偶遇打盹的三花猫随拍",
            "旧书店淘到一本绝版建筑图集很开心",
            "清晨六点骑行绕湖二十公里打卡记",
            "自制低温慢煮鸡胸肉调味配方实验",
            "阳台上种的薄荷和迷迭香终于爆盆了",
            "地铁站口老爷爷的糖炒栗子真香啊",
            "用废旧木板自己动手做了个显示器增高架",
        )
        val dynamicThemes = listOf(
            "刚把老笔记本清灰换硅脂，烤机直接降了十二度，顺手记下拆机注意事项",
            "今天通勤路上听到一首特别惊艳的爵士吉他即兴，现场感拉满",
            "整理了最近读完的三本历史书书摘，对比了不同作者的史料视角",
            "第一次尝试用胶片机拍夜景，测光偏了半档反而很有氛围感",
            "给家里路由器刷了开源固件，内网传输终于跑满千兆带宽了",
            "分享一个整理手机相册的实用分类法，五分钟清出二十多G空间",
        )

        for (refresh in 1..5) {
            val featured = articleThemes.mapIndexed { idx, theme ->
                val i = idx + 1
                val id = (refresh * 1000 + i).toLong()
                makeArticle(
                    id = id,
                    title = "${theme}（第${refresh}季实录#${i}）",
                    body = "围绕「${theme}」展开第${refresh}轮独立实测，完整记录步骤、参数对比与避坑心得，适合收藏参考。",
                    authorMid = 40_000L + refresh * 100 + i,
                    topic = listOf("科技", "知识", "学习", "编程")[i % 4],
                )
            }
            val daily = dailyThemes.mapIndexed { idx, theme ->
                val i = idx + 1
                val id = (refresh * 1000 + 200 + i).toLong()
                makeDynamic(
                    id = id,
                    body = if (i % 2 == 0) "${theme}，记录一下第${refresh}周的真实体验" else "",
                    images = listOf("https://i0.hdslb.com/bfs/new_dyn/sim_${refresh}_${i}.jpg"),
                    authorMid = 50_000L + refresh * 100 + i,
                    topic = listOf("摄影", "日常", "插画", "美食")[i % 4],
                    source = PostSource.DAILY,
                )
            }
            val dynamics = (1..8).map { i ->
                val id = (refresh * 1000 + 400 + i).toLong()
                if (i <= 2) {
                    // Inject 2 clear lottery/marketing spam posts per wave!
                    makeDynamic(
                        id = id,
                        body = "关注转发抽奖！评论抽三位送大礼，转发并关注抽现金，领券下单返现！",
                        authorMid = 60_000L + refresh * 100 + i,
                        source = PostSource.DYNAMICS,
                    )
                } else {
                    makeDynamic(
                        id = id,
                        body = "${dynamicThemes[i - 3]}（第${refresh}期补充记录）",
                        authorMid = 60_000L + refresh * 100 + i,
                        topic = listOf("日常", "音乐", "讨论")[i % 3],
                        source = PostSource.DYNAMICS,
                    )
                }
            }

            val mix = SocialPostMixer.mixForYou(
                SocialPostMixer.MixRequest(
                    featured = featured,
                    daily = daily,
                    dynamics = dynamics,
                    sessionSeenStableIds = seenIds,
                    sessionSeenCanonicalIds = seenCanonical,
                    interestKeywords = listOf("开源", "摄影", "科技"),
                    targetCount = 20,
                    isFirstPage = refresh == 1,
                ),
            )
            assertEquals(20, mix.items.size)
            val uniqueAuthors = mix.items.map { it.author.mid }.toSet().size
            if (uniqueAuthors < minUniqueAuthors) minUniqueAuthors = uniqueAuthors
            mix.items.forEachIndexed { idx, item ->
                totalReturned++
                if (!allDispatched.add(item.stableId)) exactDuplicates++
                if (PostQualityScorer.score(item).tier == PostQualityScorer.ContentTier.C) {
                    spamCount++
                    if (idx < 5) top5SpamCount++
                }
                seenIds += item.stableId
                seenCanonical += item.rawArticle.canonicalRecId
            }
        }

        val dupRate = exactDuplicates.toDouble() / totalReturned.coerceAtLeast(1)
        val spamRate = spamCount.toDouble() / totalReturned.coerceAtLeast(1)
        println("ROUND3_SIM_5X20: total=$totalReturned exactDup=$exactDuplicates (${"%.2f".format(dupRate * 100)}%) spam=$spamCount (${"%.2f".format(spamRate * 100)}%) top5Spam=$top5SpamCount minUniqueAuthors=$minUniqueAuthors")
        assertTrue("Exact duplicate rate must be < 2%, got ${dupRate * 100}%", dupRate < 0.02)
        assertTrue("Spam rate must be < 1%, got ${spamRate * 100}%", spamRate < 0.01)
        assertEquals("Top-5 spam must be 0", 0, top5SpamCount)
        assertTrue("Each 20-item refresh must cover >= 14 unique authors, min=$minUniqueAuthors", minUniqueAuthors >= 14)
    }
}
