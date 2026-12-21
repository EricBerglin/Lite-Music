package com.bilipure.music.core.browser

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Multi-tab coordinator + memory-aware LRU WebView pool:
 * - Dynamically bounds maximum live WebView instances based on device RAM (3 on <=6GB, 5 on >6GB)
 * - Automatically saves WebView Bundle state & scrollY before evicting inactive background tabs
 * - Pauses background WebViews (`onPause()`) to stop unnecessary timers/animations/media playback
 * - Never persists incognito tabs, history, or thumbnails; destroys ephemeral incognito profile when last incognito tab closes
 * - Handles `onRenderProcessGone` crash recovery cleanly without bringing down the host app
 */
class BrowserTabManager(
    private val context: Context,
    private val database: BrowserDatabase,
    private val settings: BrowserSettings,
    private val privacyManager: BrowserPrivacyManager,
) {
    private val _tabs = MutableStateFlow<List<BrowserTab>>(emptyList())
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow<String?>(null)
    val activeTabId: StateFlow<String?> = _activeTabId.asStateFlow()

    private val _recentlyClosed = MutableStateFlow<List<ClosedTabRecord>>(emptyList())
    val recentlyClosed: StateFlow<List<ClosedTabRecord>> = _recentlyClosed.asStateFlow()

    // Live WebView instances indexed by tabId (capped by maxLiveWebViews!)
    private val liveWebViews = LinkedHashMap<String, WebView>(8, 0.75f, true)
    private val savedBundles = HashMap<String, Bundle>()
    private val thumbDir = File(context.cacheDir, BrowserPrivacyManager.THUMBNAIL_DIR_NAME).apply { mkdirs() }

    val maxLiveWebViews: Int by lazy { computeRecommendedPoolLimit(context) }

    val activeTab: BrowserTab?
        get() {
            val id = _activeTabId.value
            return _tabs.value.firstOrNull { it.id == id } ?: _tabs.value.firstOrNull()
        }

    fun initializeSession() {
        if (_tabs.value.isNotEmpty()) return
        privacyManager.sweepStaleIncognitoProfiles()
        val restore = settings.state.value.restoreSessionOnStart
        if (restore) {
            val (saved, activeId) = database.loadSessionTabs()
            if (saved.isNotEmpty()) {
                _tabs.value = saved
                _activeTabId.value = activeId ?: saved.first().id
                return
            }
        }
        createNewTab(url = initialHomeUrl(), isIncognito = false, select = true)
    }

    fun initialHomeUrl(): String {
        val custom = settings.state.value.customHomeUrl.trim()
        return if (BrowserUrlHandler.isSafeWebUrl(custom)) custom else BrowserTab.ABOUT_HOME_URL
    }

    fun createNewTab(
        url: String = initialHomeUrl(),
        title: String = if (url == BrowserTab.ABOUT_HOME_URL) "主页" else BrowserUrlHandler.extractHost(url).ifBlank { "新标签页" },
        isIncognito: Boolean = false,
        select: Boolean = true,
    ): BrowserTab {
        val now = System.currentTimeMillis()
        val tab = BrowserTab(
            id = UUID.randomUUID().toString(),
            title = title,
            url = url,
            isIncognito = isIncognito,
            isDesktopMode = settings.state.value.desktopModeDefault,
            securityState = BrowserUrlHandler.securityStateForUrl(url),
            createdAtMs = now,
            lastActiveAtMs = now,
        )
        _tabs.value = _tabs.value + tab
        if (select) {
            switchToTab(tab.id)
        } else {
            persistSession()
        }
        return tab
    }

    /**
     * Opens a specific URL directly (e.g., from Z-Library, Zhihu, or Feed "查看原文"):
     * - Reuses an already-open tab with the same URL if present, or opens a fresh active tab directly to the URL
     *   without forcing the user through Browser Home.
     */
    fun openDirectUrl(url: String, titleHint: String = ""): BrowserTab {
        val clean = url.trim()
        if (_tabs.value.isEmpty()) {
            initializeSession()
        }
        val existing = _tabs.value.firstOrNull { !it.isIncognito && it.url == clean }
        if (existing != null) {
            switchToTab(existing.id)
            return existing
        }
        val current = activeTab
        if (current != null && !current.isIncognito && current.isHomePage) {
            updateTab(current.id) {
                it.copy(
                    url = clean,
                    title = titleHint.ifBlank { BrowserUrlHandler.extractHost(clean).ifBlank { clean } },
                    securityState = BrowserUrlHandler.securityStateForUrl(clean),
                    lastActiveAtMs = System.currentTimeMillis(),
                )
            }
            liveWebViews[current.id]?.loadUrl(clean)
            return _tabs.value.first { it.id == current.id }
        }
        return createNewTab(
            url = clean,
            title = titleHint.ifBlank { BrowserUrlHandler.extractHost(clean).ifBlank { clean } },
            isIncognito = false,
            select = true,
        )
    }

    fun switchToTab(tabId: String) {
        val prevId = _activeTabId.value
        if (prevId != null && prevId != tabId) {
            pauseAndSnapshotTab(prevId)
        }
        val target = _tabs.value.firstOrNull { it.id == tabId } ?: return
        _activeTabId.value = tabId
        updateTab(tabId) { it.copy(lastActiveAtMs = System.currentTimeMillis()) }
        liveWebViews[tabId]?.let { wv ->
            runCatching { wv.onResume() }
        }
        persistSession()
    }

    fun closeTab(tabId: String) {
        val target = _tabs.value.firstOrNull { it.id == tabId } ?: return
        if (!target.isIncognito && !target.isHomePage) {
            val record = ClosedTabRecord(
                title = target.title,
                url = target.url,
                isDesktopMode = target.isDesktopMode,
                scrollY = target.scrollY,
            )
            _recentlyClosed.value = (listOf(record) + _recentlyClosed.value).take(15)
        }
        destroyWebViewForTab(tabId, deleteThumbnail = true)
        savedBundles.remove(tabId)

        val remaining = _tabs.value.filterNot { it.id == tabId }
        _tabs.value = remaining

        if (target.isIncognito && remaining.none { it.isIncognito }) {
            privacyManager.destroyIncognitoProfileIfPresent()
        }

        if (remaining.isEmpty()) {
            createNewTab(url = initialHomeUrl(), isIncognito = false, select = true)
        } else if (_activeTabId.value == tabId) {
            val next = remaining.maxByOrNull { it.lastActiveAtMs } ?: remaining.last()
            switchToTab(next.id)
        } else {
            persistSession()
        }
    }

    fun closeAllTabs(incognitoOnly: Boolean = false) {
        val toClose = if (incognitoOnly) _tabs.value.filter { it.isIncognito } else _tabs.value
        toClose.forEach { tab ->
            if (!tab.isIncognito && !tab.isHomePage) {
                val record = ClosedTabRecord(tab.title, tab.url, tab.isDesktopMode, tab.scrollY)
                _recentlyClosed.value = (listOf(record) + _recentlyClosed.value).take(15)
            }
            destroyWebViewForTab(tab.id, deleteThumbnail = true)
            savedBundles.remove(tab.id)
        }
        val remaining = if (incognitoOnly) _tabs.value.filterNot { it.isIncognito } else emptyList()
        _tabs.value = remaining
        if (remaining.none { it.isIncognito }) {
            privacyManager.destroyIncognitoProfileIfPresent()
        }
        if (remaining.isEmpty()) {
            createNewTab(url = initialHomeUrl(), isIncognito = false, select = true)
        } else if (_activeTabId.value !in remaining.map { it.id }) {
            switchToTab(remaining.last().id)
        } else {
            persistSession()
        }
    }

    fun restoreLastClosedTab(): BrowserTab? {
        val list = _recentlyClosed.value
        val last = list.firstOrNull() ?: return null
        _recentlyClosed.value = list.drop(1)
        val restored = createNewTab(
            url = last.url,
            title = last.title,
            isIncognito = false,
            select = true,
        )
        updateTab(restored.id) { it.copy(isDesktopMode = last.isDesktopMode, scrollY = last.scrollY) }
        return _tabs.value.firstOrNull { it.id == restored.id }
    }

    fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        val current = _tabs.value
        val idx = current.indexOfFirst { it.id == tabId }
        if (idx < 0) return
        val updated = transform(current[idx])
        if (updated == current[idx]) return
        val copy = current.toMutableList()
        copy[idx] = updated
        _tabs.value = copy
        if (!updated.isIncognito) {
            persistSession()
        }
    }

    fun getLiveWebView(tabId: String): WebView? = liveWebViews[tabId]

    fun getSavedBundle(tabId: String): Bundle? = savedBundles[tabId]

    /**
     * Registers a newly created WebView into the bounded LRU pool and evicts oldest inactive tabs if full.
     */
    fun registerLiveWebView(tabId: String, webView: WebView) {
        liveWebViews[tabId] = webView
        updateTab(tabId) { it.copy(isWebViewAlive = true) }
        enforcePoolMemoryCap(protectedTabId = tabId)
    }

    /**
     * Handles WebView renderer process crash safely without crashing MikuMiku.
     */
    fun onRenderProcessCrashed(tabId: String) {
        val wv = liveWebViews.remove(tabId)
        if (wv != null) {
            runCatching { (wv.parent as? ViewGroup)?.removeView(wv) }
            runCatching { wv.destroy() }
        }
        updateTab(tabId) { it.copy(isWebViewAlive = false, isLoading = false, progress = 0) }
    }

    /**
     * Pauses the WebView, saves its navigation/scroll state, and captures a lightweight thumbnail (non-incognito only).
     */
    fun pauseAndSnapshotTab(tabId: String) {
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
        val wv = liveWebViews[tabId] ?: return
        val scrollY = runCatching { wv.scrollY }.getOrDefault(tab.scrollY)
        val bundle = Bundle()
        runCatching { wv.saveState(bundle) }
        if (!bundle.isEmpty) {
            savedBundles[tabId] = bundle
        }
        var thumbPath = tab.thumbnailPath
        if (!tab.isIncognito && !tab.isHomePage && wv.width > 0 && wv.height > 0) {
            thumbPath = captureThumbnail(tabId, wv) ?: thumbPath
        }
        runCatching { wv.onPause() }
        updateTab(tabId) {
            it.copy(
                scrollY = scrollY,
                thumbnailPath = thumbPath,
            )
        }
    }

    fun pauseAllWebViews() {
        val active = _activeTabId.value
        if (active != null) pauseAndSnapshotTab(active)
        liveWebViews.values.forEach { wv ->
            runCatching { wv.onPause() }
        }
    }

    fun resumeActiveWebView() {
        val active = _activeTabId.value ?: return
        liveWebViews[active]?.let { wv ->
            runCatching { wv.onResume() }
        }
    }

    fun clearAllWebViewCaches() {
        liveWebViews.values.forEach { wv ->
            runCatching { wv.clearCache(true) }
            runCatching { wv.clearFormData() }
        }
    }

    fun liveWebViewCount(): Int = liveWebViews.size

    private fun enforcePoolMemoryCap(protectedTabId: String) {
        while (liveWebViews.size > maxLiveWebViews) {
            val victimId = liveWebViews.keys.firstOrNull { it != protectedTabId && it != _activeTabId.value } ?: break
            pauseAndSnapshotTab(victimId)
            destroyWebViewForTab(victimId, deleteThumbnail = false)
            updateTab(victimId) { it.copy(isWebViewAlive = false) }
        }
    }

    private fun destroyWebViewForTab(tabId: String, deleteThumbnail: Boolean) {
        val wv = liveWebViews.remove(tabId)
        if (wv != null) {
            runCatching { wv.stopLoading() }
            runCatching { wv.onPause() }
            runCatching { (wv.parent as? ViewGroup)?.removeView(wv) }
            runCatching { wv.destroy() }
        }
        if (deleteThumbnail) {
            val f = File(thumbDir, "thumb_$tabId.jpg")
            if (f.exists()) runCatching { f.delete() }
        }
    }

    private fun captureThumbnail(tabId: String, webView: WebView): String? = runCatching {
        val targetW = 320
        val scale = targetW.toFloat() / webView.width.toFloat().coerceAtLeast(1f)
        val targetH = (webView.height * scale).toInt().coerceIn(180, 560)
        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
        val canvas = Canvas(bmp)
        canvas.scale(scale, scale)
        webView.draw(canvas)
        val outFile = File(thumbDir, "thumb_$tabId.jpg")
        FileOutputStream(outFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 72, fos)
        }
        bmp.recycle()
        outFile.absolutePath
    }.getOrNull()

    private fun persistSession() {
        runCatching {
            database.saveSessionTabs(_tabs.value, _activeTabId.value)
        }
    }

    companion object {
        fun computeRecommendedPoolLimit(context: Context): Int {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            if (am != null) {
                am.getMemoryInfo(memInfo)
                val totalGb = memInfo.totalMem / (1024L * 1024L * 1024L)
                return when {
                    totalGb >= 10L -> 5
                    totalGb >= 6L -> 4
                    else -> 3
                }
            }
            return 3
        }
    }
}
