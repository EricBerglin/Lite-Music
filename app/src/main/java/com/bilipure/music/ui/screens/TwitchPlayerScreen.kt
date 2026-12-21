package com.bilipure.music.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.http.SslError
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.bilipure.music.core.live.LiveDanmakuConnectionState
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LivePlaybackMode
import com.bilipure.music.core.live.LiveRepository
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.live.LiveRoomDetail
import com.bilipure.music.core.live.LiveRoomStatus
import com.bilipure.music.core.live.twitch.TWITCH_BRAND_COLOR_HEX
import com.bilipure.music.core.live.twitch.TwitchChatClient
import com.bilipure.music.core.live.twitch.TwitchChatMessage
import com.bilipure.music.core.live.twitch.TwitchEmbedPlayState
import com.bilipure.music.core.live.twitch.TwitchEmbedQuality
import com.bilipure.music.core.live.twitch.TwitchLanguageFilter
import com.bilipure.music.core.live.twitch.TwitchPlaybackAdapter
import com.bilipure.music.core.live.twitch.TwitchProvider
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.ui.components.LiveRoomCard
import com.bilipure.music.ui.components.formatLivePopularity
import com.bilipure.music.ui.screens.ebook.CustomTabsHelper
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private enum class TwitchBottomTab(val label: String) {
    CHAT("聊天"),
    PROFILE("主播资料"),
    RELATED("相关推荐"),
}

/**
 * Twitch Live Room Screen matching Bilibili Live Room UX:
 * - Top: Official Twitch Interactive Embed (`OfficialEmbed`) in WebView with TRUE playback state detection
 *   (`READY` / `PLAYING` / `OFFLINE` / `ENDED` / official `setQuality()`), automatic fallback to `OfficialWebPage`,
 *   and Custom Tabs compatibility fallback.
 * - Middle: Anchor avatar, nickname, live title, real viewer count, local follow toggle (no Twitch login required!)
 * - Bottom: Anonymous read-only Twitch IRC chat (official emotes, nickname colors, pause scroll, keyword filter,
 *   optional opt-in AI real-time translation EN/JA/KO -> ZH), Broadcaster Profile, and Related Live Rooms.
 * - Strictly coordinates screen-on wake lock, landscape fullscreen, audio focus handoff, and full WebView teardown on exit.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TwitchPlayerScreen(
    initialRoom: LiveRoom,
    twitchProvider: TwitchProvider,
    twitchRepository: LiveRepository,
    preferences: AppPreferences,
    onOpenInAppBrowser: (url: String, title: String) -> Unit = { _, _ -> },
    onEnterLivePlayback: () -> Unit,
    onExitLivePlayback: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val palette = LocalBiliPurePalette.current
    val scope = rememberCoroutineScope()
    val twitchPurple = Color(TWITCH_BRAND_COLOR_HEX)
    val json = remember { Json { ignoreUnknownKeys = true; isLenient = true } }

    var activeRoom by remember(initialRoom.roomId) { mutableStateOf(initialRoom) }
    val channelLogin = remember(activeRoom) {
        TwitchPlaybackAdapter.normalizeChannelLogin(activeRoom.channelLogin.ifBlank { activeRoom.roomId })
    }

    var detail by remember(channelLogin) {
        mutableStateOf(
            LiveRoomDetail(
                platform = LivePlatform.TWITCH,
                roomId = channelLogin,
                channelLogin = channelLogin,
                title = activeRoom.title,
                coverUrl = activeRoom.coverUrl,
                anchorUid = activeRoom.anchorUid,
                anchorName = activeRoom.anchorName.ifBlank { channelLogin },
                anchorAvatar = activeRoom.anchorAvatar,
                areaId = activeRoom.areaId,
                areaName = activeRoom.areaName,
                popularity = activeRoom.popularity,
                viewerCount = activeRoom.viewerCount,
                status = activeRoom.status,
                language = activeRoom.language,
                roomUrl = TwitchPlaybackAdapter.officialChannelUrl(channelLogin),
            )
        )
    }

    var forceWebPageFallback by remember(channelLogin) { mutableStateOf(false) }
    val playbackMode = remember(channelLogin, forceWebPageFallback) {
        twitchProvider.resolvePlaybackMode(channelLogin, webViewSupportsEmbed = !forceWebPageFallback)
    }

    var embedPlayState by remember(channelLogin, playbackMode) { mutableStateOf(TwitchEmbedPlayState.INITIALIZING) }
    var availableQualities by remember(channelLogin) { mutableStateOf<List<TwitchEmbedQuality>>(emptyList()) }
    var activeQualityGroup by remember(channelLogin) { mutableStateOf("auto") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var webLoadError by remember(channelLogin, playbackMode) { mutableStateOf<String?>(null) }
    var isFullscreen by remember { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customFullscreenCb by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    var selectedTab by remember { mutableStateOf(TwitchBottomTab.CHAT) }
    var relatedRooms by remember(channelLogin) { mutableStateOf<List<LiveRoom>>(emptyList()) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showFilterDialog by remember { mutableStateOf(false) }
    var showAiTranslateWarning by remember { mutableStateOf(false) }

    val followedAnchors by twitchRepository.followedAnchors.collectAsState()
    val isFollowed = remember(followedAnchors, channelLogin) {
        followedAnchors.any { it.platform == LivePlatform.TWITCH && it.roomId.equals(channelLogin, ignoreCase = true) }
    }

    val aiTranslateEnabled by preferences.twitchChatAiTranslateEnabled.collectAsState()
    val chatClient = remember(twitchProvider) { twitchProvider.createTwitchChatClient() }
    val chatConnState by chatClient.connectionState.collectAsState()
    val chatMessages = remember(channelLogin) { mutableStateListOf<TwitchChatMessage>() }
    var chatScrollPaused by remember { mutableStateOf(false) }
    var keywordFilterText by remember { mutableStateOf("") }
    val chatListState = rememberLazyListState()

    // Keep screen on + audio focus handoff (pause music on enter, restore only if it was playing!)
    DisposableEffect(Unit) {
        onEnterLivePlayback()
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            chatClient.stop()
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                onPause()
                destroy()
            }
            webViewRef = null
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            onExitLivePlayback()
        }
    }

    // Apply landscape / portrait orientation toggle
    LaunchedEffect(isFullscreen) {
        activity?.requestedOrientation = if (isFullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Load fresh room details, verify live status, record watch history, and load related rooms
    LaunchedEffect(channelLogin) {
        twitchRepository.ensureLocalLoaded()
        if (twitchProvider.apiService.isConfigured) {
            runCatching { twitchRepository.getRoomDetail(channelLogin) }
                .onSuccess { fresh ->
                    detail = fresh
                    twitchRepository.recordWatchHistory(fresh)
                    if (!fresh.status.isLive && fresh.status == LiveRoomStatus.OFFLINE) {
                        embedPlayState = TwitchEmbedPlayState.OFFLINE
                    }
                    if (fresh.areaId.isNotBlank()) {
                        runCatching { twitchRepository.getCategoryRooms(fresh.areaId, fresh.areaId, page = 1) }
                            .onSuccess { page ->
                                relatedRooms = page.rooms.filterNot { it.roomId.equals(channelLogin, ignoreCase = true) }
                            }
                    }
                }
        } else {
            twitchRepository.recordWatchHistory(detail)
        }
    }

    // Connect official anonymous read-only Twitch IRC chat
    LaunchedEffect(channelLogin) {
        chatMessages.clear()
        chatClient.aiTranslateEnabled = aiTranslateEnabled
        chatClient.startChannel(channelLogin)
        chatClient.twitchMessages.collect { incoming ->
            val existingIdx = chatMessages.indexOfFirst { it.id == incoming.id }
            if (existingIdx >= 0) {
                chatMessages[existingIdx] = incoming
            } else {
                chatMessages.add(incoming)
                if (chatMessages.size > 200) {
                    chatMessages.removeAt(0)
                }
                if (!chatScrollPaused && selectedTab == TwitchBottomTab.CHAT) {
                    runCatching { chatListState.scrollToItem((chatMessages.size - 1).coerceAtLeast(0)) }
                }
            }
        }
    }

    LaunchedEffect(aiTranslateEnabled) {
        chatClient.aiTranslateEnabled = aiTranslateEnabled
    }

    // Poll TRUE Twitch JS Embed playback state & qualities (never mistakes HTTP 200 for live playback!)
    LaunchedEffect(playbackMode, channelLogin) {
        if (playbackMode !is LivePlaybackMode.OfficialEmbed) return@LaunchedEffect
        while (isActive) {
            delay(1_500L)
            val wv = webViewRef ?: continue
            wv.post {
                runCatching {
                    wv.evaluateJavascript("window.mikuTwitchControl ? window.mikuTwitchControl.getState() : ''") { raw ->
                        val decoded = decodeEmbedJson(raw)
                        if (decoded.isBlank()) return@evaluateJavascript
                        runCatching {
                            val obj = json.parseToJsonElement(decoded).jsonObject
                            val playing = obj["playing"]?.jsonPrimitive?.booleanOrNull == true
                            val ready = obj["ready"]?.jsonPrimitive?.booleanOrNull == true
                            val offline = obj["offline"]?.jsonPrimitive?.booleanOrNull == true
                            val ended = obj["ended"]?.jsonPrimitive?.booleanOrNull == true
                            val err = obj["error"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            embedPlayState = when {
                                err.isNotBlank() -> TwitchEmbedPlayState.ERROR
                                ended -> TwitchEmbedPlayState.ENDED
                                offline -> TwitchEmbedPlayState.OFFLINE
                                playing -> TwitchEmbedPlayState.PLAYING
                                ready -> TwitchEmbedPlayState.READY_WAITING_PLAY
                                else -> TwitchEmbedPlayState.INITIALIZING
                            }
                            activeQualityGroup = obj["currentQuality"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "auto" }
                            val qArr = obj["qualities"]?.jsonArray.orEmpty()
                            val parsedQ = qArr.mapNotNull { el ->
                                val qObj = el.jsonObject
                                val g = qObj["group"]?.jsonPrimitive?.contentOrNull.orEmpty()
                                val n = qObj["name"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { g }
                                if (g.isNotBlank()) TwitchEmbedQuality(g, n) else null
                            }
                            if (parsedQ.isNotEmpty()) availableQualities = parsedQ
                        }
                    }
                }
            }
        }
    }

    BackHandler {
        when {
            customFullscreenView != null -> {
                customFullscreenCb?.onCustomViewHidden()
                customFullscreenView = null
                customFullscreenCb = null
            }
            isFullscreen -> isFullscreen = false
            else -> onBack()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas)
            .then(if (!isFullscreen) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier),
    ) {
        // 1. Video Player Viewport (Official Twitch Interactive Embed or Official Mobile Web Fallback)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isFullscreen) Modifier.fillMaxSize() else Modifier.aspectRatio(16f / 9f))
                .background(Color(0xFF0E0E10)),
        ) {
            val targetUrl = when (playbackMode) {
                is LivePlaybackMode.OfficialEmbed -> playbackMode.embedUrl
                is LivePlaybackMode.OfficialWebPage -> playbackMode.officialChannelUrl
                is LivePlaybackMode.NativeStream -> TwitchPlaybackAdapter.officialMobileChannelUrl(channelLogin)
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewRef = this
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            mediaPlaybackRequiresUserGesture = false
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                customFullscreenView = view
                                customFullscreenCb = callback
                                isFullscreen = true
                            }

                            override fun onHideCustomView() {
                                customFullscreenView = null
                                customFullscreenCb = null
                                isFullscreen = false
                            }

                            override fun onPermissionRequest(request: PermissionRequest?) {
                                val req = request ?: return
                                val allowed = req.resources.filter { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }.toTypedArray()
                                if (allowed.isNotEmpty()) {
                                    req.grant(allowed)
                                } else {
                                    req.deny()
                                }
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                                handler?.cancel()
                                webLoadError = "SSL 证书校验失败，已拒绝不安全连接"
                                embedPlayState = TwitchEmbedPlayState.ERROR
                            }

                            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                                if (request?.isForMainFrame == true) {
                                    webLoadError = error?.description?.toString()?.take(80) ?: "网络连接失败"
                                    embedPlayState = TwitchEmbedPlayState.ERROR
                                }
                            }
                        }
                        tag = targetUrl
                        loadUrl(targetUrl)
                    }
                },
                update = { wv ->
                    if (wv.tag != targetUrl) {
                        wv.tag = targetUrl
                        webLoadError = null
                        wv.loadUrl(targetUrl)
                    }
                },
            )

            // Non-intrusive top-left back & top-right quality / fullscreen / reload controls (never blocks official Twitch bottom controls!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlayerOverlayIcon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") {
                        if (isFullscreen) isFullscreen = false else onBack()
                    }
                    // Truthful live state pill
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.58f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = when (playbackMode) {
                                is LivePlaybackMode.OfficialEmbed -> embedPlayState.labelZh
                                is LivePlaybackMode.OfficialWebPage -> "官方网页模式"
                                is LivePlaybackMode.NativeStream -> "原生流"
                            },
                            fontSize = 10.5.sp,
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (availableQualities.isNotEmpty() && playbackMode is LivePlaybackMode.OfficialEmbed) {
                        PlayerOverlayIcon(Icons.Outlined.HighQuality, "清晰度") { showQualityDialog = true }
                    }
                    PlayerOverlayIcon(Icons.Outlined.Refresh, "重新加载") {
                        webLoadError = null
                        webViewRef?.reload()
                    }
                    PlayerOverlayIcon(if (isFullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen, "全屏切换") {
                        isFullscreen = !isFullscreen
                    }
                }
            }

            // Network / Embed error overlay with Official Web & Custom Tabs fallbacks
            val err = webLoadError
            if (!err.isNullOrBlank()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black.copy(alpha = 0.82f))
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("播放连接遇到问题：$err", fontSize = 12.5.sp, color = Color.White)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            webLoadError = null
                            webViewRef?.reload()
                        }) { Text("重试", color = twitchPurple, fontWeight = FontWeight.Bold) }
                        if (!forceWebPageFallback) {
                            TextButton(onClick = { forceWebPageFallback = true }) {
                                Text("切官方网页", color = Color.White)
                            }
                        }
                        TextButton(onClick = { CustomTabsHelper.openUrl(context, detail.roomUrl) }) {
                            Text("Custom Tabs", color = Color.White)
                        }
                    }
                }
            }
        }

        // 2. Middle Anchor Metadata + Local Follow Bar (hidden in fullscreen)
        if (!isFullscreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bgSurface)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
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
                    if (detail.anchorAvatar.isNotBlank()) {
                        AsyncImage(
                            model = detail.anchorAvatar,
                            contentDescription = detail.anchorName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                        )
                    } else {
                        Text(detail.anchorName.take(1).uppercase(), fontWeight = FontWeight.Bold, color = twitchPurple)
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = detail.title.ifBlank { detail.anchorName },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val metaLine = buildList {
                        add(detail.anchorName)
                        if (detail.areaName.isNotBlank()) add(detail.areaName)
                        detail.viewerCount?.takeIf { it > 0L }?.let { add("${formatLivePopularity(it)}人观看") }
                        TwitchLanguageFilter.displayBadge(detail.language).takeIf { it.isNotBlank() }?.let { add(it) }
                    }.joinToString(" · ")
                    Text(metaLine, fontSize = 11.5.sp, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                // Local Follow Button (guest-friendly SQLite persistence!)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (isFollowed) palette.bgElevated else twitchPurple)
                        .clickable {
                            scope.launch {
                                val nowFollowed = twitchRepository.toggleLocalFollow(detail)
                                Toast.makeText(context, if (nowFollowed) "已本地关注 ${detail.anchorName}" else "已取消本地关注", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = if (isFollowed) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = null,
                        tint = if (isFollowed) twitchPurple else Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = if (isFollowed) "已关注" else "关注",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isFollowed) palette.textPrimary else Color.White,
                    )
                }

                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = "分享直播间",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(20.dp).clickable {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "${detail.anchorName} 正在 Twitch 直播：${detail.title}\n${detail.roomUrl}")
                        }
                        runCatching { context.startActivity(Intent.createChooser(intent, "分享 Twitch 直播间")) }
                    },
                )
            }

            // 3. Bottom Tab Selector: 聊天 | 主播资料 | 相关推荐
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bgSurface)
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    TwitchBottomTab.entries.forEach { tab ->
                        val active = tab == selectedTab
                        Text(
                            text = tab.label,
                            fontSize = 13.5.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) twitchPurple else palette.textSecondary,
                            modifier = Modifier
                                .clickable { selectedTab = tab }
                                .padding(vertical = 6.dp),
                        )
                    }
                }
                if (selectedTab == TwitchBottomTab.CHAT) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (chatScrollPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                            contentDescription = if (chatScrollPaused) "恢复滚动" else "暂停滚动",
                            tint = if (chatScrollPaused) twitchPurple else palette.textMuted,
                            modifier = Modifier.size(18.dp).clickable { chatScrollPaused = !chatScrollPaused },
                        )
                        Icon(
                            imageVector = Icons.Outlined.FilterAlt,
                            contentDescription = "关键词过滤",
                            tint = if (keywordFilterText.isNotBlank()) twitchPurple else palette.textMuted,
                            modifier = Modifier.size(18.dp).clickable { showFilterDialog = true },
                        )
                        Icon(
                            imageVector = Icons.Outlined.Translate,
                            contentDescription = "AI 实时翻译",
                            tint = if (aiTranslateEnabled) twitchPurple else palette.textMuted,
                            modifier = Modifier.size(18.dp).clickable {
                                if (aiTranslateEnabled) {
                                    preferences.setTwitchChatAiTranslateEnabled(false)
                                    Toast.makeText(context, "已关闭 AI 弹幕翻译", Toast.LENGTH_SHORT).show()
                                } else {
                                    showAiTranslateWarning = true
                                }
                            },
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = palette.divider)

            // 4. Bottom Tab Body
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                when (selectedTab) {
                    TwitchBottomTab.CHAT -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Chat connection badge
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "公开聊天室（匿名只读）· ${chatConnState.labelZh}",
                                    fontSize = 11.sp,
                                    color = palette.textMuted,
                                )
                                if (aiTranslateEnabled) {
                                    Text("AI 翻译已开启", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = twitchPurple)
                                }
                            }
                            LazyColumn(
                                state = chatListState,
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                items(chatMessages, key = { it.id }) { msg ->
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Text(
                                                text = msg.userName,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(msg.colorRgb),
                                                maxLines = 1,
                                            )
                                            Text(
                                                text = msg.text,
                                                fontSize = 12.8.sp,
                                                color = palette.textPrimary,
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (msg.translatedText.isNotBlank()) {
                                            Text(
                                                text = "译：${msg.translatedText}",
                                                fontSize = 11.5.sp,
                                                color = twitchPurple,
                                                modifier = Modifier.padding(start = 6.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            // Guest read-only chat notice bar
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(palette.bgSurface)
                                    .clickable {
                                        Toast.makeText(context, "发言需要 Twitch 官方账号授权，当前为免登录游客只读模式", Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("游客只读聊天模式（发送消息需登录 Twitch）", fontSize = 12.sp, color = palette.textMuted)
                                Text(
                                    text = "网页版打开",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = twitchPurple,
                                    modifier = Modifier.clickable { onOpenInAppBrowser(detail.roomUrl, detail.anchorName) },
                                )
                            }
                        }
                    }

                    TwitchBottomTab.PROFILE -> {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text("主播简介", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                            Text(
                                text = detail.description.ifBlank { "主播暂未填写公开简介。" },
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = palette.textSecondary,
                            )
                            Text("频道 ID：${detail.channelLogin}", fontSize = 12.5.sp, color = palette.textMuted)
                            Text("当前分类：${detail.areaName.ifBlank { "未分类" }}", fontSize = 12.5.sp, color = palette.textMuted)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TextButton(onClick = { onOpenInAppBrowser(detail.roomUrl, detail.anchorName) }) {
                                    Icon(Icons.Outlined.Language, contentDescription = null, tint = twitchPurple, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("在内置浏览器打开", color = twitchPurple)
                                }
                                TextButton(onClick = { CustomTabsHelper.openUrl(context, detail.roomUrl) }) {
                                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Custom Tabs 兜底", color = palette.textSecondary)
                                }
                            }
                        }
                    }

                    TwitchBottomTab.RELATED -> {
                        if (relatedRooms.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("暂无同分区相关直播", fontSize = 13.sp, color = palette.textMuted)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(relatedRooms.chunked(2)) { pair ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        pair.forEach { rel ->
                                            LiveRoomCard(
                                                room = rel,
                                                onClick = { activeRoom = rel },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Official Quality Selection Dialog (calls Twitch.Player.setQuality)
    if (showQualityDialog) {
        AlertDialog(
            onDismissRequest = { showQualityDialog = false },
            containerColor = palette.bgSurface,
            title = { Text("切换画质（官方清晰度接口）", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    availableQualities.forEach { q ->
                        val active = q.group.equals(activeQualityGroup, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) twitchPurple.copy(alpha = 0.14f) else palette.bgElevated)
                                .clickable {
                                    val escaped = q.group.replace("'", "")
                                    webViewRef?.evaluateJavascript("window.mikuTwitchControl && window.mikuTwitchControl.setQuality('$escaped')", null)
                                    activeQualityGroup = q.group
                                    showQualityDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = q.name,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) twitchPurple else palette.textPrimary,
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showQualityDialog = false }) { Text("关闭", color = palette.textSecondary) } },
        )
    }

    // Chat Keyword Filter Dialog
    if (showFilterDialog) {
        var input by remember { mutableStateOf(keywordFilterText) }
        AlertDialog(
            onDismissRequest = { showFilterDialog = false },
            containerColor = palette.bgSurface,
            title = { Text("聊天关键词屏蔽", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("用逗号分隔要屏蔽的词") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = { TextButton(onClick = { showFilterDialog = false }) { Text("取消", color = palette.textSecondary) } },
            confirmButton = {
                TextButton(onClick = {
                    keywordFilterText = input.trim()
                    chatClient.blockedKeywords = input.split(',', '，').map { it.trim() }.filter { it.isNotBlank() }.toSet()
                    showFilterDialog = false
                }) { Text("应用", color = twitchPurple, fontWeight = FontWeight.Bold) }
            },
        )
    }

    // Opt-in AI Real-Time Translation Warning Dialog (OFF by default, explicit cost disclosure!)
    if (showAiTranslateWarning) {
        AlertDialog(
            onDismissRequest = { showAiTranslateWarning = false },
            containerColor = palette.bgSurface,
            title = { Text("开启 AI 聊天实时翻译", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                Text(
                    text = "开启后，英语、日语、韩语公开聊天消息将调用你已配置的 DeepSeek / AI 接口翻译为中文。\n\n• 会产生额外网络请求与 AI Token 费用\n• 热门直播间刷屏较快时消耗可能上升\n• 随时可点击翻译图标关闭",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = palette.textSecondary,
                )
            },
            dismissButton = { TextButton(onClick = { showAiTranslateWarning = false }) { Text("保持关闭", color = palette.textSecondary) } },
            confirmButton = {
                TextButton(onClick = {
                    preferences.setTwitchChatAiTranslateEnabled(true)
                    showAiTranslateWarning = false
                }) { Text("确认开启", color = twitchPurple, fontWeight = FontWeight.Bold) }
            },
        )
    }
}

@Composable
private fun PlayerOverlayIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = desc, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

private fun decodeEmbedJson(raw: String?): String {
    if (raw.isNullOrBlank() || raw == "null") return ""
    val unquoted = if (raw.length >= 2 && raw.startsWith("\"") && raw.endsWith("\"")) {
        raw.substring(1, raw.length - 1)
    } else raw
    return unquoted.replace("\\\"", "\"").replace("\\\\", "\\")
}
