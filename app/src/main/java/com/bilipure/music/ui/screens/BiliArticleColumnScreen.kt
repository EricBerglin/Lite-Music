package com.bilipure.music.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import coil.Coil
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.bilipure.music.core.feed.FeedItem
import com.bilipure.music.core.feed.FeedPlatform
import com.bilipure.music.core.feed.FeedSourceStatusInfo
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.BiliArticleItem
import com.bilipure.music.ui.components.AnimatedLikeCountText
import com.bilipure.music.ui.components.BiliLevelBadge
import com.bilipure.music.ui.components.BiliLikeBurstIcon
import com.bilipure.music.ui.components.LazyListExposureTracker
import com.bilipure.music.ui.components.MultiPlatformFeedbackSheet
import com.bilipure.music.ui.components.SpinningRefreshArrow
import com.bilipure.music.ui.components.UnifiedFeedCard
import com.bilipure.music.ui.components.WhiteCardRefreshLoader
import com.bilipure.music.ui.components.formatRelativeFeedTime
import com.bilipure.music.ui.components.openExternalUrlInCustomTab
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.comicPaperBackground
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Bilibili Graphic Column feed on the left side of the Home screen (swipe right from Home).
 * - Clean Heybox (小黑盒) community card layout
 * - Search bar + topic recommendation pills live strictly at the top of the page (never pop out mid-scroll!)
 * - Tapping top-right 「首页」 scrolls smoothly back to the top of the Column feed & shows search + topic pills
 * - Unified Lite Music real-time rotating pink arrow pull-to-refresh indicator with silky spring whitespace
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BiliArticleColumnScreen(
    selectedTopic: ArticleTopicTab,
    biliArticles: List<BiliArticleItem>,
    otherFeedItems: List<FeedItem>,
    selectedOtherPlatforms: Set<FeedPlatform> = emptySet(),
    enabledPlatformIds: Set<String> = FeedPlatform.allIds,
    sourceStatuses: List<FeedSourceStatusInfo> = emptyList(),
    summaryHint: String,
    usedAi: Boolean,
    isLoading: Boolean,
    isLoadingMore: Boolean = false,
    hasMoreArticles: Boolean = true,
    hasDeepSeekKey: Boolean,
    searchQuery: String,
    activeSearchQuery: String,
    bottomBarClearance: Dp,
    feedbackProfile: ArticleFeedbackProfile = ArticleFeedbackProfile(),
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onClearSearch: () -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenMyProfile: () -> Unit = {},
    onOpenAuthorProfile: (Long) -> Unit = {},
    onOpenSourceManager: () -> Unit = {},
    onOpenLocalBookmarks: () -> Unit = {},
    onUpdateOtherPlatforms: (Set<FeedPlatform>) -> Unit = {},
    onToggleThirdPartyPlatformEnabled: (FeedPlatform, Boolean) -> Unit = { _, _ -> },
    onSelectTopic: (ArticleTopicTab) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenDynamicVideo: (BiliArticleItem) -> Unit,
    onOpenBiliArticle: (BiliArticleItem) -> Unit,
    onOpenBiliComments: (BiliArticleItem) -> Unit,
    onToggleBiliLike: (BiliArticleItem) -> Unit,
    onBiliGenuineExposure: (BiliArticleItem) -> Unit = {},
    onBiliDwell3s: (BiliArticleItem) -> Unit = {},
    onBiliFastSwipe: (BiliArticleItem) -> Unit = {},
    onSubmitBiliFeedback: (
        article: BiliArticleItem,
        hideCard: Boolean,
        likedTags: List<String>,
        likedAuthors: List<String>,
        dislikedTags: List<String>,
        dislikedAuthors: List<String>,
        dislikedReasons: List<String>,
        mutedKeyword: String?,
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onOpenFeedItem: (FeedItem) -> Unit,
    onOpenFeedComments: (FeedItem) -> Unit,
    onToggleFeedLike: (FeedItem) -> Unit,
    onToggleFeedBookmark: (FeedItem) -> Unit = {},
    onOpenAnimeHub: () -> Unit = {},
    onFeedGenuineExposure: (FeedItem) -> Unit = {},
    onFeedDwell3s: (FeedItem) -> Unit = {},
    onFeedFastSwipe: (FeedItem) -> Unit = {},
    onSubmitFeedFeedback: (
        item: FeedItem,
        hideCard: Boolean,
        likedTags: List<String>,
        likedAuthors: List<String>,
        dislikedTags: List<String>,
        dislikedAuthors: List<String>,
        dislikedReasons: List<String>,
        mutedKeyword: String?,
        reducePlatform: FeedPlatform?,
        disablePlatform: FeedPlatform?,
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onRemoveFeedbackItem: (
        likedTag: String?,
        dislikedTag: String?,
        dislikedAuthor: String?,
        mutedKeyword: String?,
    ) -> Unit = { _, _, _, _ -> },
    onClearFeedbackProfile: () -> Unit = {},
    onScrollTopChanged: (Boolean) -> Unit = {},
    onOpenReddit: () -> Unit = {},
    onOpenPinterest: () -> Unit = {},
    onOpenPixiv: () -> Unit = {},
    onOpenDeepSeekConfig: () -> Unit,
    onSwipeBackToHome: () -> Unit,
    embeddedInVideoPager: Boolean = false,
    topContentPadding: Dp = 0.dp,
    initialHeaderClearance: Dp = 0.dp,
    onTopHeaderVisibilityChange: (Boolean) -> Unit = {},
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val pullState = rememberPullToRefreshState()
    val isOtherChannel = false
    val channelListStates = remember { mutableMapOf<String, LazyListState>() }
    val activeChannelKey = remember(selectedTopic, selectedOtherPlatforms) {
        if (selectedTopic == ArticleTopicTab.OTHER) {
            val platKey = if (selectedOtherPlatforms.isEmpty()) {
                "all"
            } else {
                selectedOtherPlatforms.map { it.id }.sorted().joinToString(",")
            }
            "other:$platKey"
        } else {
            "bili:${selectedTopic.id}"
        }
    }
    val listState = remember(activeChannelKey) {
        channelListStates.getOrPut(activeChannelKey) { LazyListState() }
    }
    val feedBg = palette.feedPageBg
    var showMoreTopics by remember { mutableStateOf(false) }
    var showOtherSourceSheet by remember { mutableStateOf(false) }
    var feedbackTargetBili by remember { mutableStateOf<BiliArticleItem?>(null) }
    var feedbackTargetOther by remember { mutableStateOf<FeedItem?>(null) }

    val activeItemCount = if (isOtherChannel) otherFeedItems.size else biliArticles.size

    // Real viewport exposure tracking (>=50% visible >=1s), strictly isolated per channel!
    if (isOtherChannel) {
        LazyListExposureTracker(
            listState = listState,
            enabled = activeSearchQuery.isBlank(),
            items = otherFeedItems,
            itemKey = { it.globalId },
            onGenuineExposure = onFeedGenuineExposure,
            onDwell3s = onFeedDwell3s,
            onFastSwipe = onFeedFastSwipe,
        )
    } else {
        LazyListExposureTracker(
            listState = listState,
            enabled = activeSearchQuery.isBlank(),
            items = biliArticles,
            itemKey = { it.canonicalRecId },
            onGenuineExposure = onBiliGenuineExposure,
            onDwell3s = onBiliDwell3s,
            onFastSwipe = onBiliFastSwipe,
        )
    }

    // Continuous infinite-scroll auto-load when user scrolls near the bottom
    val currentIsLoading by rememberUpdatedState(isLoading)
    val currentIsLoadingMore by rememberUpdatedState(isLoadingMore)
    val currentHasMore by rememberUpdatedState(hasMoreArticles)
    val currentItemCount by rememberUpdatedState(activeItemCount)
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)

    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = info.totalItemsCount
            lastVisible to total
        }
            .distinctUntilChanged()
            .filter { (lastVisible, total) ->
                total > 4 && lastVisible >= total - 8
            }
            .collect {
                if (!currentIsLoading && !currentIsLoadingMore && currentHasMore && currentItemCount > 0) {
                    currentOnLoadMore()
                }
            }
    }

    // Proactive Coil image lookahead prefetch for the next 8 upcoming cards on 1st-floor Post Zone
    val prefetchedArticleImageUrls = remember { HashSet<String>() }
    LaunchedEffect(listState, biliArticles) {
        if (biliArticles.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        }.distinctUntilChanged().collect { lastVisibleIdx ->
            val start = (lastVisibleIdx + 1).coerceAtLeast(0)
            val end = (lastVisibleIdx + 9).coerceAtMost(biliArticles.size)
            if (start >= end) return@collect
            if (prefetchedArticleImageUrls.size > 360) prefetchedArticleImageUrls.clear()
            val loader = Coil.imageLoader(context)
            for (i in start until end) {
                val art = biliArticles[i]
                val urls = listOfNotNull(
                    art.authorAvatar.takeIf { it.isNotBlank() },
                    art.coverUrl.takeIf { it.isNotBlank() },
                    art.imageUrls.firstOrNull()?.takeIf { it.isNotBlank() && it != art.coverUrl },
                )
                for (url in urls) {
                    if (prefetchedArticleImageUrls.add(url)) {
                        loader.enqueue(
                            ImageRequest.Builder(context)
                                .data(url)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .build()
                        )
                    }
                }
            }
        }
    }

    // Unified pull-to-refresh physics
    val isPullRefreshing = isLoading && activeItemCount > 0
    val isScrolledDown by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8
        }
    }
    LaunchedEffect(isScrolledDown) {
        onScrollTopChanged(!isScrolledDown)
    }
    val pullFraction = pullState.distanceFraction.coerceIn(0f, 1.5f)
    val iconRotation = remember { Animatable(0f) }
    var thresholdCrossed by remember { mutableStateOf(false) }

    LaunchedEffect(pullFraction, isPullRefreshing) {
        if (!isPullRefreshing && pullFraction >= 1f && !thresholdCrossed) {
            thresholdCrossed = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else if (pullFraction < 0.08f && !isPullRefreshing) {
            thresholdCrossed = false
        }
    }
    LaunchedEffect(isPullRefreshing) {
        if (isPullRefreshing) {
            while (isActive) {
                val start = iconRotation.value
                iconRotation.animateTo(
                    targetValue = start + 360f,
                    animationSpec = tween(durationMillis = 760, easing = LinearEasing),
                )
            }
        }
    }
    LaunchedEffect(pullFraction, isPullRefreshing) {
        if (!isPullRefreshing) {
            iconRotation.snapTo(pullFraction * 320f)
        }
    }

    val targetSpaceDp = when {
        isScrolledDown -> 0.dp
        isPullRefreshing -> 52.dp
        pullFraction > 0.01f -> {
            val raw = if (pullFraction <= 1f) {
                pullFraction * 56f
            } else {
                56f + (pullFraction - 1f) * 18f
            }
            raw.coerceAtMost(70f).dp
        }
        else -> 0.dp
    }
    val pullSpaceDp by animateDpAsState(
        targetValue = targetSpaceDp,
        animationSpec = if (!isPullRefreshing && pullFraction > 0.01f && !isScrolledDown) {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 700f)
        } else {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f)
        },
        label = "colPullSpaceDp",
    )

    var isTopHeaderVisible by remember { mutableStateOf(true) }
    val curIsScrolledDown by rememberUpdatedState(isScrolledDown)
    LaunchedEffect(isScrolledDown) {
        if (!isScrolledDown) isTopHeaderVisible = true
    }
    LaunchedEffect(isTopHeaderVisible) {
        onTopHeaderVisibilityChange(isTopHeaderVisible)
    }
    val topHeaderNestedScroll = remember {
        object : NestedScrollConnection {
            private var accumulatedDelta = 0f

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val dy = available.y
                if (dy < 0f) {
                    accumulatedDelta = if (accumulatedDelta > 0f) dy else accumulatedDelta + dy
                    if (accumulatedDelta < -28f) {
                        isTopHeaderVisible = false
                        accumulatedDelta = 0f
                    }
                } else if (dy > 0f) {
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

    val categoryBarContent: @Composable () -> Unit = {
        // 1.5 Pinned Category Channel Bar (精选推荐 | 用户日常 | ... stays visible while scrolling!)
        Column(modifier = Modifier.fillMaxWidth()) {
            val visibleRowTabs = ArticleTopicTab.biliPrimaryTabs
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items(visibleRowTabs, key = { it.id }) { tab ->
                        val selected = activeSearchQuery.isBlank() && tab == selectedTopic
                        Box(
                            modifier = Modifier
                                .clickable(
                                    interactionSource = null,
                                    indication = null,
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    focusManager.clearFocus()
                                    showMoreTopics = false
                                    onSelectTopic(tab)
                                }
                                .padding(vertical = 3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = tab.label,
                                    fontSize = if (selected) 14.5.sp else 13.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) {
                                        if (embeddedInVideoPager) palette.accent
                                        else if (palette.isDark) palette.textPrimary
                                        else Color(0xFF14161A)
                                    } else {
                                        palette.textSecondary
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                if (embeddedInVideoPager && selected) {
                                    Spacer(Modifier.height(2.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(16.dp)
                                            .height(2.2.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(palette.accent),
                                    )
                                }
                            }
                        }
                    }
                    item(key = "external_reddit") {
                        Box(
                            modifier = Modifier
                                .clickable(
                                    interactionSource = null,
                                    indication = null,
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    focusManager.clearFocus()
                                    showMoreTopics = false
                                    onOpenReddit()
                                }
                                .padding(vertical = 3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Reddit",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textSecondary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    item(key = "external_pinterest") {
                        Box(
                            modifier = Modifier
                                .clickable(
                                    interactionSource = null,
                                    indication = null,
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    focusManager.clearFocus()
                                    showMoreTopics = false
                                    onOpenPinterest()
                                }
                                .padding(vertical = 3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Pinterest",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textSecondary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    item(key = "external_pixiv") {
                        Box(
                            modifier = Modifier
                                .clickable(
                                    interactionSource = null,
                                    indication = null,
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    focusManager.clearFocus()
                                    showMoreTopics = false
                                    onOpenPixiv()
                                }
                                .padding(vertical = 3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Pixiv",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textSecondary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (showMoreTopics) palette.accentSoft else Color.Transparent)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            focusManager.clearFocus()
                            showMoreTopics = !showMoreTopics
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (showMoreTopics) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "展开全部频道",
                        tint = if (showMoreTopics) palette.accent else palette.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            AnimatedVisibility(
                visible = showMoreTopics,
                enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.bgElevated.copy(alpha = if (palette.isDark) 0.90f else 0.76f))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "全部频道",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textMuted,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                    ArticleTopicTab.biliAllTabs.chunked(3).forEach { rowTabs ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowTabs.forEach { tab ->
                                val selected = activeSearchQuery.isBlank() && tab == selectedTopic
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .pressableScale()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) palette.accentFill else palette.bgSurface)
                                        .border(
                                            width = 0.6.dp,
                                            color = if (selected) Color.Transparent else palette.divider,
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            showMoreTopics = false
                                            onSelectTopic(tab)
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = tab.label,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) palette.onAccentFill else palette.textPrimary,
                                        maxLines = 1,
                                    )
                                }
                            }
                            repeat(3 - rowTabs.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .pressableScale()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.bgSurface)
                                .border(
                                    width = 0.6.dp,
                                    color = palette.divider,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showMoreTopics = false
                                    onOpenReddit()
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Reddit",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textPrimary,
                                maxLines = 1,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .pressableScale()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.bgSurface)
                                .border(
                                    width = 0.6.dp,
                                    color = palette.divider,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showMoreTopics = false
                                    onOpenPinterest()
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Pinterest",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textPrimary,
                                maxLines = 1,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .pressableScale()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.bgSurface)
                                .border(
                                    width = 0.6.dp,
                                    color = palette.divider,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showMoreTopics = false
                                    onOpenPixiv()
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Pixiv",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(feedBg)
            .comicPaperBackground(palette)
            .then(
                if (embeddedInVideoPager) Modifier else Modifier.statusBarsPadding(),
            )
            .navigationBarsPadding()
            .nestedScroll(topHeaderNestedScroll),
    ) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (!embeddedInVideoPager) {
        // 1. Collapsible Header Row: Left 「帖子专栏」 + Center Search Capsule + Right 「首页」 (collapses on scroll down)
        AnimatedVisibility(
            visible = isTopHeaderVisible,
            enter = expandVertically(tween(200, easing = FastOutSlowInEasing)) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(130)),
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Restored Original Top-Left 「帖子专栏」 pill -> taps straight into user's Bilibili personal homepage!
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .pressableScale(0.95f)
                    .clip(RoundedCornerShape(50))
                    .background(palette.accentSoft)
                    .border(
                        width = 0.8.dp,
                        color = palette.accent.copy(alpha = if (palette.isDark) 0.42f else 0.28f),
                        shape = RoundedCornerShape(50),
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        focusManager.clearFocus()
                        onOpenMyProfile()
                    }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "帖子专栏",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (palette.isDark) palette.accent else palette.roseChipText,
                    letterSpacing = 0.2.sp,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            // Clean Search Capsule (tap to open dedicated Post Search page, matching Song Search UX)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .pressableScale()
                    .clip(RoundedCornerShape(50))
                    .background(palette.bgElevated)
                    .border(
                        width = 0.7.dp,
                        color = if (activeSearchQuery.isNotBlank()) palette.accent.copy(alpha = 0.45f) else Color.Transparent,
                        shape = RoundedCornerShape(50),
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        focusManager.clearFocus()
                        onOpenSearch()
                    }
                    .padding(start = 10.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "搜索帖子",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
                if (activeSearchQuery.isNotBlank()) {
                    Text(
                        text = activeSearchQuery,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(palette.bgSurface)
                            .clickable {
                                focusManager.clearFocus()
                                onClearSearch()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "清除搜索",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }

            // Top-right 「首页」 pill: smoothly scrolls back to the top of the Column feed
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .pressableScale()
                    .clip(RoundedCornerShape(50))
                    .background(palette.bgElevated)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        focusManager.clearFocus()
                        scope.launch {
                            listState.animateScrollToItem(0)
                        }
                    }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "首页",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        }

        // 1.5 Pinned Category Channel Bar (inline when not embedded; floating translucent glass when embedded)
        categoryBarContent()
        }

        // 2. Scrollable Feed with Pure-GPU Pull-To-Refresh (zero double-header gap & zero LazyColumn re-layout!)
        PullToRefreshBox(
            isRefreshing = isPullRefreshing,
            onRefresh = onRefresh,
            state = pullState,
            indicator = {},
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val headerOffsetDp = if (embeddedInVideoPager) initialHeaderClearance + 38.dp else 0.dp
            Box(modifier = Modifier.fillMaxSize()) {
                // Single LazyColumn shifted via pure GPU graphicsLayer translationY (locked 120Hz, no re-measure!)
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationY = pullSpaceDp.toPx()
                        },
                    contentPadding = PaddingValues(
                        top = headerOffsetDp,
                        bottom = bottomBarClearance + 24.dp,
                    ),
                ) {
                    // Page-Top-Only Topic Recommendation Pills (scrolls cleanly out of view, never pops out mid-scroll!)
                    item(key = "column_top_controls") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Minimal Single-Row 「全部来源 ⌄」 Trigger — SHOWN STRICTLY ONLY inside 「其他」 channel!
                            if (isOtherChannel) {
                                val filterLabel = remember(selectedOtherPlatforms) {
                                    when {
                                        selectedOtherPlatforms.isEmpty() -> "全部来源"
                                        selectedOtherPlatforms.size == 1 -> selectedOtherPlatforms.first().displayName
                                        else -> "${selectedOtherPlatforms.first().displayName} 等${selectedOtherPlatforms.size}个来源"
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 10.dp, top = 4.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .pressableScale(0.97f)
                                            .clip(RoundedCornerShape(50))
                                            .background(if (selectedOtherPlatforms.isNotEmpty()) palette.accentSoft else palette.bgElevated)
                                            .border(
                                                width = if (selectedOtherPlatforms.isNotEmpty()) 0.9.dp else 0.5.dp,
                                                color = if (selectedOtherPlatforms.isNotEmpty()) palette.accent.copy(alpha = 0.5f) else palette.divider,
                                                shape = RoundedCornerShape(50),
                                            )
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                showOtherSourceSheet = true
                                            }
                                            .padding(start = 12.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = filterLabel,
                                            fontSize = 12.2.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selectedOtherPlatforms.isNotEmpty()) palette.accent else palette.textPrimary,
                                            maxLines = 1,
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "选择来源",
                                            tint = if (selectedOtherPlatforms.isNotEmpty()) palette.accent else palette.textSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(palette.bgElevated)
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onOpenLocalBookmarks()
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.BookmarkBorder,
                                                contentDescription = "本地收藏",
                                                tint = palette.textSecondary,
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(palette.bgElevated)
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onOpenSourceManager()
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tune,
                                                contentDescription = "来源管理",
                                                tint = palette.textSecondary,
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(
                                color = if (palette.isComicCard) palette.comicBorder else if (palette.isDark) palette.divider else Color(0xFFF0F2F5),
                                thickness = 0.7.dp,
                            )
                        }
                    }

                    if (isLoading && activeItemCount == 0) {
                        item(key = "initial_loading") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 96.dp, bottom = 48.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                WhiteCardRefreshLoader(badgeSize = 44.dp, iconSize = 24.dp)
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = if (activeSearchQuery.isNotBlank()) {
                                        "正在检索「$activeSearchQuery」优质图文…"
                                    } else if (isOtherChannel) {
                                        val loadingLabel = when {
                                            selectedOtherPlatforms.isEmpty() -> "全部第三方"
                                            selectedOtherPlatforms.size == 1 -> selectedOtherPlatforms.first().displayName
                                            else -> "所选 ${selectedOtherPlatforms.size} 个来源"
                                        }
                                        "正在聚合${loadingLabel}精选图文内容…"
                                    } else {
                                        "正在加载 B 站精选图文专栏…"
                                    },
                                    fontSize = 13.sp,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                    } else if (activeItemCount == 0) {
                        item(key = "empty_state") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 32.dp, vertical = 72.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = summaryHint.ifBlank {
                                        if (isOtherChannel) "暂无匹配的第三方内容，试试下拉刷新或切换平台"
                                        else "暂无更多 B 站图文，试试下拉刷新"
                                    },
                                    fontSize = 14.sp,
                                    color = palette.textSecondary,
                                )
                                Spacer(Modifier.height(14.dp))
                                Box(
                                    modifier = Modifier
                                        .pressableScale()
                                        .clip(RoundedCornerShape(50))
                                        .background(palette.accentFill)
                                        .clickable(onClick = if (activeSearchQuery.isNotBlank()) onClearSearch else onRefresh)
                                        .padding(horizontal = 18.dp, vertical = 9.dp),
                                ) {
                                    Text(
                                        text = if (activeSearchQuery.isNotBlank()) "返回推荐流" else "重新加载",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.onAccentFill,
                                    )
                                }
                            }
                        }
                    } else {
                        // Subtle status hint bar when searching or showing offline fallback
                        if (summaryHint.isNotBlank() && (usedAi || activeSearchQuery.isNotBlank() || summaryHint.contains("离线"))) {
                            item(key = "summary_hint") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.accentSoft.copy(alpha = if (palette.isDark) 0.45f else 0.65f))
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = com.bilipure.music.ui.components.DeepSeekIcons.Whale,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(13.5.dp),
                                    )
                                    Text(
                                        text = summaryHint,
                                        fontSize = 11.8.sp,
                                        lineHeight = 16.sp,
                                        color = if (palette.isDark) palette.textPrimary else palette.roseChipText,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (activeSearchQuery.isNotBlank()) {
                                        Text(
                                            text = "返回推荐",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.accent,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(palette.bgSurface)
                                                .clickable(onClick = onClearSearch)
                                                .padding(horizontal = 7.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                            }
                        }

                        if (isOtherChannel) {
                            items(
                                items = otherFeedItems,
                                key = { it.globalId },
                                contentType = { it.resolveCardLayout() },
                            ) { feedItem ->
                                UnifiedFeedCard(
                                    item = feedItem,
                                    onClick = { onOpenFeedItem(feedItem) },
                                    onCommentClick = { onOpenFeedComments(feedItem) },
                                    onLikeClick = { onToggleFeedLike(feedItem) },
                                    onBookmarkClick = { onToggleFeedBookmark(feedItem) },
                                    onOpenAnimeHub = onOpenAnimeHub,
                                    onMoreClick = { feedbackTargetOther = feedItem },
                                )
                                HorizontalDivider(
                                    color = if (palette.isComicCard) palette.comicBorder else if (palette.isDark) palette.divider else Color(0xFFF5F7FA),
                                    thickness = if (palette.isComicCard) 1.6.dp else 3.5.dp,
                                )
                            }
                        } else {
                            items(
                                items = biliArticles,
                                key = { "bili_${it.canonicalRecId}" },
                                contentType = { "bili_img_${it.imageUrls.size.coerceAtMost(3)}" },
                            ) { article ->
                                val isDynamicsFeed = selectedTopic == ArticleTopicTab.DYNAMICS
                                if (isDynamicsFeed) {
                                    FollowingPost(article,
                                        open = { if (article.dynamicBvid.isNotBlank()) onOpenDynamicVideo(article) else onOpenBiliArticle(article) },
                                        author = { if (article.authorMid > 0) onOpenAuthorProfile(article.authorMid) },
                                        comments = { onOpenBiliComments(article) },
                                        like = { onToggleBiliLike(article) },
                                        more = { feedbackTargetBili = article })
                                } else HeyboxStyleArticleCard(
                                    article = article,
                                    usedAi = usedAi,
                                    onClick = { onOpenBiliArticle(article) },
                                    onAuthorClick = {
                                        if (article.authorMid > 0L) onOpenAuthorProfile(article.authorMid)
                                    },
                                    onCommentClick = { onOpenBiliComments(article) },
                                    onLikeClick = { onToggleBiliLike(article) },
                                    onMoreClick = { feedbackTargetBili = article },
                                )
                                HorizontalDivider(
                                    color = if (palette.isComicCard) palette.comicBorder else if (palette.isDark) palette.divider else Color(0xFFF2F4F8),
                                    thickness = if (palette.isComicCard) 1.6.dp else if (isDynamicsFeed) 6.dp else 3.5.dp,
                                )
                            }
                        }

                        // Seamless infinite-scroll footer (auto-loads 15 new posts when scrolling down!)
                        item(key = "infinite_footer") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                when {
                                    isLoadingMore -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            SpinningRefreshArrow(
                                                spinning = true,
                                                iconSize = 16.dp,
                                                tint = palette.accent,
                                            )
                                            Text(
                                                text = "正在持续加载更多精选内容…",
                                                fontSize = 12.5.sp,
                                                color = palette.textSecondary,
                                            )
                                        }
                                    }
                                    hasMoreArticles -> {
                                        Text(
                                            text = "继续下滑加载更多",
                                            fontSize = 12.sp,
                                            color = palette.textMuted.copy(alpha = 0.72f),
                                        )
                                    }
                                    else -> {
                                        Text(
                                            text = "已经到底啦 · 下拉刷新发现新内容",
                                            fontSize = 12.sp,
                                            color = palette.textMuted.copy(alpha = 0.78f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Compact GPU-composited floating refresh indicator directly below the category bar (zero jump!)
                if (pullSpaceDp > 0.5.dp) {
                    val reveal = (pullSpaceDp.value / 44f).coerceIn(0f, 1f)
                    val badgeScale = 0.72f + 0.28f * reveal
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = headerOffsetDp + 6.dp)
                            .graphicsLayer {
                                alpha = reveal
                                scaleX = badgeScale
                                scaleY = badgeScale
                                translationY = ((pullSpaceDp.toPx() - 42.dp.toPx()) * 0.5f).coerceAtLeast(0f)
                            }
                            .size(34.dp)
                            .shadow(
                                elevation = if (palette.isDark) 0.dp else 3.dp,
                                shape = CircleShape,
                                ambientColor = Color(0x14111216),
                                spotColor = Color(0x0E111216),
                            )
                            .clip(CircleShape)
                            .background(palette.bgSurface)
                            .border(
                                0.6.dp,
                                if (palette.isDark) palette.glassBorder else Color(0x10111216),
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "下拉刷新",
                            tint = palette.accent,
                            modifier = Modifier
                                .size(19.dp)
                                .graphicsLayer {
                                    rotationZ = iconRotation.value
                                },
                        )
                    }
                }
            }
        }
    }

    if (embeddedInVideoPager) {
        // Floating translucent 2nd bar matching the Video Recommend header glass (`Color(0x88000000)`),
        // gliding up seamlessly when the upper nav bar hides on scroll down!
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topContentPadding)
                .fillMaxWidth()
                .background(Color(0x88000000)),
        ) {
            categoryBarContent()
            HorizontalDivider(color = Color(0x1CFFFFFF), thickness = 0.5.dp)
        }
    }
    }

    // Bottom Half-Sheet for 「其他」 Channel Source Filtering (All / Single / Multi-Select / Enable-Disable)
    if (showOtherSourceSheet && isOtherChannel) {
        val statusByPlat = remember(sourceStatuses) { sourceStatuses.associateBy { it.platform } }
        ModalBottomSheet(
            onDismissRequest = { showOtherSourceSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
            containerColor = palette.bgSurface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "筛选信息来源",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "点击名称单选 · 勾选复选框多选 · 右侧开关可停用指定来源",
                            fontSize = 11.5.sp,
                            color = palette.textMuted,
                        )
                    }
                    Text(
                        text = "全部选择",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                onUpdateOtherPlatforms(emptySet())
                                showOtherSourceSheet = false
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }

                // All Sources (综合推荐) Row
                val isAllSelected = selectedOtherPlatforms.isEmpty()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isAllSelected) palette.accentSoft else palette.bgElevated)
                        .border(
                            width = if (isAllSelected) 1.dp else 0.5.dp,
                            color = if (isAllSelected) palette.accent.copy(alpha = 0.5f) else palette.divider,
                            shape = RoundedCornerShape(14.dp),
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdateOtherPlatforms(emptySet())
                            showOtherSourceSheet = false
                        }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "全部来源",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isAllSelected) palette.accent else palette.textPrimary,
                        )
                        Text(
                            text = "综合推荐所有已启用的第三方平台内容",
                            fontSize = 11.5.sp,
                            color = palette.textMuted,
                        )
                    }
                    if (isAllSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "已选全部来源",
                            tint = palette.accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Individual 7 Third-Party Sources
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FeedPlatform.thirdPartyPlatforms.forEach { plat ->
                        val enabled = plat.id in enabledPlatformIds
                        val isMultiChecked = selectedOtherPlatforms.contains(plat)
                        val st = statusByPlat[plat]
                        val statusHint = when {
                            !enabled -> "已关闭"
                            st != null && st.cachedCount > 0 -> "本地储备 ${st.cachedCount} 条"
                            else -> "已启用"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isMultiChecked && enabled) palette.accentSoft.copy(alpha = 0.65f) else palette.bgElevated.copy(alpha = if (enabled) 0.72f else 0.35f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            // Multi-select checkbox
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = enabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val next = selectedOtherPlatforms.toMutableSet()
                                        if (plat in next) next.remove(plat) else next.add(plat)
                                        onUpdateOtherPlatforms(next)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isMultiChecked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                    contentDescription = "多选 ${plat.displayName}",
                                    tint = when {
                                        !enabled -> palette.textMuted.copy(alpha = 0.4f)
                                        isMultiChecked -> palette.accent
                                        else -> palette.textSecondary
                                    },
                                    modifier = Modifier.size(20.dp),
                                )
                            }

                            // Row body: tap to single-select this platform immediately
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(enabled = enabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onUpdateOtherPlatforms(setOf(plat))
                                        showOtherSourceSheet = false
                                    }
                                    .padding(vertical = 4.dp),
                            ) {
                                Text(
                                    text = plat.displayName,
                                    fontSize = 13.8.sp,
                                    fontWeight = if (isMultiChecked) FontWeight.Bold else FontWeight.Medium,
                                    color = if (enabled) palette.textPrimary else palette.textMuted,
                                )
                                Text(
                                    text = statusHint,
                                    fontSize = 11.sp,
                                    color = palette.textMuted,
                                )
                            }

                            // Right toggle switch: enable or disable this source completely
                            Switch(
                                checked = enabled,
                                onCheckedChange = { checked ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleThirdPartyPlatformEnabled(plat, checked)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = palette.onAccentFill,
                                    checkedTrackColor = palette.accentFill,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    // Restored Full Bilibili Feedback Sheet (for pure Bilibili channels!)
    val targetBili = feedbackTargetBili
    if (targetBili != null) {
        ArticleFeedbackSheet(
            article = targetBili,
            feedbackProfile = feedbackProfile,
            onDismiss = { feedbackTargetBili = null },
            onSubmit = { hideCard, likedTags, likedAuthors, dislikedTags, dislikedAuthors, reasons, mutedKw ->
                onSubmitBiliFeedback(targetBili, hideCard, likedTags, likedAuthors, dislikedTags, dislikedAuthors, reasons, mutedKw)
                feedbackTargetBili = null
            },
            onRemoveFeedbackItem = onRemoveFeedbackItem,
            onClearFeedbackProfile = onClearFeedbackProfile,
        )
    }

    // Third-Party Platform Feedback Sheet (strictly for 「其他」 channel!)
    val targetForFeedback = feedbackTargetOther
    if (targetForFeedback != null) {
        MultiPlatformFeedbackSheet(
            item = targetForFeedback,
            onDismiss = { feedbackTargetOther = null },
            onLikeSimilar = { tag ->
                onSubmitFeedFeedback(targetForFeedback, false, listOf(tag), emptyList(), emptyList(), emptyList(), emptyList(), null, null, null)
            },
            onDislikeItem = {
                onSubmitFeedFeedback(targetForFeedback, true, emptyList(), emptyList(), emptyList(), emptyList(), listOf("不感兴趣"), null, null, null)
            },
            onDislikeTopic = { tag ->
                onSubmitFeedFeedback(targetForFeedback, true, emptyList(), emptyList(), listOf(tag), emptyList(), emptyList(), null, null, null)
            },
            onBlockAuthor = { author ->
                onSubmitFeedFeedback(targetForFeedback, true, emptyList(), emptyList(), emptyList(), listOf(author), emptyList(), null, null, null)
            },
            onReducePlatform = { plat ->
                onSubmitFeedFeedback(targetForFeedback, false, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), null, plat, null)
            },
            onDisablePlatform = { plat ->
                onSubmitFeedFeedback(targetForFeedback, true, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), null, null, plat)
            },
            onSubmitContentReasons = { reasons ->
                onSubmitFeedFeedback(targetForFeedback, true, emptyList(), emptyList(), emptyList(), emptyList(), reasons, null, null, null)
            },
            onMuteKeyword = { keyword ->
                onSubmitFeedFeedback(targetForFeedback, true, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), keyword, null, null)
            },
            onToggleBookmark = { onToggleFeedBookmark(targetForFeedback) },
            onOpenOriginal = {
                if (targetForFeedback.originalUrl.isNotBlank()) {
                    onOpenFeedItem(targetForFeedback)
                }
            },
        )
    }
}

/**
 * Heybox (小黑盒) community-feed style card:
 * - Row 1: Compact circular avatar + Author name + sleek badge + subtle `···` (open in Bilibili)
 * - Row 2: Crisp bold 16.5sp title
 * - Row 3: Clean 2-line body excerpt (no `[图片]` noise)
 * - Row 4: Compact 1-image square / 2-image pair / 3-image square strip
 * - Row 5: Bottom category chip + warm milestone/AI badge (left) & Comment + Like counters (right)
 */
@Composable
internal fun HeyboxStyleArticleCard(
    article: BiliArticleItem,
    usedAi: Boolean,
    onClick: () -> Unit,
    onAuthorClick: () -> Unit = {},
    onCommentClick: () -> Unit,
    onLikeClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val face = postFace(article)
    var hiddenCover by remember(article.id, article.coverUrl, article.imageUrls) { mutableStateOf(false) }
    val displayImages = if (hiddenCover) emptyList() else rememberCleanArticleImages(article)
    val relTime = remember(article.publishTimeSec) { formatRelativeFeedTime(article.publishTimeSec) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 10.dp),
    ) {
        // Row 1: Author Avatar (with Pendant + Official V Badge, clickable to UP profile!) + Name + Lv.X + Publish Time + More (`···`)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = article.authorMid > 0L) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onAuthorClick()
                    },
            ) {
                BiliAuthorAvatarWithFrame(
                    avatarUrl = face,
                    pendantUrl = article.authorPendantUrl,
                    officialType = article.authorOfficialType,
                    fallbackInitial = article.authorName.take(1).ifBlank { "B" },
                    avatarSize = 22.dp,
                )
                Text(
                    text = article.authorName.ifBlank { "B站专栏作者" },
                    fontSize = 11.8.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (article.authorLevel > 0) {
                    BiliLevelBadge(level = article.authorLevel)
                }
                if (relTime.isNotBlank()) {
                    Text(
                        text = "· $relTime",
                        fontSize = 10.5.sp,
                        color = palette.textMuted.copy(alpha = 0.82f),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "偏好反馈与更多",
                tint = palette.textMuted.copy(alpha = 0.72f),
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onMoreClick()
                    }
                    .padding(1.5.dp),
            )
        }

        // Row 2: Crisp Bold Title (deep ink contrast)
        Spacer(Modifier.height(5.dp))
        Text(
            text = article.title,
            fontSize = 14.4.sp,
            lineHeight = 19.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (palette.isDark) palette.textPrimary else Color(0xFF14161A),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        val preview = remember(article.title, article.summary, article.fullBodyText) {
            article.fullBodyText.ifBlank { article.summary }.take(1200).replace("[图片]", "").trim().removePrefix(article.title.trim()).trimStart()
                .replace(Regex("\\s+"), " ")
        }
        if (preview.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = preview,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = palette.textSecondary,
                maxLines = if (displayImages.isEmpty()) 5 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (displayImages.isNotEmpty()) {
            Spacer(Modifier.height(7.dp))
            when (displayImages.size) {
                1 -> {
                    val req = remember(displayImages[0]) {
                        ImageRequest.Builder(context)
                            .data(displayImages[0])
                            .allowHardware(false)
                            .size(480, 480)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = req,
                        contentDescription = article.title,
                        onSuccess = { state ->
                            if (!article.isDynamic && isTextBanner(state.result.drawable)) hiddenCover = true
                        },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 124.dp, height = 124.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.bgElevated),
                    )
                }
                2 -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        displayImages.forEach { imgUrl ->
                            val req = remember(imgUrl) {
                                ImageRequest.Builder(context)
                                    .data(imgUrl)
                                    .size(420, 420)
                                    .crossfade(false)
                                    .build()
                            }
                            AsyncImage(
                                model = req,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 110.dp, height = 110.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.bgElevated),
                            )
                        }
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        displayImages.take(3).forEachIndexed { idx, imgUrl ->
                            val req = remember(imgUrl) {
                                ImageRequest.Builder(context)
                                    .data(imgUrl)
                                    .size(360, 360)
                                    .crossfade(false)
                                    .build()
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(96.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.bgElevated),
                            ) {
                                AsyncImage(
                                    model = req,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (idx == 2 && displayImages.size > 3) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(4.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Color(0x99000000))
                                            .padding(horizontal = 4.5.dp, vertical = 1.dp),
                                    ) {
                                        Text(
                                            text = "+${displayImages.size - 3}",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Row 5: Bottom Topic/Heat Pills (left) + Comment & Interactive Like Counts (right)
        Spacer(Modifier.height(7.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.5.dp),
                verticalArrangement = Arrangement.spacedBy(3.5.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            ) {
                val topicLabel = article.aiTag.ifBlank { article.categoryName.ifBlank { "专栏" } }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.softPillBg)
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.5.dp)
                            .clip(RoundedCornerShape(2.5.dp))
                            .background(palette.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tag,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(7.5.dp),
                        )
                    }
                    Text(
                        text = topicLabel,
                        fontSize = 9.5.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                if (article.viewCount > 0L) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(palette.softPillBg)
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = null,
                            tint = palette.textMuted.copy(alpha = 0.85f),
                            modifier = Modifier.size(9.5.dp),
                        )
                        Text(
                            text = "${Formatters.formatPlayCount(article.viewCount)}阅读",
                            fontSize = 9.5.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.textSecondary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                val milestoneLabel = buildHeyboxHeatBadge(article)
                if (milestoneLabel.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (palette.isDark) Color(0xFF3A2C1D) else Color(0xFFFFF4E6))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = milestoneLabel,
                            fontSize = 9.5.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (palette.isDark) Color(0xFFFBBF77) else Color(0xFFD97706),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCommentClick()
                        }
                        .padding(horizontal = 3.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChatBubble,
                        contentDescription = "查看评论",
                        tint = palette.textMuted.copy(alpha = 0.72f),
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = formatCompactCount(article.replyCount),
                        fontSize = 12.sp,
                        color = palette.textMuted,
                    )
                }

                Row(
                    modifier = Modifier
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            onClick = onLikeClick,
                        )
                        .padding(horizontal = 3.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BiliLikeBurstIcon(
                        liked = article.isLiked,
                        activeIcon = Icons.Rounded.ThumbUp,
                        inactiveIcon = Icons.Outlined.ThumbUp,
                        activeTint = palette.accent,
                        inactiveTint = palette.textMuted.copy(alpha = 0.78f),
                        contentDescription = "点赞",
                        iconSize = 14.5.dp,
                        itemKey = article.id,
                        tiltDegrees = -20f,
                    )
                    AnimatedLikeCountText(
                        count = article.likeCount,
                        displayText = formatCompactCount(article.likeCount),
                        fontSize = 12.sp,
                        fontWeight = if (article.isLiked) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (article.isLiked) palette.accent else palette.textMuted,
                    )
                }
            }
        }
    }
}

private val CONTENT_FEEDBACK_REASONS = listOf(
    "软文广告", "标题党",
    "不实炒作", "AI生成",
    "内容低俗", "分区错误",
    "内容质量差", "内容不适",
)

/**
 * Heybox-inspired AI Taste Calibration & Feedback Bottom Sheet:
 * - Positive feedback: 喜欢同类帖子 / 多推该作者 (feeds directly into DeepSeek AI curation & recall!)
 * - Negative feedback: 不感兴趣 (分区/标签/作者) + 8 Content Feedback Reasons + Keyword Blocking
 * - Manage saved AI preferences & blocked keywords inline
 * - Bottom-left 「举报」 + full-width 「提交」
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ArticleFeedbackSheet(
    article: BiliArticleItem,
    feedbackProfile: ArticleFeedbackProfile,
    onDismiss: () -> Unit,
    onSubmit: (
        hideCard: Boolean,
        likedTags: List<String>,
        likedAuthors: List<String>,
        dislikedTags: List<String>,
        dislikedAuthors: List<String>,
        reasons: List<String>,
        mutedKeyword: String?,
    ) -> Unit,
    onRemoveFeedbackItem: (
        likedTag: String?,
        dislikedTag: String?,
        dislikedAuthor: String?,
        mutedKeyword: String?,
    ) -> Unit,
    onClearFeedbackProfile: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val primaryTag = article.aiTag.ifBlank { article.categoryName.ifBlank { "同类图文" } }
    val categoryLabel = article.categoryName.ifBlank { "该分区" }
    val authorLabel = article.authorName.ifBlank { "该作者" }

    val selectedLikedTags = remember(article.id) { mutableStateListOf<String>() }
    var likeAuthor by remember(article.id) { mutableStateOf(false) }

    val selectedDislikedTags = remember(article.id) { mutableStateListOf<String>() }
    var dislikeAuthor by remember(article.id) { mutableStateOf(false) }
    val selectedReasons = remember(article.id) { mutableStateListOf<String>() }
    var customMutedKeyword by remember(article.id) { mutableStateOf("") }

    val hasSelection = selectedLikedTags.isNotEmpty() ||
        likeAuthor ||
        selectedDislikedTags.isNotEmpty() ||
        dislikeAuthor ||
        selectedReasons.isNotEmpty() ||
        customMutedKeyword.isNotBlank()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (palette.isDark) palette.bgSurface else Color.White,
        contentColor = palette.textPrimary,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Optional Recommendation Reason Banner
            if (article.aiReason.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.accentSoft.copy(alpha = if (palette.isDark) 0.45f else 0.7f))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(com.bilipure.music.ui.components.DeepSeekIcons.Whale, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                    Column {
                        Text("推荐原因", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = palette.accent)
                        Text(article.aiReason, fontSize = 12.5.sp, color = palette.textPrimary)
                    }
                }
            }

            // Section 1: 喜欢同类内容（AI 将多推荐）
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "喜欢此类内容",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "（AI 将增加同类推荐）",
                        fontSize = 12.sp,
                        color = palette.textMuted,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val likeTagSelected = primaryTag in selectedLikedTags
                    FeedbackOptionTile(
                        label = "喜欢同类：$primaryTag",
                        selected = likeTagSelected,
                        isPositive = true,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (likeTagSelected) selectedLikedTags.remove(primaryTag)
                            else {
                                selectedLikedTags.add(primaryTag)
                                selectedDislikedTags.remove(primaryTag)
                            }
                        },
                    )
                    FeedbackOptionTile(
                        label = "多推作者：$authorLabel",
                        selected = likeAuthor,
                        isPositive = true,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            likeAuthor = !likeAuthor
                            if (likeAuthor) dislikeAuthor = false
                        },
                    )
                }
            }

            // Section 2: 不感兴趣（选择后将减少相似推荐）
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "不感兴趣",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "（选择后将减少相似推荐）",
                        fontSize = 12.sp,
                        color = palette.textMuted,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val disCat = categoryLabel in selectedDislikedTags
                    FeedbackOptionTile(
                        label = "不喜欢分区：$categoryLabel",
                        selected = disCat,
                        isPositive = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (disCat) selectedDislikedTags.remove(categoryLabel)
                            else {
                                selectedDislikedTags.add(categoryLabel)
                                selectedLikedTags.remove(categoryLabel)
                            }
                        },
                    )
                    val secondTag = if (primaryTag != categoryLabel) primaryTag else ""
                    if (secondTag.isNotBlank()) {
                        val disTag = secondTag in selectedDislikedTags
                        FeedbackOptionTile(
                            label = "不喜欢同类：$secondTag",
                            selected = disTag,
                            isPositive = false,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (disTag) selectedDislikedTags.remove(secondTag)
                                else {
                                    selectedDislikedTags.add(secondTag)
                                    selectedLikedTags.remove(secondTag)
                                }
                            },
                        )
                    } else {
                        FeedbackOptionTile(
                            label = "不喜欢作者：$authorLabel",
                            selected = dislikeAuthor,
                            isPositive = false,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                dislikeAuthor = !dislikeAuthor
                                if (dislikeAuthor) likeAuthor = false
                            },
                        )
                    }
                }

                if (primaryTag != categoryLabel) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FeedbackOptionTile(
                            label = "不喜欢作者：$authorLabel",
                            selected = dislikeAuthor,
                            isPositive = false,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                dislikeAuthor = !dislikeAuthor
                                if (dislikeAuthor) likeAuthor = false
                            },
                        )
                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            // Section 3: 内容反馈 (exact 2x4 Heybox grid)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "内容反馈",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                CONTENT_FEEDBACK_REASONS.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { reason ->
                            val active = reason in selectedReasons
                            FeedbackOptionTile(
                                label = reason,
                                selected = active,
                                isPositive = false,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (active) selectedReasons.remove(reason) else selectedReasons.add(reason)
                                },
                            )
                        }
                    }
                }
            }

            // Section 4: 手动输入屏蔽关键词 + 已保存偏好芯片管理
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "屏蔽关键词",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.bgElevated)
                        .border(0.7.dp, palette.divider, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (customMutedKeyword.isEmpty()) {
                        Text(
                            text = "输入不想看到的词（例如「抽卡」「某游戏名」）",
                            fontSize = 12.sp,
                            color = palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = customMutedKeyword,
                        onValueChange = { customMutedKeyword = it.take(24) },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 13.sp, color = palette.textPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (feedbackProfile.mutedKeywords.isNotEmpty() || feedbackProfile.dislikedAuthors.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        feedbackProfile.mutedKeywords.take(8).forEach { kw ->
                            RemovablePrefChip(
                                label = "词：$kw",
                                isPositive = false,
                                onRemove = { onRemoveFeedbackItem(null, null, null, kw) },
                            )
                        }
                        feedbackProfile.dislikedAuthors.take(6).forEach { auth ->
                            RemovablePrefChip(
                                label = "屏蔽：$auth",
                                isPositive = false,
                                onRemove = { onRemoveFeedbackItem(null, null, auth, null) },
                            )
                        }
                    }
                }
            }

            // Bottom Row: Left ⚠ 举报 + Right Full-Width 「提交」
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSubmit(
                                true,
                                emptyList(),
                                emptyList(),
                                listOfNotNull(article.categoryName.takeIf { it.isNotBlank() }),
                                emptyList(),
                                listOf("举报不良内容"),
                                null,
                            )
                            Toast.makeText(context, "已屏蔽该帖子并通知 AI 规避，可前往 B 站提交官方举报", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ReportProblem,
                        contentDescription = "举报",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(21.dp),
                    )
                    Text(
                        text = "举报",
                        fontSize = 11.sp,
                        color = palette.textSecondary,
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .pressableScale()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (hasSelection) palette.accentFill else palette.bgElevated)
                        .clickable(enabled = hasSelection) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val trimmedKw = customMutedKeyword.trim().takeIf { it.isNotBlank() }
                            val isNegative = selectedDislikedTags.isNotEmpty() ||
                                dislikeAuthor ||
                                selectedReasons.isNotEmpty() ||
                                trimmedKw != null
                            onSubmit(
                                isNegative,
                                selectedLikedTags.toList(),
                                if (likeAuthor && article.authorName.isNotBlank()) listOf(article.authorName) else emptyList(),
                                selectedDislikedTags.toList(),
                                if (dislikeAuthor && article.authorName.isNotBlank()) listOf(article.authorName) else emptyList(),
                                selectedReasons.toList(),
                                trimmedKw,
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "提交",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (hasSelection) palette.onAccentFill else palette.textMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedbackOptionTile(
    label: String,
    selected: Boolean,
    isPositive: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val bg = when {
        selected && isPositive -> palette.accentSoft
        selected -> if (palette.isDark) Color(0xFF2B1D3D) else Color(0xFF1F222A)
        else -> palette.bgElevated
    }
    val fg = when {
        selected && isPositive -> palette.accent
        selected -> Color.White
        else -> palette.textPrimary
    }
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(
                width = if (selected && isPositive) 0.9.dp else 0.dp,
                color = if (selected && isPositive) palette.accent.copy(alpha = 0.55f) else Color.Transparent,
                shape = RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RemovablePrefChip(
    label: String,
    isPositive: Boolean,
    onRemove: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (isPositive) palette.accentSoft else palette.bgSurface)
            .border(0.6.dp, palette.divider, RoundedCornerShape(50))
            .clickable(onClick = onRemove)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            color = if (isPositive) palette.accent else palette.textSecondary,
        )
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "删除",
            tint = palette.textMuted,
            modifier = Modifier.size(12.dp),
        )
    }
}

private fun rememberCleanArticleImages(article: BiliArticleItem): List<String> {
    val list = article.imageUrls
        .filter { it.isNotBlank() && !com.bilipure.music.core.posts.SocialPostClassifier.isAutoGeneratedBannerUrl(it) }
        .distinct()
    if (list.isNotEmpty()) return list
    return if (article.coverUrl.isNotBlank() && !com.bilipure.music.core.posts.SocialPostClassifier.isAutoGeneratedBannerUrl(article.coverUrl)) {
        listOf(article.coverUrl)
    } else {
        emptyList()
    }
}

internal fun buildHeyboxHeatBadge(article: BiliArticleItem): String {
    return when {
        article.favoriteCount >= 10_000L -> "${Formatters.formatPlayCount(article.favoriteCount)}收藏"
        article.favoriteCount >= 1_000L -> "${(article.favoriteCount / 1000L) * 1000}+收藏"
        article.favoriteCount >= 100L -> "${(article.favoriteCount / 100L) * 100}+收藏"
        else -> ""
    }
}

private fun formatCompactCount(count: Long): String {
    if (count <= 0L) return "0"
    return Formatters.formatPlayCount(count).ifBlank { count.toString() }
}

internal fun formatArticleDate(sec: Long): String {
    if (sec <= 0L) return ""
    return runCatching {
        SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(sec * 1000L))
    }.getOrDefault("")
}

/**
 * Authentic Bilibili author avatar with optional avatar pendant frame (头像框)
 * and official verification lightning badge (0 = 个人认证黄闪电, 1 = 机构/官方认证蓝闪电).
 */
@Composable
internal fun BiliAuthorAvatarWithFrame(
    avatarUrl: String,
    pendantUrl: String,
    officialType: Int,
    fallbackInitial: String,
    avatarSize: Dp = 24.dp,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val hasPendant = pendantUrl.isNotBlank()
    val hasBadge = officialType == 0 || officialType == 1
    // Authentic Bilibili pendant frame ratio (~1.62x of inner circular avatar)
    val frameSize = if (hasPendant) avatarSize * 1.62f else avatarSize
    val badgeSize = (avatarSize * 0.44f).coerceIn(10.dp, 15.dp)

    var loadFailed by remember(avatarUrl) { mutableStateOf(false) }
    Box(
        modifier = modifier.size(frameSize),
        contentAlignment = Alignment.Center,
    ) {
        if (avatarUrl.isNotBlank() && !loadFailed) {
            AsyncImage(
                model = remember(avatarUrl, avatarSize) {
                    ImageRequest.Builder(context)
                        .data(avatarUrl)
                        .size((avatarSize.value * context.resources.displayMetrics.density).toInt().coerceAtLeast(1))
                        .crossfade(false)
                        .build()
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                modifier = Modifier
                    .size(avatarSize)
                    .clip(CircleShape)
                    .background(palette.bgElevated),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(avatarSize)
                    .clip(CircleShape)
                    .background(palette.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = fallbackInitial.take(1).ifBlank { "B" },
                    fontSize = (avatarSize.value * 0.45f).sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.accent,
                )
            }
        }

        if (hasPendant) {
            AsyncImage(
                model = pendantUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(frameSize),
            )
        }

        if (hasBadge) {
            val badgeBg = if (officialType == 0) Color(0xFFFFB800) else Color(0xFF28A9FF)
            val borderCol = palette.feedPageBg
            val avatarHalf = avatarSize / 2f
            val cornerOffset = avatarHalf - badgeSize * 0.42f
            Box(
                modifier = Modifier
                    .offset(x = cornerOffset, y = cornerOffset)
                    .size(badgeSize)
                    .clip(CircleShape)
                    .background(borderCol)
                    .padding(0.9.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                // Crisp white Bilibili lightning bolt (小闪电)
                Canvas(modifier = Modifier.fillMaxSize().padding(1.6.dp)) {
                    val w = size.width
                    val h = size.height
                    val bolt = Path().apply {
                        moveTo(w * 0.60f, h * 0.04f)
                        lineTo(w * 0.16f, h * 0.54f)
                        lineTo(w * 0.48f, h * 0.54f)
                        lineTo(w * 0.36f, h * 0.96f)
                        lineTo(w * 0.84f, h * 0.44f)
                        lineTo(w * 0.52f, h * 0.44f)
                        close()
                    }
                    drawPath(path = bolt, color = Color.White)
                }
            }
        }
    }
}

// Bilibili's pale blue lined-paper summary card (old 2.65:1 AND new 1071x315 = 3.40:1 / cropped cards).
internal fun isTextBanner(drawable: android.graphics.drawable.Drawable): Boolean {
    val bmp = (drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: return false
    if (bmp.isRecycled || bmp.config == android.graphics.Bitmap.Config.HARDWARE ||
        bmp.width <= 0 || bmp.height <= 0 ||
        bmp.width.toFloat() / bmp.height !in 1.40f..3.65f) return false
    var paper = 0
    var inkRows = 0
    for (y in 1..36) {
        var ink = 0
        for (x in 1..32) {
            val pixel = bmp.getPixel(x * bmp.width / 46, y * bmp.height / 37)
            val red = android.graphics.Color.red(pixel)
            val green = android.graphics.Color.green(pixel)
            val blue = android.graphics.Color.blue(pixel)
            if (red in 188..232 && green in 218..249 && blue >= 243 &&
                green - red in 15..42 && blue - green in 6..28) paper++
            if (red < 177 && blue - red > 30 && green > red) ink++
        }
        if (ink >= 2) inkRows++
    }
    return paper >= 740 && inkRows >= 3
}

@Composable
internal fun postFace(article: BiliArticleItem): String {
    val app = LocalContext.current.applicationContext as? com.bilipure.music.BiliPureApp
    val initialFace = article.authorAvatar.ifBlank {
        app?.biliApi?.cachedAuthorFace(article.id, article.authorMid).orEmpty()
    }
    var face by remember(article.id, article.authorMid, initialFace) { mutableStateOf(initialFace) }
    if (face.isBlank() && app != null) {
        LaunchedEffect(article.id, article.authorMid) {
            try {
                val resolved = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    app.biliApi.resolveArticleFace(article)
                }
                if (resolved.isNotBlank()) face = resolved
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { /* Keep the initial on network errors. */ }
        }
    }
    return face
}

@Composable
private fun FollowingPost(post: BiliArticleItem, open: () -> Unit, author: () -> Unit,
                          comments: () -> Unit, like: () -> Unit, more: () -> Unit) {
    val p = LocalBiliPurePalette.current
    val context = LocalContext.current
    val video = post.dynamicBvid.isNotBlank()
    val body = post.fullBodyText.ifBlank { post.summary }.ifBlank { if (video) "" else post.title }
    val relTime = remember(post.publishTimeSec) { formatRelativeFeedTime(post.publishTimeSec) }
    val actionLabel = post.pubActionText.ifBlank {
        when {
            video -> "投稿了视频"
            post.isDynamic -> "发布了动态"
            else -> "投稿了专栏"
        }
    }
    val subtitleText = buildString {
        if (relTime.isNotBlank()) append(relTime)
        if (actionLabel.isNotBlank()) {
            if (isNotEmpty()) append(" · ")
            append(actionLabel)
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(p.bgSurface)
            .clickable(onClick = open),
    ) {
        // Row 1: Author avatar + pink/accent name + relative time & action + optional supplemental badge + More
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BiliAuthorAvatarWithFrame(
                avatarUrl = postFace(post),
                pendantUrl = post.authorPendantUrl,
                officialType = post.authorOfficialType,
                fallbackInitial = post.authorName.take(1).ifBlank { "B" },
                avatarSize = 40.dp,
                modifier = Modifier.clickable(enabled = post.authorMid > 0L, onClick = author),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = post.authorMid > 0L, onClick = author)
                    .padding(horizontal = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = post.authorName.ifBlank { "B站用户" },
                        color = p.accent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (post.isSupplementalDynamic) {
                        Text(
                            text = "往期推荐",
                            color = p.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(p.bgElevated)
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
                if (subtitleText.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitleText,
                        color = p.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "更多",
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = more)
                    .padding(8.dp),
                tint = p.textSecondary,
            )
        }

        // Row 2: Dynamic text above media (and distinct title for non-video posts)
        if (!video && post.title.isNotBlank() && !body.startsWith(post.title.removeSuffix("…"))) {
            Text(
                text = post.title,
                modifier = Modifier.padding(horizontal = 14.dp).padding(bottom = 4.dp),
                color = p.textPrimary,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 22.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (body.isNotBlank() && (!video || body != post.title)) {
            Text(
                text = body,
                modifier = Modifier.padding(horizontal = 14.dp).padding(bottom = 8.dp),
                color = p.textPrimary,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Row 3: Media (Bilibili full-width 16:9 video card with bottom stats, or 1/2/3-col image grid)
        if (video) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black),
            ) {
                AsyncImage(
                    model = post.coverUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "播放视频",
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(46.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        .padding(7.dp),
                    tint = Color.White,
                )
                val metaParts = buildList {
                    if (post.videoDurationText.isNotBlank()) add(post.videoDurationText)
                    if (post.viewCount > 0L) add("${Formatters.formatPlayCount(post.viewCount)}播放")
                    if (post.danmakuCount > 0L) add("${Formatters.formatPlayCount(post.danmakuCount)}弹幕")
                }
                if (metaParts.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomStart)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f)),
                                ),
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            metaParts.forEach { part ->
                                Text(
                                    text = part,
                                    color = Color.White.copy(alpha = 0.94f),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
            Text(
                text = post.title,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                color = p.textPrimary,
                lineHeight = 21.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            val photos = post.imageUrls.take(9)
            if (photos.isNotEmpty()) {
                val cols = when (photos.size) { 1 -> 1; 2, 4 -> 2; else -> 3 }
                photos.chunked(cols).forEach { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        row.forEach { url ->
                            AsyncImage(
                                model = url,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(if (cols == 1) 1.6f else 1f)
                                    .clip(RoundedCornerShape(if (cols == 1) 10.dp else 8.dp))
                                    .background(p.bgElevated),
                            )
                        }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        // Row 4: Bilibili-style bottom action bar (转发 / 评论 / 点赞)
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            val share = {
                val shareUrl = if (post.isDynamic) "https://t.bilibili.com/${post.dynamicId}" else "https://www.bilibili.com/read/cv${post.id}"
                val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_TEXT, shareUrl)
                }
                context.startActivity(android.content.Intent.createChooser(intent, "转发动态"))
            }
            val commentLabel = if (post.replyCount > 0L) Formatters.formatPlayCount(post.replyCount) else "评论"
            val likeLabel = if (post.likeCount > 0L) Formatters.formatPlayCount(post.likeCount) else "点赞"
            listOf(
                Triple(Icons.Rounded.Share, "转发", share),
                Triple(Icons.Outlined.ChatBubbleOutline, commentLabel, comments),
                Triple(if (post.isLiked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp, likeLabel, like),
            ).forEachIndexed { index, (icon, label, action) ->
                val color = if (index == 2 && post.isLiked) p.accent else p.textSecondary
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clickable(onClick = action),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, listOf("转发", "评论", "点赞")[index], Modifier.size(18.dp), tint = color)
                    Text(label, Modifier.padding(start = 5.dp), color = color, fontSize = 13.sp)
                }
            }
        }
    }
}
