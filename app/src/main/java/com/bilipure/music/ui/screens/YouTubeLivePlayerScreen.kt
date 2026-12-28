package com.bilipure.music.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.View
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import com.bilipure.music.core.live.LiveRepository
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.live.LiveRoomDetail
import com.bilipure.music.core.video.youtube.YouTubeAuthManager
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlinx.coroutines.launch

/**
 * YouTube Live Room Screen:
 * - Official YouTube Embedded Live Player (`youtube.com/embed/{id}`) inside Chromium WebView
 * - Automatically shares logged-in YouTube Cookie session from [YouTubeAuthManager]
 * - Supports fullscreen video playback, local anchor follow, watch history, and full web live chat toggle
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeLivePlayerScreen(
    initialRoom: LiveRoom,
    youTubeLiveRepository: LiveRepository,
    onOpenInAppBrowser: (url: String, title: String) -> Unit,
    onEnterLivePlayback: () -> Unit,
    onExitLivePlayback: () -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activity = remember(context) { context.findYtLiveActivity() }
    val ytRed = Color(0xFFFF0000)

    var roomDetail by remember(initialRoom.roomId) {
        mutableStateOf(
            LiveRoomDetail(
                platform = initialRoom.platform,
                roomId = initialRoom.roomId,
                title = initialRoom.title,
                coverUrl = initialRoom.coverUrl,
                anchorName = initialRoom.anchorName,
                anchorAvatar = initialRoom.anchorAvatar,
                areaName = "YouTube Live",
                popularity = initialRoom.popularity,
                status = initialRoom.status,
                roomUrl = "https://www.youtube.com/watch?v=${initialRoom.roomId}",
            )
        )
    }
    var showLoginDialog by remember { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val followedAnchors by youTubeLiveRepository.followedAnchors.collectAsState()
    val isFollowed = followedAnchors.any { it.roomId == initialRoom.roomId }
    val ytAccount by YouTubeAuthManager.account.collectAsState()

    val latestEnter by rememberUpdatedState(onEnterLivePlayback)
    val latestExit by rememberUpdatedState(onExitLivePlayback)

    DisposableEffect(Unit) {
        latestEnter()
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            customViewCallback?.onCustomViewHidden()
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            latestExit()
        }
    }

    LaunchedEffect(initialRoom.roomId) {
        youTubeLiveRepository.ensureLocalLoaded()
        runCatching { YouTubeAuthManager.refreshAccountState() }
        runCatching { youTubeLiveRepository.getRoomDetail(initialRoom.roomId) }.onSuccess { detail ->
            roomDetail = detail.copy(
                title = detail.title.ifBlank { initialRoom.title }.ifBlank { "YouTube Live" },
                anchorName = detail.anchorName.ifBlank { initialRoom.anchorName }.ifBlank { "YouTube 主播" },
                anchorAvatar = detail.anchorAvatar.ifBlank { initialRoom.anchorAvatar },
                coverUrl = detail.coverUrl.ifBlank { initialRoom.coverUrl },
                popularity = if (detail.popularity > 0L) detail.popularity else initialRoom.popularity,
            )
        }
        runCatching { youTubeLiveRepository.recordWatchHistory(roomDetail) }
    }

    BackHandler {
        if (customFullscreenView != null) {
            customViewCallback?.onCustomViewHidden()
            customFullscreenView = null
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            onBack()
        }
    }

    val mobileWatchUrl = "https://m.youtube.com/watch?v=${initialRoom.roomId}"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.feedPageBg)
            .navigationBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top minimal dark bar above player (Back + Anchor + Local Follow + YouTube Login)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = Color.White,
                        modifier = Modifier
                            .size(24.dp)
                            .clickable(onClick = onBack),
                    )
                    Text(
                        text = roomDetail.anchorName.ifBlank { "YouTube Live" },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (isFollowed) Color.White.copy(alpha = 0.16f) else ytRed)
                            .clickable {
                                scope.launch {
                                    val nowFollowed = youTubeLiveRepository.toggleLocalFollow(roomDetail)
                                    Toast.makeText(
                                        context,
                                        if (nowFollowed) "已加入本地关注" else "已取消关注",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = if (isFollowed) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = null,
                            tint = if (isFollowed) ytRed else Color.White,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = if (isFollowed) "已关注" else "关注",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (ytAccount.isLoggedIn) Color.White.copy(alpha = 0.16f) else ytRed)
                            .clickable {
                                if (ytAccount.isLoggedIn) {
                                    YouTubeAuthManager.logout()
                                    Toast.makeText(context, "已退出 YouTube 账号", Toast.LENGTH_SHORT).show()
                                } else {
                                    showLoginDialog = true
                                }
                            }
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = if (ytAccount.isLoggedIn) "${ytAccount.displayName.take(6)} · 退出" else "登录",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
            }

            // Real HTTPS YouTube Mobile Watch Page (zero Error 153 / 150, shares logged-in session + live chat!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.Black),
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(android.graphics.Color.BLACK)
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.userAgentString = settings.userAgentString
                                .replace("; wv", "")
                                .replace("Version/4.0 ", "")
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    // Hide redundant mobile YouTube top header bar so our MikuMiku header stays clean
                                    view?.evaluateJavascript(
                                        """
                                        (function(){
                                          var s = document.getElementById('miku-yt-clean') || document.createElement('style');
                                          s.id = 'miku-yt-clean';
                                          s.textContent = 'ytm-mobile-topbar-renderer, .mobile-topbar-header { display: none !important; } .page-container { padding-top: 0 !important; }';
                                          document.head && document.head.appendChild(s);
                                        })();
                                        """.trimIndent(),
                                        null,
                                    )
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                    customFullscreenView = view
                                    customViewCallback = callback
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                }
                                override fun onHideCustomView() {
                                    customFullscreenView = null
                                    customViewCallback = null
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                }
                            }
                            loadUrl(mobileWatchUrl)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Fullscreen video overlay when user taps YouTube's fullscreen icon
        customFullscreenView?.let { fsView ->
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        (fsView.parent as? android.view.ViewGroup)?.removeView(fsView)
                        addView(fsView)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    if (showLoginDialog) {
        YouTubeLoginDialog(
            onDismiss = { showLoginDialog = false },
            onLoginSuccess = { showLoginDialog = false },
        )
    }
}

private tailrec fun Context.findYtLiveActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findYtLiveActivity()
    else -> null
}
