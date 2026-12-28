package com.bilipure.music.core.ai

import com.bilipure.music.domain.model.ArticleTopicTab.*
import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.BiliArticleItem
import org.junit.Assert.*
import org.junit.Test

class ArticleRelevanceTest {
    @Test fun tabs() {
        assertEquals(listOf(ALL, DAILY, DYNAMICS, ACG, GAME, TECH, STUDY, MOVIES, FOOD), ArticleTopicTab.biliAllTabs)
    }
    @Test fun routing() {
        val post = BiliArticleItem(1, "考研英语复习经验分享")
        assertTrue(ArticleRelevance.accepts(STUDY, post))
        assertFalse(ArticleRelevance.accepts(FOOD, post))
        assertFalse(ArticleRelevance.accepts(STUDY, post.copy(title="原神配队攻略")))
        assertTrue(ArticleRelevance.accepts(GAME, post.copy(title="原神配队攻略")))
        assertFalse(ArticleRelevance.accepts(ALL, post.copy(summary="加群领取")))
    }
    @Test fun ranking() {
        val a = BiliArticleItem(1, "手机续航实测对比", viewCount=20000, favoriteCount=500)
        assertTrue(ArticleRelevance.boost(ALL, a) > ArticleRelevance.boost(ALL, a.copy(viewCount=20, favoriteCount=0)))
        assertTrue(ArticleRelevance.boost(ALL, a) > ArticleRelevance.boost(ALL, a.copy(title="震惊！不看后悔",viewCount=2000000)))
    }
}
