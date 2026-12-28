package com.eric.changheng.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eric.changheng.model.AppSettings
import com.eric.changheng.model.AppSkin
import com.eric.changheng.model.TaskItem
import com.eric.changheng.model.TimerMode
import com.eric.changheng.model.TimerPhase
import com.eric.changheng.model.TimerRuntimeState
import com.eric.changheng.ui.components.ChanghengRingDial
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.launch
import com.eric.changheng.ui.i18n.defaultTagDisplayName
import com.eric.changheng.ui.i18n.displayLabel
import com.eric.changheng.ui.i18n.tr
import com.eric.changheng.ui.motion.ExpandingTagChip
import com.eric.changheng.ui.motion.LocalReducedMotion
import com.eric.changheng.ui.motion.pressableScale
import com.eric.changheng.ui.theme.LocalChanghengColors
import com.eric.changheng.ui.theme.skinCardCraft
import kotlin.math.roundToInt

@Composable
fun NowScreen(
  timer: TimerRuntimeState,
  settings: AppSettings,
  todayPomodoros: Int,
  todayTasks: List<TaskItem>,
  activeNoteCount: Int,
  deepSeekReady: Boolean,
  ambientSummary: String,
  recentTasks: List<String>,
  onSwitchMode: (TimerMode) -> Unit,
  onToggleStartPause: () -> Unit,
  onReset: () -> Unit,
  onSkip: () -> Unit,
  onExtend5Min: () -> Unit,
  onOpenMixer: () -> Unit,
  onAdjustDuration: (Int) -> Unit,
  onTaskChange: (String) -> Unit,
  onPickRecentTask: (String) -> Unit,
  onClickTasksStrip: () -> Unit,
  onEnterNotes: () -> Unit,
  onPortalThresholdHaptic: () -> Unit,
  scrollState: ScrollState = rememberScrollState(),
) {
  val c = LocalChanghengColors.current
  val density = LocalDensity.current
  val scope = rememberCoroutineScope()
  var showDurationDialog by remember { mutableStateOf(false) }

  // Bottom pull-to-enter Xiaomi Notes portal state
  val thresholdPx = with(density) { 70.dp.toPx() }
  val maxPullPx = with(density) { 132.dp.toPx() }
  val overscrollAnim = remember { Animatable(0f) }
  var thresholdHapticFired by remember { mutableStateOf(false) }

  val bottomPortalConnection = remember(thresholdPx, maxPullPx) {
    object : NestedScrollConnection {
      override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        // If user pulls back down while overscrolled, release tension first
        if (available.y > 0f && overscrollAnim.value > 0f) {
          val next = (overscrollAnim.value - available.y).coerceAtLeast(0f)
          val consumed = overscrollAnim.value - next
          scope.launch { overscrollAnim.snapTo(next) }
          if (next < thresholdPx) thresholdHapticFired = false
          return Offset(0f, consumed)
        }
        return Offset.Zero
      }

      override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        // At the very bottom of Home, dragging upward (available.y < 0) stretches the Notes portal!
        val atBottom = scrollState.value >= (scrollState.maxValue - 2).coerceAtLeast(0)
        if (source == NestedScrollSource.UserInput && atBottom && available.y < 0f) {
          val next = (overscrollAnim.value + (-available.y) * 0.58f).coerceIn(0f, maxPullPx)
          scope.launch { overscrollAnim.snapTo(next) }
          if (next >= thresholdPx && !thresholdHapticFired) {
            thresholdHapticFired = true
            onPortalThresholdHaptic()
          }
          return Offset(0f, available.y)
        }
        return Offset.Zero
      }

      override suspend fun onPreFling(available: Velocity): Velocity {
        val triggered = overscrollAnim.value >= thresholdPx
        thresholdHapticFired = false
        if (triggered) {
          overscrollAnim.snapTo(0f)
          onEnterNotes()
          return available
        }
        if (overscrollAnim.value > 0f) {
          overscrollAnim.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium))
        }
        return Velocity.Zero
      }
    }
  }

  val pullFraction = (overscrollAnim.value / thresholdPx).coerceIn(0f, 1.25f)
  val portalReady = overscrollAnim.value >= thresholdPx

  val statusText = when (timer.phase) {
    TimerPhase.RUNNING -> tr("${timer.mode.label}中", "${timer.mode.displayLabel()} running")
    TimerPhase.PAUSED -> tr("已暂停", "Paused")
    TimerPhase.IDLE -> tr("准备开始", "Ready")
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .nestedScroll(bottomPortalConnection)
      .verticalScroll(scrollState)
      .graphicsLayer { translationY = -overscrollAnim.value * 0.42f }
      .padding(horizontal = 20.dp)
      .padding(bottom = 116.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // Segmented Mode Tabs: 专注 / 短休息 / 长休息
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 4.dp, bottom = 18.dp),
      shape = CircleShape,
      color = c.surface2.copy(alpha = 0.85f),
      border = BorderStroke(1.dp, c.line),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(4.dp),
      ) {
        TimerMode.entries.forEach { mode ->
          val active = mode == timer.mode
          val bg by animateColorAsState(if (active) c.accentSoft else Color.Transparent, tween(220), label = "modeBg")
          val fg by animateColorAsState(if (active) c.accent else c.muted, tween(220), label = "modeFg")
          Box(
            modifier = Modifier
              .weight(1f)
              .clip(CircleShape)
              .background(bg)
              .clickable { onSwitchMode(mode) }
              .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(mode.displayLabel(), color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
          }
        }
      }
    }

    // 60-tick Changheng Ring Dial
    ChanghengRingDial(
      clockText = timer.formattedClock,
      statusText = statusText,
      subtitle = tr("今日第 ${todayPomodoros + 1} 个番茄", "Pomodoro #${todayPomodoros + 1} today"),
      progress = timer.progress,
      isRunning = timer.phase == TimerPhase.RUNNING,
      isIdleFullRing = timer.phase == TimerPhase.IDLE,
      accentColor = c.accent,
      accent2Color = c.accent2,
      onClickClock = { showDurationDialog = true },
    )

    Spacer(Modifier.height(14.dp))

    // Cycle dots: ● ○ ○ ○  本轮 1/4 (Pattern #6: Spring Stepper Progress)
    val cycleLen = settings.longEvery.coerceIn(2, 8)
    val inCycle = (timer.cycleCount % cycleLen)
    val reducedMotion = LocalReducedMotion.current
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      for (i in 0 until cycleLen) {
        val lit = i < inCycle || (i == inCycle && timer.phase == TimerPhase.RUNNING && timer.mode == TimerMode.FOCUS)
        val isCurrentDot = i == inCycle
        val dotW by animateDpAsState(
          targetValue = if (lit) 16.dp else 7.dp,
          animationSpec = if (reducedMotion) tween(0) else spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium),
          label = "cycleDotW$i",
        )
        val dotColor = when {
          !lit -> c.line2
          c.skin == AppSkin.JADE && isCurrentDot -> c.longBreak
          else -> c.accent
        }
        Box(
          modifier = Modifier
            .width(dotW)
            .height(7.dp)
            .clip(CircleShape)
            .background(dotColor)
        )
      }
      Spacer(Modifier.width(4.dp))
      Text(
        text = tr("本轮 ${(inCycle + 1).coerceAtMost(cycleLen)}/$cycleLen", "Round ${(inCycle + 1).coerceAtMost(cycleLen)}/$cycleLen"),
        color = c.muted,
        fontSize = 12.sp,
        style = TextStyle(fontFeatureSettings = "tnum"),
      )
    }

    Spacer(Modifier.height(22.dp))

    // Controls: Reset | Primary Gradient Pill | Skip
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      Surface(
        onClick = onReset,
        shape = CircleShape,
        color = c.surface2,
        border = BorderStroke(1.dp, c.line),
        modifier = Modifier.size(54.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(Icons.Rounded.Refresh, contentDescription = tr("重置", "Reset"), tint = c.muted, modifier = Modifier.size(22.dp))
        }
      }

      val btnFg = if (c.skin == AppSkin.TAC && c.isDark) Color(0xFF121417) else Color.White
      Box(
        modifier = Modifier
          .height(58.dp)
          .width(164.dp)
          .pressableScale(0.95f)
          .shadow(
            elevation = 14.dp,
            shape = CircleShape,
            ambientColor = c.accent.copy(alpha = 0.45f),
            spotColor = c.accent.copy(alpha = 0.45f),
          )
          .clip(CircleShape)
          .background(Brush.horizontalGradient(listOf(c.accent, c.accent2)))
          .clickable { onToggleStartPause() },
        contentAlignment = Alignment.Center,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = if (timer.phase == TimerPhase.RUNNING) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = btnFg,
            modifier = Modifier.size(24.dp),
          )
          Text(
            text = when (timer.phase) {
              TimerPhase.RUNNING -> tr("暂停", "Pause")
              TimerPhase.PAUSED -> tr("继续", "Resume")
              TimerPhase.IDLE -> tr("开始${timer.mode.label}", "Start ${timer.mode.displayLabel()}")
            },
            color = btnFg,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      Surface(
        onClick = onSkip,
        shape = CircleShape,
        color = c.surface2,
        border = BorderStroke(1.dp, c.line),
        modifier = Modifier.size(54.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(Icons.Rounded.SkipNext, contentDescription = tr("跳过", "Skip"), tint = c.muted, modifier = Modifier.size(22.dp))
        }
      }
    }

    Spacer(Modifier.height(18.dp))

    // Quick Pills: 环境音 + (+5分钟 when active)
    Row(
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val hasAmbient = settings.ambientMix.isNotEmpty()
      Surface(
        onClick = onOpenMixer,
        shape = CircleShape,
        color = if (hasAmbient) c.accentSoft else c.surface2,
        border = BorderStroke(1.dp, if (hasAmbient) c.accent.copy(alpha = 0.35f) else c.line),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            Icons.Rounded.GraphicEq,
            contentDescription = null,
            tint = if (hasAmbient) c.accent else c.muted,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = tr("环境音：$ambientSummary", "Ambient: $ambientSummary"),
            color = if (hasAmbient) c.accent else c.muted,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      if (timer.phase != TimerPhase.IDLE) {
        Surface(
          onClick = onExtend5Min,
          shape = CircleShape,
          color = c.surface2,
          border = BorderStroke(1.dp, c.line),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = c.muted, modifier = Modifier.size(16.dp))
            Text(tr("5 分钟", "5 min"), color = c.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
          }
        }
      }
    }

    Spacer(Modifier.height(18.dp))

    // Task Input Box
    OutlinedTextField(
      value = timer.taskLabel,
      onValueChange = onTaskChange,
      placeholder = { Text(tr("这一个番茄要做什么？（可选）", "What are you focusing on? (optional)"), fontSize = 14.sp, color = c.faint) },
      leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Label, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp)) },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(18.dp),
      colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = c.surface,
        unfocusedContainerColor = c.surface,
        focusedBorderColor = c.accent,
        unfocusedBorderColor = c.line,
        focusedTextColor = c.fg,
        unfocusedTextColor = c.fg,
      ),
    )

    if (recentTasks.isNotEmpty()) {
      Spacer(Modifier.height(10.dp))
      LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 2.dp),
      ) {
        items(recentTasks, key = { it }) { tag ->
          val displayTag = defaultTagDisplayName(tag)
          val active = timer.taskLabel == tag || timer.taskLabel == displayTag
          ExpandingTagChip(
            label = displayTag,
            selected = active,
            onClick = { onPickRecentTask(displayTag) },
          )
        }
      }
    }

    Spacer(Modifier.height(14.dp))

    // Original Changheng Today Tasks Strip (#tasksCard / .tstrip)
    val doneTasks = todayTasks.count { it.completed }
    val pendingFirst = todayTasks.firstOrNull { !it.completed }?.title
    val summary = when {
      todayTasks.isEmpty() -> tr("还没有任务，点这里添加", "No tasks yet, tap to add")
      pendingFirst != null -> tr("已完成 $doneTasks/${todayTasks.size} · 下一步：$pendingFirst", "$doneTasks/${todayTasks.size} done · Next: $pendingFirst")
      else -> tr("今日 ${todayTasks.size} 项任务已全部完成", "All ${todayTasks.size} tasks completed today")
    }
    Surface(
      onClick = onClickTasksStrip,
      modifier = Modifier.fillMaxWidth().skinCardCraft().pressableScale(0.98f),
      shape = RoundedCornerShape(20.dp),
      color = c.surface,
      border = BorderStroke(1.dp, c.line),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(c.sportSoft),
          contentAlignment = Alignment.Center,
        ) {
          Icon(Icons.Rounded.Checklist, contentDescription = null, tint = c.sport, modifier = Modifier.size(19.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(tr("今日任务", "Today's Tasks"), color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
          Text(summary, color = c.muted, fontSize = 12.sp, maxLines = 1)
        }
        if (todayTasks.isNotEmpty()) {
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            todayTasks.take(5).forEach { t ->
              Box(
                modifier = Modifier
                  .size(6.dp)
                  .clip(CircleShape)
                  .background(if (t.completed) c.sport else c.line2)
              )
            }
          }
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.faint, modifier = Modifier.size(18.dp))
      }
    }

    Spacer(Modifier.height(14.dp))
    Text(
      text = tr(
        "按系统时间计算，切到后台或锁屏也不会走偏\n专注完成后自动记入统计",
        "Uses system clock — accurate in background or when locked\nCompleted sessions are saved automatically",
      ),
      color = c.faint,
      fontSize = 11.sp,
      textAlign = TextAlign.Center,
      lineHeight = 17.sp,
    )

    // Invisible by default — reveals a minimal elastic cue ONLY while pulling past the bottom of Home
    if (pullFraction > 0.04f) {
      Spacer(Modifier.height(14.dp))
      val cueAlpha = (pullFraction * 1.4f).coerceIn(0f, 1f)
      Row(
        modifier = Modifier.graphicsLayer { alpha = cueAlpha },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          Icons.Rounded.KeyboardArrowUp,
          contentDescription = null,
          tint = if (portalReady) c.accent else c.faint,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = if (portalReady) tr("松手进入笔记", "Release to open Notes") else tr("继续上拉进入笔记", "Keep pulling for Notes"),
          color = if (portalReady) c.accent else c.faint,
          fontSize = 12.sp,
          fontWeight = if (portalReady) FontWeight.SemiBold else FontWeight.Normal,
        )
      }
    }
  }

  if (showDurationDialog) {
    val curMin = ((timer.totalMs / 60_000L).toInt()).coerceIn(1, 120)
    var sliderVal by remember(curMin) { mutableFloatStateOf(curMin.toFloat()) }
    AlertDialog(
      onDismissRequest = { showDurationDialog = false },
      containerColor = c.surface,
      titleContentColor = c.fg,
      textContentColor = c.muted,
      title = { Text(tr("调整本段${timer.mode.label}时长", "Adjust ${timer.mode.displayLabel()} duration"), fontWeight = FontWeight.Bold) },
      text = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = tr("${sliderVal.roundToInt()} 分钟", "${sliderVal.roundToInt()} min"),
            color = c.accent,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum"),
          )
          Spacer(Modifier.height(10.dp))
          Slider(
            value = sliderVal,
            onValueChange = { sliderVal = it },
            valueRange = 5f..120f,
            colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15, 25, 45, 60, 90).forEach { preset ->
              Surface(
                onClick = { sliderVal = preset.toFloat() },
                shape = CircleShape,
                color = if (sliderVal.roundToInt() == preset) c.accentSoft else c.surface2,
              ) {
                Text(
                  text = tr("${preset}分", "${preset}m"),
                  color = if (sliderVal.roundToInt() == preset) c.accent else c.muted,
                  fontSize = 12.sp,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onAdjustDuration(sliderVal.roundToInt())
            showDurationDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
        ) {
          Text(tr("确定", "OK"))
        }
      },
      dismissButton = {
        TextButton(onClick = { showDurationDialog = false }) {
          Text(tr("取消", "Cancel"), color = c.muted)
        }
      },
    )
  }
}
