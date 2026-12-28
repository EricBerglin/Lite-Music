package com.bilipure.music.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bilipure.music.core.live.LiveFollowedAnchor
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LiveRepository
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.live.LiveRoomStatus
import com.bilipure.music.core.live.twitch.TWITCH_BRAND_COLOR_HEX
import com.bilipure.music.core.live.twitch.TwitchAccountProfile
import com.bilipure.music.core.live.twitch.TwitchApiException
import com.bilipure.music.core.live.twitch.TwitchAuthManager
import com.bilipure.music.core.live.twitch.TwitchCategoryMapper
import com.bilipure.music.core.live.twitch.TwitchFollowedChannel
import com.bilipure.music.core.live.twitch.TwitchGameItem
import com.bilipure.music.core.live.twitch.TwitchLanguageFilter
import com.bilipure.music.core.live.twitch.TwitchPlaybackAdapter
import com.bilipure.music.core.live.twitch.TwitchProvider
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.ui.components.LiveRoomCard
import com.bilipure.music.ui.components.LiveRoomSkeletonCard
import com.bilipure.music.ui.components.formatLivePopularity
import com.bilipure.music.ui.screens.ebook.CustomTabsHelper
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

sealed interface TwitchTabSelection {
    val key: String
    val label: String

    data object Recommend : TwitchTabSelection {
        override val key: String = "recommend"
        override val label: String = "推荐"
    }

    data object Following : TwitchTabSelection {
        override val key: String = "following"
        override val label: String = "关注"
    }

    data class Category(
        val id: String,
        override val label: String,
    ) : TwitchTabSelection {
        override val key: String = "cat:$id"
    }
}

class TwitchHomeUiCache {
    var selection: TwitchTabSelection = TwitchTabSelection.Recommend
    var games: List<TwitchGameItem> = emptyList()
    val roomsByKey = mutableMapOf<String, List<LiveRoom>>()
    val pageByKey = mutableMapOf<String, Int>()
}

/**
 * Isolated Twitch Live Home Pane:
 * - Categories: 推荐 | 关注 | 游戏 | 聊天 | 音乐 | 虚拟主播 | 更多分类
 * - Language filter: 全部 | 中文 | 英文 | 日文 | 韩文 | 其他
 * - Uses Twitch brand color #9146FF locally without changing MikuMiku's global theme
 * - Completely isolated from Bilibili Live (network, cache, pagination, errors, follows)
 */
private enum class TwitchFollowSubTab(val label: String) {
    ALL_FOLLOWED("全部关注"),
    LIVE_FOLLOWED("正在直播"),
    LOCAL_FAVORITES("本地收藏"),
    HISTORY("历史"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TwitchLiveHomePane(
    twitchRepository: LiveRepository,
    twitchProvider: TwitchProvider,
    twitchAuthManager: TwitchAuthManager? = null,
    preferences: AppPreferences,
    uiCache: TwitchHomeUiCache,
    openFollowingSignal: Int = 0,
    showAccountDialogExternal: Boolean = false,
    onDismissAccountDialogExternal: () -> Unit = {},
    onOpenRoom: (LiveRoom) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val twitchPurple = Color(TWITCH_BRAND_COLOR_HEX)

    val workerUrl by preferences.twitchWorkerBaseUrl.collectAsState()
    val languageFilter = TwitchLanguageFilter.ALL

    val followedAnchors by twitchRepository.followedAnchors.collectAsState()
    val watchHistory by twitchRepository.watchHistory.collectAsState()
    val twitchAccount by (twitchAuthManager?.account ?: remember { kotlinx.coroutines.flow.MutableStateFlow<TwitchAccountProfile?>(null) }).collectAsState()
    val officialFollowed by (twitchAuthManager?.followedChannels ?: remember { kotlinx.coroutines.flow.MutableStateFlow<List<TwitchFollowedChannel>>(emptyList()) }).collectAsState()
    val isSyncingOfficialFollows by (twitchAuthManager?.isSyncingFollows ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
    val authErrorMsg by (twitchAuthManager?.authError ?: remember { kotlinx.coroutines.flow.MutableStateFlow<String?>(null) }).collectAsState()

    var selection by remember { mutableStateOf(uiCache.selection) }
    var topGames by remember { mutableStateOf(uiCache.games) }
    val cacheKeyNow = "${selection.key}:${languageFilter.id}"
    var rooms by remember { mutableStateOf(uiCache.roomsByKey[cacheKeyNow].orEmpty()) }
    var isLoading by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var requestSeq by remember { mutableIntStateOf(0) }
    var showMoreGamesSheet by remember { mutableStateOf(false) }
    var showWorkerConfigDialog by remember { mutableStateOf(false) }
    var showDirectChannelDialog by remember { mutableStateOf(false) }
    var followSubTab by remember { mutableStateOf(TwitchFollowSubTab.ALL_FOLLOWED) }
    val pageMap = remember { mutableStateMapOf<String, Int>().apply { putAll(uiCache.pageByKey) } }

    val gridState = rememberLazyGridState()
    val pullState = rememberPullToRefreshState()

    val quickTabs = remember(selection) {
        buildList<TwitchTabSelection> {
            add(TwitchTabSelection.Recommend)
            add(TwitchTabSelection.Following)
            TwitchCategoryMapper.quickTabs.forEach { q ->
                add(TwitchTabSelection.Category(q.id, q.labelZh))
            }
            if (selection is TwitchTabSelection.Category && none { it.key == selection.key }) {
                add(selection)
            }
        }
    }

    fun loadTab(target: TwitchTabSelection, lang: TwitchLanguageFilter = languageFilter, forceRefresh: Boolean = false) {
        val reqId = ++requestSeq
        selection = target
        uiCache.selection = target
        twitchProvider.activeLanguageFilter = lang
        errorMsg = null
        isLoadingMore = false

        val k = "${target.key}:${lang.id}"
        val cached = uiCache.roomsByKey[k].orEmpty()
        if (!forceRefresh && cached.isNotEmpty()) {
            rooms = cached
        }

        if (target == TwitchTabSelection.Following) {
            hasMore = false
            isLoading = forceRefresh
            scope.launch {
                twitchRepository.ensureLocalLoaded()
                if (twitchProvider.apiService.isConfigured) {
                    runCatching { twitchRepository.refreshFollowedAnchorStatuses() }
                }
                if (twitchAuthManager != null && twitchAuthManager.account.value != null) {
                    twitchAuthManager.syncFollowedChannels()
                }
                if (reqId == requestSeq) isLoading = false
            }
            return
        }

        if (!twitchProvider.apiService.isConfigured) {
            isLoading = false
            hasMore = false
            return
        }

        isLoading = true
        scope.launch {
            runCatching {
                if (forceRefresh) twitchProvider.clearPaginationAndCache()
                when (target) {
                    TwitchTabSelection.Recommend -> twitchRepository.getRecommendedRooms(page = 1, forceRefresh = forceRefresh)
                    is TwitchTabSelection.Category -> twitchRepository.getCategoryRooms(
                        parentAreaId = target.id,
                        areaId = target.id,
                        page = 1,
                        forceRefresh = forceRefresh,
                    )
                    TwitchTabSelection.Following -> error("unreachable")
                }
            }.onSuccess { page ->
                if (reqId != requestSeq) return@onSuccess
                if (page.rooms.isNotEmpty() || rooms.isEmpty()) {
                    rooms = page.rooms
                    uiCache.roomsByKey[k] = page.rooms
                }
                pageMap[k] = page.nextPage
                uiCache.pageByKey[k] = page.nextPage
                hasMore = page.hasMore
                isLoading = false
            }.onFailure { err ->
                if (reqId != requestSeq) return@onFailure
                errorMsg = (err as? TwitchApiException)?.message ?: err.message ?: "加载 Twitch 直播列表失败"
                isLoading = false
            }
        }
    }

    fun loadMore() {
        if (selection == TwitchTabSelection.Following || isLoading || isLoadingMore || !hasMore || !twitchProvider.apiService.isConfigured) return
        val reqId = requestSeq
        val k = "${selection.key}:${languageFilter.id}"
        val nextPage = pageMap[k] ?: 2
        isLoadingMore = true
        scope.launch {
            runCatching {
                when (val cur = selection) {
                    TwitchTabSelection.Recommend -> twitchRepository.getRecommendedRooms(page = nextPage, forceRefresh = true)
                    is TwitchTabSelection.Category -> twitchRepository.getCategoryRooms(cur.id, cur.id, page = nextPage, forceRefresh = true)
                    TwitchTabSelection.Following -> error("unreachable")
                }
            }.onSuccess { page ->
                if (reqId != requestSeq) return@onSuccess
                val existing = rooms.mapTo(HashSet()) { it.globalId }
                val fresh = page.rooms.filterNot { it.globalId in existing }
                if (fresh.isNotEmpty()) {
                    val merged = rooms + fresh
                    rooms = merged
                    uiCache.roomsByKey[k] = merged
                }
                pageMap[k] = page.nextPage
                uiCache.pageByKey[k] = page.nextPage
                hasMore = page.hasMore && fresh.isNotEmpty()
                isLoadingMore = false
            }.onFailure {
                if (reqId == requestSeq) isLoadingMore = false
            }
        }
    }

    LaunchedEffect(Unit) {
        twitchAuthManager?.ensureLoaded()
        // Delayed idle-time WebView kernel prewarm (zero stream/ad traffic, never blocks first paint!)
        com.bilipure.music.core.live.twitch.TwitchWebViewPool.scheduleIdlePrewarm(context, delayMs = 1_800L)
    }

    LaunchedEffect(openFollowingSignal) {
        if (openFollowingSignal > 0) {
            loadTab(TwitchTabSelection.Following, languageFilter, forceRefresh = true)
        }
    }

    LaunchedEffect(workerUrl, languageFilter) {
        twitchRepository.ensureLocalLoaded()
        twitchProvider.activeLanguageFilter = languageFilter
        if (twitchProvider.apiService.isConfigured) {
            loadTab(selection, languageFilter, forceRefresh = false)
            if (topGames.isEmpty()) {
                runCatching { twitchProvider.getTopGames(false) }
                    .onSuccess { list ->
                        topGames = list
                        uiCache.games = list
                    }
            }
        }
    }

    // Automatic infinite pagination near bottom
    val curLoadMore by rememberUpdatedState(::loadMore)
    LaunchedEffect(gridState) {
        snapshotFlow {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            last to info.totalItemsCount
        }
            .distinctUntilChanged()
            .filter { (last, total) -> total > 4 && last >= total - 4 }
            .collect { curLoadMore() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 1. Twitch Category Row: 推荐 | 关注 | 游戏 | 聊天 | 音乐 | 虚拟主播 | 更多分类
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 14.dp, end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(quickTabs, key = { it.key }) { tab ->
                    val selected = tab.key == selection.key
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) twitchPurple.copy(alpha = 0.14f) else palette.bgElevated)
                            .border(
                                width = if (selected) 1.dp else 0.5.dp,
                                color = if (selected) twitchPurple.copy(alpha = 0.6f) else palette.divider,
                                shape = RoundedCornerShape(50),
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                loadTab(tab, languageFilter, forceRefresh = false)
                            }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = tab.label,
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) twitchPurple else palette.textSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }

            // 更多分类 button
            Box(
                modifier = Modifier
                    .padding(end = 10.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(palette.bgElevated)
                    .clickable {
                        showMoreGamesSheet = true
                        if (topGames.isEmpty() && twitchProvider.apiService.isConfigured) {
                            scope.launch {
                                runCatching { twitchProvider.getTopGames(true) }
                                    .onSuccess { topGames = it; uiCache.games = it }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.GridView, contentDescription = "更多分类", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = palette.divider)

        // 3. Content Body
        if (selection == TwitchTabSelection.Following) {
            TwitchFollowingPane(
                account = twitchAccount,
                officialFollowed = officialFollowed,
                isSyncingOfficial = isSyncingOfficialFollows,
                authErrorMsg = authErrorMsg,
                followedAnchors = followedAnchors,
                watchHistory = watchHistory,
                activeSubTab = followSubTab,
                isRefreshing = isLoading || isSyncingOfficialFollows,
                onSelectSubTab = { followSubTab = it },
                onRefreshStatus = { loadTab(TwitchTabSelection.Following, languageFilter, forceRefresh = true) },
                onStartTwitchLogin = {
                    val url = twitchAuthManager?.buildOAuthStartUrl(forceVerify = false)
                    if (!url.isNullOrBlank()) CustomTabsHelper.openUrl(context, url)
                },
                onOpenOfficialFollowed = { ch ->
                    onOpenRoom(
                        LiveRoom(
                            platform = LivePlatform.TWITCH,
                            roomId = ch.broadcasterLogin,
                            channelLogin = ch.broadcasterLogin,
                            title = ch.liveTitle.ifBlank { ch.broadcasterName },
                            coverUrl = ch.thumbnailUrl,
                            anchorName = ch.broadcasterName,
                            anchorAvatar = ch.avatarUrl,
                            anchorUid = ch.broadcasterId.toLongOrNull() ?: 0L,
                            areaId = ch.gameId,
                            areaName = ch.gameName,
                            popularity = ch.viewerCount,
                            viewerCount = ch.viewerCount,
                            language = ch.language,
                            status = if (ch.isLive) LiveRoomStatus.LIVE else LiveRoomStatus.OFFLINE,
                        )
                    )
                },
                onOpenOfficialChannelManage = { login ->
                    CustomTabsHelper.openUrl(context, TwitchPlaybackAdapter.officialChannelUrl(login))
                },
                onOpenAnchor = { anchor ->
                    onOpenRoom(
                        LiveRoom(
                            platform = LivePlatform.TWITCH,
                            roomId = anchor.roomId,
                            channelLogin = anchor.roomId,
                            title = anchor.lastTitle.ifBlank { anchor.anchorName },
                            coverUrl = "",
                            anchorName = anchor.anchorName,
                            anchorAvatar = anchor.anchorAvatar,
                            anchorUid = anchor.anchorUid,
                            areaName = anchor.areaName,
                            status = anchor.lastLiveStatus,
                        )
                    )
                },
                onUnfollow = { gid -> scope.launch { twitchRepository.unfollowAnchor(gid) } },
                onClearHistory = { scope.launch { twitchRepository.clearWatchHistory() } },
                onOpenDirectChannel = { showDirectChannelDialog = true },
            )
        } else {
            PullToRefreshBox(
                isRefreshing = isLoading && rooms.isNotEmpty(),
                onRefresh = { loadTab(selection, languageFilter, forceRefresh = true) },
                state = pullState,
                modifier = Modifier.fillMaxSize(),
            ) {
                if (isLoading && rooms.isEmpty()) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(8) { LiveRoomSkeletonCard() }
                    }
                } else if (rooms.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = errorMsg ?: "当前分类或语言下暂无公开直播",
                                fontSize = 13.5.sp,
                                color = palette.textSecondary,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { loadTab(selection, languageFilter, forceRefresh = true) },
                                    colors = ButtonDefaults.buttonColors(containerColor = twitchPurple, contentColor = Color.White),
                                ) { Text("重试") }
                                TextButton(onClick = { showWorkerConfigDialog = true }) {
                                    Text("检查服务地址", color = twitchPurple)
                                }
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (!errorMsg.isNullOrBlank()) {
                            item(span = { GridItemSpan(2) }) {
                                Text(
                                    text = "刷新受限，已保留缓存：$errorMsg",
                                    fontSize = 11.5.sp,
                                    color = palette.textMuted,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                            }
                        }
                        items(rooms, key = { it.globalId }) { room ->
                            LiveRoomCard(room = room, onClick = { onOpenRoom(room) })
                        }
                        if (isLoadingMore) {
                            item(span = { GridItemSpan(2) }) {
                                Box(Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
                                    Text("正在加载更多 Twitch 直播…", fontSize = 12.sp, color = palette.textMuted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // More Categories Bottom Sheet (real games from GET /api/twitch/games)
    if (showMoreGamesSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMoreGamesSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
            containerColor = palette.bgSurface,
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("更多 Twitch 热门分类", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                if (topGames.isEmpty()) {
                    Text(
                        text = "正在加载游戏分类…",
                        fontSize = 13.sp,
                        color = palette.textMuted,
                        modifier = Modifier.padding(vertical = 20.dp),
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxWidth().height(360.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(topGames, key = { it.id }) { game ->
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.bgElevated)
                                    .clickable {
                                        showMoreGamesSheet = false
                                        loadTab(TwitchTabSelection.Category(game.id, game.name), languageFilter, forceRefresh = false)
                                    }
                                    .padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (game.boxArtUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = TwitchCategoryMapper.resolveBoxArtUrl(game.boxArtUrl),
                                        contentDescription = game.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(84.dp)
                                            .clip(RoundedCornerShape(8.dp)),
                                    )
                                }
                                Text(
                                    text = game.name,
                                    fontSize = 11.2.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Advanced Settings: Custom Twitch Worker HTTPS Base URL & Health Test Dialog
    if (showWorkerConfigDialog) {
        val defaultUrl = com.bilipure.music.core.live.twitch.TwitchApiService.DEFAULT_OFFICIAL_WORKER_URL
        val isUsingDefault = workerUrl.equals(defaultUrl, ignoreCase = true)
        var inputUrl by remember(workerUrl) { mutableStateOf(if (isUsingDefault) "" else workerUrl) }
        var testMessage by remember { mutableStateOf("") }
        var isTesting by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showWorkerConfigDialog = false },
            containerColor = palette.bgSurface,
            title = { Text("高级设置 · Twitch 服务地址", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isUsingDefault) {
                            "当前已内置官方免费服务，无需配置即可直接使用。如需切换为自建 Cloudflare Worker，可在下方填写自定义 HTTPS 地址；留空将自动使用官方默认服务。"
                        } else {
                            "当前正在使用自定义服务地址。留空或点击「恢复默认」可随时切回内置官方服务。"
                        },
                        fontSize = 12.sp,
                        color = palette.textSecondary,
                    )
                    OutlinedTextField(
                        value = inputUrl,
                        onValueChange = { inputUrl = it },
                        placeholder = { Text(defaultUrl, fontSize = 11.5.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            enabled = !isTesting,
                            onClick = {
                                inputUrl = ""
                                preferences.setTwitchWorkerBaseUrl("")
                                testMessage = "已恢复默认官方地址"
                                loadTab(selection, languageFilter, forceRefresh = true)
                            },
                        ) { Text("恢复默认", color = palette.textSecondary, fontSize = 12.sp) }

                        TextButton(
                            enabled = !isTesting,
                            onClick = {
                                isTesting = true
                                testMessage = "正在检测 /api/twitch/health…"
                                preferences.setTwitchWorkerBaseUrl(inputUrl.trim())
                                scope.launch {
                                    runCatching { twitchProvider.apiService.checkHealth() }
                                        .onSuccess { h ->
                                            testMessage = if (h.ok && h.credentialsConfigured) {
                                                "连接成功！服务端凭证已就绪（嵌入域：${h.embedHost}）"
                                            } else {
                                                "已连通服务，但服务端尚未配置 TWITCH_CLIENT_ID / SECRET"
                                            }
                                        }
                                        .onFailure { err ->
                                            testMessage = "检测失败：${err.message?.take(80)}"
                                        }
                                    isTesting = false
                                }
                            },
                        ) { Text("测试连通", color = twitchPurple, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    }
                    if (testMessage.isNotBlank()) {
                        Text(testMessage, fontSize = 12.sp, color = twitchPurple)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showWorkerConfigDialog = false }) {
                    Text("取消", color = palette.textSecondary)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = inputUrl.trim()
                    if (trimmed.isNotEmpty() && !trimmed.startsWith("https://", ignoreCase = true) && !trimmed.startsWith("http://127.0.0.1") && !trimmed.startsWith("http://localhost")) {
                        testMessage = "自定义服务地址必须使用 https:// 协议，或留空使用默认官方服务"
                    } else {
                        preferences.setTwitchWorkerBaseUrl(trimmed)
                        showWorkerConfigDialog = false
                        loadTab(selection, languageFilter, forceRefresh = true)
                    }
                }) { Text("保存", color = twitchPurple, fontWeight = FontWeight.Bold) }
            },
        )
    }

    // Twitch Account Management Dialog (我的关注 / 同步关注 / 账号信息 / 切换账号 / 退出登录)
    if (showAccountDialogExternal && twitchAuthManager != null) {
        val acc = twitchAccount
        AlertDialog(
            onDismissRequest = onDismissAccountDialogExternal,
            containerColor = palette.bgSurface,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (acc != null && acc.profileImageUrl.isNotBlank()) {
                        AsyncImage(
                            model = acc.profileImageUrl,
                            contentDescription = acc.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(36.dp).clip(CircleShape),
                        )
                    }
                    Column {
                        Text(
                            text = acc?.displayName ?: "Twitch 账号",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = palette.textPrimary,
                        )
                        if (acc != null) {
                            Text(
                                text = "@${acc.login} · ID ${acc.userId}",
                                fontSize = 11.5.sp,
                                color = palette.textMuted,
                            )
                        }
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (acc != null) {
                        val liveCount = officialFollowed.count { it.isLive }
                        Text(
                            text = "已同步 ${officialFollowed.size} 位 Twitch 官方关注主播（其中 $liveCount 位正在直播）。授权范围仅限最小权限 user:read:follows。",
                            fontSize = 12.sp,
                            color = palette.textSecondary,
                        )
                        Text(
                            text = "说明：OAuth API 登录与内置播放器网页登录相互独立，不会向播放器 Cookie 注入令牌。若需在官方频道新增或取消关注，可在关注页跳转官方频道操作后回来同步。",
                            fontSize = 11.2.sp,
                            color = palette.textMuted,
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                        AccountActionRow("我的关注（查看已同步列表）", twitchPurple) {
                            onDismissAccountDialogExternal()
                            followSubTab = TwitchFollowSubTab.ALL_FOLLOWED
                            loadTab(TwitchTabSelection.Following, languageFilter, forceRefresh = false)
                        }
                        AccountActionRow(
                            if (isSyncingOfficialFollows) "正在同步关注…" else "立即同步官方关注",
                            twitchPurple,
                        ) {
                            scope.launch {
                                twitchAuthManager.syncFollowedChannels()
                                    .onSuccess { list ->
                                        Toast.makeText(context, "同步成功，共 ${list.size} 位关注主播", Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure { err ->
                                        Toast.makeText(context, err.message ?: "同步失败", Toast.LENGTH_LONG).show()
                                    }
                            }
                        }
                        AccountActionRow("切换 Twitch 账号", palette.textPrimary) {
                            onDismissAccountDialogExternal()
                            val url = twitchAuthManager.buildOAuthStartUrl(forceVerify = true)
                            CustomTabsHelper.openUrl(context, url)
                        }
                        AccountActionRow("退出 Twitch 登录", palette.danger) {
                            onDismissAccountDialogExternal()
                            scope.launch {
                                twitchAuthManager.signOut()
                                Toast.makeText(context, "已退出 Twitch 登录，保留游客模式与本地收藏", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissAccountDialogExternal) {
                    Text("关闭", color = palette.textSecondary)
                }
            },
        )
    }

    // Direct Channel Name Entry (works even before Worker is deployed — opens official Twitch mobile web!)
    if (showDirectChannelDialog) {
        var channelInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showDirectChannelDialog = false },
            containerColor = palette.bgSurface,
            title = { Text("直达 Twitch 直播间", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                OutlinedTextField(
                    value = channelInput,
                    onValueChange = { channelInput = it },
                    label = { Text("主播英文名或 twitch.tv/xxx 链接") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = { TextButton(onClick = { showDirectChannelDialog = false }) { Text("取消", color = palette.textSecondary) } },
            confirmButton = {
                TextButton(onClick = {
                    val parsed = TwitchPlaybackAdapter.parseChannelLoginFromInput(channelInput)
                        ?: TwitchPlaybackAdapter.normalizeChannelLogin(channelInput)
                    if (TwitchPlaybackAdapter.isValidChannelLogin(parsed)) {
                        showDirectChannelDialog = false
                        onOpenRoom(
                            LiveRoom(
                                platform = LivePlatform.TWITCH,
                                roomId = parsed,
                                channelLogin = parsed,
                                title = parsed,
                                coverUrl = "",
                                anchorName = parsed,
                                status = LiveRoomStatus.UNKNOWN,
                            )
                        )
                    } else {
                        Toast.makeText(context, "请输入有效的 Twitch 主播用户名（2~25位字母/数字/下划线）", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("进入直播间", color = twitchPurple, fontWeight = FontWeight.Bold) }
            },
        )
    }
}

@Composable
private fun AccountActionRow(label: String, textColor: Color, onClick: () -> Unit) {
    val palette = LocalBiliPurePalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.bgElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(text = label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = textColor)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TwitchFollowingPane(
    account: TwitchAccountProfile?,
    officialFollowed: List<TwitchFollowedChannel>,
    isSyncingOfficial: Boolean,
    authErrorMsg: String?,
    followedAnchors: List<LiveFollowedAnchor>,
    watchHistory: List<com.bilipure.music.core.live.LiveHistoryEntry>,
    activeSubTab: TwitchFollowSubTab,
    isRefreshing: Boolean,
    onSelectSubTab: (TwitchFollowSubTab) -> Unit,
    onRefreshStatus: () -> Unit,
    onStartTwitchLogin: () -> Unit,
    onOpenOfficialFollowed: (TwitchFollowedChannel) -> Unit,
    onOpenOfficialChannelManage: (String) -> Unit,
    onOpenAnchor: (LiveFollowedAnchor) -> Unit,
    onUnfollow: (String) -> Unit,
    onClearHistory: () -> Unit,
    onOpenDirectChannel: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val twitchPurple = Color(TWITCH_BRAND_COLOR_HEX)
    val pullState = rememberPullToRefreshState()

    val liveOfficialFollowed = remember(officialFollowed) { officialFollowed.filter { it.isLive } }
    val sortedLocalFollows = remember(followedAnchors) {
        followedAnchors.sortedWith(
            compareBy<LiveFollowedAnchor> { if (it.lastLiveStatus.isLive) 0 else 1 }
                .thenByDescending { it.lastWatchedAtMs }
                .thenByDescending { it.followedAtMs }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Following Sub-Tabs: 全部关注 | 正在直播 | 本地收藏 | 历史
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item {
                    FollowModeChip(
                        label = "全部关注${if (account != null) " (${officialFollowed.size})" else ""}",
                        active = activeSubTab == TwitchFollowSubTab.ALL_FOLLOWED,
                        accent = twitchPurple,
                    ) { onSelectSubTab(TwitchFollowSubTab.ALL_FOLLOWED) }
                }
                item {
                    FollowModeChip(
                        label = "正在直播${if (account != null) " (${liveOfficialFollowed.size})" else ""}",
                        active = activeSubTab == TwitchFollowSubTab.LIVE_FOLLOWED,
                        accent = twitchPurple,
                    ) { onSelectSubTab(TwitchFollowSubTab.LIVE_FOLLOWED) }
                }
                item {
                    FollowModeChip(
                        label = "本地收藏 (${sortedLocalFollows.size})",
                        active = activeSubTab == TwitchFollowSubTab.LOCAL_FAVORITES,
                        accent = twitchPurple,
                    ) { onSelectSubTab(TwitchFollowSubTab.LOCAL_FAVORITES) }
                }
                item {
                    FollowModeChip(
                        label = "历史 (${watchHistory.size})",
                        active = activeSubTab == TwitchFollowSubTab.HISTORY,
                        accent = twitchPurple,
                    ) { onSelectSubTab(TwitchFollowSubTab.HISTORY) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(start = 6.dp)) {
                if (activeSubTab != TwitchFollowSubTab.HISTORY) {
                    Icon(
                        Icons.Outlined.Refresh,
                        contentDescription = "刷新关注状态",
                        tint = twitchPurple,
                        modifier = Modifier.size(20.dp).clickable(onClick = onRefreshStatus),
                    )
                } else if (watchHistory.isNotEmpty()) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = "清空历史",
                        tint = palette.danger,
                        modifier = Modifier.size(20.dp).clickable(onClick = onClearHistory),
                    )
                }
            }
        }

        if (!authErrorMsg.isNullOrBlank() && (activeSubTab == TwitchFollowSubTab.ALL_FOLLOWED || activeSubTab == TwitchFollowSubTab.LIVE_FOLLOWED)) {
            Text(
                text = authErrorMsg,
                fontSize = 11.5.sp,
                color = palette.danger,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
            )
        }

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefreshStatus,
            state = pullState,
            modifier = Modifier.fillMaxSize(),
        ) {
            when (activeSubTab) {
                TwitchFollowSubTab.ALL_FOLLOWED, TwitchFollowSubTab.LIVE_FOLLOWED -> {
                    if (account == null) {
                        Box(modifier = Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Outlined.CloudSync, contentDescription = null, tint = twitchPurple, modifier = Modifier.size(34.dp))
                                Text("登录 Twitch 同步你的官方关注主播", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                Text(
                                    text = "通过 Twitch 官方 OAuth 授权（仅申请 user:read:follows），可自动分页拉取全部关注主播与实时开播状态；不登录也可继续使用「本地收藏」。",
                                    fontSize = 12.sp,
                                    color = palette.textSecondary,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = onStartTwitchLogin,
                                        colors = ButtonDefaults.buttonColors(containerColor = twitchPurple, contentColor = Color.White),
                                    ) { Text("登录 Twitch") }
                                    TextButton(onClick = { onSelectSubTab(TwitchFollowSubTab.LOCAL_FAVORITES) }) {
                                        Text("查看本地收藏", color = twitchPurple)
                                    }
                                }
                            }
                        }
                    } else if (activeSubTab == TwitchFollowSubTab.LIVE_FOLLOWED) {
                        if (liveOfficialFollowed.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = if (isSyncingOfficial) "正在同步关注主播的开播状态…" else "你关注的 Twitch 主播当前均未开播",
                                        fontSize = 13.sp,
                                        color = palette.textMuted,
                                    )
                                    TextButton(onClick = onRefreshStatus) {
                                        Text("刷新状态", color = twitchPurple)
                                    }
                                }
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(liveOfficialFollowed, key = { it.broadcasterId }) { ch ->
                                    LiveRoomCard(
                                        room = LiveRoom(
                                            platform = LivePlatform.TWITCH,
                                            roomId = ch.broadcasterLogin,
                                            channelLogin = ch.broadcasterLogin,
                                            title = ch.liveTitle.ifBlank { ch.broadcasterName },
                                            coverUrl = ch.thumbnailUrl,
                                            anchorName = ch.broadcasterName,
                                            anchorAvatar = ch.avatarUrl,
                                            anchorUid = ch.broadcasterId.toLongOrNull() ?: 0L,
                                            areaId = ch.gameId,
                                            areaName = ch.gameName,
                                            popularity = ch.viewerCount,
                                            viewerCount = ch.viewerCount,
                                            language = ch.language,
                                            status = LiveRoomStatus.LIVE,
                                        ),
                                        onClick = { onOpenOfficialFollowed(ch) },
                                    )
                                }
                            }
                        }
                    } else {
                        if (officialFollowed.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = if (isSyncingOfficial) "正在同步你的 Twitch 关注列表…" else "你的 Twitch 账号暂无关注主播",
                                        fontSize = 13.sp,
                                        color = palette.textMuted,
                                    )
                                    TextButton(onClick = onRefreshStatus) {
                                        Text("重新同步", color = twitchPurple)
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(officialFollowed, key = { it.broadcasterId }) { ch ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(palette.bgSurface)
                                            .border(0.6.dp, palette.divider, RoundedCornerShape(14.dp))
                                            .clickable { onOpenOfficialFollowed(ch) }
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(twitchPurple.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (ch.avatarUrl.isNotBlank()) {
                                                AsyncImage(
                                                    model = ch.avatarUrl,
                                                    contentDescription = ch.broadcasterName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                                )
                                            } else {
                                                Text(ch.broadcasterName.take(1).uppercase(), fontWeight = FontWeight.Bold, color = twitchPurple)
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(ch.broadcasterName, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary, maxLines = 1)
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(5.dp))
                                                        .background(if (ch.isLive) twitchPurple else palette.bgElevated)
                                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                                ) {
                                                    Text(
                                                        text = if (ch.isLive) "直播中 · ${formatLivePopularity(ch.viewerCount)}" else "未开播",
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (ch.isLive) Color.White else palette.textMuted,
                                                    )
                                                }
                                            }
                                            Text(
                                                text = if (ch.isLive) {
                                                    listOf(ch.gameName, ch.liveTitle).filter { it.isNotBlank() }.joinToString(" · ")
                                                } else {
                                                    "@${ch.broadcasterLogin} · 官方关注"
                                                },
                                                fontSize = 12.sp,
                                                color = palette.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        TextButton(onClick = { onOpenOfficialChannelManage(ch.broadcasterLogin) }) {
                                            Text("管理", fontSize = 11.5.sp, color = palette.textMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                TwitchFollowSubTab.LOCAL_FAVORITES -> {
                    if (sortedLocalFollows.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Outlined.Favorite, contentDescription = null, tint = twitchPurple.copy(alpha = 0.6f), modifier = Modifier.size(30.dp))
                                Text("暂无本地收藏的 Twitch 主播（仅保存在本机，与官方关注独立）", fontSize = 13.sp, color = palette.textMuted)
                                TextButton(onClick = onOpenDirectChannel) {
                                    Text("输入主播名直达直播间", color = twitchPurple, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(sortedLocalFollows, key = { it.globalId }) { anchor ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(palette.bgSurface)
                                        .border(0.6.dp, palette.divider, RoundedCornerShape(14.dp))
                                        .clickable { onOpenAnchor(anchor) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(twitchPurple.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (anchor.anchorAvatar.isNotBlank()) {
                                            AsyncImage(
                                                model = anchor.anchorAvatar,
                                                contentDescription = anchor.anchorName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                            )
                                        } else {
                                            Text(anchor.anchorName.take(1).uppercase(), fontWeight = FontWeight.Bold, color = twitchPurple)
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(anchor.anchorName, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary, maxLines = 1)
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(if (anchor.lastLiveStatus.isLive) twitchPurple else palette.bgElevated)
                                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                                            ) {
                                                Text(
                                                    text = if (anchor.lastLiveStatus.isLive) "直播中" else "未开播",
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (anchor.lastLiveStatus.isLive) Color.White else palette.textMuted,
                                                )
                                            }
                                        }
                                        Text(
                                            text = anchor.lastTitle.ifBlank { anchor.areaName.ifBlank { anchor.roomId } },
                                            fontSize = 12.sp,
                                            color = palette.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    TextButton(onClick = { onUnfollow(anchor.globalId) }) {
                                        Text("移除", fontSize = 11.5.sp, color = palette.textMuted)
                                    }
                                }
                            }
                        }
                    }
                }

                TwitchFollowSubTab.HISTORY -> {
                    if (watchHistory.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("暂无 Twitch 观看记录", fontSize = 13.5.sp, color = palette.textMuted)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(watchHistory, key = { it.globalId }) { h ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(palette.bgSurface)
                                        .clickable {
                                            onOpenAnchor(
                                                LiveFollowedAnchor(
                                                    globalId = h.globalId,
                                                    platform = LivePlatform.TWITCH,
                                                    anchorUid = h.anchorUid,
                                                    roomId = h.roomId,
                                                    anchorName = h.anchorName,
                                                    anchorAvatar = h.anchorAvatar,
                                                    lastTitle = h.title,
                                                    areaName = h.areaName,
                                                )
                                            )
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(Icons.Outlined.History, contentDescription = null, tint = twitchPurple, modifier = Modifier.size(18.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(h.anchorName, fontSize = 13.8.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                                        Text(h.title.ifBlank { h.areaName }, fontSize = 12.sp, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

@Composable
private fun FollowModeChip(label: String, active: Boolean, accent: Color, onClick: () -> Unit) {
    val palette = LocalBiliPurePalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) accent.copy(alpha = 0.14f) else palette.bgElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) accent else palette.textSecondary,
        )
    }
}
