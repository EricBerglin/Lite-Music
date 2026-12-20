package com.bilipure.music.core.preload

import com.bilipure.music.core.music.MusicZone
import com.bilipure.music.core.storage.BiliPureDatabase
import com.bilipure.music.core.storage.ReservePoolMeta
import com.bilipure.music.core.storage.ReservePoolRow
import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.LittleTvTab
import java.util.concurrent.ConcurrentHashMap

/**
 * Pool type identifiers persisted in `content_reserve_pool.content_type`.
 */
enum class ReserveContentType(val id: String) {
    ARTICLE("ARTICLE"),
    VIDEO("VIDEO"),
    MUSIC_ZONE("MUSIC_ZONE"),
    DAILY24("DAILY24"),
    HEARTBEAT("HEARTBEAT"),
}

/**
 * Quota and low-water replenishment specification for a logical reserve pool.
 */
data class PoolQuotaSpec(
    val poolKey: String,
    val contentType: ReserveContentType,
    val targetCount: Int,
    val refillThreshold: Int,
    val ttlMs: Long,
    val maxCap: Int = (targetCount * 1.4).toInt().coerceAtLeast(targetCount + 20),
    val defaultPriority: PreloadPriority,
    val batchFetchSize: Int,
)

/**
 * Global priority hierarchy (lower ordinal = higher priority).
 */
enum class PreloadPriority(val level: Int) {
    /** Current audio/video playback, startup, buffering, user active interaction. */
    P0_PLAYBACK(0),
    /** Active page pull-to-refresh, search, or load-more. */
    P1_FOREGROUND_REFRESH(1),
    /** Replenishment of the partition the user is currently browsing. */
    P2_ACTIVE_PARTITION(2),
    /** Heartbeat Mode & Daily 24 music discovery reserves. */
    P3_CORE_MUSIC(3),
    /** Secondary music zones, video tabs, and article categories. */
    P4_SECONDARY_FEEDS(4),
    /** Background WorkManager periodic / delayed replenishment. */
    P5_BACKGROUND_WORKER(5),
}

/**
 * Central inventory targets, low-water refill triggers, request budgets, and TTLs.
 */
object ContentReserveConfig {
    // 1. Articles: Featured = 200 (refill < 80), other categories = 60 (refill < 25)
    const val ARTICLE_FEATURED_TARGET = 200
    const val ARTICLE_FEATURED_TRIGGER = 80
    const val ARTICLE_CATEGORY_TARGET = 60
    const val ARTICLE_CATEGORY_TRIGGER = 25
    const val ARTICLE_TTL_MS = 48L * 3_600_000L

    // 2. Videos: 150 (refill < 60)
    const val VIDEO_TARGET = 150
    const val VIDEO_TRIGGER = 60
    const val VIDEO_TTL_MS = 48L * 3_600_000L

    // 3. Music Zone Charts: 120 per zone (refill < 40)
    const val MUSIC_ZONE_TARGET = 120
    const val MUSIC_ZONE_TRIGGER = 40
    const val MUSIC_ZONE_TTL_MS = 72L * 3_600_000L

    // 4. Daily 24: 72 candidate tracks (refill < 24)
    const val DAILY24_TARGET = 72
    const val DAILY24_TRIGGER = 24
    const val DAILY24_TTL_MS = 48L * 3_600_000L

    // 5. Heartbeat Mode: 60 pure discovery tracks (refill < 20)
    const val HEARTBEAT_TARGET = 60
    const val HEARTBEAT_TRIGGER = 20
    const val HEARTBEAT_TTL_MS = 72L * 3_600_000L

    // Background budgets & pacing (respects Bilibili rate limits & battery)
    const val MAX_BG_REFILL_CALLS_PER_TICK = 4
    const val MAX_WORKER_POOLS_PER_RUN = 3
    const val BG_REQUEST_GAP_MS = 450L
    const val COLD_PARTITION_DAYS = 7L
    const val COLD_PARTITION_SCALE = 0.5
    const val ARTICLE_EXPOSURE_CHECK_INTERVAL = 10

    // Pool key builders
    fun articlePoolKey(topic: ArticleTopicTab): String = "article:${topic.name}"
    fun videoPoolKey(tab: LittleTvTab): String = "video:${tab.name}"
    fun musicZonePoolKey(zone: MusicZone): String = "music_zone:${zone.id}"
    const val DAILY24_POOL_KEY = "daily24"
    const val HEARTBEAT_POOL_KEY = "heartbeat"

    fun specForArticle(topic: ArticleTopicTab): PoolQuotaSpec {
        val isFeatured = topic == ArticleTopicTab.ALL
        return PoolQuotaSpec(
            poolKey = articlePoolKey(topic),
            contentType = ReserveContentType.ARTICLE,
            targetCount = if (isFeatured) ARTICLE_FEATURED_TARGET else ARTICLE_CATEGORY_TARGET,
            refillThreshold = if (isFeatured) ARTICLE_FEATURED_TRIGGER else ARTICLE_CATEGORY_TRIGGER,
            ttlMs = ARTICLE_TTL_MS,
            defaultPriority = if (isFeatured) PreloadPriority.P4_SECONDARY_FEEDS else PreloadPriority.P4_SECONDARY_FEEDS,
            batchFetchSize = 15,
        )
    }

    fun specForVideo(tab: LittleTvTab): PoolQuotaSpec = PoolQuotaSpec(
        poolKey = videoPoolKey(tab),
        contentType = ReserveContentType.VIDEO,
        targetCount = VIDEO_TARGET,
        refillThreshold = VIDEO_TRIGGER,
        ttlMs = VIDEO_TTL_MS,
        defaultPriority = PreloadPriority.P4_SECONDARY_FEEDS,
        batchFetchSize = 15,
    )

    fun specForMusicZone(zone: MusicZone): PoolQuotaSpec = PoolQuotaSpec(
        poolKey = musicZonePoolKey(zone),
        contentType = ReserveContentType.MUSIC_ZONE,
        targetCount = MUSIC_ZONE_TARGET,
        refillThreshold = MUSIC_ZONE_TRIGGER,
        ttlMs = MUSIC_ZONE_TTL_MS,
        defaultPriority = PreloadPriority.P4_SECONDARY_FEEDS,
        batchFetchSize = 40,
    )

    val DAILY24_SPEC = PoolQuotaSpec(
        poolKey = DAILY24_POOL_KEY,
        contentType = ReserveContentType.DAILY24,
        targetCount = DAILY24_TARGET,
        refillThreshold = DAILY24_TRIGGER,
        ttlMs = DAILY24_TTL_MS,
        defaultPriority = PreloadPriority.P3_CORE_MUSIC,
        batchFetchSize = 24,
    )

    val HEARTBEAT_SPEC = PoolQuotaSpec(
        poolKey = HEARTBEAT_POOL_KEY,
        contentType = ReserveContentType.HEARTBEAT,
        targetCount = HEARTBEAT_TARGET,
        refillThreshold = HEARTBEAT_TRIGGER,
        ttlMs = HEARTBEAT_TTL_MS,
        defaultPriority = PreloadPriority.P3_CORE_MUSIC,
        batchFetchSize = 10,
    )

    /**
     * Dynamically scales down target & trigger for long-unvisited partitions to save traffic & battery.
     */
    fun effectiveThresholds(spec: PoolQuotaSpec, meta: ReservePoolMeta, nowMs: Long): Pair<Int, Int> {
        if (spec.contentType == ReserveContentType.HEARTBEAT || spec.contentType == ReserveContentType.DAILY24) {
            return spec.targetCount to spec.refillThreshold
        }
        val unvisitedMs = if (meta.lastVisitedAtMs > 0L) nowMs - meta.lastVisitedAtMs else Long.MAX_VALUE
        val isCold = meta.visitCount == 0 || unvisitedMs > COLD_PARTITION_DAYS * 86_400_000L
        if (!isCold) return spec.targetCount to spec.refillThreshold
        val scaledTarget = (spec.targetCount * COLD_PARTITION_SCALE).toInt().coerceAtLeast(25)
        val scaledTrigger = (spec.refillThreshold * COLD_PARTITION_SCALE).toInt().coerceAtLeast(10)
        return scaledTarget to scaledTrigger
    }
}

/**
 * Storage contract for the persistent content reserve pool (backed by SQLite in production,
 * or thread-safe in-memory map in JVM unit tests).
 */
interface ContentReserveStore {
    fun upsertRows(rows: List<ReservePoolRow>, maxCapPerPool: Int = 260)
    fun queryRows(
        accountId: Long,
        poolKey: String,
        onlyUnconsumed: Boolean,
        onlyUnexposed: Boolean,
        nowMs: Long,
        limit: Int = 120,
    ): List<ReservePoolRow>

    fun claimRowsAtomic(
        accountId: Long,
        poolKey: String,
        contentIds: List<String>,
        shownAtMs: Long,
        allowAlreadyConsumed: Boolean = false,
    ): Set<String>

    fun markExposed(accountId: Long, contentType: String, contentId: String, viewed: Boolean = false)

    fun removeByKeys(
        accountId: Long,
        poolKey: String?,
        contentType: String?,
        contentIds: Collection<String> = emptyList(),
        secondaryIds: Collection<String> = emptyList(),
        normalizedTitles: Collection<String> = emptyList(),
    ): Int

    fun deletePool(accountId: Long, poolKey: String)
    fun countAvailable(accountId: Long, poolKey: String, nowMs: Long): Int
    fun countAllAvailableByPool(accountId: Long, nowMs: Long): Map<String, Int>
    fun pruneExpired(nowMs: Long): Int
    fun estimateStorageBytes(): Long
    fun clearAll()
    fun getMeta(accountId: Long, poolKey: String): ReservePoolMeta
    fun upsertMeta(meta: ReservePoolMeta)
    fun loadAllMeta(accountId: Long): List<ReservePoolMeta>
}

class SqliteContentReserveStore(private val db: BiliPureDatabase) : ContentReserveStore {
    override fun upsertRows(rows: List<ReservePoolRow>, maxCapPerPool: Int) {
        runCatching { db.upsertReserveRows(rows, maxCapPerPool) }
    }

    override fun queryRows(
        accountId: Long,
        poolKey: String,
        onlyUnconsumed: Boolean,
        onlyUnexposed: Boolean,
        nowMs: Long,
        limit: Int,
    ): List<ReservePoolRow> = runCatching {
        db.queryReserveRows(accountId, poolKey, onlyUnconsumed, onlyUnexposed, nowMs, limit)
    }.getOrDefault(emptyList())

    override fun claimRowsAtomic(
        accountId: Long,
        poolKey: String,
        contentIds: List<String>,
        shownAtMs: Long,
        allowAlreadyConsumed: Boolean,
    ): Set<String> = runCatching {
        db.claimReserveRowsAtomic(accountId, poolKey, contentIds, shownAtMs, allowAlreadyConsumed)
    }.getOrDefault(emptySet())

    override fun markExposed(accountId: Long, contentType: String, contentId: String, viewed: Boolean) {
        runCatching { db.markReserveExposed(accountId, contentType, contentId, viewed) }
    }

    override fun removeByKeys(
        accountId: Long,
        poolKey: String?,
        contentType: String?,
        contentIds: Collection<String>,
        secondaryIds: Collection<String>,
        normalizedTitles: Collection<String>,
    ): Int = runCatching {
        db.removeReserveByKeys(accountId, poolKey, contentType, contentIds, secondaryIds, normalizedTitles)
    }.getOrDefault(0)

    override fun deletePool(accountId: Long, poolKey: String) {
        runCatching { db.deleteReserveForPool(accountId, poolKey) }
    }

    override fun countAvailable(accountId: Long, poolKey: String, nowMs: Long): Int =
        runCatching { db.countAvailableReserve(accountId, poolKey, nowMs) }.getOrDefault(0)

    override fun countAllAvailableByPool(accountId: Long, nowMs: Long): Map<String, Int> =
        runCatching { db.countAllValidReserveByPool(accountId, nowMs) }.getOrDefault(emptyMap())

    override fun pruneExpired(nowMs: Long): Int =
        runCatching { db.pruneExpiredReserve(nowMs) }.getOrDefault(0)

    override fun estimateStorageBytes(): Long =
        runCatching { db.estimateReserveStorageBytes() }.getOrDefault(0L)

    override fun clearAll() {
        runCatching { db.clearAllReserveTables() }
    }

    override fun getMeta(accountId: Long, poolKey: String): ReservePoolMeta =
        runCatching { db.getReserveMeta(accountId, poolKey) }
            .getOrDefault(ReservePoolMeta(accountId = accountId, poolKey = poolKey))

    override fun upsertMeta(meta: ReservePoolMeta) {
        runCatching { db.upsertReserveMeta(meta) }
    }

    override fun loadAllMeta(accountId: Long): List<ReservePoolMeta> =
        runCatching { db.loadAllReserveMeta(accountId) }.getOrDefault(emptyList())
}

/**
 * Thread-safe JVM in-memory implementation mirroring the exact SQLite semantics for fast unit testing.
 */
class InMemoryContentReserveStore : ContentReserveStore {
    private val lock = Any()
    private val rows = LinkedHashMap<Triple<Long, String, String>, ReservePoolRow>()
    private val metas = ConcurrentHashMap<Pair<Long, String>, ReservePoolMeta>()

    override fun upsertRows(rows: List<ReservePoolRow>, maxCapPerPool: Int) = synchronized(lock) {
        val touched = linkedSetOf<Pair<Long, String>>()
        for (row in rows) {
            if (row.contentId.isBlank() || row.payloadJson.isBlank()) continue
            val key = Triple(row.accountId, row.poolKey, row.contentId)
            val existing = this.rows[key]
            if (existing == null) {
                this.rows[key] = row
            } else if (!existing.consumed) {
                this.rows[key] = existing.copy(
                    score = row.score,
                    tasteVersion = row.tasteVersion,
                    expiresAtMs = row.expiresAtMs,
                    payloadJson = if (row.payloadJson.length > 2) row.payloadJson else existing.payloadJson,
                )
            }
            touched += row.accountId to row.poolKey
        }
        for ((acc, pKey) in touched) {
            val matching = this.rows.entries
                .filter { it.key.first == acc && it.key.second == pKey }
                .sortedWith(
                    compareBy<Map.Entry<Triple<Long, String, String>, ReservePoolRow>> { it.value.consumed }
                        .thenBy { it.value.exposed }
                        .thenByDescending { it.value.score }
                        .thenByDescending { it.value.ingestedAtMs }
                )
            if (matching.size > maxCapPerPool) {
                matching.drop(maxCapPerPool).forEach { this.rows.remove(it.key) }
            }
        }
    }

    override fun queryRows(
        accountId: Long,
        poolKey: String,
        onlyUnconsumed: Boolean,
        onlyUnexposed: Boolean,
        nowMs: Long,
        limit: Int,
    ): List<ReservePoolRow> = synchronized(lock) {
        rows.values
            .asSequence()
            .filter { it.accountId == accountId && it.poolKey == poolKey && it.expiresAtMs > nowMs }
            .filter { !onlyUnconsumed || !it.consumed }
            .filter { !onlyUnexposed || !it.exposed }
            .sortedWith(
                compareBy<ReservePoolRow> { it.consumed }
                    .thenBy { it.exposed }
                    .thenBy { it.lastShownAtMs }
                    .thenByDescending { it.score }
                    .thenByDescending { it.ingestedAtMs }
            )
            .take(limit.coerceAtLeast(1))
            .toList()
    }

    override fun claimRowsAtomic(
        accountId: Long,
        poolKey: String,
        contentIds: List<String>,
        shownAtMs: Long,
        allowAlreadyConsumed: Boolean,
    ): Set<String> = synchronized(lock) {
        val claimed = linkedSetOf<String>()
        for (cid in contentIds) {
            val key = Triple(accountId, poolKey, cid)
            val existing = rows[key] ?: continue
            if (!allowAlreadyConsumed && existing.consumed) continue
            rows[key] = existing.copy(consumed = true, lastShownAtMs = shownAtMs)
            claimed += cid
        }
        claimed
    }

    override fun markExposed(accountId: Long, contentType: String, contentId: String, viewed: Boolean) = synchronized(lock) {
        val keys = rows.keys.filter {
            val r = rows[it]
            r != null && r.accountId == accountId && r.contentType == contentType && r.contentId == contentId
        }
        for (k in keys) {
            val cur = rows[k] ?: continue
            rows[k] = cur.copy(exposed = true, viewed = cur.viewed || viewed)
        }
    }

    override fun removeByKeys(
        accountId: Long,
        poolKey: String?,
        contentType: String?,
        contentIds: Collection<String>,
        secondaryIds: Collection<String>,
        normalizedTitles: Collection<String>,
    ): Int = synchronized(lock) {
        val idSet = contentIds.filter { it.isNotBlank() }.toSet()
        val secSet = secondaryIds.filter { it.isNotBlank() }.toSet()
        val titleSet = normalizedTitles.filter { it.length >= 2 }.toSet()
        val toRemove = rows.entries.filter { (_, r) ->
            r.accountId == accountId &&
                (poolKey.isNullOrBlank() || r.poolKey == poolKey) &&
                (contentType.isNullOrBlank() || r.contentType == contentType) &&
                (r.contentId in idSet || (r.secondaryId.isNotBlank() && r.secondaryId in secSet) ||
                    (r.normalizedTitle.length >= 2 && r.normalizedTitle in titleSet))
        }.map { it.key }
        toRemove.forEach { rows.remove(it) }
        toRemove.size
    }

    override fun deletePool(accountId: Long, poolKey: String) = synchronized(lock) {
        rows.keys.removeAll { it.first == accountId && it.second == poolKey }
        Unit
    }

    override fun countAvailable(accountId: Long, poolKey: String, nowMs: Long): Int = synchronized(lock) {
        rows.values.count {
            it.accountId == accountId && it.poolKey == poolKey && !it.consumed && !it.exposed && it.expiresAtMs > nowMs
        }
    }

    override fun countAllAvailableByPool(accountId: Long, nowMs: Long): Map<String, Int> = synchronized(lock) {
        rows.values
            .filter { it.accountId == accountId && !it.consumed && !it.exposed && it.expiresAtMs > nowMs }
            .groupingBy { it.poolKey }
            .eachCount()
    }

    override fun pruneExpired(nowMs: Long): Int = synchronized(lock) {
        val oldConsumedCutoff = nowMs - 7L * 86_400_000L
        val before = rows.size
        rows.entries.removeAll { (_, r) ->
            r.expiresAtMs <= nowMs || (r.consumed && r.lastShownAtMs > 0L && r.lastShownAtMs < oldConsumedCutoff)
        }
        before - rows.size
    }

    override fun estimateStorageBytes(): Long = synchronized(lock) {
        rows.values.sumOf { (it.payloadJson.length + it.title.length + it.author.length + it.coverUrl.length + 128).toLong() }
    }

    override fun clearAll() = synchronized(lock) {
        rows.clear()
        metas.clear()
    }

    override fun getMeta(accountId: Long, poolKey: String): ReservePoolMeta =
        metas[accountId to poolKey] ?: ReservePoolMeta(accountId = accountId, poolKey = poolKey)

    override fun upsertMeta(meta: ReservePoolMeta) {
        metas[meta.accountId to meta.poolKey] = meta
    }

    override fun loadAllMeta(accountId: Long): List<ReservePoolMeta> =
        metas.values.filter { it.accountId == accountId }
}
