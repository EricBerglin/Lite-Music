package com.bilipure.music.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.runtime.LaunchedEffect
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
@OptIn(ExperimentalMaterial3Api::class)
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
    embeddedInPager: Boolean = false,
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

    val initialScrollPos = remember { cachedTabScrollPos?.get(initialSelectedTab) ?: (0 to 0) }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialScrollPos.first,
        initialFirstVisibleItemScrollOffset = initialScrollPos.second,
    )
    val tabRowState = rememberLazyListState()
    val pullState = rememberPullToRefreshState()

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

    // Real viewport exposure tracking (>=50% visible >=1s) — disabled on Following-UP & Search!
    LazyListExposureTracker(
        listState = listState,
        enabled = activeSearch.isBlank() && selectedTab != LittleTvTab.FOLLOWING,
        items = videos,
        itemKey = { it.bvid },
        onGenuineExposure = { v ->
            aiMusicService.recommendationEngine.recordGenuineExposure(
                type = RecContentType.VIDEO,
                contentId = v.bvid,
                title = v.title,
                authorMid = v.authorMid,
                category = v.tname.ifBlank { selectedTab.label },
                secondaryId = if (v.aid > 0L) "aid:${v.aid}" else "",
                coverUrl = v.coverUrl,
                durationSec = v.durationSec,
            )
            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                reserveManager?.onVideoGenuineExposure(v)
            }
        },
        onDwell3s = { v ->
            aiMusicService.recommendationEngine.recordBehavior(
                type = RecContentType.VIDEO,
                contentId = v.bvid,
                behavior = RecBehaviorType.DWELL_3S,
                title = v.title,
                authorMid = v.authorMid,
                category = v.tname.ifBlank { selectedTab.label },
                secondaryId = if (v.aid > 0L) "aid:${v.aid}" else "",
                coverUrl = v.coverUrl,
                durationSec = v.durationSec,
                dwellMs = RecommendationConfig.DWELL_POSITIVE_DURATION_MS,
            )
        },
        onFastSwipe = { v ->
            aiMusicService.recommendationEngine.recordBehavior(
                type = RecContentType.VIDEO,
                contentId = v.bvid,
                behavior = RecBehaviorType.FAST_SWIPE,
                title = v.title,
                authorMid = v.authorMid,
                category = v.tname.ifBlank { selectedTab.label },
                secondaryId = if (v.aid > 0L) "aid:${v.aid}" else "",
                coverUrl = v.coverUrl,
                durationSec = v.durationSec,
            )
        },
    )

    // Infinite scroll auto-load near bottom
    val curLoading by rememberUpdatedState(isLoading)
    val curLoadingMore by rememberUpdatedState(isLoadingMore)
    val curHasMore by rememberUpdatedState(hasMore)
    val curCount by rememberUpdatedState(videos.size)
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

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val dy = available.y
                if (dy < 0f) {
                    // User scrolling down the feed -> collapse top bar smoothly
                    accumulatedDelta = if (accumulatedDelta > 0f) dy else accumulatedDelta + dy
                    if (!curShowSearchBar && accumulatedDelta < -28f) {
                        isTopHeaderVisible = false
                        accumulatedDelta = 0f
                    }
                } else if (dy > 0f) {
                    // User scrolling back up -> restore top bar smoothly
                    accumulatedDelta = if (accumulatedDelta < 0f) dy else accumulatedDelta + dy
                    if (accumulatedDelta > 18f || !curIsScrolledDown) {
                        isTopHeaderVisible = true
                        accumulatedDelta = 0f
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
                        text = "追番",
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
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .pressableScale()
                        .clip(CircleShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showSearchBar = !showSearchBar
                            if (!showSearchBar && activeSearch.isNotBlank()) {
                                searchInput = ""
                                loadTab(selectedTab, advancePage = false, clearFirst = true)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (showSearchBar) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = "搜索视频",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(23.dp),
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

        // 2. YouTube-Style Scrollable Underline Tab Bar: 主页 | 关注UP | 二次元 | 学习 | 初音未来 | 舞蹈 | 鬼畜 | AI内容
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

        // 3. YouTube-Style Full-Bleed Video Feed
        PullToRefreshBox(
            isRefreshing = isPullRefreshing,
            onRefresh = {
                if (activeSearch.isNotBlank()) executeVideoSearch(activeSearch)
                else loadTab(selectedTab, advancePage = true, clearFirst = false)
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

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = 28.dp),
                ) {
                    if (isLoading && videos.isEmpty()) {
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
                                    text = if (activeSearch.isNotBlank()) "正在搜索「$activeSearch」…" else "正在加载「${selectedTab.label}」精选视频…",
                                    fontSize = 13.sp,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                    } else if (videos.isEmpty()) {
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
                    } else {
                        items(videos, key = { it.bvid }) { video ->
                            YouTubeStyleVideoCard(
                                video = video,
                                edgeToEdge = true,
                                onClick = {
                                    if (activeSearch.isBlank() && selectedTab != LittleTvTab.FOLLOWING) {
                                        aiMusicService.recommendationEngine.recordBehavior(
                                            type = RecContentType.VIDEO,
                                            contentId = video.bvid,
                                            behavior = RecBehaviorType.CLICK,
                                            title = video.title,
                                            authorMid = video.authorMid,
                                            category = video.tname.ifBlank { selectedTab.label },
                                            secondaryId = if (video.aid > 0L) "aid:${video.aid}" else "",
                                            coverUrl = video.coverUrl,
                                            durationSec = video.durationSec,
                                        )
                                    }
                                    onOpenVideo(video)
                                },
                                onMoreClick = { moreMenuVideo = video },
                            )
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
                                    Text("已经到底啦 · 下拉刷新换一批", fontSize = 12.sp, color = palette.textMuted)
                                }
                            }
                        }
                    }
                }
            }
        }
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
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = palette.divider)
                LittleTvSheetRow(Icons.Rounded.Headphones, "仅听音频（加入 MikuMiku 播放）") {
                    moreMenuVideo = null
                    onPlayAudioOnly(target.toAudioTrack())
                }
                LittleTvSheetRow(Icons.AutoMirrored.Rounded.OpenInNew, "在 B 站中打开原视频") {
                    moreMenuVideo = null
                    openBiliVideoExternal(context, target.bvid)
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
@Composable
internal fun YouTubeStyleVideoCard(
    video: BiliVideoItem,
    edgeToEdge: Boolean = true,
    onClick: () -> Unit,
    onMoreClick: (() -> Unit)? = null,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val imgCorner = if (edgeToEdge) 0.dp else 12.dp
    val imgHPad = if (edgeToEdge) 0.dp else 14.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(bottom = 14.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = imgHPad)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(imgCorner))
                .background(if (palette.isDark) palette.bgElevated else Color(0xFF14161A)),
        ) {
            AsyncImage(
                model = video.coverUrl,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (video.durationSec > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xB8000000))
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
                .padding(start = 14.dp, end = 6.dp, top = 11.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            BiliAuthorAvatarWithFrame(
                avatarUrl = video.authorAvatar,
                pendantUrl = video.authorPendantUrl,
                officialType = video.authorOfficialType,
                fallbackInitial = video.authorName.take(1).ifBlank { "B" },
                avatarSize = 36.dp,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = video.title,
                    fontSize = 15.sp,
                    lineHeight = 20.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (palette.isDark) palette.textPrimary else Color(0xFF111216),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                val relativeTime = formatVideoPublishTime(video.publishTimeSec)
                val viewsStr = if (video.viewCount > 0L) Formatters.formatPlayCount(video.viewCount) else ""
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = video.authorName.ifBlank { "B站UP主" },
                        fontSize = 12.sp,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (viewsStr.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = palette.textMuted,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = viewsStr,
                                fontSize = 12.sp,
                                color = palette.textMuted,
                                maxLines = 1,
                            )
                        }
                    }
                    if (relativeTime.isNotBlank()) {
                        Text(
                            text = relativeTime,
                            fontSize = 12.sp,
                            color = palette.textMuted,
                            maxLines = 1,
                        )
                    }
                }

                if (video.aiTag.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(11.dp),
                        )
                        Text(
                            text = video.aiTag,
                            fontSize = 11.sp,
                            color = palette.textMuted,
                            maxLines = 1,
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
