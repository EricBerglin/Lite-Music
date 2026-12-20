package com.bilipure.music.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bilipure.music.R
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.Track
import com.bilipure.music.player.PlaybackUiState
import com.bilipure.music.ui.theme.BiliPureMotion
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.comicHardShadow
import com.bilipure.music.ui.theme.localizedLabel
import com.bilipure.music.ui.theme.pressableScale
import com.bilipure.music.ui.theme.tr
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class MainTab(val label: String, val icon: ImageVector) {
    HOME("首页", Icons.Rounded.Home),
    PLAYLIST("歌单", Icons.AutoMirrored.Rounded.QueueMusic),
    MINE("我的", Icons.Rounded.Person),
    SETTINGS("设置", Icons.Rounded.Settings),
}

/**
 * Apple Music / BiliMusic frosted glass container with subtle luminous hairline border.
 */
@Composable
fun FrostedCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    containerColor: Color? = null,
    borderColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val bg = containerColor ?: palette.glassSurface
    val border = borderColor ?: palette.glassBorder
    val effectiveShape = if (palette.isComicCard) RoundedCornerShape(3.dp) else shape
    val cardMod = when {
        palette.isComicCard -> modifier
            .comicHardShadow(palette, offsetX = 4.dp, offsetY = 4.dp, cornerRadius = 3.dp)
            .clip(effectiveShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        palette.isPureWhiteCard -> modifier
            .shadow(
                elevation = 8.dp,
                shape = effectiveShape,
                ambientColor = Color(0x14111216),
                spotColor = Color(0x12111216),
            )
            .clip(effectiveShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        else -> modifier
            .clip(effectiveShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    }

    Surface(
        modifier = cardMod,
        shape = effectiveShape,
        color = bg,
        border = when {
            palette.isComicCard -> BorderStroke(2.dp, palette.comicBorder)
            palette.isPureWhiteCard && borderColor == null -> null
            else -> BorderStroke(0.8.dp, border)
        },
    ) {
        content()
    }
}

@Composable
fun CoverArtwork(
    url: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
) {
    val palette = LocalBiliPurePalette.current
    val shape = if (palette.isComicCard) RoundedCornerShape(2.dp) else RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(palette.bgElevated, palette.accentSoft)
                )
            )
            .then(
                if (palette.isComicCard) Modifier.border(1.4.dp, palette.comicBorder, shape) else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (url.isBlank()) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = palette.accent.copy(alpha = 0.7f),
                modifier = Modifier.size(24.dp),
            )
        } else {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun AudioWaveIndicator(
    isPlaying: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "wave")
    val bar1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "b1",
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(540, easing = LinearEasing), RepeatMode.Reverse),
        label = "b2",
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(360, easing = LinearEasing), RepeatMode.Reverse),
        label = "b3",
    )

    Row(
        modifier = modifier.height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        val heights = if (isPlaying) listOf(bar1, bar2, bar3) else listOf(0.35f, 0.55f, 0.35f)
        heights.forEach { frac ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight(frac)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

@Composable
fun QualityBadge(
    label: String,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val isGoldBadge = label.equals("Hi-Res", ignoreCase = true) ||
        label.equals("Dolby", ignoreCase = true) ||
        label.contains("母带")
    val isRoseBadge = !isGoldBadge && (
        highlighted ||
            label.startsWith("AI ", ignoreCase = true) ||
            label.equals("HQ", ignoreCase = true) ||
            label.contains("HQ") ||
            label == "UP主" ||
            label.contains("会员")
        )

    val bg = when {
        palette.isPureWhiteCard && (isGoldBadge || isRoseBadge) -> palette.accentSoft
        isGoldBadge -> palette.goldSoft
        isRoseBadge -> palette.accentSoft
        else -> palette.bgElevated
    }
    val fg = when {
        palette.isPureWhiteCard && (isGoldBadge || isRoseBadge) -> palette.accent
        isGoldBadge -> if (palette.isDark) palette.accentSecondary else Color(0xFFB45309)
        isRoseBadge -> palette.roseChipText
        else -> palette.textSecondary
    }
    val border = when {
        palette.isPureWhiteCard -> Color.Transparent
        isGoldBadge -> fg.copy(alpha = 0.36f)
        isRoseBadge -> palette.accent.copy(alpha = 0.38f)
        else -> palette.divider
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(0.6.dp, border, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
fun TrackRow(
    track: Track,
    cleanTitleEnabled: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isCached: Boolean,
    rankNumber: Int? = null,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val displayTitle = track.effectiveTitle(cleanTitleEnabled)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isCurrent) palette.accentSoft.copy(alpha = 0.65f) else Color.Transparent)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
                if (rankNumber != null) {
            val rankColor = when (rankNumber) {
                1 -> palette.accent
                2 -> if (palette.isDark) palette.accent else palette.accentSecondary
                3 -> palette.accent.copy(alpha = 0.78f)
                else -> palette.textMuted
            }
            Text(
                text = rankNumber.toString().padStart(2, '0'),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (rankNumber <= 3) FontWeight.ExtraBold else FontWeight.SemiBold,
                ),
                color = rankColor,
                modifier = Modifier.width(28.dp),
            )
        }

        Box(modifier = Modifier.size(52.dp)) {
            CoverArtwork(
                url = track.coverUrl,
                cornerRadius = 11.dp,
                modifier = Modifier.fillMaxSize(),
            )
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    AudioWaveIndicator(isPlaying = isPlaying, color = Color.White)
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrent) palette.accent else palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (isCached) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "已离线缓存",
                        tint = palette.success,
                        modifier = Modifier.size(13.dp),
                    )
                }
                track.qualityTags.take(2).forEach { tag ->
                    QualityBadge(
                        label = tag,
                        highlighted = tag == "Hi-Res" || tag == "Dolby",
                    )
                }
                if (track.totalPages > 1) {
                    QualityBadge(label = "${track.totalPages}P")
                }
                val defaultArtist = tr("B站音乐", "Bilibili Music")
                Text(
                    text = buildString {
                        append(track.artist.ifBlank { defaultArtist })
                        if (track.durationSec > 0) {
                            append(" · ")
                            append(Formatters.formatDurationSec(track.durationSec))
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onMoreClick()
            },
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "更多操作",
                tint = palette.textMuted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun FloatingMiniPlayer(
    state: PlaybackUiState,
    positionFlow: StateFlow<Long>,
    cleanTitleEnabled: Boolean,
    coverAccent: Color,
    glassEffectEnabled: Boolean = true,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = state.currentTrack ?: return
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current

    val shape = RoundedCornerShape(22.dp)
    val baseBg = if (glassEffectEnabled) palette.glassSurface else palette.bgSurface
    val shadowTint = if (palette.isDark) palette.accent.copy(alpha = 0.22f) else coverAccent.copy(alpha = 0.22f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .pressableScale(0.985f)
            .shadow(16.dp, shape, ambientColor = shadowTint, spotColor = shadowTint)
            .clip(shape)
            .background(
                if (glassEffectEnabled) {
                    Brush.horizontalGradient(
                        listOf(
                            baseBg,
                            if (palette.isDark) palette.bgElevated.copy(alpha = 0.94f) else baseBg,
                        )
                    )
                } else {
                    Brush.horizontalGradient(listOf(baseBg, baseBg))
                }
            )
            .border(0.85.dp, palette.glassBorder, shape)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onOpenNowPlaying()
            },
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 11.dp, end = 6.dp, top = 9.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverArtwork(
                    url = track.coverUrl,
                    cornerRadius = 12.dp,
                    modifier = Modifier.size(44.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.effectiveTitle(cleanTitleEnabled),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(1.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (state.activeQualityLabel.isNotBlank()) {
                            Text(
                                text = state.activeQualityLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (palette.isDark) palette.roseChipText else palette.accent,
                            )
                            Text(
                                text = "·",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textMuted,
                            )
                        }
                        Text(
                            text = track.artist.ifBlank { tr("哔哩哔哩音频", "Bilibili Audio") },
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .pressableScale()
                        .clip(CircleShape)
                        .background(if (palette.isDark) palette.accentSoft else Color.Transparent)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTogglePlayPause()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.isBuffering) {
                        SpinningRefreshArrow(
                            spinning = true,
                            iconSize = 19.dp,
                            tint = palette.accent,
                        )
                    } else {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "播放/暂停",
                            tint = if (palette.isDark) palette.roseChipText else palette.textPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Spacer(Modifier.width(2.dp))
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkipNext()
                    },
                    modifier = Modifier.size(40.dp).pressableScale(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "下一首",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(25.dp),
                    )
                }
            }
            // Isolated hairline progress leaf: only this 2.5dp strip recomposes on ticks!
            MiniPlayerProgressLine(
                positionFlow = positionFlow,
                durationMs = state.durationMs,
            )
        }
    }
}

@Composable
private fun MiniPlayerProgressLine(
    positionFlow: StateFlow<Long>,
    durationMs: Long,
) {
    val palette = LocalBiliPurePalette.current
    val posMs by positionFlow.collectAsState()
    val progress = if (durationMs > 0L) (posMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.8.dp)
            .background(palette.divider),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress)
                .fillMaxHeight()
                .clip(RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp))
                .background(
                    Brush.horizontalGradient(listOf(palette.accent, palette.accentSecondary))
                ),
        )
    }
}

@Composable
fun FloatingBottomNav(
    selectedTab: MainTab,
    glassEffectEnabled: Boolean = true,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val tabs = MainTab.entries
    val selectedIdx = tabs.indexOf(selectedTab).coerceAtLeast(0)

    // Physical spring-gliding capsule matching BiliMusic's dockTravelSpring
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIdx.toFloat(),
        animationSpec = BiliPureMotion.dockTravelSpring(),
        label = "dockSlide",
    )

    if (palette.isDark) {
        // Stitch Major Obsidian Floating Dock:
        // 64dp velvety dark capsule with vibrant filled rose-pink active pill & vertical icon-above-label stack!
        val dockShape = RoundedCornerShape(32.dp)
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 18.dp,
                    shape = dockShape,
                    ambientColor = Color.Black.copy(alpha = 0.55f),
                    spotColor = palette.accent.copy(alpha = 0.18f),
                )
                .clip(dockShape)
                .background(if (glassEffectEnabled) palette.glassSurface else palette.bgSurface)
                .border(0.85.dp, palette.glassBorder, dockShape)
                .padding(horizontal = 6.dp, vertical = 5.dp),
        ) {
            val slotWidth = maxWidth / tabs.size

            // Vibrant rose-pink gliding active pill (100% GPU translationX)
            Box(
                modifier = Modifier
                    .width(slotWidth)
                    .height(54.dp)
                    .graphicsLayer {
                        translationX = animatedIndex * slotWidth.toPx()
                    }
                    .padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(27.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    palette.accentFill,
                                    palette.accentFill.copy(alpha = 0.90f),
                                )
                            )
                        ),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { tab ->
                    val selected = tab == selectedTab
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) palette.onAccentPill else palette.textSecondary,
                        animationSpec = tween(200),
                        label = "tabFgObsidian",
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.07f else 0.96f,
                        animationSpec = BiliPureMotion.pressSpring(),
                        label = "tabScaleObsidian",
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(27.dp))
                            .clickable(
                                interactionSource = null,
                                indication = null,
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectTab(tab)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.localizedLabel(),
                            tint = contentColor,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.localizedLabel(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                fontSize = 11.sp,
                                letterSpacing = 0.sp,
                            ),
                            color = contentColor,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    } else {
        // Lucent Light Mode: crisp horizontal frosted pill dock
        val dockShape = RoundedCornerShape(28.dp)
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .shadow(16.dp, dockShape, ambientColor = Color.Black.copy(alpha = 0.20f))
                .clip(dockShape)
                .background(if (glassEffectEnabled) palette.glassSurface else palette.bgSurface)
                .border(0.9.dp, palette.glassBorder, dockShape)
                .padding(horizontal = 6.dp, vertical = 6.dp),
        ) {
            val slotWidth = maxWidth / tabs.size

            Box(
                modifier = Modifier
                    .width(slotWidth)
                    .height(44.dp)
                    .graphicsLayer {
                        translationX = animatedIndex * slotWidth.toPx()
                    }
                    .padding(horizontal = 3.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(palette.accentSoft),
            )

            Row(
                modifier = Modifier.fillMaxWidth().height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { tab ->
                    val selected = tab == selectedTab
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) palette.accent else palette.textSecondary,
                        animationSpec = tween(200),
                        label = "tabFg",
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.06f else 0.96f,
                        animationSpec = BiliPureMotion.pressSpring(),
                        label = "tabScale",
                    )

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(
                                interactionSource = null,
                                indication = null,
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectTab(tab)
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.localizedLabel(),
                            tint = contentColor,
                            modifier = Modifier
                                .size(19.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = tab.localizedLabel(),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp,
                            ),
                            color = contentColor,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textMuted,
                )
            }
        }
        if (actionLabel != null && onActionClick != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = palette.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
fun DeepSeekAnimeBadge(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    cornerRadius: Dp = 12.dp,
) {
    val palette = LocalBiliPurePalette.current
    val shape = RoundedCornerShape(cornerRadius)
    Image(
        painter = painterResource(id = R.drawable.ic_deepseek_pink),
        contentDescription = "DeepSeek AI",
        colorFilter = if (palette.isDark || palette.isAccentVariant) ColorFilter.tint(palette.accentFill) else null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                if (palette.isDark) palette.bgElevated else Color.White
            )
            .border(0.7.dp, palette.glassBorder, shape),
    )
}

/**
 * Pure White Card Theme: Three-Part Minimalist Floating Bottom Dock
 * - Cool-tinted frosted surface (#F3F5FA) + crisp hairline border + deeper ambient shadow so buttons
 *   stay clearly lifted even when pure-white cards scroll directly beneath!
 * - Center Mini Player capsule is ALWAYS persistent (restores last-played song on cold launch).
 */
@Composable
fun WhiteCardFloatingDock(
    selectedTab: MainTab,
    playbackState: PlaybackUiState,
    cleanTitleEnabled: Boolean,
    onSelectHome: () -> Unit,
    onSelectMine: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onFallbackPlay: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val homeSelected = selectedTab == MainTab.HOME
    val mineSelected = selectedTab == MainTab.MINE
    val dockTintedBg = if (palette.isDark || palette.isComicCard) palette.glassSurface else Color(0xFFF3F5FA)
    val dockBorderColor = if (palette.isDark || palette.isComicCard) palette.glassBorder else Color(0x26111216)
    val navButtonShape = if (palette.isComicCard) RoundedCornerShape(3.dp) else CircleShape

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left: Home Button (Square comic box in Comic Card, circular otherwise)
        Box(
            modifier = Modifier
                .size(54.dp)
                .pressableScale()
                .then(
                    if (palette.isComicCard) {
                        Modifier.comicHardShadow(palette, offsetX = 3.dp, offsetY = 3.dp, cornerRadius = 3.dp)
                    } else {
                        Modifier.shadow(
                            elevation = 16.dp,
                            shape = navButtonShape,
                            ambientColor = if (homeSelected) palette.accent.copy(alpha = 0.44f) else Color(0x3D111216),
                            spotColor = if (homeSelected) palette.accent.copy(alpha = 0.42f) else Color(0x36111216),
                        )
                    }
                )
                .clip(navButtonShape)
                .background(if (homeSelected) palette.accentFill else dockTintedBg)
                .border(
                    width = if (palette.isComicCard) 2.dp else if (homeSelected) 0.dp else 1.dp,
                    color = if (palette.isComicCard) palette.comicBorder else if (homeSelected) Color.Transparent else dockBorderColor,
                    shape = navButtonShape,
                )
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectHome()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Home,
                contentDescription = tr("首页", "Home"),
                tint = if (homeSelected) palette.onAccentFill else palette.textPrimary,
                modifier = Modifier.size(23.dp),
            )
        }

        // Center: Persistent Floating Mini Player Capsule (always shown; displays last-played song on startup!)
        val track = playbackState.currentTrack
        if (track != null) {
            WhiteCardCompactMiniPlayerPill(
                track = track,
                cleanTitleEnabled = cleanTitleEnabled,
                onClick = onOpenNowPlaying,
                canSwipeTracks = playbackState.queue.size > 1,
                onSkipPrevious = onSkipPrevious,
                onSkipNext = onSkipNext,
                modifier = Modifier.padding(horizontal = 14.dp),
            )
        } else {
            val pillShape = RoundedCornerShape(28.dp)
            Row(
                modifier = Modifier
                    .padding(horizontal = 14.dp)
                    .height(54.dp)
                    .width(182.dp)
                    .pressableScale()
                    .shadow(
                        elevation = 16.dp,
                        shape = pillShape,
                        ambientColor = Color(0x3D111216),
                        spotColor = Color(0x36111216),
                    )
                    .clip(pillShape)
                    .background(dockTintedBg)
                    .border(1.dp, dockBorderColor, pillShape)
                    .clickable(onClick = onFallbackPlay)
                    .padding(start = 7.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(palette.bgSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_major_splash_logo),
                        colorFilter = if (palette.isDark || palette.isAccentVariant) ColorFilter.tint(palette.accent) else null,
                        contentDescription = "MikuMiku",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MikuMiku",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 16.sp,
                        ),
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = tr("点击播放音乐", "Tap to play"),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Normal,
                            lineHeight = 14.sp,
                        ),
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Right: Mine Button
        Box(
            modifier = Modifier
                .size(54.dp)
                .pressableScale()
                .then(
                    if (palette.isComicCard) {
                        Modifier.comicHardShadow(palette, offsetX = 3.dp, offsetY = 3.dp, cornerRadius = 3.dp)
                    } else {
                        Modifier.shadow(
                            elevation = 16.dp,
                            shape = navButtonShape,
                            ambientColor = if (mineSelected) palette.accent.copy(alpha = 0.44f) else Color(0x3D111216),
                            spotColor = if (mineSelected) palette.accent.copy(alpha = 0.42f) else Color(0x36111216),
                        )
                    }
                )
                .clip(navButtonShape)
                .background(if (mineSelected) palette.accentFill else dockTintedBg)
                .border(
                    width = if (palette.isComicCard) 2.dp else if (mineSelected) 0.dp else 1.dp,
                    color = if (palette.isComicCard) palette.comicBorder else if (mineSelected) Color.Transparent else dockBorderColor,
                    shape = navButtonShape,
                )
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectMine()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = tr("我的", "Mine"),
                tint = if (mineSelected) palette.onAccentFill else palette.textPrimary,
                modifier = Modifier.size(23.dp),
            )
        }
    }
}

/**
 * Sleek compact cool-tinted floating Mini Player pill (circular cover + title + artist, no extra play icon).
 * Distinctly lifted with cool #F3F5FA surface, subtle 1dp hairline border, and soft deeper shadow.
 */
@Composable
fun WhiteCardCompactMiniPlayerPill(
    track: Track,
    cleanTitleEnabled: Boolean,
    onClick: () -> Unit,
    canSwipeTracks: Boolean,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val pillShape = if (palette.isComicCard) RoundedCornerShape(3.dp) else RoundedCornerShape(28.dp)
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val pillWidth = 182.dp
    val travel = with(LocalDensity.current) { pillWidth.toPx() }
    val nextLabel = tr("下一首", "Next track")
    val previousLabel = tr("上一首", "Previous track")
    val skipNext by rememberUpdatedState(onSkipNext)
    val skipPrevious by rememberUpdatedState(onSkipPrevious)
    val canSkip by rememberUpdatedState(canSwipeTracks)
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }

    fun settle(direction: Int) {
        settleJob?.cancel()
        settleJob = scope.launch {
            if (direction != 0 && canSkip) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                animate(offset, direction * travel, animationSpec = tween(130, easing = FastOutLinearInEasing)) { value, _ ->
                    offset = value
                }
                if (canSkip) {
                    if (direction < 0) skipNext() else skipPrevious()
                    offset = -direction * travel
                }
            }
            animate(offset, 0f, animationSpec = BiliPureMotion.pageSpring()) { value, _ ->
                offset = value
            }
        }
    }

    Box(
        modifier = modifier
            .height(54.dp)
            .width(pillWidth)
            .pressableScale()
            .then(
                if (palette.isComicCard) {
                    Modifier.comicHardShadow(palette, offsetX = 3.dp, offsetY = 3.dp, cornerRadius = 3.dp)
                } else {
                    Modifier.shadow(
                        elevation = 16.dp,
                        shape = pillShape,
                        ambientColor = Color(0x3D111216),
                        spotColor = Color(0x36111216),
                    )
                }
            )
            .clip(pillShape)
            .background(if (palette.isDark || palette.isComicCard) palette.glassSurface else Color(0xFFF3F5FA))
            .border(
                width = if (palette.isComicCard) 2.dp else 1.dp,
                color = if (palette.isComicCard) palette.comicBorder else if (palette.isDark) palette.glassBorder else Color(0x26111216),
                shape = pillShape,
            )
            .clickable(onClick = onClick)
            .then(
                if (canSwipeTracks) {
                    Modifier
                        .semantics {
                            customActions = listOf(
                                CustomAccessibilityAction(previousLabel) {
                                    settle(1)
                                    true
                                },
                                CustomAccessibilityAction(nextLabel) {
                                    settle(-1)
                                    true
                                },
                            )
                        }
                        .pointerInput(travel) {
                            var distance = 0f
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    settleJob?.cancel()
                                    distance = 0f
                                },
                                onDragCancel = { settle(0) },
                                onDragEnd = {
                                    val direction = when {
                                        distance <= -travel * 0.22f -> -1
                                        distance >= travel * 0.22f -> 1
                                        else -> 0
                                    }
                                    settle(direction)
                                },
                                onHorizontalDrag = { change, delta ->
                                    change.consume()
                                    distance += delta
                                    offset = (offset + delta).coerceIn(-travel, travel)
                                },
                            )
                        }
                } else {
                    Modifier
                },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = offset
                    alpha = 1f - (kotlin.math.abs(offset) / travel).coerceIn(0f, 1f) * 0.6f
                }
                .padding(start = 7.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CoverArtwork(
                url = track.coverUrl,
                cornerRadius = 20.dp,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.effectiveTitle(cleanTitleEnabled),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 16.sp,
                    ),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artist.ifBlank { tr("哔哩哔哩音频", "Bilibili Audio") },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Normal,
                        lineHeight = 14.sp,
                    ),
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Clean, artifact-free spinning refresh arrow icon.
 * Rotates ONLY the inner vector glyph (never any shadowed container), so zero diamond/rhombus edges ever appear.
 */
@Composable
fun SpinningRefreshArrow(
    spinning: Boolean = true,
    modifier: Modifier = Modifier,
    iconSize: Dp = 20.dp,
    tint: Color = LocalBiliPurePalette.current.accent,
    contentDescription: String? = null,
) {
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(spinning) {
        if (spinning) {
            while (isActive) {
                val start = rotation.value
                rotation.animateTo(
                    targetValue = start + 360f,
                    animationSpec = tween(durationMillis = 760, easing = LinearEasing),
                )
            }
        } else {
            val current = rotation.value
            val rem = current % 360f
            if (rem > 1f) {
                rotation.animateTo(
                    targetValue = current + (360f - rem),
                    animationSpec = tween(durationMillis = 220),
                )
            }
            rotation.snapTo(0f)
        }
    }
    Icon(
        imageVector = Icons.Rounded.Refresh,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier
            .size(iconSize)
            .graphicsLayer {
                rotationZ = rotation.value
            },
    )
}

/**
 * Signature Lite Music loading indicator: stationary crisp circular badge + smoothly rotating arrow inside.
 * Guarantees zero diamond/rhombus shadow artifacts at every rotation angle.
 */
@Composable
fun WhiteCardRefreshLoader(
    modifier: Modifier = Modifier,
    badgeSize: Dp = 36.dp,
    iconSize: Dp = 20.dp,
    tint: Color = LocalBiliPurePalette.current.accent,
) {
    val palette = LocalBiliPurePalette.current
    Box(
        modifier = modifier
            .size(badgeSize)
            .shadow(
                elevation = if (palette.isDark) 0.dp else 3.dp,
                shape = CircleShape,
                ambientColor = Color(0x14111216),
                spotColor = Color(0x0E111216),
            )
            .clip(CircleShape)
            .background(if (palette.isDark) palette.bgElevated else Color.White)
            .border(
                width = 0.6.dp,
                color = if (palette.isDark) palette.glassBorder else Color(0x10111216),
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        SpinningRefreshArrow(
            spinning = true,
            iconSize = iconSize,
            tint = tint,
        )
    }
}

/**
 * Legacy pulsing pink dots helper (kept for compatibility if needed).
 */
@Composable
fun ThreePinkDotsLoader(
    modifier: Modifier = Modifier,
    color: Color = LocalBiliPurePalette.current.accent,
) {
    val transition = rememberInfiniteTransition(label = "pinkDots")
    val s1 by transition.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(tween(520, delayMillis = 0), RepeatMode.Reverse),
        label = "d1",
    )
    val s2 by transition.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(tween(520, delayMillis = 160), RepeatMode.Reverse),
        label = "d2",
    )
    val s3 by transition.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(tween(520, delayMillis = 320), RepeatMode.Reverse),
        label = "d3",
    )
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(6.dp to s1, 8.dp to s2, 10.dp to s3).forEach { (baseSize, scale) ->
            Box(
                modifier = Modifier
                    .size(baseSize)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}
