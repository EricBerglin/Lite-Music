package com.bilipure.music.ui.screens.browser

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.bilipure.music.core.browser.BrowserAiAssistant
import com.bilipure.music.core.browser.BrowserDownloadItem
import com.bilipure.music.core.browser.BrowserDownloadManager
import com.bilipure.music.core.browser.BrowserLaunchRequest
import com.bilipure.music.core.browser.BrowserLongPressTarget
import com.bilipure.music.core.browser.BrowserManager
import com.bilipure.music.core.browser.BrowserSecurityState
import com.bilipure.music.core.browser.BrowserTab
import com.bilipure.music.core.browser.BrowserUrlHandler
import com.bilipure.music.core.browser.ExternalAppRedirectRequest
import com.bilipure.music.core.browser.PendingDownloadConfirm
import com.bilipure.music.core.browser.SitePermissionDecision
import com.bilipure.music.core.browser.SitePermissionPrompt
import com.bilipure.music.core.browser.WebReaderArticle
import com.bilipure.music.core.browser.WebReaderExtractor
import com.bilipure.music.core.ebook.EbookRepository
import com.bilipure.music.ui.screens.ebook.CustomTabsHelper
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import kotlin.coroutines.resume

private enum class BrowserSubView {
    NONE,
    TABS,
    HISTORY,
    BOOKMARKS,
    DOWNLOADS,
    SETTINGS,
}

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

/**
 * Standalone Via-style Native Browser built on Android System WebView + AndroidX WebKit ProfileStore:
 * - Isolated `mikumiku_browser_main` & ephemeral `mikumiku_browser_incog_*` WebView profiles
 * - Memory-bounded LRU WebView pool (pauses background tabs, saves Bundle & scrollY, recovers renderer crash)
 * - Clean 48dp address bar + 5-icon bottom bar + scroll-direction auto-hide + Fullscreen mode
 * - Ad/Tracker blocker with per-site whitelist, Find-in-Page, Long-Press context sheet,
 *   External App confirmation, SSL strict cancel, Per-Site Permission prompts, Download Center with
 *   EPUB/PDF/TXT -> Ebook Bookshelf one-tap import, Reading Mode, and user-triggered AI Assistant.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    browserManager: BrowserManager,
    ebookRepository: EbookRepository,
    launchRequest: BrowserLaunchRequest = BrowserLaunchRequest(),
    onPauseMusicForWebMedia: () -> Unit = {},
    onExitBrowser: () -> Unit,
) {
    val context = LocalContext.current
    val palette = LocalBiliPurePalette.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        browserManager.ensureInitialized()
    }

    // Handle direct URL launch (e.g., Z-Library, Zhihu full-article, third-party "查看原文")
    LaunchedEffect(launchRequest) {
        browserManager.ensureInitialized()
        val targetUrl = launchRequest.initialUrl?.trim().orEmpty()
        if (targetUrl.isNotBlank() && BrowserUrlHandler.isSafeWebUrl(targetUrl)) {
            browserManager.tabManager.openDirectUrl(targetUrl, launchRequest.titleHint)
        }
    }

    val tabs by browserManager.tabManager.tabs.collectAsState()
    val activeTabId by browserManager.tabManager.activeTabId.collectAsState()
    val recentlyClosed by browserManager.tabManager.recentlyClosed.collectAsState()
    val settings by browserManager.settings.state.collectAsState()
    val bookmarks by browserManager.bookmarkManager.bookmarks.collectAsState()
    val quickDials by browserManager.bookmarkManager.quickDials.collectAsState()
    val history by browserManager.historyManager.history.collectAsState()
    val downloads by browserManager.downloadManager.downloads.collectAsState()

    val activeTab = remember(tabs, activeTabId) {
        tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
    }

    var subView by remember { mutableStateOf(BrowserSubView.NONE) }
    var isEditingAddress by remember { mutableStateOf(false) }
    var showMenuSheet by remember { mutableStateOf(false) }
    var showToolboxSheet by remember { mutableStateOf(false) }
    var showAiSheet by remember { mutableStateOf(false) }
    var pendingAiAction by remember { mutableStateOf<BrowserAiAssistant.Action?>(null) }
    var aiSelectedText by remember { mutableStateOf("") }
    var readerArticle by remember { mutableStateOf<WebReaderArticle?>(null) }

    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var findMatchInfo by remember { mutableStateOf("") }

    var barsVisible by remember { mutableStateOf(true) }
    var fullscreenCustomView by remember { mutableStateOf<View?>(null) }
    var fullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    var pendingDownload by remember { mutableStateOf<PendingDownloadConfirm?>(null) }
    var completedEbookBanner by remember { mutableStateOf<BrowserDownloadItem?>(null) }
    var pendingExternalRedirect by remember { mutableStateOf<ExternalAppRedirectRequest?>(null) }
    var pendingSitePermission by remember { mutableStateOf<SitePermissionPrompt?>(null) }
    var longPressTarget by remember { mutableStateOf<BrowserLongPressTarget?>(null) }
    var sslErrorNoticeHost by remember { mutableStateOf<String?>(null) }
    var lastWebError by remember { mutableStateOf<String?>(null) }
    var webViewRefreshTick by remember { mutableIntStateOf(0) }

    // Listen for completed EPUB/PDF/TXT downloads to surface one-tap [加入书架]
    LaunchedEffect(Unit) {
        browserManager.downloadManager.completedEbookEvents.collect { completed ->
            completedEbookBanner = completed
        }
    }

    DisposableEffect(Unit) {
        browserManager.tabManager.resumeActiveWebView()
        onDispose {
            browserManager.tabManager.pauseAllWebViews()
        }
    }

    fun getCurrentWebView(): WebView? = activeTab?.let { browserManager.tabManager.getLiveWebView(it.id) }

    fun navigateActiveTab(rawInput: String) {
        val tab = activeTab ?: return
        lastWebError = null
        sslErrorNoticeHost = null
        when (val resolved = BrowserUrlHandler.resolveOmniboxInput(rawInput, settings.searchEngine, settings.customSearchUrl)) {
            is BrowserUrlHandler.ResolvedInput.Blocked -> {
                Toast.makeText(context, resolved.reason, Toast.LENGTH_SHORT).show()
            }
            is BrowserUrlHandler.ResolvedInput.NavigateUrl -> {
                val url = resolved.url
                browserManager.tabManager.updateTab(tab.id) {
                    it.copy(
                        url = url,
                        title = if (url == BrowserTab.ABOUT_HOME_URL) "主页" else BrowserUrlHandler.extractHost(url).ifBlank { url },
                        securityState = BrowserUrlHandler.securityStateForUrl(url),
                        blockedAdsCount = 0,
                    )
                }
                if (url != BrowserTab.ABOUT_HOME_URL) {
                    browserManager.tabManager.getLiveWebView(tab.id)?.loadUrl(url)
                }
            }
            is BrowserUrlHandler.ResolvedInput.SearchQuery -> {
                val url = resolved.searchUrl
                browserManager.tabManager.updateTab(tab.id) {
                    it.copy(
                        url = url,
                        title = resolved.query,
                        securityState = BrowserUrlHandler.securityStateForUrl(url),
                        blockedAdsCount = 0,
                    )
                }
                browserManager.tabManager.getLiveWebView(tab.id)?.loadUrl(url)
            }
        }
    }

    suspend fun evaluateJsString(webView: WebView, script: String): String =
        suspendCancellableCoroutine { cont ->
            webView.post {
                runCatching {
                    webView.evaluateJavascript(script) { raw ->
                        val decoded = decodeJsJsonString(raw)
                        if (cont.isActive) cont.resume(decoded)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume("")
                }
            }
        }

    fun importEbookItem(item: BrowserDownloadItem) {
        val uri = browserManager.downloadManager.contentUriFor(item)
        if (uri == null) {
            Toast.makeText(context, "找不到已下载的电子书文件", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            val summary = withContext(Dispatchers.IO) {
                ebookRepository.importLocalUris(context, listOf(uri))
            }
            val imported = summary.importedBooks.firstOrNull()
            val msg = when {
                imported != null -> "已加入统一书架：《${imported.title}》"
                summary.duplicateCount > 0 -> "该电子书已在书架中"
                else -> summary.errors.firstOrNull() ?: summary.unsupportedFiles.firstOrNull() ?: "导入失败"
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            completedEbookBanner = null
        }
    }

    fun handleBackAction() {
        when {
            fullscreenCustomView != null -> {
                fullscreenCallback?.onCustomViewHidden()
                fullscreenCustomView = null
                fullscreenCallback = null
            }
            readerArticle != null -> readerArticle = null
            subView != BrowserSubView.NONE -> subView = BrowserSubView.NONE
            showFindBar -> {
                showFindBar = false
                findQuery = ""
                getCurrentWebView()?.clearMatches()
            }
            isEditingAddress -> isEditingAddress = false
            else -> {
                val tab = activeTab
                val wv = getCurrentWebView()
                if (tab != null && !tab.isHomePage && wv != null && wv.canGoBack()) {
                    wv.goBack()
                } else {
                    onExitBrowser()
                }
            }
        }
    }

    BackHandler(enabled = true) { handleBackAction() }

    val currentHost = remember(activeTab?.url) { BrowserUrlHandler.extractHost(activeTab?.url) }
    val isCurrentBookmarked = remember(activeTab?.url, bookmarks) {
        activeTab?.url?.let { url -> bookmarks.any { it.url == url } } ?: false
    }

    Box(modifier = Modifier.fillMaxSize().background(palette.bgCanvas)) {
        // Main Browser Viewport
        if (activeTab != null) {
            Column(modifier = Modifier.fillMaxSize()) {
                val showTopBar = !settings.fullScreenMode && (barsVisible || isEditingAddress || activeTab.isHomePage || showFindBar)
                AnimatedVisibility(
                    visible = showTopBar,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    BrowserAddressBar(
                        tab = activeTab,
                        isEditingAddress = isEditingAddress,
                        onEditingChange = { isEditingAddress = it },
                        onSubmitInput = { navigateActiveTab(it) },
                        onReloadOrStop = {
                            val wv = getCurrentWebView()
                            if (activeTab.isLoading) {
                                wv?.stopLoading()
                            } else if (!activeTab.isHomePage) {
                                lastWebError = null
                                wv?.reload()
                            }
                        },
                        onOpenSecurityInfo = { showToolboxSheet = true },
                    )
                }

                // In-Page Find Bar
                AnimatedVisibility(visible = showFindBar) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.bgSurface)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BasicTextField(
                            value = findQuery,
                            onValueChange = { q ->
                                findQuery = q
                                val wv = getCurrentWebView()
                                if (q.isBlank()) {
                                    wv?.clearMatches()
                                    findMatchInfo = ""
                                } else {
                                    wv?.setFindListener { activeIdx, total, _ ->
                                        findMatchInfo = if (total > 0) "${activeIdx + 1}/$total" else "0/0"
                                    }
                                    wv?.findAllAsync(q)
                                }
                            },
                            singleLine = true,
                            cursorBrush = SolidColor(palette.accent),
                            textStyle = TextStyle(color = palette.textPrimary, fontSize = 13.5.sp),
                            decorationBox = { inner ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.bgElevated)
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                ) {
                                    if (findQuery.isEmpty()) Text("页内查找文字…", fontSize = 13.sp, color = palette.textMuted)
                                    inner()
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        if (findMatchInfo.isNotBlank()) {
                            Text(findMatchInfo, fontSize = 11.5.sp, color = palette.textMuted)
                        }
                        Icon(
                            Icons.Outlined.KeyboardArrowUp,
                            contentDescription = "上一个",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(22.dp).clickable { getCurrentWebView()?.findNext(false) },
                        )
                        Icon(
                            Icons.Outlined.KeyboardArrowDown,
                            contentDescription = "下一个",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(22.dp).clickable { getCurrentWebView()?.findNext(true) },
                        )
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = "关闭查找",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(20.dp).clickable {
                                showFindBar = false
                                findQuery = ""
                                findMatchInfo = ""
                                getCurrentWebView()?.clearMatches()
                            },
                        )
                    }
                }

                // Content area: Via-style Home OR Live Pooled System WebView
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    if (activeTab.isHomePage) {
                        BrowserHomeScreen(
                            settings = settings,
                            quickDials = quickDials,
                            recentVisits = history.take(6),
                            isIncognito = activeTab.isIncognito,
                            isTrueIncognitoSupported = browserManager.privacyManager.isTrueIncognitoIsolationSupported,
                            onSubmitQuery = { navigateActiveTab(it) },
                            onOpenUrl = { navigateActiveTab(it) },
                            onSelectSearchEngine = { eng ->
                                browserManager.settings.update { it.copy(searchEngineId = eng.id) }
                            },
                            onSaveQuickDial = { id, title, url ->
                                browserManager.bookmarkManager.addOrUpdateQuickDial(title = title, url = url, id = id)
                            },
                            onDeleteQuickDial = { browserManager.bookmarkManager.deleteQuickDial(it) },
                            onMoveQuickDial = { id, delta -> browserManager.bookmarkManager.moveQuickDial(id, delta) },
                        )
                    } else {
                        PullToRefreshBox(
                            isRefreshing = activeTab.isLoading && activeTab.progress < 90,
                            onRefresh = {
                                lastWebError = null
                                getCurrentWebView()?.reload()
                            },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    FrameLayout(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        )
                                    }
                                },
                                update = { container ->
                                    val wv = acquireOrCreateWebViewForTab(
                                        context = container.context,
                                        tab = activeTab,
                                        browserManager = browserManager,
                                        isDarkUi = palette.isDark,
                                        onScrollDelta = { dy, scrollY ->
                                            if (settings.autoHideToolbars && !settings.fullScreenMode) {
                                                if (dy > 24 && scrollY > 120) barsVisible = false
                                                else if (dy < -18 || scrollY < 40) barsVisible = true
                                            }
                                        },
                                        onShowCustomView = { view, cb ->
                                            onPauseMusicForWebMedia()
                                            fullscreenCustomView = view
                                            fullscreenCallback = cb
                                        },
                                        onHideCustomView = {
                                            fullscreenCustomView = null
                                            fullscreenCallback = null
                                        },
                                        onPendingDownload = { confirm -> pendingDownload = confirm },
                                        onExternalRedirect = { req -> pendingExternalRedirect = req },
                                        onSitePermissionPrompt = { prompt -> pendingSitePermission = prompt },
                                        onLongPressTarget = { target -> longPressTarget = target },
                                        onSslError = { host -> sslErrorNoticeHost = host },
                                        onWebError = { msg -> lastWebError = msg },
                                        onRenderCrash = {
                                            Toast.makeText(context, "网页渲染进程异常，已自动重建", Toast.LENGTH_SHORT).show()
                                            webViewRefreshTick++
                                        },
                                    )
                                    // Keep dynamic settings synced cleanly
                                    applyDynamicWebViewSettings(
                                        webView = wv,
                                        tab = activeTab,
                                        browserManager = browserManager,
                                        isDarkUi = palette.isDark,
                                    )
                                    if (container.childCount != 1 || container.getChildAt(0) !== wv) {
                                        container.removeAllViews()
                                        (wv.parent as? ViewGroup)?.removeView(wv)
                                        container.addView(
                                            wv,
                                            FrameLayout.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                            ),
                                        )
                                    }
                                    // Load URL if WebView has no URL yet
                                    if (wv.url.isNullOrBlank() && BrowserUrlHandler.isSafeWebUrl(activeTab.url)) {
                                        wv.loadUrl(activeTab.url)
                                    }
                                    val _keepTick = webViewRefreshTick
                                },
                            )

                            // Clean non-blocking network error overlay when main frame fails
                            val errMsg = lastWebError
                            if (!errMsg.isNullOrBlank() && !activeTab.isLoading) {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .padding(14.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(palette.bgSurface.copy(alpha = 0.96f))
                                        .border(0.8.dp, palette.danger.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text("页面加载遇到网络问题", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                    Text(
                                        text = "$errMsg\n提示：部分海外站点（如 Z-Library）受当前网络环境限制，浏览器不会绕过网络限制。",
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        color = palette.textSecondary,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = {
                                            lastWebError = null
                                            getCurrentWebView()?.reload()
                                        }) { Text("重试加载", color = palette.accent, fontWeight = FontWeight.Bold) }
                                        TextButton(onClick = { lastWebError = null }) { Text("关闭提示", color = palette.textMuted) }
                                    }
                                }
                            }
                        }
                    }

                    // Completed Ebook Download Action Bar: [加入书架] [打开文件] [完成]
                    val ebookReady = completedEbookBanner
                    if (ebookReady != null) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(12.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.bgSurface)
                                .border(0.9.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Outlined.MenuBook, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("电子书下载完成", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                Text(ebookReady.fileName, fontSize = 11.2.sp, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            TextButton(onClick = { importEbookItem(ebookReady) }) {
                                Text("加入书架", color = palette.accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            TextButton(onClick = {
                                browserManager.downloadManager.openDownloadedFile(context, ebookReady)
                                    .onFailure { Toast.makeText(context, it.message ?: "无法打开文件", Toast.LENGTH_SHORT).show() }
                            }) {
                                Text("打开", color = palette.textPrimary, fontSize = 12.sp)
                            }
                            TextButton(onClick = { completedEbookBanner = null }) {
                                Text("完成", color = palette.textMuted, fontSize = 12.sp)
                            }
                        }
                    }

                    // Minimal floating exit-fullscreen pill when Fullscreen mode is active
                    if (settings.fullScreenMode) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(14.dp)
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(palette.bgSurface.copy(alpha = 0.82f))
                                .border(0.6.dp, palette.divider, CircleShape)
                                .clickable {
                                    browserManager.settings.update { it.copy(fullScreenMode = false) }
                                    barsVisible = true
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.FullscreenExit, contentDescription = "退出全屏", tint = palette.textPrimary, modifier = Modifier.size(19.dp))
                        }
                    }
                }

                // Bottom 5-icon linear bar
                val showBottomBar = !settings.fullScreenMode && (barsVisible || activeTab.isHomePage)
                AnimatedVisibility(
                    visible = showBottomBar,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    BrowserBottomBar(
                        canGoBack = activeTab.canGoBack,
                        canGoForward = activeTab.canGoForward,
                        tabCount = tabs.size,
                        isIncognito = activeTab.isIncognito,
                        onBack = { handleBackAction() },
                        onForward = { getCurrentWebView()?.takeIf { it.canGoForward() }?.goForward() },
                        onHome = {
                            navigateActiveTab(browserManager.tabManager.initialHomeUrl())
                        },
                        onOpenTabs = {
                            browserManager.tabManager.pauseAndSnapshotTab(activeTab.id)
                            subView = BrowserSubView.TABS
                        },
                        onOpenMenu = { showMenuSheet = true },
                    )
                }
            }
        }

        // Fullscreen HTML5 Video Custom View overlay
        val customView = fullscreenCustomView
        if (customView != null) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            (customView.parent as? ViewGroup)?.removeView(customView)
                            addView(customView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                        }
                    },
                )
            }
        }

        // Native Reading Mode overlay
        val article = readerArticle
        if (article != null) {
            BrowserReaderOverlay(
                article = article,
                settings = settings,
                onUpdateFontSize = { sz -> browserManager.settings.update { it.copy(readerFontSizeSp = sz) } },
                onUpdateLineHeight = { lh -> browserManager.settings.update { it.copy(readerLineHeightMultiplier = lh) } },
                onUpdateTheme = { th -> browserManager.settings.update { it.copy(readerThemeId = th.id) } },
                onOpenAiAssistant = {
                    pendingAiAction = BrowserAiAssistant.Action.SUMMARY
                    showAiSheet = true
                },
                onExit = { readerArticle = null },
            )
        }

        // Full-Screen Subviews (Tabs / History / Bookmarks / Downloads / Settings)
        when (subView) {
            BrowserSubView.NONE -> Unit
            BrowserSubView.TABS -> BrowserTabsScreen(
                tabs = tabs,
                activeTabId = activeTabId,
                canRestoreClosed = recentlyClosed.isNotEmpty(),
                livePoolCount = browserManager.tabManager.liveWebViewCount(),
                maxPoolCount = browserManager.tabManager.maxLiveWebViews,
                onSelectTab = { browserManager.tabManager.switchToTab(it) },
                onCloseTab = { browserManager.tabManager.closeTab(it) },
                onNewTab = { incognito -> browserManager.tabManager.createNewTab(isIncognito = incognito) },
                onRestoreClosed = {
                    browserManager.tabManager.restoreLastClosedTab()
                    subView = BrowserSubView.NONE
                },
                onCloseAll = { browserManager.tabManager.closeAllTabs(incognitoOnly = false) },
                onDismiss = { subView = BrowserSubView.NONE },
            )
            BrowserSubView.HISTORY -> BrowserHistoryScreen(
                history = history,
                onOpenUrl = { navigateActiveTab(it) },
                onDeleteItem = { browserManager.historyManager.delete(it) },
                onClearAll = { browserManager.historyManager.clearAll() },
                onBack = { subView = BrowserSubView.NONE },
            )
            BrowserSubView.BOOKMARKS -> BrowserBookmarkScreen(
                bookmarks = bookmarks,
                currentUrl = activeTab?.url.orEmpty(),
                currentTitle = activeTab?.title.orEmpty(),
                onOpenUrl = { navigateActiveTab(it) },
                onAddBookmark = { t, u -> browserManager.bookmarkManager.toggleBookmark(t, u) },
                onDeleteBookmark = { browserManager.bookmarkManager.removeBookmark(it) },
                onBack = { subView = BrowserSubView.NONE },
            )
            BrowserSubView.DOWNLOADS -> BrowserDownloadScreen(
                downloads = downloads,
                downloadsDirPath = browserManager.downloadManager.downloadsDirectoryPath(),
                onPause = { browserManager.downloadManager.pauseDownload(it) },
                onResumeOrRetry = { browserManager.downloadManager.resumeOrRetryDownload(it, isIncognito = activeTab?.isIncognito == true) },
                onCancel = { browserManager.downloadManager.cancelDownload(it) },
                onOpenFile = { item ->
                    browserManager.downloadManager.openDownloadedFile(context, item)
                        .onFailure { Toast.makeText(context, it.message ?: "无法打开文件", Toast.LENGTH_SHORT).show() }
                },
                onImportEbook = { importEbookItem(it) },
                onDeleteRecord = { id, delFile -> browserManager.downloadManager.deleteDownloadRecord(id, delFile) },
                onBack = { subView = BrowserSubView.NONE },
            )
            BrowserSubView.SETTINGS -> BrowserSettingsScreen(
                browserManager = browserManager,
                onBack = { subView = BrowserSubView.NONE },
            )
        }
    }

    // Via-style 4x4 Menu Bottom Sheet
    if (showMenuSheet && activeTab != null) {
        BrowserMenuSheet(
            isBookmarked = isCurrentBookmarked,
            isDesktopMode = activeTab.isDesktopMode,
            isNightMode = settings.forceWebDarkMode,
            isFullscreen = settings.fullScreenMode,
            isReaderMode = readerArticle != null,
            isIncognito = activeTab.isIncognito,
            isAdBlockOn = settings.adBlockEnabled && !browserManager.adBlocker.isSiteWhitelisted(currentHost),
            blockedAdsCount = activeTab.blockedAdsCount,
            onDismiss = { showMenuSheet = false },
            onAction = { action ->
                when (action) {
                    BrowserMenuAction.BOOKMARKS -> {
                        if (!activeTab.isHomePage && !isCurrentBookmarked) {
                            browserManager.bookmarkManager.toggleBookmark(activeTab.title, activeTab.url)
                            Toast.makeText(context, "已收藏当前网页", Toast.LENGTH_SHORT).show()
                        } else {
                            subView = BrowserSubView.BOOKMARKS
                        }
                    }
                    BrowserMenuAction.HISTORY -> subView = BrowserSubView.HISTORY
                    BrowserMenuAction.DOWNLOADS -> subView = BrowserSubView.DOWNLOADS
                    BrowserMenuAction.REFRESH -> getCurrentWebView()?.reload()
                    BrowserMenuAction.FIND_IN_PAGE -> {
                        if (!activeTab.isHomePage) showFindBar = true
                    }
                    BrowserMenuAction.TRANSLATE -> {
                        if (!activeTab.isHomePage) {
                            pendingAiAction = BrowserAiAssistant.Action.TRANSLATE_ZH
                            aiSelectedText = ""
                            showAiSheet = true
                        }
                    }
                    BrowserMenuAction.SHARE -> {
                        if (BrowserUrlHandler.isSafeWebUrl(activeTab.url)) {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, activeTab.title)
                                putExtra(Intent.EXTRA_TEXT, "${activeTab.title}\n${activeTab.url}")
                            }
                            runCatching { context.startActivity(Intent.createChooser(intent, "分享网页")) }
                        }
                    }
                    BrowserMenuAction.COPY_LINK -> {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("url", activeTab.url))
                        Toast.makeText(context, "已复制链接", Toast.LENGTH_SHORT).show()
                    }
                    BrowserMenuAction.DESKTOP_MODE -> {
                        val next = !activeTab.isDesktopMode
                        browserManager.tabManager.updateTab(activeTab.id) { it.copy(isDesktopMode = next) }
                        getCurrentWebView()?.let { wv ->
                            wv.settings.userAgentString = if (next) DESKTOP_USER_AGENT else BrowserDownloadManager.DEFAULT_MOBILE_UA
                            wv.settings.useWideViewPort = true
                            wv.settings.loadWithOverviewMode = true
                            wv.reload()
                        }
                        Toast.makeText(context, if (next) "已切换为桌面版网站" else "已切回移动版网站", Toast.LENGTH_SHORT).show()
                    }
                    BrowserMenuAction.NIGHT_MODE -> {
                        val next = !settings.forceWebDarkMode
                        browserManager.settings.update { it.copy(forceWebDarkMode = next) }
                        Toast.makeText(context, if (next) "已开启网页夜间模式" else "已关闭网页夜间模式", Toast.LENGTH_SHORT).show()
                    }
                    BrowserMenuAction.FULLSCREEN -> {
                        val next = !settings.fullScreenMode
                        browserManager.settings.update { it.copy(fullScreenMode = next) }
                        barsVisible = !next
                    }
                    BrowserMenuAction.READER_MODE -> {
                        if (readerArticle != null) {
                            readerArticle = null
                        } else if (!activeTab.isHomePage) {
                            val wv = getCurrentWebView()
                            if (wv != null) {
                                scope.launch {
                                    val html = evaluateJsString(wv, "document.documentElement ? document.documentElement.outerHTML : ''")
                                    val extracted = withContext(Dispatchers.Default) {
                                        WebReaderExtractor.extractFromHtml(html, activeTab.url, activeTab.title)
                                    }
                                    if (extracted != null) {
                                        readerArticle = extracted
                                    } else {
                                        Toast.makeText(context, "当前网页暂未识别到可排版的正文内容", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }
                    }
                    BrowserMenuAction.INCOGNITO -> {
                        browserManager.tabManager.createNewTab(isIncognito = !activeTab.isIncognito)
                    }
                    BrowserMenuAction.AD_BLOCK -> {
                        val next = !settings.adBlockEnabled
                        browserManager.settings.update { it.copy(adBlockEnabled = next) }
                        Toast.makeText(context, if (next) "已开启广告过滤" else "已关闭广告过滤", Toast.LENGTH_SHORT).show()
                        getCurrentWebView()?.reload()
                    }
                    BrowserMenuAction.TOOLBOX -> showToolboxSheet = true
                    BrowserMenuAction.SETTINGS -> subView = BrowserSubView.SETTINGS
                }
            },
        )
    }

    // Toolbox / Site Security Sheet
    if (showToolboxSheet && activeTab != null) {
        val siteSetting = remember(currentHost, showToolboxSheet) {
            browserManager.permissionManager.getSiteSetting(currentHost)
        }
        BrowserToolboxSheet(
            url = activeTab.url,
            host = currentHost,
            securityState = activeTab.securityState,
            blockedAdsCount = activeTab.blockedAdsCount,
            siteSetting = siteSetting,
            onToggleWhitelist = {
                val whitelisted = browserManager.toggleSiteAdBlockWhitelist(currentHost)
                Toast.makeText(context, if (whitelisted) "已将 $currentHost 加入过滤白名单" else "已恢复过滤 $currentHost", Toast.LENGTH_SHORT).show()
                getCurrentWebView()?.reload()
                showToolboxSheet = false
            },
            onToggleSiteJs = { allowJs ->
                browserManager.permissionManager.saveSiteSetting(siteSetting.copy(jsEnabled = allowJs))
                getCurrentWebView()?.let { wv ->
                    wv.settings.javaScriptEnabled = allowJs
                    wv.reload()
                }
                showToolboxSheet = false
            },
            onClearSiteData = {
                browserManager.privacyManager.clearSiteData(currentHost)
                Toast.makeText(context, "已清除 $currentHost 的网站数据", Toast.LENGTH_SHORT).show()
                getCurrentWebView()?.reload()
            },
            onAddToQuickDial = {
                val ok = browserManager.bookmarkManager.addOrUpdateQuickDial(activeTab.title, activeTab.url)
                Toast.makeText(context, if (ok) "已固定到起始页快捷网址" else "无法添加当前网址", Toast.LENGTH_SHORT).show()
            },
            onOpenAiAssistant = {
                val wv = getCurrentWebView()
                scope.launch {
                    val sel = if (wv != null) evaluateJsString(wv, "window.getSelection ? window.getSelection().toString() : ''") else ""
                    aiSelectedText = sel.trim()
                    pendingAiAction = null
                    showAiSheet = true
                }
            },
            onOpenInCustomTabs = {
                CustomTabsHelper.openUrl(context, activeTab.url)
            },
            onDismiss = { showToolboxSheet = false },
        )
    }

    // AI Webpage Assistant Sheet
    if (showAiSheet && activeTab != null) {
        BrowserAiSheet(
            aiAssistant = browserManager.aiAssistant,
            pageUrl = activeTab.url,
            pageTitle = activeTab.title,
            initialAction = pendingAiAction,
            selectedText = aiSelectedText,
            extractPageText = {
                val r = readerArticle
                if (r != null) {
                    r.paragraphs.joinToString("\n")
                } else {
                    val wv = getCurrentWebView()
                    if (wv != null) {
                        evaluateJsString(wv, "document.body ? document.body.innerText.slice(0, 9000) : ''")
                    } else ""
                }
            },
            onDismiss = { showAiSheet = false },
        )
    }

    // Pre-Download Confirmation Dialog (always confirms filename, type, source host, save path & APK warning!)
    val dlConfirm = pendingDownload
    if (dlConfirm != null) {
        var editableName by remember(dlConfirm.url) { mutableStateOf(dlConfirm.suggestedFileName) }
        AlertDialog(
            onDismissRequest = { pendingDownload = null },
            containerColor = palette.bgSurface,
            title = {
                Text(
                    text = if (dlConfirm.isApkWarning) "安全提示：安装包下载" else "确认下载文件",
                    fontWeight = FontWeight.Bold,
                    color = if (dlConfirm.isApkWarning) palette.danger else palette.textPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (dlConfirm.isApkWarning) {
                        Text(
                            text = "检测到外部网页请求下载 APK 安装包，浏览器不会自动安装任何外部 APK，请务必确认来源可信。",
                            fontSize = 12.sp,
                            color = palette.danger,
                        )
                    }
                    OutlinedTextField(
                        value = editableName,
                        onValueChange = { editableName = it },
                        label = { Text("文件名") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("来源域名：${dlConfirm.sourceHost.ifBlank { "未知来源" }}", fontSize = 12.sp, color = palette.textSecondary)
                    Text("文件类型：${dlConfirm.mimeType.ifBlank { "通用文件" }}", fontSize = 12.sp, color = palette.textSecondary)
                    if (dlConfirm.contentLength > 0L) {
                        val mb = dlConfirm.contentLength / (1024.0 * 1024.0)
                        val sizeStr = if (mb >= 1.0) "%.2f MB".format(mb) else "${(dlConfirm.contentLength / 1024L).coerceAtLeast(1L)} KB"
                        Text("文件大小：$sizeStr", fontSize = 12.sp, color = palette.textSecondary)
                    }
                    Text(
                        text = "保存位置：应用独立下载目录 (browser_downloads)",
                        fontSize = 11.2.sp,
                        color = palette.textMuted,
                    )
                }
            },
            dismissButton = { TextButton(onClick = { pendingDownload = null }) { Text("取消", color = palette.textSecondary) } },
            confirmButton = {
                TextButton(onClick = {
                    browserManager.downloadManager.enqueueDownload(
                        confirm = dlConfirm,
                        customFileName = editableName.trim(),
                        isIncognito = activeTab?.isIncognito == true,
                    )
                    Toast.makeText(context, "已加入下载管理：$editableName", Toast.LENGTH_SHORT).show()
                    pendingDownload = null
                }) { Text("开始下载", color = palette.accent, fontWeight = FontWeight.Bold) }
            },
        )
    }

    // External App Redirect Confirmation Dialog (shows real domain & scheme!)
    val extReq = pendingExternalRedirect
    if (extReq != null) {
        AlertDialog(
            onDismissRequest = { pendingExternalRedirect = null },
            containerColor = palette.bgSurface,
            title = { Text("外部应用跳转确认", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                Text(
                    text = "网站「${extReq.sourceHost.ifBlank { "当前页面" }}」请求打开外部应用（协议：${extReq.targetScheme}:）。\n\n是否允许本次跳转？",
                    fontSize = 13.sp,
                    color = palette.textSecondary,
                )
            },
            dismissButton = { TextButton(onClick = { pendingExternalRedirect = null }) { Text("拦截并留在浏览器", color = palette.textSecondary) } },
            confirmButton = {
                TextButton(onClick = {
                    val uriStr = extReq.rawUrl
                    pendingExternalRedirect = null
                    runCatching {
                        val intent = if (uriStr.startsWith("intent:", ignoreCase = true)) {
                            Intent.parseUri(uriStr, Intent.URI_INTENT_SCHEME)
                        } else {
                            Intent(Intent.ACTION_VIEW, Uri.parse(uriStr))
                        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                        context.startActivity(intent)
                    }.onFailure {
                        Toast.makeText(context, "未找到可处理该协议的外部应用", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("允许打开", color = palette.accent, fontWeight = FontWeight.Bold) }
            },
        )
    }

    // Per-Site Sensitive Permission Prompt (Camera / Mic / Location — always displays real host!)
    val permPrompt = pendingSitePermission
    if (permPrompt != null) {
        var rememberChoice by remember(permPrompt.host) { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = {
                permPrompt.onDecision(false, false)
                pendingSitePermission = null
            },
            containerColor = palette.bgSurface,
            title = { Text("网站权限申请", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "真实域名「${permPrompt.host}」正在申请访问：${permPrompt.permissions.joinToString("、")}",
                        fontSize = 13.sp,
                        color = palette.textSecondary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { rememberChoice = !rememberChoice }) {
                        Checkbox(checked = rememberChoice, onCheckedChange = { rememberChoice = it })
                        Text("记住对此网站的决定", fontSize = 12.5.sp, color = palette.textPrimary)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    permPrompt.onDecision(false, rememberChoice)
                    pendingSitePermission = null
                }) { Text("拒绝", color = palette.danger) }
            },
            confirmButton = {
                TextButton(onClick = {
                    permPrompt.onDecision(true, rememberChoice)
                    pendingSitePermission = null
                }) { Text("允许", color = palette.accent, fontWeight = FontWeight.Bold) }
            },
        )
    }

    // Strict SSL Certificate Error Notice (NEVER bypassed!)
    val sslHost = sslErrorNoticeHost
    if (sslHost != null) {
        AlertDialog(
            onDismissRequest = { sslErrorNoticeHost = null },
            containerColor = palette.bgSurface,
            title = { Text("安全警告：证书无效", fontWeight = FontWeight.Bold, color = palette.danger) },
            text = {
                Text(
                    text = "网站「$sslHost」的 HTTPS 安全证书验证未通过，可能存在劫持或证书过期风险。为保障安全，MikuMiku 浏览器已强制中止该不安全连接。",
                    fontSize = 13.sp,
                    color = palette.textSecondary,
                )
            },
            confirmButton = { TextButton(onClick = { sslErrorNoticeHost = null }) { Text("知道了", color = palette.accent, fontWeight = FontWeight.Bold) } },
        )
    }

    // Long-Press Link / Image Context Menu
    val lp = longPressTarget
    if (lp != null) {
        AlertDialog(
            onDismissRequest = { longPressTarget = null },
            containerColor = palette.bgSurface,
            title = {
                Text(
                    text = BrowserUrlHandler.extractHost(lp.url.ifBlank { lp.imageUrl }).ifBlank { "网页操作" },
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(lp.url.ifBlank { lp.imageUrl }, fontSize = 11.5.sp, color = palette.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(6.dp))
                    if (BrowserUrlHandler.isSafeWebUrl(lp.url)) {
                        LongPressRow("在新标签页打开") {
                            browserManager.tabManager.createNewTab(url = lp.url, isIncognito = activeTab?.isIncognito == true, select = true)
                            longPressTarget = null
                        }
                        LongPressRow("后台标签页打开") {
                            browserManager.tabManager.createNewTab(url = lp.url, isIncognito = activeTab?.isIncognito == true, select = false)
                            Toast.makeText(context, "已在后台打开标签页", Toast.LENGTH_SHORT).show()
                            longPressTarget = null
                        }
                        LongPressRow("复制链接地址") {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("url", lp.url))
                            Toast.makeText(context, "已复制链接", Toast.LENGTH_SHORT).show()
                            longPressTarget = null
                        }
                    }
                    if (BrowserUrlHandler.isSafeWebUrl(lp.imageUrl)) {
                        LongPressRow("查看原图") {
                            browserManager.tabManager.createNewTab(url = lp.imageUrl, isIncognito = activeTab?.isIncognito == true, select = true)
                            longPressTarget = null
                        }
                        LongPressRow("下载图片") {
                            val imgUrl = lp.imageUrl
                            val name = BrowserUrlHandler.resolveDownloadFileName(imgUrl, null, "image/jpeg")
                            pendingDownload = PendingDownloadConfirm(
                                url = imgUrl,
                                suggestedFileName = name,
                                mimeType = "image/*",
                                contentLength = -1L,
                                sourceHost = BrowserUrlHandler.extractHost(imgUrl),
                                pageUrl = activeTab?.url.orEmpty(),
                                userAgent = BrowserDownloadManager.DEFAULT_MOBILE_UA,
                                isApkWarning = false,
                            )
                            longPressTarget = null
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { longPressTarget = null }) { Text("取消", color = palette.textSecondary) } },
        )
    }
}

@Composable
private fun LongPressRow(label: String, onClick: () -> Unit) {
    val palette = LocalBiliPurePalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Text(label, fontSize = 14.sp, color = palette.textPrimary)
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun acquireOrCreateWebViewForTab(
    context: Context,
    tab: BrowserTab,
    browserManager: BrowserManager,
    isDarkUi: Boolean,
    onScrollDelta: (dy: Int, scrollY: Int) -> Unit,
    onShowCustomView: (View, WebChromeClient.CustomViewCallback) -> Unit,
    onHideCustomView: () -> Unit,
    onPendingDownload: (PendingDownloadConfirm) -> Unit,
    onExternalRedirect: (ExternalAppRedirectRequest) -> Unit,
    onSitePermissionPrompt: (SitePermissionPrompt) -> Unit,
    onLongPressTarget: (BrowserLongPressTarget) -> Unit,
    onSslError: (host: String) -> Unit,
    onWebError: (message: String) -> Unit,
    onRenderCrash: () -> Unit,
): WebView {
    browserManager.tabManager.getLiveWebView(tab.id)?.let { return it }

    val webView = WebView(context)
    // CRITICAL: Attach isolated ProfileStore profile BEFORE any loadUrl / settings interaction!
    browserManager.privacyManager.attachProfile(webView, isIncognito = tab.isIncognito)
    browserManager.privacyManager.applyCookiePolicy(
        webView = webView,
        isIncognito = tab.isIncognito,
        blockThirdPartyCookies = browserManager.settings.state.value.blockThirdPartyCookies,
    )

    webView.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        databaseEnabled = false
        // STRICT SECURITY: Never allow local file/content URI reads from web pages!
        allowFileAccess = false
        allowContentAccess = false
        @Suppress("DEPRECATION")
        allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        allowUniversalAccessFromFileURLs = false
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
        useWideViewPort = true
        loadWithOverviewMode = true
        mediaPlaybackRequiresUserGesture = true
        javaScriptCanOpenWindowsAutomatically = false
        setSupportMultipleWindows(true)
        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        cacheMode = if (tab.isIncognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
    }

    applyDynamicWebViewSettings(webView, tab, browserManager, isDarkUi)

    webView.setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
        onScrollDelta(scrollY - oldScrollY, scrollY)
    }

    webView.setOnLongClickListener { v ->
        val hit = (v as? WebView)?.hitTestResult ?: return@setOnLongClickListener false
        val extra = hit.extra.orEmpty()
        when (hit.type) {
            WebView.HitTestResult.SRC_ANCHOR_TYPE -> {
                if (BrowserUrlHandler.isSafeWebUrl(extra)) {
                    onLongPressTarget(BrowserLongPressTarget(BrowserLongPressTarget.LongPressType.LINK, url = extra))
                    true
                } else false
            }
            WebView.HitTestResult.IMAGE_TYPE -> {
                if (BrowserUrlHandler.isSafeWebUrl(extra)) {
                    onLongPressTarget(BrowserLongPressTarget(BrowserLongPressTarget.LongPressType.IMAGE, url = "", imageUrl = extra))
                    true
                } else false
            }
            WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                if (BrowserUrlHandler.isSafeWebUrl(extra)) {
                    onLongPressTarget(BrowserLongPressTarget(BrowserLongPressTarget.LongPressType.IMAGE_LINK, url = extra, imageUrl = extra))
                    true
                } else false
            }
            else -> false
        }
    }

    webView.setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
        if (!BrowserUrlHandler.isSafeWebUrl(url)) return@setDownloadListener
        val fileName = BrowserUrlHandler.resolveDownloadFileName(url, contentDisposition, mimetype)
        val isApk = fileName.lowercase().endsWith(".apk") ||
            mimetype.equals("application/vnd.android.package-archive", ignoreCase = true)
        onPendingDownload(
            PendingDownloadConfirm(
                url = url,
                suggestedFileName = fileName,
                mimeType = mimetype.orEmpty(),
                contentLength = contentLength,
                sourceHost = BrowserUrlHandler.extractHost(url),
                pageUrl = webView.url.orEmpty(),
                userAgent = userAgent.orEmpty().ifBlank { BrowserDownloadManager.DEFAULT_MOBILE_UA },
                isApkWarning = isApk,
            )
        )
    }

    webView.webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            browserManager.tabManager.updateTab(tab.id) {
                it.copy(progress = newProgress, isLoading = newProgress < 100)
            }
        }

        override fun onReceivedTitle(view: WebView?, title: String?) {
            val clean = title?.trim().orEmpty()
            if (clean.isNotBlank()) {
                browserManager.tabManager.updateTab(tab.id) { it.copy(title = clean) }
                val curUrl = view?.url.orEmpty()
                if (BrowserUrlHandler.isSafeWebUrl(curUrl)) {
                    browserManager.historyManager.recordVisit(clean, curUrl, isIncognito = tab.isIncognito)
                }
            }
        }

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            if (view != null && callback != null) {
                onShowCustomView(view, callback)
            }
        }

        override fun onHideCustomView() {
            onHideCustomView()
        }

        override fun onCreateWindow(
            view: WebView?,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message?,
        ): Boolean {
            val host = BrowserUrlHandler.extractHost(view?.url)
            val siteBlockPopups = browserManager.permissionManager.getSiteSetting(host).blockPopupsOverride
                ?: browserManager.settings.state.value.blockPopups
            if (!isUserGesture && siteBlockPopups) {
                return false
            }
            val href = view?.hitTestResult?.extra.orEmpty()
            if (BrowserUrlHandler.isSafeWebUrl(href)) {
                browserManager.tabManager.createNewTab(url = href, isIncognito = tab.isIncognito, select = true)
                return false
            }
            return false
        }

        override fun onPermissionRequest(request: PermissionRequest?) {
            if (request == null) return
            val host = BrowserUrlHandler.extractHost(request.origin?.toString())
            val resources = request.resources ?: emptyArray()
            if (host.isBlank() || resources.isEmpty()) {
                request.deny()
                return
            }
            when (browserManager.permissionManager.decisionForWebResources(host, resources)) {
                SitePermissionDecision.ALLOW -> request.grant(resources)
                SitePermissionDecision.DENY -> request.deny()
                SitePermissionDecision.ASK -> {
                    onSitePermissionPrompt(
                        SitePermissionPrompt(
                            host = host,
                            permissions = browserManager.permissionManager.friendlyResourceLabels(resources),
                            onDecision = { granted, remember ->
                                if (remember) {
                                    browserManager.permissionManager.recordWebResourcesDecision(host, resources, granted)
                                }
                                if (granted) request.grant(resources) else request.deny()
                            },
                        )
                    )
                }
            }
        }

        override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
            if (origin.isNullOrBlank() || callback == null) return
            val host = BrowserUrlHandler.extractHost(origin)
            when (browserManager.permissionManager.decisionForGeolocation(host)) {
                SitePermissionDecision.ALLOW -> callback.invoke(origin, true, false)
                SitePermissionDecision.DENY -> callback.invoke(origin, false, false)
                SitePermissionDecision.ASK -> {
                    onSitePermissionPrompt(
                        SitePermissionPrompt(
                            host = host.ifBlank { origin },
                            permissions = listOf("精确位置"),
                            onDecision = { granted, remember ->
                                if (remember) {
                                    browserManager.permissionManager.recordGeolocationDecision(host, granted)
                                }
                                callback.invoke(origin, granted, false)
                            },
                        )
                    )
                }
            }
        }
    }

    webView.webViewClient = object : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
            if (request == null) return null
            val reqUrl = request.url?.toString().orEmpty()
            val curTab = browserManager.tabManager.tabs.value.firstOrNull { it.id == tab.id }
            val pageHost = BrowserUrlHandler.extractHost(curTab?.url)
            val cfg = browserManager.settings.state.value
            val reason = browserManager.adBlocker.evaluateRequest(
                requestUrl = reqUrl,
                pageHost = pageHost,
                isMainFrame = request.isForMainFrame,
                adBlockEnabled = cfg.adBlockEnabled,
                trackerBlockEnabled = cfg.trackerBlockEnabled,
            )
            if (reason != com.bilipure.music.core.browser.BrowserAdBlocker.BlockReason.NONE) {
                browserManager.tabManager.updateTab(tab.id) { it.copy(blockedAdsCount = it.blockedAdsCount + 1) }
                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
            }
            return null
        }

        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
            val targetUrl = request?.url?.toString().orEmpty()
            if (targetUrl.isBlank()) return true
            if (BrowserUrlHandler.isSafeWebUrl(targetUrl)) {
                return false
            }
            if (BrowserUrlHandler.isExternalAppScheme(targetUrl)) {
                val scheme = BrowserUrlHandler.extractScheme(targetUrl)
                val sourceHost = BrowserUrlHandler.extractHost(view?.url)
                if (browserManager.settings.state.value.blockExternalAppAutoJump) {
                    onExternalRedirect(
                        ExternalAppRedirectRequest(
                            rawUrl = targetUrl,
                            targetScheme = scheme,
                            sourceHost = sourceHost,
                            description = targetUrl,
                        )
                    )
                } else {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                return true
            }
            return true
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            val cleanUrl = url.orEmpty()
            val host = BrowserUrlHandler.extractHost(cleanUrl)
            val siteSetting = browserManager.permissionManager.getSiteSetting(host)
            if (view != null && view.settings.javaScriptEnabled != siteSetting.jsEnabled) {
                view.settings.javaScriptEnabled = siteSetting.jsEnabled
            }
            browserManager.tabManager.updateTab(tab.id) {
                it.copy(
                    url = cleanUrl.ifBlank { it.url },
                    isLoading = true,
                    progress = 10,
                    canGoBack = view?.canGoBack() ?: it.canGoBack,
                    canGoForward = view?.canGoForward() ?: it.canGoForward,
                    securityState = BrowserUrlHandler.securityStateForUrl(cleanUrl),
                    blockedAdsCount = 0,
                )
            }
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            val cleanUrl = url.orEmpty()
            val pageTitle = view?.title?.trim().orEmpty().ifBlank { BrowserUrlHandler.extractHost(cleanUrl) }
            browserManager.tabManager.updateTab(tab.id) {
                it.copy(
                    url = cleanUrl.ifBlank { it.url },
                    title = pageTitle.ifBlank { it.title },
                    isLoading = false,
                    progress = 100,
                    canGoBack = view?.canGoBack() ?: false,
                    canGoForward = view?.canGoForward() ?: false,
                    securityState = BrowserUrlHandler.securityStateForUrl(cleanUrl),
                )
            }
            if (BrowserUrlHandler.isSafeWebUrl(cleanUrl)) {
                browserManager.historyManager.recordVisit(pageTitle, cleanUrl, isIncognito = tab.isIncognito)
            }
            // Restore saved scroll position if this tab was revived from LRU pool eviction
            val curTab = browserManager.tabManager.tabs.value.firstOrNull { it.id == tab.id }
            if (curTab != null && curTab.scrollY > 0 && view != null && view.scrollY == 0) {
                view.postDelayed({ runCatching { view.scrollTo(0, curTab.scrollY) } }, 160L)
            }
        }

        override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
            // STRICT SECURITY: NEVER call handler.proceed()!
            handler?.cancel()
            val host = BrowserUrlHandler.extractHost(error?.url ?: view?.url).ifBlank { "当前站点" }
            browserManager.tabManager.updateTab(tab.id) {
                it.copy(isLoading = false, securityState = BrowserSecurityState.SSL_ERROR)
            }
            onSslError(host)
        }

        override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
            if (request?.isForMainFrame == true) {
                val desc = error?.description?.toString().orEmpty().ifBlank { "网络连接失败" }
                browserManager.tabManager.updateTab(tab.id) { it.copy(isLoading = false) }
                onWebError("无法加载页面：$desc")
            }
        }

        override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
            browserManager.tabManager.onRenderProcessCrashed(tab.id)
            onRenderCrash()
            return true
        }
    }

    // Restore navigation state if evicted earlier
    val savedBundle = browserManager.tabManager.getSavedBundle(tab.id)
    if (savedBundle != null) {
        runCatching { webView.restoreState(savedBundle) }
    }

    browserManager.tabManager.registerLiveWebView(tab.id, webView)
    return webView
}

private fun applyDynamicWebViewSettings(
    webView: WebView,
    tab: BrowserTab,
    browserManager: BrowserManager,
    isDarkUi: Boolean,
) {
    val cfg = browserManager.settings.state.value
    val s = webView.settings
    val targetUa = if (tab.isDesktopMode) DESKTOP_USER_AGENT else BrowserDownloadManager.DEFAULT_MOBILE_UA
    if (s.userAgentString != targetUa) {
        s.userAgentString = targetUa
    }
    if (s.textZoom != cfg.fontSizePercent) {
        s.textZoom = cfg.fontSizePercent.coerceIn(75, 150)
    }
    val wantDark = cfg.forceWebDarkMode || isDarkUi
    if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
        runCatching { WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, wantDark) }
    }
    browserManager.privacyManager.applyCookiePolicy(
        webView = webView,
        isIncognito = tab.isIncognito,
        blockThirdPartyCookies = cfg.blockThirdPartyCookies,
    )
}

private fun decodeJsJsonString(raw: String?): String {
    if (raw.isNullOrBlank() || raw == "null") return ""
    val unquoted = if (raw.length >= 2 && raw.startsWith("\"") && raw.endsWith("\"")) {
        raw.substring(1, raw.length - 1)
    } else raw
    return unquoted
        .replace("\\u003C", "<")
        .replace("\\u003c", "<")
        .replace("\\u003E", ">")
        .replace("\\u003e", ">")
        .replace("\\n", "\n")
        .replace("\\t", "\t")
        .replace("\\\"", "\"")
        .replace("\\\\", "\\")
}
