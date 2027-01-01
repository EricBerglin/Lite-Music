package com.bilipure.music.core.browser

import android.content.Context
import android.util.Log
import com.bilipure.music.BuildConfig
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

/**
 * Singleton lazy GeckoRuntime host for MikuMiku's unified GeckoView browser engine.
 *
 * Design guarantees:
 * - Strictly lazy: NEVER instantiated during MikuMiku cold start or music playback.
 * - Single shared `GeckoRuntime` instance across the process (per Mozilla GeckoView guidelines).
 * - Configures official Enhanced Tracking Protection (`ContentBlocking.Settings`), HTTPS-First/Only,
 *   font scaling, and preferred color scheme.
 * - Installs and caches our built-in WebExtension (`mikumiku-toolkit@bilipure.music`) powering
 *   Mozilla Readability, Zhihu visible-DOM extraction, page cleanup, dark mode, bilingual translation,
 *   image lightbox, and font tuning.
 */
object GeckoRuntimeHost {

    private const val TAG = "MikuGeckoRuntime"
    const val TOOLKIT_EXTENSION_ID = "mikumiku-toolkit@bilipure.music"
    const val TOOLKIT_EXTENSION_URI = "resource://android/assets/extensions/mikumiku_toolkit/"
    const val TOOLKIT_NATIVE_APP = "mikumiku_toolkit"

    @Volatile
    private var runtime: GeckoRuntime? = null

    @Volatile
    private var toolkitExtension: WebExtension? = null

    @Volatile
    private var toolkitInstallStarted = false

    private val extensionListeners = ArrayList<(WebExtension) -> Unit>()

    val isInitialized: Boolean
        get() = runtime != null

    val geckoEngineVersion: String
        get() = runCatching {
            org.mozilla.geckoview.BuildConfig.MOZ_APP_VERSION
        }.getOrDefault("150.0")

    fun getOrCreate(context: Context, initialSettings: BrowserSettingsState = BrowserSettingsState()): GeckoRuntime {
        runtime?.let { return it }
        return synchronized(this) {
            runtime?.let { return@synchronized it }
            val appCtx = context.applicationContext
            val cbSettings = buildContentBlockingSettings(initialSettings)
            val rtSettings = GeckoRuntimeSettings.Builder()
                .javaScriptEnabled(true)
                .consoleOutput(BuildConfig.DEBUG)
                .remoteDebuggingEnabled(BuildConfig.DEBUG)
                .automaticFontSizeAdjustment(false)
                .fontSizeFactor((initialSettings.fontSizePercent / 100f).coerceIn(0.75f, 1.75f))
                .contentBlocking(cbSettings)
                .allowInsecureConnections(
                    if (initialSettings.httpsOnlyMode) GeckoRuntimeSettings.HTTPS_ONLY else GeckoRuntimeSettings.ALLOW_ALL,
                )
                .build()

            val created = GeckoRuntime.create(appCtx, rtSettings)
            runtime = created
            ensureToolkitInstalled(created)
            created
        }
    }

    fun getIfInitialized(): GeckoRuntime? = runtime

    fun getToolkitExtension(): WebExtension? = toolkitExtension

    fun whenToolkitReady(listener: (WebExtension) -> Unit) {
        val ready = toolkitExtension
        if (ready != null) {
            listener(ready)
            return
        }
        synchronized(this) {
            val again = toolkitExtension
            if (again != null) {
                listener(again)
            } else {
                extensionListeners += listener
            }
        }
        runtime?.let { ensureToolkitInstalled(it) }
    }

    private fun ensureToolkitInstalled(rt: GeckoRuntime) {
        if (toolkitExtension != null || toolkitInstallStarted) return
        toolkitInstallStarted = true
        runCatching {
            rt.webExtensionController
                .ensureBuiltIn(TOOLKIT_EXTENSION_URI, TOOLKIT_EXTENSION_ID)
                .accept(
                    { ext ->
                        if (ext != null) {
                            toolkitExtension = ext
                            val pending = synchronized(this) {
                                val copy = extensionListeners.toList()
                                extensionListeners.clear()
                                copy
                            }
                            pending.forEach { cb -> runCatching { cb(ext) } }
                        }
                    },
                    { err ->
                        toolkitInstallStarted = false
                        if (BuildConfig.DEBUG) {
                            Log.w(TAG, "Built-in toolkit WebExtension install failed: ${err?.message}")
                        }
                    },
                )
        }.onFailure {
            toolkitInstallStarted = false
        }
    }

    fun applyRuntimeSettings(state: BrowserSettingsState, isAppDark: Boolean) {
        val rt = runtime ?: return
        runCatching {
            val s = rt.settings
            s.automaticFontSizeAdjustment = false
            s.fontSizeFactor = (state.fontSizePercent / 100f).coerceIn(0.75f, 1.75f)
            s.preferredColorScheme = if (isAppDark || state.forceWebDarkMode) {
                GeckoRuntimeSettings.COLOR_SCHEME_DARK
            } else {
                GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
            }
            s.allowInsecureConnections = if (state.httpsOnlyMode) {
                GeckoRuntimeSettings.HTTPS_ONLY
            } else {
                GeckoRuntimeSettings.ALLOW_ALL
            }
            val cb = s.contentBlocking
            when (state.protectionLevel) {
                BrowserProtectionLevel.STRICT -> {
                    cb.setEnhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.STRICT)
                    cb.setAntiTracking(ContentBlocking.AntiTracking.STRICT)
                    cb.setCookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
                    cb.setStrictSocialTrackingProtection(true)
                }
                BrowserProtectionLevel.STANDARD -> {
                    cb.setEnhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.DEFAULT)
                    cb.setAntiTracking(
                        if (state.trackerBlockEnabled) ContentBlocking.AntiTracking.DEFAULT else ContentBlocking.AntiTracking.NONE,
                    )
                    cb.setCookieBehavior(
                        if (state.blockThirdPartyCookies) {
                            ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS
                        } else {
                            ContentBlocking.CookieBehavior.ACCEPT_ALL
                        },
                    )
                    cb.setStrictSocialTrackingProtection(false)
                }
                BrowserProtectionLevel.OFF -> {
                    cb.setEnhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.NONE)
                    cb.setAntiTracking(ContentBlocking.AntiTracking.NONE)
                    cb.setCookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_ALL)
                    cb.setStrictSocialTrackingProtection(false)
                }
            }
        }
    }

    /**
     * Temporarily relaxes GeckoView's Total Cookie Protection & Enhanced Tracking Protection
     * for multi-subdomain authenticated web readers (such as Z-Library Online Reader, where login
     * cookies on the portal domain must be readable by the reader/CDN subdomain), restoring the
     * user's configured protection level automatically on exit.
     */
    fun applyRelaxedSiteCookieMode(
        relaxed: Boolean,
        fallbackState: BrowserSettingsState,
        isAppDark: Boolean,
    ) {
        val rt = runtime ?: return
        if (!relaxed) {
            applyRuntimeSettings(fallbackState, isAppDark)
            return
        }
        runCatching {
            val cb = rt.settings.contentBlocking
            cb.setEnhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.NONE)
            cb.setAntiTracking(ContentBlocking.AntiTracking.NONE)
            cb.setCookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_ALL)
            cb.setStrictSocialTrackingProtection(false)
        }
    }

    fun clearAllStorage() {
        val rt = runtime ?: return
        runCatching {
            rt.storageController.clearData(StorageController.ClearFlags.ALL)
        }
    }

    fun clearCachesOnly() {
        val rt = runtime ?: return
        runCatching {
            rt.storageController.clearData(StorageController.ClearFlags.ALL_CACHES)
        }
    }

    fun clearHostStorage(host: String) {
        val clean = host.trim().lowercase()
        if (clean.isBlank()) return
        val rt = runtime ?: return
        runCatching {
            rt.storageController.clearDataFromHost(clean, StorageController.ClearFlags.SITE_DATA)
        }
    }

    fun notifyMemoryPressure(level: Int) {
        if (runtime == null) return
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            clearCachesOnly()
        }
    }

    private fun buildContentBlockingSettings(state: BrowserSettingsState): ContentBlocking.Settings {
        val b = ContentBlocking.Settings.Builder()
        when (state.protectionLevel) {
            BrowserProtectionLevel.STRICT -> {
                b.enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.STRICT)
                b.antiTracking(ContentBlocking.AntiTracking.STRICT)
                b.cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
                b.strictSocialTrackingProtection(true)
            }
            BrowserProtectionLevel.STANDARD -> {
                b.enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.DEFAULT)
                b.antiTracking(if (state.trackerBlockEnabled) ContentBlocking.AntiTracking.DEFAULT else ContentBlocking.AntiTracking.NONE)
                b.cookieBehavior(
                    if (state.blockThirdPartyCookies) {
                        ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS
                    } else {
                        ContentBlocking.CookieBehavior.ACCEPT_ALL
                    },
                )
            }
            BrowserProtectionLevel.OFF -> {
                b.enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.NONE)
                b.antiTracking(ContentBlocking.AntiTracking.NONE)
                b.cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_ALL)
            }
        }
        return b.build()
    }
}
