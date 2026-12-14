package com.bilipure.music.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class AppThemeId(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val isDark: Boolean,
) {
    PURE_WHITE_CARD("pure_white_card", "纯白卡片", "雾白画布 · 樱粉卡片", false),
    DARK("dark", "深色模式", "深黑画布 · 灰色卡片 · 紫色强调", true),
    WHITE_RED("white_red", "白红", "白色画布 · 红色强调", false);

    companion object {
        fun fromId(id: String?): AppThemeId = when (id) {
            "black_green" -> DARK
            else -> entries.firstOrNull { it.id == id } ?: PURE_WHITE_CARD
        }
    }
}

@Immutable
data class BiliPurePalette(
    val id: AppThemeId,
    val isDark: Boolean,
    val bgCanvas: Color,
    val bgSurface: Color,
    val bgElevated: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val accent: Color,
    val accentSecondary: Color,
    val accentSoft: Color,
    val goldSoft: Color,
    val roseChipText: Color,
    val onAccent: Color,
    val onAccentPill: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val divider: Color,
    val danger: Color,
    val success: Color,
    val ambientTop: Color,
    val ambientBottom: Color,
    val accentFill: Color = accent,
    val onAccentFill: Color = onAccent,
) {
    val isPureWhiteCard: Boolean get() = true
    val isAccentVariant: Boolean get() = id == AppThemeId.WHITE_RED
}

fun paletteFor(themeId: AppThemeId): BiliPurePalette = when (themeId) {
    AppThemeId.PURE_WHITE_CARD -> BiliPurePalette(
        id = themeId,
        isDark = false,
        bgCanvas = Color(0xFFF1F3F6),
        bgSurface = Color(0xFFFFFFFF),
        bgElevated = Color(0xFFF4F6F9),
        glassSurface = Color(0xFFFFFFFF),
        glassBorder = Color(0x0D111216),
        accent = Color(0xFFFF5C93),
        accentSecondary = Color(0xFFFF85AF),
        accentSoft = Color(0xFFFCE8F0),
        goldSoft = Color(0xFFFAF2D2),
        roseChipText = Color(0xFFFF5C93),
        onAccent = Color(0xFFFFFFFF),
        onAccentPill = Color(0xFFFFFFFF),
        textPrimary = Color(0xFF111216),
        textSecondary = Color(0xFF6B707C),
        textMuted = Color(0xFF9499A6),
        divider = Color(0x0E111216),
        danger = Color(0xFFE54865),
        success = Color(0xFF16A34A),
        ambientTop = Color(0xFFF1F3F6),
        ambientBottom = Color(0xFFF1F3F6),
    )
    AppThemeId.DARK -> BiliPurePalette(
        id = themeId,
        isDark = true,
        bgCanvas = Color(0xFF080809),
        bgSurface = Color(0xFF414145),
        bgElevated = Color(0xFF4B4B4F),
        glassSurface = Color(0xFF38383C),
        glassBorder = Color(0xFF626269),
        accent = Color(0xFFD3B7FF),
        accentSecondary = Color(0xFFE0CCFF),
        accentSoft = Color(0xFF40265E),
        goldSoft = Color(0xFF3C3220),
        roseChipText = Color(0xFFE0CCFF),
        onAccent = Color(0xFF231536),
        onAccentPill = Color.White,
        textPrimary = Color(0xFFF3F4F7),
        textSecondary = Color(0xFFDEDEE4),
        textMuted = Color(0xFFC8C8D1),
        divider = Color(0xFF616166),
        danger = Color(0xFFFF8F80),
        success = Color(0xFF75DBA0),
        ambientTop = Color(0xFF111113),
        ambientBottom = Color(0xFF080809),
        accentFill = Color(0xFF6436AD),
        onAccentFill = Color.White,
    )
    AppThemeId.WHITE_RED -> paletteFor(AppThemeId.PURE_WHITE_CARD).copy(
        id = themeId,
        accent = Color(0xFFB32439),
        accentSecondary = Color(0xFFC9374D),
        accentSoft = Color(0xFFFCE8EB),
        roseChipText = Color(0xFF9D2034),
        accentFill = Color(0xFFB32439),
    )
}

val LocalBiliPurePalette = staticCompositionLocalOf { paletteFor(AppThemeId.PURE_WHITE_CARD) }

private val BiliPureTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.3.sp,
    ),
)

@Composable
fun BiliPureTheme(
    themeId: AppThemeId,
    language: AppLanguage = AppLanguage.ZH,
    content: @Composable () -> Unit,
) {
    val target = paletteFor(themeId)
    val animSpec = tween<Color>(durationMillis = 360)

    val bgCanvas by animateColorAsState(target.bgCanvas, animSpec, label = "bgCanvas")
    val bgSurface by animateColorAsState(target.bgSurface, animSpec, label = "bgSurface")
    val bgElevated by animateColorAsState(target.bgElevated, animSpec, label = "bgElevated")
    val glassSurface by animateColorAsState(target.glassSurface, animSpec, label = "glassSurface")
    val accent by animateColorAsState(target.accent, animSpec, label = "accent")
    val accentSecondary by animateColorAsState(target.accentSecondary, animSpec, label = "accentSecondary")
    val textPrimary by animateColorAsState(target.textPrimary, animSpec, label = "textPrimary")
    val textSecondary by animateColorAsState(target.textSecondary, animSpec, label = "textSecondary")
    val ambientTop by animateColorAsState(target.ambientTop, animSpec, label = "ambientTop")

    val animatedPalette = target.copy(
        bgCanvas = bgCanvas,
        bgSurface = bgSurface,
        bgElevated = bgElevated,
        glassSurface = glassSurface,
        accent = accent,
        accentSecondary = accentSecondary,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        ambientTop = ambientTop,
        accentFill = if (target.isDark) target.accentFill else accent,
    )

    val colorScheme = if (target.isDark) {
        darkColorScheme(
            primary = accent,
            onPrimary = target.onAccent,
            secondary = accentSecondary,
            onSecondary = target.onAccent,
            primaryContainer = target.accentSoft,
            onPrimaryContainer = target.roseChipText,
            secondaryContainer = target.accentSoft,
            onSecondaryContainer = target.roseChipText,
            background = bgCanvas,
            onBackground = textPrimary,
            surface = bgSurface,
            onSurface = textPrimary,
            surfaceVariant = bgElevated,
            onSurfaceVariant = textSecondary,
            surfaceTint = accent,
            surfaceContainerLowest = bgCanvas,
            surfaceContainerLow = bgSurface,
            surfaceContainer = glassSurface,
            surfaceContainerHigh = bgElevated,
            surfaceContainerHighest = bgElevated,
            outline = target.textMuted,
            outlineVariant = target.glassBorder,
            inverseSurface = target.textPrimary,
            inverseOnSurface = target.bgCanvas,
            error = target.danger,
            onError = target.onAccent,
            errorContainer = target.accentSoft,
            onErrorContainer = target.danger,
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = target.onAccent,
            secondary = accentSecondary,
            background = bgCanvas,
            onBackground = textPrimary,
            surface = bgSurface,
            onSurface = textPrimary,
            surfaceVariant = bgElevated,
            onSurfaceVariant = textSecondary,
            outline = target.glassBorder,
            error = target.danger,
        ).let { scheme ->
            if (target.isAccentVariant) {
                scheme.copy(
                    onSecondary = target.onAccent,
                    primaryContainer = target.accentSoft,
                    onPrimaryContainer = target.roseChipText,
                    secondaryContainer = target.accentSoft,
                    onSecondaryContainer = target.roseChipText,
                )
            } else {
                scheme
            }
        }
    }

    CompositionLocalProvider(
        LocalBiliPurePalette provides animatedPalette,
        LocalAppLanguage provides language,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BiliPureTypography,
            content = content,
        )
    }
}
