package com.bilipure.music.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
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
import androidx.compose.material.icons.rounded.Visibility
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
import coil.compose.AsyncImage
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.BiliArticleItem
import com.bilipure.music.ui.components.AnimatedLikeCountText
import com.bilipure.music.ui.components.BiliLevelBadge
import com.bilipure.music.ui.components.BiliLikeBurstIcon
import com.bilipure.music.ui.components.SpinningRefreshArrow
import com.bilipure.music.ui.components.WhiteCardRefreshLoader
import com.bilipure.music.ui.theme.LocalBiliPurePalette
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
    articles: List<BiliArticleItem>,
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
    onSelectTopic: (ArticleTopicTab) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenArticle: (BiliArticleItem) -> Unit,
    onOpenArticleComments: (BiliArticleItem) -> Unit,
    onToggleArticleLike: (BiliArticleItem) -> Unit,
    onSubmitArticleFeedback: (
        article: BiliArticleItem,
        hideCard: Boolean,
        likedTags: List<String>,
        likedAuthors: List<String>,
        dislikedTags: List<String>,
        dislikedAuthors: List<String>,
        dislikedReasons: List<String>,
        mutedKeyword: String?,
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onRemoveFeedbackItem: (
        likedTag: String?,
        dislikedTag: String?,
        dislikedAuthor: String?,
        mutedKeyword: String?,
    ) -> Unit = { _, _, _, _ -> },
    onClearFeedbackProfile: () -> Unit = {},
    onOpenDeepSeekConfig: () -> Unit,
    onSwipeBackToHome: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val pullState = rememberPullToRefreshState()
    val listState = rememberLazyListState()
    val feedBg = if (palette.isDark) palette.bgCanvas else Color.White
    var showMoreTopics by remember { mutableStateOf(false) }
    var feedbackTargetArticle by remember { mutableStateOf<BiliArticleItem?>(null) }

    // Continuous infinite-scroll auto-load when user scrolls near the bottom (no manual button needed!)
    val currentIsLoading by rememberUpdatedState(isLoading)
    val currentIsLoadingMore by rememberUpdatedState(isLoadingMore)
    val currentHasMore by rememberUpdatedState(hasMoreArticles)
    val currentArticleCount by rememberUpdatedState(articles.size)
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
                total > 2 && lastVisible >= total - 4
            }
            .collect {
                if (!currentIsLoading && !currentIsLoadingMore && currentHasMore && currentArticleCount > 0) {
                    currentOnLoadMore()
                }
            }
    }

    // Unified Lite Music pull-to-refresh physics: real-time rotating pink arrow + silky spring whitespace
    val isPullRefreshing = isLoading && articles.isNotEmpty()
    val isScrolledDown by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8
        }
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
        isPullRefreshing -> 58.dp
        pullFraction > 0.01f -> {
            val raw = if (pullFraction <= 1f) {
                pullFraction * 66f
            } else {
                66f + (pullFraction - 1f) * 26f
            }
            raw.coerceAtMost(84f).dp
        }
        else -> 0.dp
    }
    val pullSpaceDp by animateDpAsState(
        targetValue = targetSpaceDp,
        animationSpec = if (!isPullRefreshing && pullFraction > 0.01f && !isScrolledDown) {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh)
        } else {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
        },
        label = "colPullSpaceDp",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(feedBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // 1. Pinned Minimal Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 14.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "B站专栏",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = palette.textPrimary,
                    letterSpacing = (-0.4).sp,
                )
                Row(
                    modifier = Modifier
                        .pressableScale()
                        .clip(RoundedCornerShape(50))
                        .background(if (hasDeepSeekKey) palette.accentSoft else palette.bgElevated)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenDeepSeekConfig()
                        }
                        .padding(horizontal = 8.dp, vertical = 3.5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = if (hasDeepSeekKey) palette.accent else palette.textMuted,
                        modifier = Modifier.size(11.5.dp),
                    )
                    Text(
                        text = if (hasDeepSeekKey) "DeepSeek" else "配置 AI",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (hasDeepSeekKey) palette.roseChipText else palette.textSecondary,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .pressableScale()
                        .clip(CircleShape)
                        .background(palette.bgElevated)
                        .clickable(enabled = !isLoading) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRefresh()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    SpinningRefreshArrow(
                        spinning = isLoading,
                        iconSize = 17.dp,
                        tint = palette.accent,
                        contentDescription = "刷新专栏",
                    )
                }

                // Top-right 「首页」 pill: smoothly scrolls back to the top of the Column feed (showing search & topic pills)
                Box(
                    modifier = Modifier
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
                        .padding(horizontal = 12.dp, vertical = 5.5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "首页",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                }
            }
        }

        // 2. Scrollable Feed with Unified Rotating Sakura-Pink Arrow Pull-To-Refresh
        PullToRefreshBox(
            isRefreshing = isPullRefreshing,
            onRefresh = onRefresh,
            state = pullState,
            indicator = {},
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Unified stationary white badge + real-time rotating pink arrow inside smooth spring whitespace
                if (pullSpaceDp > 0.5.dp) {
                    val reveal = (pullSpaceDp.value / 48f).coerceIn(0f, 1f)
                    val badgeScale = 0.72f + 0.28f * reveal
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(pullSpaceDp)
                            .clipToBounds(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .graphicsLayer {
                                    alpha = reveal
                                    scaleX = badgeScale
                                    scaleY = badgeScale
                                }
                                .size(36.dp)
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
                                    .size(20.dp)
                                    .graphicsLayer {
                                        rotationZ = iconRotation.value
                                    },
                            )
                        }
                    }
                }

                // Single LazyColumn where Search Bar + Recommendation Pills live strictly at the page top!
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = bottomBarClearance + 24.dp),
                ) {
                    // Page-Top-Only Search Bar + Topic Recommendation Pills (scrolls cleanly out of view, never pops out mid-scroll!)
                    item(key = "column_top_controls") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // DeepSeek Intelligent Search Bar
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(palette.bgElevated)
                                    .border(
                                        width = 0.7.dp,
                                        color = if (activeSearchQuery.isNotBlank()) palette.accent.copy(alpha = 0.45f) else Color.Transparent,
                                        shape = RoundedCornerShape(20.dp),
                                    )
                                    .padding(start = 12.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Icon(
                                    imageVector = if (hasDeepSeekKey) Icons.Rounded.AutoAwesome else Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = if (hasDeepSeekKey) "DeepSeek 检索 B 站高质图文…" else "搜索 B 站图文专栏…",
                                            fontSize = 13.sp,
                                            color = palette.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = onSearchQueryChange,
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            color = palette.textPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        cursorBrush = SolidColor(palette.accent),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(
                                            onSearch = {
                                                focusManager.clearFocus()
                                                if (searchQuery.isNotBlank()) onSubmitSearch(searchQuery)
                                            },
                                        ),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                if (searchQuery.isNotEmpty() || activeSearchQuery.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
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
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                }
                                if (searchQuery.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .pressableScale()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(palette.accentFill)
                                            .clickable {
                                                focusManager.clearFocus()
                                                onSubmitSearch(searchQuery)
                                            }
                                            .padding(horizontal = 11.dp, vertical = 5.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = if (hasDeepSeekKey) "AI 搜" else "搜索",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.onAccentFill,
                                        )
                                    }
                                }
                            }

                            // Broad-Interest Category Recommendation Pills + 「更多」 expandable 9-zone drawer
                            val visibleRowTabs = remember(selectedTopic) {
                                val base = ArticleTopicTab.primaryTabs
                                if (selectedTopic.isMoreCategory) base + selectedTopic else base
                            }
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(visibleRowTabs, key = { it.id }) { tab ->
                                    val selected = activeSearchQuery.isBlank() && tab == selectedTopic
                                    Box(
                                        modifier = Modifier
                                            .pressableScale()
                                            .clip(RoundedCornerShape(50))
                                            .background(if (selected) palette.accentFill else palette.bgElevated)
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                focusManager.clearFocus()
                                                showMoreTopics = false
                                                onSelectTopic(tab)
                                            }
                                            .padding(horizontal = 13.dp, vertical = 5.5.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = tab.label,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) palette.onAccentFill else palette.textSecondary,
                                        )
                                    }
                                }

                                // 「更多」 Pill to expand 9 additional official Bilibili column zones
                                item(key = "more_topics_pill") {
                                    Row(
                                        modifier = Modifier
                                            .pressableScale()
                                            .clip(RoundedCornerShape(50))
                                            .background(if (showMoreTopics) palette.accentSoft else palette.bgElevated)
                                            .border(
                                                width = 0.7.dp,
                                                color = if (showMoreTopics) palette.accent.copy(alpha = 0.45f) else palette.divider,
                                                shape = RoundedCornerShape(50),
                                            )
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                focusManager.clearFocus()
                                                showMoreTopics = !showMoreTopics
                                            }
                                            .padding(start = 12.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = if (showMoreTopics) "收起" else "更多",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (showMoreTopics) palette.accent else palette.textSecondary,
                                        )
                                        Icon(
                                            imageVector = if (showMoreTopics) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "展开更多分区",
                                            tint = if (showMoreTopics) palette.accent else palette.textSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }

                            // Expandable 3x3 Grid of 9 Additional Official Bilibili Categories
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
                                        .background(palette.bgElevated.copy(alpha = if (palette.isDark) 0.75f else 0.72f))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "更多 B 站专栏分区",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.textMuted,
                                        modifier = Modifier.padding(horizontal = 2.dp),
                                    )
                                    ArticleTopicTab.moreTabs.chunked(3).forEach { rowTabs ->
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
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(
                                color = if (palette.isDark) palette.divider else Color(0xFFF0F2F5),
                                thickness = 0.7.dp,
                            )
                        }
                    }

                    if (isLoading && articles.isEmpty()) {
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
                                        "DeepSeek 正在检索「$activeSearchQuery」优质图文…"
                                    } else if (hasDeepSeekKey) {
                                        "DeepSeek 正在精选 B 站高质图文专栏…"
                                    } else {
                                        "正在加载 B 站精选图文专栏…"
                                    },
                                    fontSize = 13.sp,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                    } else if (articles.isEmpty()) {
                        item(key = "empty_state") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 32.dp, vertical = 72.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = summaryHint.ifBlank { "暂无匹配的 B 站图文专栏" },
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
                        // Compact DeepSeek editorial bar when active search or AI summary is present
                        if (summaryHint.isNotBlank() && (usedAi || activeSearchQuery.isNotBlank())) {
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
                                        imageVector = Icons.Rounded.AutoAwesome,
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

                        items(articles, key = { it.id }) { article ->
                            HeyboxStyleArticleCard(
                                article = article,
                                usedAi = usedAi,
                                onClick = { onOpenArticle(article) },
                                onCommentClick = { onOpenArticleComments(article) },
                                onLikeClick = { onToggleArticleLike(article) },
                                onMoreClick = { feedbackTargetArticle = article },
                            )
                            HorizontalDivider(
                                color = if (palette.isDark) palette.divider.copy(alpha = 0.55f) else Color(0xFFF1F3F6),
                                thickness = 0.9.dp,
                            )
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
            }
        }
    }

    // Heybox-style AI Taste Feedback & Report Bottom Sheet (triggered by card's top-right `···`)
    val targetForFeedback = feedbackTargetArticle
    if (targetForFeedback != null) {
        ArticleFeedbackSheet(
            article = targetForFeedback,
            feedbackProfile = feedbackProfile,
            onDismiss = { feedbackTargetArticle = null },
            onSubmit = { hideCard, likedTags, likedAuthors, dislikedTags, dislikedAuthors, reasons, mutedKw ->
                feedbackTargetArticle = null
                onSubmitArticleFeedback(
                    targetForFeedback,
                    hideCard,
                    likedTags,
                    likedAuthors,
                    dislikedTags,
                    dislikedAuthors,
                    reasons,
                    mutedKw,
                )
            },
            onRemoveFeedbackItem = onRemoveFeedbackItem,
            onClearFeedbackProfile = onClearFeedbackProfile,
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
private fun HeyboxStyleArticleCard(
    article: BiliArticleItem,
    usedAi: Boolean,
    onClick: () -> Unit,
    onCommentClick: () -> Unit,
    onLikeClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val displayImages = rememberCleanArticleImages(article)
    val excerpt = article.summary
        .replace(Regex("(\\[图片\\]|【图片】|\\[图\\])"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .ifBlank { article.aiReason }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        // Row 1: Author Avatar + Name + User Level (Lv.X) + Reading Count + More (`···`)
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
                if (article.authorAvatar.isNotBlank()) {
                    AsyncImage(
                        model = article.authorAvatar,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(23.dp)
                            .clip(CircleShape)
                            .background(palette.bgElevated),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(23.dp)
                            .clip(CircleShape)
                            .background(palette.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = article.authorName.take(1).ifBlank { "B" },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.accent,
                        )
                    }
                }
                Text(
                    text = article.authorName.ifBlank { "B站专栏作者" },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (article.authorLevel > 0) {
                    BiliLevelBadge(level = article.authorLevel)
                }
                if (article.viewCount > 0L) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = null,
                            tint = palette.textMuted.copy(alpha = 0.78f),
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = "${Formatters.formatPlayCount(article.viewCount)}阅读",
                            fontSize = 11.sp,
                            color = palette.textMuted,
                            maxLines = 1,
                        )
                    }
                }
            }

            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "偏好反馈与更多",
                tint = palette.textMuted.copy(alpha = 0.72f),
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onMoreClick()
                    }
                    .padding(2.dp),
            )
        }

        // Row 2: Crisp Bold Title
        Spacer(Modifier.height(8.dp))
        Text(
            text = article.title,
            fontSize = 16.5.sp,
            lineHeight = 23.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        // Row 3: Clean Body Excerpt (2 lines max)
        if (excerpt.isNotBlank()) {
            Spacer(Modifier.height(5.dp))
            Text(
                text = excerpt,
                fontSize = 13.8.sp,
                lineHeight = 20.5.sp,
                color = palette.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Row 4: Heybox-Style Compact Image Grid (1 square, 2 side-by-side, or 3-column grid)
        if (displayImages.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            when (displayImages.size) {
                1 -> {
                    AsyncImage(
                        model = displayImages[0],
                        contentDescription = article.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 148.dp, height = 148.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.bgElevated),
                    )
                }
                2 -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        displayImages.forEach { imgUrl ->
                            AsyncImage(
                                model = imgUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 132.dp, height = 132.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.bgElevated),
                            )
                        }
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        displayImages.take(3).forEachIndexed { idx, imgUrl ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.bgElevated),
                            ) {
                                AsyncImage(
                                    model = imgUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (idx == 2 && displayImages.size > 3) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(5.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0x99000000))
                                            .padding(horizontal = 5.dp, vertical = 1.5.dp),
                                    ) {
                                        Text(
                                            text = "+${displayImages.size - 3}",
                                            fontSize = 10.sp,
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
        Spacer(Modifier.height(11.dp))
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
                val topicLabel = article.aiTag.ifBlank { article.categoryName.ifBlank { "专栏" } }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (palette.isDark) palette.bgElevated else Color(0xFFF3F5F8))
                        .padding(horizontal = 6.5.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(13.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(palette.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tag,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(9.5.dp),
                        )
                    }
                    Text(
                        text = topicLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                        maxLines = 1,
                    )
                }

                val milestoneLabel = buildHeyboxHeatBadge(article)
                if (milestoneLabel.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (palette.isDark) Color(0xFF3A2C1D) else Color(0xFFFFF4E6))
                            .padding(horizontal = 6.5.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = milestoneLabel,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (palette.isDark) Color(0xFFFBBF77) else Color(0xFFD97706),
                            maxLines = 1,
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
private fun ArticleFeedbackSheet(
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
    var mutedInput by remember(article.id) { mutableStateOf("") }
    var showManagePanel by remember(article.id) { mutableStateOf(false) }

    val hasSelection = selectedLikedTags.isNotEmpty() ||
        likeAuthor ||
        selectedDislikedTags.isNotEmpty() ||
        dislikeAuthor ||
        selectedReasons.isNotEmpty() ||
        mutedInput.isNotBlank()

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

            // Section 4: 关键词屏蔽 + 管理已屏蔽词条 >
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "关键词屏蔽",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showManagePanel = !showManagePanel }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (showManagePanel) "收起偏好管理" else "管理已屏蔽与 AI 偏好",
                            fontSize = 12.sp,
                            color = palette.textMuted,
                        )
                        Icon(
                            imageVector = if (showManagePanel) Icons.Rounded.KeyboardArrowUp else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.bgElevated)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (mutedInput.isEmpty()) {
                            Text(
                                text = "添加后，含关键词的内容将减少推荐",
                                fontSize = 13.sp,
                                color = palette.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = mutedInput,
                            onValueChange = { if (it.length <= 20) mutedInput = it },
                            singleLine = true,
                            textStyle = TextStyle(color = palette.textPrimary, fontSize = 13.5.sp),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(
                        text = "${mutedInput.length}/20",
                        fontSize = 11.5.sp,
                        color = palette.textMuted,
                    )
                }

                // Inline AI Preference & Blocked Keyword Manager
                AnimatedVisibility(visible = showManagePanel) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.bgElevated.copy(alpha = 0.7f))
                            .padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!feedbackProfile.hasAnyPreference) {
                            Text(
                                text = "暂未设置 AI 偏好或屏蔽词条",
                                fontSize = 12.sp,
                                color = palette.textMuted,
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                feedbackProfile.likedTags.forEach { tag ->
                                    RemovablePrefChip("喜欢:$tag", isPositive = true) {
                                        onRemoveFeedbackItem(tag, null, null, null)
                                    }
                                }
                                feedbackProfile.dislikedTags.forEach { tag ->
                                    RemovablePrefChip("少推:$tag", isPositive = false) {
                                        onRemoveFeedbackItem(null, tag, null, null)
                                    }
                                }
                                feedbackProfile.dislikedAuthors.forEach { au ->
                                    RemovablePrefChip("屏蔽UP:$au", isPositive = false) {
                                        onRemoveFeedbackItem(null, null, au, null)
                                    }
                                }
                                feedbackProfile.mutedKeywords.forEach { kw ->
                                    RemovablePrefChip("屏蔽词:$kw", isPositive = false) {
                                        onRemoveFeedbackItem(null, null, null, kw)
                                    }
                                }
                            }
                            Text(
                                text = "重置全部 AI 推荐偏好",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.danger,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        onClearFeedbackProfile()
                                        Toast.makeText(context, "已重置全部专栏 AI 偏好", Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(vertical = 2.dp),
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
                            val isNegative = selectedDislikedTags.isNotEmpty() ||
                                dislikeAuthor ||
                                selectedReasons.isNotEmpty() ||
                                mutedInput.isNotBlank()
                            onSubmit(
                                isNegative,
                                selectedLikedTags.toList(),
                                if (likeAuthor && article.authorName.isNotBlank()) listOf(article.authorName) else emptyList(),
                                selectedDislikedTags.toList(),
                                if (dislikeAuthor && article.authorName.isNotBlank()) listOf(article.authorName) else emptyList(),
                                selectedReasons.toList(),
                                mutedInput.trim().takeIf { it.isNotBlank() },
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
        selected -> if (palette.isDark) Color(0xFF3A2930) else Color(0xFF1F222A)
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
    val list = article.imageUrls.filter { it.isNotBlank() }.distinct()
    if (list.isNotEmpty()) return list
    return if (article.coverUrl.isNotBlank()) listOf(article.coverUrl) else emptyList()
}

private fun buildHeyboxHeatBadge(article: BiliArticleItem): String {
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
