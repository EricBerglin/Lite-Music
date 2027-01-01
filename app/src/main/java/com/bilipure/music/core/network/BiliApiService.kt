package com.bilipure.music.core.network

import com.bilipure.music.core.feed.BiliCreatorPool
import com.bilipure.music.core.music.MusicCandidate
import com.bilipure.music.core.util.AvBvConverter
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.core.util.TitleCleaner
import com.bilipure.music.domain.model.ArtistProfile
import com.bilipure.music.domain.model.AudioQuality
import com.bilipure.music.domain.model.AudioStreamResult
import com.bilipure.music.domain.model.BiliArticleBlock
import com.bilipure.music.domain.model.BiliArticleDetail
import com.bilipure.music.domain.model.BiliArticleItem
import com.bilipure.music.domain.model.BiliComment
import com.bilipure.music.domain.model.BiliDanmakuItem
import com.bilipure.music.domain.model.BiliEmote
import com.bilipure.music.domain.model.BiliFavArticlePage
import com.bilipure.music.domain.model.BiliFavFolder
import com.bilipure.music.domain.model.BiliFollowing
import com.bilipure.music.domain.model.BiliFollowingVideoPage
import com.bilipure.music.domain.model.BiliUserProfileMeta
import com.bilipure.music.domain.model.BiliVideoAiContext
import com.bilipure.music.domain.model.BiliVideoChapter
import com.bilipure.music.domain.model.BiliVideoFavFolderOption
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.BiliVideoPlayResult
import com.bilipure.music.domain.model.BiliVideoQualityOption
import com.bilipure.music.domain.model.BiliVideoSubtitleLine
import com.bilipure.music.domain.model.BiliWatchHistoryItem
import com.bilipure.music.domain.model.BiliWatchHistoryPage
import com.bilipure.music.domain.model.CommentPageResult
import com.bilipure.music.domain.model.CommentSortMode
import com.bilipure.music.domain.model.Track
import com.bilipure.music.domain.model.UploadedBiliImage
import com.bilipure.music.domain.model.VideoDetail
import com.bilipure.music.domain.model.VideoPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.util.concurrent.ConcurrentHashMap

/**
 * Semantic Bilibili Music API layer:
 * search, BV/AV resolution, DASH audio stream extraction, music charts,
 * recommendations, related tracks (for roaming), UP主 profiles, and cloud favorites.
 */
class BiliApiService(
    private val http: BiliHttpClient,
) {
    val mediaOkHttpClient: okhttp3.OkHttpClient
        get() = http.mediaClient
    private data class UserCardBrief(
        val level: Int,
        val face: String,
        val pendantUrl: String = "",
        val officialType: Int = -1,
    )

    private val userCardCache = ConcurrentHashMap<Long, UserCardBrief>()
    private val spaceDynamicOffsets = ConcurrentHashMap<Long, String>()
    private val followingHistoryOffsets = ConcurrentHashMap<Long, String>()
    private val topicDynamicOffsets = ConcurrentHashMap<Long, String>()
    private val postRequests = com.bilipure.music.core.posts.PostRequestCoalescer()

    fun resetSocialPostCursors() {
        spaceDynamicOffsets.clear()
        followingHistoryOffsets.clear()
        topicDynamicOffsets.clear()
    }

    fun exportSocialPostOffsets(): Pair<Map<Long, String>, Map<Long, String>> =
        HashMap(spaceDynamicOffsets) to HashMap(topicDynamicOffsets)

    fun importSocialPostOffsets(spaceOffsets: Map<Long, String>, topicOffsets: Map<Long, String>) {
        spaceOffsets.forEach { (mid, off) ->
            if (mid > 0L && off.isNotBlank()) spaceDynamicOffsets.putIfAbsent(mid, off)
        }
        topicOffsets.forEach { (tid, off) ->
            if (tid > 0L && off.isNotBlank()) topicDynamicOffsets.putIfAbsent(tid, off)
        }
    }
    private val discoveredTopicIds = ConcurrentHashMap<Long, String>()
    private val videoAspectCache = ConcurrentHashMap<String, Float>()

    fun peekCachedVideoAspectRatio(bvid: String): Float? = videoAspectCache[bvid]

    fun cacheVideoAspectRatio(bvid: String, ratio: Float) {
        if (bvid.isNotBlank() && ratio in 0.25f..4.0f) {
            videoAspectCache[bvid] = ratio
        }
    }

    private fun extractEffectiveDimension(dim: JsonObject?): Pair<Int, Int> {
        if (dim == null) return 0 to 0
        val rawW = dim.int("width", 0)
        val rawH = dim.int("height", 0)
        if (rawW <= 0 || rawH <= 0) return 0 to 0
        val rotate = dim.int("rotate", 0)
        return if (rotate == 90 || rotate == 270) (rawH to rawW) else (rawW to rawH)
    }

    suspend fun resolveVideoAspectRatio(bvid: String): Float? {
        if (bvid.isBlank()) return null
        videoAspectCache[bvid]?.let { return it }
        return runCatching {
            val root = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/web-interface/view",
                params = mapOf("bvid" to bvid),
                signed = false,
            )
            val data = root["data"].asObj() ?: return@runCatching null
            val (w, h) = extractEffectiveDimension(data["dimension"].asObj()).let { pair ->
                if (pair.first > 0 && pair.second > 0) pair
                else extractEffectiveDimension(data["pages"].asArr()?.firstOrNull()?.asObj()?.get("dimension").asObj())
            }
            if (w > 0 && h > 0) {
                (w.toFloat() / h.toFloat()).coerceIn(0.25f, 4.0f).also {
                    videoAspectCache[bvid] = it
                }
            } else {
                null
            }
        }.getOrNull()
    }
    @Volatile
    private var cachedDefaultEmotes: List<BiliEmote> = emptyList()
    suspend fun resolveInputToBvid(rawInput: String): String? {
        AvBvConverter.extractBvid(rawInput)?.let { return it }
        AvBvConverter.extractAid(rawInput)?.let { return AvBvConverter.avToBv(it) }
        val shortUrl = AvBvConverter.extractShortUrl(rawInput)
        if (shortUrl != null) {
            val expanded = runCatching { http.resolveRedirectUrl(shortUrl) }.getOrNull().orEmpty()
            AvBvConverter.extractBvid(expanded)?.let { return it }
            AvBvConverter.extractAid(expanded)?.let { return AvBvConverter.avToBv(it) }
        }
        return null
    }

    suspend fun getVideoDetail(bvid: String): VideoDetail {
        val root = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/web-interface/view",
            params = mapOf("bvid" to bvid),
            signed = false,
        )
        val data = root["data"].asObj() ?: throw BiliApiException(-404, "未找到该视频信息")
        val rawTitle = data.str("title")
        val owner = data["owner"].asObj()
        val stat = data["stat"].asObj()
        val pages = data["pages"].asArr().orEmpty().mapNotNull { el ->
            val p = el.asObj() ?: return@mapNotNull null
            VideoPage(
                cid = p.long("cid"),
                page = p.int("page", 1),
                part = TitleCleaner.stripHtml(p.str("part")),
                durationSec = p.int("duration"),
            )
        }
        val firstCid = data.long("cid").takeIf { it > 0L } ?: pages.firstOrNull()?.cid ?: 0L
        val (dimW, dimH) = extractEffectiveDimension(data["dimension"].asObj()).let { pair ->
            if (pair.first > 0 && pair.second > 0) pair
            else extractEffectiveDimension(data["pages"].asArr()?.firstOrNull()?.asObj()?.get("dimension").asObj())
        }
        if (dimW > 0 && dimH > 0) {
            val resolvedBvid = data.str("bvid").ifBlank { bvid }
            if (resolvedBvid.isNotBlank()) {
                videoAspectCache[resolvedBvid] = (dimW.toFloat() / dimH.toFloat()).coerceIn(0.25f, 4.0f)
            }
        }
        return VideoDetail(
            bvid = data.str("bvid").ifBlank { bvid },
            aid = data.long("aid"),
            cid = firstCid,
            title = TitleCleaner.stripHtml(rawTitle),
            desc = data.str("desc"),
            coverUrl = AvBvConverter.normalizeImageUrl(data.str("pic")),
            artist = owner?.str("name").orEmpty(),
            artistMid = owner?.long("mid") ?: 0L,
            artistFace = AvBvConverter.normalizeImageUrl(owner?.str("face")),
            durationSec = data.int("duration"),
            playCount = stat?.long("view") ?: 0L,
            pages = pages,
        )
    }

    fun videoDetailToTracks(detail: VideoDetail): List<Track> {
        val cleaned = TitleCleaner.clean(detail.title)
        if (detail.pages.size <= 1) {
            return listOf(
                Track(
                    bvid = detail.bvid,
                    cid = detail.cid,
                    aid = detail.aid,
                    title = detail.title,
                    cleanTitle = cleaned.title,
                    artist = detail.artist,
                    artistMid = detail.artistMid,
                    coverUrl = detail.coverUrl,
                    durationSec = detail.durationSec,
                    pageIndex = 1,
                    pageTitle = detail.pages.firstOrNull()?.part.orEmpty(),
                    totalPages = 1,
                    qualityTags = cleaned.tags,
                    playCount = detail.playCount,
                )
            )
        }
        return detail.pages.map { page ->
            val partCleaned = TitleCleaner.clean(page.part.ifBlank { detail.title })
            Track(
                bvid = detail.bvid,
                cid = page.cid,
                aid = detail.aid,
                title = detail.title,
                cleanTitle = cleaned.title,
                artist = detail.artist,
                artistMid = detail.artistMid,
                coverUrl = detail.coverUrl,
                durationSec = page.durationSec.takeIf { it > 0 } ?: detail.durationSec,
                pageIndex = page.page,
                pageTitle = partCleaned.title,
                totalPages = detail.pages.size,
                qualityTags = (cleaned.tags + partCleaned.tags).distinct(),
                playCount = detail.playCount,
            )
        }
    }

    fun isBiliLoggedIn(): Boolean = http.cookieJar.isLoggedIn()

    suspend fun resolveAudioStream(
        bvid: String,
        cid: Long,
        preferredQuality: AudioQuality,
        avoidDolbyAndHiRes: Boolean = false,
    ): AudioStreamResult {
        val effectiveCid = if (cid > 0L) cid else getVideoDetail(bvid).cid
        if (effectiveCid <= 0L) throw BiliApiException(-404, "无法解析音频分P CID")

        val isLoggedIn = http.cookieJar.isLoggedIn()
        val params = mapOf(
            "bvid" to bvid,
            "cid" to effectiveCid.toString(),
            "fnval" to "4048",
            "fnver" to "0",
            "fourk" to "1",
        )

        fun extractCandidates(root: JsonObject?): Pair<List<AudioStreamResult>, AudioStreamResult?> {
            val data = root?.get("data").asObj() ?: return emptyList<AudioStreamResult>() to null
            val dash = data["dash"].asObj()
            val list = mutableListOf<AudioStreamResult>()
            if (dash != null) {
                dash["flac"].asObj()?.get("audio").asObj()?.let { flacObj ->
                    parseDashAudioItem(flacObj, defaultId = 30251, fallbackLabel = "Hi-Res")?.let { list += it }
                }
                dash["dolby"].asObj()?.get("audio").asArr()?.forEach { el ->
                    el.asObj()?.let { dolbyObj ->
                        parseDashAudioItem(dolbyObj, defaultId = 30250, fallbackLabel = "Dolby")?.let { list += it }
                    }
                }
                dash["audio"].asArr()?.forEach { el ->
                    el.asObj()?.let { audioObj ->
                        parseDashAudioItem(audioObj)?.let { list += it }
                    }
                }
            }
            val durlFallback = if (list.isEmpty()) {
                val durl = data["durl"].asArr()?.firstOrNull().asObj()
                val url = durl?.str("url").orEmpty()
                if (url.isNotBlank()) {
                    val backups = durl?.get("backup_url").asArr().orEmpty()
                        .mapNotNull { it.asPrim()?.contentOrNull }
                        .filter { it.isNotBlank() }
                    val ranked = appendOverseasCdnMirrors(
                        (listOf(url) + backups).distinct().sortedBy { cdnStabilityTier(it) }
                    )
                    AudioStreamResult(
                        url = ranked.first(),
                        backupUrls = ranked.drop(1),
                        qualityId = 0,
                        qualityLabel = "标准流",
                        mimeType = "video/mp4",
                    )
                } else null
            } else null
            return list to durlFallback
        }

        // 4-tier resolution chain: guarantees both logged-in Hi-Res and unauthenticated guest playback
        val attempts: List<suspend () -> JsonObject> = if (isLoggedIn) {
            listOf(
                { http.getBiliJson("https://api.bilibili.com/x/player/wbi/playurl", params = params, signed = true) },
                { http.getBiliJson("https://api.bilibili.com/x/player/playurl", params = params, signed = false) },
                { http.getBiliJson("https://api.biliapi.net/x/player/playurl", params = params, signed = false) },
                {
                    http.getBiliJson(
                        "https://api.bilibili.com/x/player/playurl",
                        params = mapOf("bvid" to bvid, "cid" to effectiveCid.toString(), "fnval" to "16", "qn" to "64"),
                        signed = false,
                    )
                },
                {
                    http.getBiliJson(
                        "https://api.biliapi.net/x/player/playurl",
                        params = mapOf(
                            "bvid" to bvid,
                            "cid" to effectiveCid.toString(),
                            "platform" to "html5",
                            "high_quality" to "1",
                            "qn" to "64",
                        ),
                        signed = false,
                    )
                },
            )
        } else {
            // Guest mode: unsigned playurl with paired buvid3+b_nut is fastest and avoids extra WBI latency
            listOf(
                { http.getBiliJson("https://api.bilibili.com/x/player/playurl", params = params, signed = false) },
                { http.getBiliJson("https://api.bilibili.com/x/player/wbi/playurl", params = params, signed = true) },
                { http.getBiliJson("https://api.biliapi.net/x/player/playurl", params = params, signed = false) },
                {
                    http.getBiliJson(
                        "https://api.bilibili.com/x/player/playurl",
                        params = mapOf("bvid" to bvid, "cid" to effectiveCid.toString(), "fnval" to "16", "qn" to "64"),
                        signed = false,
                    )
                },
                {
                    http.getBiliJson(
                        "https://api.biliapi.net/x/player/playurl",
                        params = mapOf(
                            "bvid" to bvid,
                            "cid" to effectiveCid.toString(),
                            "platform" to "html5",
                            "high_quality" to "1",
                            "qn" to "64",
                        ),
                        signed = false,
                    )
                },
            )
        }

        var candidates: List<AudioStreamResult> = emptyList()
        var durlFallback: AudioStreamResult? = null
        var lastError: Throwable? = null
        for (attempt in attempts) {
            val res = runCatching { attempt() }
            if (res.isSuccess) {
                val (found, durl) = extractCandidates(res.getOrNull())
                if (found.isNotEmpty()) {
                    candidates = found
                    break
                }
                if (durl != null && durlFallback == null) {
                    durlFallback = durl
                }
            } else {
                lastError = res.exceptionOrNull()
            }
        }

        val selected = if (candidates.isEmpty()) {
            durlFallback ?: run {
                if (lastError is BiliApiException) throw lastError
                throw BiliApiException(-404, "该视频暂无可播放音频流（可能需要大会员或充电解锁）")
            }
        } else {
            val sorted = candidates.sortedByDescending { qualityRank(it.qualityId, it.bandwidth) }
            if (avoidDolbyAndHiRes) {
                // Ultra-stable screen-off fallback: prefer standard 192K / 132K / 64K AAC over Dolby/Hi-Res
                sorted.firstOrNull { it.qualityId == 30280 }
                    ?: sorted.firstOrNull { it.qualityId == 30232 }
                    ?: sorted.firstOrNull { it.qualityId == 30216 }
                    ?: sorted.first()
            } else {
                when (preferredQuality) {
                    AudioQuality.AUTO -> {
                        // Prefer Hi-Res or 192K AAC over Dolby E-AC-3 for maximum screen-off hardware stability
                        sorted.firstOrNull { it.qualityId != 30250 } ?: sorted.first()
                    }
                    else -> {
                        sorted.firstOrNull { it.qualityId == preferredQuality.targetCode }
                            ?: sorted.firstOrNull { qualityRank(it.qualityId, it.bandwidth) <= qualityRank(preferredQuality.targetCode, 0L) }
                            ?: sorted.first()
                    }
                }
            }
        }
        val raced = http.raceFastestMediaUrl(listOf(selected.url) + selected.backupUrls)
        return if (raced.isNotEmpty()) {
            selected.copy(url = raced.first(), backupUrls = raced.drop(1))
        } else {
            selected
        }
    }

    private fun parseDashAudioItem(
        obj: JsonObject,
        defaultId: Int = 30280,
        fallbackLabel: String? = null,
    ): AudioStreamResult? {
        val rawBase = obj.str("baseUrl").ifBlank { obj.str("base_url") }
        val rawBackups = (obj["backupUrl"] ?: obj["backup_url"]).asArr().orEmpty()
            .mapNotNull { it.asPrim()?.contentOrNull }
            .filter { it.isNotBlank() }
        val rankedUrls = appendOverseasCdnMirrors(
            (listOf(rawBase) + rawBackups)
                .filter { it.isNotBlank() }
                .distinct()
                .sortedBy { cdnStabilityTier(it) }
        )
        val url = rankedUrls.firstOrNull() ?: return null
        val backupUrls = rankedUrls.drop(1)
        val id = obj.int("id", defaultId)
        val bandwidth = obj.long("bandwidth")
        val mime = obj.str("mimeType").ifBlank { obj.str("mime_type").ifBlank { "audio/mp4" } }
        val label = fallbackLabel ?: when (id) {
            30251 -> "Hi-Res"
            30250 -> "Dolby"
            30280 -> "192K"
            30232 -> "132K"
            30216 -> "64K"
            else -> if (bandwidth > 0L) "${(bandwidth / 1000L).coerceAtLeast(64)}K" else "AAC"
        }
        return AudioStreamResult(
            url = url,
            backupUrls = backupUrls,
            qualityId = id,
            qualityLabel = label,
            bandwidth = bandwidth,
            mimeType = mime,
        )
    }

    private fun isOverseasFriendlyCdnHost(host: String): Boolean {
        return host.endsWith(".akamaized.net") ||
            host.contains("cosov") ||
            host.contains("aliov") ||
            host.contains("hk") ||
            host.contains("ov.")
    }

    /**
     * Ranks Bilibili audio/video CDN URLs by streaming stability (and adapts to active VPN/proxy):
     * - Under VPN/overseas proxy: overseas Akamai / cosov / aliov mirrors come first (0), standard UPOS second (1), PCDN last (3)
     * - Under domestic direct network: standard UPOS / Akamai (0), other bilivideo (1), PCDN last (2)
     */
    /**
     * Domestic-first CDN priority tier (lower = tried first):
     * - Tier 0: Fast domestic official Bilibili UPOS CDN (`upos-*` non-overseas) — fastest for China direct & split-tunnel VPN!
     * - Tier 1: Other domestic `*.bilivideo.com` / `*.bilivideo.cn` (excluding slow PCDN).
     * - Tier 2: Overseas Bilibili edge mirrors (`aliov` / `cosov` / `akamaized.net`) — automatic fallback if domestic fails.
     * - Tier 3: Domestic PCDN (`mcdn` / `szbdyd` / raw IP) — always demoted to last to prevent throttling/stuttering.
     */
    private fun cdnStabilityTier(url: String): Int {
        val host = runCatching { java.net.URI(url).host.orEmpty().lowercase() }.getOrDefault("")
        if (host.isBlank()) return 3
        val isPcdn = host.contains("mcdn") || host.contains("szbdyd") || host.matches(Regex("""^\d+\.\d+\.\d+\.\d+$"""))
        return when {
            isPcdn -> 3
            host.startsWith("upos-") && !isOverseasFriendlyCdnHost(host) -> 0
            (host.endsWith(".bilivideo.com") || host.endsWith(".bilivideo.cn")) && !isOverseasFriendlyCdnHost(host) -> 1
            isOverseasFriendlyCdnHost(host) -> 2
            else -> 2
        }
    }

    private fun qualityRank(id: Int, bandwidth: Long): Long = when (id) {
        30251 -> 5_000_000L + bandwidth
        30250 -> 4_000_000L + bandwidth
        30280 -> 3_000_000L + bandwidth
        30232 -> 2_000_000L + bandwidth
        30216 -> 1_000_000L + bandwidth
        else -> bandwidth
    }

    suspend fun searchTracks(keyword: String, page: Int = 1): List<Track> {
        val trimmed = keyword.trim()
        if (trimmed.isBlank()) return emptyList()

        // Direct BV/AV/b23.tv link detection
        resolveInputToBvid(trimmed)?.let { bvid ->
            return videoDetailToTracks(getVideoDetail(bvid))
        }

        val searchReferer = "https://search.bilibili.com/all?keyword=${java.net.URLEncoder.encode(trimmed, "UTF-8")}"
        val searchOrigin = "https://search.bilibili.com"
        val params = mapOf(
            "search_type" to "video",
            "keyword" to trimmed,
            "page" to page.coerceAtLeast(1).toString(),
            "page_size" to "20",
            "order" to "totalrank",
        )

        fun parseVideoArray(resultArr: JsonArray?): List<Track> = resultArr.orEmpty().mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val bvid = obj.str("bvid")
            if (bvid.isBlank()) return@mapNotNull null
            val rawTitle = TitleCleaner.stripHtml(obj.str("title"))
            val cleaned = TitleCleaner.clean(rawTitle)
            Track(
                bvid = bvid,
                aid = obj.long("aid"),
                title = rawTitle,
                cleanTitle = cleaned.title,
                artist = TitleCleaner.stripHtml(obj.str("author")),
                artistMid = obj.long("mid"),
                coverUrl = AvBvConverter.normalizeImageUrl(obj.str("pic")),
                durationSec = Formatters.parseBiliDuration(obj.str("duration")),
                qualityTags = cleaned.tags,
                playCount = obj.long("play"),
            )
        }

        val isLoggedIn = http.cookieJar.isLoggedIn()
        val primaryRoot = if (isLoggedIn) {
            runCatching {
                http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/web-interface/wbi/search/type",
                    params = params,
                    signed = true,
                    referer = searchReferer,
                    origin = searchOrigin,
                )
            }.getOrElse {
                runCatching {
                    http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/web-interface/search/type",
                        params = params,
                        signed = false,
                        referer = searchReferer,
                        origin = searchOrigin,
                    )
                }.getOrNull()
            }
        } else {
            // Guest mode: unsigned /search/type with homepage buvid3+b_nut succeeds directly without WBI 412 rejections
            runCatching {
                http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/web-interface/search/type",
                    params = params,
                    signed = false,
                    referer = searchReferer,
                    origin = searchOrigin,
                )
            }.getOrElse {
                runCatching {
                    http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/web-interface/wbi/search/type",
                        params = params,
                        signed = true,
                        referer = searchReferer,
                        origin = searchOrigin,
                    )
                }.getOrNull()
            }
        }

        val primaryTracks = parseVideoArray(primaryRoot?.get("data").asObj()?.get("result").asArr())
        if (primaryTracks.isNotEmpty()) return primaryTracks

        // Universal fallback: /x/web-interface/search/all/v2 (works reliably for guests on page 1)
        val allRoot = runCatching {
            http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/web-interface/search/all/v2",
                params = mapOf("keyword" to trimmed, "page" to page.coerceAtLeast(1).toString()),
                signed = false,
                referer = searchReferer,
                origin = searchOrigin,
            )
        }.getOrNull()
        val sections = allRoot?.get("data").asObj()?.get("result").asArr().orEmpty()
        val videoSection = sections.firstOrNull { it.asObj()?.str("result_type") == "video" }
            ?.asObj()?.get("data").asArr()
        val fallbackTracks = parseVideoArray(videoSection)
        if (fallbackTracks.isNotEmpty()) return fallbackTracks
        if (primaryRoot == null && allRoot == null) {
            throw BiliApiException(-412, "B 站搜索暂时受限，请稍后重试")
        }
        return emptyList()
    }

    suspend fun getSearchSuggestions(term: String): List<String> {
        val trimmed = term.trim()
        if (trimmed.isBlank()) return emptyList()
        return runCatching {
            val encoded = java.net.URLEncoder.encode(trimmed, "UTF-8")
            val el = http.getRawJson("https://s.search.bilibili.com/main/suggest?term=$encoded&main_ver=v1")
            val tagArr = el.asObj()?.get("result").asObj()?.get("tag").asArr() ?: return emptyList()
            tagArr.mapNotNull { it.asObj()?.str("value") }
                .filter { it.isNotBlank() }
                .take(8)
        }.getOrDefault(emptyList())
    }

    suspend fun getMusicRanking(): List<Track> {
        // 1. Primary: Official Bilibili Music Hot Song Toplist (clean song metadata + official square album covers!)
        val officialToplist = runCatching {
            val periodsRoot = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/copyright-music-publicity/toplist/all_period",
                params = mapOf("list_type" to "1"),
                signed = false,
            )
            val yearMap = periodsRoot["data"].asObj()?.get("list").asObj()
            val latestListId = yearMap?.entries
                ?.sortedByDescending { it.key }
                ?.firstNotNullOfOrNull { (_, arrEl) ->
                    arrEl.asArr()?.firstOrNull().asObj()?.long("ID")?.takeIf { it > 0L }
                }
            if (latestListId == null) {
                emptyList()
            } else {
                val listRoot = http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/copyright-music-publicity/toplist/music_list",
                    params = mapOf("list_id" to latestListId.toString()),
                    signed = false,
                )
                val arr = listRoot["data"].asObj()?.get("list").asArr().orEmpty()
                arr.mapNotNull { el ->
                    val obj = el.asObj() ?: return@mapNotNull null
                    val bvid = obj.str("creation_bvid").ifBlank { obj.str("mv_bvid") }
                    if (bvid.isBlank()) return@mapNotNull null
                    val duration = obj.int("creation_duration")
                    if (duration in 1..60 || duration > 600) return@mapNotNull null
                    val rawCreationTitle = obj.str("creation_title")
                    val cleanedCreation = TitleCleaner.clean(rawCreationTitle)
                    val songTitle = obj.str("music_title").trim().ifBlank { cleanedCreation.title }
                    val singer = obj.str("singer").trim().ifBlank { obj.str("creation_nickname").trim() }
                    val cover = AvBvConverter.normalizeImageUrl(
                        obj.str("mv_cover").ifBlank { obj.str("creation_cover") }
                    )
                    Track(
                        bvid = bvid,
                        aid = obj.long("creation_aid").takeIf { it > 0L } ?: obj.long("mv_aid"),
                        cid = obj.long("creation_first_cid"),
                        title = rawCreationTitle.ifBlank { songTitle },
                        cleanTitle = songTitle,
                        artist = singer,
                        artistMid = obj.long("creation_up"),
                        coverUrl = cover,
                        durationSec = duration,
                        qualityTags = cleanedCreation.tags,
                        playCount = obj.long("creation_play").takeIf { it > 0L } ?: obj.long("heat"),
                    )
                }
            }
        }.getOrDefault(emptyList())

        if (officialToplist.size >= 10) return officialToplist

        // 2. Fallback / Supplement: Bilibili Music Zone Ranking (rid=3) strictly filtered to real full-length songs
        val musicZoneFiltered = runCatching {
            val root = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/web-interface/ranking/v2",
                params = mapOf("rid" to "3", "type" to "all"),
                signed = true,
            )
            val list = root["data"].asObj()?.get("list").asArr().orEmpty()
            val excludedTnames = setOf("乐评盘点", "音乐教学", "音乐综合")
            val excludedKeywords = listOf("盘点", "循环歌单", "合集", "串烧", "教学", "教程", "起个名", "reaction", "解说", "宣传", "预告", "鬼畜", "恶搞", "整活")
            list.mapNotNull { el ->
                val obj = el.asObj() ?: return@mapNotNull null
                val tname = obj.str("tname")
                val duration = obj.int("duration")
                val title = obj.str("title")
                val lowerTitle = title.lowercase()
                if (tname in excludedTnames) return@mapNotNull null
                if (duration !in 90..540) return@mapNotNull null
                if (excludedKeywords.any { lowerTitle.contains(it) }) return@mapNotNull null
                val bvid = obj.str("bvid")
                if (bvid.isBlank()) return@mapNotNull null
                val cleaned = TitleCleaner.clean(title)
                val owner = obj["owner"].asObj()
                val stat = obj["stat"].asObj()
                Track(
                    bvid = bvid,
                    aid = obj.long("aid"),
                    cid = obj.long("cid"),
                    title = title,
                    cleanTitle = cleaned.title,
                    artist = owner?.str("name").orEmpty(),
                    artistMid = owner?.long("mid") ?: 0L,
                    coverUrl = AvBvConverter.normalizeImageUrl(obj.str("pic")),
                    durationSec = duration,
                    totalPages = obj.int("videos", 1),
                    qualityTags = cleaned.tags,
                    playCount = stat?.long("view") ?: 0L,
                )
            }
        }.getOrDefault(emptyList())

        return (officialToplist + musicZoneFiltered).distinctBy { it.bvid }
    }

    /**
     * Fetches official Bilibili Music Hot Song Toplist with full rank, heat, and real singer metadata.
     */
    suspend fun getOfficialMusicToplistCandidates(): List<MusicCandidate> {
        return runCatching {
            val periodsRoot = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/copyright-music-publicity/toplist/all_period",
                params = mapOf("list_type" to "1"),
                signed = false,
            )
            val yearMap = periodsRoot["data"].asObj()?.get("list").asObj()
            val latestListId = yearMap?.entries
                ?.sortedByDescending { it.key }
                ?.firstNotNullOfOrNull { (_, arrEl) ->
                    arrEl.asArr()?.firstOrNull().asObj()?.long("ID")?.takeIf { it > 0L }
                } ?: return@runCatching emptyList()

            val listRoot = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/copyright-music-publicity/toplist/music_list",
                params = mapOf("list_id" to latestListId.toString()),
                signed = false,
            )
            val arr = listRoot["data"].asObj()?.get("list").asArr().orEmpty()
            arr.mapIndexedNotNull { idx, el ->
                val obj = el.asObj() ?: return@mapIndexedNotNull null
                val bvid = obj.str("creation_bvid").ifBlank { obj.str("mv_bvid") }
                if (bvid.isBlank()) return@mapIndexedNotNull null
                val duration = obj.int("creation_duration")
                val rawCreationTitle = TitleCleaner.stripHtml(obj.str("creation_title"))
                val cleanedCreation = TitleCleaner.clean(rawCreationTitle)
                val songTitle = obj.str("music_title").trim().ifBlank { cleanedCreation.title }
                val singer = obj.str("singer").trim()
                val uploader = obj.str("creation_nickname").trim()
                val cover = AvBvConverter.normalizeImageUrl(
                    obj.str("mv_cover").ifBlank { obj.str("creation_cover") }
                )
                val play = obj.long("creation_play")
                val heat = obj.long("heat")
                val track = Track(
                    bvid = bvid,
                    aid = obj.long("creation_aid").takeIf { it > 0L } ?: obj.long("mv_aid"),
                    cid = obj.long("creation_first_cid"),
                    title = rawCreationTitle.ifBlank { songTitle },
                    cleanTitle = songTitle,
                    artist = singer.ifBlank { uploader },
                    artistMid = obj.long("creation_up"),
                    coverUrl = cover,
                    durationSec = duration,
                    qualityTags = cleanedCreation.tags,
                    playCount = play.takeIf { it > 0L } ?: heat,
                )
                MusicCandidate(
                    track = track,
                    rawTitle = track.title,
                    cleanedTitle = songTitle,
                    realSinger = singer,
                    uploaderName = uploader,
                    officialRank = idx + 1,
                    officialHeat = heat,
                    playCount = play.takeIf { it > 0L } ?: heat,
                    isOfficialToplist = true,
                )
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Fetches Bilibili Music Zone Ranking (rid=3) with real view/like/favorite/coin/pubdate/tname metadata.
     */
    suspend fun getMusicZoneRankingCandidates(): List<MusicCandidate> {
        return runCatching {
            val root = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/web-interface/ranking/v2",
                params = mapOf("rid" to "3", "type" to "all"),
                signed = true,
            )
            val list = root["data"].asObj()?.get("list").asArr().orEmpty()
            list.mapNotNull { el ->
                val obj = el.asObj() ?: return@mapNotNull null
                val bvid = obj.str("bvid")
                if (bvid.isBlank()) return@mapNotNull null
                val rawTitle = TitleCleaner.stripHtml(obj.str("title"))
                val cleaned = TitleCleaner.clean(rawTitle)
                val owner = obj["owner"].asObj()
                val stat = obj["stat"].asObj()
                val track = Track(
                    bvid = bvid,
                    aid = obj.long("aid"),
                    cid = obj.long("cid"),
                    title = rawTitle,
                    cleanTitle = cleaned.title,
                    artist = owner?.str("name").orEmpty(),
                    artistMid = owner?.long("mid") ?: 0L,
                    coverUrl = AvBvConverter.normalizeImageUrl(obj.str("pic")),
                    durationSec = obj.int("duration"),
                    totalPages = obj.int("videos", 1),
                    qualityTags = cleaned.tags,
                    playCount = stat?.long("view") ?: 0L,
                )
                MusicCandidate(
                    track = track,
                    rawTitle = rawTitle,
                    cleanedTitle = cleaned.title,
                    uploaderName = track.artist,
                    description = obj.str("desc"),
                    tname = obj.str("tname"),
                    playCount = stat?.long("view") ?: 0L,
                    likeCount = stat?.long("like") ?: 0L,
                    favoriteCount = stat?.long("favorite") ?: 0L,
                    coinCount = stat?.long("coin") ?: 0L,
                    publishTimeSec = obj.long("pubdate"),
                )
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Searches Bilibili Music zone (tids=3) and returns rich [MusicCandidate]s with tags, description,
     * typename, favorites, likes, plays, and publish timestamp for accurate local classification.
     */
    suspend fun searchMusicCandidates(keyword: String, page: Int = 1): List<MusicCandidate> {
        val trimmed = keyword.trim()
        if (trimmed.isBlank()) return emptyList()
        val searchReferer = "https://search.bilibili.com/video?keyword=${java.net.URLEncoder.encode(trimmed, "UTF-8")}"
        val searchOrigin = "https://search.bilibili.com"
        val params = mapOf(
            "search_type" to "video",
            "keyword" to trimmed,
            "page" to page.coerceAtLeast(1).toString(),
            "page_size" to "25",
            "tids" to "3",
        )
        val isLoggedIn = http.cookieJar.isLoggedIn()
        val root = if (isLoggedIn) {
            runCatching {
                http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/web-interface/wbi/search/type",
                    params = params,
                    signed = true,
                    referer = searchReferer,
                    origin = searchOrigin,
                )
            }.getOrElse { error ->
                if (error is kotlinx.coroutines.CancellationException || http.isInRiskCooldown()) throw error
                runCatching {
                    http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/web-interface/search/type",
                        params = params,
                        signed = false,
                        referer = searchReferer,
                        origin = searchOrigin,
                    )
                }.getOrThrow()
            }
        } else {
            runCatching {
                http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/web-interface/search/type",
                    params = params,
                    signed = false,
                    referer = searchReferer,
                    origin = searchOrigin,
                )
            }.getOrThrow()
        }
        val data = root["data"].asObj() ?: throw java.io.IOException("Missing music search response")
        val arr = data["result"].asArr() ?: if (data.int("numResults", -1) == 0) return emptyList()
            else throw java.io.IOException("Missing music results")
        return arr.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val bvid = obj.str("bvid")
            if (bvid.isBlank()) return@mapNotNull null
            val rawTitle = TitleCleaner.stripHtml(obj.str("title"))
            val cleaned = TitleCleaner.clean(rawTitle)
            val tags = obj.str("tag")
                .split(',', '，')
                .map { it.trim() }
                .filter { it.isNotBlank() }
            val play = obj.long("play")
            val fav = obj.long("favorites")
            val like = obj.long("like")
            val track = Track(
                bvid = bvid,
                aid = obj.long("aid").takeIf { it > 0L } ?: obj.long("id"),
                title = rawTitle,
                cleanTitle = cleaned.title,
                artist = obj.str("author"),
                artistMid = obj.long("mid"),
                coverUrl = AvBvConverter.normalizeImageUrl(obj.str("pic")),
                durationSec = Formatters.parseBiliDuration(obj.str("duration")),
                qualityTags = cleaned.tags,
                playCount = play,
            )
            MusicCandidate(
                track = track,
                rawTitle = rawTitle,
                cleanedTitle = cleaned.title,
                uploaderName = track.artist,
                tags = tags,
                description = obj.str("description"),
                tname = obj.str("typename"),
                playCount = play,
                likeCount = like,
                favoriteCount = fav,
                publishTimeSec = obj.long("pubdate"),
            )
        }
    }

    suspend fun getMusicRecommendations(): List<Track> {
        val isGuest = !http.cookieJar.isLoggedIn()
        val displayId = if (isGuest) (1..6).random().toString() else "1"
        val regionFeed = runCatching {
            val root = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/web-interface/region/feed/rcmd",
                params = mapOf(
                    "display_id" to displayId,
                    "request_cnt" to "20",
                    "from_region" to "1003",
                ),
                signed = false,
            )
            val arr = root["data"].asObj()?.get("archives").asArr() ?: return@runCatching emptyList()
            parseFeedArchives(arr)
        }.getOrDefault(emptyList())

        if (isGuest) {
            // Unlogged-in guest mode: genuinely randomized blend of live music region feed + official music toplist
            val toplistSample = runCatching { getMusicRanking() }.getOrDefault(emptyList()).shuffled().take(12)
            val blended = (regionFeed + toplistSample).distinctBy { it.bvid }.shuffled()
            if (blended.isNotEmpty()) return blended
        } else if (regionFeed.size >= 6) {
            return regionFeed
        }

        // Fallback: official music toplist (always public & works cleanly without login)
        return runCatching { getMusicRanking().let { if (isGuest) it.shuffled() else it } }
            .getOrDefault(emptyList())
    }

    suspend fun getRelatedTracks(bvid: String): List<Track> {
        return runCatching {
            val root = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/web-interface/archive/related",
                params = mapOf("bvid" to bvid),
                signed = false,
            )
            val arr = root["data"].asArr() ?: return@runCatching emptyList()
            parseArchiveList(arr)
        }.getOrDefault(emptyList())
    }

    suspend fun getArtistProfile(mid: Long, page: Int = 1): ArtistProfile = coroutineScope {
        val infoDeferred = async {
            runCatching {
                http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/space/wbi/acc/info",
                    params = mapOf("mid" to mid.toString()),
                    signed = true,
                    referer = "https://space.bilibili.com/$mid",
                )["data"].asObj()
            }.getOrNull()
        }
        val cardDeferred = async {
            runCatching {
                http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/web-interface/card",
                    params = mapOf("mid" to mid.toString(), "photo" to "true"),
                    signed = false,
                )["data"].asObj()
            }.getOrNull()
        }
        val relStatDeferred = async {
            runCatching {
                val data = http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/relation/stat",
                    params = mapOf("vmid" to mid.toString()),
                    signed = false,
                )["data"].asObj() ?: return@runCatching null
                data.long("following", -1L) to data.long("follower", -1L)
            }.getOrNull()
        }
        val arcDeferred = async {
            runCatching {
                val arcRoot = http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/space/wbi/arc/search",
                    params = mapOf(
                        "mid" to mid.toString(),
                        "pn" to page.toString(),
                        "ps" to "30",
                        "order" to "pubdate",
                    ),
                    signed = true,
                    referer = "https://space.bilibili.com/$mid",
                )
                val dataObj = arcRoot["data"].asObj()
                val totalCount = dataObj?.get("page").asObj()?.int("count", 0) ?: 0
                val vlist = dataObj?.get("list").asObj()?.get("vlist").asArr().orEmpty()
                val parsed = vlist.mapNotNull { el ->
                    val obj = el.asObj() ?: return@mapNotNull null
                    val bvid = obj.str("bvid")
                    if (bvid.isBlank()) return@mapNotNull null
                    val rawTitle = TitleCleaner.stripHtml(obj.str("title"))
                    val cleaned = TitleCleaner.clean(rawTitle)
                    Track(
                        bvid = bvid,
                        aid = obj.long("aid"),
                        title = rawTitle,
                        cleanTitle = cleaned.title,
                        artist = obj.str("author"),
                        artistMid = mid,
                        coverUrl = AvBvConverter.normalizeImageUrl(obj.str("pic")),
                        durationSec = Formatters.parseBiliDuration(obj.str("length")),
                        qualityTags = cleaned.tags,
                        playCount = obj.long("play"),
                    )
                }
                parsed to totalCount
            }.getOrDefault(emptyList<Track>() to 0)
        }

        val infoObj = infoDeferred.await()
        val cardRoot = cardDeferred.await()
        val relStat = relStatDeferred.await()
        val (rawTracks, arcTotalCount) = arcDeferred.await()
        val card = cardRoot?.get("card").asObj()

        var name = infoObj?.str("name").orEmpty()
        var avatarUrl = AvBvConverter.normalizeImageUrl(infoObj?.str("face"))
        var sign = infoObj?.str("sign").orEmpty()
        var level = infoObj?.int("level", 0) ?: 0
        var pendantUrl = AvBvConverter.normalizeImageUrl(infoObj?.get("pendant").asObj()?.str("image"))
        val rawOfficial = infoObj?.get("official").asObj()?.int("type", -1) ?: -1
        var officialType = if (rawOfficial in 0..1) rawOfficial else -1
        var isFollowed = infoObj?.bool("is_followed", false) == true
        var topPhotoUrl = AvBvConverter.normalizeImageUrl(infoObj?.str("top_photo"))

        if (card != null) {
            if (name.isBlank()) name = card.str("name")
            if (avatarUrl.isBlank()) avatarUrl = AvBvConverter.normalizeImageUrl(card.str("face"))
            if (sign.isBlank()) sign = card.str("sign")
            if (level <= 0) level = card["level_info"].asObj()?.int("current_level", 0) ?: 0
            if (pendantUrl.isBlank()) pendantUrl = AvBvConverter.normalizeImageUrl(card["pendant"].asObj()?.str("image"))
            if (officialType !in 0..1) {
                val ov = card["official_verify"].asObj()?.int("type", -1) ?: -1
                val of = card["Official"].asObj()?.int("type", -1) ?: -1
                officialType = if (ov in 0..1) ov else if (of in 0..1) of else -1
            }
        }
        if (topPhotoUrl.isBlank()) {
            val spaceObj = cardRoot?.get("space").asObj()
            topPhotoUrl = AvBvConverter.normalizeImageUrl(
                spaceObj?.str("l_img").orEmpty().ifBlank { spaceObj?.str("s_img").orEmpty() },
            )
        }
        if (!isFollowed && cardRoot?.bool("following", false) == true) {
            isFollowed = true
        }

        val likesFromCard = cardRoot?.long("like_num", 0L) ?: 0L
        val followingFromCard = card?.long("attention", -1L) ?: -1L
        val followerFromCard = cardRoot?.long("follower", card?.long("fans", -1L) ?: -1L) ?: -1L
        val bestFollowing = listOfNotNull(relStat?.first, followingFromCard).firstOrNull { it > 0L }
            ?: listOfNotNull(relStat?.first, followingFromCard).firstOrNull { it >= 0L }
            ?: 0L
        val bestFollower = listOfNotNull(relStat?.second, followerFromCard).firstOrNull { it > 0L }
            ?: listOfNotNull(relStat?.second, followerFromCard).firstOrNull { it >= 0L }
            ?: 0L
        val archiveCountFromCard = cardRoot?.int("archive_count", 0) ?: 0

        val resolvedName = name.ifBlank { rawTracks.firstOrNull()?.artist ?: "UP主" }
        val tracks = rawTracks.map { t ->
            if (t.artist.isBlank()) t.copy(artist = resolvedName) else t
        }

        val cached = userCardCache[mid]
        if (cached != null) {
            if (avatarUrl.isBlank()) avatarUrl = cached.face
            if (level <= 0) level = cached.level
            if (pendantUrl.isBlank()) pendantUrl = cached.pendantUrl
            if (officialType !in 0..1) officialType = cached.officialType
        }
        if (level > 0 || avatarUrl.isNotBlank() || pendantUrl.isNotBlank() || officialType in 0..1) {
            userCardCache[mid] = UserCardBrief(
                level = level,
                face = avatarUrl,
                pendantUrl = pendantUrl,
                officialType = officialType,
            )
        }

        ArtistProfile(
            mid = mid,
            name = resolvedName,
            avatarUrl = avatarUrl,
            sign = sign.trim(),
            tracks = tracks,
            isFollowed = isFollowed,
            level = level,
            pendantUrl = pendantUrl,
            officialType = officialType,
            topPhotoUrl = topPhotoUrl,
            likesCount = likesFromCard.coerceAtLeast(0L),
            followingCount = bestFollowing,
            followerCount = bestFollower,
            totalVideoCount = maxOf(arcTotalCount, archiveCountFromCard, tracks.size),
        )
    }

    /**
     * Batch-checks live streaming status for up to 40 Bilibili UP UIDs in a single lightweight request
     * (`https://api.live.bilibili.com/room/v1/Room/get_status_info_by_uids`).
     * Returns ONLY authors whose `live_status == 1` (actually LIVE right now).
     */
    suspend fun getBiliLiveRoomsByUids(uids: Collection<Long>): Map<Long, com.bilipure.music.core.live.LiveRoom> {
        val cleanUids = uids.asSequence().filter { it > 0L }.distinct().take(40).toList()
        if (cleanUids.isEmpty()) return emptyMap()
        return runCatching {
            val query = cleanUids.joinToString("&") { "uids[]=$it" }
            val url = "https://api.live.bilibili.com/room/v1/Room/get_status_info_by_uids?$query"
            val root = http.getBiliJson(
                baseUrl = url,
                params = emptyMap(),
                signed = false,
                referer = "https://live.bilibili.com/",
            )
            val dataObj = root["data"].asObj() ?: return@runCatching emptyMap()
            val out = LinkedHashMap<Long, com.bilipure.music.core.live.LiveRoom>()
            for ((uidKey, el) in dataObj) {
                val obj = el.asObj() ?: continue
                if (obj.int("live_status", 0) != 1) continue
                val roomId = obj.long("room_id", 0L)
                if (roomId <= 0L) continue
                val uid = obj.long("uid", uidKey.toLongOrNull() ?: 0L)
                if (uid <= 0L) continue
                out[uid] = com.bilipure.music.core.live.LiveRoom(
                    platform = com.bilipure.music.core.live.LivePlatform.BILIBILI,
                    roomId = roomId.toString(),
                    shortId = obj.long("short_id", 0L).takeIf { it > 0L }?.toString().orEmpty(),
                    title = obj.str("title").ifBlank { "${obj.str("uname")}的直播间" },
                    coverUrl = AvBvConverter.normalizeImageUrl(obj.str("cover_from_user").ifBlank { obj.str("keyframe") }),
                    anchorName = obj.str("uname").ifBlank { "B站主播" },
                    anchorAvatar = AvBvConverter.normalizeImageUrl(obj.str("face")),
                    anchorUid = uid,
                    areaName = obj.str("area_v2_name").ifBlank { obj.str("area_name") },
                    parentAreaName = obj.str("area_v2_parent_name"),
                    status = com.bilipure.music.core.live.LiveRoomStatus.LIVE,
                )
            }
            out
        }.getOrDefault(emptyMap())
    }

    suspend fun getArtistVideosPage(
        mid: Long,
        page: Int,
        fallbackArtistName: String = "",
        pageSize: Int = 30,
    ): Pair<List<Track>, Boolean> {
        if (mid <= 0L || page < 1) return emptyList<Track>() to false
        return runCatching {
            val arcRoot = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/space/wbi/arc/search",
                params = mapOf(
                    "mid" to mid.toString(),
                    "pn" to page.toString(),
                    "ps" to pageSize.toString(),
                    "order" to "pubdate",
                ),
                signed = true,
                referer = "https://space.bilibili.com/$mid",
            )
            val dataObj = arcRoot["data"].asObj()
            val totalCount = dataObj?.get("page").asObj()?.int("count", 0) ?: 0
            val vlist = dataObj?.get("list").asObj()?.get("vlist").asArr().orEmpty()
            val parsed = vlist.mapNotNull { el ->
                val obj = el.asObj() ?: return@mapNotNull null
                val bvid = obj.str("bvid")
                if (bvid.isBlank()) return@mapNotNull null
                val rawTitle = TitleCleaner.stripHtml(obj.str("title"))
                val cleaned = TitleCleaner.clean(rawTitle)
                Track(
                    bvid = bvid,
                    aid = obj.long("aid"),
                    title = rawTitle,
                    cleanTitle = cleaned.title,
                    artist = obj.str("author").ifBlank { fallbackArtistName },
                    artistMid = mid,
                    coverUrl = AvBvConverter.normalizeImageUrl(obj.str("pic")),
                    durationSec = Formatters.parseBiliDuration(obj.str("length")),
                    qualityTags = cleaned.tags,
                    playCount = obj.long("play"),
                )
            }
            val hasMore = parsed.isNotEmpty() && (totalCount <= 0 || page * pageSize < totalCount)
            parsed to hasMore
        }.getOrDefault(emptyList<Track>() to false)
    }

    /**
     * Directly searches inside a specific Bilibili creator's official upload catalog
     * (e.g., 索尼音乐中国 UID 486906719) via WBI-signed space arc/search with keyword filtering.
     */
    suspend fun searchArtistSpaceTracks(
        mid: Long,
        keyword: String,
        fallbackArtistName: String = "",
        page: Int = 1,
        pageSize: Int = 20,
    ): List<Track> {
        val kw = keyword.trim()
        if (mid <= 0L || kw.isBlank()) return emptyList()
        return runCatching {
            val arcRoot = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/space/wbi/arc/search",
                params = mapOf(
                    "mid" to mid.toString(),
                    "keyword" to kw,
                    "pn" to page.toString(),
                    "ps" to pageSize.toString(),
                    "order" to "pubdate",
                ),
                signed = true,
            )
            val vlist = arcRoot["data"].asObj()?.get("list").asObj()?.get("vlist").asArr()
                ?: return@runCatching emptyList()
            vlist.mapNotNull { el ->
                val obj = el.asObj() ?: return@mapNotNull null
                val bvid = obj.str("bvid")
                if (bvid.isBlank()) return@mapNotNull null
                val rawTitle = TitleCleaner.stripHtml(obj.str("title"))
                val cleaned = TitleCleaner.clean(rawTitle)
                Track(
                    bvid = bvid,
                    aid = obj.long("aid"),
                    title = rawTitle,
                    cleanTitle = cleaned.title,
                    artist = obj.str("author").ifBlank { fallbackArtistName },
                    artistMid = mid,
                    coverUrl = AvBvConverter.normalizeImageUrl(obj.str("pic")),
                    durationSec = Formatters.parseBiliDuration(obj.str("length")),
                    qualityTags = cleaned.tags,
                    playCount = obj.long("play"),
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun getUserFavFolders(mid: Long): List<BiliFavFolder> {
        val folders = mutableListOf<BiliFavFolder>()
        // 1. Prefer paginated /created/list which includes folder cover (first item's cover), fallback to list-all
        runCatching {
            val createdPaged = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/v3/fav/folder/created/list",
                params = mapOf(
                    "up_mid" to mid.toString(),
                    "pn" to "1",
                    "ps" to "30",
                ),
                signed = false,
            )
            createdPaged["data"].asObj()?.get("list").asArr().orEmpty().forEach { el ->
                val obj = el.asObj() ?: return@forEach
                val id = obj.long("id")
                if (id > 0L) {
                    folders += BiliFavFolder(
                        mediaId = id,
                        fid = obj.long("fid"),
                        title = obj.str("title"),
                        coverUrl = AvBvConverter.normalizeImageUrl(obj.str("cover")),
                        mediaCount = obj.int("media_count"),
                        creatorName = "我的收藏夹",
                        isCollected = false,
                    )
                }
            }
        }
        if (folders.isEmpty()) {
            runCatching {
                val createdAll = http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/v3/fav/folder/created/list-all",
                    params = mapOf("up_mid" to mid.toString()),
                    signed = false,
                )
                createdAll["data"].asObj()?.get("list").asArr().orEmpty().forEach { el ->
                    val obj = el.asObj() ?: return@forEach
                    folders += BiliFavFolder(
                        mediaId = obj.long("id"),
                        fid = obj.long("fid"),
                        title = obj.str("title"),
                        coverUrl = AvBvConverter.normalizeImageUrl(obj.str("cover")),
                        mediaCount = obj.int("media_count"),
                        creatorName = "我的收藏夹",
                        isCollected = false,
                    )
                }
            }
        }
        runCatching {
            val collected = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/v3/fav/folder/collected/list",
                params = mapOf(
                    "up_mid" to mid.toString(),
                    "pn" to "1",
                    "ps" to "20",
                    "platform" to "web",
                ),
                signed = false,
            )
            collected["data"].asObj()?.get("list").asArr().orEmpty().forEach { el ->
                val obj = el.asObj() ?: return@forEach
                val id = obj.long("id")
                if (id > 0L && folders.none { it.mediaId == id }) {
                    folders += BiliFavFolder(
                        mediaId = id,
                        fid = obj.long("fid"),
                        title = obj.str("title"),
                        coverUrl = AvBvConverter.normalizeImageUrl(obj.str("cover")),
                        mediaCount = obj.int("media_count"),
                        creatorName = obj["upper"].asObj()?.str("name").orEmpty().ifBlank { "订阅合集" },
                        isCollected = true,
                    )
                }
            }
        }

        // Backfill missing covers with the first valid song's cover from each non-empty folder
        return coroutineScope {
            folders.map { folder ->
                async {
                    if (folder.coverUrl.isNotBlank() || folder.mediaCount <= 0) {
                        folder
                    } else {
                        val firstCover = runCatching {
                            getFavFolderTracks(folder.mediaId, page = 1, pageSize = 3)
                                .first
                                .firstOrNull { it.coverUrl.isNotBlank() }
                                ?.coverUrl
                                .orEmpty()
                        }.getOrDefault("")
                        if (firstCover.isNotBlank()) folder.copy(coverUrl = firstCover) else folder
                    }
                }
            }.awaitAll()
        }
    }

    suspend fun getFavFolderTracks(mediaId: Long, page: Int = 1, pageSize: Int = 20): Pair<List<Track>, Boolean> {
        val root = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/v3/fav/resource/list",
            params = mapOf(
                "media_id" to mediaId.toString(),
                "pn" to page.toString(),
                "ps" to pageSize.toString(),
                "platform" to "web",
            ),
            signed = false,
        )
        val data = root["data"].asObj() ?: return emptyList<Track>() to false
        val hasMore = data.bool("has_more", false)
        val medias = data["medias"].asArr().orEmpty()
        val tracks = medias.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val attr = obj.int("attr")
            val bvid = obj.str("bvid")
            if (bvid.isBlank() || attr == 9) return@mapNotNull null
            val rawTitle = TitleCleaner.stripHtml(obj.str("title"))
            if (rawTitle == "已失效视频") return@mapNotNull null
            val cleaned = TitleCleaner.clean(rawTitle)
            val upper = obj["upper"].asObj()
            val cntInfo = obj["cnt_info"].asObj()
            Track(
                bvid = bvid,
                aid = obj.long("id"),
                title = rawTitle,
                cleanTitle = cleaned.title,
                artist = upper?.str("name").orEmpty(),
                artistMid = upper?.long("mid") ?: 0L,
                coverUrl = AvBvConverter.normalizeImageUrl(obj.str("cover")),
                durationSec = obj.int("duration"),
                totalPages = obj.int("page", 1),
                qualityTags = cleaned.tags,
                playCount = cntInfo?.long("play") ?: 0L,
            )
        }
        return tracks to hasMore
    }

    suspend fun getUserFollowings(mid: Long, page: Int = 1, pageSize: Int = 30): Pair<List<BiliFollowing>, Boolean> {
        val root = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/relation/followings",
            params = mapOf(
                "vmid" to mid.toString(),
                "pn" to page.toString(),
                "ps" to pageSize.toString(),
                "order" to "desc",
                "order_type" to "attention",
            ),
            signed = false,
        )
        val data = root["data"].asObj() ?: return emptyList<BiliFollowing>() to false
        val list = data["list"].asArr().orEmpty().mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val fMid = obj.long("mid")
            if (fMid <= 0L) return@mapNotNull null
            BiliFollowing(
                mid = fMid,
                name = obj.str("uname").ifBlank { "UP主" },
                avatarUrl = AvBvConverter.normalizeImageUrl(obj.str("face")),
                sign = obj.str("sign"),
            )
        }
        val total = data.int("total", list.size)
        return list to (page * pageSize < total && list.isNotEmpty())
    }

    suspend fun getUserFollowers(mid: Long, page: Int = 1, pageSize: Int = 30): Pair<List<BiliFollowing>, Boolean> {
        val root = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/relation/followers",
            params = mapOf(
                "vmid" to mid.toString(),
                "pn" to page.toString(),
                "ps" to pageSize.toString(),
                "order" to "desc",
            ),
            signed = false,
        )
        val data = root["data"].asObj() ?: return emptyList<BiliFollowing>() to false
        val list = data["list"].asArr().orEmpty().mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val fMid = obj.long("mid")
            if (fMid <= 0L) return@mapNotNull null
            BiliFollowing(
                mid = fMid,
                name = obj.str("uname").ifBlank { "B站用户" },
                avatarUrl = AvBvConverter.normalizeImageUrl(obj.str("face")),
                sign = obj.str("sign"),
            )
        }
        val total = data.int("total", list.size)
        return list to (page * pageSize < total && list.isNotEmpty())
    }

    suspend fun getVideoComments(
        bvid: String,
        aid: Long,
        sortMode: CommentSortMode = CommentSortMode.HOT,
        page: Int = 1,
    ): CommentPageResult {
        val effectiveAid = if (aid > 0L) aid else getVideoDetail(bvid).aid
        if (effectiveAid <= 0L) throw BiliApiException(-404, "无法解析该歌曲的视频 AV 号")

        return fetchReplyPage(
            oid = effectiveAid,
            replyType = 1,
            sortMode = sortMode,
            page = page,
        )
    }

    suspend fun getArticleComments(
        cvId: Long,
        sortMode: CommentSortMode = CommentSortMode.HOT,
        page: Int = 1,
        replyType: Int = 12,
    ): CommentPageResult {
        if (cvId <= 0L) return CommentPageResult(0L, 0L, emptyList(), false)
        if (replyType == BiliArticleItem.ACFUN_COMMENT_TYPE) {
            return AcFunArticleService.getArticleComments(articleId = cvId, page = page)
        }
        return fetchReplyPage(
            oid = cvId,
            replyType = replyType,
            sortMode = sortMode,
            page = page,
        )
    }

    private suspend fun fetchReplyPage(
        oid: Long,
        replyType: Int,
        sortMode: CommentSortMode,
        page: Int,
    ): CommentPageResult {
        val root = runCatching {
            http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/v2/reply",
                params = mapOf(
                    "type" to replyType.toString(),
                    "oid" to oid.toString(),
                    "sort" to sortMode.legacySort.toString(),
                    "pn" to page.toString(),
                    "ps" to "20",
                ),
                signed = false,
            )
        }.getOrElse {
            http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/v2/reply/wbi/main",
                params = mapOf(
                    "type" to replyType.toString(),
                    "oid" to oid.toString(),
                    "mode" to sortMode.mainMode.toString(),
                    "next" to (if (page <= 1) "0" else page.toString()),
                    "ps" to "20",
                ),
                signed = true,
            )
        }

        val data = root["data"].asObj() ?: return CommentPageResult(oid, 0L, emptyList(), false)
        val upperMid = data["upper"].asObj()?.long("mid") ?: 0L
        val pageObj = data["page"].asObj()
        val cursorObj = data["cursor"].asObj()
        val totalCount = pageObj?.long("count")
            ?: cursorObj?.long("all_count")
            ?: 0L

        val result = mutableListOf<BiliComment>()
        if (page == 1) {
            data["upper"].asObj()?.get("top").asObj()?.let { topObj ->
                parseComment(topObj, oid, upperMid, isPinned = true)?.let { result += it }
            }
            data["top_replies"].asArr().orEmpty().forEach { el ->
                el.asObj()?.let { topObj ->
                    parseComment(topObj, oid, upperMid, isPinned = true)?.let { c ->
                        if (result.none { it.rpid == c.rpid }) result += c
                    }
                }
            }
        }

        val repliesArr = data["replies"].asArr().orEmpty()
        repliesArr.forEach { el ->
            el.asObj()?.let { obj ->
                parseComment(obj, oid, upperMid, isPinned = false)?.let { c ->
                    if (result.none { it.rpid == c.rpid }) result += c
                }
            }
        }

        val hasMore = when {
            cursorObj != null -> !cursorObj.bool("is_end", true)
            else -> repliesArr.size >= 15
        }
        return CommentPageResult(
            aid = oid,
            totalCount = totalCount,
            comments = result,
            hasMore = hasMore,
        )
    }

    suspend fun getSubReplies(
        aid: Long,
        rootRpid: Long,
        page: Int = 1,
        replyType: Int = 1,
    ): Pair<List<BiliComment>, Boolean> {
        val root = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/v2/reply/reply",
            params = mapOf(
                "type" to replyType.toString(),
                "oid" to aid.toString(),
                "root" to rootRpid.toString(),
                "pn" to page.toString(),
                "ps" to "15",
            ),
            signed = false,
        )
        val data = root["data"].asObj() ?: return emptyList<BiliComment>() to false
        val upperMid = data["upper"].asObj()?.long("mid") ?: 0L
        val arr = data["replies"].asArr().orEmpty()
        val items = arr.mapNotNull { it.asObj()?.let { obj -> parseComment(obj, aid, upperMid, isPinned = false) } }
        return items to (arr.size >= 15)
    }

    /**
     * Likes or unlikes a Bilibili comment (both video comments [replyType = 1] and article comments [replyType = 12]).
     * Syncs directly with the user's logged-in Bilibili account.
     */
    suspend fun toggleCommentLike(
        oid: Long,
        rpid: Long,
        like: Boolean,
        replyType: Int = 1,
    ): Result<Unit> = runCatching {
        val csrf = http.cookieJar.csrfToken()
        if (csrf.isBlank()) {
            throw BiliApiException(-101, "请先在「我的」页面扫码登录 B 站账号后再点赞")
        }
        val resp = http.postForm(
            url = "https://api.bilibili.com/x/v2/reply/action",
            fields = mapOf(
                "type" to replyType.toString(),
                "oid" to oid.toString(),
                "rpid" to rpid.toString(),
                "action" to if (like) "1" else "0",
                "csrf" to csrf,
            ),
        )
        val code = resp.int("code", -1)
        if (code != 0) {
            val msg = when (code) {
                -101 -> "B 站登录已过期，请重新扫码登录"
                else -> resp.str("message").ifBlank { "点赞操作失败（$code）" }
            }
            throw BiliApiException(code, msg)
        }
    }

    /**
     * Likes or unlikes a Bilibili graphic column (cvid), synced directly to Bilibili.
     */
    suspend fun toggleArticleLike(cvId: Long, like: Boolean): Result<Unit> = runCatching {
        val csrf = http.cookieJar.csrfToken()
        if (csrf.isBlank()) {
            throw BiliApiException(-101, "请先在「我的」页面扫码登录 B 站账号后再点赞")
        }
        val resp = http.postForm(
            url = "https://api.bilibili.com/x/article/like",
            fields = mapOf(
                "id" to cvId.toString(),
                "type" to if (like) "1" else "2",
                "csrf" to csrf,
            ),
        )
        val code = resp.int("code", -1)
        if (code != 0) {
            val msg = when (code) {
                -101 -> "B 站登录已过期，请重新扫码登录"
                else -> resp.str("message").ifBlank { "专栏点赞失败（$code）" }
            }
            throw BiliApiException(code, msg)
        }
    }

    /**
     * Adds or removes a Bilibili graphic column (cvid) from the user's Bilibili account column favorites.
     */
    suspend fun toggleArticleFavorite(cvId: Long, favorite: Boolean): Result<Unit> = runCatching {
        val csrf = http.cookieJar.csrfToken()
        if (csrf.isBlank()) {
            throw BiliApiException(-101, "请先在「我的」页面扫码登录 B 站账号后再收藏")
        }
        val url = if (favorite) {
            "https://api.bilibili.com/x/article/favorites/add"
        } else {
            "https://api.bilibili.com/x/article/favorites/del"
        }
        val resp = http.postForm(
            url = url,
            fields = mapOf(
                "id" to cvId.toString(),
                "csrf" to csrf,
            ),
        )
        val code = resp.int("code", -1)
        if (code != 0) {
            val msg = when (code) {
                -101 -> "B 站登录已过期，请重新扫码登录"
                else -> resp.str("message").ifBlank { "同步 B 站收藏失败（$code）" }
            }
            throw BiliApiException(code, msg)
        }
    }

    /**
     * Follows or unfollows a Bilibili UP author (mid), synced directly to the user's Bilibili account.
     */
    suspend fun toggleFollowUser(mid: Long, follow: Boolean): Result<Unit> = runCatching {
        if (mid <= 0L) throw BiliApiException(-400, "暂无作者主页信息")
        val csrf = http.cookieJar.csrfToken()
        if (csrf.isBlank()) {
            throw BiliApiException(-101, "请先在「我的」页面扫码登录 B 站账号后再关注")
        }
        val resp = http.postForm(
            url = "https://api.bilibili.com/x/relation/modify",
            fields = mapOf(
                "fid" to mid.toString(),
                "act" to if (follow) "1" else "2",
                "re_src" to "11",
                "csrf" to csrf,
            ),
        )
        val code = resp.int("code", -1)
        if (code != 0) {
            val msg = when (code) {
                -101 -> "B 站登录已过期，请重新扫码登录"
                22001 -> "不能关注自己哦"
                else -> resp.str("message").ifBlank { "关注操作失败（$code）" }
            }
            throw BiliApiException(code, msg)
        }
    }

    data class BiliFolderSyncReport(
        val mediaId: Long,
        val folderTitle: String,
        val totalTracks: Int,
        val syncedCount: Int,
        val skippedCount: Int,
        val failedCount: Int,
    )

    /**
     * Creates a new Bilibili cloud favorite folder under the signed-in user's account
     * and returns its `media_id` (`mlid`).
     */
    suspend fun createBiliFavFolder(
        title: String,
        intro: String = "由 MikuMiku 自建歌单同步",
        isPrivate: Boolean = false,
    ): Result<Long> = runCatching {
        val csrf = http.cookieJar.csrfToken()
        if (csrf.isBlank()) {
            throw BiliApiException(-101, "请先在「我的」页面扫码登录 B 站账号后再同步")
        }
        val safeTitle = title.trim().ifBlank { "MikuMiku 歌单" }.take(20)
        val resp = http.postForm(
            url = "https://api.bilibili.com/x/v3/fav/folder/add",
            fields = mapOf(
                "title" to safeTitle,
                "intro" to intro.trim().take(200),
                "privacy" to if (isPrivate) "1" else "0",
                "csrf" to csrf,
            ),
        )
        val code = resp.int("code", -1)
        if (code != 0) {
            val msg = when (code) {
                -101 -> "B 站登录已过期，请重新扫码登录"
                11009 -> "B 站已存在同名收藏夹，请更换名称后重试"
                11006, 11007 -> "B 站收藏夹数量已达上限"
                else -> resp.str("message").ifBlank { "新建 B 站收藏夹失败（$code）" }
            }
            throw BiliApiException(code, msg)
        }
        val mediaId = resp["data"].asObj()?.long("id", 0L) ?: 0L
        if (mediaId <= 0L) {
            throw BiliApiException(-1, "新建收藏夹成功但未返回收藏夹 ID")
        }
        mediaId
    }

    /**
     * Adds a single video (`aid`) to a Bilibili cloud favorite folder (`mediaId`).
     */
    suspend fun addVideoToBiliFavFolder(mediaId: Long, aid: Long): Result<Boolean> = runCatching {
        val csrf = http.cookieJar.csrfToken()
        if (csrf.isBlank()) {
            throw BiliApiException(-101, "B 站登录已过期，请重新扫码登录")
        }
        val resp = http.postForm(
            url = "https://api.bilibili.com/x/v3/fav/resource/deal",
            fields = mapOf(
                "rid" to aid.toString(),
                "type" to "2",
                "add_media_ids" to mediaId.toString(),
                "del_media_ids" to "",
                "platform" to "web",
                "csrf" to csrf,
            ),
        )
        val code = resp.int("code", -1)
        when (code) {
            0, 11201 -> true // 0 = added, 11201 = already in folder
            -101 -> throw BiliApiException(-101, "B 站登录已过期，请重新扫码登录")
            else -> throw BiliApiException(code, resp.str("message").ifBlank { "收藏失败（$code）" })
        }
    }

    /**
     * Creates a new Bilibili favorite folder named [folderTitle] and syncs every track from a local
     * playlist into it (preserving display order by inserting in reverse).
     */
    suspend fun syncPlaylistToNewBiliFavFolder(
        folderTitle: String,
        tracks: List<Track>,
        isPrivate: Boolean = false,
        onProgress: (current: Int, total: Int, trackTitle: String) -> Unit = { _, _, _ -> },
    ): Result<BiliFolderSyncReport> = runCatching {
        val safeTitle = folderTitle.trim().ifBlank { "MikuMiku 歌单" }.take(20)
        // Deduplicate by bvid/aid (Bilibili folders store videos at BV/AV level)
        val uniqueTracks = tracks.distinctBy { t ->
            t.bvid.takeIf { it.isNotBlank() } ?: "aid_${t.aid}_${t.uniqueKey}"
        }
        val mediaId = createBiliFavFolder(
            title = safeTitle,
            intro = "由 MikuMiku 歌单同步（共 ${uniqueTracks.size} 首）",
            isPrivate = isPrivate,
        ).getOrThrow()

        var synced = 0
        var skipped = 0
        var failed = 0

        // Bilibili displays most-recently added video first, so insert reversed to preserve playlist order
        val insertOrder = uniqueTracks.asReversed()
        for ((idx, track) in insertOrder.withIndex()) {
            onProgress(idx + 1, insertOrder.size, track.title)
            val resolvedAid = when {
                track.aid > 0L -> track.aid
                track.bvid.isNotBlank() -> AvBvConverter.bvToAv(track.bvid)
                    ?: runCatching { getVideoDetail(track.bvid).aid }.getOrDefault(0L)
                else -> 0L
            }
            if (resolvedAid <= 0L) {
                skipped++
                continue
            }

            var attemptRes = addVideoToBiliFavFolder(mediaId, resolvedAid)
            val err = attemptRes.exceptionOrNull()
            if (err is BiliApiException && (err.code == -412 || err.code == -509)) {
                // Back off briefly on Bilibili rate limit and retry once
                delay(900L)
                attemptRes = addVideoToBiliFavFolder(mediaId, resolvedAid)
            }
            if (attemptRes.isSuccess) {
                synced++
            } else {
                val finalErr = attemptRes.exceptionOrNull()
                if (finalErr is BiliApiException && finalErr.code == -101) {
                    throw finalErr
                }
                failed++
            }
            if (idx < insertOrder.lastIndex) {
                delay(180L)
            }
        }

        BiliFolderSyncReport(
            mediaId = mediaId,
            folderTitle = safeTitle,
            totalTracks = uniqueTracks.size,
            syncedCount = synced,
            skippedCount = skipped,
            failedCount = failed,
        )
    }.onFailure { err ->
        if (err is kotlinx.coroutines.CancellationException) throw err
    }

    /**
     * Posts a real comment to a Bilibili graphic column ([replyType = 12]) or video ([replyType = 1]).
     * Syncs directly to Bilibili and returns the newly created [BiliComment] when present.
     */
    /**
     * Fetches and caches Bilibili's official default Small Yellow-Face (小黄脸) reply emote pack (`ids=1`).
     */
    suspend fun getDefaultBiliEmotes(): List<BiliEmote> {
        if (cachedDefaultEmotes.isNotEmpty()) return cachedDefaultEmotes
        val loaded = runCatching {
            val root = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/emote/package",
                params = mapOf("business" to "reply", "ids" to "1"),
                signed = false,
            )
            val pkg = root["data"].asObj()?.get("packages").asArr()?.firstOrNull().asObj()
            pkg?.get("emote").asArr().orEmpty().mapNotNull { el ->
                val o = el.asObj() ?: return@mapNotNull null
                val text = o.str("text").trim()
                val url = AvBvConverter.normalizeImageUrl(o.str("url"))
                if (text.isNotBlank() && url.isNotBlank()) BiliEmote(text = text, url = url) else null
            }
        }.getOrDefault(emptyList())
        if (loaded.isNotEmpty()) {
            cachedDefaultEmotes = loaded
        }
        return cachedDefaultEmotes
    }

    /**
     * Uploads a local image to Bilibili CDN so it can be attached to a Bilibili comment.
     */
    suspend fun uploadCommentImage(
        bytes: ByteArray,
        mimeType: String = "image/jpeg",
    ): Result<UploadedBiliImage> = runCatching {
        val csrf = http.cookieJar.csrfToken()
        if (csrf.isBlank()) {
            throw BiliApiException(-101, "请先在「我的」页面扫码登录 B 站账号后再发送图片")
        }
        val ext = if (mimeType.contains("png", ignoreCase = true)) "png" else "jpg"
        val resp = http.postMultipart(
            url = "https://api.bilibili.com/x/dynamic/feed/draw/upload_bfs",
            fileFieldName = "file_up",
            fileName = "comment_img.$ext",
            mimeType = mimeType,
            bytes = bytes,
            fields = mapOf(
                "biz" to "new_dyn",
                "category" to "daily",
                "csrf" to csrf,
            ),
        )
        val code = resp.int("code", -1)
        if (code != 0) {
            val msg = when (code) {
                -101 -> "B 站登录已过期，请重新扫码登录"
                else -> resp.str("message").ifBlank { "图片上传失败（$code）" }
            }
            throw BiliApiException(code, msg)
        }
        val data = resp["data"].asObj() ?: throw BiliApiException(-1, "图片上传响应为空")
        val url = AvBvConverter.normalizeImageUrl(data.str("image_url"))
        if (url.isBlank()) throw BiliApiException(-1, "未能获取图片地址")
        val w = data.int("image_width", 800).coerceAtLeast(1)
        val h = data.int("image_height", 800).coerceAtLeast(1)
        val sizeKb = (bytes.size / 1024.0).coerceAtLeast(1.0)
        UploadedBiliImage(url = url, width = w, height = h, sizeKb = sizeKb)
    }

    /**
     * Likes or unlikes a Bilibili Space Dynamic (`dynamic_id`), synced directly to Bilibili.
     */
    suspend fun toggleDynamicLike(dynamicId: String, like: Boolean): Result<Unit> = runCatching {
        val cleanId = dynamicId.trim()
        if (cleanId.isBlank()) throw BiliApiException(-400, "动态 ID 无效")
        val csrf = http.cookieJar.csrfToken()
        if (csrf.isBlank()) {
            throw BiliApiException(-101, "请先在「我的」页面扫码登录 B 站账号后再点赞")
        }
        val resp = http.postForm(
            url = "https://api.vc.bilibili.com/dynamic_like/v1/dynamic_like/thumb",
            fields = mapOf(
                "dynamic_id" to cleanId,
                "up" to if (like) "1" else "2",
                "csrf" to csrf,
            ),
        )
        val code = resp.int("code", -1)
        if (code != 0) {
            val msg = when (code) {
                -101 -> "B 站登录已过期，请重新扫码登录"
                else -> resp.str("message").ifBlank { "动态点赞失败（$code）" }
            }
            throw BiliApiException(code, msg)
        }
    }

    /**
     * Favorites or unfavorites a Bilibili Space Dynamic / Opus post into the user's
     * Bilibili 「收藏夹 → 图文专区」 (`/x/community/cosmo/interface/simple_action`, biz=2, action=3/4).
     * Automatically resolves Opus ID / wrapped CV article fallback when needed.
     */
    suspend fun toggleDynamicFavorite(dynamicId: String, favorite: Boolean): Result<Unit> = runCatching {
        val cleanId = dynamicId.trim()
        if (cleanId.isBlank()) throw BiliApiException(-400, "动态 ID 无效")
        val csrf = http.cookieJar.csrfToken()
        if (csrf.isBlank()) {
            throw BiliApiException(-101, "请先在「我的」页面扫码登录 B 站账号后再收藏")
        }

        suspend fun postCosmoAction(objectId: String): JsonObject {
            val payload = buildJsonObject {
                put(
                    "entity",
                    buildJsonObject {
                        put("object_id_str", objectId)
                        put("type", buildJsonObject { put("biz", 2) })
                    },
                )
                put("action", if (favorite) 3 else 4) // 3 = favorite to Bili 图文收藏夹, 4 = unfavorite
            }.toString()
            return http.postJson(
                url = "https://api.bilibili.com/x/community/cosmo/interface/simple_action?csrf=$csrf",
                jsonBody = payload,
            )
        }

        var resp = postCosmoAction(cleanId)
        var code = resp.int("code", -1)
        if (code == 0) return@runCatching
        if (code == -101) {
            throw BiliApiException(-101, "B 站登录已过期，请重新扫码登录")
        }

        // Fallback 1: resolve canonical opus_id or wrapped cvId from Bilibili's opus/dynamic detail API
        val detailData = runCatching {
            http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/polymer/web-dynamic/v1/opus/detail",
                params = mapOf("id" to cleanId),
                signed = false,
            )["data"].asObj()
        }.getOrNull() ?: runCatching {
            http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/polymer/web-dynamic/v1/detail",
                params = mapOf("id" to cleanId, "features" to "itemOpusStyle"),
                signed = false,
            )["data"].asObj()
        }.getOrNull()

        val itemObj = detailData?.get("item").asObj()
        val resolvedOpusId = itemObj?.str("id_str")?.trim().orEmpty()
        if (resolvedOpusId.isNotBlank() && resolvedOpusId != cleanId) {
            resp = postCosmoAction(resolvedOpusId)
            code = resp.int("code", -1)
            if (code == 0) return@runCatching
        }

        // Fallback 2: if this space dynamic actually wraps a classic cv article (DYNAMIC_TYPE_ARTICLE)
        val basicObj = itemObj?.get("basic").asObj()
        val wrappedCvId = itemObj?.get("modules").asObj()
            ?.get("module_dynamic").asObj()
            ?.get("major").asObj()
            ?.get("article").asObj()
            ?.long("id", 0L)
            ?.takeIf { it > 0L }
            ?: if (basicObj?.int("comment_type", 0) == 12) {
                basicObj.str("rid_str").toLongOrNull()?.takeIf { it > 0L }
            } else {
                null
            }
        if (wrappedCvId != null) {
            toggleArticleFavorite(cvId = wrappedCvId, favorite = favorite).getOrThrow()
            return@runCatching
        }

        val msg = when (code) {
            -101 -> "B 站登录已过期，请重新扫码登录"
            else -> resp.str("message").ifBlank { "同步至 B 站图文收藏夹失败（$code）" }
        }
        throw BiliApiException(code, msg)
    }

    fun isRiskControlActive(): Boolean = http.isInRiskCooldown()

    /**
     * Fetches Bilibili Space Dynamics (图文空间动态) with true cursor pagination (`offset`):
     * 1. The user's own Bilibili following feed (`/x/polymer/web-dynamic/v1/feed/all`) using `offset`
     * 2. Public space dynamics (`/x/polymer/web-dynamic/v1/feed/space`) across a broad rotating pool
     *    of community creators with per-UP `offset` memory so continuous scroll never repeats old posts.
     */
    suspend fun getSpaceDynamicsFeed(
        seedMids: List<Long> = emptyList(),
        page: Int = 1,
        dynamicOffset: String = "",
        spaceCreatorBatchSize: Int = 5,
        includeVideo: Boolean = false,
        includeFollowingFeed: Boolean = true,
        includeTopicFeed: Boolean = true,
        excludeMids: Set<Long> = emptySet(),
        creatorRatios: BiliCreatorPool.BucketRatios = BiliCreatorPool.BucketRatios(),
    ): Pair<List<BiliArticleItem>, String> = coroutineScope {
        val isLoggedIn = http.cookieJar.isLoggedIn()
        val allFeedDeferred = if (isLoggedIn && includeFollowingFeed) {
            async {
                withTimeoutOrNull(2500L) {
                    runCatching {
                        val params = linkedMapOf(
                            "type" to "all",
                            "features" to "itemOpusStyle",
                        )
                        if (dynamicOffset.isNotBlank()) {
                            params["offset"] = dynamicOffset
                        } else {
                            params["page"] = page.coerceAtLeast(1).toString()
                        }
                        val root = http.getBiliJson(
                            baseUrl = "https://api.bilibili.com/x/polymer/web-dynamic/v1/feed/all",
                            params = params,
                            signed = true,
                        )
                        val data = root["data"].asObj()
                        val nextOff = data?.str("offset").orEmpty()
                        val items = data?.get("items").asArr().orEmpty().mapNotNull { el ->
                            parseSpaceDynamicItem(el.asObj(), includeVideo = includeVideo)
                        }
                        items to nextOff
                    }.getOrDefault(emptyList<BiliArticleItem>() to "")
                } ?: (emptyList<BiliArticleItem>() to "")
            }
        } else {
            null
        }

        val poolBatchCount = spaceCreatorBatchSize.coerceIn(2, 6)
        val pickedMids = BiliCreatorPool.pickRotatingBatch(
            preferredMids = seedMids,
            batchSize = poolBatchCount,
            page = page,
            excludeMids = excludeMids,
            ratios = creatorRatios,
        )

        val topicDeferred = async {
            if (!includeTopicFeed || http.isInRiskCooldown()) return@async emptyList<BiliArticleItem>()
            getTopicDynamicsFeed(
                page = page,
                topicBatchSize = if (isLoggedIn) 1 else 2,
                includeVideo = includeVideo,
            )
        }

        val spaceDeferreds = pickedMids.map { mid ->
            async {
                withTimeoutOrNull(2500L) {
                    runCatching {
                        val params = linkedMapOf(
                            "host_mid" to mid.toString(),
                            "features" to "itemOpusStyle",
                        )
                        // Always continue from the last persisted per-UP cursor so refreshes don't replay the newest 6 posts
                        val savedOffset = spaceDynamicOffsets[mid].orEmpty()
                        if (savedOffset.isNotBlank()) {
                            params["offset"] = savedOffset
                        }
                        val root = http.getBiliJson(
                            baseUrl = "https://api.bilibili.com/x/polymer/web-dynamic/v1/feed/space",
                            params = params,
                            signed = true,
                        )
                        val data = root["data"].asObj()
                        val hasMoreSpace = data?.bool("has_more", true) ?: false
                        val nextSpaceOffset = data?.str("offset").orEmpty()
                        if (hasMoreSpace && nextSpaceOffset.isNotBlank() && nextSpaceOffset != savedOffset && nextSpaceOffset != "0") {
                            spaceDynamicOffsets[mid] = nextSpaceOffset
                        } else if (!hasMoreSpace || nextSpaceOffset.isBlank() || nextSpaceOffset == savedOffset) {
                            spaceDynamicOffsets.remove(mid)
                        }
                        data?.get("items").asArr().orEmpty()
                            .mapNotNull { el ->
                                val itemObj = el.asObj()
                                harvestTopicFromDynamicObj(itemObj)
                                parseSpaceDynamicItem(itemObj, includeVideo = includeVideo)
                            }
                            .take(6)
                    }.getOrElse {
                        BiliCreatorPool.recordRequestFailure(mid)
                        emptyList()
                    }
                } ?: run {
                    BiliCreatorPool.recordRequestFailure(mid)
                    emptyList()
                }
            }
        }

        val (allItems, nextOffset) = allFeedDeferred?.await() ?: (emptyList<BiliArticleItem>() to "")
        val topicItems = topicDeferred.await()
        val merged = buildList {
            addAll(allItems)
            addAll(topicItems)
            spaceDeferreds.forEach { addAll(it.await()) }
        }.distinctBy { it.dynamicId.ifBlank { it.id.toString() } }

        // Passively record active authors into BiliCreatorPool for future rotating discovery
        BiliCreatorPool.harvest(merged.mapNotNull { it.authorMid.takeIf { m -> m > 0L } }, tag = "dynamic")

        // Guest fallback: if both topic dynamics and space dynamics yielded empty, fall back to randomized community columns
        if (merged.isEmpty() && !isLoggedIn) {
            val guestCids = listOf(0, 3, 1, 2, 17).shuffled().take(2)
            val guestFallback = guestCids.map { cid ->
                async {
                    runCatching {
                        getArticleRecommends(
                            cid = cid,
                            page = (1..10).random(),
                            pageSize = 20,
                            sort = listOf(0, 1, 2).random(),
                        )
                    }.getOrDefault(emptyList())
                }
            }.flatMap { it.await() }
                .distinctBy { it.id }
                .shuffled()
                .map { item ->
                    item.copy(
                        categoryName = item.categoryName.ifBlank { "社区动态" },
                        aiTag = item.aiTag.ifBlank { "随机漫游" },
                    )
                }
            return@coroutineScope guestFallback to ""
        }
        merged to nextOffset
    }

    private fun harvestTopicFromDynamicObj(obj: JsonObject?) {
        val modules = obj?.get("modules")?.asObj() ?: return
        val topicObj = modules["module_dynamic"]?.asObj()?.get("topic")?.asObj() ?: return
        val tid = topicObj.long("id")
        val name = topicObj.str("name").trim()
        if (tid > 0L && name.isNotBlank()) {
            val authorObj = modules["module_author"]?.asObj()
            val authorMid = authorObj?.long("mid") ?: 0L
            val pubTs = authorObj?.long("pub_ts") ?: 0L
            if (discoveredTopicIds.size < 64) {
                discoveredTopicIds.putIfAbsent(tid, name)
            }
            com.bilipure.music.core.posts.TopicDiscoveryPool.observe(
                id = tid,
                name = name,
                useful = true,
                authorMid = authorMid,
                publishTimeSec = pubTs,
            )
        }
    }

    /**
     * Fetches everyday Bilibili users' public graphic/text space dynamics from verified active
     * Bilibili Topic Feeds (`/x/topic/web/details/cards` on `api.bilibili.com`, `sort_by=3`).
     * Works both logged-in and in guest mode, with per-topic cursor pagination and strict politeness caps.
     *
     * Round 3 Upgrade:
     * - Merges dynamically discovered real topics from [TopicDiscoveryPool] into EVERY category branch
     *   (never confined to the default `else` branch).
     * - Uses 5-bucket weighted selection & evaluates real post-level quality metrics (not just HTTP 200).
     */
    suspend fun getTopicDynamicsFeed(
        page: Int = 1,
        topicBatchSize: Int = 1,
        categoryHint: String = "",
        includeVideo: Boolean = false,
        interestKeywords: List<String> = emptyList(),
        accountTopicPrefs: Map<String, Double> = emptyMap(),
    ): List<BiliArticleItem> = coroutineScope {
        if (http.isInRiskCooldown()) return@coroutineScope emptyList()

        val normHint = categoryHint.trim().lowercase()
        // Live-verified active Bilibili community topics (all checked against /x/topic/web/details/top & /cards sort_by=3)
        val seedTopics: List<Pair<Long, String>> = when (normHint) {
            "game" -> listOf(
                1106519L to "游戏社区",
                4195L to "抽卡讨论",
                9999L to "手办返图",
                66571L to "Top1游戏讨论",
                5024L to "游戏趣闻",
            )
            "daily" -> listOf(
                1122439L to "日常分享",
                10001L to "职场前辈有话说",
                1161909L to "猫猫日常",
                1284526L to "美食挑战赛",
                1270615L to "萌宠日常",
                296661L to "微波炉美食",
            )
            "visual" -> listOf(
                1202322L to "摄影师聊摄影",
                1230144L to "KiMa摄影社",
                1017793L to "彩铅手绘画",
                9999L to "手办返图",
                1161909L to "猫猫日常",
                1284526L to "美食挑战赛",
            )
            "tech" -> listOf(
                1082031L to "AI研究所",
                1202322L to "摄影师聊摄影",
                1175115L to "学习方法经验",
                10001L to "职场前辈有话说",
            )
            "knowledge" -> listOf(
                1175115L to "学习方法经验",
                1082031L to "AI研究所",
                10001L to "职场前辈有话说",
                1202322L to "摄影师聊摄影",
            )
            "music", "discussion" -> listOf(
                1122439L to "日常分享",
                10001L to "职场前辈有话说",
                1082031L to "AI研究所",
                1175115L to "学习方法经验",
                1202322L to "摄影师聊摄影",
            )
            else -> listOf(
                1122439L to "日常分享",
                1082031L to "AI研究所",
                1175115L to "学习方法经验",
                10001L to "职场前辈有话说",
                1202322L to "摄影师聊摄影",
                1161909L to "猫猫日常",
                1284526L to "美食挑战赛",
                1106519L to "游戏社区",
                1230144L to "KiMa摄影社",
                1017793L to "彩铅手绘画",
                9999L to "手办返图",
                66571L to "Top1游戏讨论",
                296661L to "微波炉美食",
            )
        }

        // Merge dynamically discovered real topics matching THIS category (works in EVERY branch!)
        val discoveredForCategory = com.bilipure.music.core.posts.TopicDiscoveryPool.discoveredPairsForCategory(
            category = normHint,
            limit = 8,
            interestKeywords = interestKeywords,
            accountTopicPrefs = accountTopicPrefs,
        )
        val liveSessionDiscovered = discoveredTopicIds.entries
            .filter { (_, name) ->
                normHint.isBlank() || com.bilipure.music.core.posts.TopicDiscoveryPool.inferCategory(name) == normHint
            }
            .take(8)
            .map { it.key to it.value }

        val verifiedTopics = (discoveredForCategory + liveSessionDiscovered + seedTopics).distinctBy { it.first }
        if (verifiedTopics.isEmpty()) return@coroutineScope emptyList()

        val count = topicBatchSize.coerceIn(1, 2)
        val chosen = com.bilipure.music.core.posts.TopicDiscoveryPool.selectTopics(
            candidates = verifiedTopics,
            count = count,
            page = page,
            interestKeywords = interestKeywords,
            accountTopicPrefs = accountTopicPrefs,
        )
        val owner = http.cookieJar.dedeUserId()

        val items = chosen.map { (tid, label) ->
            async {
                withTimeoutOrNull(3_000L) {
                    runCatching {
                        val savedOffset = topicDynamicOffsets[tid].orEmpty()
                        val reqKey = com.bilipure.music.core.posts.PostRequestCoalescer.key(
                            ownerMid = owner,
                            endpoint = "topic_cards",
                            params = "$tid:$includeVideo",
                            cursor = savedOffset,
                        )
                        postRequests.run(reqKey) {
                            val params = linkedMapOf(
                                "topic_id" to tid.toString(),
                                "sort_by" to "3",
                                "page_size" to "20",
                                "source" to "Web",
                                "features" to "itemOpusStyle",
                            )
                            if (savedOffset.isNotBlank()) {
                                params["offset"] = savedOffset
                            }
                            val root = http.getBiliJson(
                                baseUrl = "https://api.bilibili.com/x/topic/web/details/cards",
                                params = params,
                                signed = false,
                            )
                            val cardList = root["data"].asObj()?.get("topic_card_list").asObj() ?: return@run emptyList()
                            val hasMoreTopic = cardList.bool("has_more", false)
                            val nextOff = cardList.str("offset")
                            if (hasMoreTopic && nextOff.isNotBlank() && nextOff != savedOffset && nextOff != "0") {
                                topicDynamicOffsets[tid] = nextOff
                            } else {
                                topicDynamicOffsets.remove(tid)
                            }
                            val rawParsed = cardList["items"].asArr().orEmpty().mapNotNull { el ->
                                val dynObj = el.asObj()?.get("dynamic_card_item").asObj() ?: return@mapNotNull null
                                harvestTopicFromDynamicObj(dynObj)
                                parseSpaceDynamicItem(dynObj, includeVideo = includeVideo)?.let { parsed ->
                                    parsed.copy(
                                        categoryName = parsed.categoryName.ifBlank { label },
                                        aiTag = parsed.aiTag.ifBlank { label },
                                    )
                                }
                            }
                            val seenKeys = HashSet<String>()
                            val evaluated = ArrayList<com.bilipure.music.core.posts.TopicDiscoveryPool.EvaluatedTopicPost>(rawParsed.size)
                            val distinctParsed = ArrayList<BiliArticleItem>(10)
                            for (raw in rawParsed) {
                                val k = raw.dynamicId.ifBlank { raw.id.toString() }
                                val isDup = !seenKeys.add(k)
                                val classified = com.bilipure.music.core.posts.SocialPostClassifier.classify(
                                    item = raw,
                                    source = com.bilipure.music.core.posts.PostSource.DAILY,
                                )
                                val q = com.bilipure.music.core.posts.PostQualityScorer.score(classified)
                                evaluated += com.bilipure.music.core.posts.TopicDiscoveryPool.EvaluatedTopicPost(
                                    authorMid = raw.authorMid,
                                    useful = q.tier != com.bilipure.music.core.posts.PostQualityScorer.ContentTier.C && q.contentQuality >= 0.45,
                                    highQuality = q.tier == com.bilipure.music.core.posts.PostQualityScorer.ContentTier.S ||
                                        q.tier == com.bilipure.music.core.posts.PostQualityScorer.ContentTier.A,
                                    original = !classified.isPlainForwardWithoutComment && q.originality >= 0.65,
                                    marketing = q.tier == com.bilipure.music.core.posts.PostQualityScorer.ContentTier.C || q.risk >= 0.40,
                                    duplicate = isDup,
                                    publishTimeSec = raw.publishTimeSec,
                                )
                                if (!isDup && distinctParsed.size < 10) {
                                    distinctParsed += raw
                                }
                            }
                            com.bilipure.music.core.posts.TopicDiscoveryPool.recordTopicBatch(
                                id = tid,
                                name = label,
                                posts = evaluated,
                                categoryHint = normHint,
                                recallSucceeded = distinctParsed.isNotEmpty(),
                            )
                            distinctParsed
                        }
                    }.getOrDefault(emptyList())
                }.orEmpty()
            }
        }.flatMap { it.await() }
            .distinctBy { it.dynamicId.ifBlank { it.id.toString() } }

        BiliCreatorPool.harvest(items.mapNotNull { it.authorMid.takeIf { m -> m > 0L } }, tag = normHint.ifBlank { "topic" })
        items
    }

    suspend fun followingPage(offset: String): Pair<List<BiliArticleItem>, String> {
        if (http.isInRiskCooldown()) return emptyList<BiliArticleItem>() to offset
        val owner = http.cookieJar.dedeUserId()
        val key = com.bilipure.music.core.posts.PostRequestCoalescer.key(owner, "following", "all", offset)
        return postRequests.run(key) {
            val params = linkedMapOf("type" to "all", "features" to "itemOpusStyle")
            if (offset.isNotBlank()) params["offset"] = offset
            val root = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/polymer/web-dynamic/v1/feed/all",
                params = params, signed = true,
            )
            val data = requireNotNull(root["data"].asObj())
            val next = data.str("offset").takeIf { data.bool("has_more", true) && it != offset && it != "0" }.orEmpty()
            data["items"].asArr().orEmpty().mapNotNull { el ->
                val obj = el.asObj() ?: return@mapNotNull null
                harvestTopicFromDynamicObj(obj)
                val author = obj["modules"].asObj()?.get("module_author").asObj()
                val authorType = author?.str("type").orEmpty()
                val authorMid = author?.long("mid") ?: 0L
                val followingField = author?.get("following")?.toString()?.trim('"')
                if (followingField == "false" || authorType == "AUTHOR_TYPE_PGC" || authorType == "AUTHOR_TYPE_AD") {
                    null
                } else {
                    // Never assume missing `following` field is followed unless it's explicitly true or user's own post
                    val explicitFollowed = followingField == "true" || (owner > 0L && authorMid == owner)
                    parseSpaceDynamicItem(obj, includeVideo = true)?.copy(isAuthorFollowed = explicitFollowed)
                }
            } to next
        }
    }

    /**
     * Strict historical supplement for 「只看关注」:
     * Fetches older dynamics ONLY from confirmed followed creator MIDs (NEVER falls back to public/stranger mids),
     * preserving true original `publishTimeSec` and marking `isAuthorFollowed = true`.
     */
    suspend fun getFollowedCreatorsSpaceHistory(
        followedMids: List<Long>,
        page: Int = 1,
        excludeIds: Set<Long> = emptySet(),
    ): List<BiliArticleItem> = coroutineScope {
        val cleanMids = followedMids.filter { it > 0L }.distinct()
        if (cleanMids.isEmpty() || !http.cookieJar.isLoggedIn()) return@coroutineScope emptyList()
        val batchSize = 5.coerceAtMost(cleanMids.size)
        val startIdx = ((page - 1).coerceAtLeast(0) * batchSize) % cleanMids.size
        val picked = (0 until batchSize).map { cleanMids[(startIdx + it) % cleanMids.size] }.distinct()
        picked.map { mid ->
            async {
                withTimeoutOrNull(3_000L) {
                    runCatching {
                        val params = linkedMapOf(
                            "host_mid" to mid.toString(),
                            "features" to "itemOpusStyle",
                        )
                        val savedOffset = if (page > 1) followingHistoryOffsets[mid].orEmpty() else ""
                        if (savedOffset.isNotBlank()) params["offset"] = savedOffset
                        val root = http.getBiliJson(
                            baseUrl = "https://api.bilibili.com/x/polymer/web-dynamic/v1/feed/space",
                            params = params,
                            signed = true,
                        )
                        val data = root["data"].asObj()
                        val nextSpaceOffset = data?.str("offset").orEmpty()
                        if (nextSpaceOffset.isNotBlank()) {
                            followingHistoryOffsets[mid] = nextSpaceOffset
                        }
                        data?.get("items").asArr().orEmpty()
                            .mapNotNull { el -> parseSpaceDynamicItem(el.asObj(), includeVideo = true) }
                            .map { it.copy(isAuthorFollowed = true, isSupplementalDynamic = true) }
                            .take(6)
                    }.getOrElse {
                        BiliCreatorPool.recordRequestFailure(mid)
                        emptyList()
                    }
                } ?: run {
                    BiliCreatorPool.recordRequestFailure(mid)
                    emptyList()
                }
            }
        }.flatMap { it.await() }
            .filterNot { it.id in excludeIds }
            .distinctBy { it.dynamicId.ifBlank { it.id.toString() } }
            .sortedByDescending { it.publishTimeSec }
    }

    /**
     * Bounded batch avatar resolver so the 2F social feed warms missing author avatars
     * in one controlled batch instead of firing uncontrolled per-item card requests.
     */
    suspend fun batchResolveAuthorFaces(mids: List<Long>): Map<Long, String> = coroutineScope {
        val uniqueMids = mids.filter { it > 0L }.distinct()
        if (uniqueMids.isEmpty()) return@coroutineScope emptyMap()
        val result = LinkedHashMap<Long, String>()
        val missing = ArrayList<Long>()
        for (mid in uniqueMids) {
            val cached = cachedAuthorFace(0L, mid)
            if (cached.isNotBlank()) {
                result[mid] = cached
            } else {
                missing += mid
            }
        }
        if (missing.isEmpty() || isRiskControlActive()) return@coroutineScope result
        missing.take(6).map { mid ->
            async {
                avatarLookup.withPermit {
                    withTimeoutOrNull(2_500L) {
                        val face = runCatching { fetchUserCardBrief(mid)?.face.orEmpty() }.getOrDefault("")
                        if (face.isNotBlank()) mid to AvBvConverter.normalizeImageUrl(face) else null
                    }
                }
            }
        }.mapNotNull { it.await() }.forEach { (mid, face) ->
            result[mid] = face
        }
        result
    }

    /**
     * Supplements the Space Dynamics tab with older/historical dynamics (both graphic posts and videos)
     * from followed creators' spaces and curated creators when latest following dynamics are sparse or exhausted.
     */
    suspend fun getSupplementalSpaceDynamics(
        seedMids: List<Long> = emptyList(),
        page: Int = 1,
        excludeIds: Set<Long> = emptySet(),
    ): List<BiliArticleItem> {
        val (raw, _) = getSpaceDynamicsFeed(
            seedMids = seedMids,
            page = page.coerceAtLeast(1),
            dynamicOffset = "",
            spaceCreatorBatchSize = 5,
            includeVideo = true,
        )
        return raw
            .filterNot { it.id in excludeIds }
            .distinctBy { it.dynamicId.ifBlank { it.id.toString() } }
            .sortedByDescending { it.publishTimeSec }
            .map { item ->
                item.copy(
                    isSupplementalDynamic = true,
                    aiTag = item.aiTag.ifBlank { "往期动态推荐" },
                )
            }
    }

    private fun parseBiliStatCount(raw: String?): Long {
        val s = raw.orEmpty().trim()
        if (s.isBlank() || s == "-") return 0L
        s.toLongOrNull()?.let { return it }
        return when {
            s.endsWith("万") -> ((s.removeSuffix("万").toDoubleOrNull() ?: 0.0) * 10_000.0).toLong()
            s.endsWith("亿") -> ((s.removeSuffix("亿").toDoubleOrNull() ?: 0.0) * 100_000_000.0).toLong()
            else -> s.filter { it.isDigit() }.toLongOrNull() ?: 0L
        }
    }

    private fun parseSpaceDynamicItem(obj: JsonObject?, includeVideo: Boolean = false): BiliArticleItem? {
        if (obj == null) return null
        val dynType = obj.str("type")
        // Keep genuine graphic/text/opus/article space dynamics; include video uploads when requested
        val allowed = setOf(
            "DYNAMIC_TYPE_DRAW",
            "DYNAMIC_TYPE_WORD",
            "DYNAMIC_TYPE_ARTICLE",
            "DYNAMIC_TYPE_FORWARD",
        )
        if (dynType !in allowed && !(includeVideo && dynType == "DYNAMIC_TYPE_AV")) return null
        val idStr = obj.str("id_str").trim()
        val idLong = idStr.toLongOrNull() ?: return null

        val modules = obj["modules"].asObj() ?: return null
        val author = modules["module_author"].asObj()
        val dyn = modules["module_dynamic"].asObj()
        val stat = modules["module_stat"].asObj()
        val basic = obj["basic"].asObj()

        val authorName = author?.str("name").orEmpty().ifBlank { "B站用户" }
        val authorMid = author?.long("mid") ?: 0L
        val authorFace = AvBvConverter.normalizeImageUrl(author?.str("face"))
        if (authorMid > 0L && authorFace.isNotBlank() && userCardCache[authorMid]?.face.isNullOrBlank()) {
            val prev = userCardCache[authorMid]
            userCardCache[authorMid] = UserCardBrief(
                level = prev?.level ?: 0,
                face = authorFace,
                pendantUrl = prev?.pendantUrl.orEmpty(),
                officialType = prev?.officialType ?: -1,
            )
        }
        val authorPendant = AvBvConverter.normalizeImageUrl(author?.get("pendant").asObj()?.str("image"))
        val authorOfficialType = author?.get("official_verify").asObj()?.int("type", -1) ?: -1
        val pubTs = author?.long("pub_ts") ?: 0L
        val pubAction = author?.str("pub_action").orEmpty().trim()

        val major = dyn?.get("major").asObj()
        val video = major?.get("archive").asObj()?.takeIf { dynType == "DYNAMIC_TYPE_AV" }
        val bvid = video?.str("bvid").orEmpty()
        if (dynType == "DYNAMIC_TYPE_AV" && !bvid.startsWith("BV")) return null
        val opus = major?.get("opus").asObj()
        val draw = major?.get("draw").asObj()
        val articleMajor = major?.get("article").asObj()

        val isForward = dynType == "DYNAMIC_TYPE_FORWARD"
        val origObj = obj["orig"].asObj()
        val origType = origObj?.str("type").orEmpty()
        val origModules = origObj?.get("modules").asObj()
        val origAuthor = origModules?.get("module_author").asObj()
        val origAuthorName = origAuthor?.str("name").orEmpty().trim()
        val origAuthorMid = origAuthor?.long("mid") ?: 0L
        val origAuthorAvatar = AvBvConverter.normalizeImageUrl(origAuthor?.str("face"))
        if (origAuthorMid > 0L && origAuthorAvatar.isNotBlank() && userCardCache[origAuthorMid]?.face.isNullOrBlank()) {
            val prev = userCardCache[origAuthorMid]
            userCardCache[origAuthorMid] = UserCardBrief(
                level = prev?.level ?: 0,
                face = origAuthorAvatar,
                pendantUrl = prev?.pendantUrl.orEmpty(),
                officialType = prev?.officialType ?: -1,
            )
        }
        val origPublishTimeSec = origAuthor?.long("pub_ts") ?: 0L
        val origDyn = origModules?.get("module_dynamic").asObj()
        val origMajor = origDyn?.get("major").asObj()
        val origOpus = origMajor?.get("opus").asObj()
        val origDraw = origMajor?.get("draw").asObj()
        val origArchive = origMajor?.get("archive").asObj()
        val origArticle = origMajor?.get("article").asObj()
        val origUnavailable = isForward && (
            origObj == null ||
                origType == "DYNAMIC_TYPE_NONE" ||
                origMajor?.get("none") != null
            )

        val ownDesc = dyn?.get("desc").asObj()?.str("text").orEmpty()
            .ifBlank { opus?.get("summary").asObj()?.str("text").orEmpty() }
            .ifBlank { articleMajor?.str("desc").orEmpty() }
            .trim()
        val origTitle = origArchive?.str("title").orEmpty()
            .ifBlank { origOpus?.str("title").orEmpty() }
            .ifBlank { origArticle?.str("title").orEmpty() }
            .trim()
        val origDesc = origDyn?.get("desc").asObj()?.str("text").orEmpty()
            .ifBlank { origOpus?.get("summary").asObj()?.str("text").orEmpty() }
            .ifBlank { origArticle?.str("desc").orEmpty() }
            .ifBlank { origArchive?.str("desc").orEmpty() }
            .ifBlank { origTitle }
            .trim()
        val origVideoBvid = origArchive?.str("bvid").orEmpty().trim()
        val origVideoDuration = origArchive?.str("duration_text").orEmpty().trim()
        val origImages = buildList {
            AvBvConverter.normalizeImageUrl(origArchive?.str("cover")).takeIf { it.isNotBlank() }?.let { add(it) }
            origOpus?.get("pics").asArr().orEmpty().forEach { picEl ->
                AvBvConverter.normalizeImageUrl(picEl.asObj()?.str("url")).takeIf { it.isNotBlank() }?.let { add(it) }
            }
            origDraw?.get("items").asArr().orEmpty().forEach { picEl ->
                AvBvConverter.normalizeImageUrl(picEl.asObj()?.str("src")).takeIf { it.isNotBlank() }?.let { add(it) }
            }
            origArticle?.get("covers").asArr().orEmpty().forEach { picEl ->
                runCatching { picEl.toString().trim('"') }.getOrNull()
                    ?.let { AvBvConverter.normalizeImageUrl(it) }
                    ?.takeIf { it.isNotBlank() }
                    ?.let { add(it) }
            }
        }.distinct()

        val rawDesc = if (isForward && origDesc.isNotBlank()) {
            val prefix = if (origAuthorName.isNotBlank()) "//@$origAuthorName: $origDesc" else origDesc
            if (ownDesc.isNotBlank()) "$ownDesc\n$prefix" else prefix
        } else {
            ownDesc
        }
        val opusTitle = video?.str("title").orEmpty().ifBlank { opus?.str("title").orEmpty() }
            .ifBlank { articleMajor?.str("title").orEmpty() }
            .ifBlank { if (isForward) origTitle else "" }
            .trim()

        val (videoEffW, videoEffH) = extractEffectiveDimension(video?.get("dimension").asObj())
        if (videoEffW > 0 && videoEffH > 0 && bvid.isNotBlank()) {
            videoAspectCache[bvid] = (videoEffW.toFloat() / videoEffH.toFloat()).coerceIn(0.25f, 4.0f)
        }
        val imgDims = ArrayList<String>()
        val imgs = buildList {
            val videoCover = AvBvConverter.normalizeImageUrl(video?.str("cover"))
            if (videoCover.isNotBlank()) {
                add(videoCover)
                imgDims += if (videoEffW > 0 && videoEffH > 0) "${videoEffW}x${videoEffH}" else ""
            }
            opus?.get("pics").asArr().orEmpty().forEach { picEl ->
                val pObj = picEl.asObj()
                val u = AvBvConverter.normalizeImageUrl(pObj?.str("url"))
                if (u.isNotBlank()) {
                    add(u)
                    val pw = pObj?.int("width", 0) ?: 0
                    val ph = pObj?.int("height", 0) ?: 0
                    imgDims += if (pw > 0 && ph > 0) "${pw}x${ph}" else ""
                }
            }
            draw?.get("items").asArr().orEmpty().forEach { picEl ->
                val pObj = picEl.asObj()
                val u = AvBvConverter.normalizeImageUrl(pObj?.str("src"))
                if (u.isNotBlank()) {
                    add(u)
                    val pw = pObj?.int("width", 0) ?: 0
                    val ph = pObj?.int("height", 0) ?: 0
                    imgDims += if (pw > 0 && ph > 0) "${pw}x${ph}" else ""
                }
            }
            articleMajor?.get("covers").asArr().orEmpty().forEach { picEl ->
                runCatching { picEl.toString().trim('"') }.getOrNull()
                    ?.let { AvBvConverter.normalizeImageUrl(it) }
                    ?.takeIf { it.isNotBlank() }
                    ?.let {
                        add(it)
                        imgDims += ""
                    }
            }
            if (isEmpty() && isForward) {
                origImages.forEach {
                    add(it)
                    imgDims += ""
                }
            }
        }
        val dedupImgs = ArrayList<String>(imgs.size)
        val dedupDims = ArrayList<String>(imgs.size)
        val seenImg = HashSet<String>()
        imgs.forEachIndexed { idx, url ->
            if (seenImg.add(url)) {
                dedupImgs += url
                dedupDims += imgDims.getOrElse(idx) { "" }
            }
        }

        // Must have meaningful text, images, or forward content
        if (opusTitle.isBlank() && rawDesc.length < 2 && dedupImgs.isEmpty() && !origUnavailable) return null

        val firstLine = rawDesc.lineSequence().map { it.trim() }.firstOrNull { it.isNotBlank() }.orEmpty()
        val isSynthesizedTitle = opusTitle.isBlank()
        val title = opusTitle.ifBlank {
            if (firstLine.length > 34) firstLine.take(34) + "…" else firstLine
        }.ifBlank { "${authorName}的图文动态" }

        val summary = if (opusTitle.isNotBlank()) {
            rawDesc.replace(Regex("\\s+"), " ").trim()
        } else {
            val rest = rawDesc.removePrefix(firstLine).replace(Regex("\\s+"), " ").trim()
            rest.ifBlank { rawDesc.replace(Regex("\\s+"), " ").trim() }
        }

        val topicName = dyn?.get("topic").asObj()?.str("name").orEmpty().trim()
        val commentType = basic?.int("comment_type", 11) ?: 11
        val commentOid = basic?.str("comment_id_str")?.toLongOrNull() ?: idLong
        val likeObj = stat?.get("like").asObj()
        val commentObj = stat?.get("comment").asObj()
        val favObj = stat?.get("favorite").asObj()
        val videoStat = video?.get("stat").asObj()
        val videoDurationText = video?.str("duration_text").orEmpty().trim()
        val videoPlayCount = parseBiliStatCount(videoStat?.str("play"))
        val videoDanmakuCount = parseBiliStatCount(videoStat?.str("danmaku"))
        val isVideoPortrait = videoEffH > videoEffW && videoEffW > 0

        val origContentId = origObj?.str("id_str").orEmpty().trim().ifBlank {
            origVideoBvid.ifBlank {
                origArticle?.long("id", 0L)?.takeIf { it > 0L }?.toString().orEmpty()
            }
        }

        return BiliArticleItem(
            id = idLong,
            title = title,
            summary = cleanArticleSummary(summary),
            coverUrl = dedupImgs.firstOrNull().orEmpty(),
            imageUrls = dedupImgs,
            authorName = authorName,
            authorMid = authorMid,
            authorAvatar = authorFace,
            authorPendantUrl = authorPendant,
            authorOfficialType = authorOfficialType,
            categoryName = topicName.ifBlank { "空间动态" },
            viewCount = videoPlayCount,
            likeCount = likeObj?.long("count") ?: 0L,
            replyCount = commentObj?.long("count") ?: 0L,
            favoriteCount = favObj?.long("count") ?: 0L,
            publishTimeSec = pubTs,
            isOriginal = !isForward,
            tags = if (topicName.isNotBlank()) listOf(topicName) else emptyList(),
            isLiked = likeObj?.bool("status", false) == true,
            isFavorited = favObj?.bool("status", false) == true,
            isAuthorFollowed = author?.bool("following", false) == true,
            dynamicId = idStr,
            origContentId = origContentId,
            commentOid = commentOid,
            commentType = commentType,
            fullBodyText = rawDesc,
            dynamicBvid = bvid,
            videoDurationText = videoDurationText,
            danmakuCount = videoDanmakuCount,
            pubActionText = pubAction,
            isSynthesizedTitle = isSynthesizedTitle,
            isForwardDynamic = isForward,
            forwardCommentText = ownDesc,
            origAuthorName = origAuthorName,
            origAuthorMid = origAuthorMid,
            origAuthorAvatar = origAuthorAvatar,
            origPublishTimeSec = origPublishTimeSec,
            origTitle = origTitle,
            origBodyText = origDesc,
            origImageUrls = origImages,
            origVideoBvid = origVideoBvid,
            origVideoDurationText = origVideoDuration,
            origUnavailable = origUnavailable,
            imageDimensions = dedupDims,
            isVideoPortrait = isVideoPortrait,
        )
    }

    suspend fun postComment(
        oid: Long,
        message: String,
        replyType: Int = 12,
        rootRpid: Long = 0L,
        parentRpid: Long = 0L,
        pictures: List<UploadedBiliImage> = emptyList(),
    ): Result<BiliComment?> = runCatching {
        val cleanMsg = message.trim()
        if (cleanMsg.isBlank() && pictures.isEmpty()) throw BiliApiException(-400, "评论内容不能为空")
        val csrf = http.cookieJar.csrfToken()
        if (csrf.isBlank()) {
            throw BiliApiException(-101, "请先在「我的」页面扫码登录 B 站账号后再发表评论")
        }
        val fields = linkedMapOf(
            "type" to replyType.toString(),
            "oid" to oid.toString(),
            "message" to cleanMsg.ifBlank { "[图片]" },
            "plat" to "1",
            "csrf" to csrf,
        )
        if (rootRpid > 0L) fields["root"] = rootRpid.toString()
        if (parentRpid > 0L) fields["parent"] = parentRpid.toString()
        if (pictures.isNotEmpty()) {
            val picJson = buildJsonArray {
                pictures.forEach { pic ->
                    add(
                        buildJsonObject {
                            put("img_src", pic.url)
                            put("img_width", pic.width)
                            put("img_height", pic.height)
                            put("img_size", pic.sizeKb)
                        }
                    )
                }
            }.toString()
            fields["pictures"] = picJson
        }
        val resp = http.postForm(
            url = "https://api.bilibili.com/x/v2/reply/add",
            fields = fields,
        )
        val code = resp.int("code", -1)
        if (code != 0) {
            val msg = when (code) {
                -101 -> "B 站登录已过期，请重新扫码登录"
                12002 -> "该专栏评论区已关闭"
                12015 -> "需要验证码校验，请前往 B 站 App 评论"
                else -> resp.str("message").ifBlank { "发表评论失败（$code）" }
            }
            throw BiliApiException(code, msg)
        }
        val replyObj = resp["data"].asObj()?.get("reply").asObj()
        if (replyObj != null) parseComment(replyObj, oid, upperMid = 0L, isPinned = false) else null
    }

    private fun parseComment(
        obj: JsonObject,
        aid: Long,
        upperMid: Long,
        isPinned: Boolean,
    ): BiliComment? {
        val rpid = obj.long("rpid")
        val contentObj = obj["content"].asObj() ?: return null
        val msg = contentObj.str("message").trim()
        if (msg.isBlank()) return null

        val member = obj["member"].asObj()
        val memberMid = member?.str("mid")?.toLongOrNull() ?: member?.long("mid") ?: 0L
        val level = member?.get("level_info").asObj()?.int("current_level", 0) ?: 0
        val control = obj["reply_control"].asObj()
        val ctimeSec = obj.long("ctime")
        val timeDesc = if (ctimeSec > 0L) formatRelativeTime(ctimeSec) else control?.str("time_desc").orEmpty()
        val location = control?.str("location").orEmpty().removePrefix("IP属地：").trim()

        val inlineSubs = obj["replies"].asArr().orEmpty().mapNotNull { subEl ->
            subEl.asObj()?.let { parseComment(it, aid, upperMid, isPinned = false) }
        }
        val pictures = contentObj["pictures"].asArr().orEmpty().mapNotNull { picEl ->
            val src = picEl.asObj()?.str("img_src").orEmpty()
            AvBvConverter.normalizeImageUrl(src).takeIf { it.isNotBlank() }
        }.take(3)

        return BiliComment(
            rpid = rpid,
            aid = aid,
            userName = member?.str("uname").orEmpty().ifBlank { "B站用户" },
            userAvatar = AvBvConverter.normalizeImageUrl(member?.str("avatar")),
            userLevel = level,
            isUpAuthor = upperMid > 0L && memberMid == upperMid,
            isPinned = isPinned,
            message = msg,
            likeCount = obj.long("like"),
            replyCount = obj.int("rcount"),
            timeDesc = timeDesc,
            location = location,
            isLiked = obj.int("action", 0) == 1,
            pictures = pictures,
            subReplies = inlineSubs,
        )
    }

    private fun formatRelativeTime(ctimeSec: Long): String {
        if (ctimeSec <= 0L) return ""
        val diffSec = (System.currentTimeMillis() / 1000L - ctimeSec).coerceAtLeast(0L)
        return when {
            diffSec < 60L -> "刚刚"
            diffSec < 3600L -> "${diffSec / 60L}分钟前"
            diffSec < 86400L -> "${diffSec / 3600L}小时前"
            diffSec < 30L * 86400L -> "${diffSec / 86400L}天前"
            diffSec < 365L * 86400L -> "${(diffSec / (30L * 86400L)).coerceIn(1L, 11L)}个月前"
            else -> "${diffSec / (365L * 86400L)}年前"
        }
    }

    private fun parseArchiveList(arr: JsonArray): List<Track> = arr.mapNotNull { el ->
        val obj = el.asObj() ?: return@mapNotNull null
        val bvid = obj.str("bvid")
        if (bvid.isBlank()) return@mapNotNull null
        val rawTitle = TitleCleaner.stripHtml(obj.str("title"))
        val cleaned = TitleCleaner.clean(rawTitle)
        val owner = obj["owner"].asObj()
        val stat = obj["stat"].asObj()
        val mid = owner?.long("mid") ?: 0L
        Track(
            bvid = bvid,
            cid = obj.long("cid"),
            aid = obj.long("aid"),
            title = rawTitle,
            cleanTitle = cleaned.title,
            artist = owner?.str("name").orEmpty(),
            artistMid = mid,
            coverUrl = AvBvConverter.normalizeImageUrl(obj.str("pic")),
            durationSec = obj.int("duration"),
            qualityTags = cleaned.tags,
            playCount = stat?.long("view") ?: 0L,
        )
    }.also { list ->
        BiliCreatorPool.harvest(list.mapNotNull { it.artistMid.takeIf { m -> m > 0L } }, tag = "archive")
    }

    private fun parseFeedArchives(arr: JsonArray): List<Track> = arr.mapNotNull { el ->
        val obj = el.asObj() ?: return@mapNotNull null
        val bvid = obj.str("bvid")
        if (bvid.isBlank()) return@mapNotNull null
        val rawTitle = TitleCleaner.stripHtml(obj.str("title"))
        val cleaned = TitleCleaner.clean(rawTitle)
        val author = obj["author"].asObj()
        val stat = obj["stat"].asObj()
        val mid = author?.long("mid") ?: 0L
        Track(
            bvid = bvid,
            aid = obj.long("aid"),
            title = rawTitle,
            cleanTitle = cleaned.title,
            artist = author?.str("name").orEmpty(),
            artistMid = mid,
            coverUrl = AvBvConverter.normalizeImageUrl(obj.str("cover")),
            durationSec = Formatters.parseBiliDuration(obj.str("duration")),
            qualityTags = cleaned.tags,
            playCount = stat?.long("view") ?: 0L,
        )
    }.also { list ->
        BiliCreatorPool.harvest(list.mapNotNull { it.artistMid.takeIf { m -> m > 0L } }, tag = "feed")
    }

    // =========================================================================
    // Bilibili Graphic Columns / Articles (图文专栏)
    // =========================================================================

    suspend fun getArticleRecommends(
        cid: Int = 0,
        page: Int = 1,
        pageSize: Int = 20,
        sort: Int = 0,
    ): List<BiliArticleItem> {
        val root = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/article/recommends",
            params = mapOf(
                "cid" to cid.toString(),
                "pn" to page.toString(),
                "ps" to pageSize.toString(),
                "sort" to sort.toString(),
            ),
            signed = false,
        )
        val data = root["data"]
        val rows = data.asArr() ?: data.asObj()?.get("articles").asArr() ?: data.asObj()?.get("list").asArr()
        return rows.orEmpty().mapNotNull { el ->
            parseRecommendArticle(el.asObj()?.get("article").asObj() ?: el.asObj())
        }.also { list ->
            BiliCreatorPool.harvest(list.mapNotNull { it.authorMid.takeIf { m -> m > 0L } }, tag = "article")
        }
    }

    suspend fun getArticleRankList(cid: Int = 3): List<BiliArticleItem> {
        val root = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/article/rank/list",
            params = mapOf("cid" to cid.toString()),
            signed = false,
        )
        val data = root["data"]
        val rows = data.asArr() ?: data.asObj()?.get("articles").asArr() ?: data.asObj()?.get("list").asArr()
        return rows.orEmpty().mapNotNull { el ->
            parseRecommendArticle(el.asObj()?.get("article").asObj() ?: el.asObj())
        }
    }

    suspend fun searchArticles(
        keyword: String,
        page: Int = 1,
        order: String = "totalrank",
        categoryId: Int = 0,
    ): List<BiliArticleItem> {
        val clean = keyword.trim()
        if (clean.isBlank()) return emptyList()
        val searchReferer = "https://search.bilibili.com/article?keyword=${java.net.URLEncoder.encode(clean, "UTF-8")}"
        val searchOrigin = "https://search.bilibili.com"
        val params = linkedMapOf(
            "search_type" to "article",
            "keyword" to clean,
            "page" to page.coerceAtLeast(1).toString(),
            "order" to order,
        )
        if (categoryId > 0) params["category_id"] = categoryId.toString()

        fun parseArticleArray(arr: JsonArray?): List<BiliArticleItem> = arr.orEmpty().mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val id = obj.long("id")
            if (id <= 0L) return@mapNotNull null
            val title = TitleCleaner.stripHtml(obj.str("title")).trim()
            if (title.isBlank()) return@mapNotNull null
            val imgs = obj["image_urls"].asArr().orEmpty()
                .mapNotNull { it.asObj()?.str("url") ?: runCatching { it.toString().trim('"') }.getOrNull() }
                .map { AvBvConverter.normalizeImageUrl(it) }
                .filter { it.isNotBlank() && !com.bilipure.music.core.posts.SocialPostClassifier.isAutoGeneratedBannerUrl(it) }
                .distinct()
            BiliArticleItem(
                id = id,
                title = title,
                summary = cleanArticleSummary(obj.str("desc")),
                coverUrl = imgs.firstOrNull().orEmpty(),
                imageUrls = imgs,
                authorName = obj.str("author").ifBlank { "B站专栏作者" },
                authorMid = obj.long("mid").takeIf { it > 0 }
                    ?: obj.long("author_mid").takeIf { it > 0 }
                    ?: obj.long("uid").takeIf { it > 0 }
                    ?: obj.long("author_id"),
                authorAvatar = AvBvConverter.normalizeImageUrl(obj.str("upic").ifBlank { obj.str("author_face") }.ifBlank { obj.str("face") }),
                categoryName = obj.str("category_name").ifBlank { "专栏" },
                viewCount = obj.long("view"),
                likeCount = obj.long("like"),
                replyCount = obj.long("reply"),
                favoriteCount = obj.long("favorite"),
                publishTimeSec = obj.long("pub_time"),
            )
        }

        val isLoggedIn = http.cookieJar.isLoggedIn()
        val root = if (isLoggedIn) {
            runCatching {
                http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/web-interface/wbi/search/type",
                    params = params,
                    signed = true,
                    referer = searchReferer,
                    origin = searchOrigin,
                )
            }.getOrElse { error ->
                if (error is kotlinx.coroutines.CancellationException || http.isInRiskCooldown()) throw error
                runCatching {
                    http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/web-interface/search/type",
                        params = params,
                        signed = false,
                        referer = searchReferer,
                        origin = searchOrigin,
                    )
                }.getOrNull()
            }
        } else {
            // Guest mode: unsigned /search/type with homepage buvid3+b_nut returns 200 OK directly
            runCatching {
                http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/web-interface/search/type",
                    params = params,
                    signed = false,
                    referer = searchReferer,
                    origin = searchOrigin,
                )
            }.getOrElse { error ->
                if (error is kotlinx.coroutines.CancellationException || http.isInRiskCooldown()) throw error
                runCatching {
                    http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/web-interface/wbi/search/type",
                        params = params,
                        signed = true,
                        referer = searchReferer,
                        origin = searchOrigin,
                    )
                }.getOrNull()
            }
        }

        val primaryList = parseArticleArray(root?.get("data").asObj()?.get("result").asArr())
        if (primaryList.isNotEmpty() || http.isInRiskCooldown()) return primaryList

        // Fallback: /x/web-interface/search/all/v2 (extract article section if available)
        val allRoot = runCatching {
            http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/web-interface/search/all/v2",
                params = mapOf("keyword" to clean, "page" to page.coerceAtLeast(1).toString()),
                signed = false,
                referer = searchReferer,
                origin = searchOrigin,
            )
        }.getOrNull()
        val articleSection = allRoot?.get("data").asObj()?.get("result").asArr().orEmpty()
            .firstOrNull { it.asObj()?.str("result_type") == "article" }
            ?.asObj()?.get("data").asArr()
        return parseArticleArray(articleSection)
    }

    suspend fun getArticleDetail(article: BiliArticleItem): BiliArticleDetail {
        if (article.isAcFunArticle) {
            return AcFunArticleService.getArticleDetail(article)
        }
        // Space Dynamic path: enrich live favorite/like status & opus detail while falling back instantly to feed body
        if (article.isDynamic) {
            var enrichedDyn = article
            val dynBlocks = mutableListOf<BiliArticleBlock>()
            val dynImages = linkedSetOf<String>().apply { addAll(article.imageUrls.filter { it.isNotBlank() }) }

            // Query Bilibili Opus detail to get exact isFavorited, favoriteCount, IP location, and full untruncated text
            val opusData = runCatching {
                http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/polymer/web-dynamic/v1/opus/detail",
                    params = mapOf("id" to article.dynamicId),
                    signed = false,
                )["data"].asObj()
            }.getOrNull()
            val opusItem = opusData?.get("item").asObj()
            val opusBasic = opusItem?.get("basic").asObj()
            var opusCommentOid = opusBasic?.str("comment_id_str")?.toLongOrNull()
                ?: opusBasic?.str("rid_str")?.toLongOrNull()
                ?: 0L
            var opusCommentType = opusBasic?.int("comment_type", 0) ?: 0
            // Fallback to web-dynamic detail when opus/detail omits comment_id_str / comment_type
            if (opusCommentOid <= 0L || opusCommentType <= 0) {
                val dynDetailBasic = runCatching {
                    http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/polymer/web-dynamic/v1/detail",
                        params = mapOf("id" to article.dynamicId, "features" to "itemOpusStyle"),
                        signed = false,
                    )["data"].asObj()?.get("item").asObj()?.get("basic").asObj()
                }.getOrNull()
                if (opusCommentOid <= 0L) {
                    opusCommentOid = dynDetailBasic?.str("comment_id_str")?.toLongOrNull()
                        ?: dynDetailBasic?.str("rid_str")?.toLongOrNull()
                        ?: 0L
                }
                if (opusCommentType <= 0) {
                    opusCommentType = dynDetailBasic?.int("comment_type", 0) ?: 0
                }
            }
            if (opusCommentOid <= 0L) {
                opusCommentOid = article.dynamicId.toLongOrNull() ?: 0L
            }
            if (opusCommentType <= 0 && opusCommentOid > 0L) {
                opusCommentType = 17
            }
            val opusModules = opusItem?.get("modules").asArr().orEmpty()
            var opusFavStatus: Boolean? = null
            var opusFavCount: Long? = null
            var opusLikeStatus: Boolean? = null
            var opusLikeCount: Long? = null
            var opusReplyCount: Long? = null
            var opusLocation = ""
            var opusTitle = ""
            var opusAuthorMid = 0L
            var opusAuthorName = ""
            var opusAuthorAvatar = ""
            var opusAuthorFollowed: Boolean? = null
            var opusPubTs = 0L
            opusModules.forEach { modEl ->
                val mod = modEl.asObj() ?: return@forEach
                when (mod.str("module_type")) {
                    "MODULE_TYPE_TITLE" -> {
                        val t = mod["module_title"].asObj()?.str("text").orEmpty().trim()
                        if (t.isNotBlank()) opusTitle = t
                    }
                    "MODULE_TYPE_STAT" -> {
                        val st = mod["module_stat"].asObj()
                        st?.get("favorite")?.asObj()?.let { f ->
                            opusFavStatus = f.bool("status", false)
                            opusFavCount = f.long("count", 0L)
                        }
                        st?.get("like")?.asObj()?.let { l ->
                            opusLikeStatus = l.bool("status", false)
                            opusLikeCount = l.long("count", 0L)
                        }
                        st?.get("comment")?.asObj()?.let { c ->
                            opusReplyCount = c.long("count", 0L)
                        }
                    }
                    "MODULE_TYPE_BOTTOM" -> {
                        val loc = mod["module_bottom"].asObj()?.get("share_info").asObj()?.str("location").orEmpty()
                        if (loc.isNotBlank()) opusLocation = loc
                    }
                    "MODULE_TYPE_AUTHOR" -> {
                        val au = mod["module_author"].asObj()
                        val loc = au?.str("pub_location").orEmpty().removePrefix("IP属地：").trim()
                        if (loc.isNotBlank()) opusLocation = loc
                        opusAuthorMid = au?.long("mid", 0L) ?: 0L
                        opusAuthorName = au?.str("name").orEmpty().trim()
                        opusAuthorAvatar = AvBvConverter.normalizeImageUrl(au?.str("face"))
                        if (au?.containsKey("following") == true) {
                            opusAuthorFollowed = au.bool("following", false)
                        }
                        opusPubTs = au?.long("pub_ts", 0L) ?: 0L
                    }
                    "MODULE_TYPE_CONTENT" -> {
                        val paras = mod["module_content"].asObj()?.get("paragraphs").asArr()
                        if (!paras.isNullOrEmpty()) {
                            parseOpusParagraphs(paras, dynBlocks, dynImages)
                        }
                    }
                }
            }
            if (dynBlocks.isEmpty()) {
                val bodyText = article.fullBodyText.ifBlank { article.summary }
                bodyText.lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .forEach { line -> dynBlocks += BiliArticleBlock.Paragraph(line) }
                dynImages.forEach { imgUrl ->
                    dynBlocks += BiliArticleBlock.Image(url = imgUrl)
                }
            }
            enrichedDyn = enrichedDyn.copy(
                title = opusTitle.ifBlank { enrichedDyn.title },
                authorMid = if (opusAuthorMid > 0L) opusAuthorMid else enrichedDyn.authorMid,
                authorName = opusAuthorName.ifBlank { enrichedDyn.authorName },
                authorAvatar = opusAuthorAvatar.ifBlank { enrichedDyn.authorAvatar },
                isAuthorFollowed = opusAuthorFollowed ?: enrichedDyn.isAuthorFollowed,
                publishTimeSec = if (opusPubTs > 0L) opusPubTs else enrichedDyn.publishTimeSec,
                commentOid = if (opusCommentOid > 0L) opusCommentOid else enrichedDyn.commentOid,
                commentType = if (opusCommentType > 0) opusCommentType else enrichedDyn.commentType,
                imageUrls = dynImages.toList(),
                isFavorited = opusFavStatus ?: enrichedDyn.isFavorited,
                favoriteCount = opusFavCount?.takeIf { it > 0L } ?: enrichedDyn.favoriteCount,
                isLiked = opusLikeStatus ?: enrichedDyn.isLiked,
                likeCount = opusLikeCount?.takeIf { it > 0L } ?: enrichedDyn.likeCount,
                replyCount = opusReplyCount?.takeIf { it > 0L } ?: enrichedDyn.replyCount,
                ipLocation = opusLocation.ifBlank { enrichedDyn.ipLocation },
            )
            return BiliArticleDetail(
                item = enrichedDyn,
                blocks = dynBlocks,
                originImages = dynImages.toList(),
                readUrl = "https://www.bilibili.com/opus/${article.dynamicId}",
            )
        }

        var enrichedItem = article
        val blocks = mutableListOf<BiliArticleBlock>()
        val originImages = linkedSetOf<String>()
        originImages.addAll(article.imageUrls.filter { it.isNotBlank() })

        // 1. Fetch full view payload (supports both modern Opus JSON and classic HTML content)
        val viewData = runCatching {
            http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/article/view",
                params = mapOf("id" to article.id.toString()),
                signed = true,
            )["data"].asObj()
        }.getOrNull() ?: runCatching {
            http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/article/view",
                params = mapOf("id" to article.id.toString()),
                signed = false,
            )["data"].asObj()
        }.getOrNull()

        if (viewData != null) {
            val authorObj = viewData["author"].asObj()
            val statsObj = viewData["stats"].asObj()
            val viewImgs = extractStringList(viewData["origin_image_urls"].asArr())
                .ifEmpty { extractStringList(viewData["image_urls"].asArr()) }
                .map { AvBvConverter.normalizeImageUrl(it) }
                .filter { it.isNotBlank() && !com.bilipure.music.core.posts.SocialPostClassifier.isAutoGeneratedBannerUrl(it) }
            originImages.addAll(viewImgs)
            val banner = AvBvConverter.normalizeImageUrl(viewData.str("banner_url"))
                .takeUnless { com.bilipure.music.core.posts.SocialPostClassifier.isAutoGeneratedBannerUrl(it) }
                .orEmpty()
            if (banner.isNotBlank()) originImages.add(banner)

            val viewTags = viewData["tags"].asArr().orEmpty()
                .mapNotNull { it.asObj()?.str("name")?.trim()?.takeIf { n -> n.isNotBlank() } }
                .distinct()
                .take(4)
            val viewLoc = viewData.str("pub_location")
                .ifBlank { viewData["opus"].asObj()?.get("pub_info").asObj()?.str("location").orEmpty() }
                .removePrefix("IP属地：")
                .trim()
            val isOrig = viewData.int("original", if (enrichedItem.isOriginal) 1 else 0) == 1 ||
                viewData.int("reprint", 1) == 0

            val cleanExistingCover = enrichedItem.coverUrl
                .takeUnless { com.bilipure.music.core.posts.SocialPostClassifier.isAutoGeneratedBannerUrl(it) }
                .orEmpty()
            enrichedItem = enrichedItem.copy(
                title = TitleCleaner.stripHtml(viewData.str("title")).ifBlank { enrichedItem.title },
                coverUrl = cleanExistingCover.ifBlank { banner.ifBlank { viewImgs.firstOrNull().orEmpty() } },
                imageUrls = originImages.toList(),
                authorName = authorObj?.str("name").orEmpty().ifBlank { enrichedItem.authorName },
                authorMid = authorObj?.long("mid")?.takeIf { it > 0L } ?: enrichedItem.authorMid,
                authorAvatar = AvBvConverter.normalizeImageUrl(authorObj?.str("face")).ifBlank { enrichedItem.authorAvatar },
                viewCount = statsObj?.long("view")?.takeIf { it > 0L } ?: enrichedItem.viewCount,
                likeCount = statsObj?.long("like")?.takeIf { it > 0L } ?: enrichedItem.likeCount,
                replyCount = statsObj?.long("reply")?.takeIf { it > 0L } ?: enrichedItem.replyCount,
                publishTimeSec = viewData.long("publish_time").takeIf { it > 0L } ?: enrichedItem.publishTimeSec,
                ipLocation = viewLoc.ifBlank { enrichedItem.ipLocation },
                isOriginal = isOrig,
                tags = viewTags.ifEmpty { enrichedItem.tags },
            )

            // 1a. Parse Opus structured paragraphs if present
            val opusParagraphs = viewData["opus"].asObj()
                ?.get("content").asObj()
                ?.get("paragraphs").asArr()
            if (!opusParagraphs.isNullOrEmpty()) {
                parseOpusParagraphs(opusParagraphs, blocks, originImages)
            }

            // 1b. Parse classic HTML content if Opus paragraphs were absent
            if (blocks.isEmpty()) {
                val rawContent = viewData.str("content")
                if (rawContent.isNotBlank()) {
                    parseArticleHtmlContent(rawContent, blocks, originImages)
                }
            }
        }

        // 2. Always query /x/article/viewinfo for live Bilibili like/favorite status & stats
        val infoData = runCatching {
            http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/article/viewinfo",
                params = mapOf("id" to article.id.toString()),
                signed = false,
            )["data"].asObj()
        }.getOrNull()
        if (infoData != null) {
            val statsObj = infoData["stats"].asObj()
            val infoImgs = extractStringList(infoData["origin_image_urls"].asArr())
                .ifEmpty { extractStringList(infoData["image_urls"].asArr()) }
                .map { AvBvConverter.normalizeImageUrl(it) }
                .filter { it.isNotBlank() && !com.bilipure.music.core.posts.SocialPostClassifier.isAutoGeneratedBannerUrl(it) }
            originImages.addAll(infoImgs)
            val banner = AvBvConverter.normalizeImageUrl(infoData.str("banner_url"))
                .takeUnless { com.bilipure.music.core.posts.SocialPostClassifier.isAutoGeneratedBannerUrl(it) }
                .orEmpty()
            if (banner.isNotBlank()) originImages.add(banner)

            val infoLoc = infoData.str("location").removePrefix("IP属地：").trim()
            val cleanExistingCover2 = enrichedItem.coverUrl
                .takeUnless { com.bilipure.music.core.posts.SocialPostClassifier.isAutoGeneratedBannerUrl(it) }
                .orEmpty()
            enrichedItem = enrichedItem.copy(
                title = TitleCleaner.stripHtml(infoData.str("title")).ifBlank { enrichedItem.title },
                coverUrl = cleanExistingCover2.ifBlank { banner.ifBlank { infoImgs.firstOrNull().orEmpty() } },
                imageUrls = originImages.toList(),
                authorName = infoData.str("author_name").ifBlank { enrichedItem.authorName },
                authorMid = infoData.long("mid").takeIf { it > 0L } ?: enrichedItem.authorMid,
                viewCount = statsObj?.long("view")?.takeIf { it > 0L } ?: enrichedItem.viewCount,
                likeCount = statsObj?.long("like")?.takeIf { it > 0L } ?: enrichedItem.likeCount,
                replyCount = statsObj?.long("reply")?.takeIf { it > 0L } ?: enrichedItem.replyCount,
                favoriteCount = statsObj?.long("favorite")?.takeIf { it > 0L } ?: enrichedItem.favoriteCount,
                ipLocation = infoLoc.ifBlank { enrichedItem.ipLocation },
                isLiked = infoData.int("like", if (enrichedItem.isLiked) 1 else 0) == 1,
                isFavorited = infoData.bool("favorite", enrichedItem.isFavorited),
                isAuthorFollowed = infoData.bool("attention", enrichedItem.isAuthorFollowed),
            )
        }

        // 3. Clean graceful fallback when full body wasn't returned by /x/article/view
        if (blocks.isEmpty()) {
            originImages.take(6).forEach { imgUrl ->
                blocks += BiliArticleBlock.Image(url = imgUrl)
            }
            val cleanSummary = enrichedItem.summary
                .replace("[图片]", "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleanSummary.isNotBlank()) {
                blocks += BiliArticleBlock.Paragraph(cleanSummary)
            }
        }

        return BiliArticleDetail(
            item = enrichedItem,
            blocks = blocks,
            originImages = originImages.toList(),
            readUrl = "https://www.bilibili.com/read/cv${enrichedItem.id}",
        )
    }

    /**
     * Batch-enriches Bilibili graphic column authors with their real Bilibili user level (`Lv.1~6`)
     * and avatar URL via `/x/web-interface/card`, backed by an in-memory cache for instant reuse.
     */
    private val avatarLookup = Semaphore(2)
    private val articleFaces = ConcurrentHashMap<Long, String>()

    fun cachedAuthorFace(articleId: Long, authorMid: Long): String {
        if (authorMid > 0L) {
            userCardCache[authorMid]?.face?.takeIf { it.isNotBlank() }?.let { return it }
        }
        if (articleId > 0L) {
            articleFaces[articleId]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return ""
    }

    private suspend fun fetchUserCardBrief(mid: Long): UserCardBrief? {
        if (mid <= 0L) return null
        userCardCache[mid]?.takeIf { it.face.isNotBlank() }?.let { return it }
        // Primary: /x/web-interface/card
        val fromCard = runCatching {
            val root = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/web-interface/card",
                params = mapOf("mid" to mid.toString()),
                signed = false,
            )
            val card = root["data"].asObj()?.get("card").asObj() ?: return@runCatching null
            val level = card["level_info"].asObj()?.int("current_level", 0) ?: 0
            val face = AvBvConverter.normalizeImageUrl(card.str("face"))
            val pendant = AvBvConverter.normalizeImageUrl(card["pendant"].asObj()?.str("image"))
            val officialVerify = card["official_verify"].asObj()?.int("type", -1) ?: -1
            val officialFallback = card["Official"].asObj()?.int("type", -1) ?: -1
            val officialType = if (officialVerify in 0..1) officialVerify else if (officialFallback in 0..1) officialFallback else -1
            if (level > 0 || face.isNotBlank() || pendant.isNotBlank() || officialType in 0..1) {
                UserCardBrief(level = level, face = face, pendantUrl = pendant, officialType = officialType)
            } else null
        }.getOrNull()
        if (fromCard != null && fromCard.face.isNotBlank()) {
            userCardCache[mid] = fromCard
            return fromCard
        }
        if (isRiskControlActive()) return fromCard
        // Fallback: WBI-signed /x/space/wbi/acc/info
        val fromSpace = runCatching {
            val data = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/space/wbi/acc/info",
                params = mapOf("mid" to mid.toString()),
                signed = true,
                referer = "https://space.bilibili.com/$mid",
            )["data"].asObj() ?: return@runCatching null
            val face = AvBvConverter.normalizeImageUrl(data.str("face"))
            val level = data.int("level", 0)
            val pendant = AvBvConverter.normalizeImageUrl(data["pendant"].asObj()?.str("image"))
            val officialType = data["official"].asObj()?.int("type", -1) ?: -1
            if (face.isNotBlank() || level > 0) {
                UserCardBrief(
                    level = level,
                    face = face,
                    pendantUrl = pendant,
                    officialType = if (officialType in 0..1) officialType else -1,
                )
            } else null
        }.getOrNull()
        if (fromSpace != null && fromSpace.face.isNotBlank()) {
            userCardCache[mid] = fromSpace
            return fromSpace
        }
        if (fromCard != null) userCardCache[mid] = fromCard
        return fromCard
    }

    private suspend fun fetchFaceFromArticleView(articleId: Long): Pair<String, Long> {
        if (articleId <= 0L) return "" to 0L
        val viewData = runCatching {
            http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/article/view",
                params = mapOf("id" to articleId.toString()),
                signed = false,
            )["data"].asObj()
        }.getOrNull() ?: runCatching {
            http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/article/view",
                params = mapOf("id" to articleId.toString()),
                signed = true,
            )["data"].asObj()
        }.getOrNull()
        if (viewData != null) {
            val author = viewData["author"].asObj()
            val face = AvBvConverter.normalizeImageUrl(author?.str("face"))
            val mid = author?.long("mid") ?: 0L
            val pendant = AvBvConverter.normalizeImageUrl(author?.get("pendant").asObj()?.str("image"))
            val officialType = author?.get("official_verify").asObj()?.int("type", -1) ?: -1
            if (mid > 0L && face.isNotBlank()) {
                val existing = userCardCache[mid]
                userCardCache[mid] = UserCardBrief(
                    level = existing?.level ?: 0,
                    face = face,
                    pendantUrl = pendant.ifBlank { existing?.pendantUrl.orEmpty() },
                    officialType = if (officialType in 0..1) officialType else (existing?.officialType ?: -1),
                )
            }
            if (face.isNotBlank() || mid > 0L) return face to mid
        }
        return "" to 0L
    }

    suspend fun resolveArticleFace(item: BiliArticleItem): String {
        cachedAuthorFace(item.id, item.authorMid).takeIf { it.isNotBlank() }?.let { return it }
        return avatarLookup.withPermit {
            cachedAuthorFace(item.id, item.authorMid).takeIf { it.isNotBlank() }?.let { return@withPermit it }
            var resolved = ""
            var mid = item.authorMid
            if (mid > 0L) {
                resolved = fetchUserCardBrief(mid)?.face.orEmpty()
            }
            if (resolved.isBlank() && !item.isDynamic) {
                val (viewFace, viewMid) = fetchFaceFromArticleView(item.id)
                if (viewFace.isNotBlank()) resolved = viewFace
                if (mid <= 0L && viewMid > 0L) mid = viewMid
            }
            if (resolved.isBlank() && !item.isDynamic && mid <= 0L && !isRiskControlActive()) {
                val info = runCatching {
                    http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/article/viewinfo",
                        params = mapOf("id" to item.id.toString()),
                        signed = false,
                    )["data"].asObj()
                }.getOrNull()
                val infoAuthor = info?.get("author").asObj()
                val infoFace = AvBvConverter.normalizeImageUrl(infoAuthor?.str("face") ?: info?.str("author_face"))
                val infoMid = infoAuthor?.long("mid") ?: info?.long("mid") ?: 0L
                if (infoFace.isNotBlank()) resolved = infoFace
                if (infoMid > 0L) mid = infoMid
            }
            if (resolved.isBlank() && mid > 0L && mid != item.authorMid && !isRiskControlActive()) {
                resolved = fetchUserCardBrief(mid)?.face.orEmpty()
            }
            if (resolved.isNotBlank()) {
                if (articleFaces.size >= 512) articleFaces.clear()
                articleFaces[item.id] = resolved
                if (mid > 0L && userCardCache[mid]?.face.isNullOrBlank()) {
                    val existing = userCardCache[mid]
                    userCardCache[mid] = UserCardBrief(
                        level = existing?.level ?: 0,
                        face = resolved,
                        pendantUrl = existing?.pendantUrl.orEmpty(),
                        officialType = existing?.officialType ?: -1,
                    )
                }
            }
            resolved
        }
    }

    private val articleAuthorSemaphore = Semaphore(2)

    suspend fun enrichArticleAuthors(items: List<BiliArticleItem>): List<BiliArticleItem> = coroutineScope {
        val byMid = items
            .asSequence()
            .filter { !it.isAcFunArticle && it.authorMid > 0L && (it.authorLevel <= 0 || it.authorAvatar.isBlank()) }
            .distinctBy { it.authorMid }
            .filterNot { !userCardCache[it.authorMid]?.face.isNullOrBlank() }
            .take(18)
            .toList()

        if (byMid.isNotEmpty() && !isRiskControlActive()) {
            byMid.mapIndexed { idx, sample ->
                async {
                    articleAuthorSemaphore.withPermit {
                        if (!userCardCache[sample.authorMid]?.face.isNullOrBlank()) return@withPermit
                        if (idx > 0) delay(70L)
                        val brief = fetchUserCardBrief(sample.authorMid)
                        if (brief?.face.isNullOrBlank() && !sample.isDynamic) {
                            val (viewFace, _) = fetchFaceFromArticleView(sample.id)
                            if (viewFace.isNotBlank()) {
                                if (articleFaces.size >= 512) articleFaces.clear()
                                articleFaces[sample.id] = viewFace
                            }
                        }
                    }
                }
            }.awaitAll()
        }

        items.map { item ->
            val cached = userCardCache[item.authorMid]
            val fallbackFace = articleFaces[item.id].orEmpty()
            if (cached != null) {
                item.copy(
                    authorLevel = if (item.authorLevel > 0) item.authorLevel else cached.level,
                    authorAvatar = item.authorAvatar.ifBlank { cached.face.ifBlank { fallbackFace } },
                    authorPendantUrl = item.authorPendantUrl.ifBlank { cached.pendantUrl },
                    authorOfficialType = if (item.authorOfficialType in 0..1) item.authorOfficialType else cached.officialType,
                )
            } else if (fallbackFace.isNotBlank() && item.authorAvatar.isBlank()) {
                item.copy(authorAvatar = fallbackFace)
            } else {
                item
            }
        }
    }

    private fun parseRecommendArticle(obj: JsonObject?): BiliArticleItem? {
        if (obj == null) return null
        val id = obj.long("id")
        if (id <= 0L) return null
        val title = TitleCleaner.stripHtml(obj.str("title")).trim()
        if (title.isBlank()) return null
        val authorObj = obj["author"].asObj()
        val statsObj = obj["stats"].asObj()
        val catObj = obj["category"].asObj()
        val banner = AvBvConverter.normalizeImageUrl(obj.str("banner_url"))
            .takeUnless { com.bilipure.music.core.posts.SocialPostClassifier.isAutoGeneratedBannerUrl(it) }
            .orEmpty()
        val imgs = buildList {
            if (banner.isNotBlank()) add(banner)
            extractStringList(obj["image_urls"].asArr())
                .map { AvBvConverter.normalizeImageUrl(it) }
                .filter { it.isNotBlank() && !com.bilipure.music.core.posts.SocialPostClassifier.isAutoGeneratedBannerUrl(it) }
                .forEach { add(it) }
        }.distinct()
        return BiliArticleItem(
            id = id,
            title = title,
            summary = cleanArticleSummary(obj.str("summary")),
            coverUrl = imgs.firstOrNull().orEmpty(),
            imageUrls = imgs,
            authorName = authorObj?.str("name").orEmpty().ifBlank { "B站专栏作者" },
            authorMid = authorObj?.long("mid") ?: 0L,
            authorAvatar = AvBvConverter.normalizeImageUrl(authorObj?.str("face")),
            authorPendantUrl = AvBvConverter.normalizeImageUrl(authorObj?.get("pendant").asObj()?.str("image")),
            authorOfficialType = authorObj?.get("official_verify").asObj()?.int("type", -1) ?: -1,
            categoryName = catObj?.str("name").orEmpty().ifBlank { "专栏" },
            viewCount = statsObj?.long("view") ?: 0L,
            likeCount = statsObj?.long("like") ?: 0L,
            replyCount = statsObj?.long("reply") ?: 0L,
            favoriteCount = statsObj?.long("favorite") ?: 0L,
            publishTimeSec = obj.long("publish_time").takeIf { it > 0L } ?: obj.long("ctime"),
            isOriginal = obj.int("original", 0) == 1 || obj.int("reprint", 1) == 0,
        )
    }

    private fun cleanArticleSummary(raw: String): String {
        return TitleCleaner.stripHtml(raw)
            .replace(Regex("(\\[图片\\]|【图片】|\\[图\\]|\\[img\\])"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun extractStringList(arr: JsonArray?): List<String> =
        arr.orEmpty().mapNotNull { el ->
            (el as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
        }

    private fun parseOpusParagraphs(
        paragraphs: JsonArray,
        outBlocks: MutableList<BiliArticleBlock>,
        outImages: MutableSet<String>,
    ) {
        paragraphs.forEach { el ->
            val p = el.asObj() ?: return@forEach
            val paraType = p.int("para_type", 1)
            when (paraType) {
                2 -> {
                    val pics = p["pic"].asObj()?.get("pics").asArr().orEmpty()
                    pics.forEach { picEl ->
                        val url = AvBvConverter.normalizeImageUrl(picEl.asObj()?.str("url"))
                        if (url.isNotBlank()) {
                            outImages.add(url)
                            outBlocks += BiliArticleBlock.Image(url = url)
                        }
                    }
                }
                3 -> outBlocks += BiliArticleBlock.Divider
                else -> {
                    val nodes = p["text"].asObj()?.get("nodes").asArr().orEmpty()
                    val text = buildString {
                        nodes.forEach { nEl ->
                            val n = nEl.asObj() ?: return@forEach
                            val word = n["word"].asObj()?.str("words").orEmpty()
                            if (word.isNotEmpty()) append(word)
                            val link = n["link"].asObj()?.str("show_text").orEmpty()
                            if (link.isNotEmpty()) append(link)
                        }
                    }.trim()
                    if (text.isNotBlank()) {
                        val isHeading = nodes.size == 1 &&
                            (nodes.firstOrNull().asObj()?.get("word").asObj()?.int("font_size", 17) ?: 17) >= 20
                        when {
                            paraType == 4 -> outBlocks += BiliArticleBlock.Quote(text)
                            isHeading -> outBlocks += BiliArticleBlock.Heading(text)
                            else -> outBlocks += BiliArticleBlock.Paragraph(text)
                        }
                    }
                }
            }
        }
    }

    private fun parseArticleHtmlContent(
        html: String,
        outBlocks: MutableList<BiliArticleBlock>,
        outImages: MutableSet<String>,
    ) {
        // Tokenize block-level elements (<h1-h4>, <p>, <blockquote>, <figure>/<img>, <hr>) in document order
        val tokenRegex = Regex(
            """<(h[1-4]|p|blockquote|figcaption|li)[^>]*>([\s\S]*?)</\1>|<img[^>]+(?:data-src|src)=["']([^"']+)["'][^>]*>|<hr\s*/?>""",
            RegexOption.IGNORE_CASE,
        )
        val imgInsideRegex = Regex("""<img[^>]+(?:data-src|src)=["']([^"']+)["'][^>]*>""", RegexOption.IGNORE_CASE)

        tokenRegex.findAll(html).forEach { m ->
            val full = m.value
            val tag = m.groupValues[1].lowercase()
            val inner = m.groupValues[2]
            val directImg = m.groupValues[3]

            when {
                full.startsWith("<hr", ignoreCase = true) -> {
                    outBlocks += BiliArticleBlock.Divider
                }
                directImg.isNotBlank() -> {
                    val url = AvBvConverter.normalizeImageUrl(directImg)
                    if (url.isNotBlank() && !url.contains("bfs/article/card", ignoreCase = true)) {
                        outImages.add(url)
                        outBlocks += BiliArticleBlock.Image(url = url)
                    }
                }
                tag.isNotBlank() -> {
                    // Extract any inline images inside <p>/<li> first
                    imgInsideRegex.findAll(inner).forEach { im ->
                        val u = AvBvConverter.normalizeImageUrl(im.groupValues[1])
                        if (u.isNotBlank()) {
                            outImages.add(u)
                            outBlocks += BiliArticleBlock.Image(url = u)
                        }
                    }
                    val cleanText = decodeHtmlEntities(
                        inner
                            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
                            .replace(Regex("""<[^>]+>"""), "")
                    ).trim()
                    if (cleanText.isNotBlank()) {
                        when {
                            tag.startsWith("h") -> outBlocks += BiliArticleBlock.Heading(cleanText)
                            tag == "blockquote" -> outBlocks += BiliArticleBlock.Quote(cleanText)
                            tag == "figcaption" -> {
                                val lastIdx = outBlocks.lastIndex
                                val last = outBlocks.getOrNull(lastIdx)
                                if (last is BiliArticleBlock.Image && last.caption.isBlank()) {
                                    outBlocks[lastIdx] = last.copy(caption = cleanText)
                                }
                            }
                            else -> outBlocks += BiliArticleBlock.Paragraph(cleanText)
                        }
                    }
                }
            }
        }
    }

    private fun decodeHtmlEntities(raw: String): String = raw
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&mdash;", "—")
        .replace("&hellip;", "…")
        .replace(Regex("[ \t]+"), " ")
        .replace(Regex("\n{3,}"), "\n\n")

    // =========================================================================
    // Little TV (小电视) — Bilibili Video Feed, DASH Video+Audio & Actions
    // =========================================================================

    /**
     * Injects overseas-friendly Bilibili CDN mirrors (Alibaba Overseas `mirroraliov`, Tencent Overseas
     * `mirrorcosov`, and global Akamai `upos-hz-mirrorakam.akamaized.net`):
     * - Under active VPN/proxy or overseas network: promotes overseas mirrors (and any cached fastest host)
     *   to the FRONT of the list and demotes domestic PCDN (`mcdn`) to the very end so streams start fast.
     * - Under domestic direct network: appends overseas mirrors as backup fallbacks only.
     */
    private fun appendOverseasCdnMirrors(urls: List<String>): List<String> {
        val base = urls.filter { it.isNotBlank() }.distinct()
        if (base.isEmpty()) return emptyList()
        val hasAkamai = base.any { it.contains(".akamaized.net", ignoreCase = true) }
        val template = base.firstOrNull { u ->
            val parsed = runCatching { java.net.URI(u) }.getOrNull() ?: return@firstOrNull false
            val h = parsed.host.orEmpty().lowercase()
            val path = parsed.path.orEmpty()
            h.startsWith("upos-") &&
                (h.endsWith(".bilivideo.com") || h.endsWith(".bilivideo.cn")) &&
                path.contains("/upgcxcode/")
        } ?: return base
        val extra = mutableListOf<String>()
        runCatching {
            val uri = java.net.URI(template)
            val host = uri.host ?: return@runCatching
            if (!host.contains("aliov", ignoreCase = true)) {
                extra += template.replaceFirst(host, "upos-sz-mirroraliov.bilivideo.com")
            }
            if (!host.contains("cosov", ignoreCase = true)) {
                extra += template.replaceFirst(host, "upos-sz-mirrorcosov.bilivideo.com")
            }
            if (!hasAkamai) {
                extra += template.replaceFirst(host, "upos-hz-mirrorakam.akamaized.net")
            }
        }
        val merged = (base + extra).distinct()
        return merged.sortedBy { cdnStabilityTier(it) }
    }

    /**
     * Bilibili Official Story-Mode Vertical Short-Video Recommendation Feed (`app.bilibili.com/x/v2/feed/index/story`).
     * Automatically filters out `vertical_ad_live` / ad cards and returns clean `vertical_av` short videos
     * complete with `bvid`, `aid`, `cid`, `cover`, `owner`, and `stat`.
     */
    suspend fun getVerticalStoryFeed(
        displayId: Int = 1,
        aid: Long = 0L,
    ): List<BiliVideoItem> = withContext(Dispatchers.IO) {
        val appKey = "1d8b6e7d45233436"
        val appSec = "560c52ccd288fed045859ed18bffd973"
        val ts = (System.currentTimeMillis() / 1000L).toString()
        val params = sortedMapOf(
            "appkey" to appKey,
            "build" to "7800300",
            "c_locale" to "zh_CN",
            "channel" to "bili",
            "display_id" to displayId.coerceAtLeast(1).toString(),
            "fnval" to "16",
            "fnver" to "0",
            "fourk" to "1",
            "mobi_app" to "android",
            "platform" to "android",
            "pull" to if (displayId <= 1) "1" else "0",
            "qn" to "64",
            "s_locale" to "zh_CN",
            "ts" to ts,
        )
        if (aid > 0L) {
            params["aid"] = aid.toString()
        }
        val query = params.entries.joinToString("&") { (k, v) ->
            "${java.net.URLEncoder.encode(k, "UTF-8")}=${java.net.URLEncoder.encode(v, "UTF-8")}"
        }
        val md5 = java.security.MessageDigest.getInstance("MD5")
            .digest((query + appSec).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val fullUrl = "https://app.bilibili.com/x/v2/feed/index/story?$query&sign=$md5"
        val buvid = http.cookieJar.getCookie("buvid3")?.takeIf { it.isNotBlank() }
            ?: "XY1234567890ABCDEF1234567890ABCDEF123"

        val req = okhttp3.Request.Builder()
            .url(fullUrl)
            .header(
                "User-Agent",
                "Mozilla/5.0 BiliDroid/7.80.0 (bbcallen@gmail.com) os/android model/2407FRK8EC mobi_app/android build/7800300 channel/bili innerVer/7800310 osVer/15 network/2",
            )
            .header("buvid", buvid)
            .get()
            .build()

        val raw = runCatching {
            http.apiClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use ""
                resp.body?.string().orEmpty()
            }
        }.getOrDefault("")
        if (raw.isBlank()) return@withContext emptyList()

        val root = runCatching { http.json.parseToJsonElement(raw).asObj() }.getOrNull() ?: return@withContext emptyList()
        if (root.int("code", -1) != 0) return@withContext emptyList()
        val items = root["data"].asObj()?.get("items").asArr().orEmpty()

        items.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            if (obj.str("goto") != "vertical_av") return@mapNotNull null
            val bvid = obj.str("bvid").trim()
            if (bvid.isBlank()) return@mapNotNull null
            val title = TitleCleaner.stripHtml(obj.str("title")).trim()
            if (title.isBlank()) return@mapNotNull null
            val playerArgs = obj["player_args"].asObj()
            val owner = obj["owner"].asObj()
            val stat = obj["stat"].asObj()
            val rawCover = obj.str("cover").ifBlank { obj.str("pic") }
            val coverUrl = when {
                rawCover.startsWith("http://") -> "https://" + rawCover.substring(7)
                rawCover.startsWith("//") -> "https:$rawCover"
                else -> rawCover
            }
            val rawFace = owner?.str("face").orEmpty()
            val faceUrl = when {
                rawFace.startsWith("http://") -> "https://" + rawFace.substring(7)
                rawFace.startsWith("//") -> "https:$rawFace"
                else -> rawFace
            }
            val officialType = owner?.get("official_verify").asObj()?.int("type", -1) ?: -1
            BiliVideoItem(
                bvid = bvid,
                aid = playerArgs?.long("aid", 0L)?.takeIf { it > 0L } ?: stat?.long("aid", 0L) ?: 0L,
                cid = playerArgs?.long("cid", 0L) ?: 0L,
                title = title,
                coverUrl = coverUrl,
                authorName = owner?.str("name").orEmpty().ifBlank { "B站UP主" },
                authorMid = owner?.long("mid", 0L) ?: 0L,
                authorAvatar = faceUrl,
                authorOfficialType = officialType,
                durationSec = obj.int("duration", 0),
                viewCount = stat?.long("view", 0L) ?: 0L,
                likeCount = stat?.long("like", 0L) ?: 0L,
                coinCount = stat?.long("coin", 0L) ?: 0L,
                favoriteCount = stat?.long("favorite", 0L) ?: 0L,
                replyCount = stat?.long("reply", 0L) ?: 0L,
                publishTimeSec = obj.long("pubdate", 0L),
                tname = obj.str("tname").ifBlank { "竖屏" },
                desc = obj.str("desc"),
            )
        }
    }

    /**
     * Overseas-resilient unsigned Popular / Precious video feed (zero WBI requirement,
     * with `api.biliapi.net` overseas mirror fallback + static CDN `popular/precious`).
     */
    suspend fun getVideoPopularFeed(page: Int = 1): List<BiliVideoItem> {
        val safePage = ((page.coerceAtLeast(1) - 1) % 10) + 1
        for (host in listOf("https://api.bilibili.com", "https://api.biliapi.net")) {
            val popular = runCatching {
                val root = http.getBiliJson(
                    baseUrl = "$host/x/web-interface/popular",
                    params = mapOf("pn" to safePage.toString(), "ps" to "20"),
                    signed = false,
                )
                root["data"].asObj()?.get("list").asArr().orEmpty().mapNotNull { el ->
                    parseArchiveVideoItem(el.asObj())
                }
            }.getOrDefault(emptyList())
            if (popular.isNotEmpty()) return popular
        }

        // Static CDN-backed fallback ("入站必刷") — works reliably across international/overseas networks
        for (host in listOf("https://api.bilibili.com", "https://api.biliapi.net")) {
            val precious = runCatching {
                val root = http.getBiliJson(
                    baseUrl = "$host/x/web-interface/popular/precious",
                    params = mapOf("page_size" to "20", "page" to safePage.toString()),
                    signed = false,
                )
                root["data"].asObj()?.get("list").asArr().orEmpty().mapNotNull { el ->
                    parseArchiveVideoItem(el.asObj())
                }
            }.getOrDefault(emptyList())
            if (precious.isNotEmpty()) return precious
        }
        return emptyList()
    }

    suspend fun getVideoHomeFeed(page: Int = 1): List<BiliVideoItem> {
        val safePage = page.coerceAtLeast(1)
        val isLoggedIn = http.cookieJar.isLoggedIn()

        if (isLoggedIn) {
            val wbiRcmd = withTimeoutOrNull(4_500L) {
                runCatching {
                    val root = http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/web-interface/wbi/index/top/feed/rcmd",
                        params = mapOf(
                            "fresh_type" to "4",
                            "ps" to "18",
                            "fresh_idx" to safePage.toString(),
                            "fresh_idx_1h" to safePage.toString(),
                        ),
                        signed = true,
                    )
                    root["data"].asObj()?.get("item").asArr().orEmpty().mapNotNull { el ->
                        parseRcmdVideoItem(el.asObj())
                    }
                }.getOrDefault(emptyList())
            }.orEmpty()
            if (wbiRcmd.size >= 6) return wbiRcmd
        }

        // Public Bilibili Popular Feed (works reliably for guests, logged-in users, and overseas networks!)
        val popularPage = if (!isLoggedIn) (1..10).random() else ((safePage - 1) % 10) + 1
        return getVideoPopularFeed(popularPage)
    }

    suspend fun getVideoAllRanking(): List<BiliVideoItem> {
        val ranked = runCatching {
            val root = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/web-interface/ranking/v2",
                params = mapOf("rid" to "0", "type" to "all"),
                signed = false,
            )
            root["data"].asObj()?.get("list").asArr().orEmpty().mapNotNull { el ->
                parseArchiveVideoItem(el.asObj())
            }
        }.getOrElse {
            runCatching {
                val root = http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/web-interface/ranking/v2",
                    params = mapOf("rid" to "0", "type" to "all"),
                    signed = true,
                )
                root["data"].asObj()?.get("list").asArr().orEmpty().mapNotNull { el ->
                    parseArchiveVideoItem(el.asObj())
                }
            }.getOrDefault(emptyList())
        }
        val distinct = ranked.distinctBy { it.bvid }
        return if (distinct.isNotEmpty()) distinct else getVideoPopularFeed(1)
    }

    suspend fun getVideoRegionFeed(regionRid: Int, page: Int = 1): List<BiliVideoItem> {
        val safePage = page.coerceAtLeast(1)
        // Verified overseas-safe unsigned zone ranking (`ranking/v2` returns 100 real zone videos with HTTP 200!)
        if (regionRid > 0) {
            val ranked = runCatching {
                val root = http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/web-interface/ranking/v2",
                    params = mapOf("rid" to regionRid.toString(), "type" to "all"),
                    signed = false,
                )
                root["data"].asObj()?.get("list").asArr().orEmpty().mapNotNull { el ->
                    parseArchiveVideoItem(el.asObj())
                }
            }.getOrElse {
                runCatching {
                    val root = http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/web-interface/ranking/v2",
                        params = mapOf("rid" to regionRid.toString(), "type" to "all"),
                        signed = true,
                    )
                    root["data"].asObj()?.get("list").asArr().orEmpty().mapNotNull { el ->
                        parseArchiveVideoItem(el.asObj())
                    }
                }.getOrDefault(emptyList())
            }
            if (ranked.isNotEmpty()) {
                // Paginate smoothly across the 100-item zone list so pull-to-refresh surfaces fresh videos
                val offset = ((safePage - 1) * 18) % ranked.size
                val rotated = ranked.drop(offset) + ranked.take(offset)
                return rotated.take(24)
            }
        }
        return getVideoPopularFeed(safePage)
    }

    suspend fun searchVideos(
        keyword: String,
        page: Int = 1,
        order: String = "totalrank",
    ): List<BiliVideoItem> {
        val trimmed = keyword.trim()
        if (trimmed.isBlank()) return emptyList()

        resolveInputToBvid(trimmed)?.let { bvid ->
            return runCatching { listOf(getVideoWatchMeta(bvid)) }.getOrDefault(emptyList())
        }

        val searchReferer = "https://search.bilibili.com/all?keyword=${java.net.URLEncoder.encode(trimmed, "UTF-8")}"
        val searchOrigin = "https://search.bilibili.com"
        val params = mapOf(
            "search_type" to "video",
            "keyword" to trimmed,
            "page" to page.coerceAtLeast(1).toString(),
            "page_size" to "20",
            "order" to order,
        )

        fun parseSearchArray(arr: JsonArray?): List<BiliVideoItem> = arr.orEmpty().mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val bvid = obj.str("bvid").trim()
            if (bvid.isBlank()) return@mapNotNull null
            val title = TitleCleaner.stripHtml(obj.str("title")).trim()
            if (title.isBlank()) return@mapNotNull null
            BiliVideoItem(
                bvid = bvid,
                aid = obj.long("aid"),
                title = title,
                desc = TitleCleaner.stripHtml(obj.str("description")).trim(),
                coverUrl = AvBvConverter.normalizeImageUrl(obj.str("pic")),
                authorName = TitleCleaner.stripHtml(obj.str("author")).ifBlank { "B站UP主" },
                authorMid = obj.long("mid"),
                authorAvatar = AvBvConverter.normalizeImageUrl(obj.str("upic")),
                durationSec = Formatters.parseBiliDuration(obj.str("duration")),
                viewCount = obj.long("play"),
                likeCount = obj.long("like"),
                replyCount = obj.long("review"),
                favoriteCount = obj.long("favorites"),
                publishTimeSec = obj.long("pubdate"),
                tname = obj.str("typename"),
            )
        }

        val isLoggedIn = http.cookieJar.isLoggedIn()
        val primaryRoot = if (isLoggedIn) {
            runCatching {
                http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/web-interface/wbi/search/type",
                    params = params,
                    signed = true,
                    referer = searchReferer,
                    origin = searchOrigin,
                )
            }.getOrElse {
                runCatching {
                    http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/web-interface/search/type",
                        params = params,
                        signed = false,
                        referer = searchReferer,
                        origin = searchOrigin,
                    )
                }.getOrNull()
            }
        } else {
            runCatching {
                http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/web-interface/search/type",
                    params = params,
                    signed = false,
                    referer = searchReferer,
                    origin = searchOrigin,
                )
            }.getOrElse {
                runCatching {
                    http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/web-interface/wbi/search/type",
                        params = params,
                        signed = true,
                        referer = searchReferer,
                        origin = searchOrigin,
                    )
                }.getOrNull()
            }
        }

        val primary = parseSearchArray(primaryRoot?.get("data").asObj()?.get("result").asArr())
        if (primary.isNotEmpty()) return primary

        val allRoot = runCatching {
            http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/web-interface/search/all/v2",
                params = mapOf("keyword" to trimmed, "page" to page.coerceAtLeast(1).toString()),
                signed = false,
                referer = searchReferer,
                origin = searchOrigin,
            )
        }.getOrNull()
        val videoSection = allRoot?.get("data").asObj()?.get("result").asArr().orEmpty()
            .firstOrNull { it.asObj()?.str("result_type") == "video" }
            ?.asObj()?.get("data").asArr()
        return parseSearchArray(videoSection)
    }

    suspend fun getRelatedVideos(bvid: String): List<BiliVideoItem> {
        return runCatching {
            val root = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/web-interface/archive/related",
                params = mapOf("bvid" to bvid),
                signed = false,
            )
            root["data"].asArr().orEmpty().mapNotNull { el ->
                parseArchiveVideoItem(el.asObj())
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Fetches other similar video uploads by the same Bilibili UP uploader:
     * 1) Queries WBI-signed `/x/space/wbi/arc/search` for the uploader's catalog and resolves
     *    partition names from `tlist` so same-category ("同类") uploads rank first.
     * 2) Falls back to `relatedHint` same-UP matches and keyword-filtered `searchVideos`
     *    if WBI rate-limits or `mid <= 0L`.
     */
    suspend fun getAuthorSimilarVideos(
        mid: Long,
        authorName: String,
        authorAvatar: String = "",
        currentBvid: String,
        currentTitle: String = "",
        currentTname: String = "",
        relatedHint: List<BiliVideoItem> = emptyList(),
    ): List<BiliVideoItem> {
        val merged = LinkedHashMap<String, BiliVideoItem>()

        // 1. Primary: Official WBI-signed UP space uploads
        if (mid > 0L) {
            runCatching {
                val root = http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/space/wbi/arc/search",
                    params = mapOf(
                        "mid" to mid.toString(),
                        "pn" to "1",
                        "ps" to "30",
                        "order" to "pubdate",
                    ),
                    signed = true,
                )
                val listObj = root["data"].asObj()?.get("list").asObj()
                val tlistObj = listObj?.get("tlist").asObj()
                val tidNameMap = HashMap<Int, String>()
                tlistObj?.values?.forEach { el ->
                    val tObj = el.asObj() ?: return@forEach
                    val tid = tObj.int("tid")
                    val name = tObj.str("name")
                    if (tid > 0 && name.isNotBlank()) tidNameMap[tid] = name
                }
                val vlist = listObj?.get("vlist").asArr().orEmpty()
                vlist.forEach { el ->
                    val obj = el.asObj() ?: return@forEach
                    val bv = obj.str("bvid")
                    if (bv.isBlank() || bv == currentBvid) return@forEach
                    val rawTitle = TitleCleaner.stripHtml(obj.str("title"))
                    val typeId = obj.int("typeid")
                    val resolvedTname = tidNameMap[typeId].orEmpty()
                    merged.putIfAbsent(
                        bv,
                        BiliVideoItem(
                            bvid = bv,
                            aid = obj.long("aid"),
                            title = rawTitle,
                            desc = obj.str("description"),
                            coverUrl = AvBvConverter.normalizeImageUrl(obj.str("pic")),
                            authorName = obj.str("author").ifBlank { authorName },
                            authorMid = mid,
                            authorAvatar = authorAvatar,
                            durationSec = Formatters.parseBiliDuration(obj.str("length")),
                            viewCount = obj.long("play"),
                            replyCount = obj.long("comment"),
                            publishTimeSec = obj.long("created"),
                            tname = resolvedTname,
                        ),
                    )
                }
            }
        }

        // 2. Merge same-UP items already present in related videos
        relatedHint.forEach { rel ->
            if (rel.bvid.isNotBlank() && rel.bvid != currentBvid) {
                val sameAuthor = (mid > 0L && rel.authorMid == mid) ||
                    (authorName.isNotBlank() && rel.authorName.equals(authorName, ignoreCase = true))
                if (sameAuthor) {
                    merged.putIfAbsent(rel.bvid, rel)
                }
            }
        }

        // 3. Fallback: Bilibili search scoped to author + category if space API returned too few
        if (merged.size < 4 && authorName.isNotBlank()) {
            runCatching {
                val q = listOf(authorName.trim(), currentTname.trim())
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                val searched = searchVideos(keyword = q, page = 1)
                searched.forEach { item ->
                    if (item.bvid.isNotBlank() && item.bvid != currentBvid) {
                        val sameAuthor = (mid > 0L && item.authorMid == mid) ||
                            item.authorName.equals(authorName, ignoreCase = true)
                        if (sameAuthor) {
                            merged.putIfAbsent(item.bvid, item)
                        }
                    }
                }
            }
        }

        val candidates = merged.values.toList()
        if (candidates.size <= 1) return candidates

        // Rank same-category ("同类") & topic-similar uploads to the front
        val normCurrentTname = currentTname.trim().lowercase()
        val titleTokens = Regex("[\\p{IsHan}]{2}|[a-zA-Z0-9]{3,}")
            .findAll(currentTitle.lowercase())
            .map { it.value }
            .distinct()
            .take(12)
            .toList()

        return candidates.sortedByDescending { item ->
            var score = 0
            val itemTname = item.tname.trim().lowercase()
            if (normCurrentTname.isNotBlank() && itemTname.isNotBlank()) {
                if (itemTname == normCurrentTname) {
                    score += 120
                } else if (itemTname.contains(normCurrentTname) || normCurrentTname.contains(itemTname)) {
                    score += 80
                }
            }
            val lowerTitle = item.title.lowercase()
            var tokenHits = 0
            for (tk in titleTokens) {
                if (lowerTitle.contains(tk)) {
                    tokenHits++
                    if (tokenHits >= 5) break
                }
            }
            score += tokenHits * 18
            // Tie-breaker: favor higher-play uploads slightly
            score += (item.viewCount.coerceAtMost(5_000_000L) / 250_000L).toInt()
            score
        }
    }

    suspend fun getVideoWatchMeta(bvid: String): BiliVideoItem = coroutineScope {
        val viewRoot = runCatching {
            http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/web-interface/view",
                params = mapOf("bvid" to bvid),
                signed = false,
            )
        }.getOrElse {
            http.getBiliJson(
                baseUrl = "https://api.biliapi.net/x/web-interface/view",
                params = mapOf("bvid" to bvid),
                signed = false,
            )
        }
        val data = viewRoot["data"].asObj() ?: throw BiliApiException(-404, "未找到该视频信息")
        val aid = data.long("aid")
        val cid = data.long("cid").takeIf { it > 0L }
            ?: data["pages"].asArr()?.firstOrNull().asObj()?.long("cid") ?: 0L
        val owner = data["owner"].asObj()
        val stat = data["stat"].asObj()
        val mid = owner?.long("mid") ?: 0L

        val isLoggedIn = http.cookieJar.isLoggedIn()
        val likedDef = if (isLoggedIn) {
            async {
                runCatching {
                    val r = http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/web-interface/archive/has/like",
                        params = mapOf("bvid" to bvid),
                        signed = false,
                    )
                    r.int("data", 0) == 1
                }.getOrDefault(false)
            }
        } else null

        val coinedDef = if (isLoggedIn) {
            async {
                runCatching {
                    val r = http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/web-interface/archive/coins",
                        params = mapOf("bvid" to bvid),
                        signed = false,
                    )
                    (r["data"].asObj()?.int("multiply", 0) ?: 0) > 0
                }.getOrDefault(false)
            }
        } else null

        val favDef = if (isLoggedIn && aid > 0L) {
            async {
                runCatching {
                    val r = http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/v2/fav/video/favoured",
                        params = mapOf("aid" to aid.toString()),
                        signed = false,
                    )
                    r["data"].asObj()?.bool("favoured", false) == true
                }.getOrDefault(false)
            }
        } else null

        val followDef = if (isLoggedIn && mid > 0L) {
            async {
                runCatching {
                    val r = http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/relation",
                        params = mapOf("fid" to mid.toString()),
                        signed = false,
                    )
                    val attr = r["data"].asObj()?.int("attribute", 0) ?: 0
                    attr == 2 || attr == 6
                }.getOrDefault(false)
            }
        } else null

        val base = BiliVideoItem(
            bvid = data.str("bvid").ifBlank { bvid },
            aid = aid,
            cid = cid,
            title = TitleCleaner.stripHtml(data.str("title")).trim(),
            desc = data.str("desc").trim(),
            coverUrl = AvBvConverter.normalizeImageUrl(data.str("pic")),
            authorName = owner?.str("name").orEmpty().ifBlank { "B站UP主" },
            authorMid = mid,
            authorAvatar = AvBvConverter.normalizeImageUrl(owner?.str("face")),
            durationSec = data.int("duration"),
            viewCount = stat?.long("view") ?: 0L,
            likeCount = stat?.long("like") ?: 0L,
            coinCount = stat?.long("coin") ?: 0L,
            replyCount = stat?.long("reply") ?: 0L,
            favoriteCount = stat?.long("favorite") ?: 0L,
            publishTimeSec = data.long("pubdate").takeIf { it > 0L } ?: data.long("ctime"),
            tname = data.str("tname"),
            isLiked = likedDef?.await() ?: false,
            isCoined = coinedDef?.await() ?: false,
            isFavorited = favDef?.await() ?: false,
            isAuthorFollowed = followDef?.await() ?: false,
        )
        enrichVideoAuthors(listOf(base)).firstOrNull() ?: base
    }

    /**
     * Resolves playable Bilibili video + audio DASH streams (or muxed durl fallback)
     * across available qualities (1080P60 / 1080P / 720P / 480P / 360P).
     * Prefers H.264/AVC (`codecid=7`) & HEVC (`codecid=12`) for silky hardware decoding.
     */
    suspend fun resolveVideoStreams(
        bvid: String,
        cid: Long,
        preferredQn: Int = 80,
    ): BiliVideoPlayResult {
        val effectiveCid = if (cid > 0L) cid else getVideoDetail(bvid).cid
        if (effectiveCid <= 0L) throw BiliApiException(-404, "无法解析视频 CID")

        val isLoggedIn = http.cookieJar.isLoggedIn()
        val dashParams = mapOf(
            "bvid" to bvid,
            "cid" to effectiveCid.toString(),
            "qn" to preferredQn.toString(),
            "fnval" to "4048",
            "fnver" to "0",
            "fourk" to "1",
        )
        val attempts: List<suspend () -> JsonObject> = if (isLoggedIn) {
            listOf(
                { http.getBiliJson("https://api.bilibili.com/x/player/wbi/playurl", params = dashParams, signed = true) },
                { http.getBiliJson("https://api.bilibili.com/x/player/playurl", params = dashParams, signed = false) },
                {
                    http.getBiliJson(
                        "https://api.bilibili.com/x/player/playurl",
                        params = mapOf("bvid" to bvid, "cid" to effectiveCid.toString(), "fnval" to "16", "qn" to "64"),
                        signed = false,
                    )
                },
                {
                    http.getBiliJson(
                        "https://api.biliapi.net/x/player/playurl",
                        params = dashParams,
                        signed = false,
                    )
                },
                {
                    http.getBiliJson(
                        "https://api.bilibili.com/x/player/playurl",
                        params = mapOf("bvid" to bvid, "cid" to effectiveCid.toString(), "platform" to "html5", "high_quality" to "1", "qn" to "64"),
                        signed = false,
                    )
                },
            )
        } else {
            listOf(
                { http.getBiliJson("https://api.bilibili.com/x/player/playurl", params = dashParams, signed = false) },
                { http.getBiliJson("https://api.bilibili.com/x/player/wbi/playurl", params = dashParams, signed = true) },
                {
                    http.getBiliJson(
                        "https://api.bilibili.com/x/player/playurl",
                        params = mapOf("bvid" to bvid, "cid" to effectiveCid.toString(), "fnval" to "16", "qn" to "64"),
                        signed = false,
                    )
                },
                {
                    http.getBiliJson(
                        "https://api.biliapi.net/x/player/playurl",
                        params = dashParams,
                        signed = false,
                    )
                },
                {
                    http.getBiliJson(
                        "https://api.bilibili.com/x/player/playurl",
                        params = mapOf("bvid" to bvid, "cid" to effectiveCid.toString(), "platform" to "html5", "high_quality" to "1", "qn" to "64"),
                        signed = false,
                    )
                },
            )
        }

        fun qnLabelOf(qn: Int): String = when (qn) {
            120 -> "4K"
            116 -> "1080P 60帧"
            112 -> "1080P+"
            80 -> "1080P"
            64 -> "720P"
            32 -> "480P"
            16 -> "360P"
            else -> "${qn}P"
        }

        var options: List<BiliVideoQualityOption> = emptyList()
        var lastErr: Throwable? = null
        for (attempt in attempts) {
            val res = runCatching { attempt() }
            if (res.isFailure) {
                lastErr = res.exceptionOrNull()
                continue
            }
            val data = res.getOrNull()?.get("data").asObj() ?: continue
            val dash = data["dash"].asObj()
            if (dash != null) {
                val audioCandidates = dash["audio"].asArr().orEmpty().mapNotNull { it.asObj()?.let { o -> parseDashAudioItem(o) } }
                val bestAudio = audioCandidates
                    .sortedByDescending { qualityRank(it.qualityId, it.bandwidth) }
                    .firstOrNull { it.qualityId == 30280 || it.qualityId == 30232 || it.qualityId == 30216 }
                    ?: audioCandidates.firstOrNull()

                // Pick best codec per qn: AVC (7) > HEVC (12) > AV1 (13) for smooth Android hardware decode
                val byQn = linkedMapOf<Int, Pair<Int, BiliVideoQualityOption>>()
                dash["video"].asArr().orEmpty().forEach { el ->
                    val vo = el.asObj() ?: return@forEach
                    val qn = vo.int("id", 0)
                    if (qn <= 0) return@forEach
                    val codecId = vo.int("codecid", 7)
                    val codecPriority = if (http.isOverseasOrProxyActive) {
                        // Over VPN/proxy: prefer HEVC/H.265 (~50% lower bitrate for same 1080P sharpness!)
                        when (codecId) {
                            12 -> 3  // H.265 / HEVC
                            7 -> 2   // H.264 / AVC
                            else -> 1
                        }
                    } else {
                        when (codecId) {
                            7 -> 3   // H.264 / AVC (universal hardware decode)
                            12 -> 2  // H.265 / HEVC
                            else -> 1
                        }
                    }
                    val rawBase = vo.str("baseUrl").ifBlank { vo.str("base_url") }
                    val rawBackups = (vo["backupUrl"] ?: vo["backup_url"]).asArr().orEmpty()
                        .mapNotNull { it.asPrim()?.contentOrNull }
                        .filter { it.isNotBlank() }
                    val ranked = appendOverseasCdnMirrors(
                        (listOf(rawBase) + rawBackups)
                            .filter { it.isNotBlank() }
                            .distinct()
                            .sortedBy { cdnStabilityTier(it) }
                    )
                    val audioRanked = bestAudio?.let { ba ->
                        appendOverseasCdnMirrors(
                            (listOf(ba.url) + ba.backupUrls)
                                .filter { it.isNotBlank() }
                                .distinct()
                        )
                    }.orEmpty()
                    val vUrl = ranked.firstOrNull() ?: return@forEach
                    val streamW = vo.int("width", 0)
                    val streamH = vo.int("height", 0)
                    if (streamW > 0 && streamH > 0 && videoAspectCache[bvid] == null) {
                        videoAspectCache[bvid] = (streamW.toFloat() / streamH.toFloat()).coerceIn(0.25f, 4.0f)
                    }
                    val opt = BiliVideoQualityOption(
                        qn = qn,
                        label = qnLabelOf(qn),
                        videoUrl = vUrl,
                        videoBackups = ranked.drop(1),
                        audioUrl = audioRanked.firstOrNull().orEmpty(),
                        audioBackups = audioRanked.drop(1),
                        mimeType = vo.str("mimeType").ifBlank { vo.str("mime_type").ifBlank { "video/mp4" } },
                        isMuxedDurl = false,
                        width = streamW,
                        height = streamH,
                    )
                    val existing = byQn[qn]
                    if (existing == null || codecPriority > existing.first) {
                        byQn[qn] = codecPriority to opt
                    }
                }
                val sortedOpts = byQn.values.map { it.second }.sortedByDescending { it.qn }
                if (sortedOpts.isNotEmpty()) {
                    options = sortedOpts
                    break
                }
            }
            val durl = data["durl"].asArr()?.firstOrNull().asObj()
            val dUrlStr = durl?.str("url").orEmpty()
            if (dUrlStr.isNotBlank()) {
                val backups = durl?.get("backup_url").asArr().orEmpty()
                    .mapNotNull { it.asPrim()?.contentOrNull }
                    .filter { it.isNotBlank() }
                val ranked = appendOverseasCdnMirrors(
                    (listOf(dUrlStr) + backups).distinct().sortedBy { cdnStabilityTier(it) }
                )
                val qn = data.int("quality", 64)
                options = listOf(
                    BiliVideoQualityOption(
                        qn = qn,
                        label = qnLabelOf(qn),
                        videoUrl = ranked.first(),
                        videoBackups = ranked.drop(1),
                        isMuxedDurl = true,
                    )
                )
                break
            }
        }

        if (options.isEmpty()) {
            if (lastErr is BiliApiException) throw lastErr
            throw BiliApiException(-404, "暂无可播放的视频流，请稍后重试")
        }
        val activeIdx = options.indexOfFirst { it.qn == preferredQn }
            .takeIf { it >= 0 }
            ?: options.indexOfFirst { it.qn <= preferredQn }.takeIf { it >= 0 }
            ?: 0
        val finalOptions = if (http.isOverseasOrProxyActive && activeIdx in options.indices) {
            val active = options[activeIdx]
            val (racedVideo, racedAudio) = coroutineScope {
                val videoDef = async {
                    http.raceFastestMediaUrl(listOf(active.videoUrl) + active.videoBackups)
                }
                val audioDef = async {
                    if (active.audioUrl.isNotBlank()) {
                        http.raceFastestMediaUrl(listOf(active.audioUrl) + active.audioBackups)
                    } else {
                        emptyList()
                    }
                }
                videoDef.await() to audioDef.await()
            }
            options.mapIndexed { idx, opt ->
                if (idx == activeIdx) {
                    opt.copy(
                        videoUrl = racedVideo.firstOrNull() ?: opt.videoUrl,
                        videoBackups = if (racedVideo.isNotEmpty()) racedVideo.drop(1) else opt.videoBackups,
                        audioUrl = racedAudio.firstOrNull() ?: opt.audioUrl,
                        audioBackups = if (racedAudio.isNotEmpty()) racedAudio.drop(1) else opt.audioBackups,
                    )
                } else {
                    opt
                }
            }
        } else {
            options
        }
        return BiliVideoPlayResult(cid = effectiveCid, options = finalOptions, activeIndex = activeIdx)
    }

    /**
     * Overseas/proxy-safe single-stream MP4 (`platform=html5`) fallback when dual-socket DASH streams
     * fail or timeout on international networks.
     */
    suspend fun resolveVideoHtml5Fallback(
        bvid: String,
        cid: Long,
    ): BiliVideoQualityOption? {
        val effectiveCid = if (cid > 0L) cid else runCatching { getVideoDetail(bvid).cid }.getOrDefault(0L)
        if (effectiveCid <= 0L) return null
            val resp = listOf("https://api.bilibili.com", "https://api.biliapi.net").firstNotNullOfOrNull { host ->
                runCatching {
                    http.getBiliJson(
                        baseUrl = "$host/x/player/playurl",
                        params = mapOf(
                            "bvid" to bvid,
                            "cid" to effectiveCid.toString(),
                            "platform" to "html5",
                            "high_quality" to "1",
                            "qn" to "64",
                        ),
                        signed = false,
                    )
                }.getOrNull()
            } ?: return null
            val data = resp["data"].asObj() ?: return null
            val durl = data["durl"].asArr()?.firstOrNull().asObj() ?: return null
            val url = durl.str("url")
            if (url.isBlank()) return null
            val backups = durl["backup_url"].asArr().orEmpty()
                .mapNotNull { it.asPrim()?.contentOrNull }
                .filter { it.isNotBlank() }
            val ranked = appendOverseasCdnMirrors(
                (listOf(url) + backups).distinct().sortedBy { cdnStabilityTier(it) }
            )
        val qn = data.int("quality", 64)
        return BiliVideoQualityOption(
            qn = qn,
            label = if (qn >= 64) "720P 兼容" else "480P 兼容",
            videoUrl = ranked.first(),
            videoBackups = ranked.drop(1),
            isMuxedDurl = true,
        )
    }

    /**
     * Fetches real Bilibili video danmaku via guest-safe XML endpoint (`comment.bilibili.com/{cid}.xml`
     * with `api.bilibili.com/x/v1/dm/list.so?oid={cid}` fallback). Automatically handles raw DEFLATE,
     * zlib DEFLATE, GZIP, or plain UTF-8 XML responses and parses them with Android's native XmlPullParser.
     */
    suspend fun getVideoDanmaku(cid: Long): List<BiliDanmakuItem> = withContext(Dispatchers.IO) {
        if (cid <= 0L) return@withContext emptyList()
        val urls = listOf(
            "https://comment.bilibili.com/$cid.xml",
            "https://api.bilibili.com/x/v1/dm/list.so?oid=$cid",
        )
        for (url in urls) {
            val xmlText = runCatching {
                val req = okhttp3.Request.Builder()
                    .url(url)
                    .header("Accept", "application/xml, text/xml, */*")
                    .header("Accept-Encoding", "deflate, gzip")
                    .build()
                http.apiClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val raw = resp.body?.bytes() ?: return@use null
                    if (raw.isEmpty()) return@use null
                    decodeDanmakuPayload(raw)
                }
            }.getOrNull()
            if (!xmlText.isNullOrBlank() && xmlText.contains("<d ")) {
                val parsed = parseBiliDanmakuXml(xmlText)
                if (parsed.isNotEmpty()) return@withContext parsed
            }
        }
        emptyList()
    }

    private fun decodeDanmakuPayload(raw: ByteArray): String {
        val trimmedHead = raw.indexOfFirst { it != ' '.code.toByte() && it != '\n'.code.toByte() && it != '\r'.code.toByte() && it != '\t'.code.toByte() }
        // Plain UTF-8 XML (with or without UTF-8 BOM)
        if (
            (trimmedHead >= 0 && raw[trimmedHead] == '<'.code.toByte()) ||
            (raw.size >= 4 && raw[0] == 0xEF.toByte() && raw[1] == 0xBB.toByte() && raw[2] == 0xBF.toByte() && raw[3] == '<'.code.toByte())
        ) {
            return raw.toString(Charsets.UTF_8)
        }
        // GZIP magic bytes (0x1F 0x8B)
        if (raw.size >= 2 && raw[0] == 0x1F.toByte() && raw[1] == 0x8B.toByte()) {
            runCatching {
                java.util.zip.GZIPInputStream(java.io.ByteArrayInputStream(raw)).use { gis ->
                    return gis.readBytes().toString(Charsets.UTF_8)
                }
            }
        }
        // Raw DEFLATE (RFC 1951, nowrap = true — Bilibili's standard encoding for list.so / {cid}.xml)
        runCatching {
            val inflater = java.util.zip.Inflater(true)
            try {
                java.util.zip.InflaterInputStream(java.io.ByteArrayInputStream(raw), inflater).use { iis ->
                    return iis.readBytes().toString(Charsets.UTF_8)
                }
            } finally {
                inflater.end()
            }
        }
        // Zlib-wrapped DEFLATE fallback (nowrap = false)
        runCatching {
            val inflater = java.util.zip.Inflater(false)
            try {
                java.util.zip.InflaterInputStream(java.io.ByteArrayInputStream(raw), inflater).use { iis ->
                    return iis.readBytes().toString(Charsets.UTF_8)
                }
            } finally {
                inflater.end()
            }
        }
        return raw.toString(Charsets.UTF_8)
    }

    private fun parseBiliDanmakuXml(xml: String): List<BiliDanmakuItem> {
        val list = ArrayList<BiliDanmakuItem>(512)
        runCatching {
            val parser = android.util.Xml.newPullParser()
            parser.setInput(java.io.StringReader(xml))
            var event = parser.eventType
            while (event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (event == org.xmlpull.v1.XmlPullParser.START_TAG && parser.name == "d") {
                    val pAttr = parser.getAttributeValue(null, "p")
                    val text = runCatching { parser.nextText() }.getOrNull()?.trim().orEmpty()
                    if (!pAttr.isNullOrBlank() && text.isNotBlank() && text.length <= 120) {
                        val parts = pAttr.split(',')
                        if (parts.size >= 4) {
                            val sec = parts[0].toDoubleOrNull()
                            val mode = parts[1].toIntOrNull() ?: 1
                            val fontSize = parts[2].toIntOrNull() ?: 25
                            val colorRgb = (parts[3].toIntOrNull() ?: 0xFFFFFF) and 0xFFFFFF
                            // Support standard rolling (1..3), bottom (4), top (5) danmaku
                            if (sec != null && sec >= 0.0 && mode in 1..5) {
                                list.add(
                                    BiliDanmakuItem(
                                        timeMs = (sec * 1000.0).toLong(),
                                        text = text.replace("\n", " "),
                                        mode = mode,
                                        colorRgb = colorRgb,
                                        fontSizeSp = fontSize,
                                    )
                                )
                            }
                        }
                    }
                }
                event = parser.next()
            }
        }
        list.sortBy { it.timeMs }
        return if (list.size > 5000) list.take(5000) else list
    }

    suspend fun coinVideo(
        aid: Long,
        multiply: Int = 1,
        selectLike: Boolean = true,
    ): Result<Unit> = runCatching {
        if (aid <= 0L) throw BiliApiException(-400, "视频稿件 ID 无效")
        val csrf = http.cookieJar.csrfToken()
        if (csrf.isBlank()) throw BiliApiException(-101, "请先在「我的」页面扫码登录 B 站账号后再投币")
        val count = multiply.coerceIn(1, 2)
        val resp = http.postForm(
            url = "https://api.bilibili.com/x/web-interface/coin/add",
            fields = mapOf(
                "aid" to aid.toString(),
                "multiply" to count.toString(),
                "select_like" to if (selectLike) "1" else "0",
                "cross_domain" to "true",
                "csrf" to csrf,
            ),
        )
        val code = resp.int("code", -1)
        if (code != 0) {
            val msg = when (code) {
                -101 -> "B 站登录已过期，请重新扫码登录"
                -104 -> "硬币余额不足"
                34005 -> "已经给这个视频投满硬币啦"
                34003 -> "不能给自己的稿件投币"
                else -> resp.str("message").ifBlank { "投币失败（$code）" }
            }
            throw BiliApiException(code, msg)
        }
    }

    /**
     * Collects rich, timestamped ground-truth context for DeepSeek Video AI analysis:
     * 1. Real Bilibili CC/AI Subtitles + Creator Viewpoint Chapters (`/x/player/wbi/v2`)
     * 2. Bilibili Official AI Summary & Timestamped Outline (`/x/web-interface/view/conclusion/get`)
     * 3. Video Tags (`/x/tag/archive/tags`)
     * 4. Top Hot Comments + Evenly-Sampled Timestamped Danmaku
     */
    suspend fun getVideoAiContext(
        video: BiliVideoItem,
        danmakus: List<BiliDanmakuItem> = emptyList(),
    ): BiliVideoAiContext = coroutineScope {
        val effectiveCid = video.cid.takeIf { it > 0L }
            ?: runCatching { getVideoDetail(video.bvid).cid }.getOrDefault(0L)

        val playerInfoDef = async {
            if (effectiveCid <= 0L) return@async Pair(emptyList<BiliVideoSubtitleLine>(), emptyList<BiliVideoChapter>())
            withTimeoutOrNull(7_000L) {
                runCatching {
                    val root = runCatching {
                        http.getBiliJson(
                            baseUrl = "https://api.bilibili.com/x/player/wbi/v2",
                            params = mapOf("bvid" to video.bvid, "cid" to effectiveCid.toString()),
                            signed = true,
                        )
                    }.getOrElse {
                        http.getBiliJson(
                            baseUrl = "https://api.bilibili.com/x/player/v2",
                            params = mapOf("bvid" to video.bvid, "cid" to effectiveCid.toString()),
                            signed = false,
                        )
                    }
                    val data = root["data"].asObj() ?: return@runCatching Pair(emptyList(), emptyList())

                    // Creator chapter markers (`view_points`)
                    val viewPointChapters = data["view_points"].asArr().orEmpty().mapNotNull { el ->
                        val o = el.asObj() ?: return@mapNotNull null
                        val content = o.str("content").trim()
                        val from = o.int("from", -1)
                        if (content.isNotBlank() && from >= 0) BiliVideoChapter(content, from) else null
                    }

                    // Subtitle tracks (prefer Chinese CC / AI-ZH subtitles)
                    val subArr = data["subtitle"].asObj()?.get("subtitles").asArr().orEmpty().mapNotNull { it.asObj() }
                    val bestSub = subArr.firstOrNull { it.str("lan").startsWith("zh", ignoreCase = true) }
                        ?: subArr.firstOrNull { it.str("lan").contains("zh", ignoreCase = true) }
                        ?: subArr.firstOrNull()
                    val subUrl = bestSub?.str("subtitle_url")?.trim().orEmpty().let { u ->
                        when {
                            u.startsWith("//") -> "https:$u"
                            u.startsWith("http://") -> u.replaceFirst("http://", "https://")
                            else -> u
                        }
                    }
                    val lines = if (subUrl.isNotBlank()) {
                        runCatching {
                            val subJson = http.getRawJson(subUrl, client = http.externalClient).asObj()
                            subJson?.get("body").asArr().orEmpty().mapNotNull { el ->
                                val o = el.asObj() ?: return@mapNotNull null
                                val text = o.str("content").replace("\n", " ").trim()
                                val from = o["from"]?.asPrim()?.contentOrNull?.toDoubleOrNull() ?: return@mapNotNull null
                                val to = o["to"]?.asPrim()?.contentOrNull?.toDoubleOrNull() ?: (from + 2.0)
                                if (text.isNotBlank()) BiliVideoSubtitleLine(from, to, text) else null
                            }
                        }.getOrDefault(emptyList())
                    } else emptyList()

                    Pair(lines, viewPointChapters)
                }.getOrDefault(Pair(emptyList(), emptyList()))
            } ?: Pair(emptyList(), emptyList())
        }

        val conclusionDef = async {
            if (effectiveCid <= 0L || video.authorMid <= 0L) return@async Pair("", emptyList<BiliVideoChapter>())
            withTimeoutOrNull(6_000L) {
                runCatching {
                    val root = http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/web-interface/view/conclusion/get",
                        params = mapOf(
                            "bvid" to video.bvid,
                            "cid" to effectiveCid.toString(),
                            "up_mid" to video.authorMid.toString(),
                        ),
                        signed = true,
                    )
                    val modelRes = root["data"].asObj()?.get("model_result").asObj()
                        ?: return@runCatching Pair("", emptyList<BiliVideoChapter>())
                    val summary = modelRes.str("summary").trim()
                    val chapters = mutableListOf<BiliVideoChapter>()
                    modelRes["outline"].asArr().orEmpty().forEach { el ->
                        val o = el.asObj() ?: return@forEach
                        val title = o.str("title").trim()
                        val ts = o.int("timestamp", -1)
                        if (title.isNotBlank() && ts >= 0) {
                            chapters += BiliVideoChapter(title, ts)
                        }
                        o["part_outline"].asArr().orEmpty().forEach { pel ->
                            val po = pel.asObj() ?: return@forEach
                            val pContent = po.str("content").trim()
                            val pTs = po.int("timestamp", -1)
                            if (pContent.isNotBlank() && pTs >= 0 && chapters.none { kotlin.math.abs(it.timestampSec - pTs) <= 3 }) {
                                chapters += BiliVideoChapter(pContent, pTs)
                            }
                        }
                    }
                    Pair(summary, chapters.toList())
                }.getOrDefault(Pair("", emptyList()))
            } ?: Pair("", emptyList())
        }

        val tagsDef = async {
            withTimeoutOrNull(4_500L) {
                runCatching {
                    val root = http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/tag/archive/tags",
                        params = mapOf("bvid" to video.bvid),
                        signed = false,
                    )
                    root["data"].asArr().orEmpty()
                        .mapNotNull { it.asObj()?.str("tag_name")?.trim()?.takeIf { t -> t.isNotBlank() } }
                        .distinct()
                        .take(12)
                }.getOrDefault(emptyList())
            }.orEmpty()
        }

        val commentsDef = async {
            if (video.aid <= 0L) return@async emptyList<String>()
            withTimeoutOrNull(5_000L) {
                runCatching {
                    getVideoComments(aid = video.aid, bvid = video.bvid, page = 1, sortMode = CommentSortMode.HOT)
                        .comments
                        .map { it.message.trim() }
                        .filter { it.length >= 6 }
                        .take(10)
                }.getOrDefault(emptyList())
            }.orEmpty()
        }

        val (subtitles, vpChapters) = playerInfoDef.await()
        val (officialSummary, outlineChapters) = conclusionDef.await()
        val tags = tagsDef.await()
        val topComments = commentsDef.await()

        val mergedChapters = (vpChapters + outlineChapters)
            .sortedBy { it.timestampSec }
            .fold(mutableListOf<BiliVideoChapter>()) { acc, ch ->
                if (acc.none { kotlin.math.abs(it.timestampSec - ch.timestampSec) <= 4 }) acc += ch
                acc
            }

        // Sample informative danmakus across the timeline while ALWAYS keeping sponsor/airdrop cues
        // so DeepSeek video Q&A and AI in-video ad detection see exact community timestamps.
        val informativeDanmaku = danmakus.filter { it.text.length in 2..48 }
        val adCueRegex = Regex("""恰饭|金主|广告|赞助|空降|小连招|硬广|软广|推广|商单|蓝链|领券|广告结束|正片""")
        val adCueSamples = informativeDanmaku
            .filter { adCueRegex.containsMatchIn(it.text) }
            .sortedBy { it.timeMs }
            .take(24)
            .map { (it.timeMs / 1000L).toInt() to it.text }
        val generalSource = informativeDanmaku.filter { it.text.length >= 4 }
        val generalSamples = if (generalSource.size <= 32) {
            generalSource.map { (it.timeMs / 1000L).toInt() to it.text }
        } else {
            val step = generalSource.size.toFloat() / 32f
            (0 until 32).map { i ->
                val dm = generalSource[(i * step).toInt().coerceIn(0, generalSource.lastIndex)]
                (dm.timeMs / 1000L).toInt() to dm.text
            }
        }
        val sampledDanmaku = (adCueSamples + generalSamples)
            .distinctBy { "${it.first}:${it.second}" }
            .sortedBy { it.first }

        BiliVideoAiContext(
            bvid = video.bvid,
            title = video.title,
            authorName = video.authorName,
            durationSec = video.durationSec,
            desc = video.desc,
            tname = video.tname,
            tags = tags,
            officialSummary = officialSummary,
            chapters = mergedChapters,
            subtitles = subtitles,
            topComments = topComments,
            sampledDanmakus = sampledDanmaku,
        )
    }

    suspend fun toggleVideoLike(bvid: String, like: Boolean): Result<Unit> = runCatching {
        val csrf = http.cookieJar.csrfToken()
        if (csrf.isBlank()) throw BiliApiException(-101, "请先在「我的」页面扫码登录 B 站账号后再点赞")
        val resp = http.postForm(
            url = "https://api.bilibili.com/x/web-interface/archive/like",
            fields = mapOf(
                "bvid" to bvid,
                "like" to if (like) "1" else "2",
                "csrf" to csrf,
            ),
        )
        val code = resp.int("code", -1)
        if (code != 0 && code != 65006) { // 65006 = already liked
            val msg = when (code) {
                -101 -> "B 站登录已过期，请重新扫码登录"
                else -> resp.str("message").ifBlank { "视频点赞失败（$code）" }
            }
            throw BiliApiException(code, msg)
        }
    }

    suspend fun reportVideo(
        aid: Long,
        reasonTid: Int,
        reasonLabel: String,
        detail: String = "",
    ): Result<String> = runCatching {
        if (aid <= 0L) throw BiliApiException(-400, "视频稿件 ID 无效")
        val csrf = http.cookieJar.csrfToken()
        if (csrf.isBlank()) {
            return@runCatching "已记录你的反馈（当前为游客模式，登录 B 站账号后可同步提交官方举报）"
        }
        val desc = buildString {
            append(reasonLabel)
            if (detail.isNotBlank()) append("：").append(detail.trim().take(200))
        }
        val resp = http.postForm(
            url = "https://api.bilibili.com/x/web-interface/appeal/v2/submit",
            fields = mapOf(
                "aid" to aid.toString(),
                "tid" to reasonTid.toString(),
                "desc" to desc,
                "attach" to "",
                "csrf" to csrf,
            ),
        )
        val code = resp.int("code", -1)
        when (code) {
            0 -> "已向 B 站提交举报，感谢你的反馈"
            -101 -> throw BiliApiException(-101, "B 站登录已过期，请重新扫码登录")
            62009 -> "你已经举报过这个视频啦，B 站正在处理中"
            else -> {
                val msg = resp.str("message").ifBlank { "举报提交失败（$code）" }
                throw BiliApiException(code, msg)
            }
        }
    }

    /**
     * Fetches all user-created Bilibili favorite folders together with whether each folder
     * already contains the specified video (`fav_state == 1`).
     */
    suspend fun getVideoFavoriteFolders(aid: Long): Result<List<BiliVideoFavFolderOption>> = runCatching {
        val mid = http.cookieJar.dedeUserId()
        if (mid <= 0L || http.cookieJar.csrfToken().isBlank()) {
            throw BiliApiException(-101, "请先在「我的」页面扫码登录 B 站账号后再收藏")
        }
        val params = linkedMapOf(
            "up_mid" to mid.toString(),
            "type" to "2",
        )
        if (aid > 0L) params["rid"] = aid.toString()
        val resp = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/v3/fav/folder/created/list-all",
            params = params,
            signed = false,
        )
        val arr = resp["data"].asObj()?.get("list").asArr().orEmpty()
        arr.mapNotNull { el ->
            val o = el.asObj() ?: return@mapNotNull null
            val mediaId = o.long("id")
            if (mediaId <= 0L) return@mapNotNull null
            val attr = o.int("attr", 0)
            BiliVideoFavFolderOption(
                mediaId = mediaId,
                title = o.str("title").ifBlank { "默认收藏夹" },
                mediaCount = o.int("media_count", 0),
                isPrivate = (attr and 1) == 1,
                containsVideo = o.int("fav_state", 0) == 1,
            )
        }
    }

    /**
     * Atomically adds/removes a Bilibili video across multiple user favorite folders.
     */
    suspend fun updateVideoFavoriteFolders(
        aid: Long,
        addMediaIds: List<Long>,
        delMediaIds: List<Long>,
    ): Result<Unit> = runCatching {
        if (aid <= 0L) throw BiliApiException(-400, "视频稿件 ID 无效")
        val csrf = http.cookieJar.csrfToken()
        if (csrf.isBlank()) throw BiliApiException(-101, "请先在「我的」页面扫码登录 B 站账号后再收藏")
        if (addMediaIds.isEmpty() && delMediaIds.isEmpty()) return@runCatching
        val fields = linkedMapOf(
            "rid" to aid.toString(),
            "type" to "2",
            "csrf" to csrf,
        )
        if (addMediaIds.isNotEmpty()) {
            fields["add_media_ids"] = addMediaIds.distinct().joinToString(",")
        }
        if (delMediaIds.isNotEmpty()) {
            fields["del_media_ids"] = delMediaIds.distinct().joinToString(",")
        }
        val resp = http.postForm(
            url = "https://api.bilibili.com/x/v3/fav/resource/deal",
            fields = fields,
        )
        val code = resp.int("code", -1)
        if (code != 0) {
            val msg = when (code) {
                -101 -> "B 站登录已过期，请重新扫码登录"
                else -> resp.str("message").ifBlank { "更新 B 站收藏夹失败（$code）" }
            }
            throw BiliApiException(code, msg)
        }
    }

    suspend fun toggleVideoFavorite(aid: Long, favorite: Boolean): Result<Unit> = runCatching {
        if (aid <= 0L) throw BiliApiException(-400, "视频稿件 ID 无效")
        val csrf = http.cookieJar.csrfToken()
        val mid = http.cookieJar.dedeUserId()
        if (csrf.isBlank() || mid <= 0L) {
            throw BiliApiException(-101, "请先在「我的」页面扫码登录 B 站账号后再收藏")
        }
        val defaultFolder = getUserFavFolders(mid).firstOrNull()
            ?: throw BiliApiException(-404, "未找到你的 B 站默认收藏夹")
        val fields = linkedMapOf(
            "rid" to aid.toString(),
            "type" to "2",
            "csrf" to csrf,
        )
        if (favorite) {
            fields["add_media_ids"] = defaultFolder.mediaId.toString()
        } else {
            fields["del_media_ids"] = defaultFolder.mediaId.toString()
        }
        val resp = http.postForm(
            url = "https://api.bilibili.com/x/v3/fav/resource/deal",
            fields = fields,
        )
        val code = resp.int("code", -1)
        if (code != 0) {
            val msg = when (code) {
                -101 -> "B 站登录已过期，请重新扫码登录"
                else -> resp.str("message").ifBlank { "同步 B 站收藏夹失败（$code）" }
            }
            throw BiliApiException(code, msg)
        }
    }

    /**
     * Fetches rich profile metadata (level, pendant, official verify badge, sign, follower/following counts)
     * for the signed-in user's Bilibili personal profile page.
     * Combines `/x/web-interface/nav/stat`, `/x/relation/stat`, `/x/web-interface/card`, and `/x/web-interface/nav`
     * so following/follower counts stay accurate and never fall back to 0 when `/card` is rate-limited.
     */
    suspend fun getUserProfileMeta(mid: Long): BiliUserProfileMeta? {
        if (mid <= 0L) return null
        return coroutineScope {
            val navStatDeferred = async {
                runCatching {
                    val root = http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/web-interface/nav/stat",
                        signed = false,
                    )
                    val data = root["data"].asObj() ?: return@runCatching null
                    val following = data.long("following", -1L)
                    val follower = data.long("follower", -1L)
                    if (following >= 0L || follower >= 0L) following to follower else null
                }.getOrNull()
            }
            val relStatDeferred = async {
                runCatching {
                    val root = http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/relation/stat",
                        params = mapOf("vmid" to mid.toString()),
                        signed = false,
                    )
                    val data = root["data"].asObj() ?: return@runCatching null
                    val following = data.long("following", -1L)
                    val follower = data.long("follower", -1L)
                    if (following >= 0L || follower >= 0L) following to follower else null
                }.getOrNull()
            }
            val cardDeferred = async {
                runCatching {
                    val root = http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/web-interface/card",
                        params = mapOf("mid" to mid.toString(), "photo" to "true"),
                        signed = false,
                    )
                    val data = root["data"].asObj() ?: return@runCatching null
                    val card = data["card"].asObj() ?: return@runCatching null
                    val space = data["space"].asObj()
                    val level = card["level_info"].asObj()?.int("current_level", 0) ?: 0
                    val pendant = AvBvConverter.normalizeImageUrl(card["pendant"].asObj()?.str("image"))
                    val officialVerify = card["official_verify"].asObj()?.int("type", -1) ?: -1
                    val officialFallback = card["Official"].asObj()?.int("type", -1) ?: -1
                    val officialType = if (officialVerify in 0..1) officialVerify else if (officialFallback in 0..1) officialFallback else -1
                    val topPhoto = AvBvConverter.normalizeImageUrl(
                        space?.str("l_img").orEmpty().ifBlank { space?.str("s_img").orEmpty() },
                    )
                    BiliUserProfileMeta(
                        mid = mid,
                        name = card.str("name"),
                        avatarUrl = AvBvConverter.normalizeImageUrl(card.str("face")),
                        pendantUrl = pendant,
                        level = level,
                        officialType = officialType,
                        sign = card.str("sign").trim(),
                        followerCount = data.long("follower", card.long("fans", 0L)),
                        followingCount = card.long("attention", 0L),
                        topPhotoUrl = topPhoto,
                        likesCount = data.long("like_num", 0L).coerceAtLeast(0L),
                    )
                }.getOrNull()
            }

            val navStat = navStatDeferred.await()
            val relStat = relStatDeferred.await()
            var baseMeta = cardDeferred.await()

            // Fallback to `/x/web-interface/nav` if `/card` was rate-limited so avatar/level/pendant stay populated
            if (baseMeta == null) {
                baseMeta = runCatching {
                    val root = http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/web-interface/nav",
                        signed = false,
                    )
                    val data = root["data"].asObj() ?: return@runCatching null
                    if (data.long("mid", 0L) != mid) return@runCatching null
                    val level = data["level_info"].asObj()?.int("current_level", 0) ?: 0
                    val pendant = AvBvConverter.normalizeImageUrl(data["pendant"].asObj()?.str("image"))
                    val officialType = data["official"].asObj()?.int("type", -1) ?: -1
                    BiliUserProfileMeta(
                        mid = mid,
                        name = data.str("uname"),
                        avatarUrl = AvBvConverter.normalizeImageUrl(data.str("face")),
                        pendantUrl = pendant,
                        level = level,
                        officialType = if (officialType in 0..1) officialType else -1,
                        sign = "",
                        followerCount = 0L,
                        followingCount = 0L,
                    )
                }.getOrNull()
            }

            fun pickBestCount(vararg candidates: Long?): Long {
                val valid = candidates.filterNotNull().filter { it >= 0L }
                return valid.firstOrNull { it > 0L } ?: valid.firstOrNull() ?: 0L
            }

            val bestFollowing = pickBestCount(navStat?.first, relStat?.first, baseMeta?.followingCount)
            val bestFollower = pickBestCount(navStat?.second, relStat?.second, baseMeta?.followerCount)

            if (baseMeta != null) {
                baseMeta.copy(
                    followingCount = bestFollowing,
                    followerCount = bestFollower,
                )
            } else if (navStat != null || relStat != null) {
                BiliUserProfileMeta(
                    mid = mid,
                    name = "",
                    avatarUrl = "",
                    followingCount = bestFollowing,
                    followerCount = bestFollower,
                )
            } else {
                null
            }
        }
    }

    /**
     * Reports video watch progress to Bilibili cloud watch history (`/x/v2/history/report`)
     * so videos watched inside Lite Music appear in the user's Bilibili watch history with exact resume progress.
     */
    suspend fun reportVideoWatchProgress(
        aid: Long,
        cid: Long,
        progressSec: Int,
    ): Result<Unit> = runCatching {
        if (aid <= 0L || cid <= 0L) return@runCatching
        val csrf = http.cookieJar.csrfToken()
        if (csrf.isBlank()) return@runCatching
        http.postForm(
            url = "https://api.bilibili.com/x/v2/history/report",
            fields = mapOf(
                "aid" to aid.toString(),
                "cid" to cid.toString(),
                "progress" to progressSec.toString(),
                "platform" to "android",
                "csrf" to csrf,
            ),
        )
    }

    /**
     * Fetches the signed-in user's Bilibili cloud video watch history with cursor pagination.
     */
    suspend fun getBiliWatchHistory(
        max: Long = 0L,
        viewAt: Long = 0L,
        business: String = "",
        pageSize: Int = 20,
    ): Result<BiliWatchHistoryPage> = runCatching {
        val params = linkedMapOf(
            "max" to max.toString(),
            "view_at" to viewAt.toString(),
            "ps" to pageSize.coerceIn(10, 30).toString(),
            "type" to "archive",
        )
        if (business.isNotBlank()) {
            params["business"] = business
        }
        val root = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/web-interface/history/cursor",
            params = params,
            signed = false,
        )
        val code = root.int("code", -1)
        if (code != 0) {
            val msg = when (code) {
                -101 -> "请先登录 B 站账号查看历史记录"
                else -> root.str("message").ifBlank { "获取历史观看记录失败（$code）" }
            }
            throw BiliApiException(code, msg)
        }
        val data = root["data"].asObj() ?: return@runCatching BiliWatchHistoryPage(emptyList())
        val cursor = data["cursor"].asObj()
        val nextMax = cursor?.long("max", 0L) ?: 0L
        val nextViewAt = cursor?.long("view_at", 0L) ?: 0L
        val nextBusiness = cursor?.str("business").orEmpty()
        val list = data["list"].asArr().orEmpty()
        val items = list.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val hist = obj["history"].asObj() ?: return@mapNotNull null
            val bvid = hist.str("bvid").trim()
            if (bvid.isBlank()) return@mapNotNull null
            val title = TitleCleaner.stripHtml(obj.str("title")).trim()
            if (title.isBlank()) return@mapNotNull null
            val video = BiliVideoItem(
                bvid = bvid,
                aid = hist.long("oid", 0L),
                cid = hist.long("cid", 0L),
                title = title,
                coverUrl = AvBvConverter.normalizeImageUrl(obj.str("cover")),
                authorName = obj.str("author_name").ifBlank { "B站UP主" },
                authorMid = obj.long("author_mid", 0L),
                authorAvatar = AvBvConverter.normalizeImageUrl(obj.str("author_face")),
                durationSec = obj.int("duration", 0),
                tname = obj.str("tag_name").ifBlank { obj.str("badge") },
            )
            BiliWatchHistoryItem(
                video = video,
                progressSec = obj.int("progress", 0),
                viewAtSec = obj.long("view_at", 0L),
                business = hist.str("business").ifBlank { "archive" },
            )
        }
        BiliWatchHistoryPage(
            items = items,
            nextMax = nextMax,
            nextViewAt = nextViewAt,
            nextBusiness = nextBusiness,
            hasMore = list.isNotEmpty() && nextMax > 0L,
        )
    }

    /**
     * Fetches rich BiliVideoItem entries from a specific Bilibili favorite folder (`media_id`).
     */
    suspend fun getFavFolderVideos(
        mediaId: Long,
        page: Int = 1,
        pageSize: Int = 20,
    ): Result<Pair<List<BiliVideoItem>, Boolean>> = runCatching {
        val root = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/v3/fav/resource/list",
            params = mapOf(
                "media_id" to mediaId.toString(),
                "pn" to page.toString(),
                "ps" to pageSize.toString(),
                "platform" to "web",
            ),
            signed = false,
        )
        val code = root.int("code", -1)
        if (code != 0) {
            val msg = when (code) {
                -101 -> "请先登录 B 站账号查看收藏夹"
                else -> root.str("message").ifBlank { "加载收藏夹视频失败（$code）" }
            }
            throw BiliApiException(code, msg)
        }
        val data = root["data"].asObj() ?: return@runCatching (emptyList<BiliVideoItem>() to false)
        val hasMore = data.bool("has_more", false)
        val videos = data["medias"].asArr().orEmpty().mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val attr = obj.int("attr")
            val bvid = obj.str("bvid").trim()
            if (bvid.isBlank() || attr == 9) return@mapNotNull null
            val rawTitle = TitleCleaner.stripHtml(obj.str("title")).trim()
            if (rawTitle.isBlank() || rawTitle == "已失效视频") return@mapNotNull null
            val upper = obj["upper"].asObj()
            val cntInfo = obj["cnt_info"].asObj()
            BiliVideoItem(
                bvid = bvid,
                aid = obj.long("id"),
                title = rawTitle,
                desc = obj.str("intro").trim(),
                coverUrl = AvBvConverter.normalizeImageUrl(obj.str("cover")),
                authorName = upper?.str("name").orEmpty().ifBlank { "B站UP主" },
                authorMid = upper?.long("mid") ?: 0L,
                authorAvatar = AvBvConverter.normalizeImageUrl(upper?.str("face")),
                durationSec = obj.int("duration"),
                viewCount = cntInfo?.long("play") ?: 0L,
                replyCount = cntInfo?.long("danmaku") ?: 0L,
                favoriteCount = cntInfo?.long("collect") ?: 0L,
                publishTimeSec = obj.long("pubtime").takeIf { it > 0L } ?: obj.long("fav_time"),
            )
        }
        videos to hasMore
    }

    /**
     * Fetches the signed-in user's Bilibili 图文收藏夹 (unified Opus + Column favorites via `/x/polymer/web-dynamic/v1/opus/feed/fav`,
     * with classic `/x/article/favorites/list/all` fallback).
     */
    suspend fun getFavoriteArticles(
        page: Int = 1,
        pageSize: Int = 20,
    ): Result<BiliFavArticlePage> = runCatching {
        fun parseStatCount(raw: String): Long {
            val clean = raw.trim()
            if (clean.isBlank()) return 0L
            return when {
                clean.endsWith("万") -> ((clean.dropLast(1).toDoubleOrNull() ?: 0.0) * 10000.0).toLong()
                clean.endsWith("亿") -> ((clean.dropLast(1).toDoubleOrNull() ?: 0.0) * 100000000.0).toLong()
                else -> clean.toLongOrNull() ?: 0L
            }
        }

        val opusRoot = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/polymer/web-dynamic/v1/opus/feed/fav",
            params = mapOf(
                "page" to page.toString(),
                "page_size" to pageSize.toString(),
            ),
            signed = false,
        )
        val opusCode = opusRoot.int("code", -1)
        if (opusCode == -101) {
            throw BiliApiException(-101, "请先登录 B 站账号查看图文收藏夹")
        }
        if (opusCode == 0) {
            val data = opusRoot["data"].asObj()
            val hasMore = data?.bool("has_more", false) ?: false
            val items = data?.get("items").asArr().orEmpty().mapNotNull { el ->
                val obj = el.asObj() ?: return@mapNotNull null
                val opusId = obj.str("opus_id").trim()
                if (opusId.isBlank()) return@mapNotNull null
                val rawContent = TitleCleaner.stripHtml(obj.str("content")).trim()
                val rawTitle = TitleCleaner.stripHtml(obj.str("title")).trim()
                val displayTitle = rawTitle.ifBlank {
                    rawContent.lineSequence().firstOrNull { it.isNotBlank() }?.take(64).orEmpty().ifBlank { "收藏图文" }
                }
                val summary = if (rawTitle.isNotBlank()) {
                    rawContent
                } else {
                    rawContent.removePrefix(displayTitle).trim().ifBlank { rawContent }
                }
                val author = obj["author"].asObj()
                val coverUrl = AvBvConverter.normalizeImageUrl(obj["cover"].asObj()?.str("url"))
                val stat = obj["stat"].asObj()
                val pubTimeLabel = obj.str("pub_time").trim()
                val numericId = opusId.toLongOrNull() ?: opusId.hashCode().toLong().let { if (it < 0) -it else it }
                BiliArticleItem(
                    id = numericId,
                    title = displayTitle,
                    summary = summary,
                    coverUrl = coverUrl,
                    imageUrls = if (coverUrl.isNotBlank()) listOf(coverUrl) else emptyList(),
                    authorName = author?.str("name").orEmpty().ifBlank { "B站UP主" },
                    authorMid = author?.long("mid", 0L) ?: 0L,
                    authorAvatar = AvBvConverter.normalizeImageUrl(author?.str("face")),
                    categoryName = pubTimeLabel.ifBlank { "图文收藏" },
                    likeCount = parseStatCount(stat?.str("like").orEmpty()),
                    isFavorited = true,
                    dynamicId = opusId,
                    fullBodyText = rawContent,
                )
            }
            if (items.isNotEmpty() || page > 1) {
                return@runCatching BiliFavArticlePage(items = items, hasMore = hasMore)
            }
        }

        // Classic fallback: /x/article/favorites/list/all
        val classicRoot = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/article/favorites/list/all",
            params = mapOf(
                "pn" to page.toString(),
                "ps" to pageSize.toString(),
            ),
            signed = false,
        )
        val classicCode = classicRoot.int("code", -1)
        if (classicCode == -101) {
            throw BiliApiException(-101, "请先登录 B 站账号查看图文收藏夹")
        }
        val classicData = classicRoot["data"].asObj()
        val favArr = classicData?.get("favorites").asArr()
            ?: classicData?.get("list").asArr()
            ?: emptyList()
        val total = classicData?.get("page").asObj()?.int("total", favArr.size) ?: favArr.size
        val classicItems = favArr.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val cvId = obj.long("id", 0L)
            if (cvId <= 0L) return@mapNotNull null
            val author = obj["author"].asObj() ?: obj["upper"].asObj()
            val stats = obj["stats"].asObj()
            val imgs = extractStringList(obj["image_urls"].asArr())
                .map { AvBvConverter.normalizeImageUrl(it) }
                .filter { it.isNotBlank() && !com.bilipure.music.core.posts.SocialPostClassifier.isAutoGeneratedBannerUrl(it) }
            val cover = AvBvConverter.normalizeImageUrl(obj.str("banner_url"))
                .takeUnless { com.bilipure.music.core.posts.SocialPostClassifier.isAutoGeneratedBannerUrl(it) }
                .orEmpty()
                .ifBlank { imgs.firstOrNull().orEmpty() }
            BiliArticleItem(
                id = cvId,
                title = TitleCleaner.stripHtml(obj.str("title")).ifBlank { "收藏专栏" },
                summary = TitleCleaner.stripHtml(obj.str("summary")).trim(),
                coverUrl = cover,
                imageUrls = imgs.ifEmpty { if (cover.isNotBlank()) listOf(cover) else emptyList() },
                authorName = author?.str("name").orEmpty().ifBlank { "专栏作者" },
                authorMid = author?.long("mid", 0L) ?: 0L,
                authorAvatar = AvBvConverter.normalizeImageUrl(author?.str("face")),
                categoryName = "专栏收藏",
                viewCount = stats?.long("view", 0L) ?: 0L,
                likeCount = stats?.long("like", 0L) ?: 0L,
                replyCount = stats?.long("reply", 0L) ?: 0L,
                favoriteCount = stats?.long("favorite", 0L) ?: 0L,
                publishTimeSec = obj.long("publish_time", obj.long("favorite_time", 0L)),
                isFavorited = true,
            )
        }
        BiliFavArticlePage(
            items = classicItems,
            hasMore = classicItems.isNotEmpty() && page * pageSize < total,
        )
    }

    /**
     * Fetches chronological video updates from the signed-in user's followed Bilibili UP creators
     * via `/x/polymer/web-dynamic/v1/feed/all?type=video`.
     */
    suspend fun getFollowingVideoUpdates(
        offset: String = "",
        page: Int = 1,
    ): Result<BiliFollowingVideoPage> = runCatching {
        fun parseStatCount(raw: String): Long {
            val clean = raw.trim()
            if (clean.isBlank() || clean == "-") return 0L
            return when {
                clean.endsWith("万") -> ((clean.dropLast(1).toDoubleOrNull() ?: 0.0) * 10000.0).toLong()
                clean.endsWith("亿") -> ((clean.dropLast(1).toDoubleOrNull() ?: 0.0) * 100000000.0).toLong()
                else -> clean.toLongOrNull() ?: 0L
            }
        }

        val params = linkedMapOf(
            "type" to "video",
            "page" to page.coerceAtLeast(1).toString(),
            "timezone_offset" to "-480",
            "features" to "itemOpusStyle",
        )
        if (offset.isNotBlank()) {
            params["offset"] = offset
        }
        val root = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/polymer/web-dynamic/v1/feed/all",
            params = params,
            signed = false,
        )
        val code = root.int("code", -1)
        if (code != 0) {
            val msg = when (code) {
                -101 -> "请先登录 B 站账号查看关注 UP 主更新"
                else -> root.str("message").ifBlank { "获取关注 UP 主更新失败（$code）" }
            }
            throw BiliApiException(code, msg)
        }
        val data = root["data"].asObj() ?: return@runCatching BiliFollowingVideoPage(emptyList())
        val nextOffset = data.str("offset").trim()
        val hasMore = data.bool("has_more", false) && nextOffset.isNotBlank()
        val videos = data["items"].asArr().orEmpty().mapNotNull { el ->
            val itemObj = el.asObj() ?: return@mapNotNull null
            val modules = itemObj["modules"].asObj() ?: return@mapNotNull null
            val author = modules["module_author"].asObj()
            val archive = modules["module_dynamic"].asObj()
                ?.get("major").asObj()
                ?.get("archive").asObj()
                ?: return@mapNotNull null
            val bvid = archive.str("bvid").trim()
            if (bvid.isBlank()) return@mapNotNull null
            val title = TitleCleaner.stripHtml(archive.str("title")).trim()
            if (title.isBlank()) return@mapNotNull null
            val stat = archive["stat"].asObj()
            val officialType = author?.get("official_verify").asObj()?.int("type", -1) ?: -1
            val pendantUrl = AvBvConverter.normalizeImageUrl(author?.get("pendant").asObj()?.str("image"))
            BiliVideoItem(
                bvid = bvid,
                aid = archive.str("aid").toLongOrNull() ?: archive.long("aid", 0L),
                title = title,
                desc = archive.str("desc").trim(),
                coverUrl = AvBvConverter.normalizeImageUrl(archive.str("cover")),
                authorName = author?.str("name").orEmpty().ifBlank { "关注UP主" },
                authorMid = author?.long("mid", 0L) ?: 0L,
                authorAvatar = AvBvConverter.normalizeImageUrl(author?.str("face")),
                authorPendantUrl = pendantUrl,
                authorOfficialType = if (officialType in 0..1) officialType else -1,
                durationSec = Formatters.parseBiliDuration(archive.str("duration_text")),
                viewCount = parseStatCount(stat?.str("play").orEmpty()),
                replyCount = parseStatCount(stat?.str("danmaku").orEmpty()),
                publishTimeSec = author?.long("pub_ts", 0L) ?: 0L,
                tname = archive["badge"].asObj()?.str("text").orEmpty(),
            )
        }
        BiliFollowingVideoPage(
            videos = videos,
            nextOffset = nextOffset,
            hasMore = hasMore,
        )
    }

    suspend fun enrichVideoAuthors(items: List<BiliVideoItem>): List<BiliVideoItem> = coroutineScope {
        val midsToFetch = items
            .asSequence()
            .filter { it.authorMid > 0L && (it.authorAvatar.isBlank() || it.authorLevel <= 0) }
            .map { it.authorMid }
            .distinct()
            .filterNot { userCardCache.containsKey(it) }
            .take(15)
            .toList()

        if (midsToFetch.isNotEmpty()) {
            val sem = Semaphore(5)
            midsToFetch.map { mid ->
                async {
                    sem.withPermit {
                        runCatching {
                            val root = http.getBiliJson(
                                baseUrl = "https://api.bilibili.com/x/web-interface/card",
                                params = mapOf("mid" to mid.toString()),
                                signed = false,
                            )
                            val card = root["data"].asObj()?.get("card").asObj() ?: return@runCatching
                            val level = card["level_info"].asObj()?.int("current_level", 0) ?: 0
                            val face = AvBvConverter.normalizeImageUrl(card.str("face"))
                            val pendant = AvBvConverter.normalizeImageUrl(card["pendant"].asObj()?.str("image"))
                            val officialVerify = card["official_verify"].asObj()?.int("type", -1) ?: -1
                            val officialFallback = card["Official"].asObj()?.int("type", -1) ?: -1
                            val officialType = if (officialVerify in 0..1) officialVerify else if (officialFallback in 0..1) officialFallback else -1
                            if (level > 0 || face.isNotBlank() || pendant.isNotBlank() || officialType in 0..1) {
                                userCardCache[mid] = UserCardBrief(
                                    level = level,
                                    face = face,
                                    pendantUrl = pendant,
                                    officialType = officialType,
                                )
                            }
                        }
                    }
                }
            }.awaitAll()
        }

        items.map { item ->
            val cached = userCardCache[item.authorMid]
            if (cached != null) {
                item.copy(
                    authorLevel = if (item.authorLevel > 0) item.authorLevel else cached.level,
                    authorAvatar = item.authorAvatar.ifBlank { cached.face },
                    authorPendantUrl = item.authorPendantUrl.ifBlank { cached.pendantUrl },
                    authorOfficialType = if (item.authorOfficialType in 0..1) item.authorOfficialType else cached.officialType,
                )
            } else {
                item
            }
        }
    }

    private fun parseRcmdVideoItem(obj: JsonObject?): BiliVideoItem? {
        if (obj == null) return null
        val bvid = obj.str("bvid").trim()
        if (bvid.isBlank()) return null
        val title = TitleCleaner.stripHtml(obj.str("title")).trim()
        if (title.isBlank()) return null
        val owner = obj["owner"].asObj()
        val stat = obj["stat"].asObj()
        val dim = obj["dimension"].asObj()
        val isPortrait = isDimensionPortrait(dim)
        return BiliVideoItem(
            bvid = bvid,
            aid = obj.long("id").takeIf { it > 0L } ?: obj.long("aid"),
            cid = obj.long("cid"),
            title = title,
            coverUrl = AvBvConverter.normalizeImageUrl(obj.str("pic")),
            authorName = owner?.str("name").orEmpty().ifBlank { "B站UP主" },
            authorMid = owner?.long("mid") ?: 0L,
            authorAvatar = AvBvConverter.normalizeImageUrl(owner?.str("face")),
            durationSec = obj.int("duration"),
            viewCount = stat?.long("view") ?: 0L,
            likeCount = stat?.long("like") ?: 0L,
            replyCount = stat?.long("danmaku") ?: 0L,
            publishTimeSec = obj.long("pubdate"),
            tname = obj.str("tname"),
            isPortrait = isPortrait,
        )
    }

    private fun isDimensionPortrait(dim: JsonObject?): Boolean {
        if (dim == null) return false
        val rawW = dim.int("width")
        val rawH = dim.int("height")
        if (rawW <= 0 || rawH <= 0) return false
        val rotate = dim.int("rotate")
        val effW = if (rotate == 90 || rotate == 270) rawH else rawW
        val effH = if (rotate == 90 || rotate == 270) rawW else rawH
        return effH.toFloat() / effW.toFloat() > 1.15f
    }

    private fun parseArchiveVideoItem(obj: JsonObject?): BiliVideoItem? {
        if (obj == null) return null
        val bvid = obj.str("bvid").trim()
        if (bvid.isBlank()) return null
        val title = TitleCleaner.stripHtml(obj.str("title")).trim()
        if (title.isBlank()) return null
        val owner = obj["owner"].asObj()
        val stat = obj["stat"].asObj()
        return BiliVideoItem(
            bvid = bvid,
            aid = obj.long("aid"),
            cid = obj.long("cid"),
            title = title,
            desc = obj.str("desc").trim(),
            coverUrl = AvBvConverter.normalizeImageUrl(obj.str("pic")),
            authorName = owner?.str("name").orEmpty().ifBlank { "B站UP主" },
            authorMid = owner?.long("mid") ?: 0L,
            authorAvatar = AvBvConverter.normalizeImageUrl(owner?.str("face")),
            durationSec = obj.int("duration"),
            viewCount = stat?.long("view") ?: 0L,
            likeCount = stat?.long("like") ?: 0L,
            replyCount = stat?.long("reply") ?: 0L,
            favoriteCount = stat?.long("favorite") ?: 0L,
            publishTimeSec = obj.long("pubdate").takeIf { it > 0L } ?: obj.long("ctime"),
            tname = obj.str("tname"),
            isPortrait = isDimensionPortrait(obj["dimension"].asObj()),
        )
    }

    private fun parseRegionFeedVideoItem(obj: JsonObject?): BiliVideoItem? {
        if (obj == null) return null
        val bvid = obj.str("bvid").trim()
        if (bvid.isBlank()) return null
        val title = TitleCleaner.stripHtml(obj.str("title")).trim()
        if (title.isBlank()) return null
        val author = obj["author"].asObj()
        val stat = obj["stat"].asObj()
        return BiliVideoItem(
            bvid = bvid,
            aid = obj.long("aid"),
            title = title,
            coverUrl = AvBvConverter.normalizeImageUrl(obj.str("cover")),
            authorName = author?.str("name").orEmpty().ifBlank { "B站UP主" },
            authorMid = author?.long("mid") ?: 0L,
            durationSec = Formatters.parseBiliDuration(obj.str("duration")),
            viewCount = stat?.long("view") ?: 0L,
            likeCount = stat?.long("like") ?: 0L,
            publishTimeSec = obj.long("pubdate"),
            tname = obj.str("tname"),
        )
    }
}
