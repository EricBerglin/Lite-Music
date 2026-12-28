package com.bilipure.music.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bilipure.music.core.live.LiveCategory
import com.bilipure.music.core.live.LiveFollowedAnchor
import com.bilipure.music.core.live.LiveHistoryEntry
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LiveRepository
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.live.LiveRoomStatus
import com.bilipure.music.core.live.LiveSubCategory
import com.bilipure.music.ui.components.LiveCategorySheet
import com.bilipure.music.ui.components.LiveRoomCard
import com.bilipure.music.ui.components.LiveRoomSkeletonCard
import com.bilipure.music.ui.components.SpinningRefreshArrow
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Active tab selection inside the Live Home screen.
 * Dynamic categories are never hardcoded — parent/sub IDs come directly from `Area/getList`.
 */
sealed interface LiveHomeSelection {
    val tabKey: String
    val displayLabel: String

    data object Recommend : LiveHomeSelection {
        override val tabKey: String = "recommend"
        override val displayLabel: String = "推荐"
    }

    data object Following : LiveHomeSelection {
        override val tabKey: String = "following"
        override val displayLabel: String = "关注"
    }

    data class Area(
        val parentId: String,
        val areaId: String = "0",
        val label: String,
    ) : LiveHomeSelection {
        override val tabKey: String = "area:$parentId:$areaId"
        override val displayLabel: String = label
    }
}

/**
 * Shared persisted state holder for [LiveHomeScreen] so switching pager pages or entering/returning
 * from a live room preserves the selected category, loaded rooms, pagination cursors, and scroll position.
 */
class LiveHomeUiCache {
    var selection: LiveHomeSelection = LiveHomeSelection.Recommend
    var categories: List<LiveCategory> = emptyList()
    val roomsByKey = mutableMapOf<String, List<LiveRoom>>()
    val pageByKey = mutableMapOf<String, Int>()
    val scrollPosByKey = mutableMapOf<String, Pair<Int, Int>>()
}

/**
 * Bilibili Live Home Screen (Page 1 of [VideoLivePagerScreen]):
 * - Dynamic category `LazyRow` (`推荐`, `关注`, plus dynamically resolved real parent areas) + right `≡` drawer
 * - Dual-column 16:9 `LazyVerticalGrid` with skeleton loading, pull-to-refresh, and automatic pagination
 * - `关注` tab separates Local Followed Anchors (live first, offline below), Watch History, and
 *   optional read-only logged-in Bilibili Following live rooms.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveHomeScreen(
    liveRepository: LiveRepository,
    isBiliLoggedIn: Boolean,
    uiCache: LiveHomeUiCache,
    onOpenRoom: (LiveRoom) -> Unit,
    onTopHeaderVisibilityChange: ((Boolean) -> Unit)? = null,
    showTopHeroBanner: Boolean = true,
    topHeroCarousel: (@Composable () -> Unit)? = null,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var selection by remember { mutableStateOf(uiCache.selection) }
    var categories by remember { mutableStateOf(uiCache.categories) }
    val algoContext = androidx.compose.ui.platform.LocalContext.current
    val algorithmProfile by com.bilipure.music.core.recommendation.AlgorithmCardStore.profile.collectAsState()
    LaunchedEffect(Unit) {
        com.bilipure.music.core.recommendation.AlgorithmCardStore.ensureInitialized(algoContext)
    }
    var rooms by remember { mutableStateOf(uiCache.roomsByKey[uiCache.selection.tabKey].orEmpty()) }
    var accountFollowingLive by remember { mutableStateOf<List<LiveRoom>>(emptyList()) }
    var isLoading by remember { mutableStateOf(rooms.isEmpty() && selection != LiveHomeSelection.Following) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var requestSeq by remember { mutableIntStateOf(0) }
    var showCategorySheet by remember { mutableStateOf(false) }
    var showHistorySection by remember { mutableStateOf(false) }
    val pageMap = remember { mutableStateMapOf<String, Int>().apply { putAll(uiCache.pageByKey) } }

    val followedAnchors by liveRepository.followedAnchors.collectAsState()
    val watchHistory by liveRepository.watchHistory.collectAsState()

    val initialPos = remember { uiCache.scrollPosByKey[uiCache.selection.tabKey] ?: (0 to 0) }
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = initialPos.first,
        initialFirstVisibleItemScrollOffset = initialPos.second,
    )
    val pullState = rememberPullToRefreshState()

    // Build quick category chips dynamically from real API categories (ZERO hardcoded area IDs!)
    val quickTabs = remember(categories, selection) {
        val base = mutableListOf<LiveHomeSelection>(
            LiveHomeSelection.Recommend,
            LiveHomeSelection.Following,
        )
        if (categories.isNotEmpty()) {
            val matched = LinkedHashMap<String, LiveHomeSelection.Area>()
            for (kw in LiveRepository.PREFERRED_QUICK_AREA_KEYWORDS) {
                val parentMatch = categories.firstOrNull { it.name.contains(kw) || kw.contains(it.name) }
                if (parentMatch != null) {
                    val key = "area:${parentMatch.id}:0"
                    matched.putIfAbsent(key, LiveHomeSelection.Area(parentMatch.id, "0", parentMatch.name))
                } else {
                    // Check real sub-categories (e.g. "音乐" / "聊天" / "赛事")
                    val subMatch = categories.firstNotNullOfOrNull { parent ->
                        parent.children.firstOrNull { it.name.contains(kw) }?.let { parent to it }
                    }
                    if (subMatch != null) {
                        val key = "area:${subMatch.first.id}:${subMatch.second.id}"
                        matched.putIfAbsent(key, LiveHomeSelection.Area(subMatch.first.id, subMatch.second.id, subMatch.second.name))
                    }
                }
            }
            // Also include any remaining top-level parent areas so nothing returned by API is hidden
            categories.forEach { cat ->
                val key = "area:${cat.id}:0"
                if (matched.size < 10) {
                    matched.putIfAbsent(key, LiveHomeSelection.Area(cat.id, "0", cat.name))
                }
            }
            base.addAll(matched.values)
        }
        if (selection is LiveHomeSelection.Area && base.none { it.tabKey == selection.tabKey }) {
            base.add(2, selection)
        }
        base
    }

    fun loadSelection(target: LiveHomeSelection, forceRefresh: Boolean = false) {
        val reqId = ++requestSeq
        val switching = target.tabKey != selection.tabKey
        selection = target
        uiCache.selection = target
        errorMessage = null
        isLoadingMore = false

        if (switching) {
            rooms = uiCache.roomsByKey[target.tabKey].orEmpty()
            val savedPos = uiCache.scrollPosByKey[target.tabKey] ?: (0 to 0)
            scope.launch { runCatching { gridState.scrollToItem(savedPos.first, savedPos.second) } }
        }

        if (target == LiveHomeSelection.Following) {
            isLoading = forceRefresh
            hasMore = false
            scope.launch {
                liveRepository.ensureLocalLoaded()
                runCatching { liveRepository.refreshFollowedAnchorStatuses() }
                if (isBiliLoggedIn) {
                    runCatching { liveRepository.getAccountFollowingLiveRooms(page = 1) }
                        .onSuccess { if (reqId == requestSeq) accountFollowingLive = it.rooms }
                }
                if (reqId == requestSeq) isLoading = false
            }
            return
        }

        val hadItems = rooms.isNotEmpty()
        isLoading = true
        hasMore = true
        scope.launch {
            val result = runCatching {
                when (target) {
                    LiveHomeSelection.Recommend -> liveRepository.getRecommendedRooms(page = 1, forceRefresh = forceRefresh)
                    is LiveHomeSelection.Area -> liveRepository.getCategoryRooms(
                        parentAreaId = target.parentId,
                        areaId = target.areaId,
                        page = 1,
                        forceRefresh = forceRefresh,
                    )
                    LiveHomeSelection.Following -> error("unreachable")
                }
            }
            if (reqId != requestSeq) return@launch
            result.onSuccess { page ->
                if (page.rooms.isNotEmpty()) {
                    rooms = page.rooms
                    uiCache.roomsByKey[target.tabKey] = page.rooms
                    pageMap[target.tabKey] = 1
                    uiCache.pageByKey[target.tabKey] = 1
                    hasMore = page.hasMore
                    errorMessage = null
                } else if (!hadItems) {
                    rooms = emptyList()
                    hasMore = false
                    errorMessage = "当前分区暂时没有正在开播的直播间"
                }
                isLoading = false
            }.onFailure { err ->
                if (!hadItems) {
                    errorMessage = err.message?.takeIf { it.isNotBlank() } ?: "加载直播列表失败，请稍后重试"
                }
                isLoading = false
            }
        }
    }

    fun loadMoreRooms() {
        val currentSel = selection
        if (currentSel == LiveHomeSelection.Following || isLoading || isLoadingMore || !hasMore) return
        val reqId = requestSeq
        val nextPage = (pageMap[currentSel.tabKey] ?: 1) + 1
        isLoadingMore = true
        val existingIds = rooms.mapTo(HashSet()) { it.globalId }
        scope.launch {
            val result = runCatching {
                when (currentSel) {
                    LiveHomeSelection.Recommend -> liveRepository.getRecommendedRooms(page = nextPage, forceRefresh = false)
                    is LiveHomeSelection.Area -> liveRepository.getCategoryRooms(
                        parentAreaId = currentSel.parentId,
                        areaId = currentSel.areaId,
                        page = nextPage,
                        forceRefresh = false,
                    )
                    LiveHomeSelection.Following -> error("unreachable")
                }
            }
            if (reqId != requestSeq) return@launch
            result.onSuccess { page ->
                val fresh = page.rooms.filterNot { it.globalId in existingIds }
                if (fresh.isNotEmpty()) {
                    val merged = rooms + fresh
                    rooms = merged
                    uiCache.roomsByKey[currentSel.tabKey] = merged
                    pageMap[currentSel.tabKey] = nextPage
                    uiCache.pageByKey[currentSel.tabKey] = nextPage
                    hasMore = page.hasMore
                } else {
                    hasMore = false
                }
                isLoadingMore = false
            }.onFailure {
                isLoadingMore = false
            }
        }
    }

    // Initial load of dynamic categories & current tab rooms (+ following live for hero strip)
    LaunchedEffect(Unit) {
        liveRepository.ensureLocalLoaded()
        if (isBiliLoggedIn && accountFollowingLive.isEmpty()) {
            launch {
                runCatching { liveRepository.getAccountFollowingLiveRooms(page = 1) }
                    .onSuccess { accountFollowingLive = it.rooms }
            }
        }
        if (categories.isEmpty()) {
            runCatching { liveRepository.getCategories(forceRefresh = false) }
                .onSuccess { fetched ->
                    if (fetched.isNotEmpty()) {
                        categories = fetched
                        uiCache.categories = fetched
                    }
                }
        }
        if (rooms.isEmpty() || selection == LiveHomeSelection.Following) {
            loadSelection(selection, forceRefresh = false)
        }
    }

    // Persist scroll position across pager/room navigation
    LaunchedEffect(gridState, selection) {
        snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { pos ->
                uiCache.scrollPosByKey[selection.tabKey] = pos
            }
    }

    // Infinite scroll auto-pagination
    val curLoading by rememberUpdatedState(isLoading)
    val curLoadingMore by rememberUpdatedState(isLoadingMore)
    val curHasMore by rememberUpdatedState(hasMore)
    val curCount by rememberUpdatedState(rooms.size)
    LaunchedEffect(gridState, selection) {
        snapshotFlow {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            last to info.totalItemsCount
        }
            .distinctUntilChanged()
            .filter { (last, total) -> total > 4 && last >= total - 4 }
            .collect {
                if (!curLoading && !curLoadingMore && curHasMore && curCount > 0) {
                    loadMoreRooms()
                }
            }
    }

    // Pull-to-refresh & collapsible shared top header scroll hook
    val isPullRefreshing = isLoading && (rooms.isNotEmpty() || selection == LiveHomeSelection.Following)
    val isScrolledDown by remember(gridState) {
        derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 8 }
    }
    LaunchedEffect(isScrolledDown) {
        if (!isScrolledDown) onTopHeaderVisibilityChange?.invoke(true)
    }
    val curIsScrolledDown by rememberUpdatedState(isScrolledDown)
    val topHeaderScroll = remember {
        object : NestedScrollConnection {
            private var accum = 0f
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val dy = available.y
                if (dy < 0f) {
                    accum = if (accum > 0f) dy else accum + dy
                    if (accum < -28f) {
                        onTopHeaderVisibilityChange?.invoke(false)
                        accum = 0f
                    }
                } else if (dy > 0f) {
                    accum = if (accum < 0f) dy else accum + dy
                    if (accum > 18f || !curIsScrolledDown) {
                        onTopHeaderVisibilityChange?.invoke(true)
                        accum = 0f
                    }
                }
                return Offset.Zero
            }
        }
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
            isPullRefreshing -> 52.dp
            pullFraction > 0.01f -> (pullFraction * 58f).coerceAtMost(72f).dp
            else -> 0.dp
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "livePullSpace",
    )

    val categoryStripContent: @Composable () -> Unit = {
        // Stitch dark-purple pill category bar (positioned below Hero Live Card & 「我的关注」)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 14.dp, end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(quickTabs, key = { it.tabKey }) { tab ->
                    val selected = tab.tabKey == selection.tabKey
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) Color(0xFF8B5CF6) else Color(0xFF1B1B22))
                            .border(
                                width = 0.6.dp,
                                color = if (selected) Color(0x66C084FC) else Color(0x1EFFFFFF),
                                shape = RoundedCornerShape(50),
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                loadSelection(tab, forceRefresh = false)
                            }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tab.displayLabel,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else Color(0xFFB5B5BD),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // Fixed right expand icon for full 2-level dynamic category sheet
            Box(
                modifier = Modifier
                    .padding(end = 14.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1B1B22))
                    .border(0.6.dp, Color(0x22FFFFFF), CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (categories.isEmpty()) {
                            scope.launch {
                                runCatching { liveRepository.getCategories(forceRefresh = true) }
                                    .onSuccess { fetched ->
                                        categories = fetched
                                        uiCache.categories = fetched
                                    }
                            }
                        }
                        showCategorySheet = true
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = "全部直播分区",
                    tint = Color(0xFFE5E5EC),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(topHeaderScroll),
    ) {
        if (topHeroCarousel == null) {
            categoryStripContent()
            HorizontalDivider(color = palette.divider, thickness = 0.6.dp)
        }

        PullToRefreshBox(
            isRefreshing = isPullRefreshing,
            onRefresh = { loadSelection(selection, forceRefresh = true) },
            state = pullState,
            indicator = {},
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (pullSpaceDp > 0.5.dp) {
                    val reveal = (pullSpaceDp.value / 46f).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(pullSpaceDp)
                            .clipToBounds(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .graphicsLayer { alpha = reveal; scaleX = 0.75f + 0.25f * reveal; scaleY = 0.75f + 0.25f * reveal }
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(palette.bgSurface)
                                .border(0.6.dp, palette.divider, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "刷新直播",
                                tint = palette.accent,
                                modifier = Modifier
                                    .size(18.dp)
                                    .graphicsLayer { rotationZ = iconRotation.value },
                            )
                        }
                    }
                }

                if (selection == LiveHomeSelection.Following) {
                    if (topHeroCarousel != null) {
                        topHeroCarousel()
                        categoryStripContent()
                    }
                    LiveFollowingSection(
                        localFollows = followedAnchors,
                        watchHistory = watchHistory,
                        accountFollowingLive = accountFollowingLive,
                        isBiliLoggedIn = isBiliLoggedIn,
                        showHistory = showHistorySection,
                        onToggleHistory = { showHistorySection = !showHistorySection },
                        onOpenRoom = onOpenRoom,
                        onUnfollow = { gid ->
                            scope.launch { liveRepository.unfollowAnchor(gid) }
                        },
                        onClearHistory = {
                            scope.launch { liveRepository.clearWatchHistory() }
                        },
                    )
                } else {
                    val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val useFullBleedHero = topHeroCarousel != null
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        state = gridState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(
                            start = if (useFullBleedHero) 0.dp else 12.dp,
                            end = if (useFullBleedHero) 0.dp else 12.dp,
                            top = 6.dp,
                            bottom = navBottomPad + 14.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(if (useFullBleedHero) 0.dp else 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (topHeroCarousel != null) {
                            item(span = { GridItemSpan(2) }, key = "live_platform_hero_carousel") {
                                topHeroCarousel()
                            }
                        }

                        val quickFollowRooms = buildList {
                            accountFollowingLive.forEach { add(it) }
                            followedAnchors.filter { it.lastLiveStatus.isLive }.forEach { f ->
                                if (none { it.roomId == f.roomId }) {
                                    add(
                                        LiveRoom(
                                            platform = f.platform,
                                            roomId = f.roomId,
                                            shortId = f.shortId,
                                            title = f.lastTitle.ifBlank { "${f.anchorName} 的直播间" },
                                            coverUrl = "",
                                            anchorName = f.anchorName,
                                            anchorAvatar = f.anchorAvatar,
                                            anchorUid = f.anchorUid,
                                            areaName = f.areaName,
                                            status = f.lastLiveStatus,
                                        )
                                    )
                                }
                            }
                            if (size < 6) {
                                followedAnchors.filterNot { it.lastLiveStatus.isLive }.take(6 - size).forEach { f ->
                                    if (none { it.roomId == f.roomId }) {
                                        add(
                                            LiveRoom(
                                                platform = f.platform,
                                                roomId = f.roomId,
                                                shortId = f.shortId,
                                                title = f.lastTitle.ifBlank { "${f.anchorName} 的直播间" },
                                                coverUrl = "",
                                                anchorName = f.anchorName,
                                                anchorAvatar = f.anchorAvatar,
                                                anchorUid = f.anchorUid,
                                                areaName = f.areaName,
                                                status = f.lastLiveStatus,
                                            )
                                        )
                                    }
                                }
                            }
                        }
                        if (selection == LiveHomeSelection.Recommend && quickFollowRooms.isNotEmpty()) {
                            item(span = { GridItemSpan(2) }, key = "live_following_strip") {
                                val liveNowCount = quickFollowRooms.count { it.status.isLive }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = if (useFullBleedHero) 20.dp else 6.dp),
                                ) {
                                    LiveFollowingAvatarsStrip(
                                        rooms = quickFollowRooms,
                                        liveCount = liveNowCount,
                                        onOpenRoom = onOpenRoom,
                                        onOpenAll = { loadSelection(LiveHomeSelection.Following, forceRefresh = false) },
                                    )
                                }
                            }
                        }

                        if (topHeroCarousel != null) {
                            item(span = { GridItemSpan(2) }, key = "live_inline_category_strip") {
                                categoryStripContent()
                            }
                        }

                        if (isLoading && rooms.isEmpty()) {
                            items(8) { idx ->
                                Box(
                                    modifier = if (useFullBleedHero) {
                                        Modifier.padding(
                                            start = if (idx % 2 == 0) 12.dp else 5.dp,
                                            end = if (idx % 2 == 0) 5.dp else 12.dp,
                                        )
                                    } else Modifier,
                                ) {
                                    LiveRoomSkeletonCard()
                                }
                            }
                        } else if (rooms.isEmpty()) {
                            item(span = { GridItemSpan(2) }) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 28.dp, vertical = 72.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = errorMessage ?: "暂无正在直播的房间",
                                        fontSize = 13.5.sp,
                                        color = palette.textSecondary,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .pressableScale()
                                            .clip(RoundedCornerShape(50))
                                            .background(palette.accentFill)
                                            .clickable { loadSelection(selection, forceRefresh = true) }
                                            .padding(horizontal = 18.dp, vertical = 9.dp),
                                    ) {
                                        Text(
                                            text = "重试加载",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.onAccentFill,
                                        )
                                    }
                                }
                            }
                        } else {
                            val showLiveHero = showTopHeroBanner && topHeroCarousel == null && selection == LiveHomeSelection.Recommend && rooms.size >= 4
                            val rankedRooms = com.bilipure.music.core.recommendation.AlgorithmCardStore.rankLiveRoomsByProfile(rooms, algorithmProfile)
                            val heroRooms = if (showLiveHero) rankedRooms.take(3) else emptyList()
                            val gridRooms = if (showLiveHero) rankedRooms.drop(1) else rankedRooms

                            if (heroRooms.isNotEmpty()) {
                                item(span = { GridItemSpan(2) }, key = "live_featured_hero") {
                                    LiveFeaturedHeroBanner(
                                        rooms = heroRooms,
                                        onOpenRoom = onOpenRoom,
                                        onMoreLive = {
                                            if (categories.isNotEmpty()) {
                                                showCategorySheet = true
                                            }
                                        },
                                    )
                                }
                            }

                            items(
                                count = gridRooms.size,
                                key = { idx -> gridRooms[idx].globalId },
                            ) { idx ->
                                val room = gridRooms[idx]
                                Box(
                                    modifier = if (useFullBleedHero) {
                                        Modifier.padding(
                                            start = if (idx % 2 == 0) 12.dp else 5.dp,
                                            end = if (idx % 2 == 0) 5.dp else 12.dp,
                                        )
                                    } else Modifier,
                                ) {
                                    LiveRoomCard(
                                        room = room,
                                        onClick = { onOpenRoom(room) },
                                    )
                                }
                            }

                            item(span = { GridItemSpan(2) }, key = "live_footer") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    when {
                                        isLoadingMore -> Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            SpinningRefreshArrow(spinning = true, iconSize = 15.dp, tint = palette.accent)
                                            Text("正在加载更多直播间…", fontSize = 12.sp, color = palette.textSecondary)
                                        }
                                        hasMore -> Text("上滑加载更多", fontSize = 11.5.sp, color = palette.textMuted)
                                        else -> Text("已展示当前全部分区直播 · 下拉刷新", fontSize = 11.5.sp, color = palette.textMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCategorySheet) {
        val selArea = selection as? LiveHomeSelection.Area
        LiveCategorySheet(
            categories = categories,
            selectedParentId = selArea?.parentId,
            selectedSubId = selArea?.areaId,
            onSelectParentAll = { parent ->
                loadSelection(LiveHomeSelection.Area(parent.id, "0", parent.name), forceRefresh = false)
            },
            onSelectSubCategory = { parent, sub ->
                loadSelection(LiveHomeSelection.Area(parent.id, sub.id, sub.name), forceRefresh = false)
            },
            onDismiss = { showCategorySheet = false },
        )
    }
}

@Composable
private fun LiveFollowingSection(
    localFollows: List<LiveFollowedAnchor>,
    watchHistory: List<LiveHistoryEntry>,
    accountFollowingLive: List<LiveRoom>,
    isBiliLoggedIn: Boolean,
    showHistory: Boolean,
    onToggleHistory: () -> Unit,
    onOpenRoom: (LiveRoom) -> Unit,
    onUnfollow: (String) -> Unit,
    onClearHistory: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val liveFollows = localFollows.filter { it.lastLiveStatus.isLive }
    val offlineFollows = localFollows.filterNot { it.lastLiveStatus.isLive }

    val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = navBottomPad + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Watch History toggle pill bar
        item(span = { GridItemSpan(2) }, key = "follow_history_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.bgSurface)
                    .border(0.7.dp, palette.divider, RoundedCornerShape(12.dp))
                    .clickable(onClick = onToggleHistory)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                    Text(
                        text = "直播观看历史（${watchHistory.size}）",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                }
                Text(
                    text = if (showHistory) "收起" else "展开",
                    fontSize = 12.sp,
                    color = palette.accent,
                )
            }
        }

        if (showHistory) {
            if (watchHistory.isEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    Text(
                        text = "暂无直播观看记录",
                        fontSize = 12.sp,
                        color = palette.textMuted,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                    )
                }
            } else {
                item(span = { GridItemSpan(2) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onClearHistory)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(14.dp))
                            Text("清空历史", fontSize = 11.5.sp, color = palette.textMuted)
                        }
                    }
                }
                items(watchHistory.take(12), span = { GridItemSpan(2) }, key = { "hist_${it.globalId}" }) { h ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.bgSurface)
                            .border(0.6.dp, palette.divider, RoundedCornerShape(12.dp))
                            .clickable {
                                onOpenRoom(
                                    LiveRoom(
                                        platform = h.platform,
                                        roomId = h.roomId,
                                        title = h.title,
                                        coverUrl = h.coverUrl,
                                        anchorName = h.anchorName,
                                        anchorAvatar = h.anchorAvatar,
                                        anchorUid = h.anchorUid,
                                        areaName = h.areaName,
                                        status = LiveRoomStatus.UNKNOWN,
                                    )
                                )
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AnchorAvatarCircle(avatarUrl = h.anchorAvatar, name = h.anchorName, size = 34.dp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(h.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${h.anchorName} · ${h.areaName.ifBlank { "房间 ${h.roomId}" }}", fontSize = 11.sp, color = palette.textSecondary, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Local Followed Anchors header
        item(span = { GridItemSpan(2) }, key = "local_follow_header") {
            Row(
                modifier = Modifier.padding(top = 4.dp, start = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                Text(
                    text = "本地收藏主播（${liveFollows.size} 开播 / 共 ${localFollows.size} 位）",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
            }
        }

        if (localFollows.isEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.bgSurface)
                        .border(0.6.dp, palette.divider, RoundedCornerShape(12.dp))
                        .padding(18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "尚未本地收藏主播，进入任意直播间点击「关注」即可随时查看开播状态（无需登录 B 站）",
                        fontSize = 12.sp,
                        color = palette.textSecondary,
                    )
                }
            }
        } else {
            items(liveFollows + offlineFollows, span = { GridItemSpan(2) }, key = { "loc_${it.globalId}" }) { anchor ->
                val isLive = anchor.lastLiveStatus.isLive
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.bgSurface)
                        .border(
                            width = if (isLive) 0.9.dp else 0.6.dp,
                            color = if (isLive) palette.accent.copy(alpha = 0.45f) else palette.divider,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .clickable {
                            onOpenRoom(
                                LiveRoom(
                                    platform = anchor.platform,
                                    roomId = anchor.roomId,
                                    shortId = anchor.shortId,
                                    title = anchor.lastTitle.ifBlank { "${anchor.anchorName}的直播间" },
                                    coverUrl = anchor.anchorAvatar,
                                    anchorName = anchor.anchorName,
                                    anchorAvatar = anchor.anchorAvatar,
                                    anchorUid = anchor.anchorUid,
                                    areaName = anchor.areaName,
                                    status = anchor.lastLiveStatus,
                                )
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AnchorAvatarCircle(avatarUrl = anchor.anchorAvatar, name = anchor.anchorName, size = 38.dp)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = anchor.anchorName,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (isLive) palette.accentSoft else palette.bgElevated)
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = if (isLive) "直播中" else "未开播",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isLive) palette.accent else palette.textMuted,
                                )
                            }
                        }
                        Text(
                            text = anchor.lastTitle.ifBlank { "房间号 ${anchor.roomId}" },
                            fontSize = 11.8.sp,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "取消本地收藏",
                        tint = palette.textMuted,
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .clickable { onUnfollow(anchor.globalId) }
                            .padding(3.dp),
                    )
                }
            }
        }

        // Read-only Bilibili Account Following Live (strictly separate from local follow!)
        if (isBiliLoggedIn && accountFollowingLive.isNotEmpty()) {
            item(span = { GridItemSpan(2) }, key = "bili_follow_header") {
                Text(
                    text = "B 站账号已关注 · 正在直播（只读同步）",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    modifier = Modifier.padding(top = 8.dp, start = 2.dp),
                )
            }
            items(accountFollowingLive, key = { "bfol_${it.globalId}" }) { room ->
                LiveRoomCard(room = room, onClick = { onOpenRoom(room) })
            }
        }
    }
}

@Composable
internal fun AnchorAvatarCircle(
    avatarUrl: String,
    name: String,
    size: androidx.compose.ui.unit.Dp,
) {
    val palette = LocalBiliPurePalette.current
    if (avatarUrl.isNotBlank()) {
        AsyncImage(
            model = avatarUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(palette.bgElevated),
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(palette.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.take(1).ifBlank { "播" },
                fontSize = (size.value * 0.4f).sp,
                fontWeight = FontWeight.Bold,
                color = palette.accent,
            )
        }
    }
}


@Composable
private fun LiveFeaturedHeroBanner(
    rooms: List<LiveRoom>,
    onOpenRoom: (LiveRoom) -> Unit,
    onMoreLive: () -> Unit,
) {
    if (rooms.isEmpty()) return
    val palette = LocalBiliPurePalette.current
    val biliPink = palette.brandAccent
    val pagerState = rememberPagerState(pageCount = { rooms.size })

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxWidth(),
    ) { page ->
        val room = rooms[page]
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(palette.bgSurface)
                .border(0.6.dp, palette.divider.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                .clickable { onOpenRoom(room) },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(192.dp)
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
                        .height(54.dp)
                        .background(
                            Brush.verticalGradient(listOf(Color(0x88000000), Color.Transparent))
                        ),
                )
                // Top-left anchor pill
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0x66000000))
                        .padding(start = 3.dp, end = 9.dp, top = 3.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AsyncImage(
                        model = room.anchorAvatar.ifBlank { room.coverUrl },
                        contentDescription = room.anchorName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.8f), CircleShape),
                    )
                    Text(
                        text = room.anchorName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Top-right LIVE badge
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(biliPink.copy(alpha = 0.92f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                    )
                    Text(
                        text = "直播中",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }

            // Bottom white/surface footer: Title on left + outlined 「更多直播」 pill on right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = room.title,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .border(1.dp, biliPink.copy(alpha = 0.7f), RoundedCornerShape(50))
                        .clickable(onClick = onMoreLive)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "更多直播",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = biliPink,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveFollowingAvatarsStrip(
    rooms: List<LiveRoom>,
    liveCount: Int,
    onOpenRoom: (LiveRoom) -> Unit,
    onOpenAll: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val biliPink = palette.brandAccent

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.bgSurface)
            .border(0.6.dp, palette.divider.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "我的关注",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Text(
                    text = if (liveCount > 0) "${liveCount}人正在直播" else "${rooms.size}位关注主播",
                    fontSize = 12.sp,
                    color = if (liveCount > 0) biliPink else palette.textMuted,
                )
            }
            Text(
                text = "全部 >",
                fontSize = 12.sp,
                color = palette.textMuted,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onOpenAll)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(rooms.take(12), key = { "strip_${it.globalId}" }) { room ->
                Column(
                    modifier = Modifier
                        .width(56.dp)
                        .clickable { onOpenRoom(room) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (room.status.isLive) 1.8.dp else 1.dp,
                                    color = if (room.status.isLive) biliPink else palette.divider,
                                    shape = CircleShape,
                                )
                                .padding(2.5.dp),
                        ) {
                            AsyncImage(
                                model = room.anchorAvatar.ifBlank { room.coverUrl },
                                contentDescription = room.anchorName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(palette.bgElevated),
                            )
                        }
                        if (room.status.isLive) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(biliPink)
                                    .border(1.5.dp, palette.bgSurface, CircleShape),
                            )
                        }
                    }
                    Text(
                        text = room.anchorName,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
