package com.bilipure.music.core.feed.zhihu

import com.bilipure.music.core.feed.FeedContentType
import kotlinx.serialization.Serializable

/**
 * Truthful completeness classification for Zhihu content.
 * NEVER guessed solely from character count; derived strictly from upstream field semantics & response status.
 */
@Serializable
enum class ZhihuContentCompleteness(val id: String, val labelZh: String, val rank: Int) {
    FULL("full", "完整正文", 5),
    PARTIAL("partial", "部分正文", 4),
    SUMMARY("summary", "仅摘要", 3),
    LOGIN_REQUIRED("login_required", "需要登录", 2),
    RESTRICTED("restricted", "访问受限", 1),
    UNAVAILABLE("unavailable", "暂时不可用", 0);

    fun isRicherThan(other: ZhihuContentCompleteness): Boolean = this.rank > other.rank

    companion object {
        fun fromId(id: String?): ZhihuContentCompleteness =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: SUMMARY
    }
}

/**
 * Exact upstream provenance of Zhihu content.
 */
@Serializable
enum class ZhihuContentSource(val id: String, val labelZh: String) {
    RSSHUB_DAILY("rsshub_daily", "RSSHub 知乎日报"),
    RSSHUB_HOT("rsshub_hot", "RSSHub 知乎热榜"),
    RSSHUB_ZHUANLAN("rsshub_zhuanlan", "RSSHub 知乎专栏"),
    RSSHUB_QUESTION("rsshub_question", "RSSHub 问题回答"),
    RSSHUB_WEEKLY("rsshub_weekly", "RSSHub 知乎周刊"),
    OFFICIAL_API_SEARCH("official_api_search", "知乎开放平台搜索"),
    OFFICIAL_API_ANSWERS("official_api_answers", "知乎开放平台回答"),
    OFFICIAL_API_HOT("official_api_hot", "知乎开放平台热榜"),
    IN_APP_WEB("in_app_web", "应用内官方网页"),
    LOCAL_CACHE("local_cache", "本地详情缓存"),
    UNKNOWN("unknown", "未知来源");

    companion object {
        fun fromId(id: String?): ZhihuContentSource =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: UNKNOWN
    }
}

/**
 * User-configurable Zhihu reading preference in Settings.
 */
enum class ZhihuReadingMode(val id: String, val labelZh: String, val descZh: String) {
    NATIVE_FIRST("native_first", "优先原生阅读（默认）", "优先使用原生排版阅读完整正文，仅摘要时一键进入应用内网页"),
    IN_APP_WEB_FIRST("in_app_web_first", "优先应用内网页", "点击知乎条目后直接在 MikuMiku 内置网页阅读器打开官方原文"),
    EXTERNAL_BROWSER("external_browser", "使用外部浏览器", "通过系统 Chrome Custom Tabs / 浏览器查看知乎原文"),
    ZHIHU_APP("zhihu_app", "使用知乎客户端", "已安装知乎客户端时直接拉起客户端，未安装时自动回退应用内网页");

    companion object {
        fun fromId(id: String?): ZhihuReadingMode =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: NATIVE_FIRST
    }
}

/**
 * Individual structured Zhihu Answer item under a question (or standalone answer).
 * Strictly separates feed-level [summary] from full [fullText] / [fullHtml].
 */
@Serializable
data class ZhihuAnswerItem(
    val answerId: String,
    val questionId: String = "",
    val contentToken: String = "",
    val contentType: String = "answer",
    val authorName: String = "",
    val authorAvatar: String = "",
    val authorHeadline: String = "",
    val summary: String = "",
    val fullText: String = "",
    val fullHtml: String = "",
    val imageUrls: List<String> = emptyList(),
    val voteCount: Long? = null,
    val commentCount: Long? = null,
    val createdTimeSec: Long = 0L,
    val updatedTimeSec: Long = 0L,
    val originalUrl: String = "",
    val completeness: ZhihuContentCompleteness = ZhihuContentCompleteness.SUMMARY,
    val contentSource: ZhihuContentSource = ZhihuContentSource.UNKNOWN,
) {
    /**
     * Best non-truncated display body for this answer:
     * returns fullHtml/fullText when available, otherwise honest summary.
     */
    fun bestBodyText(): String = fullText.ifBlank { summary }

    fun hasRichHtml(): Boolean = fullHtml.isNotBlank()
}

/**
 * Rich, dedicated detail model for Zhihu Questions, Answers, Articles, Daily stories, and Hot items.
 * Strictly separates list-level [summary] (120-180 chars) from detail-level [fullText] / [fullHtml] / [answers].
 */
@Serializable
data class ZhihuDetailDocument(
    val cacheKey: String,
    val title: String,
    val summary: String = "",
    val fullText: String = "",
    val fullHtml: String = "",
    val originalUrl: String = "",
    val questionId: String = "",
    val answerId: String = "",
    val articleId: String = "",
    val authorName: String = "",
    val authorAvatar: String = "",
    val imageUrls: List<String> = emptyList(),
    val voteCount: Long? = null,
    val commentCount: Long? = null,
    val publishTimeSec: Long = 0L,
    val updatedTimeSec: Long = 0L,
    val contentType: FeedContentType = FeedContentType.QUESTION,
    val contentCompleteness: ZhihuContentCompleteness = ZhihuContentCompleteness.SUMMARY,
    val contentSource: ZhihuContentSource = ZhihuContentSource.UNKNOWN,
    val answers: List<ZhihuAnswerItem> = emptyList(),
    val hasMoreAnswers: Boolean = false,
    val nextOffset: String = "",
    val statusReason: String = "",
    val fetchedAtMs: Long = 0L,
    val expiresAtMs: Long = 0L,
    val cacheVersion: Int = CURRENT_CACHE_VERSION,
) {
    fun isNativeFullReadable(): Boolean =
        contentCompleteness == ZhihuContentCompleteness.FULL ||
            (contentType == FeedContentType.QUESTION && answers.any { it.completeness == ZhihuContentCompleteness.FULL })

    fun needsWebFallbackOffer(): Boolean =
        contentCompleteness != ZhihuContentCompleteness.FULL ||
            (contentType == FeedContentType.QUESTION && (answers.isEmpty() || answers.all { it.completeness != ZhihuContentCompleteness.FULL }))

    fun isExpiredAt(nowMs: Long): Boolean = expiresAtMs > 0L && nowMs >= expiresAtMs

    companion object {
        const val CURRENT_CACHE_VERSION = 2

        fun buildCacheKey(
            contentType: FeedContentType,
            questionId: String = "",
            answerId: String = "",
            articleId: String = "",
            fallbackOriginalId: String = "",
        ): String {
            return when {
                contentType == FeedContentType.ANSWER && answerId.isNotBlank() -> "answer:$answerId"
                contentType == FeedContentType.DAILY && articleId.isNotBlank() -> "daily:$articleId"
                contentType == FeedContentType.ARTICLE && articleId.isNotBlank() -> "article:$articleId"
                contentType == FeedContentType.QUESTION && questionId.isNotBlank() -> "question:$questionId"
                questionId.isNotBlank() -> "question:$questionId"
                answerId.isNotBlank() -> "answer:$answerId"
                articleId.isNotBlank() -> "${contentType.id}:$articleId"
                else -> "${contentType.id}:${fallbackOriginalId.ifBlank { "unknown" }}"
            }
        }
    }
}

/**
 * Rich native reader block model specifically supporting full Zhihu HTML semantics:
 * headings, styled paragraphs (bold/italic/inline code), blockquotes, ordered/unordered lists,
 * multi-line code blocks, inline images (preserving exact DOM order & captions), and dividers.
 */
sealed class ZhihuRichBlock {
    data class Heading(val text: String, val level: Int = 2) : ZhihuRichBlock()
    data class Paragraph(val segments: List<ZhihuInlineSpan>) : ZhihuRichBlock() {
        val plainText: String get() = segments.joinToString("") { it.text }
    }
    data class Quote(val text: String) : ZhihuRichBlock()
    data class ListItem(
        val ordered: Boolean,
        val index: Int,
        val segments: List<ZhihuInlineSpan>,
    ) : ZhihuRichBlock() {
        val plainText: String get() = segments.joinToString("") { it.text }
    }
    data class CodeBlock(val code: String, val language: String = "") : ZhihuRichBlock()
    data class Image(val url: String, val caption: String = "") : ZhihuRichBlock()
    data object Divider : ZhihuRichBlock()
}

data class ZhihuInlineSpan(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val code: Boolean = false,
    val linkUrl: String = "",
)
