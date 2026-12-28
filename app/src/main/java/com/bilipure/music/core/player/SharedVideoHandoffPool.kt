package com.bilipure.music.core.player

import androidx.media3.exoplayer.ExoPlayer
import com.bilipure.music.domain.model.BiliVideoPlayResult
import java.util.concurrent.ConcurrentHashMap

/**
 * Enables zero-latency seamless playback handoff from the video recommendation feed card
 * (`LittleTvFeedScreen`) directly into fullscreen `LittleTvPlayerScreen`:
 * - Transfers the already-buffered, already-playing `ExoPlayer` instance so clicking a previewing
 *   video continues playing from the exact frame & audio beat with 0ms reload.
 * - Caches resolved `BiliVideoPlayResult` streams (15 min TTL) so even non-previewing cards skip
 *   the stream-resolution network roundtrip.
 */
object SharedVideoHandoffPool {

    data class ActiveHandoff(
        val bvid: String,
        val player: ExoPlayer,
        val playResult: BiliVideoPlayResult?,
        val activeIndex: Int,
        val stagedAtMs: Long = System.currentTimeMillis(),
    )

    private const val STREAM_CACHE_TTL_MS = 15L * 60L * 1000L
    private const val STREAM_CACHE_MAX_ENTRIES = 40

    @Volatile
    private var pendingHandoff: ActiveHandoff? = null

    private val streamCache = ConcurrentHashMap<String, Pair<Long, BiliVideoPlayResult>>()

    fun putStreamCache(
        bvid: String,
        result: BiliVideoPlayResult,
        platform: String = "bilibili",
        cid: Long = result.cid,
        preferredQn: Int = 64,
        isLoggedIn: Boolean = false,
    ) {
        if (bvid.isBlank() || result.options.isEmpty()) return
        val fullKey = com.bilipure.music.core.recommendation.ContentIdentity.streamCacheKey(
            platform = platform,
            videoId = bvid,
            cid = cid,
            preferredQn = preferredQn,
            isLoggedIn = isLoggedIn,
        )
        if (streamCache.size >= STREAM_CACHE_MAX_ENTRIES) {
            val oldest = streamCache.entries.minByOrNull { it.value.first }?.key
            if (oldest != null) streamCache.remove(oldest)
        }
        val now = System.currentTimeMillis()
        streamCache[fullKey] = now to result
        // Also store under canonical platform:bvid for fast lookups when cid/qn wasn't known yet
        streamCache["${platform.lowercase()}:$bvid"] = now to result
    }

    fun getStreamCache(
        bvid: String,
        platform: String = if (bvid.startsWith("ac", ignoreCase = true)) "acfun" else "bilibili",
        cid: Long = 0L,
        preferredQn: Int = 0,
        isLoggedIn: Boolean = false,
    ): BiliVideoPlayResult? {
        if (bvid.isBlank()) return null
        val now = System.currentTimeMillis()
        val keys = buildList {
            if (cid > 0L && preferredQn > 0) {
                add(
                    com.bilipure.music.core.recommendation.ContentIdentity.streamCacheKey(
                        platform = platform,
                        videoId = bvid,
                        cid = cid,
                        preferredQn = preferredQn,
                        isLoggedIn = isLoggedIn,
                    ),
                )
            }
            add("${platform.lowercase()}:$bvid")
            add(bvid)
        }
        for (k in keys) {
            val entry = streamCache[k] ?: continue
            if (now - entry.first > STREAM_CACHE_TTL_MS) {
                streamCache.remove(k)
                continue
            }
            return entry.second
        }
        return null
    }

    fun invalidateStreamCache(bvid: String) {
        if (bvid.isBlank()) return
        streamCache.keys.filter { it == bvid || it.contains(":$bvid") }.forEach { streamCache.remove(it) }
    }

    /**
     * Stages a live `ExoPlayer` for immediate pickup by `LittleTvPlayerScreen`.
     * Safely releases any previously unconsumed handoff player to prevent leaks.
     */
    @Synchronized
    fun stageHandoff(
        bvid: String,
        player: ExoPlayer,
        playResult: BiliVideoPlayResult?,
        activeIndex: Int,
    ) {
        val stale = pendingHandoff
        if (stale != null && stale.player !== player) {
            runCatching {
                stale.player.stop()
                stale.player.release()
            }
        }
        pendingHandoff = ActiveHandoff(
            bvid = bvid,
            player = player,
            playResult = playResult,
            activeIndex = activeIndex,
        )
    }

    /**
     * Consumes the staged `ExoPlayer` if it matches [bvid].
     * If a different bvid was staged, releases the stale player so nothing ever leaks.
     */
    @Synchronized
    fun takeHandoff(bvid: String): ActiveHandoff? {
        val current = pendingHandoff ?: return null
        pendingHandoff = null
        if (current.bvid == bvid && System.currentTimeMillis() - current.stagedAtMs < 15_000L) {
            return current
        }
        runCatching {
            current.player.stop()
            current.player.release()
        }
        return null
    }
}
