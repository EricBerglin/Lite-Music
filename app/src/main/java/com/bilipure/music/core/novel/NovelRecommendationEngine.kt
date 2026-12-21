package com.bilipure.music.core.novel

import kotlin.math.ln

/**
 * Independent Novel Recommendation & Diversity Engine (strictly isolated from Music/Video/Feed data):
 * - Builds user reading taste profile from bookshelf, reading history, reading duration,
 *   completion progress, favorite authors, and active searches.
 * - Target blend: 55% core interest, 20% similar genre, 15% real popularity, 10% discovery.
 * - Excludes shelved books & disliked books from discovery recommendations.
 * - Prevents single-category domination and short-term refresh repetition without ever emptying the page.
 */
class NovelRecommendationEngine {

    data class NovelTasteProfile(
        val categoryWeights: Map<NovelCategory, Double> = emptyMap(),
        val favoriteAuthors: Set<String> = emptySet(),
        val topCategory: NovelCategory? = null,
        val shelvedIds: Set<String> = emptySet(),
        val dislikedIds: Set<String> = emptySet(),
    )

    fun buildTasteProfile(
        shelf: List<NovelShelfBook>,
        history: List<NovelHistoryEntry>,
        searchHistory: List<String>,
        dislikedIds: Set<String>,
    ): NovelTasteProfile {
        val catScores = LinkedHashMap<NovelCategory, Double>()
        val authors = LinkedHashSet<String>()

        for (item in shelf) {
            val weight = 3.0 + (item.progressPercent * 4.0) + (item.totalReadingSeconds / 1800.0).coerceAtMost(5.0)
            catScores[item.book.category] = (catScores[item.book.category] ?: 0.0) + weight
            val normA = NovelDeduplicator.normalizeAuthor(item.book.author)
            if (normA.isNotBlank() && normA != "佚名" && normA != "本地导入") {
                authors += normA
            }
        }
        for (h in history) {
            val weight = 1.5 + (h.progressPercent * 2.5) + (h.totalReadingSeconds / 2400.0).coerceAtMost(3.0)
            catScores[h.book.category] = (catScores[h.book.category] ?: 0.0) + weight
            val normA = NovelDeduplicator.normalizeAuthor(h.book.author)
            if (normA.isNotBlank() && normA != "佚名" && normA != "本地导入") {
                authors += normA
            }
        }
        for (q in searchHistory.take(10)) {
            val inferred = NovelCategory.fromRaw(q)
            if (inferred != NovelCategory.OTHER) {
                catScores[inferred] = (catScores[inferred] ?: 0.0) + 1.2
            }
        }

        val maxScore = catScores.values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
        val normalized = catScores.mapValues { (_, v) -> (v / maxScore).coerceIn(0.0, 1.0) }
        val topCat = normalized.entries.maxByOrNull { it.value }?.key

        return NovelTasteProfile(
            categoryWeights = normalized,
            favoriteAuthors = authors,
            topCategory = topCat,
            shelvedIds = shelf.mapTo(HashSet()) { it.unifiedId },
            dislikedIds = dislikedIds,
        )
    }

    fun recommendDiscovery(
        candidates: List<NovelBook>,
        profile: NovelTasteProfile,
        recentlyExposedIds: Set<String> = emptySet(),
        limit: Int = 18,
    ): List<NovelBook> {
        if (candidates.isEmpty()) return emptyList()
        val deduped = NovelDeduplicator.fuseBooks(candidates)
            .filterNot { it.unifiedId in profile.dislikedIds }

        // Exclude shelved books first; only fall back if filtering would empty the feed
        val unshelved = deduped.filterNot { it.unifiedId in profile.shelvedIds }
        val pool = if (unshelved.size >= 4) unshelved else deduped

        // Score each candidate across core interest (55%), similar genre (20%), real popularity (15%), discovery (10%)
        val scored = pool.map { book ->
            val catScore = profile.categoryWeights[book.category] ?: 0.15
            val authorBonus = if (NovelDeduplicator.normalizeAuthor(book.author) in profile.favoriteAuthors) 0.45 else 0.0
            val coreScore = (catScore + authorBonus).coerceAtMost(1.0) * 55.0

            val similarBonus = if (book.category != profile.topCategory && isRelatedCategory(book.category, profile.topCategory)) 20.0 else 8.0
            val popScore = book.popularityCount?.let { ln(1.0 + it.coerceAtLeast(0L)) * 1.5 }?.coerceAtMost(15.0) ?: 6.0
            val noveltyScore = if (book.unifiedId !in recentlyExposedIds) 10.0 else 1.5
            val coverBonus = if (book.coverUrl.isNotBlank()) 3.0 else 0.0
            book to (coreScore + similarBonus + popScore + noveltyScore + coverBonus)
        }.sortedByDescending { it.second }

        // Enforce category diversity cap (no single category > 45% of output when multiple categories exist)
        val distinctCats = pool.map { it.category }.distinct().size
        val maxPerCat = if (distinctCats >= 3) ((limit * 45) / 100).coerceAtLeast(3) else limit
        val catCounts = HashMap<NovelCategory, Int>()
        val selected = ArrayList<NovelBook>(limit)
        val overflow = ArrayList<NovelBook>()

        for ((book, _) in scored) {
            if (selected.size >= limit) break
            val cur = catCounts[book.category] ?: 0
            if (cur < maxPerCat) {
                selected += book
                catCounts[book.category] = cur + 1
            } else {
                overflow += book
            }
        }
        if (selected.size < limit) {
            selected += overflow.take(limit - selected.size)
        }
        return selected
    }

    private fun isRelatedCategory(cat: NovelCategory, top: NovelCategory?): Boolean {
        if (top == null) return false
        return when (top) {
            NovelCategory.XUANHUAN -> cat in setOf(NovelCategory.WUXIA, NovelCategory.LIGHT_NOVEL, NovelCategory.ACG_FANFIC)
            NovelCategory.WUXIA -> cat in setOf(NovelCategory.XUANHUAN, NovelCategory.HISTORY)
            NovelCategory.HISTORY -> cat in setOf(NovelCategory.WUXIA, NovelCategory.ANCIENT_ROMANCE)
            NovelCategory.ANCIENT_ROMANCE -> cat in setOf(NovelCategory.MODERN_ROMANCE, NovelCategory.HISTORY)
            NovelCategory.LIGHT_NOVEL -> cat in setOf(NovelCategory.ACG_FANFIC, NovelCategory.XUANHUAN)
            NovelCategory.SCIFI -> cat in setOf(NovelCategory.MYSTERY, NovelCategory.GAMING)
            else -> false
        }
    }
}
