package com.bilipure.music.core.live.douyin

import com.bilipure.music.core.live.LiveAnchor
import com.bilipure.music.core.live.LiveCategory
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Independent Kotlin implementation of Douyin Live (抖音直播) provider:
 * - Zero login required for popular streams (auto-acquires anonymous `ttwid`),
 *   and seamlessly uses user's official WebView Cookie from [MultiPlatformLiveAuthManager] when signed in.
 * - Parses SSR `self.__pace_f.push` payloads directly from `live.douyin.com` category & room pages.
 * - Exposes native multi-quality HTTP-FLV & HLS streams (原画 / 蓝光 / 超清 / 高清 / 标清) for Media3 ExoPlayer.
 */
class DouyinLiveProvider(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build(),
) : LiveProvider {

    override val platform: LivePlatform = LivePlatform.DOUYIN
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile
    private var anonymousTtwid: String = ""

    @Volatile
    private var ttwidFetchedAtMs: Long = 0L

    private val roomMetaCache = ConcurrentHashMap<String, LiveRoom>()

    companion object {
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        private const val LIVE_REFERER = "https://live.douyin.com/"
        private val PACE_CHUNK_REGEX = Regex("""self\.__pace_f\.push\(\[1,"((?:[^"\\]|\\.)*)"\]\)""")
        private val ROOM_URL_REGEX = Regex("""live\.douyin\.com/(\d+)""", RegexOption.IGNORE_CASE)

        // Verified Douyin categorynew/{type}_{id} paths
        private val DEFAULT_CATEGORIES = listOf(
            LiveCategory(id = "all", name = "热门直播", children = emptyList()),
            LiveCategory(
                id = "4_103",
                name = "游戏",
                children = listOf(
                    LiveSubCategory("4_103", "4_103", "全部游戏", "游戏"),
                    LiveSubCategory("1_1010045", "4_103", "王者荣耀", "游戏"),
                    LiveSubCategory("1_1010032", "4_103", "和平精英", "游戏"),
                    LiveSubCategory("1_1010017", "4_103", "无畏契约", "游戏"),
                    LiveSubCategory("1_1010001", "4_103", "英雄联盟", "游戏"),
                ),
            ),
            LiveCategory(
                id = "4_102",
                name = "音乐",
                children = listOf(LiveSubCategory("4_102", "4_102", "音乐现场", "音乐")),
            ),
            LiveCategory(
                id = "4_105",
                name = "舞蹈",
                children = listOf(LiveSubCategory("4_105", "4_105", "舞蹈热舞", "舞蹈")),
            ),
            LiveCategory(
                id = "4_104",
                name = "娱乐",
                children = listOf(LiveSubCategory("4_104", "4_104", "娱乐天地", "娱乐")),
            ),
            LiveCategory(
                id = "4_101",
                name = "户外",
                children = listOf(LiveSubCategory("4_101", "4_101", "户外生活", "户外")),
            ),
        )

        private val RECOMMEND_SLUGS_BY_PAGE = listOf(
            listOf("4_103", "4_102", "4_105"),
            listOf("4_104", "1_1010045", "1_1010017"),
            listOf("1_1010032", "1_1010001", "4_101"),
        )

        private val QUALITY_ORDER = listOf(
            Triple("ORIGIN", 10000, "原画"),
            Triple("FULL_HD1", 4000, "蓝光"),
            Triple("HD1", 2500, "超清"),
            Triple("SD1", 1500, "高清"),
            Triple("SD2", 800, "标清"),
        )
    }

    override suspend fun getCategories(): List<LiveCategory> = DEFAULT_CATEGORIES

    override suspend fun getRecommendedRooms(page: Int): LiveRoomPage = withContext(Dispatchers.IO) {
        val pageIdx = (page - 1).coerceAtLeast(0)
        if (pageIdx >= RECOMMEND_SLUGS_BY_PAGE.size) {
            return@withContext LiveRoomPage(emptyList(), hasMore = false, nextPage = page)
        }
        val slugs = RECOMMEND_SLUGS_BY_PAGE[pageIdx]
        val buckets = coroutineScope {
            slugs.map { slug ->
                async {
                    runCatching { fetchCategoryPageRooms(slug) }.getOrDefault(emptyList())
                }
            }.awaitAll()
        }
        val merged = ArrayList<LiveRoom>()
        val seen = HashSet<String>()
        val maxLen = buckets.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (b in buckets) {
                val room = b.getOrNull(i) ?: continue
                if (seen.add(room.roomId)) {
                    merged.add(room)
                    roomMetaCache[room.roomId] = room
                }
            }
        }
        LiveRoomPage(
            rooms = merged,
            hasMore = pageIdx + 1 < RECOMMEND_SLUGS_BY_PAGE.size && merged.isNotEmpty(),
            nextPage = page + 1,
        )
    }

    override suspend fun getCategoryRooms(
        parentAreaId: String,
        areaId: String,
        page: Int,
    ): LiveRoomPage = withContext(Dispatchers.IO) {
        if (parentAreaId == "all" || (parentAreaId.isBlank() && areaId.isBlank())) {
            return@withContext getRecommendedRooms(page)
        }
        if (page > 1) {
            return@withContext LiveRoomPage(emptyList(), hasMore = false, nextPage = page)
        }
        val slug = areaId.takeIf { it.contains('_') }
            ?: parentAreaId.takeIf { it.contains('_') }
            ?: "4_103"
        val rooms = runCatching { fetchCategoryPageRooms(slug) }.getOrDefault(emptyList())
        rooms.forEach { roomMetaCache[it.roomId] = it }
        LiveRoomPage(
            rooms = rooms,
            hasMore = false,
            nextPage = page + 1,
        )
    }

    override suspend fun searchRoomsAndAnchors(
        keyword: String,
        page: Int,
    ): LiveSearchResult = withContext(Dispatchers.IO) {
        val q = keyword.trim()
        if (q.isBlank()) return@withContext LiveSearchResult(emptyList(), emptyList())

        // Direct room ID or URL match
        parseRoomIdFromInput(q)?.let { rid ->
            val detail = runCatching { getRoomDetail(rid) }.getOrNull()
            if (detail != null && detail.status.isLive) {
                val card = LiveRoom(
                    platform = LivePlatform.DOUYIN,
                    roomId = detail.roomId,
                    title = detail.title,
                    coverUrl = detail.coverUrl,
                    anchorUid = detail.anchorUid,
                    anchorName = detail.anchorName,
                    anchorAvatar = detail.anchorAvatar,
                    areaName = detail.areaName,
                    popularity = detail.popularity,
                    status = detail.status,
                )
                return@withContext LiveSearchResult(rooms = listOf(card), anchors = emptyList(), hasMoreRooms = false)
            }
        }

        // Local search over cached + fresh recommended rooms
        val pool = if (roomMetaCache.isNotEmpty()) {
            roomMetaCache.values.toList()
        } else {
            getRecommendedRooms(1).rooms
        }
        val matched = pool.filter {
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
        val cleanId = parseRoomIdFromInput(roomId) ?: roomId.trim()
        val parsed = runCatching { fetchRoomPageState(cleanId) }.getOrNull()
        val cached = roomMetaCache[cleanId]

        val title = parsed?.title?.ifBlank { cached?.title.orEmpty() }?.ifBlank { "抖音直播间 $cleanId" }
            ?: cached?.title?.ifBlank { "抖音直播间 $cleanId" }
            ?: "抖音直播间 $cleanId"
        val anchorName = parsed?.anchorName?.ifBlank { cached?.anchorName.orEmpty() }?.ifBlank { "抖音主播 $cleanId" }
            ?: cached?.anchorName?.ifBlank { "抖音主播 $cleanId" }
            ?: "抖音主播 $cleanId"
        val coverUrl = parsed?.coverUrl?.ifBlank { cached?.coverUrl.orEmpty() } ?: cached?.coverUrl.orEmpty()
        val avatar = parsed?.anchorAvatar?.ifBlank { cached?.anchorAvatar.orEmpty() } ?: cached?.anchorAvatar.orEmpty()
        val areaName = parsed?.areaName?.ifBlank { cached?.areaName.orEmpty() }?.ifBlank { "抖音直播" }
            ?: cached?.areaName?.ifBlank { "抖音直播" }
            ?: "抖音直播"
        val status = parsed?.status ?: if (cached != null) LiveRoomStatus.LIVE else LiveRoomStatus.OFFLINE

        LiveRoomDetail(
            platform = LivePlatform.DOUYIN,
            roomId = cleanId,
            title = title,
            coverUrl = coverUrl,
            anchorUid = cleanId.toLongOrNull() ?: 0L,
            anchorName = anchorName,
            anchorAvatar = avatar,
            areaName = areaName,
            popularity = parsed?.popularity ?: cached?.popularity ?: 0L,
            status = status,
            roomUrl = "https://live.douyin.com/$cleanId",
        )
    }

    override suspend fun getPlayInfo(
        realRoomId: String,
        preferredQn: Int,
    ): LivePlayInfo = withContext(Dispatchers.IO) {
        val cleanId = parseRoomIdFromInput(realRoomId) ?: realRoomId.trim()
        val state = fetchRoomPageState(cleanId)
            ?: return@withContext LivePlayInfo(
                realRoomId = cleanId,
                status = LiveRoomStatus.OFFLINE,
                currentQn = 0,
                qualities = emptyList(),
                lines = emptyList(),
            )

        if (!state.status.isLive || (state.flvMap.isEmpty() && state.hlsMap.isEmpty())) {
            return@withContext LivePlayInfo(
                realRoomId = cleanId,
                status = LiveRoomStatus.OFFLINE,
                currentQn = 0,
                qualities = emptyList(),
                lines = emptyList(),
            )
        }

        val availableQualities = mutableListOf<Triple<LivePlayQuality, String?, String?>>()
        for ((key, qn, label) in QUALITY_ORDER) {
            val flv = state.flvMap[key]?.takeIf { it.isNotBlank() }
            val hls = state.hlsMap[key]?.takeIf { it.isNotBlank() }
            if (flv != null || hls != null) {
                availableQualities.add(Triple(LivePlayQuality(qn = qn, label = label), flv, hls))
            }
        }
        // Fallback if Douyin returns any custom quality keys not in QUALITY_ORDER
        if (availableQualities.isEmpty()) {
            val allKeys = (state.flvMap.keys + state.hlsMap.keys).distinct()
            allKeys.forEachIndexed { idx, k ->
                val flv = state.flvMap[k]?.takeIf { it.isNotBlank() }
                val hls = state.hlsMap[k]?.takeIf { it.isNotBlank() }
                if (flv != null || hls != null) {
                    availableQualities.add(Triple(LivePlayQuality(qn = 3000 - idx * 500, label = k), flv, hls))
                }
            }
        }

        if (availableQualities.isEmpty()) {
            return@withContext LivePlayInfo(
                realRoomId = cleanId,
                status = LiveRoomStatus.OFFLINE,
                currentQn = 0,
                qualities = emptyList(),
                lines = emptyList(),
            )
        }

        val chosen = if (preferredQn > 0) {
            availableQualities.firstOrNull { it.first.qn == preferredQn } ?: availableQualities.first()
        } else {
            availableQualities.first()
        }

        val headers = mapOf(
            "Referer" to LIVE_REFERER,
            "User-Agent" to DESKTOP_UA,
        )
        val lines = mutableListOf<LiveStreamLine>()
        chosen.second?.let { flvUrl ->
            val host = runCatching { URI(flvUrl).host.orEmpty() }.getOrDefault("")
            lines += LiveStreamLine(
                id = "douyin_flv_${chosen.first.qn}",
                label = "抖音 FLV 主线路 (${chosen.first.label})",
                url = flvUrl,
                host = host,
                protocol = LiveStreamProtocol.HTTP_FLV,
                codec = "avc",
                qn = chosen.first.qn,
                headers = headers,
            )
        }
        chosen.third?.let { hlsUrl ->
            val host = runCatching { URI(hlsUrl).host.orEmpty() }.getOrDefault("")
            lines += LiveStreamLine(
                id = "douyin_hls_${chosen.first.qn}",
                label = "抖音 HLS 线路 (${chosen.first.label})",
                url = hlsUrl,
                host = host,
                protocol = LiveStreamProtocol.HLS_TS,
                codec = "avc",
                qn = chosen.first.qn,
                headers = headers,
            )
        }

        LivePlayInfo(
            realRoomId = cleanId,
            status = LiveRoomStatus.LIVE,
            currentQn = chosen.first.qn,
            qualities = availableQualities.map { it.first },
            lines = lines,
        )
    }

    override suspend fun getLiveStatus(roomId: String): LiveRoomStatus =
        runCatching {
            val state = fetchRoomPageState(parseRoomIdFromInput(roomId) ?: roomId.trim())
            state?.status ?: LiveRoomStatus.OFFLINE
        }.getOrDefault(LiveRoomStatus.UNKNOWN)

    override fun createDanmakuClient(): LiveDanmakuClient = NoOpLiveDanmakuClient()

    override fun parseRoomIdFromInput(rawInput: String): String? {
        val trimmed = rawInput.trim()
        ROOM_URL_REGEX.find(trimmed)?.let { return it.groupValues[1] }
        return trimmed.takeIf { it.matches(Regex("^\\d{4,16}$")) }
    }

    private data class ParsedRoomState(
        val webRid: String,
        val title: String,
        val coverUrl: String,
        val anchorName: String,
        val anchorAvatar: String,
        val areaName: String,
        val popularity: Long,
        val status: LiveRoomStatus,
        val flvMap: Map<String, String>,
        val hlsMap: Map<String, String>,
    )

    private fun fetchCategoryPageRooms(slug: String): List<LiveRoom> {
        val url = "https://live.douyin.com/categorynew/$slug"
        val html = executeGet(url) ?: return emptyList()
        val areaLabel = slugToLabel(slug)
        val out = ArrayList<LiveRoom>()
        val seen = HashSet<String>()

        for (decoded in extractPaceChunks(html)) {
            if (!decoded.contains("\"roomsData\"") && !decoded.contains("\"web_rid\"")) continue
            val roomsDataJson = extractBalancedObjectAfterKey(decoded, "\"roomsData\"") ?: continue
            val roomsObj = runCatching { json.parseToJsonElement(roomsDataJson).asObj() }.getOrNull() ?: continue
            val dataArr = roomsObj["data"] as? JsonArray ?: continue
            for (el in dataArr) {
                val entry = el.asObj() ?: continue
                val webRid = entry.str("web_rid").trim()
                val room = entry["room"].asObj() ?: continue
                if (webRid.isBlank() || !seen.add(webRid)) continue

                val title = room.str("title").trim().ifBlank { "抖音直播间 $webRid" }
                val owner = room["owner"].asObj()
                val anchorName = owner?.str("nickname").orEmpty().ifBlank { "抖音主播" }
                val avatar = normalizeUrl(
                    (owner?.get("avatar_thumb").asObj()?.get("url_list") as? JsonArray)
                        ?.firstOrNull()?.asStr().orEmpty()
                )
                val cover = normalizeUrl(
                    (room["cover"].asObj()?.get("url_list") as? JsonArray)
                        ?.firstOrNull()?.asStr().orEmpty()
                        .ifBlank { entry.str("cover") }
                )
                val pop = parsePopularity(
                    room["room_view_stats"].asObj()?.str("display_value").orEmpty()
                        .ifBlank { room["stats"].asObj()?.str("user_count_str").orEmpty() }
                )

                out.add(
                    LiveRoom(
                        platform = LivePlatform.DOUYIN,
                        roomId = webRid,
                        title = title,
                        coverUrl = cover,
                        anchorUid = webRid.toLongOrNull() ?: 0L,
                        anchorName = anchorName,
                        anchorAvatar = avatar,
                        areaName = areaLabel,
                        popularity = pop,
                        status = LiveRoomStatus.LIVE,
                    ),
                )
            }
            if (out.isNotEmpty()) break
        }
        return out
    }

    private fun fetchRoomPageState(webRid: String): ParsedRoomState? {
        val url = "https://live.douyin.com/$webRid"
        val html = executeGet(url) ?: return null

        for (decoded in extractPaceChunks(html)) {
            if (!decoded.contains("\"flv_pull_url\"") && !decoded.contains("\"hls_pull_url_map\"")) continue

            val roomJson = extractBalancedObjectAfterKey(decoded, "\"roomInfo\"")
                ?.let { runCatching { json.parseToJsonElement(it).asObj()?.get("room").asObj() }.getOrNull() }
                ?: extractBalancedObjectAfterKey(decoded, "\"room\"")
                    ?.let { runCatching { json.parseToJsonElement(it).asObj() }.getOrNull() }

            val streamUrlObj = roomJson?.get("stream_url").asObj()
                ?: extractBalancedObjectAfterKey(decoded, "\"stream_url\"")
                    ?.let { runCatching { json.parseToJsonElement(it).asObj() }.getOrNull() }
                ?: continue

            val flvMap = parseUrlMap(streamUrlObj["flv_pull_url"].asObj())
            val hlsMap = parseUrlMap(streamUrlObj["hls_pull_url_map"].asObj())
            if (flvMap.isEmpty() && hlsMap.isEmpty()) continue

            val statusInt = roomJson?.intVal("status", 2) ?: 2
            val status = if (statusInt == 2) LiveRoomStatus.LIVE else LiveRoomStatus.OFFLINE
            val title = roomJson?.str("title").orEmpty()
            val owner = roomJson?.get("owner").asObj()
            val anchorName = owner?.str("nickname").orEmpty()
            val avatar = normalizeUrl(
                (owner?.get("avatar_thumb").asObj()?.get("url_list") as? JsonArray)
                    ?.firstOrNull()?.asStr().orEmpty()
            )
            val cover = normalizeUrl(
                (roomJson?.get("cover").asObj()?.get("url_list") as? JsonArray)
                    ?.firstOrNull()?.asStr().orEmpty()
            )
            val pop = parsePopularity(
                roomJson?.get("room_view_stats").asObj()?.str("display_value").orEmpty()
                    .ifBlank { roomJson?.get("stats").asObj()?.str("user_count_str").orEmpty() }
            )

            return ParsedRoomState(
                webRid = webRid,
                title = title,
                coverUrl = cover,
                anchorName = anchorName,
                anchorAvatar = avatar,
                areaName = "抖音直播",
                popularity = pop,
                status = status,
                flvMap = flvMap,
                hlsMap = hlsMap,
            )
        }
        return null
    }

    private fun extractPaceChunks(html: String): List<String> {
        val list = ArrayList<String>()
        for (match in PACE_CHUNK_REGEX.findAll(html)) {
            val raw = match.groupValues[1]
            val decoded = runCatching {
                (json.parseToJsonElement("\"$raw\"") as? JsonPrimitive)?.contentOrNull
            }.getOrNull()
            if (!decoded.isNullOrBlank()) {
                list.add(decoded)
            }
        }
        return list
    }

    private fun extractBalancedObjectAfterKey(text: String, keyToken: String): String? {
        var searchFrom = 0
        while (searchFrom < text.length) {
            val idx = text.indexOf(keyToken, searchFrom)
            if (idx < 0) return null
            var colon = idx + keyToken.length
            while (colon < text.length && text[colon].isWhitespace()) colon++
            if (colon >= text.length || text[colon] != ':') {
                searchFrom = idx + keyToken.length
                continue
            }
            var start = colon + 1
            while (start < text.length && text[start].isWhitespace()) start++
            if (start >= text.length || text[start] != '{') {
                searchFrom = start
                continue
            }
            var depth = 0
            var inString = false
            var escaped = false
            for (i in start until text.length) {
                val ch = text[i]
                if (inString) {
                    if (escaped) {
                        escaped = false
                    } else if (ch == '\\') {
                        escaped = true
                    } else if (ch == '"') {
                        inString = false
                    }
                } else {
                    when (ch) {
                        '"' -> inString = true
                        '{' -> depth++
                        '}' -> {
                            depth--
                            if (depth == 0) {
                                return text.substring(start, i + 1)
                            }
                        }
                    }
                }
            }
            return null
        }
        return null
    }

    private fun parseUrlMap(obj: JsonObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for ((k, v) in obj) {
            val url = normalizeUrl(v.asStr())
            if (url.isNotBlank()) map[k] = url
        }
        return map
    }

    private fun buildCookieHeader(): String {
        val userCookie = MultiPlatformLiveAuthManager.getCookieHeader(LivePlatform.DOUYIN)
        if (userCookie.isNotBlank() && userCookie.contains("ttwid=")) {
            return userCookie
        }
        val ttwid = ensureAnonymousTtwid()
        return buildString {
            if (userCookie.isNotBlank()) {
                append(userCookie.trimEnd(';'))
                append("; ")
            }
            if (ttwid.isNotBlank()) {
                append("ttwid=")
                append(ttwid)
            } else {
                append("__ac_nonce=0654321abcdef01234567")
            }
        }
    }

    private fun ensureAnonymousTtwid(): String {
        val now = System.currentTimeMillis()
        if (anonymousTtwid.isNotBlank() && now - ttwidFetchedAtMs < 30 * 60_000L) {
            return anonymousTtwid
        }
        return runCatching {
            val req = Request.Builder()
                .url(LIVE_REFERER)
                .get()
                .header("User-Agent", DESKTOP_UA)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val setCookies = resp.headers("Set-Cookie")
                for (sc in setCookies) {
                    val m = Regex("""ttwid=([^;]+)""").find(sc)
                    if (m != null) {
                        anonymousTtwid = m.groupValues[1]
                        ttwidFetchedAtMs = now
                        break
                    }
                }
            }
            anonymousTtwid
        }.getOrDefault(anonymousTtwid)
    }

    private fun executeGet(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", DESKTOP_UA)
            .header("Referer", LIVE_REFERER)
            .header("Cookie", buildCookieHeader())
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            }
        }.getOrNull()
    }

    private fun normalizeUrl(raw: String): String {
        val s = raw.trim()
        if (s.isBlank()) return ""
        return when {
            s.startsWith("//") -> "https:$s"
            s.startsWith("http://") -> "https://${s.removePrefix("http://")}"
            else -> s
        }
    }

    private fun parsePopularity(raw: String): Long {
        val s = raw.trim()
        if (s.isBlank()) return 0L
        return when {
            s.endsWith("万") || s.endsWith("w", ignoreCase = true) -> {
                val num = s.dropLast(1).replace("+", "").toDoubleOrNull() ?: 0.0
                (num * 10_000.0).toLong()
            }
            else -> s.replace(",", "").replace("+", "").toLongOrNull() ?: 0L
        }
    }

    private fun slugToLabel(slug: String): String = when (slug) {
        "4_103" -> "游戏"
        "1_1010045" -> "王者荣耀"
        "1_1010032" -> "和平精英"
        "1_1010017" -> "无畏契约"
        "1_1010001" -> "英雄联盟"
        "4_102" -> "音乐"
        "4_105" -> "舞蹈"
        "4_104" -> "娱乐"
        "4_101" -> "户外"
        else -> "抖音直播"
    }

    private fun JsonElement?.asObj(): JsonObject? = this as? JsonObject
    private fun JsonElement?.asStr(): String = (this as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.str(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.intVal(key: String, default: Int = 0): Int =
        (this[key] as? JsonPrimitive)?.intOrNull ?: default
}
