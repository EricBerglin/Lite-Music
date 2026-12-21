package com.bilipure.music.core.live

import android.media.MediaCodecList
import java.util.concurrent.ConcurrentHashMap

/**
 * Intelligent Live Stream Line & Quality Selector:
 * - Ranks playback lines by protocol reliability (`HLS_FMP4` -> `HLS_TS` -> `HTTP_FLV`),
 *   codec compatibility (prefers AVC H.264 by default; allows HEVC only when device hardware-decodes it),
 *   non-MCDN official CDN priority, and per-host recent health/first-frame latency.
 * - Tracks per-host failures with bounded cooldown so broken CDN edges are skipped without infinite retries.
 * - Supports automatic quality step-down when in Auto mode, while strictly respecting manual user quality lock.
 */
class LiveStreamSelector(
    private val hevcHardwareSupportedProvider: () -> Boolean = { detectHardwareHevcSupport() },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private data class HostStats(
        var lastSuccessAtMs: Long = 0L,
        var lastFirstFrameMs: Long = Long.MAX_VALUE,
        var consecutiveFailures: Int = 0,
        var cooldownUntilMs: Long = 0L,
    )

    private val hostStats = ConcurrentHashMap<String, HostStats>()

    @Volatile
    private var cachedHevcSupport: Boolean? = null

    fun isHardwareHevcSupported(): Boolean {
        cachedHevcSupport?.let { return it }
        val detected = runCatching { hevcHardwareSupportedProvider() }.getOrDefault(false)
        cachedHevcSupport = detected
        return detected
    }

    /**
     * Orders candidate stream lines from best to fallback for the current device and network history.
     */
    fun rankLines(
        lines: List<LiveStreamLine>,
        preferHevc: Boolean = false,
    ): List<LiveStreamLine> {
        if (lines.isEmpty()) return emptyList()
        val now = clockMs()
        val canHevc = isHardwareHevcSupported()

        // Filter out HEVC lines if device cannot decode HEVC cleanly (unless only HEVC lines exist)
        val compatible = lines.filter { line ->
            val isHevc = line.codec.equals("hevc", ignoreCase = true) || line.codec.equals("h265", ignoreCase = true)
            !isHevc || canHevc
        }.ifEmpty { lines }

        return compatible.sortedWith(
            compareBy<LiveStreamLine> { line ->
                // 0 = healthy host, 1 = host in failure cooldown
                val st = hostStats[line.host]
                if (st != null && st.cooldownUntilMs > now) 1 else 0
            }.thenBy { line ->
                // Non-MCDN official CDN nodes first (MCDN P2P edges often stall or reject cross-ISP requests)
                if (line.isMcdn) 1 else 0
            }.thenBy { line ->
                // Protocol stability order: HLS fMP4 > HLS TS > HTTP-FLV
                when (line.protocol) {
                    LiveStreamProtocol.HLS_FMP4 -> 0
                    LiveStreamProtocol.HLS_TS -> 1
                    LiveStreamProtocol.HTTP_FLV -> 2
                }
            }.thenBy { line ->
                // Codec priority: AVC default for universal smooth decoding; HEVC if user/mode prefers & device supports
                val isHevc = line.codec.equals("hevc", ignoreCase = true) || line.codec.equals("h265", ignoreCase = true)
                when {
                    preferHevc && canHevc -> if (isHevc) 0 else 1
                    else -> if (!isHevc) 0 else 1
                }
            }.thenByDescending { line ->
                hostStats[line.host]?.lastSuccessAtMs ?: 0L
            }.thenBy { line ->
                hostStats[line.host]?.lastFirstFrameMs ?: Long.MAX_VALUE
            }
        )
    }

    fun recordLineSuccess(host: String, firstFrameMs: Long) {
        if (host.isBlank()) return
        val st = hostStats.computeIfAbsent(host) { HostStats() }
        st.lastSuccessAtMs = clockMs()
        st.lastFirstFrameMs = firstFrameMs.coerceAtLeast(1L)
        st.consecutiveFailures = 0
        st.cooldownUntilMs = 0L
    }

    fun recordLineFailure(host: String) {
        if (host.isBlank()) return
        val st = hostStats.computeIfAbsent(host) { HostStats() }
        st.consecutiveFailures += 1
        val backoffMs = (20_000L shl (st.consecutiveFailures - 1).coerceAtMost(3)).coerceAtMost(180_000L)
        st.cooldownUntilMs = clockMs() + backoffMs
    }

    /**
     * Picks the next lower authorized quality when Auto mode experiences repeated buffering/errors.
     * Returns null when already at the lowest available quality or when manual quality is locked.
     */
    fun selectLowerQuality(
        qualities: List<LivePlayQuality>,
        currentQn: Int,
        isManualLocked: Boolean,
    ): LivePlayQuality? {
        if (isManualLocked || qualities.size <= 1) return null
        val descending = qualities.sortedByDescending { it.qn }
        return descending.firstOrNull { it.qn < currentQn }
    }

    companion object {
        fun detectHardwareHevcSupport(): Boolean = runCatching {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            list.codecInfos.any { info ->
                !info.isEncoder &&
                    info.supportedTypes.any { it.equals("video/hevc", ignoreCase = true) } &&
                    !info.name.startsWith("OMX.google.", ignoreCase = true) &&
                    !info.name.startsWith("c2.android.", ignoreCase = true)
            }
        }.getOrDefault(false)
    }
}
