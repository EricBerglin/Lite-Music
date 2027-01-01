package com.bilipure.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.SubcomposeAsyncImage
import com.bilipure.music.core.live.FollowedLiveAggregator
import com.bilipure.music.core.live.FollowedLiveCapsuleItem
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LivePlatformVisualStyle
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.live.PlatformLiveCapsuleGroup
import com.bilipure.music.ui.theme.LocalReducedMotion
import com.bilipure.music.ui.theme.pressableScale
import kotlin.random.Random

/**
 * X Spaces-style Cross-Platform Grouped Followed Live Capsules Horizontal Rail.
 *
 * - Groups all currently LIVE followed anchors by [LivePlatform] into platform aggregate capsules.
 * - Each capsule displays up to 3 overlapping avatars of top/most-watched live anchors on that platform,
 *   the featured most-watched anchor headline ("<谁谁> 正在直播" / "<谁谁> 等N人正在直播"), and live wave bars.
 * - Tapping a platform capsule opens an X Spaces-style bottom sheet listing ALL live followed anchors
 *   for that platform plus live recommended unfollowed anchors, with a bottom "立即观看" pill button
 *   that randomly jumps into a live room from that platform.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FollowedLiveCapsuleRow(
    items: List<FollowedLiveCapsuleItem>,
    isDark: Boolean,
    isAnimationActive: Boolean = true,
    listState: LazyListState = rememberLazyListState(),
    onCapsuleClick: (FollowedLiveCapsuleItem) -> Unit,
    onOpenRecommendedRoom: ((LiveRoom) -> Unit)? = null,
    onLoadRecommendedRooms: (suspend (LivePlatform, List<FollowedLiveCapsuleItem>) -> List<LiveRoom>)? = null,
    onOpenAnchorProfile: (FollowedLiveCapsuleItem) -> Unit,
    onTogglePin: (FollowedLiveCapsuleItem) -> Unit,
    onHideTemporarily: (FollowedLiveCapsuleItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    val haptic = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current
    val groups = remember(items) { FollowedLiveAggregator.groupByPlatform(items) }

    var activeSheetPlatform by remember { mutableStateOf<LivePlatform?>(null) }
    var longPressedItem by remember { mutableStateOf<FollowedLiveCapsuleItem?>(null) }

    LazyRow(
        state = listState,
        modifier = modifier
            .fillMaxWidth()
            .height(FOLLOWED_LIVE_RAIL_HEIGHT),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(
            items = groups,
            key = { "plat_group_${it.platform.id}" },
            contentType = { "platform_live_capsule_group" },
        ) { group ->
            val style = remember(group.platform) { LivePlatformVisualStyle.of(group.platform) }
            val gradientBrush = remember(group.platform, isDark) {
                Brush.horizontalGradient(style.gradientColors(isDark))
            }
            val borderColor = style.borderColor(isDark)
            val ringColor = style.avatarRingColor(isDark)
            val textColor = style.textColor(isDark)
            val waveColor = style.waveColor(isDark)

            val preview = group.previewAnchors
            val featuredName = group.featuredAnchor.anchorName
            val headline = if (group.count > 1) {
                "$featuredName 等${group.count}人在直播"
            } else {
                "$featuredName 正在直播"
            }

            Row(
                modifier = Modifier
                    .height(38.dp)
                    .widthIn(min = 140.dp, max = 274.dp)
                    .pressableScale(0.96f)
                    .clip(CircleShape)
                    .background(gradientBrush)
                    .border(width = 0.9.dp, color = borderColor, shape = CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        activeSheetPlatform = group.platform
                    }
                    .padding(start = 5.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Up to 3 overlapping circular avatars + platform corner badge on the right-most avatar
                val avatarSize = 28.dp
                val overlapStep = 19.dp
                val stackWidth = avatarSize + overlapStep * (preview.size - 1).coerceAtLeast(0)
                Box(
                    modifier = Modifier
                        .width(stackWidth + 2.dp)
                        .height(30.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    preview.forEachIndexed { idx, anchor ->
                        Box(
                            modifier = Modifier
                                .offset(x = overlapStep * idx)
                                .zIndex((preview.size - idx).toFloat())
                                .size(avatarSize)
                                .clip(CircleShape)
                                .background(if (isDark) Color(0xFF14141A) else Color.White)
                                .border(1.5.dp, ringColor, CircleShape)
                                .padding(1.5.dp)
                                .clip(CircleShape)
                                .background(style.brandColor.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CapsuleAvatarImage(
                                avatarUrl = anchor.anchorAvatar,
                                anchorName = anchor.anchorName,
                                fallbackBadge = style.shortBadge,
                                textColor = textColor,
                                size = avatarSize - 3.dp,
                                fontSize = 10.sp,
                            )
                        }
                    }

                    // Corner mini platform mark on the bottom-right of the avatar cluster
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .zIndex(10f)
                            .size(13.dp)
                            .clip(CircleShape)
                            .background(style.brandColor)
                            .border(1.dp, if (isDark) Color(0xFF0A0A0E) else Color.White, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        val badgeFg = if (group.platform == LivePlatform.DOUYU) Color(0xFF1F1602) else Color.White
                        Text(
                            text = style.shortBadge,
                            color = badgeFg,
                            fontSize = 7.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 8.sp,
                        )
                    }
                }

                // Featured most-watched anchor headline
                Text(
                    text = headline,
                    color = textColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )

                // Live animated soundwave bars
                LiveCapsuleWaveIcon(
                    color = waveColor,
                    animate = isAnimationActive && !reducedMotion,
                )
            }
        }
    }

    // X Spaces-Style Platform Live Bottom Sheet (Figure 2)
    val sheetPlatform = activeSheetPlatform
    val sheetGroup = remember(sheetPlatform, groups) {
        sheetPlatform?.let { p -> groups.firstOrNull { it.platform == p } }
    }
    if (sheetGroup != null) {
        PlatformLiveSpacesBottomSheet(
            group = sheetGroup,
            isDark = isDark,
            onDismiss = { activeSheetPlatform = null },
            onLoadRecommendedRooms = onLoadRecommendedRooms,
            onClickFollowedAnchor = { item ->
                activeSheetPlatform = null
                onCapsuleClick(item)
            },
            onLongClickFollowedAnchor = { item ->
                longPressedItem = item
            },
            onClickRecommendedRoom = { room ->
                activeSheetPlatform = null
                if (onOpenRecommendedRoom != null) {
                    onOpenRecommendedRoom(room)
                } else {
                    // Fallback through capsule callback if host didn't wire separate room opener
                    onCapsuleClick(
                        FollowedLiveCapsuleItem(
                            dedupKey = room.globalId,
                            platform = room.platform,
                            anchorKey = room.globalId,
                            roomId = room.roomId,
                            anchorUid = room.anchorUid,
                            anchorName = room.anchorName,
                            anchorAvatar = room.anchorAvatar,
                            liveTitle = room.title,
                            areaName = room.areaName,
                            room = room,
                            isFromPlatformAccount = false,
                            isFromLocalFollow = false,
                        ),
                    )
                }
            },
        )
    }

    // Long-press quick action sheet (NEVER triggers accidental platform unfollow!)
    val target = longPressedItem
    if (target != null) {
        val style = remember(target.platform) { LivePlatformVisualStyle.of(target.platform) }
        ModalBottomSheet(
            onDismissRequest = { longPressedItem = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = if (isDark) Color(0xFF16161D) else Color.White,
        ) {
            val primaryInk = if (isDark) Color(0xFFF5F5F7) else Color(0xFF14151A)
            val secondaryInk = if (isDark) Color(0xFFA0A0AC) else Color(0xFF606470)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(style.brandColor),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${target.anchorName} · ${target.platform.displayName}",
                            color = primaryInk,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (target.liveTitle.isNotBlank()) {
                            Text(
                                text = target.liveTitle,
                                color = secondaryInk,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                HorizontalDivider(color = if (isDark) Color(0x16FFFFFF) else Color(0x14000000))
                CapsuleActionRow(
                    icon = Icons.Rounded.LiveTv,
                    label = "进入直播间",
                    tint = style.brandColor,
                    textColor = primaryInk,
                ) {
                    longPressedItem = null
                    activeSheetPlatform = null
                    onCapsuleClick(target)
                }
                CapsuleActionRow(
                    icon = Icons.Rounded.Person,
                    label = "查看主播主页",
                    tint = primaryInk,
                    textColor = primaryInk,
                ) {
                    longPressedItem = null
                    activeSheetPlatform = null
                    onOpenAnchorProfile(target)
                }
                CapsuleActionRow(
                    icon = Icons.Rounded.PushPin,
                    label = if (target.isPinned) "取消置顶显示" else "置顶显示在最前",
                    tint = primaryInk,
                    textColor = primaryInk,
                ) {
                    longPressedItem = null
                    onTogglePin(target)
                }
                CapsuleActionRow(
                    icon = Icons.Rounded.VisibilityOff,
                    label = "本次会话暂时隐藏",
                    tint = secondaryInk,
                    textColor = secondaryInk,
                ) {
                    longPressedItem = null
                    onHideTemporarily(target)
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun PlatformLiveSpacesBottomSheet(
    group: PlatformLiveCapsuleGroup,
    isDark: Boolean = true,
    onDismiss: () -> Unit,
    onLoadRecommendedRooms: (suspend (LivePlatform, List<FollowedLiveCapsuleItem>) -> List<LiveRoom>)?,
    onClickFollowedAnchor: (FollowedLiveCapsuleItem) -> Unit,
    onLongClickFollowedAnchor: (FollowedLiveCapsuleItem) -> Unit,
    onClickRecommendedRoom: (LiveRoom) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val style = remember(group.platform) { LivePlatformVisualStyle.of(group.platform) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var recommendedRooms by remember(group.platform) { mutableStateOf<List<LiveRoom>>(emptyList()) }
    var isLoadingRecommended by remember(group.platform) { mutableStateOf(onLoadRecommendedRooms != null) }
    var reloadNonce by remember(group.platform) { mutableStateOf(0) }

    LaunchedEffect(group.platform, reloadNonce) {
        if (onLoadRecommendedRooms == null) {
            isLoadingRecommended = false
            return@LaunchedEffect
        }
        isLoadingRecommended = true
        recommendedRooms = runCatching {
            onLoadRecommendedRooms(group.platform, group.anchors)
        }.getOrDefault(emptyList())
        isLoadingRecommended = false
    }

    val followedRows = remember(group.anchors) { group.anchors.chunked(3) }
    val recommendedRows = remember(recommendedRooms) { recommendedRooms.chunked(3) }

    val ctaGradient = remember(group.platform) {
        when (group.platform) {
            LivePlatform.BILIBILI -> Brush.horizontalGradient(listOf(Color(0xFFFF4D8D), Color(0xFF9333EA)))
            LivePlatform.HUYA -> Brush.horizontalGradient(listOf(Color(0xFFFF7A00), Color(0xFFFF3B6B)))
            LivePlatform.DOUYU -> Brush.horizontalGradient(listOf(Color(0xFFFF8A00), Color(0xFFFF4D6D)))
            LivePlatform.ACFUN -> Brush.horizontalGradient(listOf(Color(0xFFFD4C5D), Color(0xFFB833FF)))
            LivePlatform.TWITCH -> Brush.horizontalGradient(listOf(Color(0xFF5B4BFF), Color(0xFFA855F7)))
            LivePlatform.YOUTUBE -> Brush.horizontalGradient(listOf(Color(0xFFFF2D55), Color(0xFF9333EA)))
            else -> Brush.horizontalGradient(listOf(Color(0xFF4F46E5), Color(0xFFA855F7)))
        }
    }

    val sheetBg = if (isDark) Color(0xFF0C0C10) else Color(0xFFF6FAFF)
    val sheetInk = if (isDark) Color.White else Color(0xFF0F172A)
    val sheetSubInk = if (isDark) Color(0xFFB8B8C4) else Color(0xFF475569)
    val sheetMutedInk = if (isDark) Color(0xFF7D7D8A) else Color(0xFF7B8CA3)
    val sheetChipBg = if (isDark) Color(0xFF1A1A22) else Color(0xFFEAF3FE)
    val sheetChipBorder = if (isDark) Color(0x22FFFFFF) else Color(0x261D8BFF)
    val sheetDivider = if (isDark) Color(0x18FFFFFF) else Color(0x1A1D8BFF)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        contentColor = sheetInk,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(if (isDark) Color(0xFF34343E) else Color(0xFFC5D8EE)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .navigationBarsPadding(),
        ) {
            // Top bar: Left Close (X), Right Refresh recommended
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = sheetInk,
                        modifier = Modifier.size(23.dp),
                    )
                }

                if (onLoadRecommendedRooms != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(sheetChipBg)
                            .border(0.7.dp, sheetChipBorder, RoundedCornerShape(50))
                            .clickable(enabled = !isLoadingRecommended) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                reloadNonce++
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "换一批推荐",
                            tint = sheetSubInk,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "换一批推荐",
                            fontSize = 11.5.sp,
                            color = sheetSubInk,
                        )
                    }
                }
            }

            // Live pill badge + Bold Spaces title
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(sheetChipBg)
                        .border(0.8.dp, sheetChipBorder, RoundedCornerShape(6.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(style.brandColor),
                    )
                    Text(
                        text = "${group.platform.displayName} · 直播中",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = sheetInk,
                    )
                }

                Text(
                    text = "${group.platform.displayName} 正在直播 · ${group.count} 位关注",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = sheetInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Scrollable 3-column circular avatar grid: Followed Anchors + Recommended Unfollowed Anchors
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Section 1: Followed live anchors on this platform
                itemsIndexed(
                    items = followedRows,
                    key = { idx, row -> "sp_fol_${idx}_${row.first().dedupKey}" },
                ) { _, rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        for (i in 0 until 3) {
                            val item = rowItems.getOrNull(i)
                            if (item != null) {
                                val subtitle = when {
                                    item.isPinned -> "置顶 · ${item.areaName.ifBlank { "直播中" }}"
                                    item.lastWatchedAtMs > 0L -> "常看 · ${item.areaName.ifBlank { "直播中" }}"
                                    item.areaName.isNotBlank() -> item.areaName
                                    else -> "已关注"
                                }
                                SpacesAnchorAvatarCell(
                                    name = item.anchorName,
                                    avatarUrl = item.anchorAvatar,
                                    subtitle = subtitle,
                                    accentColor = style.brandColor,
                                    fallbackBadge = style.shortBadge,
                                    isFollowed = true,
                                    isDark = isDark,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onClickFollowedAnchor(item)
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onLongClickFollowedAnchor(item)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                // Section 2: Recommended unfollowed live anchors on this platform
                if (isLoadingRecommended || recommendedRooms.isNotEmpty()) {
                    item(key = "sp_rec_header") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            HorizontalDivider(color = sheetDivider, thickness = 0.7.dp)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "推荐开播主播",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = sheetInk,
                                )
                                Text(
                                    text = "未关注 · 热门发现",
                                    fontSize = 11.5.sp,
                                    color = sheetMutedInk,
                                )
                            }
                        }
                    }
                }

                if (isLoadingRecommended && recommendedRooms.isEmpty()) {
                    item(key = "sp_rec_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = style.brandColor,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = recommendedRows,
                        key = { idx, row -> "sp_rec_${idx}_${row.first().globalId}" },
                    ) { _, rowRooms ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            for (i in 0 until 3) {
                                val room = rowRooms.getOrNull(i)
                                if (room != null) {
                                    val sub = room.areaName.ifBlank {
                                        if (room.popularity > 0L) "${formatLivePopularity(room.popularity)}人气" else "推荐直播"
                                    }
                                    SpacesAnchorAvatarCell(
                                        name = room.anchorName,
                                        avatarUrl = room.anchorAvatar,
                                        subtitle = sub,
                                        accentColor = if (isDark) Color(0xFF5A5A68) else Color(0xFF94A3B8),
                                        fallbackBadge = style.shortBadge,
                                        isFollowed = false,
                                        isDark = isDark,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onClickRecommendedRoom(room)
                                        },
                                        onLongClick = null,
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Footer + Full-width "立即观看" random live entry pill button
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(sheetBg)
                    .padding(horizontal = 20.dp)
                    .padding(top = 10.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "点击任意主播头像进入直播间，点击下方按钮将随机进入一个正在开播的${group.platform.displayName}直播间。",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = sheetMutedInk,
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .pressableScale(0.97f)
                        .clip(CircleShape)
                        .background(ctaGradient)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val allCandidatesCount = group.anchors.size + recommendedRooms.size
                            if (allCandidatesCount > 0) {
                                val pickIndex = Random.nextInt(allCandidatesCount)
                                if (pickIndex < group.anchors.size) {
                                    onClickFollowedAnchor(group.anchors[pickIndex])
                                } else {
                                    onClickRecommendedRoom(recommendedRooms[pickIndex - group.anchors.size])
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "立即观看",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpacesAnchorAvatarCell(
    name: String,
    avatarUrl: String,
    subtitle: String,
    accentColor: Color,
    fallbackBadge: String,
    isFollowed: Boolean,
    isDark: Boolean = true,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(66.dp)
                .clip(CircleShape)
                .background(if (isDark) Color(0xFF23232C) else Color(0xFFEAF3FE))
                .border(
                    width = if (isFollowed) 2.dp else 1.dp,
                    color = if (isFollowed) accentColor else if (isDark) Color(0x36FFFFFF) else Color(0x331D8BFF),
                    shape = CircleShape,
                )
                .padding(if (isFollowed) 2.5.dp else 1.dp)
                .clip(CircleShape)
                .background(if (isDark) Color(0xFF2A2A34) else Color.White),
            contentAlignment = Alignment.Center,
        ) {
            CapsuleAvatarImage(
                avatarUrl = avatarUrl,
                anchorName = name,
                fallbackBadge = fallbackBadge,
                textColor = if (isDark) Color.White else Color(0xFF0F172A),
                size = 62.dp,
                fontSize = 20.sp,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 2.dp),
        ) {
            Text(
                text = name,
                color = if (isDark) Color.White else Color(0xFF0F172A),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (isFollowed) {
                Icon(
                    imageVector = Icons.Rounded.Verified,
                    contentDescription = "已关注",
                    tint = accentColor,
                    modifier = Modifier.size(13.dp),
                )
            }
        }

        Text(
            text = subtitle,
            color = if (isDark) Color(0xFF8C8C98) else Color(0xFF64748B),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CapsuleAvatarImage(
    avatarUrl: String,
    anchorName: String,
    fallbackBadge: String,
    textColor: Color,
    size: Dp,
    fontSize: androidx.compose.ui.unit.TextUnit,
) {
    val fallbackInitial = anchorName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: fallbackBadge
    if (avatarUrl.isNotBlank()) {
        SubcomposeAsyncImage(
            model = avatarUrl,
            contentDescription = anchorName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape),
            error = {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = fallbackInitial,
                        color = textColor,
                        fontSize = fontSize,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            loading = {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = fallbackInitial,
                        color = textColor.copy(alpha = 0.7f),
                        fontSize = fontSize,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
        )
    } else {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = fallbackInitial,
                color = textColor,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

val FOLLOWED_LIVE_RAIL_HEIGHT = 46.dp

@Composable
private fun CapsuleActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    textColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text(text = label, color = textColor, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun LiveCapsuleWaveIcon(
    color: Color,
    animate: Boolean,
) {
    if (!animate) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(12.dp),
        ) {
            Box(Modifier.width(2.dp).height(6.dp).clip(CircleShape).background(color))
            Box(Modifier.width(2.dp).height(11.dp).clip(CircleShape).background(color))
            Box(Modifier.width(2.dp).height(7.dp).clip(CircleShape).background(color))
        }
        return
    }
    val transition = rememberInfiniteTransition(label = "liveWave")
    val bar1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(520, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "b1",
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.40f,
        animationSpec = infiniteRepeatable(
            animation = tween(460, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "b2",
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.90f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "b3",
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(12.dp),
    ) {
        Box(Modifier.width(2.dp).height((11f * bar1).dp).clip(CircleShape).background(color))
        Box(Modifier.width(2.dp).height((11f * bar2).dp).clip(CircleShape).background(color))
        Box(Modifier.width(2.dp).height((11f * bar3).dp).clip(CircleShape).background(color))
    }
}
