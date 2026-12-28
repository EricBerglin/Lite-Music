package com.eric.changheng.data

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.eric.changheng.model.AppSettings
import com.eric.changheng.model.CalendarEventItem
import com.eric.changheng.model.DeviceCalendarInfo
import com.eric.changheng.model.RoutineItem
import com.eric.changheng.model.RoutineKind
import com.eric.changheng.model.TaskBucket
import com.eric.changheng.model.TaskItem
import java.util.Calendar
import java.util.TimeZone

/**
 * Pure Kotlin native port of Changheng's DeviceCalendarPlugin:
 * - Lists writable system calendars (e.g. Xiaomi Cloud Calendar)
 * - Reads today's system calendar events (handling UTC all-day events properly)
 * - Syncs only Changheng-owned events (tagged with CUSTOM_APP_PACKAGE + CUSTOM_APP_URI)
 * - Opens system calendar app directly
 */
class DeviceCalendarManager(private val context: Context) {

  companion object {
    private const val URI_PREFIX = "changheng://calendar/"
    private val RRULE_DAYS = arrayOf("SU", "MO", "TU", "WE", "TH", "FR", "SA")
  }

  fun hasPermission(): Boolean {
    val r = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    val w = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
    return r && w
  }

  fun listWritableCalendars(): List<DeviceCalendarInfo> {
    if (!hasPermission()) return emptyList()
    val result = mutableListOf<DeviceCalendarInfo>()
    runCatching {
      context.contentResolver.query(
        CalendarContract.Calendars.CONTENT_URI,
        arrayOf(
          CalendarContract.Calendars._ID,
          CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
          CalendarContract.Calendars.ACCOUNT_NAME,
        ),
        "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?",
        arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString()),
        "${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC",
      )?.use { c ->
        while (c.moveToNext()) {
          result.add(
            DeviceCalendarInfo(
              id = c.getLong(0),
              name = c.getString(1).orEmpty().ifBlank { "系统日历" },
              account = c.getString(2).orEmpty(),
            )
          )
        }
      }
    }
    return result
  }

  fun loadTodayEvents(calendarId: Long): List<CalendarEventItem> {
    if (!hasPermission() || calendarId <= 0L) return emptyList()
    val list = mutableListOf<CalendarEventItem>()
    runCatching {
      val start = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
      val end = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }

      val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(start.get(Calendar.YEAR), start.get(Calendar.MONTH), start.get(Calendar.DAY_OF_MONTH))
      }
      val allStart = utc.timeInMillis
      val allEnd = allStart + 86_400_000L

      val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
      ContentUris.appendId(uriBuilder, minOf(start.timeInMillis, allStart))
      ContentUris.appendId(uriBuilder, maxOf(end.timeInMillis, allEnd))

      context.contentResolver.query(
        uriBuilder.build(),
        arrayOf(
          CalendarContract.Instances.TITLE,
          CalendarContract.Instances.BEGIN,
          CalendarContract.Instances.END,
          CalendarContract.Instances.ALL_DAY,
        ),
        "${CalendarContract.Instances.CALENDAR_ID} = ?",
        arrayOf(calendarId.toString()),
        "${CalendarContract.Instances.BEGIN} ASC",
      )?.use { c ->
        while (c.moveToNext() && list.size < 100) {
          val begin = c.getLong(1)
          val finish = c.getLong(2)
          val allDay = c.getInt(3) != 0
          val from = if (allDay) allStart else start.timeInMillis
          val until = if (allDay) allEnd else end.timeInMillis
          if (begin >= until || (if (finish > begin) finish <= from else begin < from)) continue
          list.add(
            CalendarEventItem(
              title = c.getString(0).orEmpty().ifBlank { "无标题日程" },
              startMs = begin,
              endMs = finish,
              allDay = allDay,
            )
          )
        }
      }
    }
    return list
  }

  fun syncRoutinesAndTasks(
    calendarId: Long,
    routines: List<RoutineItem>,
    tasks: List<TaskItem>,
    settings: AppSettings,
  ): Result<Int> {
    if (!hasPermission() || calendarId <= 0L) {
      return Result.failure(IllegalStateException("请先授权并选择目标日历"))
    }
    return runCatching {
      val desired = linkedMapOf<String, ContentValues>()
      val tz = TimeZone.getDefault().id

      routines.filter { it.enabled }.forEach { r ->
        val parts = r.time.split(":")
        val hh = parts.getOrNull(0)?.toIntOrNull() ?: 8
        val mm = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val cal = Calendar.getInstance().apply {
          set(Calendar.HOUR_OF_DAY, hh)
          set(Calendar.MINUTE, mm)
          set(Calendar.SECOND, 0)
          set(Calendar.MILLISECOND, 0)
        }
        val durSec = when (r.kind) {
          RoutineKind.FOCUS -> settings.focusMin * 60
          RoutineKind.SPORT -> settings.workoutMin * 60
          RoutineKind.NORMAL -> 15 * 60
        }
        val rule = if (r.days.size >= 7) {
          "FREQ=DAILY"
        } else {
          val byDay = r.days.distinct().filter { it in 0..6 }.joinToString(",") { RRULE_DAYS[it] }
          if (byDay.isEmpty()) "FREQ=DAILY" else "FREQ=WEEKLY;BYDAY=$byDay"
        }
        val uri = "${URI_PREFIX}routine/${Uri.encode(r.id)}"
        desired[uri] = ContentValues().apply {
          put(CalendarContract.Events.CALENDAR_ID, calendarId)
          put(CalendarContract.Events.TITLE, r.name.take(180))
          put(CalendarContract.Events.DTSTART, cal.timeInMillis)
          put(CalendarContract.Events.EVENT_TIMEZONE, tz)
          put(CalendarContract.Events.ALL_DAY, 0)
          putNull(CalendarContract.Events.DTEND)
          put(CalendarContract.Events.DURATION, "PT${durSec}S")
          put(CalendarContract.Events.RRULE, rule)
          put(CalendarContract.Events.CUSTOM_APP_PACKAGE, context.packageName)
          put(CalendarContract.Events.CUSTOM_APP_URI, uri)
          put(CalendarContract.Events.DESCRIPTION, "由常恒同步")
          put(CalendarContract.Events.HAS_ALARM, 0)
        }
      }

      tasks.filter { !it.completed && it.bucket != TaskBucket.DAILY }.forEach { t ->
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
          val local = Calendar.getInstance()
          if (t.bucket == TaskBucket.TOMORROW) local.add(Calendar.DAY_OF_YEAR, 1)
          clear()
          set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }
        val uri = "${URI_PREFIX}task/${Uri.encode(t.id)}"
        desired[uri] = ContentValues().apply {
          put(CalendarContract.Events.CALENDAR_ID, calendarId)
          put(CalendarContract.Events.TITLE, t.title.take(180))
          put(CalendarContract.Events.DTSTART, utc.timeInMillis)
          put(CalendarContract.Events.DTEND, utc.timeInMillis + 86_400_000L)
          put(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
          put(CalendarContract.Events.ALL_DAY, 1)
          put(CalendarContract.Events.CUSTOM_APP_PACKAGE, context.packageName)
          put(CalendarContract.Events.CUSTOM_APP_URI, uri)
          put(CalendarContract.Events.DESCRIPTION, "由常恒同步")
          put(CalendarContract.Events.HAS_ALARM, 0)
        }
      }

      val ops = ArrayList<ContentProviderOperation>()
      val found = HashSet<String>()
      context.contentResolver.query(
        CalendarContract.Events.CONTENT_URI,
        arrayOf(CalendarContract.Events._ID, CalendarContract.Events.CUSTOM_APP_URI),
        "${CalendarContract.Events.CALENDAR_ID} = ? AND ${CalendarContract.Events.CUSTOM_APP_PACKAGE} = ?",
        arrayOf(calendarId.toString(), context.packageName),
        null,
      )?.use { c ->
        while (c.moveToNext()) {
          val eventId = c.getLong(0)
          val uri = c.getString(1) ?: continue
          if (!uri.startsWith(URI_PREFIX)) continue
          val target = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
          val wanted = desired[uri]
          if (wanted == null || !found.add(uri)) {
            ops.add(ContentProviderOperation.newDelete(target).build())
          } else {
            ops.add(ContentProviderOperation.newUpdate(target).withValues(wanted).build())
          }
        }
      }
      desired.forEach { (uri, values) ->
        if (uri !in found) {
          ops.add(ContentProviderOperation.newInsert(CalendarContract.Events.CONTENT_URI).withValues(values).build())
        }
      }
      if (ops.isNotEmpty()) {
        context.contentResolver.applyBatch(CalendarContract.AUTHORITY, ops)
      }
      desired.size
    }
  }

  fun openSystemCalendar() {
    runCatching {
      val intent = Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time/${System.currentTimeMillis()}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(intent)
    }
  }

  fun openAppSettings() {
    runCatching {
      val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(intent)
    }
  }
}
