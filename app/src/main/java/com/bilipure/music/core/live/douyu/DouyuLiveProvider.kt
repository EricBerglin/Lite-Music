package com.bilipure.music.core.live.douyu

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
import com.bilipure.music.core.live.MultiPlatformLiveAuthManager
import com.bilipure.music.core.live.NoOpLiveDanmakuClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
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
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Independent Kotlin implementation of Douyu Live (斗鱼直播) provider:
 * - Zero login required, zero API key required
 * - Verified native FLV playback up to 原画2K60 via `homeH5Enc` + `DouyuJsSigner` + `lapi/live/getH5Play`
 */
class DouyuLiveProvider(
    private val jsSigner: DouyuJsSigner,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build(),
) : LiveProvider {

    override val platform: LivePlatform = LivePlatform.DOUYU
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    companion object {
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        private const val DID = "10000000000000000000000000001501"
        private val ROOM_URL_REGEX = Regex("""douyu\.com/(?:topic/[^?]+\?rid=)?(\d+)""", RegexOption.IGNORE_CASE)
    }

    override suspend fun getCategories(): List<LiveCategory> = withContext(Dispatchers.IO) {
        val body = executeGet("https://m.douyu.com/api/cate/list") ?: return@withContext emptyList()
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return@withContext emptyList()
        val data = root["data"]?.jsonObject ?: return@withContext emptyList()
        val cate1List = data["cate1Info"]?.jsonArray.orEmpty()
        val cate2List = data["cate2Info"]?.jsonArray.orEmpty()

        val subsByParent = LinkedHashMap<String, MutableList<LiveSubCategory>>()
        for (elem in cate2List) {
            val obj = elem.jsonObject
            val parentId = obj.str("cate1Id").ifBlank { obj.longVal("cate1Id").toString() }
            val subId = obj.str("cate2Id").ifBlank { obj.longVal("cate2Id").toString() }
            val name = obj.str("cate2Name")
            if (parentId.isBlank() || subId.isBlank() || name.isBlank()) continue
            val list = subsByParent.getOrPut(parentId) { mutableListOf() }
            if (list.size < 40) {
                list += LiveSubCategory(
                    id = subId,
                    parentId = parentId,
                    name = name,
                    picUrl = normalizeUrl(obj.str("icon")),
                )
            }
        }

        cate1List.mapNotNull { elem ->
            val obj = elem.jsonObject
            val id = obj.str("cate1Id").ifBlank { obj.longVal("cate1Id").toString() }
            val name = obj.str("cate1Name")
            if (id.isBlank() || name.isBlank()) return@mapNotNull null
            LiveCategory(
                id = id,
                name = name,
                children = subsByParent[id].orEmpty().map { it.copy(parentName = name) },
            )
        }
    }

    override suspend fun getRecommendedRooms(page: Int): LiveRoomPage = withContext(Dispatchers.IO) {
        val url = "https://www.douyu.com/japi/weblist/apinc/allpage/6/$page"
        parseRoomList(url, page)
    }

    override suspend fun getCategoryRooms(
        parentAreaId: String,
        areaId: String,
        page: Int,
    ): LiveRoomPage = withContext(Dispatchers.IO) {
        val url = if (areaId.isNotBlank() && areaId != "0") {
            "https://www.douyu.com/gapi/rkc/directory/mixList/2_$areaId/$page"
        } else if (parentAreaId.isNotBlank() && parentAreaId != "0") {
            "https://www.douyu.com/gapi/rkc/directory/mixList/1_$parentAreaId/$page"
        } else {
            "https://www.douyu.com/japi/weblist/apinc/allpage/6/$page"
        }
        parseRoomList(url, page)
    }

    override suspend fun searchRoomsAndAnchors(
        keyword: String,
        page: Int,
    ): LiveSearchResult = withContext(Dispatchers.IO) {
        val q = keyword.trim()
        if (q.isBlank()) return@withContext LiveSearchResult(emptyList(), emptyList())
        val encoded = URLEncoder.encode(q, "UTF-8")
        val url = "https://www.douyu.com/japi/search/api/searchShow?kw=$encoded&page=$page&pageSize=20"
        val body = executeGet(url) ?: return@withContext LiveSearchResult(emptyList(), emptyList())
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return@withContext LiveSearchResult(emptyList(), emptyList())
        val list = root["data"]?.jsonObject?.get("relateShow")?.jsonArray.orEmpty()
        val rooms = list.mapNotNull { elem ->
            val obj = elem.jsonObject
            val rid = obj.str("rid").ifBlank { obj.longVal("rid").takeIf { it > 0 }?.toString().orEmpty() }
            if (rid.isBlank()) return@mapNotNull null
            val isLive = obj.intVal("isLive") == 1
            LiveRoom(
                platform = LivePlatform.DOUYU,
                roomId = rid,
                title = obj.str("roomName").ifBlank { "斗鱼直播间 $rid" },
                coverUrl = normalizeUrl(obj.str("roomSrc")),
                anchorName = obj.str("nickName").ifBlank { "斗鱼主播" },
                anchorAvatar = normalizeUrl(obj.str("avatar")),
                areaName = obj.str("cateName"),
                popularity = parseHotNum(obj.str("hot")),
                status = if (isLive) LiveRoomStatus.LIVE else LiveRoomStatus.OFFLINE,
            )
        }
        LiveSearchResult(
            rooms = rooms,
            anchors = emptyList(),
            hasMoreRooms = rooms.size >= 20,
        )
    }

    override suspend fun searchAnchors(keyword: String, page: Int): Pair<List<LiveAnchor>, Boolean> =
        emptyList<LiveAnchor>() to false

    override suspend fun getRoomDetail(roomId: String): LiveRoomDetail = withContext(Dispatchers.IO) {
        val cleanId = roomId.trim()
        val body = executeGet("https://www.douyu.com/betard/$cleanId")
            ?: throw IllegalStateException("无法连接斗鱼直播间 $cleanId")
        val root = json.parseToJsonElement(body).jsonObject
        val room = root["room"]?.jsonObject ?: throw IllegalStateException("未找到斗鱼直播间 $cleanId")
        val realId = room.str("room_id").ifBlank { room.longVal("room_id").takeIf { it > 0 }?.toString().orEmpty() }.ifBlank { cleanId }
        val showStatus = room.intVal("show_status")
        val videoLoop = room.intVal("videoLoop")
        val status = when {
            showStatus == 1 && videoLoop == 0 -> LiveRoomStatus.LIVE
            showStatus == 1 && videoLoop == 1 -> LiveRoomStatus.ROUND
            else -> LiveRoomStatus.OFFLINE
        }
        val avatarObj = room["avatar"]?.jsonObject
        val avatarUrl = avatarObj?.str("big").orEmpty()
            .ifBlank { avatarObj?.str("middle").orEmpty() }
            .ifBlank { room.str("owner_avatar") }
        LiveRoomDetail(
            platform = LivePlatform.DOUYU,
            roomId = realId,
            shortId = cleanId,
            title = room.str("room_name").ifBlank { "斗鱼直播间 $realId" },
            description = room.str("show_details"),
            coverUrl = normalizeUrl(room.str("room_pic")),
            anchorUid = room.longVal("owner_uid"),
            anchorName = room.str("nickname").ifBlank { "斗鱼主播" },
            anchorAvatar = normalizeUrl(avatarUrl),
            areaName = room.str("second_lvl_name"),
            popularity = room.longVal("room_biz_all").takeIf { it > 0 } ?: room.longVal("online"),
            status = status,
            roomUrl = "https://www.douyu.com/$realId",
            danmakuAuth = realId.toLongOrNull()?.takeIf { it > 0L }?.let { LiveDanmakuAuth(realRoomId = it) },
        )
    }

    override suspend fun getPlayInfo(
        realRoomId: String,
        preferredQn: Int,
    ): LivePlayInfo = withContext(Dispatchers.IO) {
        val cleanId = realRoomId.trim()
        val encBody = executeGet("https://www.douyu.com/swf_api/homeH5Enc?rids=$cleanId")
            ?: throw IllegalStateException("无法获取斗鱼播放签名脚本")
        val encRoot = json.parseToJsonElement(encBody).jsonObject
        val jsCode = encRoot["data"]?.jsonObject?.str("room$cleanId").orEmpty()
        if (jsCode.isBlank()) {
            throw IllegalStateException("斗鱼未返回该房间的签名脚本")
        }
        val tt = System.currentTimeMillis() / 1000L
        val signedArgs = jsSigner.evaluateSign(jsCode, cleanId, DID, tt)
            ?: throw IllegalStateException("斗鱼播放签名计算失败")

        val rate = preferredQn.coerceAtLeast(0)
        fun requestPlayData(reqRate: Int, cdnCode: String = ""): JsonObject? {
            val form = "$signedArgs&cdn=$cdnCode&rate=$reqRate&ver=Douyu_223061205&iar=1&ive=1&hevc=0&fa=0"
            val body = executePost(
                url = "https://www.douyu.com/lapi/live/getH5Play/$cleanId",
                formBody = form,
                referer = "https://www.douyu.com/$cleanId",
            ) ?: return null
            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
            if (root.intVal("error") != 0) return null
            return root["data"]?.jsonObject
        }

        fun streamQualityScore(d: JsonObject): Int {
            val live = d.str("rtmp_live")
            val bitMatch = Regex("_(\\d{3,5})p?\\.").find(live)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (bitMatch != null && bitMatch > 0) return bitMatch
            // No bitrate suffix usually means 原画 (highest native source!)
            return when (d.intVal("rate")) {
                0 -> 10_000
                4 -> 4_000
                3 -> 2_000
                2 -> 900
                else -> 500
            }
        }

        var data = requestPlayData(rate)
            ?: return@withContext LivePlayInfo(
                realRoomId = cleanId,
                status = LiveRoomStatus.OFFLINE,
                currentQn = rate,
                qualities = emptyList(),
                lines = emptyList(),
            )

        // Auto-upgrade when Douyu guest mode downgrades rate=0 to 900kbps (_900.flv):
        // Verified live: requesting rate=2 or rate=4 often unlocks 4000kbps (蓝光4M) instead of 900kbps!
        if (preferredQn <= 0 && streamQualityScore(data) <= 1_200) {
            for (probeRate in listOf(2, 4, 3)) {
                val cand = requestPlayData(probeRate) ?: continue
                if (streamQualityScore(cand) > streamQualityScore(data)) {
                    data = cand
                    if (streamQualityScore(data) >= 3_500) break
                }
            }
        }

        val qualities = data["multirates"]?.jsonArray.orEmpty().mapNotNull { elem ->
            val obj = elem.jsonObject
            val label = obj.str("name")
            val r = obj.intVal("rate")
            val bit = obj.intVal("bit")
            if (label.isBlank()) null else (LivePlayQuality(qn = r, label = label) to bit)
        }.sortedWith(compareBy<Pair<LivePlayQuality, Int>> { if (it.first.qn == 0) 0 else 1 }.thenByDescending { it.second })
            .map { it.first }
            .ifEmpty { listOf(LivePlayQuality(qn = 0, label = "原画")) }

        val activeRate = data.intVal("rate")
        val headers = mapOf(
            "Referer" to "https://www.douyu.com/$cleanId",
            "User-Agent" to DESKTOP_UA,
        )
        val lines = mutableListOf<LiveStreamLine>()

        fun addLine(rtmpUrl: String, rtmpLive: String, cdnLabel: String, idx: Int) {
            val cleanBase = rtmpUrl.trim().trimEnd('/')
            val cleanLive = rtmpLive.trim().replace("&amp;", "&")
            if (cleanBase.isBlank() || cleanLive.isBlank()) return
            val fullUrl = "$cleanBase/$cleanLive"
            val host = runCatching { URI(fullUrl).host.orEmpty() }.getOrDefault("")
            lines += LiveStreamLine(
                id = "douyu_${cdnLabel}_$idx",
                label = "斗鱼 $cdnLabel",
                url = fullUrl,
                host = host,
                protocol = if (cleanLive.contains(".m3u8", ignoreCase = true)) LiveStreamProtocol.HLS_TS else LiveStreamProtocol.HTTP_FLV,
                codec = "avc",
                qn = activeRate,
                headers = headers,
            )
        }

        val defaultCdn = data.str("rtmp_cdn").ifBlank { "主线路" }
        addLine(data.str("rtmp_url"), data.str("rtmp_live"), defaultCdn, 0)

        // Fetch up to 2 backup CDN lines (skipping scdn if primary already exists)
        val cdns = data["cdnsWithName"]?.jsonArray.orEmpty()
            .mapNotNull { elem ->
                val obj = elem.jsonObject
                val code = obj.str("cdn")
                val name = obj.str("name").ifBlank { code }
                if (code.isBlank() || code == defaultCdn || code.startsWith("scdn")) null else (code to name)
            }
            .take(2)
        cdns.forEachIndexed { idx, (cdnCode, cdnName) ->
            runCatching {
                val backupForm = "$signedArgs&cdn=$cdnCode&rate=$activeRate&ver=Douyu_223061205&iar=1&ive=1&hevc=0&fa=0"
                val bBody = executePost(
                    url = "https://www.douyu.com/lapi/live/getH5Play/$cleanId",
                    formBody = backupForm,
                    referer = "https://www.douyu.com/$cleanId",
                ) ?: return@runCatching
                val bData = json.parseToJsonElement(bBody).jsonObject["data"]?.jsonObject ?: return@runCatching
                addLine(bData.str("rtmp_url"), bData.str("rtmp_live"), cdnName, idx + 1)
            }
        }

        LivePlayInfo(
            realRoomId = cleanId,
            status = LiveRoomStatus.LIVE,
            currentQn = activeRate,
            qualities = qualities,
            lines = lines.distinctBy { it.url },
        )
    }

    override suspend fun getLiveStatus(roomId: String): LiveRoomStatus =
        runCatching { getRoomDetail(roomId).status }.getOrDefault(LiveRoomStatus.UNKNOWN)

    override fun createDanmakuClient(): LiveDanmakuClient = DouyuLiveDanmakuClient(httpClient)

    override fun parseRoomIdFromInput(rawInput: String): String? {
        val trimmed = rawInput.trim()
        ROOM_URL_REGEX.find(trimmed)?.let { return it.groupValues[1] }
        return trimmed.takeIf { it.matches(Regex("^\\d{2,12}$")) }
    }

    private fun parseRoomList(url: String, page: Int): LiveRoomPage {
        val body = executeGet(url) ?: return LiveRoomPage(emptyList(), hasMore = false, nextPage = page)
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return LiveRoomPage(emptyList(), hasMore = false, nextPage = page)
        val data = root["data"]?.jsonObject ?: return LiveRoomPage(emptyList(), hasMore = false, nextPage = page)
        val rl = data["rl"]?.jsonArray.orEmpty()
        val pgcnt = data.intVal("pgcnt")
        val rooms = rl.mapNotNull { elem ->
            val obj = elem.jsonObject
            if (obj.intVal("type") != 1) return@mapNotNull null
            val rid = obj.str("rid").ifBlank { obj.longVal("rid").takeIf { it > 0 }?.toString().orEmpty() }
            if (rid.isBlank()) return@mapNotNull null
            LiveRoom(
                platform = LivePlatform.DOUYU,
                roomId = rid,
                title = obj.str("rn").ifBlank { "斗鱼直播间 $rid" },
                coverUrl = normalizeUrl(obj.str("rs16").ifBlank { obj.str("rs1") }),
                anchorName = obj.str("nn").ifBlank { "斗鱼主播" },
                anchorAvatar = normalizeUrl(obj.str("av")),
                areaName = obj.str("c2name"),
                popularity = obj.longVal("ol"),
                status = LiveRoomStatus.LIVE,
            )
        }
        return LiveRoomPage(
            rooms = rooms,
            hasMore = if (pgcnt > 0) page < pgcnt else rooms.size >= 20,
            nextPage = page + 1,
        )
    }

    private fun parseHotNum(raw: String): Long {
        val t = raw.trim()
        if (t.isBlank()) return 0L
        return if (t.endsWith("万")) {
            ((t.removeSuffix("万").toDoubleOrNull() ?: 0.0) * 10_000.0).toLong()
        } else {
            t.toLongOrNull() ?: 0L
        }
    }

    private fun executeGet(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Referer", "https://www.douyu.com/")
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull()
    }

    private fun executePost(url: String, formBody: String, referer: String): String? {
        val mediaType = "application/x-www-form-urlencoded; charset=utf-8".toMediaType()
        val cookie = MultiPlatformLiveAuthManager.getCookieHeader(LivePlatform.DOUYU)
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Referer", referer)
        if (cookie.isNotBlank()) {
            reqBuilder.header("Cookie", cookie)
        }
        val req = reqBuilder.post(formBody.toRequestBody(mediaType)).build()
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
