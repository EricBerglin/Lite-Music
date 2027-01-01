package com.bilipure.music.core.live

import com.bilipure.music.core.live.twitch.TwitchAuthManager
import com.bilipure.music.core.live.twitch.TwitchFollowedChannel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/**
 * Single verified LIVE followed anchor entry rendered in the X-style top Live Capsule Row.
 */
data class FollowedLiveCapsuleItem(
    val dedupKey: String,
    val platform: LivePlatform,
    val anchorKey: String,
    val roomId: String,
    val anchorUid: Long,
    val anchorName: String,
    val anchorAvatar: String,
    val liveTitle: String,
    val areaName: String,
    val room: LiveRoom,
    val isFromPlatformAccount: Boolean,
    val isFromLocalFollow: Boolean,
    val isPinned: Boolean = false,
    val lastWatchedAtMs: Long = 0L,
    val liveStartTimeSec: Long = 0L,
    val fetchedAtMs: Long = 0L,
)

data class FollowedLiveUiState(
    val items: List<FollowedLiveCapsuleItem> = emptyList(),
    val isRefreshing: Boolean = false,
    val lastUpdatedMs: Long = 0L,
    val accountScopeKey: String = "",
    val enabled: Boolean = true,
)

/**
 * Platform-grouped aggregate capsule for the X Spaces-style top live rail.
 * Keeps anchors in priority order (pinned -> most recently watched -> live start time)
 * so [featuredAnchor] naturally highlights the user's most-watched live streamer on that platform.
 */
data class PlatformLiveCapsuleGroup(
    val platform: LivePlatform,
    val anchors: List<FollowedLiveCapsuleItem>,
) {
    val featuredAnchor: FollowedLiveCapsuleItem get() = anchors.first()
    val previewAnchors: List<FollowedLiveCapsuleItem> get() = anchors.take(3)
    val count: Int get() = anchors.size
}

/**
 * Pure aggregation, deduplication, filtering, and stable-ordering engine for the top Followed Live Capsules.
 *
 * Strict guarantees:
 * 1. ONLY explicitly `LiveRoomStatus.LIVE` followed anchors are admitted (never offline, round/replay,
 *    unknown, unfollowed, or trending fallback rooms!).
 * 2. Deduplicates strictly by `(platform, stableAnchorId)` + fallback `(platform, roomId)` — NEVER by
 *    nickname alone (different platforms with same nickname stay distinct; local + account follow of the
 *    same anchor merges into one capsule while preserving full room metadata!).
 * 3. Stable priority order: Pinned -> Recently watched -> Most recently started -> Stable key tie-breaker
 *    (NEVER shuffles positions because of fluctuating viewer counts!).
 */
object FollowedLiveAggregator {

    fun stableAnchorKey(platform: LivePlatform, anchorUid: Long, channelLogin: String, roomId: String): String {
        val cleanLogin = channelLogin.trim().lowercase(Locale.ROOT)
        val cleanRoom = roomId.trim().lowercase(Locale.ROOT)
        return when {
            anchorUid > 0L -> "${platform.id}:uid:$anchorUid"
            cleanLogin.isNotBlank() -> "${platform.id}:login:$cleanLogin"
            else -> "${platform.id}:room:$cleanRoom"
        }
    }

    fun mergeAndRank(
        accountLiveRooms: List<LiveRoom>,
        localFollowedAnchors: List<LiveFollowedAnchor>,
        twitchFollowedChannels: List<TwitchFollowedChannel> = emptyList(),
        pinnedKeys: Set<String> = emptySet(),
        temporarilyHiddenKeys: Set<String> = emptySet(),
        watchHistoryByGlobalId: Map<String, Long> = emptyMap(),
        nowMs: Long = System.currentTimeMillis(),
    ): List<FollowedLiveCapsuleItem> {
        val byPrimaryKey = LinkedHashMap<String, FollowedLiveCapsuleItem>()
        val primaryByRoomKey = HashMap<String, String>()

        fun upsertCandidate(candidate: FollowedLiveCapsuleItem) {
            if (!candidate.room.status.isLive) return
            if (candidate.roomId.isBlank() || candidate.anchorName.isBlank()) return
            val roomLookupKey = "${candidate.platform.id}:room:${candidate.roomId.trim().lowercase(Locale.ROOT)}"
            val existingKey = when {
                byPrimaryKey.containsKey(candidate.dedupKey) -> candidate.dedupKey
                primaryByRoomKey.containsKey(roomLookupKey) -> primaryByRoomKey[roomLookupKey]!!
                else -> candidate.dedupKey
            }
            val prev = byPrimaryKey[existingKey]
            val merged = if (prev == null) {
                candidate
            } else {
                // Merge metadata cleanly without losing richer avatar/title/room details or local watch history
                val preferredRoom = when {
                    prev.isFromPlatformAccount && !candidate.isFromPlatformAccount -> prev.room.copy(
                        anchorAvatar = prev.room.anchorAvatar.ifBlank { candidate.room.anchorAvatar },
                        anchorUid = if (prev.room.anchorUid > 0L) prev.room.anchorUid else candidate.room.anchorUid,
                    )
                    !prev.isFromPlatformAccount && candidate.isFromPlatformAccount -> candidate.room.copy(
                        anchorAvatar = candidate.room.anchorAvatar.ifBlank { prev.room.anchorAvatar },
                        anchorUid = if (candidate.room.anchorUid > 0L) candidate.room.anchorUid else prev.room.anchorUid,
                    )
                    else -> prev.room.copy(
                        anchorAvatar = prev.room.anchorAvatar.ifBlank { candidate.room.anchorAvatar },
                        title = prev.room.title.ifBlank { candidate.room.title },
                    )
                }
                prev.copy(
                    anchorUid = if (prev.anchorUid > 0L) prev.anchorUid else candidate.anchorUid,
                    anchorName = prev.anchorName.ifBlank { candidate.anchorName },
                    anchorAvatar = prev.anchorAvatar.ifBlank { candidate.anchorAvatar },
                    liveTitle = prev.liveTitle.ifBlank { candidate.liveTitle },
                    areaName = prev.areaName.ifBlank { candidate.areaName },
                    room = preferredRoom,
                    isFromPlatformAccount = prev.isFromPlatformAccount || candidate.isFromPlatformAccount,
                    isFromLocalFollow = prev.isFromLocalFollow || candidate.isFromLocalFollow,
                    isPinned = prev.isPinned || candidate.isPinned,
                    lastWatchedAtMs = maxOf(prev.lastWatchedAtMs, candidate.lastWatchedAtMs),
                    liveStartTimeSec = maxOf(prev.liveStartTimeSec, candidate.liveStartTimeSec),
                    fetchedAtMs = maxOf(prev.fetchedAtMs, candidate.fetchedAtMs),
                )
            }
            byPrimaryKey[existingKey] = merged
            primaryByRoomKey[roomLookupKey] = existingKey
        }

        // 1. Account-level real followed LIVE rooms (e.g. Bilibili logged-in following live rooms)
        for (room in accountLiveRooms) {
            if (!room.status.isLive) continue
            val aKey = stableAnchorKey(room.platform, room.anchorUid, room.channelLogin, room.roomId)
            val watchedMs = watchHistoryByGlobalId[room.globalId] ?: 0L
            upsertCandidate(
                FollowedLiveCapsuleItem(
                    dedupKey = aKey,
                    platform = room.platform,
                    anchorKey = aKey,
                    roomId = room.roomId,
                    anchorUid = room.anchorUid,
                    anchorName = room.anchorName.ifBlank { "主播 ${room.roomId}" },
                    anchorAvatar = room.anchorAvatar,
                    liveTitle = room.title,
                    areaName = room.areaName.ifBlank { room.parentAreaName },
                    room = room,
                    isFromPlatformAccount = true,
                    isFromLocalFollow = false,
                    isPinned = aKey in pinnedKeys || room.globalId in pinnedKeys,
                    lastWatchedAtMs = watchedMs,
                    fetchedAtMs = nowMs,
                ),
            )
        }

        // 2. Twitch official OAuth followed live channels (only when isLive == true!)
        for (ch in twitchFollowedChannels) {
            if (!ch.isLive) continue
            val login = ch.broadcasterLogin.trim().lowercase(Locale.ROOT)
            if (login.isBlank()) continue
            val uid = ch.broadcasterId.toLongOrNull() ?: 0L
            val aKey = stableAnchorKey(LivePlatform.TWITCH, uid, login, login)
            val room = LiveRoom(
                platform = LivePlatform.TWITCH,
                roomId = login,
                title = ch.liveTitle.ifBlank { "${ch.broadcasterName} Live" },
                coverUrl = ch.thumbnailUrl,
                anchorName = ch.broadcasterName.ifBlank { login },
                anchorAvatar = ch.avatarUrl,
                anchorUid = uid,
                areaId = ch.gameId,
                areaName = ch.gameName,
                popularity = ch.viewerCount,
                viewerCount = ch.viewerCount,
                status = LiveRoomStatus.LIVE,
                channelLogin = login,
            )
            val watchedMs = watchHistoryByGlobalId[room.globalId] ?: 0L
            upsertCandidate(
                FollowedLiveCapsuleItem(
                    dedupKey = aKey,
                    platform = LivePlatform.TWITCH,
                    anchorKey = aKey,
                    roomId = login,
                    anchorUid = uid,
                    anchorName = room.anchorName,
                    anchorAvatar = room.anchorAvatar,
                    liveTitle = room.title,
                    areaName = room.areaName,
                    room = room,
                    isFromPlatformAccount = true,
                    isFromLocalFollow = false,
                    isPinned = aKey in pinnedKeys || room.globalId in pinnedKeys,
                    lastWatchedAtMs = watchedMs,
                    fetchedAtMs = nowMs,
                ),
            )
        }

        // 3. MikuMiku local followed anchors whose verified live status is explicitly LIVE
        for (anchor in localFollowedAnchors) {
            if (!anchor.lastLiveStatus.isLive) continue
            val login = if (anchor.platform == LivePlatform.TWITCH) anchor.roomId.trim().lowercase(Locale.ROOT) else ""
            val aKey = stableAnchorKey(anchor.platform, anchor.anchorUid, login, anchor.roomId)
            val room = LiveRoom(
                platform = anchor.platform,
                roomId = anchor.roomId,
                shortId = anchor.shortId,
                title = anchor.lastTitle.ifBlank { "${anchor.anchorName}的直播间" },
                coverUrl = "",
                anchorName = anchor.anchorName.ifBlank { "主播 ${anchor.roomId}" },
                anchorAvatar = anchor.anchorAvatar,
                anchorUid = anchor.anchorUid,
                areaName = anchor.areaName,
                status = LiveRoomStatus.LIVE,
                channelLogin = login,
            )
            val watchedMs = maxOf(anchor.lastWatchedAtMs, watchHistoryByGlobalId[room.globalId] ?: 0L)
            upsertCandidate(
                FollowedLiveCapsuleItem(
                    dedupKey = aKey,
                    platform = anchor.platform,
                    anchorKey = aKey,
                    roomId = anchor.roomId,
                    anchorUid = anchor.anchorUid,
                    anchorName = room.anchorName,
                    anchorAvatar = anchor.anchorAvatar,
                    liveTitle = room.title,
                    areaName = room.areaName,
                    room = room,
                    isFromPlatformAccount = false,
                    isFromLocalFollow = true,
                    isPinned = aKey in pinnedKeys || room.globalId in pinnedKeys,
                    lastWatchedAtMs = watchedMs,
                    fetchedAtMs = nowMs,
                ),
            )
        }

        return byPrimaryKey.values
            .filterNot { it.dedupKey in temporarilyHiddenKeys || it.room.globalId in temporarilyHiddenKeys }
            .sortedWith(
                compareByDescending<FollowedLiveCapsuleItem> { it.isPinned }
                    .thenByDescending { it.lastWatchedAtMs }
                    .thenByDescending { it.liveStartTimeSec }
                    .thenBy { it.dedupKey },
            )
    }

    /**
     * Groups verified live followed anchors by platform while preserving each platform's
     * first-appearance priority (the platform with the highest-priority / most-watched anchor comes first).
     */
    fun groupByPlatform(items: List<FollowedLiveCapsuleItem>): List<PlatformLiveCapsuleGroup> {
        if (items.isEmpty()) return emptyList()
        val grouped = LinkedHashMap<LivePlatform, MutableList<FollowedLiveCapsuleItem>>()
        for (item in items) {
            grouped.getOrPut(item.platform) { ArrayList() }.add(item)
        }
        return grouped.entries.map { (platform, list) ->
            PlatformLiveCapsuleGroup(platform = platform, anchors = list)
        }
    }
}

/**
 * Shared coordinator for the 2nd-floor top Followed Live Capsules across Video Recommendations and Posts.
 *
 * Performance & safety guarantees:
 * - Single shared StateFlow across Video & Posts tabs (zero duplicate requests on tab switch!).
 * - Periodic visible-only refresh every 90 seconds; automatically pauses when backgrounded, on non-target pages,
 *   or when user disables 「显示关注直播胶囊」 in More/Settings.
 * - Per-platform isolated timeout (6s) so one slow platform never blocks others.
 * - Account-scoped: switching/logging out of Bilibili or Twitch immediately purges stale account-private entries
 *   and increments request generation so in-flight responses from the old account are discarded.
 * - Pre-enter live status verification for stale items (>45s old) -> removes ended stream cleanly.
 * - NEVER polls HLS/FLV streams, NEVER autoplays, NEVER inserts unfollowed/trending anchors.
 */
class FollowedLiveRailController(
    private val repositoriesProvider: () -> Map<LivePlatform, LiveRepository>,
    private val isBiliLoggedInProvider: () -> Boolean,
    private val biliOwnerMidProvider: () -> Long,
    private val isInternationalAvailableProvider: () -> Boolean,
    private val twitchAuthManagerProvider: () -> TwitchAuthManager? = { null },
    private val pinnedKeysProvider: () -> Set<String> = { emptySet() },
    private val onTogglePinKey: ((String) -> Unit)? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val refreshIntervalMs: Long = DEFAULT_REFRESH_INTERVAL_MS,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshMutex = Mutex()

    private val _uiState = MutableStateFlow(FollowedLiveUiState())
    val uiState: StateFlow<FollowedLiveUiState> = _uiState.asStateFlow()

    private val temporarilyHiddenKeys = LinkedHashSet<String>()
    private var pollingJob: Job? = null
    private var activeRefreshJob: Job? = null
    @Volatile private var requestGen: Long = 0L
    @Volatile private var isVisibleNow: Boolean = false
    @Volatile private var isEnabledNow: Boolean = true
    @Volatile private var consecutiveFailures: Int = 0
    @Volatile private var backoffUntilMs: Long = 0L

    private fun computeAccountScopeKey(): String {
        val biliMid = if (isBiliLoggedInProvider()) biliOwnerMidProvider() else 0L
        val twitchUid = twitchAuthManagerProvider()?.account?.value?.userId.orEmpty()
        val intl = if (isInternationalAvailableProvider()) "1" else "0"
        return "bili:$biliMid|tw:$twitchUid|intl:$intl"
    }

    fun setFeatureEnabled(enabled: Boolean) {
        if (isEnabledNow == enabled && _uiState.value.enabled == enabled) return
        isEnabledNow = enabled
        _uiState.value = _uiState.value.copy(enabled = enabled)
        if (!enabled) {
            stopPollingAndCancel()
        } else if (isVisibleNow) {
            startVisiblePollingIfNeeded()
        }
    }

    fun onVisibilityChanged(visible: Boolean) {
        isVisibleNow = visible
        if (!visible || !isEnabledNow) {
            pollingJob?.cancel()
            pollingJob = null
            return
        }
        checkAccountScopeTransition()
        startVisiblePollingIfNeeded()
    }

    fun onAccountStateChanged() {
        checkAccountScopeTransition()
        if (isVisibleNow && isEnabledNow) {
            refreshNow(force = true)
        }
    }

    private fun checkAccountScopeTransition() {
        val nextScope = computeAccountScopeKey()
        val prevScope = _uiState.value.accountScopeKey
        if (prevScope.isNotEmpty() && prevScope != nextScope) {
            // Account changed or logged out -> immediately purge private account items & bump generation!
            requestGen++
            activeRefreshJob?.cancel()
            temporarilyHiddenKeys.clear()
            consecutiveFailures = 0
            backoffUntilMs = 0L
            _uiState.value = FollowedLiveUiState(
                items = emptyList(),
                isRefreshing = false,
                lastUpdatedMs = 0L,
                accountScopeKey = nextScope,
                enabled = isEnabledNow,
            )
        } else if (prevScope.isEmpty()) {
            _uiState.value = _uiState.value.copy(accountScopeKey = nextScope)
        }
    }

    private fun startVisiblePollingIfNeeded() {
        if (!isEnabledNow || !isVisibleNow) return
        if (pollingJob?.isActive == true) {
            // Trigger immediate refresh if cache is stale
            val age = clockMs() - _uiState.value.lastUpdatedMs
            if (_uiState.value.lastUpdatedMs == 0L || age >= STALE_CACHE_MS) {
                refreshNow(force = false)
            }
            return
        }
        pollingJob = scope.launch {
            while (isActive && isVisibleNow && isEnabledNow) {
                val age = clockMs() - _uiState.value.lastUpdatedMs
                if (_uiState.value.lastUpdatedMs == 0L || age >= refreshIntervalMs) {
                    refreshInternal(force = false)
                }
                delay(refreshIntervalMs)
            }
        }
    }

    fun stopPollingAndCancel() {
        pollingJob?.cancel()
        pollingJob = null
        activeRefreshJob?.cancel()
        activeRefreshJob = null
    }

    fun refreshNow(force: Boolean = false) {
        if (!isEnabledNow) return
        activeRefreshJob?.cancel()
        activeRefreshJob = scope.launch {
            refreshInternal(force = force)
        }
    }

    suspend fun refreshSyncForTest(force: Boolean = true) {
        if (!isEnabledNow) return
        refreshInternal(force = force)
    }

    private suspend fun refreshInternal(force: Boolean) {
        if (!isEnabledNow) return
        val now = clockMs()
        if (!force && now < backoffUntilMs) return
        if (!force && _uiState.value.lastUpdatedMs > 0L && (now - _uiState.value.lastUpdatedMs) < MIN_REFRESH_GAP_MS) {
            return
        }

        val scopeKeyAtStart = computeAccountScopeKey()
        val genAtStart = requestGen
        refreshMutex.withLock {
            if (!isEnabledNow || genAtStart != requestGen) return
            val repos = repositoriesProvider()
            val intlOk = isInternationalAvailableProvider()
            val biliLoggedIn = isBiliLoggedInProvider()

            // First emit valid cached local-live snapshot quickly if we have nothing yet
            _uiState.value = _uiState.value.copy(isRefreshing = true, accountScopeKey = scopeKeyAtStart)

            try {
                val accountRooms = mutableListOf<LiveRoom>()
                val localAnchors = mutableListOf<LiveFollowedAnchor>()
                val historyMap = HashMap<String, Long>()
                val twitchChannels = mutableListOf<TwitchFollowedChannel>()
                var anySuccess = false

                coroutineScope {
                    val jobs = repos.entries.mapNotNull { (platform, repo) ->
                        if (platform == LivePlatform.DOUYIN) return@mapNotNull null
                        if (!intlOk && (platform == LivePlatform.TWITCH || platform == LivePlatform.YOUTUBE)) {
                            return@mapNotNull null
                        }
                        async {
                            val result = withTimeoutOrNull(PER_PLATFORM_TIMEOUT_MS) {
                                runCatching {
                                    repo.ensureLocalLoaded()
                                    val localList = repo.followedAnchors.value
                                    if (localList.isNotEmpty()) {
                                        runCatching { repo.refreshFollowedAnchorStatuses() }
                                    }
                                    val refreshedLocal = repo.followedAnchors.value
                                    val watchHist = repo.watchHistory.value
                                    val acctRooms = when (platform) {
                                        LivePlatform.BILIBILI -> if (biliLoggedIn) {
                                            runCatching { repo.getAccountFollowingLiveRooms(page = 1).rooms }
                                                .getOrDefault(emptyList())
                                        } else emptyList()
                                        else -> emptyList()
                                    }
                                    Triple(acctRooms, refreshedLocal, watchHist)
                                }.getOrNull()
                            }
                            platform to result
                        }
                    }

                    val twitchJob = if (intlOk) {
                        async {
                            val mgr = twitchAuthManagerProvider() ?: return@async emptyList<TwitchFollowedChannel>()
                            if (mgr.account.value == null) return@async emptyList<TwitchFollowedChannel>()
                            withTimeoutOrNull(PER_PLATFORM_TIMEOUT_MS) {
                                runCatching {
                                    // Prefer existing cached followed list, refresh when stale
                                    if (mgr.followedChannels.value.isEmpty() || force) {
                                        mgr.syncFollowedChannels()
                                    }
                                    mgr.followedChannels.value.filter { it.isLive }
                                }.getOrDefault(mgr.followedChannels.value.filter { it.isLive })
                            }.orEmpty()
                        }
                    } else null

                    for ((_, res) in jobs.awaitAll()) {
                        if (res != null) {
                            anySuccess = true
                            accountRooms += res.first
                            localAnchors += res.second
                            res.third.forEach { h ->
                                historyMap[h.globalId] = maxOf(historyMap[h.globalId] ?: 0L, h.watchedAtMs)
                            }
                        }
                    }
                    twitchJob?.await()?.let { list ->
                        if (list.isNotEmpty()) anySuccess = true
                        twitchChannels += list
                    }
                }

                // Double-check generation & account scope before publishing!
                if (!isEnabledNow || genAtStart != requestGen || computeAccountScopeKey() != scopeKeyAtStart) {
                    return
                }

                val finishedAt = clockMs()
                if (!anySuccess && _uiState.value.items.isNotEmpty()) {
                    consecutiveFailures++
                    val backoff = (30_000L * (1L shl consecutiveFailures.coerceAtMost(3))).coerceAtMost(240_000L)
                    backoffUntilMs = finishedAt + backoff
                    // Evict overly stale items (> 6 min old) instead of displaying stale live status forever
                    val retained = if (finishedAt - _uiState.value.lastUpdatedMs > MAX_STALE_FALLBACK_MS) {
                        emptyList()
                    } else _uiState.value.items
                    _uiState.value = _uiState.value.copy(items = retained, isRefreshing = false)
                    return
                }

                consecutiveFailures = 0
                backoffUntilMs = 0L

                val merged = FollowedLiveAggregator.mergeAndRank(
                    accountLiveRooms = accountRooms,
                    localFollowedAnchors = localAnchors,
                    twitchFollowedChannels = twitchChannels,
                    pinnedKeys = pinnedKeysProvider(),
                    temporarilyHiddenKeys = temporarilyHiddenKeys,
                    watchHistoryByGlobalId = historyMap,
                    nowMs = finishedAt,
                )
                _uiState.value = FollowedLiveUiState(
                    items = merged,
                    isRefreshing = false,
                    lastUpdatedMs = finishedAt,
                    accountScopeKey = scopeKeyAtStart,
                    enabled = isEnabledNow,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _uiState.value = _uiState.value.copy(isRefreshing = false)
            }
        }
    }

    /**
     * Verifies if a capsule anchor is still LIVE right before opening the room when cached data is stale (>45s).
     * If confirmed offline, removes the anchor from the rail immediately and returns `false`.
     */
    suspend fun verifyStillLiveBeforeEnter(item: FollowedLiveCapsuleItem): Boolean = withContext(Dispatchers.IO) {
        val age = clockMs() - item.fetchedAtMs
        if (age < CLICK_VERIFY_STALE_MS) return@withContext true
        val repo = repositoriesProvider()[item.platform] ?: return@withContext true
        val status = withTimeoutOrNull(2_800L) {
            runCatching { repo.getLiveStatus(item.roomId) }.getOrNull()
        }
        if (status == LiveRoomStatus.OFFLINE || status == LiveRoomStatus.ROUND) {
            removeEndedAnchor(item.dedupKey)
            return@withContext false
        }
        true
    }

    /**
     * Fetches a compact set of currently LIVE recommended (unfollowed) anchors on [platform]
     * for the X Spaces-style platform live bottom sheet. Never modifies the followed capsule state.
     */
    suspend fun fetchRecommendedUnfollowedRooms(
        platform: LivePlatform,
        followedItems: List<FollowedLiveCapsuleItem>,
        limit: Int = 9,
    ): List<LiveRoom> = withContext(Dispatchers.IO) {
        val repo = repositoriesProvider()[platform] ?: return@withContext emptyList()
        val followedRoomIds = followedItems.mapTo(HashSet()) { it.roomId.trim().lowercase(Locale.ROOT) }
        val followedUids = followedItems.mapNotNullTo(HashSet()) { it.anchorUid.takeIf { uid -> uid > 0L } }
        val followedLogins = followedItems.mapNotNullTo(HashSet()) {
            it.room.channelLogin.trim().lowercase(Locale.ROOT).takeIf { s -> s.isNotBlank() }
        }
        val page = withTimeoutOrNull(5_000L) {
            runCatching { repo.getRecommendedRooms(page = 1, forceRefresh = false) }.getOrNull()
        } ?: return@withContext emptyList()

        page.rooms
            .asSequence()
            .filter { it.status.isLive && it.roomId.isNotBlank() && it.anchorName.isNotBlank() }
            .filterNot { room ->
                val rid = room.roomId.trim().lowercase(Locale.ROOT)
                val login = room.channelLogin.trim().lowercase(Locale.ROOT)
                rid in followedRoomIds ||
                    (room.anchorUid > 0L && room.anchorUid in followedUids) ||
                    (login.isNotBlank() && login in followedLogins)
            }
            .distinctBy { it.globalId }
            .take(limit)
            .toList()
    }

    fun removeEndedAnchor(dedupKey: String) {
        _uiState.value = _uiState.value.copy(
            items = _uiState.value.items.filterNot { it.dedupKey == dedupKey },
        )
    }

    fun hideTemporarily(dedupKey: String) {
        temporarilyHiddenKeys += dedupKey
        _uiState.value = _uiState.value.copy(
            items = _uiState.value.items.filterNot { it.dedupKey == dedupKey },
        )
    }

    fun togglePin(dedupKey: String) {
        onTogglePinKey?.invoke(dedupKey)
        val pinned = pinnedKeysProvider()
        val updated = _uiState.value.items.map {
            it.copy(isPinned = it.dedupKey in pinned || it.room.globalId in pinned)
        }.sortedWith(
            compareByDescending<FollowedLiveCapsuleItem> { it.isPinned }
                .thenByDescending { it.lastWatchedAtMs }
                .thenByDescending { it.liveStartTimeSec }
                .thenBy { it.dedupKey },
        )
        _uiState.value = _uiState.value.copy(items = updated)
    }

    companion object {
        const val DEFAULT_REFRESH_INTERVAL_MS = 90_000L
        private const val STALE_CACHE_MS = 55_000L
        private const val MIN_REFRESH_GAP_MS = 12_000L
        private const val PER_PLATFORM_TIMEOUT_MS = 6_000L
        private const val CLICK_VERIFY_STALE_MS = 45_000L
        private const val MAX_STALE_FALLBACK_MS = 6L * 60_000L
    }
}
