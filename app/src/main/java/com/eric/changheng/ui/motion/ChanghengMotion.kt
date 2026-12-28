package com.eric.changheng.ui.motion

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eric.changheng.ui.theme.LocalChanghengColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Respects Android's system "Remove animations" / animator_duration_scale == 0f setting.
 */
val LocalReducedMotion = compositionLocalOf { false }

@Composable
fun rememberReducedMotion(): Boolean {
  val context = LocalContext.current
  return remember(context) { isReducedMotionEnabled(context) }
}

fun isReducedMotionEnabled(context: Context): Boolean = runCatching {
  Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)

/**
 * Pattern #1: Radial Theme Transition Controller.
 * Captures the previous theme background/surface color and tap origin so switching dark/light or skin
 * reveals the new theme via an expanding circular mask from the tap point to the farthest screen corner.
 */
@Stable
class RadialThemeTransitionState {
  var active by mutableStateOf(false)
    private set
  var origin by mutableStateOf(Offset.Unspecified)
    private set
  var previousBg by mutableStateOf(Color.Transparent)
    private set
  var previousAccent by mutableStateOf(Color.Transparent)
    private set
  var triggerSeq by mutableIntStateOf(0)
    private set

  fun trigger(fromOrigin: Offset, prevBg: Color, prevAccent: Color) {
    origin = fromOrigin
    previousBg = prevBg
    previousAccent = prevAccent
    active = true
    triggerSeq++
  }

  fun finish() {
    active = false
  }
}

val LocalRadialThemeTransition = compositionLocalOf<RadialThemeTransitionState?> { null }

@Composable
fun RadialThemeRevealOverlay(
  state: RadialThemeTransitionState,
  modifier: Modifier = Modifier,
) {
  val reduced = LocalReducedMotion.current
  val progress = remember { Animatable(0f) }

  LaunchedEffect(state.triggerSeq) {
    if (!state.active) return@LaunchedEffect
    if (reduced) {
      progress.snapTo(1f)
      state.finish()
      return@LaunchedEffect
    }
    progress.snapTo(0f)
    progress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
    )
    state.finish()
  }

  if (!state.active) return

  Canvas(
    modifier = modifier
      .fillMaxSize()
      .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
  ) {
    val cx = if (state.origin == Offset.Unspecified) size.width * 0.5f else state.origin.x.coerceIn(0f, size.width)
    val cy = if (state.origin == Offset.Unspecified) size.height * 0.5f else state.origin.y.coerceIn(0f, size.height)
    val maxR = maxOf(
      hypot(cx, cy),
      hypot(size.width - cx, cy),
      hypot(cx, size.height - cy),
      hypot(size.width - cx, size.height - cy),
    )
    val radius = (maxR * progress.value).coerceAtLeast(1f)

    // Draw old theme cover, then punch out an expanding circular hole so the live new theme underneath reveals cleanly
    drawRect(color = state.previousBg.copy(alpha = (1f - progress.value * 0.18f).coerceIn(0f, 1f)))
    drawCircle(
      color = Color.Transparent,
      radius = radius,
      center = Offset(cx, cy),
      blendMode = BlendMode.Clear,
    )
    // Subtle luminous ring edge along the reveal wave
    val ringAlpha = (1f - progress.value).coerceIn(0f, 1f) * 0.45f
    if (ringAlpha > 0.02f) {
      drawCircle(
        color = state.previousAccent.copy(alpha = ringAlpha),
        radius = radius,
        center = Offset(cx, cy),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()),
      )
    }
  }
}

/**
 * Pattern #4: Velocity-Based Slider Snap.
 * Tracks horizontal drag velocity, allows brief inertia overshoot past release,
 * then springs smoothly onto the nearest snap step (e.g., 5% detent).
 */
@Composable
fun SpringSnapSlider(
  value: Float,
  onValueChange: (Float) -> Unit,
  onValueChangeFinished: () -> Unit = {},
  valueRange: ClosedFloatingPointRange<Float> = 0f..100f,
  snapStep: Float = 5f,
  accentColor: Color = LocalChanghengColors.current.accent,
  trackColor: Color = LocalChanghengColors.current.line2,
  modifier: Modifier = Modifier,
) {
  val reduced = LocalReducedMotion.current
  val scope = rememberCoroutineScope()
  val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1f)
  val animFrac = remember { Animatable(((value - valueRange.start) / span).coerceIn(0f, 1f)) }
  var isDragging by remember { mutableStateOf(false) }
  var widthPx by remember { mutableFloatStateOf(1f) }
  var lastSnappedStep by remember { mutableIntStateOf(-1) }

  LaunchedEffect(value, isDragging) {
    if (!isDragging) {
      val target = ((value - valueRange.start) / span).coerceIn(0f, 1f)
      if (abs(animFrac.value - target) > 0.002f) {
        if (reduced) animFrac.snapTo(target)
        else animFrac.animateTo(target, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium))
      }
    }
  }

  val thumbScale by animateFloatAsState(
    targetValue = if (isDragging) 1.24f else 1f,
    animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
    label = "sliderThumbScale",
  )

  fun fracToValue(f: Float): Float = (valueRange.start + f.coerceIn(0f, 1f) * span)
  fun snapValue(v: Float): Float {
    if (snapStep <= 0f) return v.coerceIn(valueRange.start, valueRange.endInclusive)
    val snapped = ((v - valueRange.start) / snapStep).roundToInt() * snapStep + valueRange.start
    return snapped.coerceIn(valueRange.start, valueRange.endInclusive)
  }

  Box(
    modifier = modifier
      .height(36.dp)
      .onGloballyPositioned { widthPx = it.size.width.toFloat().coerceAtLeast(1f) }
      .pointerInput(valueRange, snapStep, reduced) {
        detectTapGestures { offset ->
          val targetFrac = (offset.x / widthPx).coerceIn(0f, 1f)
          val snappedVal = snapValue(fracToValue(targetFrac))
          val snappedFrac = ((snappedVal - valueRange.start) / span).coerceIn(0f, 1f)
          onValueChange(snappedVal)
          onValueChangeFinished()
          scope.launch {
            if (reduced) animFrac.snapTo(snappedFrac)
            else animFrac.animateTo(snappedFrac, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium))
          }
        }
      }
      .pointerInput(valueRange, snapStep, reduced) {
        val tracker = VelocityTracker()
        detectHorizontalDragGestures(
          onDragStart = { offset ->
            isDragging = true
            tracker.resetTracking()
            val f = (offset.x / widthPx).coerceIn(0f, 1f)
            scope.launch { animFrac.snapTo(f) }
            onValueChange(fracToValue(f))
          },
          onDragEnd = {
            val vx = tracker.calculateVelocity().x
            val rawFrac = animFrac.value
            // Subtle inertia projection scaled by release velocity
            val inertiaDelta = if (reduced) 0f else (vx / widthPx * 0.085f).coerceIn(-0.12f, 0.12f)
            val projectedFrac = (rawFrac + inertiaDelta).coerceIn(0f, 1f)
            val snappedVal = snapValue(fracToValue(projectedFrac))
            val snappedFrac = ((snappedVal - valueRange.start) / span).coerceIn(0f, 1f)
            isDragging = false
            onValueChange(snappedVal)
            onValueChangeFinished()
            scope.launch {
              if (reduced) {
                animFrac.snapTo(snappedFrac)
              } else {
                // Brief overshoot in velocity direction before spring-snapping to the detent
                if (abs(inertiaDelta) > 0.015f) {
                  animFrac.animateTo(
                    targetValue = (snappedFrac + inertiaDelta * 0.35f).coerceIn(0f, 1f),
                    animationSpec = tween(75, easing = FastOutSlowInEasing),
                  )
                }
                animFrac.animateTo(
                  targetValue = snappedFrac,
                  animationSpec = spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMediumLow),
                )
              }
            }
          },
          onDragCancel = { isDragging = false },
          onHorizontalDrag = { change, dragAmount ->
            change.consume()
            tracker.addPosition(change.uptimeMillis, change.position)
            val nextFrac = (animFrac.value + dragAmount / widthPx).coerceIn(0f, 1f)
            scope.launch { animFrac.snapTo(nextFrac) }
            val nextVal = fracToValue(nextFrac)
            val stepIdx = (nextVal / snapStep.coerceAtLeast(1f)).roundToInt()
            if (stepIdx != lastSnappedStep) {
              lastSnappedStep = stepIdx
            }
            onValueChange(nextVal)
          },
        )
      },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxWidth().height(24.dp)) {
      val cy = size.height / 2f
      val pad = 10.dp.toPx()
      val usableW = (size.width - pad * 2f).coerceAtLeast(1f)
      val xThumb = pad + usableW * animFrac.value.coerceIn(0f, 1f)
      val trackH = 5.dp.toPx()

      // Track background
      drawLine(
        color = trackColor,
        start = Offset(pad, cy),
        end = Offset(size.width - pad, cy),
        strokeWidth = trackH,
        cap = StrokeCap.Round,
      )
      // Subtle snap tick dots at 25% / 50% / 75%
      listOf(0.25f, 0.5f, 0.75f).forEach { tick ->
        drawCircle(
          color = trackColor.copy(alpha = 0.85f),
          radius = 1.6.dp.toPx(),
          center = Offset(pad + usableW * tick, cy),
        )
      }
      // Active fill
      drawLine(
        color = accentColor,
        start = Offset(pad, cy),
        end = Offset(xThumb, cy),
        strokeWidth = trackH,
        cap = StrokeCap.Round,
      )
      // Halo when dragging
      if (isDragging) {
        drawCircle(
          color = accentColor.copy(alpha = 0.22f),
          radius = 14.dp.toPx(),
          center = Offset(xThumb, cy),
        )
      }
      // Thumb
      drawCircle(
        color = Color.White,
        radius = 8.5.dp.toPx() * thumbScale,
        center = Offset(xThumb, cy),
      )
      drawCircle(
        color = accentColor,
        radius = 6.5.dp.toPx() * thumbScale,
        center = Offset(xThumb, cy),
      )
    }
  }
}

/**
 * Pattern #5: Animated Text Disclosure.
 * Smoothly measures and animates container height while rotating the trailing chevron 180°.
 */
@Composable
fun AnimatedDisclosure(
  expanded: Boolean,
  onToggle: () -> Unit,
  headerLabel: String,
  headerColor: Color = LocalChanghengColors.current.faint,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val reduced = LocalReducedMotion.current
  val chevronAngle by animateFloatAsState(
    targetValue = if (expanded) 180f else 0f,
    animationSpec = if (reduced) tween(0) else spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
    label = "disclosureChevron",
  )

  Column(
    modifier = modifier
      .fillMaxWidth()
      .animateContentSize(
        animationSpec = if (reduced) tween(0) else spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
      ),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .clickable { onToggle() }
        .padding(vertical = 6.dp, horizontal = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(headerLabel, color = headerColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
      Icon(
        imageVector = Icons.Rounded.ExpandMore,
        contentDescription = null,
        tint = headerColor,
        modifier = Modifier
          .size(18.dp)
          .graphicsLayer { rotationZ = chevronAngle },
      )
    }
    AnimatedVisibility(
      visible = expanded,
      enter = if (reduced) fadeIn(tween(0)) else fadeIn(tween(180)) + expandVertically(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)),
      exit = if (reduced) fadeOut(tween(0)) else fadeOut(tween(140)) + shrinkVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)),
    ) {
      Column(modifier = Modifier.padding(top = 4.dp)) {
        content()
      }
    }
  }
}

/**
 * Pattern #6: Spring Stepper Progress Bar.
 * Smoothly advances with gentle elastic overshoot and settles cleanly without clipping artifacts.
 */
@Composable
fun SpringProgressBar(
  progress: Float,
  color: Color,
  trackColor: Color,
  height: Dp = 6.dp,
  modifier: Modifier = Modifier,
) {
  val reduced = LocalReducedMotion.current
  val target = progress.coerceIn(0f, 1f)
  val animProg by animateFloatAsState(
    targetValue = target,
    animationSpec = if (reduced) tween(0) else spring(dampingRatio = 0.60f, stiffness = Spring.StiffnessMediumLow),
    label = "springProgress",
  )

  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(height)
      .clip(CircleShape)
      .background(trackColor),
  ) {
    val drawFrac = animProg.coerceIn(0f, 1.04f)
    if (drawFrac > 0.001f) {
      Box(
        modifier = Modifier
          .fillMaxWidth(drawFrac.coerceAtMost(1f))
          .height(height)
          .clip(CircleShape)
          .background(color),
      )
    }
  }
}

/**
 * Pattern #7: Ripple Feedback for Related Switches.
 * When one switch in a related settings group is toggled, neighboring switches gently pulse
 * in a staggered wave scaled by distance, without altering their checked states.
 */
@Stable
class SwitchGroupRippleState {
  var lastToggledIndex by mutableIntStateOf(-1)
    private set
  var pulseSeq by mutableLongStateOf(0L)
    private set

  fun notifyToggle(index: Int) {
    lastToggledIndex = index
    pulseSeq++
  }
}

@Composable
fun rememberSwitchGroupRippleState(): SwitchGroupRippleState = remember { SwitchGroupRippleState() }

@Composable
fun RippleSwitchRow(
  index: Int,
  groupState: SwitchGroupRippleState,
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  val c = LocalChanghengColors.current
  val reduced = LocalReducedMotion.current
  val pulseScale = remember { Animatable(1f) }
  val pulseShiftX = remember { Animatable(0f) }
  val glowAlpha = remember { Animatable(0f) }

  LaunchedEffect(groupState.pulseSeq) {
    if (reduced || groupState.pulseSeq == 0L || groupState.lastToggledIndex < 0) return@LaunchedEffect
    val dist = abs(index - groupState.lastToggledIndex)
    if (dist == 0 || dist > 3) return@LaunchedEffect
    delay(dist * 45L)
    val dir = if (index > groupState.lastToggledIndex) 1f else -1f
    val shiftPx = when (dist) {
      1 -> 5.5f * dir
      2 -> 3.0f * dir
      else -> 1.5f * dir
    }
    val peakScale = when (dist) {
      1 -> 1.018f
      2 -> 1.010f
      else -> 1.005f
    }
    val peakGlow = when (dist) {
      1 -> 0.14f
      2 -> 0.08f
      else -> 0.04f
    }
    launch {
      glowAlpha.animateTo(peakGlow, tween(100))
      glowAlpha.animateTo(0f, tween(280))
    }
    launch {
      pulseShiftX.animateTo(shiftPx, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium))
      pulseShiftX.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow))
    }
    pulseScale.animateTo(peakScale, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium))
    pulseScale.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow))
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(c.accent.copy(alpha = glowAlpha.value))
      .graphicsLayer {
        translationX = pulseShiftX.value
        scaleX = pulseScale.value
        scaleY = pulseScale.value
      }
      .padding(horizontal = 4.dp, vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(title, color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
      Text(subtitle, color = c.muted, fontSize = 12.sp)
    }
    Switch(
      checked = checked,
      onCheckedChange = { v ->
        groupState.notifyToggle(index)
        onCheckedChange(v)
      },
      colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.accent),
    )
  }
}

/**
 * Pattern #8: Curved Card Deletion.
 * Swipe left past threshold (or invoke delete callback) to fly the card out along a gentle
 * downward curve with rotation, shrink, and opacity fade; release early to spring right back.
 */
@Composable
fun CurvedDeletableItem(
  onDelete: () -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable (triggerCurvedDelete: () -> Unit) -> Unit,
) {
  val c = LocalChanghengColors.current
  val reduced = LocalReducedMotion.current
  val scope = rememberCoroutineScope()
  val density = LocalDensity.current
  val thresholdPx = with(density) { 108.dp.toPx() }
  val dragX = remember { Animatable(0f) }
  var deleting by remember { mutableStateOf(false) }

  fun launchCurvedDelete() {
    if (deleting) return
    deleting = true
    scope.launch {
      if (!reduced) {
        dragX.animateTo(
          targetValue = -thresholdPx * 2.6f,
          animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        )
      }
      onDelete()
    }
  }

  val progress = (-dragX.value / (thresholdPx * 2.2f)).coerceIn(0f, 1f)
  // Parabolic downward curve + subtle tilt + shrink + fade as the card arcs away
  val curveY = progress * progress * with(density) { 46.dp.toPx() }
  val tiltDeg = -progress * 9f
  val cardScale = 1f - progress * 0.14f
  val cardAlpha = (1f - progress * 0.92f).coerceIn(0f, 1f)

  Box(
    modifier = modifier
      .fillMaxWidth()
      .pointerInput(deleting, reduced) {
        if (deleting) return@pointerInput
        detectHorizontalDragGestures(
          onDragEnd = {
            if (-dragX.value >= thresholdPx) {
              launchCurvedDelete()
            } else {
              scope.launch {
                if (reduced) dragX.snapTo(0f)
                else dragX.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium))
              }
            }
          },
          onDragCancel = {
            scope.launch {
              if (reduced) dragX.snapTo(0f)
              else dragX.animateTo(0f, spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium))
            }
          },
          onHorizontalDrag = { change, dragAmount ->
            // Only intercept leftward swipe so vertical scroll stays silky
            val next = (dragX.value + dragAmount).coerceIn(-thresholdPx * 2.4f, 0f)
            if (next < 0f || dragX.value < 0f) {
              change.consume()
              scope.launch { dragX.snapTo(next) }
            }
          },
        )
      },
  ) {
    // Trash reveal target anchored on the right behind the arcing card
    if (dragX.value < -4f) {
      val iconScale = (0.72f + (progress * 1.4f).coerceAtMost(0.45f))
      Box(
        modifier = Modifier
          .matchParentSize()
          .clip(RoundedCornerShape(16.dp))
          .background(c.danger.copy(alpha = (0.08f + progress * 0.24f).coerceAtMost(0.32f)))
          .padding(end = 18.dp),
        contentAlignment = Alignment.CenterEnd,
      ) {
        Icon(
          imageVector = Icons.Rounded.DeleteOutline,
          contentDescription = null,
          tint = c.danger,
          modifier = Modifier
            .size(22.dp)
            .graphicsLayer {
              scaleX = iconScale
              scaleY = iconScale
            },
        )
      }
    }

    Box(
      modifier = Modifier
        .fillMaxWidth()
        .graphicsLayer {
          translationX = dragX.value
          translationY = curveY
          rotationZ = tiltDeg
          scaleX = cardScale
          scaleY = cardScale
          alpha = cardAlpha
        },
    ) {
      content { launchCurvedDelete() }
    }
  }
}

/**
 * Pattern #9: Stacked Card Scroll.
 * Cards scrolling near the top edge of the viewport smoothly recede with subtle scale,
 * alpha, and depth offset like a physical stack of cards instead of harshly clipping off.
 */
fun Modifier.stackedCardScroll(topThresholdDp: Dp = 136.dp): Modifier = composed {
  val reduced = LocalReducedMotion.current
  if (reduced) return@composed this
  val density = LocalDensity.current
  val thresholdPx = with(density) { topThresholdDp.toPx() }
  val rangePx = with(density) { 210.dp.toPx() }
  var topY by remember { mutableFloatStateOf(thresholdPx + 500f) }

  this
    .onGloballyPositioned { coords ->
      topY = coords.boundsInWindow().top
    }
    .graphicsLayer {
      if (topY < thresholdPx) {
        val ratio = ((thresholdPx - topY) / rangePx).coerceIn(0f, 1f)
        val eased = ratio * (2f - ratio)
        // Temporarily pin/compress top card into a visible layered stack behind incoming cards
        scaleX = 1f - eased * 0.075f
        scaleY = 1f - eased * 0.055f
        alpha = (1f - eased * 0.42f).coerceAtLeast(0.35f)
        translationY = (thresholdPx - topY).coerceAtMost(rangePx * 0.45f) * 0.38f
      }
    }
}

/**
 * Pattern #10: Expanding Tag Selection.
 * Active chip smoothly widens its horizontal breathing room and pops slightly upward,
 * pushing neighboring chips aside fluidly with spring physics and zero overlap.
 */
@Composable
fun ExpandingTagChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  activeBg: Color = LocalChanghengColors.current.accentSoft,
  activeFg: Color = LocalChanghengColors.current.accent,
  activeBorder: Color = LocalChanghengColors.current.accent.copy(alpha = 0.45f),
  inactiveBg: Color = LocalChanghengColors.current.surface2,
  inactiveFg: Color = LocalChanghengColors.current.muted,
  inactiveBorder: Color = LocalChanghengColors.current.line,
  modifier: Modifier = Modifier,
) {
  val reduced = LocalReducedMotion.current
  val horizPad by animateDpAsState(
    targetValue = if (selected) 18.dp else 12.dp,
    animationSpec = if (reduced) tween(0) else spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMedium),
    label = "tagPad",
  )
  val chipScale by animateFloatAsState(
    targetValue = if (selected) 1.05f else 1f,
    animationSpec = if (reduced) tween(0) else spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMedium),
    label = "tagScale",
  )

  Surface(
    onClick = onClick,
    shape = CircleShape,
    color = if (selected) activeBg else inactiveBg,
    border = BorderStroke(1.dp, if (selected) activeBorder else inactiveBorder),
    modifier = modifier.graphicsLayer {
      scaleX = chipScale
      scaleY = chipScale
    },
  ) {
    Text(
      text = label,
      color = if (selected) activeFg else inactiveFg,
      fontSize = 12.sp,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      modifier = Modifier.padding(horizontal = horizPad, vertical = 6.dp),
    )
  }
}

/**
 * Helper modifier to capture the center position in root coordinates of any clickable theme/skin button
 * so Radial Theme Transition expands right from the user's finger.
 */
fun Modifier.captureRootCenter(onCenter: (Offset) -> Unit): Modifier = onGloballyPositioned { coords ->
  val pos = coords.positionInRoot()
  onCenter(Offset(pos.x + coords.size.width / 2f, pos.y + coords.size.height / 2f))
}

/**
 * Unified interruptible physical spring press micro-scale feedback.
 * Observes pointer press/release passively (Initial pass) so it composes seamlessly with
 * any `Surface(onClick=...)` or `Modifier.clickable` without consuming touch events.
 */
fun Modifier.pressableScale(pressedScale: Float = 0.96f): Modifier = composed {
  val reduced = LocalReducedMotion.current
  if (reduced) return@composed this
  var pressed by remember { mutableStateOf(false) }
  val scale by animateFloatAsState(
    targetValue = if (pressed) pressedScale else 1f,
    animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
    label = "pressableScale",
  )
  this
    .pointerInput(Unit) {
      awaitPointerEventScope {
        while (true) {
          val event = awaitPointerEvent(PointerEventPass.Initial)
          val anyDown = event.changes.any { it.pressed }
          if (pressed != anyDown) pressed = anyDown
        }
      }
    }
    .graphicsLayer {
      scaleX = scale
      scaleY = scale
    }
}
