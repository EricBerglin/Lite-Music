package com.bilipure.music.core.feed.providers

import com.bilipure.music.core.feed.FeedContentType
import com.bilipure.music.core.feed.FeedDetailResult
import com.bilipure.music.core.feed.FeedFetchRequest
import com.bilipure.music.core.feed.FeedFetchResult
import com.bilipure.music.core.feed.FeedFetchStatus
import com.bilipure.music.core.feed.FeedHtmlSanitizer
import com.bilipure.music.core.feed.FeedItem
import com.bilipure.music.core.feed.FeedPlatform
import com.bilipure.music.core.feed.FeedSourceCapabilities
import com.bilipure.music.core.feed.RawFeedEntry
import com.bilipure.music.core.feed.SafeRssParser
import com.bilipure.music.domain.model.BiliArticleBlock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

/**
 * Clean, cookie-free HTTP helper shared by external RSS / JSON providers.
 * NEVER sends Bilibili cookies, Referer, or third-party AI keys to external hosts.
 */
internal object ExternalFeedHttp {
    // Non-mobile User-Agent so sites like Chuapp return true XML RSS instead of mobile web HTML
    const val READER_UA = "MikuMiku-FeedReader/1.2.0 (+https://github.com/EricBerglin/Lite-Music)"

    data class HttpResult(
        val code: Int,
        val body: String,
        val etag: String,
        val lastModified: String,
        val retryAfterMs: Long,
    )

    suspend fun getText(
        client: OkHttpClient,
        url: String,
        etag: String = "",
        lastModified: String = "",
        extraHeaders: Map<String, String> = emptyMap(),
        accept: String = "application/rss+xml, application/atom+xml, application/xml, application/json, text/xml;q=0.9, */*;q=0.8",
    ): HttpResult = withContext(Dispatchers.IO) {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", READER_UA)
            .header("Accept", accept)
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
        if (etag.isNotBlank()) reqBuilder.header("If-None-Match", etag)
        if (lastModified.isNotBlank()) reqBuilder.header("If-Modified-Since", lastModified)
        extraHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            val code = resp.code
            val retryAfterMs = parseRetryAfterMs(resp.header("Retry-After"))
            val body = if (code == 304) "" else resp.body?.string().orEmpty()
            HttpResult(
                code = code,
                body = body,
                etag = resp.header("ETag").orEmpty(),
                lastModified = resp.header("Last-Modified").orEmpty(),
                retryAfterMs = retryAfterMs,
            )
        }
    }

    fun parseRetryAfterMs(header: String?): Long {
        val clean = header?.trim().orEmpty()
        if (clean.isBlank()) return 0L
        clean.toLongOrNull()?.let { sec -> return (sec.coerceIn(5L, 3600L)) * 1000L }
        return 0L
    }

    fun canonicalizeUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""
        return runCatching {
            val uri = URI(trimmed)
            val scheme = (uri.scheme ?: "https").lowercase(Locale.ROOT).let {
                if (it == "http") "https" else it
            }
            val host = uri.host?.lowercase(Locale.ROOT) ?: return trimmed
            val path = uri.rawPath.orEmpty().trimEnd('/')
            val filteredQuery = uri.rawQuery.orEmpty()
                .split('&')
                .filter { part ->
                    if (part.isBlank()) return@filter false
                    val key = part.substringBefore('=').lowercase(Locale.ROOT)
                    !key.startsWith("utm_") &&
                        !key.startsWith("spm") &&
                        key !in setOf("from", "source", "ref", "share_source", "share_medium", "vd_source", "fbclid", "gclid")
                }
                .joinToString("&")
            buildString {
                append(scheme).append("://").append(host)
                if (uri.port > 0 && uri.port != 80 && uri.port != 443) append(':').append(uri.port)
                append(path)
                if (filteredQuery.isNotBlank()) append('?').append(filteredQuery)
            }
        }.getOrDefault(trimmed)
    }

    fun stableOriginId(guidOrUrl: String): String {
        val canonical = canonicalizeUrl(guidOrUrl)
        // Prefer numeric article ID when present in path (e.g., /articles/123456 or /291860.html)
        val numericMatch = Regex("/(\\d{4,12})(?:\\.html)?(?:$|\\?)").find(canonical)
        if (numericMatch != null) return numericMatch.groupValues[1]
        val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}

/**
 * Shared base for standard RSS/Atom media providers (GCORES, Chuapp, ITHome, Ifanr).
 */
internal abstract class BaseRssFeedProvider(
    private val client: OkHttpClient,
    override val platform: FeedPlatform,
    private val feedUrl: String,
    private val defaultAuthor: String,
    private val defaultCategory: String,
    private val contentType: FeedContentType = FeedContentType.ARTICLE,
    private val extraTags: List<String> = emptyList(),
) : com.bilipure.music.core.feed.FeedProvider {

    override val capabilities: FeedSourceCapabilities = FeedSourceCapabilities(
        supportsFullBody = true,
        supportsComments = false,
        supportsNativeLike = false,
        supportsNativeFavorite = false,
        supportsAuthorProfile = false,
        supportsMultiImage = true,
        supportsOnlineSearch = false,
        supportsPagination = false,
        providesRealHeatMetrics = false,
        requiresApiKey = false,
    )

    override suspend fun fetchFeed(request: FeedFetchRequest): FeedFetchResult {
        return try {
            val res = ExternalFeedHttp.getText(
                client = client,
                url = feedUrl,
                etag = request.etag,
                lastModified = request.lastModified,
            )
            when {
                res.code == 304 -> FeedFetchResult(
                    platform = platform,
                    status = FeedFetchStatus.NOT_MODIFIED,
                    etag = res.etag.ifBlank { request.etag },
                    lastModified = res.lastModified.ifBlank { request.lastModified },
                )
                res.code == 429 || res.code == 412 || res.code == 503 -> FeedFetchResult(
                    platform = platform,
                    status = FeedFetchStatus.RATE_LIMITED,
                    retryAfterMs = res.retryAfterMs.coerceAtLeast(180_000L),
                    errorMessage = "${platform.displayName} 临时限流 (HTTP ${res.code})",
                )
                res.code !in 200..299 -> FeedFetchResult(
                    platform = platform,
                    status = FeedFetchStatus.FAILED,
                    errorMessage = "${platform.displayName} HTTP ${res.code}",
                )
                else -> {
                    val entries = SafeRssParser.parse(res.body)
                    val now = System.currentTimeMillis()
                    val items = entries.mapNotNull { entry -> mapEntry(entry, now) }
                    FeedFetchResult(
                        platform = platform,
                        status = FeedFetchStatus.SUCCESS,
                        items = items,
                        etag = res.etag,
                        lastModified = res.lastModified,
                    )
                }
            }
        } catch (e: IOException) {
            FeedFetchResult(
                platform = platform,
                status = FeedFetchStatus.FAILED,
                errorMessage = e.message ?: "${platform.displayName} 网络超时",
            )
        } catch (e: Exception) {
            FeedFetchResult(
                platform = platform,
                status = FeedFetchStatus.FAILED,
                errorMessage = e.message ?: "${platform.displayName} 解析异常",
            )
        }
    }

    override suspend fun fetchDetail(item: FeedItem): FeedDetailResult? {
        val rawHtml = item.availableBodyHtml
        val (blocks, imgs) = if (rawHtml.isNotBlank()) {
            FeedHtmlSanitizer.extractNativeBlocks(rawHtml)
        } else {
            val fallbackBlocks = buildList<BiliArticleBlock> {
                if (item.coverUrl.isNotBlank()) add(BiliArticleBlock.Image(item.coverUrl))
                if (item.summary.isNotBlank()) add(BiliArticleBlock.Paragraph(item.summary))
            }
            fallbackBlocks to item.allDisplayImages()
        }
        val finalBlocks = if (blocks.isEmpty() && item.summary.isNotBlank()) {
            listOf(BiliArticleBlock.Paragraph(item.summary))
        } else {
            blocks
        }
        val isSummaryOnly = finalBlocks.filterIsInstance<BiliArticleBlock.Paragraph>().sumOf { it.text.length } < 140
        return FeedDetailResult(
            item = item,
            blocks = finalBlocks,
            originImages = (item.allDisplayImages() + imgs).distinct(),
            originalUrl = item.originalUrl,
            isSummaryOnly = isSummaryOnly,
        )
    }

    protected open fun mapEntry(entry: RawFeedEntry, nowMs: Long): FeedItem? {
        val title = entry.title.trim()
        if (title.length < 3) return null
        val canonicalUrl = ExternalFeedHttp.canonicalizeUrl(entry.link.ifBlank { entry.guid })
        if (canonicalUrl.isBlank()) return null
        val origId = ExternalFeedHttp.stableOriginId(entry.guid.ifBlank { canonicalUrl })

        val richHtml = entry.contentEncodedHtml.ifBlank { entry.descriptionHtml }
        val sanitizedHtml = FeedHtmlSanitizer.sanitizeHtml(richHtml)
        val summarySource = entry.descriptionHtml.ifBlank { entry.contentEncodedHtml }
        val summary = FeedHtmlSanitizer.stripHtmlToPlainText(summarySource, maxChars = 220)

        val htmlImages = FeedHtmlSanitizer.extractImageUrls(richHtml, limit = 6)
        val cover = entry.coverUrl.ifBlank { htmlImages.firstOrNull().orEmpty() }
        val allImages = buildList {
            if (cover.isNotBlank()) add(cover)
            addAll(htmlImages)
        }.distinct().take(6)

        val tags = (entry.categories + extraTags)
            .map { it.trim() }
            .filter { it.length in 1..20 }
            .distinct()
            .take(8)

        return FeedItem(
            globalId = FeedItem.makeGlobalId(platform, contentType, origId),
            platform = platform,
            originalId = origId,
            contentType = contentType,
            authorName = entry.author.ifBlank { defaultAuthor },
            authorAvatar = "",
            authorId = "",
            title = title,
            summary = summary,
            availableBodyHtml = sanitizedHtml,
            coverUrl = cover,
            imageUrls = allImages,
            publishTimeSec = entry.pubDateSec.takeIf { it > 0L } ?: (nowMs / 1000L),
            updatedTimeSec = entry.updatedDateSec.takeIf { it > 0L } ?: entry.pubDateSec,
            originalUrl = canonicalUrl,
            viewCount = null,
            likeCount = null,
            favoriteCount = null,
            commentCount = null,
            rawCategory = entry.categories.firstOrNull().orEmpty().ifBlank { defaultCategory },
            tags = tags,
            ingestedAtMs = nowMs,
            expiresAtMs = nowMs + platform.defaultTtlMs,
            capabilities = capabilities,
        )
    }
}
