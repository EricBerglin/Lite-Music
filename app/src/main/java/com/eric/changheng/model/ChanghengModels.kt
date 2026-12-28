package com.eric.changheng.model

import kotlinx.serialization.Serializable

@Serializable
enum class TimerMode(val label: String) {
  FOCUS("专注"),
  SHORT_BREAK("短休息"),
  LONG_BREAK("长休息"),
}

@Serializable
enum class TimerPhase {
  IDLE,
  RUNNING,
  PAUSED,
}

enum class AppTab(val label: String) {
  NOW("此刻"),
  PLAN("计划"),
  WELLNESS("身心"),
  ME("我的"),
}

enum class PlanSubTab(val label: String) {
  TASKS("任务"),
  ROUTINE("作息与日历"),
}

enum class MeSubTab(val label: String) {
  STATS("我的数据"),
  SETTINGS("偏好设置"),
}

@Serializable
enum class ThemeMode(val label: String) {
  DARK("深色"),
  LIGHT("浅色"),
  SYSTEM("跟随系统"),
}

@Serializable
enum class AppSkin(val label: String) {
  DEFAULT("默认"),
  TIDE("潮汐静谧"),
  TAC("战术终端"),
  STAR("星旅"),
  JADE("墨玉禅意"),
}

@Serializable
enum class AppLang(val label: String) {
  ZH("中文"),
  EN("English"),
  SYSTEM("跟随系统"),
}

@Serializable
enum class TaskBucket(val label: String) {
  TODAY("今天"),
  TOMORROW("明天"),
  DAILY("每天重复"),
}

@Serializable
enum class RoutineKind(val label: String) {
  NORMAL("普通"),
  FOCUS("专注"),
  SPORT("运动"),
}

@Serializable
enum class SportMode(val label: String) {
  STOPWATCH("正计时"),
  COUNTDOWN("倒计时"),
  INTERVAL("间歇"),
}

@Serializable
enum class AmbientSoundSource(val badge: String) {
  RECORDING("实录"),
  SYNTH("合成音景"),
  GENERATED("内置生成"),
  IMPORTED("本机导入"),
}

@Serializable
data class AmbientTrackMix(
  val id: String,
  val volume: Int = 80,
)

@Serializable
data class AmbientPreset(
  val id: String,
  val name: String,
  val masterVolume: Int = 55,
  val layers: List<AmbientTrackMix> = emptyList(),
)

@Serializable
data class ImportedAudioRecord(
  val id: String,
  val name: String,
  val fileName: String,
  val sizeBytes: Long,
  val addedAt: Long,
)

data class AmbientSoundItem(
  val id: String,
  val name: String,
  val nameEn: String = "",
  val group: String,
  val source: AmbientSoundSource,
  val assetFile: String? = null,
  val localFilePath: String? = null,
  val sizeBytes: Long = 0L,
  val creator: String = "",
  val license: String = "CC0-1.0",
)

@Serializable
data class FocusSession(
  val id: String,
  val startedAt: Long,
  val endedAt: Long,
  val durationMin: Int,
  val task: String = "",
  val mode: String = "focus",
)

@Serializable
data class WorkoutRecord(
  val id: String,
  val timestamp: Long,
  val durationMin: Int,
  val type: String = "跑步",
  val mode: String = "stopwatch",
)

@Serializable
data class TaskItem(
  val id: String,
  val title: String,
  val estPomodoros: Int = 1,
  val donePomodoros: Int = 0,
  val completed: Boolean = false,
  val bucket: TaskBucket = TaskBucket.TODAY,
  val dateKey: String = "",
  val completedDateKey: String = "",
  val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class RoutineItem(
  val id: String,
  val name: String,
  val time: String, // HH:mm
  val kind: RoutineKind = RoutineKind.NORMAL,
  val days: List<Int> = listOf(0, 1, 2, 3, 4, 5, 6), // 0=Sun..6=Sat
  val enabled: Boolean = true,
)

@Serializable
enum class NoteSortOrder {
  UPDATED,
  CREATED,
}

@Serializable
enum class NotePaperStyle(val labelZh: String, val labelEn: String) {
  DEFAULT("默认", "Default"),
  WARM_PAPER("宣纸暖黄", "Washi Cream"),
  GRID("方格纸", "Grid Paper"),
  LINED("横线纸", "Lined Paper"),
  DOTS("点阵纸", "Dot Grid"),
  MIST_JADE("青玉浅雾", "Jade Mist"),
}

@Serializable
data class NoteFolder(
  val id: String,
  val name: String,
  val colorHex: String = "#2E8B74",
  val createdAt: Long = System.currentTimeMillis(),
  val pinned: Boolean = false,
)

@Serializable
data class NoteChecklistItem(
  val id: String,
  val text: String,
  val checked: Boolean = false,
)

@Serializable
data class NoteImageAttachment(
  val id: String,
  val fileName: String,
  val isSketch: Boolean = false,
  val caption: String = "",
  val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class NoteAudioAttachment(
  val id: String,
  val fileName: String,
  val durationSec: Int = 0,
  val label: String = "",
  val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class MindMapNode(
  val id: String,
  val text: String,
  val children: List<MindMapNode> = emptyList(),
)

@Serializable
data class NoteItem(
  val id: String,
  val title: String,
  val body: String,
  val updatedAt: Long = System.currentTimeMillis(),
  val createdAt: Long = System.currentTimeMillis(),
  val folderId: String = "",
  val pinned: Boolean = false,
  val isPrivate: Boolean = false,
  val reminderAt: Long? = null,
  val reminderFired: Boolean = false,
  val deletedAt: Long? = null,
  val paperStyle: NotePaperStyle = NotePaperStyle.DEFAULT,
  val checklist: List<NoteChecklistItem> = emptyList(),
  val images: List<NoteImageAttachment> = emptyList(),
  val audios: List<NoteAudioAttachment> = emptyList(),
  val mindMap: MindMapNode? = null,
)

@Serializable
data class WaterEntry(
  val id: String,
  val timestamp: Long,
  val ml: Int,
)

data class DeviceCalendarInfo(
  val id: Long,
  val name: String,
  val account: String,
)

data class CalendarEventItem(
  val title: String,
  val startMs: Long,
  val endMs: Long,
  val allDay: Boolean,
)

@Serializable
data class AppSettings(
  val focusMin: Int = 25,
  val shortMin: Int = 5,
  val longMin: Int = 15,
  val longEvery: Int = 4,
  val dailyGoalMin: Int = 120,
  val workoutMin: Int = 20,
  val autoNext: Boolean = true,
  val sound: Boolean = true,
  val uiSound: Boolean = true,
  val vibrate: Boolean = true,
  val keepAwake: Boolean = true,
  val routineAlarm: Boolean = true,
  val haptics: Boolean = true,
  val hapticLevel: Int = 60,
  val vibeLevel: Int = 80,
  val noiseVol: Int = 50,
  val ambientMix: List<AmbientTrackMix> = emptyList(),
  val themeMode: ThemeMode = ThemeMode.DARK,
  val skin: AppSkin = AppSkin.DEFAULT,
  val lang: AppLang = AppLang.ZH,
  val iconFollow: Boolean = true,
  val islandInApp: Boolean = true,
  val liveNotif: Boolean = true,
  val lockscreenCard: Boolean = true,
  val residentBg: Boolean = true,
  val livePopupBanner: Boolean = false,
  val waterGoal: Int = 2000,
  val waterCup: Int = 250,
  val waterRemind: Boolean = true,
  val waterEveryMin: Int = 60,
  val waterStart: String = "08:00",
  val waterEnd: String = "22:00",
  val calendarSync: Boolean = false,
  val calendarShow: Boolean = true,
  val selectedCalendarId: Long = 0L,
  val deepSeekBaseUrl: String = "https://api.deepseek.com",
  val deepSeekModel: String = "deepseek-chat",
)

@Serializable
data class ChanghengPersistedState(
  val schemaVersion: Int = 2,
  val settings: AppSettings = AppSettings(),
  val sessions: List<FocusSession> = emptyList(),
  val workouts: List<WorkoutRecord> = emptyList(),
  val tasks: List<TaskItem> = emptyList(),
  val routines: List<RoutineItem> = defaultRoutines(),
  val notes: List<NoteItem> = emptyList(),
  val noteFolders: List<NoteFolder> = emptyList(),
  val noteGridView: Boolean = true,
  val noteSortOrder: NoteSortOrder = NoteSortOrder.UPDATED,
  val water: List<WaterEntry> = emptyList(),
  val presets: List<AmbientPreset> = emptyList(),
  val importedAudios: List<ImportedAudioRecord> = emptyList(),
  val cycleCount: Int = 0,
  val activeTask: String = "",
  val recentTasks: List<String> = listOf("英语", "专升本", "AI 学习", "阅读"),
  val lastWaterNudgeAt: Long = 0L,
  val firedRoutineKeys: List<String> = emptyList(),
)

fun defaultRoutines(): List<RoutineItem> = listOf(
  RoutineItem("r-wakeup", "起床", "07:00", RoutineKind.NORMAL, listOf(0, 1, 2, 3, 4, 5, 6), true),
  RoutineItem("r-breakfast", "早餐", "07:30", RoutineKind.NORMAL, listOf(0, 1, 2, 3, 4, 5, 6), true),
  RoutineItem("r-focus-am", "上午专注", "09:00", RoutineKind.FOCUS, listOf(1, 2, 3, 4, 5), true),
  RoutineItem("r-nap", "午休", "12:30", RoutineKind.NORMAL, listOf(0, 1, 2, 3, 4, 5, 6), true),
  RoutineItem("r-sport", "运动时间", "18:30", RoutineKind.SPORT, listOf(0, 1, 2, 3, 4, 5, 6), true),
  RoutineItem("r-sleep", "睡觉", "23:00", RoutineKind.NORMAL, listOf(0, 1, 2, 3, 4, 5, 6), true),
)

data class TimerRuntimeState(
  val mode: TimerMode = TimerMode.FOCUS,
  val phase: TimerPhase = TimerPhase.IDLE,
  val totalMs: Long = 25 * 60_000L,
  val remainingMs: Long = 25 * 60_000L,
  val endAtEpochMs: Long = 0L,
  val cycleCount: Int = 0,
  val taskLabel: String = "",
  val isPreviewingAmbient: Boolean = false,
) {
  val progress: Float
    get() = if (totalMs <= 0L) 0f else ((totalMs - remainingMs).toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)

  val formattedClock: String
    get() {
      val totalSec = ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
      val min = totalSec / 60L
      val sec = totalSec % 60L
      return "%02d:%02d".format(min, sec)
    }
}

data class SportRuntimeState(
  val mode: SportMode = SportMode.STOPWATCH,
  val sportType: String = "跑步",
  val phase: TimerPhase = TimerPhase.IDLE,
  val elapsedMs: Long = 0L,
  val startAtEpochMs: Long = 0L,
  val totalMs: Long = 20 * 60_000L,
  val remainingMs: Long = 20 * 60_000L,
  val endAtEpochMs: Long = 0L,
  val durationMin: Int = 20,
  val intervalWorkSec: Int = 30,
  val intervalRestSec: Int = 15,
  val intervalRounds: Int = 8,
  val currentRound: Int = 1,
  val isWorkSegment: Boolean = true,
) {
  val progress: Float
    get() = when (mode) {
      SportMode.STOPWATCH -> ((elapsedMs % 60_000L).toFloat() / 60_000f).coerceIn(0f, 1f)
      SportMode.COUNTDOWN, SportMode.INTERVAL ->
        if (totalMs <= 0L) 0f else ((totalMs - remainingMs).toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    }

  val formattedClock: String
    get() {
      val ms = if (mode == SportMode.STOPWATCH) elapsedMs else remainingMs
      val totalSec = if (mode == SportMode.STOPWATCH) (ms / 1000L) else ((ms + 999L) / 1000L)
      val safe = totalSec.coerceAtLeast(0L)
      val min = safe / 60L
      val sec = safe % 60L
      return "%02d:%02d".format(min, sec)
    }
}

data class LegacyImportSummary(
  val sessionsImported: Int,
  val workoutsImported: Int,
  val tasksImported: Int,
  val routinesImported: Int,
  val notesImported: Int,
  val waterImported: Int,
  val settingsApplied: Boolean,
)

object SportTypes {
  val ALL = listOf("跑步", "HIIT", "力量", "平板支撑", "跳绳", "拉伸", "骑行", "其他")
}

object AmbientCategories {
  const val ALL = "全部"
  const val MINE = "我的音频"
  val BUILTIN_ORDER = listOf(
    ALL,
    "雨声",
    "水流",
    "风与自然",
    "动物",
    "室内",
    "城市交通",
    "生活声音",
    MINE,
  )
}
