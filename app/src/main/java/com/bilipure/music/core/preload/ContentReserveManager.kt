package com.bilipure.music.core.preload

import com.bilipure.music.core.music.MusicCandidate
import com.bilipure.music.core.music.MusicQualityFilter
import com.bilipure.music.core.music.MusicZone
import com.bilipure.music.core.recommend.ContentSimilarity
import com.bilipure.music.core.recommend.RecContentType
import com.bilipure.music.core.recommend.RecommendationConfig
import com.bilipure.music.core.recommend.RecommendationEngine
import com.bilipure.music.core.storage.ReservePoolMeta
import com.bilipure.music.core.storage.ReservePoolRow
import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.BiliArticleItem
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.LittleTvTab
import com.bilipure.music.domain.model.Track
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Snapshot of current persistent reserve stock & storage footprint for Settings UI and diagnostics.
 */
data class ReserveInventorySnapshot(
    val accountId: Long,
    val countsByPool: Map<String, Int>,
    val totalAvailableItems: Int,
    val estimatedStorageBytes: Long,
) {
    val featuredArticleCount: Int get() = countsByPool[ContentReserveConfig.articlePoolKey(ArticleTopicTab.ALL)] ?: 0
    val totalArticleCount: Int get() = countsByPool.filterKeys { it.startsWith("article:") }.values.sum()
    val totalVideoCount: Int get() = countsByPool.filterKeys { it.startsWith("video:") }.values.sum()
    val totalMusicZoneCount: Int get() = countsByPool.filterKeys { it.startsWith("music_zone:") }.values.sum()
    val daily24Count: Int get() = countsByPool[ContentReserveConfig.DAILY24_POOL_KEY] ?: 0
    val heartbeatCount: Int get() = countsByPool[ContentReserveConfig.HEARTBEAT_POOL_KEY] ?: 0
}

/**
 * Result of popping a batch from the persistent reserve pool (Layer 1 fresh or Layer 2 secondary).
 */
data class ReservePopResult<T>(
    val items: List<T>,
    val layer: Int, // 1 = fresh unexposed reserve, 2 = secondary valid reserve
    val remainingAvailable: Int,
    val needsRefill: Boolean,
    val nextPageCursor: Int,
    val nextOffsetCursor: String,
    val elapsedMs: Long,
)

/**
 * Callback interface supplied by the application container so [ContentReserveManager] can trigger
 * bounded online refills for each content domain while staying 100% unit-testable with fakes.
 */
interface ReserveRefillExecutor {
    suspend fun fetchArticles(topic: ArticleTopicTab, page: Int, dynamicOffset: String): Pair<List<BiliArticleItem>, String>
    suspend fun fetchVideos(tab: LittleTvTab, page: Int): List<BiliVideoItem>
    suspend fun fetchMusicZone(zone: MusicZone): List<Track>
    suspend fun fetchDaily24Candidates(): List<Track>
    suspend fun fetchHeartbeatCandidates(allowAi: Boolean): List<Track>
}

/**
 * Unified Smart Content Reserve & Preload Manager:
 * - Account-isolated persistent SQLite reserves across Articles, Videos, 4 Music Zones, Daily 24, and Heartbeat Mode
 * - Transactional atomic pop so concurrent refreshes never consume the same batch twice
 * - Strict Heartbeat pure-discovery enforcement (excludes favorites & alternate uploads; invalidates on new favorites)
 * - Coordinates P0..P5 refill scheduling through [PreloadScheduler] with zero AI calls in background workers
 * - Tracks exposure separately from reserve storage so unviewed prefetched items are never marked read/seen.
 */
class ContentReserveManager(
    val store: ContentReserveStore,
    val scheduler: PreloadScheduler,
    private val recommendationEngine: RecommendationEngine,
    private val qualityFilter: MusicQualityFilter,
    private val accountIdProvider: () -> Long,
    private val extraCacheDir: File? = null,
    private val onClearInMemoryReservoirs: () -> Unit = {},
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Volatile
    private var refillExecutor: ReserveRefillExecutor? = null

    private val tasteVersion = AtomicLong(1L)
    private val articleExposureCounter = AtomicInteger(0)
    private val activePoolMutexes = ConcurrentHashMap<String, Any>()

    fun attachRefillExecutor(executor: ReserveRefillExecutor) {
        refillExecutor = executor
    }

    fun currentAccountId(): Long = runCatching { accountIdProvider() }.getOrDefault(0L)

    fun currentTasteVersion(): Long = tasteVersion.get()

    private fun lockFor(accountId: Long, poolKey: String): Any =
        activePoolMutexes.computeIfAbsent("$accountId|$poolKey") { Any() }

    // =========================================================================
    // Usage & Exposure Tracking (Separates Fetched / Stored / Dispatched / Exposed)
    // =========================================================================

    fun recordPoolVisit(poolKey: String) {
        val acc = currentAccountId()
        val now = clockMs()
        val prev = store.getMeta(acc, poolKey)
        store.upsertMeta(
            prev.copy(
                lastVisitedAtMs = now,
                visitCount = prev.visitCount + 1,
            )
        )
    }

    fun onArticleGenuineExposure(topic: ArticleTopicTab, item: BiliArticleItem) {
        val acc = currentAccountId()
        store.markExposed(acc, ReserveContentType.ARTICLE.id, item.canonicalRecId, viewed = false)
        val count = articleExposureCounter.incrementAndGet()
        if (count % ContentReserveConfig.ARTICLE_EXPOSURE_CHECK_INTERVAL == 0) {
            maybeScheduleArticleRefill(topic, priority = PreloadPriority.P2_ACTIVE_PARTITION)
        }
    }

    fun onArticleOpened(topic: ArticleTopicTab, item: BiliArticleItem) {
        val acc = currentAccountId()
        store.markExposed(acc, ReserveContentType.ARTICLE.id, item.canonicalRecId, viewed = true)
        // Reading an article / comments is an ideal idle window to silently top up stock!
        maybeScheduleArticleRefill(topic, priority = PreloadPriority.P2_ACTIVE_PARTITION)
    }

    fun onVideoGenuineExposure(item: BiliVideoItem) {
        val acc = currentAccountId()
        store.markExposed(acc, ReserveContentType.VIDEO.id, item.bvid, viewed = false)
    }

    fun onHeartbeatTrackPlayed(track: Track) {
        val acc = currentAccountId()
        val now = clockMs()
        store.markExposed(acc, ReserveContentType.HEARTBEAT.id, track.bvid, viewed = true)
        store.claimRowsAtomic(acc, ContentReserveConfig.HEARTBEAT_POOL_KEY, listOf(track.bvid), now, allowAlreadyConsumed = true)
    }

    /**
     * Immediately purges a newly favorited song (and all cross-uploader duplicates with matching
     * canonical song key or normalized title) from the Heartbeat pending reserve!
     */
    fun onFavoriteAdded(track: Track): Int {
        val acc = currentAccountId()
        val id = qualityFilter.identify(MusicCandidate(track = track))
        val removed = store.removeByKeys(
            accountId = acc,
            poolKey = ContentReserveConfig.HEARTBEAT_POOL_KEY,
            contentType = ReserveContentType.HEARTBEAT.id,
            contentIds = listOf(track.bvid),
            secondaryIds = listOf(id.canonicalSongKey),
            normalizedTitles = listOfNotNull(id.canonicalTitle.takeIf { it.length >= 2 }),
        )
        // Also prune from Daily 24 candidates so favorites don't hog fresh Daily 24 slots
        store.removeByKeys(
            accountId = acc,
            poolKey = ContentReserveConfig.DAILY24_POOL_KEY,
            contentType = ReserveContentType.DAILY24.id,
            contentIds = listOf(track.bvid),
            secondaryIds = listOf(id.canonicalSongKey),
        )
        return removed
    }

    /**
     * Triggered when user unfavorites a track or taste shifts significantly:
     * increments taste version and clears stale Heartbeat reserve so fresh taste scoring runs.
     */
    fun onTasteChanged() {
        val nextVer = tasteVersion.incrementAndGet()
        val acc = currentAccountId()
        store.deletePool(acc, ContentReserveConfig.HEARTBEAT_POOL_KEY)
        val meta = store.getMeta(acc, ContentReserveConfig.HEARTBEAT_POOL_KEY)
        store.upsertMeta(meta.copy(tasteVersion = nextVer))
    }

    // =========================================================================
    // 1. Article Reserve Pool (Featured: 200 / <80; Other tabs: 60 / <25)
    // =========================================================================

    fun ingestArticles(
        topic: ArticleTopicTab,
        items: List<BiliArticleItem>,
        source: String = "online",
        nextPageCursor: Int? = null,
        nextOffsetCursor: String? = null,
        markConsumed: Boolean = false,
    ): Int {
        if (items.isEmpty() || topic == ArticleTopicTab.DYNAMICS) return 0
        val acc = currentAccountId()
        val now = clockMs()
        val spec = ContentReserveConfig.specForArticle(topic)
        val rows = items.mapIndexedNotNull { idx, item ->
            val cid = item.canonicalRecId
            if (cid.isBlank()) return@mapIndexedNotNull null
            if (recommendationEngine.isPermanentlyDisliked(RecContentType.ARTICLE, cid, item.secondaryRecId)) {
                return@mapIndexedNotNull null
            }
            val payload = runCatching { json.encodeToString(item) }.getOrNull() ?: return@mapIndexedNotNull null
            val normTitle = ContentSimilarity.normalizeTitle(item.title)
            ReservePoolRow(
                accountId = acc,
                poolKey = spec.poolKey,
                contentType = spec.contentType.id,
                category = topic.name,
                contentId = cid,
                secondaryId = item.secondaryRecId,
                normalizedTitle = normTitle,
                title = item.title,
                author = item.authorName,
                authorMid = item.authorMid,
                coverUrl = item.coverUrl,
                payloadJson = payload,
                score = (100.0 - idx * 0.5).coerceAtLeast(10.0),
                source = source,
                tasteVersion = tasteVersion.get(),
                ingestedAtMs = now,
                lastShownAtMs = if (markConsumed) now else 0L,
                consumed = markConsumed,
                expiresAtMs = now + spec.ttlMs,
            )
        }
        if (rows.isEmpty()) return 0
        store.upsertRows(rows, maxCapPerPool = spec.maxCap)
        if (nextPageCursor != null || nextOffsetCursor != null) {
            val prev = store.getMeta(acc, spec.poolKey)
            store.upsertMeta(
                prev.copy(
                    lastRefilledAtMs = now,
                    nextPageCursor = nextPageCursor?.coerceAtLeast(1) ?: prev.nextPageCursor,
                    nextOffsetCursor = nextOffsetCursor ?: prev.nextOffsetCursor,
                )
            )
        }
        return rows.size
    }

    fun popArticleBatch(
        topic: ArticleTopicTab,
        count: Int = 15,
        feedbackProfile: ArticleFeedbackProfile = ArticleFeedbackProfile(),
        activeFeedIds: Set<Long> = emptySet(),
        allowSecondaryLayer: Boolean = true,
    ): ReservePopResult<BiliArticleItem>? {
        if (topic == ArticleTopicTab.DYNAMICS) return null
        val startNs = System.nanoTime()
        val acc = currentAccountId()
        val now = clockMs()
        val spec = ContentReserveConfig.specForArticle(topic)
        val hiddenIds = feedbackProfile.hiddenArticleIds.toSet()
        val activeIdStrings = activeFeedIds.map { it.toString() }.toHashSet()

        synchronized(lockFor(acc, spec.poolKey)) {
            fun trySelect(onlyUnconsumed: Boolean, onlyUnexposed: Boolean, allowAlreadyConsumedClaim: Boolean): List<BiliArticleItem> {
                val rows = store.queryRows(
                    accountId = acc,
                    poolKey = spec.poolKey,
                    onlyUnconsumed = onlyUnconsumed,
                    onlyUnexposed = onlyUnexposed,
                    nowMs = now,
                    limit = (count * 5).coerceAtLeast(60),
                )
                if (rows.isEmpty()) return emptyList()

                val candidates = ArrayList<Pair<ReservePoolRow, BiliArticleItem>>(count)
                val batchFps = ArrayList<ContentSimilarity.ContentFingerprint>(count)
                val authorCounts = HashMap<String, Int>()
                val staleIds = mutableListOf<String>()

                for (row in rows) {
                    if (candidates.size >= count) break
                    val item = runCatching { json.decodeFromString<BiliArticleItem>(row.payloadJson) }.getOrNull()
                    if (item == null) {
                        staleIds += row.contentId
                        continue
                    }
                    if (!com.bilipure.music.core.ai.ArticleRelevance.accepts(topic, item)) {
                        staleIds += row.contentId
                        continue
                    }
                    if (item.id in activeFeedIds || item.id in hiddenIds) continue
                    val cid = item.canonicalRecId
                    val sid = item.secondaryRecId
                    if (cid in activeIdStrings || (sid.isNotBlank() && sid in activeIdStrings)) continue
                    if (feedbackProfile.dislikedAuthors.any { it.equals(item.authorName, ignoreCase = true) }) {
                        staleIds += row.contentId
                        continue
                    }
                    if (feedbackProfile.mutedKeywords.any { kw ->
                            kw.isNotBlank() && "${item.title} ${item.summary} ${item.categoryName}".contains(kw, ignoreCase = true)
                        }
                    ) {
                        staleIds += row.contentId
                        continue
                    }
                    if (recommendationEngine.isPermanentlyDisliked(RecContentType.ARTICLE, cid, sid)) {
                        staleIds += row.contentId
                        continue
                    }
                    if (onlyUnconsumed && recommendationEngine.shouldBlockCandidate(
                            type = RecContentType.ARTICLE,
                            contentId = cid,
                            secondaryId = sid,
                            title = item.title,
                            authorMid = item.authorMid,
                            coverUrl = item.coverUrl,
                        )
                    ) {
                        continue
                    }
                    val fp = ContentSimilarity.fingerprintOf(
                        contentId = cid,
                        title = item.title,
                        secondaryId = sid,
                        authorMid = item.authorMid,
                        coverUrl = item.coverUrl,
                    )
                    if (batchFps.any { ContentSimilarity.isNearDuplicate(fp, it) }) continue
                    val aKey = if (item.authorMid > 0L) "mid:${item.authorMid}" else item.authorName.lowercase()
                    if ((authorCounts[aKey] ?: 0) >= RecommendationConfig.MAX_SAME_AUTHOR_IN_10) continue
                    if (candidates.lastOrNull()?.second?.let {
                            (if (it.authorMid > 0L) "mid:${it.authorMid}" else it.authorName.lowercase()) == aKey
                        } == true
                    ) {
                        continue
                    }
                    authorCounts[aKey] = (authorCounts[aKey] ?: 0) + 1
                    batchFps += fp
                    candidates += row to item
                }

                if (staleIds.isNotEmpty()) {
                    store.removeByKeys(acc, spec.poolKey, spec.contentType.id, contentIds = staleIds)
                }
                if (candidates.isEmpty()) return emptyList()

                val claimedIds = store.claimRowsAtomic(
                    accountId = acc,
                    poolKey = spec.poolKey,
                    contentIds = candidates.map { it.first.contentId },
                    shownAtMs = now,
                    allowAlreadyConsumed = allowAlreadyConsumedClaim,
                )
                return candidates.filter { it.first.contentId in claimedIds }.map { it.second }
            }

            // Layer 1: Fresh unconsumed + unexposed quality items
            var layer = 1
            var picked = trySelect(onlyUnconsumed = true, onlyUnexposed = true, allowAlreadyConsumedClaim = false)

            // Layer 2: Secondary valid reserve items (excluding active screen & disliked)
            if (picked.isEmpty() && allowSecondaryLayer) {
                layer = 2
                picked = trySelect(onlyUnconsumed = false, onlyUnexposed = false, allowAlreadyConsumedClaim = true)
            }
            if (picked.isEmpty()) return null

            // Mark only as session-dispatched (NOT persisted as exposed until viewport >= 1s!)
            recommendationEngine.markDispatchedBatch(
                RecContentType.ARTICLE,
                picked.map { it.canonicalRecId to it.secondaryRecId },
            )
            val meta = store.getMeta(acc, spec.poolKey)
            val remaining = store.countAvailable(acc, spec.poolKey, now)
            val (_, trigger) = ContentReserveConfig.effectiveThresholds(spec, meta, now)
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            return ReservePopResult(
                items = picked,
                layer = layer,
                remainingAvailable = remaining,
                needsRefill = remaining < trigger,
                nextPageCursor = meta.nextPageCursor,
                nextOffsetCursor = meta.nextOffsetCursor,
                elapsedMs = elapsedMs,
            )
        }
    }

    // =========================================================================
    // 2. Video Reserve Pool (150 target / <60 trigger)
    // =========================================================================

    fun ingestVideos(
        tab: LittleTvTab,
        items: List<BiliVideoItem>,
        source: String = "online",
        nextPageCursor: Int? = null,
        markConsumed: Boolean = false,
    ): Int {
        if (items.isEmpty() || tab == LittleTvTab.FOLLOWING || tab == LittleTvTab.RANKING) return 0
        val acc = currentAccountId()
        val now = clockMs()
        val spec = ContentReserveConfig.specForVideo(tab)
        val rows = items.mapIndexedNotNull { idx, item ->
            if (item.bvid.isBlank()) return@mapIndexedNotNull null
            val sid = if (item.aid > 0L) "aid:${item.aid}" else ""
            if (recommendationEngine.isPermanentlyDisliked(RecContentType.VIDEO, item.bvid, sid)) {
                return@mapIndexedNotNull null
            }
            val payload = runCatching { json.encodeToString(item) }.getOrNull() ?: return@mapIndexedNotNull null
            ReservePoolRow(
                accountId = acc,
                poolKey = spec.poolKey,
                contentType = spec.contentType.id,
                category = tab.name,
                contentId = item.bvid,
                secondaryId = sid,
                normalizedTitle = ContentSimilarity.normalizeTitle(item.title),
                title = item.title,
                author = item.authorName,
                authorMid = item.authorMid,
                coverUrl = item.coverUrl,
                payloadJson = payload,
                score = (100.0 - idx * 0.5).coerceAtLeast(10.0),
                source = source,
                tasteVersion = tasteVersion.get(),
                ingestedAtMs = now,
                lastShownAtMs = if (markConsumed) now else 0L,
                consumed = markConsumed,
                expiresAtMs = now + spec.ttlMs,
            )
        }
        if (rows.isEmpty()) return 0
        store.upsertRows(rows, maxCapPerPool = spec.maxCap)
        if (nextPageCursor != null) {
            val prev = store.getMeta(acc, spec.poolKey)
            store.upsertMeta(prev.copy(lastRefilledAtMs = now, nextPageCursor = nextPageCursor.coerceAtLeast(1)))
        }
        return rows.size
    }

    fun popVideoBatch(
        tab: LittleTvTab,
        count: Int = 15,
        activeBvids: Set<String> = emptySet(),
        allowSecondaryLayer: Boolean = true,
    ): ReservePopResult<BiliVideoItem>? {
        if (tab == LittleTvTab.FOLLOWING || tab == LittleTvTab.RANKING) return null
        val startNs = System.nanoTime()
        val acc = currentAccountId()
        val now = clockMs()
        val spec = ContentReserveConfig.specForVideo(tab)

        synchronized(lockFor(acc, spec.poolKey)) {
            fun trySelect(onlyUnconsumed: Boolean, onlyUnexposed: Boolean, allowAlreadyConsumedClaim: Boolean): List<BiliVideoItem> {
                val rows = store.queryRows(
                    accountId = acc,
                    poolKey = spec.poolKey,
                    onlyUnconsumed = onlyUnconsumed,
                    onlyUnexposed = onlyUnexposed,
                    nowMs = now,
                    limit = (count * 5).coerceAtLeast(60),
                )
                if (rows.isEmpty()) return emptyList()

                val candidates = ArrayList<Pair<ReservePoolRow, BiliVideoItem>>(count)
                val batchFps = ArrayList<ContentSimilarity.ContentFingerprint>(count)
                val authorCounts = HashMap<String, Int>()
                val staleIds = mutableListOf<String>()

                for (row in rows) {
                    if (candidates.size >= count) break
                    val item = runCatching { json.decodeFromString<BiliVideoItem>(row.payloadJson) }.getOrNull()
                    if (item == null) {
                        staleIds += row.contentId
                        continue
                    }
                    if (item.bvid in activeBvids) continue
                    val sid = if (item.aid > 0L) "aid:${item.aid}" else ""
                    if (recommendationEngine.isPermanentlyDisliked(RecContentType.VIDEO, item.bvid, sid)) {
                        staleIds += row.contentId
                        continue
                    }
                    if (onlyUnconsumed && recommendationEngine.shouldBlockCandidate(
                            type = RecContentType.VIDEO,
                            contentId = item.bvid,
                            secondaryId = sid,
                            title = item.title,
                            authorMid = item.authorMid,
                            durationSec = item.durationSec,
                            coverUrl = item.coverUrl,
                        )
                    ) {
                        continue
                    }
                    val fp = ContentSimilarity.fingerprintOf(
                        contentId = item.bvid,
                        title = item.title,
                        secondaryId = sid,
                        authorMid = item.authorMid,
                        durationSec = item.durationSec,
                        coverUrl = item.coverUrl,
                    )
                    if (batchFps.any { ContentSimilarity.isNearDuplicate(fp, it) }) continue
                    val aKey = if (item.authorMid > 0L) "mid:${item.authorMid}" else item.authorName.lowercase()
                    if ((authorCounts[aKey] ?: 0) >= RecommendationConfig.MAX_SAME_AUTHOR_IN_10) continue
                    if (candidates.lastOrNull()?.second?.let {
                            (if (it.authorMid > 0L) "mid:${it.authorMid}" else it.authorName.lowercase()) == aKey
                        } == true
                    ) {
                        continue
                    }
                    authorCounts[aKey] = (authorCounts[aKey] ?: 0) + 1
                    batchFps += fp
                    candidates += row to item
                }

                if (staleIds.isNotEmpty()) {
                    store.removeByKeys(acc, spec.poolKey, spec.contentType.id, contentIds = staleIds)
                }
                if (candidates.isEmpty()) return emptyList()

                val claimed = store.claimRowsAtomic(
                    accountId = acc,
                    poolKey = spec.poolKey,
                    contentIds = candidates.map { it.first.contentId },
                    shownAtMs = now,
                    allowAlreadyConsumed = allowAlreadyConsumedClaim,
                )
                return candidates.filter { it.first.contentId in claimed }.map { it.second }
            }

            var layer = 1
            var picked = trySelect(onlyUnconsumed = true, onlyUnexposed = true, allowAlreadyConsumedClaim = false)
            if (picked.isEmpty() && allowSecondaryLayer) {
                layer = 2
                picked = trySelect(onlyUnconsumed = false, onlyUnexposed = false, allowAlreadyConsumedClaim = true)
            }
            if (picked.isEmpty()) return null

            recommendationEngine.markDispatchedBatch(
                RecContentType.VIDEO,
                picked.map { it.bvid to (if (it.aid > 0L) "aid:${it.aid}" else "") },
            )
            val meta = store.getMeta(acc, spec.poolKey)
            val remaining = store.countAvailable(acc, spec.poolKey, now)
            val (_, trigger) = ContentReserveConfig.effectiveThresholds(spec, meta, now)
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            return ReservePopResult(
                items = picked,
                layer = layer,
                remainingAvailable = remaining,
                needsRefill = remaining < trigger,
                nextPageCursor = meta.nextPageCursor,
                nextOffsetCursor = "",
                elapsedMs = elapsedMs,
            )
        }
    }

    // =========================================================================
    // 3. Music Zone Reserve Pool (120 per zone / <40 trigger, strict classification preserved)
    // =========================================================================

    fun ingestMusicZoneTracks(
        zone: MusicZone,
        tracks: List<Track>,
        source: String = "zone_engine",
        markConsumed: Boolean = false,
    ): Int {
        if (tracks.isEmpty()) return 0
        val acc = currentAccountId()
        val now = clockMs()
        val spec = ContentReserveConfig.specForMusicZone(zone)
        val rows = tracks.mapIndexedNotNull { idx, track ->
            if (track.bvid.isBlank()) return@mapIndexedNotNull null
            val payload = runCatching { json.encodeToString(track) }.getOrNull() ?: return@mapIndexedNotNull null
            val id = qualityFilter.identify(MusicCandidate(track = track))
            ReservePoolRow(
                accountId = acc,
                poolKey = spec.poolKey,
                contentType = spec.contentType.id,
                category = zone.id,
                contentId = track.bvid,
                secondaryId = id.canonicalSongKey,
                normalizedTitle = id.canonicalTitle,
                title = track.cleanTitle.ifBlank { track.title },
                author = track.artist,
                authorMid = track.artistMid,
                coverUrl = track.coverUrl,
                payloadJson = payload,
                score = (100.0 - idx * 0.4).coerceAtLeast(10.0),
                source = source,
                tasteVersion = tasteVersion.get(),
                ingestedAtMs = now,
                lastShownAtMs = if (markConsumed) now else 0L,
                consumed = markConsumed,
                expiresAtMs = now + spec.ttlMs,
            )
        }
        if (rows.isEmpty()) return 0
        store.upsertRows(rows, maxCapPerPool = spec.maxCap)
        val prev = store.getMeta(acc, spec.poolKey)
        store.upsertMeta(prev.copy(lastRefilledAtMs = now))
        return rows.size
    }

    fun loadMusicZoneSeedTracks(zone: MusicZone, limit: Int = 120): List<Track> {
        val acc = currentAccountId()
        val now = clockMs()
        val spec = ContentReserveConfig.specForMusicZone(zone)
        return store.queryRows(acc, spec.poolKey, onlyUnconsumed = false, onlyUnexposed = false, nowMs = now, limit = limit)
            .mapNotNull { runCatching { json.decodeFromString<Track>(it.payloadJson) }.getOrNull() }
    }

    fun popMusicZoneBatch(
        zone: MusicZone,
        count: Int = 40,
        activeBvids: Set<String> = emptySet(),
        crossZoneBvids: Set<String> = emptySet(),
        allowSecondaryLayer: Boolean = false,
    ): ReservePopResult<Track>? {
        val startNs = System.nanoTime()
        val acc = currentAccountId()
        val now = clockMs()
        val spec = ContentReserveConfig.specForMusicZone(zone)
        synchronized(lockFor(acc, spec.poolKey)) {
            fun trySelect(onlyUnconsumed: Boolean, allowAlreadyConsumedClaim: Boolean): List<Track> {
                val rows = store.queryRows(
                    accountId = acc,
                    poolKey = spec.poolKey,
                    onlyUnconsumed = onlyUnconsumed,
                    onlyUnexposed = false,
                    nowMs = now,
                    limit = (count * 4).coerceAtLeast(120),
                )
                val picked = ArrayList<Pair<ReservePoolRow, Track>>(count)
                val seenCanon = HashSet<String>()
                val artistCounts = HashMap<String, Int>()
                for (row in rows) {
                    if (picked.size >= count) break
                    val t = runCatching { json.decodeFromString<Track>(row.payloadJson) }.getOrNull() ?: continue
                    if (t.bvid in activeBvids || t.bvid in crossZoneBvids) continue
                    val canon = row.secondaryId.ifBlank { qualityFilter.canonicalKeyForTrack(t) }
                    if (!seenCanon.add(canon)) continue
                    val aKey = t.artist.lowercase()
                    if ((artistCounts[aKey] ?: 0) >= 4) continue
                    artistCounts[aKey] = (artistCounts[aKey] ?: 0) + 1
                    picked += row to t
                }
                if (picked.isEmpty()) return emptyList()
                val claimed = store.claimRowsAtomic(
                    accountId = acc,
                    poolKey = spec.poolKey,
                    contentIds = picked.map { it.first.contentId },
                    shownAtMs = now,
                    allowAlreadyConsumed = allowAlreadyConsumedClaim,
                )
                return picked.filter { it.first.contentId in claimed }.map { it.second }
            }

            var layer = 1
            var selected = trySelect(onlyUnconsumed = true, allowAlreadyConsumedClaim = false)
            if (selected.isEmpty() && allowSecondaryLayer) {
                layer = 2
                selected = trySelect(onlyUnconsumed = false, allowAlreadyConsumedClaim = true)
            }
            if (selected.isEmpty()) return null

            val meta = store.getMeta(acc, spec.poolKey)
            val remaining = store.countAvailable(acc, spec.poolKey, now)
            val (_, trigger) = ContentReserveConfig.effectiveThresholds(spec, meta, now)
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            return ReservePopResult(
                items = selected,
                layer = layer,
                remainingAvailable = remaining,
                needsRefill = remaining < trigger,
                nextPageCursor = meta.nextPageCursor,
                nextOffsetCursor = "",
                elapsedMs = elapsedMs,
            )
        }
    }

    // =========================================================================
    // 4. Daily 24 Candidate Reserve (72 target / <24 trigger)
    // =========================================================================

    fun ingestDaily24Candidates(tracks: List<Track>, source: String = "daily_pool"): Int {
        if (tracks.isEmpty()) return 0
        val acc = currentAccountId()
        val now = clockMs()
        val spec = ContentReserveConfig.DAILY24_SPEC
        val rows = tracks.mapIndexedNotNull { idx, track ->
            if (track.bvid.isBlank()) return@mapIndexedNotNull null
            val payload = runCatching { json.encodeToString(track) }.getOrNull() ?: return@mapIndexedNotNull null
            val id = qualityFilter.identify(MusicCandidate(track = track))
            ReservePoolRow(
                accountId = acc,
                poolKey = spec.poolKey,
                contentType = spec.contentType.id,
                category = "daily24",
                contentId = track.bvid,
                secondaryId = id.canonicalSongKey,
                normalizedTitle = id.canonicalTitle,
                title = track.cleanTitle.ifBlank { track.title },
                author = track.artist,
                authorMid = track.artistMid,
                coverUrl = track.coverUrl,
                payloadJson = payload,
                score = (100.0 - idx * 0.5).coerceAtLeast(10.0),
                source = source,
                tasteVersion = tasteVersion.get(),
                ingestedAtMs = now,
                expiresAtMs = now + spec.ttlMs,
            )
        }
        if (rows.isEmpty()) return 0
        store.upsertRows(rows, maxCapPerPool = spec.maxCap)
        val prev = store.getMeta(acc, spec.poolKey)
        store.upsertMeta(prev.copy(lastRefilledAtMs = now))
        return rows.size
    }

    fun loadDaily24ReserveCandidates(limit: Int = ContentReserveConfig.DAILY24_TARGET): List<MusicCandidate> {
        val acc = currentAccountId()
        val now = clockMs()
        return store.queryRows(acc, ContentReserveConfig.DAILY24_POOL_KEY, onlyUnconsumed = false, onlyUnexposed = false, nowMs = now, limit = limit)
            .mapNotNull { runCatching { json.decodeFromString<Track>(it.payloadJson) }.getOrNull() }
            .map { MusicCandidate(track = it) }
    }

    // =========================================================================
    // 5. Heartbeat Pure-Discovery Reserve (60 target / <20 trigger, ZERO Red-Heart Mixing!)
    // =========================================================================

    fun ingestHeartbeatTracks(
        tracks: List<Track>,
        redHeartTracks: List<Track>,
        source: String = "heartbeat_local",
    ): Int {
        if (tracks.isEmpty()) return 0
        val acc = currentAccountId()
        val now = clockMs()
        val spec = ContentReserveConfig.HEARTBEAT_SPEC

        val heartBvids = redHeartTracks.map { it.bvid }.toHashSet()
        val heartCanonicals = HashSet<String>()
        val heartTitles = HashSet<String>()
        for (fav in redHeartTracks) {
            val id = qualityFilter.identify(MusicCandidate(track = fav))
            heartCanonicals += id.canonicalSongKey
            if (id.canonicalTitle.length >= 2) heartTitles += id.canonicalTitle
        }

        val rows = tracks.mapIndexedNotNull { idx, track ->
            if (track.bvid.isBlank() || track.bvid in heartBvids) return@mapIndexedNotNull null
            val id = qualityFilter.identify(MusicCandidate(track = track))
            if (id.canonicalSongKey in heartCanonicals) return@mapIndexedNotNull null
            if (id.canonicalTitle.length >= 2 && id.canonicalTitle in heartTitles) return@mapIndexedNotNull null
            val payload = runCatching { json.encodeToString(track) }.getOrNull() ?: return@mapIndexedNotNull null
            ReservePoolRow(
                accountId = acc,
                poolKey = spec.poolKey,
                contentType = spec.contentType.id,
                category = "heartbeat",
                contentId = track.bvid,
                secondaryId = id.canonicalSongKey,
                normalizedTitle = id.canonicalTitle,
                title = track.cleanTitle.ifBlank { track.title },
                author = track.artist,
                authorMid = track.artistMid,
                coverUrl = track.coverUrl,
                payloadJson = payload,
                score = (100.0 - idx * 0.6).coerceAtLeast(10.0),
                source = source,
                tasteVersion = tasteVersion.get(),
                ingestedAtMs = now,
                expiresAtMs = now + spec.ttlMs,
            )
        }
        if (rows.isEmpty()) return 0
        store.upsertRows(rows, maxCapPerPool = spec.maxCap)
        val prev = store.getMeta(acc, spec.poolKey)
        store.upsertMeta(prev.copy(lastRefilledAtMs = now, tasteVersion = tasteVersion.get()))
        return rows.size
    }

    /**
     * Atomically pops pure-discovery tracks for Heartbeat Mode.
     * STRICT GUARANTEE: NEVER returns any song in [redHeartTracks] (checked by BVID, canonical song key,
     * AND normalized title for cross-uploader duplicates) and NEVER inserts Red-Heart tracks as fallback!
     */
    fun popHeartbeatBatch(
        count: Int = 10,
        redHeartTracks: List<Track>,
        excludeBvids: Set<String> = emptySet(),
        excludeCanonicals: Set<String> = emptySet(),
    ): ReservePopResult<Track>? {
        val startNs = System.nanoTime()
        val acc = currentAccountId()
        val now = clockMs()
        val spec = ContentReserveConfig.HEARTBEAT_SPEC

        val blockedBvids = HashSet<String>(excludeBvids)
        val blockedCanonicals = HashSet<String>(excludeCanonicals)
        val blockedTitles = HashSet<String>()
        for (fav in redHeartTracks) {
            blockedBvids += fav.bvid
            val id = qualityFilter.identify(MusicCandidate(track = fav))
            blockedCanonicals += id.canonicalSongKey
            if (id.canonicalTitle.length >= 2) blockedTitles += id.canonicalTitle
        }

        synchronized(lockFor(acc, spec.poolKey)) {
            val rows = store.queryRows(
                accountId = acc,
                poolKey = spec.poolKey,
                onlyUnconsumed = true,
                onlyUnexposed = true,
                nowMs = now,
                limit = (count * 5).coerceAtLeast(60),
            )
            if (rows.isEmpty()) return null

            val picked = ArrayList<Pair<ReservePoolRow, Track>>(count)
            val staleFavIds = mutableListOf<String>()
            val seenCanon = HashSet<String>(blockedCanonicals)
            val seenTitles = HashSet<String>(blockedTitles)
            val artistCounts = HashMap<String, Int>()

            for (row in rows) {
                if (picked.size >= count) break
                val track = runCatching { json.decodeFromString<Track>(row.payloadJson) }.getOrNull()
                if (track == null) {
                    staleFavIds += row.contentId
                    continue
                }
                val id = qualityFilter.identify(MusicCandidate(track = track))
                if (track.bvid in blockedBvids || id.canonicalSongKey in blockedCanonicals ||
                    (id.canonicalTitle.length >= 2 && id.canonicalTitle in blockedTitles)
                ) {
                    // Clean up newly favorited track from reserve immediately
                    staleFavIds += row.contentId
                    continue
                }
                if (id.canonicalSongKey in seenCanon || (id.canonicalTitle.length >= 2 && id.canonicalTitle in seenTitles)) {
                    continue
                }
                val aKey = id.artistKey.ifBlank { track.artist.lowercase() }
                if ((artistCounts[aKey] ?: 0) >= 2) continue
                if (picked.lastOrNull()?.second?.artist?.equals(track.artist, ignoreCase = true) == true) continue

                artistCounts[aKey] = (artistCounts[aKey] ?: 0) + 1
                seenCanon += id.canonicalSongKey
                if (id.canonicalTitle.length >= 2) seenTitles += id.canonicalTitle
                picked += row to track
            }

            if (staleFavIds.isNotEmpty()) {
                store.removeByKeys(acc, spec.poolKey, spec.contentType.id, contentIds = staleFavIds)
            }
            if (picked.isEmpty()) return null

            val claimed = store.claimRowsAtomic(
                accountId = acc,
                poolKey = spec.poolKey,
                contentIds = picked.map { it.first.contentId },
                shownAtMs = now,
                allowAlreadyConsumed = false,
            )
            val finalTracks = picked.filter { it.first.contentId in claimed }.map { it.second }
            if (finalTracks.isEmpty()) return null

            val remaining = store.countAvailable(acc, spec.poolKey, now)
            val meta = store.getMeta(acc, spec.poolKey)
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            return ReservePopResult(
                items = finalTracks,
                layer = 1,
                remainingAvailable = remaining,
                needsRefill = remaining < ContentReserveConfig.HEARTBEAT_TRIGGER,
                nextPageCursor = meta.nextPageCursor,
                nextOffsetCursor = "",
                elapsedMs = elapsedMs,
            )
        }
    }

    // =========================================================================
    // Unified Background Replenishment Scheduling (Single-Concurrency P2..P5)
    // =========================================================================

    fun maybeScheduleArticleRefill(
        topic: ArticleTopicTab,
        priority: PreloadPriority = PreloadPriority.P2_ACTIVE_PARTITION,
        isBackgroundWork: Boolean = false,
    ): Boolean {
        if (topic == ArticleTopicTab.DYNAMICS) return false
        val exec = refillExecutor ?: return false
        val acc = currentAccountId()
        val now = clockMs()
        val spec = ContentReserveConfig.specForArticle(topic)
        val meta = store.getMeta(acc, spec.poolKey)
        val (_, trigger) = ContentReserveConfig.effectiveThresholds(spec, meta, now)
        val avail = store.countAvailable(acc, spec.poolKey, now)
        if (avail >= trigger) return false

        return scheduler.enqueueBackgroundRefill(spec.poolKey, priority, isBackgroundWork) {
            val curMeta = store.getMeta(currentAccountId(), spec.poolKey)
            val page = curMeta.nextPageCursor.coerceIn(1, RecommendationConfig.MAX_COLUMN_RECALL_PAGE)
            val (items, nextOffset) = exec.fetchArticles(topic, page, curMeta.nextOffsetCursor)
            if (items.isNotEmpty()) {
                val nextPage = if (page >= RecommendationConfig.MAX_COLUMN_RECALL_PAGE) 1 else page + 1
                ingestArticles(topic, items, source = "bg_preload", nextPageCursor = nextPage, nextOffsetCursor = nextOffset)
            }
        }
    }

    fun maybeScheduleVideoRefill(
        tab: LittleTvTab,
        priority: PreloadPriority = PreloadPriority.P2_ACTIVE_PARTITION,
        isBackgroundWork: Boolean = false,
    ): Boolean {
        if (tab == LittleTvTab.FOLLOWING || tab == LittleTvTab.RANKING) return false
        val exec = refillExecutor ?: return false
        val acc = currentAccountId()
        val now = clockMs()
        val spec = ContentReserveConfig.specForVideo(tab)
        val meta = store.getMeta(acc, spec.poolKey)
        val (_, trigger) = ContentReserveConfig.effectiveThresholds(spec, meta, now)
        val avail = store.countAvailable(acc, spec.poolKey, now)
        if (avail >= trigger) return false

        return scheduler.enqueueBackgroundRefill(spec.poolKey, priority, isBackgroundWork) {
            val curMeta = store.getMeta(currentAccountId(), spec.poolKey)
            val page = curMeta.nextPageCursor.coerceIn(1, RecommendationConfig.MAX_VIDEO_RECALL_PAGE)
            val items = exec.fetchVideos(tab, page)
            if (items.isNotEmpty()) {
                val nextPage = if (page >= RecommendationConfig.MAX_VIDEO_RECALL_PAGE) 1 else page + 1
                ingestVideos(tab, items, source = "bg_preload", nextPageCursor = nextPage)
            }
        }
    }

    fun maybeScheduleMusicZoneRefill(
        zone: MusicZone,
        priority: PreloadPriority = PreloadPriority.P4_SECONDARY_FEEDS,
        isBackgroundWork: Boolean = false,
    ): Boolean {
        val exec = refillExecutor ?: return false
        val acc = currentAccountId()
        val now = clockMs()
        val spec = ContentReserveConfig.specForMusicZone(zone)
        val meta = store.getMeta(acc, spec.poolKey)
        val (_, trigger) = ContentReserveConfig.effectiveThresholds(spec, meta, now)
        val avail = store.countAvailable(acc, spec.poolKey, now)
        if (avail >= trigger) return false

        return scheduler.enqueueBackgroundRefill(spec.poolKey, priority, isBackgroundWork) {
            val tracks = exec.fetchMusicZone(zone)
            if (tracks.isNotEmpty()) {
                ingestMusicZoneTracks(zone, tracks, source = "bg_preload")
            }
        }
    }

    fun maybeScheduleDaily24Refill(
        priority: PreloadPriority = PreloadPriority.P3_CORE_MUSIC,
        isBackgroundWork: Boolean = false,
    ): Boolean {
        val exec = refillExecutor ?: return false
        val acc = currentAccountId()
        val now = clockMs()
        val avail = store.countAvailable(acc, ContentReserveConfig.DAILY24_POOL_KEY, now)
        if (avail >= ContentReserveConfig.DAILY24_TRIGGER) return false

        return scheduler.enqueueBackgroundRefill(ContentReserveConfig.DAILY24_POOL_KEY, priority, isBackgroundWork) {
            val tracks = exec.fetchDaily24Candidates()
            if (tracks.isNotEmpty()) {
                ingestDaily24Candidates(tracks, source = "bg_preload")
            }
        }
    }

    fun maybeScheduleHeartbeatRefill(
        priority: PreloadPriority = PreloadPriority.P3_CORE_MUSIC,
        isBackgroundWork: Boolean = false,
        allowAi: Boolean = false,
        favoritesProvider: () -> List<Track> = { emptyList() },
    ): Boolean {
        val exec = refillExecutor ?: return false
        val acc = currentAccountId()
        val now = clockMs()
        val avail = store.countAvailable(acc, ContentReserveConfig.HEARTBEAT_POOL_KEY, now)
        if (avail >= ContentReserveConfig.HEARTBEAT_TRIGGER) return false

        // Strictly forbid AI calls during background / WorkManager runs so user API credits are never drained!
        val effectiveAllowAi = allowAi && !isBackgroundWork
        return scheduler.enqueueBackgroundRefill(ContentReserveConfig.HEARTBEAT_POOL_KEY, priority, isBackgroundWork) {
            val tracks = exec.fetchHeartbeatCandidates(allowAi = effectiveAllowAi)
            if (tracks.isNotEmpty()) {
                ingestHeartbeatTracks(tracks, redHeartTracks = favoritesProvider(), source = "bg_preload")
            }
        }
    }

    /**
     * Gentle post-cold-start inventory check (called after Splash & first-frame render):
     * Prunes expired entries and schedules only low-stock core pools without bursting all partitions.
     */
    fun scheduleDeferredColdStartCheck(
        activeArticleTopic: ArticleTopicTab = ArticleTopicTab.ALL,
        activeVideoTab: LittleTvTab = LittleTvTab.HOME,
        favoritesProvider: () -> List<Track> = { emptyList() },
    ) {
        store.pruneExpired(clockMs())
        // P3 core music discovery first (Heartbeat > Daily 24), then featured articles & home video
        maybeScheduleHeartbeatRefill(PreloadPriority.P3_CORE_MUSIC, isBackgroundWork = false, allowAi = false, favoritesProvider = favoritesProvider)
        maybeScheduleDaily24Refill(PreloadPriority.P3_CORE_MUSIC, isBackgroundWork = false)
        maybeScheduleArticleRefill(activeArticleTopic, PreloadPriority.P4_SECONDARY_FEEDS, isBackgroundWork = false)
        maybeScheduleVideoRefill(activeVideoTab, PreloadPriority.P4_SECONDARY_FEEDS, isBackgroundWork = false)
    }

    /**
     * Returns true if any core pool is clearly low on stock (used to decide whether to schedule
     * a delayed one-time background replenishment when the user leaves the app).
     */
    fun hasNoticeableLowInventory(): Boolean {
        val acc = currentAccountId()
        val now = clockMs()
        val counts = store.countAllAvailableByPool(acc, now)
        if ((counts[ContentReserveConfig.HEARTBEAT_POOL_KEY] ?: 0) < ContentReserveConfig.HEARTBEAT_TRIGGER) return true
        if ((counts[ContentReserveConfig.DAILY24_POOL_KEY] ?: 0) < ContentReserveConfig.DAILY24_TRIGGER) return true
        if ((counts[ContentReserveConfig.articlePoolKey(ArticleTopicTab.ALL)] ?: 0) < ContentReserveConfig.ARTICLE_FEATURED_TRIGGER) return true
        if ((counts[ContentReserveConfig.videoPoolKey(LittleTvTab.HOME)] ?: 0) < ContentReserveConfig.VIDEO_TRIGGER) return true
        for (zone in MusicZone.entries) {
            if ((counts[ContentReserveConfig.musicZonePoolKey(zone)] ?: 0) < ContentReserveConfig.MUSIC_ZONE_TRIGGER) return true
        }
        return false
    }

    /**
     * Executes one bounded, low-battery/Wi-Fi-compliant P5 WorkManager cycle.
     * - Refills at most [ContentReserveConfig.MAX_WORKER_POOLS_PER_RUN] low-stock pools per wakeup
     * - Priority order: Heartbeat -> Daily 24 -> Recently visited / Featured Articles -> Videos -> 4 Music Zones
     * - NEVER invokes paid DeepSeek / AI APIs in background!
     */
    suspend fun runBackgroundWorkerCycle(
        favoritesProvider: () -> List<Track> = { emptyList() },
    ): Int {
        val exec = refillExecutor ?: return 0
        if (!scheduler.isBackgroundAllowedNow(isBackgroundWork = true)) return 0
        val now = clockMs()
        store.pruneExpired(now)

        val acc = currentAccountId()
        val counts = store.countAllAvailableByPool(acc, now)
        val metas = store.loadAllMeta(acc).associateBy { it.poolKey }

        var refilledPools = 0
        fun underBudget() = refilledPools < ContentReserveConfig.MAX_WORKER_POOLS_PER_RUN &&
            scheduler.isBackgroundAllowedNow(isBackgroundWork = true)

        // 1. P0 Core Priority: Heartbeat (AI strictly OFF!)
        if (underBudget() && (counts[ContentReserveConfig.HEARTBEAT_POOL_KEY] ?: 0) < ContentReserveConfig.HEARTBEAT_TRIGGER) {
            val ok = scheduler.runSingleBackgroundBlocking(ContentReserveConfig.HEARTBEAT_POOL_KEY, isBackgroundWork = true) {
                val tracks = exec.fetchHeartbeatCandidates(allowAi = false)
                if (tracks.isNotEmpty()) ingestHeartbeatTracks(tracks, favoritesProvider(), source = "worker")
            }
            if (ok) refilledPools++
        }

        // 2. P1 Core Priority: Daily 24
        if (underBudget() && (counts[ContentReserveConfig.DAILY24_POOL_KEY] ?: 0) < ContentReserveConfig.DAILY24_TRIGGER) {
            val ok = scheduler.runSingleBackgroundBlocking(ContentReserveConfig.DAILY24_POOL_KEY, isBackgroundWork = true) {
                val tracks = exec.fetchDaily24Candidates()
                if (tracks.isNotEmpty()) ingestDaily24Candidates(tracks, source = "worker")
            }
            if (ok) refilledPools++
        }

        // 3. Featured Articles (200 / <80)
        val featuredKey = ContentReserveConfig.articlePoolKey(ArticleTopicTab.ALL)
        if (underBudget() && (counts[featuredKey] ?: 0) < ContentReserveConfig.ARTICLE_FEATURED_TRIGGER) {
            val ok = scheduler.runSingleBackgroundBlocking(featuredKey, isBackgroundWork = true) {
                val curMeta = store.getMeta(acc, featuredKey)
                val page = curMeta.nextPageCursor.coerceIn(1, RecommendationConfig.MAX_COLUMN_RECALL_PAGE)
                val (items, offset) = exec.fetchArticles(ArticleTopicTab.ALL, page, curMeta.nextOffsetCursor)
                if (items.isNotEmpty()) {
                    val nextPage = if (page >= RecommendationConfig.MAX_COLUMN_RECALL_PAGE) 1 else page + 1
                    ingestArticles(ArticleTopicTab.ALL, items, source = "worker", nextPageCursor = nextPage, nextOffsetCursor = offset)
                }
            }
            if (ok) refilledPools++
        }

        // 4. Home Video Feed (150 / <60)
        val homeVideoKey = ContentReserveConfig.videoPoolKey(LittleTvTab.HOME)
        if (underBudget() && (counts[homeVideoKey] ?: 0) < ContentReserveConfig.VIDEO_TRIGGER) {
            val ok = scheduler.runSingleBackgroundBlocking(homeVideoKey, isBackgroundWork = true) {
                val curMeta = store.getMeta(acc, homeVideoKey)
                val page = curMeta.nextPageCursor.coerceIn(1, RecommendationConfig.MAX_VIDEO_RECALL_PAGE)
                val items = exec.fetchVideos(LittleTvTab.HOME, page)
                if (items.isNotEmpty()) {
                    val nextPage = if (page >= RecommendationConfig.MAX_VIDEO_RECALL_PAGE) 1 else page + 1
                    ingestVideos(LittleTvTab.HOME, items, source = "worker", nextPageCursor = nextPage)
                }
            }
            if (ok) refilledPools++
        }

        // 5. Music Zones (sorted by most recently visited first, 120 / <40 scaled for cold zones)
        val sortedZones = MusicZone.entries.sortedByDescending {
            metas[ContentReserveConfig.musicZonePoolKey(it)]?.lastVisitedAtMs ?: 0L
        }
        for (zone in sortedZones) {
            if (!underBudget()) break
            val spec = ContentReserveConfig.specForMusicZone(zone)
            val meta = metas[spec.poolKey] ?: ReservePoolMeta(acc, spec.poolKey)
            val (_, trigger) = ContentReserveConfig.effectiveThresholds(spec, meta, now)
            if ((counts[spec.poolKey] ?: 0) < trigger) {
                val ok = scheduler.runSingleBackgroundBlocking(spec.poolKey, isBackgroundWork = true) {
                    val tracks = exec.fetchMusicZone(zone)
                    if (tracks.isNotEmpty()) ingestMusicZoneTracks(zone, tracks, source = "worker")
                }
                if (ok) refilledPools++
            }
        }

        return refilledPools
    }

    // =========================================================================
    // Cache Stats & Safe Clear (NEVER affects favorites, history, offline, login)
    // =========================================================================

    fun getInventorySnapshot(): ReserveInventorySnapshot {
        val acc = currentAccountId()
        val now = clockMs()
        val counts = store.countAllAvailableByPool(acc, now)
        val previewCacheBytes = extraCacheDir?.listFiles { f ->
            f.isFile && f.name.startsWith("column_") && f.name.endsWith(".json")
        }?.sumOf { it.length() } ?: 0L
        return ReserveInventorySnapshot(
            accountId = acc,
            countsByPool = counts,
            totalAvailableItems = counts.values.sum(),
            estimatedStorageBytes = store.estimateStorageBytes() + previewCacheBytes,
        )
    }

    fun clearRecommendationReserveCache() {
        scheduler.cancelAllBackground("user_clear_cache")
        store.clearAll()
        onClearInMemoryReservoirs()
        extraCacheDir?.listFiles { f ->
            f.isFile && f.name.startsWith("column_") && f.name.endsWith(".json")
        }?.forEach { runCatching { it.delete() } }
    }
}
