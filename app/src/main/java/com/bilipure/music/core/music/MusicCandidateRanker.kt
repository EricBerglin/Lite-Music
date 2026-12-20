package com.bilipure.music.core.music

import com.bilipure.music.domain.model.Track
import java.util.Locale
import kotlin.math.ln
import kotlin.random.Random

/**
 * Unified scoring and diversity-aware ranker for P0 Heartbeat Mode and P1 Daily 24.
 * Ensures personal taste drives rankings (with hotness kept secondary in Heartbeat)
 * and prevents adjacent duplicate artists.
 */
class MusicCandidateRanker(
    private val classifier: MusicClassificationEngine = MusicClassificationEngine(),
    private val qualityFilter: MusicQualityFilter = MusicQualityFilter(classifier),
    private val similarityEngine: MusicSimilarityEngine = MusicSimilarityEngine(classifier, qualityFilter),
) {

    /**
     * P0 Heartbeat Mode composite score (0.0..1.0):
     * - 45% Full Red-Heart profile preference match (artist + language + genre + mood + version)
     * - 25% Artist / genre / musical feature similarity (incl. AI semantic match bonus)
     * - 15% Daily listening behavior feedback (time-decayed positive/negative signals)
     * - 10% Recent Red-Heart taste shift match
     * -  5% High-match exploration + mild hotness/quality tie-breaker
     */
    fun scoreForHeartbeat(
        candidate: MusicCandidate,
        profile: MusicTasteSnapshot,
        behavior: BehaviorFeedbackSummary,
        fromDeepSeek: Boolean = false,
        fromRelatedToHeart: Boolean = false,
        rng: Random = Random.Default,
    ): Double {
        val id = qualityFilter.identify(candidate)
        if (id.canonicalSongKey in behavior.repeatedlySkippedCanonicals) {
            return -1.0 // Hard suppress repeatedly skipped songs
        }

        val text = "${candidate.rawTitle} ${candidate.tags.joinToString(" ")}"
        val zone = MusicClassificationEngine.detectKnownArtistZone(id.realArtist)
            ?: classifier.classifyBestZone(candidate).zone

        // 1. Red-Heart overall profile match (45%)
        val totalArtistW = profile.artistWeights.values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
        val artistHit = profile.artistWeights.entries.firstOrNull {
            HomeMusicRecommendationEngine.normalizeArtistKey(it.key) == id.artistKey && id.artistKey.isNotBlank()
        }?.value ?: 0.0
        val artistNorm = (artistHit / totalArtistW).coerceIn(0.0, 1.0)

        val totalLangW = profile.languageWeights.values.sum().coerceAtLeast(1.0)
        val langNorm = if (zone != null) ((profile.languageWeights[zone] ?: 0.0) / totalLangW).coerceIn(0.0, 1.0) else 0.25

        val candGenres = MusicTasteProfileManager.extractGenreCues(text)
        val topGenres = profile.topGenres(6).toSet()
        val genreOverlap = if (candGenres.isNotEmpty() && topGenres.isNotEmpty()) {
            candGenres.count { it in topGenres }.toDouble() / candGenres.size.toDouble()
        } else 0.0

        val candMoods = MusicTasteProfileManager.extractMoodCues(text)
        val topMoods = profile.topMoods(4).toSet()
        val moodOverlap = if (candMoods.isNotEmpty() && topMoods.isNotEmpty()) {
            candMoods.count { it in topMoods }.toDouble() / candMoods.size.toDouble()
        } else 0.0

        val verBonus = if (id.versionType in profile.preferredVersions()) 0.15 else 0.0
        val candVec = similarityEngine.vectorize(candidate)
        val clusterCosine = similarityEngine.maxSimilarityToCentroids(candVec, profile.tasteCentroids)
        val artistAssoc = similarityEngine.artistAssociationScore(id.realArtist, profile.topArtists(12))

        val explicitProfileMatch = (artistNorm * 0.36 + artistAssoc * 0.14 + langNorm * 0.26 + genreOverlap * 0.14 + moodOverlap * 0.10 + verBonus).coerceIn(0.0, 1.0)
        val profileMatch = if (profile.tasteCentroids.isNotEmpty()) {
            (explicitProfileMatch * 0.62 + clusterCosine * 0.38).coerceIn(0.0, 1.0)
        } else {
            explicitProfileMatch
        }

        // 2. Artist / genre / musical feature vector similarity (25%)
        val similarity = (
            (if (fromDeepSeek) 0.45 else 0.0) +
                (if (fromRelatedToHeart) 0.32 else 0.0) +
                clusterCosine * 0.40 +
                artistAssoc * 0.25 +
                genreOverlap * 0.14 +
                moodOverlap * 0.10
            ).coerceIn(0.0, 1.0)

        // 3. Daily listening behavior feedback (15%)
        val rawTrackBeh = behavior.trackScores[id.canonicalSongKey] ?: 0.0
        val rawArtistBeh = behavior.artistScores[id.artistKey] ?: 0.0
        val behCombined = rawTrackBeh + rawArtistBeh * 0.6
        val behaviorNorm = ((behCombined + 20.0) / 50.0).coerceIn(0.0, 1.0)

        // 4. Recent Red-Heart preference shift (10%)
        val recentArtistHit = profile.recentArtistWeights.entries.firstOrNull {
            HomeMusicRecommendationEngine.normalizeArtistKey(it.key) == id.artistKey && id.artistKey.isNotBlank()
        }?.value ?: 0.0
        val recentLangTotal = profile.recentLanguageWeights.values.sum().coerceAtLeast(1.0)
        val recentLangNorm = if (zone != null) ((profile.recentLanguageWeights[zone] ?: 0.0) / recentLangTotal).coerceIn(0.0, 1.0) else 0.2
        val recentVecCosine = profile.recentTasteVector?.let { candVec.cosineSimilarity(it) } ?: recentLangNorm
        val recentMatch = ((if (recentArtistHit > 0.0) 0.55 else 0.0) + recentVecCosine * 0.45).coerceIn(0.0, 1.0)

        // 5. High-match exploration + quality/hotness auxiliary (5%)
        val qualityAux = qualityFilter.computeQualityAndVersionScore(candidate, profile.preferredVersions())
        val hotAux = (ln(1.0 + candidate.playCount.coerceAtLeast(1L).toDouble()) / 18.0).coerceIn(0.0, 1.0)
        val exploreScore = (qualityAux * 0.65 + hotAux * 0.20 + rng.nextDouble(0.0, 0.15)).coerceIn(0.0, 1.0)

        return profileMatch * 0.45 +
            similarity * 0.25 +
            behaviorNorm * 0.15 +
            recentMatch.coerceIn(0.0, 1.0) * 0.10 +
            exploreScore * 0.05
    }

    /**
     * P1 Daily 24 composite score (0.0..1.0):
     * - 35% Personal music taste match
     * - 20% Song quality & version reliability
     * - 15% Real hotness (official rank / heat / play / engagement)
     * - 15% Recent listening behavior & recent Red-Heart preference
     * - 10% Content freshness
     * -  5% Exploration value
     */
    fun scoreForDaily24(
        candidate: MusicCandidate,
        profile: MusicTasteSnapshot,
        behavior: BehaviorFeedbackSummary,
        nowSec: Long = System.currentTimeMillis() / 1000L,
        rng: Random = Random.Default,
    ): Double {
        val id = qualityFilter.identify(candidate)
        if (id.canonicalSongKey in behavior.repeatedlySkippedCanonicals) return -1.0

        val text = "${candidate.rawTitle} ${candidate.tags.joinToString(" ")}"
        val zone = MusicClassificationEngine.detectKnownArtistZone(id.realArtist)
            ?: classifier.classifyBestZone(candidate).zone

        // 1. Personal music preference match (35%) — combines explicit weights + multi-cluster vector cosine + artist association
        val candVec = similarityEngine.vectorize(candidate)
        val tasteMatch = if (profile.isEmpty) {
            0.50
        } else {
            val maxA = profile.artistWeights.values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
            val aHit = profile.artistWeights.entries.firstOrNull {
                HomeMusicRecommendationEngine.normalizeArtistKey(it.key) == id.artistKey && id.artistKey.isNotBlank()
            }?.value ?: 0.0
            val totalL = profile.languageWeights.values.sum().coerceAtLeast(1.0)
            val lHit = if (zone != null) ((profile.languageWeights[zone] ?: 0.0) / totalL) else 0.25
            val gHits = MusicTasteProfileManager.extractGenreCues(text).count { it in profile.topGenres(6) }
            val gNorm = if (gHits > 0) 0.85 else 0.15
            val artistAssoc = similarityEngine.artistAssociationScore(id.realArtist, profile.topArtists(10))
            val clusterCosine = similarityEngine.maxSimilarityToCentroids(candVec, profile.tasteCentroids)
            val explicitScore = ((aHit / maxA).coerceIn(0.0, 1.0) * 0.35 + artistAssoc * 0.15 + lHit.coerceIn(0.0, 1.0) * 0.32 + gNorm * 0.18).coerceIn(0.0, 1.0)
            if (profile.tasteCentroids.isNotEmpty()) {
                (explicitScore * 0.65 + clusterCosine * 0.35).coerceIn(0.0, 1.0)
            } else {
                explicitScore
            }
        }

        // 2. Quality & version reliability (20%)
        val qualityScore = qualityFilter.computeQualityAndVersionScore(candidate, profile.preferredVersions())

        // 3. Real hotness (15%)
        val rankBonus = if (candidate.isOfficialToplist && candidate.officialRank > 0) {
            ((50 - candidate.officialRank).coerceAtLeast(1) / 50.0) * 0.55
        } else 0.0
        val heatNorm = (ln(1.0 + maxOf(candidate.officialHeat, candidate.playCount).coerceAtLeast(1L).toDouble()) / 17.5).coerceIn(0.0, 1.0)
        val hotScore = (rankBonus + heatNorm * 0.45).coerceIn(0.0, 1.0)

        // 4. Recent listening preference (15%)
        val recentArtistHit = profile.recentArtistWeights.entries.firstOrNull {
            HomeMusicRecommendationEngine.normalizeArtistKey(it.key) == id.artistKey && id.artistKey.isNotBlank()
        }?.value ?: 0.0
        val artistBeh = behavior.artistScores[id.artistKey] ?: 0.0
        val recentVecCosine = profile.recentTasteVector?.let { candVec.cosineSimilarity(it) } ?: 0.2
        val recentScore = (
            (if (recentArtistHit > 0.0) 0.40 else 0.10) +
                recentVecCosine * 0.30 +
                ((artistBeh + 10.0) / 35.0).coerceIn(0.0, 0.30)
            ).coerceIn(0.0, 1.0)

        // 5. Freshness (10%)
        val freshness = if (candidate.publishTimeSec > 0L) {
            val ageDays = ((nowSec - candidate.publishTimeSec).coerceAtLeast(0L) / 86_400.0)
            (1.0 / (1.0 + ageDays / 40.0)).coerceIn(0.0, 1.0)
        } else 0.35

        // 6. Exploration value (5%)
        val explore = rng.nextDouble(0.3, 1.0)

        return tasteMatch * 0.35 +
            qualityScore * 0.20 +
            hotScore * 0.15 +
            recentScore * 0.15 +
            freshness * 0.10 +
            explore * 0.05
    }

    /**
     * Arranges tracks to avoid adjacent identical artists and enforce [maxPerArtist].
     */
    fun arrangeWithArtistSpacing(
        tracks: List<Track>,
        limit: Int,
        maxPerArtist: Int = 2,
    ): List<Track> {
        val remaining = tracks.toMutableList()
        val out = mutableListOf<Track>()
        val artistCounts = mutableMapOf<String, Int>()
        var lastArtistKey = ""

        while (out.size < limit && remaining.isNotEmpty()) {
            // Prefer first eligible track whose artist != lastArtistKey
            var pickIdx = remaining.indexOfFirst { t ->
                val ak = HomeMusicRecommendationEngine.normalizeArtistKey(classifier.extractRealArtist(MusicCandidate(track = t)))
                val countOk = ak.isBlank() || (artistCounts[ak] ?: 0) < maxPerArtist
                countOk && (ak.isBlank() || ak != lastArtistKey)
            }
            if (pickIdx < 0) {
                // Fallback: allow adjacent if strictly needed, still respecting maxPerArtist
                pickIdx = remaining.indexOfFirst { t ->
                    val ak = HomeMusicRecommendationEngine.normalizeArtistKey(classifier.extractRealArtist(MusicCandidate(track = t)))
                    ak.isBlank() || (artistCounts[ak] ?: 0) < maxPerArtist
                }
            }
            if (pickIdx < 0) break
            val chosen = remaining.removeAt(pickIdx)
            val ak = HomeMusicRecommendationEngine.normalizeArtistKey(classifier.extractRealArtist(MusicCandidate(track = chosen)))
            if (ak.isNotBlank()) {
                artistCounts[ak] = (artistCounts[ak] ?: 0) + 1
                lastArtistKey = ak
            }
            out += chosen
        }
        return out
    }
}
