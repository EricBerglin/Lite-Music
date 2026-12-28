package com.eric.changheng.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eric.changheng.model.AppSettings
import com.eric.changheng.model.SportMode
import com.eric.changheng.model.SportRuntimeState
import com.eric.changheng.model.SportTypes
import com.eric.changheng.model.TimerPhase
import com.eric.changheng.model.WaterEntry
import com.eric.changheng.model.WorkoutRecord
import com.eric.changheng.ui.components.ChanghengRingDial
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import com.eric.changheng.ui.i18n.LocalIsEnglish
import com.eric.changheng.ui.i18n.displayLabel
import com.eric.changheng.ui.i18n.sportTypeDisplayName
import com.eric.changheng.ui.i18n.tr
import com.eric.changheng.ui.motion.ExpandingTagChip
import com.eric.changheng.ui.motion.LocalReducedMotion
import com.eric.changheng.ui.motion.SpringProgressBar
import com.eric.changheng.ui.theme.LocalChanghengColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WellnessScreen(
  settings: AppSettings,
  todayWater: List<WaterEntry>,
  sport: SportRuntimeState,
  todayWorkouts: List<WorkoutRecord>,
  onAddWater: (Int) -> Unit,
  onDeleteWater: (String) -> Unit,
  onSetSportMode: (SportMode) -> Unit,
  onSetSportType: (String) -> Unit,
  onUpdateSportConfig: (durationMin: Int?, workSec: Int?, restSec: Int?, rounds: Int?) -> Unit,
  onToggleSportStartPause: () -> Unit,
  onResetSport: () -> Unit,
  onFinishSport: () -> Unit,
  scrollState: ScrollState = rememberScrollState(),
) {
  val c = LocalChanghengColors.current
  val isEn = LocalIsEnglish.current
  val totalMl = todayWater.sumOf { it.ml }
  val waterPct = (totalMl.toFloat() / settings.waterGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
  val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(scrollState)
      .padding(horizontal = 20.dp)
      .padding(bottom = 116.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    // 1. Today Water Card
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(24.dp),
      color = c.surface,
      border = BorderStroke(1.dp, c.line),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(Brush.radialGradient(listOf(c.water.copy(alpha = 0.14f), Color.Transparent), radius = 540f))
          .padding(18.dp),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.WaterDrop, null, tint = c.water, modifier = Modifier.size(16.dp))
                Text(tr("今日饮水", "Today's Water"), color = c.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
              }
              Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("$totalMl", color = c.fg, fontSize = 34.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
                Text("/ ${settings.waterGoal} ml", color = c.muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 5.dp))
              }
            }
            Surface(shape = CircleShape, color = c.waterSoft) {
              Text(
                text = if (totalMl >= settings.waterGoal) tr("已达标", "Goal Met") else "${(waterPct * 100).toInt()}%",
                color = c.water,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
              )
            }
          }

          SpringProgressBar(
            progress = waterPct,
            color = c.water,
            trackColor = c.waterSoft,
            height = 9.dp,
          )

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(onClick = { onAddWater(100) }, shape = RoundedCornerShape(14.dp), color = c.surface2, border = BorderStroke(1.dp, c.line), modifier = Modifier.weight(0.8f)) {
              Box(modifier = Modifier.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                Text("+100", color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
              }
            }
            Button(
              onClick = { onAddWater(settings.waterCup) },
              modifier = Modifier.weight(1.4f),
              shape = RoundedCornerShape(14.dp),
              colors = ButtonDefaults.buttonColors(containerColor = c.water, contentColor = Color(0xFF0B1C24)),
              contentPadding = PaddingValues(vertical = 11.dp),
            ) {
              Icon(Icons.Rounded.WaterDrop, null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(tr("一杯 ${settings.waterCup}", "Cup ${settings.waterCup}"), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Surface(onClick = { onAddWater(500) }, shape = RoundedCornerShape(14.dp), color = c.surface2, border = BorderStroke(1.dp, c.line), modifier = Modifier.weight(0.8f)) {
              Box(modifier = Modifier.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                Text("+500", color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
              }
            }
          }

          if (todayWater.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              todayWater.forEach { entry ->
                Surface(shape = CircleShape, color = c.surface2, border = BorderStroke(1.dp, c.line), modifier = Modifier.clickable { onDeleteWater(entry.id) }) {
                  Text(
                    text = "${timeFmt.format(Date(entry.timestamp))} · ${entry.ml}",
                    color = c.muted,
                    fontSize = 11.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                  )
                }
              }
            }
          }

          val waterMeta = buildString {
            if (todayWater.isEmpty()) {
              append(if (isEn) "No water logged today. " else "今天还没记录喝水。")
            } else {
              val minsAgo = ((System.currentTimeMillis() - todayWater.maxOf { it.timestamp }) / 60_000L).coerceAtLeast(0L)
              append(
                if (isEn) {
                  if (minsAgo < 1) "Just drank water. " else "Last drink ${minsAgo}m ago. "
                } else {
                  if (minsAgo < 1) "刚刚喝过水。" else "上次喝水 ${minsAgo} 分钟前。"
                }
              )
            }
            when {
              !settings.waterRemind -> append(if (isEn) "Reminders off" else "喝水提醒已关闭")
              totalMl >= settings.waterGoal -> append(if (isEn) "Daily goal met — no more reminders today" else "今天已喝够，不再提醒")
              else -> append(
                if (isEn) "Reminders ${settings.waterStart}–${settings.waterEnd} (every ${settings.waterEveryMin}m)"
                else "提醒时段 ${settings.waterStart}–${settings.waterEnd}（每 ${settings.waterEveryMin} 分钟）"
              )
            }
            if (todayWater.isNotEmpty()) append(if (isEn) " · Tap entry to delete" else " · 点按记录可删除")
          }
          Text(waterMeta, color = c.faint, fontSize = 11.sp, lineHeight = 16.sp)
        }
      }
    }

    // 2. Sport Timer Mode Tabs
    Surface(modifier = Modifier.fillMaxWidth(), shape = CircleShape, color = c.surface2.copy(alpha = 0.85f), border = BorderStroke(1.dp, c.line)) {
      Row(modifier = Modifier.fillMaxWidth().padding(4.dp)) {
        SportMode.entries.forEach { mode ->
          val active = mode == sport.mode
          val bg by animateColorAsState(if (active) c.sportSoft else Color.Transparent, tween(200), label = "spBg")
          val fg by animateColorAsState(if (active) c.sport else c.muted, tween(200), label = "spFg")
          Box(
            modifier = Modifier.weight(1f).clip(CircleShape).background(bg).clickable { onSetSportMode(mode) }.padding(vertical = 10.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(mode.displayLabel(), color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
          }
        }
      }
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)) {
      items(SportTypes.ALL, key = { it }) { tp ->
        val active = tp == sport.sportType
        ExpandingTagChip(
          label = sportTypeDisplayName(tp),
          selected = active,
          onClick = { onSetSportType(tp) },
          activeBg = c.sportSoft,
          activeFg = c.sport,
          activeBorder = c.sport.copy(alpha = 0.5f),
        )
      }
    }

    // Sport Dial + Controls
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
      val spTypeDisp = sportTypeDisplayName(sport.sportType)
      val spStatus = when {
        sport.phase == TimerPhase.IDLE -> tr("准备开始", "Ready")
        sport.phase == TimerPhase.PAUSED -> tr("已暂停", "Paused")
        sport.mode == SportMode.INTERVAL && !sport.isWorkSegment -> tr("间歇休息", "Rest")
        else -> tr("${sport.sportType}中", spTypeDisp)
      }
      val spSub = when (sport.mode) {
        SportMode.STOPWATCH -> "$spTypeDisp · ${sport.mode.displayLabel()}"
        SportMode.COUNTDOWN -> tr("${sport.sportType} · 目标 ${sport.durationMin} 分钟", "$spTypeDisp · ${sport.durationMin}m goal")
        SportMode.INTERVAL -> tr(
          "第 ${sport.currentRound}/${sport.intervalRounds} 轮 · ${if (sport.isWorkSegment) "训练" else "休息"}",
          "Round ${sport.currentRound}/${sport.intervalRounds} · ${if (sport.isWorkSegment) "Work" else "Rest"}",
        )
      }
      val dialAccent = if (sport.mode == SportMode.INTERVAL && !sport.isWorkSegment) c.longBreak else c.sport
      val dialAccent2 = if (sport.mode == SportMode.INTERVAL && !sport.isWorkSegment) Color(0xFFB0C3FF) else Color(0xFF86EBBF)

      ChanghengRingDial(
        clockText = sport.formattedClock,
        statusText = spStatus,
        subtitle = spSub,
        progress = sport.progress,
        isRunning = sport.phase == TimerPhase.RUNNING,
        isIdleFullRing = sport.phase == TimerPhase.IDLE && sport.mode != SportMode.STOPWATCH,
        accentColor = dialAccent,
        accent2Color = dialAccent2,
        onClickClock = {},
      )

      if (sport.mode == SportMode.INTERVAL) {
        Spacer(Modifier.height(10.dp))
        val reducedMotion = LocalReducedMotion.current
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          val count = sport.intervalRounds.coerceAtMost(12)
          for (i in 1..count) {
            val done = i < sport.currentRound
            val current = i == sport.currentRound && sport.phase != TimerPhase.IDLE
            val segW by animateDpAsState(
              targetValue = if (current) 20.dp else 8.dp,
              animationSpec = if (reducedMotion) tween(0) else spring(dampingRatio = 0.54f, stiffness = Spring.StiffnessMedium),
              label = "hiitSeg$i",
            )
            Box(Modifier.width(segW).height(6.dp).clip(CircleShape).background(if (done || current) dialAccent else c.line2))
          }
        }
      }

      Spacer(Modifier.height(18.dp))

      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Surface(onClick = onResetSport, shape = CircleShape, color = c.surface2, border = BorderStroke(1.dp, c.line), modifier = Modifier.size(52.dp)) {
          Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Refresh, null, tint = c.muted, modifier = Modifier.size(21.dp)) }
        }

        Box(
          modifier = Modifier
            .height(56.dp)
            .width(156.dp)
            .shadow(12.dp, CircleShape, ambientColor = dialAccent.copy(alpha = 0.4f))
            .clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(dialAccent, dialAccent2)))
            .clickable { onToggleSportStartPause() },
          contentAlignment = Alignment.Center,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(if (sport.phase == TimerPhase.RUNNING) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color(0xFF0C1C15), modifier = Modifier.size(24.dp))
            Text(
              text = when (sport.phase) {
                TimerPhase.RUNNING -> tr("暂停", "Pause")
                TimerPhase.PAUSED -> tr("继续", "Resume")
                TimerPhase.IDLE -> tr("开始", "Start")
              },
              color = Color(0xFF0C1C15),
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold,
            )
          }
        }

        Surface(onClick = onFinishSport, shape = CircleShape, color = c.surface2, border = BorderStroke(1.dp, c.line), modifier = Modifier.size(52.dp)) {
          Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Stop, null, tint = c.muted, modifier = Modifier.size(21.dp)) }
        }
      }

      if (sport.mode == SportMode.COUNTDOWN) {
        Spacer(Modifier.height(14.dp))
        SportConfigCard {
          MiniStepper(
            tr("运动时长", "Duration"),
            tr("${sport.durationMin} 分", "${sport.durationMin} min"),
            onMinus = { onUpdateSportConfig((sport.durationMin - 5).coerceIn(1, 120), null, null, null) },
            onPlus = { onUpdateSportConfig((sport.durationMin + 5).coerceIn(1, 120), null, null, null) },
          )
        }
      } else if (sport.mode == SportMode.INTERVAL) {
        Spacer(Modifier.height(14.dp))
        SportConfigCard {
          MiniStepper(
            tr("运动秒数", "Work"),
            tr("${sport.intervalWorkSec} 秒", "${sport.intervalWorkSec} s"),
            onMinus = { onUpdateSportConfig(null, (sport.intervalWorkSec - 5).coerceIn(5, 300), null, null) },
            onPlus = { onUpdateSportConfig(null, (sport.intervalWorkSec + 5).coerceIn(5, 300), null, null) },
          )
          HorizontalDivider(color = c.line)
          MiniStepper(
            tr("休息秒数", "Rest"),
            tr("${sport.intervalRestSec} 秒", "${sport.intervalRestSec} s"),
            onMinus = { onUpdateSportConfig(null, null, (sport.intervalRestSec - 5).coerceIn(5, 300), null) },
            onPlus = { onUpdateSportConfig(null, null, (sport.intervalRestSec + 5).coerceIn(5, 300), null) },
          )
          HorizontalDivider(color = c.line)
          MiniStepper(
            tr("训练轮数", "Rounds"),
            tr("${sport.intervalRounds} 轮", "${sport.intervalRounds}"),
            onMinus = { onUpdateSportConfig(null, null, null, (sport.intervalRounds - 1).coerceIn(1, 30)) },
            onPlus = { onUpdateSportConfig(null, null, null, (sport.intervalRounds + 1).coerceIn(1, 30)) },
          )
        }
      }
    }

    // 3. Today Workouts Card
    val wkMin = todayWorkouts.sumOf { it.durationMin }
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = c.surface, border = BorderStroke(1.dp, c.line)) {
      Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text(tr("今日运动", "Today's Workouts"), color = c.fg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
          Text(tr("${todayWorkouts.size} 次 · $wkMin 分钟", "${todayWorkouts.size} sessions · $wkMin min"), color = c.muted, fontSize = 12.sp)
        }
        if (todayWorkouts.isEmpty()) {
          Text(tr("今天还没有运动记录，点上方开始并点 ■ 结束记录", "No workouts today — tap Start above and ■ to finish & save"), color = c.faint, fontSize = 12.sp)
        } else {
          todayWorkouts.forEachIndexed { idx, wk ->
            if (idx > 0) HorizontalDivider(color = c.line)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Column {
                Text(sportTypeDisplayName(wk.type), color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(timeFmt.format(Date(wk.timestamp)), color = c.faint, fontSize = 11.sp)
              }
              Text(tr("${wk.durationMin} 分钟", "${wk.durationMin} min"), color = c.sport, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SportConfigCard(content: @Composable () -> Unit) {
  val c = LocalChanghengColors.current
  Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = c.surface, border = BorderStroke(1.dp, c.line)) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
  }
}

@Composable
private fun MiniStepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
  val c = LocalChanghengColors.current
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
    Text(label, color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Surface(onClick = onMinus, shape = CircleShape, color = c.surface2, modifier = Modifier.size(30.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Remove, null, tint = c.fg, modifier = Modifier.size(15.dp)) }
      }
      Text(value, color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, style = TextStyle(fontFeatureSettings = "tnum"))
      Surface(onClick = onPlus, shape = CircleShape, color = c.surface2, modifier = Modifier.size(30.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, null, tint = c.fg, modifier = Modifier.size(15.dp)) }
      }
    }
  }
}
