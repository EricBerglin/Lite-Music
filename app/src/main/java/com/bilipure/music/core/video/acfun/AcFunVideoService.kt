package com.bilipure.music.core.video.acfun

import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.BiliVideoPlayResult
import com.bilipure.music.domain.model.BiliVideoQualityOption
import com.bilipure.music.domain.model.LittleTvTab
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
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class AcFunVideoPlayBundle(
    val updatedVideo: BiliVideoItem,
    val playResult: BiliVideoPlayResult,
)

/**
 * Independent AcFun (A站) public video client:
 * - No login required, no API key required
 * - Fetches rank/channel feeds, keyword search, and real HLS (M3U8) playback streams (up to 1080P60)
 */
class AcFunVideoService(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build(),
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    companion object {
        const val ACFUN_REFERER = "https://www.acfun.cn/"
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

        private val PAGE_INFO_REGEX = Regex(
            """window\.pageInfo\s*=\s*window\.videoInfo\s*=\s*(\{.*?\});""",
            RegexOption.DOT_MATCHES_ALL,
        )

        /** Map LittleTvTab to AcFun top-level channelId (empty = all channels). */
        fun mapChannelId(tab: LittleTvTab): String = when (tab) {
            LittleTvTab.MIKU -> "58"          // 音乐
            LittleTvTab.DANCE -> "123"        // 舞蹈·偶像
            LittleTvTab.KICHIKU -> "60"       // 娱乐
            LittleTvTab.STUDY, LittleTvTab.AI_CONTENT -> "70" // 科技
            else -> ""
        }
    }

    suspend fun fetchChannelVideos(
        tab: LittleTvTab = LittleTvTab.HOME,
        rankPeriod: String = "DAY",
        limit: Int = 30,
    ): List<BiliVideoItem> = fetchChannelVideosById(
        channelId = mapChannelId(tab),
        rankPeriod = rankPeriod,
        limit = limit,
    )

    /** Fetch AcFun ranking/channel videos by explicit channelId ("" = all, "155" = 番剧, "1" = 动画, "58" = 音乐, "123" = 舞蹈, "59" = 游戏, "70" = 科技, "60" = 娱乐, "201" = 生活). */
    suspend fun fetchChannelVideosById(
        channelId: String = "",
        rankPeriod: String = "DAY",
        limit: Int = 30,
    ): List<BiliVideoItem> = withContext(Dispatchers.IO) {
        val url = buildString {
            append("https://www.acfun.cn/rest/pc-direct/rank/channel?channelId=")
            append(channelId)
            append("&subChannelId=&rankLimit=")
            append(limit.coerceIn(10, 50))
            append("&rankPeriod=")
            append(rankPeriod)
        }
        val body = executeGet(url) ?: return@withContext emptyList()
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return@withContext emptyList()
        val list = root["rankList"]?.jsonArray ?: return@withContext emptyList()
        list.mapNotNull { elem ->
            val obj = elem.jsonObject
            val dougaId = obj.str("dougaId").ifBlank { obj.str("contentId") }
            if (dougaId.isBlank()) return@mapNotNull null
            val title = obj.str("contentTitle").ifBlank { obj.str("title") }.trim()
            if (title.isBlank()) return@mapNotNull null
            val cover = normalizeUrl(
                obj.str("videoCover").ifBlank { obj.str("coverUrl").ifBlank { obj.str("contentCover") } }
            )
            val authorName = obj.str("userName").ifBlank { "A站UP主" }
            val authorAvatar = normalizeUrl(obj.str("userImg"))
            val authorUid = obj.longVal("userId")
            val durationSec = obj.intVal("duration")
            val viewCount = obj.longVal("viewCount")
            val likeCount = obj.longVal("likeCount")
            val commentCount = obj.longVal("commentCount")
            val channelName = obj.str("channelName").ifBlank { "AcFun" }
            val createTimeMs = obj.longVal("contributeTime")
            BiliVideoItem(
                bvid = "ac$dougaId",
                aid = dougaId.toLongOrNull() ?: 0L,
                cid = dougaId.toLongOrNull() ?: 0L,
                title = title,
                desc = obj.str("contentDesc"),
                coverUrl = cover,
                authorName = authorName,
                authorMid = authorUid,
                authorAvatar = authorAvatar,
                durationSec = durationSec,
                viewCount = viewCount,
                likeCount = likeCount,
                replyCount = commentCount,
                publishTimeSec = if (createTimeMs > 1_000_000_000_000L) createTimeMs / 1000L else createTimeMs,
                tname = channelName,
                sourcePlatform = "acfun",
            )
        }.distinctBy { it.bvid }
    }

    suspend fun searchVideos(
        keyword: String,
        page: Int = 1,
    ): List<BiliVideoItem> = withContext(Dispatchers.IO) {
        val q = keyword.trim()
        if (q.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(q, "UTF-8")
        val url = "https://www.acfun.cn/rest/pc-direct/search/video?keyword=$encoded&pCursor=$page&sortType=0"
        val body = executeGet(url) ?: return@withContext emptyList()
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return@withContext emptyList()
        val list = root["videoList"]?.jsonArray ?: return@withContext emptyList()
        list.mapNotNull { elem ->
            val obj = elem.jsonObject
            val dougaId = obj.str("dougaId").ifBlank { obj.str("contentId") }
            if (dougaId.isBlank()) return@mapNotNull null
            val rawTitle = obj.str("title").ifBlank { obj.str("contentTitle") }
            val title = rawTitle.replace(Regex("<[^>]+>"), "").trim()
            if (title.isBlank()) return@mapNotNull null
            val cover = normalizeUrl(obj.str("coverUrl").ifBlank { obj.str("videoCover") })
            val durationMs = obj.longVal("durationMillis")
            val durationSec = if (durationMs > 0L) (durationMs / 1000L).toInt() else obj.intVal("duration")
            val createTimeMs = obj.longVal("createTime")
            BiliVideoItem(
                bvid = "ac$dougaId",
                aid = dougaId.toLongOrNull() ?: 0L,
                cid = dougaId.toLongOrNull() ?: 0L,
                title = title,
                desc = obj.str("description"),
                coverUrl = cover,
                authorName = obj.str("userName").ifBlank { "A站UP主" },
                authorMid = obj.longVal("userId"),
                authorAvatar = normalizeUrl(obj.str("headUrl")),
                durationSec = durationSec,
                viewCount = obj.longVal("viewCount"),
                likeCount = obj.longVal("likeCount"),
                replyCount = obj.longVal("commentCount"),
                publishTimeSec = if (createTimeMs > 1_000_000_000_000L) createTimeMs / 1000L else createTimeMs,
                tname = obj.str("channelName").ifBlank { "AcFun" },
                sourcePlatform = "acfun",
            )
        }.distinctBy { it.bvid }
    }

    suspend fun resolveVideoDetailAndStreams(
        video: BiliVideoItem,
    ): AcFunVideoPlayBundle = withContext(Dispatchers.IO) {
        val numericId = video.bvid.removePrefix("ac").removePrefix("AC").trim()
        require(numericId.isNotBlank()) { "无效的 AcFun 视频 ID" }
        val pageUrl = "https://www.acfun.cn/v/ac$numericId"
        val html = executeGet(pageUrl) ?: throw IllegalStateException("无法连接 AcFun 视频页面")
        val match = PAGE_INFO_REGEX.find(html)
            ?: throw IllegalStateException("未解析到 AcFun 播放信息（可能已下架或需要登录）")
        val pageInfo = json.parseToJsonElement(match.groupValues[1]).jsonObject
        val currentVideoInfo = pageInfo["currentVideoInfo"]?.jsonObject
            ?: throw IllegalStateException("AcFun 视频缺少播放元数据")
        val ksPlayJsonStr = currentVideoInfo.str("ksPlayJson")
        if (ksPlayJsonStr.isBlank()) {
            throw IllegalStateException("AcFun 视频未返回播放清单")
        }
        val ksRoot = json.parseToJsonElement(ksPlayJsonStr).jsonObject
        val adaptationSets = ksRoot["adaptationSet"]?.jsonArray
            ?: throw IllegalStateException("AcFun 播放清单格式异常")
        val firstSet = adaptationSets.firstOrNull()?.jsonObject
            ?: throw IllegalStateException("AcFun 无可用播放流")
        val representations = firstSet["representation"]?.jsonArray
            ?: throw IllegalStateException("AcFun 无可用清晰度")

        val options = representations.mapIndexedNotNull { idx, elem ->
            val rep = elem.jsonObject
            val primaryUrl = rep.str("url")
            if (primaryUrl.isBlank()) return@mapIndexedNotNull null
            val backups = (rep["backupUrl"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf { u -> u.isNotBlank() } }
                .orEmpty()
            val label = rep.str("qualityLabel").ifBlank {
                val h = rep.intVal("height")
                if (h > 0) "${h}P" else "清晰度 ${idx + 1}"
            }
            val height = rep.intVal("height")
            val qn = when {
                height >= 2160 -> 120
                height >= 1080 -> if (label.contains("60")) 116 else 80
                height >= 720 -> if (label.contains("60")) 74 else 64
                height >= 540 -> 32
                else -> 16
            }
            BiliVideoQualityOption(
                qn = qn,
                label = label,
                videoUrl = primaryUrl,
                videoBackups = backups,
                mimeType = "application/x-mpegURL",
                isMuxedDurl = true,
                isHls = true,
                referer = ACFUN_REFERER,
            )
        }
        if (options.isEmpty()) {
            throw IllegalStateException("AcFun 未找到可播放的 HLS 流地址")
        }

        // Prefer 1080P or 720P as balanced default, falling back to first option
        val defaultIdx = options.indexOfFirst { it.qn == 80 }
            .takeIf { it >= 0 }
            ?: options.indexOfFirst { it.qn == 64 }.takeIf { it >= 0 }
            ?: 0

        val userObj = pageInfo["user"]?.jsonObject
        val durationMillis = currentVideoInfo.longVal("durationMillis")
        val updatedVideo = video.copy(
            title = pageInfo.str("title").ifBlank { video.title },
            desc = pageInfo.str("description").ifBlank { video.desc },
            coverUrl = normalizeUrl(pageInfo.str("coverUrl")).ifBlank { video.coverUrl },
            authorName = userObj?.str("name")?.ifBlank { video.authorName } ?: video.authorName,
            authorAvatar = normalizeUrl(userObj?.str("headUrl").orEmpty()).ifBlank { video.authorAvatar },
            authorMid = userObj?.longVal("id")?.takeIf { it > 0L } ?: video.authorMid,
            durationSec = if (durationMillis > 0L) (durationMillis / 1000L).toInt() else video.durationSec,
            viewCount = pageInfo.longVal("viewCount").takeIf { it > 0L } ?: video.viewCount,
            likeCount = pageInfo.longVal("likeCount").takeIf { it > 0L } ?: video.likeCount,
            replyCount = pageInfo.longVal("commentCount").takeIf { it > 0L } ?: video.replyCount,
            tname = pageInfo["channel"]?.jsonObject?.str("name")?.ifBlank { video.tname } ?: video.tname,
            sourcePlatform = "acfun",
        )

        AcFunVideoPlayBundle(
            updatedVideo = updatedVideo,
            playResult = BiliVideoPlayResult(
                cid = updatedVideo.cid,
                options = options,
                activeIndex = defaultIdx,
            ),
        )
    }

    private fun executeGet(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Referer", ACFUN_REFERER)
            .header("Accept", "application/json, text/html, */*")
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull()
    }

    private fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://") -> trimmed.replaceFirst("http://", "https://")
            else -> trimmed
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
