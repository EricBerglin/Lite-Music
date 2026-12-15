package com.bilipure.music.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.BiliArticleItem
import com.bilipure.music.ui.components.SpinningRefreshArrow
import com.bilipure.music.ui.components.WhiteCardRefreshLoader
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import com.bilipure.music.ui.theme.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/**
 * Dedicated Post / Column Search Screen — mirrors the exact visual language of Song SearchScreen:
 * - Left elevated circular back button + right full-pill white search bar with magnifying glass & pink 「搜索」 pill
 * - Dedicated 「搜索历史」 chip row (with per-chip delete & clear-all)
 * - Soft-pink 「热门帖子直达」 quick topic chips
 * - Live Bilibili search suggestions while typing
 * - Seamless Heybox-style post result feed with infinite pagination
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArticleSearchScreen(
    api: BiliApiService,
    query: String,
    activeQuery: String,
    results: List<BiliArticleItem>,
    summaryHint: String,
    usedAi: Boolean,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    errorMsg: String?,
    searchHistory: List<String>,
    feedbackProfile: ArticleFeedbackProfile,
    initialQuery: String = "",
    bottomContentPadding: PaddingValues,
    onQueryChange: (String) -> Unit,
    onExecuteSearch: (String) -> Unit,
    onClearSearch: () -> Unit,
    onLoadMore: () -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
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
    ) -> Unit,
    onRemoveFeedbackItem: (
        likedTag: String?,
        dislikedTag: String?,
        dislikedAuthor: String?,
        mutedKeyword: String?,
    ) -> Unit,
    onClearFeedbackProfile: () -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var feedbackTargetArticle by remember { mutableStateOf<BiliArticleItem?>(null) }
    val hasSearched = activeQuery.isNotBlank() && activeQuery == query.trim()

    // Handle deep-linked initial query (e.g. tapping a Related Search tag inside a post)
    LaunchedEffect(initialQuery) {
        val clean = initialQuery.trim()
        if (clean.isNotBlank() && clean != activeQuery) {
            suggestions = emptyList()
            keyboard?.hide()
            onExecuteSearch(clean)
        } else if (clean.isBlank() && activeQuery.isBlank() && query.isBlank()) {
            delay(120L)
            runCatching { focusRequester.requestFocus() }
        }
    }

    // Live Bilibili search suggestions while typing
    LaunchedEffect(query, hasSearched) {
        if (query.isBlank() || hasSearched) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(280L)
        suggestions = runCatching { api.getSearchSuggestions(query) }.getOrDefault(emptyList())
    }

    // Infinite scroll auto-load for search results
    val currentIsLoading by rememberUpdatedState(isLoading)
    val currentIsLoadingMore by rememberUpdatedState(isLoadingMore)
    val currentHasMore by rememberUpdatedState(hasMore)
    val currentResultCount by rememberUpdatedState(results.size)
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)

    LaunchedEffect(listState, hasSearched) {
        if (!hasSearched) return@LaunchedEffect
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
                if (!currentIsLoading && !currentIsLoadingMore && currentHasMore && currentResultCount > 0) {
                    currentOnLoadMore()
                }
            }
    }

    val hotQuickTopics = remember {
        listOf(
            "二次元 杂谈",
            "明日方舟 攻略",
            "原神 剧情",
            "Steam 游戏推荐",
            "数码 评测",
            "动画 深度解析",
            "初音未来",
            "生活 随笔",
            "摄影 分享",
            "学习 干货",
        )
    }

    fun triggerSearch(term: String) {
        val clean = term.trim()
        if (clean.isBlank()) return
        suggestions = emptyList()
        keyboard?.hide()
        onExecuteSearch(clean)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Header + Search Input Pill (pixel-aligned with Song SearchScreen)
        if (palette.isPureWhiteCard) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .pressableScale()
                            .shadow(6.dp, CircleShape, ambientColor = Color(0x14111216))
                            .clip(CircleShape)
                            .background(palette.bgSurface)
                            .clickable {
                                keyboard?.hide()
                                onBack()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = tr("返回", "Back"),
                            tint = palette.textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .shadow(6.dp, RoundedCornerShape(50), ambientColor = Color(0x14111216))
                            .clip(RoundedCornerShape(50))
                            .background(palette.bgSurface)
                            .padding(start = 14.dp, end = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text(
                                    text = tr("搜索帖子、作者或话题...", "Search posts, authors, topics..."),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                    color = palette.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { next ->
                                    onQueryChange(next)
                                    if (next.isEmpty()) {
                                        suggestions = emptyList()
                                        onClearSearch()
                                    }
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    color = palette.textPrimary,
                                ),
                                cursorBrush = SolidColor(palette.accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { triggerSearch(query) }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester),
                            )
                        }
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    suggestions = emptyList()
                                    onClearSearch()
                                },
                                modifier = Modifier.size(26.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = tr("清除", "Clear"),
                                    tint = palette.textMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        Box(
                            modifier = Modifier
                                .height(34.dp)
                                .pressableScale()
                                .clip(RoundedCornerShape(50))
                                .background(palette.accent)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    triggerSearch(query)
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tr("搜索", "Go"),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = palette.onAccent,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            keyboard?.hide()
                            onBack()
                        },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回",
                            tint = palette.textPrimary,
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(tr("搜索帖子", "Search Posts"), style = MaterialTheme.typography.displaySmall, color = palette.textPrimary)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.bgSurface)
                        .border(0.9.dp, palette.glassBorder, RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = tr("搜索帖子、作者或话题...", "Search posts, authors, topics..."),
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.textMuted,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { next ->
                                onQueryChange(next)
                                if (next.isEmpty()) {
                                    suggestions = emptyList()
                                    onClearSearch()
                                }
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.textPrimary),
                            cursorBrush = SolidColor(palette.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { triggerSearch(query) }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                suggestions = emptyList()
                                onClearSearch()
                            },
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "清除",
                                tint = palette.textMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        // Body
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                bottom = bottomContentPadding.calculateBottomPadding() + 20.dp,
            ),
        ) {
            if (!hasSearched && suggestions.isNotEmpty()) {
                items(suggestions) { sug ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { triggerSearch(sug) }
                            .padding(horizontal = 24.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(sug, style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                    }
                }
            } else if (!hasSearched) {
                if (searchHistory.isNotEmpty()) {
                    item(key = "article_search_history") {
                        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = palette.textSecondary,
                                        modifier = Modifier.size(17.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = tr("搜索历史", "Recent Searches"),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary,
                                    )
                                }
                                IconButton(onClick = onClearHistory, modifier = Modifier.size(30.dp)) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteSweep,
                                        contentDescription = "清空历史",
                                        tint = palette.textMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                searchHistory.forEach { item ->
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(palette.bgSurface)
                                            .border(0.7.dp, palette.divider, RoundedCornerShape(14.dp))
                                            .clickable { triggerSearch(item) }
                                            .padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = item,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = palette.textPrimary,
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "删除",
                                            tint = palette.textMuted,
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clickable { onRemoveHistory(item) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "article_hot_topics") {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                        Text(
                            text = tr("热门帖子直达", "Trending Topics"),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            hotQuickTopics.forEach { tag ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(palette.accentSoft)
                                        .clickable { triggerSearch(tag) }
                                        .padding(horizontal = 13.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.accent,
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (isLoading && results.isEmpty()) {
                item(key = "article_search_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        WhiteCardRefreshLoader(badgeSize = 40.dp, iconSize = 22.dp, tint = palette.accent)
                    }
                }
            } else if (!errorMsg.isNullOrBlank() && results.isEmpty()) {
                item(key = "article_search_error") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(errorMsg, style = MaterialTheme.typography.bodyMedium, color = palette.danger)
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { triggerSearch(query) }) {
                            Text(tr("重新搜索", "Retry Search"), color = palette.accent)
                        }
                    }
                }
            } else if (results.isEmpty()) {
                item(key = "article_search_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tr("未找到相关帖子，换个关键词试试吧", "No posts found. Try another keyword."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
            } else {
                item(key = "article_search_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = tr("搜索结果", "Results"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = palette.textPrimary,
                        )
                        Text(
                            text = summaryHint.ifBlank { tr("B 站图文专栏", "Bilibili Posts") },
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                }

                items(results, key = { it.id }) { article ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (palette.isDark) palette.bgCanvas else Color.White),
                    ) {
                        HeyboxStyleArticleCard(
                            article = article,
                            usedAi = usedAi,
                            onClick = { onOpenArticle(article) },
                            onCommentClick = { onOpenArticleComments(article) },
                            onLikeClick = { onToggleArticleLike(article) },
                            onMoreClick = { feedbackTargetArticle = article },
                        )
                        HorizontalDivider(
                            color = if (palette.isDark) Color(0xFF161920) else Color(0xFFF5F7FA),
                            thickness = 3.5.dp,
                        )
                    }
                }

                item(key = "article_search_footer") {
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
                                        text = "正在加载更多搜索结果…",
                                        fontSize = 12.5.sp,
                                        color = palette.textSecondary,
                                    )
                                }
                            }
                            hasMore -> {
                                Text(
                                    text = "继续下滑加载更多",
                                    fontSize = 12.sp,
                                    color = palette.textMuted.copy(alpha = 0.72f),
                                )
                            }
                            else -> {
                                Text(
                                    text = "已展示全部相关帖子",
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
