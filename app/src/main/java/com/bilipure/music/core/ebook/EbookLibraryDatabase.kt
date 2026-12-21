package com.bilipure.music.core.ebook

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Dedicated SQLite database for the Ebook Library (`mikumi_ebooks.db`).
 * Stores Ebook sources, OPDS health metrics, downloads, file-hash dedup registry,
 * highlights/annotations, PDF reading positions, and isolated ebook search history.
 * Completely isolated from `bilipure.db` (music/video/feed/live) and `mikumi_novels.db`.
 */
class EbookLibraryDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ebook_sources (
                source_id TEXT PRIMARY KEY,
                source_json TEXT NOT NULL,
                priority INTEGER NOT NULL DEFAULT 50,
                updated_at_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ebook_source_health (
                source_id TEXT PRIMARY KEY,
                health_json TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ebook_downloads (
                id TEXT PRIMARY KEY,
                ebook_id TEXT NOT NULL,
                record_json TEXT NOT NULL,
                downloaded_at_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_ebook_dl_time ON ebook_downloads(downloaded_at_ms DESC)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ebook_file_registry (
                book_id TEXT PRIMARY KEY,
                file_sha256 TEXT NOT NULL DEFAULT '',
                isbn TEXT NOT NULL DEFAULT '',
                norm_title_author TEXT NOT NULL DEFAULT '',
                local_file_path TEXT NOT NULL DEFAULT '',
                format TEXT NOT NULL DEFAULT 'EPUB',
                added_at_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_ebook_sha ON ebook_file_registry(file_sha256)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ebook_highlights (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                book_id TEXT NOT NULL,
                chapter_index INTEGER NOT NULL,
                chapter_title TEXT NOT NULL,
                char_start INTEGER NOT NULL DEFAULT 0,
                char_end INTEGER NOT NULL DEFAULT 0,
                selected_text TEXT NOT NULL,
                color_hex INTEGER NOT NULL DEFAULT 1442499605,
                note TEXT NOT NULL DEFAULT '',
                created_at_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_ebook_hl_book ON ebook_highlights(book_id, chapter_index)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ebook_search_history (
                query TEXT PRIMARY KEY,
                searched_at_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    // --- Sources ---

    fun loadAllSources(): List<EbookSource> {
        val out = ArrayList<EbookSource>()
        readableDatabase.rawQuery("SELECT source_json FROM ebook_sources ORDER BY priority DESC, updated_at_ms DESC", null).use { c ->
            while (c.moveToNext()) {
                runCatching { json.decodeFromString<EbookSource>(c.getString(0)) }.onSuccess { out += it }
            }
        }
        return out
    }

    fun upsertSource(source: EbookSource) {
        val cv = ContentValues().apply {
            put("source_id", source.id)
            put("source_json", json.encodeToString(source))
            put("priority", source.priority)
            put("updated_at_ms", source.updatedAtMs)
        }
        writableDatabase.insertWithOnConflict("ebook_sources", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteSource(sourceId: String) {
        writableDatabase.delete("ebook_sources", "source_id = ?", arrayOf(sourceId))
    }

    // --- Health ---

    fun loadAllHealth(): Map<String, EbookSourceHealth> {
        val out = LinkedHashMap<String, EbookSourceHealth>()
        readableDatabase.rawQuery("SELECT source_id, health_json FROM ebook_source_health", null).use { c ->
            while (c.moveToNext()) {
                runCatching { json.decodeFromString<EbookSourceHealth>(c.getString(1)) }.onSuccess { out[c.getString(0)] = it }
            }
        }
        return out
    }

    fun upsertHealth(health: EbookSourceHealth) {
        val cv = ContentValues().apply {
            put("source_id", health.sourceId)
            put("health_json", json.encodeToString(health))
        }
        writableDatabase.insertWithOnConflict("ebook_source_health", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // --- Downloads ---

    fun loadDownloads(): List<EbookDownloadRecord> {
        val out = ArrayList<EbookDownloadRecord>()
        readableDatabase.rawQuery("SELECT record_json FROM ebook_downloads ORDER BY downloaded_at_ms DESC", null).use { c ->
            while (c.moveToNext()) {
                runCatching { json.decodeFromString<EbookDownloadRecord>(c.getString(0)) }.onSuccess { out += it }
            }
        }
        return out
    }

    fun upsertDownload(record: EbookDownloadRecord) {
        val cv = ContentValues().apply {
            put("id", record.id)
            put("ebook_id", record.ebookId)
            put("record_json", json.encodeToString(record))
            put("downloaded_at_ms", record.downloadedAtMs)
        }
        writableDatabase.insertWithOnConflict("ebook_downloads", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteDownload(id: String) {
        writableDatabase.delete("ebook_downloads", "id = ?", arrayOf(id))
    }

    // --- Duplicate Detection File Hash & ISBN Registry ---

    fun findExistingBookId(sha256: String, isbn: String, normTitleAuthor: String): String? {
        if (sha256.isNotBlank()) {
            readableDatabase.rawQuery(
                "SELECT book_id FROM ebook_file_registry WHERE file_sha256 = ? LIMIT 1",
                arrayOf(sha256),
            ).use { c -> if (c.moveToFirst()) return c.getString(0) }
        }
        if (isbn.isNotBlank()) {
            readableDatabase.rawQuery(
                "SELECT book_id FROM ebook_file_registry WHERE isbn = ? LIMIT 1",
                arrayOf(isbn),
            ).use { c -> if (c.moveToFirst()) return c.getString(0) }
        }
        if (normTitleAuthor.isNotBlank()) {
            readableDatabase.rawQuery(
                "SELECT book_id FROM ebook_file_registry WHERE norm_title_author = ? LIMIT 1",
                arrayOf(normTitleAuthor),
            ).use { c -> if (c.moveToFirst()) return c.getString(0) }
        }
        return null
    }

    fun registerImportedFile(
        bookId: String,
        sha256: String,
        isbn: String,
        normTitleAuthor: String,
        localFilePath: String,
        format: EbookFormat,
    ) {
        val cv = ContentValues().apply {
            put("book_id", bookId)
            put("file_sha256", sha256)
            put("isbn", isbn)
            put("norm_title_author", normTitleAuthor)
            put("local_file_path", localFilePath)
            put("format", format.name)
            put("added_at_ms", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("ebook_file_registry", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun unregisterImportedFile(bookId: String) {
        writableDatabase.delete("ebook_file_registry", "book_id = ?", arrayOf(bookId))
    }

    // --- Highlights & Notes ---

    fun loadHighlights(bookId: String): List<EbookHighlight> {
        val out = ArrayList<EbookHighlight>()
        readableDatabase.rawQuery(
            """
            SELECT id, book_id, chapter_index, chapter_title, char_start, char_end, selected_text, color_hex, note, created_at_ms
            FROM ebook_highlights
            WHERE book_id = ?
            ORDER BY chapter_index ASC, char_start ASC
            """.trimIndent(),
            arrayOf(bookId),
        ).use { c ->
            while (c.moveToNext()) {
                out += EbookHighlight(
                    id = c.getLong(0),
                    bookId = c.getString(1),
                    chapterIndex = c.getInt(2),
                    chapterTitle = c.getString(3),
                    charStart = c.getInt(4),
                    charEnd = c.getInt(5),
                    selectedText = c.getString(6),
                    colorHex = c.getLong(7),
                    note = c.getString(8),
                    createdAtMs = c.getLong(9),
                )
            }
        }
        return out
    }

    fun addHighlight(hl: EbookHighlight): Long {
        val cv = ContentValues().apply {
            put("book_id", hl.bookId)
            put("chapter_index", hl.chapterIndex)
            put("chapter_title", hl.chapterTitle)
            put("char_start", hl.charStart)
            put("char_end", hl.charEnd)
            put("selected_text", hl.selectedText)
            put("color_hex", hl.colorHex)
            put("note", hl.note)
            put("created_at_ms", hl.createdAtMs)
        }
        return writableDatabase.insert("ebook_highlights", null, cv)
    }

    fun deleteHighlight(id: Long) {
        writableDatabase.delete("ebook_highlights", "id = ?", arrayOf(id.toString()))
    }

    // --- Search History ---

    fun loadSearchHistory(limit: Int = 20): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery(
            "SELECT query FROM ebook_search_history ORDER BY searched_at_ms DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    fun recordSearch(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        val cv = ContentValues().apply {
            put("query", clean)
            put("searched_at_ms", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("ebook_search_history", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun clearSearchHistory() {
        writableDatabase.delete("ebook_search_history", null, null)
    }

    companion object {
        const val DB_NAME = "mikumi_ebooks.db"
        const val DB_VERSION = 1
    }
}
