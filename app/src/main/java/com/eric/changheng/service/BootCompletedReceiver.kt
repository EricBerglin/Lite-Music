package com.eric.changheng.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.eric.changheng.data.ChanghengRepository

/**
 * Automatically restores Changheng's resident Dynamic Island / Super Island background service
 * after device boot or app update when `settings.residentBg` is enabled.
 */
class BootCompletedReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    val supported = action == Intent.ACTION_BOOT_COMPLETED ||
      action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
      action == Intent.ACTION_MY_PACKAGE_REPLACED ||
      action == "android.intent.action.QUICKBOOT_POWERON" ||
      action == "com.htc.intent.action.QUICKBOOT_POWERON" ||
      action == "miui.intent.action.BOOT_COMPLETED"
    if (!supported) return

    runCatching {
      val appCtx = context.applicationContext
      val repo = ChanghengRepository(appCtx)
      val state = repo.loadState()
      FocusTimerService.initFromSettings(
        settings = state.settings,
        cycleCount = state.cycleCount,
        activeTask = state.activeTask,
      )
      if (state.settings.residentBg) {
        FocusTimerService.dispatch(appCtx, FocusTimerService.ACTION_START_RESIDENT)
      }
    }
  }
}
