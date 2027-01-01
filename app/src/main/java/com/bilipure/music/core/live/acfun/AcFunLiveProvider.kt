package com.bilipure.music.core.live.acfun

import com.bilipure.music.core.live.LiveAnchor
import com.bilipure.music.core.live.LiveCategory
import com.bilipure.music.core.live.LiveDanmakuAuth
import com.bilipure.music.core.live.LiveDanmakuClient
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LivePlayInfo
import com.bilipure.music.core.live.LivePlayQuality
import com.bilipure.music.core.live.LiveProvider
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.live.LiveRoomDetail
import com.bilipure.music.core.live.LiveRoomPage
import com.bilipure.music.core.live.LiveRoomStatus
import com.bilipure.music.core.live.LiveSearchResult
import com.bilipure.music.core.live.LiveStreamLine
import com.bilipure.music.core.live.LiveStreamProtocol
import com.bilipure.music.core.live.LiveSubCategory
import com.bilipure.music.core.live.NoOpLiveDanmakuClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Independent Kotlin implementation of AcFun Live (A站直播) provider:
 * - Zero login required, uses AcFun public visitor token (`id.app.acfun.cn/rest/app/visitor/login`)
 * - Verified native FLV playback up to 蓝光 8M via `api.kuaishouzt.com/rest/zt/live/web/startPlay`
 */
class AcFunLiveProvider(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build(),
) : LiveProvider {

    override val platform: LivePlatform = LivePlatform.ACFUN
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile
    private var cachedVisitor: VisitorSession? = null

    private data class VisitorSession(
        val did: String,
        val userId: Long,
        val visitorSt: String,
        val acSecurity: String,
        val fetchedAtMs: Long,
    )

    companion object {
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        private const val LIVE_REFERER = "https://live.acfun.cn/"
        private val ROOM_URL_REGEX = Regex("""live\.acfun\.cn/live/(\d+)""", RegexOption.IGNORE_CASE)
    }

    override suspend fun getCategories(): List<LiveCategory> = listOf(
        LiveCategory(id = "all", name = "全部直播", children = emptyList()),
        LiveCategory(id = "vtuber", name = "虚拟偶像", children = listOf(LiveSubCategory("1", "vtuber", "虚拟偶像", "虚拟偶像"))),
        LiveCategory(id = "game", name = "游戏", children = listOf(LiveSubCategory("2", "game", "游戏", "游戏"))),
        LiveCategory(id = "ent", name = "娱乐", children = listOf(LiveSubCategory("3", "ent", "娱乐", "娱乐"))),
    )

    override suspend fun getRecommendedRooms(page: Int): LiveRoomPage = withContext(Dispatchers.IO) {
        val pcursor = if (page <= 1) "" else ((page - 1) * 30).toString()
        val url = "https://live.acfun.cn/api/channel/list?count=30&pcursor=$pcursor"
        val body = executeGet(url) ?: return@withContext LiveRoomPage(emptyList(), hasMore = false, nextPage = page)
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return@withContext LiveRoomPage(emptyList(), hasMore = false, nextPage = page)
        val listData = root["channelListData"]?.jsonObject
            ?: return@withContext LiveRoomPage(emptyList(), hasMore = false, nextPage = page)
        val liveList = listData["liveList"]?.jsonArray.orEmpty()
        val nextCursor = listData.str("pcursor")
        val rooms = liveList.mapNotNull { parseLiveRoom(it.jsonObject) }
        LiveRoomPage(
            rooms = rooms,
            hasMore = nextCursor.isNotBlank() && nextCursor != "no_more" && rooms.isNotEmpty(),
            nextPage = page + 1,
        )
    }

    override suspend fun getCategoryRooms(
        parentAreaId: String,
        areaId: String,
        page: Int,
    ): LiveRoomPage = withContext(Dispatchers.IO) {
        val base = getRecommendedRooms(page)
        val filterKeyword = when (parentAreaId) {
            "vtuber" -> "虚拟"
            "game" -> "游戏"
            "ent" -> "娱乐"
            else -> ""
        }
        if (filterKeyword.isBlank()) return@withContext base
        val filtered = base.rooms.filter {
            it.areaName.contains(filterKeyword, ignoreCase = true) ||
                it.title.contains(filterKeyword, ignoreCase = true)
        }
        base.copy(rooms = if (filtered.isNotEmpty()) filtered else base.rooms)
    }

    override suspend fun searchRoomsAndAnchors(
        keyword: String,
        page: Int,
    ): LiveSearchResult = withContext(Dispatchers.IO) {
        val q = keyword.trim()
        if (q.isBlank()) return@withContext LiveSearchResult(emptyList(), emptyList())
        val all = getRecommendedRooms(1).rooms
        val matched = all.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.anchorName.contains(q, ignoreCase = true) ||
                it.roomId == q ||
                it.areaName.contains(q, ignoreCase = true)
        }
        LiveSearchResult(rooms = matched, anchors = emptyList(), hasMoreRooms = false)
    }

    override suspend fun searchAnchors(keyword: String, page: Int): Pair<List<LiveAnchor>, Boolean> =
        emptyList<LiveAnchor>() to false

    override suspend fun getRoomDetail(roomId: String): LiveRoomDetail = withContext(Dispatchers.IO) {
        val cleanId = roomId.trim()
        // Try finding metadata from active channel list first
        val activeRoom = runCatching {
            getRecommendedRooms(1).rooms.firstOrNull { it.roomId == cleanId }
        }.getOrNull()

        // Verify live status via startPlay probe (also yields liveId, enterRoomAttach & tickets for real-time danmaku!)
        val playProbe = runCatching { startPlayRaw(cleanId) }.getOrNull()
        val liveId = playProbe?.str("liveId").orEmpty()
        val isLive = liveId.isNotBlank()
        val visitor = cachedVisitor
        val enterRoomAttach = playProbe?.str("enterRoomAttach").orEmpty()
        val ticket = (playProbe?.get("availableTickets") as? JsonArray)
            ?.firstOrNull()
            ?.let { (it as? JsonPrimitive)?.contentOrNull?.trim() }
            .orEmpty()
        val danmakuAuth = if (isLive && visitor != null && ticket.isNotBlank() && visitor.acSecurity.isNotBlank()) {
            LiveDanmakuAuth(
                realRoomId = cleanId.toLongOrNull() ?: 0L,
                uid = visitor.userId,
                buvid = visitor.did,
                token = AcFunLiveDanmakuClient.packAuthToken(
                    liveId = liveId,
                    enterRoomAttach = enterRoomAttach,
                    ticket = ticket,
                    acSecurity = visitor.acSecurity,
                    visitorSt = visitor.visitorSt,
                ),
            )
        } else null

        LiveRoomDetail(
            platform = LivePlatform.ACFUN,
            roomId = cleanId,
            title = activeRoom?.title?.ifBlank { playProbe?.str("caption").orEmpty() }
                ?.ifBlank { "A站直播间 $cleanId" } ?: "A站直播间 $cleanId",
            coverUrl = activeRoom?.coverUrl.orEmpty(),
            anchorUid = cleanId.toLongOrNull() ?: 0L,
            anchorName = activeRoom?.anchorName?.ifBlank { "A站主播 $cleanId" } ?: "A站主播 $cleanId",
            anchorAvatar = activeRoom?.anchorAvatar.orEmpty(),
            areaName = activeRoom?.areaName.orEmpty().ifBlank { "AcFun 直播" },
            popularity = activeRoom?.popularity ?: 0L,
            status = if (isLive) LiveRoomStatus.LIVE else LiveRoomStatus.OFFLINE,
            roomUrl = "https://live.acfun.cn/live/$cleanId",
            danmakuAuth = danmakuAuth,
        )
    }

    override suspend fun getPlayInfo(
        realRoomId: String,
        preferredQn: Int,
    ): LivePlayInfo = withContext(Dispatchers.IO) {
        val cleanId = realRoomId.trim()
        val data = startPlayRaw(cleanId)
            ?: return@withContext LivePlayInfo(
                realRoomId = cleanId,
                status = LiveRoomStatus.OFFLINE,
                currentQn = 0,
                qualities = emptyList(),
                lines = emptyList(),
            )
        val videoPlayRes = data.str("videoPlayRes")
        if (videoPlayRes.isBlank()) {
            return@withContext LivePlayInfo(
                realRoomId = cleanId,
                status = LiveRoomStatus.OFFLINE,
                currentQn = 0,
                qualities = emptyList(),
                lines = emptyList(),
            )
        }
        val vRoot = json.parseToJsonElement(videoPlayRes).jsonObject
        val manifest = vRoot["liveAdaptiveManifest"]?.jsonArray?.firstOrNull()?.jsonObject
            ?: throw IllegalStateException("A站未返回直播流清单")
        val reps = manifest["adaptationSet"]?.jsonObject?.get("representation")?.jsonArray.orEmpty()
        if (reps.isEmpty()) {
            throw IllegalStateException("A站直播间无可用清晰度")
        }

        val parsedReps = reps.mapNotNull { elem ->
            val obj = elem.jsonObject
            val url = obj.str("url")
            if (url.isBlank()) return@mapNotNull null
            val name = obj.str("name").ifBlank { "默认画质" }
            val bitrate = obj.intVal("bitrate").coerceAtLeast(1)
            val backups = (obj["backupUrl"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf { u -> u.isNotBlank() } }
                .orEmpty()
            Triple(LivePlayQuality(qn = bitrate, label = name), url, backups)
        }.sortedByDescending { it.first.qn }

        val qualities = parsedReps.map { it.first }
        val chosen = if (preferredQn > 0) {
            parsedReps.firstOrNull { it.first.qn == preferredQn } ?: parsedReps.first()
        } else {
            parsedReps.first()
        }
        val headers = mapOf(
            "Referer" to LIVE_REFERER,
            "User-Agent" to DESKTOP_UA,
        )
        val lines = mutableListOf<LiveStreamLine>()
        val allUrls = (listOf(chosen.second) + chosen.third).distinct()
        allUrls.forEachIndexed { idx, u ->
            val host = runCatching { URI(u).host.orEmpty() }.getOrDefault("")
            lines += LiveStreamLine(
                id = "acfun_${chosen.first.qn}_$idx",
                label = if (idx == 0) "A站主线路 (${chosen.first.label})" else "A站备用线路 $idx",
                url = u,
                host = host,
                protocol = if (u.contains(".m3u8", ignoreCase = true)) LiveStreamProtocol.HLS_TS else LiveStreamProtocol.HTTP_FLV,
                codec = "avc",
                qn = chosen.first.qn,
                headers = headers,
            )
        }

        LivePlayInfo(
            realRoomId = cleanId,
            status = LiveRoomStatus.LIVE,
            currentQn = chosen.first.qn,
            qualities = qualities,
            lines = lines,
        )
    }

    override suspend fun getLiveStatus(roomId: String): LiveRoomStatus =
        runCatching {
            val data = startPlayRaw(roomId.trim())
            if (data != null && data.str("liveId").isNotBlank()) LiveRoomStatus.LIVE else LiveRoomStatus.OFFLINE
        }.getOrDefault(LiveRoomStatus.UNKNOWN)

    override fun createDanmakuClient(): LiveDanmakuClient = AcFunLiveDanmakuClient(httpClient)

    override fun parseRoomIdFromInput(rawInput: String): String? {
        val trimmed = rawInput.trim()
        ROOM_URL_REGEX.find(trimmed)?.let { return it.groupValues[1] }
        return trimmed.takeIf { it.matches(Regex("^\\d{3,12}$")) }
    }

    private fun ensureVisitorSession(): VisitorSession {
        val existing = cachedVisitor
        val now = System.currentTimeMillis()
        if (existing != null && (now - existing.fetchedAtMs) < 30 * 60_000L) {
            return existing
        }
        val did = "web_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val mediaType = "application/x-www-form-urlencoded; charset=utf-8".toMediaType()
        val req = Request.Builder()
            .url("https://id.app.acfun.cn/rest/app/visitor/login")
            .header("User-Agent", DESKTOP_UA)
            .header("Cookie", "_did=$did")
            .post("sid=acfun.api.visitor".toRequestBody(mediaType))
            .build()
        val body = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("AcFun 游客令牌获取失败 (${resp.code})")
            resp.body?.string().orEmpty()
        }
        val root = json.parseToJsonElement(body).jsonObject
        val uid = root.longVal("userId")
        val st = root.str("acfun.api.visitor_st")
        val acSec = root.str("acSecurity")
        if (uid <= 0L || st.isBlank()) {
            throw IllegalStateException("AcFun 游客令牌解析失败")
        }
        return VisitorSession(did = did, userId = uid, visitorSt = st, acSecurity = acSec, fetchedAtMs = now).also {
            cachedVisitor = it
        }
    }

    private fun startPlayRaw(authorId: String): JsonObject? {
        val visitor = ensureVisitorSession()
        val url = "https://api.kuaishouzt.com/rest/zt/live/web/startPlay" +
            "?subBiz=mainApp&kpn=ACFUN_APP&kpf=PC_WEB" +
            "&userId=${visitor.userId}&did=${visitor.did}&acfun.api.visitor_st=${visitor.visitorSt}"
        val mediaType = "application/x-www-form-urlencoded; charset=utf-8".toMediaType()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Referer", LIVE_REFERER)
            .post("authorId=$authorId&pullStreamType=FLV".toRequestBody(mediaType))
            .build()
        val body = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string().orEmpty()
        }
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        if (root.intVal("result") != 1) return null
        return root["data"]?.jsonObject
    }

    private fun parseLiveRoom(obj: JsonObject): LiveRoom? {
        val authorId = obj.str("authorId").ifBlank { obj.longVal("authorId").takeIf { it > 0 }?.toString().orEmpty() }
        if (authorId.isBlank()) return null
        val userObj = obj["user"]?.jsonObject
        val typeObj = obj["type"]?.jsonObject
        val coverUrls = obj["coverUrls"]?.jsonArray
        val cover = (coverUrls?.firstOrNull() as? JsonPrimitive)?.contentOrNull.orEmpty()
        return LiveRoom(
            platform = LivePlatform.ACFUN,
            roomId = authorId,
            title = obj.str("title").ifBlank { "A站直播" },
            coverUrl = normalizeUrl(cover),
            anchorName = userObj?.str("name").orEmpty().ifBlank { "A站主播" },
            anchorAvatar = normalizeUrl(userObj?.str("headUrl").orEmpty()),
            anchorUid = authorId.toLongOrNull() ?: 0L,
            areaName = typeObj?.str("name").orEmpty().ifBlank { "AcFun" },
            popularity = obj.longVal("onlineCount"),
            status = LiveRoomStatus.LIVE,
        )
    }

    private fun executeGet(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Referer", LIVE_REFERER)
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull()
    }

    private fun normalizeUrl(raw: String): String {
        val t = raw.trim()
        if (t.isBlank()) return ""
        return when {
            t.startsWith("//") -> "https:$t"
            t.startsWith("http://") -> t.replaceFirst("http://", "https://")
            else -> t
        }
    }

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

    private fun JsonObject.longVal(key: String): Long =
        (this[key] as? JsonPrimitive)?.longOrNull
            ?: (this[key] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()
            ?: 0L

    private fun JsonObject.intVal(key: String): Int =
        (this[key] as? JsonPrimitive)?.intOrNull
            ?: (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
            ?: 0
}
