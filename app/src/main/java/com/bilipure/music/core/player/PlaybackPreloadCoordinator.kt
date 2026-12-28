package com.bilipure.music.core.player

import android.net.Uri
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Unified Playback, Adaptive Buffer, CDN Health & Preload Resource Coordinator:
 * - P0: Currently playing / starting / seeking video (immediately pauses P1..P4 preloading)
 * - Adaptive buffer profiles based on observed TTFF, rebuffer count & throughput
 * - Runtime CDN host health tracking (latency + failure rate) combined with domain tier
 * - Playback & preload diagnostics for the developer telemetry panel.
 */
object PlaybackPreloadCoordinator {

    enum class NetworkTier(
        val label: String,
        val bufferForPlaybackMs: Int,
        val bufferForPlaybackAfterRebufferMs: Int,
        val minBufferMs: Int,
        val maxBufferMs: Int,
        val preloadTargetMs: Int,
    ) {
        HIGH_QUALITY(
            label = "高速网络",
            bufferForPlaybackMs = 500,
            bufferForPlaybackAfterRebufferMs = 1_200,
            minBufferMs = 10_000,
            maxBufferMs = 30_000,
            preloadTargetMs = 6_000,
        ),
        NORMAL(
            label = "普通网络",
            bufferForPlaybackMs = 900,
            bufferForPlaybackAfterRebufferMs = 1_800,
            minBufferMs = 12_000,
            maxBufferMs = 35_000,
            preloadTargetMs = 4_000,
        ),
        WEAK(
            label = "弱网保护",
            bufferForPlaybackMs = 1_500,
            bufferForPlaybackAfterRebufferMs = 3_000,
            minBufferMs = 15_000,
            maxBufferMs = 40_000,
            preloadTargetMs = 2_000,
        ),
    }

    data class HostHealth(
        val successCount: Int = 0,
        val failureCount: Int = 0,
        val avgTtffMs: Long = 0L,
        val lastUpdatedMs: Long = 0L,
    ) {
        fun healthPenalty(): Int {
            val total = successCount + failureCount
            if (total == 0) return 0
            val failRate = failureCount.toDouble() / total.toDouble()
            val failPenalty = (failRate * 60.0).toInt()
            val latencyPenalty = when {
                avgTtffMs > 3_000L -> 25
                avgTtffMs > 1_500L -> 12
                else -> 0
            }
            return failPenalty + latencyPenalty
        }
    }

    data class PlaybackDiagnosticsSnapshot(
        val networkTier: NetworkTier,
        val activePlayerCount: Int,
        val preloadHits: Int,
        val preloadAttempts: Int,
        val rebufferCount: Int,
        val avgTtffMs: Long,
        val p0Active: Boolean,
        val trackedHosts: Int,
    )

    private val p0PlaybackBusy = AtomicBoolean(false)
    private val fastScrolling = AtomicBoolean(false)
    private val activePlayerCount = AtomicInteger(0)
    private val preloadHits = AtomicInteger(0)
    private val preloadAttempts = AtomicInteger(0)
    private val rebufferCount = AtomicInteger(0)
    private val ttffTotalMs = AtomicLong(0L)
    private val ttffSamples = AtomicInteger(0)

    private val hostHealthMap = ConcurrentHashMap<String, HostHealth>()

    @Volatile
    private var currentTier: NetworkTier = NetworkTier.HIGH_QUALITY

    fun setP0PlaybackBusy(busy: Boolean) {
        p0PlaybackBusy.set(busy)
    }

    fun setFastScrolling(scrolling: Boolean) {
        fastScrolling.set(scrolling)
    }

    fun isPreloadAllowedNow(): Boolean = !p0PlaybackBusy.get() && !fastScrolling.get()

    fun currentNetworkTier(): NetworkTier = currentTier

    fun onPlayerCreated() {
        activePlayerCount.incrementAndGet()
    }

    fun onPlayerReleased() {
        activePlayerCount.updateAndGet { (it - 1).coerceAtLeast(0) }
    }

    fun recordPreloadAttempt() {
        preloadAttempts.incrementAndGet()
    }

    fun recordPreloadHit() {
        preloadHits.incrementAndGet()
    }

    fun recordRebuffer(hostUrl: String? = null) {
        val count = rebufferCount.incrementAndGet()
        if (!hostUrl.isNullOrBlank()) {
            recordHostOutcome(hostUrl, success = false, ttffMs = 0L)
        }
        // Step down network tier when rebuffering happens repeatedly
        if (count >= 3) {
            currentTier = NetworkTier.WEAK
        } else if (currentTier == NetworkTier.HIGH_QUALITY) {
            currentTier = NetworkTier.NORMAL
        }
    }

    fun recordFirstFrame(ttffMs: Long, hostUrl: String? = null) {
        if (ttffMs in 1L..30_000L) {
            ttffTotalMs.addAndGet(ttffMs)
            ttffSamples.incrementAndGet()
            if (!hostUrl.isNullOrBlank()) {
                recordHostOutcome(hostUrl, success = true, ttffMs = ttffMs)
            }
            currentTier = when {
                ttffMs <= 700L -> NetworkTier.HIGH_QUALITY
                ttffMs <= 1_800L -> NetworkTier.NORMAL
                else -> NetworkTier.WEAK
            }
        }
    }

    fun recordHostOutcome(url: String, success: Boolean, ttffMs: Long = 0L) {
        val host = extractHost(url) ?: return
        val now = System.currentTimeMillis()
        hostHealthMap.compute(host) { _, prev ->
            val p = prev ?: HostHealth()
            val nextSucc = p.successCount + if (success) 1 else 0
            val nextFail = p.failureCount + if (success) 0 else 1
            val nextAvg = if (ttffMs > 0L) {
                if (p.avgTtffMs <= 0L) ttffMs else (p.avgTtffMs * 7 + ttffMs * 3) / 10
            } else p.avgTtffMs
            HostHealth(nextSucc, nextFail, nextAvg, now)
        }
    }

    /** Ranks candidate CDN URLs by combining static domain tier + real-time observed host health. */
    fun rankUrlsByHealth(urls: List<String>, staticTier: (String) -> Int): List<String> {
        if (urls.size <= 1) return urls
        return urls.sortedBy { url ->
            val base = staticTier(url) * 100
            val host = extractHost(url)
            val penalty = if (host != null) hostHealthMap[host]?.healthPenalty() ?: 0 else 0
            base + penalty
        }
    }

    fun snapshot(): PlaybackDiagnosticsSnapshot {
        val samples = ttffSamples.get()
        val avgTtff = if (samples > 0) ttffTotalMs.get() / samples else 0L
        return PlaybackDiagnosticsSnapshot(
            networkTier = currentTier,
            activePlayerCount = activePlayerCount.get(),
            preloadHits = preloadHits.get(),
            preloadAttempts = preloadAttempts.get(),
            rebufferCount = rebufferCount.get(),
            avgTtffMs = avgTtff,
            p0Active = p0PlaybackBusy.get(),
            trackedHosts = hostHealthMap.size,
        )
    }

    private fun extractHost(url: String): String? = runCatching {
        Uri.parse(url).host?.lowercase()?.takeIf { it.isNotBlank() }
    }.getOrNull()
}
