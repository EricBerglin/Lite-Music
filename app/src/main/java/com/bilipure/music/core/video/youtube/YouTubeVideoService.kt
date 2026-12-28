package com.bilipure.music.core.video.youtube

import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.BiliVideoPlayResult
import com.bilipure.music.domain.model.BiliVideoQualityOption
import com.bilipure.music.domain.model.LittleTvTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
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
import java.util.concurrent.TimeUnit

data class YouTubeVideoPlayBundle(
    val updatedVideo: BiliVideoItem,
    val playResult: BiliVideoPlayResult,
)

/**
 * Native Kotlin YouTube Video Service for MikuMiku LittleTV:
 * - Zero login required, zero API key required
 * - Discovery & search via InnerTube `/youtubei/v1/search`
 * - Multi-client stream extraction (`ANDROID_VR` -> `IOS`) with 64KB+ chunk probe (`bytes=65536-65599`)
 * - All video & audio streams served through [YouTubeLocalStreamProxy] (127.0.0.1 1MB bounded Range)
 */
class YouTubeVideoService(
    private val httpClient: OkHttpClient = YouTubeLocalStreamProxy.sharedUpstreamClient,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private data class InnerTubeClientSpec(
        val name: String,
        val userAgent: String,
        val clientJson: String,
    )

    companion object {
        private const val YT_ORIGIN = "https://www.youtube.com"
        private const val WEB_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

        private val PLAYER_CLIENTS = listOf(
            InnerTubeClientSpec(
                name = "ANDROID_VR",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
                clientJson = """{"clientName":"ANDROID_VR","clientVersion":"1.60.19","deviceMake":"Oculus","deviceModel":"Quest 3","androidSdkVersion":32,"osName":"Android","osVersion":"12L","hl":"zh-TW","gl":"TW"}""",
            ),
            InnerTubeClientSpec(
                name = "IOS",
                userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
                clientJson = """{"clientName":"IOS","clientVersion":"20.10.4","deviceMake":"Apple","deviceModel":"iPhone16,2","osName":"iPhone","osVersion":"18.3.2.22D82","hl":"zh-TW","gl":"TW"}""",
            ),
        )

        fun defaultQueriesForTab(tab: LittleTvTab): List<String> = when (tab) {
            LittleTvTab.HOME -> listOf("4K HDR 音乐现场 精选", "科技 数码 深度评测 2026", "热门 动画 游戏 精华")
            LittleTvTab.RANKING -> listOf("YouTube 热门 音乐 MV 2026", "热门 纪录片 科普 精选")
            LittleTvTab.STUDY -> listOf("英语 听力 口语 学习 干货", "科普 历史 深度讲解")
            LittleTvTab.MIKU -> listOf("Hatsune Miku Official MV", "初音ミク Magical Mirai Live")
            LittleTvTab.DANCE -> listOf("4K Dance Cover KPOP 宅舞", "Street Dance Choreography 4K")
            LittleTvTab.KICHIKU -> listOf("音MAD 鬼畜 混剪", "Anime Funny AMV Edit")
            LittleTvTab.AI_CONTENT -> listOf("AI Agent LLM 2026 Tutorial", "DeepSeek Claude Gemini 实测")
            LittleTvTab.FOLLOWING -> emptyList()
        }
    }

    suspend fun fetchTabVideos(
        tab: LittleTvTab,
        seedIndex: Int = 0,
    ): List<BiliVideoItem> = withContext(Dispatchers.IO) {
        // When logged into YouTube and browsing Home, fetch real personalized YouTube Home feed!
        if (tab == LittleTvTab.HOME && seedIndex == 0 && YouTubeAuthManager.hasValidSessionCookie()) {
            val personalized = runCatching { fetchPersonalizedHomeFeed(limit = 28) }.getOrDefault(emptyList())
            if (personalized.isNotEmpty()) return@withContext personalized
        }
        val queries = defaultQueriesForTab(tab)
        if (queries.isEmpty()) return@withContext emptyList()
        val query = queries[seedIndex.coerceAtLeast(0) % queries.size]
        searchVideos(query = query, limit = 26)
    }

    private fun fetchPersonalizedHomeFeed(limit: Int = 28): List<BiliVideoItem> {
        val auth = YouTubeAuthManager.getAuthHeaders()
        if (!auth.isLoggedIn) return emptyList()
        val payload = """{"browseId":"FEwhat_to_watch","context":{"client":{"clientName":"WEB","clientVersion":"2.20250101.00.00","hl":"zh-TW","gl":"TW"}}}"""
        val req = Request.Builder()
            .url("$YT_ORIGIN/youtubei/v1/browse?prettyPrint=false")
            .header("User-Agent", WEB_UA)
            .header("Origin", YT_ORIGIN)
            .header("X-Origin", YT_ORIGIN)
            .header("Cookie", auth.cookieHeader)
            .header("Authorization", auth.authorizationHeader)
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody(jsonMediaType))
            .build()
        val body = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string().orEmpty()
        }
        val root = runCatching { json.parseToJsonElement(body) }.getOrNull() ?: return emptyList()
        val out = ArrayList<BiliVideoItem>(limit)
        val seenIds = HashSet<String>()
        collectVideoRenderers(root, out, seenIds, limit)
        return out
    }

    suspend fun searchVideos(
        query: String,
        limit: Int = 26,
    ): List<BiliVideoItem> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isBlank()) return@withContext emptyList()
        val escaped = q.replace("\\", "\\\\").replace("\"", "\\\"")
        val payload = """{"query":"$escaped","context":{"client":{"clientName":"WEB","clientVersion":"2.20250101.00.00","hl":"zh-TW","gl":"TW"}}}"""
        val req = Request.Builder()
            .url("$YT_ORIGIN/youtubei/v1/search?prettyPrint=false")
            .header("User-Agent", WEB_UA)
            .header("Origin", YT_ORIGIN)
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody(jsonMediaType))
            .build()
        val body = runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull() ?: return@withContext emptyList()
        val root = runCatching { json.parseToJsonElement(body) }.getOrNull() ?: return@withContext emptyList()
        val out = ArrayList<BiliVideoItem>(limit)
        val seenIds = HashSet<String>()
        collectVideoRenderers(root, out, seenIds, limit)
        out
    }

    suspend fun resolveVideoDetailAndStreams(
        video: BiliVideoItem,
    ): YouTubeVideoPlayBundle = withContext(Dispatchers.IO) {
        val vid = video.youTubeVideoId
        require(vid.isNotBlank()) { "无效的 YouTube 视频 ID" }

        var lastError = "无法提取该 YouTube 视频流（请检查网络/代理环境）"
        val attempts = buildList {
            add(PLAYER_CLIENTS[0] to false)
            add(PLAYER_CLIENTS[1] to false)
            if (YouTubeAuthManager.hasValidSessionCookie()) {
                add(PLAYER_CLIENTS[0] to true)
            }
        }
        for ((client, withAuth) in attempts) {
            val attempt = runCatching { tryResolveWithClient(vid, video, client, withAuth) }
            val bundle = attempt.getOrNull()
            if (bundle != null) return@withContext bundle
            attempt.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }?.let { lastError = it }
        }
        throw IllegalStateException(lastError)
    }

    private fun tryResolveWithClient(
        videoId: String,
        original: BiliVideoItem,
        client: InnerTubeClientSpec,
        withAuth: Boolean = false,
    ): YouTubeVideoPlayBundle? {
        val payload = """{"videoId":"$videoId","context":{"client":${client.clientJson}},"contentCheckOk":true,"racyCheckOk":true}"""
        val reqBuilder = Request.Builder()
            .url("$YT_ORIGIN/youtubei/v1/player?prettyPrint=false")
            .header("Content-Type", "application/json")
            .header("User-Agent", client.userAgent)
            .header("Origin", YT_ORIGIN)
        if (withAuth) {
            val auth = YouTubeAuthManager.getAuthHeaders()
            if (auth.isLoggedIn) {
                reqBuilder.header("Cookie", auth.cookieHeader)
                reqBuilder.header("Authorization", auth.authorizationHeader)
                reqBuilder.header("X-Origin", YT_ORIGIN)
            }
        }
        val req = reqBuilder.post(payload.toRequestBody(jsonMediaType)).build()
        val body = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string().orEmpty()
        }
        val root = json.parseToJsonElement(body).jsonObject
        val status = root["playabilityStatus"]?.jsonObject?.str("status")
        if (status != "OK") return null

        val streamingData = root["streamingData"]?.jsonObject ?: return null
        val adaptive = streamingData["adaptiveFormats"]?.jsonArray.orEmpty().mapNotNull { it as? JsonObject }
        val streamHeaders = mapOf("User-Agent" to client.userAgent)

        // 1. Pick best audio track (prefer m4a/aac or webm/opus, highest bitrate)
        val audioCandidates = adaptive
            .filter { it.str("mimeType").startsWith("audio/") && it.str("url").isNotBlank() }
            .sortedByDescending { it.longVal("bitrate") }

        var chosenAudioProxyUrl = ""
        for (cand in audioCandidates.take(3)) {
            val rawUrl = cand.str("url")
            val probe = probeStream64Kb(rawUrl, streamHeaders)
            if (probe.ok) {
                chosenAudioProxyUrl = YouTubeLocalStreamProxy.registerStream(
                    upstreamUrl = rawUrl,
                    headers = streamHeaders,
                    mimeType = cand.str("mimeType"),
                    totalSize = probe.totalSize,
                )
                break
            }
        }

        // 2. Group video tracks by qualityLabel (prefer mp4/avc1 for hardware decode, fallback vp9)
        val videoCandidates = adaptive
            .filter { it.str("mimeType").startsWith("video/") && it.str("url").isNotBlank() && it.intVal("height") >= 360 }
            .sortedWith(
                compareByDescending<JsonObject> { it.intVal("height") }
                    .thenByDescending { it.intVal("fps") }
                    .thenBy { if (it.str("mimeType").contains("mp4", ignoreCase = true)) 0 else 1 }
                    .thenByDescending { it.longVal("bitrate") }
            )

        val options = mutableListOf<BiliVideoQualityOption>()
        if (chosenAudioProxyUrl.isNotBlank()) {
            val seenLabels = HashSet<String>()
            var probedVideoOk = false
            for (vObj in videoCandidates) {
                val height = vObj.intVal("height")
                val fps = vObj.intVal("fps")
                val label = vObj.str("qualityLabel").ifBlank { if (fps >= 50) "${height}p$fps" else "${height}p" }
                if (!seenLabels.add(label)) continue

                val rawVideoUrl = vObj.str("url")
                val contentLen = vObj.longVal("contentLength").takeIf { it > 0L } ?: extractClen(rawVideoUrl)
                // Probe at least the first high-res track at 64KB+ to verify this client isn't 403-blocked
                var resolvedSize = contentLen
                if (!probedVideoOk) {
                    val probe = probeStream64Kb(rawVideoUrl, streamHeaders)
                    if (!probe.ok) return null
                    probedVideoOk = true
                    if (probe.totalSize > 0L) resolvedSize = probe.totalSize
                }

                val proxyVideoUrl = YouTubeLocalStreamProxy.registerStream(
                    upstreamUrl = rawVideoUrl,
                    headers = streamHeaders,
                    mimeType = vObj.str("mimeType"),
                    totalSize = resolvedSize,
                )
                val qn = when {
                    height >= 2160 -> 120
                    height >= 1440 -> 116
                    height >= 1080 -> if (fps >= 50) 112 else 80
                    height >= 720 -> 64
                    height >= 480 -> 32
                    else -> 16
                }
                options += BiliVideoQualityOption(
                    qn = qn,
                    label = label,
                    videoUrl = proxyVideoUrl,
                    audioUrl = chosenAudioProxyUrl,
                    mimeType = vObj.str("mimeType").substringBefore(';'),
                    isMuxedDurl = false,
                    isHls = false,
                    referer = "",
                )
                if (options.size >= 6) break
            }
        }

        // 3. HLS fallback (e.g., IOS client) if adaptive pair unavailable
        if (options.isEmpty()) {
            val hlsUrl = streamingData.str("hlsManifestUrl")
            if (hlsUrl.isNotBlank()) {
                options += BiliVideoQualityOption(
                    qn = 80,
                    label = "自动 (HLS)",
                    videoUrl = hlsUrl,
                    mimeType = "application/x-mpegURL",
                    isMuxedDurl = true,
                    isHls = true,
                    referer = "",
                )
            }
        }
        if (options.isEmpty()) return null

        // Default to crisp 1080p (or 1080p60 / 720p fallback)
        val defaultIdx = options.indexOfFirst { it.qn == 80 }
            .takeIf { it >= 0 }
            ?: options.indexOfFirst { it.qn == 112 }.takeIf { it >= 0 }
            ?: options.indexOfFirst { it.qn == 64 }.takeIf { it >= 0 }
            ?: 0

        val details = root["videoDetails"]?.jsonObject
        val updatedVideo = original.copy(
            title = details?.str("title").orEmpty().ifBlank { original.title },
            desc = details?.str("shortDescription").orEmpty().ifBlank { original.desc },
            authorName = details?.str("author").orEmpty().ifBlank { original.authorName }.ifBlank { "YouTube" },
            durationSec = details?.intVal("lengthSeconds")?.takeIf { it > 0 } ?: original.durationSec,
            viewCount = details?.longVal("viewCount")?.takeIf { it > 0L } ?: original.viewCount,
            coverUrl = original.coverUrl.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
            sourcePlatform = "youtube",
        )

        return YouTubeVideoPlayBundle(
            updatedVideo = updatedVideo,
            playResult = BiliVideoPlayResult(
                cid = updatedVideo.cid,
                options = options,
                activeIndex = defaultIdx,
            ),
        )
    }

    private data class ProbeResult(val ok: Boolean, val totalSize: Long)

    /**
     * Critical 64KB+ range probe (`bytes=65536-65599` when `clen > 131072`) to catch YouTube PO-token 403s
     * that pass initial 0..63 byte probes.
     */
    private fun probeStream64Kb(
        url: String,
        headers: Map<String, String>,
        redirectsLeft: Int = 3,
    ): ProbeResult {
        val clen = extractClen(url)
        val probeRange = if (clen > 131_072L) "bytes=65536-65599" else "bytes=0-1023"
        val reqBuilder = Request.Builder().url(url).header("Range", probeRange)
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        return runCatching {
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val code = resp.code
                val loc = resp.header("Location")
                if (code in listOf(301, 302, 303, 307, 308) && !loc.isNullOrBlank() && redirectsLeft > 0) {
                    val nextUrl = runCatching { URI(url).resolve(loc).toString() }.getOrDefault(loc)
                    return@use probeStream64Kb(nextUrl, headers, redirectsLeft - 1)
                }
                val ok = code == 200 || code == 206
                var totalSize = clen
                val cr = resp.header("Content-Range").orEmpty()
                val slashIdx = cr.lastIndexOf('/')
                if (slashIdx > 0) {
                    cr.substring(slashIdx + 1).toLongOrNull()?.takeIf { it > 0L }?.let { totalSize = it }
                }
                ProbeResult(ok = ok, totalSize = totalSize)
            }
        }.getOrDefault(ProbeResult(ok = false, totalSize = 0L))
    }

    private fun extractClen(url: String): Long {
        val m = Regex("[?&]clen=(\\d+)").find(url) ?: return 0L
        return m.groupValues[1].toLongOrNull() ?: 0L
    }

    private fun collectVideoRenderers(
        elem: JsonElement,
        out: MutableList<BiliVideoItem>,
        seen: MutableSet<String>,
        limit: Int,
    ) {
        if (out.size >= limit) return
        when (elem) {
            is JsonObject -> {
                val vr = elem["videoRenderer"] as? JsonObject
                if (vr != null) {
                    parseVideoRenderer(vr)?.let { item ->
                        if (seen.add(item.bvid)) out += item
                    }
                    if (out.size >= limit) return
                }
                for (v in elem.values) {
                    collectVideoRenderers(v, out, seen, limit)
                    if (out.size >= limit) return
                }
            }
            is JsonArray -> {
                for (child in elem) {
                    collectVideoRenderers(child, out, seen, limit)
                    if (out.size >= limit) return
                }
            }
            else -> Unit
        }
    }

    private fun parseVideoRenderer(vr: JsonObject): BiliVideoItem? {
        val videoId = vr.str("videoId")
        if (videoId.length != 11) return null
        val title = extractRunsText(vr["title"])
        if (title.isBlank()) return null
        val author = extractRunsText(vr["ownerText"]).ifBlank { extractRunsText(vr["longBylineText"]) }.ifBlank { "YouTube" }
        val durationText = extractRunsText(vr["lengthText"])
        val durationSec = parseDurationText(durationText)
        // Skip live streams / shorts with 0 duration in video feed
        if (durationSec <= 0) return null
        val viewText = extractRunsText(vr["viewCountText"])
        val thumbArr = vr["thumbnail"]?.jsonObject?.get("thumbnails") as? JsonArray
        val cover = (thumbArr?.lastOrNull() as? JsonObject)?.str("url").orEmpty()
            .ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
        val avatarArr = vr["channelThumbnailSupportedRenderers"]?.jsonObject
            ?.get("channelThumbnailWithLinkRenderer")?.jsonObject
            ?.get("thumbnail")?.jsonObject
            ?.get("thumbnails") as? JsonArray
        val avatar = (avatarArr?.firstOrNull() as? JsonObject)?.str("url").orEmpty()
        return BiliVideoItem(
            bvid = "yt_$videoId",
            title = title,
            coverUrl = cover,
            authorName = author,
            authorAvatar = avatar,
            durationSec = durationSec,
            viewCount = parseYouTubeViewCount(viewText),
            tname = "YouTube",
            sourcePlatform = "youtube",
        )
    }

    private fun extractRunsText(elem: JsonElement?): String {
        val obj = elem as? JsonObject ?: return ""
        val simple = obj.str("simpleText")
        if (simple.isNotBlank()) return simple
        val runs = obj["runs"] as? JsonArray ?: return ""
        return runs.mapNotNull { (it as? JsonObject)?.str("text") }.joinToString("").trim()
    }

    private fun parseDurationText(raw: String): Int {
        val parts = raw.trim().split(':').mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> 0
        }
    }

    private fun parseYouTubeViewCount(raw: String): Long {
        val digits = raw.replace(",", "").replace(" ", "")
        val m = Regex("([0-9]+(?:\\.[0-9]+)?)([万萬KkMmBb])?").find(digits) ?: return 0L
        val num = m.groupValues[1].toDoubleOrNull() ?: return 0L
        val unit = m.groupValues[2]
        val mult = when (unit) {
            "万", "萬" -> 10_000.0
            "K", "k" -> 1_000.0
            "M", "m" -> 1_000_000.0
            "B", "b" -> 1_000_000_000.0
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

    private fun JsonObject.intVal(key: String): Int =
        (this[key] as? JsonPrimitive)?.intOrNull
            ?: (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
            ?: 0
}
