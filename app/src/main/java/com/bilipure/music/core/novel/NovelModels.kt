package com.bilipure.music.core.novel

import kotlinx.serialization.Serializable

/**
 * Unified 12-category taxonomy for the MikuMiku Novel Reader module.
 * All remote sources & local imports map into these normalized categories.
 */
@Serializable
enum class NovelCategory(val id: String, val labelZh: String) {
    XUANHUAN("xuanhuan", "玄幻奇幻"),
    WUXIA("wuxia", "武侠仙侠"),
    URBAN("urban", "都市生活"),
    HISTORY("history", "历史军事"),
    SCIFI("scifi", "科幻未来"),
    MYSTERY("mystery", "悬疑推理"),
    GAMING("gaming", "游戏竞技"),
    ACG_FANFIC("acg_fanfic", "二次元同人"),
    LIGHT_NOVEL("light_novel", "轻小说"),
    MODERN_ROMANCE("modern_romance", "现代言情"),
    ANCIENT_ROMANCE("ancient_romance", "古代言情"),
    OTHER("other", "其他");

    companion object {
        fun fromRaw(raw: String?): NovelCategory {
            val s = raw.orEmpty().lowercase()
            return when {
                s.contains("玄幻") || s.contains("奇幻") || s.contains("魔法") || s.contains("fantasy") || s.contains("myth") -> XUANHUAN
                s.contains("武侠") || s.contains("仙侠") || s.contains("修真") || s.contains("神魔") || s.contains("侠义") -> WUXIA
                s.contains("都市") || s.contains("职场") || s.contains("现实") || s.contains("生活") || s.contains("世情") || s.contains("社会") -> URBAN
                s.contains("历史") || s.contains("军事") || s.contains("三国") || s.contains("演义") || s.contains("史") || s.contains("history") || s.contains("war") -> HISTORY
                s.contains("科幻") || s.contains("未来") || s.contains("星际") || s.contains("science fiction") || s.contains("sci-fi") -> SCIFI
                s.contains("悬疑") || s.contains("推理") || s.contains("侦探") || s.contains("志怪") || s.contains("聊斋") || s.contains("mystery") || s.contains("detective") || s.contains("horror") -> MYSTERY
                s.contains("游戏") || s.contains("竞技") || s.contains("网游") || s.contains("电竞") -> GAMING
                s.contains("同人") || s.contains("二次元") || s.contains("动漫") -> ACG_FANFIC
                s.contains("轻小说") || s.contains("light novel") -> LIGHT_NOVEL
                s.contains("现代言情") || s.contains("言情") || s.contains("romance") || s.contains("love") -> MODERN_ROMANCE
                s.contains("古代言情") || s.contains("宫斗") || s.contains("宅斗") || s.contains("红楼") || s.contains("才子佳人") -> ANCIENT_ROMANCE
                else -> OTHER
            }
        }

        fun fromId(id: String?): NovelCategory =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: OTHER
    }
}

@Serializable
enum class NovelStatus(val labelZh: String) {
    SERIALIZING("连载中"),
    COMPLETED("已完结"),
    UNKNOWN("状态未知");
}

@Serializable
data class NovelWebSite(
    val id: String,
    val name: String,
    val url: String,
    val note: String = "",
    val isBuiltIn: Boolean = false,
) {
    val hostLabel: String
        get() = runCatching { java.net.URI(url).host.orEmpty().removePrefix("www.") }
            .getOrDefault("")
            .ifBlank { url.removePrefix("https://").removePrefix("http://").substringBefore('/') }

    companion object {
        fun normalizeUrl(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return ""
            return if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }

        fun defaultSites(): List<NovelWebSite> = listOf(
            NovelWebSite(
                id = "builtin_shu9999",
                name = "笔趣阁02",
                url = "https://shu9999.com/%E7%AC%94%E8%B6%A3%E9%98%8102/",
                note = "内置浏览器直达 · 支持阅读模式与广告拦截",
                isBuiltIn = true,
            ),
            NovelWebSite(
                id = "builtin_66lai",
                name = "66lai 小说",
                url = "https://www.66lai.com",
                note = "内置浏览器直达 · 支持阅读模式与广告拦截",
                isBuiltIn = true,
            ),
            NovelWebSite(
                id = "builtin_ncjjjz",
                name = "ncjjjz",
                url = "https://www.ncjjjz.com",
                note = "内置浏览器直达 · 支持阅读模式与广告拦截",
                isBuiltIn = true,
            ),
        )
    }
}

@Serializable
enum class NovelSourceType(val labelZh: String) {
    WIKISOURCE_API("公版维基文库"),
    GUTENDEX_API("古登堡公版书库"),
    DECLARATIVE_RULE("自定义声明式规则"),
    LOCAL_FILE("本地文件"),
    EXTERNAL_REFERENCE("外站参考（仅浏览器打开）");
}

@Serializable
enum class NovelPageTurnMode(val id: String, val labelZh: String) {
    SLIDE("slide", "平移"),
    COVER("cover", "覆盖"),
    SIMULATION("simulation", "仿真"),
    SCROLL("scroll", "上下滚动"),
    NONE("none", "无动画");

    companion object {
        fun fromId(id: String?): NovelPageTurnMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SLIDE
    }
}

@Serializable
enum class NovelReaderThemePreset(
    val id: String,
    val labelZh: String,
    val bgHex: Long,
    val textHex: Long,
    val secondaryTextHex: Long,
    val isDark: Boolean,
) {
    PURE_WHITE("pure_white", "纯白", 0xFFFFFFFF, 0xFF1F2329, 0xFF6B7280, false),
    WARM_WHITE("warm_white", "暖白", 0xFFFAF6EE, 0xFF2C261E, 0xFF7B7062, false),
    PARCHMENT("parchment", "羊皮纸", 0xFFF2E6CE, 0xFF3A2D1E, 0xFF7D6B55, false),
    EYE_GREEN("eye_green", "护眼绿", 0xFFE3F2E5, 0xFF1E3323, 0xFF56725C, false),
    LIGHT_GRAY("light_gray", "浅灰", 0xFFECEEF1, 0xFF23272F, 0xFF68707D, false),
    DARK_GRAY("dark_gray", "深灰", 0xFF1E2025, 0xFFC9CDD4, 0xFF868E99, true),
    AMOLED_BLACK("amoled_black", "纯黑", 0xFF000000, 0xFFB8BDC7, 0xFF737985, true),
    CUSTOM("custom", "自定义", 0xFFFAF6EE, 0xFF242424, 0xFF757575, false);

    companion object {
        fun fromId(id: String?): NovelReaderThemePreset =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: WARM_WHITE
    }
}

@Serializable
enum class NovelReaderFontFamily(val id: String, val labelZh: String) {
    SANS_SERIF("sans", "系统黑体（推荐）"),
    SERIF("serif", "衬线宋体"),
    MONOSPACE("mono", "等宽字体"),
    SYSTEM_CALLIGRAPHY("app_font", "跟随应用字体");

    companion object {
        fun fromId(id: String?): NovelReaderFontFamily =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SANS_SERIF
    }
}

@Serializable
enum class NovelShelfSortMode(val labelZh: String) {
    RECENT_READ("最近阅读"),
    RECENT_UPDATE("最近更新"),
    PROGRESS("阅读进度"),
    ADDED_AT("添加时间");
}

@Serializable
enum class NovelShelfViewMode(val labelZh: String) {
    GRID("网格"),
    LIST("列表");
}

@Serializable
data class NovelSearchRule(
    val urlTemplate: String = "",
    val listSelector: String = "",
    val titleRule: String = "",
    val authorRule: String = "",
    val bookUrlRule: String = "",
    val coverUrlRule: String = "",
    val introRule: String = "",
    val categoryRule: String = "",
    val latestChapterRule: String = "",
    val statusRule: String = "",
)

@Serializable
data class NovelExploreRule(
    val entries: Map<String, String> = emptyMap(),
    val listSelector: String = "",
    val titleRule: String = "",
    val authorRule: String = "",
    val bookUrlRule: String = "",
    val coverUrlRule: String = "",
    val introRule: String = "",
    val categoryRule: String = "",
    val latestChapterRule: String = "",
)

@Serializable
data class NovelBookInfoRule(
    val titleRule: String = "",
    val authorRule: String = "",
    val coverUrlRule: String = "",
    val introRule: String = "",
    val categoryRule: String = "",
    val statusRule: String = "",
    val latestChapterRule: String = "",
    val tocUrlRule: String = "",
)

@Serializable
data class NovelTocRule(
    val chapterListSelector: String = "",
    val chapterNameRule: String = "",
    val chapterUrlRule: String = "",
    val nextTocUrlRule: String = "",
)

@Serializable
data class NovelContentRule(
    val contentRule: String = "",
    val nextContentUrlRule: String = "",
    val replaceRegex: String = "",
)

/**
 * Extensible JSON Book Source definition inspired by declarative book source schemas.
 * Supports safe declarative CSS/Jsoup, Regex, and JSONPath rules ONLY (no untrusted JS/Shell).
 */
@Serializable
data class NovelBookSource(
    val id: String,
    val name: String,
    val baseUrl: String,
    val group: String = "默认分组",
    val type: NovelSourceType = NovelSourceType.DECLARATIVE_RULE,
    val enabled: Boolean = true,
    val supportsSearch: Boolean = true,
    val supportsExplore: Boolean = true,
    val supportsContent: Boolean = true,
    val allowOfflineCache: Boolean = true,
    val charset: String = "UTF-8",
    val requestIntervalMs: Long = 350L,
    val timeoutMs: Long = 10_000L,
    val allowedDomains: List<String> = emptyList(),
    val headers: Map<String, String> = emptyMap(),
    val searchRule: NovelSearchRule? = null,
    val exploreRule: NovelExploreRule? = null,
    val bookInfoRule: NovelBookInfoRule? = null,
    val tocRule: NovelTocRule? = null,
    val contentRule: NovelContentRule? = null,
    val ruleVersion: Int = 1,
    val isBuiltIn: Boolean = false,
    val externalOnlyReason: String = "",
    val licenseNote: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class NovelSourceBinding(
    val sourceId: String,
    val sourceName: String,
    val originBookId: String,
    val bookUrl: String,
    val latestChapter: String = "",
    val chapterCount: Int = 0,
    val supportsContent: Boolean = true,
    val healthScore: Double = 80.0,
)

/**
 * Unified Novel metadata model used across Home, Search, Detail, Category, Ranking, and Bookshelf.
 * Unknown metrics remain null (NEVER forged as fake ratings, views, or rankings).
 */
@Serializable
data class NovelBook(
    val unifiedId: String,
    val sourceId: String,
    val sourceName: String,
    val originBookId: String,
    val bookUrl: String,
    val title: String,
    val author: String,
    val coverUrl: String = "",
    val intro: String = "",
    val category: NovelCategory = NovelCategory.OTHER,
    val rawCategory: String = "",
    val status: NovelStatus = NovelStatus.UNKNOWN,
    val latestChapter: String = "",
    val chapterCount: Int? = null,
    val wordCount: Long? = null,
    val popularityCount: Long? = null,
    val popularityLabel: String = "",
    val rating: Float? = null,
    val updatedAtMs: Long = 0L,
    val isLocal: Boolean = false,
    val localFilePath: String = "",
    val localFormat: String = "",
    val externalOnly: Boolean = false,
    val licenseNote: String = "",
    val alternateSources: List<NovelSourceBinding> = emptyList(),
) {
    val totalSourceCount: Int
        get() = (alternateSources.map { it.sourceId } + sourceId).distinct().size
}

@Serializable
data class NovelChapter(
    val bookId: String,
    val sourceId: String,
    val index: Int,
    val title: String,
    val url: String,
    val isVolumeHeader: Boolean = false,
    val wordCount: Int = 0,
    val updatedAtMs: Long = 0L,
)

@Serializable
data class NovelChapterContent(
    val bookId: String,
    val sourceId: String,
    val chapterIndex: Int,
    val chapterTitle: String,
    val text: String,
    val sourceUrl: String = "",
    val fetchedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class NovelShelfBook(
    val unifiedId: String,
    val book: NovelBook,
    val groupName: String = "默认书架",
    val isPinned: Boolean = false,
    val currentChapterIndex: Int = 0,
    val currentChapterTitle: String = "",
    val charOffset: Int = 0,
    val totalChapters: Int = 0,
    val progressPercent: Float = 0f,
    val totalReadingSeconds: Long = 0L,
    val activeSourceId: String = book.sourceId,
    val lockedSourceId: String = "",
    val latestChapterTitle: String = book.latestChapter,
    val hasUnreadUpdate: Boolean = false,
    val companionPlaylistId: String = "",
    val companionPlaylistName: String = "",
    val addedAtMs: Long = System.currentTimeMillis(),
    val lastReadAtMs: Long = 0L,
    val lastUpdatedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class NovelBookmark(
    val id: Long = 0L,
    val bookId: String,
    val chapterIndex: Int,
    val chapterTitle: String,
    val charOffset: Int,
    val excerpt: String,
    val note: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class NovelHistoryEntry(
    val unifiedId: String,
    val book: NovelBook,
    val lastChapterIndex: Int = 0,
    val lastChapterTitle: String = "",
    val charOffset: Int = 0,
    val progressPercent: Float = 0f,
    val totalReadingSeconds: Long = 0L,
    val lastReadAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class NovelSourceHealth(
    val sourceId: String,
    val contentAttempts: Int = 0,
    val contentSuccesses: Int = 0,
    val avgChapterCompleteness: Double = 1.0,
    val avgTextQuality: Double = 1.0,
    val avgTimeliness: Double = 0.85,
    val avgLatencyMs: Long = 800L,
    val consecutiveFailures: Int = 0,
    val cooldownUntilMs: Long = 0L,
    val lastCheckedAtMs: Long = 0L,
    val lastError: String = "",
) {
    /**
     * Weighted 5-factor source health score (0..100):
     * - 30% Content load success rate
     * - 25% Chapter completeness
     * - 20% Text quality
     * - 15% Update timeliness
     * - 10% Network speed
     */
    fun computeScore(nowMs: Long = System.currentTimeMillis()): Double {
        if (cooldownUntilMs > nowMs) return 5.0
        val successRate = if (contentAttempts <= 0) 0.85 else (contentSuccesses.toDouble() / contentAttempts.toDouble()).coerceIn(0.0, 1.0)
        val speedScore = when {
            avgLatencyMs <= 600L -> 1.0
            avgLatencyMs <= 1500L -> 0.85
            avgLatencyMs <= 3000L -> 0.65
            avgLatencyMs <= 6000L -> 0.40
            else -> 0.15
        }
        val raw = (successRate * 30.0) +
            (avgChapterCompleteness.coerceIn(0.0, 1.0) * 25.0) +
            (avgTextQuality.coerceIn(0.0, 1.0) * 20.0) +
            (avgTimeliness.coerceIn(0.0, 1.0) * 15.0) +
            (speedScore * 10.0)
        return raw.coerceIn(0.0, 100.0)
    }
}

@Serializable
data class NovelReaderConfig(
    val fontFamily: NovelReaderFontFamily = NovelReaderFontFamily.SANS_SERIF,
    val fontSizeSp: Float = 19f,
    val fontWeightLevel: Int = 400, // 300, 400, 500, 600
    val letterSpacingEm: Float = 0.04f,
    val lineHeightMultiplier: Float = 1.68f,
    val paragraphSpacingDp: Float = 12f,
    val firstLineIndentChars: Int = 2,
    val paddingTopDp: Float = 44f,
    val paddingBottomDp: Float = 36f,
    val paddingHorizontalDp: Float = 22f,
    val brightnessOverride: Float = -1f, // -1 = follow system
    val keepScreenOnMinutes: Int = 10,
    val pageTurnMode: NovelPageTurnMode = NovelPageTurnMode.SLIDE,
    val volumeKeyFlip: Boolean = true,
    val autoScrollSpeedPxPerSec: Float = 48f,
    val autoFlipIntervalSec: Int = 12,
    val themePreset: NovelReaderThemePreset = NovelReaderThemePreset.WARM_WHITE,
    val customBgHex: Long = 0xFFFAF6EE,
    val customTextHex: Long = 0xFF242424,
    val ttsSpeechRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val ttsVoiceName: String = "",
    val autoCheckUpdates: Boolean = true,
    val updateIntervalHours: Int = 6,
    val wifiOnlyUpdates: Boolean = true,
    val notifyNewChapters: Boolean = true,
    val allowBackgroundPreload: Boolean = true,
    val maxCacheMb: Int = 120,
    val aiConsentGranted: Boolean = false,
) {
    val effectiveBgHex: Long
        get() = if (themePreset == NovelReaderThemePreset.CUSTOM) customBgHex else themePreset.bgHex

    val effectiveTextHex: Long
        get() = if (themePreset == NovelReaderThemePreset.CUSTOM) customTextHex else themePreset.textHex

    val effectiveSecondaryTextHex: Long
        get() = if (themePreset == NovelReaderThemePreset.CUSTOM) {
            (customTextHex and 0x00FFFFFFL) or 0x99000000L
        } else {
            themePreset.secondaryTextHex
        }

    val isDarkTheme: Boolean
        get() = if (themePreset == NovelReaderThemePreset.CUSTOM) {
            val r = (customBgHex shr 16) and 0xFF
            val g = (customBgHex shr 8) and 0xFF
            val b = customBgHex and 0xFF
            (0.299 * r + 0.587 * g + 0.114 * b) < 128.0
        } else {
            themePreset.isDark
        }
}

data class NovelSourceImportResult(
    val imported: List<NovelBookSource>,
    val skippedWarnings: List<String>,
)

data class NovelSourceCheckResult(
    val sourceId: String,
    val ok: Boolean,
    val latencyMs: Long,
    val message: String,
    val sampleBookCount: Int = 0,
)

data class NovelChapterSwitchMatch(
    val targetChapterIndex: Int,
    val targetChapterTitle: String,
    val confidence: Float,
    val needsUserConfirmation: Boolean,
)

data class NovelAiRecapResult(
    val throughChapterIndex: Int,
    val throughChapterTitle: String,
    val summary: String,
    val keyPlotPoints: List<String>,
)

data class NovelAiCharacterEntry(
    val name: String,
    val role: String,
    val relationships: String,
    val factionOrLocation: String,
)

data class NovelAiCharacterGraph(
    val throughChapterIndex: Int,
    val characters: List<NovelAiCharacterEntry>,
    val keyEvents: List<String>,
)
