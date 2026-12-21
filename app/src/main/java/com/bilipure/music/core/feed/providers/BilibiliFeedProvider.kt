package com.bilipure.music.core.feed.providers

import com.bilipure.music.core.ai.BiliAiMusicService
import com.bilipure.music.core.feed.FeedDetailResult
import com.bilipure.music.core.feed.FeedFetchRequest
import com.bilipure.music.core.feed.FeedFetchResult
import com.bilipure.music.core.feed.FeedFetchStatus
import com.bilipure.music.core.feed.FeedItem
import com.bilipure.music.core.feed.FeedPlatform
import com.bilipure.music.core.feed.FeedProvider
import com.bilipure.music.core.feed.FeedSourceCapabilities
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.domain.model.ArticleTopicTab

/**
 * Wraps the existing full-featured Bilibili article/dynamics pipeline without altering any Bilibili functionality.
 */
class BilibiliFeedProvider(
    private val aiMusicService: BiliAiMusicService,
    private val biliApi: BiliApiService,
) : FeedProvider {

    override val platform: FeedPlatform = FeedPlatform.BILIBILI
    override val capabilities: FeedSourceCapabilities = FeedItem.BILIBILI_CAPABILITIES

    override suspend fun fetchFeed(request: FeedFetchRequest): FeedFetchResult {
        return try {
            val mappedTopic = when (request.topic) {
                ArticleTopicTab.HOT_LIST -> ArticleTopicTab.ALL
                ArticleTopicTab.QA -> ArticleTopicTab.TECH
                ArticleTopicTab.MUSIC_WORLD -> ArticleTopicTab.ACG
                ArticleTopicTab.AI_FRONTIER -> ArticleTopicTab.TECH
                else -> request.topic
            }
            val result = aiMusicService.curateBiliArticles(
                topic = mappedTopic,
                tasteHints = request.tasteHints,
                page = request.page,
                feedbackProfile = request.feedbackProfile,
                seedDynamicMids = request.seedDynamicMids,
                excludeIds = emptySet(),
                activeFeedIds = emptySet(),
                dynamicOffset = request.cursorToken,
                targetCount = request.targetCount.coerceIn(12, 30),
                isAppend = request.page > 1,
                isBackgroundPrefetch = request.isBackground,
            )
            val now = System.currentTimeMillis()
            val items = result.articles.map { article ->
                FeedItem.fromBilibiliArticle(article, defaultTopic = request.topic, nowMs = now)
            }
            FeedFetchResult(
                platform = FeedPlatform.BILIBILI,
                status = FeedFetchStatus.SUCCESS,
                items = items,
                nextPage = request.page + 1,
                nextCursorToken = result.nextDynamicOffset,
            )
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            val isRateLimited = msg.contains("412") || msg.contains("429") || msg.contains("-352") || msg.contains("-799")
            FeedFetchResult(
                platform = FeedPlatform.BILIBILI,
                status = if (isRateLimited) FeedFetchStatus.RATE_LIMITED else FeedFetchStatus.FAILED,
                retryAfterMs = if (isRateLimited) 180_000L else 0L,
                errorMessage = msg.ifBlank { "B站加载失败" },
            )
        }
    }

    override suspend fun searchOnline(query: String, limit: Int): List<FeedItem> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        return runCatching {
            val res = aiMusicService.aiSearchBiliArticles(
                query = clean,
                page = 1,
                targetCount = limit.coerceIn(8, 25),
            )
            val now = System.currentTimeMillis()
            res.articles.map { article -> FeedItem.fromBilibiliArticle(article, nowMs = now) }
        }.getOrDefault(emptyList())
    }

    override suspend fun fetchDetail(item: FeedItem): FeedDetailResult? {
        val bili = item.biliExtra ?: return null
        return runCatching {
            val detail = biliApi.getArticleDetail(bili)
            FeedDetailResult(
                item = FeedItem.fromBilibiliArticle(detail.item, defaultTopic = item.primaryCategoryTab()),
                blocks = detail.blocks,
                originImages = detail.originImages,
                originalUrl = detail.readUrl,
                isSummaryOnly = false,
            )
        }.getOrNull()
    }
}
