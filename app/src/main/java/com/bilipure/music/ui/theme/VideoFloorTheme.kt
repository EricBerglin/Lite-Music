package com.bilipure.music.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Controls whether the 2nd-floor Video/Live/Posts experience uses:
 * - `false` (default): 暗夜黑粉模式 (Obsidian Black + Sakura Pink `#FF5C93`)
 * - `true`: 晴天白蓝模式 (Sunny Sky White + Crisp Azure Blue `#1D8BFF`)
 */
val LocalVideoSunnyMode = staticCompositionLocalOf { false }

object VideoFloorColors {
    // 暗夜黑粉 (Obsidian Black + Sakura Pink)
    val DarkBgCanvas = Color(0xFF07070A)
    val DarkBgSurface = Color(0xFF111115)
    val DarkBgElevated = Color(0xFF1A1A20)
    val DarkAccent = Color(0xFFFF5C93)
    val DarkAccentFill = Color(0xFFE84A85)
    val DarkAccentSecondary = Color(0xFFFF85AF)

    // 晴天白蓝 (Sunny Sky White + Azure Blue)
    val SunnyBgCanvas = Color(0xFFF5FAFF)
    val SunnyBgSurface = Color(0xFFFFFFFF)
    val SunnyBgElevated = Color(0xFFEAF3FE)
    val SunnyAccent = Color(0xFF1D8BFF)
    val SunnyAccentFill = Color(0xFF1D8BFF)
    val SunnyAccentSecondary = Color(0xFF38BDF8)
    val SunnyChipText = Color(0xFF0B68D6)
    val SunnyTextPrimary = Color(0xFF0F172A)
    val SunnyTextSecondary = Color(0xFF475569)
    val SunnyTextMuted = Color(0xFF7B8CA3)
}

fun videoFloorPalette(isSunny: Boolean): BiliPurePalette {
    return if (isSunny) {
        BiliPurePalette(
            id = AppThemeId.SKY_BLUE,
            isDark = false,
            bgCanvas = VideoFloorColors.SunnyBgCanvas,
            bgSurface = VideoFloorColors.SunnyBgSurface,
            bgElevated = VideoFloorColors.SunnyBgElevated,
            glassSurface = Color(0xEBFFFFFF),
            glassBorder = Color(0x2E1D8BFF),
            accent = VideoFloorColors.SunnyAccent,
            accentSecondary = VideoFloorColors.SunnyAccentSecondary,
            accentSoft = Color(0x1C1D8BFF),
            goldSoft = Color(0x24F59E0B),
            roseChipText = VideoFloorColors.SunnyChipText,
            onAccent = Color.White,
            onAccentPill = Color.White,
            textPrimary = VideoFloorColors.SunnyTextPrimary,
            textSecondary = VideoFloorColors.SunnyTextSecondary,
            textMuted = VideoFloorColors.SunnyTextMuted,
            divider = Color(0x1A1D8BFF),
            danger = Color(0xFFE54865),
            success = Color(0xFF16A34A),
            ambientTop = Color(0xFFE6F3FF),
            ambientBottom = Color(0xFFFFFFFF),
            accentFill = VideoFloorColors.SunnyAccentFill,
            onAccentFill = Color.White,
            brandAccentOverride = VideoFloorColors.SunnyAccent,
        )
    } else {
        BiliPurePalette(
            id = AppThemeId.DARK,
            isDark = true,
            bgCanvas = VideoFloorColors.DarkBgCanvas,
            bgSurface = VideoFloorColors.DarkBgSurface,
            bgElevated = VideoFloorColors.DarkBgElevated,
            glassSurface = Color(0xFF121216),
            glassBorder = Color(0x2EFF5C93),
            accent = VideoFloorColors.DarkAccent,
            accentSecondary = VideoFloorColors.DarkAccentSecondary,
            accentSoft = Color(0x38D63373),
            goldSoft = Color(0x38F59E0B),
            roseChipText = Color(0xFFFFB3CE),
            onAccent = Color.White,
            onAccentPill = Color.White,
            textPrimary = Color(0xFFF5F5F7),
            textSecondary = Color(0xFFB5B5BD),
            textMuted = Color(0xFF82828C),
            divider = Color(0x29FF5C93),
            danger = Color(0xFFFF6B8A),
            success = Color(0xFF4ADE80),
            ambientTop = Color(0xFF0A0A0C),
            ambientBottom = Color(0xFF000000),
            accentFill = VideoFloorColors.DarkAccentFill,
            onAccentFill = Color.White,
            brandAccentOverride = VideoFloorColors.DarkAccent,
        )
    }
}

fun videoFloorVerticalGradient(isSunny: Boolean): Brush {
    return if (isSunny) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFE4F2FF),
                Color(0xFFF3F9FF),
                Color(0xFFFFFFFF),
            ),
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF050507),
                Color(0xFF0E0E14),
                Color(0xFF1B1A24),
            ),
        )
    }
}
