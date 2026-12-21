package com.bilipure.music.core.ebook

import android.content.Context
import android.net.Uri
import com.bilipure.music.core.ai.DeepSeekClient
import com.bilipure.music.core.novel.NovelHttpClient
import com.bilipure.music.core.novel.NovelRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.ConcurrentHashMap

enum class EbookAiAction(val labelZh: String) {
    EXPLAIN_SELECTION("选中解释"),
    TRANSLATE_SELECTION("段落翻译"),
    SUMMARIZE_CHAPTER("本章总结"),
    GENERATE_NOTES("读书笔记"),
    EXPLAIN_TERM("专业术语"),
    EXTRACT_KNOWLEDGE("知识点整理"),
    QA_READ_CONTENT("已读问答");
}

/**
 * User-triggered AI Ebook Reading Assistant powered by MikuMiku's existing [DeepSeekClient]:
 * - NEVER uploads whole books in background; ONLY sends the specific user-selected snippet or read chapter excerpt.
 * - Requires explicit user consent (`novelReaderConfig.aiConsentGranted`) before sending any reading text.
 */
class EbookAiAssistant(
    private val deepSeekClient: DeepSeekClient,
) {
    fun isConfigured(): Boolean = deepSeekClient.isConfigured()

    suspend fun runAction(
        action: EbookAiAction,
        bookTitle: String,
        chapterTitle: String,
        excerptText: String,
        userQuestion: String = "",
    ): Result<String> = runCatching {
        check(deepSeekClient.isConfigured()) { "尚未配置 AI API Key，请先在「我的 → 设置」中配置" }
        val cleanText = excerptText.trim().take(3_600)
        check(cleanText.isNotBlank()) { "当前没有可供分析的正文片段" }

        val (sys, userPrompt) = when (action) {
            EbookAiAction.EXPLAIN_SELECTION ->
                "你是严谨的电子书伴读专家，请用清晰通俗的中文解释用户选中的段落含义、背景与逻辑，不编造未出现的内容。" to
                    "书籍：《$bookTitle》（$chapterTitle）\n选中段落：\n$cleanText"
            EbookAiAction.TRANSLATE_SELECTION ->
                "你是专业文学与科技译者，请将以下文本自然、准确地翻译为简体中文（若原文为中文则译为地道英文），只输出译文与必要术语注释。" to
                    cleanText
            EbookAiAction.SUMMARIZE_CHAPTER ->
                "你是严谨的阅读总结助手，请仅根据提供的一章正文提炼核心论点与结构摘要（250字以内），绝不剧透未读章节。" to
                    "书籍：《$bookTitle》 当前章节：$chapterTitle\n正文：\n$cleanText"
            EbookAiAction.GENERATE_NOTES ->
                "请将以下电子书正文整理为结构化读书笔记，包含：核心观点、关键论据、可复用的思考启发。" to
                    "书籍：《$bookTitle》 章节：$chapterTitle\n正文：\n$cleanText"
            EbookAiAction.EXPLAIN_TERM ->
                "请识别并简明解释下面文本中的专业术语、历史典故或核心概念，使用条列式输出。" to
                    "书籍：《$bookTitle》\n文本：\n$cleanText"
            EbookAiAction.EXTRACT_KNOWLEDGE ->
                "请从以下已读内容中提炼出清晰的知识点清单（适合复习与记忆），只基于给定文本。" to
                    "书籍：《$bookTitle》\n已读正文：\n$cleanText"
            EbookAiAction.QA_READ_CONTENT ->
                "请仅依据下面已读内容回答读者提问，严禁剧透未读部分；若文本中未提及请如实说明。" to
                    "书籍：《$bookTitle》\n读者提问：${userQuestion.ifBlank { "这段内容的核心是什么？" }}\n已读正文：\n$cleanText"
        }

        deepSeekClient.chatRaw(
            systemPrompt = sys,
            userPrompt = userPrompt,
            expectJson = false,
            maxTokens = 900,
        ).trim()
    }
}

data class EbookLibraryFeed(
    val popularBooks: List<EbookItem> = emptyList(),
    val literatureBooks: List<EbookItem> = emptyList(),
    val csBooks: List<EbookItem> = emptyList(),
    val historyBooks: List<EbookItem> = emptyList(),
    val philosophyBooks: List<EbookItem> = emptyList(),
    val scienceBooks: List<EbookItem> = emptyList(),
    val warningMessage: String? = null,
)

/**
 * Unified Ebook Library Repository coordinating OPDS 1.2/2.0, Public Domain Ebooks,
 * Local EPUB/PDF/TXT Import, Authorized Downloads, Highlights, Full-Text Search, and AI Reading Assistant.
 * Shares MikuMiku's unified Bookshelf & Reading History with [NovelRepository].
 */
class EbookRepository(
    val database: EbookLibraryDatabase,
    val http: NovelHttpClient,
    val sourceManager: EbookSourceManager,
    val novelRepository: NovelRepository,
    val aiAssistant: EbookAiAssistant,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val healthManager = EbookSourceHealthManager(
        persist = { h -> scope.launch { runCatching { database.upsertHealth(h) } } },
        initial = runCatching { database.loadAllHealth() }.getOrDefault(emptyMap()),
    )
    val opdsProvider = OpdsCatalogProvider(http, healthManager)
    val importManager = EbookImportManager(database, novelRepository)
    val downloadManager = EbookDownloadManager(http, database, importManager)

    private val _downloads = MutableStateFlow<List<EbookDownloadRecord>>(emptyList())
    val downloads: StateFlow<List<EbookDownloadRecord>> = _downloads.asStateFlow()

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    val sources: StateFlow<List<EbookSource>> get() = sourceManager.sources

    private val feedCache = ConcurrentHashMap<String, List<EbookItem>>()

    @Volatile
    private var initialized = false

    fun ensureInitialized() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            sourceManager.ensureLoaded()
            _downloads.value = database.loadDownloads()
            _searchHistory.value = database.loadSearchHistory()
            initialized = true
        }
    }

    suspend fun loadLibraryFeed(forceRefresh: Boolean = false): EbookLibraryFeed = withContext(Dispatchers.IO) {
        ensureInitialized()
        val enabledCatalogSources = sourceManager.sources.value.filter { it.enabled && !it.requiresExternalBrowser }
        val opdsSrc = enabledCatalogSources.firstOrNull { it.type == EbookSourceType.OPDS_1_2 || it.type == EbookSourceType.OPDS_2_0 }
        val apiSrc = enabledCatalogSources.firstOrNull { it.type == EbookSourceType.PUBLIC_DOMAIN_API }

        var popular = feedCache["pop"].orEmpty()
        var lit = feedCache["lit"].orEmpty()
        var cs = feedCache["cs"].orEmpty()
        var hist = feedCache["hist"].orEmpty()
        var phil = feedCache["phil"].orEmpty()
        var sci = feedCache["sci"].orEmpty()
        var warning: String? = null

        if (forceRefresh || popular.isEmpty()) {
            supervisorScope {
                val popJob = launch {
                    val primary = opdsSrc ?: apiSrc
                    if (primary != null) {
                        val fetched = withTimeoutOrNull(16_000L) {
                            runCatching { opdsProvider.fetchCatalog(primary, null, 1) }.getOrNull()
                        }.orEmpty()
                        if (fetched.isNotEmpty()) {
                            popular = fetched
                            feedCache["pop"] = fetched
                        }
                    }
                }
                val litJob = launch {
                    val s = apiSrc ?: opdsSrc ?: return@launch
                    val fetched = withTimeoutOrNull(16_000L) {
                        runCatching { opdsProvider.fetchCatalog(s, EbookCategory.LITERATURE, 1) }.getOrNull()
                    }.orEmpty()
                    if (fetched.isNotEmpty()) { lit = fetched; feedCache["lit"] = fetched }
                }
                val sciJob = launch {
                    val s = apiSrc ?: opdsSrc ?: return@launch
                    val fetched = withTimeoutOrNull(16_000L) {
                        runCatching { opdsProvider.fetchCatalog(s, EbookCategory.SCIENCE_TECH, 1) }.getOrNull()
                    }.orEmpty()
                    if (fetched.isNotEmpty()) { sci = fetched; feedCache["sci"] = fetched }
                }
                val histJob = launch {
                    val s = apiSrc ?: opdsSrc ?: return@launch
                    val fetched = withTimeoutOrNull(16_000L) {
                        runCatching { opdsProvider.fetchCatalog(s, EbookCategory.HUMANITIES_HISTORY, 1) }.getOrNull()
                    }.orEmpty()
                    if (fetched.isNotEmpty()) { hist = fetched; feedCache["hist"] = fetched }
                }
                val philJob = launch {
                    val s = apiSrc ?: opdsSrc ?: return@launch
                    val fetched = withTimeoutOrNull(16_000L) {
                        runCatching { opdsProvider.fetchCatalog(s, EbookCategory.PSYCHOLOGY_PHILOSOPHY, 1) }.getOrNull()
                    }.orEmpty()
                    if (fetched.isNotEmpty()) { phil = fetched; feedCache["phil"] = fetched }
                }
                val csJob = launch {
                    val s = apiSrc ?: opdsSrc ?: return@launch
                    val fetched = withTimeoutOrNull(16_000L) {
                        runCatching { opdsProvider.fetchCatalog(s, EbookCategory.COMPUTER_SCIENCE, 1) }.getOrNull()
                    }.orEmpty()
                    if (fetched.isNotEmpty()) { cs = fetched; feedCache["cs"] = fetched }
                }
                popJob.join(); litJob.join(); sciJob.join(); histJob.join(); philJob.join(); csJob.join()
            }
            if (popular.isEmpty() && lit.isEmpty()) {
                warning = "在线电子书库暂时连接缓慢，本地导入与已下载电子书可正常离线阅读"
            }
        }

        EbookLibraryFeed(
            popularBooks = popular.take(12),
            literatureBooks = lit.take(10),
            csBooks = cs.take(10),
            historyBooks = hist.take(10),
            philosophyBooks = phil.take(10),
            scienceBooks = sci.take(10),
            warningMessage = warning,
        )
    }

    suspend fun searchEbooks(
        query: String,
        formatFilter: EbookFormat? = null,
        languageFilter: String? = null,
    ): List<EbookItem> = withContext(Dispatchers.IO) {
        ensureInitialized()
        val clean = query.trim()
        if (clean.isBlank()) return@withContext emptyList()
        database.recordSearch(clean)
        _searchHistory.value = database.loadSearchHistory()

        val active = sourceManager.sources.value.filter { it.enabled && it.supportsSearch && !it.requiresExternalBrowser }
        val gathered = ArrayList<EbookItem>()
        val lock = Any()
        supervisorScope {
            active.take(4).map { src ->
                launch {
                    val items = withTimeoutOrNull(16_000L) {
                        runCatching { opdsProvider.search(src, clean, 1) }.getOrNull()
                    }.orEmpty()
                    if (items.isNotEmpty()) {
                        synchronized(lock) { gathered += items }
                    }
                }
            }.forEach { it.join() }
        }

        // Preserve distinct versions/formats of the same book rather than discarding them!
        val merged = LinkedHashMap<String, EbookItem>()
        for (item in gathered) {
            val key = "${item.title.lowercase().trim()}::${item.author.lowercase().trim()}"
            val prev = merged[key]
            if (prev == null) {
                merged[key] = item
            } else {
                val combinedVersions = (prev.versions + item.versions).distinctBy { "${it.format}:${it.downloadUrl}" }
                merged[key] = prev.copy(
                    coverUrl = prev.coverUrl.ifBlank { item.coverUrl },
                    description = prev.description.ifBlank { item.description },
                    isbn = prev.isbn.ifBlank { item.isbn },
                    versions = combinedVersions,
                )
            }
        }
        merged.values.filter { item ->
            val fmtOk = formatFilter == null || item.format == formatFilter || item.versions.any { it.format == formatFilter }
            val langOk = languageFilter.isNullOrBlank() || item.language.contains(languageFilter, ignoreCase = true)
            fmtOk && langOk
        }.sortedByDescending { it.downloadCount ?: 0L }
    }

    suspend fun importLocalUris(context: Context, uris: List<Uri>): EbookImportSummary =
        importManager.importUris(context, uris)

    suspend fun scanLocalFolder(context: Context, treeUri: Uri): EbookImportSummary =
        importManager.scanFolderTree(context, treeUri)

    suspend fun downloadAndImport(context: Context, item: EbookItem, version: EbookVersion? = null): Result<EbookDownloadRecord> {
        val src = sourceManager.getById(item.sourceId)
        val domains = (src?.allowedDomains.orEmpty() + listOf("www.gutenberg.org", "gutenberg.org")).distinct()
        val res = downloadManager.downloadAndImport(context, item, version, domains)
        if (res.isSuccess) {
            _downloads.value = database.loadDownloads()
        }
        return res
    }

    /**
     * Separates removing from shelf vs deleting the underlying local downloaded/copied file!
     */
    suspend fun deleteDownloadRecord(record: EbookDownloadRecord, deleteLocalFile: Boolean) = withContext(Dispatchers.IO) {
        database.deleteDownload(record.id)
        if (deleteLocalFile) {
            runCatching { File(record.localFilePath).delete() }
            database.unregisterImportedFile(record.ebookId)
        }
        _downloads.value = database.loadDownloads()
    }

    suspend fun loadHighlights(bookId: String): List<EbookHighlight> = withContext(Dispatchers.IO) {
        database.loadHighlights(bookId)
    }

    suspend fun addHighlight(hl: EbookHighlight): Long = withContext(Dispatchers.IO) {
        database.addHighlight(hl)
    }

    suspend fun deleteHighlight(id: Long) = withContext(Dispatchers.IO) {
        database.deleteHighlight(id)
    }

    /**
     * Full-text keyword search across all cached/local chapters of a book.
     */
    suspend fun searchFullTextInBook(
        bookId: String,
        sourceId: String,
        chapters: List<com.bilipure.music.core.novel.NovelChapter>,
        keyword: String,
        maxHits: Int = 50,
    ): List<EbookFullTextHit> = withContext(Dispatchers.IO) {
        val q = keyword.trim()
        if (q.isBlank()) return@withContext emptyList()
        val hits = ArrayList<EbookFullTextHit>()
        for (ch in chapters) {
            if (hits.size >= maxHits) break
            val content = novelRepository.database.getCachedChapterContent(bookId, sourceId, ch.index) ?: continue
            var idx = content.text.indexOf(q, startIndex = 0, ignoreCase = true)
            while (idx >= 0 && hits.size < maxHits) {
                val start = (idx - 22).coerceAtLeast(0)
                val end = (idx + q.length + 38).coerceAtMost(content.text.length)
                val snippet = content.text.substring(start, end).replace('\n', ' ').trim()
                hits += EbookFullTextHit(ch.index, ch.title, idx, snippet)
                idx = content.text.indexOf(q, startIndex = idx + q.length, ignoreCase = true)
            }
        }
        hits
    }

    fun clearSearchHistory() {
        scope.launch {
            database.clearSearchHistory()
            _searchHistory.value = emptyList()
        }
    }
}
