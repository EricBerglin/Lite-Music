package com.bilipure.music.ui.screens

import android.app.Activity
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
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
    val context = LocalContext.current
    val darkPurplePalette = remember {
        BiliPurePalette(
            id = AppThemeId.DARK,
            isDark = true,
            bgCanvas = Color(0xFF07070A),
            bgSurface = Color(0xFF111115),
            bgElevated = Color(0xFF1A1A20),
            glassSurface = Color(0xFF121216),
            glassBorder = Color(0x2EA855F7),
            accent = Color(0xFFA855F7),
            accentSecondary = Color(0xFFC084FC),
            accentSoft = Color(0x389333EA),
            goldSoft = Color(0x38F59E0B),
            roseChipText = Color(0xFFD8B4FE),
            onAccent = Color.White,
            onAccentPill = Color.White,
            textPrimary = Color(0xFFF5F5F7),
            textSecondary = Color(0xFFB5B5BD),
            textMuted = Color(0xFF82828C),
            divider = Color(0x29A855F7),
            danger = Color(0xFFFF6B8A),
            success = Color(0xFF4ADE80),
            ambientTop = Color(0xFF0A0A0C),
            ambientBottom = Color(0xFF000000),
            accentFill = Color(0xFF8B5CF6),
            onAccentFill = Color.White,
            brandAccentOverride = Color(0xFFA855F7),
        )
    }
    val hostActivity = remember(context) {
        var c = context
        while (c is ContextWrapper) {
            if (c is Activity) break
            c = c.baseContext
        }
        c as? Activity
    }
    LaunchedEffect(hostActivity) {
        val win = hostActivity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(win, win.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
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
    CompositionLocalProvider(LocalBiliPurePalette provides darkPurplePalette) {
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
    initialPage: Int = 0,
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
    articleColumnContent: (@Composable (topContentPadding: androidx.compose.ui.unit.Dp, fullTopClearance: androidx.compose.ui.unit.Dp, onTopHeaderVisibilityChange: (Boolean) -> Unit) -> Unit)? = null,
    onOpenMyProfile: () -> Unit,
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
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val palette = remember {
        BiliPurePalette(
            id = AppThemeId.DARK,
            isDark = true,
            bgCanvas = Color(0xFF07070A),       // Deep OLED black canvas
            bgSurface = Color(0xFF111115),      // Deep jet-black card surface
            bgElevated = Color(0xFF1A1A20),     // Elevated dark-black chip/pill
            glassSurface = Color(0xFF121216),   // Deep black glass
            glassBorder = Color(0x2EA855F7),    // Subtle purple card rim
            accent = Color(0xFFA855F7),         // Luminous purple accent
            accentSecondary = Color(0xFFC084FC),// Soft lavender highlight
            accentSoft = Color(0x389333EA),     // Subtle purple accent tint
            goldSoft = Color(0x38F59E0B),
            roseChipText = Color(0xFFD8B4FE),
            onAccent = Color.White,
            onAccentPill = Color.White,
            textPrimary = Color(0xFFF5F5F7),    // Crisp white primary text
            textSecondary = Color(0xFFB5B5BD),  // Cool grey secondary text
            textMuted = Color(0xFF82828C),      // Muted metadata
            divider = Color(0x29A855F7),        // Subtle dark-purple hairline border
            danger = Color(0xFFFF6B8A),
            success = Color(0xFF4ADE80),
            ambientTop = Color(0xFF0A0A0C),
            ambientBottom = Color(0xFF000000),
            accentFill = Color(0xFF8B5CF6),     // Solid purple fill for all accent buttons
            onAccentFill = Color.White,
            brandAccentOverride = Color(0xFFA855F7),
        )
    }

    // Lock system status bar & navigation bar icons to light (white) on the dark-purple 2nd floor
    val hostActivity = remember(context) {
        var c = context
        while (c is ContextWrapper) {
            if (c is Activity) break
            c = c.baseContext
        }
        c as? Activity
    }
    LaunchedEffect(hostActivity) {
        val win = hostActivity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(win, win.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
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
    var isTopHeaderVisible by remember { mutableStateOf(true) }
    var showMorePanel by remember { mutableStateOf(false) }
    var loginDialogPlatform by remember { mutableStateOf<LivePlatform?>(null) }
    var showYouTubeLiveLoginDialog by remember { mutableStateOf(false) }
    val isInternationalAvailable by NetworkRegionDetector.isInternationalAvailable.collectAsState()
    val multiLiveAccounts by MultiPlatformLiveAuthManager.accounts.collectAsState()
    val youTubeLiveAccount by YouTubeAuthManager.account.collectAsState()
    val algorithmProfile by com.bilipure.music.core.recommendation.AlgorithmCardStore.profile.collectAsState()
    val isDoubleColumn by LittleTvLayoutStore.isDoubleColumn.collectAsState()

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
    // Upper status bar = 100% transparent; lower channel/menu bar = semi-transparent black
    val channelBarBg = Color(0x88000000)

    val smoothHeaderEasing = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val showSearchHeader = isTopHeaderVisible || showMorePanel
    val searchHeaderHeight by animateDpAsState(
        targetValue = if (showSearchHeader) 46.dp else 0.dp,
        animationSpec = tween(durationMillis = 240, easing = smoothHeaderEasing),
        label = "videoSearchHeaderHeight",
    )
    val searchHeaderAlpha by animateFloatAsState(
        targetValue = if (showSearchHeader) 1f else 0f,
        animationSpec = tween(durationMillis = 200, easing = smoothHeaderEasing),
        label = "videoSearchHeaderAlpha",
    )
    val reducedMotion = LocalReducedMotion.current
    val statusBarTopPad = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val screenWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val drawerWidthDp = (screenWidthDp * 0.80f).coerceIn(268f, 340f).dp
    val drawerWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) { drawerWidthDp.toPx() }
    val drawerProgress = remember { Animatable(0f) }
    var drawerAnimJob by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(showMorePanel, reducedMotion) {
        val target = if (showMorePanel) 1f else 0f
        drawerAnimJob?.cancel()
        if (reducedMotion) {
            drawerProgress.animateTo(target, animationSpec = tween(BiliPureMotion.REDUCED_FADE_MS))
        } else {
            drawerProgress.animateTo(target, animationSpec = BiliPureMotion.drawerSpring())
        }
    }
    val isDrawerVisible by remember { derivedStateOf { drawerProgress.value > 0.005f } }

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
                startProgress = drawerProgress.value.coerceIn(0f, 1f)
                accDx = 0f
            },
            onHorizontalDrag = { change, dragAmount ->
                velocityTracker.addPosition(change.uptimeMillis, change.position)
                accDx += dragAmount
                val next = (startProgress + accDx / drawerWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                drawerAnimJob?.cancel()
                drawerAnimJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    drawerProgress.snapTo(next)
                }
            },
            onDragEnd = {
                val vx = velocityTracker.calculateVelocity().x
                val shouldClose = vx < -900f || drawerProgress.value < 0.58f
                if (shouldClose) {
                    showMorePanel = false
                } else {
                    drawerAnimJob?.cancel()
                    drawerAnimJob = scope.launch {
                        drawerProgress.animateTo(1f, animationSpec = BiliPureMotion.drawerSpring())
                    }
                }
            },
            onDragCancel = {
                drawerAnimJob?.cancel()
                drawerAnimJob = scope.launch {
                    drawerProgress.animateTo(if (showMorePanel) 1f else 0f, animationSpec = BiliPureMotion.drawerSpring())
                }
            },
        )
    }

    CompositionLocalProvider(LocalBiliPurePalette provides palette) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            // Pure black semi-transparent backdrop (~88% opaque, subtle translucency)
            .background(Color(0xE0050507)),
    ) {
        // Main Video + Live Content + Floating Top Bar — pushed smoothly to the right in pure GPU graphicsLayer!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = drawerWidthPx * drawerProgress.value
                },
        ) {
        // Full-bleed edge-to-edge HorizontalPager (swipe disabled so horizontal video card swiping never jumps to Live!)
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            userScrollEnabled = false,
            modifier = Modifier.fillMaxSize(),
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
                    topContentPadding = statusBarTopPad + 46.dp,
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
                val initialPlatIdx = livePlatforms.indexOf(selectedLivePlatform).coerceAtLeast(0)
                val platformPagerState = rememberPagerState(
                    initialPage = initialPlatIdx,
                    pageCount = { livePlatforms.size },
                )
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

                // Real-time live preview playback for the currently centered platform hero card!
                val centeredHeroPlat = livePlatforms.getOrNull(platformPagerState.settledPage)
                val centeredHeroRoom = centeredHeroPlat?.let { heroRoomsByPlatform[it] }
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
                LaunchedEffect(platformPagerState.settledPage, livePlatforms) {
                    val targetPlat = livePlatforms.getOrNull(platformPagerState.settledPage)
                    if (targetPlat != null && targetPlat != selectedLivePlatform) {
                        onSelectLivePlatform(targetPlat)
                    }
                }
                // Sync: External platform selection (e.g. from 「更多」 menu) scrolls carousel to match
                LaunchedEffect(selectedLivePlatform, livePlatforms) {
                    val idx = livePlatforms.indexOf(selectedLivePlatform)
                    if (idx >= 0 && idx != platformPagerState.currentPage && !platformPagerState.isScrollInProgress) {
                        runCatching { platformPagerState.animateScrollToPage(idx) }
                    }
                }

                // Stitch Dark-Purple Peek-Edge Real-Time Live Preview Carousel
                val liveHeroCarousel: @Composable () -> Unit = {
                    HorizontalPager(
                        state = platformPagerState,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 24.dp),
                        pageSpacing = 12.dp,
                        beyondViewportPageCount = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 4.dp),
                    ) { pIdx ->
                        val plat = livePlatforms[pIdx]

                        val twitchAccount = if (plat == LivePlatform.TWITCH && twitchAuthManager != null) {
                            twitchAuthManager.account.collectAsState().value
                        } else null
                        val extAcc = multiLiveAccounts[plat]
                        val heroRoom = heroRoomsByPlatform[plat]
                        val isCentered = pIdx == platformPagerState.settledPage && pagerState.currentPage == 1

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
                                    // Deferred pageOffset read inside graphicsLayer for zero-recomposition 120Hz swipe!
                                    val signedOffset = (platformPagerState.currentPage - pIdx) + platformPagerState.currentPageOffsetFraction
                                    val pageOffset = kotlin.math.abs(signedOffset).coerceIn(0f, 1f)
                                    val cardScale = if (reducedMotion) 1f else (1f - 0.08f * pageOffset)
                                    scaleX = cardScale
                                    scaleY = cardScale
                                    alpha = 1f - 0.28f * pageOffset
                                    translationY = if (reducedMotion) 0f else (pageOffset * 10f)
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
                    statusBarTopPad + searchHeaderHeight,
                    statusBarTopPad + 46.dp,
                ) { vis ->
                    if (pagerState.currentPage == 2) isTopHeaderVisible = vis
                }
            }
        }

        // Top Overlay Bar:
        // Both upper status bar & lower channel/menu bar share the same sleek semi-transparent black glass
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(channelBarBg)
                    .statusBarsPadding(),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(searchHeaderHeight)
                    .background(channelBarBg)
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
                            tint = if (showMorePanel) biliPink else Color(0xEBFFFFFF),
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
                                    color = if (entry.selected) Color.White else Color(0x9EFFFFFF),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                Spacer(Modifier.height(3.dp))
                                Box(
                                    modifier = Modifier
                                        .width(if (entry.selected) 22.dp else 0.dp)
                                        .height(2.6.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(if (entry.selected) Color(0xFFA855F7) else Color.Transparent),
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
                            tint = Color(0xEBFFFFFF),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
            if (searchHeaderHeight > 1.dp) {
                HorizontalDivider(color = Color(0x1CFFFFFF), thickness = 0.5.dp)
            }
        }

        // Subtle dim scrim over the pushed-aside main content (tap OR drag left anywhere to close drawer!)
        if (isDrawerVisible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(Color.Black.copy(alpha = 0.36f * drawerProgress.value.coerceIn(0f, 1f)))
                    }
                    .then(drawerCloseDragModifier)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                    ) { showMorePanel = false },
            )
        }
        } // End pushed-aside main content Box

        // Douyin-style Push-Aside Left 「更多」 Drawer (slides in seamlessly & supports finger drag-to-close!)
        if (isDrawerVisible) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(drawerWidthDp)
                .fillMaxHeight()
                .graphicsLayer {
                    translationX = -drawerWidthPx * (1f - drawerProgress.value)
                }
                .then(drawerCloseDragModifier),
        ) {
            val hasTwitch = isInternationalAvailable && twitchRepository != null && twitchProvider != null && preferences != null
            val twitchPurple = Color(TWITCH_BRAND_COLOR_HEX)
            val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val drawerCardBg = Color(0xFF111018)
            val drawerCardBorder = Color(0x2EA855F7)
            val drawerCardShape = RoundedCornerShape(18.dp)

            // Strictly NO Douyin in the Live Platforms strip!
            val drawerLivePlatforms = buildList {
                add(Triple(LivePlatform.BILIBILI, "哔哩哔哩", Color(0xFFEC4899)))
                if (huyaRepository != null) add(Triple(LivePlatform.HUYA, "虎牙", Color(0xFFF59E0B)))
                if (douyuRepository != null) add(Triple(LivePlatform.DOUYU, "斗鱼", Color(0xFFFF5D23)))
                if (acFunRepository != null) add(Triple(LivePlatform.ACFUN, "AcFun", Color(0xFFFD4C5D)))
                if (isInternationalAvailable && youTubeRepository != null) add(Triple(LivePlatform.YOUTUBE, "YouTube", Color(0xFFFF2D20)))
                if (hasTwitch) add(Triple(LivePlatform.TWITCH, "Twitch", twitchPurple))
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFA0B0A11))
                    .border(
                        width = 0.6.dp,
                        color = Color(0x28A855F7),
                        shape = RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp),
                    )
                    .statusBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = navBottomPad + 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 1. Compact Top Brand & 「我的主页」 Pill Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF9333EA))
                                .border(2.dp, Color(0x55C084FC), CircleShape),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = "MikuMiku",
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFF5F5F7),
                            )
                            Text(
                                text = "影音探索中心",
                                fontSize = 11.sp,
                                color = Color(0xFF8C8C9A),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .pressableScale(0.95f)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF171522))
                            .border(0.8.dp, Color(0x45A855F7), RoundedCornerShape(50))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showMorePanel = false
                                onOpenMyProfile()
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Person,
                            contentDescription = "我的主页",
                            tint = Color(0xFFA855F7),
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "我的主页",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFEAEAF2),
                        )
                    }
                }

                // 2. Section 1: Core Discovery & Layout Card (算法推荐 + 单双列切换 + 4列快捷入口)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(drawerCardShape)
                        .background(drawerCardBg)
                        .border(0.75.dp, drawerCardBorder, drawerCardShape)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Featured 「算法推荐」 Banner
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressableScale(0.98f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF211834), Color(0xFF171423)),
                                ),
                            )
                            .border(0.8.dp, Color(0x55A855F7), RoundedCornerShape(14.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showMorePanel = false
                                onOpenAlgorithmCard()
                            }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFFA855F7), Color(0xFF7C3AED)),
                                    ),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "算法推荐",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "算法推荐",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Text(
                                text = "自定义平台与分区权重",
                                fontSize = 11.sp,
                                color = Color(0xFFA8A6B8),
                                maxLines = 1,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = Color(0xFF9C9CA8),
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    // Single / Double Column Segmented Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "首页布局",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFB5B5C2),
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xFF191822))
                                .border(0.6.dp, Color(0x28A855F7), RoundedCornerShape(50))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            listOf(false to "单列", true to "双列").forEach { (doubleCol, label) ->
                                val active = isDoubleColumn == doubleCol
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (active) Color(0xFF8B5CF6) else Color.Transparent)
                                        .clickable {
                                            if (!active) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                LittleTvLayoutStore.setDoubleColumn(context, doubleCol)
                                                android.widget.Toast.makeText(
                                                    context,
                                                    if (doubleCol) "已切换为双列推荐模式" else "已切换为单列预览模式",
                                                    android.widget.Toast.LENGTH_SHORT,
                                                ).show()
                                                showMorePanel = false
                                            }
                                        }
                                        .padding(horizontal = 13.dp, vertical = 5.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) Color.White else Color(0xFF9C9CA8),
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = Color(0x16FFFFFF), thickness = 0.6.dp)

                    // 4-Column Purple Quick Actions: 竖屏视频 | 追番区 | 关注UP | 搜索直播
                    val quickActions = listOf(
                        Triple(Icons.Outlined.Smartphone, "竖屏视频") { showMorePanel = false; onOpenVerticalFeed() },
                        Triple(Icons.Outlined.SmartDisplay, "追番区") { showMorePanel = false; onOpenAnimeHub() },
                        Triple(Icons.Outlined.FavoriteBorder, "关注UP") {
                            onSelectVideoTab(LittleTvTab.FOLLOWING)
                            showMorePanel = false
                            if (pagerState.currentPage != 0) scope.launch { pagerState.animateScrollToPage(0) }
                        },
                        Triple(Icons.Outlined.Search, "搜索直播") { showMorePanel = false; onOpenLiveSearch() },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        quickActions.forEach { (icon, label, action) ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        action()
                                    }
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = Color(0xFFA855F7),
                                    modifier = Modifier.size(21.dp),
                                )
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    color = Color(0xFFB5B5C2),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }

                // 3. Section 2: Compact 2x2 「直播平台」 Pills (NO Douyin!)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "直播平台",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFB5B5C2),
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showMorePanel = false
                                    scope.launch { pagerState.animateScrollToPage(1) }
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "进入直播",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFFA855F7),
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = Color(0xFFA855F7),
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }

                    drawerLivePlatforms.chunked(2).forEach { rowPlats ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            rowPlats.forEach { (plat, title, dotColor) ->
                                val isSelectedPlat = isLivePage && selectedLivePlatform == plat
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .pressableScale(0.97f)
                                        .clip(RoundedCornerShape(50))
                                        .background(if (isSelectedPlat) Color(0xFF1D172B) else drawerCardBg)
                                        .border(
                                            width = 0.75.dp,
                                            color = if (isSelectedPlat) Color(0x88A855F7) else Color(0x26A855F7),
                                            shape = RoundedCornerShape(50),
                                        )
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectLivePlatform(plat)
                                            showMorePanel = false
                                            scope.launch { pagerState.animateScrollToPage(1) }
                                        }
                                        .padding(horizontal = 13.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(dotColor),
                                    )
                                    Text(
                                        text = title,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (isSelectedPlat) FontWeight.Bold else FontWeight.Medium,
                                        color = Color(0xFFF0F0F5),
                                        maxLines = 1,
                                    )
                                }
                            }
                            if (rowPlats.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

                // 4. Section 3: 「音乐 · 阅读 · 效率」 (2x3 Circular Icon Grid)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "音乐 · 阅读 · 效率",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFB5B5C2),
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(drawerCardShape)
                            .background(drawerCardBg)
                            .border(0.75.dp, drawerCardBorder, drawerCardShape)
                            .padding(horizontal = 8.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        val utilityItems = listOf(
                            Triple(Icons.Rounded.MusicNote, "音乐主页") { showMorePanel = false; exitToMusicCleanly() },
                            Triple(Icons.Rounded.AutoAwesome, "歌单匹配") { showMorePanel = false; onOpenAiMatch() },
                            Triple(Icons.AutoMirrored.Outlined.Article, "帖子专栏") {
                                showMorePanel = false
                                if (articleColumnContent != null) {
                                    scope.launch { pagerState.animateScrollToPage(2) }
                                } else {
                                    onOpenArticleColumn()
                                }
                            },
                            Triple(Icons.AutoMirrored.Outlined.MenuBook, "小说") { showMorePanel = false; onOpenNovelRouteOne() },
                            Triple(Icons.Outlined.Explore, "Z-Library") { showMorePanel = false; onOpenZLibrary() },
                            Triple(Icons.Outlined.Timer, "常恒专注") { showMorePanel = false; onOpenChangheng() },
                        )
                        utilityItems.chunked(3).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                rowItems.forEach { (icon, label, action) ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                action()
                                            }
                                            .padding(vertical = 2.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF1C1B26))
                                                .border(0.6.dp, Color(0x1EFFFFFF), CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = label,
                                                tint = Color(0xFFEAEAF2),
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                        Text(
                                            text = label,
                                            fontSize = 10.5.sp,
                                            color = Color(0xFFB8B8C4),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. Section 4: 「扩展挂载」 (Komi Store + 知乎++ + 高性价比人生指南)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "扩展挂载",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFB5B5C2),
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(drawerCardShape)
                            .background(drawerCardBg)
                            .border(0.75.dp, drawerCardBorder, drawerCardShape)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        CompanionDrawerRow(
                            icon = Icons.Outlined.Explore,
                            badgeBg = Color(0xFF231B36),
                            title = "Komi Store",
                            subtitle = "GitHub 开源商店",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showMorePanel = false
                                onOpenKomiStore()
                            },
                        )
                        HorizontalDivider(color = Color(0x14FFFFFF), thickness = 0.6.dp)
                        CompanionDrawerRow(
                            icon = Icons.AutoMirrored.Outlined.Article,
                            badgeBg = Color(0xFF231B36),
                            title = "知乎++",
                            subtitle = "知乎纯净免费版",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showMorePanel = false
                                onOpenZhihuPlus()
                            },
                        )
                        HorizontalDivider(color = Color(0x14FFFFFF), thickness = 0.6.dp)
                        CompanionDrawerRow(
                            icon = Icons.AutoMirrored.Outlined.MenuBook,
                            badgeBg = Color(0xFF231B36),
                            title = "高性价比人生指南",
                            subtitle = "HowToLiveBetter",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showMorePanel = false
                                onOpenLifeGuide()
                            },
                        )
                    }
                }
            }
        }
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
        LivePlatform.BILIBILI -> Triple(Color(0xFF0E0E12), Color(0xFF171322), "热门分区 · 实时弹幕 · 关注开播同步")
        LivePlatform.DOUYIN -> Triple(Color(0xFF0E0E12), Color(0xFF171322), "原画蓝光 · 热门分区 · 支持账号登录")
        LivePlatform.HUYA -> Triple(Color(0xFF0E0E12), Color(0xFF171322), "蓝光高清 · 多线路秒开 · 电竞热门")
        LivePlatform.DOUYU -> Triple(Color(0xFF0E0E12), Color(0xFF171322), "原画 2K60 · 全分区直播 · 多 CDN")
        LivePlatform.ACFUN -> Triple(Color(0xFF0E0E12), Color(0xFF171322), "虚拟偶像 · 蓝光 8M · 免登录畅看")
        LivePlatform.YOUTUBE -> Triple(Color(0xFF0E0E12), Color(0xFF171322), "全球直播 · 官方播放器 · 同步账号登录")
        LivePlatform.TWITCH -> Triple(Color(0xFF0E0E12), Color(0xFF171322), "国际直播 · 官方嵌入 · 实时聊天室")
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
            .border(1.dp, Color(0x38A855F7), shape)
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
                            .background(Color(0xFFA855F7)),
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
                        .background(if (isLoggedIn) Color(0x478B5CF6) else Color(0xFF8B5CF6))
                        .border(
                            width = 0.8.dp,
                            color = if (isLoggedIn) Color(0x70C084FC) else Color(0x88FFFFFF),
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
            tint = if (highlighted) Color(0xFFA855F7) else Color(0xFFF0F0F4),
            modifier = Modifier.size(25.dp),
        )
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
            color = if (highlighted) Color(0xFFD8B4FE) else Color(0xFFC8C8D0),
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
            tint = Color(0xFFC084FC),
            modifier = Modifier.size(19.dp),
        )
    }
}

/**
 * Stitch Dark-Purple Real-Time Live Hero Preview Card:
 * - Full-bleed 16:9.5 live video viewport with bottom-right danmaku & mute toggles (no top-left avatar / no top-right LIVE badge)
 * - Sleek bottom dark bar with anchor avatar + name + title on the left, and color-coded platform nameplate pill on the right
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
    val (platformLabel, platformColor) = when (platform) {
        LivePlatform.BILIBILI -> "哔哩哔哩" to Color(0xFFEC4899)
        LivePlatform.HUYA -> "虎牙直播" to Color(0xFFFF9600)
        LivePlatform.DOUYU -> "斗鱼直播" to Color(0xFFFF5D23)
        LivePlatform.ACFUN -> "AcFun" to Color(0xFFFD4C5D)
        LivePlatform.YOUTUBE -> "YouTube" to Color(0xFFFF2D20)
        LivePlatform.TWITCH -> "Twitch" to Color(TWITCH_BRAND_COLOR_HEX)
        LivePlatform.DOUYIN -> "抖音直播" to Color(0xFFFE2C55)
    }
    val cardShape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .clip(cardShape)
            .background(Color(0xFF111116))
            .border(0.8.dp, Color(0x33A855F7), cardShape)
            .clickable(enabled = room != null) {
                room?.let(onOpenRoom)
            },
    ) {
        // Top 16:9.5 Real-Time Live Stream Viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9.5f)
                .background(Color(0xFF0A0A0E))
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
                                listOf(Color(0xFF161322), Color(0xFF0D0D12)),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${platformLabel}精彩直播加载中…",
                        fontSize = 13.sp,
                        color = Color(0xFF9C9CA8),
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

            // Subtle bottom-right legibility gradient for controls only
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000))),
                    ),
            )

            // Bottom-Right Floating Danmaku & Audio Mute Controls
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0x8A0B0B0F))
                        .border(
                            width = 0.7.dp,
                            color = if (danmakuEnabled) Color(0x99A855F7) else Color(0x33FFFFFF),
                            shape = CircleShape,
                        )
                        .clickable(onClick = onToggleDanmaku),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (danmakuEnabled) "弹" else "禁",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (danmakuEnabled) Color(0xFFD8B4FE) else Color(0xAAFFFFFF),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0x8A0B0B0F))
                        .border(0.7.dp, Color(0x33FFFFFF), CircleShape)
                        .clickable(onClick = onToggleMute),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isMuted) androidx.compose.material.icons.Icons.Rounded.VolumeOff else androidx.compose.material.icons.Icons.Rounded.VolumeUp,
                        contentDescription = if (isMuted) "开启声音" else "静音",
                        tint = if (isMuted) Color(0xDDFFFFFF) else Color(0xFFD8B4FE),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        // Bottom Sleek Black Bar: Left Anchor Avatar + Name + Title | Right Color-Coded Platform Nameplate Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0E0E13))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1D1D25))
                    .border(1.2.dp, Color(0xFFA855F7), CircleShape),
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
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = room?.anchorName?.ifBlank { platformLabel } ?: platformLabel,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFF5F5F7),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = room?.title?.ifBlank { "点击进入实时直播间" } ?: "左右滑动切换直播平台",
                    fontSize = 11.sp,
                    color = Color(0xFF9C9CA8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Color-coded Platform Nameplate Pill (replaces 「更多直播」)
            Box(
                modifier = Modifier
                    .pressableScale(0.95f)
                    .clip(RoundedCornerShape(50))
                    .background(platformColor.copy(alpha = 0.16f))
                    .border(0.9.dp, platformColor.copy(alpha = 0.72f), RoundedCornerShape(50))
                    .clickable(onClick = onPlatformBadgeClick)
                    .padding(horizontal = 11.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = platformLabel,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = platformColor,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
