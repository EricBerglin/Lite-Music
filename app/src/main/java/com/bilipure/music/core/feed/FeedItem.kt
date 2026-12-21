package com.bilipure.music.core.feed

import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.BiliArticleItem
import kotlinx.serialization.Serializable

/**
 * Unified cross-platform feed item model.
 * - Global ID strictly uses `platform:contentType:originalId` to eliminate ID collisions across platforms.
 * - Metrics unavailable on a given platform remain `null` (NEVER forged as 0 or random).
 * - Preserves full native [BiliArticleItem] payload in [biliExtra] so existing Bilibili interactions remain 100% intact.
 */
@Serializable
data class FeedItem(
    val globalId: String,
    val platform: FeedPlatform,
    val originalId: String,
    val contentType: FeedContentType,
    val authorName: String = "",
    val authorAvatar: String = "",
    val authorId: String = "",
    val title: String,
    val summary: String = "",
    val availableBodyHtml: String = "",
    // Separated full text & provenance metadata (used by Zhihu full-content reading; backward-compatible defaults)
    val fullText: String = "",
    val contentCompleteness: String = "",
    val contentSource: String = "",
    val questionId: String = "",
    val answerId: String = "",
    val articleId: String = "",
    val coverUrl: String = "",
    val imageUrls: List<String> = emptyList(),
    val publishTimeSec: Long = 0L,
    val updatedTimeSec: Long = 0L,
    val originalUrl: String = "",
    // Nullable real metrics (null = unavailable on this platform)
    val viewCount: Long? = null,
    val likeCount: Long? = null,
    val favoriteCount: Long? = null,
    val commentCount: Long? = null,
    val heatRank: Int? = null,
    val ratingScore: Double? = null,
    val ratingCount: Int? = null,
    // Auxiliary structured metadata (e.g., Bangumi air schedule / V2EX node)
    val airInfo: String = "",
    val rawCategory: String = "",
    // 3-tier classification output
    val primaryCategory: String = ArticleTopicTab.ALL.id,
    val secondaryCategory: String = "",
    val tags: List<String> = emptyList(),
    // Ranking & recommendation metadata
    val qualityScore: Double = 70.0,
    val popularityScore: Double = 0.0,
    val personalMatchScore: Double = 0.0,
    val recommendationReason: String = "",
    val ingestedAtMs: Long = 0L,
    val expiresAtMs: Long = 0L,
    val capabilities: FeedSourceCapabilities = FeedSourceCapabilities(),
    val isLocalBookmarked: Boolean = false,
    // Native Bilibili full payload for zero-regression comments/likes/favorites/profile/dynamics
    val biliExtra: BiliArticleItem? = null,
) {
    /**
     * Resolves the card presentation type cleanly based on platform, content type, and real images.
     */
    fun resolveCardLayout(): FeedCardLayoutType {
        if (platform == FeedPlatform.BANGUMI || contentType == FeedContentType.SUBJECT) {
            return FeedCardLayoutType.ANIME_SUBJECT
        }
        if (platform == FeedPlatform.ZHIHU && contentType == FeedContentType.QUESTION) {
            return FeedCardLayoutType.ZHIHU_HOT
        }
        val cleanImages = allDisplayImages()
        if (platform == FeedPlatform.ZHIHU && contentType == FeedContentType.DAILY) {
            return if (cleanImages.isEmpty()) FeedCardLayoutType.TEXT_ONLY else FeedCardLayoutType.LANDSCAPE_NEWS
        }
        if (platform == FeedPlatform.V2EX || platform == FeedPlatform.ZHIHU) {
            return if (cleanImages.isEmpty()) FeedCardLayoutType.TEXT_ONLY else FeedCardLayoutType.LANDSCAPE_NEWS
        }
        if (platform == FeedPlatform.GCORES ||
            platform == FeedPlatform.CHUAPP ||
            platform == FeedPlatform.ITHOME ||
            platform == FeedPlatform.IFANR
        ) {
            return if (cleanImages.isEmpty()) FeedCardLayoutType.TEXT_ONLY else FeedCardLayoutType.LANDSCAPE_NEWS
        }
        if (cleanImages.isEmpty()) {
            return FeedCardLayoutType.TEXT_ONLY
        }
        return FeedCardLayoutType.MULTI_IMAGE
    }

    fun allDisplayImages(): List<String> {
        val raw = buildList {
            if (imageUrls.isNotEmpty()) {
                addAll(imageUrls)
            } else if (coverUrl.isNotBlank()) {
                add(coverUrl)
            }
        }
        return raw.asSequence()
            .map { it.trim() }
            .filter { it.startsWith("http://") || it.startsWith("https://") }
            .distinct()
            .take(9)
            .toList()
    }

    fun primaryCategoryTab(): ArticleTopicTab =
        ArticleTopicTab.entries.firstOrNull { it.id == primaryCategory } ?: ArticleTopicTab.ALL

    fun stableLongKey(): Long {
        if (platform == FeedPlatform.BILIBILI && biliExtra != null) {
            return biliExtra.id
        }
        var h = 1125899906842597L
        for (ch in globalId) {
            h = 31L * h + ch.code.toLong()
        }
        // Keep non-Bilibili keys negative so they can never collide with positive Bilibili cv/dynamic IDs
        val mag = (h and Long.MAX_VALUE).coerceAtLeast(1L)
        return -mag
    }

    companion object {
        fun makeGlobalId(platform: FeedPlatform, contentType: FeedContentType, originalId: String): String {
            val cleanOrig = originalId.trim().ifBlank { "unknown" }
            return "${platform.id}:${contentType.id}:$cleanOrig"
        }

        val BILIBILI_CAPABILITIES = FeedSourceCapabilities(
            supportsFullBody = true,
            supportsComments = true,
            supportsNativeLike = true,
            supportsNativeFavorite = true,
            supportsAuthorProfile = true,
            supportsMultiImage = true,
            supportsOnlineSearch = true,
            supportsPagination = true,
            providesRealHeatMetrics = true,
            requiresApiKey = false,
        )

        fun fromBilibiliArticle(
            article: BiliArticleItem,
            defaultTopic: ArticleTopicTab = ArticleTopicTab.ALL,
            nowMs: Long = System.currentTimeMillis(),
        ): FeedItem {
            val type = if (article.isDynamic) FeedContentType.DYNAMIC else FeedContentType.ARTICLE
            val origId = article.canonicalRecId
            val readUrl = if (article.isDynamic) {
                "https://t.bilibili.com/${article.dynamicId}"
            } else {
                "https://www.bilibili.com/read/cv${article.id}"
            }
            val images = buildList {
                article.imageUrls.forEach { if (it.isNotBlank()) add(it) }
                if (isEmpty() && article.coverUrl.isNotBlank()) add(article.coverUrl)
            }.distinct()
            return FeedItem(
                globalId = makeGlobalId(FeedPlatform.BILIBILI, type, origId),
                platform = FeedPlatform.BILIBILI,
                originalId = origId,
                contentType = type,
                authorName = article.authorName,
                authorAvatar = article.authorAvatar,
                authorId = if (article.authorMid > 0L) article.authorMid.toString() else "",
                title = article.title,
                summary = article.summary,
                availableBodyHtml = article.fullBodyText,
                coverUrl = article.coverUrl.ifBlank { images.firstOrNull().orEmpty() },
                imageUrls = images,
                publishTimeSec = article.publishTimeSec,
                updatedTimeSec = article.publishTimeSec,
                originalUrl = readUrl,
                viewCount = article.viewCount.takeIf { it > 0L },
                likeCount = article.likeCount.takeIf { it >= 0L },
                favoriteCount = article.favoriteCount.takeIf { it > 0L },
                commentCount = article.replyCount.takeIf { it >= 0L },
                rawCategory = article.categoryName,
                primaryCategory = defaultTopic.id,
                tags = article.tags,
                recommendationReason = article.aiReason,
                ingestedAtMs = nowMs,
                expiresAtMs = nowMs + FeedPlatform.BILIBILI.defaultTtlMs,
                capabilities = BILIBILI_CAPABILITIES,
                biliExtra = article,
            )
        }
    }
}
