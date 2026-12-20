package com.bilipure.music.core.music

import android.content.Context
import com.bilipure.music.core.util.TitleCleaner
import com.bilipure.music.domain.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ln
import kotlin.random.Random

/**
 * Persistence abstraction for independent home-music recommendation exposure history.
 * Never affects user search, favorites, playlists, or video/article feeds.
 */
interface MusicExposureStore {
    fun recentExposedBvids(withinMs: Long, nowMs: Long = System.currentTimeMillis()): Set<String>
    fun recentExposedCanonicalKeys(withinMs: Long, nowMs: Long = System.currentTimeMillis()): Set<String>
    fun recordExposures(entries: List<Pair<String, String>>, nowMs: Long = System.currentTimeMillis())
}

@Serializable
private data class MusicExposureRecord(
    val bvid: String,
    val canonicalKey: String,
    val shownAtMs: Long,
)

class InMemoryMusicExposureStore : MusicExposureStore {
    private val lock = Any()
    private val records = LinkedHashMap<String, MusicExposureRecord>()

    override fun recentExposedBvids(withinMs: Long, nowMs: Long): Set<String> = synchronized(lock) {
        val cutoff = nowMs - withinMs
        records.values.filter { it.shownAtMs >= cutoff }.map { it.bvid }.toSet()
    }

    override fun recentExposedCanonicalKeys(withinMs: Long, nowMs: Long): Set<String> = synchronized(lock) {
        val cutoff = nowMs - withinMs
        records.values.filter { it.shownAtMs >= cutoff && it.canonicalKey.isNotBlank() }.map { it.canonicalKey }.toSet()
    }

    override fun recordExposures(entries: List<Pair<String, String>>, nowMs: Long) {
        if (entries.isEmpty()) return
        synchronized(lock) {
            for ((bvid, canonical) in entries) {
                if (bvid.isBlank()) continue
                records[bvid] = MusicExposureRecord(bvid, canonical, nowMs)
            }
            if (records.size > MAX_RECORDS) {
                val sorted = records.values.sortedByDescending { it.shownAtMs }.take(MAX_RECORDS)
                records.clear()
                sorted.forEach { records[it.bvid] = it }
            }
        }
    }

    companion object {
        private const val MAX_RECORDS = 2000
    }
}

class PrefsMusicExposureStore(context: Context) : MusicExposureStore {
    private val prefs = context.getSharedPreferences("lite_music_home_rec_v1", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private val records = LinkedHashMap<String, MusicExposureRecord>()

    init {
        loadFromDisk()
    }

    override fun recentExposedBvids(withinMs: Long, nowMs: Long): Set<String> = synchronized(lock) {
        val cutoff = nowMs - withinMs
        records.values.filter { it.shownAtMs >= cutoff }.map { it.bvid }.toSet()
    }

    override fun recentExposedCanonicalKeys(withinMs: Long, nowMs: Long): Set<String> = synchronized(lock) {
        val cutoff = nowMs - withinMs
        records.values.filter { it.shownAtMs >= cutoff && it.canonicalKey.isNotBlank() }.map { it.canonicalKey }.toSet()
    }

    override fun recordExposures(entries: List<Pair<String, String>>, nowMs: Long) {
        if (entries.isEmpty()) return
        synchronized(lock) {
            val cutoff = nowMs - TTL_MS
            records.entries.removeIf { it.value.shownAtMs < cutoff }
            for ((bvid, canonical) in entries) {
                if (bvid.isBlank()) continue
                records[bvid] = MusicExposureRecord(bvid, canonical, nowMs)
            }
            if (records.size > MAX_RECORDS) {
                val kept = records.values.sortedByDescending { it.shownAtMs }.take(MAX_RECORDS)
                records.clear()
                kept.forEach { records[it.bvid] = it }
            }
            persistLocked()
        }
    }

    private fun loadFromDisk() {
        val raw = prefs.getString(KEY_RECORDS, null).orEmpty()
        if (raw.isBlank()) return
        val cutoff = System.currentTimeMillis() - TTL_MS
        runCatching {
            json.decodeFromString<List<MusicExposureRecord>>(raw)
        }.getOrDefault(emptyList())
            .filter { it.shownAtMs >= cutoff && it.bvid.isNotBlank() }
            .forEach { records[it.bvid] = it }
    }

    private fun persistLocked() {
        runCatching {
            val encoded = json.encodeToString(records.values.toList())
            prefs.edit().putString(KEY_RECORDS, encoded).apply()
        }
    }

    companion object {
        private const val KEY_RECORDS = "music_exposures_v1"
        private const val MAX_RECORDS = 2000
        private const val TTL_MS = 7L * 24L * 3_600_000L
    }
}

data class UserMusicTasteProfile(
    val artistWeights: Map<String, Double> = emptyMap(),
    val zoneWeights: Map<MusicZone, Double> = emptyMap(),
    val preferredKeywords: Set<String> = emptySet(),
    val favoriteBvids: Set<String> = emptySet(),
)

data class ZoneCurationReport(
    val zone: MusicZone,
    val tracks: List<Track>,
    val groups: List<List<Track>>,
    val evaluatedCount: Int,
    val acceptedCount: Int,
    val qualityRejectedCount: Int,
    val classificationRejectedCount: Int,
    val details: List<Pair<MusicCandidate, MusicClassificationResult>>,
)

/**
 * Pure Kotlin home-screen music recommendation engine powering:
 * - Daily 24 / Legacy Daily 30 helper (primary Daily 24 engine now lives in DailyRecommendationEngine)
 * - AI Mix (70% personal taste / 20% similar exploration / 10% random discovery, deduped from Daily 24 & Top Fav)
 * - Top Fav (high-favorite, high-like, high-coin quality music — NOT raw user favorites!)
 * - 4 strict non-overlapping zones (Japanese / English / Instrumental / Chinese) with artist diversity <= 2 per 10.
 */
class HomeMusicRecommendationEngine(
    val classifier: MusicClassificationEngine = MusicClassificationEngine(),
    private val exposureStore: MusicExposureStore = InMemoryMusicExposureStore(),
) {

    fun buildUserTasteProfile(
        favorites: List<Track>,
        history: List<Track>,
        skippedBvids: Set<String> = emptySet(),
        repeatPlayCounts: Map<String, Int> = emptyMap(),
    ): UserMusicTasteProfile {
        val artistScores = mutableMapOf<String, Double>()
        val zoneScores = mutableMapOf<MusicZone, Double>()
        val keywords = linkedSetOf<String>()

        fun accumulate(track: Track, baseWeight: Double) {
            if (track.bvid in skippedBvids) return
            val candidate = MusicCandidate(track = track)
            val realArtist = classifier.extractRealArtist(candidate).lowercase(Locale.ROOT)
            val repeatBoost = 1.0 + ((repeatPlayCounts[track.bvid] ?: 0).coerceAtMost(5) * 0.35)
            val w = baseWeight * repeatBoost
            if (realArtist.length >= 2 && !MusicClassificationEngine.isGenericUploaderName(realArtist)) {
                artistScores[realArtist] = (artistScores[realArtist] ?: 0.0) + w
            }
            val zone = MusicClassificationEngine.detectKnownArtistZone(realArtist)
                ?: classifier.classifyBestZone(candidate).zone
            if (zone != null) {
                zoneScores[zone] = (zoneScores[zone] ?: 0.0) + w
            }
            track.qualityTags.forEach { if (it.isNotBlank()) keywords += it }
        }

        favorites.take(60).forEach { accumulate(it, 3.0) }
        history.take(80).forEachIndexed { idx, t ->
            val recencyDecay = 1.0 / (1.0 + idx * 0.06)
            accumulate(t, 1.4 * recencyDecay)
        }

        return UserMusicTasteProfile(
            artistWeights = artistScores,
            zoneWeights = zoneScores,
            preferredKeywords = keywords,
            favoriteBvids = favorites.map { it.bvid }.toSet(),
        )
    }

    /**
     * 【Daily 30 每日推荐】
     * Centered on real hot hits (official Bilibili music toplist + recent hot zone singles),
     * excluding low-play ordinary uploads & compilations, keeping a healthy share of classics,
     * deterministic within the same day.
     */
    fun buildDaily30(
        officialToplist: List<MusicCandidate>,
        hotMusicPool: List<MusicCandidate>,
        dayKey: String = currentDayKey(),
        nowSec: Long = System.currentTimeMillis() / 1000L,
    ): List<Track> {
        val combined = deduplicateBestVersions(
            (officialToplist + hotMusicPool).filter { c ->
                classifier.isCleanSingle(c, allowLongClassical = false) &&
                    (c.isOfficialToplist || c.officialHeat >= 50_000L || c.playCount >= MIN_DAILY_HOT_PLAY_COUNT)
            }
        )
        if (combined.isEmpty()) return emptyList()

        val daySeed = dayKey.toLongOrNull() ?: 20261217L
        val scored = combined.map { c ->
            val hotScore = computeDailyHotScore(c, nowSec)
            // Small deterministic daily jitter (±3.5%) so same-day order stays stable while next day rotates cleanly
            val dailyJitter = ((c.track.bvid.hashCode().toLong() xor daySeed).rem(100) / 100.0) * 0.035
            c to (hotScore + dailyJitter)
        }.sortedByDescending { it.second }

        // Reserve up to 6 classic high-play hits (>180 days old & >500k plays) blended smoothly with current hits
        val classics = scored.filter { (c, _) ->
            c.publishTimeSec > 0L && (nowSec - c.publishTimeSec) > 180L * 86_400L && c.playCount >= 500_000L
        }.take(6)
        val classicBvids = classics.map { it.first.track.bvid }.toSet()
        val currentHits = scored.filterNot { it.first.track.bvid in classicBvids }

        val merged = mutableListOf<MusicCandidate>()
        var cIdx = 0
        var hIdx = 0
        while (merged.size < 45 && (hIdx < currentHits.size || cIdx < classics.size)) {
            repeat(4) {
                if (hIdx < currentHits.size) merged += currentHits[hIdx++].first
            }
            if (cIdx < classics.size) merged += classics[cIdx++].first
        }

        return applyArtistCapAndTake(merged, limit = 30, maxPerArtist = 2)
    }

    /**
     * 【Top Fav 高赞热藏】
     * Ranks verified music by real favorite count, favorite rate, like count, like rate, and coin count
     * (intentionally down-weighting raw view count!). Personal favorites are only a subtle interest tie-breaker.
     */
    fun buildTopFav(
        candidatePool: List<MusicCandidate>,
        tasteProfile: UserMusicTasteProfile,
        excludeBvids: Set<String> = emptySet(),
        limit: Int = 30,
    ): List<Track> {
        val clean = deduplicateBestVersions(
            candidatePool.filter { c ->
                c.track.bvid !in excludeBvids &&
                    classifier.isCleanSingle(c, allowLongClassical = true) &&
                    (c.favoriteCount > 0L || c.likeCount > 0L || c.coinCount > 0L || c.playCount >= 50_000L)
            }
        )
        if (clean.isEmpty()) return emptyList()

        val ranked = clean.map { c ->
            c to computeTopFavQualityScore(c, tasteProfile)
        }.sortedByDescending { it.second }
            .map { it.first }

        return applyArtistCapAndTake(ranked, limit = limit, maxPerArtist = 2)
    }

    /**
     * 【AI Mix 私人精选】
     * 70% personal taste match + 20% similar exploration + 10% random discovery,
     * strictly deduplicated against Daily 24 and Top Fav. Works 100% locally without AI Key.
     */
    fun buildAiMix(
        candidatePool: List<MusicCandidate>,
        tasteProfile: UserMusicTasteProfile,
        excludeBvids: Set<String> = emptySet(),
        aiCuratedPriorityTracks: List<Track> = emptyList(),
        limit: Int = 24,
        seed: Long = System.currentTimeMillis() / 3_600_000L,
    ): List<Track> {
        val clean = deduplicateBestVersions(
            candidatePool.filter { c ->
                c.track.bvid !in excludeBvids &&
                    classifier.isCleanSingle(c, allowLongClassical = true)
            }
        )

        val prioritized = mutableListOf<MusicCandidate>()
        val usedBvids = excludeBvids.toMutableSet()
        val usedCanonical = mutableSetOf<String>()

        // Optional AI curated picks (still filtered for single quality & deduped!)
        for (t in aiCuratedPriorityTracks) {
            if (t.bvid in usedBvids) continue
            val c = MusicCandidate(track = t)
            if (!classifier.isCleanSingle(c, allowLongClassical = true)) continue
            val key = canonicalSongKey(c, classifier.extractRealArtist(c))
            if (usedCanonical.add(key)) {
                usedBvids += t.bvid
                prioritized += c
            }
            if (prioritized.size >= 8) break
        }

        val remaining = clean.filterNot { it.track.bvid in usedBvids }
        if (remaining.isEmpty()) {
            return applyArtistCapAndTake(prioritized, limit = limit, maxPerArtist = 2)
        }

        val rng = Random(seed)
        val hasTaste = tasteProfile.artistWeights.isNotEmpty() || tasteProfile.zoneWeights.isNotEmpty()
        val scored = remaining.map { c ->
            val artist = classifier.extractRealArtist(c).lowercase(Locale.ROOT)
            val artistAffinity = (tasteProfile.artistWeights[artist] ?: 0.0) / 6.0
            val zone = MusicClassificationEngine.detectKnownArtistZone(artist)
                ?: classifier.classifyBestZone(c).zone
            val zoneAffinity = if (zone != null) (tasteProfile.zoneWeights[zone] ?: 0.0) / 12.0 else 0.0
            val quality = computeBaseQualityScore(c)
            val tasteScore = if (hasTaste) {
                artistAffinity.coerceAtMost(1.5) * 0.55 + zoneAffinity.coerceAtMost(1.2) * 0.30 + quality * 0.15
            } else {
                quality * 0.75 + rng.nextDouble(0.0, 0.25)
            }
            Triple(c, tasteScore, zoneAffinity)
        }

        val targetRemaining = (limit - prioritized.size).coerceAtLeast(0)
        val personalQuota = (targetRemaining * 0.70).toInt()
        val exploreQuota = (targetRemaining * 0.20).toInt()
        val randomQuota = (targetRemaining - personalQuota - exploreQuota).coerceAtLeast(0)

        val picked = mutableListOf<MusicCandidate>()
        picked += prioritized

        // 70% Personal interest
        val personalBucket = scored.sortedByDescending { it.second }.map { it.first }
        for (c in personalBucket) {
            if (picked.size >= prioritized.size + personalQuota) break
            val key = canonicalSongKey(c, classifier.extractRealArtist(c))
            if (c.track.bvid !in usedBvids && usedCanonical.add(key)) {
                usedBvids += c.track.bvid
                picked += c
            }
        }

        // 20% Similar exploration (same preferred zones, different artists from user's top artists)
        val exploreBucket = scored
            .filter { (c, _, zoneAff) ->
                c.track.bvid !in usedBvids && (zoneAff > 0.0 || !hasTaste)
            }
            .sortedByDescending { computeBaseQualityScore(it.first) + rng.nextDouble(0.0, 0.2) }
            .map { it.first }
        for (c in exploreBucket) {
            if (picked.size >= prioritized.size + personalQuota + exploreQuota) break
            val key = canonicalSongKey(c, classifier.extractRealArtist(c))
            if (c.track.bvid !in usedBvids && usedCanonical.add(key)) {
                usedBvids += c.track.bvid
                picked += c
            }
        }

        // 10% Serendipitous discovery
        val discoveryBucket = remaining.filter { it.track.bvid !in usedBvids }.shuffled(rng)
        for (c in discoveryBucket) {
            if (picked.size >= limit) break
            val key = canonicalSongKey(c, classifier.extractRealArtist(c))
            if (usedCanonical.add(key)) {
                usedBvids += c.track.bvid
                picked += c
            }
        }

        return applyArtistCapAndTake(picked, limit = limit, maxPerArtist = 2)
    }

    /**
     * Strict zone curation (Japanese / English / Instrumental / Chinese):
     * - Rejects low-quality & misclassified candidates (NEVER falls back to wrong zones or Daily 24!)
     * - Deduplicates by BV + canonical(songTitle, realArtist) keeping highest-quality version
     * - Deprioritizes recently exposed songs on refresh
     * - Enforces artist diversity (<= 2 per 10-track group, <= 4 per 40-track zone)
     * - Produces strictly non-overlapping groups of up to 10 songs.
     */
    fun curateZone(
        zone: MusicZone,
        candidates: List<MusicCandidate>,
        targetCount: Int = 40,
        isRefresh: Boolean = false,
        excludeBvids: Set<String> = emptySet(),
        recordExposures: Boolean = true,
        nowMs: Long = System.currentTimeMillis(),
    ): ZoneCurationReport {
        val recentBvids = exposureStore.recentExposedBvids(RECENT_EXPOSURE_WINDOW_MS, nowMs)
        val recentCanonicals = exposureStore.recentExposedCanonicalKeys(RECENT_EXPOSURE_WINDOW_MS, nowMs)

        var qualityRejected = 0
        var classRejected = 0
        val accepted = mutableListOf<Pair<MusicCandidate, MusicClassificationResult>>()

        for (c in candidates) {
            if (c.track.bvid.isBlank() || c.track.bvid in excludeBvids) continue
            val res = classifier.evaluateForZone(c, zone)
            when {
                res.qualityRejected -> qualityRejected++
                !res.passedThreshold -> classRejected++
                else -> accepted += c to res
            }
        }

        // Deduplicate by BV and canonical (title + artist), keeping the best version
        val deduped = deduplicateBestVersionsWithResult(accepted)

        // Separate fresh (unseen recently) vs recently seen so 「换一批」 strongly favors unseen tracks
        val scored = deduped.map { (c, res) ->
            val canon = canonicalSongKey(c, res.realArtist)
            val isSeen = c.track.bvid in recentBvids || canon in recentCanonicals
            val baseScore = (res.confidence / 100.0) * 0.55 + computeBaseQualityScore(c) * 0.45
            val finalScore = if (isSeen) {
                baseScore - if (isRefresh) 0.85 else 0.35
            } else {
                baseScore
            }
            Triple(c, res, finalScore)
        }.sortedByDescending { it.third }

        // Build up to 4 strictly non-overlapping groups of 10, with artist cap <= 2 per group & <= 4 total
        val selectedDetails = mutableListOf<Pair<MusicCandidate, MusicClassificationResult>>()
        val groups = mutableListOf<List<Track>>()
        val totalArtistCounts = mutableMapOf<String, Int>()
        val remaining = scored.toMutableList()

        while (groups.size < 4 && selectedDetails.size < targetCount && remaining.isNotEmpty()) {
            val groupTracks = mutableListOf<Track>()
            val groupArtistCounts = mutableMapOf<String, Int>()
            val iter = remaining.iterator()
            while (iter.hasNext() && groupTracks.size < 10 && selectedDetails.size < targetCount) {
                val (cand, res, _) = iter.next()
                val artistKey = normalizeArtistKey(res.realArtist)
                val gCount = if (artistKey.isNotBlank()) groupArtistCounts[artistKey] ?: 0 else 0
                val tCount = if (artistKey.isNotBlank()) totalArtistCounts[artistKey] ?: 0 else 0
                if (gCount >= MAX_ARTIST_PER_GROUP_10 || tCount >= MAX_ARTIST_PER_ZONE_40) {
                    continue
                }
                if (artistKey.isNotBlank()) {
                    groupArtistCounts[artistKey] = gCount + 1
                    totalArtistCounts[artistKey] = tCount + 1
                }
                val enrichedTrack = if (res.realArtist.isNotBlank() && MusicClassificationEngine.isGenericUploaderName(cand.track.artist)) {
                    cand.track.copy(artist = res.realArtist)
                } else {
                    cand.track
                }
                groupTracks += enrichedTrack
                selectedDetails += cand to res
                iter.remove()
            }
            if (groupTracks.isEmpty()) break
            groups += groupTracks
        }

        if (recordExposures && selectedDetails.isNotEmpty()) {
            exposureStore.recordExposures(
                selectedDetails.map { (c, res) -> c.track.bvid to canonicalSongKey(c, res.realArtist) },
                nowMs,
            )
        }

        return ZoneCurationReport(
            zone = zone,
            tracks = groups.flatten(),
            groups = groups,
            evaluatedCount = candidates.size,
            acceptedCount = selectedDetails.size,
            qualityRejectedCount = qualityRejected,
            classificationRejectedCount = classRejected,
            details = selectedDetails,
        )
    }

    /**
     * Pure non-overlapping partitioner for UI layer: NEVER mixes fallback tracks,
     * NEVER produces overlapping sliding windows when fewer than 40 tracks exist.
     */
    fun partitionNonOverlappingGroups(tracks: List<Track>, groupSize: Int = 10, maxGroups: Int = 4): List<List<Track>> {
        val unique = tracks.distinctBy { it.uniqueKey }
        if (unique.isEmpty()) return emptyList()
        return unique.take(groupSize * maxGroups).chunked(groupSize).take(maxGroups)
    }

    private fun deduplicateBestVersions(candidates: List<MusicCandidate>): List<MusicCandidate> {
        val byBvid = LinkedHashMap<String, MusicCandidate>()
        for (c in candidates) {
            val prev = byBvid[c.track.bvid]
            if (prev == null || versionPreferenceScore(c) > versionPreferenceScore(prev)) {
                byBvid[c.track.bvid] = c
            }
        }
        val byCanonical = LinkedHashMap<String, MusicCandidate>()
        for (c in byBvid.values) {
            val key = canonicalSongKey(c, classifier.extractRealArtist(c))
            val prev = byCanonical[key]
            if (prev == null || versionPreferenceScore(c) > versionPreferenceScore(prev)) {
                byCanonical[key] = c
            }
        }
        return byCanonical.values.toList()
    }

    private fun deduplicateBestVersionsWithResult(
        items: List<Pair<MusicCandidate, MusicClassificationResult>>,
    ): List<Pair<MusicCandidate, MusicClassificationResult>> {
        val byBvid = LinkedHashMap<String, Pair<MusicCandidate, MusicClassificationResult>>()
        for (pair in items) {
            val prev = byBvid[pair.first.track.bvid]
            if (prev == null || versionPreferenceScore(pair.first) > versionPreferenceScore(prev.first)) {
                byBvid[pair.first.track.bvid] = pair
            }
        }
        val byCanonical = LinkedHashMap<String, Pair<MusicCandidate, MusicClassificationResult>>()
        for (pair in byBvid.values) {
            val key = canonicalSongKey(pair.first, pair.second.realArtist)
            val prev = byCanonical[key]
            if (prev == null || versionPreferenceScore(pair.first) > versionPreferenceScore(prev.first)) {
                byCanonical[key] = pair
            }
        }
        return byCanonical.values.toList()
    }

    private fun applyArtistCapAndTake(
        candidates: List<MusicCandidate>,
        limit: Int,
        maxPerArtist: Int,
    ): List<Track> {
        val result = mutableListOf<Track>()
        val artistCounts = mutableMapOf<String, Int>()
        for (c in candidates) {
            if (result.size >= limit) break
            val artistKey = normalizeArtistKey(classifier.extractRealArtist(c))
            val count = if (artistKey.isNotBlank()) artistCounts[artistKey] ?: 0 else 0
            if (count >= maxPerArtist) continue
            if (artistKey.isNotBlank()) artistCounts[artistKey] = count + 1
            result += c.track
        }
        return result
    }

    private fun versionPreferenceScore(c: MusicCandidate): Double {
        var score = 0.0
        if (c.isOfficialToplist) score += 45.0
        if (OFFICIAL_MV_OR_AUDIO_REGEX.containsMatchIn(c.rawTitle)) score += 22.0
        if (c.track.qualityTags.any { it == "Hi-Res" || it == "Dolby" }) score += 10.0
        if (c.favoriteCount > 0L) score += ln(1.0 + c.favoriteCount.toDouble()) * 2.2
        if (c.likeCount > 0L) score += ln(1.0 + c.likeCount.toDouble()) * 1.5
        if (c.playCount > 0L) score += ln(1.0 + c.playCount.toDouble()) * 1.0
        return score
    }

    private fun computeBaseQualityScore(c: MusicCandidate): Double {
        val views = c.playCount.coerceAtLeast(1L).toDouble()
        val viewScore = (ln(1.0 + views) / 16.0).coerceIn(0.0, 1.0)
        val favRate = if (c.favoriteCount > 0L) (c.favoriteCount.toDouble() / views).coerceIn(0.0, 0.25) / 0.25 else 0.35
        val likeRate = if (c.likeCount > 0L) (c.likeCount.toDouble() / views).coerceIn(0.0, 0.25) / 0.25 else 0.35
        val officialBonus = if (c.isOfficialToplist || OFFICIAL_MV_OR_AUDIO_REGEX.containsMatchIn(c.rawTitle)) 0.15 else 0.0
        return (viewScore * 0.35 + favRate * 0.30 + likeRate * 0.20 + officialBonus).coerceIn(0.0, 1.0)
    }

    private fun computeDailyHotScore(c: MusicCandidate, nowSec: Long): Double {
        val rankBonus = if (c.isOfficialToplist && c.officialRank > 0) {
            ((60 - c.officialRank).coerceAtLeast(1) / 60.0) * 0.45
        } else 0.0
        val heatSignal = maxOf(c.officialHeat, c.playCount).coerceAtLeast(1L).toDouble()
        val heatNorm = (ln(1.0 + heatSignal) / 17.5).coerceIn(0.0, 1.0)
        val views = c.playCount.coerceAtLeast(1L).toDouble()
        val likeRate = if (c.likeCount > 0L) (c.likeCount.toDouble() / views).coerceIn(0.0, 0.20) / 0.20 else 0.30
        val favRate = if (c.favoriteCount > 0L) (c.favoriteCount.toDouble() / views).coerceIn(0.0, 0.20) / 0.20 else 0.30
        val recencyBonus = if (c.publishTimeSec > 0L) {
            val ageDays = ((nowSec - c.publishTimeSec).coerceAtLeast(0L) / 86_400.0)
            (1.0 / (1.0 + ageDays / 45.0)) * 0.18
        } else 0.08
        return rankBonus + heatNorm * 0.32 + likeRate * 0.12 + favRate * 0.13 + recencyBonus
    }

    private fun computeTopFavQualityScore(c: MusicCandidate, tasteProfile: UserMusicTasteProfile): Double {
        val views = c.playCount.coerceAtLeast(1000L).toDouble()
        val favLog = (ln(1.0 + c.favoriteCount.toDouble()) / 13.0).coerceIn(0.0, 1.0)
        val likeLog = (ln(1.0 + c.likeCount.toDouble()) / 13.5).coerceIn(0.0, 1.0)
        val coinLog = (ln(1.0 + c.coinCount.toDouble()) / 12.0).coerceIn(0.0, 1.0)
        val favRate = (c.favoriteCount.toDouble() / views).coerceIn(0.0, 0.18) / 0.18
        val likeRate = (c.likeCount.toDouble() / views).coerceIn(0.0, 0.18) / 0.18
        // Deliberately keep raw view weight small (0.08) so high-bookmark, high-praise gems outrank clickbait!
        val viewLog = (ln(1.0 + views) / 17.0).coerceIn(0.0, 1.0)
        val artistKey = normalizeArtistKey(classifier.extractRealArtist(c))
        val gentleTasteBonus = if ((tasteProfile.artistWeights[artistKey] ?: 0.0) > 0.0) 0.06 else 0.0
        return favLog * 0.28 + favRate * 0.24 + likeLog * 0.18 + likeRate * 0.12 + coinLog * 0.10 + viewLog * 0.08 + gentleTasteBonus
    }

    companion object {
        const val MIN_DAILY_HOT_PLAY_COUNT = 20_000L
        const val MAX_ARTIST_PER_GROUP_10 = 2
        const val MAX_ARTIST_PER_ZONE_40 = 4
        const val RECENT_EXPOSURE_WINDOW_MS = 24L * 3_600_000L

        private val OFFICIAL_MV_OR_AUDIO_REGEX = Regex(
            """(official\s*(music\s*video|mv|audio)|官方mv|官方音源|唱片|vevo|完整版|hi-?res|无损)""",
            RegexOption.IGNORE_CASE,
        )

        fun canonicalSongKey(candidate: MusicCandidate, realArtist: String): String {
            val cleaned = candidate.cleanedTitle.ifBlank { TitleCleaner.clean(candidate.rawTitle).title }
            val normTitle = cleaned
                .lowercase(Locale.ROOT)
                .replace(Regex("""[【\[（(《「『][^】\]）)》」』]*[】\]）)》」』]"""), "")
                .replace(Regex("""[^\p{L}\p{N}]"""), "")
            val normArtist = normalizeArtistKey(realArtist)
            return if (normTitle.length >= 2) "$normTitle::$normArtist" else candidate.track.bvid
        }

        fun normalizeArtistKey(artist: String): String {
            return artist.lowercase(Locale.ROOT).replace(Regex("""[^\p{L}\p{N}]"""), "")
        }

        fun currentDayKey(): String {
            return SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        }

        /**
         * Curated high-precision search query pools per zone (cycled across pages on refresh).
         */
        fun queriesForZone(zone: MusicZone): List<String> = when (zone) {
            MusicZone.JAPANESE -> listOf(
                "J-POP 单曲 Official MV",
                "日语歌曲 完整版 无损",
                "动漫 OP ED 单曲 完整版",
                "日系摇滚 单曲 现场",
                "YOASOBI 米津玄师 Aimer 藤井风 单曲",
                "日本流行音乐 单曲 Hi-Res",
            )
            MusicZone.ENGLISH -> listOf(
                "欧美流行 英文歌 Official MV",
                "英文歌曲 完整版 无损 欧美",
                "Billboard 欧美热单 MV",
                "欧美摇滚 R&B 英文单曲 现场",
                "Taylor Swift Adele Weeknd Coldplay MV",
                "欧美金曲 英文歌 Hi-Res",
            )
            MusicZone.CHINESE -> listOf(
                "华语流行 单曲 官方MV",
                "国语经典 华语金曲 无损",
                "粤语经典 港乐 单曲 现场",
                "华语R&B 华语独立音乐 单曲",
                "周杰伦 林俊杰 陈奕迅 邓紫棋 现场",
                "华语现场 Live 完整版 无损",
            )
            MusicZone.INSTRUMENTAL -> listOf(
                "纯音乐 钢琴独奏 无人声",
                "指弹吉他 纯音乐 器乐演奏",
                "古典音乐 交响乐 纯音 完整版",
                "轻音乐 治愈 纯音乐 无人声",
                "纯音乐 OST 原声 器乐 无人声",
                "氛围音乐 无歌词 纯音乐",
            )
        }
    }
}
