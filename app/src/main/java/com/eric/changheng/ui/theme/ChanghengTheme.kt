package com.eric.changheng.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eric.changheng.model.AppSkin
import com.eric.changheng.model.AppTab
import com.eric.changheng.model.PlanSubTab
import com.eric.changheng.model.ThemeMode
import com.eric.changheng.model.TimerMode

@Immutable
data class ChanghengColors(
  val isDark: Boolean,
  val skin: AppSkin,
  val bg: Color,
  val surface: Color,
  val surface2: Color,
  val surface3: Color,
  val face1: Color,
  val face2: Color,
  val line: Color,
  val line2: Color,
  val fg: Color,
  val muted: Color,
  val faint: Color,
  val accent: Color,
  val accent2: Color,
  val accentSoft: Color,
  val focus: Color,
  val shortBreak: Color,
  val longBreak: Color,
  val water: Color,
  val waterSoft: Color,
  val sport: Color,
  val sportSoft: Color,
  val danger: Color,
  val glassBg: Color,
  val glassBorder: Color,
  val subNavActiveBg: Color,
  val subNavActiveFg: Color,
  val badgeRecBg: Color,
  val badgeRecFg: Color,
  val badgeSynthBg: Color,
  val badgeSynthFg: Color,
)

private val DefaultDark = ChanghengColors(
  isDark = true,
  skin = AppSkin.DEFAULT,
  bg = Color(0xFF141115),
  surface = Color(0xFF1D191F),
  surface2 = Color(0xFF27222A),
  surface3 = Color(0xFF322C35),
  face1 = Color(0xFF2A242C),
  face2 = Color(0xFF161317),
  line = Color(0x14FFECE2),
  line2 = Color(0x22FFECE2),
  fg = Color(0xFFF7F1EC),
  muted = Color(0xFFA89D9B),
  faint = Color(0xFF71676A),
  accent = Color(0xFFFF5E4D),
  accent2 = Color(0xFFFF9160),
  accentSoft = Color(0x2BFF5E4D),
  focus = Color(0xFFFF5E4D),
  shortBreak = Color(0xFF4FD1A0),
  longBreak = Color(0xFF7D9BFF),
  water = Color(0xFF5EC8F2),
  waterSoft = Color(0x245EC8F2),
  sport = Color(0xFF3DDC97),
  sportSoft = Color(0x263DDC97),
  danger = Color(0xFFFF6F63),
  glassBg = Color(0xEB201B23),
  glassBorder = Color(0x1EFFFFFF),
  subNavActiveBg = Color(0xFFF5EFE8),
  subNavActiveFg = Color(0xFF1A161B),
  badgeRecBg = Color(0x263DDC97),
  badgeRecFg = Color(0xFF7AE8B8),
  badgeSynthBg = Color(0x297D9BFF),
  badgeSynthFg = Color(0xFFB3C5FF),
)

private val DefaultLight = ChanghengColors(
  isDark = false,
  skin = AppSkin.DEFAULT,
  bg = Color(0xFFF4F0E8),
  surface = Color(0xFFFFFFFF),
  surface2 = Color(0xFFF1ECE4),
  surface3 = Color(0xFFE7E0D5),
  face1 = Color(0xFFFFFFFF),
  face2 = Color(0xFFF0E9DE),
  line = Color(0x17463028),
  line2 = Color(0x29463028),
  fg = Color(0xFF1F1A1D),
  muted = Color(0xFF6C6267),
  faint = Color(0xFF9B9095),
  accent = Color(0xFFFF5E4D),
  accent2 = Color(0xFFFF9160),
  accentSoft = Color(0x29FF5E4D),
  focus = Color(0xFFFF5E4D),
  shortBreak = Color(0xFF4FD1A0),
  longBreak = Color(0xFF7D9BFF),
  water = Color(0xFF4ABAE8),
  waterSoft = Color(0x245EC8F2),
  sport = Color(0xFF34C787),
  sportSoft = Color(0x243DB482),
  danger = Color(0xFFE5534B),
  glassBg = Color(0xEBFFFFFF),
  glassBorder = Color(0xC8FFFFFF),
  subNavActiveBg = Color(0xFF1F1A1D),
  subNavActiveFg = Color(0xFFFFFFFF),
  badgeRecBg = Color(0x2226A673),
  badgeRecFg = Color(0xFF1A7D56),
  badgeSynthBg = Color(0x205A78E6),
  badgeSynthFg = Color(0xFF3E5BC4),
)

private val TacDark = DefaultDark.copy(
  skin = AppSkin.TAC,
  bg = Color(0xFF101215),
  surface = Color(0xFF181B20),
  surface2 = Color(0xFF21262D),
  surface3 = Color(0xFF2C323B),
  face1 = Color(0xFF22272F),
  face2 = Color(0xFF121519),
  line = Color(0x1EFFFFFF),
  line2 = Color(0x30FFD21F),
  focus = Color(0xFFFFD21F),
  accent = Color(0xFFFFD21F),
  accent2 = Color(0xFFFFE570),
  accentSoft = Color(0x28FFD21F),
  subNavActiveBg = Color(0xFFFFD21F),
  subNavActiveFg = Color(0xFF111316),
)

private val TacLight = DefaultLight.copy(
  skin = AppSkin.TAC,
  bg = Color(0xFFF1F2F4),
  surface = Color(0xFFFFFFFF),
  surface2 = Color(0xFFE7EAEE),
  surface3 = Color(0xFFDADEE5),
  face1 = Color(0xFFFFFFFF),
  face2 = Color(0xFFEBECEF),
  line = Color(0x1E14171C),
  line2 = Color(0x3614171C),
  fg = Color(0xFF14171C),
  muted = Color(0xFF565E6B),
  faint = Color(0xFF838C9B),
  focus = Color(0xFFC89400),
  accent = Color(0xFFC89400),
  accent2 = Color(0xFFE3AA00),
  accentSoft = Color(0x24D49B00),
  subNavActiveBg = Color(0xFF14171C),
  subNavActiveFg = Color(0xFFFFD21F),
)

private val StarLight = DefaultLight.copy(
  skin = AppSkin.STAR,
  bg = Color(0xFFF1F6FD),
  surface = Color(0xFFFFFFFF),
  surface2 = Color(0xFFE6EFFB),
  surface3 = Color(0xFFD6E4F7),
  face1 = Color(0xFFFFFFFF),
  face2 = Color(0xFFEAF2FC),
  fg = Color(0xFF1C2D4A),
  muted = Color(0xFF5D7294),
  faint = Color(0xFF8CA0BE),
  focus = Color(0xFF3E6FB5),
  accent = Color(0xFF3E6FB5),
  accent2 = Color(0xFF7CA7E4),
  accentSoft = Color(0x223E6FB5),
  subNavActiveBg = Color(0xFF234070),
  subNavActiveFg = Color(0xFFFFFFFF),
)

private val StarDark = DefaultDark.copy(
  skin = AppSkin.STAR,
  bg = Color(0xFF0C1322),
  surface = Color(0xFF131D32),
  surface2 = Color(0xFF1B2945),
  surface3 = Color(0xFF243659),
  face1 = Color(0xFF1A2842),
  face2 = Color(0xFF0F182A),
  line = Color(0x249EC2FF),
  line2 = Color(0x389EC2FF),
  fg = Color(0xFFEAF1FF),
  muted = Color(0xFF93A8CE),
  faint = Color(0xFF63789E),
  focus = Color(0xFF669DF2),
  accent = Color(0xFF669DF2),
  accent2 = Color(0xFF99C2FF),
  accentSoft = Color(0x28669DF2),
  subNavActiveBg = Color(0xFF669DF2),
  subNavActiveFg = Color(0xFF0B1322),
)

// Google Stitch v2 Approved 5th Theme: Ink Jade (深墨玉 · 朱砂金) & Washi Paper Light (松烟宣纸)
private val JadeDark = ChanghengColors(
  isDark = true,
  skin = AppSkin.JADE,
  bg = Color(0xFF0B100F),
  surface = Color(0xFF121A18),
  surface2 = Color(0xFF192421),
  surface3 = Color(0xFF22322D),
  face1 = Color(0xFF17211E),
  face2 = Color(0xFF0E1413),
  line = Color(0xFF22322D),
  line2 = Color(0xFF2E423C),
  fg = Color(0xFFEDEAE2),
  muted = Color(0xFF859690),
  faint = Color(0xFF5A6B65),
  accent = Color(0xFF2E8B74),
  accent2 = Color(0xFF3AA187),
  accentSoft = Color(0x2E2E8B74),
  focus = Color(0xFF2E8B74),
  shortBreak = Color(0xFF529E88),
  longBreak = Color(0xFFD8A15D),
  water = Color(0xFF5EA8B8),
  waterSoft = Color(0x245EA8B8),
  sport = Color(0xFFD8A15D),
  sportSoft = Color(0x28D8A15D),
  danger = Color(0xFFD96B5C),
  glassBg = Color(0xEC111917),
  glassBorder = Color(0x33D8A15D),
  subNavActiveBg = Color(0xFF2E8B74),
  subNavActiveFg = Color(0xFFF5F2EB),
  badgeRecBg = Color(0x2BD8A15D),
  badgeRecFg = Color(0xFFE3B375),
  badgeSynthBg = Color(0x282E8B74),
  badgeSynthFg = Color(0xFF70C5AE),
)

private val JadeWashiLight = ChanghengColors(
  isDark = false,
  skin = AppSkin.JADE,
  bg = Color(0xFFF5F1E8),
  surface = Color(0xFFFCF9F2),
  surface2 = Color(0xFFEFE9DC),
  surface3 = Color(0xFFE4DCCB),
  face1 = Color(0xFFFEFCF8),
  face2 = Color(0xFFEDE6D7),
  line = Color(0xFFE3DAC8),
  line2 = Color(0xFFD2C6B0),
  fg = Color(0xFF1C2421),
  muted = Color(0xFF66726D),
  faint = Color(0xFF939C96),
  accent = Color(0xFF2A7B67),
  accent2 = Color(0xFF3B947E),
  accentSoft = Color(0x222A7B67),
  focus = Color(0xFF2A7B67),
  shortBreak = Color(0xFF4B917E),
  longBreak = Color(0xFFC88A3E),
  water = Color(0xFF3D8DA0),
  waterSoft = Color(0x223D8DA0),
  sport = Color(0xFFC88A3E),
  sportSoft = Color(0x24C88A3E),
  danger = Color(0xFFC95A4C),
  glassBg = Color(0xF0FAF6EE),
  glassBorder = Color(0xB8D8C8AE),
  subNavActiveBg = Color(0xFF2A7B67),
  subNavActiveFg = Color(0xFFFCF9F2),
  badgeRecBg = Color(0x24C88A3E),
  badgeRecFg = Color(0xFF9E6A26),
  badgeSynthBg = Color(0x202A7B67),
  badgeSynthFg = Color(0xFF1F6352),
)

val LocalChanghengColors = staticCompositionLocalOf { DefaultDark }

private val ChanghengTypography = Typography(
  displayLarge = TextStyle(fontSize = 54.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.2).sp),
  headlineMedium = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
  titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold),
  titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
  bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal),
  bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal),
  labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
  labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
)

/**
 * All 5 theme families support both Dark and Light modes seamlessly,
 * preserving the user's Dark/Light choice when switching visual styles.
 */
fun resolveIsDark(skin: AppSkin, themeMode: ThemeMode, systemDark: Boolean): Boolean = when (themeMode) {
  ThemeMode.DARK -> true
  ThemeMode.LIGHT -> false
  ThemeMode.SYSTEM -> systemDark
}

/**
 * Zero-overhead theme-specific surface craft:
 * - For Tactical (`TAC`), draws subtle corner bracket reticles via `drawBehind`.
 * - For all other skins, returns `this` directly with zero extra draw/layout cost.
 */
fun Modifier.skinCardCraft(): Modifier = composed {
  val c = LocalChanghengColors.current
  if (c.skin != AppSkin.TAC) return@composed this
  val bracketColor = c.accent.copy(alpha = if (c.isDark) 0.42f else 0.36f)
  this.drawBehind {
    val len = 10.dp.toPx()
    val inset = 6.dp.toPx()
    val sw = 1.4.dp.toPx()
    // Top-left & bottom-right minimal tactical reticle corners
    drawLine(bracketColor, Offset(inset, inset), Offset(inset + len, inset), sw)
    drawLine(bracketColor, Offset(inset, inset), Offset(inset, inset + len), sw)
    drawLine(bracketColor, Offset(size.width - inset - len, size.height - inset), Offset(size.width - inset, size.height - inset), sw)
    drawLine(bracketColor, Offset(size.width - inset, size.height - inset - len), Offset(size.width - inset, size.height - inset), sw)
  }
}

@Composable
fun ChanghengTheme(
  themeMode: ThemeMode,
  skin: AppSkin,
  timerMode: TimerMode,
  activeTab: AppTab = AppTab.NOW,
  planSubTab: PlanSubTab = PlanSubTab.TASKS,
  content: @Composable () -> Unit,
) {
  val isDark = resolveIsDark(skin, themeMode, isSystemInDarkTheme())
  val base = when (skin) {
    AppSkin.TAC -> if (isDark) TacDark else TacLight
    AppSkin.STAR -> if (isDark) StarDark else StarLight
    AppSkin.JADE -> if (isDark) JadeDark else JadeWashiLight
    AppSkin.TIDE -> (if (isDark) DefaultDark else DefaultLight).copy(
      skin = AppSkin.TIDE,
      focus = Color(0xFF3E6F9E),
    )
    AppSkin.DEFAULT -> if (isDark) DefaultDark else DefaultLight
  }

  val targetAccent = when {
    skin == AppSkin.TAC -> if (isDark) Color(0xFFFFD21F) else Color(0xFFC89400)
    skin == AppSkin.STAR -> if (isDark) Color(0xFF669DF2) else Color(0xFF3E6FB5)
    skin == AppSkin.JADE -> when {
      activeTab == AppTab.PLAN && planSubTab == PlanSubTab.TASKS -> if (isDark) Color(0xFFD8A15D) else Color(0xFFC88A3E)
      activeTab == AppTab.PLAN && planSubTab == PlanSubTab.ROUTINE -> if (isDark) Color(0xFFD8A15D) else Color(0xFFC88A3E)
      timerMode == TimerMode.LONG_BREAK -> if (isDark) Color(0xFFD8A15D) else Color(0xFFC88A3E)
      timerMode == TimerMode.SHORT_BREAK -> if (isDark) Color(0xFF529E88) else Color(0xFF4B917E)
      else -> if (isDark) Color(0xFF2E8B74) else Color(0xFF2A7B67)
    }
    activeTab == AppTab.PLAN && planSubTab == PlanSubTab.TASKS -> Color(0xFF3DDC97)
    activeTab == AppTab.PLAN && planSubTab == PlanSubTab.ROUTINE -> Color(0xFF7D9BFF)
    activeTab == AppTab.WELLNESS -> Color(0xFF3DDC97)
    skin == AppSkin.TIDE -> when (timerMode) {
      TimerMode.FOCUS -> Color(0xFF3E6F9E)
      TimerMode.SHORT_BREAK -> Color(0xFF3B8C7E)
      TimerMode.LONG_BREAK -> Color(0xFF66609C)
    }
    else -> when (timerMode) {
      TimerMode.FOCUS -> Color(0xFFFF5E4D)
      TimerMode.SHORT_BREAK -> Color(0xFF4FD1A0)
      TimerMode.LONG_BREAK -> Color(0xFF7D9BFF)
    }
  }
  val targetAccent2 = when {
    skin == AppSkin.TAC -> if (isDark) Color(0xFFFFE570) else Color(0xFFE3AA00)
    skin == AppSkin.STAR -> if (isDark) Color(0xFF99C2FF) else Color(0xFF7CA7E4)
    skin == AppSkin.JADE -> when {
      activeTab == AppTab.PLAN -> if (isDark) Color(0xFFE8BD82) else Color(0xFFDBA158)
      timerMode == TimerMode.LONG_BREAK -> if (isDark) Color(0xFFE8BD82) else Color(0xFFDBA158)
      else -> if (isDark) Color(0xFF3AA187) else Color(0xFF3B947E)
    }
    activeTab == AppTab.PLAN && planSubTab == PlanSubTab.TASKS -> Color(0xFF86EBBF)
    activeTab == AppTab.PLAN && planSubTab == PlanSubTab.ROUTINE -> Color(0xFFB0C3FF)
    activeTab == AppTab.WELLNESS -> Color(0xFF86EBBF)
    skin == AppSkin.TIDE -> when (timerMode) {
      TimerMode.FOCUS -> Color(0xFF7AA8D2)
      TimerMode.SHORT_BREAK -> Color(0xFF76C0B3)
      TimerMode.LONG_BREAK -> Color(0xFF9A93CF)
    }
    else -> when (timerMode) {
      TimerMode.FOCUS -> Color(0xFFFF9160)
      TimerMode.SHORT_BREAK -> Color(0xFF8FE6C2)
      TimerMode.LONG_BREAK -> Color(0xFFB0C3FF)
    }
  }

  // Apply tab/mode accent immediately without a 420ms root-tree recomposition cascade so bottom tab switches stay instant at 120fps
  val colors = base.copy(
    accent = targetAccent,
    accent2 = targetAccent2,
    accentSoft = targetAccent.copy(alpha = if (isDark) 0.17f else 0.14f),
  )

  val m3Scheme = if (isDark) {
    darkColorScheme(
      primary = colors.accent,
      onPrimary = if (skin == AppSkin.TAC) Color(0xFF121417) else Color.White,
      background = colors.bg,
      onBackground = colors.fg,
      surface = colors.surface,
      onSurface = colors.fg,
      surfaceVariant = colors.surface2,
      onSurfaceVariant = colors.muted,
      outline = colors.line2,
    )
  } else {
    lightColorScheme(
      primary = colors.accent,
      onPrimary = Color.White,
      background = colors.bg,
      onBackground = colors.fg,
      surface = colors.surface,
      onSurface = colors.fg,
      surfaceVariant = colors.surface2,
      onSurfaceVariant = colors.muted,
      outline = colors.line2,
    )
  }

  CompositionLocalProvider(LocalChanghengColors provides colors) {
    MaterialTheme(
      colorScheme = m3Scheme,
      typography = ChanghengTypography,
      content = content,
    )
  }
}
