package com.bilipure.music.core.lyrics

import com.bilipure.music.core.music.MusicClassificationEngine
import com.bilipure.music.core.util.TitleCleaner
import com.bilipure.music.domain.model.Track
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Musical version classification used by the lyrics confidence scorer to detect
 * version matches and penalize version conflicts (e.g. Original vs Live/Remix/Speed-Up/Instrumental).
 */
enum class LyricVersionTag(val id: String) {
    ORIGINAL("original"),
    LIVE("live"),
    COVER("cover"),
    REMIX_DJ("remix_dj"),
    SPEED_UP("speed_up"),
    SLOWED("slowed"),
    INSTRUMENTAL("instrumental"),
    REARRANGED("rearranged"),
}

data class ParsedBiliMusicQuery(
    val rawTitle: String,
    val cleanedFullTitle: String,
    val songName: String,
    val artistName: String,
    val pageTitle: String,
    val versionTags: Set<LyricVersionTag>,
    val searchQueries: List<String>,
    val isLikelyInstrumental: Boolean,
)

/**
 * Dedicated Bilibili music title parser that strips platform noise (4K, Hi-Res, MV, dynamic lyrics,
 * bilingual subtitles, emojis, upload numbers, generic uploader names) and extracts structured
 * song name, artist(s), multi-P episode name, and version tags.
 */
object BiliMusicTitleParser {

    private val emojiRegex = Regex("""[\p{So}\p{Cs}]+""")
    private val leadingIndexRegex = Regex("""^\s*(?:P\d{1,3}[.、:\-\s]*|EP\.?\s*\d{1,3}[.、:\-\s]*|No\.?\s*\d{1,3}[.、:\-\s]*|\d{1,3}[.、\s])\s*""", RegexOption.IGNORE_CASE)
    private val atMentionRegex = Regex("""@\S+""")
    private val hashTagRegex = Regex("""#[^#\s]{1,24}#?""")
    private val promoNoiseRegex = Regex(
        """(?i)(?:4K|8K|2K|1080P|60FPS|HDR|Hi-?Res|FLAC|SQ|HQ|HD|无损(?:音质)?|超高音质|高音质|母带|杜比全景声|全景声|3D环绕|完整版|官方\s*MV|官方(?:完整)?版|纯享版|纯净版|动态歌词|滚动歌词|双语字幕|中日双语|中英双语|中文字幕|带歌词|耳机福利|建议戴耳机|戴耳机|单曲循环|车载音乐|Official\s*(?:Music\s*)?(?:Video|Audio|MV|Lyric\s*Video)|\bMV\b|\bPV\b)""",
    )
    private val noiseBracketRegex = Regex(
        """[【\[（(]\s*(?:[^】\]）)]*?(?:MV|PV|4K|8K|2K|1080P|60FPS|HDR|官方|高清|超清|完整版|无损|Hi-?Res|杜比|中字|中日|中英|双语|字幕|歌词|Lyrics?|Official|Music\s*Video|Audio|HD|HQ|动态歌词|纯净版|循环|单曲循环|车载|戴耳机|建议戴耳机|耳机福利|耳机党|3D环绕|全景声)[^】\]）)]*?)\s*[】\]）)]""",
        RegexOption.IGNORE_CASE,
    )
    private val emptyBracketsRegex = Regex("""[【\[（(]\s*[-/|·_]*\s*[】\]）)]""")
    private val bookTitleRegex = Regex("""《([^《》]{1,64})》""")
    private val featSplitRegex = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s+""", RegexOption.IGNORE_CASE)
    private val multiSpaceRegex = Regex("""\s{2,}""")

    private val liveRegex = Regex("""\blive\b|现场|演唱会|音乐节|巡演|不插电|unplugged|first\s*take""", RegexOption.IGNORE_CASE)
    private val coverRegex = Regex("""\bcover\b|翻唱|翻奏|试唱|歌ってみた|自唱""", RegexOption.IGNORE_CASE)
    private val remixDjRegex = Regex("""\bremix\b|\bdj\b|电音版|混音|mashup|bootleg|club\s*mix""", RegexOption.IGNORE_CASE)
    private val speedUpRegex = Regex("""speed\s*up|sped\s*up|加速版|倍速版|nightcore|\b1\.2x\b|\b1\.25x\b|\b1\.5x\b""", RegexOption.IGNORE_CASE)
    private val slowedRegex = Regex("""slowed|reverb|降速版|慢速版|减速版|0\.8x""", RegexOption.IGNORE_CASE)
    private val instrumentalRegex = Regex("""纯音乐|无人声|纯伴奏|伴奏版?|off\s*vocal|instrumental|inst\.?\b|karaoke|卡拉OK|钢琴独奏|piano\s*solo|指弹|吉他独奏""", RegexOption.IGNORE_CASE)
    private val rearrangedRegex = Regex("""改编版?|重新编曲|交响版|弦乐版|八音盒|music\s*box|lofi|lo-fi|8-?bit""", RegexOption.IGNORE_CASE)

    fun detectVersionTags(text: String): Set<LyricVersionTag> {
        val tags = linkedSetOf<LyricVersionTag>()
        if (liveRegex.containsMatchIn(text)) tags += LyricVersionTag.LIVE
        if (coverRegex.containsMatchIn(text)) tags += LyricVersionTag.COVER
        if (remixDjRegex.containsMatchIn(text)) tags += LyricVersionTag.REMIX_DJ
        if (speedUpRegex.containsMatchIn(text)) tags += LyricVersionTag.SPEED_UP
        if (slowedRegex.containsMatchIn(text)) tags += LyricVersionTag.SLOWED
        if (instrumentalRegex.containsMatchIn(text)) tags += LyricVersionTag.INSTRUMENTAL
        if (rearrangedRegex.containsMatchIn(text)) tags += LyricVersionTag.REARRANGED
        if (tags.isEmpty()) tags += LyricVersionTag.ORIGINAL
        return tags
    }

    fun parse(track: Track): ParsedBiliMusicQuery {
        val isMultiPage = track.totalPages > 1 && track.pageTitle.isNotBlank()
        val effectiveRaw = if (isMultiPage) track.pageTitle else track.title
        val versionTags = detectVersionTags("${track.title} ${track.pageTitle}")
        val isLikelyInstrumental = LyricVersionTag.INSTRUMENTAL in versionTags &&
            !Regex("""演唱|人声|翻唱|live|vocal""", RegexOption.IGNORE_CASE).containsMatchIn(effectiveRaw)

        var working = TitleCleaner.stripHtml(effectiveRaw)
        working = noiseBracketRegex.replace(working, " ")
        working = emojiRegex.replace(working, " ")
        working = atMentionRegex.replace(working, " ")
        working = hashTagRegex.replace(working, " ")
        working = leadingIndexRegex.replace(working, "")
        working = promoNoiseRegex.replace(working, " ")
        working = emptyBracketsRegex.replace(working, " ")
        working = multiSpaceRegex.replace(working, " ").trim(' ', '-', '–', '—', '|', '/', '·', ':', '：')

        if (working.length < 2) {
            working = TitleCleaner.stripHtml(effectiveRaw).trim()
        }

        var extractedSong = ""
        var extractedArtist = ""

        // 1. Explicit 《Song Name》 pattern
        val bookMatch = bookTitleRegex.find(working)
        if (bookMatch != null) {
            extractedSong = bookMatch.groupValues[1].trim()
            val outside = working.replace(bookMatch.value, " ")
                .replace(Regex("""[【\[（(][^】\]）)]*[】\]）)]"""), " ")
                .trim(' ', '-', '–', '—', '|', '/', '·', ':', '：')
            if (outside.length in 2..28 && !MusicClassificationEngine.isGenericUploaderName(outside)) {
                extractedArtist = cleanArtistName(outside)
            }
        }

        // 2. "Artist - Song" or "Song - Artist" splitting when not yet extracted
        if (extractedSong.isBlank()) {
            val separators = listOf(" - ", " – ", " — ", " / ", "-", "—")
            for (sep in separators) {
                val idx = working.indexOf(sep)
                if (idx > 0 && idx < working.length - sep.length) {
                    val left = working.substring(0, idx).trim()
                    val right = working.substring(idx + sep.length).trim()
                    if (left.isNotBlank() && right.isNotBlank()) {
                        val (song, artist) = disambiguateSongAndArtist(left, right)
                        extractedSong = song
                        extractedArtist = artist
                        break
                    }
                }
            }
        }

        if (extractedSong.isBlank()) {
            extractedSong = working
        }

        // Strip trailing "feat. XXX" from song name while keeping artist awareness
        val featMatch = featSplitRegex.find(extractedSong)
        if (featMatch != null && featMatch.range.first >= 2) {
            extractedSong = extractedSong.substring(0, featMatch.range.first).trim(' ', '(', '（')
        }

        // Only fall back to uploader name if it is a known real artist (never blind-trust Bilibili uploaders!)
        if (extractedArtist.isBlank() && track.artist.isNotBlank()) {
            val cleanedUploader = cleanArtistName(track.artist)
            if (cleanedUploader.isNotBlank() &&
                !MusicClassificationEngine.isGenericUploaderName(cleanedUploader) &&
                MusicClassificationEngine.detectKnownArtistZone(cleanedUploader) != null
            ) {
                extractedArtist = cleanedUploader
            }
        }

        // Build prioritized, de-duplicated search queries (max 3 to protect external APIs)
        val queries = linkedSetOf<String>()
        if (extractedSong.isNotBlank() && extractedArtist.isNotBlank()) {
            queries += "$extractedSong $extractedArtist"
        }
        if (extractedSong.isNotBlank()) {
            queries += extractedSong
        }
        if (working.isNotBlank() && !working.equals(extractedSong, ignoreCase = true)) {
            queries += working
        }
        val cleanPageTitle = if (isMultiPage) cleanPageName(track.pageTitle) else ""
        if (cleanPageTitle.isNotBlank() && cleanPageTitle !in queries) {
            queries += cleanPageTitle
        }

        return ParsedBiliMusicQuery(
            rawTitle = effectiveRaw,
            cleanedFullTitle = working,
            songName = extractedSong.trim(),
            artistName = extractedArtist.trim(),
            pageTitle = cleanPageTitle,
            versionTags = versionTags,
            searchQueries = queries.take(3),
            isLikelyInstrumental = isLikelyInstrumental,
        )
    }

    private fun disambiguateSongAndArtist(left: String, right: String): Pair<String, String> {
        val leftKnown = MusicClassificationEngine.detectKnownArtistZone(left) != null
        val rightKnown = MusicClassificationEngine.detectKnownArtistZone(right) != null
        return when {
            leftKnown && !rightKnown -> right to cleanArtistName(left)
            rightKnown && !leftKnown -> left to cleanArtistName(right)
            // If right has explicit 《》 or parentheses (e.g. "YOASOBI - 夜に駆ける (Official)"), right is song
            right.contains('《') || right.contains('(') || right.contains('（') -> right to cleanArtistName(left)
            left.contains('《') -> left to cleanArtistName(right)
            // If left is short (<= 10 chars) and right is longer, "Artist - Song" is the standard Bilibili convention
            left.length <= 12 && right.length >= left.length -> right to cleanArtistName(left)
            // Otherwise if right is very short (<= 6 chars) and left is long, likely "Song - Artist"
            right.length <= 6 && left.length > right.length + 4 -> left to cleanArtistName(right)
            else -> right to cleanArtistName(left)
        }
    }

    private fun cleanArtistName(raw: String): String =
        raw.replace(Regex("""[【\[（(][^】\]）)]*[】\]）)]"""), "")
            .replace(Regex("""(官方|音乐|Music|Official|Channel|工作室|唱片|VEVO|Topic)$""", RegexOption.IGNORE_CASE), "")
            .trim(' ', '-', '·', '/', '|', '、')

    private fun cleanPageName(pageTitle: String): String =
        leadingIndexRegex.replace(TitleCleaner.clean(pageTitle).title, "").trim()
}

/**
 * Confidence scoring model (0..100) for ranking lyrics candidates across NetEase, LRCLIB, and Bilibili CC.
 * Base weights:
 * - Song name similarity: 40%
 * - Artist match:         25% (redistributed to title & duration when artist is unknown)
 * - Duration match:       20%
 * - Version match:        10% (with heavy conflict penalty on Original vs Live/Cover/Remix/SpeedUp/Inst)
 * - Completeness/Quality:  5%
 */
object LyricsCandidateScorer {

    const val MIN_AUTO_ACCEPT_SCORE = 52.0

    fun score(
        candidate: LyricSourceOption,
        query: ParsedBiliMusicQuery,
        targetDurationSec: Int,
        lineCountHint: Int = 0,
    ): Double {
        // Bilibili CC subtitles belong natively to the exact video (bvid + cid)
        if (candidate.provider == "bili_cc") {
            return if (query.isLikelyInstrumental) 60.0 else 72.0
        }

        val hasKnownArtist = query.artistName.isNotBlank()
        val wTitle = if (hasKnownArtist) 40.0 else 55.0
        val wArtist = if (hasKnownArtist) 25.0 else 0.0
        val wDuration = if (hasKnownArtist) 20.0 else 28.0
        val wVersion = 10.0
        val wQuality = if (hasKnownArtist) 5.0 else 7.0

        // 1. Song name similarity (0..1)
        val candTitleNorm = normalizeForMatch(candidate.title)
        val songNorm = normalizeForMatch(query.songName)
        val fullNorm = normalizeForMatch(query.cleanedFullTitle)
        val titleSim = max(
            stringSimilarity(candTitleNorm, songNorm),
            stringSimilarity(candTitleNorm, fullNorm) * 0.92,
        )

        // 2. Artist match (0..1)
        val artistSim = if (hasKnownArtist) {
            val candArtistNorm = normalizeForMatch(candidate.artist)
            val queryArtistNorm = normalizeForMatch(query.artistName)
            when {
                candArtistNorm.isBlank() -> 0.15
                candArtistNorm == queryArtistNorm -> 1.0
                candArtistNorm.contains(queryArtistNorm) || queryArtistNorm.contains(candArtistNorm) -> 0.88
                else -> {
                    // Multi-artist collaboration check ("A / B" or "A, B")
                    val candParts = candidate.artist.split('/', ',', '&', '、', '×').map { normalizeForMatch(it) }.filter { it.isNotBlank() }
                    val queryParts = query.artistName.split('/', ',', '&', '、', '×').map { normalizeForMatch(it) }.filter { it.isNotBlank() }
                    if (candParts.any { cp -> queryParts.any { qp -> cp == qp || cp.contains(qp) || qp.contains(cp) } }) {
                        0.85
                    } else {
                        stringSimilarity(candArtistNorm, queryArtistNorm) * 0.5
                    }
                }
            }
        } else 0.0

        // 3. Duration match (0..1)
        val durationSim = if (targetDurationSec > 0 && candidate.durationSec > 0) {
            val diff = abs(targetDurationSec - candidate.durationSec)
            when {
                diff <= 3 -> 1.0
                diff <= 8 -> 0.88
                diff <= 18 -> 0.68
                diff <= 35 -> 0.42
                diff <= 60 -> 0.20
                else -> 0.0
            }
        } else {
            0.50
        }

        // 4. Version match & conflict penalty
        val candVersions = BiliMusicTitleParser.detectVersionTags("${candidate.title} ${candidate.artist}")
        val targetVersions = query.versionTags
        var versionScore = 0.5
        var conflictPenalty = 0.0

        val specialTarget = targetVersions.filter { it != LyricVersionTag.ORIGINAL }.toSet()
        val specialCand = candVersions.filter { it != LyricVersionTag.ORIGINAL }.toSet()

        when {
            specialTarget.isEmpty() && specialCand.isEmpty() -> versionScore = 1.0
            specialTarget.isNotEmpty() && specialTarget.intersect(specialCand).isNotEmpty() -> versionScore = 1.0
            LyricVersionTag.INSTRUMENTAL in specialCand && LyricVersionTag.INSTRUMENTAL !in specialTarget -> {
                versionScore = 0.0
                conflictPenalty = 45.0
            }
            LyricVersionTag.INSTRUMENTAL in specialTarget && LyricVersionTag.INSTRUMENTAL !in specialCand -> {
                versionScore = 0.0
                conflictPenalty = 45.0
            }
            (LyricVersionTag.SPEED_UP in specialCand || LyricVersionTag.SLOWED in specialCand || LyricVersionTag.REMIX_DJ in specialCand) &&
                specialTarget.isEmpty() -> {
                versionScore = 0.0
                conflictPenalty = 32.0
            }
            (LyricVersionTag.LIVE in specialCand || LyricVersionTag.COVER in specialCand) && specialTarget.isEmpty() -> {
                versionScore = 0.2
                conflictPenalty = 18.0
            }
            specialTarget.isNotEmpty() && specialCand.isEmpty() -> {
                // Target is e.g. Live/Cover, candidate is Original — usable lyrics with minor penalty
                versionScore = 0.65
                conflictPenalty = 6.0
            }
        }

        // 5. Completeness & timeline quality (0..1)
        val qualitySim = when {
            candidate.provider == "netease" -> 0.95
            candidate.rawSyncedLrc.isNotBlank() -> 0.90
            lineCountHint >= 8 -> 0.85
            candidate.rawPlainLrc.isNotBlank() -> 0.40
            else -> 0.55
        }

        val rawScore = titleSim * wTitle +
            artistSim * wArtist +
            durationSim * wDuration +
            versionScore * wVersion +
            qualitySim * wQuality -
            conflictPenalty

        // Hard guard: if title similarity is very low (< 0.25), never accept automatically
        val guarded = if (titleSim < 0.25) min(rawScore, 35.0) else rawScore
        return guarded.coerceIn(0.0, 100.0)
    }

    fun normalizeForMatch(text: String): String =
        text.lowercase(Locale.ROOT)
            .replace(Regex("""[【\[（(][^】\]）)]*[】\]）)]"""), " ")
            .replace(Regex("""[^\p{L}\p{Nd}]+"""), "")
            .trim()

    fun stringSimilarity(a: String, b: String): Double {
        if (a.isBlank() || b.isBlank()) return 0.0
        if (a == b) return 1.0
        if (a.contains(b) || b.contains(a)) {
            val ratio = min(a.length, b.length).toDouble() / max(a.length, b.length).toDouble()
            return (0.72 + ratio * 0.25).coerceIn(0.0, 0.98)
        }
        // Character bigram Dice coefficient (fast, great for CJK + English mixed titles)
        val bgA = bigrams(a)
        val bgB = bigrams(b)
        if (bgA.isEmpty() || bgB.isEmpty()) return 0.0
        var overlap = 0
        val countsB = bgB.groupingBy { it }.eachCount().toMutableMap()
        for (g in bgA) {
            val c = countsB[g] ?: 0
            if (c > 0) {
                overlap++
                countsB[g] = c - 1
            }
        }
        return (2.0 * overlap.toDouble() / (bgA.size + bgB.size).toDouble()).coerceIn(0.0, 1.0)
    }

    private fun bigrams(s: String): List<String> {
        if (s.length < 2) return listOf(s)
        return List(s.length - 1) { i -> s.substring(i, i + 2) }
    }
}

/**
 * Unified, O(log N) binary-search timeline mapper shared across all player views
 * (Classic Vinyl, White Vinyl, Pure White Card, Landscape, and Preview).
 */
object LyricsTimeline {

    const val MIN_OFFSET_MS = -60_000L
    const val MAX_OFFSET_MS = 60_000L

    /**
     * Maps raw ExoPlayer playback position to effective lyric timeline position.
     * Supports fixed offset (user manual offset takes precedence over auto offset)
     * and verified linear scale (default 1.0).
     */
    fun mapPlaybackToLyricTimeMs(
        playbackPositionMs: Long,
        offsetMs: Long = 0L,
        timeScale: Double = 1.0,
    ): Long {
        val safeScale = if (timeScale in 0.85..1.18) timeScale else 1.0
        return (playbackPositionMs * safeScale).toLong() + offsetMs
    }

    /**
     * Inverse mapping: given a lyric line's timestamp, returns the ExoPlayer seek position.
     */
    fun mapLyricTimeToPlaybackMs(
        lyricTimeMs: Long,
        offsetMs: Long = 0L,
        timeScale: Double = 1.0,
    ): Long {
        val safeScale = if (timeScale in 0.85..1.18) timeScale else 1.0
        return ((lyricTimeMs - offsetMs) / safeScale).toLong().coerceAtLeast(0L)
    }

    /**
     * Binary search for the active lyric line index at [playbackPositionMs].
     * - Returns -1 if not synced, empty, or before the first lyric starts (never highlights line 0 early!).
     * - Plain text lyrics (isSynced == false) ALWAYS return -1 so they never auto-scroll on fake timestamps.
     */
    fun findActiveIndex(
        lines: List<LyricLine>,
        isSynced: Boolean,
        playbackPositionMs: Long,
        offsetMs: Long = 0L,
        timeScale: Double = 1.0,
    ): Int {
        if (!isSynced || lines.isEmpty()) return -1
        val targetMs = mapPlaybackToLyricTimeMs(playbackPositionMs, offsetMs, timeScale)
        if (targetMs < lines[0].timeMs) return -1

        var low = 0
        var high = lines.lastIndex
        var ans = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= targetMs) {
                ans = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return ans
    }

    /**
     * Computes the exact user offset needed when the user marks [lineIndex] as
     * "currently being sung right now" (当前唱到这一句).
     */
    fun computeCalibrationOffsetMs(
        lines: List<LyricLine>,
        lineIndex: Int,
        currentPlaybackMs: Long,
        timeScale: Double = 1.0,
    ): Long? {
        val line = lines.getOrNull(lineIndex) ?: return null
        if (line.timeMs < 0L) return null
        val safeScale = if (timeScale in 0.85..1.18) timeScale else 1.0
        val rawOffset = line.timeMs - (currentPlaybackMs * safeScale).toLong()
        return rawOffset.coerceIn(MIN_OFFSET_MS, MAX_OFFSET_MS)
    }

    /**
     * Computes dynamic scroll animation duration (160ms..340ms) based on the time gap
     * to the next lyric line so fast rap lines never lag behind and normal ballads glide smoothly.
     */
    fun recommendedScrollDurationMs(lines: List<LyricLine>, activeIndex: Int): Int {
        if (activeIndex !in lines.indices) return 280
        val next = lines.getOrNull(activeIndex + 1) ?: return 300
        val gapMs = (next.timeMs - lines[activeIndex].timeMs).coerceAtLeast(0L)
        return when {
            gapMs < 450L -> 150
            gapMs < 850L -> 210
            gapMs < 1500L -> 260
            else -> 320
        }
    }

    /**
     * Ordered 1-to-1 bilingual translation alignment.
     * - Prefers exact timestamp matches first.
     * - Shrinks tolerance dynamically based on surrounding line spacing (max 450ms instead of 850ms).
     * - Guarantees each translation line is assigned to AT MOST ONE original line (never duplicates!).
     */
    fun alignBilingual(
        mainLines: List<LyricLine>,
        transLines: List<LyricLine>,
    ): List<LyricLine> {
        if (mainLines.isEmpty() || transLines.isEmpty()) return mainLines
        val sortedMain = mainLines.sortedBy { it.timeMs }
        val sortedTrans = transLines.filter { it.text.isNotBlank() }.sortedBy { it.timeMs }
        if (sortedTrans.isEmpty()) return sortedMain

        val usedTrans = BooleanArray(sortedTrans.size)
        var transCursor = 0

        return sortedMain.mapIndexed { idx, line ->
            val prevGap = if (idx > 0) (line.timeMs - sortedMain[idx - 1].timeMs).coerceAtLeast(0L) else 4_000L
            val nextGap = if (idx < sortedMain.lastIndex) (sortedMain[idx + 1].timeMs - line.timeMs).coerceAtLeast(0L) else 4_000L
            val localGap = min(prevGap, nextGap)
            // Dynamic tolerance: tighter for fast lyrics, capped at 450ms
            val maxToleranceMs = min(450L, max(160L, (localGap * 0.42).toLong()))

            while (transCursor < sortedTrans.size && sortedTrans[transCursor].timeMs < line.timeMs - maxToleranceMs) {
                transCursor++
            }

            var bestIdx = -1
            var bestDiff = Long.MAX_VALUE
            var scan = transCursor
            while (scan < sortedTrans.size && sortedTrans[scan].timeMs <= line.timeMs + maxToleranceMs) {
                if (!usedTrans[scan]) {
                    val cand = sortedTrans[scan]
                    val diff = abs(cand.timeMs - line.timeMs)
                    if (!cand.text.equals(line.text, ignoreCase = true) && diff < bestDiff) {
                        bestDiff = diff
                        bestIdx = scan
                    }
                }
                scan++
            }

            if (bestIdx >= 0) {
                usedTrans[bestIdx] = true
                line.copy(translation = sortedTrans[bestIdx].text)
            } else {
                line
            }
        }
    }

    /**
     * Attempts reliable automatic offset calibration by matching >= 3 verified lyric lines
     * against native Bilibili CC subtitle lines of the SAME video.
     * Returns null when anchor evidence is insufficient or inconsistent (NEVER guesses from duration diff!).
     */
    fun tryCalibrateOffsetFromAnchors(
        lyricLines: List<LyricLine>,
        anchorLines: List<LyricLine>,
    ): Long? {
        if (lyricLines.size < 4 || anchorLines.size < 4) return null
        val deltas = mutableListOf<Long>()
        val normAnchors = anchorLines.map { it.timeMs to LyricsCandidateScorer.normalizeForMatch(it.text) }
            .filter { it.second.length >= 3 }

        for (line in lyricLines) {
            val normLine = LyricsCandidateScorer.normalizeForMatch(line.text)
            if (normLine.length < 3) continue
            var bestSim = 0.0
            var bestAnchorTime = -1L
            for ((aTime, aNorm) in normAnchors) {
                val sim = LyricsCandidateScorer.stringSimilarity(normLine, aNorm)
                if (sim > bestSim) {
                    bestSim = sim
                    bestAnchorTime = aTime
                }
            }
            if (bestSim >= 0.72 && bestAnchorTime >= 0L) {
                val delta = line.timeMs - bestAnchorTime
                if (delta in MIN_OFFSET_MS..MAX_OFFSET_MS) {
                    deltas += delta
                }
            }
        }

        if (deltas.size < 3) return null
        val sorted = deltas.sorted()
        val median = sorted[sorted.size / 2]
        // Median Absolute Deviation (MAD) must be tight (<= 600ms) to confirm true constant intro offset
        val mad = sorted.map { abs(it - median) }.sorted()[sorted.size / 2]
        if (mad > 600L) return null
        // Ignore tiny < 250ms noise
        return if (abs(median) >= 250L) median else 0L
    }
}
