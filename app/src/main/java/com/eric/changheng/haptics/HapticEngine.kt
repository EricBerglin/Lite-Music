package com.eric.changheng.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

enum class HapticStyle {
  TICK,    // 轻点
  CLICK,   // 确认
  TOGGLE,  // 切换
  HEAVY,   // 厚重
  COMPLETE,// 完成
  ALARM,   // 提醒
}

/**
 * Native fine-grained linear-motor haptics tuned for X-axis motors (e.g. REDMI K80 Ultra).
 * Supports all 5 original Changheng try-out patterns: 轻点 / 确认 / 厚重 / 完成 / 提醒.
 */
class HapticEngine(context: Context) {

  private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
  } else {
    @Suppress("DEPRECATION")
    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
  }

  fun perform(style: HapticStyle, enabled: Boolean, levelPercent: Int) {
    if (!enabled || levelPercent <= 0) return
    val vib = vibrator ?: return
    if (!vib.hasVibrator()) return
    val scale = (levelPercent.coerceIn(1, 100) / 100f)

    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val effect = when (style) {
          HapticStyle.TICK -> buildPrimitiveOrFallback(
            vib, VibrationEffect.Composition.PRIMITIVE_LOW_TICK, scale * 0.68f, 10L, scale * 0.50f
          )
          HapticStyle.CLICK -> buildPrimitiveOrFallback(
            vib, VibrationEffect.Composition.PRIMITIVE_CLICK, scale * 0.90f, 16L, scale * 0.78f
          )
          HapticStyle.TOGGLE -> buildPrimitiveOrFallback(
            vib, VibrationEffect.Composition.PRIMITIVE_TICK, scale * 0.82f, 13L, scale * 0.68f
          )
          HapticStyle.HEAVY -> buildPrimitiveOrFallback(
            vib, VibrationEffect.Composition.PRIMITIVE_THUD, scale, 26L, scale
          )
          HapticStyle.COMPLETE -> buildCompleteEffect(vib, scale)
          HapticStyle.ALARM -> buildAlarmEffect(vib, scale)
        }
        vib.vibrate(effect)
      } else {
        val amp = (255 * scale).toInt().coerceIn(1, 255)
        val effect = when (style) {
          HapticStyle.TICK -> VibrationEffect.createOneShot(10L, (amp * 0.5f).toInt().coerceIn(1, 255))
          HapticStyle.CLICK -> VibrationEffect.createOneShot(18L, amp)
          HapticStyle.TOGGLE -> VibrationEffect.createOneShot(14L, (amp * 0.72f).toInt().coerceIn(1, 255))
          HapticStyle.HEAVY -> VibrationEffect.createOneShot(30L, amp)
          HapticStyle.COMPLETE -> VibrationEffect.createWaveform(
            longArrayOf(0, 70, 90, 90, 110, 140),
            intArrayOf(0, amp, 0, amp, 0, amp),
            -1,
          )
          HapticStyle.ALARM -> VibrationEffect.createWaveform(
            longArrayOf(0, 140, 120, 140, 120, 220),
            intArrayOf(0, amp, 0, amp, 0, amp),
            -1,
          )
        }
        vib.vibrate(effect)
      }
    }
  }

  private fun buildPrimitiveOrFallback(
    vib: Vibrator,
    primitive: Int,
    primitiveScale: Float,
    fallbackMs: Long,
    fallbackScale: Float,
  ): VibrationEffect {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && vib.areAllPrimitivesSupported(primitive)) {
      return VibrationEffect.startComposition()
        .addPrimitive(primitive, primitiveScale.coerceIn(0.08f, 1.0f))
        .compose()
    }
    val amp = if (vib.hasAmplitudeControl()) {
      (255 * fallbackScale).toInt().coerceIn(1, 255)
    } else {
      VibrationEffect.DEFAULT_AMPLITUDE
    }
    return VibrationEffect.createOneShot(fallbackMs, amp)
  }

  private fun buildCompleteEffect(vib: Vibrator, scale: Float): VibrationEffect {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
      vib.areAllPrimitivesSupported(
        VibrationEffect.Composition.PRIMITIVE_CLICK,
        VibrationEffect.Composition.PRIMITIVE_THUD,
      )
    ) {
      val s = scale.coerceIn(0.15f, 1.0f)
      return VibrationEffect.startComposition()
        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, s * 0.75f, 0)
        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, s * 0.90f, 110)
        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, s, 140)
        .compose()
    }
    val amp = (255 * scale).toInt().coerceIn(1, 255)
    return VibrationEffect.createWaveform(
      longArrayOf(0, 75, 95, 95, 110, 140),
      intArrayOf(0, amp, 0, amp, 0, amp),
      -1,
    )
  }

  private fun buildAlarmEffect(vib: Vibrator, scale: Float): VibrationEffect {
    val amp = (255 * scale).toInt().coerceIn(1, 255)
    return VibrationEffect.createWaveform(
      longArrayOf(0, 140, 110, 140, 110, 220),
      intArrayOf(0, amp, 0, amp, 0, amp),
      -1,
    )
  }
}
