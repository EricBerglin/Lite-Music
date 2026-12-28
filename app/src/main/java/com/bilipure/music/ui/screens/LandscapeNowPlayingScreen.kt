package com.bilipure.music.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.bilipure.music.core.lyrics.LyricsTimeline
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.PlayerStyle
import com.bilipure.music.domain.model.Track
import com.bilipure.music.player.PlaybackUiState
import com.bilipure.music.ui.components.BiliLikeBurstIcon
import com.bilipure.music.ui.components.CoverArtwork
import com.bilipure.music.ui.components.SpinningRefreshArrow
import com.bilipure.music.ui.components.UnifiedLyricCenterScrollEffect
import com.bilipure.music.ui.components.rememberActiveLyricIndex
import com.bilipure.music.ui.components.rememberLyricAutoScrollPaused
import com.bilipure.music.ui.theme.BiliPureMotion
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.LocalPlayerHapticConfig
import com.bilipure.music.ui.theme.pressableScale
import com.bilipure.music.ui.theme.rememberSeekHapticTracker
import com.bilipure.music.ui.theme.tr
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive

private val LandscapeSakuraPink = Color(0xFFFF4D8D)

/**
 * Dedicated Cinematic Landscape Now Playing Screen supporting all 4 PlayerStyle skins:
 * 1. PURE_WHITE_CARD — Pure gallery white canvas, rounded square cover, sakura-pink lyrics & controls
 * 2. VINYL_DISC      — Reference-faithful obsidian spinning vinyl record with atmospheric halo & clean lyrics
 * 3. WHITE_VINYL     — Matte alabaster-pearl spinning vinyl turntable with refined charcoal typography
 */
@Composable
fun LandscapeNowPlayingContent(
    track: Track,
    state: PlaybackUiState,
    positionFlow: StateFlow<Long>,
    playerStyle: PlayerStyle,
    sakuraEnabled: Boolean = true,
    cleanTitleEnabled: Boolean,
    isFavorite: Boolean,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenArtist: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val window = context.findLandscapeHostActivity()?.window
    DisposableEffect(window) {
        if (window == null) {
            onDispose { }
        } else {
            val view = window.decorView
            val controller = WindowCompat.getInsetsController(window, view)
            val initialInsets = ViewCompat.getRootWindowInsets(view)
            val statusBars = WindowInsetsCompat.Type.statusBars()
            val navigationBars = WindowInsetsCompat.Type.navigationBars()
            val wasStatusVisible = initialInsets?.isVisible(statusBars) != false
            val wasNavigationVisible = initialInsets?.isVisible(navigationBars) != false
            val previousBehavior = controller.systemBarsBehavior

            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(statusBars or navigationBars)
            onDispose {
                controller.systemBarsBehavior = previousBehavior
                if (wasStatusVisible) controller.show(statusBars) else controller.hide(statusBars)
                if (wasNavigationVisible) controller.show(navigationBars) else controller.hide(navigationBars)
                WindowCompat.setDecorFitsSystemWindows(window, false)
                view.post { ViewCompat.requestApplyInsets(view) }
            }
        }
    }

    val haptic = LocalHapticFeedback.current
    val hapticConfig = LocalPlayerHapticConfig.current
    val seekHaptic = rememberSeekHapticTracker()
    val positionMs by positionFlow.collectAsState()
    val durationMs = state.durationMs.coerceAtLeast(1L)

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    val displayFraction = if (isScrubbing) {
        scrubFraction
    } else {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }
    val displayPosMs = if (isScrubbing) (scrubFraction * durationMs).toLong() else positionMs

    val isLightSkin = !palette.isDark && (playerStyle == PlayerStyle.PURE_WHITE_CARD || playerStyle == PlayerStyle.WHITE_VINYL)
    val playerAccent = when {
        palette.isDark || isLightSkin -> palette.accent
        else -> lerp(palette.accent, Color.White, 0.40f)
    }
    val titleColor = when (playerStyle) {
        PlayerStyle.PURE_WHITE_CARD -> if (palette.isDark) palette.textPrimary else Color(0xFF14161C)
        PlayerStyle.WHITE_VINYL -> if (palette.isDark) palette.textPrimary else Color(0xFF1D2028)
        else -> Color(0xFFF3F6FC)
    }
    val artistColor = when (playerStyle) {
        PlayerStyle.PURE_WHITE_CARD -> if (palette.isDark) palette.textSecondary else Color(0xFF6B707C)
        PlayerStyle.WHITE_VINYL -> if (palette.isDark) palette.textSecondary else Color(0xFF6D7382)
        else -> Color.White.copy(alpha = 0.62f)
    }
    val activeLyricColor = when (playerStyle) {
        PlayerStyle.PURE_WHITE_CARD -> if (palette.isDark || palette.isAccentVariant) palette.accent else LandscapeSakuraPink
        PlayerStyle.WHITE_VINYL -> if (palette.isDark) palette.textPrimary else Color(0xFF15171F)
        else -> Color.White
    }
    val inactiveLyricColor = when (playerStyle) {
        PlayerStyle.PURE_WHITE_CARD -> if (palette.isDark) palette.textMuted else Color(0xFF181A22).copy(alpha = 0.24f)
        PlayerStyle.WHITE_VINYL -> if (palette.isDark) palette.textMuted else Color(0xFF181A22).copy(alpha = 0.26f)
        else -> Color.White.copy(alpha = 0.26f)
    }
    val trackBgColor = when {
        isLightSkin -> Color(0xFF111216).copy(alpha = 0.11f)
        else -> Color.White.copy(alpha = 0.20f)
    }
    val trackFillColor = when (playerStyle) {
        PlayerStyle.PURE_WHITE_CARD -> if (palette.isDark || palette.isAccentVariant) palette.accent else LandscapeSakuraPink
        PlayerStyle.WHITE_VINYL -> if (palette.isDark || palette.isAccentVariant) palette.accent else Color(0xFF23262F)
        else -> if (palette.isAccentVariant) playerAccent else Color.White.copy(alpha = 0.88f)
    }
    val thumbColor = when (playerStyle) {
        PlayerStyle.PURE_WHITE_CARD -> if (palette.isDark || palette.isAccentVariant) palette.accent else LandscapeSakuraPink
        PlayerStyle.WHITE_VINYL -> if (palette.isDark || palette.isAccentVariant) palette.accent else Color(0xFF23262F)
        else -> Color.White
    }
    val controlPrimary = when (playerStyle) {
        PlayerStyle.PURE_WHITE_CARD -> if (palette.isDark) palette.textPrimary else Color(0xFF16181F)
        PlayerStyle.WHITE_VINYL -> if (palette.isDark) palette.textPrimary else Color(0xFF20232C)
        else -> Color.White.copy(alpha = 0.92f)
    }
    val playIconTint = when (playerStyle) {
        PlayerStyle.PURE_WHITE_CARD -> if (palette.isDark || palette.isAccentVariant) palette.accent else LandscapeSakuraPink
        PlayerStyle.WHITE_VINYL -> if (palette.isDark || palette.isAccentVariant) palette.accent else Color(0xFF1A1C24)
        else -> Color.White
    }
    val heartActiveColor = when (playerStyle) {
        PlayerStyle.PURE_WHITE_CARD -> if (palette.isDark || palette.isAccentVariant) palette.accent else LandscapeSakuraPink
        else -> if (palette.isDark || palette.isAccentVariant) playerAccent else Color(0xFFFF4655)
    }
    val isWhiteCard = playerStyle == PlayerStyle.PURE_WHITE_CARD
    val chromeAlpha = if (isWhiteCard) 0.95f else 0.72f
    val chromeIconColor = (if (isLightSkin) Color(0xFF22252E) else Color.White).copy(alpha = chromeAlpha)
    val chromeTop = if (isWhiteCard) 10.dp else 2.dp

    // Continuous smooth rotation for vinyl skins (VINYL_DISC / WHITE_VINYL) — pauses cleanly without snapping!
    var vinylRotation by remember(track.uniqueKey) { mutableFloatStateOf(0f) }
    LaunchedEffect(state.isPlaying, playerStyle, track.uniqueKey) {
        if (state.isPlaying && (playerStyle == PlayerStyle.VINYL_DISC || playerStyle == PlayerStyle.WHITE_VINYL)) {
            var lastNanos = 0L
            while (isActive) {
                withFrameNanos { frameNanos ->
                    if (lastNanos != 0L) {
                        val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.08f)
                        vinylRotation = (vinylRotation + dtSec * 22f) % 360f
                    }
                    lastNanos = frameNanos
                }
            }
        }
    }

    val artScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1f else 0.98f,
        animationSpec = BiliPureMotion.sheetSpring(),
        label = "landArtScale",
    )

    // Unified Lyrics synchronization (O(log N) binary search, -1 before first line, no fake scroll on plain text)
    val doc = state.lyricsDocument
    val lines = doc?.lines.orEmpty()
    val isSynced = doc?.isSynced == true
    val activeIdx by rememberActiveLyricIndex(doc, positionFlow)
    val lyricsLoading = state.isLyricsLoading || state.isAiRecognizingLyrics
    val showTimedLyrics = !lyricsLoading && lines.isNotEmpty()
    val lyricListState = remember(track.uniqueKey) { LazyListState() }
    val (pauseAutoScroll, resumeAutoScroll) = rememberLyricAutoScrollPaused(lyricListState)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .displayCutoutPadding(),
    ) {
        val compact = maxHeight < 280.dp || maxWidth < 560.dp
        val narrow = maxWidth < 640.dp
        val horizontalPadding = if (narrow) 28.dp else 44.dp
        val columnGap = if (narrow) 20.dp else 32.dp
        val progressScale = 0.9f
        val rightPanelWidth = if (narrow) 0.90f else 0.84f
        val rightPanelInset = if (compact) 4.dp else 8.dp
        val activeLyricSize = if (compact) 23.sp else 29.sp
        val secondaryLyricSize = if (compact) 17.sp else 21.sp
        val activeLyricLineHeight = if (compact) 28.sp else 36.sp
        val secondaryLyricLineHeight = if (compact) 22.sp else 27.sp
        val activeTranslationSize = if (compact) 14.sp else 17.sp
        val secondaryTranslationSize = if (compact) 12.sp else 14.sp

        // Soft sakura warmth corner tint ONLY for PURE_WHITE_CARD landscape
        if (playerStyle == PlayerStyle.PURE_WHITE_CARD) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(if (palette.isDark || palette.isAccentVariant) palette.accent.copy(alpha = 0.10f) else Color(0x38FFE3EF), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.14f),
                        radius = size.height * 0.72f,
                    ),
                    radius = size.height * 0.72f,
                    center = Offset(size.width * 0.88f, size.height * 0.14f),
                )
            }
        }

        if (playerStyle == PlayerStyle.PURE_WHITE_CARD && sakuraEnabled) {
            SakuraFallingPetals(Modifier.matchParentSize())
        }
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalPadding)
                .padding(top = if (compact) 2.dp else 4.dp, bottom = if (compact) 10.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(columnGap),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(0.48f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                val artworkSize = minOf(maxWidth, maxHeight * 0.99f)
                when (playerStyle) {
                    PlayerStyle.VINYL_DISC, PlayerStyle.WHITE_VINYL -> LandscapeVinylDiscHero(
                        coverUrl = track.coverUrl,
                        rotationDeg = vinylRotation,
                        isWhiteVinyl = playerStyle == PlayerStyle.WHITE_VINYL,
                        diameter = artworkSize,
                    )
                    PlayerStyle.PURE_WHITE_CARD -> {
                        val cornerRadius = if (isWhiteCard) 22.dp else 24.dp
                        val shape = RoundedCornerShape(cornerRadius)
                        val shadowColor = if (isWhiteCard) Color(0x20111216) else Color(0x70000000)
                        Box(
                            modifier = Modifier
                                .size(if (isWhiteCard) artworkSize * 0.94f else artworkSize)
                                .graphicsLayer {
                                    scaleX = artScale
                                    scaleY = artScale
                                }
                                .shadow(
                                    elevation = if (isWhiteCard) 12.dp else 20.dp,
                                    shape = shape,
                                    ambientColor = shadowColor,
                                    spotColor = shadowColor,
                                )
                                .clip(shape),
                        ) {
                            CoverArtwork(
                                url = track.coverUrl,
                                cornerRadius = cornerRadius,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }

            // Align track details, lyrics and playback controls.
            Column(
                modifier = Modifier
                    .weight(0.52f)
                    .fillMaxHeight()
                    .padding(top = 2.dp, bottom = rightPanelInset, end = if (narrow) 18.dp else 0.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                val displayTitle = track.effectiveTitle(cleanTitleEnabled)
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth(rightPanelWidth)
                        .weight(1f)
                        .padding(bottom = 4.dp),
                ) {
                    // Unified centered scrolling (~49% vertical center using actual measured lyric heights)
                    val viewportHeightPx = with(LocalDensity.current) { maxHeight.roundToPx() }
                    UnifiedLyricCenterScrollEffect(
                        listState = lyricListState,
                        lines = lines,
                        activeIndex = activeIdx,
                        isSynced = isSynced,
                        viewportHeightPx = viewportHeightPx,
                        pauseAutoScroll = pauseAutoScroll,
                        documentKey = "${track.uniqueKey}_${doc?.sourceId.orEmpty()}",
                        headerItemCount = 1,
                        centerFraction = 0.49f,
                    )

                    LazyColumn(
                        state = lyricListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                val fadeHeight = minOf(14.dp.toPx(), size.height * 0.16f)
                                if (fadeHeight > 0f) {
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, Color.Black),
                                            startY = 0f,
                                            endY = fadeHeight,
                                        ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(Color.Black, Color.Transparent),
                                            startY = size.height - fadeHeight,
                                            endY = size.height,
                                        ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                }
                            },
                        contentPadding = PaddingValues(
                            top = if (showTimedLyrics) (maxHeight * 0.14f).coerceAtLeast(8.dp) else 4.dp,
                            bottom = if (showTimedLyrics) (maxHeight * 0.48f).coerceAtLeast(48.dp) else 0.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 10.dp),
                    ) {
                        item(key = "track-info") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = displayTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = if (compact) 19.sp else 24.sp,
                                        lineHeight = if (compact) 24.sp else 30.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = titleColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = track.artist.ifBlank { tr("哔哩哔哩音乐", "Bilibili Music") },
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = if (compact) 13.sp else 16.sp,
                                        fontWeight = FontWeight.Normal,
                                    ),
                                    color = artistColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(enabled = track.artistMid > 0L || track.bvid.isNotBlank()) {
                                            val act = context.findLandscapeHostActivity()
                                            if (act != null && act.requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
                                                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                            }
                                            onOpenArtist()
                                        },
                                )
                            }
                        }
                        when {
                            lyricsLoading -> item(key = "lyrics-loading") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    SpinningRefreshArrow(
                                        spinning = true,
                                        iconSize = 18.dp,
                                        tint = activeLyricColor,
                                    )
                                    Text(
                                        text = tr("正在同步歌词…", "Syncing lyrics…"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = artistColor,
                                    )
                                }
                            }
                            !showTimedLyrics -> item(key = "lyrics-empty") {
                                Text(
                                    text = tr("纯音乐或暂无同步歌词", "Instrumental or no synced lyrics"),
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = if (compact) 17.sp else 21.sp),
                                    color = artistColor,
                                )
                            }
                            else -> {
                                itemsIndexed(lines) { idx, line ->
                                    val isCurrent = idx == activeIdx && isSynced
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = isSynced && line.timeMs >= 0L) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val seekMs = LyricsTimeline.mapLyricTimeToPlaybackMs(
                                                    lyricTimeMs = line.timeMs,
                                                    offsetMs = doc?.effectiveOffsetMs ?: 0L,
                                                    timeScale = doc?.timeScale ?: 1.0,
                                                )
                                                onSeekTo(seekMs)
                                                resumeAutoScroll()
                                            }
                                            .padding(vertical = 1.dp),
                                    ) {
                                        Text(
                                            text = line.text,
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontSize = if (isCurrent) activeLyricSize else secondaryLyricSize,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                                platformStyle = PlatformTextStyle(includeFontPadding = true),
                                                lineHeight = if (isCurrent) activeLyricLineHeight else secondaryLyricLineHeight,
                                            ),
                                            color = if (isCurrent) activeLyricColor else inactiveLyricColor,
                                            maxLines = if (compact || !isCurrent) 1 else 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val trans = line.translation
                                        if (state.showLyricTranslation && !trans.isNullOrBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = trans,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontSize = if (isCurrent) activeTranslationSize else secondaryTranslationSize,
                                                    platformStyle = PlatformTextStyle(includeFontPadding = true),
                                                ),
                                                color = if (isCurrent) activeLyricColor.copy(alpha = 0.72f) else inactiveLyricColor.copy(alpha = 0.7f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // A slim rail still has a larger touch area for scrubbing.
                Column(
                    modifier = Modifier.fillMaxWidth(rightPanelWidth),
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (compact) 23.dp else 27.dp)
                            .pointerInput(durationMs, hapticConfig.seekUniformEnabled) {
                                detectTapGestures { offset ->
                                    val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    seekHaptic.onTap(f, hapticConfig.seekUniformEnabled)
                                    onSeekTo((f * durationMs).toLong())
                                }
                            }
                            .pointerInput(durationMs, hapticConfig.seekUniformEnabled) {
                                detectHorizontalDragGestures(
                                    onDragStart = { offset ->
                                        isScrubbing = true
                                        val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        scrubFraction = f
                                        seekHaptic.onStart(f, hapticConfig.seekUniformEnabled)
                                    },
                                    onHorizontalDrag = { change, _ ->
                                        change.consume()
                                        val f = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        scrubFraction = f
                                        seekHaptic.onMove(f, hapticConfig.seekUniformEnabled)
                                    },
                                    onDragEnd = {
                                        onSeekTo((scrubFraction * durationMs).toLong())
                                        isScrubbing = false
                                        seekHaptic.reset()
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
                            val trackH = (2.5.dp * progressScale).toPx()
                            val cy = size.height / 2f
                            val fillW = (size.width * displayFraction).coerceIn(0f, size.width)
                            // Background rail
                            drawRoundRect(
                                color = trackBgColor,
                                topLeft = Offset(0f, cy - trackH / 2f),
                                size = Size(size.width, trackH),
                                cornerRadius = CornerRadius(trackH, trackH),
                            )
                            // Active played rail
                            if (fillW > 0f) {
                                drawRoundRect(
                                    color = trackFillColor,
                                    topLeft = Offset(0f, cy - trackH / 2f),
                                    size = Size(fillW, trackH),
                                    cornerRadius = CornerRadius(trackH, trackH),
                                )
                            }
                            // Crisp circular thumb dot
                            val thumbR = ((if (isScrubbing) 5.dp else 4.dp) * progressScale).toPx()
                            drawCircle(
                                color = thumbColor,
                                radius = thumbR,
                                center = Offset(fillW.coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR)), cy),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = Formatters.formatTimeMs(displayPosMs),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = (if (compact) 10.sp else 11.sp) * progressScale),
                            color = artistColor.copy(alpha = 0.72f),
                        )
                        Text(
                            text = Formatters.formatTimeMs(durationMs),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = (if (compact) 10.sp else 11.sp) * progressScale),
                            color = artistColor.copy(alpha = 0.72f),
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))

                // Make play/pause the primary control.
                Row(
                    modifier = Modifier.fillMaxWidth(rightPanelWidth),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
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
                            tint = controlPrimary,
                            modifier = Modifier.size(if (compact) 28.dp else 34.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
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
                                iconSize = 24.dp,
                                tint = playIconTint,
                            )
                        } else {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = tr("播放/暂停", "Play/Pause"),
                                tint = playIconTint,
                                modifier = Modifier.size(if (compact) 38.dp else 44.dp),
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
                            tint = controlPrimary,
                            modifier = Modifier.size(if (compact) 28.dp else 34.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .pressableScale()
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
                            activeTint = heartActiveColor,
                            inactiveTint = controlPrimary.copy(alpha = 0.72f),
                            contentDescription = tr("收藏", "Favorite"),
                            iconSize = if (compact) 26.dp else 30.dp,
                            itemKey = track.uniqueKey,
                            tiltDegrees = -14f,
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = chromeTop)
                .size(48.dp)
                .pressableScale()
                .clip(CircleShape)
                .clickable {
                    val act = context.findLandscapeHostActivity()
                    if (act != null) {
                        // Always return directly to the portrait Now Playing screen (never collapse to Home)
                        act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    } else {
                        onCollapse()
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = tr("退出横屏", "Exit Landscape"),
                tint = chromeIconColor,
                modifier = Modifier.size(if (isWhiteCard) 32.dp else 28.dp),
            )
        }
    }
}

/**
 * Spinning Vinyl Disc Hero (supports both Classic Dark Obsidian Vinyl matching user's reference
 * and Matte Pure-White Pearl Vinyl).
 */
@Composable
private fun LandscapeVinylDiscHero(
    coverUrl: String,
    rotationDeg: Float,
    isWhiteVinyl: Boolean,
    diameter: Dp,
) {
    Box(
        modifier = Modifier.size(diameter),
        contentAlignment = Alignment.Center,
    ) {
        // Subtle atmospheric outer translucent ring halo (matches user's reference screenshot!)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.minDimension / 2f
            drawCircle(
                color = if (isWhiteVinyl) Color(0xFF111216).copy(alpha = 0.045f) else Color.White.copy(alpha = 0.08f),
                radius = r,
                center = c,
            )
        }

        // Rotating Vinyl Platter + Grooves + Centered Circular Album Art
        Box(
            modifier = Modifier
                .fillMaxSize(0.95f)
                .graphicsLayer {
                    rotationZ = rotationDeg
                }
                .shadow(
                    elevation = if (isWhiteVinyl) 14.dp else 22.dp,
                    shape = CircleShape,
                    ambientColor = if (isWhiteVinyl) Color(0x1A111216) else Color.Black.copy(alpha = 0.55f),
                    spotColor = if (isWhiteVinyl) Color(0x14111216) else Color.Black.copy(alpha = 0.55f),
                )
                .clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension / 2f
                if (isWhiteVinyl) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFFFFF),
                                Color(0xFFF3F5F9),
                                Color(0xFFE7EBF2),
                                Color(0xFFDCE1EA),
                            ),
                            center = Offset(size.width * 0.38f, size.height * 0.34f),
                            radius = maxR * 1.15f,
                        ),
                        radius = maxR,
                        center = c,
                    )
                    listOf(0.95f, 0.90f, 0.85f, 0.80f, 0.75f, 0.70f).forEach { frac ->
                        drawCircle(
                            color = Color(0xFF111216).copy(alpha = 0.055f),
                            radius = maxR * frac,
                            center = c,
                            style = Stroke(width = 0.8.dp.toPx()),
                        )
                    }
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f),
                        radius = maxR - 0.8.dp.toPx(),
                        center = c,
                        style = Stroke(width = 1.2.dp.toPx()),
                    )
                } else {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color(0xFF0A0B0E),
                                Color(0xFF262A34),
                                Color(0xFF0B0C10),
                                Color(0xFF1E222B),
                                Color(0xFF0A0B0E),
                            ),
                            center = c,
                        ),
                        radius = maxR,
                        center = c,
                    )
                    listOf(0.95f, 0.90f, 0.85f, 0.80f, 0.75f, 0.70f).forEach { frac ->
                        drawCircle(
                            color = Color.White.copy(alpha = 0.055f),
                            radius = maxR * frac,
                            center = c,
                            style = Stroke(width = 0.8.dp.toPx()),
                        )
                    }
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.85f),
                        radius = maxR - 0.8.dp.toPx(),
                        center = c,
                        style = Stroke(width = 1.4.dp.toPx()),
                    )
                }
            }

            // Large centered circular album cover (66% of disc diameter — matches reference proportion!)
            CoverArtwork(
                url = coverUrl,
                cornerRadius = 180.dp,
                modifier = Modifier
                    .fillMaxSize(0.66f)
                    .clip(CircleShape),
            )
        }
    }
}

private tailrec fun Context.findLandscapeHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findLandscapeHostActivity()
    else -> null
}
