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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

enum class AppThemeId(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val isDark: Boolean,
) {
    PURE_WHITE_CARD("pure_white_card", "纯白卡片", "雾白画布 · 樱粉强调", false),
    PURE_BLACK("pure_black", "纯白卡片 · 深色", "OLED 纯黑画布 · 极暗卡片 · 樱粉强调", true),
    MINT_TEAL("mint_teal", "薄荷青绿", "雾白画布 · 图标青绿强调", false),
    MINT_TEAL_DARK("mint_teal_dark", "薄荷青绿 · 深色", "OLED 纯黑画布 · 极暗卡片 · 亮青绿强调", true),
    SKY_BLUE("sky_blue", "晴空蓝", "雾白画布 · 图标晴空蓝强调", false),
    SKY_BLUE_DARK("sky_blue_dark", "晴空蓝 · 深色", "OLED 纯黑画布 · 极暗卡片 · 冰蓝强调", true),
    WHITE_RED("white_red", "白红", "纯白画布 · 绯红强调", false),
    DARK("dark", "白红 · 深色", "暗墨黑画布 · 炭红卡片 · 绯红强调", true),
    COMIC_CARD("comic_card", "卡片风", "暖米方格纸 · 纯黑描边硬投影 · 绯红强调", false),
    COMIC_CARD_DARK("comic_card_dark", "卡片风 · 深色", "暗墨漫画纸 · 浅墨粗框绯红硬投影", true);

    fun toggledMode(): AppThemeId = when (this) {
        PURE_WHITE_CARD -> PURE_BLACK
        PURE_BLACK -> PURE_WHITE_CARD
        MINT_TEAL -> MINT_TEAL_DARK
        MINT_TEAL_DARK -> MINT_TEAL
        SKY_BLUE -> SKY_BLUE_DARK
        SKY_BLUE_DARK -> SKY_BLUE
        WHITE_RED -> DARK
        DARK -> WHITE_RED
        COMIC_CARD -> COMIC_CARD_DARK
        COMIC_CARD_DARK -> COMIC_CARD
    }

    companion object {
        fun fromId(id: String?): AppThemeId = when (id) {
            "black_green" -> MINT_TEAL_DARK
            else -> entries.firstOrNull { it.id == id } ?: PURE_WHITE_CARD
        }
    }
}

enum class AppThemeFamily(
    val lightTheme: AppThemeId,
    val darkTheme: AppThemeId,
) {
    PURE_WHITE(AppThemeId.PURE_WHITE_CARD, AppThemeId.PURE_BLACK),
    SKY_BLUE(AppThemeId.SKY_BLUE, AppThemeId.SKY_BLUE_DARK),
    MINT_TEAL(AppThemeId.MINT_TEAL, AppThemeId.MINT_TEAL_DARK),
    WHITE_RED(AppThemeId.WHITE_RED, AppThemeId.DARK),
    COMIC_CARD(AppThemeId.COMIC_CARD, AppThemeId.COMIC_CARD_DARK);

    fun contains(themeId: AppThemeId): Boolean = themeId == lightTheme || themeId == darkTheme
    fun resolveForMode(isDark: Boolean): AppThemeId = if (isDark) darkTheme else lightTheme

    companion object {
        fun of(themeId: AppThemeId): AppThemeFamily =
            entries.firstOrNull { it.contains(themeId) } ?: PURE_WHITE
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
    val brandAccentOverride: Color? = null,
) {
    val isPureWhiteCard: Boolean get() = true
    val isPureBlack: Boolean get() = id == AppThemeId.PURE_BLACK
    val isMintTeal: Boolean get() = id == AppThemeId.MINT_TEAL || id == AppThemeId.MINT_TEAL_DARK
    val isSkyBlue: Boolean get() = id == AppThemeId.SKY_BLUE || id == AppThemeId.SKY_BLUE_DARK
    val isRedTheme: Boolean get() = id == AppThemeId.WHITE_RED || id == AppThemeId.DARK
    val isComicCard: Boolean get() = id == AppThemeId.COMIC_CARD || id == AppThemeId.COMIC_CARD_DARK
    val isAccentVariant: Boolean get() = isRedTheme || isMintTeal || isSkyBlue || isComicCard

    /** Crisp Neo-Brutalist comic border ink (jet-black on cream paper, warm chalk on dark ink). */
    val comicBorder: Color get() = if (isDark) Color(0xFFEAE3D5) else Color(0xFF141414)

    /** Solid offset hard shadow color for 「卡片风」 panels and controls. */
    val comicShadow: Color get() = if (isDark) Color(0xFFD41E2B) else Color(0xFF141414)

    /** Feed page background for video/article/profile/search screens. */
    val feedPageBg: Color get() = if (isDark || isComicCard) bgCanvas else Color.White

    /** Soft elevated chip/pill/control surface that adapts cleanly across dark, comic, and light themes. */
    val softPillBg: Color get() = if (isDark || isComicCard) bgElevated else Color(0xFFF3F4F7)

    /** Accent color for Little-TV / Danmaku / AI / Kazumi chrome matching each theme family. */
    val brandAccent: Color get() = brandAccentOverride ?: when (id) {
        AppThemeId.MINT_TEAL -> accent
        AppThemeId.MINT_TEAL_DARK -> Color(0xFF22BFA9)
        AppThemeId.SKY_BLUE -> accent
        AppThemeId.SKY_BLUE_DARK -> Color(0xFF4BB4F5)
        AppThemeId.WHITE_RED -> accent
        AppThemeId.DARK -> accentFill
        AppThemeId.COMIC_CARD -> accent
        AppThemeId.COMIC_CARD_DARK -> accentFill
        else -> Color(0xFFFB7299)
    }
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
    AppThemeId.MINT_TEAL -> paletteFor(AppThemeId.PURE_WHITE_CARD).copy(
        id = themeId,
        accent = Color(0xFF1EB8A3),
        accentSecondary = Color(0xFF42E3CD),
        accentSoft = Color(0xFFE6F8F5),
        roseChipText = Color(0xFF0E7A6B),
        accentFill = Color(0xFF22BEA8),
    )
    AppThemeId.MINT_TEAL_DARK -> paletteFor(AppThemeId.PURE_BLACK).copy(
        id = themeId,
        accent = Color(0xFF34DEC7),
        accentSecondary = Color(0xFF6EF0DE),
        accentSoft = Color(0xFF122C29),
        roseChipText = Color(0xFF6BF0DD),
        accentFill = Color(0xFF1AA391),
        onAccentFill = Color.White,
    )
    AppThemeId.SKY_BLUE -> paletteFor(AppThemeId.PURE_WHITE_CARD).copy(
        id = themeId,
        accent = Color(0xFF38A5EB),
        accentSecondary = Color(0xFF82D1FA),
        accentSoft = Color(0xFFE8F5FE),
        roseChipText = Color(0xFF1B72B0),
        accentFill = Color(0xFF3DA8EC),
    )
    AppThemeId.SKY_BLUE_DARK -> paletteFor(AppThemeId.PURE_BLACK).copy(
        id = themeId,
        accent = Color(0xFF68C6FF),
        accentSecondary = Color(0xFF9EDBFF),
        accentSoft = Color(0xFF122638),
        roseChipText = Color(0xFF8FD5FF),
        accentFill = Color(0xFF2D95DC),
        onAccentFill = Color.White,
    )
    AppThemeId.DARK -> BiliPurePalette(
        id = themeId,
        isDark = true,
        bgCanvas = Color(0xFF090607),
        bgSurface = Color(0xFF171113),
        bgElevated = Color(0xFF23191D),
        glassSurface = Color(0xFF1A1316),
        glassBorder = Color(0xFF423137),
        accent = Color(0xFFE84C62),
        accentSecondary = Color(0xFFF47A8B),
        accentSoft = Color(0xFF3A151D),
        goldSoft = Color(0xFF332619),
        roseChipText = Color(0xFFFF9AA8),
        onAccent = Color.White,
        onAccentPill = Color.White,
        textPrimary = Color(0xFFF6F2F3),
        textSecondary = Color(0xFFC8BDC0),
        textMuted = Color(0xFF96878B),
        divider = Color(0xFF34262B),
        danger = Color(0xFFFF6B7A),
        success = Color(0xFF4ADE80),
        ambientTop = Color(0xFF140B0E),
        ambientBottom = Color(0xFF090607),
        accentFill = Color(0xFFC22B40),
        onAccentFill = Color.White,
    )
    AppThemeId.PURE_BLACK -> BiliPurePalette(
        id = themeId,
        isDark = true,
        bgCanvas = Color(0xFF000000),
        bgSurface = Color(0xFF121317),
        bgElevated = Color(0xFF1D1F26),
        glassSurface = Color(0xFF14161C),
        glassBorder = Color(0xFF383B47),
        accent = Color(0xFFFF5C93),
        accentSecondary = Color(0xFFFF85AF),
        accentSoft = Color(0xFF2D1420),
        goldSoft = Color(0xFF261E0F),
        roseChipText = Color(0xFFFF85AF),
        onAccent = Color.White,
        onAccentPill = Color.White,
        textPrimary = Color(0xFFF5F6F8),
        textSecondary = Color(0xFFB5BAC6),
        textMuted = Color(0xFF838998),
        divider = Color(0xFF2B2E38),
        danger = Color(0xFFFF6B7A),
        success = Color(0xFF4ADE80),
        ambientTop = Color(0xFF000000),
        ambientBottom = Color(0xFF000000),
        accentFill = Color(0xFFFF5C93),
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
    AppThemeId.COMIC_CARD -> BiliPurePalette(
        id = themeId,
        isDark = false,
        bgCanvas = Color(0xFFF2ECE1),
        bgSurface = Color(0xFFFAF7F0),
        bgElevated = Color(0xFFEDE6D8),
        glassSurface = Color(0xFFFAF7F0),
        glassBorder = Color(0xFF141414),
        accent = Color(0xFFD41E2B),
        accentSecondary = Color(0xFFEF414D),
        accentSoft = Color(0xFFF9E2E2),
        goldSoft = Color(0xFFF3E7C9),
        roseChipText = Color(0xFFB51521),
        onAccent = Color.White,
        onAccentPill = Color.White,
        textPrimary = Color(0xFF111111),
        textSecondary = Color(0xFF47433D),
        textMuted = Color(0xFF7A746A),
        divider = Color(0xFF1A1A1A),
        danger = Color(0xFFD41E2B),
        success = Color(0xFF168A4A),
        ambientTop = Color(0xFFF5EFE4),
        ambientBottom = Color(0xFFF2ECE1),
        accentFill = Color(0xFFD41E2B),
        onAccentFill = Color.White,
    )
    AppThemeId.COMIC_CARD_DARK -> BiliPurePalette(
        id = themeId,
        isDark = true,
        bgCanvas = Color(0xFF111010),
        bgSurface = Color(0xFF1C1A19),
        bgElevated = Color(0xFF282523),
        glassSurface = Color(0xFF1E1C1B),
        glassBorder = Color(0xFFEAE3D5),
        accent = Color(0xFFEB3340),
        accentSecondary = Color(0xFFFF6670),
        accentSoft = Color(0xFF3E1619),
        goldSoft = Color(0xFF332919),
        roseChipText = Color(0xFFFF8F96),
        onAccent = Color.White,
        onAccentPill = Color.White,
        textPrimary = Color(0xFFF5F0E6),
        textSecondary = Color(0xFFCBC3B6),
        textMuted = Color(0xFF948C80),
        divider = Color(0xFF453F3A),
        danger = Color(0xFFFF5A66),
        success = Color(0xFF4ADE80),
        ambientTop = Color(0xFF1A1414),
        ambientBottom = Color(0xFF111010),
        accentFill = Color(0xFFD41E2B),
        onAccentFill = Color.White,
    )
}

/**
 * Draws the signature KOMI STORE comic-paper grid + subtle top-right radial speedlines.
 * Completely zero-cost no-op when any non-Comic theme is active.
 */
fun Modifier.comicPaperBackground(palette: BiliPurePalette): Modifier {
    if (!palette.isComicCard) return this
    val gridColor = if (palette.isDark) Color(0x14F5F0E6) else Color(0x14141414)
    val rayColor = if (palette.isDark) Color(0x16D41E2B) else Color(0x0D141414)
    return drawBehind {
        val cellPx = 26.dp.toPx()
        val lineW = 0.75.dp.toPx()
        var x = cellPx
        while (x < size.width) {
            drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = lineW)
            x += cellPx
        }
        var y = cellPx
        while (y < size.height) {
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = lineW)
            y += cellPx
        }
        // Subtle comic sunburst rays radiating from top-right corner
        val origin = Offset(size.width * 0.94f, -size.height * 0.02f)
        val rayLen = size.width * 0.65f
        val rayCount = 14
        for (i in 0 until rayCount) {
            val deg = 100.0 + (i * 80.0 / (rayCount - 1))
            val rad = Math.toRadians(deg)
            val end = Offset(
                x = origin.x + (cos(rad) * rayLen).toFloat(),
                y = origin.y + (sin(rad) * rayLen).toFloat(),
            )
            drawLine(rayColor, origin, end, strokeWidth = 1.dp.toPx())
        }
    }
}

/**
 * Draws a crisp solid Neo-Brutalist offset drop shadow behind a card or control in 「卡片风」.
 * Must be placed BEFORE `.clip(...)` so the hard shadow extends cleanly beyond the bottom-right edge.
 */
fun Modifier.comicHardShadow(
    palette: BiliPurePalette,
    offsetX: Dp = 4.dp,
    offsetY: Dp = 4.dp,
    cornerRadius: Dp = 3.dp,
    shadowColor: Color = palette.comicShadow,
): Modifier {
    if (!palette.isComicCard) return this
    return drawBehind {
        val ox = offsetX.toPx()
        val oy = offsetY.toPx()
        val cr = cornerRadius.toPx()
        drawRoundRect(
            color = shadowColor,
            topLeft = Offset(ox, oy),
            size = size,
            cornerRadius = CornerRadius(cr, cr),
        )
    }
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
    val accentSoft by animateColorAsState(target.accentSoft, animSpec, label = "accentSoft")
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
        accentSoft = accentSoft,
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
