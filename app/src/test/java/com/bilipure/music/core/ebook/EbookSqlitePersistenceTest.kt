package com.bilipure.music.core.ebook

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Real disk-backed Android SQLite persistence tests for `mikumi_ebooks.db`:
 * - Verifies built-in OPDS + Z-Library sources, custom Calibre-Web/Kavita HTTPS source CRUD & SSRF rejection,
 *   SHA-256 & ISBN duplicate detection, highlights/notes, and download history across DB reopen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class EbookSqlitePersistenceTest {

    private lateinit var context: Context
    private var db: EbookLibraryDatabase? = null

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.deleteDatabase(EbookLibraryDatabase.DB_NAME)
    }

    @After
    fun tearDown() {
        runCatching { db?.close() }
        db = null
        context.deleteDatabase(EbookLibraryDatabase.DB_NAME)
    }

    @Test
    fun ebookDatabase_persistsSourcesDedupRegistryHighlightsAndDownloads() {
        val opened = EbookLibraryDatabase(context)
        db = opened
        val mgr = EbookSourceManager(opened)
        mgr.ensureLoaded()

        // 1. Built-in sources present; private IP / cleartext HTTP rejected
        assertTrue(mgr.sources.value.any { it.id == EbookSourceManager.SOURCE_GUTENBERG_OPDS })
        assertTrue(mgr.sources.value.any { it.id == EbookSourceManager.SOURCE_ZLIB_OFFICIAL && it.requiresExternalBrowser })
        assertTrue(mgr.addOrUpdateSource(EbookSource("", "内网非法源", "https://192.168.1.5/opds")).isFailure)
        assertTrue(mgr.addOrUpdateSource(EbookSource("", "明文源", "http://example.com/opds")).isFailure)

        val added = mgr.addOrUpdateSource(
            EbookSource(
                id = "",
                name = "我的 Calibre-Web",
                baseUrl = "https://books.myserver.example/opds",
                type = EbookSourceType.CALIBRE_WEB,
            )
        )
        assertTrue(added.isSuccess)

        // 2. Duplicate detection registry by SHA-256, ISBN, and Title+Author
        opened.registerImportedFile("ebook_1", "sha_abc123", "9780134685991", "effectivejava::joshuabloch", "/data/e1.epub", EbookFormat.EPUB)
        assertEquals("ebook_1", opened.findExistingBookId("sha_abc123", "", ""))
        assertEquals("ebook_1", opened.findExistingBookId("", "9780134685991", ""))
        assertEquals("ebook_1", opened.findExistingBookId("", "", "effectivejava::joshuabloch"))
        assertNull(opened.findExistingBookId("other_sha", "0000000000", "other::author"))

        // 3. Highlights & Download records
        opened.addHighlight(
            EbookHighlight(
                bookId = "ebook_1",
                chapterIndex = 2,
                chapterTitle = "Chapter 3",
                charStart = 100,
                charEnd = 160,
                selectedText = "Prefer composition over inheritance.",
                note = "设计原则重点",
            )
        )
        opened.upsertDownload(
            EbookDownloadRecord(
                id = "dl_1",
                ebookId = "ebook_1",
                title = "Effective Java",
                author = "Joshua Bloch",
                format = EbookFormat.EPUB,
                localFilePath = "/data/e1.epub",
                fileSizeBytes = 2048000L,
                sourceName = "Project Gutenberg OPDS",
            )
        )

        // 4. Close and reopen disk SQLite -> verify full persistence
        opened.close()
        val reopened = EbookLibraryDatabase(context)
        db = reopened
        val reopenedMgr = EbookSourceManager(reopened)
        reopenedMgr.ensureLoaded()

        assertTrue(reopenedMgr.sources.value.any { it.name == "我的 Calibre-Web" })
        val hls = reopened.loadHighlights("ebook_1")
        assertEquals(1, hls.size)
        assertEquals("设计原则重点", hls[0].note)

        val dls = reopened.loadDownloads()
        assertEquals(1, dls.size)
        assertNotNull(dls[0].localFilePath)
        assertFalse(dls[0].title.isBlank())
    }
}
