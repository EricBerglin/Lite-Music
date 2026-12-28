package com.bilipure.music.ui.screens

import java.util.Locale

/**
 * Pure URL security helpers for Zhihu web pages.
 * Actual in-app Zhihu browsing now runs exclusively on MikuMiku's unified Mozilla GeckoView Browser
 * (`SubPage.Browser` -> `BrowserScreen.kt`), with zero `android.webkit.WebView` fallback.
 */
internal fun sanitizeZhihuWebUrl(rawUrl: String): String {
    val clean = rawUrl.trim()
    if (clean.isBlank()) return ""
    val normalized = when {
        clean.startsWith("https://", ignoreCase = true) -> clean
        clean.startsWith("http://", ignoreCase = true) -> "https://" + clean.removePrefix("http://")
        else -> return ""
    }
    val host = runCatching { java.net.URI(normalized).host.orEmpty() }.getOrDefault("")
    return if (isAllowedZhihuNavigationHost(host)) normalized else ""
}

internal fun isAllowedZhihuNavigationHost(hostRaw: String): Boolean {
    val host = hostRaw.trim().lowercase(Locale.ROOT)
    if (host.isBlank()) return false
    return host == "zhihu.com" ||
        host.endsWith(".zhihu.com") ||
        host == "zhimg.com" ||
        host.endsWith(".zhimg.com")
}
