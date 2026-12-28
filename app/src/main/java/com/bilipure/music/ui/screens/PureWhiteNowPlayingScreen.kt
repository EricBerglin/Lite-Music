package com.bilipure.music.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.rounded.ChatBubbleOutline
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.platform.LocalDensity
import com.bilipure.music.core.lyrics.LyricsTimeline
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.PlayMode
import com.bilipure.music.domain.model.Track
import com.bilipure.music.player.PlaybackUiState
import com.bilipure.music.ui.components.BiliLikeBurstIcon
import com.bilipure.music.ui.components.CoverArtwork
import com.bilipure.music.ui.components.SpinningRefreshArrow
import com.bilipure.music.ui.components.UnifiedLyricCenterScrollEffect
import com.bilipure.music.ui.components.WhiteCardRefreshLoader
import com.bilipure.music.ui.components.formatLyricOffsetSeconds
import com.bilipure.music.ui.components.rememberActiveLyricIndex
import com.bilipure.music.ui.components.rememberLyricAutoScrollPaused
import com.bilipure.music.ui.theme.BiliPureMotion
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.LocalPlayerHapticConfig
import com.bilipure.music.ui.theme.comicHardShadow
import com.bilipure.music.ui.theme.comicPaperBackground
import com.bilipure.music.ui.theme.pressableScale
import com.bilipure.music.ui.theme.rememberSeekHapticTracker
import com.bilipure.music.ui.theme.rememberVolumeHapticTracker
import com.bilipure.music.ui.theme.tr
import kotlinx.coroutines.flow.StateFlow

/**
 * Lite Music 「纯白卡片」主题专属正在播放页 — 1:1 还原 Stitch 定稿 v3：
 * - 封面态 v3：纯白底 + 顶栏极简双圆钮 + 纯白相框悬浮专辑卡 + 歌名/歌手（无单行歌词）& 右侧上下叠放爱心/分享
 *   + 樱花粉无滑块进度条 & 居中淡粉音质徽章 + 樱花粉主控暂停键 + 樱花粉无滑块音量条
 *   + 底部对称三图标（按用户最终确认顺序：左「歌词」 · 中「均衡器」 · 右「评论」；倒计时在右上角「更多」）
 * - 超大歌词态 v3：纯白底 + 极简顶栏（无迷你曲目行）+ 整屏超大左对齐歌词（当前句 36sp 樱花粉 / 邻句 27sp 柔和淡出）
 *   + 底部三枚功能胶囊（`译` · `AI 识词` · `搜歌词`）
 */
@Composable
internal fun PureWhiteNowPlayingContent(
    track: Track,
    state: PlaybackUiState,
    positionFlow: StateFlow<Long>,
    cleanTitleEnabled: Boolean,
    isFavorite: Boolean,
    showLyrics: Boolean,
    volumeLevel: Float,
    sheetDragModifier: Modifier,
    onSetShowLyrics: (Boolean) -> Unit,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onCyclePlayMode: () -> Unit,
    onToggleFavorite: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onOpenMore: () -> Unit,
    sakuraEnabled: Boolean = true,
    onOpenArtist: () -> Unit,
    onOpenQuality: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenComments: () -> Unit,
    onToggleLyricTranslation: () -> Unit,
    onAiRecognizeLyrics: () -> Unit,
    onOpenManualLyricSearch: () -> Unit,
    onOpenLyricCalibration: () -> Unit = {},
    onCalibrateLyricToLine: (Int) -> Unit = {},
    onOpenLyricSources: () -> Unit = {},
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val shareChooserTitle = tr("分享歌曲", "Share Track")
    val artScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.94f,
        animationSpec = BiliPureMotion.sheetSpring(),
        label = "pwArtScale",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (palette.isDark || palette.isComicCard) palette.bgCanvas else palette.bgSurface)
            .comicPaperBackground(palette),
    ) {
        AnimatedContent(
            targetState = showLyrics,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
            label = "pwPlayerMode",
        ) { lyricsVisible ->
            if (!lyricsVisible) {
                // === COVER STATE v3 ===
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp)
                        .padding(top = 12.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    // 1. Minimal Top Bar: left chevron-down + centered Bilibili TV capsule (exact 40dp aligned) + right '...'
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(sheetDragModifier),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val topPillBg = palette.softPillBg
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .pressableScale()
                                .clip(CircleShape)
                                .background(topPillBg)
                                .clickable(onClick = onCollapse),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = tr("收起", "Collapse"),
                                tint = palette.textPrimary,
                                modifier = Modifier.size(24.dp),
                            )
                        }

                        // Centered Bilibili Little-TV Capsule (same 40dp height as side buttons for exact alignment)
                        Row(
                            modifier = Modifier
                                .height(40.dp)
                                .pressableScale()
                                .clip(RoundedCornerShape(50))
                                .background(topPillBg)
                                .border(
                                    width = 0.7.dp,
                                    color = if (palette.isDark) palette.glassBorder else Color(0x0D111216),
                                    shape = RoundedCornerShape(50),
                                )
                                .clickable(enabled = track.bvid.isNotBlank() || track.aid > 0L) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val syncPosMs = positionFlow.value.coerceAtLeast(0L)
                                    if (state.isPlaying) {
                                        onTogglePlayPause()
                                    }
                                    openBilibiliVideo(context, track, syncPosMs)
                                }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            BilibiliTvIcon(
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "小电视",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.2.sp,
                                ),
                                color = palette.textPrimary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .pressableScale()
                                .clip(CircleShape)
                                .background(topPillBg)
                                .clickable(onClick = onOpenMore),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreHoriz,
                                contentDescription = tr("更多", "More"),
                                tint = palette.textPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    // 2. Framed Gallery Pure-White Album Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = true)
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val frameShape = if (palette.isComicCard) RoundedCornerShape(3.dp) else RoundedCornerShape(28.dp)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.90f)
                                .aspectRatio(1f)
                                .graphicsLayer {
                                    scaleX = artScale
                                    scaleY = artScale
                                }
                                .then(
                                    if (palette.isComicCard) {
                                        Modifier.comicHardShadow(palette, offsetX = 5.dp, offsetY = 5.dp, cornerRadius = 3.dp)
                                    } else {
                                        Modifier.shadow(
                                            elevation = 22.dp,
                                            shape = frameShape,
                                            ambientColor = Color(0x1E111216),
                                            spotColor = Color(0x1A111216),
                                        )
                                    }
                                )
                                .clip(frameShape)
                                .background(palette.bgSurface)
                                .then(
                                    if (palette.isComicCard) Modifier.border(2.2.dp, palette.comicBorder, frameShape) else Modifier
                                )
                                .clickable { onSetShowLyrics(true) }
                                .padding(13.dp),
                        ) {
                            CoverArtwork(
                                url = track.coverUrl,
                                cornerRadius = 20.dp,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    // 3. Clean Track Metadata + Right Vertically Stacked Heart & Share Circles (NO single-line lyric!)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val displayTitle = track.effectiveTitle(cleanTitleEnabled)
                        val startsWithCjkBracket = displayTitle.firstOrNull() in setOf('【', '《', '（', '「', '『', '“')
                        val canOpenArtist = track.artistMid > 0L || track.bvid.isNotBlank()
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayTitle,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = 19.sp,
                                ),
                                color = palette.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.offset(x = if (startsWithCjkBracket) (-6).dp else 0.dp),
                            )
                            Spacer(Modifier.height(5.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = canOpenArtist) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenArtist()
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = track.artist.ifBlank { tr("哔哩哔哩音乐", "Bilibili Music") },
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (canOpenArtist) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = tr("歌手主页", "Artist Profile"),
                                        tint = palette.textSecondary.copy(alpha = 0.72f),
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .pressableScale()
                                    .background(
                                        color = palette.softPillBg,
                                        shape = CircleShape,
                                    )
                                    .clickable(
                                        interactionSource = null,
                                        indication = null,
                                        onClick = onToggleFavorite,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                BiliLikeBurstIcon(
                                    liked = isFavorite,
                                    activeIcon = Icons.Rounded.Favorite,
                                    inactiveIcon = Icons.Rounded.FavoriteBorder,
                                    activeTint = palette.accent,
                                    inactiveTint = palette.accent,
                                    contentDescription = tr("收藏", "Favorite"),
                                    iconSize = 20.dp,
                                    itemKey = track.uniqueKey,
                                    tiltDegrees = -14f,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .pressableScale()
                                    .clip(CircleShape)
                                    .background(palette.softPillBg)
                                    .clickable {
                                        val shareText = "${track.effectiveTitle(cleanTitleEnabled)} - ${track.artist}\nhttps://www.bilibili.com/video/${track.bvid}"
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                        }
                                        context.startActivity(Intent.createChooser(send, shareChooserTitle))
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = tr("分享", "Share"),
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    // 4. Sleek Thumb-less Pink Progress Bar + Centered Quality Pill
                    PureWhiteSeekSection(
                        positionFlow = positionFlow,
                        durationMs = state.durationMs,
                        qualityLabel = state.activeQualityLabel.ifBlank { "192K HQ" },
                        onSeekTo = onSeekTo,
                        onOpenQuality = onOpenQuality,
                    )

                    Spacer(Modifier.height(18.dp))

                    // 5. Five-Icon Primary Playback Controls (Pink Center Pause/Play)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val isHeartbeat = state.playMode == PlayMode.HEARTBEAT
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .pressableScale()
                                .clip(CircleShape)
                                .background(if (isHeartbeat) palette.accentSoft else Color.Transparent)
                                .clickable {
                                    if (state.playMode.next() != PlayMode.HEARTBEAT) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onCyclePlayMode()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isHeartbeat) {
                                HeartbeatModeIcon(
                                    tint = palette.accent,
                                    pulsing = state.isHeartbeatLoading,
                                    modifier = Modifier.size(23.dp),
                                )
                            } else {
                                val modeIcon = when (state.playMode) {
                                    PlayMode.SEQUENCE -> Icons.Rounded.Repeat
                                    PlayMode.REPEAT_ONE -> Icons.Rounded.RepeatOne
                                    PlayMode.SHUFFLE -> Icons.Rounded.Shuffle
                                    PlayMode.HEARTBEAT -> Icons.Rounded.Favorite
                                }
                                Icon(
                                    imageVector = modeIcon,
                                    contentDescription = tr("播放模式", "Play Mode"),
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .pressableScale()
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSkipPrevious()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = tr("上一首", "Previous"),
                                tint = palette.textPrimary,
                                modifier = Modifier.size(34.dp),
                            )
                        }

                        // Bold Sakura Pink Play/Pause Center Control
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .pressableScale()
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onTogglePlayPause()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (state.isBuffering) {
                                SpinningRefreshArrow(
                                    spinning = true,
                                    iconSize = 30.dp,
                                    tint = palette.accent,
                                )
                            } else {
                                Icon(
                                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = tr("播放/暂停", "Play/Pause"),
                                    tint = palette.accent,
                                    modifier = Modifier.size(44.dp),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .pressableScale()
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSkipNext()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = tr("下一首", "Next"),
                                tint = palette.textPrimary,
                                modifier = Modifier.size(34.dp),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .pressableScale()
                                .clip(CircleShape)
                                .clickable(onClick = onOpenQueue),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = tr("播放队列", "Queue"),
                                tint = palette.textSecondary,
                                modifier = Modifier.size(23.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    // 6. Minimal Apple-Style Thumb-less Sakura-Pink Volume Slider
                    PureWhiteVolumeBar(
                        volumeLevel = volumeLevel,
                        onVolumeChange = onVolumeChange,
                    )

                    Spacer(Modifier.height(14.dp))

                    // 7. Symmetrical 3-Icon Bottom Utility Bar (Exact user-confirmed swapped order: 歌词 · 均衡器 · 评论)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        // 1st (Left): Lyrics
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .pressableScale()
                                .clip(CircleShape)
                                .clickable { onSetShowLyrics(true) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lyrics,
                                contentDescription = tr("歌词", "Lyrics"),
                                tint = palette.textSecondary,
                                modifier = Modifier.size(23.dp),
                            )
                        }

                        // 2nd (Center): Equalizer / Audio Wave
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .pressableScale()
                                .clip(CircleShape)
                                .clickable(onClick = onOpenEqualizer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = tr("均衡器", "Equalizer"),
                                tint = if (state.eqEnabled) palette.accent else palette.textSecondary,
                                modifier = Modifier.size(23.dp),
                            )
                        }

                        // 3rd (Right): Comments
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .pressableScale()
                                .clip(CircleShape)
                                .clickable(onClick = onOpenComments),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChatBubbleOutline,
                                contentDescription = tr("评论", "Comments"),
                                tint = palette.textSecondary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            } else {
                // === OVERSIZED PURE WHITE LYRICS STATE v3 ===
                PureWhiteOversizedLyricsView(
                    state = state,
                    positionFlow = positionFlow,
                    sheetDragModifier = sheetDragModifier,
                    onBackToCover = { onSetShowLyrics(false) },
                    onOpenMore = onOpenMore,
                    onSeekTo = onSeekTo,
                    onToggleTranslation = onToggleLyricTranslation,
                    onAiRecognizeLyrics = onAiRecognizeLyrics,
                    onOpenManualSearch = onOpenManualLyricSearch,
                    onOpenCalibration = onOpenLyricCalibration,
                    onCalibrateToLine = onCalibrateLyricToLine,
                    onOpenSources = onOpenLyricSources,
                )
            }
        }
        if (sakuraEnabled) SakuraFallingPetals(Modifier.matchParentSize())
    }
}

@Composable
private fun PureWhiteSeekSection(
    positionFlow: StateFlow<Long>,
    durationMs: Long,
    qualityLabel: String,
    onSeekTo: (Long) -> Unit,
    onOpenQuality: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val posMs by positionFlow.collectAsState()
    val hapticConfig = LocalPlayerHapticConfig.current
    val seekHaptic = rememberSeekHapticTracker()
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(0f) }
    var barWidthPx by remember { mutableFloatStateOf(1f) }

    val liveFrac = if (durationMs > 0L) (posMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val shownFrac = if (dragging) dragFrac else liveFrac
    val shownMs = if (dragging) (dragFrac * durationMs).toLong() else posMs

    Column(modifier = Modifier.fillMaxWidth()) {
        // Thumb-less capsule seek bar with uniform mechanical haptics
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .onSizeChanged { if (it.width > 0) barWidthPx = it.width.toFloat() }
                .pointerInput(durationMs, hapticConfig.seekUniformEnabled) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / barWidthPx).coerceIn(0f, 1f)
                        seekHaptic.onTap(frac, hapticConfig.seekUniformEnabled)
                        if (durationMs > 0L) onSeekTo((frac * durationMs).toLong())
                    }
                }
                .pointerInput(durationMs, hapticConfig.seekUniformEnabled) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragging = true
                            val f = (offset.x / barWidthPx).coerceIn(0f, 1f)
                            dragFrac = f
                            seekHaptic.onStart(f, hapticConfig.seekUniformEnabled)
                        },
                        onHorizontalDrag = { change, _ ->
                            val f = (change.position.x / barWidthPx).coerceIn(0f, 1f)
                            dragFrac = f
                            seekHaptic.onMove(f, hapticConfig.seekUniformEnabled)
                        },
                        onDragEnd = {
                            if (durationMs > 0L) onSeekTo((dragFrac * durationMs).toLong())
                            dragging = false
                            seekHaptic.reset()
                        },
                        onDragCancel = {
                            dragging = false
                            seekHaptic.reset()
                        },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (dragging) 7.dp else 5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (palette.isDark) palette.divider else Color(0xFFECEEF2)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(shownFrac.coerceAtLeast(0.01f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(palette.accent),
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // Left Time | Center Blush-Pink Quality Pill | Right Time
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = Formatters.formatTimeMs(shownMs),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                color = palette.textMuted,
            )
            Box(
                modifier = Modifier
                    .pressableScale()
                    .clip(RoundedCornerShape(50))
                    .background(palette.accentSoft)
                    .clickable(onClick = onOpenQuality)
                    .padding(horizontal = 12.dp, vertical = 3.dp),
            ) {
                Text(
                    text = qualityLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = palette.accent,
                )
            }
            Text(
                text = Formatters.formatTimeMs(durationMs),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                color = palette.textMuted,
            )
        }
    }
}

@Composable
private fun PureWhiteVolumeBar(
    volumeLevel: Float,
    onVolumeChange: (Float) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val hapticConfig = LocalPlayerHapticConfig.current
    val volumeHaptic = rememberVolumeHapticTracker()
    var widthPx by remember { mutableFloatStateOf(1f) }
    var dragging by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.VolumeDown,
            contentDescription = tr("音量", "Volume"),
            tint = palette.textSecondary,
            modifier = Modifier.size(19.dp),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(22.dp)
                .onSizeChanged { if (it.width > 0) widthPx = it.width.toFloat() }
                .pointerInput(hapticConfig.volumeProgressiveEnabled) {
                    detectTapGestures { offset ->
                        val f = (offset.x / widthPx).coerceIn(0f, 1f)
                        volumeHaptic.onTap(f, hapticConfig.volumeProgressiveEnabled)
                        onVolumeChange(f)
                    }
                }
                .pointerInput(hapticConfig.volumeProgressiveEnabled) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragging = true
                            val f = (offset.x / widthPx).coerceIn(0f, 1f)
                            volumeHaptic.onStart(f, hapticConfig.volumeProgressiveEnabled)
                            onVolumeChange(f)
                        },
                        onHorizontalDrag = { change, _ ->
                            val f = (change.position.x / widthPx).coerceIn(0f, 1f)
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
                    .height(if (dragging) 7.dp else 4.5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (palette.isDark) palette.divider else Color(0xFFECEEF2)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(volumeLevel.coerceIn(0.02f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(palette.accent),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PureWhiteOversizedLyricsView(
    state: PlaybackUiState,
    positionFlow: StateFlow<Long>,
    sheetDragModifier: Modifier,
    onBackToCover: () -> Unit,
    onOpenMore: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleTranslation: () -> Unit,
    onAiRecognizeLyrics: () -> Unit,
    onOpenManualSearch: () -> Unit,
    onOpenCalibration: () -> Unit = {},
    onCalibrateToLine: (Int) -> Unit = {},
    onOpenSources: () -> Unit = {},
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val softControlBackground = palette.softPillBg
    val doc = state.lyricsDocument
    val effectiveOffsetMs = doc?.effectiveOffsetMs ?: 0L
    val isSynced = doc?.isSynced == true
    val lines = doc?.lines.orEmpty()
    val activeIdx by rememberActiveLyricIndex(doc, positionFlow)
    val listState = rememberLazyListState()
    var viewportHeightPx by remember { mutableStateOf(0) }
    val (pauseAutoScroll, resumeAutoScroll) = rememberLyricAutoScrollPaused(listState)

    UnifiedLyricCenterScrollEffect(
        listState = listState,
        lines = lines,
        activeIndex = activeIdx,
        isSynced = isSynced,
        viewportHeightPx = viewportHeightPx,
        pauseAutoScroll = pauseAutoScroll,
        documentKey = "${state.currentTrack?.uniqueKey.orEmpty()}_${doc?.sourceId.orEmpty()}",
        headerItemCount = 0,
        centerFraction = 0.49f,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
            .padding(top = 12.dp, bottom = 20.dp),
    ) {
        // Minimal Top Bar ONLY (No mini track row!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(sheetDragModifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .pressableScale()
                    .clip(CircleShape)
                    .background(palette.softPillBg)
                    .clickable(onClick = onBackToCover),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = tr("返回封面", "Back to Cover"),
                    tint = palette.textPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .pressableScale()
                    .clip(CircleShape)
                    .background(palette.softPillBg)
                    .clickable(onClick = onOpenMore),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = tr("更多", "More"),
                    tint = palette.textPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Full-screen Oversized Editorial Lyrics Stage (~85% of viewport!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onSizeChanged { viewportHeightPx = it.height }
                .clickable(
                    interactionSource = null,
                    indication = null,
                    onClick = onBackToCover,
                ),
            contentAlignment = Alignment.CenterStart,
        ) {
            when {
                state.isLyricsLoading || state.isAiRecognizingLyrics -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        WhiteCardRefreshLoader(
                            badgeSize = 40.dp,
                            iconSize = 22.dp,
                            tint = palette.accent,
                        )
                        Text(
                            text = if (state.isAiRecognizingLyrics) {
                                tr("DeepSeek AI 正在识别歌词…", "DeepSeek AI recognizing lyrics…")
                            } else {
                                tr("正在加载同步歌词…", "Loading synced lyrics…")
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.textSecondary,
                        )
                    }
                }
                lines.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = tr("暂未匹配到准确歌词", "No Accurate Lyrics Yet"),
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = 32.sp,
                                fontWeight = FontWeight.ExtraBold,
                            ),
                            color = palette.accent,
                        )
                        Text(
                            text = state.aiLyricHint?.takeIf { it.isNotBlank() }
                                ?: tr("试试底部的「AI 识词」「搜歌词」或「换源」", "Try AI Lyrics, Search, or Sources below"),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textMuted,
                        )
                    }
                }
                else -> {
                    val dynamicVerticalPad = with(density) { (viewportHeightPx * 0.45f).toDp() }.coerceAtLeast(110.dp)
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(vertical = dynamicVerticalPad),
                        verticalArrangement = Arrangement.spacedBy(28.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(
                            items = lines,
                            key = { idx, line -> "${idx}_${line.timeMs}" },
                        ) { index, line ->
                            val isActive = index == activeIdx && isSynced
                            val isPast = activeIdx >= 0 && index < activeIdx
                            val lineColor = when {
                                isActive -> palette.accent
                                !isSynced -> palette.textPrimary
                                isPast -> if (palette.isDark) palette.textMuted.copy(alpha = 0.72f) else Color(0xFFB8BDC8).copy(alpha = 0.55f)
                                activeIdx >= 0 && index == activeIdx + 1 -> if (palette.isDark) palette.textSecondary else Color(0xFF4A4E5A)
                                else -> if (palette.isDark) palette.textMuted else Color(0xFFAEB4C0).copy(alpha = 0.60f)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .combinedClickable(
                                        onClick = {
                                            if (isSynced && line.timeMs >= 0L) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val seekMs = LyricsTimeline.mapLyricTimeToPlaybackMs(
                                                    lyricTimeMs = line.timeMs,
                                                    offsetMs = effectiveOffsetMs,
                                                    timeScale = doc?.timeScale ?: 1.0,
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
                                    .padding(vertical = 2.dp),
                            ) {
                                Text(
                                    text = line.text,
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontSize = if (isActive) 36.sp else 27.sp,
                                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
                                        lineHeight = if (isActive) 46.sp else 36.sp,
                                        letterSpacing = (-0.4).sp,
                                    ),
                                    color = lineColor,
                                )
                                if (state.showLyricTranslation && !line.translation.isNullOrBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = line.translation,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontSize = if (isActive) 16.sp else 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            lineHeight = 22.sp,
                                        ),
                                        color = if (isActive) palette.textSecondary else palette.textMuted.copy(alpha = 0.65f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Three-Pill Lyrics Utility Bar: 「译」 · 「AI 识词」 · 「搜歌词」
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val transActive = state.showLyricTranslation
            Box(
                modifier = Modifier
                    .pressableScale()
                    .clip(RoundedCornerShape(50))
                    .background(if (transActive) palette.accentFill else softControlBackground)
                    .clickable(onClick = onToggleTranslation)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Text(
                    text = tr("译", "Tr"),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = if (transActive) palette.onAccentFill else palette.textPrimary,
                )
            }

            Box(
                modifier = Modifier
                    .pressableScale()
                    .clip(RoundedCornerShape(50))
                    .background(if (state.isAiRecognizingLyrics) palette.accentSoft else softControlBackground)
                    .clickable(onClick = onAiRecognizeLyrics)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Text(
                    text = tr("AI 识词", "AI Lyrics"),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = if (state.isAiRecognizingLyrics) palette.accent else palette.textPrimary,
                )
            }

            Box(
                modifier = Modifier
                    .pressableScale()
                    .clip(RoundedCornerShape(50))
                    .background(palette.softPillBg)
                    .clickable(onClick = onOpenManualSearch)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(
                    text = tr("搜歌词", "Search"),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = palette.textPrimary,
                )
            }

            if (isSynced) {
                Box(
                    modifier = Modifier
                        .pressableScale()
                        .clip(RoundedCornerShape(50))
                        .background(if (effectiveOffsetMs != 0L) palette.accentSoft else softControlBackground)
                        .clickable(onClick = onOpenCalibration)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = if (effectiveOffsetMs != 0L) formatLyricOffsetSeconds(effectiveOffsetMs) else tr("校准", "Sync"),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = if (effectiveOffsetMs != 0L) palette.accent else palette.textPrimary,
                    )
                }
            } else if (state.lyricCandidates.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .pressableScale()
                        .clip(RoundedCornerShape(50))
                        .background(softControlBackground)
                        .clickable(onClick = onOpenSources)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = tr("换源", "Source"),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = palette.textPrimary,
                    )
                }
            }
        }
    }
}

/**
 * Crisp hand-crafted Bilibili Little-TV (小电视) vector icon:
 * twin angled antennas + rounded TV bezel + symmetrical minimalist eyes.
 */
@Composable
internal fun BilibiliTvIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = 1.65.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Left & right cute outward-tilted antennas
        drawLine(
            color = tint,
            start = Offset(w * 0.28f, h * 0.12f),
            end = Offset(w * 0.41f, h * 0.27f),
            strokeWidth = sw,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.72f, h * 0.12f),
            end = Offset(w * 0.59f, h * 0.27f),
            strokeWidth = sw,
            cap = StrokeCap.Round,
        )

        // Rounded TV screen frame
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.10f, h * 0.27f),
            size = Size(w * 0.80f, h * 0.60f),
            cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
            style = stroke,
        )

        // Symmetrical minimalist Bilibili TV eyes (subtle gentle slant)
        drawLine(
            color = tint,
            start = Offset(w * 0.34f, h * 0.49f),
            end = Offset(w * 0.34f, h * 0.63f),
            strokeWidth = sw * 1.08f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.66f, h * 0.49f),
            end = Offset(w * 0.66f, h * 0.63f),
            strokeWidth = sw * 1.08f,
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Jumps directly to the matching Bilibili video playback page in the official Bilibili app
 * synchronized to the current playback timestamp (passing both `start_progress` in ms for
 * Bilibili Android clients and `t` in seconds for web/international compatibility),
 * preserving multi-part page index `p` when applicable, and falling back cleanly to browser URL.
 */
private fun openBilibiliVideo(context: Context, track: Track, positionMs: Long) {
    val videoId = track.bvid.trim().ifBlank {
        if (track.aid > 0L) "av${track.aid}" else ""
    }
    if (videoId.isBlank()) {
        Toast.makeText(context, "暂无对应 B 站视频信息", Toast.LENGTH_SHORT).show()
        return
    }
    val safePosMs = positionMs.coerceAtLeast(0L)
    val safePosSec = safePosMs / 1000L

    val appParams = buildList {
        if (track.pageIndex > 1) {
            add("p=${track.pageIndex}")
            add("page=${track.pageIndex}")
        }
        if (safePosMs >= 1000L) {
            add("start_progress=$safePosMs")
            add("t=$safePosSec")
        }
    }
    val webParams = buildList {
        if (track.pageIndex > 1) {
            add("p=${track.pageIndex}")
        }
        if (safePosMs >= 1000L) {
            add("t=$safePosSec")
            add("start_progress=$safePosMs")
        }
    }
    val appQuery = if (appParams.isNotEmpty()) "?${appParams.joinToString("&")}" else ""
    val webQuery = if (webParams.isNotEmpty()) "?${webParams.joinToString("&")}" else ""

    val appDeepLink = "bilibili://video/$videoId$appQuery"
    val webFallback = "https://www.bilibili.com/video/$videoId$webQuery"

    val appOpened = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(appDeepLink)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        true
    }.getOrDefault(false)

    if (!appOpened) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(webFallback)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }.onFailure {
            Toast.makeText(context, "未找到可打开 B 站视频的应用", Toast.LENGTH_SHORT).show()
        }
    }
}

/**
 * Custom crisp Heart + ECG pulse icon for 心动模式 (Heartbeat Mode).
 * Gently pulses while DeepSeek AI is curating the Red-Heart recommendations.
 */
@Composable
internal fun HeartbeatModeIcon(
    tint: Color,
    pulsing: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val pulseScale = if (pulsing) {
        val transition = rememberInfiniteTransition(label = "heartbeatPulse")
        val anim by transition.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.14f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 480),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "heartbeatScale",
        )
        anim
    } else {
        1f
    }

    Canvas(
        modifier = modifier.graphicsLayer {
            scaleX = pulseScale
            scaleY = pulseScale
        },
    ) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(
            width = (w * 0.088f).coerceAtLeast(1.8f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )

        val heart = Path().apply {
            moveTo(0.50f * w, 0.87f * h)
            cubicTo(0.14f * w, 0.64f * h, 0.08f * w, 0.35f * h, 0.25f * w, 0.21f * h)
            cubicTo(0.36f * w, 0.12f * h, 0.47f * w, 0.19f * h, 0.50f * w, 0.30f * h)
            cubicTo(0.53f * w, 0.19f * h, 0.64f * w, 0.12f * h, 0.75f * w, 0.21f * h)
            cubicTo(0.92f * w, 0.35f * h, 0.86f * w, 0.64f * h, 0.50f * w, 0.87f * h)
            close()
        }
        drawPath(path = heart, color = tint, style = stroke)

        val ecg = Path().apply {
            moveTo(0.23f * w, 0.53f * h)
            lineTo(0.37f * w, 0.53f * h)
            lineTo(0.44f * w, 0.36f * h)
            lineTo(0.54f * w, 0.67f * h)
            lineTo(0.61f * w, 0.47f * h)
            lineTo(0.66f * w, 0.53f * h)
            lineTo(0.77f * w, 0.53f * h)
        }
        drawPath(
            path = ecg,
            color = tint,
            style = Stroke(
                width = (w * 0.078f).coerceAtLeast(1.6f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}
