package com.bilipure.music.core.live.huya

import com.bilipure.music.BuildConfig
import com.bilipure.music.core.live.HuyaDanmakuSessionInfo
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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Independent Kotlin implementation of Huya Live (虎牙直播) provider:
 * - Zero login required, zero API key required
 * - Verified live FLV / HLS playback via `mp.huya.com/cache.php?m=Live&do=profileRoom` + antiCode MD5 signing
 */
class HuyaLiveProvider(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build(),
) : LiveProvider {

    override val platform: LivePlatform = LivePlatform.HUYA
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    companion object {
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        private const val HYSDK_UA =
            "HYSDK(Windows, 30000002)_APP(pc_exe&7060000&official)_SDK(trans&2.32.3.5646)"
        private val ROOM_URL_REGEX = Regex("""huya\.com/([a-zA-Z0-9_-]+)""", RegexOption.IGNORE_CASE)

        private val TOP_BUSS_TYPES = listOf(
            "1" to "网游竞技",
            "2" to "单机热游",
            "8" to "娱乐天地",
            "3" to "手游休闲",
        )
    }

    override suspend fun getCategories(): List<LiveCategory> = withContext(Dispatchers.IO) {
        TOP_BUSS_TYPES.map { (bussId, bussName) ->
            val subs = runCatching {
                val body = executeGet("https://live.cdn.huya.com/liveconfig/game/bussLive?bussType=$bussId")
                    ?: return@runCatching emptyList<LiveSubCategory>()
                val root = json.parseToJsonElement(body).jsonObject
                val arr = root["data"]?.jsonArray ?: return@runCatching emptyList<LiveSubCategory>()
                arr.mapNotNull { elem ->
                    val obj = elem.jsonObject
                    val gid = obj.str("gid").ifBlank { obj.longVal("gid").takeIf { it > 0 }?.toString().orEmpty() }
                    val name = obj.str("gameFullName").ifBlank { obj.str("gameShortName") }
                    if (gid.isBlank() || name.isBlank()) return@mapNotNull null
                    LiveSubCategory(
                        id = gid,
                        parentId = bussId,
                        name = name,
                        parentName = bussName,
                        picUrl = "https://huyaimg.msstatic.com/cdnimage/game/$gid-MS.jpg",
                    )
                }.take(40)
            }.getOrDefault(emptyList())
            LiveCategory(id = bussId, name = bussName, children = subs)
        }
    }

    override suspend fun getRecommendedRooms(page: Int): LiveRoomPage = withContext(Dispatchers.IO) {
        val url = "https://www.huya.com/cache.php?m=LiveList&do=getLiveListByPage&tagAll=0&page=$page"
        parseLiveListPage(url, page)
    }

    override suspend fun getCategoryRooms(
        parentAreaId: String,
        areaId: String,
        page: Int,
    ): LiveRoomPage = withContext(Dispatchers.IO) {
        val url = if (areaId.isNotBlank() && areaId != "0") {
            "https://www.huya.com/cache.php?m=LiveList&do=getLiveListByPage&gameId=$areaId&tagAll=0&page=$page"
        } else {
            // Map parent bussId to popular game or fallback to all live list
            val fallbackGid = when (parentAreaId) {
                "1" -> "1"      // 英雄联盟
                "2" -> "1732"   // 主机游戏
                "8" -> "2135"   // 一起看
                "3" -> "2336"   // 王者荣耀
                else -> ""
            }
            if (fallbackGid.isNotBlank()) {
                "https://www.huya.com/cache.php?m=LiveList&do=getLiveListByPage&gameId=$fallbackGid&tagAll=0&page=$page"
            } else {
                "https://www.huya.com/cache.php?m=LiveList&do=getLiveListByPage&tagAll=0&page=$page"
            }
        }
        parseLiveListPage(url, page)
    }

    override suspend fun searchRoomsAndAnchors(
        keyword: String,
        page: Int,
    ): LiveSearchResult = withContext(Dispatchers.IO) {
        val q = keyword.trim()
        if (q.isBlank()) return@withContext LiveSearchResult(emptyList(), emptyList())
        val start = ((page - 1).coerceAtLeast(0)) * 20
        val encoded = URLEncoder.encode(q, "UTF-8")
        val url = "https://search.cdn.huya.com/?m=Search&do=getSearchContent&q=$encoded&uid=0&v=4&typ=-5&livestate=0&rows=20&start=$start"
        val body = executeGet(url) ?: return@withContext LiveSearchResult(emptyList(), emptyList())
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return@withContext LiveSearchResult(emptyList(), emptyList())
        val responseObj = root["response"]?.jsonObject ?: return@withContext LiveSearchResult(emptyList(), emptyList())
        val docs = responseObj["3"]?.jsonObject?.get("docs")?.jsonArray.orEmpty()
        val rooms = docs.mapNotNull { elem ->
            val obj = elem.jsonObject
            val roomId = obj.str("room_id").ifBlank { obj.longVal("room_id").takeIf { it > 0 }?.toString().orEmpty() }
            if (roomId.isBlank()) return@mapNotNull null
            val title = obj.str("game_introduction").ifBlank { obj.str("game_roomName") }.ifBlank { "虎牙直播间 $roomId" }
            val nick = obj.str("game_nick").ifBlank { "虎牙主播" }
            LiveRoom(
                platform = LivePlatform.HUYA,
                roomId = roomId,
                title = title,
                coverUrl = normalizeUrl(obj.str("game_screenshot")),
                anchorName = nick,
                anchorAvatar = normalizeUrl(obj.str("game_avatarUrl180").ifBlank { obj.str("game_avatarUrl52") }),
                areaName = obj.str("gameName"),
                popularity = obj.longVal("game_total_count"),
                status = LiveRoomStatus.LIVE,
            )
        }
        val anchorDocs = responseObj["1"]?.jsonObject?.get("docs")?.jsonArray.orEmpty()
        val anchors = anchorDocs.mapNotNull { elem ->
            val obj = elem.jsonObject
            val roomId = obj.str("room_id").ifBlank { obj.longVal("room_id").takeIf { it > 0 }?.toString().orEmpty() }
            if (roomId.isBlank()) return@mapNotNull null
            LiveAnchor(
                platform = LivePlatform.HUYA,
                uid = obj.longVal("uid"),
                roomId = roomId,
                name = obj.str("game_nick").ifBlank { "虎牙主播" },
                avatarUrl = normalizeUrl(obj.str("game_avatarUrl180").ifBlank { obj.str("game_avatarUrl52") }),
                isLive = obj.intVal("gameLiveOn") == 1,
                areaName = obj.str("gameName"),
                fansCount = obj.longVal("game_activityCount").takeIf { it > 0 },
                liveTitle = obj.str("game_introduction"),
            )
        }
        LiveSearchResult(
            rooms = rooms,
            anchors = anchors,
            hasMoreRooms = rooms.size >= 20,
            hasMoreAnchors = anchors.size >= 20,
        )
    }

    override suspend fun searchAnchors(keyword: String, page: Int): Pair<List<LiveAnchor>, Boolean> {
        val res = searchRoomsAndAnchors(keyword, page)
        return res.anchors to res.hasMoreAnchors
    }

    override suspend fun getRoomDetail(roomId: String): LiveRoomDetail = withContext(Dispatchers.IO) {
        val cleanId = roomId.trim()
        val body = executeGet("https://mp.huya.com/cache.php?m=Live&do=profileRoom&roomid=$cleanId")
            ?: throw IllegalStateException("无法连接虎牙直播间 $cleanId")
        val root = json.parseToJsonElement(body).jsonObject
        val data = root["data"]?.jsonObject ?: throw IllegalStateException("未找到虎牙直播间 $cleanId")
        val profile = data["profileInfo"]?.jsonObject
        val liveData = data["liveData"]?.jsonObject
        val liveStatusRaw = data.str("liveStatus")
        val status = when {
            liveStatusRaw.equals("ON", ignoreCase = true) -> LiveRoomStatus.LIVE
            liveStatusRaw.equals("REPLAY", ignoreCase = true) -> LiveRoomStatus.ROUND
            else -> LiveRoomStatus.OFFLINE
        }
        val realRoomId = profile?.str("profileRoom").orEmpty().ifBlank { cleanId }
        val nick = profile?.str("nick").orEmpty().ifBlank { liveData?.str("nick").orEmpty() }.ifBlank { "虎牙主播" }
        val title = liveData?.str("introduction").orEmpty().ifBlank { liveData?.str("roomName").orEmpty() }.ifBlank { "$nick 的直播间" }

        val firstBaseStream = data["stream"]?.jsonObject
            ?.get("baseSteamInfoList")?.jsonArray
            ?.firstOrNull()?.let { runCatching { it.jsonObject }.getOrNull() }

        val presenterUid = firstBaseStream?.longVal("lPresenterUid")?.takeIf { it > 0L }
            ?: profile?.longVal("uid")?.takeIf { it > 0L }
            ?: liveData?.longVal("uid")?.takeIf { it > 0L }
            ?: 0L
        val ayyuid = profile?.longVal("yyid")?.takeIf { it > 0L }
            ?: liveData?.longVal("yyid")?.takeIf { it > 0L }
            ?: presenterUid
        val topChannelId = firstBaseStream?.longVal("lChannelId")?.takeIf { it > 0L }
            ?: data.longVal("chTopId").takeIf { it > 0L }
            ?: liveData?.longVal("channel")?.takeIf { it > 0L }
            ?: 0L
        val subChannelId = firstBaseStream?.longVal("lSubChannelId")?.takeIf { it > 0L }
            ?: data.longVal("subChannelId").takeIf { it > 0L }
            ?: topChannelId
        val identitySource = when {
            firstBaseStream != null && topChannelId > 0L -> "stream_base"
            topChannelId > 0L && presenterUid > 0L -> "profile_liveData"
            presenterUid > 0L -> "profile_only"
            else -> "incomplete"
        }
        val sessionInfo = HuyaDanmakuSessionInfo(
            inputRoomId = cleanId,
            profileRoomId = realRoomId,
            presenterUid = presenterUid,
            ayyuid = ayyuid,
            topChannelId = topChannelId,
            subChannelId = subChannelId,
            identitySource = identitySource,
        )
        LiveRoomDetail(
            platform = LivePlatform.HUYA,
            roomId = realRoomId,
            shortId = cleanId,
            title = title,
            description = liveData?.str("gameFullName").orEmpty(),
            coverUrl = normalizeUrl(liveData?.str("screenshot").orEmpty()),
            anchorUid = presenterUid,
            anchorName = nick,
            anchorAvatar = normalizeUrl(profile?.str("avatar180").orEmpty()),
            areaName = liveData?.str("gameFullName").orEmpty(),
            popularity = liveData?.longVal("totalCount") ?: 0L,
            status = status,
            roomUrl = "https://www.huya.com/$realRoomId",
            danmakuAuth = if (sessionInfo.isComplete) {
                LiveDanmakuAuth(
                    realRoomId = realRoomId.toLongOrNull() ?: sessionInfo.effectiveTopSid,
                    uid = sessionInfo.effectiveAyyuid,
                    token = sessionInfo.effectiveTopSid.toString(),
                    buvid = sessionInfo.effectiveSubSid.toString(),
                    huyaSession = sessionInfo,
                )
            } else null,
        )
    }

    override suspend fun getPlayInfo(
        realRoomId: String,
        preferredQn: Int,
    ): LivePlayInfo = withContext(Dispatchers.IO) {
        val cleanId = realRoomId.trim()
        val body = executeGet("https://mp.huya.com/cache.php?m=Live&do=profileRoom&roomid=$cleanId")
            ?: throw IllegalStateException("无法获取虎牙直播流")
        val root = json.parseToJsonElement(body).jsonObject
        val data = root["data"]?.jsonObject ?: throw IllegalStateException("未找到虎牙直播流数据")
        val liveStatusRaw = data.str("liveStatus")
        if (!liveStatusRaw.equals("ON", ignoreCase = true)) {
            return@withContext LivePlayInfo(
                realRoomId = cleanId,
                status = if (liveStatusRaw.equals("REPLAY", ignoreCase = true)) LiveRoomStatus.ROUND else LiveRoomStatus.OFFLINE,
                currentQn = 0,
                qualities = emptyList(),
                lines = emptyList(),
            )
        }
        val streamObj = data["stream"]?.jsonObject ?: throw IllegalStateException("虎牙未返回播放流信息")
        val baseList = streamObj["baseSteamInfoList"]?.jsonArray.orEmpty()
        val presenterUid = data["profileInfo"]?.jsonObject?.longVal("uid")?.takeIf { it > 0L }
            ?: Random.nextLong(12340000L, 12349999L)

        // Prefer liveData.bitRateInfo (includes 原画 / 蓝光50M with iBitRate=0), then fallback to flv.rateArray
        val bitRateList = (data["liveData"]?.jsonObject?.get("bitRateInfo") as? JsonPrimitive)?.contentOrNull?.let {
            runCatching { json.parseToJsonElement(it).jsonArray }.getOrNull()
        } ?: streamObj["flv"]?.jsonObject?.get("rateArray")?.jsonArray.orEmpty()

        val qualities = mutableListOf<LivePlayQuality>()
        for (elem in bitRateList) {
            val obj = elem.jsonObject
            val label = obj.str("sDisplayName")
            val rate = obj.intVal("iBitRate")
            if (label.isNotBlank() && qualities.none { it.qn == rate }) {
                qualities += LivePlayQuality(qn = rate, label = label)
            }
        }
        if (qualities.none { it.qn == 0 }) {
            qualities.add(0, LivePlayQuality(qn = 0, label = "原画"))
        }
        // Sort: 原画 (qn == 0) first, then highest bitrate descending
        qualities.sortWith(compareBy<LivePlayQuality> { if (it.qn == 0) 0 else 1 }.thenByDescending { it.qn })

        val activeQn = if (preferredQn > 0 && qualities.any { it.qn == preferredQn }) {
            preferredQn
        } else {
            0 // Default to 原画 (no ratio throttle)
        }

        val lines = mutableListOf<LiveStreamLine>()
        val headers = mapOf("User-Agent" to HYSDK_UA)
        baseList.forEachIndexed { idx, elem ->
            val st = elem.jsonObject
            val cdnType = st.str("sCdnType").ifBlank { "CDN${idx + 1}" }
            val streamName = st.str("sStreamName")
            val flvBase = normalizeUrl(st.str("sFlvUrl"))
            val flvSuffix = st.str("sFlvUrlSuffix").ifBlank { "flv" }
            val flvAnti = st.str("sFlvAntiCode")
            if (flvBase.isNotBlank() && streamName.isNotBlank() && flvAnti.isNotBlank()) {
                val signedQuery = buildAntiCode(streamName, presenterUid, flvAnti, activeQn)
                if (signedQuery.isNotBlank()) {
                    val fullUrl = "$flvBase/$streamName.$flvSuffix?$signedQuery"
                    val host = runCatching { URI(fullUrl).host.orEmpty() }.getOrDefault("")
                    lines += LiveStreamLine(
                        id = "huya_flv_${cdnType}_$idx",
                        label = "虎牙 $cdnType (FLV 高清)",
                        url = fullUrl,
                        host = host,
                        protocol = LiveStreamProtocol.HTTP_FLV,
                        codec = "avc",
                        qn = activeQn,
                        headers = headers,
                    )
                }
            }
            val hlsBase = normalizeUrl(st.str("sHlsUrl"))
            val hlsSuffix = st.str("sHlsUrlSuffix").ifBlank { "m3u8" }
            val hlsAnti = st.str("sHlsAntiCode")
            if (hlsBase.isNotBlank() && streamName.isNotBlank() && hlsAnti.isNotBlank()) {
                val signedQuery = buildAntiCode(streamName, presenterUid, hlsAnti, activeQn)
                if (signedQuery.isNotBlank()) {
                    val fullUrl = "$hlsBase/$streamName.$hlsSuffix?$signedQuery"
                    val host = runCatching { URI(fullUrl).host.orEmpty() }.getOrDefault("")
                    lines += LiveStreamLine(
                        id = "huya_hls_${cdnType}_$idx",
                        label = "虎牙 $cdnType (HLS)",
                        url = fullUrl,
                        host = host,
                        protocol = LiveStreamProtocol.HLS_TS,
                        codec = "avc",
                        qn = activeQn,
                        headers = headers,
                    )
                }
            }
        }

        LivePlayInfo(
            realRoomId = cleanId,
            status = LiveRoomStatus.LIVE,
            currentQn = activeQn,
            qualities = qualities,
            lines = lines,
        )
    }

    override suspend fun getLiveStatus(roomId: String): LiveRoomStatus =
        runCatching { getRoomDetail(roomId).status }.getOrDefault(LiveRoomStatus.UNKNOWN)

    override fun createDanmakuClient(): LiveDanmakuClient =
        HuyaLiveDanmakuClient(httpClient = httpClient, debugLoggingEnabled = BuildConfig.DEBUG)

    override fun parseRoomIdFromInput(rawInput: String): String? {
        val trimmed = rawInput.trim()
        ROOM_URL_REGEX.find(trimmed)?.let { return it.groupValues[1] }
        return trimmed.takeIf { it.matches(Regex("^\\d{3,12}$")) }
    }

    private fun parseLiveListPage(url: String, page: Int): LiveRoomPage {
        val body = executeGet(url) ?: return LiveRoomPage(emptyList(), hasMore = false, nextPage = page)
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return LiveRoomPage(emptyList(), hasMore = false, nextPage = page)
        val data = root["data"]?.jsonObject ?: return LiveRoomPage(emptyList(), hasMore = false, nextPage = page)
        val arr = data["datas"]?.jsonArray.orEmpty()
        val totalPage = data.intVal("totalPage")
        val rooms = arr.mapNotNull { elem ->
            val obj = elem.jsonObject
            val roomId = obj.str("profileRoom")
            if (roomId.isBlank()) return@mapNotNull null
            val title = obj.str("introduction").ifBlank { obj.str("roomName") }.ifBlank { "虎牙直播" }
            val nick = obj.str("nick").ifBlank { "虎牙主播" }
            val coverRaw = obj.str("screenshot")
            val cover = normalizeUrl(if (coverRaw.isNotBlank() && !coverRaw.contains("?")) "$coverRaw?x-oss-process=style/w338_h190&" else coverRaw)
            LiveRoom(
                platform = LivePlatform.HUYA,
                roomId = roomId,
                title = title,
                coverUrl = cover,
                anchorName = nick,
                anchorAvatar = normalizeUrl(obj.str("avatar180")),
                anchorUid = obj.longVal("uid"),
                areaName = obj.str("gameFullName"),
                popularity = obj.longVal("totalCount"),
                status = LiveRoomStatus.LIVE,
            )
        }
        return LiveRoomPage(
            rooms = rooms,
            hasMore = if (totalPage > 0) page < totalPage else rooms.size >= 20,
            nextPage = page + 1,
        )
    }

    /**
     * Generates signed Huya antiCode query parameters with proper rotl64 UID transform & 原画 support.
     */
    private fun buildAntiCode(streamName: String, presenterUid: Long, antiCode: String, bitRate: Int): String {
        val qs = parseQueryString(antiCode)
        val fmEncoded = qs["fm"] ?: return ""
        val fmDecoded = runCatching {
            String(java.util.Base64.getDecoder().decode(URLDecoder.decode(fmEncoded, "UTF-8")), Charsets.UTF_8)
        }.getOrNull() ?: return ""
        val wsSecretPrefix = fmDecoded.substringBefore("_")
        val nowMs = System.currentTimeMillis()
        val seqid = (presenterUid + nowMs).toString()
        val ctype = qs["ctype"].orEmpty().ifBlank { "huya_live" }
        val t = qs["t"].orEmpty().ifBlank { "100" }
        val isWap = t == "103"
        val calcUid = if (isWap) presenterUid else rotl64(presenterUid)
        val wsTime = qs["wsTime"].orEmpty()
        val fs = qs["fs"].orEmpty()

        val wsSecretHash = md5Hex("$seqid|$ctype|$t")
        val wsSecret = md5Hex("${wsSecretPrefix}_${calcUid}_${streamName}_${wsSecretHash}_${wsTime}")
        val params = LinkedHashMap<String, String>()
        params["wsSecret"] = wsSecret
        params["wsTime"] = wsTime
        params["seqid"] = seqid
        params["ctype"] = ctype
        params["ver"] = "1"
        params["fs"] = fs
        params["u"] = calcUid.toString()
        params["t"] = t
        params["sv"] = "2401090219"
        params["sdk_sid"] = nowMs.toString()
        params["codec"] = "264"
        // Omit ratio when bitRate == 0 so Huya serves native 原画 without transcode downgrade
        if (bitRate > 0) {
            params["ratio"] = bitRate.toString()
        }
        return params.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
    }

    private fun rotl64(t: Long): Long {
        val low = t and 0xFFFFFFFFL
        val rotatedLow = ((low shl 8) or (low ushr 24)) and 0xFFFFFFFFL
        val high = t and 0xFFFFFFFF00000000UL.toLong()
        return high or rotatedLow
    }

    private fun parseQueryString(query: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        query.split("&").forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val k = pair.substring(0, idx)
                val v = pair.substring(idx + 1)
                map[k] = v
            }
        }
        return map
    }

    private fun md5Hex(input: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun executeGet(url: String): String? {
        val cookie = MultiPlatformLiveAuthManager.getCookieHeader(LivePlatform.HUYA)
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Referer", "https://www.huya.com/")
        if (cookie.isNotBlank()) {
            reqBuilder.header("Cookie", cookie)
        }
        val req = reqBuilder.build()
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
