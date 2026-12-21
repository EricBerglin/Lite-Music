package com.bilipure.music.core.browser

import android.content.Context
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.File
import java.util.UUID

/**
 * Manages true OS-level browser data isolation using AndroidX WebKit `ProfileStore` (`MULTI_PROFILE`):
 * - Normal browsing runs in a dedicated `mikumiku_browser_main` profile (completely isolated from
 *   the app's OkHttp `BiliCookieJar` and from any WebView default profile).
 * - Incognito tabs run in a dedicated ephemeral `mikumiku_browser_incognito_<id>` profile that is
 *   physically deleted via `ProfileStore.deleteProfile(...)` when the last incognito tab closes.
 * - On older System WebView builds without `MULTI_PROFILE`, explicitly reports
 *   `isTrueIncognitoIsolationSupported == false` so the UI informs the user transparently.
 */
class BrowserPrivacyManager(private val context: Context) {

    @Volatile
    private var activeIncognitoProfileName: String? = null

    val isMultiProfileSupported: Boolean
        get() = runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        }.getOrDefault(false)

    val isAlgorithmicDarkeningSupported: Boolean
        get() = runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)
        }.getOrDefault(false)

    val isTrueIncognitoIsolationSupported: Boolean
        get() = isMultiProfileSupported

    /**
     * Attaches the appropriate isolated WebView profile BEFORE any URL is loaded in [webView].
     */
    fun attachProfile(webView: WebView, isIncognito: Boolean): String {
        if (!isMultiProfileSupported) {
            return Profile.DEFAULT_PROFILE_NAME
        }
        val profileName = if (isIncognito) {
            ensureIncognitoProfileName()
        } else {
            MAIN_BROWSER_PROFILE_NAME
        }
        runCatching {
            ProfileStore.getInstance().getOrCreateProfile(profileName)
            WebViewCompat.setProfile(webView, profileName)
        }
        return profileName
    }

    fun getCookieManagerFor(isIncognito: Boolean): CookieManager {
        if (isMultiProfileSupported) {
            val profileName = if (isIncognito) activeIncognitoProfileName else MAIN_BROWSER_PROFILE_NAME
            if (!profileName.isNullOrBlank()) {
                val cm = runCatching {
                    ProfileStore.getInstance().getProfile(profileName)?.cookieManager
                }.getOrNull()
                if (cm != null) return cm
            }
        }
        return CookieManager.getInstance()
    }

    fun getWebStorageFor(isIncognito: Boolean): WebStorage {
        if (isMultiProfileSupported) {
            val profileName = if (isIncognito) activeIncognitoProfileName else MAIN_BROWSER_PROFILE_NAME
            if (!profileName.isNullOrBlank()) {
                val ws = runCatching {
                    ProfileStore.getInstance().getProfile(profileName)?.webStorage
                }.getOrNull()
                if (ws != null) return ws
            }
        }
        return WebStorage.getInstance()
    }

    fun getGeolocationPermissionsFor(isIncognito: Boolean): GeolocationPermissions {
        if (isMultiProfileSupported) {
            val profileName = if (isIncognito) activeIncognitoProfileName else MAIN_BROWSER_PROFILE_NAME
            if (!profileName.isNullOrBlank()) {
                val gp = runCatching {
                    ProfileStore.getInstance().getProfile(profileName)?.geolocationPermissions
                }.getOrNull()
                if (gp != null) return gp
            }
        }
        return GeolocationPermissions.getInstance()
    }

    /**
     * Applies third-party cookie policy specifically to [webView] and its isolated profile.
     */
    fun applyCookiePolicy(webView: WebView, isIncognito: Boolean, blockThirdPartyCookies: Boolean) {
        val cm = getCookieManagerFor(isIncognito)
        runCatching {
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(webView, !blockThirdPartyCookies && !isIncognito)
        }
    }

    /**
     * Destroys the active ephemeral incognito WebView profile completely once all incognito tabs close.
     */
    fun destroyIncognitoProfileIfPresent() {
        val name = activeIncognitoProfileName ?: return
        activeIncognitoProfileName = null
        if (!isMultiProfileSupported) return
        runCatching {
            val store = ProfileStore.getInstance()
            store.getProfile(name)?.let { profile ->
                runCatching { profile.cookieManager.removeAllCookies(null) }
                runCatching { profile.webStorage.deleteAllData() }
                runCatching { profile.geolocationPermissions.clearAll() }
            }
            store.deleteProfile(name)
        }
    }

    /**
     * Clears cookies, DOM storage, and geolocation data strictly for the browser's isolated profile.
     * NEVER touches Bilibili OkHttp cookies (`BiliCookieJar`) or app SharedPreferences!
     */
    fun clearBrowserCookiesAndStorage() {
        val cm = getCookieManagerFor(isIncognito = false)
        runCatching {
            cm.removeAllCookies(null)
            cm.flush()
        }
        runCatching { getWebStorageFor(isIncognito = false).deleteAllData() }
        runCatching { getGeolocationPermissionsFor(isIncognito = false).clearAll() }
    }

    /**
     * Clears data for a specific origin (host) inside the browser's isolated profile.
     */
    fun clearSiteData(host: String) {
        val clean = host.trim().lowercase()
        if (clean.isBlank()) return
        val ws = getWebStorageFor(isIncognito = false)
        runCatching {
            ws.deleteOrigin("https://$clean")
            ws.deleteOrigin("https://www.$clean")
            ws.deleteOrigin("http://$clean")
        }
        val gp = getGeolocationPermissionsFor(isIncognito = false)
        runCatching {
            gp.clear("https://$clean")
            gp.clear("https://www.$clean")
            gp.clear("http://$clean")
        }
        // Expire cookies belonging specifically to this host without clearing other sites
        val cm = getCookieManagerFor(isIncognito = false)
        listOf("https://$clean", "https://www.$clean", "http://$clean").forEach { origin ->
            runCatching {
                val rawCookies = cm.getCookie(origin).orEmpty()
                rawCookies.split(';').forEach { pair ->
                    val name = pair.substringBefore('=').trim()
                    if (name.isNotBlank()) {
                        cm.setCookie(origin, "$name=; Max-Age=0; Path=/")
                    }
                }
            }
        }
        runCatching { cm.flush() }
    }

    /**
     * Clears cached tab thumbnails stored in app cache directory.
     */
    fun clearTabThumbnails() {
        val dir = File(context.cacheDir, THUMBNAIL_DIR_NAME)
        if (dir.exists()) {
            dir.listFiles()?.forEach { runCatching { it.delete() } }
        }
    }

    /**
     * Cleans up any orphaned ephemeral incognito profiles left behind by a previous process kill.
     */
    fun sweepStaleIncognitoProfiles() {
        if (!isMultiProfileSupported) return
        runCatching {
            val store = ProfileStore.getInstance()
            store.allProfileNames.forEach { name ->
                if (name.startsWith(INCOGNITO_PROFILE_PREFIX) && name != activeIncognitoProfileName) {
                    runCatching { store.deleteProfile(name) }
                }
            }
        }
    }

    private fun ensureIncognitoProfileName(): String {
        val existing = activeIncognitoProfileName
        if (!existing.isNullOrBlank()) return existing
        val fresh = "$INCOGNITO_PROFILE_PREFIX${UUID.randomUUID().toString().take(8)}"
        activeIncognitoProfileName = fresh
        return fresh
    }

    companion object {
        const val MAIN_BROWSER_PROFILE_NAME = "mikumiku_browser_main"
        const val INCOGNITO_PROFILE_PREFIX = "mikumiku_browser_incog_"
        const val THUMBNAIL_DIR_NAME = "browser_tab_thumbs"
    }
}
