package com.bilipure.music.core.feed

import com.bilipure.music.core.feed.zhihu.ZhihuDetailDocument
import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.BiliArticleBlock

enum class FeedFetchStatus {
    SUCCESS,
    NOT_MODIFIED,
    MISSING_API_KEY,
    RATE_LIMITED,
    FAILED,
}

data class FeedFetchRequest(
    val topic: ArticleTopicTab,
    val page: Int = 1,
    val cursorToken: String = "",
    val etag: String = "",
    val lastModified: String = "",
    val targetCount: Int = 24,
    val isBackground: Boolean = false,
    val feedbackProfile: ArticleFeedbackProfile = ArticleFeedbackProfile(),
    val tasteHints: List<String> = emptyList(),
    val seedDynamicMids: List<Long> = emptyList(),
)

data class FeedFetchResult(
    val platform: FeedPlatform,
    val status: FeedFetchStatus,
    val items: List<FeedItem> = emptyList(),
    val etag: String = "",
    val lastModified: String = "",
    val nextPage: Int = 1,
    val nextCursorToken: String = "",
    val retryAfterMs: Long = 0L,
    val errorMessage: String = "",
)

data class FeedDetailResult(
    val item: FeedItem,
    val blocks: List<BiliArticleBlock>,
    val originImages: List<String>,
    val originalUrl: String,
    val isSummaryOnly: Boolean,
    val zhihuDetail: ZhihuDetailDocument? = null,
)

/**
 * Pluggable content source contract. Each platform fails/recovers independently.
 */
interface FeedProvider {
    val platform: FeedPlatform
    val capabilities: FeedSourceCapabilities

    fun isConfigured(): Boolean = !capabilities.requiresApiKey

    suspend fun fetchFeed(request: FeedFetchRequest): FeedFetchResult

    suspend fun searchOnline(query: String, limit: Int = 20): List<FeedItem> = emptyList()

    suspend fun fetchDetail(item: FeedItem): FeedDetailResult? = null
}
