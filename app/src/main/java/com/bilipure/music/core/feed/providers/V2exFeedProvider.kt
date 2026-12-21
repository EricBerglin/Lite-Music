package com.bilipure.music.core.feed.providers

import com.bilipure.music.core.feed.FeedContentType
import com.bilipure.music.core.feed.FeedDetailResult
import com.bilipure.music.core.feed.FeedFetchRequest
import com.bilipure.music.core.feed.FeedFetchResult
import com.bilipure.music.core.feed.FeedFetchStatus
import com.bilipure.music.core.feed.FeedHtmlSanitizer
import com.bilipure.music.core.feed.FeedItem
import com.bilipure.music.core.feed.FeedPlatform
import com.bilipure.music.core.feed.FeedProvider
import com.bilipure.music.core.feed.FeedSourceCapabilities
import com.bilipure.music.core.feed.SafeRssParser
import com.bilipure.music.domain.model.BiliArticleBlock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient

/**
 * V2EX official public topics API:
 * - Hot topics: https://www.v2ex.com/api/topics/hot.json
 * - Latest topics: https://www.v2ex.com/api/topics/latest.json
 * Provides real reply counts, node categories, timestamps, and member avatars.
 */
class V2exFeedProvider(
    private val client: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
) : FeedProvider {

    override val platform: FeedPlatform = FeedPlatform.V2EX

    override val capabilities: FeedSourceCapabilities = FeedSourceCapabilities(
        supportsFullBody = true,
        supportsComments = false,
        supportsNativeLike = false,
        supportsNativeFavorite = false,
        supportsAuthorProfile = false,
        supportsMultiImage = false,
        supportsOnlineSearch = false,
        supportsPagination = false,
        providesRealHeatMetrics = true,
        requiresApiKey = false,
    )

    override suspend fun fetchFeed(request: FeedFetchRequest): FeedFetchResult {
        return try {
            val now = System.currentTimeMillis()
            val hotRes = ExternalFeedHttp.getText(
                client = client,
                url = HOT_URL,
                etag = request.etag,
                accept = "application/json",
            )
            if (hotRes.code == 429 || hotRes.code == 412 || hotRes.code == 503) {
                return FeedFetchResult(
                    platform = platform,
                    status = FeedFetchStatus.RATE_LIMITED,
                    retryAfterMs = hotRes.retryAfterMs.coerceAtLeast(180_000L),
                    errorMessage = "V2EX 临时限流 (HTTP ${hotRes.code})",
                )
            }

            val latestRes = runCatching {
                ExternalFeedHttp.getText(
                    client = client,
                    url = LATEST_URL,
                    accept = "application/json",
                )
            }.getOrNull()

            if (hotRes.code == 304 && (latestRes == null || latestRes.code !in 200..299)) {
                return FeedFetchResult(
                    platform = platform,
                    status = FeedFetchStatus.NOT_MODIFIED,
                    etag = hotRes.etag.ifBlank { request.etag },
                )
            }

            val parsed = LinkedHashMap<String, FeedItem>()
            if (hotRes.code in 200..299) {
                parseTopicsJson(hotRes.body, isHotList = true, nowMs = now).forEach { item ->
                    parsed[item.globalId] = item
                }
            }
            if (latestRes != null && latestRes.code in 200..299) {
                parseTopicsJson(latestRes.body, isHotList = false, nowMs = now).forEach { item ->
                    parsed.putIfAbsent(item.globalId, item)
                }
            }

            if (parsed.isEmpty() && hotRes.code !in 200..299) {
                return FeedFetchResult(
                    platform = platform,
                    status = FeedFetchStatus.FAILED,
                    errorMessage = "V2EX HTTP ${hotRes.code}",
                )
            }

            FeedFetchResult(
                platform = platform,
                status = FeedFetchStatus.SUCCESS,
                items = parsed.values.toList(),
                etag = hotRes.etag,
                lastModified = hotRes.lastModified,
            )
        } catch (e: Exception) {
            FeedFetchResult(
                platform = platform,
                status = FeedFetchStatus.FAILED,
                errorMessage = e.message ?: "V2EX 加载失败",
            )
        }
    }

    override suspend fun fetchDetail(item: FeedItem): FeedDetailResult {
        val (blocks, imgs) = if (item.availableBodyHtml.isNotBlank()) {
            FeedHtmlSanitizer.extractNativeBlocks(item.availableBodyHtml)
        } else {
            listOf(BiliArticleBlock.Paragraph(item.summary.ifBlank { item.title })) to emptyList()
        }
        val finalBlocks = blocks.ifEmpty {
            listOf(BiliArticleBlock.Paragraph(item.summary.ifBlank { item.title }))
        }
        return FeedDetailResult(
            item = item,
            blocks = finalBlocks,
            originImages = imgs,
            originalUrl = item.originalUrl,
            isSummaryOnly = false,
        )
    }

    internal fun parseTopicsJson(body: String, isHotList: Boolean, nowMs: Long): List<FeedItem> {
        val arr: JsonArray = runCatching { json.parseToJsonElement(body).jsonArray }.getOrNull() ?: return emptyList()
        val out = ArrayList<FeedItem>(arr.size)
        arr.forEachIndexed { idx, el ->
            val obj = el as? JsonObject ?: return@forEachIndexed
            val id = obj["id"]?.jsonPrimitive?.longOrNull ?: return@forEachIndexed
            val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (title.isBlank()) return@forEachIndexed

            val url = ExternalFeedHttp.canonicalizeUrl(
                obj["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    .ifBlank { "https://www.v2ex.com/t/$id" }
            )
            val contentPlain = obj["content"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val contentRendered = obj["content_rendered"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val sanitizedHtml = FeedHtmlSanitizer.sanitizeHtml(contentRendered.ifBlank {
                if (contentPlain.isNotBlank()) "<p>${contentPlain.replace("\n", "</p><p>")}</p>" else ""
            })
            val summary = FeedHtmlSanitizer.stripHtmlToPlainText(
                contentPlain.ifBlank { contentRendered },
                maxChars = 220,
            )
            val replies = obj["replies"]?.jsonPrimitive?.longOrNull
            val created = obj["created"]?.jsonPrimitive?.longOrNull ?: (nowMs / 1000L)
            val lastMod = obj["last_modified"]?.jsonPrimitive?.longOrNull ?: created

            val node = obj["node"]?.let { runCatching { it.jsonObject }.getOrNull() }
            val nodeTitle = node?.get("title")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val nodeName = node?.get("name")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val parentNode = node?.get("parent_node_name")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

            val member = obj["member"]?.let { runCatching { it.jsonObject }.getOrNull() }
            val username = member?.get("username")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val memberId = member?.get("id")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val avatar = SafeRssParser.normalizeImageUrl(
                member?.get("avatar_large")?.jsonPrimitive?.contentOrNull
                    ?: member?.get("avatar_normal")?.jsonPrimitive?.contentOrNull
                    ?: ""
            )

            val tags = listOfNotNull(
                nodeTitle.takeIf { it.isNotBlank() },
                nodeName.takeIf { it.isNotBlank() && !it.equals(nodeTitle, true) },
                parentNode.takeIf { it.isNotBlank() },
                "V2EX",
            ).distinct()

            out += FeedItem(
                globalId = FeedItem.makeGlobalId(FeedPlatform.V2EX, FeedContentType.TOPIC, id.toString()),
                platform = FeedPlatform.V2EX,
                originalId = id.toString(),
                contentType = FeedContentType.TOPIC,
                authorName = username.ifBlank { "V2EX 用户" },
                authorAvatar = avatar,
                authorId = memberId,
                title = title,
                summary = summary,
                availableBodyHtml = sanitizedHtml,
                coverUrl = "",
                imageUrls = emptyList(),
                publishTimeSec = created,
                updatedTimeSec = lastMod,
                originalUrl = url,
                viewCount = null,
                likeCount = null,
                favoriteCount = null,
                commentCount = replies,
                heatRank = if (isHotList) idx + 1 else null,
                airInfo = if (nodeTitle.isNotBlank()) "节点 · $nodeTitle" else "",
                rawCategory = nodeTitle.ifBlank { parentNode.ifBlank { "V2EX" } },
                tags = tags,
                ingestedAtMs = nowMs,
                expiresAtMs = nowMs + platform.defaultTtlMs,
                capabilities = capabilities,
            )
        }
        return out
    }

    companion object {
        private const val HOT_URL = "https://www.v2ex.com/api/topics/hot.json"
        private const val LATEST_URL = "https://www.v2ex.com/api/topics/latest.json"
    }
}
