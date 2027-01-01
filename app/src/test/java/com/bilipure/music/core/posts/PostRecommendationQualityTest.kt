package com.bilipure.music.core.posts

import com.bilipure.music.core.feed.BiliCreatorPool
import com.bilipure.music.core.recommendation.AiCalibrationMode
import com.bilipure.music.core.recommendation.RecommendationProfile
import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.BiliArticleItem
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PostRecommendationQualityTest {

    @Before
    fun reset() {
        BiliCreatorPool.clearForTest()
        TopicDiscoveryPool.clearForTest()
    }

    private fun dynamic(
        id: Long,
        body: String,
        images: List<String> = emptyList(),
        authorMid: Long = 1000L + id,
        likes: Long = 12L,
    ) = BiliArticleItem(
        id = id,
        title = body.take(24),
        summary = body.take(80),
        coverUrl = images.firstOrNull().orEmpty(),
        imageUrls = images,
        authorName = "作者$id",
        authorMid = authorMid,
        authorAvatar = "https://i0.hdslb.com/bfs/face/$authorMid.jpg",
        likeCount = likes,
        replyCount = 3L,
        publishTimeSec = 1_735_000_000L,
        dynamicId = id.toString(),
        fullBodyText = body,
        isSynthesizedTitle = true,
    )

    private fun post(item: BiliArticleItem, source: PostSource = PostSource.DAILY) =
        SocialPostClassifier.classify(item, source)

    @Test
    fun shortJokeAndPhotoPostsStayRecommendable() {
        val joke = post(dynamic(1, "楼下的猫又把快递盒拆了"))
        val photo = post(dynamic(2, "", images = listOf("https://i0.hdslb.com/bfs/new_dyn/photo2.jpg")))
        assertTrue(PostQualityScorer.score(joke).total > 0.35)
        assertTrue(PostQualityScorer.score(photo).total > 0.40)
        assertTrue(photo.media.isNotEmpty())
        val mixed = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = emptyList(),
                daily = listOf(joke, photo),
                dynamics = emptyList(),
                targetCount = 2,
            ),
        )
        assertEquals(2, mixed.items.size)
    }

    @Test
    fun lotteryAndBareForwardAreDownrankedButSingleWordDoesNotBanReview() {
        val lottery = post(dynamic(3, "关注转发抽奖，评论抽三位，开奖见置顶"))
        val review = post(dynamic(4, "这台相机的抽奖活动我没参加，主要记录夜景实拍和避坑经验，对比了两支镜头的结果"))
        val forward = SocialPostClassifier.classify(
            dynamic(5, "转发动态").copy(
                isForwardDynamic = true,
                forwardCommentText = "转发动态",
                origContentId = "99",
                origAuthorName = "原作者",
                origBodyText = "原帖",
            ),
            PostSource.DYNAMICS,
        )
        assertTrue(PostQualityScorer.score(lottery).risk > PostQualityScorer.score(review).risk)
        assertTrue(PostQualityScorer.score(review).total > PostQualityScorer.score(lottery).total)
        assertTrue(PostQualityScorer.score(forward).total < PostQualityScorer.score(review).total)
    }

    @Test
    fun textFilterDoesNotConsumeImageCandidates() {
        val text = post(dynamic(11, "今天把拖延的笔记补完了，顺便记下两个容易忘的步骤"))
        val image = post(dynamic(12, "晚霞", images = listOf("https://i0.hdslb.com/bfs/new_dyn/sky.jpg")))
        val mixed = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = emptyList(),
                daily = listOf(text, image),
                dynamics = emptyList(),
                filter = PostContentFilter.TEXT,
                targetCount = 10,
            ),
        )
        assertEquals(listOf(text.stableId), mixed.items.map { it.stableId })
        assertFalse(image.stableId in mixed.consumedStableIds)
    }

    @Test
    fun substantiveQuoteSurvivesWhenOriginalAlreadySeen() {
        val original = post(dynamic(21, "分镜里的视线方向", images = listOf("https://i0.hdslb.com/v.jpg")))
        val quote = SocialPostClassifier.classify(
            dynamic(22, "我补充一下第三分钟的机位").copy(
                isForwardDynamic = true,
                forwardCommentText = "我补充一下第三分钟的机位，这样人物关系更清楚",
                origContentId = "21",
                origAuthorName = "作者21",
                origBodyText = "分镜里的视线方向",
            ),
            PostSource.DYNAMICS,
        )
        val mixed = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = emptyList(),
                daily = emptyList(),
                dynamics = listOf(quote),
                sessionSeenStableIds = setOf(original.stableId),
                sessionSeenCanonicalIds = setOf(original.rawArticle.canonicalRecId),
                targetCount = 5,
                isFirstPage = false,
            ),
        )
        assertTrue(mixed.items.any { it.stableId == quote.stableId })
    }

    @Test
    fun followingFilterRejectsStrangersAndIgnoresForYouDispatch() {
        val followed = SocialPostClassifier.classify(
            dynamic(31, "关注作者的日常").copy(authorMid = 77L, isAuthorFollowed = true),
            PostSource.DYNAMICS,
            verifiedFollowedMids = setOf(77L),
        )
        val stranger = post(dynamic(32, "陌生作者").copy(authorMid = 88L, isAuthorFollowed = false), PostSource.DYNAMICS)
        val ledger = PostExposureLedger()
        ledger.mark(followed.stableId, PostExposureLedger.Stage.DISPATCHED)
        val result = SocialPostMixer.filterStrictFollowing(
            items = listOf(followed, stranger),
            verifiedFollowedMids = setOf(77L),
            feedback = ArticleFeedbackProfile(),
        )
        assertEquals(listOf(followed.stableId), result.map { it.stableId })
        assertTrue(ledger.wasDispatched(followed.stableId))
        assertFalse(ledger.wasRead(followed.stableId))
    }

    @Test
    fun creatorScorePrefersUsefulAuthorsButUnknownAuthorsStayNeutral() {
        BiliCreatorPool.harvest(listOf(501L, 502L), tag = "t")
        repeat(4) { BiliCreatorPool.recordRecall(501L, usefulCount = 3, marketingCount = 0) }
        repeat(4) { BiliCreatorPool.recordRecall(502L, usefulCount = 0, marketingCount = 3) }
        assertTrue(BiliCreatorPool.qualityScore(501L) > BiliCreatorPool.qualityScore(502L))
        assertEquals(0.5, BiliCreatorPool.qualityScore(99901L), 0.001)
    }

    @Test
    fun studioExploreRatioChangesConfig() {
        val quiet = SocialPostAlgorithmConfig.fromStudio(RecommendationProfile(exploreRatioPercent = 0, aiCalibrationMode = AiCalibrationMode.OFF))
        val wide = SocialPostAlgorithmConfig.fromStudio(RecommendationProfile(exploreRatioPercent = 30, aiCalibrationMode = AiCalibrationMode.OFF))
        assertTrue(wide.explorationRate > quiet.explorationRate)
        assertFalse(quiet.aiCalibrationEnabled)
        val weights = wide.normalizedScoreWeights(profileReady = true)
        val sum = weights.quality + weights.interest + weights.engagement + weights.freshness + weights.creator + weights.follow + weights.explore
        assertEquals(1.0, sum, 0.001)
    }

    @Test
    fun coalescerMergesIdenticalInflightRequests() = runBlocking {
        val coalescer = PostRequestCoalescer()
        var runs = 0
        val key = PostRequestCoalescer.key(7L, "following", "all", "cursor-1")
        val a = async {
            coalescer.run(key) {
                runs++
                delay(80)
                "ok"
            }
        }
        delay(10)
        val b = async { coalescer.run(key) { "other" } }
        assertEquals("ok", a.await())
        assertEquals("ok", b.await())
        assertEquals(1, runs)
        assertEquals(1, coalescer.mergedCallCount())
    }

    @Test
    fun exposureLedgerKeepsPrefetchOutOfReadCooldown() {
        val ledger = PostExposureLedger()
        ledger.mark("p1", PostExposureLedger.Stage.PRELOADED)
        ledger.mark("p1", PostExposureLedger.Stage.BUFFERED)
        assertFalse(ledger.wasDispatched("p1"))
        assertFalse(ledger.cooldownActive("p1", System.currentTimeMillis(), 86_400_000L))
        ledger.mark("p1", PostExposureLedger.Stage.READ)
        assertTrue(ledger.cooldownActive("p1", System.currentTimeMillis(), 86_400_000L))
        ledger.followingSeen.add("follow-1")
        ledger.clear()
        assertTrue(ledger.followingSeen.isEmpty())
        assertEquals(null, ledger.stageOf("p1"))
    }

    @Test
    fun allFilterKeepsImageAndTextWhenBothAreAvailable() {
        val images = (1L..8L).map {
            post(dynamic(100 + it, "随手拍", images = listOf("https://i0.hdslb.com/bfs/new_dyn/p$it.jpg"), authorMid = 300 + it))
        }
        val texts = (1L..8L).map {
            post(dynamic(200 + it, "今天把一件小事做完了，过程比结果更值得记下来", authorMid = 400 + it))
        }
        val mixed = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = emptyList(),
                daily = images + texts,
                dynamics = emptyList(),
                targetCount = 10,
            ),
        )
        assertTrue(mixed.items.count { SocialPostMixer.formOf(it) == "image" } >= 2)
        assertTrue(mixed.items.count { SocialPostMixer.formOf(it) == "text" } >= 2)
    }

    @Test
    fun readCooldownSurvivesReloadForSameAccountOnly() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val ledger = PostExposureLedger()
        ledger.mark("read-1", PostExposureLedger.Stage.READ)
        ledger.save(ctx, 11L)
        val same = PostExposureLedger()
        same.load(ctx, 11L)
        assertTrue(same.isCoolingDown("read-1"))
        val other = PostExposureLedger()
        other.load(ctx, 22L)
        assertFalse(other.isCoolingDown("read-1"))
    }

    @Test
    fun topicPoolOnlyStoresObservedIds() {
        TopicDiscoveryPool.observe(1122439L, "日常分享", useful = true)
        TopicDiscoveryPool.observe(0L, "伪造", useful = true)
        assertEquals(1, TopicDiscoveryPool.snapshot().size)
        assertEquals(1122439L, TopicDiscoveryPool.snapshot().first().id)
        val matched = TopicDiscoveryPool.recallPriority(1122439L, "日常分享", interestKeywords = listOf("日常"))
        val unmatched = TopicDiscoveryPool.recallPriority(1122439L, "日常分享", interestKeywords = listOf("编程"))
        assertTrue(matched > unmatched)
    }

    @Test
    fun creatorUserFeedbackAndConfigurableBucketsWork() {
        BiliCreatorPool.harvest(listOf(601L, 602L, 603L, 604L, 605L), tag = "test")
        repeat(3) { BiliCreatorPool.recordRecall(601L, usefulCount = 2, marketingCount = 0) }
        repeat(3) { BiliCreatorPool.recordRecall(602L, usefulCount = 0, marketingCount = 2) }
        assertTrue(BiliCreatorPool.qualityScore(601L) > BiliCreatorPool.qualityScore(602L))
        val accountPrefs = AccountCreatorPreferenceStore()
        accountPrefs.recordAuthorSignal(601L, delta = 1.5, explicit = true, autoLearnEnabled = true)
        accountPrefs.recordAuthorSignal(602L, delta = -1.5, explicit = true, autoLearnEnabled = true)
        assertTrue(accountPrefs.authorPreference(601L) > accountPrefs.authorPreference(602L))
        val batch = BiliCreatorPool.pickRotatingBatch(
            preferredMids = listOf(603L),
            batchSize = 4,
            ratios = BiliCreatorPool.BucketRatios(quality = 0.45f, interest = 0.25f, fresh = 0.20f, stale = 0.10f),
        )
        assertEquals(4, batch.size)
        assertTrue(601L in batch)
        assertTrue(603L in batch)
    }

    @Test
    fun pureImagePostsGetStrongVisualQualityAndMediaFingerprintDedup() {
        val gallery = post(
            dynamic(
                41,
                "",
                images = listOf(
                    "https://i0.hdslb.com/bfs/new_dyn/abc123456789.jpg@720w.webp",
                    "https://i0.hdslb.com/bfs/new_dyn/def123456789.jpg",
                    "https://i0.hdslb.com/bfs/new_dyn/ghi123456789.jpg",
                ),
                authorMid = 4100L,
            ),
        )
        val sameGalleryDifferentCdn = post(
            dynamic(
                42,
                "",
                images = listOf(
                    "https://i1.hdslb.com/bfs/new_dyn/abc123456789.jpg",
                    "https://i1.hdslb.com/bfs/new_dyn/def123456789.jpg@440w.webp",
                    "https://i1.hdslb.com/bfs/new_dyn/ghi123456789.jpg",
                ),
                authorMid = 4100L,
            ),
        )
        val q = PostQualityScorer.score(gallery)
        assertTrue("Pure multi-photo gallery should score strong intrinsic quality", q.contentQuality >= 0.65)
        val fp1 = SocialPostMixer.mediaFingerprintOf(gallery)
        val fp2 = SocialPostMixer.mediaFingerprintOf(sameGalleryDifferentCdn)
        assertTrue(fp1.isNotBlank())
        assertEquals("CDN resize/host params must normalize to identical pure-image fingerprint", fp1, fp2)

        val mixed = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = emptyList(),
                daily = listOf(gallery, sameGalleryDifferentCdn),
                dynamics = emptyList(),
                targetCount = 5,
            ),
        )
        assertEquals("Duplicate pure-image post should collapse to 1", 1, mixed.items.size)
    }

    @Test
    fun sameCoverDifferentTitlesSeriesNotCollapsed() {
        val ep1 = SocialPostClassifier.classify(
            BiliArticleItem(
                id = 701L,
                title = "Rust 异步编程实战教程 第1期：Future 原理",
                summary = "详细拆解 Executor 和 Waker 的工作原理与避坑经验",
                coverUrl = "https://i0.hdslb.com/bfs/article/shared_series_cover_999.jpg",
                imageUrls = listOf("https://i0.hdslb.com/bfs/article/shared_series_cover_999.jpg"),
                authorName = "系统程序员",
                authorMid = 7001L,
                publishTimeSec = 1_735_000_000L,
            ),
            PostSource.FEATURED,
        )
        val ep2 = SocialPostClassifier.classify(
            BiliArticleItem(
                id = 702L,
                title = "Rust 异步编程实战教程 第2期：Tokio 调度器",
                summary = "对比多线程工作窃取调度器与常见死锁排查方法",
                coverUrl = "https://i0.hdslb.com/bfs/article/shared_series_cover_999.jpg",
                imageUrls = listOf("https://i0.hdslb.com/bfs/article/shared_series_cover_999.jpg"),
                authorName = "系统程序员",
                authorMid = 7001L,
                publishTimeSec = 1_735_010_000L,
            ),
            PostSource.FEATURED,
        )
        val mixed = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = listOf(ep1, ep2),
                daily = emptyList(),
                dynamics = emptyList(),
                targetCount = 5,
            ),
        )
        assertEquals("Series episodes sharing cover artwork must both survive", 2, mixed.items.size)
    }

    @Test
    fun substantiveQuoteSurvivesInBothOrders() {
        val original = post(dynamic(81, "这支镜头的逆光控制很稳", images = listOf("https://i0.hdslb.com/bfs/new_dyn/lens81.jpg")))
        val quote = SocialPostClassifier.classify(
            dynamic(82, "我补充一个室内弱光对焦的实测结果，对比了老款马达").copy(
                isForwardDynamic = true,
                forwardCommentText = "我补充一个室内弱光对焦的实测结果，对比了老款马达",
                origContentId = "81",
                origAuthorName = "作者81",
                origBodyText = "这支镜头的逆光控制很稳",
            ),
            PostSource.DYNAMICS,
        )
        // Order 1: original before quote
        val merged1 = SocialPostMixer.mergeAndDeduplicate(emptyList(), listOf(original), listOf(quote))
        // Order 2: quote before original
        val merged2 = SocialPostMixer.mergeAndDeduplicate(listOf(original), emptyList(), listOf(quote))
        assertEquals(2, merged1.size)
        assertEquals(2, merged2.size)
    }

    @Test
    fun studioRulesIncludeExcludeBlockAndExploreWork() {
        val profile = RecommendationProfile(
            exploreRatioPercent = 20,
            includeKeywords = listOf("开源"),
            excludeKeywords = listOf("代刷"),
            blockedAuthors = listOf("广告号"),
            aiCalibrationMode = AiCalibrationMode.WIFI_ONLY,
        )
        val cfg = SocialPostAlgorithmConfig.fromStudio(profile)
        val boosted = post(dynamic(91, "分享一个轻量开源效率工具，配置步骤很简单", authorMid = 910L))
        val excluded = post(dynamic(92, "便宜代刷点赞服务", authorMid = 920L))
        val blocked = post(dynamic(93, "日常更新", authorMid = 930L).copy(authorName = "广告号"))
        val neutral = post(dynamic(94, "今天去公园散步拍了云", authorMid = 940L))

        val mixed = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = listOf(boosted, excluded, blocked, neutral),
                daily = emptyList(),
                dynamics = emptyList(),
                config = cfg,
                targetCount = 10,
            ),
        )
        assertTrue(mixed.items.none { it.stableId == excluded.stableId })
        assertTrue(mixed.items.none { it.stableId == blocked.stableId })
        assertEquals(boosted.stableId, mixed.items.first().stableId)
    }

    @Test
    fun authorDiversityAndExplorationSlotsWorkAcrossPages() {
        val candidates = (1L..24L).map { idx ->
            val mid = if (idx <= 8L) 5000L else (5000L + idx)
            val topic = if (idx % 3L == 0L) "摄影探索" else "编程"
            post(
                dynamic(
                    id = 300L + idx,
                    body = if (topic == "摄影探索") "去海边拍胶片照片的构图与修图过程分享第${idx}篇" else "Kotlin 协程并发调度的具体实践与避坑步骤第${idx}篇",
                    authorMid = mid,
                ).copy(categoryName = topic),
                PostSource.DAILY,
            )
        }
        val mixed = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = emptyList(),
                daily = candidates,
                dynamics = emptyList(),
                interestKeywords = listOf("编程", "kotlin"),
                targetCount = 16,
                config = SocialPostAlgorithmConfig(explorationRate = 0.20f),
            ),
        )
        val uniqueAuthors = mixed.items.map { it.author.mid }.toSet().size
        assertTrue("Expected high author diversity, got $uniqueAuthors", uniqueAuthors >= 12)
        assertTrue("Expected exploration slot picked", mixed.explorationPickedCount >= 1)
    }

    @Test
    fun persistedCursorsAndMultiTierCooldownSurviveReloadPerAccount() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val ledger = PostExposureLedger()
        ledger.mark("engaged-1", PostExposureLedger.Stage.ENGAGED, mediaFingerprint = "4100|abc.jpg|20000")
        ledger.updateCursors(PostExposureLedger.PersistedCursors(featuredPage = 5, dailyPage = 4, dynamicsPage = 3, topicRotationCursor = 2))
        ledger.save(ctx, 77L)

        val reloaded = PostExposureLedger()
        reloaded.load(ctx, 77L)
        assertTrue(reloaded.isCoolingDown("engaged-1"))
        assertTrue(reloaded.isMediaFingerprintCoolingDown("4100|abc.jpg|20000"))
        assertEquals(5, reloaded.persistedCursors.featuredPage)
        assertEquals(3, reloaded.persistedCursors.dynamicsPage)

        val otherAcc = PostExposureLedger()
        otherAcc.load(ctx, 88L)
        assertFalse(otherAcc.isCoolingDown("engaged-1"))
        assertEquals(1, otherAcc.persistedCursors.featuredPage)
    }

    @Test
    fun aiCalibratorClampsScoresCachesAndFallsBackSafely() = runBlocking {
        var calls = 0
        val calibrator = PostAiCalibrator(
            isConfigured = { true },
            isOnWifi = { true },
            invokeJson = { _, _, _ ->
                calls++
                kotlinx.serialization.json.buildJsonObject {
                    put(
                        "s",
                        kotlinx.serialization.json.buildJsonArray {
                            add(kotlinx.serialization.json.buildJsonArray {
                                add(kotlinx.serialization.json.JsonPrimitive(0))
                                add(kotlinx.serialization.json.JsonPrimitive(999)) // must clamp to +0.15
                                add(kotlinx.serialization.json.JsonPrimitive("优质干货"))
                            })
                            add(kotlinx.serialization.json.buildJsonArray {
                                add(kotlinx.serialization.json.JsonPrimitive(1))
                                add(kotlinx.serialization.json.JsonPrimitive(-999)) // must clamp to -0.15
                                add(kotlinx.serialization.json.JsonPrimitive("营销软广"))
                            })
                        },
                    )
                }
            },
            cooldownMs = 0L,
        )
        val cfg = SocialPostAlgorithmConfig(aiCalibrationEnabled = true, aiCalibrationMode = AiCalibrationMode.STANDARD)
        val batch = (1L..5L).map { post(dynamic(800L + it, "测试候选帖子内容第${it}条，记录真实使用体验")) }

        val r1 = calibrator.calibrateBatch(batch, cfg, isBackgroundPrefetch = false)
        assertTrue(r1.usedNetwork)
        assertFalse(r1.fellBack)
        assertEquals(0.15, r1.scoreDeltas[batch[0].stableId] ?: 0.0, 0.0001)
        assertEquals(-0.15, r1.scoreDeltas[batch[1].stableId] ?: 0.0, 0.0001)
        assertEquals("优质干货", r1.reasonTags[batch[0].stableId])

        // Second call hits cache without extra network call
        val r2 = calibrator.calibrateBatch(batch, cfg, isBackgroundPrefetch = false)
        assertFalse(r2.usedNetwork)
        assertEquals(1, calls)

        // Broken AI provider gracefully falls back without throwing
        val broken = PostAiCalibrator(
            isConfigured = { true },
            isOnWifi = { true },
            invokeJson = { _, _, _ -> throw IllegalStateException("timeout") },
            cooldownMs = 0L,
        )
        val r3 = broken.calibrateBatch(batch, cfg, isBackgroundPrefetch = false)
        assertTrue(r3.fellBack)
        assertTrue(r3.scoreDeltas.isEmpty())
    }

    @Test
    fun diagnosticsTracksP50P95AndBufferHitRate() {
        val diag = PostFeedDiagnostics()
        listOf(120L, 180L, 250L, 400L, 900L).forEach { diag.recordFirstPaintLatency(it) }
        diag.recordAppendOutcome(hitBuffer = true)
        diag.recordAppendOutcome(hitBuffer = true)
        diag.recordAppendOutcome(hitBuffer = false)
        assertEquals(250L, diag.firstPaintP50Ms())
        assertEquals(900L, diag.firstPaintP95Ms())
        assertEquals(66, diag.bufferHitRatePercent())
    }
}
