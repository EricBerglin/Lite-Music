package com.bilipure.music.core.posts

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * In-memory, development-only diagnostics tracker for the 2nd-floor Social Posts recommendation system.
 * Contains ZERO sensitive user data and is only surfaced when `BuildConfig.DEBUG` is true.
 */
class PostFeedDiagnostics {

    data class ItemDiagnostics(
        val contentQuality: Double,
        val interest: Double,
        val engagement: Double,
        val freshness: Double,
        val creator: Double,
        val risk: Double,
        val totalScore: Double,
        val isExplore: Boolean,
        val reason: String,
        val penalties: List<String>,
    ) {
        fun formatSummary(): String = buildString {
            append("总分 %.2f".format(totalScore))
            append(" | 质 %.2f · 兴 %.2f · 互 %.2f · 新 %.2f · 创 %.2f · 险 %.2f".format(
                contentQuality, interest, engagement, freshness, creator, risk,
            ))
            if (isExplore) append(" | 探索槽")
            if (penalties.isNotEmpty()) append(" | 降权:${penalties.joinToString(",")}")
        }
    }

    private val firstPaintSamples = ArrayDeque<Long>()
    private val latencyLock = Any()
    private val itemDiagMap = ConcurrentHashMap<String, ItemDiagnostics>()

    private val appendAttempts = AtomicInteger(0)
    private val appendBufferHits = AtomicInteger(0)
    private val totalDedupDropped = AtomicInteger(0)
    private val totalLowQualityDropped = AtomicInteger(0)
    private val aiNetworkCalls = AtomicInteger(0)
    private val aiCacheHits = AtomicInteger(0)
    private val aiFallbacks = AtomicInteger(0)

    fun recordFirstPaintLatency(ms: Long) {
        if (ms < 0L) return
        synchronized(latencyLock) {
            firstPaintSamples.addLast(ms)
            while (firstPaintSamples.size > 40) firstPaintSamples.removeFirst()
        }
    }

    fun recordAppendOutcome(hitBuffer: Boolean) {
        appendAttempts.incrementAndGet()
        if (hitBuffer) appendBufferHits.incrementAndGet()
    }

    fun recordMix(mix: SocialPostMixer.MixResult) {
        totalDedupDropped.addAndGet(mix.dedupDroppedCount)
        totalLowQualityDropped.addAndGet(mix.lowQualityDroppedCount)
        if (itemDiagMap.size > 160) itemDiagMap.clear()
        mix.rankedById.forEach { (id, rp) ->
            itemDiagMap[id] = ItemDiagnostics(
                contentQuality = rp.quality.contentQuality,
                interest = rp.interestScore,
                engagement = rp.quality.engagement,
                freshness = rp.quality.freshness,
                creator = rp.creatorScore,
                risk = rp.quality.risk,
                totalScore = rp.score,
                isExplore = rp.explore,
                reason = rp.reason,
                penalties = rp.penalties,
            )
        }
    }

    fun recordAiCalibration(res: PostAiCalibrator.CalibrationResult) {
        if (res.usedNetwork) aiNetworkCalls.incrementAndGet()
        if (res.cacheHits > 0) aiCacheHits.addAndGet(res.cacheHits)
        if (res.fellBack) aiFallbacks.incrementAndGet()
    }

    fun itemDiagnostics(stableId: String): ItemDiagnostics? = itemDiagMap[stableId]

    fun firstPaintP50Ms(): Long = percentile(0.50)

    fun firstPaintP95Ms(): Long = percentile(0.95)

    fun bufferHitRatePercent(): Int {
        val total = appendAttempts.get()
        if (total <= 0) return 0
        return ((appendBufferHits.get() * 100.0) / total).toInt().coerceIn(0, 100)
    }

    fun formatDebugBar(networkCalls: Int, mergedCalls: Int, sourceCounts: Map<PostSource, Int>): String {
        val f = sourceCounts[PostSource.FEATURED] ?: 0
        val d = sourceCounts[PostSource.DAILY] ?: 0
        val dy = sourceCounts[PostSource.DYNAMICS] ?: 0
        val p50 = firstPaintP50Ms()
        val p95 = firstPaintP95Ms()
        return buildString {
            append("精选$f·日常$d·动态$dy")
            append(" | 请求$networkCalls(合$mergedCalls)")
            if (p50 > 0L) append(" | 首屏P50:${p50}ms/P95:${p95}ms")
            if (appendAttempts.get() > 0) append(" | 缓冲命中${bufferHitRatePercent()}%")
            append(" | 去重${totalDedupDropped.get()}")
            if (aiNetworkCalls.get() > 0) append(" | AI${aiNetworkCalls.get()}")
        }
    }

    fun clear() {
        synchronized(latencyLock) { firstPaintSamples.clear() }
        itemDiagMap.clear()
        appendAttempts.set(0)
        appendBufferHits.set(0)
        totalDedupDropped.set(0)
        totalLowQualityDropped.set(0)
        aiNetworkCalls.set(0)
        aiCacheHits.set(0)
        aiFallbacks.set(0)
    }

    private fun percentile(p: Double): Long {
        val sorted = synchronized(latencyLock) { firstPaintSamples.sorted() }
        if (sorted.isEmpty()) return 0L
        val idx = (kotlin.math.ceil(p * sorted.size).toInt() - 1).coerceIn(0, sorted.lastIndex)
        return sorted[idx]
    }
}
