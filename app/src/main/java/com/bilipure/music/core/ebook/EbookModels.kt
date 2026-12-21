package com.bilipure.music.core.ebook

import com.bilipure.music.core.novel.NovelBook
import com.bilipure.music.core.novel.NovelCategory
import com.bilipure.music.core.novel.NovelStatus
import kotlinx.serialization.Serializable

@Serializable
enum class EbookFormat(val ext: String, val label: String, val isNativelyReadable: Boolean) {
    EPUB("epub", "EPUB", true),
    PDF("pdf", "PDF", true),
    TXT("txt", "TXT", true),
    MOBI("mobi", "MOBI", false),
    AZW3("azw3", "AZW3", false),
    CBZ("cbz", "CBZ", false),
    UNKNOWN("", "未知", false);

    companion object {
        fun fromFileNameOrMime(name: String, mime: String = ""): EbookFormat {
            val n = name.lowercase()
            val m = mime.lowercase()
            return when {
                n.endsWith(".epub") || m.contains("epub") -> EPUB
                n.endsWith(".pdf") || m.contains("pdf") -> PDF
                n.endsWith(".txt") || m.startsWith("text/plain") -> TXT
                n.endsWith(".mobi") || m.contains("mobipocket") -> MOBI
                n.endsWith(".azw3") || n.endsWith(".azw") -> AZW3
                n.endsWith(".cbz") || m.contains("comicbook") -> CBZ
                else -> UNKNOWN
            }
        }
    }
}

@Serializable
enum class EbookSourceType(val labelZh: String) {
    OFFICIAL_WEBSITE("官方网站入口"),
    OPDS_1_2("OPDS 1.2 在线书库"),
    OPDS_2_0("OPDS 2.0 在线书库"),
    CALIBRE_WEB("Calibre-Web 书库"),
    KAVITA("Kavita 书库"),
    PUBLIC_DOMAIN_API("公版开放书库"),
    TRUSTED_HTTPS("可信 HTTPS 书库"),
    LOCAL_FILE("本地电子书");
}

@Serializable
enum class EbookCategory(val id: String, val labelZh: String, val opdsQueryTopic: String) {
    LITERATURE("literature", "文学经典", "literature"),
    COMPUTER_SCIENCE("computer", "计算机与编程", "computer"),
    HUMANITIES_HISTORY("history", "人文历史", "history"),
    PSYCHOLOGY_PHILOSOPHY("philosophy", "心理与哲学", "philosophy"),
    SCIENCE_TECH("science", "科学与技术", "science"),
    LIGHT_NOVEL("light_novel", "轻小说", "fiction"),
    ART_DESIGN("art", "艺术设计", "art"),
    LANGUAGE_LEARNING("language", "外语学习", "language"),
    TEXTBOOK_PRO("textbook", "教材与专业书籍", "education"),
    OTHER("other", "更多分类", "");

    fun toNovelCategory(): NovelCategory = when (this) {
        LITERATURE -> NovelCategory.OTHER
        COMPUTER_SCIENCE, SCIENCE_TECH -> NovelCategory.SCIFI
        HUMANITIES_HISTORY -> NovelCategory.HISTORY
        LIGHT_NOVEL -> NovelCategory.LIGHT_NOVEL
        else -> NovelCategory.OTHER
    }

    companion object {
        fun fromRaw(raw: String?): EbookCategory {
            val s = raw.orEmpty().lowercase()
            return when {
                s.contains("computer") || s.contains("programming") || s.contains("software") || s.contains("python") || s.contains("算法") || s.contains("计算机") || s.contains("编程") -> COMPUTER_SCIENCE
                s.contains("history") || s.contains("biography") || s.contains("历史") || s.contains("人文") || s.contains("传记") -> HUMANITIES_HISTORY
                s.contains("philosophy") || s.contains("psychology") || s.contains("ethics") || s.contains("哲学") || s.contains("心理") -> PSYCHOLOGY_PHILOSOPHY
                s.contains("science") || s.contains("physics") || s.contains("biology") || s.contains("math") || s.contains("科学") || s.contains("科普") -> SCIENCE_TECH
                s.contains("art") || s.contains("design") || s.contains("music") || s.contains("艺术") || s.contains("设计") -> ART_DESIGN
                s.contains("language") || s.contains("grammar") || s.contains("dictionary") || s.contains("外语") || s.contains("英语") -> LANGUAGE_LEARNING
                s.contains("textbook") || s.contains("education") || s.contains("engineering") || s.contains("教材") -> TEXTBOOK_PRO
                s.contains("light novel") || s.contains("轻小说") -> LIGHT_NOVEL
                s.contains("literature") || s.contains("fiction") || s.contains("novel") || s.contains("classic") || s.contains("文学") || s.contains("名著") -> LITERATURE
                else -> OTHER
            }
        }
    }
}

@Serializable
data class EbookSource(
    val id: String,
    val name: String,
    val baseUrl: String,
    val backupUrls: List<String> = emptyList(),
    val searchUrlTemplate: String = "",
    val type: EbookSourceType = EbookSourceType.OPDS_1_2,
    val enabled: Boolean = true,
    val priority: Int = 50,
    val supportsSearch: Boolean = true,
    val supportsDirectDownload: Boolean = true,
    val requiresExternalBrowser: Boolean = false,
    val isBuiltIn: Boolean = false,
    val licenseNote: String = "",
    val diagnosticNote: String = "",
    val allowedDomains: List<String> = emptyList(),
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class EbookVersion(
    val format: EbookFormat,
    val downloadUrl: String,
    val fileSizeBytes: Long? = null,
    val language: String = "",
    val translator: String = "",
    val publisher: String = "",
    val year: String = "",
    val sourceId: String = "",
    val sourceName: String = "",
)

@Serializable
data class EbookItem(
    val id: String,
    val sourceId: String,
    val sourceName: String,
    val title: String,
    val author: String = "",
    val translator: String = "",
    val publisher: String = "",
    val publishedDate: String = "",
    val isbn: String = "",
    val language: String = "",
    val description: String = "",
    val coverUrl: String = "",
    val category: EbookCategory = EbookCategory.OTHER,
    val format: EbookFormat = EbookFormat.EPUB,
    val fileSizeBytes: Long? = null,
    val sourcePageUrl: String = "",
    val downloadUrl: String = "",
    val downloadCount: Long? = null,
    val isLocal: Boolean = false,
    val localFilePath: String = "",
    val fileSha256: String = "",
    val licenseNote: String = "",
    val versions: List<EbookVersion> = emptyList(),
) {
    /**
     * Converts an imported/local EbookItem into a unified [NovelBook] so both Network Novels and Ebooks
     * seamlessly share MikuMiku's single Bookshelf, Reading History, Bookmarks, and AI Assistant.
     */
    fun toUnifiedShelfBook(): NovelBook = NovelBook(
        unifiedId = id,
        sourceId = sourceId,
        sourceName = sourceName,
        originBookId = localFilePath.ifBlank { id },
        bookUrl = localFilePath.ifBlank { sourcePageUrl.ifBlank { downloadUrl } },
        title = title,
        author = author.ifBlank { "未知作者" },
        coverUrl = coverUrl,
        intro = description,
        category = category.toNovelCategory(),
        rawCategory = category.labelZh,
        status = NovelStatus.COMPLETED,
        popularityCount = downloadCount,
        popularityLabel = if (downloadCount != null && downloadCount > 0) "下载 $downloadCount" else "",
        isLocal = isLocal,
        localFilePath = localFilePath,
        localFormat = format.label,
        externalOnly = !isLocal && downloadUrl.isBlank() && sourcePageUrl.isNotBlank(),
        licenseNote = licenseNote,
    )
}

@Serializable
data class EbookDownloadRecord(
    val id: String,
    val ebookId: String,
    val title: String,
    val author: String,
    val format: EbookFormat,
    val localFilePath: String,
    val fileSizeBytes: Long,
    val sha256: String = "",
    val sourceName: String = "",
    val downloadedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class EbookHighlight(
    val id: Long = 0L,
    val bookId: String,
    val chapterIndex: Int,
    val chapterTitle: String,
    val charStart: Int,
    val charEnd: Int,
    val selectedText: String,
    val colorHex: Long = 0x55FACC15L,
    val note: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class EbookSourceHealth(
    val sourceId: String,
    val lastOk: Boolean = true,
    val lastLatencyMs: Long = 0L,
    val activeUrl: String = "",
    val consecutiveFailures: Int = 0,
    val cooldownUntilMs: Long = 0L,
    val lastError: String = "",
    val checkedAtMs: Long = 0L,
)

@Serializable
enum class PdfViewMode(val labelZh: String) {
    CONTINUOUS_SCROLL("连续滚动"),
    SINGLE_PAGE("单页翻页"),
    DUAL_PAGE_LANDSCAPE("横屏双页");
}

data class EbookSourceTestResult(
    val sourceId: String,
    val ok: Boolean,
    val latencyMs: Long,
    val testedUrl: String,
    val message: String,
    val sampleCount: Int = 0,
)

data class EbookImportSummary(
    val importedBooks: List<EbookItem> = emptyList(),
    val duplicateCount: Int = 0,
    val unsupportedFiles: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
)

data class EbookFullTextHit(
    val chapterIndex: Int,
    val chapterTitle: String,
    val charOffset: Int,
    val snippet: String,
)
