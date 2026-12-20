package com.bilipure.music.core.music

import com.bilipure.music.domain.model.Track
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/**
 * Repeatable unit & simulation tests for [MusicZonePoolManager]:
 * - 5 consecutive refreshes: measures exact new-song ratio, intra-batch duplicate rate,
 *   reservoir size, network request count, and local-pool latency (< 300ms)
 * - 5-layer deduplication (BVID, canonical song+artist, cross-uploader best version, cross-zone)
 * - Strict classification (never mixes vocal into Instrumental even when short)
 * - Persistent history & cursor survival across app restart
 * - Dynamic pagination past page 6 & network-failure honesty (never reshuffles old batch).
 */
class MusicZonePoolManagerTest {

    @Test
    fun exhaustedDeckRestartsAndTransportErrorsDoNotConsumePages() = runBlocking {
        val zone = MusicZone.INSTRUMENTAL
        val deck = DynamicZoneQueryGenerator.buildQueryDeck(zone)
        val store = InMemoryZoneHistoryStore()
        store.save(PersistedZoneState(zone.id, exhaustedQueries = deck.toSet(), pageByQuery = deck.associateWith { 9 }))
        val manager = MusicZonePoolManager(historyStore = store, fetcher = ZoneCandidateFetcher { _, _ ->
            throw java.io.IOException("offline")
        })
        val failed = manager.loadOrRefreshZone(zone, true, allowBackgroundRefill = false)
        assertTrue(failed.networkFailed)
        assertTrue(failed.networkRequestsMade > 0)
        assertTrue(store.load(zone).exhaustedQueries.isEmpty())
        assertTrue(store.load(zone).pageByQuery.isEmpty())
        val recovered = MusicZonePoolManager(historyStore = store, fetcher = ZoneCandidateFetcher { _, pg ->
            if (pg == 1) listOf(makeZoneCandidate(zone, 1)) else emptyList()
        }).loadOrRefreshZone(zone, true, allowBackgroundRefill = false)
        assertEquals(1, recovered.tracks.size)
    }

    private fun makeZoneCandidate(
        zone: MusicZone,
        idNum: Int,
        artistNum: Int = idNum % 35,
        playCount: Long = 150_000L + (idNum % 20) * 15_000L,
        titleOverride: String? = null,
        artistOverride: String? = null,
    ): MusicCandidate {
        val (title, artist, tags) = when (zone) {
            MusicZone.JAPANESE -> Triple(
                titleOverride ?: "夜空の旋律 第${idNum}番 Official MV",
                artistOverride ?: "日系歌手$artistNum",
                listOf("日语", "JPOP", "日系单曲"),
            )
            MusicZone.ENGLISH -> Triple(
                titleOverride ?: "Midnight Horizon Song $idNum Official Music Video",
                artistOverride ?: "IndieBand$artistNum",
                listOf("英文", "欧美流行", "English Pop"),
            )
            MusicZone.INSTRUMENTAL -> Triple(
                titleOverride ?: "月光森林 钢琴独奏 纯音乐 无人声 $idNum",
                artistOverride ?: "器乐演奏家$artistNum",
                listOf("纯音乐", "无人声", "钢琴独奏", "Instrumental"),
            )
            MusicZone.CHINESE -> Triple(
                titleOverride ?: "山海旧梦 序章A${idNum} 官方MV",
                artistOverride ?: "华语歌手$artistNum",
                listOf("华语", "国语", "华语流行"),
            )
        }
        val bvid = "BV1${zone.id.uppercase()}${idNum.toString().padStart(5, '0')}"
        return MusicCandidate(
            track = Track(
                bvid = bvid,
                cid = 10_000L + idNum,
                title = title,
                artist = artist,
                durationSec = 225,
                coverUrl = "https://i0.hdslb.com/$bvid.jpg",
            ),
            playCount = playCount,
            likeCount = (playCount * 0.08).toLong(),
            favoriteCount = (playCount * 0.06).toLong(),
            coinCount = (playCount * 0.03).toLong(),
            tags = tags,
        )
    }

    // 1. 5 consecutive refreshes: 0% intra-batch dup, >=90% adjacent new-song ratio, 40 tracks/batch, local-pool speed
    @Test
    fun fiveConsecutiveRefreshesDeliverHighNoveltyZeroIntraDupAndFastLocalServe() = runBlocking {
        val reqCounter = AtomicInteger(0)
        val seqId = AtomicInteger(1)
        val visitedPairs = java.util.concurrent.ConcurrentHashMap.newKeySet<Pair<String, Int>>()

        val manager = MusicZonePoolManager(
            historyStore = InMemoryZoneHistoryStore(),
            fetcher = ZoneCandidateFetcher { query, page ->
                reqCounter.incrementAndGet()
                visitedPairs += query to page
                // Each search page returns 20 unique qualified Japanese singles
                List(20) {
                    val n = seqId.getAndIncrement()
                    makeZoneCandidate(MusicZone.JAPANESE, idNum = n, artistNum = n % 50)
                }
            },
        )

        val batches = mutableListOf<List<Track>>()
        var now = 1_797_000_000_000L
        repeat(5) { step ->
            val res = manager.loadOrRefreshZone(
                zone = MusicZone.JAPANESE,
                isRefresh = step > 0,
                nowMs = now,
                allowBackgroundRefill = false,
            )
            assertEquals("Batch ${step + 1} should contain 40 tracks", 40, res.tracks.size)
            assertEquals("Batch ${step + 1} should have 4 groups", 4, res.groups.size)
            assertEquals("Batch ${step + 1} intra-batch duplicates must be 0", 40, res.tracks.map { it.bvid }.toSet().size)
            // Verify artist caps: <= 2 per 10-track group, <= 4 per 40-track zone
            res.groups.forEach { g ->
                assertTrue(g.groupingBy { it.artist }.eachCount().values.all { it <= 2 })
            }
            assertTrue(res.tracks.groupingBy { it.artist }.eachCount().values.all { it <= 4 })

            batches += res.tracks
            now += 60_000L
        }

        // Measure adjacent batch new-song ratio across all 4 refresh transitions
        for (i in 1 until batches.size) {
            val prevBvids = batches[i - 1].map { it.bvid }.toSet()
            val curBvids = batches[i].map { it.bvid }.toSet()
            val newRatio = curBvids.count { it !in prevBvids }.toDouble() / curBvids.size.toDouble()
            assertTrue("Refresh #$i adjacent new-song ratio must be >= 90% (got ${newRatio * 100}%)", newRatio >= 0.90)
        }

        val allUnique = batches.flatten().map { it.bvid }.toSet().size
        assertTrue("5 refreshes (200 slots) should discover >= 180 distinct songs (got $allUnique)", allUnique >= 180)
        assertTrue("No duplicate (query, page) calls should occur", visitedPairs.size == reqCounter.get())

        // Pre-seed reservoir with 120 fresh tracks -> next refresh serves locally with 0 network requests & < 300ms
        val seeded = List(120) {
            val n = seqId.getAndIncrement()
            makeZoneCandidate(MusicZone.JAPANESE, idNum = n, artistNum = n % 50)
        }
        manager.ingestSharedCandidates(seeded, nowMs = now)
        val beforeReqs = reqCounter.get()
        val t0 = System.currentTimeMillis()
        val localRes = manager.loadOrRefreshZone(
            zone = MusicZone.JAPANESE,
            isRefresh = true,
            nowMs = now + 60_000L,
            allowBackgroundRefill = false,
        )
        val elapsedMs = System.currentTimeMillis() - t0
        assertTrue("Should serve directly from local reservoir", localRes.servedFromLocalPool)
        assertEquals("Local-pool refresh should make 0 network requests", 0, reqCounter.get() - beforeReqs)
        assertEquals(40, localRes.tracks.size)
        assertTrue("Local-pool refresh must finish well under 300ms (got ${elapsedMs}ms)", elapsedMs < 300L)
    }

    // 2. Multi-layer dedup (cross-uploader + cross-zone) & strict Instrumental classification
    @Test
    fun multiLayerDedupAndStrictInstrumentalFilterHoldUnderPressure() = runBlocking {
        val manager = MusicZonePoolManager(
            historyStore = InMemoryZoneHistoryStore(),
            fetcher = ZoneCandidateFetcher { _, _ -> emptyList() },
        )

        // Two uploaders posting the same Chinese song + a vocal song disguised as Instrumental
        val repost = makeZoneCandidate(
            zone = MusicZone.CHINESE,
            idNum = 1,
            titleOverride = "【搬运】周杰伦 - 晴天",
            artistOverride = "搬运UP主",
            playCount = 10_000L,
        )
        val official = makeZoneCandidate(
            zone = MusicZone.CHINESE,
            idNum = 2,
            titleOverride = "周杰伦 - 晴天 官方MV 完整版",
            artistOverride = "杰威尔音乐官方",
            playCount = 2_000_000L,
        ).copy(isOfficialToplist = true)

        val vocalDisguised = MusicCandidate(
            track = Track(
                bvid = "BV1VOCAL999",
                cid = 999L,
                title = "钢琴弹唱 晴天 女声演唱版",
                artist = "翻唱歌手",
                durationSec = 230,
            ),
            tags = listOf("钢琴", "翻唱", "人声"),
        )
        val trueInst = makeZoneCandidate(MusicZone.INSTRUMENTAL, idNum = 10)

        manager.ingestSharedCandidates(listOf(repost, official, vocalDisguised, trueInst))

        // Chinese reservoir deduplicated repost vs official keeping the official version!
        val cnRes = manager.loadOrRefreshZone(MusicZone.CHINESE, isRefresh = false, targetCount = 10, allowBackgroundRefill = false)
        assertEquals(1, cnRes.tracks.size)
        assertEquals(official.track.bvid, cnRes.tracks.first().bvid)

        // Instrumental reservoir MUST reject vocalDisguised and ONLY keep trueInst!
        val instRes = manager.loadOrRefreshZone(MusicZone.INSTRUMENTAL, isRefresh = false, targetCount = 10, allowBackgroundRefill = false)
        assertEquals(1, instRes.tracks.size)
        assertEquals(trueInst.track.bvid, instRes.tracks.first().bvid)
        assertFalse(instRes.tracks.any { it.bvid == "BV1VOCAL999" })
    }

    // 3. Persistence across restart + network failure never fakes a refresh
    @Test
    fun historySurvivesRestartAndNetworkFailureNeverReshufflesOldBatch() = runBlocking {
        val sharedStore = InMemoryZoneHistoryStore()
        val seqId = AtomicInteger(1)

        // Session 1: fetch 40 Chinese tracks
        val session1 = MusicZonePoolManager(
            historyStore = sharedStore,
            fetcher = ZoneCandidateFetcher { _, _ ->
                List(20) {
                    val n = seqId.getAndIncrement()
                    makeZoneCandidate(MusicZone.CHINESE, idNum = n, artistNum = n % 40)
                }
            },
        )
        val batch1 = session1.loadOrRefreshZone(MusicZone.CHINESE, isRefresh = false, allowBackgroundRefill = false)
        assertEquals(40, batch1.tracks.size)
        val batch1Bvids = batch1.tracks.map { it.bvid }.toSet()

        // Session 2 (simulated app restart using same persisted store): next batch avoids Session 1's tracks!
        val session2 = MusicZonePoolManager(
            historyStore = sharedStore,
            fetcher = ZoneCandidateFetcher { _, _ ->
                List(20) {
                    val n = seqId.getAndIncrement()
                    makeZoneCandidate(MusicZone.CHINESE, idNum = n, artistNum = n % 40)
                }
            },
        )
        val batch2 = session2.loadOrRefreshZone(MusicZone.CHINESE, isRefresh = true, allowBackgroundRefill = false)
        assertEquals(40, batch2.tracks.size)
        val overlapAfterRestart = batch2.tracks.count { it.bvid in batch1Bvids }
        assertEquals("Restarted app must remember previous batch and avoid repeating it", 0, overlapAfterRestart)

        // Session 3: total network failure on empty reservoir -> returns networkFailed=true & empty tracks (never fake shuffle!)
        val offlineSession = MusicZonePoolManager(
            historyStore = sharedStore,
            fetcher = ZoneCandidateFetcher { _, _ -> throw RuntimeException("Simulated network error") },
        )
        val failRes = offlineSession.loadOrRefreshZone(MusicZone.CHINESE, isRefresh = true, allowBackgroundRefill = false)
        assertTrue(failRes.networkFailed)
        assertTrue(failRes.tracks.isEmpty())
    }
}
