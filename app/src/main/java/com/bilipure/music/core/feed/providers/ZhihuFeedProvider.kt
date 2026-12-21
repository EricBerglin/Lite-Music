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
import com.bilipure.music.core.feed.ParsedRssFeed
import com.bilipure.music.core.feed.RssHubSourceManager
import com.bilipure.music.core.feed.SafeRssParser
import com.bilipure.music.core.feed.ZhihuSourceHealthState
import com.bilipure.music.core.feed.zhihu.InMemoryZhihuDetailCacheStore
import com.bilipure.music.core.feed.zhihu.ZhihuAnswerItem
import com.bilipure.music.core.feed.zhihu.ZhihuContentCompleteness
import com.bilipure.music.core.feed.zhihu.ZhihuContentSource
import com.bilipure.music.core.feed.zhihu.ZhihuDetailCacheStore
import com.bilipure.music.core.feed.zhihu.ZhihuDetailDocument
import com.bilipure.music.core.feed.zhihu.ZhihuHtmlBlockParser
import com.bilipure.music.core.feed.zhihu.ZhihuRichBlock
import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.BiliArticleBlock
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class ZhihuApiErrorKind {
    NONE,
    MISSING_KEY,
    INVALID_KEY,
    QUOTA_EXCEEDED,
    BAD_PARAMS,
    RATE_LIMITED,
    NETWORK_ERROR,
    PARSE_ERROR,
}

data class ZhihuConnectionTestResult(
    val ok: Boolean,
    val errorKind: ZhihuApiErrorKind,
    val message: String,
    val sampleCount: Int = 0,
)

/**
 * Backward-compatible answer summary/body view returned by `parseOfficialQuestionAnswersJson`.
 * Preserves BOTH concise [summary] and untruncated [fullText] / [fullHtml] + truthful [completeness].
 */
data class ZhihuOfficialAnswer(
    val contentType: String,
    val contentToken: String,
    val url: String,
    val summary: String,
    val authorName: String,
    val voteUpCount: Long?,
    val commentCount: Long?,
    val fullText: String = summary,
    val fullHtml: String = "",
    val authorAvatar: String = "",
    val authorHeadline: String = "",
    val imageUrls: List<String> = emptyList(),
    val createdTimeSec: Long = 0L,
    val updatedTimeSec: Long = 0L,
    val completeness: ZhihuContentCompleteness = ZhihuContentCompleteness.SUMMARY,
) {
    fun toAnswerItem(questionId: String, source: ZhihuContentSource): ZhihuAnswerItem {
        val ansId = ZhihuFeedProvider.extractZhihuAnswerId(url)
            ?: contentToken.ifBlank { ExternalFeedHttp.stableOriginId(url.ifBlank { summary.take(40) }) }
        return ZhihuAnswerItem(
            answerId = ansId,
            questionId = questionId,
            contentToken = contentToken,
            contentType = contentType,
            authorName = authorName,
            authorAvatar = authorAvatar,
            authorHeadline = authorHeadline,
            summary = summary,
            fullText = fullText,
            fullHtml = fullHtml,
            imageUrls = imageUrls,
            voteCount = voteUpCount,
            commentCount = commentCount,
            createdTimeSec = createdTimeSec,
            updatedTimeSec = updatedTimeSec,
            originalUrl = url,
            completeness = completeness,
            contentSource = source,
        )
    }
}

data class ZhihuAnswersPage(
    val answers: List<ZhihuOfficialAnswer>,
    val isEnd: Boolean,
    val nextOffset: String,
    val httpCode: Int = 200,
    val errorReason: String = "",
)

/**
 * Dual-Mode, Zero-Truncation Zhihu Feed & 3-Tier Detail Provider:
 *
 * 1. **Free Basic Mode (Default ON, ZERO key / login required)**:
 *    - Zhihu Hot List (`/zhihu/hot`) & Zhihu Daily (`/zhihu/daily`) via [RssHubSourceManager].
 *    - Strictly separates compact feed card summary (<= 160 chars) from untruncated full text/HTML!
 * 2. **Official Open Platform API Enhancement Mode (Optional, when user configures Access Secret)**:
 *    - `zhihu_search`, `hot_list`, `question_answers` (`QuestionUrl`, `Offset`, `Limit`, `Paging.IsEnd`, `Paging.NextOffset`).
 *    - NEVER truncates upstream `Content` / `ContentHtml` / `ContentText` / `Summary` to 240 or 480 chars!
 * 3. **3-Tier On-Demand Detail Loading + Independent Anti-Clobber Detail Cache**:
 *    - Tier 1: Cached full detail or upstream full HTML/text already carried by the item.
 *    - Tier 2: On-demand detail / paginated answers fetch (coalesced per key, rate-limit guarded, never called in feed loops).
 *    - Tier 3: Honest completeness status (`SUMMARY` / `PARTIAL` / `LOGIN_REQUIRED` / `RESTRICTED`) handing off cleanly to in-app `ZhihuWebReaderScreen`.
 */
class ZhihuFeedProvider(
    private val officialApiClient: OkHttpClient,
    private val rssHubManager: RssHubSourceManager = RssHubSourceManager(officialApiClient),
    private val detailCacheStore: ZhihuDetailCacheStore = InMemoryZhihuDetailCacheStore(),
    private val accessSecretProvider: () -> String = { "" },
    private val officialApiEnabledProvider: () -> Boolean = { false },
    private val hotRssEnabledProvider: () -> Boolean = { true },
    private val dailyRssEnabledProvider: () -> Boolean = { true },
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) : FeedProvider {

    override val platform: FeedPlatform = FeedPlatform.ZHIHU

    override val capabilities: FeedSourceCapabilities
        get() = FeedSourceCapabilities(
            supportsFullBody = true,
            supportsComments = false,
            supportsNativeLike = false,
            supportsNativeFavorite = false,
            supportsAuthorProfile = false,
            supportsMultiImage = true,
            supportsOnlineSearch = isOfficialApiActive(),
            supportsPagination = isOfficialApiActive(),
            providesRealHeatMetrics = true,
            requiresApiKey = false,
        )

    @Volatile
    var lastHealthState: ZhihuSourceHealthState = ZhihuSourceHealthState.BASIC_AVAILABLE
        private set

    @Volatile
    var lastHotSuccessAtMs: Long = 0L
        private set

    @Volatile
    var lastDailySuccessAtMs: Long = 0L
        private set

    @Volatile
    private var officialDetailCooldownUntilMs: Long = 0L

    @Volatile
    private var rssQuestionCooldownUntilMs: Long = 0L

    private val inFlightDetails = ConcurrentHashMap<String, Deferred<ZhihuDetailDocument>>()

    override fun isConfigured(): Boolean =
        hotRssEnabledProvider() || dailyRssEnabledProvider() || isOfficialApiActive()

    fun isOfficialApiActive(): Boolean =
        officialApiEnabledProvider() && accessSecretProvider().trim().isNotBlank()

    fun currentStatusSummary(): ZhihuSourceHealthState {
        if (lastHealthState == ZhihuSourceHealthState.RATE_LIMITED ||
            lastHealthState == ZhihuSourceHealthState.PUBLIC_INSTANCES_UNAVAILABLE ||
            lastHealthState == ZhihuSourceHealthState.NETWORK_ERROR
        ) {
            return lastHealthState
        }
        return when {
            isOfficialApiActive() -> ZhihuSourceHealthState.OFFICIAL_API_READY
            officialApiEnabledProvider() && accessSecretProvider().isBlank() -> ZhihuSourceHealthState.OFFICIAL_API_NOT_CONFIGURED
            else -> ZhihuSourceHealthState.BASIC_AVAILABLE
        }
    }

    fun clearDetailCache() {
        detailCacheStore.clearAll()
        officialDetailCooldownUntilMs = 0L
        rssQuestionCooldownUntilMs = 0L
    }

    private fun officialHeaders(secret: String): Map<String, String> = mapOf(
        "Authorization" to "Bearer ${secret.trim()}",
        "X-Request-Timestamp" to (clockMs() / 1000L).toString(),
        "Content-Type" to "application/json",
    )

    override suspend fun fetchFeed(request: FeedFetchRequest): FeedFetchResult {
        val now = clockMs()
        val mergedById = LinkedHashMap<String, FeedItem>()
        var anyNotModified = false
        var rateLimitedMs = 0L
        val errors = ArrayList<String>()

        // 1. Optional Official API Enhancement Mode (runs first when enabled & configured; falls back cleanly on error)
        if (isOfficialApiActive()) {
            val officialItems = runCatching { fetchOfficialApiFeed(request, now) }.getOrNull()
            if (officialItems != null && officialItems.isNotEmpty()) {
                officialItems.forEach { mergedById[it.globalId] = it }
                lastHealthState = ZhihuSourceHealthState.OFFICIAL_API_READY
            }
        }

        // 2. Free Basic RSS Mode: Zhihu Hot List (30-60 min normal cadence)
        if (hotRssEnabledProvider()) {
            val skipHot = !request.isBackground &&
                !shouldForceSubRoute(lastHotSuccessAtMs, HOT_MIN_INTERVAL_MS, now) &&
                rssHubManager.isRouteWithinRefreshWindow(HOT_ROUTE, HOT_MIN_INTERVAL_MS)
            if (!skipHot) {
                val hotOut = rssHubManager.fetchRoute(
                    routePath = HOT_ROUTE,
                    defaultInstances = RssHubSourceManager.ZHIHU_HOT_INSTANCES,
                    expectedTitleKeyword = "知乎",
                    expectedHostKeyword = "zhihu.com",
                    maxAttempts = 3,
                    forceRefresh = request.etag.isBlank() && lastHotSuccessAtMs == 0L,
                )
                when (hotOut.status) {
                    FeedFetchStatus.SUCCESS -> {
                        lastHotSuccessAtMs = now
                        val hotItems = parseHotRssFeed(hotOut.parsedFeed!!, now)
                        hotItems.forEach { rssItem ->
                            val existing = mergedById[rssItem.globalId]
                            mergedById[rssItem.globalId] = if (existing != null) mergeZhihuQuestion(existing, rssItem) else rssItem
                        }
                    }
                    FeedFetchStatus.NOT_MODIFIED -> {
                        lastHotSuccessAtMs = now
                        anyNotModified = true
                    }
                    FeedFetchStatus.RATE_LIMITED -> {
                        rateLimitedMs = maxOf(rateLimitedMs, hotOut.retryAfterMs)
                        errors += hotOut.errorMessage
                    }
                    else -> errors += hotOut.errorMessage
                }
            }
        }

        // 3. Free Basic RSS Mode: Zhihu Daily (3-6 hour normal cadence; independent from Hot!)
        if (dailyRssEnabledProvider() && rateLimitedMs == 0L) {
            val skipDaily = !shouldForceSubRoute(lastDailySuccessAtMs, DAILY_MIN_INTERVAL_MS, now) &&
                rssHubManager.isRouteWithinRefreshWindow(DAILY_ROUTE, DAILY_MIN_INTERVAL_MS)
            if (!skipDaily) {
                val dailyOut = rssHubManager.fetchRoute(
                    routePath = DAILY_ROUTE,
                    defaultInstances = RssHubSourceManager.ZHIHU_DAILY_INSTANCES,
                    expectedTitleKeyword = "知乎",
                    expectedHostKeyword = "zhihu.com",
                    maxAttempts = 2,
                    forceRefresh = lastDailySuccessAtMs == 0L,
                )
                when (dailyOut.status) {
                    FeedFetchStatus.SUCCESS -> {
                        lastDailySuccessAtMs = now
                        val dailyItems = parseDailyRssFeed(dailyOut.parsedFeed!!, now)
                        dailyItems.forEach { dailyItem ->
                            mergedById.putIfAbsent(dailyItem.globalId, dailyItem)
                            // Seed full Daily body directly into independent detail cache!
                            if (dailyItem.availableBodyHtml.isNotBlank()) {
                                detailCacheStore.putPreservingRicher(buildDetailDocumentFromItem(dailyItem, now))
                            }
                        }
                    }
                    FeedFetchStatus.NOT_MODIFIED -> {
                        lastDailySuccessAtMs = now
                        anyNotModified = true
                    }
                    FeedFetchStatus.RATE_LIMITED -> {
                        rateLimitedMs = maxOf(rateLimitedMs, dailyOut.retryAfterMs)
                        errors += dailyOut.errorMessage
                    }
                    else -> errors += dailyOut.errorMessage
                }
            }
        }

        return when {
            mergedById.isNotEmpty() -> {
                lastHealthState = if (isOfficialApiActive()) {
                    ZhihuSourceHealthState.OFFICIAL_API_READY
                } else {
                    ZhihuSourceHealthState.BASIC_AVAILABLE
                }
                FeedFetchResult(
                    platform = platform,
                    status = FeedFetchStatus.SUCCESS,
                    items = mergedById.values.toList(),
                )
            }
            anyNotModified -> {
                lastHealthState = if (isOfficialApiActive()) {
                    ZhihuSourceHealthState.OFFICIAL_API_READY
                } else {
                    ZhihuSourceHealthState.BASIC_AVAILABLE
                }
                FeedFetchResult(platform = platform, status = FeedFetchStatus.NOT_MODIFIED)
            }
            rateLimitedMs > 0L -> {
                lastHealthState = ZhihuSourceHealthState.RATE_LIMITED
                FeedFetchResult(
                    platform = platform,
                    status = FeedFetchStatus.RATE_LIMITED,
                    retryAfterMs = rateLimitedMs,
                    errorMessage = errors.firstOrNull().orEmpty().ifBlank { "知乎订阅源暂时限流" },
                )
            }
            else -> {
                lastHealthState = if (errors.any { it.contains("连接") || it.contains("超时") }) {
                    ZhihuSourceHealthState.NETWORK_ERROR
                } else {
                    ZhihuSourceHealthState.PUBLIC_INSTANCES_UNAVAILABLE
                }
                FeedFetchResult(
                    platform = platform,
                    status = FeedFetchStatus.FAILED,
                    errorMessage = errors.firstOrNull().orEmpty().ifBlank { "知乎公共订阅实例暂时不可用" },
                )
            }
        }
    }

    override suspend fun searchOnline(query: String, limit: Int): List<FeedItem> {
        if (!isOfficialApiActive()) return emptyList()
        val secret = accessSecretProvider().trim()
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val count = limit.coerceIn(1, 10)
        return runCatching {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = "$BASE_OFFICIAL_API/zhihu_search?Query=$encoded&Count=$count&SortBy=voteup_count"
            val res = ExternalFeedHttp.getText(
                client = officialApiClient,
                url = url,
                extraHeaders = officialHeaders(secret),
                accept = "application/json",
            )
            if (res.code !in 200..299) return emptyList()
            parseOfficialSearchJson(res.body, clockMs())
        }.getOrDefault(emptyList())
    }

    // =========================================================================
    // 3-Tier Zhihu Detail Loading + Multi-Answer Pagination + Coalescing
    // =========================================================================

    /**
     * Step 1 instant snapshot before any network call:
     * returns cached detail immediately if present, otherwise builds an honest non-truncated preview from [item].
     */
    fun getInstantDetailSnapshot(item: FeedItem): ZhihuDetailDocument {
        val base = buildDetailDocumentFromItem(item, clockMs())
        val cached = detailCacheStore.get(base.cacheKey)
        return if (cached != null) {
            com.bilipure.music.core.feed.zhihu.SqliteZhihuDetailCacheStore.mergePreservingRicher(cached, base)
        } else {
            base
        }
    }

    /**
     * Tier 1 -> Tier 2 coalesced detail loader (invoked ONLY on user click, NEVER during feed refresh).
     */
    suspend fun fetchZhihuDetail(
        item: FeedItem,
        forceRefresh: Boolean = false,
    ): ZhihuDetailDocument = withContext(Dispatchers.IO) {
        val now = clockMs()
        val base = buildDetailDocumentFromItem(item, now)
        val cached = detailCacheStore.get(base.cacheKey)

        // Tier 1a: Fresh full cache hit -> return immediately!
        if (!forceRefresh && cached != null && !cached.isExpiredAt(now) &&
            (cached.isNativeFullReadable() || (cached.contentType == FeedContentType.QUESTION && cached.answers.isNotEmpty()))
        ) {
            return@withContext cached
        }

        // Tier 1b: Item itself already contains full body (e.g. Zhihu Daily or full Zhuanlan/Search article)
        if (!forceRefresh && base.contentCompleteness == ZhihuContentCompleteness.FULL &&
            (base.fullHtml.isNotBlank() || base.fullText.isNotBlank())
        ) {
            return@withContext detailCacheStore.putPreservingRicher(base)
        }

        // Request coalescing for identical detail key
        coroutineScope {
            val existingJob = inFlightDetails[base.cacheKey]
            if (existingJob != null && existingJob.isActive) {
                return@coroutineScope existingJob.await()
            }
            val deferred = async {
                try {
                    loadDetailTier2(item, base, cached, now)
                } finally {
                    inFlightDetails.remove(base.cacheKey)
                }
            }
            inFlightDetails[base.cacheKey] = deferred
            deferred.await()
        }
    }

    private suspend fun loadDetailTier2(
        item: FeedItem,
        base: ZhihuDetailDocument,
        cached: ZhihuDetailDocument?,
        now: Long,
    ): ZhihuDetailDocument {
        // Case A: Zhihu Daily missing HTML (e.g., from legacy summary cache) -> re-hydrate from /zhihu/daily
        if (base.contentType == FeedContentType.DAILY && base.fullHtml.isBlank()) {
            val dailyOut = runCatching {
                rssHubManager.fetchRoute(
                    routePath = DAILY_ROUTE,
                    defaultInstances = RssHubSourceManager.ZHIHU_DAILY_INSTANCES,
                    expectedTitleKeyword = "知乎",
                    expectedHostKeyword = "zhihu.com",
                    maxAttempts = 2,
                    forceRefresh = true,
                )
            }.getOrNull()
            if (dailyOut?.status == FeedFetchStatus.SUCCESS && dailyOut.parsedFeed != null) {
                val parsedDaily = parseDailyRssFeed(dailyOut.parsedFeed, now)
                val match = parsedDaily.firstOrNull {
                    it.articleId == base.articleId || it.originalId == item.originalId || it.originalUrl == item.originalUrl
                }
                if (match != null && match.availableBodyHtml.isNotBlank()) {
                    val doc = buildDetailDocumentFromItem(match, now)
                    return detailCacheStore.putPreservingRicher(doc)
                }
            }
        }

        // Case B: Zhihu Question -> Tier 2a Official API `question_answers`, Tier 2b polite RSSHub `/zhihu/question/<id>`
        if (base.contentType == FeedContentType.QUESTION && base.questionId.isNotBlank()) {
            val canonicalQUrl = if (base.questionId.all { it.isDigit() }) {
                "https://www.zhihu.com/question/${base.questionId}"
            } else {
                base.originalUrl
            }

            // Tier 2a: Official Open Platform API `question_answers`
            if (isOfficialApiActive() && now >= officialDetailCooldownUntilMs) {
                val page = runCatching {
                    fetchOfficialQuestionAnswers(
                        questionUrl = canonicalQUrl,
                        offset = 0,
                        limit = 10,
                    )
                }.getOrNull()
                if (page != null) {
                    if (page.httpCode in setOf(403, 412, 429)) {
                        officialDetailCooldownUntilMs = now + DETAIL_BACKOFF_MS
                    }
                    if (page.answers.isNotEmpty()) {
                        val answerItems = page.answers.map {
                            it.toAnswerItem(base.questionId, ZhihuContentSource.OFFICIAL_API_ANSWERS)
                        }
                        val hasFullAnswer = answerItems.any { it.completeness == ZhihuContentCompleteness.FULL }
                        val anyPartial = answerItems.any { it.completeness == ZhihuContentCompleteness.PARTIAL }
                        val overallComp = when {
                            hasFullAnswer -> ZhihuContentCompleteness.FULL
                            anyPartial -> ZhihuContentCompleteness.PARTIAL
                            else -> ZhihuContentCompleteness.SUMMARY
                        }
                        val reason = when (overallComp) {
                            ZhihuContentCompleteness.FULL -> ""
                            ZhihuContentCompleteness.PARTIAL -> "知乎开放平台返回了部分回答正文，完整讨论可在应用内网页继续阅读。"
                            else -> "知乎开放平台当前接口仅返回回答摘要，点击任意回答或底部按钮可在应用内打开知乎原文。"
                        }
                        val enriched = base.copy(
                            answers = answerItems,
                            hasMoreAnswers = !page.isEnd && page.nextOffset.isNotBlank(),
                            nextOffset = page.nextOffset,
                            contentCompleteness = overallComp,
                            contentSource = ZhihuContentSource.OFFICIAL_API_ANSWERS,
                            statusReason = reason,
                            fetchedAtMs = now,
                            expiresAtMs = now + DETAIL_QUESTION_TTL_MS,
                        )
                        return detailCacheStore.putPreservingRicher(enriched)
                    }
                }
            }

            // Tier 2b: Polite RSSHub `/zhihu/question/<id>` attempt (maxAttempts = 1, 30-min cooldown on failure/503)
            if (base.questionId.all { it.isDigit() } && now >= rssQuestionCooldownUntilMs) {
                val rssQ = runCatching {
                    rssHubManager.fetchRoute(
                        routePath = "/zhihu/question/${base.questionId}",
                        defaultInstances = RssHubSourceManager.ZHIHU_HOT_INSTANCES,
                        expectedTitleKeyword = "",
                        expectedHostKeyword = "zhihu.com",
                        maxAttempts = 1,
                        forceRefresh = false,
                    )
                }.getOrNull()
                if (rssQ?.status == FeedFetchStatus.SUCCESS && rssQ.parsedFeed != null) {
                    val rssAnswers = parseQuestionAnswersRssFeed(rssQ.parsedFeed, base.questionId)
                    if (rssAnswers.isNotEmpty()) {
                        val enriched = base.copy(
                            answers = rssAnswers,
                            hasMoreAnswers = false,
                            nextOffset = "",
                            contentCompleteness = ZhihuContentCompleteness.FULL,
                            contentSource = ZhihuContentSource.RSSHUB_QUESTION,
                            statusReason = "",
                            fetchedAtMs = now,
                            expiresAtMs = now + DETAIL_FULL_TTL_MS,
                        )
                        return detailCacheStore.putPreservingRicher(enriched)
                    }
                } else if (rssQ != null && rssQ.status != FeedFetchStatus.NOT_MODIFIED) {
                    // Back off for 30 min so we NEVER spam public instances returning 503/429
                    rssQuestionCooldownUntilMs = now + RSS_QUESTION_COOLDOWN_MS
                }
            }

            // Neither Tier 2a nor Tier 2b returned full answers -> honest SUMMARY status pointing to Tier 3 in-app web reader
            val honestReason = if (isOfficialApiActive()) {
                "当前接口未返回完整回答，可直接在应用内网页继续阅读完整讨论。"
            } else {
                "知乎热榜免费订阅仅提供问题标题与问题简介，未包含下方完整回答；点击下方按钮可直接在 MikuMiku 内置网页阅读全文。"
            }
            val summaryDoc = base.copy(
                contentCompleteness = ZhihuContentCompleteness.SUMMARY,
                statusReason = honestReason,
                fetchedAtMs = now,
                expiresAtMs = now + DETAIL_SUMMARY_TTL_MS,
            )
            return detailCacheStore.putPreservingRicher(summaryDoc)
        }

        // Case C: Standalone Answer / Zhuanlan Article (already has whatever upstream provided, never truncated)
        val fallbackReason = when (base.contentCompleteness) {
            ZhihuContentCompleteness.FULL -> ""
            ZhihuContentCompleteness.PARTIAL -> "上游来源仅返回部分正文，点击下方按钮可在应用内打开知乎原文阅读全部内容。"
            ZhihuContentCompleteness.LOGIN_REQUIRED -> "该内容在知乎需要登录后查看，可在应用内官方网页完成登录阅读。"
            ZhihuContentCompleteness.RESTRICTED -> "知乎公开接口暂限制直接访问此内容，可在应用内官方网页继续阅读。"
            else -> "当前来源仅提供公开摘要，点击下方按钮可在应用内打开知乎官方网页阅读全文。"
        }
        val finalDoc = base.copy(
            statusReason = base.statusReason.ifBlank { fallbackReason },
            fetchedAtMs = now,
            expiresAtMs = now + if (base.contentCompleteness == ZhihuContentCompleteness.FULL) DETAIL_FULL_TTL_MS else DETAIL_SUMMARY_TTL_MS,
        )
        return detailCacheStore.putPreservingRicher(
            if (cached != null) {
                com.bilipure.music.core.feed.zhihu.SqliteZhihuDetailCacheStore.mergePreservingRicher(cached, finalDoc)
            } else {
                finalDoc
            }
        )
    }

    /**
     * Loads the next page of answers for a Zhihu question using Official API `Offset` / `Limit`.
     */
    suspend fun loadMoreQuestionAnswers(currentDoc: ZhihuDetailDocument): ZhihuDetailDocument = withContext(Dispatchers.IO) {
        if (!currentDoc.hasMoreAnswers || !isOfficialApiActive()) return@withContext currentDoc
        val now = clockMs()
        if (now < officialDetailCooldownUntilMs) return@withContext currentDoc
        val offsetInt = currentDoc.nextOffset.toIntOrNull() ?: currentDoc.answers.size
        val questionUrl = if (currentDoc.questionId.all { it.isDigit() } && currentDoc.questionId.isNotBlank()) {
            "https://www.zhihu.com/question/${currentDoc.questionId}"
        } else {
            currentDoc.originalUrl
        }
        val page = runCatching {
            fetchOfficialQuestionAnswers(questionUrl = questionUrl, offset = offsetInt, limit = 10)
        }.getOrNull() ?: return@withContext currentDoc

        if (page.httpCode in setOf(403, 412, 429)) {
            officialDetailCooldownUntilMs = now + DETAIL_BACKOFF_MS
            return@withContext currentDoc
        }
        val newItems = page.answers.map {
            it.toAnswerItem(currentDoc.questionId, ZhihuContentSource.OFFICIAL_API_ANSWERS)
        }
        val existingIds = currentDoc.answers.map { it.answerId.ifBlank { it.contentToken } }.toHashSet()
        val appended = newItems.filter { it.answerId.ifBlank { it.contentToken } !in existingIds }
        val mergedAnswers = currentDoc.answers + appended
        val updated = currentDoc.copy(
            answers = mergedAnswers,
            hasMoreAnswers = !page.isEnd && page.nextOffset.isNotBlank() && appended.isNotEmpty(),
            nextOffset = page.nextOffset,
            fetchedAtMs = now,
        )
        detailCacheStore.putPreservingRicher(updated)
    }

    override suspend fun fetchDetail(item: FeedItem): FeedDetailResult {
        val doc = fetchZhihuDetail(item)
        val rawRich = doc.fullHtml.ifBlank { doc.fullText }
        val (richBlocks, imgs) = ZhihuHtmlBlockParser.parseRichBlocks(rawRich)
        val compatBlocks = ArrayList<BiliArticleBlock>()
        if (doc.fullHtml.isBlank() && doc.imageUrls.isNotEmpty()) {
            compatBlocks += BiliArticleBlock.Image(doc.imageUrls.first())
        }
        richBlocks.forEach { rb ->
            when (rb) {
                is ZhihuRichBlock.Heading -> compatBlocks += BiliArticleBlock.Heading(rb.text)
                is ZhihuRichBlock.Paragraph -> compatBlocks += BiliArticleBlock.Paragraph(rb.plainText)
                is ZhihuRichBlock.Quote -> compatBlocks += BiliArticleBlock.Quote(rb.text)
                is ZhihuRichBlock.ListItem -> {
                    val pfx = if (rb.ordered) "${rb.index}. " else "• "
                    compatBlocks += BiliArticleBlock.Paragraph(pfx + rb.plainText)
                }
                is ZhihuRichBlock.CodeBlock -> compatBlocks += BiliArticleBlock.Quote(rb.code)
                is ZhihuRichBlock.Image -> compatBlocks += BiliArticleBlock.Image(rb.url, rb.caption)
                ZhihuRichBlock.Divider -> compatBlocks += BiliArticleBlock.Divider
            }
        }
        if (compatBlocks.isEmpty() && doc.summary.isNotBlank()) {
            compatBlocks += BiliArticleBlock.Paragraph(doc.summary)
        }
        doc.answers.forEachIndexed { idx, ans ->
            val head = buildString {
                append("回答 ${idx + 1}")
                if (ans.authorName.isNotBlank()) append(" · ${ans.authorName}")
                ans.voteCount?.takeIf { it > 0L }?.let { append(" · $it 赞同") }
                if (ans.completeness != ZhihuContentCompleteness.FULL) append(" · ${ans.completeness.labelZh}")
            }
            compatBlocks += BiliArticleBlock.Heading(head)
            val body = ans.bestBodyText()
            if (body.isNotBlank()) compatBlocks += BiliArticleBlock.Paragraph(body)
        }
        val allImgs = (doc.imageUrls + imgs + doc.answers.flatMap { it.imageUrls }).distinct()
        return FeedDetailResult(
            item = item.copy(
                fullText = doc.fullText,
                availableBodyHtml = doc.fullHtml,
                contentCompleteness = doc.contentCompleteness.id,
                contentSource = doc.contentSource.id,
            ),
            blocks = compatBlocks,
            originImages = allImgs,
            originalUrl = doc.originalUrl.ifBlank { item.originalUrl },
            isSummaryOnly = !doc.isNativeFullReadable(),
            zhihuDetail = doc,
        )
    }

    internal fun buildDetailDocumentFromItem(item: FeedItem, nowMs: Long): ZhihuDetailDocument {
        val qId = item.questionId.ifBlank { extractZhihuQuestionId(item.originalUrl).orEmpty() }
            .ifBlank { if (item.contentType == FeedContentType.QUESTION) item.originalId else "" }
        val aId = item.answerId.ifBlank { extractZhihuAnswerId(item.originalUrl).orEmpty() }
            .ifBlank { if (item.contentType == FeedContentType.ANSWER) item.originalId else "" }
        val artId = item.articleId.ifBlank {
            extractZhihuDailyId(item.originalUrl)
                ?: extractZhihuArticleId(item.originalUrl)
                ?: if (item.contentType == FeedContentType.DAILY || item.contentType == FeedContentType.ARTICLE) item.originalId else ""
        }
        val cacheKey = ZhihuDetailDocument.buildCacheKey(
            contentType = item.contentType,
            questionId = qId,
            answerId = aId,
            articleId = artId,
            fallbackOriginalId = item.originalId,
        )
        val fullHtml = item.availableBodyHtml
        val fullText = item.fullText.ifBlank {
            if (fullHtml.isNotBlank()) ZhihuHtmlBlockParser.htmlToFullPlainText(fullHtml) else ""
        }
        val completeness = if (item.contentCompleteness.isNotBlank()) {
            ZhihuContentCompleteness.fromId(item.contentCompleteness)
        } else {
            when {
                item.contentType == FeedContentType.DAILY && fullHtml.isNotBlank() -> ZhihuContentCompleteness.FULL
                item.contentType == FeedContentType.ARTICLE && fullHtml.isNotBlank() -> ZhihuContentCompleteness.FULL
                else -> ZhihuContentCompleteness.SUMMARY
            }
        }
        val source = if (item.contentSource.isNotBlank()) {
            ZhihuContentSource.fromId(item.contentSource)
        } else {
            when (item.contentType) {
                FeedContentType.DAILY -> ZhihuContentSource.RSSHUB_DAILY
                FeedContentType.QUESTION -> ZhihuContentSource.RSSHUB_HOT
                else -> ZhihuContentSource.UNKNOWN
            }
        }
        return ZhihuDetailDocument(
            cacheKey = cacheKey,
            title = item.title,
            summary = item.summary,
            fullText = fullText,
            fullHtml = fullHtml,
            originalUrl = item.originalUrl,
            questionId = qId,
            answerId = aId,
            articleId = artId,
            authorName = item.authorName,
            authorAvatar = item.authorAvatar,
            imageUrls = item.allDisplayImages(),
            voteCount = item.likeCount,
            commentCount = item.commentCount,
            publishTimeSec = item.publishTimeSec,
            updatedTimeSec = item.updatedTimeSec,
            contentType = item.contentType,
            contentCompleteness = completeness,
            contentSource = source,
            fetchedAtMs = nowMs,
            expiresAtMs = nowMs + if (completeness == ZhihuContentCompleteness.FULL) DETAIL_FULL_TTL_MS else DETAIL_SUMMARY_TTL_MS,
        )
    }

    /**
     * Settings -> 「测试知乎连接」: verifies the user's Official Access Secret using `zhihu_search` (`Count=1`).
     */
    suspend fun testOfficialApiConnection(secretOverride: String? = null): ZhihuConnectionTestResult = withContext(Dispatchers.IO) {
        val secret = (secretOverride ?: accessSecretProvider()).trim()
        if (secret.isBlank()) {
            return@withContext ZhihuConnectionTestResult(
                ok = false,
                errorKind = ZhihuApiErrorKind.MISSING_KEY,
                message = "未填写 Access Secret（当前免费基础订阅模式可正常使用热榜与日报）",
            )
        }
        try {
            val encoded = URLEncoder.encode("科技", "UTF-8")
            val url = "$BASE_OFFICIAL_API/zhihu_search?Query=$encoded&Count=1&SortBy=relevance"
            val res = ExternalFeedHttp.getText(
                client = officialApiClient,
                url = url,
                extraHeaders = officialHeaders(secret),
                accept = "application/json",
            )
            classifyOfficialHttpResponse(res.code, res.body)
        } catch (e: IOException) {
            ZhihuConnectionTestResult(
                ok = false,
                errorKind = ZhihuApiErrorKind.NETWORK_ERROR,
                message = "网络连接异常：${e.message ?: "请检查网络"}",
            )
        } catch (e: Exception) {
            ZhihuConnectionTestResult(
                ok = false,
                errorKind = ZhihuApiErrorKind.PARSE_ERROR,
                message = "响应解析异常：${e.message ?: "未知错误"}",
            )
        }
    }

    internal fun classifyOfficialHttpResponse(httpCode: Int, body: String): ZhihuConnectionTestResult {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
        val apiCode = optInt(root, "Code", "code")
        val apiMsg = optString(root, "Message", "message")
        val lowerMsg = apiMsg.lowercase(Locale.ROOT)
        return when {
            httpCode == 401 || httpCode == 403 || apiCode == 401 || lowerMsg.contains("unauthorized") || (lowerMsg.contains("invalid") && lowerMsg.contains("secret")) ->
                ZhihuConnectionTestResult(false, ZhihuApiErrorKind.INVALID_KEY, "密钥无效或已失效（HTTP $httpCode ${apiMsg.take(60)}）")
            httpCode == 402 || lowerMsg.contains("quota") || lowerMsg.contains("额度") || lowerMsg.contains("余额") ->
                ZhihuConnectionTestResult(false, ZhihuApiErrorKind.QUOTA_EXCEEDED, "官方 API 额度已耗尽（${apiMsg.ifBlank { "HTTP $httpCode" }}）")
            httpCode == 400 || apiCode == 400 ->
                ZhihuConnectionTestResult(false, ZhihuApiErrorKind.BAD_PARAMS, "请求参数错误：${apiMsg.ifBlank { "HTTP 400" }}")
            httpCode == 429 || apiCode == 429 ->
                ZhihuConnectionTestResult(false, ZhihuApiErrorKind.RATE_LIMITED, "接口触发频率限制 (HTTP 429)，请稍后再试")
            httpCode !in 200..299 ->
                ZhihuConnectionTestResult(false, ZhihuApiErrorKind.NETWORK_ERROR, "服务端异常 (HTTP $httpCode)")
            root == null ->
                ZhihuConnectionTestResult(false, ZhihuApiErrorKind.PARSE_ERROR, "返回的 JSON 格式无效")
            apiCode != null && apiCode != 0 && apiCode != 200 ->
                ZhihuConnectionTestResult(false, ZhihuApiErrorKind.BAD_PARAMS, "接口返回错误码 $apiCode：$apiMsg")
            else -> {
                val items = parseOfficialSearchJson(body, clockMs())
                ZhihuConnectionTestResult(
                    ok = true,
                    errorKind = ZhihuApiErrorKind.NONE,
                    message = "连接成功！知乎官方 API 增强模式可用（返回 ${items.size} 条验证数据）",
                    sampleCount = items.size,
                )
            }
        }
    }

    // =========================================================================
    // RSSHub Parsers (Zero Self-Truncation: Summary Separated from Full Content)
    // =========================================================================

    internal fun parseHotRssFeed(feed: ParsedRssFeed, nowMs: Long): List<FeedItem> {
        val out = ArrayList<FeedItem>(feed.entries.size)
        feed.entries.forEachIndexed { idx, entry ->
            val title = entry.title.trim()
            if (title.isBlank()) return@forEachIndexed
            val link = ExternalFeedHttp.canonicalizeUrl(entry.link.ifBlank { entry.guid })
            val questionId = extractZhihuQuestionId(link.ifBlank { entry.guid })
                ?: ExternalFeedHttp.stableOriginId(link.ifBlank { title })
            val canonicalLink = if (questionId.all { it.isDigit() }) {
                "https://www.zhihu.com/question/$questionId"
            } else {
                link
            }

            val rawDesc = entry.contentEncodedHtml.ifBlank { entry.descriptionHtml }
            // Preserve the FULL untruncated question description (even when > 240 or 1,000+ chars!)
            val fullSanitizedHtml = if (rawDesc.contains('<') && rawDesc.contains('>')) {
                ZhihuHtmlBlockParser.sanitizePreservingFullContent(rawDesc)
            } else {
                ""
            }
            val fullDescText = stripTrailingBareUrls(
                if (fullSanitizedHtml.isNotBlank()) {
                    ZhihuHtmlBlockParser.htmlToFullPlainText(fullSanitizedHtml)
                } else {
                    FeedHtmlSanitizer.stripHtmlToFullPlainText(rawDesc)
                }
            )
            // Compact summary strictly for list card display (160 chars)
            val cardSummary = buildFeedCardSummary(fullDescText)

            val htmlImages = ZhihuHtmlBlockParser.extractAllImageUrls(rawDesc, limit = 20)
            val cover = entry.enclosureUrl.takeIf { it.isNotBlank() }
                ?: entry.coverUrl.takeIf { it.isNotBlank() }
                ?: entry.mediaImageUrls.firstOrNull().orEmpty()
                    .ifBlank { htmlImages.firstOrNull().orEmpty() }
            val allImgs = buildList {
                if (cover.isNotBlank()) add(cover)
                addAll(entry.mediaImageUrls)
                addAll(htmlImages)
            }.distinct().take(20)

            val author = normalizeZhihuAuthor(entry.author, fallback = "知乎热榜")

            out += FeedItem(
                globalId = FeedItem.makeGlobalId(FeedPlatform.ZHIHU, FeedContentType.QUESTION, questionId),
                platform = FeedPlatform.ZHIHU,
                originalId = questionId,
                contentType = FeedContentType.QUESTION,
                authorName = author,
                authorAvatar = "",
                authorId = "",
                title = title,
                summary = cardSummary,
                availableBodyHtml = fullSanitizedHtml,
                fullText = fullDescText,
                // Honest: /zhihu/hot only supplies the question description, NEVER the answers underneath!
                contentCompleteness = ZhihuContentCompleteness.SUMMARY.id,
                contentSource = ZhihuContentSource.RSSHUB_HOT.id,
                questionId = questionId,
                coverUrl = cover,
                imageUrls = allImgs,
                publishTimeSec = entry.pubDateSec,
                updatedTimeSec = entry.updatedDateSec,
                originalUrl = canonicalLink,
                viewCount = null,
                likeCount = null,
                favoriteCount = null,
                commentCount = null,
                heatRank = idx + 1,
                rawCategory = "知乎热榜",
                tags = listOf("知乎", "知乎热榜"),
                ingestedAtMs = nowMs,
                expiresAtMs = nowMs + 6L * 3600_000L,
                capabilities = capabilities.copy(supportsFullBody = false),
            )
        }
        return out
    }

    internal fun parseDailyRssFeed(feed: ParsedRssFeed, nowMs: Long): List<FeedItem> {
        val out = ArrayList<FeedItem>(feed.entries.size)
        for (entry in feed.entries) {
            val title = entry.title.trim()
            if (title.isBlank()) continue
            val link = ExternalFeedHttp.canonicalizeUrl(entry.link.ifBlank { entry.guid })
            val storyId = extractZhihuDailyId(link.ifBlank { entry.guid })
                ?: ExternalFeedHttp.stableOriginId(link.ifBlank { title })

            val richHtml = entry.contentEncodedHtml.ifBlank { entry.descriptionHtml }
            val sanitizedHtml = ZhihuHtmlBlockParser.sanitizePreservingFullContent(richHtml)
            val fullPlainText = ZhihuHtmlBlockParser.htmlToFullPlainText(sanitizedHtml.ifBlank { richHtml })
            val cardSummary = buildFeedCardSummary(fullPlainText)
            val htmlImages = ZhihuHtmlBlockParser.extractAllImageUrls(richHtml, limit = 60)
            val cover = entry.enclosureUrl.takeIf { it.isNotBlank() }
                ?: entry.coverUrl.takeIf { it.isNotBlank() }
                ?: htmlImages.firstOrNull().orEmpty()
            val allImgs = buildList {
                if (cover.isNotBlank()) add(cover)
                addAll(htmlImages)
            }.distinct().take(60)

            val author = normalizeZhihuAuthor(entry.author, fallback = "知乎日报")
            val hasFull = sanitizedHtml.isNotBlank() || fullPlainText.isNotBlank()

            out += FeedItem(
                globalId = FeedItem.makeGlobalId(FeedPlatform.ZHIHU, FeedContentType.DAILY, storyId),
                platform = FeedPlatform.ZHIHU,
                originalId = storyId,
                contentType = FeedContentType.DAILY,
                authorName = author,
                authorAvatar = "",
                authorId = "",
                title = title,
                summary = cardSummary,
                availableBodyHtml = sanitizedHtml,
                fullText = fullPlainText,
                contentCompleteness = if (hasFull) ZhihuContentCompleteness.FULL.id else ZhihuContentCompleteness.SUMMARY.id,
                contentSource = ZhihuContentSource.RSSHUB_DAILY.id,
                articleId = storyId,
                coverUrl = cover,
                imageUrls = allImgs,
                publishTimeSec = entry.pubDateSec,
                updatedTimeSec = entry.updatedDateSec,
                originalUrl = link,
                viewCount = null,
                likeCount = null,
                favoriteCount = null,
                commentCount = null,
                heatRank = null,
                rawCategory = "知乎日报",
                tags = listOf("知乎", "知乎日报"),
                ingestedAtMs = nowMs,
                expiresAtMs = nowMs + 24L * 3600_000L,
                capabilities = capabilities.copy(supportsFullBody = hasFull),
            )
        }
        return out
    }

    internal fun parseZhuanlanRssFeed(feed: ParsedRssFeed, nowMs: Long): List<FeedItem> {
        val out = ArrayList<FeedItem>(feed.entries.size)
        for (entry in feed.entries) {
            val title = entry.title.trim()
            if (title.isBlank()) continue
            val link = ExternalFeedHttp.canonicalizeUrl(entry.link.ifBlank { entry.guid })
            val articleId = extractZhihuArticleId(link.ifBlank { entry.guid })
                ?: ExternalFeedHttp.stableOriginId(link.ifBlank { title })
            val richHtml = entry.contentEncodedHtml.ifBlank { entry.descriptionHtml }
            val sanitizedHtml = ZhihuHtmlBlockParser.sanitizePreservingFullContent(richHtml)
            val fullText = ZhihuHtmlBlockParser.htmlToFullPlainText(sanitizedHtml.ifBlank { richHtml })
            val htmlImages = ZhihuHtmlBlockParser.extractAllImageUrls(richHtml, limit = 60)
            val cover = entry.enclosureUrl.takeIf { it.isNotBlank() }
                ?: entry.coverUrl.takeIf { it.isNotBlank() }
                ?: htmlImages.firstOrNull().orEmpty()
            val allImgs = (listOfNotNull(cover.takeIf { it.isNotBlank() }) + htmlImages).distinct().take(60)
            val hasFull = sanitizedHtml.isNotBlank() || fullText.isNotBlank()

            out += FeedItem(
                globalId = FeedItem.makeGlobalId(FeedPlatform.ZHIHU, FeedContentType.ARTICLE, articleId),
                platform = FeedPlatform.ZHIHU,
                originalId = articleId,
                contentType = FeedContentType.ARTICLE,
                authorName = normalizeZhihuAuthor(entry.author, fallback = "知乎专栏"),
                title = title,
                summary = buildFeedCardSummary(fullText),
                availableBodyHtml = sanitizedHtml,
                fullText = fullText,
                contentCompleteness = if (hasFull) ZhihuContentCompleteness.FULL.id else ZhihuContentCompleteness.SUMMARY.id,
                contentSource = ZhihuContentSource.RSSHUB_ZHUANLAN.id,
                articleId = articleId,
                coverUrl = cover,
                imageUrls = allImgs,
                publishTimeSec = entry.pubDateSec,
                updatedTimeSec = entry.updatedDateSec,
                originalUrl = link,
                rawCategory = "知乎专栏",
                tags = listOf("知乎", "知乎专栏"),
                ingestedAtMs = nowMs,
                expiresAtMs = nowMs + 24L * 3600_000L,
                capabilities = capabilities.copy(supportsFullBody = hasFull),
            )
        }
        return out
    }

    internal fun parseQuestionAnswersRssFeed(feed: ParsedRssFeed, questionId: String): List<ZhihuAnswerItem> {
        val out = ArrayList<ZhihuAnswerItem>(feed.entries.size)
        for (entry in feed.entries) {
            val link = ExternalFeedHttp.canonicalizeUrl(entry.link.ifBlank { entry.guid })
            val richHtml = entry.contentEncodedHtml.ifBlank { entry.descriptionHtml }
            val sanitizedHtml = ZhihuHtmlBlockParser.sanitizePreservingFullContent(richHtml)
            val fullText = ZhihuHtmlBlockParser.htmlToFullPlainText(sanitizedHtml.ifBlank { richHtml })
            if (fullText.isBlank() && sanitizedHtml.isBlank()) continue
            val ansId = extractZhihuAnswerId(link) ?: ExternalFeedHttp.stableOriginId(link.ifBlank { fullText.take(40) })
            val imgs = ZhihuHtmlBlockParser.extractAllImageUrls(richHtml, limit = 40)
            out += ZhihuAnswerItem(
                answerId = ansId,
                questionId = questionId,
                contentToken = ansId,
                contentType = "answer",
                authorName = normalizeZhihuAuthor(entry.author, fallback = "知乎答主"),
                summary = buildFeedCardSummary(fullText),
                fullText = fullText,
                fullHtml = sanitizedHtml,
                imageUrls = imgs,
                createdTimeSec = entry.pubDateSec,
                updatedTimeSec = entry.updatedDateSec,
                originalUrl = link,
                completeness = ZhihuContentCompleteness.FULL,
                contentSource = ZhihuContentSource.RSSHUB_QUESTION,
            )
        }
        return out
    }

    // =========================================================================
    // Official Zhihu Open Platform API Parsers (ZERO 240/480 Self-Truncation!)
    // =========================================================================

    private suspend fun fetchOfficialApiFeed(request: FeedFetchRequest, nowMs: Long): List<FeedItem> {
        val secret = accessSecretProvider().trim()
        if (secret.isBlank()) return emptyList()
        val out = LinkedHashMap<String, FeedItem>()
        if (request.topic in setOf(ArticleTopicTab.ALL, ArticleTopicTab.HOT_LIST, ArticleTopicTab.QA)) {
            val res = ExternalFeedHttp.getText(
                client = officialApiClient,
                url = "$BASE_OFFICIAL_API/hot_list?limit=30",
                extraHeaders = officialHeaders(secret),
                accept = "application/json",
            )
            if (res.code in 200..299) {
                parseOfficialHotListJson(res.body, nowMs).forEach { out[it.globalId] = it }
            }
        }
        val query = topicToOfficialQuery(request.topic)
        if (query.isNotBlank() && out.size < 10) {
            searchOnline(query, limit = 10).forEach { out.putIfAbsent(it.globalId, it) }
        }
        return out.values.toList()
    }

    suspend fun fetchOfficialQuestionAnswers(
        questionUrl: String,
        offset: Int = 0,
        limit: Int = 10,
    ): ZhihuAnswersPage? {
        if (!isOfficialApiActive()) return null
        val secret = accessSecretProvider().trim()
        val encodedUrl = URLEncoder.encode(questionUrl.trim(), "UTF-8")
        val safeLimit = limit.coerceIn(1, 10)
        val url = "$BASE_OFFICIAL_API/question_answers?QuestionUrl=$encodedUrl&Offset=${offset.coerceAtLeast(0)}&Limit=$safeLimit"
        val res = ExternalFeedHttp.getText(
            client = officialApiClient,
            url = url,
            extraHeaders = officialHeaders(secret),
            accept = "application/json",
        )
        if (res.code !in 200..299) {
            return ZhihuAnswersPage(
                answers = emptyList(),
                isEnd = true,
                nextOffset = "",
                httpCode = res.code,
                errorReason = "HTTP ${res.code}",
            )
        }
        return parseOfficialQuestionAnswersJson(res.body).copy(httpCode = res.code)
    }

    /**
     * Parses `zhihu_search` official response WITHOUT truncating `Content` / `ContentHtml` / `ContentText`!
     */
    internal fun parseOfficialSearchJson(body: String, nowMs: Long): List<FeedItem> {
        val itemsArr = extractDataItemsArray(body) ?: return emptyList()
        val out = ArrayList<FeedItem>(itemsArr.size)
        for (el in itemsArr) {
            val obj = el as? JsonObject ?: continue
            val rawTitle = optString(obj, "Title", "title")
            val cleanTitle = FeedHtmlSanitizer.stripHtmlToPlainText(rawTitle, maxChars = 140)

            // Strictly separate full-body fields from summary-only fields!
            val rawFullHtmlField = optString(obj, "ContentHtml", "content_html", "Content", "content")
            val rawFullTextField = optString(obj, "ContentText", "content_text", "FullText", "full_text")
            val rawSummaryField = optString(obj, "Summary", "summary", "Excerpt", "excerpt")
            val explicitTruncated = optBool(obj, "IsTruncated", "is_truncated", "Truncated", "truncated") == true

            val sanitizedHtml = when {
                rawFullHtmlField.contains('<') && rawFullHtmlField.contains('>') ->
                    ZhihuHtmlBlockParser.sanitizePreservingFullContent(rawFullHtmlField)
                rawFullTextField.contains('<') && rawFullTextField.contains('>') ->
                    ZhihuHtmlBlockParser.sanitizePreservingFullContent(rawFullTextField)
                else -> ""
            }
            val fullText = when {
                sanitizedHtml.isNotBlank() -> ZhihuHtmlBlockParser.htmlToFullPlainText(sanitizedHtml)
                rawFullTextField.isNotBlank() -> FeedHtmlSanitizer.stripHtmlToFullPlainText(rawFullTextField)
                rawFullHtmlField.isNotBlank() -> FeedHtmlSanitizer.stripHtmlToFullPlainText(rawFullHtmlField)
                else -> FeedHtmlSanitizer.stripHtmlToFullPlainText(rawSummaryField)
            }
            val cardSummary = buildFeedCardSummary(
                if (rawSummaryField.isNotBlank()) FeedHtmlSanitizer.stripHtmlToFullPlainText(rawSummaryField) else fullText
            )
            if (cleanTitle.isBlank() && fullText.isBlank()) continue

            val rawUrl = ExternalFeedHttp.canonicalizeUrl(optString(obj, "Url", "url", "QuestionUrl", "question_url"))
            val token = optString(obj, "ContentToken", "content_token", "ContentId", "id")
            val rawType = optString(obj, "ContentType", "content_type", "type").lowercase(Locale.ROOT)
            val questionId = extractZhihuQuestionId(rawUrl).orEmpty()
            val answerId = extractZhihuAnswerId(rawUrl).orEmpty()
            val articleId = extractZhihuArticleId(rawUrl).orEmpty()

            val (contentType, origId) = when {
                rawType.contains("answer") || answerId.isNotBlank() ->
                    FeedContentType.ANSWER to (answerId.ifBlank { token.ifBlank { ExternalFeedHttp.stableOriginId(rawUrl.ifBlank { cleanTitle }) } })
                rawType.contains("article") || articleId.isNotBlank() ->
                    FeedContentType.ARTICLE to (articleId.ifBlank { token.ifBlank { ExternalFeedHttp.stableOriginId(rawUrl.ifBlank { cleanTitle }) } })
                questionId.isNotBlank() ->
                    FeedContentType.QUESTION to questionId
                else ->
                    FeedContentType.QUESTION to (token.ifBlank { ExternalFeedHttp.stableOriginId(rawUrl.ifBlank { cleanTitle }) })
            }

            // Truthful completeness: derived from upstream field provenance & truncation signals, NEVER guessed by length!
            val completeness = classifyUpstreamCompleteness(
                hasExplicitFullField = rawFullHtmlField.isNotBlank() || rawFullTextField.isNotBlank(),
                hasOnlySummaryField = rawFullHtmlField.isBlank() && rawFullTextField.isBlank() && rawSummaryField.isNotBlank(),
                bodyText = fullText,
                explicitTruncated = explicitTruncated,
                isQuestionContainer = contentType == FeedContentType.QUESTION,
            )

            val voteUp = optLong(obj, "VoteUpCount", "voteup_count", "VoteupCount", "like_count")
            val comments = optLong(obj, "CommentCount", "comment_count", "AnswerCount")
            val authorObj = optObj(obj, "Author", "author")
            val authorName = normalizeZhihuAuthor(
                optString(obj, "AuthorName", "author_name")
                    .ifBlank { authorObj?.let { optString(it, "Name", "name") }.orEmpty() },
                fallback = "知乎",
            )
            val authorAvatar = SafeRssParser.normalizeImageUrl(
                optString(obj, "AuthorAvatar", "author_avatar")
                    .ifBlank { authorObj?.let { optString(it, "AvatarUrl", "avatar_url", "Avatar") }.orEmpty() }
            )
            val htmlImgs = ZhihuHtmlBlockParser.extractAllImageUrls(rawFullHtmlField.ifBlank { rawFullTextField }, limit = 40)
            val cover = SafeRssParser.normalizeImageUrl(optString(obj, "Thumbnail", "thumbnail", "CoverUrl", "cover_url"))
                .ifBlank { htmlImgs.firstOrNull().orEmpty() }
            val allImgs = (listOfNotNull(cover.takeIf { it.isNotBlank() }) + htmlImgs).distinct().take(40)
            val createdSec = optLong(obj, "CreatedTime", "created_time", "EditTime", "updated_time") ?: 0L
            val updatedSec = optLong(obj, "UpdatedTime", "updated_time", "EditTime") ?: createdSec

            out += FeedItem(
                globalId = FeedItem.makeGlobalId(FeedPlatform.ZHIHU, contentType, origId),
                platform = FeedPlatform.ZHIHU,
                originalId = origId,
                contentType = contentType,
                authorName = authorName,
                authorAvatar = authorAvatar,
                title = cleanTitle.ifBlank { cardSummary.take(42) },
                summary = cardSummary,
                availableBodyHtml = sanitizedHtml,
                fullText = fullText,
                contentCompleteness = completeness.id,
                contentSource = ZhihuContentSource.OFFICIAL_API_SEARCH.id,
                questionId = questionId,
                answerId = answerId,
                articleId = articleId,
                coverUrl = cover,
                imageUrls = allImgs,
                publishTimeSec = createdSec,
                updatedTimeSec = updatedSec,
                originalUrl = rawUrl,
                viewCount = null,
                likeCount = voteUp,
                favoriteCount = null,
                commentCount = comments,
                rawCategory = "知乎搜索",
                tags = listOf("知乎", "官方搜索"),
                ingestedAtMs = nowMs,
                expiresAtMs = nowMs + 12L * 3600_000L,
                capabilities = capabilities.copy(supportsFullBody = completeness == ZhihuContentCompleteness.FULL),
            )
        }
        return out
    }

    /**
     * Parses `question_answers` official response WITHOUT truncating at 480 chars!
     * Strictly separates full `Content` / `ContentHtml` / `ContentText` from `Summary` / `Excerpt`.
     */
    internal fun parseOfficialQuestionAnswersJson(body: String): ZhihuAnswersPage {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return ZhihuAnswersPage(emptyList(), isEnd = true, nextOffset = "")
        val dataObj = optObj(root, "Data", "data") ?: root
        val pagingObj = optObj(dataObj, "Paging", "paging")
        val isEnd = optBool(pagingObj, "IsEnd", "is_end") ?: true
        val nextOffset = optString(pagingObj, "NextOffset", "next_offset")
        val itemsArr = extractDataItemsArray(body) ?: return ZhihuAnswersPage(emptyList(), isEnd, nextOffset)

        val out = ArrayList<ZhihuOfficialAnswer>(itemsArr.size)
        for (el in itemsArr) {
            val obj = el as? JsonObject ?: continue
            val rawFullHtml = optString(obj, "ContentHtml", "content_html", "Content", "content")
            val rawFullText = optString(obj, "ContentText", "content_text", "FullText", "full_text")
            val rawSummary = optString(obj, "Summary", "summary", "Excerpt", "excerpt")
            val explicitTruncated = optBool(obj, "IsTruncated", "is_truncated", "Truncated", "truncated") == true

            val sanitizedHtml = when {
                rawFullHtml.contains('<') && rawFullHtml.contains('>') ->
                    ZhihuHtmlBlockParser.sanitizePreservingFullContent(rawFullHtml)
                rawFullText.contains('<') && rawFullText.contains('>') ->
                    ZhihuHtmlBlockParser.sanitizePreservingFullContent(rawFullText)
                else -> ""
            }
            val fullText = when {
                sanitizedHtml.isNotBlank() -> ZhihuHtmlBlockParser.htmlToFullPlainText(sanitizedHtml)
                rawFullText.isNotBlank() -> FeedHtmlSanitizer.stripHtmlToFullPlainText(rawFullText)
                rawFullHtml.isNotBlank() -> FeedHtmlSanitizer.stripHtmlToFullPlainText(rawFullHtml)
                else -> FeedHtmlSanitizer.stripHtmlToFullPlainText(rawSummary)
            }
            val summaryClean = if (rawSummary.isNotBlank()) {
                FeedHtmlSanitizer.stripHtmlToFullPlainText(rawSummary)
            } else {
                buildFeedCardSummary(fullText)
            }

            val token = optString(obj, "ContentToken", "content_token", "Id", "id")
            val url = ExternalFeedHttp.canonicalizeUrl(optString(obj, "Url", "url"))
            if (fullText.isBlank() && summaryClean.isBlank() && token.isBlank() && url.isBlank()) continue

            val completeness = classifyUpstreamCompleteness(
                hasExplicitFullField = rawFullHtml.isNotBlank() || rawFullText.isNotBlank(),
                hasOnlySummaryField = rawFullHtml.isBlank() && rawFullText.isBlank() && rawSummary.isNotBlank(),
                bodyText = fullText,
                explicitTruncated = explicitTruncated,
                isQuestionContainer = false,
            )

            val authorObj = optObj(obj, "Author", "author")
            val authorName = normalizeZhihuAuthor(
                optString(obj, "AuthorName", "author_name")
                    .ifBlank { authorObj?.let { optString(it, "Name", "name") }.orEmpty() },
                fallback = "",
            )
            val authorAvatar = SafeRssParser.normalizeImageUrl(
                optString(obj, "AuthorAvatar", "author_avatar")
                    .ifBlank { authorObj?.let { optString(it, "AvatarUrl", "avatar_url", "Avatar") }.orEmpty() }
            )
            val authorHeadline = optString(obj, "AuthorHeadline", "author_headline")
                .ifBlank { authorObj?.let { optString(it, "Headline", "headline") }.orEmpty() }
            val imgs = ZhihuHtmlBlockParser.extractAllImageUrls(rawFullHtml.ifBlank { rawFullText }, limit = 40)

            out += ZhihuOfficialAnswer(
                contentType = optString(obj, "ContentType", "content_type").ifBlank { "answer" },
                contentToken = token,
                url = url,
                summary = summaryClean,
                authorName = authorName,
                voteUpCount = optLong(obj, "VoteUpCount", "voteup_count", "VoteupCount"),
                commentCount = optLong(obj, "CommentCount", "comment_count"),
                fullText = fullText,
                fullHtml = sanitizedHtml,
                authorAvatar = authorAvatar,
                authorHeadline = authorHeadline,
                imageUrls = imgs,
                createdTimeSec = optLong(obj, "CreatedTime", "created_time") ?: 0L,
                updatedTimeSec = optLong(obj, "UpdatedTime", "updated_time", "EditTime") ?: 0L,
                completeness = completeness,
            )
        }
        return ZhihuAnswersPage(answers = out, isEnd = isEnd, nextOffset = nextOffset)
    }

    /**
     * Parses Official Hot List (`hot_list`) preserving full untruncated description in [FeedItem.fullText].
     */
    internal fun parseOfficialHotListJson(body: String, nowMs: Long): List<FeedItem> {
        val itemsArr = extractDataItemsArray(body) ?: return emptyList()
        val out = ArrayList<FeedItem>(itemsArr.size)
        itemsArr.forEachIndexed { idx, el ->
            val obj = el as? JsonObject ?: return@forEachIndexed
            val target = optObj(obj, "Target", "target") ?: obj
            val title = FeedHtmlSanitizer.stripHtmlToPlainText(
                optString(target, "Title", "title").ifBlank { optString(obj, "Title", "title") },
                maxChars = 140,
            )
            if (title.isBlank()) return@forEachIndexed
            val rawUrl = ExternalFeedHttp.canonicalizeUrl(
                optString(target, "Url", "url", "QuestionUrl").ifBlank { optString(obj, "Url", "url", "Link", "link") }
            )
            val questionId = extractZhihuQuestionId(rawUrl)
                ?: optString(target, "Id", "id", "ContentToken").ifBlank { ExternalFeedHttp.stableOriginId(rawUrl.ifBlank { title }) }

            val rawDesc = optString(target, "Content", "content", "Detail", "detail", "ContentText", "Excerpt", "excerpt", "Summary", "summary")
            val sanitizedHtml = if (rawDesc.contains('<') && rawDesc.contains('>')) {
                ZhihuHtmlBlockParser.sanitizePreservingFullContent(rawDesc)
            } else {
                ""
            }
            val fullText = if (sanitizedHtml.isNotBlank()) {
                ZhihuHtmlBlockParser.htmlToFullPlainText(sanitizedHtml)
            } else {
                FeedHtmlSanitizer.stripHtmlToFullPlainText(rawDesc)
            }
            val cardSummary = buildFeedCardSummary(fullText)

            val cover = SafeRssParser.normalizeImageUrl(
                optString(target, "Thumbnail", "thumbnail").ifBlank { optString(obj, "Thumbnail", "thumbnail") }
            )
            val voteUp = optLong(target, "VoteUpCount", "voteup_count", "LikeCount")
            val comments = optLong(target, "CommentCount", "comment_count", "AnswerCount")
            val createdSec = optLong(target, "CreatedTime", "created_time", "Created") ?: 0L

            out += FeedItem(
                globalId = FeedItem.makeGlobalId(FeedPlatform.ZHIHU, FeedContentType.QUESTION, questionId),
                platform = FeedPlatform.ZHIHU,
                originalId = questionId,
                contentType = FeedContentType.QUESTION,
                authorName = "知乎热榜",
                title = title,
                summary = cardSummary,
                availableBodyHtml = sanitizedHtml,
                fullText = fullText,
                contentCompleteness = ZhihuContentCompleteness.SUMMARY.id,
                contentSource = ZhihuContentSource.OFFICIAL_API_HOT.id,
                questionId = questionId,
                coverUrl = cover,
                imageUrls = listOfNotNull(cover.takeIf { it.isNotBlank() }),
                publishTimeSec = createdSec,
                updatedTimeSec = createdSec,
                originalUrl = if (questionId.all { it.isDigit() }) "https://www.zhihu.com/question/$questionId" else rawUrl,
                viewCount = null,
                likeCount = voteUp,
                favoriteCount = null,
                commentCount = comments,
                heatRank = idx + 1,
                rawCategory = "知乎热榜",
                tags = listOf("知乎", "知乎热榜"),
                ingestedAtMs = nowMs,
                expiresAtMs = nowMs + 6L * 3600_000L,
                capabilities = capabilities.copy(supportsFullBody = false),
            )
        }
        return out
    }

    /**
     * Merges an Official API question and an RSSHub question sharing the same real question ID,
     * preserving fuller untruncated description, richer completeness, metrics, cover, and rank.
     */
    internal fun mergeZhihuQuestion(primary: FeedItem, secondary: FeedItem): FeedItem {
        val bestFullHtml = primary.availableBodyHtml.ifBlank { secondary.availableBodyHtml }
        val bestFullText = if (primary.fullText.length >= secondary.fullText.length) primary.fullText else secondary.fullText
        return primary.copy(
            summary = primary.summary.ifBlank { secondary.summary },
            availableBodyHtml = bestFullHtml,
            fullText = bestFullText,
            coverUrl = primary.coverUrl.ifBlank { secondary.coverUrl },
            imageUrls = (primary.imageUrls + secondary.imageUrls).distinct().take(20),
            likeCount = primary.likeCount ?: secondary.likeCount,
            commentCount = primary.commentCount ?: secondary.commentCount,
            heatRank = secondary.heatRank ?: primary.heatRank,
            publishTimeSec = primary.publishTimeSec.takeIf { it > 0L } ?: secondary.publishTimeSec,
            questionId = primary.questionId.ifBlank { secondary.questionId },
        )
    }

    /**
     * Honest upstream completeness classifier:
     * NEVER guesses FULL solely from text length! Uses upstream field semantics + explicit truncation markers.
     */
    internal fun classifyUpstreamCompleteness(
        hasExplicitFullField: Boolean,
        hasOnlySummaryField: Boolean,
        bodyText: String,
        explicitTruncated: Boolean,
        isQuestionContainer: Boolean,
    ): ZhihuContentCompleteness {
        if (bodyText.isBlank()) return ZhihuContentCompleteness.SUMMARY
        if (isQuestionContainer) return ZhihuContentCompleteness.SUMMARY
        val trimmed = bodyText.trimEnd()
        val hasTrailingEllipsis = explicitTruncated ||
            trimmed.endsWith("...") ||
            trimmed.endsWith("…") ||
            trimmed.endsWith("查看全部") ||
            trimmed.endsWith("阅读全文")
        return when {
            hasOnlySummaryField -> ZhihuContentCompleteness.SUMMARY
            hasExplicitFullField && hasTrailingEllipsis -> ZhihuContentCompleteness.PARTIAL
            hasExplicitFullField -> ZhihuContentCompleteness.FULL
            else -> ZhihuContentCompleteness.SUMMARY
        }
    }

    private fun buildFeedCardSummary(fullPlainText: String): String {
        val compact = fullPlainText.replace(Regex("\\s+"), " ").trim()
        if (compact.length <= FEED_SUMMARY_MAX_CHARS) return compact
        return compact.take(FEED_SUMMARY_MAX_CHARS - 1).trimEnd() + "…"
    }

    private fun extractDataItemsArray(body: String): JsonArray? {
        val root: JsonElement = runCatching { json.parseToJsonElement(body) }.getOrNull() ?: return null
        if (root is JsonArray) return root
        val rootObj = root as? JsonObject ?: return null
        val dataEl = optElement(rootObj, "Data", "data")
        if (dataEl is JsonArray) return dataEl
        if (dataEl is JsonObject) {
            (optElement(dataEl, "Items", "items", "List", "list", "Results", "results") as? JsonArray)?.let { return it }
        }
        return optElement(rootObj, "Items", "items", "Results", "results") as? JsonArray
    }

    private fun optElement(obj: JsonObject?, vararg keys: String): JsonElement? {
        if (obj == null) return null
        for (k in keys) {
            obj[k]?.let { return it }
        }
        return null
    }

    private fun optObj(obj: JsonObject?, vararg keys: String): JsonObject? =
        optElement(obj, *keys)?.let { runCatching { it.jsonObject }.getOrNull() }

    private fun optString(obj: JsonObject?, vararg keys: String): String =
        optElement(obj, *keys)?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }?.trim().orEmpty()

    private fun optLong(obj: JsonObject?, vararg keys: String): Long? =
        optElement(obj, *keys)?.let { runCatching { it.jsonPrimitive.longOrNull }.getOrNull() }

    private fun optInt(obj: JsonObject?, vararg keys: String): Int? =
        optElement(obj, *keys)?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() }

    private fun optBool(obj: JsonObject?, vararg keys: String): Boolean? =
        optElement(obj, *keys)?.let { runCatching { it.jsonPrimitive.booleanOrNull }.getOrNull() }

    private fun normalizeZhihuAuthor(raw: String, fallback: String): String {
        val clean = raw.trim()
        return if (clean.isBlank() || clean in setOf("用户", "知乎用户", "匿名用户", "知乎")) fallback else clean
    }

    private fun stripTrailingBareUrls(text: String): String =
        text.replace(Regex("\\s*https?://\\S+$"), "").trim()

    private fun shouldForceSubRoute(lastSuccessAtMs: Long, minIntervalMs: Long, nowMs: Long): Boolean =
        lastSuccessAtMs <= 0L || (nowMs - lastSuccessAtMs) >= minIntervalMs

    private fun topicToOfficialQuery(topic: ArticleTopicTab): String = when (topic) {
        ArticleTopicTab.TECH -> "科技 数码 评测"
        ArticleTopicTab.AI_FRONTIER -> "AI 大模型 DeepSeek"
        ArticleTopicTab.GAME_ZONE, ArticleTopicTab.GAME -> "游戏 评测 Steam"
        ArticleTopicTab.ACG -> "动画 动漫 二次元"
        ArticleTopicTab.MUSIC_WORLD -> "音乐 歌曲 乐评"
        ArticleTopicTab.QA -> "科普 深度 问答"
        ArticleTopicTab.DAILY -> "生活 体验 日常"
        ArticleTopicTab.MOVIES -> "电影 影评"
        ArticleTopicTab.HISTORY -> "历史 人文"
        ArticleTopicTab.STUDY -> "学习 方法"
        else -> ""
    }

    companion object {
        private const val BASE_OFFICIAL_API = "https://developer.zhihu.com/api/v1/content"
        const val HOT_ROUTE = "/zhihu/hot"
        const val DAILY_ROUTE = "/zhihu/daily"
        const val FEED_SUMMARY_MAX_CHARS = 160
        const val HOT_MIN_INTERVAL_MS = 35L * 60_000L
        const val DAILY_MIN_INTERVAL_MS = 4L * 3600_000L
        private const val DETAIL_FULL_TTL_MS = 24L * 3600_000L
        private const val DETAIL_QUESTION_TTL_MS = 2L * 3600_000L
        private const val DETAIL_SUMMARY_TTL_MS = 30L * 60_000L
        private const val DETAIL_BACKOFF_MS = 10L * 60_000L
        private const val RSS_QUESTION_COOLDOWN_MS = 30L * 60_000L

        fun extractZhihuQuestionId(urlOrGuid: String): String? =
            Regex("zhihu\\.com/question/(\\d+)").find(urlOrGuid)?.groupValues?.getOrNull(1)

        fun extractZhihuAnswerId(urlOrGuid: String): String? =
            Regex("zhihu\\.com/question/\\d+/answer/(\\d+)").find(urlOrGuid)?.groupValues?.getOrNull(1)
                ?: Regex("zhihu\\.com/answer/(\\d+)").find(urlOrGuid)?.groupValues?.getOrNull(1)

        fun extractZhihuArticleId(urlOrGuid: String): String? =
            Regex("zhuanlan\\.zhihu\\.com/p/(\\d+)").find(urlOrGuid)?.groupValues?.getOrNull(1)

        fun extractZhihuDailyId(urlOrGuid: String): String? =
            Regex("daily\\.zhihu\\.com/story/(\\d+)").find(urlOrGuid)?.groupValues?.getOrNull(1)
    }
}
