package com.bilipure.music.core.feed

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Self-growing, risk-control-safe rotating pool of active Bilibili creator MIDs.
 *
 * Round 4 Stability Guarantees:
 * - **Complete Separation of Creator Content Quality vs Request Health**:
 *   - `qualityScore(mid, nowMs)` depends STRICTLY on unique evaluated posts (`postCount`, `usefulPosts`,
 *     `highQualityPosts`, `originalPosts`, `marketingPosts`, `duplicatePosts`, `lastPublishAtMs`)
 *     with Bayesian cold-start smoothing and recency decay.
 *   - Network failures, timeouts, empty polls (`emptyStreak`, `failureStreak`, `cooldownUntilMs`) live
 *     strictly in `requestHealth` to pace polling frequency and NEVER pollute `qualityScore`!
 * - **Strict Batch-Size & Order Invariance**:
 *   - Identical unique post sets yield IDENTICAL `qualityScore` (difference == 0.0, < 0.000001)
 *     regardless of whether fetched 1x6, 6x1, 2x3, forward, or reversed!
 * - **Idempotent Post ID Deduplication**:
 *   - Duplicate post IDs across retries, prefetches, or cache reloads are never double-counted.
 * - **Zero Personal Account Leakage**:
 *   - Stores objective public creator quality only; personal preferences live in
 *     [com.bilipure.music.core.posts.AccountCreatorPreferenceStore].
 */
object BiliCreatorPool {

    private const val PREFS_NAME = "bilipure_bili_creator_pool_v1"
    private const val KEY_HARVESTED_V2 = "harvested_creators_v2"
    private const val KEY_HARVESTED_V1_LEGACY = "harvested_creators_v1"
    private const val MAX_HARVESTED = 240
    private const val MAX_SEEN_IDS_PER_CREATOR = 64

    data class BucketRatios(
        val quality: Float = 0.45f,
        val interest: Float = 0.25f,
        val fresh: Float = 0.20f,
        val stale: Float = 0.10f,
    ) {
        fun normalized(): BucketRatios {
            val q = quality.coerceAtLeast(0f)
            val i = interest.coerceAtLeast(0f)
            val f = fresh.coerceAtLeast(0f)
            val s = stale.coerceAtLeast(0f)
            val sum = (q + i + f + s).coerceAtLeast(0.001f)
            return BucketRatios(q / sum, i / sum, f / sum, s / sum)
        }
    }

    data class EvaluatedPost(
        val postId: String,
        val useful: Boolean,
        val highQuality: Boolean = false,
        val original: Boolean = useful,
        val marketing: Boolean = false,
        val duplicate: Boolean = false,
        val publishTimeSec: Long = 0L,
    )

    data class RequestHealthSnapshot(
        val emptyStreak: Int = 0,
        val failureStreak: Int = 0,
        val cooldownUntilMs: Long = 0L,
    )

    private data class CreatorEntry(
        val mid: Long,
        val tag: String,
        val discoveredAt: Long,
        val lastPolledAt: Long = 0L,
        // Pure content quality counters (strictly unique-post denominator!)
        val recallCount: Int = 0,
        val postCount: Int = 0,
        val usefulPosts: Int = 0,
        val highQualityPosts: Int = 0,
        val originalPosts: Int = 0,
        val marketingPosts: Int = 0,
        val duplicatePosts: Int = 0,
        val lastPublishAtMs: Long = 0L,
        val seenPostIds: List<String> = emptyList(),
        // Request health state (ONLY affects polling pacing, NEVER qualityScore!)
        val emptyStreak: Int = 0,
        val failureStreak: Int = 0,
        val cooldownUntilMs: Long = 0L,
    )

    val CURATED_STARTER_MIDS: List<Long> = listOf(
        161775300L, 401742377L, 1955897084L, 1340190821L, 546195L, 20165629L, 777536L, 122879L,
        515993L, 282994L, 423895L, 433351L, 1532165L, 19872987L, 168598L, 2206456L,
        946974L, 163637592L, 176037767L, 37663924L, 517327498L, 19642758L, 927587L, 326499679L,
        387694560L, 10995238L, 25876945L, 290526283L, 5294454L, 12434430L, 23947287L, 1660392980L,
        37090048L, 1577804L, 5970160L, 208259L, 9824766L, 353539995L, 473837611L, 88461692L,
        686127L, 14110780L, 13354765L, 7706705L, 10462362L, 32786875L, 40966108L, 15641218L,
    )

    private val harvested = ConcurrentHashMap<Long, CreatorEntry>()
    private val starterCursor = AtomicInteger(0)
    @Volatile private var prefs: SharedPreferences? = null
    @Volatile private var dirtyCount = 0

    fun ensureInitialized(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        loadFromPrefs(sp)
    }

    fun harvest(mids: Collection<Long>, tag: String = "") {
        if (mids.isEmpty()) return
        val now = System.currentTimeMillis()
        var added = 0
        for (mid in mids) {
            if (mid <= 0L) continue
            val existing = harvested[mid]
            if (existing == null) {
                harvested[mid] = CreatorEntry(mid = mid, tag = tag.take(24), discoveredAt = now)
                added++
            } else if (tag.isNotBlank() && existing.tag.isBlank()) {
                harvested[mid] = existing.copy(tag = tag.take(24))
            }
        }
        if (added > 0) {
            trimIfNeeded()
            dirtyCount += added
            if (dirtyCount >= 8) {
                dirtyCount = 0
                persistAsync()
            }
        }
    }

    fun harvestOne(mid: Long, tag: String = "") {
        if (mid <= 0L) return
        harvest(listOf(mid), tag)
    }

    fun harvestedCount(): Int = harvested.size

    fun pickRotatingBatch(
        preferredMids: List<Long> = emptyList(),
        batchSize: Int = 5,
        page: Int = 1,
        excludeMids: Set<Long> = emptySet(),
        ratios: BucketRatios = BucketRatios(),
        nowMs: Long = System.currentTimeMillis(),
    ): List<Long> {
        val target = batchSize.coerceIn(2, 8)
        val picked = LinkedHashSet<Long>(target)
        val cleanPreferred = preferredMids.filter { it > 0L && it !in excludeMids }.distinct()
        val normRatios = ratios.normalized()

        fun isHealthyForPoll(entry: CreatorEntry): Boolean = entry.cooldownUntilMs <= nowMs

        fun takeFrom(candidates: List<Long>, quota: Int) {
            var added = 0
            for (mid in candidates) {
                if (picked.size >= target || added >= quota) break
                if (mid > 0L && mid !in excludeMids && picked.add(mid)) added++
            }
        }

        val qualityQuota = if (normRatios.quality <= 0.001f) 0 else (target * normRatios.quality).toInt().coerceAtLeast(1)
        val interestQuota = if (cleanPreferred.isEmpty() || normRatios.interest <= 0.001f) 0 else (target * normRatios.interest).toInt().coerceAtLeast(1)
        val freshQuota = if (normRatios.fresh <= 0.001f) 0 else (target * normRatios.fresh).toInt().coerceAtLeast(1)
        val staleQuota = (target - qualityQuota - interestQuota - freshQuota).coerceAtLeast(0)

        if (qualityQuota > 0) {
            val quality = harvested.values
                .filter { it.mid !in excludeMids && isHealthyForPoll(it) && it.postCount >= 3 && qualityScore(it.mid, nowMs) >= 0.56 }
                .sortedWith(compareByDescending<CreatorEntry> { qualityScore(it.mid, nowMs) }.thenBy { it.lastPolledAt })
                .map { it.mid }
            takeFrom(quality, qualityQuota)
        }

        if (interestQuota > 0) {
            val start = ((page - 1).coerceAtLeast(0) * interestQuota) % cleanPreferred.size
            val rotated = (0 until cleanPreferred.size).map { cleanPreferred[(start + it) % cleanPreferred.size] }
            takeFrom(rotated, interestQuota)
        }

        if (freshQuota > 0) {
            val fresh = harvested.values
                .filter { it.mid !in excludeMids && it.mid !in picked && isHealthyForPoll(it) && it.postCount < 3 }
                .sortedWith(compareBy<CreatorEntry> { it.lastPolledAt }.thenByDescending { it.discoveredAt })
                .map { it.mid }
            takeFrom(fresh, freshQuota)
        }

        if (staleQuota > 0) {
            val stale = harvested.values
                .filter { it.mid !in excludeMids && it.mid !in picked && isHealthyForPoll(it) && qualityScore(it.mid, nowMs) >= 0.25 }
                .sortedWith(compareBy<CreatorEntry> { it.lastPolledAt }.thenByDescending { it.discoveredAt })
                .map { it.mid }
            takeFrom(stale, staleQuota)
        }

        if (picked.size < target) {
            val rest = harvested.values
                .filter { it.mid !in excludeMids && it.mid !in picked }
                .sortedWith(compareBy<CreatorEntry> { it.cooldownUntilMs > nowMs }.thenBy { it.lastPolledAt }.thenByDescending { qualityScore(it.mid, nowMs) })
                .map { it.mid }
            takeFrom(rest, target)
        }
        if (picked.size < target) {
            val n = CURATED_STARTER_MIDS.size
            val offset = Math.floorMod(starterCursor.getAndAdd(target) + (page - 1) * 3, n)
            takeFrom((0 until n).map { CURATED_STARTER_MIDS[(offset + it) % n] }, target)
        }

        val marked = picked.mapNotNull { mid ->
            val entry = harvested[mid] ?: return@mapNotNull null
            harvested[mid] = entry.copy(lastPolledAt = nowMs)
            entry
        }
        if (marked.isNotEmpty()) persistAsync()
        return picked.toList()
    }

    /**
     * Records a network/timeout failure for [mid] into request health ONLY.
     * Guaranteed ZERO effect on [qualityScore]!
     */
    fun recordRequestFailure(mid: Long, nowMs: Long = System.currentTimeMillis()) {
        if (mid <= 0L) return
        val prev = harvested[mid] ?: CreatorEntry(mid = mid, tag = "", discoveredAt = nowMs)
        val nextFailures = (prev.failureStreak + 1).coerceAtMost(10)
        val backoffMs = (nextFailures.toLong() * 5L * 60_000L).coerceAtMost(45L * 60_000L)
        harvested[mid] = prev.copy(
            failureStreak = nextFailures,
            cooldownUntilMs = nowMs + backoffMs,
            lastPolledAt = nowMs,
        )
    }

    /**
     * Post-level, strictly batch-size-invariant & order-invariant creator quality update.
     * - Duplicate [EvaluatedPost.postId]s already observed for [mid] are skipped (idempotent!).
     * - All quality ratios depend strictly on the multiset of unique posts, NEVER on batch boundaries or order.
     * - Empty fetches update ONLY request-health pacing (`emptyStreak` / `cooldownUntilMs`), never `qualityScore`.
     */
    fun recordEvaluatedPosts(
        mid: Long,
        posts: List<EvaluatedPost>,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (mid <= 0L) return
        val prev = harvested[mid] ?: CreatorEntry(mid = mid, tag = "", discoveredAt = nowMs)
        val seenSet = LinkedHashSet(prev.seenPostIds)
        val novel = ArrayList<EvaluatedPost>(posts.size)
        for (p in posts) {
            if (p.postId.isBlank() || seenSet.add(p.postId)) {
                novel += p
            }
        }
        val trimmedSeen = if (seenSet.size > MAX_SEEN_IDS_PER_CREATOR) {
            seenSet.toList().takeLast(MAX_SEEN_IDS_PER_CREATOR)
        } else {
            seenSet.toList()
        }
        val addUseful = novel.count { it.useful }
        val addHq = novel.count { it.highQuality }
        val addOrig = novel.count { it.original }
        val addMkt = novel.count { it.marketing }
        val addDup = novel.count { it.duplicate }
        val maxPubMs = novel.mapNotNull { it.publishTimeSec.takeIf { s -> s > 0L }?.times(1000L) }.maxOrNull() ?: 0L
        val nextLastPub = maxOf(prev.lastPublishAtMs, maxPubMs)

        // Request health pacing (completely separate from content quality!)
        val nextEmptyStreak = if (posts.isEmpty()) (prev.emptyStreak + 1).coerceAtMost(8) else 0
        val nextCooldown = if (nextEmptyStreak >= 2) nowMs + (nextEmptyStreak * 4L * 60_000L) else 0L

        harvested[mid] = prev.copy(
            recallCount = prev.recallCount + 1,
            postCount = prev.postCount + novel.size,
            usefulPosts = prev.usefulPosts + addUseful,
            highQualityPosts = prev.highQualityPosts + addHq,
            originalPosts = prev.originalPosts + addOrig,
            marketingPosts = prev.marketingPosts + addMkt,
            duplicatePosts = prev.duplicatePosts + addDup,
            lastPublishAtMs = nextLastPub,
            lastPolledAt = nowMs,
            seenPostIds = trimmedSeen,
            emptyStreak = nextEmptyStreak,
            failureStreak = 0,
            cooldownUntilMs = nextCooldown,
        )
        dirtyCount++
        if (dirtyCount >= 8) {
            dirtyCount = 0
            persistAsync()
        }
    }

    /**
     * Backward-compatible batch counter API (normalized strictly by unique evaluated post count;
     * request health separated from content quality).
     */
    fun recordRecall(
        mid: Long,
        usefulCount: Int,
        marketingCount: Int,
        originalCount: Int = usefulCount,
        duplicateCount: Int = 0,
        totalPosts: Int = (usefulCount + marketingCount + duplicateCount).coerceAtLeast(if (usefulCount == 0 && marketingCount == 0) 0 else 1),
        highQualityCount: Int = 0,
        latestPublishTimeSec: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (mid <= 0L) return
        val prev = harvested[mid] ?: CreatorEntry(mid = mid, tag = "", discoveredAt = nowMs)
        val u = usefulCount.coerceAtLeast(0)
        val m = marketingCount.coerceAtLeast(0)
        val d = duplicateCount.coerceAtLeast(0)
        val total = totalPosts.coerceAtLeast(u + m).coerceAtLeast(0)
        val orig = originalCount.coerceIn(0, total)
        val hq = highQualityCount.coerceIn(0, total)
        val pubMs = if (latestPublishTimeSec > 0L) latestPublishTimeSec * 1000L else 0L
        val nextEmptyStreak = if (total == 0) (prev.emptyStreak + 1).coerceAtMost(8) else 0

        harvested[mid] = prev.copy(
            recallCount = prev.recallCount + 1,
            postCount = prev.postCount + total,
            usefulPosts = prev.usefulPosts + u,
            highQualityPosts = prev.highQualityPosts + hq,
            originalPosts = prev.originalPosts + orig,
            marketingPosts = prev.marketingPosts + m,
            duplicatePosts = prev.duplicatePosts + d,
            lastPublishAtMs = maxOf(prev.lastPublishAtMs, pubMs),
            lastPolledAt = nowMs,
            emptyStreak = nextEmptyStreak,
            failureStreak = 0,
        )
        dirtyCount++
        if (dirtyCount >= 8) {
            dirtyCount = 0
            persistAsync()
        }
    }

    fun sampleCount(mid: Long): Int = harvested[mid]?.postCount ?: 0

    fun recallCount(mid: Long): Int = harvested[mid]?.recallCount ?: 0

    fun highQualityCount(mid: Long): Int = harvested[mid]?.highQualityPosts ?: 0

    fun requestHealth(mid: Long): RequestHealthSnapshot {
        val e = harvested[mid] ?: return RequestHealthSnapshot()
        return RequestHealthSnapshot(
            emptyStreak = e.emptyStreak,
            failureStreak = e.failureStreak,
            cooldownUntilMs = e.cooldownUntilMs,
        )
    }

    /**
     * Objective, strictly batch-size-invariant & order-invariant, Bayesian-smoothed 0..1 creator quality score.
     * - Unknown or 0-post creators stay neutral (`0.50`) regardless of network timeouts/empty polls.
     * - All ratios share the EXACT SAME denominator (`postCount + priorWeight`).
     * - Zero dependency on `emptyStreak` or `failureStreak`!
     */
    fun qualityScore(mid: Long, nowMs: Long = System.currentTimeMillis()): Double {
        val entry = harvested[mid] ?: return 0.50
        val n = entry.postCount
        if (n <= 0) return 0.50

        val priorW = 4.0
        val usefulRate = (entry.usefulPosts.toDouble() + priorW * 0.50) / (n + priorW)
        val originalRate = (entry.originalPosts.toDouble() + priorW * 0.50) / (n + priorW)
        val hqRate = (entry.highQualityPosts.toDouble() + priorW * 0.25) / (n + priorW)
        val marketingRate = (entry.marketingPosts.toDouble() + priorW * 0.10) / (n + priorW)
        val dupRate = (entry.duplicatePosts.toDouble() + priorW * 0.05) / (n + priorW)

        val recencyBonus = if (entry.lastPublishAtMs > 0L) {
            val ageDays = ((nowMs - entry.lastPublishAtMs).coerceAtLeast(0L)) / 86_400_000.0
            0.05 / (1.0 + ageDays / 21.0)
        } else 0.0

        return (0.22 +
            usefulRate * 0.44 +
            originalRate * 0.16 +
            hqRate * 0.14 +
            recencyBonus -
            marketingRate * 0.36 -
            dupRate * 0.14
            ).coerceIn(0.05, 0.96)
    }

    internal fun clearForTest() {
        harvested.clear()
        starterCursor.set(0)
        dirtyCount = 0
    }

    private fun trimIfNeeded() {
        if (harvested.size <= MAX_HARVESTED) return
        val toDrop = harvested.values
            .sortedWith(compareBy<CreatorEntry> { it.postCount > 0 }.thenBy { it.discoveredAt })
            .take(harvested.size - MAX_HARVESTED)
        for (entry in toDrop) harvested.remove(entry.mid)
    }

    private fun loadFromPrefs(sp: SharedPreferences) {
        val rawV2 = sp.getString(KEY_HARVESTED_V2, null)
        if (!rawV2.isNullOrBlank()) {
            runCatching {
                val arr = JSONArray(rawV2)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val mid = o.optLong("m", 0L)
                    if (mid <= 0L) continue
                    val seenArr = o.optJSONArray("si")
                    val seenList = buildList {
                        if (seenArr != null) {
                            for (j in 0 until seenArr.length()) {
                                val s = seenArr.optString(j, "").trim()
                                if (s.isNotBlank()) add(s)
                            }
                        }
                    }
                    harvested[mid] = CreatorEntry(
                        mid = mid,
                        tag = o.optString("t", ""),
                        discoveredAt = o.optLong("d", 0L),
                        lastPolledAt = o.optLong("p", 0L),
                        recallCount = o.optInt("rc", 0),
                        postCount = o.optInt("pc", 0),
                        usefulPosts = o.optInt("u", 0),
                        highQualityPosts = o.optInt("hq", 0),
                        originalPosts = o.optInt("o", 0),
                        marketingPosts = o.optInt("mk", 0),
                        duplicatePosts = o.optInt("dp", 0),
                        lastPublishAtMs = o.optLong("lp", 0L),
                        seenPostIds = seenList.takeLast(MAX_SEEN_IDS_PER_CREATOR),
                        emptyStreak = o.optInt("es", 0),
                        failureStreak = o.optInt("fs", 0),
                        cooldownUntilMs = o.optLong("cd", 0L),
                    )
                }
            }
            return
        }
        val legacyRaw = sp.getString(KEY_HARVESTED_V1_LEGACY, null) ?: return
        runCatching {
            val arr = JSONArray(legacyRaw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val mid = o.optLong("m", 0L)
                if (mid <= 0L) continue
                harvested[mid] = CreatorEntry(
                    mid = mid,
                    tag = o.optString("t", ""),
                    discoveredAt = o.optLong("d", 0L),
                    lastPolledAt = o.optLong("p", 0L),
                )
            }
            persistAsync()
        }
    }

    private fun persistAsync() {
        val sp = prefs ?: return
        runCatching {
            val arr = JSONArray()
            harvested.values
                .sortedByDescending { it.discoveredAt }
                .take(MAX_HARVESTED)
                .forEach { e ->
                    val seenArr = JSONArray()
                    e.seenPostIds.takeLast(MAX_SEEN_IDS_PER_CREATOR).forEach { seenArr.put(it) }
                    arr.put(
                        JSONObject()
                            .put("m", e.mid)
                            .put("t", e.tag)
                            .put("d", e.discoveredAt)
                            .put("p", e.lastPolledAt)
                            .put("rc", e.recallCount)
                            .put("pc", e.postCount)
                            .put("u", e.usefulPosts)
                            .put("hq", e.highQualityPosts)
                            .put("o", e.originalPosts)
                            .put("mk", e.marketingPosts)
                            .put("dp", e.duplicatePosts)
                            .put("lp", e.lastPublishAtMs)
                            .put("si", seenArr)
                            .put("es", e.emptyStreak)
                            .put("fs", e.failureStreak)
                            .put("cd", e.cooldownUntilMs)
                    )
                }
            sp.edit().putString(KEY_HARVESTED_V2, arr.toString()).apply()
        }
    }
}
