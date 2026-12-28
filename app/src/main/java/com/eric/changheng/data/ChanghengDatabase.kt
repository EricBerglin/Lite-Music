package com.eric.changheng.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.eric.changheng.model.AmbientPreset
import com.eric.changheng.model.AppSettings
import com.eric.changheng.model.ChanghengPersistedState
import com.eric.changheng.model.FocusSession
import com.eric.changheng.model.ImportedAudioRecord
import com.eric.changheng.model.NoteFolder
import com.eric.changheng.model.NoteItem
import com.eric.changheng.model.NoteSortOrder
import com.eric.changheng.model.RoutineItem
import com.eric.changheng.model.RoutineKind
import com.eric.changheng.model.TaskBucket
import com.eric.changheng.model.TaskItem
import com.eric.changheng.model.WaterEntry
import com.eric.changheng.model.WorkoutRecord
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

/**
 * Zero-dependency native SQLite persistence layer tuned for 120Hz zero-jank workloads:
 * - WAL mode (`enableWriteAheadLogging()`) for concurrent reads/writes
 * - `PRAGMA synchronous = NORMAL`, `temp_store = MEMORY`, 8 MB page cache
 * - Single atomic transaction batch writes off the main thread
 */
class ChanghengDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

  @Serializable
  private data class MetaSnapshot(
    val schemaVersion: Int = 2,
    val noteFolders: List<NoteFolder> = emptyList(),
    val noteGridView: Boolean = true,
    val noteSortOrder: NoteSortOrder = NoteSortOrder.UPDATED,
    val presets: List<AmbientPreset> = emptyList(),
    val importedAudios: List<ImportedAudioRecord> = emptyList(),
    val cycleCount: Int = 0,
    val activeTask: String = "",
    val recentTasks: List<String> = listOf("英语", "专升本", "AI 学习", "阅读"),
    val lastWaterNudgeAt: Long = 0L,
    val firedRoutineKeys: List<String> = emptyList(),
  )

  override fun onConfigure(db: SQLiteDatabase) {
    super.onConfigure(db)
    db.enableWriteAheadLogging()
    db.execSQL("PRAGMA synchronous = NORMAL")
    db.execSQL("PRAGMA temp_store = MEMORY")
    db.execSQL("PRAGMA cache_size = -8192")
  }

  override fun onCreate(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS kv_meta (
        k TEXT PRIMARY KEY,
        v TEXT NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS sessions (
        id TEXT PRIMARY KEY,
        started_at INTEGER NOT NULL,
        ended_at INTEGER NOT NULL,
        duration_min INTEGER NOT NULL,
        task TEXT NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_sessions_ended ON sessions(ended_at DESC)")

    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS workouts (
        id TEXT PRIMARY KEY,
        timestamp INTEGER NOT NULL,
        duration_min INTEGER NOT NULL,
        type TEXT NOT NULL,
        mode TEXT NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_workouts_ts ON workouts(timestamp DESC)")

    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS tasks (
        id TEXT PRIMARY KEY,
        sort_order INTEGER NOT NULL,
        title TEXT NOT NULL,
        est_pomodoros INTEGER NOT NULL,
        done_pomodoros INTEGER NOT NULL,
        completed INTEGER NOT NULL,
        bucket TEXT NOT NULL,
        date_key TEXT NOT NULL,
        completed_date_key TEXT NOT NULL,
        created_at INTEGER NOT NULL
      )
      """.trimIndent()
    )

    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS routines (
        id TEXT PRIMARY KEY,
        name TEXT NOT NULL,
        time TEXT NOT NULL,
        kind TEXT NOT NULL,
        days_json TEXT NOT NULL,
        enabled INTEGER NOT NULL
      )
      """.trimIndent()
    )

    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS notes (
        id TEXT PRIMARY KEY,
        updated_at INTEGER NOT NULL,
        created_at INTEGER NOT NULL,
        deleted_at INTEGER,
        pinned INTEGER NOT NULL,
        folder_id TEXT NOT NULL,
        title TEXT NOT NULL,
        payload_json TEXT NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_notes_updated ON notes(updated_at DESC)")

    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS water (
        id TEXT PRIMARY KEY,
        timestamp INTEGER NOT NULL,
        ml INTEGER NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_water_ts ON water(timestamp DESC)")
  }

  override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
    // Non-destructive future migrations go here
    onCreate(db)
  }

  fun hasPopulatedState(): Boolean {
    val db = readableDatabase
    db.rawQuery("SELECT v FROM kv_meta WHERE k = ? LIMIT 1", arrayOf(KEY_POPULATED)).use { c ->
      return c.moveToFirst() && c.getString(0) == "1"
    }
  }

  fun readFullState(): ChanghengPersistedState? {
    val db = readableDatabase
    if (!hasPopulatedState()) return null

    var settings = AppSettings()
    var meta = MetaSnapshot()
    db.rawQuery("SELECT k, v FROM kv_meta", null).use { c ->
      while (c.moveToNext()) {
        val k = c.getString(0)
        val v = c.getString(1)
        when (k) {
          KEY_SETTINGS -> runCatching { settings = ChanghengRepository.json.decodeFromString<AppSettings>(v) }
          KEY_META -> runCatching { meta = ChanghengRepository.json.decodeFromString<MetaSnapshot>(v) }
        }
      }
    }

    val sessions = ArrayList<FocusSession>()
    db.rawQuery("SELECT id, started_at, ended_at, duration_min, task FROM sessions ORDER BY ended_at DESC", null).use { c ->
      while (c.moveToNext()) {
        sessions.add(
          FocusSession(
            id = c.getString(0),
            startedAt = c.getLong(1),
            endedAt = c.getLong(2),
            durationMin = c.getInt(3),
            task = c.getString(4),
          )
        )
      }
    }

    val workouts = ArrayList<WorkoutRecord>()
    db.rawQuery("SELECT id, timestamp, duration_min, type, mode FROM workouts ORDER BY timestamp DESC", null).use { c ->
      while (c.moveToNext()) {
        workouts.add(
          WorkoutRecord(
            id = c.getString(0),
            timestamp = c.getLong(1),
            durationMin = c.getInt(2),
            type = c.getString(3),
            mode = c.getString(4),
          )
        )
      }
    }

    val tasks = ArrayList<TaskItem>()
    db.rawQuery(
      "SELECT id, title, est_pomodoros, done_pomodoros, completed, bucket, date_key, completed_date_key, created_at FROM tasks ORDER BY sort_order ASC",
      null,
    ).use { c ->
      while (c.moveToNext()) {
        val bucket = runCatching { TaskBucket.valueOf(c.getString(5)) }.getOrDefault(TaskBucket.TODAY)
        tasks.add(
          TaskItem(
            id = c.getString(0),
            title = c.getString(1),
            estPomodoros = c.getInt(2),
            donePomodoros = c.getInt(3),
            completed = c.getInt(4) != 0,
            bucket = bucket,
            dateKey = c.getString(6),
            completedDateKey = c.getString(7),
            createdAt = c.getLong(8),
          )
        )
      }
    }

    val routines = ArrayList<RoutineItem>()
    db.rawQuery("SELECT id, name, time, kind, days_json, enabled FROM routines ORDER BY time ASC", null).use { c ->
      while (c.moveToNext()) {
        val kind = runCatching { RoutineKind.valueOf(c.getString(3)) }.getOrDefault(RoutineKind.NORMAL)
        val days = runCatching { ChanghengRepository.json.decodeFromString<List<Int>>(c.getString(4)) }
          .getOrDefault(listOf(0, 1, 2, 3, 4, 5, 6))
        routines.add(
          RoutineItem(
            id = c.getString(0),
            name = c.getString(1),
            time = c.getString(2),
            kind = kind,
            days = days,
            enabled = c.getInt(5) != 0,
          )
        )
      }
    }

    val notes = ArrayList<NoteItem>()
    db.rawQuery("SELECT payload_json FROM notes ORDER BY updated_at DESC", null).use { c ->
      while (c.moveToNext()) {
        runCatching { ChanghengRepository.json.decodeFromString<NoteItem>(c.getString(0)) }
          .getOrNull()
          ?.let { notes.add(it) }
      }
    }

    val water = ArrayList<WaterEntry>()
    db.rawQuery("SELECT id, timestamp, ml FROM water ORDER BY timestamp DESC", null).use { c ->
      while (c.moveToNext()) {
        water.add(
          WaterEntry(
            id = c.getString(0),
            timestamp = c.getLong(1),
            ml = c.getInt(2),
          )
        )
      }
    }

    return ChanghengPersistedState(
      schemaVersion = meta.schemaVersion,
      settings = settings,
      sessions = sessions,
      workouts = workouts,
      tasks = tasks,
      routines = routines,
      notes = notes,
      noteFolders = meta.noteFolders,
      noteGridView = meta.noteGridView,
      noteSortOrder = meta.noteSortOrder,
      water = water,
      presets = meta.presets,
      importedAudios = meta.importedAudios,
      cycleCount = meta.cycleCount,
      activeTask = meta.activeTask,
      recentTasks = meta.recentTasks,
      lastWaterNudgeAt = meta.lastWaterNudgeAt,
      firedRoutineKeys = meta.firedRoutineKeys,
    )
  }

  fun writeFullState(state: ChanghengPersistedState) {
    val db = writableDatabase
    val json = ChanghengRepository.json
    val settingsJson = json.encodeToString(state.settings)
    val metaJson = json.encodeToString(
      MetaSnapshot(
        schemaVersion = state.schemaVersion,
        noteFolders = state.noteFolders,
        noteGridView = state.noteGridView,
        noteSortOrder = state.noteSortOrder,
        presets = state.presets,
        importedAudios = state.importedAudios,
        cycleCount = state.cycleCount,
        activeTask = state.activeTask,
        recentTasks = state.recentTasks,
        lastWaterNudgeAt = state.lastWaterNudgeAt,
        firedRoutineKeys = state.firedRoutineKeys,
      )
    )

    db.beginTransactionNonExclusive()
    try {
      putMeta(db, KEY_SETTINGS, settingsJson)
      putMeta(db, KEY_META, metaJson)
      putMeta(db, KEY_POPULATED, "1")

      db.delete("sessions", null, null)
      state.sessions.forEach { s ->
        val cv = ContentValues(5).apply {
          put("id", s.id)
          put("started_at", s.startedAt)
          put("ended_at", s.endedAt)
          put("duration_min", s.durationMin)
          put("task", s.task)
        }
        db.insertWithOnConflict("sessions", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
      }

      db.delete("workouts", null, null)
      state.workouts.forEach { w ->
        val cv = ContentValues(5).apply {
          put("id", w.id)
          put("timestamp", w.timestamp)
          put("duration_min", w.durationMin)
          put("type", w.type)
          put("mode", w.mode)
        }
        db.insertWithOnConflict("workouts", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
      }

      db.delete("tasks", null, null)
      state.tasks.forEachIndexed { idx, t ->
        val cv = ContentValues(10).apply {
          put("id", t.id)
          put("sort_order", idx)
          put("title", t.title)
          put("est_pomodoros", t.estPomodoros)
          put("done_pomodoros", t.donePomodoros)
          put("completed", if (t.completed) 1 else 0)
          put("bucket", t.bucket.name)
          put("date_key", t.dateKey)
          put("completed_date_key", t.completedDateKey)
          put("created_at", t.createdAt)
        }
        db.insertWithOnConflict("tasks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
      }

      db.delete("routines", null, null)
      state.routines.forEach { r ->
        val cv = ContentValues(6).apply {
          put("id", r.id)
          put("name", r.name)
          put("time", r.time)
          put("kind", r.kind.name)
          put("days_json", json.encodeToString(r.days))
          put("enabled", if (r.enabled) 1 else 0)
        }
        db.insertWithOnConflict("routines", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
      }

      db.delete("notes", null, null)
      state.notes.forEach { n ->
        val cv = ContentValues(8).apply {
          put("id", n.id)
          put("updated_at", n.updatedAt)
          put("created_at", n.createdAt)
          if (n.deletedAt != null) put("deleted_at", n.deletedAt) else putNull("deleted_at")
          put("pinned", if (n.pinned) 1 else 0)
          put("folder_id", n.folderId)
          put("title", n.title)
          put("payload_json", json.encodeToString(n))
        }
        db.insertWithOnConflict("notes", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
      }

      db.delete("water", null, null)
      state.water.forEach { w ->
        val cv = ContentValues(3).apply {
          put("id", w.id)
          put("timestamp", w.timestamp)
          put("ml", w.ml)
        }
        db.insertWithOnConflict("water", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
      }

      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
  }

  private fun putMeta(db: SQLiteDatabase, key: String, value: String) {
    val cv = ContentValues(2).apply {
      put("k", key)
      put("v", value)
    }
    db.insertWithOnConflict("kv_meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
  }

  companion object {
    private const val DB_NAME = "changheng_native.db"
    private const val DB_VERSION = 1
    private const val KEY_POPULATED = "migrated_v1"
    private const val KEY_SETTINGS = "settings_json"
    private const val KEY_META = "meta_json"
  }
}
