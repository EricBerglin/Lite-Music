package com.bilipure.music.ui.components

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.ui.theme.PlayerHaptics
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private val BurstEaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

private data class StarParticleSpec(
    val angleDeg: Float,
    val distanceMult: Float,
    val sizeMult: Float,
    val color: Color,
    val isStar: Boolean,
    val spinDeg: Float,
)

private val BILI_BURST_PARTICLES = listOf(
    // 6 alternating Sakura-Pink & Bili-Gold 4-pointed sparkle stars
    StarParticleSpec(-128f, 1.55f, 0.25f, Color(0xFFFF4D7D), true, -42f),
    StarParticleSpec(-72f, 1.72f, 0.28f, Color(0xFFFFB800), true, 36f),
    StarParticleSpec(-18f, 1.52f, 0.23f, Color(0xFFFF6B9D), true, 54f),
    StarParticleSpec(42f, 1.62f, 0.26f, Color(0xFFFFC933), true, -38f),
    StarParticleSpec(116f, 1.48f, 0.22f, Color(0xFFFF4D7D), true, 48f),
    StarParticleSpec(168f, 1.56f, 0.24f, Color(0xFFFFB800), true, -50f),
    // 4 crisp accent confetti dots between the stars
    StarParticleSpec(-98f, 1.32f, 0.10f, Color(0xFFFFD147), false, 0f),
    StarParticleSpec(-44f, 1.38f, 0.11f, Color(0xFFFF4D7D), false, 0f),
    StarParticleSpec(80f, 1.30f, 0.095f, Color(0xFFFF85A8), false, 0f),
    StarParticleSpec(-158f, 1.35f, 0.10f, Color(0xFFFFC933), false, 0f),
)

/**
 * Playful Bilibili-inspired energetic like/heart icon animation:
 * - Anticipation micro-squeeze -> playful tilt-kick (-18deg) + bounce scale -> elastic settle
 * - Pink & Gold 4-pointed sparkle stars + delicate expanding ring drawn unbounded (zero layout shift!)
 * - Paired with hardware X-axis linear motor crisp pop haptic via [PlayerHaptics.triggerLikeBurst]
 * - Never triggers on initial composition or LazyColumn scroll recycling (keyed cleanly by [itemKey])
 */
/**
 * Playful Bilibili-inspired 3D Coin-Toss & Golden-Pink Starburst animation:
 * - Anticipation squeeze -> upward coin-toss arc + full 360deg Y-axis spin + elastic pop
 * - Pink & Gold 4-pointed sparkle stars + expanding halo ring (zero layout shift!)
 * - Triggered smoothly whenever [coined] flips to true or [burstSignal] increments.
 */
@Composable
fun BiliCoinBurstIcon(
    coined: Boolean,
    burstSignal: Int = 0,
    itemKey: Any = Unit,
    iconSize: Dp = 22.dp,
    enableHaptic: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    var previousCoined by remember(itemKey) { mutableStateOf(coined) }
    var previousSignal by remember(itemKey) { mutableStateOf(burstSignal) }
    val scaleAnim = remember(itemKey) { Animatable(1f) }
    val flipAnim = remember(itemKey) { Animatable(0f) }
    val liftAnim = remember(itemKey) { Animatable(0f) }
    val burstProgress = remember(itemKey) { Animatable(0f) }

    LaunchedEffect(coined, burstSignal, itemKey) {
        val becameCoined = !previousCoined && coined
        val signalFired = burstSignal > previousSignal && coined
        previousCoined = coined
        previousSignal = burstSignal
        if (!becameCoined && !signalFired) return@LaunchedEffect

        if (enableHaptic) {
            PlayerHaptics.triggerLikeBurst(context, liked = true)
        }
        if (reducedMotion) return@LaunchedEffect

        burstProgress.snapTo(0f)
        flipAnim.snapTo(0f)
        launch {
            burstProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 560, easing = BurstEaseOut),
            )
        }
        launch {
            scaleAnim.animateTo(0.80f, tween(durationMillis = 55, easing = BurstEaseOut))
            scaleAnim.animateTo(1.32f, tween(durationMillis = 140, easing = BurstEaseOut))
            scaleAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
        }
        launch {
            // Crisp 360-degree coin flip in mid-air!
            flipAnim.animateTo(
                targetValue = 360f,
                animationSpec = tween(durationMillis = 420, easing = BurstEaseOut),
            )
            flipAnim.snapTo(0f)
        }
        launch {
            // Upward coin-toss bounce arc
            liftAnim.animateTo(-7.5f, tween(durationMillis = 155, easing = BurstEaseOut))
            liftAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
        }
    }

    Box(
        modifier = modifier
            .size(iconSize)
            .drawWithContent {
                val p = burstProgress.value
                if (p > 0.001f && p < 0.999f) {
                    drawBiliStarburst(
                        progress = p,
                        accentColor = Color(0xFFFFB800),
                    )
                }
                drawContent()
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
                rotationY = flipAnim.value
                translationY = liftAnim.value * density
                cameraDistance = 12f * density
            },
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

@Composable
fun BiliLikeBurstIcon(
    liked: Boolean,
    activeIcon: ImageVector,
    inactiveIcon: ImageVector,
    activeTint: Color,
    inactiveTint: Color,
    contentDescription: String?,
    iconSize: Dp,
    itemKey: Any = Unit,
    tiltDegrees: Float = -18f,
    enableHaptic: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    var previousLiked by remember(itemKey) { mutableStateOf(liked) }
    val scaleAnim = remember(itemKey) { Animatable(1f) }
    val tiltAnim = remember(itemKey) { Animatable(0f) }
    val liftAnim = remember(itemKey) { Animatable(0f) }
    val burstProgress = remember(itemKey) { Animatable(0f) }

    LaunchedEffect(liked, itemKey) {
        val wasLiked = previousLiked
        previousLiked = liked
        if (wasLiked == liked) return@LaunchedEffect

        if (enableHaptic) {
            PlayerHaptics.triggerLikeBurst(context, liked = liked)
        }

        if (reducedMotion) return@LaunchedEffect

        if (liked) {
            // Energetic Bilibili-style tilt-kick + pink/gold starburst!
            burstProgress.snapTo(0f)
            launch {
                burstProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 520, easing = BurstEaseOut),
                )
            }
            launch {
                // Phase 1: quick anticipation squeeze
                scaleAnim.animateTo(0.80f, tween(durationMillis = 58, easing = BurstEaseOut))
                // Phase 2: playful overshoot pop
                scaleAnim.animateTo(1.30f, tween(durationMillis = 125, easing = BurstEaseOut))
                // Phase 3: springy elastic settle
                scaleAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            }
            launch {
                // Playful tilt kick (cocks to the left like Bilibili's classic energetic thumb/heart!)
                tiltAnim.animateTo(-tiltDegrees * 0.28f, tween(durationMillis = 55, easing = BurstEaseOut))
                tiltAnim.animateTo(tiltDegrees, tween(durationMillis = 130, easing = BurstEaseOut))
                tiltAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
            launch {
                liftAnim.animateTo(-3.2f, tween(durationMillis = 140, easing = BurstEaseOut))
                liftAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            }
        } else {
            // Crisp understated recoil on unlike
            burstProgress.snapTo(0f)
            tiltAnim.snapTo(0f)
            liftAnim.snapTo(0f)
            scaleAnim.animateTo(0.86f, tween(durationMillis = 70, easing = BurstEaseOut))
            scaleAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessHigh,
                ),
            )
        }
    }

    Box(
        modifier = modifier
            .size(iconSize)
            .drawWithContent {
                val p = burstProgress.value
                if (p > 0.001f && p < 0.999f) {
                    drawBiliStarburst(progress = p, accentColor = activeTint)
                }
                drawContent()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (liked) activeIcon else inactiveIcon,
            contentDescription = contentDescription,
            tint = if (liked) activeTint else inactiveTint,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    scaleX = scaleAnim.value
                    scaleY = scaleAnim.value
                    rotationZ = tiltAnim.value
                    translationY = liftAnim.value * density
                },
        )
    }
}

private fun DrawScope.drawBiliStarburst(
    progress: Float,
    accentColor: Color,
) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val baseRadius = size.minDimension * 0.56f

    // 1. Delicate expanding sakura-gold glow ring (first 68% of burst)
    if (progress < 0.72f) {
        val ringT = (progress / 0.72f).coerceIn(0f, 1f)
        val ringAlpha = (1f - ringT).pow(1.6f) * 0.65f
        val ringRadius = baseRadius * (0.65f + 1.15f * ringT)
        val ringStroke = (baseRadius * 0.24f * (1f - ringT)).coerceAtLeast(1.1f)
        drawCircle(
            color = accentColor.copy(alpha = ringAlpha),
            radius = ringRadius,
            center = Offset(cx, cy),
            style = Stroke(width = ringStroke),
        )
    }

    // 2. Bursting Pink & Gold 4-pointed sparkle stars + confetti dots
    val alphaCurve = when {
        progress < 0.18f -> (progress / 0.18f)
        else -> (1f - ((progress - 0.18f) / 0.82f)).coerceIn(0f, 1f).pow(1.35f)
    }
    val scaleCurve = when {
        progress < 0.28f -> 0.45f + 0.75f * (progress / 0.28f)
        else -> (1.20f * (1f - ((progress - 0.28f) / 0.72f) * 0.78f)).coerceAtLeast(0.15f)
    }

    for (spec in BILI_BURST_PARTICLES) {
        val rad = spec.angleDeg * (PI / 180.0)
        val dist = baseRadius * (0.45f + spec.distanceMult * progress)
        // Subtle playful gravity settle near the end of the burst
        val gravityY = baseRadius * 0.22f * progress * progress
        val px = cx + (cos(rad) * dist).toFloat()
        val py = cy + (sin(rad) * dist).toFloat() + gravityY
        val pColor = spec.color.copy(alpha = alphaCurve.coerceIn(0f, 1f))
        val pRadius = (size.minDimension * spec.sizeMult * scaleCurve).coerceAtLeast(1.2f)

        if (spec.isStar) {
            rotate(degrees = spec.spinDeg * progress, pivot = Offset(px, py)) {
                drawFourPointStar(
                    center = Offset(px, py),
                    outerRadius = pRadius,
                    innerRadius = pRadius * 0.38f,
                    color = pColor,
                )
            }
        } else {
            drawCircle(
                color = pColor,
                radius = pRadius,
                center = Offset(px, py),
            )
        }
    }
}

private fun DrawScope.drawFourPointStar(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    color: Color,
) {
    val path = Path().apply {
        for (i in 0 until 8) {
            val angle = (i * 45.0 - 90.0) * (PI / 180.0)
            val r = if (i % 2 == 0) outerRadius else innerRadius
            val x = center.x + (cos(angle) * r).toFloat()
            val y = center.y + (sin(angle) * r).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    drawPath(path = path, color = color)
}

/**
 * Rolling odometer counter text for like counts (+1 slides cleanly upward, -1 slides downward).
 * Uses tabular numerals (`tnum`) to prevent horizontal jitter during transition.
 */
@Composable
fun AnimatedLikeCountText(
    count: Long,
    displayText: String,
    color: Color,
    fontSize: TextUnit = 12.sp,
    fontWeight: FontWeight = FontWeight.Medium,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = count to displayText,
        transitionSpec = {
            val goingUp = targetState.first >= initialState.first
            val enter = slideInVertically(
                animationSpec = tween(durationMillis = 220, easing = BurstEaseOut),
                initialOffsetY = { h -> if (goingUp) (h * 0.85f).toInt() else -(h * 0.85f).toInt() },
            ) + fadeIn(animationSpec = tween(durationMillis = 180))
            val exit = slideOutVertically(
                animationSpec = tween(durationMillis = 190, easing = BurstEaseOut),
                targetOffsetY = { h -> if (goingUp) -(h * 0.85f).toInt() else (h * 0.85f).toInt() },
            ) + fadeOut(animationSpec = tween(durationMillis = 150))
            (enter togetherWith exit).using(SizeTransform(clip = false))
        },
        label = "likeCountRoll",
        modifier = modifier,
    ) { (_, text) ->
        Text(
            text = text,
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            maxLines = 1,
            style = TextStyle(
                fontFeatureSettings = "tnum",
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }
}
