package com.bilipure.music.core.novel

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.bilipure.music.BiliPureApp
import java.util.concurrent.TimeUnit

/**
 * WorkManager-based periodic background bookshelf chapter update checker:
 * - Complies with Android 15 & HyperOS power/background restrictions (zero keep-alive services).
 * - Respects user Wi-Fi-only preference, check interval, and battery-not-low constraint.
 * - Uses [ExistingPeriodicWorkPolicy.UPDATE] with a unique name to prevent duplicate scheduling.
 */
class NovelUpdateWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? BiliPureApp ?: return Result.success()
        val config = app.preferences.novelReaderConfig.value
        if (!config.autoCheckUpdates) return Result.success()
        return runCatching {
            app.novelRepository.checkShelfUpdates(preloadNextChapters = config.allowBackgroundPreload)
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "mikumi_novel_chapter_updates"

        fun syncSchedule(context: Context, config: NovelReaderConfig) {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (!config.autoCheckUpdates) {
                wm.cancelUniqueWork(UNIQUE_WORK_NAME)
                return
            }
            val hours = config.updateIntervalHours.coerceIn(1, 24).toLong()
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (config.wifiOnlyUpdates) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            val req = PeriodicWorkRequestBuilder<NovelUpdateWorker>(hours, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(UNIQUE_WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
