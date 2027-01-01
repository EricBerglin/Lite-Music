package com.bilipure.music.core.posts

import android.content.Context
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.exp

/**
 * Strictly per-account (ownerMid; guest = 0L) personal recommendation preference store.
 *
 * Isolates:
 * - Personal creator preference (positive reads/likes vs dislikes/blocks) — NEVER shared across accounts!
 * - Short-term (1–7 day) topic/keyword interest profile (layer 2 of 3-layer interest fusion)
 * - Current session topic/keyword interest profile (layer 3 of 3-layer interest fusion, with anti-overfitting cap)
 * - Explicit vs implicit gating: when `autoLearnEnabled == false`, ALL implicit browse/dwell updates are ignored,
 *   while explicit user actions (dislike / block) still take effect immediately.
 */
class AccountCreatorPreferenceStore {

    private data class TimedAffinity(
        val positive: Double = 0.0,
        val negative: Double = 0.0,
        val updatedAtMs: Long = 0L,
    )

    private val authorAffinity = ConcurrentHashMap<Long, TimedAffinity>()
    private val longTermTopics = ConcurrentHashMap<String, TimedAffinity>()
    private val shortTermTopics = ConcurrentHashMap<String, TimedAffinity>()
    private val sessionTopics = ConcurrentHashMap<String, Double>()

    @Volatile
    private var loadedOwnerMid: Long = Long.MIN_VALUE

    fun load(context: Context, ownerMid: Long) {
        clearInMemory()
        loadedOwnerMid = ownerMid
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(key(ownerMid), null) ?: return
        runCatching {
            val root = JSONObject(raw)
            val now = System.currentTimeMillis()
            root.optJSONObject("authors")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val midStr = keys.next()
                    val mid = midStr.toLongOrNull() ?: continue
                    val e = obj.optJSONObject(midStr) ?: continue
                    val at = e.optLong("t", 0L)
                    if (now - at < AUTHOR_KEEP_MS) {
                        authorAffinity[mid] = TimedAffinity(e.optDouble("p", 0.0), e.optDouble("n", 0.0), at)
                    }
                }
            }
            root.optJSONObject("longTopics")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val e = obj.optJSONObject(k) ?: continue
                    val at = e.optLong("t", 0L)
                    if (now - at < LONG_TERM_KEEP_MS) {
                        longTermTopics[k] = TimedAffinity(e.optDouble("p", 0.0), e.optDouble("n", 0.0), at)
                    }
                }
            }
            root.optJSONObject("shortTopics")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val e = obj.optJSONObject(k) ?: continue
                    val at = e.optLong("t", 0L)
                    if (now - at < SHORT_TERM_KEEP_MS) {
                        shortTermTopics[k] = TimedAffinity(e.optDouble("p", 0.0), e.optDouble("n", 0.0), at)
                    }
                }
            }
        }
    }

    fun save(context: Context, ownerMid: Long) {
        if (ownerMid != loadedOwnerMid && loadedOwnerMid != Long.MIN_VALUE) return
        val now = System.currentTimeMillis()
        val authorsObj = JSONObject()
        authorAffinity.entries
            .filter { now - it.value.updatedAtMs < AUTHOR_KEEP_MS }
            .sortedByDescending { it.value.updatedAtMs }
            .take(MAX_AUTHORS)
            .forEach { (mid, v) ->
                authorsObj.put(mid.toString(), JSONObject().put("p", v.positive).put("n", v.negative).put("t", v.updatedAtMs))
            }
        val longTopicsObj = JSONObject()
        longTermTopics.entries
            .filter { now - it.value.updatedAtMs < LONG_TERM_KEEP_MS }
            .sortedByDescending { it.value.updatedAtMs }
            .take(MAX_LONG_TOPICS)
            .forEach { (k, v) ->
                longTopicsObj.put(k, JSONObject().put("p", v.positive).put("n", v.negative).put("t", v.updatedAtMs))
            }
        val topicsObj = JSONObject()
        shortTermTopics.entries
            .filter { now - it.value.updatedAtMs < SHORT_TERM_KEEP_MS }
            .sortedByDescending { it.value.updatedAtMs }
            .take(MAX_TOPICS)
            .forEach { (k, v) ->
                topicsObj.put(k, JSONObject().put("p", v.positive).put("n", v.negative).put("t", v.updatedAtMs))
            }
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(
                key(ownerMid),
                JSONObject()
                    .put("authors", authorsObj)
                    .put("longTopics", longTopicsObj)
                    .put("shortTopics", topicsObj)
                    .toString(),
            )
            .apply()
    }

    fun clearInMemory() {
        authorAffinity.clear()
        longTermTopics.clear()
        shortTermTopics.clear()
        sessionTopics.clear()
    }

    fun recordAuthorSignal(
        mid: Long,
        positive: Boolean,
        weight: Double,
        explicit: Boolean,
        autoLearnEnabled: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (mid <= 0L) return
        if (!explicit && !autoLearnEnabled) return
        val delta = weight.coerceIn(0.1, 4.0)
        authorAffinity.compute(mid) { _, prev ->
            val p = decayed(prev?.positive ?: 0.0, prev?.updatedAtMs ?: nowMs, nowMs, AUTHOR_HALF_LIFE_DAYS)
            val n = decayed(prev?.negative ?: 0.0, prev?.updatedAtMs ?: nowMs, nowMs, AUTHOR_HALF_LIFE_DAYS)
            if (positive) TimedAffinity((p + delta).coerceAtMost(20.0), n, nowMs)
            else TimedAffinity(p, (n + delta).coerceAtMost(20.0), nowMs)
        }
    }

    fun recordTopicSignal(
        topicOrKeyword: String,
        positive: Boolean,
        weight: Double,
        explicit: Boolean,
        autoLearnEnabled: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val clean = topicOrKeyword.trim().lowercase()
        if (clean.length < 2) return
        if (!explicit && !autoLearnEnabled) return
        val delta = weight.coerceIn(0.1, 3.0)
        // Layer 1: Account-scoped Long-Term Interest (30-90d, half-life 45d, slow accrual to prevent one-click hijack)
        val longDelta = (delta * if (explicit) 0.85 else 0.40).coerceAtMost(2.0)
        longTermTopics.compute(clean) { _, prev ->
            val p = decayed(prev?.positive ?: 0.0, prev?.updatedAtMs ?: nowMs, nowMs, LONG_TERM_HALF_LIFE_DAYS)
            val n = decayed(prev?.negative ?: 0.0, prev?.updatedAtMs ?: nowMs, nowMs, LONG_TERM_HALF_LIFE_DAYS)
            if (positive) TimedAffinity((p + longDelta).coerceAtMost(30.0), n, nowMs)
            else TimedAffinity(p, (n + longDelta).coerceAtMost(30.0), nowMs)
        }
        // Layer 2: Short-Term Interest (3-7d, half-life 5d)
        shortTermTopics.compute(clean) { _, prev ->
            val p = decayed(prev?.positive ?: 0.0, prev?.updatedAtMs ?: nowMs, nowMs, SHORT_TERM_HALF_LIFE_DAYS)
            val n = decayed(prev?.negative ?: 0.0, prev?.updatedAtMs ?: nowMs, nowMs, SHORT_TERM_HALF_LIFE_DAYS)
            if (positive) TimedAffinity((p + delta).coerceAtMost(12.0), n, nowMs)
            else TimedAffinity(p, (n + delta).coerceAtMost(12.0), nowMs)
        }
        // Anti-overfitting cap on current session interest ([-3.0, +4.0])
        sessionTopics.compute(clean) { _, prev ->
            val next = (prev ?: 0.0) + if (positive) delta * 0.7 else -delta * 0.8
            next.coerceIn(-3.0, 4.0)
        }
    }

    /** Personal creator preference in [0.0, 1.0]; neutral 0.50 when no history. */
    fun authorPreferenceScore(mid: Long, nowMs: Long = System.currentTimeMillis()): Double {
        if (mid <= 0L) return 0.50
        val entry = authorAffinity[mid] ?: return 0.50
        val p = decayed(entry.positive, entry.updatedAtMs, nowMs, AUTHOR_HALF_LIFE_DAYS)
        val n = decayed(entry.negative, entry.updatedAtMs, nowMs, AUTHOR_HALF_LIFE_DAYS)
        return ((p - n * 1.4) / (p + n + 3.0) * 0.5 + 0.5).coerceIn(0.05, 0.98)
    }

    fun shortTermKeywords(limit: Int = 8, nowMs: Long = System.currentTimeMillis()): List<String> =
        shortTermTopics.entries
            .map { (k, v) ->
                val score = decayed(v.positive, v.updatedAtMs, nowMs, SHORT_TERM_HALF_LIFE_DAYS) -
                    decayed(v.negative, v.updatedAtMs, nowMs, SHORT_TERM_HALF_LIFE_DAYS) * 1.2
                k to score
            }
            .filter { it.second > 0.25 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }

    fun sessionKeywords(limit: Int = 6): List<String> =
        sessionTopics.entries
            .filter { it.value > 0.30 }
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }

    fun snapshotAuthorPrefs(nowMs: Long = System.currentTimeMillis()): Map<Long, Double> =
        authorAffinity.keys.associateWith { authorPreferenceScore(it, nowMs) }

    /** Signed personal creator preference in [-1.0, +1.0]; 0.0 when neutral/unknown. */
    fun authorPreference(mid: Long, nowMs: Long = System.currentTimeMillis()): Double =
        ((authorPreferenceScore(mid, nowMs) - 0.5) * 2.0).coerceIn(-1.0, 1.0)

    /** Signed topic preference map in [-1.0, +1.0] for TopicDiscoveryPool weighting. */
    fun snapshotTopicPrefs(nowMs: Long = System.currentTimeMillis()): Map<String, Double> =
        shortTermTopics.entries.associate { (k, v) ->
            val p = decayed(v.positive, v.updatedAtMs, nowMs, SHORT_TERM_HALF_LIFE_DAYS)
            val n = decayed(v.negative, v.updatedAtMs, nowMs, SHORT_TERM_HALF_LIFE_DAYS)
            k to ((p - n * 1.3) / (p + n + 2.5)).coerceIn(-1.0, 1.0)
        }

    fun topLongTermKeywords(limit: Int = 8, nowMs: Long = System.currentTimeMillis()): List<String> =
        longTermTopics.entries
            .map { (k, v) ->
                val score = decayed(v.positive, v.updatedAtMs, nowMs, LONG_TERM_HALF_LIFE_DAYS) -
                    decayed(v.negative, v.updatedAtMs, nowMs, LONG_TERM_HALF_LIFE_DAYS) * 1.25
                k to score
            }
            .filter { it.second > 0.35 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }

    fun topLongTermAuthorMids(limit: Int = 8, nowMs: Long = System.currentTimeMillis()): List<Long> =
        authorAffinity.entries
            .map { (mid, v) ->
                val score = decayed(v.positive, v.updatedAtMs, nowMs, AUTHOR_HALF_LIFE_DAYS) -
                    decayed(v.negative, v.updatedAtMs, nowMs, AUTHOR_HALF_LIFE_DAYS) * 1.4
                mid to score
            }
            .filter { it.first > 0L && it.second > 0.50 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }

    fun topShortTermKeywords(limit: Int = 8, nowMs: Long = System.currentTimeMillis()): List<String> =
        shortTermKeywords(limit, nowMs)

    fun topSessionKeywords(limit: Int = 6): List<String> = sessionKeywords(limit)

    fun recordAuthorSignal(
        authorMid: Long,
        delta: Double,
        explicit: Boolean,
        autoLearnEnabled: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (delta == 0.0) return
        recordAuthorSignal(
            mid = authorMid,
            positive = delta > 0.0,
            weight = kotlin.math.abs(delta),
            explicit = explicit,
            autoLearnEnabled = autoLearnEnabled,
            nowMs = nowMs,
        )
    }

    fun recordTopicSignal(
        topic: String,
        delta: Double,
        explicit: Boolean,
        autoLearnEnabled: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (delta == 0.0) return
        recordTopicSignal(
            topicOrKeyword = topic,
            positive = delta > 0.0,
            weight = kotlin.math.abs(delta),
            explicit = explicit,
            autoLearnEnabled = autoLearnEnabled,
            nowMs = nowMs,
        )
    }

    private fun decayed(value: Double, prevMs: Long, nowMs: Long, halfLifeDays: Double): Double {
        if (value <= 0.0 || prevMs <= 0L) return 0.0
        val ageDays = ((nowMs - prevMs).coerceAtLeast(0L)) / 86_400_000.0
        return value * exp(-0.693147 * ageDays / halfLifeDays)
    }

    companion object {
        private const val PREFS = "miku_account_creator_prefs_v1"
        private const val AUTHOR_HALF_LIFE_DAYS = 21.0
        private const val LONG_TERM_HALF_LIFE_DAYS = 45.0
        private const val SHORT_TERM_HALF_LIFE_DAYS = 4.0
        private const val AUTHOR_KEEP_MS = 60L * 24 * 60 * 60 * 1000
        private const val LONG_TERM_KEEP_MS = 90L * 24 * 60 * 60 * 1000
        private const val SHORT_TERM_KEEP_MS = 7L * 24 * 60 * 60 * 1000
        private const val MAX_AUTHORS = 200
        private const val MAX_LONG_TOPICS = 80
        private const val MAX_TOPICS = 60
        private fun key(ownerMid: Long) = "owner_$ownerMid"
    }
}
