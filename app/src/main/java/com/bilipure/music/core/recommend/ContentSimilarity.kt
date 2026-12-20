package com.bilipure.music.core.recommend

import java.util.Locale
import kotlin.math.abs

/**
 * Lightweight pure-Kotlin title normalization, 64-bit character n-gram SimHash, Jaccard similarity,
 * series/episode marker detection, and keyword extraction.
 * Designed to catch duplicate reposts while preserving distinct episodes/chapters of the same series.
 */
object ContentSimilarity {

    data class ContentFingerprint(
        val contentId: String,
        val secondaryId: String = "",
        val normTitle: String,
        val simHash: Long,
        val seriesMarker: String?,
        val authorMid: Long = 0L,
        val durationSec: Int = 0,
        val coverKey: String = "",
    )

    private val decorativePrefixRegex = Regex("""^\s*(?:【[^】]{1,16}】|\[[^\]]{1,16}\]|「[^」]{1,16}」|\([^)]{1,12}\)|（[^）]{1,12}）)\s*""")
    private val nonWordRegex = Regex("""[^\p{L}\p{N}]+""")
    private val multiSpaceRegex = Regex("""\s+""")

    // Detects episode / chapter / part / version identifiers so series episodes are NOT falsely deduped
    private val seriesRegexes = listOf(
        Regex("""第\s*([0-9一二三四五六七八九十百零]+)\s*[集话期章回部卷篇节]"""),
        Regex("""(?i)\b(?:ep|episode|part|pt|vol|ch|chapter|season|s\d+e)\s*\.?\s*(\d{1,4})\b"""),
        Regex("""(?i)\b[pP](\d{1,3})\b"""),
        Regex("""#(\d{1,4})\b"""),
        Regex("""(?i)\bv(\d+(?:\.\d+)?)\b"""),
        Regex("""[(（\[【]\s*(上|中|下|前篇|中篇|后篇|完结篇|番外|续|重制版|重置版|完整版|纯享版)\s*[)）\]】]"""),
        Regex("""\b(上集|中集|下集|前篇|中篇|后篇|完结篇|第一弹|第二弹|第三弹|第四弹|第五弹)\b"""),
    )

    private val stopWords = setOf(
        "视频", "bilibili", "b站", "哔哩哔哩", "分享", "推荐", "合集", "完整", "最新", "真的",
        "什么", "怎么", "为什么", "这个", "那个", "一个", "我们", "你们", "他们", "还是", "但是",
        "因为", "所以", "如果", "可以", "就是", "不是", "已经", "没有", "自己", "大家", "今天",
        "一下", "一起", "居然", "竟然", "原来", "到底", "终于", "实在", "超级", "非常", "如何",
        "the", "and", "for", "with", "this", "that", "from", "your", "have", "what", "how",
    )

    /**
     * Extracts a normalized series/episode marker (e.g. "第3集", "ep02", "p4", "下") if present.
     */
    fun extractSeriesMarker(rawTitle: String): String? {
        if (rawTitle.isBlank()) return null
        val markers = ArrayList<String>(2)
        for (rx in seriesRegexes) {
            rx.find(rawTitle)?.value?.trim()?.lowercase(Locale.ROOT)?.let { m ->
                val clean = m.replace(Regex("""[\s()（）\[\]【】.]"""), "")
                if (clean.isNotBlank() && clean !in markers) markers += clean
            }
        }
        return if (markers.isEmpty()) null else markers.joinToString("|")
    }

    /**
     * Normalizes title for deduplication: strips decorative prefixes, lowercases, removes punctuation
     * and whitespace so visually re-formatted repost titles map to the same canonical text.
     */
    fun normalizeTitle(rawTitle: String): String {
        var s = rawTitle.trim()
        repeat(2) {
            val stripped = decorativePrefixRegex.replaceFirst(s, "")
            if (stripped.length >= 6) s = stripped
        }
        return s.lowercase(Locale.ROOT)
            .replace(nonWordRegex, "")
            .trim()
    }

    /**
     * Normalizes cover URL to a stable path key (strip protocol/CDN host/query parameters).
     */
    fun normalizeCoverKey(coverUrl: String): String {
        val clean = coverUrl.trim().substringBefore('?').substringBefore('@')
        if (clean.isBlank()) return ""
        val afterSlash = clean.substringAfterLast('/')
        return if (afterSlash.length >= 8) afterSlash.lowercase(Locale.ROOT) else ""
    }

    /**
     * Builds character 2-gram & 3-gram feature tokens for SimHash / Jaccard (CJK + Latin friendly).
     */
    fun charNGrams(normTitle: String): Set<String> {
        if (normTitle.length < 2) return if (normTitle.isBlank()) emptySet() else setOf(normTitle)
        val out = LinkedHashSet<String>(normTitle.length * 2)
        for (i in 0 until normTitle.length - 1) {
            out += normTitle.substring(i, i + 2)
        }
        if (normTitle.length >= 4) {
            for (i in 0 until normTitle.length - 2) {
                out += normTitle.substring(i, i + 3)
            }
        }
        return out
    }

    /**
     * Computes a deterministic 64-bit SimHash over character n-grams using FNV-1a 64-bit hashing.
     */
    fun computeSimHash64(normTitle: String): Long {
        if (normTitle.length < 3) return 0L
        val grams = charNGrams(normTitle)
        if (grams.isEmpty()) return 0L
        val bits = IntArray(64)
        for (g in grams) {
            val h = fnv1a64(g)
            for (i in 0 until 64) {
                if (((h ushr i) and 1L) == 1L) bits[i]++ else bits[i]--
            }
        }
        var fp = 0L
        for (i in 0 until 64) {
            if (bits[i] > 0) fp = fp or (1L shl i)
        }
        return fp
    }

    fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    fun bigramJaccard(normA: String, normB: String): Double {
        if (normA.isBlank() || normB.isBlank()) return 0.0
        if (normA == normB) return 1.0
        val setA = bigramsOnly(normA)
        val setB = bigramsOnly(normB)
        if (setA.isEmpty() || setB.isEmpty()) return 0.0
        var intersection = 0
        val smaller = if (setA.size <= setB.size) setA else setB
        val larger = if (setA.size <= setB.size) setB else setA
        for (g in smaller) {
            if (g in larger) intersection++
        }
        val union = setA.size + setB.size - intersection
        return if (union <= 0) 0.0 else intersection.toDouble() / union.toDouble()
    }

    fun fingerprintOf(
        contentId: String,
        title: String,
        secondaryId: String = "",
        authorMid: Long = 0L,
        durationSec: Int = 0,
        coverUrl: String = "",
    ): ContentFingerprint {
        val norm = normalizeTitle(title)
        return ContentFingerprint(
            contentId = contentId,
            secondaryId = secondaryId,
            normTitle = norm,
            simHash = computeSimHash64(norm),
            seriesMarker = extractSeriesMarker(title),
            authorMid = authorMid,
            durationSec = durationSec,
            coverKey = normalizeCoverKey(coverUrl),
        )
    }

    /**
     * Checks whether [candidate] is a near-duplicate or suspected repost of [existing].
     * Explicitly protects different episodes/chapters/versions of the same series!
     */
    fun isNearDuplicate(candidate: ContentFingerprint, existing: ContentFingerprint): Boolean {
        if (candidate.contentId.isNotBlank() && candidate.contentId == existing.contentId) return true
        if (candidate.secondaryId.isNotBlank() && candidate.secondaryId == existing.secondaryId) return true

        // Protect distinct episodes/chapters/versions of the same series!
        if (candidate.seriesMarker != null && existing.seriesMarker != null &&
            candidate.seriesMarker != existing.seriesMarker
        ) {
            return false
        }
        if ((candidate.seriesMarker != null) != (existing.seriesMarker != null)) {
            // One has an explicit episode/version marker while the other doesn't — only block if exact same cover+duration
            if (candidate.coverKey.isNotBlank() && candidate.coverKey == existing.coverKey &&
                candidate.durationSec > 0 && existing.durationSec > 0 &&
                abs(candidate.durationSec - existing.durationSec) <= 3
            ) {
                return true
            }
            return false
        }

        // Exact normalized title match
        if (candidate.normTitle.length >= 6 && candidate.normTitle == existing.normTitle) {
            return true
        }

        // Same cover image + very close video duration (classic repost signal)
        if (candidate.coverKey.isNotBlank() && candidate.coverKey == existing.coverKey) {
            if (candidate.durationSec <= 0 || existing.durationSec <= 0 ||
                abs(candidate.durationSec - existing.durationSec) <= 5
            ) {
                return true
            }
        }

        // Fast 64-bit SimHash gate -> confirm with character bigram Jaccard
        if (candidate.simHash != 0L && existing.simHash != 0L &&
            candidate.normTitle.length >= 10 && existing.normTitle.length >= 10
        ) {
            val dist = hammingDistance(candidate.simHash, existing.simHash)
            if (dist <= RecommendationConfig.SIMHASH_STRICT_HAMMING) {
                val jac = bigramJaccard(candidate.normTitle, existing.normTitle)
                if (jac >= RecommendationConfig.JACCARD_STRICT_DUPLICATE) return true
                // Same author OR nearly identical duration lowers the repost threshold slightly
                val closeDuration = candidate.durationSec > 0 && existing.durationSec > 0 &&
                    abs(candidate.durationSec - existing.durationSec) <= 6
                val sameAuthor = candidate.authorMid > 0L && candidate.authorMid == existing.authorMid
                if ((sameAuthor || closeDuration) && jac >= 0.66) return true
            }
        }
        return false
    }

    /**
     * Returns a soft similarity penalty in `[0.0, 1.0]` when [candidate] is noticeably similar
     * (though not an exact duplicate) to recently seen or already-selected content.
     */
    fun softSimilarityPenalty(candidate: ContentFingerprint, referenceWindow: Collection<ContentFingerprint>): Double {
        if (candidate.normTitle.length < 8 || candidate.simHash == 0L || referenceWindow.isEmpty()) return 0.0
        var maxPenalty = 0.0
        for (ref in referenceWindow) {
            if (ref.simHash == 0L || ref.normTitle.length < 8) continue
            // Don't penalize distinct episodes of a series the user is following
            if (candidate.seriesMarker != null && ref.seriesMarker != null &&
                candidate.seriesMarker != ref.seriesMarker
            ) continue
            val dist = hammingDistance(candidate.simHash, ref.simHash)
            if (dist <= RecommendationConfig.SIMHASH_SOFT_HAMMING) {
                val jac = bigramJaccard(candidate.normTitle, ref.normTitle)
                if (jac >= RecommendationConfig.JACCARD_SOFT_SIMILAR) {
                    val p = ((jac - RecommendationConfig.JACCARD_SOFT_SIMILAR) /
                        (1.0 - RecommendationConfig.JACCARD_SOFT_SIMILAR)).coerceIn(0.0, 1.0)
                    if (p > maxPenalty) maxPenalty = p
                }
            }
        }
        return maxPenalty
    }

    /**
     * Lightweight keyword extractor for local interest profile learning (no external NLP deps).
     * Extracts clean bracketed topic tags, English words, and concise CJK phrases from titles/categories.
     */
    fun extractKeywords(title: String, category: String = "", extraTags: List<String> = emptyList()): List<String> {
        val out = LinkedHashSet<String>()
        if (category.trim().length in 2..12) {
            out += category.trim().lowercase(Locale.ROOT)
        }
        extraTags.forEach { t ->
            val clean = t.trim().lowercase(Locale.ROOT)
            if (clean.length in 2..14 && clean !in stopWords) out += clean
        }

        // 1. Bracketed tags like 【原神】 / [AI教程] / 「初音未来」 are high-precision topic keywords on Bilibili!
        Regex("""[【\[「《]([^】\]」》]{2,12})[】\]」》]""").findAll(title).forEach { m ->
            val tag = m.groupValues[1].trim().lowercase(Locale.ROOT)
            if (tag.length in 2..12 && tag !in stopWords) out += tag
        }

        // 2. Latin / alphanumeric terms (e.g. "deepseek", "miku", "switch", "steam", "elden")
        Regex("""[a-zA-Z][a-zA-Z0-9+#.-]{2,14}""").findAll(title).forEach { m ->
            val w = m.value.lowercase(Locale.ROOT)
            if (w !in stopWords) out += w
        }

        // 3. CJK chunks segmented by punctuation/whitespace -> take compact 2~4 char meaningful stems
        val cleaned = title.replace(Regex("""[【\[「《][^】\]」》]*[】\]」》]"""), " ")
        Regex("""[\u4E00-\u9FFF]{2,8}""").findAll(cleaned).forEach { m ->
            val chunk = m.value
            if (chunk.length in 2..4) {
                if (chunk !in stopWords) out += chunk
            } else if (chunk.length > 4) {
                val head = chunk.substring(0, 2)
                val tail = chunk.substring(chunk.length - 2)
                if (head !in stopWords) out += head
                if (tail !in stopWords) out += tail
            }
        }
        return out.take(10)
    }

    fun durationBucket(durationSec: Int): String = when {
        durationSec <= 0 -> "unknown"
        durationSec < 120 -> "short_2m"
        durationSec < 600 -> "medium_10m"
        durationSec < 1800 -> "long_30m"
        else -> "deep_30m_plus"
    }

    private fun bigramsOnly(s: String): Set<String> {
        if (s.length < 2) return setOf(s)
        val set = HashSet<String>(s.length)
        for (i in 0 until s.length - 1) {
            set += s.substring(i, i + 2)
        }
        return set
    }

    private fun fnv1a64(text: String): Long {
        var hash = -0x340d631b7bdddcdbL // 0xcbf29ce484222325UL
        for (ch in text) {
            hash = hash xor ch.code.toLong()
            hash *= 0x100000001b3L
        }
        return hash
    }
}
