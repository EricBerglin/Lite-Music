package com.bilipure.music.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.MutableContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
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
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale

private const val TWITCH_MOBILE_HOME_URL = "https://m.twitch.tv/"

/**
 * Reusable cached WebView pool for the full-bleed Twitch Web Channel:
 * - Instant 0ms re-entry with preserved SPA state & scroll position
 * - Exact phone viewport (`useWideViewPort = false`, `loadWithOverviewMode = false`, `textZoom = 100`)
 * - Uses MutableContextWrapper so Activity is never leaked across lifecycle changes
 */
object TwitchWebChannelPool {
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
            setBackgroundColor(android.graphics.Color.parseColor("#0E0E10"))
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

private fun buildTwitchOptimizationScript(): String = """
(function() {
  var host = (window.location.hostname || '').toLowerCase();
  if (host !== 'twitch.tv' && !host.endsWith('.twitch.tv')) return;
  var root = document.head || document.documentElement;
  if (!root) return;

  var styleId = 'miku-twitch-web-opt';
  var style = document.getElementById(styleId);
  if (!style) {
    style = document.createElement('style');
    style.id = styleId;
    root.appendChild(style);
  }
  style.textContent = [
    '* { -webkit-tap-highlight-color: transparent !important; }',
    'html, body { overscroll-behavior-y: contain !important; -webkit-overflow-scrolling: touch !important; background-color: #0e0e10 !important; }',
    /* Hide "Open in Twitch App" banners & app upsell links */
    "a[href^='intent:'], a[href^='twitch:'], a[href*='twitch.app.link'], a[href*='play.google.com/store/apps/details?id=tv.twitch'] { display: none !important; }",
    '[data-a-target="open-in-app-banner"], [data-a-target="tw-core-button-label-text-open-app"], .open-in-app-banner { display: none !important; }'
  ].join('\n');

  if (!window.__mikuTwitchOptInstalled) {
    window.__mikuTwitchOptInstalled = true;
    var dismissAppUpsells = function() {
      try {
        var nodes = document.querySelectorAll('[role="dialog"], [data-a-target*="app"], section, aside');
        for (var i = 0; i < nodes.length; i++) {
          var el = nodes[i];
          var txt = (el.innerText || '').toLowerCase();
          if (txt.length < 180 && (txt.indexOf('open in app') !== -1 || txt.indexOf('get the app') !== -1 || txt.indexOf('在应用中打开') !== -1 || txt.indexOf('下载 twitch 应用') !== -1)) {
            el.style.display = 'none';
          }
        }
      } catch (e) {}
    };
    dismissAppUpsells();
    var observer = new MutationObserver(dismissAppUpsells);
    if (document.body) {
      observer.observe(document.body, { childList: true, subtree: true });
    }
  }
})();
""".trimIndent()

private fun isTwitchRootHomeUrl(rawUrl: String?): Boolean {
    if (rawUrl.isNullOrBlank()) return true
    val uri = runCatching { android.net.Uri.parse(rawUrl) }.getOrNull() ?: return false
    val host = uri.host?.lowercase().orEmpty()
    val path = uri.path.orEmpty()
    return host.endsWith("twitch.tv") && (path.isEmpty() || path == "/")
}

/**
 * Full-bleed native-adapted Twitch Mobile Web Channel Screen:
 * - Zero redundant custom top bar — dark #0E0E10 status & navigation bar framing
 * - True edge-to-edge immersive landscape fullscreen video playback with auto-rotation & system bar hiding
 * - Exact phone viewport (`useWideViewPort = false`, `loadWithOverviewMode = false`, `textZoom = 100`)
 * - Blocks external app / Play Store hijack redirects & hides "Open in App" banners
 * - Real-time SPA back-stack tracking via `doUpdateVisitedHistory` + clean exit at Twitch Home
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TwitchWebChannelScreen(
    onPauseBackgroundMusic: () -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val activity = remember(context) { context.findTwitchChannelActivity() }
    val twitchPurple = Color(0xFF9146FF)

    val chromeBgColor = Color(0xFF0E0E10)
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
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
            TwitchWebChannelPool.park(context.applicationContext)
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
            isTwitchRootHomeUrl(wv.url) -> {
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
                        if (wv.url.orEmpty() == curUrl && isTwitchRootHomeUrl(wv.url)) {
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
        label = "twitchWebProgress",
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
                        val (wv, alreadyLoaded) = TwitchWebChannelPool.acquire(ctx)
                        webViewRef = wv
                        canGoBackState = wv.canGoBack()

                        wv.webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val uri = request?.url ?: return false
                                val scheme = uri.scheme?.lowercase().orEmpty()
                                // Block external app hijacks (intent://, twitch://, market://)
                                if (scheme != "http" && scheme != "https") {
                                    return true
                                }
                                val host = uri.host?.lowercase().orEmpty()
                                if (host == "play.google.com" || host == "twitch.app.link") {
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
                                view?.evaluateJavascript(buildTwitchOptimizationScript(), null)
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
                                canGoBackState = view?.canGoBack() == true
                                TwitchWebChannelPool.markLoaded()
                                runCatching { CookieManager.getInstance().flush() }
                                view?.evaluateJavascript(buildTwitchOptimizationScript(), null)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                super.onReceivedError(view, request, error)
                                if (request?.isForMainFrame == true) {
                                    isLoading = false
                                    pageError = "无法连接到 Twitch，请检查网络或代理状态"
                                }
                            }

                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?,
                            ): Boolean {
                                TwitchWebChannelPool.release()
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
                            wv.loadUrl(TWITCH_MOBILE_HOME_URL)
                        } else {
                            wv.evaluateJavascript(buildTwitchOptimizationScript(), null)
                        }
                        wv
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Overlay 2dp Twitch-purple progress bar at top edge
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
                        .background(twitchPurple),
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
                        tint = twitchPurple,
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
                            .background(twitchPurple)
                            .clickable {
                                pageError = null
                                webViewRef?.loadUrl(TWITCH_MOBILE_HOME_URL)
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

private tailrec fun Context.findTwitchChannelActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findTwitchChannelActivity()
    else -> null
}
