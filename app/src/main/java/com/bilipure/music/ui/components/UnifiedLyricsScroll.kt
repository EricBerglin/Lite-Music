package com.bilipure.music.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.lyrics.LyricLine
import com.bilipure.music.core.lyrics.LyricsDocument
import com.bilipure.music.core.lyrics.LyricsTimeline
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.abs

/**
 * Computes active lyric index via O(log N) binary search inside [derivedStateOf]
 * so lyric progress ticks only recompose consumers when the active line index actually changes.
 */
@Composable
fun rememberActiveLyricIndex(
    document: LyricsDocument?,
    positionFlow: StateFlow<Long>,
): State<Int> {
    val posState = positionFlow.collectAsState()
    return remember(document) {
        derivedStateOf {
            val doc = document ?: return@derivedStateOf -1
            LyricsTimeline.findActiveIndex(
                lines = doc.lines,
                isSynced = doc.isSynced,
                playbackPositionMs = posState.value,
                offsetMs = doc.effectiveOffsetMs,
                timeScale = doc.timeScale,
            )
        }
    }
}

/**
 * Tracks real finger drags on [listState] and pauses auto-follow until 3 seconds after release.
 */
@Composable
fun rememberLyricAutoScrollPaused(listState: LazyListState): Pair<Boolean, () -> Unit> {
    val isUserDragged by listState.interactionSource.collectIsDraggedAsState()
    var paused by remember(listState) { mutableStateOf(false) }

    LaunchedEffect(isUserDragged) {
        if (isUserDragged) {
            paused = true
        } else if (paused) {
            delay(3_000L)
            paused = false
        }
    }
    return paused to { paused = false }
}

/**
 * Unified centered auto-scroll effect shared by ALL player views:
 * - Centers the active lyric item at ~49% of the lyric viewport height using actual measured item size
 * - Cancels previous scroll animations automatically on rapid line changes
 * - Smooth 150ms–320ms tween (dynamically shortened when next lyric arrives quickly)
 * - Instant snap on large jumps (> 5 lines) or initial load / orientation restore
 * - Plain text lyrics (isSynced == false) NEVER auto-scroll.
 */
@Composable
fun UnifiedLyricCenterScrollEffect(
    listState: LazyListState,
    lines: List<LyricLine>,
    activeIndex: Int,
    isSynced: Boolean,
    viewportHeightPx: Int,
    pauseAutoScroll: Boolean,
    documentKey: String,
    headerItemCount: Int = 0,
    centerFraction: Float = 0.49f,
) {
    var lastScrolledIndex by remember(documentKey) { mutableIntStateOf(-999) }

    LaunchedEffect(activeIndex, pauseAutoScroll, viewportHeightPx, documentKey, isSynced) {
        if (pauseAutoScroll || !isSynced || lines.isEmpty() || viewportHeightPx <= 0) return@LaunchedEffect
        val targetLineIndex = activeIndex
        if (targetLineIndex !in lines.indices) {
            // Before first lyric starts: stay gently at top without highlighting line 0
            if (lastScrolledIndex == -999 && headerItemCount >= 0) {
                runCatching { listState.scrollToItem(0) }
                lastScrolledIndex = -1
            }
            return@LaunchedEffect
        }

        val listItemIndex = targetLineIndex + headerItemCount
        val isLargeJump = lastScrolledIndex == -999 || abs(targetLineIndex - lastScrolledIndex) > 5
        val animDurationMs = LyricsTimeline.recommendedScrollDurationMs(lines, targetLineIndex)
        lastScrolledIndex = targetLineIndex

        val layout = listState.layoutInfo
        val viewportHeight = (layout.viewportEndOffset - layout.viewportStartOffset).takeIf { it > 0 } ?: viewportHeightPx
        val targetCenterY = layout.viewportStartOffset + viewportHeight * centerFraction
        val visibleItem = layout.visibleItemsInfo.firstOrNull { it.index == listItemIndex }

        if (visibleItem != null && !isLargeJump) {
            val itemCenterY = visibleItem.offset + visibleItem.size / 2f
            val delta = itemCenterY - targetCenterY
            if (abs(delta) > 3f) {
                runCatching {
                    listState.animateScrollBy(
                        value = delta,
                        animationSpec = tween(durationMillis = animDurationMs, easing = FastOutSlowInEasing),
                    )
                }
            }
        } else {
            // Bring far-away target immediately near center, then fine-center with actual measured height
            val approxOffset = -(viewportHeight * (centerFraction - 0.08f)).toInt()
            runCatching {
                if (isLargeJump) {
                    listState.scrollToItem(listItemIndex, scrollOffset = approxOffset)
                } else {
                    listState.animateScrollToItem(listItemIndex, scrollOffset = approxOffset)
                }
            }
            val afterLayout = listState.layoutInfo
            val afterItem = afterLayout.visibleItemsInfo.firstOrNull { it.index == listItemIndex }
            if (afterItem != null) {
                val afterViewportH = (afterLayout.viewportEndOffset - afterLayout.viewportStartOffset).takeIf { it > 0 } ?: viewportHeightPx
                val afterTargetY = afterLayout.viewportStartOffset + afterViewportH * centerFraction
                val fineDelta = (afterItem.offset + afterItem.size / 2f) - afterTargetY
                if (abs(fineDelta) > 3f) {
                    runCatching {
                        if (isLargeJump) {
                            listState.animateScrollBy(
                                value = fineDelta,
                                animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
                            )
                        } else {
                            listState.animateScrollBy(
                                value = fineDelta,
                                animationSpec = tween(durationMillis = animDurationMs, easing = FastOutSlowInEasing),
                            )
                        }
                    }
                }
            }
        }
    }
}

fun formatLyricOffsetSeconds(offsetMs: Long): String {
    val sec = offsetMs / 1000.0
    val sign = if (offsetMs > 0L) "+" else ""
    return String.format(Locale.US, "%s%.1fs", sign, sec)
}

/**
 * Unified ±60s lyric timing calibration dialog supporting ±100ms, ±1s, reset, and restore auto-match.
 */
@Composable
fun LyricCalibrationDialog(
    document: LyricsDocument?,
    onDismiss: () -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onResetToAutoMatch: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val effectiveOffset = document?.effectiveOffsetMs ?: 0L
    val isManualSource = document?.isManualSelection == true

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgSurface,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = {
            Text(
                text = tr("歌词时间轴校准", "Lyric Timing Calibration"),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = formatLyricOffsetSeconds(effectiveOffset),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 28.sp,
                    ),
                    color = palette.accent,
                )
                Text(
                    text = tr(
                        "正值表示歌词提前显示，负值表示延后显示（范围 ±60 秒）\n提示：在歌词页长按任意一句可直接设为「当前唱到这一句」",
                        "Positive shifts lyrics earlier, negative delays them (±60s range)\nTip: Long-press any lyric line to snap it to the current playback time",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                    textAlign = TextAlign.Center,
                )

                // Quick ±1s & fine ±0.1s buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CalibrationStepButton("-1.0s", Modifier.weight(1f)) { onAdjustOffset(-1000L) }
                    CalibrationStepButton("-0.1s", Modifier.weight(1f)) { onAdjustOffset(-100L) }
                    CalibrationStepButton("+0.1s", Modifier.weight(1f)) { onAdjustOffset(100L) }
                    CalibrationStepButton("+1.0s", Modifier.weight(1f)) { onAdjustOffset(1000L) }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CalibrationStepButton(tr("恢复默认 0s", "Reset 0s"), Modifier.weight(1f)) {
                        onResetOffset()
                    }
                    if (isManualSource) {
                        CalibrationStepButton(tr("恢复自动匹配", "Auto Match"), Modifier.weight(1f)) {
                            onResetToAutoMatch()
                            onDismiss()
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("完成", "Done"), color = palette.accent, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
private fun CalibrationStepButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.bgElevated)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.textPrimary,
            maxLines = 1,
        )
    }
}
