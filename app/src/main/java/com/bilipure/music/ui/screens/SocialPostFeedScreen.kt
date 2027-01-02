package com.bilipure.music.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.BiliComment
import com.bilipure.music.domain.model.CommentSortMode
import com.bilipure.music.ui.components.BiliLevelBadge
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import coil.Coil
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import coil.size.Size
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.network.BiliHttpClient
import com.bilipure.music.core.player.SharedVideoHandoffPool
import com.bilipure.music.core.posts.PostContentFilter
import com.bilipure.music.core.posts.PostContentType
import com.bilipure.music.core.posts.PostFeedItem
import com.bilipure.music.core.posts.SocialPostClassifier
import com.bilipure.music.core.posts.SocialPostFeedController
import com.bilipure.music.core.posts.SocialPostMode
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.BiliArticleItem
import com.bilipure.music.ui.components.LazyListExposureTracker
import com.bilipure.music.ui.components.SpinningRefreshArrow
import com.bilipure.music.ui.components.formatRelativeFeedTime
import com.bilipure.music.ui.components.openExternalUrlInCustomTab
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.LocalReducedMotion
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 2nd-Floor (二楼) X-Style Unified Social Posts Screen:
 * - Unifies Featured (精选推荐), Daily (用户日常), and Space Dynamics (空间动态) into one continuous timeline
 * - Top sub-bar: 「为你推荐」「只看关注」「分区 ⌄」 + right-aligned content-form filter trigger
 * - Preserves per-mode scroll position, inline long-text expand state by stableId, and zero-jump refresh
 * - Strictly isolates 2nd-floor state from 1st-floor `BiliArticleColumnScreen`
 */
@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialPostFeedScreen(
    controller: SocialPostFeedController,
    biliApi: BiliApiService,
    biliHttp: BiliHttpClient,
    followedSeedMids: List<Long>,
    isBiliLoggedIn: Boolean,
    isActivePage: Boolean = true,
    activeTabRetapSeq: Int = 0,
    topContentPadding: Dp,
    fullTopClearance: Dp = topContentPadding,
    headerRevealFractionOverride: Float? = null,
    bottomBarClearance: Dp = 18.dp,
    onTopHeaderVisibilityChange: (Boolean) -> Unit = {},
    onOpenQrLogin: () -> Unit = {},
    onOpenAuthorProfile: (Long) -> Unit = {},
    onOpenArticleReader: (BiliArticleItem, Boolean) -> Unit = { _, _ -> },
    onOpenDynamicVideo: (BiliArticleItem) -> Unit = {},
    knownLiveRoomsByUid: Map<Long, com.bilipure.music.core.live.LiveRoom> = emptyMap(),
    onOpenLiveRoom: ((com.bilipure.music.core.live.LiveRoom) -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val palette = LocalBiliPurePalette.current
    val reducedMotion = LocalReducedMotion.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by controller.uiState.collectAsState()

    LaunchedEffect(isActivePage) {
        controller.onPageVisibilityChanged(isActivePage)
    }

    LaunchedEffect(isActivePage, isBiliLoggedIn, followedSeedMids.size) {
        controller.ensureInitialized(
            followedSeedMids = followedSeedMids,
            isBiliLoggedIn = isBiliLoggedIn,
            isPageVisible = isActivePage,
        )
    }

    // MikuMiku visual tokens adapted cleanly to X OLED Dark & Sunny White-Blue modes
    // Real GPU Gaussian blur backdrop on Android 12+ (single-pass hardware progressive frosted glass)
    val supportsRealBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val isDark = palette.isDark
    val bgColor = if (isDark) Color(0xFF000000) else Color.White
    val subBarFrostedSheen = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(listOf(Color(0x0EFFFFFF), Color(0x02FFFFFF)))
        } else {
            Brush.verticalGradient(listOf(Color(0x14FFFFFF), Color(0x04000000)))
        }
    }
    val inkColor = if (isDark) Color(0xFFE7E9EA) else Color(0xFF0F1419)
    val subInkColor = if (isDark) Color(0xFF71767B) else Color(0xFF536471)
    val dividerColor = if (isDark) Color(0xFF1F2227) else Color(0xFFEFF3F4)
    val brandPink = palette.brandAccent
    val feedBackdropLayer = rememberGraphicsLayer()

    // Pre-indexed map remembered once per list emission (ZERO per-frame HashMap allocations at 120Hz!)
    val itemsById = remember(state.items) { state.items.associateBy { it.stableId } }

    // Independent LazyListState per mode (scroll positions preserved across tab switches & returns)
    val listStates = remember { mutableMapOf<String, LazyListState>() }
    val currentListState = listStates.getOrPut(state.mode.cacheKey) { LazyListState() }

    // Inline expand state keyed strictly by stableId (no recycling bleed)
    val expandedPostIds = remember { mutableStateMapOf<String, Boolean>() }

    // Sheet & Lightbox states
    var showFilterSheet by remember { mutableStateOf(false) }
    var moreTargetPost by remember { mutableStateOf<PostFeedItem?>(null) }
    var lightboxState by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }

    // -------------------------------------------------------------------------
    // Single-Instance Muted Inline Video Auto-Preview (never steals music audio focus!)
    // + Exact per-post video aspect ratio cache (API dimension + ExoPlayer ground truth)
    // -------------------------------------------------------------------------
    var isLifecycleResumed by remember { mutableStateOf(true) }
    var activePreviewPostId by remember { mutableStateOf<String?>(null) }
    var activePreviewBvid by remember { mutableStateOf<String?>(null) }
    var isPreviewFirstFrameRendered by remember { mutableStateOf(false) }
    var isPreviewMuted by remember { mutableStateOf(true) }
    val resolvedVideoAspectByPostId = remember { mutableStateMapOf<String, Float>() }
    val hotCommentsByPostId = remember { mutableStateMapOf<String, List<BiliComment>>() }
    val hotCommentOrder = remember { ArrayDeque<String>() }
    val inFlightHotCommentIds = remember { mutableSetOf<String>() }
    val hotCommentSemaphore = remember { Semaphore(2) }
    val enrichedAuthorMetaByMid = remember { mutableStateMapOf<Long, Triple<String, Int, Int>>() }
    val inFlightAuthorMids = remember { mutableSetOf<Long>() }
    val polledLiveRoomsByUid = remember { mutableStateMapOf<Long, com.bilipure.music.core.live.LiveRoom?>() }
    val checkedLiveUids = remember { mutableSetOf<Long>() }

    // Batch-check live streaming status ONLY when Posts page is active (avoids background network contention!)
    LaunchedEffect(state.items, isActivePage) {
        if (!isActivePage || state.items.isEmpty()) return@LaunchedEffect
        val unchecked = state.items
            .asSequence()
            .map { it.author.mid }
            .filter { it > 0L && it !in knownLiveRoomsByUid && it !in checkedLiveUids }
            .distinct()
            .take(40)
            .toList()
        if (unchecked.isEmpty()) return@LaunchedEffect
        checkedLiveUids.addAll(unchecked)
        val liveMap = withContext(Dispatchers.IO) {
            runCatching { biliApi.getBiliLiveRoomsByUids(unchecked) }.getOrDefault(emptyMap())
        }
        for (uid in unchecked) {
            polledLiveRoomsByUid[uid] = liveMap[uid]
        }
    }

    // Centralized scroll-settled viewport enricher (REPLACES per-item LaunchedEffect storms!):
    // - Zero network calls or SnapshotStateMap churn while flinging at 120Hz
    // - Batches UP pendant/lightning enrichment in 1 request per settled viewport
    // - Lazily loads hot comments (2-3 replies) for at most 2 visible posts after scroll settles
    LaunchedEffect(currentListState, itemsById, isActivePage, isLifecycleResumed) {
        if (!isActivePage || !isLifecycleResumed || itemsById.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            if (currentListState.isScrollInProgress) return@snapshotFlow emptyList<String>()
            currentListState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String }
        }.distinctUntilChanged().collect { visibleKeys ->
            if (visibleKeys.isEmpty()) return@collect
            delay(140L)
            if (currentListState.isScrollInProgress || !isActivePage || !isLifecycleResumed) return@collect

            val visiblePosts = visibleKeys.mapNotNull { itemsById[it] }
            // 1. Batch-enrich missing UP pendant/lightning metadata in a single IO call
            val needAuthorEnrich = visiblePosts
                .filter { p ->
                    val mid = p.author.mid
                    mid > 0L &&
                        !(p.author.pendantUrl.isNotBlank() && p.author.officialType in 0..1) &&
                        !enrichedAuthorMetaByMid.containsKey(mid) &&
                        inFlightAuthorMids.add(mid)
                }
                .distinctBy { it.author.mid }
                .take(6)
            if (needAuthorEnrich.isNotEmpty()) {
                launch {
                    try {
                        val enriched = withContext(Dispatchers.IO) {
                            runCatching {
                                biliApi.enrichArticleAuthors(needAuthorEnrich.map { it.rawArticle })
                            }.getOrDefault(emptyList())
                        }
                        val enrichedByMid = enriched.associateBy { it.authorMid }
                        for (p in needAuthorEnrich) {
                            val mid = p.author.mid
                            val e = enrichedByMid[mid]
                            enrichedAuthorMetaByMid[mid] = Triple(
                                e?.authorPendantUrl.orEmpty(),
                                e?.authorOfficialType ?: -1,
                                e?.authorLevel ?: 0,
                            )
                        }
                    } finally {
                        needAuthorEnrich.forEach { inFlightAuthorMids.remove(it.author.mid) }
                    }
                }
            }

            // 2. Fetch 2-3 hot comments strictly after scroll fully settles (max 2 visible posts per settle)
            delay(160L)
            if (currentListState.isScrollInProgress || !isActivePage || !isLifecycleResumed) return@collect
            val needComments = visiblePosts
                .filter { p ->
                    val oid = p.rawArticle.effectiveCommentOid
                    val hasReplies = p.replyCount == null || p.replyCount > 0L
                    oid > 0L &&
                        hasReplies &&
                        !hotCommentsByPostId.containsKey(p.stableId) &&
                        inFlightHotCommentIds.add(p.stableId)
                }
                .take(2)
            for (post in needComments) {
                launch {
                    try {
                        hotCommentSemaphore.withPermit {
                            val res = withContext(Dispatchers.IO) {
                                runCatching {
                                    biliApi.getArticleComments(
                                        cvId = post.rawArticle.effectiveCommentOid,
                                        sortMode = CommentSortMode.HOT,
                                        page = 1,
                                        replyType = post.rawArticle.effectiveCommentType,
                                    )
                                }.getOrNull()
                            }
                            val topReplies = res?.comments
                                .orEmpty()
                                .filter { it.message.isNotBlank() }
                                .take(3)
                            // Bounded LRU eviction (never wipes currently visible posts with .clear()!)
                            while (hotCommentOrder.size >= 140) {
                                val oldest = hotCommentOrder.removeFirstOrNull() ?: break
                                hotCommentsByPostId.remove(oldest)
                            }
                            hotCommentOrder.addLast(post.stableId)
                            hotCommentsByPostId[post.stableId] = topReplies
                        }
                    } finally {
                        inFlightHotCommentIds.remove(post.stableId)
                    }
                }
            }
        }
    }
    val probedVideoBvids = remember { mutableSetOf<String>() }

    val previewDataSourceFactory = remember(biliHttp) {
        OkHttpDataSource.Factory(biliHttp.mediaClient).setDefaultRequestProperties(
            mapOf(
                "Referer" to BiliHttpClient.BILI_REFERER,
                "Origin" to BiliHttpClient.BILI_ORIGIN,
                "User-Agent" to BiliHttpClient.DESKTOP_UA,
            ),
        )
    }
    val inlinePreviewPlayer = remember(context) {
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(1_500, 6_000, 500, 1_000)
            .build()
        val renderersFactory = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
        ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(attrs, false) // handleAudioFocus = false -> muted autoplay NEVER pauses music!
            .build().apply {
                repeatMode = Player.REPEAT_MODE_ONE
                volume = 0f
                playWhenReady = false
            }
    }

    DisposableEffect(inlinePreviewPlayer, lifecycleOwner) {
        val playerListener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isPreviewFirstFrameRendered = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                val rawW = videoSize.width
                val rawH = videoSize.height
                if (rawW <= 0 || rawH <= 0) return
                val rot = ((videoSize.unappliedRotationDegrees % 360) + 360) % 360
                val par = videoSize.pixelWidthHeightRatio.takeIf { it > 0f } ?: 1f
                val effW = if (rot == 90 || rot == 270) rawH.toFloat() else rawW.toFloat() * par
                val effH = if (rot == 90 || rot == 270) rawW.toFloat() * par else rawH.toFloat()
                if (effW > 0f && effH > 0f) {
                    val ratio = (effW / effH).coerceIn(0.30f, 3.5f)
                    activePreviewPostId?.let { pid ->
                        resolvedVideoAspectByPostId[pid] = ratio
                    }
                    activePreviewBvid?.let { bv ->
                        biliApi.cacheVideoAspectRatio(bv, ratio)
                    }
                }
            }
        }
        val lifecycleObs = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isLifecycleResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    isLifecycleResumed = false
                    inlinePreviewPlayer.playWhenReady = false
                    inlinePreviewPlayer.pause()
                }
                else -> Unit
            }
        }
        inlinePreviewPlayer.addListener(playerListener)
        lifecycleOwner.lifecycle.addObserver(lifecycleObs)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObs)
            inlinePreviewPlayer.removeListener(playerListener)
            runCatching { inlinePreviewPlayer.release() }
        }
    }

    LaunchedEffect(isPreviewMuted) {
        inlinePreviewPlayer.volume = if (isPreviewMuted) 0f else 1f
    }

    val canAutoPlayInline = isActivePage && isLifecycleResumed && lightboxState == null && moreTargetPost == null && !showFilterSheet

    // Proactively resolve exact video aspect ratio for visible video posts AFTER scroll settles
    // (zero per-frame HashMap allocations during 120Hz fling!)
    LaunchedEffect(currentListState, itemsById, isActivePage) {
        if (!isActivePage || itemsById.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            if (currentListState.isScrollInProgress) return@snapshotFlow emptyList<Pair<String, String>>()
            currentListState.layoutInfo.visibleItemsInfo.mapNotNull { info ->
                val key = info.key as? String ?: return@mapNotNull null
                val post = itemsById[key] ?: return@mapNotNull null
                if (!post.isVideo || post.videoBvid.isBlank()) return@mapNotNull null
                val firstMedia = post.media.firstOrNull()
                if (firstMedia?.aspectRatio != null) return@mapNotNull null
                if (resolvedVideoAspectByPostId[post.stableId] != null) return@mapNotNull null
                post.stableId to post.videoBvid
            }
        }.distinctUntilChanged().collect { missing ->
            missing.forEach { (postId, bvid) ->
                val cached = biliApi.peekCachedVideoAspectRatio(bvid)
                if (cached != null) {
                    resolvedVideoAspectByPostId[postId] = cached
                } else if (probedVideoBvids.add(bvid)) {
                    launch {
                        val ratio = withContext(Dispatchers.IO) {
                            biliApi.resolveVideoAspectRatio(bvid)
                        }
                        if (ratio != null) {
                            resolvedVideoAspectByPostId[postId] = ratio
                        }
                    }
                }
            }
        }
    }

    // Pick at most ONE visible video post after scroll settles
    var settledCandidate by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(currentListState, itemsById, canAutoPlayInline) {
        if (!canAutoPlayInline) {
            settledCandidate = null
            return@LaunchedEffect
        }
        snapshotFlow {
            if (currentListState.isScrollInProgress) return@snapshotFlow null
            val layout = currentListState.layoutInfo
            val vpStart = layout.viewportStartOffset
            val vpEnd = layout.viewportEndOffset
            if (vpEnd <= vpStart) return@snapshotFlow null
            var best: Pair<String, String>? = null
            var bestFraction = 0.55f
            for (info in layout.visibleItemsInfo) {
                val key = info.key as? String ?: continue
                val post = itemsById[key] ?: continue
                if (!post.isVideo || post.videoBvid.isBlank()) continue
                val visTop = info.offset.coerceAtLeast(vpStart)
                val visBottom = (info.offset + info.size).coerceAtMost(vpEnd)
                val visH = (visBottom - visTop).coerceAtLeast(0)
                val frac = if (info.size > 0) visH.toFloat() / info.size.toFloat() else 0f
                if (frac > bestFraction) {
                    bestFraction = frac
                    best = post.stableId to post.videoBvid
                }
            }
            best
        }.distinctUntilChanged().collect { cand ->
            if (cand == null) {
                settledCandidate = null
            } else {
                delay(420L)
                if (!currentListState.isScrollInProgress && canAutoPlayInline) {
                    settledCandidate = cand
                }
            }
        }
    }

    LaunchedEffect(settledCandidate, canAutoPlayInline) {
        val target = settledCandidate
        if (!canAutoPlayInline || target == null) {
            inlinePreviewPlayer.playWhenReady = false
            inlinePreviewPlayer.pause()
            if (!canAutoPlayInline) {
                activePreviewPostId = null
                activePreviewBvid = null
                isPreviewFirstFrameRendered = false
            }
            return@LaunchedEffect
        }
        val (postId, bvid) = target
        if (activePreviewPostId == postId && activePreviewBvid == bvid && inlinePreviewPlayer.playbackState != Player.STATE_IDLE) {
            inlinePreviewPlayer.volume = if (isPreviewMuted) 0f else 1f
            inlinePreviewPlayer.playWhenReady = true
            return@LaunchedEffect
        }

        // Reset to muted whenever auto-starting a new video
        isPreviewMuted = true
        isPreviewFirstFrameRendered = false
        val cachedPlayRes = SharedVideoHandoffPool.getStreamCache(bvid)
        val playRes = cachedPlayRes ?: runCatching {
            biliApi.resolveVideoStreams(bvid = bvid, cid = 0L, preferredQn = 64)
        }.getOrNull()?.also { res ->
            SharedVideoHandoffPool.putStreamCache(bvid, res)
        }
        val urls: Pair<String, String>? = if (playRes != null && playRes.options.isNotEmpty()) {
            val opt = playRes.options[playRes.activeIndex.coerceIn(0, playRes.options.lastIndex)]
            val knownAspect = biliApi.peekCachedVideoAspectRatio(bvid)
                ?: if (opt.width > 0 && opt.height > 0) (opt.width.toFloat() / opt.height.toFloat()).coerceIn(0.30f, 3.5f) else null
            if (knownAspect != null && resolvedVideoAspectByPostId[postId] == null) {
                resolvedVideoAspectByPostId[postId] = knownAspect
            }
            opt.videoUrl to opt.audioUrl
        } else {
            runCatching { biliApi.resolveVideoHtml5Fallback(bvid, 0L) }.getOrNull()
                ?.videoUrl?.takeIf { it.isNotBlank() }?.let { it to "" }
        }
        if (urls == null || settledCandidate != target || !canAutoPlayInline) return@LaunchedEffect

        activePreviewPostId = postId
        activePreviewBvid = bvid
        val videoSource = ProgressiveMediaSource.Factory(previewDataSourceFactory)
            .createMediaSource(MediaItem.fromUri(urls.first))
        val mediaSource = if (urls.second.isNotBlank()) {
            val audioSource = ProgressiveMediaSource.Factory(previewDataSourceFactory)
                .createMediaSource(MediaItem.fromUri(urls.second))
            MergingMediaSource(videoSource, audioSource)
        } else {
            videoSource
        }
        inlinePreviewPlayer.setMediaSource(mediaSource)
        inlinePreviewPlayer.volume = 0f
        inlinePreviewPlayer.prepare()
        inlinePreviewPlayer.playWhenReady = true
    }

    // Retap on bottom Posts tab: scroll to top first, then debounced refresh when already at top
    var lastPostsRetapRefreshMs by remember { mutableStateOf(0L) }
    LaunchedEffect(activeTabRetapSeq) {
        if (activeTabRetapSeq > 0) {
            val isScrolled = currentListState.firstVisibleItemIndex > 0 || currentListState.firstVisibleItemScrollOffset > 20
            if (isScrolled) {
                onTopHeaderVisibilityChange(true)
                runCatching { currentListState.animateScrollToItem(0) }
            } else {
                val now = System.currentTimeMillis()
                if (!state.isRefreshing && !state.isLoading && now - lastPostsRetapRefreshMs >= 1_200L) {
                    lastPostsRetapRefreshMs = now
                    controller.refresh(forceNetwork = true)
                }
            }
        }
    }

    // Force top/bottom chrome revealed whenever user returns to the very top of the Posts timeline
    val isPostsAtTop by remember(currentListState) {
        derivedStateOf {
            currentListState.firstVisibleItemIndex == 0 && currentListState.firstVisibleItemScrollOffset < 18
        }
    }
    LaunchedEffect(isPostsAtTop, isActivePage) {
        if (isActivePage && isPostsAtTop) {
            onTopHeaderVisibilityChange(true)
        }
    }

    // Hide/show upper 2F bar + bottom bar on vertical scroll with horizontal-drag guard & jitter hysteresis
    val headerScrollConnection = remember(onTopHeaderVisibilityChange, currentListState) {
        var accumDy = 0f
        var lastToggleMs = 0L
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    if (kotlin.math.abs(available.x) > kotlin.math.abs(available.y) * 1.15f) return Offset.Zero
                    if (currentListState.firstVisibleItemIndex == 0 && currentListState.firstVisibleItemScrollOffset < 18) {
                        onTopHeaderVisibilityChange(true)
                        accumDy = 0f
                        return Offset.Zero
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastToggleMs < 220L) return Offset.Zero
                    val dy = available.y
                    if ((dy < 0 && accumDy > 0) || (dy > 0 && accumDy < 0)) accumDy = 0f
                    accumDy += dy
                    if (accumDy < -56f) {
                        onTopHeaderVisibilityChange(false)
                        accumDy = 0f
                        lastToggleMs = now
                    } else if (accumDy > 36f) {
                        onTopHeaderVisibilityChange(true)
                        accumDy = 0f
                        lastToggleMs = now
                    }
                }
                return Offset.Zero
            }
        }
    }

    // Infinite scroll prefetch when approaching bottom (8 items ahead -> hits 0ms pre-fetched buffer!)
    LaunchedEffect(currentListState, state.mode, state.filter, state.hasMore, state.isLoadingMore) {
        snapshotFlow {
            val layout = currentListState.layoutInfo
            val total = layout.totalItemsCount
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 4 && lastVisible >= total - 8
        }.distinctUntilChanged().filter { it }.collect {
            if (state.hasMore && !state.isLoading && !state.isLoadingMore) {
                controller.loadMore()
            }
        }
    }

    // Network-aware & viewport-cancelling Coil thumbnail/avatar lookahead prefetcher:
    // - Wi-Fi: 8 upcoming posts (avatar + up to 2 thumbs); Metered/Cellular: 4 upcoming posts (avatar + 1 thumb)
    // - Cancels pending requests for cards scrolled far away; pauses while inline video is loading first frame
    val prefetchedThumbUrls = remember { HashSet<String>() }
    val activePrefetchByIndex = remember { mutableMapOf<Int, MutableList<coil.request.Disposable>>() }
    DisposableEffect(Unit) {
        onDispose {
            activePrefetchByIndex.values.flatten().forEach { runCatching { it.dispose() } }
            activePrefetchByIndex.clear()
        }
    }
    LaunchedEffect(currentListState, state.items, isActivePage, isLifecycleResumed, activePreviewPostId, isPreviewFirstFrameRendered) {
        if (!isActivePage || !isLifecycleResumed || state.items.isEmpty()) return@LaunchedEffect
        val videoBuffering = activePreviewPostId != null && !isPreviewFirstFrameRendered
        if (videoBuffering) return@LaunchedEffect
        snapshotFlow {
            val vis = currentListState.layoutInfo.visibleItemsInfo
            val firstIdx = vis.firstOrNull()?.index ?: 0
            val lastIdx = vis.lastOrNull()?.index ?: 0
            firstIdx to lastIdx
        }.distinctUntilChanged().collect { (firstVisibleIdx, lastVisibleIdx) ->
            val items = state.items
            val metered = controller.isNetworkMetered()
            val aheadCount = if (metered) 4 else 8
            val mediaPerPost = if (metered) 1 else 2

            // Cancel redundant in-flight image prefetches far outside the active viewport window
            val keepMin = (firstVisibleIdx - 3).coerceAtLeast(0)
            val keepMax = lastVisibleIdx + aheadCount + 2
            val staleKeys = activePrefetchByIndex.keys.filter { it < keepMin || it > keepMax }
            for (k in staleKeys) {
                activePrefetchByIndex.remove(k)?.forEach { runCatching { it.dispose() } }
            }

            val start = (lastVisibleIdx + 1).coerceAtLeast(0)
            val end = (lastVisibleIdx + 1 + aheadCount).coerceAtMost(items.size)
            if (start >= end) return@collect
            if (prefetchedThumbUrls.size > 360) prefetchedThumbUrls.clear()
            val loader = Coil.imageLoader(context)
            // Phase 1 (Immediate): warm tiny 96x96 WebP avatars FIRST so avatars never lag behind photos
            for (i in start until end) {
                val post = items[i]
                val disposables = activePrefetchByIndex.getOrPut(i) { mutableListOf() }
                val avatar = SocialPostClassifier.toBiliAvatarUrl(post.author.avatarUrl, 96)
                if (avatar.isNotBlank() && prefetchedThumbUrls.add(avatar)) {
                    disposables += loader.enqueue(
                        ImageRequest.Builder(context)
                            .data(avatar)
                            .size(Size(96, 96))
                            .scale(Scale.FILL)
                            .precision(Precision.INEXACT)
                            .memoryCacheKey(avatar)
                            .diskCacheKey(avatar)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .build()
                    )
                }
            }
            // Phase 2: brief debounce so rapid 120Hz flings don't flood OkHttp with skipped thumbnails
            delay(70L)
            for (i in start until end) {
                val post = items[i]
                val disposables = activePrefetchByIndex.getOrPut(i) { mutableListOf() }
                val targetPx = if (post.media.size == 1) 760 else if (post.media.size == 2) 480 else 380
                post.media.take(mediaPerPost).forEach { m ->
                    val thumb = m.thumbnailUrl.ifBlank { m.url }
                    if (thumb.isNotBlank() && !m.isGif && prefetchedThumbUrls.add(thumb)) {
                        disposables += loader.enqueue(
                            ImageRequest.Builder(context)
                                .data(thumb)
                                .size(Size(targetPx, targetPx))
                                .scale(Scale.FILL)
                                .precision(Precision.INEXACT)
                                .memoryCacheKey(thumb)
                                .diskCacheKey(thumb)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .build()
                        )
                    }
                }
            }
        }
    }

    // Real viewport exposure & dwell tracking:
    // Automatically pauses when page is inactive, backgrounded, or occluded by sheets/lightbox!
    val exposureTrackingActive = state.items.isNotEmpty() &&
        isActivePage &&
        isLifecycleResumed &&
        lightboxState == null &&
        moreTargetPost == null &&
        !showFilterSheet
    LazyListExposureTracker(
        listState = currentListState,
        enabled = exposureTrackingActive,
        items = state.items,
        itemKey = { it.stableId },
        onGenuineExposure = { controller.recordGenuineExposure(it) },
        onDwell3s = { controller.recordDwell3s(it) },
        onDwell8s = { controller.recordDwell8s(it) },
        onFastSwipe = { controller.recordFastSwipe(it) },
    )

    val subBarFullHeight = 42.dp
    // Synchronize 2nd-row collapse 1:1 with VideoLivePagerScreen's 1st-row bar & live capsules!
    val headerRevealFraction = (
        headerRevealFractionOverride
            ?: (1f - ((fullTopClearance - topContentPadding).value / 46f))
        ).coerceIn(0f, 1f)
    val subBarHeight = subBarFullHeight * headerRevealFraction
    val pullState = rememberPullToRefreshState()
    val pullSpaceDp by remember {
        derivedStateOf {
            val fraction = pullState.distanceFraction.coerceIn(0f, 1.3f)
            if (state.isRefreshing) 46.dp else (fraction * 56f).dp
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
    ) {
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                controller.refresh(forceNetwork = true)
            },
            state = pullState,
            indicator = {},
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(headerScrollConnection)
                .then(
                    if (supportsRealBlur) {
                        Modifier.drawWithContent {
                            feedBackdropLayer.record {
                                // Fill opaque bgColor inside the recorded layer so text strokes blur onto a solid
                                // canvas and fully occlude sharp underlying text (instead of alpha≈0 bleed-through!)
                                drawRect(bgColor)
                                this@drawWithContent.drawContent()
                            }
                            drawLayer(feedBackdropLayer)
                        }
                    } else Modifier,
                ),
        ) {
            LazyColumn(
                state = currentListState,
                contentPadding = PaddingValues(
                    top = fullTopClearance + subBarFullHeight,
                    bottom = bottomBarClearance + 24.dp,
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = pullSpaceDp.toPx()
                    },
            ) {
                // Error banner (keeps existing content visible if already loaded)
                if (!state.errorMessage.isNullOrBlank() && state.items.isNotEmpty()) {
                    item(key = "inline_error", contentType = "inline_error") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isDark) Color(0xFF1A141A) else Color(0xFFFFF3F7))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = state.errorMessage.orEmpty(),
                                fontSize = 12.5.sp,
                                color = subInkColor,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "重试",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = brandPink,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { controller.refresh(forceNetwork = true) }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                when {
                    // Guest state on 「只看关注」: clear Bilibili login CTA + Return to ForYou
                    state.mode == SocialPostMode.Following && !state.isBiliLoggedIn -> {
                        item(key = "guest_following", contentType = "empty_state") {
                            SocialEmptyStateCard(
                                title = "登录 B 站查看你关注的 UP 主",
                                subtitle = "「只看关注」仅展示当前 B 站账号真实关注作者的图文、动态与投稿视频，不会混入陌生推荐。B 站账号与 MikuMiku 账号相互独立。",
                                primaryLabel = "扫码登录 B 站",
                                onPrimaryClick = onOpenQrLogin,
                                secondaryLabel = "返回为你推荐",
                                onSecondaryClick = { controller.selectMode(SocialPostMode.ForYou) },
                                inkColor = inkColor,
                                subInkColor = subInkColor,
                                brandPink = brandPink,
                                isDark = isDark,
                            )
                        }
                    }

                    state.isLoading && state.items.isEmpty() -> {
                        items(count = 4, key = { "skeleton_$it" }, contentType = { "skeleton" }) { idx ->
                            SocialPostSkeletonRow(
                                showMedia = idx % 2 == 0,
                                isDark = isDark,
                                dividerColor = dividerColor,
                            )
                        }
                    }

                    state.items.isEmpty() -> {
                        item(key = "empty_state", contentType = "empty_state") {
                            val isFiltered = state.filter != PostContentFilter.ALL
                            SocialEmptyStateCard(
                                title = when {
                                    isFiltered -> "当前「${state.filter.label}」筛选暂无内容"
                                    !state.errorMessage.isNullOrBlank() -> "加载遇到一点问题"
                                    state.mode == SocialPostMode.Following -> "关注的 UP 主近期暂无动态"
                                    else -> "暂时没有更多帖子"
                                },
                                subtitle = state.errorMessage ?: if (isFiltered) {
                                    "你可以清除筛选查看全部内容，或稍后再试"
                                } else {
                                    "下拉刷新或点击下方重试获取最新内容"
                                },
                                primaryLabel = if (isFiltered) "清除筛选" else "重新加载",
                                onPrimaryClick = {
                                    if (isFiltered) controller.selectFilter(PostContentFilter.ALL)
                                    else controller.refresh(forceNetwork = true)
                                },
                                secondaryLabel = if (state.mode != SocialPostMode.ForYou) "返回为你推荐" else null,
                                onSecondaryClick = { controller.selectMode(SocialPostMode.ForYou) },
                                inkColor = inkColor,
                                subInkColor = subInkColor,
                                brandPink = brandPink,
                                isDark = isDark,
                            )
                        }
                    }

                    else -> {
                        items(
                            items = state.items,
                            key = { it.stableId },
                            contentType = { it.contentType },
                        ) { post ->
                            val isExpanded = expandedPostIds[post.stableId] == true
                            val isInlineActive = activePreviewPostId == post.stableId
                            val postResolvedAspect = resolvedVideoAspectByPostId[post.stableId]
                                ?: post.videoBvid.takeIf { it.isNotBlank() }?.let { biliApi.peekCachedVideoAspectRatio(it) }
                            val resolvedIsPortrait = postResolvedAspect?.let { it < 0.92f } ?: post.rawArticle.isVideoPortrait

                            // Read lazily-enriched author meta & settled hot comments (zero per-item LaunchedEffects!)
                            val cachedAuthorMeta = enrichedAuthorMetaByMid[post.author.mid]
                            val effectivePost = remember(post, cachedAuthorMeta) {
                                if (cachedAuthorMeta == null) post
                                else {
                                    val (pendant, official, lvl) = cachedAuthorMeta
                                    val nextAuthor = post.author.copy(
                                        pendantUrl = post.author.pendantUrl.ifBlank { pendant },
                                        officialType = if (post.author.officialType in 0..1) post.author.officialType else official,
                                        level = if (post.author.level > 0) post.author.level else lvl,
                                    )
                                    if (nextAuthor == post.author) post else post.copy(author = nextAuthor)
                                }
                            }
                            val previewHotComments = hotCommentsByPostId[post.stableId].orEmpty()

                            val authorLiveRoom = knownLiveRoomsByUid[effectivePost.author.mid]
                                ?: polledLiveRoomsByUid[effectivePost.author.mid]
                            SocialPostTimelineRow(
                                post = effectivePost,
                                hotComments = previewHotComments,
                                isAuthorLive = authorLiveRoom != null,
                                showFollowedMark = state.mode != SocialPostMode.Following && effectivePost.author.isFollowedVerified,
                                isExpanded = isExpanded,
                                isDark = isDark,
                                inkColor = inkColor,
                                subInkColor = subInkColor,
                                dividerColor = dividerColor,
                                brandPink = brandPink,
                                reducedMotion = reducedMotion,
                                resolvedVideoAspect = postResolvedAspect,
                                onCoverPortraitDetected = { r ->
                                    if (resolvedVideoAspectByPostId[post.stableId] == null) {
                                        resolvedVideoAspectByPostId[post.stableId] = r
                                    }
                                },
                                inlinePreviewPlayer = if (isInlineActive) inlinePreviewPlayer else null,
                                isInlinePreviewActive = isInlineActive,
                                isInlineFirstFrameRendered = isInlineActive && isPreviewFirstFrameRendered,
                                isInlineMuted = isPreviewMuted,
                                onToggleInlineMute = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    isPreviewMuted = !isPreviewMuted
                                },
                                onToggleExpand = {
                                    val next = !isExpanded
                                    expandedPostIds[post.stableId] = next
                                    if (next) controller.recordExpand(post)
                                },
                                onAuthorClick = {
                                    if (post.author.mid > 0L) onOpenAuthorProfile(post.author.mid)
                                },
                                onLiveAvatarClick = {
                                    if (authorLiveRoom != null && onOpenLiveRoom != null) {
                                        inlinePreviewPlayer.pause()
                                        onOpenLiveRoom(authorLiveRoom)
                                    } else if (post.author.mid > 0L) {
                                        onOpenAuthorProfile(post.author.mid)
                                    }
                                },
                                onBodyClick = {
                                    controller.recordInteraction(post, strong = true)
                                    if (post.isVideo && post.videoBvid.isNotBlank() && post.contentType == PostContentType.VIDEO && post.bodyText == post.rawArticle.title) {
                                        inlinePreviewPlayer.pause()
                                        onOpenDynamicVideo(post.rawArticle.copy(isVideoPortrait = resolvedIsPortrait))
                                    } else {
                                        onOpenArticleReader(post.rawArticle, false)
                                    }
                                },
                                onVideoClick = {
                                    controller.recordInteraction(post, strong = true)
                                    inlinePreviewPlayer.pause()
                                    if (post.videoBvid.isNotBlank()) {
                                        onOpenDynamicVideo(post.rawArticle.copy(isVideoPortrait = resolvedIsPortrait))
                                    } else {
                                        onOpenArticleReader(post.rawArticle, false)
                                    }
                                },
                                onImageClick = { idx ->
                                    controller.recordInteraction(post, strong = false)
                                    val urls = post.media.map { it.url }
                                    if (urls.isNotEmpty()) lightboxState = urls to idx
                                },
                                onQuoteClick = {
                                    val q = post.quote
                                    if (q != null && q.origBvid.isNotBlank()) {
                                        onOpenDynamicVideo(
                                            post.rawArticle.copy(
                                                dynamicBvid = q.origBvid,
                                                title = q.title.ifBlank { post.rawArticle.title },
                                                authorName = q.authorName.ifBlank { post.author.name },
                                                authorMid = q.authorMid.takeIf { it > 0L } ?: post.author.mid,
                                                authorAvatar = q.authorAvatar.ifBlank { post.author.avatarUrl },
                                                coverUrl = q.media.firstOrNull()?.url ?: post.rawArticle.coverUrl,
                                            )
                                        )
                                    } else {
                                        onOpenArticleReader(post.rawArticle, false)
                                    }
                                },
                                onQuoteAuthorClick = {
                                    val mid = post.quote?.authorMid ?: 0L
                                    if (mid > 0L) onOpenAuthorProfile(mid)
                                },
                                onQuoteImageClick = { idx ->
                                    val urls = post.quote?.media.orEmpty().map { it.url }
                                    if (urls.isNotEmpty()) lightboxState = urls to idx
                                },
                                onCommentClick = {
                                    controller.recordInteraction(
                                        post,
                                        behavior = com.bilipure.music.core.recommend.RecBehaviorType.OPEN_COMMENTS,
                                        strong = true,
                                    )
                                    onOpenArticleReader(post.rawArticle, true)
                                },
                                onLikeClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    controller.toggleLike(post) { msg ->
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onHotCommentLikeClick = { comment ->
                                    if (!isBiliLoggedIn) {
                                        Toast.makeText(context, "请先登录 B 站账号后再点赞评论", Toast.LENGTH_SHORT).show()
                                        onOpenQrLogin()
                                    } else {
                                        val oid = post.rawArticle.effectiveCommentOid
                                        val replyType = post.rawArticle.effectiveCommentType
                                        if (oid > 0L && comment.rpid > 0L) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val nextLiked = !comment.isLiked
                                            val delta = if (nextLiked) 1L else -1L
                                            val prevList = hotCommentsByPostId[post.stableId].orEmpty()
                                            hotCommentsByPostId[post.stableId] = prevList.map { c ->
                                                if (c.rpid == comment.rpid) {
                                                    c.copy(
                                                        isLiked = nextLiked,
                                                        likeCount = (c.likeCount + delta).coerceAtLeast(0L),
                                                    )
                                                } else c
                                            }
                                            scope.launch {
                                                val result = withContext(Dispatchers.IO) {
                                                    biliApi.toggleCommentLike(
                                                        oid = oid,
                                                        rpid = comment.rpid,
                                                        like = nextLiked,
                                                        replyType = replyType,
                                                    )
                                                }
                                                result.onFailure { err ->
                                                    hotCommentsByPostId[post.stableId] = prevList
                                                    Toast.makeText(
                                                        context,
                                                        err.message ?: "点赞失败",
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            }
                                        }
                                    }
                                },
                                onBookmarkClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    controller.toggleLocalBookmark(post) { msg ->
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onShareClick = {
                                    sharePostLink(context, post)
                                },
                                onMoreClick = {
                                    moreTargetPost = post
                                },
                            )
                            HorizontalDivider(color = dividerColor, thickness = 0.5.dp)
                        }

                        // Infinite scroll footer
                        item(key = "feed_footer", contentType = "footer") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 22.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                when {
                                    state.isLoadingMore -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            SpinningRefreshArrow(
                                                spinning = true,
                                                iconSize = 16.dp,
                                                tint = brandPink,
                                            )
                                            Text("正在加载更多帖子…", fontSize = 12.5.sp, color = subInkColor)
                                        }
                                    }
                                    state.hasMore -> {
                                        Text(
                                            text = "继续下滑加载更多",
                                            fontSize = 12.sp,
                                            color = subInkColor.copy(alpha = 0.72f),
                                            modifier = Modifier
                                                .clickable { controller.loadMore() }
                                                .padding(8.dp),
                                        )
                                    }
                                    else -> {
                                        Text(
                                            text = "已经看完当前时间线 · 下拉刷新发现新内容",
                                            fontSize = 12.sp,
                                            color = subInkColor.copy(alpha = 0.72f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Compact GPU-composited pull-to-refresh spinner directly beneath sub-bar
            if (pullSpaceDp > 1.dp) {
                val reveal = (pullSpaceDp.value / 42f).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = topContentPadding + subBarHeight + 6.dp)
                        .graphicsLayer {
                            alpha = reveal
                            scaleX = 0.75f + 0.25f * reveal
                            scaleY = 0.75f + 0.25f * reveal
                        }
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (isDark) Color(0xFF18181E) else Color.White)
                        .border(0.6.dp, dividerColor, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    SpinningRefreshArrow(
                        spinning = state.isRefreshing || reveal > 0.7f,
                        iconSize = 18.dp,
                        tint = brandPink,
                    )
                }
            }
        }

        // 1) Unified Progressive Frosted Glass Header — single-pass hardware blur (50% less GPU fillrate at 120Hz!)
        //    blurs BOTH text & images smoothly with a multi-stop DstIn gradient feather
        val expandedHeaderHeight = topContentPadding + subBarHeight
        if (headerRevealFraction > 0.02f) {
            val featherExtension = 20.dp * headerRevealFraction
            val totalExpandedBlurHeight = expandedHeaderHeight + featherExtension
            val tintBaseColor = if (isDark) Color(0xFF000000) else Color.White
            val tintTopAlpha = when {
                supportsRealBlur && isDark -> 0.58f
                supportsRealBlur -> 0.74f
                isDark -> 0.88f
                else -> 0.92f
            }
            val tintMidAlpha = when {
                supportsRealBlur && isDark -> 0.44f
                supportsRealBlur -> 0.58f
                isDark -> 0.76f
                else -> 0.82f
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(totalExpandedBlurHeight)
                    .graphicsLayer { alpha = headerRevealFraction },
            ) {
                if (supportsRealBlur) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.Black,
                                        0.72f to Color.Black,
                                        0.85f to Color.Black.copy(alpha = 0.58f),
                                        0.94f to Color.Black.copy(alpha = 0.18f),
                                        1f to Color.Transparent,
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .blur(radius = 16.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                                .drawWithContent { drawLayer(feedBackdropLayer) },
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to tintBaseColor.copy(alpha = tintTopAlpha),
                                0.68f to tintBaseColor.copy(alpha = tintMidAlpha),
                                0.86f to tintBaseColor.copy(alpha = tintMidAlpha * 0.40f),
                                1f to Color.Transparent,
                            ),
                        )
                        .background(subBarFrostedSheen),
                )
            }
        }

        // 2) Top-Edge Progressive Gradient Blur — single-pass when Posts top bars collapse!
        val edgeBlurCollapseFraction = (1f - headerRevealFraction).coerceIn(0f, 1f)
        if (edgeBlurCollapseFraction > 0.02f) {
            val collapsedEdgeBlurHeight = 44.dp
            val tintBaseColor = if (isDark) Color(0xFF000000) else Color.White
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(collapsedEdgeBlurHeight)
                    .graphicsLayer { alpha = edgeBlurCollapseFraction },
            ) {
                if (supportsRealBlur) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.Black,
                                        0.45f to Color.Black,
                                        0.78f to Color.Black.copy(alpha = 0.42f),
                                        1f to Color.Transparent,
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .blur(radius = 14.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                                .drawWithContent { drawLayer(feedBackdropLayer) },
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to tintBaseColor.copy(alpha = if (isDark) 0.52f else 0.64f),
                                0.58f to tintBaseColor.copy(alpha = if (isDark) 0.22f else 0.28f),
                                1f to Color.Transparent,
                            ),
                        ),
                )
            }
        }

        // Second-row sub-navigation bar: 「为你推荐」「游戏」「动漫」「学习」「美食」 + right filter icon
        // Sits transparently over the unified real-blur frosted slab, collapsing 1:1 with the 1st-row bar!
        if (subBarHeight > 0.5.dp) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topContentPadding)
                    .fillMaxWidth()
                    .height(subBarHeight + 1.1.dp)
                    .clipToBounds(),
            ) {
                // Ultra-faint white hairline separating 1st-row channel bar & 2nd-row Posts bar
                HorizontalDivider(
                    color = (if (isDark) Color(0x16FFFFFF) else Color(0x14000000)).copy(
                        alpha = (if (isDark) 0.09f else 0.08f) * headerRevealFraction,
                    ),
                    thickness = 0.5.dp,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(subBarFullHeight)
                        .graphicsLayer {
                            alpha = headerRevealFraction
                            translationY = -(1f - headerRevealFraction) * 12f
                        }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val isForYou = state.mode == SocialPostMode.ForYou

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        SocialSubNavButton(
                            label = "为你推荐",
                            selected = isForYou,
                            inkColor = inkColor,
                            subInkColor = subInkColor,
                            brandPink = brandPink,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (isForYou) {
                                    if (currentListState.firstVisibleItemIndex > 0) {
                                        scope.launch { currentListState.animateScrollToItem(0) }
                                    } else {
                                        controller.refresh(forceNetwork = true)
                                    }
                                } else {
                                    controller.selectMode(SocialPostMode.ForYou)
                                }
                            },
                        )

                        val directTabs = listOf(
                            ArticleTopicTab.GAME to "游戏",
                            ArticleTopicTab.ACG to "动漫",
                            ArticleTopicTab.STUDY to "学习",
                            ArticleTopicTab.FOOD to "美食",
                        )
                        directTabs.forEach { (topicTab, shortLabel) ->
                            val selected = (state.mode as? SocialPostMode.Topic)?.tab == topicTab
                            SocialSubNavButton(
                                label = shortLabel,
                                selected = selected,
                                inkColor = inkColor,
                                subInkColor = subInkColor,
                                brandPink = brandPink,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (selected) {
                                        if (currentListState.firstVisibleItemIndex > 0) {
                                            scope.launch { currentListState.animateScrollToItem(0) }
                                        } else {
                                            controller.refresh(forceNetwork = true)
                                        }
                                    } else {
                                        controller.selectMode(SocialPostMode.Topic(topicTab))
                                    }
                                },
                            )
                        }
                    }

                    // Right-aligned compact content-type filter button
                    val filterActive = state.filter != PostContentFilter.ALL
                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(17.dp))
                            .background(if (filterActive) brandPink.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showFilterSheet = true
                            }
                            .padding(horizontal = if (filterActive) 10.dp else 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (filterActive) {
                            Text(
                                text = state.filter.label.removeSuffix("文章").removeSuffix("内容"),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = brandPink,
                                maxLines = 1,
                            )
                        }
                        Icon(
                            imageVector = if (filterActive) Icons.Rounded.FilterList else Icons.Rounded.Tune,
                            contentDescription = "内容筛选",
                            tint = if (filterActive) brandPink else subInkColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                HorizontalDivider(
                    color = (if (isDark) Color(0x18FFFFFF) else dividerColor).copy(alpha = 0.11f * headerRevealFraction),
                    thickness = 0.5.dp,
                )
            }
        }

        // Non-disruptive floating "有 N 条新内容" pill: auto-dismisses after 3.2s or as soon as user scrolls
        var showPendingPill by remember { mutableStateOf(false) }
        LaunchedEffect(state.pendingTopCount, state.mode) {
            if (state.pendingTopCount > 0 && state.mode == SocialPostMode.ForYou) {
                showPendingPill = true
                delay(3_200L)
                showPendingPill = false
            } else {
                showPendingPill = false
            }
        }
        LaunchedEffect(currentListState.isScrollInProgress) {
            if (currentListState.isScrollInProgress && showPendingPill) {
                showPendingPill = false
            }
        }

        AnimatedVisibility(
            visible = showPendingPill && state.pendingTopCount > 0 && state.mode == SocialPostMode.ForYou,
            enter = fadeIn(tween(180)) + slideInVertically { -it / 2 },
            exit = fadeOut(tween(180)) + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topContentPadding + subBarHeight + 8.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(brandPink.copy(alpha = 0.90f))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showPendingPill = false
                        controller.applyPendingTopUpdates()
                        scope.launch { currentListState.animateScrollToItem(0) }
                    }
                    .padding(horizontal = 12.dp, vertical = 5.5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                Text(
                    text = "有 ${state.pendingTopCount} 条新内容",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }

    // Content-Form Filter Bottom Sheet (mutually exclusive: ALL / TEXT / IMAGE / VIDEO / ARTICLE)
    if (showFilterSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = if (isDark) Color(0xFF141419) else Color.White,
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 6.dp)
                    .padding(bottom = 18.dp),
            ) {
                SheetHeaderRow(
                    title = "筛选当前时间线",
                    inkColor = inkColor,
                    subInkColor = subInkColor,
                    onClose = { showFilterSheet = false },
                )
                Spacer(Modifier.height(4.dp))
                PostContentFilter.entries.forEach { option ->
                    val selected = option == state.filter
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clickable {
                                showFilterSheet = false
                                controller.selectFilter(option)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = option.label,
                            fontSize = 15.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) brandPink else inkColor,
                        )
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = brandPink, modifier = Modifier.size(19.dp))
                        }
                    }
                    HorizontalDivider(color = dividerColor, thickness = 0.5.dp)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "筛选作用于当前视图；若结果较少会自动继续加载匹配候选。",
                    fontSize = 12.5.sp,
                    color = subInkColor,
                )
            }
        }
    }

    // Per-Post More & Recommendation Provenance Bottom Sheet
    moreTargetPost?.let { target ->
        var showKeywordInput by remember(target.stableId) { mutableStateOf(false) }
        var keywordDraft by remember(target.stableId) { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { moreTargetPost = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = if (isDark) Color(0xFF141419) else Color.White,
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 6.dp)
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                SheetHeaderRow(
                    title = "关于这条帖子",
                    inkColor = inkColor,
                    subInkColor = subInkColor,
                    onClose = { moreTargetPost = null },
                )
                // Real provenance info (never cluttering the card itself)
                val sourcesText = target.sources.joinToString(" · ") { it.label }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isDark) Color(0xFF1C1C23) else Color(0xFFF5F6FA))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "命中来源：$sourcesText · ${target.contentType.label}",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = inkColor,
                    )
                    Text(
                        text = "为什么推荐：${target.recommendationReason}",
                        fontSize = 12.sp,
                        color = subInkColor,
                    )
                    if (com.bilipure.music.BuildConfig.DEBUG) {
                        val diag = controller.diagnosticsFor(target.stableId)
                        if (diag != null) {
                            Text(
                                text = "[调试] ${diag.formatSummary()}",
                                fontSize = 11.sp,
                                color = subInkColor.copy(alpha = 0.85f),
                            )
                        }
                        if (state.sourceStatusHint.isNotBlank()) {
                            Text(
                                text = "[调试] ${state.sourceStatusHint}",
                                fontSize = 11.sp,
                                color = subInkColor.copy(alpha = 0.85f),
                            )
                        }
                    }
                }

                MoreSheetActionRow(
                    icon = Icons.Rounded.VisibilityOff,
                    label = "不感兴趣（隐藏此条）",
                    inkColor = inkColor,
                    onClick = {
                        controller.applyFeedback(target, hideCard = true)
                        moreTargetPost = null
                        Toast.makeText(context, "已隐藏并减少类似推荐", Toast.LENGTH_SHORT).show()
                    },
                )
                if (target.topicLabel.isNotBlank()) {
                    MoreSheetActionRow(
                        icon = Icons.Rounded.FilterList,
                        label = "减少「${target.topicLabel}」此类内容",
                        inkColor = inkColor,
                        onClick = {
                            controller.applyFeedback(target, hideCard = true, dislikeTopic = true)
                            moreTargetPost = null
                            Toast.makeText(context, "将减少「${target.topicLabel}」相关推荐", Toast.LENGTH_SHORT).show()
                        },
                    )
                }
                MoreSheetActionRow(
                    icon = Icons.Rounded.PersonOff,
                    label = "不推荐作者「${target.author.name}」",
                    inkColor = inkColor,
                    onClick = {
                        controller.applyFeedback(target, hideCard = true, dislikeAuthor = true)
                        moreTargetPost = null
                        Toast.makeText(context, "已屏蔽该作者的推荐", Toast.LENGTH_SHORT).show()
                    },
                )
                MoreSheetActionRow(
                    icon = Icons.Rounded.Tune,
                    label = "屏蔽关键词",
                    inkColor = inkColor,
                    onClick = { showKeywordInput = !showKeywordInput },
                )
                if (showKeywordInput) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isDark) Color(0xFF1E1E26) else Color(0xFFF3F4F8))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicTextField(
                            value = keywordDraft,
                            onValueChange = { keywordDraft = it },
                            singleLine = true,
                            textStyle = TextStyle(color = inkColor, fontSize = 14.sp),
                            cursorBrush = SolidColor(brandPink),
                            modifier = Modifier.weight(1f),
                            decorationBox = { inner ->
                                if (keywordDraft.isBlank()) {
                                    Text("输入不想看到的关键词…", color = subInkColor, fontSize = 14.sp)
                                }
                                inner()
                            },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "确定",
                            color = brandPink,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickable {
                                    val kw = keywordDraft.trim()
                                    if (kw.isNotBlank()) {
                                        controller.applyFeedback(target, hideCard = false, mutedKeyword = kw)
                                        moreTargetPost = null
                                        Toast.makeText(context, "已屏蔽关键词「$kw」", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                HorizontalDivider(color = dividerColor, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 4.dp))
                MoreSheetActionRow(
                    icon = Icons.Rounded.ContentCopy,
                    label = "复制链接",
                    inkColor = inkColor,
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("post_link", target.shareUrl))
                        moreTargetPost = null
                        Toast.makeText(context, "已复制原帖链接", Toast.LENGTH_SHORT).show()
                    },
                )
                MoreSheetActionRow(
                    icon = Icons.Rounded.OpenInNew,
                    label = "在原平台打开",
                    inkColor = inkColor,
                    onClick = {
                        moreTargetPost = null
                        openExternalUrlInCustomTab(context, target.shareUrl)
                    },
                )
            }
        }
    }

    // Full-Screen Multi-Image Lightbox
    lightboxState?.let { (urls, index) ->
        SocialImageLightboxDialog(
            imageUrls = urls,
            initialIndex = index,
            onShareUrl = { imgUrl ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, imgUrl)
                }
                runCatching { context.startActivity(Intent.createChooser(intent, "分享图片链接")) }
            },
            onDismiss = { lightboxState = null },
        )
    }
}

/**
 * Single X-style flat timeline item:
 * Left 44dp avatar column + 11dp gap + tightly-aligned right content column (header / body / media / quote / actions).
 */
@Composable
private fun SocialPostTimelineRow(
    post: PostFeedItem,
    hotComments: List<BiliComment> = emptyList(),
    isAuthorLive: Boolean = false,
    showFollowedMark: Boolean,
    isExpanded: Boolean,
    isDark: Boolean,
    inkColor: Color,
    subInkColor: Color,
    dividerColor: Color,
    brandPink: Color,
    reducedMotion: Boolean,
    resolvedVideoAspect: Float? = null,
    onCoverPortraitDetected: ((Float) -> Unit)? = null,
    inlinePreviewPlayer: ExoPlayer? = null,
    isInlinePreviewActive: Boolean = false,
    isInlineFirstFrameRendered: Boolean = false,
    isInlineMuted: Boolean = true,
    onToggleInlineMute: () -> Unit = {},
    onToggleExpand: () -> Unit,
    onAuthorClick: () -> Unit,
    onLiveAvatarClick: () -> Unit = onAuthorClick,
    onBodyClick: () -> Unit,
    onVideoClick: () -> Unit,
    onImageClick: (Int) -> Unit,
    onQuoteClick: () -> Unit,
    onQuoteAuthorClick: () -> Unit,
    onQuoteImageClick: (Int) -> Unit,
    onCommentClick: () -> Unit,
    onLikeClick: () -> Unit,
    onHotCommentLikeClick: (BiliComment) -> Unit = {},
    onBookmarkClick: () -> Unit,
    onShareClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val relTime = remember(post.publishTimeSec) { formatRelativeFeedTime(post.publishTimeSec) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onBodyClick)
            .padding(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 5.dp),
    ) {
        // Plain zero-comment forward indicator above row
        if (post.isPlainForwardWithoutComment) {
            Row(
                modifier = Modifier.padding(start = 32.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Repeat,
                    contentDescription = null,
                    tint = subInkColor,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "${post.author.name} 转发了",
                    fontSize = 12.5.sp,
                    color = subInkColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        val threadLineColor = if (isDark) Color(0xFF2F3336) else Color(0xFFD6DBE4)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    if (hotComments.isNotEmpty()) {
                        val lineX = 22.dp.toPx()
                        val startY = 50.dp.toPx()
                        if (size.height > startY) {
                            drawLine(
                                color = threadLineColor,
                                start = Offset(lineX, startY),
                                end = Offset(lineX, size.height),
                                strokeWidth = 1.6.dp.toPx(),
                            )
                        }
                    }
                },
            verticalAlignment = Alignment.Top,
        ) {
            // Left column: X-proportioned 44dp avatar (LIVE red ring + "直播" pill when live; otherwise pendant + lightning)
            SocialAuthorAvatar(
                author = post.author,
                size = 44.dp,
                isDark = isDark,
                isLive = isAuthorLive,
                onClick = if (isAuthorLive) onLiveAvatarClick else onAuthorClick,
            )

            Spacer(Modifier.width(11.dp))

            // Right column: strictly aligned X-density header + body + media + quote + action bar
            Column(
                modifier = Modifier.weight(1f),
            ) {
                // Tight single-line X author header (no excess 34dp vertical push!)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(21.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = post.author.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = inkColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clickable(enabled = post.author.mid > 0L, onClick = onAuthorClick),
                    )
                    if (post.author.officialType in 0..1) {
                        Spacer(Modifier.width(3.5.dp))
                        BiliLightningVerifyIcon(
                            officialType = post.author.officialType,
                            size = 14.dp,
                        )
                    }
                    if (relTime.isNotBlank()) {
                        Text(
                            text = " · $relTime",
                            fontSize = 13.sp,
                            color = subInkColor,
                            maxLines = 1,
                        )
                    }
                    if (showFollowedMark) {
                        Text(
                            text = " · 已关注",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = brandPink,
                            maxLines = 1,
                        )
                    } else if (post.contentType == PostContentType.ARTICLE) {
                        Text(
                            text = " · 专栏",
                            fontSize = 12.sp,
                            color = subInkColor,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(22.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onMoreClick),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = "更多选项",
                            tint = subInkColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Content body by actual PostContentType (no unconditional animateContentSize overhead on 120Hz scroll!)
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (post.contentType == PostContentType.ARTICLE) {
                        val isPureTextArticle = post.media.isEmpty()
                        if (post.title.isNotBlank()) {
                            Text(
                                text = post.title,
                                fontSize = 15.5.sp,
                                lineHeight = 21.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = inkColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        if (post.summaryText.isNotBlank()) {
                            var articleOverflow by remember(post.stableId, post.summaryText) { mutableStateOf(false) }
                            val articleMaxLines = when {
                                isExpanded -> Int.MAX_VALUE
                                isPureTextArticle -> 6
                                else -> 2
                            }
                            Text(
                                text = post.summaryText,
                                fontSize = if (isPureTextArticle) 14.5.sp else 13.5.sp,
                                lineHeight = if (isPureTextArticle) 21.sp else 19.5.sp,
                                color = if (isPureTextArticle) inkColor.copy(alpha = 0.88f) else subInkColor,
                                maxLines = articleMaxLines,
                                overflow = TextOverflow.Ellipsis,
                                onTextLayout = { layout ->
                                    if (!isExpanded && layout.hasVisualOverflow) articleOverflow = true
                                },
                                modifier = Modifier.padding(top = if (isPureTextArticle) 3.dp else 2.dp),
                            )
                            if (isPureTextArticle && (articleOverflow || isExpanded)) {
                                Text(
                                    text = if (isExpanded) "收起" else "显示更多",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = brandPink,
                                    modifier = Modifier
                                        .clickable(onClick = onToggleExpand)
                                        .padding(top = 3.dp, bottom = 1.dp, end = 12.dp),
                                )
                            }
                        }
                    } else {
                        // Video / Text / Image / Gallery / GIF / Quote
                        val isPureTextPost = post.media.isEmpty() && post.quote == null
                        if (post.title.isNotBlank()) {
                            Text(
                                text = post.title,
                                fontSize = 15.sp,
                                lineHeight = 20.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = inkColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        if (post.bodyText.isNotBlank()) {
                            var hasOverflow by remember(post.stableId, post.bodyText) { mutableStateOf(false) }
                            val defaultMaxLines = if (isPureTextPost) 7 else 5
                            val needsToggle = hasOverflow || isExpanded || post.bodyText.length > 130 || post.bodyText.count { it == '\n' } >= defaultMaxLines
                            Text(
                                text = post.bodyText,
                                fontSize = 15.sp,
                                lineHeight = 21.5.sp,
                                color = inkColor,
                                maxLines = if (isExpanded) Int.MAX_VALUE else defaultMaxLines,
                                overflow = TextOverflow.Ellipsis,
                                onTextLayout = { layout ->
                                    if (!isExpanded && layout.hasVisualOverflow) hasOverflow = true
                                },
                                modifier = Modifier.padding(top = if (post.title.isNotBlank()) 2.dp else 2.dp),
                            )
                            if (needsToggle && (hasOverflow || isExpanded)) {
                                Text(
                                    text = if (isExpanded) "收起" else "显示更多",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = brandPink,
                                    modifier = Modifier
                                        .clickable(onClick = onToggleExpand)
                                        .padding(top = 3.dp, bottom = 1.dp, end = 12.dp),
                                )
                            }
                        }
                    }
                }

                // Media block (aligned strictly with text left edge)
                if (post.media.isNotEmpty()) {
                    Spacer(Modifier.height(7.dp))
                    SocialPostMediaGrid(
                        media = post.media,
                        isArticleCover = post.contentType == PostContentType.ARTICLE,
                        isDark = isDark,
                        resolvedVideoAspect = resolvedVideoAspect,
                        onCoverPortraitDetected = onCoverPortraitDetected,
                        inlinePreviewPlayer = inlinePreviewPlayer,
                        isInlinePreviewActive = isInlinePreviewActive,
                        isInlineFirstFrameRendered = isInlineFirstFrameRendered,
                        isInlineMuted = isInlineMuted,
                        onToggleInlineMute = onToggleInlineMute,
                        onImageClick = onImageClick,
                        onVideoClick = onVideoClick,
                    )
                }

                // Structured Quote / Forward embedded card
                if (post.quote != null) {
                    Spacer(Modifier.height(7.dp))
                    SocialQuoteCard(
                        quote = post.quote,
                        isDark = isDark,
                        inkColor = inkColor,
                        subInkColor = subInkColor,
                        lineColor = dividerColor,
                        onOpenOriginal = onQuoteClick,
                        onOpenOriginalAuthor = onQuoteAuthorClick,
                        onOpenQuoteImage = onQuoteImageClick,
                    )
                }

                // Slim X-style horizontal action bar (Comment / Like / Local Bookmark / Share)
                SocialPostActionBar(
                    replyCount = post.replyCount,
                    likeCount = post.likeCount,
                    isLiked = post.isLiked,
                    isLocalBookmarked = post.isLocalBookmarked,
                    subInkColor = subInkColor,
                    brandPink = brandPink,
                    reducedMotion = reducedMotion,
                    onCommentClick = onCommentClick,
                    onLikeClick = onLikeClick,
                    onBookmarkClick = onBookmarkClick,
                    onShareClick = onShareClick,
                )
            }
        }

        // X-style Threaded Hot Comments Preview (2-3 top hot replies directly beneath post)
        if (hotComments.isNotEmpty()) {
            val context = LocalContext.current
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
            ) {
                hotComments.forEachIndexed { idx, comment ->
                    val isLast = idx == hotComments.lastIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onCommentClick)
                            .drawBehind {
                                val lineX = 22.dp.toPx()
                                val topEnd = 6.dp.toPx()
                                drawLine(
                                    color = threadLineColor,
                                    start = Offset(lineX, 0f),
                                    end = Offset(lineX, topEnd),
                                    strokeWidth = 1.6.dp.toPx(),
                                )
                                if (!isLast) {
                                    val bottomStart = 38.dp.toPx()
                                    if (size.height > bottomStart) {
                                        drawLine(
                                            color = threadLineColor,
                                            start = Offset(lineX, bottomStart),
                                            end = Offset(lineX, size.height),
                                            strokeWidth = 1.6.dp.toPx(),
                                        )
                                    }
                                }
                            }
                            .padding(top = 6.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        // Left 44dp thread rail aligned strictly with parent 44dp avatar center
                        Box(
                            modifier = Modifier.width(44.dp),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            val avatarThumb = remember(comment.userAvatar) {
                                SocialPostClassifier.toBiliAvatarUrl(comment.userAvatar, sizePx = 64)
                            }
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(if (isDark) Color(0xFF1F2026) else Color(0xFFECEEF3)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (avatarThumb.isNotBlank()) {
                                    AsyncImage(
                                        model = remember(context, avatarThumb) {
                                            ImageRequest.Builder(context)
                                                .data(avatarThumb)
                                                .size(Size(64, 64))
                                                .scale(Scale.FILL)
                                                .precision(Precision.INEXACT)
                                                .memoryCacheKey(avatarThumb)
                                                .placeholderMemoryCacheKey(avatarThumb)
                                                .diskCacheKey(avatarThumb)
                                                .memoryCachePolicy(CachePolicy.ENABLED)
                                                .diskCachePolicy(CachePolicy.ENABLED)
                                                .crossfade(false)
                                                .build()
                                        },
                                        contentDescription = comment.userName,
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Text(
                                        text = comment.userName.take(1).ifBlank { "B" },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = subInkColor,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.width(11.dp))

                        // Right hot comment body + compact X-style micro-metrics
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(bottom = if (isLast) 2.dp else 8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = comment.userName,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = inkColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (comment.userLevel > 0) {
                                    BiliLevelBadge(level = comment.userLevel)
                                }
                                if (comment.isUpAuthor) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(brandPink.copy(alpha = 0.22f))
                                            .padding(horizontal = 4.dp, vertical = 1.dp),
                                    ) {
                                        Text(
                                            text = "UP",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = brandPink,
                                        )
                                    }
                                }
                                if (comment.timeDesc.isNotBlank()) {
                                    Text(
                                        text = "· ${comment.timeDesc}",
                                        fontSize = 11.5.sp,
                                        color = subInkColor,
                                        maxLines = 1,
                                    )
                                }
                            }

                            Text(
                                text = comment.message.trim(),
                                fontSize = 13.5.sp,
                                lineHeight = 19.sp,
                                color = inkColor.copy(alpha = 0.90f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp),
                            )

                            Row(
                                modifier = Modifier.padding(top = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                if (comment.replyCount > 0) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ChatBubbleOutline,
                                            contentDescription = null,
                                            tint = subInkColor,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = formatCompactProfileCount(comment.replyCount.toLong()),
                                            fontSize = 11.5.sp,
                                            color = subInkColor,
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable(
                                            interactionSource = remember(comment.rpid) {
                                                androidx.compose.foundation.interaction.MutableInteractionSource()
                                            },
                                            indication = null,
                                        ) {
                                            onHotCommentLikeClick(comment)
                                        }
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = if (comment.isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                        contentDescription = if (comment.isLiked) "取消点赞" else "点赞评论",
                                        tint = if (comment.isLiked) brandPink else subInkColor,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    if (comment.likeCount > 0L) {
                                        Text(
                                            text = formatCompactProfileCount(comment.likeCount),
                                            fontSize = 11.5.sp,
                                            fontWeight = if (comment.isLiked) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (comment.isLiked) brandPink else subInkColor,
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

@Composable
private fun SocialPostActionBar(
    replyCount: Long?,
    likeCount: Long?,
    isLiked: Boolean,
    isLocalBookmarked: Boolean,
    subInkColor: Color,
    brandPink: Color,
    reducedMotion: Boolean,
    onCommentClick: () -> Unit,
    onLikeClick: () -> Unit,
    onBookmarkClick: () -> Unit,
    onShareClick: () -> Unit,
) {
    val likeScale = remember { Animatable(1f) }
    LaunchedEffect(isLiked) {
        if (isLiked && !reducedMotion) {
            likeScale.snapTo(0.82f)
            likeScale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium))
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 3.dp)
            .height(34.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Comment
        Row(
            modifier = Modifier
                .height(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onCommentClick)
                .padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.ChatBubbleOutline,
                contentDescription = "评论",
                tint = subInkColor,
                modifier = Modifier.size(17.dp),
            )
            if (replyCount != null && replyCount > 0L) {
                Text(
                    text = Formatters.formatPlayCount(replyCount),
                    fontSize = 12.sp,
                    color = subInkColor,
                    maxLines = 1,
                )
            }
        }

        // Like
        Row(
            modifier = Modifier
                .height(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onLikeClick)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = "点赞",
                tint = if (isLiked) brandPink else subInkColor,
                modifier = Modifier
                    .size(17.5.dp)
                    .scale(likeScale.value),
            )
            if (likeCount != null && likeCount > 0L) {
                Text(
                    text = Formatters.formatPlayCount(likeCount),
                    fontSize = 12.sp,
                    color = if (isLiked) brandPink else subInkColor,
                    maxLines = 1,
                )
            }
        }

        // Local Bookmark (explicitly local, never faking Bilibili cloud favorite)
        Row(
            modifier = Modifier
                .height(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onBookmarkClick)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (isLocalBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                contentDescription = "收藏到本机",
                tint = if (isLocalBookmarked) brandPink else subInkColor,
                modifier = Modifier.size(17.5.dp),
            )
        }

        // Share
        Box(
            modifier = Modifier
                .height(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onShareClick)
                .padding(start = 10.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Icon(
                imageVector = Icons.Rounded.Share,
                contentDescription = "分享",
                tint = subInkColor,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
private fun SocialSubNavButton(
    label: String,
    selected: Boolean,
    showDropdownArrow: Boolean = false,
    inkColor: Color,
    subInkColor: Color,
    brandPink: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .pressableScale(0.95f)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(5.5.dp)
                    .clip(CircleShape)
                    .background(brandPink),
            )
        }
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) inkColor else subInkColor,
            maxLines = 1,
        )
        if (showDropdownArrow) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = if (selected) inkColor else subInkColor,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun SheetHeaderRow(
    title: String,
    inkColor: Color,
    subInkColor: Color,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            fontSize = 16.5.sp,
            fontWeight = FontWeight.Bold,
            color = inkColor,
        )
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = subInkColor, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun MoreSheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    inkColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = inkColor.copy(alpha = 0.78f), modifier = Modifier.size(19.dp))
        Text(label, fontSize = 14.5.sp, color = inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SocialEmptyStateCard(
    title: String,
    subtitle: String,
    primaryLabel: String,
    onPrimaryClick: () -> Unit,
    secondaryLabel: String? = null,
    onSecondaryClick: () -> Unit = {},
    inkColor: Color,
    subInkColor: Color,
    brandPink: Color,
    isDark: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = inkColor,
        )
        Text(
            text = subtitle,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = subInkColor,
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(brandPink)
                    .clickable(onClick = onPrimaryClick)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Text(primaryLabel, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            }
            if (!secondaryLabel.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (isDark) Color(0xFF1D1D24) else Color(0xFFF2F3F7))
                        .clickable(onClick = onSecondaryClick)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(secondaryLabel, color = inkColor, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

/**
 * Lightweight zero-animation X-proportioned skeleton placeholder shown briefly on cold empty load
 * (exact 44dp avatar + 11dp gap + text & media silhouette prevents blank white/black flash).
 */
@Composable
private fun SocialPostSkeletonRow(
    showMedia: Boolean,
    isDark: Boolean,
    dividerColor: Color,
) {
    val blockColor = if (isDark) Color(0xFF17191D) else Color(0xFFEFF1F5)
    val subBlockColor = if (isDark) Color(0xFF121418) else Color(0xFFF5F6F9)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 14.dp, top = 11.dp, bottom = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(blockColor),
            )
            Spacer(Modifier.width(11.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(96.dp)
                            .height(13.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(blockColor),
                    )
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .height(11.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(subBlockColor),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(13.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(blockColor),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.68f)
                        .height(13.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(subBlockColor),
                )
                if (showMedia) {
                    Box(
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .fillMaxWidth()
                            .height(172.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(blockColor),
                    )
                }
            }
        }
        HorizontalDivider(color = dividerColor, thickness = 0.5.dp)
    }
}

private fun sharePostLink(context: Context, post: PostFeedItem) {
    val label = post.title.ifBlank { post.bodyText.take(40) }.ifBlank { "${post.author.name}的帖子" }
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, label)
        putExtra(Intent.EXTRA_TEXT, "$label ${post.shareUrl}")
    }
    runCatching {
        context.startActivity(Intent.createChooser(shareIntent, "分享帖子"))
    }
}
