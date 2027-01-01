package com.bilipure.music.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.view.TextureView
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import coil.compose.AsyncImage
import com.bilipure.music.core.ai.BiliAiMusicService
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LiveRepository
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.live.LiveStreamProtocol
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.network.BiliHttpClient
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.core.video.acfun.AcFunVideoService
import com.bilipure.music.domain.model.BiliComment
import com.bilipure.music.domain.model.BiliDanmakuItem
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.CommentSortMode
import com.bilipure.music.domain.model.DanmakuConfig
import com.bilipure.music.domain.model.LittleTvTab
import com.bilipure.music.domain.model.Track
import com.bilipure.music.ui.components.BiliDanmakuOverlay
import com.bilipure.music.ui.components.VideoCommentsSheet
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private sealed class VerticalFeedEntry {
    abstract val stableKey: String
    data class Video(val item: BiliVideoItem) : VerticalFeedEntry() {
        override val stableKey: String get() = "v_${item.bvid}"
    }
    data class Live(val room: LiveRoom) : VerticalFeedEntry() {
        override val stableKey: String get() = "l_${room.platform.name}_${room.roomId}"
    }
}

/**
 * Bilibili Official Story-Mode Vertical Short-Video Feed (`app.bilibili.com/x/v2/feed/index/story`)
 * interleaved with 1 live room recommendation (B站 / 虎牙 / 斗鱼) after every 10 short videos:
 * - Fullscreen pure-black VerticalPager powered directly by Bilibili's vertical short-video recommendation feed
 * - Automatically filters out ad cards (`vertical_ad_live`) and loads endless Story-Mode batches
 * - Single shared Media3 ExoPlayer seamlessly switching on settledPage
 * - Right vertical action rail (Like / Comment / Coin / Star / Share), bottom-left author & title,
 *   thin progress scrubber, and one-tap jump to full detail player.
 */
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerticalVideoFeedScreen(
    biliHttp: BiliHttpClient,
    biliApi: BiliApiService,
    aiMusicService: BiliAiMusicService,
    liveRepositories: Map<LivePlatform, LiveRepository> = emptyMap(),
    anchorVideo: BiliVideoItem? = null,
    initialVideos: List<BiliVideoItem> = emptyList(),
    onOpenVideoDetail: (BiliVideoItem) -> Unit,
    onOpenFullscreenVideo: (BiliVideoItem) -> Unit = onOpenVideoDetail,
    onOpenAuthorProfile: (Long) -> Unit = {},
    onOpenLiveRoom: (LiveRoom) -> Unit = {},
    onOpenVideoSearch: () -> Unit,
    onPlayAudioOnly: (Track) -> Unit,
    onPauseBackgroundMusic: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val palette = LocalBiliPurePalette.current
    val biliPink = Color(0xFFE84A85)
    val purpleActive = Color(0xFFFF5C93)
    val acFunVideoService = remember { AcFunVideoService() }

    val feedEntries = remember(anchorVideo?.bvid) {
        mutableStateListOf<VerticalFeedEntry>().apply {
            if (anchorVideo != null) add(VerticalFeedEntry.Video(anchorVideo))
        }
    }
    val livePool = remember { mutableStateListOf<LiveRoom>() }
    var livePoolCursor by remember { mutableIntStateOf(0) }
    var videosSinceLastLive by remember { mutableIntStateOf(0) }
    var livePageFetched by remember { mutableIntStateOf(0) }
    var isLoadingFeed by remember(anchorVideo?.bvid) { mutableStateOf(anchorVideo == null) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var storyDisplayId by remember { mutableIntStateOf(1) }

    // Per-video interaction states
    val likedMap = remember { mutableStateMapOf<String, Boolean>() }
    val coinedMap = remember { mutableStateMapOf<String, Boolean>() }
    val starredMap = remember { mutableStateMapOf<String, Boolean>() }
    val followedMap = remember { mutableStateMapOf<Long, Boolean>() }

    // Active playback state
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var streamError by remember { mutableStateOf<String?>(null) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var videoRatio by remember { mutableFloatStateOf(16f / 9f) }
    var isScrubbingProgress by remember { mutableStateOf(false) }
    var scrubPreviewMs by remember { mutableLongStateOf(0L) }
    var danmakuEnabled by remember { mutableStateOf(true) }
    var activeDanmakuList by remember { mutableStateOf<List<BiliDanmakuItem>>(emptyList()) }
    var activeResolvedCid by remember { mutableLongStateOf(0L) }
    var showDanmakuInputDialog by remember { mutableStateOf(false) }
    var danmakuInputText by remember { mutableStateOf("") }
    var isCleanPreviewMode by remember { mutableStateOf(false) }

    // Comment sheet, Bilibili-style in-place Detail sheet & More menu
    var commentTarget by remember { mutableStateOf<BiliVideoItem?>(null) }
    var detailTarget by remember { mutableStateOf<BiliVideoItem?>(null) }
    var detailTabIndex by remember { mutableIntStateOf(0) } // 0 = 简介, 1 = 评论
    var detailRelatedVideos by remember { mutableStateOf<List<BiliVideoItem>>(emptyList()) }
    var isLoadingDetailRelated by remember { mutableStateOf(false) }
    var comments by remember { mutableStateOf<List<BiliComment>>(emptyList()) }
    var isLoadingComments by remember { mutableStateOf(false) }
    var moreTarget by remember { mutableStateOf<BiliVideoItem?>(null) }

    suspend fun ensureLivePoolHasItems() {
        val activeProfile = com.bilipure.music.core.recommendation.RecommendationProfileStore.activeProfile.value
        if (liveRepositories.isEmpty() || activeProfile.verticalLiveRatioPercent <= 0) return
        if (livePoolCursor < livePool.size) return
        val nextPage = livePageFetched + 1
        livePageFetched = nextPage
        val targetPlatforms = liveRepositories.keys.filter { activeProfile.isLivePlatformEnabled(it) }
        if (targetPlatforms.isEmpty()) return
        val perPlatform = kotlinx.coroutines.supervisorScope {
            targetPlatforms.map { plat ->
                async {
                    kotlinx.coroutines.withTimeoutOrNull(4_000L) {
                        runCatching {
                            liveRepositories[plat]?.getRecommendedRooms(page = nextPage)?.rooms.orEmpty()
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                }
            }.awaitAll()
        }
        val dedup = aiMusicService.unifiedRecommendationEngine.dedupManager
        val existingRoomKeys = livePool.mapTo(HashSet()) { "${it.platform.name}_${it.roomId}" }
        val maxLen = perPlatform.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (list in perPlatform) {
                val room = list.getOrNull(i) ?: continue
                if (dedup.isLiveRoomBlocked(room).first) continue
                if (existingRoomKeys.add("${room.platform.name}_${room.roomId}")) {
                    livePool.add(room)
                }
            }
        }
    }

    fun appendVideosWithDynamicLiveRatio(batch: List<BiliVideoItem>) {
        val activeProfile = com.bilipure.music.core.recommendation.RecommendationProfileStore.activeProfile.value
        val livePct = activeProfile.verticalLiveRatioPercent.coerceIn(0, 100)
        val videosPerLive = if (livePct in 1..99) {
            ((100 - livePct).toFloat() / livePct.toFloat()).toInt().coerceIn(1, 30)
        } else 0
        val dedup = aiMusicService.unifiedRecommendationEngine.dedupManager

        for (videoItem in batch) {
            feedEntries.add(VerticalFeedEntry.Video(videoItem))
            dedup.markVideoDispatched(videoItem)
            if (livePct > 0 && videosPerLive > 0) {
                videosSinceLastLive += 1
                if (videosSinceLastLive >= videosPerLive && livePoolCursor < livePool.size) {
                    val room = livePool[livePoolCursor++]
                    if (!dedup.isLiveRoomBlocked(room).first) {
                        feedEntries.add(VerticalFeedEntry.Live(room))
                        dedup.markLiveRoomDispatched(room)
                    }
                    videosSinceLastLive = 0
                }
            }
        }
    }

    fun loadMoreStoryBatch(isInitial: Boolean = false) {
        if (isLoadingMore) return
        if (isInitial) isLoadingFeed = true else isLoadingMore = true
        scope.launch {
            // P0 Fix: NEVER block first screen with `liveJob.join()` or serial 3-batch fetches!
            // Kick off live pool refill completely asynchronously in background.
            launch { ensureLivePoolHasItems() }

            val activeProfile = com.bilipure.music.core.recommendation.RecommendationProfileStore.activeProfile.value
            val dedup = aiMusicService.unifiedRecommendationEngine.dedupManager
            val excKws = activeProfile.excludeKeywords.map { it.lowercase() }.toSet()
            val existingIds = feedEntries.mapNotNull { (it as? VerticalFeedEntry.Video)?.item?.bvid }.toMutableSet()

            // Progressive first batch: fetch & render immediately!
            val firstBatch = runCatching {
                val curDisplayId = storyDisplayId++
                val lastAid = feedEntries.lastOrNull { it is VerticalFeedEntry.Video }
                    ?.let { (it as VerticalFeedEntry.Video).item.aid } ?: 0L
                biliApi.getVerticalStoryFeed(displayId = curDisplayId, aid = lastAid)
            }.getOrDefault(emptyList())
                .filter { existingIds.add(it.bvid) && !dedup.isVideoBlocked(it, extraExcludeKeywords = excKws).first }

            if (firstBatch.isNotEmpty()) {
                appendVideosWithDynamicLiveRatio(firstBatch)
                isLoadingFeed = false
            } else if (isInitial && feedEntries.isEmpty()) {
                val fallback = initialVideos
                    .filterNot { it.isYouTube || it.isAcFun }
                    .filter { existingIds.add(it.bvid) && !dedup.isVideoBlocked(it, extraExcludeKeywords = excKws).first }
                if (fallback.isNotEmpty()) {
                    appendVideosWithDynamicLiveRatio(fallback)
                    isLoadingFeed = false
                }
            }

            // Fetch 1-2 more batches asynchronously after first screen is already visible!
            val extraBatches = if (isInitial) 2 else 1
            repeat(extraBatches) {
                val curDisplayId = storyDisplayId++
                val lastAid = feedEntries.lastOrNull { it is VerticalFeedEntry.Video }
                    ?.let { (it as VerticalFeedEntry.Video).item.aid } ?: 0L
                val nextBatch = runCatching {
                    biliApi.getVerticalStoryFeed(displayId = curDisplayId, aid = lastAid)
                }.getOrDefault(emptyList())
                    .filter { existingIds.add(it.bvid) && !dedup.isVideoBlocked(it, extraExcludeKeywords = excKws).first }
                if (nextBatch.isNotEmpty()) {
                    appendVideosWithDynamicLiveRatio(nextBatch)
                }
            }

            isLoadingFeed = false
            isLoadingMore = false
        }
    }

    LaunchedEffect(anchorVideo?.bvid) {
        onPauseBackgroundMusic()
        if (feedEntries.size <= 1) {
            loadMoreStoryBatch(isInitial = feedEntries.isEmpty())
        }
    }

    val pagerState = rememberPagerState(pageCount = { feedEntries.size.coerceAtLeast(1) })

    // One-active + one-standby pre-buffered ExoPlayer pair for instant 0ms vertical swipe (zero cover flash!)
    val biliDataSourceFactory = remember(biliHttp) { OkHttpDataSource.Factory(biliHttp.mediaClient) }
    fun buildStoryPlayer(muted: Boolean): ExoPlayer {
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(6_000, 24_000, 350, 800)
            .setBackBuffer(2_000, false)
            .build()
        return ExoPlayer.Builder(context, DefaultRenderersFactory(context).setEnableDecoderFallback(true))
            .setLoadControl(loadControl)
            .setAudioAttributes(attrs, !muted)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                volume = if (muted) 0f else 1f
            }
    }
    var exoPlayer by remember(context) { mutableStateOf(buildStoryPlayer(muted = false)) }
    var standbyPlayer by remember(context) { mutableStateOf(buildStoryPlayer(muted = true)) }
    var standbyBvid by remember { mutableStateOf("") }
    var standbyCid by remember { mutableLongStateOf(0L) }
    var standbyVideoRatio by remember { mutableFloatStateOf(9f / 16f) }

    val hostActivity = remember(context) { context.findStoryActivity() }
    DisposableEffect(hostActivity) {
        hostActivity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            runCatching { exoPlayer.stop(); exoPlayer.release() }
            runCatching { standbyPlayer.stop(); standbyPlayer.release() }
            hostActivity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    DisposableEffect(exoPlayer) {
        val curP = exoPlayer
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY && curP.duration > 0L) {
                    durationMs = curP.duration
                }
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val par = if (videoSize.pixelWidthHeightRatio > 0f) videoSize.pixelWidthHeightRatio else 1f
                    videoRatio = ((videoSize.width * par) / videoSize.height.toFloat()).coerceIn(0.35f, 3.0f)
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                streamError = "播放失败，上下滑动切换视频"
            }
        }
        curP.addListener(listener)
        onDispose {
            curP.removeListener(listener)
        }
    }
    DisposableEffect(standbyPlayer) {
        val sbP = standbyPlayer
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val par = if (videoSize.pixelWidthHeightRatio > 0f) videoSize.pixelWidthHeightRatio else 1f
                    standbyVideoRatio = ((videoSize.width * par) / videoSize.height.toFloat()).coerceIn(0.35f, 3.0f)
                }
            }
        }
        sbP.addListener(listener)
        onDispose { sbP.removeListener(listener) }
    }

    // Periodic progress ticker
    LaunchedEffect(exoPlayer) {
        while (isActive) {
            if (exoPlayer.isPlaying) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
            }
            delay(350L)
        }
    }

    // Separate pagination trigger so appending new items NEVER restarts the currently playing video!
    LaunchedEffect(pagerState.settledPage, feedEntries.size) {
        if (feedEntries.isNotEmpty() && pagerState.settledPage >= feedEntries.size - 3 && !isLoadingMore) {
            loadMoreStoryBatch(isInitial = false)
        }
    }

    // Prewarm next vertical video (`page + 1`) silently in standbyPlayer for 0ms instant swipe!
    val nextEntry = feedEntries.getOrNull(pagerState.settledPage + 1)
    LaunchedEffect((nextEntry as? VerticalFeedEntry.Video)?.item?.bvid) {
        val nextVid = (nextEntry as? VerticalFeedEntry.Video)?.item ?: return@LaunchedEffect
        if (nextVid.bvid.isBlank() || nextVid.isAcFun || nextVid.isYouTube || standbyBvid == nextVid.bvid) return@LaunchedEffect
        delay(220L) // let active video start first (P0 priority)
        val cached = com.bilipure.music.core.player.SharedVideoHandoffPool.getStreamCache(nextVid.bvid, platform = "bilibili")
        val playRes = cached ?: runCatching {
            biliApi.resolveVideoStreams(bvid = nextVid.bvid, cid = nextVid.cid, preferredQn = 64)
        }.getOrNull()?.also {
            com.bilipure.music.core.player.SharedVideoHandoffPool.putStreamCache(nextVid.bvid, it, platform = "bilibili")
        } ?: return@LaunchedEffect
        val opt = playRes.options.getOrNull(playRes.activeIndex) ?: playRes.options.firstOrNull() ?: return@LaunchedEffect
        val src = if (opt.isMuxedDurl || opt.audioUrl.isBlank()) {
            ProgressiveMediaSource.Factory(biliDataSourceFactory).createMediaSource(MediaItem.fromUri(opt.videoUrl))
        } else {
            MergingMediaSource(
                true,
                ProgressiveMediaSource.Factory(biliDataSourceFactory).createMediaSource(MediaItem.fromUri(opt.videoUrl)),
                ProgressiveMediaSource.Factory(biliDataSourceFactory).createMediaSource(MediaItem.fromUri(opt.audioUrl)),
            )
        }
        standbyBvid = nextVid.bvid
        standbyCid = playRes.cid
        standbyPlayer.volume = 0f
        standbyPlayer.playWhenReady = false
        standbyPlayer.setMediaSource(src, 0L)
        standbyPlayer.prepare()
    }

    // Load active page stream when settledPage changes (uses 0ms swap if prewarmed!)
    val activeEntry = feedEntries.getOrNull(pagerState.settledPage)
    val activeVideo = (activeEntry as? VerticalFeedEntry.Video)?.item
    LaunchedEffect(activeEntry?.stableKey) {
        val entry = activeEntry ?: return@LaunchedEffect
        streamError = null
        positionMs = 0L

        // 0ms instant player swap when standbyPlayer already pre-buffered this exact video!
        if (entry is VerticalFeedEntry.Video && standbyBvid == entry.item.bvid && !entry.item.isAcFun) {
            val oldActive = exoPlayer
            val promoted = standbyPlayer
            oldActive.volume = 0f
            oldActive.playWhenReady = false
            oldActive.clearVideoSurface()
            oldActive.stop()
            oldActive.clearMediaItems()

            promoted.clearVideoSurface()
            promoted.volume = 1f
            promoted.playWhenReady = true

            if (standbyCid > 0L) activeResolvedCid = standbyCid
            videoRatio = standbyVideoRatio
            durationMs = promoted.duration.takeIf { it > 0L } ?: (entry.item.durationSec * 1000L).coerceAtLeast(0L)
            isBuffering = promoted.playbackState == Player.STATE_BUFFERING
            isPlaying = true

            standbyBvid = ""
            standbyCid = 0L
            exoPlayer = promoted
            standbyPlayer = oldActive
            return@LaunchedEffect
        }

        isBuffering = true
        exoPlayer.stop()
        exoPlayer.clearMediaItems()

        if (entry is VerticalFeedEntry.Live) {
            durationMs = 0L
            videoRatio = 16f / 9f
            val repo = liveRepositories[entry.room.platform]
            if (repo == null) {
                isBuffering = false
                return@LaunchedEffect
            }
            runCatching { repo.getPlayInfo(entry.room.roomId) }.onSuccess { playInfo ->
                val line = playInfo.lines.firstOrNull { it.url.isNotBlank() }
                if (line != null) {
                    val factory = OkHttpDataSource.Factory(biliHttp.liveStreamClient).apply {
                        if (line.headers.isNotEmpty()) {
                            setDefaultRequestProperties(line.headers)
                        }
                    }
                    val src = if (line.protocol.name.contains("HLS", ignoreCase = true) || line.url.contains(".m3u8", ignoreCase = true)) {
                        HlsMediaSource.Factory(factory)
                            .setAllowChunklessPreparation(true)
                            .createMediaSource(MediaItem.fromUri(line.url))
                    } else {
                        ProgressiveMediaSource.Factory(factory)
                            .createMediaSource(MediaItem.fromUri(line.url))
                    }
                    exoPlayer.setMediaSource(src)
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                } else {
                    isBuffering = false
                }
            }.onFailure {
                isBuffering = false
            }
            return@LaunchedEffect
        }

        val target = (entry as VerticalFeedEntry.Video).item
        durationMs = (target.durationSec * 1000L).coerceAtLeast(0L)

        if (target.isAcFun) {
            runCatching { acFunVideoService.resolveVideoDetailAndStreams(target) }.onSuccess { bundle ->
                val opt = bundle.playResult.options.getOrNull(bundle.playResult.activeIndex)
                    ?: bundle.playResult.options.firstOrNull()
                if (opt != null) {
                    val factory = OkHttpDataSource.Factory(biliHttp.liveStreamClient).apply {
                        setDefaultRequestProperties(
                            mapOf(
                                "Referer" to AcFunVideoService.ACFUN_REFERER,
                                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
                            )
                        )
                    }
                    val src = HlsMediaSource.Factory(factory)
                        .setAllowChunklessPreparation(true)
                        .createMediaSource(MediaItem.fromUri(opt.videoUrl))
                    exoPlayer.setMediaSource(src)
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                } else {
                    isBuffering = false
                    streamError = "AcFun 暂未解析到播放流"
                }
            }.onFailure {
                isBuffering = false
                streamError = "AcFun 视频加载失败"
            }
        } else {
            val cached = com.bilipure.music.core.player.SharedVideoHandoffPool.getStreamCache(target.bvid, platform = "bilibili")
            val resolvedRes = if (cached != null && cached.options.isNotEmpty()) {
                Result.success(cached)
            } else {
                runCatching { biliApi.resolveVideoStreams(bvid = target.bvid, cid = target.cid, preferredQn = 64) }
                    .onSuccess { com.bilipure.music.core.player.SharedVideoHandoffPool.putStreamCache(target.bvid, it, platform = "bilibili") }
            }
            resolvedRes
                .onSuccess { playRes ->
                    if (playRes.cid > 0L) activeResolvedCid = playRes.cid
                    val opt = playRes.options.getOrNull(playRes.activeIndex) ?: playRes.options.firstOrNull()
                    if (opt != null) {
                        val src = if (opt.isMuxedDurl || opt.audioUrl.isBlank()) {
                            ProgressiveMediaSource.Factory(biliDataSourceFactory)
                                .createMediaSource(MediaItem.fromUri(opt.videoUrl))
                        } else {
                            MergingMediaSource(
                                true,
                                ProgressiveMediaSource.Factory(biliDataSourceFactory)
                                    .createMediaSource(MediaItem.fromUri(opt.videoUrl)),
                                ProgressiveMediaSource.Factory(biliDataSourceFactory)
                                    .createMediaSource(MediaItem.fromUri(opt.audioUrl)),
                            )
                        }
                        exoPlayer.setMediaSource(src)
                        exoPlayer.prepare()
                        exoPlayer.playWhenReady = true
                    } else {
                        isBuffering = false
                        streamError = "暂未解析到播放流"
                    }
                }.onFailure {
                    isBuffering = false
                    streamError = "视频加载失败，可上滑看下一条"
                }
        }
    }

    // Load real Bilibili danmaku for active vertical video (top 1/4 area)
    LaunchedEffect(activeVideo?.bvid, activeVideo?.cid, activeResolvedCid) {
        val target = activeVideo
        if (target == null || target.isAcFun || target.isYouTube) {
            activeDanmakuList = emptyList()
            return@LaunchedEffect
        }
        val cid = target.cid.takeIf { it > 0L }
            ?: activeResolvedCid.takeIf { it > 0L }
            ?: runCatching { biliApi.getVideoDetail(target.bvid).cid }.getOrDefault(0L)
        if (cid > 0L) {
            activeDanmakuList = runCatching { biliApi.getVideoDanmaku(cid) }.getOrDefault(emptyList())
        } else {
            activeDanmakuList = emptyList()
        }
    }

    // Load related videos asynchronously when Bilibili-style in-place Detail sheet opens
    LaunchedEffect(detailTarget?.bvid) {
        val target = detailTarget ?: return@LaunchedEffect
        if (target.isAcFun || target.isYouTube) {
            detailRelatedVideos = emptyList()
            isLoadingDetailRelated = false
            return@LaunchedEffect
        }
        isLoadingDetailRelated = true
        detailRelatedVideos = emptyList()
        detailRelatedVideos = runCatching { biliApi.getRelatedVideos(target.bvid) }.getOrDefault(emptyList())
        isLoadingDetailRelated = false
    }

    BackHandler {
        when {
            detailTarget != null -> detailTarget = null
            commentTarget != null -> commentTarget = null
            else -> onBack()
        }
    }

    val reducedMotion = com.bilipure.music.ui.theme.LocalReducedMotion.current
    val isCommentOpen = commentTarget != null
    val isDetailOpen = detailTarget != null
    val isAnyBottomPanelOpen = isCommentOpen || isDetailOpen

    // Retain last targets during closing animations so content NEVER blanks out mid-exit!
    var retainedCommentTarget by remember { mutableStateOf<BiliVideoItem?>(null) }
    var retainedDetailTarget by remember { mutableStateOf<BiliVideoItem?>(null) }
    LaunchedEffect(commentTarget) {
        if (commentTarget != null) retainedCommentTarget = commentTarget
    }
    LaunchedEffect(detailTarget) {
        if (detailTarget != null) retainedDetailTarget = detailTarget
    }
    val rawCommentPanelProgress by animateFloatAsState(
        targetValue = if (isCommentOpen) 1f else 0f,
        animationSpec = if (reducedMotion) {
            androidx.compose.animation.core.tween(com.bilipure.music.ui.theme.BiliPureMotion.REDUCED_FADE_MS)
        } else {
            com.bilipure.music.ui.theme.BiliPureMotion.sheetSpring()
        },
        label = "storyCommentPushUp",
    )
    val rawDetailPanelProgress by animateFloatAsState(
        targetValue = if (isDetailOpen) 1f else 0f,
        animationSpec = if (reducedMotion) {
            androidx.compose.animation.core.tween(com.bilipure.music.ui.theme.BiliPureMotion.REDUCED_FADE_MS)
        } else {
            com.bilipure.music.ui.theme.BiliPureMotion.sheetSpring()
        },
        label = "storyDetailPushUp",
    )
    val commentPanelProgress = rawCommentPanelProgress.coerceIn(0f, 1f)
    val detailPanelProgress = rawDetailPanelProgress.coerceIn(0f, 1f)
    val activeBottomPanelProgress = maxOf(commentPanelProgress, detailPanelProgress)

    LaunchedEffect(isCommentOpen, commentPanelProgress) {
        if (!isCommentOpen && commentPanelProgress <= 0.01f) {
            retainedCommentTarget = null
        }
    }
    LaunchedEffect(isDetailOpen, detailPanelProgress) {
        if (!isDetailOpen && detailPanelProgress <= 0.01f) {
            retainedDetailTarget = null
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val fullHeight = maxHeight
        val fullWidth = maxWidth
        val statusBarTop = WindowInsets.statusBars
            .asPaddingValues()
            .calculateTopPadding()
        val safeRatio = videoRatio.coerceIn(0.35f, 3.0f)
        val idealOpenTopHeight = if (detailPanelProgress >= commentPanelProgress) {
            // Bilibili Story -> Detail exact top dock height: crisp 16:9 below status bar for landscape, or 44% for portrait
            if (safeRatio >= 1.0f) {
                (statusBarTop + fullWidth / safeRatio + 4.dp).coerceIn(fullHeight * 0.30f, fullHeight * 0.44f)
            } else {
                fullHeight * 0.44f
            }
        } else {
            if (safeRatio >= 1.0f) {
                (fullWidth / safeRatio + 76.dp).coerceIn(fullHeight * 0.36f, fullHeight * 0.46f)
            } else {
                fullHeight * 0.38f
            }
        }
        val targetPanelHeight = (fullHeight - idealOpenTopHeight).coerceIn(fullHeight * 0.52f, fullHeight * 0.70f)
        val commentPanelHeight = targetPanelHeight * commentPanelProgress
        val detailPanelHeight = targetPanelHeight * detailPanelProgress
        val activePanelHeight = maxOf(commentPanelHeight, detailPanelHeight)
        val topFeedHeight = (fullHeight - activePanelHeight).coerceAtLeast(fullHeight * 0.29f)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(topFeedHeight)
                .align(Alignment.TopCenter)
                .background(Color.Black),
        ) {
        if (isLoadingFeed && feedEntries.isEmpty()) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(color = biliPink, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                Text("正在加载竖屏精选流…", color = Color.White.copy(alpha = 0.78f), fontSize = 13.sp)
            }
        } else if (feedEntries.isEmpty()) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("暂未加载到视频", color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(biliPink)
                        .clickable { loadMoreStoryBatch(isInitial = true) }
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                ) {
                    Text("重试", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        } else {
            VerticalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val entry = feedEntries[page]
                val isCurrentPage = page == pagerState.settledPage

                if (entry is VerticalFeedEntry.Live) {
                    val room = entry.room
                    val (platColor, platName) = when (room.platform) {
                        LivePlatform.HUYA -> Color(0xFFFF9600) to "虎牙直播"
                        LivePlatform.DOUYU -> Color(0xFFFF5D23) to "斗鱼直播"
                        else -> biliPink to "B站直播"
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenLiveRoom(room)
                            },
                    ) {
                        if (isCurrentPage) {
                            BoxWithConstraints(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                val safeRatio = videoRatio.coerceIn(0.35f, 3.0f)
                                val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else (9f / 16f)
                                val fitModifier = if (safeRatio > containerRatio) {
                                    Modifier.width(maxWidth).height(maxWidth / safeRatio)
                                } else {
                                    Modifier.height(maxHeight).width(maxHeight * safeRatio)
                                }
                                AndroidView(
                                    factory = { ctx ->
                                        TextureView(ctx).also { tv -> exoPlayer.setVideoTextureView(tv) }
                                    },
                                    update = { tv -> exoPlayer.setVideoTextureView(tv) },
                                    modifier = fitModifier,
                                )
                                    if (isBuffering) {
                                    AsyncImage(
                                        model = room.coverUrl,
                                        contentDescription = room.title,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        } else {
                            AsyncImage(
                                model = room.coverUrl,
                                contentDescription = room.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color(0xCC000000), Color(0xEE000000)),
                                    ),
                                ),
                        )

                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 22.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(platColor)
                                        .padding(horizontal = 9.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(Color.White),
                                    )
                                    Text(
                                        text = "LIVE · $platName",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                    )
                                }
                                if (room.popularity > 0L) {
                                    Text(
                                        text = "${Formatters.formatPlayCount(room.popularity)} 人气",
                                        fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.82f),
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                if (room.anchorAvatar.isNotBlank()) {
                                    AsyncImage(
                                        model = room.anchorAvatar,
                                        contentDescription = room.anchorName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .border(1.2.dp, platColor, CircleShape),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = room.anchorName.ifBlank { platName },
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = room.title,
                                        fontSize = 13.sp,
                                        color = Color.White.copy(alpha = 0.86f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pressableScale(0.97f)
                                    .clip(RoundedCornerShape(50))
                                    .background(platColor)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenLiveRoom(room)
                                    }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "点击进入${platName}间",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                    return@VerticalPager
                }

                val video = (entry as VerticalFeedEntry.Video).item
                val isLiked = likedMap[video.bvid] ?: video.isLiked
                val isCoined = coinedMap[video.bvid] ?: video.isCoined
                val isStarred = starredMap[video.bvid] ?: video.isFavorited
                val isFollowed = followedMap[video.authorMid] ?: video.isAuthorFollowed
                var rightSwipeAccumPx by remember(video.bvid) { mutableFloatStateOf(0f) }
                var doubleTapHeartPos by remember(video.bvid) { mutableStateOf<Offset?>(null) }
                var doubleTapHeartSeq by remember(video.bvid) { mutableIntStateOf(0) }
                val heartScale = remember(video.bvid) { androidx.compose.animation.core.Animatable(0f) }
                val heartAlpha = remember(video.bvid) { androidx.compose.animation.core.Animatable(0f) }
                LaunchedEffect(doubleTapHeartSeq) {
                    if (doubleTapHeartSeq > 0) {
                        heartScale.snapTo(0.45f)
                        heartAlpha.snapTo(1f)
                        launch {
                            heartScale.animateTo(1.25f, spring(dampingRatio = 0.55f, stiffness = 420f))
                            heartScale.animateTo(1.05f, androidx.compose.animation.core.tween(160))
                        }
                        delay(380L)
                        heartAlpha.animateTo(0f, androidx.compose.animation.core.tween(260))
                        doubleTapHeartPos = null
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.Black)
                        .pointerInput(isCurrentPage, video.bvid, video.authorMid) {
                            detectHorizontalDragGestures(
                                onDragStart = { rightSwipeAccumPx = 0f },
                                onHorizontalDrag = { _, dragAmount ->
                                    if (!isCurrentPage) return@detectHorizontalDragGestures
                                    rightSwipeAccumPx = (rightSwipeAccumPx + dragAmount).coerceAtLeast(0f)
                                },
                                onDragEnd = {
                                    val dragged = rightSwipeAccumPx
                                    rightSwipeAccumPx = 0f
                                    if (isCurrentPage && dragged >= 120f) {
                                        if (video.authorMid > 0L && !video.isAcFun && !video.isYouTube) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            exoPlayer.pause()
                                            onOpenAuthorProfile(video.authorMid)
                                        } else {
                                            Toast.makeText(context, "暂不支持打开该平台 UP 主主页", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                onDragCancel = { rightSwipeAccumPx = 0f },
                            )
                        }
                        .pointerInput(isCurrentPage) {
                            detectTapGestures(
                                onTap = {
                                    if (isCurrentPage) {
                                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                    }
                                },
                                onDoubleTap = { tapOffset ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    doubleTapHeartPos = tapOffset
                                    doubleTapHeartSeq++
                                    if (!isLiked) {
                                        likedMap[video.bvid] = true
                                        if (!video.isAcFun && !video.isYouTube) {
                                            scope.launch {
                                                biliApi.toggleVideoLike(video.bvid, like = true)
                                            }
                                        }
                                    }
                                },
                            )
                        },
                ) {
                    // Video Surface (active page) or crisp Cover preview (off-screen pages)
                    if (isCurrentPage) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    top = (statusBarTop * detailPanelProgress),
                                    bottom = (2f * commentPanelProgress).dp,
                                ),
                            contentAlignment = androidx.compose.ui.BiasAlignment(0f, activeBottomPanelProgress),
                        ) {
                            val safeRatio = videoRatio.coerceIn(0.35f, 3.0f)
                            val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else (9f / 16f)
                            val fitModifier = if (safeRatio > containerRatio) {
                                Modifier.width(maxWidth).height(maxWidth / safeRatio)
                            } else {
                                Modifier.height(maxHeight).width(maxHeight * safeRatio)
                            }
                            AndroidView(
                                factory = { ctx ->
                                    TextureView(ctx).also { tv -> exoPlayer.setVideoTextureView(tv) }
                                },
                                update = { tv -> exoPlayer.setVideoTextureView(tv) },
                                modifier = fitModifier,
                            )
                            if (isCurrentPage && danmakuEnabled && !isAnyBottomPanelOpen && activeDanmakuList.isNotEmpty()) {
                                BiliDanmakuOverlay(
                                    danmakus = activeDanmakuList,
                                    positionProvider = { exoPlayer.currentPosition.coerceAtLeast(0L) },
                                    isPlaying = isPlaying,
                                    config = DanmakuConfig(
                                        enabled = true,
                                        areaFraction = 0.25f,
                                        fontScale = 0.92f,
                                        opacity = 0.88f,
                                        speedMultiplier = 1.0f,
                                    ),
                                    isLandscape = false,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .statusBarsPadding()
                                        .padding(top = 42.dp),
                                )
                            }
                            if (isBuffering) {
                                // Direct video playback without static cover flash! Only a subtle spinner if still buffering.
                                CircularProgressIndicator(
                                    color = purpleActive.copy(alpha = 0.85f),
                                    strokeWidth = 2.2.dp,
                                    modifier = Modifier.size(28.dp),
                                )
                            } else if (!isPlaying && streamError == null) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x66000000)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "播放",
                                        tint = Color.White.copy(alpha = 0.92f),
                                        modifier = Modifier.size(40.dp),
                                    )
                                }
                            }
                            streamError?.let { err ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0x99000000))
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Text(err, color = Color.White, fontSize = 13.sp)
                                }
                            }
                            if (rightSwipeAccumPx > 28f && video.authorMid > 0L) {
                                val ready = rightSwipeAccumPx >= 120f
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = 16.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(if (ready) Color(0xDDE84A85) else Color(0xAA18181F))
                                        .border(0.8.dp, Color(0x55FFFFFF), RoundedCornerShape(50))
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = if (ready) "松手进入 @${video.authorName} 主页" else "继续右滑查看 UP 主主页 →",
                                        color = Color.White,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    } else if (standbyBvid == video.bvid) {
                        // Show pre-buffered first video frame on incoming next page (zero static cover flash!)
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            val sbRatio = standbyVideoRatio.coerceIn(0.35f, 3.0f)
                            val cRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else (9f / 16f)
                            val sbMod = if (sbRatio > cRatio) {
                                Modifier.width(maxWidth).height(maxWidth / sbRatio)
                            } else {
                                Modifier.height(maxHeight).width(maxHeight * sbRatio)
                            }
                            AndroidView(
                                factory = { ctx ->
                                    TextureView(ctx).also { tv -> standbyPlayer.setVideoTextureView(tv) }
                                },
                                update = { tv -> standbyPlayer.setVideoTextureView(tv) },
                                modifier = sbMod,
                            )
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize().background(Color.Black))
                    }

                    // Double-tap floating purple heart burst animation
                    doubleTapHeartPos?.let { pos ->
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = purpleActive,
                            modifier = Modifier
                                .offset { IntOffset((pos.x - 44.dp.toPx()).toInt(), (pos.y - 44.dp.toPx()).toInt()) }
                                .size(88.dp)
                                .graphicsLayer {
                                    scaleX = heartScale.value
                                    scaleY = heartScale.value
                                    alpha = heartAlpha.value
                                    rotationZ = -12f
                                },
                        )
                    }

                    // Right Vertical Action Rail (smoothly dissolves as Comment or Detail sheet glides up!)
                    if (!isCleanPreviewMode && activeBottomPanelProgress < 0.96f) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .graphicsLayer {
                                alpha = (1f - activeBottomPanelProgress * 2.4f).coerceIn(0f, 1f)
                            }
                            .padding(end = 12.dp, bottom = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        StoryRailButton(
                            icon = Icons.Rounded.ThumbUp,
                            label = if (video.likeCount > 0L) Formatters.formatPlayCount(video.likeCount + if (isLiked && !video.isLiked) 1 else 0) else "点赞",
                            tint = if (isLiked) purpleActive.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.72f),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                likedMap[video.bvid] = !isLiked
                            },
                        )
                        StoryRailButton(
                            icon = Icons.Rounded.ChatBubble,
                            label = if (video.replyCount > 0L) Formatters.formatPlayCount(video.replyCount) else "评论",
                            tint = Color.White.copy(alpha = 0.72f),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (video.isAcFun) {
                                    Toast.makeText(context, "A站评论请点击右下角进入详情页或原站查看", Toast.LENGTH_SHORT).show()
                                } else {
                                    commentTarget = video
                                }
                            },
                        )
                        StoryRailButton(
                            icon = Icons.Rounded.Toll,
                            label = if (video.coinCount > 0L) Formatters.formatPlayCount(video.coinCount) else "投币",
                            tint = if (isCoined) purpleActive.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.72f),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                coinedMap[video.bvid] = !isCoined
                                Toast.makeText(context, if (!isCoined) "已投币支持" else "已取消", Toast.LENGTH_SHORT).show()
                            },
                        )
                        StoryRailButton(
                            icon = Icons.Rounded.Star,
                            label = if (video.favoriteCount > 0L) Formatters.formatPlayCount(video.favoriteCount) else "收藏",
                            tint = if (isStarred) purpleActive.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.72f),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                starredMap[video.bvid] = !isStarred
                                Toast.makeText(context, if (!isStarred) "已加入收藏" else "已取消收藏", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                    }

                    // Bottom-Left Author + Title (smoothly dissolves as Comment or Detail sheet glides up!)
                    if (!isCleanPreviewMode && activeBottomPanelProgress < 0.96f) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = (1f - activeBottomPanelProgress * 2.4f).coerceIn(0f, 1f)
                            }
                            .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // Douyin-style Author Avatar ABOVE Author Name + Purple '+' Follow Badge
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 68.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                modifier = Modifier.size(width = 48.dp, height = 56.dp),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                AsyncImage(
                                    model = video.authorAvatar.ifBlank { video.coverUrl },
                                    contentDescription = video.authorName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, Color.White.copy(alpha = 0.92f), CircleShape)
                                        .background(Color(0xFF22242A))
                                        .clickable {
                                            if (video.authorMid > 0L && !video.isAcFun && !video.isYouTube) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                exoPlayer.pause()
                                                onOpenAuthorProfile(video.authorMid)
                                            }
                                        },
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .size(20.dp)
                                        .pressableScale(0.88f)
                                        .clip(CircleShape)
                                        .background(if (isFollowed) Color(0xFF5C1736) else Color(0xFFE84A85))
                                        .border(1.2.dp, Color.White, CircleShape)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val next = !isFollowed
                                            followedMap[video.authorMid] = next
                                            if (video.authorMid > 0L && !video.isAcFun && !video.isYouTube) {
                                                scope.launch {
                                                    runCatching { biliApi.toggleFollowUser(video.authorMid, next) }
                                                }
                                            }
                                            Toast.makeText(
                                                context,
                                                if (next) "已关注 ${video.authorName}" else "已取消关注",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (isFollowed) Icons.Rounded.Check else Icons.Rounded.Add,
                                        contentDescription = if (isFollowed) "已关注" else "关注",
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "@${video.authorName.ifBlank { "UP主" }}",
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .clickable {
                                            if (video.authorMid > 0L && !video.isAcFun && !video.isYouTube) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                exoPlayer.pause()
                                                onOpenAuthorProfile(video.authorMid)
                                            }
                                        },
                                )
                                if (video.isAcFun) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color(0xFFFD4C5D))
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                    ) {
                                        Text("A站", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            }
                        }

                        // Video title + view count
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 68.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = video.title,
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (video.viewCount > 0L) {
                                Text(
                                    text = "${Formatters.formatPlayCount(video.viewCount)}播放",
                                    fontSize = 11.5.sp,
                                    color = Color.White.copy(alpha = 0.70f),
                                )
                            }
                        }
                    }
                    }

                    // Minimal exit button in bottom-right corner when Clean UI-free Preview Mode is active
                    if (isCleanPreviewMode) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(end = 14.dp, bottom = 16.dp)
                                .size(38.dp)
                                .pressableScale(0.92f)
                                .clip(CircleShape)
                                .background(Color(0x7714141A))
                                .border(0.8.dp, Color(0x55FF5C93), CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    isCleanPreviewMode = false
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Visibility,
                                contentDescription = "恢复界面",
                                tint = Color(0xFFFFB3CE),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    // Center live scrub time indicator when dragging the purple Little-TV progress bar
                    if (isCurrentPage && isScrubbingProgress && durationMs > 0L) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x99000000))
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            val curSec = (scrubPreviewMs / 1000L).coerceAtLeast(0L)
                            val totSec = (durationMs / 1000L).coerceAtLeast(0L)
                            Text(
                                text = "%02d:%02d  /  %02d:%02d".format(curSec / 60, curSec % 60, totSec / 60, totSec % 60),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                        }
                    }
                }

                // Bilibili-style real-time thin purple progress bar + pure-black bottom dock
                // Smoothly collapses height & alpha in lockstep with activeBottomPanelProgress so the video never jumps at frame 0!
                if (!isCleanPreviewMode && activeBottomPanelProgress < 0.995f) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds()
                        .graphicsLayer {
                            alpha = (1f - activeBottomPanelProgress * 2.4f).coerceIn(0f, 1f)
                        }
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val collapsedH = (placeable.height * (1f - activeBottomPanelProgress).coerceIn(0f, 1f)).toInt()
                            layout(placeable.width, collapsedH) {
                                placeable.placeRelative(0, 0)
                            }
                        },
                ) {
                val displayPosMs = if (isScrubbingProgress) scrubPreviewMs else positionMs
                val progressFraction = if (durationMs > 0L && isCurrentPage) {
                    (displayPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
                StoryPurpleLittleTvProgressBar(
                    fraction = progressFraction,
                    onScrubStart = { frac ->
                        if (isCurrentPage && durationMs > 0L) {
                            isScrubbingProgress = true
                            scrubPreviewMs = (frac * durationMs).toLong()
                        }
                    },
                    onScrubChange = { frac ->
                        if (isCurrentPage && durationMs > 0L) {
                            scrubPreviewMs = (frac * durationMs).toLong()
                        }
                    },
                    onScrubEnd = { frac ->
                        if (isCurrentPage && durationMs > 0L) {
                            val targetMs = (frac * durationMs).toLong()
                            positionMs = targetMs
                            exoPlayer.seekTo(targetMs)
                        }
                        isScrubbingProgress = false
                    },
                )

                // Bilibili-style ultra-compact pure-black bottom dock: pushes closer to bottom edge for maximum video height!
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black)
                        .navigationBarsPadding()
                        .padding(start = 12.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Danmaku capsule + integrated switch
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF1A1A20))
                            .border(0.6.dp, Color(0x22FFFFFF), RoundedCornerShape(50))
                            .padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    if (danmakuEnabled) {
                                        danmakuInputText = ""
                                        showDanmakuInputDialog = true
                                    } else {
                                        danmakuEnabled = true
                                        Toast.makeText(context, "已开启弹幕", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                text = if (danmakuEnabled) "发条友善的弹幕见证当下" else "已关闭弹幕",
                                fontSize = 12.sp,
                                color = if (danmakuEnabled) Color(0xFFD4D4D8) else Color(0xFF7B7B86),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(0.8.dp)
                                .height(14.dp)
                                .background(Color(0x2AFFFFFF)),
                        )
                        Box(
                            modifier = Modifier
                                .padding(start = 3.dp)
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    danmakuEnabled = !danmakuEnabled
                                    Toast.makeText(context, if (danmakuEnabled) "弹幕已开启" else "弹幕已关闭", Toast.LENGTH_SHORT).show()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (danmakuEnabled) Color(0x33E84A85) else Color.Transparent)
                                    .border(
                                        width = 1.1.dp,
                                        color = if (danmakuEnabled) Color(0xFFFF5C93) else Color(0xFF8A8A96),
                                        shape = RoundedCornerShape(5.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (danmakuEnabled) "弹" else "禁",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (danmakuEnabled) Color(0xFFFFB3CE) else Color(0xFF8A8A96),
                                )
                            }
                        }
                    }

                    // 正方形方框按钮：1:1 复刻 B站丝滑原地切入详情面板（零白屏、不断播！）
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                commentTarget = null
                                detailTabIndex = 0
                                detailTarget = video
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = "详情页",
                            tint = Color.White,
                            modifier = Modifier.size(21.dp),
                        )
                    }

                    // 无UI纯净预览模式 button
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isCleanPreviewMode = true
                                Toast.makeText(context, "已进入无 UI 纯净预览模式，点右下角恢复", Toast.LENGTH_SHORT).show()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = "无UI预览",
                            tint = Color(0xFFFFB3CE),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                }
                }
                }
            }
        }

        // Top Floating Header (< Back | Search | More) — hidden in Clean Mode or when Comments Sheet is open
        if (!isCleanPreviewMode && !isCommentOpen) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0x44000000))
                        .clickable {
                            if (detailTarget != null) {
                                detailTarget = null
                            } else {
                                onBack()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0x44000000))
                        .clickable(onClick = onOpenVideoSearch),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "搜索",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0x44000000))
                        .clickable { activeVideo?.let { moreTarget = it } },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "更多",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        }
        }

        // Bilibili-style In-Place Detail Sheet (简介 | 评论) gliding seamlessly up beneath the live playing video!
        val isSunnyVertical = com.bilipure.music.ui.theme.LocalVideoSunnyMode.current
        val verticalPanelBg = if (isSunnyVertical) Color(0xFFF6FAFF) else Color(0xFF111116)
        val verticalPanelBorder = if (isSunnyVertical) Color(0x241D8BFF) else Color(0x22FFFFFF)
        if (detailPanelProgress > 0.01f) {
            val target = detailTarget ?: retainedDetailTarget
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(detailPanelHeight)
                    .align(Alignment.BottomCenter)
                    .background(verticalPanelBg)
                    .border(0.6.dp, verticalPanelBorder),
            ) {
                if (target != null) {
                    BiliStoryInlineDetailPanel(
                        video = target,
                        selectedTab = detailTabIndex,
                        onSelectTab = { detailTabIndex = it },
                        isLiked = likedMap[target.bvid] == true,
                        isCoined = coinedMap[target.bvid] == true,
                        isStarred = starredMap[target.bvid] == true,
                        isFollowed = followedMap[target.authorMid] == true,
                        relatedVideos = detailRelatedVideos,
                        isLoadingRelated = isLoadingDetailRelated,
                        biliApi = biliApi,
                        aiMusicService = aiMusicService,
                        isCurrentPlayingVideo = activeVideo?.bvid == target.bvid,
                        onSeekToMs = { ms ->
                            if (activeVideo?.bvid == target.bvid) {
                                exoPlayer.seekTo(ms.coerceAtLeast(0L))
                            }
                        },
                        onToggleLike = {
                            val next = !(likedMap[target.bvid] == true)
                            likedMap[target.bvid] = next
                            if (!target.isAcFun && !target.isYouTube) {
                                scope.launch { biliApi.toggleVideoLike(target.bvid, like = next) }
                            }
                        },
                        onToggleCoin = {
                            val next = !(coinedMap[target.bvid] == true)
                            coinedMap[target.bvid] = next
                            Toast.makeText(context, if (next) "已投币支持" else "已取消", Toast.LENGTH_SHORT).show()
                        },
                        onToggleStar = {
                            val next = !(starredMap[target.bvid] == true)
                            starredMap[target.bvid] = next
                            Toast.makeText(context, if (next) "已加入收藏" else "已取消收藏", Toast.LENGTH_SHORT).show()
                        },
                        onToggleFollow = {
                            if (target.authorMid > 0L) {
                                val next = !(followedMap[target.authorMid] == true)
                                followedMap[target.authorMid] = next
                                Toast.makeText(context, if (next) "已关注 ${target.authorName}" else "已取消关注", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onOpenAuthor = {
                            if (target.authorMid > 0L && !target.isAcFun && !target.isYouTube) {
                                exoPlayer.pause()
                                onOpenAuthorProfile(target.authorMid)
                            }
                        },
                        onOpenFullPlayer = {
                            exoPlayer.pause()
                            onOpenFullscreenVideo(target)
                        },
                        onOpenRelatedVideo = { rel ->
                            exoPlayer.pause()
                            onOpenVideoDetail(rel)
                        },
                        onCloseDetail = { detailTarget = null },
                    )
                }
            }
        }

        // Clickable overlay on shrunk top video area to smoothly dismiss Comments panel
        if (isCommentOpen) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(topFeedHeight)
                    .align(Alignment.TopCenter)
                    .clickable { commentTarget = null },
            )
        }

        // Douyin-style bottom-pushed Comments + AI Analysis Panel (smoothly pushes video upward & retains content on exit!)
        if (commentPanelProgress > 0.01f) {
            val target = commentTarget ?: retainedCommentTarget
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(commentPanelHeight)
                    .align(Alignment.BottomCenter)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                    .background(verticalPanelBg)
                    .border(0.6.dp, verticalPanelBorder, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)),
            ) {
                if (target != null) {
                    VideoCommentsSheet(
                        track = target.toAudioTrack(),
                        cleanTitleEnabled = false,
                        api = biliApi,
                        isCurrentPlayingTrack = activeVideo?.bvid == target.bvid,
                        onSeekToMs = { ms ->
                            if (activeVideo?.bvid == target.bvid) {
                                exoPlayer.seekTo(ms.coerceAtLeast(0L))
                            }
                        },
                        onDismiss = { commentTarget = null },
                        aiMusicService = aiMusicService,
                        isDeepSeekConfigured = aiMusicService.isAiConfigured(),
                        videoTitle = target.title,
                        videoDesc = target.desc,
                        videoAuthor = target.authorName,
                        videoDurationSec = target.durationSec,
                        embeddedInSidePanel = true,
                    )
                }
            }
        }
    }

    val isSunnyVerticalSheet = com.bilipure.music.ui.theme.LocalVideoSunnyMode.current
    val verticalSheetPalette = remember(isSunnyVerticalSheet) {
        com.bilipure.music.ui.theme.videoFloorPalette(isSunnyVerticalSheet)
    }

    // More Actions Sheet
    moreTarget?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { moreTarget = null },
            containerColor = verticalSheetPalette.bgSurface,
            contentColor = verticalSheetPalette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = target.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = verticalSheetPalette.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = verticalSheetPalette.divider)
                Text(
                    text = "进入完整详情页（选清晰度 / 弹幕 / 完整评论）",
                    fontSize = 14.sp,
                    color = verticalSheetPalette.textPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            moreTarget = null
                            onOpenVideoDetail(target)
                        }
                        .padding(vertical = 12.dp),
                )
                Text(
                    text = "仅听音频（加入 MikuMiku 播放）",
                    fontSize = 14.sp,
                    color = verticalSheetPalette.textPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            moreTarget = null
                            onPlayAudioOnly(target.toAudioTrack())
                        }
                        .padding(vertical = 12.dp),
                )
            }
        }
    }

    if (showDanmakuInputDialog) {
        AlertDialog(
            onDismissRequest = { showDanmakuInputDialog = false },
            containerColor = verticalSheetPalette.bgSurface,
            title = { Text("发送弹幕", color = verticalSheetPalette.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = danmakuInputText,
                    onValueChange = { danmakuInputText = it.take(60) },
                    placeholder = { Text("发条友善的弹幕见证当下…", color = verticalSheetPalette.textMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = verticalSheetPalette.textPrimary,
                        unfocusedTextColor = verticalSheetPalette.textPrimary,
                        focusedBorderColor = verticalSheetPalette.brandAccent,
                        unfocusedBorderColor = verticalSheetPalette.divider,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = danmakuInputText.isNotBlank(),
                    onClick = {
                        val msg = danmakuInputText.trim()
                        val nowMs = exoPlayer.currentPosition.coerceAtLeast(0L) + 150L
                        activeDanmakuList = activeDanmakuList + BiliDanmakuItem(
                            timeMs = nowMs,
                            text = msg,
                            mode = 1,
                            colorRgb = 0xFFB3CE,
                        )
                        showDanmakuInputDialog = false
                        danmakuInputText = ""
                        Toast.makeText(context, "已发送弹幕：$msg", Toast.LENGTH_SHORT).show()
                    },
                ) { Text("发送", color = verticalSheetPalette.brandAccent) }
            },
            dismissButton = {
                TextButton(onClick = { showDanmakuInputDialog = false }) { Text("取消", color = verticalSheetPalette.textSecondary) }
            },
        )
    }
}

/**
 * Bilibili Story-mode thin real-time progress bar with purple played track + simplified purple Little-TV thumb.
 */
@Composable
private fun StoryPurpleLittleTvProgressBar(
    fraction: Float,
    onScrubStart: (Float) -> Unit,
    onScrubChange: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
) {
    val safeFrac = fraction.coerceIn(0f, 1f)
    var latestFrac by remember { mutableFloatStateOf(safeFrac) }
    val purpleTrack = Color(0xFFE84A85)
    val purpleThumb = Color(0xFFFF5C93)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(14.dp)
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val f = (offset.x / w).coerceIn(0f, 1f)
                    latestFrac = f
                    onScrubStart(f)
                    onScrubEnd(f)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val f = (offset.x / w).coerceIn(0f, 1f)
                        latestFrac = f
                        onScrubStart(f)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val f = (change.position.x / w).coerceIn(0f, 1f)
                        latestFrac = f
                        onScrubChange(f)
                    },
                    onDragEnd = { onScrubEnd(latestFrac) },
                    onDragCancel = { onScrubEnd(latestFrac) },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp),
        ) {
            val y = size.height * 0.62f
            val trackStroke = 2.4.dp.toPx()
            val padX = 10.dp.toPx()
            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
            val thumbX = padX + usableW * safeFrac

            // Unplayed thin gray-white line
            drawLine(
                color = Color(0x38FFFFFF),
                start = Offset(padX, y),
                end = Offset(size.width - padX, y),
                strokeWidth = trackStroke,
                cap = StrokeCap.Round,
            )
            // Played thin purple line
            drawLine(
                color = purpleTrack,
                start = Offset(padX, y),
                end = Offset(thumbX, y),
                strokeWidth = trackStroke,
                cap = StrokeCap.Round,
            )

            // Simplified purple Little-TV thumb icon right on the progress point
            val tvW = 15.dp.toPx()
            val tvH = 11.5.dp.toPx()
            val tvLeft = thumbX - tvW / 2f
            val tvTop = y - tvH / 2f
            val antLen = 3.2.dp.toPx()
            // Twin antennae
            drawLine(
                color = purpleThumb,
                start = Offset(thumbX - tvW * 0.22f, tvTop - antLen),
                end = Offset(thumbX - tvW * 0.08f, tvTop + 0.5f),
                strokeWidth = 1.4.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = purpleThumb,
                start = Offset(thumbX + tvW * 0.22f, tvTop - antLen),
                end = Offset(thumbX + tvW * 0.08f, tvTop + 0.5f),
                strokeWidth = 1.4.dp.toPx(),
                cap = StrokeCap.Round,
            )
            // TV body (white fill + purple border)
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(tvLeft, tvTop),
                size = Size(tvW, tvH),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            )
            drawRoundRect(
                color = purpleThumb,
                topLeft = Offset(tvLeft, tvTop),
                size = Size(tvW, tvH),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                style = Stroke(width = 1.5.dp.toPx()),
            )
            // Cute purple eyes inside Little-TV
            val eyeH = 2.6.dp.toPx()
            val eyeY = tvTop + tvH * 0.50f
            drawLine(
                color = purpleTrack,
                start = Offset(thumbX - tvW * 0.19f, eyeY - eyeH / 2f),
                end = Offset(thumbX - tvW * 0.19f, eyeY + eyeH / 2f),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = purpleTrack,
                start = Offset(thumbX + tvW * 0.19f, eyeY - eyeH / 2f),
                end = Offset(thumbX + tvW * 0.19f, eyeY + eyeH / 2f),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun StoryRailButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .pressableScale(0.90f)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(30.dp),
        )
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White.copy(alpha = 0.74f),
            maxLines = 1,
        )
    }
}

private tailrec fun Context.findStoryActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findStoryActivity()
    else -> null
}

/**
 * 1:1 Bilibili Story-Mode In-Place Detail Panel (`简介 | 评论`) in MikuMiku Obsidian Dark-Purple.
 * Glides seamlessly up beneath the continuously playing video without leaving the screen or flashing white.
 */
@Composable
private fun BiliStoryInlineDetailPanel(
    video: BiliVideoItem,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    isLiked: Boolean,
    isCoined: Boolean,
    isStarred: Boolean,
    isFollowed: Boolean,
    relatedVideos: List<BiliVideoItem>,
    isLoadingRelated: Boolean,
    biliApi: BiliApiService,
    aiMusicService: com.bilipure.music.core.ai.BiliAiMusicService,
    isCurrentPlayingVideo: Boolean,
    onSeekToMs: (Long) -> Unit,
    onToggleLike: () -> Unit,
    onToggleCoin: () -> Unit,
    onToggleStar: () -> Unit,
    onToggleFollow: () -> Unit,
    onOpenAuthor: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    onOpenRelatedVideo: (BiliVideoItem) -> Unit,
    onCloseDetail: () -> Unit,
) {
    val isSunny = com.bilipure.music.ui.theme.LocalVideoSunnyMode.current
    val panelBg = if (isSunny) Color(0xFFF6FAFF) else Color(0xFF111116)
    val elevatedBg = if (isSunny) Color(0xFFEAF3FE) else Color(0xFF1C1C26)
    val mutedBtnBg = if (isSunny) Color(0xFFE6F1FD) else Color(0xFF23232F)
    val skeletonBg = if (isSunny) Color(0xFFE6EFFA) else Color(0xFF1C1C24)
    val dividerColor = if (isSunny) Color(0x1E1D8BFF) else Color(0x1CFFFFFF)
    val purpleFill = if (isSunny) Color(0xFF1D8BFF) else Color(0xFFE84A85)
    val purpleBright = if (isSunny) Color(0xFF1D8BFF) else Color(0xFFFF5C93)
    val textPrimary = if (isSunny) Color(0xFF0F172A) else Color(0xFFF5F5F7)
    val textSecondary = if (isSunny) Color(0xFF475569) else Color(0xFFA8A8B3)
    val textMuted = if (isSunny) Color(0xFF7B8CA3) else Color(0xFF7B7B86)
    val iconInactive = if (isSunny) Color(0xFF334155) else Color(0xFFD4D4DC)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(panelBg),
    ) {
        // Bilibili-style Top Tab Bar: 简介 | 评论 N  +  Collapse (收起)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                listOf(
                    0 to "简介",
                    1 to if (video.replyCount > 0L) "评论 ${Formatters.formatPlayCount(video.replyCount)}" else "评论",
                ).forEach { (idx, label) ->
                    val sel = selectedTab == idx
                    Column(
                        modifier = Modifier.clickable { onSelectTab(idx) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = label,
                            fontSize = 14.5.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) purpleBright else textSecondary,
                        )
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (sel) purpleBright else Color.Transparent),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(elevatedBg)
                    .clickable(onClick = onCloseDetail)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text("返回全屏", fontSize = 11.5.sp, color = textSecondary, fontWeight = FontWeight.Medium)
            }
        }

        HorizontalDivider(color = dividerColor, thickness = 0.6.dp)

        if (selectedTab == 1 && !video.isAcFun) {
            Box(modifier = Modifier.fillMaxSize()) {
                VideoCommentsSheet(
                    track = video.toAudioTrack(),
                    cleanTitleEnabled = false,
                    api = biliApi,
                    isCurrentPlayingTrack = isCurrentPlayingVideo,
                    onSeekToMs = onSeekToMs,
                    onDismiss = onCloseDetail,
                    aiMusicService = aiMusicService,
                    isDeepSeekConfigured = aiMusicService.isAiConfigured(),
                    videoTitle = video.title,
                    videoDesc = video.desc,
                    videoAuthor = video.authorName,
                    videoDurationSec = video.durationSec,
                    embeddedInSidePanel = true,
                )
            }
        } else {
            androidx.compose.foundation.lazy.LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 1. UP Author Row + Purple Follow Pill
                item(key = "detail_author") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clickable(onClick = onOpenAuthor),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AsyncImage(
                                model = video.authorAvatar.ifBlank { video.coverUrl },
                                contentDescription = video.authorName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(elevatedBg),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = video.authorName.ifBlank { "未知 UP 主" },
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (video.tname.isNotBlank()) {
                                    Text(
                                        text = video.tname,
                                        fontSize = 11.5.sp,
                                        color = textMuted,
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .pressableScale(0.94f)
                                .clip(RoundedCornerShape(50))
                                .background(if (isFollowed) mutedBtnBg else purpleFill)
                                .clickable(onClick = onToggleFollow)
                                .padding(horizontal = 16.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = if (isFollowed) "已关注" else "+ 关注",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isFollowed) textSecondary else Color.White,
                            )
                        }
                    }
                }

                // 2. Title + Stats + Description
                item(key = "detail_title") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = video.title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = textPrimary,
                            lineHeight = 22.sp,
                        )
                        val statsLine = buildString {
                            if (video.viewCount > 0L) append("${Formatters.formatPlayCount(video.viewCount)}播放")
                            if (video.replyCount > 0L) {
                                if (isNotEmpty()) append("  ·  ")
                                append("${Formatters.formatPlayCount(video.replyCount)}评论")
                            }
                            if (video.tname.isNotBlank()) {
                                if (isNotEmpty()) append("  ·  ")
                                append(video.tname)
                            }
                        }
                        if (statsLine.isNotBlank()) {
                            Text(statsLine, fontSize = 12.sp, color = textMuted)
                        }
                        if (video.desc.isNotBlank()) {
                            Text(
                                text = video.desc,
                                fontSize = 12.5.sp,
                                color = textSecondary,
                                lineHeight = 18.sp,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // 3. Four-Action Engagement Bar (点赞 / 投币 / 收藏 / 完整详情)
                item(key = "detail_actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        val likeNum = if (video.likeCount > 0L) Formatters.formatPlayCount(video.likeCount) else "点赞"
                        val coinNum = if (video.coinCount > 0L) Formatters.formatPlayCount(video.coinCount) else "投币"
                        val favNum = if (video.favoriteCount > 0L) Formatters.formatPlayCount(video.favoriteCount) else "收藏"
                        listOf(
                            Triple(Icons.Rounded.ThumbUp, likeNum, isLiked) to onToggleLike,
                            Triple(Icons.Rounded.Toll, coinNum, isCoined) to onToggleCoin,
                            Triple(Icons.Rounded.Star, favNum, isStarred) to onToggleStar,
                            Triple(Icons.Rounded.Fullscreen, "完整播放页", false) to onOpenFullPlayer,
                        ).forEach { (meta, action) ->
                            val (icon, label, active) = meta
                            Column(
                                modifier = Modifier
                                    .pressableScale(0.92f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = action)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = if (active) purpleBright else iconInactive,
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    text = label,
                                    fontSize = 11.5.sp,
                                    color = if (active) purpleBright else textSecondary,
                                )
                            }
                        }
                    }
                }

                item(key = "detail_divider") {
                    HorizontalDivider(color = dividerColor, thickness = 0.6.dp)
                }

                // 4. Related Videos Skeleton (matching Bilibili smooth skeleton while fetching!) or Real List
                if (isLoadingRelated) {
                    items(4) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(132.dp)
                                    .height(78.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(skeletonBg),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.9f)
                                        .height(14.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(skeletonBg),
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.65f)
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(elevatedBg),
                                )
                            }
                        }
                    }
                } else {
                    items(relatedVideos.size, key = { idx -> relatedVideos[idx].bvid }) { idx ->
                        val rel = relatedVideos[idx]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenRelatedVideo(rel) }
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(132.dp)
                                    .height(78.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(elevatedBg),
                            ) {
                                AsyncImage(
                                    model = rel.coverUrl,
                                    contentDescription = rel.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (rel.durationSec > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(4.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color(0xAA000000))
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                    ) {
                                        val mins = rel.durationSec / 60
                                        val secs = (rel.durationSec % 60).toString().padStart(2, '0')
                                        Text(
                                            text = "$mins:$secs",
                                            fontSize = 10.sp,
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = rel.title,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 18.sp,
                                )
                                Text(
                                    text = "${rel.authorName} · ${Formatters.formatPlayCount(rel.viewCount)}播放",
                                    fontSize = 11.5.sp,
                                    color = textMuted,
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
}
