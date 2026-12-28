package com.eric.changheng.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bilipure.music.R
import com.eric.changheng.ChanghengHostActivity
import com.eric.changheng.ChanghengRuntimeContainer
import com.eric.changheng.audio.UiSoundEngine
import com.eric.changheng.audio.UiSoundKind
import com.eric.changheng.data.AppIconManager
import com.eric.changheng.data.ChanghengRepository
import com.eric.changheng.data.DeepSeekAction
import com.eric.changheng.data.DeepSeekChatTurn
import com.eric.changheng.data.DeepSeekClient
import com.eric.changheng.data.DeepSeekResponse
import com.eric.changheng.data.DeviceCalendarManager
import com.eric.changheng.data.NoteMediaManager
import com.eric.changheng.data.XiaomiNotesImporter
import com.eric.changheng.haptics.HapticEngine
import com.eric.changheng.haptics.HapticStyle
import com.eric.changheng.model.AmbientPreset
import com.eric.changheng.model.AmbientSoundItem
import com.eric.changheng.model.AmbientTrackMix
import com.eric.changheng.model.AppLang
import com.eric.changheng.model.AppSettings
import com.eric.changheng.model.AppSkin
import com.eric.changheng.model.AppTab
import com.eric.changheng.model.CalendarEventItem
import com.eric.changheng.model.ChanghengPersistedState
import com.eric.changheng.model.DeviceCalendarInfo
import com.eric.changheng.model.FocusSession
import com.eric.changheng.model.MeSubTab
import com.eric.changheng.model.NoteFolder
import com.eric.changheng.model.NoteItem
import com.eric.changheng.model.NoteSortOrder
import com.eric.changheng.model.PlanSubTab
import com.eric.changheng.model.RoutineItem
import com.eric.changheng.model.RoutineKind
import com.eric.changheng.model.SportMode
import com.eric.changheng.model.SportRuntimeState
import com.eric.changheng.model.TaskBucket
import com.eric.changheng.model.TaskItem
import com.eric.changheng.model.ThemeMode
import com.eric.changheng.model.TimerMode
import com.eric.changheng.model.TimerPhase
import com.eric.changheng.model.TimerRuntimeState
import com.eric.changheng.model.WaterEntry
import com.eric.changheng.model.WorkoutRecord
import com.eric.changheng.service.FocusTimerService
import com.eric.changheng.ui.i18n.defaultRoutineLabel
import com.eric.changheng.ui.i18n.resolveIsEnglish
import com.eric.changheng.ui.i18n.sportTypeLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.UUID

data class PendingNoteShare(
  val title: String,
  val body: String,
)

@OptIn(FlowPreview::class)
class ChanghengViewModel(application: Application) : AndroidViewModel(application) {

  private val app = application
  private val appContainer = ChanghengRuntimeContainer.getOrCreate(application)
  private val repo: ChanghengRepository = appContainer.repository
  val calendarManager: DeviceCalendarManager = appContainer.calendarManager
  val noteMediaManager: NoteMediaManager = appContainer.noteMediaManager
  val deepSeekClient: DeepSeekClient = appContainer.deepSeekClient
  private val haptics: HapticEngine = appContainer.hapticEngine

  @Volatile private var builtInSounds: List<AmbientSoundItem> = ChanghengRepository.GENERATED_SOUNDS
  @Volatile private var isHydrated: Boolean = false
  @Volatile private var pendingDirtyState: ChanghengPersistedState? = null
  private val saveMutex = Mutex()
  private val persistQueue = MutableSharedFlow<ChanghengPersistedState>(replay = 1, extraBufferCapacity = 1)

  private val _persisted = MutableStateFlow(repo.readBootAppearanceSnapshot())
  val persisted: StateFlow<ChanghengPersistedState> = _persisted.asStateFlow()

  private val _autoBackups = MutableStateFlow<List<File>>(emptyList())
  val autoBackups: StateFlow<List<File>> = _autoBackups.asStateFlow()

  val timer: StateFlow<TimerRuntimeState> = FocusTimerService.runtime
  val sport: StateFlow<SportRuntimeState> = FocusTimerService.sport

  private val _allSounds = MutableStateFlow<List<AmbientSoundItem>>(ChanghengRepository.GENERATED_SOUNDS)
  val allSounds: StateFlow<List<AmbientSoundItem>> = _allSounds.asStateFlow()

  private val _selectedTab = MutableStateFlow(AppTab.NOW)
  val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

  private val _planSubTab = MutableStateFlow(PlanSubTab.TASKS)
  val planSubTab: StateFlow<PlanSubTab> = _planSubTab.asStateFlow()

  private val _meSubTab = MutableStateFlow(MeSubTab.STATS)
  val meSubTab: StateFlow<MeSubTab> = _meSubTab.asStateFlow()

  private val _calendarGranted = MutableStateFlow(calendarManager.hasPermission())
  val calendarGranted: StateFlow<Boolean> = _calendarGranted.asStateFlow()

  private val _calendars = MutableStateFlow<List<DeviceCalendarInfo>>(emptyList())
  val calendars: StateFlow<List<DeviceCalendarInfo>> = _calendars.asStateFlow()

  private val _todayCalendarEvents = MutableStateFlow<List<CalendarEventItem>>(emptyList())
  val todayCalendarEvents: StateFlow<List<CalendarEventItem>> = _todayCalendarEvents.asStateFlow()

  private val _calendarStatusText = MutableStateFlow("")
  val calendarStatusText: StateFlow<String> = _calendarStatusText.asStateFlow()

  private val _incomingSharedNote = MutableStateFlow<PendingNoteShare?>(null)
  val incomingSharedNote: StateFlow<PendingNoteShare?> = _incomingSharedNote.asStateFlow()

  private val _notesOpen = MutableStateFlow(false)
  val notesOpen: StateFlow<Boolean> = _notesOpen.asStateFlow()

  private val _pendingOpenNoteId = MutableStateFlow<String?>(null)
  val pendingOpenNoteId: StateFlow<String?> = _pendingOpenNoteId.asStateFlow()

  private val _deepSeekConfigVersion = MutableStateFlow(0)
  val deepSeekConfigVersion: StateFlow<Int> = _deepSeekConfigVersion.asStateFlow()

  private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val toast: SharedFlow<String> = _toast.asSharedFlow()

  init {
    // 1. Debounced serialized SQLite WAL writer (prevents slider/typing write-storms & race conditions)
    viewModelScope.launch(Dispatchers.IO) {
      persistQueue.debounce(220L).collectLatest { snapshot ->
        flushStateToDisk(snapshot)
      }
    }

    // 2. Async cold-start hydration on Dispatchers.IO (zero main-thread DB/JSON/assets disk I/O!)
    viewModelScope.launch {
      val (loadedState, loadedSounds, backups) = withContext(Dispatchers.IO) {
        Triple(repo.loadState(), repo.loadBuiltInSounds(), repo.listAutoBackups())
      }
      builtInSounds = loadedSounds
      _autoBackups.value = backups
      _persisted.value = loadedState
      isHydrated = true
      refreshSoundCatalog(loadedState)
      AppIconManager.setDesiredIcon(app, loadedState.settings.skin, loadedState.settings.iconFollow)
      FocusTimerService.initFromSettings(
        settings = loadedState.settings,
        cycleCount = loadedState.cycleCount,
        activeTask = loadedState.activeTask,
      )
      FocusTimerService.todayFocusMinutes = todayFocusMinutes(loadedState.sessions)
      if (loadedState.settings.residentBg) {
        FocusTimerService.dispatch(app, FocusTimerService.ACTION_START_RESIDENT)
      }
      refreshCalendarState()
      purgeExpiredTrashedNotes()
    }

    viewModelScope.launch {
      FocusTimerService.completedEvents.collect { ev ->
        if (ev.mode == TimerMode.FOCUS) {
          recordCompletedFocus(ev.durationMin, ev.taskLabel, ev.completedAtEpochMs)
        }
      }
    }
    viewModelScope.launch {
      FocusTimerService.completedWorkouts.collect { wk ->
        recordCompletedWorkout(wk.sportType, wk.sportMode, wk.durationMin, wk.completedAtEpochMs)
      }
    }
    // Periodic 20s check for routine alarms and water reminders
    viewModelScope.launch {
      while (isActive) {
        delay(20_000L)
        if (isHydrated) checkRoutinesAndWaterReminders()
      }
    }
  }

  private suspend fun flushStateToDisk(state: ChanghengPersistedState) {
    saveMutex.withLock {
      repo.saveState(state)
      if (pendingDirtyState === state) pendingDirtyState = null
    }
  }

  private fun isEn(): Boolean = resolveIsEnglish(_persisted.value.settings.lang)

  private fun t(zh: String, en: String): String = if (isEn()) en else zh

  private fun refreshSoundCatalog(state: ChanghengPersistedState) {
    val imported = repo.importedRecordsToItems(state.importedAudios)
    val merged = builtInSounds + imported
    _allSounds.value = merged
    FocusTimerService.soundCatalog = merged.associateBy { it.id }
    FocusTimerService.currentSettings = state.settings
    FocusTimerService.todayFocusMinutes = todayFocusMinutes(state.sessions)
  }

  private fun mutate(transform: (ChanghengPersistedState) -> ChanghengPersistedState) {
    val next = transform(_persisted.value)
    _persisted.value = next
    pendingDirtyState = next
    refreshSoundCatalog(next)
    persistQueue.tryEmit(next)
  }

  fun haptic(style: HapticStyle = HapticStyle.TICK) {
    val s = _persisted.value.settings
    val isAlert = style == HapticStyle.COMPLETE || style == HapticStyle.ALARM
    val enabled = if (isAlert) s.vibrate else s.haptics
    val level = if (isAlert) s.vibeLevel else s.hapticLevel
    haptics.perform(style, enabled, level)
  }

  fun uiTone(kind: UiSoundKind) {
    val s = _persisted.value.settings
    val enabled = when (kind) {
      UiSoundKind.PAGE, UiSoundKind.CONFIRM -> s.uiSound
      else -> s.sound
    }
    UiSoundEngine.play(kind, enabled)
  }

  fun tryHapticPattern(style: HapticStyle) {
    val s = _persisted.value.settings
    val level = if (style == HapticStyle.COMPLETE || style == HapticStyle.ALARM) s.vibeLevel else s.hapticLevel
    haptics.perform(style, true, level.coerceAtLeast(15))
  }

  // ---------- Navigation ----------

  fun selectTab(tab: AppTab) {
    if (_selectedTab.value == tab) return
    haptic(HapticStyle.TICK)
    uiTone(UiSoundKind.PAGE)
    _selectedTab.value = tab
    if (tab == AppTab.PLAN && _planSubTab.value == PlanSubTab.ROUTINE) {
      refreshCalendarState()
    }
  }

  fun selectPlanSubTab(sub: PlanSubTab) {
    if (_planSubTab.value == sub) return
    haptic(HapticStyle.TICK)
    uiTone(UiSoundKind.PAGE)
    _planSubTab.value = sub
    if (sub == PlanSubTab.ROUTINE) refreshCalendarState()
  }

  fun selectMeSubTab(sub: MeSubTab) {
    if (_meSubTab.value == sub) return
    haptic(HapticStyle.TICK)
    uiTone(UiSoundKind.PAGE)
    _meSubTab.value = sub
  }

  fun jumpToTasks() {
    haptic(HapticStyle.TICK)
    uiTone(UiSoundKind.PAGE)
    _selectedTab.value = AppTab.PLAN
    _planSubTab.value = PlanSubTab.TASKS
  }

  // ---------- Focus Timer ----------

  fun toggleStartPause() {
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    if (timer.value.phase == TimerPhase.RUNNING) {
      FocusTimerService.dispatch(app, FocusTimerService.ACTION_PAUSE)
    } else {
      FocusTimerService.dispatch(app, FocusTimerService.ACTION_START)
    }
  }

  fun resetTimer() {
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    FocusTimerService.dispatch(app, FocusTimerService.ACTION_RESET)
  }

  fun skipTimer() {
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    FocusTimerService.dispatch(app, FocusTimerService.ACTION_SKIP)
  }

  fun extendFiveMinutes() {
    haptic(HapticStyle.TICK)
    uiTone(UiSoundKind.PAGE)
    FocusTimerService.dispatch(app, FocusTimerService.ACTION_EXTEND)
    _toast.tryEmit(t("已延长 5 分钟", "Extended by 5 min"))
  }

  fun switchMode(mode: TimerMode) {
    if (timer.value.mode == mode) return
    haptic(HapticStyle.TICK)
    uiTone(UiSoundKind.PAGE)
    FocusTimerService.dispatch(app, FocusTimerService.ACTION_SET_MODE) {
      putExtra(FocusTimerService.EXTRA_MODE, mode.name)
    }
  }

  fun adjustCurrentDuration(minutes: Int) {
    val clamped = minutes.coerceIn(1, 180)
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    FocusTimerService.dispatch(app, FocusTimerService.ACTION_SET_DURATION) {
      putExtra(FocusTimerService.EXTRA_MINUTES, clamped)
    }
    _toast.tryEmit(t("当前时长已调整为 $clamped 分钟", "Duration updated to $clamped min"))
  }

  fun updateActiveTask(task: String) {
    val trimmed = task.take(40)
    FocusTimerService.updateRuntimeTask(trimmed)
    mutate { it.copy(activeTask = trimmed) }
  }

  fun pickRecentTask(tag: String) {
    haptic(HapticStyle.TICK)
    updateActiveTask(tag)
  }

  fun startFocusForTask(task: TaskItem) {
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    updateActiveTask(task.title)
    _selectedTab.value = AppTab.NOW
    if (timer.value.mode != TimerMode.FOCUS) {
      FocusTimerService.dispatch(app, FocusTimerService.ACTION_SET_MODE) {
        putExtra(FocusTimerService.EXTRA_MODE, TimerMode.FOCUS.name)
      }
    }
    if (timer.value.phase != TimerPhase.RUNNING) {
      FocusTimerService.dispatch(app, FocusTimerService.ACTION_START)
    }
    _toast.tryEmit(t("开始专注：${task.title}", "Focusing: ${task.title}"))
  }

  private fun recordCompletedFocus(durationMin: Int, taskLabel: String, endedAt: Long) {
    val cleanTask = taskLabel.trim()
    val session = FocusSession(
      id = "s-$endedAt-${UUID.randomUUID().toString().take(4)}",
      startedAt = endedAt - durationMin * 60_000L,
      endedAt = endedAt,
      durationMin = durationMin,
      task = cleanTask,
    )
    mutate { st ->
      val nextRecent = if (cleanTask.isNotEmpty()) {
        (listOf(cleanTask) + st.recentTasks.filter { it != cleanTask }).take(8)
      } else st.recentTasks
      val nextTasks = if (cleanTask.isNotEmpty()) {
        st.tasks.map { t ->
          if (!t.completed && t.title == cleanTask) t.copy(donePomodoros = t.donePomodoros + 1) else t
        }
      } else st.tasks
      st.copy(
        sessions = listOf(session) + st.sessions,
        tasks = nextTasks,
        recentTasks = nextRecent,
        cycleCount = st.cycleCount + 1,
      )
    }
  }

  // ---------- Sport Timer ----------

  fun setSportMode(mode: SportMode) {
    haptic(HapticStyle.TICK)
    uiTone(UiSoundKind.PAGE)
    FocusTimerService.dispatch(app, FocusTimerService.ACTION_SPORT_CONFIG) {
      putExtra(FocusTimerService.EXTRA_SPORT_MODE, mode.name)
      putExtra(FocusTimerService.EXTRA_MINUTES, _persisted.value.settings.workoutMin)
    }
  }

  fun setSportType(type: String) {
    haptic(HapticStyle.TICK)
    FocusTimerService.dispatch(app, FocusTimerService.ACTION_SPORT_CONFIG) {
      putExtra(FocusTimerService.EXTRA_SPORT_TYPE, type)
    }
  }

  fun updateSportConfig(durationMin: Int? = null, workSec: Int? = null, restSec: Int? = null, rounds: Int? = null) {
    haptic(HapticStyle.TICK)
    val cur = sport.value
    FocusTimerService.dispatch(app, FocusTimerService.ACTION_SPORT_CONFIG) {
      putExtra(FocusTimerService.EXTRA_MINUTES, durationMin ?: cur.durationMin)
      putExtra(FocusTimerService.EXTRA_WORK_SEC, workSec ?: cur.intervalWorkSec)
      putExtra(FocusTimerService.EXTRA_REST_SEC, restSec ?: cur.intervalRestSec)
      putExtra(FocusTimerService.EXTRA_ROUNDS, rounds ?: cur.intervalRounds)
    }
  }

  fun toggleSportStartPause() {
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    if (sport.value.phase == TimerPhase.RUNNING) {
      FocusTimerService.dispatch(app, FocusTimerService.ACTION_SPORT_PAUSE)
    } else {
      FocusTimerService.dispatch(app, FocusTimerService.ACTION_SPORT_START)
    }
  }

  fun resetSport() {
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    FocusTimerService.dispatch(app, FocusTimerService.ACTION_SPORT_RESET)
  }

  fun finishSport() {
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    FocusTimerService.dispatch(app, FocusTimerService.ACTION_SPORT_FINISH)
  }

  private fun recordCompletedWorkout(type: String, mode: SportMode, durationMin: Int, ts: Long) {
    val rec = WorkoutRecord(
      id = "wk-$ts-${UUID.randomUUID().toString().take(4)}",
      timestamp = ts,
      durationMin = durationMin,
      type = type,
      mode = mode.name.lowercase(),
    )
    mutate { it.copy(workouts = listOf(rec) + it.workouts) }
    val spName = sportTypeLabel(type, isEn())
    _toast.tryEmit(t("已记录运动：$type $durationMin 分钟", "Logged workout: $spName · $durationMin min"))
  }

  // ---------- Ambient Mixer ----------

  fun toggleAmbientTrack(soundId: String) {
    val curMix = _persisted.value.settings.ambientMix
    val exists = curMix.any { it.id == soundId }
    if (!exists && curMix.size >= ChanghengRepository.MAX_TRACKS) {
      _toast.tryEmit(t("最多同时混合 4 个声音，请先移除一个", "Up to 4 sounds can be mixed at once"))
      return
    }
    haptic(HapticStyle.TICK)
    val nextMix = if (exists) curMix.filterNot { it.id == soundId } else curMix + AmbientTrackMix(soundId, 80)
    updateSettings { it.copy(ambientMix = nextMix) }
    if (nextMix.isEmpty() && timer.value.isPreviewingAmbient) {
      FocusTimerService.dispatch(app, FocusTimerService.ACTION_STOP_PREVIEW)
    } else {
      FocusTimerService.dispatch(app, FocusTimerService.ACTION_SYNC_AUDIO)
    }
  }

  fun setTrackVolume(soundId: String, volume: Int) {
    val v = volume.coerceIn(0, 100)
    updateSettings { s ->
      s.copy(ambientMix = s.ambientMix.map { if (it.id == soundId) it.copy(volume = v) else it })
    }
    FocusTimerService.dispatch(app, FocusTimerService.ACTION_SYNC_AUDIO)
  }

  fun setMasterVolume(volume: Int) {
    val v = volume.coerceIn(10, 100)
    updateSettings { it.copy(noiseVol = v) }
    FocusTimerService.dispatch(app, FocusTimerService.ACTION_SYNC_AUDIO)
  }

  fun clearAmbientMix() {
    haptic(HapticStyle.CLICK)
    updateSettings { it.copy(ambientMix = emptyList()) }
    FocusTimerService.dispatch(app, FocusTimerService.ACTION_STOP_PREVIEW)
    FocusTimerService.dispatch(app, FocusTimerService.ACTION_SYNC_AUDIO)
    _toast.tryEmit(t("混音已清空", "Mix cleared"))
  }

  fun toggleAmbientPreview() {
    haptic(HapticStyle.CLICK)
    if (timer.value.isPreviewingAmbient) {
      FocusTimerService.dispatch(app, FocusTimerService.ACTION_STOP_PREVIEW)
      return
    }
    if (_persisted.value.settings.ambientMix.isEmpty()) {
      _toast.tryEmit(t("请先选择至少一个声音", "Select at least one sound first"))
      return
    }
    FocusTimerService.dispatch(app, FocusTimerService.ACTION_PREVIEW_AMBIENT)
  }

  fun savePreset(rawName: String) {
    val mix = _persisted.value.settings.ambientMix
    if (mix.isEmpty()) {
      _toast.tryEmit(t("请先选择至少一个声音再保存预设", "Select at least one sound to save a preset"))
      return
    }
    val lookup = _allSounds.value.associateBy { it.id }
    val firstItem = lookup[mix.first().id]
    val fallbackName = firstItem?.let { if (isEn() && it.nameEn.isNotBlank()) it.nameEn else it.name } ?: t("我的混音", "My Mix")
    val name = rawName.trim().take(24).ifEmpty { fallbackName }
    val preset = AmbientPreset(
      id = "pre-${System.currentTimeMillis()}",
      name = name,
      masterVolume = _persisted.value.settings.noiseVol,
      layers = mix,
    )
    haptic(HapticStyle.CLICK)
    mutate { it.copy(presets = listOf(preset) + it.presets) }
    _toast.tryEmit(t("预设已保存", "Preset saved"))
  }

  fun applyPreset(preset: AmbientPreset) {
    haptic(HapticStyle.CLICK)
    val catalogIds = _allSounds.value.map { it.id }.toSet()
    val validLayers = preset.layers.filter { it.id in catalogIds }.take(ChanghengRepository.MAX_TRACKS)
    updateSettings { it.copy(ambientMix = validLayers, noiseVol = preset.masterVolume.coerceIn(10, 100)) }
    FocusTimerService.dispatch(app, FocusTimerService.ACTION_SYNC_AUDIO)
    _toast.tryEmit(t("已加载预设：${preset.name}", "Loaded preset: ${preset.name}"))
  }

  fun deletePreset(presetId: String) {
    haptic(HapticStyle.TICK)
    mutate { it.copy(presets = it.presets.filterNot { p -> p.id == presetId }) }
    _toast.tryEmit(t("已删除预设", "Preset deleted"))
  }

  fun importLocalAudioUris(uris: List<Uri>) {
    if (uris.isEmpty()) return
    _toast.tryEmit(t("正在导入音频…", "Importing audio..."))
    viewModelScope.launch {
      var okCount = 0
      var lastErr: String? = null
      var currentList = _persisted.value.importedAudios
      for (uri in uris) {
        val result = withContext(Dispatchers.IO) { repo.importAudioUri(uri, currentList) }
        result.onSuccess { rec ->
          currentList = listOf(rec) + currentList
          okCount++
        }.onFailure { err ->
          lastErr = err.message ?: t("导入失败", "Import failed")
        }
      }
      if (okCount > 0) mutate { it.copy(importedAudios = currentList) }
      _toast.tryEmit(
        when {
          okCount > 0 && lastErr == null -> t("已导入 $okCount 个本地音频", "Imported $okCount audio file(s)")
          okCount > 0 && lastErr != null -> t("已导入 $okCount 个 · $lastErr", "Imported $okCount · $lastErr")
          else -> lastErr ?: t("导入失败", "Import failed")
        }
      )
    }
  }

  fun deleteImportedAudio(soundId: String) {
    val rec = _persisted.value.importedAudios.find { it.id == soundId } ?: return
    haptic(HapticStyle.TICK)
    FocusTimerService.dispatch(app, FocusTimerService.ACTION_EVICT_SOUND) {
      putExtra(FocusTimerService.EXTRA_SOUND_ID, soundId)
    }
    viewModelScope.launch(Dispatchers.IO) { repo.deleteImportedFile(rec) }
    mutate { st ->
      st.copy(
        importedAudios = st.importedAudios.filterNot { it.id == soundId },
        settings = st.settings.copy(ambientMix = st.settings.ambientMix.filterNot { it.id == soundId }),
      )
    }
    _toast.tryEmit(t("已删除本地音频", "Local audio deleted"))
  }

  fun totalImportedBytes(): Long = repo.totalImportedBytes(_persisted.value.importedAudios)

  // ---------- Tasks ----------

  fun addTask(title: String, estPomodoros: Int, bucket: TaskBucket) {
    val clean = title.trim().take(60)
    if (clean.isEmpty()) return
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    val dk = when (bucket) {
      TaskBucket.TOMORROW -> ChanghengRepository.tomorrowDateKey()
      else -> ChanghengRepository.todayDateKey()
    }
    val item = TaskItem(
      id = "t-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(4)}",
      title = clean,
      estPomodoros = estPomodoros.coerceIn(1, 16),
      bucket = bucket,
      dateKey = dk,
    )
    mutate { it.copy(tasks = listOf(item) + it.tasks) }
    maybeAutoSyncCalendar()
  }

  fun updateTask(taskId: String, newTitle: String, newEst: Int, newBucket: TaskBucket) {
    val clean = newTitle.trim().take(60)
    if (clean.isEmpty()) return
    haptic(HapticStyle.CLICK)
    val dk = if (newBucket == TaskBucket.TOMORROW) ChanghengRepository.tomorrowDateKey() else ChanghengRepository.todayDateKey()
    mutate { st ->
      st.copy(tasks = st.tasks.map {
        if (it.id == taskId) it.copy(title = clean, estPomodoros = newEst.coerceIn(1, 16), bucket = newBucket, dateKey = dk) else it
      })
    }
    maybeAutoSyncCalendar()
  }

  fun toggleTaskDone(taskId: String) {
    haptic(HapticStyle.TOGGLE)
    val today = ChanghengRepository.todayDateKey()
    mutate { st ->
      st.copy(tasks = st.tasks.map {
        if (it.id == taskId) {
          val nextDone = !it.completed
          it.copy(completed = nextDone, completedDateKey = if (nextDone) today else "")
        } else it
      })
    }
    maybeAutoSyncCalendar()
  }

  fun deleteTask(taskId: String) {
    haptic(HapticStyle.TICK)
    mutate { st -> st.copy(tasks = st.tasks.filterNot { it.id == taskId }) }
    maybeAutoSyncCalendar()
  }

  fun reorderTask(fromId: String, toId: String) {
    if (fromId == toId) return
    haptic(HapticStyle.TICK)
    mutate { st ->
      val list = st.tasks.toMutableList()
      val fromIdx = list.indexOfFirst { it.id == fromId }
      val toIdx = list.indexOfFirst { it.id == toId }
      if (fromIdx < 0 || toIdx < 0) return@mutate st
      val item = list.removeAt(fromIdx)
      list.add(toIdx, item)
      st.copy(tasks = list)
    }
  }

  fun bulkCompleteTasks(taskIds: List<String>) {
    if (taskIds.isEmpty()) return
    val idSet = taskIds.toSet()
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    val today = ChanghengRepository.todayDateKey()
    mutate { st ->
      st.copy(tasks = st.tasks.map { t ->
        if (t.id in idSet && !t.completed) t.copy(completed = true, completedDateKey = today) else t
      })
    }
    maybeAutoSyncCalendar()
    _toast.tryEmit(t("已完成 ${idSet.size} 项任务", "Completed ${idSet.size} tasks"))
  }

  // ---------- Routines & System Calendar ----------

  fun saveRoutine(existingId: String?, name: String, time: String, kind: RoutineKind, days: List<Int>) {
    val clean = name.trim().take(30)
    if (clean.isEmpty()) return
    val validDays = days.distinct().filter { it in 0..6 }.ifEmpty { listOf(0, 1, 2, 3, 4, 5, 6) }
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    mutate { st ->
      val nextList = if (existingId == null) {
        st.routines + RoutineItem(
          id = "r-${System.currentTimeMillis()}",
          name = clean,
          time = time,
          kind = kind,
          days = validDays,
          enabled = true,
        )
      } else {
        st.routines.map {
          if (it.id == existingId) it.copy(name = clean, time = time, kind = kind, days = validDays) else it
        }
      }
      st.copy(routines = nextList.sortedBy { it.time })
    }
    maybeAutoSyncCalendar()
    _toast.tryEmit(if (existingId == null) t("已添加作息：$clean", "Routine added: $clean") else t("作息已更新", "Routine updated"))
  }

  fun toggleRoutineEnabled(id: String, enabled: Boolean) {
    haptic(HapticStyle.TOGGLE)
    mutate { st ->
      st.copy(routines = st.routines.map { if (it.id == id) it.copy(enabled = enabled) else it })
    }
    maybeAutoSyncCalendar()
  }

  fun deleteRoutine(id: String) {
    haptic(HapticStyle.TICK)
    mutate { st -> st.copy(routines = st.routines.filterNot { it.id == id }) }
    maybeAutoSyncCalendar()
    _toast.tryEmit(t("已删除作息", "Routine deleted"))
  }

  fun startFromRoutine(r: RoutineItem) {
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    when (r.kind) {
      RoutineKind.FOCUS -> {
        updateActiveTask(defaultRoutineLabel(r.name, isEn()))
        _selectedTab.value = AppTab.NOW
        FocusTimerService.dispatch(app, FocusTimerService.ACTION_SET_MODE) {
          putExtra(FocusTimerService.EXTRA_MODE, TimerMode.FOCUS.name)
        }
        FocusTimerService.dispatch(app, FocusTimerService.ACTION_START)
      }
      RoutineKind.SPORT -> {
        _selectedTab.value = AppTab.WELLNESS
        FocusTimerService.dispatch(app, FocusTimerService.ACTION_SPORT_START)
      }
      RoutineKind.NORMAL -> Unit
    }
  }

  fun refreshCalendarState() {
    val granted = calendarManager.hasPermission()
    _calendarGranted.value = granted
    if (!granted) {
      _calendars.value = emptyList()
      _todayCalendarEvents.value = emptyList()
      _calendarStatusText.value = t("未授权系统日历", "System calendar permission not granted")
      return
    }
    viewModelScope.launch(Dispatchers.IO) {
      val list = calendarManager.listWritableCalendars()
      _calendars.value = list
      var selId = _persisted.value.settings.selectedCalendarId
      if (selId <= 0L && list.isNotEmpty()) {
        selId = list.first().id
        updateSettings { it.copy(selectedCalendarId = selId) }
      }
      if (selId > 0L && _persisted.value.settings.calendarShow) {
        _todayCalendarEvents.value = calendarManager.loadTodayEvents(selId)
      } else {
        _todayCalendarEvents.value = emptyList()
      }
      _calendarStatusText.value = if (list.isEmpty()) t("未找到可写系统日历", "No writable system calendar found")
      else t("已连接系统日历（${list.size} 个可选）", "Calendar connected (${list.size} available)")
    }
  }

  fun selectCalendar(calId: Long) {
    haptic(HapticStyle.TICK)
    updateSettings { it.copy(selectedCalendarId = calId, calendarSync = false) }
    refreshCalendarState()
  }

  fun syncCalendarNow() {
    val st = _persisted.value
    val calId = st.settings.selectedCalendarId
    if (!calendarManager.hasPermission() || calId <= 0L) {
      _toast.tryEmit(t("请先在设置中授权并选择目标日历", "Grant permission and pick a calendar in Settings first"))
      return
    }
    viewModelScope.launch(Dispatchers.IO) {
      val res = calendarManager.syncRoutinesAndTasks(calId, st.routines, st.tasks, st.settings)
      res.onSuccess { count ->
        _calendarStatusText.value = t("已同步 $count 条常恒日程到系统日历", "Synced $count events to system calendar")
        if (st.settings.calendarShow) {
          _todayCalendarEvents.value = calendarManager.loadTodayEvents(calId)
        }
        _toast.tryEmit(t("已同步 $count 条日程到系统日历", "Synced $count events to calendar"))
      }.onFailure { err ->
        val fallback = t("日历同步失败", "Calendar sync failed")
        _calendarStatusText.value = err.message ?: fallback
        _toast.tryEmit(err.message ?: fallback)
      }
    }
  }

  private fun maybeAutoSyncCalendar() {
    val s = _persisted.value.settings
    if (s.calendarSync && s.selectedCalendarId > 0L && calendarManager.hasPermission()) {
      viewModelScope.launch(Dispatchers.IO) {
        val st = _persisted.value
        calendarManager.syncRoutinesAndTasks(s.selectedCalendarId, st.routines, st.tasks, st.settings)
        if (s.calendarShow) {
          _todayCalendarEvents.value = calendarManager.loadTodayEvents(s.selectedCalendarId)
        }
      }
    }
  }

  // ---------- Notes & Xiaomi Notes Share ----------

  fun openNotesScreen() {
    if (_notesOpen.value) return
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.PAGE)
    _notesOpen.value = true
  }

  fun closeNotesScreen() {
    if (!_notesOpen.value) return
    haptic(HapticStyle.TICK)
    _notesOpen.value = false
  }

  fun openNoteById(noteId: String) {
    _notesOpen.value = true
    _pendingOpenNoteId.value = noteId
  }

  fun consumePendingOpenNoteId() {
    _pendingOpenNoteId.value = null
  }

  fun pinNoteToHomeScreen(note: NoteItem) {
    haptic(HapticStyle.CLICK)
    val saved = if (note.id.isBlank()) saveFullNote(note) ?: return else note
    val label = saved.title.trim().ifBlank { t("常恒笔记", "Changheng Note") }.take(18)
    val launchIntent = Intent(app, ChanghengHostActivity::class.java).apply {
      action = Intent.ACTION_VIEW
      putExtra(ChanghengHostActivity.EXTRA_OPEN_NOTE_ID, saved.id)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
    val shortcut = ShortcutInfoCompat.Builder(app, "note-${saved.id}")
      .setShortLabel(label)
      .setLongLabel(label)
      .setIcon(IconCompat.createWithResource(app, R.mipmap.ic_launcher))
      .setIntent(launchIntent)
      .build()
    val supported = runCatching { ShortcutManagerCompat.isRequestPinShortcutSupported(app) }.getOrDefault(false)
    if (!supported) {
      _toast.tryEmit(t("当前桌面不支持创建快捷方式", "Launcher does not support pinned shortcuts"))
      return
    }
    val ok = runCatching { ShortcutManagerCompat.requestPinShortcut(app, shortcut, null) }.getOrDefault(false)
    _toast.tryEmit(
      if (ok) t("已请求发送到桌面：$label", "Sent to Home screen: $label")
      else t("未能发送到桌面，请在系统权限中允许“桌面快捷方式”", "Enable Home screen shortcuts in system settings")
    )
  }

  fun emitNoteToast(zh: String, en: String) {
    _toast.tryEmit(t(zh, en))
  }

  fun handleIncomingSharedText(subject: String?, text: String?) {
    val cleanBody = text.orEmpty().trim()
    if (cleanBody.isEmpty()) return
    val cleanTitle = subject.orEmpty().trim().ifEmpty { cleanBody.lines().firstOrNull().orEmpty().take(24) }
    _incomingSharedNote.value = PendingNoteShare(cleanTitle, cleanBody)
    _notesOpen.value = true
    _toast.tryEmit(t("已收到分享文字，请确认保存笔记", "Shared text received — confirm to save note"))
  }

  fun consumeIncomingSharedNote() {
    _incomingSharedNote.value = null
  }

  fun saveNote(existingId: String?, title: String, body: String): NoteItem? {
    val cleanTitle = title.trim().take(120).ifEmpty { t("无标题笔记", "Untitled Note") }
    val cleanBody = body.trim().take(20_000)
    if (title.isBlank() && cleanBody.isBlank()) {
      _toast.tryEmit(t("笔记内容不能为空", "Note cannot be empty"))
      return null
    }
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    val now = System.currentTimeMillis()
    val saved = if (existingId == null) {
      NoteItem(id = "n-$now", title = cleanTitle, body = cleanBody, updatedAt = now, createdAt = now)
    } else {
      val old = _persisted.value.notes.find { it.id == existingId }
      NoteItem(id = existingId, title = cleanTitle, body = cleanBody, updatedAt = now, createdAt = old?.createdAt ?: now)
    }
    mutate { st ->
      val others = st.notes.filterNot { it.id == saved.id }
      st.copy(notes = listOf(saved) + others)
    }
    _toast.tryEmit(t("笔记已保存", "Note saved"))
    return saved
  }

  fun deleteNote(noteId: String) {
    moveNoteToTrash(noteId)
  }

  private fun purgeExpiredTrashedNotes() {
    val cutoff = System.currentTimeMillis() - 30L * 86_400_000L
    val expired = _persisted.value.notes.filter { (it.deletedAt ?: Long.MAX_VALUE) < cutoff }
    if (expired.isEmpty()) return
    val expiredIds = expired.map { it.id }.toSet()
    viewModelScope.launch(Dispatchers.IO) {
      expired.forEach { n ->
        n.images.forEach { noteMediaManager.deleteImageFile(it.fileName) }
        n.audios.forEach { noteMediaManager.deleteAudioFile(it.fileName) }
      }
    }
    mutate { st -> st.copy(notes = st.notes.filterNot { it.id in expiredIds }) }
  }

  fun toggleNoteGridView() {
    haptic(HapticStyle.TICK)
    mutate { st -> st.copy(noteGridView = !st.noteGridView) }
  }

  fun setNoteSortOrder(order: NoteSortOrder) {
    haptic(HapticStyle.TICK)
    mutate { st -> st.copy(noteSortOrder = order) }
    _toast.tryEmit(
      if (order == NoteSortOrder.CREATED) t("已切换为按创建时间排序", "Sorted by creation date")
      else t("已切换为按修改时间排序", "Sorted by last modified")
    )
  }

  fun moveNotesToFolder(noteIds: List<String>, folderId: String) {
    if (noteIds.isEmpty()) return
    val idSet = noteIds.toSet()
    haptic(HapticStyle.CLICK)
    mutate { st ->
      st.copy(notes = st.notes.map { if (it.id in idSet) it.copy(folderId = folderId) else it })
    }
    _toast.tryEmit(t("已移动 ${idSet.size} 条笔记", "Moved ${idSet.size} note(s)"))
  }

  fun batchMoveNotesToTrash(noteIds: List<String>) {
    if (noteIds.isEmpty()) return
    val idSet = noteIds.toSet()
    val now = System.currentTimeMillis()
    haptic(HapticStyle.CLICK)
    mutate { st ->
      st.copy(notes = st.notes.map {
        if (it.id in idSet) it.copy(deletedAt = now, pinned = false) else it
      })
    }
    _toast.tryEmit(t("已将 ${idSet.size} 条笔记移入最近删除", "Moved ${idSet.size} note(s) to Trash"))
  }

  fun batchPinNotes(noteIds: List<String>) {
    if (noteIds.isEmpty()) return
    val idSet = noteIds.toSet()
    haptic(HapticStyle.TOGGLE)
    val allPinned = _persisted.value.notes.filter { it.id in idSet }.all { it.pinned }
    mutate { st ->
      st.copy(notes = st.notes.map { if (it.id in idSet) it.copy(pinned = !allPinned) else it })
    }
    _toast.tryEmit(if (allPinned) t("已取消置顶", "Unpinned selected") else t("已置顶 ${idSet.size} 条笔记", "Pinned ${idSet.size} note(s)"))
  }

  // ---------- DeepSeek AI Integration ----------

  fun saveDeepSeekConfig(apiKey: String, baseUrl: String, model: String) {
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    deepSeekClient.saveApiKey(apiKey)
    updateSettings {
      it.copy(
        deepSeekBaseUrl = baseUrl.ifBlank { DeepSeekClient.DEFAULT_BASE_URL },
        deepSeekModel = model.ifBlank { DeepSeekClient.DEFAULT_MODEL },
      )
    }
    _deepSeekConfigVersion.value++
    _toast.tryEmit(
      if (apiKey.isBlank()) t("已清空 DeepSeek API Key", "DeepSeek API key cleared")
      else t("DeepSeek API 配置已保存", "DeepSeek API config saved")
    )
  }

  fun setDeepSeekModel(model: String) {
    haptic(HapticStyle.TICK)
    updateSettings { it.copy(deepSeekModel = model) }
    _deepSeekConfigVersion.value++
    _toast.tryEmit(t("已切换模型：$model", "Switched model: $model"))
  }

  suspend fun testDeepSeekConnection(baseUrl: String, apiKey: String, model: String): Result<DeepSeekResponse> {
    return withContext(Dispatchers.IO) {
      deepSeekClient.testConnection(baseUrl, apiKey, model, isEn())
    }
  }

  suspend fun runDeepSeekNoteAction(
    action: DeepSeekAction,
    noteTitle: String,
    noteBody: String,
    customPrompt: String,
  ): Result<DeepSeekResponse> {
    val s = _persisted.value.settings
    return withContext(Dispatchers.IO) {
      deepSeekClient.runNoteAction(
        baseUrl = s.deepSeekBaseUrl,
        model = s.deepSeekModel,
        action = action,
        noteTitle = noteTitle,
        noteBody = noteBody,
        customPrompt = customPrompt,
        isEnglish = isEn(),
      )
    }
  }

  suspend fun runDeepSeekNoteChat(
    noteTitle: String,
    noteBody: String,
    history: List<DeepSeekChatTurn>,
    userMessage: String,
  ): Result<DeepSeekResponse> {
    val s = _persisted.value.settings
    return withContext(Dispatchers.IO) {
      deepSeekClient.runNoteChat(
        baseUrl = s.deepSeekBaseUrl,
        model = s.deepSeekModel,
        noteTitle = noteTitle,
        noteBody = noteBody,
        history = history,
        userMessage = userMessage,
        isEnglish = isEn(),
      )
    }
  }

  fun saveFullNote(note: NoteItem): NoteItem? {
    val hasAny = note.title.isNotBlank() ||
      note.body.isNotBlank() ||
      note.checklist.isNotEmpty() ||
      note.images.isNotEmpty() ||
      note.audios.isNotEmpty() ||
      note.mindMap != null
    if (!hasAny) {
      _toast.tryEmit(t("笔记内容不能为空", "Note cannot be empty"))
      return null
    }
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    val now = System.currentTimeMillis()
    val existing = if (note.id.isNotBlank()) _persisted.value.notes.find { it.id == note.id } else null
    val finalId = note.id.ifBlank { "n-$now-${UUID.randomUUID().toString().take(4)}" }
    val cleanTitle = note.title.trim().take(120).ifEmpty {
      note.body.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.removePrefix("#")?.trim()?.take(28)
        ?: note.checklist.firstOrNull()?.text?.take(28)
        ?: t("无标题笔记", "Untitled Note")
    }
    val saved = note.copy(
      id = finalId,
      title = cleanTitle,
      body = note.body.take(40_000),
      updatedAt = now,
      createdAt = existing?.createdAt ?: note.createdAt.takeIf { it > 0L } ?: now,
      deletedAt = null,
    )
    mutate { st ->
      val others = st.notes.filterNot { it.id == saved.id }
      st.copy(notes = listOf(saved) + others)
    }
    return saved
  }

  fun togglePinNote(noteId: String) {
    haptic(HapticStyle.TOGGLE)
    val wasPinned = _persisted.value.notes.find { it.id == noteId }?.pinned == true
    mutate { st ->
      st.copy(notes = st.notes.map { if (it.id == noteId) it.copy(pinned = !it.pinned) else it })
    }
    _toast.tryEmit(if (wasPinned) t("已取消置顶", "Unpinned") else t("已置顶笔记", "Note pinned"))
  }

  fun moveNoteToTrash(noteId: String) {
    haptic(HapticStyle.TICK)
    val now = System.currentTimeMillis()
    mutate { st ->
      st.copy(notes = st.notes.map {
        if (it.id == noteId) it.copy(deletedAt = now, pinned = false) else it
      })
    }
    _toast.tryEmit(t("已移入回收站（保留 30 天）", "Moved to Trash (kept 30 days)"))
  }

  fun restoreNoteFromTrash(noteId: String) {
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    mutate { st ->
      st.copy(notes = st.notes.map {
        if (it.id == noteId) it.copy(deletedAt = null, updatedAt = System.currentTimeMillis()) else it
      })
    }
    _toast.tryEmit(t("已从回收站恢复", "Note restored"))
  }

  fun permanentlyDeleteNote(noteId: String) {
    val target = _persisted.value.notes.find { it.id == noteId } ?: return
    haptic(HapticStyle.HEAVY)
    viewModelScope.launch(Dispatchers.IO) {
      target.images.forEach { noteMediaManager.deleteImageFile(it.fileName) }
      target.audios.forEach { noteMediaManager.deleteAudioFile(it.fileName) }
    }
    mutate { st -> st.copy(notes = st.notes.filterNot { it.id == noteId }) }
    _toast.tryEmit(t("已彻底删除笔记", "Note permanently deleted"))
  }

  fun emptyNotesTrash() {
    val trashed = _persisted.value.notes.filter { it.deletedAt != null }
    if (trashed.isEmpty()) return
    haptic(HapticStyle.HEAVY)
    viewModelScope.launch(Dispatchers.IO) {
      trashed.forEach { n ->
        n.images.forEach { noteMediaManager.deleteImageFile(it.fileName) }
        n.audios.forEach { noteMediaManager.deleteAudioFile(it.fileName) }
      }
    }
    mutate { st -> st.copy(notes = st.notes.filter { it.deletedAt == null }) }
    _toast.tryEmit(t("已清空回收站（${trashed.size} 条）", "Emptied trash (${trashed.size} notes)"))
  }

  fun createNoteFolder(name: String) {
    val clean = name.trim().take(20)
    if (clean.isEmpty()) return
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    val folder = NoteFolder(
      id = "fld-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(4)}",
      name = clean,
    )
    mutate { st -> st.copy(noteFolders = st.noteFolders + folder) }
    _toast.tryEmit(t("已新建文件夹：$clean", "Folder created: $clean"))
  }

  fun togglePinNoteFolder(folderId: String) {
    haptic(HapticStyle.TOGGLE)
    val wasPinned = _persisted.value.noteFolders.find { it.id == folderId }?.pinned == true
    mutate { st ->
      st.copy(noteFolders = st.noteFolders.map { if (it.id == folderId) it.copy(pinned = !it.pinned) else it })
    }
    _toast.tryEmit(if (wasPinned) t("已取消置顶文件夹", "Folder unpinned") else t("已置顶文件夹", "Folder pinned"))
  }

  fun deleteNoteFolder(folderId: String) {
    haptic(HapticStyle.TICK)
    mutate { st ->
      st.copy(
        noteFolders = st.noteFolders.filterNot { it.id == folderId },
        notes = st.notes.map { if (it.folderId == folderId) it.copy(folderId = "") else it },
      )
    }
    _toast.tryEmit(t("已删除文件夹（笔记已移至未分类）", "Folder deleted (notes moved to Uncategorized)"))
  }

  fun shareNoteLongImage(note: NoteItem) {
    haptic(HapticStyle.CLICK)
    _toast.tryEmit(t("正在生成笔记长图…", "Rendering long image..."))
    val en = isEn()
    viewModelScope.launch {
      val result = withContext(Dispatchers.IO) {
        noteMediaManager.renderAndShareLongImage(note, en)
      }
      result.onFailure { err ->
        _toast.tryEmit(t("生成长图失败：${err.message ?: "请重试"}", "Long image failed: ${err.message ?: "try again"}"))
      }
    }
  }

  fun sendChecklistItemToTodayTask(text: String) {
    val clean = text.trim().take(60)
    if (clean.isEmpty()) return
    addTask(clean, 1, TaskBucket.TODAY)
    _toast.tryEmit(t("已加入「今日任务」：$clean", "Added to Today's Tasks: $clean"))
  }

  fun importXiaomiNotesUris(uris: List<Uri>) {
    if (uris.isEmpty()) return
    _toast.tryEmit(t("正在导入小米笔记…", "Importing Xiaomi Notes..."))
    viewModelScope.launch {
      val outcome = withContext(Dispatchers.IO) {
        runCatching {
          var state = _persisted.value
          var totalFolders = 0
          var totalNotes = 0
          var totalTodos = 0
          var totalImages = 0
          var totalSkipped = 0

          for (uri in uris) {
            val fileName = resolveDisplayName(uri).lowercase()
            val text = app.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
              ?: continue
            val trimmed = text.trim()
            if (trimmed.isEmpty()) continue

            if (fileName.endsWith(".json") || (trimmed.startsWith("{") && trimmed.endsWith("}"))) {
              val (next, summary) = XiaomiNotesImporter.parseXiaomiExportJson(
                jsonText = trimmed,
                current = state,
                saveBase64Image = { b64, hint ->
                  XiaomiNotesImporter.saveBase64ImageToMedia(noteMediaManager, b64, hint)
                },
              )
              state = next
              totalFolders += summary.foldersImported
              totalNotes += summary.notesImported
              totalTodos += summary.todosImported
              totalImages += summary.imagesImported
              totalSkipped += summary.duplicatesSkipped
            } else {
              // Plain .md / .txt note import
              val title = fileName.substringBeforeLast('.').ifBlank {
                trimmed.lineSequence().firstOrNull { it.isNotBlank() }?.removePrefix("#")?.trim()?.take(28) ?: "导入笔记"
              }
              val now = System.currentTimeMillis()
              val note = NoteItem(
                id = "xm-txt-$now-${UUID.randomUUID().toString().take(4)}",
                title = title.take(120),
                body = trimmed.take(40_000),
                updatedAt = now,
                createdAt = now,
              )
              state = state.copy(notes = listOf(note) + state.notes)
              totalNotes++
            }
          }

          flushStateToDisk(state)
          Pair(state, intArrayOf(totalFolders, totalNotes, totalTodos, totalImages, totalSkipped))
        }
      }

      outcome.onSuccess { (nextState, stats) ->
        _persisted.value = nextState
        refreshSoundCatalog(nextState)
        haptic(HapticStyle.COMPLETE)
        uiTone(UiSoundKind.CONFIRM)
        val (fld, nt, td, img, skip) = stats
        val imgPartZh = if (img > 0) "、$img 张图片" else ""
        val skipPartZh = if (skip > 0) "（跳过 $skip 条重复）" else ""
        val imgPartEn = if (img > 0) ", $img images" else ""
        val skipPartEn = if (skip > 0) " ($skip skipped)" else ""
        _toast.tryEmit(
          t(
            "导入完成：$nt 条笔记、$fld 个文件夹、$td 条待办$imgPartZh$skipPartZh",
            "Imported $nt notes, $fld folders, $td to-dos$imgPartEn$skipPartEn",
          )
        )
      }.onFailure { err ->
        _toast.tryEmit(
          t(
            "导入失败：${err.message ?: "请确认选择了正确的导出 JSON 或文本文件"}",
            "Import failed: ${err.message ?: "Please select a valid JSON or text file"}",
          )
        )
      }
    }
  }

  private fun resolveDisplayName(uri: Uri): String {
    return runCatching {
      app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0).orEmpty() else ""
      }.orEmpty()
    }.getOrDefault("")
  }

  override fun onCleared() {
    super.onCleared()
    noteMediaManager.stopRecording(save = false)
    noteMediaManager.stopPlayback()
    val dirty = pendingDirtyState
    if (dirty != null) {
      // Best-effort final synchronous flush on background thread so debounced edits are never lost
      kotlinx.coroutines.CoroutineScope(Dispatchers.IO + NonCancellable).launch {
        flushStateToDisk(dirty)
      }
    }
  }

  fun shareNote(title: String, body: String, preferXiaomiNotes: Boolean) {
    haptic(HapticStyle.TICK)
    val fullText = buildString {
      if (title.isNotBlank()) append(title.trim()).append("\n\n")
      append(body.trim())
    }.trim()
    if (fullText.isEmpty()) {
      _toast.tryEmit(t("没有可分享的内容", "Nothing to share"))
      return
    }
    val base = Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_SUBJECT, title.trim())
      putExtra(Intent.EXTRA_TEXT, fullText)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (preferXiaomiNotes) {
      val mi = Intent(base).setPackage("com.miui.notes")
      val ok = runCatching { app.startActivity(mi); true }.getOrDefault(false)
      if (ok) return
    }
    runCatching {
      val chooser = Intent.createChooser(base, t("分享笔记", "Share Note")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      app.startActivity(chooser)
    }.onFailure {
      _toast.tryEmit(t("无法打开系统分享", "Unable to open share sheet"))
    }
  }

  // ---------- Water ----------

  fun addWater(ml: Int) {
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.WATER_DROP)
    val entry = WaterEntry(id = "w-${System.currentTimeMillis()}", timestamp = System.currentTimeMillis(), ml = ml.coerceIn(10, 2000))
    mutate { it.copy(water = listOf(entry) + it.water) }
    _toast.tryEmit(t("已记录喝水 +$ml ml", "Logged water +$ml ml"))
  }

  fun deleteWaterEntry(id: String) {
    haptic(HapticStyle.TICK)
    mutate { st -> st.copy(water = st.water.filterNot { it.id == id }) }
  }

  // ---------- Manual Record & Delete Record ----------

  fun addManualRecord(isFocus: Boolean, durationMin: Int, label: String) {
    val mins = durationMin.coerceIn(1, 300)
    val now = System.currentTimeMillis()
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    if (isFocus) {
      val s = FocusSession(
        id = "s-m-$now",
        startedAt = now - mins * 60_000L,
        endedAt = now,
        durationMin = mins,
        task = label.trim(),
      )
      mutate { it.copy(sessions = listOf(s) + it.sessions) }
      _toast.tryEmit(t("已补录 $mins 分钟专注", "Added $mins min focus record"))
    } else {
      val w = WorkoutRecord(
        id = "wk-m-$now",
        timestamp = now,
        durationMin = mins,
        type = label.ifBlank { "跑步" },
        mode = "manual",
      )
      mutate { it.copy(workouts = listOf(w) + it.workouts) }
      val spName = sportTypeLabel(w.type, isEn())
      _toast.tryEmit(t("已补录 ${w.type} $mins 分钟", "Added $spName · $mins min"))
    }
  }

  fun deleteHistoryRecord(isFocus: Boolean, id: String) {
    haptic(HapticStyle.TICK)
    mutate { st ->
      if (isFocus) st.copy(sessions = st.sessions.filterNot { it.id == id })
      else st.copy(workouts = st.workouts.filterNot { it.id == id })
    }
    _toast.tryEmit(t("记录已删除", "Record deleted"))
  }

  // ---------- Settings & Backups ----------

  fun updateSettings(transform: (AppSettings) -> AppSettings) {
    val before = _persisted.value.settings
    mutate { st -> st.copy(settings = transform(st.settings)) }
    val after = _persisted.value.settings
    if (timer.value.phase == TimerPhase.IDLE &&
      (before.focusMin != after.focusMin || before.shortMin != after.shortMin || before.longMin != after.longMin)
    ) {
      FocusTimerService.initFromSettings(after, _persisted.value.cycleCount, _persisted.value.activeTask)
    }
  }

  fun setThemeMode(mode: ThemeMode) {
    haptic(HapticStyle.TICK)
    uiTone(UiSoundKind.PAGE)
    updateSettings { it.copy(themeMode = mode) }
  }

  fun setAppSkin(skin: AppSkin) {
    haptic(HapticStyle.CLICK)
    uiTone(UiSoundKind.CONFIRM)
    updateSettings { it.copy(skin = skin) }
    val follow = _persisted.value.settings.iconFollow
    AppIconManager.setDesiredIcon(app, skin, follow)
    if (follow && (skin == AppSkin.TAC || skin == AppSkin.STAR || skin == AppSkin.JADE || skin == AppSkin.DEFAULT)) {
      _toast.tryEmit(t("风格已切换，返回桌面后软件图标会自动更新", "Style updated — launcher icon updates when returning Home"))
    }
  }

  fun setIconFollow(follow: Boolean) {
    haptic(HapticStyle.TOGGLE)
    updateSettings { it.copy(iconFollow = follow) }
    AppIconManager.setDesiredIcon(app, _persisted.value.settings.skin, follow)
    _toast.tryEmit(
      if (follow) t("已开启图标跟随，返回桌面后生效", "Launcher icon follow enabled — applies when returning Home")
      else t("已恢复默认图标，返回桌面后生效", "Restored default icon — applies when returning Home")
    )
  }

  fun setAppLang(lang: AppLang) {
    haptic(HapticStyle.TICK)
    uiTone(UiSoundKind.PAGE)
    updateSettings { it.copy(lang = lang) }
    refreshCalendarState()
    if (timer.value.phase != TimerPhase.IDLE || sport.value.phase != TimerPhase.IDLE) {
      FocusTimerService.dispatch(app, FocusTimerService.ACTION_REFRESH_NOTIF)
    }
    _toast.tryEmit(when (lang) {
      AppLang.EN -> "Switched to English"
      AppLang.ZH -> "已切换为中文"
      AppLang.SYSTEM -> if (resolveIsEnglish(lang)) "Following system language" else "已跟随系统语言"
    })
  }

  fun exportBackupToUri(uri: Uri) {
    viewModelScope.launch {
      val ok = withContext(Dispatchers.IO) {
        runCatching {
          val text = repo.exportBackupJson(_persisted.value)
          app.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
          } ?: error("Cannot write target file")
          true
        }.getOrDefault(false)
      }
      _toast.tryEmit(if (ok) t("完整备份已导出（JSON）", "Backup exported (JSON)") else t("导出备份失败", "Export failed"))
    }
  }

  fun importLegacyBackupUri(uri: Uri) {
    viewModelScope.launch {
      val result = withContext(Dispatchers.IO) {
        runCatching {
          val text = app.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: throw IllegalStateException("Cannot read backup file")
          ChanghengRepository.parseLegacyBackup(text, _persisted.value)
        }
      }
      result.onSuccess { (nextState, summary) ->
        _persisted.value = nextState
        refreshSoundCatalog(nextState)
        withContext(Dispatchers.IO) {
          flushStateToDisk(nextState)
          _autoBackups.value = repo.listAutoBackups()
        }
        FocusTimerService.initFromSettings(nextState.settings, nextState.cycleCount, nextState.activeTask)
        _toast.tryEmit(
          t(
            "导入成功：专注 ${summary.sessionsImported}、运动 ${summary.workoutsImported}、任务 ${summary.tasksImported}、作息 ${summary.routinesImported}、笔记 ${summary.notesImported}、饮水 ${summary.waterImported}",
            "Imported: ${summary.sessionsImported} focus, ${summary.workoutsImported} workouts, ${summary.tasksImported} tasks, ${summary.routinesImported} routines, ${summary.notesImported} notes, ${summary.waterImported} water",
          )
        )
      }.onFailure { err ->
        _toast.tryEmit(
          t(
            "备份解析失败：${err.message ?: "请确认是常恒导出的 JSON 备份"}",
            "Import failed: ${err.message ?: "Please pick a valid Changheng JSON backup"}",
          )
        )
      }
    }
  }

  fun restoreAutoBackup(file: File) {
    viewModelScope.launch {
      val result = withContext(Dispatchers.IO) {
        runCatching {
          val text = file.readText(Charsets.UTF_8)
          ChanghengRepository.parseLegacyBackup(text, ChanghengPersistedState())
        }
      }
      result.onSuccess { (next, _) ->
        _persisted.value = next
        refreshSoundCatalog(next)
        withContext(Dispatchers.IO) {
          flushStateToDisk(next)
          _autoBackups.value = repo.listAutoBackups()
        }
        _toast.tryEmit(t("已恢复自动备份：${file.name}", "Restored backup: ${file.name}"))
      }.onFailure {
        _toast.tryEmit(t("恢复备份失败", "Restore failed"))
      }
    }
  }

  fun listAutoBackups(): List<File> = repo.listAutoBackups()

  fun clearAllRecords() {
    haptic(HapticStyle.HEAVY)
    mutate { st ->
      st.copy(
        sessions = emptyList(),
        workouts = emptyList(),
        water = emptyList(),
        cycleCount = 0,
      )
    }
    _toast.tryEmit(t("已清空全部记录", "All records cleared"))
  }

  // ---------- Routine & Water Reminder Engine ----------

  private fun checkRoutinesAndWaterReminders() {
    val st = _persisted.value
    val s = st.settings
    val now = Calendar.getInstance()
    val todayKey = ChanghengRepository.todayDateKey(now.timeInMillis)
    val dow = now.get(Calendar.DAY_OF_WEEK) - 1 // 0=Sun..6=Sat
    val hhmm = "%02d:%02d".format(now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE))

    if (s.routineAlarm) {
      val firedSet = st.firedRoutineKeys.toMutableSet()
      var anyFired = false
      st.routines.filter { it.enabled && dow in it.days && it.time == hhmm }.forEach { r ->
        val fk = "$todayKey:${r.id}:${r.time}"
        if (firedSet.add(fk)) {
          anyFired = true
          UiSoundEngine.play(UiSoundKind.ALARM, s.sound)
          haptics.perform(HapticStyle.ALARM, s.vibrate, s.vibeLevel)
          val rName = defaultRoutineLabel(r.name, isEn())
          FocusTimerService.postReminderNotification(
            app,
            t("作息提醒 · ${r.name}", "Routine · $rName"),
            t("${r.time} 到点了", "It's ${r.time}"),
          )
        }
      }
      if (anyFired) {
        mutate { it.copy(firedRoutineKeys = firedSet.toList().takeLast(60)) }
      }
    }

    if (s.waterRemind) {
      val todayList = todayWaterEntries(st.water)
      val total = todayList.sumOf { it.ml }
      if (total < s.waterGoal) {
        val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val startMin = parseHhmmMinutes(s.waterStart, 8 * 60)
        val endMin = parseHhmmMinutes(s.waterEnd, 22 * 60)
        if (nowMin in startMin until endMin) {
          val lastDrink = todayList.maxOfOrNull { it.timestamp } ?: 0L
          val base = maxOf(lastDrink, st.lastWaterNudgeAt, startOfTodayMs() + startMin * 60_000L)
          if (now.timeInMillis >= base + s.waterEveryMin * 60_000L) {
            mutate { it.copy(lastWaterNudgeAt = now.timeInMillis) }
            UiSoundEngine.play(UiSoundKind.WATER_DROP, s.sound)
            haptics.perform(HapticStyle.ALARM, s.vibrate, s.vibeLevel)
            FocusTimerService.postReminderNotification(
              app,
              t("该喝水啦", "Time to Hydrate"),
              t("今日已喝 $total / ${s.waterGoal} ml", "Today: $total / ${s.waterGoal} ml"),
            )
          }
        }
      }
    }

    // Due note reminders
    val nowMs = now.timeInMillis
    val dueNotes = st.notes.filter { it.deletedAt == null && it.reminderAt != null && !it.reminderFired && it.reminderAt <= nowMs }
    if (dueNotes.isNotEmpty()) {
      val dueIds = dueNotes.map { it.id }.toSet()
      dueNotes.forEach { n ->
        UiSoundEngine.play(UiSoundKind.ALARM, s.sound)
        haptics.perform(HapticStyle.ALARM, s.vibrate, s.vibeLevel)
        FocusTimerService.postReminderNotification(
          app,
          t("笔记提醒 · ${n.title.ifBlank { "无标题笔记" }}", "Note Reminder · ${n.title.ifBlank { "Untitled" }}"),
          n.body.lineSequence().firstOrNull { it.isNotBlank() }?.take(60) ?: t("到点查看这条笔记", "Time to check this note"),
        )
      }
      mutate { cur ->
        cur.copy(notes = cur.notes.map { if (it.id in dueIds) it.copy(reminderFired = true) else it })
      }
    }
  }

  private fun parseHhmmMinutes(hhmm: String, fallback: Int): Int {
    val p = hhmm.split(":")
    val h = p.getOrNull(0)?.toIntOrNull() ?: return fallback
    val m = p.getOrNull(1)?.toIntOrNull() ?: return fallback
    return (h * 60 + m).coerceIn(0, 24 * 60 - 1)
  }

  // ---------- Derived Helpers ----------

  fun todayFocusMinutes(sessions: List<FocusSession>): Int {
    val start = startOfTodayMs()
    return sessions.filter { it.endedAt >= start }.sumOf { it.durationMin }
  }

  fun todayPomodoroCount(sessions: List<FocusSession>): Int {
    val start = startOfTodayMs()
    return sessions.count { it.endedAt >= start }
  }

  fun todayWorkouts(workouts: List<WorkoutRecord>): List<WorkoutRecord> {
    val start = startOfTodayMs()
    return workouts.filter { it.timestamp >= start }
  }

  fun todayWaterEntries(entries: List<WaterEntry>): List<WaterEntry> {
    val start = startOfTodayMs()
    return entries.filter { it.timestamp >= start }
  }

  fun todayVisibleTasks(tasks: List<TaskItem>): List<TaskItem> {
    return tasks.filter { it.bucket == TaskBucket.TODAY || it.bucket == TaskBucket.DAILY }
  }

  fun ambientSummaryText(settings: AppSettings, sounds: List<AmbientSoundItem>): String {
    val mix = settings.ambientMix
    if (mix.isEmpty()) return "关"
    val map = sounds.associateBy { it.id }
    val first = map[mix.first().id]?.name ?: "环境音"
    return if (mix.size == 1) first else "$first +${mix.size - 1}"
  }

  fun startOfTodayMs(): Long {
    val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
  }
}
