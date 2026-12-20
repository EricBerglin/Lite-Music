package com.bilipure.music.core.music

import com.bilipure.music.core.storage.BiliPureDatabase
import com.bilipure.music.core.storage.MusicBehaviorRow
import com.bilipure.music.domain.model.Track
import kotlin.math.exp

enum class MusicBehaviorType(val id: String, val score: Double) {
    ADD_RED_HEART("add_heart", +20.0),
    MANUAL_REPEAT_ONE("repeat_one", +12.0),
    MANUAL_REPLAY("manual_replay", +10.0),
    ADD_TO_PLAYLIST("add_playlist", +8.0),
    MANUAL_DOWNLOAD("download", +8.0),
    COMPLETE_PLAY("complete_play", +6.0),
    SEARCH_AND_PLAY("search_play", +5.0),
    PLAY_OVER_80_PCT("play_80pct", +4.0),
    EARLY_SKIP_UNDER_10S("early_skip", -5.0),
    REPEATED_SKIP("repeated_skip", -10.0),
    REMOVE_RED_HEART("remove_heart", -12.0),
}

enum class SkipInterruptReason {
    USER_MANUAL_SKIP,
    NETWORK_ERROR,
    PLAYBACK_FAILURE,
    AUTO_NEXT,
    SLEEP_TIMER_END,
    AUDIO_BECOMING_NOISY_OR_HEADSET,
    SYSTEM_INTERRUPT,
    USER_SEEK,
}

interface MusicBehaviorStore {
    fun insert(bvid: String, canonicalKey: String, artistKey: String, behaviorType: String, delta: Double, createdAtMs: Long)
    fun loadRecent(cutoffMs: Long, limit: Int = 3000): List<MusicBehaviorRow>
    fun pruneOlderThan(cutoffMs: Long)
}

class InMemoryMusicBehaviorStore : MusicBehaviorStore {
    private val lock = Any()
    private val rows = mutableListOf<MusicBehaviorRow>()

    override fun insert(bvid: String, canonicalKey: String, artistKey: String, behaviorType: String, delta: Double, createdAtMs: Long) {
        synchronized(lock) {
            rows.add(0, MusicBehaviorRow(bvid, canonicalKey, artistKey, behaviorType, delta, createdAtMs))
        }
    }

    override fun loadRecent(cutoffMs: Long, limit: Int): List<MusicBehaviorRow> = synchronized(lock) {
        rows.filter { it.createdAtMs >= cutoffMs }.take(limit)
    }

    override fun pruneOlderThan(cutoffMs: Long) {
        synchronized(lock) { rows.removeAll { it.createdAtMs < cutoffMs } }
    }
}

class SqliteMusicBehaviorStore(private val db: BiliPureDatabase) : MusicBehaviorStore {
    override fun insert(bvid: String, canonicalKey: String, artistKey: String, behaviorType: String, delta: Double, createdAtMs: Long) {
        db.insertMusicBehaviorEvent(bvid, canonicalKey, artistKey, behaviorType, delta, createdAtMs)
    }

    override fun loadRecent(cutoffMs: Long, limit: Int): List<MusicBehaviorRow> =
        db.loadRecentMusicBehaviorEvents(cutoffMs, limit)

    override fun pruneOlderThan(cutoffMs: Long) = db.pruneOldMusicBehaviorEvents(cutoffMs)
}

data class BehaviorFeedbackSummary(
    val trackScores: Map<String, Double> = emptyMap(),      // canonicalKey -> time-decayed score
    val artistScores: Map<String, Double> = emptyMap(),     // artistKey -> time-decayed score
    val highEngagementBvids: Set<String> = emptySet(),      // complete / repeat / heart / playlist
    val repeatedlySkippedCanonicals: Set<String> = emptySet(),
)

/**
 * Self-learning listening behavior tracker with:
 * - False-positive exclusion (network errors, playback failures, auto-next, sleep timer, headset disconnect, seeks)
 * - Same-session per-play deduplication (prevents double counting Play >80% + Complete Play or duplicate events)
 * - Exponential time decay (half-life ~21 days) so recommendations follow evolving taste.
 */
class MusicBehaviorTracker(
    private val qualityFilter: MusicQualityFilter = MusicQualityFilter(),
    private val store: MusicBehaviorStore = InMemoryMusicBehaviorStore(),
) {
    private val lock = Any()
    // Tracks which behavior types have already been recorded for the active playback session ID
    private var activeSessionKey: String = ""
    private val recordedInSession = mutableSetOf<MusicBehaviorType>()
    private val consecutiveSkipCounts = mutableMapOf<String, Int>()
    private var cachedSummary: BehaviorFeedbackSummary? = null
    private var cachedSummaryAtMs: Long = 0L

    fun onPlaybackSessionStarted(sessionKey: String) {
        synchronized(lock) {
            if (activeSessionKey != sessionKey) {
                activeSessionKey = sessionKey
                recordedInSession.clear()
            }
        }
    }

    fun recordBehavior(
        track: Track,
        behavior: MusicBehaviorType,
        reason: SkipInterruptReason = SkipInterruptReason.USER_MANUAL_SKIP,
        sessionKey: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        // Guard against false-positive negative signals from non-user interruptions!
        if ((behavior == MusicBehaviorType.EARLY_SKIP_UNDER_10S || behavior == MusicBehaviorType.REPEATED_SKIP) &&
            reason != SkipInterruptReason.USER_MANUAL_SKIP
        ) {
            return false
        }

        val id = qualityFilter.identify(MusicCandidate(track = track))
        val effectiveBehavior: MusicBehaviorType

        synchronized(lock) {
            if (sessionKey.isNotBlank()) {
                if (activeSessionKey != sessionKey) {
                    activeSessionKey = sessionKey
                    recordedInSession.clear()
                }
                // Deduplicate same-play similar behaviors
                if (behavior in recordedInSession) return false
                // If COMPLETE_PLAY is recorded after PLAY_OVER_80_PCT in same play, only add incremental delta (+2)
                recordedInSession += behavior
            }

            effectiveBehavior = if (behavior == MusicBehaviorType.EARLY_SKIP_UNDER_10S) {
                val skips = (consecutiveSkipCounts[id.canonicalSongKey] ?: 0) + 1
                consecutiveSkipCounts[id.canonicalSongKey] = skips
                if (skips >= 2) MusicBehaviorType.REPEATED_SKIP else MusicBehaviorType.EARLY_SKIP_UNDER_10S
            } else {
                if (behavior.score > 0) consecutiveSkipCounts.remove(id.canonicalSongKey)
                behavior
            }
            cachedSummary = null
        }

        val delta = if (effectiveBehavior == MusicBehaviorType.COMPLETE_PLAY &&
            synchronized(lock) { MusicBehaviorType.PLAY_OVER_80_PCT in recordedInSession }
        ) {
            MusicBehaviorType.COMPLETE_PLAY.score - MusicBehaviorType.PLAY_OVER_80_PCT.score
        } else {
            effectiveBehavior.score
        }

        runCatching {
            store.insert(
                bvid = track.bvid,
                canonicalKey = id.canonicalSongKey,
                artistKey = id.artistKey,
                behaviorType = effectiveBehavior.id,
                delta = delta,
                createdAtMs = nowMs,
            )
        }
        return true
    }

    fun buildSummary(nowMs: Long = System.currentTimeMillis()): BehaviorFeedbackSummary {
        synchronized(lock) {
            val cached = cachedSummary
            if (cached != null && kotlin.math.abs(nowMs - cachedSummaryAtMs) < 300_000L) {
                return cached
            }
        }
        val cutoff = nowMs - RETENTION_MS
        val rows = runCatching { store.loadRecent(cutoff, limit = 3000) }.getOrDefault(emptyList())
        val trackScores = mutableMapOf<String, Double>()
        val artistScores = mutableMapOf<String, Double>()
        val highEngagement = linkedSetOf<String>()
        val skipCounts = mutableMapOf<String, Int>()

        for (r in rows) {
            val ageDays = ((nowMs - r.createdAtMs).coerceAtLeast(0L)) / 86_400_000.0
            val decay = exp(-LN_2 * ageDays / HALF_LIFE_DAYS)
            val weighted = r.delta * decay

            if (r.canonicalKey.isNotBlank()) {
                trackScores[r.canonicalKey] = (trackScores[r.canonicalKey] ?: 0.0) + weighted
            }
            if (r.artistKey.isNotBlank()) {
                artistScores[r.artistKey] = (artistScores[r.artistKey] ?: 0.0) + weighted * 0.65
            }
            if (r.behaviorType == MusicBehaviorType.ADD_RED_HEART.id ||
                r.behaviorType == MusicBehaviorType.MANUAL_REPEAT_ONE.id ||
                r.behaviorType == MusicBehaviorType.MANUAL_REPLAY.id ||
                r.behaviorType == MusicBehaviorType.COMPLETE_PLAY.id
            ) {
                highEngagement += r.bvid
            }
            if (r.behaviorType == MusicBehaviorType.REPEATED_SKIP.id ||
                r.behaviorType == MusicBehaviorType.EARLY_SKIP_UNDER_10S.id
            ) {
                skipCounts[r.canonicalKey] = (skipCounts[r.canonicalKey] ?: 0) + 1
            }
        }

        val repeatedSkips = skipCounts.filterValues { it >= 2 }.keys
        val summary = BehaviorFeedbackSummary(
            trackScores = trackScores,
            artistScores = artistScores,
            highEngagementBvids = highEngagement,
            repeatedlySkippedCanonicals = repeatedSkips,
        )
        synchronized(lock) {
            cachedSummary = summary
            cachedSummaryAtMs = nowMs
        }
        return summary
    }

    companion object {
        private const val LN_2 = 0.6931471805599453
        private const val HALF_LIFE_DAYS = 21.0
        private const val RETENTION_MS = 90L * 86_400_000L
    }
}
