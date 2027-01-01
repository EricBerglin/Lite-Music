package com.bilipure.music.core.live

import kotlinx.serialization.Serializable

/**
 * Extensible live-streaming platform identifier.
 * Phase 1 implements Bilibili Live only; additional platforms can be registered later
 * without touching UI or playback layers.
 */
@Serializable
enum class LivePlatform(
    val id: String,
    val displayName: String,
) {
    BILIBILI("bilibili", "哔哩哔哩"),
    DOUYIN("douyin", "抖音"),
    HUYA("huya", "虎牙"),
    DOUYU("douyu", "斗鱼"),
    ACFUN("acfun", "A站"),
    YOUTUBE("youtube", "YouTube"),
    TWITCH("twitch", "Twitch");

    companion object {
        fun fromId(raw: String?): LivePlatform =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: BILIBILI
    }
}

/**
 * Platform-independent live playback adapter strategy:
 * - [NativeStream]: Direct Media3 ExoPlayer playback (Bilibili DASH/HLS/FLV)
 * - [OfficialEmbed]: Official HTTPS Interactive Embed (Twitch `player.twitch.tv/js/embed/v1.js`)
 * - [OfficialWebPage]: Official mobile web channel fallback inside WebView / built-in browser
 */
sealed class LivePlaybackMode {
    data class NativeStream(
        val playInfo: LivePlayInfo,
    ) : LivePlaybackMode()

    data class OfficialEmbed(
        val channelLogin: String,
        val embedUrl: String,
        val parentDomain: String,
        val officialChannelUrl: String,
    ) : LivePlaybackMode()

    data class OfficialWebPage(
        val channelLogin: String,
        val officialChannelUrl: String,
        val fallbackReason: String = "",
    ) : LivePlaybackMode()
}

@Serializable
enum class LiveRoomStatus(val code: Int, val labelZh: String) {
    OFFLINE(0, "未开播"),
    LIVE(1, "直播中"),
    ROUND(2, "轮播中"),
    UNKNOWN(-1, "状态未知");

    val isLive: Boolean get() = this == LIVE

    companion object {
        fun fromBiliCode(code: Int): LiveRoomStatus = when (code) {
            1 -> LIVE
            2 -> ROUND
            0 -> OFFLINE
            else -> UNKNOWN
        }
    }
}

@Serializable
enum class LiveStreamProtocol(val id: String, val label: String) {
    HLS_FMP4("hls_fmp4", "HLS-fMP4"),
    HLS_TS("hls_ts", "HLS-TS"),
    HTTP_FLV("http_flv", "HTTP-FLV");

    val isHls: Boolean get() = this == HLS_FMP4 || this == HLS_TS
}

@Serializable
enum class LiveErrorKind(val userMessage: String) {
    NETWORK_UNAVAILABLE("当前网络不可用，请检查网络连接后重试"),
    NOT_LIVE("主播暂未开播"),
    ENDED("当前直播已结束"),
    ROOM_NOT_FOUND("未找到该直播间"),
    ACCESS_RESTRICTED("该直播间暂时受限或需要登录查看"),
    QUALITY_UNAVAILABLE("当前清晰度暂不可用，已尝试切换"),
    STREAM_EXPIRED("直播播放地址已过期，正在重新获取"),
    LINE_ERROR("当前播放线路异常，正在切换其他线路"),
    RATE_LIMITED("请求过于频繁，请稍后重试"),
    DANMAKU_ERROR("实时弹幕连接中断，不影响观看画面"),
    CODEC_UNSUPPORTED("当前设备不支持该视频编码，正在切换兼容线路"),
    SERVICE_NOT_CONFIGURED("尚未配置 Twitch 服务端地址（部署 Cloudflare Worker 后填入即可免登录浏览）"),
}

@Serializable
data class LiveSubCategory(
    val id: String,
    val parentId: String,
    val name: String,
    val parentName: String = "",
    val picUrl: String = "",
)

@Serializable
data class LiveCategory(
    val id: String,
    val name: String,
    val children: List<LiveSubCategory> = emptyList(),
)

/**
 * Unified Live Room summary card model.
 * - `globalId` uses `${platform.id}:$roomId` for cross-platform uniqueness.
 * - `popularity` strictly represents platform popularity/heat value (热度/人气), NEVER forged as exact online viewer count.
 * - `watchedText` holds platform-supplied text like `"2.3万人看过"` when returned by the API.
 */
@Serializable
data class LiveRoom(
    val platform: LivePlatform = LivePlatform.BILIBILI,
    val roomId: String,
    val shortId: String = "",
    val title: String,
    val coverUrl: String,
    val anchorName: String,
    val anchorAvatar: String = "",
    val anchorUid: Long = 0L,
    val parentAreaId: String = "",
    val parentAreaName: String = "",
    val areaId: String = "",
    val areaName: String = "",
    val popularity: Long = 0L,
    val watchedText: String = "",
    val status: LiveRoomStatus = LiveRoomStatus.LIVE,
    val isPortrait: Boolean = false,
    val language: String = "",
    val viewerCount: Long? = null,
    val channelLogin: String = "",
) {
    val globalId: String get() = makeGlobalId(platform, roomId)

    companion object {
        fun makeGlobalId(platform: LivePlatform, roomId: String): String = "${platform.id}:${roomId.trim()}"
    }
}

@Serializable
data class LiveAnchor(
    val platform: LivePlatform = LivePlatform.BILIBILI,
    val uid: Long = 0L,
    val roomId: String,
    val name: String,
    val avatarUrl: String = "",
    val isLive: Boolean = false,
    val areaName: String = "",
    val fansCount: Long? = null,
    val liveTitle: String = "",
) {
    val globalId: String get() = LiveRoom.makeGlobalId(platform, roomId)
}

@Serializable
data class LiveDanmakuHost(
    val host: String,
    val wssPort: Int = 443,
)

@Serializable
data class HuyaDanmakuSessionInfo(
    val inputRoomId: String,
    val profileRoomId: String = "",
    val presenterUid: Long = 0L,
    val ayyuid: Long = 0L,
    val topChannelId: Long = 0L,
    val subChannelId: Long = 0L,
    val identitySource: String = "profileRoom",
) {
    val effectiveAyyuid: Long get() = ayyuid.takeIf { it > 0L } ?: presenterUid
    val effectiveTopSid: Long get() = topChannelId.takeIf { it > 0L } ?: presenterUid
    val effectiveSubSid: Long get() = subChannelId.takeIf { it > 0L } ?: effectiveTopSid
    val isComplete: Boolean get() = effectiveAyyuid > 0L && effectiveTopSid > 0L && effectiveSubSid > 0L
}

@Serializable
data class LiveDanmakuAuth(
    val realRoomId: Long,
    val uid: Long = 0L,
    val token: String = "",
    val buvid: String = "",
    val hosts: List<LiveDanmakuHost> = emptyList(),
    val huyaSession: HuyaDanmakuSessionInfo? = null,
)

@Serializable
data class LiveRoomDetail(
    val platform: LivePlatform = LivePlatform.BILIBILI,
    val roomId: String,
    val shortId: String = "",
    val title: String,
    val description: String = "",
    val coverUrl: String = "",
    val anchorUid: Long = 0L,
    val anchorName: String = "",
    val anchorAvatar: String = "",
    val parentAreaId: String = "",
    val parentAreaName: String = "",
    val areaId: String = "",
    val areaName: String = "",
    val popularity: Long = 0L,
    val watchedText: String = "",
    val status: LiveRoomStatus = LiveRoomStatus.UNKNOWN,
    val liveStartTimeSec: Long = 0L,
    val isPortrait: Boolean = false,
    val roomUrl: String = "",
    val danmakuAuth: LiveDanmakuAuth? = null,
    val language: String = "",
    val viewerCount: Long? = null,
    val channelLogin: String = "",
) {
    val globalId: String get() = LiveRoom.makeGlobalId(platform, roomId)
}

@Serializable
data class LivePlayQuality(
    val qn: Int,
    val label: String,
)

@Serializable
data class LiveStreamLine(
    val id: String,
    val label: String,
    val url: String,
    val host: String,
    val protocol: LiveStreamProtocol,
    val codec: String,
    val qn: Int,
    val isMcdn: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
)

@Serializable
data class LivePlayInfo(
    val realRoomId: String,
    val status: LiveRoomStatus,
    val currentQn: Int,
    val qualities: List<LivePlayQuality>,
    val lines: List<LiveStreamLine>,
    val fetchedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class LiveRoomPage(
    val rooms: List<LiveRoom>,
    val hasMore: Boolean,
    val nextPage: Int = 2,
)

@Serializable
data class LiveSearchResult(
    val rooms: List<LiveRoom>,
    val anchors: List<LiveAnchor>,
    val hasMoreRooms: Boolean = false,
    val hasMoreAnchors: Boolean = false,
)

enum class LiveDanmakuKind {
    CHAT,
    POPULARITY,
    STREAM_STARTED,
    STREAM_ENDED,
    SYSTEM_NOTICE,
}

data class LiveDanmakuMessage(
    val id: Long,
    val kind: LiveDanmakuKind = LiveDanmakuKind.CHAT,
    val userName: String = "",
    val text: String = "",
    val colorRgb: Int = 0xFFFFFF,
    val medalName: String = "",
    val medalLevel: Int = 0,
    val guardLevel: Int = 0,
    val popularity: Long = 0L,
    val receivedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class LiveDanmakuConfig(
    val enabled: Boolean = true,
    val fontScale: Float = 1.0f,
    val opacity: Float = 0.88f,
    val speedMultiplier: Float = 1.0f,
    val areaFraction: Float = 0.45f,
    val maxActiveCount: Int = 40,
    val dedupEnabled: Boolean = true,
    val blockedKeywords: List<String> = emptyList(),
)

@Serializable
data class LiveFollowedAnchor(
    val globalId: String,
    val platform: LivePlatform = LivePlatform.BILIBILI,
    val anchorUid: Long = 0L,
    val roomId: String,
    val shortId: String = "",
    val anchorName: String,
    val anchorAvatar: String = "",
    val lastTitle: String = "",
    val areaName: String = "",
    val lastLiveStatus: LiveRoomStatus = LiveRoomStatus.UNKNOWN,
    val followedAtMs: Long = 0L,
    val lastWatchedAtMs: Long = 0L,
)

@Serializable
data class LiveHistoryEntry(
    val globalId: String,
    val platform: LivePlatform = LivePlatform.BILIBILI,
    val roomId: String,
    val anchorUid: Long = 0L,
    val anchorName: String,
    val anchorAvatar: String = "",
    val title: String,
    val coverUrl: String = "",
    val areaName: String = "",
    val watchedAtMs: Long = 0L,
)
