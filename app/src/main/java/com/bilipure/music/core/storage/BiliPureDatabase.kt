package com.bilipure.music.core.storage

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.bilipure.music.domain.model.Playlist
import com.bilipure.music.domain.model.Track

data class OfflineRecord(
    val track: Track,
    val filePath: String,
    val qualityLabel: String,
    val fileSizeBytes: Long,
    val downloadedAt: Long,
)

/**
 * Local SQLite persistence for Liked Songs, Play History, Local Playlists,
 * Offline Audio Cache metadata, and Local Taste Profile keywords.
 */
class BiliPureDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE favorites (
                unique_key TEXT PRIMARY KEY,
                bvid TEXT NOT NULL,
                cid INTEGER NOT NULL,
                aid INTEGER NOT NULL,
                title TEXT NOT NULL,
                clean_title TEXT NOT NULL,
                artist TEXT NOT NULL,
                artist_mid INTEGER NOT NULL,
                cover_url TEXT NOT NULL,
                duration_sec INTEGER NOT NULL,
                page_index INTEGER NOT NULL,
                page_title TEXT NOT NULL,
                total_pages INTEGER NOT NULL,
                quality_tags TEXT NOT NULL,
                play_count INTEGER NOT NULL,
                added_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE history (
                unique_key TEXT PRIMARY KEY,
                bvid TEXT NOT NULL,
                cid INTEGER NOT NULL,
                aid INTEGER NOT NULL,
                title TEXT NOT NULL,
                clean_title TEXT NOT NULL,
                artist TEXT NOT NULL,
                artist_mid INTEGER NOT NULL,
                cover_url TEXT NOT NULL,
                duration_sec INTEGER NOT NULL,
                page_index INTEGER NOT NULL,
                page_title TEXT NOT NULL,
                total_pages INTEGER NOT NULL,
                quality_tags TEXT NOT NULL,
                play_count INTEGER NOT NULL,
                played_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE playlists (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                description TEXT NOT NULL,
                cover_url TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                is_bili_synced INTEGER NOT NULL DEFAULT 0,
                bili_media_id INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE playlist_tracks (
                playlist_id INTEGER NOT NULL,
                unique_key TEXT NOT NULL,
                bvid TEXT NOT NULL,
                cid INTEGER NOT NULL,
                aid INTEGER NOT NULL,
                title TEXT NOT NULL,
                clean_title TEXT NOT NULL,
                artist TEXT NOT NULL,
                artist_mid INTEGER NOT NULL,
                cover_url TEXT NOT NULL,
                duration_sec INTEGER NOT NULL,
                page_index INTEGER NOT NULL,
                page_title TEXT NOT NULL,
                total_pages INTEGER NOT NULL,
                quality_tags TEXT NOT NULL,
                play_count INTEGER NOT NULL,
                added_at INTEGER NOT NULL,
                PRIMARY KEY (playlist_id, unique_key)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE offline_tracks (
                unique_key TEXT PRIMARY KEY,
                bvid TEXT NOT NULL,
                cid INTEGER NOT NULL,
                aid INTEGER NOT NULL,
                title TEXT NOT NULL,
                clean_title TEXT NOT NULL,
                artist TEXT NOT NULL,
                artist_mid INTEGER NOT NULL,
                cover_url TEXT NOT NULL,
                duration_sec INTEGER NOT NULL,
                page_index INTEGER NOT NULL,
                page_title TEXT NOT NULL,
                total_pages INTEGER NOT NULL,
                quality_tags TEXT NOT NULL,
                play_count INTEGER NOT NULL,
                file_path TEXT NOT NULL,
                quality_label TEXT NOT NULL,
                file_size INTEGER NOT NULL,
                downloaded_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE taste_signals (
                token TEXT PRIMARY KEY,
                weight REAL NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    // --- Favorites ---

    fun getFavorites(): List<Track> {
        val list = mutableListOf<Track>()
        readableDatabase.rawQuery("SELECT * FROM favorites ORDER BY added_at DESC", null).use { c ->
            while (c.moveToNext()) list += c.toTrack("added_at")
        }
        return list
    }

    fun upsertFavorite(track: Track) {
        val now = System.currentTimeMillis()
        writableDatabase.insertWithOnConflict(
            "favorites",
            null,
            track.toContentValues("added_at", now),
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun removeFavorite(uniqueKey: String) {
        writableDatabase.delete("favorites", "unique_key = ?", arrayOf(uniqueKey))
    }

    // --- History ---

    fun getHistory(limit: Int = 120): List<Track> {
        val list = mutableListOf<Track>()
        readableDatabase.rawQuery(
            "SELECT * FROM history ORDER BY played_at DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) list += c.toTrack("played_at")
        }
        return list
    }

    fun recordHistory(track: Track) {
        val now = System.currentTimeMillis()
        writableDatabase.insertWithOnConflict(
            "history",
            null,
            track.toContentValues("played_at", now),
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun clearHistory() {
        writableDatabase.delete("history", null, null)
    }

    // --- Playlists ---

    fun getPlaylists(): List<Playlist> {
        val list = mutableListOf<Playlist>()
        val sql = """
            SELECT p.*,
                   (SELECT COUNT(*) FROM playlist_tracks pt WHERE pt.playlist_id = p.id) AS track_count,
                   (SELECT pt.cover_url FROM playlist_tracks pt WHERE pt.playlist_id = p.id AND pt.cover_url != '' ORDER BY pt.added_at DESC LIMIT 1) AS first_track_cover
            FROM playlists p
            ORDER BY p.created_at DESC
        """.trimIndent()
        readableDatabase.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                val storedCover = c.getString(c.getColumnIndexOrThrow("cover_url")).orEmpty()
                val firstTrackCover = c.getString(c.getColumnIndexOrThrow("first_track_cover")).orEmpty()
                list += Playlist(
                    id = c.getLong(c.getColumnIndexOrThrow("id")),
                    name = c.getString(c.getColumnIndexOrThrow("name")),
                    description = c.getString(c.getColumnIndexOrThrow("description")),
                    coverUrl = firstTrackCover.ifBlank { storedCover },
                    trackCount = c.getInt(c.getColumnIndexOrThrow("track_count")),
                    createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
                    isBiliSynced = c.getInt(c.getColumnIndexOrThrow("is_bili_synced")) == 1,
                    biliMediaId = c.getLong(c.getColumnIndexOrThrow("bili_media_id")),
                )
            }
        }
        return list
    }

    fun createPlaylist(
        name: String,
        description: String = "",
        coverUrl: String = "",
        isBiliSynced: Boolean = false,
        biliMediaId: Long = 0L,
    ): Long {
        val values = ContentValues().apply {
            put("name", name.trim())
            put("description", description.trim())
            put("cover_url", coverUrl)
            put("created_at", System.currentTimeMillis())
            put("is_bili_synced", if (isBiliSynced) 1 else 0)
            put("bili_media_id", biliMediaId)
        }
        return writableDatabase.insert("playlists", null, values)
    }

    fun renamePlaylist(playlistId: Long, newName: String, newDesc: String = "") {
        val values = ContentValues().apply {
            put("name", newName.trim())
            put("description", newDesc.trim())
        }
        writableDatabase.update("playlists", values, "id = ?", arrayOf(playlistId.toString()))
    }

    fun deletePlaylist(playlistId: Long) {
        writableDatabase.delete("playlist_tracks", "playlist_id = ?", arrayOf(playlistId.toString()))
        writableDatabase.delete("playlists", "id = ?", arrayOf(playlistId.toString()))
    }

    fun getPlaylistTracks(playlistId: Long): List<Track> {
        val list = mutableListOf<Track>()
        readableDatabase.rawQuery(
            "SELECT * FROM playlist_tracks WHERE playlist_id = ? ORDER BY added_at DESC",
            arrayOf(playlistId.toString()),
        ).use { c ->
            while (c.moveToNext()) list += c.toTrack("added_at")
        }
        return list
    }

    fun addTrackToPlaylist(playlistId: Long, track: Track) {
        val now = System.currentTimeMillis()
        val cv = track.toContentValues("added_at", now).apply {
            put("playlist_id", playlistId)
        }
        writableDatabase.insertWithOnConflict("playlist_tracks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        if (track.coverUrl.isNotBlank()) {
            writableDatabase.execSQL(
                "UPDATE playlists SET cover_url = ? WHERE id = ? AND (cover_url IS NULL OR cover_url = '')",
                arrayOf<Any>(track.coverUrl, playlistId),
            )
        }
    }

    fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val baseTime = System.currentTimeMillis()
            tracks.forEachIndexed { index, track ->
                val cv = track.toContentValues("added_at", baseTime - index).apply {
                    put("playlist_id", playlistId)
                }
                db.insertWithOnConflict("playlist_tracks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            val firstCover = tracks.firstOrNull { it.coverUrl.isNotBlank() }?.coverUrl
            if (!firstCover.isNullOrBlank()) {
                db.execSQL(
                    "UPDATE playlists SET cover_url = ? WHERE id = ? AND (cover_url IS NULL OR cover_url = '')",
                    arrayOf<Any>(firstCover, playlistId),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, uniqueKey: String) {
        writableDatabase.delete(
            "playlist_tracks",
            "playlist_id = ? AND unique_key = ?",
            arrayOf(playlistId.toString(), uniqueKey),
        )
    }

    // --- Offline Tracks ---

    fun getOfflineRecords(): List<OfflineRecord> {
        val list = mutableListOf<OfflineRecord>()
        readableDatabase.rawQuery("SELECT * FROM offline_tracks ORDER BY downloaded_at DESC", null).use { c ->
            while (c.moveToNext()) {
                list += OfflineRecord(
                    track = c.toTrack("downloaded_at"),
                    filePath = c.getString(c.getColumnIndexOrThrow("file_path")),
                    qualityLabel = c.getString(c.getColumnIndexOrThrow("quality_label")),
                    fileSizeBytes = c.getLong(c.getColumnIndexOrThrow("file_size")),
                    downloadedAt = c.getLong(c.getColumnIndexOrThrow("downloaded_at")),
                )
            }
        }
        return list
    }

    fun upsertOfflineRecord(record: OfflineRecord) {
        val cv = record.track.toContentValues("downloaded_at", record.downloadedAt).apply {
            put("file_path", record.filePath)
            put("quality_label", record.qualityLabel)
            put("file_size", record.fileSizeBytes)
        }
        writableDatabase.insertWithOnConflict("offline_tracks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun removeOfflineRecord(uniqueKey: String) {
        writableDatabase.delete("offline_tracks", "unique_key = ?", arrayOf(uniqueKey))
    }

    fun clearOfflineRecords() {
        writableDatabase.delete("offline_tracks", null, null)
    }

    // --- Local Taste Profile ---

    fun bumpTasteTokens(tokens: List<String>, delta: Double) {
        if (tokens.isEmpty()) return
        val now = System.currentTimeMillis()
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (token in tokens) {
                db.execSQL(
                    """
                    INSERT INTO taste_signals (token, weight, updated_at)
                    VALUES (?, ?, ?)
                    ON CONFLICT(token) DO UPDATE SET
                        weight = MIN(100.0, weight + excluded.weight),
                        updated_at = excluded.updated_at
                    """.trimIndent(),
                    arrayOf<Any>(token, delta, now),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getTopTasteWeights(limit: Int = 80): Map<String, Double> {
        val map = LinkedHashMap<String, Double>()
        readableDatabase.rawQuery(
            "SELECT token, weight FROM taste_signals ORDER BY weight DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                map[c.getString(0)] = c.getDouble(1)
            }
        }
        return map
    }

    // --- Mapping helpers ---

    private fun Track.toContentValues(timeCol: String, timestamp: Long): ContentValues = ContentValues().apply {
        put("unique_key", uniqueKey)
        put("bvid", bvid)
        put("cid", cid)
        put("aid", aid)
        put("title", title)
        put("clean_title", cleanTitle)
        put("artist", artist)
        put("artist_mid", artistMid)
        put("cover_url", coverUrl)
        put("duration_sec", durationSec)
        put("page_index", pageIndex)
        put("page_title", pageTitle)
        put("total_pages", totalPages)
        put("quality_tags", qualityTags.joinToString("|"))
        put("play_count", playCount)
        put(timeCol, timestamp)
    }

    private fun Cursor.toTrack(timeCol: String): Track {
        val rawTags = getString(getColumnIndexOrThrow("quality_tags")).orEmpty()
        return Track(
            bvid = getString(getColumnIndexOrThrow("bvid")),
            cid = getLong(getColumnIndexOrThrow("cid")),
            aid = getLong(getColumnIndexOrThrow("aid")),
            title = getString(getColumnIndexOrThrow("title")),
            cleanTitle = getString(getColumnIndexOrThrow("clean_title")),
            artist = getString(getColumnIndexOrThrow("artist")),
            artistMid = getLong(getColumnIndexOrThrow("artist_mid")),
            coverUrl = getString(getColumnIndexOrThrow("cover_url")),
            durationSec = getInt(getColumnIndexOrThrow("duration_sec")),
            pageIndex = getInt(getColumnIndexOrThrow("page_index")),
            pageTitle = getString(getColumnIndexOrThrow("page_title")),
            totalPages = getInt(getColumnIndexOrThrow("total_pages")),
            qualityTags = if (rawTags.isBlank()) emptyList() else rawTags.split("|"),
            playCount = getLong(getColumnIndexOrThrow("play_count")),
            addedAt = getLong(getColumnIndexOrThrow(timeCol)),
        )
    }

    companion object {
        private const val DB_NAME = "bilipure_music.db"
        private const val DB_VERSION = 1
    }
}
