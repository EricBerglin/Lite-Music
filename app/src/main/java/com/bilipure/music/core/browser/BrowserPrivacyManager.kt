package com.bilipure.music.core.browser

import android.content.Context
import java.io.File

/**
 * Manages GeckoView-native browser privacy isolation & data clearing:
 * - Normal tabs run in GeckoView's persistent non-private context (completely isolated from MikuMiku's
 *   OkHttp `BiliCookieJar`, DeepSeek API keys, and Changheng local storage).
 * - Incognito tabs run in GeckoView's native Private Browsing mode (`GeckoSessionSettings.usePrivateMode(true)`),
 *   which guarantees true in-memory cookie/storage isolation on every Android 8.0+ device.
 * - Zero dependency on `android.webkit.WebView` or `androidx.webkit.ProfileStore`!
 */
class BrowserPrivacyManager(private val context: Context) {

    val isMultiProfileSupported: Boolean = true

    val isAlgorithmicDarkeningSupported: Boolean = true

    val isTrueIncognitoIsolationSupported: Boolean = true

    /**
     * Private browsing sessions in GeckoView are automatically isolated in memory and purged on close.
     */
    fun destroyIncognitoProfileIfPresent() {
        // GeckoView discards private-mode storage automatically when all private sessions close.
    }

    /**
     * Clears cookies, site storage, and caches strictly inside GeckoView's StorageController.
     * NEVER touches Bilibili OkHttp cookies (`BiliCookieJar`), music data, or AI keys!
     */
    fun clearBrowserCookiesAndStorage() {
        GeckoRuntimeHost.clearAllStorage()
    }

    fun clearBrowserCaches() {
        GeckoRuntimeHost.clearCachesOnly()
    }

    /**
     * Clears site storage & cookies for a specific host inside GeckoView.
     */
    fun clearSiteData(host: String) {
        GeckoRuntimeHost.clearHostStorage(host)
    }

    fun clearTabThumbnails() {
        val dir = File(context.cacheDir, THUMBNAIL_DIR_NAME)
        if (dir.exists()) {
            dir.listFiles()?.forEach { runCatching { it.delete() } }
        }
    }

    fun sweepStaleIncognitoProfiles() {
        // No leftover disk profiles under GeckoView native private browsing.
    }

    companion object {
        const val THUMBNAIL_DIR_NAME = "browser_tab_thumbs"
    }
}
