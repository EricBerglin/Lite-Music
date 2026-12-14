package com.bilipure.music.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Physics-based motion tokens inspired by BiliMusic's Lucent Motion system:
 * - Real springs for spatial movement (sheets, dock pill, lyrics, press feedback)
 * - Fast-out-slow-in asymmetric curves for enter/exit transitions
 * - GPU-only graphicsLayer transforms to sustain locked 120Hz scrolling & gestures
 */
object BiliPureMotion {
    // Curves matching BiliMusic's motion_tokens.dart
    val PageEasing = CubicBezierEasing(0.20f, 0.80f, 0.20f, 1.00f)
    val DetailEasing = CubicBezierEasing(0.20f, 0.85f, 0.20f, 1.00f)
    val SnapEasing = CubicBezierEasing(0.22f, 1.00f, 0.36f, 1.00f)

    // Springs tuned for 120Hz displays
    fun <T> pageSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 440f,
    )

    fun <T> sheetSpring() = spring<T>(
        dampingRatio = 0.86f,
        stiffness = 380f,
    )

    fun <T> dockTravelSpring() = spring<T>(
        dampingRatio = 0.78f,
        stiffness = 380f,
    )

    fun <T> pressSpring() = spring<T>(
        dampingRatio = 0.75f,
        stiffness = 560f,
    )

    fun <T> lyricScrollSpring() = spring<T>(
        dampingRatio = 1.05f,
        stiffness = 190f,
    )

    fun <T> lyricScaleSpring() = spring<T>(
        dampingRatio = 0.88f,
        stiffness = 140f,
    )

    const val PRESS_SCALE_CARD = 0.97f
    const val PRESS_SCALE_BUTTON = 0.93f
}

/**
 * GPU-composited micro-tactile press bounce (mirrors BiliMusic's BmPressable).
 * Does not consume click events so it composes cleanly alongside Modifier.clickable.
 */
fun Modifier.pressableScale(
    pressedScale: Float = BiliPureMotion.PRESS_SCALE_BUTTON,
    enabled: Boolean = true,
): Modifier = composed {
    if (!enabled) return@composed this
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = BiliPureMotion.pressSpring(),
        label = "pressScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled) {
            awaitPointerEventScope {
                while (true) {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    waitForUpOrCancellation()
                    pressed = false
                }
            }
        }
}
