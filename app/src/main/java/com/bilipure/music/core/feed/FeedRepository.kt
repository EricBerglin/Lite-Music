package com.bilipure.music.core.feed

import com.bilipure.music.core.feed.providers.ExternalFeedHttp
import com.bilipure.music.core.feed.zhihu.ZhihuContentCompleteness
import com.bilipure.music.core.recommend.RecBehaviorType
import com.bilipure.music.core.recommend.RecContentType
import com.bilipure.music.core.recommend.RecommendationEngine
import com.bilipure.music.core.storage.BiliPureDatabase
import com.bilipure.music.core.storage.MultiFeedDbRow
import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.ArticleTopicTab
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

internal fun preserveRicherZhihuFeedItem(existing: FeedItem?, incoming: FeedItem): FeedItem {
    if (existing == null || incoming.platform != FeedPlatform.ZHIHU) return incoming
    val prevComp = ZhihuContentCompleteness.fromId(existing.contentCompleteness)
    val nextComp = ZhihuContentCompleteness.fromId(incoming.contentCompleteness)
    val keepPrevBody = prevComp.isRicherThan(nextComp) &&
        (existing.availableBodyHtml.isNotBlank() || existing.fullText.length > incoming.fullText.length)
    return incoming.copy(
        summary = incoming.summary.ifBlank { existing.summary },
        availableBodyHtml = if (keepPrevBody) existing.availableBodyHtml else incoming.availableBodyHtml.ifBlank { existing.availableBodyHtml },
        fullText = if (keepPrevBody) {
            existing.fullText
        } else if (incoming.fullText.length >= existing.fullText.length) {
            incoming.fullText
        } else {
            existing.fullText
        },
        contentCompleteness = if (prevComp.isRicherThan(nextComp)) existing.contentCompleteness else incoming.contentCompleteness.ifBlank { existing.contentCompleteness },
        contentSource = if (keepPrevBody) existing.contentSource else incoming.contentSource.ifBlank { existing.contentSource },
        questionId = incoming.questionId.ifBlank { existing.questionId },
        answerId = incoming.answerId.ifBlank { existing.answerId },
        articleId = incoming.articleId.ifBlank { existing.articleId },
        imageUrls = (incoming.imageUrls + existing.imageUrls).distinct().take(60),
        capabilities = if (keepPrevBody) {
            incoming.capabilities.copy(supportsFullBody = existing.capabilities.supportsFullBody)
        } else {
            incoming.capabilities
        },
    )
}

interface FeedStore {
    fun upsertItems(items: List<FeedItem>, maxPerPlatform: Int = 220)
    fun queryItems(
        platforms: Set<FeedPlatform>,
        category: ArticleTopicTab?,
        includeExpired: Boolean,
        nowMs: Long,
        limit: Int = 200,
    ): List<FeedItem>

    fun searchLocal(query: String, platforms: Set<FeedPlatform>, limit: Int = 40): List<FeedItem>
    fun markExposed(globalId: String, viewed: Boolean)
    fun loadExposedIds(platforms: Set<FeedPlatform>): Set<String>
    fun loadViewedIds(platforms: Set<FeedPlatform>): Set<String>
    fun countByPlatform(nowMs: Long): Map<FeedPlatform, Int>
    fun loadAllSourceStates(): Map<FeedPlatform, FeedSourceStateRecord>
    fun upsertSourceState(state: FeedSourceStateRecord)
    fun clearPlatformCache(platform: FeedPlatform)
    fun clearCache()
    fun toggleBookmark(item: FeedItem, nowMs: Long): Boolean
    fun loadBookmarkedIds(): Set<String>
    fun loadBookmarkedItems(platformFilter: FeedPlatform? = null, query: String = "", limit: Int = 120): List<FeedItem>
}

class SqliteFeedStore(
    private val db: BiliPureDatabase,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
) : FeedStore {

    override fun upsertItems(items: List<FeedItem>, maxPerPlatform: Int) {
        if (items.isEmpty()) return
        // Anti-clobber guard for Zhihu: never let a summary-only list refresh overwrite an already cached full body!
        val zhihuIds = items.asSequence()
            .filter { it.platform == FeedPlatform.ZHIHU }
            .map { it.globalId }
            .toList()
        val existingZhihuById = if (zhihuIds.isNotEmpty()) {
            db.loadMultiFeedPayloads(zhihuIds).mapNotNull { (gid, raw) ->
                runCatching { json.decodeFromString<FeedItem>(raw) }.getOrNull()?.let { gid to it }
            }.toMap()
        } else {
            emptyMap()
        }
        val rows = items.mapNotNull { rawItem ->
            val item = if (rawItem.platform == FeedPlatform.ZHIHU) {
                preserveRicherZhihuFeedItem(existingZhihuById[rawItem.globalId], rawItem)
            } else {
                rawItem
            }
            val payload = runCatching { json.encodeToString(item) }.getOrNull() ?: return@mapNotNull null
            MultiFeedDbRow(
                globalId = item.globalId,
                platform = item.platform.id,
                contentType = item.contentType.id,
                originalId = item.originalId,
                canonicalUrl = ExternalFeedHttp.canonicalizeUrl(item.originalUrl),
                primaryCategory = item.primaryCategory,
                secondaryCategory = item.secondaryCategory,
                title = item.title,
                author = item.authorName,
                publishTimeSec = item.publishTimeSec,
                qualityScore = item.qualityScore,
                popularityScore = item.popularityScore,
                ingestedAtMs = item.ingestedAtMs,
                expiresAtMs = item.expiresAtMs,
                payloadJson = payload,
            )
        }
        db.upsertMultiFeedRows(rows, maxRowsPerPlatform = maxPerPlatform)
    }

    override fun queryItems(
        platforms: Set<FeedPlatform>,
        category: ArticleTopicTab?,
        includeExpired: Boolean,
        nowMs: Long,
        limit: Int,
    ): List<FeedItem> {
        val catFilter = when (category) {
            null, ArticleTopicTab.ALL, ArticleTopicTab.HOT_LIST, ArticleTopicTab.OTHER,
            ArticleTopicTab.GAME_ZONE, ArticleTopicTab.TECH, ArticleTopicTab.ACG,
            ArticleTopicTab.QA, ArticleTopicTab.DAILY,
            -> null
            else -> category.id
        }
        val rows = db.queryMultiFeedRows(
            platforms = platforms.map { it.id }.toSet(),
            categoryId = catFilter,
            includeExpired = includeExpired,
            nowMs = nowMs,
            limit = limit,
        )
        val bookmarks = db.loadBookmarkedGlobalIds()
        return rows.mapNotNull { row ->
            runCatching { json.decodeFromString<FeedItem>(row.payloadJson) }.getOrNull()
                ?.copy(isLocalBookmarked = row.globalId in bookmarks)
        }
    }

    override fun searchLocal(query: String, platforms: Set<FeedPlatform>, limit: Int): List<FeedItem> {
        val rows = db.searchMultiFeedLocal(query, platforms.map { it.id }.toSet(), limit)
        val bookmarks = db.loadBookmarkedGlobalIds()
        return rows.mapNotNull { row ->
            runCatching { json.decodeFromString<FeedItem>(row.payloadJson) }.getOrNull()
                ?.copy(isLocalBookmarked = row.globalId in bookmarks)
        }
    }

    override fun markExposed(globalId: String, viewed: Boolean) {
        db.markMultiFeedExposed(globalId, viewed)
    }

    override fun loadExposedIds(platforms: Set<FeedPlatform>): Set<String> =
        db.loadExposedMultiFeedIds(platforms.map { it.id }.toSet())

    override fun loadViewedIds(platforms: Set<FeedPlatform>): Set<String> =
        db.loadViewedMultiFeedIds(platforms.map { it.id }.toSet())

    override fun countByPlatform(nowMs: Long): Map<FeedPlatform, Int> {
        val raw = db.countMultiFeedByPlatform(nowMs)
        return FeedPlatform.entries.associateWith { raw[it.id] ?: 0 }
    }

    override fun loadAllSourceStates(): Map<FeedPlatform, FeedSourceStateRecord> {
        val raw = db.loadAllMultiFeedSourceStates()
        return FeedPlatform.entries.mapNotNull { p ->
            raw[p.id]?.let { p to it }
        }.toMap()
    }

    override fun upsertSourceState(state: FeedSourceStateRecord) {
        db.upsertMultiFeedSourceState(state)
    }

    override fun clearPlatformCache(platform: FeedPlatform) {
        db.clearMultiFeedCacheForPlatform(platform.id)
    }

    override fun clearCache() {
        db.clearAllMultiFeedCache()
    }

    override fun toggleBookmark(item: FeedItem, nowMs: Long): Boolean {
        val payload = runCatching { json.encodeToString(item) }.getOrDefault("{}")
        return db.toggleMultiFeedBookmark(
            globalId = item.globalId,
            platform = item.platform.id,
            title = item.title,
            author = item.authorName,
            coverUrl = item.coverUrl,
            originalUrl = item.originalUrl,
            payloadJson = payload,
            nowMs = nowMs,
        )
    }

    override fun loadBookmarkedIds(): Set<String> = db.loadBookmarkedGlobalIds()

    override fun loadBookmarkedItems(platformFilter: FeedPlatform?, query: String, limit: Int): List<FeedItem> {
        val rows = db.loadBookmarkedMultiFeedPayloads(platformFilter?.id, query, limit)
        return rows.mapNotNull { (payload, _) ->
            runCatching { json.decodeFromString<FeedItem>(payload) }.getOrNull()
                ?.copy(isLocalBookmarked = true)
        }
    }
}

/**
 * Fast in-memory [FeedStore] implementation for deterministic JVM unit tests.
 */
class InMemoryFeedStore : FeedStore {
    private val items = ConcurrentHashMap<String, FeedItem>()
    private val exposed = ConcurrentHashMap.newKeySet<String>()
    private val viewed = ConcurrentHashMap.newKeySet<String>()
    private val states = ConcurrentHashMap<FeedPlatform, FeedSourceStateRecord>()
    private val bookmarks = ConcurrentHashMap.newKeySet<String>()
    private val bookmarkedItems = ConcurrentHashMap<String, Pair<FeedItem, Long>>()

    override fun upsertItems(items: List<FeedItem>, maxPerPlatform: Int) {
        items.forEach { rawItem ->
            val prev = this.items[rawItem.globalId]
            val merged = if (rawItem.platform == FeedPlatform.ZHIHU) {
                preserveRicherZhihuFeedItem(prev, rawItem)
            } else {
                rawItem
            }
            this.items[merged.globalId] = if (prev != null) {
                merged.copy(ingestedAtMs = prev.ingestedAtMs)
            } else {
                merged
            }
        }
    }

    override fun queryItems(
        platforms: Set<FeedPlatform>,
        category: ArticleTopicTab?,
        includeExpired: Boolean,
        nowMs: Long,
        limit: Int,
    ): List<FeedItem> = items.values
        .asSequence()
        .filter { it.platform in platforms }
        .filter { includeExpired || it.expiresAtMs > nowMs }
        .sortedWith(compareBy<FeedItem> { it.globalId in exposed }.thenByDescending { it.qualityScore })
        .take(limit)
        .map { it.copy(isLocalBookmarked = it.globalId in bookmarks) }
        .toList()

    override fun searchLocal(query: String, platforms: Set<FeedPlatform>, limit: Int): List<FeedItem> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) return emptyList()
        return items.values
            .asSequence()
            .filter { it.platform in platforms }
            .filter {
                it.title.lowercase(Locale.ROOT).contains(q) ||
                    it.summary.lowercase(Locale.ROOT).contains(q) ||
                    it.authorName.lowercase(Locale.ROOT).contains(q) ||
                    it.tags.any { t -> t.lowercase(Locale.ROOT).contains(q) }
            }
            .sortedByDescending { it.qualityScore }
            .take(limit)
            .map { it.copy(isLocalBookmarked = it.globalId in bookmarks) }
            .toList()
    }

    override fun markExposed(globalId: String, viewed: Boolean) {
        exposed += globalId
        if (viewed) this.viewed += globalId
    }

    override fun loadExposedIds(platforms: Set<FeedPlatform>): Set<String> =
        exposed.filter { id -> platforms.any { id.startsWith("${it.id}:") } }.toSet()

    override fun loadViewedIds(platforms: Set<FeedPlatform>): Set<String> =
        viewed.filter { id -> platforms.any { id.startsWith("${it.id}:") } }.toSet()

    override fun countByPlatform(nowMs: Long): Map<FeedPlatform, Int> =
        FeedPlatform.entries.associateWith { p -> items.values.count { it.platform == p && it.expiresAtMs > nowMs } }

    override fun loadAllSourceStates(): Map<FeedPlatform, FeedSourceStateRecord> = states.toMap()

    override fun upsertSourceState(state: FeedSourceStateRecord) {
        FeedPlatform.fromId(state.platformId)?.let { states[it] = state }
    }

    override fun clearPlatformCache(platform: FeedPlatform) {
        items.keys.removeIf { it.startsWith("${platform.id}:") }
        exposed.removeIf { it.startsWith("${platform.id}:") }
        viewed.removeIf { it.startsWith("${platform.id}:") }
        states.remove(platform)
    }

    override fun clearCache() {
        items.clear()
        exposed.clear()
        viewed.clear()
        states.clear()
    }

    override fun toggleBookmark(item: FeedItem, nowMs: Long): Boolean {
        return if (bookmarks.remove(item.globalId)) {
            bookmarkedItems.remove(item.globalId)
            false
        } else {
            bookmarks.add(item.globalId)
            bookmarkedItems[item.globalId] = item.copy(isLocalBookmarked = true) to nowMs
            true
        }
    }

    override fun loadBookmarkedIds(): Set<String> = bookmarks.toSet()

    override fun loadBookmarkedItems(platformFilter: FeedPlatform?, query: String, limit: Int): List<FeedItem> {
        val q = query.trim().lowercase(Locale.ROOT)
        return bookmarkedItems.values
            .asSequence()
            .filter { (it, _) -> platformFilter == null || it.platform == platformFilter }
            .filter { (it, _) -> q.isBlank() || it.title.lowercase(Locale.ROOT).contains(q) || it.authorName.lowercase(Locale.ROOT).contains(q) }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first.copy(isLocalBookmarked = true) }
            .toList()
    }
}

/**
 * Per-source health tracker & circuit breaker:
 * - Tracks consecutive failures, exponential backoff cooldowns, ETag/Last-Modified headers, and RSS refresh intervals.
 * - Guarantees one failing/throttled source NEVER blocks or clears healthy sources.
 */
class FeedSourceHealthManager(
    private val store: FeedStore,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val cache = ConcurrentHashMap<FeedPlatform, FeedSourceStateRecord>()

    @Volatile
    private var loaded = false

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            cache.putAll(store.loadAllSourceStates())
            loaded = true
        }
    }

    fun getState(platform: FeedPlatform): FeedSourceStateRecord {
        ensureLoaded()
        return cache[platform] ?: FeedSourceStateRecord(platformId = platform.id)
    }

    fun shouldSkipNetworkFetch(platform: FeedPlatform, forceRefresh: Boolean, hasLocalCache: Boolean): Boolean {
        val state = getState(platform)
        val now = clockMs()
        if (state.cooldownUntilMs > now) return true
        // Polite refresh cadence per source: avoids hammering public RSS / RSSHub instances on every pull!
        val minIntervalMs = when (platform) {
            FeedPlatform.BILIBILI -> if (forceRefresh) 0L else 120_000L
            FeedPlatform.V2EX -> if (forceRefresh) 45_000L else 5L * 60_000L
            FeedPlatform.ITHOME -> if (forceRefresh) 60_000L else 8L * 60_000L
            FeedPlatform.GCORES, FeedPlatform.CHUAPP, FeedPlatform.IFANR -> if (forceRefresh) 90_000L else 15L * 60_000L
            FeedPlatform.BANGUMI -> if (forceRefresh) 120_000L else 45L * 60_000L
            FeedPlatform.ZHIHU -> if (forceRefresh) 10L * 60_000L else 35L * 60_000L
        }
        return hasLocalCache && state.lastSuccessAtMs > 0L && (now - state.lastSuccessAtMs) < minIntervalMs
    }

    fun recordResult(result: FeedFetchResult) {
        ensureLoaded()
        val now = clockMs()
        val prev = getState(result.platform)
        val updated = when (result.status) {
            FeedFetchStatus.SUCCESS, FeedFetchStatus.NOT_MODIFIED -> prev.copy(
                etag = result.etag.ifBlank { prev.etag },
                lastModified = result.lastModified.ifBlank { prev.lastModified },
                lastSuccessAtMs = now,
                lastErrorMessage = "",
                consecutiveFailures = 0,
                cooldownUntilMs = 0L,
                cursorPage = if (result.nextPage > 1) result.nextPage else prev.cursorPage,
                cursorToken = result.nextCursorToken.ifBlank { prev.cursorToken },
            )
            FeedFetchStatus.MISSING_API_KEY -> prev.copy(
                lastErrorMessage = result.errorMessage,
                cooldownUntilMs = 0L,
            )
            FeedFetchStatus.RATE_LIMITED -> {
                val failures = prev.consecutiveFailures + 1
                val backoff = result.retryAfterMs.coerceAtLeast(180_000L * failures.coerceAtMost(4))
                prev.copy(
                    lastErrorAtMs = now,
                    lastErrorMessage = result.errorMessage,
                    consecutiveFailures = failures,
                    cooldownUntilMs = now + backoff,
                )
            }
            FeedFetchStatus.FAILED -> {
                val failures = prev.consecutiveFailures + 1
                val backoff = if (failures >= 2) {
                    (90_000L shl (failures - 2).coerceAtMost(3)).coerceAtMost(12L * 60_000L)
                } else {
                    20_000L
                }
                prev.copy(
                    lastErrorAtMs = now,
                    lastErrorMessage = result.errorMessage,
                    consecutiveFailures = failures,
                    cooldownUntilMs = now + backoff,
                )
            }
        }
        cache[result.platform] = updated
        store.upsertSourceState(updated)
    }

    fun clearPlatform(platform: FeedPlatform) {
        cache.remove(platform)
    }

    fun clearAll() {
        cache.clear()
        loaded = true
    }
}

enum class FeedEmissionStage {
    LOCAL_CACHE,
    PROGRESSIVE_FIRST_PAINT,
    FINAL_SETTLED,
    BACKGROUND_TOPUP,
}

data class AggregatedFeedResponse(
    val items: List<FeedItem>,
    val summaryHint: String = "",
    val fromLocalCache: Boolean = false,
    val stage: FeedEmissionStage = FeedEmissionStage.FINAL_SETTLED,
    val noMoreFreshContent: Boolean = false,
    val elapsedMs: Long = 0L,
    val activePlatformsUsed: Set<FeedPlatform> = emptySet(),
    val failedPlatforms: Map<FeedPlatform, String> = emptyMap(),
    val hasMore: Boolean = true,
)

enum class FeedSearchSort {
    RELEVANCE,
    LATEST,
    HOT,
}

/**
 * Multi-Platform Smart Feed Aggregator & Unified Search Orchestrator:
 * - True Progressive First-Screen Loading via `channelFlow` + `supervisorScope`:
 *   1. Emits local SQLite cache immediately (<100ms) when available.
 *   2. Launches providers concurrently; as soon as the fastest provider returns valid items,
 *      emits `PROGRESSIVE_FIRST_PAINT` immediately WITHOUT waiting for slower/timing-out sources!
 *   3. Slower sources finish in background and persist to SQLite (`BACKGROUND_TOPUP`) without jolting scroll position.
 * - Zero repeat refill: strictly excludes currently visible items, session-dispatched items, SQLite exposed/viewed
 *   records, and hard-blocked items (NEVER clears exclusions to fake a refresh!).
 * - Strict category isolation: zero cross-category fallback bleeding.
 */
class FeedAggregator(
    providersList: List<FeedProvider>,
    val store: FeedStore,
    val healthManager: FeedSourceHealthManager,
    val classifier: FeedCategoryClassifier = FeedCategoryClassifier(),
    val qualityFilter: FeedQualityFilter = FeedQualityFilter(),
    val qualityScorer: FeedQualityScorer = FeedQualityScorer(),
    val popularityRanker: FeedPopularityRanker = FeedPopularityRanker(),
    val deduplicator: FeedDeduplicator = FeedDeduplicator(),
    val diversityEngine: FeedDiversityEngine = FeedDiversityEngine(),
    private val recommendationEngine: RecommendationEngine? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val perProviderTimeoutMs: Long = 8500L,
) {
    private val providers: Map<FeedPlatform, FeedProvider> = providersList.associateBy { it.platform }
    private val concurrencyGate = Semaphore(permits = 4)
    private val sessionDispatchedIds = ConcurrentHashMap.newKeySet<String>()

    fun clearSessionDispatched() {
        sessionDispatchedIds.clear()
    }

    /**
     * Fast local-cache-only read for immediate UI rendering (<100ms) before any network call.
     */
    suspend fun readLocalFast(
        topic: ArticleTopicTab,
        activePlatforms: Set<FeedPlatform>,
        feedback: ArticleFeedbackProfile,
        excludeGlobalIds: Set<String> = emptySet(),
        targetCount: Int = 20,
    ): AggregatedFeedResponse = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        val effectivePlatforms = resolveEffectivePlatforms(topic, activePlatforms)
        val cached = store.queryItems(
            platforms = effectivePlatforms,
            category = topic,
            includeExpired = false,
            nowMs = clockMs(),
            limit = 220,
        )
        val exposedIds = store.loadExposedIds(effectivePlatforms)
        val viewedIds = store.loadViewedIds(effectivePlatforms)
        val ranked = rankAndMix(
            rawItems = cached,
            topic = topic,
            activePlatforms = effectivePlatforms,
            feedback = feedback,
            hardExcludeIds = excludeGlobalIds,
            softExposedIds = exposedIds,
            viewedIds = viewedIds,
            targetCount = targetCount,
        )
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        AggregatedFeedResponse(
            items = ranked,
            fromLocalCache = true,
            stage = FeedEmissionStage.LOCAL_CACHE,
            elapsedMs = elapsedMs,
            activePlatformsUsed = ranked.map { it.platform }.toSet(),
            hasMore = cached.size > ranked.size || FeedPlatform.BILIBILI in effectivePlatforms,
        )
    }

    /**
     * True Progressive Multi-Platform Flow:
     * - Emits instant local cache if present.
     * - Emits `PROGRESSIVE_FIRST_PAINT` as soon as the fastest source finishes (without waiting for slow sources!).
     * - Remaining sources complete in background and emit `BACKGROUND_TOPUP` / `FINAL_SETTLED` with full persistence.
     */
    fun loadFeedProgressive(
        topic: ArticleTopicTab,
        activePlatforms: Set<FeedPlatform>,
        feedback: ArticleFeedbackProfile,
        tasteHints: List<String> = emptyList(),
        seedDynamicMids: List<Long> = emptyList(),
        currentlyVisibleIds: Set<String> = emptySet(),
        forceRefresh: Boolean = false,
        page: Int = 1,
        targetCount: Int = 20,
    ): Flow<AggregatedFeedResponse> = channelFlow {
        val startNs = System.nanoTime()
        val now = clockMs()
        val effectivePlatforms = resolveEffectivePlatforms(topic, activePlatforms)
        if (effectivePlatforms.isEmpty()) {
            send(AggregatedFeedResponse(items = emptyList(), summaryHint = "请至少启用一个内容来源"))
            return@channelFlow
        }

        val exposedIds = store.loadExposedIds(effectivePlatforms)
        val viewedIds = store.loadViewedIds(effectivePlatforms)
        val hardExcludes = if (forceRefresh) {
            currentlyVisibleIds + sessionDispatchedIds
        } else {
            currentlyVisibleIds
        }

        // Step 1: Instant local SQLite emission (when not forcing a brand-new refresh)
        var firstPaintEmitted = false
        if (!forceRefresh) {
            val cached = store.queryItems(effectivePlatforms, topic, includeExpired = false, nowMs = now, limit = 240)
            val localRanked = rankAndMix(
                rawItems = cached,
                topic = topic,
                activePlatforms = effectivePlatforms,
                feedback = feedback,
                hardExcludeIds = hardExcludes,
                softExposedIds = exposedIds,
                viewedIds = viewedIds,
                targetCount = targetCount,
            )
            if (localRanked.isNotEmpty()) {
                firstPaintEmitted = true
                localRanked.forEach { sessionDispatchedIds += it.globalId }
                send(
                    AggregatedFeedResponse(
                        items = localRanked,
                        fromLocalCache = true,
                        stage = FeedEmissionStage.LOCAL_CACHE,
                        elapsedMs = (System.nanoTime() - startNs) / 1_000_000L,
                        activePlatformsUsed = localRanked.map { it.platform }.toSet(),
                        hasMore = cached.size > localRanked.size || FeedPlatform.BILIBILI in effectivePlatforms,
                    )
                )
            }
        }

        // Step 2: Launch eligible providers independently into a results Channel (fastest returns first!)
        val existingCounts = store.countByPlatform(now)
        val eligible = effectivePlatforms.mapNotNull { platform ->
            val provider = providers[platform] ?: return@mapNotNull null
            if (!provider.isConfigured()) {
                healthManager.recordResult(FeedFetchResult(platform, FeedFetchStatus.MISSING_API_KEY, errorMessage = "未启用"))
                return@mapNotNull null
            }
            val hasLocal = (existingCounts[platform] ?: 0) >= 6
            if (healthManager.shouldSkipNetworkFetch(platform, forceRefresh, hasLocal)) {
                return@mapNotNull null
            }
            platform to provider
        }

        val failedMap = ConcurrentHashMap<FeedPlatform, String>()
        val resultChannel = Channel<FeedFetchResult>(capacity = eligible.size.coerceAtLeast(1))
        val emittedFreshCount = AtomicBoolean(false)

        if (eligible.isNotEmpty()) {
            supervisorScope {
                val jobs = eligible.map { (platform, provider) ->
                    launch {
                        val res = try {
                            concurrencyGate.withPermit {
                                val state = healthManager.getState(platform)
                                val req = FeedFetchRequest(
                                    topic = topic,
                                    page = if (platform == FeedPlatform.BILIBILI) page.coerceAtLeast(state.cursorPage) else 1,
                                    cursorToken = state.cursorToken,
                                    etag = if (forceRefresh) "" else state.etag,
                                    lastModified = if (forceRefresh) "" else state.lastModified,
                                    targetCount = targetCount,
                                    isBackground = false,
                                    feedbackProfile = feedback,
                                    tasteHints = tasteHints,
                                    seedDynamicMids = seedDynamicMids,
                                )
                                withTimeoutOrNull(perProviderTimeoutMs) {
                                    provider.fetchFeed(req)
                                } ?: FeedFetchResult(
                                    platform = platform,
                                    status = FeedFetchStatus.FAILED,
                                    errorMessage = "${platform.displayName} 请求超时",
                                )
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            FeedFetchResult(
                                platform = platform,
                                status = FeedFetchStatus.FAILED,
                                errorMessage = e.message ?: "${platform.displayName} 加载异常",
                            )
                        }
                        healthManager.recordResult(res)
                        if (res.status == FeedFetchStatus.FAILED || res.status == FeedFetchStatus.RATE_LIMITED) {
                            failedMap[platform] = res.errorMessage
                        }
                        if (res.items.isNotEmpty()) {
                            ingestFetchedItems(res.items)
                        }
                        resultChannel.send(res)
                    }
                }

                // Consume results progressively as each provider completes!
                var completed = 0
                while (completed < eligible.size) {
                    val res = resultChannel.receive()
                    completed++
                    if (res.items.isNotEmpty() && !firstPaintEmitted) {
                        val poolNow = store.queryItems(effectivePlatforms, topic, includeExpired = false, nowMs = now, limit = 240)
                        val quickRanked = rankAndMix(
                            rawItems = poolNow,
                            topic = topic,
                            activePlatforms = effectivePlatforms,
                            feedback = feedback,
                            hardExcludeIds = hardExcludes,
                            softExposedIds = exposedIds,
                            viewedIds = viewedIds,
                            targetCount = targetCount,
                        )
                        if (quickRanked.isNotEmpty()) {
                            firstPaintEmitted = true
                            emittedFreshCount.set(true)
                            quickRanked.forEach { sessionDispatchedIds += it.globalId }
                            send(
                                AggregatedFeedResponse(
                                    items = quickRanked,
                                    summaryHint = buildSummaryHint(topic, quickRanked.map { it.platform }.toSet(), failedMap, usedStaleFallback = false),
                                    fromLocalCache = false,
                                    stage = FeedEmissionStage.PROGRESSIVE_FIRST_PAINT,
                                    elapsedMs = (System.nanoTime() - startNs) / 1_000_000L,
                                    activePlatformsUsed = quickRanked.map { it.platform }.toSet(),
                                    failedPlatforms = failedMap.toMap(),
                                    hasMore = true,
                                )
                            )
                        }
                    }
                }
                jobs.forEach { it.join() }
            }
        }
        resultChannel.close()

        // Step 3: Final settled emission (background top-up if first paint already shown, or final result / stale fallback)
        var finalPool = store.queryItems(effectivePlatforms, topic, includeExpired = false, nowMs = now, limit = 280)
        var usedStaleFallback = false
        if (failedMap.isNotEmpty()) {
            val missingFailed = failedMap.keys.filter { fp -> finalPool.none { it.platform == fp } }.toSet()
            if (missingFailed.isNotEmpty()) {
                val staleForFailed = store.queryItems(missingFailed, topic, includeExpired = true, nowMs = now, limit = 60)
                if (staleForFailed.isNotEmpty()) {
                    finalPool = (finalPool + staleForFailed).distinctBy { it.globalId }
                    usedStaleFallback = true
                }
            }
        }
        if (finalPool.isEmpty()) {
            finalPool = store.queryItems(effectivePlatforms, topic, includeExpired = true, nowMs = now, limit = 220)
            usedStaleFallback = finalPool.isNotEmpty()
        }

        // Strict no-repeat ranking: NEVER clears currentlyVisibleIds!
        val settledRanked = rankAndMix(
            rawItems = finalPool,
            topic = topic,
            activePlatforms = effectivePlatforms,
            feedback = feedback,
            hardExcludeIds = if (firstPaintEmitted) currentlyVisibleIds else hardExcludes,
            softExposedIds = exposedIds,
            viewedIds = viewedIds,
            targetCount = targetCount,
        )

        if (settledRanked.isNotEmpty()) {
            settledRanked.forEach { sessionDispatchedIds += it.globalId }
        }
        val stage = if (firstPaintEmitted) FeedEmissionStage.BACKGROUND_TOPUP else FeedEmissionStage.FINAL_SETTLED
        val noFresh = forceRefresh && settledRanked.isEmpty()
        send(
            AggregatedFeedResponse(
                items = settledRanked,
                summaryHint = buildSummaryHint(topic, settledRanked.map { it.platform }.toSet(), failedMap, usedStaleFallback),
                fromLocalCache = eligible.isEmpty() && settledRanked.isNotEmpty(),
                stage = stage,
                noMoreFreshContent = noFresh,
                elapsedMs = (System.nanoTime() - startNs) / 1_000_000L,
                activePlatformsUsed = settledRanked.map { it.platform }.toSet(),
                failedPlatforms = failedMap.toMap(),
                hasMore = FeedPlatform.BILIBILI in effectivePlatforms || finalPool.size > settledRanked.size,
            )
        )
    }.flowOn(Dispatchers.IO)

    /**
     * Convenience suspending entry point (used by background preload workers & single-shot callers).
     */
    suspend fun loadFeed(
        topic: ArticleTopicTab,
        activePlatforms: Set<FeedPlatform>,
        feedback: ArticleFeedbackProfile,
        tasteHints: List<String> = emptyList(),
        seedDynamicMids: List<Long> = emptyList(),
        excludeGlobalIds: Set<String> = emptySet(),
        forceRefresh: Boolean = false,
        page: Int = 1,
        targetCount: Int = 20,
        isBackground: Boolean = false,
    ): AggregatedFeedResponse = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        val now = clockMs()
        val effectivePlatforms = resolveEffectivePlatforms(topic, activePlatforms)
        if (effectivePlatforms.isEmpty()) {
            return@withContext AggregatedFeedResponse(items = emptyList(), summaryHint = "请至少启用一个内容来源")
        }

        val existingCounts = store.countByPlatform(now)
        val failedMap = ConcurrentHashMap<FeedPlatform, String>()
        val fetchedItems = ArrayList<FeedItem>()

        // Progressive supervisorScope + Channel collection (eliminates awaitAll slow-source bottleneck!)
        val eligible = effectivePlatforms.mapNotNull { platform ->
            val provider = providers[platform] ?: return@mapNotNull null
            if (!provider.isConfigured()) {
                healthManager.recordResult(FeedFetchResult(platform, FeedFetchStatus.MISSING_API_KEY, errorMessage = "未启用"))
                return@mapNotNull null
            }
            val hasLocal = (existingCounts[platform] ?: 0) >= 6
            if (healthManager.shouldSkipNetworkFetch(platform, if (isBackground) false else forceRefresh, hasLocal)) {
                return@mapNotNull null
            }
            platform to provider
        }

        if (eligible.isNotEmpty()) {
            val ch = Channel<FeedFetchResult>(capacity = eligible.size)
            supervisorScope {
                eligible.forEach { (platform, provider) ->
                    launch {
                        val res = try {
                            concurrencyGate.withPermit {
                                val state = healthManager.getState(platform)
                                val req = FeedFetchRequest(
                                    topic = topic,
                                    page = if (platform == FeedPlatform.BILIBILI) page.coerceAtLeast(state.cursorPage) else 1,
                                    cursorToken = state.cursorToken,
                                    etag = if (forceRefresh) "" else state.etag,
                                    lastModified = if (forceRefresh) "" else state.lastModified,
                                    targetCount = targetCount,
                                    isBackground = isBackground,
                                    feedbackProfile = feedback,
                                    tasteHints = tasteHints,
                                    seedDynamicMids = seedDynamicMids,
                                )
                                withTimeoutOrNull(perProviderTimeoutMs) {
                                    provider.fetchFeed(req)
                                } ?: FeedFetchResult(
                                    platform = platform,
                                    status = FeedFetchStatus.FAILED,
                                    errorMessage = "${platform.displayName} 请求超时",
                                )
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            FeedFetchResult(platform, FeedFetchStatus.FAILED, errorMessage = e.message ?: "加载失败")
                        }
                        healthManager.recordResult(res)
                        if (res.status == FeedFetchStatus.FAILED || res.status == FeedFetchStatus.RATE_LIMITED) {
                            failedMap[platform] = res.errorMessage
                        }
                        if (res.items.isNotEmpty()) {
                            ingestFetchedItems(res.items)
                        }
                        ch.send(res)
                    }
                }
                repeat(eligible.size) {
                    val res = ch.receive()
                    if (res.items.isNotEmpty()) fetchedItems.addAll(res.items)
                }
            }
            ch.close()
        }

        var pool = store.queryItems(effectivePlatforms, topic, includeExpired = false, nowMs = now, limit = 260)
        var usedStaleFallback = false
        if (failedMap.isNotEmpty()) {
            val missingFailed = failedMap.keys.filter { fp -> pool.none { it.platform == fp } }.toSet()
            if (missingFailed.isNotEmpty()) {
                val staleForFailed = store.queryItems(missingFailed, topic, includeExpired = true, nowMs = now, limit = 60)
                if (staleForFailed.isNotEmpty()) {
                    pool = (pool + staleForFailed).distinctBy { it.globalId }
                    usedStaleFallback = true
                }
            }
        }
        if (pool.isEmpty()) {
            pool = store.queryItems(effectivePlatforms, topic, includeExpired = true, nowMs = now, limit = 220)
            usedStaleFallback = pool.isNotEmpty()
        }

        val exposedIds = store.loadExposedIds(effectivePlatforms)
        val viewedIds = store.loadViewedIds(effectivePlatforms)
        // Strictly exclude currently visible items + session dispatched items; NEVER clear hard exclusions!
        val hardExcludes = excludeGlobalIds + sessionDispatchedIds
        var ranked = rankAndMix(
            rawItems = pool,
            topic = topic,
            activePlatforms = effectivePlatforms,
            feedback = feedback,
            hardExcludeIds = hardExcludes,
            softExposedIds = exposedIds,
            viewedIds = viewedIds,
            targetCount = targetCount,
        )

        // If session-dispatched exhausted local pool on non-force initial load, relax ONLY session-dispatched
        // while keeping currentlyVisibleIds (`excludeGlobalIds`) and hard blocks 100% excluded!
        if (!forceRefresh && ranked.isEmpty() && pool.isNotEmpty()) {
            ranked = rankAndMix(
                rawItems = pool,
                topic = topic,
                activePlatforms = effectivePlatforms,
                feedback = feedback,
                hardExcludeIds = excludeGlobalIds,
                softExposedIds = exposedIds,
                viewedIds = viewedIds,
                targetCount = targetCount,
            )
        }

        if (!isBackground) {
            ranked.forEach { sessionDispatchedIds += it.globalId }
        }

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        val usedPlatforms = ranked.map { it.platform }.toSet()
        AggregatedFeedResponse(
            items = ranked,
            summaryHint = buildSummaryHint(topic, usedPlatforms, failedMap, usedStaleFallback),
            fromLocalCache = fetchedItems.isEmpty() && ranked.isNotEmpty(),
            noMoreFreshContent = forceRefresh && ranked.isEmpty(),
            elapsedMs = elapsedMs,
            activePlatformsUsed = usedPlatforms,
            failedPlatforms = failedMap.toMap(),
            hasMore = FeedPlatform.BILIBILI in effectivePlatforms || pool.size > ranked.size,
        )
    }

    /**
     * Unified Multi-Platform Search:
     * - Calls real online search APIs on platforms that support it (Bilibili, Bangumi, Zhihu when Official API enabled).
     * - Searches local persistent SQLite corpus for RSS/V2EX/Basic-Zhihu sources (never fakes site-wide search!).
     */
    suspend fun searchUnified(
        query: String,
        activePlatforms: Set<FeedPlatform>,
        sort: FeedSearchSort = FeedSearchSort.RELEVANCE,
        feedback: ArticleFeedbackProfile = ArticleFeedbackProfile(),
        limit: Int = 30,
    ): List<FeedItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank() || activePlatforms.isEmpty()) return@withContext emptyList()

        val localHits = store.searchLocal(clean, activePlatforms, limit = 40)
        val onlineHits = supervisorScope {
            activePlatforms.mapNotNull { platform ->
                val provider = providers[platform] ?: return@mapNotNull null
                if (!provider.capabilities.supportsOnlineSearch || !provider.isConfigured()) return@mapNotNull null
                async<List<FeedItem>> {
                    try {
                        concurrencyGate.withPermit {
                            withTimeoutOrNull(perProviderTimeoutMs) {
                                provider.searchOnline(clean, limit = 10)
                            }.orEmpty()
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            }.awaitAll().flatten()
        }

        val enrichedOnline = onlineHits.map { classifier.enrich(it) }
            .filter { qualityFilter.evaluate(it).allowed }
        val allScored = qualityScorer.scoreBatch(enrichedOnline + localHits)
        val deduped = deduplicator.deduplicate(allScored, classifier = classifier)
        val filtered = diversityEngine.filterHardBlocked(deduped, activePlatforms, feedback)
        val qLower = clean.lowercase(Locale.ROOT)

        when (sort) {
            FeedSearchSort.LATEST -> filtered.sortedByDescending { it.publishTimeSec }
            FeedSearchSort.HOT -> filtered.sortedByDescending { it.popularityScore * 0.7 + it.qualityScore * 0.3 }
            FeedSearchSort.RELEVANCE -> filtered.sortedByDescending { item ->
                val titleHit = if (item.title.lowercase(Locale.ROOT).contains(qLower)) 40.0 else 0.0
                val tagHit = if (item.tags.any { it.lowercase(Locale.ROOT).contains(qLower) }) 15.0 else 0.0
                titleHit + tagHit + item.qualityScore * 0.35 + item.popularityScore * 0.25
            }
        }.take(limit)
    }

    suspend fun fetchDetail(item: FeedItem): FeedDetailResult? = withContext(Dispatchers.IO) {
        providers[item.platform]?.fetchDetail(item)
    }

    fun recordGenuineExposure(item: FeedItem, viewed: Boolean = false) {
        store.markExposed(item.globalId, viewed)
        recommendationEngine?.recordGenuineExposure(
            type = RecContentType.ARTICLE,
            contentId = item.globalId,
            title = item.title,
            authorMid = item.biliExtra?.authorMid ?: 0L,
            category = item.primaryCategory,
            secondaryId = item.biliExtra?.canonicalRecId.orEmpty(),
            coverUrl = item.coverUrl,
        )
    }

    fun recordBehavior(item: FeedItem, behavior: RecBehaviorType, dwellMs: Long = 0L) {
        // Strictly isolate Third-Party interest dimensions (`tp:` prefix) from Bilibili interest weights!
        val isThirdParty = item.platform != FeedPlatform.BILIBILI
        val scopedCategory = if (isThirdParty) "tp:${item.primaryCategory}" else item.primaryCategory
        val scopedTags = if (isThirdParty) item.tags.map { "tp:$it" } else item.tags
        recommendationEngine?.recordBehavior(
            type = RecContentType.ARTICLE,
            contentId = item.globalId,
            behavior = behavior,
            title = item.title,
            authorMid = if (isThirdParty) 0L else (item.biliExtra?.authorMid ?: 0L),
            category = scopedCategory,
            secondaryId = item.biliExtra?.canonicalRecId.orEmpty(),
            coverUrl = item.coverUrl,
            dwellMs = dwellMs,
            tags = scopedTags,
        )
    }

    fun toggleLocalBookmark(item: FeedItem): Boolean = store.toggleBookmark(item, clockMs())

    fun loadLocalBookmarks(platformFilter: FeedPlatform? = null, query: String = "", limit: Int = 120): List<FeedItem> =
        store.loadBookmarkedItems(platformFilter, query, limit)

    fun getAllSourceStatuses(enabledPlatformIds: Set<String>): List<FeedSourceStatusInfo> {
        val now = clockMs()
        val counts = store.countByPlatform(now)
        return FeedPlatform.entries.map { platform ->
            val provider = providers[platform]
            val state = healthManager.getState(platform)
            FeedSourceStatusInfo(
                platform = platform,
                enabled = platform.id in enabledPlatformIds,
                configured = provider?.isConfigured() ?: !platform.requiresApiKey,
                lastSuccessAtMs = state.lastSuccessAtMs,
                cachedCount = counts[platform] ?: 0,
                isTemporarilyUnavailable = state.cooldownUntilMs > now,
                lastErrorMessage = state.lastErrorMessage,
            )
        }
    }

    fun clearPlatformCache(platform: FeedPlatform) {
        store.clearPlatformCache(platform)
        healthManager.clearPlatform(platform)
        sessionDispatchedIds.removeIf { it.startsWith("${platform.id}:") }
    }

    fun clearFeedCacheOnly() {
        store.clearCache()
        healthManager.clearAll()
        sessionDispatchedIds.clear()
    }

    private fun ingestFetchedItems(rawFetched: List<FeedItem>) {
        val classified = rawFetched.map { classifier.enrich(it) }
        val filtered = classified.mapNotNull { item ->
            val verdict = qualityFilter.evaluate(item)
            if (!verdict.allowed) null
            else if (verdict.penalty > 0.0) item.copy(qualityScore = (item.qualityScore - verdict.penalty).coerceAtLeast(20.0))
            else item
        }
        val scored = qualityScorer.scoreBatch(filtered)
        store.upsertItems(scored)
    }

    /**
     * Strict category-isolated & exposure-aware ranking:
     * - NEVER mixes unrelated categories when a niche channel has few items!
     * - Strictly excludes `hardExcludeIds` (currently visible + session dispatched + hard blocks).
     * - Strongly prioritizes unexposed items over previously exposed/read SQLite items.
     */
    private fun rankAndMix(
        rawItems: List<FeedItem>,
        topic: ArticleTopicTab,
        activePlatforms: Set<FeedPlatform>,
        feedback: ArticleFeedbackProfile,
        hardExcludeIds: Set<String>,
        softExposedIds: Set<String>,
        viewedIds: Set<String>,
        targetCount: Int,
    ): List<FeedItem> {
        if (rawItems.isEmpty()) return emptyList()
        val notHardExcluded = rawItems.filter { it.globalId !in hardExcludeIds }
        // Strict category isolation: ZERO cross-category fallback bleeding!
        val topicFiltered = notHardExcluded.filter { classifier.matchesTopic(it, topic) }
        if (topicFiltered.isEmpty()) return emptyList()

        // Tiered soft-cooldown relaxation (loaded != exposed != viewed; NEVER relaxes hardExcludeIds or hard blocks!):
        val freshUnexposed = topicFiltered.filter { it.globalId !in softExposedIds && it.globalId !in viewedIds }
        val working = if (freshUnexposed.size >= (targetCount / 2).coerceAtLeast(4)) {
            freshUnexposed
        } else {
            val seenNotViewed = topicFiltered
                .filter { it.globalId in softExposedIds && it.globalId !in viewedIds }
                .map { it.copy(qualityScore = (it.qualityScore - 22.0).coerceAtLeast(15.0)) }
            val merged = (freshUnexposed + seenNotViewed).distinctBy { it.globalId }
            if (merged.isNotEmpty() || hardExcludeIds.isNotEmpty()) {
                merged
            } else {
                // Only on initial/offline channel open (never on pull-to-refresh!), fall back to viewed cached items to prevent white screen
                topicFiltered.map { it.copy(qualityScore = (it.qualityScore - 35.0).coerceAtLeast(10.0)) }
            }
        }
        if (working.isEmpty()) return emptyList()

        val scored = qualityScorer.scoreBatch(working)
        val deduped = deduplicator.deduplicate(scored, classifier = classifier)
        val preRanked = if (topic == ArticleTopicTab.HOT_LIST) {
            popularityRanker.rankForHotList(deduped, limit = (targetCount * 2).coerceAtLeast(40))
        } else {
            deduped
        }
        return diversityEngine.mixAndRank(
            candidates = preRanked,
            topic = topic,
            enabledPlatforms = activePlatforms,
            feedback = feedback,
            interestBoostProvider = { computeInterestBoost(it) },
            targetCount = targetCount,
        )
    }

    private fun computeInterestBoost(item: FeedItem): Double {
        val engine = recommendationEngine ?: return 0.0
        val now = clockMs()
        val isThirdParty = item.platform != FeedPlatform.BILIBILI
        return runCatching {
            val catKey = if (isThirdParty) "tp:${item.primaryCategory}" else item.primaryCategory
            val catScore = engine.getInterestScore("category", catKey, now)
            val tagScore = item.tags.take(4).sumOf { t ->
                val tk = if (isThirdParty) "tp:${t.lowercase(Locale.ROOT)}" else t.lowercase(Locale.ROOT)
                engine.getInterestScore("keyword", tk, now)
            } * 0.5
            val authorMid = if (isThirdParty) 0L else (item.biliExtra?.authorMid ?: 0L)
            val authorScore = if (authorMid > 0L) engine.getInterestScore("author", authorMid.toString(), now) else 0.0
            (catScore * 2.4 + tagScore + authorScore * 1.8).coerceIn(-25.0, 35.0)
        }.getOrDefault(0.0)
    }

    private fun resolveEffectivePlatforms(topic: ArticleTopicTab, requested: Set<FeedPlatform>): Set<FeedPlatform> {
        if (topic == ArticleTopicTab.OTHER) {
            // Dedicated 「其他」 channel strictly excludes Bilibili!
            return requested.filter { it != FeedPlatform.BILIBILI && it in providers }.toSet()
        }
        if (topic == ArticleTopicTab.DYNAMICS) return setOf(FeedPlatform.BILIBILI)
        return requested.filter { it in providers }.toSet()
    }

    private fun buildSummaryHint(
        topic: ArticleTopicTab,
        usedPlatforms: Set<FeedPlatform>,
        failed: Map<FeedPlatform, String>,
        usedStaleFallback: Boolean,
    ): String {
        if (usedPlatforms.isEmpty() && failed.isNotEmpty()) {
            return "当前网络暂不可用，请稍后下拉重试"
        }
        if (usedStaleFallback) {
            return "已展示本地离线缓存内容 · 网络恢复后将自动更新"
        }
        if (usedPlatforms.size > 1) {
            val names = usedPlatforms.take(4).joinToString(" · ") { it.displayName }
            val extra = if (usedPlatforms.size > 4) " 等 ${usedPlatforms.size} 个平台" else ""
            return "聚合自 $names$extra"
        }
        return ""
    }
}
