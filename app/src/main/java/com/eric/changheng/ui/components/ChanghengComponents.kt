package com.eric.changheng.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eric.changheng.model.AppSkin
import com.eric.changheng.model.AppTab
import com.eric.changheng.model.SportRuntimeState
import com.eric.changheng.model.TimerPhase
import com.eric.changheng.model.TimerRuntimeState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import com.eric.changheng.ui.i18n.LocalIsEnglish
import com.eric.changheng.ui.i18n.displayLabel
import com.eric.changheng.ui.i18n.sportTypeDisplayName
import com.eric.changheng.ui.i18n.tr
import com.eric.changheng.ui.motion.LocalRadialThemeTransition
import com.eric.changheng.ui.motion.LocalReducedMotion
import com.eric.changheng.ui.motion.captureRootCenter
import com.eric.changheng.ui.motion.pressableScale
import com.eric.changheng.ui.theme.LocalChanghengColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-screen Changheng splash intro animation (reproducing original #starIntro across skins):
 * - DEFAULT / TIDE: smooth progress arc draw + 4-point star bloom + "常恒" + "专注 · 作息 · 运动" (1750ms)
 * - TAC: tactical dashed ring + yellow arc + "CHANGHENG // READY" (1800ms)
 * - STAR: falling water drop + 3 expanding ripples + gold diamond seal (2150ms)
 */
@Composable
fun ChanghengSplashIntro(
  skin: AppSkin,
  onFinished: () -> Unit,
) {
  val c = LocalChanghengColors.current
  val reducedMotion = LocalReducedMotion.current
  val arcSweep = remember { Animatable(0f) }
  val starScale = remember { Animatable(0.3f) }
  val textAlpha = remember { Animatable(0f) }
  val rootAlpha = remember { Animatable(1f) }
  var dismissed by remember { mutableStateOf(false) }

  fun finishNow() {
    if (!dismissed) {
      dismissed = true
      onFinished()
    }
  }

  LaunchedEffect(skin, reducedMotion) {
    if (reducedMotion) {
      finishNow()
      return@LaunchedEffect
    }
    launch { arcSweep.animateTo(266f, tween(850, easing = FastOutSlowInEasing)) }
    launch {
      delay(240)
      starScale.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
    }
    launch {
      delay(360)
      textAlpha.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
    }
    val holdMs = when (skin) {
      AppSkin.STAR -> 1650L
      AppSkin.TAC -> 1400L
      else -> 1320L
    }
    delay(holdMs)
    rootAlpha.animateTo(0f, tween(280))
    finishNow()
  }

  val bgColor = when (skin) {
    AppSkin.TAC -> Color(0xFF0E1013)
    AppSkin.STAR -> Color(0xFFF1F6FD)
    AppSkin.JADE -> c.bg
    else -> c.bg
  }
  val arcColor1 = when (skin) {
    AppSkin.TAC -> Color(0xFFFFD21F)
    AppSkin.STAR -> Color(0xFF5B8FD6)
    AppSkin.JADE -> Color(0xFF3AA187)
    else -> Color(0xFFE58A6B)
  }
  val arcColor2 = when (skin) {
    AppSkin.TAC -> Color(0xFFFFE570)
    AppSkin.STAR -> Color(0xFF203B69)
    AppSkin.JADE -> Color(0xFF236E5C)
    else -> Color(0xFFC2613F)
  }
  val sparkColor = when (skin) {
    AppSkin.TAC -> Color.White
    AppSkin.STAR -> Color(0xFFC7AE7D)
    AppSkin.JADE -> if (c.isDark) Color(0xFFD8A15D) else Color(0xFFC88A3E)
    else -> if (c.isDark) Color(0xFFF7F1EC) else Color(0xFF2A2925)
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .alpha(rootAlpha.value)
      .background(bgColor)
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
      ) { finishNow() },
  ) {
    // Top-right Skip pill
    Surface(
      onClick = { finishNow() },
      shape = CircleShape,
      color = c.surface2.copy(alpha = 0.8f),
      border = BorderStroke(1.dp, c.line),
      modifier = Modifier
        .align(Alignment.TopEnd)
        .statusBarsPadding()
        .padding(top = 14.dp, end = 18.dp),
    ) {
      Text(
        text = tr("跳过", "Skip"),
        color = c.muted,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
      )
    }

    Column(
      modifier = Modifier.align(Alignment.Center),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Canvas(modifier = Modifier.size(124.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.38f
        val strokeW = 7.dp.toPx()

        if (skin == AppSkin.TAC) {
          drawCircle(
            color = Color(0x38FFFFFF),
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = strokeW, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 10f))),
          )
        } else {
          drawCircle(
            color = arcColor2.copy(alpha = 0.16f),
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = strokeW),
          )
        }

        drawArc(
          brush = Brush.linearGradient(listOf(arcColor1, arcColor2)),
          startAngle = -90f,
          sweepAngle = arcSweep.value,
          useCenter = false,
          topLeft = Offset(cx - r, cy - r),
          size = Size(r * 2f, r * 2f),
          style = Stroke(width = strokeW, cap = if (skin == AppSkin.TAC) StrokeCap.Butt else StrokeCap.Round),
        )

        val outer = size.minDimension * 0.155f * starScale.value
        val inner = size.minDimension * 0.026f * starScale.value
        val star = Path().apply {
          moveTo(cx, cy - outer)
          lineTo(cx + inner, cy - inner)
          lineTo(cx + outer, cy)
          lineTo(cx + inner, cy + inner)
          lineTo(cx, cy + outer)
          lineTo(cx - inner, cy + inner)
          lineTo(cx - outer, cy)
          lineTo(cx - inner, cy - inner)
          close()
        }
        drawPath(star, color = sparkColor)
      }

      Spacer(Modifier.height(18.dp))

      Text(
        text = tr("常恒", "Changheng"),
        color = if (skin == AppSkin.STAR) Color(0xFF1C2D4A) else c.fg,
        fontSize = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = if (LocalIsEnglish.current) 3.sp else 8.sp,
        modifier = Modifier
          .alpha(textAlpha.value)
          .scale(0.95f + 0.05f * textAlpha.value),
      )

      Spacer(Modifier.height(8.dp))

      Text(
        text = when (skin) {
          AppSkin.TAC -> "CHANGHENG // READY"
          AppSkin.JADE -> tr("如琢如磨 · 静水流深", "Ink Jade · Calm Focus")
          else -> tr("专注 · 作息 · 运动", "Focus · Routine · Move")
        },
        color = when (skin) {
          AppSkin.TAC -> Color(0xFFFFD21F)
          AppSkin.JADE -> if (c.isDark) Color(0xFFD8A15D) else Color(0xFFC88A3E)
          else -> c.muted
        },
        fontSize = 13.sp,
        letterSpacing = 3.sp,
        modifier = Modifier.alpha(textAlpha.value),
      )
    }
  }
}

@Composable
fun ChanghengBrandMark(skin: AppSkin = AppSkin.DEFAULT, modifier: Modifier = Modifier, size: Dp = 32.dp) {
  Canvas(
    modifier = modifier
      .size(size)
      .shadow(elevation = 4.dp, shape = RoundedCornerShape(size * 0.30f), ambientColor = Color(0x44C2613F))
      .clip(RoundedCornerShape(size * 0.30f))
  ) {
    val w = this.size.width
    val h = this.size.height
    when (skin) {
      AppSkin.TAC -> {
        drawRect(Brush.linearGradient(listOf(Color(0xFF2B3036), Color(0xFF121417))))
        drawRect(color = Color(0xFFFFD21F), topLeft = Offset.Zero, size = Size(w * 0.32f, h * 0.08f))
      }
      AppSkin.STAR -> {
        drawRect(Brush.linearGradient(listOf(Color.White, Color(0xFFE6F0FD), Color(0xFFBCD4F3))))
      }
      AppSkin.JADE -> {
        drawRect(Brush.linearGradient(listOf(Color(0xFF182521), Color(0xFF0E1614), Color(0xFF090E0D))))
      }
      else -> {
        drawRect(Brush.linearGradient(listOf(Color(0xFFFBF7EF), Color(0xFFF3EBDC), Color(0xFFE7D9C2))))
      }
    }
    val strokeW = w * 0.085f
    val pad = w * 0.21f
    val arcSize = Size(w - pad * 2, h - pad * 2)
    val arcColors = when (skin) {
      AppSkin.TAC -> listOf(Color(0xFFFFD21F), Color(0xFFFFD21F))
      AppSkin.STAR -> listOf(Color(0xFF5B8FD6), Color(0xFF203B69))
      AppSkin.JADE -> listOf(Color(0xFF3AA187), Color(0xFF236E5C))
      else -> listOf(Color(0xFFE58A6B), Color(0xFFC2613F))
    }
    drawArc(
      color = arcColors.last().copy(alpha = 0.16f),
      startAngle = 0f,
      sweepAngle = 360f,
      useCenter = false,
      topLeft = Offset(pad, pad),
      size = arcSize,
      style = Stroke(width = strokeW),
    )
    drawArc(
      brush = Brush.linearGradient(arcColors),
      startAngle = -90f,
      sweepAngle = 266f,
      useCenter = false,
      topLeft = Offset(pad, pad),
      size = arcSize,
      style = Stroke(width = strokeW, cap = StrokeCap.Round),
    )
    val cx = w / 2f
    val cy = h / 2f
    val outer = w * 0.135f
    val inner = w * 0.025f
    val star = Path().apply {
      moveTo(cx, cy - outer)
      lineTo(cx + inner, cy - inner)
      lineTo(cx + outer, cy)
      lineTo(cx + inner, cy + inner)
      lineTo(cx, cy + outer)
      lineTo(cx - inner, cy + inner)
      lineTo(cx - outer, cy)
      lineTo(cx - inner, cy - inner)
      close()
    }
    val starColor = when (skin) {
      AppSkin.TAC -> Color.White
      AppSkin.STAR -> Color(0xFFC7AE7D)
      AppSkin.JADE -> Color(0xFFD8A15D)
      else -> Color(0xFF2A2925)
    }
    drawPath(star, color = starColor)
  }
}

/**
 * Top bar + expandable in-app Dynamic Island capsule (matches original Changheng header).
 */
@Composable
fun ChanghengTopBar(
  skin: AppSkin,
  todayMinutes: Int,
  dailyGoalMinutes: Int,
  islandEnabled: Boolean,
  timer: TimerRuntimeState,
  sport: SportRuntimeState,
  onExitToHost: (() -> Unit)? = null,
  onClickTodayChip: () -> Unit,
  onToggleDarkLight: () -> Unit,
  onToggleTimerStartPause: () -> Unit,
  onResetTimer: () -> Unit,
  onSkipTimer: () -> Unit,
  onToggleSportStartPause: () -> Unit,
  onJumpToActiveTimer: () -> Unit,
) {
  val c = LocalChanghengColors.current
  val radialTheme = LocalRadialThemeTransition.current
  var toggleBtnCenter by remember { mutableStateOf(Offset.Zero) }
  val goalProgress = (todayMinutes.toFloat() / dailyGoalMinutes.coerceAtLeast(1)).coerceIn(0f, 1f)
  val focusActive = timer.phase != TimerPhase.IDLE
  val sportActive = !focusActive && sport.phase != TimerPhase.IDLE
  val showIsland = islandEnabled && (focusActive || sportActive)
  var expanded by remember(showIsland) { mutableStateOf(false) }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .statusBarsPadding(),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
      // Left: Optional Return-to-MikuMiku button + Brand
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.align(Alignment.CenterStart),
      ) {
        if (onExitToHost != null) {
          Box(
            modifier = Modifier
              .size(32.dp)
              .clip(CircleShape)
              .clickable(onClick = onExitToHost),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = tr("返回 MikuMiku", "Back to MikuMiku"),
              tint = c.fg,
              modifier = Modifier.size(20.dp),
            )
          }
          Spacer(Modifier.width(4.dp))
        }
        ChanghengBrandMark(skin = skin, size = 32.dp)
        Spacer(Modifier.width(10.dp))
        Text(
          text = tr("常恒", "Changheng"),
          color = c.fg,
          fontSize = if (LocalIsEnglish.current) 15.sp else 18.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = if (LocalIsEnglish.current) 0.5.sp else 2.5.sp,
        )
      }

      // Center: In-app Dynamic Island pill when running/paused
      if (showIsland) {
        val isRunning = if (focusActive) timer.phase == TimerPhase.RUNNING else sport.phase == TimerPhase.RUNNING
        val clock = if (focusActive) timer.formattedClock else sport.formattedClock
        val prog = if (focusActive) timer.progress else sport.progress
        val pillAccent = if (focusActive) c.accent else c.sport

        Surface(
          onClick = { expanded = !expanded },
          shape = CircleShape,
          color = Color(0xFF1F1C22),
          border = BorderStroke(1.dp, Color(0x2BFFFFFF)),
          shadowElevation = 8.dp,
          modifier = Modifier.align(Alignment.Center).pressableScale(0.95f),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
          ) {
            Box(
              modifier = Modifier
                .size(6.5.dp)
                .clip(CircleShape)
                .background(if (isRunning) pillAccent else Color(0xFFFFC168))
            )
            Canvas(modifier = Modifier.size(16.dp)) {
              val stroke = 2.dp.toPx()
              drawArc(Color(0x33FFFFFF), 0f, 360f, false, style = Stroke(stroke))
              drawArc(pillAccent, -90f, 360f * (1f - prog).coerceIn(0.04f, 1f), false, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Text(
              text = clock,
              color = pillAccent,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
              style = TextStyle(fontFeatureSettings = "tnum"),
            )
          }
        }

        // Right: One-tap Dark/Light toggle even while Dynamic Island is active
        Surface(
          onClick = {
            radialTheme?.trigger(toggleBtnCenter, c.bg, c.accent)
            onToggleDarkLight()
          },
          shape = CircleShape,
          color = c.surface2.copy(alpha = 0.78f),
          border = BorderStroke(1.dp, c.line),
          modifier = Modifier
            .align(Alignment.CenterEnd)
            .size(34.dp)
            .captureRootCenter { toggleBtnCenter = it }
            .pressableScale(0.92f),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (c.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
              contentDescription = tr("切换浅色/深色", "Toggle Light/Dark"),
              tint = c.muted,
              modifier = Modifier.size(17.dp),
            )
          }
        }
      } else {
        // Right: One-tap Dark/Light toggle + Today focus chip
        Row(
          modifier = Modifier.align(Alignment.CenterEnd),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            onClick = {
              radialTheme?.trigger(toggleBtnCenter, c.bg, c.accent)
              onToggleDarkLight()
            },
            shape = CircleShape,
            color = c.surface2.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, c.line),
            modifier = Modifier
              .size(34.dp)
              .captureRootCenter { toggleBtnCenter = it }
              .pressableScale(0.92f),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = if (c.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                contentDescription = tr("切换浅色/深色", "Toggle Light/Dark"),
                tint = c.muted,
                modifier = Modifier.size(17.dp),
              )
            }
          }
          Surface(
            onClick = onClickTodayChip,
            shape = CircleShape,
            color = c.surface2.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, c.line),
            modifier = Modifier.pressableScale(0.95f),
          ) {
            Row(
              modifier = Modifier.padding(start = 7.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
              Canvas(modifier = Modifier.size(20.dp)) {
                val stroke = 2.8.dp.toPx()
                drawArc(c.line2, 0f, 360f, false, style = Stroke(width = stroke))
                drawArc(c.focus, -90f, 360f * goalProgress, false, style = Stroke(width = stroke, cap = StrokeCap.Round))
              }
              Text(
                text = tr("今日 $todayMinutes 分", "Today $todayMinutes min"),
                color = c.muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
              )
            }
          }
        }
      }
    }

    // Expanded In-App Dynamic Island drawer
    AnimatedVisibility(
      visible = showIsland && expanded,
      enter = fadeIn(tween(180)) + expandVertically(tween(220)),
      exit = fadeOut(tween(150)) + shrinkVertically(tween(180)),
    ) {
      val isRunning = if (focusActive) timer.phase == TimerPhase.RUNNING else sport.phase == TimerPhase.RUNNING
      val label = if (focusActive) {
        if (timer.taskLabel.isNotBlank()) "${timer.mode.displayLabel()} · ${timer.taskLabel}" else timer.mode.displayLabel()
      } else "${sportTypeDisplayName(sport.sportType)} · ${sport.mode.displayLabel()}"
      val clock = if (focusActive) timer.formattedClock else sport.formattedClock
      val prog = if (focusActive) timer.progress else sport.progress
      val pillAccent = if (focusActive) c.accent else c.sport

      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp)
          .padding(bottom = 10.dp),
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF1D1A21),
        border = BorderStroke(1.dp, Color(0x28FFFFFF)),
        shadowElevation = 12.dp,
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f).clickable { expanded = false; onJumpToActiveTimer() }) {
              Text(label, color = Color(0xFFF7F1EC), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text(
                if (isRunning) tr("运行中 · 点此回到计时页", "Running · Tap to open timer") else tr("已暂停", "Paused"),
                color = Color(0xFFA89D9B),
                fontSize = 11.sp,
              )
            }
            Text(
              text = clock,
              color = pillAccent,
              fontSize = 24.sp,
              fontWeight = FontWeight.Bold,
              style = TextStyle(fontFeatureSettings = "tnum"),
            )
          }
          LinearProgressIndicator(
            progress = { prog },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
            color = pillAccent,
            trackColor = Color(0x24FFFFFF),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Surface(
              onClick = { if (focusActive) onToggleTimerStartPause() else onToggleSportStartPause() },
              modifier = Modifier.weight(1f),
              shape = CircleShape,
              color = pillAccent,
            ) {
              Row(
                modifier = Modifier.padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isRunning) tr("暂停", "Pause") else tr("继续", "Resume"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
              }
            }
            if (focusActive) {
              Surface(
                onClick = { onResetTimer(); expanded = false },
                shape = CircleShape,
                color = Color(0x22FFFFFF),
              ) {
                Icon(Icons.Rounded.Refresh, contentDescription = tr("重置", "Reset"), tint = Color(0xFFD8D0CE), modifier = Modifier.padding(8.dp).size(18.dp))
              }
              Surface(
                onClick = { onSkipTimer(); expanded = false },
                shape = CircleShape,
                color = Color(0x22FFFFFF),
              ) {
                Icon(Icons.Rounded.SkipNext, contentDescription = tr("跳过", "Skip"), tint = Color(0xFFD8D0CE), modifier = Modifier.padding(8.dp).size(18.dp))
              }
            }
          }
        }
      }
    }
  }
}

/**
 * Exact Changheng sub-navigation pill bar (e.g. 任务 | 作息与日历 | 笔记, 我的数据 | 偏好设置).
 */
@Composable
fun ChanghengSubNav(
  labels: List<String>,
  selectedIndex: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val c = LocalChanghengColors.current
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = CircleShape,
    color = c.surface2.copy(alpha = 0.85f),
    border = BorderStroke(1.dp, c.line),
  ) {
    Row(modifier = Modifier.padding(4.dp)) {
      labels.forEachIndexed { idx, label ->
        val active = idx == selectedIndex
        val bg by animateColorAsState(if (active) c.subNavActiveBg else Color.Transparent, tween(200), label = "snBg")
        val fg by animateColorAsState(if (active) c.subNavActiveFg else c.muted, tween(200), label = "snFg")
        Box(
          modifier = Modifier
            .weight(1f)
            .clip(CircleShape)
            .background(bg)
            .clickable { onSelect(idx) }
            .padding(vertical = 9.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = label,
            color = fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }
}

@Composable
fun FloatingGlassTabBar(
  selectedTab: AppTab,
  onSelect: (AppTab) -> Unit,
  modifier: Modifier = Modifier,
) {
  val c = LocalChanghengColors.current
  val items: List<Pair<AppTab, ImageVector>> = listOf(
    AppTab.NOW to Icons.Rounded.Schedule,
    AppTab.PLAN to Icons.Rounded.Checklist,
    AppTab.WELLNESS to Icons.Rounded.MonitorHeart,
    AppTab.ME to Icons.Rounded.BarChart,
  )

  Box(
    modifier = modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .padding(horizontal = 20.dp, vertical = 12.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .shadow(
          elevation = if (c.isDark) 20.dp else 14.dp,
          shape = CircleShape,
          ambientColor = Color(0x44000000),
          spotColor = Color(0x44000000),
        ),
      shape = CircleShape,
      color = c.glassBg,
      border = BorderStroke(1.dp, c.glassBorder),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(5.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        items.forEach { (tab, icon) ->
          val active = tab == selectedTab
          val pillBg by animateColorAsState(
            targetValue = if (active) c.accentSoft else Color.Transparent,
            animationSpec = tween(90),
            label = "tabBg",
          )
          val fg by animateColorAsState(
            targetValue = if (active) c.accent else c.muted,
            animationSpec = tween(90),
            label = "tabFg",
          )
          Box(
            modifier = Modifier
              .weight(1f)
              .clip(CircleShape)
              .background(pillBg)
              .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
              ) { onSelect(tab) }
              .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Icon(
                imageVector = icon,
                contentDescription = tab.label,
                tint = fg,
                modifier = Modifier.size(21.dp),
              )
              Text(
                text = tab.displayLabel(),
                color = fg,
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun ChanghengRingDial(
  clockText: String,
  statusText: String,
  subtitle: String,
  progress: Float,
  isRunning: Boolean,
  isIdleFullRing: Boolean,
  accentColor: Color,
  accent2Color: Color,
  onClickClock: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val c = LocalChanghengColors.current
  val reduced = LocalReducedMotion.current
  val animatedProgress by animateFloatAsState(
    targetValue = progress.coerceIn(0f, 1f),
    animationSpec = if (reduced) tween(0) else spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
    label = "dialProgress",
  )
  val infinite = rememberInfiniteTransition(label = "breathe")
  val breatheAlpha by infinite.animateFloat(
    initialValue = 0.25f,
    targetValue = 0.58f,
    animationSpec = infiniteRepeatable(
      animation = tween(2100, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "breatheAlpha",
  )

  Box(
    modifier = modifier.size(286.dp),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val cx = size.width / 2f
      val cy = size.height / 2f
      val outerR = size.minDimension * 0.475f
      val ringR = size.minDimension * 0.405f
      val strokeW = 9.5.dp.toPx()

      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            accentColor.copy(alpha = if (isRunning) breatheAlpha * 0.42f else 0.14f),
            Color.Transparent,
          ),
          center = Offset(cx, cy),
          radius = outerR * 1.12f,
        ),
        radius = outerR * 1.12f,
        center = Offset(cx, cy),
      )

      // Recessed inner dial face (exact #2A242C -> #161317 dark gradient)
      drawCircle(
        brush = Brush.verticalGradient(colors = listOf(c.face1, c.face2)),
        radius = ringR - strokeW * 0.65f,
        center = Offset(cx, cy),
      )

      // 60 radial ticks
      for (i in 0 until 60) {
        val deg = -90.0 + i * 6.0
        val rad = deg * PI / 180.0
        val major = i % 5 == 0
        val tickInner = outerR - (if (major) 9.dp.toPx() else 5.5.dp.toPx())
        val tickOuter = outerR
        val tickLit = if (isIdleFullRing) false else (i.toFloat() / 60f) <= animatedProgress && animatedProgress > 0.001f
        drawLine(
          color = if (tickLit) accentColor else c.line2,
          start = Offset(cx + (tickInner * cos(rad)).toFloat(), cy + (tickInner * sin(rad)).toFloat()),
          end = Offset(cx + (tickOuter * cos(rad)).toFloat(), cy + (tickOuter * sin(rad)).toFloat()),
          strokeWidth = if (major) 2.2.dp.toPx() else 1.25.dp.toPx(),
          cap = StrokeCap.Round,
        )
      }

      val arcTopLeft = Offset(cx - ringR, cy - ringR)
      val arcSize = Size(ringR * 2f, ringR * 2f)
      drawArc(
        color = c.line,
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = arcTopLeft,
        size = arcSize,
        style = Stroke(width = strokeW),
      )

      val sweep = if (isIdleFullRing) 360f else (360f * (1f - animatedProgress)).coerceIn(0f, 360f)
      if (sweep > 0.5f) {
        drawArc(
          brush = Brush.sweepGradient(
            colors = listOf(accentColor, accent2Color, accentColor),
            center = Offset(cx, cy),
          ),
          startAngle = -90f,
          sweepAngle = sweep,
          useCenter = false,
          topLeft = arcTopLeft,
          size = arcSize,
          style = Stroke(width = strokeW, cap = StrokeCap.Round),
        )
      }

      val headAngleRad = ((-90f + sweep) * PI / 180.0)
      val hx = cx + (ringR * cos(headAngleRad)).toFloat()
      val hy = cy + (ringR * sin(headAngleRad)).toFloat()
      val headHalo = if (c.skin == AppSkin.JADE) Color(0xFFD8A15D) else accentColor
      val headCore = if (c.skin == AppSkin.JADE) (if (c.isDark) Color(0xFFEBC285) else Color(0xFFC88A3E)) else Color.White
      drawCircle(color = headHalo.copy(alpha = 0.42f), radius = 9.5.dp.toPx(), center = Offset(hx, hy))
      drawCircle(color = headCore, radius = 4.8.dp.toPx(), center = Offset(hx, hy))
    }

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Surface(
        shape = CircleShape,
        color = c.surface2.copy(alpha = 0.85f),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Box(
            modifier = Modifier
              .size(6.dp)
              .clip(CircleShape)
              .background(if (isRunning) accentColor else c.muted)
          )
          Text(statusText, color = c.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
      }

      Spacer(Modifier.height(8.dp))

      Text(
        text = clockText,
        color = c.fg,
        fontSize = 54.sp,
        fontWeight = FontWeight.Bold,
        style = TextStyle(fontFeatureSettings = "tnum"),
        modifier = Modifier
          .clip(RoundedCornerShape(14.dp))
          .clickable { onClickClock() }
          .padding(horizontal = 8.dp, vertical = 2.dp),
      )

      Spacer(Modifier.height(4.dp))

      Text(
        text = subtitle,
        color = c.muted,
        fontSize = 12.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 42.dp),
      )
    }
  }
}
