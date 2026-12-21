package com.bilipure.music.core.browser

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Dedicated, physically isolated SQLite database (`mikumiku_browser.db`) for MikuMiku Browser.
 * Completely independent from `bilipure.db`, `mikumi_novel.db`, and `mikumi_ebook.db`:
 * clearing browser data can NEVER wipe user playlists, Bilibili favorites, novels, or ebooks.
 */
class BrowserDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION,
) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS browser_tabs (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                url TEXT NOT NULL,
                is_desktop INTEGER NOT NULL DEFAULT 0,
                scroll_y INTEGER NOT NULL DEFAULT 0,
                favicon_url TEXT NOT NULL DEFAULT '',
                thumbnail_path TEXT NOT NULL DEFAULT '',
                sort_order INTEGER NOT NULL DEFAULT 0,
                is_active INTEGER NOT NULL DEFAULT 0,
                created_at_ms INTEGER NOT NULL,
                last_active_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS browser_bookmarks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                url TEXT NOT NULL UNIQUE,
                folder TEXT NOT NULL DEFAULT '默认收藏',
                created_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS browser_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                url TEXT NOT NULL UNIQUE,
                host TEXT NOT NULL,
                visited_at_ms INTEGER NOT NULL,
                visit_count INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_browser_history_time ON browser_history(visited_at_ms DESC)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS browser_quick_dials (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                url TEXT NOT NULL UNIQUE,
                sort_order INTEGER NOT NULL DEFAULT 0,
                icon_color_hex TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS browser_downloads (
                id TEXT PRIMARY KEY,
                url TEXT NOT NULL,
                file_name TEXT NOT NULL,
                mime_type TEXT NOT NULL,
                save_path TEXT NOT NULL,
                source_host TEXT NOT NULL,
                total_bytes INTEGER NOT NULL DEFAULT -1,
                downloaded_bytes INTEGER NOT NULL DEFAULT 0,
                status TEXT NOT NULL,
                supports_resume INTEGER NOT NULL DEFAULT 0,
                error_message TEXT NOT NULL DEFAULT '',
                created_at_ms INTEGER NOT NULL,
                updated_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS browser_site_settings (
                host TEXT PRIMARY KEY,
                adblock_whitelisted INTEGER NOT NULL DEFAULT 0,
                desktop_override INTEGER NOT NULL DEFAULT -1,
                popups_override INTEGER NOT NULL DEFAULT -1,
                js_enabled INTEGER NOT NULL DEFAULT 1,
                camera_perm TEXT NOT NULL DEFAULT 'ask',
                mic_perm TEXT NOT NULL DEFAULT 'ask',
                location_perm TEXT NOT NULL DEFAULT 'ask',
                updated_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        seedDefaultQuickDials(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    private fun seedDefaultQuickDials(db: SQLiteDatabase) {
        val defaults = listOf(
            Triple("必应", "https://cn.bing.com/", "#00809D"),
            Triple("知乎", "https://www.zhihu.com/", "#0066FF"),
            Triple("Bilibili", "https://m.bilibili.com/", "#FB7299"),
            Triple("GitHub", "https://github.com/", "#24292F"),
            Triple("维基百科", "https://zh.wikipedia.org/", "#4B5563"),
            Triple("Z-Library", "https://z-lib.by/", "#3B82F6"),
        )
        defaults.forEachIndexed { idx, (title, url, hex) ->
            val cv = ContentValues().apply {
                put("title", title)
                put("url", url)
                put("sort_order", idx)
                put("icon_color_hex", hex)
            }
            db.insertWithOnConflict("browser_quick_dials", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    // --- Session Tabs (never saves incognito tabs!) ---

    fun saveSessionTabs(tabs: List<BrowserTab>, activeTabId: String?) {
        val normalTabs = tabs.filterNot { it.isIncognito }
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("browser_tabs", null, null)
            normalTabs.forEachIndexed { idx, tab ->
                val cv = ContentValues().apply {
                    put("id", tab.id)
                    put("title", tab.title)
                    put("url", tab.url)
                    put("is_desktop", if (tab.isDesktopMode) 1 else 0)
                    put("scroll_y", tab.scrollY)
                    put("favicon_url", tab.faviconUrl)
                    put("thumbnail_path", tab.thumbnailPath)
                    put("sort_order", idx)
                    put("is_active", if (tab.id == activeTabId) 1 else 0)
                    put("created_at_ms", tab.createdAtMs)
                    put("last_active_at_ms", tab.lastActiveAtMs)
                }
                db.insert("browser_tabs", null, cv)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadSessionTabs(): Pair<List<BrowserTab>, String?> {
        val tabs = mutableListOf<BrowserTab>()
        var activeId: String? = null
        readableDatabase.rawQuery(
            "SELECT id, title, url, is_desktop, scroll_y, favicon_url, thumbnail_path, is_active, created_at_ms, last_active_at_ms FROM browser_tabs ORDER BY sort_order ASC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val url = c.getString(2)
                val tab = BrowserTab(
                    id = id,
                    title = c.getString(1),
                    url = url,
                    isIncognito = false,
                    isDesktopMode = c.getInt(3) == 1,
                    scrollY = c.getInt(4),
                    faviconUrl = c.getString(5),
                    thumbnailPath = c.getString(6),
                    securityState = BrowserUrlHandler.securityStateForUrl(url),
                    createdAtMs = c.getLong(8),
                    lastActiveAtMs = c.getLong(9),
                )
                tabs += tab
                if (c.getInt(7) == 1) activeId = id
            }
        }
        return tabs to (activeId ?: tabs.firstOrNull()?.id)
    }

    // --- Bookmarks ---

    fun upsertBookmark(title: String, url: String, folder: String = "默认收藏"): Boolean {
        val cleanUrl = url.trim()
        if (!BrowserUrlHandler.isSafeWebUrl(cleanUrl)) return false
        val cv = ContentValues().apply {
            put("title", title.trim().ifBlank { BrowserUrlHandler.extractHost(cleanUrl).ifBlank { cleanUrl } })
            put("url", cleanUrl)
            put("folder", folder.trim().ifBlank { "默认收藏" })
            put("created_at_ms", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("browser_bookmarks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        return true
    }

    fun removeBookmarkByUrl(url: String) {
        writableDatabase.delete("browser_bookmarks", "url = ?", arrayOf(url.trim()))
    }

    fun removeBookmarkById(id: Long) {
        writableDatabase.delete("browser_bookmarks", "id = ?", arrayOf(id.toString()))
    }

    fun isBookmarked(url: String): Boolean {
        if (url.isBlank()) return false
        readableDatabase.rawQuery("SELECT 1 FROM browser_bookmarks WHERE url = ? LIMIT 1", arrayOf(url.trim())).use {
            return it.moveToFirst()
        }
    }

    fun listBookmarks(query: String = ""): List<BrowserBookmark> {
        val q = query.trim()
        val sql = if (q.isBlank()) {
            "SELECT id, title, url, folder, created_at_ms FROM browser_bookmarks ORDER BY created_at_ms DESC"
        } else {
            "SELECT id, title, url, folder, created_at_ms FROM browser_bookmarks WHERE title LIKE ? OR url LIKE ? ORDER BY created_at_ms DESC"
        }
        val args = if (q.isBlank()) null else arrayOf("%$q%", "%$q%")
        val out = mutableListOf<BrowserBookmark>()
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                out += BrowserBookmark(
                    id = c.getLong(0),
                    title = c.getString(1),
                    url = c.getString(2),
                    folder = c.getString(3),
                    createdAtMs = c.getLong(4),
                )
            }
        }
        return out
    }

    // --- History ---

    fun recordHistory(title: String, url: String, nowMs: Long = System.currentTimeMillis()) {
        val cleanUrl = url.trim()
        if (!BrowserUrlHandler.isSafeWebUrl(cleanUrl)) return
        val host = BrowserUrlHandler.extractHost(cleanUrl)
        val cleanTitle = title.trim().ifBlank { host.ifBlank { cleanUrl } }
        val db = writableDatabase
        var existingCount = 0
        db.rawQuery("SELECT visit_count FROM browser_history WHERE url = ? LIMIT 1", arrayOf(cleanUrl)).use { c ->
            if (c.moveToFirst()) existingCount = c.getInt(0)
        }
        val cv = ContentValues().apply {
            put("title", cleanTitle)
            put("url", cleanUrl)
            put("host", host)
            put("visited_at_ms", nowMs)
            put("visit_count", existingCount + 1)
        }
        db.insertWithOnConflict("browser_history", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        // Cap total history rows at 2000 for fast lookup & low storage
        db.execSQL(
            "DELETE FROM browser_history WHERE id NOT IN (SELECT id FROM browser_history ORDER BY visited_at_ms DESC LIMIT 2000)"
        )
    }

    fun listHistory(query: String = "", limit: Int = 200): List<BrowserHistoryEntry> {
        val q = query.trim()
        val sql = if (q.isBlank()) {
            "SELECT id, title, url, host, visited_at_ms, visit_count FROM browser_history ORDER BY visited_at_ms DESC LIMIT ?"
        } else {
            "SELECT id, title, url, host, visited_at_ms, visit_count FROM browser_history WHERE title LIKE ? OR url LIKE ? OR host LIKE ? ORDER BY visited_at_ms DESC LIMIT ?"
        }
        val args = if (q.isBlank()) arrayOf(limit.toString()) else arrayOf("%$q%", "%$q%", "%$q%", limit.toString())
        val out = mutableListOf<BrowserHistoryEntry>()
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                out += BrowserHistoryEntry(
                    id = c.getLong(0),
                    title = c.getString(1),
                    url = c.getString(2),
                    host = c.getString(3),
                    visitedAtMs = c.getLong(4),
                    visitCount = c.getInt(5),
                )
            }
        }
        return out
    }

    fun deleteHistoryItem(id: Long) {
        writableDatabase.delete("browser_history", "id = ?", arrayOf(id.toString()))
    }

    fun clearAllHistory() {
        writableDatabase.delete("browser_history", null, null)
    }

    // --- Quick Dials ---

    fun listQuickDials(): List<BrowserQuickDial> {
        val out = mutableListOf<BrowserQuickDial>()
        readableDatabase.rawQuery(
            "SELECT id, title, url, sort_order, icon_color_hex FROM browser_quick_dials ORDER BY sort_order ASC, id ASC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out += BrowserQuickDial(
                    id = c.getLong(0),
                    title = c.getString(1),
                    url = c.getString(2),
                    sortOrder = c.getInt(3),
                    iconColorHex = c.getString(4),
                )
            }
        }
        return out
    }

    fun upsertQuickDial(title: String, url: String, id: Long = 0L, iconColorHex: String = ""): Boolean {
        val cleanUrl = url.trim().let {
            if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
        }
        if (!BrowserUrlHandler.isSafeWebUrl(cleanUrl)) return false
        val cleanTitle = title.trim().ifBlank { BrowserUrlHandler.extractHost(cleanUrl).ifBlank { "快捷网址" } }
        val db = writableDatabase
        if (id > 0L) {
            val cv = ContentValues().apply {
                put("title", cleanTitle)
                put("url", cleanUrl)
                if (iconColorHex.isNotBlank()) put("icon_color_hex", iconColorHex)
            }
            db.update("browser_quick_dials", cv, "id = ?", arrayOf(id.toString()))
        } else {
            val maxOrder = db.rawQuery("SELECT COALESCE(MAX(sort_order), -1) FROM browser_quick_dials", null).use { c ->
                if (c.moveToFirst()) c.getInt(0) else -1
            }
            val cv = ContentValues().apply {
                put("title", cleanTitle)
                put("url", cleanUrl)
                put("sort_order", maxOrder + 1)
                put("icon_color_hex", iconColorHex)
            }
            db.insertWithOnConflict("browser_quick_dials", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
        return true
    }

    fun deleteQuickDial(id: Long) {
        writableDatabase.delete("browser_quick_dials", "id = ?", arrayOf(id.toString()))
    }

    fun reorderQuickDials(orderedIds: List<Long>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            orderedIds.forEachIndexed { idx, id ->
                val cv = ContentValues().apply { put("sort_order", idx) }
                db.update("browser_quick_dials", cv, "id = ?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // --- Downloads ---

    fun upsertDownload(item: BrowserDownloadItem) {
        val cv = ContentValues().apply {
            put("id", item.id)
            put("url", item.url)
            put("file_name", item.fileName)
            put("mime_type", item.mimeType)
            put("save_path", item.savePath)
            put("source_host", item.sourceHost)
            put("total_bytes", item.totalBytes)
            put("downloaded_bytes", item.downloadedBytes)
            put("status", item.status.id)
            put("supports_resume", if (item.supportsResume) 1 else 0)
            put("error_message", item.errorMessage)
            put("created_at_ms", item.createdAtMs)
            put("updated_at_ms", item.updatedAtMs)
        }
        writableDatabase.insertWithOnConflict("browser_downloads", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listDownloads(): List<BrowserDownloadItem> {
        val out = mutableListOf<BrowserDownloadItem>()
        readableDatabase.rawQuery(
            "SELECT id, url, file_name, mime_type, save_path, source_host, total_bytes, downloaded_bytes, status, supports_resume, error_message, created_at_ms, updated_at_ms FROM browser_downloads ORDER BY created_at_ms DESC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val rawStatus = BrowserDownloadStatus.fromId(c.getString(8))
                // Downloads that were mid-flight when process died resume as PAUSED
                val safeStatus = if (rawStatus == BrowserDownloadStatus.DOWNLOADING || rawStatus == BrowserDownloadStatus.QUEUED) {
                    BrowserDownloadStatus.PAUSED
                } else {
                    rawStatus
                }
                out += BrowserDownloadItem(
                    id = c.getString(0),
                    url = c.getString(1),
                    fileName = c.getString(2),
                    mimeType = c.getString(3),
                    savePath = c.getString(4),
                    sourceHost = c.getString(5),
                    totalBytes = c.getLong(6),
                    downloadedBytes = c.getLong(7),
                    status = safeStatus,
                    supportsResume = c.getInt(9) == 1,
                    errorMessage = c.getString(10),
                    createdAtMs = c.getLong(11),
                    updatedAtMs = c.getLong(12),
                )
            }
        }
        return out
    }

    fun deleteDownload(id: String) {
        writableDatabase.delete("browser_downloads", "id = ?", arrayOf(id))
    }

    // --- Per-Site Settings & Permissions ---

    fun getSiteSetting(host: String): BrowserSiteSetting {
        val clean = host.trim().lowercase().removePrefix("www.")
        if (clean.isBlank()) return BrowserSiteSetting(host = "")
        readableDatabase.rawQuery(
            "SELECT host, adblock_whitelisted, desktop_override, popups_override, js_enabled, camera_perm, mic_perm, location_perm, updated_at_ms FROM browser_site_settings WHERE host = ? LIMIT 1",
            arrayOf(clean),
        ).use { c ->
            if (c.moveToFirst()) {
                return BrowserSiteSetting(
                    host = c.getString(0),
                    adBlockWhitelisted = c.getInt(1) == 1,
                    desktopModeOverride = when (c.getInt(2)) {
                        1 -> true
                        0 -> false
                        else -> null
                    },
                    blockPopupsOverride = when (c.getInt(3)) {
                        1 -> true
                        0 -> false
                        else -> null
                    },
                    jsEnabled = c.getInt(4) == 1,
                    cameraPermission = SitePermissionDecision.fromId(c.getString(5)),
                    micPermission = SitePermissionDecision.fromId(c.getString(6)),
                    locationPermission = SitePermissionDecision.fromId(c.getString(7)),
                    updatedAtMs = c.getLong(8),
                )
            }
        }
        return BrowserSiteSetting(host = clean)
    }

    fun upsertSiteSetting(setting: BrowserSiteSetting) {
        val clean = setting.host.trim().lowercase().removePrefix("www.")
        if (clean.isBlank()) return
        val cv = ContentValues().apply {
            put("host", clean)
            put("adblock_whitelisted", if (setting.adBlockWhitelisted) 1 else 0)
            put("desktop_override", when (setting.desktopModeOverride) {
                true -> 1
                false -> 0
                null -> -1
            })
            put("popups_override", when (setting.blockPopupsOverride) {
                true -> 1
                false -> 0
                null -> -1
            })
            put("js_enabled", if (setting.jsEnabled) 1 else 0)
            put("camera_perm", setting.cameraPermission.id)
            put("mic_perm", setting.micPermission.id)
            put("location_perm", setting.locationPermission.id)
            put("updated_at_ms", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("browser_site_settings", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listAllSiteSettings(): List<BrowserSiteSetting> {
        val out = mutableListOf<BrowserSiteSetting>()
        readableDatabase.rawQuery(
            "SELECT host, adblock_whitelisted, desktop_override, popups_override, js_enabled, camera_perm, mic_perm, location_perm, updated_at_ms FROM browser_site_settings ORDER BY updated_at_ms DESC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out += BrowserSiteSetting(
                    host = c.getString(0),
                    adBlockWhitelisted = c.getInt(1) == 1,
                    desktopModeOverride = when (c.getInt(2)) {
                        1 -> true
                        0 -> false
                        else -> null
                    },
                    blockPopupsOverride = when (c.getInt(3)) {
                        1 -> true
                        0 -> false
                        else -> null
                    },
                    jsEnabled = c.getInt(4) == 1,
                    cameraPermission = SitePermissionDecision.fromId(c.getString(5)),
                    micPermission = SitePermissionDecision.fromId(c.getString(6)),
                    locationPermission = SitePermissionDecision.fromId(c.getString(7)),
                    updatedAtMs = c.getLong(8),
                )
            }
        }
        return out
    }

    fun deleteSiteSetting(host: String) {
        val clean = host.trim().lowercase().removePrefix("www.")
        writableDatabase.delete("browser_site_settings", "host = ?", arrayOf(clean))
    }

    fun clearAllSiteSettings() {
        writableDatabase.delete("browser_site_settings", null, null)
    }

    companion object {
        private const val DB_NAME = "mikumiku_browser.db"
        private const val DB_VERSION = 1
    }
}
