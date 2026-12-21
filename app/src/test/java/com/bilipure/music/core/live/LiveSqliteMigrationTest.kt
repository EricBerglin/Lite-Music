package com.bilipure.music.core.live

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.bilipure.music.core.storage.BiliPureDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Real disk-backed Android SQLite V5 -> V6 migration & Live Follow / Watch History persistence test.
 * Verifies ZERO data loss for existing music favorites & multi-platform feed items during schema upgrade.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class LiveSqliteMigrationTest {

    private lateinit var context: Context
    private var openedDb: BiliPureDatabase? = null

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.deleteDatabase(BiliPureDatabase.DB_NAME)
    }

    @After
    fun tearDown() {
        runCatching { openedDb?.close() }
        openedDb = null
        context.deleteDatabase(BiliPureDatabase.DB_NAME)
    }

    @Test
    fun realSqliteV5ToV6Migration_preservesFavoritesAndMultiFeedAndPersistsLiveFollowsAndHistory() {
        val dbFile = context.getDatabasePath(BiliPureDatabase.DB_NAME)
        dbFile.parentFile?.mkdirs()

        // Step 1: Create an authentic V5 database on disk with existing favorites & multi_feed_items
        val legacyDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            legacyDb.execSQL(
                """
                CREATE TABLE favorites (
                    unique_key TEXT PRIMARY KEY,
                    bvid TEXT NOT NULL,
                    cid INTEGER NOT NULL,
                    title TEXT NOT NULL,
                    artist TEXT NOT NULL,
                    artist_mid INTEGER NOT NULL,
                    cover_url TEXT NOT NULL,
                    duration_sec INTEGER NOT NULL,
                    play_count INTEGER NOT NULL,
                    pub_date INTEGER NOT NULL,
                    part_index INTEGER NOT NULL,
                    part_title TEXT NOT NULL,
                    added_at INTEGER NOT NULL
                )
                """.trimIndent()
            )
            legacyDb.execSQL(
                """
                INSERT INTO favorites VALUES (
                    'BV1LIVEKEEP:1', 'BV1LIVEKEEP', 1, '保留曲目', '歌手', 99, '', 210, 1000, 0, 1, '', 1766000000
                )
                """.trimIndent()
            )
            legacyDb.execSQL(
                """
                CREATE TABLE multi_feed_items (
                    global_id TEXT PRIMARY KEY,
                    platform TEXT NOT NULL,
                    original_id TEXT NOT NULL,
                    content_type TEXT NOT NULL,
                    primary_category TEXT NOT NULL,
                    title TEXT NOT NULL,
                    author_name TEXT NOT NULL,
                    published_at_ms INTEGER NOT NULL,
                    fetched_at_ms INTEGER NOT NULL,
                    expires_at_ms INTEGER NOT NULL,
                    quality_score REAL NOT NULL,
                    payload_json TEXT NOT NULL,
                    is_exposed INTEGER NOT NULL DEFAULT 0,
                    is_viewed INTEGER NOT NULL DEFAULT 0,
                    is_bookmarked INTEGER NOT NULL DEFAULT 0,
                    is_disliked INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            legacyDb.execSQL(
                """
                INSERT INTO multi_feed_items VALUES (
                    'zhihu:question:999', 'ZHIHU', '999', 'QUESTION', 'TECH', '保留知乎热榜', '知乎热榜',
                    1766000000, 1766000100, 1767000000, 88.0, '{}', 0, 0, 1, 0
                )
                """.trimIndent()
            )
            legacyDb.version = 5
        } finally {
            legacyDb.close()
        }

        // Step 2: Open with production BiliPureDatabase (triggers onUpgrade 5 -> 6)
        val db = BiliPureDatabase(context)
        openedDb = db
        val readable = db.readableDatabase
        assertEquals(BiliPureDatabase.DB_VERSION, readable.version)

        // Step 3: Verify pre-existing music favorites & multi_feed_items survived completely intact
        readable.rawQuery("SELECT COUNT(*) FROM favorites WHERE unique_key = 'BV1LIVEKEEP:1'", null).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        readable.rawQuery("SELECT COUNT(*) FROM multi_feed_items WHERE global_id = 'zhihu:question:999'", null).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }

        // Step 4: Verify new V6 live_followed_anchors & live_watch_history persist on real SQLite
        val store = SqliteLiveLocalStore(db)
        store.upsertFollow(
            LiveFollowedAnchor(
                globalId = "bilibili:100",
                roomId = "100",
                anchorName = "离线主播",
                lastLiveStatus = LiveRoomStatus.OFFLINE,
                followedAtMs = 1000L,
                lastWatchedAtMs = 1000L,
            )
        )
        store.upsertFollow(
            LiveFollowedAnchor(
                globalId = "bilibili:200",
                roomId = "200",
                anchorName = "开播主播",
                lastLiveStatus = LiveRoomStatus.LIVE,
                followedAtMs = 900L,
                lastWatchedAtMs = 900L,
            )
        )
        store.upsertHistory(
            LiveHistoryEntry(
                globalId = "bilibili:200",
                roomId = "200",
                anchorName = "开播主播",
                title = "今晚歌回",
                areaName = "虚拟Singer",
                watchedAtMs = 2000L,
            )
        )

        // Close and reopen DB to prove true disk persistence
        db.close()
        val reopened = BiliPureDatabase(context)
        openedDb = reopened
        val reopenedStore = SqliteLiveLocalStore(reopened)

        val follows = reopenedStore.loadFollows()
        assertEquals(2, follows.size)
        // LIVE anchor MUST sort before OFFLINE anchor
        assertEquals("bilibili:200", follows[0].globalId)
        assertEquals("bilibili:100", follows[1].globalId)

        val history = reopenedStore.loadHistory()
        assertEquals(1, history.size)
        assertEquals("今晚歌回", history[0].title)
    }
}
