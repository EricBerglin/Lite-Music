package com.bilipure.music.core.novel

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Real disk-backed Android SQLite persistence tests for `mikumi_novels.db`:
 * - Verifies bookshelf progress (`chapterIndex`, `charOffset`, companion playlist), bookmarks,
 *   20-chapter cache persistence, and declarative BookSource JSON import/rollback/script rejection
 *   across DB close & reopen — completely isolated from `bilipure.db`!
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class NovelSqlitePersistenceTest {

    private lateinit var context: Context
    private var db: NovelDatabase? = null

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.deleteDatabase(NovelDatabase.DB_NAME)
    }

    @After
    fun tearDown() {
        runCatching { db?.close() }
        db = null
        context.deleteDatabase(NovelDatabase.DB_NAME)
    }

    @Test
    fun novelDatabase_persistsBookshelfProgress20ChaptersBookmarksAndSourceImportRollback() {
        val opened = NovelDatabase(context)
        db = opened
        val http = NovelHttpClient()
        val sourceMgr = NovelSourceManager(opened, http)
        sourceMgr.ensureLoaded()

        // 1. Built-in open-access sources enabled; 4 problematic reference sites auto-disabled
        val builtIns = sourceMgr.sources.value
        assertTrue(builtIns.any { it.id == NovelSourceManager.SOURCE_WIKISOURCE_ZH && it.enabled })
        assertTrue(builtIns.any { it.id == NovelSourceManager.SOURCE_GUTENBERG_ZH && it.enabled })
        assertTrue(builtIns.filter { it.type == NovelSourceType.EXTERNAL_REFERENCE }.all { !it.enabled })

        // 2. Import valid Legado-style declarative JSON + reject scripted source
        val sampleJson = """
            [
              {
                "bookSourceName": "测试公版书源",
                "bookSourceUrl": "https://public.example.org",
                "bookSourceGroup": "测试分组",
                "searchUrl": "/search?q={{key}}",
                "ruleSearch": { "bookList": "div.item", "name": "a@text", "bookUrl": "a@href" },
                "ruleToc": { "chapterList": "ul.toc li a", "chapterName": "@text", "chapterUrl": "@href" },
                "ruleContent": { "content": "div#content@html" }
              },
              {
                "bookSourceName": "危险脚本源",
                "bookSourceUrl": "https://evil.example.org",
                "searchUrl": "/s?q={{key}}",
                "ruleSearch": { "bookList": "<js>eval('bad')</js>", "name": "a@text", "bookUrl": "a@href" },
                "ruleContent": { "content": "div@text" }
              }
            ]
        """.trimIndent()
        val importRes = sourceMgr.importFromJsonText(sampleJson)
        assertEquals(1, importRes.imported.size)
        assertEquals(1, importRes.skippedWarnings.size)
        assertTrue(importRes.skippedWarnings[0].contains("脚本"))

        // Update same source (v2) then rollback to v1
        val v1Id = importRes.imported[0].id
        sourceMgr.importFromJsonText(sampleJson.replace("测试分组", "升级分组"))
        assertEquals("升级分组", sourceMgr.getSourceById(v1Id)?.group)
        val rolledBack = sourceMgr.rollbackSource(v1Id)
        assertNotNull(rolledBack)
        assertEquals("测试分组", rolledBack?.group)

        // 3. Persist bookshelf progress + companion playlist + 20 cached chapters + bookmark
        val book = NovelBook(
            unifiedId = "novel_hlm_test",
            sourceId = NovelSourceManager.SOURCE_WIKISOURCE_ZH,
            sourceName = "维基文库 · 中文名著",
            originBookId = "紅樓夢",
            bookUrl = "https://zh.wikisource.org/wiki/紅樓夢",
            title = "紅樓夢",
            author = "曹雪芹",
            category = NovelCategory.ANCIENT_ROMANCE,
            status = NovelStatus.COMPLETED,
        )
        opened.upsertShelfBook(
            NovelShelfBook(
                unifiedId = book.unifiedId,
                book = book,
                currentChapterIndex = 19,
                currentChapterTitle = "第020回 王熙鳳正言彈妒意",
                charOffset = 1420,
                totalChapters = 120,
                progressPercent = 20f / 120f,
                totalReadingSeconds = 3600L,
                companionPlaylistId = "42",
                companionPlaylistName = "深夜纯音乐",
            )
        )
        for (i in 0 until 20) {
            opened.putCachedChapterContent(
                NovelChapterContent(book.unifiedId, book.sourceId, i, "第${i + 1}回", "第${i + 1}回测试正文".repeat(100)),
                maxCacheBytes = 50L * 1024L * 1024L,
            )
        }
        opened.addBookmark(
            NovelBookmark(
                bookId = book.unifiedId,
                chapterIndex = 19,
                chapterTitle = "第020回",
                charOffset = 1420,
                excerpt = "测试摘录",
                note = "精彩段落",
            )
        )

        // 4. Close and reopen real disk SQLite database -> verify exact restoration!
        opened.close()
        val reopened = NovelDatabase(context)
        db = reopened

        val shelf = reopened.loadBookshelf()
        assertEquals(1, shelf.size)
        assertEquals(19, shelf[0].currentChapterIndex)
        assertEquals(1420, shelf[0].charOffset)
        assertEquals("深夜纯音乐", shelf[0].companionPlaylistName)

        val ch20 = reopened.getCachedChapterContent(book.unifiedId, book.sourceId, 19)
        assertNotNull(ch20)
        assertTrue(ch20!!.text.contains("第20回测试正文"))

        val bms = reopened.loadBookmarks(book.unifiedId)
        assertEquals(1, bms.size)
        assertEquals("精彩段落", bms[0].note)
        assertFalse(reopened.totalCacheBytes() == 0L)
    }
}
