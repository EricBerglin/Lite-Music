package com.bilipure.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.BuildConfig
import com.bilipure.music.core.live.LiveDanmakuConfig
import com.bilipure.music.core.live.LiveDanmakuConnectionState
import com.bilipure.music.core.live.LivePlayQuality
import com.bilipure.music.core.live.LiveStreamLine
import com.bilipure.music.core.live.huya.HuyaDanmakuDiagnostics
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlin.math.roundToInt

/**
 * Live Quality Selector Bottom Sheet:
 * - Shows "自动" + ONLY the real authorized `accept_qn` qualities returned by Bilibili (never fabricates fake tiers).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveQualitySheet(
    qualities: List<LivePlayQuality>,
    activeQn: Int,
    isAutoQuality: Boolean,
    isLoggedIn: Boolean,
    onSelectAuto: () -> Unit,
    onSelectQuality: (LivePlayQuality) -> Unit,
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("选择清晰度", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            if (!isLoggedIn) {
                Text(
                    "当前为游客模式，仅展示平台允许游客观看的清晰度；登录 B 站账号可解锁原画等更高画质。",
                    fontSize = 11.5.sp,
                    color = palette.textMuted,
                )
            }
            LiveSelectRow(
                title = "自动",
                subtitle = "优先选择流畅且稳定的授权画质，卡顿时自动降级",
                selected = isAutoQuality,
                onClick = {
                    onSelectAuto()
                    onDismiss()
                },
            )
            qualities.forEach { q ->
                LiveSelectRow(
                    title = q.label,
                    subtitle = "qn=${q.qn}",
                    selected = !isAutoQuality && q.qn == activeQn,
                    onClick = {
                        onSelectQuality(q)
                        onDismiss()
                    },
                )
            }
        }
    }
}

/**
 * Live Stream Line Selector Bottom Sheet:
 * - Shows "自动选择" + all real stream lines returned by `getRoomPlayInfo` (HLS-fMP4 / HLS-TS / HTTP-FLV).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveLineSheet(
    lines: List<LiveStreamLine>,
    activeLineIndex: Int,
    isAutoLine: Boolean,
    onSelectAuto: () -> Unit,
    onSelectLine: (Int) -> Unit,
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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("选择播放线路", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            LiveSelectRow(
                title = "自动选择",
                subtitle = "优先近期稳定高速线路，断流时自动无缝故障切换",
                selected = isAutoLine,
                onClick = {
                    onSelectAuto()
                    onDismiss()
                },
            )
            lines.forEachIndexed { idx, line ->
                LiveSelectRow(
                    title = line.label,
                    subtitle = line.host,
                    selected = !isAutoLine && idx == activeLineIndex,
                    onClick = {
                        onSelectLine(idx)
                        onDismiss()
                    },
                )
            }
        }
    }
}

/**
 * Live Danmaku Settings Bottom Sheet (independent from VOD danmaku settings).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LiveDanmakuSettingsSheet(
    config: LiveDanmakuConfig,
    onUpdateConfig: (LiveDanmakuConfig) -> Unit,
    onDismiss: () -> Unit,
    connectionStateLabel: String? = null,
    onReconnectDanmaku: (() -> Unit)? = null,
    huyaDiagnostics: HuyaDanmakuDiagnostics? = null,
) {
    val palette = LocalBiliPurePalette.current
    var kwDraft by remember { mutableStateOf("") }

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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("直播弹幕设置", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                if (onReconnectDanmaku != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(palette.accentSoft)
                            .border(0.8.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(50))
                            .clickable { onReconnectDanmaku() }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "重新连接弹幕",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accent,
                        )
                    }
                }
            }
            if (!connectionStateLabel.isNullOrBlank()) {
                Text(
                    text = "当前状态：$connectionStateLabel（仅重连弹幕，不中断视频播放）",
                    fontSize = 11.5.sp,
                    color = palette.textMuted,
                )
            }
            if (BuildConfig.DEBUG && huyaDiagnostics != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.bgElevated)
                        .border(0.7.dp, palette.divider, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = "虎牙弹幕诊断（Debug）",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accent,
                    )
                    Text(
                        text = "阶段：${huyaDiagnostics.stage.labelZh} · 身份完整=${huyaDiagnostics.identityComplete} (${huyaDiagnostics.roomIdentityType}) · 订阅确认=${huyaDiagnostics.registerAckReceived}",
                        fontSize = 10.5.sp,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = "帧数：二进制=${huyaDiagnostics.binaryFramesReceived} / 聊天=${huyaDiagnostics.validChatCount} / 非聊天=${huyaDiagnostics.nonChatFrameCount} / 异常=${huyaDiagnostics.parseFailureCount + huyaDiagnostics.inflateFailureCount}",
                        fontSize = 10.5.sp,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = "分发：Flow=${huyaDiagnostics.sharedFlowEmitSuccessCount}(丢=${huyaDiagnostics.sharedFlowEmitDroppedCount}) · 聊天室=${huyaDiagnostics.chatRoomReceivedCount} · 画面=${huyaDiagnostics.overlayRenderedCount}/${huyaDiagnostics.overlayReceivedCount}",
                        fontSize = 10.5.sp,
                        color = palette.textSecondary,
                    )
                    if (huyaDiagnostics.lastFailureSummary.isNotBlank()) {
                        Text(
                            text = "最近异常：[${huyaDiagnostics.lastFailureStage}] ${huyaDiagnostics.lastFailureSummary}",
                            fontSize = 10.sp,
                            color = Color(0xFFF59E0B),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("显示画面弹幕", fontSize = 14.sp, color = palette.textPrimary)
                Switch(
                    checked = config.enabled,
                    onCheckedChange = { onUpdateConfig(config.copy(enabled = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("合并/过滤短期重复弹幕", fontSize = 14.sp, color = palette.textPrimary)
                Switch(
                    checked = config.dedupEnabled,
                    onCheckedChange = { onUpdateConfig(config.copy(dedupEnabled = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                )
            }

            DanmakuSliderItem(
                label = "字体大小",
                valueLabel = "${(config.fontScale * 100).roundToInt()}%",
                value = config.fontScale,
                valueRange = 0.65f..1.45f,
                onValueChange = { onUpdateConfig(config.copy(fontScale = it)) },
            )
            DanmakuSliderItem(
                label = "不透明度",
                valueLabel = "${(config.opacity * 100).roundToInt()}%",
                value = config.opacity,
                valueRange = 0.20f..1.0f,
                onValueChange = { onUpdateConfig(config.copy(opacity = it)) },
            )
            DanmakuSliderItem(
                label = "滚动速度",
                valueLabel = "${String.format("%.1f", config.speedMultiplier)}x",
                value = config.speedMultiplier,
                valueRange = 0.6f..1.8f,
                onValueChange = { onUpdateConfig(config.copy(speedMultiplier = it)) },
            )
            DanmakuSliderItem(
                label = "显示区域",
                valueLabel = "${(config.areaFraction * 100).roundToInt()}%",
                value = config.areaFraction,
                valueRange = 0.25f..1.0f,
                onValueChange = { onUpdateConfig(config.copy(areaFraction = it)) },
            )
            DanmakuSliderItem(
                label = "同屏弹幕密度上限",
                valueLabel = "${config.maxActiveCount} 条",
                value = config.maxActiveCount.toFloat(),
                valueRange = 12f..80f,
                onValueChange = { onUpdateConfig(config.copy(maxActiveCount = it.roundToInt())) },
            )

            HorizontalDivider(color = palette.divider, thickness = 0.7.dp)

            Text("屏蔽关键词", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.bgElevated)
                        .border(0.7.dp, palette.divider, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (kwDraft.isEmpty()) {
                        Text("输入需要屏蔽的弹幕关键词", fontSize = 12.sp, color = palette.textMuted)
                    }
                    BasicTextField(
                        value = kwDraft,
                        onValueChange = { kwDraft = it.take(20) },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 13.sp, color = palette.textPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                val kw = kwDraft.trim()
                                if (kw.isNotBlank()) {
                                    onUpdateConfig(config.copy(blockedKeywords = (config.blockedKeywords + kw).distinct()))
                                    kwDraft = ""
                                }
                            },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (kwDraft.isNotBlank()) palette.accentFill else palette.bgElevated)
                        .clickable(enabled = kwDraft.isNotBlank()) {
                            val kw = kwDraft.trim()
                            if (kw.isNotBlank()) {
                                onUpdateConfig(config.copy(blockedKeywords = (config.blockedKeywords + kw).distinct()))
                                kwDraft = ""
                            }
                        }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "添加",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (kwDraft.isNotBlank()) palette.onAccentFill else palette.textMuted,
                    )
                }
            }

            if (config.blockedKeywords.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    config.blockedKeywords.forEach { kw ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.bgElevated)
                                .border(0.7.dp, palette.divider, RoundedCornerShape(50))
                                .clickable {
                                    onUpdateConfig(config.copy(blockedKeywords = config.blockedKeywords - kw))
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(kw, fontSize = 11.5.sp, color = palette.textSecondary)
                            Icon(Icons.Rounded.Close, contentDescription = "移除", tint = palette.textMuted, modifier = Modifier.size(12.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveSelectRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) palette.accentSoft else palette.bgElevated)
            .border(
                width = if (selected) 1.dp else 0.7.dp,
                color = if (selected) palette.accent else palette.divider,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) palette.accent else palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = palette.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun DanmakuSliderItem(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, fontSize = 13.sp, color = palette.textPrimary)
            Text(valueLabel, fontSize = 12.sp, color = palette.accent, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = palette.accent,
                activeTrackColor = palette.accent,
                inactiveTrackColor = palette.divider,
            ),
        )
    }
}
