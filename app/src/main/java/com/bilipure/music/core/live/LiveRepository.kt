package com.bilipure.music.core.live

import com.bilipure.music.core.storage.BiliPureDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Storage abstraction for local live followed anchors & watch history
 * (backed by SQLite V6 in production and in-memory store in unit tests).
 */
interface LiveLocalStore {
    fun loadFollows(): List<LiveFollowedAnchor>
    fun upsertFollow(anchor: LiveFollowedAnchor)
    fun removeFollow(globalId: String)
    fun updateFollowStatus(globalId: String, status: LiveRoomStatus, title: String? = null, areaName: String? = null, watchedAtMs: Long? = null)
    fun loadHistory(limit: Int = 60): List<LiveHistoryEntry>
    fun upsertHistory(entry: LiveHistoryEntry)
    fun clearHistory()
}

class SqliteLiveLocalStore(private val db: BiliPureDatabase) : LiveLocalStore {
    override fun loadFollows(): List<LiveFollowedAnchor> = db.loadAllLiveFollows()
    override fun upsertFollow(anchor: LiveFollowedAnchor) = db.upsertLiveFollow(anchor)
    override fun removeFollow(globalId: String) = db.removeLiveFollow(globalId)
    override fun updateFollowStatus(globalId: String, status: LiveRoomStatus, title: String?, areaName: String?, watchedAtMs: Long?) =
        db.updateLiveFollowStatus(globalId, status.code, title, areaName, watchedAtMs)
    override fun loadHistory(limit: Int): List<LiveHistoryEntry> = db.loadLiveHistory(limit)
    override fun upsertHistory(entry: LiveHistoryEntry) = db.upsertLiveHistory(entry)
    override fun clearHistory() = db.clearLiveHistory()
}

class InMemoryLiveLocalStore : LiveLocalStore {
    private val follows = ConcurrentHashMap<String, LiveFollowedAnchor>()
    private val history = ConcurrentHashMap<String, LiveHistoryEntry>()
    override fun loadFollows(): List<LiveFollowedAnchor> =
        follows.values.sortedWith(
            compareBy<LiveFollowedAnchor> { if (it.lastLiveStatus.isLive) 0 else 1 }
                .thenByDescending { it.lastWatchedAtMs }
                .thenByDescending { it.followedAtMs }
        )
    override fun upsertFollow(anchor: LiveFollowedAnchor) { follows[anchor.globalId] = anchor }
    override fun removeFollow(globalId: String) { follows.remove(globalId) }
    override fun updateFollowStatus(globalId: String, status: LiveRoomStatus, title: String?, areaName: String?, watchedAtMs: Long?) {
        val prev = follows[globalId] ?: return
        follows[globalId] = prev.copy(
            lastLiveStatus = status,
            lastTitle = title?.takeIf { it.isNotBlank() } ?: prev.lastTitle,
            areaName = areaName?.takeIf { it.isNotBlank() } ?: prev.areaName,
            lastWatchedAtMs = watchedAtMs?.takeIf { it > 0L } ?: prev.lastWatchedAtMs,
        )
    }
    override fun loadHistory(limit: Int): List<LiveHistoryEntry> =
        history.values.sortedByDescending { it.watchedAtMs }.take(limit)
    override fun upsertHistory(entry: LiveHistoryEntry) { history[entry.globalId] = entry }
    override fun clearHistory() { history.clear() }
}

/**
 * Live Streaming Repository & Short-TTL Cache Coordinator:
 * - Strictly separate from graphic/video long-term reserves because live status changes rapidly!
 * - Short TTL caches:
 *   - Categories: 30 minutes
 *   - Recommended rooms: 2 minutes (30–60 rooms)
 *   - Category rooms: 2 minutes (20–40 rooms)
 * - NEVER caches temporary playback stream URLs long-term; always re-verifies room live status on enter.
 * - Tracks recently shown room IDs across manual refreshes to improve diversity, while preserving live followed anchors.
 */
class LiveRepository(
    val provider: LiveProvider,
    private val localStore: LiveLocalStore,
    val streamSelector: LiveStreamSelector = LiveStreamSelector(),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private data class CachedRoomPage(
        val page: LiveRoomPage,
        val fetchedAtMs: Long,
    )

    @Volatile
    private var cachedCategories: List<LiveCategory> = emptyList()

    @Volatile
    private var categoriesFetchedAtMs: Long = 0L

    private val roomPageCache = ConcurrentHashMap<String, CachedRoomPage>()
    private val lastShownRecRoomIds = LinkedHashSet<String>()

    private val _followedAnchors = MutableStateFlow<List<LiveFollowedAnchor>>(emptyList())
    val followedAnchors: StateFlow<List<LiveFollowedAnchor>> = _followedAnchors.asStateFlow()

    private val _watchHistory = MutableStateFlow<List<LiveHistoryEntry>>(emptyList())
    val watchHistory: StateFlow<List<LiveHistoryEntry>> = _watchHistory.asStateFlow()

    @Volatile
    private var localLoaded = false

    fun ensureLocalLoaded() {
        if (localLoaded) return
        synchronized(this) {
            if (localLoaded) return
            _followedAnchors.value = localStore.loadFollows().filter { it.platform == provider.platform }
            _watchHistory.value = localStore.loadHistory().filter { it.platform == provider.platform }
            localLoaded = true
        }
    }

    suspend fun getCategories(forceRefresh: Boolean = false): List<LiveCategory> = withContext(Dispatchers.IO) {
        val now = clockMs()
        if (!forceRefresh && cachedCategories.isNotEmpty() && (now - categoriesFetchedAtMs) < CATEGORY_TTL_MS) {
            return@withContext cachedCategories
        }
        val fresh = provider.getCategories()
        if (fresh.isNotEmpty()) {
            cachedCategories = fresh
            categoriesFetchedAtMs = now
        }
        cachedCategories
    }

    suspend fun getRecommendedRooms(
        page: Int = 1,
        forceRefresh: Boolean = false,
    ): LiveRoomPage = withContext(Dispatchers.IO) {
        ensureLocalLoaded()
        val now = clockMs()
        val cacheKey = "rec:$page"
        if (!forceRefresh) {
            val cached = roomPageCache[cacheKey]
            if (cached != null && (now - cached.fetchedAtMs) < LIVE_LIST_TTL_MS) {
                return@withContext cached.page
            }
        }
        val fetched = provider.getRecommendedRooms(page = page)
        val filtered = fetched.rooms
            .filter { it.roomId.isNotBlank() && it.title.isNotBlank() }
            .distinctBy { it.globalId }
        val ranked = personalizeAndDiversify(filtered, avoidRecent = forceRefresh && page == 1)
        if (page == 1 && ranked.isNotEmpty()) {
            synchronized(lastShownRecRoomIds) {
                if (lastShownRecRoomIds.size > 80) lastShownRecRoomIds.clear()
                ranked.take(12).forEach { lastShownRecRoomIds += it.globalId }
            }
        }
        val result = LiveRoomPage(rooms = ranked, hasMore = fetched.hasMore, nextPage = fetched.nextPage)
        if (ranked.isNotEmpty()) {
            roomPageCache[cacheKey] = CachedRoomPage(result, now)
        }
        result
    }

    suspend fun getCategoryRooms(
        parentAreaId: String,
        areaId: String = "0",
        page: Int = 1,
        forceRefresh: Boolean = false,
    ): LiveRoomPage = withContext(Dispatchers.IO) {
        val now = clockMs()
        val cacheKey = "cat:$parentAreaId:$areaId:$page"
        if (!forceRefresh) {
            val cached = roomPageCache[cacheKey]
            if (cached != null && (now - cached.fetchedAtMs) < LIVE_LIST_TTL_MS) {
                return@withContext cached.page
            }
        }
        val fetched = provider.getCategoryRooms(parentAreaId = parentAreaId, areaId = areaId, page = page)
        val clean = fetched.rooms
            .filter { it.roomId.isNotBlank() && it.title.isNotBlank() }
            .distinctBy { it.globalId }
        val result = LiveRoomPage(rooms = clean, hasMore = fetched.hasMore, nextPage = fetched.nextPage)
        if (clean.isNotEmpty()) {
            roomPageCache[cacheKey] = CachedRoomPage(result, now)
        }
        result
    }

    suspend fun getAccountFollowingLiveRooms(page: Int = 1): LiveRoomPage = withContext(Dispatchers.IO) {
        provider.getAccountFollowingLiveRooms(page = page)
    }

    suspend fun getRoomDetail(roomId: String): LiveRoomDetail = withContext(Dispatchers.IO) {
        provider.getRoomDetail(roomId)
    }

    suspend fun getPlayInfo(realRoomId: String, preferredQn: Int = 0): LivePlayInfo = withContext(Dispatchers.IO) {
        val info = provider.getPlayInfo(realRoomId = realRoomId, preferredQn = preferredQn)
        info.copy(lines = streamSelector.rankLines(info.lines))
    }

    suspend fun getLiveStatus(roomId: String): LiveRoomStatus = withContext(Dispatchers.IO) {
        provider.getLiveStatus(roomId)
    }

    suspend fun searchLive(keyword: String, page: Int = 1): LiveSearchResult = withContext(Dispatchers.IO) {
        provider.searchRoomsAndAnchors(keyword = keyword, page = page)
    }

    fun parseRoomIdFromInput(rawInput: String): String? = provider.parseRoomIdFromInput(rawInput)

    fun createDanmakuClient(): LiveDanmakuClient = provider.createDanmakuClient()

    /**
     * Lightweight idle prefetch of first-page live metadata when user is browsing Little TV video feed.
     * Respects cache TTL so it never fires repeatedly or competes with active playback.
     */
    suspend fun warmUpHomeMetadataIfIdle() = withContext(Dispatchers.IO) {
        val now = clockMs()
        if (cachedCategories.isEmpty() || (now - categoriesFetchedAtMs) >= CATEGORY_TTL_MS) {
            runCatching { getCategories(forceRefresh = false) }
        }
        val cachedRec = roomPageCache["rec:1"]
        if (cachedRec == null || (now - cachedRec.fetchedAtMs) >= LIVE_LIST_TTL_MS) {
            runCatching { getRecommendedRooms(page = 1, forceRefresh = false) }
        }
    }

    // --- Local Anchor Follow & Watch History ---

    fun isAnchorFollowed(roomId: String, platform: LivePlatform = provider.platform): Boolean {
        ensureLocalLoaded()
        val gid = LiveRoom.makeGlobalId(platform, roomId)
        return _followedAnchors.value.any { it.globalId == gid }
    }

    suspend fun toggleLocalFollow(detail: LiveRoomDetail): Boolean = withContext(Dispatchers.IO) {
        ensureLocalLoaded()
        val gid = detail.globalId
        val currentlyFollowed = _followedAnchors.value.any { it.globalId == gid }
        if (currentlyFollowed) {
            localStore.removeFollow(gid)
            _followedAnchors.value = localStore.loadFollows().filter { it.platform == provider.platform }
            false
        } else {
            val now = clockMs()
            localStore.upsertFollow(
                LiveFollowedAnchor(
                    globalId = gid,
                    platform = detail.platform,
                    anchorUid = detail.anchorUid,
                    roomId = detail.roomId,
                    shortId = detail.shortId,
                    anchorName = detail.anchorName.ifBlank { "主播 ${detail.roomId}" },
                    anchorAvatar = detail.anchorAvatar,
                    lastTitle = detail.title,
                    areaName = detail.areaName.ifBlank { detail.parentAreaName },
                    lastLiveStatus = detail.status,
                    followedAtMs = now,
                    lastWatchedAtMs = now,
                )
            )
            _followedAnchors.value = localStore.loadFollows().filter { it.platform == provider.platform }
            true
        }
    }

    suspend fun unfollowAnchor(globalId: String) = withContext(Dispatchers.IO) {
        ensureLocalLoaded()
        localStore.removeFollow(globalId)
        _followedAnchors.value = localStore.loadFollows().filter { it.platform == provider.platform }
    }

    /**
     * Refreshes real live status for locally followed anchors (uses batched API when supported!).
     */
    suspend fun refreshFollowedAnchorStatuses() = withContext(Dispatchers.IO) {
        ensureLocalLoaded()
        val current = _followedAnchors.value.filter { it.platform == provider.platform }.take(50)
        if (current.isEmpty()) return@withContext
        val statuses = runCatching {
            provider.getBatchLiveStatuses(current.map { it.roomId })
        }.getOrDefault(emptyMap())
        for (anchor in current) {
            val status = statuses[anchor.roomId] ?: statuses[anchor.roomId.lowercase()] ?: continue
            localStore.updateFollowStatus(anchor.globalId, status)
        }
        _followedAnchors.value = localStore.loadFollows().filter { it.platform == provider.platform }
    }

    suspend fun recordWatchHistory(detail: LiveRoomDetail) = withContext(Dispatchers.IO) {
        ensureLocalLoaded()
        val now = clockMs()
        localStore.upsertHistory(
            LiveHistoryEntry(
                globalId = detail.globalId,
                platform = detail.platform,
                roomId = detail.roomId,
                anchorUid = detail.anchorUid,
                anchorName = detail.anchorName.ifBlank { "主播 ${detail.roomId}" },
                anchorAvatar = detail.anchorAvatar,
                title = detail.title,
                coverUrl = detail.coverUrl,
                areaName = detail.areaName.ifBlank { detail.parentAreaName },
                watchedAtMs = now,
            )
        )
        localStore.updateFollowStatus(
            globalId = detail.globalId,
            status = detail.status,
            title = detail.title,
            areaName = detail.areaName.ifBlank { detail.parentAreaName },
            watchedAtMs = now,
        )
        _watchHistory.value = localStore.loadHistory().filter { it.platform == provider.platform }
        _followedAnchors.value = localStore.loadFollows().filter { it.platform == provider.platform }
    }

    suspend fun clearWatchHistory() = withContext(Dispatchers.IO) {
        ensureLocalLoaded()
        localStore.clearHistory()
        _watchHistory.value = emptyList()
    }

    private fun personalizeAndDiversify(rooms: List<LiveRoom>, avoidRecent: Boolean): List<LiveRoom> {
        if (rooms.size <= 4) return rooms
        val followedIds = _followedAnchors.value.mapTo(HashSet()) { it.globalId }
        val preferredAreas = _watchHistory.value
            .map { it.areaName }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()
        val recentSet = synchronized(lastShownRecRoomIds) { lastShownRecRoomIds.toSet() }

        return rooms.sortedByDescending { room ->
            var score = kotlin.math.ln(1.0 + room.popularity.coerceAtLeast(0L)) * 6.0
            if (room.globalId in followedIds) score += 28.0
            val areaHits = preferredAreas[room.areaName] ?: 0
            if (areaHits > 0) score += (areaHits.coerceAtMost(4) * 3.5)
            if (avoidRecent && room.globalId in recentSet && room.globalId !in followedIds) {
                score -= 22.0
            }
            score
        }
    }

    companion object {
        private const val CATEGORY_TTL_MS = 30L * 60_000L
        private const val LIVE_LIST_TTL_MS = 2L * 60_000L

        /**
         * Preferred quick-tab ordering matching user browsing habits; matched dynamically against
         * real categories returned by `Area/getList` (ZERO hardcoded area IDs in UI!).
         */
        val PREFERRED_QUICK_AREA_KEYWORDS = listOf(
            "虚拟主播", "手游", "网游", "单机游戏", "娱乐", "音乐", "聊天", "电台", "赛事",
        )
    }
}
