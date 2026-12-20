package com.bilipure.music.core.preload

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.bilipure.music.BiliPureApp
import java.util.concurrent.TimeUnit

/**
 * Android 15 / HyperOS compliant WorkManager worker for silent background content replenishment:
 * - Zero foreground service, zero permanent wakelock, zero force-stop bypass
 * - Strictly honors user preferences (Smart Preload, Background Periodic, Wi-Fi/Unmetered, Low-Battery pause)
 * - Strictly disables paid AI calls during background runs
 * - Bounded low-budget refill (max 3 pools per wakeup) with graceful retry/success.
 */
class ReservePreloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? BiliPureApp ?: return Result.success()
        val prefs = app.preferences
        if (!prefs.smartPreloadEnabled.value || !prefs.backgroundPreloadEnabled.value) {
            return Result.success()
        }
        if (app.httpClient.isInRiskCooldown()) {
            return Result.success()
        }
        return runCatching {
            app.recommendationEngine.ensureInitialized(prefs.getSeenArticleIds())
            app.httpClient.bootstrapDevice(forceRefresh = false)
            app.contentReserveManager.runBackgroundWorkerCycle(
                favoritesProvider = { app.libraryRepository.favorites.value },
            )
            Result.success()
        }.getOrElse {
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }
}

/**
 * Coordinates unique WorkManager periodic & delayed background replenishment requests.
 * Registered at Application startup and on preference changes (NEVER in Activity.onDestroy!).
 */
interface BackgroundWorkController {
    fun syncPeriodicSchedule(
        smartPreloadEnabled: Boolean,
        backgroundPreloadEnabled: Boolean,
        wifiOnly: Boolean,
        pauseOnLowBattery: Boolean,
        intervalHours: Int,
    )

    fun scheduleDelayedBackgroundCheck(
        smartPreloadEnabled: Boolean,
        backgroundPreloadEnabled: Boolean,
        wifiOnly: Boolean,
        pauseOnLowBattery: Boolean,
        hasLowInventory: Boolean,
    )

    fun cancelAll()
}

class ReserveWorkScheduler(private val context: Context) : BackgroundWorkController {

    private fun buildConstraints(wifiOnly: Boolean, pauseOnLowBattery: Boolean): Constraints {
        return Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(pauseOnLowBattery)
            .build()
    }

    override fun syncPeriodicSchedule(
        smartPreloadEnabled: Boolean,
        backgroundPreloadEnabled: Boolean,
        wifiOnly: Boolean,
        pauseOnLowBattery: Boolean,
        intervalHours: Int,
    ) {
        val wm = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        if (!smartPreloadEnabled || !backgroundPreloadEnabled) {
            wm.cancelUniqueWork(UNIQUE_PERIODIC_WORK_NAME)
            wm.cancelUniqueWork(UNIQUE_DELAYED_WORK_NAME)
            return
        }
        val hours = intervalHours.coerceIn(1, 8).toLong()
        val flexMinutes = (hours * 15L).coerceIn(15L, 60L)
        val request = PeriodicWorkRequestBuilder<ReservePreloadWorker>(
            repeatInterval = hours,
            repeatIntervalTimeUnit = TimeUnit.HOURS,
            flexTimeInterval = flexMinutes,
            flexTimeIntervalUnit = TimeUnit.MINUTES,
        )
            .setConstraints(buildConstraints(wifiOnly, pauseOnLowBattery))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15L, TimeUnit.MINUTES)
            .addTag(WORK_TAG)
            .build()

        wm.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    override fun scheduleDelayedBackgroundCheck(
        smartPreloadEnabled: Boolean,
        backgroundPreloadEnabled: Boolean,
        wifiOnly: Boolean,
        pauseOnLowBattery: Boolean,
        hasLowInventory: Boolean,
    ) {
        val wm = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        if (!smartPreloadEnabled || !backgroundPreloadEnabled) {
            wm.cancelUniqueWork(UNIQUE_DELAYED_WORK_NAME)
            return
        }
        if (!hasLowInventory) return

        val request = OneTimeWorkRequestBuilder<ReservePreloadWorker>()
            .setInitialDelay(3L, TimeUnit.MINUTES)
            .setConstraints(buildConstraints(wifiOnly, pauseOnLowBattery))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10L, TimeUnit.MINUTES)
            .addTag(WORK_TAG)
            .build()

        wm.enqueueUniqueWork(
            UNIQUE_DELAYED_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    override fun cancelAll() {
        val wm = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        wm.cancelUniqueWork(UNIQUE_PERIODIC_WORK_NAME)
        wm.cancelUniqueWork(UNIQUE_DELAYED_WORK_NAME)
    }

    companion object {
        const val UNIQUE_PERIODIC_WORK_NAME = "mikumiku_reserve_periodic_refill"
        const val UNIQUE_DELAYED_WORK_NAME = "mikumiku_reserve_bg_delayed_refill"
        const val WORK_TAG = "mikumiku_smart_preload"
    }
}
