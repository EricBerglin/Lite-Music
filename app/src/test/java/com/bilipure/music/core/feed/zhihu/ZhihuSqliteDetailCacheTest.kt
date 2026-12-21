package com.bilipure.music.core.feed.zhihu

import org.robolectric.RuntimeEnvironment
import com.bilipure.music.core.feed.FeedContentType
import com.bilipure.music.core.feed.FeedItem
import com.bilipure.music.core.feed.FeedPlatform
import com.bilipure.music.core.feed.SqliteFeedStore
import com.bilipure.music.core.storage.BiliPureDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ZhihuSqliteDetailCacheTest {

    @Test
    fun sqliteDetailCacheAndFeedStore_neverAllowSummaryToOverwriteCachedFullBodyAcrossReopen() {
        val ctx = RuntimeEnvironment.getApplication()
        val db1 = BiliPureDatabase(ctx)
        val detailStore1 = SqliteZhihuDetailCacheStore(db1)
        val feedStore1 = SqliteFeedStore(db1)

        val fullBody = "知乎完整长文内容，包含多个自然段与结论。".repeat(160) + "【FULL_END】"
        val fullDoc = ZhihuDetailDocument(
            cacheKey = "daily:9794779",
            title = "为什么大家都在喝高温杀菌的水",
            summary = "简短摘要",
            fullText = fullBody,
            fullHtml = "<p>$fullBody</p>",
            originalUrl = "https://daily.zhihu.com/story/9794779",
            articleId = "9794779",
            contentType = FeedContentType.DAILY,
            contentCompleteness = ZhihuContentCompleteness.FULL,
            contentSource = ZhihuContentSource.RSSHUB_DAILY,
            fetchedAtMs = 1_000_000L,
            expiresAtMs = 99_000_000L,
        )
        detailStore1.putPreservingRicher(fullDoc)

        // Simulate a subsequent degraded/summary-only update arriving for the same cacheKey
        val degradedSummaryDoc = fullDoc.copy(
            fullText = "",
            fullHtml = "",
            contentCompleteness = ZhihuContentCompleteness.SUMMARY,
            contentSource = ZhihuContentSource.UNKNOWN,
            fetchedAtMs = 2_000_000L,
        )
        val afterMerge = detailStore1.putPreservingRicher(degradedSummaryDoc)
        assertEquals(ZhihuContentCompleteness.FULL, afterMerge.contentCompleteness)
        assertTrue(afterMerge.fullText.endsWith("【FULL_END】"))

        // Also test SqliteFeedStore anti-clobber on multi_feed_items
        val fullFeedItem = FeedItem(
            globalId = "zhihu:daily:9794779",
            platform = FeedPlatform.ZHIHU,
            originalId = "9794779",
            contentType = FeedContentType.DAILY,
            title = "为什么大家都在喝高温杀菌的水",
            summary = "简短摘要",
            availableBodyHtml = "<p>$fullBody</p>",
            fullText = fullBody,
            contentCompleteness = ZhihuContentCompleteness.FULL.id,
            contentSource = ZhihuContentSource.RSSHUB_DAILY.id,
            articleId = "9794779",
            ingestedAtMs = 1_000_000L,
            expiresAtMs = 99_000_000L,
        )
        feedStore1.upsertItems(listOf(fullFeedItem))
        // Overwrite attempt with summary-only FeedItem
        feedStore1.upsertItems(
            listOf(
                fullFeedItem.copy(
                    availableBodyHtml = "",
                    fullText = "",
                    contentCompleteness = ZhihuContentCompleteness.SUMMARY.id,
                )
            )
        )
        db1.close()

        // Reopen real SQLite DB from disk and verify full content survived!
        val db2 = BiliPureDatabase(ctx)
        val detailStore2 = SqliteZhihuDetailCacheStore(db2)
        val feedStore2 = SqliteFeedStore(db2)
        val persistedDetail = detailStore2.get("daily:9794779")
        assertNotNull(persistedDetail)
        assertEquals(ZhihuContentCompleteness.FULL, persistedDetail!!.contentCompleteness)
        assertTrue(persistedDetail.fullText.endsWith("【FULL_END】"))

        val persistedFeed = feedStore2.queryItems(
            platforms = setOf(FeedPlatform.ZHIHU),
            category = null,
            includeExpired = true,
            nowMs = 2_000_000L,
            limit = 10,
        ).firstOrNull { it.globalId == "zhihu:daily:9794779" }
        assertNotNull(persistedFeed)
        assertEquals(ZhihuContentCompleteness.FULL.id, persistedFeed!!.contentCompleteness)
        assertTrue(persistedFeed.fullText.endsWith("【FULL_END】"))
        db2.close()
    }
}
