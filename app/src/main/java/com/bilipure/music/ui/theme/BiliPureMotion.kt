package com.bilipure.music.ui.theme

import android.provider.Settings
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext

/**
 * CompositionLocal broadcasting whether Reduced Motion is active
 * (either via Android system animator scale == 0 or user's in-app 「减少动态效果」 toggle).
 */
val LocalReducedMotion = compositionLocalOf { false }

/**
 * High-level semantic navigation transition kinds across MikuMiku.
 */
enum class NavMotionKind {
    /** Sibling root tab shift toward the right (e.g. Home -> Mine). */
    ROOT_TAB_NEXT,
    /** Sibling root tab shift toward the left (e.g. Mine -> Home). */
    ROOT_TAB_PREV,
    /** Hierarchical forward push (detail, artist, reader, playlist, profile, browser). */
    PUSH,
    /** Hierarchical backward pop (exact spatial inverse of PUSH). */
    POP,
    /** Task/modal screen opening (Search, Algorithm Studio, Settings, AI Match). */
    MODAL_OPEN,
    /** Task/modal screen closing. */
    MODAL_CLOSE,
    /** Floor switch: 1F Music Home -> 2F Video Home (enters smoothly from above). */
    FLOOR_TO_VIDEO,
    /** Floor switch: 2F Video Home -> 1F Music Home (enters smoothly from below). */
    FLOOR_TO_MUSIC,
    /** Immersive media enter (Video Player, Live Player, Vertical Video Feed). */
    MEDIA_ENTER,
    /** Immersive media exit. */
    MEDIA_EXIT,
    /** Signature horizontal parallax: Vertical Video Feed -> Video Detail Player. */
    VERTICAL_TO_DETAIL,
    /** Signature horizontal parallax reverse: Video Detail Player -> Vertical Video Feed. */
    DETAIL_TO_VERTICAL,
    /** Cross-module replacement or fallback. */
    REPLACE,
}

/**
 * Semantic classification of any screen/route used by [NavMotionResolver] to infer
 * natural directionality without relying on brittle enum ordinals.
 */
enum class NavRouteRole {
    MUSIC_ROOT_HOME,
    MUSIC_ROOT_MINE,
    VIDEO_FLOOR_HOME,
    MODAL_TASK,
    MEDIA_PLAYER,
    VERTICAL_VIDEO_FEED,
    STANDARD_DETAIL,
}

/**
 * Pure, deterministic resolver for page-to-page transition directionality.
 * Respects explicit back/pop intent (`isBackNavigation`) and actual route roles so
 * entering from different entry points always produces symmetric, spatially accurate motion.
 */
object NavMotionResolver {

    fun resolve(
        fromRole: NavRouteRole,
        toRole: NavRouteRole,
        isBackNavigation: Boolean = false,
        sameRouteKey: Boolean = false,
    ): NavMotionKind {
        if (sameRouteKey) return NavMotionKind.REPLACE

        // 1. Signature Vertical Video Feed <-> Detail Player parallax
        if (fromRole == NavRouteRole.VERTICAL_VIDEO_FEED && toRole == NavRouteRole.MEDIA_PLAYER) {
            return NavMotionKind.VERTICAL_TO_DETAIL
        }
        if (fromRole == NavRouteRole.MEDIA_PLAYER && toRole == NavRouteRole.VERTICAL_VIDEO_FEED) {
            return NavMotionKind.DETAIL_TO_VERTICAL
        }

        // 2. Two-floor spatial relationship: 1F Music <-> 2F Video
        val fromIsMusicRoot = fromRole == NavRouteRole.MUSIC_ROOT_HOME || fromRole == NavRouteRole.MUSIC_ROOT_MINE
        val toIsMusicRoot = toRole == NavRouteRole.MUSIC_ROOT_HOME || toRole == NavRouteRole.MUSIC_ROOT_MINE
        if (fromIsMusicRoot && toRole == NavRouteRole.VIDEO_FLOOR_HOME) {
            return NavMotionKind.FLOOR_TO_VIDEO
        }
        if (fromRole == NavRouteRole.VIDEO_FLOOR_HOME && toIsMusicRoot) {
            return NavMotionKind.FLOOR_TO_MUSIC
        }

        // 3. Sibling 1F Root Tabs (Home <-> Mine)
        if (fromRole == NavRouteRole.MUSIC_ROOT_HOME && toRole == NavRouteRole.MUSIC_ROOT_MINE) {
            return NavMotionKind.ROOT_TAB_NEXT
        }
        if (fromRole == NavRouteRole.MUSIC_ROOT_MINE && toRole == NavRouteRole.MUSIC_ROOT_HOME) {
            return NavMotionKind.ROOT_TAB_PREV
        }

        // 4. Returning to a root floor (Video Home or Music Root)
        val toIsAnyRoot = toIsMusicRoot || toRole == NavRouteRole.VIDEO_FLOOR_HOME
        val fromIsAnyRoot = fromIsMusicRoot || fromRole == NavRouteRole.VIDEO_FLOOR_HOME
        if (toIsAnyRoot && !fromIsAnyRoot) {
            return when (fromRole) {
                NavRouteRole.MODAL_TASK -> NavMotionKind.MODAL_CLOSE
                NavRouteRole.MEDIA_PLAYER, NavRouteRole.VERTICAL_VIDEO_FEED -> NavMotionKind.MEDIA_EXIT
                else -> NavMotionKind.POP
            }
        }

        // 5. Explicit back navigation between sub-pages
        if (isBackNavigation) {
            return when (fromRole) {
                NavRouteRole.MODAL_TASK -> NavMotionKind.MODAL_CLOSE
                NavRouteRole.MEDIA_PLAYER, NavRouteRole.VERTICAL_VIDEO_FEED -> NavMotionKind.MEDIA_EXIT
                else -> NavMotionKind.POP
            }
        }

        // 6. Forward entry into a sub-page
        return when (toRole) {
            NavRouteRole.MODAL_TASK -> NavMotionKind.MODAL_OPEN
            NavRouteRole.MEDIA_PLAYER, NavRouteRole.VERTICAL_VIDEO_FEED -> NavMotionKind.MEDIA_ENTER
            NavRouteRole.STANDARD_DETAIL -> NavMotionKind.PUSH
            else -> NavMotionKind.REPLACE
        }
    }
}

/**
 * Checks Android's system animator scale combined with the user's in-app preference.
 */
@Composable
fun rememberEffectiveReducedMotion(appReducedMotion: Boolean): Boolean {
    val context = LocalContext.current
    val systemAnimDisabled = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
    return appReducedMotion || systemAnimDisabled
}

/**
 * Physics-based unified motion system for MikuMiku (HyperOS × iOS × Material 3):
 * - Real springs for spatial movement (sheets, drawers, dock pill, lyrics, press feedback)
 * - Asymmetric fast-out-slow-in curves for enter/exit page transitions
 * - GPU-only graphicsLayer transforms to sustain locked 120Hz scrolling & gestures
 * - Full Reduced Motion support
 */
object BiliPureMotion {
    // Curves matching BiliMusic's Lucent Motion tokens
    val PageEasing = CubicBezierEasing(0.20f, 0.80f, 0.20f, 1.00f)
    val DetailEasing = CubicBezierEasing(0.20f, 0.85f, 0.20f, 1.00f)
    val SnapEasing = CubicBezierEasing(0.22f, 1.00f, 0.36f, 1.00f)
    val ExitEasing = CubicBezierEasing(0.30f, 0.00f, 0.80f, 0.15f)

    // Unified durations (ms)
    const val ROOT_TAB_ENTER_MS = 220
    const val ROOT_TAB_EXIT_MS = 170
    const val PAGE_PUSH_ENTER_MS = 280
    const val PAGE_PUSH_EXIT_MS = 240
    const val PAGE_POP_ENTER_MS = 240
    const val PAGE_POP_EXIT_MS = 220
    const val MODAL_OPEN_MS = 250
    const val MODAL_CLOSE_MS = 200
    const val MEDIA_ENTER_MS = 280
    const val MEDIA_EXIT_MS = 230
    const val FLOOR_SWITCH_MS = 300
    const val DRAWER_ENTER_MS = 260
    const val DRAWER_EXIT_MS = 210
    const val REDUCED_FADE_MS = 120

    // Springs tuned for 120Hz displays
    fun <T> pageSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 440f,
    )

    fun <T> sheetSpring() = spring<T>(
        dampingRatio = 0.88f,
        stiffness = 390f,
    )

    fun <T> drawerSpring() = spring<T>(
        dampingRatio = 0.90f,
        stiffness = 400f,
    )

    fun <T> dockTravelSpring() = spring<T>(
        dampingRatio = 0.78f,
        stiffness = 380f,
    )

    fun <T> pressSpring() = spring<T>(
        dampingRatio = 0.78f,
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
    const val PRESS_SCALE_BUTTON = 0.94f

    /**
     * Builds the unified [ContentTransform] for any semantic [NavMotionKind].
     * Respects [reducedMotion] cleanly with crisp, zero-displacement cross-fades.
     */
    fun pageTransitionSpec(
        kind: NavMotionKind,
        reducedMotion: Boolean = false,
    ): ContentTransform {
        if (reducedMotion) {
            return (fadeIn(tween(REDUCED_FADE_MS)) togetherWith fadeOut(tween(REDUCED_FADE_MS)))
        }
        return when (kind) {
            NavMotionKind.ROOT_TAB_NEXT -> {
                (slideInHorizontally(tween(ROOT_TAB_ENTER_MS, easing = PageEasing)) { (it * 0.06f).toInt() } +
                    fadeIn(tween(ROOT_TAB_ENTER_MS, easing = PageEasing)))
                    .togetherWith(
                        slideOutHorizontally(tween(ROOT_TAB_EXIT_MS, easing = PageEasing)) { -(it * 0.05f).toInt() } +
                            fadeOut(tween(ROOT_TAB_EXIT_MS)),
                    )
            }

            NavMotionKind.ROOT_TAB_PREV -> {
                (slideInHorizontally(tween(ROOT_TAB_ENTER_MS, easing = PageEasing)) { -(it * 0.06f).toInt() } +
                    fadeIn(tween(ROOT_TAB_ENTER_MS, easing = PageEasing)))
                    .togetherWith(
                        slideOutHorizontally(tween(ROOT_TAB_EXIT_MS, easing = PageEasing)) { (it * 0.05f).toInt() } +
                            fadeOut(tween(ROOT_TAB_EXIT_MS)),
                    )
            }

            NavMotionKind.PUSH -> {
                (slideInHorizontally(tween(PAGE_PUSH_ENTER_MS, easing = PageEasing)) { (it * 0.26f).toInt() } +
                    fadeIn(tween(220, easing = PageEasing)) +
                    scaleIn(initialScale = 0.985f, animationSpec = tween(PAGE_PUSH_ENTER_MS, easing = PageEasing)))
                    .togetherWith(
                        slideOutHorizontally(tween(PAGE_PUSH_EXIT_MS, easing = PageEasing)) { -(it * 0.09f).toInt() } +
                            scaleOut(targetScale = 0.975f, animationSpec = tween(PAGE_PUSH_EXIT_MS, easing = PageEasing)) +
                            fadeOut(tween(200)),
                    ).apply { targetContentZIndex = 1f }
            }

            NavMotionKind.POP -> {
                (slideInHorizontally(tween(PAGE_POP_ENTER_MS, easing = PageEasing)) { -(it * 0.09f).toInt() } +
                    scaleIn(initialScale = 0.975f, animationSpec = tween(PAGE_POP_ENTER_MS, easing = PageEasing)) +
                    fadeIn(tween(200)))
                    .togetherWith(
                        slideOutHorizontally(tween(PAGE_POP_EXIT_MS, easing = PageEasing)) { (it * 0.28f).toInt() } +
                            fadeOut(tween(180)),
                    ).apply { targetContentZIndex = 0f }
            }

            NavMotionKind.MODAL_OPEN -> {
                (slideInVertically(tween(MODAL_OPEN_MS, easing = DetailEasing)) { (it * 0.08f).toInt() } +
                    fadeIn(tween(200, easing = DetailEasing)) +
                    scaleIn(initialScale = 0.975f, animationSpec = tween(MODAL_OPEN_MS, easing = DetailEasing)))
                    .togetherWith(
                        scaleOut(targetScale = 0.985f, animationSpec = tween(200)) +
                            fadeOut(tween(160)),
                    ).apply { targetContentZIndex = 1f }
            }

            NavMotionKind.MODAL_CLOSE -> {
                (scaleIn(initialScale = 0.985f, animationSpec = tween(MODAL_CLOSE_MS, easing = PageEasing)) +
                    fadeIn(tween(180)))
                    .togetherWith(
                        slideOutVertically(tween(MODAL_CLOSE_MS, easing = PageEasing)) { (it * 0.08f).toInt() } +
                            fadeOut(tween(160)),
                    ).apply { targetContentZIndex = 0f }
            }

            NavMotionKind.FLOOR_TO_VIDEO -> {
                // 2F Video enters smoothly from above while 1F Music gently recedes downward
                (slideInVertically(tween(FLOOR_SWITCH_MS, easing = PageEasing)) { -(it * 0.14f).toInt() } +
                    fadeIn(tween(240, easing = PageEasing)) +
                    scaleIn(initialScale = 0.97f, animationSpec = tween(FLOOR_SWITCH_MS, easing = PageEasing)))
                    .togetherWith(
                        slideOutVertically(tween(260, easing = PageEasing)) { (it * 0.08f).toInt() } +
                            scaleOut(targetScale = 0.96f, animationSpec = tween(260, easing = PageEasing)) +
                            fadeOut(tween(200)),
                    ).apply { targetContentZIndex = 1f }
            }

            NavMotionKind.FLOOR_TO_MUSIC -> {
                // 1F Music rises smoothly from below while 2F Video recedes upward
                (slideInVertically(tween(FLOOR_SWITCH_MS, easing = PageEasing)) { (it * 0.14f).toInt() } +
                    fadeIn(tween(240, easing = PageEasing)) +
                    scaleIn(initialScale = 0.97f, animationSpec = tween(FLOOR_SWITCH_MS, easing = PageEasing)))
                    .togetherWith(
                        slideOutVertically(tween(260, easing = PageEasing)) { -(it * 0.08f).toInt() } +
                            scaleOut(targetScale = 0.96f, animationSpec = tween(260, easing = PageEasing)) +
                            fadeOut(tween(200)),
                    ).apply { targetContentZIndex = 1f }
            }

            NavMotionKind.MEDIA_ENTER -> {
                (scaleIn(initialScale = 0.94f, animationSpec = tween(MEDIA_ENTER_MS, easing = DetailEasing)) +
                    fadeIn(tween(220, easing = DetailEasing)))
                    .togetherWith(
                        scaleOut(targetScale = 0.97f, animationSpec = tween(220, easing = PageEasing)) +
                            fadeOut(tween(180)),
                    ).apply { targetContentZIndex = 1f }
            }

            NavMotionKind.MEDIA_EXIT -> {
                (scaleIn(initialScale = 0.97f, animationSpec = tween(MEDIA_EXIT_MS, easing = PageEasing)) +
                    fadeIn(tween(190)))
                    .togetherWith(
                        scaleOut(targetScale = 0.94f, animationSpec = tween(MEDIA_EXIT_MS, easing = PageEasing)) +
                            fadeOut(tween(170)),
                    ).apply { targetContentZIndex = 0f }
            }

            NavMotionKind.VERTICAL_TO_DETAIL -> {
                (slideInHorizontally(tween(300, easing = PageEasing)) { (it * 0.28f).toInt() } +
                    fadeIn(tween(240, easing = PageEasing)) +
                    scaleIn(initialScale = 0.96f, animationSpec = tween(300, easing = PageEasing)))
                    .togetherWith(
                        slideOutHorizontally(tween(280, easing = PageEasing)) { -(it * 0.14f).toInt() } +
                            scaleOut(targetScale = 0.93f, animationSpec = tween(280, easing = PageEasing)) +
                            fadeOut(tween(220)),
                    ).apply { targetContentZIndex = 1f }
            }

            NavMotionKind.DETAIL_TO_VERTICAL -> {
                (slideInHorizontally(tween(280, easing = PageEasing)) { -(it * 0.14f).toInt() } +
                    scaleIn(initialScale = 0.93f, animationSpec = tween(280, easing = PageEasing)) +
                    fadeIn(tween(220)))
                    .togetherWith(
                        slideOutHorizontally(tween(260, easing = PageEasing)) { (it * 0.30f).toInt() } +
                            fadeOut(tween(200)),
                    ).apply { targetContentZIndex = 0f }
            }

            NavMotionKind.REPLACE -> {
                (fadeIn(tween(210, easing = PageEasing)) +
                    scaleIn(initialScale = 0.985f, animationSpec = tween(210, easing = PageEasing)))
                    .togetherWith(fadeOut(tween(140)))
            }
        }
    }

    /** Right-edge translucent drawer enter animation (landscape video settings, etc.). */
    fun rightDrawerEnter(reducedMotion: Boolean = false): EnterTransition =
        if (reducedMotion) fadeIn(tween(REDUCED_FADE_MS))
        else slideInHorizontally(tween(DRAWER_ENTER_MS, easing = PageEasing)) { it } +
            fadeIn(tween(200, easing = PageEasing))

    /** Right-edge translucent drawer exit animation. */
    fun rightDrawerExit(reducedMotion: Boolean = false): ExitTransition =
        if (reducedMotion) fadeOut(tween(REDUCED_FADE_MS))
        else slideOutHorizontally(tween(DRAWER_EXIT_MS, easing = PageEasing)) { it } +
            fadeOut(tween(170))
}

/**
 * GPU-composited micro-tactile press bounce (mirrors BiliMusic's BmPressable).
 * Respects [LocalReducedMotion] and never consumes click events.
 */
fun Modifier.pressableScale(
    pressedScale: Float = BiliPureMotion.PRESS_SCALE_BUTTON,
    enabled: Boolean = true,
): Modifier = composed {
    val reducedMotion = LocalReducedMotion.current
    if (!enabled || reducedMotion) return@composed this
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
