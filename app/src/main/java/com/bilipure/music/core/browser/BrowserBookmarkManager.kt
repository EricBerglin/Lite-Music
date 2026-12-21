package com.bilipure.music.core.browser

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Reactive bookmarks & Via-style home quick-dial manager backed by `mikumiku_browser.db`.
 */
class BrowserBookmarkManager(
    private val database: BrowserDatabase,
) {
    private val _bookmarks = MutableStateFlow<List<BrowserBookmark>>(emptyList())
    val bookmarks: StateFlow<List<BrowserBookmark>> = _bookmarks.asStateFlow()

    private val _quickDials = MutableStateFlow<List<BrowserQuickDial>>(emptyList())
    val quickDials: StateFlow<List<BrowserQuickDial>> = _quickDials.asStateFlow()

    fun refresh() {
        _bookmarks.value = database.listBookmarks()
        _quickDials.value = database.listQuickDials()
    }

    fun isBookmarked(url: String): Boolean = database.isBookmarked(url)

    fun toggleBookmark(title: String, url: String, folder: String = "默认收藏"): Boolean {
        val clean = url.trim()
        if (!BrowserUrlHandler.isSafeWebUrl(clean)) return false
        val added = if (database.isBookmarked(clean)) {
            database.removeBookmarkByUrl(clean)
            false
        } else {
            database.upsertBookmark(title = title, url = clean, folder = folder)
            true
        }
        _bookmarks.value = database.listBookmarks()
        return added
    }

    fun removeBookmark(id: Long) {
        database.removeBookmarkById(id)
        _bookmarks.value = database.listBookmarks()
    }

    fun searchBookmarks(query: String): List<BrowserBookmark> = database.listBookmarks(query)

    fun addOrUpdateQuickDial(title: String, url: String, id: Long = 0L, iconColorHex: String = ""): Boolean {
        val ok = database.upsertQuickDial(title = title, url = url, id = id, iconColorHex = iconColorHex)
        if (ok) _quickDials.value = database.listQuickDials()
        return ok
    }

    fun deleteQuickDial(id: Long) {
        database.deleteQuickDial(id)
        _quickDials.value = database.listQuickDials()
    }

    fun moveQuickDial(id: Long, delta: Int) {
        val current = _quickDials.value.toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx < 0) return
        val target = (idx + delta).coerceIn(0, current.lastIndex)
        if (target == idx) return
        val item = current.removeAt(idx)
        current.add(target, item)
        database.reorderQuickDials(current.map { it.id })
        _quickDials.value = database.listQuickDials()
    }
}
