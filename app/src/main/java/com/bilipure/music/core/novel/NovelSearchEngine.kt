package com.bilipure.music.core.novel

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

data class NovelSearchBatchUpdate(
    val results: List<NovelBook>,
    val completedSources: Int,
    val totalSources: Int,
    val sourceErrors: Map<String, String> = emptyMap(),
)

/**
 * Streaming Multi-Source Concurrent Search Engine:
 * - Caps concurrent source queries at 4 via [Semaphore].
 * - Uses [supervisorScope] so one slow or failing source NEVER blocks or crashes other sources.
 * - Streams deduplicated, fused results incrementally as soon as the fastest source responds (NEVER `awaitAll`).
 * - Cancelling the returned Flow cleanly cancels all in-flight source coroutines when user types a new query!
 */
class NovelSearchEngine(
    private val adapterResolver: (NovelBookSource) -> NovelSourceAdapter?,
    private val healthManager: NovelSourceHealthManager,
    private val maxConcurrency: Int = 4,
) {
    fun searchStreaming(
        query: String,
        sources: List<NovelBookSource>,
        categoryFilter: NovelCategory? = null,
        statusFilter: NovelStatus? = null,
        page: Int = 1,
    ): Flow<NovelSearchBatchUpdate> = channelFlow {
        val cleanQuery = query.trim()
        val activeSources = sources.filter { it.enabled && it.supportsSearch && it.type != NovelSourceType.EXTERNAL_REFERENCE }
        if (cleanQuery.isBlank() || activeSources.isEmpty()) {
            send(NovelSearchBatchUpdate(emptyList(), 0, activeSources.size))
            return@channelFlow
        }

        val sem = Semaphore(maxConcurrency.coerceIn(1, 6))
        val mutex = Mutex()
        val rawAccumulated = ArrayList<NovelBook>()
        val errors = LinkedHashMap<String, String>()
        var doneCount = 0

        supervisorScope {
            for (source in activeSources) {
                launch {
                    val adapter = adapterResolver(source)
                    if (adapter == null) {
                        mutex.withLock {
                            doneCount++
                            errors[source.name] = "不支持的书源类型"
                        }
                        return@launch
                    }
                    var fetched: List<NovelBook> = emptyList()
                    var errMsg: String? = null
                    sem.withPermit {
                        val t0 = System.currentTimeMillis()
                        val outcome = withTimeoutOrNull(source.timeoutMs.coerceIn(4_000L, 18_000L)) {
                            runCatching { adapter.search(source, cleanQuery, page) }
                        }
                        val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                        when {
                            outcome == null -> {
                                errMsg = "搜索超时"
                                healthManager.recordFailure(source.id, "搜索超时")
                            }
                            outcome.isFailure -> {
                                errMsg = outcome.exceptionOrNull()?.message ?: "请求失败"
                                healthManager.recordFailure(source.id, errMsg!!)
                            }
                            else -> {
                                fetched = outcome.getOrDefault(emptyList())
                                healthManager.recordSuccess(source.id, dt)
                            }
                        }
                    }

                    val snapshot = mutex.withLock {
                        doneCount++
                        if (errMsg != null) errors[source.name] = errMsg!!
                        if (fetched.isNotEmpty()) rawAccumulated += fetched
                        val fused = NovelDeduplicator.fuseBooks(
                            candidates = rawAccumulated,
                            healthScoreProvider = { healthManager.score(it) },
                        ).filter { book ->
                            (categoryFilter == null || book.category == categoryFilter) &&
                                (statusFilter == null || book.status == statusFilter)
                        }.sortedWith(
                            compareByDescending<NovelBook> { matchRelevance(it, cleanQuery) }
                                .thenByDescending { it.totalSourceCount }
                                .thenByDescending { it.popularityCount ?: 0L }
                        )
                        NovelSearchBatchUpdate(
                            results = fused,
                            completedSources = doneCount,
                            totalSources = activeSources.size,
                            sourceErrors = errors.toMap(),
                        )
                    }
                    send(snapshot)
                }
            }
        }
    }

    private fun matchRelevance(book: NovelBook, query: String): Int {
        val normQ = NovelDeduplicator.normalizeTitle(query)
        val normT = NovelDeduplicator.normalizeTitle(book.title)
        val normA = NovelDeduplicator.normalizeAuthor(book.author)
        return when {
            normT == normQ -> 100
            normT.startsWith(normQ) -> 85
            normT.contains(normQ) -> 70
            normA == normQ -> 65
            normA.contains(normQ) -> 55
            else -> 30
        }
    }
}
