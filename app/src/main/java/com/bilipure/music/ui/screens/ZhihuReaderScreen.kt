package com.bilipure.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bilipure.music.core.feed.FeedAggregator
import com.bilipure.music.core.feed.FeedContentType
import com.bilipure.music.core.feed.FeedItem
import com.bilipure.music.core.feed.providers.ZhihuFeedProvider
import com.bilipure.music.core.feed.zhihu.ZhihuAnswerItem
import com.bilipure.music.core.feed.zhihu.ZhihuContentCompleteness
import com.bilipure.music.core.feed.zhihu.ZhihuDetailDocument
import com.bilipure.music.core.feed.zhihu.ZhihuHtmlBlockParser
import com.bilipure.music.core.feed.zhihu.ZhihuInlineSpan
import com.bilipure.music.core.feed.zhihu.ZhihuReadingMode
import com.bilipure.music.core.feed.zhihu.ZhihuRichBlock
import com.bilipure.music.core.recommend.RecBehaviorType
import com.bilipure.music.core.recommend.RecommendationConfig
import com.bilipure.music.core.search.ArticleReadingPositionStore
import com.bilipure.music.ui.components.ImageGalleryLightboxDialog
import com.bilipure.music.ui.components.ImageGalleryState
import com.bilipure.music.ui.components.formatRelativeFeedTime
import com.bilipure.music.ui.components.openExternalUrlInCustomTab
import com.bilipure.music.ui.components.openZhihuUrlPreferringApp
import com.bilipure.music.ui.components.shareExternalArticle
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlinx.coroutines.launch
import java.util.Locale

private enum class ZhihuAnswerSort(val label: String) {
    DEFAULT("综合排序"),
    VOTES("按赞同"),
}

/**
 * Dedicated Native Zhihu Detail & Multi-Answer Reader:
 * - Mirrors BiliArticleReaderScreen's native reading typography, margins, light/dark themes & calligraphy font
 * - Step 1: Opens instantaneously with title, author, cover & existing preview (zero blank screen)
 * - Step 2: Asynchronously upgrades with full body / paginated answers without clearing shown content
 * - Renders full rich blocks via LazyColumn (NO fixed height, NO maxLines/Ellipsis truncation!)
 * - Supports text selection/copy, multi-image zoom lightbox, reading position persistence, and multi-answer cards
 * - Seamlessly opens [ZhihuWebReaderScreen] inside MikuMiku when upstream provides summary-only content!
 */
@Composable
fun ZhihuReaderScreen(
    item: FeedItem,
    zhihuProvider: ZhihuFeedProvider,
    feedAggregator: FeedAggregator,
    readingMode: ZhihuReadingMode,
    autoOpenWebOnSummary: Boolean,
    bottomBarClearance: Dp,
    onToggleBookmark: (FeedItem) -> Unit,
    onOpenInAppWeb: (url: String, title: String) -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val stablePosId = remember(item.globalId) { item.stableLongKey() }
    val savedPos = remember(stablePosId) { ArticleReadingPositionStore.get(stablePosId) }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = savedPos?.first ?: 0,
        initialFirstVisibleItemScrollOffset = savedPos?.second ?: 0,
    )

    // Step 1: Instant preview from item + local detail cache (zero blank screen!)
    var detailDoc by remember(item.globalId) {
        mutableStateOf(zhihuProvider.getInstantDetailSnapshot(item))
    }
    var isRefreshingDetail by remember(item.globalId) { mutableStateOf(true) }
    var isLoadingMoreAnswers by remember(item.globalId) { mutableStateOf(false) }
    var answerSort by remember(item.globalId) { mutableStateOf(ZhihuAnswerSort.DEFAULT) }
    val collapsedAnswerIds = remember(item.globalId) { mutableStateMapOf<String, Boolean>() }
    var bookmarked by remember(item.globalId, item.isLocalBookmarked) { mutableStateOf(item.isLocalBookmarked) }
    var previewGallery by remember { mutableStateOf<ImageGalleryState?>(null) }
    var showTopMoreMenu by remember { mutableStateOf(false) }
    var autoOpenedOnce by remember(item.globalId) { mutableStateOf(false) }

    // Save reading scroll position & record deep read dwell on exit
    DisposableEffect(item.globalId, listState) {
        val enteredAt = System.currentTimeMillis()
        onDispose {
            ArticleReadingPositionStore.save(
                articleId = stablePosId,
                firstVisibleItemIndex = listState.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
            )
            val dwellMs = (System.currentTimeMillis() - enteredAt).coerceAtLeast(0L)
            if (dwellMs >= RecommendationConfig.ARTICLE_DEEP_READ_MS) {
                feedAggregator.recordBehavior(item, RecBehaviorType.READ_15S, dwellMs)
            }
        }
    }

    // Step 2: Async Tier-2 detail upgrade without clearing already displayed content
    LaunchedEffect(item.globalId) {
        isRefreshingDetail = true
        val fetched = runCatching { zhihuProvider.fetchZhihuDetail(item, forceRefresh = false) }.getOrNull()
        if (fetched != null) {
            detailDoc = fetched
        }
        isRefreshingDetail = false
        // Optional auto-open in-app web reader if user explicitly enabled it and upstream confirmed summary-only
        if (autoOpenWebOnSummary && !autoOpenedOnce && !detailDoc.isNativeFullReadable() && detailDoc.originalUrl.isNotBlank()) {
            autoOpenedOnce = true
            onOpenInAppWeb(detailDoc.originalUrl, detailDoc.title)
        }
    }

    val primaryBodyRaw = remember(detailDoc.fullHtml, detailDoc.fullText, detailDoc.summary) {
        detailDoc.fullHtml.ifBlank { detailDoc.fullText.ifBlank { detailDoc.summary } }
    }
    val (richBlocks, parsedBodyImgs) = remember(primaryBodyRaw) {
        ZhihuHtmlBlockParser.parseRichBlocks(primaryBodyRaw)
    }
    val sortedAnswers = remember(detailDoc.answers, answerSort) {
        when (answerSort) {
            ZhihuAnswerSort.DEFAULT -> detailDoc.answers
            ZhihuAnswerSort.VOTES -> detailDoc.answers.sortedByDescending { it.voteCount ?: -1L }
        }
    }
    val allImages = remember(detailDoc.imageUrls, parsedBodyImgs, sortedAnswers) {
        (detailDoc.imageUrls + parsedBodyImgs + sortedAnswers.flatMap { it.imageUrls })
            .filter { it.startsWith("http://") || it.startsWith("https://") }
            .distinct()
    }
    val showCoverHeader = remember(detailDoc.imageUrls, parsedBodyImgs) {
        detailDoc.imageUrls.firstOrNull()?.takeIf { it !in parsedBodyImgs }.orEmpty()
    }
    val openPrimaryOriginal: (String, String) -> Unit = { targetUrl, targetTitle ->
        when (readingMode) {
            ZhihuReadingMode.NATIVE_FIRST, ZhihuReadingMode.IN_APP_WEB_FIRST ->
                onOpenInAppWeb(targetUrl, targetTitle)
            ZhihuReadingMode.EXTERNAL_BROWSER ->
                openExternalUrlInCustomTab(context, targetUrl)
            ZhihuReadingMode.ZHIHU_APP ->
                openZhihuUrlPreferringApp(context, targetUrl)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Minimalist Native Toolbar: [返回]  知乎  [收藏] [原文] [更多]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(palette.bgElevated)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(palette.bgElevated)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = when (detailDoc.contentType) {
                        FeedContentType.DAILY -> "知乎日报"
                        FeedContentType.ARTICLE -> "知乎专栏"
                        FeedContentType.ANSWER -> "知乎回答"
                        else -> "知乎"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (detailDoc.isNativeFullReadable()) palette.accentSoft
                            else palette.bgSurface
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = detailDoc.contentCompleteness.labelZh,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (detailDoc.isNativeFullReadable()) palette.accent else palette.textMuted,
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(palette.bgElevated)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bookmarked = !bookmarked
                        onToggleBookmark(item)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (bookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = "本地收藏",
                    tint = if (bookmarked) palette.accent else palette.textPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }

            if (detailDoc.originalUrl.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(50))
                        .background(palette.accentSoft)
                        .clickable {
                            onOpenInAppWeb(detailDoc.originalUrl, detailDoc.title)
                        }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.Language, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                    Text(
                        text = "应用内网页",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accent,
                    )
                }
            }

            Box {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(palette.bgElevated)
                        .clickable { showTopMoreMenu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.MoreHoriz, contentDescription = "更多", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(
                    expanded = showTopMoreMenu,
                    onDismissRequest = { showTopMoreMenu = false },
                    containerColor = palette.bgSurface,
                ) {
                    DropdownMenuItem(
                        text = { Text("刷新详情", color = palette.textPrimary, fontSize = 13.5.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showTopMoreMenu = false
                            scope.launch {
                                isRefreshingDetail = true
                                runCatching { zhihuProvider.fetchZhihuDetail(item, forceRefresh = true) }
                                    .getOrNull()?.let { detailDoc = it }
                                isRefreshingDetail = false
                            }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("分享链接", color = palette.textPrimary, fontSize = 13.5.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showTopMoreMenu = false
                            shareExternalArticle(context, detailDoc.title, detailDoc.originalUrl)
                        },
                    )
                    if (detailDoc.originalUrl.isNotBlank()) {
                        DropdownMenuItem(
                            text = { Text("使用浏览器打开", color = palette.textPrimary, fontSize = 13.5.sp) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showTopMoreMenu = false
                                openExternalUrlInCustomTab(context, detailDoc.originalUrl)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("使用知乎客户端打开", color = palette.textPrimary, fontSize = 13.5.sp) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showTopMoreMenu = false
                                openZhihuUrlPreferringApp(context, detailDoc.originalUrl)
                            },
                        )
                    }
                }
            }
        }

        if (isRefreshingDetail) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = palette.accent,
                trackColor = palette.divider,
            )
        } else {
            HorizontalDivider(color = palette.divider, thickness = 0.7.dp)
        }

        // Scrollable Native Article & Multi-Answer Content (NO fixed height, NO maxLines truncation!)
        SelectionContainer(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 18.dp,
                    end = 18.dp,
                    top = 14.dp,
                    bottom = bottomBarClearance + 40.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Header: Title + Author + Publish/Edit Time + Real Metrics
                item(key = "zhihu_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = detailDoc.title,
                            fontSize = 19.5.sp,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ZhihuAvatarChip(
                                avatarUrl = detailDoc.authorAvatar,
                                fallback = detailDoc.authorName.take(1).ifBlank { "知" },
                                size = 26.dp,
                            )
                            Column {
                                Text(
                                    text = detailDoc.authorName.ifBlank { "知乎" },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                                val metaParts = buildList {
                                    add(detailDoc.contentSource.labelZh)
                                    val pub = formatRelativeFeedTime(detailDoc.publishTimeSec)
                                    if (pub.isNotBlank()) add(pub)
                                    detailDoc.voteCount?.takeIf { it > 0L }?.let { add("${formatZhihuCount(it)}赞同") }
                                    detailDoc.commentCount?.takeIf { it > 0L }?.let { add("${formatZhihuCount(it)}评论") }
                                }
                                Text(
                                    text = metaParts.joinToString(" · "),
                                    fontSize = 11.sp,
                                    color = palette.textMuted,
                                )
                            }
                        }
                    }
                }

                // Cover image (only if not already rendered inside body blocks)
                if (showCoverHeader.isNotBlank()) {
                    item(key = "zhihu_cover") {
                        AsyncImage(
                            model = showCoverHeader,
                            contentDescription = detailDoc.title,
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.bgElevated)
                                .clickable {
                                    val idx = allImages.indexOf(showCoverHeader).coerceAtLeast(0)
                                    previewGallery = ImageGalleryState(allImages.ifEmpty { listOf(showCoverHeader) }, idx)
                                },
                        )
                    }
                }

                // Main Body / Problem Description (lazy-rendered rich blocks, zero truncation!)
                if (richBlocks.isNotEmpty()) {
                    itemsIndexed(richBlocks, key = { idx, _ -> "zblk_$idx" }) { _, block ->
                        ZhihuRichBlockView(
                            block = block,
                            onImageClick = { imgUrl ->
                                val idx = allImages.indexOf(imgUrl).coerceAtLeast(0)
                                previewGallery = ImageGalleryState(allImages.ifEmpty { listOf(imgUrl) }, idx)
                            },
                        )
                    }
                } else if (detailDoc.contentType == FeedContentType.QUESTION) {
                    item(key = "zhihu_no_q_desc") {
                        Text(
                            text = "该知乎问题暂无补充问题描述。",
                            fontSize = 13.5.sp,
                            color = palette.textMuted,
                        )
                    }
                }

                // Multi-Answer Section for Zhihu Questions
                if (sortedAnswers.isNotEmpty()) {
                    item(key = "zhihu_answers_divider") {
                        Column(
                            modifier = Modifier.padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            HorizontalDivider(color = palette.divider, thickness = 0.8.dp)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "全部回答（${sortedAnswers.size}${if (detailDoc.hasMoreAnswers) "+" else ""}）",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary,
                                )
                                val hasRealVotes = sortedAnswers.any { it.voteCount != null }
                                if (hasRealVotes) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ZhihuAnswerSort.entries.forEach { sortMode ->
                                            val active = answerSort == sortMode
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(if (active) palette.accentSoft else palette.bgElevated)
                                                    .clickable { answerSort = sortMode }
                                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                            ) {
                                                Text(
                                                    text = sortMode.label,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = if (active) palette.accent else palette.textSecondary,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    itemsIndexed(
                        items = sortedAnswers,
                        key = { idx, ans -> "ans_${ans.answerId}_${idx}" },
                    ) { idx, answer ->
                        val ansKey = answer.answerId.ifBlank { "idx_$idx" }
                        val isCollapsed = collapsedAnswerIds[ansKey] == true
                        ZhihuAnswerCard(
                            answer = answer,
                            index = idx + 1,
                            isCollapsed = isCollapsed,
                            onToggleCollapse = { collapsedAnswerIds[ansKey] = !isCollapsed },
                            onImageClick = { imgUrl ->
                                val imgIdx = allImages.indexOf(imgUrl).coerceAtLeast(0)
                                previewGallery = ImageGalleryState(allImages.ifEmpty { listOf(imgUrl) }, imgIdx)
                            },
                            onOpenAnswerOriginal = { targetUrl ->
                                openPrimaryOriginal(
                                    targetUrl,
                                    "${answer.authorName.ifBlank { "知乎答主" }}的回答",
                                )
                            },
                        )
                    }

                    if (detailDoc.hasMoreAnswers) {
                        item(key = "zhihu_load_more_answers") {
                            Button(
                                onClick = {
                                    if (!isLoadingMoreAnswers) {
                                        scope.launch {
                                            isLoadingMoreAnswers = true
                                            val next = runCatching {
                                                zhihuProvider.loadMoreQuestionAnswers(detailDoc)
                                            }.getOrNull()
                                            if (next != null) detailDoc = next
                                            isLoadingMoreAnswers = false
                                        }
                                    }
                                },
                                enabled = !isLoadingMoreAnswers,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.bgElevated,
                                    contentColor = palette.textPrimary,
                                ),
                                modifier = Modifier.fillMaxWidth().height(42.dp),
                            ) {
                                Text(
                                    text = if (isLoadingMoreAnswers) "正在加载更多回答…" else "加载更多回答",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                // Footer: Completeness explanation + [在应用内继续阅读全文] primary CTA
                item(key = "zhihu_footer") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.bgElevated)
                            .border(0.7.dp, palette.divider, RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val noticeText = when {
                            detailDoc.isNativeFullReadable() ->
                                "完整正文已原生加载 · 来源：${detailDoc.contentSource.labelZh}（版权归原作者及知乎所有）"
                            detailDoc.statusReason.isNotBlank() -> detailDoc.statusReason
                            else -> "当前来源仅提供公开摘要，点击下方按钮可直接在 MikuMiku 内置网页阅读完整内容。"
                        }
                        Text(
                            text = noticeText,
                            fontSize = 12.2.sp,
                            lineHeight = 18.5.sp,
                            color = palette.textSecondary,
                        )
                        if (detailDoc.originalUrl.isNotBlank()) {
                            Button(
                                onClick = {
                                    openPrimaryOriginal(detailDoc.originalUrl, detailDoc.title)
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.accentFill,
                                    contentColor = palette.onAccentFill,
                                ),
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                            ) {
                                Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (detailDoc.isNativeFullReadable()) "在应用内查看知乎原文" else "在应用内继续阅读全文",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    previewGallery?.let { state ->
        ImageGalleryLightboxDialog(
            urls = state.urls,
            initialIndex = state.initialIndex,
            onDismiss = { previewGallery = null },
        )
    }
}

@Composable
private fun ZhihuAnswerCard(
    answer: ZhihuAnswerItem,
    index: Int,
    isCollapsed: Boolean,
    onToggleCollapse: () -> Unit,
    onImageClick: (String) -> Unit,
    onOpenAnswerOriginal: (String) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val rawContent = remember(answer.fullHtml, answer.fullText, answer.summary) {
        answer.fullHtml.ifBlank { answer.fullText.ifBlank { answer.summary } }
    }
    val (blocks, _) = remember(rawContent) { ZhihuHtmlBlockParser.parseRichBlocks(rawContent) }
    val relTime = remember(answer.updatedTimeSec, answer.createdTimeSec) {
        formatRelativeFeedTime(answer.updatedTimeSec.takeIf { it > 0L } ?: answer.createdTimeSec)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.bgElevated)
            .border(0.7.dp, palette.divider, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Author + Completeness + Collapse toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                ZhihuAvatarChip(
                    avatarUrl = answer.authorAvatar,
                    fallback = answer.authorName.take(1).ifBlank { "答" },
                    size = 28.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = answer.authorName.ifBlank { "知乎答主 #$index" },
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (answer.completeness == ZhihuContentCompleteness.FULL) palette.accentSoft
                                    else palette.bgSurface
                                )
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = answer.completeness.labelZh,
                                fontSize = 9.5.sp,
                                color = if (answer.completeness == ZhihuContentCompleteness.FULL) palette.accent else palette.textMuted,
                            )
                        }
                    }
                    val sub = listOfNotNull(
                        answer.authorHeadline.takeIf { it.isNotBlank() },
                        relTime.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    if (sub.isNotBlank()) {
                        Text(
                            text = sub,
                            fontSize = 11.sp,
                            color = palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Icon(
                imageVector = if (isCollapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                contentDescription = if (isCollapsed) "展开回答" else "折叠回答",
                tint = palette.textMuted,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleCollapse)
                    .padding(3.dp),
            )
        }

        if (!isCollapsed) {
            if (blocks.isNotEmpty()) {
                blocks.forEach { block ->
                    ZhihuRichBlockView(block = block, onImageClick = onImageClick)
                }
            } else if (answer.bestBodyText().isNotBlank()) {
                Text(
                    text = answer.bestBodyText(),
                    fontSize = 15.sp,
                    lineHeight = 25.sp,
                    color = palette.textPrimary.copy(alpha = 0.92f),
                )
            }
        } else {
            Text(
                text = "已折叠该回答（共 ${answer.bestBodyText().length} 字），点击右上角箭头展开",
                fontSize = 12.sp,
                color = palette.textMuted,
            )
        }

        HorizontalDivider(color = palette.divider, thickness = 0.6.dp)

        // Bottom metrics row (only real metrics; never fake comments)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                answer.voteCount?.takeIf { it >= 0L }?.let { votes ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Outlined.ThumbUp, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(14.dp))
                        Text("${formatZhihuCount(votes)} 赞同", fontSize = 11.5.sp, color = palette.textMuted)
                    }
                }
                answer.commentCount?.takeIf { it >= 0L }?.let { comments ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(14.dp))
                        Text("${formatZhihuCount(comments)} 评论", fontSize = 11.5.sp, color = palette.textMuted)
                    }
                }
            }

            if (answer.originalUrl.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.accentSoft)
                        .clickable { onOpenAnswerOriginal(answer.originalUrl) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = if (answer.completeness == ZhihuContentCompleteness.FULL) "查看原文" else "读完整回答",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accent,
                    )
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = palette.accent, modifier = Modifier.size(11.dp))
                }
            }
        }
    }
}

@Composable
private fun ZhihuRichBlockView(
    block: ZhihuRichBlock,
    onImageClick: (String) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    when (block) {
        is ZhihuRichBlock.Heading -> Text(
            text = block.text,
            fontSize = when (block.level) {
                1 -> 18.sp
                2 -> 16.5.sp
                else -> 15.5.sp
            },
            lineHeight = 24.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary,
            modifier = Modifier.padding(top = 6.dp),
        )
        is ZhihuRichBlock.Paragraph -> Text(
            text = buildStyledSpans(block.segments, palette.accent, palette.bgElevated),
            fontSize = 15.2.sp,
            lineHeight = 26.sp,
            color = palette.textPrimary.copy(alpha = 0.93f),
        )
        is ZhihuRichBlock.ListItem -> Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                text = if (block.ordered) "${block.index}." else "•",
                fontSize = 15.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.accent,
            )
            Text(
                text = buildStyledSpans(block.segments, palette.accent, palette.bgElevated),
                fontSize = 15.sp,
                lineHeight = 25.sp,
                color = palette.textPrimary.copy(alpha = 0.92f),
                modifier = Modifier.weight(1f),
            )
        }
        is ZhihuRichBlock.Quote -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.bgElevated)
                .border(0.7.dp, palette.divider, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(palette.accent.copy(alpha = 0.7f)),
            )
            Text(
                text = block.text,
                fontSize = 13.8.sp,
                lineHeight = 22.sp,
                color = palette.textSecondary,
                modifier = Modifier.weight(1f),
            )
        }
        is ZhihuRichBlock.CodeBlock -> Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (palette.isDark) Color(0xFF15181E) else Color(0xFFF3F5F8))
                .border(0.7.dp, palette.divider, RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (block.language.isNotBlank()) {
                Text(
                    text = block.language.uppercase(Locale.ROOT),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textMuted,
                )
            }
            Box(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                Text(
                    text = block.code,
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                    fontFamily = FontFamily.Monospace,
                    color = palette.textPrimary,
                )
            }
        }
        is ZhihuRichBlock.Image -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AsyncImage(
                model = block.url,
                contentDescription = block.caption.ifBlank { null },
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.bgElevated)
                    .clickable { onImageClick(block.url) },
            )
            if (block.caption.isNotBlank()) {
                Text(
                    text = block.caption,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = palette.textMuted,
                )
            }
        }
        ZhihuRichBlock.Divider -> HorizontalDivider(color = palette.divider, thickness = 0.7.dp)
    }
}

private fun buildStyledSpans(
    segments: List<ZhihuInlineSpan>,
    accentColor: Color,
    codeBg: Color,
) = buildAnnotatedString {
    for (seg in segments) {
        val style = SpanStyle(
            fontWeight = if (seg.bold) FontWeight.Bold else null,
            fontStyle = if (seg.italic) FontStyle.Italic else null,
            fontFamily = if (seg.code) FontFamily.Monospace else null,
            background = if (seg.code) codeBg else Color.Unspecified,
            color = if (seg.linkUrl.isNotBlank()) accentColor else Color.Unspecified,
        )
        withStyle(style) {
            append(seg.text)
        }
    }
}

@Composable
private fun ZhihuAvatarChip(
    avatarUrl: String,
    fallback: String,
    size: Dp,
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
                .background(palette.bgElevated)
                .border(0.6.dp, palette.divider, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = fallback.take(1).uppercase(Locale.ROOT),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textSecondary,
            )
        }
    }
}

private fun formatZhihuCount(count: Long): String = when {
    count >= 10000L -> String.format(Locale.US, "%.1fw", count / 10000.0)
    count >= 1000L -> String.format(Locale.US, "%.1fk", count / 1000.0)
    else -> count.toString()
}
