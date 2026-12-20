package com.bilipure.music

import com.bilipure.music.core.recommend.ContentSimilarity
import com.bilipure.music.core.recommend.InMemoryRecommendationStore
import com.bilipure.music.core.recommend.RecBehaviorType
import com.bilipure.music.core.recommend.RecContentType
import com.bilipure.music.core.recommend.RecommendationConfig
import com.bilipure.music.core.recommend.RecommendationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RecommendationEngineTest {

    private fun makeVideoCand(
        bvid: String,
        title: String = "测试视频 $bvid",
        authorMid: Long = bvid.hashCode().toLong().and(0xFFFFL) + 100L,
        category: String = "科技",
        coverUrl: String = "https://i0.hdslb.com/bfs/archive/$bvid.jpg",
        durationSec: Int = 320,
        publishTimeSec: Long = 1_750_000_000L,
        viewCount: Long = 15_000L,
        likeCount: Long = 900L,
    ) = RecommendationEngine.RankableCandidate(
        item = bvid,
        contentType = RecContentType.VIDEO,
        contentId = bvid,
        title = title,
        authorMid = authorMid,
        authorName = "UP_$authorMid",
        category = category,
        coverUrl = coverUrl,
        durationSec = durationSec,
        publishTimeSec = publishTimeSec,
        viewCount = viewCount,
        likeCount = likeCount,
    )

    private fun makeArticleCand(
        id: String,
        secondaryId: String = "",
        title: String = "测试专栏图文 $id",
        authorMid: Long = id.hashCode().toLong().and(0xFFFFL) + 200L,
        category: String = "日常",
        coverUrl: String = "https://i0.hdslb.com/bfs/article/$id.jpg",
        publishTimeSec: Long = 1_750_000_000L,
        likeCount: Long = 350L,
    ) = RecommendationEngine.RankableCandidate(
        item = id,
        contentType = RecContentType.ARTICLE,
        contentId = id,
        secondaryId = secondaryId,
        title = title,
        authorMid = authorMid,
        authorName = "Author_$authorMid",
        category = category,
        coverUrl = coverUrl,
        publishTimeSec = publishTimeSec,
        likeCount = likeCount,
        imageCount = 3,
    )

    @Test
    fun zeroDuplicateInSameSessionAndNoBackfillWhenCandidatesInsufficient() {
        var nowMs = 1_750_000_000_000L
        val store = InMemoryRecommendationStore()
        val engine = RecommendationEngine(store, clock = { nowMs }, random = Random(42))
        engine.loadFromStoreSync()

        val distinctTitles = listOf(
            "深度体验新款机械键盘轴体对比",
            "东京秋叶原街头漫步实拍记录",
            "家庭烤箱制作脆皮烤鸭完整步骤",
            "深入理解量子计算入门核心概念",
            "宫崎骏经典动画配乐现场交响",
            "骑行川藏线沿途雪山风光日记",
            "十分钟掌握手机摄影构图技巧",
            "独立像素游戏星露谷物语幕后故事",
            "咖啡豆烘焙程度与风味科学解析",
            "古建筑榫卯结构力学原理演示",
            "英语口语地道连读训练实战课",
            "深海发光生物高清纪录片解说",
            "现代极简桌面书房改造全过程",
            "猫猫日常搞笑翻车瞬间合集",
            "航天火箭回收着陆控制算法科普",
            "黑胶唱片机入门选购避坑指南",
            "唐朝长安城坊市布局历史还原",
            "手工木雕精致小摆件制作延时",
        )
        // 18 unique candidates with 6 intentional duplicate IDs mixed in
        val pool = distinctTitles.mapIndexed { idx, title ->
            makeVideoCand("BV100${idx + 1}", title = title, authorMid = 1000L + idx)
        } + distinctTitles.take(6).mapIndexed { idx, title ->
            makeVideoCand("BV100${idx + 1}", title = title, authorMid = 1000L + idx)
        }

        // First refresh: requests 15 -> gets 15 unique items
        val page1 = engine.rankAndDiversify(pool, targetCount = 15, isComprehensiveHome = true)
        assertEquals(15, page1.size)
        assertEquals(15, page1.toSet().size)
        engine.markDispatchedBatch(RecContentType.VIDEO, page1.map { it to "" })

        // Second refresh from SAME pool: only 3 unseen remain -> MUST return 3 (NEVER backfill old 15!)
        val page2 = engine.rankAndDiversify(pool, targetCount = 15, isComprehensiveHome = true)
        assertEquals(3, page2.size)
        assertTrue(page2.none { it in page1 })
        engine.markDispatchedBatch(RecContentType.VIDEO, page2.map { it to "" })

        // Third refresh when genuinely exhausted -> MUST return 0 (strictly 0% duplicate rate!)
        val page3 = engine.rankAndDiversify(pool, targetCount = 15, isComprehensiveHome = true)
        assertTrue(page3.isEmpty())
    }

    @Test
    fun persistentCooldownsSurviveRestartAndExpireAccurately() {
        val day = RecommendationConfig.DAY_MS
        var nowMs = 1_750_000_000_000L
        val store = InMemoryRecommendationStore()

        val engine1 = RecommendationEngine(store, clock = { nowMs }, random = Random(7))
        engine1.loadFromStoreSync()

        // 1. Genuine exposure >= 1s -> 3d cooldown
        engine1.recordGenuineExposure(RecContentType.VIDEO, "BV_EXP3D", "普通曝光视频", 101L, "科技")
        // 2. Clicked article -> 14d cooldown
        engine1.recordBehavior(RecContentType.ARTICLE, "ART_CLICK14D", RecBehaviorType.CLICK, "点开的专栏", 102L, "游戏")
        // 3. Video watched 15s (< 50%) -> 14d cooldown
        engine1.recordVideoWatchProgress("BV_WATCH14D", "看十五秒视频", 103L, "学习", "", durationSec = 300, watchedMs = 15_000L)
        // 4. Video watched 60% -> 30d cooldown
        engine1.recordVideoWatchProgress("BV_WATCH30D", "看一半视频", 104L, "动漫", "", durationSec = 200, watchedMs = 120_000L)
        // 5. Video watched 95% -> 60d cooldown
        engine1.recordVideoWatchProgress("BV_WATCH60D", "完整看完视频", 105L, "纪录片", "", durationSec = 200, watchedMs = 190_000L)
        // 6. Disliked content -> permanent shield
        engine1.recordBehavior(RecContentType.ARTICLE, "ART_DISLIKE", RecBehaviorType.DISLIKE, "不感兴趣的帖子", 106L, "八卦")
        // 7. Fast swipe ONLY (< 850ms) -> weak negative feedback, must NOT trigger 3d exposure block
        engine1.recordBehavior(RecContentType.VIDEO, "BV_FASTSWIPE", RecBehaviorType.FAST_SWIPE, "快速划过视频", 107L, "日常")
        engine1.flushNowSync()

        // Simulate cold app restart (brand new RecommendationEngine reading from same persisted store!)
        val engine2 = RecommendationEngine(store, clock = { nowMs }, random = Random(7))
        engine2.loadFromStoreSync()

        // Immediately after restart: all exposed/watched/clicked/disliked are blocked; fast-swipe is NOT blocked
        assertTrue(engine2.shouldBlockCandidate(RecContentType.VIDEO, "BV_EXP3D"))
        assertTrue(engine2.shouldBlockCandidate(RecContentType.ARTICLE, "ART_CLICK14D"))
        assertTrue(engine2.shouldBlockCandidate(RecContentType.VIDEO, "BV_WATCH14D"))
        assertTrue(engine2.shouldBlockCandidate(RecContentType.VIDEO, "BV_WATCH30D"))
        assertTrue(engine2.shouldBlockCandidate(RecContentType.VIDEO, "BV_WATCH60D"))
        assertTrue(engine2.shouldBlockCandidate(RecContentType.ARTICLE, "ART_DISLIKE"))
        assertFalse(engine2.shouldBlockCandidate(RecContentType.VIDEO, "BV_FASTSWIPE"))

        // Advance +4 days -> 3d exposure expires, 14d/30d/60d/dislike stay blocked
        nowMs += 4L * day
        assertFalse(engine2.shouldBlockCandidate(RecContentType.VIDEO, "BV_EXP3D"))
        assertTrue(engine2.shouldBlockCandidate(RecContentType.ARTICLE, "ART_CLICK14D"))
        assertTrue(engine2.shouldBlockCandidate(RecContentType.VIDEO, "BV_WATCH14D"))
        assertTrue(engine2.shouldBlockCandidate(RecContentType.VIDEO, "BV_WATCH30D"))

        // Advance to +15 days -> 14d cooldowns expire, 30d/60d/dislike stay blocked
        nowMs += 11L * day
        assertFalse(engine2.shouldBlockCandidate(RecContentType.ARTICLE, "ART_CLICK14D"))
        assertFalse(engine2.shouldBlockCandidate(RecContentType.VIDEO, "BV_WATCH14D"))
        assertTrue(engine2.shouldBlockCandidate(RecContentType.VIDEO, "BV_WATCH30D"))
        assertTrue(engine2.shouldBlockCandidate(RecContentType.VIDEO, "BV_WATCH60D"))

        // Advance to +31 days -> 30d expires, 60d & dislike stay blocked
        nowMs += 16L * day
        assertFalse(engine2.shouldBlockCandidate(RecContentType.VIDEO, "BV_WATCH30D"))
        assertTrue(engine2.shouldBlockCandidate(RecContentType.VIDEO, "BV_WATCH60D"))
        assertTrue(engine2.shouldBlockCandidate(RecContentType.ARTICLE, "ART_DISLIKE"))

        // Advance to +65 days -> 60d expires, dislike STILL permanently blocked!
        nowMs += 34L * day
        assertFalse(engine2.shouldBlockCandidate(RecContentType.VIDEO, "BV_WATCH60D"))
        assertTrue(engine2.shouldBlockCandidate(RecContentType.ARTICLE, "ART_DISLIKE"))
    }

    @Test
    fun crossPartitionDedupAndStaleCacheReflowPrevention() {
        val nowMs = 1_750_000_000_000L
        val store = InMemoryRecommendationStore()
        val engine = RecommendationEngine(store, clock = { nowMs }, random = Random(9))
        engine.loadFromStoreSync()

        // Simulate a stale reservoir pre-loaded earlier with BV_SHARED & BV_NEW1..BV_NEW5
        val staleReservoir = ArrayDeque(listOf("BV_SHARED", "BV_NEW1", "BV_NEW2", "BV_NEW3"))

        // Meanwhile, user genuinely saw BV_SHARED on the HOME tab!
        engine.recordGenuineExposure(RecContentType.VIDEO, "BV_SHARED", "跨分区共享视频", 501L, "二次元")

        // Now user switches to ACG tab and pops from the stale reservoir -> re-check MUST filter out BV_SHARED!
        val deliveredToAcg = staleReservoir.filterNot { bv ->
            engine.shouldBlockCandidate(RecContentType.VIDEO, bv)
        }
        assertFalse("BV_SHARED" in deliveredToAcg)
        assertEquals(listOf("BV_NEW1", "BV_NEW2", "BV_NEW3"), deliveredToAcg)
    }

    @Test
    fun similarityDetectsRepostsAndForwardedDynamicsWhileProtectingSeriesEpisodes() {
        val fpOriginal = ContentSimilarity.fingerprintOf(
            contentId = "BV_A",
            title = "【深度评测】RTX 5090 实测性能与功耗全面解析！",
            authorMid = 1001L,
            durationSec = 600,
            coverUrl = "https://i0.hdslb.com/bfs/archive/abc123456.jpg",
        )
        val fpRepost = ContentSimilarity.fingerprintOf(
            contentId = "BV_B",
            title = "RTX 5090 实测性能与功耗全面解析",
            authorMid = 2002L,
            durationSec = 602,
            coverUrl = "https://i1.hdslb.com/bfs/archive/xyz987654.jpg",
        )
        assertTrue(ContentSimilarity.isNearDuplicate(fpRepost, fpOriginal))

        // Distinct episodes of the same series MUST NOT be falsely deduplicated!
        val ep1 = ContentSimilarity.fingerprintOf(
            contentId = "BV_EP1",
            title = "【保姆级教程】零基础入门 Kotlin 与 Compose 开发 第1集",
            authorMid = 3003L,
            durationSec = 900,
        )
        val ep2 = ContentSimilarity.fingerprintOf(
            contentId = "BV_EP2",
            title = "【保姆级教程】零基础入门 Kotlin 与 Compose 开发 第2集",
            authorMid = 3003L,
            durationSec = 910,
        )
        assertFalse(ContentSimilarity.isNearDuplicate(ep2, ep1))

        // Forwarded dynamic referencing the same original dynamic ID MUST be deduplicated via secondaryId
        val store = InMemoryRecommendationStore()
        val engine = RecommendationEngine(store, random = Random(11))
        engine.loadFromStoreSync()
        engine.recordGenuineExposure(
            type = RecContentType.ARTICLE,
            contentId = "DYN_1001",
            secondaryId = "ORIG_9999",
            title = "转发动态 A",
            authorMid = 11L,
            category = "空间动态",
        )
        assertTrue(
            engine.shouldBlockCandidate(
                type = RecContentType.ARTICLE,
                contentId = "DYN_2002",
                secondaryId = "ORIG_9999",
                title = "完全不同评论文字的转发动态 B",
                authorMid = 22L,
            )
        )
    }

    @Test
    fun authorAndCategoryDiversityCapsAreEnforced() {
        val store = InMemoryRecommendationStore()
        val engine = RecommendationEngine(store, random = Random(13))
        engine.loadFromStoreSync()

        val spamTitles = listOf(
            "黑神话悟空全boss无伤速通",
            "塞尔达王国之泪红月机制解析",
            "艾尔登法环dlc新武器排行",
            "空洞骑士丝之歌世界观预测",
            "博德之门荣誉模式开荒构筑",
            "只狼苇名一心极限打铁演示",
            "怪物猎人荒野太刀连招教学",
            "赛博朋克夜之城隐藏彩蛋盘点",
            "女神异闻录音乐设计深度赏析",
            "死亡搁浅快递路线效率规划",
        )
        val divTitles = listOf(
            "骁龙旗舰芯片能效曲线实测",
            "成都巷子里的地道冒菜探店",
            "宋代点茶文化与美学复兴",
            "春季新番作画分镜逐帧拉片",
            "初音未来魔法未来舞台现场",
            "富士胶片模拟夜景扫街分享",
            "极简主义衣橱整理实用心得",
            "新能源汽车冬季续航真实测试",
            "心理学拖延症成因与破解办法",
            "手工皮具缝制零钱包完整记录",
            "北欧极光星空延时摄影大片",
            "家庭阳台种植小番茄丰收记",
        )
        // 10 videos from the SAME spammy author + 12 videos from distinct authors across varied categories
        val spamAuthor = spamTitles.mapIndexed { idx, t ->
            makeVideoCand("BV_SPAM_${idx + 1}", title = t, authorMid = 999L, category = "游戏", viewCount = 500_000L)
        }
        val diverse = divTitles.mapIndexed { idx, t ->
            val cats = listOf("科技", "美食", "历史", "动漫", "音乐", "摄影")
            makeVideoCand("BV_DIV_${idx + 1}", title = t, authorMid = 2000L + idx, category = cats[idx % cats.size], viewCount = 30_000L)
        }

        val ranked = engine.rankAndDiversify(
            candidates = spamAuthor + diverse,
            targetCount = 10,
            isComprehensiveHome = true,
        )
        assertEquals(10, ranked.size)
        val spamCountIn10 = ranked.count { it.startsWith("BV_SPAM_") }
        assertTrue("Expected <= 2 items from same author in 10, got $spamCountIn10", spamCountIn10 <= RecommendationConfig.MAX_SAME_AUTHOR_IN_10)

        // Check no two adjacent items belong to the spam author
        for (i in 1 until ranked.size) {
            assertFalse(ranked[i].startsWith("BV_SPAM_") && ranked[i - 1].startsWith("BV_SPAM_"))
        }
    }

    @Test
    fun interestLearningWithTimeDecayAndDuplicateEventGuard() {
        val day = RecommendationConfig.DAY_MS
        var nowMs = 1_750_000_000_000L
        val store = InMemoryRecommendationStore()
        val engine = RecommendationEngine(store, clock = { nowMs }, random = Random(5))
        engine.loadFromStoreSync()

        // Stale interest 28 days ago (2 half-lives -> decayed to 25%)
        engine.recordBehavior(
            type = RecContentType.VIDEO,
            contentId = "BV_OLD",
            behavior = RecBehaviorType.FAVORITE,
            title = "【古风】笛子演奏欣赏",
            authorMid = 401L,
            category = "音乐",
        )
        // Duplicate exact same favorite event on same item in same session MUST NOT double count
        val beforeDup = engine.getInterestScore("category", "音乐", nowMs)
        engine.recordBehavior(
            type = RecContentType.VIDEO,
            contentId = "BV_OLD",
            behavior = RecBehaviorType.FAVORITE,
            title = "【古风】笛子演奏欣赏",
            authorMid = 401L,
            category = "音乐",
        )
        assertEquals(beforeDup, engine.getInterestScore("category", "音乐", nowMs), 0.001)

        // Advance 28 days and record fresh strong interest in AI/DeepSeek
        nowMs += 28L * day
        engine.recordBehavior(
            type = RecContentType.VIDEO,
            contentId = "BV_FRESH",
            behavior = RecBehaviorType.FAVORITE,
            title = "【DeepSeek】开源大模型原理剖析",
            authorMid = 402L,
            category = "AI科技",
        )

        val oldDecayed = engine.getInterestScore("category", "音乐", nowMs)
        val freshScore = engine.getInterestScore("category", "AI科技", nowMs)
        assertTrue("Fresh interest ($freshScore) should strongly exceed 28-day stale interest ($oldDecayed)", freshScore > oldDecayed * 3.0)
    }

    @Test
    fun concurrentRefreshesNeverEmitDuplicateDispatches() = runBlocking {
        val store = InMemoryRecommendationStore()
        val engine = RecommendationEngine(store, random = Random(21))
        engine.loadFromStoreSync()

        val candidates = (1..60).map { i ->
            val topics = listOf("摄影", "美食", "数码", "历史", "游戏", "动漫", "音乐", "电影", "旅行", "科学")
            val verbs = listOf("评测", "探店", "解析", "分享", "体验", "漫谈")
            makeArticleCand(
                id = "ART_$i",
                title = "深度${topics[i % topics.size]}专题${verbs[(i / 10) % verbs.size]}独立记录编号${i * 137 + 19}",
                authorMid = 5000L + i,
            )
        }
        val lock = Any()
        val batches = (1..4).map {
            async(Dispatchers.Default) {
                synchronized(lock) {
                    val picked = engine.rankAndDiversify(candidates, targetCount = 15, isComprehensiveHome = true)
                    engine.markDispatchedBatch(RecContentType.ARTICLE, picked.map { it to "" })
                    picked
                }
            }
        }.awaitAll()

        val allIds = batches.flatten()
        assertEquals("All 60 delivered IDs across 4 concurrent refreshes must be unique", allIds.size, allIds.toSet().size)
    }

    @Test
    fun pruningPreservesDislikedItemsWhileEnforcingCap() {
        val store = InMemoryRecommendationStore()
        val engine = RecommendationEngine(store, random = Random(3))
        engine.loadFromStoreSync()

        engine.recordBehavior(RecContentType.VIDEO, "BV_PERM_BLOCK", RecBehaviorType.DISLIKE, "永久屏蔽视频", 10L, "广告")
        for (i in 1..25) {
            engine.recordGenuineExposure(RecContentType.VIDEO, "BV_CAP_$i", "视频$i", 100L + i, "科技")
        }
        engine.flushNowSync()
        store.pruneOldExposures(RecContentType.VIDEO, keepLimit = 10)

        val engineAfterRestart = RecommendationEngine(store, random = Random(3))
        engineAfterRestart.loadFromStoreSync()
        assertTrue("Disliked item must survive pruning", engineAfterRestart.shouldBlockCandidate(RecContentType.VIDEO, "BV_PERM_BLOCK"))
        // 10 retained non-disliked + 1 disliked = 11
        assertEquals(11, store.exposureCount(RecContentType.VIDEO))
    }
}
