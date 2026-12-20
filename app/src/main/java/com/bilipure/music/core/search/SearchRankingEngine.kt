package com.bilipure.music.core.search

import com.bilipure.music.core.lyrics.BiliMusicTitleParser
import com.bilipure.music.core.lyrics.LyricsCandidateScorer
import com.bilipure.music.core.music.MusicCandidate
import com.bilipure.music.core.music.MusicQualityFilter
import com.bilipure.music.domain.model.Track
import java.util.Locale
import kotlin.math.ln

/**
 * Pure-Kotlin music search optimizer:
 * 1. Resolves pinyin initials, common typos, and artist/song aliases (e.g. "zjl" -> "周杰伦", "夜驱" -> "夜に駆ける")
 * 2. Scores & re-ranks search results so genuine official complete singles float to the top while
 *    compilations, 1-hour loops, tutorials, reactions, and accompaniment versions sink (unless explicitly requested!)
 * 3. Deduplicates identical songs uploaded by multiple uploaders keeping the highest-quality version.
 */
object SearchRankingEngine {

    private val qualityFilter = MusicQualityFilter()

    private val ALIAS_MAP: Map<String, List<String>> = mapOf(
        "zjl" to listOf("周杰伦"),
        "jay" to listOf("周杰伦"),
        "jaychou" to listOf("周杰伦"),
        "cyx" to listOf("陈奕迅"),
        "eason" to listOf("陈奕迅"),
        "ljj" to listOf("林俊杰"),
        "jj" to listOf("林俊杰"),
        "dzq" to listOf("邓紫棋"),
        "gem" to listOf("邓紫棋"),
        "g.e.m" to listOf("邓紫棋"),
        "wf" to listOf("王菲"),
        "zs" to listOf("周深"),
        "syz" to listOf("孙燕姿"),
        "tz" to listOf("陶喆"),
        "fdt" to listOf("方大同"),
        "xzq" to listOf("薛之谦"),
        "lrh" to listOf("李荣浩"),
        "mby" to listOf("毛不易"),
        "mjxs" to listOf("米津玄師", "米津玄师"),
        "kenshi" to listOf("米津玄師"),
        "ysb" to listOf("YOASOBI"),
        "yoasbi" to listOf("YOASOBI"),
        "ylsk" to listOf("ヨルシカ", "Yorushika"),
        "yorushika" to listOf("ヨルシカ"),
        "ztmy" to listOf("ずっと真夜中でいいのに。"),
        "ts" to listOf("Taylor Swift"),
        "tayler" to listOf("Taylor Swift"),
        "be" to listOf("Billie Eilish"),
        "ldr" to listOf("Lana Del Rey"),
        "js" to listOf("久石让"),
        "sby" to listOf("坂本龙一"),
        "夜驱" to listOf("夜に駆ける YOASOBI"),
        "偶像" to listOf("アイドル YOASOBI"),
        "打上花火" to listOf("打上花火 米津玄師"),
        "起风了" to listOf("起风了 买辣椒也用券"),
    )

    private val explicitNoiseIntentRegex = Regex(
        """合集|歌单|串烧|循环|1小时|教学|教程|reaction|反应|解说|盘点|伴奏|纯音乐|翻唱|cover|live|现场|加速|remix|dj""",
        RegexOption.IGNORE_CASE,
    )

    private val lowValueUploadRegex = Regex(
        """合集|歌单|串烧|连播|循环版?|1小时|一小时|教学|教程|指法|reaction|反应|解说|盘点|排行榜|测评|翻跳|舞蹈|剪辑|鬼畜|搞笑|广告""",
        RegexOption.IGNORE_CASE,
    )

    private val accompanimentRegex = Regex(
        """伴奏|off\s*vocal|karaoke|卡拉OK|消音""",
        RegexOption.IGNORE_CASE,
    )

    private val officialBoostRegex = Regex(
        """official|官方|完整版|mv|hi-?res|无损|原版|录音室|studio""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Expands a user's raw search term if it matches a known pinyin/alias shortcut;
     * returns the canonical query (or the original trimmed query when no alias matches).
     */
    fun expandAliasQuery(rawQuery: String): String {
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) return ""
        val key = trimmed.lowercase(Locale.ROOT).replace(" ", "")
        return ALIAS_MAP[key]?.firstOrNull() ?: trimmed
    }

    /**
     * Generates instant local alias/pinyin suggestions to merge ahead of network autocomplete.
     */
    fun localAliasSuggestions(rawQuery: String): List<String> {
        val trimmed = rawQuery.trim().lowercase(Locale.ROOT).replace(" ", "")
        if (trimmed.isEmpty()) return emptyList()
        val exact = ALIAS_MAP[trimmed].orEmpty()
        val prefix = ALIAS_MAP.entries
            .filter { it.key.startsWith(trimmed) && it.key != trimmed }
            .flatMap { it.value }
        return (exact + prefix).distinct().take(4)
    }

    /**
     * Re-ranks raw Bilibili track search results so high-quality complete singles matching user intent
     * rank above compilations, loops, tutorials, reactions, and low-quality reposts,
     * while deduplicating multiple uploads of the same song.
     */
    fun rankAndDeduplicate(
        rawQuery: String,
        tracks: List<Track>,
    ): List<Track> {
        if (tracks.size <= 1) return tracks
        val expandedQuery = expandAliasQuery(rawQuery)
        val normQuery = LyricsCandidateScorer.normalizeForMatch(expandedQuery)
        val wantsSpecialVersion = explicitNoiseIntentRegex.containsMatchIn(rawQuery)

        data class ScoredTrack(
            val track: Track,
            val canonicalKey: String,
            val score: Double,
        )

        val scored = tracks.mapIndexed { idx, track ->
            val strippedBracketTitle = track.title.replace(Regex("""[【\[][^】\]]{1,14}[】\]]"""), " ").trim()
            val cleanedTrack = track.copy(title = strippedBracketTitle.ifBlank { track.title })
            val parsed = BiliMusicTitleParser.parse(cleanedTrack)
            val cand = MusicCandidate(track = cleanedTrack)
            val id = qualityFilter.identify(cand)
            val titleNorm = LyricsCandidateScorer.normalizeForMatch(parsed.songName.ifBlank { track.cleanTitle.ifBlank { track.title } })
            val artistNorm = LyricsCandidateScorer.normalizeForMatch(parsed.artistName.ifBlank { id.realArtist.ifBlank { track.artist } })
            val combinedNorm = "$titleNorm$artistNorm"
            val dedupKey = if (titleNorm.length >= 2) "$titleNorm::$artistNorm" else id.canonicalSongKey

            // 1. Relevance to query (0..55)
            val titleSim = LyricsCandidateScorer.stringSimilarity(normQuery, titleNorm)
            val artistHit = if (normQuery.isNotBlank() && artistNorm.isNotBlank() &&
                (normQuery.contains(artistNorm) || artistNorm.contains(normQuery))
            ) 1.0 else 0.0
            val combinedSim = LyricsCandidateScorer.stringSimilarity(normQuery, combinedNorm)
            val relevance = maxOf(titleSim, combinedSim * 0.95) * 42.0 + artistHit * 13.0

            // 2. Single-track duration & official quality signals (0..25)
            val durScore = when (track.durationSec) {
                in 100..420 -> 12.0
                in 60..99, in 421..600 -> 6.0
                in 1..59 -> -12.0 // short clip
                else -> if (track.durationSec > 900 && !wantsSpecialVersion) -20.0 else 4.0
            }
            val officialScore = if (officialBoostRegex.containsMatchIn(track.title)) 8.0 else 0.0
            val playScore = (ln(1.0 + track.playCount.coerceAtLeast(1L).toDouble()) / 17.0).coerceIn(0.0, 1.0) * 6.0

            // 3. Noise / non-single penalties (skipped if user explicitly searched for them!)
            var noisePenalty = 0.0
            if (!wantsSpecialVersion) {
                if (lowValueUploadRegex.containsMatchIn(track.title)) noisePenalty += 38.0
                if (accompanimentRegex.containsMatchIn(track.title)) noisePenalty += 28.0
            }

            // Mild preserve of Bilibili's own top-rank ordering as tie-breaker
            val orderTieBreaker = ((tracks.size - idx).toDouble() / tracks.size.toDouble()) * 4.0

            ScoredTrack(
                track = track,
                canonicalKey = dedupKey,
                score = relevance + durScore + officialScore + playScore + orderTieBreaker - noisePenalty,
            )
        }

        // Merge duplicate uploads of the exact same song (bvid + canonicalSongKey), keeping highest-scoring version
        val byBvid = LinkedHashMap<String, ScoredTrack>()
        for (item in scored) {
            val prev = byBvid[item.track.uniqueKey]
            if (prev == null || item.score > prev.score) byBvid[item.track.uniqueKey] = item
        }

        val bestByCanonical = LinkedHashMap<String, ScoredTrack>()
        val secondaryVariants = mutableListOf<ScoredTrack>()
        for (item in byBvid.values.sortedByDescending { it.score }) {
            if (item.canonicalKey.isBlank() || item.canonicalKey !in bestByCanonical) {
                if (item.canonicalKey.isNotBlank()) bestByCanonical[item.canonicalKey] = item
                else secondaryVariants += item
            } else {
                // Keep genuinely distinct versions (e.g. Live vs Studio) further down, drop pure duplicate reposts
                val existing = bestByCanonical.getValue(item.canonicalKey)
                val diffDuration = kotlin.math.abs(existing.track.durationSec - item.track.durationSec)
                if (diffDuration > 25) {
                    secondaryVariants += item.copy(score = item.score - 12.0)
                }
            }
        }

        return (bestByCanonical.values + secondaryVariants)
            .sortedByDescending { it.score }
            .map { it.track }
    }
}

/**
 * Lightweight in-memory reading position memory for long Bilibili articles
 * so returning to a previously opened article restores the exact scroll position.
 */
object ArticleReadingPositionStore {
    private const val MAX_ENTRIES = 100
    private val map = LinkedHashMap<Long, Pair<Int, Int>>(64, 0.75f, true)

    @Synchronized
    fun save(articleId: Long, firstVisibleItemIndex: Int, firstVisibleItemScrollOffset: Int) {
        if (articleId <= 0L) return
        if (firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset < 80) {
            map.remove(articleId)
            return
        }
        map[articleId] = firstVisibleItemIndex to firstVisibleItemScrollOffset
        while (map.size > MAX_ENTRIES) {
            val oldest = map.keys.firstOrNull() ?: break
            map.remove(oldest)
        }
    }

    @Synchronized
    fun get(articleId: Long): Pair<Int, Int>? = if (articleId > 0L) map[articleId] else null
}
