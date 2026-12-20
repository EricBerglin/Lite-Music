package com.bilipure.music.core.music

import com.bilipure.music.core.util.TitleCleaner
import com.bilipure.music.domain.model.Track
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln

enum class MusicVersionType(val id: String) {
    OFFICIAL_STUDIO("studio"),
    LIVE("live"),
    COVER("cover"),
    INSTRUMENTAL("instrumental"),
    REMIX("remix"),
    UNKNOWN("unknown"),
}

data class NormalizedMusicIdentity(
    val bvid: String,
    val canonicalTitle: String,
    val realArtist: String,
    val artistKey: String,
    val canonicalSongKey: String,
    val durationSec: Int,
    val versionType: MusicVersionType,
)

/**
 * Unified music quality filter and multi-layer deduplication engine shared by
 * Heartbeat Mode (P0), Daily 24 (P1), AI Mix (P2), and Top Fav / Zones (P3).
 *
 * Filters compilations, medleys, loops, tutorials, reactions, ads, incomplete clips,
 * and low-quality reposts while preserving user-preferred live/cover/special versions.
 */
class MusicQualityFilter(
    private val classifier: MusicClassificationEngine = MusicClassificationEngine(),
) {

    fun isQualifiedSingle(
        candidate: MusicCandidate,
        allowLongClassical: Boolean = true,
        allowLiveAndCover: Boolean = true,
    ): Boolean {
        if (classifier.checkQualityRejection(candidate, allowLongClassical = allowLongClassical) != null) {
            return false
        }
        val title = candidate.rawTitle.trim()
        if (MISMATCH_OR_LOW_QUALITY_REGEX.containsMatchIn(title)) {
            return false
        }
        if (!allowLiveAndCover) {
            val ver = detectVersionType(candidate)
            if (ver == MusicVersionType.COVER) return false
        }
        return true
    }

    fun identify(candidate: MusicCandidate): NormalizedMusicIdentity {
        val realArtist = classifier.extractRealArtist(candidate)
        val artistKey = HomeMusicRecommendationEngine.normalizeArtistKey(realArtist)
        val cleaned = candidate.cleanedTitle.ifBlank { TitleCleaner.clean(candidate.rawTitle).title }
        val canonicalTitle = normalizeCanonicalTitle(cleaned, realArtist)
        val versionType = detectVersionType(candidate)
        val songKey = if (canonicalTitle.length >= 2) {
            "$canonicalTitle::$artistKey"
        } else {
            candidate.track.bvid
        }
        return NormalizedMusicIdentity(
            bvid = candidate.track.bvid,
            canonicalTitle = canonicalTitle,
            realArtist = realArtist,
            artistKey = artistKey,
            canonicalSongKey = songKey,
            durationSec = candidate.track.durationSec,
            versionType = versionType,
        )
    }

    fun detectVersionType(candidate: MusicCandidate): MusicVersionType {
        val text = "${candidate.rawTitle} ${candidate.tags.joinToString(" ")}"
        return when {
            INSTRUMENTAL_VERSION_REGEX.containsMatchIn(text) -> MusicVersionType.INSTRUMENTAL
            COVER_VERSION_REGEX.containsMatchIn(text) -> MusicVersionType.COVER
            LIVE_VERSION_REGEX.containsMatchIn(text) -> MusicVersionType.LIVE
            REMIX_VERSION_REGEX.containsMatchIn(text) -> MusicVersionType.REMIX
            STUDIO_OR_OFFICIAL_REGEX.containsMatchIn(text) || candidate.isOfficialToplist -> MusicVersionType.OFFICIAL_STUDIO
            else -> MusicVersionType.UNKNOWN
        }
    }

    /**
     * Computes a 0.0..1.0 version & source reliability score favoring:
     * Official Audio/MV > Label/Artist Upload > Studio Full Version > Hi-Res/Dolby > High engagement.
     * Respects [preferredVersions] so users who love Live/Cover versions aren't penalized.
     */
    fun computeQualityAndVersionScore(
        candidate: MusicCandidate,
        preferredVersions: Set<MusicVersionType> = emptySet(),
    ): Double {
        var score = 0.35
        val title = candidate.rawTitle
        val ver = detectVersionType(candidate)

        if (candidate.isOfficialToplist) score += 0.30
        if (STUDIO_OR_OFFICIAL_REGEX.containsMatchIn(title)) score += 0.22
        if (LABEL_OR_OFFICIAL_UPLOADER_REGEX.containsMatchIn(candidate.uploaderName)) score += 0.14
        if (candidate.track.qualityTags.any { it == "Hi-Res" || it == "Dolby" }) score += 0.08
        if (ver == MusicVersionType.OFFICIAL_STUDIO) score += 0.08
        if (ver in preferredVersions) score += 0.12
        if (MusicClassificationEngine.isGenericUploaderName(candidate.uploaderName)) score -= 0.10

        val views = candidate.playCount.coerceAtLeast(1L).toDouble()
        val engagementBoost = if (candidate.favoriteCount > 0L || candidate.likeCount > 0L) {
            val rate = ((candidate.favoriteCount + candidate.likeCount).toDouble() / views).coerceIn(0.0, 0.20) / 0.20
            rate * 0.12
        } else {
            (ln(1.0 + views) / 18.0).coerceIn(0.0, 1.0) * 0.08
        }
        return (score + engagementBoost).coerceIn(0.0, 1.0)
    }

    /**
     * Multi-layer deduplication across BV, canonical song title + real artist, and near-identical duration.
     * When multiple uploaders post the same song, retains the highest-quality version.
     */
    fun deduplicateBestVersions(
        candidates: List<MusicCandidate>,
        preferredVersions: Set<MusicVersionType> = emptySet(),
        keepDistinctVersionsForUserPref: Boolean = false,
    ): List<MusicCandidate> {
        val byBvid = LinkedHashMap<String, MusicCandidate>()
        for (c in candidates) {
            if (c.track.bvid.isBlank()) continue
            val prev = byBvid[c.track.bvid]
            if (prev == null || computeQualityAndVersionScore(c, preferredVersions) > computeQualityAndVersionScore(prev, preferredVersions)) {
                byBvid[c.track.bvid] = c
            }
        }

        val kept = mutableListOf<Pair<MusicCandidate, NormalizedMusicIdentity>>()
        for (c in byBvid.values) {
            val id = identify(c)
            val existingIdx = kept.indexOfFirst { (_, prevId) ->
                isSameSongDuplicate(id, prevId, keepDistinctVersionsForUserPref)
            }
            if (existingIdx < 0) {
                kept += c to id
            } else {
                val (prevCand, _) = kept[existingIdx]
                if (computeQualityAndVersionScore(c, preferredVersions) > computeQualityAndVersionScore(prevCand, preferredVersions)) {
                    kept[existingIdx] = c to id
                }
            }
        }
        return kept.map { it.first }
    }

    fun isSameSongDuplicate(
        a: NormalizedMusicIdentity,
        b: NormalizedMusicIdentity,
        keepDistinctVersions: Boolean = false,
    ): Boolean {
        if (a.bvid == b.bvid) return true
        if (a.canonicalTitle.length < 2 || b.canonicalTitle.length < 2) return false
        if (a.canonicalTitle != b.canonicalTitle) return false

        // Same title + same artist (or one artist unknown/generic)
        val sameArtist = a.artistKey.isNotBlank() && b.artistKey.isNotBlank() && a.artistKey == b.artistKey
        val oneArtistMissing = a.artistKey.isBlank() || b.artistKey.isBlank()
        val closeDuration = a.durationSec <= 0 || b.durationSec <= 0 || abs(a.durationSec - b.durationSec) <= 22

        if (!sameArtist && !(oneArtistMissing && closeDuration)) return false
        if (keepDistinctVersions && a.versionType != b.versionType &&
            a.versionType != MusicVersionType.UNKNOWN && b.versionType != MusicVersionType.UNKNOWN
        ) {
            return false
        }
        return true
    }

    fun canonicalKeyForTrack(track: Track): String = identify(MusicCandidate(track = track)).canonicalSongKey

    companion object {
        private val MISMATCH_OR_LOW_QUALITY_REGEX = Regex(
            """(鬼畜|恶搞|ai翻唱|ai翻配|ai孙燕姿|ai周杰伦|鬼畜全明星|空耳|洗脑循环|电音鬼畜|降调慢放|0\.8x|1\.25x|sped\s*up|slowed\s*\+\s*reverb|bass\s*boosted|试音碟|音响测试|营销号)""",
            RegexOption.IGNORE_CASE,
        )
        private val STUDIO_OR_OFFICIAL_REGEX = Regex(
            """(official\s*(music\s*video|mv|audio|lyric)|官方mv|官方音源|唱片公司|正版音源|录音室|studio\s*ver|vevo|hi-?res|无损母带|flac)""",
            RegexOption.IGNORE_CASE,
        )
        private val LABEL_OR_OFFICIAL_UPLOADER_REGEX = Regex(
            """(索尼音乐|环球音乐|华纳音乐|滚石唱片|杰威尔|相信音乐|福茂唱片|太合麦田|摩登天空|avex|sony\s*music|universal\s*music|warner\s*music|vevo|official)""",
            RegexOption.IGNORE_CASE,
        )
        private val LIVE_VERSION_REGEX = Regex("""(\blive\b|现场|演唱会|音乐节|声生不息|歌手\d{4}|蒙面唱将|the\s*first\s*take)""", RegexOption.IGNORE_CASE)
        private val COVER_VERSION_REGEX = Regex("""(翻唱|\bcover\b|弹唱|合唱版)""", RegexOption.IGNORE_CASE)
        private val INSTRUMENTAL_VERSION_REGEX = Regex("""(纯音乐|纯音|无人声|纯伴奏|off\s*vocal|instrumental|钢琴独奏|指弹)""", RegexOption.IGNORE_CASE)
        private val REMIX_VERSION_REGEX = Regex("""(\bremix\b|dj版|电音版|重混)""", RegexOption.IGNORE_CASE)

        fun normalizeCanonicalTitle(cleanedTitle: String, realArtist: String): String {
            var t = cleanedTitle
                .replace(Regex("""[【\[（(《「『][^】\]）)》」』]*[】\]）)》」』]"""), " ")
                .replace(Regex("""(官方mv|官方音源|完整版|无损|高音质|纯享版|live|现场版|翻唱|cover|official\s*mv|official\s*audio)""", RegexOption.IGNORE_CASE), " ")
            if (realArtist.length >= 2) {
                t = t.replace(realArtist, " ", ignoreCase = true)
            }
            return t.lowercase(Locale.ROOT).replace(Regex("""[^\p{L}\p{N}]"""), "")
        }
    }
}
