package com.bilipure.music.core.novel

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Dedicated independent SQLite database for the Novel Reader module (`mikumi_novels.db`).
 * Completely isolated from `bilipure.db` so music, video, graphic feed, and live user data
 * can NEVER be touched, cleared, or destabilized by novel schema or cache operations.
 */
class NovelDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS novel_sources (
                source_id TEXT PRIMARY KEY,
                source_json TEXT NOT NULL,
                previous_json TEXT NOT NULL DEFAULT '',
                rule_version INTEGER NOT NULL DEFAULT 1,
                updated_at_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS novel_bookshelf (
                unified_id TEXT PRIMARY KEY,
                book_json TEXT NOT NULL,
                group_name TEXT NOT NULL DEFAULT '默认书架',
                is_pinned INTEGER NOT NULL DEFAULT 0,
                current_chapter_index INTEGER NOT NULL DEFAULT 0,
                current_chapter_title TEXT NOT NULL DEFAULT '',
                char_offset INTEGER NOT NULL DEFAULT 0,
                total_chapters INTEGER NOT NULL DEFAULT 0,
                progress_percent REAL NOT NULL DEFAULT 0.0,
                total_reading_seconds INTEGER NOT NULL DEFAULT 0,
                active_source_id TEXT NOT NULL DEFAULT '',
                locked_source_id TEXT NOT NULL DEFAULT '',
                latest_chapter_title TEXT NOT NULL DEFAULT '',
                has_unread_update INTEGER NOT NULL DEFAULT 0,
                companion_playlist_id TEXT NOT NULL DEFAULT '',
                companion_playlist_name TEXT NOT NULL DEFAULT '',
                added_at_ms INTEGER NOT NULL DEFAULT 0,
                last_read_at_ms INTEGER NOT NULL DEFAULT 0,
                last_updated_at_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_novel_shelf_read ON novel_bookshelf(is_pinned DESC, last_read_at_ms DESC)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS novel_chapters (
                book_id TEXT NOT NULL,
                source_id TEXT NOT NULL,
                chapter_index INTEGER NOT NULL,
                title TEXT NOT NULL,
                url TEXT NOT NULL,
                is_volume_header INTEGER NOT NULL DEFAULT 0,
                word_count INTEGER NOT NULL DEFAULT 0,
                updated_at_ms INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (book_id, source_id, chapter_index)
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS novel_chapter_cache (
                book_id TEXT NOT NULL,
                source_id TEXT NOT NULL,
                chapter_index INTEGER NOT NULL,
                chapter_title TEXT NOT NULL,
                content_text TEXT NOT NULL,
                source_url TEXT NOT NULL DEFAULT '',
                byte_size INTEGER NOT NULL DEFAULT 0,
                fetched_at_ms INTEGER NOT NULL DEFAULT 0,
                last_accessed_ms INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (book_id, source_id, chapter_index)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_novel_cache_lru ON novel_chapter_cache(last_accessed_ms ASC)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS novel_bookmarks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                book_id TEXT NOT NULL,
                chapter_index INTEGER NOT NULL,
                chapter_title TEXT NOT NULL,
                char_offset INTEGER NOT NULL DEFAULT 0,
                excerpt TEXT NOT NULL DEFAULT '',
                note TEXT NOT NULL DEFAULT '',
                created_at_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_novel_bookmarks_book ON novel_bookmarks(book_id, created_at_ms DESC)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS novel_history (
                unified_id TEXT PRIMARY KEY,
                book_json TEXT NOT NULL,
                last_chapter_index INTEGER NOT NULL DEFAULT 0,
                last_chapter_title TEXT NOT NULL DEFAULT '',
                char_offset INTEGER NOT NULL DEFAULT 0,
                progress_percent REAL NOT NULL DEFAULT 0.0,
                total_reading_seconds INTEGER NOT NULL DEFAULT 0,
                last_read_at_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_novel_history_time ON novel_history(last_read_at_ms DESC)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS novel_source_health (
                source_id TEXT PRIMARY KEY,
                health_json TEXT NOT NULL,
                updated_at_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS novel_search_history (
                query TEXT PRIMARY KEY,
                searched_at_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS novel_feedback (
                unified_id TEXT NOT NULL,
                kind TEXT NOT NULL,
                recorded_at_ms INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (unified_id, kind)
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Safe incremental upgrades only; never drop user bookshelf/bookmarks/sources
        onCreate(db)
    }

    // --- Sources ---

    fun loadAllSources(): List<NovelBookSource> {
        val list = ArrayList<NovelBookSource>()
        readableDatabase.rawQuery("SELECT source_json FROM novel_sources ORDER BY updated_at_ms DESC", null).use { c ->
            while (c.moveToNext()) {
                runCatching { json.decodeFromString<NovelBookSource>(c.getString(0)) }
                    .onSuccess { list += it }
            }
        }
        return list
    }

    fun upsertSource(source: NovelBookSource) {
        val db = writableDatabase
        var prevJson = ""
        db.rawQuery("SELECT source_json FROM novel_sources WHERE source_id = ?", arrayOf(source.id)).use { c ->
            if (c.moveToFirst()) prevJson = c.getString(0)
        }
        val cv = ContentValues().apply {
            put("source_id", source.id)
            put("source_json", json.encodeToString(source))
            if (prevJson.isNotBlank()) put("previous_json", prevJson)
            put("rule_version", source.ruleVersion)
            put("updated_at_ms", source.updatedAtMs)
        }
        db.insertWithOnConflict("novel_sources", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun rollbackSource(sourceId: String): NovelBookSource? {
        val db = writableDatabase
        var prevJson = ""
        db.rawQuery("SELECT previous_json FROM novel_sources WHERE source_id = ?", arrayOf(sourceId)).use { c ->
            if (c.moveToFirst()) prevJson = c.getString(0)
        }
        if (prevJson.isBlank()) return null
        val restored = runCatching { json.decodeFromString<NovelBookSource>(prevJson) }.getOrNull() ?: return null
        val cv = ContentValues().apply {
            put("source_json", prevJson)
            put("previous_json", "")
            put("rule_version", restored.ruleVersion)
            put("updated_at_ms", System.currentTimeMillis())
        }
        db.update("novel_sources", cv, "source_id = ?", arrayOf(sourceId))
        return restored
    }

    fun deleteSource(sourceId: String) {
        writableDatabase.delete("novel_sources", "source_id = ?", arrayOf(sourceId))
    }

    // --- Bookshelf ---

    fun loadBookshelf(): List<NovelShelfBook> {
        val out = ArrayList<NovelShelfBook>()
        readableDatabase.rawQuery(
            """
            SELECT unified_id, book_json, group_name, is_pinned, current_chapter_index,
                   current_chapter_title, char_offset, total_chapters, progress_percent,
                   total_reading_seconds, active_source_id, locked_source_id, latest_chapter_title,
                   has_unread_update, companion_playlist_id, companion_playlist_name,
                   added_at_ms, last_read_at_ms, last_updated_at_ms
            FROM novel_bookshelf
            ORDER BY is_pinned DESC, last_read_at_ms DESC, added_at_ms DESC
            """.trimIndent(),
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val book = runCatching { json.decodeFromString<NovelBook>(c.getString(1)) }.getOrNull() ?: continue
                out += NovelShelfBook(
                    unifiedId = c.getString(0),
                    book = book,
                    groupName = c.getString(2),
                    isPinned = c.getInt(3) == 1,
                    currentChapterIndex = c.getInt(4),
                    currentChapterTitle = c.getString(5),
                    charOffset = c.getInt(6),
                    totalChapters = c.getInt(7),
                    progressPercent = c.getFloat(8),
                    totalReadingSeconds = c.getLong(9),
                    activeSourceId = c.getString(10).ifBlank { book.sourceId },
                    lockedSourceId = c.getString(11),
                    latestChapterTitle = c.getString(12),
                    hasUnreadUpdate = c.getInt(13) == 1,
                    companionPlaylistId = c.getString(14),
                    companionPlaylistName = c.getString(15),
                    addedAtMs = c.getLong(16),
                    lastReadAtMs = c.getLong(17),
                    lastUpdatedAtMs = c.getLong(18),
                )
            }
        }
        return out
    }

    fun upsertShelfBook(entry: NovelShelfBook) {
        val cv = ContentValues().apply {
            put("unified_id", entry.unifiedId)
            put("book_json", json.encodeToString(entry.book))
            put("group_name", entry.groupName)
            put("is_pinned", if (entry.isPinned) 1 else 0)
            put("current_chapter_index", entry.currentChapterIndex)
            put("current_chapter_title", entry.currentChapterTitle)
            put("char_offset", entry.charOffset)
            put("total_chapters", entry.totalChapters)
            put("progress_percent", entry.progressPercent)
            put("total_reading_seconds", entry.totalReadingSeconds)
            put("active_source_id", entry.activeSourceId)
            put("locked_source_id", entry.lockedSourceId)
            put("latest_chapter_title", entry.latestChapterTitle)
            put("has_unread_update", if (entry.hasUnreadUpdate) 1 else 0)
            put("companion_playlist_id", entry.companionPlaylistId)
            put("companion_playlist_name", entry.companionPlaylistName)
            put("added_at_ms", entry.addedAtMs)
            put("last_read_at_ms", entry.lastReadAtMs)
            put("last_updated_at_ms", entry.lastUpdatedAtMs)
        }
        writableDatabase.insertWithOnConflict("novel_bookshelf", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun removeShelfBook(unifiedId: String) {
        writableDatabase.delete("novel_bookshelf", "unified_id = ?", arrayOf(unifiedId))
    }

    // --- Chapters TOC ---

    fun saveChapters(bookId: String, sourceId: String, chapters: List<NovelChapter>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("novel_chapters", "book_id = ? AND source_id = ?", arrayOf(bookId, sourceId))
            chapters.forEach { ch ->
                val cv = ContentValues().apply {
                    put("book_id", bookId)
                    put("source_id", sourceId)
                    put("chapter_index", ch.index)
                    put("title", ch.title)
                    put("url", ch.url)
                    put("is_volume_header", if (ch.isVolumeHeader) 1 else 0)
                    put("word_count", ch.wordCount)
                    put("updated_at_ms", ch.updatedAtMs)
                }
                db.insertWithOnConflict("novel_chapters", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadChapters(bookId: String, sourceId: String): List<NovelChapter> {
        val out = ArrayList<NovelChapter>()
        readableDatabase.rawQuery(
            """
            SELECT chapter_index, title, url, is_volume_header, word_count, updated_at_ms
            FROM novel_chapters
            WHERE book_id = ? AND source_id = ?
            ORDER BY chapter_index ASC
            """.trimIndent(),
            arrayOf(bookId, sourceId),
        ).use { c ->
            while (c.moveToNext()) {
                out += NovelChapter(
                    bookId = bookId,
                    sourceId = sourceId,
                    index = c.getInt(0),
                    title = c.getString(1),
                    url = c.getString(2),
                    isVolumeHeader = c.getInt(3) == 1,
                    wordCount = c.getInt(4),
                    updatedAtMs = c.getLong(5),
                )
            }
        }
        return out
    }

    // --- Chapter Text Cache with LRU eviction ---

    fun getCachedChapterContent(bookId: String, sourceId: String, chapterIndex: Int): NovelChapterContent? {
        val db = writableDatabase
        var result: NovelChapterContent? = null
        db.rawQuery(
            """
            SELECT chapter_title, content_text, source_url, fetched_at_ms
            FROM novel_chapter_cache
            WHERE book_id = ? AND source_id = ? AND chapter_index = ?
            """.trimIndent(),
            arrayOf(bookId, sourceId, chapterIndex.toString()),
        ).use { c ->
            if (c.moveToFirst()) {
                result = NovelChapterContent(
                    bookId = bookId,
                    sourceId = sourceId,
                    chapterIndex = chapterIndex,
                    chapterTitle = c.getString(0),
                    text = c.getString(1),
                    sourceUrl = c.getString(2),
                    fetchedAtMs = c.getLong(3),
                )
            }
        }
        if (result != null) {
            val cv = ContentValues().apply { put("last_accessed_ms", System.currentTimeMillis()) }
            db.update(
                "novel_chapter_cache",
                cv,
                "book_id = ? AND source_id = ? AND chapter_index = ?",
                arrayOf(bookId, sourceId, chapterIndex.toString()),
            )
        }
        return result
    }

    fun putCachedChapterContent(content: NovelChapterContent, maxCacheBytes: Long) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        val byteSize = content.text.toByteArray(Charsets.UTF_8).size
        val cv = ContentValues().apply {
            put("book_id", content.bookId)
            put("source_id", content.sourceId)
            put("chapter_index", content.chapterIndex)
            put("chapter_title", content.chapterTitle)
            put("content_text", content.text)
            put("source_url", content.sourceUrl)
            put("byte_size", byteSize)
            put("fetched_at_ms", content.fetchedAtMs)
            put("last_accessed_ms", now)
        }
        db.insertWithOnConflict("novel_chapter_cache", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        evictCacheIfNeeded(maxCacheBytes)
    }

    fun totalCacheBytes(): Long {
        readableDatabase.rawQuery("SELECT COALESCE(SUM(byte_size), 0) FROM novel_chapter_cache", null).use { c ->
            return if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    fun clearAllChapterCache() {
        writableDatabase.delete("novel_chapter_cache", null, null)
    }

    fun clearBookCache(bookId: String) {
        writableDatabase.delete("novel_chapter_cache", "book_id = ?", arrayOf(bookId))
    }

    private fun evictCacheIfNeeded(maxCacheBytes: Long) {
        if (maxCacheBytes <= 0L) return
        var total = totalCacheBytes()
        if (total <= maxCacheBytes) return
        val db = writableDatabase
        val toDelete = ArrayList<Triple<String, String, Int>>()
        db.rawQuery(
            "SELECT book_id, source_id, chapter_index, byte_size FROM novel_chapter_cache ORDER BY last_accessed_ms ASC",
            null,
        ).use { c ->
            while (c.moveToNext() && total > (maxCacheBytes * 85L / 100L)) {
                toDelete += Triple(c.getString(0), c.getString(1), c.getInt(2))
                total -= c.getLong(3)
            }
        }
        if (toDelete.isEmpty()) return
        db.beginTransaction()
        try {
            toDelete.forEach { (b, s, idx) ->
                db.delete(
                    "novel_chapter_cache",
                    "book_id = ? AND source_id = ? AND chapter_index = ?",
                    arrayOf(b, s, idx.toString()),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // --- Bookmarks & Notes ---

    fun loadBookmarks(bookId: String): List<NovelBookmark> {
        val out = ArrayList<NovelBookmark>()
        readableDatabase.rawQuery(
            "SELECT id, book_id, chapter_index, chapter_title, char_offset, excerpt, note, created_at_ms FROM novel_bookmarks WHERE book_id = ? ORDER BY created_at_ms DESC",
            arrayOf(bookId),
        ).use { c ->
            while (c.moveToNext()) {
                out += NovelBookmark(
                    id = c.getLong(0),
                    bookId = c.getString(1),
                    chapterIndex = c.getInt(2),
                    chapterTitle = c.getString(3),
                    charOffset = c.getInt(4),
                    excerpt = c.getString(5),
                    note = c.getString(6),
                    createdAtMs = c.getLong(7),
                )
            }
        }
        return out
    }

    fun addBookmark(bookmark: NovelBookmark): Long {
        val cv = ContentValues().apply {
            put("book_id", bookmark.bookId)
            put("chapter_index", bookmark.chapterIndex)
            put("chapter_title", bookmark.chapterTitle)
            put("char_offset", bookmark.charOffset)
            put("excerpt", bookmark.excerpt)
            put("note", bookmark.note)
            put("created_at_ms", bookmark.createdAtMs)
        }
        return writableDatabase.insert("novel_bookmarks", null, cv)
    }

    fun deleteBookmark(id: Long) {
        writableDatabase.delete("novel_bookmarks", "id = ?", arrayOf(id.toString()))
    }

    // --- Reading History ---

    fun loadHistory(limit: Int = 80): List<NovelHistoryEntry> {
        val out = ArrayList<NovelHistoryEntry>()
        readableDatabase.rawQuery(
            """
            SELECT unified_id, book_json, last_chapter_index, last_chapter_title,
                   char_offset, progress_percent, total_reading_seconds, last_read_at_ms
            FROM novel_history
            ORDER BY last_read_at_ms DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val book = runCatching { json.decodeFromString<NovelBook>(c.getString(1)) }.getOrNull() ?: continue
                out += NovelHistoryEntry(
                    unifiedId = c.getString(0),
                    book = book,
                    lastChapterIndex = c.getInt(2),
                    lastChapterTitle = c.getString(3),
                    charOffset = c.getInt(4),
                    progressPercent = c.getFloat(5),
                    totalReadingSeconds = c.getLong(6),
                    lastReadAtMs = c.getLong(7),
                )
            }
        }
        return out
    }

    fun upsertHistory(entry: NovelHistoryEntry) {
        val cv = ContentValues().apply {
            put("unified_id", entry.unifiedId)
            put("book_json", json.encodeToString(entry.book))
            put("last_chapter_index", entry.lastChapterIndex)
            put("last_chapter_title", entry.lastChapterTitle)
            put("char_offset", entry.charOffset)
            put("progress_percent", entry.progressPercent)
            put("total_reading_seconds", entry.totalReadingSeconds)
            put("last_read_at_ms", entry.lastReadAtMs)
        }
        writableDatabase.insertWithOnConflict("novel_history", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun clearHistory() {
        writableDatabase.delete("novel_history", null, null)
    }

    // --- Source Health ---

    fun loadAllHealth(): Map<String, NovelSourceHealth> {
        val out = LinkedHashMap<String, NovelSourceHealth>()
        readableDatabase.rawQuery("SELECT source_id, health_json FROM novel_source_health", null).use { c ->
            while (c.moveToNext()) {
                runCatching { json.decodeFromString<NovelSourceHealth>(c.getString(1)) }
                    .onSuccess { out[c.getString(0)] = it }
            }
        }
        return out
    }

    fun upsertHealth(health: NovelSourceHealth) {
        val cv = ContentValues().apply {
            put("source_id", health.sourceId)
            put("health_json", json.encodeToString(health))
            put("updated_at_ms", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("novel_source_health", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // --- Search History ---

    fun loadSearchHistory(limit: Int = 20): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery(
            "SELECT query FROM novel_search_history ORDER BY searched_at_ms DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) out += c.getString(0)
        }
        return out
    }

    fun recordSearchQuery(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        val cv = ContentValues().apply {
            put("query", clean)
            put("searched_at_ms", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("novel_search_history", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun removeSearchQuery(query: String) {
        writableDatabase.delete("novel_search_history", "query = ?", arrayOf(query))
    }

    fun clearSearchHistory() {
        writableDatabase.delete("novel_search_history", null, null)
    }

    // --- Feedback (Disliked / Abandoned / Exposed) ---

    fun recordFeedback(unifiedId: String, kind: String) {
        val cv = ContentValues().apply {
            put("unified_id", unifiedId)
            put("kind", kind)
            put("recorded_at_ms", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("novel_feedback", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun loadFeedbackIds(kind: String): Set<String> {
        val out = LinkedHashSet<String>()
        readableDatabase.rawQuery(
            "SELECT unified_id FROM novel_feedback WHERE kind = ? ORDER BY recorded_at_ms DESC LIMIT 300",
            arrayOf(kind),
        ).use { c ->
            while (c.moveToNext()) out += c.getString(0)
        }
        return out
    }

    companion object {
        const val DB_NAME = "mikumi_novels.db"
        const val DB_VERSION = 1
        const val FEEDBACK_DISLIKED = "disliked"
        const val FEEDBACK_EXPOSED = "exposed"
    }
}
