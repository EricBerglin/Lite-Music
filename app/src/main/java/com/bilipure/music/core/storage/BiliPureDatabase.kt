package com.bilipure.music.core.storage

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.bilipure.music.core.recommend.ExposureRecord
import com.bilipure.music.core.recommend.InterestDelta
import com.bilipure.music.core.recommend.InterestFeature
import com.bilipure.music.core.recommend.RecContentType
import com.bilipure.music.core.recommend.RecommendationConfig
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

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        // Enable Write-Ahead Logging for non-blocking concurrent reads & background writes (100% lossless)
        runCatching { db.enableWriteAheadLogging() }
        runCatching { db.execSQL("PRAGMA synchronous = NORMAL") }
        runCatching { db.execSQL("PRAGMA temp_store = MEMORY") }
        runCatching { db.execSQL("PRAGMA cache_size = -8000") }
    }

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
        createRecommendationTables(db)
        createMusicRecV3Tables(db)
        createContentReserveV4Tables(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createRecommendationTables(db)
        }
        if (oldVersion < 3) {
            createMusicRecV3Tables(db)
        }
        if (oldVersion < 4) {
            createContentReserveV4Tables(db)
        }
    }

    private fun createContentReserveV4Tables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS content_reserve_pool (
                account_id INTEGER NOT NULL DEFAULT 0,
                pool_key TEXT NOT NULL,
                content_type TEXT NOT NULL,
                platform TEXT NOT NULL DEFAULT 'bilibili',
                category TEXT NOT NULL DEFAULT '',
                content_id TEXT NOT NULL,
                secondary_id TEXT NOT NULL DEFAULT '',
                normalized_title TEXT NOT NULL DEFAULT '',
                title TEXT NOT NULL DEFAULT '',
                author TEXT NOT NULL DEFAULT '',
                author_mid INTEGER NOT NULL DEFAULT 0,
                cover_url TEXT NOT NULL DEFAULT '',
                payload_json TEXT NOT NULL,
                score REAL NOT NULL DEFAULT 0.0,
                source TEXT NOT NULL DEFAULT '',
                taste_version INTEGER NOT NULL DEFAULT 0,
                ingested_at INTEGER NOT NULL,
                last_shown_at INTEGER NOT NULL DEFAULT 0,
                exposed INTEGER NOT NULL DEFAULT 0,
                viewed INTEGER NOT NULL DEFAULT 0,
                consumed INTEGER NOT NULL DEFAULT 0,
                expires_at INTEGER NOT NULL,
                PRIMARY KEY (account_id, pool_key, content_id)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_reserve_fetch ON content_reserve_pool(account_id, pool_key, consumed, exposed, expires_at, score DESC, ingested_at DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_reserve_expires ON content_reserve_pool(expires_at)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_reserve_secondary ON content_reserve_pool(account_id, content_type, secondary_id)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_reserve_norm_title ON content_reserve_pool(account_id, content_type, normalized_title)"
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS content_reserve_meta (
                account_id INTEGER NOT NULL DEFAULT 0,
                pool_key TEXT NOT NULL,
                last_visited_at INTEGER NOT NULL DEFAULT 0,
                visit_count INTEGER NOT NULL DEFAULT 0,
                last_refilled_at INTEGER NOT NULL DEFAULT 0,
                next_page_cursor INTEGER NOT NULL DEFAULT 1,
                next_offset_cursor TEXT NOT NULL DEFAULT '',
                taste_version INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (account_id, pool_key)
            )
            """.trimIndent()
        )
    }

    private fun createMusicRecV3Tables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS music_taste_profile (
                dimension TEXT NOT NULL,
                feature_key TEXT NOT NULL,
                weight REAL NOT NULL,
                sample_count INTEGER NOT NULL DEFAULT 1,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY (dimension, feature_key)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS music_behavior_events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                bvid TEXT NOT NULL,
                canonical_key TEXT NOT NULL,
                artist_key TEXT NOT NULL,
                behavior_type TEXT NOT NULL,
                delta REAL NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_music_behavior_bvid_time ON music_behavior_events(bvid, created_at DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_music_behavior_artist_time ON music_behavior_events(artist_key, created_at DESC)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS daily_recommendation_cache (
                day_key TEXT PRIMARY KEY,
                tracks_json TEXT NOT NULL,
                generated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS daily_recommendation_history (
                canonical_key TEXT PRIMARY KEY,
                bvid TEXT NOT NULL,
                shown_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_daily_rec_hist_time ON daily_recommendation_history(shown_at DESC)")
    }

    private fun createRecommendationTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS rec_exposures (
                content_type TEXT NOT NULL,
                content_id TEXT NOT NULL,
                secondary_id TEXT NOT NULL DEFAULT '',
                norm_title TEXT NOT NULL DEFAULT '',
                title_simhash INTEGER NOT NULL DEFAULT 0,
                author_mid INTEGER NOT NULL DEFAULT 0,
                category TEXT NOT NULL DEFAULT '',
                cover_key TEXT NOT NULL DEFAULT '',
                duration_sec INTEGER NOT NULL DEFAULT 0,
                first_exposed_at INTEGER NOT NULL,
                last_exposed_at INTEGER NOT NULL,
                exposure_count INTEGER NOT NULL DEFAULT 0,
                click_count INTEGER NOT NULL DEFAULT 0,
                dwell_ms INTEGER NOT NULL DEFAULT 0,
                watch_completion REAL NOT NULL DEFAULT 0.0,
                liked INTEGER NOT NULL DEFAULT 0,
                favorited INTEGER NOT NULL DEFAULT 0,
                disliked INTEGER NOT NULL DEFAULT 0,
                commented INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (content_type, content_id)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_rec_exp_type_last ON rec_exposures(content_type, last_exposed_at DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_rec_exp_type_secondary ON rec_exposures(content_type, secondary_id)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_rec_exp_type_author ON rec_exposures(content_type, author_mid)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_rec_exp_type_simhash ON rec_exposures(content_type, title_simhash)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_rec_exp_type_disliked ON rec_exposures(content_type, disliked)"
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS rec_interest_profile (
                dimension TEXT NOT NULL,
                feature_key TEXT NOT NULL,
                score REAL NOT NULL,
                event_count INTEGER NOT NULL DEFAULT 1,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY (dimension, feature_key)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_rec_interest_dim_score ON rec_interest_profile(dimension, score DESC)"
        )
    }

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

    // --- Recommendation Exposures & Local Interest Profile (v2) ---

    fun loadRecExposures(
        type: RecContentType,
        limit: Int = RecommendationConfig.MAX_RECORDS_PER_TYPE,
    ): List<ExposureRecord> {
        val list = ArrayList<ExposureRecord>()
        readableDatabase.rawQuery(
            """
            SELECT content_type, content_id, secondary_id, norm_title, title_simhash,
                   author_mid, category, cover_key, duration_sec,
                   first_exposed_at, last_exposed_at, exposure_count, click_count,
                   dwell_ms, watch_completion, liked, favorited, disliked, commented
            FROM rec_exposures
            WHERE content_type = ?
            ORDER BY disliked DESC, last_exposed_at DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(type.id, limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                list += ExposureRecord(
                    contentType = RecContentType.fromId(c.getString(0)),
                    contentId = c.getString(1),
                    secondaryId = c.getString(2),
                    normTitle = c.getString(3),
                    titleSimHash = c.getLong(4),
                    authorMid = c.getLong(5),
                    category = c.getString(6),
                    coverKey = c.getString(7),
                    durationSec = c.getInt(8),
                    firstExposedAt = c.getLong(9),
                    lastExposedAt = c.getLong(10),
                    exposureCount = c.getInt(11),
                    clickCount = c.getInt(12),
                    dwellMs = c.getLong(13),
                    watchCompletion = c.getFloat(14),
                    liked = c.getInt(15) == 1,
                    favorited = c.getInt(16) == 1,
                    disliked = c.getInt(17) == 1,
                    commented = c.getInt(18) == 1,
                )
            }
        }
        return list
    }

    fun upsertRecExposuresBatch(records: List<ExposureRecord>) {
        if (records.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (r in records) {
                val cv = ContentValues().apply {
                    put("content_type", r.contentType.id)
                    put("content_id", r.contentId)
                    put("secondary_id", r.secondaryId)
                    put("norm_title", r.normTitle)
                    put("title_simhash", r.titleSimHash)
                    put("author_mid", r.authorMid)
                    put("category", r.category)
                    put("cover_key", r.coverKey)
                    put("duration_sec", r.durationSec)
                    put("first_exposed_at", r.firstExposedAt)
                    put("last_exposed_at", r.lastExposedAt)
                    put("exposure_count", r.exposureCount)
                    put("click_count", r.clickCount)
                    put("dwell_ms", r.dwellMs)
                    put("watch_completion", r.watchCompletion)
                    put("liked", if (r.liked) 1 else 0)
                    put("favorited", if (r.favorited) 1 else 0)
                    put("disliked", if (r.disliked) 1 else 0)
                    put("commented", if (r.commented) 1 else 0)
                }
                db.insertWithOnConflict("rec_exposures", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun pruneRecExposures(
        type: RecContentType,
        keepLimit: Int = RecommendationConfig.MAX_RECORDS_PER_TYPE,
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            // Preserve all explicitly disliked items permanently; trim oldest non-disliked rows beyond keepLimit
            db.execSQL(
                """
                DELETE FROM rec_exposures
                WHERE content_type = ?
                  AND disliked = 0
                  AND content_id NOT IN (
                      SELECT content_id FROM rec_exposures
                      WHERE content_type = ? AND disliked = 0
                      ORDER BY last_exposed_at DESC
                      LIMIT ?
                  )
                """.trimIndent(),
                arrayOf<Any>(type.id, type.id, keepLimit),
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadRecInterestFeatures(): List<InterestFeature> {
        val list = ArrayList<InterestFeature>()
        readableDatabase.rawQuery(
            "SELECT dimension, feature_key, score, event_count, updated_at FROM rec_interest_profile",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                list += InterestFeature(
                    dimension = c.getString(0),
                    featureKey = c.getString(1),
                    score = c.getDouble(2),
                    eventCount = c.getInt(3),
                    updatedAt = c.getLong(4),
                )
            }
        }
        return list
    }

    fun applyRecInterestDeltasBatch(deltas: List<InterestDelta>) {
        if (deltas.isEmpty()) return
        val db = writableDatabase
        val maxAbs = RecommendationConfig.MAX_INTEREST_SCORE_ABS
        db.beginTransaction()
        try {
            for (d in deltas) {
                db.execSQL(
                    """
                    INSERT INTO rec_interest_profile (dimension, feature_key, score, event_count, updated_at)
                    VALUES (?, ?, ?, 1, ?)
                    ON CONFLICT(dimension, feature_key) DO UPDATE SET
                        score = MAX(?, MIN(?, score + excluded.score)),
                        event_count = event_count + 1,
                        updated_at = excluded.updated_at
                    """.trimIndent(),
                    arrayOf<Any>(d.dimension, d.featureKey, d.delta, d.timestampMs, -maxAbs, maxAbs),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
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

    // =========================================================================
    // Music Taste Profile, Listening Behavior & Daily 24 Cache (v3)
    // =========================================================================

    fun replaceMusicTasteProfile(rows: List<Triple<String, String, Pair<Double, Int>>>, nowMs: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("music_taste_profile", null, null)
            for ((dim, key, meta) in rows) {
                val cv = ContentValues().apply {
                    put("dimension", dim)
                    put("feature_key", key)
                    put("weight", meta.first)
                    put("sample_count", meta.second)
                    put("updated_at", nowMs)
                }
                db.insertWithOnConflict("music_taste_profile", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadMusicTasteProfile(): List<Triple<String, String, Pair<Double, Int>>> {
        val out = mutableListOf<Triple<String, String, Pair<Double, Int>>>()
        readableDatabase.rawQuery(
            "SELECT dimension, feature_key, weight, sample_count FROM music_taste_profile",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out += Triple(
                    c.getString(0),
                    c.getString(1),
                    c.getDouble(2) to c.getInt(3),
                )
            }
        }
        return out
    }

    fun insertMusicBehaviorEvent(
        bvid: String,
        canonicalKey: String,
        artistKey: String,
        behaviorType: String,
        delta: Double,
        createdAtMs: Long,
    ) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("bvid", bvid)
            put("canonical_key", canonicalKey)
            put("artist_key", artistKey)
            put("behavior_type", behaviorType)
            put("delta", delta)
            put("created_at", createdAtMs)
        }
        db.insert("music_behavior_events", null, cv)
    }

    fun loadRecentMusicBehaviorEvents(cutoffMs: Long, limit: Int = 3000): List<MusicBehaviorRow> {
        val out = mutableListOf<MusicBehaviorRow>()
        readableDatabase.rawQuery(
            "SELECT bvid, canonical_key, artist_key, behavior_type, delta, created_at FROM music_behavior_events WHERE created_at >= ? ORDER BY created_at DESC LIMIT ?",
            arrayOf(cutoffMs.toString(), limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out += MusicBehaviorRow(
                    bvid = c.getString(0),
                    canonicalKey = c.getString(1),
                    artistKey = c.getString(2),
                    behaviorType = c.getString(3),
                    delta = c.getDouble(4),
                    createdAtMs = c.getLong(5),
                )
            }
        }
        return out
    }

    fun pruneOldMusicBehaviorEvents(cutoffMs: Long) {
        writableDatabase.delete("music_behavior_events", "created_at < ?", arrayOf(cutoffMs.toString()))
    }

    fun saveDailyRecommendationCache(dayKey: String, tracksJson: String, generatedAtMs: Long) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("day_key", dayKey)
            put("tracks_json", tracksJson)
            put("generated_at", generatedAtMs)
        }
        db.insertWithOnConflict("daily_recommendation_cache", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        // Keep only the latest 14 days of daily cache snapshots
        db.execSQL(
            "DELETE FROM daily_recommendation_cache WHERE day_key NOT IN (SELECT day_key FROM daily_recommendation_cache ORDER BY generated_at DESC LIMIT 14)"
        )
    }

    fun loadDailyRecommendationCache(dayKey: String): Pair<String, Long>? {
        readableDatabase.rawQuery(
            "SELECT tracks_json, generated_at FROM daily_recommendation_cache WHERE day_key = ? LIMIT 1",
            arrayOf(dayKey),
        ).use { c ->
            if (c.moveToFirst()) return c.getString(0) to c.getLong(1)
        }
        return null
    }

    fun loadLatestValidDailyCache(): Triple<String, String, Long>? {
        readableDatabase.rawQuery(
            "SELECT day_key, tracks_json, generated_at FROM daily_recommendation_cache ORDER BY generated_at DESC LIMIT 1",
            null,
        ).use { c ->
            if (c.moveToFirst()) return Triple(c.getString(0), c.getString(1), c.getLong(2))
        }
        return null
    }

    fun recordDailyRecommendationHistory(entries: List<Pair<String, String>>, shownAtMs: Long) {
        if (entries.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cutoff = shownAtMs - 14L * 86_400_000L
            db.delete("daily_recommendation_history", "shown_at < ?", arrayOf(cutoff.toString()))
            for ((canonical, bvid) in entries) {
                if (canonical.isBlank()) continue
                val cv = ContentValues().apply {
                    put("canonical_key", canonical)
                    put("bvid", bvid)
                    put("shown_at", shownAtMs)
                }
                db.insertWithOnConflict("daily_recommendation_history", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadRecentDailyHistory(cutoffMs: Long): Pair<Set<String>, Set<String>> {
        val canonicals = linkedSetOf<String>()
        val bvids = linkedSetOf<String>()
        readableDatabase.rawQuery(
            "SELECT canonical_key, bvid FROM daily_recommendation_history WHERE shown_at >= ?",
            arrayOf(cutoffMs.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                canonicals += c.getString(0)
                bvids += c.getString(1)
            }
        }
        return canonicals to bvids
    }

    // --- V4 Smart Content Reserve Pool (Account-Isolated, Transactional) ---

    fun upsertReserveRows(rows: List<ReservePoolRow>, maxCapPerPool: Int = 260) {
        if (rows.isEmpty()) return
        val db = writableDatabase
        val touchedPools = linkedSetOf<Pair<Long, String>>()
        db.beginTransaction()
        try {
            for (row in rows) {
                if (row.contentId.isBlank() || row.payloadJson.isBlank()) continue
                val cv = ContentValues().apply {
                    put("account_id", row.accountId)
                    put("pool_key", row.poolKey)
                    put("content_type", row.contentType)
                    put("platform", row.platform)
                    put("category", row.category)
                    put("content_id", row.contentId)
                    put("secondary_id", row.secondaryId)
                    put("normalized_title", row.normalizedTitle)
                    put("title", row.title)
                    put("author", row.author)
                    put("author_mid", row.authorMid)
                    put("cover_url", row.coverUrl)
                    put("payload_json", row.payloadJson)
                    put("score", row.score)
                    put("source", row.source)
                    put("taste_version", row.tasteVersion)
                    put("ingested_at", row.ingestedAtMs)
                    put("last_shown_at", row.lastShownAtMs)
                    put("exposed", if (row.exposed) 1 else 0)
                    put("viewed", if (row.viewed) 1 else 0)
                    put("consumed", if (row.consumed) 1 else 0)
                    put("expires_at", row.expiresAtMs)
                }
                // Preserve existing consumed/exposed state if already stored; insert fresh rows cleanly
                val inserted = db.insertWithOnConflict(
                    "content_reserve_pool",
                    null,
                    cv,
                    SQLiteDatabase.CONFLICT_IGNORE,
                )
                if (inserted == -1L) {
                    val upd = ContentValues().apply {
                        put("score", row.score)
                        put("taste_version", row.tasteVersion)
                        put("expires_at", row.expiresAtMs)
                        if (row.payloadJson.length > 2) put("payload_json", row.payloadJson)
                    }
                    db.update(
                        "content_reserve_pool",
                        upd,
                        "account_id = ? AND pool_key = ? AND content_id = ? AND consumed = 0",
                        arrayOf(row.accountId.toString(), row.poolKey, row.contentId),
                    )
                }
                touchedPools += row.accountId to row.poolKey
            }
            for ((accId, pKey) in touchedPools) {
                db.execSQL(
                    """
                    DELETE FROM content_reserve_pool
                    WHERE account_id = ? AND pool_key = ? AND content_id NOT IN (
                        SELECT content_id FROM content_reserve_pool
                        WHERE account_id = ? AND pool_key = ?
                        ORDER BY consumed ASC, exposed ASC, score DESC, ingested_at DESC
                        LIMIT ?
                    )
                    """.trimIndent(),
                    arrayOf(accId.toString(), pKey, accId.toString(), pKey, maxCapPerPool.coerceAtLeast(30).toString()),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun queryReserveRows(
        accountId: Long,
        poolKey: String,
        onlyUnconsumed: Boolean,
        onlyUnexposed: Boolean,
        nowMs: Long,
        limit: Int = 120,
    ): List<ReservePoolRow> {
        val where = StringBuilder("account_id = ? AND pool_key = ? AND expires_at > ?")
        val args = mutableListOf(accountId.toString(), poolKey, nowMs.toString())
        if (onlyUnconsumed) where.append(" AND consumed = 0")
        if (onlyUnexposed) where.append(" AND exposed = 0")
        val list = mutableListOf<ReservePoolRow>()
        readableDatabase.rawQuery(
            """
            SELECT account_id, pool_key, content_type, platform, category, content_id,
                   secondary_id, normalized_title, title, author, author_mid, cover_url,
                   payload_json, score, source, taste_version, ingested_at, last_shown_at,
                   exposed, viewed, consumed, expires_at
            FROM content_reserve_pool
            WHERE $where
            ORDER BY consumed ASC, exposed ASC, last_shown_at ASC, score DESC, ingested_at DESC
            LIMIT ?
            """.trimIndent(),
            (args + limit.coerceAtLeast(1).toString()).toTypedArray(),
        ).use { c ->
            while (c.moveToNext()) {
                list += ReservePoolRow(
                    accountId = c.getLong(0),
                    poolKey = c.getString(1),
                    contentType = c.getString(2),
                    platform = c.getString(3),
                    category = c.getString(4),
                    contentId = c.getString(5),
                    secondaryId = c.getString(6),
                    normalizedTitle = c.getString(7),
                    title = c.getString(8),
                    author = c.getString(9),
                    authorMid = c.getLong(10),
                    coverUrl = c.getString(11),
                    payloadJson = c.getString(12),
                    score = c.getDouble(13),
                    source = c.getString(14),
                    tasteVersion = c.getLong(15),
                    ingestedAtMs = c.getLong(16),
                    lastShownAtMs = c.getLong(17),
                    exposed = c.getInt(18) != 0,
                    viewed = c.getInt(19) != 0,
                    consumed = c.getInt(20) != 0,
                    expiresAtMs = c.getLong(21),
                )
            }
        }
        return list
    }

    /**
     * Atomically marks [contentIds] as consumed + sets `last_shown_at` inside a SQLite transaction,
     * returning only IDs that were newly claimed (prevents concurrent refreshes consuming the same batch!).
     */
    fun claimReserveRowsAtomic(
        accountId: Long,
        poolKey: String,
        contentIds: List<String>,
        shownAtMs: Long,
        allowAlreadyConsumed: Boolean = false,
    ): Set<String> {
        if (contentIds.isEmpty()) return emptySet()
        val claimed = linkedSetOf<String>()
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (cid in contentIds) {
                val cv = ContentValues().apply {
                    put("consumed", 1)
                    put("last_shown_at", shownAtMs)
                }
                val where = if (allowAlreadyConsumed) {
                    "account_id = ? AND pool_key = ? AND content_id = ?"
                } else {
                    "account_id = ? AND pool_key = ? AND content_id = ? AND consumed = 0"
                }
                val updated = db.update(
                    "content_reserve_pool",
                    cv,
                    where,
                    arrayOf(accountId.toString(), poolKey, cid),
                )
                if (updated > 0) claimed += cid
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return claimed
    }

    fun markReserveExposed(accountId: Long, contentType: String, contentId: String, viewed: Boolean = false) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("exposed", 1)
            if (viewed) put("viewed", 1)
        }
        db.update(
            "content_reserve_pool",
            cv,
            "account_id = ? AND content_type = ? AND content_id = ?",
            arrayOf(accountId.toString(), contentType, contentId),
        )
    }

    fun removeReserveByKeys(
        accountId: Long,
        poolKey: String?,
        contentType: String?,
        contentIds: Collection<String> = emptyList(),
        secondaryIds: Collection<String> = emptyList(),
        normalizedTitles: Collection<String> = emptyList(),
    ): Int {
        val db = writableDatabase
        var removed = 0
        db.beginTransaction()
        try {
            val baseWhere = StringBuilder("account_id = ?")
            val baseArgs = mutableListOf(accountId.toString())
            if (!poolKey.isNullOrBlank()) {
                baseWhere.append(" AND pool_key = ?")
                baseArgs += poolKey
            }
            if (!contentType.isNullOrBlank()) {
                baseWhere.append(" AND content_type = ?")
                baseArgs += contentType
            }
            for (cid in contentIds) {
                if (cid.isBlank()) continue
                removed += db.delete("content_reserve_pool", "$baseWhere AND content_id = ?", (baseArgs + cid).toTypedArray())
            }
            for (sid in secondaryIds) {
                if (sid.isBlank()) continue
                removed += db.delete("content_reserve_pool", "$baseWhere AND secondary_id = ?", (baseArgs + sid).toTypedArray())
            }
            for (nt in normalizedTitles) {
                if (nt.length < 2) continue
                removed += db.delete("content_reserve_pool", "$baseWhere AND normalized_title = ?", (baseArgs + nt).toTypedArray())
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return removed
    }

    fun deleteReserveForPool(accountId: Long, poolKey: String) {
        writableDatabase.delete(
            "content_reserve_pool",
            "account_id = ? AND pool_key = ?",
            arrayOf(accountId.toString(), poolKey),
        )
    }

    fun countAvailableReserve(accountId: Long, poolKey: String, nowMs: Long): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM content_reserve_pool WHERE account_id = ? AND pool_key = ? AND consumed = 0 AND exposed = 0 AND expires_at > ?",
            arrayOf(accountId.toString(), poolKey, nowMs.toString()),
        ).use { c ->
            if (c.moveToFirst()) return c.getInt(0)
        }
        return 0
    }

    fun countAllValidReserveByPool(accountId: Long, nowMs: Long): Map<String, Int> {
        val map = linkedMapOf<String, Int>()
        readableDatabase.rawQuery(
            "SELECT pool_key, COUNT(*) FROM content_reserve_pool WHERE account_id = ? AND consumed = 0 AND exposed = 0 AND expires_at > ? GROUP BY pool_key",
            arrayOf(accountId.toString(), nowMs.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                map[c.getString(0)] = c.getInt(1)
            }
        }
        return map
    }

    fun pruneExpiredReserve(nowMs: Long): Int {
        val db = writableDatabase
        val expiredDeleted = db.delete("content_reserve_pool", "expires_at <= ?", arrayOf(nowMs.toString()))
        // Also prune consumed items older than 7 days to keep DB lean
        val oldConsumedCutoff = nowMs - 7L * 86_400_000L
        val oldConsumedDeleted = db.delete(
            "content_reserve_pool",
            "consumed = 1 AND last_shown_at > 0 AND last_shown_at < ?",
            arrayOf(oldConsumedCutoff.toString()),
        )
        return expiredDeleted + oldConsumedDeleted
    }

    fun estimateReserveStorageBytes(): Long {
        readableDatabase.rawQuery(
            "SELECT COALESCE(SUM(LENGTH(payload_json) + LENGTH(title) + LENGTH(author) + LENGTH(cover_url) + 128), 0) FROM content_reserve_pool",
            null,
        ).use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        return 0L
    }

    fun clearAllReserveTables() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("content_reserve_pool", null, null)
            db.delete("content_reserve_meta", null, null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getReserveMeta(accountId: Long, poolKey: String): ReservePoolMeta {
        readableDatabase.rawQuery(
            """
            SELECT last_visited_at, visit_count, last_refilled_at, next_page_cursor, next_offset_cursor, taste_version
            FROM content_reserve_meta
            WHERE account_id = ? AND pool_key = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(accountId.toString(), poolKey),
        ).use { c ->
            if (c.moveToFirst()) {
                return ReservePoolMeta(
                    accountId = accountId,
                    poolKey = poolKey,
                    lastVisitedAtMs = c.getLong(0),
                    visitCount = c.getInt(1),
                    lastRefilledAtMs = c.getLong(2),
                    nextPageCursor = c.getInt(3).coerceAtLeast(1),
                    nextOffsetCursor = c.getString(4).orEmpty(),
                    tasteVersion = c.getLong(5),
                )
            }
        }
        return ReservePoolMeta(accountId = accountId, poolKey = poolKey)
    }

    fun upsertReserveMeta(meta: ReservePoolMeta) {
        val cv = ContentValues().apply {
            put("account_id", meta.accountId)
            put("pool_key", meta.poolKey)
            put("last_visited_at", meta.lastVisitedAtMs)
            put("visit_count", meta.visitCount)
            put("last_refilled_at", meta.lastRefilledAtMs)
            put("next_page_cursor", meta.nextPageCursor.coerceAtLeast(1))
            put("next_offset_cursor", meta.nextOffsetCursor)
            put("taste_version", meta.tasteVersion)
        }
        writableDatabase.insertWithOnConflict("content_reserve_meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun loadAllReserveMeta(accountId: Long): List<ReservePoolMeta> {
        val list = mutableListOf<ReservePoolMeta>()
        readableDatabase.rawQuery(
            """
            SELECT pool_key, last_visited_at, visit_count, last_refilled_at, next_page_cursor, next_offset_cursor, taste_version
            FROM content_reserve_meta
            WHERE account_id = ?
            """.trimIndent(),
            arrayOf(accountId.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                list += ReservePoolMeta(
                    accountId = accountId,
                    poolKey = c.getString(0),
                    lastVisitedAtMs = c.getLong(1),
                    visitCount = c.getInt(2),
                    lastRefilledAtMs = c.getLong(3),
                    nextPageCursor = c.getInt(4).coerceAtLeast(1),
                    nextOffsetCursor = c.getString(5).orEmpty(),
                    tasteVersion = c.getLong(6),
                )
            }
        }
        return list
    }

    companion object {
        private const val DB_NAME = "bilipure_music.db"
        internal const val DB_VERSION = 4
    }
}

data class ReservePoolRow(
    val accountId: Long,
    val poolKey: String,
    val contentType: String,
    val platform: String = "bilibili",
    val category: String = "",
    val contentId: String,
    val secondaryId: String = "",
    val normalizedTitle: String = "",
    val title: String = "",
    val author: String = "",
    val authorMid: Long = 0L,
    val coverUrl: String = "",
    val payloadJson: String,
    val score: Double = 0.0,
    val source: String = "",
    val tasteVersion: Long = 0L,
    val ingestedAtMs: Long = System.currentTimeMillis(),
    val lastShownAtMs: Long = 0L,
    val exposed: Boolean = false,
    val viewed: Boolean = false,
    val consumed: Boolean = false,
    val expiresAtMs: Long,
)

data class ReservePoolMeta(
    val accountId: Long,
    val poolKey: String,
    val lastVisitedAtMs: Long = 0L,
    val visitCount: Int = 0,
    val lastRefilledAtMs: Long = 0L,
    val nextPageCursor: Int = 1,
    val nextOffsetCursor: String = "",
    val tasteVersion: Long = 0L,
)

data class MusicBehaviorRow(
    val bvid: String,
    val canonicalKey: String,
    val artistKey: String,
    val behaviorType: String,
    val delta: Double,
    val createdAtMs: Long,
)
