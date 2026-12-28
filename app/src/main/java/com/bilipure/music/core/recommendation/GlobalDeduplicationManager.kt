package com.bilipure.music.core.recommendation

import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.recommend.ContentSimilarity
import com.bilipure.music.core.recommend.ExposureRecord
import com.bilipure.music.core.recommend.RecContentType
import com.bilipure.music.core.recommend.RecommendationEngine
import com.bilipure.music.domain.model.BiliVideoItem
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Global cross-entry deduplication & anti-fatigue manager unifying:
 * - Home feed, 15-item horizontal swipe decks, landscape vertical switching,
 *   vertical Story feed, related videos, live cards, and AI rerank results.
 * - Platform-namespaced IDs (`ContentIdentity`)
 * - Atomic candidate reservation with timeout release (prevents concurrent double-dispatch)
 * - Permanent blocklist independent of 20k history pruning
 * - Live session dedup (same anchor same session never repeats; re-eligible on new broadcast)
 */
class GlobalDeduplicationManager(
    private val legacyEngine: RecommendationEngine,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    data class CooldownPolicy(
        val exposedDays: Int = 3,
        val watch10sDays: Int = 14,
        val watch50pDays: Int = 30,
        val completeDays: Int = 60,
    )

    // Atomic in-flight reservations: canonicalId -> reservedUntilMs
    private val reservations = ConcurrentHashMap<String, Long>()

    // Dispatched in current browsing session across ALL surfaces (Home / Landscape / Vertical / Deck)
    private val sessionDispatchedVideos = ConcurrentHashMap.newKeySet<String>()
    private val sessionDispatchedLiveSessions = ConcurrentHashMap.newKeySet<String>()
    private val sessionDispatchedLiveAnchors = ConcurrentHashMap<String, Long>()

    // Permanent blocklists (isolated from 20k exposure pruning!)
    private val blockedContentIds = ConcurrentHashMap.newKeySet<String>()
    private val blockedAuthorIds = ConcurrentHashMap.newKeySet<String>()
    private val blockedKeywords = ConcurrentHashMap.newKeySet<String>()

    // Cross-platform recent fingerprints (catches Bilibili <-> AcFun reposts while protecting series episodes)
    private val recentFingerprints = ArrayDeque<ContentSimilarity.ContentFingerprint>()
    private val fpLock = Any()

    companion object {
        private const val RESERVATION_TTL_MS = 12_000L
        private const val LIVE_SAME_ANCHOR_COOLDOWN_MS = 20L * 60L * 1000L
        private const val MAX_RECENT_FPS = 320
    }

    fun syncBlocklists(
        contentIds: Collection<String>,
        authorIds: Collection<String>,
        keywords: Collection<String>,
    ) {
        blockedContentIds.clear()
        blockedContentIds.addAll(contentIds.filter { it.isNotBlank() })
        blockedAuthorIds.clear()
        blockedAuthorIds.addAll(authorIds.filter { it.isNotBlank() })
        blockedKeywords.clear()
        blockedKeywords.addAll(keywords.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() })
    }

    fun addPermanentBlockedContent(canonicalId: String) {
        if (canonicalId.isNotBlank()) blockedContentIds.add(canonicalId)
    }

    fun removePermanentBlockedContent(canonicalId: String) {
        blockedContentIds.remove(canonicalId)
    }

    fun addPermanentBlockedAuthor(canonicalAuthorId: String) {
        if (canonicalAuthorId.isNotBlank()) blockedAuthorIds.add(canonicalAuthorId)
    }

    fun removePermanentBlockedAuthor(canonicalAuthorId: String) {
        blockedAuthorIds.remove(canonicalAuthorId)
    }

    fun addBlockedKeyword(keyword: String) {
        val clean = keyword.trim().lowercase(Locale.ROOT)
        if (clean.isNotBlank()) blockedKeywords.add(clean)
    }

    fun removeBlockedKeyword(keyword: String) {
        blockedKeywords.remove(keyword.trim().lowercase(Locale.ROOT))
    }

    fun getBlockedAuthors(): Set<String> = blockedAuthorIds.toSet()
    fun getBlockedKeywords(): Set<String> = blockedKeywords.toSet()
    fun getBlockedContents(): Set<String> = blockedContentIds.toSet()

    /** Atomically reserves a video candidate before dispatching so parallel loaders cannot pick it twice. */
    fun tryReserveVideo(video: BiliVideoItem, ttlMs: Long = RESERVATION_TTL_MS): Boolean {
        val cid = ContentIdentity.canonicalVideoId(video)
        val now = clockMs()
        var acquired = false
        reservations.compute(cid) { _, prevExpiry ->
            if (prevExpiry == null || prevExpiry <= now) {
                acquired = true
                now + ttlMs
            } else {
                prevExpiry
            }
        }
        return acquired
    }

    fun releaseReservation(canonicalId: String) {
        reservations.remove(canonicalId)
    }

    fun markVideoDispatched(video: BiliVideoItem) {
        val cid = ContentIdentity.canonicalVideoId(video)
        val raw = video.bvid.trim()
        sessionDispatchedVideos.add(cid)
        if (raw.isNotBlank()) sessionDispatchedVideos.add(raw)
        reservations.remove(cid)
        legacyEngine.markDispatchedInSession(
            RecContentType.VIDEO,
            raw.ifBlank { cid },
            ContentIdentity.secondaryVideoId(video),
        )
        addFingerprint(video)
    }

    fun markVideoExposed(video: BiliVideoItem, category: String = video.tname) {
        val cid = ContentIdentity.canonicalVideoId(video)
        markVideoDispatched(video)
        legacyEngine.recordGenuineExposure(
            type = RecContentType.VIDEO,
            contentId = video.bvid.ifBlank { cid },
            title = video.title,
            authorMid = video.authorMid,
            category = category,
            secondaryId = ContentIdentity.secondaryVideoId(video),
            coverUrl = video.coverUrl,
            durationSec = video.durationSec,
        )
    }

    fun isVideoBlocked(
        video: BiliVideoItem,
        cooldown: CooldownPolicy = CooldownPolicy(),
        extraExcludeKeywords: Set<String> = emptySet(),
        ignoreSessionDispatched: Boolean = false,
    ): Pair<Boolean, String> {
        val cid = ContentIdentity.canonicalVideoId(video)
        val raw = video.bvid.trim()
        val authorId = ContentIdentity.canonicalAuthorId(video)
        val now = clockMs()

        // 1. Permanent user blocklists (never pruned!)
        if (cid in blockedContentIds || (raw.isNotBlank() && raw in blockedContentIds)) {
            return true to "blocked_content"
        }
        if (authorId in blockedAuthorIds ||
            (video.authorMid > 0L && video.authorMid.toString() in blockedAuthorIds)
        ) {
            return true to "blocked_author"
        }
        val titleLower = "${video.title} ${video.authorName} ${video.tname}".lowercase(Locale.ROOT)
        for (kw in blockedKeywords) {
            if (kw.isNotBlank() && titleLower.contains(kw)) return true to "blocked_keyword:$kw"
        }
        for (kw in extraExcludeKeywords) {
            val clean = kw.trim().lowercase(Locale.ROOT)
            if (clean.isNotBlank() && titleLower.contains(clean)) return true to "profile_exclude_keyword:$clean"
        }

        // 2. Session strict 0% repeat
        if (!ignoreSessionDispatched && (cid in sessionDispatchedVideos || (raw.isNotBlank() && raw in sessionDispatchedVideos))) {
            return true to "session_dispatched"
        }

        // 3. Active concurrent reservation by another entry point
        val reservedUntil = reservations[cid]
        if (reservedUntil != null && reservedUntil > now) {
            return true to "reserved_in_flight"
        }

        // 4. Persistent SQLite cooldown (respecting user-configured cooldown days)
        if (legacyEngine.isPermanentlyDisliked(RecContentType.VIDEO, raw.ifBlank { cid }, ContentIdentity.secondaryVideoId(video))) {
            return true to "permanent_dislike"
        }
        if (legacyEngine.shouldBlockCandidate(
                type = RecContentType.VIDEO,
                contentId = raw.ifBlank { cid },
                secondaryId = ContentIdentity.secondaryVideoId(video),
                title = video.title,
                authorMid = video.authorMid,
                durationSec = video.durationSec,
                coverUrl = video.coverUrl,
                ignoreSessionDispatched = true,
            )
        ) {
            // Respect custom shorter cooldown if user configured it
            val lastExp = legacyEngine.getLastExposedAtMs(RecContentType.VIDEO, raw.ifBlank { cid }, ContentIdentity.secondaryVideoId(video))
            if (lastExp > 0L && cooldown.exposedDays < 3) {
                val customMs = cooldown.exposedDays.coerceAtLeast(0) * 24L * 60L * 60L * 1000L
                if (now - lastExp >= customMs) {
                    // Cooldown already elapsed under custom shorter setting
                } else {
                    return true to "persistent_cooldown"
                }
            } else {
                return true to "persistent_cooldown"
            }
        }

        // 5. Cross-platform near-duplicate / repost detection (preserves series episodes!)
        val fp = ContentSimilarity.fingerprintOf(
            contentId = cid,
            secondaryId = ContentIdentity.secondaryVideoId(video),
            title = video.title,
            authorMid = video.authorMid,
            durationSec = video.durationSec,
            coverUrl = video.coverUrl,
        )
        val snapshot = synchronized(fpLock) { ArrayList(recentFingerprints) }
        for (existing in snapshot) {
            if (existing.contentId == cid) continue
            if (ContentSimilarity.isNearDuplicate(fp, existing)) {
                return true to "cross_platform_repost"
            }
        }

        return false to ""
    }

    /**
     * Checks if a live room is blocked for recommendation right now.
     * Uses broadcast session key so when an anchor restarts a new stream, they become eligible again.
     */
    fun isLiveRoomBlocked(
        room: LiveRoom,
        extraExcludeKeywords: Set<String> = emptySet(),
    ): Pair<Boolean, String> {
        val roomId = ContentIdentity.canonicalLiveRoomId(room)
        val anchorId = ContentIdentity.canonicalLiveAnchorId(room)
        val sessionKey = ContentIdentity.liveSessionKey(room, clockMs())

        if (roomId in blockedContentIds || anchorId in blockedAuthorIds) {
            return true to "blocked_live_anchor"
        }
        val haystack = "${room.title} ${room.areaName} ${room.anchorName}".lowercase(Locale.ROOT)
        for (kw in blockedKeywords) {
            if (kw.isNotBlank() && haystack.contains(kw)) return true to "blocked_keyword:$kw"
        }
        for (kw in extraExcludeKeywords) {
            val clean = kw.trim().lowercase(Locale.ROOT)
            if (clean.isNotBlank() && haystack.contains(clean)) return true to "profile_exclude_keyword:$clean"
        }
        if (sessionKey in sessionDispatchedLiveSessions) {
            return true to "live_session_already_dispatched"
        }
        val lastAnchorAt = sessionDispatchedLiveAnchors[anchorId]
        if (lastAnchorAt != null && clockMs() - lastAnchorAt < LIVE_SAME_ANCHOR_COOLDOWN_MS) {
            return true to "live_anchor_cooldown"
        }
        return false to ""
    }

    fun markLiveRoomDispatched(room: LiveRoom) {
        val now = clockMs()
        val sessionKey = ContentIdentity.liveSessionKey(room, now)
        val anchorId = ContentIdentity.canonicalLiveAnchorId(room)
        sessionDispatchedLiveSessions.add(sessionKey)
        sessionDispatchedLiveAnchors[anchorId] = now
    }

    /** Clears only transient session-level live dispatch state (e.g. on explicit user pull-to-refresh). */
    fun resetSessionLiveDispatches() {
        sessionDispatchedLiveSessions.clear()
        sessionDispatchedLiveAnchors.clear()
    }

    /** Clears transient session video dispatches when user explicitly switches algorithm profile. */
    fun resetSessionOnProfileSwitch() {
        sessionDispatchedVideos.clear()
        sessionDispatchedLiveSessions.clear()
        sessionDispatchedLiveAnchors.clear()
        reservations.clear()
    }

    private fun addFingerprint(video: BiliVideoItem) {
        if (video.title.isBlank() && video.coverUrl.isBlank()) return
        val fp = ContentSimilarity.fingerprintOf(
            contentId = ContentIdentity.canonicalVideoId(video),
            secondaryId = ContentIdentity.secondaryVideoId(video),
            title = video.title,
            authorMid = video.authorMid,
            durationSec = video.durationSec,
            coverUrl = video.coverUrl,
        )
        synchronized(fpLock) {
            recentFingerprints.addFirst(fp)
            while (recentFingerprints.size > MAX_RECENT_FPS) {
                recentFingerprints.removeLast()
            }
        }
    }
}
