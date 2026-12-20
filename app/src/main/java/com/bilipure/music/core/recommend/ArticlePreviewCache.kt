package com.bilipure.music.core.recommend

import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.BiliArticleItem
import java.io.File
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** One public preview page per topic. Never cache space dynamics or search results. */
internal class ArticlePreviewCache(private val dir: File) {
    private val json = Json { ignoreUnknownKeys = true }
    private fun file(topic: ArticleTopicTab, user: Long) = File(dir, "column_${user}_${topic.name}.json")

    @Synchronized
    fun save(topic: ArticleTopicTab, user: Long, items: List<BiliArticleItem>) {
        val page = items.filterNot { it.isDynamic }.take(15)
        if (page.isEmpty() || topic == ArticleTopicTab.DYNAMICS) return
        runCatching {
            val dest = file(topic, user)
            val temp = File(dir, dest.name + ".tmp")
            temp.writeText(json.encodeToString(page))
            temp.renameTo(dest)
        }
    }

    @Synchronized
    fun load(topic: ArticleTopicTab, user: Long, feedback: ArticleFeedbackProfile): List<BiliArticleItem> {
        val src = file(topic, user)
        if (!src.isFile || System.currentTimeMillis() - src.lastModified() !in 0L..86_400_000L) return emptyList()
        val page = runCatching { json.decodeFromString<List<BiliArticleItem>>(src.readText()) }
            .getOrNull() ?: return emptyList()
        return page.filterNot { item ->
            item.id in feedback.hiddenArticleIds ||
                feedback.dislikedAuthors.any { it.equals(item.authorName, ignoreCase = true) } ||
                feedback.mutedKeywords.any {
                    it.isNotBlank() && "${item.title} ${item.summary} ${item.categoryName} ${item.fullBodyText}".contains(it, true)
                }
        }
    }
}
