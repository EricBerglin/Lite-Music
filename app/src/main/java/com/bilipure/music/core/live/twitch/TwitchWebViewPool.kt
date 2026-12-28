package com.bilipure.music.core.live.twitch

import android.annotation.SuppressLint
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.MutableContextWrapper
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Memory-safe, single-instance idle WebView prewarm & reuse pool for Twitch Live:
 * - Holds AT MOST 1 idle WebView wrapped in [MutableContextWrapper] (ZERO Activity leak!).
 * - Prewarms ONLY on main-thread idle AFTER entering Twitch Live Home (never blocks feed rendering).
 * - Initializes ONLY WebView kernel, isolated `mikumiku_twitch_live` profile, CookieManager, and WebSettings
 *   on `about:blank` — NEVER loads Twitch pages, NEVER plays background streams, ZERO ad requests or traffic!
 * - Automatically releases idle WebView on low-memory / background trim callbacks or when leaving Live Zone.
 */
object TwitchWebViewPool {

    const val TWITCH_WEBVIEW_PROFILE = "mikumiku_twitch_live"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val trimRegistered = AtomicBoolean(false)

    private var idleWrapper: MutableContextWrapper? = null
    private var idleWebView: WebView? = null
    private var pendingPrewarmRunnable: Runnable? = null

    data class AcquiredWebView(
        val webView: WebView,
        val wasPrewarmed: Boolean,
        val initElapsedMs: Long,
    )

    private fun ensureTrimCallbackRegistered(appContext: Context) {
        if (!trimRegistered.compareAndSet(false, true)) return
        appContext.applicationContext.registerComponentCallbacks(
            object : ComponentCallbacks2 {
                override fun onConfigurationChanged(newConfig: Configuration) = Unit

                @Deprecated("Deprecated in Java")
                override fun onLowMemory() {
                    releaseIdleWebView()
                }

                override fun onTrimMemory(level: Int) {
                    if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
                        level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
                    ) {
                        releaseIdleWebView()
                    }
                }
            },
        )
    }

    /**
     * Schedules a single lazy WebView prewarm after [delayMs] and only when the main Looper is idle.
     * Safe to call multiple times; no-ops if an idle WebView is already warm.
     */
    fun scheduleIdlePrewarm(context: Context, delayMs: Long = 1_800L) {
        val appCtx = context.applicationContext
        ensureTrimCallbackRegistered(appCtx)
        mainHandler.post {
            if (idleWebView != null) return@post
            pendingPrewarmRunnable?.let { mainHandler.removeCallbacks(it) }
            val task = Runnable {
                pendingPrewarmRunnable = null
                if (idleWebView != null) return@Runnable
                Looper.myQueue().addIdleHandler {
                    if (idleWebView == null) {
                        runCatching {
                            val wrapper = MutableContextWrapper(appCtx)
                            val wv = createConfiguredWebView(wrapper, autoplay = true)
                            wv.loadUrl("about:blank")
                            wv.onPause()
                            idleWrapper = wrapper
                            idleWebView = wv
                        }
                    }
                    false
                }
            }
            pendingPrewarmRunnable = task
            mainHandler.postDelayed(task, delayMs.coerceAtLeast(300L))
        }
    }

    /**
     * Cancels any queued prewarm and destroys the idle WebView (call when leaving Live Zone or on memory pressure).
     */
    fun releaseIdleWebView() {
        mainHandler.post {
            pendingPrewarmRunnable?.let { mainHandler.removeCallbacks(it) }
            pendingPrewarmRunnable = null
            val wv = idleWebView
            idleWebView = null
            idleWrapper = null
            if (wv != null) {
                runCatching {
                    (wv.parent as? ViewGroup)?.removeView(wv)
                    wv.stopLoading()
                    wv.onPause()
                    wv.destroy()
                }
            }
        }
    }

    /**
     * Acquires the prewarmed WebView (rebinding its context to [activityContext]) or creates a fresh one.
     * Must be called on the Android main thread.
     */
    fun acquire(activityContext: Context, autoplay: Boolean): AcquiredWebView {
        val t0 = System.nanoTime()
        ensureTrimCallbackRegistered(activityContext.applicationContext)
        pendingPrewarmRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingPrewarmRunnable = null

        val cached = idleWebView
        val wrapper = idleWrapper
        if (cached != null && wrapper != null) {
            idleWebView = null
            idleWrapper = null
            (cached.parent as? ViewGroup)?.removeView(cached)
            wrapper.baseContext = activityContext
            applyDynamicPlaybackSettings(cached, autoplay)
            cached.onResume()
            cached.resumeTimers()
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
            return AcquiredWebView(webView = cached, wasPrewarmed = true, initElapsedMs = elapsedMs)
        }

        val freshWrapper = MutableContextWrapper(activityContext)
        val fresh = createConfiguredWebView(freshWrapper, autoplay)
        fresh.onResume()
        fresh.resumeTimers()
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        return AcquiredWebView(webView = fresh, wasPrewarmed = false, initElapsedMs = elapsedMs)
    }

    /**
     * Cleanly recycles [webView] back into the 1-slot idle pool (stripping Activity context to prevent leaks)
     * or destroys it if a slot is already occupied or if [allowReuse] is false (e.g., after renderer crash).
     */
    fun recycleOrDestroy(webView: WebView, appContext: Context, allowReuse: Boolean = true) {
        val cleanAppCtx = appContext.applicationContext
        runCatching {
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.stopLoading()
            webView.removeJavascriptInterface("MikuTwitchBridge")
            webView.webChromeClient = null
            webView.webViewClient = android.webkit.WebViewClient()
            webView.tag = null
            webView.loadUrl("about:blank")
            webView.clearHistory()
            webView.onPause()
        }

        val wrapper = webView.context as? MutableContextWrapper
        if (allowReuse && wrapper != null && idleWebView == null) {
            wrapper.baseContext = cleanAppCtx
            idleWrapper = wrapper
            idleWebView = webView
        } else {
            wrapper?.baseContext = cleanAppCtx
            runCatching { webView.destroy() }
        }
    }

    fun applyDynamicPlaybackSettings(webView: WebView, autoplay: Boolean) {
        val wantGesture = !autoplay
        if (webView.settings.mediaPlaybackRequiresUserGesture != wantGesture) {
            webView.settings.mediaPlaybackRequiresUserGesture = wantGesture
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(context: Context, autoplay: Boolean): WebView {
        return WebView(context).apply {
            setBackgroundColor(0xFF0E0E10.toInt())
            setLayerType(View.LAYER_TYPE_NONE, null)
            isFocusable = true
            isFocusableInTouchMode = true
            visibility = View.VISIBLE

            var profileCookieManager = CookieManager.getInstance()
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                runCatching {
                    val profile = ProfileStore.getInstance().getOrCreateProfile(TWITCH_WEBVIEW_PROFILE)
                    WebViewCompat.setProfile(this, TWITCH_WEBVIEW_PROFILE)
                    profileCookieManager = profile.cookieManager
                }
            }
            runCatching {
                profileCookieManager.setAcceptCookie(true)
                profileCookieManager.setAcceptThirdPartyCookies(this, true)
            }

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = !autoplay
                useWideViewPort = true
                loadWithOverviewMode = true
                allowFileAccess = false
                allowContentAccess = false
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                javaScriptCanOpenWindowsAutomatically = false
                // Allow user-initiated official Twitch login popups handled strictly in WebChromeClient.onCreateWindow
                setSupportMultipleWindows(true)
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                cacheMode = WebSettings.LOAD_DEFAULT
            }
        }
    }
}
