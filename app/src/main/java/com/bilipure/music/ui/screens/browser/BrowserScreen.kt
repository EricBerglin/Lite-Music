package com.bilipure.music.ui.screens.browser

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.bilipure.music.core.browser.BrowserAddressBarPosition
import com.bilipure.music.core.browser.BrowserAiAssistant
import com.bilipure.music.core.browser.BrowserAutoplayPolicy
import com.bilipure.music.core.browser.BrowserDownloadItem
import com.bilipure.music.core.browser.BrowserDownloadManager
import com.bilipure.music.core.browser.BrowserExtensionId
import com.bilipure.music.core.browser.BrowserLaunchRequest
import com.bilipure.music.core.browser.BrowserLongPressTarget
import com.bilipure.music.core.browser.BrowserManager
import com.bilipure.music.core.browser.BrowserProtectionLevel
import com.bilipure.music.core.browser.BrowserSecurityState
import com.bilipure.music.core.browser.BrowserTab
import com.bilipure.music.core.browser.BrowserTabManager
import com.bilipure.music.core.browser.BrowserUrlHandler
import com.bilipure.music.core.browser.ExternalAppRedirectRequest
import com.bilipure.music.core.browser.GeckoRuntimeHost
import com.bilipure.music.core.browser.PendingDownloadConfirm
import com.bilipure.music.core.browser.ReaderBlock
import com.bilipure.music.core.browser.SitePermissionDecision
import com.bilipure.music.core.browser.SitePermissionPrompt
import com.bilipure.music.core.browser.WebReaderArticle
import com.bilipure.music.core.ebook.EbookRepository
import com.bilipure.music.ui.screens.ebook.CustomTabsHelper
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.MediaSession
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private enum class BrowserSubView {
    NONE,
    TABS,
    HISTORY,
    BOOKMARKS,
    DOWNLOADS,
    EXTENSIONS,
    SETTINGS,
}

/**
 * MikuMiku Unified Native Browser powered exclusively by Mozilla GeckoView:
 * - Lazy singleton `GeckoRuntime` (`GeckoRuntimeHost`), per-tab `GeckoSession` LRU pool
 * - Built-in WebExtension (`mikumiku-toolkit@bilipure.music`) powering official Mozilla Readability,
 *   Zhihu visible-DOM extraction, page cleaner, smart dark mode, bilingual translation, image lightbox & font tuner
 * - Via × Firefox × Safari UI: TOP/BOTTOM address bar toggle, floating 5-icon bottom bar with swipe/double-tap/long-press gestures,
 *   Safari card tabs (Normal/Incognito, Pin, Reorder, Swipe-close, Restore), TTS Reader Mode, 11-action AI Assistant,
 *   Extension Center & complete 9-section Settings Center.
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
    val savedArticles by browserManager.settings.savedArticles.collectAsState()
    val bookmarks by browserManager.bookmarkManager.bookmarks.collectAsState()
    val quickDials by browserManager.bookmarkManager.quickDials.collectAsState()
    val history by browserManager.historyManager.history.collectAsState()
    val downloads by browserManager.downloadManager.downloads.collectAsState()

    val activeTab = remember(tabs, activeTabId) {
        tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
    }

    // Sync runtime settings whenever theme or settings change
    LaunchedEffect(settings, palette.isDark) {
        if (GeckoRuntimeHost.isInitialized) {
            browserManager.syncRuntimeSettings(palette.isDark)
        }
    }

    var subView by remember { mutableStateOf(BrowserSubView.NONE) }
    var isEditingAddress by remember { mutableStateOf(false) }
    var showMenuSheet by remember { mutableStateOf(false) }
    var showToolboxSheet by remember { mutableStateOf(false) }
    var showAiSheet by remember { mutableStateOf(false) }
    var showTabHistorySheet by remember { mutableStateOf(false) }
    var showOfflineArticlesSheet by remember { mutableStateOf(false) }
    var pendingAiAction by remember { mutableStateOf<BrowserAiAssistant.Action?>(null) }
    var aiSelectedText by remember { mutableStateOf("") }
    var readerArticle by remember { mutableStateOf<WebReaderArticle?>(null) }
    var lightboxState by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }

    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var findMatchInfo by remember { mutableStateOf("") }

    var barsVisible by remember { mutableStateOf(true) }
    var webVideoFullscreen by remember { mutableStateOf(false) }
    var immersiveChromeHidden by remember(launchRequest) { mutableStateOf(launchRequest.immersiveMode) }

    var pendingDownload by remember { mutableStateOf<PendingDownloadConfirm?>(null) }
    var completedEbookBanner by remember { mutableStateOf<BrowserDownloadItem?>(null) }
    var pendingExternalRedirect by remember { mutableStateOf<ExternalAppRedirectRequest?>(null) }
    var pendingSitePermission by remember { mutableStateOf<SitePermissionPrompt?>(null) }
    var longPressTarget by remember { mutableStateOf<BrowserLongPressTarget?>(null) }
    var sslErrorNoticeHost by remember { mutableStateOf<String?>(null) }
    var lastWebError by remember { mutableStateOf<String?>(null) }
    var sessionReloadTick by remember { mutableIntStateOf(0) }
    var geckoViewRef by remember { mutableStateOf<GeckoView?>(null) }

    // Async request bridge for WebExtension page text extraction
    val pendingTextRequests = remember { ConcurrentHashMap<String, CompletableDeferred<Pair<String, String>>>() }

    LaunchedEffect(Unit) {
        browserManager.downloadManager.completedEbookEvents.collect { completed ->
            completedEbookBanner = completed
        }
    }

    DisposableEffect(Unit) {
        browserManager.tabManager.resumeActiveSession()
        onDispose {
            activeTab?.let { browserManager.tabManager.captureThumbnailAsync(it.id, geckoViewRef) }
            geckoViewRef?.releaseSession()
            browserManager.tabManager.pauseAllSessions()
        }
    }

    fun getCurrentSession(): GeckoSession? = activeTab?.let { browserManager.tabManager.getLiveSession(it.id) }

    fun navigateActiveTab(rawInput: String) {
        val tab = activeTab ?: return
        lastWebError = null
        sslErrorNoticeHost = null
        readerArticle = null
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
                        readerAvailable = false,
                    )
                }
                if (url != BrowserTab.ABOUT_HOME_URL) {
                    browserManager.tabManager.getLiveSession(tab.id)?.loadUri(url)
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
                        readerAvailable = false,
                    )
                }
                browserManager.tabManager.getLiveSession(tab.id)?.loadUri(url)
            }
        }
    }

    fun requestReaderExtraction(tabId: String) {
        val sent = browserManager.tabManager.postExtensionMessage(
            tabId,
            JSONObject().put("type", "extract_reader"),
        )
        if (!sent) {
            Toast.makeText(context, "页面仍在加载中，请稍候再试阅读模式", Toast.LENGTH_SHORT).show()
        }
    }

    suspend fun requestPageTextFromExtension(tabId: String): Pair<String, String> {
        val reqId = "req_${System.nanoTime()}"
        val deferred = CompletableDeferred<Pair<String, String>>()
        pendingTextRequests[reqId] = deferred
        val sent = browserManager.tabManager.postExtensionMessage(
            tabId,
            JSONObject().put("type", "extract_page_text").put("requestId", reqId),
        )
        if (!sent) {
            pendingTextRequests.remove(reqId)
            return "" to ""
        }
        return withTimeoutOrNull(3500L) { deferred.await() }.also {
            pendingTextRequests.remove(reqId)
        } ?: ("" to "")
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

    fun copyActiveUrl() {
        val tab = activeTab ?: return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("url", tab.url))
        Toast.makeText(context, "已复制链接", Toast.LENGTH_SHORT).show()
    }

    fun shareActiveUrl() {
        val tab = activeTab ?: return
        if (BrowserUrlHandler.isSafeWebUrl(tab.url)) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, tab.title)
                putExtra(Intent.EXTRA_TEXT, "${tab.title}\n${tab.url}")
            }
            runCatching { context.startActivity(Intent.createChooser(intent, "分享网页")) }
        }
    }

    val isZLibraryMode = launchRequest.sourceTag == "zlibrary"
    var showZLibRouteSheet by remember { mutableStateOf(false) }
    val zLibPrefs = remember(context) {
        context.applicationContext.getSharedPreferences("miku_zlib_prefs", Context.MODE_PRIVATE)
    }
    var savedZLibCustomUrl by remember(zLibPrefs) {
        mutableStateOf(zLibPrefs.getString("custom_domain", "").orEmpty())
    }

    // Relax GeckoView cross-subdomain cookie partitioning while using Z-Library so Online Reader works after login
    DisposableEffect(isZLibraryMode, settings, palette.isDark) {
        if (isZLibraryMode) {
            GeckoRuntimeHost.getOrCreate(context, settings)
            GeckoRuntimeHost.applyRelaxedSiteCookieMode(true, settings, palette.isDark)
        }
        onDispose {
            if (isZLibraryMode) {
                GeckoRuntimeHost.applyRelaxedSiteCookieMode(false, settings, palette.isDark)
            }
        }
    }

    fun handleBackAction() {
        when {
            lightboxState != null -> lightboxState = null
            webVideoFullscreen -> {
                getCurrentSession()?.exitFullScreen()
                webVideoFullscreen = false
            }
            readerArticle != null -> readerArticle = null
            subView != BrowserSubView.NONE -> subView = BrowserSubView.NONE
            showFindBar -> {
                showFindBar = false
                findQuery = ""
                findMatchInfo = ""
                activeTab?.let {
                    browserManager.tabManager.postExtensionMessage(it.id, JSONObject().put("type", "find_clear"))
                }
            }
            isEditingAddress -> isEditingAddress = false
            else -> {
                val tab = activeTab
                val session = getCurrentSession()
                if (tab != null && !tab.isHomePage && tab.canGoBack && session != null) {
                    session.goBack()
                } else if (isZLibraryMode && tab != null && tabs.size > 1) {
                    // Close online-reader child tab smoothly back to the book detail tab
                    browserManager.tabManager.closeTab(tab.id)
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
    val isTopAddressBar = settings.addressBarPosition == BrowserAddressBarPosition.TOP
    val readingLabel = if (launchRequest.sourceTag == "novel_site") {
        launchRequest.titleHint.takeIf {
            it.startsWith("线路") || it == "Z-Library"
        } ?: "阅读专区"
    } else null

    @Composable
    fun RenderAddressBar(tab: BrowserTab, top: Boolean) {
        BrowserAddressBar(
            tab = tab,
            isEditingAddress = isEditingAddress && readingLabel == null,
            isTopPosition = top,
            readingLabel = readingLabel,
            isBookmarked = isCurrentBookmarked,
            bookmarks = bookmarks,
            history = history,
            onEditingChange = { isEditingAddress = it && readingLabel == null },
            onSubmitInput = { navigateActiveTab(it) },
            onReloadOrStop = {
                val session = getCurrentSession()
                if (tab.isLoading) {
                    session?.stop()
                } else if (!tab.isHomePage) {
                    lastWebError = null
                    session?.reload()
                }
            },
            onOpenSecurityInfo = { showToolboxSheet = true },
            onToggleReaderMode = {
                if (readerArticle != null) readerArticle = null else requestReaderExtraction(tab.id)
            },
            onCopyUrl = { copyActiveUrl() },
            onShareUrl = { shareActiveUrl() },
            onToggleBookmark = {
                if (!tab.isHomePage) {
                    val added = browserManager.bookmarkManager.toggleBookmark(tab.title, tab.url)
                    Toast.makeText(context, if (added) "已收藏网页" else "已取消收藏", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }

    val isFrostedImmersive = immersiveChromeHidden && !webVideoFullscreen
    val hostActivity: android.app.Activity? = remember(context) {
        var c: android.content.Context = context
        while (c is android.content.ContextWrapper) {
            if (c is android.app.Activity) break
            c = c.baseContext
        }
        c as? android.app.Activity
    }
    DisposableEffect(hostActivity, isFrostedImmersive, palette.isDark) {
        if (isFrostedImmersive) {
            hostActivity?.window?.let { win ->
                androidx.core.view.WindowCompat.getInsetsController(win, win.decorView).isAppearanceLightStatusBars = false
            }
        }
        onDispose {
            if (isFrostedImmersive) {
                hostActivity?.window?.let { win ->
                    androidx.core.view.WindowCompat.getInsetsController(win, win.decorView).isAppearanceLightStatusBars = !palette.isDark
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isFrostedImmersive) androidx.compose.ui.graphics.Color(0xFF1C1D22) else palette.bgCanvas),
    ) {
        if (activeTab != null) {
            val hideChrome = settings.fullScreenMode || webVideoFullscreen || immersiveChromeHidden
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (isFrostedImmersive) Modifier.statusBarsPadding() else Modifier),
            ) {
                // Top Address Bar (when TOP layout selected)
                if (isTopAddressBar) {
                    val showTop = !hideChrome && (barsVisible || isEditingAddress || activeTab.isHomePage || showFindBar)
                    AnimatedVisibility(
                        visible = showTop,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        RenderAddressBar(activeTab, top = true)
                    }
                }

                // In-Page Find Bar
                AnimatedVisibility(visible = showFindBar && !hideChrome) {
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
                                if (q.isBlank()) {
                                    findMatchInfo = ""
                                    browserManager.tabManager.postExtensionMessage(activeTab.id, JSONObject().put("type", "find_clear"))
                                } else {
                                    browserManager.tabManager.postExtensionMessage(
                                        activeTab.id,
                                        JSONObject().put("type", "find_in_page").put("query", q).put("backwards", false),
                                    )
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
                            modifier = Modifier.size(22.dp).clickable {
                                if (findQuery.isNotBlank()) {
                                    browserManager.tabManager.postExtensionMessage(
                                        activeTab.id,
                                        JSONObject().put("type", "find_in_page").put("query", findQuery).put("backwards", true),
                                    )
                                }
                            },
                        )
                        Icon(
                            Icons.Outlined.KeyboardArrowDown,
                            contentDescription = "下一个",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(22.dp).clickable {
                                if (findQuery.isNotBlank()) {
                                    browserManager.tabManager.postExtensionMessage(
                                        activeTab.id,
                                        JSONObject().put("type", "find_in_page").put("query", findQuery).put("backwards", false),
                                    )
                                }
                            },
                        )
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = "关闭查找",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(20.dp).clickable {
                                showFindBar = false
                                findQuery = ""
                                findMatchInfo = ""
                                browserManager.tabManager.postExtensionMessage(activeTab.id, JSONObject().put("type", "find_clear"))
                            },
                        )
                    }
                }

                // Main Content Viewport: Minimalist Home OR Mozilla GeckoView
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
                            bookmarks = bookmarks,
                            isIncognito = activeTab.isIncognito,
                            onSubmitQuery = { navigateActiveTab(it) },
                            onOpenUrl = { navigateActiveTab(it) },
                            onOpenBookmarks = { subView = BrowserSubView.BOOKMARKS },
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
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                GeckoView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                    geckoViewRef = this
                                }
                            },
                            update = { view ->
                                geckoViewRef = view
                                val session = acquireOrCreateGeckoSessionForTab(
                                    context = context,
                                    tab = activeTab,
                                    browserManager = browserManager,
                                    isDarkUi = palette.isDark,
                                    relaxedReaderMode = isZLibraryMode,
                                    onPauseMusicForWebMedia = onPauseMusicForWebMedia,
                                    onScrollBarsToggle = { show ->
                                        if (settings.autoHideToolbars && !settings.fullScreenMode && !webVideoFullscreen) {
                                            barsVisible = show
                                        }
                                    },
                                    onFullScreenChange = { fs ->
                                        webVideoFullscreen = fs
                                        if (fs) onPauseMusicForWebMedia()
                                    },
                                    onPendingDownload = { confirm -> pendingDownload = confirm },
                                    onExternalRedirect = { req -> pendingExternalRedirect = req },
                                    onSitePermissionPrompt = { prompt -> pendingSitePermission = prompt },
                                    onLongPressTarget = { target -> longPressTarget = target },
                                    onSslError = { host -> sslErrorNoticeHost = host },
                                    onWebError = { msg -> lastWebError = msg },
                                    onReaderArticleReady = { article ->
                                        if (article != null) {
                                            readerArticle = article
                                        } else {
                                            Toast.makeText(context, "当前网页暂未识别到可排版的正文内容", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onAutoReaderAvailable = { tabId ->
                                        if (browserManager.settings.state.value.autoEnterReaderMode && readerArticle == null) {
                                            requestReaderExtraction(tabId)
                                        }
                                    },
                                    onPageTextResult = { reqId, text, selection ->
                                        pendingTextRequests.remove(reqId)?.complete(text to selection)
                                    },
                                    onOpenImageLightbox = { images, idx ->
                                        if (images.isNotEmpty()) lightboxState = images to idx
                                    },
                                    onFindResult = { found, query ->
                                        findMatchInfo = if (found) "已找到" else if (query.isNotBlank()) "无匹配" else ""
                                    },
                                    onSessionCrashed = {
                                        Toast.makeText(context, "GeckoView 网页渲染进程已自动恢复", Toast.LENGTH_SHORT).show()
                                        sessionReloadTick++
                                    },
                                )
                                if (view.session !== session) {
                                    runCatching { view.releaseSession() }
                                    view.setSession(session)
                                    session.setActive(true)
                                    session.setFocused(true)
                                }
                                val _keepTick = sessionReloadTick
                            },
                        )

                        // Friendly Error Overlay (never blank screen!)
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
                                Text("页面暂时无法加载", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                Text(
                                    text = "$errMsg\n可尝试重新加载，或通过官方外部入口 / Custom Tabs 访问。",
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = palette.textSecondary,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = {
                                        lastWebError = null
                                        getCurrentSession()?.reload()
                                    }) { Text("重试加载", color = palette.accent, fontWeight = FontWeight.Bold) }
                                    TextButton(onClick = {
                                        CustomTabsHelper.openUrl(context, activeTab.url)
                                    }) { Text("官方外部打开", color = palette.textPrimary) }
                                    TextButton(onClick = { lastWebError = null }) { Text("关闭", color = palette.textMuted) }
                                }
                            }
                        }
                    }

                    // Completed Ebook Download Action Bar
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
                            }) { Text("打开", color = palette.textPrimary, fontSize = 12.sp) }
                            TextButton(onClick = { completedEbookBanner = null }) {
                                Text("完成", color = palette.textMuted, fontSize = 12.sp)
                            }
                        }
                    }

                    // Minimal floating exit-fullscreen pill (hidden in pure immersive app mode)
                    if (hideChrome && !immersiveChromeHidden) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(14.dp)
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(palette.bgSurface.copy(alpha = 0.85f))
                                .border(0.6.dp, palette.divider, CircleShape)
                                .clickable {
                                    if (webVideoFullscreen) {
                                        getCurrentSession()?.exitFullScreen()
                                        webVideoFullscreen = false
                                    } else {
                                        browserManager.settings.update { it.copy(fullScreenMode = false) }
                                        barsVisible = true
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.FullscreenExit, contentDescription = "退出全屏", tint = palette.textPrimary, modifier = Modifier.size(19.dp))
                        }
                    }
                }

                // Bottom Address Bar (when BOTTOM layout selected)
                if (!isTopAddressBar) {
                    val showBottomAddr = !hideChrome && (barsVisible || isEditingAddress || activeTab.isHomePage || showFindBar)
                    AnimatedVisibility(
                        visible = showBottomAddr,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        RenderAddressBar(activeTab, top = false)
                    }
                }

                // Floating 5-Icon Bottom Toolbar
                val showBottomBar = !hideChrome && (barsVisible || activeTab.isHomePage)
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
                        enableSwipeSwitchTab = settings.gestureToolbarSwipeTab,
                        enableDoubleTapTop = settings.gestureDoubleTapTop,
                        onBack = { handleBackAction() },
                        onLongPressBack = { showTabHistorySheet = true },
                        onForward = { if (activeTab.canGoForward) getCurrentSession()?.goForward() },
                        onHome = { navigateActiveTab(browserManager.tabManager.initialHomeUrl()) },
                        onOpenTabs = {
                            browserManager.tabManager.captureThumbnailAsync(activeTab.id, geckoViewRef)
                            subView = BrowserSubView.TABS
                        },
                        onOpenMenu = { showMenuSheet = true },
                        onLongPressMenu = {
                            if (!activeTab.isHomePage) requestReaderExtraction(activeTab.id) else subView = BrowserSubView.SETTINGS
                        },
                        onSwipeSwitchTab = { delta ->
                            if (browserManager.tabManager.switchRelativeTab(delta)) {
                                readerArticle = null
                                lastWebError = null
                            }
                        },
                        onDoubleTapTop = {
                            if (!activeTab.isHomePage) {
                                browserManager.tabManager.postExtensionMessage(activeTab.id, JSONObject().put("type", "scroll_to_top"))
                            }
                        },
                    )
                }
            }
        }

        // Compact floating quick-tool pill in Z-Library immersive mode (switch fast mirror / personal domain / reload)
        if (isZLibraryMode && !webVideoFullscreen && activeTab != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 14.dp, bottom = 14.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(androidx.compose.ui.graphics.Color(0xCC16161C))
                    .border(0.7.dp, androidx.compose.ui.graphics.Color(0x38FFFFFF), RoundedCornerShape(18.dp))
                    .clickable { showZLibRouteSheet = true }
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = "线路与工具",
                    tint = androidx.compose.ui.graphics.Color(0xFFE9D5FF),
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "线路 · 刷新",
                    color = androidx.compose.ui.graphics.Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // Z-Library Mirror & Personal Domain Sheet
        if (showZLibRouteSheet && isZLibraryMode) {
            var customInput by remember(showZLibRouteSheet) { mutableStateOf(savedZLibCustomUrl) }
            val officialMirrors = remember {
                listOf(
                    "推荐镜像 · z-lib.gd" to "https://z-lib.gd/",
                    "备用镜像 · z-lib.fm" to "https://z-lib.fm/",
                    "中文镜像 · zh.z-library.sk" to "https://zh.z-library.sk/",
                    "备用镜像 · 1lib.sk" to "https://1lib.sk/",
                    "原默认入口 · z-lib.by" to "https://z-lib.by/",
                )
            }
            ModalBottomSheet(
                onDismissRequest = { showZLibRouteSheet = false },
                containerColor = palette.bgSurface,
                contentColor = palette.textPrimary,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 6.dp)
                        .padding(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Z-Library 线路与阅读工具", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    Text(
                        "已为 Z-Library 自动放开跨子域 Cookie、存储权限与在线阅读新窗口支持。若加载偏慢，建议切换镜像或填入登录后的个人专属域名（Personal Domain）。",
                        fontSize = 12.5.sp,
                        color = palette.textSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.accentSoft)
                                .clickable {
                                    showZLibRouteSheet = false
                                    getCurrentSession()?.reload()
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("刷新当前页", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.accent)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.bgElevated)
                                .clickable {
                                    showZLibRouteSheet = false
                                    val targetUrl = activeTab?.url?.takeIf { BrowserUrlHandler.isSafeWebUrl(it) } ?: launchRequest.initialUrl
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                                    }
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("系统浏览器打开", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary)
                        }
                    }

                    // Personal domain input
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.bgElevated)
                            .border(0.7.dp, palette.divider, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicTextField(
                            value = customInput,
                            onValueChange = { customInput = it },
                            singleLine = true,
                            textStyle = TextStyle(color = palette.textPrimary, fontSize = 13.5.sp),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier.weight(1f),
                            decorationBox = { inner ->
                                if (customInput.isBlank()) {
                                    Text("填入你的专属个人域名（如 https://xxx.sk）", fontSize = 13.sp, color = palette.textMuted)
                                }
                                inner()
                            },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "保存并访问",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accent,
                            modifier = Modifier
                                .clickable {
                                    val raw = customInput.trim()
                                    val normalized = if (raw.isBlank()) "" else if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
                                    zLibPrefs.edit().putString("custom_domain", normalized).apply()
                                    savedZLibCustomUrl = normalized
                                    showZLibRouteSheet = false
                                    if (normalized.isNotBlank()) {
                                        navigateActiveTab(normalized)
                                        Toast.makeText(context, "已保存为默认 Z-Library 域名", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.bgElevated),
                    ) {
                        officialMirrors.forEachIndexed { idx, (label, url) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        zLibPrefs.edit().putString("custom_domain", url).apply()
                                        savedZLibCustomUrl = url
                                        showZLibRouteSheet = false
                                        navigateActiveTab(url)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(label, fontSize = 14.sp, color = palette.textPrimary)
                                if (activeTab?.url?.contains(BrowserUrlHandler.extractHost(url), ignoreCase = true) == true) {
                                    Text("当前", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.accent)
                                }
                            }
                            if (idx < officialMirrors.lastIndex) {
                                HorizontalDivider(color = palette.divider.copy(alpha = 0.6f), thickness = 0.5.dp)
                            }
                        }
                    }
                }
            }
        }

        // Mozilla Readability Native Reader Mode Overlay
        val article = readerArticle
        if (article != null) {
            val savedPos = remember(article.url) { browserManager.settings.getReaderProgress(article.url) }
            val isSaved = remember(article.url, savedArticles) { savedArticles.any { it.url == article.url } }
            BrowserReaderOverlay(
                article = article,
                settings = settings,
                initialProgress = savedPos,
                isSavedOffline = isSaved,
                onSaveProgress = { idx, offset -> browserManager.settings.saveReaderProgress(article.url, idx, offset) },
                onUpdateSettings = { transform -> browserManager.settings.update(transform) },
                onToggleSaveOffline = {
                    if (isSaved) {
                        browserManager.settings.deleteOfflineArticle(article.url)
                        Toast.makeText(context, "已移除离线文章", Toast.LENGTH_SHORT).show()
                    } else {
                        browserManager.settings.saveOfflineArticle(article)
                        Toast.makeText(context, "已保存到离线阅读", Toast.LENGTH_SHORT).show()
                    }
                },
                onOpenImageLightbox = { imgs, idx -> lightboxState = imgs to idx },
                onOpenAiAssistant = {
                    pendingAiAction = BrowserAiAssistant.Action.SUMMARY
                    showAiSheet = true
                },
                onExit = { readerArticle = null },
            )
        }

        // Fullscreen Subviews (animated overlay above GeckoView so GeckoSession is NEVER recreated!)
        val browserReducedMotion = com.bilipure.music.ui.theme.LocalReducedMotion.current
        androidx.compose.animation.AnimatedContent(
            targetState = subView,
            transitionSpec = {
                val kind = when {
                    initialState == BrowserSubView.NONE && targetState != BrowserSubView.NONE ->
                        com.bilipure.music.ui.theme.NavMotionKind.MODAL_OPEN
                    initialState != BrowserSubView.NONE && targetState == BrowserSubView.NONE ->
                        com.bilipure.music.ui.theme.NavMotionKind.MODAL_CLOSE
                    else -> com.bilipure.music.ui.theme.NavMotionKind.PUSH
                }
                com.bilipure.music.ui.theme.BiliPureMotion.pageTransitionSpec(kind, browserReducedMotion)
            },
            label = "browserSubViewTransition",
        ) { activeSubView ->
        when (activeSubView) {
            BrowserSubView.NONE -> Unit
            BrowserSubView.TABS -> BrowserTabsScreen(
                tabs = tabs,
                activeTabId = activeTabId,
                canRestoreClosed = recentlyClosed.isNotEmpty(),
                livePoolCount = browserManager.tabManager.liveSessionCount(),
                maxPoolCount = browserManager.tabManager.maxLiveSessions,
                onSelectTab = { browserManager.tabManager.switchToTab(it) },
                onCloseTab = { browserManager.tabManager.closeTab(it) },
                onTogglePinTab = { browserManager.tabManager.togglePinTab(it) },
                onMoveTab = { id, delta -> browserManager.tabManager.moveTab(id, delta) },
                onNewTab = { incognito -> browserManager.tabManager.createNewTab(isIncognito = incognito) },
                onRestoreClosed = {
                    browserManager.tabManager.restoreLastClosedTab()
                    subView = BrowserSubView.NONE
                },
                onCloseAll = { incOnly -> browserManager.tabManager.closeAllTabs(incognitoOnly = incOnly, keepPinned = true) },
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
            BrowserSubView.EXTENSIONS -> BrowserExtensionsScreen(
                browserManager = browserManager,
                currentHost = currentHost,
                onBack = { subView = BrowserSubView.NONE },
            )
            BrowserSubView.SETTINGS -> BrowserSettingsScreen(
                browserManager = browserManager,
                onOpenDownloads = { subView = BrowserSubView.DOWNLOADS },
                onOpenExtensions = { subView = BrowserSubView.EXTENSIONS },
                onBack = { subView = BrowserSubView.NONE },
            )
        }
        }

        // Image Lightbox Overlay (Pinch-to-Zoom + Horizontal Swipe)
        val lb = lightboxState
        if (lb != null) {
            BrowserImageLightboxOverlay(
                images = lb.first,
                initialIndex = lb.second,
                onDismiss = { lightboxState = null },
            )
        }
    }

    // Menu Bottom Sheet
    if (showMenuSheet && activeTab != null) {
        BrowserMenuSheet(
            isBookmarked = isCurrentBookmarked,
            isDesktopMode = activeTab.isDesktopMode,
            isNightMode = settings.forceWebDarkMode,
            isFullscreen = settings.fullScreenMode,
            isReaderMode = readerArticle != null,
            isIncognito = activeTab.isIncognito,
            isAdBlockOn = settings.protectionLevel != BrowserProtectionLevel.OFF && !browserManager.adBlocker.isSiteWhitelisted(currentHost),
            blockedAdsCount = activeTab.blockedAdsCount,
            savedArticleCount = savedArticles.size,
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
                    BrowserMenuAction.REFRESH -> getCurrentSession()?.reload()
                    BrowserMenuAction.FIND_IN_PAGE -> if (!activeTab.isHomePage) showFindBar = true
                    BrowserMenuAction.TRANSLATE -> {
                        if (!activeTab.isHomePage) {
                            pendingAiAction = BrowserAiAssistant.Action.TRANSLATE_ZH
                            aiSelectedText = ""
                            showAiSheet = true
                        }
                    }
                    BrowserMenuAction.AI_ASSISTANT -> {
                        if (!activeTab.isHomePage) {
                            scope.launch {
                                val (_, sel) = requestPageTextFromExtension(activeTab.id)
                                aiSelectedText = sel.trim()
                                pendingAiAction = null
                                showAiSheet = true
                            }
                        } else {
                            Toast.makeText(context, "请先打开一个网页再使用 AI 助手", Toast.LENGTH_SHORT).show()
                        }
                    }
                    BrowserMenuAction.SHARE -> shareActiveUrl()
                    BrowserMenuAction.COPY_LINK -> copyActiveUrl()
                    BrowserMenuAction.DESKTOP_MODE -> {
                        val next = !activeTab.isDesktopMode
                        browserManager.tabManager.updateTab(activeTab.id) { it.copy(isDesktopMode = next) }
                        getCurrentSession()?.let { s ->
                            s.settings.userAgentMode = if (next) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
                            s.settings.viewportMode = if (next) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
                            s.reload()
                        }
                        Toast.makeText(context, if (next) "已切换为桌面版网站" else "已切回移动版网站", Toast.LENGTH_SHORT).show()
                    }
                    BrowserMenuAction.NIGHT_MODE -> {
                        val next = !settings.forceWebDarkMode
                        browserManager.toggleExtension(BrowserExtensionId.DARK_MODE, next, palette.isDark)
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
                            requestReaderExtraction(activeTab.id)
                        }
                    }
                    BrowserMenuAction.INCOGNITO -> browserManager.tabManager.createNewTab(isIncognito = !activeTab.isIncognito)
                    BrowserMenuAction.AD_BLOCK -> {
                        val nextLevel = if (settings.protectionLevel == BrowserProtectionLevel.OFF) {
                            BrowserProtectionLevel.STANDARD
                        } else {
                            BrowserProtectionLevel.OFF
                        }
                        browserManager.settings.update { it.copy(protectionLevelId = nextLevel.id, adBlockEnabled = nextLevel != BrowserProtectionLevel.OFF) }
                        browserManager.syncRuntimeSettings(palette.isDark)
                        getCurrentSession()?.let { s ->
                            s.settings.useTrackingProtection = nextLevel != BrowserProtectionLevel.OFF
                            s.reload()
                        }
                        Toast.makeText(context, "内容拦截：${nextLevel.labelZh}", Toast.LENGTH_SHORT).show()
                    }
                    BrowserMenuAction.EXTENSIONS -> subView = BrowserSubView.EXTENSIONS
                    BrowserMenuAction.OFFLINE_ARTICLES -> showOfflineArticlesSheet = true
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
                getCurrentSession()?.let { s ->
                    s.settings.useTrackingProtection = !whitelisted && settings.protectionLevel != BrowserProtectionLevel.OFF
                    s.reload()
                }
                Toast.makeText(context, if (whitelisted) "已将 $currentHost 加入拦截白名单" else "已恢复拦截 $currentHost", Toast.LENGTH_SHORT).show()
                showToolboxSheet = false
            },
            onToggleSiteJs = { allowJs ->
                browserManager.permissionManager.saveSiteSetting(siteSetting.copy(jsEnabled = allowJs))
                getCurrentSession()?.let { s ->
                    s.settings.allowJavascript = allowJs
                    s.reload()
                }
                showToolboxSheet = false
            },
            onClearSiteData = {
                browserManager.privacyManager.clearSiteData(currentHost)
                Toast.makeText(context, "已清除 $currentHost 的网站数据", Toast.LENGTH_SHORT).show()
                getCurrentSession()?.reload()
            },
            onAddToQuickDial = {
                val ok = browserManager.bookmarkManager.addOrUpdateQuickDial(activeTab.title, activeTab.url)
                Toast.makeText(context, if (ok) "已固定到起始页快捷网址" else "无法添加当前网址", Toast.LENGTH_SHORT).show()
            },
            onOpenExtensions = { subView = BrowserSubView.EXTENSIONS },
            onOpenAiAssistant = {
                scope.launch {
                    val (_, sel) = requestPageTextFromExtension(activeTab.id)
                    aiSelectedText = sel.trim()
                    pendingAiAction = null
                    showAiSheet = true
                }
            },
            onOpenInCustomTabs = { CustomTabsHelper.openUrl(context, activeTab.url) },
            onDismiss = { showToolboxSheet = false },
        )
    }

    // Tab Back-History Sheet (Long-press Back)
    if (showTabHistorySheet && activeTab != null) {
        BrowserTabHistorySheet(
            entries = activeTab.historyBackStack,
            onJumpToUrl = { url -> navigateActiveTab(url) },
            onDismiss = { showTabHistorySheet = false },
        )
    }

    // Offline Reader Articles Sheet
    if (showOfflineArticlesSheet) {
        BrowserOfflineArticlesSheet(
            articles = savedArticles,
            onOpenArticle = { art -> readerArticle = art },
            onDeleteArticle = { url -> browserManager.settings.deleteOfflineArticle(url) },
            onDismiss = { showOfflineArticlesSheet = false },
        )
    }

    // AI Webpage Assistant Sheet (11 actions + reversible bilingual page injection)
    if (showAiSheet && activeTab != null) {
        BrowserAiSheet(
            aiAssistant = browserManager.aiAssistant,
            pageUrl = activeTab.url,
            pageTitle = activeTab.title,
            isIncognito = activeTab.isIncognito,
            initialAction = pendingAiAction,
            selectedText = aiSelectedText,
            extractPageText = {
                val r = readerArticle
                if (r != null) {
                    r.plainTextForTts()
                } else {
                    requestPageTextFromExtension(activeTab.id).first
                }
            },
            onApplyBilingualToPage = { pairs ->
                val arr = JSONArray()
                pairs.forEach { (orig, trans) ->
                    arr.put(JSONObject().put("original", orig).put("translated", trans))
                }
                browserManager.tabManager.postExtensionMessage(
                    activeTab.id,
                    JSONObject().put("type", "apply_bilingual").put("pairs", arr),
                )
                Toast.makeText(context, "已在网页原文下方嵌入 ${pairs.size} 段双语对照", Toast.LENGTH_SHORT).show()
            },
            onClearBilingualFromPage = {
                browserManager.tabManager.postExtensionMessage(
                    activeTab.id,
                    JSONObject().put("type", "clear_bilingual"),
                )
                Toast.makeText(context, "已还原网页原文", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showAiSheet = false },
        )
    }

    // Pre-Download Confirmation Dialog (always confirms filename, type, host & explicit APK warning!)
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
                    Text("保存位置：应用独立下载目录 (browser_downloads)", fontSize = 11.2.sp, color = palette.textMuted)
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

    // External App Redirect Confirmation Dialog (blocks automatic zhihu:// / intent:// jumps!)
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

    // Per-Site Permission Prompt (Location / Camera / Microphone)
    val permPrompt = pendingSitePermission
    if (permPrompt != null) {
        var rememberChoice by remember(permPrompt.host) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = {
                permPrompt.onDecision(false, false)
                pendingSitePermission = null
            },
            containerColor = palette.bgSurface,
            title = { Text("网站权限请求", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "网站「${permPrompt.host}」请求使用：${permPrompt.permissions.joinToString("、")}",
                        fontSize = 13.sp,
                        color = palette.textSecondary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { rememberChoice = !rememberChoice },
                    ) {
                        Checkbox(checked = rememberChoice, onCheckedChange = { rememberChoice = it })
                        Text("记住此站点的决定", fontSize = 12.5.sp, color = palette.textPrimary)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    permPrompt.onDecision(false, rememberChoice)
                    pendingSitePermission = null
                }) { Text("拒绝", color = palette.textSecondary) }
            },
            confirmButton = {
                TextButton(onClick = {
                    permPrompt.onDecision(true, rememberChoice)
                    pendingSitePermission = null
                }) { Text("允许", color = palette.accent, fontWeight = FontWeight.Bold) }
            },
        )
    }

    // Long-Press Link / Image Context Dialog
    val lp = longPressTarget
    if (lp != null) {
        AlertDialog(
            onDismissRequest = { longPressTarget = null },
            containerColor = palette.bgSurface,
            title = {
                Text(
                    text = lp.anchorText.ifBlank { lp.url.ifBlank { lp.imageUrl } }.take(60),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (lp.url.isNotBlank() && BrowserUrlHandler.isSafeWebUrl(lp.url)) {
                        TextButton(onClick = {
                            browserManager.tabManager.createNewTab(url = lp.url, isIncognito = activeTab?.isIncognito == true, select = false)
                            Toast.makeText(context, "已在后台新标签页打开", Toast.LENGTH_SHORT).show()
                            longPressTarget = null
                        }) { Text("后台新标签页打开", color = palette.textPrimary) }
                        TextButton(onClick = {
                            browserManager.tabManager.createNewTab(url = lp.url, isIncognito = activeTab?.isIncognito == true, select = true)
                            longPressTarget = null
                        }) { Text("新标签页打开", color = palette.accent, fontWeight = FontWeight.SemiBold) }
                        TextButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("link", lp.url))
                            Toast.makeText(context, "已复制链接地址", Toast.LENGTH_SHORT).show()
                            longPressTarget = null
                        }) { Text("复制链接地址", color = palette.textPrimary) }
                    }
                    if (lp.imageUrl.isNotBlank() && BrowserUrlHandler.isSafeWebUrl(lp.imageUrl)) {
                        TextButton(onClick = {
                            lightboxState = listOf(lp.imageUrl) to 0
                            longPressTarget = null
                        }) { Text("灯箱放大查看图片", color = palette.accent, fontWeight = FontWeight.SemiBold) }
                        TextButton(onClick = {
                            val name = BrowserUrlHandler.resolveDownloadFileName(lp.imageUrl, null, "image/jpeg")
                            pendingDownload = PendingDownloadConfirm(
                                url = lp.imageUrl,
                                suggestedFileName = name,
                                mimeType = "image/jpeg",
                                contentLength = -1L,
                                sourceHost = BrowserUrlHandler.extractHost(lp.imageUrl),
                                pageUrl = activeTab?.url.orEmpty(),
                                userAgent = BrowserDownloadManager.DEFAULT_MOBILE_UA,
                                isApkWarning = false,
                            )
                            longPressTarget = null
                        }) { Text("保存图片到本地", color = palette.textPrimary) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { longPressTarget = null }) { Text("关闭", color = palette.textMuted) } },
        )
    }

    // SSL Certificate Rejection Alert (NEVER ignores SSL errors!)
    val sslHost = sslErrorNoticeHost
    if (sslHost != null) {
        AlertDialog(
            onDismissRequest = { sslErrorNoticeHost = null },
            containerColor = palette.bgSurface,
            title = { Text("连接不安全，已阻止访问", fontWeight = FontWeight.Bold, color = palette.danger) },
            text = {
                Text(
                    text = "网站「$sslHost」的 HTTPS 安全证书无效或已过期。为保护你的隐私与账号安全，MikuMiku 浏览器不会绕过 SSL 证书校验。",
                    fontSize = 13.sp,
                    color = palette.textSecondary,
                )
            },
            confirmButton = { TextButton(onClick = { sslErrorNoticeHost = null }) { Text("知道了", color = palette.accent, fontWeight = FontWeight.Bold) } },
        )
    }
}

private fun isZLibraryHost(host: String): Boolean {
    val h = host.trim().lowercase(Locale.ROOT)
    if (h.isBlank()) return false
    return h.contains("z-lib") ||
        h.contains("z-library") ||
        h.contains("1lib.") ||
        h.contains("singlelogin") ||
        h.contains("zlib") ||
        h.contains("booksc.")
}

private fun acquireOrCreateGeckoSessionForTab(
    context: Context,
    tab: BrowserTab,
    browserManager: BrowserManager,
    isDarkUi: Boolean,
    relaxedReaderMode: Boolean = false,
    skipInitialLoad: Boolean = false,
    onPauseMusicForWebMedia: () -> Unit,
    onScrollBarsToggle: (Boolean) -> Unit,
    onFullScreenChange: (Boolean) -> Unit,
    onPendingDownload: (PendingDownloadConfirm) -> Unit,
    onExternalRedirect: (ExternalAppRedirectRequest) -> Unit,
    onSitePermissionPrompt: (SitePermissionPrompt) -> Unit,
    onLongPressTarget: (BrowserLongPressTarget) -> Unit,
    onSslError: (String) -> Unit,
    onWebError: (String) -> Unit,
    onReaderArticleReady: (WebReaderArticle?) -> Unit,
    onAutoReaderAvailable: (String) -> Unit,
    onPageTextResult: (reqId: String, text: String, selection: String) -> Unit,
    onOpenImageLightbox: (List<String>, Int) -> Unit,
    onFindResult: (found: Boolean, query: String) -> Unit,
    onSessionCrashed: () -> Unit,
): GeckoSession {
    val tabId = tab.id
    browserManager.tabManager.getLiveSession(tabId)?.let { return it }

    val settingsState = browserManager.settings.state.value
    val runtime = GeckoRuntimeHost.getOrCreate(context, settingsState)
    if (relaxedReaderMode) {
        GeckoRuntimeHost.applyRelaxedSiteCookieMode(true, settingsState, isDarkUi)
    } else {
        GeckoRuntimeHost.applyRuntimeSettings(settingsState, isDarkUi)
    }

    val host = BrowserUrlHandler.extractHost(tab.url)
    val siteSetting = browserManager.permissionManager.getSiteSetting(host)
    val isRelaxedSite = relaxedReaderMode || isZLibraryHost(host)
    val useTrackingProtection = !isRelaxedSite &&
        settingsState.protectionLevel != BrowserProtectionLevel.OFF &&
        !browserManager.adBlocker.isSiteWhitelisted(host)

    val sessionSettings = GeckoSessionSettings.Builder()
        .usePrivateMode(tab.isIncognito)
        .useTrackingProtection(useTrackingProtection)
        .allowJavascript(siteSetting.jsEnabled)
        .userAgentMode(
            if (tab.isDesktopMode) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            else GeckoSessionSettings.USER_AGENT_MODE_MOBILE,
        )
        .viewportMode(
            if (tab.isDesktopMode) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            else GeckoSessionSettings.VIEWPORT_MODE_MOBILE,
        )
        .build()

    val session = GeckoSession(sessionSettings)

    session.navigationDelegate = object : GeckoSession.NavigationDelegate {
        override fun onLocationChange(
            session: GeckoSession,
            url: String?,
            perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
            hasUserGesture: Boolean,
        ) {
            val safeUrl = url?.trim().orEmpty()
            if (safeUrl.isNotBlank() && BrowserUrlHandler.isSafeWebUrl(safeUrl)) {
                val sec = BrowserUrlHandler.securityStateForUrl(safeUrl)
                browserManager.tabManager.updateTab(tabId) { cur ->
                    cur.copy(
                        url = safeUrl,
                        securityState = sec,
                        readerAvailable = false,
                    )
                }
            }
        }

        override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
            browserManager.tabManager.updateTab(tabId) { it.copy(canGoBack = canGoBack) }
        }

        override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
            browserManager.tabManager.updateTab(tabId) { it.copy(canGoForward = canGoForward) }
        }

        override fun onLoadRequest(
            session: GeckoSession,
            request: GeckoSession.NavigationDelegate.LoadRequest,
        ): GeckoResult<AllowOrDeny> {
            val rawUri = request.uri.trim()
            val scheme = runCatching { Uri.parse(rawUri).scheme?.lowercase(Locale.ROOT) }.getOrNull().orEmpty()
            if (scheme == "file" || scheme == "content") {
                return GeckoResult.fromValue(AllowOrDeny.DENY)
            }
            if (scheme == "javascript") {
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }
            if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "blob" || scheme == "data") {
                val curSettings = browserManager.settings.state.value
                val pageHost = BrowserUrlHandler.extractHost(browserManager.tabManager.tabs.value.firstOrNull { it.id == tabId }?.url)
                val skipBlocking = isRelaxedSite || isZLibraryHost(pageHost) || isZLibraryHost(BrowserUrlHandler.extractHost(rawUri))
                if (!skipBlocking &&
                    scheme.startsWith("http") &&
                    curSettings.adBlockEnabled &&
                    curSettings.protectionLevel != BrowserProtectionLevel.OFF &&
                    browserManager.adBlocker.evaluateRequest(
                        requestUrl = rawUri,
                        pageHost = pageHost,
                        isMainFrame = request.target == GeckoSession.NavigationDelegate.TARGET_WINDOW_CURRENT && !request.isRedirect,
                        adBlockEnabled = curSettings.adBlockEnabled,
                        trackerBlockEnabled = curSettings.trackerBlockEnabled,
                    ) != com.bilipure.music.core.browser.BrowserAdBlocker.BlockReason.NONE
                ) {
                    browserManager.tabManager.updateTab(tabId) { it.copy(blockedAdsCount = it.blockedAdsCount + 1) }
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }
            // External schemes (zhihu://, intent://, bilibili://, market://, etc.)
            if (browserManager.settings.state.value.blockExternalAppAutoJump) {
                val currentUrl = browserManager.tabManager.tabs.value.firstOrNull { it.id == tabId }?.url.orEmpty()
                onExternalRedirect(
                    ExternalAppRedirectRequest(
                        rawUrl = rawUri,
                        targetScheme = scheme.ifBlank { "external" },
                        sourceHost = BrowserUrlHandler.extractHost(currentUrl),
                        description = rawUri,
                    )
                )
            }
            return GeckoResult.fromValue(AllowOrDeny.DENY)
        }

        override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> {
            val curSettings = browserManager.settings.state.value
            val clean = uri.trim()
            val pageHost = BrowserUrlHandler.extractHost(browserManager.tabManager.tabs.value.firstOrNull { it.id == tabId }?.url)
            val allowNativePopupSession = isRelaxedSite || isZLibraryHost(pageHost) || isZLibraryHost(BrowserUrlHandler.extractHost(clean))
            val isBlankPopup = clean.isBlank() || clean.equals("about:blank", ignoreCase = true)

            if (!allowNativePopupSession && !BrowserUrlHandler.isSafeWebUrl(clean)) {
                return GeckoResult.fromValue(null)
            }
            if (!allowNativePopupSession && curSettings.blockPopups) {
                if (browserManager.adBlocker.evaluateRequest(clean, pageHost, isMainFrame = false, adBlockEnabled = curSettings.adBlockEnabled, trackerBlockEnabled = curSettings.trackerBlockEnabled) != com.bilipure.music.core.browser.BrowserAdBlocker.BlockReason.NONE) {
                    browserManager.tabManager.updateTab(tabId) { it.copy(blockedAdsCount = it.blockedAdsCount + 1) }
                    return GeckoResult.fromValue(null)
                }
            }
            // For Z-Library / web readers / about:blank auth handoffs, return a real live GeckoSession
            // so window.opener, cookies, and POST/reader context are preserved cleanly!
            if (allowNativePopupSession || isBlankPopup) {
                val childTab = browserManager.tabManager.createNewTab(
                    url = clean.ifBlank { "about:blank" },
                    title = if (isBlankPopup) "在线阅读" else BrowserUrlHandler.extractHost(clean).ifBlank { "新页面" },
                    isIncognito = tab.isIncognito,
                    select = true,
                )
                val childSession = acquireOrCreateGeckoSessionForTab(
                    context = context,
                    tab = childTab,
                    browserManager = browserManager,
                    isDarkUi = isDarkUi,
                    relaxedReaderMode = allowNativePopupSession,
                    skipInitialLoad = true,
                    onPauseMusicForWebMedia = onPauseMusicForWebMedia,
                    onScrollBarsToggle = onScrollBarsToggle,
                    onFullScreenChange = onFullScreenChange,
                    onPendingDownload = onPendingDownload,
                    onExternalRedirect = onExternalRedirect,
                    onSitePermissionPrompt = onSitePermissionPrompt,
                    onLongPressTarget = onLongPressTarget,
                    onSslError = onSslError,
                    onWebError = onWebError,
                    onReaderArticleReady = onReaderArticleReady,
                    onAutoReaderAvailable = onAutoReaderAvailable,
                    onPageTextResult = onPageTextResult,
                    onOpenImageLightbox = onOpenImageLightbox,
                    onFindResult = onFindResult,
                    onSessionCrashed = onSessionCrashed,
                )
                return GeckoResult.fromValue(childSession)
            }
            // Open inside the same tab smoothly for regular target=_blank links
            session.loadUri(clean)
            return GeckoResult.fromValue(null)
        }

        override fun onLoadError(
            session: GeckoSession,
            uri: String?,
            error: WebRequestError,
        ): GeckoResult<String> {
            if (error.category == WebRequestError.ERROR_CATEGORY_SECURITY) {
                val errHost = BrowserUrlHandler.extractHost(uri).ifBlank { "当前站点" }
                browserManager.tabManager.updateTab(tabId) {
                    it.copy(securityState = BrowserSecurityState.SSL_ERROR, isLoading = false, progress = 0)
                }
                onSslError(errHost)
            } else {
                browserManager.tabManager.updateTab(tabId) { it.copy(isLoading = false) }
                onWebError("网络加载错误（错误码 ${error.code}）")
            }
            return GeckoResult.fromValue(null)
        }
    }

    session.progressDelegate = object : GeckoSession.ProgressDelegate {
        override fun onPageStart(session: GeckoSession, url: String) {
            browserManager.tabManager.updateTab(tabId) {
                it.copy(
                    isLoading = true,
                    progress = 12,
                    blockedAdsCount = 0,
                    readerAvailable = false,
                )
            }
        }

        override fun onProgressChange(session: GeckoSession, progress: Int) {
            browserManager.tabManager.updateTab(tabId) {
                it.copy(progress = progress.coerceIn(0, 100), isLoading = progress < 100)
            }
        }

        override fun onPageStop(session: GeckoSession, success: Boolean) {
            browserManager.tabManager.updateTab(tabId) { it.copy(isLoading = false, progress = 100) }
            val currentTab = browserManager.tabManager.tabs.value.firstOrNull { it.id == tabId }
            if (success && currentTab != null && !currentTab.isIncognito && BrowserUrlHandler.isSafeWebUrl(currentTab.url)) {
                browserManager.historyManager.recordVisit(currentTab.title, currentTab.url, isIncognito = currentTab.isIncognito)
            }
            // Re-sync built-in extension settings to the freshly loaded DOM (skip on Z-Library web readers)
            val curHost = BrowserUrlHandler.extractHost(currentTab?.url)
            if (!isRelaxedSite && !isZLibraryHost(curHost)) {
                browserManager.tabManager.postExtensionMessage(
                    tabId,
                    BrowserTabManager.buildExtensionConfigMessage(browserManager.settings.state.value, curHost, isDarkUi),
                )
            }
        }

        override fun onSecurityChange(
            session: GeckoSession,
            securityInfo: GeckoSession.ProgressDelegate.SecurityInformation,
        ) {
            val sec = if (securityInfo.isSecure) {
                BrowserSecurityState.SECURE_HTTPS
            } else {
                BrowserSecurityState.INSECURE_HTTP
            }
            browserManager.tabManager.updateTab(tabId) { it.copy(securityState = sec) }
        }

        override fun onSessionStateChange(
            session: GeckoSession,
            sessionState: GeckoSession.SessionState,
        ) {
            browserManager.tabManager.saveSessionState(tabId, sessionState)
        }
    }

    session.contentDelegate = object : GeckoSession.ContentDelegate {
        override fun onTitleChange(session: GeckoSession, title: String?) {
            val clean = title?.trim().orEmpty()
            if (clean.isNotBlank() && !clean.startsWith("about:")) {
                browserManager.tabManager.updateTab(tabId) { it.copy(title = clean) }
            }
        }

        override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
            onFullScreenChange(fullScreen)
        }

        override fun onContextMenu(
            session: GeckoSession,
            screenX: Int,
            screenY: Int,
            element: GeckoSession.ContentDelegate.ContextElement,
        ) {
            val linkUri = element.linkUri.orEmpty()
            val srcUri = element.srcUri.orEmpty()
            val isImage = element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE
            val target = when {
                isImage && linkUri.isNotBlank() -> BrowserLongPressTarget(
                    type = BrowserLongPressTarget.LongPressType.IMAGE_LINK,
                    url = linkUri,
                    imageUrl = srcUri,
                    anchorText = element.title ?: element.altText ?: "",
                )
                isImage && srcUri.isNotBlank() -> BrowserLongPressTarget(
                    type = BrowserLongPressTarget.LongPressType.IMAGE,
                    url = "",
                    imageUrl = srcUri,
                    anchorText = element.altText ?: element.title ?: "",
                )
                linkUri.isNotBlank() -> BrowserLongPressTarget(
                    type = BrowserLongPressTarget.LongPressType.LINK,
                    url = linkUri,
                    anchorText = element.title ?: linkUri,
                )
                else -> null
            }
            if (target != null) onLongPressTarget(target)
        }

        override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
            val dlUrl = response.uri.trim()
            if (!BrowserUrlHandler.isSafeWebUrl(dlUrl)) return
            val mime = response.headers["content-type"]?.substringBefore(';')?.trim().orEmpty()
            val disp = response.headers["content-disposition"]
            val len = response.headers["content-length"]?.toLongOrNull() ?: -1L
            val suggested = BrowserUrlHandler.resolveDownloadFileName(dlUrl, disp, mime)
            val isApk = suggested.lowercase().endsWith(".apk") || mime.equals("application/vnd.android.package-archive", ignoreCase = true)
            val pageUrl = browserManager.tabManager.tabs.value.firstOrNull { it.id == tabId }?.url.orEmpty()
            onPendingDownload(
                PendingDownloadConfirm(
                    url = dlUrl,
                    suggestedFileName = suggested,
                    mimeType = mime,
                    contentLength = len,
                    sourceHost = BrowserUrlHandler.extractHost(dlUrl),
                    pageUrl = pageUrl,
                    userAgent = BrowserDownloadManager.DEFAULT_MOBILE_UA,
                    isApkWarning = isApk,
                )
            )
        }

        override fun onCrash(session: GeckoSession) {
            browserManager.tabManager.onSessionCrashed(tabId)
            onSessionCrashed()
        }
    }

    session.contentBlockingDelegate = object : ContentBlocking.Delegate {
        override fun onContentBlocked(session: GeckoSession, event: ContentBlocking.BlockEvent) {
            browserManager.tabManager.updateTab(tabId) { it.copy(blockedAdsCount = it.blockedAdsCount + 1) }
        }
    }

    session.historyDelegate = object : GeckoSession.HistoryDelegate {
        override fun onHistoryStateChange(
            session: GeckoSession,
            historyList: GeckoSession.HistoryDelegate.HistoryList,
        ) {
            val entries = historyList.mapNotNull { item ->
                val u = item.uri.trim()
                if (u.isBlank() || u == "about:blank") null else (item.title.ifBlank { u } to u)
            }.reversed().take(20)
            browserManager.tabManager.updateTab(tabId) { it.copy(historyBackStack = entries) }
        }
    }

    session.mediaSessionDelegate = object : MediaSession.Delegate {
        override fun onPlay(session: GeckoSession, mediaSession: MediaSession) {
            onPauseMusicForWebMedia()
            browserManager.tabManager.registerMediaSession(tabId, mediaSession)
            browserManager.tabManager.updateTab(tabId) { it.copy(mediaPlaying = true) }
        }

        override fun onPause(session: GeckoSession, mediaSession: MediaSession) {
            browserManager.tabManager.updateTab(tabId) { it.copy(mediaPlaying = false) }
        }

        override fun onStop(session: GeckoSession, mediaSession: MediaSession) {
            browserManager.tabManager.unregisterMediaSession(tabId)
            browserManager.tabManager.updateTab(tabId) { it.copy(mediaPlaying = false) }
        }
    }

    session.permissionDelegate = object : GeckoSession.PermissionDelegate {
        override fun onContentPermissionRequest(
            session: GeckoSession,
            perm: GeckoSession.PermissionDelegate.ContentPermission,
        ): GeckoResult<Int> {
            val result = GeckoResult<Int>()
            val policy = browserManager.settings.state.value.autoplayPolicy
            when (perm.permission) {
                GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE -> {
                    val value = if (policy == BrowserAutoplayPolicy.ALLOW_ALL) {
                        GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                    } else {
                        GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                    }
                    result.complete(value)
                }
                GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE -> {
                    val value = if (policy == BrowserAutoplayPolicy.BLOCK_ALL) {
                        GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                    } else {
                        GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                    }
                    result.complete(value)
                }
                GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> {
                    val permHost = BrowserUrlHandler.extractHost(perm.uri)
                    val saved = browserManager.permissionManager.getSiteSetting(permHost).locationPermission
                    when (saved) {
                        SitePermissionDecision.ALLOW -> result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                        SitePermissionDecision.DENY -> result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                        SitePermissionDecision.ASK -> {
                            onSitePermissionPrompt(
                                SitePermissionPrompt(
                                    host = permHost.ifBlank { perm.uri },
                                    permissions = listOf("地理位置"),
                                    onDecision = { granted, remember ->
                                        if (remember && permHost.isNotBlank()) {
                                            browserManager.permissionManager.saveLocationDecision(
                                                permHost,
                                                if (granted) SitePermissionDecision.ALLOW else SitePermissionDecision.DENY,
                                            )
                                        }
                                        result.complete(
                                            if (granted) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                                            else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY,
                                        )
                                    },
                                )
                            )
                        }
                    }
                }
                GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS,
                GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE -> {
                    result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                }
                else -> result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
            }
            return result
        }
    }

    // Attach built-in WebExtension messaging port once toolkit extension is installed
    GeckoRuntimeHost.whenToolkitReady { ext ->
        runCatching {
            session.webExtensionController.setMessageDelegate(
                ext,
                object : WebExtension.MessageDelegate {
                    override fun onConnect(port: WebExtension.Port) {
                        browserManager.tabManager.registerPort(tabId, port)
                        val curTab = browserManager.tabManager.tabs.value.firstOrNull { it.id == tabId }
                        val curHost = BrowserUrlHandler.extractHost(curTab?.url)
                        if (!isRelaxedSite && !isZLibraryHost(curHost)) {
                            runCatching {
                                port.postMessage(
                                    BrowserTabManager.buildExtensionConfigMessage(
                                        browserManager.settings.state.value,
                                        curHost,
                                        isDarkUi,
                                    )
                                )
                            }
                        }
                        port.setDelegate(object : WebExtension.PortDelegate {
                            override fun onPortMessage(message: Any, p: WebExtension.Port) {
                                val obj = message as? JSONObject ?: return
                                when (obj.optString("type")) {
                                    "reader_availability" -> {
                                        val available = obj.optBoolean("available", false)
                                        browserManager.tabManager.updateTab(tabId) { it.copy(readerAvailable = available) }
                                        if (available) onAutoReaderAvailable(tabId)
                                    }
                                    "reader_article" -> {
                                        val ok = obj.optBoolean("ok", false)
                                        if (!ok) {
                                            onReaderArticleReady(null)
                                        } else {
                                            onReaderArticleReady(parseReaderArticleJson(obj))
                                        }
                                    }
                                    "page_text_result" -> {
                                        val reqId = obj.optString("requestId")
                                        val text = obj.optString("text")
                                        val selection = obj.optString("selection")
                                        onPageTextResult(reqId, text, selection)
                                    }
                                    "scroll_state" -> {
                                        val dir = obj.optString("direction")
                                        val scrollY = obj.optInt("scrollY", 0)
                                        if (dir == "down" && scrollY > 140) onScrollBarsToggle(false)
                                        else if (dir == "up" || scrollY < 50) onScrollBarsToggle(true)
                                    }
                                    "open_image_lightbox" -> {
                                        val arr = obj.optJSONArray("images")
                                        val imgs = buildList {
                                            if (arr != null) {
                                                for (i in 0 until arr.length()) {
                                                    val u = arr.optString(i).trim()
                                                    if (u.startsWith("http")) add(u)
                                                }
                                            }
                                        }
                                        val idx = obj.optInt("index", 0)
                                        onOpenImageLightbox(imgs, idx)
                                    }
                                    "find_result" -> {
                                        onFindResult(obj.optBoolean("found", false), obj.optString("query"))
                                    }
                                }
                            }

                            override fun onDisconnect(p: WebExtension.Port) {
                                browserManager.tabManager.unregisterPort(tabId, p)
                            }
                        })
                    }
                },
                GeckoRuntimeHost.TOOLKIT_NATIVE_APP,
            )
        }
    }

    if (!skipInitialLoad) {
        session.open(runtime)
    }
    browserManager.tabManager.registerLiveSession(tabId, session)

    if (!skipInitialLoad) {
        val savedState = browserManager.tabManager.getSavedSessionState(tabId)
        if (savedState != null && !tab.isIncognito) {
            runCatching { session.restoreState(savedState) }
        } else if (BrowserUrlHandler.isSafeWebUrl(tab.url)) {
            session.loadUri(tab.url)
        }
    }
    return session
}

private fun parseReaderArticleJson(obj: JSONObject): WebReaderArticle? {
    val title = obj.optString("title").trim()
    val url = obj.optString("url").trim()
    val blocksArr = obj.optJSONArray("blocks")
    val blocks = buildList {
        if (blocksArr != null) {
            for (i in 0 until blocksArr.length()) {
                val b = blocksArr.optJSONObject(i) ?: continue
                val kind = b.optString("kind", "paragraph")
                val text = b.optString("text").trim()
                val imgUrl = b.optString("url").trim()
                if (kind == "image" && imgUrl.startsWith("http")) {
                    add(ReaderBlock(kind = "image", text = text, url = imgUrl))
                } else if (text.isNotBlank()) {
                    add(ReaderBlock(kind = kind, text = text))
                }
            }
        }
    }
    if (blocks.isEmpty()) return null
    val imagesArr = obj.optJSONArray("images")
    val images = buildList {
        if (imagesArr != null) {
            for (i in 0 until imagesArr.length()) {
                val u = imagesArr.optString(i).trim()
                if (u.startsWith("http")) add(u)
            }
        }
    }
    return WebReaderArticle(
        url = url,
        title = title.ifBlank { "网页正文" },
        author = obj.optString("author").trim(),
        publishedTime = obj.optString("publishedTime").trim(),
        siteName = obj.optString("siteName").trim(),
        leadImageUrl = obj.optString("leadImageUrl").trim(),
        paragraphs = blocks.filter { it.kind != "image" }.map { it.text },
        blocks = blocks,
        images = images,
    )
}
