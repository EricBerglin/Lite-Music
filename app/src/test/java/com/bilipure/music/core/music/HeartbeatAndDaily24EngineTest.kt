package com.bilipure.music.core.music

import com.bilipure.music.core.storage.BiliPureDatabase
import com.bilipure.music.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive unit & simulation tests for:
 * - P0 Heartbeat Mode (full Red-Heart profile, stratified sampling, multi-channel ranking, 2-new+1-heart interleaving)
 * - P1 Daily 24 (24-track composition, same-day cache, cross-day refresh, 7-day anti-repeat, cold start, fallback)
 * - Unified MusicQualityFilter & multi-layer cross-uploader deduplication
 * - MusicBehaviorTracker (false-positive guards, per-session dedup, time decay)
 */
class HeartbeatAndDaily24EngineTest {

    private fun track(
        bvid: String,
        title: String,
        artist: String,
        durationSec: Int = 220,
        cover: String = "https://i0.hdslb.com/$bvid.jpg",
    ): Track = Track(
        bvid = bvid,
        cid = 1000L,
        title = title,
        artist = artist,
        artistMid = 100L,
        durationSec = durationSec,
        coverUrl = cover,
    )

    private fun cand(
        bvid: String,
        title: String,
        artist: String,
        durationSec: Int = 220,
        playCount: Long = 350_000L,
        likeCount: Long = 22_000L,
        favCount: Long = 16_000L,
        coinCount: Long = 8_000L,
        tags: List<String> = emptyList(),
        isOfficialToplist: Boolean = false,
        officialHeat: Long = 0L,
        publishTimeSec: Long = System.currentTimeMillis() / 1000L - 10L * 86_400L,
    ): MusicCandidate = MusicCandidate(
        track = track(bvid, title, artist, durationSec),
        playCount = playCount,
        likeCount = likeCount,
        favoriteCount = favCount,
        coinCount = coinCount,
        tags = tags,
        isOfficialToplist = isOfficialToplist,
        officialHeat = officialHeat,
        publishTimeSec = publishTimeSec,
    )

    // 1. Red-Heart playlist sizes: 0, 3, 30, 200 + stratified sampling
    @Test
    fun heartPlaylistScalesFromEmptyToLargeWithStratifiedSampling() {
        val manager = MusicTasteProfileManager()

        // Empty
        val emptySnap = manager.rebuildFromRedHeartPlaylist(emptyList(), force = true)
        assertEquals(0, emptySnap.totalHeartCount)
        assertTrue(manager.buildStratifiedHeartSample(emptyList(), emptySnap).isEmpty())

        // Small (3 songs)
        val small = listOf(
            track("BV1S01", "夜に駆ける", "YOASOBI"),
            track("BV1S02", "アイドル", "YOASOBI"),
            track("BV1S03", "Lemon", "米津玄師"),
        )
        val smallSnap = manager.rebuildFromRedHeartPlaylist(small, force = true)
        assertEquals(3, smallSnap.totalHeartCount)
        assertEquals(3, manager.buildStratifiedHeartSample(small, smallSnap, sampleSize = 20).size)

        // Medium (30 songs)
        val medium = (1..30).map { i ->
            track("BV1M$i", "晴天 第${i}章", if (i <= 10) "周杰伦" else if (i <= 20) "林俊杰" else "歌手$i")
        }
        val medSnap = manager.rebuildFromRedHeartPlaylist(medium, force = true)
        assertEquals(30, medSnap.totalHeartCount)
        val medSample = manager.buildStratifiedHeartSample(medium, medSnap, sampleSize = 20)
        assertEquals(20, medSample.size)
        assertEquals(20, medSample.map { it.bvid }.toSet().size)

        // Large (200 songs) — prompt summary stays compact, sample stays capped at 20
        val large = (1..200).map { i ->
            val artist = when {
                i <= 50 -> "YOASOBI"
                i <= 90 -> "米津玄師"
                i <= 130 -> "Aimer"
                else -> "IndieArtist$i"
            }
            val title = if (i % 5 == 0) "夜の記憶 $i" else "Song Title $i"
            track("BV1L$i", title, artist)
        }
        val largeSnap = manager.rebuildFromRedHeartPlaylist(large, force = true)
        assertEquals(200, largeSnap.totalHeartCount)
        val highEng = setOf("BV1L10", "BV1L20", "BV1L60")
        val largeSample = manager.buildStratifiedHeartSample(large, largeSnap, highEngagementBvids = highEng, sampleSize = 20)
        assertEquals(20, largeSample.size)
        assertTrue("Recent Red-Heart songs should be represented in stratified sample", largeSample.any { it.bvid in (1..10).map { n -> "BV1L$n" } })
        assertTrue("High-engagement songs should be represented in stratified sample", largeSample.any { it.bvid in highEng })
        val summary = largeSnap.toCompactPromptSummary()
        assertTrue("Compact AI summary must not dump entire 200-song list", summary.length < 700)
    }

    // 2. Distinct user tastes produce distinctly different Heartbeat & Daily 24 rankings
    @Test
    fun distinctTasteProfilesProduceClearlyDifferentRecommendations() {
        val jpUserHearts = listOf(
            track("BV1JPH1", "夜に駆ける", "YOASOBI"),
            track("BV1JPH2", "群青", "YOASOBI"),
            track("BV1JPH3", "残響散歌", "Aimer"),
            track("BV1JPH4", "Lemon", "米津玄師"),
            track("BV1JPH5", "KICK BACK", "米津玄師"),
        )
        val cnUserHearts = listOf(
            track("BV1CNH1", "晴天", "周杰伦"),
            track("BV1CNH2", "七里香", "周杰伦"),
            track("BV1CNH3", "江南", "林俊杰"),
            track("BV1CNH4", "十年", "陈奕迅"),
            track("BV1CNH5", "浮夸", "陈奕迅"),
        )

        val sharedPool = listOf(
            cand("BV1P01", "アイドル Official MV", "YOASOBI", tags = listOf("日语", "JPOP", "动漫")),
            cand("BV1P02", "勇者 Official MV", "YOASOBI", tags = listOf("日语", "JPOP", "治愈")),
            cand("BV1P03", "カタオモイ", "Aimer", tags = listOf("日语", "抒情")),
            cand("BV1P04", "地球儀", "米津玄師", tags = listOf("日语", "动漫")),
            cand("BV1P05", "夜曲 官方MV", "周杰伦", tags = listOf("华语", "国语", "R&B")),
            cand("BV1P06", "修炼爱情 官方MV", "林俊杰", tags = listOf("华语", "国语", "抒情")),
            cand("BV1P07", "富士山下 官方MV", "陈奕迅", tags = listOf("华语", "粤语", "抒情")),
            cand("BV1P08", "稻香 官方MV", "周杰伦", tags = listOf("华语", "国语", "流行")),
        )

        val jpEngine = HeartbeatRecommendationEngine()
        val jpPlan = jpEngine.prepareRecallPlan(jpUserHearts, seed = 42L)
        val jpRecs = jpEngine.rankNewRecommendations(jpPlan, emptyList(), sharedPool, emptyList(), desiredCount = 4, seed = 42L)

        val cnEngine = HeartbeatRecommendationEngine()
        val cnPlan = cnEngine.prepareRecallPlan(cnUserHearts, seed = 42L)
        val cnRecs = cnEngine.rankNewRecommendations(cnPlan, emptyList(), sharedPool, emptyList(), desiredCount = 4, seed = 42L)

        val jpTopArtists = jpRecs.take(3).map { it.artist }.toSet()
        val cnTopArtists = cnRecs.take(3).map { it.artist }.toSet()
        assertTrue("JP user top picks should be Japanese artists: $jpTopArtists", jpTopArtists.all { it in setOf("YOASOBI", "Aimer", "米津玄師") })
        assertTrue("CN user top picks should be Chinese artists: $cnTopArtists", cnTopArtists.all { it in setOf("周杰伦", "林俊杰", "陈奕迅") })
        assertNotEquals(jpRecs.map { it.bvid }, cnRecs.map { it.bvid })
    }

    // 3. Adding and removing Red-Heart songs immediately updates the taste profile
    @Test
    fun addingAndRemovingRedHeartUpdatesTasteProfile() {
        val manager = MusicTasteProfileManager()
        val base = listOf(
            track("BV1U01", "晴天", "周杰伦"),
            track("BV1U02", "七里香", "周杰伦"),
        )
        val snap1 = manager.rebuildFromRedHeartPlaylist(base, force = true)
        assertTrue("周杰伦" in snap1.topArtists(3))
        assertFalse("YOASOBI" in snap1.topArtists(5))

        // Add 3 YOASOBI songs
        val added = listOf(
            track("BV1U03", "夜に駆ける", "YOASOBI"),
            track("BV1U04", "群青", "YOASOBI"),
            track("BV1U05", "アイドル", "YOASOBI"),
        ) + base
        val snap2 = manager.rebuildFromRedHeartPlaylist(added, force = true)
        assertEquals(5, snap2.totalHeartCount)
        assertTrue("YOASOBI" in snap2.topArtists(3))

        // Remove YOASOBI songs
        val snap3 = manager.rebuildFromRedHeartPlaylist(base, force = true)
        assertEquals(2, snap3.totalHeartCount)
        assertFalse("YOASOBI" in snap3.topArtists(5))
    }

    // 4 & 5. No-AI-Key local Heartbeat + 2-new + 1-heart cadence + non-adjacent artist spacing
    @Test
    fun heartbeatWorksWithoutAiKeyAndNeverInsertsFavorites() {
        val engine = HeartbeatRecommendationEngine()
        val hearts = listOf(
            track("BV1H01", "晴天", "周杰伦"),
            track("BV1H02", "江南", "林俊杰"),
            track("BV1H03", "十年", "陈奕迅"),
        )
        val plan = engine.prepareRecallPlan(hearts, seed = 7L)
        assertTrue(plan.searchQueries.isNotEmpty())

        val localPool = listOf(
            cand("BV1N01", "夜曲 官方MV", "周杰伦", tags = listOf("华语")),
            cand("BV1N02", "修炼爱情 官方MV", "林俊杰", tags = listOf("华语")),
            cand("BV1N03", "富士山下 官方MV", "陈奕迅", tags = listOf("华语", "粤语")),
            cand("BV1N04", "红豆 官方MV", "王菲", tags = listOf("华语")),
            cand("BV1N05", "起风了 官方MV", "买辣椒也用券", tags = listOf("华语")),
            cand("BV1N06", "光年之外 官方MV", "邓紫棋", tags = listOf("华语")),
            // Same song as Red-Heart BV1H01 uploaded by a different uploader -> MUST be excluded!
            cand("BV1DUP_HEART", "【无损】晴天 - 周杰伦", "音乐搬运工", tags = listOf("华语")),
        )

        val newRecs = engine.rankNewRecommendations(
            plan = plan,
            aiCandidates = emptyList(), // No AI Key!
            relatedCandidates = localPool,
            searchCandidates = emptyList(),
            desiredCount = 6,
            seed = 7L,
        )
        assertEquals(6, newRecs.size)
        assertFalse("Same song as Red-Heart from another uploader must be excluded", newRecs.any { it.bvid == "BV1DUP_HEART" })

        val interleaved = engine.discoveryQueue(newRecs + hearts + localPool.last().track + newRecs, hearts, emptyList())
        assertEquals(newRecs.map { it.bvid }.toSet(), interleaved.map { it.bvid }.toSet())
        assertEquals(6, interleaved.size)
        assertTrue(engine.discoveryQueue(emptyList(), hearts, emptyList()).isEmpty())
        assertTrue(engine.discoveryQueue(newRecs, hearts, newRecs).isEmpty())
        // Check no adjacent duplicate artists
        for (i in 1 until interleaved.size) {
            assertNotEquals(
                "Adjacent tracks should not share the same artist at $i",
                interleaved[i - 1].artist,
                interleaved[i].artist,
            )
        }
    }

    // 6. Unified quality filter & multi-layer cross-uploader deduplication
    @Test
    fun qualityFilterRejectsJunkAndDeduplicatesSameSongKeepingBestVersion() {
        val filter = MusicQualityFilter()
        val junk = listOf(
            cand("BV1J01", "周杰伦经典歌曲合集 30首连播", "音乐搬运", durationSec = 2400),
            cand("BV1J02", "晴天 1小时循环版 学习专用", "循环君", durationSec = 3600),
            cand("BV1J03", "吉他教学：如何弹奏晴天", "吉他老师", durationSec = 420),
            cand("BV1J04", "老外第一次听晴天 Reaction 反应", "Reaction君", durationSec = 380),
            cand("BV1J05", "晴天 副歌片段 30秒", "剪辑号", durationSec = 30),
        )
        junk.forEach {
            assertFalse("Junk candidate must be rejected: ${it.track.title}", filter.isQualifiedSingle(it))
        }

        // Same song uploaded by 2 different uploaders: Official MV vs random repost
        val repost = cand(
            bvid = "BV1REP",
            title = "【搬运】周杰伦 - 晴天",
            artist = "搬运UP主",
            durationSec = 269,
            playCount = 12_000L,
            likeCount = 200L,
            favCount = 100L,
        )
        val official = cand(
            bvid = "BV1OFF",
            title = "周杰伦 - 晴天 (Official MV 官方完整版)",
            artist = "杰威尔音乐官方",
            durationSec = 269,
            playCount = 2_500_000L,
            likeCount = 180_000L,
            favCount = 140_000L,
            isOfficialToplist = true,
            officialHeat = 900_000L,
        )
        val deduped = filter.deduplicateBestVersions(listOf(repost, official))
        assertEquals(1, deduped.size)
        assertEquals("BV1OFF", deduped.first().track.bvid)
    }

    // 7 & 8. Daily 24: exact 24 tracks, same-day cache, cross-day update, 7-day anti-repeat, cold start, fallback
    @Test
    fun daily24Generates24QualifiedTracksWithCachingCrossDayRefreshAndFallback() {
        val store = InMemoryDailyRecommendationStore()
        val engine = DailyRecommendationEngine(store = store)

        val hearts = listOf(
            track("BV1DH1", "晴天", "周杰伦"),
            track("BV1DH2", "江南", "林俊杰"),
        )
        val nowSec = System.currentTimeMillis() / 1000L

        val official = (1..15).map { i ->
            cand(
                bvid = "BV1TOP$i",
                title = "热歌单曲$i 官方MV",
                artist = "热门歌手$i",
                playCount = 600_000L + i * 10_000L,
                likeCount = 45_000L,
                favCount = 35_000L,
                tags = listOf("华语", "流行"),
                isOfficialToplist = true,
                officialHeat = 500_000L,
                publishTimeSec = nowSec - (i * 3L) * 86_400L,
            )
        }
        val tastePool = (1..25).map { i ->
            cand(
                bvid = "BV1TST$i",
                title = "新发现曲目$i 完整版",
                artist = "华语歌手$i",
                playCount = 200_000L + i * 5_000L,
                likeCount = 18_000L,
                favCount = 14_000L,
                tags = listOf("华语", "抒情"),
                publishTimeSec = nowSec - (i * 2L) * 86_400L,
            )
        }
        val explorePool = (1..12).map { i ->
            cand(
                bvid = "BV1EXP$i",
                title = "Moonlight Serenade $i Official Audio",
                artist = "EnglishBand$i",
                playCount = 300_000L,
                likeCount = 20_000L,
                favCount = 15_000L,
                tags = listOf("英文", "欧美流行"),
            )
        }

        // Day 1 generation -> exactly 24 qualified tracks, none in Red-Heart, artist cap <= 2
        val day1 = engine.generateDaily24(
            redHeartTracks = hearts,
            historyTracks = emptyList(),
            officialToplist = official,
            hotZonePool = official,
            tasteDiscoveryPool = tastePool,
            artistPool = tastePool.take(6),
            explorePool = explorePool,
            dayKey = "20261217",
            forceRefresh = false,
        )
        assertEquals(24, day1.size)
        assertEquals(24, day1.map { it.bvid }.toSet().size)
        assertFalse(day1.any { it.bvid in setOf("BV1DH1", "BV1DH2") })
        assertTrue(day1.first().coverUrl.isNotBlank())
        val artistCounts = day1.groupingBy { it.artist }.eachCount()
        assertTrue("No artist should exceed 2 tracks in Daily 24", artistCounts.values.all { it <= 2 })

        // Same-day restart hits persistent cache identically (even if network pools are empty!)
        val sameDayCached = engine.generateDaily24(
            redHeartTracks = hearts,
            historyTracks = emptyList(),
            officialToplist = emptyList(),
            hotZonePool = emptyList(),
            tasteDiscoveryPool = emptyList(),
            artistPool = emptyList(),
            explorePool = emptyList(),
            dayKey = "20261217",
            forceRefresh = false,
        )
        assertEquals(day1.map { it.bvid }, sameDayCached.map { it.bvid })

        // Cross-day refresh produces a new 24-track playlist penalizing yesterday's songs
        val day2 = engine.generateDaily24(
            redHeartTracks = hearts,
            historyTracks = emptyList(),
            officialToplist = official,
            hotZonePool = official,
            tasteDiscoveryPool = tastePool,
            artistPool = tastePool.take(6),
            explorePool = explorePool,
            dayKey = "20261218",
            forceRefresh = false,
        )
        assertEquals(24, day2.size)
        val overlap = day1.map { it.bvid }.toSet().intersect(day2.map { it.bvid }.toSet()).size
        assertTrue("Cross-day 7d anti-repeat should reduce overlap significantly (got $overlap)", overlap < 12)

        // Fallback to last valid cache when a new day fails to fetch any candidates
        val fallbackDay = engine.generateDaily24(
            redHeartTracks = hearts,
            historyTracks = emptyList(),
            officialToplist = emptyList(),
            hotZonePool = emptyList(),
            tasteDiscoveryPool = emptyList(),
            artistPool = emptyList(),
            explorePool = emptyList(),
            dayKey = "20261219",
            forceRefresh = true,
        )
        assertEquals(day2.map { it.bvid }, fallbackDay.map { it.bvid })

        // Cold start with empty Red-Heart playlist still produces 24 tracks
        val coldEngine = DailyRecommendationEngine(store = InMemoryDailyRecommendationStore())
        val coldDaily = coldEngine.generateDaily24(
            redHeartTracks = emptyList(),
            historyTracks = emptyList(),
            officialToplist = official,
            hotZonePool = official,
            tasteDiscoveryPool = tastePool,
            artistPool = emptyList(),
            explorePool = explorePool,
            dayKey = "20261217",
            forceRefresh = true,
        )
        assertEquals(24, coldDaily.size)
    }

    // 9. Behavior tracker: false-positive guards, session dedup, and time decay
    @Test
    fun behaviorTrackerIgnoresNonUserInterruptsDeduplicatesSessionAndAppliesDecay() {
        val tracker = MusicBehaviorTracker()
        val t = track("BV1B01", "晴天", "周杰伦")
        val now = 1_797_000_000_000L

        // False-positive skips MUST be ignored
        assertFalse(tracker.recordBehavior(t, MusicBehaviorType.EARLY_SKIP_UNDER_10S, SkipInterruptReason.NETWORK_ERROR, "s1", now))
        assertFalse(tracker.recordBehavior(t, MusicBehaviorType.EARLY_SKIP_UNDER_10S, SkipInterruptReason.AUTO_NEXT, "s1", now))
        assertFalse(tracker.recordBehavior(t, MusicBehaviorType.EARLY_SKIP_UNDER_10S, SkipInterruptReason.SLEEP_TIMER_END, "s1", now))
        assertFalse(tracker.recordBehavior(t, MusicBehaviorType.EARLY_SKIP_UNDER_10S, SkipInterruptReason.AUDIO_BECOMING_NOISY_OR_HEADSET, "s1", now))
        assertFalse(tracker.recordBehavior(t, MusicBehaviorType.EARLY_SKIP_UNDER_10S, SkipInterruptReason.USER_SEEK, "s1", now))
        assertTrue(tracker.buildSummary(now).trackScores.isEmpty())

        // Same-session dedup: second COMPLETE_PLAY in same session is ignored
        assertTrue(tracker.recordBehavior(t, MusicBehaviorType.COMPLETE_PLAY, SkipInterruptReason.USER_MANUAL_SKIP, "s2", now))
        assertFalse(tracker.recordBehavior(t, MusicBehaviorType.COMPLETE_PLAY, SkipInterruptReason.USER_MANUAL_SKIP, "s2", now))
        val scoreNow = tracker.buildSummary(now).trackScores.values.first()
        assertEquals(6.0, scoreNow, 0.01)

        // Time decay: 21 days later weight drops to ~half
        val scoreAfter21d = tracker.buildSummary(now + 21L * 86_400_000L).trackScores.values.first()
        assertTrue("Expected ~3.0 after 21-day half-life, got $scoreAfter21d", scoreAfter21d in 2.8..3.2)
    }

    // 10. Database version upgraded safely (v3+)
    @Test
    fun databaseVersionIsUpgradedToV3() {
        assertTrue(BiliPureDatabase.DB_VERSION >= 3)
    }

    // 11. Phase 1: Song feature vectors, cosine similarity, multi-cluster centroids & artist association
    @Test
    fun featureVectorsMultiClusterCentroidsAndArtistAssociationWorkAccurately() {
        val sim = MusicSimilarityEngine()
        val jpRock1 = cand("BV1V1", "夜に駆ける Official MV", "YOASOBI", tags = listOf("日语", "JPOP", "摇滚"))
        val jpRock2 = cand("BV1V2", "ただ君に晴れ Official MV", "ヨルシカ", tags = listOf("日语", "JPOP", "摇滚"))
        val cnBallad = cand("BV1V3", "晴天 官方MV", "周杰伦", tags = listOf("华语", "国语", "伤感"))
        val instPiano = cand("BV1V4", "Summer 钢琴独奏 纯音乐", "久石让", tags = listOf("纯音乐", "钢琴独奏", "治愈"))

        val vJp1 = sim.vectorize(jpRock1)
        val vJp2 = sim.vectorize(jpRock2)
        val vCn = sim.vectorize(cnBallad)
        val vInst = sim.vectorize(instPiano)

        val sameStyleSim = vJp1.cosineSimilarity(vJp2)
        val crossStyleSim = vJp1.cosineSimilarity(vInst)
        assertTrue("Same-style JP rock cosine similarity should be high (got $sameStyleSim)", sameStyleSim > 0.70)
        assertTrue("Cross-style JP rock vs Piano Instrumental should be low (got $crossStyleSim)", crossStyleSim < 0.30)

        // Multi-cluster test: dual-taste user who loves BOTH Japanese Rock AND Chinese Ballads
        val dualHearts = listOf(
            track("BV1D1", "夜に駆ける", "YOASOBI"),
            track("BV1D2", "群青", "YOASOBI"),
            track("BV1D3", "アイドル", "YOASOBI"),
            track("BV1D4", "Lemon", "米津玄師"),
            track("BV1D5", "晴天", "周杰伦"),
            track("BV1D6", "七里香", "周杰伦"),
            track("BV1D7", "江南", "林俊杰"),
            track("BV1D8", "十年", "陈奕迅"),
        )
        val store = InMemoryMusicTasteProfileStore()
        val manager = MusicTasteProfileManager(store = store, similarityEngine = sim)
        val snap = manager.rebuildFromRedHeartPlaylist(dualHearts, force = true)
        assertTrue("Dual-taste user should produce >= 2 distinct taste centroids (got ${snap.tasteCentroids.size})", snap.tasteCentroids.size >= 2)
        assertTrue(sim.maxSimilarityToCentroids(vJp2, snap.tasteCentroids) > 0.55)
        assertTrue(sim.maxSimilarityToCentroids(vCn, snap.tasteCentroids) > 0.55)

        // Centroids survive store round-trip persistence
        val reloadedManager = MusicTasteProfileManager(store = store, similarityEngine = sim)
        val reloaded = reloadedManager.currentSnapshot()
        assertEquals(snap.tasteCentroids.size, reloaded.tasteCentroids.size)
        assertTrue(reloaded.recentTasteVector != null)

        // Artist association neighborhood: YOASOBI fan gets associated artists (Yorushika / Ado / Eve / Aimer etc.)
        val assocScore = sim.artistAssociationScore("ヨルシカ", listOf("YOASOBI"))
        assertTrue("Associated artist should receive strong association boost (got $assocScore)", assocScore >= 0.70)
        val assocList = sim.findAssociatedArtists(listOf("YOASOBI"), limit = 3)
        assertTrue(assocList.isNotEmpty())
    }
}
