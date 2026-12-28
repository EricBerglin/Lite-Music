package com.eric.changheng.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.bilipure.music.R
import com.eric.changheng.ChanghengHostActivity
import com.eric.changheng.audio.AmbientMixerEngine
import com.eric.changheng.audio.UiSoundEngine
import com.eric.changheng.audio.UiSoundKind
import com.eric.changheng.haptics.HapticEngine
import com.eric.changheng.haptics.HapticStyle
import com.eric.changheng.model.AmbientSoundItem
import com.eric.changheng.model.AppSettings
import com.eric.changheng.model.SportMode
import com.eric.changheng.model.SportRuntimeState
import com.eric.changheng.model.TimerMode
import com.eric.changheng.model.TimerPhase
import com.eric.changheng.model.TimerRuntimeState
import com.eric.changheng.ui.i18n.resolveIsEnglish
import com.eric.changheng.ui.i18n.sportModeLabel
import com.eric.changheng.ui.i18n.sportTypeLabel
import com.eric.changheng.ui.i18n.timerModeLabel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class CompletedTimerEvent(
  val mode: TimerMode,
  val durationMin: Int,
  val taskLabel: String,
  val completedAtEpochMs: Long,
)

data class CompletedWorkoutEvent(
  val sportType: String,
  val sportMode: SportMode,
  val durationMin: Int,
  val completedAtEpochMs: Long,
)

/**
 * Authoritative foreground service for Changheng Native:
 * - Accurate Focus / Break timer + Sport timer (Stopwatch / Countdown / HIIT Interval)
 * - Native Android 16/17 Live Update promoted notification (status bar live capsule on HyperOS 4.0)
 * - Background-safe multi-track offline ambient mixer playback
 * - Routine alarm & water reminder notifications
 */
class FocusTimerService : Service() {

  companion object {
    const val CHANNEL_LIVE_LEGACY = "changheng_live_timer"
    const val CHANNEL_LIVE = "changheng_live_timer_silent"
    const val CHANNEL_DONE = "changheng_timer_done"
    const val CHANNEL_REMIND = "changheng_reminders"
    const val NOTIF_LIVE_ID = 1001
    const val NOTIF_DONE_ID = 1002
    const val NOTIF_REMIND_ID = 1003

    const val ACTION_START = "com.eric.changheng.action.START"
    const val ACTION_PAUSE = "com.eric.changheng.action.PAUSE"
    const val ACTION_RESET = "com.eric.changheng.action.RESET"
    const val ACTION_SKIP = "com.eric.changheng.action.SKIP"
    const val ACTION_EXTEND = "com.eric.changheng.action.EXTEND"
    const val ACTION_SET_MODE = "com.eric.changheng.action.SET_MODE"
    const val ACTION_SET_DURATION = "com.eric.changheng.action.SET_DURATION"
    const val ACTION_SYNC_AUDIO = "com.eric.changheng.action.SYNC_AUDIO"
    const val ACTION_PREVIEW_AMBIENT = "com.eric.changheng.action.PREVIEW_AMBIENT"
    const val ACTION_STOP_PREVIEW = "com.eric.changheng.action.STOP_PREVIEW"
    const val ACTION_EVICT_SOUND = "com.eric.changheng.action.EVICT_SOUND"
    const val ACTION_REFRESH_NOTIF = "com.eric.changheng.action.REFRESH_NOTIF"
    const val ACTION_START_RESIDENT = "com.eric.changheng.action.START_RESIDENT"
    const val ACTION_STOP_RESIDENT = "com.eric.changheng.action.STOP_RESIDENT"

    // Sport actions
    const val ACTION_SPORT_START = "com.eric.changheng.action.SPORT_START"
    const val ACTION_SPORT_PAUSE = "com.eric.changheng.action.SPORT_PAUSE"
    const val ACTION_SPORT_RESET = "com.eric.changheng.action.SPORT_RESET"
    const val ACTION_SPORT_FINISH = "com.eric.changheng.action.SPORT_FINISH"
    const val ACTION_SPORT_CONFIG = "com.eric.changheng.action.SPORT_CONFIG"

    const val EXTRA_MODE = "mode"
    const val EXTRA_MINUTES = "minutes"
    const val EXTRA_SOUND_ID = "sound_id"
    const val EXTRA_SPORT_TYPE = "sport_type"
    const val EXTRA_SPORT_MODE = "sport_mode"
    const val EXTRA_WORK_SEC = "work_sec"
    const val EXTRA_REST_SEC = "rest_sec"
    const val EXTRA_ROUNDS = "rounds"

    private val _runtime = MutableStateFlow(TimerRuntimeState())
    val runtime: StateFlow<TimerRuntimeState> = _runtime.asStateFlow()

    private val _sport = MutableStateFlow(SportRuntimeState())
    val sport: StateFlow<SportRuntimeState> = _sport.asStateFlow()

    private val _completedEvents = MutableSharedFlow<CompletedTimerEvent>(extraBufferCapacity = 8)
    val completedEvents: SharedFlow<CompletedTimerEvent> = _completedEvents.asSharedFlow()

    private val _completedWorkouts = MutableSharedFlow<CompletedWorkoutEvent>(extraBufferCapacity = 8)
    val completedWorkouts: SharedFlow<CompletedWorkoutEvent> = _completedWorkouts.asSharedFlow()

    @Volatile var currentSettings: AppSettings = AppSettings()
    @Volatile var soundCatalog: Map<String, AmbientSoundItem> = emptyMap()
    @Volatile var todayFocusMinutes: Int = 0

    fun updateRuntimeTask(taskLabel: String) {
      _runtime.value = _runtime.value.copy(taskLabel = taskLabel)
    }

    fun initFromSettings(settings: AppSettings, cycleCount: Int, activeTask: String) {
      currentSettings = settings
      val cur = _runtime.value
      if (cur.phase == TimerPhase.IDLE) {
        val durMs = durationForMode(cur.mode, settings)
        _runtime.value = cur.copy(
          totalMs = durMs,
          remainingMs = durMs,
          cycleCount = cycleCount,
          taskLabel = activeTask,
        )
      }
      val sp = _sport.value
      if (sp.phase == TimerPhase.IDLE && sp.mode == SportMode.COUNTDOWN) {
        val ms = settings.workoutMin * 60_000L
        _sport.value = sp.copy(durationMin = settings.workoutMin, totalMs = ms, remainingMs = ms)
      }
    }

    fun durationForMode(mode: TimerMode, s: AppSettings): Long = when (mode) {
      TimerMode.FOCUS -> s.focusMin * 60_000L
      TimerMode.SHORT_BREAK -> s.shortMin * 60_000L
      TimerMode.LONG_BREAK -> s.longMin * 60_000L
    }

    fun dispatch(context: Context, action: String, extras: (Intent.() -> Unit)? = null) {
      val intent = Intent(context, FocusTimerService::class.java).apply {
        this.action = action
        extras?.invoke(this)
      }
      val needsForeground = action == ACTION_START ||
        action == ACTION_PREVIEW_AMBIENT ||
        action == ACTION_SPORT_START ||
        action == ACTION_START_RESIDENT
      if (needsForeground) {
        runCatching { context.startForegroundService(intent) }
          .onFailure { runCatching { context.startService(intent) } }
      } else {
        runCatching { context.startService(intent) }
      }
    }

    fun postReminderNotification(context: Context, title: String, body: String) {
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val en = resolveIsEnglish(currentSettings.lang)
      val ch = NotificationChannel(
        CHANNEL_REMIND,
        if (en) "Routine & Hydration Reminders" else "作息与喝水提醒",
        NotificationManager.IMPORTANCE_HIGH,
      )
      nm.createNotificationChannel(ch)
      val openIntent = PendingIntent.getActivity(
        context,
        30,
        Intent(context, ChanghengHostActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      val notif = NotificationCompat.Builder(context, CHANNEL_REMIND)
        .setSmallIcon(R.drawable.ic_stat_changheng)
        .setContentTitle(title)
        .setContentText(body)
        .setContentIntent(openIntent)
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .build()
      nm.notify(NOTIF_REMIND_ID + (System.currentTimeMillis() % 100).toInt(), notif)
    }

    fun canPostLiveUpdates(context: Context): Boolean {
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      return if (Build.VERSION.SDK_INT >= 36) {
        nm.canPostPromotedNotifications()
      } else {
        nm.areNotificationsEnabled()
      }
    }

    fun openLiveUpdatesSettings(context: Context) {
      val intent = if (Build.VERSION.SDK_INT >= 36) {
        Intent("android.settings.MANAGE_APP_PROMOTED_NOTIFICATIONS").apply {
          putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
      } else {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
          putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
      }.apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      runCatching { context.startActivity(intent) }.onFailure {
        val fallback = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
          putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallback) }
      }
    }

    fun openChannelSettings(context: Context) {
      val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_LIVE)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      runCatching { context.startActivity(intent) }.onFailure {
        openLiveUpdatesSettings(context)
      }
    }

    fun openAutoStartSettings(context: Context) {
      val miuiIntent = Intent().apply {
        component = android.content.ComponentName(
          "com.miui.securitycenter",
          "com.miui.permcenter.autostart.AutoStartManagementActivity",
        )
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      val ok = runCatching { context.startActivity(miuiIntent); true }.getOrDefault(false)
      if (!ok) {
        val fallback = Intent(
          Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
          android.net.Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(fallback) }
      }
    }
  }

  private val handler = Handler(Looper.getMainLooper())
  private lateinit var mixer: AmbientMixerEngine
  private lateinit var haptics: HapticEngine
  private lateinit var notificationManager: NotificationManager
  private var foregroundActive = false
  private var previewEndAt = 0L
  private var lastNotifUpdateMs = 0L

  private val tickRunnable = object : Runnable {
    override fun run() {
      onTick()
      val st = _runtime.value
      val sp = _sport.value
      if (st.phase == TimerPhase.RUNNING || st.isPreviewingAmbient || sp.phase == TimerPhase.RUNNING) {
        handler.postDelayed(this, 350L)
      }
    }
  }

  override fun onCreate() {
    super.onCreate()
    mixer = AmbientMixerEngine(applicationContext)
    haptics = HapticEngine(applicationContext)
    notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    ensureChannels()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_START -> startTimer()
      ACTION_PAUSE -> pauseTimer()
      ACTION_RESET -> resetTimer()
      ACTION_SKIP -> skipPhase()
      ACTION_EXTEND -> extendFiveMinutes()
      ACTION_SET_MODE -> {
        val modeName = intent.getStringExtra(EXTRA_MODE)
        val mode = runCatching { TimerMode.valueOf(modeName ?: "") }.getOrDefault(TimerMode.FOCUS)
        switchMode(mode)
      }
      ACTION_SET_DURATION -> {
        val mins = intent.getIntExtra(EXTRA_MINUTES, 25).coerceIn(1, 180)
        adjustCurrentDuration(mins)
      }
      ACTION_SYNC_AUDIO -> syncAudioPlayback()
      ACTION_PREVIEW_AMBIENT -> startAmbientPreview()
      ACTION_STOP_PREVIEW -> stopAmbientPreview()
      ACTION_EVICT_SOUND -> {
        intent.getStringExtra(EXTRA_SOUND_ID)?.let { mixer.evict(it) }
        syncAudioPlayback()
      }
      ACTION_REFRESH_NOTIF -> {
        if (foregroundActive) updateLiveNotification()
        else if (currentSettings.residentBg) ensureForeground()
      }
      ACTION_START_RESIDENT -> {
        if (currentSettings.residentBg) ensureForeground()
      }
      ACTION_STOP_RESIDENT -> {
        stopForegroundIfIdle()
      }
      ACTION_SPORT_START -> startSport()
      ACTION_SPORT_PAUSE -> pauseSport()
      ACTION_SPORT_RESET -> resetSport()
      ACTION_SPORT_FINISH -> finishSportAndRecord()
      ACTION_SPORT_CONFIG -> configureSport(intent)
    }
    return START_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onDestroy() {
    handler.removeCallbacks(tickRunnable)
    mixer.release()
    super.onDestroy()
  }

  // ---------- Focus Timer ----------

  private fun startTimer() {
    stopAmbientPreviewInternal()
    val cur = _runtime.value
    val total = if (cur.totalMs > 0L) cur.totalMs else durationForMode(cur.mode, currentSettings)
    val rem = if (cur.phase == TimerPhase.PAUSED && cur.remainingMs > 0L) cur.remainingMs else total
    val endAt = System.currentTimeMillis() + rem
    _runtime.value = cur.copy(
      phase = TimerPhase.RUNNING,
      totalMs = total,
      remainingMs = rem,
      endAtEpochMs = endAt,
      isPreviewingAmbient = false,
    )
    ensureForeground()
    updateLiveNotification()
    syncAudioPlayback()
    scheduleTick()
  }

  private fun pauseTimer() {
    val cur = _runtime.value
    if (cur.phase != TimerPhase.RUNNING) return
    val rem = (cur.endAtEpochMs - System.currentTimeMillis()).coerceAtLeast(0L)
    _runtime.value = cur.copy(phase = TimerPhase.PAUSED, remainingMs = rem, endAtEpochMs = 0L)
    syncAudioPlayback()
    updateLiveNotification()
  }

  private fun resetTimer() {
    val cur = _runtime.value
    val dur = durationForMode(cur.mode, currentSettings)
    _runtime.value = cur.copy(phase = TimerPhase.IDLE, totalMs = dur, remainingMs = dur, endAtEpochMs = 0L)
    syncAudioPlayback()
    stopForegroundIfIdle()
  }

  private fun skipPhase() {
    val cur = _runtime.value
    val nextMode = when (cur.mode) {
      TimerMode.FOCUS -> {
        val nextCycle = cur.cycleCount + 1
        if (nextCycle % currentSettings.longEvery == 0) TimerMode.LONG_BREAK else TimerMode.SHORT_BREAK
      }
      TimerMode.SHORT_BREAK, TimerMode.LONG_BREAK -> TimerMode.FOCUS
    }
    val nextDur = durationForMode(nextMode, currentSettings)
    _runtime.value = cur.copy(mode = nextMode, phase = TimerPhase.IDLE, totalMs = nextDur, remainingMs = nextDur, endAtEpochMs = 0L)
    syncAudioPlayback()
    stopForegroundIfIdle()
  }

  private fun extendFiveMinutes() {
    val addMs = 5 * 60_000L
    val cur = _runtime.value
    val nextTotal = cur.totalMs + addMs
    val nextRem = if (cur.phase == TimerPhase.RUNNING) {
      (cur.endAtEpochMs - System.currentTimeMillis()).coerceAtLeast(0L) + addMs
    } else cur.remainingMs + addMs
    val nextEnd = if (cur.phase == TimerPhase.RUNNING) System.currentTimeMillis() + nextRem else 0L
    _runtime.value = cur.copy(totalMs = nextTotal, remainingMs = nextRem, endAtEpochMs = nextEnd)
    if (cur.phase != TimerPhase.IDLE) updateLiveNotification()
  }

  private fun switchMode(mode: TimerMode) {
    val cur = _runtime.value
    val dur = durationForMode(mode, currentSettings)
    _runtime.value = cur.copy(mode = mode, phase = TimerPhase.IDLE, totalMs = dur, remainingMs = dur, endAtEpochMs = 0L)
    syncAudioPlayback()
    stopForegroundIfIdle()
  }

  private fun adjustCurrentDuration(minutes: Int) {
    val durMs = minutes * 60_000L
    val cur = _runtime.value
    if (cur.phase == TimerPhase.RUNNING) {
      _runtime.value = cur.copy(totalMs = durMs, remainingMs = durMs, endAtEpochMs = System.currentTimeMillis() + durMs)
      updateLiveNotification()
    } else {
      _runtime.value = cur.copy(totalMs = durMs, remainingMs = durMs, endAtEpochMs = 0L)
      if (cur.phase == TimerPhase.PAUSED) updateLiveNotification()
    }
  }

  // ---------- Sport Timer ----------

  private fun configureSport(intent: Intent) {
    val sp = _sport.value
    val newType = intent.getStringExtra(EXTRA_SPORT_TYPE) ?: sp.sportType
    val newModeName = intent.getStringExtra(EXTRA_SPORT_MODE)
    val newMode = if (newModeName != null) runCatching { SportMode.valueOf(newModeName) }.getOrDefault(sp.mode) else sp.mode
    val newDur = intent.getIntExtra(EXTRA_MINUTES, sp.durationMin).coerceIn(1, 180)
    val newWork = intent.getIntExtra(EXTRA_WORK_SEC, sp.intervalWorkSec).coerceIn(5, 300)
    val newRest = intent.getIntExtra(EXTRA_REST_SEC, sp.intervalRestSec).coerceIn(5, 300)
    val newRounds = intent.getIntExtra(EXTRA_ROUNDS, sp.intervalRounds).coerceIn(1, 30)

    val modeChanged = newMode != sp.mode
    if (sp.phase == TimerPhase.IDLE || modeChanged) {
      val initTotal = when (newMode) {
        SportMode.STOPWATCH -> 0L
        SportMode.COUNTDOWN -> newDur * 60_000L
        SportMode.INTERVAL -> newWork * 1000L
      }
      _sport.value = SportRuntimeState(
        mode = newMode,
        sportType = newType,
        phase = TimerPhase.IDLE,
        elapsedMs = 0L,
        totalMs = initTotal,
        remainingMs = initTotal,
        durationMin = newDur,
        intervalWorkSec = newWork,
        intervalRestSec = newRest,
        intervalRounds = newRounds,
        currentRound = 1,
        isWorkSegment = true,
      )
      stopForegroundIfIdle()
    } else {
      _sport.value = sp.copy(
        sportType = newType,
        durationMin = newDur,
        intervalWorkSec = newWork,
        intervalRestSec = newRest,
        intervalRounds = newRounds,
      )
    }
  }

  private fun startSport() {
    val sp = _sport.value
    val now = System.currentTimeMillis()
    val next = when (sp.mode) {
      SportMode.STOPWATCH -> {
        val baseElapsed = if (sp.phase == TimerPhase.PAUSED) sp.elapsedMs else 0L
        sp.copy(phase = TimerPhase.RUNNING, elapsedMs = baseElapsed, startAtEpochMs = now - baseElapsed)
      }
      SportMode.COUNTDOWN -> {
        val total = sp.durationMin * 60_000L
        val rem = if (sp.phase == TimerPhase.PAUSED && sp.remainingMs > 0L) sp.remainingMs else total
        sp.copy(phase = TimerPhase.RUNNING, totalMs = total, remainingMs = rem, endAtEpochMs = now + rem)
      }
      SportMode.INTERVAL -> {
        val segTotal = (if (sp.isWorkSegment) sp.intervalWorkSec else sp.intervalRestSec) * 1000L
        val rem = if (sp.phase == TimerPhase.PAUSED && sp.remainingMs > 0L) sp.remainingMs else segTotal
        sp.copy(phase = TimerPhase.RUNNING, totalMs = segTotal, remainingMs = rem, endAtEpochMs = now + rem)
      }
    }
    _sport.value = next
    ensureForeground()
    updateLiveNotification()
    scheduleTick()
  }

  private fun pauseSport() {
    val sp = _sport.value
    if (sp.phase != TimerPhase.RUNNING) return
    val now = System.currentTimeMillis()
    _sport.value = when (sp.mode) {
      SportMode.STOPWATCH -> sp.copy(phase = TimerPhase.PAUSED, elapsedMs = (now - sp.startAtEpochMs).coerceAtLeast(0L))
      SportMode.COUNTDOWN, SportMode.INTERVAL -> sp.copy(phase = TimerPhase.PAUSED, remainingMs = (sp.endAtEpochMs - now).coerceAtLeast(0L), endAtEpochMs = 0L)
    }
    updateLiveNotification()
  }

  private fun resetSport() {
    val sp = _sport.value
    val initTotal = when (sp.mode) {
      SportMode.STOPWATCH -> 0L
      SportMode.COUNTDOWN -> sp.durationMin * 60_000L
      SportMode.INTERVAL -> sp.intervalWorkSec * 1000L
    }
    _sport.value = sp.copy(
      phase = TimerPhase.IDLE,
      elapsedMs = 0L,
      startAtEpochMs = 0L,
      totalMs = initTotal,
      remainingMs = initTotal,
      endAtEpochMs = 0L,
      currentRound = 1,
      isWorkSegment = true,
    )
    stopForegroundIfIdle()
  }

  private fun finishSportAndRecord() {
    val sp = _sport.value
    val now = System.currentTimeMillis()
    val elapsedMs = when (sp.mode) {
      SportMode.STOPWATCH -> if (sp.phase == TimerPhase.RUNNING) (now - sp.startAtEpochMs).coerceAtLeast(0L) else sp.elapsedMs
      SportMode.COUNTDOWN -> {
        val rem = if (sp.phase == TimerPhase.RUNNING) (sp.endAtEpochMs - now).coerceAtLeast(0L) else sp.remainingMs
        (sp.totalMs - rem).coerceAtLeast(0L)
      }
      SportMode.INTERVAL -> {
        val completedRounds = (sp.currentRound - 1).coerceAtLeast(0)
        val perRoundMs = (sp.intervalWorkSec + sp.intervalRestSec) * 1000L
        val currentSegDone = (sp.totalMs - if (sp.phase == TimerPhase.RUNNING) (sp.endAtEpochMs - now).coerceAtLeast(0L) else sp.remainingMs).coerceAtLeast(0L)
        completedRounds * perRoundMs + currentSegDone
      }
    }
    if (elapsedMs >= 10_000L) {
      val mins = ((elapsedMs + 30_000L) / 60_000L).toInt().coerceAtLeast(1)
      _completedWorkouts.tryEmit(CompletedWorkoutEvent(sp.sportType, sp.mode, mins, now))
      UiSoundEngine.play(UiSoundKind.COMPLETE, currentSettings.sound)
      haptics.perform(HapticStyle.COMPLETE, currentSettings.vibrate, currentSettings.vibeLevel)
      val en = resolveIsEnglish(currentSettings.lang)
      val spLbl = sportTypeLabel(sp.sportType, en)
      postSimpleDoneNotification(
        if (en) "Workout Complete!" else "运动已完成！",
        if (en) "Completed $spLbl · $mins min (saved)" else "完成 ${sp.sportType} $mins 分钟，记录已保存",
      )
    }
    resetSport()
  }

  // ---------- Ambient Preview ----------

  private fun startAmbientPreview() {
    previewEndAt = System.currentTimeMillis() + 15_000L
    _runtime.value = _runtime.value.copy(isPreviewingAmbient = true)
    ensureForeground()
    syncAudioPlayback()
    scheduleTick()
  }

  private fun stopAmbientPreview() {
    stopAmbientPreviewInternal()
    syncAudioPlayback()
    stopForegroundIfIdle()
  }

  private fun stopAmbientPreviewInternal() {
    previewEndAt = 0L
    if (_runtime.value.isPreviewingAmbient) {
      _runtime.value = _runtime.value.copy(isPreviewingAmbient = false)
    }
  }

  // ---------- Tick Loop ----------

  private fun onTick() {
    val now = System.currentTimeMillis()
    val cur = _runtime.value

    if (cur.isPreviewingAmbient && previewEndAt > 0L && now >= previewEndAt) {
      stopAmbientPreviewInternal()
      syncAudioPlayback()
      stopForegroundIfIdle()
    }

    if (cur.phase == TimerPhase.RUNNING) {
      val rem = (cur.endAtEpochMs - now).coerceAtLeast(0L)
      if (rem <= 0L) {
        completeCurrentPhase()
      } else {
        _runtime.value = cur.copy(remainingMs = rem)
        // Native chronometer ticks every second in SystemUI; only refresh progress bar every 15s to prevent HyperOS heads-up spam
        if (now - lastNotifUpdateMs >= 15_000L) {
          updateLiveNotification()
        }
      }
    }

    val sp = _sport.value
    if (sp.phase == TimerPhase.RUNNING) {
      when (sp.mode) {
        SportMode.STOPWATCH -> {
          _sport.value = sp.copy(elapsedMs = (now - sp.startAtEpochMs).coerceAtLeast(0L))
          if (_runtime.value.phase == TimerPhase.IDLE && now - lastNotifUpdateMs >= 15_000L) updateLiveNotification()
        }
        SportMode.COUNTDOWN -> {
          val rem = (sp.endAtEpochMs - now).coerceAtLeast(0L)
          if (rem <= 0L) {
            finishSportAndRecord()
          } else {
            _sport.value = sp.copy(remainingMs = rem)
            if (_runtime.value.phase == TimerPhase.IDLE && now - lastNotifUpdateMs >= 15_000L) updateLiveNotification()
          }
        }
        SportMode.INTERVAL -> {
          val rem = (sp.endAtEpochMs - now).coerceAtLeast(0L)
          if (rem <= 0L) {
            advanceIntervalSegment(sp, now)
          } else {
            _sport.value = sp.copy(remainingMs = rem)
            if (_runtime.value.phase == TimerPhase.IDLE && now - lastNotifUpdateMs >= 15_000L) updateLiveNotification()
          }
        }
      }
    }
  }

  private fun advanceIntervalSegment(sp: SportRuntimeState, now: Long) {
    if (sp.isWorkSegment) {
      if (sp.currentRound >= sp.intervalRounds) {
        finishSportAndRecord()
        return
      }
      val restMs = sp.intervalRestSec * 1000L
      UiSoundEngine.play(UiSoundKind.REST_END, currentSettings.sound)
      haptics.perform(HapticStyle.HEAVY, currentSettings.vibrate, currentSettings.vibeLevel)
      _sport.value = sp.copy(isWorkSegment = false, totalMs = restMs, remainingMs = restMs, endAtEpochMs = now + restMs)
    } else {
      val workMs = sp.intervalWorkSec * 1000L
      UiSoundEngine.play(UiSoundKind.CONFIRM, currentSettings.sound)
      haptics.perform(HapticStyle.CLICK, currentSettings.vibrate, currentSettings.vibeLevel)
      _sport.value = sp.copy(
        isWorkSegment = true,
        currentRound = sp.currentRound + 1,
        totalMs = workMs,
        remainingMs = workMs,
        endAtEpochMs = now + workMs,
      )
    }
    if (_runtime.value.phase == TimerPhase.IDLE) updateLiveNotification()
  }

  private fun completeCurrentPhase() {
    val cur = _runtime.value
    val completedMin = ((cur.totalMs + 30_000L) / 60_000L).toInt().coerceAtLeast(1)
    val now = System.currentTimeMillis()
    _completedEvents.tryEmit(
      CompletedTimerEvent(
        mode = cur.mode,
        durationMin = completedMin,
        taskLabel = cur.taskLabel,
        completedAtEpochMs = now,
      )
    )

    UiSoundEngine.play(
      if (cur.mode == TimerMode.FOCUS) UiSoundKind.COMPLETE else UiSoundKind.REST_END,
      currentSettings.sound,
    )
    haptics.perform(HapticStyle.COMPLETE, currentSettings.vibrate, currentSettings.vibeLevel)
    val en = resolveIsEnglish(currentSettings.lang)
    val modeName = timerModeLabel(cur.mode, en)
    val title = if (cur.mode == TimerMode.FOCUS) {
      if (en) "Focus Complete!" else "专注完成！"
    } else {
      if (en) "$modeName Complete" else "${cur.mode.label}结束"
    }
    val body = if (cur.mode == TimerMode.FOCUS) {
      if (en) "Completed $completedMin min of focus. Take a break!" else "完成了 $completedMin 分钟专注，休息一下吧"
    } else {
      if (en) "Ready for the next focus session?" else "准备好进入下一段专注了吗"
    }
    postSimpleDoneNotification(title, body)

    val nextCycle = if (cur.mode == TimerMode.FOCUS) cur.cycleCount + 1 else cur.cycleCount
    val nextMode = when (cur.mode) {
      TimerMode.FOCUS -> if (nextCycle % currentSettings.longEvery == 0) TimerMode.LONG_BREAK else TimerMode.SHORT_BREAK
      TimerMode.SHORT_BREAK, TimerMode.LONG_BREAK -> TimerMode.FOCUS
    }
    val nextDur = durationForMode(nextMode, currentSettings)

    if (currentSettings.autoNext) {
      _runtime.value = cur.copy(
        mode = nextMode,
        phase = TimerPhase.RUNNING,
        totalMs = nextDur,
        remainingMs = nextDur,
        endAtEpochMs = now + nextDur,
        cycleCount = nextCycle,
      )
      syncAudioPlayback()
      updateLiveNotification()
    } else {
      _runtime.value = cur.copy(
        mode = nextMode,
        phase = TimerPhase.IDLE,
        totalMs = nextDur,
        remainingMs = nextDur,
        endAtEpochMs = 0L,
        cycleCount = nextCycle,
      )
      syncAudioPlayback()
      stopForegroundIfIdle()
    }
  }

  private fun syncAudioPlayback() {
    val st = _runtime.value
    val shouldPlay = st.isPreviewingAmbient || (st.mode == TimerMode.FOCUS && st.phase == TimerPhase.RUNNING)
    mixer.sync(
      shouldPlay = shouldPlay,
      tracks = currentSettings.ambientMix,
      masterPercent = currentSettings.noiseVol,
      catalog = soundCatalog,
    )
  }

  private fun scheduleTick() {
    handler.removeCallbacks(tickRunnable)
    handler.postDelayed(tickRunnable, 350L)
  }

  private fun ensureForeground() {
    lastNotifUpdateMs = System.currentTimeMillis()
    val notif = buildLiveNotification()
    if (!foregroundActive) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val fgsType = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        runCatching {
          startForeground(NOTIF_LIVE_ID, notif, fgsType)
        }.onFailure {
          runCatching { startForeground(NOTIF_LIVE_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) }
        }
      } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        startForeground(NOTIF_LIVE_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
      } else {
        startForeground(NOTIF_LIVE_ID, notif)
      }
      foregroundActive = true
    } else {
      notificationManager.notify(NOTIF_LIVE_ID, notif)
    }
  }

  private fun updateLiveNotification() {
    if (!foregroundActive) {
      if (currentSettings.residentBg) ensureForeground()
      return
    }
    val st = _runtime.value
    val sp = _sport.value
    if (st.phase == TimerPhase.IDLE && !st.isPreviewingAmbient && sp.phase == TimerPhase.IDLE && !currentSettings.residentBg) {
      stopForegroundIfIdle()
      return
    }
    lastNotifUpdateMs = System.currentTimeMillis()
    notificationManager.notify(NOTIF_LIVE_ID, buildLiveNotification())
  }

  private fun stopForegroundIfIdle() {
    val st = _runtime.value
    val sp = _sport.value
    if (st.phase == TimerPhase.IDLE && !st.isPreviewingAmbient && sp.phase == TimerPhase.IDLE) {
      handler.removeCallbacks(tickRunnable)
      if (currentSettings.residentBg) {
        // Stay resident in background as a serene Super Island standby capsule
        if (foregroundActive) {
          lastNotifUpdateMs = System.currentTimeMillis()
          notificationManager.notify(NOTIF_LIVE_ID, buildLiveNotification())
        } else {
          ensureForeground()
        }
        return
      }
      if (foregroundActive) {
        stopForeground(STOP_FOREGROUND_REMOVE)
        foregroundActive = false
      }
      notificationManager.cancel(NOTIF_LIVE_ID)
      stopSelf()
    }
  }

  private fun buildLiveNotification(): Notification {
    val st = _runtime.value
    val sp = _sport.value
    val showingSport = st.phase == TimerPhase.IDLE && sp.phase != TimerPhase.IDLE

    val openIntent = PendingIntent.getActivity(
      this,
      0,
      Intent(this, ChanghengHostActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val title: String
    val subText: String
    val progressFloat: Float
    val accentHex: String
    val criticalChip: String?
    val isRunning: Boolean
    val countdownEndAt: Long

    val en = resolveIsEnglish(currentSettings.lang)
    val isStandby = st.phase == TimerPhase.IDLE && sp.phase == TimerPhase.IDLE && !st.isPreviewingAmbient

    if (isStandby) {
      isRunning = false
      title = if (en) "Changheng · Standby" else "常恒 · 常驻灵动岛"
      subText = if (en) {
        "Today $todayFocusMinutes min · Tap Start to focus"
      } else {
        "今日专注 $todayFocusMinutes 分钟 · 点此快速开启番茄"
      }
      progressFloat = (todayFocusMinutes.toFloat() / currentSettings.dailyGoalMin.coerceAtLeast(1)).coerceIn(0f, 1f)
      accentHex = "#2E8B74"
      criticalChip = if (en) "Focus" else "常恒"
      countdownEndAt = 0L
    } else if (showingSport) {
      isRunning = sp.phase == TimerPhase.RUNNING
      val spName = sportTypeLabel(sp.sportType, en)
      val spMode = sportModeLabel(sp.mode, en)
      title = "$spName · " + when {
        sp.phase == TimerPhase.PAUSED -> if (en) "Paused" else "已暂停"
        sp.mode == SportMode.INTERVAL && !sp.isWorkSegment -> if (en) "Rest" else "间歇休息"
        else -> if (en) "Active" else "运动中"
      }
      subText = "$spMode ${sp.formattedClock}" + if (sp.mode == SportMode.INTERVAL) {
        if (en) " · Round ${sp.currentRound}/${sp.intervalRounds}" else " · 第 ${sp.currentRound}/${sp.intervalRounds} 轮"
      } else ""
      progressFloat = sp.progress
      accentHex = "#3DDC97"
      criticalChip = if (isRunning) sp.formattedClock else if (en) "Paused" else "暂停"
      countdownEndAt = if (sp.mode != SportMode.STOPWATCH && isRunning) sp.endAtEpochMs else 0L
    } else {
      isRunning = st.phase == TimerPhase.RUNNING
      val modeName = timerModeLabel(st.mode, en)
      title = when {
        st.isPreviewingAmbient && st.phase == TimerPhase.IDLE -> if (en) "Previewing Ambient Mix" else "正在试听环境音混音"
        st.phase == TimerPhase.PAUSED -> if (en) "$modeName Paused" else "${st.mode.label}已暂停"
        st.taskLabel.isNotBlank() -> "$modeName · ${st.taskLabel}"
        else -> if (en) "$modeName Running" else "${st.mode.label}中"
      }
      subText = if (st.isPreviewingAmbient && st.phase == TimerPhase.IDLE) {
        if (en) "Preview stops automatically in 15s" else "15 秒后自动停止试听"
      } else if (st.phase == TimerPhase.PAUSED) {
        if (en) "${st.formattedClock} paused · Pomodoro #${st.cycleCount + 1}" else "已暂停 ${st.formattedClock} · 第 ${st.cycleCount + 1} 个番茄"
      } else {
        if (en) "Pomodoro #${st.cycleCount + 1} · Tap to return" else "第 ${st.cycleCount + 1} 个番茄 · 点击返回常恒"
      }
      progressFloat = st.progress
      accentHex = when (st.mode) {
        TimerMode.FOCUS -> "#2E8B74"
        TimerMode.SHORT_BREAK -> "#4FD1A0"
        TimerMode.LONG_BREAK -> "#D8A15D"
      }
      criticalChip = when {
        st.phase == TimerPhase.RUNNING -> st.formattedClock
        st.phase == TimerPhase.PAUSED -> if (en) "Paused" else "暂停"
        else -> if (en) "Focus" else "常恒"
      }
      countdownEndAt = if (st.phase == TimerPhase.RUNNING) st.endAtEpochMs else 0L
    }

    val toggleLabel = when {
      isStandby -> if (en) "Start Focus" else "开始专注"
      isRunning -> if (en) "Pause" else "暂停"
      else -> if (en) "Resume" else "继续"
    }
    val toggleActionName = when {
      isStandby -> ACTION_START
      showingSport -> if (isRunning) ACTION_SPORT_PAUSE else ACTION_SPORT_START
      else -> if (isRunning) ACTION_PAUSE else ACTION_START
    }
    val secondLabel = if (showingSport) {
      if (en) "Finish" else "结束记录"
    } else {
      if (en) "Skip" else "跳过"
    }
    val secondActionName = if (showingSport) ACTION_SPORT_FINISH else ACTION_SKIP

    val notifVisibility = if (currentSettings.lockscreenCard) {
      Notification.VISIBILITY_PUBLIC
    } else {
      Notification.VISIBILITY_SECRET
    }
    // Keep top Super Island / Dynamic Island pill active whenever liveNotif is enabled (including resident standby!)
    val promoteToIsland = currentSettings.liveNotif

    if (Build.VERSION.SDK_INT >= 36) {
      val progressVal = (progressFloat * 100).toInt().coerceIn(0, 100)
      val style = Notification.ProgressStyle()
        .setProgress(progressVal)
        .setProgressSegments(listOf(Notification.ProgressStyle.Segment(100).setColor(Color.parseColor(accentHex))))

      val builder = Notification.Builder(this, CHANNEL_LIVE)
        .setSmallIcon(R.drawable.ic_stat_changheng)
        .setContentTitle(title)
        .setContentText(subText)
        .setContentIntent(openIntent)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setLocalOnly(true)
        .setCategory(Notification.CATEGORY_PROGRESS)
        .setVisibility(notifVisibility)
        .setStyle(style)
        .addExtras(
          Bundle().apply {
            putBoolean("android.requestPromotedOngoing", promoteToIsland)
          }
        )

      if (countdownEndAt > System.currentTimeMillis()) {
        builder
          .setWhen(countdownEndAt)
          .setShowWhen(true)
          .setUsesChronometer(true)
          .setChronometerCountDown(true)
      } else {
        builder.setShowWhen(false)
      }
      if (promoteToIsland && criticalChip != null) {
        builder.setShortCriticalText(criticalChip)
      }
      if (isStandby) {
        builder.addAction(Notification.Action.Builder(null, toggleLabel, servicePendingIntent(toggleActionName, 11)).build())
      } else if (st.phase != TimerPhase.IDLE || sp.phase != TimerPhase.IDLE) {
        builder.addAction(Notification.Action.Builder(null, toggleLabel, servicePendingIntent(toggleActionName, 11)).build())
        builder.addAction(Notification.Action.Builder(null, secondLabel, servicePendingIntent(secondActionName, 13)).build())
      }
      return builder.build()
    }

    val compat = NotificationCompat.Builder(this, CHANNEL_LIVE)
      .setSmallIcon(R.drawable.ic_stat_changheng)
      .setContentTitle(title)
      .setContentText(subText)
      .setContentIntent(openIntent)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setLocalOnly(true)
      .setSilent(true)
      .setCategory(NotificationCompat.CATEGORY_PROGRESS)
      .setVisibility(notifVisibility)
      .setProgress(100, (progressFloat * 100).toInt().coerceIn(0, 100), false)

    if (countdownEndAt > System.currentTimeMillis()) {
      compat.setWhen(countdownEndAt).setUsesChronometer(true).setChronometerCountDown(true)
    }
    if (st.phase != TimerPhase.IDLE || sp.phase != TimerPhase.IDLE) {
      compat.addAction(0, toggleLabel, servicePendingIntent(toggleActionName, 11))
      compat.addAction(0, secondLabel, servicePendingIntent(secondActionName, 13))
    }
    return compat.build()
  }

  private fun postSimpleDoneNotification(title: String, body: String) {
    val openIntent = PendingIntent.getActivity(
      this,
      20,
      Intent(this, ChanghengHostActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notif = NotificationCompat.Builder(this, CHANNEL_DONE)
      .setSmallIcon(R.drawable.ic_stat_changheng)
      .setContentTitle(title)
      .setContentText(body)
      .setContentIntent(openIntent)
      .setAutoCancel(true)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .build()
    notificationManager.notify(NOTIF_DONE_ID, notif)
  }

  private fun servicePendingIntent(action: String, reqCode: Int): PendingIntent {
    val intent = Intent(this, FocusTimerService::class.java).apply { this.action = action }
    return PendingIntent.getService(
      this,
      reqCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun ensureChannels() {
    val en = resolveIsEnglish(currentSettings.lang)
    // Remove legacy channel that HyperOS may have elevated to IMPORTANCE_HIGH heads-up
    runCatching { notificationManager.deleteNotificationChannel(CHANNEL_LIVE_LEGACY) }
    notificationManager.createNotificationChannel(
      NotificationChannel(
        CHANNEL_LIVE,
        if (en) "Silent Timer Notification" else "静默计时通知",
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = if (en) "Quiet ongoing timer in notification shade and lock screen (no heads-up popups)" else "在通知栏和锁屏静默显示倒计时（不弹出桌面悬浮横幅）"
        setShowBadge(false)
        setSound(null, null)
        enableVibration(false)
        enableLights(false)
        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
      }
    )
    notificationManager.createNotificationChannel(
      NotificationChannel(
        CHANNEL_DONE,
        if (en) "Timer Completion Alerts" else "计时完成提醒",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = if (en) "Alerts when focus, break, or workout finishes" else "专注、休息或运动结束时发出提醒"
      }
    )
    notificationManager.createNotificationChannel(
      NotificationChannel(
        CHANNEL_REMIND,
        if (en) "Routine & Hydration Reminders" else "作息与喝水提醒",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = if (en) "Scheduled routine and hydration reminders" else "作息到点与定时喝水提醒"
      }
    )
  }
}
