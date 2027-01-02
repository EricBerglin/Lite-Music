package com.bilipure.music.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.view.TextureView
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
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
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import coil.compose.AsyncImage
import com.bilipure.music.core.ai.BiliAiMusicService
import com.bilipure.music.core.video.acfun.AcFunVideoService
import com.bilipure.music.core.video.youtube.YouTubeVideoService
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.network.BiliHttpClient
import com.bilipure.music.core.preload.ContentReserveManager
import com.bilipure.music.core.preload.PreloadPriority
import com.bilipure.music.core.recommend.RecBehaviorType
import com.bilipure.music.core.recommend.RecContentType
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.BiliComment
import com.bilipure.music.core.video.VideoPlaybackPositionStore
import com.bilipure.music.domain.model.BiliDanmakuItem
import com.bilipure.music.domain.model.BiliVideoAiContext
import com.bilipure.music.domain.model.BiliVideoFavFolderOption
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.BiliVideoQualityOption
import com.bilipure.music.domain.model.CommentSortMode
import com.bilipure.music.domain.model.Track
import com.bilipure.music.domain.model.VideoAiChatMessage
import com.bilipure.music.domain.model.VideoAspectMode
import com.bilipure.music.player.LocalVideoDownloader
import com.bilipure.music.player.LocalVideoKind
import com.bilipure.music.ui.components.BiliCoinBurstIcon
import com.bilipure.music.ui.components.BiliDanmakuOverlay
import com.bilipure.music.ui.components.BiliLikeBurstIcon
import com.bilipure.music.ui.components.DanmakuSettingsContent
import com.bilipure.music.ui.components.DeepSeekVideoAiSheet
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
@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LittleTvPlayerScreen(
    initialVideo: BiliVideoItem,
    startInLandscape: Boolean = false,
    biliHttp: BiliHttpClient,
    biliApi: BiliApiService,
    aiMusicService: BiliAiMusicService,
    preferences: AppPreferences,
    reserveManager: ContentReserveManager? = null,
    isDeepSeekConfigured: Boolean,
    onOpenDeepSeekConfig: () -> Unit,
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
    var awaitingInitialLandscape by remember(initialVideo.bvid, startInLandscape) {
        mutableStateOf(startInLandscape && !isLandscape)
    }
    LaunchedEffect(isLandscape) {
        if (isLandscape) awaitingInitialLandscape = false
    }
    val showFullscreenMode = isLandscape || awaitingInitialLandscape

    LaunchedEffect(startInLandscape, hostActivity) {
        if (startInLandscape) {
            hostActivity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    val aspectMode by preferences.videoAspectMode.collectAsState()
    val danmakuConfig by preferences.danmakuConfig.collectAsState()

    val pageBg = palette.feedPageBg
    val biliPink = palette.brandAccent

    var video by remember(initialVideo.bvid) { mutableStateOf(initialVideo) }
    val videoBackStack = remember(initialVideo.bvid) { mutableStateListOf<BiliVideoItem>() }
    val portraitListState = rememberLazyListState()

    fun navigateToRelatedVideo(nextVideo: BiliVideoItem) {
        if (nextVideo.bvid == video.bvid) return
        videoBackStack.add(video)
        video = nextVideo
        scope.launch { runCatching { portraitListState.scrollToItem(0) } }
    }

    fun handleNavigateBack() {
        if (videoBackStack.isNotEmpty()) {
            val prevVideo = videoBackStack.removeAt(videoBackStack.lastIndex)
            video = prevVideo
            scope.launch { runCatching { portraitListState.scrollToItem(0) } }
        } else {
            onBack()
        }
    }
    // Check for seamless 0ms ExoPlayer handoff from LittleTvFeedScreen inline preview!
    val initialHandoff = remember(initialVideo.bvid) {
        com.bilipure.music.core.player.SharedVideoHandoffPool.takeHandoff(initialVideo.bvid)
    }
    var pendingHandoffBvid by remember(initialVideo.bvid) { mutableStateOf(initialHandoff?.bvid) }

    var qualityOptions by remember {
        mutableStateOf<List<BiliVideoQualityOption>>(initialHandoff?.playResult?.options.orEmpty())
    }
    var activeQualityIdx by remember {
        mutableIntStateOf(
            initialHandoff?.playResult?.options?.let { opts ->
                if (opts.isNotEmpty()) initialHandoff.activeIndex.coerceIn(0, opts.lastIndex) else 0
            } ?: 0,
        )
    }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }

    // Detected intrinsic video dimensions & aspect ratio (fixes landscape horizontal stretching!)
    val initialSize = initialHandoff?.player?.videoSize
    var videoWidthPx by remember { mutableIntStateOf(initialSize?.width ?: 0) }
    var videoHeightPx by remember { mutableIntStateOf(initialSize?.height ?: 0) }
    var videoNaturalRatio by remember {
        mutableFloatStateOf(
            if (initialSize != null && initialSize.width > 0 && initialSize.height > 0) {
                val par = if (initialSize.pixelWidthHeightRatio > 0f) initialSize.pixelWidthHeightRatio else 1f
                ((initialSize.width.toFloat() * par) / initialSize.height.toFloat()).coerceIn(0.3f, 4f)
            } else 16f / 9f,
        )
    }

    // Loaded Bilibili Danmaku for current cid
    var danmakuList by remember { mutableStateOf<List<BiliDanmakuItem>>(emptyList()) }

    var isResolving by remember { mutableStateOf(initialHandoff == null) }
    var streamError by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(initialHandoff?.player?.isPlaying == true) }
    var isBuffering by remember {
        mutableStateOf(
            initialHandoff == null || initialHandoff.player.playbackState == Player.STATE_BUFFERING,
        )
    }
    var positionMs by remember { mutableLongStateOf(initialHandoff?.player?.currentPosition?.coerceAtLeast(0L) ?: 0L) }
    var durationMs by remember {
        mutableLongStateOf(
            initialHandoff?.player?.duration?.takeIf { it > 0L }
                ?: (initialVideo.durationSec * 1000L).coerceAtLeast(0L),
        )
    }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderDragFraction by remember { mutableFloatStateOf(0f) }

    // P0 Video Playback Priority: pause background preloads during resolve/buffer/seek, allow idle refills once stably playing!
    LaunchedEffect(isResolving, isBuffering, isDraggingSlider, isPlaying) {
        val busy = isResolving || isBuffering || isDraggingSlider
        reserveManager?.scheduler?.setVideoPlaybackBusy(busy)
        if (!busy && isPlaying) {
            delay(3_500L)
            if (!isResolving && !isBuffering && !isDraggingSlider && isPlaying) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    reserveManager?.maybeScheduleVideoRefill(
                        com.bilipure.music.domain.model.LittleTvTab.HOME,
                        priority = PreloadPriority.P4_SECONDARY_FEEDS,
                    )
                }
            }
        }
    }
    DisposableEffect(reserveManager) {
        onDispose {
            reserveManager?.scheduler?.setVideoPlaybackBusy(false)
        }
    }

    var showControls by remember(initialVideo.bvid, startInLandscape) { mutableStateOf(!startInLandscape) }
    var isLongPressBoosting by remember { mutableStateOf(false) }
    var doubleTapFlashIsPlay by remember { mutableStateOf<Boolean?>(null) }
    var doubleTapFlashSeq by remember { mutableIntStateOf(0) }
    var expandDesc by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showAspectSheet by remember { mutableStateOf(false) }
    var showDanmakuSheet by remember { mutableStateOf(false) }
    var showCoinSheet by remember { mutableStateOf(false) }
    var showFavFolderSheet by remember { mutableStateOf(false) }
    var coinBurstSignal by remember { mutableIntStateOf(0) }
    var showAiSheet by remember { mutableStateOf(false) }
    val aiModel by preferences.videoAiModel.collectAsState()
    val aiThinkingDepth by preferences.videoAiThinkingDepth.collectAsState()
    var showDownloadSheet by remember { mutableStateOf(false) }
    var showReportSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showCommentsSheet by remember { mutableStateOf(false) }

    // Local Video Downloader state (MP4 full / video-only / audio M4A / cover JPG)
    val videoDownloader = remember(context, biliHttp) { LocalVideoDownloader(context.applicationContext, biliHttp) }
    var isVideoDownloading by remember { mutableStateOf(false) }
    var videoDownloadStage by remember { mutableStateOf("") }
    var videoDownloadProgress by remember { mutableFloatStateOf(0f) }
    var videoDownloadJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    var previewComment by remember { mutableStateOf<BiliComment?>(null) }
    var totalComments by remember { mutableLongStateOf(initialVideo.replyCount) }
    var relatedVideos by remember { mutableStateOf<List<BiliVideoItem>>(emptyList()) }
    var isLiking by remember { mutableStateOf(false) }
    var isCoining by remember { mutableStateOf(false) }
    var isSavingFav by remember { mutableStateOf(false) }
    var isFollowing by remember { mutableStateOf(false) }

    // DeepSeek Video Intelligence state (per-video grounded transcript/chapter context + multi-turn chat)
    var videoAiContext by remember { mutableStateOf<BiliVideoAiContext?>(null) }
    var isPreparingAiContext by remember { mutableStateOf(false) }

    // AI In-Video Ad / Sponsor Detection & Skip state
    val aiAdSkipEnabled by preferences.aiAdSkipEnabled.collectAsState()
    val aiAdAutoSkip by preferences.aiAdAutoSkip.collectAsState()
    var detectedAdSegments by remember { mutableStateOf<List<com.bilipure.music.core.ai.VideoAdSegment>>(emptyList()) }
    var adScanSummary by remember { mutableStateOf("") }
    var isScanningAds by remember { mutableStateOf(false) }
    var adScanNonce by remember { mutableIntStateOf(0) }
    var dismissedAdKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var autoSkippedAdKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var undoAutoSkipBanner by remember { mutableStateOf<Pair<com.bilipure.music.core.ai.VideoAdSegment, Long>?>(null) }
    var aiStarterQuestions by remember {
        mutableStateOf(
            listOf(
                "这个视频的核心观点和结论是什么？",
                "视频里提到了哪些关键细节或案例？",
                "这个视频最值得关注的核心看点是什么？",
            )
        )
    }
    var aiMessages by remember { mutableStateOf<List<VideoAiChatMessage>>(emptyList()) }
    var isAiThinking by remember { mutableStateOf(false) }
    var aiMsgIdSeq by remember { mutableLongStateOf(1L) }
    var aiRequestJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var activeOption by remember {
        mutableStateOf<BiliVideoQualityOption?>(
            initialHandoff?.playResult?.options?.getOrNull(activeQualityIdx),
        )
    }
    var mirrorAttemptIdx by remember { mutableIntStateOf(0) }
    var html5FallbackTried by remember { mutableStateOf(false) }
    var errorRecoveryJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    // Pause Lite Music background player as soon as Little TV video player opens
    LaunchedEffect(Unit) {
        onPauseBackgroundMusic()
    }

    // Dedicated ExoPlayer with Bilibili OkHttp Referer + Cookie DataSource
    val dataSourceFactory = remember(biliHttp) {
        OkHttpDataSource.Factory(biliHttp.mediaClient)
    }
    val acFunVideoService = remember { AcFunVideoService() }
    val youTubeVideoService = remember { YouTubeVideoService() }
    val preloadPool = remember(context, dataSourceFactory) {
        val firstPlayer = if (initialHandoff != null) {
            initialHandoff.player.apply {
                volume = 1f
                repeatMode = Player.REPEAT_MODE_OFF
                playWhenReady = true
            }
        } else {
            val attrs = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()
            val videoLoadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    /* minBufferMs = */ 12_000,
                    /* maxBufferMs = */ 50_000,
                    /* bufferForPlaybackMs = */ 350,
                    /* bufferForPlaybackAfterRebufferMs = */ 800,
                )
                .setBackBuffer(5_000, true)
                .build()
            val renderersFactory = DefaultRenderersFactory(context)
                .setEnableDecoderFallback(true)
            ExoPlayer.Builder(context, renderersFactory)
                .setLoadControl(videoLoadControl)
                .setAudioAttributes(attrs, true)
                .setHandleAudioBecomingNoisy(true)
                .build()
        }
        com.bilipure.music.core.player.LandscapeAdjacentPreloadPool(
            context = context,
            dataSourceFactory = dataSourceFactory,
            initialPlayer = firstPlayer,
        )
    }
    var exoPlayer by remember(preloadPool) { mutableStateOf(preloadPool.activePlayer) }

    fun prepareOption(
        opt: BiliVideoQualityOption,
        seekPositionMs: Long = 0L,
        mirrorIndex: Int = 0,
    ) {
        activeOption = opt
        mirrorAttemptIdx = mirrorIndex
        streamError = null
        isBuffering = true
        val videoCandidates = (listOf(opt.videoUrl) + opt.videoBackups).filter { it.isNotBlank() }.distinct()
        val audioCandidates = (listOf(opt.audioUrl) + opt.audioBackups).filter { it.isNotBlank() }.distinct()
        val chosenVideoUrl = videoCandidates.getOrElse(mirrorIndex.coerceAtMost(videoCandidates.lastIndex.coerceAtLeast(0))) { opt.videoUrl }
        val chosenAudioUrl = if (audioCandidates.isEmpty()) "" else {
            audioCandidates.getOrElse(mirrorIndex.coerceAtMost(audioCandidates.lastIndex)) { opt.audioUrl }
        }
        val activeFactory = if (opt.referer.isNotBlank()) {
            OkHttpDataSource.Factory(biliHttp.liveStreamClient).apply {
                setDefaultRequestProperties(
                    mapOf(
                        "Referer" to opt.referer,
                        "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
                    )
                )
            }
        } else if (chosenVideoUrl.startsWith("http://127.0.0.1")) {
            OkHttpDataSource.Factory(biliHttp.liveStreamClient)
        } else {
            dataSourceFactory
        }
        val mediaSource = if (opt.isHls || chosenVideoUrl.contains(".m3u8", ignoreCase = true)) {
            HlsMediaSource.Factory(activeFactory)
                .setAllowChunklessPreparation(true)
                .createMediaSource(MediaItem.fromUri(chosenVideoUrl))
        } else if (opt.isMuxedDurl || chosenAudioUrl.isBlank()) {
            ProgressiveMediaSource.Factory(activeFactory)
                .createMediaSource(MediaItem.fromUri(chosenVideoUrl))
        } else {
            val vSource = ProgressiveMediaSource.Factory(activeFactory)
                .createMediaSource(MediaItem.fromUri(chosenVideoUrl))
            val aSource = ProgressiveMediaSource.Factory(activeFactory)
                .createMediaSource(MediaItem.fromUri(chosenAudioUrl))
            MergingMediaSource(true, vSource, aSource)
        }
        exoPlayer.setMediaSource(mediaSource)
        exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
        exoPlayer.prepare()
        val effectiveSeekMs = if (seekPositionMs > 0L) {
            seekPositionMs
        } else {
            VideoPlaybackPositionStore.get(video.bvid, video.cid)
        }
        if (effectiveSeekMs > 0L) {
            exoPlayer.seekTo(effectiveSeekMs)
        }
        exoPlayer.playWhenReady = true
    }

    // Attach Player.Listener to whichever ExoPlayer is currently active (re-attaches seamlessly on 0ms slot swap!)
    DisposableEffect(exoPlayer) {
        val currentPlayer = exoPlayer
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY && currentPlayer.duration > 0L) {
                    durationMs = currentPlayer.duration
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
                val resumePos = currentPlayer.currentPosition.coerceAtLeast(positionMs).coerceAtLeast(0L)
                val curOpt = activeOption ?: qualityOptions.getOrNull(activeQualityIdx)
                if (curOpt != null) {
                    val maxMirrors = maxOf(
                        (listOf(curOpt.videoUrl) + curOpt.videoBackups).filter { it.isNotBlank() }.distinct().size,
                        (listOf(curOpt.audioUrl) + curOpt.audioBackups).filter { it.isNotBlank() }.distinct().size,
                    )
                    // Tier 1: Auto-rotate to next CDN mirror (e.g. switch from mainland UPOS -> Akamai overseas CDN!)
                    if (mirrorAttemptIdx + 1 < maxMirrors) {
                        prepareOption(curOpt, seekPositionMs = resumePos, mirrorIndex = mirrorAttemptIdx + 1)
                        return
                    }
                    // Tier 2: Step down to next available lower quality stream
                    val nextQIdx = activeQualityIdx + 1
                    if (nextQIdx in qualityOptions.indices) {
                        activeQualityIdx = nextQIdx
                        prepareOption(qualityOptions[nextQIdx], seekPositionMs = resumePos, mirrorIndex = 0)
                        return
                    }
                }
                // Tier 3: Overseas-safe single-stream HTML5 MP4 (`durl`) fallback
                if (!html5FallbackTried) {
                    html5FallbackTried = true
                    isBuffering = true
                    errorRecoveryJob?.cancel()
                    errorRecoveryJob = scope.launch {
                        val fallbackOpt = biliApi.resolveVideoHtml5Fallback(video.bvid, video.cid)
                        if (fallbackOpt != null) {
                            prepareOption(fallbackOpt, seekPositionMs = resumePos, mirrorIndex = 0)
                        } else {
                            isBuffering = false
                            streamError = "视频流播放失败（${error.errorCodeName}），可切换清晰度重试"
                        }
                    }
                    return
                }
                isBuffering = false
                streamError = "视频流播放失败（${error.errorCodeName}），可切换清晰度重试"
            }
        }
        currentPlayer.addListener(listener)
        onDispose {
            currentPlayer.removeListener(listener)
        }
    }

    // Keep screen awake & release ALL players (active + preloaded adjacent slots) cleanly on screen exit
    DisposableEffect(hostActivity, preloadPool) {
        hostActivity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            VideoPlaybackPositionStore.save(
                bvid = video.bvid,
                cid = video.cid,
                positionMs = exoPlayer.currentPosition.coerceAtLeast(positionMs),
                durationMs = exoPlayer.duration.coerceAtLeast(durationMs),
            )
            errorRecoveryJob?.cancel()
            preloadPool.releaseAll()
            hostActivity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            hostActivity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                WindowCompat.getInsetsController(act.window, act.window.decorView).apply {
                    show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }

    // Immersive system bars in landscape fullscreen; keep light (white) system bar icons on dark portrait watch page
    LaunchedEffect(showFullscreenMode, hostActivity) {
        val act = hostActivity ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        if (showFullscreenMode) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Load video detail, DASH streams, preview comment & related videos whenever bvid changes
    LaunchedEffect(video.bvid) {
        val isSeamlessHandoff = pendingHandoffBvid == video.bvid
        if (isSeamlessHandoff) {
            pendingHandoffBvid = null
        }
        if (!isSeamlessHandoff) {
            isResolving = true
            qualityOptions = emptyList()
            activeOption = null
            videoWidthPx = 0
            videoHeightPx = 0
            videoNaturalRatio = 16f / 9f
            positionMs = 0L
            durationMs = (video.durationSec * 1000L).coerceAtLeast(0L)
        } else {
            isResolving = false
            isBuffering = exoPlayer.playbackState == Player.STATE_BUFFERING
            isPlaying = exoPlayer.isPlaying
            exoPlayer.volume = 1f
            exoPlayer.repeatMode = Player.REPEAT_MODE_OFF
            exoPlayer.playWhenReady = true
            if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
            val vs = exoPlayer.videoSize
            if (vs.width > 0 && vs.height > 0) {
                videoWidthPx = vs.width
                videoHeightPx = vs.height
                val par = if (vs.pixelWidthHeightRatio > 0f) vs.pixelWidthHeightRatio else 1f
                videoNaturalRatio = ((vs.width.toFloat() * par) / vs.height.toFloat()).coerceIn(0.3f, 4f)
            }
        }
        streamError = null
        mirrorAttemptIdx = 0
        html5FallbackTried = false
        errorRecoveryJob?.cancel()
        aiRequestJob?.cancel()
        danmakuList = emptyList()
        videoAiContext = null
        isPreparingAiContext = false
        detectedAdSegments = emptyList()
        adScanSummary = ""
        isScanningAds = false
        dismissedAdKeys = emptySet()
        autoSkippedAdKeys = emptySet()
        undoAutoSkipBanner = null
        aiMessages = emptyList()
        isAiThinking = false
        aiStarterQuestions = listOf(
            "这个视频的核心观点和结论是什么？",
            "视频里提到了哪些关键细节或案例？",
            "这个视频最值得关注的核心看点是什么？",
        )
        previewComment = null
        expandDesc = false
        onPauseBackgroundMusic()

        if (video.isYouTube) {
            val relatedJob = launch {
                val relQuery = video.title.take(20).ifBlank { video.authorName }.ifBlank { "Music 4K" }
                runCatching { youTubeVideoService.searchVideos(relQuery, limit = 16) }.onSuccess { rel ->
                    relatedVideos = rel.filterNot { it.bvid == video.bvid }.take(14)
                }
            }
            val ytRes = runCatching { youTubeVideoService.resolveVideoDetailAndStreams(video) }
            ytRes.onSuccess { bundle ->
                video = bundle.updatedVideo
                if (bundle.updatedVideo.durationSec > 0 && durationMs <= 0L) {
                    durationMs = bundle.updatedVideo.durationSec * 1000L
                }
                qualityOptions = bundle.playResult.options
                activeQualityIdx = bundle.playResult.activeIndex.coerceIn(0, bundle.playResult.options.lastIndex)
                prepareOption(bundle.playResult.options[activeQualityIdx], seekPositionMs = 0L)
            }.onFailure { err ->
                streamError = err.message ?: "YouTube 视频流解析失败（请检查网络/代理）"
                isBuffering = false
            }
            isResolving = false
            relatedJob.join()
            return@LaunchedEffect
        }

        if (video.isAcFun) {
            val relatedJob = launch {
                runCatching { acFunVideoService.fetchChannelVideos(limit = 18) }.onSuccess { rel ->
                    relatedVideos = rel.filterNot { it.bvid == video.bvid }.take(16)
                }
            }
            val acRes = runCatching { acFunVideoService.resolveVideoDetailAndStreams(video) }
            acRes.onSuccess { bundle ->
                video = bundle.updatedVideo
                totalComments = bundle.updatedVideo.replyCount
                if (bundle.updatedVideo.durationSec > 0 && durationMs <= 0L) {
                    durationMs = bundle.updatedVideo.durationSec * 1000L
                }
                qualityOptions = bundle.playResult.options
                activeQualityIdx = bundle.playResult.activeIndex.coerceIn(0, bundle.playResult.options.lastIndex)
                prepareOption(bundle.playResult.options[activeQualityIdx], seekPositionMs = 0L)
            }.onFailure { err ->
                streamError = err.message ?: "AcFun 视频地址解析失败"
                isBuffering = false
            }
            isResolving = false
            relatedJob.join()
            return@LaunchedEffect
        }

        // Prioritize video stream resolution FIRST so metadata/comments/related never steal proxy bandwidth.
        // If this video was seamlessly handed off from the feed card preview, skip re-preparing ExoPlayer (0ms reload!).
        if (isSeamlessHandoff) {
            if (video.cid <= 0L && (initialHandoff?.playResult?.cid ?: 0L) > 0L) {
                video = video.copy(cid = initialHandoff!!.playResult!!.cid)
            }
            // Quietly populate quality list in background if feed preview only used HTML5 fallback
            if (qualityOptions.isEmpty()) {
                launch {
                    runCatching {
                        biliApi.resolveVideoStreams(bvid = video.bvid, cid = video.cid, preferredQn = 80)
                    }.onSuccess { playRes ->
                        com.bilipure.music.core.player.SharedVideoHandoffPool.putStreamCache(video.bvid, playRes)
                        if (video.cid <= 0L && playRes.cid > 0L) video = video.copy(cid = playRes.cid)
                        qualityOptions = playRes.options
                        activeQualityIdx = playRes.activeIndex.coerceIn(0, playRes.options.lastIndex)
                    }
                }
            }
        } else {
            val cachedPlayRes = com.bilipure.music.core.player.SharedVideoHandoffPool.getStreamCache(video.bvid)
            val streamRes = if (cachedPlayRes != null && cachedPlayRes.options.isNotEmpty()) {
                Result.success(cachedPlayRes)
            } else {
                runCatching {
                    biliApi.resolveVideoStreams(bvid = video.bvid, cid = video.cid, preferredQn = 80)
                }.onSuccess { playRes ->
                    com.bilipure.music.core.player.SharedVideoHandoffPool.putStreamCache(video.bvid, playRes)
                }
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
        }

        // Fetch metadata, comments & related videos AFTER ExoPlayer has already started buffering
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
            delay(400L)
            runCatching { biliApi.getRelatedVideos(video.bvid) }.onSuccess { rel ->
                relatedVideos = rel.filterNot { it.bvid == video.bvid }.take(18)
                val enriched = runCatching { biliApi.enrichVideoAuthors(relatedVideos) }.getOrDefault(relatedVideos)
                relatedVideos = enriched
            }
        }
        metaJob.join()
        relatedJob.join()
    }

    // Auto-failover watchdog: if ExoPlayer stays stuck buffering at 0ms for > 5.5s on a bad CDN mirror, switch mirror automatically
    LaunchedEffect(activeOption, mirrorAttemptIdx, isBuffering) {
        val opt = activeOption ?: return@LaunchedEffect
        if (!isBuffering || video.isAcFun || video.isYouTube) return@LaunchedEffect
        delay(5_500L)
        if (isBuffering && exoPlayer.currentPosition <= 500L) {
            val totalMirrors = (listOf(opt.videoUrl) + opt.videoBackups).filter { it.isNotBlank() }.distinct().size
            if (mirrorAttemptIdx + 1 < totalMirrors) {
                biliHttp.clearCachedFastestCdnHost()
                prepareOption(opt, seekPositionMs = exoPlayer.currentPosition, mirrorIndex = mirrorAttemptIdx + 1)
            }
        }
    }

    // Fetch real Bilibili Danmaku as soon as cid is resolved for the active video
    LaunchedEffect(video.bvid, video.cid) {
        val cid = video.cid
        if (cid > 0L) {
            danmakuList = runCatching { biliApi.getVideoDanmaku(cid) }.getOrDefault(emptyList())
        }
    }

    // Background AI In-Video Ad / Sponsor Detection (powered by DeepSeek + local fallback)
    LaunchedEffect(video.bvid, video.cid, aiAdSkipEnabled, isDeepSeekConfigured, adScanNonce) {
        if (!aiAdSkipEnabled || video.isAcFun || video.isYouTube) return@LaunchedEffect
        val targetBvid = video.bvid
        if (targetBvid.isBlank()) return@LaunchedEffect
        if (adScanNonce == 0) {
            aiMusicService.videoAdDetector.peekCached(targetBvid)?.let { cached ->
                detectedAdSegments = cached.segments
                adScanSummary = cached.summary
                return@LaunchedEffect
            }
            // Wait briefly so danmaku & video metadata finish loading without delaying playback startup
            delay(2_000L)
        }
        val effectiveDur = (durationMs / 1000L).toInt().takeIf { it > 0 } ?: video.durationSec
        if (effectiveDur in 1 until 45) return@LaunchedEffect
        if (video.bvid != targetBvid) return@LaunchedEffect

        isScanningAds = true
        val ctx = videoAiContext?.takeIf { it.bvid == targetBvid } ?: run {
            runCatching {
                biliApi.getVideoAiContext(
                    video = if (video.durationSec <= 0 && effectiveDur > 0) video.copy(durationSec = effectiveDur) else video,
                    danmakus = danmakuList,
                )
            }.getOrElse {
                BiliVideoAiContext(
                    bvid = video.bvid,
                    title = video.title,
                    authorName = video.authorName,
                    durationSec = effectiveDur,
                    desc = video.desc,
                    tname = video.tname,
                )
            }.also { loaded ->
                if (video.bvid == targetBvid) videoAiContext = loaded
            }
        }
        val scanResult = runCatching {
            aiMusicService.videoAdDetector.detectAdSegments(
                ctx = ctx,
                forceRefresh = adScanNonce > 0,
            )
        }.getOrNull()
        if (video.bvid == targetBvid) {
            isScanningAds = false
            if (scanResult != null) {
                detectedAdSegments = scanResult.segments
                adScanSummary = scanResult.summary
            }
        }
    }

    // Active ad segment at current playback timestamp + optional automatic skip for high-confidence ads
    val activeAdSegment = remember(detectedAdSegments, positionMs, dismissedAdKeys, aiAdSkipEnabled) {
        if (!aiAdSkipEnabled || detectedAdSegments.isEmpty()) {
            null
        } else {
            val posSec = (positionMs / 1000L).toInt()
            detectedAdSegments.firstOrNull { seg ->
                seg.stableKey !in dismissedAdKeys && posSec in seg.startSec until seg.endSec
            }
        }
    }
    LaunchedEffect(activeAdSegment?.stableKey, aiAdAutoSkip, isDraggingSlider) {
        val seg = activeAdSegment ?: return@LaunchedEffect
        if (!aiAdAutoSkip || isDraggingSlider) return@LaunchedEffect
        if (seg.confidence < 0.80 || seg.stableKey in autoSkippedAdKeys) return@LaunchedEffect
        val prevPosMs = positionMs
        val targetMs = (seg.endSec * 1000L).coerceAtMost((durationMs - 500L).coerceAtLeast(0L))
        if (targetMs > prevPosMs + 2_000L) {
            autoSkippedAdKeys = autoSkippedAdKeys + seg.stableKey
            exoPlayer.seekTo(targetMs)
            positionMs = targetMs
            undoAutoSkipBanner = seg to prevPosMs
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    LaunchedEffect(undoAutoSkipBanner) {
        if (undoAutoSkipBanner != null) {
            delay(4_500L)
            undoAutoSkipBanner = null
        }
    }

    // Lazily gather full video transcript, official chapters, tags, danmaku & hot comments when AI sheet opens
    LaunchedEffect(showAiSheet, video.bvid, video.cid) {
        if (!showAiSheet) return@LaunchedEffect
        val targetBvid = video.bvid
        if (videoAiContext?.bvid == targetBvid) return@LaunchedEffect
        isPreparingAiContext = true
        val ctx = runCatching {
            biliApi.getVideoAiContext(video = video, danmakus = danmakuList)
        }.getOrElse {
            BiliVideoAiContext(
                bvid = video.bvid,
                title = video.title,
                authorName = video.authorName,
                durationSec = video.durationSec,
                desc = video.desc,
                tname = video.tname,
            )
        }
        if (video.bvid == targetBvid) {
            videoAiContext = ctx
            isPreparingAiContext = false
            val generated = runCatching { aiMusicService.generateVideoStarterQuestions(ctx) }.getOrNull()
            if (video.bvid == targetBvid && !generated.isNullOrEmpty()) {
                aiStarterQuestions = generated
            }
        }
    }

    var activeAiCollectionRecordId by remember(video.bvid) { mutableStateOf<String?>(null) }

    fun submitVideoAiQuestion(
        question: String,
        isSummary: Boolean,
        explicitKind: com.bilipure.music.core.ai.AiCollectionKind? = null,
    ) {
        val clean = question.trim()
        if (clean.isBlank() || isAiThinking) return
        val targetBvid = video.bvid
        val userVisibleText = when (explicitKind) {
            com.bilipure.music.core.ai.AiCollectionKind.ANALYSIS -> "AI 分析（简短速览）"
            com.bilipure.music.core.ai.AiCollectionKind.SUMMARY -> "AI 总结（深度长文）"
            null -> clean
        }
        val userMsg = VideoAiChatMessage(id = aiMsgIdSeq++, isUser = true, text = userVisibleText)
        val historySnapshot = aiMessages
        aiMessages = aiMessages + userMsg
        isAiThinking = true
        aiRequestJob?.cancel()
        aiRequestJob = scope.launch {
            val ctx = videoAiContext?.takeIf { it.bvid == targetBvid } ?: run {
                isPreparingAiContext = true
                val loaded = runCatching {
                    biliApi.getVideoAiContext(video = video, danmakus = danmakuList)
                }.getOrElse {
                    BiliVideoAiContext(
                        bvid = video.bvid,
                        title = video.title,
                        authorName = video.authorName,
                        durationSec = video.durationSec,
                        desc = video.desc,
                        tname = video.tname,
                    )
                }
                if (video.bvid == targetBvid) {
                    videoAiContext = loaded
                    isPreparingAiContext = false
                }
                loaded
            }
            val activeModelSnapshot = aiModel
            val activeDepthSnapshot = aiThinkingDepth
            val effectivePrompt = when (explicitKind) {
                com.bilipure.music.core.ai.AiCollectionKind.ANALYSIS ->
                    "请做一次【简短的 AI 分析】（控制在 150~220 字内，直接清晰，不要写长篇大论）：\n1) 一句话概括核心主题与看点；\n2) 提炼 2~3 个最关键亮点或信息增量；\n3) 一句话说明适合哪类观众看。"
                com.bilipure.music.core.ai.AiCollectionKind.SUMMARY ->
                    "请做一次【全面详尽的 AI 深度总结】（结构清晰、内容充分，约 600~1000 字）：\n1) 核心主旨与背景定位；\n2) 按逻辑分点详细拆解视频的关键内容、论据、步骤或细节干货；\n3) 值得关注的延伸思考、实用结论或避坑提醒。"
                null -> clean
            }
            val result = runCatching {
                aiMusicService.askAboutVideo(
                    ctx = ctx,
                    history = historySnapshot,
                    question = effectivePrompt,
                    isSummaryRequest = isSummary || explicitKind == com.bilipure.music.core.ai.AiCollectionKind.SUMMARY,
                    model = activeModelSnapshot,
                    thinkingDepth = activeDepthSnapshot,
                )
            }
            if (video.bvid == targetBvid) {
                result.onSuccess { answer ->
                    val modelTag = "${activeModelSnapshot.shortLabel} · 深度${activeDepthSnapshot.shortLabel}"
                    val savedKind = explicitKind ?: if (isSummary) com.bilipure.music.core.ai.AiCollectionKind.SUMMARY else null
                    val cleanAnswer = answer.replace("**", "").trim()
                    val contextBrief = buildString {
                        if (ctx.tname.isNotBlank()) append("分区：${ctx.tname}；")
                        if (ctx.desc.isNotBlank()) append("简介：${ctx.desc.take(360)}；")
                        if (ctx.subtitles.isNotEmpty()) append("字幕节选：${ctx.subtitles.take(12).joinToString(" ") { it.content }.take(600)}")
                    }
                    if (savedKind != null) {
                        val saved = com.bilipure.music.core.ai.AiCollectionStore.saveOrUpdate(
                            context = context,
                            kind = savedKind,
                            sourceId = video.bvid,
                            title = video.title,
                            authorName = video.authorName,
                            content = cleanAnswer,
                            contextBrief = contextBrief,
                            modelLabel = "DeepSeek · $modelTag",
                            sourceType = "video",
                        )
                        activeAiCollectionRecordId = saved.id
                    } else if (activeAiCollectionRecordId != null) {
                        com.bilipure.music.core.ai.AiCollectionStore.appendFollowUpTurn(
                            context = context,
                            recordId = activeAiCollectionRecordId!!,
                            userQuestion = clean,
                            assistantReply = cleanAnswer,
                        )
                    }
                    val badgeSuffix = if (savedKind != null) "\n\n（已自动存入 设置 → AI 收藏 · ${savedKind.labelZh}）" else ""
                    aiMessages = aiMessages + VideoAiChatMessage(
                        id = aiMsgIdSeq++,
                        isUser = false,
                        text = cleanAnswer + badgeSuffix,
                        modelLabel = modelTag,
                    )
                }.onFailure { err ->
                    aiMessages = aiMessages + VideoAiChatMessage(
                        id = aiMsgIdSeq++,
                        isUser = false,
                        text = err.message ?: "DeepSeek 分析失败，请检查网络或 API Key 后重试",
                        modelLabel = "${activeModelSnapshot.shortLabel} · 深度${activeDepthSnapshot.shortLabel}",
                        isError = true,
                    )
                }
                isAiThinking = false
            }
        }
    }

    fun recommendRelatedViaAi() {
        if (isAiThinking) return
        val targetBvid = video.bvid
        aiMessages = aiMessages + VideoAiChatMessage(
            id = aiMsgIdSeq++,
            isUser = true,
            text = "推荐相关内容",
        )
        isAiThinking = true
        aiRequestJob?.cancel()
        aiRequestJob = scope.launch {
            val rels = relatedVideos.ifEmpty {
                runCatching { biliApi.getRelatedVideos(targetBvid).filterNot { it.bvid == targetBvid }.take(6) }
                    .getOrDefault(emptyList())
            }.take(4)
            val ctx = videoAiContext?.takeIf { it.bvid == targetBvid }
                ?: BiliVideoAiContext(
                    bvid = video.bvid,
                    title = video.title,
                    authorName = video.authorName,
                    durationSec = video.durationSec,
                    desc = video.desc,
                    tname = video.tname,
                )
            val activeModelSnapshot = aiModel
            val activeDepthSnapshot = aiThinkingDepth
            val replyText = if (isDeepSeekConfigured) {
                val relBrief = rels.mapIndexed { idx, r ->
                    "${idx + 1}. 《${r.title}》（UP主：${r.authorName}）"
                }.joinToString("\n")
                val prompt = if (relBrief.isNotBlank()) {
                    "基于当前视频主题，用 2~3 句简短推荐语介绍下面这些相关延伸内容，并给出 2 个值得继续探索的关键词：\n$relBrief"
                } else {
                    "基于当前视频主题，推荐 3 个观众可能会喜欢的延伸方向或搜索关键词，并简述理由。"
                }
                runCatching {
                    aiMusicService.askAboutVideo(
                        ctx = ctx,
                        history = emptyList(),
                        question = prompt,
                        isSummaryRequest = false,
                        model = activeModelSnapshot,
                        thinkingDepth = activeDepthSnapshot,
                    )
                }.getOrElse {
                    "为你精选了与《${video.title}》主题相关的延伸视频，点击下方卡片即可直接切换观看："
                }
            } else {
                "为你整理了与当前视频主题相近的 B 站相关推荐，点击下方视频卡片可直接切换播放："
            }
            if (video.bvid == targetBvid) {
                aiMessages = aiMessages + VideoAiChatMessage(
                    id = aiMsgIdSeq++,
                    isUser = false,
                    text = replyText,
                    modelLabel = if (isDeepSeekConfigured) "${activeModelSnapshot.shortLabel} · 深度${activeDepthSnapshot.shortLabel}" else "",
                    relatedVideos = rels,
                )
                isAiThinking = false
            }
        }
    }

    // Real monotonic watch-time & deduplicated content-coverage tracker (fixes currentPosition bug!)
    val watchAccumulator = remember { com.bilipure.music.core.recommendation.WatchTimeAccumulator() }
    LaunchedEffect(video.bvid) {
        watchAccumulator.startSession(
            contentKey = com.bilipure.music.core.recommendation.ContentIdentity.canonicalVideoId(video),
            durationMs = (video.durationSec * 1000L).coerceAtLeast(0L),
            initialMediaPosMs = runCatching { exoPlayer.currentPosition }.getOrDefault(0L),
            isAutoPreview = false,
        )
        com.bilipure.music.core.player.PlaybackPreloadCoordinator.setP0PlaybackBusy(true)
    }
    LaunchedEffect(isPlaying, isBuffering, isDraggingSlider) {
        val pos = runCatching { exoPlayer.currentPosition }.getOrDefault(positionMs)
        watchAccumulator.onPlaybackState(
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            mediaPosMs = pos,
            speed = runCatching { exoPlayer.playbackParameters.speed }.getOrDefault(1f),
        )
        com.bilipure.music.core.player.PlaybackPreloadCoordinator.setP0PlaybackBusy(isBuffering || isDraggingSlider)
    }

    // Progress ticker + auto-hide overlay controls after 3.5s while playing
    LaunchedEffect(exoPlayer) {
        while (isActive) {
            if (!isDraggingSlider) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                val d = exoPlayer.duration
                if (d > 0L) {
                    durationMs = d
                    watchAccumulator.updateDuration(d)
                }
                watchAccumulator.onHeartbeat(positionMs)
            }
            delay(350L)
        }
    }

    // Sync video watch history & exact progress back to Bilibili cloud (/x/v2/history/report)
    // P0 Fix: STRICT platform isolation — NEVER report AcFun or YouTube videos to Bilibili history!
    LaunchedEffect(video.bvid, video.aid, video.cid, video.sourcePlatform) {
        if (video.isAcFun || video.isYouTube) return@LaunchedEffect
        val aid = video.aid
        val cid = video.cid
        if (aid <= 0L || cid <= 0L) return@LaunchedEffect
        // Report initial entry immediately so even brief watches appear in Bilibili watch history
        val initSec = (exoPlayer.currentPosition / 1000L).toInt().coerceAtLeast(1)
        biliApi.reportVideoWatchProgress(aid = aid, cid = cid, progressSec = initSec)
        while (isActive) {
            delay(15_000L)
            if (exoPlayer.isPlaying) {
                val curMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                val durMs = exoPlayer.duration.takeIf { it > 0L } ?: (video.durationSec * 1000L)
                val reportSec = if (durMs > 5_000L && curMs >= durMs - 2_000L) {
                    -1
                } else {
                    (curMs / 1000L).toInt().coerceAtLeast(1)
                }
                biliApi.reportVideoWatchProgress(aid = aid, cid = cid, progressSec = reportSec)
            }
        }
    }
    DisposableEffect(video.bvid, video.aid, video.cid, video.sourcePlatform) {
        val videoSnap = video
        val aid = video.aid
        val cid = video.cid
        val fallbackDurMs = (video.durationSec * 1000L).coerceAtLeast(0L)
        onDispose {
            val curMs = runCatching { exoPlayer.currentPosition }.getOrDefault(positionMs).coerceAtLeast(0L)
            val watchSnap = watchAccumulator.snapshot(curMs)
            val activeStudioProfile = com.bilipure.music.core.recommendation.RecommendationProfileStore.activeProfile.value
            aiMusicService.unifiedRecommendationEngine.interestManager.recordVideoWatchFeedback(
                profile = activeStudioProfile,
                video = videoSnap,
                snapshot = watchSnap,
            )
            aiMusicService.unifiedRecommendationEngine.dedupManager.markVideoDispatched(videoSnap)
            com.bilipure.music.core.player.PlaybackPreloadCoordinator.setP0PlaybackBusy(false)

            // STRICT isolation: only Bilibili videos report to Bilibili cloud history!
            if (!videoSnap.isAcFun && !videoSnap.isYouTube && aid > 0L && cid > 0L) {
                val durMs = runCatching { exoPlayer.duration }.getOrDefault(durationMs).takeIf { it > 0L } ?: fallbackDurMs
                val finalSec = if (durMs > 5_000L && curMs >= durMs - 2_000L) {
                    -1
                } else {
                    (curMs / 1000L).toInt().coerceAtLeast(1)
                }
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    biliApi.reportVideoWatchProgress(aid = aid, cid = cid, progressSec = finalSec)
                }
            }
        }
    }
    LaunchedEffect(showControls, isPlaying, isDraggingSlider, showDanmakuSheet, showAspectSheet, showQualitySheet) {
        if (showControls && isPlaying && !isDraggingSlider && !showDanmakuSheet && !showAspectSheet && !showQualitySheet) {
            delay(3600L)
            showControls = false
        }
    }
    LaunchedEffect(doubleTapFlashSeq) {
        if (doubleTapFlashSeq > 0) {
            delay(560L)
            doubleTapFlashIsPlay = null
        }
    }

    val latestPlaybackSpeed by rememberUpdatedState(playbackSpeed)
    val latestIsLandscape by rememberUpdatedState(isLandscape)
    val latestHasLandscapeDrawer by rememberUpdatedState(showDanmakuSheet || showAspectSheet || showQualitySheet || showCommentsSheet || showAiSheet)
    val latestDurationMs by rememberUpdatedState(durationMs)
    val density = LocalDensity.current
    val landscapeSwitchThresholdPx = remember(density) { with(density) { 96.dp.toPx() } }

    // Landscape screen-lock, brightness capsule, and volume capsule state
    var isLandscapeLocked by remember { mutableStateOf(false) }
    val latestIsLandscapeLocked by rememberUpdatedState(isLandscapeLocked)
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    var brightnessFraction by remember {
        val current = hostActivity?.window?.attributes?.screenBrightness ?: -1f
        mutableFloatStateOf(if (current in 0.05f..1f) current else 0.55f)
    }
    var volumeFraction by remember {
        val maxV = (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
        val curV = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxV / 2)
        mutableFloatStateOf((curV.toFloat() / maxV.toFloat()).coerceIn(0f, 1f))
    }
    var showBrightnessCapsule by remember { mutableStateOf(false) }
    var showVolumeCapsule by remember { mutableStateOf(false) }
    var capsuleInteractSeq by remember { mutableIntStateOf(0) }

    fun applyScreenBrightness(fraction: Float) {
        val clamped = fraction.coerceIn(0.05f, 1f)
        brightnessFraction = clamped
        hostActivity?.window?.let { win ->
            val lp = win.attributes
            lp.screenBrightness = clamped
            win.attributes = lp
        }
        capsuleInteractSeq++
    }

    fun applyMediaVolume(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        volumeFraction = clamped
        audioManager?.let { am ->
            val maxV = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val targetV = kotlin.math.round(clamped * maxV).toInt().coerceIn(0, maxV)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, targetV, 0)
        }
        capsuleInteractSeq++
    }

    LaunchedEffect(showBrightnessCapsule, showVolumeCapsule, capsuleInteractSeq) {
        if (showBrightnessCapsule || showVolumeCapsule) {
            delay(2_600L)
            showBrightnessCapsule = false
            showVolumeCapsule = false
        }
    }
    LaunchedEffect(isLandscape) {
        if (!isLandscape) {
            isLandscapeLocked = false
            showBrightnessCapsule = false
            showVolumeCapsule = false
        }
    }

    var isGestureSeeking by remember { mutableStateOf(false) }
    var gestureSeekStartMs by remember { mutableLongStateOf(0L) }
    var gestureSeekTargetMs by remember { mutableLongStateOf(0L) }
    var gestureSeekAccumPx by remember { mutableFloatStateOf(0f) }

    // Landscape quick-switch state:
    // - Swipe up / down: next recommended video / previous watched video
    // - Swipe right: other similar uploads by the same UP uploader
    val landscapeWatchHistory = remember { mutableStateListOf<BiliVideoItem>() }
    val landscapeVisitedBvids = remember { mutableSetOf<String>() }
    var authorSimilarVideos by remember { mutableStateOf<List<BiliVideoItem>>(emptyList()) }
    var isLoadingAuthorVideos by remember { mutableStateOf(false) }
    var isLandscapeVerticalSwiping by remember { mutableStateOf(false) }
    var landscapeVerticalDragPx by remember { mutableFloatStateOf(0f) }
    var isLandscapeRightSwiping by remember { mutableStateOf(false) }
    var landscapeRightSwipePx by remember { mutableFloatStateOf(0f) }
    var horizontalDragMode by remember { mutableIntStateOf(0) } // 0 = undecided, 1 = seek, 2 = right UP swipe

    // Smooth finger-tracked & spring-driven slide transition for landscape video switching
    val landscapeSlideY = remember { Animatable(0f) }
    val landscapeSlideX = remember { Animatable(0f) }
    val landscapeSlideAlpha = remember { Animatable(1f) }
    var landscapeSlideAnimJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var landscapeIncomingVideo by remember { mutableStateOf<BiliVideoItem?>(null) }
    val landscapeSlideOutDistanceY = remember(density, configuration.screenHeightDp) {
        with(density) { configuration.screenHeightDp.coerceAtLeast(320).dp.toPx() }
    }
    val landscapeSlideOutDistanceX = remember(density) { with(density) { 280.dp.toPx() } }

    LaunchedEffect(isLandscape) {
        if (!isLandscape) {
            landscapeSlideAnimJob?.cancel()
            landscapeSlideY.snapTo(0f)
            landscapeSlideX.snapTo(0f)
            landscapeSlideAlpha.snapTo(1f)
            landscapeIncomingVideo = null
        }
    }

    fun animateLandscapeVerticalTransition(isSwipeUp: Boolean, onSwitchNow: () -> Unit) {
        landscapeSlideAnimJob?.cancel()
        landscapeSlideAnimJob = scope.launch {
            val exitY = if (isSwipeUp) -landscapeSlideOutDistanceY else landscapeSlideOutDistanceY
            // Smoothly finish sliding outgoing video out (shrinking/fading) while incoming card grows/brightens to 100% fullscreen!
            landscapeSlideY.animateTo(
                targetValue = exitY,
                animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing),
            )
            onSwitchNow()
            landscapeSlideY.snapTo(0f)
            landscapeSlideAlpha.snapTo(1f)
            landscapeIncomingVideo = null
        }
    }

    fun animateLandscapeRightTransition(onSwitchNow: () -> Unit) {
        landscapeSlideAnimJob?.cancel()
        landscapeSlideAnimJob = scope.launch {
            val alphaOutJob = launch {
                landscapeSlideAlpha.animateTo(0.08f, tween(durationMillis = 150, easing = FastOutLinearInEasing))
            }
            landscapeSlideX.animateTo(landscapeSlideOutDistanceX, tween(durationMillis = 165, easing = FastOutLinearInEasing))
            alphaOutJob.join()
            onSwitchNow()
            landscapeSlideX.snapTo(-landscapeSlideOutDistanceX * 0.82f)
            val alphaInJob = launch {
                landscapeSlideAlpha.animateTo(1f, tween(durationMillis = 250))
            }
            landscapeSlideX.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
            )
            alphaInJob.join()
        }
    }

    fun springBackLandscapeSlide() {
        landscapeSlideAnimJob?.cancel()
        landscapeSlideAnimJob = scope.launch {
            launch {
                landscapeSlideY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                )
            }
            launch {
                landscapeSlideX.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                )
            }
            landscapeSlideAlpha.animateTo(1f, tween(durationMillis = 180))
            landscapeIncomingVideo = null
        }
    }

    LaunchedEffect(video.bvid) {
        if (video.bvid.isNotBlank()) {
            landscapeVisitedBvids.add(video.bvid)
        }
        authorSimilarVideos = emptyList()
    }

    // Lazily prefetch same-UP similar videos whenever watching in landscape (delayed so stream startup stays P0)
    LaunchedEffect(video.bvid, video.authorMid, video.authorName, video.tname, isLandscape) {
        if (!isLandscape || video.isAcFun || video.isYouTube) return@LaunchedEffect
        if (video.authorMid <= 0L && video.authorName.isBlank()) return@LaunchedEffect
        delay(650L)
        isLoadingAuthorVideos = true
        val fetched = runCatching {
            biliApi.getAuthorSimilarVideos(
                mid = video.authorMid,
                authorName = video.authorName,
                authorAvatar = video.authorAvatar,
                currentBvid = video.bvid,
                currentTitle = video.title,
                currentTname = video.tname,
                relatedHint = relatedVideos,
            )
        }.getOrDefault(emptyList())
        authorSimilarVideos = fetched
        isLoadingAuthorVideos = false
    }

    fun pickNextRecommendedVideo(): BiliVideoItem? {
        val currentBv = video.bvid
        val dedup = aiMusicService.unifiedRecommendationEngine.dedupManager
        val activeProfile = com.bilipure.music.core.recommendation.RecommendationProfileStore.activeProfile.value
        val excKws = activeProfile.excludeKeywords.map { it.lowercase() }.toSet()
        // P0 Fix: NEVER silently fall back to already-watched / disliked videos when candidates are exhausted!
        return relatedVideos.firstOrNull { cand ->
            cand.bvid != currentBv &&
                cand.bvid !in landscapeVisitedBvids &&
                !dedup.isVideoBlocked(cand, extraExcludeKeywords = excKws).first
        }
    }

    fun pickNextAuthorSimilarVideo(): BiliVideoItem? {
        val currentBv = video.bvid
        val dedup = aiMusicService.unifiedRecommendationEngine.dedupManager
        val pool = authorSimilarVideos.ifEmpty {
            relatedVideos.filter { rel ->
                rel.bvid != currentBv && (
                    (video.authorMid > 0L && rel.authorMid == video.authorMid) ||
                        (video.authorName.isNotBlank() && rel.authorName.equals(video.authorName, ignoreCase = true))
                    )
            }
        }
        return pool.firstOrNull { cand ->
            cand.bvid != currentBv &&
                cand.bvid !in landscapeVisitedBvids &&
                !dedup.isVideoBlocked(cand).first
        }
    }

    fun switchToLandscapeVideo(target: BiliVideoItem, pushCurrentToHistory: Boolean, toastPrefix: String) {
        val currentPlayRes = com.bilipure.music.core.player.SharedVideoHandoffPool.getStreamCache(video.bvid)
        if (pushCurrentToHistory && video.bvid.isNotBlank()) {
            if (landscapeWatchHistory.lastOrNull()?.bvid != video.bvid) {
                landscapeWatchHistory.add(video)
                if (landscapeWatchHistory.size > 30) {
                    landscapeWatchHistory.removeAt(0)
                }
            }
        }
        // Try 0ms instant swap with pre-buffered adjacent ExoPlayer slot!
        val swapped = preloadPool.trySwapTo(
            targetBvid = target.bvid,
            currentBvid = video.bvid,
            currentPlayResult = currentPlayRes,
            currentActiveIndex = activeQualityIdx,
        )
        if (swapped != null) {
            pendingHandoffBvid = target.bvid
            exoPlayer = swapped.player
            val opts = swapped.playResult?.options.orEmpty()
            qualityOptions = opts
            activeQualityIdx = if (opts.isNotEmpty()) swapped.activeIndex.coerceIn(0, opts.lastIndex) else 0
            activeOption = opts.getOrNull(activeQualityIdx)
            isResolving = false
            isBuffering = swapped.player.playbackState == Player.STATE_BUFFERING
            isPlaying = swapped.player.isPlaying
        }
        landscapeVisitedBvids.add(video.bvid)
        landscapeVisitedBvids.add(target.bvid)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        video = target
        if (toastPrefix.isNotBlank()) {
            Toast.makeText(context, "$toastPrefix：${target.title}", Toast.LENGTH_SHORT).show()
        }
    }

    fun triggerLandscapeVerticalSwitch(isSwipeUp: Boolean) {
        if (!isSwipeUp && landscapeWatchHistory.isNotEmpty()) {
            val prev = landscapeWatchHistory.removeAt(landscapeWatchHistory.lastIndex)
            switchToLandscapeVideo(prev, pushCurrentToHistory = false, toastPrefix = "")
            return
        }
        val next = pickNextRecommendedVideo()
        if (next != null) {
            switchToLandscapeVideo(
                target = next,
                pushCurrentToHistory = true,
                toastPrefix = "",
            )
        } else {
            val curBv = video.bvid
            val dedup = aiMusicService.unifiedRecommendationEngine.dedupManager
            scope.launch {
                val fetched = runCatching {
                    val rel = biliApi.getRelatedVideos(curBv).filterNot { it.bvid == curBv }
                    val unseenRel = rel.filter { it.bvid !in landscapeVisitedBvids && !dedup.isVideoBlocked(it).first }
                    if (unseenRel.isNotEmpty()) {
                        unseenRel
                    } else {
                        val page = aiMusicService.unifiedRecommendationEngine.nextCursor("landscape:fallback", 20)
                        biliApi.getVideoHomeFeed(page = page)
                            .filter { it.bvid != curBv && it.bvid !in landscapeVisitedBvids && !dedup.isVideoBlocked(it).first }
                    }
                }.getOrDefault(emptyList())
                if (fetched.isNotEmpty()) {
                    relatedVideos = fetched
                    switchToLandscapeVideo(
                        target = fetched.first(),
                        pushCurrentToHistory = true,
                        toastPrefix = "",
                    )
                } else {
                    Toast.makeText(context, "暂时没有更多全新推荐视频", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun triggerLandscapeRightUpSwitch() {
        val candidate = pickNextAuthorSimilarVideo()
        if (candidate != null) {
            val upLabel = video.authorName.ifBlank { "该 UP 主" }
            switchToLandscapeVideo(
                target = candidate,
                pushCurrentToHistory = true,
                toastPrefix = "切换 $upLabel 同类稿件",
            )
            return
        }
        val snapVideo = video
        val snapRelated = relatedVideos
        scope.launch {
            isLoadingAuthorVideos = true
            val fetched = runCatching {
                biliApi.getAuthorSimilarVideos(
                    mid = snapVideo.authorMid,
                    authorName = snapVideo.authorName,
                    authorAvatar = snapVideo.authorAvatar,
                    currentBvid = snapVideo.bvid,
                    currentTitle = snapVideo.title,
                    currentTname = snapVideo.tname,
                    relatedHint = snapRelated,
                )
            }.getOrDefault(emptyList())
            isLoadingAuthorVideos = false
            if (fetched.isNotEmpty()) {
                authorSimilarVideos = fetched
                val nextUp = fetched.firstOrNull { it.bvid !in landscapeVisitedBvids && it.bvid != snapVideo.bvid }
                    ?: fetched.firstOrNull { it.bvid != snapVideo.bvid }
                if (nextUp != null) {
                    val upLabel = snapVideo.authorName.ifBlank { "该 UP 主" }
                    switchToLandscapeVideo(
                        target = nextUp,
                        pushCurrentToHistory = true,
                        toastPrefix = "切换 $upLabel 同类稿件",
                    )
                    return@launch
                }
            }
            Toast.makeText(context, "暂未找到该 UP 主的其他同类稿件", Toast.LENGTH_SHORT).show()
        }
    }

    val latestTriggerVerticalSwitch by rememberUpdatedState(::triggerLandscapeVerticalSwitch)
    val latestTriggerRightUpSwitch by rememberUpdatedState(::triggerLandscapeRightUpSwitch)

    BackHandler {
        when {
            showCommentsSheet -> showCommentsSheet = false
            showAiSheet -> showAiSheet = false
            showDanmakuSheet -> showDanmakuSheet = false
            showAspectSheet -> showAspectSheet = false
            showQualitySheet -> showQualitySheet = false
            isLandscape -> hostActivity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else -> handleNavigateBack()
        }
    }

    val currentQualityLabel = qualityOptions.getOrNull(activeQualityIdx)?.label ?: "1080P"
    val showLandscapeSplitPanel = isLandscape && (showCommentsSheet || showAiSheet)
    val landscapeSplitPanelWidth by animateDpAsState(
        targetValue = if (showLandscapeSplitPanel) 356.dp else 0.dp,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "landscapeSplitPanelWidth",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(end = if (isLandscape) landscapeSplitPanelWidth else 0.dp)
            .background(Color.Black),
    ) {
        // 1. Top Native 16:9 (or Fullscreen Landscape) Video Player with True Aspect-Ratio Engine + Danmaku
        Box(
            modifier = Modifier
                .then(
                    if (showFullscreenMode) {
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
                .pointerInput(exoPlayer) {
                    detectTapGestures(
                        onPress = {
                            try {
                                tryAwaitRelease()
                            } finally {
                                if (isLongPressBoosting) {
                                    isLongPressBoosting = false
                                    exoPlayer.playbackParameters = PlaybackParameters(latestPlaybackSpeed)
                                }
                            }
                        },
                        onTap = {
                            if (latestIsLandscape && latestHasLandscapeDrawer) {
                                showDanmakuSheet = false
                                showAspectSheet = false
                                showQualitySheet = false
                                showCommentsSheet = false
                                showAiSheet = false
                            } else {
                                showControls = !showControls
                            }
                        },
                        onDoubleTap = {
                            if (latestIsLandscape && latestIsLandscapeLocked) {
                                showControls = !showControls
                            } else if (latestIsLandscape && latestHasLandscapeDrawer) {
                                showDanmakuSheet = false
                                showAspectSheet = false
                                showQualitySheet = false
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (exoPlayer.isPlaying) {
                                    exoPlayer.pause()
                                    doubleTapFlashIsPlay = false
                                } else {
                                    exoPlayer.play()
                                    doubleTapFlashIsPlay = true
                                }
                                doubleTapFlashSeq++
                            }
                        },
                        onLongPress = {
                            if (!(latestIsLandscape && (latestHasLandscapeDrawer || latestIsLandscapeLocked))) {
                                if (!exoPlayer.isPlaying && exoPlayer.playbackState == Player.STATE_READY) {
                                    exoPlayer.play()
                                }
                                isLongPressBoosting = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                exoPlayer.playbackParameters = PlaybackParameters(1.5f)
                            }
                        },
                    )
                }
                .pointerInput(exoPlayer) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            if (latestIsLandscape && !latestIsLandscapeLocked && !latestHasLandscapeDrawer && !isLongPressBoosting && !isGestureSeeking && !isLandscapeRightSwiping) {
                                landscapeSlideAnimJob?.cancel()
                                isLandscapeVerticalSwiping = true
                                landscapeVerticalDragPx = 0f
                                landscapeIncomingVideo = null
                            }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            if (!isLandscapeVerticalSwiping) return@detectVerticalDragGestures
                            change.consume()
                            landscapeVerticalDragPx += dragAmount
                            val isGoingUp = landscapeVerticalDragPx < 0f
                            val previewTarget = if (isGoingUp) {
                                pickNextRecommendedVideo()
                            } else {
                                landscapeWatchHistory.lastOrNull() ?: pickNextRecommendedVideo()
                            }
                            if (previewTarget != null) {
                                landscapeIncomingVideo = previewTarget
                            }
                            val trackedY = (landscapeVerticalDragPx * 0.92f).coerceIn(
                                -landscapeSlideOutDistanceY * 0.96f,
                                landscapeSlideOutDistanceY * 0.96f,
                            )
                            scope.launch {
                                landscapeSlideY.snapTo(trackedY)
                            }
                        },
                        onDragEnd = {
                            if (isLandscapeVerticalSwiping) {
                                val deltaY = landscapeVerticalDragPx
                                isLandscapeVerticalSwiping = false
                                landscapeVerticalDragPx = 0f
                                if (kotlin.math.abs(deltaY) >= landscapeSwitchThresholdPx) {
                                    val isSwipeUp = deltaY < 0f
                                    animateLandscapeVerticalTransition(isSwipeUp) {
                                        latestTriggerVerticalSwitch(isSwipeUp)
                                    }
                                } else {
                                    springBackLandscapeSlide()
                                }
                            }
                        },
                        onDragCancel = {
                            isLandscapeVerticalSwiping = false
                            landscapeVerticalDragPx = 0f
                            springBackLandscapeSlide()
                        },
                    )
                }
                .pointerInput(exoPlayer) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            horizontalDragMode = 0
                            gestureSeekAccumPx = 0f
                            landscapeRightSwipePx = 0f
                            if (!latestIsLandscape) {
                                val totalDur = exoPlayer.duration.takeIf { it > 0L } ?: latestDurationMs
                                if (!isLongPressBoosting && totalDur > 0L) {
                                    horizontalDragMode = 1
                                    isGestureSeeking = true
                                    val start = exoPlayer.currentPosition.coerceIn(0L, totalDur)
                                    gestureSeekStartMs = start
                                    gestureSeekTargetMs = start
                                }
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (isLongPressBoosting || (latestIsLandscape && (latestHasLandscapeDrawer || latestIsLandscapeLocked)) || isLandscapeVerticalSwiping) {
                                return@detectHorizontalDragGestures
                            }
                            if (horizontalDragMode == 0 && latestIsLandscape) {
                                if (dragAmount > 1.5f) {
                                    horizontalDragMode = 2
                                    isLandscapeRightSwiping = true
                                    landscapeRightSwipePx = 0f
                                } else if (dragAmount < -1.5f) {
                                    val totalDur = exoPlayer.duration.takeIf { it > 0L } ?: latestDurationMs
                                    if (totalDur > 0L) {
                                        horizontalDragMode = 1
                                        isGestureSeeking = true
                                        val start = exoPlayer.currentPosition.coerceIn(0L, totalDur)
                                        gestureSeekStartMs = start
                                        gestureSeekTargetMs = start
                                        gestureSeekAccumPx = 0f
                                    }
                                }
                            }
                            when (horizontalDragMode) {
                                1 -> {
                                    if (!isGestureSeeking) return@detectHorizontalDragGestures
                                    val totalDur = exoPlayer.duration.takeIf { it > 0L } ?: latestDurationMs
                                    if (totalDur <= 0L) return@detectHorizontalDragGestures
                                    change.consume()
                                    gestureSeekAccumPx += dragAmount
                                    val widthPx = size.width.toFloat().coerceAtLeast(300f)
                                    val fullSwipeMs = totalDur.coerceAtMost(120_000L).coerceAtLeast(30_000L)
                                    val deltaMs = ((gestureSeekAccumPx / widthPx) * fullSwipeMs).toLong()
                                    gestureSeekTargetMs = (gestureSeekStartMs + deltaMs).coerceIn(0L, totalDur)
                                }
                                2 -> {
                                    change.consume()
                                    landscapeRightSwipePx = (landscapeRightSwipePx + dragAmount).coerceAtLeast(0f)
                                    val trackedX = (landscapeRightSwipePx * 0.62f).coerceIn(0f, landscapeSlideOutDistanceX * 0.85f)
                                    val trackedAlpha = (1f - (landscapeRightSwipePx / landscapeSwitchThresholdPx) * 0.24f)
                                        .coerceIn(0.68f, 1f)
                                    scope.launch {
                                        landscapeSlideX.snapTo(trackedX)
                                        landscapeSlideAlpha.snapTo(trackedAlpha)
                                    }
                                }
                            }
                        },
                        onDragEnd = {
                            when (horizontalDragMode) {
                                1 -> {
                                    if (isGestureSeeking) {
                                        exoPlayer.seekTo(gestureSeekTargetMs)
                                        positionMs = gestureSeekTargetMs
                                        isGestureSeeking = false
                                    }
                                }
                                2 -> {
                                    val dragX = landscapeRightSwipePx
                                    isLandscapeRightSwiping = false
                                    landscapeRightSwipePx = 0f
                                    if (dragX >= landscapeSwitchThresholdPx) {
                                        animateLandscapeRightTransition {
                                            latestTriggerRightUpSwitch()
                                        }
                                    } else {
                                        springBackLandscapeSlide()
                                    }
                                }
                            }
                            horizontalDragMode = 0
                        },
                        onDragCancel = {
                            isGestureSeeking = false
                            val wasRightSwiping = isLandscapeRightSwiping
                            isLandscapeRightSwiping = false
                            landscapeRightSwipePx = 0f
                            horizontalDragMode = 0
                            if (wasRightSwiping) springBackLandscapeSlide()
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            // True aspect-ratio TextureView container (shrinks, fades & darkens around edges as you swipe vertically!)
            val verticalProgress = if (isLandscape && landscapeSlideOutDistanceY > 1f) {
                (kotlin.math.abs(landscapeSlideY.value) / landscapeSlideOutDistanceY).coerceIn(0f, 1f)
            } else 0f
            val horizontalProgress = if (isLandscape && landscapeSlideOutDistanceX > 1f) {
                (kotlin.math.abs(landscapeSlideX.value) / landscapeSlideOutDistanceX).coerceIn(0f, 1f)
            } else 0f
            val outgoingScale = if (isLandscape) {
                1f - (0.15f * verticalProgress) - (0.06f * horizontalProgress)
            } else 1f
            val outgoingAlpha = if (isLandscape) {
                ((1f - 0.58f * verticalProgress) * landscapeSlideAlpha.value).coerceIn(0.18f, 1f)
            } else 1f
            val outgoingCornerDp = (verticalProgress * 22f).dp

            // Subtle dark ambient vignette around the shrinking outgoing video
            if (isLandscape && verticalProgress > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.20f * verticalProgress),
                                    Color.Black.copy(alpha = 0.78f * verticalProgress),
                                ),
                            )
                        ),
                )
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (isLandscape) {
                            translationY = landscapeSlideY.value
                            translationX = landscapeSlideX.value
                            scaleX = outgoingScale
                            scaleY = outgoingScale
                            alpha = outgoingAlpha
                        }
                    }
                    .clip(RoundedCornerShape(outgoingCornerDp))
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
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (isLandscape) {
                            translationY = landscapeSlideY.value
                            translationX = landscapeSlideX.value
                            scaleX = outgoingScale
                            scaleY = outgoingScale
                            alpha = outgoingAlpha
                        }
                    },
            )

            // Incoming Next/Previous Video Card peeking in during vertical swipe:
            // Uses the shared dual-direction pre-buffered ExoPlayer pool (`nextSlot` for UP, `prevSlot` for DOWN)
            // so both live drag preview AND post-swipe playback are 0ms instant with zero duplicate downloads!
            LandscapeIncomingVideoPreviewHost(
                isLandscape = isLandscape,
                nextTarget = pickNextRecommendedVideo(),
                prevTarget = landscapeWatchHistory.lastOrNull(),
                incomingCardVideo = landscapeIncomingVideo,
                verticalProgress = verticalProgress,
                slideY = landscapeSlideY.value,
                slideOutDistanceY = landscapeSlideOutDistanceY,
                biliApi = biliApi,
                preloadPool = preloadPool,
            )

            // Long-Press 3.0x Speed Indicator Pill (top center, Bilibili style!)
            androidx.compose.animation.AnimatedVisibility(
                visible = isLongPressBoosting,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (isLandscape) 18.dp else 10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xBA111318))
                        .border(0.8.dp, biliPink.copy(alpha = 0.65f), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = null,
                        tint = biliPink,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "1.5x 倍速播放中",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            // Horizontal Swipe Seek Preview HUD (center floating pill while dragging left/right)
            androidx.compose.animation.AnimatedVisibility(
                visible = isGestureSeeking && durationMs > 0L,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center),
            ) {
                val deltaSec = ((gestureSeekTargetMs - gestureSeekStartMs) / 1000L).toInt()
                val deltaLabel = when {
                    deltaSec > 0 -> "+${deltaSec}s"
                    deltaSec < 0 -> "${deltaSec}s"
                    else -> "0s"
                }
                val seekFraction = if (durationMs > 0L) {
                    (gestureSeekTargetMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xC4111318))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${formatVideoDuration((gestureSeekTargetMs / 1000L).toInt())} / ${formatVideoDuration((durationMs / 1000L).toInt())}",
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = deltaLabel,
                            color = biliPink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(126.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.28f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(seekFraction)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(biliPink),
                        )
                    }
                }
            }

            // Landscape Right-Swipe Same-UP Similar Video Preview HUD
            androidx.compose.animation.AnimatedVisibility(
                visible = isLandscape && isLandscapeRightSwiping && landscapeRightSwipePx > 18f,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 28.dp),
            ) {
                val progress = (landscapeRightSwipePx / landscapeSwitchThresholdPx).coerceIn(0f, 1f)
                val ready = progress >= 1f
                val previewUp = pickNextAuthorSimilarVideo()
                val upName = video.authorName.ifBlank { "该 UP 主" }
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xD9151026))
                        .border(
                            width = 1.dp,
                            color = if (ready) Color(0xFFFF85AF) else Color(0x55FF85AF),
                            shape = RoundedCornerShape(16.dp),
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = if (ready) Color(0xFFFFB3CE) else Color(0xFFFF5C93),
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (ready) "松手看「$upName」同类稿件" else "右滑看「$upName」同类稿件",
                            color = Color(0xFFF5F0FF),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = when {
                            previewUp != null -> buildString {
                                if (previewUp.tname.isNotBlank()) append("[${previewUp.tname}] ")
                                append(previewUp.title)
                            }
                            isLoadingAuthorVideos -> "正在匹配该 UP 主的同类视频…"
                            else -> "松手后立即加载该 UP 主同类稿件"
                        },
                        color = Color(0xFFC4B8DC),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(240.dp),
                    )
                    Box(
                        modifier = Modifier
                            .width(160.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.22f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(if (ready) Color(0xFFFFB3CE) else Color(0xFFFF5C93)),
                        )
                    }
                }
            }

            // Double-Tap Play / Pause Center Flash Feedback
            androidx.compose.animation.AnimatedVisibility(
                visible = doubleTapFlashIsPlay != null && !showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color(0x88000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (doubleTapFlashIsPlay == true) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }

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
            if (isLandscape) {
                LandscapePlayerControlsOverlay(
                    video = video,
                    showControls = showControls,
                    isLandscapeLocked = isLandscapeLocked,
                    showBrightnessCapsule = showBrightnessCapsule,
                    showVolumeCapsule = showVolumeCapsule,
                    brightnessFraction = brightnessFraction,
                    volumeFraction = volumeFraction,
                    isPlaying = isPlaying,
                    isFollowing = isFollowing,
                    isLiking = isLiking,
                    totalComments = totalComments,
                    danmakuEnabled = danmakuConfig.enabled,
                    playbackSpeed = playbackSpeed,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    isDraggingSlider = isDraggingSlider,
                    sliderDragFraction = sliderDragFraction,
                    isGestureSeeking = isGestureSeeking,
                    gestureSeekTargetMs = gestureSeekTargetMs,
                    adSegments = if (aiAdSkipEnabled) detectedAdSegments else emptyList(),
                    onExitLandscape = {
                        hostActivity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    },
                    onUnlockScreen = { isLandscapeLocked = false },
                    onLockScreen = {
                        showBrightnessCapsule = false
                        showVolumeCapsule = false
                        isLandscapeLocked = true
                        Toast.makeText(context, "屏幕已锁定", Toast.LENGTH_SHORT).show()
                    },
                    onOpenBrightnessCapsule = {
                        showVolumeCapsule = false
                        showBrightnessCapsule = true
                        capsuleInteractSeq++
                    },
                    onOpenVolumeCapsule = {
                        showBrightnessCapsule = false
                        audioManager?.let { am ->
                            val maxV = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val curV = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                            volumeFraction = (curV.toFloat() / maxV.toFloat()).coerceIn(0f, 1f)
                        }
                        showVolumeCapsule = true
                        capsuleInteractSeq++
                    },
                    onBrightnessChange = { applyScreenBrightness(it) },
                    onVolumeChange = { applyMediaVolume(it) },
                    onTogglePlayPause = {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                    },
                    onShareVideo = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "${video.title}\nhttps://www.bilibili.com/video/${video.bvid}",
                            )
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(shareIntent, "转发视频"))
                        }
                    },
                    onToggleFollow = {
                        if (!isFollowing && video.authorMid > 0L) {
                            val next = !video.isAuthorFollowed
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
                                        video = video.copy(isAuthorFollowed = !next)
                                        Toast.makeText(context, err.message ?: "操作失败", Toast.LENGTH_SHORT).show()
                                    }
                                isFollowing = false
                            }
                        }
                    },
                    onToggleLike = {
                        if (!isLiking) {
                            val prev = video
                            val nextLiked = !prev.isLiked
                            video = prev.copy(
                                isLiked = nextLiked,
                                likeCount = (prev.likeCount + if (nextLiked) 1L else -1L).coerceAtLeast(0L),
                            )
                            isLiking = true
                            scope.launch {
                                biliApi.toggleVideoLike(prev.bvid, nextLiked)
                                    .onFailure { err ->
                                        video = prev
                                        Toast.makeText(context, err.message ?: "点赞失败", Toast.LENGTH_SHORT).show()
                                    }
                                isLiking = false
                            }
                        }
                    },
                    onOpenComments = {
                        showAiSheet = false
                        showDanmakuSheet = false
                        showAspectSheet = false
                        showQualitySheet = false
                        showControls = false
                        showCommentsSheet = true
                    },
                    onOpenFavorite = { showFavFolderSheet = true },
                    onOpenAiAnalysis = {
                        showCommentsSheet = false
                        showDanmakuSheet = false
                        showAspectSheet = false
                        showQualitySheet = false
                        showControls = false
                        showAiSheet = true
                    },
                    onToggleDanmaku = {
                        val nextEnabled = !danmakuConfig.enabled
                        preferences.updateDanmakuConfig(danmakuConfig.copy(enabled = nextEnabled))
                        Toast.makeText(
                            context,
                            if (nextEnabled) "弹幕已开启" else "弹幕已关闭",
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    onOpenDanmakuSettings = {
                        showAspectSheet = false
                        showQualitySheet = false
                        showDanmakuSheet = true
                        showControls = false
                    },
                    onCycleSpeed = {
                        val speeds = listOf(1.0f, 1.25f, 1.5f, 2.0f, 0.75f)
                        val next = speeds[(speeds.indexOf(playbackSpeed) + 1) % speeds.size]
                        playbackSpeed = next
                        exoPlayer.playbackParameters = PlaybackParameters(next)
                    },
                    onOpenMore = { showMoreSheet = true },
                    onSliderChange = { frac ->
                        isDraggingSlider = true
                        sliderDragFraction = frac
                    },
                    onSliderFinished = {
                        val target = (sliderDragFraction * durationMs).toLong().coerceAtLeast(0L)
                        exoPlayer.seekTo(target)
                        positionMs = target
                        isDraggingSlider = false
                    },
                )
            } else {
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
                                            handleNavigateBack()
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

                    // Center control: clean Play/Pause button (horizontal swipe adjusts progress)
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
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

                    // Bottom scrubber bar: Time + Little TV Custom Thumb Slider + Fullscreen Toggle (raised in landscape!)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(
                                start = if (isLandscape) 20.dp else 12.dp,
                                end = if (isLandscape) 20.dp else 12.dp,
                                top = 4.dp,
                                bottom = if (isLandscape) 24.dp else 6.dp,
                            ),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            val displayPos = when {
                                isDraggingSlider -> (sliderDragFraction * durationMs).toLong()
                                isGestureSeeking -> gestureSeekTargetMs
                                else -> positionMs
                            }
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
                        val activeFraction = when {
                            isDraggingSlider -> sliderDragFraction
                            isGestureSeeking && durationMs > 0L -> (gestureSeekTargetMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                            else -> progress
                        }
                        Slider(
                            value = activeFraction,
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
                            thumb = {
                                Box(
                                    modifier = Modifier.size(if (isDraggingSlider) 24.dp else 20.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    BiliPinkLittleTvIcon(
                                        size = if (isDraggingSlider) 24.dp else 20.dp,
                                        pinkColor = biliPink,
                                        fillColor = Color.White,
                                    )
                                }
                            },
                            track = { sliderState ->
                                val fraction = sliderState.value.coerceIn(0f, 1f)
                                val totalDurSec = (durationMs / 1000f).coerceAtLeast(1f)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.5.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.White.copy(alpha = 0.32f)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(fraction)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(50))
                                            .background(biliPink),
                                    )
                                    // Highlight AI-detected sponsor / ad ranges directly on the scrubber track
                                    if (aiAdSkipEnabled && detectedAdSegments.isNotEmpty() && durationMs > 0L) {
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            detectedAdSegments.forEach { seg ->
                                                val sFrac = (seg.startSec / totalDurSec).coerceIn(0f, 1f)
                                                val eFrac = (seg.endSec / totalDurSec).coerceIn(sFrac, 1f)
                                                val xStart = size.width * sFrac
                                                val w = (size.width * (eFrac - sFrac)).coerceAtLeast(4f)
                                                drawRect(
                                                    color = Color(0xFFFFB020),
                                                    topLeft = Offset(xStart, 0f),
                                                    size = androidx.compose.ui.geometry.Size(w, size.height),
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(28.dp),
                            )
                        }
                    }
                }
            }

            // Floating AI Ad-Skip / Auto-Skip Undo Pill (visible over video even when controls are hidden!)
            val currentUndoBanner = undoAutoSkipBanner
            val showAdOverlayPill = aiAdSkipEnabled && (activeAdSegment != null || currentUndoBanner != null)
            androidx.compose.animation.AnimatedVisibility(
                visible = showAdOverlayPill,
                enter = fadeIn(tween(180)) + slideInHorizontally(initialOffsetX = { it / 3 }),
                exit = fadeOut(tween(180)) + slideOutHorizontally(targetOffsetX = { it / 3 }),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = if (isLandscape) 24.dp else 12.dp,
                        bottom = if (showControls) (if (isLandscape) 118.dp else 58.dp) else (if (isLandscape) 28.dp else 14.dp),
                    ),
            ) {
                if (currentUndoBanner != null) {
                    val (skippedSeg, prevPosMs) = currentUndoBanner
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xD910141E))
                            .border(0.9.dp, Color(0x88FFB020), RoundedCornerShape(50))
                            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FastForward,
                            contentDescription = null,
                            tint = Color(0xFFFFB020),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "已自动跳过广告 · ${skippedSeg.label}",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color(0x33FFFFFF))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    dismissedAdKeys = dismissedAdKeys + skippedSeg.stableKey
                                    undoAutoSkipBanner = null
                                    exoPlayer.seekTo(prevPosMs.coerceAtLeast(0L))
                                    positionMs = prevPosMs.coerceAtLeast(0L)
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "撤销",
                                color = Color(0xFFFFD166),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                } else if (activeAdSegment != null) {
                    val seg = activeAdSegment
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xE010141E))
                            .border(1.dp, Color(0xAAFFB020), RoundedCornerShape(50))
                            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val targetMs = (seg.endSec * 1000L).coerceAtMost((durationMs - 500L).coerceAtLeast(0L))
                                    dismissedAdKeys = dismissedAdKeys + seg.stableKey
                                    exoPlayer.seekTo(targetMs)
                                    positionMs = targetMs
                                    Toast.makeText(
                                        context,
                                        "已跳过广告（→ ${formatVideoDuration(seg.endSec)}）",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FastForward,
                                contentDescription = null,
                                tint = Color(0xFFFFB020),
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "跳过广告 · ${seg.label} → ${formatVideoDuration(seg.endSec)}",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(0x28FFFFFF))
                                .clickable {
                                    dismissedAdKeys = dismissedAdKeys + seg.stableKey
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "×",
                                color = Color(0xCCFFFFFF),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // Landscape Translucent Right-Side Drawers (unified 260ms enter / 210ms exit via BiliPureMotion!)
            val reducedMotionDrawers = com.bilipure.music.ui.theme.LocalReducedMotion.current
            androidx.compose.animation.AnimatedVisibility(
                visible = isLandscape && showDanmakuSheet,
                enter = com.bilipure.music.ui.theme.BiliPureMotion.rightDrawerEnter(reducedMotionDrawers),
                exit = com.bilipure.music.ui.theme.BiliPureMotion.rightDrawerExit(reducedMotionDrawers),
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
                enter = com.bilipure.music.ui.theme.BiliPureMotion.rightDrawerEnter(reducedMotionDrawers),
                exit = com.bilipure.music.ui.theme.BiliPureMotion.rightDrawerExit(reducedMotionDrawers),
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
                enter = com.bilipure.music.ui.theme.BiliPureMotion.rightDrawerEnter(reducedMotionDrawers),
                exit = com.bilipure.music.ui.theme.BiliPureMotion.rightDrawerExit(reducedMotionDrawers),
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
        if (!showFullscreenMode) {
            LazyColumn(
                state = portraitListState,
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

                        // `@author · 391万次观看 · 4天前 · 更多`
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val statsLine = buildList {
                                if (video.authorName.isNotBlank()) add("@${video.authorName}")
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
                                    .background(palette.softPillBg)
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
                                                palette.softPillBg
                                            } else {
                                                palette.accentFill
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
                                            palette.onAccentFill
                                        },
                                    )
                                }
                            }

                            // Action Icons Row: Like | Coin | Favorite (grouped for 一键三连!) | DeepSeek AI (4th) | More
                            PortraitWatchActionRow(
                                bvid = video.bvid,
                                isLiked = video.isLiked,
                                isCoined = video.isCoined,
                                isFavorited = video.isFavorited,
                                hasAiMessages = aiMessages.isNotEmpty(),
                                coinBurstSignal = coinBurstSignal,
                                activeAccent = biliPink,
                                inactiveTint = palette.textPrimary,
                                onToggleLike = {
                                    if (isLiking) return@PortraitWatchActionRow
                                    val prev = video
                                    val nextLiked = !prev.isLiked
                                    val nextCnt = (prev.likeCount + if (nextLiked) 1L else -1L).coerceAtLeast(0L)
                                    video = prev.copy(isLiked = nextLiked, likeCount = nextCnt)
                                    isLiking = true
                                    scope.launch {
                                        biliApi.toggleVideoLike(prev.bvid, nextLiked)
                                            .onSuccess {
                                                if (nextLiked) {
                                                    aiMusicService.recommendationEngine.recordBehavior(
                                                        type = RecContentType.VIDEO,
                                                        contentId = prev.bvid,
                                                        behavior = RecBehaviorType.LIKE,
                                                        title = prev.title,
                                                        authorMid = prev.authorMid,
                                                        category = prev.tname,
                                                        coverUrl = prev.coverUrl,
                                                        durationSec = prev.durationSec,
                                                    )
                                                }
                                            }
                                            .onFailure { err ->
                                                video = prev
                                                Toast.makeText(context, err.message ?: "点赞失败", Toast.LENGTH_SHORT).show()
                                            }
                                        isLiking = false
                                    }
                                },
                                onTripleAction = {
                                    val prev = video
                                    val needLike = !prev.isLiked
                                    val needCoin = !prev.isCoined && prev.aid > 0L
                                    val needFav = !prev.isFavorited && prev.aid > 0L
                                    video = prev.copy(
                                        isLiked = true,
                                        likeCount = if (needLike) prev.likeCount + 1L else prev.likeCount,
                                        isCoined = if (prev.aid > 0L) true else prev.isCoined,
                                        coinCount = if (needCoin) prev.coinCount + 2L else prev.coinCount,
                                        isFavorited = if (prev.aid > 0L) true else prev.isFavorited,
                                        favoriteCount = if (needFav) prev.favoriteCount + 1L else prev.favoriteCount,
                                    )
                                    coinBurstSignal++
                                    scope.launch {
                                        val failures = mutableListOf<String>()
                                        if (needLike) {
                                            biliApi.toggleVideoLike(prev.bvid, true)
                                                .onFailure { failures.add("点赞") }
                                        }
                                        if (needCoin) {
                                            biliApi.coinVideo(prev.aid, multiply = 2, selectLike = false)
                                                .onFailure { failures.add("投币") }
                                        }
                                        if (needFav) {
                                            biliApi.toggleVideoFavorite(prev.aid, true)
                                                .onFailure { failures.add("收藏") }
                                        }
                                        val msg = if (failures.isEmpty()) {
                                            "一键三连成功！"
                                        } else {
                                            "三连已完成（${failures.joinToString("/")}需登录或已操作）"
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onClickCoin = {
                                    if (isCoining) return@PortraitWatchActionRow
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (video.aid <= 0L) {
                                        Toast.makeText(context, "视频信息加载中，请稍候", Toast.LENGTH_SHORT).show()
                                    } else {
                                        showCoinSheet = true
                                    }
                                },
                                onClickFavorite = {
                                    if (isSavingFav) return@PortraitWatchActionRow
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (video.aid <= 0L) {
                                        Toast.makeText(context, "视频信息加载中，请稍候", Toast.LENGTH_SHORT).show()
                                    } else {
                                        showFavFolderSheet = true
                                    }
                                },
                                onClickAi = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showAiSheet = true
                                },
                                onClickMore = { showMoreSheet = true },
                            )
                        }

                        // Compact YouTube Comments Preview Card (taps straight into full CommentsSheet!)
                        Spacer(Modifier.height(4.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.softPillBg)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    aiMusicService.recommendationEngine.recordBehavior(
                                        type = RecContentType.VIDEO,
                                        contentId = video.bvid,
                                        behavior = RecBehaviorType.OPEN_COMMENTS,
                                        title = video.title,
                                        authorMid = video.authorMid,
                                        category = video.tname,
                                        coverUrl = video.coverUrl,
                                        durationSec = video.durationSec,
                                    )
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
                        onClick = { navigateToRelatedVideo(rel) },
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
                LittleTvSheetRow(
                    icon = Icons.Rounded.Download,
                    label = if (isVideoDownloading) {
                        "下载中 (${(videoDownloadProgress * 100).toInt()}%) · 查看进度"
                    } else {
                        "下载视频到手机本地"
                    },
                ) {
                    showMoreSheet = false
                    showDownloadSheet = true
                }
                LittleTvSheetRow(Icons.Rounded.AspectRatio, "画面比例（当前：${aspectMode.label}）") {
                    showMoreSheet = false
                    showAspectSheet = true
                }
                LittleTvSheetRow(
                    icon = Icons.Rounded.FastForward,
                    label = when {
                        !aiAdSkipEnabled -> "AI 识别跳广告（已关闭 · 点击开启）"
                        isScanningAds -> "AI 识别跳广告（正在分析字幕与弹幕…）"
                        detectedAdSegments.isNotEmpty() ->
                            "AI 识别跳广告（发现 ${detectedAdSegments.size} 段 · ${if (aiAdAutoSkip) "自动跳过" else "一键跳过"}）"
                        adScanSummary.isNotBlank() -> "AI 识别跳广告（$adScanSummary）"
                        else -> "AI 识别跳广告（${if (aiAdAutoSkip) "自动跳过已开" else "手动点击跳过"}）"
                    },
                ) {
                    if (!aiAdSkipEnabled) {
                        preferences.setAiAdSkipEnabled(true)
                        Toast.makeText(context, "已开启 AI 视频广告识别", Toast.LENGTH_SHORT).show()
                    } else {
                        val nextAuto = !aiAdAutoSkip
                        preferences.setAiAdAutoSkip(nextAuto)
                        Toast.makeText(
                            context,
                            if (nextAuto) "已切换为高置信度广告自动跳过" else "已切换为广告浮窗一键跳过",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
                if (aiAdSkipEnabled && !video.isAcFun && !video.isYouTube) {
                    LittleTvSheetRow(
                        icon = com.bilipure.music.ui.components.DeepSeekIcons.Whale,
                        label = if (isScanningAds) "正在用 DeepSeek 重新识别本视频广告…" else "重新用 DeepSeek 识别本视频广告片段",
                    ) {
                        if (!isDeepSeekConfigured) {
                            showMoreSheet = false
                            onOpenDeepSeekConfig()
                        } else if (!isScanningAds) {
                            dismissedAdKeys = emptySet()
                            autoSkippedAdKeys = emptySet()
                            adScanNonce++
                            showMoreSheet = false
                            Toast.makeText(context, "正在通过 DeepSeek 深度分析视频广告片段…", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                LittleTvSheetRow(Icons.Rounded.Tune, "弹幕设置（${if (danmakuConfig.enabled) "已开启 · ${danmakuList.size}条" else "已关闭"}）") {
                    showMoreSheet = false
                    showDanmakuSheet = true
                }
                LittleTvSheetRow(Icons.Rounded.Headphones, "仅听音频（转入 MikuMiku 后台播放）") {
                    showMoreSheet = false
                    exoPlayer.pause()
                    onPlayAudioOnly(video.toAudioTrack())
                }
                LittleTvSheetRow(Icons.Rounded.Share, "分享视频链接") {
                    showMoreSheet = false
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "${video.title}\nhttps://www.bilibili.com/video/${video.bvid}")
                    }
                    context.startActivity(Intent.createChooser(send, "分享视频"))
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
                HorizontalDivider(color = palette.divider)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showMoreSheet = false
                            showReportSheet = true
                        }
                        .padding(horizontal = 4.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Flag,
                        contentDescription = null,
                        tint = Color(0xFFE53935),
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "举报该视频",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFE53935),
                    )
                }
            }
        }
    }

    // Local Video Download Sheet (choose Kind + Video Quality + live progress!)
    if (showDownloadSheet) {
        var pickedKind by remember { mutableStateOf(LocalVideoKind.FULL_MP4) }
        var pickedQualityIdx by remember(qualityOptions, activeQualityIdx) {
            mutableIntStateOf(activeQualityIdx.coerceIn(0, (qualityOptions.size - 1).coerceAtLeast(0)))
        }
        ModalBottomSheet(
            onDismissRequest = { showDownloadSheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "下载视频到手机本地",
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )

                // 1. Download Kind Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "下载种类",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textSecondary,
                    )
                    LocalVideoKind.entries.forEach { kind ->
                        val selected = kind == pickedKind
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) palette.accentSoft else palette.bgElevated)
                                .border(
                                    width = if (selected) 1.dp else 0.dp,
                                    color = if (selected) biliPink else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .clickable(enabled = !isVideoDownloading) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    pickedKind = kind
                                }
                                .padding(horizontal = 13.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = kind.label,
                                    fontSize = 13.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (selected) biliPink else palette.textPrimary,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = kind.desc,
                                    fontSize = 11.sp,
                                    color = palette.textSecondary,
                                )
                            }
                            if (selected) {
                                Text("已选", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = biliPink)
                            }
                        }
                    }
                }

                // 2. Video Quality Selector (shown for full video & video-only MP4)
                if (pickedKind.usesVideoQuality && qualityOptions.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "视频清晰度",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            qualityOptions.forEachIndexed { idx, opt ->
                                val selected = idx == pickedQualityIdx
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) palette.accentSoft else palette.bgElevated)
                                        .border(
                                            width = if (selected) 1.dp else 0.dp,
                                            color = if (selected) biliPink else Color.Transparent,
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                        .clickable(enabled = !isVideoDownloading) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            pickedQualityIdx = idx
                                        }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = opt.label,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) biliPink else palette.textPrimary,
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Progress bar or Start Download button
                if (isVideoDownloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = videoDownloadStage.ifBlank { "准备下载…" },
                                fontSize = 12.5.sp,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${(videoDownloadProgress * 100).toInt()}%",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = biliPink,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { videoDownloadProgress.coerceIn(0f, 1f) },
                            color = biliPink,
                            trackColor = palette.bgElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clip(RoundedCornerShape(50))
                                .background(palette.bgElevated)
                                .clickable {
                                    videoDownloadJob?.cancel()
                                    isVideoDownloading = false
                                    videoDownloadStage = ""
                                    videoDownloadProgress = 0f
                                    Toast.makeText(context, "已取消下载", Toast.LENGTH_SHORT).show()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("取消下载", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
                        }
                    }
                } else {
                    val chosenOption = qualityOptions.getOrNull(pickedQualityIdx) ?: qualityOptions.firstOrNull()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .pressableScale()
                            .clip(RoundedCornerShape(50))
                            .background(if (chosenOption != null || pickedKind == LocalVideoKind.COVER_JPG) biliPink else palette.bgElevated)
                            .clickable(enabled = chosenOption != null || pickedKind == LocalVideoKind.COVER_JPG) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val targetOpt = chosenOption ?: BiliVideoQualityOption(qn = 0, label = "原图", videoUrl = "")
                                val targetVideo = video
                                val targetKind = pickedKind
                                isVideoDownloading = true
                                videoDownloadProgress = 0.02f
                                videoDownloadStage = "正在准备下载…"
                                videoDownloadJob?.cancel()
                                videoDownloadJob = scope.launch {
                                    val res = videoDownloader.downloadVideo(
                                        video = targetVideo,
                                        option = targetOpt,
                                        kind = targetKind,
                                        onProgress = { stage, prog ->
                                            videoDownloadStage = stage
                                            videoDownloadProgress = prog
                                        },
                                    )
                                    isVideoDownloading = false
                                    res.onSuccess { done ->
                                        val sizeMb = "%.1f MB".format(done.sizeBytes / (1024.0 * 1024.0))
                                        Toast.makeText(
                                            context,
                                            "已保存到 ${done.relativeFolder}/${done.displayName}（$sizeMb）",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                        showDownloadSheet = false
                                    }.onFailure { err ->
                                        if (err !is kotlinx.coroutines.CancellationException) {
                                            Toast.makeText(context, err.message ?: "下载失败，请稍后重试", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        val btnText = if (pickedKind.usesVideoQuality && chosenOption != null) {
                            "下载 ${pickedKind.shortLabel} · ${chosenOption.label}"
                        } else {
                            "开始下载 ${pickedKind.shortLabel}"
                        }
                        Text(
                            text = btnText,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }

    // Video Report Sheet (Bilibili standard report categories + optional detail)
    if (showReportSheet) {
        val reportReasons = remember {
            listOf(
                9 to "违法违禁",
                2 to "色情低俗",
                3 to "赌博诈骗",
                7 to "人身攻击 / 引战",
                6 to "虚假信息 / 标题党",
                4 to "内容侵权 / 搬运",
                1 to "垃圾广告 / 刷屏",
                8 to "其他问题",
            )
        }
        var selectedReason by remember { mutableStateOf(reportReasons.first()) }
        var reportDetail by remember { mutableStateOf("") }
        var isSubmittingReport by remember { mutableStateOf(false) }

        ModalBottomSheet(
            onDismissRequest = { if (!isSubmittingReport) showReportSheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "举报该视频",
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Text(
                    text = "请选择举报原因，登录 B 站账号时将同步提交至官方审核",
                    fontSize = 12.sp,
                    color = palette.textSecondary,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    reportReasons.forEach { item ->
                        val picked = item.first == selectedReason.first
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (picked) Color(0x1FE53935) else palette.bgElevated)
                                .border(
                                    width = if (picked) 1.dp else 0.dp,
                                    color = if (picked) Color(0xFFE53935) else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedReason = item
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = item.second,
                                fontSize = 12.5.sp,
                                fontWeight = if (picked) FontWeight.Bold else FontWeight.Medium,
                                color = if (picked) Color(0xFFE53935) else palette.textPrimary,
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.bgElevated)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                ) {
                    if (reportDetail.isEmpty()) {
                        Text(
                            text = "补充举报说明（选填）…",
                            fontSize = 13.sp,
                            color = palette.textMuted,
                        )
                    }
                    BasicTextField(
                        value = reportDetail,
                        onValueChange = { if (it.length <= 200) reportDetail = it },
                        textStyle = TextStyle(
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        ),
                        cursorBrush = SolidColor(biliPink),
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .pressableScale()
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFFE53935))
                        .clickable(enabled = !isSubmittingReport) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            isSubmittingReport = true
                            val targetAid = video.aid
                            scope.launch {
                                biliApi.reportVideo(
                                    aid = targetAid,
                                    reasonTid = selectedReason.first,
                                    reasonLabel = selectedReason.second,
                                    detail = reportDetail,
                                ).onSuccess { msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    showReportSheet = false
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "举报提交失败", Toast.LENGTH_SHORT).show()
                                }
                                isSubmittingReport = false
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isSubmittingReport) "正在提交…" else "提交举报",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
        }
    }

    // Bilibili Coin Picker Sheet (1枚 / 2枚硬币)
    if (showCoinSheet) {
        var alsoLike by remember { mutableStateOf(!video.isLiked) }
        ModalBottomSheet(
            onDismissRequest = { showCoinSheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
            scrimColor = Color(0x28000000),
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "给 UP 主投上硬币",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    listOf(1 to "投 1 枚硬币", 2 to "投 2 枚硬币").forEach { (num, label) ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .pressableScale()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.accentSoft)
                                .border(1.dp, biliPink.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                .clickable(enabled = !isCoining) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showCoinSheet = false
                                    isCoining = true
                                    val prev = video
                                    val wantLike = alsoLike && !prev.isLiked
                                    scope.launch {
                                        biliApi.coinVideo(
                                            aid = prev.aid,
                                            multiply = num,
                                            selectLike = wantLike,
                                        ).onSuccess {
                                            video = prev.copy(
                                                isCoined = true,
                                                coinCount = prev.coinCount + num,
                                                isLiked = prev.isLiked || wantLike,
                                                likeCount = prev.likeCount + if (wantLike) 1L else 0L,
                                            )
                                            coinBurstSignal++
                                            Toast.makeText(context, "投币成功！已投 $num 枚硬币", Toast.LENGTH_SHORT).show()
                                        }.onFailure { err ->
                                            Toast.makeText(context, err.message ?: "投币失败", Toast.LENGTH_SHORT).show()
                                        }
                                        isCoining = false
                                    }
                                }
                                .padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            BiliCoinGlyph(coined = true, activeColor = biliPink, inactiveColor = biliPink)
                            Text(
                                text = label,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = biliPink,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { alsoLike = !alsoLike }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (alsoLike) biliPink else Color.Transparent)
                            .border(1.2.dp, if (alsoLike) biliPink else palette.textMuted, RoundedCornerShape(5.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (alsoLike) {
                            Text("✓", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                    Text(
                        text = "同时点赞支持该视频",
                        fontSize = 13.sp,
                        color = palette.textSecondary,
                    )
                }
            }
        }
    }

    // Multi-Folder Bilibili Favorite Picker Sheet (choose 1 or more folders, or create new!)
    if (showFavFolderSheet) {
        var folders by remember { mutableStateOf<List<BiliVideoFavFolderOption>>(emptyList()) }
        var isLoadingFolders by remember { mutableStateOf(true) }
        var loadError by remember { mutableStateOf<String?>(null) }
        var initialSelectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
        var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
        var showCreateFolderRow by remember { mutableStateOf(false) }
        var newFolderTitle by remember { mutableStateOf("") }
        var newFolderPrivate by remember { mutableStateOf(false) }
        var isCreatingFolder by remember { mutableStateOf(false) }

        LaunchedEffect(video.aid) {
            isLoadingFolders = true
            loadError = null
            biliApi.getVideoFavoriteFolders(video.aid)
                .onSuccess { list ->
                    folders = list
                    val alreadyIn = list.filter { it.containsVideo }.map { it.mediaId }.toSet()
                    initialSelectedIds = alreadyIn
                    // Pre-check default folder when video is not yet in any folder for fast 1-tap confirm
                    selectedIds = if (alreadyIn.isNotEmpty()) {
                        alreadyIn
                    } else {
                        listOfNotNull(list.firstOrNull()?.mediaId).toSet()
                    }
                }
                .onFailure { err ->
                    loadError = err.message ?: "拉取 B 站收藏夹失败"
                }
            isLoadingFolders = false
        }

        ModalBottomSheet(
            onDismissRequest = { if (!isSavingFav) showFavFolderSheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
            scrimColor = Color(0x28000000),
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "选择收藏夹",
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                    if (loadError == null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.accentSoft)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showCreateFolderRow = !showCreateFolderRow
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = biliPink,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "新建收藏夹",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = biliPink,
                            )
                        }
                    }
                }

                if (showCreateFolderRow) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.bgElevated)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.bgSurface)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                        ) {
                            if (newFolderTitle.isEmpty()) {
                                Text("输入新收藏夹名称…", fontSize = 13.sp, color = palette.textMuted)
                            }
                            BasicTextField(
                                value = newFolderTitle,
                                onValueChange = { if (it.length <= 20) newFolderTitle = it },
                                singleLine = true,
                                textStyle = TextStyle(color = palette.textPrimary, fontSize = 13.5.sp),
                                cursorBrush = SolidColor(biliPink),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { newFolderPrivate = !newFolderPrivate }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (newFolderPrivate) biliPink else Color.Transparent)
                                        .border(1.2.dp, if (newFolderPrivate) biliPink else palette.textMuted, RoundedCornerShape(4.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (newFolderPrivate) Text("✓", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                                Text("设为私密收藏夹", fontSize = 12.sp, color = palette.textSecondary)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (newFolderTitle.isNotBlank() && !isCreatingFolder) biliPink else palette.textMuted.copy(alpha = 0.3f))
                                    .clickable(enabled = newFolderTitle.isNotBlank() && !isCreatingFolder) {
                                        val cleanTitle = newFolderTitle.trim()
                                        isCreatingFolder = true
                                        scope.launch {
                                            biliApi.createBiliFavFolder(
                                                title = cleanTitle,
                                                intro = "",
                                                isPrivate = newFolderPrivate,
                                            ).onSuccess { newId ->
                                                val created = BiliVideoFavFolderOption(
                                                    mediaId = newId,
                                                    title = cleanTitle,
                                                    mediaCount = 0,
                                                    isPrivate = newFolderPrivate,
                                                    containsVideo = false,
                                                )
                                                folders = listOf(created) + folders
                                                selectedIds = selectedIds + newId
                                                newFolderTitle = ""
                                                showCreateFolderRow = false
                                                Toast.makeText(context, "已创建「$cleanTitle」并勾选", Toast.LENGTH_SHORT).show()
                                            }.onFailure { err ->
                                                Toast.makeText(context, err.message ?: "新建收藏夹失败", Toast.LENGTH_SHORT).show()
                                            }
                                            isCreatingFolder = false
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = if (isCreatingFolder) "创建中…" else "创建",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }

                when {
                    isLoadingFolders -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = biliPink, strokeWidth = 2.4.dp, modifier = Modifier.size(28.dp))
                        }
                    }
                    !loadError.isNullOrBlank() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(loadError.orEmpty(), fontSize = 13.sp, color = palette.textSecondary)
                        }
                    }
                    folders.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("暂未找到 B 站收藏夹，点击右上角可新建", fontSize = 13.sp, color = palette.textSecondary)
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height((folders.size * 58).coerceIn(116, 320).dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(folders, key = { it.mediaId }) { folder ->
                                val checked = folder.mediaId in selectedIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (checked) palette.accentSoft else palette.bgElevated)
                                        .border(
                                            width = if (checked) 1.dp else 0.dp,
                                            color = if (checked) biliPink.copy(alpha = 0.55f) else Color.Transparent,
                                            shape = RoundedCornerShape(12.dp),
                                        )
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedIds = if (checked) selectedIds - folder.mediaId else selectedIds + folder.mediaId
                                        }
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = folder.title,
                                            fontSize = 14.sp,
                                            fontWeight = if (checked) FontWeight.Bold else FontWeight.Medium,
                                            color = if (checked) biliPink else palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "${if (folder.isPrivate) "私密" else "公开"} · ${folder.mediaCount} 个内容",
                                            fontSize = 11.5.sp,
                                            color = palette.textSecondary,
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(if (checked) biliPink else Color.Transparent)
                                            .border(
                                                width = 1.5.dp,
                                                color = if (checked) biliPink else palette.textMuted,
                                                shape = CircleShape,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (checked) {
                                            Text("✓", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        }
                                    }
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .pressableScale()
                                .clip(RoundedCornerShape(50))
                                .background(biliPink)
                                .clickable(enabled = !isSavingFav) {
                                    val addIds = (selectedIds - initialSelectedIds).toList()
                                    val delIds = (initialSelectedIds - selectedIds).toList()
                                    if (addIds.isEmpty() && delIds.isEmpty()) {
                                        showFavFolderSheet = false
                                        return@clickable
                                    }
                                    isSavingFav = true
                                    val targetAid = video.aid
                                    val finalHasFav = selectedIds.isNotEmpty()
                                    val pickedNames = folders.filter { it.mediaId in selectedIds }.map { it.title }
                                    scope.launch {
                                        biliApi.updateVideoFavoriteFolders(
                                            aid = targetAid,
                                            addMediaIds = addIds,
                                            delMediaIds = delIds,
                                        ).onSuccess {
                                            video = video.copy(isFavorited = finalHasFav)
                                        if (finalHasFav) {
                                            aiMusicService.recommendationEngine.recordBehavior(
                                                type = RecContentType.VIDEO,
                                                contentId = video.bvid,
                                                behavior = RecBehaviorType.FAVORITE,
                                                title = video.title,
                                                authorMid = video.authorMid,
                                                category = video.tname,
                                                coverUrl = video.coverUrl,
                                                durationSec = video.durationSec,
                                            )
                                        }
                                            val toastMsg = when {
                                                !finalHasFav -> "已取消 B 站收藏"
                                                pickedNames.size == 1 -> "已收藏至「${pickedNames.first()}」"
                                                else -> "已同步至 ${pickedNames.size} 个收藏夹"
                                            }
                                            Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
                                            showFavFolderSheet = false
                                        }.onFailure { err ->
                                            Toast.makeText(context, err.message ?: "收藏失败", Toast.LENGTH_SHORT).show()
                                        }
                                        isSavingFav = false
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = when {
                                    isSavingFav -> "正在保存…"
                                    selectedIds.isEmpty() && initialSelectedIds.isNotEmpty() -> "取消收藏"
                                    else -> "完成（已选 ${selectedIds.size} 个）"
                                },
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }

    // Portrait DeepSeek Video Intelligence Q&A Bottom Sheet (in landscape, AI opens in right split-screen panel!)
    if (!isLandscape && showAiSheet) {
        DeepSeekVideoAiSheet(
            video = video,
            aiContext = videoAiContext,
            isPreparingContext = isPreparingAiContext,
            starterQuestions = aiStarterQuestions,
            messages = aiMessages,
            isThinking = isAiThinking,
            isDeepSeekConfigured = isDeepSeekConfigured,
            selectedModel = aiModel,
            onSelectModel = { preferences.setVideoAiModel(it) },
            thinkingDepth = aiThinkingDepth,
            onSelectThinkingDepth = { preferences.setVideoAiThinkingDepth(it) },
            onAskQuestion = { q, isSummary -> submitVideoAiQuestion(q, isSummary, null) },
            onRequestAiMode = { kind ->
                submitVideoAiQuestion(
                    question = kind.labelZh,
                    isSummary = kind == com.bilipure.music.core.ai.AiCollectionKind.SUMMARY,
                    explicitKind = kind,
                )
            },
            onRecommendRelated = { recommendRelatedViaAi() },
            onClearChat = {
                aiRequestJob?.cancel()
                isAiThinking = false
                aiMessages = emptyList()
            },
            onSelectRelatedVideo = { rel ->
                showAiSheet = false
                navigateToRelatedVideo(rel)
            },
            onOpenDeepSeekConfig = {
                showAiSheet = false
                onOpenDeepSeekConfig()
            },
            onDismiss = { showAiSheet = false },
        )
    }

    // Portrait Full Bilibili Comments Sheet (in landscape, Comments & AI open in right split-screen panel!)
    if (!isLandscape && showCommentsSheet) {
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
            aiMusicService = aiMusicService,
            videoTitle = video.title,
            videoDesc = video.desc,
            videoAuthor = video.authorName,
            videoTname = video.tname,
            videoDurationSec = video.durationSec,
            isDeepSeekConfigured = isDeepSeekConfigured,
            onOpenDeepSeekConfig = onOpenDeepSeekConfig,
        )
    }

        // Landscape Right-Side Split-Screen Panel (Comments + AI Analysis; video shrinks to left & keeps playing!)
        if (isLandscape && landscapeSplitPanelWidth > 1.dp) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(landscapeSplitPanelWidth)
                    .fillMaxHeight()
                    .background(if (palette.isDark) Color(0xFF121215) else Color(0xFFF6FAFF))
                    .border(width = 0.6.dp, color = palette.divider),
            ) {
                VideoCommentsSheet(
                    track = video.toAudioTrack(),
                    cleanTitleEnabled = false,
                    api = biliApi,
                    isCurrentPlayingTrack = true,
                    onSeekToMs = { ms ->
                        exoPlayer.seekTo(ms.coerceAtLeast(0L))
                    },
                    onDismiss = {
                        showCommentsSheet = false
                        showAiSheet = false
                    },
                    aiMusicService = aiMusicService,
                    videoTitle = video.title,
                    videoDesc = video.desc,
                    videoAuthor = video.authorName,
                    videoTname = video.tname,
                    videoDurationSec = video.durationSec,
                    isDeepSeekConfigured = isDeepSeekConfigured,
                    onOpenDeepSeekConfig = onOpenDeepSeekConfig,
                    embeddedInSidePanel = true,
                    initialTab = if (showAiSheet && !showCommentsSheet) 1 else 0,
                )
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LandscapePlayerControlsOverlay(
    video: BiliVideoItem,
    showControls: Boolean,
    isLandscapeLocked: Boolean,
    showBrightnessCapsule: Boolean,
    showVolumeCapsule: Boolean,
    brightnessFraction: Float,
    volumeFraction: Float,
    isPlaying: Boolean,
    isFollowing: Boolean,
    isLiking: Boolean,
    totalComments: Long,
    danmakuEnabled: Boolean,
    playbackSpeed: Float,
    positionMs: Long,
    durationMs: Long,
    isDraggingSlider: Boolean,
    sliderDragFraction: Float,
    isGestureSeeking: Boolean,
    gestureSeekTargetMs: Long,
    adSegments: List<com.bilipure.music.core.ai.VideoAdSegment> = emptyList(),
    onExitLandscape: () -> Unit,
    onUnlockScreen: () -> Unit,
    onLockScreen: () -> Unit,
    onOpenBrightnessCapsule: () -> Unit,
    onOpenVolumeCapsule: () -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onTogglePlayPause: () -> Unit,
    onShareVideo: () -> Unit,
    onToggleFollow: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onOpenFavorite: () -> Unit,
    onOpenAiAnalysis: () -> Unit,
    onToggleDanmaku: () -> Unit,
    onOpenDanmakuSettings: () -> Unit,
    onCycleSpeed: () -> Unit,
    onOpenMore: () -> Unit,
    onSliderChange: (Float) -> Unit,
    onSliderFinished: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val palette = LocalBiliPurePalette.current
    val accentPurple = palette.brandAccent

    Box(modifier = Modifier.fillMaxSize()) {
        // Landscape Lock-Only Overlay (when locked, show only unlock button on tap)
        androidx.compose.animation.AnimatedVisibility(
            visible = showControls && isLandscapeLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 22.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color(0x88000000))
                    .border(1.dp, Color(0x66FF5C93), CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onUnlockScreen()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "解除锁定",
                    tint = Color(0xFFFF85AF),
                    modifier = Modifier.size(21.dp),
                )
            }
        }

        // Expanded Brightness Vertical Capsule
        androidx.compose.animation.AnimatedVisibility(
            visible = showBrightnessCapsule && !isLandscapeLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 22.dp),
        ) {
            LandscapeVerticalCapsuleSlider(
                fraction = brightnessFraction,
                icon = Icons.Rounded.WbSunny,
                onFractionChange = onBrightnessChange,
            )
        }

        // Expanded Volume Vertical Capsule
        androidx.compose.animation.AnimatedVisibility(
            visible = showVolumeCapsule && !isLandscapeLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 22.dp),
        ) {
            LandscapeVerticalCapsuleSlider(
                fraction = volumeFraction,
                icon = if (volumeFraction <= 0.01f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                onFractionChange = onVolumeChange,
            )
        }

        // Full Landscape Controls Overlay
        androidx.compose.animation.AnimatedVisibility(
            visible = showControls && !isLandscapeLocked,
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
                                Color(0x18000000),
                                Color(0xB8000000),
                            )
                        )
                    ),
            ) {
                // 1. Top Row: Back + Video Title + UP Author Pill | Right: Share ONLY
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopStart)
                        .padding(start = 18.dp, end = 18.dp, top = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                                    .clickable(onClick = onExitLandscape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBackIos,
                                    contentDescription = "退出横屏",
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            Text(
                                text = video.title,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onShareVideo()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "转发",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    if (video.authorName.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .padding(start = 36.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0x66000000))
                                .padding(start = 3.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            AsyncImage(
                                model = video.authorAvatar,
                                contentDescription = video.authorName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF222228)),
                            )
                            Text(
                                text = video.authorName,
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (video.isAuthorFollowed) Color(0x44FFFFFF) else accentPurple)
                                    .clickable(enabled = !isFollowing && video.authorMid > 0L) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleFollow()
                                    }
                                    .padding(horizontal = if (video.isAuthorFollowed) 8.dp else 5.dp, vertical = 3.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (video.isAuthorFollowed) {
                                    Text(
                                        text = "已关注",
                                        color = Color.White.copy(alpha = 0.88f),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "关注",
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Middle-Left: Brightness Circle Button
                if (!showBrightnessCapsule) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 22.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0x66000000))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenBrightnessCapsule()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = "亮度",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // 3. Middle-Right: Screen Lock + Volume Circle Button
                if (!showVolumeCapsule) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(0x66000000))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onLockScreen()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LockOpen,
                                contentDescription = "锁定屏幕",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(0x66000000))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenVolumeCapsule()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (volumeFraction <= 0.01f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "音量",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                // 4. Center Play / Pause button
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Color(0x52000000))
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "暂停" else "播放",
                        tint = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.size(34.dp),
                    )
                }

                // 5. Bottom Scrubber + Action Row
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val displayPos = when {
                        isDraggingSlider -> (sliderDragFraction * durationMs).toLong()
                        isGestureSeeking -> gestureSeekTargetMs
                        else -> positionMs
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = formatVideoDuration((displayPos / 1000L).toInt()),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "/ ${formatVideoDuration((durationMs / 1000L).toInt())}",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 11.5.sp,
                        )
                    }

                    val progress = if (durationMs > 0L) {
                        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val activeFraction = when {
                        isDraggingSlider -> sliderDragFraction
                        isGestureSeeking && durationMs > 0L -> (gestureSeekTargetMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        else -> progress
                    }
                    Slider(
                        value = activeFraction,
                        onValueChange = onSliderChange,
                        onValueChangeFinished = onSliderFinished,
                        thumb = {
                            Box(
                                modifier = Modifier.size(if (isDraggingSlider) 26.dp else 22.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                BiliPinkLittleTvIcon(
                                    size = if (isDraggingSlider) 26.dp else 22.dp,
                                    pinkColor = accentPurple,
                                    fillColor = Color.White,
                                )
                            }
                        },
                        track = { sliderState ->
                            val fraction = sliderState.value.coerceIn(0f, 1f)
                            val totalDurSec = (durationMs / 1000f).coerceAtLeast(1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.2.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0xD9FFFFFF)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fraction)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(50))
                                        .background(accentPurple),
                                )
                                if (adSegments.isNotEmpty() && durationMs > 0L) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        adSegments.forEach { seg ->
                                            val sFrac = (seg.startSec / totalDurSec).coerceIn(0f, 1f)
                                            val eFrac = (seg.endSec / totalDurSec).coerceIn(sFrac, 1f)
                                            val xStart = size.width * sFrac
                                            val w = (size.width * (eFrac - sFrac)).coerceAtLeast(6f)
                                            drawRect(
                                                color = Color(0xFFFFB800),
                                                topLeft = Offset(xStart, 0f),
                                                size = androidx.compose.ui.geometry.Size(w, size.height),
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !isLiking) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleLike()
                                    }
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = if (video.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = "喜欢",
                                    tint = if (video.isLiked) accentPurple else Color.White,
                                    modifier = Modifier.size(21.dp),
                                )
                                if (video.likeCount > 0L) {
                                    Text(
                                        text = Formatters.formatPlayCount(video.likeCount),
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenComments()
                                    }
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChatBubble,
                                    contentDescription = "评论",
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp),
                                )
                                if (totalComments > 0L) {
                                    Text(
                                        text = Formatters.formatPlayCount(totalComments),
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenFavorite()
                                    }
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = if (video.isFavorited) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                    contentDescription = "收藏",
                                    tint = if (video.isFavorited) accentPurple else Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                                if (video.favoriteCount > 0L) {
                                    Text(
                                        text = Formatters.formatPlayCount(video.favoriteCount),
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(palette.accentFill)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenAiAnalysis()
                                    }
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = com.bilipure.music.ui.components.DeepSeekIcons.Whale,
                                    contentDescription = "AI 分析",
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "AI",
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0x52000000))
                                    .border(0.7.dp, Color(0x28FFFFFF), RoundedCornerShape(50))
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleDanmaku()
                                        }
                                        .padding(horizontal = 2.dp, vertical = 2.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = "弹",
                                            color = if (danmakuEnabled) Color.White else Color.White.copy(alpha = 0.55f),
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        if (danmakuEnabled) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(accentPurple),
                                            )
                                        }
                                    }
                                    if (!danmakuEnabled) {
                                        Canvas(modifier = Modifier.size(16.dp)) {
                                            drawLine(
                                                color = Color.White.copy(alpha = 0.8f),
                                                start = Offset(2f, size.height - 2f),
                                                end = Offset(size.width - 2f, 2f),
                                                strokeWidth = 2.4f,
                                                cap = StrokeCap.Round,
                                            )
                                        }
                                    }
                                }

                                AnimatedVisibility(
                                    visible = danmakuEnabled,
                                    enter = expandHorizontally() + fadeIn(),
                                    exit = shrinkHorizontally() + fadeOut(),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onOpenDanmakuSettings()
                                            }
                                            .padding(start = 8.dp, end = 4.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(0.8.dp)
                                                .height(13.dp)
                                                .background(Color.White.copy(alpha = 0.35f)),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "发一条友好的弹幕吧",
                                            color = Color.White.copy(alpha = 0.65f),
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text(
                                text = if (playbackSpeed == 1.0f) "倍速" else "${playbackSpeed}x",
                                color = if (playbackSpeed != 1.0f) Color(0xFFFFB3CE) else Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onCycleSpeed()
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenMore()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreHoriz,
                                    contentDescription = "更多",
                                    tint = Color.White,
                                    modifier = Modifier.size(23.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LandscapeVerticalCapsuleSlider(
    fraction: Float,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onFractionChange: (Float) -> Unit,
) {
    val clamped = fraction.coerceIn(0f, 1f)
    val latestFraction by rememberUpdatedState(clamped)
    val latestOnChange by rememberUpdatedState(onFractionChange)
    val capsuleShape = RoundedCornerShape(50)

    Box(
        modifier = Modifier
            .width(38.dp)
            .height(188.dp)
            .clip(capsuleShape)
            .background(Color(0x78000000))
            .border(1.dp, Color(0x45FFFFFF), capsuleShape)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val target = (1f - (offset.y / h)).coerceIn(0f, 1f)
                    latestOnChange(target)
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val delta = -dragAmount / h
                    latestOnChange((latestFraction + delta).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Bottom-up solid bright fill (exact Fig-2 capsule fill style!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(clamped)
                .align(Alignment.BottomCenter)
                .background(Color(0xDCEEEEF2)),
        )
        // Centered icon
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (clamped >= 0.56f) Color(0xFF141418) else Color.White,
            modifier = Modifier.size(19.dp),
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun LandscapeIncomingVideoPreviewHost(
    isLandscape: Boolean,
    nextTarget: BiliVideoItem?,
    prevTarget: BiliVideoItem?,
    incomingCardVideo: BiliVideoItem?,
    verticalProgress: Float,
    slideY: Float,
    slideOutDistanceY: Float,
    biliApi: BiliApiService,
    preloadPool: com.bilipure.music.core.player.LandscapeAdjacentPreloadPool,
) {
    // Pre-buffer UP (next recommended) and DOWN (previous watched) full-length streams in background!
    LaunchedEffect(isLandscape, nextTarget?.bvid) {
        if (!isLandscape || nextTarget == null) return@LaunchedEffect
        delay(350L)
        preloadPool.prewarmSlot(isNext = true, target = nextTarget, biliApi = biliApi)
    }
    LaunchedEffect(isLandscape, prevTarget?.bvid) {
        if (!isLandscape || prevTarget == null) return@LaunchedEffect
        delay(550L)
        preloadPool.prewarmSlot(isNext = false, target = prevTarget, biliApi = biliApi)
    }
    LaunchedEffect(isLandscape, incomingCardVideo?.bvid, verticalProgress > 0.008f) {
        val dragging = isLandscape && incomingCardVideo != null && verticalProgress > 0.008f
        preloadPool.setDragPreviewPlaying(incomingCardVideo?.bvid, dragging)
        if (!isLandscape) {
            preloadPool.pauseInactiveSlots()
        }
    }

    // Observe pool readiness tick so first-frame arrival reveals TextureView immediately
    @Suppress("UNUSED_VARIABLE")
    val tick = preloadPool.readyTick

    if (isLandscape && incomingCardVideo != null && verticalProgress > 0.008f) {
        val isGoingUp = slideY < 0f
        val incomingTranslationY = if (isGoingUp) {
            slideOutDistanceY + slideY
        } else {
            -slideOutDistanceY + slideY
        }
        val incomingScale = 0.84f + 0.16f * verticalProgress
        val incomingAlpha = (0.30f + 0.70f * verticalProgress).coerceIn(0f, 1f)
        val incomingCornerDp = ((1f - verticalProgress) * 22f).dp
        val slotInfo = preloadPool.getPreviewSlotFor(incomingCardVideo.bvid)
        val previewPlayer = slotInfo?.first
        val isReadyForCard = slotInfo?.second == true

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = incomingTranslationY
                    scaleX = incomingScale
                    scaleY = incomingScale
                    alpha = incomingAlpha
                }
                .clip(RoundedCornerShape(incomingCornerDp))
                .background(Color(0xFF0A0A0C)),
        ) {
            if (previewPlayer != null) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            previewPlayer.setVideoTextureView(this)
                        }
                    },
                    update = { tv ->
                        previewPlayer.setVideoTextureView(tv)
                    },
                    onRelease = { tv ->
                        previewPlayer.clearVideoTextureView(tv)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = if (isReadyForCard) 1f else 0f },
                )
            }
            // Subtle edge darkening that lifts cleanly as the card brightens into full focus
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = (1f - verticalProgress) * 0.42f)),
            )
            // Clean bottom title & UP author preview on the incoming card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0xB8000000)),
                        ),
                    )
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = incomingCardVideo.title,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (incomingCardVideo.authorName.isNotBlank()) {
                    Text(
                        text = incomingCardVideo.authorName,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PortraitWatchActionRow(
    bvid: String,
    isLiked: Boolean,
    isCoined: Boolean,
    isFavorited: Boolean,
    hasAiMessages: Boolean,
    coinBurstSignal: Int,
    activeAccent: Color,
    inactiveTint: Color,
    onToggleLike: () -> Unit,
    onTripleAction: () -> Unit,
    onClickCoin: () -> Unit,
    onClickFavorite: () -> Unit,
    onClickAi: () -> Unit,
    onClickMore: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val tripleProgress = remember(bvid) { Animatable(0f) }
    var tripleBurstSignal by remember(bvid) { mutableIntStateOf(0) }
    val latestOnToggleLike by rememberUpdatedState(onToggleLike)
    val latestOnTripleAction by rememberUpdatedState(onTripleAction)

    val chargeScale = 1f + 0.10f * tripleProgress.value

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Like (tap to like, long-press to charge 一键三连 circular ring on Like + Coin + Favorite!)
        Box(
            modifier = Modifier
                .size(36.dp)
                .pointerInput(bvid) {
                    detectTapGestures(
                        onPress = {
                            var tripleCompleted = false
                            val chargeJob = scope.launch {
                                delay(160L)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                tripleProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = 1050, easing = androidx.compose.animation.core.LinearEasing),
                                )
                                tripleCompleted = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                tripleBurstSignal++
                                latestOnTripleAction()
                                delay(140L)
                                tripleProgress.snapTo(0f)
                            }
                            val released = tryAwaitRelease()
                            if (!tripleCompleted) {
                                chargeJob.cancel()
                                val reached = tripleProgress.value
                                scope.launch {
                                    if (reached > 0.01f) {
                                        tripleProgress.animateTo(0f, tween(180))
                                    }
                                }
                                if (released && reached < 0.12f) {
                                    latestOnToggleLike()
                                }
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            TripleActionRingAndStars(
                progress = tripleProgress.value,
                burstSignal = tripleBurstSignal,
                accentColor = activeAccent,
            )
            Box(
                modifier = Modifier.graphicsLayer {
                    scaleX = chargeScale
                    scaleY = chargeScale
                },
                contentAlignment = Alignment.Center,
            ) {
                BiliLikeBurstIcon(
                    liked = isLiked,
                    activeIcon = Icons.Rounded.ThumbUp,
                    inactiveIcon = Icons.Outlined.ThumbUp,
                    activeTint = activeAccent,
                    inactiveTint = inactiveTint,
                    contentDescription = "点赞（长按一键三连）",
                    iconSize = 21.dp,
                    itemKey = bvid,
                    tiltDegrees = -18f,
                )
            }
        }

        // 2. Coin (投币) — shares 一键三连 progress ring + starburst
        Box(
            modifier = Modifier
                .size(36.dp)
                .pressableScale()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClickCoin,
                ),
            contentAlignment = Alignment.Center,
        ) {
            TripleActionRingAndStars(
                progress = tripleProgress.value,
                burstSignal = tripleBurstSignal,
                accentColor = activeAccent,
            )
            Box(
                modifier = Modifier.graphicsLayer {
                    scaleX = chargeScale
                    scaleY = chargeScale
                },
                contentAlignment = Alignment.Center,
            ) {
                BiliCoinBurstIcon(
                    coined = isCoined,
                    burstSignal = coinBurstSignal,
                    itemKey = bvid,
                    iconSize = 22.dp,
                ) {
                    BiliCoinGlyph(
                        coined = isCoined,
                        activeColor = activeAccent,
                        inactiveColor = inactiveTint,
                    )
                }
            }
        }

        // 3. Favorite (收藏) — grouped right next to Like & Coin, shares 一键三连 progress ring + starburst
        Box(
            modifier = Modifier
                .size(36.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClickFavorite,
                ),
            contentAlignment = Alignment.Center,
        ) {
            TripleActionRingAndStars(
                progress = tripleProgress.value,
                burstSignal = tripleBurstSignal,
                accentColor = activeAccent,
            )
            Box(
                modifier = Modifier.graphicsLayer {
                    scaleX = chargeScale
                    scaleY = chargeScale
                },
                contentAlignment = Alignment.Center,
            ) {
                BiliLikeBurstIcon(
                    liked = isFavorited,
                    activeIcon = Icons.Rounded.Bookmark,
                    inactiveIcon = Icons.Outlined.BookmarkBorder,
                    activeTint = activeAccent,
                    inactiveTint = inactiveTint,
                    contentDescription = "收藏",
                    iconSize = 22.dp,
                    itemKey = bvid,
                    tiltDegrees = 14f,
                )
            }
        }

        // 4. DeepSeek AI Analysis (AI 分析放第四个)
        Box(
            modifier = Modifier
                .size(34.dp)
                .pressableScale()
                .clip(CircleShape)
                .clickable(onClick = onClickAi),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = com.bilipure.music.ui.components.DeepSeekIcons.Whale,
                contentDescription = "DeepSeek AI 分析视频",
                tint = if (hasAiMessages) activeAccent else inactiveTint,
                modifier = Modifier.size(21.dp),
            )
        }

        // 5. More (`···`)
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable(onClick = onClickMore),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "更多",
                tint = inactiveTint,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun TripleActionRingAndStars(
    progress: Float,
    burstSignal: Int,
    accentColor: Color,
) {
    val burstAnim = remember { Animatable(0f) }
    LaunchedEffect(burstSignal) {
        if (burstSignal > 0) {
            burstAnim.snapTo(0f)
            burstAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing),
            )
        }
    }

    val burstT = burstAnim.value
    if (progress > 0.005f || (burstSignal > 0 && burstT in 0.001f..0.999f)) {
        androidx.compose.foundation.Canvas(modifier = Modifier.size(36.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val ringRadius = size.minDimension / 2f - 1.5.dp.toPx()

            // Circular charge progress ring
            if (progress > 0.005f) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.22f),
                    radius = ringRadius,
                    center = center,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2.dp.toPx()),
                )
                drawArc(
                    color = accentColor,
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                    size = androidx.compose.ui.geometry.Size(ringRadius * 2f, ringRadius * 2f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 2.6.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    ),
                )
            }

            // Starburst particle explosion on triple-action completion
            if (burstSignal > 0 && burstT in 0.001f..0.999f) {
                val alpha = (1f - burstT).coerceIn(0f, 1f)
                val starColors = listOf(
                    accentColor,
                    Color(0xFFFF85AF),
                    Color(0xFFFDE047),
                    Color(0xFFE879F9),
                    Color(0xFFFFFFFF),
                    accentColor,
                )
                // Expanding halo ring
                val haloR = ringRadius * (0.85f + 0.65f * burstT)
                drawCircle(
                    color = accentColor.copy(alpha = alpha * 0.55f),
                    radius = haloR,
                    center = center,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = (2.8f * alpha).dp.toPx().coerceAtLeast(0.5f),
                    ),
                )
                // 6 4-point sparkles flying radially outward
                val count = 6
                val maxTravel = size.minDimension * 0.88f
                for (i in 0 until count) {
                    val angleRad = Math.toRadians((i * (360.0 / count) - 30.0))
                    val dist = ringRadius * 0.45f + maxTravel * burstT
                    val sx = center.x + (kotlin.math.cos(angleRad) * dist).toFloat()
                    val sy = center.y + (kotlin.math.sin(angleRad) * dist).toFloat()
                    val starSize = (4.6f * (1f - 0.55f * burstT)).dp.toPx()
                    val color = starColors[i % starColors.size].copy(alpha = alpha)
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(sx, sy - starSize)
                        quadraticTo(sx, sy, sx + starSize, sy)
                        quadraticTo(sx, sy, sx, sy + starSize)
                        quadraticTo(sx, sy, sx - starSize, sy)
                        quadraticTo(sx, sy, sx, sy - starSize)
                        close()
                    }
                    drawPath(path = path, color = color)
                }
            }
        }
    }
}

@Composable
private fun BiliCoinGlyph(
    coined: Boolean,
    activeColor: Color,
    inactiveColor: Color,
) {
    Box(
        modifier = Modifier
            .size(21.dp)
            .clip(CircleShape)
            .background(if (coined) activeColor else Color.Transparent)
            .border(
                width = 1.65.dp,
                color = if (coined) activeColor else inactiveColor,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "币",
            fontSize = 10.5.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (coined) Color.White else inactiveColor,
        )
    }
}

private tailrec fun Context.findLittleTvActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findLittleTvActivity()
    else -> null
}
