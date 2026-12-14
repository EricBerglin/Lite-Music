package com.bilipure.music.ui.theme

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import kotlin.math.pow
import kotlin.math.roundToInt

@Immutable
data class PlayerHapticConfig(
    val volumeProgressiveEnabled: Boolean = true,
    val seekUniformEnabled: Boolean = true,
)

val LocalPlayerHapticConfig = staticCompositionLocalOf { PlayerHapticConfig() }

/**
 * Hardware-tuned X-axis linear motor haptics for Lite Music player sliders:
 * - Volume slider: delicate, velvety, progressively stronger ticks from 0% -> 100%
 * - Seek progress bar: 100% uniform, crisp, even mechanical ticks across the full bar
 */
object PlayerHaptics {

    private fun obtainVibrator(context: Context): Vibrator? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }

    /**
     * Delicate, velvety progressive haptic pulse whose intensity rises smoothly with [fraction] (0f..1f).
     */
    fun triggerVolumeStep(context: Context, fraction: Float) {
        val v = obtainVibrator(context) ?: return
        if (!v.hasVibrator()) return
        val f = fraction.coerceIn(0f, 1f)
        // Smooth eased curve: whisper-soft at low volume, gently & gradually fuller toward max volume
        val eased = f.pow(1.25f)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val hasLowTick = v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
                if (hasLowTick) {
                    val scale = (0.12f + 0.78f * eased).coerceIn(0.12f, 0.90f)
                    val effect = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, scale)
                        .compose()
                    v.vibrate(effect)
                    return
                }
                val hasTick = v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK)
                if (hasTick) {
                    val scale = (0.10f + 0.72f * eased).coerceIn(0.10f, 0.82f)
                    val effect = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, scale)
                        .compose()
                    v.vibrate(effect)
                    return
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val durationMs = (6L + (9f * eased).roundToInt()).coerceIn(6L, 15L)
                val amplitude = if (v.hasAmplitudeControl()) {
                    (22 + (188f * eased).roundToInt()).coerceIn(22, 210)
                } else {
                    VibrationEffect.DEFAULT_AMPLITUDE
                }
                v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(8L)
            }
        }
    }

    /**
     * Uniform, constant-strength mechanical micro-tick for playback seek scrubbing (zero ramp-up).
     */
    fun triggerSeekTick(context: Context) {
        val v = obtainVibrator(context) ?: return
        if (!v.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val hasLowTick = v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
                if (hasLowTick) {
                    val effect = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.34f)
                        .compose()
                    v.vibrate(effect)
                    return
                }
                val hasTick = v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK)
                if (hasTick) {
                    val effect = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.28f)
                        .compose()
                    v.vibrate(effect)
                    return
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amplitude = if (v.hasAmplitudeControl()) 58 else VibrationEffect.DEFAULT_AMPLITUDE
                v.vibrate(VibrationEffect.createOneShot(7L, amplitude))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(6L)
            }
        }
    }

    /**
     * Signature double-pulse "lub-dub" (扑通—扑通) tactile heartbeat vibration
     * fired when entering Heartbeat Mode (心动模式).
     */
    fun triggerHeartbeatEntrance(context: Context) {
        val v = obtainVibrator(context) ?: return
        if (!v.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val hasRiseAndThud = v.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                    VibrationEffect.Composition.PRIMITIVE_THUD,
                )
                if (hasRiseAndThud) {
                    val effect = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.58f)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.92f, 115)
                        .compose()
                    v.vibrate(effect)
                    return
                }
                val hasClick = v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)
                if (hasClick) {
                    val effect = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.55f)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.95f, 120)
                        .compose()
                    v.vibrate(effect)
                    return
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(0L, 28L, 105L, 46L)
                val amplitudes = if (v.hasAmplitudeControl()) {
                    intArrayOf(0, 145, 0, 235)
                } else {
                    intArrayOf(0, VibrationEffect.DEFAULT_AMPLITUDE, 0, VibrationEffect.DEFAULT_AMPLITUDE)
                }
                v.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(longArrayOf(0L, 28L, 105L, 46L), -1)
            }
        }
    }

    /**
     * Crisp, bouncy X-axis linear motor pop for likes & red-heart taps
     * (bright crisp click on like, whisper-soft micro-tick on unlike).
     */
    fun triggerLikeBurst(context: Context, liked: Boolean) {
        val v = obtainVibrator(context) ?: return
        if (!v.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (liked) {
                    if (v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)) {
                        val effect = VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.68f)
                            .compose()
                        v.vibrate(effect)
                        return
                    }
                    if (v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK)) {
                        val effect = VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.60f)
                            .compose()
                        v.vibrate(effect)
                        return
                    }
                } else {
                    if (v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)) {
                        val effect = VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.24f)
                            .compose()
                        v.vibrate(effect)
                        return
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val dur = if (liked) 13L else 7L
                val amp = if (v.hasAmplitudeControl()) (if (liked) 165 else 52) else VibrationEffect.DEFAULT_AMPLITUDE
                v.vibrate(VibrationEffect.createOneShot(dur, amp))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(if (liked) 12L else 6L)
            }
        }
    }
}

class SliderHapticTracker(
    private val context: Context,
    private val steps: Int,
    private val minIntervalMs: Long,
    private val isProgressive: Boolean,
) {
    private var lastStep: Int = -1
    private var lastEmitMs: Long = 0L

    fun onStart(fraction: Float, enabled: Boolean) {
        val step = (fraction.coerceIn(0f, 1f) * steps).roundToInt()
        lastStep = step
        if (!enabled) return
        val now = SystemClock.uptimeMillis()
        lastEmitMs = now
        if (isProgressive) {
            PlayerHaptics.triggerVolumeStep(context, fraction)
        } else {
            PlayerHaptics.triggerSeekTick(context)
        }
    }

    fun onMove(fraction: Float, enabled: Boolean) {
        if (!enabled) return
        val clamped = fraction.coerceIn(0f, 1f)
        val step = (clamped * steps).roundToInt()
        val now = SystemClock.uptimeMillis()
        if (step != lastStep && (now - lastEmitMs) >= minIntervalMs) {
            lastStep = step
            lastEmitMs = now
            if (isProgressive) {
                PlayerHaptics.triggerVolumeStep(context, clamped)
            } else {
                PlayerHaptics.triggerSeekTick(context)
            }
        }
    }

    fun onTap(fraction: Float, enabled: Boolean) {
        if (!enabled) return
        val clamped = fraction.coerceIn(0f, 1f)
        lastStep = (clamped * steps).roundToInt()
        lastEmitMs = SystemClock.uptimeMillis()
        if (isProgressive) {
            PlayerHaptics.triggerVolumeStep(context, clamped)
        } else {
            PlayerHaptics.triggerSeekTick(context)
        }
    }

    fun reset() {
        lastStep = -1
    }
}

@Composable
fun rememberVolumeHapticTracker(): SliderHapticTracker {
    val context = LocalContext.current
    return remember(context) {
        SliderHapticTracker(
            context = context,
            steps = 28,
            minIntervalMs = 22L,
            isProgressive = true,
        )
    }
}

@Composable
fun rememberSeekHapticTracker(): SliderHapticTracker {
    val context = LocalContext.current
    return remember(context) {
        SliderHapticTracker(
            context = context,
            steps = 40,
            minIntervalMs = 28L,
            isProgressive = false,
        )
    }
}
