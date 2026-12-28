package com.eric.changheng.ui.screens

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eric.changheng.haptics.HapticStyle
import com.eric.changheng.model.AppLang
import com.eric.changheng.model.AppSettings
import com.eric.changheng.model.AppSkin
import com.eric.changheng.model.DeviceCalendarInfo
import com.eric.changheng.model.FocusSession
import com.eric.changheng.model.MeSubTab
import com.eric.changheng.model.SportTypes
import com.eric.changheng.model.ThemeMode
import com.eric.changheng.model.WaterEntry
import com.eric.changheng.model.WorkoutRecord
import com.eric.changheng.service.FocusTimerService
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.key
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import com.eric.changheng.ui.components.ChanghengSubNav
import com.eric.changheng.ui.i18n.LocalIsEnglish
import com.eric.changheng.ui.i18n.defaultTagDisplayName
import com.eric.changheng.ui.i18n.displayLabel
import com.eric.changheng.ui.i18n.sportTypeDisplayName
import com.eric.changheng.ui.i18n.tr
import com.eric.changheng.ui.motion.AnimatedDisclosure
import com.eric.changheng.ui.motion.CurvedDeletableItem
import com.eric.changheng.ui.motion.LocalRadialThemeTransition
import com.eric.changheng.ui.motion.LocalReducedMotion
import com.eric.changheng.ui.motion.RippleSwitchRow
import com.eric.changheng.ui.motion.SpringSnapSlider
import com.eric.changheng.ui.motion.rememberSwitchGroupRippleState
import com.eric.changheng.ui.motion.stackedCardScroll
import com.eric.changheng.ui.theme.LocalChanghengColors
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private data class UnifiedRecord(
  val isFocus: Boolean,
  val id: String,
  val timestamp: Long,
  val durationMin: Int,
  val label: String,
)

@Composable
fun MeScreen(
  subTab: MeSubTab,
  onSelectSubTab: (MeSubTab) -> Unit,
  settings: AppSettings,
  sessions: List<FocusSession>,
  workouts: List<WorkoutRecord>,
  water: List<WaterEntry>,
  todayMinutes: Int,
  todayPomodoros: Int,
  todayWorkouts: List<WorkoutRecord>,
  ambientSummary: String,
  isPreviewingAmbient: Boolean,
  calendarGranted: Boolean,
  calendars: List<DeviceCalendarInfo>,
  calendarStatusText: String,
  autoBackups: List<File>,
  deepSeekHasKey: Boolean,
  onOpenDeepSeekSettings: () -> Unit,
  onOpenNotesStudio: () -> Unit,
  onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
  onSetThemeMode: (ThemeMode) -> Unit,
  onSetSkin: (AppSkin) -> Unit,
  onSetLang: (AppLang) -> Unit,
  onSetIconFollow: (Boolean) -> Unit,
  onOpenMixer: () -> Unit,
  onToggleAmbientPreview: () -> Unit,
  onTryHaptic: (HapticStyle) -> Unit,
  onAddManualRecord: (Boolean, Int, String) -> Unit,
  onDeleteHistoryRecord: (Boolean, String) -> Unit,
  onRequestCalendarPermission: () -> Unit,
  onOpenCalendarAppSettings: () -> Unit,
  onSelectCalendar: (Long) -> Unit,
  onSyncCalendarNow: () -> Unit,
  onExportBackup: () -> Unit,
  onImportBackup: () -> Unit,
  onRestoreAutoBackup: (File) -> Unit,
  onClearAllRecords: () -> Unit,
  onJumpToFocus: () -> Unit,
  scrollState: ScrollState = rememberScrollState(),
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(scrollState)
      .padding(horizontal = 20.dp)
      .padding(bottom = 116.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    ChanghengSubNav(
      labels = MeSubTab.entries.map { it.displayLabel() },
      selectedIndex = MeSubTab.entries.indexOf(subTab),
      onSelect = { onSelectSubTab(MeSubTab.entries[it]) },
    )

    if (subTab == MeSubTab.STATS) {
      StatsSubView(
        settings = settings,
        sessions = sessions,
        workouts = workouts,
        water = water,
        todayMinutes = todayMinutes,
        todayPomodoros = todayPomodoros,
        todayWorkouts = todayWorkouts,
        onAddManualRecord = onAddManualRecord,
        onDeleteHistoryRecord = onDeleteHistoryRecord,
        onJumpToFocus = onJumpToFocus,
      )
    } else {
      SettingsSubView(
        settings = settings,
        ambientSummary = ambientSummary,
        isPreviewingAmbient = isPreviewingAmbient,
        calendarGranted = calendarGranted,
        calendars = calendars,
        calendarStatusText = calendarStatusText,
        autoBackups = autoBackups,
        deepSeekHasKey = deepSeekHasKey,
        onOpenDeepSeekSettings = onOpenDeepSeekSettings,
        onOpenNotesStudio = onOpenNotesStudio,
        onUpdateSettings = onUpdateSettings,
        onSetThemeMode = onSetThemeMode,
        onSetSkin = onSetSkin,
        onSetLang = onSetLang,
        onSetIconFollow = onSetIconFollow,
        onOpenMixer = onOpenMixer,
        onToggleAmbientPreview = onToggleAmbientPreview,
        onTryHaptic = onTryHaptic,
        onRequestCalendarPermission = onRequestCalendarPermission,
        onOpenCalendarAppSettings = onOpenCalendarAppSettings,
        onSelectCalendar = onSelectCalendar,
        onSyncCalendarNow = onSyncCalendarNow,
        onExportBackup = onExportBackup,
        onImportBackup = onImportBackup,
        onRestoreAutoBackup = onRestoreAutoBackup,
        onClearAllRecords = onClearAllRecords,
      )
    }
  }
}

@Composable
private fun StatsSubView(
  settings: AppSettings,
  sessions: List<FocusSession>,
  workouts: List<WorkoutRecord>,
  water: List<WaterEntry>,
  todayMinutes: Int,
  todayPomodoros: Int,
  todayWorkouts: List<WorkoutRecord>,
  onAddManualRecord: (Boolean, Int, String) -> Unit,
  onDeleteHistoryRecord: (Boolean, String) -> Unit,
  onJumpToFocus: () -> Unit,
) {
  val c = LocalChanghengColors.current
  val isEn = LocalIsEnglish.current
  val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
  val dayKeyFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
  val weekDayFmtZh = remember { SimpleDateFormat("E", Locale.CHINA) }
  val weekDayFmtEn = remember { SimpleDateFormat("EEE", Locale.ENGLISH) }

  var selectedHour by remember { mutableIntStateOf(-1) }
  var showAddRecDialog by remember { mutableStateOf(false) }
  var detailRecord by remember { mutableStateOf<UnifiedRecord?>(null) }
  var historyLimit by remember { mutableIntStateOf(15) }

  val totalFocusMin = remember(sessions) { sessions.sumOf { it.durationMin } }
  val todaySportMin = remember(todayWorkouts) { todayWorkouts.sumOf { it.durationMin } }
  val reducedMotion = LocalReducedMotion.current
  val goalPct = (todayMinutes.toFloat() / settings.dailyGoalMin.coerceAtLeast(1)).coerceIn(0f, 1f)
  val animGoalPct by animateFloatAsState(
    targetValue = goalPct,
    animationSpec = if (reducedMotion) tween(0) else spring(dampingRatio = 0.60f, stiffness = Spring.StiffnessMediumLow),
    label = "statsGoalSpring",
  )

  // Streak days
  val streakDays = remember(sessions, workouts) {
    val activeDays = (sessions.map { dayKeyFmt.format(Date(it.endedAt)) } +
      workouts.map { dayKeyFmt.format(Date(it.timestamp)) }).toSet()
    val cal = Calendar.getInstance()
    var streak = 0
    if (dayKeyFmt.format(cal.time) !in activeDays) {
      cal.add(Calendar.DAY_OF_YEAR, -1)
    }
    while (dayKeyFmt.format(cal.time) in activeDays) {
      streak++
      cal.add(Calendar.DAY_OF_YEAR, -1)
    }
    streak
  }

  // 1. Stats Hero Card (Pattern #9: Stacked Card Scroll + Pattern #6: Spring Goal Ring)
  Surface(
    modifier = Modifier.fillMaxWidth().stackedCardScroll(),
    shape = RoundedCornerShape(24.dp),
    color = c.surface,
    border = BorderStroke(1.dp, c.line),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(Brush.radialGradient(listOf(c.focus.copy(alpha = 0.16f), Color.Transparent), radius = 560f))
        .padding(20.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(Icons.Rounded.Schedule, null, tint = c.focus, modifier = Modifier.size(16.dp))
              Text(tr("今日专注", "Today's Focus"), color = c.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              Text("$todayMinutes", color = c.fg, fontSize = 42.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
              Text(tr("分钟", "min"), color = c.muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
            }
            val left = (settings.dailyGoalMin - todayMinutes).coerceAtLeast(0)
            Text(
              if (left == 0) tr("今日目标已达成！", "Daily goal reached!")
              else tr("距目标 ${settings.dailyGoalMin} 分钟还差 $left 分钟", "$left min left to reach ${settings.dailyGoalMin} min goal"),
              color = c.faint,
              fontSize = 12.sp,
            )
          }

          Box(modifier = Modifier.size(78.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
              val sw = 7.dp.toPx()
              drawArc(c.line2, 0f, 360f, false, style = Stroke(sw))
              drawArc(c.focus, -90f, (360f * animGoalPct).coerceIn(0f, 360f), false, style = Stroke(sw, cap = StrokeCap.Round))
            }
            Text("${(goalPct * 100).toInt()}%", color = c.fg, fontSize = 15.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
          }
        }
        HorizontalDivider(color = c.line)
        Text(
          tr("今日运动 $todaySportMin 分钟，共 ${todayWorkouts.size} 次", "Today's workouts: $todaySportMin min (${todayWorkouts.size} session${if (todayWorkouts.size == 1) "" else "s"})"),
          color = c.muted,
          fontSize = 12.sp,
        )
      }
    }
  }

  // 2. 3-cell Stat Grid
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    StatCell("$todayPomodoros", tr("今日番茄", "Pomodoros"), c.focus, Modifier.weight(1f))
    StatCell("$totalFocusMin", tr("累计专注分钟", "Total Min"), c.fg, Modifier.weight(1f))
    StatCell("$streakDays", tr("连续打卡天", "Day Streak"), c.accent2, Modifier.weight(1f))
  }

  // 3. Last 7 Days Dual Bar Chart (Focus + Sport)
  val weekData = remember(sessions, workouts, isEn) {
    val focusMap = sessions.groupBy { dayKeyFmt.format(Date(it.endedAt)) }.mapValues { e -> e.value.sumOf { it.durationMin } }
    val sportMap = workouts.groupBy { dayKeyFmt.format(Date(it.timestamp)) }.mapValues { e -> e.value.sumOf { it.durationMin } }
    val cal = Calendar.getInstance()
    (6 downTo 0).map { back ->
      val d = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -back) }
      val key = dayKeyFmt.format(d.time)
      val lbl = if (back == 0) {
        if (isEn) "Today" else "今"
      } else {
        if (isEn) weekDayFmtEn.format(d.time) else weekDayFmtZh.format(d.time).replace("周", "").replace("星期", "")
      }
      Triple(lbl, focusMap[key] ?: 0, sportMap[key] ?: 0)
    }
  }
  val maxWeek = (weekData.maxOfOrNull { maxOf(it.second, it.third) } ?: 1).coerceAtLeast(10)
  StatsCard(title = tr("近 7 天", "Last 7 Days"), trailing = tr("单位：分钟", "Unit: min")) {
    Row(
      modifier = Modifier.fillMaxWidth().height(110.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Bottom,
    ) {
      weekData.forEach { (lbl, fMin, sMin) ->
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            val fH = ((fMin.toFloat() / maxWeek) * 78f).coerceAtLeast(if (fMin > 0) 4f else 2f)
            val sH = ((sMin.toFloat() / maxWeek) * 78f).coerceAtLeast(if (sMin > 0) 4f else 2f)
            Box(Modifier.width(8.dp).height(fH.dp).clip(RoundedCornerShape(4.dp)).background(if (fMin > 0) c.focus else c.line))
            Box(Modifier.width(8.dp).height(sH.dp).clip(RoundedCornerShape(4.dp)).background(if (sMin > 0) c.sport else c.line))
          }
          Spacer(Modifier.height(6.dp))
          Text(lbl, color = c.faint, fontSize = 10.sp, maxLines = 1)
        }
      }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      LegendDot(c.focus, tr("专注", "Focus"))
      LegendDot(c.sport, tr("运动", "Workout"))
    }
  }

  // 4. 24-Hour Focus Hours Distribution (Last 30 days)
  val cutoff30 = System.currentTimeMillis() - 30L * 86_400_000L
  val recent30 = remember(sessions) { sessions.filter { it.endedAt >= cutoff30 } }
  val hourBuckets = remember(recent30) {
    val arr = IntArray(24)
    val cnt = IntArray(24)
    val cal = Calendar.getInstance()
    recent30.forEach { s ->
      cal.timeInMillis = s.startedAt
      val h = cal.get(Calendar.HOUR_OF_DAY)
      arr[h] += s.durationMin
      cnt[h]++
    }
    arr to cnt
  }
  val maxHour = hourBuckets.first.maxOrNull()?.coerceAtLeast(1) ?: 1
  val bestHour = hourBuckets.first.indices.maxByOrNull { hourBuckets.first[it] } ?: 0
  StatsCard(title = tr("专注时段", "Focus Hours"), trailing = tr("近 30 天", "Last 30 days")) {
    if (recent30.isEmpty()) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(tr("近 30 天还没有专注记录", "No focus sessions in the last 30 days"), color = c.muted, fontSize = 13.sp)
        TextButton(onClick = onJumpToFocus) { Text(tr("开始一个番茄", "Start a Pomodoro"), color = c.accent) }
      }
    } else {
      Text(
        text = tr(
          "你最专注的时段：%02d:00–%02d:59（共 ${hourBuckets.first[bestHour]} 分钟）".format(bestHour, bestHour),
          "Peak focus hour: %02d:00–%02d:59 (${hourBuckets.first[bestHour]} min)".format(bestHour, bestHour),
        ),
        color = c.fg,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
      )
      Row(
        modifier = Modifier.fillMaxWidth().height(86.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
      ) {
        for (h in 0 until 24) {
          val v = hourBuckets.first[h]
          val sel = selectedHour == h || (selectedHour < 0 && h == bestHour)
          val barH = ((v.toFloat() / maxHour) * 74f).coerceAtLeast(3f)
          Box(
            modifier = Modifier
              .weight(1f)
              .height(barH.dp)
              .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
              .background(if (sel) c.focus else if (v > 0) c.focus.copy(alpha = 0.45f) else c.line)
              .clickable { selectedHour = h }
          )
        }
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf("0", "6", "12", "18", "23").forEach { Text(it, color = c.faint, fontSize = 10.sp) }
      }
      val inspectH = if (selectedHour in 0..23) selectedHour else bestHour
      Text(
        text = tr(
          "%02d:00–%02d:59：共 ${hourBuckets.first[inspectH]} 分钟（${hourBuckets.second[inspectH]} 次）".format(inspectH, inspectH),
          "%02d:00–%02d:59: ${hourBuckets.first[inspectH]} min (${hourBuckets.second[inspectH]} sessions)".format(inspectH, inspectH),
        ),
        color = c.muted,
        fontSize = 12.sp,
      )
    }
  }

  // 5. Water Last 7 Days Chart
  val waterWeek = remember(water, isEn) {
    val map = water.groupBy { dayKeyFmt.format(Date(it.timestamp)) }.mapValues { e -> e.value.sumOf { it.ml } }
    val cal = Calendar.getInstance()
    (6 downTo 0).map { back ->
      val d = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -back) }
      val key = dayKeyFmt.format(d.time)
      val lbl = if (back == 0) {
        if (isEn) "Today" else "今"
      } else {
        if (isEn) weekDayFmtEn.format(d.time) else weekDayFmtZh.format(d.time).replace("周", "").replace("星期", "")
      }
      lbl to (map[key] ?: 0)
    }
  }
  val maxWater = (waterWeek.maxOfOrNull { it.second } ?: settings.waterGoal).coerceAtLeast(settings.waterGoal)
  StatsCard(title = tr("饮水 · 近 7 天", "Water · Last 7 Days"), trailing = tr("单位：ml", "Unit: ml")) {
    Row(
      modifier = Modifier.fillMaxWidth().height(92.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Bottom,
    ) {
      waterWeek.forEach { (lbl, ml) ->
        val reached = ml >= settings.waterGoal
        val h = ((ml.toFloat() / maxWater) * 68f).coerceAtLeast(if (ml > 0) 4f else 2f)
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
          Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.BottomCenter) {
            Box(
              Modifier
                .width(14.dp)
                .height(h.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(if (ml == 0) c.line else if (reached) c.water else c.water.copy(alpha = 0.5f))
            )
          }
          Spacer(Modifier.height(6.dp))
          Text(lbl, color = c.faint, fontSize = 10.sp, maxLines = 1)
        }
      }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      LegendDot(c.water, tr("达到目标", "Goal met"))
      LegendDot(c.water.copy(alpha = 0.5f), tr("未达到", "Below goal"))
    }
  }

  // 6. 5-Week Focus Heatmap (35 days)
  val heatDays = remember(sessions) {
    val map = sessions.groupBy { dayKeyFmt.format(Date(it.endedAt)) }.mapValues { e -> e.value.sumOf { it.durationMin } }
    val cal = Calendar.getInstance()
    (34 downTo 0).map { back ->
      val d = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -back) }
      map[dayKeyFmt.format(d.time)] ?: 0
    }
  }
  val heatTotal = heatDays.sum()
  val heatMax = heatDays.maxOrNull()?.coerceAtLeast(1) ?: 1
  StatsCard(title = tr("近 5 周专注", "Last 5 Weeks"), trailing = tr("$heatTotal 分钟", "$heatTotal min")) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
      heatDays.chunked(7).forEach { weekRow ->
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          weekRow.forEach { mins ->
            val alpha = if (mins == 0) 0f else (0.22f + 0.78f * (mins.toFloat() / heatMax)).coerceIn(0.22f, 1f)
            Box(
              modifier = Modifier
                .weight(1f)
                .aspectRatio(1.45f)
                .clip(RoundedCornerShape(6.dp))
                .background(if (mins == 0) c.surface2 else c.focus.copy(alpha = alpha))
            )
          }
        }
      }
    }
  }

  // 7. Task Rank (Last 30 Days)
  val untitledFocusLabel = tr("未命名专注", "Untitled Focus")
  val taskRanks = remember(recent30, untitledFocusLabel) {
    recent30.groupBy { it.task.ifBlank { untitledFocusLabel } }
      .mapValues { e -> e.value.sumOf { it.durationMin } }
      .entries.sortedByDescending { it.value }.take(6)
  }
  StatsCard(title = tr("专注在做什么", "Focus Breakdown"), trailing = tr("近 30 天", "Last 30 days")) {
    if (taskRanks.isEmpty()) {
      Text(tr("暂无分类记录", "No labeled sessions yet"), color = c.faint, fontSize = 12.sp)
    } else {
      val topVal = taskRanks.first().value.coerceAtLeast(1)
      taskRanks.forEach { (name, mins) ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(defaultTagDisplayName(name), color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(tr("$mins 分钟", "$mins min"), color = c.muted, fontSize = 12.sp, style = TextStyle(fontFeatureSettings = "tnum"))
          }
          Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(c.surface2)) {
            Box(Modifier.fillMaxWidth((mins.toFloat() / topVal).coerceIn(0.05f, 1f)).height(6.dp).clip(CircleShape).background(c.focus))
          }
        }
      }
    }
  }

  // 8. Sport Overview
  val weekCut = System.currentTimeMillis() - 7L * 86_400_000L
  val sportTotalMin = workouts.sumOf { it.durationMin }
  val sportWeekMin = workouts.filter { it.timestamp >= weekCut }.sumOf { it.durationMin }
  StatsCard(title = tr("运动概览", "Workout Summary"), trailing = "") {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      StatCell("$sportTotalMin", tr("累计分钟", "Total Min"), c.sport, Modifier.weight(1f))
      StatCell("${workouts.size}", tr("运动次数", "Sessions"), c.sport, Modifier.weight(1f))
      StatCell("$sportWeekMin", tr("本周分钟", "This Week"), c.sport, Modifier.weight(1f))
    }
  }

  // 9. All History Records + Manual Add ("补录")
  val defaultPomoName = tr("专注番茄", "Pomodoro Focus")
  val allRecords = remember(sessions, workouts, defaultPomoName) {
    (sessions.map { UnifiedRecord(true, it.id, it.endedAt, it.durationMin, it.task.ifBlank { defaultPomoName }) } +
      workouts.map { UnifiedRecord(false, it.id, it.timestamp, it.durationMin, it.type) })
      .sortedByDescending { it.timestamp }
  }
  Surface(
    modifier = Modifier.fillMaxWidth().stackedCardScroll(),
    shape = RoundedCornerShape(22.dp),
    color = c.surface,
    border = BorderStroke(1.dp, c.line),
  ) {
    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(tr("全部记录（共 ${allRecords.size} 条）", "All Records (${allRecords.size})"), color = c.fg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Surface(
          onClick = { showAddRecDialog = true },
          shape = CircleShape,
          color = c.accentSoft,
        ) {
          Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Add, null, tint = c.accent, modifier = Modifier.size(14.dp))
            Text(tr("补录", "Add"), color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
          }
        }
      }
      if (allRecords.isEmpty()) {
        Text(tr("还没有专注或运动记录", "No focus or workout records yet"), color = c.faint, fontSize = 12.sp)
      } else {
        allRecords.take(historyLimit).forEachIndexed { idx, rec ->
          key(rec.id) {
            if (idx > 0) HorizontalDivider(color = c.line)
            val displayLbl = if (rec.isFocus) defaultTagDisplayName(rec.label) else sportTypeDisplayName(rec.label)
            CurvedDeletableItem(onDelete = { onDeleteHistoryRecord(rec.isFocus, rec.id) }) {
              Row(
                modifier = Modifier.fillMaxWidth().clickable { detailRecord = rec }.padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(if (rec.isFocus) c.focus else c.sport))
                    Text(displayLbl, color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                  }
                  Text(dateFmt.format(Date(rec.timestamp)), color = c.faint, fontSize = 11.sp)
                }
                Text(
                  text = tr("${rec.durationMin} 分钟", "${rec.durationMin} min"),
                  color = if (rec.isFocus) c.focus else c.sport,
                  fontSize = 14.sp,
                  fontWeight = FontWeight.Bold,
                  style = TextStyle(fontFeatureSettings = "tnum"),
                )
              }
            }
          }
        }
        if (allRecords.size > historyLimit) {
          TextButton(onClick = { historyLimit += 20 }, modifier = Modifier.fillMaxWidth()) {
            Text(tr("显示更多", "Show More"), color = c.muted)
          }
        }
      }
    }
  }

  // Manual Add Record Dialog
  if (showAddRecDialog) {
    var isFocus by remember { mutableStateOf(true) }
    var mins by remember { mutableIntStateOf(25) }
    var label by remember { mutableStateOf("") }
    var sportType by remember { mutableStateOf("跑步") }
    AlertDialog(
      onDismissRequest = { showAddRecDialog = false },
      containerColor = c.surface,
      titleContentColor = c.fg,
      title = { Text(tr("补录记录", "Add Record"), fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(true to tr("专注", "Focus"), false to tr("运动", "Workout")).forEach { (f, txt) ->
              Surface(
                onClick = { isFocus = f; mins = if (f) settings.focusMin else settings.workoutMin },
                shape = CircleShape,
                color = if (isFocus == f) c.accentSoft else c.surface2,
              ) {
                Text(txt, color = if (isFocus == f) c.accent else c.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp))
              }
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("时长：$mins 分钟", "Duration: $mins min"), color = c.fg, fontWeight = FontWeight.SemiBold)
            OutlinedButton(onClick = { mins = (mins - 5).coerceAtLeast(1) }) { Text("-5") }
            OutlinedButton(onClick = { mins = (mins + 5).coerceAtMost(300) }) { Text("+5") }
          }
          if (isFocus) {
            OutlinedTextField(value = label, onValueChange = { label = it.take(40) }, label = { Text(tr("任务标签（可选）", "Task label (optional)")) }, singleLine = true)
          } else {
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              SportTypes.ALL.forEach { st ->
                Surface(onClick = { sportType = st }, shape = CircleShape, color = if (sportType == st) c.sportSoft else c.surface2) {
                  Text(sportTypeDisplayName(st), color = if (sportType == st) c.sport else c.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                }
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onAddManualRecord(isFocus, mins, if (isFocus) label else sportType)
            showAddRecDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
        ) { Text(tr("保存", "Save")) }
      },
      dismissButton = { TextButton(onClick = { showAddRecDialog = false }) { Text(tr("取消", "Cancel"), color = c.muted) } },
    )
  }

  // Record Detail / Delete Dialog
  detailRecord?.let { rec ->
    val displayLbl = if (rec.isFocus) defaultTagDisplayName(rec.label) else sportTypeDisplayName(rec.label)
    AlertDialog(
      onDismissRequest = { detailRecord = null },
      containerColor = c.surface,
      titleContentColor = c.fg,
      title = { Text(if (rec.isFocus) tr("专注记录详情", "Focus Record Details") else tr("运动记录详情", "Workout Record Details"), fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(tr("项目：$displayLbl", "Item: $displayLbl"), color = c.fg)
          Text(tr("时长：${rec.durationMin} 分钟", "Duration: ${rec.durationMin} min"), color = c.muted)
          Text(tr("时间：${dateFmt.format(Date(rec.timestamp))}", "Time: ${dateFmt.format(Date(rec.timestamp))}"), color = c.muted)
        }
      },
      confirmButton = {
        TextButton(onClick = {
          onDeleteHistoryRecord(rec.isFocus, rec.id)
          detailRecord = null
        }) { Text(tr("删除此记录", "Delete Record"), color = c.danger) }
      },
      dismissButton = { TextButton(onClick = { detailRecord = null }) { Text(tr("关闭", "Close"), color = c.muted) } },
    )
  }
}

@Composable
private fun SettingsSubView(
  settings: AppSettings,
  ambientSummary: String,
  isPreviewingAmbient: Boolean,
  calendarGranted: Boolean,
  calendars: List<DeviceCalendarInfo>,
  calendarStatusText: String,
  autoBackups: List<File>,
  deepSeekHasKey: Boolean,
  onOpenDeepSeekSettings: () -> Unit,
  onOpenNotesStudio: () -> Unit,
  onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
  onSetThemeMode: (ThemeMode) -> Unit,
  onSetSkin: (AppSkin) -> Unit,
  onSetLang: (AppLang) -> Unit,
  onSetIconFollow: (Boolean) -> Unit,
  onOpenMixer: () -> Unit,
  onToggleAmbientPreview: () -> Unit,
  onTryHaptic: (HapticStyle) -> Unit,
  onRequestCalendarPermission: () -> Unit,
  onOpenCalendarAppSettings: () -> Unit,
  onSelectCalendar: (Long) -> Unit,
  onSyncCalendarNow: () -> Unit,
  onExportBackup: () -> Unit,
  onImportBackup: () -> Unit,
  onRestoreAutoBackup: (File) -> Unit,
  onClearAllRecords: () -> Unit,
) {
  val c = LocalChanghengColors.current
  val context = LocalContext.current
  val radialTheme = LocalRadialThemeTransition.current
  var showClearConfirm by remember { mutableStateOf(false) }
  var showCalendarHelp by remember { mutableStateOf(false) }
  var showBackupHelp by remember { mutableStateOf(false) }

  // 1. System Calendar Settings Card
  val calendarSwitchRipple = rememberSwitchGroupRippleState()
  SettingsGroup(title = tr("系统日历", "System Calendar")) {
    AnimatedDisclosure(
      expanded = showCalendarHelp,
      onToggle = { showCalendarHelp = !showCalendarHelp },
      headerLabel = tr("日历同步说明", "How calendar sync works"),
    ) {
      Text(
        tr(
          "授权后仅管理常恒创建的日程，不修改其他日程。选择小米账号日历后，云端同步由系统负责。",
          "Only manages events created by Changheng. Choose your Xiaomi/cloud calendar for automatic system cloud sync.",
        ),
        color = c.muted,
        fontSize = 12.sp,
      )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton(onClick = onRequestCalendarPermission, shape = RoundedCornerShape(12.dp)) {
        Text(if (calendarGranted) tr("刷新日历列表", "Refresh Calendars") else tr("授权日历", "Grant Access"), fontSize = 12.sp)
      }
      OutlinedButton(onClick = onOpenCalendarAppSettings, shape = RoundedCornerShape(12.dp)) {
        Text(tr("日历权限设置", "Permissions"), fontSize = 12.sp)
      }
    }
    if (calendars.isNotEmpty()) {
      Text(tr("目标日历", "Target Calendar"), color = c.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
      calendars.forEach { cal ->
        val sel = cal.id == settings.selectedCalendarId
        Surface(
          onClick = { onSelectCalendar(cal.id) },
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
          color = if (sel) c.accentSoft else c.surface2,
          border = BorderStroke(1.dp, if (sel) c.accent else c.line),
        ) {
          Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(cal.name, color = if (sel) c.accent else c.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(cal.account, color = c.faint, fontSize = 11.sp)
          }
        }
      }
    }
    RippleSwitchRow(
      index = 0,
      groupState = calendarSwitchRipple,
      title = tr("自动写入任务与作息", "Auto-sync Tasks & Routines"),
      subtitle = tr("任务按全天写入，作息按设定时间重复", "Tasks sync as all-day events; routines repeat on schedule"),
      checked = settings.calendarSync,
    ) { v ->
      onUpdateSettings { it.copy(calendarSync = v) }
      if (v) onSyncCalendarNow()
    }
    HorizontalDivider(color = c.line)
    RippleSwitchRow(
      index = 1,
      groupState = calendarSwitchRipple,
      title = tr("显示今日日程", "Show Today's Events"),
      subtitle = tr("在「作息与日历」页显示所选日历的今日日程", "Show events from the selected calendar in Plan → Routine"),
      checked = settings.calendarShow,
    ) { v ->
      onUpdateSettings { it.copy(calendarShow = v) }
    }
    if (calendarStatusText.isNotBlank()) {
      Text(calendarStatusText, color = c.faint, fontSize = 11.sp)
    }
    if (calendarGranted) {
      OutlinedButton(onClick = onSyncCalendarNow, shape = RoundedCornerShape(12.dp)) {
        Text(tr("立即同步到系统日历", "Sync to Calendar Now"), fontSize = 12.sp)
      }
    }
  }

  // 2. Appearance, Dynamic Launcher Icon & Language (Pattern #1: Radial Theme Transition from exact tap point)
  SettingsGroup(title = tr("外观与语言", "Appearance & Language")) {
    Text(
      tr("界面风格（全部 5 套主题家族均支持深浅双模式，切换风格自动保持当前深浅）", "Visual style (all 5 theme families support both Dark & Light modes seamlessly)"),
      color = c.muted,
      fontSize = 12.sp,
    )
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      AppSkin.entries.forEach { sk ->
        val on = settings.skin == sk
        var btnRootPos by remember { mutableStateOf(Offset.Zero) }
        Surface(
          modifier = Modifier
            .onGloballyPositioned { btnRootPos = it.positionInRoot() }
            .clip(RoundedCornerShape(12.dp))
            .pointerInput(sk, settings.skin, c.bg, c.accent) {
              detectTapGestures { localTap ->
                if (settings.skin != sk) {
                  radialTheme?.trigger(btnRootPos + localTap, c.bg, c.accent)
                  onSetSkin(sk)
                }
              }
            },
          shape = RoundedCornerShape(12.dp),
          color = if (on) c.accentSoft else c.surface2,
          border = BorderStroke(1.dp, if (on) c.accent else c.line),
        ) {
          Box(modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
            Text(sk.displayLabel(), color = if (on) c.accent else c.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
          }
        }
      }
    }
    HorizontalDivider(color = c.line)
    SwitchRow(
      title = tr("桌面图标跟随风格", "Launcher icon follows style"),
      subtitle = tr("换界面风格时桌面图标一起换（含墨玉金星）；回到桌面后生效", "Updates app icon for Default / Tactical / Astral / Ink Jade when returning Home"),
      checked = settings.iconFollow,
      onCheckedChange = onSetIconFollow,
    )
    if (settings.skin == AppSkin.DEFAULT || settings.skin == AppSkin.TIDE || settings.skin == AppSkin.JADE) {
      HorizontalDivider(color = c.line)
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemeMode.entries.forEach { mode ->
          val active = settings.themeMode == mode
          var modeRootPos by remember { mutableStateOf(Offset.Zero) }
          Surface(
            modifier = Modifier
              .weight(1f)
              .onGloballyPositioned { modeRootPos = it.positionInRoot() }
              .clip(RoundedCornerShape(12.dp))
              .pointerInput(mode, settings.themeMode, c.bg, c.accent) {
                detectTapGestures { localTap ->
                  if (settings.themeMode != mode) {
                    radialTheme?.trigger(modeRootPos + localTap, c.bg, c.accent)
                    onSetThemeMode(mode)
                  }
                }
              },
            shape = RoundedCornerShape(12.dp),
            color = if (active) c.accentSoft else c.surface2,
            border = BorderStroke(1.dp, if (active) c.accent else c.line),
          ) {
            Box(modifier = Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
              Text(mode.displayLabel(), color = if (active) c.accent else c.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
          }
        }
      }
    }
    HorizontalDivider(color = c.line)
    Text(tr("语言 · Language", "Language"), color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      AppLang.entries.forEach { lang ->
        val active = settings.lang == lang
        Surface(
          onClick = { onSetLang(lang) },
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(12.dp),
          color = if (active) c.accentSoft else c.surface2,
          border = BorderStroke(1.dp, if (active) c.accent else c.line),
        ) {
          Box(modifier = Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
            Text(lang.displayLabel(), color = if (active) c.accent else c.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
          }
        }
      }
    }
  }

  // 3. System Permissions & Android 17 Live Capsule
  val liveAllowed = remember(settings.liveNotif) { FocusTimerService.canPostLiveUpdates(context) }
  val exactAlarmOk = remember {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
    } else true
  }
  val batteryOk = remember {
    (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)
  }
  val alertSwitchRipple = rememberSwitchGroupRippleState()
  SettingsGroup(title = tr("后台常驻、灵动岛与锁屏通知", "Resident Mode, Dynamic Island & Lock Screen")) {
    RippleSwitchRow(
      index = 0,
      groupState = alertSwitchRipple,
      title = tr("后台常驻与开机自启", "Background Resident & Auto-Start"),
      subtitle = tr("空闲时也以灵动岛形式常驻后台，开机后自动挂起（需配合小米自启动权限）", "Keep Changheng resident in the top Dynamic Island even when idle, and auto-start on boot"),
      checked = settings.residentBg,
    ) { v ->
      onUpdateSettings { it.copy(residentBg = v) }
      FocusTimerService.dispatch(
        context,
        if (v) FocusTimerService.ACTION_START_RESIDENT else FocusTimerService.ACTION_STOP_RESIDENT,
      )
    }
    HorizontalDivider(color = c.line)
    RippleSwitchRow(
      index = 1,
      groupState = alertSwitchRipple,
      title = tr("系统顶部灵动岛 / 超级岛", "System Dynamic Island / Super Island"),
      subtitle = tr("在顶部状态栏以灵动岛胶囊形式常驻显示倒计时或待命状态", "Show Changheng in the top status bar Dynamic Island capsule"),
      checked = settings.liveNotif,
    ) { v ->
      onUpdateSettings { it.copy(liveNotif = v) }
      FocusTimerService.dispatch(context, FocusTimerService.ACTION_REFRESH_NOTIF)
    }
    HorizontalDivider(color = c.line)
    RippleSwitchRow(
      index = 2,
      groupState = alertSwitchRipple,
      title = tr("锁屏界面倒计时卡片", "Lock Screen Timer Card"),
      subtitle = tr("开启后在锁屏界面显示常恒卡片，关闭则锁屏不显示", "Show or hide the Changheng countdown card on the lock screen"),
      checked = settings.lockscreenCard,
    ) { v ->
      onUpdateSettings { it.copy(lockscreenCard = v) }
      FocusTimerService.dispatch(context, FocusTimerService.ACTION_REFRESH_NOTIF)
    }
    HorizontalDivider(color = c.line)
    RippleSwitchRow(
      index = 3,
      groupState = alertSwitchRipple,
      title = tr("应用内顶部灵动岛", "In-App Dynamic Island"),
      subtitle = tr("计时时在常恒顶部显示可展开控制胶囊", "Show expandable timer pill at the top while running"),
      checked = settings.islandInApp,
    ) { v ->
      onUpdateSettings { it.copy(islandInApp = v) }
    }
    HorizontalDivider(color = c.line)
    PermRow(tr("小米自启动权限", "Auto-Start Permission"), tr("开启后重启手机自动常驻灵动岛", "Enable to auto-start on boot")) {
      FocusTimerService.openAutoStartSettings(context)
    }
    HorizontalDivider(color = c.line)
    PermRow(tr("关闭悬浮横幅 / 通道样式", "Disable Floating Banner Style"), tr("若退出时仍弹大卡片，点此关闭「悬浮通知」保留灵动岛", "Turn off Heads-up / Floating banner while keeping Island on")) {
      FocusTimerService.openChannelSettings(context)
    }
    HorizontalDivider(color = c.line)
    PermRow(tr("系统实时通知", "Live Updates Permission"), if (liveAllowed) tr("已就绪", "Ready") else tr("需开启以展示胶囊", "Enable for live capsule")) {
      FocusTimerService.openLiveUpdatesSettings(context)
    }
    HorizontalDivider(color = c.line)
    PermRow(tr("准时闹钟", "Exact Alarms"), if (exactAlarmOk) tr("已允许", "Allowed") else tr("需开启", "Required")) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        runCatching {
          context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
      }
    }
    HorizontalDivider(color = c.line)
    PermRow(tr("后台无限制运行", "Unrestricted Background"), if (batteryOk) tr("已允许", "Allowed") else tr("建议关闭省电限制", "Disable battery restriction")) {
      runCatching {
        context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
      }
    }
  }

  // 4. Pomodoro Durations
  SettingsGroup(title = tr("番茄时长（分钟）", "Pomodoro Durations (min)")) {
    StepperRow(tr("专注时长", "Focus"), "${settings.focusMin}",
      { onUpdateSettings { it.copy(focusMin = (it.focusMin - 5).coerceIn(5, 120)) } },
      { onUpdateSettings { it.copy(focusMin = (it.focusMin + 5).coerceIn(5, 120)) } })
    HorizontalDivider(color = c.line)
    StepperRow(tr("短休息", "Short Break"), "${settings.shortMin}",
      { onUpdateSettings { it.copy(shortMin = (it.shortMin - 1).coerceIn(1, 60)) } },
      { onUpdateSettings { it.copy(shortMin = (it.shortMin + 1).coerceIn(1, 60)) } })
    HorizontalDivider(color = c.line)
    StepperRow(tr("长休息", "Long Break"), "${settings.longMin}",
      { onUpdateSettings { it.copy(longMin = (it.longMin - 5).coerceIn(5, 90)) } },
      { onUpdateSettings { it.copy(longMin = (it.longMin + 5).coerceIn(5, 90)) } })
    HorizontalDivider(color = c.line)
    StepperRow(tr("长休息间隔", "Long Break Interval"), tr("每 ${settings.longEvery} 个番茄", "Every ${settings.longEvery}"),
      { onUpdateSettings { it.copy(longEvery = (it.longEvery - 1).coerceIn(2, 8)) } },
      { onUpdateSettings { it.copy(longEvery = (it.longEvery + 1).coerceIn(2, 8)) } })
  }

  // 5. Haptics & 5 Try-out Patterns (Pattern #4: Velocity-Based Slider Snap + Pattern #7: Switch Ripple)
  val hapticSwitchRipple = rememberSwitchGroupRippleState()
  SettingsGroup(title = tr("震感与马达反馈（K80 Ultra 适配）", "Haptics & Linear Motor Feedback")) {
    RippleSwitchRow(0, hapticSwitchRipple, tr("触感反馈", "Touch Haptics"), tr("点按按钮、切换页面时的线性马达轻震", "Crisp linear-motor tap on buttons and navigation"), settings.haptics) { v ->
      onUpdateSettings { it.copy(haptics = v) }
    }
    if (settings.haptics) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(tr("触感力度", "Touch Strength"), color = c.muted, fontSize = 12.sp)
        SpringSnapSlider(
          value = settings.hapticLevel.toFloat(),
          onValueChange = { onUpdateSettings { s -> s.copy(hapticLevel = it.roundToInt()) } },
          onValueChangeFinished = { onTryHaptic(HapticStyle.CLICK) },
          valueRange = 0f..100f,
          snapStep = 5f,
          accentColor = c.accent,
          trackColor = c.line2,
          modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        Text("${settings.hapticLevel}%", color = c.muted, fontSize = 12.sp, modifier = Modifier.width(36.dp))
      }
    }
    HorizontalDivider(color = c.line)
    RippleSwitchRow(1, hapticSwitchRipple, tr("提醒震动", "Alert Vibration"), tr("番茄结束、作息到点、喝水提醒", "Vibrate on timer finish, routines, and hydration alerts"), settings.vibrate) { v ->
      onUpdateSettings { it.copy(vibrate = v) }
    }
    if (settings.vibrate) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(tr("提醒力度", "Alert Strength"), color = c.muted, fontSize = 12.sp)
        SpringSnapSlider(
          value = settings.vibeLevel.toFloat(),
          onValueChange = { onUpdateSettings { s -> s.copy(vibeLevel = it.roundToInt()) } },
          onValueChangeFinished = { onTryHaptic(HapticStyle.COMPLETE) },
          valueRange = 0f..100f,
          snapStep = 5f,
          accentColor = c.accent,
          trackColor = c.line2,
          modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        Text("${settings.vibeLevel}%", color = c.muted, fontSize = 12.sp, modifier = Modifier.width(36.dp))
      }
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf(
        tr("轻点", "Tick") to HapticStyle.TICK,
        tr("确认", "Tap") to HapticStyle.CLICK,
        tr("厚重", "Heavy") to HapticStyle.HEAVY,
        tr("完成", "Done") to HapticStyle.COMPLETE,
        tr("提醒", "Alert") to HapticStyle.ALARM,
      ).forEach { (lbl, st) ->
        Surface(
          onClick = { onTryHaptic(st) },
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(10.dp),
          color = c.surface2,
          border = BorderStroke(1.dp, c.line),
        ) {
          Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text(lbl, color = c.fg, fontSize = 11.sp, maxLines = 1)
          }
        }
      }
    }
  }

  // 6. Ambient Sound
  SettingsGroup(title = tr("环境音（56 种离线内置 · 多轨混音与导入）", "Ambient Sound (56 Offline · Multi-Track & Import)")) {
    Row(
      modifier = Modifier.fillMaxWidth().clickable { onOpenMixer() }.padding(vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Rounded.GraphicEq, null, tint = c.accent)
        Column {
          Text(tr("声音库与混音", "Sound Library & Mixer"), color = c.fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
          Text(tr("当前：$ambientSummary", "Active: $ambientSummary"), color = c.muted, fontSize = 12.sp)
        }
      }
      Icon(Icons.Rounded.ChevronRight, null, tint = c.faint)
    }
    HorizontalDivider(color = c.line)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
      Column {
        Text(tr("试听", "Preview"), color = c.fg, fontSize = 14.sp)
        Text(tr("试听 15 秒不会开始计时", "15-second preview without starting the timer"), color = c.muted, fontSize = 12.sp)
      }
      OutlinedButton(onClick = onToggleAmbientPreview, shape = CircleShape) {
        Text(if (isPreviewingAmbient) tr("停止试听", "Stop") else tr("试听 15 秒", "Preview 15s"), fontSize = 12.sp)
      }
    }
  }

  // 7. Water Settings
  SettingsGroup(title = tr("喝水", "Hydration")) {
    StepperRow(tr("每日目标", "Daily Goal"), "${settings.waterGoal} ml",
      { onUpdateSettings { it.copy(waterGoal = (it.waterGoal - 250).coerceIn(500, 5000)) } },
      { onUpdateSettings { it.copy(waterGoal = (it.waterGoal + 250).coerceIn(500, 5000)) } })
    HorizontalDivider(color = c.line)
    StepperRow(tr("一杯的量", "Cup Size"), "${settings.waterCup} ml",
      { onUpdateSettings { it.copy(waterCup = (it.waterCup - 50).coerceIn(50, 1000)) } },
      { onUpdateSettings { it.copy(waterCup = (it.waterCup + 50).coerceIn(50, 1000)) } })
    HorizontalDivider(color = c.line)
    SwitchRow(tr("喝水提醒", "Hydration Reminders"), tr("喝够目标后当天不再提醒", "Stops reminding once daily goal is met"), settings.waterRemind) { v ->
      onUpdateSettings { it.copy(waterRemind = v) }
    }
    HorizontalDivider(color = c.line)
    StepperRow(tr("提醒间隔", "Reminder Interval"), tr("${settings.waterEveryMin} 分钟", "${settings.waterEveryMin} min"),
      { onUpdateSettings { it.copy(waterEveryMin = (it.waterEveryMin - 15).coerceIn(15, 240)) } },
      { onUpdateSettings { it.copy(waterEveryMin = (it.waterEveryMin + 15).coerceIn(15, 240)) } })
  }

  // 8. Goals, Sound Effects & Routine/Workout (Pattern #7: Switch Group Ripple Feedback)
  val goalsSwitchRipple = rememberSwitchGroupRippleState()
  SettingsGroup(title = tr("目标、音效与作息运动", "Goals, Audio & Routine")) {
    StepperRow(tr("每日专注目标", "Daily Focus Goal"), tr("${settings.dailyGoalMin} 分钟", "${settings.dailyGoalMin} min"),
      { onUpdateSettings { it.copy(dailyGoalMin = (it.dailyGoalMin - 30).coerceIn(30, 600)) } },
      { onUpdateSettings { it.copy(dailyGoalMin = (it.dailyGoalMin + 30).coerceIn(30, 600)) } })
    HorizontalDivider(color = c.line)
    StepperRow(tr("默认运动时长", "Default Workout"), tr("${settings.workoutMin} 分钟", "${settings.workoutMin} min"),
      { onUpdateSettings { it.copy(workoutMin = (it.workoutMin - 5).coerceIn(5, 120)) } },
      { onUpdateSettings { it.copy(workoutMin = (it.workoutMin + 5).coerceIn(5, 120)) } })
    HorizontalDivider(color = c.line)
    RippleSwitchRow(0, goalsSwitchRipple, tr("自动开始下一段", "Auto-Start Next"), tr("专注结束后自动进入休息", "Automatically start break after focus ends"), settings.autoNext) { v -> onUpdateSettings { it.copy(autoNext = v) } }
    HorizontalDivider(color = c.line)
    RippleSwitchRow(1, goalsSwitchRipple, tr("按键与界面音效", "UI Sound Effects"), tr("切页、确认按钮与喝水水滴清脆音效", "Crisp click, tab, and water-drop tones"), settings.uiSound) { v -> onUpdateSettings { it.copy(uiSound = v) } }
    HorizontalDivider(color = c.line)
    RippleSwitchRow(2, goalsSwitchRipple, tr("阶段提示音", "Phase Chimes"), tr("专注结束、休息结束和作息到点时响铃", "Play chime when focus, break, or routine ends"), settings.sound) { v -> onUpdateSettings { it.copy(sound = v) } }
    HorizontalDivider(color = c.line)
    RippleSwitchRow(3, goalsSwitchRipple, tr("作息到点提醒", "Routine Alarms"), tr("作息到点推送通知并响铃震动", "Notify with sound and vibration at routine times"), settings.routineAlarm) { v -> onUpdateSettings { it.copy(routineAlarm = v) } }
    HorizontalDivider(color = c.line)
    RippleSwitchRow(4, goalsSwitchRipple, tr("保持屏幕常亮", "Keep Screen Awake"), tr("计时时不自动锁屏", "Prevent screen sleep while timer is active"), settings.keepAwake) { v -> onUpdateSettings { it.copy(keepAwake = v) } }
  }

  // 8.5 Xiaomi Notes & DeepSeek AI
  SettingsGroup(title = tr("小米笔记与 DeepSeek AI", "Xiaomi Notes & DeepSeek AI")) {
    Row(
      modifier = Modifier.fillMaxWidth().clickable { onOpenDeepSeekSettings() }.padding(vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Rounded.AutoAwesome, null, tint = if (c.isDark) XiaomiAmberDark else XiaomiAmber)
        Column {
          Text(tr("DeepSeek API 配置", "DeepSeek API Setup"), color = c.fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
          Text(
            if (deepSeekHasKey) tr("已接入 · ${settings.deepSeekModel}", "Connected · ${settings.deepSeekModel}")
            else tr("未配置 Key · 点此填入以启用笔记 AI 助手", "Not set · Tap to enable AI writing & mind maps"),
            color = if (deepSeekHasKey) c.sport else c.muted,
            fontSize = 12.sp,
          )
        }
      }
      Icon(Icons.Rounded.ChevronRight, null, tint = c.faint)
    }
    HorizontalDivider(color = c.line)
    OutlinedButton(
      onClick = onOpenNotesStudio,
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(12.dp),
    ) {
      Text(tr("直接打开独立小米笔记页（首页底部上拉也可进入）", "Open Xiaomi Notes (or pull bottom on Home)"), fontSize = 12.sp)
    }
  }

  // 9. Data Backup (Export + Import + Auto 7-day snapshots + Clear)
  SettingsGroup(title = tr("数据与备份", "Data & Backup")) {
    AnimatedDisclosure(
      expanded = showBackupHelp,
      onToggle = { showBackupHelp = !showBackupHelp },
      headerLabel = tr("本地存储与备份说明", "Local storage & backup details"),
    ) {
      Text(
        tr(
          "数据保存在常恒独立存储空间，每天自动备份保留近 7 天。支持与旧版常恒完整互导 JSON 备份。",
          "Data is stored locally with automatic 7-day daily snapshots. Full JSON backup compatibility with legacy Changheng.",
        ),
        color = c.muted,
        fontSize = 12.sp,
      )
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(
        onClick = onExportBackup,
        modifier = Modifier.weight(1f),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = c.surface2, contentColor = c.fg),
      ) {
        Icon(Icons.Rounded.FileDownload, null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(tr("导出备份", "Export"), fontSize = 13.sp)
      }
      Button(
        onClick = onImportBackup,
        modifier = Modifier.weight(1f),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = c.surface2, contentColor = c.fg),
      ) {
        Icon(Icons.Rounded.FileUpload, null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(tr("导入备份", "Import"), fontSize = 13.sp)
      }
    }
    if (autoBackups.isNotEmpty()) {
      Text(tr("自动备份（点按恢复）", "Auto Backups (tap to restore)"), color = c.faint, fontSize = 11.sp)
      autoBackups.take(3).forEach { f ->
        Surface(
          onClick = { onRestoreAutoBackup(f) },
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(10.dp),
          color = c.surface2,
        ) {
          Text(f.name, color = c.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
        }
      }
    }
    OutlinedButton(
      onClick = { showClearConfirm = true },
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(14.dp),
      border = BorderStroke(1.dp, c.danger.copy(alpha = 0.5f)),
    ) {
      Icon(Icons.Rounded.DeleteOutline, null, tint = c.danger, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(6.dp))
      Text(tr("清空全部记录", "Clear All Records"), color = c.danger, fontSize = 13.sp)
    }
    Text(
      tr("常恒 2.2.3-native · 纯原生 Kotlin + Jetpack Compose（已融合于 MikuMiku）", "Changheng 2.2.3-native · Native Kotlin + Compose (MikuMiku Integrated)"),
      color = c.faint,
      fontSize = 11.sp,
    )
  }

  if (showClearConfirm) {
    AlertDialog(
      onDismissRequest = { showClearConfirm = false },
      containerColor = c.surface,
      titleContentColor = c.fg,
      title = { Text(tr("确认清空全部记录？", "Clear All Records?"), fontWeight = FontWeight.Bold) },
      text = {
        Text(
          tr(
            "将清空专注、运动和饮水历史记录（保留设置、任务、作息和笔记），建议先导出备份。",
            "Clears focus, workout, and water history (keeps settings, tasks, routines, and notes). Consider exporting a backup first.",
          ),
          color = c.muted,
        )
      },
      confirmButton = {
        Button(
          onClick = { onClearAllRecords(); showClearConfirm = false },
          colors = ButtonDefaults.buttonColors(containerColor = c.danger, contentColor = Color.White),
        ) { Text(tr("确认清空", "Clear")) }
      },
      dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text(tr("取消", "Cancel"), color = c.muted) } },
    )
  }
}

@Composable
private fun StatCell(value: String, label: String, valueColor: Color, modifier: Modifier = Modifier) {
  val c = LocalChanghengColors.current
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(18.dp),
    color = c.surface,
    border = BorderStroke(1.dp, c.line),
  ) {
    Column(
      modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(value, color = valueColor, fontSize = 22.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
      Text(label, color = c.muted, fontSize = 11.sp, textAlign = TextAlign.Center)
    }
  }
}

@Composable
private fun StatsCard(title: String, trailing: String, content: @Composable () -> Unit) {
  val c = LocalChanghengColors.current
  Surface(
    modifier = Modifier.fillMaxWidth().stackedCardScroll(),
    shape = RoundedCornerShape(22.dp),
    color = c.surface,
    border = BorderStroke(1.dp, c.line),
  ) {
    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = c.fg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        if (trailing.isNotBlank()) Text(trailing, color = c.faint, fontSize = 11.sp)
      }
      content()
    }
  }
}

@Composable
private fun LegendDot(color: Color, label: String) {
  val c = LocalChanghengColors.current
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
    Text(label, color = c.faint, fontSize = 11.sp)
  }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
  val c = LocalChanghengColors.current
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(title, color = c.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp))
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(22.dp),
      color = c.surface,
      border = BorderStroke(1.dp, c.line),
    ) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        content()
      }
    }
  }
}

@Composable
private fun PermRow(label: String, status: String, onOpen: () -> Unit) {
  val c = LocalChanghengColors.current
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Icon(Icons.Rounded.NotificationsActive, null, tint = c.muted, modifier = Modifier.size(16.dp))
      Column {
        Text(label, color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text(status, color = c.muted, fontSize = 11.sp)
      }
    }
    OutlinedButton(onClick = onOpen, shape = CircleShape) { Text(tr("去设置", "Settings"), fontSize = 12.sp) }
  }
}

@Composable
private fun StepperRow(label: String, valueText: String, onMinus: () -> Unit, onPlus: () -> Unit) {
  val c = LocalChanghengColors.current
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
    Text(label, color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Surface(onClick = onMinus, shape = CircleShape, color = c.surface2, modifier = Modifier.size(32.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Remove, tr("减少", "Decrease"), tint = c.fg, modifier = Modifier.size(16.dp)) }
      }
      Text(valueText, color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, style = TextStyle(fontFeatureSettings = "tnum"))
      Surface(onClick = onPlus, shape = CircleShape, color = c.surface2, modifier = Modifier.size(32.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, tr("增加", "Increase"), tint = c.fg, modifier = Modifier.size(16.dp)) }
      }
    }
  }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
  val c = LocalChanghengColors.current
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(title, color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
      Text(subtitle, color = c.muted, fontSize = 12.sp)
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.accent),
    )
  }
}
