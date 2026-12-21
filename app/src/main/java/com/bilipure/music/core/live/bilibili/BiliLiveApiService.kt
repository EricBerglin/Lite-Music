package com.bilipure.music.core.live.bilibili

import com.bilipure.music.core.live.LiveAnchor
import com.bilipure.music.core.live.LiveCategory
import com.bilipure.music.core.live.LiveDanmakuAuth
import com.bilipure.music.core.live.LiveDanmakuHost
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LivePlayInfo
import com.bilipure.music.core.live.LivePlayQuality
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.live.LiveRoomDetail
import com.bilipure.music.core.live.LiveRoomPage
import com.bilipure.music.core.live.LiveRoomStatus
import com.bilipure.music.core.live.LiveSearchResult
import com.bilipure.music.core.live.LiveStreamLine
import com.bilipure.music.core.live.LiveStreamProtocol
import com.bilipure.music.core.live.LiveSubCategory
import com.bilipure.music.core.network.BiliApiException
import com.bilipure.music.core.network.BiliHttpClient
import com.bilipure.music.core.network.asArr
import com.bilipure.music.core.network.asObj
import com.bilipure.music.core.network.int
import com.bilipure.music.core.network.long
import com.bilipure.music.core.network.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.net.URI

/**
 * Native Kotlin Bilibili Live API Client:
 * - Reuses MikuMiku's existing [BiliHttpClient], [BiliCookieJar] (logged-in & guest `buvid3`/`buvid4`),
 *   and WBI signer WITHOUT modifying any music/article/video cookie behavior.
 * - Warms up `live.bilibili.com` session cookies and caches `w_webid` (`access_id`) on demand so guest
 *   requests to `getListByArea` and `second/getList` succeed reliably.
 * - Never sends Bilibili account cookies to third-party playback CDN hosts (delegates stream reads to
 *   [BiliHttpClient.liveStreamClient]).
 */
class BiliLiveApiService(
    private val http: BiliHttpClient,
) {
    private val liveBootstrapMutex = Mutex()

    @Volatile
    private var liveSessionWarmed = false

    @Volatile
    private var cachedAccessId: String = ""

    @Volatile
    private var accessIdFetchedAtMs: Long = 0L

    fun isLoggedIn(): Boolean = http.cookieJar.isLoggedIn()

    fun currentUserMid(): Long = http.cookieJar.dedeUserId()

    private suspend fun ensureLiveSessionReady() = withContext(Dispatchers.IO) {
        if (liveSessionWarmed) return@withContext
        liveBootstrapMutex.withLock {
            if (liveSessionWarmed) return@withLock
            http.bootstrapDevice(forceRefresh = false)
            runCatching {
                val req = Request.Builder()
                    .url(LIVE_ORIGIN)
                    .header("User-Agent", BiliHttpClient.DESKTOP_UA)
                    .header("Referer", LIVE_REFERER)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .get()
                    .build()
                http.apiClient.newCall(req).execute().use { resp ->
                    resp.body?.close()
                }
            }
            liveSessionWarmed = true
        }
    }

    private suspend fun getAccessId(): String = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (cachedAccessId.isNotBlank() && (now - accessIdFetchedAtMs) < ACCESS_ID_TTL_MS) {
            return@withContext cachedAccessId
        }
        ensureLiveSessionReady()
        liveBootstrapMutex.withLock {
            val lockedNow = System.currentTimeMillis()
            if (cachedAccessId.isNotBlank() && (lockedNow - accessIdFetchedAtMs) < ACCESS_ID_TTL_MS) {
                return@withLock cachedAccessId
            }
            val parsed = runCatching {
                val req = Request.Builder()
                    .url("https://live.bilibili.com/lol")
                    .header("User-Agent", BiliHttpClient.DESKTOP_UA)
                    .header("Referer", LIVE_REFERER)
                    .get()
                    .build()
                http.apiClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use ""
                    val html = resp.body?.string().orEmpty()
                    ACCESS_ID_REGEX.find(html)?.groupValues?.getOrNull(1)?.replace("\\", "").orEmpty()
                }
            }.getOrDefault("")
            if (parsed.isNotBlank()) {
                cachedAccessId = parsed
                accessIdFetchedAtMs = lockedNow
            }
            cachedAccessId
        }
    }

    suspend fun fetchAreas(): List<LiveCategory> {
        ensureLiveSessionReady()
        val root = http.getBiliJson(
            baseUrl = "https://api.live.bilibili.com/room/v1/Area/getList",
            params = mapOf("need_entrance" to "1", "parent_id" to "0"),
            signed = false,
            referer = LIVE_REFERER,
            origin = LIVE_ORIGIN,
        )
        return parseAreasJson(root)
    }

    suspend fun fetchRecommendedRooms(page: Int = 1, pageSize: Int = 24): LiveRoomPage {
        ensureLiveSessionReady()
        val safePage = page.coerceAtLeast(1)
        val root = http.getBiliJson(
            baseUrl = "https://api.live.bilibili.com/xlive/web-interface/v1/second/getListByArea",
            params = mapOf(
                "platform" to "web",
                "sort" to "online",
                "page_size" to pageSize.coerceIn(10, 30).toString(),
                "page" to safePage.toString(),
            ),
            signed = true,
            referer = LIVE_REFERER,
            origin = LIVE_ORIGIN,
        )
        return parseRoomListJson(root, page = safePage)
    }

    suspend fun fetchCategoryRooms(
        parentAreaId: String,
        areaId: String = "0",
        page: Int = 1,
    ): LiveRoomPage {
        ensureLiveSessionReady()
        val safePage = page.coerceAtLeast(1)
        val params = LinkedHashMap<String, String>().apply {
            put("platform", "web")
            put("parent_area_id", parentAreaId)
            put("area_id", areaId.ifBlank { "0" })
            put("sort_type", "")
            put("page", safePage.toString())
            val webId = getAccessId()
            if (webId.isNotBlank()) put("w_webid", webId)
        }
        val root = http.getBiliJson(
            baseUrl = "https://api.live.bilibili.com/xlive/web-interface/v1/second/getList",
            params = params,
            signed = true,
            referer = LIVE_REFERER,
            origin = LIVE_ORIGIN,
        )
        return parseRoomListJson(root, page = safePage)
    }

    suspend fun fetchRoomDetail(roomId: String): LiveRoomDetail {
        ensureLiveSessionReady()
        val cleanId = roomId.trim()
        val root = runCatching {
            http.getBiliJson(
                baseUrl = "https://api.live.bilibili.com/xlive/web-room/v1/index/getInfoByRoom",
                params = mapOf("room_id" to cleanId),
                signed = true,
                referer = "$LIVE_ORIGIN/$cleanId",
                origin = LIVE_ORIGIN,
            )
        }.getOrElse { firstErr ->
            // Fallback to classic Room/get_info when getInfoByRoom fails transiently
            val fallbackRoot = http.getBiliJson(
                baseUrl = "https://api.live.bilibili.com/room/v1/Room/get_info",
                params = mapOf("room_id" to cleanId),
                signed = false,
                referer = "$LIVE_ORIGIN/$cleanId",
                origin = LIVE_ORIGIN,
            )
            val fallbackDetail = parseLegacyRoomInfoJson(fallbackRoot, cleanId)
                ?: throw firstErr
            val dmAuth = runCatching { fetchDanmuAuth(fallbackDetail.roomId) }.getOrNull()
            return fallbackDetail.copy(danmakuAuth = dmAuth)
        }

        val detail = parseRoomDetailJson(root, requestedId = cleanId)
            ?: throw BiliApiException(-404, "未找到该直播间")

        // Fetch danmaku connection parameters independently so a danmaku auth glitch never blocks video playback!
        val dmAuth = runCatching { fetchDanmuAuth(detail.roomId) }.getOrNull()
        return detail.copy(danmakuAuth = dmAuth)
    }

    suspend fun fetchDanmuAuth(realRoomId: String): LiveDanmakuAuth? {
        ensureLiveSessionReady()
        val ridLong = realRoomId.trim().toLongOrNull() ?: return null
        val root = http.getBiliJson(
            baseUrl = "https://api.live.bilibili.com/xlive/web-room/v1/index/getDanmuInfo",
            params = mapOf("id" to realRoomId.trim(), "type" to "0"),
            signed = true,
            referer = "$LIVE_ORIGIN/${realRoomId.trim()}",
            origin = LIVE_ORIGIN,
        )
        return parseDanmuInfoJson(
            root = root,
            realRoomId = ridLong,
            uid = http.cookieJar.dedeUserId(),
            buvid = http.cookieJar.getCookie("buvid3").orEmpty(),
        )
    }

    suspend fun fetchRoomPlayInfo(
        realRoomId: String,
        preferredQn: Int = 0,
    ): LivePlayInfo {
        ensureLiveSessionReady()
        val cleanId = realRoomId.trim()
        val params = LinkedHashMap<String, String>().apply {
            put("room_id", cleanId)
            put("protocol", "0,1") // 0 = http_stream (FLV), 1 = http_hls (fMP4 / TS)
            put("format", "0,1,2") // 0 = flv, 1 = ts, 2 = fmp4
            put("codec", "0,1")    // 0 = avc, 1 = hevc
            put("platform", "web")
            if (preferredQn > 0) {
                put("qn", preferredQn.toString())
            } else {
                put("qn", if (isLoggedIn()) "10000" else "250")
            }
        }
        val root = http.getBiliJson(
            baseUrl = "https://api.live.bilibili.com/xlive/web-room/v2/index/getRoomPlayInfo",
            params = params,
            signed = false,
            referer = "$LIVE_ORIGIN/$cleanId",
            origin = LIVE_ORIGIN,
        )
        return parseRoomPlayInfoJson(root, fallbackRoomId = cleanId)
    }

    suspend fun fetchLiveStatus(roomId: String): LiveRoomStatus {
        ensureLiveSessionReady()
        val root = http.getBiliJson(
            baseUrl = "https://api.live.bilibili.com/room/v1/Room/get_info",
            params = mapOf("room_id" to roomId.trim()),
            signed = false,
            referer = LIVE_REFERER,
            origin = LIVE_ORIGIN,
        )
        val data = root["data"].asObj() ?: return LiveRoomStatus.UNKNOWN
        return LiveRoomStatus.fromBiliCode(data.int("live_status", -1))
    }

    suspend fun searchLive(keyword: String, page: Int = 1): LiveSearchResult {
        ensureLiveSessionReady()
        val clean = keyword.trim()
        if (clean.isBlank()) return LiveSearchResult(emptyList(), emptyList())
        val safePage = page.coerceAtLeast(1)
        val root = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/web-interface/search/type",
            params = mapOf(
                "search_type" to "live",
                "keyword" to clean,
                "page" to safePage.toString(),
                "highlight" to "0",
            ),
            signed = true,
            referer = LIVE_REFERER,
            origin = LIVE_ORIGIN,
        )
        return parseSearchLiveJson(root)
    }

    suspend fun searchLiveAnchors(keyword: String, page: Int = 1): Pair<List<LiveAnchor>, Boolean> {
        ensureLiveSessionReady()
        val clean = keyword.trim()
        if (clean.isBlank()) return emptyList<LiveAnchor>() to false
        val safePage = page.coerceAtLeast(1)
        val root = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/web-interface/search/type",
            params = mapOf(
                "search_type" to "live_user",
                "keyword" to clean,
                "page" to safePage.toString(),
                "highlight" to "0",
            ),
            signed = true,
            referer = LIVE_REFERER,
            origin = LIVE_ORIGIN,
        )
        return parseSearchAnchorListJson(root)
    }

    /**
     * Read-only fetch of logged-in Bilibili user's currently live followed anchors.
     * NEVER mutates the user's Bilibili follow list.
     */
    suspend fun fetchAccountFollowingLiveRooms(page: Int = 1, pageSize: Int = 20): LiveRoomPage {
        if (!isLoggedIn()) return LiveRoomPage(emptyList(), hasMore = false)
        ensureLiveSessionReady()
        val safePage = page.coerceAtLeast(1)
        val root = http.getBiliJson(
            baseUrl = "https://api.live.bilibili.com/xlive/web-ucenter/user/following",
            params = mapOf(
                "page" to safePage.toString(),
                "page_size" to pageSize.coerceIn(10, 30).toString(),
                "ignoreRecord" to "1",
                "hit_ab" to "true",
            ),
            signed = false,
            referer = LIVE_REFERER,
            origin = LIVE_ORIGIN,
        )
        val data = root["data"].asObj() ?: return LiveRoomPage(emptyList(), hasMore = false)
        val list = data["list"].asArr().orEmpty()
        val rooms = list.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val liveStatus = LiveRoomStatus.fromBiliCode(obj.int("live_status", 0))
            if (!liveStatus.isLive) return@mapNotNull null
            val rid = obj.long("roomid", 0L).takeIf { it > 0L }?.toString()
                ?: obj.str("roomid").takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val title = cleanHighlightTags(obj.str("title")).ifBlank { "${obj.str("uname")}的直播间" }
            val cover = normalizeImageUrl(
                obj.str("room_cover").ifBlank { obj.str("cover_from_user").ifBlank { obj.str("face") } }
            )
            LiveRoom(
                platform = LivePlatform.BILIBILI,
                roomId = rid,
                title = title,
                coverUrl = cover,
                anchorName = obj.str("uname"),
                anchorAvatar = normalizeImageUrl(obj.str("face")),
                anchorUid = obj.long("uid", 0L),
                parentAreaName = obj.str("parent_area_name"),
                areaName = obj.str("area_name_v2").ifBlank { obj.str("area_name") },
                popularity = obj.long("online", 0L),
                watchedText = obj["watched_show"].asObj()?.str("text_small").orEmpty(),
                status = liveStatus,
            )
        }
        val totalPages = data.int("totalPage", 1)
        return LiveRoomPage(rooms = rooms, hasMore = safePage < totalPages, nextPage = safePage + 1)
    }

    companion object {
        const val LIVE_ORIGIN = "https://live.bilibili.com"
        const val LIVE_REFERER = "https://live.bilibili.com/"
        private const val ACCESS_ID_TTL_MS = 6L * 3600_000L
        private val ACCESS_ID_REGEX = Regex(""""access_id":"([^"]+)"""")
        private val EM_TAG_REGEX = Regex("""</?em[^>]*>""", RegexOption.IGNORE_CASE)
        private val ROOM_URL_REGEX = Regex("""(?:https?://)?live\.bilibili\.com/(?:h5/|blanc/)?(\d+)""", RegexOption.IGNORE_CASE)

        fun parseRoomIdFromInput(rawInput: String): String? {
            val trimmed = rawInput.trim()
            if (trimmed.isBlank()) return null
            if (trimmed.all { it.isDigit() } && trimmed.length in 1..12) {
                return trimmed
            }
            return ROOM_URL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
        }

        internal fun cleanHighlightTags(raw: String): String =
            raw.replace(EM_TAG_REGEX, "").trim()

        internal fun normalizeImageUrl(raw: String): String {
            val s = raw.trim()
            if (s.isBlank()) return ""
            return when {
                s.startsWith("//") -> "https:$s"
                s.startsWith("http://") -> "https://${s.removePrefix("http://")}"
                else -> s
            }
        }

        internal fun parseAreasJson(root: JsonObject): List<LiveCategory> {
            val dataArr = root["data"].asArr() ?: return emptyList()
            return dataArr.mapNotNull { el ->
                val obj = el.asObj() ?: return@mapNotNull null
                val id = obj.str("id").ifBlank { obj.int("id", 0).takeIf { it > 0 }?.toString().orEmpty() }
                val name = obj.str("name")
                if (id.isBlank() || name.isBlank()) return@mapNotNull null
                val children = obj["list"].asArr().orEmpty().mapNotNull { subEl ->
                    val sub = subEl.asObj() ?: return@mapNotNull null
                    val subId = sub.str("id").ifBlank { sub.int("id", 0).takeIf { it > 0 }?.toString().orEmpty() }
                    val subName = sub.str("name")
                    if (subId.isBlank() || subName.isBlank()) return@mapNotNull null
                    LiveSubCategory(
                        id = subId,
                        parentId = sub.str("parent_id").ifBlank { id },
                        name = subName,
                        parentName = name,
                        picUrl = normalizeImageUrl(sub.str("pic")),
                    )
                }
                LiveCategory(id = id, name = name, children = children)
            }
        }

        internal fun parseRoomListJson(root: JsonObject, page: Int): LiveRoomPage {
            val data = root["data"].asObj() ?: return LiveRoomPage(emptyList(), hasMore = false)
            val arr = data["list"].asArr().orEmpty()
            val rooms = arr.mapNotNull { el ->
                val obj = el.asObj() ?: return@mapNotNull null
                val rid = obj.long("roomid", 0L).takeIf { it > 0L }?.toString()
                    ?: obj.str("roomid").ifBlank { obj.long("room_id", 0L).takeIf { it > 0L }?.toString().orEmpty() }
                if (rid.isBlank()) return@mapNotNull null
                val title = cleanHighlightTags(obj.str("title"))
                if (title.isBlank()) return@mapNotNull null
                val cover = normalizeImageUrl(
                    obj.str("cover").ifBlank { obj.str("user_cover").ifBlank { obj.str("system_cover") } }
                )
                val watchedShow = obj["watched_show"].asObj()
                val watchedText = watchedShow?.str("text_small").orEmpty()
                    .ifBlank { watchedShow?.str("text_large").orEmpty() }
                LiveRoom(
                    platform = LivePlatform.BILIBILI,
                    roomId = rid,
                    title = title,
                    coverUrl = cover,
                    anchorName = obj.str("uname"),
                    anchorAvatar = normalizeImageUrl(obj.str("face")),
                    anchorUid = obj.long("uid", 0L),
                    parentAreaId = obj.str("parent_id").ifBlank { obj.int("parent_id", 0).takeIf { it > 0 }?.toString().orEmpty() },
                    parentAreaName = obj.str("parent_name"),
                    areaId = obj.str("area_id").ifBlank { obj.int("area_id", 0).takeIf { it > 0 }?.toString().orEmpty() },
                    areaName = obj.str("area_name"),
                    popularity = obj.long("online", 0L),
                    watchedText = watchedText,
                    status = LiveRoomStatus.LIVE,
                    isPortrait = obj.int("is_portrait", 0) == 1,
                )
            }
            val hasMoreInt = data.int("has_more", -1)
            val hasMore = if (hasMoreInt >= 0) hasMoreInt == 1 else rooms.isNotEmpty()
            return LiveRoomPage(rooms = rooms, hasMore = hasMore, nextPage = page + 1)
        }

        internal fun parseRoomDetailJson(root: JsonObject, requestedId: String): LiveRoomDetail? {
            val data = root["data"].asObj() ?: return null
            val roomInfo = data["room_info"].asObj() ?: return null
            val realId = roomInfo.long("room_id", 0L).takeIf { it > 0L }?.toString() ?: return null
            val shortId = roomInfo.long("short_id", 0L).takeIf { it > 0L }?.toString().orEmpty()
            val anchorBase = data["anchor_info"].asObj()?.get("base_info").asObj()
            val watchedShow = data["watched_show"].asObj()
            val rawDesc = roomInfo.str("description")
                .replace(Regex("<[^>]+>"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            return LiveRoomDetail(
                platform = LivePlatform.BILIBILI,
                roomId = realId,
                shortId = shortId,
                title = roomInfo.str("title").ifBlank { "直播间 $realId" },
                description = rawDesc,
                coverUrl = normalizeImageUrl(roomInfo.str("cover").ifBlank { roomInfo.str("keyframe") }),
                anchorUid = roomInfo.long("uid", 0L),
                anchorName = anchorBase?.str("uname").orEmpty(),
                anchorAvatar = normalizeImageUrl(anchorBase?.str("face").orEmpty()),
                parentAreaId = roomInfo.int("parent_area_id", 0).takeIf { it > 0 }?.toString().orEmpty(),
                parentAreaName = roomInfo.str("parent_area_name"),
                areaId = roomInfo.int("area_id", 0).takeIf { it > 0 }?.toString().orEmpty(),
                areaName = roomInfo.str("area_name"),
                popularity = roomInfo.long("online", 0L),
                watchedText = watchedShow?.str("text_small").orEmpty()
                    .ifBlank { watchedShow?.str("text_large").orEmpty() },
                status = LiveRoomStatus.fromBiliCode(roomInfo.int("live_status", 0)),
                liveStartTimeSec = roomInfo.long("live_start_time", 0L),
                isPortrait = roomInfo.int("is_portrait", 0) == 1,
                roomUrl = "$LIVE_ORIGIN/${shortId.ifBlank { realId.ifBlank { requestedId } }}",
            )
        }

        internal fun parseLegacyRoomInfoJson(root: JsonObject, requestedId: String): LiveRoomDetail? {
            val data = root["data"].asObj() ?: return null
            val realId = data.long("room_id", 0L).takeIf { it > 0L }?.toString() ?: return null
            val shortId = data.long("short_id", 0L).takeIf { it > 0L }?.toString().orEmpty()
            return LiveRoomDetail(
                platform = LivePlatform.BILIBILI,
                roomId = realId,
                shortId = shortId,
                title = data.str("title").ifBlank { "直播间 $realId" },
                description = data.str("description").replace(Regex("<[^>]+>"), " ").trim(),
                coverUrl = normalizeImageUrl(data.str("user_cover").ifBlank { data.str("keyframe") }),
                anchorUid = data.long("uid", 0L),
                anchorName = "",
                anchorAvatar = "",
                parentAreaId = data.int("parent_area_id", 0).takeIf { it > 0 }?.toString().orEmpty(),
                parentAreaName = data.str("parent_area_name"),
                areaId = data.int("area_id", 0).takeIf { it > 0 }?.toString().orEmpty(),
                areaName = data.str("area_name"),
                popularity = data.long("online", 0L),
                status = LiveRoomStatus.fromBiliCode(data.int("live_status", 0)),
                isPortrait = data.int("is_portrait", 0) == 1,
                roomUrl = "$LIVE_ORIGIN/${shortId.ifBlank { realId.ifBlank { requestedId } }}",
            )
        }

        internal fun parseDanmuInfoJson(
            root: JsonObject,
            realRoomId: Long,
            uid: Long,
            buvid: String,
        ): LiveDanmakuAuth? {
            val data = root["data"].asObj() ?: return null
            val token = data.str("token")
            val hosts = data["host_list"].asArr().orEmpty().mapNotNull { el ->
                val obj = el.asObj() ?: return@mapNotNull null
                val host = obj.str("host")
                if (host.isBlank()) return@mapNotNull null
                LiveDanmakuHost(host = host, wssPort = obj.int("wss_port", 443).coerceIn(1, 65535))
            }.ifEmpty {
                listOf(LiveDanmakuHost("broadcastlv.chat.bilibili.com", 443))
            }
            return LiveDanmakuAuth(
                realRoomId = realRoomId,
                uid = uid,
                token = token,
                buvid = buvid,
                hosts = hosts,
            )
        }

        internal fun parseRoomPlayInfoJson(root: JsonObject, fallbackRoomId: String): LivePlayInfo {
            val data = root["data"].asObj() ?: return LivePlayInfo(
                realRoomId = fallbackRoomId,
                status = LiveRoomStatus.UNKNOWN,
                currentQn = 0,
                qualities = emptyList(),
                lines = emptyList(),
            )
            val realId = data.long("room_id", 0L).takeIf { it > 0L }?.toString() ?: fallbackRoomId
            val status = LiveRoomStatus.fromBiliCode(data.int("live_status", 0))
            val playurl = data["playurl_info"].asObj()?.get("playurl").asObj()
                ?: return LivePlayInfo(realId, status, 0, emptyList(), emptyList())

            val qnDescMap = LinkedHashMap<Int, String>()
            playurl["g_qn_desc"].asArr().orEmpty().forEach { el ->
                val obj = el.asObj() ?: return@forEach
                val qn = obj.int("qn", 0)
                val desc = obj.str("desc")
                if (qn > 0 && desc.isNotBlank()) {
                    qnDescMap[qn] = desc
                }
            }

            val authorizedQns = LinkedHashSet<Int>()
            var resolvedCurrentQn = 0
            val lines = ArrayList<LiveStreamLine>()
            val seenUrls = HashSet<String>()
            var lineCounter = 0

            val headers = mapOf(
                "Referer" to LIVE_REFERER,
                "User-Agent" to BiliHttpClient.DESKTOP_UA,
            )

            playurl["stream"].asArr().orEmpty().forEach { streamEl ->
                val streamObj = streamEl.asObj() ?: return@forEach
                val protoName = streamObj.str("protocol_name")
                streamObj["format"].asArr().orEmpty().forEach { fmtEl ->
                    val fmtObj = fmtEl.asObj() ?: return@forEach
                    val fmtName = fmtObj.str("format_name")
                    val protocol = when {
                        protoName == "http_hls" && fmtName == "fmp4" -> LiveStreamProtocol.HLS_FMP4
                        protoName == "http_hls" -> LiveStreamProtocol.HLS_TS
                        else -> LiveStreamProtocol.HTTP_FLV
                    }
                    fmtObj["codec"].asArr().orEmpty().forEach { codecEl ->
                        val codecObj = codecEl.asObj() ?: return@forEach
                        val codecName = codecObj.str("codec_name").ifBlank { "avc" }
                        val curQn = codecObj.int("current_qn", 0)
                        if (resolvedCurrentQn == 0 && curQn > 0) resolvedCurrentQn = curQn
                        codecObj["accept_qn"].asArr().orEmpty().forEach { qEl ->
                            val qn = runCatching { qEl.jsonPrimitive.intOrNull }.getOrNull() ?: 0
                            if (qn > 0) authorizedQns += qn
                        }
                        val baseUrl = codecObj.str("base_url")
                        codecObj["url_info"].asArr().orEmpty().forEach { uEl ->
                            val uObj = uEl.asObj() ?: return@forEach
                            val host = uObj.str("host")
                            val extra = uObj.str("extra")
                            val fullUrl = "$host$baseUrl$extra".trim()
                            if (fullUrl.startsWith("http") && seenUrls.add(fullUrl)) {
                                lineCounter++
                                val hostName = runCatching { URI(host).host.orEmpty() }.getOrDefault(host)
                                val isMcdn = fullUrl.contains("mcdn", ignoreCase = true)
                                val tag = buildString {
                                    append("线路 $lineCounter")
                                    append(" · ")
                                    append(protocol.label)
                                    if (codecName.equals("hevc", ignoreCase = true)) append(" H.265")
                                    if (isMcdn) append(" (备用)")
                                }
                                lines += LiveStreamLine(
                                    id = "${protocol.id}_${codecName}_$lineCounter",
                                    label = tag,
                                    url = fullUrl,
                                    host = hostName,
                                    protocol = protocol,
                                    codec = codecName,
                                    qn = curQn,
                                    isMcdn = isMcdn,
                                    headers = headers,
                                )
                            }
                        }
                    }
                }
            }

            val qualities = authorizedQns
                .sortedDescending()
                .map { qn -> LivePlayQuality(qn = qn, label = qnDescMap[qn] ?: defaultQualityLabel(qn)) }

            return LivePlayInfo(
                realRoomId = realId,
                status = status,
                currentQn = resolvedCurrentQn,
                qualities = qualities,
                lines = lines,
            )
        }

        internal fun parseSearchLiveJson(root: JsonObject): LiveSearchResult {
            val resultObj = root["data"].asObj()?.get("result").asObj()
                ?: return LiveSearchResult(emptyList(), emptyList())

            val rooms = resultObj["live_room"].asArr().orEmpty().mapNotNull { el ->
                val obj = el.asObj() ?: return@mapNotNull null
                val rid = obj.long("roomid", 0L).takeIf { it > 0L }?.toString()
                    ?: obj.str("roomid")
                if (rid.isBlank()) return@mapNotNull null
                val title = cleanHighlightTags(obj.str("title"))
                if (title.isBlank()) return@mapNotNull null
                val status = LiveRoomStatus.fromBiliCode(obj.int("live_status", 1))
                LiveRoom(
                    platform = LivePlatform.BILIBILI,
                    roomId = rid,
                    shortId = obj.long("short_id", 0L).takeIf { it > 0L }?.toString().orEmpty(),
                    title = title,
                    coverUrl = normalizeImageUrl(obj.str("user_cover").ifBlank { obj.str("cover") }),
                    anchorName = cleanHighlightTags(obj.str("uname")),
                    anchorAvatar = normalizeImageUrl(obj.str("uface")),
                    anchorUid = obj.long("uid", 0L),
                    areaName = obj.str("cate_name").ifBlank { obj.str("area_v2_name") },
                    popularity = obj.long("online", 0L),
                    watchedText = obj["watched_show"].asObj()?.str("text_small").orEmpty(),
                    status = status,
                )
            }.sortedByDescending { it.status.isLive }

            val anchors = resultObj["live_user"].asArr().orEmpty().mapNotNull { el ->
                parseAnchorObject(el.asObj())
            }.sortedByDescending { it.isLive }

            return LiveSearchResult(
                rooms = rooms,
                anchors = anchors,
                hasMoreRooms = rooms.size >= 20,
                hasMoreAnchors = anchors.size >= 20,
            )
        }

        internal fun parseSearchAnchorListJson(root: JsonObject): Pair<List<LiveAnchor>, Boolean> {
            val arr = root["data"].asObj()?.get("result").asArr().orEmpty()
            val anchors = arr.mapNotNull { parseAnchorObject(it.asObj()) }
                .sortedByDescending { it.isLive }
            return anchors to (anchors.size >= 20)
        }

        private fun parseAnchorObject(obj: JsonObject?): LiveAnchor? {
            if (obj == null) return null
            val rid = obj.long("roomid", 0L).takeIf { it > 0L }?.toString()
                ?: obj.str("roomid")
            val name = cleanHighlightTags(obj.str("uname"))
            if (rid.isBlank() || name.isBlank()) return null
            val isLive = obj.int("live_status", -1) == 1 ||
                obj["is_live"]?.jsonPrimitive?.content.equals("true", ignoreCase = true)
            return LiveAnchor(
                platform = LivePlatform.BILIBILI,
                uid = obj.long("uid", 0L),
                roomId = rid,
                name = name,
                avatarUrl = normalizeImageUrl(obj.str("uface")),
                isLive = isLive,
                areaName = obj.str("area_v2_name").ifBlank { obj.str("cate_name") },
                fansCount = obj.long("attentions", -1L).takeIf { it >= 0L },
                liveTitle = cleanHighlightTags(obj.str("title")),
            )
        }

        private fun defaultQualityLabel(qn: Int): String = when (qn) {
            30000 -> "杜比"
            25000 -> "原画真彩"
            20000 -> "4K"
            15000 -> "2K"
            10000 -> "原画"
            400 -> "蓝光"
            250 -> "超清"
            150 -> "高清"
            80 -> "流畅"
            else -> "${qn}P"
        }
    }
}
