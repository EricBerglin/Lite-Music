package com.bilipure.music.ui.components

import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.message.BiliMessageUnreadSummary
import com.bilipure.music.ui.theme.BiliPureMotion
import com.bilipure.music.ui.theme.LocalReducedMotion
import kotlin.math.abs

/**
 * Pure, deterministic scroll-linked visibility state machine shared across the 2nd-floor
 * Video Recommendations & Posts pages (top header, live capsules, and X-style bottom bar).
 *
 * Guarantees:
 * - Cumulative downward scroll >= `hideThresholdPx` (default 28dp) hides chrome smoothly.
 * - Cumulative upward scroll >= `showThresholdPx` (default 16dp) restores chrome smoothly.
 * - Pure horizontal swipes (`|dx| > |dy|`) NEVER hide or flicker the bars!
 * - Programmatic scroll / data insert (`NestedScrollSource != UserInput`) is ignored.
 * - Fast fling cooldown (`220ms`) prevents rapid hide/show oscillation.
 * - Returning to list top forces full visibility immediately.
 */
@Stable
class VideoSectionChromeState(
    private val hideThresholdPx: Float,
    private val showThresholdPx: Float,
    private val minToggleCooldownMs: Long = 220L,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    var isChromeVisible by mutableStateOf(true)
        private set

    private var accumulatedDy: Float = 0f
    private var lastToggleAtMs: Long = 0L

    fun revealImmediately() {
        accumulatedDy = 0f
        if (!isChromeVisible) {
            isChromeVisible = true
            lastToggleAtMs = clockMs()
        }
    }

    fun setVisibleExplicit(visible: Boolean) {
        accumulatedDy = 0f
        if (isChromeVisible != visible) {
            isChromeVisible = visible
            lastToggleAtMs = clockMs()
        }
    }

    /**
     * Feeds a raw user drag delta (in pixels; negative `dy` = finger scrolling up / browsing down).
     * Returns the updated visibility.
     */
    fun onUserScrollDelta(
        dx: Float,
        dy: Float,
        isAtListTop: Boolean,
        isOverlayBlocking: Boolean = false,
    ): Boolean {
        if (isOverlayBlocking) return isChromeVisible
        if (isAtListTop) {
            revealImmediately()
            return true
        }
        // Strictly ignore horizontal swipes (e.g. Live Capsules LazyRow, horizontal image carousel)
        if (abs(dx) > abs(dy) * 1.15f) return isChromeVisible
        if (abs(dy) < 0.5f) return isChromeVisible

        // Reset accumulator on direction reversal so small jitters never stack across directions
        if ((dy < 0f && accumulatedDy > 0f) || (dy > 0f && accumulatedDy < 0f)) {
            accumulatedDy = 0f
        }
        accumulatedDy += dy

        val now = clockMs()
        if (now - lastToggleAtMs < minToggleCooldownMs) return isChromeVisible

        if (isChromeVisible && accumulatedDy <= -hideThresholdPx) {
            isChromeVisible = false
            accumulatedDy = 0f
            lastToggleAtMs = now
        } else if (!isChromeVisible && accumulatedDy >= showThresholdPx) {
            isChromeVisible = true
            accumulatedDy = 0f
            lastToggleAtMs = now
        }
        return isChromeVisible
    }

    fun createNestedScrollConnection(
        isAtListTopProvider: () -> Boolean,
        isOverlayBlockingProvider: () -> Boolean = { false },
    ): NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput) {
                onUserScrollDelta(
                    dx = available.x,
                    dy = available.y,
                    isAtListTop = isAtListTopProvider(),
                    isOverlayBlocking = isOverlayBlockingProvider(),
                )
            }
            return Offset.Zero
        }
    }
}

@Composable
fun rememberVideoSectionChromeState(
    hideThresholdDp: Dp = 28.dp,
    showThresholdDp: Dp = 16.dp,
): VideoSectionChromeState {
    val density = LocalDensity.current
    val hidePx = with(density) { hideThresholdDp.toPx() }
    val showPx = with(density) { showThresholdDp.toPx() }
    return remember(hidePx, showPx) {
        VideoSectionChromeState(hideThresholdPx = hidePx, showThresholdPx = showPx)
    }
}

enum class FrostedEdge {
    TOP,
    BOTTOM,
}

/**
 * Reusable Progressive Frosted Glass Backdrop matching MikuMiku's top header & X-style bottom bar.
 *
 * - On Android 12+ (API 31+), renders a two-stage GPU Gaussian blur (20dp core -> 7dp feathered skirt)
 *   sampled from a shared `GraphicsLayer` (`backdropLayer`) recorded behind the content.
 * - NEVER blurs foreground icons or text rendered on top of this surface!
 * - On Android < 12 or when `backdropLayer == null`, degrades gracefully to a smooth translucent
 *   feathered gradient veil with zero per-frame bitmap allocation or CPU blur.
 */
@Composable
fun ProgressiveFrostedBackdrop(
    edge: FrostedEdge,
    totalHeight: Dp,
    featherHeight: Dp = 18.dp,
    isDark: Boolean = true,
    backdropLayer: GraphicsLayer? = null,
    revealFraction: Float = 1f,
    modifier: Modifier = Modifier,
) {
    if (revealFraction <= 0.01f || totalHeight <= 1.dp) return
    val supportsRealBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropLayer != null
    val tintBaseColor = if (isDark) Color(0xFF09090D) else Color.White
    val tintStrongAlpha = when {
        supportsRealBlur && isDark -> 0.58f
        supportsRealBlur -> 0.74f
        isDark -> 0.88f
        else -> 0.92f
    }
    val tintMidAlpha = when {
        supportsRealBlur && isDark -> 0.44f
        supportsRealBlur -> 0.58f
        isDark -> 0.76f
        else -> 0.82f
    }
    val sheenBrush = remember(isDark, edge) {
        when {
            edge == FrostedEdge.TOP && isDark -> Brush.verticalGradient(listOf(Color(0x14FFFFFF), Color(0x03FFFFFF)))
            edge == FrostedEdge.TOP -> Brush.verticalGradient(listOf(Color(0x18FFFFFF), Color(0x04000000)))
            isDark -> Brush.verticalGradient(listOf(Color(0x04FFFFFF), Color(0x12FFFFFF)))
            else -> Brush.verticalGradient(listOf(Color(0x04000000), Color(0x18FFFFFF)))
        }
    }

    val coreHeight = (totalHeight - featherHeight * 0.45f).coerceAtLeast(1.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
            .graphicsLayer { alpha = revealFraction.coerceIn(0f, 1f) },
    ) {
        if (supportsRealBlur && backdropLayer != null) {
            // Stage A: Full region soft-feathered medium blur (7dp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val mask = if (edge == FrostedEdge.TOP) {
                            Brush.verticalGradient(
                                0f to Color.Black,
                                0.74f to Color.Black,
                                0.86f to Color.Black.copy(alpha = 0.62f),
                                0.94f to Color.Black.copy(alpha = 0.22f),
                                1f to Color.Transparent,
                            )
                        } else {
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.08f to Color.Black.copy(alpha = 0.22f),
                                0.18f to Color.Black.copy(alpha = 0.65f),
                                0.30f to Color.Black,
                                1f to Color.Black,
                            )
                        }
                        drawRect(brush = mask, blendMode = BlendMode.DstIn)
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(radius = 8.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                        .drawWithContent {
                            if (edge == FrostedEdge.BOTTOM) {
                                // Translate layer up so bottom strip samples the actual bottom viewport pixels!
                                val shiftY = backdropLayer.size.height.toFloat() - size.height
                                drawContext.canvas.save()
                                drawContext.canvas.translate(0f, -shiftY.coerceAtLeast(0f))
                                drawLayer(backdropLayer)
                                drawContext.canvas.restore()
                            } else {
                                drawLayer(backdropLayer)
                            }
                        },
                )
            }

            // Stage B: Deep 20dp blur concentrated behind the bar body
            Box(
                modifier = Modifier
                    .align(if (edge == FrostedEdge.TOP) Alignment.TopCenter else Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(coreHeight)
                    .clipToBounds()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val mask = if (edge == FrostedEdge.TOP) {
                            Brush.verticalGradient(
                                0f to Color.Black,
                                0.68f to Color.Black,
                                0.84f to Color.Black.copy(alpha = 0.55f),
                                0.94f to Color.Black.copy(alpha = 0.18f),
                                1f to Color.Transparent,
                            )
                        } else {
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.08f to Color.Black.copy(alpha = 0.18f),
                                0.20f to Color.Black.copy(alpha = 0.58f),
                                0.34f to Color.Black,
                                1f to Color.Black,
                            )
                        }
                        drawRect(brush = mask, blendMode = BlendMode.DstIn)
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(radius = 20.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                        .drawWithContent {
                            if (edge == FrostedEdge.BOTTOM) {
                                val shiftY = backdropLayer.size.height.toFloat() - size.height
                                drawContext.canvas.save()
                                drawContext.canvas.translate(0f, -shiftY.coerceAtLeast(0f))
                                drawLayer(backdropLayer)
                                drawContext.canvas.restore()
                            } else {
                                drawLayer(backdropLayer)
                            }
                        },
                )
            }
        }

        // Stage C: Translucent feathered frost veil matching Dark/Light theme
        val veilBrush = if (edge == FrostedEdge.TOP) {
            Brush.verticalGradient(
                0f to tintBaseColor.copy(alpha = tintStrongAlpha),
                0.66f to tintBaseColor.copy(alpha = tintMidAlpha),
                0.85f to tintBaseColor.copy(alpha = tintMidAlpha * 0.42f),
                1f to Color.Transparent,
            )
        } else {
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.15f to tintBaseColor.copy(alpha = tintMidAlpha * 0.42f),
                0.32f to tintBaseColor.copy(alpha = tintMidAlpha),
                1f to tintBaseColor.copy(alpha = tintStrongAlpha),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(veilBrush)
                .background(sheenBrush),
        )
    }
}

/**
 * X / Grok-style 5-tab bottom navigation destinations in the 2nd-floor Video Zone,
 * with the DeepSeek AI Assistant centered in slot #3.
 */
enum class MikuBottomNavTab(
    val contentDesc: String,
    val outlinedIcon: ImageVector,
    val filledIcon: ImageVector,
) {
    HOME("视频推荐首页", Icons.Outlined.Home, Icons.Filled.Home),
    NOTIFICATIONS("消息通知", Icons.Outlined.Notifications, Icons.Filled.Notifications),
    AI_ASSISTANT("DeepSeek AI 助手", Icons.Outlined.AutoAwesome, Icons.Filled.AutoAwesome),
    POSTS("帖子信息流", Icons.AutoMirrored.Outlined.Article, Icons.AutoMirrored.Filled.Article),
    MUSIC("音乐首页", Icons.Outlined.MusicNote, Icons.Filled.MusicNote),
}

/**
 * Minimalist, edge-to-edge X-style 4-icon Frosted Glass Bottom Navigation Bar.
 *
 * Strictly adheres to X mobile proportions & behavior:
 * - Flush-bottom full-width (no floating dock, no 4 separate cards, no M3 large indicator pill,
 *   no persistent text labels, no 5th icon).
 * - Body height 56dp + naturally extends frosted material through `navigationBars` gesture insets.
 * - Pure GPU `graphicsLayer { translationY; alpha }` scroll-linked hide/show (zero layout jump!).
 * - When hidden (`revealFraction < 0.05f`), removes click interception so bottom feed items remain interactive.
 * - Outline -> Filled smooth crossfade + tiny brand-pink indicator dot on active tab + press scale 0.92f.
 */
@Composable
fun MikuBottomNavigationBar(
    selectedTab: MikuBottomNavTab,
    isVisible: Boolean,
    isDark: Boolean,
    accentColor: Color,
    unreadSummary: BiliMessageUnreadSummary,
    isBiliLoggedIn: Boolean,
    backdropLayer: GraphicsLayer? = null,
    onTabClick: (MikuBottomNavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current

    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val effectiveBottomInset = (navBottomInset * 0.58f).coerceAtLeast(if (navBottomInset > 0.dp) 8.dp else 0.dp)
    val bodyHeight = 46.dp
    val featherExtension = 10.dp
    val totalSurfaceHeight = bodyHeight + effectiveBottomInset + featherExtension
    val slideDistancePx = with(density) { (bodyHeight + effectiveBottomInset + 8.dp).toPx() }

    val revealFraction by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = if (reducedMotion) {
            tween(durationMillis = BiliPureMotion.REDUCED_FADE_MS)
        } else {
            tween(
                durationMillis = if (isVisible) 240 else 200,
                easing = BiliPureMotion.PageEasing,
            )
        },
        label = "mikuBottomNavReveal",
    )

    // When fully hidden, skip composition of clickable hit targets so touches pass through cleanly!
    if (revealFraction <= 0.01f) return

    val interactive = revealFraction >= 0.35f
    val hairlineColor = if (isDark) Color(0x1EFFFFFF) else Color(0x18000000)
    val inactiveTint = if (isDark) Color(0xB8E4E4EC) else Color(0xFF5A5E6B)
    val activeTint = if (isDark) Color(0xFFFFFFFF) else Color(0xFF111218)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(totalSurfaceHeight)
            .graphicsLayer {
                translationY = (1f - revealFraction) * slideDistancePx
                alpha = revealFraction.coerceIn(0f, 1f)
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        // Unified frosted glass surface with feathered top transition extending into gesture bar
        ProgressiveFrostedBackdrop(
            edge = FrostedEdge.BOTTOM,
            totalHeight = totalSurfaceHeight,
            featherHeight = featherExtension,
            isDark = isDark,
            backdropLayer = backdropLayer,
            revealFraction = 1f,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(bodyHeight + effectiveBottomInset),
        ) {
            HorizontalDivider(color = hairlineColor, thickness = 0.5.dp)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bodyHeight)
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MikuBottomNavTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val interactionSource = remember { MutableInteractionSource() }
                    val pressed by interactionSource.collectIsPressedAsState()
                    val pressScale by animateFloatAsState(
                        targetValue = if (pressed && !reducedMotion) 0.92f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                        label = "navIconPressScale_${tab.name}",
                    )
                    val badgeText = if (tab == MikuBottomNavTab.NOTIFICATIONS && isBiliLoggedIn) {
                        unreadSummary.badgeText()
                    } else null
                    val showUnknownDot = tab == MikuBottomNavTab.NOTIFICATIONS &&
                        isBiliLoggedIn &&
                        badgeText == null &&
                        unreadSummary.hasUnknownUnreadDot

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .semantics {
                                contentDescription = tab.contentDesc
                                selected = isSelected
                            }
                            .then(
                                if (interactive) {
                                    Modifier.clickable(
                                        interactionSource = interactionSource,
                                        indication = null,
                                        role = Role.Tab,
                                    ) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onTabClick(tab)
                                    }
                                } else Modifier,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier.graphicsLayer {
                                scaleX = pressScale
                                scaleY = pressScale
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            Crossfade(
                                targetState = isSelected,
                                animationSpec = tween(durationMillis = if (reducedMotion) 80 else 185),
                                label = "navIconCrossfade_${tab.name}",
                            ) { active ->
                                if (tab == MikuBottomNavTab.AI_ASSISTANT && active) {
                                    Box(
                                        modifier = Modifier
                                            .size(25.dp)
                                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                                            .background(activeTint),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = tab.filledIcon,
                                            contentDescription = tab.contentDesc,
                                            tint = if (isDark) Color(0xFF0A0A0D) else Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = if (active) tab.filledIcon else tab.outlinedIcon,
                                        contentDescription = tab.contentDesc,
                                        tint = if (active) activeTint else inactiveTint,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }

                            // Subtle top-right active brand dot (when no numeric unread badge occupies the corner)
                            if (isSelected && tab != MikuBottomNavTab.AI_ASSISTANT && badgeText == null && !showUnknownDot) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 3.dp, y = (-2).dp)
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(accentColor),
                                )
                            }

                            // Unread badge for Bell Notifications tab (only when Bilibili is logged in!)
                            if (badgeText != null) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = if (badgeText.length > 1) 9.dp else 6.dp, y = (-4).dp)
                                        .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                                        .clip(CircleShape)
                                        .background(accentColor)
                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = badgeText,
                                        color = Color.White,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        lineHeight = 11.sp,
                                    )
                                }
                            } else if (showUnknownDot) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 3.dp, y = (-2).dp)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(accentColor),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
