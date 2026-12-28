package com.bilipure.music.core.feed

import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.ArticleTopicTab
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BiliAndOtherChannelIsolationTest {

    private fun fakeProvider(
        platform: FeedPlatform,
        delayMs: Long = 0L,
        fail: Boolean = false,
        itemsBuilder: (Int) -> List<FeedItem>,
    ): FeedProvider = object : FeedProvider {
        override val platform: FeedPlatform = platform
        override val capabilities: FeedSourceCapabilities = FeedSourceCapabilities(providesRealHeatMetrics = true)
        private var calls = 0
        override suspend fun fetchFeed(request: FeedFetchRequest): FeedFetchResult {
            if (delayMs > 0L) delay(delayMs)
            if (fail) {
                return FeedFetchResult(platform, FeedFetchStatus.FAILED, errorMessage = "Simulated failure")
            }
            calls++
            return FeedFetchResult(platform, FeedFetchStatus.SUCCESS, items = itemsBuilder(calls))
        }
    }

    private val distinctTopics = listOf(
        "芯片架构演进", "独立游戏叙事", "东京动画展", "咖啡手冲指南", "固态硬盘主控",
        "机械键盘轴体", "开源大模型推理", "任天堂掌机生态", "火星探测器进展", "胶片摄影色彩",
        "古典交响乐评", "极简书桌搭配", "电动汽车底盘", "量子计算纠错", "复古像素美术",
        "城市骑行路线", "深度学习编译器", "建筑光影美学", "海洋生物科普", "科幻小说书单",
    )

    private fun sampleItem(
        platform: FeedPlatform,
        idx: Int,
        author: String = "${platform.displayName}作者$idx",
        title: String = "${platform.displayName}·${distinctTopics[idx % distinctTopics.size]}实测观察第${idx}期",
    ): FeedItem {
        val now = System.currentTimeMillis()
        return FeedItem(
            globalId = FeedItem.makeGlobalId(platform, FeedContentType.ARTICLE, "${platform.id}_$idx"),
            platform = platform,
            originalId = "${platform.id}_$idx",
            contentType = FeedContentType.ARTICLE,
            authorName = author,
            title = title,
            summary = "来自 ${platform.displayName} 关于 ${distinctTopics[idx % distinctTopics.size]} 的第 $idx 篇独立评测与讨论摘要。",
            publishTimeSec = (now / 1000L) - idx * 600L,
            originalUrl = "https://example.com/${platform.id}/$idx",
            likeCount = 100L + idx * 10L,
            commentCount = 20L + idx,
            ingestedAtMs = now,
            expiresAtMs = now + 24L * 3600_000L,
            capabilities = FeedSourceCapabilities(providesRealHeatMetrics = true),
        )
    }

    @Test
    fun otherChannel_excludesBilibiliAndProgressiveFirstPaintDoesNotWaitForSlowSource() = runBlocking {
        assertTrue(ArticleTopicTab.OTHER.isThirdPartyOther)
        assertFalse(ArticleTopicTab.OTHER in ArticleTopicTab.primaryTabs)
        assertEquals(7, FeedPlatform.thirdPartyPlatforms.size)
        assertFalse(FeedPlatform.BILIBILI in FeedPlatform.thirdPartyPlatforms)

        val fastProvider = fakeProvider(FeedPlatform.ITHOME, delayMs = 20L) {
            (1..12).map { sampleItem(FeedPlatform.ITHOME, it) }
        }
        val slowProvider = fakeProvider(FeedPlatform.GCORES, delayMs = 600L) {
            (1..10).map { sampleItem(FeedPlatform.GCORES, it) }
        }
        val failingProvider = fakeProvider(FeedPlatform.ZHIHU, fail = true) { emptyList() }
        val biliProvider = fakeProvider(FeedPlatform.BILIBILI) {
            (1..10).map { sampleItem(FeedPlatform.BILIBILI, it) }
        }

        val store = InMemoryFeedStore()
        val aggregator = FeedAggregator(
            providersList = listOf(biliProvider, fastProvider, slowProvider, failingProvider),
            store = store,
            healthManager = FeedSourceHealthManager(store),
            perProviderTimeoutMs = 2_000L,
        )

        val emissions = aggregator.loadFeedProgressive(
            topic = ArticleTopicTab.OTHER,
            activePlatforms = FeedPlatform.entries.toSet(),
            feedback = ArticleFeedbackProfile(),
            forceRefresh = false,
            targetCount = 16,
        ).toList()

        // First paint must arrive BEFORE the slow 600ms provider finishes!
        val firstPaint = emissions.firstOrNull { it.stage == FeedEmissionStage.PROGRESSIVE_FIRST_PAINT }
        assertTrue("Expected PROGRESSIVE_FIRST_PAINT before slow provider", firstPaint != null)
        assertTrue("First paint should finish quickly (<450ms), took ${firstPaint!!.elapsedMs}ms", firstPaint.elapsedMs < 450L)
        assertTrue(firstPaint.items.isNotEmpty())
        // ZERO Bilibili leakage into 「其他」 channel!
        assertTrue(emissions.flatMap { it.items }.none { it.platform == FeedPlatform.BILIBILI })
    }

    @Test
    fun fiveConsecutiveRefreshes_zeroOverlapWhenPoolStockedAndLocalBookmarksFilterWorks() = runBlocking {
        val store = InMemoryFeedStore()
        // Pre-seed 100 distinct items across 5 third-party platforms (stocked pool scenario)
        val seeded = FeedPlatform.thirdPartyPlatforms.take(5).flatMapIndexed { pIdx, plat ->
            (1..20).map { i -> sampleItem(plat, pIdx * 100 + i) }
        }
        val providerMap = FeedPlatform.thirdPartyPlatforms.take(5).map { plat ->
            fakeProvider(plat) { seeded.filter { it.platform == plat } }
        }
        val aggregator = FeedAggregator(
            providersList = providerMap,
            store = store,
            healthManager = FeedSourceHealthManager(store),
        )

        // Run 5 consecutive refreshes of 15 items each (total 75 items out of 100 stocked)
        val seenAcrossAll = HashSet<String>()
        var totalReturned = 0
        var overlapCount = 0
        var currentVisible = emptySet<String>()

        repeat(5) {
            val res = aggregator.loadFeed(
                topic = ArticleTopicTab.OTHER,
                activePlatforms = FeedPlatform.thirdPartyPlatforms.take(5).toSet(),
                feedback = ArticleFeedbackProfile(),
                excludeGlobalIds = currentVisible,
                forceRefresh = true,
                targetCount = 15,
            )
            assertTrue("Batch must have 0 internal duplicates", res.items.size == res.items.map { it.globalId }.toSet().size)
            for (it in res.items) {
                totalReturned++
                if (!seenAcrossAll.add(it.globalId)) overlapCount++
                store.markExposed(it.globalId, viewed = false)
            }
            currentVisible = res.items.map { it.globalId }.toSet()
        }

        assertTrue("Expected >= 60 distinct items across 5 stocked refreshes, got $totalReturned", totalReturned >= 60)
        assertEquals("Expected 0% overlap across 5 stocked refreshes", 0, overlapCount)

        // Verify local bookmarks filter by platform & keyword search
        val zhihuItem = sampleItem(FeedPlatform.ZHIHU, 901, title = "知乎测试深度文章")
        val ithomeItem = sampleItem(FeedPlatform.ITHOME, 902, title = "小米澎湃OS实测")
        assertTrue(aggregator.toggleLocalBookmark(zhihuItem))
        assertTrue(aggregator.toggleLocalBookmark(ithomeItem))
        assertEquals(2, aggregator.loadLocalBookmarks().size)
        assertEquals(1, aggregator.loadLocalBookmarks(platformFilter = FeedPlatform.ZHIHU).size)
        assertEquals(1, aggregator.loadLocalBookmarks(query = "澎湃").size)
        assertFalse(aggregator.toggleLocalBookmark(zhihuItem))
        assertEquals(1, aggregator.loadLocalBookmarks().size)
    }
}
