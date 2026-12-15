package com.bilipure.music.core.network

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
import com.bilipure.music.domain.model.BiliFavFolder
import com.bilipure.music.domain.model.BiliFollowing
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.BiliVideoPlayResult
import com.bilipure.music.domain.model.BiliVideoQualityOption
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
    private data class UserCardBrief(
        val level: Int,
        val face: String,
        val pendantUrl: String = "",
        val officialType: Int = -1,
    )

    private val userCardCache = ConcurrentHashMap<Long, UserCardBrief>()
    private val spaceDynamicOffsets = ConcurrentHashMap<Long, String>()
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
                    AudioStreamResult(
                        url = url,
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
                {
                    http.getBiliJson(
                        "https://api.bilibili.com/x/player/playurl",
                        params = mapOf("bvid" to bvid, "cid" to effectiveCid.toString(), "fnval" to "16", "qn" to "64"),
                        signed = false,
                    )
                },
                {
                    http.getBiliJson(
                        "https://api.bilibili.com/x/player/playurl",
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
                {
                    http.getBiliJson(
                        "https://api.bilibili.com/x/player/playurl",
                        params = mapOf("bvid" to bvid, "cid" to effectiveCid.toString(), "fnval" to "16", "qn" to "64"),
                        signed = false,
                    )
                },
                {
                    http.getBiliJson(
                        "https://api.bilibili.com/x/player/playurl",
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

        if (candidates.isEmpty()) {
            durlFallback?.let { return it }
            if (lastError is BiliApiException) throw lastError
            throw BiliApiException(-404, "该视频暂无可播放音频流（可能需要大会员或充电解锁）")
        }

        val sorted = candidates.sortedByDescending { qualityRank(it.qualityId, it.bandwidth) }
        if (avoidDolbyAndHiRes) {
            // Ultra-stable screen-off fallback: prefer standard 192K / 132K / 64K AAC over Dolby/Hi-Res
            return sorted.firstOrNull { it.qualityId == 30280 }
                ?: sorted.firstOrNull { it.qualityId == 30232 }
                ?: sorted.firstOrNull { it.qualityId == 30216 }
                ?: sorted.first()
        }
        return when (preferredQuality) {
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

    private fun parseDashAudioItem(
        obj: JsonObject,
        defaultId: Int = 30280,
        fallbackLabel: String? = null,
    ): AudioStreamResult? {
        val rawBase = obj.str("baseUrl").ifBlank { obj.str("base_url") }
        val rawBackups = (obj["backupUrl"] ?: obj["backup_url"]).asArr().orEmpty()
            .mapNotNull { it.asPrim()?.contentOrNull }
            .filter { it.isNotBlank() }
        val rankedUrls = (listOf(rawBase) + rawBackups)
            .filter { it.isNotBlank() }
            .distinct()
            .sortedBy { cdnStabilityTier(it) }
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

    /**
     * Ranks Bilibili audio CDN URLs by screen-off streaming stability:
     * 0 = Official UPOS mirror CDNs (rock-solid, rarely drop connections on screen-off)
     * 1 = Other standard bilivideo / Akamai CDNs
     * 2 = PCDN nodes (`mcdn.bilivideo`, `szbdyd.com`, IP hosts) that aggressively drop throttled sockets
     */
    private fun cdnStabilityTier(url: String): Int {
        val host = runCatching { java.net.URI(url).host.orEmpty().lowercase() }.getOrDefault("")
        return when {
            host.isBlank() -> 2
            host.contains("mcdn") || host.contains("szbdyd") || host.matches(Regex("""^\d+\.\d+\.\d+\.\d+$""")) -> 2
            host.startsWith("upos-") -> 0
            host.endsWith(".bilivideo.com") || host.endsWith(".bilivideo.cn") || host.endsWith(".akamaized.net") -> 1
            else -> 1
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

    suspend fun getArtistProfile(mid: Long, page: Int = 1): ArtistProfile {
        val infoObj = runCatching {
            http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/space/wbi/acc/info",
                params = mapOf("mid" to mid.toString()),
                signed = true,
            )["data"].asObj()
        }.getOrNull()

        val tracks = runCatching {
            val arcRoot = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/space/wbi/arc/search",
                params = mapOf(
                    "mid" to mid.toString(),
                    "pn" to page.toString(),
                    "ps" to "30",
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
                    artist = obj.str("author").ifBlank { infoObj?.str("name").orEmpty() },
                    artistMid = mid,
                    coverUrl = AvBvConverter.normalizeImageUrl(obj.str("pic")),
                    durationSec = Formatters.parseBiliDuration(obj.str("length")),
                    qualityTags = cleaned.tags,
                    playCount = obj.long("play"),
                )
            }
        }.getOrDefault(emptyList())

        return ArtistProfile(
            mid = mid,
            name = infoObj?.str("name").orEmpty().ifBlank { tracks.firstOrNull()?.artist ?: "UP主" },
            avatarUrl = AvBvConverter.normalizeImageUrl(infoObj?.str("face")),
            sign = infoObj?.str("sign").orEmpty(),
            tracks = tracks,
        )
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
        intro: String = "由 Lite Music 自建歌单同步",
        isPrivate: Boolean = false,
    ): Result<Long> = runCatching {
        val csrf = http.cookieJar.csrfToken()
        if (csrf.isBlank()) {
            throw BiliApiException(-101, "请先在「我的」页面扫码登录 B 站账号后再同步")
        }
        val safeTitle = title.trim().ifBlank { "Lite Music 歌单" }.take(20)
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
        val safeTitle = folderTitle.trim().ifBlank { "Lite Music 歌单" }.take(20)
        // Deduplicate by bvid/aid (Bilibili folders store videos at BV/AV level)
        val uniqueTracks = tracks.distinctBy { t ->
            t.bvid.takeIf { it.isNotBlank() } ?: "aid_${t.aid}_${t.uniqueKey}"
        }
        val mediaId = createBiliFavFolder(
            title = safeTitle,
            intro = "由 Lite Music 歌单同步（共 ${uniqueTracks.size} 首）",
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
    ): Pair<List<BiliArticleItem>, String> = coroutineScope {
        val isLoggedIn = http.cookieJar.isLoggedIn()
        val allFeedDeferred = if (isLoggedIn) {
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
                            parseSpaceDynamicItem(el.asObj())
                        }
                        items to nextOff
                    }.getOrDefault(emptyList<BiliArticleItem>() to "")
                } ?: (emptyList<BiliArticleItem>() to "")
            }
        } else {
            null
        }

        // Broad 24-creator rotating pool spanning games, ACG, tech, film, photography, knowledge, daily life
        val curatedFallbackMids = listOf(
            161775300L,  // 明日方舟
            401742377L,  // 原神
            1955897084L, // 鸣潮
            1340190821L, // 崩坏星穹铁道
            546195L,     // 老番茄
            946974L,     // 影视飓风
            37663924L,   // 硬核的半佛仙人
            517327498L,  // 罗翔说刑法
            20165629L,   // 动漫日常
            777536L,     // LexBurner/ACG
            122879L,     // 敖厂长
            163637592L,  // 老师好我叫何同学
            176037767L,  // 极客湾Geekerwan
            515993L,     // 黑桐谷歌
            19642758L,   // 小约翰可汗
            282994L,     // 渗透之C君
            927587L,     // 木鱼水心
            37090048L,   // 绵羊料理
            423895L,     // 某幻君
            1577804L,    // 盗月社食遇记
            433351L,     // 中国BOY超级大猩猩
            208259L,     // 社区热议
            326499679L,  // 毕导
            5970160L,    // 小潮院长
        )
        val poolMids = (seedMids.filter { it > 0L } + curatedFallbackMids).distinct()
        val batchCount = spaceCreatorBatchSize.coerceIn(2, 6)
        val startIdx = ((page - 1).coerceAtLeast(0) * batchCount) % poolMids.size
        val pickedMids = (0 until batchCount).map { offset -> poolMids[(startIdx + offset) % poolMids.size] }.distinct()

        val spaceDeferreds = pickedMids.map { mid ->
            async {
                withTimeoutOrNull(2500L) {
                    runCatching {
                        val params = linkedMapOf(
                            "host_mid" to mid.toString(),
                            "features" to "itemOpusStyle",
                        )
                        val savedOffset = if (page > 1) spaceDynamicOffsets[mid].orEmpty() else ""
                        if (savedOffset.isNotBlank()) {
                            params["offset"] = savedOffset
                        }
                        val root = http.getBiliJson(
                            baseUrl = "https://api.bilibili.com/x/polymer/web-dynamic/v1/feed/space",
                            params = params,
                            signed = true,
                        )
                        val data = root["data"].asObj()
                        val nextSpaceOffset = data?.str("offset").orEmpty()
                        if (nextSpaceOffset.isNotBlank()) {
                            spaceDynamicOffsets[mid] = nextSpaceOffset
                        }
                        data?.get("items").asArr().orEmpty()
                            .mapNotNull { el -> parseSpaceDynamicItem(el.asObj()) }
                            .take(6)
                    }.getOrDefault(emptyList())
                }.orEmpty()
            }
        }

        val (allItems, nextOffset) = allFeedDeferred?.await() ?: (emptyList<BiliArticleItem>() to "")
        val merged = buildList {
            addAll(allItems)
            spaceDeferreds.forEach { addAll(it.await()) }
        }.distinctBy { it.dynamicId.ifBlank { it.id.toString() } }

        // Guest fallback: Bilibili hides /feed/space items when unauthenticated; fall back to randomized public community posts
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

    private fun parseSpaceDynamicItem(obj: JsonObject?): BiliArticleItem? {
        if (obj == null) return null
        val dynType = obj.str("type")
        // Keep genuine graphic/text/opus/article space dynamics; skip pure video uploads & live cards
        val allowed = setOf(
            "DYNAMIC_TYPE_DRAW",
            "DYNAMIC_TYPE_WORD",
            "DYNAMIC_TYPE_ARTICLE",
            "DYNAMIC_TYPE_FORWARD",
        )
        if (dynType !in allowed) return null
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
        val authorPendant = AvBvConverter.normalizeImageUrl(author?.get("pendant").asObj()?.str("image"))
        val authorOfficialType = author?.get("official_verify").asObj()?.int("type", -1) ?: -1
        val pubTs = author?.long("pub_ts") ?: 0L

        val major = dyn?.get("major").asObj()
        val opus = major?.get("opus").asObj()
        val draw = major?.get("draw").asObj()
        val articleMajor = major?.get("article").asObj()

        val rawDesc = dyn?.get("desc").asObj()?.str("text").orEmpty()
            .ifBlank { opus?.get("summary").asObj()?.str("text").orEmpty() }
            .ifBlank { articleMajor?.str("desc").orEmpty() }
            .trim()
        val opusTitle = opus?.str("title").orEmpty()
            .ifBlank { articleMajor?.str("title").orEmpty() }
            .trim()

        val imgs = buildList {
            opus?.get("pics").asArr().orEmpty().forEach { picEl ->
                AvBvConverter.normalizeImageUrl(picEl.asObj()?.str("url")).takeIf { it.isNotBlank() }?.let { add(it) }
            }
            draw?.get("items").asArr().orEmpty().forEach { picEl ->
                AvBvConverter.normalizeImageUrl(picEl.asObj()?.str("src")).takeIf { it.isNotBlank() }?.let { add(it) }
            }
            articleMajor?.get("covers").asArr().orEmpty().forEach { picEl ->
                runCatching { picEl.toString().trim('"') }.getOrNull()
                    ?.let { AvBvConverter.normalizeImageUrl(it) }
                    ?.takeIf { it.isNotBlank() }
                    ?.let { add(it) }
            }
        }.distinct()

        // Must have meaningful text or images
        if (opusTitle.isBlank() && rawDesc.length < 4 && imgs.isEmpty()) return null

        val firstLine = rawDesc.lineSequence().map { it.trim() }.firstOrNull { it.isNotBlank() }.orEmpty()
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

        return BiliArticleItem(
            id = idLong,
            title = title,
            summary = cleanArticleSummary(summary),
            coverUrl = imgs.firstOrNull().orEmpty(),
            imageUrls = imgs,
            authorName = authorName,
            authorMid = authorMid,
            authorAvatar = authorFace,
            authorPendantUrl = authorPendant,
            authorOfficialType = authorOfficialType,
            categoryName = topicName.ifBlank { "空间动态" },
            viewCount = 0L,
            likeCount = likeObj?.long("count") ?: 0L,
            replyCount = commentObj?.long("count") ?: 0L,
            favoriteCount = favObj?.long("count") ?: 0L,
            publishTimeSec = pubTs,
            isOriginal = dynType != "DYNAMIC_TYPE_FORWARD",
            tags = if (topicName.isNotBlank()) listOf(topicName) else emptyList(),
            isLiked = likeObj?.bool("status", false) == true,
            isFavorited = favObj?.bool("status", false) == true,
            isAuthorFollowed = author?.bool("following", false) == true,
            dynamicId = idStr,
            commentOid = commentOid,
            commentType = commentType,
            fullBodyText = rawDesc,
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
        val timeDesc = control?.str("time_desc").orEmpty().ifBlank { formatRelativeTime(ctimeSec) }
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
            diffSec < 86400L * 30L -> "${diffSec / 86400L}天前"
            else -> java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA)
                .format(java.util.Date(ctimeSec * 1000L))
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
        Track(
            bvid = bvid,
            cid = obj.long("cid"),
            aid = obj.long("aid"),
            title = rawTitle,
            cleanTitle = cleaned.title,
            artist = owner?.str("name").orEmpty(),
            artistMid = owner?.long("mid") ?: 0L,
            coverUrl = AvBvConverter.normalizeImageUrl(obj.str("pic")),
            durationSec = obj.int("duration"),
            qualityTags = cleaned.tags,
            playCount = stat?.long("view") ?: 0L,
        )
    }

    private fun parseFeedArchives(arr: JsonArray): List<Track> = arr.mapNotNull { el ->
        val obj = el.asObj() ?: return@mapNotNull null
        val bvid = obj.str("bvid")
        if (bvid.isBlank()) return@mapNotNull null
        val rawTitle = TitleCleaner.stripHtml(obj.str("title"))
        val cleaned = TitleCleaner.clean(rawTitle)
        val author = obj["author"].asObj()
        val stat = obj["stat"].asObj()
        Track(
            bvid = bvid,
            aid = obj.long("aid"),
            title = rawTitle,
            cleanTitle = cleaned.title,
            artist = author?.str("name").orEmpty(),
            artistMid = author?.long("mid") ?: 0L,
            coverUrl = AvBvConverter.normalizeImageUrl(obj.str("cover")),
            durationSec = Formatters.parseBiliDuration(obj.str("duration")),
            qualityTags = cleaned.tags,
            playCount = stat?.long("view") ?: 0L,
        )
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
        return root["data"].asArr().orEmpty().mapNotNull { el ->
            parseRecommendArticle(el.asObj())
        }
    }

    suspend fun getArticleRankList(cid: Int = 3): List<BiliArticleItem> {
        val root = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/article/rank/list",
            params = mapOf("cid" to cid.toString()),
            signed = false,
        )
        return root["data"].asArr().orEmpty().mapNotNull { el ->
            parseRecommendArticle(el.asObj())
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
                .filter { it.isNotBlank() }
                .distinct()
            BiliArticleItem(
                id = id,
                title = title,
                summary = cleanArticleSummary(obj.str("desc")),
                coverUrl = imgs.firstOrNull().orEmpty(),
                imageUrls = imgs,
                authorName = obj.str("author").ifBlank { "B站专栏作者" },
                authorMid = obj.long("mid"),
                authorAvatar = "",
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
            // Guest mode: unsigned /search/type with homepage buvid3+b_nut returns 200 OK directly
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

        val primaryList = parseArticleArray(root?.get("data").asObj()?.get("result").asArr())
        if (primaryList.isNotEmpty()) return primaryList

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
            val opusModules = opusData?.get("item").asObj()?.get("modules").asArr().orEmpty()
            var opusFavStatus: Boolean? = null
            var opusFavCount: Long? = null
            var opusLikeStatus: Boolean? = null
            var opusLikeCount: Long? = null
            var opusLocation = ""
            opusModules.forEach { modEl ->
                val mod = modEl.asObj() ?: return@forEach
                when (mod.str("module_type")) {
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
                    }
                    "MODULE_TYPE_BOTTOM" -> {
                        val loc = mod["module_bottom"].asObj()?.get("share_info").asObj()?.str("location").orEmpty()
                        if (loc.isNotBlank()) opusLocation = loc
                    }
                    "MODULE_TYPE_AUTHOR" -> {
                        val au = mod["module_author"].asObj()
                        val loc = au?.str("pub_location").orEmpty().removePrefix("IP属地：").trim()
                        if (loc.isNotBlank()) opusLocation = loc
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
                imageUrls = dynImages.toList(),
                isFavorited = opusFavStatus ?: enrichedDyn.isFavorited,
                favoriteCount = opusFavCount?.takeIf { it > 0L } ?: enrichedDyn.favoriteCount,
                isLiked = opusLikeStatus ?: enrichedDyn.isLiked,
                likeCount = opusLikeCount?.takeIf { it > 0L } ?: enrichedDyn.likeCount,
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
                .filter { it.isNotBlank() }
            originImages.addAll(viewImgs)
            val banner = AvBvConverter.normalizeImageUrl(viewData.str("banner_url"))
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

            enrichedItem = enrichedItem.copy(
                title = TitleCleaner.stripHtml(viewData.str("title")).ifBlank { enrichedItem.title },
                coverUrl = enrichedItem.coverUrl.ifBlank { banner.ifBlank { viewImgs.firstOrNull().orEmpty() } },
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
                .filter { it.isNotBlank() }
            originImages.addAll(infoImgs)
            val banner = AvBvConverter.normalizeImageUrl(infoData.str("banner_url"))
            if (banner.isNotBlank()) originImages.add(banner)

            val infoLoc = infoData.str("location").removePrefix("IP属地：").trim()
            enrichedItem = enrichedItem.copy(
                title = TitleCleaner.stripHtml(infoData.str("title")).ifBlank { enrichedItem.title },
                coverUrl = enrichedItem.coverUrl.ifBlank { banner.ifBlank { infoImgs.firstOrNull().orEmpty() } },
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
    suspend fun enrichArticleAuthors(items: List<BiliArticleItem>): List<BiliArticleItem> = coroutineScope {
        val midsToFetch = items
            .asSequence()
            .filter { it.authorMid > 0L && (it.authorLevel <= 0 || it.authorAvatar.isBlank()) }
            .map { it.authorMid }
            .distinct()
            .filterNot { userCardCache.containsKey(it) }
            .take(18)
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
        val imgs = buildList {
            if (banner.isNotBlank()) add(banner)
            extractStringList(obj["image_urls"].asArr())
                .map { AvBvConverter.normalizeImageUrl(it) }
                .filter { it.isNotBlank() }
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

    suspend fun getVideoHomeFeed(page: Int = 1): List<BiliVideoItem> {
        val safePage = page.coerceAtLeast(1)
        val isLoggedIn = http.cookieJar.isLoggedIn()

        if (isLoggedIn) {
            val wbiRcmd = runCatching {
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
            if (wbiRcmd.size >= 6) return wbiRcmd
        }

        // Public Bilibili Popular Feed (works reliably for both guests and logged-in users!)
        val popularPage = if (!isLoggedIn) (1..10).random() else ((safePage - 1) % 10) + 1
        return runCatching {
            val root = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/web-interface/popular",
                params = mapOf("pn" to popularPage.toString(), "ps" to "20"),
                signed = false,
            )
            root["data"].asObj()?.get("list").asArr().orEmpty().mapNotNull { el ->
                parseArchiveVideoItem(el.asObj())
            }
        }.getOrDefault(emptyList())
    }

    suspend fun getVideoRegionFeed(regionRid: Int, page: Int = 1): List<BiliVideoItem> {
        val safePage = page.coerceAtLeast(1)
        val fromRegion = when (regionRid) {
            1 -> "1005"   // 动画 / 二次元
            36 -> "1010"  // 知识 / 学习
            else -> "1005"
        }
        val regionRcmd = runCatching {
            val root = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/web-interface/region/feed/rcmd",
                params = mapOf(
                    "display_id" to safePage.toString(),
                    "request_cnt" to "18",
                    "from_region" to fromRegion,
                ),
                signed = false,
            )
            root["data"].asObj()?.get("archives").asArr().orEmpty().mapNotNull { el ->
                parseRegionFeedVideoItem(el.asObj())
            }
        }.getOrDefault(emptyList())
        if (regionRcmd.size >= 6) return regionRcmd

        // Fallback: official zone ranking
        if (regionRid > 0) {
            val ranked = runCatching {
                val root = http.getBiliJson(
                    baseUrl = "https://api.bilibili.com/x/web-interface/ranking/v2",
                    params = mapOf("rid" to regionRid.toString(), "type" to "all"),
                    signed = true,
                )
                root["data"].asObj()?.get("list").asArr().orEmpty().mapNotNull { el ->
                    parseArchiveVideoItem(el.asObj())
                }
            }.getOrDefault(emptyList())
            if (ranked.isNotEmpty()) return ranked
        }
        return emptyList()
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

    suspend fun getVideoWatchMeta(bvid: String): BiliVideoItem = coroutineScope {
        val viewRoot = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/web-interface/view",
            params = mapOf("bvid" to bvid),
            signed = false,
        )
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
            replyCount = stat?.long("reply") ?: 0L,
            favoriteCount = stat?.long("favorite") ?: 0L,
            publishTimeSec = data.long("pubdate").takeIf { it > 0L } ?: data.long("ctime"),
            tname = data.str("tname"),
            isLiked = likedDef?.await() ?: false,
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
                    val codecPriority = when (codecId) {
                        7 -> 3   // H.264 / AVC (universal hardware decode)
                        12 -> 2  // H.265 / HEVC
                        else -> 1
                    }
                    val rawBase = vo.str("baseUrl").ifBlank { vo.str("base_url") }
                    val rawBackups = (vo["backupUrl"] ?: vo["backup_url"]).asArr().orEmpty()
                        .mapNotNull { it.asPrim()?.contentOrNull }
                        .filter { it.isNotBlank() }
                    val ranked = (listOf(rawBase) + rawBackups)
                        .filter { it.isNotBlank() }
                        .distinct()
                        .sortedBy { cdnStabilityTier(it) }
                    val vUrl = ranked.firstOrNull() ?: return@forEach
                    val opt = BiliVideoQualityOption(
                        qn = qn,
                        label = qnLabelOf(qn),
                        videoUrl = vUrl,
                        videoBackups = ranked.drop(1),
                        audioUrl = bestAudio?.url.orEmpty(),
                        audioBackups = bestAudio?.backupUrls.orEmpty(),
                        mimeType = vo.str("mimeType").ifBlank { vo.str("mime_type").ifBlank { "video/mp4" } },
                        isMuxedDurl = false,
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
                val qn = data.int("quality", 64)
                options = listOf(
                    BiliVideoQualityOption(
                        qn = qn,
                        label = qnLabelOf(qn),
                        videoUrl = dUrlStr,
                        videoBackups = backups,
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
        return BiliVideoPlayResult(cid = effectiveCid, options = options, activeIndex = activeIdx)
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
        )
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
