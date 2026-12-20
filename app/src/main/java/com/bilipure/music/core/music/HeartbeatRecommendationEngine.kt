package com.bilipure.music.core.music

import com.bilipure.music.domain.model.Track
import kotlin.random.Random

/**
 * P0 Heartbeat Mode Recommendation Engine:
 * - Analyzes the user's ENTIRE Red-Heart playlist into a persistent [MusicTasteSnapshot]
 * - Uses stratified sampling (35/25/20/10/10) instead of pure random 22-track sampling
 * - Multi-channel candidate recall + strict quality filtering + multi-layer song dedup
 * - Scores via [MusicCandidateRanker.scoreForHeartbeat] (45/25/15/10/5)
 * - Uses favorites as taste signals only. Never mixes them into discovery playback.
 */
class HeartbeatRecommendationEngine(
    val classifier: MusicClassificationEngine = MusicClassificationEngine(),
    val qualityFilter: MusicQualityFilter = MusicQualityFilter(classifier),
    val similarityEngine: MusicSimilarityEngine = MusicSimilarityEngine(classifier, qualityFilter),
    val tasteProfileManager: MusicTasteProfileManager = MusicTasteProfileManager(classifier, qualityFilter, similarityEngine = similarityEngine),
    val behaviorTracker: MusicBehaviorTracker = MusicBehaviorTracker(qualityFilter),
    val ranker: MusicCandidateRanker = MusicCandidateRanker(classifier, qualityFilter, similarityEngine),
) {

    data class HeartbeatRecallPlan(
        val snapshot: MusicTasteSnapshot,
        val behaviorSummary: BehaviorFeedbackSummary,
        val stratifiedPromptSample: List<Track>,
        val relatedSeedTracks: List<Track>,
        val searchQueries: List<String>,
    )

    /**
     * Builds the full local taste profile and stratified recall plan before making network/AI calls.
     */
    fun prepareRecallPlan(
        redHeartTracks: List<Track>,
        currentTrack: Track? = null,
        seed: Long = System.currentTimeMillis() / 300_000L,
    ): HeartbeatRecallPlan {
        val snapshot = tasteProfileManager.rebuildFromRedHeartPlaylist(redHeartTracks)
        val behavior = behaviorTracker.buildSummary()

        val promptSample = tasteProfileManager.buildStratifiedHeartSample(
            redHeartTracks = redHeartTracks,
            snapshot = snapshot,
            highEngagementBvids = behavior.highEngagementBvids,
            sampleSize = 20,
            seed = seed,
        )

        // Stratified seeds for Bilibili related-track recall (up to 6 diverse seeds instead of random 3!)
        val relatedSeeds = buildList {
            if (currentTrack != null && currentTrack.bvid.isNotBlank()) add(currentTrack)
            addAll(promptSample.take(6))
        }.distinctBy { it.bvid }.take(6)

        // Multi-channel local search queries (crisp 1-word Bilibili-friendly queries — Bilibili search uses strict AND!)
        val queries = buildList {
            snapshot.topArtists(3).forEach { artist ->
                if (artist.isNotBlank()) add(artist)
            }
            similarityEngine.findAssociatedArtists(snapshot.topArtists(5), limit = 3).forEach { assoc ->
                if (assoc.isNotBlank()) add(assoc)
            }
            snapshot.recentArtistWeights.entries
                .sortedByDescending { it.value }
                .map { it.key }
                .firstOrNull { it.isNotBlank() && it !in snapshot.topArtists(3) }
                ?.let { add(it) }

            val topLang = snapshot.topLanguages(1).firstOrNull()
            if (topLang != null) {
                addAll(DynamicZoneQueryGenerator.buildQueryDeck(topLang, snapshot, similarityEngine).take(2))
            }
        }.distinct().take(6)

        return HeartbeatRecallPlan(
            snapshot = snapshot,
            behaviorSummary = behavior,
            stratifiedPromptSample = promptSample,
            relatedSeedTracks = relatedSeeds,
            searchQueries = queries,
        )
    }

    /**
     * Filters, deduplicates (by BV + canonical title + real artist), scores, and ranks
     * multi-channel Heartbeat candidates. NEVER mixes unrelated random hot tracks when pool is small!
     */
    fun rankNewRecommendations(
        plan: HeartbeatRecallPlan,
        aiCandidates: List<MusicCandidate>,
        relatedCandidates: List<MusicCandidate>,
        searchCandidates: List<MusicCandidate>,
        excludeBvids: Set<String> = emptySet(),
        excludeCanonicalKeys: Set<String> = emptySet(),
        excludeNormalizedTitles: Set<String> = emptySet(),
        desiredCount: Int = 10,
        seed: Long = System.currentTimeMillis() / 60_000L,
    ): List<Track> {
        val preferredVersions = plan.snapshot.preferredVersions()
        val blockedBvids = excludeBvids + plan.snapshot.heartBvids
        val blockedCanonicals = excludeCanonicalKeys + plan.snapshot.heartCanonicalKeys
        // Also extract normalized titles from heartCanonicalKeys ("title::artist") so re-uploads of an already-favorited
        // song by a different uploader/artist name NEVER sneak into the "new discovery" slots!
        val blockedTitles = buildSet {
            addAll(excludeNormalizedTitles)
            plan.snapshot.heartCanonicalKeys.forEach { ck ->
                val titlePart = ck.substringBefore("::")
                if (titlePart.length >= 2) add(titlePart)
            }
        }

        val aiBvids = aiCandidates.map { it.track.bvid }.toSet()
        val relatedBvids = relatedCandidates.map { it.track.bvid }.toSet()

        val combined = qualityFilter.deduplicateBestVersions(
            candidates = (aiCandidates + relatedCandidates + searchCandidates).filter { c ->
                c.track.bvid !in blockedBvids &&
                    qualityFilter.isQualifiedSingle(c, allowLongClassical = true)
            },
            preferredVersions = preferredVersions,
        ).filter { c ->
            val id = qualityFilter.identify(c)
            id.canonicalSongKey !in blockedCanonicals &&
                (id.canonicalTitle.length < 2 || id.canonicalTitle !in blockedTitles)
        }

        if (combined.isEmpty()) return emptyList()

        val rng = Random(seed)
        val scored = combined.map { c ->
            val score = ranker.scoreForHeartbeat(
                candidate = c,
                profile = plan.snapshot,
                behavior = plan.behaviorSummary,
                fromDeepSeek = c.track.bvid in aiBvids,
                fromRelatedToHeart = c.track.bvid in relatedBvids,
                rng = rng,
            )
            c to score
        }
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }
            .map { it.first.track }

        return ranker.arrangeWithArtistSpacing(scored, limit = desiredCount, maxPerArtist = 2)
    }

    // Recheck the live library after asynchronous recall, including alternate uploads.
    fun discoveryQueue(newTracks: List<Track>, favorites: List<Track>, existing: List<Track>): List<Track> {
        if (newTracks.isEmpty()) return emptyList()
        val ids = HashSet<String>()
        val keys = HashSet<String>()
        val titles = HashSet<String>()
        for (track in favorites.asSequence() + existing.asSequence()) {
            ids += track.bvid
            val identity = qualityFilter.identify(MusicCandidate(track = track))
            keys += identity.canonicalSongKey
            if (identity.canonicalTitle.length >= 2) titles += identity.canonicalTitle
        }
        val fresh = newTracks.filter { track ->
            val identity = qualityFilter.identify(MusicCandidate(track = track))
            track.bvid.isNotBlank() && identity.canonicalTitle !in titles &&
                ids.add(track.bvid) && keys.add(identity.canonicalSongKey)
        }
        return ranker.arrangeWithArtistSpacing(fresh, limit = fresh.size)
    }
}
