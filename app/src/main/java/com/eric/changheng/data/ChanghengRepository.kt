package com.eric.changheng.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.eric.changheng.model.AmbientSoundItem
import com.eric.changheng.model.AmbientSoundSource
import com.eric.changheng.model.AmbientTrackMix
import com.eric.changheng.model.AppLang
import com.eric.changheng.model.AppSkin
import com.eric.changheng.model.ChanghengPersistedState
import com.eric.changheng.model.FocusSession
import com.eric.changheng.model.ImportedAudioRecord
import com.eric.changheng.model.LegacyImportSummary
import com.eric.changheng.model.NoteFolder
import com.eric.changheng.model.NoteItem
import com.eric.changheng.model.RoutineItem
import com.eric.changheng.model.RoutineKind
import com.eric.changheng.model.TaskBucket
import com.eric.changheng.model.TaskItem
import com.eric.changheng.model.ThemeMode
import com.eric.changheng.model.WaterEntry
import com.eric.changheng.model.WorkoutRecord
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class ChanghengRepository(private val context: Context) {

  companion object {
    const val MAX_TRACKS = 4
    const val MAX_SINGLE_IMPORT_BYTES = 50L * 1024L * 1024L
    const val MAX_TOTAL_IMPORT_BYTES = 200L * 1024L * 1024L
    private const val STATE_FILE_NAME = "changheng_native_v2.json"
    private const val LEGACY_V1_FILE_NAME = "changheng_native_v1.json"
    private const val BOOT_PREFS_NAME = "changheng_boot_prefs"
    private const val IMPORTED_AUDIO_DIR = "imported_audio"
    private const val BACKUP_DIR = "auto_backups"

    val json = Json {
      ignoreUnknownKeys = true
      encodeDefaults = true
      prettyPrint = false
      isLenient = true
    }

    val prettyJson = Json {
      ignoreUnknownKeys = true
      encodeDefaults = true
      prettyPrint = true
      isLenient = true
    }

    val GENERATED_SOUNDS: List<AmbientSoundItem> = listOf(
      AmbientSoundItem("gen:rain", "轻雨声", "Soft Generated Rain", "雨声", AmbientSoundSource.GENERATED),
      AmbientSoundItem("gen:stream", "生成溪流", "Generated Stream", "水流", AmbientSoundSource.GENERATED),
      AmbientSoundItem("gen:ocean", "生成海浪", "Generated Ocean", "水流", AmbientSoundSource.GENERATED),
      AmbientSoundItem("gen:wind", "生成林风", "Generated Wind", "风与自然", AmbientSoundSource.GENERATED),
      AmbientSoundItem("gen:night", "生成夜虫", "Generated Night", "动物", AmbientSoundSource.GENERATED),
      AmbientSoundItem("gen:fire", "生成篝火", "Generated Hearth", "室内", AmbientSoundSource.GENERATED),
      AmbientSoundItem("gen:white", "白噪音", "White Noise", "生活声音", AmbientSoundSource.GENERATED),
      AmbientSoundItem("gen:brown", "低频褐噪", "Brown Noise", "生活声音", AmbientSoundSource.GENERATED),
    )

    private val LEGACY_NOISE_TO_GENERATED = mapOf(
      "white" to "gen:white",
      "rain" to "gen:rain",
      "brown" to "gen:brown",
      "ocean" to "gen:ocean",
      "stream" to "gen:stream",
      "wind" to "gen:wind",
      "fire" to "gen:fire",
      "night" to "gen:night",
    )

    private val SOURCE_GROUP_MAP = mapOf(
      "rain" to "雨声",
      "water" to "水流",
      "nature" to "风与自然",
      "animal" to "动物",
      "indoor" to "室内",
      "city" to "城市交通",
      "life" to "生活声音",
    )

    fun parseSourcesJson(text: String): List<AmbientSoundItem> {
      val arr = json.parseToJsonElement(text) as? JsonArray ?: return emptyList()
      return arr.mapNotNull { elem ->
        val obj = elem as? JsonObject ?: return@mapNotNull null
        val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val file = obj["file"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (id.isEmpty() || file.isEmpty()) return@mapNotNull null
        val rawGroup = obj["group"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val group = SOURCE_GROUP_MAP[rawGroup] ?: rawGroup.ifEmpty { "风与自然" }
        val typeStr = obj["type"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        AmbientSoundItem(
          id = id,
          name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifEmpty { id },
          nameEn = obj["nameEn"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
          group = group,
          source = if (typeStr == "recording") AmbientSoundSource.RECORDING else AmbientSoundSource.SYNTH,
          assetFile = file,
          sizeBytes = obj["bytes"]?.jsonPrimitive?.longOrNull ?: 0L,
          creator = obj["creator"]?.jsonPrimitive?.contentOrNull.orEmpty(),
          license = obj["license"]?.jsonPrimitive?.contentOrNull ?: "CC0-1.0",
        )
      }
    }

    fun todayDateKey(nowMs: Long = System.currentTimeMillis()): String {
      return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
    }

    fun tomorrowDateKey(nowMs: Long = System.currentTimeMillis()): String {
      return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs + 86_400_000L))
    }

    /**
     * Parses BOTH native backups and old Capacitor Changheng (pomodoro.focus.v1) backups cleanly.
     */
    fun parseLegacyBackup(
      jsonText: String,
      current: ChanghengPersistedState,
    ): Pair<ChanghengPersistedState, LegacyImportSummary> {
      val root = json.parseToJsonElement(jsonText).jsonObject
      var updatedSettings = current.settings
      var settingsApplied = false

      root["settings"]?.let { elem ->
        if (elem is JsonObject) {
          val legacyNoise = elem["noise"]?.jsonPrimitive?.contentOrNull.orEmpty()
          val migratedMix = parseLegacyAmbientMix(elem["ambientMix"], legacyNoise)
          val legacyTheme = when (elem["theme"]?.jsonPrimitive?.contentOrNull ?: elem["themeMode"]?.jsonPrimitive?.contentOrNull) {
            "dark", "DARK" -> ThemeMode.DARK
            "light", "LIGHT" -> ThemeMode.LIGHT
            "system", "SYSTEM" -> ThemeMode.SYSTEM
            else -> updatedSettings.themeMode
          }
          val legacySkin = when (elem["skin"]?.jsonPrimitive?.contentOrNull) {
            "tide", "TIDE" -> AppSkin.TIDE
            "tac", "TAC" -> AppSkin.TAC
            "star", "STAR" -> AppSkin.STAR
            "jade", "JADE" -> AppSkin.JADE
            "default", "DEFAULT" -> AppSkin.DEFAULT
            else -> updatedSettings.skin
          }
          val legacyLang = when (elem["lang"]?.jsonPrimitive?.contentOrNull) {
            "en", "EN" -> AppLang.EN
            "zh", "ZH" -> AppLang.ZH
            "system", "SYSTEM" -> AppLang.SYSTEM
            else -> updatedSettings.lang
          }
          updatedSettings = updatedSettings.copy(
            focusMin = (elem["focus"]?.jsonPrimitive?.intOrNull ?: elem["focusMin"]?.jsonPrimitive?.intOrNull ?: updatedSettings.focusMin).coerceIn(5, 120),
            shortMin = (elem["short"]?.jsonPrimitive?.intOrNull ?: elem["shortMin"]?.jsonPrimitive?.intOrNull ?: updatedSettings.shortMin).coerceIn(1, 60),
            longMin = (elem["long"]?.jsonPrimitive?.intOrNull ?: elem["longMin"]?.jsonPrimitive?.intOrNull ?: updatedSettings.longMin).coerceIn(5, 90),
            longEvery = (elem["longEvery"]?.jsonPrimitive?.intOrNull ?: updatedSettings.longEvery).coerceIn(2, 8),
            dailyGoalMin = (elem["dailyGoal"]?.jsonPrimitive?.intOrNull ?: elem["dailyGoalMin"]?.jsonPrimitive?.intOrNull ?: updatedSettings.dailyGoalMin).coerceIn(30, 600),
            workoutMin = (elem["workoutMin"]?.jsonPrimitive?.intOrNull ?: updatedSettings.workoutMin).coerceIn(1, 120),
            autoNext = elem["autoNext"]?.jsonPrimitive?.booleanOrNull ?: updatedSettings.autoNext,
            sound = elem["sound"]?.jsonPrimitive?.booleanOrNull ?: updatedSettings.sound,
            vibrate = elem["vibrate"]?.jsonPrimitive?.booleanOrNull ?: updatedSettings.vibrate,
            keepAwake = elem["keepAwake"]?.jsonPrimitive?.booleanOrNull ?: updatedSettings.keepAwake,
            routineAlarm = elem["routineAlarm"]?.jsonPrimitive?.booleanOrNull ?: updatedSettings.routineAlarm,
            haptics = elem["haptics"]?.jsonPrimitive?.booleanOrNull ?: updatedSettings.haptics,
            hapticLevel = (elem["hapticLevel"]?.jsonPrimitive?.intOrNull ?: updatedSettings.hapticLevel).coerceIn(0, 100),
            vibeLevel = (elem["vibeLevel"]?.jsonPrimitive?.intOrNull ?: updatedSettings.vibeLevel).coerceIn(0, 100),
            noiseVol = (elem["noiseVol"]?.jsonPrimitive?.intOrNull ?: updatedSettings.noiseVol).coerceIn(10, 100),
            ambientMix = migratedMix.ifEmpty { updatedSettings.ambientMix },
            themeMode = legacyTheme,
            skin = legacySkin,
            lang = legacyLang,
            iconFollow = elem["iconFollow"]?.jsonPrimitive?.booleanOrNull ?: updatedSettings.iconFollow,
            islandInApp = elem["island"]?.jsonPrimitive?.booleanOrNull ?: elem["islandInApp"]?.jsonPrimitive?.booleanOrNull ?: updatedSettings.islandInApp,
            liveNotif = elem["liveNotif"]?.jsonPrimitive?.booleanOrNull ?: updatedSettings.liveNotif,
            waterGoal = (elem["waterGoal"]?.jsonPrimitive?.intOrNull ?: updatedSettings.waterGoal).coerceIn(500, 5000),
            waterCup = (elem["waterCup"]?.jsonPrimitive?.intOrNull ?: updatedSettings.waterCup).coerceIn(50, 1000),
            waterRemind = elem["waterRemind"]?.jsonPrimitive?.booleanOrNull ?: updatedSettings.waterRemind,
            waterEveryMin = (elem["waterEvery"]?.jsonPrimitive?.intOrNull ?: elem["waterEveryMin"]?.jsonPrimitive?.intOrNull ?: updatedSettings.waterEveryMin).coerceIn(15, 240),
            waterStart = elem["waterStart"]?.jsonPrimitive?.contentOrNull?.takeIf { it.matches(Regex("\\d{2}:\\d{2}")) } ?: updatedSettings.waterStart,
            waterEnd = elem["waterEnd"]?.jsonPrimitive?.contentOrNull?.takeIf { it.matches(Regex("\\d{2}:\\d{2}")) } ?: updatedSettings.waterEnd,
          )
          settingsApplied = true
        }
      }

      // Sessions
      val existingSessionIds = current.sessions.map { it.id }.toMutableSet()
      val mergedSessions = current.sessions.toMutableList()
      var sessionsAdded = 0
      (root["sessions"] as? JsonArray)?.forEach { item ->
        val obj = item as? JsonObject ?: return@forEach
        val id = obj["id"]?.jsonPrimitive?.contentOrNull
          ?: "legacy-${obj["at"]?.jsonPrimitive?.longOrNull ?: obj["ts"]?.jsonPrimitive?.longOrNull ?: UUID.randomUUID()}"
        if (existingSessionIds.add(id)) {
          val endTs = obj["at"]?.jsonPrimitive?.longOrNull
            ?: obj["endedAt"]?.jsonPrimitive?.longOrNull
            ?: obj["ts"]?.jsonPrimitive?.longOrNull
            ?: System.currentTimeMillis()
          val durMin = obj["min"]?.jsonPrimitive?.intOrNull
            ?: obj["durationMin"]?.jsonPrimitive?.intOrNull
            ?: ((obj["sec"]?.jsonPrimitive?.intOrNull ?: 1500) / 60).coerceAtLeast(1)
          val task = obj["task"]?.jsonPrimitive?.contentOrNull.orEmpty()
          mergedSessions.add(
            FocusSession(
              id = id,
              startedAt = endTs - durMin * 60_000L,
              endedAt = endTs,
              durationMin = durMin.coerceAtLeast(1),
              task = task,
            )
          )
          sessionsAdded++
        }
      }

      // Workouts
      val existingWorkoutIds = current.workouts.map { it.id }.toMutableSet()
      val mergedWorkouts = current.workouts.toMutableList()
      var workoutsAdded = 0
      (root["workouts"] as? JsonArray)?.forEach { item ->
        val obj = item as? JsonObject ?: return@forEach
        val ts = obj["at"]?.jsonPrimitive?.longOrNull
          ?: obj["timestamp"]?.jsonPrimitive?.longOrNull
          ?: obj["ts"]?.jsonPrimitive?.longOrNull
          ?: return@forEach
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: "legacy-wk-$ts"
        if (existingWorkoutIds.add(id)) {
          val durMin = (obj["min"]?.jsonPrimitive?.intOrNull
            ?: obj["durationMin"]?.jsonPrimitive?.intOrNull
            ?: ((obj["sec"]?.jsonPrimitive?.intOrNull ?: 600) / 60)).coerceAtLeast(1)
          val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: "运动"
          val mode = obj["mode"]?.jsonPrimitive?.contentOrNull ?: "stopwatch"
          mergedWorkouts.add(WorkoutRecord(id = id, timestamp = ts, durationMin = durMin, type = type, mode = mode))
          workoutsAdded++
        }
      }

      // Tasks
      val existingTaskIds = current.tasks.map { it.id }.toMutableSet()
      val mergedTasks = current.tasks.toMutableList()
      var tasksAdded = 0
      val todayKey = todayDateKey()
      val tomorrowKey = tomorrowDateKey()
      (root["tasks"] as? JsonArray)?.forEach { item ->
        val obj = item as? JsonObject ?: return@forEach
        val title = (obj["title"]?.jsonPrimitive?.contentOrNull
          ?: obj["text"]?.jsonPrimitive?.contentOrNull
          ?: obj["name"]?.jsonPrimitive?.contentOrNull).orEmpty().trim()
        if (title.isEmpty()) return@forEach
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: "legacy-t-${title.hashCode()}"
        if (existingTaskIds.add(id)) {
          val isDaily = obj["daily"]?.jsonPrimitive?.booleanOrNull == true || obj["bucket"]?.jsonPrimitive?.contentOrNull == "DAILY"
          val dateStr = obj["date"]?.jsonPrimitive?.contentOrNull ?: obj["dateKey"]?.jsonPrimitive?.contentOrNull ?: ""
          val bucket = when {
            isDaily -> TaskBucket.DAILY
            dateStr == tomorrowKey || obj["bucket"]?.jsonPrimitive?.contentOrNull == "TOMORROW" -> TaskBucket.TOMORROW
            else -> TaskBucket.TODAY
          }
          val doneBool = obj["completed"]?.jsonPrimitive?.booleanOrNull
            ?: obj["done"]?.jsonPrimitive?.booleanOrNull
            ?: obj["checked"]?.jsonPrimitive?.booleanOrNull
            ?: false
          val donePomos = obj["donePomodoros"]?.jsonPrimitive?.intOrNull
            ?: obj["pomo"]?.jsonPrimitive?.intOrNull
            ?: obj["done"]?.jsonPrimitive?.intOrNull
            ?: 0
          mergedTasks.add(
            TaskItem(
              id = id,
              title = title,
              estPomodoros = (obj["est"]?.jsonPrimitive?.intOrNull ?: obj["estPomodoros"]?.jsonPrimitive?.intOrNull ?: 1).coerceIn(1, 20),
              donePomodoros = donePomos.coerceAtLeast(0),
              completed = doneBool,
              bucket = bucket,
              dateKey = dateStr.ifBlank { if (bucket == TaskBucket.TOMORROW) tomorrowKey else todayKey },
              createdAt = obj["createdAt"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis(),
            )
          )
          tasksAdded++
        }
      }

      // Routines
      val existingRoutineIds = current.routines.map { it.id }.toMutableSet()
      val mergedRoutines = current.routines.toMutableList()
      var routinesAdded = 0
      (root["routines"] as? JsonArray)?.forEach { item ->
        val obj = item as? JsonObject ?: return@forEach
        val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val time = obj["time"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (name.isEmpty() || !time.matches(Regex("\\d{2}:\\d{2}"))) return@forEach
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: "legacy-r-${name.hashCode()}-$time"
        if (existingRoutineIds.add(id)) {
          val kind = when (obj["kind"]?.jsonPrimitive?.contentOrNull?.lowercase()) {
            "focus" -> RoutineKind.FOCUS
            "sport" -> RoutineKind.SPORT
            else -> RoutineKind.NORMAL
          }
          val days = (obj["days"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.intOrNull }?.filter { it in 0..6 }
            ?.takeIf { it.isNotEmpty() } ?: listOf(0, 1, 2, 3, 4, 5, 6)
          val enabled = obj["on"]?.jsonPrimitive?.booleanOrNull
            ?: obj["enabled"]?.jsonPrimitive?.booleanOrNull
            ?: true
          mergedRoutines.add(RoutineItem(id = id, name = name, time = time, kind = kind, days = days, enabled = enabled))
          routinesAdded++
        }
      }

      // Note Folders
      val existingFolderIds = current.noteFolders.map { it.id }.toMutableSet()
      val mergedFolders = current.noteFolders.toMutableList()
      (root["noteFolders"] as? JsonArray)?.forEach { item ->
        val obj = item as? JsonObject ?: return@forEach
        val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (name.isEmpty()) return@forEach
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: "nf-${name.hashCode()}"
        if (existingFolderIds.add(id)) {
          mergedFolders.add(
            NoteFolder(
              id = id,
              name = name.take(24),
              colorHex = obj["colorHex"]?.jsonPrimitive?.contentOrNull ?: "#2E8B74",
              createdAt = obj["createdAt"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis(),
            )
          )
        }
      }

      // Notes (supports both legacy plain notes and v2 rich Xiaomi-style notes)
      val existingNoteIds = current.notes.map { it.id }.toMutableSet()
      val mergedNotes = current.notes.toMutableList()
      var notesAdded = 0
      (root["notes"] as? JsonArray)?.forEach { item ->
        val obj = item as? JsonObject ?: return@forEach
        val decodedRich = runCatching { json.decodeFromJsonElement(NoteItem.serializer(), obj) }.getOrNull()
        val title = decodedRich?.title ?: obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val body = decodedRich?.body ?: (obj["body"]?.jsonPrimitive?.contentOrNull ?: obj["text"]?.jsonPrimitive?.contentOrNull ?: "")
        val hasContent = title.isNotBlank() || body.isNotBlank() ||
          (decodedRich?.checklist?.isNotEmpty() == true) ||
          (decodedRich?.mindMap != null) ||
          (decodedRich?.images?.isNotEmpty() == true) ||
          (decodedRich?.audios?.isNotEmpty() == true)
        if (!hasContent) return@forEach
        val id = decodedRich?.id?.takeIf { it.isNotBlank() }
          ?: obj["id"]?.jsonPrimitive?.contentOrNull
          ?: "legacy-n-${(title + body).hashCode()}"
        if (existingNoteIds.add(id)) {
          val upd = obj["updatedAt"]?.jsonPrimitive?.longOrNull ?: obj["at"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis()
          mergedNotes.add(
            decodedRich?.copy(id = id, title = title.ifBlank { "无标题笔记" }, updatedAt = upd)
              ?: NoteItem(
                id = id,
                title = title.ifBlank { "无标题笔记" },
                body = body,
                updatedAt = upd,
                createdAt = obj["createdAt"]?.jsonPrimitive?.longOrNull ?: upd,
              )
          )
          notesAdded++
        }
      }

      // Water
      val existingWaterIds = current.water.map { it.id }.toMutableSet()
      val mergedWater = current.water.toMutableList()
      var waterAdded = 0
      (root["water"] as? JsonArray)?.forEach { item ->
        val obj = item as? JsonObject ?: return@forEach
        val ts = obj["ts"]?.jsonPrimitive?.longOrNull ?: obj["timestamp"]?.jsonPrimitive?.longOrNull ?: return@forEach
        val ml = obj["ml"]?.jsonPrimitive?.intOrNull ?: return@forEach
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: "legacy-w-$ts"
        if (existingWaterIds.add(id)) {
          mergedWater.add(WaterEntry(id = id, timestamp = ts, ml = ml.coerceIn(10, 2000)))
          waterAdded++
        }
      }

      val nextState = current.copy(
        settings = updatedSettings,
        sessions = mergedSessions.sortedByDescending { it.endedAt },
        workouts = mergedWorkouts.sortedByDescending { it.timestamp },
        tasks = mergedTasks,
        routines = mergedRoutines.sortedBy { it.time },
        notes = mergedNotes.sortedByDescending { it.updatedAt },
        noteFolders = mergedFolders,
        water = mergedWater.sortedByDescending { it.timestamp },
      )
      return nextState to LegacyImportSummary(
        sessionsImported = sessionsAdded,
        workoutsImported = workoutsAdded,
        tasksImported = tasksAdded,
        routinesImported = routinesAdded,
        notesImported = notesAdded,
        waterImported = waterAdded,
        settingsApplied = settingsApplied,
      )
    }

    private fun parseLegacyAmbientMix(elem: kotlinx.serialization.json.JsonElement?, legacyNoise: String): List<AmbientTrackMix> {
      val result = mutableListOf<AmbientTrackMix>()
      if (elem is JsonArray) {
        for (item in elem) {
          val obj = item as? JsonObject ?: continue
          val rawId = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
          if (rawId.isEmpty() || rawId.startsWith("imp-")) continue
          val normalizedId = LEGACY_NOISE_TO_GENERATED[rawId] ?: rawId
          val vol = (obj["volume"]?.jsonPrimitive?.intOrNull ?: 80).coerceIn(0, 100)
          if (result.none { it.id == normalizedId }) {
            result.add(AmbientTrackMix(normalizedId, vol))
          }
          if (result.size >= MAX_TRACKS) break
        }
      }
      if (result.isEmpty() && legacyNoise.isNotEmpty() && legacyNoise != "off") {
        val mapped = LEGACY_NOISE_TO_GENERATED[legacyNoise] ?: legacyNoise
        result.add(AmbientTrackMix(mapped, 100))
      }
      return result
    }
  }

  @Serializable
  private data class SourceManifestRoot(
    val sounds: List<SourceManifestEntry> = emptyList(),
  )

  @Serializable
  private data class SourceManifestEntry(
    val id: String,
    val name: String,
    val nameEn: String = "",
    val group: String = "自然",
    val file: String,
    val bytes: Long = 0L,
    val creator: String = "",
    val license: String = "CC0-1.0",
    val type: String = "synth",
  )

  private val database: ChanghengDatabase by lazy { ChanghengDatabase(context.applicationContext) }
  private val bootPrefs by lazy { context.getSharedPreferences(BOOT_PREFS_NAME, Context.MODE_PRIVATE) }
  private val stateFile: File get() = File(context.filesDir, STATE_FILE_NAME)
  private val legacyV1File: File get() = File(context.filesDir, LEGACY_V1_FILE_NAME)
  private val importedDir: File get() = File(context.filesDir, IMPORTED_AUDIO_DIR).apply { mkdirs() }
  private val backupDir: File get() = File(context.filesDir, BACKUP_DIR).apply { mkdirs() }
  @Volatile private var lastBackupWriteMs: Long = 0L

  /**
   * Instant, zero-SQLite-init boot snapshot for frame-0 theme/skin/lang rendering without flash.
   */
  fun readBootAppearanceSnapshot(): ChanghengPersistedState {
    val skinName = bootPrefs.getString("skin", null)
    val themeName = bootPrefs.getString("themeMode", null)
    val langName = bootPrefs.getString("lang", null)
    val skin = skinName?.let { runCatching { AppSkin.valueOf(it) }.getOrNull() } ?: AppSkin.DEFAULT
    val theme = themeName?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK
    val lang = langName?.let { runCatching { AppLang.valueOf(it) }.getOrNull() } ?: AppLang.ZH
    return ChanghengPersistedState(
      settings = com.eric.changheng.model.AppSettings(
        skin = skin,
        themeMode = theme,
        lang = lang,
      )
    )
  }

  private fun saveBootAppearanceSnapshot(state: ChanghengPersistedState) {
    bootPrefs.edit()
      .putString("skin", state.settings.skin.name)
      .putString("themeMode", state.settings.themeMode.name)
      .putString("lang", state.settings.lang.name)
      .apply()
  }

  /**
   * Loads persisted state from SQLite WAL (call on Dispatchers.IO).
   * Automatically and losslessly migrates legacy JSON state on first run while keeping legacy JSON intact as backup.
   */
  fun loadState(): ChanghengPersistedState {
    val fromDb = runCatching { database.readFullState() }.getOrNull()
    val loaded = if (fromDb != null) {
      fromDb
    } else {
      val fromLegacyJson = runCatching {
        val src = when {
          stateFile.exists() -> stateFile
          legacyV1File.exists() -> legacyV1File
          else -> null
        }
        if (src != null) json.decodeFromString<ChanghengPersistedState>(src.readText(Charsets.UTF_8))
        else ChanghengPersistedState()
      }.getOrElse { ChanghengPersistedState() }
      runCatching { database.writeFullState(fromLegacyJson) }
      fromLegacyJson
    }

    saveBootAppearanceSnapshot(loaded)
    return rolloverTasksForToday(loaded)
  }

  private fun rolloverTasksForToday(st: ChanghengPersistedState): ChanghengPersistedState {
    val today = todayDateKey()
    var changed = false
    val updatedTasks = st.tasks.map { t ->
      when (t.bucket) {
        TaskBucket.DAILY -> {
          if (t.completed && t.completedDateKey.isNotEmpty() && t.completedDateKey != today) {
            changed = true
            t.copy(completed = false, completedDateKey = "")
          } else t
        }
        TaskBucket.TOMORROW -> {
          if (t.dateKey.isNotEmpty() && t.dateKey <= today) {
            changed = true
            t.copy(bucket = TaskBucket.TODAY, dateKey = today)
          } else t
        }
        TaskBucket.TODAY -> {
          if (!t.completed && t.dateKey.isNotEmpty() && t.dateKey < today) {
            changed = true
            t.copy(dateKey = today)
          } else t
        }
      }
    }
    return if (changed) st.copy(tasks = updatedTasks) else st
  }

  fun saveState(state: ChanghengPersistedState) {
    runCatching {
      database.writeFullState(state)
      saveBootAppearanceSnapshot(state)
      val now = System.currentTimeMillis()
      val todayBackup = File(backupDir, "changheng-${todayDateKey(now)}.json")
      // Throttle daily JSON snapshot writes so frequent slider/typing updates never hammer flash storage
      if (!todayBackup.exists() || now - lastBackupWriteMs > 30 * 60_000L) {
        lastBackupWriteMs = now
        maybeWriteDailyAutoBackup(json.encodeToString(state))
      }
    }
  }

  fun exportBackupJson(state: ChanghengPersistedState): String {
    return prettyJson.encodeToString(state)
  }

  private fun maybeWriteDailyAutoBackup(encoded: String) {
    runCatching {
      val today = todayDateKey()
      val target = File(backupDir, "changheng-$today.json")
      target.writeText(encoded, Charsets.UTF_8)
      val all = backupDir.listFiles { f -> f.name.endsWith(".json") }
        ?.sortedByDescending { it.name }
        ?: return
      if (all.size > 7) {
        all.drop(7).forEach { it.delete() }
      }
    }
  }

  fun listAutoBackups(): List<File> {
    return backupDir.listFiles { f -> f.name.endsWith(".json") }
      ?.sortedByDescending { it.name }
      ?: emptyList()
  }

  fun loadBuiltInSounds(): List<AmbientSoundItem> {
    val bundled = runCatching {
      context.assets.open("audio/sources.json").bufferedReader(Charsets.UTF_8).use { reader ->
        parseSourcesJson(reader.readText())
      }
    }.getOrElse { emptyList() }
    return bundled + GENERATED_SOUNDS
  }

  fun importedRecordsToItems(records: List<ImportedAudioRecord>): List<AmbientSoundItem> {
    return records.mapNotNull { rec ->
      val file = File(importedDir, rec.fileName)
      if (!file.exists()) return@mapNotNull null
      AmbientSoundItem(
        id = rec.id,
        name = rec.name,
        group = "我的音频",
        source = AmbientSoundSource.IMPORTED,
        localFilePath = file.absolutePath,
        sizeBytes = rec.sizeBytes,
      )
    }
  }

  fun totalImportedBytes(records: List<ImportedAudioRecord>): Long {
    return records.sumOf { rec ->
      val f = File(importedDir, rec.fileName)
      if (f.exists()) f.length() else 0L
    }
  }

  fun importAudioUri(
    uri: Uri,
    existing: List<ImportedAudioRecord>,
  ): Result<ImportedAudioRecord> {
    val resolver = context.contentResolver
    val mime = resolver.getType(uri).orEmpty()
    var displayName = "本地音频"
    var reportedSize = -1L

    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
      if (c.moveToFirst()) {
        val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
        if (nameIdx >= 0) displayName = c.getString(nameIdx).orEmpty().ifBlank { displayName }
        if (sizeIdx >= 0 && !c.isNull(sizeIdx)) reportedSize = c.getLong(sizeIdx)
      }
    }

    val ext = displayName.substringAfterLast('.', "").lowercase()
    val allowedExts = setOf("mp3", "m4a", "aac", "ogg", "oga", "opus", "wav", "flac", "webm")
    if (!mime.startsWith("audio/") && ext !in allowedExts) {
      return Result.failure(IllegalArgumentException("不支持的文件格式，请选择常见音频文件"))
    }
    if (reportedSize > MAX_SINGLE_IMPORT_BYTES) {
      return Result.failure(IllegalArgumentException("单个音频不能超过 50 MB"))
    }
    val currentTotal = totalImportedBytes(existing)
    if (reportedSize > 0 && currentTotal + reportedSize > MAX_TOTAL_IMPORT_BYTES) {
      return Result.failure(IllegalArgumentException("本地音频总空间已超过 200 MB 上限"))
    }

    val id = "imp-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6)}"
    val safeExt = if (ext in allowedExts) ext else "audio"
    val outFile = File(importedDir, "$id.$safeExt")

    return runCatching {
      var copied = 0L
      resolver.openInputStream(uri)?.use { input ->
        outFile.outputStream().use { output ->
          val buf = ByteArray(16 * 1024)
          while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            copied += n
            if (copied > MAX_SINGLE_IMPORT_BYTES) {
              throw IllegalArgumentException("单个音频不能超过 50 MB")
            }
            if (currentTotal + copied > MAX_TOTAL_IMPORT_BYTES) {
              throw IllegalArgumentException("本地音频总空间已超过 200 MB 上限")
            }
            output.write(buf, 0, n)
          }
        }
      } ?: throw IllegalStateException("无法读取所选音频文件")

      if (copied <= 0L) throw IllegalArgumentException("音频文件为空")
      val cleanName = displayName.substringBeforeLast('.').ifBlank { "本地音频" }.take(28)
      ImportedAudioRecord(
        id = id,
        name = cleanName,
        fileName = outFile.name,
        sizeBytes = copied,
        addedAt = System.currentTimeMillis(),
      )
    }.onFailure {
      outFile.delete()
    }
  }

  fun deleteImportedFile(record: ImportedAudioRecord) {
    runCatching { File(importedDir, record.fileName).delete() }
  }
}
