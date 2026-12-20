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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Flag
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import coil.compose.AsyncImage
import com.bilipure.music.core.ai.BiliAiMusicService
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

    var showControls by remember { mutableStateOf(true) }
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
    var activeOption by remember { mutableStateOf<BiliVideoQualityOption?>(null) }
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
    val exoPlayer = remember(context) {
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        // Low-latency first-frame LoadControl + 5s back-buffer for instant short rewind
        val videoLoadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 60_000,
                /* bufferForPlaybackMs = */ 800,
                /* bufferForPlaybackAfterRebufferMs = */ 1_800,
            )
            .setBackBuffer(5_000, true)
            .build()
        // Hardware decoder priority with automatic software fallback if a device codec fails
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
        ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(videoLoadControl)
            .setAudioAttributes(attrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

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
        val mediaSource = if (opt.isMuxedDurl || chosenAudioUrl.isBlank()) {
            ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(chosenVideoUrl))
        } else {
            val vSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(chosenVideoUrl))
            val aSource = ProgressiveMediaSource.Factory(dataSourceFactory)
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
                val resumePos = exoPlayer.currentPosition.coerceAtLeast(positionMs).coerceAtLeast(0L)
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
        exoPlayer.addListener(listener)
        onDispose {
            VideoPlaybackPositionStore.save(
                bvid = video.bvid,
                cid = video.cid,
                positionMs = exoPlayer.currentPosition.coerceAtLeast(positionMs),
                durationMs = exoPlayer.duration.coerceAtLeast(durationMs),
            )
            errorRecoveryJob?.cancel()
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

    // Load video detail, DASH streams, preview comment & related videos whenever bvid changes
    LaunchedEffect(video.bvid) {
        isResolving = true
        streamError = null
        qualityOptions = emptyList()
        activeOption = null
        mirrorAttemptIdx = 0
        html5FallbackTried = false
        errorRecoveryJob?.cancel()
        aiRequestJob?.cancel()
        danmakuList = emptyList()
        videoAiContext = null
        isPreparingAiContext = false
        aiMessages = emptyList()
        isAiThinking = false
        aiStarterQuestions = listOf(
            "这个视频的核心观点和结论是什么？",
            "视频里提到了哪些关键细节或案例？",
            "这个视频最值得关注的核心看点是什么？",
        )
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

    fun submitVideoAiQuestion(question: String, isSummary: Boolean) {
        val clean = question.trim()
        if (clean.isBlank() || isAiThinking) return
        val targetBvid = video.bvid
        val userMsg = VideoAiChatMessage(id = aiMsgIdSeq++, isUser = true, text = clean)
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
            val result = runCatching {
                aiMusicService.askAboutVideo(
                    ctx = ctx,
                    history = historySnapshot,
                    question = clean,
                    isSummaryRequest = isSummary,
                    model = activeModelSnapshot,
                    thinkingDepth = activeDepthSnapshot,
                )
            }
            if (video.bvid == targetBvid) {
                result.onSuccess { answer ->
                    aiMessages = aiMessages + VideoAiChatMessage(
                        id = aiMsgIdSeq++,
                        isUser = false,
                        text = answer,
                        modelLabel = "${activeModelSnapshot.shortLabel} · 深度${activeDepthSnapshot.shortLabel}",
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

    // Sync video watch history & exact progress back to Bilibili cloud (/x/v2/history/report)
    LaunchedEffect(video.bvid, video.aid, video.cid) {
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
    DisposableEffect(video.bvid, video.aid, video.cid) {
        val bvidSnap = video.bvid
        val titleSnap = video.title
        val authorMidSnap = video.authorMid
        val catSnap = video.tname
        val coverSnap = video.coverUrl
        val durSecSnap = video.durationSec
        val aid = video.aid
        val cid = video.cid
        val fallbackDurMs = (video.durationSec * 1000L).coerceAtLeast(0L)
        onDispose {
            val curMs = runCatching { exoPlayer.currentPosition }.getOrDefault(positionMs).coerceAtLeast(0L)
            aiMusicService.recommendationEngine.recordVideoWatchProgress(
                bvid = bvidSnap,
                title = titleSnap,
                authorMid = authorMidSnap,
                category = catSnap,
                coverUrl = coverSnap,
                durationSec = durSecSnap,
                watchedMs = curMs,
            )
            if (aid > 0L && cid > 0L) {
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
    val latestHasLandscapeDrawer by rememberUpdatedState(showDanmakuSheet || showAspectSheet || showQualitySheet)
    val latestDurationMs by rememberUpdatedState(durationMs)
    var isGestureSeeking by remember { mutableStateOf(false) }
    var gestureSeekStartMs by remember { mutableLongStateOf(0L) }
    var gestureSeekTargetMs by remember { mutableLongStateOf(0L) }
    var gestureSeekAccumPx by remember { mutableFloatStateOf(0f) }

    BackHandler {
        when {
            showDanmakuSheet -> showDanmakuSheet = false
            showAspectSheet -> showAspectSheet = false
            showQualitySheet -> showQualitySheet = false
            isLandscape -> hostActivity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else -> handleNavigateBack()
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
                            } else {
                                showControls = !showControls
                            }
                        },
                        onDoubleTap = {
                            if (latestIsLandscape && latestHasLandscapeDrawer) {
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
                            if (!(latestIsLandscape && latestHasLandscapeDrawer)) {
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
                    detectHorizontalDragGestures(
                        onDragStart = {
                            val totalDur = exoPlayer.duration.takeIf { it > 0L } ?: latestDurationMs
                            if (!isLongPressBoosting && !(latestIsLandscape && latestHasLandscapeDrawer) && totalDur > 0L) {
                                isGestureSeeking = true
                                val start = exoPlayer.currentPosition.coerceIn(0L, totalDur)
                                gestureSeekStartMs = start
                                gestureSeekTargetMs = start
                                gestureSeekAccumPx = 0f
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (!isGestureSeeking) return@detectHorizontalDragGestures
                            val totalDur = exoPlayer.duration.takeIf { it > 0L } ?: latestDurationMs
                            if (totalDur <= 0L) return@detectHorizontalDragGestures
                            change.consume()
                            gestureSeekAccumPx += dragAmount
                            val widthPx = size.width.toFloat().coerceAtLeast(300f)
                            val fullSwipeMs = totalDur.coerceAtMost(120_000L).coerceAtLeast(30_000L)
                            val deltaMs = ((gestureSeekAccumPx / widthPx) * fullSwipeMs).toLong()
                            gestureSeekTargetMs = (gestureSeekStartMs + deltaMs).coerceIn(0L, totalDur)
                        },
                        onDragEnd = {
                            if (isGestureSeeking) {
                                exoPlayer.seekTo(gestureSeekTargetMs)
                                positionMs = gestureSeekTargetMs
                                isGestureSeeking = false
                            }
                        },
                        onDragCancel = {
                            isGestureSeeking = false
                        },
                    )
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
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp),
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

                            // Action Icons Row: Like | Coin | DeepSeek AI | Favorite | More
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                // 1. Like with BiliLikeBurstIcon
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

                                // 2. Bilibili Coin (投币)
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .pressableScale()
                                        .clip(CircleShape)
                                        .clickable {
                                            if (isCoining) return@clickable
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (video.aid <= 0L) {
                                                Toast.makeText(context, "视频信息加载中，请稍候", Toast.LENGTH_SHORT).show()
                                            } else {
                                                showCoinSheet = true
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    BiliCoinBurstIcon(
                                        coined = video.isCoined,
                                        burstSignal = coinBurstSignal,
                                        itemKey = video.bvid,
                                        iconSize = 22.dp,
                                    ) {
                                        BiliCoinGlyph(
                                            coined = video.isCoined,
                                            activeColor = biliPink,
                                            inactiveColor = palette.textPrimary,
                                        )
                                    }
                                }

                                // 3. DeepSeek AI Video Analysis (智能分析视频内容与多轮提问)
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .pressableScale()
                                        .clip(CircleShape)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            showAiSheet = true
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = "DeepSeek AI 分析视频",
                                        tint = if (aiMessages.isNotEmpty()) biliPink else palette.textPrimary,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }

                                // 4. Favorite (Bookmark with starburst animation + Multi-Folder Picker Sheet!)
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) {
                                            if (isSavingFav) return@clickable
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (video.aid <= 0L) {
                                                Toast.makeText(context, "视频信息加载中，请稍候", Toast.LENGTH_SHORT).show()
                                            } else {
                                                showFavFolderSheet = true
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    BiliLikeBurstIcon(
                                        liked = video.isFavorited,
                                        activeIcon = Icons.Rounded.Bookmark,
                                        inactiveIcon = Icons.Outlined.BookmarkBorder,
                                        activeTint = biliPink,
                                        inactiveTint = palette.textPrimary,
                                        contentDescription = "收藏",
                                        iconSize = 22.dp,
                                        itemKey = video.bvid,
                                        tiltDegrees = 14f,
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

    // DeepSeek Video Intelligence Q&A Bottom Sheet (Model + Thinking Depth selector, clean prose output)
    if (showAiSheet) {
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
            onAskQuestion = { q, isSummary -> submitVideoAiQuestion(q, isSummary) },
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
