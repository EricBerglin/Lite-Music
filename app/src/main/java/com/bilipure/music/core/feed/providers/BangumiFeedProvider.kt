package com.bilipure.music.core.feed.providers

import com.bilipure.music.core.feed.FeedContentType
import com.bilipure.music.core.feed.FeedDetailResult
import com.bilipure.music.core.feed.FeedFetchRequest
import com.bilipure.music.core.feed.FeedFetchResult
import com.bilipure.music.core.feed.FeedFetchStatus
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
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import java.net.URLEncoder

/**
 * Bangumi official public API (https://bangumi.github.io/api/):
 * - Daily broadcast calendar: https://api.bgm.tv/calendar
 * - Online subject search: https://api.bgm.tv/search/subject/{keywords}?type=2&responseGroup=medium
 * - Subject detail on tap: https://api.bgm.tv/v0/subjects/{id}
 * Explicitly typed as [FeedContentType.SUBJECT] so anime entries are NEVER disguised as user community posts.
 */
class BangumiFeedProvider(
    private val client: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
) : FeedProvider {

    override val platform: FeedPlatform = FeedPlatform.BANGUMI

    override val capabilities: FeedSourceCapabilities = FeedSourceCapabilities(
        supportsFullBody = true,
        supportsComments = false,
        supportsNativeLike = false,
        supportsNativeFavorite = false,
        supportsAuthorProfile = false,
        supportsMultiImage = false,
        supportsOnlineSearch = true,
        supportsPagination = false,
        providesRealHeatMetrics = true,
        requiresApiKey = false,
    )

    override suspend fun fetchFeed(request: FeedFetchRequest): FeedFetchResult {
        return try {
            val res = ExternalFeedHttp.getText(
                client = client,
                url = CALENDAR_URL,
                etag = request.etag,
                lastModified = request.lastModified,
                accept = "application/json",
            )
            when {
                res.code == 304 -> FeedFetchResult(
                    platform = platform,
                    status = FeedFetchStatus.NOT_MODIFIED,
                    etag = res.etag.ifBlank { request.etag },
                    lastModified = res.lastModified.ifBlank { request.lastModified },
                )
                res.code == 429 || res.code == 503 -> FeedFetchResult(
                    platform = platform,
                    status = FeedFetchStatus.RATE_LIMITED,
                    retryAfterMs = res.retryAfterMs.coerceAtLeast(180_000L),
                    errorMessage = "Bangumi 临时限流 (HTTP ${res.code})",
                )
                res.code !in 200..299 -> FeedFetchResult(
                    platform = platform,
                    status = FeedFetchStatus.FAILED,
                    errorMessage = "Bangumi HTTP ${res.code}",
                )
                else -> {
                    val items = parseCalendarJson(res.body, System.currentTimeMillis())
                    FeedFetchResult(
                        platform = platform,
                        status = FeedFetchStatus.SUCCESS,
                        items = items,
                        etag = res.etag,
                        lastModified = res.lastModified,
                    )
                }
            }
        } catch (e: Exception) {
            FeedFetchResult(
                platform = platform,
                status = FeedFetchStatus.FAILED,
                errorMessage = e.message ?: "Bangumi 加载失败",
            )
        }
    }

    override suspend fun searchOnline(query: String, limit: Int): List<FeedItem> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        return runCatching {
            val encoded = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
            val url = "https://api.bgm.tv/search/subject/$encoded?type=2&responseGroup=medium&max_results=${limit.coerceIn(5, 20)}"
            val res = ExternalFeedHttp.getText(client = client, url = url, accept = "application/json")
            if (res.code !in 200..299) return emptyList()
            val root = json.parseToJsonElement(res.body).jsonObject
            val list = root["list"]?.jsonArray ?: return emptyList()
            val now = System.currentTimeMillis()
            list.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                parseSubjectObject(obj, weekdayCn = "", nowMs = now)
            }
        }.getOrDefault(emptyList())
    }

    override suspend fun fetchDetail(item: FeedItem): FeedDetailResult {
        val subjectId = item.originalId.toLongOrNull()
        val detailObj = if (subjectId != null && subjectId > 0L) {
            runCatching {
                val res = ExternalFeedHttp.getText(
                    client = client,
                    url = "https://api.bgm.tv/v0/subjects/$subjectId",
                    accept = "application/json",
                )
                if (res.code in 200..299) json.parseToJsonElement(res.body).jsonObject else null
            }.getOrNull()
        } else null

        val synopsis = detailObj?.get("summary")?.jsonPrimitive?.contentOrNull?.trim()
            .orEmpty()
            .ifBlank { item.summary }
        val metaTags = detailObj?.get("meta_tags")?.let { runCatching { it.jsonArray }.getOrNull() }
            ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf { s -> s.isNotBlank() } }
            .orEmpty()
        val totalEps = detailObj?.get("total_episodes")?.jsonPrimitive?.intOrNull
            ?: detailObj?.get("eps")?.jsonPrimitive?.intOrNull
        val dateStr = detailObj?.get("date")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val ratingObj = detailObj?.get("rating")?.let { runCatching { it.jsonObject }.getOrNull() }
        val updatedScore = ratingObj?.get("score")?.jsonPrimitive?.doubleOrNull ?: item.ratingScore
        val updatedCount = ratingObj?.get("total")?.jsonPrimitive?.intOrNull ?: item.ratingCount

        val blocks = buildList<BiliArticleBlock> {
            if (item.coverUrl.isNotBlank()) {
                add(BiliArticleBlock.Image(url = item.coverUrl, caption = item.title))
            }
            val metaParts = buildList {
                if (updatedScore != null && updatedScore > 0.0) {
                    val countPart = if (updatedCount != null && updatedCount > 0) "（$updatedCount 人评分）" else ""
                    add("Bangumi 评分：${"%.1f".format(updatedScore)}$countPart")
                }
                if (item.airInfo.isNotBlank()) add(item.airInfo)
                if (dateStr.isNotBlank()) add("首播：$dateStr")
                if (totalEps != null && totalEps > 0) add("共 $totalEps 话")
                if (metaTags.isNotEmpty()) add("标签：${metaTags.take(6).joinToString(" · ")}")
            }
            if (metaParts.isNotEmpty()) {
                add(BiliArticleBlock.Quote(metaParts.joinToString("\n")))
            }
            if (synopsis.isNotBlank()) {
                add(BiliArticleBlock.Heading("剧情简介"))
                synopsis.split(Regex("\\r?\\n+"))
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .forEach { add(BiliArticleBlock.Paragraph(it)) }
            } else {
                add(BiliArticleBlock.Paragraph("该番剧条目暂未提供中文简介，可点击下方「阅读原文」查看 Bangumi 完整资料。"))
            }
        }

        val updatedItem = item.copy(
            summary = synopsis.take(220),
            ratingScore = updatedScore,
            ratingCount = updatedCount,
            tags = (item.tags + metaTags).distinct().take(8),
        )
        return FeedDetailResult(
            item = updatedItem,
            blocks = blocks,
            originImages = listOfNotNull(item.coverUrl.takeIf { it.isNotBlank() }),
            originalUrl = item.originalUrl,
            isSummaryOnly = synopsis.isBlank(),
        )
    }

    internal fun parseCalendarJson(body: String, nowMs: Long): List<FeedItem> {
        val days: JsonArray = runCatching { json.parseToJsonElement(body).jsonArray }.getOrNull() ?: return emptyList()
        val out = ArrayList<FeedItem>(80)
        for (dayEl in days) {
            val dayObj = dayEl as? JsonObject ?: continue
            val weekdayCn = dayObj["weekday"]?.let { runCatching { it.jsonObject }.getOrNull() }
                ?.get("cn")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val items = dayObj["items"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: continue
            for (itemEl in items) {
                val obj = itemEl as? JsonObject ?: continue
                parseSubjectObject(obj, weekdayCn = weekdayCn, nowMs = nowMs)?.let { out += it }
            }
        }
        // Sort calendar entries by confidence-adjusted popularity so top seasonal anime surface cleanly
        return out.sortedByDescending { item ->
            val score = item.ratingScore ?: 6.0
            val votes = item.ratingCount ?: 0
            val doing = item.viewCount ?: 0L
            (score * votes.coerceAtMost(500)) + (doing * 2.5)
        }
    }

    private fun parseSubjectObject(obj: JsonObject, weekdayCn: String, nowMs: Long): FeedItem? {
        val id = obj["id"]?.jsonPrimitive?.longOrNull ?: return null
        val nameCn = obj["name_cn"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val nameOrig = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val title = nameCn.ifBlank { nameOrig }
        if (title.isBlank()) return null

        val url = ExternalFeedHttp.canonicalizeUrl(
            obj["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                .ifBlank { "https://bgm.tv/subject/$id" }
        )
        val summary = obj["summary"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val airDate = obj["air_date"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val pubSec = SafeRssParser.parseDateToEpochSec(airDate).takeIf { it > 0L } ?: (nowMs / 1000L)

        val rating = obj["rating"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val ratingScore = rating?.get("score")?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
        val ratingCount = rating?.get("total")?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }

        val collection = obj["collection"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val doingCount = collection?.get("doing")?.jsonPrimitive?.longOrNull?.takeIf { it > 0L }

        val images = obj["images"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val cover = SafeRssParser.normalizeImageUrl(
            images?.get("large")?.jsonPrimitive?.contentOrNull
                ?: images?.get("common")?.jsonPrimitive?.contentOrNull
                ?: images?.get("medium")?.jsonPrimitive?.contentOrNull
                ?: ""
        )

        val airInfo = buildList {
            if (weekdayCn.isNotBlank()) add("每周${weekdayCn.removePrefix("星期")}放送")
            if (airDate.isNotBlank()) add(airDate)
            if (doingCount != null) add("${doingCount}人在看")
        }.joinToString(" · ")

        val cleanSummary = summary.ifBlank {
            if (nameOrig.isNotBlank() && nameOrig != title) "原名：$nameOrig" else ""
        }

        return FeedItem(
            globalId = FeedItem.makeGlobalId(FeedPlatform.BANGUMI, FeedContentType.SUBJECT, id.toString()),
            platform = FeedPlatform.BANGUMI,
            originalId = id.toString(),
            contentType = FeedContentType.SUBJECT,
            authorName = "Bangumi 每日放送",
            authorAvatar = "",
            authorId = "",
            title = title,
            summary = cleanSummary,
            availableBodyHtml = "",
            coverUrl = cover,
            imageUrls = listOfNotNull(cover.takeIf { it.isNotBlank() }),
            publishTimeSec = pubSec,
            updatedTimeSec = pubSec,
            originalUrl = url,
            viewCount = doingCount,
            likeCount = null,
            favoriteCount = null,
            commentCount = null,
            ratingScore = ratingScore,
            ratingCount = ratingCount,
            airInfo = airInfo,
            rawCategory = "新番动画",
            tags = listOfNotNull("Bangumi", "新番", "动画", weekdayCn.takeIf { it.isNotBlank() }).distinct(),
            ingestedAtMs = nowMs,
            expiresAtMs = nowMs + platform.defaultTtlMs,
            capabilities = capabilities,
        )
    }

    companion object {
        private const val CALENDAR_URL = "https://api.bgm.tv/calendar"
    }
}
