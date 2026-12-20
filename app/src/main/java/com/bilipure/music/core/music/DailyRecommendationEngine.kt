package com.bilipure.music.core.music

import com.bilipure.music.core.storage.BiliPureDatabase
import com.bilipure.music.domain.model.Track
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

interface DailyRecommendationStore {
    fun saveDailyCache(dayKey: String, tracks: List<Track>, generatedAtMs: Long)
    fun loadDailyCache(dayKey: String): List<Track>?
    fun loadLatestValidCache(): List<Track>?
    fun recordShownHistory(entries: List<Pair<String, String>>, shownAtMs: Long)
    fun loadRecentHistory(cutoffMs: Long): Pair<Set<String>, Set<String>>
}

class InMemoryDailyRecommendationStore : DailyRecommendationStore {
    private val caches = LinkedHashMap<String, List<Track>>()
    private val history = mutableListOf<Triple<String, String, Long>>()

    override fun saveDailyCache(dayKey: String, tracks: List<Track>, generatedAtMs: Long) {
        caches[dayKey] = tracks
    }

    override fun loadDailyCache(dayKey: String): List<Track>? = caches[dayKey]

    override fun loadLatestValidCache(): List<Track>? = caches.values.lastOrNull()

    override fun recordShownHistory(entries: List<Pair<String, String>>, shownAtMs: Long) {
        entries.forEach { (c, bv) -> history += Triple(c, bv, shownAtMs) }
    }

    override fun loadRecentHistory(cutoffMs: Long): Pair<Set<String>, Set<String>> {
        val recent = history.filter { it.third >= cutoffMs }
        return recent.map { it.first }.toSet() to recent.map { it.second }.toSet()
    }
}

class SqliteDailyRecommendationStore(private val db: BiliPureDatabase) : DailyRecommendationStore {
    private val json = Json { ignoreUnknownKeys = true }

    override fun saveDailyCache(dayKey: String, tracks: List<Track>, generatedAtMs: Long) {
        runCatching {
            db.saveDailyRecommendationCache(dayKey, json.encodeToString(tracks), generatedAtMs)
        }
    }

    override fun loadDailyCache(dayKey: String): List<Track>? {
        val raw = runCatching { db.loadDailyRecommendationCache(dayKey)?.first }.getOrNull() ?: return null
        return runCatching { json.decodeFromString<List<Track>>(raw) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    override fun loadLatestValidCache(): List<Track>? {
        val raw = runCatching { db.loadLatestValidDailyCache()?.second }.getOrNull() ?: return null
        return runCatching { json.decodeFromString<List<Track>>(raw) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    override fun recordShownHistory(entries: List<Pair<String, String>>, shownAtMs: Long) {
        runCatching { db.recordDailyRecommendationHistory(entries, shownAtMs) }
    }

    override fun loadRecentHistory(cutoffMs: Long): Pair<Set<String>, Set<String>> {
        return runCatching { db.loadRecentDailyHistory(cutoffMs) }.getOrDefault(emptySet<String>() to emptySet())
    }
}

/**
 * P1 Daily 24 Dedicated Recommendation Engine:
 *
 * Composition (total = 24 tracks):
 * - 10 tracks: High-match new discoveries aligned with Red-Heart taste
 * -  5 tracks: Real current hot quality hits (official toplist / zone ranking)
 * -  4 tracks: Favorite artists & similar artists
 * -  3 tracks: Recent releases matching user preference
 * -  2 tracks: High-quality cross-genre explorations
 *
 * Guarantees:
 * - Same-day stability across app restarts via SQLite cache (`daily_recommendation_cache`)
 * - Automatic refresh across calendar days + supports user manual refresh (`forceRefresh = true`)
 * - 7-day anti-repeat history (`daily_recommendation_history`)
 * - Prioritizes excluding Red-Heart tracks
 * - Artist cap <= 2 and non-adjacent artist spacing
 * - Lead track (#1) selected for high match, reliable source, and valid cover artwork
 * - Cold-start support when Red-Heart playlist is empty (history + official hot ranking + fresh gems)
 * - Falls back to last valid cache if generation fails or yields empty candidates.
 */
class DailyRecommendationEngine(
    private val classifier: MusicClassificationEngine = MusicClassificationEngine(),
    private val qualityFilter: MusicQualityFilter = MusicQualityFilter(classifier),
    private val tasteProfileManager: MusicTasteProfileManager = MusicTasteProfileManager(classifier, qualityFilter),
    private val behaviorTracker: MusicBehaviorTracker = MusicBehaviorTracker(qualityFilter),
    private val ranker: MusicCandidateRanker = MusicCandidateRanker(classifier, qualityFilter),
    private val store: DailyRecommendationStore = InMemoryDailyRecommendationStore(),
) {

    fun loadCachedForToday(dayKey: String = todayKey()): List<Track>? {
        return store.loadDailyCache(dayKey)?.take(TARGET_DAILY_COUNT)
    }

    fun loadFallbackCache(): List<Track> {
        return store.loadLatestValidCache()?.take(TARGET_DAILY_COUNT).orEmpty()
    }

    fun generateDaily24(
        redHeartTracks: List<Track>,
        historyTracks: List<Track>,
        officialToplist: List<MusicCandidate>,
        hotZonePool: List<MusicCandidate>,
        tasteDiscoveryPool: List<MusicCandidate>,
        artistPool: List<MusicCandidate>,
        explorePool: List<MusicCandidate>,
        dayKey: String = todayKey(),
        forceRefresh: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): List<Track> {
        if (!forceRefresh) {
            store.loadDailyCache(dayKey)?.takeIf { it.size >= 12 }?.let { return it.take(TARGET_DAILY_COUNT) }
        }

        val nowSec = nowMs / 1000L
        val profile = if (redHeartTracks.isNotEmpty()) {
            tasteProfileManager.rebuildFromRedHeartPlaylist(redHeartTracks, nowMs = nowMs)
        } else {
            // Cold start: build lightweight taste profile from recent listening history
            tasteProfileManager.rebuildFromRedHeartPlaylist(historyTracks.take(40), force = true, nowMs = nowMs)
        }
        val behavior = behaviorTracker.buildSummary(nowMs)
        val (recent7dCanonicals, recent7dBvids) = store.loadRecentHistory(nowMs - SEVEN_DAYS_MS)

        val heartBvids = redHeartTracks.map { it.bvid }.toSet()
        val heartCanonicals = redHeartTracks.map { qualityFilter.canonicalKeyForTrack(it) }.toSet()
        val preferredVersions = profile.preferredVersions()
        val seed = (dayKey.toLongOrNull() ?: 20261217L) + if (forceRefresh) (nowMs / 1000L) else 0L
        val rng = Random(seed)

        fun cleanAndRank(raw: List<MusicCandidate>, requireHot: Boolean = false): List<Pair<MusicCandidate, Double>> {
            val deduped = qualityFilter.deduplicateBestVersions(
                candidates = raw.filter { c ->
                    qualityFilter.isQualifiedSingle(c, allowLongClassical = true) &&
                        (!requireHot || c.isOfficialToplist || c.officialHeat >= 40_000L || c.playCount >= 20_000L)
                },
                preferredVersions = preferredVersions,
            )
            return deduped.map { c ->
                val id = qualityFilter.identify(c)
                var s = ranker.scoreForDaily24(c, profile, behavior, nowSec = nowSec, rng = rng)
                if (c.track.bvid in heartBvids || id.canonicalSongKey in heartCanonicals) s -= 0.70
                if (c.track.bvid in recent7dBvids || id.canonicalSongKey in recent7dCanonicals) s -= 0.45
                c to s
            }
                .filter { it.second > -0.5 }
                .sortedByDescending { it.second }
        }

        val rankedTaste = cleanAndRank(tasteDiscoveryPool + hotZonePool + officialToplist)
        val rankedHot = cleanAndRank(officialToplist + hotZonePool, requireHot = true)
        val rankedArtist = cleanAndRank(artistPool + tasteDiscoveryPool)
        val rankedRecent = cleanAndRank(
            (tasteDiscoveryPool + hotZonePool + officialToplist).filter { c ->
                c.publishTimeSec > 0L && (nowSec - c.publishTimeSec) <= 90L * 86_400L
            }.ifEmpty { officialToplist + hotZonePool }
        )
        val topZones = profile.topLanguages(2).toSet()
        val rankedExplore = cleanAndRank(
            (explorePool + hotZonePool).filter { c ->
                val z = classifier.classifyBestZone(c).zone
                z == null || z !in topZones
            }.ifEmpty { explorePool + hotZonePool }
        )

        val picked = mutableListOf<MusicCandidate>()
        val usedBvids = mutableSetOf<String>()
        val usedCanonicals = mutableSetOf<String>()
        val artistCounts = mutableMapOf<String, Int>()

        fun pickFrom(
            bucket: List<Pair<MusicCandidate, Double>>,
            quota: Int,
            strictExcludeHeart: Boolean = true,
            strictExcludeRecent7d: Boolean = true,
        ) {
            var added = 0
            for ((cand, _) in bucket) {
                if (added >= quota || picked.size >= TARGET_DAILY_COUNT) break
                val id = qualityFilter.identify(cand)
                if (cand.track.bvid in usedBvids || id.canonicalSongKey in usedCanonicals) continue
                if (strictExcludeHeart && (cand.track.bvid in heartBvids || id.canonicalSongKey in heartCanonicals)) continue
                if (strictExcludeRecent7d && (cand.track.bvid in recent7dBvids || id.canonicalSongKey in recent7dCanonicals)) continue
                val aCount = if (id.artistKey.isNotBlank()) artistCounts[id.artistKey] ?: 0 else 0
                if (aCount >= MAX_ARTIST_IN_DAILY_24) continue

                usedBvids += cand.track.bvid
                usedCanonicals += id.canonicalSongKey
                if (id.artistKey.isNotBlank()) artistCounts[id.artistKey] = aCount + 1
                picked += cand
                added++
            }
        }

        // Exact Daily 24 target composition (Pass 1: strictly excludes Red-Heart AND recent 7d tracks): 10 + 5 + 4 + 3 + 2 = 24
        pickFrom(rankedTaste, QUOTA_HEART_TASTE_NEW, strictExcludeHeart = true, strictExcludeRecent7d = true)
        pickFrom(rankedHot, QUOTA_REAL_HOT, strictExcludeHeart = true, strictExcludeRecent7d = true)
        pickFrom(rankedArtist, QUOTA_FAVORITE_ARTIST, strictExcludeHeart = true, strictExcludeRecent7d = true)
        pickFrom(rankedRecent, QUOTA_RECENT_NEW, strictExcludeHeart = true, strictExcludeRecent7d = true)
        pickFrom(rankedExplore, QUOTA_CROSS_GENRE_EXPLORE, strictExcludeHeart = true, strictExcludeRecent7d = true)

        // Pass 2: if any bucket fell short, top up from remaining unseen quality candidates (still excluding Red-Heart & 7d)
        if (picked.size < TARGET_DAILY_COUNT) {
            val backupPool = (rankedTaste + rankedHot + rankedArtist + rankedRecent + rankedExplore)
                .sortedByDescending { it.second }
            pickFrom(backupPool, TARGET_DAILY_COUNT - picked.size, strictExcludeHeart = true, strictExcludeRecent7d = true)
        }
        // Pass 3: only if fresh unseen candidates < 24, relax 7d exclusion (still excluding Red-Heart)
        if (picked.size < TARGET_DAILY_COUNT) {
            val backupPool = (rankedTaste + rankedHot + rankedArtist + rankedRecent + rankedExplore)
                .sortedByDescending { it.second }
            pickFrom(backupPool, TARGET_DAILY_COUNT - picked.size, strictExcludeHeart = true, strictExcludeRecent7d = false)
        }
        // Final graceful fallback if total unique songs across all pools is tiny: allow non-duplicate tracks
        if (picked.size < TARGET_DAILY_COUNT) {
            val backupPool = (rankedTaste + rankedHot + rankedArtist + rankedExplore).sortedByDescending { it.second }
            pickFrom(backupPool, TARGET_DAILY_COUNT - picked.size, strictExcludeHeart = false, strictExcludeRecent7d = false)
        }

        if (picked.isEmpty()) {
            return loadFallbackCache()
        }

        // Arrange with non-adjacent artist spacing & pick the best lead track (#1: high match + reliable + valid cover!)
        val spaced = ranker.arrangeWithArtistSpacing(
            tracks = picked.map { it.track },
            limit = TARGET_DAILY_COUNT,
            maxPerArtist = MAX_ARTIST_IN_DAILY_24,
        )
        val leadIdx = spaced.indexOfFirst { it.coverUrl.isNotBlank() && it.bvid !in heartBvids }
        val finalTracks = if (leadIdx > 0) {
            listOf(spaced[leadIdx]) + spaced.filterIndexed { i, _ -> i != leadIdx }
        } else {
            spaced
        }.take(TARGET_DAILY_COUNT)

        store.saveDailyCache(dayKey, finalTracks, nowMs)
        store.recordShownHistory(
            finalTracks.map { t -> qualityFilter.canonicalKeyForTrack(t) to t.bvid },
            nowMs,
        )
        return finalTracks
    }

    companion object {
        const val TARGET_DAILY_COUNT = 24
        const val QUOTA_HEART_TASTE_NEW = 10
        const val QUOTA_REAL_HOT = 5
        const val QUOTA_FAVORITE_ARTIST = 4
        const val QUOTA_RECENT_NEW = 3
        const val QUOTA_CROSS_GENRE_EXPLORE = 2
        const val MAX_ARTIST_IN_DAILY_24 = 2
        const val SEVEN_DAYS_MS = 7L * 86_400_000L

        fun todayKey(nowMs: Long = System.currentTimeMillis()): String =
            SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(nowMs))
    }
}
