package com.bilipure.music.core.browser

import kotlinx.serialization.Serializable

/**
 * Built-in search engines supported by MikuMiku GeckoView Browser.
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

enum class BrowserProtectionLevel(val id: String, val labelZh: String, val descZh: String) {
    STANDARD("standard", "标准模式", "默认开启，拦截常见追踪器与干扰弹窗，优先保证网页正常可用"),
    STRICT("strict", "严格模式", "增强广告、社交与指纹追踪拦截，适合注重隐私的浏览"),
    OFF("off", "关闭过滤", "关闭全局内容拦截（建议仅针对个别站点关闭）");

    companion object {
        fun fromId(id: String?): BrowserProtectionLevel =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: STANDARD
    }
}

enum class BrowserAddressBarPosition(val id: String, val labelZh: String) {
    TOP("top", "顶部地址栏"),
    BOTTOM("bottom", "底部地址栏");

    companion object {
        fun fromId(id: String?): BrowserAddressBarPosition =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: TOP
    }
}

enum class BrowserAutoplayPolicy(val id: String, val labelZh: String) {
    ALLOW_ALL("allow_all", "允许自动播放"),
    BLOCK_AUDIO("block_audio", "仅允许静音自动播放（推荐）"),
    BLOCK_ALL("block_all", "禁止全部自动播放");

    companion object {
        fun fromId(id: String?): BrowserAutoplayPolicy =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: BLOCK_AUDIO
    }
}

enum class BrowserExtensionId(
    val id: String,
    val nameZh: String,
    val descZh: String,
    val permissionsZh: String,
    val defaultEnabled: Boolean,
) {
    READER_MODE(
        id = "reader_mode",
        nameZh = "智能阅读模式（Readability）",
        descZh = "基于 Mozilla Readability 与知乎专属解析，自动识别正文并支持纯净排版与朗读",
        permissionsZh = "读取当前页面可见正文 DOM",
        defaultEnabled = true,
    ),
    PAGE_CLEANER(
        id = "page_cleaner",
        nameZh = "网页净化",
        descZh = "去除无关跳转 App 浮层、推广横幅与遮罩，不破坏登录与媒体播放",
        permissionsZh = "注入当前页面净化样式表",
        defaultEnabled = true,
    ),
    DARK_MODE(
        id = "dark_mode",
        nameZh = "网页暗黑模式",
        descZh = "智能暗色滤镜，自动保护图片、视频与画布不反色",
        permissionsZh = "注入当前页面暗色样式表",
        defaultEnabled = false,
    ),
    BILINGUAL_TRANSLATE(
        id = "bilingual_translate",
        nameZh = "双语对照翻译",
        descZh = "配合 AI 网页助手在原文段落下方嵌入中文对照译文，可随时还原",
        permissionsZh = "在当前页面插入/移除译文段落",
        defaultEnabled = true,
    ),
    IMAGE_ENHANCER(
        id = "image_enhancer",
        nameZh = "图片查看增强",
        descZh = "双击网页正文大图直接呼出原生灯箱与双指缩放浏览",
        permissionsZh = "读取当前页面可见图片地址",
        defaultEnabled = true,
    ),
    WEB_FONT_TUNER(
        id = "web_font_tuner",
        nameZh = "网页字体与字号调节",
        descZh = "按你的字体与缩放偏好统一优化网页正文可读性",
        permissionsZh = "注入当前页面字体样式表",
        defaultEnabled = true,
    );

    companion object {
        val defaultEnabledIds: Set<String> = entries.filter { it.defaultEnabled }.map { it.id }.toSet()

        fun fromId(id: String?): BrowserExtensionId? =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) }
    }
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

enum class BrowserReaderTheme(
    val id: String,
    val labelZh: String,
    val bgHex: Long,
    val textHex: Long,
    val mutedHex: Long,
) {
    FOLLOW_APP("follow", "跟随主题", 0xFFFFFFFF, 0xFF1F2329, 0xFF6B7280),
    PAPER("paper", "纯白", 0xFFFFFFFF, 0xFF1F2329, 0xFF6B7280),
    EYE_GREEN("eye_green", "护眼绿", 0xFFE3F2E5, 0xFF1E3323, 0xFF56725C),
    SEPIA("sepia", "羊皮纸", 0xFFF4ECD8, 0xFF3E3022, 0xFF7B6B58),
    GRAY("gray", "浅灰", 0xFFECEEF1, 0xFF23272F, 0xFF68707D),
    NIGHT("night", "纯黑", 0xFF000000, 0xFFD0D5DD, 0xFF8B93A1);

    companion object {
        fun fromId(id: String?): BrowserReaderTheme =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: FOLLOW_APP
    }
}

/**
 * Isolated browser settings persisted strictly inside `mikumiku_browser_prefs`.
 * All new fields have defaults so existing saved settings deserialize seamlessly.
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
    val protectionLevelId: String = BrowserProtectionLevel.STANDARD.id,
    val httpsOnlyMode: Boolean = true,
    val blockPopups: Boolean = true,
    val blockExternalAppAutoJump: Boolean = true,
    val blockThirdPartyCookies: Boolean = true,
    val autoplayPolicyId: String = BrowserAutoplayPolicy.BLOCK_AUDIO.id,
    val desktopModeDefault: Boolean = false,
    val forceWebDarkMode: Boolean = false,
    val fontSizePercent: Int = 100,
    val webFontFamilyId: String = "system",
    val addressBarPositionId: String = BrowserAddressBarPosition.TOP.id,
    val autoHideToolbars: Boolean = true,
    val fullScreenMode: Boolean = false,
    val restoreSessionOnStart: Boolean = true,
    val gestureToolbarSwipeTab: Boolean = true,
    val gestureDoubleTapTop: Boolean = true,
    val autoEnterReaderMode: Boolean = false,
    val readerAutoTts: Boolean = false,
    val readerFontSizeSp: Float = 17f,
    val readerLineHeightMultiplier: Float = 1.68f,
    val readerLetterSpacingEm: Float = 0.02f,
    val readerParagraphSpacingDp: Float = 12f,
    val readerFontFamilyId: String = "sans",
    val readerThemeId: String = BrowserReaderTheme.FOLLOW_APP.id,
    val enabledExtensions: Set<String> = BrowserExtensionId.defaultEnabledIds,
    val extensionDisabledHosts: Map<String, Set<String>> = emptyMap(),
) {
    val searchEngine: BrowserSearchEngine get() = BrowserSearchEngine.fromId(searchEngineId)
    val readerTheme: BrowserReaderTheme get() = BrowserReaderTheme.fromId(readerThemeId)
    val protectionLevel: BrowserProtectionLevel get() = BrowserProtectionLevel.fromId(protectionLevelId)
    val addressBarPosition: BrowserAddressBarPosition get() = BrowserAddressBarPosition.fromId(addressBarPositionId)
    val autoplayPolicy: BrowserAutoplayPolicy get() = BrowserAutoplayPolicy.fromId(autoplayPolicyId)

    fun isExtensionActiveForHost(ext: BrowserExtensionId, host: String): Boolean {
        val globallyEnabled = if (ext == BrowserExtensionId.DARK_MODE) {
            forceWebDarkMode || (ext.id in enabledExtensions)
        } else {
            ext.id in enabledExtensions
        }
        if (!globallyEnabled) return false
        val cleanHost = host.trim().lowercase().removePrefix("www.")
        if (cleanHost.isBlank()) return true
        val disabledSet = extensionDisabledHosts[ext.id].orEmpty()
        return cleanHost !in disabledSet
    }
}

/**
 * Immutable tab state observed by Compose UI.
 */
data class BrowserTab(
    val id: String,
    val title: String = "主页",
    val url: String = ABOUT_HOME_URL,
    val isIncognito: Boolean = false,
    val isPinned: Boolean = false,
    val isDesktopMode: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val securityState: BrowserSecurityState = BrowserSecurityState.HOME,
    val scrollY: Int = 0,
    val blockedAdsCount: Int = 0,
    val readerAvailable: Boolean = false,
    val mediaPlaying: Boolean = false,
    val faviconUrl: String = "",
    val thumbnailPath: String = "",
    val historyBackStack: List<Pair<String, String>> = emptyList(),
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

@Serializable
data class ReaderBlock(
    val kind: String = "paragraph", // heading | paragraph | quote | code | list | table | image
    val text: String = "",
    val url: String = "",
)

@Serializable
data class WebReaderArticle(
    val url: String,
    val title: String,
    val author: String = "",
    val publishedTime: String = "",
    val siteName: String = "",
    val leadImageUrl: String = "",
    val paragraphs: List<String> = emptyList(),
    val blocks: List<ReaderBlock> = emptyList(),
    val images: List<String> = emptyList(),
    val extractedAtMs: Long = System.currentTimeMillis(),
) {
    val effectiveBlocks: List<ReaderBlock>
        get() = if (blocks.isNotEmpty()) blocks else paragraphs.map { ReaderBlock(kind = "paragraph", text = it) }

    val wordCount: Int
        get() = effectiveBlocks.sumOf { if (it.kind == "image") 0 else it.text.length }

    fun plainTextForTts(): String = buildString {
        appendLine(title)
        effectiveBlocks.forEach { b ->
            if (b.kind != "image" && b.text.isNotBlank()) {
                appendLine(b.text)
            }
        }
    }.trim()
}

/**
 * Context for how MikuMiku launched the browser so back navigation always restores the exact caller page.
 */
data class BrowserLaunchRequest(
    val initialUrl: String? = null,
    val titleHint: String = "",
    val openDirectlyWithoutHome: Boolean = false,
    val sourceTag: String = "mine",
    val immersiveMode: Boolean = false,
)
