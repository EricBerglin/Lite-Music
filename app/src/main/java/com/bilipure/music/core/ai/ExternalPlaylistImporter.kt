package com.bilipure.music.core.ai

import com.bilipure.music.core.network.BiliHttpClient
import com.bilipure.music.core.network.asArr
import com.bilipure.music.core.network.asObj
import com.bilipure.music.core.network.int
import com.bilipure.music.core.network.long
import com.bilipure.music.core.network.str
import com.bilipure.music.core.util.AvBvConverter
import com.bilipure.music.domain.model.ExternalPlatform
import com.bilipure.music.domain.model.ImportedPlaylist
import com.bilipure.music.domain.model.ImportedSong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Imports playlists from NetEase Cloud Music (link / short link / ID),
 * QQ Music (link / short link / ID), KuGou Music (link / short link / KuGou code / ID),
 * or plain text tracklists.
 */
class ExternalPlaylistImporter(
    private val http: BiliHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val urlRegex = Regex("""https?://[^\s"'<>]+""")
    private val neteaseIdRegex = Regex("""(?:playlist\?id=|playlist/|id=)(\d{5,15})""")
    private val qqPlaylistPathRegex = Regex("""(?:playlist/|taoge\.html\?[^\s]*id=|disstid=|id=)(\d{6,15})""")
    private val kugouSpecialIdRegex = Regex("""(?:special/single/|plist/list/|specialid=)(\d{4,15})""", RegexOption.IGNORE_CASE)
    private val kugouGcidRegex = Regex("""(collection_\d+_\d+_\d+|gcid_[a-zA-Z0-9_]+)""")
    private val kugouCodeRegex = Regex("""(?:酷狗码|口令)[：:\s]*([0-9]{5,12})""")
    private val bareDigitsRegex = Regex("""^\d{5,15}$""")

    suspend fun importFromInput(
        rawInput: String,
        preferredPlatform: ExternalPlatform = ExternalPlatform.NETEASE,
    ): ImportedPlaylist = withContext(Dispatchers.IO) {
        val text = rawInput.trim()
        if (text.isBlank()) throw IOException("请粘贴网易云 / QQ / 酷狗歌单链接、酷狗码、歌单 ID 或纯文本曲目单")

        // 1. Check if multi-line plain text tracklist (when no music URL and no KuGou code is present)
        val foundUrl = urlRegex.find(text)?.value
        val hasKugouKeyword = text.contains("酷狗", ignoreCase = true) || text.contains("kugou", ignoreCase = true)
        if (foundUrl == null && !hasKugouKeyword && text.contains('\n')) {
            return@withContext parsePlainTextPlaylist(text)
        }

        // 2. Resolve short links (163cn.tv / c6.y.qq.com / t*.kugou.com / t.cn) if present
        var expandedText = text
        var resolvedUrl: String? = foundUrl
        if (foundUrl != null && (
                foundUrl.contains("163cn.tv", true) ||
                foundUrl.contains("c6.y.qq.com", true) ||
                foundUrl.contains("t.cn", true) ||
                foundUrl.contains("kugou.com", true)
            )
        ) {
            val resolved = runCatching { resolveRedirect(foundUrl) }.getOrNull()
            if (!resolved.isNullOrBlank()) {
                resolvedUrl = resolved
                expandedText = "$text $resolved"
            }
        }

        val lower = expandedText.lowercase()
        val detectedPlatform = when {
            lower.contains("kugou.com") || lower.contains("酷狗") || kugouGcidRegex.containsMatchIn(expandedText) -> ExternalPlatform.KUGOU
            lower.contains("163.com") || lower.contains("163cn.tv") || lower.contains("网易") -> ExternalPlatform.NETEASE
            lower.contains("qq.com") || lower.contains("qq音乐") || lower.contains("y.qq") -> ExternalPlatform.QQ_MUSIC
            bareDigitsRegex.matches(text) -> preferredPlatform
            else -> preferredPlatform
        }

        if (detectedPlatform == ExternalPlatform.KUGOU) {
            return@withContext fetchKuGouPlaylist(
                rawText = text,
                expandedText = expandedText,
                resolvedUrl = resolvedUrl,
            )
        }

        val playlistId = when (detectedPlatform) {
            ExternalPlatform.NETEASE -> {
                if (bareDigitsRegex.matches(text)) text
                else neteaseIdRegex.find(expandedText)?.groupValues?.getOrNull(1)
            }
            ExternalPlatform.QQ_MUSIC -> {
                if (bareDigitsRegex.matches(text)) text
                else qqPlaylistPathRegex.find(expandedText)?.groupValues?.getOrNull(1)
            }
            ExternalPlatform.KUGOU, ExternalPlatform.TEXT -> null
        }

        if (playlistId.isNullOrBlank()) {
            // Fallback to single/multi-line plain text parsing
            return@withContext parsePlainTextPlaylist(text)
        }

        when (detectedPlatform) {
            ExternalPlatform.NETEASE -> fetchNetEasePlaylist(playlistId)
            ExternalPlatform.QQ_MUSIC -> fetchQqMusicPlaylist(playlistId)
            ExternalPlatform.KUGOU -> fetchKuGouPlaylist(text, expandedText, resolvedUrl)
            ExternalPlatform.TEXT -> parsePlainTextPlaylist(text)
        }
    }

    private fun resolveRedirect(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", BiliHttpClient.DESKTOP_UA)
            .get()
            .build()
        return http.externalClient.newCall(req).execute().use { resp ->
            resp.request.url.toString()
        }
    }

    private fun fetchNetEasePlaylist(playlistId: String): ImportedPlaylist {
        val req = Request.Builder()
            .url("https://music.163.com/api/v6/playlist/detail?id=$playlistId&n=1000")
            .header("Referer", "https://music.163.com/")
            .header("User-Agent", BiliHttpClient.DESKTOP_UA)
            .get()
            .build()

        val root = http.externalClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("网易云接口返回 HTTP ${resp.code}")
            json.parseToJsonElement(resp.body?.string().orEmpty()).asObj()
                ?: throw IOException("网易云歌单数据解析失败")
        }

        val playlistObj = root["playlist"].asObj()
            ?: throw IOException("未找到该网易云歌单（请确认歌单设为公开）")

        val name = playlistObj.str("name").ifBlank { "网易云歌单 $playlistId" }
        val coverUrl = AvBvConverter.normalizeImageUrl(playlistObj.str("coverImgUrl"))
        val desc = playlistObj.str("description").take(120)

        val inlineTracks = playlistObj["tracks"].asArr().orEmpty().mapNotNull { el ->
            parseNetEaseSong(el.asObj())
        }
        val allTrackIds = playlistObj["trackIds"].asArr().orEmpty()
            .mapNotNull { it.asObj()?.long("id")?.takeIf { id -> id > 0L } }
            .take(300)

        // If playlist has more tracks than the unauthenticated inline preview (20), fetch full details via v3/song/detail
        val songs = if (allTrackIds.size > inlineTracks.size) {
            val fetched = fetchNetEaseSongDetails(allTrackIds)
            if (fetched.size >= inlineTracks.size) fetched else inlineTracks
        } else {
            inlineTracks
        }

        if (songs.isEmpty()) throw IOException("该网易云歌单为空或设置了隐私权限")
        return ImportedPlaylist(
            platform = ExternalPlatform.NETEASE,
            id = playlistId,
            name = name,
            coverUrl = coverUrl,
            description = desc,
            songs = songs,
        )
    }

    private fun fetchNetEaseSongDetails(ids: List<Long>): List<ImportedSong> {
        val out = mutableListOf<ImportedSong>()
        ids.chunked(80).forEach { chunk ->
            val cJson = chunk.joinToString(prefix = "[", postfix = "]") { """{"id":$it}""" }
            val body = FormBody.Builder().add("c", cJson).build()
            val req = Request.Builder()
                .url("https://music.163.com/api/v3/song/detail")
                .header("Referer", "https://music.163.com/")
                .header("User-Agent", BiliHttpClient.DESKTOP_UA)
                .post(body)
                .build()
            runCatching {
                http.externalClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val root = json.parseToJsonElement(resp.body?.string().orEmpty()).asObj() ?: return@use
                    root["songs"].asArr().orEmpty().forEach { el ->
                        parseNetEaseSong(el.asObj())?.let { out += it }
                    }
                }
            }
        }
        return out
    }

    private fun parseNetEaseSong(obj: kotlinx.serialization.json.JsonObject?): ImportedSong? {
        if (obj == null) return null
        val title = obj.str("name").trim()
        if (title.isBlank()) return null
        val artists = obj["ar"].asArr().orEmpty()
            .mapNotNull { it.asObj()?.str("name")?.takeIf { n -> n.isNotBlank() } }
            .joinToString(" / ")
        val album = obj["al"].asObj()?.str("name").orEmpty()
        val durationSec = (obj.long("dt") / 1000L).toInt()
        return ImportedSong(
            title = title,
            artist = artists,
            album = album,
            durationSec = durationSec,
        )
    }

    private fun fetchQqMusicPlaylist(disstid: String): ImportedPlaylist {
        val url = "https://c.y.qq.com/qzone/fcg-bin/fcg_ucc_getcdinfo_byids_cp.fcg" +
            "?type=1&json=1&utf8=1&onlysong=0&new_format=1&disstid=$disstid&format=json&inCharset=utf8&outCharset=utf-8"
        val req = Request.Builder()
            .url(url)
            .header("Referer", "https://y.qq.com/")
            .header("Origin", "https://y.qq.com")
            .header("User-Agent", BiliHttpClient.DESKTOP_UA)
            .get()
            .build()

        val root = http.externalClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("QQ 音乐接口返回 HTTP ${resp.code}")
            json.parseToJsonElement(resp.body?.string().orEmpty()).asObj()
                ?: throw IOException("QQ 音乐歌单数据解析失败")
        }

        val cd = root["cdlist"].asArr()?.firstOrNull().asObj()
            ?: throw IOException("未找到该 QQ 音乐歌单（请确认歌单设为公开）")

        val name = cd.str("dissname").ifBlank { "QQ 音乐歌单 $disstid" }
        val coverUrl = AvBvConverter.normalizeImageUrl(cd.str("logo"))
        val desc = cd.str("desc").take(120)

        val songs = cd["songlist"].asArr().orEmpty().take(300).mapNotNull { el ->
            val s = el.asObj() ?: return@mapNotNull null
            val title = s.str("name").ifBlank { s.str("songname") }.trim()
            if (title.isBlank()) return@mapNotNull null
            val artist = s["singer"].asArr().orEmpty()
                .mapNotNull { it.asObj()?.str("name")?.takeIf { n -> n.isNotBlank() } }
                .joinToString(" / ")
            val album = s["album"].asObj()?.str("name").orEmpty().ifBlank { s.str("albumname") }
            val durationSec = s.int("interval")
            ImportedSong(
                title = title,
                artist = artist,
                album = album,
                durationSec = durationSec,
            )
        }

        if (songs.isEmpty()) throw IOException("该 QQ 音乐歌单为空或无法公开读取")
        return ImportedPlaylist(
            platform = ExternalPlatform.QQ_MUSIC,
            id = disstid,
            name = name,
            coverUrl = coverUrl,
            description = desc,
            songs = songs,
        )
    }

    /**
     * Imports KuGou Music playlists via:
     * 1. KuGou Share Code (酷狗码, e.g. "酷狗码：12345678" or bare code when KuGou is selected)
     * 2. User-created playlist link (zlist.html?listid=...&uid=...&sign=... or global_collection_id / gcid_...)
     * 3. Official/curated special playlist link or numeric specialid (kugou.com/yy/special/single/<id>.html / m.kugou.com/plist/list/<id>)
     */
    private fun fetchKuGouPlaylist(
        rawText: String,
        expandedText: String,
        resolvedUrl: String?,
    ): ImportedPlaylist {
        var resolvedName = ""
        var resolvedCover = ""
        var gcid = kugouGcidRegex.find(expandedText)?.groupValues?.getOrNull(1)
        var specialId = kugouSpecialIdRegex.find(expandedText)?.groupValues?.getOrNull(1)

        // Extract query parameters from zlist.html / share links if present
        val targetUrl = resolvedUrl ?: urlRegex.find(expandedText)?.value
        val listIdParam = targetUrl?.let { extractQueryParam(it, "listid") }
        val uidParam = targetUrl?.let { extractQueryParam(it, "uid") ?: extractQueryParam(it, "userid") }
        val signParam = targetUrl?.let { extractQueryParam(it, "sign") }
        if (gcid.isNullOrBlank() && targetUrl != null) {
            gcid = extractQueryParam(targetUrl, "global_collection_id")
                ?: extractQueryParam(targetUrl, "global_specialid")
                ?: extractQueryParam(targetUrl, "gcid")
        }

        // 1. Try KuGou Share Code resolution (酷狗码) when code pattern or bare digits appear
        val explicitCode = kugouCodeRegex.find(rawText)?.groupValues?.getOrNull(1)
        val bareCode = if (bareDigitsRegex.matches(rawText)) rawText else null
        val kugouCodeCandidate = explicitCode ?: if (gcid.isNullOrBlank() && specialId.isNullOrBlank() && listIdParam.isNullOrBlank()) bareCode else null

        if (!kugouCodeCandidate.isNullOrBlank()) {
            val resolvedCode = resolveKuGouCode(kugouCodeCandidate)
            if (resolvedCode != null) {
                if (resolvedCode.name.isNotBlank()) resolvedName = resolvedCode.name
                if (resolvedCode.coverUrl.isNotBlank()) resolvedCover = resolvedCode.coverUrl
                if (resolvedCode.globalCollectionId.isNotBlank()) gcid = resolvedCode.globalCollectionId
                if (resolvedCode.specialId.isNotBlank()) specialId = resolvedCode.specialId
                if (resolvedCode.songs.isNotEmpty()) {
                    return ImportedPlaylist(
                        platform = ExternalPlatform.KUGOU,
                        id = resolvedCode.globalCollectionId.ifBlank { resolvedCode.specialId.ifBlank { kugouCodeCandidate } },
                        name = resolvedName.ifBlank { "酷狗歌单 $kugouCodeCandidate" },
                        coverUrl = resolvedCover,
                        description = "导入自酷狗音乐",
                        songs = resolvedCode.songs,
                    )
                }
            }
        }

        // 2. Try user-created playlist via global_collection_id (pubsongs v2)
        if (!gcid.isNullOrBlank()) {
            val byGcid = fetchKuGouByGlobalCollectionId(gcid)
            if (byGcid != null && byGcid.songs.isNotEmpty()) {
                return byGcid.copy(
                    name = byGcid.name.ifBlank { resolvedName.ifBlank { "酷狗歌单" } },
                    coverUrl = byGcid.coverUrl.ifBlank { resolvedCover },
                )
            }
        }

        // 3. Try user-created zlist share link (listid + uid)
        if (!listIdParam.isNullOrBlank() && !uidParam.isNullOrBlank()) {
            val byZlist = fetchKuGouZlist(listIdParam, uidParam, signParam.orEmpty())
            if (byZlist != null && byZlist.songs.isNotEmpty()) {
                return byZlist.copy(
                    name = byZlist.name.ifBlank { resolvedName.ifBlank { "酷狗歌单 $listIdParam" } },
                    coverUrl = byZlist.coverUrl.ifBlank { resolvedCover },
                )
            }
        }

        // 4. Try official / curated specialid (verified live HTTP endpoint mobilecdnbj.kugou.com/api/v3/special/song)
        val effectiveSpecialId = specialId ?: bareCode
        if (!effectiveSpecialId.isNullOrBlank()) {
            val bySpecial = fetchKuGouSpecialPlaylist(effectiveSpecialId, resolvedName, resolvedCover)
            if (bySpecial != null && bySpecial.songs.isNotEmpty()) {
                return bySpecial
            }
        }

        throw IOException("未解析到酷狗歌单曲目，请确认歌单设为公开，或直接复制酷狗 App「分享歌单链接 / 酷狗码」粘贴")
    }

    private data class KuGouCodeResolution(
        val name: String = "",
        val coverUrl: String = "",
        val globalCollectionId: String = "",
        val specialId: String = "",
        val songs: List<ImportedSong> = emptyList(),
    )

    private fun resolveKuGouCode(code: String): KuGouCodeResolution? {
        val payload = """{"appid":1001,"clientver":9020,"mid":"21511157a05844bd085308bc76ef3343","clienttime":640612895,"key":"36164c4015e704673c588ee202b9ecb8","data":"$code"}"""
        val endpoints = listOf(
            "https://t.kugou.com/command/",
            "http://t.kugou.com/command/",
        )
        for (ep in endpoints) {
            val parsed = runCatching {
                val req = Request.Builder()
                    .url(ep)
                    .header("User-Agent", BiliHttpClient.DESKTOP_UA)
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()
                http.externalClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val root = json.parseToJsonElement(resp.body?.string().orEmpty()).asObj() ?: return@use null
                    val dataObj = root["data"].asObj() ?: return@use null
                    val info = dataObj["info"].asObj() ?: dataObj
                    val name = info.str("name").ifBlank { info.str("specialname") }
                    val cover = normalizeKuGouImage(info.str("imgurl").ifBlank { info.str("pic") })
                    val gcid = info.str("global_collection_id").ifBlank { info.str("global_specialid") }
                    val sid = info.str("specialid").ifBlank {
                        val idStr = info.str("id")
                        if (info.int("type") == 2 || gcid.isBlank()) idStr else ""
                    }
                    val inlineSongs = info["list"].asArr().orEmpty().mapNotNull { parseKuGouSongObj(it.asObj()) }
                    if (gcid.isNotBlank() || sid.isNotBlank() || inlineSongs.isNotEmpty()) {
                        KuGouCodeResolution(
                            name = name,
                            coverUrl = cover,
                            globalCollectionId = gcid,
                            specialId = sid,
                            songs = inlineSongs,
                        )
                    } else null
                }
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun fetchKuGouByGlobalCollectionId(gcid: String): ImportedPlaylist? {
        val url = "http://pubsongs.kugou.com/v2/get_other_list_file" +
            "?appid=1005&clientver=11409&global_collection_id=$gcid&pagesize=300&page=1&type=0"
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", BiliHttpClient.DESKTOP_UA)
                .header("Referer", "https://m.kugou.com/")
                .get()
                .build()
            http.externalClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = json.parseToJsonElement(resp.body?.string().orEmpty()).asObj() ?: return@use null
                val data = root["data"].asObj() ?: return@use null
                val infoArr = data["info"].asArr() ?: data["songs"].asArr() ?: return@use null
                val songs = infoArr.take(300).mapNotNull { parseKuGouSongObj(it.asObj()) }
                if (songs.isEmpty()) return@use null
                val name = data.str("name").ifBlank { "酷狗歌单" }
                val cover = normalizeKuGouImage(data.str("pic").ifBlank { data.str("imgurl") })
                ImportedPlaylist(
                    platform = ExternalPlatform.KUGOU,
                    id = gcid,
                    name = name,
                    coverUrl = cover,
                    description = "导入自酷狗音乐",
                    songs = songs,
                )
            }
        }.getOrNull()
    }

    private fun fetchKuGouZlist(listId: String, uid: String, sign: String): ImportedPlaylist? {
        val urls = listOf(
            "https://m.kugou.com/zlist/list?listid=$listId&type=0&uid=$uid&sign=$sign&pagesize=300&page=1&json=true",
            "http://pubsongs.kugou.com/v2/get_other_list_file?appid=1005&clientver=11409&listid=$listId&userid=$uid&pagesize=300&page=1&type=0",
        )
        for (url in urls) {
            val res = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", BiliHttpClient.DESKTOP_UA)
                    .header("Referer", "https://m.kugou.com/")
                    .get()
                    .build()
                http.externalClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val root = json.parseToJsonElement(resp.body?.string().orEmpty()).asObj() ?: return@use null
                    val data = root["data"].asObj() ?: root["list"].asObj() ?: root
                    val infoArr = data["info"].asArr()
                        ?: root["list"].asObj()?.get("info").asArr()
                        ?: data["songs"].asArr()
                        ?: return@use null
                    val songs = infoArr.take(300).mapNotNull { parseKuGouSongObj(it.asObj()) }
                    if (songs.isEmpty()) return@use null
                    val name = data.str("name").ifBlank { root["info"].asObj()?.str("name").orEmpty() }
                    val cover = normalizeKuGouImage(data.str("pic").ifBlank { root["info"].asObj()?.str("pic").orEmpty() })
                    ImportedPlaylist(
                        platform = ExternalPlatform.KUGOU,
                        id = "kg_${uid}_$listId",
                        name = name.ifBlank { "酷狗歌单 $listId" },
                        coverUrl = cover,
                        description = "导入自酷狗音乐",
                        songs = songs,
                    )
                }
            }.getOrNull()
            if (res != null) return res
        }
        return null
    }

    private fun fetchKuGouSpecialPlaylist(
        specialId: String,
        fallbackName: String,
        fallbackCover: String,
    ): ImportedPlaylist? {
        val songUrl = "http://mobilecdnbj.kugou.com/api/v3/special/song" +
            "?specialid=$specialId&page=1&pagesize=300&plat=0&version=9108"
        val songs = runCatching {
            val req = Request.Builder()
                .url(songUrl)
                .header("User-Agent", BiliHttpClient.DESKTOP_UA)
                .header("Referer", "https://www.kugou.com/")
                .get()
                .build()
            http.externalClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val root = json.parseToJsonElement(resp.body?.string().orEmpty()).asObj() ?: return@use emptyList()
                root["data"].asObj()?.get("info").asArr().orEmpty()
                    .take(300)
                    .mapNotNull { parseKuGouSongObj(it.asObj()) }
            }
        }.getOrDefault(emptyList())

        if (songs.isEmpty()) return null

        // Try fetching metadata (name & cover) from KuGou special/info
        var name = fallbackName
        var cover = fallbackCover
        if (name.isBlank() || cover.isBlank()) {
            runCatching {
                val infoReq = Request.Builder()
                    .url("http://mobilecdnbj.kugou.com/api/v3/special/info?specialid=$specialId&plat=0&version=9108")
                    .header("User-Agent", BiliHttpClient.DESKTOP_UA)
                    .get()
                    .build()
                http.externalClient.newCall(infoReq).execute().use { resp ->
                    val data = json.parseToJsonElement(resp.body?.string().orEmpty()).asObj()?.get("data").asObj()
                    if (data != null) {
                        if (name.isBlank()) name = data.str("specialname")
                        if (cover.isBlank()) cover = normalizeKuGouImage(data.str("imgurl"))
                    }
                }
            }
        }

        return ImportedPlaylist(
            platform = ExternalPlatform.KUGOU,
            id = specialId,
            name = name.ifBlank { "酷狗歌单 $specialId" },
            coverUrl = cover,
            description = "导入自酷狗音乐",
            songs = songs,
        )
    }

    private fun parseKuGouSongObj(obj: kotlinx.serialization.json.JsonObject?): ImportedSong? {
        if (obj == null) return null
        // KuGou returns "Artist - SongTitle" in `filename` or `name`
        val rawName = obj.str("filename").ifBlank { obj.str("name") }.trim()
        val explicitSong = obj.str("songname").trim()
        val explicitSinger = obj.str("singername").ifBlank { obj.str("author_name") }.trim()

        var title = explicitSong
        var artist = explicitSinger
        if (title.isBlank() && rawName.isNotBlank()) {
            val seps = listOf(" - ", " – ", " — ", "-")
            var splitDone = false
            for (sep in seps) {
                if (rawName.contains(sep)) {
                    val parts = rawName.split(sep, limit = 2).map { it.trim() }
                    if (parts[0].isNotBlank() && parts[1].isNotBlank()) {
                        artist = parts[0]
                        title = parts[1]
                        splitDone = true
                        break
                    }
                }
            }
            if (!splitDone) {
                title = rawName
            }
        }
        if (title.isBlank()) return null

        val album = obj.str("remark").ifBlank {
            obj["albuminfo"].asObj()?.str("name").orEmpty()
        }
        val durationSec = obj.int("duration").takeIf { it > 0 }
            ?: (obj.long("timelen") / 1000L).toInt().coerceAtLeast(0)
        return ImportedSong(
            title = title,
            artist = artist,
            album = album,
            durationSec = durationSec,
        )
    }

    private fun normalizeKuGouImage(raw: String): String {
        if (raw.isBlank()) return ""
        return AvBvConverter.normalizeImageUrl(raw.replace("{size}", "400"))
    }

    private fun extractQueryParam(url: String, key: String): String? {
        val m = Regex("""[?&]$key=([^&#]+)""", RegexOption.IGNORE_CASE).find(url)
        return m?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    private fun parsePlainTextPlaylist(raw: String): ImportedPlaylist {
        val songs = raw.lines()
            .map { it.trim().replace(Regex("""^\d+[.、)\s]+"""), "").trim() }
            .filter { it.length >= 2 }
            .take(300)
            .map { line ->
                val separators = listOf(" - ", " – ", " — ", " / ", "-")
                var title = line
                var artist = ""
                for (sep in separators) {
                    if (line.contains(sep)) {
                        val parts = line.split(sep, limit = 2).map { it.trim() }
                        if (parts[0].isNotBlank() && parts[1].isNotBlank()) {
                            title = parts[0]
                            artist = parts[1]
                            break
                        }
                    }
                }
                ImportedSong(title = title, artist = artist)
            }
        if (songs.isEmpty()) throw IOException("未识别到有效歌名，请粘贴歌单链接或每行输入「歌名 - 歌手」")
        return ImportedPlaylist(
            platform = ExternalPlatform.TEXT,
            id = "text_${System.currentTimeMillis()}",
            name = "导入文本歌单 (${songs.size}首)",
            songs = songs,
        )
    }
}
