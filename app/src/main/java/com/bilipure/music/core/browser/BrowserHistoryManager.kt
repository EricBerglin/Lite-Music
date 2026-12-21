package com.bilipure.music.core.browser

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Reactive browsing history manager backed by `mikumiku_browser.db`.
 * Strictly refuses to record any visit from an incognito tab.
 */
class BrowserHistoryManager(
    private val database: BrowserDatabase,
) {
    private val _history = MutableStateFlow<List<BrowserHistoryEntry>>(emptyList())
    val history: StateFlow<List<BrowserHistoryEntry>> = _history.asStateFlow()

    fun refresh(query: String = "") {
        _history.value = database.listHistory(query = query, limit = 250)
    }

    fun recordVisit(title: String, url: String, isIncognito: Boolean) {
        if (isIncognito) return
        if (!BrowserUrlHandler.isSafeWebUrl(url)) return
        database.recordHistory(title = title, url = url)
        _history.value = database.listHistory(limit = 250)
    }

    fun recentVisits(limit: Int = 6): List<BrowserHistoryEntry> =
        database.listHistory(limit = limit)

    fun search(query: String): List<BrowserHistoryEntry> =
        database.listHistory(query = query, limit = 120)

    fun delete(id: Long) {
        database.deleteHistoryItem(id)
        _history.value = database.listHistory(limit = 250)
    }

    fun clearAll() {
        database.clearAllHistory()
        _history.value = emptyList()
    }
}
