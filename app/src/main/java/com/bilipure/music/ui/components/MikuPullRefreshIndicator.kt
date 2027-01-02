package com.bilipure.music.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.LocalReducedMotion
import kotlin.math.PI
import kotlin.math.sin

/**
 * Pure-code MikuMiku signature "M" pull-to-refresh indicator (Scheme 1: One-Stroke Glow Trace):
 * - Pull phase (0..1): Draws a crisp architectural "M" continuously in a single luminous stroke
 *   from bottom-left -> left peak -> center valley -> right peak -> bottom-right with a glowing tip.
 * - Threshold lock (>= 1.0): Fires a subtle haptic tick and an elastic micro-pop.
 * - Refreshing phase: A luminous comet sweeps continuously along the "M" path via PathMeasure
 *   over a softly illuminated ghost track, with subtle floating breath.
 * - Completion flash: Brief full-brightness illumination as the header springs closed.
 *
 * 100% Jetpack Compose Canvas (zero external assets, 120Hz GPU-friendly, Dark Pink & Sunny Blue aware).
 */
@Composable
fun MikuPullRefreshIndicator(
    pullFraction: Float,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
    iconSize: Dp = 28.dp,
    accentColor: Color? = null,
) {
    val palette = LocalBiliPurePalette.current
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val isDark = palette.isDark

    val clampedPull = pullFraction.coerceIn(0f, 1.45f)
    val drawProgress = clampedPull.coerceIn(0f, 1f)
    val overPull = (clampedPull - 1f).coerceAtLeast(0f)

    // Theme-aware brand gradient colors
    val primaryAccent = accentColor ?: palette.brandAccent
    val secondaryGlow = if (isDark) Color(0xFFFF8EC0) else Color(0xFF38BDF8)
    val coreHighlight = if (isDark) Color(0xFFFFFFFF) else Color(0xFFE0F2FE)
    val ghostTrackColor = if (isDark) {
        Color.White.copy(alpha = if (isRefreshing) 0.24f else 0.16f)
    } else {
        Color(0xFF0F172A).copy(alpha = if (isRefreshing) 0.16f else 0.11f)
    }

    // One-shot haptic + elastic micro-pop when pull crosses refresh threshold (1.0f)
    var thresholdTriggered by remember { mutableStateOf(false) }
    val popScale = remember { Animatable(1f) }
    LaunchedEffect(clampedPull >= 1f, isRefreshing) {
        if (!isRefreshing && clampedPull >= 1f && !thresholdTriggered) {
            thresholdTriggered = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (!reducedMotion) {
                popScale.snapTo(1f)
                popScale.animateTo(
                    targetValue = 1.15f,
                    animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing),
                )
                popScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            }
        } else if (clampedPull < 0.2f && !isRefreshing) {
            thresholdTriggered = false
        }
    }

    // Brief full-illumination flash when refreshing finishes
    var wasRefreshing by remember { mutableStateOf(false) }
    val completionFlash = remember { Animatable(0f) }
    LaunchedEffect(isRefreshing) {
        if (wasRefreshing && !isRefreshing) {
            completionFlash.snapTo(1f)
            completionFlash.animateTo(0f, animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing))
        }
        wasRefreshing = isRefreshing
    }

    // Continuous streaming comet phase during refresh (zero composition churn: read inside Canvas!)
    val infiniteTransition = rememberInfiniteTransition(label = "mikuMRefresh")
    val streamPhaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1.48f, // 0..1 sweeps full M, 1..1.48 gracefully lets comet tail exit before next pulse
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1180, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "mikuMStream",
    )
    val breathPhaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "mikuMBreath",
    )

    // Pre-allocated Path & PathMeasure objects reused across draw frames (zero GC pressure at 120Hz!)
    val fullMPath = remember { Path() }
    val segmentPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }

    val visibilityAlpha = if (isRefreshing || completionFlash.value > 0.01f) {
        1f
    } else {
        (drawProgress * 2.4f).coerceIn(0f, 1f)
    }

    Box(
        modifier = modifier.size(iconSize + 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    val breathScale = if (isRefreshing && !reducedMotion) {
                        0.98f + 0.05f * breathPhaseState.value
                    } else {
                        1f
                    }
                    val pullIntroScale = if (isRefreshing) 1f else (0.82f + 0.18f * drawProgress)
                    val elasticStretch = 1f + overPull * 0.08f
                    val totalScale = pullIntroScale * popScale.value * elasticStretch * breathScale
                    scaleX = totalScale
                    scaleY = totalScale
                    alpha = visibilityAlpha
                    translationY = if (isRefreshing && !reducedMotion) {
                        sin(breathPhaseState.value * PI.toFloat()) * (-1.4f.dp.toPx())
                    } else {
                        0f
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            val strokePx = (w * 0.115f).coerceIn(2.4f.dp.toPx(), 4.2f.dp.toPx())

            // Build architectural geometric "M" with micro-smoothed bezier vertices for liquid comet flow
            buildMikuMPath(fullMPath, w, h)
            pathMeasure.setPath(fullMPath, false)
            val totalLen = pathMeasure.length
            if (totalLen <= 0f) return@Canvas

            val baseStroke = Stroke(
                width = strokePx,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )
            val haloStroke = Stroke(
                width = strokePx * 2.35f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )

            // 1. Ghost architectural M skeleton (always keeps the M silhouette crisp & legible)
            drawPath(
                path = fullMPath,
                color = ghostTrackColor,
                style = baseStroke,
            )

            val strokeBrush = Brush.linearGradient(
                colors = listOf(primaryAccent, secondaryGlow, coreHighlight),
                start = Offset(w * 0.12f, h * 0.86f),
                end = Offset(w * 0.88f, h * 0.14f),
            )

            val flash = completionFlash.value
            when {
                isRefreshing -> {
                    if (reducedMotion) {
                        // Accessible calm pulse when reduced motion is enabled
                        val calmAlpha = 0.55f + 0.45f * breathPhaseState.value
                        drawPath(
                            path = fullMPath,
                            brush = strokeBrush,
                            alpha = calmAlpha,
                            style = baseStroke,
                        )
                    } else {
                        // Soft persistent tinted underglow along full M
                        drawPath(
                            path = fullMPath,
                            color = primaryAccent.copy(alpha = if (isDark) 0.22f else 0.18f),
                            style = baseStroke,
                        )

                        // Streaming luminous comet traversing bottom-left -> peaks -> valley -> bottom-right
                        val headFrac = streamPhaseState.value
                        val tailLen = 0.46f
                        val startFrac = (headFrac - tailLen).coerceIn(0f, 1f)
                        val endFrac = headFrac.coerceIn(0f, 1f)

                        if (endFrac > startFrac + 0.004f) {
                            segmentPath.reset()
                            pathMeasure.getSegment(
                                startDistance = totalLen * startFrac,
                                stopDistance = totalLen * endFrac,
                                destination = segmentPath,
                                startWithMoveTo = true,
                            )

                            val tailPos = pathMeasure.getPosition(totalLen * startFrac)
                            val headPos = pathMeasure.getPosition(totalLen * endFrac)
                            val cometBrush = if (tailPos != Offset.Unspecified && headPos != Offset.Unspecified && tailPos != headPos) {
                                Brush.linearGradient(
                                    colorStops = arrayOf(
                                        0.0f to primaryAccent.copy(alpha = 0f),
                                        0.45f to primaryAccent.copy(alpha = 0.85f),
                                        0.85f to secondaryGlow,
                                        1.0f to coreHighlight,
                                    ),
                                    start = tailPos,
                                    end = headPos,
                                )
                            } else {
                                strokeBrush
                            }

                            // Soft outer neon bloom
                            drawPath(
                                path = segmentPath,
                                color = primaryAccent.copy(alpha = if (isDark) 0.28f else 0.20f),
                                style = haloStroke,
                            )
                            // Crisp foreground comet stroke
                            drawPath(
                                path = segmentPath,
                                brush = cometBrush,
                                style = baseStroke,
                            )

                            // Luminous spark head while inside path bounds
                            if (headFrac <= 1.0f && headPos != Offset.Unspecified) {
                                drawCircle(
                                    color = primaryAccent.copy(alpha = if (isDark) 0.42f else 0.30f),
                                    radius = strokePx * 1.35f,
                                    center = headPos,
                                )
                                drawCircle(
                                    color = coreHighlight,
                                    radius = strokePx * 0.52f,
                                    center = headPos,
                                )
                            }
                        }
                    }
                }

                flash > 0.01f -> {
                    // Completion glow-up as the refresh finishes and collapses
                    drawPath(
                        path = fullMPath,
                        color = primaryAccent.copy(alpha = 0.30f * flash),
                        style = haloStroke,
                    )
                    drawPath(
                        path = fullMPath,
                        brush = strokeBrush,
                        alpha = flash,
                        style = baseStroke,
                    )
                }

                drawProgress > 0.015f -> {
                    // Finger-tracked single-stroke drawing from 0% -> 100%
                    val eased = FastOutSlowInEasing.transform(drawProgress)
                    val endDist = totalLen * eased
                    segmentPath.reset()
                    pathMeasure.getSegment(
                        startDistance = 0f,
                        stopDistance = endDist,
                        destination = segmentPath,
                        startWithMoveTo = true,
                    )

                    // Subtle outer halo intensifies as user nears threshold
                    val haloAlpha = (0.14f + 0.18f * drawProgress + overPull * 0.12f).coerceAtMost(0.36f)
                    drawPath(
                        path = segmentPath,
                        color = primaryAccent.copy(alpha = if (isDark) haloAlpha else haloAlpha * 0.75f),
                        style = haloStroke,
                    )

                    // Crisp foreground M stroke
                    drawPath(
                        path = segmentPath,
                        brush = strokeBrush,
                        style = baseStroke,
                    )

                    // Glowing live drawing tip at current progress point
                    val tipPos = pathMeasure.getPosition(endDist)
                    if (tipPos != Offset.Unspecified) {
                        drawCircle(
                            color = primaryAccent.copy(alpha = if (isDark) 0.45f else 0.30f),
                            radius = strokePx * 1.25f,
                            center = tipPos,
                        )
                        drawCircle(
                            color = coreHighlight,
                            radius = strokePx * 0.48f,
                            center = tipPos,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Builds MikuMiku's architectural single-stroke geometric "M" path with micro-rounded quadratic vertices:
 *   P0 (bottom-left) -> P1 (left peak) -> P2 (center valley) -> P3 (right peak) -> P4 (bottom-right)
 */
private fun buildMikuMPath(path: Path, width: Float, height: Float) {
    path.reset()
    val p0 = Offset(width * 0.13f, height * 0.84f)
    val p1 = Offset(width * 0.21f, height * 0.16f)
    val p2 = Offset(width * 0.50f, height * 0.62f)
    val p3 = Offset(width * 0.79f, height * 0.16f)
    val p4 = Offset(width * 0.87f, height * 0.84f)

    // Micro-round factor around each peak/valley vertex so PathMeasure sweeps smoothly without sharp kinks
    fun lerpOffset(a: Offset, b: Offset, t: Float): Offset =
        Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

    val corner = 0.085f
    val p1In = lerpOffset(p1, p0, corner)
    val p1Out = lerpOffset(p1, p2, corner)
    val p2In = lerpOffset(p2, p1, corner)
    val p2Out = lerpOffset(p2, p3, corner)
    val p3In = lerpOffset(p3, p2, corner)
    val p3Out = lerpOffset(p3, p4, corner)

    path.moveTo(p0.x, p0.y)
    path.lineTo(p1In.x, p1In.y)
    path.quadraticTo(p1.x, p1.y, p1Out.x, p1Out.y)
    path.lineTo(p2In.x, p2In.y)
    path.quadraticTo(p2.x, p2.y, p2Out.x, p2Out.y)
    path.lineTo(p3In.x, p3In.y)
    path.quadraticTo(p3.x, p3.y, p3Out.x, p3Out.y)
    path.lineTo(p4.x, p4.y)
}
