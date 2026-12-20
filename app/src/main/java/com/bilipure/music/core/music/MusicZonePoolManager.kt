package com.bilipure.music.core.music

import android.content.Context
import com.bilipure.music.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.ln
import kotlin.random.Random

/**
 * Abstraction for fetching zone candidates so production calls [BiliApiService]
 * while unit/simulation tests can plug in deterministic fake providers and count network requests.
 */
fun interface ZoneCandidateFetcher {
    suspend fun search(query: String, page: Int): List<MusicCandidate>
}

@Serializable
data class ZoneHistoryRecord(
    val bvid: String,
    val canonicalKey: String,
    val shownAtMs: Long,
    val batchSeq: Long,
)

@Serializable
data class PersistedZoneState(
    val zoneId: String,
    val deckVersion: Int = CURRENT_DECK_VERSION,
    val batchSeq: Long = 0L,
    val queryCursor: Int = 0,
    val pageByQuery: Map<String, Int> = emptyMap(),
    val exhaustedQueries: Set<String> = emptySet(),
    val history: List<ZoneHistoryRecord> = emptyList(),
    val dislikedCanonicals: Set<String> = emptySet(),
    val lastDisplayedTracks: List<Track> = emptyList(),
) {
    companion object {
        const val CURRENT_DECK_VERSION = 4
    }
}

interface ZoneHistoryStore {
    fun load(zone: MusicZone): PersistedZoneState
    fun save(state: PersistedZoneState)
}

class InMemoryZoneHistoryStore : ZoneHistoryStore {
    private val map = ConcurrentHashMap<MusicZone, PersistedZoneState>()
    override fun load(zone: MusicZone): PersistedZoneState =
        map[zone] ?: PersistedZoneState(zoneId = zone.id)

    override fun save(state: PersistedZoneState) {
        val zone = MusicZone.entries.firstOrNull { it.id == state.zoneId } ?: return
        map[zone] = state
    }
}

class FileZoneHistoryStore(context: Context) : ZoneHistoryStore {
    private val dir = File(context.filesDir, "music_zone_history").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val lock = Any()

    private fun fileFor(zoneId: String): File = File(dir, "zone_$zoneId.json")

    override fun load(zone: MusicZone): PersistedZoneState = synchronized(lock) {
        val f = fileFor(zone.id)
        if (!f.exists()) return PersistedZoneState(zoneId = zone.id)
        val loaded = runCatching { json.decodeFromString<PersistedZoneState>(f.readText()) }
            .getOrElse { PersistedZoneState(zoneId = zone.id) }
        // Reset stale query cursors & exhausted sets when query deck upgrades, while preserving recommendation history!
        if (loaded.deckVersion < PersistedZoneState.CURRENT_DECK_VERSION) {
            loaded.copy(
                deckVersion = PersistedZoneState.CURRENT_DECK_VERSION,
                queryCursor = 0,
                pageByQuery = emptyMap(),
                exhaustedQueries = emptySet(),
            )
        } else {
            loaded
        }
    }

    override fun save(state: PersistedZoneState) = synchronized(lock) {
        runCatching { fileFor(state.zoneId).writeText(json.encodeToString(state)) }
        Unit
    }
}

data class ZoneRefreshResult(
    val zone: MusicZone,
    val tracks: List<Track>,
    val groups: List<List<Track>>,
    val servedFromLocalPool: Boolean,
    val networkRequestsMade: Int,
    val remainingPoolSize: Int,
    val totalPoolSize: Int,
    val networkFailed: Boolean = false,
    val rawFetchedCandidates: List<MusicCandidate> = emptyList(),
)

/**
 * Dynamic search query generator for the 4 Home music zones (Japanese / English / Instrumental / Chinese).
 * Combines language, genre, era, mainstream artists, niche/indie artists, new releases, classics,
 * user's Red-Heart taste artists, and associated neighbor artists so queries never loop over 6 static terms.
 */
object DynamicZoneQueryGenerator {

    fun buildQueryDeck(
        zone: MusicZone,
        tasteSnapshot: MusicTasteSnapshot = MusicTasteSnapshot(),
        similarityEngine: MusicSimilarityEngine = MusicSimilarityEngine(),
    ): List<String> {
        val base = when (zone) {
            MusicZone.JAPANESE -> JP_QUERIES
            MusicZone.ENGLISH -> EN_QUERIES
            MusicZone.INSTRUMENTAL -> INST_QUERIES
            MusicZone.CHINESE -> CN_QUERIES
        }
        val personal = buildList {
            // Add user's Red-Heart artists belonging to this zone (clean single-artist query for Bilibili AND search!)
            tasteSnapshot.topArtists(8).forEach { artist ->
                if (MusicClassificationEngine.detectKnownArtistZone(artist) == zone) {
                    add(artist)
                }
            }
            // Add associated neighbor artists belonging to this zone
            similarityEngine.findAssociatedArtists(tasteSnapshot.topArtists(5), limit = 5).forEach { assoc ->
                if (MusicClassificationEngine.detectKnownArtistZone(assoc) == zone) {
                    add(assoc)
                }
            }
        }
        return (personal + base).distinct()
    }

    // Crisp 1-2 term Bilibili-friendly queries (Bilibili search is AND-based: never put 2 artists in one query!)
    private val JP_QUERIES = listOf(
        "日语歌曲",
        "JPOP",
        "日语MV",
        "日本动漫歌曲",
        "日系摇滚",
        "City Pop 日语",
        "日语抒情",
        "日语经典老歌",
        "日剧主题曲",
        "日语新歌",
        "YOASOBI",
        "ヨルシカ",
        "米津玄師",
        "Aimer",
        "LiSA",
        "Vaundy",
        "Ado",
        "RADWIMPS",
        "King Gnu",
        "Official髭男dism",
        "Mrs. GREEN APPLE",
        "ずっと真夜中でいいのに",
        "宇多田光",
        "藤井风",
        "back number",
        "milet",
        "星野源",
        "中岛美嘉",
        "初音未来 原创",
        "Vocaloid",
    )

    private val EN_QUERIES = listOf(
        "英文歌曲",
        "欧美流行",
        "English Pop",
        "欧美摇滚",
        "欧美R&B",
        "欧美抒情",
        "欧美经典老歌",
        "欧美独立音乐",
        "欧美新歌",
        "Taylor Swift",
        "Billie Eilish",
        "The Weeknd",
        "Bruno Mars",
        "Coldplay",
        "Lana Del Rey",
        "Ed Sheeran",
        "Adele",
        "Imagine Dragons",
        "Charlie Puth",
        "Dua Lipa",
        "Linkin Park",
        "Maroon 5",
        "Cigarettes After Sex",
        "Frank Ocean",
        "SZA",
        "Olivia Rodrigo",
        "keshi",
        "Lauv",
    )

    // Single-term Bilibili-friendly instrumental queries (Bilibili search treats spaces as strict AND!)
    private val INST_QUERIES = listOf(
        "纯音乐",
        "钢琴纯音乐",
        "钢琴独奏",
        "指弹吉他",
        "轻音乐",
        "交响乐",
        "纯音",
        "治愈纯音乐",
        "动漫纯音乐",
        "游戏纯音乐",
        "小提琴独奏",
        "大提琴独奏",
        "古筝纯音乐",
        "笛子纯音乐",
        "久石让",
        "坂本龙一",
        "泽野弘之",
        "班得瑞",
        "神秘园",
        "Ludovico Einaudi",
        "Yiruma",
        "押尾光太郎",
        "岸部真明",
        "Hans Zimmer",
        "后摇",
        "爵士钢琴",
    )

    private val CN_QUERIES = listOf(
        "华语流行",
        "国语单曲",
        "粤语经典",
        "华语R&B",
        "华语民谣",
        "华语摇滚",
        "国风单曲",
        "华语情歌",
        "周杰伦",
        "林俊杰",
        "陈奕迅",
        "王菲",
        "陶喆",
        "方大同",
        "孙燕姿",
        "蔡健雅",
        "邓紫棋",
        "周深",
        "单依纯",
        "毛不易",
        "郭顶",
        "告五人",
        "草东没有派对",
        "落日飞车",
        "薛之谦",
        "李荣浩",
        "许嵩",
        "陈粒",
        "房东的猫",
        "五月天",
        "张学友",
        "张国荣",
    )
}

/**
 * Dedicated Home 4-Zone Music Pool & Refresh Engine (Japanese / English / Instrumental / Chinese):
 * - Independent local candidate reservoir per zone (150–300 strictly classified songs)
 * - Fast local-first 40-track (4x10) batch refresh (< 300ms when pool >= 40) + async incremental refill when < 80
 * - Unified cursor advancement for BOTH Pull-to-Refresh and Zone「换一批」(guest & logged-in alike)
 * - 5-layer deduplication (BVID/CID, canonical song+artist, cross-uploader best version, variant dedup, cross-zone dedup)
 * - Persistent cooldown history (strictly excludes current batch & last 3 batches; strong 24h penalty; moderate 7d penalty)
 * - 40% taste / 25% hot / 20% similar discovery / 15% niche quality composition with artist cap <=2/group & <=4/zone.
 */
class MusicZonePoolManager(
    private val classifier: MusicClassificationEngine = MusicClassificationEngine(),
    private val qualityFilter: MusicQualityFilter = MusicQualityFilter(classifier),
    private val similarityEngine: MusicSimilarityEngine = MusicSimilarityEngine(classifier, qualityFilter),
    private val historyStore: ZoneHistoryStore = InMemoryZoneHistoryStore(),
    private val fetcher: ZoneCandidateFetcher,
    private val backgroundScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private data class PoolEntry(
        val candidate: MusicCandidate,
        val classification: MusicClassificationResult,
        val identity: NormalizedMusicIdentity,
        val addedAtMs: Long,
    )

    private val zoneMutexes = MusicZone.entries.associateWith { Mutex() }
    private val requestSeqs = MusicZone.entries.associateWith { AtomicLong(0L) }
    private val reservoirs = MusicZone.entries.associateWith { LinkedHashMap<String, PoolEntry>() } // canonicalKey -> entry
    private val activeDisplayedBvids = MusicZone.entries.associateWith { ConcurrentHashMap.newKeySet<String>() }
    private val activeDisplayedCanonicals = MusicZone.entries.associateWith { ConcurrentHashMap.newKeySet<String>() }
    private val persistedStates = ConcurrentHashMap<MusicZone, PersistedZoneState>()
    private val backgroundRefilling = MusicZone.entries.associateWith { AtomicInteger(0) }

    // Failure backoff per zone + global search concurrency gate to prevent Bilibili -412 bursts
    private val consecutiveFailures = MusicZone.entries.associateWith { AtomicInteger(0) }
    private val globalSearchSemaphore = Semaphore(2)

    fun getReservoirSize(zone: MusicZone): Int = reservoirs.getValue(zone).size

    fun clearInMemoryReservoirs() {
        for (zone in MusicZone.entries) {
            reservoirs.getValue(zone).clear()
        }
    }

    /**
     * Returns all currently qualified in-memory reservoir tracks for persistence into SQLite reserve.
     */
    fun snapshotQualifiedTracks(zone: MusicZone, limit: Int = 120): List<Track> {
        return reservoirs.getValue(zone).values
            .sortedByDescending { it.addedAtMs }
            .take(limit)
            .map { it.candidate.track }
    }

    fun getPersistedState(zone: MusicZone): PersistedZoneState =
        persistedStates.getOrPut(zone) { historyStore.load(zone) }

    /**
     * Instantly returns the last valid displayed tracks persisted on disk so Home screen
     * never renders a blank void on cold start or transient network hiccups.
     */
    fun loadCachedDisplayTracks(zone: MusicZone): List<Track> {
        val cached = getPersistedState(zone)
        val tracks = cached.lastDisplayedTracks.filterNot {
            cached.dislikedCanonicals.isNotEmpty() && qualityFilter.canonicalKeyForTrack(it) in cached.dislikedCanonicals
        }
        if (tracks.isNotEmpty() && activeDisplayedBvids.getValue(zone).isEmpty()) {
            activeDisplayedBvids.getValue(zone).addAll(tracks.map { it.bvid })
            activeDisplayedCanonicals.getValue(zone).addAll(tracks.map(qualityFilter::canonicalKeyForTrack))
        }
        return tracks
    }

    fun markDisliked(zone: MusicZone, track: Track) {
        val state = getPersistedState(zone)
        val canon = qualityFilter.canonicalKeyForTrack(track)
        val updated = state.copy(dislikedCanonicals = state.dislikedCanonicals + canon)
        persistedStates[zone] = updated
        historyStore.save(updated)
    }

    /**
     * Seeds qualified candidates from external shared pools (e.g. official music toplist / zone ranking)
     * into each matching zone's local reservoir without extra network requests!
     */
    suspend fun ingestSharedCandidates(candidates: List<MusicCandidate>, nowMs: Long = System.currentTimeMillis()) {
        if (candidates.isEmpty()) return
        for (zone in MusicZone.entries) {
            zoneMutexes.getValue(zone).withLock {
                ingestLocked(zone, candidates, nowMs)
            }
        }
    }

    /**
     * Unified entry point for BOTH initial load, pull-to-refresh, and zone「换一批」.
     * - Advances query/page cursor on every refresh (both logged-in and guest!)
     * - Serves instantly from local reservoir when >= 40 unseen qualified tracks exist
     * - Triggers bounded background incremental refill when remaining unseen < 80
     * - Never fakes a refresh by merely reshuffling the previous batch!
     */
    suspend fun loadOrRefreshZone(
        zone: MusicZone,
        isRefresh: Boolean,
        tasteSnapshot: MusicTasteSnapshot = MusicTasteSnapshot(),
        behaviorSummary: BehaviorFeedbackSummary = BehaviorFeedbackSummary(),
        targetCount: Int = TARGET_DISPLAY_COUNT,
        nowMs: Long = System.currentTimeMillis(),
        allowBackgroundRefill: Boolean = true,
    ): ZoneRefreshResult = withContext(Dispatchers.IO) {
        val seq = requestSeqs.getValue(zone).incrementAndGet()
        val mutex = zoneMutexes.getValue(zone)

        mutex.withLock {
            val state = getPersistedState(zone)
            val reservoir = reservoirs.getValue(zone)
            val crossZoneBvids = collectOtherZonesDisplayedBvids(zone)
            val crossZoneCanonicals = collectOtherZonesDisplayedCanonicals(zone)

            var networkRequests = 0
            var networkFailed = false
            val newlyFetchedRaw = mutableListOf<MusicCandidate>()

            // Count how many strictly fresh (not in current batch, not in last 3 batches, not in other zones) songs we already have locally
            val initialFreshCount = countFreshAvailableLocked(
                zone = zone,
                state = state,
                crossZoneBvids = crossZoneBvids,
                crossZoneCanonicals = crossZoneCanonicals,
                nowMs = nowMs,
            )

            val servedLocally = initialFreshCount >= targetCount

            if (!servedLocally) {
                // Need bounded incremental fetch until we have >= targetCount fresh songs or hit request budget
                val queryDeck = DynamicZoneQueryGenerator.buildQueryDeck(zone, tasteSnapshot, similarityEngine)
                var curState = state
                var round = 0
                while (round < MAX_FETCH_ROUNDS_PER_REFRESH) {
                    if (seq != requestSeqs.getValue(zone).get()) break // Newer refresh superseded us!
                    val freshNow = countFreshAvailableLocked(zone, curState, crossZoneBvids, crossZoneCanonicals, nowMs)
                    if (freshNow >= targetCount) break

                    // Old exhausted flags can outlive a personalized deck change or a failed refill.
                    if (queryDeck.all { it in curState.exhaustedQueries }) {
                        curState = curState.copy(pageByQuery = emptyMap(), exhaustedQueries = emptySet())
                    }
                    val batchCalls = pickNextQueryPagePairs(curState, queryDeck, count = CONCURRENT_QUERIES_PER_ROUND)
                    if (batchCalls.isEmpty()) break

                    // Mild backoff if previous calls failed
                    val failCount = consecutiveFailures.getValue(zone).get()
                    if (failCount > 0) {
                        delay((failCount * 250L).coerceAtMost(1_000L))
                    }

                    val fetchedPairs = coroutineScope {
                        batchCalls.map { (q, pg) ->
                            async {
                                globalSearchSemaphore.withPermit {
                                    val res = withTimeoutOrNull(FETCH_TIMEOUT_MS) {
                                        runCatching { fetcher.search(q, pg) }.getOrNull()
                                    }
                                    Triple(q, pg, res)
                                }
                            }
                        }.awaitAll()
                    }

                    networkRequests += fetchedPairs.size
                    var roundSuccessAny = false
                    var roundGotItems = 0
                    val updatedPages = curState.pageByQuery.toMutableMap()
                    val updatedExhausted = curState.exhaustedQueries.toMutableSet()

                    for ((q, pg, list) in fetchedPairs) {
                        if (list != null) {
                            roundSuccessAny = true
                            if (list.isEmpty()) {
                                // Only mark exhausted after page >= 2 (page 1 empty on Bilibili is often transient rate-limiting!)
                                if (pg >= 2) updatedExhausted += q
                            } else {
                                updatedPages[q] = pg + 1
                                roundGotItems += list.size
                                newlyFetchedRaw += list
                                ingestLocked(zone, list, nowMs)
                            }
                        }
                    }

                    // Advance query cursor even if some queries returned empty so we never get stuck
                    val nextCursor = (curState.queryCursor + batchCalls.size) % queryDeck.size.coerceAtLeast(1)
                    // If every query in the deck is exhausted, cycle pages back to 1 cleanly
                    val resetAllExhausted = queryDeck.all { it in updatedExhausted }
                    curState = curState.copy(
                        queryCursor = nextCursor,
                        pageByQuery = if (resetAllExhausted) emptyMap() else updatedPages,
                        exhaustedQueries = if (resetAllExhausted) emptySet() else updatedExhausted,
                    )
                    persistedStates[zone] = curState

                    if (!roundSuccessAny) {
                        consecutiveFailures.getValue(zone).incrementAndGet()
                        networkFailed = true
                        break
                    } else {
                        consecutiveFailures.getValue(zone).set(0)
                    }
                    if (roundGotItems == 0 && resetAllExhausted) break
                    if (roundGotItems > 0 && countFreshAvailableLocked(zone, curState, crossZoneBvids, crossZoneCanonicals, nowMs) >= targetCount) break
                    round++
                }
                historyStore.save(curState)
            }

            // If superseded by a newer refresh call, return empty without mutating history
            if (seq != requestSeqs.getValue(zone).get()) {
                return@withLock ZoneRefreshResult(
                    zone = zone,
                    tracks = emptyList(),
                    groups = emptyList(),
                    servedFromLocalPool = servedLocally,
                    networkRequestsMade = networkRequests,
                    remainingPoolSize = reservoir.size,
                    totalPoolSize = reservoir.size,
                    networkFailed = false,
                )
            }

            val latestState = getPersistedState(zone)
            val selection = selectFortyTracksLocked(
                zone = zone,
                state = latestState,
                isRefresh = isRefresh,
                tasteSnapshot = tasteSnapshot,
                behaviorSummary = behaviorSummary,
                crossZoneBvids = crossZoneBvids,
                crossZoneCanonicals = crossZoneCanonicals,
                targetCount = targetCount,
                nowMs = nowMs,
            )

            // Never simulate refresh by returning the exact same batch on network failure!
            if (selection.tracks.isEmpty()) {
                return@withLock ZoneRefreshResult(
                    zone = zone,
                    tracks = emptyList(),
                    groups = emptyList(),
                    servedFromLocalPool = servedLocally,
                    networkRequestsMade = networkRequests,
                    remainingPoolSize = countFreshAvailableLocked(zone, latestState, crossZoneBvids, crossZoneCanonicals, nowMs),
                    totalPoolSize = reservoir.size,
                    networkFailed = networkFailed || reservoir.isEmpty(),
                    rawFetchedCandidates = newlyFetchedRaw,
                )
            }

            // Record ONLY the actually displayed tracks into history & active display sets
            val nextBatchSeq = latestState.batchSeq + 1L
            val newHistoryRows = selection.entries.map { entry ->
                ZoneHistoryRecord(
                    bvid = entry.candidate.track.bvid,
                    canonicalKey = entry.identity.canonicalSongKey,
                    shownAtMs = nowMs,
                    batchSeq = nextBatchSeq,
                )
            }
            val cutoff7d = nowMs - SEVEN_DAYS_MS
            val mergedHistory = (newHistoryRows + latestState.history)
                .filter { it.shownAtMs >= cutoff7d || it.batchSeq >= nextBatchSeq - 3L }
                .take(MAX_HISTORY_RECORDS)

            val savedState = latestState.copy(
                batchSeq = nextBatchSeq,
                history = mergedHistory,
                lastDisplayedTracks = selection.tracks,
            )
            persistedStates[zone] = savedState
            historyStore.save(savedState)

            // Update active displayed sets for Layer 5 cross-zone deduplication
            activeDisplayedBvids.getValue(zone).apply {
                clear()
                addAll(selection.tracks.map { it.bvid })
            }
            activeDisplayedCanonicals.getValue(zone).apply {
                clear()
                addAll(selection.entries.map { it.identity.canonicalSongKey })
            }

            val remainingUnshown = countFreshAvailableLocked(zone, savedState, crossZoneBvids, crossZoneCanonicals, nowMs)
            if (allowBackgroundRefill && !networkFailed && remainingUnshown < REFILL_TRIGGER_THRESHOLD && reservoir.size < MAX_RESERVOIR_PER_ZONE) {
                scheduleBackgroundRefill(zone, tasteSnapshot, nowMs)
            }

            ZoneRefreshResult(
                zone = zone,
                tracks = selection.tracks,
                groups = selection.groups,
                servedFromLocalPool = servedLocally,
                networkRequestsMade = networkRequests,
                remainingPoolSize = remainingUnshown,
                totalPoolSize = reservoir.size,
                networkFailed = false,
                rawFetchedCandidates = newlyFetchedRaw,
            )
        }
    }

    private fun scheduleBackgroundRefill(
        zone: MusicZone,
        tasteSnapshot: MusicTasteSnapshot,
        nowMs: Long,
    ) {
        if (!backgroundRefilling.getValue(zone).compareAndSet(0, 1)) return
        backgroundScope.launch {
            try {
                delay(4_000L) // Give the other foreground charts time to load first.
                val mutex = zoneMutexes.getValue(zone)
                mutex.withLock {
                    val reservoir = reservoirs.getValue(zone)
                    if (reservoir.size >= TARGET_RESERVOIR_PER_ZONE) return@withLock
                    val state = getPersistedState(zone)
                    val queryDeck = DynamicZoneQueryGenerator.buildQueryDeck(zone, tasteSnapshot, similarityEngine)
                    val batchCalls = pickNextQueryPagePairs(state, queryDeck, count = 2)
                    if (batchCalls.isEmpty()) return@withLock

                    val fetched = coroutineScope {
                        batchCalls.map { (q, pg) ->
                            async {
                                globalSearchSemaphore.withPermit {
                                    val res = withTimeoutOrNull(FETCH_TIMEOUT_MS) {
                                        runCatching { fetcher.search(q, pg) }.getOrNull()
                                    }
                                    Triple(q, pg, res)
                                }
                            }
                        }.awaitAll()
                    }
                    val updatedPages = state.pageByQuery.toMutableMap()
                    val updatedExhausted = state.exhaustedQueries.toMutableSet()
                    for ((q, pg, list) in fetched) {
                        if (list != null) {
                            if (list.isEmpty()) {
                                if (pg >= 2) updatedExhausted += q
                            } else {
                                updatedPages[q] = pg + 1
                                ingestLocked(zone, list, nowMs)
                            }
                        }
                    }
                    val nextCursor = (state.queryCursor + batchCalls.size) % queryDeck.size.coerceAtLeast(1)
                    val updated = state.copy(
                        queryCursor = nextCursor,
                        pageByQuery = updatedPages,
                        exhaustedQueries = updatedExhausted,
                    )
                    persistedStates[zone] = updated
                    historyStore.save(updated)
                }
            } catch (_: CancellationException) {
                // normal shutdown
            } catch (_: Throwable) {
                // background refill is best-effort
            } finally {
                backgroundRefilling.getValue(zone).set(0)
            }
        }
    }

    private fun pickNextQueryPagePairs(
        state: PersistedZoneState,
        queryDeck: List<String>,
        count: Int,
    ): List<Pair<String, Int>> {
        if (queryDeck.isEmpty()) return emptyList()
        val pairs = mutableListOf<Pair<String, Int>>()
        var checked = 0
        var idx = state.queryCursor.mod(queryDeck.size)
        while (pairs.size < count && checked < queryDeck.size) {
            val q = queryDeck[idx]
            if (q !in state.exhaustedQueries) {
                val nextPage = (state.pageByQuery[q] ?: 1).coerceAtLeast(1)
                pairs += q to nextPage
            }
            idx = (idx + 1) % queryDeck.size
            checked++
        }
        return pairs
    }

    /**
     * Strictly classifies candidates for [zone] and deduplicates across Layers 1–4
     * (BVID/CID, canonical title+artist, cross-uploader best version, variant dedup).
     */
    private fun ingestLocked(
        zone: MusicZone,
        candidates: List<MusicCandidate>,
        nowMs: Long,
    ) {
        val reservoir = reservoirs.getValue(zone)
        val byBvid = HashSet<String>(reservoir.size + candidates.size)
        reservoir.values.forEach { byBvid += it.candidate.track.bvid }

        for (c in candidates) {
            if (c.track.bvid.isBlank()) continue
            val eval = classifier.evaluateForZone(c, zone)
            if (eval.qualityRejected || !eval.passedThreshold) continue

            val id = qualityFilter.identify(c)
            val existing = reservoir[id.canonicalSongKey]
            if (existing == null) {
                if (c.track.bvid in byBvid) continue
                byBvid += c.track.bvid
                reservoir[id.canonicalSongKey] = PoolEntry(c, eval, id, nowMs)
            } else {
                // Layer 3 & 4: same song from another uploader/variant -> keep higher quality/official version
                val newQ = qualityFilter.computeQualityAndVersionScore(c)
                val oldQ = qualityFilter.computeQualityAndVersionScore(existing.candidate)
                if (newQ > oldQ + 0.03) {
                    reservoir[id.canonicalSongKey] = PoolEntry(c, eval, id, nowMs)
                }
            }
        }

        // Trim oldest entries if reservoir exceeds MAX_RESERVOIR_PER_ZONE (300)
        while (reservoir.size > MAX_RESERVOIR_PER_ZONE) {
            val oldestKey = reservoir.keys.firstOrNull() ?: break
            reservoir.remove(oldestKey)
        }
    }

    private fun countFreshAvailableLocked(
        zone: MusicZone,
        state: PersistedZoneState,
        crossZoneBvids: Set<String>,
        crossZoneCanonicals: Set<String>,
        nowMs: Long,
    ): Int {
        val recent3CutoffSeq = (state.batchSeq - 2L).coerceAtLeast(1L)
        val cutoff24h = nowMs - ONE_DAY_MS
        val recentBvids = state.history
            .filter { it.batchSeq >= recent3CutoffSeq || it.shownAtMs >= cutoff24h }
            .map { it.bvid }
            .toSet()
        val recentCanon = state.history
            .filter { it.batchSeq >= recent3CutoffSeq || it.shownAtMs >= cutoff24h }
            .map { it.canonicalKey }
            .toSet()
        val curBvids = activeDisplayedBvids.getValue(zone)
        val curCanon = activeDisplayedCanonicals.getValue(zone)

        return reservoirs.getValue(zone).values.count { entry ->
            val bvid = entry.candidate.track.bvid
            val canon = entry.identity.canonicalSongKey
            canon !in state.dislikedCanonicals &&
                bvid !in curBvids && canon !in curCanon &&
                bvid !in recentBvids && canon !in recentCanon &&
                bvid !in crossZoneBvids && canon !in crossZoneCanonicals
        }
    }

    private data class SelectionBundle(
        val tracks: List<Track>,
        val groups: List<List<Track>>,
        val entries: List<PoolEntry>,
    )

    /**
     * Selects 40 tracks (4 groups x 10) following the 40% taste / 25% hot / 20% similar discovery / 15% niche
     * proportions, enforcing cooldown tiers, gradual oldest-first relaxation if short,
     * artist diversity (<=2/group, <=4/zone), and zero intra-batch or cross-zone duplicates.
     */
    private fun selectFortyTracksLocked(
        zone: MusicZone,
        state: PersistedZoneState,
        isRefresh: Boolean,
        tasteSnapshot: MusicTasteSnapshot,
        behaviorSummary: BehaviorFeedbackSummary,
        crossZoneBvids: Set<String>,
        crossZoneCanonicals: Set<String>,
        targetCount: Int,
        nowMs: Long,
    ): SelectionBundle {
        val reservoir = reservoirs.getValue(zone).values.toList()
        if (reservoir.isEmpty()) return SelectionBundle(emptyList(), emptyList(), emptyList())

        val curBvids = if (isRefresh) activeDisplayedBvids.getValue(zone) else emptySet()
        val curCanon = if (isRefresh) activeDisplayedCanonicals.getValue(zone) else emptySet()
        val recent3CutoffSeq = (state.batchSeq - 2L).coerceAtLeast(1L)
        val recent3Bvids = state.history.filter { it.batchSeq >= recent3CutoffSeq }.map { it.bvid }.toSet()
        val recent3Canon = state.history.filter { it.batchSeq >= recent3CutoffSeq }.map { it.canonicalKey }.toSet()

        val lastShownAtByCanon = mutableMapOf<String, Long>()
        for (h in state.history) {
            val prev = lastShownAtByCanon[h.canonicalKey] ?: 0L
            if (h.shownAtMs > prev) lastShownAtByCanon[h.canonicalKey] = h.shownAtMs
        }

        val rng = Random(nowMs xor (state.batchSeq * 31L) xor zone.ordinal.toLong())
        val topArtists = tasteSnapshot.topArtists(12)
        val cutoff24h = nowMs - ONE_DAY_MS
        val cutoff7d = nowMs - SEVEN_DAYS_MS

        data class ScoredPoolEntry(
            val entry: PoolEntry,
            val tasteScore: Double,
            val hotScore: Double,
            val discoveryScore: Double,
            val nicheScore: Double,
            val compositeScore: Double,
            val cooldownTier: Int, // 0 = completely fresh, 1 = >7d, 2 = 24h..7d, 3 = <24h, 4 = last 3 batches
            val lastShownAt: Long,
        )

        val scored = reservoir.mapNotNull { entry ->
            val bvid = entry.candidate.track.bvid
            val canon = entry.identity.canonicalSongKey
            if (canon in state.dislikedCanonicals) return@mapNotNull null
            if (bvid in curBvids || canon in curCanon) return@mapNotNull null
            if (bvid in crossZoneBvids || canon in crossZoneCanonicals) return@mapNotNull null

            val lastShown = lastShownAtByCanon[canon] ?: 0L
            val inRecent3 = bvid in recent3Bvids || canon in recent3Canon
            val tier = when {
                inRecent3 -> 4
                lastShown >= cutoff24h -> 3
                lastShown >= cutoff7d -> 2
                lastShown > 0L -> 1
                else -> 0
            }

            val candVec = similarityEngine.vectorize(entry.candidate)
            val clusterSim = similarityEngine.maxSimilarityToCentroids(candVec, tasteSnapshot.tasteCentroids)
            val artistAssoc = similarityEngine.artistAssociationScore(entry.identity.realArtist, topArtists)
            val behScore = ((behaviorSummary.trackScores[canon] ?: 0.0) + (behaviorSummary.artistScores[entry.identity.artistKey] ?: 0.0) * 0.5)
            val skipPenalty = if (canon in behaviorSummary.repeatedlySkippedCanonicals) 0.55 else 0.0
            val cooldownPenalty = when (tier) {
                4 -> 1.20
                3 -> 0.65
                2 -> 0.30
                else -> 0.0
            }

            val qualityScore = qualityFilter.computeQualityAndVersionScore(entry.candidate)
            val play = entry.candidate.playCount.coerceAtLeast(1L).toDouble()
            val hotNorm = (ln(1.0 + play) / 16.5).coerceIn(0.0, 1.0)
            val favRate = (entry.candidate.favoriteCount.toDouble() / play).coerceIn(0.0, 0.12) / 0.12
            val isNichePop = entry.candidate.playCount in 1_000L..120_000L

            val tasteBucketScore = (clusterSim * 0.55 + artistAssoc * 0.30 + ((behScore + 15.0) / 40.0).coerceIn(0.0, 1.0) * 0.15 + rng.nextDouble(0.0, 0.06)) - cooldownPenalty - skipPenalty
            val hotBucketScore = (hotNorm * 0.55 + qualityScore * 0.35 + (if (entry.candidate.isOfficialToplist) 0.15 else 0.0) + rng.nextDouble(0.0, 0.05)) - cooldownPenalty - skipPenalty
            val discoveryBucketScore = (artistAssoc * 0.40 + clusterSim * 0.30 + qualityScore * 0.20 + rng.nextDouble(0.0, 0.12)) - cooldownPenalty - skipPenalty
            val nicheBucketScore = ((if (isNichePop) 0.45 else 0.15) + favRate * 0.35 + qualityScore * 0.20 + rng.nextDouble(0.0, 0.10)) - cooldownPenalty - skipPenalty
            val composite = (tasteBucketScore * 0.40 + hotBucketScore * 0.25 + discoveryBucketScore * 0.20 + nicheBucketScore * 0.15)

            ScoredPoolEntry(
                entry = entry,
                tasteScore = tasteBucketScore,
                hotScore = hotBucketScore,
                discoveryScore = discoveryBucketScore,
                nicheScore = nicheBucketScore,
                compositeScore = composite,
                cooldownTier = tier,
                lastShownAt = lastShown,
            )
        }

        if (scored.isEmpty()) return SelectionBundle(emptyList(), emptyList(), emptyList())

        val selected = mutableListOf<PoolEntry>()
        val usedBvids = mutableSetOf<String>()
        val usedCanonicals = mutableSetOf<String>()
        val totalArtistCounts = mutableMapOf<String, Int>()

        fun pickFromList(candidates: List<ScoredPoolEntry>, quota: Int, maxTierAllowed: Int) {
            var added = 0
            for (item in candidates) {
                if (added >= quota || selected.size >= targetCount) break
                if (item.cooldownTier > maxTierAllowed) continue
                val bvid = item.entry.candidate.track.bvid
                val canon = item.entry.identity.canonicalSongKey
                if (bvid in usedBvids || canon in usedCanonicals) continue
                val artistKey = item.entry.identity.artistKey
                if (artistKey.isNotBlank() && (totalArtistCounts[artistKey] ?: 0) >= MAX_ARTIST_PER_ZONE) continue

                usedBvids += bvid
                usedCanonicals += canon
                if (artistKey.isNotBlank()) totalArtistCounts[artistKey] = (totalArtistCounts[artistKey] ?: 0) + 1
                selected += item.entry
                added++
            }
        }

        val qTaste = (targetCount * 0.40).toInt()
        val qHot = (targetCount * 0.25).toInt()
        val qDiscovery = (targetCount * 0.20).toInt()
        val qNiche = targetCount - qTaste - qHot - qDiscovery

        // Pass 1: strictly exclude last 3 batches (tier <= 3), applying 40/25/20/15 proportions
        pickFromList(scored.sortedWith(compareBy<ScoredPoolEntry> { it.cooldownTier }.thenByDescending { it.tasteScore }), qTaste, maxTierAllowed = 3)
        pickFromList(scored.sortedWith(compareBy<ScoredPoolEntry> { it.cooldownTier }.thenByDescending { it.hotScore }), qHot, maxTierAllowed = 3)
        pickFromList(scored.sortedWith(compareBy<ScoredPoolEntry> { it.cooldownTier }.thenByDescending { it.discoveryScore }), qDiscovery, maxTierAllowed = 3)
        pickFromList(scored.sortedWith(compareBy<ScoredPoolEntry> { it.cooldownTier }.thenByDescending { it.nicheScore }), qNiche, maxTierAllowed = 3)

        // Pass 2: if any bucket fell short, top up from remaining tier <= 3 by composite score
        if (selected.size < targetCount) {
            pickFromList(
                scored.sortedWith(compareBy<ScoredPoolEntry> { it.cooldownTier }.thenByDescending { it.compositeScore }),
                targetCount - selected.size,
                maxTierAllowed = 3,
            )
        }

        // Pass 3 (oldest-first gradual relaxation): ONLY if pool truly ran out of unseen tracks, relax into oldest of last 3 batches
        if (selected.size < targetCount) {
            pickFromList(
                scored.sortedWith(compareBy<ScoredPoolEntry> { it.lastShownAt }.thenByDescending { it.compositeScore }),
                targetCount - selected.size,
                maxTierAllowed = 4,
            )
        }

        // Partition into 4 strictly non-overlapping groups of 10 with <= 2 per artist per group
        val groups = mutableListOf<List<Track>>()
        val orderedEntries = mutableListOf<PoolEntry>()
        val remaining = selected.toMutableList()
        while (groups.size < 4 && remaining.isNotEmpty()) {
            val gTracks = mutableListOf<Track>()
            val gArtistCounts = mutableMapOf<String, Int>()
            val iter = remaining.iterator()
            while (iter.hasNext() && gTracks.size < 10) {
                val entry = iter.next()
                val ak = entry.identity.artistKey
                if (ak.isNotBlank() && (gArtistCounts[ak] ?: 0) >= MAX_ARTIST_PER_GROUP) continue
                if (ak.isNotBlank()) gArtistCounts[ak] = (gArtistCounts[ak] ?: 0) + 1
                val enriched = if (entry.identity.realArtist.isNotBlank() &&
                    MusicClassificationEngine.isGenericUploaderName(entry.candidate.track.artist)
                ) {
                    entry.candidate.track.copy(artist = entry.identity.realArtist)
                } else {
                    entry.candidate.track
                }
                gTracks += enriched
                orderedEntries += entry
                iter.remove()
            }
            if (gTracks.isEmpty()) break
            groups += gTracks
        }

        return SelectionBundle(
            tracks = groups.flatten(),
            groups = groups,
            entries = orderedEntries,
        )
    }

    private fun collectOtherZonesDisplayedBvids(currentZone: MusicZone): Set<String> = buildSet {
        for ((z, set) in activeDisplayedBvids) {
            if (z != currentZone) addAll(set)
        }
    }

    private fun collectOtherZonesDisplayedCanonicals(currentZone: MusicZone): Set<String> = buildSet {
        for ((z, set) in activeDisplayedCanonicals) {
            if (z != currentZone) addAll(set)
        }
    }

    companion object {
        const val TARGET_DISPLAY_COUNT = 40
        const val REFILL_TRIGGER_THRESHOLD = 80
        const val TARGET_RESERVOIR_PER_ZONE = 200
        const val MAX_RESERVOIR_PER_ZONE = 300
        const val MAX_FETCH_ROUNDS_PER_REFRESH = 3
        const val CONCURRENT_QUERIES_PER_ROUND = 2
        const val FETCH_TIMEOUT_MS = 9_000L
        const val MAX_ARTIST_PER_GROUP = 2
        const val MAX_ARTIST_PER_ZONE = 4
        const val ONE_DAY_MS = 24L * 3_600_000L
        const val SEVEN_DAYS_MS = 7L * 24L * 3_600_000L
        const val MAX_HISTORY_RECORDS = 1_200
    }
}
