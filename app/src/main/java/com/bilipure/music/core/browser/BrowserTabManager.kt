package com.bilipure.music.core.browser

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.MediaSession
import org.mozilla.geckoview.WebExtension
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Multi-tab coordinator + memory-aware LRU GeckoSession pool:
 * - Each browser tab owns an independent `GeckoSession` (strictly separated Private Mode when `isIncognito = true`)
 * - Bounds active live `GeckoSession` count by device RAM (3..5) and hibernates oldest background tabs with `SessionState`
 * - Automatically deactivates & mutes background tabs so inactive tabs never keep playing audio simultaneously
 * - Supports Safari-style pinned tabs, tab reordering, swipe-to-switch adjacent tabs, restore recently closed tabs
 * - Manages per-tab built-in WebExtension messaging ports (`mikumiku-toolkit@bilipure.music`)
 * - Recovers cleanly from `ContentDelegate.onCrash` without bringing down MikuMiku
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

    // Live GeckoSession pool indexed by tabId (access-ordered LRU, capped by maxLiveSessions)
    private val liveSessions = LinkedHashMap<String, GeckoSession>(8, 0.75f, true)
    private val savedStates = HashMap<String, GeckoSession.SessionState>()
    private val extensionPorts = ConcurrentHashMap<String, WebExtension.Port>()
    private val activeMediaSessions = ConcurrentHashMap<String, MediaSession>()
    private val thumbDir = File(context.cacheDir, BrowserPrivacyManager.THUMBNAIL_DIR_NAME).apply { mkdirs() }

    val maxLiveSessions: Int by lazy { computeRecommendedPoolLimit(context) }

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
     * Opens a specific URL directly (e.g., from Novel sites, Z-Library, Zhihu, or Feed "查看原文"):
     * - Reuses an already-open tab with the exact URL if present, or navigates the current Home tab,
     *   otherwise creates a fresh active tab directly to the URL.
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
            liveSessions[current.id]?.loadUri(clean)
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
            deactivateSession(prevId)
        }
        val target = _tabs.value.firstOrNull { it.id == tabId } ?: return
        _activeTabId.value = tabId
        updateTab(tabId) { it.copy(lastActiveAtMs = System.currentTimeMillis()) }
        liveSessions[tabId]?.let { session ->
            runCatching {
                session.setActive(true)
                session.setFocused(true)
            }
        }
        persistSession()
    }

    /**
     * Switches to previous (-1) or next (+1) tab within the same mode (Normal vs Incognito),
     * backing horizontal swipe gestures on the floating bottom toolbar.
     */
    fun switchRelativeTab(delta: Int): Boolean {
        val current = activeTab ?: return false
        val sameModeTabs = _tabs.value.filter { it.isIncognito == current.isIncognito }
        if (sameModeTabs.size <= 1) return false
        val idx = sameModeTabs.indexOfFirst { it.id == current.id }
        if (idx < 0) return false
        val nextIdx = (idx + delta).coerceIn(0, sameModeTabs.lastIndex)
        if (nextIdx == idx) return false
        switchToTab(sameModeTabs[nextIdx].id)
        return true
    }

    fun togglePinTab(tabId: String) {
        val current = _tabs.value
        val idx = current.indexOfFirst { it.id == tabId }
        if (idx < 0) return
        val toggled = current[idx].copy(isPinned = !current[idx].isPinned)
        val reordered = current.toMutableList().apply { this[idx] = toggled }
            .sortedByDescending { it.isPinned }
        _tabs.value = reordered
        persistSession()
    }

    fun moveTab(tabId: String, delta: Int) {
        val current = _tabs.value.toMutableList()
        val idx = current.indexOfFirst { it.id == tabId }
        if (idx < 0) return
        val targetIdx = (idx + delta).coerceIn(0, current.lastIndex)
        if (targetIdx == idx) return
        val item = current.removeAt(idx)
        current.add(targetIdx, item)
        _tabs.value = current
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
            _recentlyClosed.value = (listOf(record) + _recentlyClosed.value).take(20)
        }
        destroySessionForTab(tabId, deleteThumbnail = true)
        savedStates.remove(tabId)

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

    fun closeAllTabs(incognitoOnly: Boolean = false, keepPinned: Boolean = true) {
        val toClose = _tabs.value.filter { tab ->
            val modeMatch = if (incognitoOnly) tab.isIncognito else true
            modeMatch && !(keepPinned && tab.isPinned)
        }
        val toCloseIds = toClose.map { it.id }.toSet()
        toClose.forEach { tab ->
            if (!tab.isIncognito && !tab.isHomePage) {
                val record = ClosedTabRecord(tab.title, tab.url, tab.isDesktopMode, tab.scrollY)
                _recentlyClosed.value = (listOf(record) + _recentlyClosed.value).take(20)
            }
            destroySessionForTab(tab.id, deleteThumbnail = true)
            savedStates.remove(tab.id)
        }
        val remaining = _tabs.value.filterNot { it.id in toCloseIds }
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

    fun getLiveSession(tabId: String): GeckoSession? = liveSessions[tabId]

    fun getSavedSessionState(tabId: String): GeckoSession.SessionState? = savedStates[tabId]

    fun saveSessionState(tabId: String, state: GeckoSession.SessionState) {
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
        if (!tab.isIncognito) {
            savedStates[tabId] = state
        }
    }

    fun registerLiveSession(tabId: String, session: GeckoSession) {
        liveSessions[tabId] = session
        updateTab(tabId) { it.copy(isWebViewAlive = true) }
        enforcePoolMemoryCap(protectedTabId = tabId)
    }

    fun registerPort(tabId: String, port: WebExtension.Port) {
        extensionPorts[tabId] = port
    }

    fun unregisterPort(tabId: String, port: WebExtension.Port) {
        if (extensionPorts[tabId] === port) {
            extensionPorts.remove(tabId)
        }
    }

    fun postExtensionMessage(tabId: String, payload: JSONObject): Boolean {
        val port = extensionPorts[tabId] ?: return false
        return runCatching {
            port.postMessage(payload)
            true
        }.getOrDefault(false)
    }

    fun broadcastExtensionConfig(state: BrowserSettingsState, isAppDark: Boolean) {
        _tabs.value.forEach { tab ->
            val port = extensionPorts[tab.id] ?: return@forEach
            val host = BrowserUrlHandler.extractHost(tab.url)
            val msg = buildExtensionConfigMessage(state, host, isAppDark)
            runCatching { port.postMessage(msg) }
        }
    }

    /**
     * Handles GeckoView content process crash cleanly without crashing MikuMiku.
     */
    fun onSessionCrashed(tabId: String) {
        destroySessionForTab(tabId, deleteThumbnail = false)
        updateTab(tabId) { it.copy(isWebViewAlive = false, isLoading = false, progress = 0) }
    }

    /**
     * Captures a compact JPEG thumbnail asynchronously via `GeckoView.capturePixels()` (never in incognito!).
     */
    fun captureThumbnailAsync(tabId: String, geckoView: GeckoView?) {
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
        if (tab.isIncognito || tab.isHomePage || geckoView == null) return
        if (geckoView.width <= 0 || geckoView.height <= 0) return
        runCatching {
            geckoView.capturePixels().accept(
                { bitmap ->
                    if (bitmap != null) {
                        val path = saveScaledThumbnail(tabId, bitmap)
                        if (path != null) {
                            updateTab(tabId) { it.copy(thumbnailPath = path) }
                        }
                    }
                },
                { /* best-effort thumbnail */ },
            )
        }
    }

    fun registerMediaSession(tabId: String, mediaSession: MediaSession) {
        activeMediaSessions[tabId] = mediaSession
    }

    fun unregisterMediaSession(tabId: String) {
        activeMediaSessions.remove(tabId)
    }

    fun hibernateBackgroundSessions() {
        val active = _activeTabId.value
        val bgIds = liveSessions.keys.filter { it != active }.toList()
        bgIds.forEach { id ->
            deactivateSession(id)
            destroySessionForTab(id, deleteThumbnail = false)
            updateTab(id) { it.copy(isWebViewAlive = false) }
        }
    }

    fun deactivateSession(tabId: String) {
        val session = liveSessions[tabId] ?: return
        runCatching {
            session.setFocused(false)
            session.setActive(false)
        }
        activeMediaSessions[tabId]?.let { ms ->
            runCatching { ms.pause() }
        }
    }

    fun pauseAllSessions() {
        liveSessions.forEach { (_, session) ->
            runCatching {
                session.setFocused(false)
                session.setActive(false)
            }
        }
    }

    fun resumeActiveSession() {
        val active = _activeTabId.value ?: return
        liveSessions[active]?.let { session ->
            runCatching {
                session.setActive(true)
                session.setFocused(true)
            }
        }
    }

    fun clearAllSessionCaches() {
        GeckoRuntimeHost.clearCachesOnly()
    }

    fun liveSessionCount(): Int = liveSessions.size

    private fun enforcePoolMemoryCap(protectedTabId: String) {
        while (liveSessions.size > maxLiveSessions) {
            val victimId = liveSessions.keys.firstOrNull { id ->
                id != protectedTabId && id != _activeTabId.value
            } ?: break
            deactivateSession(victimId)
            destroySessionForTab(victimId, deleteThumbnail = false)
            updateTab(victimId) { it.copy(isWebViewAlive = false) }
        }
    }

    private fun destroySessionForTab(tabId: String, deleteThumbnail: Boolean) {
        activeMediaSessions.remove(tabId)
        extensionPorts.remove(tabId)?.let { runCatching { it.disconnect() } }
        val session = liveSessions.remove(tabId)
        if (session != null) {
            runCatching { session.stop() }
            runCatching { session.setActive(false) }
            runCatching { session.close() }
        }
        if (deleteThumbnail) {
            val f = File(thumbDir, "thumb_$tabId.jpg")
            if (f.exists()) runCatching { f.delete() }
        }
    }

    private fun saveScaledThumbnail(tabId: String, src: Bitmap): String? = runCatching {
        val targetW = 320
        val scale = targetW.toFloat() / src.width.toFloat().coerceAtLeast(1f)
        val targetH = (src.height * scale).toInt().coerceIn(180, 560)
        val scaled = Bitmap.createScaledBitmap(src, targetW, targetH, true)
        val outFile = File(thumbDir, "thumb_$tabId.jpg")
        FileOutputStream(outFile).use { fos ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 72, fos)
        }
        if (scaled !== src) scaled.recycle()
        outFile.absolutePath
    }.getOrNull()

    private fun persistSession() {
        runCatching {
            database.saveSessionTabs(_tabs.value, _activeTabId.value)
        }
    }

    companion object {
        fun buildExtensionConfigMessage(
            state: BrowserSettingsState,
            host: String,
            isAppDark: Boolean,
        ): JSONObject {
            val darkActive = state.isExtensionActiveForHost(BrowserExtensionId.DARK_MODE, host) ||
                (state.forceWebDarkMode && host !in state.extensionDisabledHosts[BrowserExtensionId.DARK_MODE.id].orEmpty())
            return JSONObject().apply {
                put("type", "apply_config")
                put("readerMode", state.isExtensionActiveForHost(BrowserExtensionId.READER_MODE, host))
                put("pageCleaner", state.isExtensionActiveForHost(BrowserExtensionId.PAGE_CLEANER, host))
                put("darkMode", darkActive || (isAppDark && state.forceWebDarkMode))
                put("bilingualTranslate", state.isExtensionActiveForHost(BrowserExtensionId.BILINGUAL_TRANSLATE, host))
                put("imageEnhancer", state.isExtensionActiveForHost(BrowserExtensionId.IMAGE_ENHANCER, host))
                put("webFontTuner", state.isExtensionActiveForHost(BrowserExtensionId.WEB_FONT_TUNER, host))
                put("fontSizePercent", state.fontSizePercent)
                put("fontFamily", state.webFontFamilyId)
            }
        }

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
