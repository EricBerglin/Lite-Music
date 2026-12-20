package com.bilipure.music.core

import com.bilipure.music.core.recommend.ArticlePreviewCache
import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.BiliArticleItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArticlePreviewCacheTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun fallbackRespectsTopicAccountAndLatestFeedback() {
        val cache = ArticlePreviewCache(folder.root)
        val topic = ArticleTopicTab.ALL
        val feedback = ArticleFeedbackProfile(hiddenArticleIds = listOf(2L), mutedKeywords = listOf("mute"),
            dislikedAuthors = listOf("blocked"))
        val first = BiliArticleItem(1, "Good post")
        cache.save(topic, 1, listOf(first, first.copy(id = 2), first.copy(id = 3, summary = "MUTE"),
            first.copy(id = 4, authorName = "Blocked"), first.copy(id = 5, dynamicId = "123")))
        cache.save(topic, 1, emptyList())
        assertEquals(listOf(first), cache.load(topic, 1, feedback))
        assertTrue(cache.load(topic, 0, feedback).isEmpty())
        assertTrue(cache.load(ArticleTopicTab.DAILY, 1, feedback).isEmpty())
        folder.root.listFiles()!!.single().writeText("{")
        assertTrue(cache.load(topic, 1, feedback).isEmpty())
    }
}
