package com.bilipure.music.core.recommend

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.random.Random

/**
 * Unified local recommendation core powering BOTH Video (小电视) and Article (图文专栏) feeds:
 * 1. Persistent SQLite-backed deduplication (up to 20,000 videos + 20,000 articles) with
 *    tiered cooldowns (3d exposed / 14d clicked or >10s watch / 30d >=50% watch or liked/faved /
 *    60d complete watch / permanent dislike block) & strict 0% same-session dedup.
 * 2. Strict 3-state separation: Candidate Pool vs. In-Session Dispatched vs. Truly Exposed (>=50% visible >=1s).
 * 3. Async batched SQLite writes (zero main-thread IO) + automatic periodic pruning.
 * 4. Time-decayed local interest profile learning across categories, authors, keywords, duration & habits.
 * 5. Multi-factor local ranking (Interest 35% + Freshness 20% + Log-Quality 15% + Author 10% +
 *    Diversity 10% + Exploration 10%) + greedy author/category diversity re-ranking + SimHash/Jaccard dedup.
 */
class RecommendationEngine(
    private val store: RecommendationStore,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val ioScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val random: Random = Random.Default,
) {
    // Fast O(1) in-memory mirrors of SQLite tables (populated lazily/async on startup)
    private val videoExposures = ConcurrentHashMap<String, ExposureRecord>()
    private val articleExposures = ConcurrentHashMap<String, ExposureRecord>()
    private val videoSecondaryIndex = ConcurrentHashMap<String, String>()
    private val articleSecondaryIndex = ConcurrentHashMap<String, String>()

    // Bounded recent title/cover fingerprint windows (prevents O(N) scan over 20k records!)
    private val recentVideoFingerprints = ArrayDeque<ContentSimilarity.ContentFingerprint>()
    private val recentArticleFingerprints = ArrayDeque<ContentSimilarity.ContentFingerprint>()
    private val fpLock = Any()

    // State 2: Items already dispatched into the visible feed during THIS continuous browsing session (strict 0% repeat!)
    private val sessionDispatchedVideos = ConcurrentHashMap.newKeySet<String>()
    private val sessionDispatchedArticles = ConcurrentHashMap.newKeySet<String>()

    // Per-session behavior dedup guard so the exact same event isn't accumulated twice on one item
    private val recordedBehaviorKeys = ConcurrentHashMap.newKeySet<String>()

    // Local interest profile mirror: (dimension, featureKey) -> InterestFeature
    private val interestMap = ConcurrentHashMap<Pair<String, String>, InterestFeature>()

    // Batched async write queues
    private val pendingExposures = ConcurrentHashMap<Pair<RecContentType, String>, ExposureRecord>()
    private val pendingInterestDeltas = ArrayList<InterestDelta>()
    private val deltaLock = Any()
    private val flushScheduled = AtomicBoolean(false)
    private val flushMutex = Mutex()
    private val writeCounter = AtomicInteger(0)
    private val initialized = AtomicBoolean(false)
    private val initMutex = Mutex()

    data class RankableCandidate<T>(
        val item: T,
        val contentType: RecContentType,
        val contentId: String,
        val secondaryId: String = "",
        val title: String,
        val authorMid: Long,
        val authorName: String,
        val category: String,
        val coverUrl: String,
        val durationSec: Int = 0,
        val publishTimeSec: Long = 0L,
        val viewCount: Long = 0L,
        val likeCount: Long = 0L,
        val replyCount: Long = 0L,
        val imageCount: Int = 0,
        val tags: List<String> = emptyList(),
        val channelBoost: Double = 0.0,
    )

    /**
     * Loads persisted exposures & interest profile into fast in-memory indexes.
     * Safe to call repeatedly; idempotent and non-blocking when triggered from IO scope.
     */
    suspend fun ensureInitialized(legacySeenArticleIds: Set<Long> = emptySet()) {
        if (initialized.get()) return
        initMutex.withLock {
            if (initialized.get()) return
            loadFromStoreSync(legacySeenArticleIds)
            initialized.set(true)
        }
    }

    /**
     * Synchronous bootstrap for startup / unit tests.
     */
    fun loadFromStoreSync(legacySeenArticleIds: Set<Long> = emptySet()) {
        val vRows = store.loadExposures(RecContentType.VIDEO, RecommendationConfig.MAX_RECORDS_PER_TYPE)
        val aRows = store.loadExposures(RecContentType.ARTICLE, RecommendationConfig.MAX_RECORDS_PER_TYPE)
        videoExposures.clear()
        articleExposures.clear()
        videoSecondaryIndex.clear()
        articleSecondaryIndex.clear()

        vRows.forEach { r ->
            videoExposures[r.contentId] = r
            if (r.secondaryId.isNotBlank()) videoSecondaryIndex[r.secondaryId] = r.contentId
        }
        aRows.forEach { r ->
            articleExposures[r.contentId] = r
            if (r.secondaryId.isNotBlank()) articleSecondaryIndex[r.secondaryId] = r.contentId
        }

        // One-time migration of legacy AppPreferences seen article IDs into SQLite (preserves prior history!)
        if (legacySeenArticleIds.isNotEmpty()) {
            val now = clock()
            val migrated = ArrayList<ExposureRecord>()
            for (legacyId in legacySeenArticleIds) {
                if (legacyId <= 0L) continue
                val key = legacyId.toString()
                if (!articleExposures.containsKey(key)) {
                    val rec = ExposureRecord(
                        contentType = RecContentType.ARTICLE,
                        contentId = key,
                        firstExposedAt = now,
                        lastExposedAt = now,
                        exposureCount = 1,
                    )
                    articleExposures[key] = rec
                    migrated += rec
                }
            }
            if (migrated.isNotEmpty()) {
                store.upsertExposuresBatch(migrated)
            }
        }

        synchronized(fpLock) {
            recentVideoFingerprints.clear()
            vRows.take(RecommendationConfig.RECENT_FINGERPRINT_WINDOW).forEach { r ->
                if (r.normTitle.isNotBlank() || r.coverKey.isNotBlank()) {
                    recentVideoFingerprints.addLast(
                        ContentSimilarity.ContentFingerprint(
                            contentId = r.contentId,
                            secondaryId = r.secondaryId,
                            normTitle = r.normTitle,
                            simHash = r.titleSimHash,
                            seriesMarker = null,
                            authorMid = r.authorMid,
                            durationSec = r.durationSec,
                            coverKey = r.coverKey,
                        )
                    )
                }
            }
            recentArticleFingerprints.clear()
            aRows.take(RecommendationConfig.RECENT_FINGERPRINT_WINDOW).forEach { r ->
                if (r.normTitle.isNotBlank() || r.coverKey.isNotBlank()) {
                    recentArticleFingerprints.addLast(
                        ContentSimilarity.ContentFingerprint(
                            contentId = r.contentId,
                            secondaryId = r.secondaryId,
                            normTitle = r.normTitle,
                            simHash = r.titleSimHash,
                            seriesMarker = null,
                            authorMid = r.authorMid,
                            durationSec = r.durationSec,
                            coverKey = r.coverKey,
                        )
                    )
                }
            }
        }

        interestMap.clear()
        store.loadInterestFeatures().forEach { f ->
            interestMap[f.dimension to f.featureKey] = f
        }
        initialized.set(true)
    }

    // =========================================================================
    // 1. Three-State Session Tracking & Persistent Dedup Checks
    // =========================================================================

    fun markDispatchedInSession(type: RecContentType, contentId: String, secondaryId: String = "") {
        val set = sessionSetFor(type)
        if (contentId.isNotBlank()) set.add(contentId)
        if (secondaryId.isNotBlank()) set.add(secondaryId)
    }

    fun markDispatchedBatch(type: RecContentType, items: Collection<Pair<String, String>>) {
        val set = sessionSetFor(type)
        for ((cid, sid) in items) {
            if (cid.isNotBlank()) set.add(cid)
            if (sid.isNotBlank()) set.add(sid)
        }
    }

    fun isDispatchedInSession(type: RecContentType, contentId: String, secondaryId: String = ""): Boolean {
        val set = sessionSetFor(type)
        return (contentId.isNotBlank() && contentId in set) ||
            (secondaryId.isNotBlank() && secondaryId in set)
    }

    fun getDispatchedSessionIds(type: RecContentType): Set<String> = sessionSetFor(type).toSet()

    /**
     * Checks whether an item should be blocked from recommendation right now based on:
     * - Same-session strict dedup (0% duplicate rate across refreshes & tabs!)
     * - Permanent dislike shield
     * - Tiered persistent cooldown windows (3d exposed / 14d clicked or >10s watch / 30d >=50% or liked/faved / 60d full watch)
     * - Fast O(1)-bounded title/cover similarity check (protecting distinct series episodes)
     */
    fun shouldBlockCandidate(
        type: RecContentType,
        contentId: String,
        secondaryId: String = "",
        title: String = "",
        authorMid: Long = 0L,
        durationSec: Int = 0,
        coverUrl: String = "",
        ignoreSessionDispatched: Boolean = false,
    ): Boolean {
        val now = clock()
        if (!ignoreSessionDispatched && isDispatchedInSession(type, contentId, secondaryId)) {
            return true
        }
        val record = findExposureRecord(type, contentId, secondaryId)
        if (record != null && isRecordInCooldown(record, now)) {
            return true
        }
        if (title.isNotBlank() || coverUrl.isNotBlank()) {
            val fp = ContentSimilarity.fingerprintOf(
                contentId = contentId,
                title = title,
                secondaryId = secondaryId,
                authorMid = authorMid,
                durationSec = durationSec,
                coverUrl = coverUrl,
            )
            val recentWindow = snapshotRecentFingerprints(type)
            for (existing in recentWindow) {
                if (existing.contentId == contentId) continue
                val existingRec = findExposureRecord(type, existing.contentId, existing.secondaryId)
                // Only block via similarity if the existing record is currently active/in-cooldown or disliked
                if (existingRec == null || !isRecordInCooldown(existingRec, now)) continue
                if (ContentSimilarity.isNearDuplicate(fp, existing)) return true
            }
        }
        return false
    }

    fun isRecordInCooldown(record: ExposureRecord, nowMs: Long = clock()): Boolean {
        if (record.disliked) return true
        val lastAt = record.lastExposedAt
        if (lastAt <= 0L) return false
        val age = (nowMs - lastAt).coerceAtLeast(0L)
        val cooldown = effectiveCooldownMs(record)
        return cooldown > 0L && age < cooldown
    }

    fun effectiveCooldownMs(record: ExposureRecord): Long {
        if (record.disliked) return Long.MAX_VALUE
        var maxCooldown = 0L
        if (record.exposureCount > 0) {
            maxCooldown = maxOf(maxCooldown, RecommendationConfig.COOLDOWN_EXPOSED_MS)
        }
        if (record.contentType == RecContentType.ARTICLE && record.clickCount > 0) {
            maxCooldown = maxOf(maxCooldown, RecommendationConfig.COOLDOWN_ARTICLE_CLICK_MS)
        }
        if (record.contentType == RecContentType.VIDEO) {
            if (record.dwellMs >= RecommendationConfig.VIDEO_WATCH_SHORT_MS) {
                maxCooldown = maxOf(maxCooldown, RecommendationConfig.COOLDOWN_VIDEO_WATCH_10S_MS)
            }
            if (record.watchCompletion >= RecommendationConfig.VIDEO_COMPLETION_HALF) {
                maxCooldown = maxOf(maxCooldown, RecommendationConfig.COOLDOWN_VIDEO_WATCH_50P_MS)
            }
            if (record.watchCompletion >= RecommendationConfig.VIDEO_COMPLETION_FULL) {
                maxCooldown = maxOf(maxCooldown, RecommendationConfig.COOLDOWN_VIDEO_COMPLETE_MS)
            }
        }
        if (record.liked || record.favorited) {
            maxCooldown = maxOf(maxCooldown, RecommendationConfig.COOLDOWN_ENGAGED_MS)
        }
        return maxCooldown
    }

    fun getBlockedContentIds(type: RecContentType): Set<String> {
        val now = clock()
        val out = HashSet<String>(sessionSetFor(type))
        val map = exposureMapFor(type)
        for ((id, rec) in map) {
            if (isRecordInCooldown(rec, now)) {
                out.add(id)
                if (rec.secondaryId.isNotBlank()) out.add(rec.secondaryId)
            }
        }
        return out
    }

    // =========================================================================
    // 2. Genuine Exposure & Behavior Recording (Async Batched SQLite Writes)
    // =========================================================================

    /**
     * Records a GENUINE screen exposure (card visible >= 50% area for >= 1s).
     * NEVER call this for background-prefetched or off-screen items!
     */
    fun recordGenuineExposure(
        type: RecContentType,
        contentId: String,
        title: String,
        authorMid: Long,
        category: String,
        secondaryId: String = "",
        coverUrl: String = "",
        durationSec: Int = 0,
    ) {
        if (contentId.isBlank()) return
        val now = clock()
        val fp = ContentSimilarity.fingerprintOf(
            contentId = contentId,
            title = title,
            secondaryId = secondaryId,
            authorMid = authorMid,
            durationSec = durationSec,
            coverUrl = coverUrl,
        )
        val updated = updateExposureRecord(type, contentId) { prev ->
            ExposureRecord(
                contentType = type,
                contentId = contentId,
                secondaryId = secondaryId.ifBlank { prev?.secondaryId.orEmpty() },
                normTitle = fp.normTitle.ifBlank { prev?.normTitle.orEmpty() },
                titleSimHash = if (fp.simHash != 0L) fp.simHash else (prev?.titleSimHash ?: 0L),
                authorMid = if (authorMid > 0L) authorMid else (prev?.authorMid ?: 0L),
                category = category.ifBlank { prev?.category.orEmpty() },
                coverKey = fp.coverKey.ifBlank { prev?.coverKey.orEmpty() },
                durationSec = if (durationSec > 0) durationSec else (prev?.durationSec ?: 0),
                firstExposedAt = prev?.firstExposedAt?.takeIf { it > 0L } ?: now,
                lastExposedAt = now,
                exposureCount = (prev?.exposureCount ?: 0) + 1,
                clickCount = prev?.clickCount ?: 0,
                dwellMs = maxOf(prev?.dwellMs ?: 0L, RecommendationConfig.EXPOSURE_MIN_DURATION_MS),
                watchCompletion = prev?.watchCompletion ?: 0f,
                liked = prev?.liked ?: false,
                favorited = prev?.favorited ?: false,
                disliked = prev?.disliked ?: false,
                commented = prev?.commented ?: false,
            )
        }
        addRecentFingerprint(type, fp)
        markDispatchedInSession(type, contentId, updated.secondaryId)
        enqueueExposureWrite(updated)
    }

    /**
     * Records a user interaction signal (dwell 3s, fast swipe, click, watch progress, read duration,
     * comments, like, favorite, or explicit dislike), updating BOTH exposure cooldown metadata AND
     * the local time-decayed interest profile (deduped per session so identical signals never double-count).
     */
    fun recordBehavior(
        type: RecContentType,
        contentId: String,
        behavior: RecBehaviorType,
        title: String = "",
        authorMid: Long = 0L,
        category: String = "",
        secondaryId: String = "",
        coverUrl: String = "",
        durationSec: Int = 0,
        dwellMs: Long = 0L,
        watchCompletion: Float = 0f,
        tags: List<String> = emptyList(),
    ) {
        if (contentId.isBlank()) return
        val now = clock()
        val fp = ContentSimilarity.fingerprintOf(
            contentId = contentId,
            title = title,
            secondaryId = secondaryId,
            authorMid = authorMid,
            durationSec = durationSec,
            coverUrl = coverUrl,
        )

        // Update exposure record metadata (even fast swipe does NOT increment exposureCount so it won't falsely trigger 3d exposure unless >=1s!)
        val shouldPersistRecord = behavior != RecBehaviorType.FAST_SWIPE
        if (shouldPersistRecord) {
            val updated = updateExposureRecord(type, contentId) { prev ->
                val nextClick = (prev?.clickCount ?: 0) + if (behavior == RecBehaviorType.CLICK) 1 else 0
                val nextDwell = maxOf(prev?.dwellMs ?: 0L, dwellMs)
                val nextComp = maxOf(prev?.watchCompletion ?: 0f, watchCompletion.coerceIn(0f, 1f))
                val nextExp = (prev?.exposureCount ?: 0).coerceAtLeast(
                    if (behavior == RecBehaviorType.DWELL_3S || behavior == RecBehaviorType.CLICK) 1 else 0
                )
                ExposureRecord(
                    contentType = type,
                    contentId = contentId,
                    secondaryId = secondaryId.ifBlank { prev?.secondaryId.orEmpty() },
                    normTitle = fp.normTitle.ifBlank { prev?.normTitle.orEmpty() },
                    titleSimHash = if (fp.simHash != 0L) fp.simHash else (prev?.titleSimHash ?: 0L),
                    authorMid = if (authorMid > 0L) authorMid else (prev?.authorMid ?: 0L),
                    category = category.ifBlank { prev?.category.orEmpty() },
                    coverKey = fp.coverKey.ifBlank { prev?.coverKey.orEmpty() },
                    durationSec = if (durationSec > 0) durationSec else (prev?.durationSec ?: 0),
                    firstExposedAt = prev?.firstExposedAt?.takeIf { it > 0L } ?: now,
                    lastExposedAt = now,
                    exposureCount = nextExp,
                    clickCount = nextClick,
                    dwellMs = nextDwell,
                    watchCompletion = nextComp,
                    liked = (prev?.liked ?: false) || behavior == RecBehaviorType.LIKE,
                    favorited = (prev?.favorited ?: false) || behavior == RecBehaviorType.FAVORITE,
                    disliked = (prev?.disliked ?: false) || behavior == RecBehaviorType.DISLIKE,
                    commented = (prev?.commented ?: false) || behavior == RecBehaviorType.OPEN_COMMENTS,
                )
            }
            addRecentFingerprint(type, fp)
            enqueueExposureWrite(updated)
        }

        // Prevent duplicate accumulation of the exact same behavior on the same item in one session
        val dedupKey = "${type.id}:$contentId:${behavior.name}"
        if (!recordedBehaviorKeys.add(dedupKey)) return

        val weight = behavior.weight
        val deltas = ArrayList<InterestDelta>(12)
        val cleanCat = category.trim().lowercase(Locale.ROOT)
        if (cleanCat.length in 2..20) {
            deltas += InterestDelta("category", cleanCat, weight, now)
        }
        if (authorMid > 0L) {
            // Author preference scales strongly on click/like/fav/dislike, lightly on swipe
            val authorFactor = if (behavior == RecBehaviorType.FAST_SWIPE) 0.35 else 1.0
            deltas += InterestDelta("author", authorMid.toString(), weight * authorFactor, now)
        }
        if (title.isNotBlank()) {
            val kws = ContentSimilarity.extractKeywords(title, category, tags)
            val kwWeight = weight * 0.65
            for (kw in kws) {
                deltas += InterestDelta("keyword", kw, kwWeight, now)
            }
        }
        if (type == RecContentType.VIDEO && durationSec > 0 && behavior != RecBehaviorType.FAST_SWIPE) {
            val bucket = ContentSimilarity.durationBucket(durationSec)
            if (bucket != "unknown") {
                deltas += InterestDelta("duration_bucket", bucket, weight * 0.45, now)
            }
        }
        if (behavior == RecBehaviorType.READ_15S || behavior == RecBehaviorType.WATCH_50P || behavior == RecBehaviorType.WATCH_COMPLETE) {
            deltas += InterestDelta("content_habit", type.id, weight * 0.4, now)
        }

        if (deltas.isNotEmpty()) {
            applyInterestDeltasLocally(deltas)
            enqueueInterestDeltas(deltas)
        }
    }

    /**
     * Convenience helper for recording video watch telemetry when leaving a video or switching videos.
     */
    fun recordVideoWatchProgress(
        bvid: String,
        title: String,
        authorMid: Long,
        category: String,
        coverUrl: String,
        durationSec: Int,
        watchedMs: Long,
    ) {
        if (bvid.isBlank() || watchedMs < 2_000L) return
        val completion = if (durationSec > 0) {
            (watchedMs.toFloat() / (durationSec * 1000f)).coerceIn(0f, 1f)
        } else {
            0f
        }
        val behavior = when {
            completion >= RecommendationConfig.VIDEO_COMPLETION_FULL -> RecBehaviorType.WATCH_COMPLETE
            completion >= RecommendationConfig.VIDEO_COMPLETION_HALF -> RecBehaviorType.WATCH_50P
            watchedMs >= RecommendationConfig.VIDEO_WATCH_SHORT_MS -> RecBehaviorType.CLICK
            else -> RecBehaviorType.DWELL_3S
        }
        recordBehavior(
            type = RecContentType.VIDEO,
            contentId = bvid,
            behavior = behavior,
            title = title,
            authorMid = authorMid,
            category = category,
            coverUrl = coverUrl,
            durationSec = durationSec,
            dwellMs = watchedMs,
            watchCompletion = completion,
        )
    }

    /**
     * Flushes all queued exposures & interest deltas synchronously (used in tests or app pause).
     */
    fun flushNowSync() {
        val expBatch = ArrayList<ExposureRecord>()
        val it = pendingExposures.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            expBatch += entry.value
            it.remove()
        }
        if (expBatch.isNotEmpty()) {
            store.upsertExposuresBatch(expBatch)
            val totalWrites = writeCounter.addAndGet(expBatch.size)
            if (totalWrites >= 200) {
                writeCounter.set(0)
                store.pruneOldExposures(RecContentType.VIDEO, RecommendationConfig.MAX_RECORDS_PER_TYPE)
                store.pruneOldExposures(RecContentType.ARTICLE, RecommendationConfig.MAX_RECORDS_PER_TYPE)
            }
        }
        val deltaBatch: List<InterestDelta> = synchronized(deltaLock) {
            if (pendingInterestDeltas.isEmpty()) emptyList()
            else {
                val copy = ArrayList(pendingInterestDeltas)
                pendingInterestDeltas.clear()
                copy
            }
        }
        if (deltaBatch.isNotEmpty()) {
            store.applyInterestDeltasBatch(deltaBatch)
        }
    }

    // =========================================================================
    // 3. Local Interest Profile Queries (with Exponential Time Decay)
    // =========================================================================

    fun getTopInterestKeywords(limit: Int = 8): List<String> {
        val now = clock()
        return interestMap.values
            .filter { it.dimension == "keyword" }
            .map { it.featureKey to decayedScore(it, now) }
            .filter { it.second > 1.2 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    fun getTopInterestAuthorMids(limit: Int = 8): List<Long> {
        val now = clock()
        return interestMap.values
            .filter { it.dimension == "author" }
            .mapNotNull { f ->
                val mid = f.featureKey.toLongOrNull() ?: return@mapNotNull null
                val s = decayedScore(f, now)
                if (mid > 0L && s > 2.0) mid to s else null
            }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    fun getDislikedAuthorMids(): Set<Long> {
        val now = clock()
        return interestMap.values
            .filter { it.dimension == "author" && decayedScore(it, now) <= -12.0 }
            .mapNotNull { it.featureKey.toLongOrNull() }
            .toSet()
    }

    fun getInterestScore(dimension: String, featureKey: String, nowMs: Long = clock()): Double {
        val f = interestMap[dimension to featureKey.trim().lowercase(Locale.ROOT)] ?: return 0.0
        return decayedScore(f, nowMs)
    }

    private fun decayedScore(f: InterestFeature, nowMs: Long): Double {
        val ageDays = ((nowMs - f.updatedAt).coerceAtLeast(0L)).toDouble() / RecommendationConfig.DAY_MS.toDouble()
        val decay = 0.5.pow(ageDays / RecommendationConfig.INTEREST_HALF_LIFE_DAYS)
        return f.score * decay
    }

    // =========================================================================
    // 4. Multi-Factor Ranking + Similarity Demotion + Author/Category Diversity
    // =========================================================================

    /**
     * Filters out blocked/duplicate candidates, scores every remaining candidate across 6 dimensions
     * (Interest 35% + Freshness 20% + Log-Quality 15% + Author 10% + Diversity 10% + Exploration 10%),
     * and applies greedy author & category diversity re-ranking.
     * NEVER backfills blocked/already-seen items just to pad [targetCount]!
     */
    fun <T> rankAndDiversify(
        candidates: List<RankableCandidate<T>>,
        targetCount: Int,
        isComprehensiveHome: Boolean,
        extraBlockedIds: Set<String> = emptySet(),
        ignoreSessionDispatched: Boolean = false,
        priorSelectedAuthorHistory: List<String> = emptyList(),
    ): List<T> {
        if (candidates.isEmpty() || targetCount <= 0) return emptyList()
        val nowMs = clock()
        val nowSec = nowMs / 1000L
        val dislikedAuthors = getDislikedAuthorMids()

        // Step A: Strict dedup (ID, secondaryId, persistent cooldown, disliked, & near-duplicate title/cover)
        val batchSeenIds = HashSet<String>(candidates.size)
        val batchFingerprints = ArrayList<ContentSimilarity.ContentFingerprint>(candidates.size)
        val recentHistoryFps = snapshotRecentFingerprints(candidates.first().contentType)

        data class ScoredCandidate<T>(
            val cand: RankableCandidate<T>,
            val fp: ContentSimilarity.ContentFingerprint,
            val baseScore: Double,
            val authorKey: String,
            val categoryKey: String,
        )

        val scored = ArrayList<ScoredCandidate<T>>(candidates.size)
        for (c in candidates) {
            if (c.contentId.isBlank()) continue
            if (c.contentId in extraBlockedIds) continue
            if (c.secondaryId.isNotBlank() && c.secondaryId in extraBlockedIds) continue
            if (c.authorMid > 0L && c.authorMid in dislikedAuthors) continue
            if (!batchSeenIds.add(c.contentId)) continue
            if (c.secondaryId.isNotBlank() && !batchSeenIds.add(c.secondaryId)) continue

            if (shouldBlockCandidate(
                    type = c.contentType,
                    contentId = c.contentId,
                    secondaryId = c.secondaryId,
                    title = c.title,
                    authorMid = c.authorMid,
                    durationSec = c.durationSec,
                    coverUrl = c.coverUrl,
                    ignoreSessionDispatched = ignoreSessionDispatched,
                )
            ) {
                continue
            }

            val fp = ContentSimilarity.fingerprintOf(
                contentId = c.contentId,
                title = c.title,
                secondaryId = c.secondaryId,
                authorMid = c.authorMid,
                durationSec = c.durationSec,
                coverUrl = c.coverUrl,
            )

            // Intra-batch near-duplicate filtering (protects series episodes!)
            if (batchFingerprints.any { ContentSimilarity.isNearDuplicate(fp, it) }) continue
            batchFingerprints += fp

            // 1. Interest match (35%) — category + keywords + video duration bucket
            val catScore = getInterestScore("category", c.category, nowMs)
            val kws = ContentSimilarity.extractKeywords(c.title, c.category, c.tags)
            val kwSum = if (kws.isEmpty()) 0.0 else kws.sumOf { getInterestScore("keyword", it, nowMs) } / kws.size.coerceAtLeast(1)
            val durScore = if (c.contentType == RecContentType.VIDEO && c.durationSec > 0) {
                getInterestScore("duration_bucket", ContentSimilarity.durationBucket(c.durationSec), nowMs)
            } else 0.0
            val rawInterest = catScore * 0.45 + kwSum * 0.40 + durScore * 0.15
            val interestNorm = sigmoidNorm(rawInterest / 12.0)

            // 2. Content freshness (20%) — boosts recently published content smoothly
            val freshnessNorm = if (c.publishTimeSec > 0L && nowSec >= c.publishTimeSec) {
                val ageHours = (nowSec - c.publishTimeSec).toDouble() / 3600.0
                when {
                    ageHours <= 24.0 -> 1.0
                    ageHours <= 72.0 -> 0.85
                    ageHours <= 168.0 -> 0.68
                    ageHours <= 720.0 -> 0.48
                    else -> (0.35 * exp(-(ageHours - 720.0) / 4320.0)).coerceAtLeast(0.12)
                }
            } else {
                0.55
            }

            // 3. Log-normalized quality (15%) — prevents mega-viral old hits from monopolizing top slots
            val viewNorm = (ln(1.0 + c.viewCount.coerceAtLeast(0L).toDouble()) / ln(1.0 + 1_500_000.0)).coerceIn(0.0, 1.0)
            val likeNorm = (ln(1.0 + c.likeCount.coerceAtLeast(0L).toDouble()) / ln(1.0 + 120_000.0)).coerceIn(0.0, 1.0)
            val replyNorm = (ln(1.0 + c.replyCount.coerceAtLeast(0L).toDouble()) / ln(1.0 + 8_000.0)).coerceIn(0.0, 1.0)
            val engageRatio = if (c.viewCount > 200L) {
                ((c.likeCount.toDouble() / c.viewCount.toDouble()) / 0.08).coerceIn(0.0, 1.0)
            } else 0.45
            val mediaBonus = when {
                c.contentType == RecContentType.ARTICLE && c.imageCount >= 3 -> 0.15
                c.contentType == RecContentType.ARTICLE && c.coverUrl.isNotBlank() -> 0.08
                c.contentType == RecContentType.VIDEO && c.durationSec in 90..2400 -> 0.12
                else -> 0.0
            }
            val qualityNorm = (viewNorm * 0.28 + likeNorm * 0.30 + replyNorm * 0.17 + engageRatio * 0.25 + mediaBonus)
                .coerceIn(0.0, 1.0)

            // 4. Author preference (10%)
            val authorRaw = if (c.authorMid > 0L) getInterestScore("author", c.authorMid.toString(), nowMs) else 0.0
            val authorNorm = sigmoidNorm(authorRaw / 10.0)

            // 5. Similarity penalty -> reduces score for moderately similar titles without dropping them
            val simPenalty = ContentSimilarity.softSimilarityPenalty(fp, recentHistoryFps)
            val baseDiversity = (1.0 - simPenalty * 0.75).coerceIn(0.1, 1.0)

            // 6. Controlled exploration jitter (10%) to avoid filter bubbles
            val exploreNorm = random.nextDouble(0.0, 1.0)

            val total =
                interestNorm * RecommendationConfig.RANK_INTEREST +
                    freshnessNorm * RecommendationConfig.RANK_FRESHNESS +
                    qualityNorm * RecommendationConfig.RANK_QUALITY +
                    authorNorm * RecommendationConfig.RANK_AUTHOR +
                    baseDiversity * RecommendationConfig.RANK_DIVERSITY +
                    exploreNorm * RecommendationConfig.RANK_EXPLORATION +
                    c.channelBoost

            val authorKey = if (c.authorMid > 0L) "mid:${c.authorMid}" else "name:${c.authorName.trim().lowercase(Locale.ROOT)}"
            val categoryKey = c.category.trim().lowercase(Locale.ROOT).ifBlank { "general" }
            scored += ScoredCandidate(c, fp, total, authorKey, categoryKey)
        }

        if (scored.isEmpty()) return emptyList()

        // Step B: Greedy Diversity Re-Ranking (strictly enforces author & category spacing rules)
        val remaining = scored.sortedByDescending { it.baseScore }.toMutableList()
        val picked = ArrayList<ScoredCandidate<T>>(targetCount.coerceAtMost(remaining.size))
        val authorTimeline = ArrayList<String>(priorSelectedAuthorHistory.takeLast(30) + emptyList())

        while (picked.size < targetCount && remaining.isNotEmpty()) {
            val lastAuthor = authorTimeline.lastOrNull()
            val window10 = authorTimeline.takeLast(9)
            val window30 = authorTimeline.takeLast(29)
            val lastCat1 = picked.lastOrNull()?.categoryKey
            val lastCat2 = picked.getOrNull(picked.lastIndex - 1)?.categoryKey
            val pickedFps = picked.map { it.fp }

            var bestIdx = -1
            var bestAdjustedScore = Double.NEGATIVE_INFINITY

            // Scan top 24 remaining candidates for best score+diversity trade-off
            val scanLimit = remaining.size.coerceAtMost(24)
            for (i in 0 until scanLimit) {
                val cand = remaining[i]
                val count10 = window10.count { it == cand.authorKey }
                val count30 = window30.count { it == cand.authorKey }
                if (count10 >= RecommendationConfig.MAX_SAME_AUTHOR_IN_10) continue
                if (count30 >= RecommendationConfig.MAX_SAME_AUTHOR_IN_30) continue

                var adj = cand.baseScore
                // Strongly avoid adjacent same-author cards
                if (lastAuthor != null && cand.authorKey == lastAuthor) adj -= 0.45
                // Softly penalize repeating author within the 10-card window
                if (count10 >= 1) adj -= 0.14
                // On comprehensive Home feed, avoid >2 consecutive items of the exact same category
                if (isComprehensiveHome && lastCat1 != null && cand.categoryKey == lastCat1) {
                    adj -= if (lastCat2 == cand.categoryKey) 0.40 else 0.12
                }
                // Softly demote items whose titles resemble already-picked items in this batch
                val batchSim = ContentSimilarity.softSimilarityPenalty(cand.fp, pickedFps)
                if (batchSim > 0.0) adj -= batchSim * 0.25

                if (adj > bestAdjustedScore) {
                    bestAdjustedScore = adj
                    bestIdx = i
                }
            }

            // If every candidate in top 24 hit the strict author cap, scan further down before stopping
            if (bestIdx < 0) {
                for (i in scanLimit until remaining.size) {
                    val cand = remaining[i]
                    val count10 = window10.count { it == cand.authorKey }
                    val count30 = window30.count { it == cand.authorKey }
                    if (count10 < RecommendationConfig.MAX_SAME_AUTHOR_IN_10 &&
                        count30 < RecommendationConfig.MAX_SAME_AUTHOR_IN_30
                    ) {
                        bestIdx = i
                        break
                    }
                }
            }
            if (bestIdx < 0) break // Strict author cap respected — don't flood feed with 1 author

            val chosen = remaining.removeAt(bestIdx)
            picked += chosen
            authorTimeline += chosen.authorKey
        }

        return picked.map { it.cand.item }
    }

    // =========================================================================
    // Internal Helpers
    // =========================================================================

    private fun exposureMapFor(type: RecContentType): ConcurrentHashMap<String, ExposureRecord> =
        if (type == RecContentType.VIDEO) videoExposures else articleExposures

    private fun secondaryMapFor(type: RecContentType): ConcurrentHashMap<String, String> =
        if (type == RecContentType.VIDEO) videoSecondaryIndex else articleSecondaryIndex

    private fun sessionSetFor(type: RecContentType): MutableSet<String> =
        if (type == RecContentType.VIDEO) sessionDispatchedVideos else sessionDispatchedArticles

    fun isPermanentlyDisliked(type: RecContentType, contentId: String, secondaryId: String = ""): Boolean {
        return findExposureRecord(type, contentId, secondaryId)?.disliked == true
    }

    fun getLastExposedAtMs(type: RecContentType, contentId: String, secondaryId: String = ""): Long {
        return findExposureRecord(type, contentId, secondaryId)?.lastExposedAt ?: 0L
    }

    private fun findExposureRecord(type: RecContentType, contentId: String, secondaryId: String): ExposureRecord? {
        val map = exposureMapFor(type)
        map[contentId]?.let { return it }
        if (secondaryId.isNotBlank()) {
            map[secondaryId]?.let { return it }
            secondaryMapFor(type)[secondaryId]?.let { primaryId ->
                map[primaryId]?.let { return it }
            }
        }
        return null
    }

    private fun updateExposureRecord(
        type: RecContentType,
        contentId: String,
        transform: (ExposureRecord?) -> ExposureRecord,
    ): ExposureRecord {
        val map = exposureMapFor(type)
        val next = map.compute(contentId) { _, prev -> transform(prev) }!!
        if (next.secondaryId.isNotBlank()) {
            secondaryMapFor(type)[next.secondaryId] = next.contentId
        }
        return next
    }

    private fun addRecentFingerprint(type: RecContentType, fp: ContentSimilarity.ContentFingerprint) {
        if (fp.normTitle.isBlank() && fp.coverKey.isBlank()) return
        synchronized(fpLock) {
            val deque = if (type == RecContentType.VIDEO) recentVideoFingerprints else recentArticleFingerprints
            deque.addFirst(fp)
            while (deque.size > RecommendationConfig.RECENT_FINGERPRINT_WINDOW) {
                deque.removeLast()
            }
        }
    }

    private fun snapshotRecentFingerprints(type: RecContentType): List<ContentSimilarity.ContentFingerprint> =
        synchronized(fpLock) {
            val deque = if (type == RecContentType.VIDEO) recentVideoFingerprints else recentArticleFingerprints
            ArrayList(deque)
        }

    private fun applyInterestDeltasLocally(deltas: List<InterestDelta>) {
        val maxAbs = RecommendationConfig.MAX_INTEREST_SCORE_ABS
        for (d in deltas) {
            interestMap.compute(d.dimension to d.featureKey) { _, prev ->
                val nextScore = ((prev?.score ?: 0.0) + d.delta).coerceIn(-maxAbs, maxAbs)
                InterestFeature(
                    dimension = d.dimension,
                    featureKey = d.featureKey,
                    score = nextScore,
                    eventCount = (prev?.eventCount ?: 0) + 1,
                    updatedAt = d.timestampMs,
                )
            }
        }
    }

    private fun enqueueExposureWrite(record: ExposureRecord) {
        pendingExposures[record.contentType to record.contentId] = record
        scheduleAsyncFlush()
    }

    private fun enqueueInterestDeltas(deltas: List<InterestDelta>) {
        synchronized(deltaLock) {
            pendingInterestDeltas.addAll(deltas)
        }
        scheduleAsyncFlush()
    }

    private fun scheduleAsyncFlush() {
        if (!flushScheduled.compareAndSet(false, true)) return
        ioScope.launch {
            delay(800L)
            flushScheduled.set(false)
            flushMutex.withLock {
                runCatching { flushNowSync() }
            }
        }
    }

    private fun sigmoidNorm(x: Double): Double = 1.0 / (1.0 + exp(-x.coerceIn(-12.0, 12.0)))
}
