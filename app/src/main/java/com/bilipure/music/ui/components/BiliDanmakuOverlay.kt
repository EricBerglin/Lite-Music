package com.bilipure.music.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.video.DanmakuProcessor
import com.bilipure.music.domain.model.BiliDanmakuItem
import com.bilipure.music.domain.model.DanmakuConfig
import com.bilipure.music.domain.model.VideoAspectMode
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

private class ActiveDanmakuSlot(
    val item: BiliDanmakuItem,
    val lane: Int,
    val spawnPosMs: Long,
    var textWidthPx: Float,
    var traverseDurationMs: Float,
    var lastFontScale: Float,
    var lastSpeedMultiplier: Float,
)

private class DanmakuRuntimeState {
    val activeRolling = ArrayList<ActiveDanmakuSlot>(48)
    val activeTop = ArrayList<ActiveDanmakuSlot>(12)
    val activeBottom = ArrayList<ActiveDanmakuSlot>(12)
    var nextCursor: Int = 0
    var lastVideoPosMs: Long = -1L

    fun reset(danmakus: List<BiliDanmakuItem>, videoPosMs: Long) {
        activeRolling.clear()
        activeTop.clear()
        activeBottom.clear()
        val seekStart = (videoPosMs - 400L).coerceAtLeast(0L)
        nextCursor = findFirstIndexAtOrAfter(danmakus, seekStart)
        lastVideoPosMs = videoPosMs
    }

    private fun findFirstIndexAtOrAfter(list: List<BiliDanmakuItem>, targetMs: Long): Int {
        var lo = 0
        var hi = list.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (list[mid].timeMs < targetMs) lo = mid + 1 else hi = mid
        }
        return lo
    }
}

/**
 * High-FPS native Canvas Bilibili Danmaku Renderer:
 * - Zero per-frame Paint allocations; crisp Bilibili dark stroke + authentic RGB color fill
 * - Synced directly to ExoPlayer video clock via [positionProvider] on every VSync frame
 * - Non-overlapping lane collision avoidance for rolling (mode 1..3), top (5), and bottom (4) danmaku
 * - Instant live reaction to area, font scale, opacity, and scroll speed adjustments
 */
@Composable
fun BiliDanmakuOverlay(
    danmakus: List<BiliDanmakuItem>,
    positionProvider: () -> Long,
    isPlaying: Boolean,
    config: DanmakuConfig,
    isLandscape: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!config.enabled) return

    val density = LocalDensity.current
    val processedDanmakus = remember(danmakus) { DanmakuProcessor.optimize(danmakus) }
    val runtime = remember(processedDanmakus) { DanmakuRuntimeState() }
    var frameTick by remember { mutableLongStateOf(0L) }

    val latestConfig by rememberUpdatedState(config)
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestPositionProvider by rememberUpdatedState(positionProvider)

    // Reusable native Paint objects (allocated once!)
    val fillPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val strokePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    // Trigger redraw on config/data/playstate changes & run smooth 60/120fps ticker while playing
    LaunchedEffect(processedDanmakus, isPlaying, config) {
        frameTick++
        if (!isPlaying) return@LaunchedEffect
        while (isActive) {
            withFrameNanos { nanos ->
                frameTick = nanos
            }
        }
    }

    val baseSp = if (isLandscape) 18.5f else 13.5f
    val topInsetPx = with(density) { (if (isLandscape) 10.dp else 6.dp).toPx() }
    val horizontalGapPx = with(density) { (if (isLandscape) 34.dp else 22.dp).toPx() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        // Read frameTick so Compose invalidates draw on every vsync frame
        val tick = frameTick
        if (tick < 0L) return@Canvas

        val canvasW = size.width
        val canvasH = size.height
        if (canvasW <= 2f || canvasH <= 2f || processedDanmakus.isEmpty()) return@Canvas

        val cfg = latestConfig
        val videoPosMs = latestPositionProvider().coerceAtLeast(0L)

        // Detect seek (jump backward or forward > 1200ms) -> cleanly reset active slots & cursor
        if (runtime.lastVideoPosMs < 0L || abs(videoPosMs - runtime.lastVideoPosMs) > 1_200L) {
            runtime.reset(processedDanmakus, videoPosMs)
        }
        runtime.lastVideoPosMs = videoPosMs

        val fontSizePx = with(density) { (baseSp * cfg.fontScale).sp.toPx() }.coerceIn(18f, 92f)
        fillPaint.textSize = fontSizePx
        strokePaint.textSize = fontSizePx
        strokePaint.strokeWidth = (fontSizePx * 0.13f).coerceIn(1.8f, 4.5f)

        val fm = fillPaint.fontMetrics
        val lineHeightPx = (fm.descent - fm.ascent) * 1.24f
        val baselineOffset = -fm.ascent
        val usableHeightPx = ((canvasH - topInsetPx * 2f) * cfg.areaFraction).coerceAtLeast(lineHeightPx)
        val laneCount = (usableHeightPx / lineHeightPx).toInt().coerceIn(1, 20)

        val baseTraverseMs = (if (isLandscape) 8_000f else 6_200f) / cfg.speedMultiplier.coerceIn(0.5f, 2.0f)
        val fixedDurationMs = (3_800f / sqrt(cfg.speedMultiplier.coerceIn(0.5f, 2.0f))).coerceIn(2_000f, 5_500f)

        // 1. Prune expired slots & refresh measurements if user adjusted fontScale or speedMultiplier live
        fun updateAndPrune(slots: MutableList<ActiveDanmakuSlot>, isFixed: Boolean) {
            val iter = slots.iterator()
            while (iter.hasNext()) {
                val slot = iter.next()
                if (slot.lastFontScale != cfg.fontScale || slot.lastSpeedMultiplier != cfg.speedMultiplier) {
                    val scaleRatio = if (slot.item.fontSizeSp <= 18) 0.86f else if (slot.item.fontSizeSp >= 30) 1.12f else 1.0f
                    fillPaint.textSize = fontSizePx * scaleRatio
                    slot.textWidthPx = fillPaint.measureText(slot.item.text)
                    slot.traverseDurationMs = if (isFixed) {
                        fixedDurationMs
                    } else {
                        (baseTraverseMs * (1f + (slot.textWidthPx / canvasW) * 0.25f)).coerceIn(2_400f, 16_000f)
                    }
                    slot.lastFontScale = cfg.fontScale
                    slot.lastSpeedMultiplier = cfg.speedMultiplier
                }
                val elapsed = (videoPosMs - slot.spawnPosMs).toFloat()
                if (elapsed < -200f || elapsed > slot.traverseDurationMs) {
                    iter.remove()
                }
            }
        }
        updateAndPrune(runtime.activeRolling, isFixed = false)
        updateAndPrune(runtime.activeTop, isFixed = true)
        updateAndPrune(runtime.activeBottom, isFixed = true)

        // 2. Spawn newly reached danmaku items up to current videoPosMs with adaptive active-slot density cap
        val maxRollingSlots = if (isLandscape) 64 else 38
        if (latestIsPlaying || runtime.activeRolling.isEmpty()) {
            var spawnedThisFrame = 0
            while (runtime.nextCursor < processedDanmakus.size && spawnedThisFrame < 12) {
                val item = processedDanmakus[runtime.nextCursor]
                if (item.timeMs > videoPosMs) break
                runtime.nextCursor++
                // Skip stale items older than 900ms or shed excess rolling burst when screen is already dense
                if (videoPosMs - item.timeMs > 900L) continue
                if (item.mode !in setOf(4, 5) && runtime.activeRolling.size >= maxRollingSlots) continue

                val scaleRatio = if (item.fontSizeSp <= 18) 0.86f else if (item.fontSizeSp >= 30) 1.12f else 1.0f
                fillPaint.textSize = fontSizePx * scaleRatio
                val textW = fillPaint.measureText(item.text)

                when (item.mode) {
                    5 -> {
                        // Top centered fixed danmaku
                        val occupied = runtime.activeTop.mapTo(HashSet()) { it.lane }
                        val freeLane = (0 until laneCount).firstOrNull { it !in occupied }
                        if (freeLane != null) {
                            runtime.activeTop.add(
                                ActiveDanmakuSlot(
                                    item = item,
                                    lane = freeLane,
                                    spawnPosMs = item.timeMs,
                                    textWidthPx = textW,
                                    traverseDurationMs = fixedDurationMs,
                                    lastFontScale = cfg.fontScale,
                                    lastSpeedMultiplier = cfg.speedMultiplier,
                                )
                            )
                            spawnedThisFrame++
                        }
                    }
                    4 -> {
                        // Bottom centered fixed danmaku (anchored from bottom of allowed area)
                        val occupied = runtime.activeBottom.mapTo(HashSet()) { it.lane }
                        val freeLane = (0 until laneCount).firstOrNull { it !in occupied }
                        if (freeLane != null) {
                            runtime.activeBottom.add(
                                ActiveDanmakuSlot(
                                    item = item,
                                    lane = freeLane,
                                    spawnPosMs = item.timeMs,
                                    textWidthPx = textW,
                                    traverseDurationMs = fixedDurationMs,
                                    lastFontScale = cfg.fontScale,
                                    lastSpeedMultiplier = cfg.speedMultiplier,
                                )
                            )
                            spawnedThisFrame++
                        }
                    }
                    else -> {
                        // Standard rolling danmaku (right -> left) with collision-free lane check
                        val durMs = (baseTraverseMs * (1f + (textW / canvasW) * 0.25f)).coerceIn(2_400f, 16_000f)
                        val newSpeedPxPerMs = (canvasW + textW) / durMs
                        var chosenLane = -1
                        for (lane in 0 until laneCount) {
                            val lastInLane = runtime.activeRolling.lastOrNull { it.lane == lane }
                            if (lastInLane == null) {
                                chosenLane = lane
                                break
                            }
                            val lastElapsed = (videoPosMs - lastInLane.spawnPosMs).toFloat().coerceAtLeast(0f)
                            val lastSpeed = (canvasW + lastInLane.textWidthPx) / lastInLane.traverseDurationMs
                            val lastRightEdge = canvasW - lastElapsed * lastSpeed + lastInLane.textWidthPx
                            // Condition 1: tail of previous danmaku already inside screen with clean gap
                            if (lastRightEdge + horizontalGapPx > canvasW) continue
                            // Condition 2: new danmaku won't catch up to previous danmaku before previous exits left
                            val remainingTimeOfLast = (lastInLane.traverseDurationMs - lastElapsed).coerceAtLeast(0f)
                            val newLeadAtLastExit = canvasW - newSpeedPxPerMs * remainingTimeOfLast
                            if (newLeadAtLastExit < horizontalGapPx) continue
                            chosenLane = lane
                            break
                        }
                        if (chosenLane >= 0) {
                            runtime.activeRolling.add(
                                ActiveDanmakuSlot(
                                    item = item,
                                    lane = chosenLane,
                                    spawnPosMs = item.timeMs,
                                    textWidthPx = textW,
                                    traverseDurationMs = durMs,
                                    lastFontScale = cfg.fontScale,
                                    lastSpeedMultiplier = cfg.speedMultiplier,
                                )
                            )
                            spawnedThisFrame++
                        }
                    }
                }
            }
        }

        // 3. Draw active danmaku slots within the configured display area
        val fillAlpha = (cfg.opacity.coerceIn(0.1f, 1.0f) * 255f).roundToInt()
        val strokeAlpha = (cfg.opacity.coerceIn(0.1f, 1.0f) * 0.85f * 255f).roundToInt()
        strokePaint.color = android.graphics.Color.argb(strokeAlpha, 0, 0, 0)

        drawIntoCanvas { canvas ->
            val nc = canvas.nativeCanvas

            fun drawSlot(slot: ActiveDanmakuSlot, x: Float, y: Float) {
                val scaleRatio = if (slot.item.fontSizeSp <= 18) 0.86f else if (slot.item.fontSizeSp >= 30) 1.12f else 1.0f
                val sizePx = fontSizePx * scaleRatio
                fillPaint.textSize = sizePx
                strokePaint.textSize = sizePx
                val rgb = slot.item.colorRgb
                val r = (rgb shr 16) and 0xFF
                val g = (rgb shr 8) and 0xFF
                val b = rgb and 0xFF
                fillPaint.color = android.graphics.Color.argb(fillAlpha, r, g, b)
                nc.drawText(slot.item.text, x, y, strokePaint)
                nc.drawText(slot.item.text, x, y, fillPaint)
            }

            // Rolling danmaku
            for (slot in runtime.activeRolling) {
                if (slot.lane >= laneCount) continue
                val elapsed = (videoPosMs - slot.spawnPosMs).toFloat().coerceAtLeast(0f)
                val progress = (elapsed / slot.traverseDurationMs).coerceIn(0f, 1f)
                val x = canvasW - progress * (canvasW + slot.textWidthPx)
                val y = topInsetPx + slot.lane * lineHeightPx + baselineOffset
                drawSlot(slot, x, y)
            }

            // Top centered danmaku
            for (slot in runtime.activeTop) {
                if (slot.lane >= laneCount) continue
                val x = (canvasW - slot.textWidthPx) * 0.5f
                val y = topInsetPx + slot.lane * lineHeightPx + baselineOffset
                drawSlot(slot, x, y)
            }

            // Bottom centered danmaku
            val bottomAnchor = (topInsetPx + usableHeightPx).coerceAtMost(canvasH - topInsetPx)
            for (slot in runtime.activeBottom) {
                if (slot.lane >= laneCount) continue
                val x = (canvasW - slot.textWidthPx) * 0.5f
                val y = bottomAnchor - (slot.lane + 1) * lineHeightPx + baselineOffset
                if (y >= topInsetPx) {
                    drawSlot(slot, x, y)
                }
            }
        }
    }
}

/**
 * Bilibili-Mobile-Style Danmaku Settings Panel content.
 * Used inside both Landscape translucent side-drawer and Portrait bottom sheet.
 */
@Composable
fun DanmakuSettingsContent(
    config: DanmakuConfig,
    danmakuCount: Int,
    darkOverlayStyle: Boolean,
    onUpdateConfig: (DanmakuConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val palette = LocalBiliPurePalette.current
    val biliPink = palette.brandAccent
    val primaryText = if (darkOverlayStyle) Color.White else palette.textPrimary
    val secondaryText = if (darkOverlayStyle) Color(0xFFB6BCC8) else palette.textSecondary
    val chipUnselectedBg = if (darkOverlayStyle) Color(0x26FFFFFF) else palette.softPillBg
    val chipSelectedBg = biliPink.copy(alpha = if (darkOverlayStyle) 0.24f else 0.14f)
    val trackInactive = if (darkOverlayStyle) Color(0x38FFFFFF) else Color(0xFFE5E7EB)

    val areaPresets = remember {
        listOf(
            0.25f to "1/4屏",
            0.50f to "半屏",
            0.75f to "3/4屏",
            1.00f to "全屏",
        )
    }

    val speedLabel = when {
        config.speedMultiplier <= 0.65f -> "慢速"
        config.speedMultiplier <= 0.88f -> "较慢"
        config.speedMultiplier <= 1.15f -> "适中"
        config.speedMultiplier <= 1.55f -> "较快"
        else -> "极速"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header row: Title + loaded count + Reset
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "弹幕设置",
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryText,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(chipUnselectedBg)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = if (danmakuCount > 0) "已加载 $danmakuCount 条" else "暂无弹幕",
                        fontSize = 10.5.sp,
                        color = secondaryText,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onUpdateConfig(DanmakuConfig(enabled = config.enabled))
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = "恢复默认",
                    tint = secondaryText,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "恢复默认",
                    fontSize = 11.5.sp,
                    color = secondaryText,
                )
            }
        }

        // 1. Danmaku On/Off Switch
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "弹幕显示",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = primaryText,
            )
            Switch(
                checked = config.enabled,
                onCheckedChange = { checked ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onUpdateConfig(config.copy(enabled = checked))
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = biliPink,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = trackInactive,
                    uncheckedBorderColor = Color.Transparent,
                ),
            )
        }

        // 2. Display Area (1/4屏 · 半屏 · 3/4屏 · 全屏)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("显示区域", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = primaryText)
                val areaDesc = areaPresets.minByOrNull { abs(it.first - config.areaFraction) }?.second ?: "半屏"
                Text(areaDesc, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = biliPink)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                areaPresets.forEach { (fraction, label) ->
                    val selected = abs(config.areaFraction - fraction) < 0.06f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) chipSelectedBg else chipUnselectedBg)
                            .border(
                                width = if (selected) 1.dp else 0.dp,
                                color = if (selected) biliPink else Color.Transparent,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdateConfig(config.copy(areaFraction = fraction))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) biliPink else primaryText,
                        )
                    }
                }
            }
        }

        // 3. Font Size (60% ~ 150%)
        DanmakuSliderRow(
            title = "字体大小",
            valueLabel = "${(config.fontScale * 100f).roundToInt()}%",
            value = config.fontScale,
            valueRange = 0.60f..1.50f,
            primaryText = primaryText,
            accentColor = biliPink,
            inactiveTrack = trackInactive,
            onValueChange = { v ->
                val snapped = (v * 20f).roundToInt() / 20f
                onUpdateConfig(config.copy(fontScale = snapped))
            },
        )

        // 4. Opacity (10% ~ 100%)
        DanmakuSliderRow(
            title = "不透明度",
            valueLabel = "${(config.opacity * 100f).roundToInt()}%",
            value = config.opacity,
            valueRange = 0.10f..1.00f,
            primaryText = primaryText,
            accentColor = biliPink,
            inactiveTrack = trackInactive,
            onValueChange = { v ->
                val snapped = (v * 20f).roundToInt() / 20f
                onUpdateConfig(config.copy(opacity = snapped))
            },
        )

        // 5. Scroll Speed (0.5x ~ 2.0x)
        DanmakuSliderRow(
            title = "滚动速度",
            valueLabel = "$speedLabel · ${"%.1f".format(config.speedMultiplier)}x",
            value = config.speedMultiplier,
            valueRange = 0.50f..2.00f,
            primaryText = primaryText,
            accentColor = biliPink,
            inactiveTrack = trackInactive,
            onValueChange = { v ->
                val snapped = (v * 10f).roundToInt() / 10f
                onUpdateConfig(config.copy(speedMultiplier = snapped))
            },
        )
    }
}

@Composable
private fun DanmakuSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    primaryText: Color,
    accentColor: Color,
    inactiveTrack: Color,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = primaryText)
            Text(valueLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = accentColor)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = inactiveTrack,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp),
        )
    }
}

/**
 * Video Aspect Ratio Selector content (used in both Landscape side panel & Portrait bottom sheet).
 */
@Composable
fun VideoAspectRatioContent(
    selectedMode: VideoAspectMode,
    detectedVideoWidth: Int,
    detectedVideoHeight: Int,
    darkOverlayStyle: Boolean,
    onSelectMode: (VideoAspectMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val palette = LocalBiliPurePalette.current
    val biliPink = palette.brandAccent
    val primaryText = if (darkOverlayStyle) Color.White else palette.textPrimary
    val secondaryText = if (darkOverlayStyle) Color(0xFFB6BCC8) else palette.textSecondary
    val selectedBg = biliPink.copy(alpha = if (darkOverlayStyle) 0.22f else 0.13f)
    val unselectedBg = if (darkOverlayStyle) Color(0x18FFFFFF) else palette.softPillBg

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "画面比例",
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                color = primaryText,
            )
            if (detectedVideoWidth > 0 && detectedVideoHeight > 0) {
                Text(
                    text = "${detectedVideoWidth}×${detectedVideoHeight}",
                    fontSize = 11.5.sp,
                    color = secondaryText,
                )
            }
        }

        Spacer(Modifier.height(2.dp))

        VideoAspectMode.entries.forEach { mode ->
            val picked = mode == selectedMode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (picked) selectedBg else unselectedBg)
                    .border(
                        width = if (picked) 1.dp else 0.dp,
                        color = if (picked) biliPink else Color.Transparent,
                        shape = RoundedCornerShape(12.dp),
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectMode(mode)
                    }
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (mode == VideoAspectMode.FIT) "${mode.label}（推荐）" else mode.label,
                        fontSize = 13.5.sp,
                        fontWeight = if (picked) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (picked) biliPink else primaryText,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = mode.description,
                        fontSize = 11.sp,
                        color = secondaryText,
                    )
                }
                if (picked) {
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = biliPink,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
