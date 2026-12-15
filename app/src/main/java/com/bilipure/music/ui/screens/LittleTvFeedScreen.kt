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
import androidx.compose.foundation.lazy.items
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
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.LittleTvTab
import com.bilipure.music.domain.model.Track
import com.bilipure.music.ui.components.SpinningRefreshArrow
import com.bilipure.music.ui.components.WhiteCardRefreshLoader
import com.bilipure.music.ui.theme.LocalBiliPurePalette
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
    onOpenVideo: (BiliVideoItem) -> Unit,
    onPlayAudioOnly: (Track) -> Unit,
    onExitToMusic: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    val pageBg = if (palette.isDark) palette.bgCanvas else Color.White
    val biliPink = Color(0xFFFB7299)

    var selectedTab by remember { mutableStateOf(LittleTvTab.HOME) }
    var videos by remember { mutableStateOf<List<BiliVideoItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(true) }
    var requestSeq by remember { mutableIntStateOf(0) }
    val tabPages = remember { mutableStateMapOf<LittleTvTab, Int>() }
    val seenBvids = remember { mutableSetOf<String>() }

    var showSearchBar by remember { mutableStateOf(false) }
    var searchInput by remember { mutableStateOf("") }
    var activeSearch by remember { mutableStateOf("") }
    var searchPage by remember { mutableIntStateOf(1) }

    var moreMenuVideo by remember { mutableStateOf<BiliVideoItem?>(null) }

    val listState = rememberLazyListState()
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
        selectedTab = tab
        activeSearch = ""
        showSearchBar = false
        hasMore = true
        isLoadingMore = false

        val activeBvids = if (tab == selectedTab) videos.map { it.bvid }.toSet() else emptySet()
        val popped = aiMusicService.popVideoReservoirBatch(
            tab = tab,
            count = BiliAiMusicService.VIDEO_PAGE_SIZE,
            activeBvids = activeBvids,
        )
        if (popped != null) {
            val (nextP, res) = popped
            tabPages[tab] = nextP
            videos = res.videos
            res.videos.forEach { seenBvids.add(it.bvid) }
            isLoading = false
            enrichAsync(reqId, res.videos)
            aiMusicService.ensureVideoReservoirFilled(
                tab = tab,
                startPage = if (nextP >= 20) 1 else nextP + 1,
                seenBvids = seenBvids.toSet(),
                targetPoolSize = BiliAiMusicService.VIDEO_RESERVOIR_TARGET,
            )
            return
        }

        val prevPage = tabPages[tab] ?: 0
        val nextPage = if (advancePage) (if (prevPage >= 20) 1 else prevPage + 1) else prevPage.coerceAtLeast(1)
        tabPages[tab] = nextPage
        if (clearFirst) videos = emptyList()
        isLoading = true

        scope.launch {
            val res = runCatching {
                aiMusicService.curateLittleTvVideos(
                    tab = tab,
                    page = nextPage,
                    excludeBvids = seenBvids.toSet(),
                    activeBvids = activeBvids,
                    targetCount = BiliAiMusicService.VIDEO_PAGE_SIZE,
                )
            }.getOrNull()
            if (reqId == requestSeq) {
                val list = res?.videos.orEmpty()
                if (list.isNotEmpty() || clearFirst) {
                    videos = list
                }
                list.forEach { seenBvids.add(it.bvid) }
                hasMore = res?.hasMore ?: false
                isLoading = false
                if (list.isNotEmpty()) {
                    enrichAsync(reqId, list)
                    aiMusicService.ensureVideoReservoirFilled(
                        tab = tab,
                        startPage = if (nextPage >= 20) 1 else nextPage + 1,
                        seenBvids = seenBvids.toSet(),
                        targetPoolSize = BiliAiMusicService.VIDEO_RESERVOIR_TARGET,
                    )
                }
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
                fresh.forEach { seenBvids.add(it.bvid) }
                isLoadingMore = false
                enrichAsync(reqId, fresh)
                aiMusicService.ensureVideoReservoirFilled(
                    tab = tab,
                    startPage = if (nextP >= 20) 1 else nextP + 1,
                    seenBvids = seenBvids.toSet(),
                    targetPoolSize = BiliAiMusicService.VIDEO_RESERVOIR_TARGET,
                )
                return
            }
        }

        val nextP = ((tabPages[tab] ?: 1) % 20) + 1
        scope.launch {
            val res = runCatching {
                aiMusicService.curateLittleTvVideos(
                    tab = tab,
                    page = nextP,
                    excludeBvids = seenBvids.toSet(),
                    activeBvids = currentBvids,
                    targetCount = BiliAiMusicService.VIDEO_PAGE_SIZE,
                )
            }.getOrNull()
            if (reqId == requestSeq) {
                val fresh = res?.videos.orEmpty().filterNot { it.bvid in currentBvids }
                if (fresh.isNotEmpty()) {
                    tabPages[tab] = nextP
                    videos = videos + fresh
                    fresh.forEach { seenBvids.add(it.bvid) }
                    enrichAsync(reqId, fresh)
                    aiMusicService.ensureVideoReservoirFilled(
                        tab = tab,
                        startPage = if (nextP >= 20) 1 else nextP + 1,
                        seenBvids = seenBvids.toSet(),
                        targetPoolSize = BiliAiMusicService.VIDEO_RESERVOIR_TARGET,
                    )
                } else {
                    hasMore = false
                }
                isLoadingMore = false
            }
        }
    }

    LaunchedEffect(Unit) {
        if (videos.isEmpty()) {
            loadTab(LittleTvTab.HOME, advancePage = false, clearFirst = false)
        }
    }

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

    BackHandler {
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // 1. YouTube-Style Top Bar: Left Pink Bilibili TV + 「小电视」, Right Search + Return (No Bell!)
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
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        scope.launch { listState.animateScrollToItem(0) }
                    }
                    .padding(vertical = 2.dp),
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

        // Inline collapsible video search bar
        AnimatedVisibility(
            visible = showSearchBar || activeSearch.isNotBlank(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (palette.isDark) palette.bgElevated else Color(0xFFF3F4F6))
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
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchInput.isEmpty()) {
                        Text(
                            text = "搜索 B 站视频 / UP主 / BV号…",
                            fontSize = 13.5.sp,
                            color = palette.textMuted,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = searchInput,
                        onValueChange = { searchInput = it },
                        singleLine = true,
                        textStyle = TextStyle(color = palette.textPrimary, fontSize = 14.sp),
                        cursorBrush = SolidColor(biliPink),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { executeVideoSearch(searchInput) }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (searchInput.isNotBlank()) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "清空",
                        tint = palette.textMuted,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable {
                                searchInput = ""
                                if (activeSearch.isNotBlank()) {
                                    loadTab(selectedTab, advancePage = false, clearFirst = true)
                                }
                            },
                    )
                }
                Text(
                    text = "搜索",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = biliPink,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { executeVideoSearch(searchInput) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }

        // 2. YouTube-Style Underline Tab Bar: 主页 | 二次元 | 学习 | 初音未来
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LittleTvTab.entries.forEach { tab ->
                val isSelected = activeSearch.isBlank() && tab == selectedTab
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (tab == selectedTab && activeSearch.isBlank()) {
                                scope.launch { listState.animateScrollToItem(0) }
                                loadTab(tab, advancePage = true, clearFirst = false)
                            } else {
                                scope.launch { listState.scrollToItem(0) }
                                loadTab(tab, advancePage = false, clearFirst = true)
                            }
                        }
                        .padding(top = 6.dp, bottom = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = tab.label,
                        fontSize = 15.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) palette.textPrimary else palette.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(Modifier.height(7.dp))
                    Box(
                        modifier = Modifier
                            .width(if (isSelected) 34.dp else 0.dp)
                            .height(2.6.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isSelected) biliPink else Color.Transparent),
                    )
                }
            }
        }

        HorizontalDivider(
            color = if (palette.isDark) palette.divider else Color(0xFFF0F1F4),
            thickness = 0.7.dp,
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
                                    text = "暂未加载到视频，下拉或点击重试",
                                    fontSize = 14.sp,
                                    color = palette.textSecondary,
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(biliPink)
                                        .clickable {
                                            if (activeSearch.isNotBlank()) executeVideoSearch(activeSearch)
                                            else loadTab(selectedTab, advancePage = true, clearFirst = true)
                                        }
                                        .padding(horizontal = 20.dp, vertical = 9.dp),
                                ) {
                                    Text("重新加载", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }
                    } else {
                        items(videos, key = { it.bvid }) { video ->
                            YouTubeStyleVideoCard(
                                video = video,
                                edgeToEdge = true,
                                onClick = { onOpenVideo(video) },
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
                LittleTvSheetRow(Icons.Rounded.Headphones, "仅听音频（加入 Lite Music 播放）") {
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
    pinkColor: Color = Color(0xFFFB7299),
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeW = (w * 0.085f).coerceAtLeast(1.8f)

        // Twin cute antennas on top
        drawLine(
            color = pinkColor,
            start = Offset(w * 0.30f, h * 0.08f),
            end = Offset(w * 0.43f, h * 0.24f),
            strokeWidth = strokeW,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = pinkColor,
            start = Offset(w * 0.70f, h * 0.08f),
            end = Offset(w * 0.57f, h * 0.24f),
            strokeWidth = strokeW,
            cap = StrokeCap.Round,
        )

        // Solid pink rounded TV body
        val bodyTop = h * 0.23f
        val bodyHeight = h * 0.68f
        val bodyLeft = w * 0.05f
        val bodyWidth = w * 0.90f
        drawRoundRect(
            color = pinkColor,
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyWidth, bodyHeight),
            cornerRadius = CornerRadius(w * 0.20f, w * 0.20f),
        )

        // Cute white slanted eyes (Bilibili signature)
        val eyeStroke = (w * 0.08f).coerceAtLeast(1.6f)
        drawLine(
            color = Color.White,
            start = Offset(w * 0.29f, bodyTop + bodyHeight * 0.42f),
            end = Offset(w * 0.41f, bodyTop + bodyHeight * 0.52f),
            strokeWidth = eyeStroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color.White,
            start = Offset(w * 0.71f, bodyTop + bodyHeight * 0.42f),
            end = Offset(w * 0.59f, bodyTop + bodyHeight * 0.52f),
            strokeWidth = eyeStroke,
            cap = StrokeCap.Round,
        )

        // Subtle cute smile curve
        val mouth = Path().apply {
            moveTo(w * 0.42f, bodyTop + bodyHeight * 0.70f)
            quadraticTo(w * 0.50f, bodyTop + bodyHeight * 0.79f, w * 0.58f, bodyTop + bodyHeight * 0.70f)
        }
        drawPath(
            path = mouth,
            color = Color.White,
            style = Stroke(width = eyeStroke * 0.75f, cap = StrokeCap.Round),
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
