package com.bilipure.music.core.live.youtube

import com.bilipure.music.core.live.LiveAnchor
import com.bilipure.music.core.live.LiveCategory
import com.bilipure.music.core.live.LiveDanmakuClient
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LivePlayInfo
import com.bilipure.music.core.live.LiveProvider
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.live.LiveRoomDetail
import com.bilipure.music.core.live.LiveRoomPage
import com.bilipure.music.core.live.LiveRoomStatus
import com.bilipure.music.core.live.LiveSearchResult
import com.bilipure.music.core.live.NoOpLiveDanmakuClient
import com.bilipure.music.core.video.youtube.YouTubeAuthManager
import com.bilipure.music.core.video.youtube.YouTubeLocalStreamProxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Independent Kotlin YouTube Live (YouTube 直播) provider:
 * - Zero API key required; automatically attaches logged-in Cookie + SAPISIDHASH via [YouTubeAuthManager]
 * - Discovers real currently-live streams via InnerTube `/youtubei/v1/search` with official Live filter (`EgJAAQ==`)
 * - Plays via YouTube's official HTTPS Embed player in [YouTubeLivePlayerScreen] (sharing WebView Cookie session)
 */
class YouTubeLiveProvider(
    private val httpClient: OkHttpClient = YouTubeLocalStreamProxy.sharedUpstreamClient,
) : LiveProvider {

    override val platform: LivePlatform = LivePlatform.YOUTUBE
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    companion object {
        private const val YT_ORIGIN = "https://www.youtube.com"
        private const val LIVE_FILTER_PARAM = "EgJAAQ=="
        private const val WEB_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        private const val IOS_UA =
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
        private val LIVE_URL_REGEX = Regex(
            """(?:youtube\.com/(?:watch\?v=|live/)|youtu\.be/)([A-Za-z0-9_-]{11})""",
            RegexOption.IGNORE_CASE,
        )

        private val LIVE_CATEGORIES = listOf(
            LiveCategory(id = "all", name = "热门直播"),
            LiveCategory(id = "music", name = "音乐电台"),
            LiveCategory(id = "gaming", name = "游戏直播"),
            LiveCategory(id = "vtuber", name = "虚拟主播"),
            LiveCategory(id = "news", name = "新闻资讯"),
            LiveCategory(id = "tech", name = "科技数码"),
        )
    }

    override suspend fun getCategories(): List<LiveCategory> = LIVE_CATEGORIES

    override suspend fun getRecommendedRooms(page: Int): LiveRoomPage = withContext(Dispatchers.IO) {
        val queries = listOf("live stream", "lofi music live", "gaming live", "vtuber live")
        val q = queries[(page - 1).coerceAtLeast(0) % queries.size]
        val rooms = searchLiveStreams(q, limit = 24)
        LiveRoomPage(rooms = rooms, hasMore = page < 4 && rooms.isNotEmpty(), nextPage = page + 1)
    }

    override suspend fun getCategoryRooms(
        parentAreaId: String,
        areaId: String,
        page: Int,
    ): LiveRoomPage = withContext(Dispatchers.IO) {
        val q = when (parentAreaId) {
            "music" -> if (page % 2 == 1) "lofi music live" else "piano jazz music live"
            "gaming" -> if (page % 2 == 1) "gaming live stream" else "valorant minecraft live"
            "vtuber" -> if (page % 2 == 1) "vtuber live hololive" else "虚拟主播 直播"
            "news" -> "news live 24/7"
            "tech" -> "coding AI tech live"
            else -> "live stream"
        }
        val rooms = searchLiveStreams(q, limit = 24)
        LiveRoomPage(rooms = rooms, hasMore = page < 3 && rooms.isNotEmpty(), nextPage = page + 1)
    }

    override suspend fun searchRoomsAndAnchors(keyword: String, page: Int): LiveSearchResult =
        withContext(Dispatchers.IO) {
            val rooms = searchLiveStreams(keyword, limit = 24)
            LiveSearchResult(rooms = rooms, anchors = emptyList(), hasMoreRooms = false)
        }

    override suspend fun searchAnchors(keyword: String, page: Int): Pair<List<LiveAnchor>, Boolean> =
        emptyList<LiveAnchor>() to false

    override suspend fun getRoomDetail(roomId: String): LiveRoomDetail = withContext(Dispatchers.IO) {
        val vid = roomId.trim()
        val payload = """{"videoId":"$vid","context":{"client":{"clientName":"IOS","clientVersion":"20.10.4","deviceMake":"Apple","deviceModel":"iPhone16,2","osName":"iPhone","osVersion":"18.3.2.22D82","hl":"zh-TW","gl":"TW"}},"contentCheckOk":true,"racyCheckOk":true}"""
        val reqBuilder = Request.Builder()
            .url("$YT_ORIGIN/youtubei/v1/player?prettyPrint=false")
            .header("Content-Type", "application/json")
            .header("User-Agent", IOS_UA)
            .header("Origin", YT_ORIGIN)
        val auth = YouTubeAuthManager.getAuthHeaders()
        if (auth.isLoggedIn) {
            reqBuilder.header("Cookie", auth.cookieHeader)
            reqBuilder.header("Authorization", auth.authorizationHeader)
            reqBuilder.header("X-Origin", YT_ORIGIN)
        }
        val body = runCatching {
            httpClient.newCall(reqBuilder.post(payload.toRequestBody(jsonMediaType)).build()).execute().use { r ->
                if (r.isSuccessful) r.body?.string().orEmpty() else ""
            }
        }.getOrDefault("")

        val details = runCatching {
            json.parseToJsonElement(body).jsonObject["videoDetails"]?.jsonObject
        }.getOrNull()

        LiveRoomDetail(
            platform = LivePlatform.YOUTUBE,
            roomId = vid,
            title = details?.str("title").orEmpty(),
            description = details?.str("shortDescription").orEmpty(),
            coverUrl = "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
            anchorName = details?.str("author").orEmpty(),
            areaName = "YouTube Live",
            popularity = details?.longVal("viewCount") ?: 0L,
            status = LiveRoomStatus.LIVE,
            roomUrl = "https://www.youtube.com/watch?v=$vid",
        )
    }

    override suspend fun getPlayInfo(realRoomId: String, preferredQn: Int): LivePlayInfo =
        LivePlayInfo(
            realRoomId = realRoomId,
            status = LiveRoomStatus.LIVE,
            currentQn = 0,
            qualities = emptyList(),
            lines = emptyList(),
        )

    override suspend fun getLiveStatus(roomId: String): LiveRoomStatus = LiveRoomStatus.LIVE

    override fun createDanmakuClient(): LiveDanmakuClient = NoOpLiveDanmakuClient()

    override fun parseRoomIdFromInput(rawInput: String): String? {
        val t = rawInput.trim()
        LIVE_URL_REGEX.find(t)?.let { return it.groupValues[1] }
        return t.takeIf { it.matches(Regex("^[A-Za-z0-9_-]{11}$")) }
    }

    private fun searchLiveStreams(query: String, limit: Int): List<LiveRoom> {
        val q = query.trim().ifBlank { "live" }
        val escaped = q.replace("\\", "\\\\").replace("\"", "\\\"")
        val payload = """{"query":"$escaped","params":"$LIVE_FILTER_PARAM","context":{"client":{"clientName":"WEB","clientVersion":"2.20250101.00.00","hl":"zh-TW","gl":"TW"}}}"""
        val reqBuilder = Request.Builder()
            .url("$YT_ORIGIN/youtubei/v1/search?prettyPrint=false")
            .header("User-Agent", WEB_UA)
            .header("Origin", YT_ORIGIN)
            .header("Content-Type", "application/json")
        val auth = YouTubeAuthManager.getAuthHeaders()
        if (auth.isLoggedIn) {
            reqBuilder.header("Cookie", auth.cookieHeader)
            reqBuilder.header("Authorization", auth.authorizationHeader)
            reqBuilder.header("X-Origin", YT_ORIGIN)
        }
        val body = runCatching {
            httpClient.newCall(reqBuilder.post(payload.toRequestBody(jsonMediaType)).build()).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull() ?: return emptyList()
        val root = runCatching { json.parseToJsonElement(body) }.getOrNull() ?: return emptyList()
        val out = ArrayList<LiveRoom>(limit)
        val seen = HashSet<String>()
        collectLiveRenderers(root, out, seen, limit)
        return out
    }

    private fun collectLiveRenderers(
        elem: JsonElement,
        out: MutableList<LiveRoom>,
        seen: MutableSet<String>,
        limit: Int,
    ) {
        if (out.size >= limit) return
        when (elem) {
            is JsonObject -> {
                val vr = elem["videoRenderer"] as? JsonObject
                if (vr != null) {
                    parseLiveRoom(vr)?.let { room ->
                        if (seen.add(room.roomId)) out += room
                    }
                    if (out.size >= limit) return
                }
                for (v in elem.values) {
                    collectLiveRenderers(v, out, seen, limit)
                    if (out.size >= limit) return
                }
            }
            is JsonArray -> {
                for (child in elem) {
                    collectLiveRenderers(child, out, seen, limit)
                    if (out.size >= limit) return
                }
            }
            else -> Unit
        }
    }

    private fun parseLiveRoom(vr: JsonObject): LiveRoom? {
        val vid = vr.str("videoId")
        if (vid.length != 11) return null
        val title = extractRuns(vr["title"])
        if (title.isBlank()) return null
        val author = extractRuns(vr["ownerText"]).ifBlank { extractRuns(vr["longBylineText"]) }.ifBlank { "YouTube" }
        val viewText = extractRuns(vr["viewCountText"])
        val viewers = parseViewerCount(viewText)
        val thumbs = vr["thumbnail"]?.jsonObject?.get("thumbnails") as? JsonArray
        val cover = (thumbs?.lastOrNull() as? JsonObject)?.str("url").orEmpty()
            .ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" }
        val avatarThumbs = vr["channelThumbnailSupportedRenderers"]?.jsonObject
            ?.get("channelThumbnailWithLinkRenderer")?.jsonObject
            ?.get("thumbnail")?.jsonObject
            ?.get("thumbnails") as? JsonArray
        val avatar = (avatarThumbs?.firstOrNull() as? JsonObject)?.str("url").orEmpty()

        return LiveRoom(
            platform = LivePlatform.YOUTUBE,
            roomId = vid,
            title = title,
            coverUrl = cover,
            anchorName = author,
            anchorAvatar = avatar,
            areaName = "YouTube Live",
            popularity = viewers,
            viewerCount = viewers.takeIf { it > 0L },
            watchedText = viewText,
            status = LiveRoomStatus.LIVE,
        )
    }

    private fun extractRuns(elem: JsonElement?): String {
        val obj = elem as? JsonObject ?: return ""
        obj.str("simpleText").takeIf { it.isNotBlank() }?.let { return it }
        val runs = obj["runs"] as? JsonArray ?: return ""
        return runs.mapNotNull { (it as? JsonObject)?.str("text") }.joinToString("").trim()
    }

    private fun parseViewerCount(raw: String): Long {
        val clean = raw.replace(",", "").replace(" ", "")
        val m = Regex("([0-9]+(?:\\.[0-9]+)?)([万萬KkMm])?").find(clean) ?: return 0L
        val num = m.groupValues[1].toDoubleOrNull() ?: return 0L
        val mult = when (m.groupValues[2]) {
            "万", "萬" -> 10_000.0
            "K", "k" -> 1_000.0
            "M", "m" -> 1_000_000.0
            else -> 1.0
        }
        return (num * mult).toLong()
    }

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

    private fun JsonObject.longVal(key: String): Long =
        (this[key] as? JsonPrimitive)?.longOrNull
            ?: (this[key] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()
            ?: 0L
}
