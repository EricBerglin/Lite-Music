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
import android.net.Uri
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import com.bilipure.music.core.live.LivePlatform
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SubtitlesOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import coil.compose.AsyncImage
import com.bilipure.music.core.live.LiveDanmakuConfig
import com.bilipure.music.core.live.LiveDanmakuConnectionState
import com.bilipure.music.core.live.LiveDanmakuKind
import com.bilipure.music.core.live.LiveDanmakuMessage
import com.bilipure.music.core.live.LiveErrorKind
import com.bilipure.music.core.live.LivePlayInfo
import com.bilipure.music.core.live.LiveRepository
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.live.LiveRoomDetail
import com.bilipure.music.core.live.LiveRoomStatus
import com.bilipure.music.core.live.LiveStreamLine
import com.bilipure.music.core.live.huya.HuyaDanmakuDiagnostics
import com.bilipure.music.core.live.huya.HuyaDanmakuStage
import com.bilipure.music.core.live.huya.HuyaLiveDanmakuClient
import com.bilipure.music.core.network.BiliHttpClient
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.domain.model.VideoAspectMode
import com.bilipure.music.ui.components.LiveDanmakuOverlay
import com.bilipure.music.ui.components.LiveDanmakuSettingsSheet
import com.bilipure.music.ui.components.LiveLineSheet
import com.bilipure.music.ui.components.LiveQualitySheet
import com.bilipure.music.ui.components.VideoAspectRatioContent
import com.bilipure.music.ui.components.formatLivePopularity
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jsoup.Jsoup
import kotlin.math.roundToInt

private enum class LiveBottomTab(val label: String) {
    CHAT("互动聊天"),
    ANCHOR("主播简介"),
}

private data class LivePlatformVisualSpec(
    val badgeLabel: String,
    val accentColor: Color,
    val followBrush: Brush,
    val noticePrefix: String,
    val noticeBody: String,
    val supportsRealtimeDanmaku: Boolean,
)

private fun platformVisualSpecOf(platform: LivePlatform): LivePlatformVisualSpec = when (platform) {
    LivePlatform.BILIBILI -> LivePlatformVisualSpec(
        badgeLabel = "哔哩哔哩",
        accentColor = Color(0xFFEC4899),
        followBrush = Brush.horizontalGradient(listOf(Color(0xFFEC4899), Color(0xFFFF85AF))),
        noticePrefix = "系统提示：",
        noticeBody = "欢迎来到 MikuMiku 哔哩哔哩直播间！已接入实时弹幕，请文明发言。",
        supportsRealtimeDanmaku = true,
    )
    LivePlatform.HUYA -> LivePlatformVisualSpec(
        badgeLabel = "虎牙",
        accentColor = Color(0xFFF59E0B),
        followBrush = Brush.horizontalGradient(listOf(Color(0xFFD63373), Color(0xFFE84A85))),
        noticePrefix = "直播间公告：",
        noticeBody = "欢迎来到 MikuMiku 虎牙高清转播间！已接入实时弹幕，请文明观赛。",
        supportsRealtimeDanmaku = true,
    )
    LivePlatform.DOUYU -> LivePlatformVisualSpec(
        badgeLabel = "斗鱼",
        accentColor = Color(0xFFFF5D23),
        followBrush = Brush.horizontalGradient(listOf(Color(0xFFD63373), Color(0xFFE84A85))),
        noticePrefix = "系统提示：",
        noticeBody = "欢迎来到 MikuMiku 斗鱼直播间！已接入实时弹幕，请文明发言。",
        supportsRealtimeDanmaku = true,
    )
    LivePlatform.ACFUN -> LivePlatformVisualSpec(
        badgeLabel = "AcFun",
        accentColor = Color(0xFFFD4C5D),
        followBrush = Brush.horizontalGradient(listOf(Color(0xFFD63373), Color(0xFFE84A85))),
        noticePrefix = "系统提示：",
        noticeBody = "欢迎来到 MikuMiku AcFun 直播间！已接入实时弹幕，共同守护二次元净土。",
        supportsRealtimeDanmaku = true,
    )
    LivePlatform.YOUTUBE -> LivePlatformVisualSpec(
        badgeLabel = "YouTube",
        accentColor = Color(0xFFFF2D20),
        followBrush = Brush.horizontalGradient(listOf(Color(0xFFD63373), Color(0xFFE84A85))),
        noticePrefix = "系统提示：",
        noticeBody = "欢迎来到 MikuMiku YouTube 直播间。",
        supportsRealtimeDanmaku = false,
    )
    LivePlatform.TWITCH -> LivePlatformVisualSpec(
        badgeLabel = "Twitch",
        accentColor = Color(0xFF9146FF),
        followBrush = Brush.horizontalGradient(listOf(Color(0xFFD63373), Color(0xFFE84A85))),
        noticePrefix = "系统提示：",
        noticeBody = "欢迎来到 MikuMiku Twitch 直播间。",
        supportsRealtimeDanmaku = true,
    )
    else -> LivePlatformVisualSpec(
        badgeLabel = platform.displayName,
        accentColor = Color(0xFFFF5C93),
        followBrush = Brush.horizontalGradient(listOf(Color(0xFFD63373), Color(0xFFE84A85))),
        noticePrefix = "系统提示：",
        noticeBody = "欢迎来到 MikuMiku 直播间。",
        supportsRealtimeDanmaku = false,
    )
}

private data class LiveGestureHud(
    val isBrightness: Boolean,
    val percent: Int,
)

/**
 * Full-Featured Independent Bilibili Live Room Player:
 * - Dedicated Media3 ExoPlayer (completely isolated from music PlaybackService):
 *   - Supports HLS-fMP4, HLS-TS, and HTTP-FLV via cookie-free `BiliHttpClient.liveStreamClient`
 *   - Hardware decoding priority with automatic decoder fallback
 *   - SurfaceView rendering + Live DefaultLoadControl + LiveConfiguration + Return-to-Live
 * - Seamless Portrait <-> Landscape Fullscreen rotation preserving the SAME ExoPlayer & Danmaku WebSocket!
 * - Decoupled BiliLiveDanmakuClient + high-FPS Canvas LiveDanmakuOverlay + bottom real-time chat stream.
 * - Multi-line failover, expired stream URL auto-refresh, auto quality step-down, and Audio-Only live mode.
 * - Audio focus coordination: pauses background music on enter; restores music on exit ONLY if it was playing.
 */
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LivePlayerScreen(
    initialRoom: LiveRoom,
    biliHttp: BiliHttpClient,
    liveRepository: LiveRepository,
    preferences: AppPreferences,
    isBiliLoggedIn: Boolean,
    onEnterLivePlayback: () -> Unit,
    onExitLivePlayback: () -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val activity = remember(context) { context.findLiveHostActivity() }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val config = LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE

    val danmakuConfig by preferences.liveDanmakuConfig.collectAsState()
    val followedAnchors by liveRepository.followedAnchors.collectAsState()

    var roomDetail by remember(initialRoom.roomId) {
        mutableStateOf(
            LiveRoomDetail(
                platform = initialRoom.platform,
                roomId = initialRoom.roomId,
                shortId = initialRoom.shortId,
                title = initialRoom.title,
                coverUrl = initialRoom.coverUrl,
                anchorUid = initialRoom.anchorUid,
                anchorName = initialRoom.anchorName,
                anchorAvatar = initialRoom.anchorAvatar,
                parentAreaId = initialRoom.parentAreaId,
                parentAreaName = initialRoom.parentAreaName,
                areaId = initialRoom.areaId,
                areaName = initialRoom.areaName,
                popularity = initialRoom.popularity,
                watchedText = initialRoom.watchedText,
                status = initialRoom.status,
                isPortrait = initialRoom.isPortrait,
                roomUrl = "https://live.bilibili.com/${initialRoom.roomId}",
            )
        )
    }

    val isFollowed by remember(followedAnchors, roomDetail.globalId) {
        derivedStateOf { followedAnchors.any { it.globalId == roomDetail.globalId } }
    }

    var playInfo by remember(initialRoom.roomId) { mutableStateOf<LivePlayInfo?>(null) }
    var activeLineIndex by remember(initialRoom.roomId) { mutableIntStateOf(0) }
    var isAutoLine by remember(initialRoom.roomId) { mutableStateOf(true) }
    var isAutoQuality by remember(initialRoom.roomId) { mutableStateOf(true) }
    var activeQn by remember(initialRoom.roomId) { mutableIntStateOf(0) }
    var preferredQn by remember(initialRoom.roomId) { mutableIntStateOf(0) }

    var isFetchingRoom by remember(initialRoom.roomId) { mutableStateOf(true) }
    var isFetchingStream by remember(initialRoom.roomId) { mutableStateOf(false) }
    var isBuffering by remember(initialRoom.roomId) { mutableStateOf(false) }
    var isPlaying by remember(initialRoom.roomId) { mutableStateOf(false) }
    var isUserPaused by remember(initialRoom.roomId) { mutableStateOf(false) }
    var isAudioOnly by remember(initialRoom.roomId) { mutableStateOf(false) }
    var aspectMode by remember(initialRoom.roomId) { mutableStateOf(VideoAspectMode.FIT) }
    var videoWidth by remember(initialRoom.roomId) { mutableIntStateOf(16) }
    var videoHeight by remember(initialRoom.roomId) { mutableIntStateOf(9) }

    var activeError by remember(initialRoom.roomId) { mutableStateOf<LiveErrorKind?>(null) }
    var statusNotice by remember(initialRoom.roomId) { mutableStateOf<String?>(null) }

    var showControls by remember { mutableStateOf(true) }
    var isScreenLocked by remember { mutableStateOf(false) }
    var gestureHud by remember { mutableStateOf<LiveGestureHud?>(null) }
    var selectedBottomTab by remember { mutableStateOf(LiveBottomTab.CHAT) }
    var chatInputText by remember(initialRoom.roomId) { mutableStateOf("") }

    val platformSpec = remember(roomDetail.platform) { platformVisualSpecOf(roomDetail.platform) }
    val isSunny = com.bilipure.music.ui.theme.LocalVideoSunnyMode.current
    val studioBg = if (isSunny) Color(0xFFF5FAFF) else Color(0xFF060608)
    val studioSurface = if (isSunny) Color(0xFFFFFFFF) else Color(0xFF111116)
    val studioPillBg = if (isSunny) Color(0xFFEAF3FE) else Color(0xFF1A1A22)
    val studioPurple = if (isSunny) Color(0xFF1D8BFF) else Color(0xFFE84A85)
    val studioPurpleLight = if (isSunny) Color(0xFF38BDF8) else Color(0xFFFF5C93)
    val studioTextPrimary = if (isSunny) Color(0xFF0F172A) else Color(0xFFF5F5F7)
    val studioTextSecondary = if (isSunny) Color(0xFF475569) else Color(0xFFA8A8B3)
    val studioTextMuted = if (isSunny) Color(0xFF7B8CA3) else Color(0xFF7B7B86)
    val studioDivider = if (isSunny) Color(0x1A1D8BFF) else Color(0x1CFFFFFF)

    // Keep top status bar white over black 16:9 live stage, while bottom nav bar matches Sunny/Dark!
    LaunchedEffect(activity, isSunny) {
        val win = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(win, win.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = isSunny
    }
    DisposableEffect(activity, palette.isDark) {
        onDispose {
            activity?.window?.let { win ->
                val controller = WindowCompat.getInsetsController(win, win.decorView)
                controller.isAppearanceLightStatusBars = !palette.isDark
                controller.isAppearanceLightNavigationBars = !palette.isDark
            }
        }
    }

    var showQualitySheet by remember { mutableStateOf(false) }
    var showLineSheet by remember { mutableStateOf(false) }
    var showDanmakuSheet by remember { mutableStateOf(false) }
    var showAspectSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }

    // Failover guards (strictly bounded, never infinite retries!)
    var lineStartRequestedAtMs by remember(initialRoom.roomId) { mutableLongStateOf(0L) }
    var lineFailoverAttempts by remember(initialRoom.roomId) { mutableIntStateOf(0) }
    var refreshedUrlOnce by remember(initialRoom.roomId) { mutableStateOf(false) }
    var loadJob by remember(initialRoom.roomId) { mutableStateOf<Job?>(null) }

    // Chat message list (capped at 260 items)
    val chatMessages = remember(initialRoom.roomId) { mutableStateListOf<LiveDanmakuMessage>() }
    val chatListState = rememberLazyListState()
    var unreadChatCount by remember(initialRoom.roomId) { mutableIntStateOf(0) }
    var livePopularity by remember(initialRoom.roomId) { mutableLongStateOf(initialRoom.popularity) }

    val isChatAtBottom by remember {
        derivedStateOf {
            val total = chatListState.layoutInfo.totalItemsCount
            if (total <= 1) true
            else {
                val lastVisible = chatListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible >= total - 2
            }
        }
    }

    // Dedicated Media3 ExoPlayer for Live Streaming (completely separate from music PlaybackService)
    val exoPlayer = remember(context) {
        val renderersFactory = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(10_000, 30_000, 1_200, 2_500)
            .build()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.CONTENT_TYPE_MOVIE)
            .build()
        ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .build()
            .apply {
                setAudioAttributes(audioAttributes, true)
                setHandleAudioBecomingNoisy(true)
            }
    }

    // Dedicated decoupled Danmaku WebSocket client
    val danmakuClient = remember(initialRoom.roomId) { liveRepository.createDanmakuClient() }
    val danmakuConnState by danmakuClient.connectionState.collectAsState()
    val huyaClient = remember(danmakuClient) { danmakuClient as? HuyaLiveDanmakuClient }
    val huyaDiagnostics: HuyaDanmakuDiagnostics? = if (huyaClient != null) {
        huyaClient.diagnostics.collectAsState().value
    } else {
        null
    }
    var danmakuReconnectJob by remember(initialRoom.roomId) { mutableStateOf<Job?>(null) }

    fun reconnectDanmakuOnly() {
        danmakuReconnectJob?.cancel()
        danmakuReconnectJob = scope.launch {
            val existingAuth = roomDetail.danmakuAuth
            if (existingAuth != null) {
                danmakuClient.start(existingAuth)
                return@launch
            }
            // Refetch room detail once when auth is missing (without interrupting ExoPlayer playback)
            val refreshed = runCatching { liveRepository.getRoomDetail(roomDetail.roomId.ifBlank { initialRoom.roomId }) }.getOrNull()
            if (refreshed != null) {
                roomDetail = refreshed
                refreshed.danmakuAuth?.let { danmakuClient.start(it) }
            }
        }
    }

    // Coordinate music playback pause/restore
    val latestOnEnter by rememberUpdatedState(onEnterLivePlayback)
    val latestOnExit by rememberUpdatedState(onExitLivePlayback)
    DisposableEffect(Unit) {
        latestOnEnter()
        onDispose {
            loadJob?.cancel()
            danmakuReconnectJob?.cancel()
            runCatching { danmakuClient.stop() }
            runCatching {
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                exoPlayer.release()
            }
            activity?.let { act ->
                act.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (act.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) {
                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
                showLiveSystemBars(act)
            }
            latestOnExit()
        }
    }

    // Immersive system bars in landscape fullscreen (restored cleanly on portrait / exit)
    DisposableEffect(isLandscape, activity) {
        if (activity != null) {
            if (isLandscape) hideLiveSystemBars(activity) else showLiveSystemBars(activity)
        }
        onDispose {
            if (activity != null && isLandscape) showLiveSystemBars(activity)
        }
    }

    // Keep screen awake ONLY while actively watching live video (not paused / audio-only / offline)
    LaunchedEffect(isPlaying, isAudioOnly, roomDetail.status, activity) {
        val win = activity?.window ?: return@LaunchedEffect
        if (isPlaying && !isAudioOnly && roomDetail.status.isLive) {
            win.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            win.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Apply Audio-Only track parameter toggle cleanly
    LaunchedEffect(isAudioOnly) {
        runCatching {
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, isAudioOnly)
                .build()
        }
    }

    // Play a specific stream line on ExoPlayer
    fun startPlaybackLine(line: LiveStreamLine) {
        val dataSourceFactory = OkHttpDataSource.Factory(biliHttp.liveStreamClient).apply {
            if (line.headers.isNotEmpty()) {
                setDefaultRequestProperties(line.headers)
            }
        }
        val mediaItem = MediaItem.Builder()
            .setUri(line.url)
            .setLiveConfiguration(
                MediaItem.LiveConfiguration.Builder()
                    .setTargetOffsetMs(4_000L)
                    .setMinPlaybackSpeed(1.0f)
                    .setMaxPlaybackSpeed(1.0f)
                    .build()
            )
            .build()
        val mediaSource = if (line.protocol.isHls) {
            HlsMediaSource.Factory(dataSourceFactory)
                .setAllowChunklessPreparation(true)
                .createMediaSource(mediaItem)
        } else {
            ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(mediaItem)
        }
        lineStartRequestedAtMs = System.currentTimeMillis()
        activeError = null
        isBuffering = true
        isUserPaused = false
        exoPlayer.stop()
        exoPlayer.setMediaSource(mediaSource)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    // Load fresh stream URLs (for initial play, quality switch, or expired-URL refresh)
    fun fetchAndPlayStream(
        realRoomId: String,
        targetQn: Int,
        resetFailover: Boolean = true,
    ) {
        loadJob?.cancel()
        loadJob = scope.launch {
            isFetchingStream = true
            if (resetFailover) {
                lineFailoverAttempts = 0
                refreshedUrlOnce = false
            }
            val result = runCatching { liveRepository.getPlayInfo(realRoomId = realRoomId, preferredQn = targetQn) }
            isFetchingStream = false
            result.onSuccess { info ->
                playInfo = info
                activeQn = info.currentQn
                if (!info.status.isLive) {
                    roomDetail = roomDetail.copy(status = info.status)
                    activeError = if (info.status == LiveRoomStatus.OFFLINE) LiveErrorKind.NOT_LIVE else LiveErrorKind.ENDED
                    exoPlayer.stop()
                    return@onSuccess
                }
                if (info.lines.isEmpty()) {
                    activeError = LiveErrorKind.LINE_ERROR
                    return@onSuccess
                }
                activeLineIndex = 0
                statusNotice = null
                startPlaybackLine(info.lines.first())
            }.onFailure { err ->
                val msg = err.message.orEmpty()
                activeError = when {
                    msg.contains("412") || msg.contains("429") || msg.contains("-352") || msg.contains("-799") -> LiveErrorKind.RATE_LIMITED
                    msg.contains("403") || msg.contains("登录") -> LiveErrorKind.ACCESS_RESTRICTED
                    else -> LiveErrorKind.NETWORK_UNAVAILABLE
                }
            }
        }
    }

    // Initial full room load (Detail + Status + PlayInfo + Danmaku + Watch History)
    fun loadRoomAndStart(forceReconnect: Boolean = false) {
        loadJob?.cancel()
        loadJob = scope.launch {
            isFetchingRoom = true
            activeError = null
            statusNotice = null
            lineFailoverAttempts = 0
            refreshedUrlOnce = false
            val detailResult = runCatching { liveRepository.getRoomDetail(initialRoom.roomId) }
            isFetchingRoom = false
            detailResult.onSuccess { detail ->
                roomDetail = detail
                if (detail.popularity > 0L) livePopularity = detail.popularity
                launch { runCatching { liveRepository.recordWatchHistory(detail) } }

                if (!detail.status.isLive) {
                    exoPlayer.stop()
                    danmakuClient.stop()
                    activeError = LiveErrorKind.NOT_LIVE
                    return@onSuccess
                }

                // Start real-time danmaku independently (never blocks video)
                var effectiveAuth = detail.danmakuAuth
                if (effectiveAuth == null && detail.platform == LivePlatform.HUYA) {
                    val retryDetail = runCatching { liveRepository.getRoomDetail(detail.roomId) }.getOrNull()
                    if (retryDetail?.danmakuAuth != null) {
                        roomDetail = retryDetail
                        effectiveAuth = retryDetail.danmakuAuth
                    }
                }
                effectiveAuth?.let { auth ->
                    if (forceReconnect || danmakuConnState != LiveDanmakuConnectionState.CONNECTED) {
                        danmakuClient.start(auth)
                    }
                }

                // Fetch playback lines & start playback
                fetchAndPlayStream(
                    realRoomId = detail.roomId,
                    targetQn = if (isAutoQuality) 0 else preferredQn,
                    resetFailover = true,
                )
            }.onFailure { err ->
                val msg = err.message.orEmpty()
                activeError = when {
                    msg.contains("未找到") -> LiveErrorKind.ROOM_NOT_FOUND
                    msg.contains("412") || msg.contains("429") || msg.contains("-352") -> LiveErrorKind.RATE_LIMITED
                    else -> LiveErrorKind.NETWORK_UNAVAILABLE
                }
            }
        }
    }

    LaunchedEffect(initialRoom.roomId) {
        liveRepository.ensureLocalLoaded()
        loadRoomAndStart(forceReconnect = true)
    }

    // Handle ExoPlayer callbacks + bounded multi-line failover + auto quality step-down
    val latestPlayInfo by rememberUpdatedState(playInfo)
    val latestActiveLineIndex by rememberUpdatedState(activeLineIndex)
    val latestIsAutoQuality by rememberUpdatedState(isAutoQuality)
    val latestRoomDetail by rememberUpdatedState(roomDetail)

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    activeError = null
                    statusNotice = null
                    val currentLine = latestPlayInfo?.lines?.getOrNull(latestActiveLineIndex)
                    if (currentLine != null && lineStartRequestedAtMs > 0L) {
                        val elapsed = (System.currentTimeMillis() - lineStartRequestedAtMs).coerceAtLeast(1L)
                        liveRepository.streamSelector.recordLineSuccess(currentLine.host, elapsed)
                        lineStartRequestedAtMs = 0L
                        lineFailoverAttempts = 0
                    }
                }
            }

            override fun onIsPlayingChanged(playingNow: Boolean) {
                isPlaying = playingNow
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val info = latestPlayInfo
                val lines = info?.lines.orEmpty()
                val failedLine = lines.getOrNull(latestActiveLineIndex)
                if (failedLine != null) {
                    liveRepository.streamSelector.recordLineFailure(failedLine.host)
                }

                val isCodecErr = error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED

                // 1. Try next available line (bounded to lines.size - 1)
                if (lines.size > 1 && lineFailoverAttempts < lines.size - 1) {
                    lineFailoverAttempts += 1
                    val nextIdx = (latestActiveLineIndex + 1) % lines.size
                    activeLineIndex = nextIdx
                    val nextLine = lines[nextIdx]
                    statusNotice = if (isCodecErr) {
                        "编码不兼容，已自动切换至 ${nextLine.label}"
                    } else {
                        "线路波动，已自动切换至 ${nextLine.label}"
                    }
                    startPlaybackLine(nextLine)
                    return
                }

                // 2. Refresh expired stream URL once (and verify room didn't go offline!)
                if (!refreshedUrlOnce && latestRoomDetail.roomId.isNotBlank()) {
                    refreshedUrlOnce = true
                    statusNotice = "播放地址可能已失效，正在重新获取线路…"
                    scope.launch {
                        val liveStatus = runCatching { liveRepository.getLiveStatus(latestRoomDetail.roomId) }
                            .getOrDefault(LiveRoomStatus.LIVE)
                        if (!liveStatus.isLive) {
                            roomDetail = roomDetail.copy(status = liveStatus)
                            activeError = LiveErrorKind.ENDED
                            statusNotice = null
                            danmakuClient.stop()
                            exoPlayer.stop()
                            return@launch
                        }
                        // In Auto quality mode, step down one authorized quality tier if possible
                        val lowerQuality = if (latestIsAutoQuality && info != null) {
                            liveRepository.streamSelector.selectLowerQuality(
                                qualities = info.qualities,
                                currentQn = info.currentQn,
                                isManualLocked = false,
                            )
                        } else {
                            null
                        }
                        val nextTargetQn = lowerQuality?.qn ?: (if (latestIsAutoQuality) 0 else preferredQn)
                        if (lowerQuality != null) {
                            statusNotice = "网络较慢，已自动降至 ${lowerQuality.label}"
                        }
                        fetchAndPlayStream(
                            realRoomId = latestRoomDetail.roomId,
                            targetQn = nextTargetQn,
                            resetFailover = false,
                        )
                    }
                    return
                }

                // 3. Exhausted bounded retries -> present truthful error + manual retry / switch line
                isBuffering = false
                statusNotice = null
                activeError = when {
                    isCodecErr -> LiveErrorKind.CODEC_UNSUPPORTED
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> LiveErrorKind.NETWORK_UNAVAILABLE
                    else -> LiveErrorKind.LINE_ERROR
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    // Collect real-time danmaku events for bottom chat list, live popularity, and stream-ended detection
    LaunchedEffect(initialRoom.roomId, danmakuClient) {
        danmakuClient.messages.collect { msg ->
            when (msg.kind) {
                LiveDanmakuKind.CHAT -> {
                    huyaClient?.recordChatRoomReceived()
                    chatMessages.add(msg)
                    if (chatMessages.size > 260) {
                        chatMessages.removeRange(0, chatMessages.size - 220)
                    }
                    if (isChatAtBottom) {
                        unreadChatCount = 0
                        runCatching { chatListState.scrollToItem((chatMessages.size - 1).coerceAtLeast(0)) }
                    } else {
                        unreadChatCount = (unreadChatCount + 1).coerceAtMost(99)
                    }
                }
                LiveDanmakuKind.POPULARITY -> {
                    if (msg.popularity > 0L) livePopularity = msg.popularity
                }
                LiveDanmakuKind.STREAM_ENDED -> {
                    roomDetail = roomDetail.copy(status = LiveRoomStatus.OFFLINE)
                    activeError = LiveErrorKind.ENDED
                    statusNotice = null
                    exoPlayer.stop()
                    danmakuClient.stop()
                }
                LiveDanmakuKind.STREAM_STARTED -> {
                    if (!roomDetail.status.isLive) {
                        roomDetail = roomDetail.copy(status = LiveRoomStatus.LIVE)
                        loadRoomAndStart(forceReconnect = false)
                    }
                }
                LiveDanmakuKind.SYSTEM_NOTICE -> Unit
            }
        }
    }

    LaunchedEffect(isChatAtBottom) {
        if (isChatAtBottom) unreadChatCount = 0
    }

    // Pause video decoding when app enters background (unless Audio-Only live mode is active); recover cleanly on resume
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (!isAudioOnly) {
                        exoPlayer.playWhenReady = false
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (!isUserPaused && roomDetail.status.isLive && activeError == null) {
                        if (exoPlayer.playbackState == Player.STATE_READY || exoPlayer.playbackState == Player.STATE_BUFFERING) {
                            exoPlayer.seekToDefaultPosition()
                            exoPlayer.playWhenReady = true
                        }
                    }
                    if (roomDetail.status.isLive && platformSpec.supportsRealtimeDanmaku) {
                        if (huyaClient != null) {
                            huyaClient.resumeIfDisconnected()
                        } else if (danmakuConnState == LiveDanmakuConnectionState.DISCONNECTED) {
                            roomDetail.danmakuAuth?.let { danmakuClient.start(it) }
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Auto-hide controls overlay after 4 seconds while playing
    LaunchedEffect(showControls, isPlaying, isScreenLocked) {
        if (showControls && isPlaying && !isScreenLocked) {
            delay(4_200L)
            showControls = false
        }
    }

    // Back button behavior: landscape -> portrait first; portrait -> exit live room
    BackHandler {
        when {
            isLandscape && activity != null -> {
                isScreenLocked = false
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            else -> onBack()
        }
    }

    val activeLine = playInfo?.lines?.getOrNull(activeLineIndex)
    val activeQualityLabel = remember(playInfo, activeQn, isAutoQuality) {
        val qLabel = playInfo?.qualities?.firstOrNull { it.qn == activeQn }?.label
        when {
            isAutoQuality && qLabel != null -> "自动($qLabel)"
            isAutoQuality -> "自动"
            qLabel != null -> qLabel
            else -> "清晰度"
        }
    }

    // Shared video stage composable (used in BOTH portrait top box and landscape fullscreen without recreating ExoPlayer!)
    @Composable
    fun LiveVideoStage(stageModifier: Modifier) {
        BoxWithConstraints(
            modifier = stageModifier
                .background(Color.Black)
                .clipToBounds(),
        ) {
            val stageW = maxWidth
            val stageH = maxHeight
            val naturalRatio = (videoWidth.toFloat() / videoHeight.coerceAtLeast(1).toFloat()).coerceIn(0.45f, 2.4f)
            val surfaceModifier = when (aspectMode) {
                VideoAspectMode.FIT -> {
                    val containerRatio = (stageW.value / stageH.value.coerceAtLeast(1f)).coerceAtLeast(0.1f)
                    if (naturalRatio > containerRatio) {
                        Modifier.fillMaxWidth().aspectRatio(naturalRatio)
                    } else {
                        Modifier.fillMaxHeight().aspectRatio(naturalRatio)
                    }
                }
                VideoAspectMode.FILL, VideoAspectMode.CROP -> Modifier.fillMaxSize()
                VideoAspectMode.RATIO_16_9 -> Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                VideoAspectMode.RATIO_4_3 -> Modifier.fillMaxHeight().aspectRatio(4f / 3f)
            }

            // 1. Hardware-accelerated SurfaceView (hidden cleanly when Audio-Only mode is active)
            if (!isAudioOnly) {
                AndroidView(
                    factory = { ctx ->
                        SurfaceView(ctx).apply {
                            exoPlayer.setVideoSurfaceView(this)
                        }
                    },
                    update = { sv ->
                        exoPlayer.setVideoSurfaceView(sv)
                    },
                    onRelease = { sv ->
                        exoPlayer.clearVideoSurfaceView(sv)
                    },
                    modifier = surfaceModifier.align(Alignment.Center),
                )
            } else {
                // Audio-Only Live Cover Stage
                LiveAudioOnlyStage(
                    detail = roomDetail,
                    isPlaying = isPlaying,
                    onExitAudioOnly = { isAudioOnly = false },
                )
            }

            // 2. Real-time Canvas Danmaku Overlay (only when video is visible)
            if (!isAudioOnly && roomDetail.status.isLive) {
                LiveDanmakuOverlay(
                    roomKey = roomDetail.globalId,
                    messageFlow = danmakuClient.messages,
                    isPlaying = isPlaying,
                    config = danmakuConfig,
                    isLandscape = isLandscape,
                    modifier = Modifier.fillMaxSize(),
                    onMessageReceived = huyaClient?.let { c -> { c.recordOverlayReceived() } },
                    onMessageRendered = huyaClient?.let { c -> { c.recordOverlayRendered() } },
                    onMessageFiltered = huyaClient?.let { c -> { c.recordOverlayFiltered() } },
                )
            }

            // 3. Touch gesture layer (tap, double-tap, landscape left=brightness / right=volume)
            val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(isLandscape, isScreenLocked) {
                        detectTapGestures(
                            onTap = {
                                showControls = !showControls
                            },
                            onDoubleTap = {
                                if (!isScreenLocked && roomDetail.status.isLive) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (exoPlayer.isPlaying) {
                                        isUserPaused = true
                                        exoPlayer.playWhenReady = false
                                    } else {
                                        isUserPaused = false
                                        exoPlayer.seekToDefaultPosition()
                                        exoPlayer.playWhenReady = true
                                    }
                                    showControls = true
                                }
                            },
                        )
                    }
                    .then(
                        if (isLandscape && !isScreenLocked) {
                            Modifier.pointerInput(activity, audioManager) {
                                var adjustingBrightness = false
                                var currentBrightness = 0.5f
                                var currentVolFloat = 0.5f
                                var maxVol = 15
                                detectVerticalDragGestures(
                                    onDragStart = { startOffset ->
                                        adjustingBrightness = startOffset.x < size.width / 2f
                                        if (adjustingBrightness) {
                                            val cur = activity?.window?.attributes?.screenBrightness ?: -1f
                                            currentBrightness = if (cur in 0f..1f) cur else 0.5f
                                        } else if (audioManager != null) {
                                            maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                            currentVolFloat = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol
                                        }
                                    },
                                    onVerticalDrag = { _, dragAmount ->
                                        val delta = -dragAmount / (size.height.coerceAtLeast(1) * 0.72f)
                                        if (adjustingBrightness && activity != null) {
                                            currentBrightness = (currentBrightness + delta).coerceIn(0.02f, 1.0f)
                                            val lp = activity.window.attributes
                                            lp.screenBrightness = currentBrightness
                                            activity.window.attributes = lp
                                            gestureHud = LiveGestureHud(true, (currentBrightness * 100f).roundToInt())
                                        } else if (!adjustingBrightness && audioManager != null) {
                                            currentVolFloat = (currentVolFloat + delta).coerceIn(0f, 1f)
                                            val targetVol = (currentVolFloat * maxVol).roundToInt()
                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                            gestureHud = LiveGestureHud(false, (currentVolFloat * 100f).roundToInt())
                                        }
                                    },
                                    onDragEnd = { gestureHud = null },
                                    onDragCancel = { gestureHud = null },
                                )
                            }
                        } else {
                            Modifier
                        }
                    ),
            )

            // 4. Buffering / Loading Indicator
            if ((isFetchingRoom || isFetchingStream || isBuffering) && activeError == null && roomDetail.status.isLive) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CircularProgressIndicator(
                        color = palette.accent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = statusNotice ?: if (isFetchingRoom) "正在进入直播间…" else "正在缓冲直播流…",
                        fontSize = 11.5.sp,
                        color = Color.White,
                    )
                }
            }

            // 5. Brightness / Volume Gesture HUD (Landscape)
            gestureHud?.let { hud ->
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (hud.isBrightness) Icons.Rounded.Brightness6 else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = if (hud.isBrightness) "亮度 ${hud.percent}%" else "音量 ${hud.percent}%",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }

            // 6. Offline / Ended / Error Overlay
            val displayError = activeError
            if (displayError != null) {
                LiveErrorOverlay(
                    error = displayError,
                    detail = roomDetail,
                    hasAlternateLines = (playInfo?.lines?.size ?: 0) > 1,
                    onRetry = { loadRoomAndStart(forceReconnect = true) },
                    onSwitchLine = { showLineSheet = true },
                    onOpenBrowser = { openLiveInBrowser(context, roomDetail.roomUrl.ifBlank { "https://live.bilibili.com/${roomDetail.roomId}" }) },
                )
            }

            // 7. Auto-hiding Live Controls Overlay (NO VOD scrubber!)
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (isScreenLocked && isLandscape) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 22.dp)
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.62f))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    isScreenLocked = false
                                    showControls = true
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = "解锁", tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Top gradient + back + platform-styled quick pills (画质 / 线路 / 弹幕 / 更多)
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                                    )
                                )
                                .padding(
                                    start = if (isLandscape) 20.dp else 10.dp,
                                    end = if (isLandscape) 20.dp else 10.dp,
                                    top = if (isLandscape) 14.dp else 8.dp,
                                    bottom = 14.dp,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.42f))
                                    .clickable {
                                        if (isLandscape && activity != null) {
                                            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                        } else {
                                            onBack()
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "返回",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            if (isLandscape) {
                                Text(
                                    text = roomDetail.title.ifBlank { roomDetail.anchorName },
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                            if (!playInfo?.qualities.isNullOrEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.Black.copy(alpha = 0.52f))
                                        .border(0.8.dp, platformSpec.accentColor.copy(alpha = 0.65f), RoundedCornerShape(50))
                                        .clickable { showQualitySheet = true }
                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(platformSpec.accentColor),
                                    )
                                    Text(
                                        text = activeQualityLabel,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1,
                                    )
                                }
                            }
                            if ((playInfo?.lines?.size ?: 0) > 1) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.Black.copy(alpha = 0.52f))
                                        .border(0.6.dp, Color(0x33FFFFFF), RoundedCornerShape(50))
                                        .clickable { showLineSheet = true }
                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                ) {
                                    Text("线路", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color.White)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (danmakuConfig.enabled) studioPurple.copy(alpha = 0.82f) else Color.Black.copy(alpha = 0.52f))
                                    .border(0.6.dp, if (danmakuConfig.enabled) studioPurpleLight else Color(0x33FFFFFF), RoundedCornerShape(50))
                                    .clickable {
                                        preferences.updateLiveDanmakuConfig(danmakuConfig.copy(enabled = !danmakuConfig.enabled))
                                    }
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                            ) {
                                Text("弹幕", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            }
                            if (isLandscape) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.42f))
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            isScreenLocked = true
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.LockOpen, contentDescription = "锁屏", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.42f))
                                    .clickable { showMoreSheet = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "更多", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                        }

                        // Bottom gradient + live controls bar (Play/Pause, Return-to-Live, Danmaku, Audio-Only, Quality, Line, Fullscreen)
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                                    )
                                )
                                .padding(
                                    start = if (isLandscape) 18.dp else 8.dp,
                                    end = if (isLandscape) 18.dp else 8.dp,
                                    top = 14.dp,
                                    bottom = if (isLandscape) 14.dp else 8.dp,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            // Play / Pause
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        if (exoPlayer.isPlaying) {
                                            isUserPaused = true
                                            exoPlayer.playWhenReady = false
                                        } else if (roomDetail.status.isLive) {
                                            isUserPaused = false
                                            exoPlayer.seekToDefaultPosition()
                                            exoPlayer.playWhenReady = true
                                        } else {
                                            loadRoomAndStart(forceReconnect = true)
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "暂停" else "播放",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }

                            // Refresh / Return to live edge
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (exoPlayer.playbackState == Player.STATE_READY) {
                                            exoPlayer.seekToDefaultPosition()
                                            exoPlayer.playWhenReady = true
                                            Toast.makeText(context, "已回到最新直播画面", Toast.LENGTH_SHORT).show()
                                        } else {
                                            loadRoomAndStart(forceReconnect = true)
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "刷新直播",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            // Audio-Only quick toggle
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        isAudioOnly = !isAudioOnly
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Headphones,
                                    contentDescription = "听直播",
                                    tint = if (isAudioOnly) studioPurpleLight else Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            if (isLandscape) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable { showDanmakuSheet = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Tune, contentDescription = "弹幕设置", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable { showAspectSheet = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.AspectRatio, contentDescription = "画面比例", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }

                            // Platform-colored LIVE pill + Fullscreen toggle
                            if (roomDetail.status.isLive) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.Black.copy(alpha = 0.62f))
                                        .border(0.8.dp, platformSpec.accentColor.copy(alpha = 0.72f), RoundedCornerShape(50))
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(platformSpec.accentColor),
                                    )
                                    Text("LIVE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }

                            // Fullscreen toggle
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        activity?.requestedOrientation = if (isLandscape) {
                                            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                        } else {
                                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isLandscape) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                    contentDescription = if (isLandscape) "退出全屏" else "全屏",
                                    tint = Color.White,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Root layout: Landscape fullscreen vs Portrait room layout
    if (isLandscape) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            LiveVideoStage(stageModifier = Modifier.fillMaxSize())
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(studioBg)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top 16:9 Live Video Stage
            LiveVideoStage(
                stageModifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
            )

            // Stitch Platform-Branded Anchor Info Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(studioSurface)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, platformSpec.accentColor, CircleShape)
                        .padding(2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AnchorAvatarCircle(
                        avatarUrl = roomDetail.anchorAvatar,
                        name = roomDetail.anchorName,
                        size = 40.dp,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Text(
                            text = roomDetail.anchorName.ifBlank { "主播 ${roomDetail.roomId}" },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = studioTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        // Platform Colored Nameplate Badge (哔哩哔哩 / 虎牙 / 斗鱼 / AcFun)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(platformSpec.accentColor.copy(alpha = 0.22f))
                                .border(0.8.dp, platformSpec.accentColor.copy(alpha = 0.8f), RoundedCornerShape(50))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = platformSpec.badgeLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = platformSpec.accentColor,
                                maxLines = 1,
                            )
                        }
                    }
                    val areaText = roomDetail.areaName.ifBlank { roomDetail.parentAreaName }
                    val metricSummary = remember(roomDetail.watchedText, livePopularity, roomDetail.status, areaText) {
                        buildString {
                            if (areaText.isNotBlank()) append(areaText)
                            if (roomDetail.status.isLive) {
                                if (isNotEmpty()) append("  ·  ")
                                when {
                                    roomDetail.watchedText.isNotBlank() -> append(roomDetail.watchedText)
                                    livePopularity > 0L -> append("${formatLivePopularity(livePopularity)}人气")
                                    else -> append("正在直播")
                                }
                            } else {
                                if (isNotEmpty()) append("  ·  ")
                                append(roomDetail.status.labelZh)
                            }
                        }
                    }
                    Text(
                        text = metricSummary,
                        fontSize = 11.5.sp,
                        color = studioTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Stitch Capsule "+ 关注" / "已关注" Button
                Box(
                    modifier = Modifier
                        .pressableScale(0.94f)
                        .clip(RoundedCornerShape(50))
                        .then(
                            if (isFollowed) {
                                Modifier
                                    .background(studioPillBg)
                                    .border(0.7.dp, Color(0x28FFFFFF), RoundedCornerShape(50))
                            } else {
                                Modifier.background(platformSpec.followBrush)
                            },
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scope.launch {
                                val nowFollowed = liveRepository.toggleLocalFollow(roomDetail)
                                Toast.makeText(
                                    context,
                                    if (nowFollowed) "已加入本地直播关注" else "已取消关注",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                        .padding(horizontal = 15.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isFollowed) "已关注" else "+ 关注",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isFollowed) studioTextSecondary else Color.White,
                    )
                }
            }

            HorizontalDivider(thickness = 0.6.dp, color = studioDivider)

            // Stitch Horizontal Segmented Tab Bar: 互动聊天 | 主播简介 + Danmaku Connection Dot
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(studioSurface)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    LiveBottomTab.entries.forEach { tab ->
                        val selected = tab == selectedBottomTab
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedBottomTab = tab }
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = tab.label,
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) studioTextPrimary else studioTextMuted,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(24.dp)
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) studioPurple else Color.Transparent),
                            )
                        }
                    }
                }

                // Danmaku Connection Status Indicator + Settings
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val connColor = when {
                        !platformSpec.supportsRealtimeDanmaku -> studioTextMuted
                        huyaDiagnostics != null && huyaDiagnostics.stage == HuyaDanmakuStage.RECEIVING -> Color(0xFF22C55E)
                        huyaDiagnostics != null && huyaDiagnostics.stage == HuyaDanmakuStage.SUBSCRIBED -> Color(0xFF22C55E)
                        huyaDiagnostics != null && huyaDiagnostics.stage in setOf(
                            HuyaDanmakuStage.CONNECTING,
                            HuyaDanmakuStage.SOCKET_OPEN,
                            HuyaDanmakuStage.SUBSCRIBING,
                            HuyaDanmakuStage.RECONNECTING,
                        ) -> Color(0xFFF59E0B)
                        danmakuConnState == LiveDanmakuConnectionState.CONNECTED -> Color(0xFF22C55E)
                        danmakuConnState == LiveDanmakuConnectionState.CONNECTING || danmakuConnState == LiveDanmakuConnectionState.RECONNECTING -> Color(0xFFF59E0B)
                        else -> studioTextMuted
                    }
                    val connText = when {
                        !platformSpec.supportsRealtimeDanmaku -> "暂未接入弹幕"
                        huyaDiagnostics != null -> when (huyaDiagnostics.stage) {
                            HuyaDanmakuStage.RECEIVING -> "弹幕已连接"
                            HuyaDanmakuStage.SUBSCRIBED -> "频道已订阅"
                            HuyaDanmakuStage.SOCKET_OPEN, HuyaDanmakuStage.SUBSCRIBING -> "订阅频道中"
                            HuyaDanmakuStage.CONNECTING -> "弹幕连接中"
                            HuyaDanmakuStage.RECONNECTING -> "弹幕重连中"
                            HuyaDanmakuStage.ERROR, HuyaDanmakuStage.DISCONNECTED -> "弹幕已断开·重连"
                            HuyaDanmakuStage.STOPPED -> "弹幕已暂停"
                            HuyaDanmakuStage.IDLE -> "弹幕未连接"
                        }
                        danmakuConnState == LiveDanmakuConnectionState.CONNECTED -> "弹幕已连接"
                        danmakuConnState == LiveDanmakuConnectionState.CONNECTING -> "弹幕连接中"
                        danmakuConnState == LiveDanmakuConnectionState.RECONNECTING -> "弹幕重连中"
                        danmakuConnState == LiveDanmakuConnectionState.DISCONNECTED -> "弹幕已断开·重连"
                        else -> "弹幕未连接"
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = platformSpec.supportsRealtimeDanmaku) {
                                reconnectDanmakuOnly()
                                Toast.makeText(context, "正在重新连接弹幕…", Toast.LENGTH_SHORT).show()
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(connColor),
                        )
                        Text(connText, fontSize = 11.sp, color = studioTextMuted)
                    }
                }
            }

            HorizontalDivider(thickness = 0.6.dp, color = studioDivider)

            // Bottom Tab Content
            when (selectedBottomTab) {
                LiveBottomTab.CHAT -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(studioBg),
                    ) {
                        LazyColumn(
                            state = chatListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            // Stitch Platform Welcome Notice Card
                            item(key = "live_system_notice_card") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(studioSurface)
                                        .border(0.7.dp, Color(0x2EE84A85), RoundedCornerShape(14.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = buildAnnotatedString {
                                            withStyle(SpanStyle(color = studioPurpleLight, fontWeight = FontWeight.Bold)) {
                                                append(platformSpec.noticePrefix)
                                            }
                                            withStyle(SpanStyle(color = studioTextSecondary)) {
                                                append(platformSpec.noticeBody)
                                            }
                                        },
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp,
                                    )
                                }
                            }

                            if (chatMessages.isEmpty()) {
                                item(key = "live_chat_empty_hint") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 42.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ChatBubbleOutline,
                                            contentDescription = null,
                                            tint = studioTextMuted.copy(alpha = 0.65f),
                                            modifier = Modifier.size(28.dp),
                                        )
                                        Text(
                                            text = when {
                                                !roomDetail.status.isLive -> "主播暂未开播"
                                                !platformSpec.supportsRealtimeDanmaku -> "${platformSpec.badgeLabel}实时弹幕协议待接入，已保障流畅播放"
                                                danmakuConnState == LiveDanmakuConnectionState.DISCONNECTED -> "弹幕连接已断开，点击右上角可重连（不影响视频播放）"
                                                danmakuConnState == LiveDanmakuConnectionState.CONNECTING ||
                                                    danmakuConnState == LiveDanmakuConnectionState.RECONNECTING -> "正在连接实时弹幕频道…"
                                                else -> "已连接实时弹幕，当前房间暂无新发言…"
                                            },
                                            fontSize = 12.5.sp,
                                            color = studioTextMuted,
                                        )
                                    }
                                }
                            } else {
                                items(chatMessages, key = { it.id }) { msg ->
                                    LiveChatMessageRow(
                                        msg = msg,
                                        platformAccent = platformSpec.accentColor,
                                    )
                                }
                            }
                        }

                        // Floating "Jump to bottom" pill when user scrolled up
                        if (!isChatAtBottom && chatMessages.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(14.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(studioPurple)
                                    .clickable {
                                        unreadChatCount = 0
                                        scope.launch {
                                            runCatching { chatListState.animateScrollToItem(chatMessages.size) }
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (unreadChatCount > 0) "${unreadChatCount}条新弹幕" else "回到底部",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                )
                            }
                        }
                    }

                    // Stitch Bottom Safe-Area Pill Input Bar + Send + Audio-Only + Danmaku Settings
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(studioSurface)
                            .border(0.6.dp, studioDivider)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(50))
                                .background(studioPillBg)
                                .border(0.7.dp, Color(0x20FFFFFF), RoundedCornerShape(50))
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (chatInputText.isEmpty()) {
                                Text("发条弹幕一起聊...", fontSize = 13.sp, color = studioTextMuted)
                            }
                            BasicTextField(
                                value = chatInputText,
                                onValueChange = { chatInputText = it.take(80) },
                                singleLine = true,
                                textStyle = TextStyle(color = studioTextPrimary, fontSize = 13.sp),
                                cursorBrush = SolidColor(studioPurpleLight),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .pressableScale(0.93f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (chatInputText.isNotBlank()) studioPurple else Color(0xFF2D1D26))
                                .clickable {
                                    val clean = chatInputText.trim()
                                    if (clean.isNotBlank()) {
                                        chatMessages.add(
                                            LiveDanmakuMessage(
                                                id = System.nanoTime(),
                                                kind = LiveDanmakuKind.CHAT,
                                                userName = "我",
                                                text = clean,
                                                medalName = platformSpec.badgeLabel,
                                                medalLevel = 0,
                                            ),
                                        )
                                        chatInputText = ""
                                        scope.launch {
                                            runCatching { chatListState.animateScrollToItem(chatMessages.size) }
                                        }
                                    }
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "发送",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (chatInputText.isNotBlank()) Color.White else studioTextMuted,
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (isAudioOnly) studioPurple.copy(alpha = 0.28f) else studioPillBg)
                                .clickable { isAudioOnly = !isAudioOnly },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Headphones,
                                contentDescription = if (isAudioOnly) "切回视频" else "听直播",
                                tint = if (isAudioOnly) studioPurpleLight else studioTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(studioPillBg)
                                .clickable { showDanmakuSheet = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "弹幕设置",
                                tint = studioTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                LiveBottomTab.ANCHOR -> {
                    LiveAnchorInfoPane(
                        detail = roomDetail,
                        activeLine = activeLine,
                        onCopyRoomId = { idText ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("room_id", idText))
                            Toast.makeText(context, "已复制房间号 $idText", Toast.LENGTH_SHORT).show()
                        },
                        onOpenBrowser = {
                            openLiveInBrowser(context, roomDetail.roomUrl.ifBlank { "https://live.bilibili.com/${roomDetail.roomId}" })
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(studioBg),
                    )
                }
            }
        }
    }

    // --- Bottom Sheets ---

    if (showQualitySheet && playInfo != null) {
        LiveQualitySheet(
            qualities = playInfo!!.qualities,
            activeQn = activeQn,
            isAutoQuality = isAutoQuality,
            isLoggedIn = isBiliLoggedIn,
            onSelectAuto = {
                isAutoQuality = true
                preferredQn = 0
                fetchAndPlayStream(roomDetail.roomId, targetQn = 0, resetFailover = true)
            },
            onSelectQuality = { q ->
                isAutoQuality = false
                preferredQn = q.qn
                fetchAndPlayStream(roomDetail.roomId, targetQn = q.qn, resetFailover = true)
            },
            onDismiss = { showQualitySheet = false },
        )
    }

    if (showLineSheet && playInfo != null) {
        LiveLineSheet(
            lines = playInfo!!.lines,
            activeLineIndex = activeLineIndex,
            isAutoLine = isAutoLine,
            onSelectAuto = {
                isAutoLine = true
                activeLineIndex = 0
                playInfo?.lines?.firstOrNull()?.let { startPlaybackLine(it) }
            },
            onSelectLine = { idx ->
                isAutoLine = false
                activeLineIndex = idx
                playInfo?.lines?.getOrNull(idx)?.let { startPlaybackLine(it) }
            },
            onDismiss = { showLineSheet = false },
        )
    }

    if (showDanmakuSheet) {
        LiveDanmakuSettingsSheet(
            config = danmakuConfig,
            onUpdateConfig = { preferences.updateLiveDanmakuConfig(it) },
            onDismiss = { showDanmakuSheet = false },
            connectionStateLabel = if (huyaDiagnostics != null) huyaDiagnostics.stage.labelZh else danmakuConnState.labelZh,
            onReconnectDanmaku = if (platformSpec.supportsRealtimeDanmaku) {
                {
                    reconnectDanmakuOnly()
                    Toast.makeText(context, "正在重新连接实时弹幕…", Toast.LENGTH_SHORT).show()
                }
            } else null,
            huyaDiagnostics = huyaDiagnostics,
        )
    }

    if (showAspectSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAspectSheet = false },
            containerColor = if (palette.isDark) palette.bgSurface else Color.White,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            VideoAspectRatioContent(
                selectedMode = aspectMode,
                detectedVideoWidth = videoWidth,
                detectedVideoHeight = videoHeight,
                darkOverlayStyle = palette.isDark,
                onSelectMode = {
                    aspectMode = it
                    showAspectSheet = false
                },
            )
        }
    }

    if (showMoreSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMoreSheet = false },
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
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("直播间选项", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                LiveActionMenuItem(
                    icon = Icons.Rounded.Headphones,
                    title = if (isAudioOnly) "切回视频画面" else "仅听音频（听直播模式）",
                    subtitle = "关闭视频解码，降低发热与电量消耗",
                    onClick = {
                        isAudioOnly = !isAudioOnly
                        showMoreSheet = false
                    },
                )
                LiveActionMenuItem(
                    icon = Icons.Rounded.AspectRatio,
                    title = "画面比例（${aspectMode.label}）",
                    subtitle = "适配横屏 16:9 或竖屏直播画面",
                    onClick = {
                        showMoreSheet = false
                        showAspectSheet = true
                    },
                )
                LiveActionMenuItem(
                    icon = Icons.Rounded.Tune,
                    title = "直播弹幕设置",
                    subtitle = "字号、透明度、速度、区域与屏蔽词",
                    onClick = {
                        showMoreSheet = false
                        showDanmakuSheet = true
                    },
                )
                LiveActionMenuItem(
                    icon = Icons.Rounded.ContentCopy,
                    title = "复制房间号（${roomDetail.roomId}）",
                    subtitle = if (roomDetail.shortId.isNotBlank()) "短号：${roomDetail.shortId}" else "长房间号",
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("room_id", roomDetail.roomId))
                        Toast.makeText(context, "已复制房间号 ${roomDetail.roomId}", Toast.LENGTH_SHORT).show()
                        showMoreSheet = false
                    },
                )
                LiveActionMenuItem(
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    title = "在浏览器中打开原直播间",
                    subtitle = roomDetail.roomUrl.ifBlank { "https://live.bilibili.com/${roomDetail.roomId}" },
                    onClick = {
                        showMoreSheet = false
                        openLiveInBrowser(context, roomDetail.roomUrl.ifBlank { "https://live.bilibili.com/${roomDetail.roomId}" })
                    },
                )
            }
        }
    }
}

@Composable
private fun LiveAudioOnlyStage(
    detail: LiveRoomDetail,
    isPlaying: Boolean,
    onExitAudioOnly: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF101318)),
        contentAlignment = Alignment.Center,
    ) {
        if (detail.coverUrl.isNotBlank()) {
            AsyncImage(
                model = detail.coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.22f,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 24.dp),
        ) {
            AnchorAvatarCircle(avatarUrl = detail.anchorAvatar, name = detail.anchorName, size = 52.dp)
            Text(
                text = if (isPlaying) "正在听直播 · 已关闭视频解码" else "听直播模式已暂停",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Text(
                text = "当前为音视频合流关闭视频渲染以省电降温，网络流量取决于平台流配置",
                fontSize = 10.5.sp,
                color = Color.White.copy(alpha = 0.7f),
                maxLines = 2,
            )
            Text(
                text = "切回视频画面",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable(onClick = onExitAudioOnly)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun LiveErrorOverlay(
    error: LiveErrorKind,
    detail: LiveRoomDetail,
    hasAlternateLines: Boolean,
    onRetry: () -> Unit,
    onSwitchLine: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.78f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 24.dp),
        ) {
            Text(
                text = error.userMessage,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (error == LiveErrorKind.NOT_LIVE || error == LiveErrorKind.ENDED) "刷新状态" else "重新加载",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.onAccent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.accent)
                        .clickable(onClick = onRetry)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                )
                if (hasAlternateLines && error != LiveErrorKind.NOT_LIVE && error != LiveErrorKind.ENDED) {
                    Text(
                        text = "切换线路",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .clickable(onClick = onSwitchLine)
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
                if (error == LiveErrorKind.ACCESS_RESTRICTED || error == LiveErrorKind.NOT_LIVE) {
                    Text(
                        text = "浏览器查看",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .clickable(onClick = onOpenBrowser)
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveOverlayPill(
    text: String,
    onClick: () -> Unit,
) {
    Text(
        text = text,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = Color.White,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.18f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun LiveChatMessageRow(
    msg: LiveDanmakuMessage,
    platformAccent: Color = Color(0xFFFF5C93),
) {
    val badgeText = remember(msg.medalName, msg.medalLevel) {
        when {
            msg.medalName.isNotBlank() && msg.medalLevel > 0 -> "${msg.medalName} ${msg.medalLevel}"
            msg.medalName.isNotBlank() -> msg.medalName
            else -> ""
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (badgeText.isNotBlank()) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .clip(RoundedCornerShape(50))
                    .background(platformAccent.copy(alpha = 0.20f))
                    .border(0.6.dp, platformAccent.copy(alpha = 0.65f), RoundedCornerShape(50))
                    .padding(horizontal = 7.dp, vertical = 1.5.dp),
            ) {
                Text(
                    text = badgeText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = platformAccent,
                    maxLines = 1,
                )
            }
        }
        val annotated = remember(msg.id, platformAccent) {
            buildAnnotatedString {
                if (msg.userName.isNotBlank()) {
                    withStyle(
                        SpanStyle(
                            color = Color(0xFFC4B5FD),
                            fontWeight = FontWeight.SemiBold,
                        ),
                    ) {
                        append("${msg.userName}：")
                    }
                }
                withStyle(SpanStyle(color = Color(0xFFF5F5F7))) {
                    append(msg.text)
                }
            }
        }
        Text(
            text = annotated,
            fontSize = 13.5.sp,
            lineHeight = 19.5.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun LiveAnchorInfoPane(
    detail: LiveRoomDetail,
    activeLine: LiveStreamLine?,
    onCopyRoomId: (String) -> Unit,
    onOpenBrowser: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val cleanDescription = remember(detail.description) {
        if (detail.description.isBlank()) ""
        else runCatching { Jsoup.parse(detail.description).text().trim() }.getOrDefault(detail.description.trim())
    }
    var nowSec by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }
    LaunchedEffect(detail.liveStartTimeSec, detail.status) {
        if (detail.status.isLive && detail.liveStartTimeSec > 0L) {
            while (isActive) {
                nowSec = System.currentTimeMillis() / 1000L
                delay(30_000L)
            }
        }
    }
    val liveDurationText = remember(nowSec, detail.liveStartTimeSec, detail.status) {
        if (!detail.status.isLive || detail.liveStartTimeSec <= 0L) null
        else {
            val diff = (nowSec - detail.liveStartTimeSec).coerceAtLeast(0L)
            val hours = diff / 3600L
            val mins = (diff % 3600L) / 60L
            if (hours > 0L) "已开播 ${hours}小时${mins}分钟" else "已开播 ${mins}分钟"
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = detail.title.ifBlank { "无标题直播间" },
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFF5F5F7),
            lineHeight = 22.sp,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF111116))
                .border(0.7.dp, Color(0x22FFFFFF), RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LiveInfoMetaRow("平台", detail.platform.displayName)
            LiveInfoMetaRow("分区", listOf(detail.parentAreaName, detail.areaName).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "未分类" })
            LiveInfoMetaRow("房间号", if (detail.shortId.isNotBlank()) "${detail.roomId}（短号 ${detail.shortId}）" else detail.roomId)
            liveDurationText?.let { LiveInfoMetaRow("开播时长", it) }
            activeLine?.let { LiveInfoMetaRow("当前流", "${it.label} · ${it.protocol.label} (${it.codec.uppercase()})") }
        }

        if (cleanDescription.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF111116))
                    .border(0.7.dp, Color(0x22FFFFFF), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("直播间简介", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFF5F5F7))
                Text(cleanDescription, fontSize = 12.5.sp, lineHeight = 18.sp, color = Color(0xFFA8A8B3))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF1A1A22))
                    .border(0.7.dp, Color(0x22FFFFFF), RoundedCornerShape(50))
                    .clickable { onCopyRoomId(detail.roomId) }
                    .padding(vertical = 11.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Color(0xFFF5F5F7), modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("复制房间号", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFFF5F5F7))
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.softPillBg)
                    .clickable(onClick = onOpenBrowser)
                    .padding(vertical = 11.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("浏览器打开", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = palette.accent)
            }
        }
    }
}

@Composable
private fun LiveInfoMetaRow(label: String, value: String) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, fontSize = 12.5.sp, color = palette.textMuted)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LiveActionMenuItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary)
            Text(subtitle, fontSize = 11.5.sp, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun openLiveInBrowser(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "无法打开浏览器", Toast.LENGTH_SHORT).show()
    }
}

private tailrec fun Context.findLiveHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findLiveHostActivity()
    else -> null
}

private fun hideLiveSystemBars(activity: Activity) {
    val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller.hide(WindowInsetsCompat.Type.systemBars())
}

private fun showLiveSystemBars(activity: Activity) {
    val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
    controller.show(WindowInsetsCompat.Type.systemBars())
}
