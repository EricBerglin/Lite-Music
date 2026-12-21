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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.bilipure.music.ui.theme.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

/**
 * Built-in phone-adapted (1280×2772, 19.5:9) HD splash artworks.
 */
enum class BuiltInSplashPreset(
    val id: String,
    val drawableRes: Int,
    val labelZh: String,
    val labelEn: String,
    val useLightStatusBar: Boolean,
    val fallbackColor: Color,
) {
    CLASSIC_WHITE(
        id = "classic_white",
        drawableRes = R.drawable.miku_splash_poster,
        labelZh = "纯白初音",
        labelEn = "Pure White",
        useLightStatusBar = true,
        fallbackColor = Color.White,
    ),
    SNOWBOARD(
        id = "snowboard",
        drawableRes = R.drawable.miku_splash_snowboard,
        labelZh = "雪山单板",
        labelEn = "Snowboard",
        useLightStatusBar = false,
        fallbackColor = Color(0xFF333F6A),
    ),
    CHRISTMAS(
        id = "christmas",
        drawableRes = R.drawable.miku_splash_christmas,
        labelZh = "圣诞礼盒",
        labelEn = "Christmas",
        useLightStatusBar = true,
        fallbackColor = Color.White,
    ),
}

const val SPLASH_MODE_ROTATE = "rotate"

fun resolveBuiltInSplashPreset(mode: String, rotationIndex: Int): BuiltInSplashPreset {
    val entries = BuiltInSplashPreset.entries
    if (mode == SPLASH_MODE_ROTATE || mode.isBlank()) {
        val safeIdx = ((rotationIndex % entries.size) + entries.size) % entries.size
        return entries[safeIdx]
    }
    return entries.firstOrNull { it.id == mode } ?: BuiltInSplashPreset.CLASSIC_WHITE
}

/**
 * MikuMiku Cold-Start Splash:
 * - Built-in mode: Full-bleed phone-adapted HD illustration (supports 3-artwork rotation or single pinned artwork),
 *   gentle settle zoom, dual-stage X-axis linear motor haptics, 4-corner rounding, tap anywhere to skip.
 * - Custom wallpaper mode: User's chosen gallery image full-bleed with subtle bottom readability scrim & slogan.
 */
@Composable
fun MajorSplashOverlay(
    durationMs: Int = 2200,
    builtInPreset: BuiltInSplashPreset = BuiltInSplashPreset.CLASSIC_WHITE,
    customImagePath: String = "",
    customSlogan: String = "",
    showLogoOnCustom: Boolean = true,
    showSlogan: Boolean = true,
    hapticEnabled: Boolean = true,
    onFinished: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var skipping by remember { mutableStateOf(false) }

    val customFile = remember(customImagePath) {
        customImagePath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
    }
    val hasCustomImage = customFile != null

    val bgImageScale = remember { Animatable(1.045f) }
    val sloganAlpha = remember { Animatable(0f) }
    val sloganOffsetY = remember { Animatable(with(density) { 8.dp.toPx() }) }
    val overlayAlpha = remember { Animatable(1f) }
    var finishedDispatched by remember { mutableStateOf(false) }

    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    LaunchedEffect(skipping) {
        if (skipping && !finishedDispatched) {
            finishedDispatched = true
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
            if (!finishedDispatched) {
                finishedDispatched = true
                onFinished()
            }
            return@LaunchedEffect
        }

        // Smooth subtle settle zoom across the splash hold
        launch {
            bgImageScale.animateTo(
                targetValue = 1.0f,
                animationSpec = tween((totalMs - exitMs).toInt().coerceAtLeast(500), easing = BiliPureMotion.PageEasing),
            )
        }

        // Haptic Pulse 1: strong deep linear-motor thump
        delay(85L)
        if (!skipping && hapticEnabled) triggerSplashStrongHaptic(context, isPeakPulse = false)

        if (hasCustomImage && showSlogan) {
            delay(65L)
            launch {
                sloganAlpha.animateTo(1f, tween(320, easing = BiliPureMotion.PageEasing))
            }
            launch {
                sloganOffsetY.animateTo(0f, tween(340, easing = BiliPureMotion.SnapEasing))
            }
            delay(150L)
        } else {
            delay(215L)
        }

        // Haptic Pulse 2: punchy full-strength linear-motor click
        if (!skipping && hapticEnabled) triggerSplashStrongHaptic(context, isPeakPulse = true)

        // Hold cleanly for remaining duration (elapsed so far = 300ms)
        val holdMs = (totalMs - 300L - exitMs).coerceAtLeast(320L)
        delay(holdMs)
        if (skipping || finishedDispatched) return@LaunchedEffect

        // Smooth dissolve into Home
        finishedDispatched = true
        overlayAlpha.animateTo(0f, tween(exitMs.toInt(), easing = BiliPureMotion.PageEasing))
        onFinished()
    }

    val lang = LocalAppLanguage.current
    val isEnglish = lang == AppLanguage.EN
    val resolvedMainSlogan = customSlogan.ifBlank {
        tr("MikuMiku · 发现好音乐", "MikuMiku · Pure Sound")
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .clip(RoundedCornerShape(36.dp))
            .background(if (hasCustomImage) Color(0xFF152546) else builtInPreset.fallbackColor)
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
            // Soft bottom & subtle top scrim so slogan stays crisp over any photo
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
        } else {
            // Built-in Phone-Adapted Full-Bleed HD Illustration Splash
            Image(
                painter = painterResource(id = builtInPreset.drawableRes),
                contentDescription = "MikuMiku · ${builtInPreset.labelZh}",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = bgImageScale.value
                        scaleY = bgImageScale.value
                    },
            )
        }

        // Bottom Brand Slogan Block (shown only on custom gallery wallpaper so default artwork stays clean)
        if (hasCustomImage && showSlogan) {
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
                    color = Color(0xFFF2F4FA),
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
                            .background(Color.White.copy(alpha = 0.28f)),
                    )
                    Text(
                        text = tr("Hi-Res 无损音质 · DeepSeek AI 驱动", "Hi-Res Lossless · DeepSeek AI"),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (isEnglish) 10.5.sp else 11.sp,
                            fontWeight = FontWeight.Normal,
                            letterSpacing = if (isEnglish) 0.15.sp else 0.4.sp,
                        ),
                        color = Color.White.copy(alpha = 0.56f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Box(
                        modifier = Modifier
                            .width(14.dp)
                            .height(0.6.dp)
                            .background(Color.White.copy(alpha = 0.28f)),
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

    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded = context.contentResolver.openInputStream(sourceUri)?.use {
        BitmapFactory.decodeStream(it, null, decodeOpts)
    } ?: return null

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
