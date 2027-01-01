package com.bilipure.music.core.live

import androidx.compose.ui.graphics.Color

/**
 * Centralized visual style definitions for cross-platform Followed Live Capsules.
 * Ensures every supported platform has unmistakable brand identity and accessible text contrast
 * in BOTH Dark Mode and Light Mode (e.g. Douyu yellow uses crisp dark text on bright gold).
 */
data class LivePlatformVisualStyle(
    val platform: LivePlatform,
    val shortBadge: String,
    val brandHex: Long,
    val brandColor: Color,
    val darkGradientStart: Color,
    val darkGradientEnd: Color,
    val darkBorder: Color,
    val darkAvatarRing: Color,
    val darkTextColor: Color,
    val darkWaveColor: Color,
    val lightGradientStart: Color,
    val lightGradientEnd: Color,
    val lightBorder: Color,
    val lightAvatarRing: Color,
    val lightTextColor: Color,
    val lightWaveColor: Color,
) {
    fun gradientColors(isDark: Boolean): List<Color> =
        if (isDark) listOf(darkGradientStart, darkGradientEnd) else listOf(lightGradientStart, lightGradientEnd)

    fun borderColor(isDark: Boolean): Color = if (isDark) darkBorder else lightBorder
    fun avatarRingColor(isDark: Boolean): Color = if (isDark) darkAvatarRing else lightAvatarRing
    fun textColor(isDark: Boolean): Color = if (isDark) darkTextColor else lightTextColor
    fun waveColor(isDark: Boolean): Color = if (isDark) darkWaveColor else lightWaveColor

    companion object {
        const val BILI_HEX = 0xFFFB7299L
        const val HUYA_HEX = 0xFFFF8A00L
        const val DOUYU_HEX = 0xFFFFC928L
        const val ACFUN_HEX = 0xFFFD4C5DL
        const val TWITCH_HEX = 0xFF9146FFL
        const val YOUTUBE_HEX = 0xFFFF0033L

        fun of(platform: LivePlatform): LivePlatformVisualStyle = when (platform) {
            LivePlatform.BILIBILI -> LivePlatformVisualStyle(
                platform = LivePlatform.BILIBILI,
                shortBadge = "B",
                brandHex = BILI_HEX,
                brandColor = Color(BILI_HEX),
                darkGradientStart = Color(0xCC5A1931),
                darkGradientEnd = Color(0xB832111F),
                darkBorder = Color(0x88FB7299),
                darkAvatarRing = Color(0xFFFB7299),
                darkTextColor = Color(0xFFFFF2F6),
                darkWaveColor = Color(0xFFFF92B2),
                lightGradientStart = Color(0xFFFDE4EC),
                lightGradientEnd = Color(0xFFFAD0DF),
                lightBorder = Color(0x88FB7299),
                lightAvatarRing = Color(0xFFFB7299),
                lightTextColor = Color(0xFF6B1433),
                lightWaveColor = Color(0xFFE04877),
            )

            LivePlatform.HUYA -> LivePlatformVisualStyle(
                platform = LivePlatform.HUYA,
                shortBadge = "虎",
                brandHex = HUYA_HEX,
                brandColor = Color(HUYA_HEX),
                darkGradientStart = Color(0xCC593008),
                darkGradientEnd = Color(0xB8331B07),
                darkBorder = Color(0x8CFF8A00),
                darkAvatarRing = Color(0xFFFF9C2A),
                darkTextColor = Color(0xFFFFF4E6),
                darkWaveColor = Color(0xFFFFAD42),
                lightGradientStart = Color(0xFFFFEED9),
                lightGradientEnd = Color(0xFFFFDFBA),
                lightBorder = Color(0x8CFF8A00),
                lightAvatarRing = Color(0xFFFF8A00),
                lightTextColor = Color(0xFF5A2B00),
                lightWaveColor = Color(0xFFD97200),
            )

            LivePlatform.DOUYU -> LivePlatformVisualStyle(
                platform = LivePlatform.DOUYU,
                shortBadge = "斗",
                brandHex = DOUYU_HEX,
                brandColor = Color(DOUYU_HEX),
                // Rich gold-amber gradient with crisp high-contrast text
                darkGradientStart = Color(0xE0E5B118),
                darkGradientEnd = Color(0xD6B8850C),
                darkBorder = Color(0xCCFFD75E),
                darkAvatarRing = Color(0xFFFFE27A),
                darkTextColor = Color(0xFF1F1602),
                darkWaveColor = Color(0xFF2B1E02),
                lightGradientStart = Color(0xFFFFF2C2),
                lightGradientEnd = Color(0xFFFFE38A),
                lightBorder = Color(0xB8E0A800),
                lightAvatarRing = Color(0xFFE5AB00),
                lightTextColor = Color(0xFF3A2800),
                lightWaveColor = Color(0xFF9C6D00),
            )

            LivePlatform.ACFUN -> LivePlatformVisualStyle(
                platform = LivePlatform.ACFUN,
                shortBadge = "A",
                brandHex = ACFUN_HEX,
                brandColor = Color(ACFUN_HEX),
                darkGradientStart = Color(0xCC5B141D),
                darkGradientEnd = Color(0xB8360D14),
                darkBorder = Color(0x8CFD4C5D),
                darkAvatarRing = Color(0xFFFD4C5D),
                darkTextColor = Color(0xFFFFF1F2),
                darkWaveColor = Color(0xFFFF7A87),
                lightGradientStart = Color(0xFFFFE4E7),
                lightGradientEnd = Color(0xFFFFCDD3),
                lightBorder = Color(0x8CFD4C5D),
                lightAvatarRing = Color(0xFFFD4C5D),
                lightTextColor = Color(0xFF69121B),
                lightWaveColor = Color(0xFFDE2E41),
            )

            LivePlatform.TWITCH -> LivePlatformVisualStyle(
                platform = LivePlatform.TWITCH,
                shortBadge = "T",
                brandHex = TWITCH_HEX,
                brandColor = Color(TWITCH_HEX),
                darkGradientStart = Color(0xCC3B1D6E),
                darkGradientEnd = Color(0xB8241145),
                darkBorder = Color(0x999146FF),
                darkAvatarRing = Color(0xFFA970FF),
                darkTextColor = Color(0xFFF5F0FF),
                darkWaveColor = Color(0xFFC096FF),
                lightGradientStart = Color(0xFFF0E6FF),
                lightGradientEnd = Color(0xFFE2D0FF),
                lightBorder = Color(0x8C9146FF),
                lightAvatarRing = Color(0xFF9146FF),
                lightTextColor = Color(0xFF391473),
                lightWaveColor = Color(0xFF772CE8),
            )

            LivePlatform.YOUTUBE -> LivePlatformVisualStyle(
                platform = LivePlatform.YOUTUBE,
                shortBadge = "Y",
                brandHex = YOUTUBE_HEX,
                brandColor = Color(YOUTUBE_HEX),
                darkGradientStart = Color(0xCC5E0C18),
                darkGradientEnd = Color(0xB8380811),
                darkBorder = Color(0x8CFF0033),
                darkAvatarRing = Color(0xFFFF2E55),
                darkTextColor = Color(0xFFFFF0F3),
                darkWaveColor = Color(0xFFFF6680),
                lightGradientStart = Color(0xFFFFE2E7),
                lightGradientEnd = Color(0xFFFFC7D1),
                lightBorder = Color(0x8CFF0033),
                lightAvatarRing = Color(0xFFFF0033),
                lightTextColor = Color(0xFF6E081B),
                lightWaveColor = Color(0xFFD6002A),
            )

            LivePlatform.DOUYIN -> LivePlatformVisualStyle(
                platform = LivePlatform.DOUYIN,
                shortBadge = "抖",
                brandHex = 0xFFFE2C55L,
                brandColor = Color(0xFFFE2C55),
                darkGradientStart = Color(0xCC4A1424),
                darkGradientEnd = Color(0xB8290C16),
                darkBorder = Color(0x80FE2C55),
                darkAvatarRing = Color(0xFFFE2C55),
                darkTextColor = Color(0xFFFFF0F3),
                darkWaveColor = Color(0xFFFF6B86),
                lightGradientStart = Color(0xFFFFE5EB),
                lightGradientEnd = Color(0xFFFFCED9),
                lightBorder = Color(0x80FE2C55),
                lightAvatarRing = Color(0xFFFE2C55),
                lightTextColor = Color(0xFF660F24),
                lightWaveColor = Color(0xFFE01F47),
            )
        }
    }
}
