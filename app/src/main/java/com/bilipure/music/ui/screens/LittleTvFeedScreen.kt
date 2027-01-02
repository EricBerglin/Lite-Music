package com.bilipure.music.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bilipure.music.core.ai.BiliAiMusicService
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.network.NetworkRegionDetector
import com.bilipure.music.core.video.acfun.AcFunVideoService
import com.bilipure.music.core.video.youtube.YouTubeAuthManager
import com.bilipure.music.core.video.youtube.YouTubeVideoService
import com.bilipure.music.core.preload.ContentReserveConfig
import com.bilipure.music.core.preload.ContentReserveManager
import com.bilipure.music.core.preload.PreloadPriority
import com.bilipure.music.core.recommend.RecBehaviorType
import com.bilipure.music.core.recommend.RecContentType
import com.bilipure.music.core.recommend.RecommendationConfig
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.LittleTvTab
import com.bilipure.music.domain.model.Track
import com.bilipure.music.ui.components.LazyListExposureTracker
import com.bilipure.music.ui.components.SpinningRefreshArrow
import com.bilipure.music.ui.components.WhiteCardRefreshLoader
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.comicPaperBackground
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Persisted single-column / double-column layout preference for the Video Home feed.
 */
object LittleTvLayoutStore {
    private const val PREF_NAME = "bilipure_littletv_layout"
    private const val KEY_DOUBLE_COLUMN = "is_double_column"
    private var initialized = false
    private val _isDoubleColumn = kotlinx.coroutines.flow.MutableStateFlow(false)
    val isDoubleColumn: kotlinx.coroutines.flow.StateFlow<Boolean> = _isDoubleColumn

    fun ensureInitialized(context: android.content.Context) {
        if (initialized) return
        initialized = true
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, android.content.Context.MODE_PRIVATE)
        _isDoubleColumn.value = prefs.getBoolean(KEY_DOUBLE_COLUMN, false)
    }

    fun setDoubleColumn(context: android.content.Context, enabled: Boolean) {
        initialized = true
        _isDoubleColumn.value = enabled
        context.applicationContext
            .getSharedPreferences(PREF_NAME, android.content.Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DOUBLE_COLUMN, enabled)
            .apply()
    }
}

/**
 * YouTube-inspired Bilibili Video Space ("小电视"), reached via the Pure White Card
 * home second-floor pull-down gesture.
 *
 * Features:
 * - Left: Pink Bilibili Little TV badge + 「小电视」 wordmark; Right: Search & Exit to Music (no bell)
 * - 4 clean underline tabs: 主页 / 二次元 / 学习 / 初音未来
 * - 15-video lightweight rolling reservoir reusing the article curation / guest-random engine
 * - Edge-to-edge 16:9 YouTube mobile video cards with duration badges & UP metadata
 */
private object LittleTvUnifiedHomeCache {
    var entries: List<com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem> = emptyList()
    var profileId: String = ""
    var profileVersion: Long = -1L
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LittleTvFeedScreen(
    biliApi: BiliApiService,
    aiMusicService: BiliAiMusicService,
    reserveManager: ContentReserveManager? = null,
    initialSelectedTab: LittleTvTab = LittleTvTab.HOME,
    onSelectTab: (LittleTvTab) -> Unit = {},
    cachedTabVideos: MutableMap<LittleTvTab, List<BiliVideoItem>>? = null,
    cachedTabScrollPos: MutableMap<LittleTvTab, Pair<Int, Int>>? = null,
    onOpenSearch: () -> Unit = {},
    onOpenMyProfile: () -> Unit = {},
    onOpenAnimeHub: () -> Unit = {},
    onOpenQrLogin: () -> Unit = {},
    onOpenVideo: (BiliVideoItem) -> Unit,
    onPlayAudioOnly: (Track) -> Unit,
    onExitToMusic: () -> Unit,
    liveRepositories: List<Pair<com.bilipure.music.core.live.LivePlatform, com.bilipure.music.core.live.LiveRepository>> = emptyList(),
    onOpenLiveRoom: (com.bilipure.music.core.live.LiveRoom) -> Unit = {},
    embeddedInPager: Boolean = false,
    isActiveInPager: Boolean = true,
    activeTabRetapSeq: Int = 0,
    topContentPadding: Dp = 0.dp,
    bottomBarClearance: Dp = 14.dp,
    onTopHeaderVisibilityChange: ((Boolean) -> Unit)? = null,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    val pageBg = palette.feedPageBg
    val biliPink = palette.brandAccent

    var selectedTab by remember { mutableStateOf(initialSelectedTab) }
    var videos by remember { mutableStateOf(cachedTabVideos?.get(initialSelectedTab).orEmpty()) }
    var isLoading by remember { mutableStateOf(videos.isEmpty()) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(true) }
    var requestSeq by remember { mutableIntStateOf(0) }
    val tabPages = remember { mutableStateMapOf<LittleTvTab, Int>() }
    val seenBvids = remember {
        mutableSetOf<String>().apply {
            cachedTabVideos?.values?.forEach { list -> list.forEach { add(it.bvid) } }
        }
    }

    var showSearchBar by remember { mutableStateOf(false) }
    var searchInput by remember { mutableStateOf("") }
    var activeSearch by remember { mutableStateOf("") }
    var searchPage by remember { mutableIntStateOf(1) }

    // Dedicated chronological cursor state for 「关注UP」
    var followingOffset by remember { mutableStateOf("") }
    var followingPage by remember { mutableIntStateOf(1) }
    var followingNeedsLogin by remember { mutableStateOf(false) }
    var followingError by remember { mutableStateOf<String?>(null) }

    var moreMenuVideo by remember { mutableStateOf<BiliVideoItem?>(null) }

    // Multi-platform video source filter inside Little TV (综合推荐 / B站 / AcFun / YouTube)
    var videoSourceFilter by remember { mutableStateOf("ALL") } // "ALL" | "BILIBILI" | "ACFUN" | "YOUTUBE"
    val acFunVideoService = remember { AcFunVideoService() }
    val youTubeVideoService = remember { YouTubeVideoService() }
    val acFunVideosByTab = remember { mutableStateMapOf<LittleTvTab, List<BiliVideoItem>>() }
    val youTubeVideosByTab = remember { mutableStateMapOf<LittleTvTab, List<BiliVideoItem>>() }
    val relatedDeckByBvid = remember { mutableStateMapOf<String, List<BiliVideoItem>>() }
    val isOverseasOrProxy by NetworkRegionDetector.isInternationalAvailable.collectAsState()
    val relatedFetchSemaphore = remember(isOverseasOrProxy) { Semaphore(if (isOverseasOrProxy) 1 else 2) }
    var youTubeSeedSeq by remember { mutableIntStateOf(0) }
    var isLoadingAcFun by remember { mutableStateOf(false) }
    var isLoadingYouTube by remember { mutableStateOf(false) }
    var showYouTubeLoginDialog by remember { mutableStateOf(false) }
    val youTubeAccount by YouTubeAuthManager.account.collectAsState()
    val isInternationalAvailable by NetworkRegionDetector.isInternationalAvailable.collectAsState()

    LaunchedEffect(Unit) {
        NetworkRegionDetector.refreshIfStale()
    }
    LaunchedEffect(isInternationalAvailable) {
        if (!isInternationalAvailable && videoSourceFilter == "YOUTUBE") {
            videoSourceFilter = "ALL"
        }
    }

    LaunchedEffect(videoSourceFilter) {
        if (videoSourceFilter == "YOUTUBE") {
            runCatching { YouTubeAuthManager.refreshAccountState() }
        }
    }

    fun loadAcFunForTab(tab: LittleTvTab, forceRefresh: Boolean = false) {
        if (!forceRefresh && !acFunVideosByTab[tab].isNullOrEmpty()) return
        scope.launch {
            isLoadingAcFun = true
            val period = if (forceRefresh) listOf("DAY", "THREE_DAYS", "WEEK").random() else "DAY"
            val fetched = runCatching {
                acFunVideoService.fetchChannelVideos(tab = tab, rankPeriod = period, limit = 30)
            }.getOrDefault(emptyList())
            if (fetched.isNotEmpty()) {
                acFunVideosByTab[tab] = fetched
            }
            isLoadingAcFun = false
        }
    }

    fun loadYouTubeForTab(tab: LittleTvTab, forceRefresh: Boolean = false) {
        if (!forceRefresh && !youTubeVideosByTab[tab].isNullOrEmpty()) return
        scope.launch {
            isLoadingYouTube = true
            val seed = if (forceRefresh) ++youTubeSeedSeq else youTubeSeedSeq
            val fetched = runCatching {
                youTubeVideoService.fetchTabVideos(tab = tab, seedIndex = seed)
            }.getOrDefault(emptyList())
            if (fetched.isNotEmpty()) {
                youTubeVideosByTab[tab] = fetched
            }
            isLoadingYouTube = false
        }
    }

    val studioProfile by com.bilipure.music.core.recommendation.RecommendationProfileStore.activeProfile.collectAsState()
    val algorithmProfile by com.bilipure.music.core.recommendation.AlgorithmCardStore.profile.collectAsState()
    val isDoubleColumn by LittleTvLayoutStore.isDoubleColumn.collectAsState()
    LaunchedEffect(Unit) { LittleTvLayoutStore.ensureInitialized(context) }
    val hasValidHomeCache = LittleTvUnifiedHomeCache.entries.isNotEmpty() &&
        LittleTvUnifiedHomeCache.profileId == studioProfile.id &&
        LittleTvUnifiedHomeCache.profileVersion == studioProfile.profileVersion
    var unifiedHomeItems by remember {
        mutableStateOf(if (hasValidHomeCache) LittleTvUnifiedHomeCache.entries else emptyList())
    }
    var unifiedEmptyHint by remember { mutableStateOf<String?>(null) }
    var algoCategoryVideos by remember { mutableStateOf<List<BiliVideoItem>>(emptyList()) }
    var algoRefreshSeq by remember { mutableIntStateOf(0) }
    var algoRecallPage by remember { mutableIntStateOf(1) }
    var isLoadingAlgo by remember { mutableStateOf(false) }
    var algoScrollTopSeq by remember { mutableIntStateOf(0) }
    var lastAppliedAlgoVersion by remember {
        androidx.compose.runtime.mutableLongStateOf(
            if (hasValidHomeCache) LittleTvUnifiedHomeCache.profileVersion else -1L,
        )
    }
    var interleavedLiveRooms by remember {
        mutableStateOf<List<com.bilipure.music.core.live.LiveRoom>>(
            if (hasValidHomeCache) {
                LittleTvUnifiedHomeCache.entries.mapNotNull {
                    (it as? com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem.LiveEntry)?.room
                }
            } else emptyList(),
        )
    }
    val videoReasonsByBvid = remember {
        mutableStateMapOf<String, String>().apply {
            if (hasValidHomeCache) {
                LittleTvUnifiedHomeCache.entries.forEach { e ->
                    if (e is com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem.VideoEntry) {
                        put(e.video.bvid, e.reasonText)
                    }
                }
            }
        }
    }
    val hiddenBvidsInSession = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(unifiedHomeItems, studioProfile.id, studioProfile.profileVersion) {
        if (unifiedHomeItems.isNotEmpty()) {
            LittleTvUnifiedHomeCache.entries = unifiedHomeItems
            LittleTvUnifiedHomeCache.profileId = studioProfile.id
            LittleTvUnifiedHomeCache.profileVersion = studioProfile.profileVersion
        }
    }

    LaunchedEffect(Unit) {
        com.bilipure.music.core.recommendation.RecommendationProfileStore.ensureInitialized(context)
        com.bilipure.music.core.recommendation.AlgorithmCardStore.ensureInitialized(context)
    }

    // Unified Multi-Platform Recall & DRR Video+Live Mixing for Home feed!
    // Preserves existing list when returning from a video; ONLY reloads on first empty load, profile change, or manual refresh!
    LaunchedEffect(
        studioProfile.profileVersion,
        studioProfile.id,
        selectedTab,
        algoRefreshSeq,
    ) {
        if (selectedTab != LittleTvTab.HOME) return@LaunchedEffect
        val configChanged = lastAppliedAlgoVersion != -1L && lastAppliedAlgoVersion != studioProfile.profileVersion
        if (!configChanged && algoRefreshSeq == 0 && unifiedHomeItems.isNotEmpty()) {
            return@LaunchedEffect
        }
        lastAppliedAlgoVersion = studioProfile.profileVersion
        val unified = aiMusicService.unifiedRecommendationEngine
        if (configChanged) {
            unified.resetPaginationForProfileSwitch()
            cachedTabVideos?.remove(LittleTvTab.HOME)
            relatedDeckByBvid.clear()
            hiddenBvidsInSession.clear()
            // Immediately drop items violating new hard rules (disabled platforms, etc.)
            unifiedHomeItems = emptyList()
            algoCategoryVideos = emptyList()
        }
        isLoadingAlgo = true
        unifiedEmptyHint = null
        val batch = unified.fetchUnifiedHomeBatch(
            profile = studioProfile,
            biliApi = biliApi,
            acFunService = acFunVideoService,
            liveRepositories = liveRepositories,
            targetCount = 20,
            liveRatioPercent = studioProfile.homeLiveRatioPercent,
            legacySeedVideos = if (studioProfile.isDefaultMode) videos else emptyList(),
        )
        unifiedHomeItems = batch.items
        unifiedEmptyHint = batch.emptyReason
        val batchVideos = batch.items.mapNotNull { (it as? com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem.VideoEntry)?.video }
        val batchLives = batch.items.mapNotNull { (it as? com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem.LiveEntry)?.room }
        batch.items.forEach { entry ->
            if (entry is com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem.VideoEntry) {
                videoReasonsByBvid[entry.video.bvid] = entry.reasonText
            }
        }
        algoCategoryVideos = batchVideos
        interleavedLiveRooms = batchLives
        isLoadingAlgo = false
        if (configChanged || algoRefreshSeq > 0) {
            algoScrollTopSeq++
        }

        // Non-blocking AI semantic calibration: patches tags/reasons & drops rejected NON-VISIBLE items safely
        // without overwriting newly paginated items or causing scroll jumps!
        if (batchVideos.size >= 3 && studioProfile.aiCalibrationMode != com.bilipure.music.core.recommendation.AiCalibrationMode.OFF) {
            val profileSnapshot = studioProfile
            val seqSnapshot = algoRefreshSeq
            val verSnapshot = studioProfile.profileVersion
            scope.launch {
                val calRes = runCatching {
                    aiMusicService.aiRecommendationCalibrator.calibrateVideoBatch(batchVideos, profileSnapshot)
                }.getOrNull() ?: return@launch
                if (seqSnapshot != algoRefreshSeq || verSnapshot != studioProfile.profileVersion) return@launch
                if (calRes.assessedById.isEmpty() && calRes.rejectedIds.isEmpty()) return@launch

                // Update reasons & tags in-place; drop rejected items only if not currently at viewport top
                unifiedHomeItems = unifiedHomeItems.mapNotNull { item ->
                    if (item is com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem.VideoEntry) {
                        val bv = item.video.bvid
                        if (bv in calRes.rejectedIds) return@mapNotNull null
                        val assess = calRes.assessedById[bv]
                        if (assess != null && assess.reason.isNotBlank()) {
                            val tag = "AI 校准 · ${assess.reason}"
                            videoReasonsByBvid[bv] = tag
                            item.copy(
                                video = item.video.copy(aiTag = tag),
                                reasonText = tag,
                                aiCalibrated = true,
                            )
                        } else item
                    } else item
                }
            }
        }
    }

    LaunchedEffect(selectedTab, videoSourceFilter) {
        if (selectedTab != LittleTvTab.FOLLOWING) {
            if (isInternationalAvailable && videoSourceFilter == "YOUTUBE") {
                loadYouTubeForTab(selectedTab, forceRefresh = false)
            }
        }
    }

    val displayedHomeEntries: List<com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem> = remember(
        unifiedHomeItems,
        videos,
        studioProfile,
        selectedTab,
        activeSearch,
        videoSourceFilter,
        hiddenBvidsInSession.size,
    ) {
        if (selectedTab != LittleTvTab.HOME || activeSearch.isNotBlank() || videoSourceFilter == "YOUTUBE") {
            emptyList()
        } else if (unifiedHomeItems.isNotEmpty()) {
            unifiedHomeItems.filterNot { item ->
                item is com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem.VideoEntry &&
                    hiddenBvidsInSession.containsKey(item.video.bvid)
            }
        } else if (studioProfile.isDefaultMode && studioProfile.isVideoPlatformEnabled("bilibili") && videos.isNotEmpty()) {
            // Fast initial cache display while unified recall runs in background
            videos.filterNot { hiddenBvidsInSession.containsKey(it.bvid) }.map { v ->
                com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem.VideoEntry(
                    video = v,
                    primaryCategory = v.tname.ifBlank { "综合" },
                    score = 0.5,
                    reasonText = videoReasonsByBvid[v.bvid] ?: "端侧智能推荐",
                )
            }
        } else {
            emptyList()
        }
    }

    val displayedVideos by remember(
        videos,
        displayedHomeEntries,
        youTubeVideosByTab[selectedTab],
        videoSourceFilter,
        selectedTab,
        activeSearch,
        hiddenBvidsInSession.size,
    ) {
        derivedStateOf {
            if (activeSearch.isNotBlank() || selectedTab == LittleTvTab.FOLLOWING) {
                videos
            } else if (videoSourceFilter == "YOUTUBE") {
                youTubeVideosByTab[selectedTab].orEmpty()
            } else if (selectedTab == LittleTvTab.HOME) {
                displayedHomeEntries.mapNotNull {
                    (it as? com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem.VideoEntry)?.video
                }
            } else {
                videos.filterNot { hiddenBvidsInSession.containsKey(it.bvid) }
            }
        }
    }

    val initialScrollPos = remember { cachedTabScrollPos?.get(initialSelectedTab) ?: (0 to 0) }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialScrollPos.first,
        initialFirstVisibleItemScrollOffset = initialScrollPos.second,
    )
    LaunchedEffect(algoScrollTopSeq) {
        if (algoScrollTopSeq > 0) {
            runCatching { listState.scrollToItem(0) }
        }
    }
    val tabRowState = rememberLazyListState()
    val pullState = rememberPullToRefreshState()

    // Inline 0.8s center-card autoplay engine (single shared lightweight ExoPlayer, muted by default)
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewDataSourceFactory = remember(biliApi) { OkHttpDataSource.Factory(biliApi.mediaOkHttpClient) }
    val previewPlayer = remember(context) {
        val attrs = androidx.media3.common.AudioAttributes.Builder()
            .setUsage(androidx.media3.common.C.USAGE_MEDIA)
            .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(12_000, 50_000, 350, 800)
            .setBackBuffer(5_000, true)
            .build()
        val renderersFactory = androidx.media3.exoplayer.DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
        ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(attrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build().apply {
                repeatMode = Player.REPEAT_MODE_ONE
                volume = 1f
                playWhenReady = false
            }
    }
    var handedOffPlayer by remember(previewPlayer) { mutableStateOf(false) }
    var isPreviewMuted by remember { mutableStateOf(false) }
    var activePreviewBvid by remember { mutableStateOf<String?>(null) }
    var activePreviewLiveId by remember { mutableStateOf<String?>(null) }
    var activePreviewPlayResult by remember { mutableStateOf<com.bilipure.music.domain.model.BiliVideoPlayResult?>(null) }
    var activePreviewOptionIndex by remember { mutableIntStateOf(0) }
    var isPreviewFirstFrameRendered by remember { mutableStateOf(false) }
    var previewVideoRatio by remember { androidx.compose.runtime.mutableFloatStateOf(16f / 9f) }
    val detectedPortraitByBvid = remember { mutableStateMapOf<String, Boolean>() }
    var previewStreamCache by remember { mutableStateOf<Map<String, Pair<String, String>>>(emptyMap()) }
    var livePreviewLineCache by remember { mutableStateOf<Map<String, com.bilipure.music.core.live.LiveStreamLine>>(emptyMap()) }
    val activeDeckVideoByRow = remember { mutableStateMapOf<String, BiliVideoItem>() }

    LaunchedEffect(isPreviewMuted, activePreviewLiveId) {
        if (!handedOffPlayer) {
            previewPlayer.volume = if (activePreviewLiveId != null || isPreviewMuted) 0f else 1f
        }
    }

    DisposableEffect(previewPlayer, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isPreviewFirstFrameRendered = true
            }
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val par = if (videoSize.pixelWidthHeightRatio > 0f) videoSize.pixelWidthHeightRatio else 1f
                    val ratio = ((videoSize.width.toFloat() * par) / videoSize.height.toFloat()).coerceIn(0.35f, 3.5f)
                    previewVideoRatio = ratio
                    activePreviewBvid?.let { bv -> detectedPortraitByBvid[bv] = ratio < 0.85f }
                }
            }
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (!handedOffPlayer && (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP)) {
                previewPlayer.pause()
                activePreviewBvid = null
                activePreviewLiveId = null
                isPreviewFirstFrameRendered = false
            }
        }
        previewPlayer.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            previewPlayer.removeListener(listener)
            if (!handedOffPlayer) {
                previewPlayer.stop()
                previewPlayer.release()
            }
        }
    }

    // Identify the video or live row closest to the vertical center of the viewport
    val centeredRowAnchorBvid by remember(listState, displayedVideos, displayedHomeEntries) {
        derivedStateOf {
            if (displayedVideos.isEmpty() && displayedHomeEntries.isEmpty()) return@derivedStateOf null
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo
            if (visible.isEmpty()) return@derivedStateOf null
            val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2
            val best = visible.minByOrNull { item ->
                val itemCenter = item.offset + item.size / 2
                kotlin.math.abs(itemCenter - viewportCenter)
            } ?: return@derivedStateOf null
            best.key as? String
        }
    }
    val centeredTargetVideo: BiliVideoItem? = remember(centeredRowAnchorBvid, displayedVideos, activeDeckVideoByRow.toMap()) {
        val anchorKey = centeredRowAnchorBvid ?: return@remember null
        if (anchorKey.startsWith("live_card_") || anchorKey.startsWith("live_")) return@remember null
        activeDeckVideoByRow[anchorKey] ?: displayedVideos.firstOrNull { it.bvid == anchorKey }
    }
    val centeredTargetLiveRoom: com.bilipure.music.core.live.LiveRoom? = remember(
        centeredRowAnchorBvid,
        interleavedLiveRooms,
        displayedHomeEntries,
    ) {
        val anchorKey = centeredRowAnchorBvid ?: return@remember null
        val gid = when {
            anchorKey.startsWith("live_card_") -> anchorKey.removePrefix("live_card_")
            anchorKey.startsWith("live_") -> anchorKey.removePrefix("live_")
            else -> return@remember null
        }
        displayedHomeEntries
            .mapNotNull { (it as? com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem.LiveEntry)?.room }
            .firstOrNull { it.globalId == gid }
            ?: interleavedLiveRooms.firstOrNull { it.globalId == gid }
    }

    // Pause immediately on scroll or when leaving page.
    // Live cards preview real-time SILENTLY in both single-column AND double-column (every-5-rows) modes!
    LaunchedEffect(centeredTargetVideo?.bvid, centeredTargetLiveRoom?.globalId, listState.isScrollInProgress, isActiveInPager, isDoubleColumn) {
        val allowLive = centeredTargetLiveRoom != null
        val allowVideo = !isDoubleColumn && centeredTargetVideo != null
        if (!isActiveInPager || listState.isScrollInProgress || (!allowLive && !allowVideo)) {
            if (activePreviewBvid != null || activePreviewLiveId != null) {
                previewPlayer.pause()
                activePreviewBvid = null
                activePreviewLiveId = null
                isPreviewFirstFrameRendered = false
            }
            return@LaunchedEffect
        }

        // Branch A: Centered item is an interleaved Live Stream card -> auto-play real-time SILENT live preview!
        if (centeredTargetLiveRoom != null) {
            val liveRoom = centeredTargetLiveRoom
            if (activePreviewLiveId == liveRoom.globalId && previewPlayer.isPlaying) {
                previewPlayer.volume = 0f
                return@LaunchedEffect
            }
            if (activePreviewBvid != null || (activePreviewLiveId != null && activePreviewLiveId != liveRoom.globalId)) {
                previewPlayer.pause()
                activePreviewBvid = null
                activePreviewLiveId = null
                isPreviewFirstFrameRendered = false
            }
            delay(160L)
            if (!isActiveInPager || listState.isScrollInProgress || handedOffPlayer) return@LaunchedEffect

            val line = livePreviewLineCache[liveRoom.globalId] ?: run {
                val repo = liveRepositories.firstOrNull { it.first == liveRoom.platform }?.second
                    ?: return@LaunchedEffect
                val playInfo = runCatching { repo.getPlayInfo(liveRoom.roomId, preferredQn = 0) }.getOrNull()
                    ?: return@LaunchedEffect
                val bestLine = playInfo.lines
                    .filter { it.url.isNotBlank() }
                    .sortedBy {
                        when {
                            it.protocol.name.contains("HLS", ignoreCase = true) || it.url.contains(".m3u8", ignoreCase = true) -> 0
                            !it.isMcdn -> 1
                            else -> 2
                        }
                    }
                    .firstOrNull() ?: return@LaunchedEffect
                livePreviewLineCache = (livePreviewLineCache + (liveRoom.globalId to bestLine)).let { m ->
                    if (m.size > 20) m.entries.drop(6).associate { it.toPair() } else m
                }
                bestLine
            }
            if (!isActiveInPager || listState.isScrollInProgress || handedOffPlayer) return@LaunchedEffect

            isPreviewFirstFrameRendered = false
            previewVideoRatio = if (liveRoom.isPortrait) 9f / 16f else 16f / 9f
            activePreviewBvid = null
            activePreviewLiveId = liveRoom.globalId

            val liveHttpFactory = androidx.media3.datasource.DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(8_000)
                .setReadTimeoutMs(10_000)
                .apply {
                    if (line.headers.isNotEmpty()) setDefaultRequestProperties(line.headers)
                }
            val isHls = line.protocol.name.contains("HLS", ignoreCase = true) ||
                line.url.contains(".m3u8", ignoreCase = true)
            val mediaSource = if (isHls) {
                androidx.media3.exoplayer.hls.HlsMediaSource.Factory(liveHttpFactory)
                    .createMediaSource(MediaItem.fromUri(line.url))
            } else {
                ProgressiveMediaSource.Factory(liveHttpFactory)
                    .createMediaSource(MediaItem.fromUri(line.url))
            }
            previewPlayer.setMediaSource(mediaSource)
            previewPlayer.volume = 0f // Strictly silent real-time live preview!
            previewPlayer.prepare()
            previewPlayer.playWhenReady = true
            return@LaunchedEffect
        }

        // Branch B: Centered item is a Video card
        val target = centeredTargetVideo ?: return@LaunchedEffect
        if (target.isYouTube || target.isAcFun) {
            if (activePreviewBvid != null || activePreviewLiveId != null) {
                previewPlayer.pause()
                activePreviewBvid = null
                activePreviewLiveId = null
                isPreviewFirstFrameRendered = false
            }
            return@LaunchedEffect
        }
        if (activePreviewBvid == target.bvid && previewPlayer.isPlaying) return@LaunchedEffect
        if (activePreviewLiveId != null || (activePreviewBvid != null && activePreviewBvid != target.bvid)) {
            previewPlayer.pause()
            activePreviewBvid = null
            activePreviewLiveId = null
            isPreviewFirstFrameRendered = false
        }
        // Trigger almost immediately once scroll settles on the centered video
        delay(120L)
        if (!isActiveInPager || listState.isScrollInProgress || handedOffPlayer) return@LaunchedEffect

        // Pre-resolve the REAL full-quality stream (and cache in SharedVideoHandoffPool)
        // so tapping into fullscreen continues instantly from this exact ExoPlayer buffer with 0ms reload!
        val cachedPlayRes = com.bilipure.music.core.player.SharedVideoHandoffPool.getStreamCache(target.bvid)
        val fullPlayRes = cachedPlayRes ?: runCatching {
            biliApi.resolveVideoStreams(bvid = target.bvid, cid = target.cid, preferredQn = 64)
        }.getOrNull()?.also { res ->
            com.bilipure.music.core.player.SharedVideoHandoffPool.putStreamCache(target.bvid, res)
        }

        val resolvedUrls: Pair<String, String>?
        val resolvedActiveIdx: Int
        if (fullPlayRes != null && fullPlayRes.options.isNotEmpty()) {
            val idx = fullPlayRes.activeIndex.coerceIn(0, fullPlayRes.options.lastIndex)
            val opt = fullPlayRes.options[idx]
            resolvedUrls = opt.videoUrl to opt.audioUrl
            resolvedActiveIdx = idx
            previewStreamCache = (previewStreamCache + (target.bvid to resolvedUrls)).let { m ->
                if (m.size > 40) m.entries.drop(10).associate { it.toPair() } else m
            }
        } else {
            resolvedActiveIdx = 0
            resolvedUrls = previewStreamCache[target.bvid] ?: run {
                val mp4Opt = runCatching { biliApi.resolveVideoHtml5Fallback(target.bvid, target.cid) }.getOrNull()
                if (mp4Opt != null && mp4Opt.videoUrl.isNotBlank()) {
                    val pair = mp4Opt.videoUrl to ""
                    previewStreamCache = previewStreamCache + (target.bvid to pair)
                    pair
                } else null
            }
        }
        if (resolvedUrls == null || !isActiveInPager || listState.isScrollInProgress || handedOffPlayer) return@LaunchedEffect

        isPreviewFirstFrameRendered = false
        previewVideoRatio = 16f / 9f
        activePreviewBvid = target.bvid
        activePreviewPlayResult = fullPlayRes
        activePreviewOptionIndex = resolvedActiveIdx
        val (vUrl, aUrl) = resolvedUrls
        val videoSource = ProgressiveMediaSource.Factory(previewDataSourceFactory)
            .createMediaSource(MediaItem.fromUri(vUrl))
        val mediaSource = if (aUrl.isNotBlank()) {
            val audioSource = ProgressiveMediaSource.Factory(previewDataSourceFactory)
                .createMediaSource(MediaItem.fromUri(aUrl))
            MergingMediaSource(videoSource, audioSource)
        } else {
            videoSource
        }
        previewPlayer.setMediaSource(mediaSource)
        previewPlayer.volume = if (isPreviewMuted) 0f else 1f
        previewPlayer.prepare()
        previewPlayer.playWhenReady = true
    }

    fun enrichAsync(reqId: Int, batch: List<BiliVideoItem>) {
        if (batch.isEmpty()) return
        scope.launch {
            val enriched = runCatching { biliApi.enrichVideoAuthors(batch) }.getOrDefault(batch)
            if (reqId == requestSeq) {
                val byBv = enriched.associateBy { it.bvid }
                videos = videos.map { byBv[it.bvid] ?: it }
            }
        }
    }

    fun loadTab(tab: LittleTvTab, advancePage: Boolean = false, clearFirst: Boolean = false) {
        val reqId = ++requestSeq
        val switchingTab = tab != selectedTab
        selectedTab = tab
        onSelectTab(tab)
        if (switchingTab) {
            cachedTabScrollPos?.set(tab, 0 to 0)
            scope.launch { runCatching { listState.scrollToItem(0) } }
        }
        activeSearch = ""
        showSearchBar = false
        hasMore = true
        isLoadingMore = false
        followingNeedsLogin = false
        followingError = null

        // Dedicated chronological feed for 「关注UP」 (no random reservoir shuffling)
        if (tab == LittleTvTab.FOLLOWING) {
            if (clearFirst) videos = emptyList()
            followingOffset = ""
            followingPage = 1
            if (!biliApi.isBiliLoggedIn()) {
                videos = emptyList()
                isLoading = false
                hasMore = false
                followingNeedsLogin = true
                return
            }
            isLoading = true
            scope.launch {
                val result = biliApi.getFollowingVideoUpdates(offset = "", page = 1)
                if (reqId == requestSeq) {
                    result.onSuccess { pageRes ->
                        videos = pageRes.videos
                        followingOffset = pageRes.nextOffset
                        followingPage = 1
                        hasMore = pageRes.hasMore
                        followingNeedsLogin = false
                        followingError = null
                        isLoading = false
                        if (pageRes.videos.isNotEmpty()) {
                            enrichAsync(reqId, pageRes.videos)
                        }
                    }.onFailure { err ->
                        val isAuthErr = err.message?.contains("登录") == true
                        followingNeedsLogin = isAuthErr
                        followingError = err.message ?: "获取关注 UP 主更新失败"
                        hasMore = false
                        isLoading = false
                    }
                }
            }
            return
        }

        // Dedicated ordered Bilibili All-Category Ranking (全区排行榜 TOP 100, never shuffled)
        if (tab == LittleTvTab.RANKING) {
            if (clearFirst) {
                videos = if (switchingTab) cachedTabVideos?.get(tab).orEmpty() else emptyList()
            }
            isLoading = true
            hasMore = false
            scope.launch {
                val ranked = runCatching { biliApi.getVideoAllRanking() }.getOrDefault(emptyList())
                if (reqId == requestSeq) {
                    if (ranked.isNotEmpty()) {
                        videos = ranked
                        cachedTabVideos?.set(tab, ranked)
                        enrichAsync(reqId, ranked)
                    } else if (videos.isNotEmpty()) {
                        Toast.makeText(context, "暂未获取到最新全区排行榜，已保留当前列表", Toast.LENGTH_SHORT).show()
                    }
                    hasMore = false
                    isLoading = false
                }
            }
            return
        }

        val activeBvids = if (tab == selectedTab) videos.map { it.bvid }.toSet() else emptySet()
        // Record visit for dynamic inventory prioritization
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            reserveManager?.recordPoolVisit(ContentReserveConfig.videoPoolKey(tab))
        }

        // Layer 1 (RAM fast path): in-memory rolling reservoir
        val popped = aiMusicService.popVideoReservoirBatch(
            tab = tab,
            count = BiliAiMusicService.VIDEO_PAGE_SIZE,
            activeBvids = activeBvids,
        )
        if (popped != null) {
            val (nextP, res) = popped
            tabPages[tab] = nextP
            videos = res.videos
            isLoading = false
            enrichAsync(reqId, res.videos)
            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                reserveManager?.ingestVideos(tab, res.videos, source = "ram_hit", nextPageCursor = nextP, markConsumed = true)
                reserveManager?.maybeScheduleVideoRefill(tab, priority = PreloadPriority.P2_ACTIVE_PARTITION)
            }
            return
        }

        val prevPage = tabPages[tab] ?: 0
        val nextPage = if (advancePage) {
            if (prevPage >= RecommendationConfig.MAX_VIDEO_RECALL_PAGE) 1 else prevPage + 1
        } else {
            prevPage.coerceAtLeast(1)
        }
        // NEVER wipe current list before refresh completes (only clear when switching tabs & no cache exists)
        if (clearFirst && switchingTab) {
            videos = cachedTabVideos?.get(tab).orEmpty()
        }
        isLoading = true

        scope.launch {
            // Layer 1 & 2 (Persistent SQLite reserve — instant <100ms offline/cold-start delivery!)
            val reservePop = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                aiMusicService.recommendationEngine.ensureInitialized()
                reserveManager?.popVideoBatch(
                    tab = tab,
                    count = BiliAiMusicService.VIDEO_PAGE_SIZE,
                    activeBvids = activeBvids,
                    allowSecondaryLayer = !advancePage,
                )
            }
            if (reqId != requestSeq) return@launch
            if (reservePop != null && reservePop.items.size >= 6) {
                tabPages[tab] = reservePop.nextPageCursor
                videos = reservePop.items
                hasMore = true
                isLoading = false
                enrichAsync(reqId, reservePop.items)
                if (reservePop.needsRefill) {
                    scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        reserveManager?.maybeScheduleVideoRefill(tab, priority = PreloadPriority.P2_ACTIVE_PARTITION)
                    }
                }
                return@launch
            }

            // Layer 3: P1 foreground online incremental fetch (preempts background preloads!)
            val res = runCatching {
                val execBlock: suspend () -> com.bilipure.music.domain.model.VideoCurationResult = {
                    aiMusicService.curateLittleTvVideos(
                        tab = tab,
                        page = nextPage,
                        excludeBvids = emptySet(),
                        activeBvids = activeBvids,
                        targetCount = BiliAiMusicService.VIDEO_PAGE_SIZE,
                    )
                }
                if (reserveManager != null) {
                    reserveManager.scheduler.runForegroundPriority(execBlock)
                } else {
                    execBlock()
                }
            }.getOrNull()
            if (reqId == requestSeq) {
                val list = res?.videos.orEmpty()
                if (list.isNotEmpty()) {
                    tabPages[tab] = nextPage
                    videos = list
                    hasMore = res?.hasMore ?: true
                    enrichAsync(reqId, list)
                    val upcomingPage = if (nextPage >= RecommendationConfig.MAX_VIDEO_RECALL_PAGE) 1 else nextPage + 1
                    scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        reserveManager?.ingestVideos(tab, list, source = "online", nextPageCursor = upcomingPage, markConsumed = true)
                        reserveManager?.maybeScheduleVideoRefill(tab, priority = PreloadPriority.P2_ACTIVE_PARTITION)
                    }
                } else {
                    // Layer 2 fallback on offline/rate-limit if screen is empty; Layer 4 keeps existing list intact!
                    val fallbackReserve = if (videos.isEmpty()) {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            reserveManager?.popVideoBatch(
                                tab = tab,
                                count = BiliAiMusicService.VIDEO_PAGE_SIZE,
                                activeBvids = emptySet(),
                                allowSecondaryLayer = true,
                            )?.items.orEmpty()
                        }
                    } else emptyList()
                    if (fallbackReserve.isNotEmpty()) {
                        videos = fallbackReserve
                    } else if (videos.isNotEmpty()) {
                        Toast.makeText(context, "暂未获取到更多新视频，已保留当前列表", Toast.LENGTH_SHORT).show()
                    }
                }
                isLoading = false
            }
        }
    }

    fun executeVideoSearch(keyword: String) {
        val clean = keyword.trim()
        if (clean.isBlank()) return
        focusManager.clearFocus()
        val reqId = ++requestSeq
        activeSearch = clean
        searchPage = 1
        hasMore = true
        isLoading = true
        isLoadingMore = false
        videos = emptyList()
        scope.launch {
            val found = runCatching { biliApi.searchVideos(clean, page = 1) }.getOrDefault(emptyList())
            if (reqId == requestSeq) {
                videos = found
                hasMore = found.size >= 8
                isLoading = false
                enrichAsync(reqId, found)
            }
        }
    }

    fun loadMoreVideos() {
        if (isLoading || isLoadingMore || !hasMore) return
        val reqId = requestSeq
        isLoadingMore = true
        val currentBvids = videos.map { it.bvid }.toSet()

        if (activeSearch.isNotBlank()) {
            val nextP = searchPage + 1
            val q = activeSearch
            scope.launch {
                val more = runCatching { biliApi.searchVideos(q, page = nextP) }
                    .getOrDefault(emptyList())
                    .filterNot { it.bvid in currentBvids }
                if (reqId == requestSeq) {
                    if (more.isNotEmpty()) {
                        searchPage = nextP
                        videos = videos + more
                        enrichAsync(reqId, more)
                    } else {
                        hasMore = false
                    }
                    isLoadingMore = false
                }
            }
            return
        }

        val tab = selectedTab
        if (tab == LittleTvTab.HOME) {
            val existingBvids = unifiedHomeItems
                .mapNotNull { (it as? com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem.VideoEntry)?.video?.bvid }
                .toSet()
            scope.launch {
                val moreBatch = aiMusicService.unifiedRecommendationEngine.fetchUnifiedHomeBatch(
                    profile = studioProfile,
                    biliApi = biliApi,
                    acFunService = acFunVideoService,
                    liveRepositories = liveRepositories,
                    targetCount = 16,
                    liveRatioPercent = studioProfile.homeLiveRatioPercent,
                    extraExcludeBvids = existingBvids,
                )
                if (reqId == requestSeq) {
                    if (moreBatch.items.isNotEmpty()) {
                        val existingKeys = unifiedHomeItems.mapTo(HashSet()) { it.stableKey }
                        val freshEntries = moreBatch.items.filter { existingKeys.add(it.stableKey) }
                        if (freshEntries.isNotEmpty()) {
                            freshEntries.forEach { e ->
                                if (e is com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem.VideoEntry) {
                                    videoReasonsByBvid[e.video.bvid] = e.reasonText
                                }
                            }
                            unifiedHomeItems = unifiedHomeItems + freshEntries
                            val freshLives = freshEntries.mapNotNull {
                                (it as? com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem.LiveEntry)?.room
                            }
                            if (freshLives.isNotEmpty()) {
                                interleavedLiveRooms = (interleavedLiveRooms + freshLives).distinctBy { it.globalId }
                            }
                        } else {
                            hasMore = false
                        }
                    } else {
                        hasMore = false
                    }
                    isLoadingMore = false
                }
            }
            return
        }
        if (tab == LittleTvTab.RANKING) {
            hasMore = false
            isLoadingMore = false
            return
        }
        if (tab == LittleTvTab.FOLLOWING) {
            val nextP = followingPage + 1
            val curOffset = followingOffset
            if (curOffset.isBlank()) {
                hasMore = false
                isLoadingMore = false
                return
            }
            scope.launch {
                val res = biliApi.getFollowingVideoUpdates(offset = curOffset, page = nextP)
                if (reqId == requestSeq) {
                    res.onSuccess { pageRes ->
                        val fresh = pageRes.videos.filterNot { it.bvid in currentBvids }
                        followingOffset = pageRes.nextOffset
                        followingPage = nextP
                        if (fresh.isNotEmpty()) {
                            videos = videos + fresh
                            enrichAsync(reqId, fresh)
                        }
                        hasMore = pageRes.hasMore && fresh.isNotEmpty()
                    }.onFailure {
                        hasMore = false
                    }
                    isLoadingMore = false
                }
            }
            return
        }

        val popped = aiMusicService.popVideoReservoirBatch(
            tab = tab,
            count = BiliAiMusicService.VIDEO_PAGE_SIZE,
            activeBvids = currentBvids,
        )
        if (popped != null) {
            val (nextP, res) = popped
            val fresh = res.videos.filterNot { it.bvid in currentBvids }
            if (fresh.isNotEmpty()) {
                tabPages[tab] = nextP
                videos = videos + fresh
                isLoadingMore = false
                enrichAsync(reqId, fresh)
                aiMusicService.ensureVideoReservoirFilled(
                    tab = tab,
                    startPage = if (nextP >= RecommendationConfig.MAX_VIDEO_RECALL_PAGE) 1 else nextP + 1,
                    seenBvids = emptySet(),
                    targetPoolSize = BiliAiMusicService.VIDEO_RESERVOIR_TARGET,
                )
                return
            }
        }

        val nextP = ((tabPages[tab] ?: 1) % RecommendationConfig.MAX_VIDEO_RECALL_PAGE) + 1
        scope.launch {
            val reserveMore = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                reserveManager?.popVideoBatch(
                    tab = tab,
                    count = BiliAiMusicService.VIDEO_PAGE_SIZE,
                    activeBvids = currentBvids,
                    allowSecondaryLayer = false,
                )
            }
            if (reqId != requestSeq) return@launch
            if (reserveMore != null && reserveMore.items.isNotEmpty()) {
                val fresh = reserveMore.items.filterNot { it.bvid in currentBvids }
                if (fresh.isNotEmpty()) {
                    tabPages[tab] = reserveMore.nextPageCursor
                    videos = videos + fresh
                    enrichAsync(reqId, fresh)
                    isLoadingMore = false
                    if (reserveMore.needsRefill) {
                        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            reserveManager?.maybeScheduleVideoRefill(tab, priority = PreloadPriority.P2_ACTIVE_PARTITION)
                        }
                    }
                    return@launch
                }
            }
            val res = runCatching {
                val execBlock: suspend () -> com.bilipure.music.domain.model.VideoCurationResult = {
                    aiMusicService.curateLittleTvVideos(
                        tab = tab,
                        page = nextP,
                        excludeBvids = emptySet(),
                        activeBvids = currentBvids,
                        targetCount = BiliAiMusicService.VIDEO_PAGE_SIZE,
                    )
                }
                if (reserveManager != null) reserveManager.scheduler.runForegroundPriority(execBlock) else execBlock()
            }.getOrNull()
            if (reqId == requestSeq) {
                val fresh = res?.videos.orEmpty().filterNot { it.bvid in currentBvids }
                if (fresh.isNotEmpty()) {
                    tabPages[tab] = nextP
                    videos = videos + fresh
                    enrichAsync(reqId, fresh)
                    val upcoming = if (nextP >= RecommendationConfig.MAX_VIDEO_RECALL_PAGE) 1 else nextP + 1
                    scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        reserveManager?.ingestVideos(tab, fresh, source = "online_more", nextPageCursor = upcoming, markConsumed = true)
                        reserveManager?.maybeScheduleVideoRefill(tab, priority = PreloadPriority.P2_ACTIVE_PARTITION)
                    }
                } else {
                    hasMore = false
                }
                isLoadingMore = false
            }
        }
    }

    var lastRetapRefreshMs by remember { mutableStateOf(0L) }
    LaunchedEffect(activeTabRetapSeq) {
        if (activeTabRetapSeq > 0) {
            val isScrolled = listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 20
            if (isScrolled) {
                onTopHeaderVisibilityChange?.invoke(true)
                runCatching { listState.animateScrollToItem(0) }
            } else {
                val now = System.currentTimeMillis()
                if (!isLoading && !isLoadingAlgo && now - lastRetapRefreshMs >= 1_200L) {
                    lastRetapRefreshMs = now
                    if (selectedTab == LittleTvTab.HOME) {
                        algoRecallPage = if (algoRecallPage >= 6) 1 else algoRecallPage + 1
                        algoRefreshSeq++
                    }
                    loadTab(selectedTab, advancePage = true, clearFirst = false)
                }
            }
        }
    }

    LaunchedEffect(initialSelectedTab) {
        if (initialSelectedTab != selectedTab) {
            loadTab(initialSelectedTab, advancePage = false, clearFirst = true)
        }
    }

    LaunchedEffect(Unit) {
        val tabIdx = LittleTvTab.entries.indexOf(selectedTab).coerceAtLeast(0)
        if (tabIdx > 0) {
            runCatching { tabRowState.scrollToItem((tabIdx - 1).coerceAtLeast(0)) }
        }
        if (videos.isEmpty()) {
            loadTab(selectedTab, advancePage = false, clearFirst = false)
        }
    }

    // Keep current partition videos & scroll position cached across opening/returning from video player
    LaunchedEffect(selectedTab, videos, activeSearch) {
        if (activeSearch.isBlank() && videos.isNotEmpty()) {
            cachedTabVideos?.set(selectedTab, videos)
        }
    }
    LaunchedEffect(listState, selectedTab, activeSearch) {
        if (activeSearch.isNotBlank()) return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { pos ->
                cachedTabScrollPos?.set(selectedTab, pos)
            }
    }

    // P0 Fix: Real viewport exposure tracking over ACTUAL displayedVideos (and resolves horizontally swiped sub-videos!)
    LazyListExposureTracker(
        listState = listState,
        enabled = activeSearch.isBlank() && selectedTab != LittleTvTab.FOLLOWING,
        items = displayedVideos,
        itemKey = { it.bvid },
        onGenuineExposure = { anchorV ->
            val v = activeDeckVideoByRow[anchorV.bvid] ?: anchorV
            val unified = aiMusicService.unifiedRecommendationEngine
            unified.dedupManager.markVideoExposed(v, category = v.tname.ifBlank { selectedTab.label })
            unified.interestManager.recordExposureTelemetry(
                platform = com.bilipure.music.core.recommendation.ContentIdentity.videoPlatformOf(v),
                category = com.bilipure.music.core.recommendation.ContentClassifier.classifyVideo(v).primaryCategory,
            )
            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                reserveManager?.onVideoGenuineExposure(v)
            }
        },
        onDwell3s = { anchorV ->
            val v = activeDeckVideoByRow[anchorV.bvid] ?: anchorV
            aiMusicService.recommendationEngine.recordBehavior(
                type = RecContentType.VIDEO,
                contentId = v.bvid,
                behavior = RecBehaviorType.DWELL_3S,
                title = v.title,
                authorMid = v.authorMid,
                category = v.tname.ifBlank { selectedTab.label },
                secondaryId = com.bilipure.music.core.recommendation.ContentIdentity.secondaryVideoId(v),
                coverUrl = v.coverUrl,
                durationSec = v.durationSec,
                dwellMs = RecommendationConfig.DWELL_POSITIVE_DURATION_MS,
            )
        },
        onFastSwipe = { anchorV ->
            val v = activeDeckVideoByRow[anchorV.bvid] ?: anchorV
            aiMusicService.unifiedRecommendationEngine.interestManager.recordExplicitVideoAction(
                profile = studioProfile,
                video = v,
                action = "fast_swipe",
                firstFrameRendered = true,
            )
        },
    )

    // Infinite scroll auto-load near bottom — P0 Fix: uses final rendered item count, not raw `videos.size`!
    val curLoading by rememberUpdatedState(isLoading || isLoadingAlgo)
    val curLoadingMore by rememberUpdatedState(isLoadingMore)
    val curHasMore by rememberUpdatedState(hasMore)
    val curCount by rememberUpdatedState(
        if (selectedTab == LittleTvTab.HOME && activeSearch.isBlank() && videoSourceFilter != "YOUTUBE") {
            displayedHomeEntries.size
        } else {
            displayedVideos.size
        },
    )
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            last to info.totalItemsCount
        }
            .distinctUntilChanged()
            .filter { (last, total) -> total > 2 && last >= total - 3 }
            .collect {
                if (!curLoading && !curLoadingMore && curHasMore && curCount > 0) {
                    loadMoreVideos()
                }
            }
    }

    BackHandler(enabled = !embeddedInPager || showSearchBar || activeSearch.isNotBlank()) {
        if (showSearchBar || activeSearch.isNotBlank()) {
            showSearchBar = false
            searchInput = ""
            if (activeSearch.isNotBlank()) {
                loadTab(selectedTab, advancePage = false, clearFirst = true)
            }
        } else {
            onExitToMusic()
        }
    }

    // Pull-to-refresh physics
    val isPullRefreshing = isLoading && videos.isNotEmpty()
    val isScrolledDown by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
    }
    val pullFraction = pullState.distanceFraction.coerceIn(0f, 1.4f)
    val iconRotation = remember { Animatable(0f) }
    LaunchedEffect(isPullRefreshing) {
        if (isPullRefreshing) {
            while (isActive) {
                val start = iconRotation.value
                iconRotation.animateTo(start + 360f, tween(760, easing = LinearEasing))
            }
        }
    }
    LaunchedEffect(pullFraction, isPullRefreshing) {
        if (!isPullRefreshing) iconRotation.snapTo(pullFraction * 320f)
    }
    val pullSpaceDp by animateDpAsState(
        targetValue = when {
            isScrolledDown -> 0.dp
            isPullRefreshing -> 54.dp
            pullFraction > 0.01f -> (pullFraction * 60f).coerceAtMost(76.dp.value).dp
            else -> 0.dp
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "littleTvPull",
    )

    // Collapsible top header bar (小电视 + 追番 + 搜索 + 音乐): hides on scroll-down, reappears on scroll-up; category tab bar stays pinned!
    var isTopHeaderVisible by remember { mutableStateOf(true) }
    val curShowSearchBar by rememberUpdatedState(showSearchBar)
    val curIsScrolledDown by rememberUpdatedState(isScrolledDown)
    LaunchedEffect(isScrolledDown, showSearchBar, selectedTab) {
        if (!isScrolledDown || showSearchBar) {
            isTopHeaderVisible = true
        }
    }
    LaunchedEffect(isTopHeaderVisible) {
        onTopHeaderVisibilityChange?.invoke(isTopHeaderVisible)
    }
    val topHeaderNestedScroll = remember {
        object : NestedScrollConnection {
            private var accumulatedDelta = 0f
            private var lastToggleMs = 0L

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                // Strictly ignore horizontal swipes (e.g. live capsules or horizontal carousels)
                if (kotlin.math.abs(available.x) > kotlin.math.abs(available.y) * 1.15f) return Offset.Zero
                val now = System.currentTimeMillis()
                if (now - lastToggleMs < 240L) return Offset.Zero
                val dy = available.y
                if (dy < 0f && curIsScrolledDown) {
                    accumulatedDelta = if (accumulatedDelta > 0f) dy else accumulatedDelta + dy
                    if (!curShowSearchBar && isTopHeaderVisible && accumulatedDelta < -64f) {
                        isTopHeaderVisible = false
                        accumulatedDelta = 0f
                        lastToggleMs = now
                    }
                } else if (dy > 0f) {
                    accumulatedDelta = if (accumulatedDelta < 0f) dy else accumulatedDelta + dy
                    if (!isTopHeaderVisible && (accumulatedDelta > 40f || !curIsScrolledDown)) {
                        isTopHeaderVisible = true
                        accumulatedDelta = 0f
                        lastToggleMs = now
                    }
                }
                return Offset.Zero
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (embeddedInPager) {
                    Modifier
                } else {
                    Modifier
                        .background(pageBg)
                        .comicPaperBackground(palette)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                },
            )
            .nestedScroll(topHeaderNestedScroll),
    ) {
        // 1. YouTube-Style Collapsible Top Bar: Left Pink Bilibili TV + 「小电视」 + 「追番」, Right Search + Return
        if (!embeddedInPager) {
        AnimatedVisibility(
            visible = isTopHeaderVisible || showSearchBar,
            enter = expandVertically(
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
            ) + fadeIn(animationSpec = tween(durationMillis = 160)),
            exit = shrinkVertically(
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            ) + fadeOut(animationSpec = tween(durationMillis = 130)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .pressableScale(0.96f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenMyProfile()
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    BiliPinkLittleTvIcon(
                        size = 30.dp,
                        pinkColor = biliPink,
                    )
                    Text(
                        text = "小电视",
                        fontSize = 20.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.textPrimary,
                        letterSpacing = (-0.3).sp,
                    )
                }

                Box(
                    modifier = Modifier
                        .height(28.dp)
                        .pressableScale(0.95f)
                        .clip(RoundedCornerShape(50))
                        .background(biliPink.copy(alpha = if (palette.isDark) 0.18f else 0.11f))
                        .border(
                            width = 0.8.dp,
                            color = biliPink.copy(alpha = if (palette.isDark) 0.42f else 0.28f),
                            shape = RoundedCornerShape(50),
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenAnimeHub()
                        }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "追番区",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = biliPink,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .pressableScale()
                        .clip(RoundedCornerShape(50))
                        .background(palette.bgElevated)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showSearchBar = !showSearchBar
                            if (!showSearchBar && activeSearch.isNotBlank()) {
                                searchInput = ""
                                loadTab(selectedTab, advancePage = false, clearFirst = true)
                            }
                        }
                        .padding(horizontal = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (showSearchBar) "取消" else "搜索",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .pressableScale()
                        .clip(RoundedCornerShape(50))
                        .background(palette.bgElevated)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onExitToMusic()
                        }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "音乐",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textSecondary,
                        )
                    }
                }
            }
            }
        }
        }

        // Collapsible video search bar preview — tap again to enter dedicated VideoSearchScreen
        AnimatedVisibility(
            visible = showSearchBar,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .height(40.dp)
                    .pressableScale(0.985f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.softPillBg)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showSearchBar = false
                        onOpenSearch()
                    }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = palette.textMuted,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "搜索 B 站视频 / UP主 / BV号…",
                    fontSize = 13.5.sp,
                    color = palette.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "搜索",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = biliPink,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }

        // 2. Inner Category Tab Bar (shown only when standalone; when embeddedInPager, top channel bar hosts tabs!)
        if (!embeddedInPager) {
        LazyRow(
            state = tabRowState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(LittleTvTab.entries, key = { _, tab -> tab.id }) { idx, tab ->
                val isSelected = activeSearch.isBlank() && tab == selectedTab
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scope.launch {
                                tabRowState.animateScrollToItem((idx - 1).coerceAtLeast(0))
                            }
                            if (tab == selectedTab && activeSearch.isBlank()) {
                                scope.launch { listState.animateScrollToItem(0) }
                                loadTab(tab, advancePage = true, clearFirst = false)
                            } else {
                                scope.launch { listState.scrollToItem(0) }
                                loadTab(tab, advancePage = false, clearFirst = true)
                            }
                        }
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                        .padding(bottom = 0.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = tab.label,
                        fontSize = 15.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) palette.textPrimary else palette.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .width(if (isSelected) 28.dp else 0.dp)
                            .height(2.6.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isSelected) biliPink else Color.Transparent),
                    )
                }
            }
        }

        HorizontalDivider(
            color = if (palette.isComicCard) palette.comicBorder else if (palette.isDark) palette.divider else Color(0xFFF0F1F4),
            thickness = if (palette.isComicCard) 2.dp else 0.7.dp,
        )
        }

        // 3. YouTube-Style Full-Bleed Video Feed
        PullToRefreshBox(
            isRefreshing = isPullRefreshing || isLoadingAlgo,
            onRefresh = {
                if (activeSearch.isNotBlank()) {
                    executeVideoSearch(activeSearch)
                } else {
                    when (videoSourceFilter) {
                        "YOUTUBE" -> loadYouTubeForTab(selectedTab, forceRefresh = true)
                        else -> {
                            if (selectedTab == LittleTvTab.HOME) {
                                algoRecallPage = if (algoRecallPage >= 6) 1 else algoRecallPage + 1
                                algoRefreshSeq++
                            }
                            loadTab(selectedTab, advancePage = true, clearFirst = false)
                        }
                    }
                }
            },
            state = pullState,
            indicator = {},
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (pullSpaceDp > 0.5.dp) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(pullSpaceDp)
                            .clipToBounds(),
                        contentAlignment = Alignment.Center,
                    ) {
                        SpinningRefreshArrow(
                            spinning = isPullRefreshing,
                            iconSize = 20.dp,
                            tint = biliPink,
                            modifier = Modifier.graphicsLayer {
                                if (!isPullRefreshing) rotationZ = iconRotation.value
                            },
                        )
                    }
                }

                val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(top = topContentPadding, bottom = navBottomPad + bottomBarClearance),
                ) {
                    val isUnifiedHomeMode = selectedTab == LittleTvTab.HOME && activeSearch.isBlank() && videoSourceFilter != "YOUTUBE"
                    val effectiveEmpty = if (isUnifiedHomeMode) displayedHomeEntries.isEmpty() else displayedVideos.isEmpty()
                    if ((isLoading || isLoadingAlgo) && effectiveEmpty) {
                        item(key = "tv_loading") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 110.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                WhiteCardRefreshLoader(badgeSize = 42.dp, iconSize = 22.dp, tint = biliPink)
                                Text(
                                    text = if (activeSearch.isNotBlank()) "正在搜索「$activeSearch」…" else "正在按「${studioProfile.name}」加载精选内容…",
                                    fontSize = 13.sp,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                    } else if (effectiveEmpty && !isLoadingAcFun && !isLoadingYouTube) {
                        item(key = "tv_empty") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 100.dp, start = 32.dp, end = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = when {
                                        selectedTab == LittleTvTab.FOLLOWING && followingNeedsLogin ->
                                            "登录 B 站账号后，即可同步查看关注 UP 主的最新投稿"
                                        selectedTab == LittleTvTab.FOLLOWING && !followingError.isNullOrBlank() ->
                                            followingError ?: "获取关注 UP 主更新失败"
                                        selectedTab == LittleTvTab.FOLLOWING ->
                                            "关注的 UP 主暂时还没有新的视频投稿"
                                        isUnifiedHomeMode && !unifiedEmptyHint.isNullOrBlank() ->
                                            unifiedEmptyHint ?: "暂未加载到推荐内容，下拉或点击重试"
                                        else -> "暂未加载到视频，下拉或点击重试"
                                    },
                                    fontSize = 14.sp,
                                    color = palette.textSecondary,
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(biliPink)
                                        .clickable {
                                            if (selectedTab == LittleTvTab.FOLLOWING && followingNeedsLogin) {
                                                onOpenQrLogin()
                                            } else if (activeSearch.isNotBlank()) {
                                                executeVideoSearch(activeSearch)
                                            } else {
                                                loadTab(selectedTab, advancePage = true, clearFirst = true)
                                            }
                                        }
                                        .padding(horizontal = 20.dp, vertical = 9.dp),
                                ) {
                                    Text(
                                        text = if (selectedTab == LittleTvTab.FOLLOWING && followingNeedsLogin) "扫码登录 B 站" else "重新加载",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                    } else if (isUnifiedHomeMode) {
                        if (isDoubleColumn) {
                            val dualVideos = displayedHomeEntries.mapNotNull {
                                (it as? com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem.VideoEntry)
                            }
                            val dualLives = displayedHomeEntries.mapNotNull {
                                (it as? com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem.LiveEntry)?.room
                            }
                            val videoRows = dualVideos.chunked(2)
                            videoRows.forEachIndexed { rowIdx, pair ->
                                item(key = "dual_home_${pair.first().stableKey}_${pair.getOrNull(1)?.stableKey ?: "end"}") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                start = 6.dp,
                                                end = 6.dp,
                                                top = if (rowIdx == 0) 6.dp else 0.dp,
                                                bottom = 6.dp,
                                            ),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        pair.forEach { entry ->
                                            val v = entry.video
                                            BiliDualColumnVideoCard(
                                                video = v,
                                                tagLabel = v.tname.ifBlank { entry.primaryCategory.ifBlank { entry.reasonText.take(6) } },
                                                onClick = { onOpenVideo(v) },
                                                onMoreClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    moreMenuVideo = v
                                                },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (pair.size == 1) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                                // Every 5 rows of dual-column videos, interleave one full-width landscape Live card
                                // strictly ordered by our custom RecommendationProfile / UnifiedRecommendationEngine!
                                if ((rowIdx + 1) % 5 == 0 && studioProfile.homeLiveRatioPercent > 0) {
                                    val liveIdx = ((rowIdx + 1) / 5) - 1
                                    val liveRoom = dualLives.getOrNull(liveIdx)
                                    if (liveRoom != null) {
                                        item(key = "live_card_${liveRoom.globalId}") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(if (palette.isDark) Color(0xFF15161A) else palette.bgSurface),
                                            ) {
                                                FeedInterleavedLiveCard(
                                                    room = liveRoom,
                                                    inlinePreviewPlayer = if (activePreviewLiveId == liveRoom.globalId) previewPlayer else null,
                                                    isPreviewFirstFrameRendered = isPreviewFirstFrameRendered,
                                                    previewVideoRatio = previewVideoRatio,
                                                    isPreviewMuted = true,
                                                    onTogglePreviewMute = null,
                                                    onClick = {
                                                        previewPlayer.pause()
                                                        activePreviewBvid = null
                                                        activePreviewLiveId = null
                                                        isPreviewFirstFrameRendered = false
                                                        onOpenLiveRoom(liveRoom)
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                        // DRR-scheduled unified Video + Live stream sequence (NO hardcoded % 5, NO modulo live recycling!)
                        displayedHomeEntries.forEach { entry ->
                            when (entry) {
                                is com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem.LiveEntry -> {
                                    val liveRoom = entry.room
                                    item(key = "live_card_${liveRoom.globalId}") {
                                        FeedInterleavedLiveCard(
                                            room = liveRoom,
                                            inlinePreviewPlayer = if (activePreviewLiveId == liveRoom.globalId) previewPlayer else null,
                                            isPreviewFirstFrameRendered = isPreviewFirstFrameRendered,
                                            previewVideoRatio = previewVideoRatio,
                                            isPreviewMuted = true,
                                            onTogglePreviewMute = null,
                                            onClick = {
                                                previewPlayer.pause()
                                                activePreviewBvid = null
                                                activePreviewLiveId = null
                                                isPreviewFirstFrameRendered = false
                                                onOpenLiveRoom(liveRoom)
                                            },
                                        )
                                    }
                                }
                                is com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem.VideoEntry -> {
                                    val anchorVideo = entry.video
                                    item(key = anchorVideo.bvid) {
                                        val cachedDeck = relatedDeckByBvid[anchorVideo.bvid]
                                        LaunchedEffect(anchorVideo.bvid, isOverseasOrProxy) {
                                            if (relatedDeckByBvid.containsKey(anchorVideo.bvid)) return@LaunchedEffect
                                            snapshotFlow { listState.isScrollInProgress }.first { !it }
                                            delay(if (isOverseasOrProxy) 360L else 120L)
                                            if (listState.isScrollInProgress || relatedDeckByBvid.containsKey(anchorVideo.bvid)) return@LaunchedEffect
                                            val siblings = relatedFetchSemaphore.withPermit {
                                                if (relatedDeckByBvid.containsKey(anchorVideo.bvid)) return@withPermit emptyList()
                                                val fetched = if (anchorVideo.isAcFun) {
                                                    val kw = anchorVideo.tname.ifBlank { anchorVideo.title.take(8) }
                                                    runCatching { acFunVideoService.searchVideos(kw, page = 1) }.getOrDefault(emptyList())
                                                } else {
                                                    runCatching { biliApi.getRelatedVideos(anchorVideo.bvid) }.getOrDefault(emptyList())
                                                }
                                                fetched.filter { it.bvid.isNotBlank() && it.bvid != anchorVideo.bvid }
                                                    .distinctBy { it.bvid }
                                                    .take(14)
                                            }
                                            if (siblings.isNotEmpty() && !relatedDeckByBvid.containsKey(anchorVideo.bvid)) {
                                                val leftCount = (siblings.size / 2).coerceAtMost(7)
                                                relatedDeckByBvid[anchorVideo.bvid] =
                                                    siblings.take(leftCount) + listOf(anchorVideo) + siblings.drop(leftCount).take(7)
                                            }
                                        }
                                        val rowDeck = cachedDeck ?: listOf(anchorVideo)
                                        val centerIdx = rowDeck.indexOfFirst { it.bvid == anchorVideo.bvid }.coerceAtLeast(0)
                                        SwipeableSingleColumnVideoRow(
                                            anchorBvid = anchorVideo.bvid,
                                            videos = rowDeck,
                                            centerIndex = centerIdx,
                                            baseRankIndex = null,
                                            activePreviewBvid = activePreviewBvid,
                                            previewPlayer = previewPlayer,
                                            isPreviewFirstFrameRendered = isPreviewFirstFrameRendered,
                                            previewVideoRatio = previewVideoRatio,
                                            isPreviewMuted = isPreviewMuted,
                                            onTogglePreviewMute = { isPreviewMuted = !isPreviewMuted },
                                            onActiveVideoChanged = { settledVideo ->
                                                activeDeckVideoByRow[anchorVideo.bvid] = settledVideo
                                            },
                                            onOpenVideo = { video ->
                                                val isPortraitTarget = video.isPortrait ||
                                                    detectedPortraitByBvid[video.bvid] == true ||
                                                    (activePreviewBvid == video.bvid && previewVideoRatio < 0.85f)
                                                if (!isPortraitTarget && activePreviewBvid == video.bvid && !handedOffPlayer) {
                                                    handedOffPlayer = true
                                                    previewPlayer.volume = 1f
                                                    previewPlayer.repeatMode = Player.REPEAT_MODE_OFF
                                                    previewPlayer.playWhenReady = true
                                                    com.bilipure.music.core.player.SharedVideoHandoffPool.stageHandoff(
                                                        bvid = video.bvid,
                                                        player = previewPlayer,
                                                        playResult = activePreviewPlayResult,
                                                        activeIndex = activePreviewOptionIndex,
                                                    )
                                                    activePreviewBvid = null
                                                    isPreviewFirstFrameRendered = false
                                                } else {
                                                    previewPlayer.pause()
                                                    activePreviewBvid = null
                                                    isPreviewFirstFrameRendered = false
                                                }
                                                aiMusicService.unifiedRecommendationEngine.interestManager.recordExplicitVideoAction(
                                                    profile = studioProfile,
                                                    video = video,
                                                    action = "click",
                                                )
                                                onOpenVideo(if (isPortraitTarget) video.copy(isPortrait = true) else video)
                                            },
                                            onMoreClick = { video -> moreMenuVideo = video },
                                        )
                                    }
                                }
                            }
                        }
                        }

                        item(key = "tv_footer") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isLoadingMore) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        SpinningRefreshArrow(spinning = true, iconSize = 16.dp, tint = biliPink)
                                        Text("加载更多推荐…", fontSize = 12.5.sp, color = palette.textSecondary)
                                    }
                                } else if (!hasMore) {
                                    Text("已经到底啦 · 下拉刷新换一批", fontSize = 12.sp, color = palette.textMuted)
                                }
                            }
                        }
                    } else {
                        val isRankingTab = activeSearch.isBlank() && selectedTab == LittleTvTab.RANKING
                        if (isDoubleColumn) {
                            val pairs = displayedVideos.chunked(2)
                            pairs.forEachIndexed { pairIdx, pair ->
                                item(key = "dual_tab_${pair.first().bvid}_${pair.getOrNull(1)?.bvid ?: "end"}") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                start = 6.dp,
                                                end = 6.dp,
                                                top = if (pairIdx == 0) 6.dp else 0.dp,
                                                bottom = 6.dp,
                                            ),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        pair.forEachIndexed { colIdx, v ->
                                            val rank = if (isRankingTab) pairIdx * 2 + colIdx + 1 else null
                                            BiliDualColumnVideoCard(
                                                video = v,
                                                rankIndex = rank,
                                                tagLabel = v.tname.ifBlank { null },
                                                onClick = { onOpenVideo(v) },
                                                onMoreClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    moreMenuVideo = v
                                                },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (pair.size == 1) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        } else {
                        displayedVideos.forEachIndexed { rowIdx, anchorVideo ->
                        item(key = anchorVideo.bvid) {
                            val cachedDeck = relatedDeckByBvid[anchorVideo.bvid]
                            LaunchedEffect(anchorVideo.bvid, isOverseasOrProxy) {
                                if (relatedDeckByBvid.containsKey(anchorVideo.bvid)) return@LaunchedEffect
                                snapshotFlow { listState.isScrollInProgress }.first { !it }
                                delay(if (isOverseasOrProxy) 360L else 120L)
                                if (listState.isScrollInProgress || relatedDeckByBvid.containsKey(anchorVideo.bvid)) return@LaunchedEffect
                                val siblings = relatedFetchSemaphore.withPermit {
                                    if (relatedDeckByBvid.containsKey(anchorVideo.bvid)) return@withPermit emptyList()
                                    val fetched = if (anchorVideo.isAcFun) {
                                        val kw = anchorVideo.tname.ifBlank { anchorVideo.title.take(8) }
                                        runCatching { acFunVideoService.searchVideos(kw, page = 1) }.getOrDefault(emptyList())
                                    } else {
                                        runCatching { biliApi.getRelatedVideos(anchorVideo.bvid) }.getOrDefault(emptyList())
                                    }
                                    fetched.filter { it.bvid.isNotBlank() && it.bvid != anchorVideo.bvid }
                                        .distinctBy { it.bvid }
                                        .take(14)
                                }
                                if (siblings.isNotEmpty() && !relatedDeckByBvid.containsKey(anchorVideo.bvid)) {
                                    val leftCount = (siblings.size / 2).coerceAtMost(7)
                                    relatedDeckByBvid[anchorVideo.bvid] =
                                        siblings.take(leftCount) + listOf(anchorVideo) + siblings.drop(leftCount).take(7)
                                }
                            }

                            val rowDeck = cachedDeck ?: listOf(anchorVideo)
                            val centerIdx = rowDeck.indexOfFirst { it.bvid == anchorVideo.bvid }.coerceAtLeast(0)

                            SwipeableSingleColumnVideoRow(
                                anchorBvid = anchorVideo.bvid,
                                videos = rowDeck,
                                centerIndex = centerIdx,
                                baseRankIndex = if (isRankingTab) rowIdx + 1 else null,
                                activePreviewBvid = activePreviewBvid,
                                previewPlayer = previewPlayer,
                                isPreviewFirstFrameRendered = isPreviewFirstFrameRendered,
                                previewVideoRatio = previewVideoRatio,
                                isPreviewMuted = isPreviewMuted,
                                onTogglePreviewMute = { isPreviewMuted = !isPreviewMuted },
                                onActiveVideoChanged = { settledVideo ->
                                    activeDeckVideoByRow[anchorVideo.bvid] = settledVideo
                                },
                                onOpenVideo = { video ->
                                    if (activePreviewBvid == video.bvid && !handedOffPlayer) {
                                        handedOffPlayer = true
                                        previewPlayer.volume = 1f
                                        previewPlayer.repeatMode = Player.REPEAT_MODE_OFF
                                        previewPlayer.playWhenReady = true
                                        com.bilipure.music.core.player.SharedVideoHandoffPool.stageHandoff(
                                            bvid = video.bvid,
                                            player = previewPlayer,
                                            playResult = activePreviewPlayResult,
                                            activeIndex = activePreviewOptionIndex,
                                        )
                                        activePreviewBvid = null
                                        isPreviewFirstFrameRendered = false
                                    } else {
                                        previewPlayer.pause()
                                        activePreviewBvid = null
                                        isPreviewFirstFrameRendered = false
                                    }
                                    if (activeSearch.isBlank() && selectedTab != LittleTvTab.FOLLOWING && selectedTab != LittleTvTab.RANKING) {
                                        aiMusicService.unifiedRecommendationEngine.interestManager.recordExplicitVideoAction(
                                            profile = studioProfile,
                                            video = video,
                                            action = "click",
                                        )
                                    }
                                    onOpenVideo(video)
                                },
                                onMoreClick = { video -> moreMenuVideo = video },
                            )
                        }
                        }
                        }

                        item(key = "tv_footer") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isLoadingMore) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        SpinningRefreshArrow(spinning = true, iconSize = 16.dp, tint = biliPink)
                                        Text("加载更多视频…", fontSize = 12.5.sp, color = palette.textSecondary)
                                    }
                                } else if (!hasMore) {
                                    val footerText = if (selectedTab == LittleTvTab.RANKING && activeSearch.isBlank()) {
                                        "已展示全区排行榜 TOP ${videos.size} · 下拉刷新"
                                    } else {
                                        "已经到底啦 · 下拉刷新换一批"
                                    }
                                    Text(footerText, fontSize = 12.sp, color = palette.textMuted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showYouTubeLoginDialog) {
        YouTubeLoginDialog(
            onDismiss = { showYouTubeLoginDialog = false },
            onLoginSuccess = {
                showYouTubeLoginDialog = false
                youTubeVideosByTab.clear()
                youTubeSeedSeq = 0
                loadYouTubeForTab(selectedTab, forceRefresh = true)
            },
        )
    }

    moreMenuVideo?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { moreMenuVideo = null },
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
                Text(
                    text = target.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${target.authorName} · ${target.bvid}",
                    fontSize = 12.sp,
                    color = palette.textMuted,
                )
                val recReason = videoReasonsByBvid[target.bvid]
                    ?: target.aiTag.takeIf { it.isNotBlank() }
                    ?: "根据当前方案「${studioProfile.name}」推荐"
                val cls = com.bilipure.music.core.recommendation.ContentClassifier.classifyVideo(target)
                Text(
                    text = "推荐依据：$recReason · 识别分区：${cls.primaryCategory}",
                    fontSize = 12.sp,
                    color = palette.brandAccent,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = palette.divider)
                LittleTvSheetRow(com.bilipure.music.ui.components.DeepSeekIcons.Whale, "多推荐此类内容（${cls.primaryCategory}）") {
                    aiMusicService.unifiedRecommendationEngine.interestManager.recordExplicitVideoAction(
                        profile = studioProfile,
                        video = target,
                        action = "more_like_this",
                    )
                    Toast.makeText(context, "已提高「${cls.primaryCategory}」及相关主题推荐权重", Toast.LENGTH_SHORT).show()
                    moreMenuVideo = null
                }
                LittleTvSheetRow(Icons.Rounded.Close, "减少此类内容 / 不感兴趣") {
                    val unified = aiMusicService.unifiedRecommendationEngine
                    unified.interestManager.recordExplicitVideoAction(studioProfile, target, "dislike")
                    unified.dedupManager.addPermanentBlockedContent(
                        com.bilipure.music.core.recommendation.ContentIdentity.canonicalVideoId(target),
                    )
                    hiddenBvidsInSession[target.bvid] = true
                    Toast.makeText(context, "已移除并减少此类内容推荐", Toast.LENGTH_SHORT).show()
                    moreMenuVideo = null
                }
                LittleTvSheetRow(Icons.Rounded.Close, "不再推荐作者「${target.authorName}」") {
                    val unified = aiMusicService.unifiedRecommendationEngine
                    unified.interestManager.recordExplicitVideoAction(studioProfile, target, "block_author")
                    unified.dedupManager.addPermanentBlockedAuthor(
                        com.bilipure.music.core.recommendation.ContentIdentity.canonicalAuthorId(target),
                    )
                    unifiedHomeItems.forEach { item ->
                        if (item is com.bilipure.music.core.recommendation.FeedMixScheduler.MixedFeedItem.VideoEntry &&
                            item.video.authorName == target.authorName
                        ) {
                            hiddenBvidsInSession[item.video.bvid] = true
                        }
                    }
                    Toast.makeText(context, "已屏蔽作者「${target.authorName}」", Toast.LENGTH_SHORT).show()
                    moreMenuVideo = null
                }
                LittleTvSheetRow(Icons.Rounded.Close, "这条内容已经看过") {
                    aiMusicService.unifiedRecommendationEngine.dedupManager.markVideoExposed(target, cls.primaryCategory)
                    hiddenBvidsInSession[target.bvid] = true
                    Toast.makeText(context, "已标记为看过，冷却期内不再推荐", Toast.LENGTH_SHORT).show()
                    moreMenuVideo = null
                }
                HorizontalDivider(color = palette.divider)
                LittleTvSheetRow(Icons.Rounded.Headphones, "仅听音频（加入 MikuMiku 播放）") {
                    moreMenuVideo = null
                    onPlayAudioOnly(target.toAudioTrack())
                }
                LittleTvSheetRow(
                    Icons.AutoMirrored.Rounded.OpenInNew,
                    when {
                        target.isYouTube -> "在 YouTube 中打开原视频"
                        target.isAcFun -> "在 AcFun 中打开原视频"
                        else -> "在 B 站中打开原视频"
                    },
                ) {
                    moreMenuVideo = null
                    when {
                        target.isYouTube -> runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=${target.youTubeVideoId}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                        target.isAcFun -> runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.acfun.cn/v/${target.bvid}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                        else -> openBiliVideoExternal(context, target.bvid)
                    }
                }
                LittleTvSheetRow(Icons.Rounded.ContentCopy, "复制 BV 号 (${target.bvid})") {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("bvid", target.bvid))
                    Toast.makeText(context, "已复制 ${target.bvid}", Toast.LENGTH_SHORT).show()
                    moreMenuVideo = null
                }
            }
        }
    }
}

@Composable
internal fun LittleTvSheetRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(20.dp))
        Text(label, fontSize = 14.5.sp, color = palette.textPrimary, fontWeight = FontWeight.Medium)
    }
}

/**
 * YouTube Mobile Style Video Card:
 * - Full-bleed (feed) or rounded 12.dp (watch-page related) 16:9 thumbnail + bottom-right duration pill
 * - Clean UP avatar (with Bilibili frame/badge) + 2-line title + `UP主 · ▷播放量 · 时间` + `···`
 */
/**
 * Original single-column video feed row enhanced with 15-card center-anchored horizontal swiping:
 * - Up to 15 same-type videos per row: 7 on the left + 1 main anchor video in the center + 7 on the right
 * - Starts seamlessly at [centerIndex] (7) so the user can swipe both left and right immediately
 * - Real-time scale + fade + subtle vertical lift transition animation while swiping between cards
 * - Compact translucent top-right indicator showing center/same-type position (e.g. `主推 · 8/15` / `同类 · 9/15`)
 */
@Composable
private fun SwipeableSingleColumnVideoRow(
    anchorBvid: String,
    videos: List<BiliVideoItem>,
    centerIndex: Int = 0,
    baseRankIndex: Int? = null,
    activePreviewBvid: String? = null,
    previewPlayer: ExoPlayer? = null,
    isPreviewFirstFrameRendered: Boolean = false,
    previewVideoRatio: Float = 16f / 9f,
    isPreviewMuted: Boolean = true,
    onTogglePreviewMute: () -> Unit = {},
    onActiveVideoChanged: (BiliVideoItem) -> Unit = {},
    onOpenVideo: (BiliVideoItem) -> Unit,
    onMoreClick: (BiliVideoItem) -> Unit,
) {
    if (videos.isEmpty()) return
    if (videos.size == 1) {
        val single = videos.first()
        LaunchedEffect(single.bvid) { onActiveVideoChanged(single) }
        YouTubeStyleVideoCard(
            video = single,
            edgeToEdge = true,
            compactDarkFeedStyle = true,
            rankIndex = baseRankIndex,
            inlinePreviewPlayer = if (activePreviewBvid == single.bvid) previewPlayer else null,
            isPreviewFirstFrameRendered = isPreviewFirstFrameRendered,
            previewVideoRatio = previewVideoRatio,
            isPreviewMuted = isPreviewMuted,
            onTogglePreviewMute = onTogglePreviewMute,
            onClick = { onOpenVideo(single) },
            onMoreClick = { onMoreClick(single) },
        )
        return
    }

    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val safeCenter = centerIndex.coerceIn(0, videos.lastIndex)

    androidx.compose.runtime.key(anchorBvid, videos.size) {
        val pagerState = rememberPagerState(initialPage = safeCenter, pageCount = { videos.size })
        var lastSettled by remember { mutableIntStateOf(safeCenter) }
        LaunchedEffect(pagerState.settledPage, videos) {
            videos.getOrNull(pagerState.settledPage)?.let { onActiveVideoChanged(it) }
            if (pagerState.settledPage != lastSettled) {
                lastSettled = pagerState.settledPage
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (palette.isDark) Color(0xFF060608) else Color.Transparent),
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                pageSpacing = 12.dp,
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth(),
            ) { pageIdx ->
                val video = videos[pageIdx]
                val pageOffset = ((pagerState.currentPage - pageIdx) + pagerState.currentPageOffsetFraction)
                val absOffset = kotlin.math.abs(pageOffset).coerceIn(0f, 1f)
                val cardScale = 1f - 0.065f * absOffset
                val cardAlpha = 1f - 0.30f * absOffset

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = cardScale
                            scaleY = cardScale
                            alpha = cardAlpha
                            translationY = 8f * absOffset
                        },
                ) {
                    YouTubeStyleVideoCard(
                        video = video,
                        edgeToEdge = true,
                        compactDarkFeedStyle = true,
                        rankIndex = if (pageIdx == safeCenter) baseRankIndex else null,
                        inlinePreviewPlayer = if (activePreviewBvid == video.bvid && !pagerState.isScrollInProgress) previewPlayer else null,
                        isPreviewFirstFrameRendered = isPreviewFirstFrameRendered,
                        previewVideoRatio = previewVideoRatio,
                        isPreviewMuted = isPreviewMuted,
                        onTogglePreviewMute = onTogglePreviewMute,
                        onClick = { onOpenVideo(video) },
                        onMoreClick = { onMoreClick(video) },
                    )
                }
            }
        }
    }
}

/**
 * Appends Bilibili's official lightweight WebP thumbnail parameters (`@672w_378h_1c.webp`, etc.)
 * to `hdslb.com` image URLs, cutting image payload by ~85% for instant feed loading over VPN/proxy.
 */
private fun optimizeBiliThumbnailUrl(url: String, width: Int, height: Int): String {
    if (url.isBlank()) return url
    val lower = url.lowercase()
    if (!lower.contains("hdslb.com") || lower.contains("@") || lower.contains("?")) return url
    val httpsUrl = if (lower.startsWith("http://")) "https://" + url.substring(7) else url
    return "$httpsUrl@${width}w_${height}h_1c.webp"
}

@Composable
private fun FeedInterleavedLiveCard(
    room: com.bilipure.music.core.live.LiveRoom,
    inlinePreviewPlayer: ExoPlayer? = null,
    isPreviewFirstFrameRendered: Boolean = false,
    previewVideoRatio: Float = 16f / 9f,
    isPreviewMuted: Boolean = true,
    onTogglePreviewMute: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val infoCardBg = if (palette.isDark) Color(0xFF060608) else Color.Transparent

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(infoCardBg)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color(0xFF14161A)),
        ) {
            AsyncImage(
                model = room.coverUrl.ifBlank { room.anchorAvatar },
                contentDescription = room.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // Real live stream inline preview when this live card is centered in the viewport!
            if (inlinePreviewPlayer != null) {
                androidx.compose.foundation.layout.BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .graphicsLayer { alpha = if (isPreviewFirstFrameRendered) 1f else 0f },
                    contentAlignment = Alignment.Center,
                ) {
                    val cW = maxWidth
                    val cH = maxHeight
                    val cRatio = if (cH.value > 0f) cW.value / cH.value else (16f / 9f)
                    val vRatio = previewVideoRatio.coerceIn(0.35f, 3.5f)
                    val (fitW, fitH) = if (cRatio > vRatio) {
                        (cH * vRatio) to cH
                    } else {
                        cW to (cW / vRatio)
                    }
                    AndroidView(
                        factory = { ctx ->
                            TextureView(ctx).apply {
                                inlinePreviewPlayer.setVideoTextureView(this)
                            }
                        },
                        update = { tv ->
                            inlinePreviewPlayer.setVideoTextureView(tv)
                        },
                        onRelease = { tv ->
                            inlinePreviewPlayer.clearVideoTextureView(tv)
                        },
                        modifier = Modifier.size(width = fitW, height = fitH),
                    )
                }
                if (isPreviewFirstFrameRendered) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x9912141A))
                            .padding(horizontal = 8.dp, vertical = 3.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = "静音实时预览",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "实时预览",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            }
            // Bottom-right translucent gray online viewer count badge
            val liveAudienceLabel = when {
                room.watchedText.isNotBlank() -> room.watchedText
                (room.viewerCount ?: room.popularity) > 0L -> "${Formatters.formatPlayCount(room.viewerCount ?: room.popularity)} 人气"
                else -> ""
            }
            if (liveAudienceLabel.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0x883A3A42))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = liveAudienceLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }

        // Distinct per-platform brand color & short display label for the info/description section
        val (platformShortName, platformColor) = when (room.platform) {
            com.bilipure.music.core.live.LivePlatform.BILIBILI -> "B站直播" to Color(0xFFFB7299)
            com.bilipure.music.core.live.LivePlatform.HUYA -> "虎牙直播" to Color(0xFFFF9600)
            com.bilipure.music.core.live.LivePlatform.DOUYU -> "斗鱼直播" to Color(0xFFFF5D23)
            com.bilipure.music.core.live.LivePlatform.ACFUN -> "AcFun" to Color(0xFFFD4C5D)
            com.bilipure.music.core.live.LivePlatform.TWITCH -> "Twitch" to Color(0xFF9146FF)
            com.bilipure.music.core.live.LivePlatform.YOUTUBE -> "YouTube" to Color(0xFFFF2D20)
            com.bilipure.music.core.live.LivePlatform.DOUYIN -> "抖音直播" to Color(0xFFFE2C55)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 9.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            BiliAuthorAvatarWithFrame(
                avatarUrl = room.anchorAvatar,
                pendantUrl = "",
                officialType = -1,
                fallbackInitial = room.anchorName.take(1).ifBlank { "直" },
                avatarSize = 32.dp,
            )
            val compactTextStyle = androidx.compose.material3.LocalTextStyle.current.copy(
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = room.title.ifBlank { "${room.anchorName} 的直播间" },
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (palette.isDark) palette.textPrimary else Color(0xFF111216),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = compactTextStyle,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Per-platform colored Live badge placed cleanly in the description/info row!
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(platformColor.copy(alpha = if (palette.isDark) 0.22f else 0.14f))
                            .padding(horizontal = 5.5.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(platformColor),
                        )
                        Text(
                            text = platformShortName,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = platformColor,
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = room.anchorName.ifBlank { "主播" },
                        fontSize = 11.5.sp,
                        lineHeight = 14.5.sp,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = compactTextStyle,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (room.areaName.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (palette.isDark) Color(0x1CFFFFFF) else Color(0x120F172A))
                                .padding(horizontal = 5.dp, vertical = 1.5.dp),
                        ) {
                            Text(
                                text = room.areaName,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun YouTubeStyleVideoCard(
    video: BiliVideoItem,
    edgeToEdge: Boolean = true,
    compactDarkFeedStyle: Boolean = false,
    rankIndex: Int? = null,
    inlinePreviewPlayer: ExoPlayer? = null,
    isPreviewFirstFrameRendered: Boolean = false,
    previewVideoRatio: Float = 16f / 9f,
    isPreviewMuted: Boolean = true,
    onTogglePreviewMute: (() -> Unit)? = null,
    onClick: () -> Unit,
    onMoreClick: (() -> Unit)? = null,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val imgCorner = if (edgeToEdge) 0.dp else 12.dp
    val imgHPad = if (edgeToEdge) 0.dp else 14.dp
    val videoAspect = 16f / 9f
    val infoCardBg = if (compactDarkFeedStyle && palette.isDark) Color(0xFF060608) else Color.Transparent

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(infoCardBg)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(bottom = if (compactDarkFeedStyle) 0.dp else 14.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = imgHPad)
                .aspectRatio(videoAspect)
                .clip(RoundedCornerShape(imgCorner))
                .background(if (palette.isDark) palette.bgElevated else Color(0xFF14161A)),
        ) {
            AsyncImage(
                model = optimizeBiliThumbnailUrl(video.coverUrl, width = 672, height = 378),
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (inlinePreviewPlayer != null) {
                androidx.compose.foundation.layout.BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .graphicsLayer { alpha = if (isPreviewFirstFrameRendered) 1f else 0f },
                    contentAlignment = Alignment.Center,
                ) {
                    val cW = maxWidth
                    val cH = maxHeight
                    val cRatio = if (cH.value > 0f) cW.value / cH.value else (16f / 9f)
                    val vRatio = previewVideoRatio.coerceIn(0.35f, 3.5f)
                    val (fitW, fitH) = if (cRatio > vRatio) {
                        (cH * vRatio) to cH
                    } else {
                        cW to (cW / vRatio)
                    }
                    AndroidView(
                        factory = { ctx ->
                            TextureView(ctx).apply {
                                inlinePreviewPlayer.setVideoTextureView(this)
                            }
                        },
                        update = { tv ->
                            inlinePreviewPlayer.setVideoTextureView(tv)
                        },
                        onRelease = { tv ->
                            inlinePreviewPlayer.clearVideoTextureView(tv)
                        },
                        modifier = Modifier.size(width = fitW, height = fitH),
                    )
                }
                if (isPreviewFirstFrameRendered && onTogglePreviewMute != null) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x883A3A42))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onTogglePreviewMute()
                            }
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (isPreviewMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (isPreviewMuted) "取消静音" else "静音",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (isPreviewMuted) "预览中" else "声音已开",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            }
            if (rankIndex != null && rankIndex > 0) {
                val rankBg = when (rankIndex) {
                    1 -> Color(0xE6F5A623)
                    2 -> Color(0xE68E99A8)
                    3 -> Color(0xE6CD7F32)
                    else -> Color(0xB8000000)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(rankBg)
                        .padding(horizontal = 7.dp, vertical = 2.5.dp),
                ) {
                    Text(
                        text = if (rankIndex <= 3) "TOP $rankIndex" else "#$rankIndex",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                    )
                }
            }
            if (video.durationSec > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0x883A3A42))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = formatVideoDuration(video.durationSec),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (compactDarkFeedStyle) Modifier.height(80.dp) else Modifier)
                .padding(
                    start = if (compactDarkFeedStyle) 12.dp else 14.dp,
                    end = if (compactDarkFeedStyle) 4.dp else 6.dp,
                    top = if (compactDarkFeedStyle) 6.dp else 11.dp,
                    bottom = if (compactDarkFeedStyle) 6.dp else 0.dp,
                ),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(if (compactDarkFeedStyle) 9.dp else 11.dp),
        ) {
            BiliAuthorAvatarWithFrame(
                avatarUrl = optimizeBiliThumbnailUrl(video.authorAvatar, width = 96, height = 96),
                pendantUrl = optimizeBiliThumbnailUrl(video.authorPendantUrl, width = 128, height = 128),
                officialType = video.authorOfficialType,
                fallbackInitial = video.authorName.take(1).ifBlank { "B" },
                avatarSize = if (compactDarkFeedStyle) 32.dp else 36.dp,
            )

            val compactTextStyle = androidx.compose.material3.LocalTextStyle.current.copy(
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(if (compactDarkFeedStyle) 2.dp else 3.dp),
            ) {
                Text(
                    text = video.title,
                    fontSize = if (compactDarkFeedStyle) 13.5.sp else 15.sp,
                    lineHeight = if (compactDarkFeedStyle) 17.5.sp else 20.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (palette.isDark) palette.textPrimary else Color(0xFF111216),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = if (compactDarkFeedStyle) compactTextStyle else androidx.compose.material3.LocalTextStyle.current,
                )

                val relativeTime = formatVideoPublishTime(video.publishTimeSec)
                val viewsStr = if (video.viewCount > 0L) Formatters.formatPlayCount(video.viewCount) else ""
                val metaFontSize = if (compactDarkFeedStyle) 11.sp else 12.sp
                val metaLineHeight = if (compactDarkFeedStyle) 14.5.sp else 16.sp
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = video.authorName.ifBlank { if (video.isAcFun) "A站UP主" else "B站UP主" },
                        fontSize = metaFontSize,
                        lineHeight = metaLineHeight,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = if (compactDarkFeedStyle) compactTextStyle else androidx.compose.material3.LocalTextStyle.current,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (video.isAcFun || video.isYouTube) {
                        val badgeColor = if (video.isYouTube) Color(0xFFFF0000) else Color(0xFFFD4C5D)
                        val badgeLabel = if (video.isYouTube) "YouTube" else "A站"
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(badgeColor.copy(alpha = 0.14f))
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = badgeLabel,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor,
                                maxLines = 1,
                            )
                        }
                    }
                    if (viewsStr.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = palette.textMuted,
                                modifier = Modifier.size(if (compactDarkFeedStyle) 12.dp else 13.dp),
                            )
                            Text(
                                text = viewsStr,
                                fontSize = metaFontSize,
                                lineHeight = metaLineHeight,
                                color = palette.textMuted,
                                maxLines = 1,
                                style = if (compactDarkFeedStyle) compactTextStyle else androidx.compose.material3.LocalTextStyle.current,
                            )
                        }
                    }
                    if (relativeTime.isNotBlank()) {
                        Text(
                            text = relativeTime,
                            fontSize = metaFontSize,
                            lineHeight = metaLineHeight,
                            color = palette.textMuted,
                            maxLines = 1,
                            style = if (compactDarkFeedStyle) compactTextStyle else androidx.compose.material3.LocalTextStyle.current,
                        )
                    }
                }

                if (video.aiTag.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = com.bilipure.music.ui.components.DeepSeekIcons.Whale,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(if (compactDarkFeedStyle) 10.dp else 11.dp),
                        )
                        Text(
                            text = video.aiTag,
                            fontSize = if (compactDarkFeedStyle) 10.sp else 11.sp,
                            lineHeight = if (compactDarkFeedStyle) 13.sp else 14.sp,
                            color = palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = if (compactDarkFeedStyle) compactTextStyle else androidx.compose.material3.LocalTextStyle.current,
                        )
                    }
                }
            }

            if (onMoreClick != null) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onMoreClick()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "更多",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/**
 * Custom crisp Sakura-Pink Bilibili Little TV icon (replaces the red YouTube TV logo!).
 */
@Composable
internal fun BiliPinkLittleTvIcon(
    size: Dp = 28.dp,
    pinkColor: Color = LocalBiliPurePalette.current.brandAccent,
    fillColor: Color = Color.Transparent,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = (w * 0.082f).coerceIn(1.35.dp.toPx(), 2.6.dp.toPx())
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Left & right cute outward-tilted antennas (matches app's signature BilibiliTvIcon)
        drawLine(
            color = pinkColor,
            start = Offset(w * 0.28f, h * 0.12f),
            end = Offset(w * 0.41f, h * 0.27f),
            strokeWidth = sw,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = pinkColor,
            start = Offset(w * 0.72f, h * 0.12f),
            end = Offset(w * 0.59f, h * 0.27f),
            strokeWidth = sw,
            cap = StrokeCap.Round,
        )

        // Optional solid interior fill (used on video scrubber thumb so the TV face is crisp white)
        if (fillColor != Color.Transparent) {
            drawRoundRect(
                color = fillColor,
                topLeft = Offset(w * 0.10f, h * 0.27f),
                size = Size(w * 0.80f, h * 0.60f),
                cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
            )
        }

        // Crisp rounded TV bezel frame
        drawRoundRect(
            color = pinkColor,
            topLeft = Offset(w * 0.10f, h * 0.27f),
            size = Size(w * 0.80f, h * 0.60f),
            cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
            style = stroke,
        )

        // Symmetrical minimalist vertical Bilibili TV eyes
        drawLine(
            color = pinkColor,
            start = Offset(w * 0.34f, h * 0.49f),
            end = Offset(w * 0.34f, h * 0.63f),
            strokeWidth = sw * 1.08f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = pinkColor,
            start = Offset(w * 0.66f, h * 0.49f),
            end = Offset(w * 0.66f, h * 0.63f),
            strokeWidth = sw * 1.08f,
            cap = StrokeCap.Round,
        )
    }
}

internal fun formatVideoDuration(sec: Int): String {
    if (sec <= 0) return ""
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) {
        String.format("%d:%02d:%02d", h, m, s)
    } else {
        String.format("%d:%02d", m, s)
    }
}

internal fun formatVideoPublishTime(pubSec: Long): String {
    if (pubSec <= 0L) return ""
    val diff = (System.currentTimeMillis() / 1000L - pubSec).coerceAtLeast(0L)
    return when {
        diff < 60L -> "刚刚"
        diff < 3_600L -> "${diff / 60L}分钟前"
        diff < 86_400L -> "${diff / 3_600L}小时前"
        diff < 30L * 86_400L -> "${diff / 86_400L}天前"
        diff < 365L * 86_400L -> "${diff / (30L * 86_400L)}个月前"
        else -> "${diff / (365L * 86_400L)}年前"
    }
}

internal fun openBiliVideoExternal(context: Context, bvid: String) {
    if (bvid.isBlank()) return
    val openedApp = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("bilibili://video/$bvid")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        true
    }.getOrDefault(false)
    if (!openedApp) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.bilibili.com/video/$bvid")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }.onFailure {
            Toast.makeText(context, "未找到可打开视频的应用", Toast.LENGTH_SHORT).show()
        }
    }
}


@Composable
private fun BiliVideoHeroCarousel(
    videos: List<BiliVideoItem>,
    onOpenVideo: (BiliVideoItem) -> Unit,
) {
    if (videos.isEmpty()) return
    val palette = LocalBiliPurePalette.current
    val pagerState = rememberPagerState(pageCount = { videos.size })

    LaunchedEffect(videos.size) {
        if (videos.size <= 1) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(5_200L)
            if (!pagerState.isScrollInProgress) {
                val next = (pagerState.currentPage + 1) % videos.size
                runCatching { pagerState.animateScrollToPage(next) }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.bgElevated),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 8.8f),
        ) { page ->
            val video = videos[page]
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { onOpenVideo(video) },
            ) {
                AsyncImage(
                    model = video.coverUrl,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xBB000000)),
                            )
                        )
                        .padding(start = 12.dp, end = 52.dp, top = 26.dp, bottom = 10.dp),
                ) {
                    Text(
                        text = video.title,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (video.isAcFun || video.isYouTube) {
                    val tagColor = if (video.isYouTube) Color(0xFFFF0000) else Color(0xFFFD4C5D)
                    val tagText = if (video.isYouTube) "YouTube" else "AcFun"
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(tagColor.copy(alpha = 0.88f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = tagText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
            }
        }

        // Bottom-right pagination dots
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(videos.size) { i ->
                val active = pagerState.currentPage == i
                Box(
                    modifier = Modifier
                        .size(width = if (active) 10.dp else 5.dp, height = 5.dp)
                        .clip(CircleShape)
                        .background(if (active) Color.White else Color.White.copy(alpha = 0.45f)),
                )
            }
        }
    }
}

@Composable
private fun BiliDualColumnVideoCard(
    video: BiliVideoItem,
    rankIndex: Int? = null,
    tagLabel: String? = null,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val cardShape = RoundedCornerShape(6.dp)
    val cardBg = if (palette.isDark) Color(0xFF15161A) else palette.bgSurface

    Column(
        modifier = modifier
            .pressableScale(0.975f)
            .clip(cardShape)
            .background(cardBg)
            .clickable(onClick = onClick),
    ) {
        // Bilibili dual-column 16:10.5 cover proportion with clean bottom vignette stats & plain duration
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10.5f)
                .background(palette.bgElevated),
        ) {
            AsyncImage(
                model = optimizeBiliThumbnailUrl(video.coverUrl, width = 672, height = 440),
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            // Top-left subtle badge (Ranking #1/#2/#3, 竖屏, or A站/YouTube)
            when {
                rankIndex != null -> {
                    val badgeBg = when (rankIndex) {
                        1 -> palette.accentFill
                        2 -> palette.brandAccent.copy(alpha = 0.88f)
                        3 -> palette.brandAccent.copy(alpha = 0.72f)
                        else -> Color(0xB80E0E14)
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(badgeBg)
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "TOP $rankIndex",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
                video.isPortrait -> {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xA60E0E14))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "竖屏",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFEAEAF2),
                        )
                    }
                }
                video.isAcFun || video.isYouTube -> {
                    val (badgeText, badgeColor) = if (video.isYouTube) {
                        "YouTube" to Color(0xFFFF2D20)
                    } else {
                        "AcFun" to Color(0xFFFD4C5D)
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(badgeColor.copy(alpha = 0.85f))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = badgeText,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
            }

            // Bottom vignette + Bilibili-style play/comment counts on left & clean duration on right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0xBF060608)),
                        ),
                    )
                    .padding(start = 7.dp, end = 7.dp, top = 18.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (video.viewCount > 0L) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.92f),
                                modifier = Modifier.size(12.5.dp),
                            )
                            Text(
                                text = Formatters.formatPlayCount(video.viewCount),
                                fontSize = 10.5.sp,
                                color = Color.White.copy(alpha = 0.95f),
                                maxLines = 1,
                            )
                        }
                    }
                    if (video.replyCount > 0L) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChatBubbleOutline,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.88f),
                                modifier = Modifier.size(10.5.dp),
                            )
                            Text(
                                text = Formatters.formatPlayCount(video.replyCount),
                                fontSize = 10.5.sp,
                                color = Color.White.copy(alpha = 0.92f),
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (video.durationSec > 0) {
                    val mins = video.durationSec / 60
                    val secs = video.durationSec % 60
                    Text(
                        text = "%d:%02d".format(mins, secs),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.95f),
                        maxLines = 1,
                    )
                }
            }
        }

        // Compact Bilibili Card Body: Fixed 2-line title + Creator Footer (NO extra bloat row, NO border!)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = video.title,
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textPrimary,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            // Creator Row + Overflow Menu
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(palette.bgElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (video.authorAvatar.isNotBlank()) {
                            AsyncImage(
                                model = video.authorAvatar,
                                contentDescription = video.authorName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = (video.authorName.firstOrNull() ?: 'U').toString(),
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textMuted,
                            )
                        }
                    }
                    Text(
                        text = video.authorName.ifBlank { "UP主" },
                        fontSize = 11.5.sp,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "更多",
                    tint = palette.textMuted,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable(onClick = onMoreClick),
                )
            }
        }
    }
}

@Composable
private fun BiliDualColumnLiveCard(
    room: com.bilipure.music.core.live.LiveRoom,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val cardShape = RoundedCornerShape(6.dp)
    val cardBg = if (palette.isDark) Color(0xFF15161A) else palette.bgSurface
    val (platLabel, platColor) = when (room.platform) {
        com.bilipure.music.core.live.LivePlatform.HUYA -> "虎牙" to Color(0xFFFF9600)
        com.bilipure.music.core.live.LivePlatform.DOUYU -> "斗鱼" to Color(0xFFFF5D23)
        com.bilipure.music.core.live.LivePlatform.ACFUN -> "AcFun" to Color(0xFFFD4C5D)
        com.bilipure.music.core.live.LivePlatform.YOUTUBE -> "YouTube" to Color(0xFFFF2D20)
        com.bilipure.music.core.live.LivePlatform.TWITCH -> "Twitch" to Color(0xFF9146FF)
        else -> "B站" to Color(0xFFEC4899)
    }

    Column(
        modifier = modifier
            .pressableScale(0.975f)
            .clip(cardShape)
            .background(cardBg)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10.5f)
                .background(palette.bgElevated),
        ) {
            AsyncImage(
                model = room.coverUrl,
                contentDescription = room.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC060608)))),
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = room.areaName.ifBlank { "实时直播" },
                    fontSize = 10.5.sp,
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                val viewerLabel = room.watchedText.ifBlank {
                    val cnt = room.viewerCount ?: room.popularity
                    if (cnt > 0L) Formatters.formatPlayCount(cnt) else ""
                }
                if (viewerLabel.isNotBlank()) {
                    Text(
                        text = viewerLabel,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFE9D5FF),
                        maxLines = 1,
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text(
                text = room.title.ifBlank { "${room.anchorName} 的直播间" },
                fontSize = 13.5.sp,
                lineHeight = 18.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFF5F5F7),
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            // Side-by-side 「正在热播」 + Color-coded Platform Nameplate Pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF1E1E26))
                        .padding(horizontal = 7.dp, vertical = 2.5.dp),
                ) {
                    Text(
                        text = "正在热播",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFB5B5BD),
                        maxLines = 1,
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(platColor.copy(alpha = 0.16f))
                        .border(0.7.dp, platColor.copy(alpha = 0.72f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(modifier = Modifier.size(4.5.dp).clip(CircleShape).background(platColor))
                    Text(
                        text = platLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = platColor,
                        maxLines = 1,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF23232D))
                        .border(0.6.dp, Color(0x55FF5C93), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (room.anchorAvatar.isNotBlank()) {
                        AsyncImage(
                            model = room.anchorAvatar,
                            contentDescription = room.anchorName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Text(
                            text = (room.anchorName.firstOrNull() ?: 'L').toString(),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFFB3CE),
                        )
                    }
                }
                Text(
                    text = room.anchorName.ifBlank { "主播" },
                    fontSize = 11.5.sp,
                    color = Color(0xFF9C9CA8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
