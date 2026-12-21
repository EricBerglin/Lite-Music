package com.bilipure.music.core.novel

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

data class NovelDiscoveryBundle(
    val heroFeatured: List<NovelBook> = emptyList(),
    val guessYouLike: List<NovelBook> = emptyList(),
    val popularBooks: List<NovelBook> = emptyList(),
    val newOrRecentBooks: List<NovelBook> = emptyList(),
    val completedClassics: List<NovelBook> = emptyList(),
    val acgAndLightBooks: List<NovelBook> = emptyList(),
    val personalizedTitle: String = "",
    val personalizedBooks: List<NovelBook> = emptyList(),
    val loadedFromCache: Boolean = false,
    val warningMessage: String? = null,
)

/**
 * Unified Novel Reader Repository:
 * - Single coordination point for Bookshelf, Reading Progress, Chapter Cache, Multi-Source Search,
 *   Discovery/Categories/Rankings, Smart Source Switching, Local TXT/EPUB Import, and Background Updates.
 * - Uses independent `NovelDatabase` (`mikumi_novels.db`) & cookie-free `NovelHttpClient`.
 */
class NovelRepository(
    val database: NovelDatabase,
    val http: NovelHttpClient,
    val sourceManager: NovelSourceManager,
    val aiAssistant: NovelAiAssistant,
    val configProvider: () -> NovelReaderConfig = { NovelReaderConfig() },
) {
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val healthManager = NovelSourceHealthManager(
        persist = { h -> repoScope.launch { runCatching { database.upsertHealth(h) } } },
        initialSnapshots = runCatching { database.loadAllHealth() }.getOrDefault(emptyMap()),
    )
    val recommendationEngine = NovelRecommendationEngine()
    val paginator = NovelPaginator()

    private val wikisourceAdapter = WikisourceNovelAdapter(http)
    private val gutenbergZhAdapter = GutenbergNovelAdapter(http, languageFilter = "zh")
    private val gutenbergWorldAdapter = GutenbergNovelAdapter(http, languageFilter = null)
    private val declarativeAdapter = DeclarativeRuleNovelAdapter(http)

    val searchEngine = NovelSearchEngine(
        adapterResolver = { resolveAdapter(it) },
        healthManager = healthManager,
        maxConcurrency = 4,
    )

    private val _bookshelf = MutableStateFlow<List<NovelShelfBook>>(emptyList())
    val bookshelf: StateFlow<List<NovelShelfBook>> = _bookshelf.asStateFlow()

    private val _history = MutableStateFlow<List<NovelHistoryEntry>>(emptyList())
    val history: StateFlow<List<NovelHistoryEntry>> = _history.asStateFlow()

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    val sources: StateFlow<List<NovelBookSource>> get() = sourceManager.sources

    private val discoveryCache = ConcurrentHashMap<String, List<NovelBook>>()
    private val exposedDiscoveryIds = LinkedHashSet<String>()

    @Volatile
    private var initialized = false

    fun ensureInitialized() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            sourceManager.ensureLoaded()
            _bookshelf.value = database.loadBookshelf()
            _history.value = database.loadHistory()
            _searchHistory.value = database.loadSearchHistory()
            initialized = true
        }
    }

    fun resolveAdapter(source: NovelBookSource): NovelSourceAdapter? = when (source.type) {
        NovelSourceType.WIKISOURCE_API -> wikisourceAdapter
        NovelSourceType.GUTENDEX_API -> if (source.id == NovelSourceManager.SOURCE_GUTENBERG_ZH) gutenbergZhAdapter else gutenbergWorldAdapter
        NovelSourceType.DECLARATIVE_RULE -> declarativeAdapter
        NovelSourceType.LOCAL_FILE, NovelSourceType.EXTERNAL_REFERENCE -> null
    }

    // --- Discovery / Categories / Rankings ---

    suspend fun loadDiscovery(forceRefresh: Boolean = false): NovelDiscoveryBundle = withContext(Dispatchers.IO) {
        ensureInitialized()
        val enabledSources = sourceManager.sources.value.filter { it.enabled && it.supportsExplore }
        val pool = ArrayList<NovelBook>()
        var errorNote: String? = null

        val cacheKey = "home_explore_pool"
        val cachedPool = discoveryCache[cacheKey].orEmpty()
        if (!forceRefresh && cachedPool.isNotEmpty()) {
            pool += cachedPool
        } else {
            val fresh = ArrayList<NovelBook>()
            val lock = Any()
            supervisorScope {
                enabledSources.take(3).map { src ->
                    launch {
                        val adapter = resolveAdapter(src) ?: return@launch
                        val t0 = System.currentTimeMillis()
                        val items = withTimeoutOrNull(14_000L) {
                            runCatching { adapter.explore(src, null, 1) }.getOrNull()
                        }
                        if (!items.isNullOrEmpty()) {
                            healthManager.recordSuccess(src.id, System.currentTimeMillis() - t0)
                            synchronized(lock) { fresh += items }
                        } else {
                            healthManager.recordFailure(src.id, "精选发现加载超时或为空")
                        }
                    }
                }.forEach { it.join() }
            }
            if (fresh.isNotEmpty()) {
                val fused = NovelDeduplicator.fuseBooks(fresh) { healthManager.score(it) }
                discoveryCache[cacheKey] = fused
                pool += fused
            } else if (cachedPool.isNotEmpty()) {
                pool += cachedPool
                errorNote = "网络波动，已保留上次加载的书单"
            } else {
                errorNote = "当前无法连接网络书库，请检查网络或导入本地 TXT/EPUB 阅读"
            }
        }

        val disliked = database.loadFeedbackIds(NovelDatabase.FEEDBACK_DISLIKED)
        val profile = recommendationEngine.buildTasteProfile(
            shelf = _bookshelf.value,
            history = _history.value,
            searchHistory = _searchHistory.value,
            dislikedIds = disliked,
        )
        val recentExposed = synchronized(exposedDiscoveryIds) { exposedDiscoveryIds.toSet() }
        val personalized = recommendationEngine.recommendDiscovery(
            candidates = pool,
            profile = profile,
            recentlyExposedIds = recentExposed,
            limit = 12,
        )
        synchronized(exposedDiscoveryIds) {
            if (exposedDiscoveryIds.size > 120) exposedDiscoveryIds.clear()
            personalized.take(8).forEach { exposedDiscoveryIds += it.unifiedId }
        }

        val hero = (pool.filter { it.coverUrl.isNotBlank() } + pool).distinctBy { it.unifiedId }.take(5)
        val popular = pool.filter { (it.popularityCount ?: 0L) > 0L }
            .sortedByDescending { it.popularityCount ?: 0L }
            .ifEmpty { pool }
            .take(10)
        val completed = pool.filter { it.status == NovelStatus.COMPLETED }.take(10)
        val acgAndFantasy = pool.filter {
            it.category in setOf(NovelCategory.XUANHUAN, NovelCategory.WUXIA, NovelCategory.LIGHT_NOVEL, NovelCategory.ACG_FANFIC)
        }.take(10)
        val topCat = profile.topCategory
        val dynamicCatBooks = if (topCat != null) {
            pool.filter { it.category == topCat }.take(8)
        } else {
            emptyList()
        }

        NovelDiscoveryBundle(
            heroFeatured = hero,
            guessYouLike = personalized,
            popularBooks = popular,
            newOrRecentBooks = pool.reversed().distinctBy { it.unifiedId }.take(10),
            completedClassics = completed,
            acgAndLightBooks = acgAndFantasy,
            personalizedTitle = topCat?.let { "为你推荐 · ${it.labelZh}" }.orEmpty(),
            personalizedBooks = dynamicCatBooks,
            loadedFromCache = !forceRefresh && cachedPool.isNotEmpty(),
            warningMessage = errorNote,
        )
    }

    suspend fun loadCategoryBooks(category: NovelCategory, page: Int = 1): List<NovelBook> = withContext(Dispatchers.IO) {
        ensureInitialized()
        val key = "cat:${category.id}:$page"
        discoveryCache[key]?.let { if (it.isNotEmpty()) return@withContext it }

        val enabledSources = sourceManager.sources.value.filter { it.enabled && it.supportsExplore }
        val gathered = ArrayList<NovelBook>()
        val lock = Any()
        supervisorScope {
            enabledSources.take(3).map { src ->
                launch {
                    val adapter = resolveAdapter(src) ?: return@launch
                    val items = withTimeoutOrNull(14_000L) {
                        runCatching { adapter.explore(src, category, page) }.getOrNull()
                    }.orEmpty()
                    if (items.isNotEmpty()) {
                        synchronized(lock) { gathered += items }
                    }
                }
            }.forEach { it.join() }
        }
        val fused = NovelDeduplicator.fuseBooks(gathered) { healthManager.score(it) }
        val filtered = fused.filter { it.category == category }.ifEmpty { fused }
        if (filtered.isNotEmpty()) discoveryCache[key] = filtered
        filtered
    }

    /**
     * Real popularity ranking using genuine download counts from Project Gutenberg + Wikisource classics.
     * NEVER fabricates fake ranking numbers!
     */
    suspend fun loadRankingBooks(rankingKind: String, page: Int = 1): Pair<String, List<NovelBook>> = withContext(Dispatchers.IO) {
        ensureInitialized()
        val key = "rank:$rankingKind:$page"
        discoveryCache[key]?.let { if (it.isNotEmpty()) return@withContext rankingTitle(rankingKind) to it }

        val srcList = sourceManager.sources.value.filter { it.enabled && it.supportsExplore }
        val targetSource = when (rankingKind) {
            "zh_popular" -> srcList.firstOrNull { it.id == NovelSourceManager.SOURCE_GUTENBERG_ZH } ?: srcList.firstOrNull()
            "world_popular" -> srcList.firstOrNull { it.id == NovelSourceManager.SOURCE_GUTENBERG_WORLD } ?: srcList.firstOrNull()
            else -> srcList.firstOrNull { it.id == NovelSourceManager.SOURCE_WIKISOURCE_ZH } ?: srcList.firstOrNull()
        }
        val adapter = targetSource?.let { resolveAdapter(it) }
        val items = if (targetSource != null && adapter != null) {
            withTimeoutOrNull(16_000L) {
                runCatching { adapter.explore(targetSource, null, page) }.getOrNull()
            }.orEmpty()
        } else {
            emptyList()
        }
        val sorted = if (items.any { (it.popularityCount ?: 0L) > 0L }) {
            items.sortedByDescending { it.popularityCount ?: 0L }
        } else {
            items
        }
        if (sorted.isNotEmpty()) discoveryCache[key] = sorted
        rankingTitle(rankingKind) to sorted
    }

    private fun rankingTitle(kind: String): String = when (kind) {
        "zh_popular" -> "中文公版热门榜（按真实下载量）"
        "world_popular" -> "世界公版热门榜（按真实下载量）"
        else -> "维基文库综合推荐"
    }

    // --- Streaming Multi-Source Search ---

    fun searchStreaming(
        query: String,
        sourceIdFilter: String? = null,
        categoryFilter: NovelCategory? = null,
        statusFilter: NovelStatus? = null,
        page: Int = 1,
    ): Flow<NovelSearchBatchUpdate> {
        ensureInitialized()
        if (query.isNotBlank()) {
            repoScope.launch {
                database.recordSearchQuery(query)
                _searchHistory.value = database.loadSearchHistory()
            }
        }
        val targets = sourceManager.getEnabledSearchSources().filter { sourceIdFilter == null || it.id == sourceIdFilter }
        return searchEngine.searchStreaming(
            query = query,
            sources = targets,
            categoryFilter = categoryFilter,
            statusFilter = statusFilter,
            page = page,
        )
    }

    fun removeSearchHistory(query: String) {
        repoScope.launch {
            database.removeSearchQuery(query)
            _searchHistory.value = database.loadSearchHistory()
        }
    }

    fun clearSearchHistory() {
        repoScope.launch {
            database.clearSearchHistory()
            _searchHistory.value = emptyList()
        }
    }

    // --- Book Detail, Chapters & Content with Cache + Auto Source Failover ---

    suspend fun getBookDetail(book: NovelBook): NovelBook = withContext(Dispatchers.IO) {
        ensureInitialized()
        if (book.isLocal || book.externalOnly) return@withContext book
        val src = sourceManager.getSourceById(book.sourceId) ?: return@withContext book
        val adapter = resolveAdapter(src) ?: return@withContext book
        runCatching { adapter.fetchDetail(src, book) }.getOrDefault(book)
    }

    suspend fun getChapters(
        book: NovelBook,
        sourceId: String = book.sourceId,
        forceRefresh: Boolean = false,
    ): List<NovelChapter> = withContext(Dispatchers.IO) {
        ensureInitialized()
        val cached = database.loadChapters(book.unifiedId, sourceId)
        if (!forceRefresh && cached.isNotEmpty()) return@withContext cached
        if (book.isLocal) return@withContext cached

        val src = sourceManager.getSourceById(sourceId) ?: return@withContext cached
        val adapter = resolveAdapter(src) ?: return@withContext cached
        val binding = book.alternateSources.firstOrNull { it.sourceId == sourceId }
        val effectiveBook = if (binding != null) {
            book.copy(sourceId = binding.sourceId, sourceName = binding.sourceName, originBookId = binding.originBookId, bookUrl = binding.bookUrl)
        } else {
            book
        }
        val t0 = System.currentTimeMillis()
        val fresh = runCatching { adapter.fetchChapters(src, effectiveBook) }.getOrElse { err ->
            healthManager.recordFailure(sourceId, err.message ?: "目录加载失败")
            return@withContext cached
        }
        if (fresh.isNotEmpty()) {
            healthManager.recordSuccess(sourceId, System.currentTimeMillis() - t0)
            database.saveChapters(book.unifiedId, sourceId, fresh)
            return@withContext fresh
        }
        cached
    }

    /**
     * Loads a chapter's text with local SQLite cache priority, content quality verification,
     * and adjacent 2-chapter background preloading when permitted by source & settings.
     */
    suspend fun getChapterContent(
        book: NovelBook,
        chapters: List<NovelChapter>,
        chapterIndex: Int,
        sourceId: String = book.sourceId,
        preloadAdjacent: Boolean = true,
    ): Result<NovelChapterContent> = withContext(Dispatchers.IO) {
        ensureInitialized()
        val chapter = chapters.getOrNull(chapterIndex)
            ?: return@withContext Result.failure(IllegalArgumentException("章节索引无效"))

        // 1. Check local SQLite cache first (instant offline & local book reading!)
        database.getCachedChapterContent(book.unifiedId, sourceId, chapterIndex)?.let { cached ->
            if (cached.text.isNotBlank()) {
                if (preloadAdjacent && !book.isLocal) {
                    scheduleAdjacentPreload(book, chapters, chapterIndex, sourceId)
                }
                return@withContext Result.success(cached)
            }
        }

        if (book.isLocal) {
            return@withContext Result.failure(IllegalStateException("本地章节内容缺失，请重新导入文件"))
        }

        val src = sourceManager.getSourceById(sourceId)
            ?: return@withContext Result.failure(IllegalStateException("书源不存在：$sourceId"))
        val adapter = resolveAdapter(src)
            ?: return@withContext Result.failure(IllegalStateException("当前书源不支持正文阅读"))

        val t0 = System.currentTimeMillis()
        val fetched = runCatching { adapter.fetchChapterContent(src, book, chapter) }
        val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)

        fetched.onSuccess { content ->
            val quality = NovelContentParser.assessContentQuality(content.text)
            if (!quality.isUsable) {
                healthManager.recordFailure(sourceId, quality.reason)
                return@withContext Result.failure(IllegalStateException(quality.reason))
            }
            healthManager.recordSuccess(sourceId, dt, textQuality = quality.qualityScore)
            if (src.allowOfflineCache) {
                val maxBytes = configProvider().maxCacheMb.coerceIn(20, 1024).toLong() * 1024L * 1024L
                database.putCachedChapterContent(content, maxBytes)
            }
            if (preloadAdjacent) {
                scheduleAdjacentPreload(book, chapters, chapterIndex, sourceId)
            }
            return@withContext Result.success(content)
        }.onFailure { err ->
            healthManager.recordFailure(sourceId, err.message ?: "正文拉取失败")
        }
        fetched
    }

    private fun scheduleAdjacentPreload(
        book: NovelBook,
        chapters: List<NovelChapter>,
        currentIndex: Int,
        sourceId: String,
    ) {
        val cfg = configProvider()
        if (!cfg.allowBackgroundPreload) return
        val src = sourceManager.getSourceById(sourceId) ?: return
        if (!src.allowOfflineCache) return
        val adapter = resolveAdapter(src) ?: return
        val maxBytes = cfg.maxCacheMb.coerceIn(20, 1024).toLong() * 1024L * 1024L

        repoScope.launch {
            for (nextIdx in (currentIndex + 1)..(currentIndex + 2)) {
                val nextCh = chapters.getOrNull(nextIdx) ?: continue
                if (database.getCachedChapterContent(book.unifiedId, sourceId, nextIdx) != null) continue
                runCatching {
                    val content = adapter.fetchChapterContent(src, book, nextCh)
                    val q = NovelContentParser.assessContentQuality(content.text)
                    if (q.isUsable) {
                        database.putCachedChapterContent(content, maxBytes)
                    }
                }
            }
        }
    }

    /**
     * Loads up to [maxChapters] already-read cached chapters strictly <= [throughChapterIndex]
     * for spoiler-free AI Recap & AI Character Analysis.
     */
    suspend fun loadReadChaptersForAi(
        book: NovelBook,
        sourceId: String,
        throughChapterIndex: Int,
        maxChapters: Int = 6,
    ): List<NovelChapterContent> = withContext(Dispatchers.IO) {
        val out = ArrayList<NovelChapterContent>()
        val startIdx = (throughChapterIndex - maxChapters + 1).coerceAtLeast(0)
        for (idx in startIdx..throughChapterIndex) {
            database.getCachedChapterContent(book.unifiedId, sourceId, idx)?.let { out += it }
        }
        out
    }

    // --- Bookshelf, Reading Progress, Bookmarks, History & Companion Playlist ---

    fun isInBookshelf(unifiedId: String): Boolean {
        ensureInitialized()
        return _bookshelf.value.any { it.unifiedId == unifiedId }
    }

    fun getShelfEntry(unifiedId: String): NovelShelfBook? {
        ensureInitialized()
        return _bookshelf.value.firstOrNull { it.unifiedId == unifiedId }
    }

    suspend fun addToBookshelf(book: NovelBook, groupName: String = "默认书架"): NovelShelfBook = withContext(Dispatchers.IO) {
        ensureInitialized()
        val existing = _bookshelf.value.firstOrNull { it.unifiedId == book.unifiedId }
        val entry = existing?.copy(book = book, lastUpdatedAtMs = System.currentTimeMillis()) ?: NovelShelfBook(
            unifiedId = book.unifiedId,
            book = book,
            groupName = groupName,
            totalChapters = book.chapterCount ?: 0,
            activeSourceId = book.sourceId,
            latestChapterTitle = book.latestChapter,
        )
        database.upsertShelfBook(entry)
        _bookshelf.value = database.loadBookshelf()
        entry
    }

    suspend fun removeFromBookshelf(unifiedId: String) = withContext(Dispatchers.IO) {
        ensureInitialized()
        database.removeShelfBook(unifiedId)
        _bookshelf.value = database.loadBookshelf()
    }

    suspend fun togglePinShelfBook(unifiedId: String) = withContext(Dispatchers.IO) {
        val entry = getShelfEntry(unifiedId) ?: return@withContext
        database.upsertShelfBook(entry.copy(isPinned = !entry.isPinned))
        _bookshelf.value = database.loadBookshelf()
    }

    suspend fun moveShelfBookGroup(unifiedId: String, groupName: String) = withContext(Dispatchers.IO) {
        val entry = getShelfEntry(unifiedId) ?: return@withContext
        database.upsertShelfBook(entry.copy(groupName = groupName.trim().ifBlank { "默认书架" }))
        _bookshelf.value = database.loadBookshelf()
    }

    suspend fun bindCompanionPlaylist(unifiedId: String, playlistId: String, playlistName: String) = withContext(Dispatchers.IO) {
        val entry = getShelfEntry(unifiedId) ?: return@withContext
        database.upsertShelfBook(
            entry.copy(companionPlaylistId = playlistId, companionPlaylistName = playlistName)
        )
        _bookshelf.value = database.loadBookshelf()
    }

    suspend fun updateReadingProgress(
        book: NovelBook,
        chapterIndex: Int,
        chapterTitle: String,
        charOffset: Int,
        totalChapters: Int,
        activeSourceId: String,
        addReadingSeconds: Long = 0L,
    ) = withContext(Dispatchers.IO) {
        ensureInitialized()
        val now = System.currentTimeMillis()
        val safeTotal = totalChapters.coerceAtLeast(1)
        val pct = ((chapterIndex + 1).toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)

        // 1. Update bookshelf entry if shelved
        val shelfEntry = _bookshelf.value.firstOrNull { it.unifiedId == book.unifiedId }
        if (shelfEntry != null) {
            database.upsertShelfBook(
                shelfEntry.copy(
                    currentChapterIndex = chapterIndex,
                    currentChapterTitle = chapterTitle,
                    charOffset = charOffset.coerceAtLeast(0),
                    totalChapters = safeTotal,
                    progressPercent = pct,
                    totalReadingSeconds = shelfEntry.totalReadingSeconds + addReadingSeconds.coerceAtLeast(0L),
                    activeSourceId = activeSourceId,
                    hasUnreadUpdate = false,
                    lastReadAtMs = now,
                )
            )
            _bookshelf.value = database.loadBookshelf()
        }

        // 2. Always persist reading history so non-shelved books also resume accurately!
        val prevHist = _history.value.firstOrNull { it.unifiedId == book.unifiedId }
        database.upsertHistory(
            NovelHistoryEntry(
                unifiedId = book.unifiedId,
                book = book,
                lastChapterIndex = chapterIndex,
                lastChapterTitle = chapterTitle,
                charOffset = charOffset.coerceAtLeast(0),
                progressPercent = pct,
                totalReadingSeconds = (prevHist?.totalReadingSeconds ?: 0L) + addReadingSeconds.coerceAtLeast(0L),
                lastReadAtMs = now,
            )
        )
        _history.value = database.loadHistory()
    }

    suspend fun loadBookmarks(bookId: String): List<NovelBookmark> = withContext(Dispatchers.IO) {
        database.loadBookmarks(bookId)
    }

    suspend fun addBookmark(bookmark: NovelBookmark): Long = withContext(Dispatchers.IO) {
        database.addBookmark(bookmark)
    }

    suspend fun deleteBookmark(id: Long) = withContext(Dispatchers.IO) {
        database.deleteBookmark(id)
    }

    suspend fun markDisliked(unifiedId: String) = withContext(Dispatchers.IO) {
        database.recordFeedback(unifiedId, NovelDatabase.FEEDBACK_DISLIKED)
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        database.clearHistory()
        _history.value = emptyList()
    }

    // --- Local TXT / EPUB Import ---

    suspend fun importLocalBook(context: Context, uri: Uri): Result<NovelShelfBook> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized()
            val parsed = LocalBookImporter.importFromUri(context, uri)
            database.saveChapters(parsed.book.unifiedId, LocalBookImporter.LOCAL_SOURCE_ID, parsed.chapters)
            val maxBytes = configProvider().maxCacheMb.coerceIn(60, 1024).toLong() * 1024L * 1024L
            parsed.contents.forEach { content ->
                database.putCachedChapterContent(content, maxBytes)
            }
            addToBookshelf(parsed.book, groupName = "本地书籍")
        }
    }

    // --- Source Health Check & Background Shelf Updates ---

    suspend fun checkSourceAvailability(source: NovelBookSource): NovelSourceCheckResult = withContext(Dispatchers.IO) {
        if (source.type == NovelSourceType.EXTERNAL_REFERENCE) {
            return@withContext NovelSourceCheckResult(
                sourceId = source.id,
                ok = false,
                latencyMs = 0L,
                message = source.externalOnlyReason.ifBlank { "仅支持外站浏览器打开" },
            )
        }
        val adapter = resolveAdapter(source)
            ?: return@withContext NovelSourceCheckResult(source.id, false, 0L, "不支持的书源")
        val res = adapter.checkHealth(source)
        if (res.ok) {
            healthManager.recordSuccess(source.id, res.latencyMs)
        } else {
            healthManager.recordFailure(source.id, res.message)
        }
        res
    }

    suspend fun checkShelfUpdates(preloadNextChapters: Boolean = true): Int = withContext(Dispatchers.IO) {
        ensureInitialized()
        var updatedCount = 0
        val shelved = _bookshelf.value.filter { !it.book.isLocal && !it.book.externalOnly }.take(20)
        for (entry in shelved) {
            runCatching {
                val freshChapters = getChapters(entry.book, entry.activeSourceId, forceRefresh = true)
                val latest = freshChapters.lastOrNull()?.title.orEmpty()
                if (freshChapters.size > entry.totalChapters || (latest.isNotBlank() && latest != entry.latestChapterTitle)) {
                    updatedCount++
                    database.upsertShelfBook(
                        entry.copy(
                            totalChapters = freshChapters.size,
                            latestChapterTitle = latest.ifBlank { entry.latestChapterTitle },
                            hasUnreadUpdate = true,
                            lastUpdatedAtMs = System.currentTimeMillis(),
                        )
                    )
                    if (preloadNextChapters) {
                        scheduleAdjacentPreload(entry.book, freshChapters, entry.currentChapterIndex, entry.activeSourceId)
                    }
                }
            }
        }
        if (updatedCount > 0) {
            _bookshelf.value = database.loadBookshelf()
        }
        updatedCount
    }

    fun totalCacheBytes(): Long = database.totalCacheBytes()

    fun clearAllCache() {
        database.clearAllChapterCache()
        paginator.clearCache()
    }
}
