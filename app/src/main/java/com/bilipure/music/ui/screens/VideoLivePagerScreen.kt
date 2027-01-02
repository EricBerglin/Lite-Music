package com.bilipure.music.ui.screens

import android.app.Activity
import android.content.ContextWrapper
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import com.bilipure.music.core.live.FollowedLiveRailController
import com.bilipure.music.core.message.BiliMessageCenterController
import com.bilipure.music.core.message.BiliMessageUnreadSummary
import com.bilipure.music.ui.components.FOLLOWED_LIVE_RAIL_HEIGHT
import com.bilipure.music.ui.components.FollowedLiveCapsuleRow
import com.bilipure.music.ui.components.FrostedEdge
import com.bilipure.music.ui.components.MikuBottomNavTab
import com.bilipure.music.ui.components.MikuBottomNavigationBar
import com.bilipure.music.ui.components.MikuDrawerActionRegistry
import com.bilipure.music.ui.components.MikuMoreDrawer
import com.bilipure.music.ui.components.ProgressiveFrostedBackdrop
import androidx.core.view.WindowCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import com.bilipure.music.ui.theme.BiliPureMotion
import com.bilipure.music.ui.theme.LocalReducedMotion
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bilipure.music.core.ai.BiliAiMusicService
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LivePlatformAccount
import com.bilipure.music.core.live.LiveRepository
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.live.MultiPlatformLiveAuthManager
import com.bilipure.music.core.live.twitch.TWITCH_BRAND_COLOR_HEX
import com.bilipure.music.core.live.twitch.TwitchAuthManager
import com.bilipure.music.core.live.twitch.TwitchProvider
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.network.NetworkRegionDetector
import com.bilipure.music.core.preload.ContentReserveManager
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.core.video.youtube.YouTubeAuthManager
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.LittleTvTab
import com.bilipure.music.domain.model.Track
import com.bilipure.music.ui.theme.AppThemeId
import com.bilipure.music.ui.theme.BiliPurePalette
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.comicPaperBackground
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Shared deep OLED-black + luminous-purple theme wrapper for the 2nd-floor Video/Live/Posts experience
 * (including Posts Reader, Comments, External Feed Reader, and Post Search).
 */
@Composable
fun DarkPurpleThemeScope(
    content: @Composable () -> Unit,
) {
    val outerPalette = LocalBiliPurePalette.current
    val isSunny = com.bilipure.music.ui.theme.LocalVideoSunnyMode.current
    val context = LocalContext.current
    val floorPalette = remember(isSunny) {
        com.bilipure.music.ui.theme.videoFloorPalette(isSunny)
    }
    val hostActivity = remember(context) {
        var c = context
        while (c is ContextWrapper) {
            if (c is Activity) break
            c = c.baseContext
        }
        c as? Activity
    }
    LaunchedEffect(hostActivity, isSunny) {
        val win = hostActivity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(win, win.decorView)
        controller.isAppearanceLightStatusBars = isSunny
        controller.isAppearanceLightNavigationBars = isSunny
    }
    DisposableEffect(hostActivity, outerPalette.isDark) {
        onDispose {
            hostActivity?.window?.let { win ->
                val controller = WindowCompat.getInsetsController(win, win.decorView)
                controller.isAppearanceLightStatusBars = !outerPalette.isDark
                controller.isAppearanceLightNavigationBars = !outerPalette.isDark
            }
        }
    }
    CompositionLocalProvider(LocalBiliPurePalette provides floorPalette) {
        content()
    }
}

/**
 * Unified HorizontalPager Host for Little TV Video Feed (Page 0) <-> Bilibili Live Feed (Page 1):
 * - Finger-tracked real-time HorizontalPager swipe (left swipe from Video -> Live; right swipe -> Video)
 * - Shared minimalist collapsible top bar: `[小电视]  [直播]  [追番]       [搜索] [音乐]`
 * - Smooth pager-fraction-interpolated selection colors & indicator pill
 * - Preserves completely independent state, categories, scroll positions, and search entry for both pages
 * - Back navigation hierarchy: LiveHome (Page 1) -> LittleTv (Page 0) -> Music Home
 */
@Composable
fun VideoLivePagerScreen(
    biliApi: BiliApiService,
    aiMusicService: BiliAiMusicService,
    liveRepository: LiveRepository,
    douyinRepository: LiveRepository? = null,
    huyaRepository: LiveRepository? = null,
    douyuRepository: LiveRepository? = null,
    acFunRepository: LiveRepository? = null,
    youTubeRepository: LiveRepository? = null,
    twitchRepository: LiveRepository? = null,
    twitchProvider: TwitchProvider? = null,
    twitchAuthManager: TwitchAuthManager? = null,
    preferences: AppPreferences? = null,
    reserveManager: ContentReserveManager? = null,
    followedLiveRailController: FollowedLiveRailController? = null,
    biliMessageController: BiliMessageCenterController? = null,
    initialPage: Int = 0,
    initialShowMoreDrawer: Boolean = false,
    onConsumedInitialMoreDrawer: () -> Unit = {},
    onPageChanged: (Int) -> Unit = {},
    initialSelectedVideoTab: LittleTvTab = LittleTvTab.HOME,
    onSelectVideoTab: (LittleTvTab) -> Unit = {},
    cachedTabVideos: MutableMap<LittleTvTab, List<BiliVideoItem>>? = null,
    cachedTabScrollPos: MutableMap<LittleTvTab, Pair<Int, Int>>? = null,
    liveHomeUiCache: LiveHomeUiCache,
    twitchHomeUiCache: TwitchHomeUiCache = remember { TwitchHomeUiCache() },
    selectedLivePlatform: LivePlatform = LivePlatform.BILIBILI,
    onSelectLivePlatform: (LivePlatform) -> Unit = {},
    isBiliLoggedIn: Boolean,
    onOpenVideoSearch: () -> Unit,
    onOpenLiveSearch: () -> Unit,
    onOpenArticleSearch: () -> Unit = {},
    articleColumnContent: (@Composable (topContentPadding: androidx.compose.ui.unit.Dp, fullTopClearance: androidx.compose.ui.unit.Dp, headerRevealFraction: Float, bottomBarClearance: androidx.compose.ui.unit.Dp, isActivePage: Boolean, activeTabRetapSeq: Int, onTopHeaderVisibilityChange: (Boolean) -> Unit) -> Unit)? = null,
    onOpenMessageCenter: () -> Unit = {},
    onOpenAiAssistant: () -> Unit = {},
    onOpenAuthorProfile: (Long) -> Unit = {},
    onOpenAnchorWebUrl: (String, String) -> Unit = { _, _ -> },
    onOpenLiveRoomFromCapsule: ((LiveRoom) -> Unit)? = null,
    onOpenSettings: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenBiliFavList: () -> Unit = {},
    onOpenMyProfile: () -> Unit,
    onOpenMikuProfile: () -> Unit = onOpenMyProfile,
    onOpenAnimeHub: () -> Unit,
    onOpenQrLogin: () -> Unit,
    onOpenVideo: (BiliVideoItem) -> Unit,
    onOpenVerticalFeed: () -> Unit = {},
    onOpenYouTubeChannel: () -> Unit = {},
    onOpenTwitchChannel: () -> Unit = {},
    onOpenAlgorithmCard: () -> Unit = {},
    onOpenLiveRoom: (LiveRoom) -> Unit,
    onPlayAudioOnly: (Track) -> Unit,
    onOpenArticleColumn: () -> Unit = {},
    onOpenNovel: () -> Unit = {},
    onOpenAiMatch: () -> Unit = {},
    onOpenNovelRouteOne: () -> Unit = {},
    onOpenZLibrary: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    onOpenLifeGuide: () -> Unit = {},
    onOpenKomiStore: () -> Unit = {},
    onOpenZhihuPlus: () -> Unit = {},
    onOpenChangheng: () -> Unit = {},
    onExitToMusic: () -> Unit,
) {
    val outerPalette = LocalBiliPurePalette.current
    val isSunny = com.bilipure.music.ui.theme.LocalVideoSunnyMode.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val palette = remember(isSunny) {
        com.bilipure.music.ui.theme.videoFloorPalette(isSunny)
    }

    // Match system status bar & navigation bar icons to 暗夜黑粉 (dark) or 晴天白蓝 (sunny light)
    val hostActivity = remember(context) {
        var c = context
        while (c is ContextWrapper) {
            if (c is Activity) break
            c = c.baseContext
        }
        c as? Activity
    }
    LaunchedEffect(hostActivity, isSunny) {
        val win = hostActivity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(win, win.decorView)
        controller.isAppearanceLightStatusBars = isSunny
        controller.isAppearanceLightNavigationBars = isSunny
    }
    DisposableEffect(hostActivity, outerPalette.isDark) {
        onDispose {
            hostActivity?.window?.let { win ->
                val controller = WindowCompat.getInsetsController(win, win.decorView)
                controller.isAppearanceLightStatusBars = !outerPalette.isDark
                controller.isAppearanceLightNavigationBars = !outerPalette.isDark
            }
        }
    }

    val biliPink = palette.brandAccent
    var showTwitchAccountDialog by remember { mutableStateOf(false) }
    var twitchOpenFollowingSignal by remember { mutableStateOf(0) }

    val totalPages = if (articleColumnContent != null) 3 else 2
    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, totalPages - 1),
        pageCount = { totalPages },
    )
    var activeTabRetapSeq by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var postsTabRetapSeq by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var isTopHeaderVisible by remember { mutableStateOf(true) }
    var showMorePanel by remember { mutableStateOf(initialShowMoreDrawer) }
    var loginDialogPlatform by remember { mutableStateOf<LivePlatform?>(null) }
    var showYouTubeLiveLoginDialog by remember { mutableStateOf(false) }
    val isInternationalAvailable by NetworkRegionDetector.isInternationalAvailable.collectAsState()
    val multiLiveAccounts by MultiPlatformLiveAuthManager.accounts.collectAsState()
    val youTubeLiveAccount by YouTubeAuthManager.account.collectAsState()
    val algorithmProfile by com.bilipure.music.core.recommendation.AlgorithmCardStore.profile.collectAsState()
    val isDoubleColumn by LittleTvLayoutStore.isDoubleColumn.collectAsState()

    val showFollowedLiveCapsulesFlow = preferences?.showFollowedLiveCapsules
    val showFollowedLiveCapsules = if (showFollowedLiveCapsulesFlow != null) {
        showFollowedLiveCapsulesFlow.collectAsState().value
    } else true
    val followedLiveState = followedLiveRailController?.uiState?.collectAsState()?.value
        ?: com.bilipure.music.core.live.FollowedLiveUiState()
    val messageCenterState = biliMessageController?.uiState?.collectAsState()?.value
    val unreadSummary = messageCenterState?.unread ?: BiliMessageUnreadSummary()

    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleResumed by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner, followedLiveRailController) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isLifecycleResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    isLifecycleResumed = false
                    followedLiveRailController?.onVisibilityChanged(false)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            followedLiveRailController?.onVisibilityChanged(false)
        }
    }

    val isVideoOrPostsPage = pagerState.currentPage == 0 || pagerState.currentPage == 2
    LaunchedEffect(showFollowedLiveCapsules, followedLiveRailController) {
        followedLiveRailController?.setFeatureEnabled(showFollowedLiveCapsules)
    }
    LaunchedEffect(isLifecycleResumed, isVideoOrPostsPage, showFollowedLiveCapsules, isBiliLoggedIn, isInternationalAvailable, followedLiveRailController) {
        followedLiveRailController?.onVisibilityChanged(isLifecycleResumed && isVideoOrPostsPage && showFollowedLiveCapsules)
    }
    LaunchedEffect(isLifecycleResumed, isBiliLoggedIn, biliMessageController) {
        biliMessageController?.syncAccountScope()
        if (isLifecycleResumed && isBiliLoggedIn) {
            biliMessageController?.refreshUnreadIfStale(force = false)
        }
    }

    // Shared horizontal scroll state for Followed Live Capsules across Video <-> Posts
    val liveCapsuleListState = rememberLazyListState()
    val supportsRealBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val pagerBackdropLayer = rememberGraphicsLayer()

    LaunchedEffect(Unit) {
        LittleTvLayoutStore.ensureInitialized(context)
        com.bilipure.music.core.recommendation.AlgorithmCardStore.ensureInitialized(context)
        NetworkRegionDetector.refreshIfStale()
        MultiPlatformLiveAuthManager.refreshAll()
        runCatching { YouTubeAuthManager.refreshAccountState() }
    }
    LaunchedEffect(isInternationalAvailable, selectedLivePlatform) {
        if (selectedLivePlatform == LivePlatform.DOUYIN ||
            (!isInternationalAvailable && (selectedLivePlatform == LivePlatform.TWITCH || selectedLivePlatform == LivePlatform.YOUTUBE))
        ) {
            onSelectLivePlatform(LivePlatform.BILIBILI)
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        onPageChanged(pagerState.currentPage)
        // Always reveal header cleanly when switching between Video and Live
        isTopHeaderVisible = true
    }

    // Lightweight idle live metadata prefetch when user browses Little TV video feed
    LaunchedEffect(Unit) {
        delay(2_200L)
        if (liveHomeUiCache.categories.isEmpty() || liveHomeUiCache.roomsByKey["recommend"].isNullOrEmpty()) {
            runCatching { liveRepository.warmUpHomeMetadataIfIdle() }
        }
    }

    val exitToMusicCleanly = {
        com.bilipure.music.core.live.twitch.TwitchWebViewPool.releaseIdleWebView()
        onExitToMusic()
    }

    // Exact BackHandler hierarchy: More Menu -> Page 1/2 (Live/Article) -> Page 0 (Video Home -> let system exit app)
    BackHandler(enabled = showMorePanel || pagerState.currentPage != 0) {
        when {
            showMorePanel -> showMorePanel = false
            pagerState.currentPage != 0 -> scope.launch { pagerState.animateScrollToPage(0) }
        }
    }

    // Smooth 0f..1f progress following finger drag in real time
    val liveFraction = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
    val isLivePage = pagerState.currentPage == 1
    val isArticlePage = pagerState.currentPage == 2
    // Unified frosted translucent glass surface shared by 1st-row and 2nd-row bars
    val channelBarBg = Color(0x9E0B0B10)
    val channelBarFrostedSheen = remember {
        Brush.verticalGradient(
            listOf(Color(0x18FFFFFF), Color(0x08FFFFFF)),
        )
    }

    val smoothHeaderEasing = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val reducedMotion = LocalReducedMotion.current
    val showSearchHeader = isTopHeaderVisible || showMorePanel
    val hasVisibleLiveRail = isVideoOrPostsPage && showFollowedLiveCapsules && followedLiveState.items.isNotEmpty()
    val liveRailFullHeight = if (hasVisibleLiveRail) FOLLOWED_LIVE_RAIL_HEIGHT else 0.dp
    val chromeRevealFraction by animateFloatAsState(
        targetValue = if (showSearchHeader) 1f else 0f,
        animationSpec = if (reducedMotion) {
            tween(durationMillis = BiliPureMotion.REDUCED_FADE_MS)
        } else {
            tween(
                durationMillis = if (showSearchHeader) 240 else 200,
                easing = smoothHeaderEasing,
            )
        },
        label = "videoChromeRevealFraction",
    )
    val searchHeaderHeight = 46.dp * chromeRevealFraction
    val searchHeaderAlpha = chromeRevealFraction
    val liveRailHeight = liveRailFullHeight * chromeRevealFraction
    val bottomBarClearanceForFeeds = 76.dp
    val statusBarTopPad = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val screenWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val maxSafeDrawerDp = minOf(360f, (screenWidthDp - 40).coerceAtLeast(240).toFloat())
    val drawerWidthDp = (screenWidthDp * 0.82f).coerceIn(minOf(280f, maxSafeDrawerDp), maxSafeDrawerDp).dp
    val drawerWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) { drawerWidthDp.toPx() }
    val drawerProgress = remember { Animatable(if (initialShowMoreDrawer) 1f else 0f) }
    LaunchedEffect(initialShowMoreDrawer) {
        if (initialShowMoreDrawer) {
            showMorePanel = true
            drawerProgress.snapTo(1f)
            onConsumedInitialMoreDrawer()
        }
    }
    var dragOverrideProgress by remember { mutableStateOf<Float?>(null) }
    val effectiveDrawerProgress by remember {
        derivedStateOf { (dragOverrideProgress ?: drawerProgress.value).coerceIn(0f, 1f) }
    }
    var drawerAnimJob by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(showMorePanel, reducedMotion) {
        val target = if (showMorePanel) 1f else 0f
        drawerAnimJob?.cancel()
        val fromDrag = dragOverrideProgress
        if (fromDrag != null) {
            drawerProgress.snapTo(fromDrag)
            dragOverrideProgress = null
        }
        if (reducedMotion) {
            drawerProgress.animateTo(target, animationSpec = tween(BiliPureMotion.REDUCED_FADE_MS))
        } else {
            drawerProgress.animateTo(
                targetValue = target,
                animationSpec = tween(
                    durationMillis = if (showMorePanel) 280 else 240,
                    easing = BiliPureMotion.PageEasing,
                ),
            )
        }
    }
    val isDrawerVisible by remember { derivedStateOf { effectiveDrawerProgress > 0.005f } }

    // System back closes 「更多」 drawer before leaving the screen
    BackHandler(enabled = showMorePanel) {
        showMorePanel = false
    }

    val drawerCloseDragModifier = Modifier.pointerInput(drawerWidthPx, reducedMotion) {
        val velocityTracker = VelocityTracker()
        var startProgress = 1f
        var accDx = 0f
        detectHorizontalDragGestures(
            onDragStart = {
                drawerAnimJob?.cancel()
                velocityTracker.resetTracking()
                startProgress = effectiveDrawerProgress
                dragOverrideProgress = startProgress
                accDx = 0f
            },
            onHorizontalDrag = { change, dragAmount ->
                velocityTracker.addPosition(change.uptimeMillis, change.position)
                accDx += dragAmount
                // Pure float state update — ZERO coroutine allocations during 120Hz finger drag!
                dragOverrideProgress = (startProgress + accDx / drawerWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
            },
            onDragEnd = {
                val vx = velocityTracker.calculateVelocity().x
                val cur = (dragOverrideProgress ?: drawerProgress.value).coerceIn(0f, 1f)
                val shouldClose = vx < -900f || cur < 0.58f
                if (shouldClose) {
                    showMorePanel = false
                } else {
                    drawerAnimJob?.cancel()
                    drawerAnimJob = scope.launch {
                        drawerProgress.snapTo(cur)
                        dragOverrideProgress = null
                        drawerProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 220, easing = BiliPureMotion.PageEasing),
                        )
                    }
                }
            },
            onDragCancel = {
                val cur = (dragOverrideProgress ?: drawerProgress.value).coerceIn(0f, 1f)
                drawerAnimJob?.cancel()
                drawerAnimJob = scope.launch {
                    drawerProgress.snapTo(cur)
                    dragOverrideProgress = null
                    drawerProgress.animateTo(
                        targetValue = if (showMorePanel) 1f else 0f,
                        animationSpec = tween(durationMillis = 220, easing = BiliPureMotion.PageEasing),
                    )
                }
            },
        )
    }

    CompositionLocalProvider(LocalBiliPurePalette provides palette) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isSunny) Color(0xFFF2F8FF) else Color(0xE0050507)),
    ) {
        // Main Video + Live Content + Floating Top Bar + Bottom Nav — pushed smoothly to the right in pure GPU graphicsLayer!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = drawerWidthPx * effectiveDrawerProgress
                },
        ) {
        // Full-bleed edge-to-edge HorizontalPager recorded into shared GPU GraphicsLayer for frosted glass chrome!
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            userScrollEnabled = false,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (supportsRealBlur) {
                        Modifier.drawWithContent {
                            pagerBackdropLayer.record {
                                drawRect(palette.bgCanvas)
                                this@drawWithContent.drawContent()
                            }
                            drawLayer(pagerBackdropLayer)
                        }
                    } else Modifier,
                ),
        ) { page ->
            if (page == 0) {
                LittleTvFeedScreen(
                    biliApi = biliApi,
                    aiMusicService = aiMusicService,
                    reserveManager = reserveManager,
                    initialSelectedTab = initialSelectedVideoTab,
                    onSelectTab = onSelectVideoTab,
                    cachedTabVideos = cachedTabVideos,
                    cachedTabScrollPos = cachedTabScrollPos,
                    onOpenSearch = onOpenVideoSearch,
                    onOpenMyProfile = onOpenMyProfile,
                    onOpenAnimeHub = onOpenAnimeHub,
                    onOpenQrLogin = onOpenQrLogin,
                    onOpenVideo = onOpenVideo,
                    onPlayAudioOnly = onPlayAudioOnly,
                    onExitToMusic = onExitToMusic,
                    liveRepositories = remember(liveRepository, huyaRepository, douyuRepository, acFunRepository) {
                        buildList {
                            add(LivePlatform.BILIBILI to liveRepository)
                            if (huyaRepository != null) add(LivePlatform.HUYA to huyaRepository)
                            if (douyuRepository != null) add(LivePlatform.DOUYU to douyuRepository)
                            if (acFunRepository != null) add(LivePlatform.ACFUN to acFunRepository)
                        }
                    },
                    onOpenLiveRoom = onOpenLiveRoom,
                    embeddedInPager = true,
                    isActiveInPager = pagerState.currentPage == 0 && !showMorePanel,
                    activeTabRetapSeq = activeTabRetapSeq,
                    topContentPadding = statusBarTopPad + 46.dp + liveRailFullHeight,
                    bottomBarClearance = bottomBarClearanceForFeeds,
                    onTopHeaderVisibilityChange = { vis ->
                        if (pagerState.currentPage == 0) isTopHeaderVisible = vis
                    },
                )
            } else if (page == 1) {
                val hasTwitch = isInternationalAvailable && twitchRepository != null && twitchProvider != null && preferences != null
                val hasYouTubeLive = isInternationalAvailable && youTubeRepository != null
                val extraPlatformCaches = remember { mutableMapOf<LivePlatform, LiveHomeUiCache>() }
                val livePlatforms = remember(huyaRepository, douyuRepository, acFunRepository, hasYouTubeLive, hasTwitch, algorithmProfile) {
                    val mounted = buildList {
                        add(LivePlatform.BILIBILI)
                        if (huyaRepository != null) add(LivePlatform.HUYA)
                        if (douyuRepository != null) add(LivePlatform.DOUYU)
                        if (acFunRepository != null) add(LivePlatform.ACFUN)
                        if (hasYouTubeLive) add(LivePlatform.YOUTUBE)
                        if (hasTwitch) add(LivePlatform.TWITCH)
                    }
                    mounted.filter { algorithmProfile.isLivePlatformEnabled(it) }
                        .ifEmpty { listOf(LivePlatform.BILIBILI) }
                }
                val singlePlatformFallbackRooms = remember { androidx.compose.runtime.mutableStateListOf<LiveRoom>() }
                val usePlatformCarousel = livePlatforms.size >= 2
                val carouselRealCount = if (usePlatformCarousel) {
                    livePlatforms.size
                } else {
                    singlePlatformFallbackRooms.size.coerceAtLeast(1)
                }
                val isCircularHero = carouselRealCount >= 2
                val circularVirtualCount = 10_000
                val initialPlatIdx = livePlatforms.indexOf(selectedLivePlatform).coerceAtLeast(0)
                val initialHeroVirtualPage = remember(livePlatforms.size, initialPlatIdx) {
                    if (livePlatforms.size >= 2) {
                        val mid = circularVirtualCount / 2
                        mid - (mid % livePlatforms.size) + initialPlatIdx
                    } else {
                        0
                    }
                }
                val platformPagerState = rememberPagerState(
                    initialPage = initialHeroVirtualPage,
                    pageCount = { if (isCircularHero) circularVirtualCount else carouselRealCount },
                )
                fun resolveHeroSlotIndex(virtualPage: Int, count: Int): Int {
                    if (count <= 0) return 0
                    val mod = virtualPage % count
                    return if (mod < 0) mod + count else mod
                }
                val heroRoomsByPlatform = remember { androidx.compose.runtime.mutableStateMapOf<LivePlatform, LiveRoom>() }
                var heroMuted by remember { mutableStateOf(true) }
                var heroDanmakuEnabled by remember { mutableStateOf(true) }
                var activeHeroRoomId by remember { mutableStateOf<String?>(null) }
                var heroIsPlayingFirstFrame by remember { mutableStateOf(false) }

                val liveHeroPlayer = remember {
                    val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
                        .setBufferDurationsMs(8_000, 20_000, 500, 1_200)
                        .build()
                    androidx.media3.exoplayer.ExoPlayer.Builder(context)
                        .setLoadControl(loadControl)
                        .build()
                        .apply {
                            volume = 0f
                            playWhenReady = true
                        }
                }
                DisposableEffect(liveHeroPlayer) {
                    val listener = object : androidx.media3.common.Player.Listener {
                        override fun onRenderedFirstFrame() {
                            heroIsPlayingFirstFrame = true
                        }
                    }
                    liveHeroPlayer.addListener(listener)
                    onDispose {
                        liveHeroPlayer.removeListener(listener)
                        runCatching { liveHeroPlayer.release() }
                    }
                }
                LaunchedEffect(heroMuted) {
                    liveHeroPlayer.volume = if (heroMuted) 0f else 1f
                }

                fun repoForPlatform(plat: LivePlatform): LiveRepository? = when (plat) {
                    LivePlatform.BILIBILI -> liveRepository
                    LivePlatform.DOUYIN -> douyinRepository
                    LivePlatform.HUYA -> huyaRepository
                    LivePlatform.DOUYU -> douyuRepository
                    LivePlatform.ACFUN -> acFunRepository
                    LivePlatform.YOUTUBE -> youTubeRepository
                    LivePlatform.TWITCH -> twitchRepository
                }

                // Prefetch featured live room for each enabled platform so peeking side cards show real live covers!
                LaunchedEffect(livePlatforms, pagerState.currentPage) {
                    if (pagerState.currentPage != 1) return@LaunchedEffect
                    if (livePlatforms.size == 1) {
                        val onlyPlat = livePlatforms.first()
                        val cachedList = if (onlyPlat == LivePlatform.BILIBILI) {
                            liveHomeUiCache.roomsByKey["recommend"].orEmpty()
                        } else {
                            extraPlatformCaches[onlyPlat]?.roomsByKey?.get("recommend").orEmpty()
                        }
                        val resolvedList = if (cachedList.size >= 3) {
                            cachedList.take(5)
                        } else {
                            val repo = repoForPlatform(onlyPlat)
                            runCatching {
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    repo?.getRecommendedRooms(page = 1, forceRefresh = false)?.rooms.orEmpty().take(5)
                                }
                            }.getOrDefault(cachedList)
                        }
                        if (resolvedList.isNotEmpty()) {
                            singlePlatformFallbackRooms.clear()
                            singlePlatformFallbackRooms.addAll(resolvedList)
                            heroRoomsByPlatform[onlyPlat] = resolvedList.first()
                            if (resolvedList.size >= 2 && platformPagerState.currentPage < 10) {
                                val mid = circularVirtualCount / 2
                                val target = mid - (mid % resolvedList.size)
                                runCatching { platformPagerState.scrollToPage(target) }
                            }
                        }
                    } else {
                        livePlatforms.forEach { plat ->
                            if (heroRoomsByPlatform[plat] == null) {
                                launch {
                                    val cached = if (plat == LivePlatform.BILIBILI) {
                                        liveHomeUiCache.roomsByKey["recommend"]?.firstOrNull()
                                    } else {
                                        extraPlatformCaches[plat]?.roomsByKey?.get("recommend")?.firstOrNull()
                                    }
                                    if (cached != null) {
                                        heroRoomsByPlatform[plat] = cached
                                    } else {
                                        val repo = repoForPlatform(plat)
                                        val fetched = runCatching {
                                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                repo?.getRecommendedRooms(page = 1, forceRefresh = false)?.rooms?.firstOrNull()
                                            }
                                        }.getOrNull()
                                        if (fetched != null) {
                                            heroRoomsByPlatform[plat] = fetched
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Real-time live preview playback for the currently centered hero card!
                val settledSlotIdx = resolveHeroSlotIndex(platformPagerState.settledPage, carouselRealCount)
                val centeredHeroPlat = if (usePlatformCarousel) {
                    livePlatforms.getOrNull(settledSlotIdx)
                } else {
                    livePlatforms.firstOrNull()
                }
                val centeredHeroRoom = if (usePlatformCarousel) {
                    centeredHeroPlat?.let { heroRoomsByPlatform[it] }
                } else {
                    singlePlatformFallbackRooms.getOrNull(settledSlotIdx) ?: centeredHeroPlat?.let { heroRoomsByPlatform[it] }
                }
                LaunchedEffect(pagerState.currentPage, showMorePanel, centeredHeroPlat, centeredHeroRoom?.globalId) {
                    if (pagerState.currentPage != 1 || showMorePanel || centeredHeroPlat == null || centeredHeroRoom == null) {
                        liveHeroPlayer.playWhenReady = false
                        liveHeroPlayer.pause()
                        return@LaunchedEffect
                    }
                    if (activeHeroRoomId == centeredHeroRoom.globalId && liveHeroPlayer.playbackState != androidx.media3.common.Player.STATE_IDLE) {
                        liveHeroPlayer.playWhenReady = true
                        return@LaunchedEffect
                    }
                    heroIsPlayingFirstFrame = false
                    activeHeroRoomId = centeredHeroRoom.globalId
                    val repo = repoForPlatform(centeredHeroPlat) ?: return@LaunchedEffect
                    val playInfo = runCatching {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            repo.getPlayInfo(centeredHeroRoom.roomId, preferredQn = 0)
                        }
                    }.getOrNull()
                    val bestLine = playInfo?.lines?.firstOrNull { it.url.isNotBlank() } ?: return@LaunchedEffect
                    val httpFactory = androidx.media3.datasource.DefaultHttpDataSource.Factory()
                        .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/126.0.0.0 Safari/537.36")
                        .setAllowCrossProtocolRedirects(true)
                        .apply {
                            if (bestLine.headers.isNotEmpty()) {
                                setDefaultRequestProperties(bestLine.headers)
                            }
                        }
                    val mediaSource = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(httpFactory)
                        .createMediaSource(androidx.media3.common.MediaItem.fromUri(bestLine.url))
                    liveHeroPlayer.setMediaSource(mediaSource)
                    liveHeroPlayer.volume = if (heroMuted) 0f else 1f
                    liveHeroPlayer.playWhenReady = true
                    liveHeroPlayer.prepare()
                }

                // Sync: Swiping a platform card switches active platform feed below
                LaunchedEffect(platformPagerState.settledPage, livePlatforms, usePlatformCarousel) {
                    if (!usePlatformCarousel) return@LaunchedEffect
                    val targetPlat = livePlatforms.getOrNull(resolveHeroSlotIndex(platformPagerState.settledPage, livePlatforms.size))
                    if (targetPlat != null && targetPlat != selectedLivePlatform) {
                        onSelectLivePlatform(targetPlat)
                    }
                }
                // Sync: External platform selection (e.g. from 「更多」 menu) scrolls carousel by shortest circular distance
                LaunchedEffect(selectedLivePlatform, livePlatforms, usePlatformCarousel) {
                    if (!usePlatformCarousel || livePlatforms.isEmpty()) return@LaunchedEffect
                    val targetIdx = livePlatforms.indexOf(selectedLivePlatform)
                    if (targetIdx < 0) return@LaunchedEffect
                    val currentPage = platformPagerState.currentPage
                    val currentIdx = resolveHeroSlotIndex(currentPage, livePlatforms.size)
                    if (targetIdx != currentIdx && !platformPagerState.isScrollInProgress) {
                        val size = livePlatforms.size
                        val forward = (targetIdx - currentIdx + size) % size
                        val backward = forward - size
                        val delta = if (forward <= -backward) forward else backward
                        val targetPage = (currentPage + delta).coerceIn(0, circularVirtualCount - 1)
                        runCatching { platformPagerState.animateScrollToPage(targetPage) }
                    }
                }

                // Bilibili-style Peek-Edge Real-Time Live Preview Carousel (both left & right cards clearly peek!)
                val liveHeroCarousel: @Composable () -> Unit = {
                    HorizontalPager(
                        state = platformPagerState,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 30.dp),
                        pageSpacing = 8.dp,
                        beyondViewportPageCount = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp, bottom = 2.dp),
                    ) { virtualPage ->
                        val slotIdx = resolveHeroSlotIndex(virtualPage, carouselRealCount)
                        val plat = if (usePlatformCarousel) {
                            livePlatforms[slotIdx]
                        } else {
                            livePlatforms.first()
                        }

                        val twitchAccount = if (plat == LivePlatform.TWITCH && twitchAuthManager != null) {
                            twitchAuthManager.account.collectAsState().value
                        } else null
                        val extAcc = multiLiveAccounts[plat]
                        val heroRoom = if (usePlatformCarousel) {
                            heroRoomsByPlatform[plat]
                        } else {
                            singlePlatformFallbackRooms.getOrNull(slotIdx) ?: heroRoomsByPlatform[plat]
                        }
                        val isCentered = virtualPage == platformPagerState.settledPage && pagerState.currentPage == 1

                        LiveHeroPreviewCard(
                            platform = plat,
                            room = heroRoom,
                            livePlayer = if (isCentered && heroRoom != null && activeHeroRoomId == heroRoom.globalId) liveHeroPlayer else null,
                            showVideoSurface = isCentered && heroIsPlayingFirstFrame && activeHeroRoomId == heroRoom?.globalId,
                            isMuted = heroMuted,
                            danmakuEnabled = heroDanmakuEnabled,
                            onToggleMute = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                heroMuted = !heroMuted
                            },
                            onToggleDanmaku = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                heroDanmakuEnabled = !heroDanmakuEnabled
                                android.widget.Toast.makeText(
                                    context,
                                    if (heroDanmakuEnabled) "已开启预览弹幕" else "已关闭预览弹幕",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            },
                            onOpenRoom = { room ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                liveHeroPlayer.pause()
                                onOpenLiveRoom(room)
                            },
                            onPlatformBadgeClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                when (plat) {
                                    LivePlatform.BILIBILI -> {
                                        if (isBiliLoggedIn) onOpenMyProfile() else onOpenQrLogin()
                                    }
                                    LivePlatform.YOUTUBE -> {
                                        if (youTubeLiveAccount.isLoggedIn) {
                                            YouTubeAuthManager.logout()
                                            android.widget.Toast.makeText(context, "已退出 YouTube 账号", android.widget.Toast.LENGTH_SHORT).show()
                                        } else {
                                            showYouTubeLiveLoginDialog = true
                                        }
                                    }
                                    LivePlatform.TWITCH -> {
                                        if (twitchAuthManager != null) {
                                            if (twitchAccount != null) {
                                                showTwitchAccountDialog = true
                                            } else {
                                                val authUrl = twitchAuthManager.buildOAuthStartUrl(forceVerify = false)
                                                com.bilipure.music.ui.screens.ebook.CustomTabsHelper.openUrl(context, authUrl)
                                            }
                                        }
                                    }
                                    else -> {
                                        if (extAcc?.isLoggedIn == true) {
                                            MultiPlatformLiveAuthManager.logout(plat)
                                            android.widget.Toast.makeText(context, "已退出${plat.displayName}账号", android.widget.Toast.LENGTH_SHORT).show()
                                        } else {
                                            loginDialogPlatform = plat
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    // Keep scaleX = 1f so both left & right neighbor cards stay close and visibly peek (~22dp each side),
                                    // with subtle vertical scaleY recession just like Bilibili's live hero carousel!
                                    val signedOffset = (platformPagerState.currentPage - virtualPage) + platformPagerState.currentPageOffsetFraction
                                    val pageOffset = kotlin.math.abs(signedOffset).coerceIn(0f, 1f)
                                    scaleX = 1f
                                    scaleY = if (reducedMotion) 1f else (1f - 0.06f * pageOffset)
                                    alpha = 1f - 0.16f * pageOffset
                                },
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = statusBarTopPad + searchHeaderHeight),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        if (selectedLivePlatform == LivePlatform.TWITCH && twitchRepository != null && twitchProvider != null && preferences != null) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                liveHeroCarousel()
                                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                    TwitchLiveHomePane(
                                        twitchRepository = twitchRepository,
                                        twitchProvider = twitchProvider,
                                        twitchAuthManager = twitchAuthManager,
                                        preferences = preferences,
                                        uiCache = twitchHomeUiCache,
                                        openFollowingSignal = twitchOpenFollowingSignal,
                                        showAccountDialogExternal = showTwitchAccountDialog,
                                        onDismissAccountDialogExternal = { showTwitchAccountDialog = false },
                                        onOpenRoom = onOpenLiveRoom,
                                    )
                                }
                            }
                        } else {
                            val activeRepo = when (selectedLivePlatform) {
                                LivePlatform.DOUYIN -> douyinRepository ?: liveRepository
                                LivePlatform.HUYA -> huyaRepository ?: liveRepository
                                LivePlatform.DOUYU -> douyuRepository ?: liveRepository
                                LivePlatform.ACFUN -> acFunRepository ?: liveRepository
                                LivePlatform.YOUTUBE -> youTubeRepository ?: liveRepository
                                else -> liveRepository
                            }
                            val activeCache = if (selectedLivePlatform == LivePlatform.BILIBILI) {
                                liveHomeUiCache
                            } else {
                                extraPlatformCaches.getOrPut(selectedLivePlatform) { LiveHomeUiCache() }
                            }
                            key(selectedLivePlatform) {
                                LiveHomeScreen(
                                    liveRepository = activeRepo,
                                    isBiliLoggedIn = selectedLivePlatform == LivePlatform.BILIBILI && isBiliLoggedIn,
                                    uiCache = activeCache,
                                    onOpenRoom = onOpenLiveRoom,
                                    onTopHeaderVisibilityChange = { vis ->
                                        if (pagerState.currentPage == 1) isTopHeaderVisible = vis
                                    },
                                    showTopHeroBanner = false,
                                    topHeroCarousel = liveHeroCarousel,
                                )
                            }
                        }
                    }
                }
            } else {
                articleColumnContent?.invoke(
                    statusBarTopPad + searchHeaderHeight + liveRailHeight,
                    statusBarTopPad + 46.dp + liveRailFullHeight,
                    chromeRevealFraction,
                    bottomBarClearanceForFeeds,
                    pagerState.currentPage == 2 && !showMorePanel,
                    postsTabRetapSeq,
                ) { vis ->
                    if (pagerState.currentPage == 2) isTopHeaderVisible = vis
                }
            }
        }

        // Unified Top Progressive Frosted Glass Backdrop (for Video Home & Live Hall; Posts page draws its own full-height frosted glass!)
        if (!isArticlePage && chromeRevealFraction > 0.02f) {
            ProgressiveFrostedBackdrop(
                edge = FrostedEdge.TOP,
                totalHeight = statusBarTopPad + searchHeaderHeight + liveRailHeight + 18.dp * chromeRevealFraction,
                featherHeight = 18.dp * chromeRevealFraction,
                isDark = !isSunny,
                backdropLayer = if (supportsRealBlur) pagerBackdropLayer else null,
                revealFraction = chromeRevealFraction,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        // Top Overlay Bar + Cross-Platform Followed Live Capsules
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding(),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(searchHeaderHeight)
                    .clipToBounds(),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .graphicsLayer {
                            alpha = searchHeaderAlpha
                            translationY = -(1f - searchHeaderAlpha) * 14f
                        }
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // Left: ≡ Menu Trigger -> Opens Douyin-style Left Drawer
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .pressableScale(0.92f)
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showMorePanel = !showMorePanel
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = "更多菜单",
                            tint = if (showMorePanel) biliPink else if (isSunny) Color(0xFF0F172A) else Color(0xEBFFFFFF),
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    // Center: Scrollable Minimalist Channel Strip
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        data class TopBarEntry(
                            val key: String,
                            val label: String,
                            val selected: Boolean,
                            val onClick: () -> Unit,
                        )
                        val topEntries = buildList {
                            add(
                                TopBarEntry("home", "推荐", !isLivePage && !isArticlePage && initialSelectedVideoTab == LittleTvTab.HOME) {
                                    if (!isLivePage && !isArticlePage && initialSelectedVideoTab == LittleTvTab.HOME) {
                                        activeTabRetapSeq++
                                    } else {
                                        onSelectVideoTab(LittleTvTab.HOME)
                                        if (pagerState.currentPage != 0) scope.launch { pagerState.animateScrollToPage(0) }
                                    }
                                },
                            )
                            add(
                                TopBarEntry("ranking", "热门", !isLivePage && !isArticlePage && initialSelectedVideoTab == LittleTvTab.RANKING) {
                                    if (!isLivePage && !isArticlePage && initialSelectedVideoTab == LittleTvTab.RANKING) {
                                        activeTabRetapSeq++
                                    } else {
                                        onSelectVideoTab(LittleTvTab.RANKING)
                                        if (pagerState.currentPage != 0) scope.launch { pagerState.animateScrollToPage(0) }
                                    }
                                },
                            )
                            add(
                                TopBarEntry("live", "直播", isLivePage) {
                                    if (pagerState.currentPage != 1) scope.launch { pagerState.animateScrollToPage(1) }
                                },
                            )
                            if (articleColumnContent != null) {
                                add(
                                    TopBarEntry("article", "帖子", isArticlePage) {
                                        if (pagerState.currentPage != 2) scope.launch { pagerState.animateScrollToPage(2) }
                                    },
                                )
                            }
                            add(
                                TopBarEntry("vertical", "竖屏", false) {
                                    onOpenVerticalFeed()
                                },
                            )
                            add(
                                TopBarEntry("following", "关注", !isLivePage && !isArticlePage && initialSelectedVideoTab == LittleTvTab.FOLLOWING) {
                                    onSelectVideoTab(LittleTvTab.FOLLOWING)
                                    if (pagerState.currentPage != 0) scope.launch { pagerState.animateScrollToPage(0) }
                                },
                            )
                            add(
                                TopBarEntry("anime", "追番", false) {
                                    onOpenAnimeHub()
                                },
                            )
                            add(
                                TopBarEntry("miku", "初音", !isLivePage && !isArticlePage && initialSelectedVideoTab == LittleTvTab.MIKU) {
                                    onSelectVideoTab(LittleTvTab.MIKU)
                                    if (pagerState.currentPage != 0) scope.launch { pagerState.animateScrollToPage(0) }
                                },
                            )
                            add(
                                TopBarEntry("ai", "AI", !isLivePage && !isArticlePage && initialSelectedVideoTab == LittleTvTab.AI_CONTENT) {
                                    onSelectVideoTab(LittleTvTab.AI_CONTENT)
                                    if (pagerState.currentPage != 0) scope.launch { pagerState.animateScrollToPage(0) }
                                },
                            )
                            add(
                                TopBarEntry("study", "学习", !isLivePage && !isArticlePage && initialSelectedVideoTab == LittleTvTab.STUDY) {
                                    onSelectVideoTab(LittleTvTab.STUDY)
                                    if (pagerState.currentPage != 0) scope.launch { pagerState.animateScrollToPage(0) }
                                },
                            )
                            add(
                                TopBarEntry("dance", "舞蹈", !isLivePage && !isArticlePage && initialSelectedVideoTab == LittleTvTab.DANCE) {
                                    onSelectVideoTab(LittleTvTab.DANCE)
                                    if (pagerState.currentPage != 0) scope.launch { pagerState.animateScrollToPage(0) }
                                },
                            )
                            add(
                                TopBarEntry("kichiku", "鬼畜", !isLivePage && !isArticlePage && initialSelectedVideoTab == LittleTvTab.KICHIKU) {
                                    onSelectVideoTab(LittleTvTab.KICHIKU)
                                    if (pagerState.currentPage != 0) scope.launch { pagerState.animateScrollToPage(0) }
                                },
                            )
                        }

                        topEntries.forEach { entry ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showMorePanel = false
                                        entry.onClick()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = entry.label,
                                    fontSize = if (entry.selected) 16.5.sp else 15.5.sp,
                                    fontWeight = if (entry.selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (entry.selected) {
                                        if (isSunny) Color(0xFF0F172A) else Color.White
                                    } else {
                                        if (isSunny) Color(0xFF64748B) else Color(0x9EFFFFFF)
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                Spacer(Modifier.height(3.dp))
                                Box(
                                    modifier = Modifier
                                        .width(if (entry.selected) 22.dp else 0.dp)
                                        .height(2.6.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(if (entry.selected) biliPink else Color.Transparent),
                                )
                            }
                        }
                    }

                    // Right: Clean Minimalist Search Magnifier
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .pressableScale(0.92f)
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showMorePanel = false
                                when {
                                    isLivePage -> onOpenLiveSearch()
                                    isArticlePage -> onOpenArticleSearch()
                                    else -> onOpenVideoSearch()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "搜索",
                            tint = if (isSunny) Color(0xFF0F172A) else Color(0xEBFFFFFF),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
            // Row 2: X-Style Cross-Platform Followed Live Capsules (strictly collapsed to 0dp when empty or disabled!)
            if (hasVisibleLiveRail && liveRailHeight > 0.5.dp) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(liveRailHeight)
                        .clipToBounds()
                        .graphicsLayer {
                            alpha = chromeRevealFraction
                            translationY = -(1f - chromeRevealFraction) * 10f
                        },
                ) {
                    FollowedLiveCapsuleRow(
                        items = followedLiveState.items,
                        isDark = !isSunny,
                        isAnimationActive = isLifecycleResumed && !showMorePanel && chromeRevealFraction > 0.5f,
                        listState = liveCapsuleListState,
                        onCapsuleClick = { item ->
                            scope.launch {
                                val stillLive = followedLiveRailController?.verifyStillLiveBeforeEnter(item) ?: true
                                if (!stillLive) {
                                    android.widget.Toast.makeText(context, "主播刚刚下播了", android.widget.Toast.LENGTH_SHORT).show()
                                } else {
                                    (onOpenLiveRoomFromCapsule ?: onOpenLiveRoom).invoke(item.room)
                                }
                            }
                        },
                        onOpenRecommendedRoom = { room ->
                            (onOpenLiveRoomFromCapsule ?: onOpenLiveRoom).invoke(room)
                        },
                        onLoadRecommendedRooms = { platform, followedList ->
                            followedLiveRailController?.fetchRecommendedUnfollowedRooms(
                                platform = platform,
                                followedItems = followedList,
                                limit = 9,
                            ).orEmpty()
                        },
                        onOpenAnchorProfile = { item ->
                            if (item.platform == LivePlatform.BILIBILI && item.anchorUid > 0L) {
                                onOpenAuthorProfile(item.anchorUid)
                            } else {
                                val url = when (item.platform) {
                                    LivePlatform.BILIBILI -> "https://live.bilibili.com/${item.roomId}"
                                    LivePlatform.HUYA -> "https://www.huya.com/${item.roomId}"
                                    LivePlatform.DOUYU -> "https://www.douyu.com/${item.roomId}"
                                    LivePlatform.ACFUN -> "https://live.acfun.cn/live/${item.roomId}"
                                    LivePlatform.TWITCH -> "https://www.twitch.tv/${item.room.channelLogin.ifBlank { item.roomId }}"
                                    LivePlatform.YOUTUBE -> "https://www.youtube.com/watch?v=${item.roomId}"
                                    LivePlatform.DOUYIN -> "https://live.douyin.com/${item.roomId}"
                                }
                                onOpenAnchorWebUrl(url, "${item.anchorName} · ${item.platform.displayName}")
                            }
                        },
                        onTogglePin = { item ->
                            followedLiveRailController?.togglePin(item.dedupKey)
                            android.widget.Toast.makeText(
                                context,
                                if (item.isPinned) "已取消置顶" else "已置顶显示 ${item.anchorName}",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        },
                        onHideTemporarily = { item ->
                            followedLiveRailController?.hideTemporarily(item.dedupKey)
                        },
                    )
                }
            }
            if (searchHeaderHeight > 1.dp && !isArticlePage) {
                HorizontalDivider(color = if (isSunny) Color(0x181D8BFF) else Color(0x1CFFFFFF), thickness = 0.5.dp)
            }
        }

        // X-Style 5-Icon Frosted Bottom Navigation Bar (Video Home & Posts pages ONLY; NEVER on Live Hall!)
        if (isVideoOrPostsPage) {
            MikuBottomNavigationBar(
                selectedTab = if (isArticlePage) MikuBottomNavTab.POSTS else MikuBottomNavTab.HOME,
                isVisible = isTopHeaderVisible && !showMorePanel,
                isDark = !isSunny,
                accentColor = biliPink,
                unreadSummary = unreadSummary,
                isBiliLoggedIn = isBiliLoggedIn,
                backdropLayer = if (supportsRealBlur) pagerBackdropLayer else null,
                onTabClick = { tab ->
                    when (tab) {
                        MikuBottomNavTab.HOME -> {
                            isTopHeaderVisible = true
                            if (pagerState.currentPage == 0 && initialSelectedVideoTab == LittleTvTab.HOME) {
                                activeTabRetapSeq++
                            } else {
                                onSelectVideoTab(LittleTvTab.HOME)
                                if (pagerState.currentPage != 0) scope.launch { pagerState.animateScrollToPage(0) }
                            }
                        }
                        MikuBottomNavTab.MUSIC -> exitToMusicCleanly()
                        MikuBottomNavTab.AI_ASSISTANT -> onOpenAiAssistant()
                        MikuBottomNavTab.POSTS -> {
                            if (articleColumnContent != null) {
                                isTopHeaderVisible = true
                                if (pagerState.currentPage == 2) {
                                    postsTabRetapSeq++
                                } else {
                                    scope.launch { pagerState.animateScrollToPage(2) }
                                }
                            }
                        }
                        MikuBottomNavTab.VERTICAL_VIDEO -> onOpenVerticalFeed()
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        // Subtle dim scrim over the pushed-aside main content (blocks stray taps & drags left cleanly!)
        if (isDrawerVisible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(Color.Black.copy(alpha = 0.42f * effectiveDrawerProgress))
                    }
                    .then(drawerCloseDragModifier)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                    ) { showMorePanel = false },
            )
        }
        } // End pushed-aside main content Box

        // Stitch-Redesigned Push-Aside Left 「更多」 Personal Hub Drawer
        if (isDrawerVisible) {
            val hasTwitch = isInternationalAvailable && twitchRepository != null && twitchProvider != null && preferences != null
            val availableLivePlatforms = remember(huyaRepository, douyuRepository, acFunRepository, isInternationalAvailable, youTubeRepository, hasTwitch) {
                buildList {
                    add(LivePlatform.BILIBILI)
                    if (huyaRepository != null) add(LivePlatform.HUYA)
                    if (douyuRepository != null) add(LivePlatform.DOUYU)
                    if (acFunRepository != null) add(LivePlatform.ACFUN)
                    if (isInternationalAvailable && youTubeRepository != null) add(LivePlatform.YOUTUBE)
                    if (hasTwitch) add(LivePlatform.TWITCH)
                }
            }
            val liveCountByPlatform = remember(followedLiveState.items) {
                followedLiveState.items.groupingBy { it.platform }.eachCount()
            }
            val availableActionIds = remember(articleColumnContent) {
                MikuDrawerActionRegistry.ALL_ACTIONS.map { it.stableId }.toSet()
            }

            MikuMoreDrawer(
                outerPalette = palette,
                drawerPaletteForAvatar = palette,
                isDrawerVisible = isDrawerVisible,
                preferences = preferences,
                isDoubleColumn = isDoubleColumn,
                showFollowedLiveCapsules = showFollowedLiveCapsules,
                availableLivePlatforms = availableLivePlatforms,
                selectedLivePlatform = selectedLivePlatform,
                isOnLivePage = isLivePage,
                liveCountByPlatform = liveCountByPlatform,
                availableActionIds = availableActionIds,
                unreadBadgeText = if (isBiliLoggedIn) unreadSummary.badgeText() else null,
                onCloseDrawer = { showMorePanel = false },
                onOpenMikuProfile = onOpenMikuProfile,
                onOpenMessageCenter = onOpenMessageCenter,
                onOpenAlgorithmCard = onOpenAlgorithmCard,
                onExecuteAction = { actionId ->
                    when (actionId) {
                        MikuDrawerActionRegistry.ID_VERTICAL_VIDEO -> onOpenVerticalFeed()
                        MikuDrawerActionRegistry.ID_FOLLOWING_UP -> {
                            onSelectVideoTab(LittleTvTab.FOLLOWING)
                            if (pagerState.currentPage != 0) scope.launch { pagerState.animateScrollToPage(0) }
                        }
                        MikuDrawerActionRegistry.ID_ANIME_HUB -> onOpenAnimeHub()
                        MikuDrawerActionRegistry.ID_PLAY_HISTORY -> onOpenHistory()
                        MikuDrawerActionRegistry.ID_BILI_FAVORITES -> onOpenBiliFavList()
                        MikuDrawerActionRegistry.ID_AI_PLAYLIST_MATCH -> onOpenAiMatch()
                        MikuDrawerActionRegistry.ID_NOVEL_READER -> onOpenNovelRouteOne()
                        MikuDrawerActionRegistry.ID_LIVE_SEARCH -> onOpenLiveSearch()
                        MikuDrawerActionRegistry.ID_MUSIC_HOME -> exitToMusicCleanly()
                        MikuDrawerActionRegistry.ID_POSTS_FEED -> {
                            if (articleColumnContent != null) {
                                scope.launch { pagerState.animateScrollToPage(2) }
                            } else {
                                onOpenArticleColumn()
                            }
                        }
                        MikuDrawerActionRegistry.ID_MESSAGE_CENTER -> onOpenMessageCenter()
                        MikuDrawerActionRegistry.ID_VIDEO_SEARCH -> onOpenVideoSearch()
                        MikuDrawerActionRegistry.ID_LOCAL_NOVEL_SHELF -> onOpenNovel()
                        MikuDrawerActionRegistry.ID_Z_LIBRARY -> onOpenZLibrary()
                        MikuDrawerActionRegistry.ID_CHANGHENG_FOCUS -> onOpenChangheng()
                        MikuDrawerActionRegistry.ID_KOMI_STORE -> onOpenKomiStore()
                        MikuDrawerActionRegistry.ID_ZHIHU_PLUS -> onOpenZhihuPlus()
                        MikuDrawerActionRegistry.ID_LIFE_GUIDE -> onOpenLifeGuide()
                        MikuDrawerActionRegistry.ID_BROWSER -> onOpenBrowser()
                    }
                },
                onSelectLivePlatform = { plat ->
                    onSelectLivePlatform(plat)
                    scope.launch { pagerState.animateScrollToPage(1) }
                },
                onOpenLiveHall = {
                    scope.launch { pagerState.animateScrollToPage(1) }
                },
                onOpenSettings = onOpenSettings,
                onSetDoubleColumn = { doubleCol ->
                    LittleTvLayoutStore.setDoubleColumn(context, doubleCol)
                    android.widget.Toast.makeText(
                        context,
                        if (doubleCol) "已切换为双列瀑布流布局" else "已切换为单列预览布局",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                },
                onSetShowFollowedLiveCapsules = { enabled ->
                    preferences?.setShowFollowedLiveCapsules(enabled)
                    followedLiveRailController?.setFeatureEnabled(enabled)
                },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(drawerWidthDp)
                    .graphicsLayer {
                        translationX = -drawerWidthPx * (1f - effectiveDrawerProgress)
                    }
                    .then(drawerCloseDragModifier),
            )
        }
    }

    loginDialogPlatform?.let { targetPlatform ->
        LivePlatformLoginDialog(
            platform = targetPlatform,
            onDismiss = { loginDialogPlatform = null },
            onLoginSuccess = {
                loginDialogPlatform = null
                MultiPlatformLiveAuthManager.refresh(targetPlatform)
            },
        )
    }

    if (showYouTubeLiveLoginDialog) {
        YouTubeLoginDialog(
            onDismiss = { showYouTubeLiveLoginDialog = false },
            onLoginSuccess = { showYouTubeLiveLoginDialog = false },
        )
    }
    }
}

@Composable
private fun LivePlatformSwitchCard(
    platform: LivePlatform,
    isLoggedIn: Boolean,
    accountLabel: String,
    totalCount: Int,
    index: Int,
    onLoginClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (gradStart, gradEnd, subtitle) = when (platform) {
        LivePlatform.BILIBILI -> Triple(Color(0xFF0E0E12), Color(0xFF1C1017), "热门分区 · 实时弹幕 · 关注开播同步")
        LivePlatform.DOUYIN -> Triple(Color(0xFF0E0E12), Color(0xFF1C1017), "原画蓝光 · 热门分区 · 支持账号登录")
        LivePlatform.HUYA -> Triple(Color(0xFF0E0E12), Color(0xFF1C1017), "蓝光高清 · 多线路秒开 · 电竞热门")
        LivePlatform.DOUYU -> Triple(Color(0xFF0E0E12), Color(0xFF1C1017), "原画 2K60 · 全分区直播 · 多 CDN")
        LivePlatform.ACFUN -> Triple(Color(0xFF0E0E12), Color(0xFF1C1017), "虚拟偶像 · 蓝光 8M · 免登录畅看")
        LivePlatform.YOUTUBE -> Triple(Color(0xFF0E0E12), Color(0xFF1C1017), "全球直播 · 官方播放器 · 同步账号登录")
        LivePlatform.TWITCH -> Triple(Color(0xFF0E0E12), Color(0xFF1C1017), "国际直播 · 官方嵌入 · 实时聊天室")
    }
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = modifier
            .height(112.dp)
            .shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = Color(0x44000000),
                spotColor = Color(0x38000000),
            )
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(gradStart, gradEnd)))
            .border(1.dp, Color(0x38FF5C93), shape)
            .padding(horizontal = 16.dp, vertical = 13.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF5C93)),
                    )
                    Text(
                        text = "${platform.displayName}直播",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1,
                    )
                }

                // Account Login / Logout Pill
                Box(
                    modifier = Modifier
                        .pressableScale(0.94f)
                        .clip(RoundedCornerShape(50))
                        .background(if (isLoggedIn) Color(0x47E84A85) else Color(0xFFE84A85))
                        .border(
                            width = 0.8.dp,
                            color = if (isLoggedIn) Color(0x70FF85AF) else Color(0x88FFFFFF),
                            shape = RoundedCornerShape(50),
                        )
                        .clickable(onClick = onLoginClick)
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = accountLabel,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(totalCount) { i ->
                        val active = i == index
                        Box(
                            modifier = Modifier
                                .size(width = if (active) 12.dp else 5.dp, height = 5.dp)
                                .clip(CircleShape)
                                .background(if (active) Color.White else Color.White.copy(alpha = 0.42f)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DouyinDrawerTopAction(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (highlighted) Color(0xFFFF5C93) else Color(0xFFF0F0F4),
            modifier = Modifier.size(25.dp),
        )
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
            color = if (highlighted) Color(0xFFFFB3CE) else Color(0xFFC8C8D0),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun DouyinDrawerAppTile(
    icon: ImageVector,
    label: String,
    badgeBg: Color,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(badgeBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = label,
            fontSize = 11.5.sp,
            color = Color(0xFFD0D0D8),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun CompanionDrawerRow(
    icon: ImageVector,
    badgeBg: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressableScale(0.97f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(badgeBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = Color.White,
                modifier = Modifier.size(19.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF5F5F7),
                maxLines = 1,
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = Color(0xFF9C9CA8),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = Color(0xFFFF85AF),
            modifier = Modifier.size(19.dp),
        )
    }
}

/**
 * Bilibili-style Compact Peek-Edge Real-Time Live Hero Preview Card:
 * - Sleek 16:9 live viewport with subtle top-right LIVE badge & bottom-right danmaku/mute controls
 * - Compact bottom bar with anchor avatar + name + title on left and color-coded platform pill on right
 * - Adapts seamlessly to both Dark Pink and Sunny White-Blue themes
 */
@Composable
private fun LiveHeroPreviewCard(
    platform: LivePlatform,
    room: LiveRoom?,
    livePlayer: androidx.media3.exoplayer.ExoPlayer?,
    showVideoSurface: Boolean,
    isMuted: Boolean,
    danmakuEnabled: Boolean,
    onToggleMute: () -> Unit,
    onToggleDanmaku: () -> Unit,
    onOpenRoom: (LiveRoom) -> Unit,
    onPlatformBadgeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val isDark = palette.isDark
    val (platformLabel, platformColor) = when (platform) {
        LivePlatform.BILIBILI -> "哔哩哔哩" to Color(0xFFEC4899)
        LivePlatform.HUYA -> "虎牙直播" to Color(0xFFFF9600)
        LivePlatform.DOUYU -> "斗鱼直播" to Color(0xFFFF5D23)
        LivePlatform.ACFUN -> "AcFun" to Color(0xFFFD4C5D)
        LivePlatform.YOUTUBE -> "YouTube" to Color(0xFFFF2D20)
        LivePlatform.TWITCH -> "Twitch" to Color(TWITCH_BRAND_COLOR_HEX)
        LivePlatform.DOUYIN -> "抖音直播" to Color(0xFFFE2C55)
    }
    val cardShape = RoundedCornerShape(12.dp)
    val cardSurface = if (isDark) Color(0xFF141419) else palette.bgSurface
    val footerBg = if (isDark) Color(0xFF111116) else palette.bgSurface
    val borderColor = if (isDark) Color(0x28FFFFFF) else palette.divider.copy(alpha = 0.85f)

    Column(
        modifier = modifier
            .clip(cardShape)
            .background(cardSurface)
            .border(0.7.dp, borderColor, cardShape)
            .clickable(enabled = room != null) {
                room?.let(onOpenRoom)
            },
    ) {
        // Top 16:9 Real-Time Live Stream Viewport (compact Bilibili proportions)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(if (isDark) Color(0xFF0A0A0E) else palette.bgElevated)
                .clipToBounds(),
        ) {
            if (room != null && room.coverUrl.isNotBlank()) {
                AsyncImage(
                    model = room.coverUrl,
                    contentDescription = room.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    platformColor.copy(alpha = if (isDark) 0.24f else 0.16f),
                                    if (isDark) Color(0xFF111118) else palette.bgElevated,
                                ),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${platformLabel}精彩直播加载中…",
                        fontSize = 12.5.sp,
                        color = palette.textSecondary,
                    )
                }
            }

            if (livePlayer != null) {
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { ctx ->
                        android.view.TextureView(ctx).also { tv -> livePlayer.setVideoTextureView(tv) }
                    },
                    update = { tv -> livePlayer.setVideoTextureView(tv) },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = if (showVideoSurface) 1f else 0f },
                )
            }

            // Subtle top-right LIVE badge like Bilibili hero card
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(platformColor.copy(alpha = 0.88f))
                    .padding(horizontal = 7.dp, vertical = 2.5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(4.5.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                )
                Text(
                    text = "直播中",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }

            // Subtle bottom legibility gradient for controls only
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000))),
                    ),
            )

            // Bottom-Right Floating Danmaku & Audio Mute Controls
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 8.dp, bottom = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(27.dp)
                        .clip(CircleShape)
                        .background(Color(0x8A0B0B0F))
                        .border(
                            width = 0.7.dp,
                            color = if (danmakuEnabled) platformColor.copy(alpha = 0.75f) else Color(0x33FFFFFF),
                            shape = CircleShape,
                        )
                        .clickable(onClick = onToggleDanmaku),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (danmakuEnabled) "弹" else "禁",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (danmakuEnabled) Color(0xFFFFC2D8) else Color(0xAAFFFFFF),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(27.dp)
                        .clip(CircleShape)
                        .background(Color(0x8A0B0B0F))
                        .border(0.7.dp, Color(0x33FFFFFF), CircleShape)
                        .clickable(onClick = onToggleMute),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isMuted) androidx.compose.material.icons.Icons.Rounded.VolumeOff else androidx.compose.material.icons.Icons.Rounded.VolumeUp,
                        contentDescription = if (isMuted) "开启声音" else "静音",
                        tint = if (isMuted) Color(0xDDFFFFFF) else Color(0xFFFFC2D8),
                        modifier = Modifier.size(14.5.dp),
                    )
                }
            }
        }

        // Compact Bottom Bar: Left Anchor Avatar + Name + Title | Right Color-Coded Platform Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(footerBg)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (isDark) Color(0xFF1D1D25) else palette.bgElevated)
                    .border(1.1.dp, platformColor.copy(alpha = 0.85f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (room != null && room.anchorAvatar.isNotBlank()) {
                    AsyncImage(
                        model = room.anchorAvatar,
                        contentDescription = room.anchorName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = (room?.anchorName?.firstOrNull() ?: platformLabel.first()).toString(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(0.5.dp),
            ) {
                Text(
                    text = room?.anchorName?.ifBlank { platformLabel } ?: platformLabel,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = room?.title?.ifBlank { "点击进入实时直播间" } ?: "左右滑动切换直播平台",
                    fontSize = 11.sp,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Color-coded Platform Nameplate Pill
            Box(
                modifier = Modifier
                    .pressableScale(0.95f)
                    .clip(RoundedCornerShape(50))
                    .background(platformColor.copy(alpha = if (isDark) 0.16f else 0.12f))
                    .border(0.9.dp, platformColor.copy(alpha = 0.72f), RoundedCornerShape(50))
                    .clickable(onClick = onPlatformBadgeClick)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = platformLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = platformColor,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
