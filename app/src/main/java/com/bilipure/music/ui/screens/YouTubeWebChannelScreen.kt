package com.bilipure.music.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.MutableContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.bilipure.music.core.video.youtube.YouTubeAuthManager
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import java.io.ByteArrayInputStream
import kotlinx.coroutines.launch

private const val YOUTUBE_MOBILE_HOME_URL = "https://m.youtube.com/"

/**
 * Reusable cached WebView pool for the full-bleed YouTube Web Channel:
 * - Instant 0ms re-entry with preserved SPA state & scroll position
 * - Proven mobile-native viewport settings (`useWideViewPort = false`, `loadWithOverviewMode = false`,
 *   `textZoom = 100`, native Android WebView UA) so m.youtube.com renders its clean app-like 16:9
 *   watch layout and full-width recommendation cards without squashing or tablet breakpoints
 * - Uses MutableContextWrapper so Activity is never leaked across lifecycle changes
 */
object YouTubeWebChannelPool {
    private var cachedWebView: WebView? = null
    private var contextWrapper: MutableContextWrapper? = null
    private var hasLoadedOnce: Boolean = false

    @SuppressLint("SetJavaScriptEnabled")
    fun acquire(activityContext: Context): Pair<WebView, Boolean> {
        val existing = cachedWebView
        if (existing != null) {
            contextWrapper?.baseContext = activityContext
            (existing.parent as? ViewGroup)?.removeView(existing)
            existing.onResume()
            existing.resumeTimers()
            return existing to hasLoadedOnce
        }

        val wrapper = MutableContextWrapper(activityContext)
        contextWrapper = wrapper
        val wv = WebView(wrapper).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setBackgroundColor(android.graphics.Color.parseColor("#0F0F0F"))
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false

            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(this, true)

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                cacheMode = WebSettings.LOAD_DEFAULT
                mediaPlaybackRequiresUserGesture = false
                // Match proven native-app-like m.youtube.com layout (exact phone width, zero 16:9 squash)
                useWideViewPort = false
                loadWithOverviewMode = false
                textZoom = 100
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
            }
        }
        cachedWebView = wv
        return wv to false
    }

    fun markLoaded() {
        hasLoadedOnce = true
    }

    fun park(appContext: Context) {
        val wv = cachedWebView ?: return
        runCatching {
            wv.evaluateJavascript(
                "(function(){document.querySelectorAll('video,audio').forEach(function(m){try{m.pause();}catch(e){}});})();",
                null,
            )
            wv.onPause()
            (wv.parent as? ViewGroup)?.removeView(wv)
            contextWrapper?.baseContext = appContext.applicationContext
        }
    }

    fun release() {
        val wv = cachedWebView ?: return
        cachedWebView = null
        contextWrapper = null
        hasLoadedOnce = false
        runCatching {
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.destroy()
        }
    }
}

/**
 * Pure ad/tracker hosts & paths blocked at WebView network layer for faster YouTube mobile browsing.
 * Leaves googlevideo.com, youtubei, and BotGuard endpoints untouched so playback never breaks.
 */
private fun shouldBlockYouTubeRequest(url: String): Boolean {
    val lower = url.lowercase()
    return lower.contains("doubleclick.net") ||
        lower.contains("googlesyndication.com") ||
        lower.contains("googleadservices.com") ||
        lower.contains("pagead2.") ||
        lower.contains("youtube.com/pagead/") ||
        lower.contains("youtube.com/api/stats/ads") ||
        lower.contains("youtube.com/ptracking") ||
        lower.contains("youtube.com/pcs/activeview")
}

private fun buildYouTubeOptimizationScript(): String = """
(function() {
  var host = (window.location.hostname || '').toLowerCase();
  if (host !== 'youtube.com' && !host.endsWith('.youtube.com')) return;
  var root = document.head || document.documentElement;
  if (!root) return;

  var styleId = 'miku-yt-web-opt';
  var style = document.getElementById(styleId);
  if (!style) {
    style = document.createElement('style');
    style.id = styleId;
    root.appendChild(style);
  }
  style.textContent = [
    '* { -webkit-tap-highlight-color: transparent !important; }',
    'html, body { overscroll-behavior-y: contain !important; -webkit-overflow-scrolling: touch !important; }',
    /* Cleanly hide "Open App" links & app-upsell banners by href/renderer */
    "a[href^='intent:'][href*='com.google.android.youtube'], a[href^='vnd.youtube:'], a[href*='mweb_c3_open_app'], a[href*='mweb_to_native_app'] { display: none !important; }",
    'ytm-promoted-sparkles-web-renderer, ytm-promoted-video-renderer, ytm-companion-ad-renderer, ytm-ad-slot-renderer, ytm-mealbar-promo-renderer, ytm-statement-banner-renderer, ytm-upsell-dialog-renderer, #app-install-banner, .open-in-app-banner { display: none !important; }',
    /* Native-styled Explore drawer navigation menu */
    '#miku-yt-explore-nav { width: 100%; padding: 8px 0 12px 0; box-sizing: border-box; text-align: left; }',
    '#miku-yt-explore-nav .miku-nav-sec { font-size: 12px; font-weight: 600; color: rgba(255,255,255,0.52); padding: 10px 20px 6px 20px; letter-spacing: 0.4px; }',
    '#miku-yt-explore-nav .miku-nav-item { display: flex; align-items: center; gap: 18px; padding: 12px 20px; color: #f1f1f1; text-decoration: none; font-size: 15px; font-weight: 500; border-radius: 10px; margin: 1px 8px; }',
    '#miku-yt-explore-nav .miku-nav-item:active { background: rgba(255,255,255,0.12); }',
    '#miku-yt-explore-nav .miku-nav-ico { width: 22px; height: 22px; display: inline-flex; align-items: center; justify-content: center; font-size: 17px; flex-shrink: 0; }',
    '#miku-yt-explore-nav .miku-nav-div { height: 1px; background: rgba(255,255,255,0.10); margin: 8px 16px; }'
  ].join('\n');

  /* Persist 4K / highest HD preference in YouTube player localStorage */
  try {
    var now = Date.now();
    localStorage.setItem('yt-player-quality', JSON.stringify({
      data: JSON.stringify({ quality: 2160, previousQuality: 2160 }),
      expiration: now + 30 * 86400 * 1000,
      creation: now
    }));
  } catch (e) {}

  /* Auto-upgrade playback quality to highest available (4K -> 2K -> 1080p60/1080p -> 720p) once per video */
  var ensureHdQuality = function() {
    try {
      var player = document.getElementById('movie_player');
      if (!player || typeof player.getAvailableQualityLevels !== 'function') return;
      var vData = typeof player.getVideoData === 'function' ? player.getVideoData() : null;
      var vid = (vData && vData.video_id) ? vData.video_id : location.href;
      if (window.__mikuLastHdVid === vid) return;
      var levels = player.getAvailableQualityLevels();
      if (!levels || !levels.length) return;
      var preferred = ['highres', 'hd2160', 'hd1440', 'hd1080', 'hd720', 'large'];
      var target = null;
      for (var i = 0; i < preferred.length; i++) {
        if (levels.indexOf(preferred[i]) !== -1) {
          target = preferred[i];
          break;
        }
      }
      if (!target) target = levels[0];
      if (target && target !== 'auto') {
        if (typeof player.setPlaybackQualityRange === 'function') {
          player.setPlaybackQualityRange(target, target);
        }
        if (typeof player.setPlaybackQuality === 'function') {
          player.setPlaybackQuality(target);
        }
        window.__mikuLastHdVid = vid;
      }
    } catch (e) {}
  };

  if (!window.__mikuYtOptInstalled) {
    window.__mikuYtOptInstalled = true;
    var populateExploreDrawer = function() {
      try {
        if (document.getElementById('miku-yt-explore-nav')) return;
        var privacyLink = document.querySelector('a[href*="policies.google.com/privacy"], a[href*="/t/terms"]');
        if (!privacyLink) return;
        var footerRow = privacyLink.parentElement;
        if (!footerRow || !footerRow.parentElement) return;
        /* Only populate if the drawer is actually empty (fewer than 4 nav links inside) */
        var container = footerRow.parentElement;
        if (container.querySelectorAll('a[href^="/"]').length >= 4) return;

        var nav = document.createElement('div');
        nav.id = 'miku-yt-explore-nav';
        var sections = [
          {
            title: '常用',
            items: [
              { icon: '🏠', label: '首页', url: 'https://m.youtube.com/' },
              { icon: '⚡', label: 'Shorts', url: 'https://m.youtube.com/shorts' },
              { icon: '📺', label: '订阅内容', url: 'https://m.youtube.com/feed/subscriptions' },
              { icon: '🕒', label: '历史记录', url: 'https://m.youtube.com/feed/history' }
            ]
          },
          {
            title: '探索频道',
            items: [
              { icon: '🔥', label: '时下流行', url: 'https://m.youtube.com/feed/trending' },
              { icon: '🎵', label: '音乐', url: 'https://m.youtube.com/channel/UC-9-kyTW8ZkZNDHQJ6FgpwQ' },
              { icon: '📡', label: '直播', url: 'https://m.youtube.com/channel/UC4R8DWoMoI7CAwX8_LjQHig' },
              { icon: '🎮', label: '游戏', url: 'https://m.youtube.com/gaming' },
              { icon: '📰', label: '新闻', url: 'https://m.youtube.com/channel/UCYfdidRxbB8Qhf0Nx7ioOYw' },
              { icon: '⚽', label: '体育', url: 'https://m.youtube.com/channel/UCEgdi0XIXXZ-qJOFPf4JSKw' },
              { icon: '🎙️', label: '播客', url: 'https://m.youtube.com/podcasts' },
              { icon: '🎓', label: '学习', url: 'https://m.youtube.com/channel/UCtFRv9O2AHqOZjjynzrv-xg' }
            ]
          }
        ];

        sections.forEach(function(sec, sIdx) {
          if (sIdx > 0) {
            var div = document.createElement('div');
            div.className = 'miku-nav-div';
            nav.appendChild(div);
          }
          var heading = document.createElement('div');
          heading.className = 'miku-nav-sec';
          heading.textContent = sec.title;
          nav.appendChild(heading);

          sec.items.forEach(function(item) {
            var a = document.createElement('a');
            a.className = 'miku-nav-item';
            a.href = item.url;
            var ico = document.createElement('span');
            ico.className = 'miku-nav-ico';
            ico.textContent = item.icon;
            var txt = document.createElement('span');
            txt.textContent = item.label;
            a.appendChild(ico);
            a.appendChild(txt);
            nav.appendChild(a);
          });
        });

        var bottomDiv = document.createElement('div');
        bottomDiv.className = 'miku-nav-div';
        nav.appendChild(bottomDiv);

        container.insertBefore(nav, footerRow);
      } catch (e) {}
    };
    populateExploreDrawer();
    ensureHdQuality();

    window.addEventListener('yt-navigate-finish', function() {
      window.__mikuLastHdVid = null;
      setTimeout(populateExploreDrawer, 200);
      setTimeout(ensureHdQuality, 400);
      setTimeout(ensureHdQuality, 1400);
    });
    document.addEventListener('play', function(ev) {
      if (ev && ev.target && ev.target.tagName === 'VIDEO') {
        setTimeout(ensureHdQuality, 250);
      }
    }, true);
    document.addEventListener('loadedmetadata', function(ev) {
      if (ev && ev.target && ev.target.tagName === 'VIDEO') {
        setTimeout(ensureHdQuality, 250);
      }
    }, true);

    var observer = new MutationObserver(populateExploreDrawer);
    if (document.body) {
      observer.observe(document.body, { childList: true, subtree: true });
    }
  } else {
    ensureHdQuality();
  }
})();
""".trimIndent()

private fun isYouTubeRootHomeUrl(rawUrl: String?): Boolean {
    if (rawUrl.isNullOrBlank()) return true
    val uri = runCatching { android.net.Uri.parse(rawUrl) }.getOrNull() ?: return false
    val host = uri.host?.lowercase().orEmpty()
    val path = uri.path.orEmpty()
    return host.endsWith("youtube.com") && (path.isEmpty() || path == "/")
}

/**
 * Full-bleed native-adapted YouTube Mobile Web Channel Screen:
 * - Zero redundant custom top bar — dark #0F0F0F status & navigation bar framing
 * - Exact native phone viewport (`useWideViewPort = false`, `loadWithOverviewMode = false`, `textZoom = 100`)
 * - Real-time SPA back-stack tracking via `doUpdateVisitedHistory` + clean exit at YouTube Home
 * - Instant 0ms resume via [YouTubeWebChannelPool] + automatic renderer crash recovery
 * - Network-level ad/tracker blocking + "Open App" removal + auto-4K/1080p60 quality upgrade
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeWebChannelScreen(
    onPauseBackgroundMusic: () -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val activity = remember(context) { context.findYtChannelActivity() }
    val ytRed = Color(0xFFFF0000)

    val chromeBgColor = Color(0xFF0F0F0F)
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var isPullRefreshing by remember { mutableStateOf(false) }
    var pullProgress by remember { mutableStateOf(0f) }
    var pageError by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var canGoBackState by remember { mutableStateOf(false) }
    var lastBackAttemptUrl by remember { mutableStateOf("") }
    var lastBackAttemptMs by remember { mutableStateOf(0L) }
    var webViewGeneration by remember { mutableIntStateOf(0) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val latestPauseMusic by rememberUpdatedState(onPauseBackgroundMusic)

    fun setImmersiveFullscreen(enable: Boolean) {
        val window = activity?.window ?: return
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (enable) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    LaunchedEffect(customFullscreenView) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
    }

    LaunchedEffect(Unit) {
        latestPauseMusic()
        runCatching { YouTubeAuthManager.refreshAccountState() }
    }

    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            if (customFullscreenView != null) {
                customViewCallback?.onCustomViewHidden()
                customFullscreenView = null
                customViewCallback = null
                setImmersiveFullscreen(false)
            }
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.window?.let { win ->
                val controller = WindowCompat.getInsetsController(win, win.decorView)
                controller.isAppearanceLightStatusBars = !palette.isDark
                controller.isAppearanceLightNavigationBars = !palette.isDark
            }
            YouTubeWebChannelPool.park(context.applicationContext)
        }
    }

    BackHandler {
        val wv = webViewRef
        when {
            customFullscreenView != null -> {
                customViewCallback?.onCustomViewHidden()
                customFullscreenView = null
                customViewCallback = null
                setImmersiveFullscreen(false)
            }
            wv == null -> onBack()
            isYouTubeRootHomeUrl(wv.url) -> {
                onBack()
            }
            canGoBackState || wv.canGoBack() -> {
                val curUrl = wv.url.orEmpty()
                val now = SystemClock.elapsedRealtime()
                if (curUrl == lastBackAttemptUrl && (now - lastBackAttemptMs) < 1_800L) {
                    lastBackAttemptUrl = ""
                    onBack()
                } else {
                    lastBackAttemptUrl = curUrl
                    lastBackAttemptMs = now
                    wv.goBack()
                    wv.postDelayed({
                        canGoBackState = wv.canGoBack()
                        if (wv.url.orEmpty() == curUrl && isYouTubeRootHomeUrl(wv.url)) {
                            onBack()
                        }
                    }, 350L)
                }
            }
            else -> onBack()
        }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = (loadProgress / 100f).coerceIn(0f, 1f),
        animationSpec = tween(160),
        label = "ytWebProgress",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(chromeBgColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            androidx.compose.runtime.key(webViewGeneration) {
                AndroidView(
                    factory = { ctx ->
                        val (wv, alreadyLoaded) = YouTubeWebChannelPool.acquire(ctx)
                        webViewRef = wv
                        canGoBackState = wv.canGoBack()

                        wv.webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): WebResourceResponse? {
                                val reqUrl = request?.url?.toString() ?: return null
                                if (shouldBlockYouTubeRequest(reqUrl)) {
                                    return WebResourceResponse(
                                        "text/plain",
                                        "utf-8",
                                        ByteArrayInputStream(ByteArray(0)),
                                    )
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val uri = request?.url ?: return false
                                val scheme = uri.scheme?.lowercase().orEmpty()
                                if (scheme != "http" && scheme != "https") {
                                    return true
                                }
                                val host = uri.host?.lowercase().orEmpty()
                                if (host == "play.google.com" && uri.path.orEmpty().contains("youtube")) {
                                    return true
                                }
                                return false
                            }

                            override fun doUpdateVisitedHistory(
                                view: WebView?,
                                url: String?,
                                isReload: Boolean,
                            ) {
                                super.doUpdateVisitedHistory(view, url, isReload)
                                canGoBackState = view?.canGoBack() == true
                                view?.evaluateJavascript(buildYouTubeOptimizationScript(), null)
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                isLoading = true
                                pageError = null
                                canGoBackState = view?.canGoBack() == true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                isLoading = false
                                isPullRefreshing = false
                                pullProgress = 0f
                                canGoBackState = view?.canGoBack() == true
                                YouTubeWebChannelPool.markLoaded()
                                runCatching { CookieManager.getInstance().flush() }
                                view?.evaluateJavascript(buildYouTubeOptimizationScript(), null)
                                if (url != null && (url.contains("youtube.com") || url.contains("accounts.google.com"))) {
                                    scope.launch { runCatching { YouTubeAuthManager.refreshAccountState() } }
                                }
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                super.onReceivedError(view, request, error)
                                if (request?.isForMainFrame == true) {
                                    isLoading = false
                                    isPullRefreshing = false
                                    pullProgress = 0f
                                    pageError = "无法连接到 YouTube，请检查网络或代理状态"
                                }
                            }

                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?,
                            ): Boolean {
                                YouTubeWebChannelPool.release()
                                webViewRef = null
                                webViewGeneration += 1
                                return true
                            }
                        }

                        wv.webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                                if (newProgress >= 100) isLoading = false
                            }

                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                if (customFullscreenView != null) {
                                    callback?.onCustomViewHidden()
                                    return
                                }
                                customFullscreenView = view
                                customViewCallback = callback
                                setImmersiveFullscreen(true)
                            }

                            override fun onHideCustomView() {
                                customFullscreenView = null
                                customViewCallback = null
                                setImmersiveFullscreen(false)
                            }
                        }

                        if (!alreadyLoaded || wv.url.isNullOrBlank()) {
                            wv.loadUrl(YOUTUBE_MOBILE_HOME_URL)
                        } else {
                            wv.evaluateJavascript(buildYouTubeOptimizationScript(), null)
                        }

                        // Native pull-to-refresh container (active only when WebView is at scrollY == 0 & not on Shorts)
                        YouTubePullToRefreshHost(
                            context = ctx,
                            webView = wv,
                            canPull = {
                                !isPullRefreshing &&
                                    customFullscreenView == null &&
                                    wv.scrollY <= 0 &&
                                    !wv.url.orEmpty().contains("/shorts", ignoreCase = true)
                            },
                            onPullProgress = { p -> pullProgress = p },
                            onTriggerRefresh = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isPullRefreshing = true
                                pullProgress = 1f
                                pageError = null
                                wv.reload()
                                wv.postDelayed({
                                    if (isPullRefreshing) {
                                        isPullRefreshing = false
                                        pullProgress = 0f
                                    }
                                }, 4500L)
                            },
                        )
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Sleek YouTube-dark pull-to-refresh spinner pill
            if (pullProgress > 0.05f || isPullRefreshing) {
                val displayProgress = if (isPullRefreshing) 1f else pullProgress.coerceIn(0f, 1.25f)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .graphicsLayer {
                            translationY = (displayProgress * 54f - 18f) * density
                            alpha = displayProgress.coerceIn(0f, 1f)
                            val s = (0.75f + 0.25f * displayProgress.coerceAtMost(1f))
                            scaleX = s
                            scaleY = s
                        }
                        .size(40.dp)
                        .shadow(8.dp, androidx.compose.foundation.shape.CircleShape)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(Color(0xFF212121)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isPullRefreshing) {
                        CircularProgressIndicator(
                            color = ytRed,
                            strokeWidth = 2.6.dp,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "下拉刷新",
                            tint = if (pullProgress >= 1f) ytRed else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer { rotationZ = pullProgress * 260f },
                        )
                    }
                }
            }

            // Overlay 2dp YouTube-red progress bar at top edge (takes zero layout height)
            androidx.compose.animation.AnimatedVisibility(
                visible = isLoading && loadProgress in 1..99,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(240)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .height(2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress)
                        .height(2.dp)
                        .background(ytRed),
                )
            }

            // Friendly offline/network error overlay
            pageError?.let { errMsg ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(chromeBgColor)
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = ytRed.copy(alpha = 0.85f),
                        modifier = Modifier.size(44.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = errMsg,
                        fontSize = 14.sp,
                        color = Color.White,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .pressableScale(0.95f)
                            .clip(RoundedCornerShape(50))
                            .background(ytRed)
                            .clickable {
                                pageError = null
                                webViewRef?.loadUrl(YOUTUBE_MOBILE_HOME_URL)
                            }
                            .padding(horizontal = 22.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = "重新加载",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
            }
        }

        // Fullscreen landscape video overlay (truly edge-to-edge)
        customFullscreenView?.let { fsView ->
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        (fsView.parent as? ViewGroup)?.removeView(fsView)
                        addView(
                            fsView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            ),
                        )
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private tailrec fun Context.findYtChannelActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findYtChannelActivity()
    else -> null
}

/**
 * Lightweight native FrameLayout wrapper that adds Chrome-style pull-to-refresh to an Android WebView
 * without interfering with vertical Shorts swiping, horizontal chip scrolling, or video scrubbing.
 */
@SuppressLint("ViewConstructor")
private class YouTubePullToRefreshHost(
    context: Context,
    private val webView: WebView,
    private val canPull: () -> Boolean,
    private val onPullProgress: (Float) -> Unit,
    private val onTriggerRefresh: () -> Unit,
) : FrameLayout(context) {
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val triggerDistancePx = 76f * context.resources.displayMetrics.density
    private var startX = 0f
    private var startY = 0f
    private var isPulling = false
    private var latestProgress = 0f

    init {
        (webView.parent as? ViewGroup)?.removeView(webView)
        addView(
            webView,
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.x
                startY = ev.y
                isPulling = false
                latestProgress = 0f
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isPulling && canPull()) {
                    val dx = kotlin.math.abs(ev.x - startX)
                    val dy = ev.y - startY
                    if (dy > touchSlop * 1.5f && dy > dx * 1.6f) {
                        isPulling = true
                        return true
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isPulling = false
            }
        }
        return super.onInterceptTouchEvent(ev)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (!isPulling) return super.onTouchEvent(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val rawDy = (ev.y - startY).coerceAtLeast(0f)
                // Smooth rubber-band resistance
                val damped = (rawDy * 0.52f) / triggerDistancePx
                latestProgress = damped.coerceIn(0f, 1.35f)
                onPullProgress(latestProgress)
                return true
            }
            MotionEvent.ACTION_UP -> {
                val shouldRefresh = latestProgress >= 1f
                isPulling = false
                if (shouldRefresh) {
                    onTriggerRefresh()
                } else {
                    latestProgress = 0f
                    onPullProgress(0f)
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                isPulling = false
                latestProgress = 0f
                onPullProgress(0f)
                return true
            }
        }
        return super.onTouchEvent(ev)
    }
}
