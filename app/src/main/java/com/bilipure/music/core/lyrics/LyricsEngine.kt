package com.bilipure.music.core.lyrics

import android.content.Context
import com.bilipure.music.core.network.BiliHttpClient
import com.bilipure.music.core.network.asArr
import com.bilipure.music.core.network.asObj
import com.bilipure.music.core.network.double
import com.bilipure.music.core.network.long
import com.bilipure.music.core.network.str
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
    val confidenceScore: Double = 0.0,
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
    val algorithmVersion: Int = 1,
    val confidenceScore: Double = 100.0,
    val durationSec: Int = 0,
    val isManualSelection: Boolean = false,
    val userOffsetMs: Long? = null,
    val timeScale: Double = 1.0,
    val autoCalibrated: Boolean = false,
) {
    val effectiveOffsetMs: Long get() = userOffsetMs ?: offsetMs
}

data class LyricsSearchResult(
    val trackKey: String,
    val activeDocument: LyricsDocument?,
    val candidates: List<LyricSourceOption>,
    val rejectedReason: String? = null,
)

object LrcParser {
    private val lineTimestampRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val offsetTagRegex = Regex("""^\[offset:\s*([+-]?\d+)\s*]$""", RegexOption.IGNORE_CASE)
    private val metadataTagRegex = Regex("""^\[(ti|ar|al|by|offset|re|ve|length|author):.*]$""", RegexOption.IGNORE_CASE)

    fun parse(lrc: String, translationLrc: String? = null): List<LyricLine> {
        if (lrc.isBlank()) return emptyList()
        val mainLines = parseRaw(lrc)
        if (mainLines.isEmpty()) return emptyList()
        val transLines = if (!translationLrc.isNullOrBlank()) parseRaw(translationLrc) else emptyList()
        if (transLines.isEmpty()) return mainLines
        return LyricsTimeline.alignBilingual(mainLines, transLines)
    }

    private fun parseRaw(lrc: String): List<LyricLine> {
        var globalOffsetMs = 0L
        val rawParsed = mutableListOf<LyricLine>()

        lrc.lines().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@forEach

            val offsetMatch = offsetTagRegex.matchEntire(trimmed)
            if (offsetMatch != null) {
                globalOffsetMs = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
                return@forEach
            }
            if (metadataTagRegex.matches(trimmed)) return@forEach

            val matches = lineTimestampRegex.findAll(trimmed).toList()
            if (matches.isEmpty()) return@forEach

            val lyricText = lineTimestampRegex.replace(trimmed, "").trim()
            if (lyricText.isEmpty()) return@forEach

            for (m in matches) {
                val min = m.groupValues[1].toLongOrNull() ?: continue
                val sec = m.groupValues[2].toLongOrNull() ?: continue
                if (min > 180L || sec >= 60L) continue // Filter abnormal timestamps
                val fracRaw = m.groupValues.getOrNull(3).orEmpty()
                val ms = when (fracRaw.length) {
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    3 -> fracRaw.toLongOrNull() ?: 0L
                    else -> 0L
                }
                val baseMs = min * 60_000L + sec * 1_000L + ms
                // Per LRC standard: positive [offset:+N] shifts lyrics earlier by N ms
                val adjustedMs = (baseMs - globalOffsetMs).coerceAtLeast(0L)
                rawParsed += LyricLine(
                    timeMs = adjustedMs,
                    text = lyricText,
                )
            }
        }

        if (rawParsed.isEmpty()) return emptyList()
        val sorted = rawParsed.sortedBy { it.timeMs }
        // Deduplicate exact identical (timeMs, text) duplicates while keeping distinct lines
        val deduped = ArrayList<LyricLine>(sorted.size)
        for (line in sorted) {
            val prev = deduped.lastOrNull()
            if (prev != null && prev.timeMs == line.timeMs && prev.text == line.text) continue
            deduped += line
        }
        return deduped
    }

    /**
     * Plain text lyrics NEVER fabricate fake timestamps (timeMs = -1L) so they will never auto-scroll erroneously.
     */
    fun parsePlain(text: String): List<LyricLine> =
        text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !metadataTagRegex.matches(it) }
            .map { line -> LyricLine(timeMs = -1L, text = line) }
}

/**
 * Multi-source synced lyrics engine v2:
 * - Dedicated Bilibili title parser & version conflict detector
 * - Confidence-scored candidate ranking (NetEase + LRCLIB + Bilibili CC) with minimum auto-accept threshold
 * - Reliable anchor-based auto-calibration (via same-video Bilibili CC) & permanent per-(track, source) ±60s user calibration
 * - Ordered 1-to-1 bilingual alignment & indexed online translation (zero line-shift misalignment)
 * - Stable BVID+CID+Page cache keys & automatic v2 re-evaluation of old auto-matched caches.
 */
class LyricsRepository(
    context: Context,
    private val http: BiliHttpClient,
) {
    private val cacheDir = File(context.cacheDir, "lyrics_cache").apply { mkdirs() }
    private val calibrationFile = File(cacheDir, "lyric_calibrations.json")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val memCache = LinkedHashMap<String, LyricsSearchResult>(36, 0.75f, true)
    private val calibrationLock = Any()
    private val userCalibrations: MutableMap<String, Long> = loadCalibrationsFromDisk()

    fun stableKeyFor(track: Track): String {
        val base = track.bvid.ifBlank { "track_${track.title.hashCode()}" }
        val cidPart = if (track.cid > 0L) "_c${track.cid}" else ""
        val pagePart = if (track.totalPages > 1) "_p${track.pageIndex}" else ""
        return "$base$cidPart$pagePart"
    }

    private fun legacyKeyFor(track: Track): String =
        if (track.totalPages > 1) "${track.bvid}_p${track.pageIndex}" else track.bvid

    suspend fun loadLyricsForTrack(track: Track, forceRefresh: Boolean = false): LyricsSearchResult =
        withContext(Dispatchers.IO) {
            val key = stableKeyFor(track)
            if (!forceRefresh) {
                synchronized(memCache) { memCache[key] }?.let { cached ->
                    val doc = cached.activeDocument
                    if (doc != null && (doc.isManualSelection || doc.algorithmVersion >= CURRENT_ALGO_VERSION)) {
                        return@withContext cached
                    }
                }
                val diskDoc = readCachedDocument(key) ?: readCachedDocument(legacyKeyFor(track))
                if (diskDoc != null && (diskDoc.isManualSelection || diskDoc.algorithmVersion >= CURRENT_ALGO_VERSION)) {
                    val calibrated = applySavedCalibration(key, diskDoc.copy(trackKey = key))
                    val res = LyricsSearchResult(key, calibrated, emptyList())
                    synchronized(memCache) { memCache[key] = res }
                    return@withContext res
                }
            }

            val parsed = BiliMusicTitleParser.parse(track)
            val candidates = coroutineScope {
                val queries = parsed.searchQueries
                val neJob = async { searchNetEaseMulti(queries) }
                val lrcJob = async { searchLrclibMulti(queries) }
                val biliJob = async { fetchBiliCcSubtitles(track) }
                val rawAll = (neJob.await() + lrcJob.await() + biliJob.await())
                    .distinctBy { "${it.provider}:${it.id}" }
                rawAll.map { opt ->
                    opt.copy(confidenceScore = LyricsCandidateScorer.score(opt, parsed, track.durationSec))
                }
                    .sortedByDescending { it.confidenceScore }
                    .take(15)
            }

            // If track is clearly pure instrumental and no Bilibili CC exists, don't force vocal lyrics!
            val ccOption = candidates.firstOrNull { it.provider == "bili_cc" }
            val acceptable = candidates.filter { it.confidenceScore >= LyricsCandidateScorer.MIN_AUTO_ACCEPT_SCORE }

            var activeDoc: LyricsDocument? = null
            for (candidate in acceptable.take(4)) {
                val fetched = fetchCandidateDocument(key, candidate, track.durationSec)
                if (fetched != null && fetched.lines.isNotEmpty()) {
                    activeDoc = fetched
                    break
                }
            }

            // Optional reliable anchor-based auto-calibration using same-video Bilibili CC subtitles
            if (activeDoc != null && activeDoc.isSynced && activeDoc.sourceId.startsWith("bili_cc").not() && ccOption != null) {
                val ccDoc = runCatching { fetchCandidateDocument(key, ccOption, track.durationSec) }.getOrNull()
                if (ccDoc != null && ccDoc.lines.size >= 4) {
                    val anchorOffset = LyricsTimeline.tryCalibrateOffsetFromAnchors(activeDoc.lines, ccDoc.lines)
                    if (anchorOffset != null && anchorOffset != 0L) {
                        activeDoc = activeDoc.copy(offsetMs = anchorOffset, autoCalibrated = true)
                    }
                }
            }

            if (activeDoc != null) {
                activeDoc = applySavedCalibration(key, activeDoc)
                writeCachedDocument(activeDoc)
            }

            val rejectedReason = when {
                activeDoc != null -> null
                parsed.isLikelyInstrumental -> "检测到纯音乐或伴奏，已跳过人声歌词"
                candidates.isNotEmpty() -> "暂未匹配到高可信度歌词，可点击下方手动换源"
                else -> "暂未找到匹配歌词，可尝试 AI 识词或手动搜词"
            }

            val result = LyricsSearchResult(key, activeDoc, candidates, rejectedReason)
            synchronized(memCache) {
                // Never permanently cache match failures in disk; keep in memory only when activeDoc != null
                if (activeDoc != null) memCache[key] = result else memCache.remove(key)
            }
            result
        }

    suspend fun searchByManualKeyword(
        track: Track,
        keyword: String,
        isManualUserChoice: Boolean = true,
    ): LyricsSearchResult =
        withContext(Dispatchers.IO) {
            val key = stableKeyFor(track)
            val clean = keyword.trim()
            if (clean.isBlank()) return@withContext loadLyricsForTrack(track, forceRefresh = true)

            val syntheticTrack = track.copy(title = clean, pageTitle = "")
            val parsed = BiliMusicTitleParser.parse(syntheticTrack)

            val candidates = coroutineScope {
                val neJob = async { searchNetEaseQuery(clean) }
                val lrcJob = async { searchLrclibQuery(clean) }
                (neJob.await() + lrcJob.await())
                    .distinctBy { "${it.provider}:${it.id}" }
                    .map { opt ->
                        opt.copy(confidenceScore = LyricsCandidateScorer.score(opt, parsed, track.durationSec))
                    }
                    .sortedByDescending { it.confidenceScore }
                    .take(15)
            }

            var activeDoc: LyricsDocument? = null
            for (candidate in candidates.take(3)) {
                val doc = fetchCandidateDocument(key, candidate, track.durationSec)
                if (doc != null && doc.lines.isNotEmpty()) {
                    activeDoc = applySavedCalibration(
                        key,
                        doc.copy(isManualSelection = isManualUserChoice),
                    )
                    break
                }
            }

            activeDoc?.let { writeCachedDocument(it) }
            val result = LyricsSearchResult(key, activeDoc, candidates)
            synchronized(memCache) {
                if (activeDoc != null) memCache[key] = result else memCache.remove(key)
            }
            result
        }

    suspend fun selectCandidate(track: Track, candidate: LyricSourceOption): LyricsDocument? =
        withContext(Dispatchers.IO) {
            val key = stableKeyFor(track)
            val rawDoc = fetchCandidateDocument(key, candidate, track.durationSec) ?: return@withContext null
            val doc = applySavedCalibration(key, rawDoc.copy(isManualSelection = true))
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

    suspend fun resetToAutoMatch(track: Track): LyricsSearchResult =
        withContext(Dispatchers.IO) {
            val key = stableKeyFor(track)
            synchronized(memCache) { memCache.remove(key) }
            runCatching { cacheFile(key).delete() }
            runCatching { cacheFile(legacyKeyFor(track)).delete() }
            loadLyricsForTrack(track, forceRefresh = true)
        }

    suspend fun updateOffset(track: Track, offsetMs: Long): LyricsDocument? =
        withContext(Dispatchers.IO) {
            val key = stableKeyFor(track)
            val current = synchronized(memCache) { memCache[key]?.activeDocument }
                ?: readCachedDocument(key)
                ?: return@withContext null
            val clamped = offsetMs.coerceIn(LyricsTimeline.MIN_OFFSET_MS, LyricsTimeline.MAX_OFFSET_MS)
            saveCalibration(key, current.sourceId, clamped)
            val updated = current.copy(offsetMs = clamped, userOffsetMs = clamped)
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

    suspend fun resetOffset(track: Track): LyricsDocument? =
        withContext(Dispatchers.IO) {
            val key = stableKeyFor(track)
            val current = synchronized(memCache) { memCache[key]?.activeDocument }
                ?: readCachedDocument(key)
                ?: return@withContext null
            removeCalibration(key, current.sourceId)
            val updated = current.copy(offsetMs = 0L, userOffsetMs = null, autoCalibrated = false)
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

    private fun searchNetEaseMulti(queries: List<String>): List<LyricSourceOption> {
        val acc = mutableListOf<LyricSourceOption>()
        for (q in queries.take(3)) {
            acc += searchNetEaseQuery(q)
            if (acc.distinctBy { it.id }.size >= 6) break
        }
        return acc.distinctBy { it.id }
    }

    private fun searchNetEaseQuery(q: String): List<LyricSourceOption> {
        if (q.isBlank()) return emptyList()
        val encoded = URLEncoder.encode(q, "UTF-8")
        val req = Request.Builder()
            .url("https://music.163.com/api/search/get/web?s=$encoded&type=1&limit=8&offset=0")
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

    private fun searchLrclibMulti(queries: List<String>): List<LyricSourceOption> {
        val acc = mutableListOf<LyricSourceOption>()
        for (q in queries.take(2)) {
            acc += searchLrclibQuery(q)
            if (acc.distinctBy { it.id }.size >= 5) break
        }
        return acc.distinctBy { it.id }
    }

    private fun searchLrclibQuery(q: String): List<LyricSourceOption> {
        if (q.isBlank()) return emptyList()
        val encoded = URLEncoder.encode(q, "UTF-8")
        val req = Request.Builder()
            .url("https://lrclib.net/api/search?q=$encoded")
            .header("User-Agent", "BiliPure/2.0 (Android)")
            .get()
            .build()
        return runCatching {
            http.externalClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).asArr() ?: return@use emptyList()
                arr.take(6).mapNotNull { el ->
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

    private fun fetchCandidateDocument(
        trackKey: String,
        option: LyricSourceOption,
        trackDurationSec: Int,
    ): LyricsDocument? {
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
                        algorithmVersion = CURRENT_ALGO_VERSION,
                        confidenceScore = option.confidenceScore,
                        durationSec = option.durationSec.takeIf { it > 0 } ?: trackDurationSec,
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
                        algorithmVersion = CURRENT_ALGO_VERSION,
                        confidenceScore = option.confidenceScore,
                        durationSec = option.durationSec.takeIf { it > 0 } ?: trackDurationSec,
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
                            algorithmVersion = CURRENT_ALGO_VERSION,
                            confidenceScore = option.confidenceScore,
                            durationSec = option.durationSec.takeIf { it > 0 } ?: trackDurationSec,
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
                            val fromMs = (item.double("from") * 1000.0).toLong().coerceAtLeast(0L)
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
                            algorithmVersion = CURRENT_ALGO_VERSION,
                            confidenceScore = option.confidenceScore,
                            durationSec = trackDurationSec,
                        )
                    }
                }.getOrNull()
            }

            else -> null
        }
    }

    private fun applySavedCalibration(trackKey: String, doc: LyricsDocument): LyricsDocument {
        val saved = synchronized(calibrationLock) { userCalibrations["$trackKey|${doc.sourceId}"] }
        return if (saved != null) {
            doc.copy(offsetMs = saved, userOffsetMs = saved)
        } else {
            doc
        }
    }

    private fun saveCalibration(trackKey: String, sourceId: String, offsetMs: Long) {
        synchronized(calibrationLock) {
            userCalibrations["$trackKey|$sourceId"] = offsetMs
            persistCalibrationsLocked()
        }
    }

    private fun removeCalibration(trackKey: String, sourceId: String) {
        synchronized(calibrationLock) {
            userCalibrations.remove("$trackKey|$sourceId")
            persistCalibrationsLocked()
        }
    }

    private fun loadCalibrationsFromDisk(): MutableMap<String, Long> {
        if (!calibrationFile.exists()) return linkedMapOf()
        return runCatching {
            json.decodeFromString<Map<String, Long>>(calibrationFile.readText()).toMutableMap()
        }.getOrDefault(linkedMapOf())
    }

    private fun persistCalibrationsLocked() {
        runCatching { calibrationFile.writeText(json.encodeToString<Map<String, Long>>(userCalibrations)) }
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
        cacheDir.listFiles()?.forEach { f ->
            // Preserve user's manual calibrations file when clearing lyric cache!
            if (f.name != calibrationFile.name) f.delete()
        }
    }

    /**
     * Translates a LyricsDocument without built-in translations into Simplified Chinese
     * using strict indexed line markers (`[[0]] ...`) to prevent batch line-shift misalignment,
     * and preserves the user's latest calibration offset on write.
     */
    suspend fun translateDocument(track: Track, doc: LyricsDocument): LyricsDocument? =
        withContext(Dispatchers.IO) {
            if (doc.lines.isEmpty()) return@withContext doc
            if (doc.hasTranslation) return@withContext doc

            val translatedTexts = arrayOfNulls<String>(doc.lines.size)
            val batchSize = 12
            var start = 0
            while (start < doc.lines.size) {
                val end = (start + batchSize).coerceAtMost(doc.lines.size)
                val slice = doc.lines.subList(start, end)
                val batchMap = translateBatchIndexedToChinese(slice.map { it.text })
                for (i in slice.indices) {
                    val orig = slice[i].text.trim()
                    val trans = batchMap[i]?.trim().orEmpty()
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
            val key = stableKeyFor(track)
            // Always re-apply the latest saved user calibration so async translation never overwrites it!
            val latestOffset = synchronized(calibrationLock) { userCalibrations["$key|${doc.sourceId}"] }
            val updated = doc.copy(
                lines = updatedLines,
                hasTranslation = true,
                offsetMs = latestOffset ?: doc.offsetMs,
                userOffsetMs = latestOffset ?: doc.userOffsetMs,
                sourceLabel = if (doc.sourceLabel.contains("译")) doc.sourceLabel else "${doc.sourceLabel} · 在线译文",
            )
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

    private fun translateBatchIndexedToChinese(lines: List<String>): Map<Int, String> {
        if (lines.isEmpty()) return emptyMap()
        val google = translateViaGoogleGtxIndexed(lines)
        if (google.isNotEmpty()) return google
        val fallback = mutableMapOf<Int, String>()
        lines.forEachIndexed { idx, line ->
            translateViaMyMemory(line)?.let { fallback[idx] = it }
        }
        return fallback
    }

    private fun translateViaGoogleGtxIndexed(lines: List<String>): Map<Int, String> {
        val numbered = lines.mapIndexed { idx, text -> "[[$idx]] $text" }.joinToString("\n")
        val encoded = URLEncoder.encode(numbered, "UTF-8")
        val req = Request.Builder()
            .url("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=zh-CN&dt=t&q=$encoded")
            .header("User-Agent", BiliHttpClient.DESKTOP_UA)
            .get()
            .build()
        return runCatching {
            http.externalClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyMap()
                val root = json.parseToJsonElement(resp.body?.string().orEmpty()).asArr() ?: return@use emptyMap()
                val segments = root.firstOrNull().asArr() ?: return@use emptyMap()
                val full = buildString {
                    for (seg in segments) {
                        val segArr = seg.asArr() ?: continue
                        val part = segArr.firstOrNull()?.toString()?.trim('"')
                            ?.replace("\\n", "\n")
                            ?.replace("\\\"", "\"")
                        if (!part.isNullOrEmpty()) append(part)
                    }
                }
                parseIndexedTranslationPayload(full, lines.size)
            }
        }.getOrDefault(emptyMap())
    }

    private fun translateViaMyMemory(line: String): String? {
        val clean = line.trim()
        if (clean.isBlank() || isMostlyChinese(clean)) return null
        val srcLang = detectRoughLang(clean)
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val req = Request.Builder()
            .url("https://api.mymemory.translated.net/get?q=$encoded&langpair=$srcLang|zh-CN")
            .header("User-Agent", "BiliPure/2.0 (Android)")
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
        const val CURRENT_ALGO_VERSION = 2

        private val indexedMarkerRegex = Regex("""\[\[\s*(\d{1,3})\s*]]""")

        /**
         * Parses indexed translation output (`[[0]] 译文0\n[[1]] 译文1`) back into an exact index map,
         * preventing line-shift misalignment even if the translator drops or merges newlines.
         */
        fun parseIndexedTranslationPayload(payload: String, expectedCount: Int): Map<Int, String> {
            val matches = indexedMarkerRegex.findAll(payload).toList()
            if (matches.isEmpty()) return emptyMap()
            val out = mutableMapOf<Int, String>()
            for (i in matches.indices) {
                val idx = matches[i].groupValues[1].toIntOrNull() ?: continue
                if (idx !in 0 until expectedCount) continue
                val contentStart = matches[i].range.last + 1
                val contentEnd = if (i + 1 < matches.size) matches[i + 1].range.first else payload.length
                val text = payload.substring(contentStart, contentEnd).trim()
                if (text.isNotBlank()) out[idx] = text
            }
            return out
        }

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
