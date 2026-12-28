package com.bilipure.music.core.live.twitch

import com.bilipure.music.core.ai.DeepSeekClient
import com.bilipure.music.core.live.LiveAnchor
import com.bilipure.music.core.live.LiveCategory
import com.bilipure.music.core.live.LiveDanmakuAuth
import com.bilipure.music.core.live.LiveDanmakuClient
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LivePlayInfo
import com.bilipure.music.core.live.LivePlaybackMode
import com.bilipure.music.core.live.LiveProvider
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.live.LiveRoomDetail
import com.bilipure.music.core.live.LiveRoomPage
import com.bilipure.music.core.live.LiveRoomStatus
import com.bilipure.music.core.live.LiveSearchResult
import java.util.concurrent.ConcurrentHashMap

/**
 * Completely isolated Twitch Live Provider backed by MikuMiku's Cloudflare Workers Helix Gateway:
 * - Implements [LiveProvider] seamlessly alongside [BiliLiveProvider]
 * - Supports guest browsing (no Twitch login, no client-side API key)
 * - Short-TTL caches (streams 45s, games 15m) + independent cursor pagination per tab & language
 * - Resolves compliant [LivePlaybackMode.OfficialEmbed] / [LivePlaybackMode.OfficialWebPage] (NEVER forges HLS URLs!)
 */
class TwitchProvider(
    val apiService: TwitchApiService,
    private val deepSeekClient: DeepSeekClient? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) : LiveProvider {

    override val platform: LivePlatform = LivePlatform.TWITCH

    @Volatile
    var activeLanguageFilter: TwitchLanguageFilter = TwitchLanguageFilter.ALL

    private val nextCursors = ConcurrentHashMap<String, String>()
    private val streamCache = ConcurrentHashMap<String, Pair<Long, LiveRoomPage>>()

    @Volatile
    private var cachedGames: Pair<Long, List<TwitchGameItem>>? = null

    fun clearPaginationAndCache() {
        nextCursors.clear()
        streamCache.clear()
    }

    fun resolvePlaybackMode(
        channelLogin: String,
        webViewSupportsEmbed: Boolean = true,
        startMode: TwitchEmbedStartMode = TwitchEmbedStartMode.MUTED_AUTOPLAY,
        qualityPreference: TwitchQualityPreference = TwitchQualityPreference.AUTO,
        initialMuted: Boolean = startMode.muted,
    ): LivePlaybackMode =
        TwitchPlaybackAdapter.resolvePlaybackMode(
            channelLogin = channelLogin,
            workerBaseUrl = apiService.currentBaseUrl(),
            webViewSupportsEmbed = webViewSupportsEmbed,
            startMode = startMode,
            qualityPreference = qualityPreference,
            initialMuted = initialMuted,
        )

    override suspend fun getCategories(): List<LiveCategory> {
        val games = getTopGames(forceRefresh = false)
        return TwitchCategoryMapper.toLiveCategories(games)
    }

    suspend fun getTopGames(forceRefresh: Boolean = false): List<TwitchGameItem> {
        val now = clockMs()
        val cached = cachedGames
        if (!forceRefresh && cached != null && (now - cached.first) < GAMES_CACHE_TTL_MS) {
            return cached.second
        }
        val (games, _) = apiService.getTopGames(first = 40)
        if (games.isNotEmpty()) {
            cachedGames = now to games
        }
        return games
    }

    override suspend fun getRecommendedRooms(page: Int): LiveRoomPage =
        fetchStreamsFiltered(
            scopeKey = "rec:${activeLanguageFilter.id}",
            gameId = null,
            languageFilter = activeLanguageFilter,
            page = page,
            gamesOnly = false,
            vtuberSearch = false,
        )

    override suspend fun getCategoryRooms(
        parentAreaId: String,
        areaId: String,
        page: Int,
    ): LiveRoomPage {
        val effectiveId = areaId.takeIf { it.isNotBlank() && it != "0" } ?: parentAreaId
        return when (effectiveId) {
            TwitchCategoryMapper.SPECIAL_TAB_GAMES -> fetchStreamsFiltered(
                scopeKey = "games:${activeLanguageFilter.id}",
                gameId = null,
                languageFilter = activeLanguageFilter,
                page = page,
                gamesOnly = true,
                vtuberSearch = false,
            )
            TwitchCategoryMapper.SPECIAL_TAB_VTUBER -> fetchStreamsFiltered(
                scopeKey = "vtuber:${activeLanguageFilter.id}",
                gameId = null,
                languageFilter = activeLanguageFilter,
                page = page,
                gamesOnly = false,
                vtuberSearch = true,
            )
            else -> fetchStreamsFiltered(
                scopeKey = "cat:$effectiveId:${activeLanguageFilter.id}",
                gameId = effectiveId,
                languageFilter = activeLanguageFilter,
                page = page,
                gamesOnly = false,
                vtuberSearch = false,
            )
        }
    }

    private suspend fun fetchStreamsFiltered(
        scopeKey: String,
        gameId: String?,
        languageFilter: TwitchLanguageFilter,
        page: Int,
        gamesOnly: Boolean,
        vtuberSearch: Boolean,
    ): LiveRoomPage {
        val now = clockMs()
        val cacheKey = "$scopeKey:p$page"
        if (page == 1) {
            streamCache[cacheKey]?.let { (ts, cachedPage) ->
                if ((now - ts) < STREAMS_CACHE_TTL_MS) return cachedPage
            }
            nextCursors.remove(scopeKey)
        }

        val cursor = if (page > 1) nextCursors[scopeKey] else null
        if (page > 1 && cursor.isNullOrBlank()) {
            return LiveRoomPage(emptyList(), hasMore = false, nextPage = page)
        }

        val (rawRooms, nextCursor) = if (vtuberSearch) {
            val (channels, next) = apiService.searchChannels(
                query = "VTuber",
                liveOnly = true,
                first = 24,
                after = cursor,
            )
            // Enrich searched live channels with live viewer counts & thumbnails via /streams
            val logins = channels.map { it.broadcasterLogin }.distinct().take(40)
            val liveStreams = if (logins.isNotEmpty()) {
                runCatching { apiService.getStreams(userLogins = logins, first = 40).first }.getOrDefault(emptyList())
            } else emptyList()
            val byLogin = liveStreams.associateBy { it.userLogin }
            val mapped = channels.map { ch ->
                val s = byLogin[ch.broadcasterLogin]
                if (s != null) {
                    streamToLiveRoom(s)
                } else {
                    LiveRoom(
                        platform = LivePlatform.TWITCH,
                        roomId = ch.broadcasterLogin,
                        channelLogin = ch.broadcasterLogin,
                        title = ch.title.ifBlank { ch.displayName },
                        coverUrl = ch.thumbnailUrl,
                        anchorName = ch.displayName,
                        anchorAvatar = ch.thumbnailUrl,
                        anchorUid = ch.id.toLongOrNull() ?: 0L,
                        areaId = ch.gameId,
                        areaName = ch.gameName.ifBlank { "VTuber" },
                        status = if (ch.isLive) LiveRoomStatus.LIVE else LiveRoomStatus.OFFLINE,
                        language = ch.language,
                    )
                }
            }
            mapped to next
        } else {
            val (streams, next) = apiService.getStreams(
                gameId = gameId,
                language = languageFilter.apiCode,
                first = if (gamesOnly || languageFilter == TwitchLanguageFilter.OTHER) 36 else 24,
                after = cursor,
            )
            streams.map { streamToLiveRoom(it) } to next
        }

        val filtered = rawRooms.filter { room ->
            val passGame = !gamesOnly || TwitchCategoryMapper.isGameCategory(room.areaId)
            val passLang = when (languageFilter) {
                TwitchLanguageFilter.ALL -> true
                TwitchLanguageFilter.OTHER -> room.language.lowercase() !in TwitchLanguageFilter.MAJOR_CODES
                else -> languageFilter.apiCode == null || room.language.equals(languageFilter.apiCode, ignoreCase = true)
            }
            passGame && passLang
        }.distinctBy { it.globalId }

        if (!nextCursor.isNullOrBlank()) {
            nextCursors[scopeKey] = nextCursor
        } else {
            nextCursors.remove(scopeKey)
        }

        val result = LiveRoomPage(
            rooms = filtered,
            hasMore = !nextCursor.isNullOrBlank(),
            nextPage = page + 1,
        )
        if (page == 1 && filtered.isNotEmpty()) {
            streamCache[cacheKey] = now to result
        }
        return result
    }

    override suspend fun searchRoomsAndAnchors(keyword: String, page: Int): LiveSearchResult {
        val clean = keyword.trim()
        if (clean.isBlank()) return LiveSearchResult(emptyList(), emptyList())
        val (channels, cursor) = apiService.searchChannels(query = clean, liveOnly = false, first = 24)
        val liveLogins = channels.filter { it.isLive }.map { it.broadcasterLogin }.distinct().take(40)
        val liveStreams = if (liveLogins.isNotEmpty()) {
            runCatching { apiService.getStreams(userLogins = liveLogins, first = 40).first }.getOrDefault(emptyList())
        } else emptyList()
        val liveByLogin = liveStreams.associateBy { it.userLogin }

        val rooms = channels.filter { it.isLive }.map { ch ->
            liveByLogin[ch.broadcasterLogin]?.let { streamToLiveRoom(it) } ?: LiveRoom(
                platform = LivePlatform.TWITCH,
                roomId = ch.broadcasterLogin,
                channelLogin = ch.broadcasterLogin,
                title = ch.title.ifBlank { ch.displayName },
                coverUrl = ch.thumbnailUrl,
                anchorName = ch.displayName,
                anchorAvatar = ch.thumbnailUrl,
                anchorUid = ch.id.toLongOrNull() ?: 0L,
                areaId = ch.gameId,
                areaName = ch.gameName,
                status = LiveRoomStatus.LIVE,
                language = ch.language,
            )
        }
        val anchors = channels.map { ch ->
            LiveAnchor(
                platform = LivePlatform.TWITCH,
                uid = ch.id.toLongOrNull() ?: 0L,
                roomId = ch.broadcasterLogin,
                name = ch.displayName,
                avatarUrl = ch.thumbnailUrl,
                isLive = ch.isLive,
                areaName = ch.gameName,
                liveTitle = ch.title,
            )
        }
        return LiveSearchResult(
            rooms = rooms,
            anchors = anchors,
            hasMoreRooms = !cursor.isNullOrBlank(),
            hasMoreAnchors = !cursor.isNullOrBlank(),
        )
    }

    override suspend fun searchAnchors(keyword: String, page: Int): Pair<List<LiveAnchor>, Boolean> {
        val res = searchRoomsAndAnchors(keyword, page)
        return res.anchors to res.hasMoreAnchors
    }

    override suspend fun getRoomDetail(roomId: String): LiveRoomDetail {
        val login = TwitchPlaybackAdapter.normalizeChannelLogin(roomId)
        val streams = runCatching { apiService.getStreams(userLogins = listOf(login), first = 1).first }.getOrDefault(emptyList())
        val activeStream = streams.firstOrNull()
        val user = runCatching { apiService.getUsers(logins = listOf(login)).firstOrNull() }.getOrNull()
        val channelInfo = if (user != null) {
            runCatching { apiService.getChannels(listOf(user.id)).firstOrNull() }.getOrNull()
        } else null

        val status = if (activeStream != null) LiveRoomStatus.LIVE else LiveRoomStatus.OFFLINE
        val title = activeStream?.title?.ifBlank { channelInfo?.title } ?: channelInfo?.title ?: login
        val areaName = activeStream?.gameName?.ifBlank { channelInfo?.gameName } ?: channelInfo?.gameName.orEmpty()
        val areaId = activeStream?.gameId?.ifBlank { channelInfo?.gameId } ?: channelInfo?.gameId.orEmpty()
        val avatar = user?.profileImageUrl?.ifBlank { activeStream?.profileImageUrl } ?: activeStream?.profileImageUrl.orEmpty()
        val cover = activeStream?.thumbnailUrl?.takeIf { it.isNotBlank() }
            ?.let { TwitchCategoryMapper.resolveThumbnailUrl(it, 854, 480) }
            ?: user?.offlineImageUrl.orEmpty()

        return LiveRoomDetail(
            platform = LivePlatform.TWITCH,
            roomId = login,
            channelLogin = login,
            title = title,
            description = user?.description.orEmpty(),
            coverUrl = cover,
            anchorUid = (activeStream?.userId ?: user?.id)?.toLongOrNull() ?: 0L,
            anchorName = activeStream?.userName?.ifBlank { user?.displayName } ?: user?.displayName ?: login,
            anchorAvatar = avatar,
            areaId = areaId,
            areaName = areaName,
            popularity = activeStream?.viewerCount ?: 0L,
            viewerCount = activeStream?.viewerCount,
            status = status,
            language = activeStream?.language?.ifBlank { channelInfo?.broadcasterLanguage } ?: channelInfo?.broadcasterLanguage.orEmpty(),
            roomUrl = TwitchPlaybackAdapter.officialChannelUrl(login),
            danmakuAuth = LiveDanmakuAuth(realRoomId = 0L, token = login),
        )
    }

    /**
     * Twitch Helix API does NOT provide raw HLS URLs.
     * Call [resolvePlaybackMode] instead for official Twitch Interactive Embed / Official Web Page!
     */
    override suspend fun getPlayInfo(realRoomId: String, preferredQn: Int): LivePlayInfo {
        val status = runCatching { getLiveStatus(realRoomId) }.getOrDefault(LiveRoomStatus.UNKNOWN)
        return LivePlayInfo(
            realRoomId = TwitchPlaybackAdapter.normalizeChannelLogin(realRoomId),
            status = status,
            currentQn = 0,
            qualities = emptyList(),
            lines = emptyList(),
        )
    }

    override suspend fun getLiveStatus(roomId: String): LiveRoomStatus {
        val login = TwitchPlaybackAdapter.normalizeChannelLogin(roomId)
        val statuses = apiService.getBatchStatuses(listOf(login))
        val match = statuses.firstOrNull { it.userLogin.equals(login, ignoreCase = true) }
        return if (match?.isLive == true) LiveRoomStatus.LIVE else LiveRoomStatus.OFFLINE
    }

    override suspend fun getBatchLiveStatuses(roomIds: List<String>): Map<String, LiveRoomStatus> {
        val cleanLogins = roomIds.map { TwitchPlaybackAdapter.normalizeChannelLogin(it) }
            .filter { TwitchPlaybackAdapter.isValidChannelLogin(it) }
            .distinct()
            .take(50)
        if (cleanLogins.isEmpty()) return emptyMap()
        val statuses = apiService.getBatchStatuses(cleanLogins)
        val byLogin = statuses.associateBy { it.userLogin }
        return cleanLogins.associateWith { login ->
            if (byLogin[login]?.isLive == true) LiveRoomStatus.LIVE else LiveRoomStatus.OFFLINE
        }
    }

    override fun createDanmakuClient(): LiveDanmakuClient = TwitchChatClient(deepSeekClient)

    fun createTwitchChatClient(): TwitchChatClient = TwitchChatClient(deepSeekClient)

    override fun parseRoomIdFromInput(rawInput: String): String? =
        TwitchPlaybackAdapter.parseChannelLoginFromInput(rawInput)

    private fun streamToLiveRoom(s: TwitchStreamItem): LiveRoom = LiveRoom(
        platform = LivePlatform.TWITCH,
        roomId = s.userLogin,
        channelLogin = s.userLogin,
        title = s.title.ifBlank { s.userName },
        coverUrl = TwitchCategoryMapper.resolveThumbnailUrl(s.thumbnailUrl, 640, 360),
        anchorName = s.userName,
        anchorAvatar = s.profileImageUrl,
        anchorUid = s.userId.toLongOrNull() ?: 0L,
        areaId = s.gameId,
        areaName = s.gameName,
        popularity = s.viewerCount,
        viewerCount = s.viewerCount,
        status = LiveRoomStatus.LIVE,
        language = s.language,
    )

    companion object {
        private const val STREAMS_CACHE_TTL_MS = 45_000L
        private const val GAMES_CACHE_TTL_MS = 15L * 60_000L
    }
}
