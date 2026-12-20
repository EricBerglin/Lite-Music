package com.bilipure.music.core.video

import com.bilipure.music.domain.model.BiliDanmakuItem
import java.util.Locale

/**
 * Pure-Kotlin Danmaku pre-processor & load-shedder for high-FPS video playback:
 * 1. Merges identical burst texts within a sliding 2.5s window ("哈哈哈" x 8 -> "哈哈哈 ×8")
 * 2. Enforces per-second density ceiling under extreme bullet-curtain load so 90/120Hz rendering never stutters
 * 3. Keeps exact chronological order synced to ExoPlayer's video clock.
 */
object DanmakuProcessor {

    const val DUPLICATE_MERGE_WINDOW_MS = 2_500L
    const val DEFAULT_MAX_PER_SECOND = 28

    fun optimize(
        raw: List<BiliDanmakuItem>,
        mergeWindowMs: Long = DUPLICATE_MERGE_WINDOW_MS,
        maxPerSecond: Int = DEFAULT_MAX_PER_SECOND,
    ): List<BiliDanmakuItem> {
        if (raw.size <= 1) return raw
        val sorted = raw.filter { it.text.isNotBlank() && it.timeMs >= 0L }.sortedBy { it.timeMs }
        if (sorted.isEmpty()) return emptyList()

        // 1. Merge duplicate texts occurring within [mergeWindowMs]
        data class MergedBucket(
            val base: BiliDanmakuItem,
            var count: Int = 1,
            var lastTimeMs: Long = base.timeMs,
        )

        val merged = ArrayList<BiliDanmakuItem>(sorted.size)
        val activeByKey = LinkedHashMap<String, MergedBucket>()

        fun flushExpired(currentMs: Long) {
            val iter = activeByKey.entries.iterator()
            while (iter.hasNext()) {
                val entry = iter.next()
                if (currentMs - entry.value.base.timeMs > mergeWindowMs) {
                    val b = entry.value
                    merged += if (b.count > 1) {
                        b.base.copy(text = "${b.base.text} ×${b.count}")
                    } else {
                        b.base
                    }
                    iter.remove()
                }
            }
        }

        for (item in sorted) {
            flushExpired(item.timeMs)
            val normKey = "${item.mode}|${normalizeText(item.text)}"
            val existing = activeByKey[normKey]
            if (existing != null && (item.timeMs - existing.base.timeMs) <= mergeWindowMs) {
                existing.count++
                existing.lastTimeMs = item.timeMs
            } else {
                if (existing != null) {
                    merged += if (existing.count > 1) {
                        existing.base.copy(text = "${existing.base.text} ×${existing.count}")
                    } else {
                        existing.base
                    }
                }
                activeByKey[normKey] = MergedBucket(item)
            }
        }
        // Flush remaining buckets
        for (b in activeByKey.values) {
            merged += if (b.count > 1) {
                b.base.copy(text = "${b.base.text} ×${b.count}")
            } else {
                b.base
            }
        }

        merged.sortBy { it.timeMs }

        // 2. Per-second adaptive density shedding (preserves top/bottom/merged highlights first)
        if (maxPerSecond <= 0 || merged.size <= maxPerSecond) return merged
        val out = ArrayList<BiliDanmakuItem>(merged.size)
        var curSec = -1L
        val secBuf = ArrayList<BiliDanmakuItem>(32)

        fun flushSecond() {
            if (secBuf.isEmpty()) return
            if (secBuf.size <= maxPerSecond) {
                out.addAll(secBuf)
            } else {
                // Prioritize merged popular comments (containing ×) and non-trivial comments
                val prioritized = secBuf.sortedByDescending { item ->
                    (if (item.text.contains(" ×")) 100 else 0) +
                        (if (item.mode == 4 || item.mode == 5) 20 else 0) +
                        item.text.length.coerceAtMost(24)
                }.take(maxPerSecond).sortedBy { it.timeMs }
                out.addAll(prioritized)
            }
            secBuf.clear()
        }

        for (item in merged) {
            val sec = item.timeMs / 1_000L
            if (sec != curSec) {
                flushSecond()
                curSec = sec
            }
            secBuf += item
        }
        flushSecond()
        return out
    }

    private fun normalizeText(text: String): String =
        text.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("""\s+"""), " ")
}

/**
 * Lightweight in-memory video playback position memory (up to 120 recent videos)
 * so returning to a video resumes smoothly right where the user left off.
 */
object VideoPlaybackPositionStore {
    private const val MAX_ENTRIES = 120
    private val map = LinkedHashMap<String, Long>(64, 0.75f, true)

    @Synchronized
    fun save(bvid: String, cid: Long, positionMs: Long, durationMs: Long) {
        if (bvid.isBlank()) return
        val key = if (cid > 0L) "${bvid}_$cid" else bvid
        // Clear when near beginning (<5s) or nearly finished (>=95%)
        if (positionMs < 5_000L || (durationMs > 10_000L && positionMs >= (durationMs * 0.95).toLong())) {
            map.remove(key)
            return
        }
        map[key] = positionMs
        while (map.size > MAX_ENTRIES) {
            val oldest = map.keys.firstOrNull() ?: break
            map.remove(oldest)
        }
    }

    @Synchronized
    fun get(bvid: String, cid: Long): Long {
        if (bvid.isBlank()) return 0L
        val key = if (cid > 0L) "${bvid}_$cid" else bvid
        return map[key] ?: map[bvid] ?: 0L
    }
}
