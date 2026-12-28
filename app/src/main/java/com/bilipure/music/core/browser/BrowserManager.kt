package com.bilipure.music.core.browser

import android.content.Context
import com.bilipure.music.core.ai.DeepSeekClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Unified entry facade for MikuMiku's standalone GeckoView native browser module.
 * Coordinates tabs (GeckoSession LRU pool), history, bookmarks, downloads, Enhanced Tracking Protection,
 * custom ad/tracker filter rules, built-in WebExtensions, permissions, offline reader articles, and AI assistance.
 */
class BrowserManager(
    context: Context,
    deepSeekClient: DeepSeekClient,
) {
    private val appContext = context.applicationContext

    val database: BrowserDatabase = BrowserDatabase(appContext)
    val settings: BrowserSettings = BrowserSettings(appContext)
    val privacyManager: BrowserPrivacyManager = BrowserPrivacyManager(appContext)
    val adBlocker: BrowserAdBlocker = BrowserAdBlocker()
    val permissionManager: BrowserPermissionManager = BrowserPermissionManager(database)
    val historyManager: BrowserHistoryManager = BrowserHistoryManager(database)
    val bookmarkManager: BrowserBookmarkManager = BrowserBookmarkManager(database)
    val downloadManager: BrowserDownloadManager = BrowserDownloadManager(appContext, database, privacyManager)
    val tabManager: BrowserTabManager = BrowserTabManager(appContext, database, settings, privacyManager)
    val aiAssistant: BrowserAiAssistant = BrowserAiAssistant(deepSeekClient)

    private val _initialized = MutableStateFlow(false)
    val initialized: StateFlow<Boolean> = _initialized.asStateFlow()

    fun ensureInitialized() {
        if (_initialized.value) return
        synchronized(this) {
            if (_initialized.value) return
            val savedRules = settings.getCustomAdRules()
            if (savedRules.isNotBlank()) {
                adBlocker.addCustomRules(savedRules)
            }
            val whitelistedHosts = database.listAllSiteSettings()
                .filter { it.adBlockWhitelisted }
                .map { it.host }
            adBlocker.updateWhitelistedHosts(whitelistedHosts)
            bookmarkManager.refresh()
            historyManager.refresh()
            downloadManager.loadSavedDownloads()
            tabManager.initializeSession()
            _initialized.value = true
        }
    }

    fun syncRuntimeSettings(isAppDark: Boolean) {
        val state = settings.state.value
        GeckoRuntimeHost.applyRuntimeSettings(state, isAppDark)
        tabManager.broadcastExtensionConfig(state, isAppDark)
    }

    fun toggleSiteAdBlockWhitelist(host: String): Boolean {
        val clean = host.trim().lowercase().removePrefix("www.")
        if (clean.isBlank()) return false
        val current = permissionManager.getSiteSetting(clean)
        val nextWhitelisted = !current.adBlockWhitelisted
        permissionManager.saveSiteSetting(current.copy(adBlockWhitelisted = nextWhitelisted))
        adBlocker.setSiteWhitelisted(clean, nextWhitelisted)
        return nextWhitelisted
    }

    fun toggleExtension(ext: BrowserExtensionId, enabled: Boolean, isAppDark: Boolean = false) {
        settings.update { cur ->
            val nextSet = if (enabled) cur.enabledExtensions + ext.id else cur.enabledExtensions - ext.id
            if (ext == BrowserExtensionId.DARK_MODE) {
                cur.copy(enabledExtensions = nextSet, forceWebDarkMode = enabled)
            } else {
                cur.copy(enabledExtensions = nextSet)
            }
        }
        syncRuntimeSettings(isAppDark)
    }

    fun toggleExtensionForHost(ext: BrowserExtensionId, host: String, isAppDark: Boolean = false): Boolean {
        val clean = host.trim().lowercase().removePrefix("www.")
        if (clean.isBlank()) return false
        var nowEnabledForHost = true
        settings.update { cur ->
            val existing = cur.extensionDisabledHosts[ext.id].orEmpty()
            val updated = if (clean in existing) {
                nowEnabledForHost = true
                existing - clean
            } else {
                nowEnabledForHost = false
                existing + clean
            }
            val nextMap = cur.extensionDisabledHosts.toMutableMap()
            if (updated.isEmpty()) nextMap.remove(ext.id) else nextMap[ext.id] = updated
            cur.copy(extensionDisabledHosts = nextMap)
        }
        syncRuntimeSettings(isAppDark)
        return nowEnabledForHost
    }

    fun resetAllExtensions(isAppDark: Boolean = false) {
        settings.update { cur ->
            cur.copy(
                enabledExtensions = BrowserExtensionId.defaultEnabledIds,
                extensionDisabledHosts = emptyMap(),
                forceWebDarkMode = false,
            )
        }
        syncRuntimeSettings(isAppDark)
    }

    /**
     * Clears selected browser data strictly inside MikuMiku GeckoView Browser's isolated storage.
     * NEVER clears Bilibili login cookies, music playlists, downloads, novels, or AI keys!
     */
    fun clearBrowsingData(
        clearHistory: Boolean = true,
        clearCookiesAndSiteStorage: Boolean = true,
        clearCache: Boolean = true,
        clearSiteSettings: Boolean = false,
    ) {
        if (clearHistory) {
            historyManager.clearAll()
        }
        if (clearCookiesAndSiteStorage) {
            privacyManager.clearBrowserCookiesAndStorage()
        }
        if (clearCache) {
            tabManager.clearAllSessionCaches()
            privacyManager.clearBrowserCaches()
            privacyManager.clearTabThumbnails()
        }
        if (clearSiteSettings) {
            database.clearAllSiteSettings()
            adBlocker.updateWhitelistedHosts(emptyList())
        }
    }

    fun addCustomAdRules(rulesText: String): Int {
        val added = adBlocker.addCustomRules(rulesText)
        val combined = buildString {
            val prev = settings.getCustomAdRules()
            if (prev.isNotBlank()) appendLine(prev)
            append(rulesText.trim())
        }.trim()
        settings.saveCustomAdRules(combined)
        return added
    }
}
