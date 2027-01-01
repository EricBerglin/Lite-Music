package com.bilipure.music.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.ThumbUpOffAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.BiliArticleItem
import com.bilipure.music.domain.model.BiliFavFolder
import com.bilipure.music.domain.model.BiliUser
import com.bilipure.music.domain.model.BiliUserProfileMeta
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.BiliWatchHistoryItem
import com.bilipure.music.domain.model.Track
import com.bilipure.music.ui.components.BiliLevelBadge
import com.bilipure.music.ui.components.WhiteCardRefreshLoader
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.comicPaperBackground
import com.bilipure.music.ui.theme.pressableScale
import com.bilipure.music.ui.theme.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class MyBiliProfileTab(val label: String, val enLabel: String) {
    WORKS("作品", "Works"),
    HISTORY("历史记录", "History"),
    FAV_FOLDERS("收藏夹", "Favorites"),
    ARTICLE_FAVS("图文收藏夹", "Articles"),
}

/**
 * Signed-in User's Personal Bilibili Profile Screen — styled to match ArtistDetailScreen:
 * - Soft ambient header with back button, refresh button, centered avatar (+ pendant/frame),
 *   username + Heybox-style rectangular Lv badge, bio & follower/following summary
 * - 3 clean underline partitions:
 *   1) 历史记录 (Bilibili cloud video watch history with cursor pagination & progress bar)
 *   2) 收藏夹 (Bilibili video favorite folders selector + folder video list)
 *   3) 图文收藏夹 (Dedicated Bilibili Opus + Column graphic favorites)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyBiliProfileScreen(
    currentUser: BiliUser?,
    initialFavFolders: List<BiliFavFolder>,
    selectedTab: MyBiliProfileTab,
    onSelectTab: (MyBiliProfileTab) -> Unit,
    biliApi: BiliApiService,
    bottomContentPadding: PaddingValues,
    onOpenQrLogin: () -> Unit,
    onOpenFollowings: () -> Unit = {},
    onOpenFollowers: () -> Unit = {},
    onOpenVideo: (BiliVideoItem) -> Unit,
    onPlayAudioOnly: (Track) -> Unit,
    onOpenArticle: (BiliArticleItem) -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val isSunny = com.bilipure.music.ui.theme.LocalVideoSunnyMode.current
    val spaceBg = userSpaceBgColor(isSunny)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val biliPink = palette.brandAccent
    val pageBg = palette.feedPageBg

    val userMid = currentUser?.mid ?: 0L
    var profileMeta by remember(userMid) { mutableStateOf<BiliUserProfileMeta?>(null) }

    // Tab 0: Own Published Works state
    var myWorks by remember(userMid) { mutableStateOf<List<Track>>(emptyList()) }
    var myWorksLoadedOnce by remember(userMid) { mutableStateOf(false) }
    var myWorksLoading by remember(userMid) { mutableStateOf(false) }
    var myWorksLoadingMore by remember(userMid) { mutableStateOf(false) }
    var myWorksHasMore by remember(userMid) { mutableStateOf(true) }
    var myWorksPage by remember(userMid) { mutableIntStateOf(1) }
    var myWorksSeq by remember(userMid) { mutableIntStateOf(0) }

    // Tab 1: Watch History state
    var historyItems by remember(userMid) { mutableStateOf<List<BiliWatchHistoryItem>>(emptyList()) }
    var historyLoadedOnce by remember(userMid) { mutableStateOf(false) }
    var historyLoading by remember(userMid) { mutableStateOf(false) }
    var historyLoadingMore by remember(userMid) { mutableStateOf(false) }
    var historyHasMore by remember(userMid) { mutableStateOf(true) }
    var historyMax by remember(userMid) { mutableLongStateOf(0L) }
    var historyViewAt by remember(userMid) { mutableLongStateOf(0L) }
    var historyBusiness by remember(userMid) { mutableStateOf("") }
    var historyError by remember(userMid) { mutableStateOf<String?>(null) }
    var historySeq by remember(userMid) { mutableIntStateOf(0) }

    // Tab 2: Favorite Folders state
    var favFolders by remember(userMid) { mutableStateOf(initialFavFolders) }
    var favFoldersLoadedOnce by remember(userMid) { mutableStateOf(false) }
    var favFoldersLoading by remember(userMid) { mutableStateOf(false) }
    var selectedFolderId by remember(userMid) {
        mutableLongStateOf(initialFavFolders.firstOrNull()?.mediaId ?: 0L)
    }
    var folderVideos by remember(userMid) { mutableStateOf<List<BiliVideoItem>>(emptyList()) }
    var folderVideosLoading by remember(userMid) { mutableStateOf(false) }
    var folderVideosLoadingMore by remember(userMid) { mutableStateOf(false) }
    var folderVideosHasMore by remember(userMid) { mutableStateOf(true) }
    var folderVideosPage by remember(userMid) { mutableIntStateOf(1) }
    var folderVideosError by remember(userMid) { mutableStateOf<String?>(null) }
    var folderSeq by remember(userMid) { mutableIntStateOf(0) }

    // Tab 3: Graphic/Article Favorites state
    var articleFavs by remember(userMid) { mutableStateOf<List<BiliArticleItem>>(emptyList()) }
    var articleFavsLoadedOnce by remember(userMid) { mutableStateOf(false) }
    var articleFavsLoading by remember(userMid) { mutableStateOf(false) }
    var articleFavsLoadingMore by remember(userMid) { mutableStateOf(false) }
    var articleFavsHasMore by remember(userMid) { mutableStateOf(true) }
    var articleFavsPage by remember(userMid) { mutableIntStateOf(1) }
    var articleFavsError by remember(userMid) { mutableStateOf<String?>(null) }
    var articleSeq by remember(userMid) { mutableIntStateOf(0) }

    var moreMenuVideo by remember { mutableStateOf<BiliVideoItem?>(null) }
    val listState = rememberLazyListState()

    fun syncProfileMeta() {
        if (userMid <= 0L) return
        scope.launch {
            val fresh = biliApi.getUserProfileMeta(userMid) ?: return@launch
            val prev = profileMeta
            profileMeta = if (prev != null && prev.mid == fresh.mid) {
                fresh.copy(
                    name = fresh.name.ifBlank { prev.name },
                    avatarUrl = fresh.avatarUrl.ifBlank { prev.avatarUrl },
                    pendantUrl = fresh.pendantUrl.ifBlank { prev.pendantUrl },
                    level = if (fresh.level > 0) fresh.level else prev.level,
                    officialType = if (fresh.officialType in 0..1) fresh.officialType else prev.officialType,
                    sign = fresh.sign.ifBlank { prev.sign },
                    followingCount = if (fresh.followingCount > 0L || prev.followingCount <= 0L) fresh.followingCount else prev.followingCount,
                    followerCount = if (fresh.followerCount > 0L || prev.followerCount <= 0L) fresh.followerCount else prev.followerCount,
                    topPhotoUrl = fresh.topPhotoUrl.ifBlank { prev.topPhotoUrl },
                    likesCount = if (fresh.likesCount > 0L || prev.likesCount <= 0L) fresh.likesCount else prev.likesCount,
                )
            } else {
                fresh
            }
        }
    }

    fun loadMyWorks(reset: Boolean, silent: Boolean = false) {
        if (currentUser == null || userMid <= 0L) return
        if (!reset && (myWorksLoading || myWorksLoadingMore || !myWorksHasMore)) return
        if (silent && (myWorksLoading || myWorksLoadingMore)) return
        val reqId = if (reset) ++myWorksSeq else myWorksSeq
        val nextPage = if (reset) 1 else myWorksPage + 1
        if (reset) {
            if (!silent || myWorks.isEmpty()) myWorksLoading = true
            myWorksLoadingMore = false
            if (!silent) {
                myWorksPage = 1
                myWorksHasMore = true
            }
        } else {
            myWorksLoadingMore = true
        }
        scope.launch {
            val (batch, hasMore) = biliApi.getArtistVideosPage(
                mid = userMid,
                page = nextPage,
                fallbackArtistName = currentUser.name,
                pageSize = 30,
            )
            if (reqId != myWorksSeq) return@launch
            if (reset) {
                myWorks = batch
                myWorksPage = 1
            } else {
                val existing = myWorks.map { it.bvid }.toSet()
                myWorks = myWorks + batch.filterNot { it.bvid in existing }
                myWorksPage = nextPage
            }
            myWorksHasMore = hasMore && batch.isNotEmpty()
            myWorksLoadedOnce = true
            myWorksLoading = false
            myWorksLoadingMore = false
        }
    }

    fun loadHistory(reset: Boolean, silent: Boolean = false) {
        if (currentUser == null) return
        if (!reset && (historyLoading || historyLoadingMore || !historyHasMore)) return
        if (silent && (historyLoading || historyLoadingMore)) return
        val reqId = if (reset) ++historySeq else historySeq
        if (reset) {
            if (!silent || historyItems.isEmpty()) {
                historyLoading = true
                historyError = null
            }
            historyLoadingMore = false
            if (!silent) {
                historyMax = 0L
                historyViewAt = 0L
                historyBusiness = ""
                historyHasMore = true
            }
        } else {
            historyLoadingMore = true
        }
        val reqMax = if (reset) 0L else historyMax
        val reqViewAt = if (reset) 0L else historyViewAt
        val reqBiz = if (reset) "" else historyBusiness
        scope.launch {
            val result = biliApi.getBiliWatchHistory(
                max = reqMax,
                viewAt = reqViewAt,
                business = reqBiz,
                pageSize = 20,
            )
            if (reqId != historySeq) return@launch
            result.onSuccess { page ->
                if (reset) {
                    if (silent && historyItems.size > 20) {
                        val freshIds = page.items.map { it.video.bvid }.toSet()
                        val tail = historyItems.filterNot { it.video.bvid in freshIds }
                        historyItems = page.items + tail
                    } else {
                        historyItems = page.items
                        historyMax = page.nextMax
                        historyViewAt = page.nextViewAt
                        historyBusiness = page.nextBusiness
                        historyHasMore = page.hasMore && page.items.isNotEmpty()
                    }
                } else {
                    val existing = historyItems.map { it.video.bvid }.toSet()
                    val fresh = page.items.filterNot { it.video.bvid in existing }
                    historyItems = historyItems + fresh
                    historyMax = page.nextMax
                    historyViewAt = page.nextViewAt
                    historyBusiness = page.nextBusiness
                    historyHasMore = page.hasMore && page.items.isNotEmpty()
                }
                historyError = null
                historyLoadedOnce = true
            }.onFailure { err ->
                if (reset && !silent) {
                    historyError = err.message ?: "获取历史观看记录失败"
                    historyHasMore = false
                }
                historyLoadedOnce = true
            }
            historyLoading = false
            historyLoadingMore = false
        }
    }

    fun loadFolderVideos(mediaId: Long, reset: Boolean, silent: Boolean = false) {
        if (currentUser == null || mediaId <= 0L) return
        if (!reset && (folderVideosLoading || folderVideosLoadingMore || !folderVideosHasMore)) return
        if (silent && (folderVideosLoading || folderVideosLoadingMore)) return
        val reqId = if (reset) ++folderSeq else folderSeq
        val nextPage = if (reset) 1 else folderVideosPage + 1
        val switchingFolder = reset && selectedFolderId != mediaId
        if (reset) {
            selectedFolderId = mediaId
            if (!silent || switchingFolder || folderVideos.isEmpty()) {
                if (switchingFolder) folderVideos = emptyList()
                folderVideosLoading = true
                folderVideosError = null
                folderVideosPage = 1
                folderVideosHasMore = true
            }
            folderVideosLoadingMore = false
        } else {
            folderVideosLoadingMore = true
        }
        scope.launch {
            val result = biliApi.getFavFolderVideos(mediaId = mediaId, page = nextPage, pageSize = 20)
            if (reqId != folderSeq) return@launch
            result.onSuccess { (videos, hasMore) ->
                if (reset) {
                    if (silent && !switchingFolder && folderVideos.size > 20) {
                        val freshIds = videos.map { it.bvid }.toSet()
                        val tail = folderVideos.filterNot { it.bvid in freshIds }
                        folderVideos = videos + tail
                    } else {
                        folderVideos = videos
                        folderVideosPage = 1
                        folderVideosHasMore = hasMore && videos.isNotEmpty()
                    }
                } else {
                    val existing = folderVideos.map { it.bvid }.toSet()
                    val fresh = videos.filterNot { it.bvid in existing }
                    folderVideos = folderVideos + fresh
                    folderVideosPage = nextPage
                    folderVideosHasMore = hasMore && videos.isNotEmpty()
                }
                folderVideosError = null
            }.onFailure { err ->
                if (reset && !silent) {
                    folderVideosError = err.message ?: "加载收藏夹内容失败"
                    folderVideosHasMore = false
                }
            }
            folderVideosLoading = false
            folderVideosLoadingMore = false
        }
    }

    fun loadFavFolders(forceRefresh: Boolean, silent: Boolean = false) {
        val mid = currentUser?.mid ?: return
        if (silent && favFoldersLoading) return
        if (!forceRefresh && favFoldersLoadedOnce && favFolders.isNotEmpty()) {
            if (selectedFolderId <= 0L) {
                favFolders.firstOrNull()?.let { loadFolderVideos(it.mediaId, reset = true, silent = silent) }
            } else if (silent) {
                loadFolderVideos(selectedFolderId, reset = true, silent = true)
            }
            return
        }
        if (!silent || favFolders.isEmpty()) {
            favFoldersLoading = true
        }
        scope.launch {
            val loaded = runCatching { biliApi.getUserFavFolders(mid) }.getOrDefault(favFolders)
            if (loaded.isNotEmpty() || !silent) {
                favFolders = loaded
            }
            favFoldersLoadedOnce = true
            favFoldersLoading = false
            val targetId = when {
                selectedFolderId > 0L && favFolders.any { it.mediaId == selectedFolderId } -> selectedFolderId
                else -> favFolders.firstOrNull()?.mediaId ?: 0L
            }
            if (targetId > 0L) {
                loadFolderVideos(targetId, reset = true, silent = silent)
            } else if (!silent) {
                folderVideos = emptyList()
                folderVideosHasMore = false
            }
        }
    }

    fun loadArticleFavs(reset: Boolean, silent: Boolean = false) {
        if (currentUser == null) return
        if (!reset && (articleFavsLoading || articleFavsLoadingMore || !articleFavsHasMore)) return
        if (silent && (articleFavsLoading || articleFavsLoadingMore)) return
        val reqId = if (reset) ++articleSeq else articleSeq
        val nextPage = if (reset) 1 else articleFavsPage + 1
        if (reset) {
            if (!silent || articleFavs.isEmpty()) {
                articleFavsLoading = true
                articleFavsError = null
            }
            articleFavsLoadingMore = false
            if (!silent) {
                articleFavsPage = 1
                articleFavsHasMore = true
            }
        } else {
            articleFavsLoadingMore = true
        }
        scope.launch {
            val result = biliApi.getFavoriteArticles(page = nextPage, pageSize = 20)
            if (reqId != articleSeq) return@launch
            result.onSuccess { page ->
                if (reset) {
                    if (silent && articleFavs.size > 20) {
                        val freshKeys = page.items.map { it.dynamicId.ifBlank { it.id.toString() } }.toSet()
                        val tail = articleFavs.filterNot { it.dynamicId.ifBlank { it.id.toString() } in freshKeys }
                        articleFavs = page.items + tail
                    } else {
                        articleFavs = page.items
                        articleFavsPage = 1
                        articleFavsHasMore = page.hasMore && page.items.isNotEmpty()
                    }
                } else {
                    val existing = articleFavs.map { it.dynamicId.ifBlank { it.id.toString() } }.toSet()
                    val fresh = page.items.filterNot { it.dynamicId.ifBlank { it.id.toString() } in existing }
                    articleFavs = articleFavs + fresh
                    articleFavsPage = nextPage
                    articleFavsHasMore = page.hasMore && page.items.isNotEmpty()
                }
                articleFavsError = null
                articleFavsLoadedOnce = true
            }.onFailure { err ->
                if (reset && !silent) {
                    articleFavsError = err.message ?: "获取图文收藏夹失败"
                    articleFavsHasMore = false
                }
                articleFavsLoadedOnce = true
            }
            articleFavsLoading = false
            articleFavsLoadingMore = false
        }
    }

    fun syncActiveTabInBackground(silent: Boolean = true) {
        if (userMid <= 0L) return
        syncProfileMeta()
        when (selectedTab) {
            MyBiliProfileTab.WORKS -> loadMyWorks(reset = true, silent = silent && myWorks.isNotEmpty())
            MyBiliProfileTab.HISTORY -> loadHistory(reset = true, silent = silent && historyItems.isNotEmpty())
            MyBiliProfileTab.FAV_FOLDERS -> loadFavFolders(forceRefresh = true, silent = silent && favFolders.isNotEmpty())
            MyBiliProfileTab.ARTICLE_FAVS -> loadArticleFavs(reset = true, silent = silent && articleFavs.isNotEmpty())
        }
    }

    // Immediate profile metadata load on login / user switch
    LaunchedEffect(userMid) {
        if (userMid <= 0L) return@LaunchedEffect
        syncProfileMeta()
    }

    // Load active tab on first visit, or silently re-sync latest Bilibili data whenever switching back
    LaunchedEffect(userMid, selectedTab) {
        if (userMid <= 0L) return@LaunchedEffect
        when (selectedTab) {
            MyBiliProfileTab.WORKS -> {
                if (!myWorksLoadedOnce && !myWorksLoading) {
                    loadMyWorks(reset = true, silent = false)
                } else {
                    loadMyWorks(reset = true, silent = true)
                }
            }
            MyBiliProfileTab.HISTORY -> {
                if (!historyLoadedOnce && !historyLoading) {
                    loadHistory(reset = true, silent = false)
                } else {
                    loadHistory(reset = true, silent = true)
                }
            }
            MyBiliProfileTab.FAV_FOLDERS -> {
                if (!favFoldersLoadedOnce && !favFoldersLoading) {
                    loadFavFolders(forceRefresh = false, silent = false)
                } else {
                    loadFavFolders(forceRefresh = true, silent = true)
                }
            }
            MyBiliProfileTab.ARTICLE_FAVS -> {
                if (!articleFavsLoadedOnce && !articleFavsLoading) {
                    loadArticleFavs(reset = true, silent = false)
                } else {
                    loadArticleFavs(reset = true, silent = true)
                }
            }
        }
    }

    // Real-time background sync whenever user returns to this screen (e.g. after watching a video or opening Bilibili)
    val latestSyncAction by rememberUpdatedState { syncActiveTabInBackground(silent = true) }
    DisposableEffect(lifecycleOwner, userMid) {
        if (userMid <= 0L) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    latestSyncAction()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
    }

    // Quiet periodic live background sync (every 15s while screen is visible & resumed) to stay in sync with Bilibili
    LaunchedEffect(userMid, lifecycleOwner) {
        if (userMid <= 0L) return@LaunchedEffect
        while (isActive) {
            delay(15_000L)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                latestSyncAction()
            }
        }
    }

    // Infinite scroll auto-pagination near list bottom
    val curTabState by rememberUpdatedState(selectedTab)
    val curFolderId by rememberUpdatedState(selectedFolderId)
    val curCanLoadMore by rememberUpdatedState(
        when (selectedTab) {
            MyBiliProfileTab.WORKS -> !myWorksLoading && !myWorksLoadingMore && myWorksHasMore && myWorks.isNotEmpty()
            MyBiliProfileTab.HISTORY -> !historyLoading && !historyLoadingMore && historyHasMore && historyItems.isNotEmpty()
            MyBiliProfileTab.FAV_FOLDERS -> !folderVideosLoading && !folderVideosLoadingMore && folderVideosHasMore && folderVideos.isNotEmpty() && selectedFolderId > 0L
            MyBiliProfileTab.ARTICLE_FAVS -> !articleFavsLoading && !articleFavsLoadingMore && articleFavsHasMore && articleFavs.isNotEmpty()
        }
    )
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            last to info.totalItemsCount
        }
            .distinctUntilChanged()
            .filter { (last, total) -> total > 3 && last >= total - 3 }
            .collect {
                if (curCanLoadMore) {
                    when (curTabState) {
                        MyBiliProfileTab.WORKS -> loadMyWorks(reset = false)
                        MyBiliProfileTab.HISTORY -> loadHistory(reset = false)
                        MyBiliProfileTab.FAV_FOLDERS -> loadFolderVideos(curFolderId, reset = false)
                        MyBiliProfileTab.ARTICLE_FAVS -> loadArticleFavs(reset = false)
                    }
                }
            }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(spaceBg)
            .navigationBarsPadding(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomContentPadding.calculateBottomPadding() + 28.dp),
        ) {
        // 1. Personal Profile Header (unified Douyin-style dark hero consistent with ArtistDetailScreen)
        item(key = "my_bili_profile_header") {
            if (currentUser != null) {
                val displayAvatar = profileMeta?.avatarUrl?.ifBlank { currentUser.avatarUrl } ?: currentUser.avatarUrl
                val displayName = profileMeta?.name?.ifBlank { currentUser.name } ?: currentUser.name
                val displaySign = profileMeta?.sign?.ifBlank { currentUser.sign } ?: currentUser.sign
                val displayLevel = profileMeta?.level ?: 0
                val displayTopPhoto = profileMeta?.topPhotoUrl.orEmpty()
                val meta = profileMeta

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(spaceBg),
                ) {
                    UserSpaceHeroBanner(
                        displayName = displayName,
                        mid = userMid,
                        avatarUrl = displayAvatar,
                        topPhotoUrl = displayTopPhoto,
                        level = displayLevel,
                        vipLabel = if (currentUser.isVip) currentUser.vipLabel else "",
                        onBack = onBack,
                        onOpenBilibili = { openBilibiliAppExternal(context, userMid) },
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(top = 10.dp, bottom = 14.dp),
                    ) {
                        UserSpaceStatsRow(
                            likesCount = meta?.likesCount ?: 0L,
                            followingCount = meta?.followingCount ?: 0L,
                            followerCount = meta?.followerCount ?: 0L,
                            onClickFollowing = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenFollowings()
                            },
                            onClickFollower = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenFollowers()
                            },
                        )
                        if (displaySign.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = displaySign,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = if (isSunny) Color(0xFF475569) else Color(0xFFD2D2DA),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(spaceBg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    UserSpaceHeroBanner(
                        displayName = tr("未登录 B 站账号", "Not Signed in to Bilibili"),
                        mid = 0L,
                        avatarUrl = "",
                        topPhotoUrl = "",
                        level = 0,
                        onBack = onBack,
                        onOpenBilibili = { openBilibiliAppExternal(context, 0L) },
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = tr("登录后即可同步你的投稿作品、历史观看记录与收藏夹", "Sign in to sync your uploads, watch history, and favorites"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isSunny) Color(0xFF64748B) else Color(0xFFA0A0AC),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = onOpenQrLogin,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = UserSpaceFollowPinkColor,
                            contentColor = Color.White,
                        ),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("扫码登录 B 站", "Sign in with Bilibili"), fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
        }

        // 2. Three Partition Tabs: 历史记录 | 收藏夹 | 图文收藏夹
        item(key = "my_bili_profile_tabs") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MyBiliProfileTab.entries.forEach { tab ->
                        val isSelected = tab == selectedTab
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (tab == selectedTab) {
                                        syncActiveTabInBackground(silent = true)
                                    } else {
                                        onSelectTab(tab)
                                    }
                                }
                                .padding(top = 6.dp, bottom = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = tr(tab.label, tab.enLabel),
                                fontSize = 14.8.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) palette.textPrimary else palette.textSecondary,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Spacer(Modifier.height(7.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (isSelected) 30.dp else 0.dp)
                                    .height(2.8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (isSelected) biliPink else Color.Transparent),
                            )
                        }
                    }
                }
                HorizontalDivider(
                    thickness = 0.6.dp,
                    color = palette.glassBorder.copy(alpha = 0.5f),
                )
            }
        }

        // 3. Active Partition Body
        if (currentUser == null) {
            item(key = "guest_empty_hint") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tr("请先点击上方按钮登录 B 站账号", "Tap the button above to sign in first"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textMuted,
                    )
                }
            }
        } else {
            when (selectedTab) {
                MyBiliProfileTab.WORKS -> {
                    if (myWorksLoading && myWorks.isEmpty()) {
                        item(key = "my_works_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 52.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                WhiteCardRefreshLoader(badgeSize = 38.dp, iconSize = 20.dp, tint = UserSpaceFollowPinkColor)
                            }
                        }
                    } else if (myWorks.isEmpty()) {
                        item(key = "my_works_empty") {
                            ProfileErrorOrEmptyBlock(
                                message = "你还没有公开发布的视频作品",
                                actionLabel = "刷新试试",
                                accent = UserSpaceFollowPinkColor,
                                onAction = { loadMyWorks(reset = true) },
                            )
                        }
                    } else {
                        val rows = myWorks.chunked(3)
                        itemsIndexed(
                            items = rows,
                            key = { idx, row -> "my_works_grid_${idx}_${row.firstOrNull()?.uniqueKey.orEmpty()}" },
                        ) { _, rowTracks ->
                            UserSpaceVideoGridRow(
                                rowTracks = rowTracks,
                                cleanTitleEnabled = false,
                                onClickTrack = { track ->
                                    onOpenVideo(
                                        BiliVideoItem(
                                            bvid = track.bvid,
                                            aid = track.aid,
                                            cid = track.cid,
                                            title = track.title,
                                            coverUrl = track.coverUrl,
                                            authorName = currentUser.name,
                                            authorMid = userMid,
                                            authorAvatar = currentUser.avatarUrl,
                                            durationSec = track.durationSec,
                                            viewCount = track.playCount,
                                        ),
                                    )
                                },
                                onLongClickTrack = { track ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    moreMenuVideo = BiliVideoItem(
                                        bvid = track.bvid,
                                        aid = track.aid,
                                        cid = track.cid,
                                        title = track.title,
                                        coverUrl = track.coverUrl,
                                        authorName = currentUser.name,
                                        authorMid = userMid,
                                        authorAvatar = currentUser.avatarUrl,
                                        durationSec = track.durationSec,
                                        viewCount = track.playCount,
                                    )
                                },
                            )
                        }
                        if (myWorksLoadingMore) {
                            item(key = "my_works_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    WhiteCardRefreshLoader(badgeSize = 28.dp, iconSize = 15.dp, tint = UserSpaceFollowPinkColor)
                                }
                            }
                        }
                    }
                }
                MyBiliProfileTab.HISTORY -> {
                    if (historyLoading && historyItems.isEmpty()) {
                        item(key = "hist_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 52.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                WhiteCardRefreshLoader(badgeSize = 38.dp, iconSize = 20.dp, tint = biliPink)
                            }
                        }
                    } else if (historyError != null && historyItems.isEmpty()) {
                        item(key = "hist_err") {
                            ProfileErrorOrEmptyBlock(
                                message = historyError ?: "获取历史记录失败",
                                actionLabel = "重新加载",
                                accent = biliPink,
                                onAction = { loadHistory(reset = true) },
                            )
                        }
                    } else if (historyItems.isEmpty()) {
                        item(key = "hist_empty") {
                            ProfileErrorOrEmptyBlock(
                                message = "暂时还没有 B 站视频观看记录",
                                actionLabel = "刷新试试",
                                accent = biliPink,
                                onAction = { loadHistory(reset = true) },
                            )
                        }
                    } else {
                        items(
                            items = historyItems,
                            key = { "hist_${it.video.bvid}_${it.viewAtSec}" },
                        ) { entry ->
                            MyProfileVideoRow(
                                video = entry.video,
                                progressSec = entry.progressSec,
                                subtitleLine = buildString {
                                    append(entry.video.authorName.ifBlank { "B站UP主" })
                                    val watchProgressLabel = when {
                                        entry.progressSec == -1 -> "已看完"
                                        entry.progressSec > 0 -> "看到 ${Formatters.formatDurationSec(entry.progressSec)}"
                                        else -> ""
                                    }
                                    if (watchProgressLabel.isNotBlank()) {
                                        append(" · ")
                                        append(watchProgressLabel)
                                    }
                                    if (entry.viewAtSec > 0L) {
                                        append(" · ")
                                        append(formatProfileRelativeTime(entry.viewAtSec))
                                    }
                                },
                                accent = biliPink,
                                onClick = { onOpenVideo(entry.video) },
                                onMoreClick = { moreMenuVideo = entry.video },
                            )
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = palette.glassBorder.copy(alpha = 0.35f),
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        if (historyLoadingMore) {
                            item(key = "hist_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 18.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    WhiteCardRefreshLoader(badgeSize = 32.dp, iconSize = 18.dp, tint = biliPink)
                                }
                            }
                        } else if (!historyHasMore) {
                            item(key = "hist_end") {
                                Text(
                                    text = "已加载全部观看记录",
                                    fontSize = 12.sp,
                                    color = palette.textMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 18.dp),
                                )
                            }
                        }
                    }
                }

                MyBiliProfileTab.FAV_FOLDERS -> {
                    // Horizontal Favorite Folder selector pills
                    item(key = "fav_folder_chips") {
                        if (favFoldersLoading && favFolders.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                WhiteCardRefreshLoader(badgeSize = 34.dp, iconSize = 18.dp, tint = biliPink)
                            }
                        } else if (favFolders.isEmpty()) {
                            ProfileErrorOrEmptyBlock(
                                message = "暂未获取到 B 站收藏夹",
                                actionLabel = "重新同步",
                                accent = biliPink,
                                onAction = { loadFavFolders(forceRefresh = true) },
                            )
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(favFolders, key = { "folder_chip_${it.mediaId}" }) { folder ->
                                    val selected = folder.mediaId == selectedFolderId
                                    Box(
                                        modifier = Modifier
                                            .pressableScale(0.96f)
                                            .clip(RoundedCornerShape(50))
                                            .background(
                                                if (selected) biliPink
                                                else palette.softPillBg
                                            )
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                if (folder.mediaId != selectedFolderId) {
                                                    loadFolderVideos(folder.mediaId, reset = true)
                                                }
                                            }
                                            .padding(horizontal = 13.dp, vertical = 7.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "${folder.title} (${folder.mediaCount})",
                                            fontSize = 12.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) Color.White else palette.textPrimary,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (favFolders.isNotEmpty()) {
                        if (folderVideosLoading && folderVideos.isEmpty()) {
                            item(key = "fav_vids_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 44.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    WhiteCardRefreshLoader(badgeSize = 38.dp, iconSize = 20.dp, tint = biliPink)
                                }
                            }
                        } else if (folderVideosError != null && folderVideos.isEmpty()) {
                            item(key = "fav_vids_err") {
                                ProfileErrorOrEmptyBlock(
                                    message = folderVideosError ?: "加载收藏夹视频失败",
                                    actionLabel = "重试",
                                    accent = biliPink,
                                    onAction = { loadFolderVideos(selectedFolderId, reset = true) },
                                )
                            }
                        } else if (folderVideos.isEmpty()) {
                            item(key = "fav_vids_empty") {
                                ProfileErrorOrEmptyBlock(
                                    message = "这个收藏夹里还没有有效视频",
                                    actionLabel = "刷新",
                                    accent = biliPink,
                                    onAction = { loadFolderVideos(selectedFolderId, reset = true) },
                                )
                            }
                        } else {
                            items(
                                items = folderVideos,
                                key = { "fav_vid_${selectedFolderId}_${it.bvid}" },
                            ) { video ->
                                MyProfileVideoRow(
                                    video = video,
                                    progressSec = 0,
                                    subtitleLine = buildString {
                                        append(video.authorName.ifBlank { "B站UP主" })
                                        if (video.viewCount > 0L) {
                                            append(" · ")
                                            append(Formatters.formatPlayCount(video.viewCount))
                                            append("播放")
                                        }
                                        if (video.publishTimeSec > 0L) {
                                            append(" · ")
                                            append(formatProfileRelativeTime(video.publishTimeSec))
                                        }
                                    },
                                    accent = biliPink,
                                    onClick = { onOpenVideo(video) },
                                    onMoreClick = { moreMenuVideo = video },
                                )
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = palette.glassBorder.copy(alpha = 0.35f),
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                            if (folderVideosLoadingMore) {
                                item(key = "fav_vids_more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 18.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        WhiteCardRefreshLoader(badgeSize = 32.dp, iconSize = 18.dp, tint = biliPink)
                                    }
                                }
                            } else if (!folderVideosHasMore) {
                                item(key = "fav_vids_end") {
                                    Text(
                                        text = "已展示该收藏夹全部视频",
                                        fontSize = 12.sp,
                                        color = palette.textMuted,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                MyBiliProfileTab.ARTICLE_FAVS -> {
                    if (articleFavsLoading && articleFavs.isEmpty()) {
                        item(key = "art_fav_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 52.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                WhiteCardRefreshLoader(badgeSize = 38.dp, iconSize = 20.dp, tint = biliPink)
                            }
                        }
                    } else if (articleFavsError != null && articleFavs.isEmpty()) {
                        item(key = "art_fav_err") {
                            ProfileErrorOrEmptyBlock(
                                message = articleFavsError ?: "获取图文收藏夹失败",
                                actionLabel = "重试",
                                accent = biliPink,
                                onAction = { loadArticleFavs(reset = true) },
                            )
                        }
                    } else if (articleFavs.isEmpty()) {
                        item(key = "art_fav_empty") {
                            ProfileErrorOrEmptyBlock(
                                message = "图文收藏夹还是空的，去帖子专栏收藏喜欢的图文吧",
                                actionLabel = "刷新试试",
                                accent = biliPink,
                                onAction = { loadArticleFavs(reset = true) },
                            )
                        }
                    } else {
                        items(
                            items = articleFavs,
                            key = { "art_fav_${it.dynamicId.ifBlank { it.id.toString() }}" },
                        ) { article ->
                            MyProfileArticleFavRow(
                                article = article,
                                accent = biliPink,
                                onClick = { onOpenArticle(article) },
                            )
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = palette.glassBorder.copy(alpha = 0.35f),
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        if (articleFavsLoadingMore) {
                            item(key = "art_fav_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 18.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    WhiteCardRefreshLoader(badgeSize = 32.dp, iconSize = 18.dp, tint = biliPink)
                                }
                            }
                        } else if (!articleFavsHasMore) {
                            item(key = "art_fav_end") {
                                Text(
                                    text = "已加载全部图文收藏",
                                    fontSize = 12.sp,
                                    color = palette.textMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }

    // Video `···` action sheet
    moreMenuVideo?.let { video ->
        ModalBottomSheet(
            onDismissRequest = { moreMenuVideo = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = if (palette.isDark) palette.bgSurface else Color.White,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(
                    text = video.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${video.authorName} · ${video.bvid}",
                    fontSize = 12.sp,
                    color = palette.textMuted,
                )
                Spacer(Modifier.height(14.dp))
                LittleTvSheetRow(
                    icon = Icons.Rounded.PlayArrow,
                    label = "打开视频播放页",
                    onClick = {
                        moreMenuVideo = null
                        onOpenVideo(video)
                    },
                )
                LittleTvSheetRow(
                    icon = Icons.Rounded.Headphones,
                    label = "仅后台听音频（息屏听歌）",
                    onClick = {
                        moreMenuVideo = null
                        onPlayAudioOnly(
                            Track(
                                bvid = video.bvid,
                                cid = video.cid,
                                aid = video.aid,
                                title = video.title,
                                artist = video.authorName,
                                artistMid = video.authorMid,
                                coverUrl = video.coverUrl,
                                durationSec = video.durationSec,
                                playCount = video.viewCount,
                            )
                        )
                    },
                )
                LittleTvSheetRow(
                    icon = Icons.Rounded.ContentCopy,
                    label = "复制 BV 号 (${video.bvid})",
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("bvid", video.bvid))
                        Toast.makeText(context, "已复制 ${video.bvid}", Toast.LENGTH_SHORT).show()
                        moreMenuVideo = null
                    },
                )
                LittleTvSheetRow(
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    label = "在 B 站 / 浏览器打开",
                    onClick = {
                        openBiliVideoExternal(context, video.bvid)
                        moreMenuVideo = null
                    },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun MyProfileVideoRow(
    video: BiliVideoItem,
    progressSec: Int,
    subtitleLine: String,
    accent: Color,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val progressFraction = remember(progressSec, video.durationSec) {
        when {
            progressSec == -1 -> 1f
            progressSec > 0 && video.durationSec > 0 ->
                (progressSec.toFloat() / video.durationSec.toFloat()).coerceIn(0.04f, 1f)
            else -> 0f
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 15.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(136.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.bgElevated),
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
                        .padding(end = 5.dp, bottom = if (progressFraction > 0f) 6.dp else 5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.74f))
                        .padding(horizontal = 5.dp, vertical = 1.5.dp),
                ) {
                    Text(
                        text = Formatters.formatDurationSec(video.durationSec),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
            if (progressFraction > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.Black.copy(alpha = 0.4f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressFraction)
                            .background(accent),
                    )
                }
            }
        }

        Spacer(Modifier.width(11.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = video.title,
                fontSize = 13.8.sp,
                lineHeight = 18.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitleLine,
                fontSize = 11.5.sp,
                lineHeight = 15.5.sp,
                color = palette.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        IconButton(
            onClick = onMoreClick,
            modifier = Modifier.size(34.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "更多",
                tint = palette.textMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun MyProfileArticleFavRow(
    article: BiliArticleItem,
    accent: Color,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = article.title,
                fontSize = 14.2.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Bold,
                color = if (palette.isDark) palette.textPrimary else Color(0xFF14161A),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 2.dp),
            ) {
                Text(
                    text = article.authorName.ifBlank { "B站UP主" },
                    fontSize = 11.5.sp,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (article.likeCount > 0L) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ThumbUpOffAlt,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = Formatters.formatPlayCount(article.likeCount),
                            fontSize = 11.sp,
                            color = palette.textMuted,
                        )
                    }
                }
                if (article.categoryName.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(accent.copy(alpha = if (palette.isDark) 0.18f else 0.10f))
                            .padding(horizontal = 5.dp, vertical = 1.5.dp),
                    ) {
                        Text(
                            text = article.categoryName,
                            fontSize = 10.sp,
                            color = accent,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (article.coverUrl.isNotBlank()) {
            Spacer(Modifier.width(12.dp))
            AsyncImage(
                model = article.coverUrl,
                contentDescription = article.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(106.dp)
                    .height(78.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.bgElevated),
            )
        }
    }
}

@Composable
private fun ProfileErrorOrEmptyBlock(
    message: String,
    actionLabel: String,
    accent: Color,
    onAction: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = onAction) {
            Text(actionLabel, color = accent, fontWeight = FontWeight.SemiBold)
        }
    }
}

internal fun openBilibiliAppExternal(context: Context, userMid: Long) {
    // 1. Try opening user's space or home directly via Bilibili app URI scheme
    val schemeUri = if (userMid > 0L) "bilibili://space/$userMid" else "bilibili://main/home/"
    val openedScheme = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(schemeUri)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        true
    }.getOrDefault(false)
    if (openedScheme) return

    // 2. Fallback: launch installed Bilibili app directly (CN or International client)
    val pm = context.packageManager
    val appLaunch = listOf("tv.danmaku.bili", "com.bilibili.app.in", "com.bilibili.app.blue")
        .firstNotNullOfOrNull { pkg -> pm.getLaunchIntentForPackage(pkg) }
    if (appLaunch != null) {
        val launched = runCatching {
            appLaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(appLaunch)
            true
        }.getOrDefault(false)
        if (launched) return
    }

    // 3. Final fallback: open Bilibili space or homepage in browser
    val webUrl = if (userMid > 0L) "https://space.bilibili.com/$userMid" else "https://m.bilibili.com"
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }.onFailure {
        Toast.makeText(context, "未找到可打开 B 站的应用", Toast.LENGTH_SHORT).show()
    }
}

private fun formatProfileRelativeTime(epochSec: Long): String {
    if (epochSec <= 0L) return ""
    val nowSec = System.currentTimeMillis() / 1000L
    val diff = (nowSec - epochSec).coerceAtLeast(0L)
    return when {
        diff < 60L -> "刚刚"
        diff < 3600L -> "${diff / 60L}分钟前"
        diff < 86400L -> "${diff / 3600L}小时前"
        diff < 30L * 86400L -> "${diff / 86400L}天前"
        diff < 365L * 86400L -> "${(diff / (30L * 86400L)).coerceIn(1L, 11L)}个月前"
        else -> "${diff / (365L * 86400L)}年前"
    }
}
