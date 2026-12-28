package com.eric.changheng

import android.content.Context
import com.eric.changheng.data.ChanghengRepository
import com.eric.changheng.data.DeepSeekClient
import com.eric.changheng.data.DeviceCalendarManager
import com.eric.changheng.data.NetworkClients
import com.eric.changheng.data.NoteMediaManager
import com.eric.changheng.haptics.HapticEngine

/**
 * Isolated lazy dependency container for the embedded Changheng Native module inside MikuMiku.
 * Zero work happens during MikuMiku cold start — all services initialize lazily on first use.
 */
class ChanghengRuntimeContainer(context: Context) {
  private val appContext = context.applicationContext

  val networkClients: NetworkClients by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { NetworkClients(appContext) }
  val repository: ChanghengRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { ChanghengRepository(appContext) }
  val calendarManager: DeviceCalendarManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { DeviceCalendarManager(appContext) }
  val noteMediaManager: NoteMediaManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { NoteMediaManager(appContext) }
  val deepSeekClient: DeepSeekClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { DeepSeekClient(appContext, networkClients) }
  val hapticEngine: HapticEngine by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { HapticEngine(appContext) }

  companion object {
    @Volatile private var instance: ChanghengRuntimeContainer? = null

    fun getOrCreate(context: Context): ChanghengRuntimeContainer =
      instance ?: synchronized(this) {
        instance ?: ChanghengRuntimeContainer(context.applicationContext).also { instance = it }
      }
  }
}
