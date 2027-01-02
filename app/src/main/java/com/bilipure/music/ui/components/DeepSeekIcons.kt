package com.bilipure.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared DeepSeek Whale vector icon (matches `res/drawable/ic_deepseek_pink.xml`)
 * built as a standard 24x24 tintable Compose [ImageVector] so every AI icon across the app
 * inherits the active theme accent color automatically.
 */
object DeepSeekIcons {

    private const val WHALE_PATH_DATA =
        "M23.748,4.482c-0.254,-0.124 -0.364,0.113 -0.512,0.234 -0.051,0.039 -0.094,0.09 -0.137,0.136 " +
            "-0.372,0.397 -0.806,0.657 -1.373,0.626 -0.829,-0.046 -1.537,0.214 -2.163,0.848 " +
            "-0.133,-0.782 -0.575,-1.248 -1.247,-1.548 -0.352,-0.156 -0.708,-0.311 -0.955,-0.65 " +
            "-0.172,-0.241 -0.219,-0.51 -0.305,-0.774 -0.055,-0.16 -0.11,-0.323 -0.293,-0.35 " +
            "-0.2,-0.031 -0.278,0.136 -0.356,0.276 -0.313,0.572 -0.434,1.202 -0.422,1.84 " +
            "0.027,1.436 0.633,2.58 1.838,3.393 0.137,0.093 0.172,0.187 0.129,0.323 " +
            "-0.082,0.28 -0.18,0.552 -0.266,0.833 -0.055,0.179 -0.137,0.217 -0.329,0.14" +
            "a5.526,5.526 0,0 1,-1.736 -1.18c-0.857,-0.828 -1.631,-1.742 -2.597,-2.458" +
            "a11.365,11.365 0,0 0,-0.689 -0.471c-0.985,-0.957 0.13,-1.743 0.388,-1.836 " +
            "0.27,-0.098 0.093,-0.432 -0.779,-0.428 -0.872,0.004 -1.67,0.295 -2.687,0.684" +
            "a3.055,3.055 0,0 1,-0.465 0.137,9.597 9.597 0,0 0,-2.883 -0.102" +
            "c-1.885,0.21 -3.39,1.102 -4.497,2.623C0.082,8.606 -0.231,10.684 0.152,12.85" +
            "c0.403,2.284 1.569,4.175 3.36,5.653 1.858,1.533 3.997,2.284 6.438,2.14 " +
            "1.482,-0.085 3.133,-0.284 4.994,-1.86 0.47,0.234 0.962,0.327 1.78,0.397 " +
            "0.63,0.059 1.236,-0.03 1.705,-0.128 0.735,-0.156 0.684,-0.837 0.419,-0.961 " +
            "-2.155,-1.004 -1.682,-0.595 -2.113,-0.926 1.096,-1.296 2.746,-2.642 3.392,-7.003 " +
            "0.05,-0.347 0.007,-0.565 0,-0.845 -0.004,-0.17 0.035,-0.237 0.23,-0.256" +
            "a4.173,4.173 0,0 0,1.545 -0.475c1.396,-0.763 1.96,-2.015 2.093,-3.517 " +
            "0.02,-0.23 -0.004,-0.467 -0.247,-0.588z" +
            "M11.581,18c-2.089,-1.642 -3.102,-2.183 -3.52,-2.16 -0.392,0.024 -0.321,0.471 -0.235,0.763 " +
            "0.09,0.288 0.207,0.486 0.371,0.739 0.114,0.167 0.192,0.416 -0.113,0.603 " +
            "-0.673,0.416 -1.842,-0.14 -1.897,-0.167 -1.361,-0.802 -2.5,-1.86 -3.301,-3.307 " +
            "-0.774,-1.393 -1.224,-2.887 -1.298,-4.482 -0.02,-0.386 0.093,-0.522 0.477,-0.592" +
            "a4.696,4.696 0,0 1,1.529 -0.039c2.132,0.312 3.946,1.265 5.468,2.774 " +
            "0.868,0.86 1.525,1.887 2.202,2.891 0.72,1.066 1.494,2.082 2.48,2.914 " +
            "0.348,0.292 0.625,0.514 0.891,0.677 -0.802,0.09 -2.14,0.11 -3.054,-0.614z" +
            "M12.581,11.56a0.306,0.306 0,0 1,0.415 -0.287,0.302 0.302,0 0,1 0.2,0.288," +
            "0.306 0.306,0 0,1 -0.31,0.307,0.303 0.303,0 0,1 -0.304,-0.308z" +
            "M15.691,13.156c-0.2,0.081 -0.399,0.151 -0.59,0.16a1.245,1.245 0,0 1,-0.798 -0.254" +
            "c-0.274,-0.23 -0.47,-0.358 -0.552,-0.758a1.73,1.73 0,0 1,0.016 -0.588" +
            "c0.07,-0.327 -0.008,-0.537 -0.239,-0.727 -0.187,-0.156 -0.426,-0.199 -0.688,-0.199" +
            "a0.559,0.559 0,0 1,-0.254 -0.078c-0.11,-0.054 -0.2,-0.19 -0.114,-0.358 " +
            "0.028,-0.054 0.16,-0.186 0.192,-0.21 0.356,-0.202 0.767,-0.136 1.146,0.016 " +
            "0.352,0.144 0.618,0.408 1.001,0.782 0.391,0.451 0.462,0.576 0.685,0.914 " +
            "0.176,0.265 0.336,0.537 0.445,0.848 0.067,0.195 -0.019,0.354 -0.25,0.452z"

    val Whale: ImageVector by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val nodes = PathParser().parsePathString(WHALE_PATH_DATA).toNodes()
        ImageVector.Builder(
            name = "DeepSeekWhale",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = nodes,
            fill = SolidColor(Color.White),
        ).build()
    }
}

private data class MonochromeParticleSeed(
    val baseAngleRad: Double,
    val orbitRadiusFrac: Float,
    val speedMultiplier: Float,
    val radialAmpFrac: Float,
    val twinkleOffsetRad: Double,
    val radiusDp: Float,
    val baseAlpha: Float,
    val isCrossGlint: Boolean,
)

/**
 * Monochrome (strictly black & white) DeepSeek Whale centerpiece surrounded by ambient
 * drifting & twinkling monochrome particles for the empty DeepSeek Assistant welcome canvas.
 */
@Composable
fun MonochromeDeepSeekParticleEmblem(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    canvasSize: Dp = 200.dp,
    whaleSize: Dp = 74.dp,
    audioLevel: Float = 0f,
) {
    val reducedMotion = com.bilipure.music.ui.theme.LocalReducedMotion.current
    val seeds = remember {
        List(32) { i ->
            val golden = i * 2.399963229728653 // Golden angle distribution for organic balance
            val layer = i % 3
            val radiusFrac = when (layer) {
                0 -> 0.46f + (i % 7) * 0.035f
                1 -> 0.64f + (i % 5) * 0.042f
                else -> 0.78f + (i % 4) * 0.048f
            }
            MonochromeParticleSeed(
                baseAngleRad = golden,
                orbitRadiusFrac = radiusFrac,
                speedMultiplier = if (i % 2 == 0) 1f else -0.72f,
                radialAmpFrac = 0.035f + (i % 4) * 0.014f,
                twinkleOffsetRad = i * 0.73,
                radiusDp = when {
                    i % 7 == 0 -> 2.6f
                    i % 3 == 0 -> 1.9f
                    else -> 1.3f
                },
                baseAlpha = 0.24f + (i % 5) * 0.13f,
                isCrossGlint = i % 8 == 0,
            )
        }
    }

    val transition = rememberInfiniteTransition(label = "deepseekMonoParticles")
    val orbitPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 22_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbitPhase",
    )
    val pulsePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulsePhase",
    )

    val activeOrbit = if (reducedMotion) 0f else orbitPhase
    val activePulse = if (reducedMotion) 0f else pulsePhase
    val breath = if (reducedMotion) 0f else sin(activePulse.toDouble()).toFloat()
    val clampedAudio = audioLevel.coerceIn(0f, 1f)

    // Pure monochrome palette: pure white/silver on dark OLED, pure obsidian/charcoal on light Sunny
    val monoPrimary = if (isDark) Color.White else Color(0xFF101216)

    Box(
        modifier = modifier.size(canvasSize),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension * 0.48f

            // 1. Subtle monochrome radial aura glow behind whale (reacts to live voice energy)
            val haloAlpha = (if (isDark) (0.09f + 0.04f * breath) else (0.07f + 0.03f * breath)) + clampedAudio * 0.14f
            val haloRadius = maxR * (0.90f + clampedAudio * 0.16f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        monoPrimary.copy(alpha = haloAlpha.coerceAtMost(0.32f)),
                        monoPrimary.copy(alpha = (haloAlpha * 0.35f).coerceAtMost(0.14f)),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = haloRadius,
                ),
                radius = haloRadius,
                center = center,
            )

            // 2. Ambient orbiting & twinkling monochrome particles
            seeds.forEach { p ->
                val angle = p.baseAngleRad + activeOrbit * p.speedMultiplier
                val radialWave = sin(activePulse.toDouble() + p.twinkleOffsetRad).toFloat()
                val audioExpand = clampedAudio * (0.08f + p.radialAmpFrac * 2.2f)
                val dist = maxR * (p.orbitRadiusFrac + p.radialAmpFrac * radialWave + audioExpand)
                val px = center.x + (cos(angle) * dist).toFloat()
                val py = center.y + (sin(angle) * dist).toFloat()
                val twinkle = 0.5f + 0.5f * sin(activePulse.toDouble() * 1.4 + p.twinkleOffsetRad).toFloat()
                val alpha = (p.baseAlpha * (0.35f + 0.65f * twinkle) + clampedAudio * 0.22f).coerceIn(0.06f, 0.96f)
                val rPx = p.radiusDp.dp.toPx() * (0.82f + 0.34f * twinkle + clampedAudio * 0.45f)

                drawCircle(
                    color = monoPrimary.copy(alpha = alpha),
                    radius = rPx,
                    center = Offset(px, py),
                )

                if (p.isCrossGlint && twinkle > 0.55f) {
                    val arm = rPx * 2.5f
                    val glintColor = monoPrimary.copy(alpha = alpha * 0.55f)
                    drawLine(
                        color = glintColor,
                        start = Offset(px - arm, py),
                        end = Offset(px + arm, py),
                        strokeWidth = 0.85.dp.toPx(),
                    )
                    drawLine(
                        color = glintColor,
                        start = Offset(px, py - arm),
                        end = Offset(px, py + arm),
                        strokeWidth = 0.85.dp.toPx(),
                    )
                }
            }
        }

        // 3. Monochrome black & white DeepSeek Whale floating gently in the center
        Icon(
            imageVector = DeepSeekIcons.Whale,
            contentDescription = "DeepSeek",
            tint = monoPrimary.copy(alpha = if (isDark) 0.88f else 0.84f),
            modifier = Modifier
                .size(whaleSize)
                .graphicsLayer {
                    val s = 1f + 0.028f * breath + clampedAudio * 0.11f
                    scaleX = s
                    scaleY = s
                    translationY = (-3.2f * breath).dp.toPx()
                },
        )
    }
}
