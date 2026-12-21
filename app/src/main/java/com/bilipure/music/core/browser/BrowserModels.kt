package com.bilipure.music.core.browser

import kotlinx.serialization.Serializable

/**
 * Built-in search engines supported by MikuMiku Browser.
 */
@Serializable
enum class BrowserSearchEngine(
    val id: String,
    val labelZh: String,
    val searchUrlTemplate: String,
    val homeUrl: String,
) {
    BING("bing", "必应", "https://cn.bing.com/search?q=%s", "https://cn.bing.com/"),
    BAIDU("baidu", "百度", "https://www.baidu.com/s?wd=%s", "https://www.baidu.com/"),
    GOOGLE("google", "Google", "https://www.google.com/search?q=%s", "https://www.google.com/"),
    DUCKDUCKGO("ddg", "DuckDuckGo", "https://duckduckgo.com/?q=%s", "https://duckduckgo.com/"),
    BILIBILI("bili", "B站搜索", "https://search.bilibili.com/all?keyword=%s", "https://m.bilibili.com/"),
    CUSTOM("custom", "自定义", "https://cn.bing.com/search?q=%s", "https://cn.bing.com/");

    companion object {
        fun fromId(id: String?): BrowserSearchEngine =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: BING
    }
}

enum class BrowserSecurityState {
    HOME,
    SECURE_HTTPS,
    INSECURE_HTTP,
    SSL_ERROR,
}

enum class BrowserDownloadStatus(val id: String) {
    QUEUED("queued"),
    DOWNLOADING("downloading"),
    PAUSED("paused"),
    COMPLETED("completed"),
    FAILED("failed"),
    CANCELLED("cancelled");

    companion object {
        fun fromId(id: String?): BrowserDownloadStatus =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: FAILED
    }
}

enum class SitePermissionDecision(val id: String) {
    ASK("ask"),
    ALLOW("allow"),
    DENY("deny");

    companion object {
        fun fromId(id: String?): SitePermissionDecision =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: ASK
    }
}

enum class BrowserReaderTheme(val id: String, val labelZh: String) {
    FOLLOW_APP("follow", "跟随主题"),
    PAPER("paper", "柔白纸感"),
    SEPIA("sepia", "护眼暖黄"),
    NIGHT("night", "深色护眼");

    companion object {
        fun fromId(id: String?): BrowserReaderTheme =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: FOLLOW_APP
    }
}

/**
 * Isolated browser settings persisted strictly inside `mikumiku_browser_prefs`.
 */
@Serializable
data class BrowserSettingsState(
    val searchEngineId: String = BrowserSearchEngine.BING.id,
    val customSearchUrl: String = "https://cn.bing.com/search?q=%s",
    val customHomeUrl: String = "",
    val customBackgroundHex: String = "",
    val customBackgroundImagePath: String = "",
    val showRecentVisitsOnHome: Boolean = true,
    val adBlockEnabled: Boolean = true,
    val trackerBlockEnabled: Boolean = true,
    val blockPopups: Boolean = true,
    val blockExternalAppAutoJump: Boolean = true,
    val blockThirdPartyCookies: Boolean = true,
    val desktopModeDefault: Boolean = false,
    val forceWebDarkMode: Boolean = false,
    val fontSizePercent: Int = 100,
    val autoHideToolbars: Boolean = true,
    val fullScreenMode: Boolean = false,
    val restoreSessionOnStart: Boolean = true,
    val readerFontSizeSp: Float = 17f,
    val readerLineHeightMultiplier: Float = 1.68f,
    val readerThemeId: String = BrowserReaderTheme.FOLLOW_APP.id,
) {
    val searchEngine: BrowserSearchEngine get() = BrowserSearchEngine.fromId(searchEngineId)
    val readerTheme: BrowserReaderTheme get() = BrowserReaderTheme.fromId(readerThemeId)
}

/**
 * Immutable tab state observed by Compose UI.
 */
data class BrowserTab(
    val id: String,
    val title: String = "主页",
    val url: String = ABOUT_HOME_URL,
    val isIncognito: Boolean = false,
    val isDesktopMode: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val securityState: BrowserSecurityState = BrowserSecurityState.HOME,
    val scrollY: Int = 0,
    val blockedAdsCount: Int = 0,
    val faviconUrl: String = "",
    val thumbnailPath: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val lastActiveAtMs: Long = System.currentTimeMillis(),
    val isWebViewAlive: Boolean = false,
) {
    val isHomePage: Boolean get() = url.isBlank() || url == ABOUT_HOME_URL

    companion object {
        const val ABOUT_HOME_URL = "mikumiku://home"
    }
}

data class ClosedTabRecord(
    val title: String,
    val url: String,
    val isDesktopMode: Boolean,
    val scrollY: Int,
    val closedAtMs: Long = System.currentTimeMillis(),
)

data class BrowserBookmark(
    val id: Long = 0L,
    val title: String,
    val url: String,
    val folder: String = "默认收藏",
    val createdAtMs: Long = System.currentTimeMillis(),
)

data class BrowserHistoryEntry(
    val id: Long = 0L,
    val title: String,
    val url: String,
    val host: String,
    val visitedAtMs: Long = System.currentTimeMillis(),
    val visitCount: Int = 1,
)

data class BrowserQuickDial(
    val id: Long = 0L,
    val title: String,
    val url: String,
    val sortOrder: Int = 0,
    val iconColorHex: String = "",
)

data class BrowserDownloadItem(
    val id: String,
    val url: String,
    val fileName: String,
    val mimeType: String,
    val savePath: String,
    val sourceHost: String,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = -1L,
    val status: BrowserDownloadStatus = BrowserDownloadStatus.QUEUED,
    val supportsResume: Boolean = false,
    val errorMessage: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

    val isSupportedEbook: Boolean
        get() {
            val lower = fileName.lowercase()
            return lower.endsWith(".epub") || lower.endsWith(".pdf") || lower.endsWith(".txt")
        }

    val isApkFile: Boolean
        get() = fileName.lowercase().endsWith(".apk") || mimeType.equals("application/vnd.android.package-archive", ignoreCase = true)
}

data class BrowserSiteSetting(
    val host: String,
    val adBlockWhitelisted: Boolean = false,
    val desktopModeOverride: Boolean? = null,
    val blockPopupsOverride: Boolean? = null,
    val jsEnabled: Boolean = true,
    val cameraPermission: SitePermissionDecision = SitePermissionDecision.ASK,
    val micPermission: SitePermissionDecision = SitePermissionDecision.ASK,
    val locationPermission: SitePermissionDecision = SitePermissionDecision.ASK,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

data class PendingDownloadConfirm(
    val url: String,
    val suggestedFileName: String,
    val mimeType: String,
    val contentLength: Long,
    val sourceHost: String,
    val pageUrl: String,
    val userAgent: String,
    val isApkWarning: Boolean,
)

data class ExternalAppRedirectRequest(
    val rawUrl: String,
    val targetScheme: String,
    val sourceHost: String,
    val description: String,
)

data class SitePermissionPrompt(
    val host: String,
    val permissions: List<String>,
    val onDecision: (granted: Boolean, remember: Boolean) -> Unit,
)

data class BrowserLongPressTarget(
    val type: LongPressType,
    val url: String,
    val imageUrl: String = "",
    val anchorText: String = "",
) {
    enum class LongPressType {
        LINK,
        IMAGE,
        IMAGE_LINK,
    }
}

data class WebReaderArticle(
    val url: String,
    val title: String,
    val author: String = "",
    val siteName: String = "",
    val leadImageUrl: String = "",
    val paragraphs: List<String>,
    val extractedAtMs: Long = System.currentTimeMillis(),
) {
    val wordCount: Int get() = paragraphs.sumOf { it.length }
}

/**
 * Context for how MikuMiku launched the browser so back navigation always restores the exact caller page.
 */
data class BrowserLaunchRequest(
    val initialUrl: String? = null,
    val titleHint: String = "",
    val openDirectlyWithoutHome: Boolean = false,
    val sourceTag: String = "mine",
)
