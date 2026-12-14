package com.bilipure.music.core.lyrics

import android.content.Context
import com.bilipure.music.core.network.BiliHttpClient
import com.bilipure.music.core.network.asArr
import com.bilipure.music.core.network.asObj
import com.bilipure.music.core.network.double
import com.bilipure.music.core.network.long
import com.bilipure.music.core.network.str
import com.bilipure.music.core.util.TitleCleaner
import com.bilipure.music.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import kotlin.math.abs

@Serializable
data class LyricLine(
    val timeMs: Long,
    val text: String,
    val translation: String? = null,
)

@Serializable
data class LyricSourceOption(
    val id: String,
    val provider: String, // "netease" | "lrclib" | "bili_cc"
    val title: String,
    val artist: String,
    val durationSec: Int = 0,
    val rawSyncedLrc: String = "",
    val rawPlainLrc: String = "",
    val subtitleUrl: String = "",
)

@Serializable
data class LyricsDocument(
    val trackKey: String,
    val sourceId: String,
    val sourceLabel: String,
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val hasTranslation: Boolean,
    val offsetMs: Long = 0L,
)

data class LyricsSearchResult(
    val trackKey: String,
    val activeDocument: LyricsDocument?,
    val candidates: List<LyricSourceOption>,
)

object LrcParser {
    private val lineTimestampRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val metadataTagRegex = Regex("""^\[(ti|ar|al|by|offset|re|ve):.*]$""", RegexOption.IGNORE_CASE)

    fun parse(lrc: String, translationLrc: String? = null): List<LyricLine> {
        if (lrc.isBlank()) return emptyList()
        val mainLines = parseRaw(lrc)
        if (mainLines.isEmpty()) return emptyList()
        val transLines = if (!translationLrc.isNullOrBlank()) parseRaw(translationLrc) else emptyList()
        if (transLines.isEmpty()) return mainLines

        return mainLines.map { line ->
            val matchedTrans = transLines.minByOrNull { abs(it.timeMs - line.timeMs) }
                ?.takeIf { abs(it.timeMs - line.timeMs) <= 850L && it.text.isNotBlank() && it.text != line.text }
            line.copy(translation = matchedTrans?.text)
        }
    }

    private fun parseRaw(lrc: String): List<LyricLine> {
        val result = mutableListOf<LyricLine>()
        lrc.lines().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || metadataTagRegex.matches(trimmed)) return@forEach
            val matches = lineTimestampRegex.findAll(trimmed).toList()
            if (matches.isEmpty()) return@forEach
            val lyricText = lineTimestampRegex.replace(trimmed, "").trim()
            if (lyricText.isEmpty()) return@forEach
            for (m in matches) {
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues.getOrNull(3).orEmpty()
                val ms = when (fracRaw.length) {
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    3 -> fracRaw.toLongOrNull() ?: 0L
                    else -> 0L
                }
                result += LyricLine(
                    timeMs = min * 60_000L + sec * 1_000L + ms,
                    text = lyricText,
                )
            }
        }
        return result.sortedBy { it.timeMs }
    }

    fun parsePlain(text: String): List<LyricLine> =
        text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapIndexed { idx, line -> LyricLine(timeMs = idx * 3000L, text = line) }
}

/**
 * Multi-source synced lyrics engine:
 * 1. NetEase Cloud Music (synced LRC + Chinese bilingual translation)
 * 2. LRCLIB (global synced LRC, great for Western / Japanese / ACG tracks)
 * 3. Bilibili CC Subtitles (for Bilibili-original / Vocaloid / cover tracks)
 * Plus disk caching, manual source switching, custom keyword search, and offset tuning.
 */
class LyricsRepository(
    context: Context,
    private val http: BiliHttpClient,
) {
    private val cacheDir = File(context.cacheDir, "lyrics_cache").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val memCache = LinkedHashMap<String, LyricsSearchResult>(32, 0.75f, true)

    fun stableKeyFor(track: Track): String =
        if (track.totalPages > 1) "${track.bvid}_p${track.pageIndex}" else track.bvid

    suspend fun loadLyricsForTrack(track: Track, forceRefresh: Boolean = false): LyricsSearchResult =
        withContext(Dispatchers.IO) {
            val key = stableKeyFor(track)
            if (!forceRefresh) {
                synchronized(memCache) { memCache[key] }?.let { return@withContext it }
                readCachedDocument(key)?.let { cachedDoc ->
                    val res = LyricsSearchResult(key, cachedDoc, emptyList())
                    synchronized(memCache) { memCache[key] = res }
                    return@withContext res
                }
            }

            val cleanedTitle = TitleCleaner.clean(
                if (track.totalPages > 1 && track.pageTitle.isNotBlank()) track.pageTitle else track.title
            ).title
                .replace(Regex("""@\S+"""), "")
                .replace(Regex("""\[[^\]]*]"""), "")
                .replace(Regex("""【[^】]*】"""), "")
                .trim()
                .ifBlank { track.cleanTitle.ifBlank { track.title } }

            val (primarySong, possibleArtist) = TitleCleaner.lyricQuery(cleanedTitle, "")

            val candidates = coroutineScope {
                val neJob = async { searchNetEaseSmart(cleanedTitle, primarySong) }
                val lrcJob = async { searchLrclibSmart(cleanedTitle, primarySong) }
                val biliJob = async { fetchBiliCcSubtitles(track) }
                (neJob.await() + lrcJob.await() + biliJob.await())
                    .distinctBy { "${it.provider}:${it.id}" }
                    .sortedByDescending { scoreCandidate(it, cleanedTitle, primarySong, possibleArtist, track.durationSec) }
                    .take(12)
            }

            var activeDoc: LyricsDocument? = null
            for (candidate in candidates.take(4)) {
                val doc = fetchCandidateDocument(key, candidate)
                if (doc != null && doc.lines.isNotEmpty()) {
                    activeDoc = doc
                    break
                }
            }

            activeDoc?.let { writeCachedDocument(it) }
            val result = LyricsSearchResult(key, activeDoc, candidates)
            synchronized(memCache) { memCache[key] = result }
            result
        }

    suspend fun searchByManualKeyword(track: Track, keyword: String): LyricsSearchResult =
        withContext(Dispatchers.IO) {
            val key = stableKeyFor(track)
            val clean = keyword.trim()
            if (clean.isBlank()) return@withContext loadLyricsForTrack(track, forceRefresh = true)

            val candidates = coroutineScope {
                val neJob = async { searchNetEaseQuery(clean) }
                val lrcJob = async { searchLrclibQuery(clean) }
                (neJob.await() + lrcJob.await())
                    .distinctBy { "${it.provider}:${it.id}" }
                    .sortedByDescending { scoreCandidate(it, clean, clean, "", track.durationSec) }
                    .take(12)
            }

            var activeDoc: LyricsDocument? = null
            for (candidate in candidates.take(3)) {
                val doc = fetchCandidateDocument(key, candidate)
                if (doc != null && doc.lines.isNotEmpty()) {
                    activeDoc = doc
                    break
                }
            }

            activeDoc?.let { writeCachedDocument(it) }
            val result = LyricsSearchResult(key, activeDoc, candidates)
            synchronized(memCache) { memCache[key] = result }
            result
        }

    suspend fun selectCandidate(track: Track, candidate: LyricSourceOption): LyricsDocument? =
        withContext(Dispatchers.IO) {
            val key = stableKeyFor(track)
            val doc = fetchCandidateDocument(key, candidate) ?: return@withContext null
            writeCachedDocument(doc)
            synchronized(memCache) {
                val existing = memCache[key]
                memCache[key] = LyricsSearchResult(
                    trackKey = key,
                    activeDocument = doc,
                    candidates = existing?.candidates.orEmpty(),
                )
            }
            doc
        }

    suspend fun updateOffset(track: Track, offsetMs: Long): LyricsDocument? =
        withContext(Dispatchers.IO) {
            val key = stableKeyFor(track)
            val current = synchronized(memCache) { memCache[key]?.activeDocument }
                ?: readCachedDocument(key)
                ?: return@withContext null
            val updated = current.copy(offsetMs = offsetMs.coerceIn(-5000L, 5000L))
            writeCachedDocument(updated)
            synchronized(memCache) {
                val existing = memCache[key]
                memCache[key] = LyricsSearchResult(
                    trackKey = key,
                    activeDocument = updated,
                    candidates = existing?.candidates.orEmpty(),
                )
            }
            updated
        }

    private fun searchNetEaseSmart(cleanedTitle: String, primarySong: String): List<LyricSourceOption> {
        val first = searchNetEaseQuery(cleanedTitle)
        if (first.size >= 3 || cleanedTitle.equals(primarySong, ignoreCase = true)) {
            return first
        }
        val second = searchNetEaseQuery(primarySong)
        return (first + second).distinctBy { it.id }
    }

    private fun searchNetEaseQuery(q: String): List<LyricSourceOption> {
        if (q.isBlank()) return emptyList()
        val encoded = URLEncoder.encode(q, "UTF-8")
        val req = Request.Builder()
            .url("https://music.163.com/api/search/get/web?s=$encoded&type=1&limit=6&offset=0")
            .header("Referer", "https://music.163.com/")
            .header("User-Agent", BiliHttpClient.DESKTOP_UA)
            .get()
            .build()
        return runCatching {
            http.externalClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val root = json.parseToJsonElement(resp.body?.string().orEmpty()).asObj() ?: return@use emptyList()
                val songs = root["result"].asObj()?.get("songs").asArr() ?: return@use emptyList()
                songs.mapNotNull { el ->
                    val s = el.asObj() ?: return@mapNotNull null
                    val id = s.long("id").takeIf { it > 0L } ?: return@mapNotNull null
                    val name = s.str("name")
                    val artist = s["artists"].asArr()?.mapNotNull { it.asObj()?.str("name") }
                        ?.filter { it.isNotBlank() }
                        ?.joinToString(" / ").orEmpty()
                    val durationSec = (s.long("duration") / 1000L).toInt()
                    LyricSourceOption(
                        id = "netease_$id",
                        provider = "netease",
                        title = name,
                        artist = artist,
                        durationSec = durationSec,
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun searchLrclibSmart(cleanedTitle: String, primarySong: String): List<LyricSourceOption> {
        val first = searchLrclibQuery(cleanedTitle)
        if (first.isNotEmpty() || cleanedTitle.equals(primarySong, ignoreCase = true)) return first
        return searchLrclibQuery(primarySong)
    }

    private fun searchLrclibQuery(q: String): List<LyricSourceOption> {
        if (q.isBlank()) return emptyList()
        val encoded = URLEncoder.encode(q, "UTF-8")
        val req = Request.Builder()
            .url("https://lrclib.net/api/search?q=$encoded")
            .header("User-Agent", "BiliPure/1.0 (Android)")
            .get()
            .build()
        return runCatching {
            http.externalClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).asArr() ?: return@use emptyList()
                arr.take(5).mapNotNull { el ->
                    val obj = el.asObj() ?: return@mapNotNull null
                    val id = obj.long("id").takeIf { it > 0L } ?: return@mapNotNull null
                    val synced = obj.str("syncedLyrics")
                    val plain = obj.str("plainLyrics")
                    if (synced.isBlank() && plain.isBlank()) return@mapNotNull null
                    LyricSourceOption(
                        id = "lrclib_$id",
                        provider = "lrclib",
                        title = obj.str("trackName"),
                        artist = obj.str("artistName"),
                        durationSec = obj.double("duration").toInt(),
                        rawSyncedLrc = synced,
                        rawPlainLrc = plain,
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun fetchBiliCcSubtitles(track: Track): List<LyricSourceOption> {
        if (track.cid <= 0L) return emptyList()
        return runCatching {
            val root = http.getBiliJson(
                baseUrl = "https://api.bilibili.com/x/player/wbi/v2",
                params = mapOf("bvid" to track.bvid, "cid" to track.cid.toString()),
                signed = true,
            )
            val subs = root["data"].asObj()?.get("subtitle").asObj()?.get("subtitles").asArr().orEmpty()
            subs.mapNotNull { el ->
                val obj = el.asObj() ?: return@mapNotNull null
                val rawUrl = obj.str("subtitle_url")
                if (rawUrl.isBlank()) return@mapNotNull null
                val url = if (rawUrl.startsWith("//")) "https:$rawUrl" else rawUrl
                val langDoc = obj.str("lan_doc").ifBlank { obj.str("lan") }
                LyricSourceOption(
                    id = "bili_cc_${obj.str("id_str").ifBlank { langDoc }}",
                    provider = "bili_cc",
                    title = "B站字幕 · $langDoc",
                    artist = track.artist,
                    durationSec = track.durationSec,
                    subtitleUrl = url,
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchCandidateDocument(trackKey: String, option: LyricSourceOption): LyricsDocument? {
        return when (option.provider) {
            "lrclib" -> {
                val syncedLines = LrcParser.parse(option.rawSyncedLrc)
                if (syncedLines.isNotEmpty()) {
                    LyricsDocument(
                        trackKey = trackKey,
                        sourceId = option.id,
                        sourceLabel = "LRCLIB · ${option.title}",
                        lines = syncedLines,
                        isSynced = true,
                        hasTranslation = false,
                    )
                } else {
                    val plainLines = LrcParser.parsePlain(option.rawPlainLrc)
                    if (plainLines.isEmpty()) null else LyricsDocument(
                        trackKey = trackKey,
                        sourceId = option.id,
                        sourceLabel = "LRCLIB（纯文本）",
                        lines = plainLines,
                        isSynced = false,
                        hasTranslation = false,
                    )
                }
            }

            "netease" -> {
                val songId = option.id.removePrefix("netease_")
                val req = Request.Builder()
                    .url("https://music.163.com/api/song/lyric?id=$songId&lv=1&tv=1&kv=1")
                    .header("Referer", "https://music.163.com/")
                    .header("User-Agent", BiliHttpClient.DESKTOP_UA)
                    .get()
                    .build()
                runCatching {
                    http.externalClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val root = json.parseToJsonElement(resp.body?.string().orEmpty()).asObj() ?: return@use null
                        val lrc = root["lrc"].asObj()?.str("lyric").orEmpty()
                        val tlyric = root["tlyric"].asObj()?.str("lyric")?.ifBlank { null }
                        val parsed = LrcParser.parse(lrc, tlyric)
                        if (parsed.isEmpty()) return@use null
                        LyricsDocument(
                            trackKey = trackKey,
                            sourceId = option.id,
                            sourceLabel = "网易云 · ${option.title}",
                            lines = parsed,
                            isSynced = true,
                            hasTranslation = parsed.any { !it.translation.isNullOrBlank() },
                        )
                    }
                }.getOrNull()
            }

            "bili_cc" -> {
                if (option.subtitleUrl.isBlank()) return null
                val req = Request.Builder()
                    .url(option.subtitleUrl)
                    .header("User-Agent", BiliHttpClient.DESKTOP_UA)
                    .get()
                    .build()
                runCatching {
                    http.externalClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val root = json.parseToJsonElement(resp.body?.string().orEmpty()).asObj() ?: return@use null
                        val bodyArr = root["body"].asArr() ?: return@use null
                        val lines = bodyArr.mapNotNull { el ->
                            val item = el.asObj() ?: return@mapNotNull null
                            val content = item.str("content").trim()
                            if (content.isBlank()) return@mapNotNull null
                            val fromMs = (item.double("from") * 1000.0).toLong()
                            LyricLine(timeMs = fromMs, text = content)
                        }.sortedBy { it.timeMs }
                        if (lines.isEmpty()) return@use null
                        LyricsDocument(
                            trackKey = trackKey,
                            sourceId = option.id,
                            sourceLabel = option.title,
                            lines = lines,
                            isSynced = true,
                            hasTranslation = false,
                        )
                    }
                }.getOrNull()
            }

            else -> null
        }
    }

    private fun scoreCandidate(
        c: LyricSourceOption,
        fullTitle: String,
        primarySong: String,
        possibleArtist: String,
        targetDurationSec: Int,
    ): Int {
        var score = 0
        val ct = c.title.lowercase()
        val ft = fullTitle.lowercase()
        val ps = primarySong.lowercase()
        if (ct == ps || ct == ft) score += 65
        else if (ct.isNotBlank() && (ft.contains(ct) || ct.contains(ps))) score += 40

        if (possibleArtist.isNotBlank()) {
            val ca = c.artist.lowercase()
            val pa = possibleArtist.lowercase()
            if (ca.contains(pa) || pa.contains(ca)) score += 25
        }
        if (targetDurationSec > 0 && c.durationSec > 0) {
            val diff = abs(targetDurationSec - c.durationSec)
            when {
                diff <= 5 -> score += 28
                diff <= 15 -> score += 14
                diff > 60 -> score -= 18
            }
        }
        if (c.provider == "netease") score += 12 // Usually has bilingual Chinese translation
        if (c.provider == "bili_cc") score += 6
        if (c.rawSyncedLrc.isNotBlank()) score += 10
        return score
    }

    private fun cacheFile(trackKey: String): File =
        File(cacheDir, "${trackKey.replace(Regex("[^A-Za-z0-9_-]"), "_")}.json")

    private fun readCachedDocument(trackKey: String): LyricsDocument? {
        val file = cacheFile(trackKey)
        if (!file.exists()) return null
        return runCatching { json.decodeFromString<LyricsDocument>(file.readText()) }.getOrNull()
    }

    private fun writeCachedDocument(doc: LyricsDocument) {
        runCatching { cacheFile(doc.trackKey).writeText(json.encodeToString(doc)) }
    }

    fun clearCache() {
        synchronized(memCache) { memCache.clear() }
        cacheDir.listFiles()?.forEach { it.delete() }
    }

    /**
     * Translates a LyricsDocument without built-in translations into Simplified Chinese
     * using Google Translate GTX with automatic MyMemory fallback, and persists it to cache.
     */
    suspend fun translateDocument(track: Track, doc: LyricsDocument): LyricsDocument? =
        withContext(Dispatchers.IO) {
            if (doc.lines.isEmpty()) return@withContext doc
            if (doc.hasTranslation) return@withContext doc

            val translatedTexts = arrayOfNulls<String>(doc.lines.size)
            val batchSize = 14
            var start = 0
            while (start < doc.lines.size) {
                val end = (start + batchSize).coerceAtMost(doc.lines.size)
                val slice = doc.lines.subList(start, end)
                val batchResults = translateBatchToChinese(slice.map { it.text })
                for (i in slice.indices) {
                    val orig = slice[i].text.trim()
                    val trans = batchResults.getOrNull(i)?.trim().orEmpty()
                    if (trans.isNotBlank() && !trans.equals(orig, ignoreCase = true)) {
                        translatedTexts[start + i] = trans
                    }
                }
                start = end
            }

            val anyTranslated = translatedTexts.any { !it.isNullOrBlank() }
            if (!anyTranslated) return@withContext null

            val updatedLines = doc.lines.mapIndexed { idx, line ->
                line.copy(translation = translatedTexts[idx] ?: line.translation)
            }
            val updated = doc.copy(
                lines = updatedLines,
                hasTranslation = true,
                sourceLabel = if (doc.sourceLabel.contains("译")) doc.sourceLabel else "${doc.sourceLabel} · 在线译文",
            )
            writeCachedDocument(updated)
            val key = stableKeyFor(track)
            synchronized(memCache) {
                val existing = memCache[key]
                memCache[key] = LyricsSearchResult(
                    trackKey = key,
                    activeDocument = updated,
                    candidates = existing?.candidates.orEmpty(),
                )
            }
            updated
        }

    private fun translateBatchToChinese(lines: List<String>): List<String> {
        if (lines.isEmpty()) return emptyList()
        val google = translateViaGoogleGtx(lines)
        if (google.size == lines.size && google.any { it.isNotBlank() }) return google
        return lines.map { line -> translateViaMyMemory(line).orEmpty() }
    }

    private fun translateViaGoogleGtx(lines: List<String>): List<String> {
        val joined = lines.joinToString("\n")
        val encoded = URLEncoder.encode(joined, "UTF-8")
        val req = Request.Builder()
            .url("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=zh-CN&dt=t&q=$encoded")
            .header("User-Agent", BiliHttpClient.DESKTOP_UA)
            .get()
            .build()
        return runCatching {
            http.externalClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val root = json.parseToJsonElement(resp.body?.string().orEmpty()).asArr() ?: return@use emptyList()
                val segments = root.firstOrNull().asArr() ?: return@use emptyList()
                val full = buildString {
                    for (seg in segments) {
                        val segArr = seg.asArr() ?: continue
                        val part = segArr.firstOrNull()?.toString()?.trim('"')
                            ?.replace("\\n", "\n")
                            ?.replace("\\\"", "\"")
                        if (!part.isNullOrEmpty()) append(part)
                    }
                }
                val split = full.split("\n")
                if (split.size == lines.size) split else emptyList()
            }
        }.getOrDefault(emptyList())
    }

    private fun translateViaMyMemory(line: String): String? {
        val clean = line.trim()
        if (clean.isBlank() || isMostlyChinese(clean)) return null
        val srcLang = detectRoughLang(clean)
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val req = Request.Builder()
            .url("https://api.mymemory.translated.net/get?q=$encoded&langpair=$srcLang|zh-CN")
            .header("User-Agent", "BiliPure/1.0 (Android)")
            .get()
            .build()
        return runCatching {
            http.externalClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = json.parseToJsonElement(resp.body?.string().orEmpty()).asObj() ?: return@use null
                root["responseData"].asObj()?.str("translatedText")?.takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    companion object {
        fun needsChineseTranslation(doc: LyricsDocument): Boolean {
            if (doc.hasTranslation || doc.lines.isEmpty()) return false
            val sample = doc.lines.dropWhile { it.text.contains("作词") || it.text.contains("作曲") || it.text.contains("编曲") }
                .take(16)
                .joinToString(" ") { it.text }
            if (sample.isBlank()) return false
            var han = 0
            var kanaOrHangul = 0
            var latin = 0
            for (ch in sample) {
                val c = ch.code
                when {
                    c in 0x3040..0x30FF || c in 0xAC00..0xD7AF -> kanaOrHangul++
                    c in 0x4E00..0x9FFF -> han++
                    ch in 'A'..'Z' || ch in 'a'..'z' -> latin++
                }
            }
            val total = han + kanaOrHangul + latin
            if (total < 6) return false
            // Japanese / Korean lyrics always benefit from Chinese translation;
            // English/Western lyrics benefit when Latin letters dominate over Han chars.
            return kanaOrHangul >= 3 || (latin > han * 2)
        }

        private fun isMostlyChinese(text: String): Boolean {
            var han = 0
            var other = 0
            for (ch in text) {
                val c = ch.code
                if (c in 0x4E00..0x9FFF) han++
                else if (ch.isLetter()) other++
            }
            return han > 0 && han >= other
        }

        private fun detectRoughLang(text: String): String {
            var kana = 0
            var hangul = 0
            for (ch in text) {
                val c = ch.code
                if (c in 0x3040..0x30FF) kana++
                else if (c in 0xAC00..0xD7AF) hangul++
            }
            return when {
                kana > 0 -> "ja"
                hangul > 0 -> "ko"
                else -> "en"
            }
        }
    }
}
