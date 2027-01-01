package com.bilipure.music.core.posts

import java.util.concurrent.ConcurrentHashMap

/**
 * Authoritative completeness state of the current account's Bilibili following list.
 *
 * - [UNKNOWN]: never fetched or page 1 failed.
 * - [PARTIAL]: >= 1 page fetched, but either more pages remain or a later page failed.
 *   We MUST NEVER assume an author absent from a [PARTIAL] set is unfollowed!
 * - [COMPLETE]: fetched cleanly from page 1 to the true final page (`!hasMore`) with zero errors.
 */
enum class FollowingsCoverage {
    UNKNOWN,
    PARTIAL,
    COMPLETE,
}

/**
 * Explicit tri-state follow flag parsed from Bilibili `/x/polymer/web-dynamic/v1/feed/all`.
 * Missing fields MUST stay [UNKNOWN] and never default blindly to [FOLLOWED].
 */
enum class FollowRelationSignal {
    FOLLOWED,
    NOT_FOLLOWED,
    UNKNOWN,
}

/**
 * Account-isolated, progressive Bilibili followings registry supporting 0..1000+ followings,
 * partial-page failure tolerance, incremental updates, and immediate unfollow invalidation.
 */
class FollowingsRegistry {
    data class Snapshot(
        val ownerMid: Long = 0L,
        val mids: Set<Long> = emptySet(),
        val coverage: FollowingsCoverage = FollowingsCoverage.UNKNOWN,
        val pagesLoaded: Int = 0,
        val nextPage: Int = 1,
        val explicitlyUnfollowed: Set<Long> = emptySet(),
        val lastSyncedAtMs: Long = 0L,
    )

    private val lock = Any()
    @Volatile
    private var state: Snapshot = Snapshot()

    fun snapshot(): Snapshot = state

    fun resetForAccount(ownerMid: Long) {
        synchronized(lock) {
            state = Snapshot(ownerMid = ownerMid)
        }
    }

    /**
     * Seeds initial followings (e.g. from profile/header cache) without claiming [FollowingsCoverage.COMPLETE].
     */
    fun mergeSeeds(ownerMid: Long, seedMids: Collection<Long>) {
        if (ownerMid <= 0L || seedMids.isEmpty()) return
        synchronized(lock) {
            if (state.ownerMid != ownerMid) return
            if (state.coverage == FollowingsCoverage.COMPLETE) return
            val clean = seedMids.filter { it > 0L && it !in state.explicitlyUnfollowed }
            if (clean.isEmpty()) return
            state = state.copy(
                mids = state.mids + clean,
                coverage = if (state.coverage == FollowingsCoverage.UNKNOWN) FollowingsCoverage.PARTIAL else state.coverage,
            )
        }
    }

    fun markUnfollowed(ownerMid: Long, authorMid: Long) {
        if (ownerMid <= 0L || authorMid <= 0L) return
        synchronized(lock) {
            if (state.ownerMid != ownerMid) return
            state = state.copy(
                mids = state.mids - authorMid,
                explicitlyUnfollowed = state.explicitlyUnfollowed + authorMid,
            )
        }
    }

    fun markFollowed(ownerMid: Long, authorMid: Long) {
        if (ownerMid <= 0L || authorMid <= 0L) return
        synchronized(lock) {
            if (state.ownerMid != ownerMid) return
            state = state.copy(
                mids = state.mids + authorMid,
                explicitlyUnfollowed = state.explicitlyUnfollowed - authorMid,
            )
        }
    }

    /**
     * Fetches followings progressively via [fetchPage] (`page` -> `Pair(midsOnPage, hasMore)`).
     *
     * Rules:
     * - Starts from page 1 when `restartFromPageOne == true`, or continues from `state.nextPage`.
     * - Fetches at most [maxPagesThisWave] pages per wave (bounded rate/politeness).
     * - Marks [FollowingsCoverage.COMPLETE] ONLY if we started from page 1 (or already had contiguous pages 1..k),
     *   ZERO page requests threw/failed, AND the API explicitly signaled `!hasMore` (or empty final page).
     * - Any failure after page 1 preserves already fetched MIDs as [FollowingsCoverage.PARTIAL].
     * - If the user has 0 followings (`page 1` succeeds with empty list & `!hasMore`), marks [FollowingsCoverage.COMPLETE]
     *   with an empty set.
     */
    suspend fun syncWave(
        ownerMid: Long,
        restartFromPageOne: Boolean,
        maxPagesThisWave: Int = 4,
        maxTotalPagesCap: Int = 25,
        nowMs: Long = System.currentTimeMillis(),
        fetchPage: suspend (page: Int) -> Pair<List<Long>, Boolean>?,
    ): Snapshot {
        if (ownerMid <= 0L) return state
        val startSnapshot = synchronized(lock) {
            if (state.ownerMid != ownerMid) {
                state = Snapshot(ownerMid = ownerMid)
            }
            state
        }
        if (!restartFromPageOne && startSnapshot.coverage == FollowingsCoverage.COMPLETE) {
            return startSnapshot
        }
        val startPage = if (restartFromPageOne || startSnapshot.pagesLoaded <= 0) 1 else startSnapshot.nextPage
        val accumulated = LinkedHashSet<Long>()
        if (!restartFromPageOne) {
            accumulated.addAll(startSnapshot.mids)
        }
        var currentPage = startPage
        var fetchedPagesInWave = 0
        var reachedEnd = false
        var hitError = false
        val limit = maxPagesThisWave.coerceIn(1, maxTotalPagesCap)

        while (fetchedPagesInWave < limit && currentPage <= maxTotalPagesCap) {
            val res = fetchPage(currentPage)
            if (res == null) {
                hitError = true
                break
            }
            val (midsOnPage, hasMore) = res
            midsOnPage.forEach { if (it > 0L) accumulated.add(it) }
            fetchedPagesInWave++
            if (!hasMore || midsOnPage.isEmpty()) {
                reachedEnd = true
                break
            }
            currentPage++
        }

        return synchronized(lock) {
            if (state.ownerMid != ownerMid) return@synchronized state
            if (fetchedPagesInWave == 0 && hitError) {
                // Page 1 failed and we have nothing new: preserve previous coverage (UNKNOWN if empty)
                return@synchronized state
            }
            val hadContiguousPrefix = restartFromPageOne || startSnapshot.pagesLoaded > 0
            val newCoverage = when {
                reachedEnd && !hitError && hadContiguousPrefix -> FollowingsCoverage.COMPLETE
                fetchedPagesInWave > 0 || accumulated.isNotEmpty() -> FollowingsCoverage.PARTIAL
                else -> state.coverage
            }
            val prevMids = state.mids
            val droppedByCompleteRefresh = if (newCoverage == FollowingsCoverage.COMPLETE && restartFromPageOne) {
                prevMids - accumulated
            } else {
                emptySet()
            }
            val nextUnfollowed = (state.explicitlyUnfollowed - accumulated) + droppedByCompleteRefresh
            val finalMids = accumulated - nextUnfollowed
            val totalPagesLoaded = if (restartFromPageOne) fetchedPagesInWave else (startSnapshot.pagesLoaded + fetchedPagesInWave)
            val nextPageCursor = if (reachedEnd) 1 else currentPage

            state = Snapshot(
                ownerMid = ownerMid,
                mids = finalMids,
                coverage = newCoverage,
                pagesLoaded = totalPagesLoaded,
                nextPage = nextPageCursor,
                explicitlyUnfollowed = nextUnfollowed,
                lastSyncedAtMs = nowMs,
            )
            state
        }
    }

    /**
     * Authoritative admission decision for 「只看关注」:
     * - Explicitly unfollowed authors are ALWAYS rejected.
     * - Explicitly NOT_FOLLOWED cards (e.g. `following == false`, PGC, ad) are ALWAYS rejected.
     * - When coverage is [FollowingsCoverage.COMPLETE]: author MUST be in `mids` (catches unfollows immediately!).
     * - When coverage is [FollowingsCoverage.PARTIAL]: author is admitted if in `mids` OR if the live
     *   following-feed API explicitly returned `FOLLOWED` (so users following 500–1000 UPs never lose posts
     *   just because pages 5..20 haven't finished syncing yet!). Unknown signal NOT in `mids` is rejected.
     * - When coverage is [FollowingsCoverage.UNKNOWN]: admitted ONLY on explicit `FOLLOWED` signal.
     */
    fun isAllowedInFollowingFeed(
        authorMid: Long,
        relationSignal: FollowRelationSignal,
        fromHistoryFallback: Boolean = false,
    ): Boolean {
        if (authorMid <= 0L) return false
        val snap = state
        if (authorMid in snap.explicitlyUnfollowed) return false
        if (relationSignal == FollowRelationSignal.NOT_FOLLOWED) return false
        if (fromHistoryFallback) {
            return authorMid in snap.mids
        }
        return when (snap.coverage) {
            FollowingsCoverage.COMPLETE -> authorMid in snap.mids
            FollowingsCoverage.PARTIAL -> authorMid in snap.mids || relationSignal == FollowRelationSignal.FOLLOWED
            FollowingsCoverage.UNKNOWN -> relationSignal == FollowRelationSignal.FOLLOWED
        }
    }
}
