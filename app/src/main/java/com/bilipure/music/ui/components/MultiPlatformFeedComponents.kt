package com.bilipure.music.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bilipure.music.core.feed.FeedAggregator
import com.bilipure.music.core.feed.FeedCardLayoutType
import com.bilipure.music.core.feed.FeedDetailResult
import com.bilipure.music.core.feed.FeedItem
import com.bilipure.music.core.feed.FeedPlatform
import com.bilipure.music.core.feed.FeedSourceStatusInfo
import com.bilipure.music.core.recommend.RecBehaviorType
import com.bilipure.music.core.recommend.RecommendationConfig
import com.bilipure.music.core.search.ArticleReadingPositionStore
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.BiliArticleBlock
import com.bilipure.music.ui.screens.BiliAuthorAvatarWithFrame
import com.bilipure.music.ui.screens.buildHeyboxHeatBadge
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun openExternalUrlInCustomTab(context: Context, url: String) {
    val clean = url.trim()
    if (!clean.startsWith("http://") && !clean.startsWith("https://")) return
    runCatching {
        val customTabs = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .build()
        customTabs.launchUrl(context, Uri.parse(clean))
    }.onFailure {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(clean)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            Toast.makeText(context, "无法打开原文链接", Toast.LENGTH_SHORT).show()
        }
    }
}

/**
 * Opens a Zhihu HTTPS URL preferring the official Zhihu app if installed,
 * and seamlessly falling back to Chrome Custom Tabs / system browser without requiring the Zhihu app.
 */
fun openZhihuUrlPreferringApp(context: Context, url: String) {
    val clean = url.trim()
    if (!clean.startsWith("https://") && !clean.startsWith("http://")) return
    val uri = Uri.parse(clean)
    val launchedNativeApp = runCatching {
        val appIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            setPackage("com.zhihu.android")
        }
        val canHandle = appIntent.resolveActivity(context.packageManager) != null
        if (canHandle) {
            context.startActivity(appIntent)
            true
        } else {
            false
        }
    }.getOrDefault(false)
    if (!launchedNativeApp) {
        openExternalUrlInCustomTab(context, clean)
    }
}

fun shareExternalArticle(context: Context, title: String, url: String) {
    val text = if (url.isNotBlank()) "$title\n$url" else title
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "分享内容"))
    }
}

fun formatRelativeFeedTime(publishTimeSec: Long): String {
    if (publishTimeSec <= 0L) return ""
    val nowSec = System.currentTimeMillis() / 1000L
    val diff = (nowSec - publishTimeSec).coerceAtLeast(0L)
    return when {
        diff < 60L -> "刚刚"
        diff < 3600L -> "${diff / 60L}分钟前"
        diff < 86400L -> "${diff / 3600L}小时前"
        diff < 30L * 86400L -> "${diff / 86400L}天前"
        diff < 365L * 86400L -> "${(diff / (30L * 86400L)).coerceIn(1L, 11L)}个月前"
        else -> "${diff / (365L * 86400L)}年前"
    }
}

private fun formatCompactFeedCount(count: Long): String = when {
    count >= 10000L -> String.format(Locale.US, "%.1fw", count / 10000.0)
    count >= 1000L -> String.format(Locale.US, "%.1fk", count / 1000.0)
    else -> count.toString()
}

/**
 * Top-left `[帖子专栏 ⌄]` rounded half-sheet platform selector:
 * - Supports All Platforms, Single Platform, and Multi-Select
 * - Clean theme-accent highlight (zero clashing third-party brand colors)
 * - Direct entries to Manage Sources and My Bilibili Profile
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlatformFilterBottomSheet(
    enabledPlatformIds: Set<String>,
    selectedFilterIds: Set<String>,
    sourceStatuses: List<FeedSourceStatusInfo>,
    onSelectAll: () -> Unit,
    onToggleFilterPlatform: (FeedPlatform) -> Unit,
    onSelectSinglePlatform: (FeedPlatform) -> Unit,
    onResetDefault: () -> Unit,
    onOpenMyBiliProfile: () -> Unit,
    onOpenSourceManager: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val statusByPlatform = remember(sourceStatuses) { sourceStatuses.associateBy { it.platform } }
    val isAllSelected = selectedFilterIds.isEmpty()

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "选择内容来源",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )

            // Full-width "全部平台" pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .pressableScale(0.98f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isAllSelected) palette.accentFill else palette.bgElevated)
                    .border(
                        width = 0.8.dp,
                        color = if (isAllSelected) Color.Transparent else palette.divider,
                        shape = RoundedCornerShape(14.dp),
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectAll()
                        onDismiss()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (isAllSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = palette.onAccentFill,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Text(
                        text = "全部平台（已启用 ${enabledPlatformIds.size} 个）",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isAllSelected) palette.onAccentFill else palette.textPrimary,
                    )
                }
            }

            // 2-column unified grid for all 8 platforms
            FeedPlatform.entries.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { platform ->
                        val enabled = platform.id in enabledPlatformIds
                        val selected = !isAllSelected && platform.id in selectedFilterIds
                        val status = statusByPlatform[platform]
                        val needsKey = platform.requiresApiKey && (status?.configured == false)
                        val cachedCount = status?.cachedCount ?: 0

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .pressableScale(0.97f)
                                .clip(RoundedCornerShape(13.dp))
                                .background(
                                    when {
                                        selected -> palette.accentSoft
                                        !enabled -> palette.bgElevated.copy(alpha = 0.45f)
                                        else -> palette.bgElevated
                                    }
                                )
                                .border(
                                    width = if (selected) 1.2.dp else 0.7.dp,
                                    color = if (selected) palette.accent else palette.divider,
                                    shape = RoundedCornerShape(13.dp),
                                )
                                .clickable(enabled = enabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleFilterPlatform(platform)
                                }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = platform.displayName,
                                    fontSize = 13.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = when {
                                        selected -> palette.accent
                                        !enabled -> palette.textMuted.copy(alpha = 0.6f)
                                        else -> palette.textPrimary
                                    },
                                    maxLines = 1,
                                )
                                val sub = when {
                                    !enabled -> "已关闭"
                                    needsKey -> "需配置密钥"
                                    cachedCount > 0 -> "储备 $cachedCount 篇"
                                    else -> platform.enName
                                }
                                Text(
                                    text = sub,
                                    fontSize = 10.sp,
                                    color = palette.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(palette.accent),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = palette.onAccent,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            } else if (enabled) {
                                Text(
                                    text = "仅看",
                                    fontSize = 10.5.sp,
                                    color = palette.textMuted,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(palette.bgSurface.copy(alpha = 0.7f))
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectSinglePlatform(platform)
                                            onDismiss()
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = "点击平台可多选组合，点右侧「仅看」快速切换单平台；已自动记住选择",
                fontSize = 11.sp,
                color = palette.textMuted,
                modifier = Modifier.padding(horizontal = 2.dp),
            )

            HorizontalDivider(color = palette.divider, thickness = 0.7.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.bgElevated)
                        .clickable {
                            onOpenSourceManager()
                            onDismiss()
                        }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("管理内容源", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary, maxLines = 1)
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.bgElevated)
                        .clickable {
                            onOpenMyBiliProfile()
                            onDismiss()
                        }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Rounded.Person, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("B站主页", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary, maxLines = 1)
                }

                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.bgElevated)
                        .clickable {
                            onResetDefault()
                            onDismiss()
                        }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = "恢复默认", tint = palette.textSecondary, modifier = Modifier.size(17.dp))
                }
            }
        }
    }
}

/**
 * Adaptive Unified Graphic Feed Card preserving MikuMiku's minimalist single-column layout:
 * - Type A: Multi-Image (Bilibili / daily / art)
 * - Type B: Landscape News 16:9 (GCORES / Chuapp / ITHome / Ifanr)
 * - Type C: Text-Only (Zhihu / V2EX / imageless articles, zero fake cover)
 * - Type D: Anime Subject (Bangumi left poster + right score/air/synopsis + Kazumi jump)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnifiedFeedCard(
    item: FeedItem,
    onClick: () -> Unit,
    onCommentClick: () -> Unit,
    onLikeClick: () -> Unit,
    onBookmarkClick: () -> Unit,
    onOpenAnimeHub: () -> Unit = {},
    onMoreClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val layoutType = remember(item.globalId, item.coverUrl, item.imageUrls) { item.resolveCardLayout() }
    val displayImages = remember(item.globalId, item.coverUrl, item.imageUrls) { item.allDisplayImages() }
    val relTime = remember(item.publishTimeSec) { formatRelativeFeedTime(item.publishTimeSec) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(
                horizontal = 15.dp,
                vertical = if (layoutType == FeedCardLayoutType.TEXT_ONLY || layoutType == FeedCardLayoutType.ZHIHU_HOT) 9.5.dp else 10.dp,
            ),
    ) {
        if (layoutType == FeedCardLayoutType.ZHIHU_HOT) {
            // Dedicated Zhihu Hot Card Layout (integrates with current theme; ZERO Zhihu brand blue takeover)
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
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFF1F3F6))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "知乎热榜",
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textSecondary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    item.heatRank?.takeIf { it > 0 }?.let { rank ->
                        val isTopThree = rank in 1..3
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (isTopThree) palette.accentSoft
                                    else if (palette.isDark) Color.White.copy(alpha = 0.05f) else Color(0xFFF4F5F7)
                                )
                                .padding(horizontal = 5.5.dp, vertical = 1.5.dp),
                        ) {
                            Text(
                                text = "#$rank",
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                fontWeight = if (isTopThree) FontWeight.Bold else FontWeight.Medium,
                                color = if (isTopThree) palette.accent else palette.textMuted,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    if (relTime.isNotBlank()) {
                        Text(
                            text = relTime,
                            fontSize = 10.5.sp,
                            color = palette.textMuted.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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

            Spacer(Modifier.height(6.dp))
            Text(
                text = item.title,
                fontSize = 14.8.sp,
                lineHeight = 20.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (palette.isDark) palette.textPrimary else Color(0xFF14161A),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )

            if (item.summary.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = item.summary,
                    fontSize = 12.4.sp,
                    lineHeight = 18.sp,
                    color = palette.textSecondary.copy(alpha = 0.86f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (displayImages.isNotEmpty()) {
                Spacer(Modifier.height(7.dp))
                AsyncImage(
                    model = displayImages.first(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.bgElevated),
                )
            }

            Spacer(Modifier.height(7.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(3.5.dp),
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                ) {
                    val topicLabel = item.secondaryCategory.ifBlank { item.primaryCategoryTab().label }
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
                    item.likeCount?.takeIf { it > 0L }?.let { votes ->
                        Text(
                            text = "${formatCompactFeedCount(votes)}赞同",
                            fontSize = 10.sp,
                            color = palette.textMuted,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = if (item.isLocalBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = "本地收藏",
                        tint = if (item.isLocalBookmarked) palette.accent else palette.textMuted.copy(alpha = 0.72f),
                        modifier = Modifier
                            .size(17.dp)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onBookmarkClick()
                            },
                    )
                    if (item.originalUrl.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.softPillBg)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onClick()
                                }
                                .padding(horizontal = 6.dp, vertical = 2.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                        ) {
                            Text(
                                text = "阅读全文",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textSecondary,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = palette.textMuted,
                                modifier = Modifier.size(10.dp),
                            )
                        }
                    }
                }
            }
            return@Column
        }

        // Row 1: Avatar (Bilibili restores authentic pendant + official lightning badge!) + Author + Platform Pill + More (`···`)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.weight(1f),
            ) {
                val biliExtra = item.biliExtra
                if (item.platform == FeedPlatform.BILIBILI && biliExtra != null) {
                    BiliAuthorAvatarWithFrame(
                        avatarUrl = biliExtra.authorAvatar.ifBlank { item.authorAvatar },
                        pendantUrl = biliExtra.authorPendantUrl,
                        officialType = biliExtra.authorOfficialType,
                        fallbackInitial = item.authorName.take(1).ifBlank { "B" },
                        avatarSize = 22.dp,
                    )
                } else {
                    FeedAuthorAvatar(
                        avatarUrl = item.authorAvatar,
                        fallbackInitial = item.authorName.take(1).ifBlank { item.platform.displayName.take(1) },
                        avatarSize = 22.dp,
                    )
                }
                Text(
                    text = item.authorName.ifBlank { item.platform.displayName },
                    fontSize = 11.8.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                val biliLevel = item.biliExtra?.authorLevel ?: 0
                if (biliLevel > 0) {
                    BiliLevelBadge(level = biliLevel)
                }
                // Low-saturation subtle platform tag (adapts automatically to dark/light themes)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFF1F3F6)
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = item.platform.displayName,
                        fontSize = 9.5.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textMuted,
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

        // Row 2: Subtle publish time / auxiliary meta line (when available)
        val auxLine = buildList {
            if (relTime.isNotBlank()) add(relTime)
            if (item.airInfo.isNotBlank() && layoutType != FeedCardLayoutType.ANIME_SUBJECT) add(item.airInfo)
            if (item.heatRank != null && item.heatRank in 1..30) add("热榜 #${item.heatRank}")
        }.joinToString(" · ")
        if (auxLine.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = auxLine,
                fontSize = 10.5.sp,
                lineHeight = 13.5.sp,
                color = palette.textMuted.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Row 3 & 4: Adaptive Body Layout (A / B / C / D)
        Spacer(Modifier.height(5.dp))
        when (layoutType) {
            FeedCardLayoutType.ANIME_SUBJECT -> {
                // Type D: Bangumi Anime Subject Card (left vertical poster + right details)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    if (item.coverUrl.isNotBlank()) {
                        AsyncImage(
                            model = item.coverUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 76.dp, height = 106.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.bgElevated),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = item.title,
                            fontSize = 14.4.sp,
                            lineHeight = 19.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (palette.isDark) palette.textPrimary else Color(0xFF14161A),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            item.ratingScore?.takeIf { it > 0.0 }?.let { score ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (palette.isDark) Color(0xFF3A2C1D) else Color(0xFFFFF4E6))
                                        .padding(horizontal = 5.dp, vertical = 1.5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = null,
                                        tint = if (palette.isDark) Color(0xFFFBBF77) else Color(0xFFD97706),
                                        modifier = Modifier.size(10.dp),
                                    )
                                    Text(
                                        text = String.format(Locale.US, "%.1f", score),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (palette.isDark) Color(0xFFFBBF77) else Color(0xFFD97706),
                                    )
                                }
                            }
                            item.ratingCount?.takeIf { it > 0 }?.let { cnt ->
                                Text(
                                    text = "${formatCompactFeedCount(cnt.toLong())}人评分",
                                    fontSize = 10.5.sp,
                                    color = palette.textMuted,
                                )
                            }
                        }
                        if (item.airInfo.isNotBlank()) {
                            Text(
                                text = item.airInfo,
                                fontSize = 11.sp,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (item.summary.isNotBlank()) {
                            Text(
                                text = item.summary,
                                fontSize = 12.sp,
                                lineHeight = 16.5.sp,
                                color = palette.textSecondary.copy(alpha = 0.88f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.accentSoft)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenAnimeHub()
                                }
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "前往追番",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accent,
                            )
                        }
                    }
                }
            }

            FeedCardLayoutType.LANDSCAPE_NEWS -> {
                // Type B: Landscape News Card (16:9 crisp cover + subtle 2-line summary)
                Text(
                    text = item.title,
                    fontSize = 14.6.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (palette.isDark) palette.textPrimary else Color(0xFF14161A),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.summary.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = item.summary,
                        fontSize = 12.3.sp,
                        lineHeight = 17.5.sp,
                        color = palette.textSecondary.copy(alpha = 0.86f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (displayImages.isNotEmpty()) {
                    Spacer(Modifier.height(7.dp))
                    AsyncImage(
                        model = displayImages.first(),
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.bgElevated),
                    )
                }
            }

            FeedCardLayoutType.TEXT_ONLY -> {
                // Type C: Clean Text-Only Post (Zhihu / V2EX / imageless articles, NO placeholder image)
                Text(
                    text = item.title,
                    fontSize = 14.6.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (palette.isDark) palette.textPrimary else Color(0xFF14161A),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.summary.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = item.summary,
                        fontSize = 12.4.sp,
                        lineHeight = 18.sp,
                        color = palette.textSecondary.copy(alpha = 0.84f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            FeedCardLayoutType.ZHIHU_HOT -> { /* Handled above in dedicated layout */ }

            FeedCardLayoutType.MULTI_IMAGE -> {
                // Type A: Classic Heybox Multi-Image Post (1 square / 2 pair / 3 grid +N)
                Text(
                    text = item.title,
                    fontSize = 14.4.sp,
                    lineHeight = 19.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (palette.isDark) palette.textPrimary else Color(0xFF14161A),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (displayImages.isNotEmpty()) {
                    Spacer(Modifier.height(7.dp))
                    when (displayImages.size) {
                        1 -> {
                            AsyncImage(
                                model = displayImages[0],
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 142.dp, height = 142.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.bgElevated),
                            )
                        }
                        2 -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                displayImages.forEach { imgUrl ->
                                    AsyncImage(
                                        model = imgUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 124.dp, height = 124.dp)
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
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(108.dp)
                                            .clip(RoundedCornerShape(8.dp))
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
            }
        }

        // Row 5: Category + Truthful Metrics ONLY (hide null metrics; distinguish local bookmark vs native like)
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
                val topicLabel = item.secondaryCategory.ifBlank {
                    item.rawCategory.ifBlank { item.primaryCategoryTab().label }
                }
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

                // Real viewCount only (hidden when null!)
                item.viewCount?.takeIf { it > 0L }?.let { views ->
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
                            text = if (item.platform == FeedPlatform.BANGUMI) {
                                "${Formatters.formatPlayCount(views)}在看"
                            } else {
                                "${Formatters.formatPlayCount(views)}阅读"
                            },
                            fontSize = 9.5.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.textSecondary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                // Restore authentic warm amber favorite milestone badge for Bilibili cards
                val biliMilestone = item.biliExtra?.let { buildHeyboxHeatBadge(it) }.orEmpty()
                if (biliMilestone.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (palette.isDark) Color(0xFF3A2C1D) else Color(0xFFFFF4E6))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = biliMilestone,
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
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Comments count (interactive for Bilibili; read-only real reply count for V2EX/Zhihu; hidden if null)
                val realComments = item.commentCount
                if (item.capabilities.supportsComments || (realComments != null && realComments > 0L)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = item.capabilities.supportsComments) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCommentClick()
                            }
                            .padding(horizontal = 3.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubble,
                            contentDescription = "讨论数",
                            tint = palette.textMuted.copy(alpha = 0.72f),
                            modifier = Modifier.size(13.5.dp),
                        )
                        Text(
                            text = formatCompactFeedCount(realComments ?: 0L),
                            fontSize = 11.8.sp,
                            color = palette.textMuted,
                        )
                    }
                }

                // Native like button ONLY when platform supports native like (Bilibili); read-only count for Zhihu upvotes
                val realLikes = item.likeCount
                if (item.capabilities.supportsNativeLike) {
                    val liked = item.biliExtra?.isLiked == true
                    Row(
                        modifier = Modifier
                            .clickable(interactionSource = null, indication = null, onClick = onLikeClick)
                            .padding(horizontal = 3.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        BiliLikeBurstIcon(
                            liked = liked,
                            activeIcon = Icons.Rounded.ThumbUp,
                            inactiveIcon = Icons.Outlined.ThumbUp,
                            activeTint = palette.accent,
                            inactiveTint = palette.textMuted.copy(alpha = 0.78f),
                            contentDescription = "点赞",
                            iconSize = 14.5.dp,
                            itemKey = item.stableLongKey(),
                            tiltDegrees = -20f,
                        )
                        AnimatedLikeCountText(
                            count = realLikes ?: 0L,
                            displayText = formatCompactFeedCount(realLikes ?: 0L),
                            fontSize = 11.8.sp,
                            fontWeight = if (liked) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (liked) palette.accent else palette.textMuted,
                        )
                    }
                } else {
                    if (realLikes != null && realLikes > 0L) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ThumbUp,
                                contentDescription = "赞同",
                                tint = palette.textMuted.copy(alpha = 0.72f),
                                modifier = Modifier.size(13.5.dp),
                            )
                            Text(
                                text = formatCompactFeedCount(realLikes),
                                fontSize = 11.8.sp,
                                color = palette.textMuted,
                            )
                        }
                    }
                    // Explicit local bookmark icon (distinct from platform native favorite!)
                    Icon(
                        imageVector = if (item.isLocalBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = "本地收藏",
                        tint = if (item.isLocalBookmarked) palette.accent else palette.textMuted.copy(alpha = 0.72f),
                        modifier = Modifier
                            .size(17.dp)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onBookmarkClick()
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedAuthorAvatar(
    avatarUrl: String,
    fallbackInitial: String,
    avatarSize: Dp,
) {
    val palette = LocalBiliPurePalette.current
    if (avatarUrl.isNotBlank()) {
        AsyncImage(
            model = avatarUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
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
                .background(palette.bgElevated)
                .border(0.6.dp, palette.divider, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = fallbackInitial.take(1).uppercase(Locale.ROOT),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textSecondary,
            )
        }
    }
}

private val MULTI_PLATFORM_CONTENT_REASONS = listOf(
    "软文广告", "标题党",
    "不实炒作", "AI生成",
    "内容低俗", "分区错误",
    "内容质量差", "内容不适",
)

/**
 * Multi-Platform Interest Feedback Bottom Sheet:
 * - Displays real algorithm-generated Recommendation Reason
 * - Restores all 8 content-issue reason chips + custom muted-keyword input
 * - Supports positive/negative tags, block author, reduce platform, disable platform, local bookmark, open original URL
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MultiPlatformFeedbackSheet(
    item: FeedItem,
    onDismiss: () -> Unit,
    onLikeSimilar: (tag: String) -> Unit,
    onDislikeItem: () -> Unit,
    onDislikeTopic: (tag: String) -> Unit,
    onBlockAuthor: (author: String) -> Unit,
    onReducePlatform: (FeedPlatform) -> Unit,
    onDisablePlatform: (FeedPlatform) -> Unit,
    onSubmitContentReasons: (reasons: List<String>) -> Unit = {},
    onMuteKeyword: (keyword: String) -> Unit = {},
    onToggleBookmark: () -> Unit,
    onOpenOriginal: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val topicTag = item.secondaryCategory.ifBlank { item.primaryCategoryTab().label }
    val selectedReasons = remember(item.globalId) { mutableStateListOf<String>() }
    var customKeyword by remember(item.globalId) { mutableStateOf("") }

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
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Truthful Recommendation Reason Banner
            if (item.recommendationReason.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.accentSoft.copy(alpha = if (palette.isDark) 0.45f else 0.7f))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                    Column {
                        Text("推荐原因", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = palette.accent)
                        Text(item.recommendationReason, fontSize = 12.5.sp, color = palette.textPrimary)
                    }
                }
            }

            // Quick Actions Row (Local Bookmark + Open Original)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FeedbackActionPill(
                    label = if (item.isLocalBookmarked) "已收藏至本地" else "收藏至本地",
                    highlight = item.isLocalBookmarked,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleBookmark()
                        onDismiss()
                    },
                )
                FeedbackActionPill(
                    label = if (item.platform == FeedPlatform.ZHIHU) "查看知乎原文" else "查看原文",
                    highlight = false,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onOpenOriginal()
                        onDismiss()
                    },
                )
            }

            // Positive & Negative Interest Feedback
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FeedbackActionPill(
                    label = "多推「$topicTag」",
                    highlight = true,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onLikeSimilar(topicTag)
                        onDismiss()
                    },
                )
                FeedbackActionPill(
                    label = "不感兴趣",
                    highlight = false,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDislikeItem()
                        onDismiss()
                    },
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FeedbackActionPill(
                    label = "减少「$topicTag」",
                    highlight = false,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDislikeTopic(topicTag)
                        onDismiss()
                    },
                )
                FeedbackActionPill(
                    label = "屏蔽作者：${item.authorName.take(8)}",
                    highlight = false,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onBlockAuthor(item.authorName)
                        onDismiss()
                    },
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FeedbackActionPill(
                    label = "减少 ${item.platform.displayName} 推荐",
                    highlight = false,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onReducePlatform(item.platform)
                        onDismiss()
                    },
                )
                FeedbackActionPill(
                    label = "关闭 ${item.platform.displayName} 来源",
                    highlight = false,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDisablePlatform(item.platform)
                        onDismiss()
                    },
                )
            }

            HorizontalDivider(color = palette.divider, thickness = 0.7.dp)

            // Restored 8 Content Issue Reason Chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "内容反馈（可多选）",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MULTI_PLATFORM_CONTENT_REASONS.forEach { reason ->
                        val active = reason in selectedReasons
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (active) {
                                        if (palette.isDark) Color(0xFF3A2930) else Color(0xFF1F222A)
                                    } else {
                                        palette.bgElevated
                                    }
                                )
                                .border(
                                    0.7.dp,
                                    if (active) Color.Transparent else palette.divider,
                                    RoundedCornerShape(8.dp),
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (active) selectedReasons.remove(reason) else selectedReasons.add(reason)
                                }
                                .padding(horizontal = 11.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = reason,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (active) Color.White else palette.textPrimary,
                            )
                        }
                    }
                }
                if (selectedReasons.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accentFill)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSubmitContentReasons(selectedReasons.toList())
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "提交内容反馈（已选 ${selectedReasons.size} 项）",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.onAccentFill,
                        )
                    }
                }
            }

            // Restored Custom Muted Keyword Input
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "屏蔽关键词（跨平台生效）",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.bgElevated)
                            .border(0.7.dp, palette.divider, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (customKeyword.isEmpty()) {
                            Text(
                                text = "输入不想看到的词，如「抽卡」「某游戏名」",
                                fontSize = 12.sp,
                                color = palette.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = customKeyword,
                            onValueChange = { customKeyword = it.take(24) },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 13.sp, color = palette.textPrimary),
                            cursorBrush = SolidColor(palette.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    val kw = customKeyword.trim()
                                    if (kw.isNotBlank()) {
                                        onMuteKeyword(kw)
                                        onDismiss()
                                    }
                                },
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (customKeyword.isNotBlank()) palette.accentFill else palette.bgElevated)
                            .clickable(enabled = customKeyword.isNotBlank()) {
                                val kw = customKeyword.trim()
                                if (kw.isNotBlank()) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onMuteKeyword(kw)
                                    onDismiss()
                                }
                            }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "屏蔽",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (customKeyword.isNotBlank()) palette.onAccentFill else palette.textMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedbackActionPill(
    label: String,
    highlight: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlight) palette.accentSoft else palette.bgElevated)
            .border(0.7.dp, if (highlight) palette.accent.copy(alpha = 0.5f) else palette.divider, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Medium,
            color = if (highlight) palette.accent else palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Native In-App Reader for External Platforms (GCORES / Chuapp / ITHome / Ifanr / V2EX / Bangumi / Zhihu):
 * - Reuses MikuMiku's clean reading typography & ImageGalleryLightboxDialog
 * - Displays native sanitized blocks when permitted, or clear summary + Custom Tabs "阅读原文" button
 * - Preserves authentic author attribution & original link; hides unsupported comment tabs
 */
@Composable
fun ExternalFeedReaderScreen(
    item: FeedItem,
    feedAggregator: FeedAggregator,
    bottomBarClearance: Dp,
    onToggleBookmark: (FeedItem) -> Unit,
    onOpenAnimeHub: () -> Unit,
    onOpenOriginalUrl: ((url: String, title: String) -> Unit)? = null,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val stablePosId = remember(item.globalId) { item.stableLongKey() }
    val savedPos = remember(stablePosId) { ArticleReadingPositionStore.get(stablePosId) }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = savedPos?.first ?: 0,
        initialFirstVisibleItemScrollOffset = savedPos?.second ?: 0,
    )
    var detail by remember(item.globalId) { mutableStateOf<FeedDetailResult?>(null) }
    var isLoading by remember(item.globalId) { mutableStateOf(true) }
    var bookmarked by remember(item.globalId, item.isLocalBookmarked) { mutableStateOf(item.isLocalBookmarked) }
    var previewGallery by remember { mutableStateOf<ImageGalleryState?>(null) }

    // Persist reading scroll position + record genuine read dwell (>= 15s) into third-party interest profile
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

    LaunchedEffect(item.globalId) {
        isLoading = true
        detail = runCatching { feedAggregator.fetchDetail(item) }.getOrNull()
        isLoading = false
    }

    val activeItem = detail?.item ?: item
    val blocks = detail?.blocks.orEmpty()
    val allImages = detail?.originImages?.ifEmpty { activeItem.allDisplayImages() } ?: activeItem.allDisplayImages()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Minimalist Top Reader Bar matching BiliArticleReaderScreen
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
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(palette.bgElevated)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = activeItem.platform.displayName,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                )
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
                        onToggleBookmark(activeItem)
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

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(palette.bgElevated)
                    .clickable {
                        shareExternalArticle(context, activeItem.title, activeItem.originalUrl)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Share, contentDescription = "分享原文", tint = palette.textPrimary, modifier = Modifier.size(17.dp))
            }

            if (activeItem.originalUrl.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(50))
                        .background(palette.accentSoft)
                        .clickable {
                            if (onOpenOriginalUrl != null) {
                                onOpenOriginalUrl(activeItem.originalUrl, activeItem.title)
                            } else if (activeItem.platform == FeedPlatform.ZHIHU) {
                                openZhihuUrlPreferringApp(context, activeItem.originalUrl)
                            } else {
                                openExternalUrlInCustomTab(context, activeItem.originalUrl)
                            }
                        }
                        .padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                    Text(
                        text = if (activeItem.platform == FeedPlatform.ZHIHU) "知乎原文" else "原文",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accent,
                    )
                }
            }
        }

        HorizontalDivider(color = palette.divider, thickness = 0.7.dp)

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
                    bottom = bottomBarClearance + 36.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "reader_header") {
                    if (activeItem.platform == FeedPlatform.BANGUMI) {
                        // Dedicated Anime Subject detail header (vertical poster + rating + air schedule)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            if (activeItem.coverUrl.isNotBlank()) {
                                AsyncImage(
                                    model = activeItem.coverUrl,
                                    contentDescription = activeItem.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 96.dp, height = 136.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.bgElevated)
                                        .clickable {
                                            previewGallery = ImageGalleryState(listOf(activeItem.coverUrl), 0)
                                        },
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = activeItem.title,
                                    fontSize = 18.sp,
                                    lineHeight = 25.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary,
                                )
                                activeItem.ratingScore?.takeIf { it > 0.0 }?.let { score ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(Icons.Rounded.Star, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(16.dp))
                                        Text(
                                            text = String.format(Locale.US, "%.1f", score),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.textPrimary,
                                        )
                                        activeItem.ratingCount?.takeIf { it > 0 }?.let { votes ->
                                            Text("（$votes 人评分）", fontSize = 11.5.sp, color = palette.textMuted)
                                        }
                                    }
                                }
                                if (activeItem.airInfo.isNotBlank()) {
                                    Text(text = activeItem.airInfo, fontSize = 12.sp, color = palette.textSecondary)
                                }
                                Text(
                                    text = "Bangumi 番剧资料条目",
                                    fontSize = 11.sp,
                                    color = palette.textMuted,
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = activeItem.title,
                                fontSize = 19.sp,
                                lineHeight = 27.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FeedAuthorAvatar(
                                    avatarUrl = activeItem.authorAvatar,
                                    fallbackInitial = activeItem.authorName.take(1).ifBlank { activeItem.platform.displayName.take(1) },
                                    avatarSize = 26.dp,
                                )
                                Column {
                                    Text(
                                        text = activeItem.authorName.ifBlank { activeItem.platform.displayName },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.textPrimary,
                                    )
                                    val sub = listOfNotNull(
                                        activeItem.platform.displayName,
                                        formatRelativeFeedTime(activeItem.publishTimeSec).takeIf { it.isNotBlank() },
                                        activeItem.secondaryCategory.takeIf { it.isNotBlank() },
                                    ).joinToString(" · ")
                                    Text(text = sub, fontSize = 11.sp, color = palette.textMuted)
                                }
                            }
                        }
                    }
                }

            if (isLoading && blocks.isEmpty()) {
                item(key = "reader_loading") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        WhiteCardRefreshLoader(badgeSize = 40.dp, iconSize = 22.dp)
                    }
                }
            } else {
                itemsIndexed(blocks, key = { idx, _ -> "blk_$idx" }) { _, block ->
                    when (block) {
                        is BiliArticleBlock.Heading -> Text(
                            text = block.text,
                            fontSize = 16.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        is BiliArticleBlock.Paragraph -> Text(
                            text = block.text,
                            fontSize = 15.sp,
                            lineHeight = 25.sp,
                            color = palette.textPrimary.copy(alpha = 0.92f),
                        )
                        is BiliArticleBlock.Quote -> Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.bgElevated)
                                .border(0.7.dp, palette.divider, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = block.text,
                                fontSize = 13.5.sp,
                                lineHeight = 21.sp,
                                color = palette.textSecondary,
                            )
                        }
                        is BiliArticleBlock.Image -> {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                AsyncImage(
                                    model = block.url,
                                    contentDescription = block.caption.ifBlank { null },
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.bgElevated)
                                        .clickable {
                                            val startIdx = allImages.indexOf(block.url).coerceAtLeast(0)
                                            val imgs = allImages.ifEmpty { listOf(block.url) }
                                            previewGallery = ImageGalleryState(imgs, startIdx)
                                        },
                                )
                                if (block.caption.isNotBlank()) {
                                    Text(
                                        text = block.caption,
                                        fontSize = 11.5.sp,
                                        color = palette.textMuted,
                                    )
                                }
                            }
                        }
                        BiliArticleBlock.Divider -> HorizontalDivider(color = palette.divider, thickness = 0.7.dp)
                    }
                }
            }

            // Attribution + Summary-only notice + Original Link / Bangumi Kazumi CTA
            item(key = "reader_footer") {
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
                    Text(
                        text = if (detail?.isSummaryOnly == true) {
                            "该来源仅提供公开摘要，完整内容与互动请前往 ${activeItem.platform.displayName} 原文查看。"
                        } else {
                            "内容来源：${activeItem.platform.displayName} · 原作者：${activeItem.authorName.ifBlank { activeItem.platform.displayName }}（版权归原作者及原平台所有）"
                        },
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = palette.textSecondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (activeItem.originalUrl.isNotBlank()) {
                            Button(
                                onClick = {
                                    if (onOpenOriginalUrl != null) {
                                        onOpenOriginalUrl(activeItem.originalUrl, activeItem.title)
                                    } else if (activeItem.platform == FeedPlatform.ZHIHU) {
                                        openZhihuUrlPreferringApp(context, activeItem.originalUrl)
                                    } else {
                                        openExternalUrlInCustomTab(context, activeItem.originalUrl)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill),
                                modifier = Modifier.weight(1f).height(42.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (activeItem.platform == FeedPlatform.ZHIHU) "查看知乎原文" else "阅读原文",
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        if (activeItem.platform == FeedPlatform.BANGUMI) {
                            Button(
                                onClick = onOpenAnimeHub,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accentSoft, contentColor = palette.accent),
                                modifier = Modifier.weight(1f).height(42.dp),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("去追番", fontWeight = FontWeight.SemiBold)
                            }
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

/**
 * Local Third-Party Bookmarks Manager Sheet:
 * - Filter by platform, keyword search, sorted by saved time desc
 * - Supports opening in native reader, removing bookmark, and opening original URL
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalFeedBookmarksSheet(
    feedAggregator: FeedAggregator,
    onOpenItem: (FeedItem) -> Unit,
    onBookmarkToggled: (FeedItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    var selectedPlatform by remember { mutableStateOf<FeedPlatform?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var refreshTick by remember { mutableStateOf(0) }
    var bookmarks by remember { mutableStateOf<List<FeedItem>>(emptyList()) }

    LaunchedEffect(selectedPlatform, searchQuery, refreshTick) {
        bookmarks = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            feedAggregator.loadLocalBookmarks(
                platformFilter = selectedPlatform,
                query = searchQuery,
                limit = 120,
            )
        }
    }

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
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "本地图文收藏（${bookmarks.size}）",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )

            // Keyword Search Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.bgElevated)
                    .border(0.7.dp, palette.divider, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (searchQuery.isEmpty()) {
                    Text("搜索已收藏的标题或作者…", fontSize = 12.sp, color = palette.textMuted)
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it.take(40) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 13.sp, color = palette.textPrimary),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Platform Filter Row
            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                item(key = "bm_all") {
                    val active = selectedPlatform == null
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) palette.accentSoft else palette.bgElevated)
                            .clickable { selectedPlatform = null }
                            .padding(horizontal = 11.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "全部",
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) palette.accent else palette.textSecondary,
                        )
                    }
                }
                items(FeedPlatform.thirdPartyPlatforms, key = { "bm_${it.id}" }) { plat ->
                    val active = selectedPlatform == plat
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) palette.accentSoft else palette.bgElevated)
                            .clickable { selectedPlatform = plat }
                            .padding(horizontal = 11.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = plat.displayName,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) palette.accent else palette.textSecondary,
                        )
                    }
                }
            }

            if (bookmarks.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (searchQuery.isNotBlank()) "未找到匹配的本地收藏" else "暂无本地图文收藏",
                        fontSize = 13.sp,
                        color = palette.textMuted,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(bookmarks, key = { it.globalId }) { bm ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.bgElevated)
                                .border(0.6.dp, palette.divider, RoundedCornerShape(12.dp))
                                .clickable {
                                    onDismiss()
                                    onOpenItem(bm)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = bm.title,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = listOfNotNull(
                                        bm.platform.displayName,
                                        bm.authorName.takeIf { it.isNotBlank() },
                                        formatRelativeFeedTime(bm.publishTimeSec).takeIf { it.isNotBlank() },
                                    ).joinToString(" · "),
                                    fontSize = 11.sp,
                                    color = palette.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Bookmark,
                                contentDescription = "取消收藏",
                                tint = palette.accent,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable {
                                        onBookmarkToggled(bm)
                                        refreshTick++
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}
