package com.bilipure.music.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.view.TextureView
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import coil.compose.AsyncImage
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.network.BiliHttpClient
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.BiliComment
import com.bilipure.music.domain.model.BiliDanmakuItem
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.BiliVideoQualityOption
import com.bilipure.music.domain.model.CommentSortMode
import com.bilipure.music.domain.model.Track
import com.bilipure.music.domain.model.VideoAspectMode
import com.bilipure.music.ui.components.BiliDanmakuOverlay
import com.bilipure.music.ui.components.BiliLikeBurstIcon
import com.bilipure.music.ui.components.DanmakuSettingsContent
import com.bilipure.music.ui.components.VideoAspectRatioContent
import com.bilipure.music.ui.components.VideoCommentsSheet
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * YouTube Mobile Watch-Page Style Native Bilibili Video Player:
 * - Top: Edge-to-edge 16:9 Media3 ExoPlayer (DASH Video+Audio MergingMediaSource or MP4 fallback),
 *   with tap controls, quality switch, speed toggle, +/-10s skip, scrubber & landscape fullscreen.
 * - Bottom: Rounded white sheet matching YouTube's watch layout:
 *   Title -> `@UP · 赞 · 观看 · 时间 · 更多` -> UP Avatar + Black 「关注」 Pill + Like/Audio/Share/Save/`···`
 *   -> Compact Comments Preview Card (tapping opens full Bilibili CommentsSheet!)
 *   -> Related Bilibili Videos feed underneath (tap any video to switch seamlessly).
 */
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LittleTvPlayerScreen(
    initialVideo: BiliVideoItem,
    biliHttp: BiliHttpClient,
    biliApi: BiliApiService,
    preferences: AppPreferences,
    onPauseBackgroundMusic: () -> Unit,
    onPlayAudioOnly: (Track) -> Unit,
    onOpenAuthorProfile: (Long) -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val hostActivity = remember(context) { context.findLittleTvActivity() }

    val aspectMode by preferences.videoAspectMode.collectAsState()
    val danmakuConfig by preferences.danmakuConfig.collectAsState()

    val pageBg = if (palette.isDark) palette.bgCanvas else Color.White
    val biliPink = Color(0xFFFB7299)

    var video by remember(initialVideo.bvid) { mutableStateOf(initialVideo) }
    var qualityOptions by remember { mutableStateOf<List<BiliVideoQualityOption>>(emptyList()) }
    var activeQualityIdx by remember { mutableIntStateOf(0) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }

    // Detected intrinsic video dimensions & aspect ratio (fixes landscape horizontal stretching!)
    var videoWidthPx by remember { mutableIntStateOf(0) }
    var videoHeightPx by remember { mutableIntStateOf(0) }
    var videoNaturalRatio by remember { mutableFloatStateOf(16f / 9f) }

    // Loaded Bilibili Danmaku for current cid
    var danmakuList by remember { mutableStateOf<List<BiliDanmakuItem>>(emptyList()) }

    var isResolving by remember { mutableStateOf(true) }
    var streamError by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf((initialVideo.durationSec * 1000L).coerceAtLeast(0L)) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderDragFraction by remember { mutableFloatStateOf(0f) }

    var showControls by remember { mutableStateOf(true) }
    var expandDesc by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showAspectSheet by remember { mutableStateOf(false) }
    var showDanmakuSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showCommentsSheet by remember { mutableStateOf(false) }

    var previewComment by remember { mutableStateOf<BiliComment?>(null) }
    var totalComments by remember { mutableLongStateOf(initialVideo.replyCount) }
    var relatedVideos by remember { mutableStateOf<List<BiliVideoItem>>(emptyList()) }
    var isLiking by remember { mutableStateOf(false) }
    var isSavingFav by remember { mutableStateOf(false) }
    var isFollowing by remember { mutableStateOf(false) }

    // Pause Lite Music background player as soon as Little TV video player opens
    LaunchedEffect(Unit) {
        onPauseBackgroundMusic()
    }

    // Dedicated ExoPlayer with Bilibili OkHttp Referer + Cookie DataSource
    val dataSourceFactory = remember(biliHttp) {
        OkHttpDataSource.Factory(biliHttp.mediaClient)
    }
    val exoPlayer = remember(context) {
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        ExoPlayer.Builder(context)
            .setAudioAttributes(attrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

    // Keep screen awake while watching video & clean up orientation/player on exit
    DisposableEffect(hostActivity, exoPlayer) {
        hostActivity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY && exoPlayer.duration > 0L) {
                    durationMs = exoPlayer.duration
                }
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidthPx = videoSize.width
                    videoHeightPx = videoSize.height
                    val par = if (videoSize.pixelWidthHeightRatio > 0f) videoSize.pixelWidthHeightRatio else 1f
                    videoNaturalRatio = ((videoSize.width.toFloat() * par) / videoSize.height.toFloat()).coerceIn(0.3f, 4f)
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                streamError = "视频流播放失败（${error.errorCodeName}），可切换清晰度重试"
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
            hostActivity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            hostActivity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                WindowCompat.getInsetsController(act.window, act.window.decorView).apply {
                    show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }

    // Immersive system bars in landscape fullscreen
    LaunchedEffect(isLandscape, hostActivity) {
        val act = hostActivity ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
        if (isLandscape) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    fun prepareOption(opt: BiliVideoQualityOption, seekPositionMs: Long = 0L) {
        streamError = null
        isBuffering = true
        val mediaSource = if (opt.isMuxedDurl || opt.audioUrl.isBlank()) {
            ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(opt.videoUrl))
        } else {
            val vSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(opt.videoUrl))
            val aSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(opt.audioUrl))
            MergingMediaSource(true, vSource, aSource)
        }
        exoPlayer.setMediaSource(mediaSource)
        exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
        exoPlayer.prepare()
        if (seekPositionMs > 0L) {
            exoPlayer.seekTo(seekPositionMs)
        }
        exoPlayer.playWhenReady = true
    }

    // Load video detail, DASH streams, preview comment & related videos whenever bvid changes
    LaunchedEffect(video.bvid) {
        isResolving = true
        streamError = null
        qualityOptions = emptyList()
        danmakuList = emptyList()
        videoWidthPx = 0
        videoHeightPx = 0
        videoNaturalRatio = 16f / 9f
        previewComment = null
        expandDesc = false
        positionMs = 0L
        durationMs = (video.durationSec * 1000L).coerceAtLeast(0L)
        onPauseBackgroundMusic()

        val metaJob = launch {
            runCatching { biliApi.getVideoWatchMeta(video.bvid) }.onSuccess { full ->
                video = full
                totalComments = full.replyCount
                if (full.durationSec > 0 && durationMs <= 0L) {
                    durationMs = full.durationSec * 1000L
                }
                if (full.aid > 0L) {
                    runCatching {
                        biliApi.getVideoComments(aid = full.aid, bvid = full.bvid, page = 1, sortMode = CommentSortMode.HOT)
                    }.onSuccess { pageRes ->
                        previewComment = pageRes.comments.firstOrNull()
                        if (pageRes.totalCount > 0L) totalComments = pageRes.totalCount
                    }
                }
            }
        }
        val relatedJob = launch {
            runCatching { biliApi.getRelatedVideos(video.bvid) }.onSuccess { rel ->
                relatedVideos = rel.filterNot { it.bvid == video.bvid }.take(18)
                val enriched = runCatching { biliApi.enrichVideoAuthors(relatedVideos) }.getOrDefault(relatedVideos)
                relatedVideos = enriched
            }
        }

        val streamRes = runCatching {
            biliApi.resolveVideoStreams(bvid = video.bvid, cid = video.cid, preferredQn = 80)
        }
        streamRes.onSuccess { playRes ->
            if (video.cid <= 0L && playRes.cid > 0L) {
                video = video.copy(cid = playRes.cid)
            }
            qualityOptions = playRes.options
            activeQualityIdx = playRes.activeIndex.coerceIn(0, playRes.options.lastIndex)
            prepareOption(playRes.options[activeQualityIdx], seekPositionMs = 0L)
        }.onFailure { err ->
            streamError = err.message ?: "视频地址解析失败"
            isBuffering = false
        }
        isResolving = false
        metaJob.join()
        relatedJob.join()
    }

    // Fetch real Bilibili Danmaku as soon as cid is resolved for the active video
    LaunchedEffect(video.bvid, video.cid) {
        val cid = video.cid
        if (cid > 0L) {
            danmakuList = runCatching { biliApi.getVideoDanmaku(cid) }.getOrDefault(emptyList())
        }
    }

    // Progress ticker + auto-hide overlay controls after 3.5s while playing
    LaunchedEffect(exoPlayer) {
        while (isActive) {
            if (!isDraggingSlider) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                val d = exoPlayer.duration
                if (d > 0L) durationMs = d
            }
            delay(350L)
        }
    }
    LaunchedEffect(showControls, isPlaying, isDraggingSlider, showDanmakuSheet, showAspectSheet, showQualitySheet) {
        if (showControls && isPlaying && !isDraggingSlider && !showDanmakuSheet && !showAspectSheet && !showQualitySheet) {
            delay(3600L)
            showControls = false
        }
    }

    BackHandler {
        when {
            showDanmakuSheet -> showDanmakuSheet = false
            showAspectSheet -> showAspectSheet = false
            showQualitySheet -> showQualitySheet = false
            isLandscape -> hostActivity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else -> onBack()
        }
    }

    val currentQualityLabel = qualityOptions.getOrNull(activeQualityIdx)?.label ?: "1080P"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // 1. Top Native 16:9 (or Fullscreen Landscape) Video Player with True Aspect-Ratio Engine + Danmaku
        Box(
            modifier = Modifier
                .then(
                    if (isLandscape) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .aspectRatio(16f / 9f)
                    }
                )
                .background(Color.Black)
                .clipToBounds()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    if (isLandscape && (showDanmakuSheet || showAspectSheet || showQualitySheet)) {
                        showDanmakuSheet = false
                        showAspectSheet = false
                        showQualitySheet = false
                    } else {
                        showControls = !showControls
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            // True aspect-ratio TextureView container (respects clipToBounds for CROP, never flattens/stretches in FIT!)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds(),
                contentAlignment = Alignment.Center,
            ) {
                val containerW = maxWidth
                val containerH = maxHeight
                val containerRatio = if (containerH.value > 0f) containerW.value / containerH.value else (16f / 9f)
                val naturalRatio = videoNaturalRatio.coerceIn(0.3f, 4f)
                val (targetW, targetH) = remember(containerW, containerH, naturalRatio, aspectMode) {
                    when (aspectMode) {
                        VideoAspectMode.FIT -> {
                            if (containerRatio > naturalRatio) {
                                (containerH * naturalRatio) to containerH
                            } else {
                                containerW to (containerW / naturalRatio)
                            }
                        }
                        VideoAspectMode.CROP -> {
                            if (containerRatio > naturalRatio) {
                                containerW to (containerW / naturalRatio)
                            } else {
                                (containerH * naturalRatio) to containerH
                            }
                        }
                        VideoAspectMode.FILL -> containerW to containerH
                        VideoAspectMode.RATIO_16_9 -> {
                            val r = 16f / 9f
                            if (containerRatio > r) (containerH * r) to containerH else containerW to (containerW / r)
                        }
                        VideoAspectMode.RATIO_4_3 -> {
                            val r = 4f / 3f
                            if (containerRatio > r) (containerH * r) to containerH else containerW to (containerW / r)
                        }
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            keepScreenOn = true
                            exoPlayer.setVideoTextureView(this)
                        }
                    },
                    update = { tv ->
                        exoPlayer.setVideoTextureView(tv)
                    },
                    onRelease = { tv ->
                        exoPlayer.clearVideoTextureView(tv)
                    },
                    modifier = Modifier.requiredSize(width = targetW, height = targetH),
                )
            }

            // Live Bilibili Danmaku Layer (frame-synced to ExoPlayer clock, sits cleanly above video & below controls)
            BiliDanmakuOverlay(
                danmakus = danmakuList,
                positionProvider = { exoPlayer.currentPosition.coerceAtLeast(0L) },
                isPlaying = isPlaying,
                config = danmakuConfig,
                isLandscape = isLandscape,
                modifier = Modifier.fillMaxSize(),
            )

            // Loading / Error states
            if ((isResolving || isBuffering) && streamError == null) {
                CircularProgressIndicator(
                    color = biliPink,
                    strokeWidth = 2.6.dp,
                    modifier = Modifier.size(34.dp),
                )
            }
            if (streamError != null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 24.dp),
                ) {
                    Text(
                        text = streamError.orEmpty(),
                        color = Color.White,
                        fontSize = 13.sp,
                        maxLines = 2,
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(biliPink)
                            .clickable {
                                val opt = qualityOptions.getOrNull(activeQualityIdx)
                                if (opt != null) {
                                    prepareOption(opt, seekPositionMs = positionMs)
                                } else {
                                    val bv = video.bvid
                                    video = video.copy(bvid = bv)
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Text("重试播放", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Interactive Video Controls Overlay
            androidx.compose.animation.AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0x99000000),
                                    Color(0x28000000),
                                    Color(0xB3000000),
                                )
                            )
                        ),
                ) {
                    // Top overlay row: Back + (Fullscreen title) + Quality + Speed + Audio-only
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        if (isLandscape) {
                                            hostActivity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                        } else {
                                            onBack()
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "返回",
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                            if (isLandscape) {
                                Text(
                                    text = video.title,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            // Danmaku On/Off Toggle pill (`弹` with Bilibili pink active state & crisp slash when OFF)
                            Box(
                                modifier = Modifier
                                    .height(27.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (danmakuConfig.enabled) biliPink.copy(alpha = 0.28f) else Color(0x55000000))
                                    .border(
                                        width = if (danmakuConfig.enabled) 0.8.dp else 0.dp,
                                        color = if (danmakuConfig.enabled) biliPink else Color.Transparent,
                                        shape = RoundedCornerShape(6.dp),
                                    )
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val nextEnabled = !danmakuConfig.enabled
                                        preferences.updateDanmakuConfig(danmakuConfig.copy(enabled = nextEnabled))
                                        Toast.makeText(
                                            context,
                                            if (nextEnabled) "弹幕已开启" else "弹幕已关闭",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                    .padding(horizontal = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "弹",
                                    color = if (danmakuConfig.enabled) biliPink else Color.White.copy(alpha = 0.72f),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (!danmakuConfig.enabled) {
                                    Canvas(modifier = Modifier.size(16.dp)) {
                                        drawLine(
                                            color = Color.White.copy(alpha = 0.82f),
                                            start = Offset(2f, size.height - 2f),
                                            end = Offset(size.width - 2f, 2f),
                                            strokeWidth = 2.6f,
                                            cap = StrokeCap.Round,
                                        )
                                    }
                                }
                            }

                            // Danmaku Settings button (opens Bilibili-style Danmaku control panel)
                            Box(
                                modifier = Modifier
                                    .size(27.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x55000000))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showAspectSheet = false
                                        showQualitySheet = false
                                        showDanmakuSheet = true
                                        if (isLandscape) showControls = false
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = "弹幕设置",
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp),
                                )
                            }

                            // Video Aspect Ratio adjustment pill (`适应` / `铺满` / `拉伸` / `16:9` / `4:3`)
                            Box(
                                modifier = Modifier
                                    .height(27.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (aspectMode != VideoAspectMode.FIT) biliPink.copy(alpha = 0.28f) else Color(0x55000000))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showDanmakuSheet = false
                                        showQualitySheet = false
                                        showAspectSheet = true
                                        if (isLandscape) showControls = false
                                    }
                                    .padding(horizontal = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = aspectMode.label,
                                    color = if (aspectMode != VideoAspectMode.FIT) biliPink else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            // Quality chip
                            if (qualityOptions.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .height(27.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0x55000000))
                                        .clickable {
                                            showDanmakuSheet = false
                                            showAspectSheet = false
                                            showQualitySheet = true
                                            if (isLandscape) showControls = false
                                        }
                                        .padding(horizontal = 7.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = currentQualityLabel,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            // Speed toggle chip
                            Box(
                                modifier = Modifier
                                    .height(27.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x55000000))
                                    .clickable {
                                        val speeds = listOf(1.0f, 1.25f, 1.5f, 2.0f, 0.75f)
                                        val next = speeds[(speeds.indexOf(playbackSpeed) + 1) % speeds.size]
                                        playbackSpeed = next
                                        exoPlayer.playbackParameters = PlaybackParameters(next)
                                    }
                                    .padding(horizontal = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${playbackSpeed}x",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            // Switch to Audio-Only in Lite Music
                            Box(
                                modifier = Modifier
                                    .size(27.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x55000000))
                                    .clickable {
                                        exoPlayer.pause()
                                        onPlayAudioOnly(video.toAudioTrack())
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Headphones,
                                    contentDescription = "仅听音频",
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }

                    // Center controls: -10s | Play/Pause | +10s
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(30.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(0x40000000))
                                .clickable {
                                    exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Replay10, contentDescription = "后退10秒", tint = Color.White, modifier = Modifier.size(24.dp))
                        }

                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(Color(0x66000000))
                                .clickable {
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "暂停" else "播放",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(0x40000000))
                                .clickable {
                                    val maxDur = exoPlayer.duration.takeIf { it > 0L } ?: durationMs
                                    exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(maxDur))
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Forward10, contentDescription = "前进10秒", tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                    }

                    // Bottom scrubber bar: Time + Red/Pink YouTube Slider + Fullscreen Toggle
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            val displayPos = if (isDraggingSlider) (sliderDragFraction * durationMs).toLong() else positionMs
                            Text(
                                text = "${formatVideoDuration((displayPos / 1000L).toInt())} / ${formatVideoDuration((durationMs / 1000L).toInt())}",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        hostActivity?.requestedOrientation = if (isLandscape) {
                                            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                        } else {
                                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isLandscape) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                    contentDescription = "全屏切换",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        val progress = if (durationMs > 0L) {
                            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        Slider(
                            value = if (isDraggingSlider) sliderDragFraction else progress,
                            onValueChange = { frac ->
                                isDraggingSlider = true
                                sliderDragFraction = frac
                            },
                            onValueChangeFinished = {
                                val target = (sliderDragFraction * durationMs).toLong().coerceAtLeast(0L)
                                exoPlayer.seekTo(target)
                                positionMs = target
                                isDraggingSlider = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = biliPink,
                                activeTrackColor = biliPink,
                                inactiveTrackColor = Color.White.copy(alpha = 0.35f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp),
                        )
                    }
                }
            }

            // Landscape Translucent Right-Side Drawers (Bilibili Mobile Style — live preview while adjusting!)
            androidx.compose.animation.AnimatedVisibility(
                visible = isLandscape && showDanmakuSheet,
                enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(320.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp))
                        .background(Color(0xE014161C))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { /* consume taps inside drawer */ }
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                ) {
                    DanmakuSettingsContent(
                        config = danmakuConfig,
                        danmakuCount = danmakuList.size,
                        darkOverlayStyle = true,
                        onUpdateConfig = { preferences.updateDanmakuConfig(it) },
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isLandscape && showAspectSheet,
                enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(260.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp))
                        .background(Color(0xE014161C))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { /* consume taps inside drawer */ }
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                ) {
                    VideoAspectRatioContent(
                        selectedMode = aspectMode,
                        detectedVideoWidth = videoWidthPx,
                        detectedVideoHeight = videoHeightPx,
                        darkOverlayStyle = true,
                        onSelectMode = { mode ->
                            preferences.setVideoAspectMode(mode)
                            Toast.makeText(context, "画面比例：${mode.label}", Toast.LENGTH_SHORT).show()
                        },
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isLandscape && showQualitySheet,
                enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(240.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp))
                        .background(Color(0xE014161C))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { /* consume taps inside drawer */ }
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("选择画质", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    qualityOptions.forEachIndexed { idx, opt ->
                        val picked = idx == activeQualityIdx
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (picked) biliPink.copy(alpha = 0.22f) else Color(0x18FFFFFF))
                                .clickable {
                                    showQualitySheet = false
                                    if (idx != activeQualityIdx) {
                                        activeQualityIdx = idx
                                        prepareOption(opt, seekPositionMs = exoPlayer.currentPosition)
                                        Toast.makeText(context, "已切换至 ${opt.label}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = opt.label,
                                fontSize = 13.5.sp,
                                fontWeight = if (picked) FontWeight.Bold else FontWeight.Medium,
                                color = if (picked) biliPink else Color.White,
                            )
                            if (picked) {
                                Text("当前", fontSize = 11.5.sp, color = biliPink, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // 2. Portrait Watch Body (Exact YouTube Watch Sheet Layout!)
        if (!isLandscape) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(pageBg)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp),
            ) {
                // Title + Stats + Description
                item(key = "watch_meta") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = video.title,
                            fontSize = 17.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (palette.isDark) palette.textPrimary else Color(0xFF111216),
                            maxLines = if (expandDesc) 6 else 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { expandDesc = !expandDesc },
                        )

                        // `@author · 5.7万 人赞过 · 391万次观看 · 4天前 · 更多`
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val statsLine = buildList {
                                if (video.authorName.isNotBlank()) add("@${video.authorName}")
                                if (video.likeCount > 0L) add("${Formatters.formatPlayCount(video.likeCount)}人赞过")
                                if (video.viewCount > 0L) add("${Formatters.formatPlayCount(video.viewCount)}次观看")
                                val rt = formatVideoPublishTime(video.publishTimeSec)
                                if (rt.isNotBlank()) add(rt)
                            }.joinToString("  ")
                            Text(
                                text = statsLine,
                                fontSize = 12.sp,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (expandDesc) "收起" else "更多",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { expandDesc = !expandDesc }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }

                        if (expandDesc && video.desc.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (palette.isDark) palette.bgElevated else Color(0xFFF4F5F7))
                                    .padding(12.dp),
                            ) {
                                Text(
                                    text = video.desc,
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.5.sp,
                                    color = palette.textSecondary,
                                )
                            }
                        }

                        Spacer(Modifier.height(2.dp))

                        // Creator Avatar + Black 「关注」 Pill (left) + Monochrome Action Icons (right) — exact YouTube Watch Row!
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier.clickable(enabled = video.authorMid > 0L) {
                                        exoPlayer.pause()
                                        onOpenAuthorProfile(video.authorMid)
                                    },
                                ) {
                                    BiliAuthorAvatarWithFrame(
                                        avatarUrl = video.authorAvatar,
                                        pendantUrl = video.authorPendantUrl,
                                        officialType = video.authorOfficialType,
                                        fallbackInitial = video.authorName.take(1).ifBlank { "B" },
                                        avatarSize = 36.dp,
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .height(34.dp)
                                        .pressableScale()
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            if (video.isAuthorFollowed) {
                                                if (palette.isDark) palette.bgElevated else Color(0xFFF0F1F4)
                                            } else {
                                                if (palette.isDark) Color.White else Color(0xFF111216)
                                            }
                                        )
                                        .clickable(enabled = !isFollowing && video.authorMid > 0L) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val next = !video.isAuthorFollowed
                                            val prev = video
                                            video = video.copy(isAuthorFollowed = next)
                                            isFollowing = true
                                            scope.launch {
                                                biliApi.toggleFollowUser(video.authorMid, next)
                                                    .onSuccess {
                                                        Toast.makeText(
                                                            context,
                                                            if (next) "已关注 ${video.authorName}" else "已取消关注",
                                                            Toast.LENGTH_SHORT,
                                                        ).show()
                                                    }
                                                    .onFailure { err ->
                                                        video = prev
                                                        Toast.makeText(context, err.message ?: "关注失败", Toast.LENGTH_SHORT).show()
                                                    }
                                                isFollowing = false
                                            }
                                        }
                                        .padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (video.isAuthorFollowed) "已关注" else "关注",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (video.isAuthorFollowed) {
                                            palette.textSecondary
                                        } else {
                                            if (palette.isDark) Color(0xFF111216) else Color.White
                                        },
                                    )
                                }
                            }

                            // Action Icons Row: Like | Audio-Only | Share | Favorite | More
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                // Like with BiliLikeBurstIcon
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) {
                                            if (isLiking) return@clickable
                                            val prev = video
                                            val nextLiked = !prev.isLiked
                                            val nextCnt = (prev.likeCount + if (nextLiked) 1L else -1L).coerceAtLeast(0L)
                                            video = prev.copy(isLiked = nextLiked, likeCount = nextCnt)
                                            isLiking = true
                                            scope.launch {
                                                biliApi.toggleVideoLike(prev.bvid, nextLiked)
                                                    .onFailure { err ->
                                                        video = prev
                                                        Toast.makeText(context, err.message ?: "点赞失败", Toast.LENGTH_SHORT).show()
                                                    }
                                                isLiking = false
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    BiliLikeBurstIcon(
                                        liked = video.isLiked,
                                        activeIcon = Icons.Rounded.ThumbUp,
                                        inactiveIcon = Icons.Outlined.ThumbUp,
                                        activeTint = biliPink,
                                        inactiveTint = palette.textPrimary,
                                        contentDescription = "点赞",
                                        iconSize = 21.dp,
                                        itemKey = video.bvid,
                                        tiltDegrees = -18f,
                                    )
                                }

                                // Listen Audio Only in Lite Music
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            exoPlayer.pause()
                                            onPlayAudioOnly(video.toAudioTrack())
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Headphones,
                                        contentDescription = "仅听音频",
                                        tint = palette.textPrimary,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }

                                // Share
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val send = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, "${video.title}\nhttps://www.bilibili.com/video/${video.bvid}")
                                            }
                                            context.startActivity(Intent.createChooser(send, "分享视频"))
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = "分享",
                                        tint = palette.textPrimary,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }

                                // Favorite (Bookmark icon matching YouTube screenshot!)
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            if (isSavingFav || video.aid <= 0L) return@clickable
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val prev = video
                                            val nextFav = !prev.isFavorited
                                            video = prev.copy(isFavorited = nextFav)
                                            isSavingFav = true
                                            scope.launch {
                                                biliApi.toggleVideoFavorite(prev.aid, nextFav)
                                                    .onSuccess {
                                                        Toast.makeText(
                                                            context,
                                                            if (nextFav) "已收藏至 B 站默认收藏夹" else "已取消 B 站收藏",
                                                            Toast.LENGTH_SHORT,
                                                        ).show()
                                                    }
                                                    .onFailure { err ->
                                                        video = prev
                                                        Toast.makeText(context, err.message ?: "收藏失败", Toast.LENGTH_SHORT).show()
                                                    }
                                                isSavingFav = false
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (video.isFavorited) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                                        contentDescription = "收藏",
                                        tint = if (video.isFavorited) biliPink else palette.textPrimary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }

                                // More (`···`)
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .clickable { showMoreSheet = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreHoriz,
                                        contentDescription = "更多",
                                        tint = palette.textPrimary,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                            }
                        }

                        // Compact YouTube Comments Preview Card (taps straight into full CommentsSheet!)
                        Spacer(Modifier.height(4.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (palette.isDark) palette.bgElevated else Color(0xFFF3F4F6))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showCommentsSheet = true
                                }
                                .padding(horizontal = 13.dp, vertical = 11.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "评论",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary,
                                )
                                if (totalComments > 0L) {
                                    Text(
                                        text = Formatters.formatPlayCount(totalComments),
                                        fontSize = 12.5.sp,
                                        color = palette.textSecondary,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                val pc = previewComment
                                if (pc != null && pc.userAvatar.isNotBlank()) {
                                    AsyncImage(
                                        model = pc.userAvatar,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(palette.bgSurface),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(palette.accentSoft),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "评",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = biliPink,
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(50))
                                        .background(if (palette.isDark) palette.bgSurface else Color(0xFFE7E9EE))
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = pc?.message?.replace("\n", " ") ?: "查看或发表 B 站评论…",
                                        fontSize = 12.5.sp,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                    }
                }

                // Related Videos Feed Underneath (Rounded 12.dp 16:9 YouTube cards!)
                items(relatedVideos, key = { "rel_${it.bvid}" }) { rel ->
                    YouTubeStyleVideoCard(
                        video = rel,
                        edgeToEdge = false,
                        onClick = { video = rel },
                        onMoreClick = null,
                    )
                }
            }
        }
    }

    // Portrait Quality Picker Sheet
    if (!isLandscape && showQualitySheet) {
        ModalBottomSheet(
            onDismissRequest = { showQualitySheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("选择画质", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                Spacer(Modifier.height(4.dp))
                qualityOptions.forEachIndexed { idx, opt ->
                    val picked = idx == activeQualityIdx
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (picked) palette.accentSoft else Color.Transparent)
                            .clickable {
                                showQualitySheet = false
                                if (idx != activeQualityIdx) {
                                    activeQualityIdx = idx
                                    prepareOption(opt, seekPositionMs = exoPlayer.currentPosition)
                                    Toast.makeText(context, "已切换至 ${opt.label}", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = opt.label,
                            fontSize = 14.5.sp,
                            fontWeight = if (picked) FontWeight.Bold else FontWeight.Medium,
                            color = if (picked) biliPink else palette.textPrimary,
                        )
                        if (picked) {
                            Text("当前", fontSize = 12.sp, color = biliPink, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // Portrait Bilibili-Style Danmaku Settings Sheet (light scrim so live danmaku stays visible above!)
    if (!isLandscape && showDanmakuSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDanmakuSheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
            scrimColor = Color(0x28000000),
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
            ) {
                DanmakuSettingsContent(
                    config = danmakuConfig,
                    danmakuCount = danmakuList.size,
                    darkOverlayStyle = palette.isDark,
                    onUpdateConfig = { preferences.updateDanmakuConfig(it) },
                )
            }
        }
    }

    // Portrait Video Aspect Ratio Picker Sheet (light scrim so live framing changes stay visible above!)
    if (!isLandscape && showAspectSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAspectSheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
            scrimColor = Color(0x28000000),
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
            ) {
                VideoAspectRatioContent(
                    selectedMode = aspectMode,
                    detectedVideoWidth = videoWidthPx,
                    detectedVideoHeight = videoHeightPx,
                    darkOverlayStyle = palette.isDark,
                    onSelectMode = { mode ->
                        preferences.setVideoAspectMode(mode)
                        Toast.makeText(context, "画面比例：${mode.label}", Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }
    }

    // More Actions Sheet
    if (showMoreSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMoreSheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(video.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary, maxLines = 2)
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = palette.divider)
                LittleTvSheetRow(Icons.Rounded.AspectRatio, "画面比例（当前：${aspectMode.label}）") {
                    showMoreSheet = false
                    showAspectSheet = true
                }
                LittleTvSheetRow(Icons.Rounded.Tune, "弹幕设置（${if (danmakuConfig.enabled) "已开启 · ${danmakuList.size}条" else "已关闭"}）") {
                    showMoreSheet = false
                    showDanmakuSheet = true
                }
                LittleTvSheetRow(Icons.Rounded.Headphones, "仅听音频（转入 Lite Music 后台播放）") {
                    showMoreSheet = false
                    exoPlayer.pause()
                    onPlayAudioOnly(video.toAudioTrack())
                }
                LittleTvSheetRow(Icons.AutoMirrored.Rounded.OpenInNew, "在 B 站中打开此视频") {
                    showMoreSheet = false
                    exoPlayer.pause()
                    openBiliVideoExternal(context, video.bvid)
                }
                LittleTvSheetRow(Icons.Rounded.ContentCopy, "复制 BV 号 (${video.bvid})") {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("bvid", video.bvid))
                    Toast.makeText(context, "已复制 ${video.bvid}", Toast.LENGTH_SHORT).show()
                    showMoreSheet = false
                }
            }
        }
    }

    // Full Bilibili Comments Sheet (reuses our existing VideoCommentsSheet with Lv.X badges, images, emotes & posting!)
    if (showCommentsSheet) {
        VideoCommentsSheet(
            track = video.toAudioTrack(),
            cleanTitleEnabled = false,
            api = biliApi,
            isCurrentPlayingTrack = true,
            onSeekToMs = { ms ->
                exoPlayer.seekTo(ms.coerceAtLeast(0L))
                showCommentsSheet = false
            },
            onDismiss = { showCommentsSheet = false },
        )
    }
}

private tailrec fun Context.findLittleTvActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findLittleTvActivity()
    else -> null
}
