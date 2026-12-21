package com.bilipure.music.core.feed

import com.bilipure.music.core.feed.providers.ExternalFeedHttp
import com.bilipure.music.core.recommend.ContentSimilarity
import java.util.Locale
import kotlin.math.abs

/**
 * 6-Layer Cross-Platform Deduplicator:
 * - L1: Global ID (`platform:type:id`)
 * - L2: Canonical URL (stripped tracking params)
 * - L3: Normalized title (HTML/full-width/spaces/marketing prefixes stripped)
 * - L4: Title + summary Chinese bigram Jaccard + 64-bit SimHash
 * - L5: Cover URL canonical signature (zero extra network downloads)
 * - L6: Event-level dedup (entity + news-event action + 48h window) — keeps highest-quality report while
 *       explicitly preserving independent reviews, deep analyses, and distinct game guides!
 */
class FeedDeduplicator {

    private val marketingPrefixes = listOf(
        Regex("^【[^】]{1,12}】\\s*"),
        Regex("^\\[[^\\]]{1,12}\\]\\s*"),
        Regex("^(重磅|突发|官宣|快讯|热点|速报|独家|最新|刚刚|转载)[:：\\s]+"),
    )

    private val eventActionKeywords = listOf(
        "发布", "上市", "开售", "定档", "公测", "官宣", "发布会", "正式版", "预告",
        "发售", "延期", "跳票", "降价", "涨价", "曝光", "偷跑", "首销", "财报", "收购",
    )

    // Independent analytical / guide angles that should NEVER be collapsed as duplicate news reprints
    private val independentAngleKeywords = listOf(
        "评测", "深度", "体验", "感受", "感想", "解析", "剧情", "攻略", "教程", "配队",
        "圣遗物", "打法", "吐槽", "锐评", "对比", "拆解", "实测", "值不值得", "为什么", "如何评价",
    )

    data class DedupSignature(
        val globalId: String,
        val canonicalUrl: String,
        val normTitle: String,
        val simHash: Long,
        val titleBigrams: Set<String>,
        val coverKey: String,
        val entities: Set<String>,
        val eventActions: Set<String>,
        val isIndependentAngle: Boolean,
        val publishTimeSec: Long,
        val qualityScore: Double,
    )

    fun buildSignature(item: FeedItem, classifier: FeedCategoryClassifier = FeedCategoryClassifier()): DedupSignature {
        val cleanTitle = normalizeFeedTitle(item.title)
        val combinedText = "$cleanTitle ${normalizeFeedTitle(item.summary.take(120))}"
        val lower = item.title.lowercase(Locale.ROOT)
        val entities = classifier.extractEntities(item.title).toSet()
        val actions = eventActionKeywords.filter { lower.contains(it) }.toSet()
        val independent = independentAngleKeywords.any { lower.contains(it) } ||
            item.primaryCategory in setOf("game", "illustration", "music_world")
        return DedupSignature(
            globalId = item.globalId,
            canonicalUrl = ExternalFeedHttp.canonicalizeUrl(item.originalUrl),
            normTitle = cleanTitle,
            simHash = ContentSimilarity.computeSimHash64(combinedText),
            titleBigrams = ContentSimilarity.charNGrams(cleanTitle),
            coverKey = normalizeCoverSignature(item.coverUrl),
            entities = entities,
            eventActions = actions,
            isIndependentAngle = independent,
            publishTimeSec = item.publishTimeSec,
            qualityScore = item.qualityScore,
        )
    }

    /**
     * Deduplicates a candidate batch, keeping the highest-quality representative for every duplicate cluster.
     */
    fun deduplicate(
        items: List<FeedItem>,
        alreadyKept: List<DedupSignature> = emptyList(),
        classifier: FeedCategoryClassifier = FeedCategoryClassifier(),
    ): List<FeedItem> {
        if (items.isEmpty()) return emptyList()
        // Evaluate higher quality items first so duplicate clusters always retain their best piece!
        val sorted = items.sortedByDescending { it.qualityScore * 0.7 + it.popularityScore * 0.3 }
        val keptItems = ArrayList<FeedItem>(sorted.size)
        val keptSigs = ArrayList<DedupSignature>(alreadyKept.size + sorted.size)
        keptSigs.addAll(alreadyKept)

        val seenIds = keptSigs.map { it.globalId }.toHashSet()
        val seenUrls = keptSigs.mapNotNull { it.canonicalUrl.takeIf { u -> u.isNotBlank() } }.toHashSet()
        val seenTitles = keptSigs.mapNotNull { it.normTitle.takeIf { t -> t.length >= 6 } }.toHashSet()

        for (item in sorted) {
            val sig = buildSignature(item, classifier)
            // L1: Global ID
            if (sig.globalId in seenIds) continue
            // L2: Canonical URL
            if (sig.canonicalUrl.isNotBlank() && sig.canonicalUrl in seenUrls) continue
            // L3: Exact normalized title
            if (sig.normTitle.length >= 6 && sig.normTitle in seenTitles) continue
            // L4 + L5 + L6: Semantic/SimHash, Cover signature, Event-level dedup
            val duplicate = keptSigs.any { existing -> isNearOrEventDuplicate(sig, existing) }
            if (duplicate) continue

            seenIds += sig.globalId
            if (sig.canonicalUrl.isNotBlank()) seenUrls += sig.canonicalUrl
            if (sig.normTitle.length >= 6) seenTitles += sig.normTitle
            keptSigs += sig
            keptItems += item
        }
        return keptItems
    }

    fun isNearOrEventDuplicate(a: DedupSignature, b: DedupSignature): Boolean {
        if (a.globalId == b.globalId) return true
        if (a.canonicalUrl.isNotBlank() && a.canonicalUrl == b.canonicalUrl) return true
        if (a.normTitle.length >= 6 && a.normTitle == b.normTitle) return true

        // L4: Title bigram Jaccard + SimHash similarity
        val jaccard = ContentSimilarity.bigramJaccard(a.normTitle, b.normTitle)
        if (jaccard >= 0.62) return true
        val hamming = ContentSimilarity.hammingDistance(a.simHash, b.simHash)
        if (hamming <= 3 && jaccard >= 0.42) return true

        // L5: Identical normalized cover image + moderately similar title
        if (a.coverKey.isNotBlank() && a.coverKey == b.coverKey && jaccard >= 0.32) return true

        // L6: Event-level dedup (cross-platform same news release/launch within 48h)
        // NEVER collapse independent reviews, guides, or analytical opinion pieces!
        if (!a.isIndependentAngle && !b.isIndependentAngle &&
            a.entities.isNotEmpty() && b.entities.isNotEmpty()
        ) {
            val sharedEntities = a.entities.intersect(b.entities)
            val sharedActions = a.eventActions.intersect(b.eventActions)
            val closeInTime = a.publishTimeSec <= 0L || b.publishTimeSec <= 0L ||
                abs(a.publishTimeSec - b.publishTimeSec) <= 48L * 3600L
            if (sharedEntities.isNotEmpty() && sharedActions.isNotEmpty() && closeInTime && jaccard >= 0.22) {
                return true
            }
        }
        return false
    }

    fun normalizeFeedTitle(raw: String): String {
        var s = FeedHtmlSanitizer.stripHtmlToPlainText(raw, maxChars = 160)
        // Full-width to half-width ASCII
        val sb = StringBuilder(s.length)
        for (ch in s) {
            sb.append(
                when {
                    ch == '\u3000' -> ' '
                    ch in '\uFF01'..'\uFF5E' -> (ch.code - 0xFEE0).toChar()
                    else -> ch
                }
            )
        }
        s = sb.toString().trim()
        for (p in marketingPrefixes) {
            s = p.replace(s, "").trim()
        }
        return ContentSimilarity.normalizeTitle(s)
    }

    private fun normalizeCoverSignature(url: String): String {
        val clean = url.trim().substringBefore('?').substringBefore('@').lowercase(Locale.ROOT)
        if (clean.isBlank()) return ""
        val fileName = clean.substringAfterLast('/')
        return if (fileName.length >= 10 && !fileName.startsWith("default")) fileName else ""
    }
}
