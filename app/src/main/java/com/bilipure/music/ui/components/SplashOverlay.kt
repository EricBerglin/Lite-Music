package com.bilipure.music.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bilipure.music.R
import com.bilipure.music.ui.theme.AppLanguage
import com.bilipure.music.ui.theme.BiliPureMotion
import com.bilipure.music.ui.theme.LocalAppLanguage
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

/**
 * Customizable NetEase-Inspired Cold-Start Splash:
 * - Default mode: Pure deep OLED black (#07070B) + 512px transparent HD Major Music emblem
 * - Custom wallpaper mode: User's chosen gallery image full-bleed with gentle settle zoom + bottom readability scrim
 * - Customizable duration (default 1.5s, configurable 1.0s / 1.5s / 2.2s / 3.0s), custom slogan, logo & haptic toggles
 * - Punchy dual-stage X-axis linear motor haptics, tap anywhere to skip
 */
@Composable
fun MajorSplashOverlay(
    durationMs: Int = 2200,
    customImagePath: String = "",
    customSlogan: String = "",
    showLogoOnCustom: Boolean = true,
    showSlogan: Boolean = true,
    hapticEnabled: Boolean = true,
    onFinished: () -> Unit,
) {
    val context = LocalContext.current
    val palette = LocalBiliPurePalette.current
    val density = LocalDensity.current
    var skipping by remember { mutableStateOf(false) }

    val customFile = remember(customImagePath) {
        customImagePath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
    }
    val hasCustomImage = customFile != null

    val logoAlpha = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.86f) }
    val bgImageScale = remember { Animatable(1.06f) }

    val sloganAlpha = remember { Animatable(0f) }
    val sloganOffsetY = remember { Animatable(with(density) { 8.dp.toPx() }) }

    val overlayAlpha = remember { Animatable(1f) }

    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    LaunchedEffect(skipping) {
        if (skipping) {
            overlayAlpha.animateTo(0f, tween(160, easing = BiliPureMotion.PageEasing))
            onFinished()
        }
    }

    LaunchedEffect(Unit) {
        val totalMs = durationMs.coerceIn(900, 4000).toLong()
        val exitMs = 260L

        if (reducedMotion) {
            if (hapticEnabled) triggerSplashStrongHaptic(context, isPeakPulse = true)
            delay(220L)
            onFinished()
            return@LaunchedEffect
        }

        // Phase 1: Emblem / custom wallpaper glides into focus
        launch {
            logoAlpha.animateTo(1f, tween(260, easing = BiliPureMotion.SnapEasing))
        }
        launch {
            logoScale.animateTo(1.0f, tween(480, easing = BiliPureMotion.SnapEasing))
        }
        if (hasCustomImage) {
            launch {
                bgImageScale.animateTo(1.0f, tween((totalMs - exitMs).toInt().coerceAtLeast(500), easing = BiliPureMotion.PageEasing))
            }
        }

        // Haptic Pulse 1: strong deep linear-motor thump
        delay(85L)
        if (!skipping && hapticEnabled) triggerSplashStrongHaptic(context, isPeakPulse = false)

        // Phase 2: Bottom slogan & micro-caption glide in
        delay(65L)
        launch {
            sloganAlpha.animateTo(1f, tween(320, easing = BiliPureMotion.PageEasing))
        }
        launch {
            sloganOffsetY.animateTo(0f, tween(340, easing = BiliPureMotion.SnapEasing))
        }

        // Haptic Pulse 2: punchy full-strength click right as emblem & slogan settle
        delay(150L)
        if (!skipping && hapticEnabled) triggerSplashStrongHaptic(context, isPeakPulse = true)

        // Hold cleanly for the remaining configured duration (elapsed so far = 300ms)
        val holdMs = (totalMs - 300L - exitMs).coerceAtLeast(320L)
        delay(holdMs)
        if (skipping) return@LaunchedEffect

        // Phase 3: Smooth dissolve into Home
        launch {
            logoScale.animateTo(1.08f, tween(exitMs.toInt(), easing = BiliPureMotion.PageEasing))
        }
        overlayAlpha.animateTo(0f, tween(exitMs.toInt(), easing = BiliPureMotion.PageEasing))
        onFinished()
    }

    val lang = LocalAppLanguage.current
    val isEnglish = lang == AppLanguage.EN
    val resolvedMainSlogan = customSlogan.ifBlank {
        tr("Lite Music · 发现好音乐", "Lite Music · Pure Sound")
    }
    val mainSloganColor = if (hasCustomImage) Color(0xFFF2F4FA) else if (palette.isDark) palette.textPrimary else Color(0xFF15171E)
    val subSloganColor = if (hasCustomImage) Color.White.copy(alpha = 0.56f) else if (palette.isDark) palette.textMuted else Color(0xFF15171E).copy(alpha = 0.48f)
    val dividerColor = if (hasCustomImage) Color.White.copy(alpha = 0.28f) else if (palette.isDark) palette.divider else Color(0xFF15171E).copy(alpha = 0.18f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .background(if (hasCustomImage) Color(0xFF07070B) else if (palette.isDark) palette.bgCanvas else Color.White)
            .clickable(
                interactionSource = null,
                indication = null,
            ) {
                skipping = true
            },
    ) {
        if (customFile != null) {
            // User's Custom Full-Bleed Splash Wallpaper
            AsyncImage(
                model = customFile,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = bgImageScale.value
                        scaleY = bgImageScale.value
                    },
            )
            // Soft bottom & subtle top scrim so emblem and slogan stay crisp over any photo
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.22f),
                            0.45f to Color.Black.copy(alpha = 0.14f),
                            0.78f to Color.Black.copy(alpha = 0.52f),
                            1.0f to Color.Black.copy(alpha = 0.80f),
                        )
                    ),
            )
        }

        // Center HD Lite Music Emblem ONLY on default pure-white splash (never overlaid on user's custom photo!)
        if (!hasCustomImage) {
            Image(
                painter = painterResource(id = R.drawable.ic_major_splash_logo),
                colorFilter = if (palette.isDark || palette.isAccentVariant) ColorFilter.tint(palette.accent) else null,
                contentDescription = "Lite Music",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(228.dp)
                    .graphicsLayer {
                        alpha = logoAlpha.value
                        scaleX = logoScale.value
                        scaleY = logoScale.value
                        translationY = with(density) { (-30).dp.toPx() }
                    },
            )
        }

        // Bottom Brand Slogan Block (NetEase Cloud Music editorial hierarchy)
        if (showSlogan) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 38.dp, start = 24.dp, end = 24.dp)
                    .graphicsLayer {
                        alpha = sloganAlpha.value
                        translationY = sloganOffsetY.value
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = resolvedMainSlogan,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = if (isEnglish) 15.5.sp else 17.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = if (isEnglish) 0.3.sp else 0.9.sp,
                    ),
                    color = mainSloganColor,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(9.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(14.dp)
                            .height(0.6.dp)
                            .background(dividerColor),
                    )
                    Text(
                        text = tr("Hi-Res 无损音质 · DeepSeek AI 驱动", "Hi-Res Lossless · DeepSeek AI"),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (isEnglish) 10.5.sp else 11.sp,
                            fontWeight = FontWeight.Normal,
                            letterSpacing = if (isEnglish) 0.15.sp else 0.4.sp,
                        ),
                        color = subSloganColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Box(
                        modifier = Modifier
                            .width(14.dp)
                            .height(0.6.dp)
                            .background(dividerColor),
                    )
                }
            }
        }
    }
}

/**
 * Safely copies & downscales a user-selected gallery image into private app storage so it
 * loads instantaneously on cold start without requiring persistent gallery permissions.
 */
fun saveCustomSplashImage(context: Context, sourceUri: Uri, oldPath: String): String? = runCatching {
    // Pass 1: Read image bounds only to compute safe subsampling
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(sourceUri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val rawW = bounds.outWidth
    val rawH = bounds.outHeight
    if (rawW <= 0 || rawH <= 0) return null

    var sample = 1
    val maxDim = 1920
    while ((rawW / sample) > maxDim * 2 || (rawH / sample) > maxDim * 2) {
        sample *= 2
    }

    // Pass 2: Decode downsampled bitmap
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded = context.contentResolver.openInputStream(sourceUri)?.use {
        BitmapFactory.decodeStream(it, null, decodeOpts)
    } ?: return null

    // Final exact scale to <= 1920px on longest side
    val longest = maxOf(decoded.width, decoded.height)
    val finalBmp = if (longest > maxDim) {
        val ratio = maxDim.toFloat() / longest.toFloat()
        val w = (decoded.width * ratio).toInt().coerceAtLeast(1)
        val h = (decoded.height * ratio).toInt().coerceAtLeast(1)
        Bitmap.createScaledBitmap(decoded, w, h, true).also {
            if (it != decoded) decoded.recycle()
        }
    } else {
        decoded
    }

    val outFile = File(context.filesDir, "custom_splash_${System.currentTimeMillis()}.jpg")
    FileOutputStream(outFile).use { fos ->
        finalBmp.compress(Bitmap.CompressFormat.JPEG, 92, fos)
    }
    finalBmp.recycle()

    // Remove previous custom splash file if present
    if (oldPath.isNotBlank() && oldPath != outFile.absolutePath) {
        runCatching { File(oldPath).delete() }
    }
    outFile.absolutePath
}.getOrNull()

/**
 * Strong, crisp dual-stage X-axis linear motor haptic feedback:
 * - Pulse 1 (isPeakPulse = false): rich PRIMITIVE_THUD / PRIMITIVE_LOW_TICK at 0.90f
 * - Pulse 2 (isPeakPulse = true): punchy full-strength PRIMITIVE_CLICK at 1.0f
 */
private fun triggerSplashStrongHaptic(
    context: Context,
    isPeakPulse: Boolean,
) {
    runCatching {
        val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            mgr?.defaultVibrator ?: return
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        }
        if (!vibrator.hasVibrator()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val preferredPrimitives = if (isPeakPulse) {
                listOf(VibrationEffect.Composition.PRIMITIVE_CLICK, VibrationEffect.Composition.PRIMITIVE_TICK)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                listOf(
                    VibrationEffect.Composition.PRIMITIVE_THUD,
                    VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                )
            } else {
                listOf(VibrationEffect.Composition.PRIMITIVE_CLICK)
            }

            val chosen = preferredPrimitives.firstOrNull { vibrator.areAllPrimitivesSupported(it) }
            if (chosen != null) {
                val strength = if (isPeakPulse) 1.0f else 0.90f
                val effect = VibrationEffect.startComposition()
                    .addPrimitive(chosen, strength)
                    .compose()
                vibrator.vibrate(effect)
                return
            }
        }

        val durationMs = if (isPeakPulse) 22L else 28L
        val amplitude = if (isPeakPulse) 255 else 195
        vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
    }
}
