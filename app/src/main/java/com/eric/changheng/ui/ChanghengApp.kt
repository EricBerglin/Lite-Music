package com.eric.changheng.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eric.changheng.data.ChanghengRepository
import com.eric.changheng.haptics.HapticStyle
import com.eric.changheng.model.AppTab
import com.eric.changheng.model.MeSubTab
import com.eric.changheng.model.TimerPhase
import com.eric.changheng.ui.components.ChanghengSplashIntro
import com.eric.changheng.ui.components.ChanghengTopBar
import com.eric.changheng.ui.components.FloatingGlassTabBar
import com.eric.changheng.ui.i18n.LocalIsEnglish
import com.eric.changheng.ui.i18n.resolveIsEnglish
import com.eric.changheng.ui.motion.LocalRadialThemeTransition
import com.eric.changheng.ui.motion.LocalReducedMotion
import com.eric.changheng.ui.motion.RadialThemeRevealOverlay
import com.eric.changheng.ui.motion.RadialThemeTransitionState
import com.eric.changheng.ui.motion.rememberReducedMotion
import com.eric.changheng.ui.screens.AmbientMixerBottomSheet
import com.eric.changheng.ui.screens.DeepSeekSettingsDialog
import com.eric.changheng.ui.screens.MeScreen
import com.eric.changheng.ui.screens.NowScreen
import com.eric.changheng.ui.screens.PlanRootScreen
import com.eric.changheng.ui.screens.WellnessScreen
import com.eric.changheng.ui.screens.XiaomiNotesFullScreen
import com.eric.changheng.ui.theme.ChanghengTheme
import com.eric.changheng.ui.theme.LocalChanghengColors

@Composable
fun ChanghengApp(
  vm: ChanghengViewModel,
  skipIntroSplash: Boolean = false,
  onExitToHost: (() -> Unit)? = null,
) {
  val persisted by vm.persisted.collectAsStateWithLifecycle()
  val timer by vm.timer.collectAsStateWithLifecycle()
  val sport by vm.sport.collectAsStateWithLifecycle()
  val allSounds by vm.allSounds.collectAsStateWithLifecycle()
  val selectedTab by vm.selectedTab.collectAsStateWithLifecycle()
  val planSubTab by vm.planSubTab.collectAsStateWithLifecycle()
  val meSubTab by vm.meSubTab.collectAsStateWithLifecycle()
  val calendarGranted by vm.calendarGranted.collectAsStateWithLifecycle()
  val calendars by vm.calendars.collectAsStateWithLifecycle()
  val todayCalendarEvents by vm.todayCalendarEvents.collectAsStateWithLifecycle()
  val calendarStatusText by vm.calendarStatusText.collectAsStateWithLifecycle()
  val incomingSharedNote by vm.incomingSharedNote.collectAsStateWithLifecycle()
  val notesOpen by vm.notesOpen.collectAsStateWithLifecycle()
  val pendingOpenNoteId by vm.pendingOpenNoteId.collectAsStateWithLifecycle()
  val deepSeekConfigVersion by vm.deepSeekConfigVersion.collectAsStateWithLifecycle()
  val autoBackups by vm.autoBackups.collectAsStateWithLifecycle()

  var showSplash by rememberSaveable {
    mutableStateOf(!skipIntroSplash && timer.phase == TimerPhase.IDLE && sport.phase == TimerPhase.IDLE)
  }
  var showMixer by remember { mutableStateOf(false) }
  var showGlobalDeepSeekDialog by remember { mutableStateOf(false) }
  val snackbarHostState = remember { SnackbarHostState() }
  val deepSeekHasKey = remember(deepSeekConfigVersion) { vm.deepSeekClient.hasApiKey() }
  val deepSeekApiKey = remember(deepSeekConfigVersion) { vm.deepSeekClient.getApiKey() }
  val activeNoteCount = remember(persisted.notes) { persisted.notes.count { it.deletedAt == null } }

  LaunchedEffect(vm) {
    vm.toast.collect { msg ->
      snackbarHostState.currentSnackbarData?.dismiss()
      snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
    }
  }

  val audioImportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenMultipleDocuments(),
  ) { uris -> if (uris.isNotEmpty()) vm.importLocalAudioUris(uris) }

  val backupImportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri -> if (uri != null) vm.importLegacyBackupUri(uri) }

  val backupExportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json"),
  ) { uri -> if (uri != null) vm.exportBackupToUri(uri) }

  val xiaomiNotesImportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenMultipleDocuments(),
  ) { uris -> if (uris.isNotEmpty()) vm.importXiaomiNotesUris(uris) }

  val calendarPermLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
  ) { vm.refreshCalendarState() }

  val todayMinutes = remember(persisted.sessions) { vm.todayFocusMinutes(persisted.sessions) }
  val todayPomodoros = remember(persisted.sessions) { vm.todayPomodoroCount(persisted.sessions) }
  val todayWorkouts = remember(persisted.workouts) { vm.todayWorkouts(persisted.workouts) }
  val todayWater = remember(persisted.water) { vm.todayWaterEntries(persisted.water) }
  val todayTasks = remember(persisted.tasks) { vm.todayVisibleTasks(persisted.tasks) }
  val isEnglish = remember(persisted.settings.lang) { resolveIsEnglish(persisted.settings.lang) }
  val ambientSummary = remember(persisted.settings, allSounds, isEnglish) {
    val mix = persisted.settings.ambientMix
    if (mix.isEmpty()) if (isEnglish) "Off" else "关"
    else {
      val map = allSounds.associateBy { it.id }
      val firstItem = map[mix.first().id]
      val first = firstItem?.let { if (isEnglish && it.nameEn.isNotBlank()) it.nameEn else it.name }
        ?: if (isEnglish) "Ambient" else "环境音"
      if (mix.size == 1) first else "$first +${mix.size - 1}"
    }
  }
  val reducedMotion = rememberReducedMotion()
  val radialThemeState = remember { RadialThemeTransitionState() }
  // Preserve exact scroll offsets across all 4 main tabs
  val nowScrollState = rememberScrollState()
  val planScrollState = rememberScrollState()
  val wellnessScrollState = rememberScrollState()
  val meScrollState = rememberScrollState()

  if (onExitToHost != null) {
    BackHandler {
      when {
        showMixer -> showMixer = false
        showGlobalDeepSeekDialog -> showGlobalDeepSeekDialog = false
        notesOpen -> vm.closeNotesScreen()
        selectedTab != AppTab.NOW -> vm.selectTab(AppTab.NOW)
        else -> onExitToHost()
      }
    }
  }

  CompositionLocalProvider(
    LocalIsEnglish provides isEnglish,
    LocalReducedMotion provides reducedMotion,
    LocalRadialThemeTransition provides radialThemeState,
  ) {
  ChanghengTheme(
    themeMode = persisted.settings.themeMode,
    skin = persisted.settings.skin,
    timerMode = timer.mode,
    activeTab = selectedTab,
    planSubTab = planSubTab,
  ) {
    val c = LocalChanghengColors.current
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(c.bg)
        .background(
          Brush.verticalGradient(
            colors = listOf(c.accentSoft.copy(alpha = 0.48f), Color.Transparent),
            startY = 0f,
            endY = 760f,
          )
        ),
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        ChanghengTopBar(
          skin = persisted.settings.skin,
          todayMinutes = todayMinutes,
          dailyGoalMinutes = persisted.settings.dailyGoalMin,
          islandEnabled = persisted.settings.islandInApp,
          timer = timer,
          sport = sport,
          onExitToHost = onExitToHost,
          onClickTodayChip = {
            vm.selectTab(AppTab.ME)
            vm.selectMeSubTab(MeSubTab.STATS)
          },
          onToggleDarkLight = {
            vm.setThemeMode(if (c.isDark) com.eric.changheng.model.ThemeMode.LIGHT else com.eric.changheng.model.ThemeMode.DARK)
          },
          onToggleTimerStartPause = vm::toggleStartPause,
          onResetTimer = vm::resetTimer,
          onSkipTimer = vm::skipTimer,
          onToggleSportStartPause = vm::toggleSportStartPause,
          onJumpToActiveTimer = {
            vm.selectTab(if (timer.phase != TimerPhase.IDLE) AppTab.NOW else AppTab.WELLNESS)
          },
        )

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          Crossfade(
            targetState = selectedTab,
            animationSpec = tween(140),
            label = "tabCrossfade",
          ) { tab ->
            when (tab) {
              AppTab.NOW -> NowScreen(
                timer = timer,
                settings = persisted.settings,
                todayPomodoros = todayPomodoros,
                todayTasks = todayTasks,
                activeNoteCount = activeNoteCount,
                deepSeekReady = deepSeekHasKey,
                ambientSummary = ambientSummary,
                recentTasks = persisted.recentTasks,
                onSwitchMode = vm::switchMode,
                onToggleStartPause = vm::toggleStartPause,
                onReset = vm::resetTimer,
                onSkip = vm::skipTimer,
                onExtend5Min = vm::extendFiveMinutes,
                onOpenMixer = { showMixer = true },
                onAdjustDuration = vm::adjustCurrentDuration,
                onTaskChange = vm::updateActiveTask,
                onPickRecentTask = vm::pickRecentTask,
                onClickTasksStrip = vm::jumpToTasks,
                onEnterNotes = vm::openNotesScreen,
                onPortalThresholdHaptic = { vm.haptic(HapticStyle.CLICK) },
                scrollState = nowScrollState,
              )
              AppTab.PLAN -> PlanRootScreen(
                subTab = planSubTab,
                onSelectSubTab = vm::selectPlanSubTab,
                tasks = persisted.tasks,
                routines = persisted.routines,
                calendarGranted = calendarGranted,
                calendarShow = persisted.settings.calendarShow,
                todayCalendarEvents = todayCalendarEvents,
                onAddTask = vm::addTask,
                onUpdateTask = vm::updateTask,
                onToggleTask = vm::toggleTaskDone,
                onDeleteTask = vm::deleteTask,
                onReorderTask = vm::reorderTask,
                onBulkCompleteTasks = vm::bulkCompleteTasks,
                onStartFocusTask = vm::startFocusForTask,
                onSaveRoutine = vm::saveRoutine,
                onToggleRoutine = vm::toggleRoutineEnabled,
                onDeleteRoutine = vm::deleteRoutine,
                onStartFromRoutine = vm::startFromRoutine,
                onRefreshCalendar = vm::refreshCalendarState,
                onOpenSystemCalendar = { vm.calendarManager.openSystemCalendar() },
                scrollState = planScrollState,
              )
              AppTab.WELLNESS -> WellnessScreen(
                settings = persisted.settings,
                todayWater = todayWater,
                sport = sport,
                todayWorkouts = todayWorkouts,
                onAddWater = vm::addWater,
                onDeleteWater = vm::deleteWaterEntry,
                onSetSportMode = vm::setSportMode,
                onSetSportType = vm::setSportType,
                onUpdateSportConfig = vm::updateSportConfig,
                onToggleSportStartPause = vm::toggleSportStartPause,
                onResetSport = vm::resetSport,
                onFinishSport = vm::finishSport,
                scrollState = wellnessScrollState,
              )
              AppTab.ME -> MeScreen(
                subTab = meSubTab,
                onSelectSubTab = vm::selectMeSubTab,
                settings = persisted.settings,
                sessions = persisted.sessions,
                workouts = persisted.workouts,
                water = persisted.water,
                todayMinutes = todayMinutes,
                todayPomodoros = todayPomodoros,
                todayWorkouts = todayWorkouts,
                ambientSummary = ambientSummary,
                isPreviewingAmbient = timer.isPreviewingAmbient,
                calendarGranted = calendarGranted,
                calendars = calendars,
                calendarStatusText = calendarStatusText,
                autoBackups = autoBackups,
                deepSeekHasKey = deepSeekHasKey,
                onOpenDeepSeekSettings = { showGlobalDeepSeekDialog = true },
                onOpenNotesStudio = vm::openNotesScreen,
                onUpdateSettings = vm::updateSettings,
                onSetThemeMode = vm::setThemeMode,
                onSetSkin = vm::setAppSkin,
                onSetLang = vm::setAppLang,
                onSetIconFollow = vm::setIconFollow,
                onOpenMixer = { showMixer = true },
                onToggleAmbientPreview = vm::toggleAmbientPreview,
                onTryHaptic = vm::tryHapticPattern,
                onAddManualRecord = vm::addManualRecord,
                onDeleteHistoryRecord = vm::deleteHistoryRecord,
                onRequestCalendarPermission = {
                  if (calendarGranted) vm.refreshCalendarState()
                  else calendarPermLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
                },
                onOpenCalendarAppSettings = { vm.calendarManager.openAppSettings() },
                onSelectCalendar = vm::selectCalendar,
                onSyncCalendarNow = vm::syncCalendarNow,
                onExportBackup = {
                  backupExportLauncher.launch("changheng-backup-${ChanghengRepository.todayDateKey()}.json")
                },
                onImportBackup = {
                  backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                onRestoreAutoBackup = vm::restoreAutoBackup,
                onClearAllRecords = vm::clearAllRecords,
                onJumpToFocus = { vm.selectTab(AppTab.NOW) },
                scrollState = meScrollState,
              )
            }
          }
        }
      }

      FloatingGlassTabBar(
        selectedTab = selectedTab,
        onSelect = vm::selectTab,
        modifier = Modifier.align(Alignment.BottomCenter),
      )

      // Standalone HyperOS Xiaomi Notes Full-Screen Studio (pulled from Home bottom)
      AnimatedVisibility(
        visible = notesOpen,
        enter = slideInVertically(
          initialOffsetY = { it },
          animationSpec = if (reducedMotion) tween(0) else spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
        ) + fadeIn(tween(180)),
        exit = slideOutVertically(
          targetOffsetY = { it },
          animationSpec = if (reducedMotion) tween(0) else tween(220),
        ) + fadeOut(tween(160)),
        modifier = Modifier.fillMaxSize(),
      ) {
        XiaomiNotesFullScreen(
          notes = persisted.notes,
          folders = persisted.noteFolders,
          gridView = persisted.noteGridView,
          sortOrder = persisted.noteSortOrder,
          tasks = persisted.tasks,
          incomingSharedNote = incomingSharedNote,
          pendingOpenNoteId = pendingOpenNoteId,
          mediaManager = vm.noteMediaManager,
          deepSeekHasKey = deepSeekHasKey,
          deepSeekApiKey = deepSeekApiKey,
          deepSeekBaseUrl = persisted.settings.deepSeekBaseUrl,
          deepSeekModel = persisted.settings.deepSeekModel,
          onExitNotes = vm::closeNotesScreen,
          onConsumeSharedNote = vm::consumeIncomingSharedNote,
          onConsumePendingOpenNoteId = vm::consumePendingOpenNoteId,
          onToggleGridView = vm::toggleNoteGridView,
          onSetSortOrder = vm::setNoteSortOrder,
          onSaveFullNote = vm::saveFullNote,
          onTogglePinNote = vm::togglePinNote,
          onMoveNoteToTrash = vm::moveNoteToTrash,
          onMoveNotesToFolder = vm::moveNotesToFolder,
          onBatchMoveNotesToTrash = vm::batchMoveNotesToTrash,
          onBatchPinNotes = vm::batchPinNotes,
          onRestoreNoteFromTrash = vm::restoreNoteFromTrash,
          onPermanentlyDeleteNote = vm::permanentlyDeleteNote,
          onEmptyTrash = vm::emptyNotesTrash,
          onCreateFolder = vm::createNoteFolder,
          onTogglePinFolder = vm::togglePinNoteFolder,
          onDeleteFolder = vm::deleteNoteFolder,
          onShareNoteText = vm::shareNote,
          onShareNoteLongImage = vm::shareNoteLongImage,
          onSendChecklistToTodayTask = vm::sendChecklistItemToTodayTask,
          onPinNoteToHomeScreen = vm::pinNoteToHomeScreen,
          onEmitNoteToast = vm::emitNoteToast,
          onImportXiaomiNotes = {
            xiaomiNotesImportLauncher.launch(arrayOf("application/json", "text/plain", "text/markdown", "*/*"))
          },
          onAddTask = vm::addTask,
          onToggleTask = vm::toggleTaskDone,
          onDeleteTask = vm::deleteTask,
          onStartFocusTaskFromNotes = vm::startFocusForTask,
          onSaveDeepSeekConfig = vm::saveDeepSeekConfig,
          onSetDeepSeekModel = vm::setDeepSeekModel,
          onTestDeepSeekConnection = vm::testDeepSeekConnection,
          onRunDeepSeekAction = vm::runDeepSeekNoteAction,
          onRunDeepSeekChat = vm::runDeepSeekNoteChat,
        )
      }

      if (showGlobalDeepSeekDialog) {
        DeepSeekSettingsDialog(
          initialApiKey = deepSeekApiKey,
          initialBaseUrl = persisted.settings.deepSeekBaseUrl,
          initialModel = persisted.settings.deepSeekModel,
          onTestConnection = vm::testDeepSeekConnection,
          onSave = vm::saveDeepSeekConfig,
          onDismiss = { showGlobalDeepSeekDialog = false },
        )
      }

      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier
          .align(Alignment.TopCenter)
          .padding(top = 86.dp, start = 24.dp, end = 24.dp),
      ) { data ->
        Snackbar(
          snackbarData = data,
          shape = RoundedCornerShape(99.dp),
          containerColor = if (c.isDark) Color(0xFF302932) else Color(0xFF231F24),
          contentColor = Color.White,
        )
      }

      if (showMixer) {
        AmbientMixerBottomSheet(
          settings = persisted.settings,
          allSounds = allSounds,
          presets = persisted.presets,
          isPreviewing = timer.isPreviewingAmbient,
          importedTotalBytes = vm.totalImportedBytes(),
          onDismiss = { showMixer = false },
          onToggleTrack = vm::toggleAmbientTrack,
          onTrackVolume = vm::setTrackVolume,
          onMasterVolume = vm::setMasterVolume,
          onTogglePreview = vm::toggleAmbientPreview,
          onClearMix = vm::clearAmbientMix,
          onSavePreset = vm::savePreset,
          onApplyPreset = vm::applyPreset,
          onDeletePreset = vm::deletePreset,
          onPickImportFiles = { audioImportLauncher.launch(arrayOf("audio/*")) },
          onDeleteImport = vm::deleteImportedAudio,
        )
      }

      if (showSplash) {
        ChanghengSplashIntro(
          skin = persisted.settings.skin,
          onFinished = { showSplash = false },
        )
      }

      RadialThemeRevealOverlay(state = radialThemeState)
    }
  }
  }
}
