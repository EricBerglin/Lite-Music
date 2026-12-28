package com.bilipure.music.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.media.AudioManager
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.abs
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.platform.LocalDensity
import com.bilipure.music.core.lyrics.LyricSourceOption
import com.bilipure.music.core.lyrics.LyricsDocument
import com.bilipure.music.core.lyrics.LyricsTimeline
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.AudioQuality
import com.bilipure.music.domain.model.PlayMode
import com.bilipure.music.domain.model.PlayerStyle
import com.bilipure.music.domain.model.Track
import com.bilipure.music.player.PlaybackUiState
import com.bilipure.music.ui.components.AudioWaveIndicator
import com.bilipure.music.ui.components.BiliLikeBurstIcon
import com.bilipure.music.ui.components.CoverArtwork
import com.bilipure.music.ui.components.LyricCalibrationDialog
import com.bilipure.music.ui.components.SpinningRefreshArrow
import com.bilipure.music.ui.components.UnifiedLyricCenterScrollEffect
import com.bilipure.music.ui.components.formatLyricOffsetSeconds
import com.bilipure.music.ui.components.rememberActiveLyricIndex
import com.bilipure.music.ui.components.rememberLyricAutoScrollPaused
import com.bilipure.music.ui.theme.BiliPureMotion
import com.bilipure.music.ui.theme.DynamicCoverColors
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.paletteFor
import com.bilipure.music.ui.theme.LocalPlayerHapticConfig
import com.bilipure.music.ui.theme.localizedDesc
import com.bilipure.music.ui.theme.localizedLabel
import com.bilipure.music.ui.theme.pressableScale
import com.bilipure.music.ui.theme.rememberSeekHapticTracker
import com.bilipure.music.ui.theme.rememberVolumeHapticTracker
import com.bilipure.music.ui.theme.tr
import kotlinx.coroutines.flow.StateFlow

/**
 * Full-screen Apple Music / BiliMusic tactile player with:
 * - Animated cover-color fluid ambient backdrop
 * - Spring-scaled cover artwork <-> immersive synced bilingual lyrics
 * - Signature centered quality badge under sleek progress bar
 * - Dedicated system volume slider
 * - Bottom EQ / Sleep Timer / Offline / Lyrics dock & Queue sheet
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    state: PlaybackUiState,
    positionFlow: StateFlow<Long>,
    playerStyle: PlayerStyle,
    sakuraEnabled: Boolean = true,
    preferredQuality: AudioQuality,
    cleanTitleEnabled: Boolean,
    coverColors: DynamicCoverColors,
    isFavorite: Boolean,
    isCached: Boolean,
    downloadProgress: Float?,
    sheetDragModifier: Modifier = Modifier,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onCyclePlayMode: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenMore: (Track) -> Unit,
    onOpenArtist: (Long) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenComments: (Track) -> Unit,
    onSelectQuality: (AudioQuality) -> Unit,
    onDownloadOrDelete: (Track) -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onRefreshLyrics: () -> Unit,
    onSearchManualLyrics: (String) -> Unit,
    onSelectLyricSource: (LyricSourceOption) -> Unit,
    onAdjustLyricOffset: (Long) -> Unit,
    onResetLyricOffset: () -> Unit = {},
    onCalibrateLyricToLine: (Int) -> Unit = {},
    onResetLyricsToAutoMatch: () -> Unit = {},
    onToggleLyricTranslation: () -> Unit,
    onAiRecognizeLyrics: () -> Unit,
) {
    val track = state.currentTrack ?: return
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    var showLyrics by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showLyricSourceSheet by remember { mutableStateOf(false) }
    var showManualLyricSearch by remember { mutableStateOf(false) }
    var showLyricCalibrationDialog by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVol = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volumeLevel by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol)
    }

    val isLightPlayer = playerStyle == PlayerStyle.WHITE_VINYL && !palette.isDark
    val playerAccent = if (palette.isDark || isLightPlayer) palette.accent else lerp(palette.accent, Color.White, 0.40f)

    val backdrop = remember(palette.id) { paletteFor(palette.id) }
    val deepCoverTop = remember(coverColors.primary, playerStyle, backdrop) {
        when (playerStyle) {
            PlayerStyle.PURE_WHITE_CARD -> backdrop.bgCanvas
            PlayerStyle.WHITE_VINYL -> if (palette.isDark || palette.isComicCard) backdrop.ambientTop else Color(0xFFF5F6F8)
            PlayerStyle.VINYL_DISC -> if (palette.isPureBlack) {
                Color(0xFF000000)
            } else if (palette.isDark) {
                lerp(coverColors.primary, if (backdrop.isAccentVariant) lerp(backdrop.bgCanvas, backdrop.accentFill, 0.27f) else Color(0xFF161021), 0.84f)
            } else {
                lerp(coverColors.primary, Color(0xFF102A42), 0.65f)
            }
        }
    }
    val deepCoverMid = remember(coverColors.secondary, playerStyle, backdrop) {
        when (playerStyle) {
            PlayerStyle.PURE_WHITE_CARD -> backdrop.bgCanvas
            PlayerStyle.WHITE_VINYL -> if (palette.isDark || palette.isComicCard) backdrop.bgCanvas else Color(0xFFECEEF1)
            PlayerStyle.VINYL_DISC -> if (palette.isDark) {
                lerp(coverColors.secondary, backdrop.bgCanvas, 0.90f)
            } else {
                lerp(coverColors.secondary, Color(0xFF0C2236), 0.74f)
            }
        }
    }
    val deepCoverBottom = remember(coverColors.deepBase, playerStyle, backdrop) {
        when (playerStyle) {
            PlayerStyle.PURE_WHITE_CARD -> backdrop.bgCanvas
            PlayerStyle.WHITE_VINYL -> if (palette.isDark || palette.isComicCard) backdrop.bgCanvas else Color(0xFFE6E9ED)
            PlayerStyle.VINYL_DISC -> if (palette.isDark) backdrop.bgCanvas else lerp(coverColors.deepBase, Color(0xFF091928), 0.82f)
        }
    }

    val topGlow by animateColorAsState(
        targetValue = deepCoverTop,
        animationSpec = tween(700),
        label = "npTopGlow",
    )
    val midGlow by animateColorAsState(
        targetValue = deepCoverMid,
        animationSpec = tween(700),
        label = "npMidGlow",
    )
    val deepBase by animateColorAsState(
        targetValue = deepCoverBottom,
        animationSpec = tween(700),
        label = "npDeepBase",
    )

    val artScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.90f,
        animationSpec = BiliPureMotion.sheetSpring(),
        label = "artScale",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (playerStyle == PlayerStyle.PURE_WHITE_CARD) {
                    Brush.verticalGradient(listOf(if (palette.isDark) palette.bgCanvas else palette.bgSurface, if (palette.isDark) palette.bgCanvas else palette.bgSurface))
                } else {
                    Brush.verticalGradient(
                        0.0f to topGlow,
                        0.48f to midGlow,
                        1.0f to deepBase,
                    )
                }
            )
            .then(if (isLandscape) Modifier else Modifier.statusBarsPadding().navigationBarsPadding()),
    ) {
        if (isLandscape) {
            LandscapeNowPlayingContent(
                track = track,
                state = state,
                positionFlow = positionFlow,
                playerStyle = playerStyle,
                sakuraEnabled = sakuraEnabled,
                cleanTitleEnabled = cleanTitleEnabled,
                isFavorite = isFavorite,
                onCollapse = onCollapse,
                onTogglePlayPause = onTogglePlayPause,
                onSkipPrevious = onSkipPrevious,
                onSkipNext = onSkipNext,
                onSeekTo = onSeekTo,
                onToggleFavorite = onToggleFavorite,
                onOpenArtist = { onOpenArtist(track.artistMid) },
            )
        } else if (playerStyle == PlayerStyle.PURE_WHITE_CARD) {
            PureWhiteNowPlayingContent(
                track = track,
                state = state,
                positionFlow = positionFlow,
                cleanTitleEnabled = cleanTitleEnabled,
                isFavorite = isFavorite,
                showLyrics = showLyrics,
                volumeLevel = volumeLevel,
                sheetDragModifier = sheetDragModifier,
                onSetShowLyrics = { showLyrics = it },
                onCollapse = onCollapse,
                onTogglePlayPause = onTogglePlayPause,
                onSkipPrevious = onSkipPrevious,
                onSkipNext = onSkipNext,
                onSeekTo = onSeekTo,
                onCyclePlayMode = onCyclePlayMode,
                onToggleFavorite = onToggleFavorite,
                onVolumeChange = { frac ->
                    volumeLevel = frac
                    val targetVol = (frac * maxVol).toInt().coerceIn(0, maxVol)
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                },
                onOpenMore = { onOpenMore(track) },
                sakuraEnabled = sakuraEnabled,
                onOpenArtist = { onOpenArtist(track.artistMid) },
                onOpenQuality = { showQualitySheet = true },
                onOpenQueue = { showQueueSheet = true },
                onOpenEqualizer = onOpenEqualizer,
                onOpenComments = { onOpenComments(track) },
                onToggleLyricTranslation = onToggleLyricTranslation,
                onAiRecognizeLyrics = onAiRecognizeLyrics,
                onOpenManualLyricSearch = { showManualLyricSearch = true },
                onOpenLyricCalibration = { showLyricCalibrationDialog = true },
                onCalibrateLyricToLine = onCalibrateLyricToLine,
                onOpenLyricSources = { showLyricSourceSheet = true },
            )
        } else {
            // === STYLE 2 & 3: Classic Dark Vinyl & Pure-White Belt-Drive Vinyl Turntable ===
            val fgPrimary = if (isLightPlayer) Color(0xFF23262D) else Color.White
            val fgSecondary = if (isLightPlayer) Color(0xFF6B717C) else Color.White.copy(alpha = 0.70f)
            val fgMuted = if (isLightPlayer) Color(0xFF8A909B) else Color.White.copy(alpha = 0.68f)
            val pillBg = if (isLightPlayer) Color(0xFFDFE3E9) else Color.White.copy(alpha = 0.14f)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
                    .padding(top = 10.dp, bottom = 12.dp),
            ) {
                // Minimalist top bar: left chevron | centered source subtitle | right share icon
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(sheetDragModifier),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = onCollapse,
                        modifier = Modifier.size(40.dp).pressableScale(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "收起播放页",
                            tint = fgPrimary.copy(alpha = 0.88f),
                            modifier = Modifier.size(28.dp),
                        )
                    }

                    Text(
                        text = when {
                            state.isRoaming -> tr("漫游电台 · ${state.roamMode.localizedLabel()}", "Roam FM · ${state.roamMode.localizedLabel()}")
                            isFavorite -> tr("我喜欢的音乐", "Favorites")
                            else -> tr("正在播放", "Now Playing")
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        color = fgSecondary,
                        maxLines = 1,
                    )

                    IconButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val shareUrl = "https://www.bilibili.com/video/${track.bvid}"
                            cm.setPrimaryClip(ClipData.newPlainText("bili_music", "${track.effectiveTitle(cleanTitleEnabled)} $shareUrl"))
                            Toast.makeText(context, "已复制歌曲与 B 站链接", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(40.dp).pressableScale(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "分享链接",
                            tint = fgPrimary.copy(alpha = 0.84f),
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }

                // Centerpiece: Dark Vinyl OR Pure-White Belt-Drive Turntable <-> Lyrics
                AnimatedContent(
                    targetState = showLyrics,
                    transitionSpec = { fadeIn(tween(260, easing = BiliPureMotion.DetailEasing)) togetherWith fadeOut(tween(180)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    label = "vinylOrLyrics",
                ) { lyricsVisible ->
                    if (!lyricsVisible) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(sheetDragModifier),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                BeltTurntableView(
                                    coverUrl = track.coverUrl,
                                    isPlaying = state.isPlaying && !state.isBuffering,
                                    isWhiteVinyl = playerStyle == PlayerStyle.WHITE_VINYL,
                                    onTapDisc = { showLyrics = true },
                                )
                            }

                            // Song Title + Artist + Heart & Comment Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.effectiveTitle(cleanTitleEnabled),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 20.sp,
                                        ),
                                        color = fgPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(5.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = track.artist.ifBlank { "哔哩哔哩音乐" },
                                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                            color = fgSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (track.artistMid > 0L) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(pillBg)
                                                    .clickable {
                                                        onCollapse()
                                                        onOpenArtist(track.artistMid)
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                            ) {
                                                Text(
                                                    text = "UP主",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = fgSecondary,
                                                )
                                            }
                                        }
                                    }
                                    if (state.errorMessage != null) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = state.errorMessage,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFD9434E),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                Spacer(Modifier.width(8.dp))

                                IconButton(
                                    onClick = onToggleFavorite,
                                    modifier = Modifier.size(44.dp).pressableScale(),
                                ) {
                                    BiliLikeBurstIcon(
                                        liked = isFavorite,
                                        activeIcon = Icons.Rounded.Favorite,
                                        inactiveIcon = Icons.Rounded.FavoriteBorder,
                                        activeTint = if (palette.isDark) palette.accent else Color(0xFFE84855),
                                        inactiveTint = fgPrimary.copy(alpha = 0.82f),
                                        contentDescription = "喜欢",
                                        iconSize = 26.dp,
                                        itemKey = track.uniqueKey,
                                        tiltDegrees = -14f,
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenComments(track)
                                    },
                                    modifier = Modifier.size(44.dp).pressableScale(),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ChatBubbleOutline,
                                        contentDescription = "视频评论",
                                        tint = fgPrimary.copy(alpha = 0.82f),
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                        }
                    } else {
                        LyricsPanelWithPosition(
                            track = track,
                            cleanTitleEnabled = cleanTitleEnabled,
                            document = state.lyricsDocument,
                            positionFlow = positionFlow,
                            isLoading = state.isLyricsLoading,
                            isAiRecognizing = state.isAiRecognizingLyrics,
                            aiLyricHint = state.aiLyricHint,
                            showTranslation = state.showLyricTranslation,
                            isTranslating = state.isTranslatingLyrics,
                            hasCandidates = state.lyricCandidates.isNotEmpty(),
                            isLightSurface = isLightPlayer,
                            onSeekTo = onSeekTo,
                            onOpenSources = { showLyricSourceSheet = true },
                            onOpenManualSearch = { showManualLyricSearch = true },
                            onToggleTranslation = onToggleLyricTranslation,
                            onRefresh = onRefreshLyrics,
                            onAdjustOffset = onAdjustLyricOffset,
                            onOpenCalibration = { showLyricCalibrationDialog = true },
                            onCalibrateToLine = onCalibrateLyricToLine,
                            onAiRecognize = onAiRecognizeLyrics,
                            onBackToCover = { showLyrics = false },
                        )
                    }
                }

                // Minimalist Hairline Progress Bar + Centered Quality Label
                VinylProgressLeaf(
                    positionFlow = positionFlow,
                    durationMs = state.durationMs,
                    qualityLabel = state.activeQualityLabel.ifBlank { preferredQuality.shortLabel },
                    isLightSurface = isLightPlayer,
                    onSeekTo = onSeekTo,
                    onClickQuality = { showQualitySheet = true },
                )

                Spacer(Modifier.height(18.dp))

                // 5-Icon Transport Controls Row
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val isHeartbeat = state.playMode == PlayMode.HEARTBEAT
                    IconButton(
                        onClick = {
                            if (state.playMode.next() != PlayMode.HEARTBEAT) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onCyclePlayMode()
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isHeartbeat) playerAccent.copy(alpha = 0.16f) else Color.Transparent)
                            .pressableScale(),
                    ) {
                        if (isHeartbeat) {
                            HeartbeatModeIcon(
                                tint = playerAccent,
                                pulsing = state.isHeartbeatLoading,
                                modifier = Modifier.size(24.dp),
                            )
                        } else {
                            val modeIcon = when (state.playMode) {
                                PlayMode.SEQUENCE -> Icons.Rounded.Repeat
                                PlayMode.REPEAT_ONE -> Icons.Rounded.RepeatOne
                                PlayMode.SHUFFLE -> Icons.Rounded.Shuffle
                                PlayMode.HEARTBEAT -> Icons.Rounded.Favorite
                            }
                            Icon(modeIcon, contentDescription = state.playMode.label, tint = fgPrimary.copy(alpha = 0.78f), modifier = Modifier.size(24.dp))
                        }
                    }

                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkipPrevious()
                        },
                        modifier = Modifier.size(50.dp).pressableScale(),
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一首", tint = fgPrimary, modifier = Modifier.size(34.dp))
                    }

                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .pressableScale(0.88f)
                            .clickable(
                                interactionSource = null,
                                indication = null,
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onTogglePlayPause()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.isBuffering) {
                            SpinningRefreshArrow(spinning = true, iconSize = 30.dp, tint = if (palette.isAccentVariant) playerAccent else fgPrimary)
                        } else {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "播放/暂停",
                                tint = if (palette.isAccentVariant) playerAccent else fgPrimary,
                                modifier = Modifier.size(46.dp),
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkipNext()
                        },
                        modifier = Modifier.size(50.dp).pressableScale(),
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "下一首", tint = fgPrimary, modifier = Modifier.size(34.dp))
                    }

                    IconButton(
                        onClick = { showQueueSheet = true },
                        modifier = Modifier.pressableScale(),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "播放队列", tint = fgPrimary.copy(alpha = 0.78f), modifier = Modifier.size(25.dp))
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Bottom 4-icon Minimalist Bar: EQ | Lyrics | Audio Quality Wave | More
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onOpenEqualizer) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "均衡器 EQ",
                            tint = if (state.eqEnabled) palette.accent else fgMuted,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showLyrics = !showLyrics
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = "歌词",
                            tint = if (showLyrics) palette.accent else fgMuted,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showQualitySheet = true
                    }) {
                        AudioQualityWaveIcon(
                            color = if (preferredQuality != AudioQuality.AUTO) palette.accent else fgMuted,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    IconButton(onClick = { onOpenMore(track) }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = "更多",
                            tint = fgMuted,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }

    // Queue Bottom Sheet
    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(tr("播放队列 (${state.queue.size})", "Up Next (${state.queue.size})"), style = MaterialTheme.typography.titleLarge)
                        Text(state.playMode.localizedLabel(), style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    }
                    TextButton(onClick = {
                        onClearQueue()
                        showQueueSheet = false
                    }) {
                        Text(tr("清空队列", "Clear"), color = palette.danger)
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                    itemsIndexed(state.queue, key = { i, t -> "${i}_${t.uniqueKey}" }) { idx, qTrack ->
                        val isCur = idx == state.currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isCur) palette.accentSoft else Color.Transparent)
                                .clickable { onSelectQueueIndex(idx) }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isCur) {
                                AudioWaveIndicator(isPlaying = state.isPlaying, color = palette.accent)
                                Spacer(Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = qTrack.effectiveTitle(cleanTitleEnabled),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isCur) palette.accent else palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = qTrack.artist,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                )
                            }
                            IconButton(onClick = { onRemoveQueueIndex(idx) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "移除", tint = palette.textMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // Lyric Source Switcher Sheet
    if (showLyricSourceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLyricSourceSheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
                Text(tr("切换歌词源", "Lyric Sources"), style = MaterialTheme.typography.titleLarge)
                Text(tr("系统已自动匹配最佳歌词，也可手动切换", "Auto-matched best source — or pick manually"), style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                Spacer(Modifier.height(12.dp))
                if (state.lyricCandidates.isEmpty()) {
                    Text(tr("暂无更多候选，点击刷新重新检索", "No other sources available."), style = MaterialTheme.typography.bodyMedium, color = palette.textMuted, modifier = Modifier.padding(vertical = 16.dp))
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        itemsIndexed(state.lyricCandidates) { _, cand ->
                            val selected = cand.id == state.lyricsDocument?.sourceId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) palette.accentSoft else Color.Transparent)
                                    .clickable {
                                        onSelectLyricSource(cand)
                                        showLyricSourceSheet = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cand.title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, maxLines = 1)
                                    Text("${cand.provider.uppercase()} · ${cand.artist}", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary, maxLines = 1)
                                }
                                if (cand.durationSec > 0) {
                                    Text(Formatters.formatDurationSec(cand.durationSec), style = MaterialTheme.typography.labelMedium, color = palette.textMuted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQualitySheet) {
        ModalBottomSheet(
            onDismissRequest = { showQualitySheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("音质切换", "Audio Quality"), style = MaterialTheme.typography.titleLarge)
                    if (state.activeQualityLabel.isNotBlank()) {
                        Text(
                            text = tr("当前生效：${state.activeQualityLabel}", "Active: ${state.activeQualityLabel}"),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.accent,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                AudioQuality.entries.forEach { q ->
                    val selected = q == preferredQuality
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) palette.accentSoft else palette.bgElevated.copy(alpha = 0.55f))
                            .clickable {
                                onSelectQuality(q)
                                showQualitySheet = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = q.localizedLabel(),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) palette.accent else palette.textPrimary,
                            )
                            Text(
                                text = q.localizedDesc(),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                            )
                        }
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }

    if (showLyricCalibrationDialog) {
        LyricCalibrationDialog(
            document = state.lyricsDocument,
            onDismiss = { showLyricCalibrationDialog = false },
            onAdjustOffset = onAdjustLyricOffset,
            onResetOffset = onResetLyricOffset,
            onResetToAutoMatch = onResetLyricsToAutoMatch,
        )
    }

    if (showManualLyricSearch) {
        var keyword by remember(track.uniqueKey) { mutableStateOf(track.cleanTitle.ifBlank { track.title }) }
        AlertDialog(
            onDismissRequest = { showManualLyricSearch = false },
            containerColor = palette.bgSurface,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textPrimary,
            title = { Text("手动搜索歌词", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column {
                    Text(
                        text = "如果 B 站视频标题不规范，输入真实歌名（或 歌名 歌手）即可精准匹配：",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = { keyword = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (keyword.isNotBlank()) {
                            onSearchManualLyrics(keyword.trim())
                            showManualLyricSearch = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill),
                ) {
                    Text("匹配歌词")
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualLyricSearch = false }) {
                    Text("取消", color = palette.textSecondary)
                }
            },
        )
    }
}

@Composable
private fun AudioQualityWaveIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    // Clean continuous audio-wave curve matching the reference icon (without the "On" badge)
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val stroke = Stroke(
            width = 2.0f * sx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )

        // Left-to-center continuous wave crest & deep trough
        val leftWave = Path().apply {
            moveTo(2.4f * sx, 16.0f * sy)
            lineTo(3.8f * sx, 16.0f * sy)
            cubicTo(5.0f * sx, 16.0f * sy, 5.4f * sx, 15.0f * sy, 5.4f * sx, 13.8f * sy)
            lineTo(5.4f * sx, 10.6f * sy)
            cubicTo(5.4f * sx, 8.6f * sy, 8.6f * sx, 8.6f * sy, 8.6f * sx, 10.6f * sy)
            lineTo(8.6f * sx, 19.2f * sy)
            cubicTo(8.6f * sx, 21.4f * sy, 12.2f * sx, 21.4f * sy, 12.2f * sx, 19.2f * sy)
            lineTo(12.2f * sx, 5.4f * sy)
            cubicTo(12.2f * sx, 3.2f * sy, 8.8f * sx, 3.2f * sy, 8.8f * sx, 5.4f * sy)
            lineTo(8.8f * sx, 6.2f * sy)
        }
        drawPath(path = leftWave, color = color, style = stroke)

        // Right smooth U-curve wave exit
        val rightWave = Path().apply {
            moveTo(15.6f * sx, 8.2f * sy)
            lineTo(15.6f * sx, 16.4f * sy)
            cubicTo(15.6f * sx, 18.8f * sy, 19.0f * sx, 18.8f * sy, 19.0f * sx, 16.4f * sy)
            lineTo(19.0f * sx, 13.6f * sy)
            cubicTo(19.0f * sx, 11.8f * sy, 19.8f * sx, 11.2f * sy, 21.6f * sx, 11.2f * sy)
        }
        drawPath(path = rightWave, color = color, style = stroke)
    }
}

@Composable
private fun BeltTurntableView(
    coverUrl: String,
    isPlaying: Boolean,
    isWhiteVinyl: Boolean,
    onTapDisc: () -> Unit,
) {
    // 120fps GPU-composited continuous rotation (holds angle seamlessly on pause)
    var discRotation by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var lastFrameNs = 0L
        while (true) {
            withFrameNanos { frameNs ->
                if (lastFrameNs != 0L) {
                    val dt = ((frameNs - lastFrameNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    discRotation = (discRotation + dt * 18f) % 360f
                }
                lastFrameNs = frameNs
            }
        }
    }

    // Right-mounted straight counterweight tonearm: swings inward onto white platter when playing
    val armAngle by animateFloatAsState(
        targetValue = if (isPlaying) 0f else -14f,
        animationSpec = BiliPureMotion.sheetSpring(),
        label = "whiteArmAngle",
    )

    val pivotX = 0.65f
    val pivotY = 0.22f
    val grooveColor = if (isWhiteVinyl) Color(0xFFCFD5DF) else Color(0xFF555C69)
    val rimColor = if (isWhiteVinyl) Color(0xFFCBD1DB) else Color(0xFF444A55)

    Box(
        modifier = Modifier
            .widthIn(max = 336.dp)
            .fillMaxWidth()
            .height(340.dp),
        contentAlignment = Alignment.Center,
    ) {
        // 1. Upper-left Belt-Drive Pulley + Tangent Drive Belt Lines
        Canvas(modifier = Modifier.size(width = 336.dp, height = 310.dp)) {
            val discCenter = Offset(size.width * 0.49f, size.height * 0.54f)
            val discRadius = 128.dp.toPx()
            val pulleyCenter = Offset(size.width * 0.105f, size.height * 0.185f)
            val pulleyRadius = 18.dp.toPx()

            // Compute exact outer tangent belt lines between pulley and platter
            val dx = discCenter.x - pulleyCenter.x
            val dy = discCenter.y - pulleyCenter.y
            val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
            val baseAngle = kotlin.math.atan2(dy.toDouble(), dx.toDouble()).toFloat()
            val deltaR = (discRadius - pulleyRadius).coerceIn(-dist * 0.95f, dist * 0.95f)
            val offsetAngle = kotlin.math.acos((deltaR / dist).toDouble()).toFloat()

            for (sign in listOf(-1f, 1f)) {
                val theta = baseAngle + sign * (kotlin.math.PI.toFloat() - offsetAngle)
                val cosT = kotlin.math.cos(theta.toDouble()).toFloat()
                val sinT = kotlin.math.sin(theta.toDouble()).toFloat()
                val pStart = Offset(pulleyCenter.x + pulleyRadius * cosT, pulleyCenter.y + pulleyRadius * sinT)
                val pEnd = Offset(discCenter.x + discRadius * cosT, discCenter.y + discRadius * sinT)
                drawLine(
                    color = Color(0xFFBDC3CC),
                    start = pStart,
                    end = pEnd,
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // Soft shadow under motor pulley
            drawCircle(
                color = Color(0x22000000),
                radius = pulleyRadius + 2.dp.toPx(),
                center = Offset(pulleyCenter.x, pulleyCenter.y + 3.dp.toPx()),
            )
            // Outer matte ceramic white pulley housing
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to Color(0xFFFFFFFF),
                    0.75f to Color(0xFFECEFF3),
                    1.0f to Color(0xFFD5DAE2),
                    center = Offset(pulleyCenter.x - 4.dp.toPx(), pulleyCenter.y - 4.dp.toPx()),
                    radius = pulleyRadius * 1.4f,
                ),
                radius = pulleyRadius,
                center = pulleyCenter,
            )
            // Recessed inner ring
            drawCircle(
                color = Color(0xFFD5DAE2),
                radius = pulleyRadius * 0.62f,
                center = pulleyCenter,
                style = Stroke(width = 1.4.dp.toPx()),
            )
            // Crisp white central motor hub
            drawCircle(
                color = Color(0xFFFFFFFF),
                radius = pulleyRadius * 0.42f,
                center = pulleyCenter,
            )
        }

        // 2. Pure-White Ceramic Matte Vinyl Platter + Spinning Center Cover Art
        Box(
            modifier = Modifier
                .padding(top = 24.dp, end = 6.dp)
                .size(258.dp)
                .shadow(18.dp, CircleShape, ambientColor = Color(0x30000000), spotColor = Color(0x28000000))
                .clip(CircleShape)
                .pressableScale(0.97f)
                .clickable(
                    interactionSource = null,
                    indication = null,
                    onClick = onTapDisc,
                )
                .graphicsLayer { rotationZ = discRotation },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                val center = Offset(size.width / 2f, size.height / 2f)

                // Pure ceramic-white matte vinyl disc
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to if (isWhiteVinyl) Color.White else Color(0xFF2831),
                        0.72f to if (isWhiteVinyl) Color(0xFFF6F7F9) else Color(0xFF1920),
                        0.96f to if (isWhiteVinyl) Color(0xFFEDEEF2) else Color(0xFF1116),
                        1.0f to if (isWhiteVinyl) Color(0xFFDDE1E8) else Color(0xFF0A0E),
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )

                // Soft silky sheen highlight across the white vinyl
                drawCircle(
                    brush = Brush.linearGradient(
                        0.0f to Color.Transparent,
                        0.45f to Color.White.copy(alpha = if (isWhiteVinyl) 0.55f else 0.08f),
                        0.55f to Color.White.copy(alpha = if (isWhiteVinyl) 0.55f else 0.08f),
                        1.0f to Color.Transparent,
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height),
                    ),
                    radius = radius * 0.98f,
                    center = center,
                )

                // Delicate light-grey concentric grooves
                for (step in 1..13) {
                    val r = radius * (0.53f + step * 0.032f)
                    drawCircle(
                        color = grooveColor.copy(alpha = if (step % 3 == 0) 0.55f else 0.28f),
                        radius = r,
                        center = center,
                        style = Stroke(width = 0.75.dp.toPx()),
                    )
                }

                // Crisp rim hairline
                drawCircle(
                    color = rimColor,
                    radius = radius - 0.8.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )
            }

            // Center Circular Album Artwork (matching reference ~48% proportion)
            CoverArtwork(
                url = coverUrl,
                cornerRadius = 70.dp,
                modifier = Modifier
                    .size(124.dp)
                    .clip(CircleShape)
                    .border(2.dp, rimColor, CircleShape),
            )
        }

        // 3. Right-Mounted Straight Counterweight Tonearm with Terracotta-Orange Accent Collar!
        Canvas(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 6.dp, end = 14.dp)
                .size(width = 104.dp, height = 278.dp)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(pivotX, pivotY)
                    rotationZ = armAngle
                },
        ) {
            val pivot = Offset(size.width * pivotX, size.height * pivotY)
            fun shaftPoint(y: Float) = Offset(size.width * (pivotX - 0.43f * (y - pivotY)), size.height * y)
            val tailTop = shaftPoint(0.06f)
            val collarStart = shaftPoint(0.72f)
            val collarEnd = shaftPoint(0.775f)
            val shellTip = shaftPoint(0.855f)

            // Gimbal mounting shadow + matte white base
            drawCircle(
                color = Color(0x1E000000),
                radius = 18.dp.toPx(),
                center = Offset(pivot.x + 1.dp.toPx(), pivot.y + 4.dp.toPx()),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to Color(0xFFFFFFFF),
                    0.75f to Color(0xFFEDEFF3),
                    1.0f to Color(0xFFD6DBE3),
                    center = Offset(pivot.x - 3.dp.toPx(), pivot.y - 3.dp.toPx()),
                    radius = 22.dp.toPx(),
                ),
                radius = 16.dp.toPx(),
                center = pivot,
            )

            // Soft drop shadow along straight tonearm tube
            drawLine(
                color = Color(0x20000000),
                start = Offset(tailTop.x + 2.dp.toPx(), tailTop.y + 4.dp.toPx()),
                end = Offset(shellTip.x + 2.dp.toPx(), shellTip.y + 4.dp.toPx()),
                strokeWidth = 6.5.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Counterweight cylinder at top tail
            drawLine(
                color = Color(0xFFF3F5F8),
                start = shaftPoint(0.08f),
                end = shaftPoint(0.145f),
                strokeWidth = 15.dp.toPx(),
                cap = StrokeCap.Butt,
            )
            drawLine(
                color = Color(0xFFD5DAE2),
                start = shaftPoint(0.105f),
                end = shaftPoint(0.125f),
                strokeWidth = 15.dp.toPx(),
                cap = StrokeCap.Butt,
            )

            // Long straight matte-white tonearm shaft
            drawLine(
                color = Color(0xFFFAFAFC),
                start = tailTop,
                end = collarStart,
                strokeWidth = 5.6.dp.toPx(),
                cap = StrokeCap.Round,
            )
            // Subtle glossy highlight along shaft
            drawLine(
                color = Color.White,
                start = Offset(tailTop.x - 1.dp.toPx(), tailTop.y),
                end = Offset(collarStart.x - 1.dp.toPx(), collarStart.y),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Signature terracotta-orange collar ring (exact Braun/reference accent!)
            drawLine(
                color = Color(0xFFDF6A4B),
                start = collarStart,
                end = collarEnd,
                strokeWidth = 7.2.dp.toPx(),
                cap = StrokeCap.Butt,
            )

            // White angled headshell + delicate finger-lift lever
            drawLine(
                color = Color(0xFFF8F9FB),
                start = collarEnd,
                end = shellTip,
                strokeWidth = 12.dp.toPx(),
                cap = StrokeCap.Round,
            )
            // Finger-lift arm sticking cleanly to the right
            drawLine(
                color = Color(0xFFF4F6F9),
                start = Offset(shellTip.x + 2.dp.toPx(), shellTip.y - 2.dp.toPx()),
                end = Offset(shellTip.x + 20.dp.toPx(), shellTip.y + 9.dp.toPx()),
                strokeWidth = 3.2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            // Two tiny dark cartridge screws on headshell
            drawCircle(
                color = Color(0xFF393E46),
                radius = 1.8.dp.toPx(),
                center = Offset(shellTip.x - 1.5.dp.toPx(), shellTip.y - 2.dp.toPx()),
            )
            drawCircle(
                color = Color(0xFF393E46),
                radius = 1.8.dp.toPx(),
                center = Offset(shellTip.x + 3.dp.toPx(), shellTip.y + 0.5.dp.toPx()),
            )

            // Top gimbal cap over pivot
            drawCircle(
                color = Color(0xFFFFFFFF),
                radius = 7.dp.toPx(),
                center = pivot,
            )
            drawCircle(
                color = Color(0xFFD0D6E0),
                radius = 7.dp.toPx(),
                center = pivot,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }
}

@Composable
private fun VinylProgressLeaf(
    positionFlow: StateFlow<Long>,
    durationMs: Long,
    qualityLabel: String,
    isLightSurface: Boolean = false,
    onSeekTo: (Long) -> Unit,
    onClickQuality: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val posMs by positionFlow.collectAsState()
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableFloatStateOf(0f) }

    val liveProgress = if (durationMs > 0L) (posMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val displayProgress = (if (isScrubbing) scrubProgress else liveProgress).coerceIn(0f, 1f)
    val displayPosMs = if (isScrubbing) (scrubProgress * durationMs).toLong() else posMs

    val palette = LocalBiliPurePalette.current
    val trackBgColor = if (isLightSurface) Color(0xFFCFD4DC) else Color.White.copy(alpha = 0.18f)
    val trackFillColor = when {
        palette.isAccentVariant -> if (isLightSurface || palette.isDark) palette.accent else lerp(palette.accent, Color.White, 0.40f)
        isLightSurface -> Color(0xFF454952)
        palette.isDark -> palette.accent
        else -> Color.White.copy(alpha = 0.82f)
    }
    val thumbColor = when {
        palette.isAccentVariant -> trackFillColor
        isLightSurface -> Color(0xFF3A3E47)
        palette.isDark -> palette.accentSecondary
        else -> Color.White
    }
    val thumbHaloColor = when {
        isLightSurface -> Color(0x283A3E47)
        palette.isDark -> palette.accent.copy(alpha = 0.34f)
        else -> Color.White.copy(alpha = 0.28f)
    }
    val labelColor = if (isLightSurface) Color(0xFF8C929C) else Color.White.copy(alpha = 0.56f)
    val hapticConfig = LocalPlayerHapticConfig.current
    val seekHaptic = rememberSeekHapticTracker()

    // Ultra-clean hairline track with dot thumb & uniform mechanical haptics
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
            .pointerInput(durationMs, hapticConfig.seekUniformEnabled) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    seekHaptic.onTap(frac, hapticConfig.seekUniformEnabled)
                    onSeekTo((frac * durationMs).toLong())
                }
            }
            .pointerInput(durationMs, hapticConfig.seekUniformEnabled) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isScrubbing = true
                        val f = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        scrubProgress = f
                        seekHaptic.onStart(f, hapticConfig.seekUniformEnabled)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val f = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        scrubProgress = f
                        seekHaptic.onMove(f, hapticConfig.seekUniformEnabled)
                    },
                    onDragEnd = {
                        isScrubbing = false
                        seekHaptic.reset()
                        onSeekTo((scrubProgress * durationMs).toLong())
                    },
                    onDragCancel = {
                        isScrubbing = false
                        seekHaptic.reset()
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val activeX = size.width * displayProgress
            drawLine(
                color = trackBgColor,
                start = Offset(0f, cy),
                end = Offset(size.width, cy),
                strokeWidth = 2.2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            if (activeX > 0f) {
                drawLine(
                    color = trackFillColor,
                    start = Offset(0f, cy),
                    end = Offset(activeX, cy),
                    strokeWidth = 2.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            drawCircle(
                color = thumbHaloColor,
                radius = if (isScrubbing) 9.dp.toPx() else 6.5.dp.toPx(),
                center = Offset(activeX.coerceIn(5.dp.toPx(), size.width - 5.dp.toPx()), cy),
            )
            drawCircle(
                color = thumbColor,
                radius = if (isScrubbing) 5.5.dp.toPx() else 4.dp.toPx(),
                center = Offset(activeX.coerceIn(5.dp.toPx(), size.width - 5.dp.toPx()), cy),
            )
        }
    }

    Spacer(Modifier.height(4.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = Formatters.formatTimeMs(displayPosMs),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
            color = labelColor,
        )
        Text(
            text = qualityLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
            color = labelColor,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClickQuality)
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
        Text(
            text = Formatters.formatTimeMs(durationMs),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
            color = labelColor,
        )
    }
}

@Composable
private fun LiveLyricPreviewLeaf(
    document: LyricsDocument?,
    positionFlow: StateFlow<Long>,
    showTranslation: Boolean,
    onOpenLyrics: () -> Unit,
) {
    if (document == null || document.lines.isEmpty() || !document.isSynced) return
    val activeIdx by rememberActiveLyricIndex(document, positionFlow)
    val previewLine = if (activeIdx in document.lines.indices) document.lines[activeIdx] else return

    Spacer(Modifier.height(6.dp))
    Column(modifier = Modifier.clickable(onClick = onOpenLyrics)) {
        Text(
            text = previewLine.text,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.88f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (showTranslation && !previewLine.translation.isNullOrBlank()) {
            Text(
                text = previewLine.translation,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NowPlayingProgressLeaf(
    positionFlow: StateFlow<Long>,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
) {
    val hapticConfig = LocalPlayerHapticConfig.current
    val seekHaptic = rememberSeekHapticTracker()
    val posMs by positionFlow.collectAsState()
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableFloatStateOf(0f) }

    val liveProgress = if (durationMs > 0L) (posMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val displayProgress = if (isScrubbing) scrubProgress else liveProgress
    val displayPosMs = if (isScrubbing) (scrubProgress * durationMs).toLong() else posMs

    SleekProgressBar(
        progress = displayProgress,
        onScrubStart = { p ->
            isScrubbing = true
            scrubProgress = p
            seekHaptic.onStart(p, hapticConfig.seekUniformEnabled)
        },
        onScrubChange = { p ->
            scrubProgress = p
            seekHaptic.onMove(p, hapticConfig.seekUniformEnabled)
        },
        onScrubEnd = {
            isScrubbing = false
            seekHaptic.reset()
            onSeekTo((scrubProgress * durationMs).toLong())
        },
    )
    Spacer(Modifier.height(4.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = Formatters.formatTimeMs(displayPosMs),
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.72f),
        )
        Text(
            text = Formatters.formatTimeMs(durationMs),
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.72f),
        )
    }
}

@Composable
private fun LyricsPanelWithPosition(
    track: Track,
    cleanTitleEnabled: Boolean,
    document: LyricsDocument?,
    positionFlow: StateFlow<Long>,
    isLoading: Boolean,
    isAiRecognizing: Boolean,
    aiLyricHint: String?,
    showTranslation: Boolean,
    isTranslating: Boolean,
    hasCandidates: Boolean,
    isLightSurface: Boolean = false,
    onSeekTo: (Long) -> Unit,
    onOpenSources: () -> Unit,
    onOpenManualSearch: () -> Unit,
    onToggleTranslation: () -> Unit,
    onRefresh: () -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onOpenCalibration: () -> Unit = {},
    onCalibrateToLine: (Int) -> Unit = {},
    onAiRecognize: () -> Unit,
    onBackToCover: () -> Unit,
) {
    val activeIndex by rememberActiveLyricIndex(document, positionFlow)
    LyricsPanel(
        track = track,
        cleanTitleEnabled = cleanTitleEnabled,
        document = document,
        isLoading = isLoading,
        isAiRecognizing = isAiRecognizing,
        aiLyricHint = aiLyricHint,
        showTranslation = showTranslation,
        isTranslating = isTranslating,
        activeIndex = activeIndex,
        hasCandidates = hasCandidates,
        isLightSurface = isLightSurface,
        onSeekTo = onSeekTo,
        onOpenSources = onOpenSources,
        onOpenManualSearch = onOpenManualSearch,
        onToggleTranslation = onToggleTranslation,
        onRefresh = onRefresh,
        onAdjustOffset = onAdjustOffset,
        onOpenCalibration = onOpenCalibration,
        onCalibrateToLine = onCalibrateToLine,
        onAiRecognize = onAiRecognize,
        onBackToCover = onBackToCover,
    )
}

@Composable
private fun SleekVolumeBar(
    volume: Float,
    onVolumeChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hapticConfig = LocalPlayerHapticConfig.current
    val volumeHaptic = rememberVolumeHapticTracker()
    val clamped = volume.coerceIn(0f, 1f)
    var dragging by remember { mutableStateOf(false) }
    val barHeight by animateFloatAsState(
        targetValue = if (dragging) 7f else 4f,
        animationSpec = BiliPureMotion.pressSpring(),
        label = "volBarH",
    )

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.VolumeDown,
            contentDescription = "调低音量",
            tint = Color.White.copy(alpha = 0.60f),
            modifier = Modifier
                .size(18.dp)
                .clickable {
                    val next = (clamped - 0.1f).coerceIn(0f, 1f)
                    volumeHaptic.onTap(next, hapticConfig.volumeProgressiveEnabled)
                    onVolumeChange(next)
                },
        )
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(26.dp)
                .pointerInput(hapticConfig.volumeProgressiveEnabled) {
                    detectTapGestures { offset ->
                        val f = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        volumeHaptic.onTap(f, hapticConfig.volumeProgressiveEnabled)
                        onVolumeChange(f)
                    }
                }
                .pointerInput(hapticConfig.volumeProgressiveEnabled) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragging = true
                            val f = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            volumeHaptic.onStart(f, hapticConfig.volumeProgressiveEnabled)
                            onVolumeChange(f)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val f = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            volumeHaptic.onMove(f, hapticConfig.volumeProgressiveEnabled)
                            onVolumeChange(f)
                        },
                        onDragEnd = {
                            dragging = false
                            volumeHaptic.reset()
                        },
                        onDragCancel = {
                            dragging = false
                            volumeHaptic.reset()
                        },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White.copy(alpha = 0.18f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(clamped)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFE0E3F0)),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = "调高音量",
            tint = Color.White.copy(alpha = 0.60f),
            modifier = Modifier
                .size(19.dp)
                .clickable {
                    val next = (clamped + 0.1f).coerceIn(0f, 1f)
                    volumeHaptic.onTap(next, hapticConfig.volumeProgressiveEnabled)
                    onVolumeChange(next)
                },
        )
    }
}

@Composable
private fun SleekProgressBar(
    progress: Float,
    onScrubStart: (Float) -> Unit,
    onScrubChange: (Float) -> Unit,
    onScrubEnd: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onScrubStart(frac)
                    onScrubEnd()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        onScrubStart((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        onScrubChange((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                    },
                    onDragEnd = { onScrubEnd() },
                    onDragCancel = { onScrubEnd() },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.White.copy(alpha = 0.18f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(
                        if (palette.isDark) {
                            Brush.horizontalGradient(listOf(palette.accent, palette.accentSecondary))
                        } else {
                            Brush.horizontalGradient(listOf(Color.White, Color.White))
                        }
                    ),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LyricsPanel(
    track: Track,
    cleanTitleEnabled: Boolean,
    document: LyricsDocument?,
    isLoading: Boolean,
    isAiRecognizing: Boolean,
    aiLyricHint: String?,
    showTranslation: Boolean,
    isTranslating: Boolean,
    activeIndex: Int,
    hasCandidates: Boolean,
    isLightSurface: Boolean = false,
    onSeekTo: (Long) -> Unit,
    onOpenSources: () -> Unit,
    onOpenManualSearch: () -> Unit,
    onToggleTranslation: () -> Unit,
    onRefresh: () -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onOpenCalibration: () -> Unit = {},
    onCalibrateToLine: (Int) -> Unit = {},
    onAiRecognize: () -> Unit,
    onBackToCover: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val listState = rememberLazyListState()
    val lines = document?.lines.orEmpty()
    val isSynced = document?.isSynced == true
    val offsetMs = document?.effectiveOffsetMs ?: 0L
    val lyricInk = if (isLightSurface) Color(0xFF23262D) else Color.White
    val chipBg = if (isLightSurface) Color(0xFFDFE3E9) else Color.White.copy(alpha = 0.14f)

    var viewportHeightPx by remember { mutableStateOf(0) }
    val (pauseAutoScroll, resumeAutoScroll) = rememberLyricAutoScrollPaused(listState)

    // Unified dead-center auto-scroll (~49% vertical center using actual measured item heights)
    UnifiedLyricCenterScrollEffect(
        listState = listState,
        lines = lines,
        activeIndex = activeIndex,
        isSynced = isSynced,
        viewportHeightPx = viewportHeightPx,
        pauseAutoScroll = pauseAutoScroll,
        documentKey = "${track.uniqueKey}_${document?.sourceId.orEmpty()}",
        headerItemCount = 0,
        centerFraction = 0.49f,
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { viewportHeightPx = it.height },
        ) {
            when {
                isLoading || isAiRecognizing -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            SpinningRefreshArrow(spinning = true, iconSize = 26.dp, tint = lyricInk)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = aiLyricHint?.takeIf { it.isNotBlank() } ?: "正在多源匹配动态歌词…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = lyricInk.copy(alpha = 0.78f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 24.dp),
                            )
                        }
                    }
                }
                lines.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("暂未匹配到同步歌词", style = MaterialTheme.typography.titleMedium, color = lyricInk.copy(alpha = 0.85f))
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = aiLyricHint?.takeIf { it.isNotBlank() } ?: "可能是纯音乐或 B 站标题干扰",
                                style = MaterialTheme.typography.bodyMedium,
                                color = lyricInk.copy(alpha = 0.58f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 24.dp),
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = onAiRecognize) {
                                    Text("AI 识词", color = palette.accent, fontWeight = FontWeight.Bold)
                                }
                                TextButton(onClick = onRefresh) {
                                    Text("重新检索", color = lyricInk)
                                }
                                TextButton(onClick = onOpenManualSearch) {
                                    Text("手动搜歌词", color = lyricInk)
                                }
                            }
                        }
                    }
                }
                else -> {
                    // Pure Apple Music floating typography with smooth top & bottom alpha feathering & dynamic center padding
                    val dynamicVerticalPad = with(density) { (viewportHeightPx * 0.45f).toDp() }.coerceAtLeast(130.dp)
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(vertical = dynamicVerticalPad),
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0.0f to Color.Transparent,
                                        0.14f to Color.Black,
                                        0.86f to Color.Black,
                                        1.0f to Color.Transparent,
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            },
                    ) {
                        itemsIndexed(
                            items = lines,
                            key = { idx, line -> "${idx}_${line.timeMs}" },
                        ) { index, line ->
                            val isActive = index == activeIndex && isSynced
                            val distance = if (activeIndex >= 0) abs(index - activeIndex) else 0
                            val targetAlpha = when {
                                isActive -> 1.0f
                                distance == 1 -> 0.46f
                                distance == 2 -> 0.30f
                                else -> 0.18f
                            }
                            val animAlpha by animateFloatAsState(
                                targetValue = targetAlpha,
                                animationSpec = tween(320, easing = FastOutSlowInEasing),
                                label = "lAlpha",
                            )
                            val animScale by animateFloatAsState(
                                targetValue = if (isActive) 1.04f else 0.90f,
                                animationSpec = BiliPureMotion.lyricScaleSpring(),
                                label = "lScale",
                            )

                            // Fixed fontSize & fixed padding -> ZERO layout thrashing during scroll!
                            // All zoom & fade happens on GPU via graphicsLayer for 120fps smoothness.
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        scaleX = animScale
                                        scaleY = animScale
                                        alpha = animAlpha
                                    }
                                    .combinedClickable(
                                        interactionSource = null,
                                        indication = null,
                                        onClick = {
                                            if (isSynced && line.timeMs >= 0L) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val seekMs = LyricsTimeline.mapLyricTimeToPlaybackMs(
                                                    lyricTimeMs = line.timeMs,
                                                    offsetMs = offsetMs,
                                                    timeScale = document?.timeScale ?: 1.0,
                                                )
                                                onSeekTo(seekMs)
                                                resumeAutoScroll()
                                            }
                                        },
                                        onLongClick = {
                                            if (isSynced && line.timeMs >= 0L) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onCalibrateToLine(index)
                                                resumeAutoScroll()
                                            }
                                        },
                                    )
                                    .padding(horizontal = 24.dp, vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = line.text,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = 25.sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 34.sp,
                                    ),
                                    color = lyricInk,
                                    textAlign = TextAlign.Center,
                                )
                                if (showTranslation && !line.translation.isNullOrBlank()) {
                                    Spacer(Modifier.height(5.dp))
                                    Text(
                                        text = line.translation,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.Normal,
                                            lineHeight = 24.sp,
                                        ),
                                        color = lyricInk.copy(alpha = 0.78f),
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Compact Lyric Controls Bar: optional AI hint + 译 + AI 识词 + 搜歌词 + 换源
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!aiLyricHint.isNullOrBlank() && !isAiRecognizing) {
                Text(
                    text = aiLyricHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = lyricInk.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (showTranslation) palette.accent.copy(alpha = 0.88f) else chipBg
                        )
                        .clickable(onClick = onToggleTranslation)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (isTranslating) {
                            SpinningRefreshArrow(
                                spinning = true,
                                iconSize = 13.dp,
                                tint = if (showTranslation) Color.White else lyricInk,
                            )
                        }
                        Text(
                            text = if (isTranslating) tr("翻译中", "...") else tr("译", "TR"),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (showTranslation) Color.White else lyricInk,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isAiRecognizing) palette.accent.copy(alpha = 0.88f) else chipBg)
                        .clickable(enabled = !isAiRecognizing, onClick = onAiRecognize)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = if (isAiRecognizing) tr("识别中", "ID…") else tr("AI 识词", "AI ID"),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isAiRecognizing) Color.White else lyricInk.copy(alpha = 0.92f),
                    )
                }
                SmallGlassChip(tr("搜歌词", "Search"), bgColor = chipBg, textColor = lyricInk.copy(alpha = 0.9f)) { onOpenManualSearch() }
                if (isSynced) {
                    SmallGlassChip(
                        text = if (offsetMs != 0L) formatLyricOffsetSeconds(offsetMs) else tr("校准", "Sync"),
                        bgColor = if (offsetMs != 0L) palette.accent.copy(alpha = 0.85f) else chipBg,
                        textColor = if (offsetMs != 0L) Color.White else lyricInk.copy(alpha = 0.9f),
                    ) { onOpenCalibration() }
                }
                if (hasCandidates) {
                    SmallGlassChip(tr("换源", "Source"), bgColor = chipBg, textColor = lyricInk.copy(alpha = 0.9f)) { onOpenSources() }
                }
            }
        }
    }
}

@Composable
private fun SmallGlassChip(
    text: String,
    bgColor: Color = Color.White.copy(alpha = 0.14f),
    textColor: Color = Color.White.copy(alpha = 0.9f),
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelSmall, color = textColor)
    }
}
