package com.bilipure.music.core.recommendation

import kotlin.math.max
import kotlin.math.min

/**
 * Accurate monotonic watch-time & deduplicated content-coverage tracker.
 *
 * Fixes the P0 bug where `ExoPlayer.currentPosition` was treated as watch time
 * (causing seek-to-end / resume-from-middle / paused sessions to falsely trigger 90% completion).
 *
 * Excludes: buffering, pause, background/invisible state, seeking jumps, and preloading.
 * Correctly handles playback speed, scrubbing, resumes, and genuine replays.
 */
class WatchTimeAccumulator(
    private val monotonicClockMs: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    data class WatchSnapshot(
        val contentKey: String,
        val durationMs: Long,
        val effectiveWatchMs: Long,
        val uniqueCoveredMs: Long,
        val coverageRatio: Float,
        val replayCount: Int,
        val isAutoPreview: Boolean,
        val firstFrameRendered: Boolean,
    )

    private var activeKey: String = ""
    private var durationMs: Long = 0L
    private var isAutoPreview: Boolean = false
    private var firstFrameRendered: Boolean = false

    private var isPlayingNow: Boolean = false
    private var isBufferingNow: Boolean = false
    private var isVisibleNow: Boolean = true
    private var isSeekingNow: Boolean = false
    private var playbackSpeed: Float = 1.0f

    private var lastTickClockMs: Long = 0L
    private var lastMediaPosMs: Long = 0L
    private var effectiveWatchMs: Long = 0L
    private var replayCount: Int = 0

    // Deduplicated 1-second buckets of actually-watched media timeline (capped at 14,400s = 4h)
    private val coveredSeconds = HashSet<Int>()

    fun startSession(
        contentKey: String,
        durationMs: Long,
        initialMediaPosMs: Long = 0L,
        isAutoPreview: Boolean = false,
    ) {
        activeKey = contentKey
        this.durationMs = durationMs.coerceAtLeast(0L)
        this.isAutoPreview = isAutoPreview
        this.firstFrameRendered = false
        this.isPlayingNow = false
        this.isBufferingNow = false
        this.isVisibleNow = true
        this.isSeekingNow = false
        this.playbackSpeed = 1.0f
        this.lastTickClockMs = monotonicClockMs()
        this.lastMediaPosMs = initialMediaPosMs.coerceAtLeast(0L)
        this.effectiveWatchMs = 0L
        this.replayCount = 0
        this.coveredSeconds.clear()
    }

    fun updateDuration(durationMs: Long) {
        if (durationMs > 0L) this.durationMs = durationMs
    }

    fun onFirstFrameRendered() {
        firstFrameRendered = true
        lastTickClockMs = monotonicClockMs()
    }

    fun onPlaybackState(
        isPlaying: Boolean,
        isBuffering: Boolean,
        mediaPosMs: Long,
        speed: Float = 1.0f,
    ) {
        accumulateStep(mediaPosMs)
        isPlayingNow = isPlaying
        isBufferingNow = isBuffering
        playbackSpeed = speed.coerceIn(0.25f, 4.0f)
        lastMediaPosMs = mediaPosMs.coerceAtLeast(0L)
        lastTickClockMs = monotonicClockMs()
    }

    fun onVisibilityChanged(visible: Boolean, mediaPosMs: Long) {
        accumulateStep(mediaPosMs)
        isVisibleNow = visible
        lastMediaPosMs = mediaPosMs.coerceAtLeast(0L)
        lastTickClockMs = monotonicClockMs()
    }

    fun onSeekStart(mediaPosMs: Long) {
        accumulateStep(mediaPosMs)
        isSeekingNow = true
        lastTickClockMs = monotonicClockMs()
    }

    fun onSeekEnd(newMediaPosMs: Long) {
        isSeekingNow = false
        val safeNew = newMediaPosMs.coerceAtLeast(0L)
        // Genuine replay detection: user seeks back near start after covering >= 70%
        if (durationMs > 10_000L && safeNew <= 3_000L && currentCoverageRatio() >= 0.70f) {
            replayCount++
        }
        lastMediaPosMs = safeNew
        lastTickClockMs = monotonicClockMs()
    }

    fun onMediaEnded() {
        if (durationMs > 0L) {
            accumulateStep(durationMs)
        }
        isPlayingNow = false
        lastTickClockMs = monotonicClockMs()
    }

    /** Periodic heartbeat while playing (e.g. every 350ms~1000ms) to record timeline coverage accurately. */
    fun onHeartbeat(mediaPosMs: Long) {
        accumulateStep(mediaPosMs)
    }

    fun snapshot(currentMediaPosMs: Long = lastMediaPosMs): WatchSnapshot {
        accumulateStep(currentMediaPosMs)
        val uniqueMs = (coveredSeconds.size * 1_000L).let {
            if (durationMs > 0L) min(it, durationMs) else it
        }
        return WatchSnapshot(
            contentKey = activeKey,
            durationMs = durationMs,
            effectiveWatchMs = effectiveWatchMs,
            uniqueCoveredMs = uniqueMs,
            coverageRatio = currentCoverageRatio(),
            replayCount = replayCount,
            isAutoPreview = isAutoPreview,
            firstFrameRendered = firstFrameRendered,
        )
    }

    private fun currentCoverageRatio(): Float {
        if (durationMs <= 0L) return 0f
        val totalBuckets = max(1, ((durationMs + 999L) / 1_000L).toInt())
        return (coveredSeconds.size.toFloat() / totalBuckets.toFloat()).coerceIn(0f, 1f)
    }

    private fun accumulateStep(currentMediaPosMs: Long) {
        val now = monotonicClockMs()
        val wallDelta = (now - lastTickClockMs).coerceAtLeast(0L)
        lastTickClockMs = now

        val safePos = currentMediaPosMs.coerceAtLeast(0L)
        val canCount = activeKey.isNotBlank() &&
            isPlayingNow &&
            !isBufferingNow &&
            isVisibleNow &&
            !isSeekingNow

        if (!canCount || wallDelta <= 0L) {
            lastMediaPosMs = safePos
            return
        }

        // Guard against clock/scheduler hiccups (cap single step to 5s)
        val cappedWallMs = min(wallDelta, 5_000L)
        val expectedMaxMediaAdvance = (cappedWallMs * playbackSpeed * 1.6f).toLong() + 1_200L
        val mediaDelta = safePos - lastMediaPosMs

        if (mediaDelta in 0L..expectedMaxMediaAdvance) {
            // Normal continuous playback
            effectiveWatchMs += cappedWallMs
            val startSec = (lastMediaPosMs / 1_000L).toInt().coerceIn(0, 14_400)
            val endSec = (safePos / 1_000L).toInt().coerceIn(startSec, 14_400)
            for (s in startSec..endSec) {
                coveredSeconds.add(s)
            }
        } else if (mediaDelta < 0L && durationMs > 5_000L && lastMediaPosMs >= durationMs - 3_000L && safePos <= 2_500L) {
            // Looped back to start naturally (e.g. Repeat Mode One)
            replayCount++
            effectiveWatchMs += cappedWallMs
        }
        // Else: large forward/backward seek jump -> do NOT credit skipped timeline!
        lastMediaPosMs = safePos
    }
}
