package com.bilipure.music.core.preload

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.bilipure.music.core.network.BiliApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.PriorityQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Runtime device & user-preference snapshot evaluated before dispatching background preloads.
 */
data class PreloadEnvironment(
    val smartPreloadEnabled: Boolean = true,
    val backgroundPreloadEnabled: Boolean = true,
    val wifiOnlyForBackground: Boolean = true,
    val pauseOnLowBattery: Boolean = true,
    val isOnline: Boolean = true,
    val isUnmeteredNetwork: Boolean = true,
    val isLowBattery: Boolean = false,
    val isThermalThrottled: Boolean = false,
    val isRiskCooldownActive: Boolean = false,
    val riskCooldownRemainingMs: Long = 0L,
)

/**
 * Abstraction for reading live environment state (Android sensors in production; deterministic fake in tests).
 */
fun interface PreloadEnvironmentProvider {
    fun current(): PreloadEnvironment
}

class AndroidPreloadEnvironmentProvider(
    private val context: Context,
    private val smartPreloadEnabled: () -> Boolean,
    private val backgroundPreloadEnabled: () -> Boolean,
    private val wifiOnlyForBackground: () -> Boolean,
    private val pauseOnLowBattery: () -> Boolean,
    private val isOnline: () -> Boolean,
    private val isUnmetered: () -> Boolean,
    private val isRiskCooldown: () -> Boolean,
    private val riskCooldownRemainingMs: () -> Long,
) : PreloadEnvironmentProvider {
    private val powerManager = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager

    override fun current(): PreloadEnvironment {
        val lowBattery = runCatching {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 100
            !charging && (pct <= 15 || powerManager?.isPowerSaveMode == true)
        }.getOrDefault(false)

        val thermalThrottled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                (powerManager?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE) >=
                    PowerManager.THERMAL_STATUS_MODERATE
            }.getOrDefault(false)
        } else {
            false
        }

        return PreloadEnvironment(
            smartPreloadEnabled = smartPreloadEnabled(),
            backgroundPreloadEnabled = backgroundPreloadEnabled(),
            wifiOnlyForBackground = wifiOnlyForBackground(),
            pauseOnLowBattery = pauseOnLowBattery(),
            isOnline = isOnline(),
            isUnmeteredNetwork = isUnmetered(),
            isLowBattery = lowBattery,
            isThermalThrottled = thermalThrottled,
            isRiskCooldownActive = isRiskCooldown(),
            riskCooldownRemainingMs = riskCooldownRemainingMs(),
        )
    }
}

/**
 * Global priority scheduler coordinating ALL recommendation & reserve refill traffic:
 * - P0 (audio/video playback startup/buffering/seeking) immediately preempts/pauses P2..P5 background refills
 * - P1 (foreground user refresh/search/load-more) preempts P2..P5 and coalesces duplicate requests per pool
 * - Strictly at most ONE background refill task (P2..P5) runs at any moment
 * - Enforces exponential backoff per pool on transient errors, and stops immediately on 412/429/-352/-799
 * - Never treats network errors or rate-limiting as content exhaustion.
 */
class PreloadScheduler(
    private val envProvider: PreloadEnvironmentProvider,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val onRateLimitDetected: (Long) -> Unit = {},
) {
    private data class QueuedTask(
        val key: String,
        val priority: PreloadPriority,
        val isBackgroundWork: Boolean,
        val enqueuedSeq: Long,
        val block: suspend () -> Unit,
    ) : Comparable<QueuedTask> {
        override fun compareTo(other: QueuedTask): Int {
            val byPrio = this.priority.level.compareTo(other.priority.level)
            return if (byPrio != 0) byPrio else this.enqueuedSeq.compareTo(other.enqueuedSeq)
        }
    }

    private data class BackoffState(
        val failureCount: Int = 0,
        val nextAllowedMs: Long = 0L,
    )

    private val queueLock = Any()
    private val pendingQueue = PriorityQueue<QueuedTask>()
    private val pendingByKey = HashMap<String, QueuedTask>()
    private val seqCounter = AtomicLong(0L)
    private val backoffs = ConcurrentHashMap<String, BackoffState>()

    private val backgroundRunMutex = Mutex()
    private val audioPlaybackBusy = AtomicBoolean(false)
    private val videoPlaybackBusy = AtomicBoolean(false)
    private val foregroundRefreshCount = AtomicInteger(0)

    @Volatile
    private var activeBgJob: Job? = null

    @Volatile
    private var activeBgKey: String? = null

    @Volatile
    private var pumpJob: Job? = null

    @Volatile
    private var lastBgFinishMs: Long = 0L

    fun isPlaybackBusy(): Boolean = audioPlaybackBusy.get() || videoPlaybackBusy.get()

    fun isBackgroundAllowedNow(isBackgroundWork: Boolean): Boolean {
        val env = envProvider.current()
        if (!env.smartPreloadEnabled) return false
        if (isBackgroundWork && !env.backgroundPreloadEnabled) return false
        if (!env.isOnline) return false
        if (env.isRiskCooldownActive) return false
        if (env.isThermalThrottled) return false
        if (env.pauseOnLowBattery && env.isLowBattery) return false
        if (isBackgroundWork && env.wifiOnlyForBackground && !env.isUnmeteredNetwork) return false
        if (isPlaybackBusy() || foregroundRefreshCount.get() > 0) return false
        return true
    }

    /**
     * P0 signal: audio or video playback is starting, buffering, or seeking -> immediately pause background refills.
     */
    fun setAudioPlaybackBusy(busy: Boolean) {
        val prev = audioPlaybackBusy.getAndSet(busy)
        if (busy) {
            preemptActiveBackground("audio_playback_p0")
        } else if (prev) {
            triggerPump()
        }
    }

    fun setVideoPlaybackBusy(busy: Boolean) {
        val prev = videoPlaybackBusy.getAndSet(busy)
        if (busy) {
            preemptActiveBackground("video_playback_p0")
        } else if (prev) {
            triggerPump()
        }
    }

    /**
     * Wraps a P1 foreground user refresh so active P2..P5 background work yields immediately
     * and resumes once the foreground refresh finishes.
     */
    suspend fun <T> runForegroundPriority(block: suspend () -> T): T {
        foregroundRefreshCount.incrementAndGet()
        preemptActiveBackground("foreground_p1")
        return try {
            block()
        } finally {
            if (foregroundRefreshCount.decrementAndGet() <= 0) {
                foregroundRefreshCount.set(0)
                triggerPump()
            }
        }
    }

    /**
     * Enqueues a background refill task (P2..P5) with coalescing by [poolKey].
     * If the same key is already queued at lower priority, upgrades its priority instead of duplicating!
     */
    fun enqueueBackgroundRefill(
        poolKey: String,
        priority: PreloadPriority,
        isBackgroundWork: Boolean = false,
        block: suspend () -> Unit,
    ): Boolean {
        if (!isBackgroundAllowedNow(isBackgroundWork)) return false
        if (isPoolInBackoff(poolKey)) return false

        synchronized(queueLock) {
            if (activeBgKey == poolKey && activeBgJob?.isActive == true) {
                return false // Already executing this exact partition
            }
            val existing = pendingByKey[poolKey]
            if (existing != null) {
                if (priority.level < existing.priority.level) {
                    pendingQueue.remove(existing)
                    val upgraded = existing.copy(priority = priority, block = block)
                    pendingByKey[poolKey] = upgraded
                    pendingQueue.add(upgraded)
                }
                return false
            }
            val task = QueuedTask(
                key = poolKey,
                priority = priority,
                isBackgroundWork = isBackgroundWork,
                enqueuedSeq = seqCounter.incrementAndGet(),
                block = block,
            )
            pendingByKey[poolKey] = task
            pendingQueue.add(task)
        }
        triggerPump()
        return true
    }

    /**
     * Runs a single bounded background refill task synchronously on the caller coroutine
     * (used by WorkManager so `doWork()` awaits completion while still respecting the single-concurrency mutex).
     */
    suspend fun runSingleBackgroundBlocking(
        poolKey: String,
        isBackgroundWork: Boolean = true,
        block: suspend () -> Unit,
    ): Boolean {
        if (!isBackgroundAllowedNow(isBackgroundWork)) return false
        if (isPoolInBackoff(poolKey)) return false
        return backgroundRunMutex.withLock {
            if (!isBackgroundAllowedNow(isBackgroundWork)) return@withLock false
            executeGuarded(poolKey, block)
        }
    }

    fun cancelAllBackground(reason: String = "disabled") {
        synchronized(queueLock) {
            pendingQueue.clear()
            pendingByKey.clear()
        }
        preemptActiveBackground(reason)
    }

    fun clearBackoffs() {
        backoffs.clear()
    }

    fun isPoolInBackoff(poolKey: String): Boolean {
        val state = backoffs[poolKey] ?: return false
        return clockMs() < state.nextAllowedMs
    }

    fun pendingCount(): Int = synchronized(queueLock) { pendingQueue.size }

    fun activeBackgroundPoolKey(): String? = activeBgKey

    private fun preemptActiveBackground(reason: String) {
        val job = activeBgJob
        if (job != null && job.isActive) {
            job.cancel(CancellationException("Preempted by $reason"))
        }
    }

    private fun triggerPump() {
        val cur = pumpJob
        if (cur != null && cur.isActive) return
        pumpJob = scope.launch {
            while (true) {
                val next = synchronized(queueLock) {
                    val polled = pendingQueue.poll()
                    if (polled != null) pendingByKey.remove(polled.key)
                    polled
                } ?: break

                if (!isBackgroundAllowedNow(next.isBackgroundWork)) {
                    // Drop work when disabled or playback busy; it will be re-evaluated when idle
                    continue
                }
                if (isPoolInBackoff(next.key)) continue

                // Enforce pacing gap between background refill tasks
                val sinceLast = clockMs() - lastBgFinishMs
                if (lastBgFinishMs > 0L && sinceLast in 0L until ContentReserveConfig.BG_REQUEST_GAP_MS) {
                    delay(ContentReserveConfig.BG_REQUEST_GAP_MS - sinceLast)
                }
                if (!isBackgroundAllowedNow(next.isBackgroundWork)) continue

                backgroundRunMutex.withLock {
                    if (!isBackgroundAllowedNow(next.isBackgroundWork)) return@withLock
                    val child = scope.launch {
                        executeGuarded(next.key, next.block)
                    }
                    activeBgKey = next.key
                    activeBgJob = child
                    try {
                        child.join()
                    } finally {
                        if (activeBgJob === child) {
                            activeBgJob = null
                            activeBgKey = null
                        }
                        lastBgFinishMs = clockMs()
                    }
                }
            }
        }
    }

    private suspend fun executeGuarded(poolKey: String, block: suspend () -> Unit): Boolean {
        return try {
            block()
            backoffs.remove(poolKey)
            true
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Throwable) {
            val rateLimited = isRateLimitError(err)
            if (rateLimited) {
                onRateLimitDetected(3L * 60_000L)
                recordFailureBackoff(poolKey, minDelayMs = 3L * 60_000L)
                // Stop remaining queued background tasks on rate limit!
                synchronized(queueLock) {
                    pendingQueue.clear()
                    pendingByKey.clear()
                }
            } else {
                recordFailureBackoff(poolKey, minDelayMs = 30_000L)
            }
            false
        }
    }

    private fun recordFailureBackoff(poolKey: String, minDelayMs: Long) {
        val prev = backoffs[poolKey]
        val nextCount = ((prev?.failureCount ?: 0) + 1).coerceAtMost(6)
        // Exponential backoff: 30s -> 2m -> 8m -> 30m cap
        val expMs = (minDelayMs * (1L shl ((nextCount - 1) * 2).coerceAtMost(6))).coerceAtMost(30L * 60_000L)
        backoffs[poolKey] = BackoffState(
            failureCount = nextCount,
            nextAllowedMs = clockMs() + expMs,
        )
    }

    companion object {
        fun isRateLimitError(err: Throwable?): Boolean {
            if (err == null) return false
            if (err is BiliApiException) {
                return err.code in setOf(-412, 412, -429, 429, -352, -799)
            }
            val msg = err.message.orEmpty()
            return msg.contains("412") || msg.contains("429") || msg.contains("-352") ||
                msg.contains("-799") || msg.contains("风控") || msg.contains("too many", ignoreCase = true)
        }
    }
}
