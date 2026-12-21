package com.bilipure.music.core.preload

import com.bilipure.music.core.music.MusicClassificationEngine
import com.bilipure.music.core.music.MusicQualityFilter
import com.bilipure.music.core.music.MusicZone
import com.bilipure.music.core.network.BiliApiException
import com.bilipure.music.core.recommend.InMemoryRecommendationStore
import com.bilipure.music.core.recommend.RecommendationEngine
import com.bilipure.music.core.storage.BiliPureDatabase
import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.BiliArticleItem
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.LittleTvTab
import com.bilipure.music.domain.model.Track
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class SmartContentReserveTest {

    private fun makeArticle(idx: Int, authorMid: Long = 1000L + idx): BiliArticleItem = BiliArticleItem(
        id = 10_000L + idx,
        title = "独立评测专题第 $idx 篇：深度体验记录",
        summary = "深度体验分享 $idx",
        authorName = "作者$idx",
        authorMid = authorMid,
        coverUrl = "https://img.example.com/a_$idx.jpg",
        categoryName = "科技",
    )

    private fun makeVideo(idx: Int, authorMid: Long = 2000L + idx): BiliVideoItem = BiliVideoItem(
        bvid = "BV1VIDEO${idx.toString().padStart(5, '0')}",
        aid = 50_000L + idx,
        title = "小电视精选视频第 $idx 期：探索自然风光",
        authorName = "UP主$idx",
        authorMid = authorMid,
        coverUrl = "https://img.example.com/v_$idx.jpg",
        durationSec = 180 + (idx % 60),
    )

    private fun makeTrack(idx: Int, title: String = "夜空中最亮的星$idx", artist: String = "歌手$idx"): Track = Track(
        bvid = "BV1TRACK${idx.toString().padStart(5, '0')}",
        cid = 80_000L + idx,
        aid = 90_000L + idx,
        title = "$artist - $title",
        cleanTitle = title,
        artist = artist,
        artistMid = 3000L + idx,
        coverUrl = "https://img.example.com/t_$idx.jpg",
        durationSec = 220,
    )

    private fun createHarness(
        store: ContentReserveStore = InMemoryContentReserveStore(),
        accountRef: AtomicLong = AtomicLong(0L),
        envState: () -> PreloadEnvironment = { PreloadEnvironment() },
        clockRef: AtomicLong = AtomicLong(1_700_000_000_000L),
        onRateLimit: (Long) -> Unit = {},
    ): Pair<ContentReserveManager, PreloadScheduler> {
        val scheduler = PreloadScheduler(
            envProvider = PreloadEnvironmentProvider { envState() },
            clockMs = { clockRef.get() },
            onRateLimitDetected = onRateLimit,
        )
        val recEngine = RecommendationEngine(InMemoryRecommendationStore())
        val qualityFilter = MusicQualityFilter(MusicClassificationEngine())
        val mgr = ContentReserveManager(
            store = store,
            scheduler = scheduler,
            recommendationEngine = recEngine,
            qualityFilter = qualityFilter,
            accountIdProvider = { accountRef.get() },
            clockMs = { clockRef.get() },
        )
        return mgr to scheduler
    }

    @Test
    fun scenario1_coldStartWithCacheDeliversFastUnder100Ms() {
        val store = InMemoryContentReserveStore()
        val (mgr, _) = createHarness(store = store)
        val batch = (1..60).map { makeArticle(it) }
        mgr.ingestArticles(ArticleTopicTab.ALL, batch, source = "prewarm")

        val pop = mgr.popArticleBatch(ArticleTopicTab.ALL, count = 15, feedbackProfile = ArticleFeedbackProfile())
        assertNotNull("Cold-start reserve should deliver cached batch immediately", pop)
        assertEquals(15, pop!!.items.size)
        assertEquals(1, pop.layer)
        assertTrue("Expected reserve pop < 100ms, got ${pop.elapsedMs}ms", pop.elapsedMs < 100L)
        // Prefetched items still sitting in reserve remain unexposed & unconsumed!
        assertEquals(45, pop.remainingAvailable)
    }

    @Test
    fun scenario2_consecutiveRefreshesAchieveZeroRepeatAcrossBatches() {
        val (mgr, _) = createHarness()
        mgr.ingestArticles(ArticleTopicTab.ALL, (1..120).map { makeArticle(it) })

        val seenAll = mutableSetOf<Long>()
        var active = emptySet<Long>()
        repeat(5) { round ->
            val pop = mgr.popArticleBatch(ArticleTopicTab.ALL, count = 15, activeFeedIds = active)
            assertNotNull("Round $round should serve from reserve", pop)
            assertEquals(15, pop!!.items.size)
            val ids = pop.items.map { it.id }
            assertEquals("Intra-batch duplicates must be 0", ids.size, ids.toSet().size)
            val overlap = ids.count { it in seenAll }
            assertEquals("Cross-batch repeat in round $round must be 0", 0, overlap)
            seenAll += ids
            active = ids.toSet()
        }
        assertEquals(75, seenAll.size)
    }

    @Test
    fun scenario3_offlineModeServesCachedReserveWithoutNetwork() = runBlocking {
        val env = AtomicBoolean(false) // offline
        val (mgr, scheduler) = createHarness(envState = { PreloadEnvironment(isOnline = env.get()) })
        mgr.ingestVideos(LittleTvTab.HOME, (1..40).map { makeVideo(it) })

        // Background refill must NOT run when offline
        assertFalse(scheduler.isBackgroundAllowedNow(isBackgroundWork = true))

        // Foreground user can still browse local reserve seamlessly while offline
        val pop = mgr.popVideoBatch(LittleTvTab.HOME, count = 15)
        assertNotNull(pop)
        assertEquals(15, pop!!.items.size)
        assertEquals(25, pop.remainingAvailable)
    }

    @Test
    fun scenario4and5_rateLimitHaltsBackgroundAndRecoversAfterCooldown() = runBlocking {
        val clock = AtomicLong(1_700_000_000_000L)
        val cooldownUntil = AtomicLong(0L)
        val rateLimitedOnce = AtomicBoolean(true)
        val (mgr, scheduler) = createHarness(
            clockRef = clock,
            envState = {
                PreloadEnvironment(
                    isOnline = true,
                    isRiskCooldownActive = clock.get() < cooldownUntil.get(),
                )
            },
            onRateLimit = { dur -> cooldownUntil.set(clock.get() + dur) },
        )

        mgr.attachRefillExecutor(object : ReserveRefillExecutor {
            override suspend fun fetchArticles(topic: ArticleTopicTab, page: Int, dynamicOffset: String): Pair<List<BiliArticleItem>, String> {
                if (rateLimitedOnce.compareAndSet(true, false)) {
                    throw BiliApiException(-412, "风控限流")
                }
                return (1..20).map { makeArticle(it) } to ""
            }
            override suspend fun fetchVideos(tab: LittleTvTab, page: Int) = emptyList<BiliVideoItem>()
            override suspend fun fetchMusicZone(zone: MusicZone) = emptyList<Track>()
            override suspend fun fetchDaily24Candidates() = emptyList<Track>()
            override suspend fun fetchHeartbeatCandidates(allowAi: Boolean) = emptyList<Track>()
        })

        // Keep heartbeat & daily24 stocked so worker targets article:ALL directly
        mgr.ingestHeartbeatTracks((1..25).map { makeTrack(it) }, redHeartTracks = emptyList())
        mgr.ingestDaily24Candidates((30..60).map { makeTrack(it) })

        // Trigger worker cycle -> hits -412 inside fetchArticles -> enters cooldown & backoff without throwing or clearing reserve
        val firstRefilled = mgr.runBackgroundWorkerCycle()
        assertEquals(0, firstRefilled)
        assertTrue("Pool should enter backoff after 412", scheduler.isPoolInBackoff(ContentReserveConfig.articlePoolKey(ArticleTopicTab.ALL)))
        assertFalse("Background must stay paused during risk cooldown", scheduler.isBackgroundAllowedNow(true))

        // Advance clock past cooldown & backoff -> network recovery succeeds and fills reserve!
        clock.addAndGet(10L * 60_000L)
        assertTrue(scheduler.isBackgroundAllowedNow(true))
        val refilled = mgr.runBackgroundWorkerCycle()
        assertTrue("Recovery cycle should refill low-stock pool", refilled >= 1)
        assertTrue(mgr.store.countAvailable(0L, ContentReserveConfig.articlePoolKey(ArticleTopicTab.ALL), clock.get()) >= 15)
    }

    @Test
    fun scenario6_videoPlaybackP0PreemptsBackgroundRefill() = runBlocking {
        val (_, scheduler) = createHarness()
        val cancelledDuringPlayback = AtomicBoolean(false)
        val started = AtomicBoolean(false)

        val enqueued = scheduler.enqueueBackgroundRefill("video:HOME", PreloadPriority.P4_SECONDARY_FEEDS) {
            started.set(true)
            try {
                delay(5_000L)
            } finally {
                cancelledDuringPlayback.set(true)
            }
        }
        assertTrue(enqueued)
        delay(80L)
        assertTrue(started.get())

        // Video player enters buffering / seeking (P0) -> immediately preempts background refill!
        scheduler.setVideoPlaybackBusy(true)
        assertFalse(scheduler.isBackgroundAllowedNow(false))
        delay(80L)
        assertTrue("Active background refill should be preempted on P0 video playback", cancelledDuringPlayback.get())

        // Playback stabilizes -> background allowed again
        scheduler.setVideoPlaybackBusy(false)
        assertTrue(scheduler.isBackgroundAllowedNow(false))
    }

    @Test
    fun scenario7and13_workControllerRegistersAndCancelsWhenDisabled() = runBlocking {
        var periodicCalls = 0
        var delayedCalls = 0
        var lastEnabled = false
        val fakeWork = object : BackgroundWorkController {
            override fun syncPeriodicSchedule(
                smartPreloadEnabled: Boolean,
                backgroundPreloadEnabled: Boolean,
                wifiOnly: Boolean,
                pauseOnLowBattery: Boolean,
                intervalHours: Int,
            ) {
                periodicCalls++
                lastEnabled = smartPreloadEnabled && backgroundPreloadEnabled
            }

            override fun scheduleDelayedBackgroundCheck(
                smartPreloadEnabled: Boolean,
                backgroundPreloadEnabled: Boolean,
                wifiOnly: Boolean,
                pauseOnLowBattery: Boolean,
                hasLowInventory: Boolean,
            ) {
                if (smartPreloadEnabled && backgroundPreloadEnabled && hasLowInventory) delayedCalls++
            }

            override fun cancelAll() {
                lastEnabled = false
            }
        }

        val smartEnabled = AtomicBoolean(true)
        val aiCalledInBg = AtomicBoolean(false)
        val (mgr, scheduler) = createHarness(
            envState = { PreloadEnvironment(smartPreloadEnabled = smartEnabled.get(), backgroundPreloadEnabled = smartEnabled.get()) },
        )
        mgr.attachRefillExecutor(object : ReserveRefillExecutor {
            override suspend fun fetchArticles(topic: ArticleTopicTab, page: Int, dynamicOffset: String) = emptyList<BiliArticleItem>() to ""
            override suspend fun fetchVideos(tab: LittleTvTab, page: Int) = emptyList<BiliVideoItem>()
            override suspend fun fetchMusicZone(zone: MusicZone) = emptyList<Track>()
            override suspend fun fetchDaily24Candidates() = emptyList<Track>()
            override suspend fun fetchHeartbeatCandidates(allowAi: Boolean): List<Track> {
                if (allowAi) aiCalledInBg.set(true)
                return (1..10).map { makeTrack(it) }
            }
        })

        // Startup registers periodic work; leaving app with low stock registers delayed work
        fakeWork.syncPeriodicSchedule(true, true, true, true, 2)
        assertTrue(lastEnabled)
        assertTrue(mgr.hasNoticeableLowInventory())
        fakeWork.scheduleDelayedBackgroundCheck(true, true, true, true, mgr.hasNoticeableLowInventory())
        assertEquals(1, delayedCalls)

        // Worker cycle runs with allowAi = false ALWAYS!
        val refilled = mgr.runBackgroundWorkerCycle()
        assertTrue(refilled >= 1)
        assertFalse("Background worker must NEVER invoke paid AI API", aiCalledInBg.get())

        // Disabling Smart Preload immediately stops background work & cancels schedule
        smartEnabled.set(false)
        scheduler.cancelAllBackground("user_disabled")
        fakeWork.syncPeriodicSchedule(false, true, true, true, 2)
        assertFalse(lastEnabled)
        assertFalse(scheduler.isBackgroundAllowedNow(true))
        assertEquals(0, mgr.runBackgroundWorkerCycle())
    }

    @Test
    fun scenario8_processDeathRecoveryRestoresPersistedReserve() {
        val persistentStore = InMemoryContentReserveStore()
        val (mgrBeforeKill, _) = createHarness(store = persistentStore)
        mgrBeforeKill.ingestVideos(LittleTvTab.HOME, (1..45).map { makeVideo(it) })
        mgrBeforeKill.ingestMusicZoneTracks(MusicZone.INSTRUMENTAL, (1..50).map { makeTrack(it, "钢琴曲$it", "久石让$it") })

        // Simulate process death & cold restart: brand-new manager over the same persistent store
        val (mgrAfterRestart, _) = createHarness(store = persistentStore)
        val recoveredVideos = mgrAfterRestart.popVideoBatch(LittleTvTab.HOME, count = 15)
        val recoveredInst = mgrAfterRestart.popMusicZoneBatch(MusicZone.INSTRUMENTAL, count = 40)

        assertNotNull(recoveredVideos)
        assertEquals(15, recoveredVideos!!.items.size)
        assertNotNull(recoveredInst)
        assertEquals(40, recoveredInst!!.items.size)
    }

    @Test
    fun scenario9and10_heartbeatNeverMixesFavoritesAndPurgesNewlyFavoritedSongs() {
        val (mgr, _) = createHarness()
        val fav1 = makeTrack(1, title = "晴天", artist = "周杰伦")
        val fav2 = makeTrack(2, title = "稻香", artist = "周杰伦")
        val favorites = listOf(fav1, fav2)

        // Include exact favorite, cross-uploader re-upload of favorite title, and 12 genuine new tracks
        val reuploadOfFav1 = makeTrack(99, title = "晴天", artist = "某搬运UP主")
        val newTracks = (10..25).map { makeTrack(it, title = "全新宝藏曲$it", artist = "独立歌手$it") }
        mgr.ingestHeartbeatTracks(listOf(fav1, reuploadOfFav1) + newTracks, redHeartTracks = favorites)

        // First pop: ZERO favorites & ZERO cross-uploader duplicate titles!
        val pop1 = mgr.popHeartbeatBatch(count = 10, redHeartTracks = favorites)
        assertNotNull(pop1)
        assertEquals(10, pop1!!.items.size)
        val favBvids = favorites.map { it.bvid }.toSet()
        assertTrue(pop1.items.none { it.bvid in favBvids })
        assertTrue(pop1.items.none { it.bvid == reuploadOfFav1.bvid })

        // User adds track #22 (still sitting in reserve) to Favorites -> immediately purged from Heartbeat reserve!
        val newlyFav = makeTrack(22, title = "全新宝藏曲22", artist = "独立歌手22")
        val removed = mgr.onFavoriteAdded(newlyFav)
        assertTrue("Newly favorited song must be invalidated immediately", removed >= 1)

        // Next continuation pop: must NOT return newlyFav or any old favorites even when fewer than 10 remain!
        val pop2 = mgr.popHeartbeatBatch(count = 10, redHeartTracks = favorites + newlyFav)
        assertNotNull(pop2)
        assertTrue(pop2!!.items.none { it.bvid == newlyFav.bvid })
        assertTrue(pop2.items.none { it.bvid in favBvids })
        // Must NEVER pad short remaining count with Red-Heart songs!
        assertTrue(pop2.items.size <= 6)
    }

    @Test
    fun scenario11_accountSwitchIsolatesReservesCompletely() {
        val store = InMemoryContentReserveStore()
        val accountId = AtomicLong(0L) // Guest
        val (mgr, _) = createHarness(store = store, accountRef = accountId)

        mgr.ingestArticles(ArticleTopicTab.ALL, (1..20).map { makeArticle(it) })
        assertEquals(20, store.countAvailable(0L, ContentReserveConfig.articlePoolKey(ArticleTopicTab.ALL), 1_700_000_000_000L))

        // Switch to User A (UID 10001) -> must NOT see Guest's reserve
        accountId.set(10001L)
        assertNull(mgr.popArticleBatch(ArticleTopicTab.ALL, count = 10))
        mgr.ingestArticles(ArticleTopicTab.ALL, (101..120).map { makeArticle(it) })

        // Switch to User B (UID 20002) -> must NOT see User A's or Guest's reserve
        accountId.set(20002L)
        assertNull(mgr.popArticleBatch(ArticleTopicTab.ALL, count = 10))

        // Switch back to User A -> User A's reserve is still intact and isolated!
        accountId.set(10001L)
        val popA = mgr.popArticleBatch(ArticleTopicTab.ALL, count = 10)
        assertNotNull(popA)
        assertTrue(popA!!.items.all { it.id in 10_101L..10_120L })
    }

    @Test
    fun scenario12_concurrentRefreshesNeverConsumeSameBatchTwice() = runBlocking {
        val (mgr, _) = createHarness()
        mgr.ingestArticles(ArticleTopicTab.ALL, (1..60).map { makeArticle(it) })

        // Fire 4 concurrent refreshes simultaneously on IO threads
        val results = (1..4).map {
            async(kotlinx.coroutines.Dispatchers.IO) {
                mgr.popArticleBatch(ArticleTopicTab.ALL, count = 15, allowSecondaryLayer = false)
            }
        }.awaitAll()

        val allIds = results.flatMap { it?.items.orEmpty().map { a -> a.id } }
        assertEquals("4 concurrent pops of 15 from 60 items should deliver all 60 items", 60, allIds.size)
        assertEquals("Concurrent pops must have 0 duplicate consumption", 60, allIds.toSet().size)
    }

    @Test
    fun clearReserveCacheEmptiesOnlyReserveTablesAndSchemaIsV4() {
        assertTrue(BiliPureDatabase.DB_VERSION >= 4)
        val (mgr, _) = createHarness()
        mgr.ingestArticles(ArticleTopicTab.ALL, (1..30).map { makeArticle(it) })
        mgr.ingestVideos(LittleTvTab.HOME, (1..30).map { makeVideo(it) })
        assertTrue(mgr.getInventorySnapshot().totalAvailableItems >= 60)
        assertTrue(mgr.getInventorySnapshot().estimatedStorageBytes > 0L)

        mgr.clearRecommendationReserveCache()
        val after = mgr.getInventorySnapshot()
        assertEquals(0, after.totalAvailableItems)
        assertEquals(0L, after.estimatedStorageBytes)
    }
}
