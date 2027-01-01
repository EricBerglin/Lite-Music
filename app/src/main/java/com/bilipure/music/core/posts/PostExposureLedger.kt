package com.bilipure.music.core.posts

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Account-isolated exposure, multi-tier read cooldown, pure-image dedup fingerprint, and full
 * pagination cursor persistence ledger for the 2nd-floor Social Posts timeline.
 *
 * Guarantees:
 * - Strictly separates FETCHED / PRELOADED / BUFFERED / DISPATCHED / EXPOSED / READ / ENGAGED / DISLIKED.
 * - Prefetch & undisplayed items NEVER enter persistent read cooldown.
 * - Persists page cursors PLUS per-UP space offsets, per-topic offsets, and following offset across cold starts.
 * - Following timeline uses [followingSeen] only, so ForYou dispatch NEVER hides a followed post.
 * - Survives cold start per Bilibili `ownerMid` and clears cleanly on account switch.
 */
class PostExposureLedger {
    enum class Stage { FETCHED, PRELOADED, BUFFERED, DISPATCHED, EXPOSED, READ, ENGAGED, DISLIKED }

    data class PersistedCursors(
        val featuredPage: Int = 1,
        val dailyPage: Int = 1,
        val dynamicsPage: Int = 1,
        val topicRotationCursor: Int = 0,
        val followingOffset: String = "",
        val spaceOffsets: Map<Long, String> = emptyMap(),
        val topicOffsets: Map<Long, String> = emptyMap(),
    )

    private data class CooldownEntry(
        val stage: Stage,
        val atMs: Long,
    )

    private val stages = ConcurrentHashMap<String, Stage>()
    private val cooldowns = ConcurrentHashMap<String, CooldownEntry>()
    private val recentMediaFingerprints = ConcurrentHashMap<String, Long>()
    val followingSeen = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    var persistedCursors: PersistedCursors = PersistedCursors()
        private set

    fun mark(id: String, stage: Stage, nowMs: Long = System.currentTimeMillis(), mediaFingerprint: String = "") {
        if (id.isBlank()) return
        val prev = stages[id]
        if (prev == null || stage.ordinal >= prev.ordinal) stages[id] = stage
        if (stage.ordinal >= Stage.EXPOSED.ordinal) {
            val prevCool = cooldowns[id]
            if (prevCool == null || stage.ordinal >= prevCool.stage.ordinal || nowMs > prevCool.atMs) {
                val keepStage = if (prevCool != null && prevCool.stage.ordinal > stage.ordinal) prevCool.stage else stage
                cooldowns[id] = CooldownEntry(keepStage, nowMs)
            }
            if (mediaFingerprint.isNotBlank() && stage.ordinal >= Stage.READ.ordinal) {
                recentMediaFingerprints[mediaFingerprint] = nowMs
            }
        }
    }

    fun stageOf(id: String): Stage? = stages[id]

    fun wasDispatched(id: String): Boolean {
        val stage = stages[id] ?: return false
        return stage.ordinal >= Stage.DISPATCHED.ordinal
    }

    fun wasRead(id: String): Boolean {
        val stage = stages[id] ?: return false
        return stage.ordinal >= Stage.READ.ordinal
    }

    fun cooldownActive(id: String, nowMs: Long, readCooldownMs: Long): Boolean {
        val entry = cooldowns[id] ?: return false
        if (entry.stage.ordinal < Stage.READ.ordinal) return false
        return nowMs - entry.atMs < readCooldownMs
    }

    fun isCoolingDown(
        id: String,
        nowMs: Long = System.currentTimeMillis(),
        exposedCooldownMs: Long = DEFAULT_EXPOSED_COOLDOWN_MS,
        readCooldownMs: Long = DEFAULT_READ_COOLDOWN_MS,
        engagedCooldownMs: Long = DEFAULT_ENGAGED_COOLDOWN_MS,
    ): Boolean {
        val entry = cooldowns[id] ?: return false
        val window = when (entry.stage) {
            Stage.DISLIKED -> DISLIKED_COOLDOWN_MS
            Stage.ENGAGED -> engagedCooldownMs
            Stage.READ -> readCooldownMs
            Stage.EXPOSED -> exposedCooldownMs
            else -> return false
        }
        return window > 0L && nowMs - entry.atMs < window
    }

    fun isMediaFingerprintCoolingDown(
        mediaFingerprint: String,
        nowMs: Long = System.currentTimeMillis(),
        readCooldownMs: Long = DEFAULT_READ_COOLDOWN_MS,
    ): Boolean {
        if (mediaFingerprint.isBlank()) return false
        val at = recentMediaFingerprints[mediaFingerprint] ?: return false
        return nowMs - at < readCooldownMs
    }

    fun updateCursors(cursors: PersistedCursors) {
        persistedCursors = PersistedCursors(
            featuredPage = cursors.featuredPage.coerceAtLeast(1),
            dailyPage = cursors.dailyPage.coerceAtLeast(1),
            dynamicsPage = cursors.dynamicsPage.coerceAtLeast(1),
            topicRotationCursor = cursors.topicRotationCursor.coerceAtLeast(0),
            followingOffset = cursors.followingOffset.take(64),
            spaceOffsets = cursors.spaceOffsets.entries
                .filter { it.key > 0L && it.value.isNotBlank() }
                .take(MAX_SPACE_OFFSETS)
                .associate { it.key to it.value.take(64) },
            topicOffsets = cursors.topicOffsets.entries
                .filter { it.key > 0L && it.value.isNotBlank() }
                .take(MAX_TOPIC_OFFSETS)
                .associate { it.key to it.value.take(64) },
        )
    }

    fun clear() {
        stages.clear()
        cooldowns.clear()
        recentMediaFingerprints.clear()
        followingSeen.clear()
        persistedCursors = PersistedCursors()
    }

    fun serializeToJson(nowMs: Long = System.currentTimeMillis()): String {
        val entriesArr = JSONArray()
        cooldowns.entries
            .filter { nowMs - it.value.atMs < MAX_KEEP_MS }
            .sortedByDescending { it.value.atMs }
            .take(MAX_ENTRIES)
            .forEach { (id, entry) ->
                entriesArr.put(
                    JSONObject()
                        .put("i", id)
                        .put("s", entry.stage.name)
                        .put("t", entry.atMs)
                )
            }
        val mediaObj = JSONObject()
        recentMediaFingerprints.entries
            .filter { nowMs - it.value < DEFAULT_READ_COOLDOWN_MS }
            .sortedByDescending { it.value }
            .take(MAX_MEDIA_FPS)
            .forEach { mediaObj.put(it.key, it.value) }

        val spaceObj = JSONObject()
        persistedCursors.spaceOffsets.entries.take(MAX_SPACE_OFFSETS).forEach { (mid, off) ->
            spaceObj.put(mid.toString(), off)
        }
        val topicObj = JSONObject()
        persistedCursors.topicOffsets.entries.take(MAX_TOPIC_OFFSETS).forEach { (tid, off) ->
            topicObj.put(tid.toString(), off)
        }
        val cursorsObj = JSONObject()
            .put("f", persistedCursors.featuredPage)
            .put("d", persistedCursors.dailyPage)
            .put("dy", persistedCursors.dynamicsPage)
            .put("tr", persistedCursors.topicRotationCursor)
            .put("fo", persistedCursors.followingOffset)
            .put("so", spaceObj)
            .put("to", topicObj)

        return JSONObject()
            .put("entries", entriesArr)
            .put("mediaFps", mediaObj)
            .put("cursors", cursorsObj)
            .toString()
    }

    fun deserializeFromJson(raw: String, nowMs: Long = System.currentTimeMillis()) {
        clear()
        runCatching {
            val obj = JSONObject(raw)
            obj.optJSONObject("reads")?.let { reads ->
                val keys = reads.keys()
                while (keys.hasNext()) {
                    val id = keys.next()
                    val at = reads.optLong(id, 0L)
                    if (id.isNotBlank() && at > 0L && nowMs - at < MAX_KEEP_MS) {
                        cooldowns[id] = CooldownEntry(Stage.READ, at)
                        stages[id] = Stage.READ
                    }
                }
            }
            obj.optJSONArray("entries")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val e = arr.optJSONObject(i) ?: continue
                    val id = e.optString("i", "")
                    val st = runCatching { Stage.valueOf(e.optString("s", "READ")) }.getOrDefault(Stage.READ)
                    val at = e.optLong("t", 0L)
                    if (id.isNotBlank() && at > 0L && nowMs - at < MAX_KEEP_MS) {
                        cooldowns[id] = CooldownEntry(st, at)
                        stages[id] = st
                    }
                }
            }
            obj.optJSONObject("mediaFps")?.let { mfp ->
                val keys = mfp.keys()
                while (keys.hasNext()) {
                    val fp = keys.next()
                    val at = mfp.optLong(fp, 0L)
                    if (fp.isNotBlank() && at > 0L && nowMs - at < DEFAULT_READ_COOLDOWN_MS) {
                        recentMediaFingerprints[fp] = at
                    }
                }
            }
            obj.optJSONObject("cursors")?.let { c ->
                val spaceMap = LinkedHashMap<Long, String>()
                c.optJSONObject("so")?.let { so ->
                    val keys = so.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val mid = k.toLongOrNull() ?: continue
                        val off = so.optString(k, "").trim()
                        if (mid > 0L && off.isNotBlank()) spaceMap[mid] = off
                    }
                }
                val topicMap = LinkedHashMap<Long, String>()
                c.optJSONObject("to")?.let { to ->
                    val keys = to.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val tid = k.toLongOrNull() ?: continue
                        val off = to.optString(k, "").trim()
                        if (tid > 0L && off.isNotBlank()) topicMap[tid] = off
                    }
                }
                persistedCursors = PersistedCursors(
                    featuredPage = c.optInt("f", 1).coerceAtLeast(1),
                    dailyPage = c.optInt("d", 1).coerceAtLeast(1),
                    dynamicsPage = c.optInt("dy", 1).coerceAtLeast(1),
                    topicRotationCursor = c.optInt("tr", 0).coerceAtLeast(0),
                    followingOffset = c.optString("fo", "").trim(),
                    spaceOffsets = spaceMap,
                    topicOffsets = topicMap,
                )
            }
        }
    }

    fun load(context: Context, ownerMid: Long) {
        clear()
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(key(ownerMid), null) ?: return
        deserializeFromJson(raw)
    }

    fun save(context: Context, ownerMid: Long) {
        val payload = serializeToJson()
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(key(ownerMid), payload)
            .apply()
    }

    companion object {
        private const val PREFS = "miku_post_read_cooldown_v1"
        const val DEFAULT_EXPOSED_COOLDOWN_MS = 12L * 60 * 60 * 1000
        const val DEFAULT_READ_COOLDOWN_MS = 5L * 24 * 60 * 60 * 1000
        const val DEFAULT_ENGAGED_COOLDOWN_MS = 14L * 24 * 60 * 60 * 1000
        const val DISLIKED_COOLDOWN_MS = 30L * 24 * 60 * 60 * 1000
        private const val MAX_KEEP_MS = 30L * 24 * 60 * 60 * 1000
        private const val MAX_ENTRIES = 1_000
        private const val MAX_MEDIA_FPS = 300
        private const val MAX_SPACE_OFFSETS = 40
        private const val MAX_TOPIC_OFFSETS = 24
        private fun key(ownerMid: Long) = "owner_$ownerMid"

        /**
         * Exact unit conversion helper: converts Algorithm Studio day settings cleanly to ms.
         * - `cooldownExposedDays == 0` -> 0ms (no brief-exposure suppression)
         * - `cooldownExposedDays >= 1` -> `cooldownExposedDays * 24h` (capped at 7 days for brief exposure)
         * - `cooldownReadDays` -> `cooldownReadDays * 24h`
         */
        fun exposedCooldownMsFromDays(days: Int): Long =
            if (days <= 0) 0L else days.coerceIn(1, 7).toLong() * 24L * 60L * 60L * 1000L

        fun readCooldownMsFromDays(days: Int): Long =
            if (days <= 0) 0L else days.coerceIn(1, 30).toLong() * 24L * 60L * 60L * 1000L

        fun engagedCooldownMsFromDays(readDays: Int): Long =
            if (readDays <= 0) 0L else (readDays.coerceIn(1, 30).toLong() * 2L).coerceAtMost(60L) * 24L * 60L * 60L * 1000L
    }
}
