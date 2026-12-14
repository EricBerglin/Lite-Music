package com.bilipure.music.roam

import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.storage.LibraryRepository
import com.bilipure.music.domain.model.RoamMode
import com.bilipure.music.domain.model.Track
import kotlin.random.Random

/**
 * Pure-local Roaming Radio engine inspired by BiliMusic's 漫游电台:
 * Uses Bilibili's related archives + local 3-gram title similarity + local taste weights
 * with 3 tunable discovery styles (SIMILAR / BALANCED / EXPLORE).
 */
class RoamEngine(
    private val api: BiliApiService,
    private val library: LibraryRepository,
) {
    suspend fun fetchNextRoamBatch(
        seedTrack: Track?,
        mode: RoamMode,
        excludeBvids: Set<String>,
        desiredCount: Int = 8,
    ): List<Track> {
        val candidates = mutableListOf<Track>()

        if (seedTrack != null) {
            candidates += api.getRelatedTracks(seedTrack.bvid)
        }
        // Supplement from history/favorites seeds or music recommendations for diversity
        if (candidates.size < desiredCount * 2 || mode == RoamMode.EXPLORE) {
            val extraSeed = (library.favorites.value + library.history.value)
                .filter { it.bvid !in excludeBvids }
                .shuffled()
                .firstOrNull()
            if (extraSeed != null && extraSeed.bvid != seedTrack?.bvid) {
                candidates += api.getRelatedTracks(extraSeed.bvid)
            }
            if (candidates.size < desiredCount * 2) {
                candidates += api.getMusicRecommendations()
            }
        }

        val tasteWeights = library.getTopTasteWeights()
        val seedGrams = seedTrack?.let { trigrams(it.cleanTitle.ifBlank { it.title }) }.orEmpty()

        val filtered = candidates
            .distinctBy { it.bvid }
            .filter { it.bvid !in excludeBvids }
            .filter { it.durationSec in 45..720 } // Prefer actual songs (45s - 12m) over long podcasts/vlogs

        val scored = filtered.map { track ->
            val simScore = if (seedGrams.isNotEmpty()) {
                jaccard(seedGrams, trigrams(track.cleanTitle.ifBlank { track.title }))
            } else {
                0.0
            }
            val artistBonus = if (seedTrack != null && track.artistMid > 0L && track.artistMid == seedTrack.artistMid) 0.5 else 0.0
            val tasteScore = LibraryRepository.extractTasteTokens(track)
                .sumOf { tasteWeights[it] ?: 0.0 }
                .coerceAtMost(25.0) / 25.0

            val jitter = Random.nextDouble(0.0, 0.25)
            val total = when (mode) {
                RoamMode.SIMILAR -> simScore * 2.2 + artistBonus * 1.6 + tasteScore * 1.3 + jitter * 0.4
                RoamMode.BALANCED -> simScore * 1.1 + artistBonus * 0.7 + tasteScore * 1.1 + jitter * 1.0
                RoamMode.EXPLORE -> (1.0 - simScore) * 0.8 + (1.0 - artistBonus) * 0.5 + tasteScore * 0.5 + jitter * 2.0
            }
            track to total
        }

        return scored
            .sortedByDescending { it.second }
            .map { it.first }
            .take(desiredCount)
    }

    private fun trigrams(text: String): Set<String> {
        val norm = text.lowercase().replace(Regex("\\s+"), "")
        if (norm.length < 3) return setOf(norm)
        val set = HashSet<String>()
        for (i in 0..norm.length - 3) {
            set += norm.substring(i, i + 3)
        }
        return set
    }

    private fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val inter = a.count { it in b }
        val union = a.size + b.size - inter
        return if (union == 0) 0.0 else inter.toDouble() / union.toDouble()
    }
}
