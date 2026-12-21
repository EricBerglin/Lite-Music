package com.bilipure.music.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.live.LiveAnchor
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LiveRepository
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.live.LiveRoomStatus
import com.bilipure.music.core.live.twitch.TWITCH_BRAND_COLOR_HEX
import com.bilipure.music.ui.components.LiveRoomCard
import com.bilipure.music.ui.components.SpinningRefreshArrow
import com.bilipure.music.ui.components.WhiteCardRefreshLoader
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

private enum class LiveSearchTab(val label: String) {
    ALL("综合"),
    ROOMS("直播间"),
    ANCHORS("主播"),
}

/**
 * Dedicated Bilibili Live Search Screen:
 * - Isolated from ordinary video search (`liveSearchHistory` persisted separately).
 * - Automatically detects pasted Room IDs or `https://live.bilibili.com/<id>` URLs for 1-tap room jump.
 * - Supports `综合` / `直播间` / `主播` tabs, live-first ordering, input debounce, stale-request cancellation, and pagination.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveSearchScreen(
    liveRepository: LiveRepository,
    searchHistory: List<String>,
    onSaveHistory: (String) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onOpenRoom: (LiveRoom) -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val gridState = rememberLazyGridState()

    var query by remember { mutableStateOf("") }
    var activeQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf(LiveSearchTab.ALL) }
    var rooms by remember { mutableStateOf<List<LiveRoom>>(emptyList()) }
    var anchors by remember { mutableStateOf<List<LiveAnchor>>(emptyList()) }
    var page by remember { mutableIntStateOf(1) }
    var hasMore by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var searchJob by remember { mutableStateOf<Job?>(null) }

    val directRoomId = remember(query) { liveRepository.parseRoomIdFromInput(query) }

    fun executeSearch(raw: String, saveToHistory: Boolean = true) {
        val clean = raw.trim()
        if (clean.isBlank()) return
        searchJob?.cancel()
        activeQuery = clean
        if (saveToHistory) onSaveHistory(clean)
        keyboard?.hide()
        isLoading = true
        isLoadingMore = false
        errorMsg = null
        page = 1

        searchJob = scope.launch {
            val res = runCatching { liveRepository.searchLive(clean, page = 1) }
            res.onSuccess { sr ->
                rooms = sr.rooms
                anchors = sr.anchors
                hasMore = sr.hasMoreRooms || sr.hasMoreAnchors
                isLoading = false
            }.onFailure { err ->
                errorMsg = err.message ?: "直播搜索失败，请稍后重试"
                isLoading = false
            }
        }
    }

    fun loadMore() {
        if (activeQuery.isBlank() || isLoading || isLoadingMore || !hasMore) return
        val nextPage = page + 1
        isLoadingMore = true
        val existingRoomIds = rooms.mapTo(HashSet()) { it.globalId }
        val existingAnchorIds = anchors.mapTo(HashSet()) { it.globalId }
        scope.launch {
            runCatching { liveRepository.searchLive(activeQuery, page = nextPage) }
                .onSuccess { sr ->
                    val newRooms = sr.rooms.filterNot { it.globalId in existingRoomIds }
                    val newAnchors = sr.anchors.filterNot { it.globalId in existingAnchorIds }
                    if (newRooms.isNotEmpty() || newAnchors.isNotEmpty()) {
                        rooms = rooms + newRooms
                        anchors = anchors + newAnchors
                        page = nextPage
                        hasMore = sr.hasMoreRooms || sr.hasMoreAnchors
                    } else {
                        hasMore = false
                    }
                    isLoadingMore = false
                }
                .onFailure { isLoadingMore = false }
        }
    }

    BackHandler { onBack() }

    LaunchedEffect(Unit) {
        delay(120L)
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(gridState, activeQuery) {
        snapshotFlow {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            last to info.totalItemsCount
        }
            .distinctUntilChanged()
            .filter { (last, total) -> activeQuery.isNotBlank() && total > 3 && last >= total - 3 }
            .collect { loadMore() }
    }

    val platform = liveRepository.provider.platform
    val isTwitch = platform == LivePlatform.TWITCH
    val accentColor = if (isTwitch) Color(TWITCH_BRAND_COLOR_HEX) else palette.accent
    val accentFillColor = if (isTwitch) Color(TWITCH_BRAND_COLOR_HEX) else palette.accentFill
    val onAccentFillColor = if (isTwitch) Color.White else palette.onAccentFill

    val hotSuggestions = remember(isTwitch) {
        if (isTwitch) {
            listOf("Just Chatting", "League of Legends", "VALORANT", "Minecraft", "Music", "VTuber", "Genshin Impact", "Apex Legends")
        } else {
            listOf("虚拟主播", "原神", "英雄联盟", "星穹铁道", "明日方舟", "音乐电台", "初音未来", "独立游戏")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.feedPageBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(palette.bgElevated)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(50))
                    .background(palette.bgSurface)
                    .border(0.8.dp, palette.divider, RoundedCornerShape(50))
                    .padding(start = 12.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(17.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = if (isTwitch) "搜索 Twitch 主播、游戏或粘贴 twitch.tv/频道名" else "搜索主播、直播间、分区或粘贴直播间号/链接",
                            fontSize = 12.5.sp,
                            color = palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 13.5.sp, color = palette.textPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { executeSearch(query) }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "清空",
                        tint = palette.textMuted,
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .clickable {
                                query = ""
                                activeQuery = ""
                                rooms = emptyList()
                                anchors = emptyList()
                                errorMsg = null
                            }
                            .padding(2.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(50))
                        .background(accentFillColor)
                        .clickable { executeSearch(query) }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("搜索", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = onAccentFillColor)
                }
            }
        }

        // Instant Direct Room Jump Card when user enters a numeric room ID, live.bilibili.com, or twitch.tv/<login> link
        if (directRoomId != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .pressableScale(0.98f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = if (palette.isDark) 0.18f else 0.10f))
                    .border(0.9.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSaveHistory(directRoomId)
                        onOpenRoom(
                            LiveRoom(
                                platform = platform,
                                roomId = directRoomId,
                                title = if (isTwitch) "$directRoomId 的 Twitch 频道" else "直播间 $directRoomId",
                                coverUrl = "",
                                anchorName = if (isTwitch) directRoomId else "",
                                status = LiveRoomStatus.UNKNOWN,
                                channelLogin = if (isTwitch) directRoomId else "",
                            )
                        )
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.LiveTv, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isTwitch) "直达 Twitch 频道：$directRoomId" else "直达 B 站直播间：$directRoomId",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                    )
                    Text(
                        text = if (isTwitch) "点击直接打开官方播放器并检测实时开播状态" else "点击直接解析房间真实 ID 与开播状态",
                        fontSize = 11.sp,
                        color = palette.textSecondary,
                    )
                }
            }
        }

        if (activeQuery.isBlank()) {
            // Search History + Recommended Hot Live Queries
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (searchHistory.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("直播搜索历史", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "清除历史",
                                tint = palette.textMuted,
                                modifier = Modifier
                                    .size(22.dp)
                                    .clickable(onClick = onClearHistory),
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            searchHistory.forEach { kw ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(palette.bgSurface)
                                        .border(0.6.dp, palette.divider, RoundedCornerShape(50))
                                        .clickable {
                                            query = kw
                                            executeSearch(kw, saveToHistory = false)
                                        }
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Text(kw, fontSize = 12.sp, color = palette.textPrimary)
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "删除",
                                        tint = palette.textMuted,
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clickable { onRemoveHistory(kw) },
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("热门直播探索", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        hotSuggestions.forEach { tag ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(palette.accentSoft)
                                    .clickable {
                                        query = tag
                                        executeSearch(tag)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(tag, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = palette.accent)
                            }
                        }
                    }
                }
            }
        } else {
            // Results Tabs: 综合 / 直播间 / 主播
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                LiveSearchTab.entries.forEach { tab ->
                    val active = tab == selectedTab
                    Column(
                        modifier = Modifier
                            .clickable(interactionSource = null, indication = null) { selectedTab = tab }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = tab.label,
                            fontSize = 13.5.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) palette.accent else palette.textSecondary,
                        )
                        Spacer(Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .height(2.2.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (active) palette.accent else Color.Transparent),
                        )
                    }
                }
            }
            HorizontalDivider(color = palette.divider, thickness = 0.6.dp)

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    WhiteCardRefreshLoader(badgeSize = 42.dp, iconSize = 22.dp)
                }
            } else if (errorMsg != null) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(errorMsg.orEmpty(), fontSize = 13.5.sp, color = palette.textSecondary)
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(palette.accentFill)
                            .clickable { executeSearch(activeQuery, saveToHistory = false) }
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                    ) {
                        Text("重新搜索", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.onAccentFill)
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val showAnchors = (selectedTab == LiveSearchTab.ALL || selectedTab == LiveSearchTab.ANCHORS) && anchors.isNotEmpty()
                    val showRooms = (selectedTab == LiveSearchTab.ALL || selectedTab == LiveSearchTab.ROOMS) && rooms.isNotEmpty()

                    if (showAnchors) {
                        item(span = { GridItemSpan(2) }, key = "s_anchors_title") {
                            Text("相关主播", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                        }
                        val displayAnchors = if (selectedTab == LiveSearchTab.ALL) anchors.take(4) else anchors
                        items(displayAnchors, span = { GridItemSpan(2) }, key = { "sa_${it.globalId}" }) { anchor ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.bgSurface)
                                    .border(0.6.dp, palette.divider, RoundedCornerShape(12.dp))
                                    .clickable {
                                        onOpenRoom(
                                            LiveRoom(
                                                platform = anchor.platform,
                                                roomId = anchor.roomId,
                                                title = anchor.liveTitle.ifBlank { "${anchor.name}的直播间" },
                                                coverUrl = anchor.avatarUrl,
                                                anchorName = anchor.name,
                                                anchorAvatar = anchor.avatarUrl,
                                                anchorUid = anchor.uid,
                                                areaName = anchor.areaName,
                                                status = if (anchor.isLive) LiveRoomStatus.LIVE else LiveRoomStatus.OFFLINE,
                                                channelLogin = if (anchor.platform == LivePlatform.TWITCH) anchor.roomId else "",
                                            )
                                        )
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                AnchorAvatarCircle(avatarUrl = anchor.avatarUrl, name = anchor.name, size = 38.dp)
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(anchor.name, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary, maxLines = 1)
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(if (anchor.isLive) palette.accentSoft else palette.bgElevated)
                                                .padding(horizontal = 5.dp, vertical = 1.dp),
                                        ) {
                                            Text(
                                                if (anchor.isLive) "直播中" else "未开播",
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (anchor.isLive) palette.accent else palette.textMuted,
                                            )
                                        }
                                    }
                                    Text(
                                        text = "房间 ${anchor.roomId}" + if (anchor.areaName.isNotBlank()) " · ${anchor.areaName}" else "",
                                        fontSize = 11.5.sp,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    if (showRooms) {
                        item(span = { GridItemSpan(2) }, key = "s_rooms_title") {
                            Text("直播间", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary, modifier = Modifier.padding(top = 4.dp))
                        }
                        items(rooms, key = { "sr_${it.globalId}" }) { room ->
                            LiveRoomCard(room = room, onClick = { onOpenRoom(room) })
                        }
                    }

                    if (!showAnchors && !showRooms) {
                        item(span = { GridItemSpan(2) }) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 64.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("未找到与「$activeQuery」相关的直播间或主播", fontSize = 13.sp, color = palette.textSecondary)
                            }
                        }
                    } else if (isLoadingMore) {
                        item(span = { GridItemSpan(2) }) {
                            Box(modifier = Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
                                SpinningRefreshArrow(spinning = true, iconSize = 16.dp, tint = palette.accent)
                            }
                        }
                    }
                }
            }
        }
    }
}
