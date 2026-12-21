package com.bilipure.music.ui.screens.novel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.novel.NovelPageTurnMode
import com.bilipure.music.core.novel.NovelReaderConfig
import com.bilipure.music.core.novel.NovelReaderFontFamily
import com.bilipure.music.core.novel.NovelReaderThemePreset
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlin.math.roundToInt

/**
 * Full-featured Novel Reader Typography, Theme & Control Settings Sheet:
 * - 8 reading themes (including AMOLED Pure Black & Custom color pairs)
 * - Independent font family selector (prevents system calligraphy font breaking body layout)
 * - Font size, weight, letter spacing, line height, paragraph spacing, first-line indent, margins
 * - Brightness override, page-turn animation mode, volume-key flip, auto-flip speed
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NovelReaderSettingsSheet(
    config: NovelReaderConfig,
    onUpdate: (NovelReaderConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (palette.isDark) palette.bgSurface else Color.White,
        contentColor = palette.textPrimary,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("阅读排版与主题设置", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)

            // 1. Reading Theme Presets (8 built-in themes)
            Text("阅读主题", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(NovelReaderThemePreset.entries) { preset ->
                    val selected = config.themePreset == preset
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.clickable {
                            onUpdate(config.copy(themePreset = preset))
                        },
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(preset.bgHex))
                                .border(
                                    width = if (selected) 2.2.dp else 0.8.dp,
                                    color = if (selected) palette.accent else palette.glassBorder,
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Aa", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(preset.textHex))
                        }
                        Text(
                            text = preset.labelZh,
                            fontSize = 11.sp,
                            color = if (selected) palette.accent else palette.textMuted,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }

            if (config.themePreset == NovelReaderThemePreset.CUSTOM) {
                val customPairs = listOf(
                    "宣纸" to (0xFFF7F1E3L to 0xFF2B2620L),
                    "柔粉" to (0xFFFFF5F7L to 0xFF332329L),
                    "海蓝夜" to (0xFF0F172AL to 0xFFCBD5E1L),
                    "墨绿夜" to (0xFF0F1D17L to 0xFFC5D8CDL),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    customPairs.forEach { (name, pair) ->
                        Text(
                            text = name,
                            fontSize = 12.sp,
                            color = Color(pair.second),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(pair.first))
                                .border(0.8.dp, palette.glassBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    onUpdate(config.copy(customBgHex = pair.first, customTextHex = pair.second))
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // 2. Page Turn Mode
            Text("翻页方式", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NovelPageTurnMode.entries.forEach { mode ->
                    val sel = config.pageTurnMode == mode
                    SettingPill(label = mode.labelZh, selected = sel) {
                        onUpdate(config.copy(pageTurnMode = mode))
                    }
                }
            }

            // 3. Independent Reader Font Family (protects typography from system calligraphy font)
            Text("正文字体（独立于系统字体）", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NovelReaderFontFamily.entries.forEach { font ->
                    SettingPill(label = font.labelZh, selected = config.fontFamily == font) {
                        onUpdate(config.copy(fontFamily = font))
                    }
                }
            }

            // 4. Font Weight
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("字重", fontSize = 13.sp, color = palette.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(300 to "细", 400 to "常规", 500 to "中等", 600 to "加粗").forEach { (w, label) ->
                        SettingPill(label = label, selected = config.fontWeightLevel == w) {
                            onUpdate(config.copy(fontWeightLevel = w))
                        }
                    }
                }
            }

            // 5. Sliders: Font size, Line spacing, Paragraph spacing, Letter spacing, Margins, Indent, Brightness
            ReaderSliderRow(
                label = "字号",
                valueLabel = "${config.fontSizeSp.roundToInt()} sp",
                value = config.fontSizeSp,
                range = 13f..32f,
                onChange = { onUpdate(config.copy(fontSizeSp = it.roundToInt().toFloat())) },
            )
            ReaderSliderRow(
                label = "行间距",
                valueLabel = String.format("%.2fx", config.lineHeightMultiplier),
                value = config.lineHeightMultiplier,
                range = 1.25f..2.30f,
                onChange = { onUpdate(config.copy(lineHeightMultiplier = it)) },
            )
            ReaderSliderRow(
                label = "段间距",
                valueLabel = "${config.paragraphSpacingDp.roundToInt()} dp",
                value = config.paragraphSpacingDp,
                range = 4f..28f,
                onChange = { onUpdate(config.copy(paragraphSpacingDp = it.roundToInt().toFloat())) },
            )
            ReaderSliderRow(
                label = "字间距",
                valueLabel = String.format("%.2f em", config.letterSpacingEm),
                value = config.letterSpacingEm,
                range = 0f..0.16f,
                onChange = { onUpdate(config.copy(letterSpacingEm = it)) },
            )
            ReaderSliderRow(
                label = "左右页边距",
                valueLabel = "${config.paddingHorizontalDp.roundToInt()} dp",
                value = config.paddingHorizontalDp,
                range = 10f..44f,
                onChange = { onUpdate(config.copy(paddingHorizontalDp = it.roundToInt().toFloat())) },
            )
            ReaderSliderRow(
                label = "首行缩进",
                valueLabel = "${config.firstLineIndentChars} 字",
                value = config.firstLineIndentChars.toFloat(),
                range = 0f..4f,
                onChange = { onUpdate(config.copy(firstLineIndentChars = it.roundToInt())) },
            )
            ReaderSliderRow(
                label = "阅读亮度",
                valueLabel = if (config.brightnessOverride < 0f) "跟随系统" else "${(config.brightnessOverride * 100).roundToInt()}%",
                value = if (config.brightnessOverride < 0f) 0f else config.brightnessOverride,
                range = 0f..1f,
                onChange = { v -> onUpdate(config.copy(brightnessOverride = if (v <= 0.02f) -1f else v)) },
            )

            // 6. Toggles: Volume Key Flip & Keep Screen On
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("音量键翻页", fontSize = 14.sp, color = palette.textPrimary)
                Switch(
                    checked = config.volumeKeyFlip,
                    onCheckedChange = { onUpdate(config.copy(volumeKeyFlip = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("自动翻页间隔", fontSize = 13.5.sp, color = palette.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(8, 12, 18, 25).forEach { sec ->
                        SettingPill(label = "${sec}秒", selected = config.autoFlipIntervalSec == sec) {
                            onUpdate(config.copy(autoFlipIntervalSec = sec))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun SettingPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Text(
        text = label,
        fontSize = 12.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        color = if (selected) palette.onAccent else palette.textSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) palette.accent else palette.softPillBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    )
}

@Composable
private fun ReaderSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, fontSize = 13.sp, color = palette.textSecondary)
            Text(valueLabel, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = palette.accent)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = palette.accent,
                activeTrackColor = palette.accent,
                inactiveTrackColor = palette.softPillBg,
            ),
        )
    }
}
