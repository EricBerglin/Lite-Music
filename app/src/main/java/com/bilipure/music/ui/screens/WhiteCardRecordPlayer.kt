package com.bilipure.music.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.bilipure.music.ui.components.CoverArtwork
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Ceramic platter and brushed-metal tonearm on a softly rounded plinth. */
@Composable
internal fun WhiteCardRecordPlayer(
    coverUrl: String,
    playing: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val rotation = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        if (playing) {
            var previous = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val elapsed = ((now - previous) / 1_000_000_000f).coerceIn(0f, 0.05f)
                rotation.floatValue = (rotation.floatValue + elapsed * 18f) % 360f
                previous = now
            }
        }
    }
    val platterScale = 1.045f
    val tonearmAngle = animateFloatAsState(
        targetValue = if (playing) 0f else -34f,
        animationSpec = tween(520, easing = FastOutSlowInEasing),
        label = "tonearm",
    )
    val shape = RoundedCornerShape(30.dp)
    val surfaceColors = if (palette.isDark) listOf(Color(0xFF34363D), Color(0xFF202228))
        else listOf(Color(0xFFFEFEFE), Color(0xFFEBEDF1))
    // The plinth is sized independently of the platter and arm viewport.
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxWidth(.82f)
                .aspectRatio(1f)
                .shadow(16.dp, shape, ambientColor = Color(0x20171B27), spotColor = Color(0x28171B27))
                .clip(shape)
                .background(Brush.linearGradient(surfaceColors))
                .border(1.dp, if (palette.isDark) Color(0xFF494B54) else Color(0xFFE3E4E8), shape),
        )
        Canvas(Modifier.fillMaxSize()) {
            val d = size.minDimension * platterScale
            val center = this.center
            val radius = d * 0.382f
            // Broad ambient shadow and a darker contact shadow under the raised platter.
            val shadowCenter = center + Offset(d * .008f, d * .047f)
            val shadowRadius = radius + d * .060f
            drawCircle(
                brush = Brush.radialGradient(
                    0f to Color(0x51707886),
                    .66f to Color(0x4A707886),
                    .82f to Color(0x32707886),
                    .94f to Color(0x10707886),
                    1f to Color.Transparent,
                    center = shadowCenter, radius = shadowRadius,
                ),
                radius = shadowRadius, center = shadowCenter,
            )
            drawCircle(Color(0x329198A5), radius + d * .009f, center + Offset(0f, d * .012f))
            // Rim thickness with a bright upper bevel and a shaded lower edge.
            drawCircle(
                brush = Brush.verticalGradient(
                    listOf(Color.White, Color(0xFFE1E5ED), Color(0xFFB9C0CD)),
                    startY = center.y - radius, endY = center.y + radius,
                ),
                radius = radius + d * .005f,
                center = center + Offset(0f, d * .006f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    0f to Color(0xFFFCFCFE),
                    .72f to Color(0xFFF6F7FA),
                    .95f to Color(0xFFE9ECF1),
                    1f to Color(0xFFD3D9E3),
                    center = center, radius = radius,
                ),
                radius = radius, center = center,
            )
            for (index in 0..24) {
                val grooveRadius = d * (.157f + index * .0091f)
                drawCircle(
                    Color(0xFFD2D7E1).copy(alpha = if (index % 3 == 0) .9f else .68f),
                    grooveRadius, center, style = Stroke(d * .0037f),
                )
                drawCircle(Color.White.copy(alpha = .88f), grooveRadius + d * .0042f,
                    center, style = Stroke(d * .0016f))
            }
            drawCircle(Color.White, radius, center, style = Stroke(d * .003f))
            // Recessed center label lip and subtle shadow beneath the album artwork.
            drawCircle(Color(0x419098A5), d * .153f, center + Offset(0f, d * .006f))
            drawCircle(Color(0xFFF1F3F7), d * .154f, center)
            drawCircle(Color.White, d * .1505f, center, style = Stroke(d * .005f))
        }
        CoverArtwork(
            url = coverUrl,
            cornerRadius = 1000.dp,
            modifier = Modifier.fillMaxWidth(.298f * platterScale).aspectRatio(1f)
                .border(2.dp, Color.White, CircleShape)
                .clip(CircleShape)
                .graphicsLayer { rotationZ = rotation.floatValue },
        )
        Canvas(Modifier.fillMaxSize()) {
            val d = size.minDimension
            val pivot = Offset(size.width * .830f, size.height * .164f)
            val needle = Offset(size.width * .688f, size.height * .532f)
            val cartridgeStart = needle + (pivot - needle) * .14f
            val shadow = Offset(d * .007f, d * .008f)
            rotate(tonearmAngle.value, pivot) {
                drawLine(Color(0x147D8491), pivot + shadow * 1.8f, needle + shadow * 1.8f, d * .048f, StrokeCap.Round)
                drawLine(Color(0x407D8491), pivot + shadow, needle + shadow, d * .031f, StrokeCap.Round)
                drawLine(Color(0xFFA5AAB6), pivot, needle, d * .018f, StrokeCap.Round)
                drawLine(Color(0xFFE4E7ED), pivot - Offset(d * .002f, 0f),
                    needle - Offset(d * .002f, 0f), d * .007f, StrokeCap.Round)
                drawLine(Color(0x3B747D8C), cartridgeStart + shadow, needle + shadow, d * .052f, StrokeCap.Round)
                drawLine(Color(0xFF999FAC), cartridgeStart, needle, d * .044f, StrokeCap.Round)
                drawLine(
                    brush = Brush.linearGradient(listOf(Color(0xFFDDE1E8), Color(0xFFADB3BF)), cartridgeStart, needle),
                    start = cartridgeStart - Offset(d * .003f, 0f),
                    end = needle - Offset(d * .003f, 0f),
                    strokeWidth = d * .028f, cap = StrokeCap.Round,
                )
            }
            drawCircle(
                brush = Brush.radialGradient(listOf(Color(0x70777F8C), Color(0x2C777F8C), Color.Transparent),
                    center = pivot + shadow, radius = d * .084f),
                radius = d * .084f, center = pivot + shadow,
            )
            drawCircle(Color(0xFFB7BDC8), d * .052f, pivot)
            drawCircle(
                brush = Brush.radialGradient(listOf(Color(0xFFF0F1F5), Color(0xFFB4B9C5), Color(0xFF989EAD)),
                    center = pivot - Offset(d * .012f, d * .017f), radius = d * .073f),
                radius = d * .046f, center = pivot,
            )
        }
    }
}

private data class SakuraPetal(
    val x: Float,
    val phase: Float,
    val speed: Float,
    val driftX: Float,
    val size: Float,
    val swayAmp: Float,
    val swayFreq: Float,
    val spinSpeed: Float,
    val baseAngle: Float,
    val tumbleSpeed: Float,
    val tumblePhase: Float,
    val opacity: Float,
    val tintVariant: Int,
    val layer: Int, // 0 = far/soft, 1 = mid, 2 = near/crisp
)

/**
 * Delicate multi-depth falling sakura petals with gentle breeze drift and 3D flutter.
 * Decorative canvas only — zero touch handlers or per-frame UI recomposition.
 */
@Composable
internal fun SakuraFallingPetals(modifier: Modifier = Modifier) {
    val petals = remember {
        val random = Random(202604)
        List(18) { idx ->
            val layer = when {
                idx < 6 -> 0
                idx < 14 -> 1
                else -> 2
            }
            val sizeScale = when (layer) {
                0 -> 0.56f + random.nextFloat() * 0.24f
                1 -> 0.82f + random.nextFloat() * 0.34f
                else -> 1.12f + random.nextFloat() * 0.32f
            }
            val speed = when (layer) {
                0 -> 0.032f + random.nextFloat() * 0.018f
                1 -> 0.046f + random.nextFloat() * 0.024f
                else -> 0.062f + random.nextFloat() * 0.028f
            }
            val opacity = when (layer) {
                0 -> 0.32f + random.nextFloat() * 0.16f
                1 -> 0.52f + random.nextFloat() * 0.20f
                else -> 0.68f + random.nextFloat() * 0.18f
            }
            SakuraPetal(
                x = random.nextFloat(),
                phase = random.nextFloat(),
                speed = speed,
                driftX = 0.014f + random.nextFloat() * 0.022f,
                size = sizeScale,
                swayAmp = 0.024f + random.nextFloat() * 0.036f,
                swayFreq = 0.85f + random.nextFloat() * 0.75f,
                spinSpeed = (if (random.nextBoolean()) 1f else -1f) * (10f + random.nextFloat() * 18f),
                baseAngle = random.nextFloat() * 360f,
                tumbleSpeed = 1.1f + random.nextFloat() * 1.4f,
                tumblePhase = random.nextFloat() * 6.283f,
                opacity = opacity,
                tintVariant = idx % 3,
                layer = layer,
            )
        }
    }
    // Authentic single notched sakura petal silhouette (narrow base, rounded lobes, delicate V-notch tip).
    val petalPath = remember {
        Path().apply {
            moveTo(0f, 0.82f)
            cubicTo(-0.46f, 0.50f, -0.68f, -0.18f, -0.44f, -0.74f)
            cubicTo(-0.30f, -1.02f, -0.11f, -0.96f, 0f, -0.72f)
            cubicTo(0.11f, -0.96f, 0.30f, -1.02f, 0.44f, -0.74f)
            cubicTo(0.68f, -0.18f, 0.46f, 0.50f, 0f, 0.82f)
            close()
        }
    }
    val petalBrushes = remember {
        listOf(
            // Soft classic sakura pink -> blush white
            Brush.linearGradient(
                0.0f to Color(0xFFF39CB8),
                0.38f to Color(0xFFFBCAD9),
                0.78f to Color(0xFFFFEBF2),
                1.0f to Color(0xFFFFF8FA),
                start = Offset(0f, 0.82f),
                end = Offset(0f, -0.98f),
            ),
            // Warm peach-blossom sakura
            Brush.linearGradient(
                0.0f to Color(0xFFF7A8BF),
                0.42f to Color(0xFFFDD6E2),
                0.82f to Color(0xFFFFEFF4),
                1.0f to Color(0xFFFFFFFF),
                start = Offset(0f, 0.82f),
                end = Offset(0f, -0.98f),
            ),
            // Delicate pale petal
            Brush.linearGradient(
                0.0f to Color(0xFFEFA9C4),
                0.36f to Color(0xFFFCE0EB),
                0.80f to Color(0xFFFFF3F7),
                1.0f to Color(0xFFFFFFFF),
                start = Offset(0f, 0.82f),
                end = Offset(0f, -0.98f),
            ),
        )
    }
    val rimColor = Color(0xFFF5B2C8)
    val veinColor = Color(0xFFFFFAFC)

    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var previous = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            seconds.floatValue += ((now - previous) / 1_000_000_000f).coerceIn(0f, 0.05f)
            previous = now
        }
    }
    Canvas(modifier) {
        val time = seconds.floatValue
        val padPx = 24.dp.toPx()
        val travelH = size.height + padPx * 2f
        val baseRadius = 7.4.dp.toPx()
        for (petal in petals) {
            val progress = (petal.phase + time * petal.speed) % 1f
            // Smooth fade-in at top and fade-out near bottom so petals never pop in/out
            val edgeFade = when {
                progress < 0.08f -> progress / 0.08f
                progress > 0.88f -> ((1f - progress) / 0.12f).coerceAtLeast(0f)
                else -> 1f
            }
            val alpha = petal.opacity * edgeFade
            if (alpha <= 0.01f) continue

            val sway = sin((time * petal.swayFreq + petal.phase * 6.283f).toDouble()).toFloat() * petal.swayAmp +
                sin((time * petal.swayFreq * 0.45f + petal.tumblePhase).toDouble()).toFloat() * (petal.swayAmp * 0.45f)
            val rawX = (petal.x + time * petal.driftX + sway) % 1.12f
            val wrappedX = if (rawX < -0.06f) rawX + 1.12f else rawX - 0.06f
            val center = Offset(wrappedX * size.width, progress * travelH - padPx)
            val radius = baseRadius * petal.size

            // Simulate 3D wind flutter by gently foreshortening the petal width
            val tumbleCos = cos((time * petal.tumbleSpeed + petal.tumblePhase).toDouble()).toFloat()
            val flipScaleX = (0.28f + 0.72f * abs(tumbleCos)) * (if (tumbleCos >= 0f) 1f else -1f)
            val angle = petal.baseAngle + time * petal.spinSpeed + sway * 140f

            withTransform({
                translate(center.x, center.y)
                rotate(angle, Offset.Zero)
                scale(radius * flipScaleX, radius, Offset.Zero)
            }) {
                drawPath(petalPath, petalBrushes[petal.tintVariant], alpha = alpha)
                if (petal.layer >= 1) {
                    drawPath(
                        path = petalPath,
                        color = rimColor,
                        alpha = alpha * 0.34f,
                        style = Stroke(width = 0.045f),
                    )
                    drawLine(
                        color = veinColor,
                        start = Offset(0f, 0.56f),
                        end = Offset(0f, -0.34f),
                        strokeWidth = 0.045f,
                        cap = StrokeCap.Round,
                        alpha = alpha * 0.42f,
                    )
                }
            }
        }
    }
}
