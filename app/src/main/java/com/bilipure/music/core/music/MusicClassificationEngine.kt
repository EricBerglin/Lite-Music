package com.bilipure.music.core.music

import com.bilipure.music.core.util.TitleCleaner
import com.bilipure.music.domain.model.Track
import java.util.Locale
import kotlin.math.roundToInt

enum class MusicZone(val id: String, val label: String) {
    JAPANESE("jp", "日语专区"),
    ENGLISH("en", "英文推荐榜"),
    CHINESE("zh", "华语推荐榜"),
    INSTRUMENTAL("inst", "纯音推荐榜"),
}

/**
 * Rich metadata wrapper around [Track] carrying all Bilibili signals already returned by
 * official toplist, music zone ranking, region feed, and search endpoints (zero extra requests).
 */
data class MusicCandidate(
    val track: Track,
    val rawTitle: String = track.title,
    val cleanedTitle: String = track.cleanTitle.ifBlank { TitleCleaner.clean(track.title).title },
    val realSinger: String = "",
    val uploaderName: String = track.artist,
    val tags: List<String> = emptyList(),
    val description: String = "",
    val tname: String = "",
    val lyricsText: String = "",
    val officialRank: Int = 0,
    val officialHeat: Long = 0L,
    val playCount: Long = track.playCount,
    val likeCount: Long = 0L,
    val favoriteCount: Long = 0L,
    val coinCount: Long = 0L,
    val publishTimeSec: Long = 0L,
    val isOfficialToplist: Boolean = false,
)

data class MusicClassificationResult(
    val zone: MusicZone?,
    val confidence: Int,
    val passedThreshold: Boolean,
    val qualityRejected: Boolean,
    val rejectReason: String = "",
    val realArtist: String = "",
    val evidence: List<String> = emptyList(),
    val scoresByZone: Map<MusicZone, Int> = emptyMap(),
)

/**
 * Centralized thresholds and dynamic-weight configuration for [MusicClassificationEngine].
 * Missing fields are excluded from the denominator rather than fabricated.
 */
object MusicClassificationConfig {
    const val THRESHOLD_CHINESE = 80
    const val THRESHOLD_JAPANESE = 80
    const val THRESHOLD_ENGLISH = 80
    const val THRESHOLD_INSTRUMENTAL = 90

    const val WEIGHT_METADATA_TAGS = 0.30
    const val WEIGHT_LYRICS = 0.25
    const val WEIGHT_TITLE = 0.20
    const val WEIGHT_ARTIST = 0.15
    const val WEIGHT_DESCRIPTION_AUX = 0.10

    const val MIN_SINGLE_DURATION_SEC = 65
    const val MAX_SINGLE_DURATION_SEC = 540
    const val MAX_INSTRUMENTAL_DURATION_SEC = 720
    const val CACHE_MAX_ENTRIES = 4000

    fun thresholdFor(zone: MusicZone): Int = when (zone) {
        MusicZone.CHINESE -> THRESHOLD_CHINESE
        MusicZone.JAPANESE -> THRESHOLD_JAPANESE
        MusicZone.ENGLISH -> THRESHOLD_ENGLISH
        MusicZone.INSTRUMENTAL -> THRESHOLD_INSTRUMENTAL
    }
}

/**
 * Independent local music classification & quality-filtering engine.
 *
 * Key design guarantees:
 * 1. Separates real singer from Bilibili uploader / music-repost channel.
 * 2. Strict low-quality / compilation / loop / tutorial / reaction / clip rejection.
 * 3. Negation-aware instrumental vs vocal detection ("无人声" / "无歌词" are positive instrumental
 *    signals, while "人声" / "翻唱" / "弹唱" / "歌词版" hard-reject Instrumental).
 * 4. Never classifies ZH solely from Chinese video title or EN solely from English title.
 * 5. Dynamic-weight 0–100 confidence score with hard conflict rejection and LRU cache.
 */
class MusicClassificationEngine {

    private val cacheLock = Any()
    private val classificationCache = object : LinkedHashMap<String, MusicClassificationResult>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MusicClassificationResult>?): Boolean {
            return size > MusicClassificationConfig.CACHE_MAX_ENTRIES
        }
    }

    fun clearCache() {
        synchronized(cacheLock) { classificationCache.clear() }
    }

    /**
     * Evaluates whether [candidate] qualifies for [targetZone] with confidence >= zone threshold.
     */
    fun evaluateForZone(candidate: MusicCandidate, targetZone: MusicZone): MusicClassificationResult {
        val cacheKey = "${candidate.track.bvid}:${targetZone.id}:${candidate.tags.size}:${candidate.lyricsText.isNotBlank()}"
        synchronized(cacheLock) {
            classificationCache[cacheKey]?.let { return it }
        }
        val result = computeForZone(candidate, targetZone)
        synchronized(cacheLock) {
            classificationCache[cacheKey] = result
        }
        return result
    }

    /**
     * Classifies [candidate] across all 4 zones and returns the best passing zone (or null if none passes).
     */
    fun classifyBestZone(candidate: MusicCandidate): MusicClassificationResult {
        val realArtist = extractRealArtist(candidate)
        val qualityIssue = checkQualityRejection(candidate, allowLongClassical = true)
        if (qualityIssue != null) {
            return MusicClassificationResult(
                zone = null,
                confidence = 0,
                passedThreshold = false,
                qualityRejected = true,
                rejectReason = qualityIssue,
                realArtist = realArtist,
            )
        }
        val evals = MusicZone.entries.associateWith { evaluateForZone(candidate, it) }
        val scores = evals.mapValues { it.value.confidence }
        val passing = evals.values
            .filter { it.passedThreshold }
            .maxByOrNull { it.confidence }

        if (passing != null) {
            return passing.copy(scoresByZone = scores)
        }
        val best = evals.values.maxByOrNull { it.confidence }
        return MusicClassificationResult(
            zone = null,
            confidence = best?.confidence ?: 0,
            passedThreshold = false,
            qualityRejected = false,
            rejectReason = best?.rejectReason?.ifBlank { "未达到任何分区置信度门槛" } ?: "未达到任何分区置信度门槛",
            realArtist = realArtist,
            evidence = best?.evidence.orEmpty(),
            scoresByZone = scores,
        )
    }

    /**
     * Checks whether a single track passes general quality & single-song rules (used by Daily 24 / AI Mix / Top Fav).
     */
    fun isCleanSingle(candidate: MusicCandidate, allowLongClassical: Boolean = false): Boolean {
        return checkQualityRejection(candidate, allowLongClassical) == null
    }

    fun checkQualityRejection(candidate: MusicCandidate, allowLongClassical: Boolean = false): String? {
        val title = candidate.rawTitle.trim()
        if (title.isBlank()) return "空标题"
        val lowerTitle = title.lowercase(Locale.ROOT)
        val tname = candidate.tname.trim()

        if (tname in EXCLUDED_TNAMES) {
            return "排除的非单曲分区($tname)"
        }

        if (COMPILATION_OR_NOISE_REGEX.containsMatchIn(lowerTitle)) {
            return "合集/循环/解说/教学/非完整单曲"
        }

        if (CLIP_OR_SNIPPET_REGEX.containsMatchIn(lowerTitle)) {
            return "不完整片段/试听"
        }

        val dur = candidate.track.durationSec
        if (dur > 0) {
            val maxDur = if (allowLongClassical && CLASSICAL_LONG_HINT_REGEX.containsMatchIn(lowerTitle)) {
                MusicClassificationConfig.MAX_INSTRUMENTAL_DURATION_SEC
            } else {
                MusicClassificationConfig.MAX_SINGLE_DURATION_SEC
            }
            if (dur < MusicClassificationConfig.MIN_SINGLE_DURATION_SEC) {
                return "时长过短(${dur}s)"
            }
            if (dur > maxDur) {
                return "时长过长(${dur}s)"
            }
        }
        return null
    }

    /**
     * Extracts the real performing singer/artist name rather than a Bilibili music repost uploader.
     */
    fun extractRealArtist(candidate: MusicCandidate): String {
        val official = cleanArtistToken(candidate.realSinger)
        if (official.isNotBlank() && !isGenericUploaderName(official)) {
            return official
        }

        val raw = TitleCleaner.stripHtml(candidate.rawTitle)
        // Check explicit "Artist - Song" or "Artist《Song》" or "Artist「Song」" patterns
        val cleaned = TitleCleaner.clean(raw).title

        // Pattern 1: "Artist《Song》" or "Artist「Song」"
        val bracketMatch = ARTIST_BEFORE_BOOK_REGEX.find(cleaned)
        if (bracketMatch != null) {
            val left = cleanArtistToken(bracketMatch.groupValues[1])
            if (left.length in 1..28 && !isGenericUploaderName(left) && !NOISE_PREFIX_REGEX.containsMatchIn(left)) {
                return left
            }
        }

        // Pattern 2: "A - B" (determine which side is artist via known artist dictionary or shorter side)
        for (sep in listOf(" - ", " – ", " — ", " / ")) {
            if (cleaned.contains(sep)) {
                val parts = cleaned.split(sep, limit = 2).map { cleanArtistToken(it) }
                if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                    val leftKnown = detectKnownArtistZone(parts[0]) != null
                    val rightKnown = detectKnownArtistZone(parts[1]) != null
                    return when {
                        leftKnown && !rightKnown -> parts[0]
                        rightKnown && !leftKnown -> parts[1]
                        parts[0].length <= 24 && !isGenericUploaderName(parts[0]) -> parts[0]
                        else -> parts[1]
                    }
                }
            }
        }

        // Pattern 3: Match known artist directly inside title
        findKnownArtistInText(raw)?.let { return it.first }

        // Fallback to uploader only if not an obvious repost/aggregator channel
        val uploader = cleanArtistToken(candidate.uploaderName)
        return if (uploader.isNotBlank() && !isGenericUploaderName(uploader)) uploader else uploader
    }

    private fun computeForZone(candidate: MusicCandidate, targetZone: MusicZone): MusicClassificationResult {
        val realArtist = extractRealArtist(candidate)
        val allowLong = targetZone == MusicZone.INSTRUMENTAL
        val qualityIssue = checkQualityRejection(candidate, allowLongClassical = allowLong)
        if (qualityIssue != null) {
            return MusicClassificationResult(
                zone = null,
                confidence = 0,
                passedThreshold = false,
                qualityRejected = true,
                rejectReason = qualityIssue,
                realArtist = realArtist,
            )
        }

        return when (targetZone) {
            MusicZone.INSTRUMENTAL -> scoreInstrumental(candidate, realArtist)
            MusicZone.JAPANESE -> scoreJapanese(candidate, realArtist)
            MusicZone.ENGLISH -> scoreEnglish(candidate, realArtist)
            MusicZone.CHINESE -> scoreChinese(candidate, realArtist)
        }
    }

    // ============================================================================================
    // 1. INSTRUMENTAL (Threshold: 90) — Ultra-strict negation-aware vocal exclusion
    // ============================================================================================
    private fun scoreInstrumental(candidate: MusicCandidate, realArtist: String): MusicClassificationResult {
        val title = TitleCleaner.stripHtml(candidate.rawTitle)
        val tagsText = candidate.tags.joinToString(" ")
        val desc = candidate.description
        val tname = candidate.tname
        val lyrics = candidate.lyricsText.trim()
        val evidence = mutableListOf<String>()

        // Strip negated vocal expressions ("无人声", "无歌词", "no vocal", "no lyrics") BEFORE checking vocal conflicts!
        val titleForConflict = stripInstrumentalNegations(title)
        val tagsForConflict = stripInstrumentalNegations(tagsText)
        val descForConflict = stripInstrumentalNegations(desc.take(260))

        // Hard conflict 1: Real vocal lyrics present
        if (lyrics.length >= 24 && !INSTRUMENTAL_LYRICS_PLACEHOLDER_REGEX.containsMatchIn(lyrics)) {
            return rejected(realArtist, "存在人声歌词文本")
        }
        // Hard conflict 2: Explicit vocal/singing/cover/subtitle signals in title or tags
        if (VOCAL_CONFLICT_REGEX.containsMatchIn(titleForConflict)) {
            return rejected(realArtist, "标题含人声/演唱/翻唱/弹唱/歌词冲突信号")
        }
        if (VOCAL_CONFLICT_STRICT_TAG_REGEX.containsMatchIn(tagsForConflict)) {
            return rejected(realArtist, "标签含人声/翻唱/弹唱冲突信号")
        }
        if (tname in VOCAL_ONLY_TNAMES && !STRONG_INSTRUMENTAL_REGEX.containsMatchIn(title)) {
            return rejected(realArtist, "所属分区为人声向($tname)")
        }
        // Hard conflict 3: Known vocal-only pop singer without explicit instrumental/piano-solo tag
        val artistZone = detectKnownArtistZone(realArtist)
        if (artistZone != null && artistZone != MusicZone.INSTRUMENTAL && !STRONG_INSTRUMENTAL_REGEX.containsMatchIn(title)) {
            return rejected(realArtist, "已知流行人声歌手($realArtist)且非纯音改编")
        }

        val hasStrongTitleInst = STRONG_INSTRUMENTAL_REGEX.containsMatchIn(title)
        val hasStrongTagInst = STRONG_INSTRUMENTAL_REGEX.containsMatchIn(tagsText) ||
            tname == "演奏" || tname == "音乐演奏"
        val hasWeakInstOnly = WEAK_INSTRUMENTAL_REGEX.containsMatchIn("$title $tagsText")

        // Never classify as instrumental solely from "钢琴" / "BGM" / "OST" without strong instrumental proof!
        if (!hasStrongTitleInst && !hasStrongTagInst && artistZone != MusicZone.INSTRUMENTAL) {
            return rejected(
                realArtist,
                if (hasWeakInstOnly) "仅含钢琴/BGM/OST弱信号，缺少明确纯音乐/无人声依据" else "缺少纯音乐正向信号",
            )
        }

        // Dynamic weighted scoring (only present dimensions contribute to denominator)
        var weightedSum = 0.0
        var weightTotal = 0.0

        // Dimension A: Official metadata & trusted tags (30%)
        if (candidate.tags.isNotEmpty() || tname.isNotBlank()) {
            val s = when {
                STRONG_INSTRUMENTAL_REGEX.containsMatchIn(tagsText) && (tname == "演奏" || tname == "纯音乐") -> 100.0
                STRONG_INSTRUMENTAL_REGEX.containsMatchIn(tagsText) -> 96.0
                tname == "演奏" && hasStrongTitleInst -> 96.0
                tname == "演奏" -> 90.0
                WEAK_INSTRUMENTAL_REGEX.containsMatchIn(tagsText) && hasStrongTitleInst -> 94.0
                hasStrongTitleInst || artistZone == MusicZone.INSTRUMENTAL -> 92.0
                else -> 65.0
            }
            if (s >= 90.0) evidence += "标签/分区纯音确认"
            weightedSum += s * MusicClassificationConfig.WEIGHT_METADATA_TAGS
            weightTotal += MusicClassificationConfig.WEIGHT_METADATA_TAGS
        }

        // Dimension B: Lyrics info (25%) — only counted if lyrics field explicitly indicates instrumental
        if (lyrics.isNotBlank() && INSTRUMENTAL_LYRICS_PLACEHOLDER_REGEX.containsMatchIn(lyrics)) {
            evidence += "歌词明确标注纯音乐"
            weightedSum += 100.0 * MusicClassificationConfig.WEIGHT_LYRICS
            weightTotal += MusicClassificationConfig.WEIGHT_LYRICS
        }

        // Dimension C: Title semantic analysis (20%)
        run {
            val s = when {
                EXPLICIT_NO_VOCAL_REGEX.containsMatchIn(title) -> 100.0
                STRONG_INSTRUMENTAL_REGEX.containsMatchIn(title) -> 96.0
                hasStrongTagInst && WEAK_INSTRUMENTAL_REGEX.containsMatchIn(title) -> 92.0
                artistZone == MusicZone.INSTRUMENTAL -> 90.0
                else -> 70.0
            }
            if (s >= 92.0) evidence += "标题含明确纯音乐/器乐演奏信号"
            weightedSum += s * MusicClassificationConfig.WEIGHT_TITLE
            weightTotal += MusicClassificationConfig.WEIGHT_TITLE
        }

        // Dimension D: Artist signal (15%)
        if (artistZone == MusicZone.INSTRUMENTAL) {
            evidence += "纯音乐/器乐作曲家($realArtist)"
            weightedSum += 100.0 * MusicClassificationConfig.WEIGHT_ARTIST
            weightTotal += MusicClassificationConfig.WEIGHT_ARTIST
        }

        // Dimension E: Description & auxiliary (10%) — only count decisive conflict or positive confirmation
        // (neutral uploader bios like "喜欢请三连" must not drag a verified instrumental track below 90!)
        if (desc.isNotBlank()) {
            val s: Double? = when {
                VOCAL_CONFLICT_REGEX.containsMatchIn(descForConflict) -> 20.0
                STRONG_INSTRUMENTAL_REGEX.containsMatchIn(desc) || EXPLICIT_NO_VOCAL_REGEX.containsMatchIn(desc) -> 96.0
                else -> null
            }
            if (s != null) {
                weightedSum += s * MusicClassificationConfig.WEIGHT_DESCRIPTION_AUX
                weightTotal += MusicClassificationConfig.WEIGHT_DESCRIPTION_AUX
            }
        }

        val confidence = if (weightTotal > 0.0) (weightedSum / weightTotal).roundToInt().coerceIn(0, 100) else 0
        val passed = confidence >= MusicClassificationConfig.THRESHOLD_INSTRUMENTAL
        return MusicClassificationResult(
            zone = if (passed) MusicZone.INSTRUMENTAL else null,
            confidence = confidence,
            passedThreshold = passed,
            qualityRejected = false,
            rejectReason = if (passed) "" else "纯音乐置信度不足(${confidence}<${MusicClassificationConfig.THRESHOLD_INSTRUMENTAL})",
            realArtist = realArtist,
            evidence = evidence,
        )
    }

    // ============================================================================================
    // 2. JAPANESE (Threshold: 80)
    // ============================================================================================
    private fun scoreJapanese(candidate: MusicCandidate, realArtist: String): MusicClassificationResult {
        val title = TitleCleaner.stripHtml(candidate.rawTitle)
        val tagsText = candidate.tags.joinToString(" ")
        val desc = candidate.description
        val lyrics = candidate.lyricsText.trim()
        val combined = "$title $tagsText"
        val evidence = mutableListOf<String>()

        // Conflict exclusions: Chinese cover / instrumental / off-vocal / Korean / English-only
        if (CHINESE_COVER_REGEX.containsMatchIn(combined)) {
            return rejected(realArtist, "中文翻唱/中文填词版本")
        }
        if (PURE_INST_OR_OFF_VOCAL_REGEX.containsMatchIn(title) || PURE_INST_OR_OFF_VOCAL_REGEX.containsMatchIn(tagsText)) {
            return rejected(realArtist, "纯音乐/纯伴奏")
        }
        if (containsHangul(title) || KOREAN_TAG_REGEX.containsMatchIn(tagsText)) {
            return rejected(realArtist, "韩语歌曲冲突")
        }
        val artistZone = detectKnownArtistZone(realArtist) ?: findKnownArtistInText(title)?.second
        if (artistZone == MusicZone.ENGLISH || artistZone == MusicZone.CHINESE || artistZone == MusicZone.INSTRUMENTAL) {
            return rejected(realArtist, "歌手属于其他分区($artistZone)")
        }
        if (EN_EXPLICIT_TAG_REGEX.containsMatchIn(tagsText) && !JP_TAG_REGEX.containsMatchIn(tagsText) && !containsKana(title)) {
            return rejected(realArtist, "欧美/英文标签冲突")
        }
        if (ZH_EXPLICIT_TAG_REGEX.containsMatchIn(tagsText) && !JP_TAG_REGEX.containsMatchIn(tagsText) && !containsKana(title)) {
            return rejected(realArtist, "华语/国语/粤语标签冲突")
        }

        val hasKanaTitle = containsKana(title)
        val hasKanaLyrics = containsKana(lyrics)
        val hasJpTag = JP_TAG_REGEX.containsMatchIn(tagsText)
        val hasJpTitleHint = JP_TAG_REGEX.containsMatchIn(title)
        val hasJpArtist = artistZone == MusicZone.JAPANESE

        if (!hasKanaTitle && !hasKanaLyrics && !hasJpTag && !hasJpTitleHint && !hasJpArtist) {
            return rejected(realArtist, "缺少日语假名/歌手/标签依据")
        }

        var weightedSum = 0.0
        var weightTotal = 0.0

        // A. Metadata & trusted tags (30%)
        if (candidate.tags.isNotEmpty() || candidate.isOfficialToplist) {
            val s = when {
                hasJpTag -> 96.0
                hasKanaTitle || hasJpArtist -> 84.0
                else -> 55.0
            }
            if (hasJpTag) evidence += "日语/J-POP/动漫标签"
            weightedSum += s * MusicClassificationConfig.WEIGHT_METADATA_TAGS
            weightTotal += MusicClassificationConfig.WEIGHT_METADATA_TAGS
        }

        // B. Lyrics language (25%)
        if (lyrics.length >= 20) {
            val s = when {
                hasKanaLyrics -> 100.0
                containsHangul(lyrics) -> 0.0
                else -> 35.0
            }
            if (hasKanaLyrics) evidence += "歌词含日文假名"
            weightedSum += s * MusicClassificationConfig.WEIGHT_LYRICS
            weightTotal += MusicClassificationConfig.WEIGHT_LYRICS
        }

        // C. Title semantics (20%)
        run {
            val s = when {
                hasKanaTitle -> 98.0
                hasJpTitleHint -> 90.0
                hasJpArtist -> 82.0
                else -> 65.0
            }
            if (hasKanaTitle) evidence += "标题含日文假名"
            else if (hasJpTitleHint) evidence += "标题含日语/J-POP语义"
            weightedSum += s * MusicClassificationConfig.WEIGHT_TITLE
            weightTotal += MusicClassificationConfig.WEIGHT_TITLE
        }

        // D. Singer identity (15%)
        if (hasJpArtist) {
            evidence += "日语歌手($realArtist)"
            weightedSum += 98.0 * MusicClassificationConfig.WEIGHT_ARTIST
            weightTotal += MusicClassificationConfig.WEIGHT_ARTIST
        } else if (containsKana(realArtist)) {
            evidence += "日文名歌手($realArtist)"
            weightedSum += 94.0 * MusicClassificationConfig.WEIGHT_ARTIST
            weightTotal += MusicClassificationConfig.WEIGHT_ARTIST
        }

        // E. Description & aux (10%)
        if (desc.isNotBlank()) {
            val s = when {
                containsKana(desc) || JP_TAG_REGEX.containsMatchIn(desc) -> 92.0
                else -> 74.0
            }
            weightedSum += s * MusicClassificationConfig.WEIGHT_DESCRIPTION_AUX
            weightTotal += MusicClassificationConfig.WEIGHT_DESCRIPTION_AUX
        }

        val confidence = if (weightTotal > 0.0) (weightedSum / weightTotal).roundToInt().coerceIn(0, 100) else 0
        val passed = confidence >= MusicClassificationConfig.THRESHOLD_JAPANESE
        return MusicClassificationResult(
            zone = if (passed) MusicZone.JAPANESE else null,
            confidence = confidence,
            passedThreshold = passed,
            qualityRejected = false,
            rejectReason = if (passed) "" else "日语置信度不足(${confidence}<${MusicClassificationConfig.THRESHOLD_JAPANESE})",
            realArtist = realArtist,
            evidence = evidence,
        )
    }

    // ============================================================================================
    // 3. ENGLISH (Threshold: 80) — NEVER classify solely by English title!
    // ============================================================================================
    private fun scoreEnglish(candidate: MusicCandidate, realArtist: String): MusicClassificationResult {
        val title = TitleCleaner.stripHtml(candidate.rawTitle)
        val tagsText = candidate.tags.joinToString(" ")
        val desc = candidate.description
        val lyrics = candidate.lyricsText.trim()
        val combined = "$title $tagsText"
        val evidence = mutableListOf<String>()

        // Conflict exclusions: instrumental / JP / KR / ZH songs with English titles (e.g. "Lemon", "Idol", "Mojito")
        if (PURE_INST_OR_OFF_VOCAL_REGEX.containsMatchIn(title) || PURE_INST_OR_OFF_VOCAL_REGEX.containsMatchIn(tagsText)) {
            return rejected(realArtist, "纯音乐/纯伴奏")
        }
        if (containsKana(title) || containsKana(lyrics) || JP_TAG_REGEX.containsMatchIn(tagsText) || JP_TAG_REGEX.containsMatchIn(title)) {
            return rejected(realArtist, "日语歌曲冲突")
        }
        if (containsHangul(title) || containsHangul(lyrics) || KOREAN_TAG_REGEX.containsMatchIn(tagsText) || KOREAN_TAG_REGEX.containsMatchIn(title)) {
            return rejected(realArtist, "韩语/K-POP歌曲冲突")
        }
        if (CHINESE_COVER_REGEX.containsMatchIn(combined)) {
            return rejected(realArtist, "中文翻唱版本")
        }
        val artistZone = detectKnownArtistZone(realArtist) ?: findKnownArtistInText(title)?.second
        if (artistZone == MusicZone.JAPANESE || artistZone == MusicZone.CHINESE || artistZone == MusicZone.INSTRUMENTAL) {
            return rejected(realArtist, "歌手属于其他语种($artistZone)")
        }
        if (ZH_EXPLICIT_TAG_REGEX.containsMatchIn(tagsText) && !EN_EXPLICIT_TAG_REGEX.containsMatchIn(tagsText)) {
            return rejected(realArtist, "华语/国语/粤语标签冲突")
        }

        val hasEnArtist = artistZone == MusicZone.ENGLISH
        val hasEnTag = EN_EXPLICIT_TAG_REGEX.containsMatchIn(tagsText)
        val hasEnTitleTag = EN_EXPLICIT_TAG_REGEX.containsMatchIn(title)
        val hasEnLyrics = isPredominantlyEnglishLyrics(lyrics)
        val hasEnglishWordsInTitle = ENGLISH_WORD_REGEX.findAll(candidate.cleanedTitle).count() >= 2

        // STRICT RULE: Forbid classifying as English solely from an English title without artist, EN tag, or EN lyrics!
        if (!hasEnArtist && !hasEnTag && !hasEnTitleTag && !hasEnLyrics) {
            return rejected(realArtist, "仅英文标题不足以判定英文歌，缺少欧美歌手/英文标签/英文歌词依据")
        }

        var weightedSum = 0.0
        var weightTotal = 0.0

        // A. Metadata & trusted tags (30%)
        if (candidate.tags.isNotEmpty() || candidate.isOfficialToplist) {
            val s = when {
                hasEnTag -> 96.0
                hasEnArtist -> 86.0
                else -> 58.0
            }
            if (hasEnTag) evidence += "欧美/英文标签"
            weightedSum += s * MusicClassificationConfig.WEIGHT_METADATA_TAGS
            weightTotal += MusicClassificationConfig.WEIGHT_METADATA_TAGS
        }

        // B. Lyrics language (25%)
        if (lyrics.length >= 24) {
            val s = if (hasEnLyrics) 98.0 else 25.0
            if (hasEnLyrics) evidence += "歌词为英文"
            weightedSum += s * MusicClassificationConfig.WEIGHT_LYRICS
            weightTotal += MusicClassificationConfig.WEIGHT_LYRICS
        }

        // C. Title semantics (20%)
        run {
            val s = when {
                hasEnTitleTag && hasEnglishWordsInTitle -> 94.0
                hasEnTitleTag -> 88.0
                hasEnglishWordsInTitle && (hasEnArtist || hasEnTag) -> 90.0
                hasEnArtist -> 84.0
                else -> 68.0
            }
            if (hasEnTitleTag) evidence += "标题含欧美/英文标识"
            else if (hasEnglishWordsInTitle) evidence += "英文曲名"
            weightedSum += s * MusicClassificationConfig.WEIGHT_TITLE
            weightTotal += MusicClassificationConfig.WEIGHT_TITLE
        }

        // D. Singer identity (15%)
        if (hasEnArtist) {
            evidence += "欧美/英文歌手($realArtist)"
            weightedSum += 98.0 * MusicClassificationConfig.WEIGHT_ARTIST
            weightTotal += MusicClassificationConfig.WEIGHT_ARTIST
        }

        // E. Description & aux (10%)
        if (desc.isNotBlank()) {
            val s = when {
                EN_EXPLICIT_TAG_REGEX.containsMatchIn(desc) -> 92.0
                JP_TAG_REGEX.containsMatchIn(desc) || KOREAN_TAG_REGEX.containsMatchIn(desc) -> 20.0
                else -> 76.0
            }
            weightedSum += s * MusicClassificationConfig.WEIGHT_DESCRIPTION_AUX
            weightTotal += MusicClassificationConfig.WEIGHT_DESCRIPTION_AUX
        }

        val confidence = if (weightTotal > 0.0) (weightedSum / weightTotal).roundToInt().coerceIn(0, 100) else 0
        val passed = confidence >= MusicClassificationConfig.THRESHOLD_ENGLISH
        return MusicClassificationResult(
            zone = if (passed) MusicZone.ENGLISH else null,
            confidence = confidence,
            passedThreshold = passed,
            qualityRejected = false,
            rejectReason = if (passed) "" else "英文置信度不足(${confidence}<${MusicClassificationConfig.THRESHOLD_ENGLISH})",
            realArtist = realArtist,
            evidence = evidence,
        )
    }

    // ============================================================================================
    // 4. CHINESE (Threshold: 80) — NEVER classify solely by Chinese title; block foreign translations!
    // ============================================================================================
    private fun scoreChinese(candidate: MusicCandidate, realArtist: String): MusicClassificationResult {
        val title = TitleCleaner.stripHtml(candidate.rawTitle)
        val tagsText = candidate.tags.joinToString(" ")
        val desc = candidate.description
        val lyrics = candidate.lyricsText.trim()
        val evidence = mutableListOf<String>()

        // Conflict exclusions: instrumental / foreign songs with translated Chinese titles or bilingual subtitles!
        if (PURE_INST_OR_OFF_VOCAL_REGEX.containsMatchIn(title) || PURE_INST_OR_OFF_VOCAL_REGEX.containsMatchIn(tagsText)) {
            return rejected(realArtist, "纯音乐/纯伴奏")
        }
        val isExplicitChineseCover = CHINESE_COVER_REGEX.containsMatchIn("$title $tagsText")
        if (!isExplicitChineseCover) {
            if (FOREIGN_SUBTITLE_OR_TRANSLATION_REGEX.containsMatchIn(title)) {
                return rejected(realArtist, "外语歌曲中字/双语字幕")
            }
            if (containsKana(title) || containsKana(lyrics) || JP_TAG_REGEX.containsMatchIn(tagsText) || JP_TAG_REGEX.containsMatchIn(title)) {
                return rejected(realArtist, "日语歌曲冲突")
            }
            if (containsHangul(title) || containsHangul(lyrics) || KOREAN_TAG_REGEX.containsMatchIn(tagsText) || KOREAN_TAG_REGEX.containsMatchIn(title)) {
                return rejected(realArtist, "韩语歌曲冲突")
            }
            if (EN_EXPLICIT_TAG_REGEX.containsMatchIn(tagsText) || EN_EXPLICIT_TAG_REGEX.containsMatchIn(title)) {
                return rejected(realArtist, "欧美/英文歌曲冲突")
            }
            if (OTHER_FOREIGN_LANG_REGEX.containsMatchIn("$title $tagsText")) {
                return rejected(realArtist, "其他外语歌曲冲突")
            }
        }

        val artistZone = detectKnownArtistZone(realArtist) ?: findKnownArtistInText(title)?.second
        if (!isExplicitChineseCover && (artistZone == MusicZone.JAPANESE || artistZone == MusicZone.ENGLISH || artistZone == MusicZone.INSTRUMENTAL)) {
            return rejected(realArtist, "外语/纯音歌手($realArtist)")
        }

        val hasZhArtist = artistZone == MusicZone.CHINESE
        val hasZhTag = ZH_EXPLICIT_TAG_REGEX.containsMatchIn(tagsText)
        val hasZhTitleTag = ZH_EXPLICIT_TAG_REGEX.containsMatchIn(title) || isExplicitChineseCover
        val hasZhLyrics = isPredominantlyChineseLyrics(lyrics)
        val hasCjkTitle = containsCjk(candidate.cleanedTitle)

        // STRICT RULE: Forbid classifying as Chinese solely from a Chinese video title!
        if (!hasZhArtist && !hasZhTag && !hasZhTitleTag && !hasZhLyrics) {
            return rejected(realArtist, "仅中文标题不足以判定华语歌曲，缺少华语歌手/华语标签/中文歌词依据")
        }

        var weightedSum = 0.0
        var weightTotal = 0.0

        // A. Metadata & trusted tags (30%)
        if (candidate.tags.isNotEmpty() || candidate.isOfficialToplist) {
            val s = when {
                hasZhTag -> 96.0
                hasZhArtist -> 88.0
                else -> 60.0
            }
            if (hasZhTag) evidence += "华语/国语/粤语标签"
            weightedSum += s * MusicClassificationConfig.WEIGHT_METADATA_TAGS
            weightTotal += MusicClassificationConfig.WEIGHT_METADATA_TAGS
        }

        // B. Lyrics language (25%)
        if (lyrics.length >= 20) {
            val s = if (hasZhLyrics) 98.0 else 25.0
            if (hasZhLyrics) evidence += "歌词为中文"
            weightedSum += s * MusicClassificationConfig.WEIGHT_LYRICS
            weightTotal += MusicClassificationConfig.WEIGHT_LYRICS
        }

        // C. Title semantics (20%)
        run {
            val s = when {
                hasZhTitleTag && hasCjkTitle -> 94.0
                hasZhTitleTag -> 88.0
                hasCjkTitle && (hasZhArtist || hasZhTag) -> 90.0
                hasZhArtist -> 84.0
                else -> 66.0
            }
            if (hasZhTitleTag) evidence += "标题含华语/粤语/国语语义"
            else if (hasCjkTitle) evidence += "中文歌名"
            weightedSum += s * MusicClassificationConfig.WEIGHT_TITLE
            weightTotal += MusicClassificationConfig.WEIGHT_TITLE
        }

        // D. Singer identity (15%)
        if (hasZhArtist) {
            evidence += "华语歌手($realArtist)"
            weightedSum += 98.0 * MusicClassificationConfig.WEIGHT_ARTIST
            weightTotal += MusicClassificationConfig.WEIGHT_ARTIST
        }

        // E. Description & aux (10%)
        if (desc.isNotBlank()) {
            val s = when {
                !isExplicitChineseCover && FOREIGN_SUBTITLE_OR_TRANSLATION_REGEX.containsMatchIn(desc) -> 20.0
                ZH_EXPLICIT_TAG_REGEX.containsMatchIn(desc) -> 94.0
                else -> 78.0
            }
            weightedSum += s * MusicClassificationConfig.WEIGHT_DESCRIPTION_AUX
            weightTotal += MusicClassificationConfig.WEIGHT_DESCRIPTION_AUX
        }

        val confidence = if (weightTotal > 0.0) (weightedSum / weightTotal).roundToInt().coerceIn(0, 100) else 0
        val passed = confidence >= MusicClassificationConfig.THRESHOLD_CHINESE
        return MusicClassificationResult(
            zone = if (passed) MusicZone.CHINESE else null,
            confidence = confidence,
            passedThreshold = passed,
            qualityRejected = false,
            rejectReason = if (passed) "" else "华语置信度不足(${confidence}<${MusicClassificationConfig.THRESHOLD_CHINESE})",
            realArtist = realArtist,
            evidence = evidence,
        )
    }

    private fun rejected(realArtist: String, reason: String) = MusicClassificationResult(
        zone = null,
        confidence = 0,
        passedThreshold = false,
        qualityRejected = false,
        rejectReason = reason,
        realArtist = realArtist,
    )

    companion object {
        private val EXCLUDED_TNAMES = setOf(
            "乐评盘点", "音乐教学", "鬼畜调教", "音MAD", "人力VOCALOID", "鬼畜剧场", "搞笑", "日常", "影视剪辑",
        )
        private val VOCAL_ONLY_TNAMES = setOf("翻唱", "VOCALOID·UTAU", "音乐现场")

        private val COMPILATION_OR_NOISE_REGEX = Regex(
            """(盘点|合集|歌单|串烧|精选集|大合集|联唱|playlist|megamix|medley|compilation|30分钟|1小时|一小时|2小时|两小时|循环播放|单曲循环版|1\s*hour|杀疯全网|top\s*\d+|听前奏|猜歌|月度歌单|排行榜解说|乐评|教学|教程|简谱|指法讲解|弹唱教学|钢琴教学|吉他教学|reaction|反应视频|试听反应|剧情剪辑|鬼畜|恶搞|整活|广告|带货|推广|宣传片|预告片|花絮|幕后|开箱|测评|\d{2,3}首)""",
            RegexOption.IGNORE_CASE,
        )

        private val CLIP_OR_SNIPPET_REGEX = Regex(
            """(片段版|高潮版|副歌版|试听版|30秒|15秒|铃声版|彩铃|cut版|片段剪辑|preview\s*ver)""",
            RegexOption.IGNORE_CASE,
        )

        private val CLASSICAL_LONG_HINT_REGEX = Regex(
            """(交响|协奏|奏鸣|古典|钢琴独奏|纯音乐|symphony|concerto|sonata|orchestra|ambient)""",
            RegexOption.IGNORE_CASE,
        )

        // Negation phrases that explicitly mean NO VOCALS — stripped before checking vocal conflicts!
        private val EXPLICIT_NO_VOCAL_REGEX = Regex(
            """(无人声|无歌词|纯伴奏|纯音乐|纯音|纯钢琴|纯吉他|no\s*vocals?|without\s*vocals?|no\s*lyrics?|off\s*vocal|instrumental\s*only)""",
            RegexOption.IGNORE_CASE,
        )

        private val STRONG_INSTRUMENTAL_REGEX = Regex(
            """(纯音乐|纯音|无人声|无歌词|纯钢琴|纯吉他|钢琴独奏|指弹吉他|吉他指弹|交响乐|交响曲|古典音乐|轻音乐|器乐演奏|器乐曲|器乐版|弦乐四重奏|大提琴独奏|小提琴独奏|古筝独奏|笛子独奏|二胡独奏|纯音乐ost|氛围音乐|无歌词电子|instrumental|piano\s*solo|guitar\s*solo|fingerstyle|orchestral|symphony|chamber\s*music|ambient\s*music|lo-?fi\s*beats?)""",
            RegexOption.IGNORE_CASE,
        )

        private val WEAK_INSTRUMENTAL_REGEX = Regex(
            """(钢琴|吉他|小提琴|大提琴|bgm|ost|配乐|原声|piano|guitar|violin|cello)""",
            RegexOption.IGNORE_CASE,
        )

        private val INSTRUMENTAL_LYRICS_PLACEHOLDER_REGEX = Regex(
            """(纯音乐.*请欣赏|此歌曲为没有填词的纯音乐|instrumental)""",
            RegexOption.IGNORE_CASE,
        )

        private val VOCAL_CONFLICT_REGEX = Regex(
            """(人声|演唱|翻唱|合唱|清唱|说唱|弹唱|自弹自唱|钢琴弹唱|吉他弹唱|歌词版|带歌词|动态歌词|中文字幕|中日双语|中英双语|中字|主唱|原唱|填词|作词|歌姬|\bvocals?\b|\blyrics?\b|lyric\s*video|\brap\b|\bsinging\b|\bcover\b|\bfeat\.?\b|\bft\.?\b)""",
            RegexOption.IGNORE_CASE,
        )

        private val VOCAL_CONFLICT_STRICT_TAG_REGEX = Regex(
            """(翻唱|弹唱|人声|演唱|合唱|清唱|说唱|rap|vocal|lyrics?|填词)""",
            RegexOption.IGNORE_CASE,
        )

        private val PURE_INST_OR_OFF_VOCAL_REGEX = Regex(
            """(纯音乐|纯音|无人声|纯伴奏|伴奏版|消音伴奏|off\s*vocal|\binst\.?\b|\binstrumental\b|karaoke\s*ver|钢琴独奏|指弹)""",
            RegexOption.IGNORE_CASE,
        )

        private val CHINESE_COVER_REGEX = Regex(
            """(中文翻唱|国语翻唱|粤语翻唱|中文填词|国语版|中文版|粤语版)""",
            RegexOption.IGNORE_CASE,
        )

        private val JP_TAG_REGEX = Regex(
            """(日语|日文|日歌|j-?pop|日系|日摇|日本音乐|日本歌手|动漫歌曲|动漫op|动漫ed|番剧op|番剧ed|日漫|アニソン|anime\s*op|anime\s*ed|city\s*pop)""",
            RegexOption.IGNORE_CASE,
        )

        private val EN_EXPLICIT_TAG_REGEX = Regex(
            """(英文|英语|英文歌|欧美|欧美流行|欧美摇滚|欧美金曲|欧美音乐|欧美r&b|english\s*song|uk\s*pop|us\s*pop|billboard|grammy|western\s*pop)""",
            RegexOption.IGNORE_CASE,
        )

        private val ZH_EXPLICIT_TAG_REGEX = Regex(
            """(华语|国语|粤语|华语流行|华语经典|华语金曲|华语r&b|华语独立|华语现场|华语男歌手|华语女歌手|港乐|台湾流行|内地流行|古风歌曲|中国风|华语民谣|mandopop|cantopop)""",
            RegexOption.IGNORE_CASE,
        )

        private val KOREAN_TAG_REGEX = Regex(
            """(韩语|韩文|韩国|k-?pop|韩流|韩剧ost)""",
            RegexOption.IGNORE_CASE,
        )

        private val OTHER_FOREIGN_LANG_REGEX = Regex(
            """(泰语|俄语|法语|西班牙语|德语|意大利语|越南语|印地语|拉丁语|spanish|french|russian|thai\s*song)""",
            RegexOption.IGNORE_CASE,
        )

        private val FOREIGN_SUBTITLE_OR_TRANSLATION_REGEX = Regex(
            """(中英字幕|中英双语|中英歌词|中日字幕|中日双语|中日歌词|中韩字幕|中韩双语|中字mv|中文字幕|双语字幕|翻译版|熟肉)""",
            RegexOption.IGNORE_CASE,
        )

        private val ENGLISH_WORD_REGEX = Regex("""\b[A-Za-z]{2,}\b""")
        private val ARTIST_BEFORE_BOOK_REGEX = Regex("""^([^《「]{1,28})\s*[《「]""")
        private val NOISE_PREFIX_REGEX = Regex("""^(官方|高清|无损|4k|hi-?res|mv|live|现场|翻唱|完整版)""", RegexOption.IGNORE_CASE)
        private val GENERIC_UPLOADER_REGEX = Regex(
            """(音乐搬运|搬运工|搬运君|高音质|无损音乐|无损分享|每日推歌|推歌|音乐馆|音乐台|音乐盒|音乐分享|歌词|字幕组|mv合集|精选|歌单|电台|music\s*hub|lyrics\s*channel)""",
            RegexOption.IGNORE_CASE,
        )

        private val KNOWN_JP_ARTISTS: Set<String> = setOf(
            "yoasobi", "米津玄师", "米津玄師", "kenshi yonezu", "aimer", "lisa", "宇多田光", "宇多田ヒカル",
            "radwimps", "official髭男dism", "mrs. green apple", "vaundy", "ado", "king gnu", "藤井风", "藤井風",
            "fujii kaze", "椎名林檎", "中岛美嘉", "中島美嘉", "中岛美雪", "中島みゆき", "初音未来", "初音ミク",
            "ヨルシカ", "yorushika", "zutomayo", "ずっと真夜中でいいのに", "优里", "優里", "yuuri", "creepy nuts",
            "eve", "milet", "几田莉拉", "幾田りら", "ikura", "滨崎步", "浜崎あゆみ", "仓木麻衣", "倉木麻衣",
            "one ok rock", "my first story", "bump of chicken", "back number", "花泽香菜", "花澤香菜",
            "菅田将晖", "菅田将暉", "星野源", "hoshino gen", "美波", "minami", "tuki.", "aimyon", "あいみょん",
            "爱缪", "imase", "natori", "なとり", "reol", "sawano", "泽野弘之", "澤野弘之", "tk from 凛として時雨",
            "sekai no owari", "spitz", "perfume", "babymetal", "uverworld", "spyair", "flow", "man with a mission",
            "asian kung-fu generation", "kana-boon", "supercell", "egoist", "claris", "kalafina", "garnidelia",
            "kessoku band", "结束乐队", "結束バンド", "ano", "atan", "yama", "ryokuoushoku shakai", "绿黄色社会",
            "緑黄色社会", "higedan", "胡子男", "daoko", "sheena ringo", "amazarashi", "majiko", "ayase",
        )

        private val KNOWN_EN_ARTISTS: Set<String> = setOf(
            "taylor swift", "霉霉", "ed sheeran", "黄老板", "adele", "the weeknd", "盆栽", "billie eilish", "碧梨",
            "bruno mars", "火星哥", "justin bieber", "coldplay", "酷玩", "imagine dragons", "梦龙", "maroon 5",
            "魔力红", "alan walker", "avicii", "dua lipa", "ariana grande", "a妹", "lady gaga", "rihanna", "蕾哈娜",
            "eminem", "姆爷", "linkin park", "林肯公园", "onerepublic", "charlie puth", "断眉", "sia", "lana del rey",
            "打雷姐", "post malone", "shawn mendes", "katy perry", "水果姐", "beyonce", "beyoncé", "drake",
            "kanye west", "kendrick lamar", "sabrina carpenter", "olivia rodrigo", "sza", "troye sivan", "戳爷",
            "lauv", "keshi", "jvke", "d4vd", "cigarettes after sex", "arctic monkeys", "radiohead", "queen",
            "michael jackson", "迈克尔杰克逊", "the beatles", "elton john", "john mayer", "sam smith", "lewis capaldi",
            "hozier", "miley cyrus", "doja cat", "harry styles", "zayn", "benson boone", "teddy swims",
            "gracie abrams", "chappell roan", "owl city", "fall out boy", "green day", "nirvana", "oasis",
            "westlife", "backstreet boys", "celine dion", "whitney houston", "mariah carey", "akon", "david guetta",
            "calvin harris", "martin garrix", "the chainsmokers", "烟鬼", "kygo", "marshmello", "zedd", "skrillex",
            "billie", "pink floyd", "metallica", "bon jovi", "guns n' roses", "u2", "muse", "twenty one pilots",
            "panic! at the disco", "paramore", "avril lavigne", "艾薇儿", "britney spears", "selena gomez",
            "camila cabello", "halsey", "lorde", "conan gray", "clairo", "laufey", "frank ocean", "tyler, the creator",
        )

        private val KNOWN_ZH_ARTISTS: Set<String> = setOf(
            "周杰伦", "jay chou", "林俊杰", "jj lin", "陈奕迅", "eason", "邓紫棋", "g.e.m.", "薛之谦", "许嵩",
            "陶喆", "王力宏", "方大同", "孙燕姿", "蔡依林", "张学友", "刘德华", "王菲", "林忆莲", "张国荣",
            "beyond", "五月天", "告五人", "草东没有派对", "万能青年旅店", "落日飞车", "周深", "毛不易", "李荣浩",
            "汪苏泷", "单依纯", "华晨宇", "张杰", "林宥嘉", "田馥甄", "梁静茹", "莫文蔚", "蔡健雅", "徐佳莹",
            "魏如萱", "陈粒", "房东的猫", "赵雷", "朴树", "许巍", "李健", "张碧晨", "袁娅维", "胡彦斌", "张敬轩",
            "杨千嬅", "容祖儿", "谢霆锋", "古巨基", "李克勤", "陈百强", "梅艳芳", "罗大佑", "李宗盛", "伍佰",
            "张震岳", "周兴哲", "韦礼安", "卢广仲", "苏打绿", "吴青峰", "凤凰传奇", "刀郎", "张韶涵", "王心凌",
            "杨丞琳", "潘玮柏", "胡夏", "郁可唯", "张靓颖", "那英", "韩红", "谭维维", "黄霄雲", "黄霄云",
            "回春丹", "新裤子", "痛仰", "刺猬", "逃跑计划", "旅行团", "橘子海", "傻子与白痴", "康姆士", "茄子蛋",
            "陈绮贞", "张悬", "安溥", "范晓萱", "齐秦", "张信哲", "任贤齐", "周华健", "陈慧娴", "谭咏麟",
            "林子祥", "叶倩文", "黄家驹", "陈楚生", "苏醒", "张远", "陆虎", "王栎鑫", "王铮亮", "易烊千玺",
            "王源", "王俊凯", "鹿晗", "张艺兴", "蔡徐坤", "周笔畅", "李宇春", "尚雯婕", "萨顶顶", "霍尊",
            "银临", "河图", "双笙", "洛天依", "颜人中", "队长", "程响", "海来阿木", "王赫野", "于文文",
            "庄心妍", "阿肆", "焦迈奇", "陈鸿宇", "谢春花", "好妹妹", "柳爽", "郭顶", "窦靖童", "裘德",
            "刘柏辛", "万妮达", "法老", "艾热", "gai", "tizzyt", "马思唯", "弹壳", "knowknow", "杨和苏", "王以太",
        )

        private val KNOWN_INSTRUMENTAL_ARTISTS: Set<String> = setOf(
            "久石让", "joe hisaishi", "坂本龙一", "ryuichi sakamoto", "理查德克莱德曼", "richard clayderman",
            "班得瑞", "bandari", "石进", "文武贝", "押尾光太郎", "kotaro oshio", "岸部真明", "masaaki kishibe",
            "郑成河", "sungha jung", "ludovico einaudi", "yiruma", "李闰珉", "max richter", "hans zimmer",
            "汉斯季默", "john williams", "陈致逸", "yu-peng chen", "hoyo-mix", "林海", "马友友", "朗朗", "郎朗",
            "李云迪", "莫扎特", "肖邦", "贝多芬", "巴赫", "德彪西", "柴可夫斯基", "拉赫玛尼诺夫", "vivaldi",
            "chopin", "mozart", "beethoven", "debussy", "tchaikovsky", "dj okawari", "nujabes", "thomas bergersen",
            "two steps from hell", "audiomachine", "secret garden", "神秘园", "kevin kern", "george winston",
        )

        fun stripInstrumentalNegations(text: String): String {
            return EXPLICIT_NO_VOCAL_REGEX.replace(text, " ")
        }

        fun containsKana(text: String): Boolean {
            for (ch in text) {
                if (ch in '\u3040'..'\u309F' || ch in '\u30A0'..'\u30FF') return true
            }
            return false
        }

        fun containsHangul(text: String): Boolean {
            for (ch in text) {
                if (ch in '\uAC00'..'\uD7A3' || ch in '\u1100'..'\u11FF') return true
            }
            return false
        }

        fun containsCjk(text: String): Boolean {
            for (ch in text) {
                if (ch in '\u4E00'..'\u9FFF') return true
            }
            return false
        }

        fun isPredominantlyEnglishLyrics(lyrics: String): Boolean {
            if (lyrics.length < 24) return false
            if (containsKana(lyrics) || containsHangul(lyrics)) return false
            var latin = 0
            var cjk = 0
            for (ch in lyrics) {
                when {
                    ch in 'a'..'z' || ch in 'A'..'Z' -> latin++
                    ch in '\u4E00'..'\u9FFF' -> cjk++
                }
            }
            val total = latin + cjk
            if (total < 16) return false
            return latin.toDouble() / total.toDouble() >= 0.72
        }

        fun isPredominantlyChineseLyrics(lyrics: String): Boolean {
            if (lyrics.length < 20) return false
            if (containsKana(lyrics) || containsHangul(lyrics)) return false
            var latin = 0
            var cjk = 0
            for (ch in lyrics) {
                when {
                    ch in 'a'..'z' || ch in 'A'..'Z' -> latin++
                    ch in '\u4E00'..'\u9FFF' -> cjk++
                }
            }
            val total = latin + cjk
            if (total < 12) return false
            return cjk.toDouble() / total.toDouble() >= 0.65
        }

        fun cleanArtistToken(raw: String): String {
            return raw
                .replace(Regex("""[【\[（(][^】\]）)]*[】\]）)]"""), "")
                .replace(Regex("""\s*(官方|Official|Music|Channel|VEVO|工作室|唱片|音乐)\s*$""", RegexOption.IGNORE_CASE), "")
                .trim(' ', '-', '–', '—', '|', '/', '·', ':')
        }

        fun isGenericUploaderName(name: String): Boolean {
            if (name.isBlank()) return true
            return GENERIC_UPLOADER_REGEX.containsMatchIn(name)
        }

        fun detectKnownArtistZone(artist: String): MusicZone? {
            val lower = artist.trim().lowercase(Locale.ROOT)
            if (lower.length < 2) return null
            if (KNOWN_INSTRUMENTAL_ARTISTS.any { lower == it || lower.contains(it) }) return MusicZone.INSTRUMENTAL
            if (KNOWN_JP_ARTISTS.any { lower == it || lower.contains(it) }) return MusicZone.JAPANESE
            if (KNOWN_EN_ARTISTS.any { lower == it || lower.contains(it) }) return MusicZone.ENGLISH
            if (KNOWN_ZH_ARTISTS.any { lower == it || lower.contains(it) }) return MusicZone.CHINESE
            return null
        }

        fun findKnownArtistInText(text: String): Pair<String, MusicZone>? {
            val lower = text.lowercase(Locale.ROOT)
            for (a in KNOWN_INSTRUMENTAL_ARTISTS) {
                if (lower.contains(a)) return a to MusicZone.INSTRUMENTAL
            }
            for (a in KNOWN_JP_ARTISTS) {
                if (lower.contains(a)) return a to MusicZone.JAPANESE
            }
            for (a in KNOWN_EN_ARTISTS) {
                if (lower.contains(a)) return a to MusicZone.ENGLISH
            }
            for (a in KNOWN_ZH_ARTISTS) {
                if (lower.contains(a)) return a to MusicZone.CHINESE
            }
            return null
        }
    }
}
