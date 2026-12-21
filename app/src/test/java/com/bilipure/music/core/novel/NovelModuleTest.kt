package com.bilipure.music.core.novel

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class NovelModuleTest {

    @Test
    fun securityGuard_blocksHttpPrivateIpsAndForbiddenScripts() {
        assertTrue(NovelSecurityGuard.isSafeRemoteUrl("https://zh.wikisource.org/w/api.php", listOf("zh.wikisource.org")))
        assertFalse(NovelSecurityGuard.isSafeRemoteUrl("http://zh.wikisource.org/w/api.php", requireHttps = true))
        assertFalse(NovelSecurityGuard.isSafeRemoteUrl("https://127.0.0.1/secret"))
        assertFalse(NovelSecurityGuard.isSafeRemoteUrl("https://192.168.1.10/rules.json"))
        assertFalse(NovelSecurityGuard.isSafeRemoteUrl("https://10.0.0.5/a"))
        assertFalse(NovelSecurityGuard.isSafeRemoteUrl("https://169.254.169.254/latest/meta-data"))
        assertFalse(NovelSecurityGuard.isSafeRemoteUrl("https://localhost:8080/test"))
        assertFalse(NovelSecurityGuard.isSafeRemoteUrl("https://evil.example.com/x", allowedDomains = listOf("zh.wikisource.org")))

        assertTrue(NovelSecurityGuard.containsForbiddenScript("<js>eval(1)</js>"))
        assertTrue(NovelSecurityGuard.containsForbiddenScript("@js:result.replace('a','b')"))
        assertTrue(NovelSecurityGuard.containsForbiddenScript("java.ajax('https://a.com')"))
        assertFalse(NovelSecurityGuard.containsForbiddenScript("div.content > p@text##广告##"))
    }

    @Test
    fun ruleEngineAndContentParser_extractDeclarativeHtmlJsonAndAssessQuality() {
        val html = """
            <html><body>
              <div class="list">
                <div class="item"><a href="/book/1">《深海余烬》</a><span class="author">作者：远瞳</span></div>
                <div class="item"><a href="/book/2">三体</a><span class="author">刘慈欣</span></div>
              </div>
              <div id="content"><p>第一段正文内容足够长，用来验证段落清洗效果。</p><p>第二段继续推进故事发展，无任何乱码与广告。</p><script>alert(1)</script></div>
            </body></html>
        """.trimIndent()
        val items = NovelRuleEngine.selectElements(html, "https://books.example.com", "class.item")
        assertEquals(2, items.size)
        assertEquals("深海余烬", NovelRuleEngine.extractString(items[0], "tag.a.0@text##[《》]##"))
        assertEquals("https://books.example.com/book/1", NovelRuleEngine.extractString(items[0], "tag.a.0@href", "https://books.example.com"))
        assertEquals("远瞳", NovelRuleEngine.extractString(items[0], "class.author.0@text##作者：##"))

        val rawFrag = NovelRuleEngine.extractStringFromHtml(html, "https://books.example.com", "id.content@html")
        val cleaned = NovelContentParser.cleanHtmlToReadableText(rawFrag)
        assertFalse(cleaned.contains("alert(1)"))
        assertTrue(cleaned.contains("第一段正文内容"))
        assertTrue(cleaned.contains("第二段继续推进"))

        val jsonStr = """{"data":{"books":[{"title":"红楼梦","author":"曹雪芹"}]}}"""
        val arr = NovelRuleEngine.extractJsonArray(jsonStr, "$.data.books")
        assertEquals(1, arr.size)
        assertEquals("红楼梦", NovelRuleEngine.extractJsonString(arr[0], "$.title"))

        // Quality validation catches empty/mojibake and accepts real text
        assertFalse(NovelContentParser.assessContentQuality("太短").isUsable)
        assertFalse(NovelContentParser.assessContentQuality("\uFFFD".repeat(30) + "a".repeat(80)).isUsable)
        assertTrue(NovelContentParser.assessContentQuality("这是一段正常的中文小说章节正文。".repeat(20)).isUsable)
    }

    @Test
    fun deduplicator_fusesTradSimpSameAuthorAndPreservesDifferentAuthors() {
        val wsBook = NovelBook(
            unifiedId = NovelDeduplicator.buildUnifiedId("紅樓夢", "曹雪芹", "ws:1"),
            sourceId = "src_ws",
            sourceName = "维基文库",
            originBookId = "紅樓夢",
            bookUrl = "https://zh.wikisource.org/wiki/紅樓夢",
            title = "紅樓夢",
            author = "曹雪芹",
        )
        val pgBook = NovelBook(
            unifiedId = NovelDeduplicator.buildUnifiedId("红楼梦", "曹雪芹", "pg:24264"),
            sourceId = "src_pg",
            sourceName = "古登堡",
            originBookId = "24264",
            bookUrl = "https://www.gutenberg.org/ebooks/24264",
            title = "红楼梦",
            author = "曹雪芹",
            coverUrl = "https://www.gutenberg.org/cache/epub/24264/cover.jpg",
        )
        val diffAuthorSameTitle = NovelBook(
            unifiedId = NovelDeduplicator.buildUnifiedId("红楼梦", "现代同人作者", "custom:99"),
            sourceId = "src_custom",
            sourceName = "自建源",
            originBookId = "99",
            bookUrl = "https://custom.example/99",
            title = "红楼梦",
            author = "现代同人作者",
        )

        val fused = NovelDeduplicator.fuseBooks(listOf(wsBook, pgBook, diffAuthorSameTitle))
        assertEquals(2, fused.size)
        val classic = fused.first { it.author.contains("曹雪芹") }
        assertEquals(2, classic.totalSourceCount)
        assertTrue(classic.coverUrl.isNotBlank())
        assertTrue(fused.any { it.author == "现代同人作者" })
    }

    @Test
    fun searchEngine_streamsFastSourceWhileIsolatingTimeoutSource() = runBlocking {
        val fastSource = NovelBookSource(id = "fast", name = "快速源", baseUrl = "https://fast.example", timeoutMs = 4_000L)
        val slowSource = NovelBookSource(id = "slow", name = "超时源", baseUrl = "https://slow.example", timeoutMs = 4_000L)
        val health = NovelSourceHealthManager()

        val engine = NovelSearchEngine(
            adapterResolver = { src ->
                object : NovelSourceAdapter {
                    override suspend fun search(source: NovelBookSource, query: String, page: Int): List<NovelBook> {
                        if (source.id == "slow") {
                            delay(250L)
                            throw java.io.IOException("模拟源超时")
                        }
                        delay(20L)
                        return listOf(
                            NovelBook("u1", source.id, source.name, "1", "https://fast.example/1", "三国演义", "罗贯中")
                        )
                    }
                    override suspend fun explore(source: NovelBookSource, category: NovelCategory?, page: Int) = emptyList<NovelBook>()
                    override suspend fun fetchDetail(source: NovelBookSource, book: NovelBook) = book
                    override suspend fun fetchChapters(source: NovelBookSource, book: NovelBook) = emptyList<NovelChapter>()
                    override suspend fun fetchChapterContent(source: NovelBookSource, book: NovelBook, chapter: NovelChapter) =
                        NovelChapterContent(book.unifiedId, source.id, 0, "", "")
                    override suspend fun checkHealth(source: NovelBookSource) = NovelSourceCheckResult(source.id, true, 10, "ok")
                }
            },
            healthManager = health,
            maxConcurrency = 4,
        )

        val emissions = engine.searchStreaming("三国", listOf(fastSource, slowSource)).toList()
        assertEquals(2, emissions.size)
        // First emission arrives immediately from fast source BEFORE slow source finishes!
        assertEquals(1, emissions[0].completedSources)
        assertEquals(1, emissions[0].results.size)
        assertEquals("三国演义", emissions[0].results[0].title)
        // Final emission preserves fast results and records isolated slow error
        assertEquals(2, emissions[1].completedSources)
        assertEquals(1, emissions[1].results.size)
        assertTrue(emissions[1].sourceErrors.containsKey("超时源"))
    }

    @Test
    fun sourceSelector_matchesChaptersByNumberAndTitleAndFlagsLowConfidence() {
        val targetToc = listOf(
            NovelChapter("b", "s2", 0, "序章", "u0"),
            NovelChapter("b", "s2", 1, "第1回 甄士隐梦幻识通灵", "u1"),
            NovelChapter("b", "s2", 2, "第2回 贾夫人仙逝扬州城", "u2"),
            NovelChapter("b", "s2", 3, "第3回 贾雨村夤缘复旧职", "u3"),
        )
        // Chinese numeral + Traditional title matches Arabic numeral + Simplified title accurately at index 2 (NOT index 1!)
        val match = NovelSourceSelector.matchChapterOnSwitch(
            currentChapterTitle = "第二回 賈夫人仙逝揚州城",
            prevChapterTitle = "第一回 甄士隱夢幻識通靈",
            nextChapterTitle = "第三回 賈雨村夤緣復舊職",
            targetChapters = targetToc,
        )
        assertNotNull(match)
        assertEquals(2, match!!.targetChapterIndex)
        assertFalse(match.needsUserConfirmation)

        // Completely unrelated title triggers confirmation flag (never blind index!)
        val uncertain = NovelSourceSelector.matchChapterOnSwitch(
            currentChapterTitle = "番外特别篇 未知故事",
            prevChapterTitle = null,
            nextChapterTitle = null,
            targetChapters = targetToc,
        )
        assertTrue(uncertain == null || uncertain.needsUserConfirmation)
    }

    @Test
    fun paginator_preservesExactReadingCharOffsetWhenFontSizeChanges() {
        val paginator = NovelPaginator()
        val body = (1..40).joinToString("\n\n") { idx ->
            "第${idx}段：春风又绿江南岸，明月何时照我还。这是一段用于检验分页与字体缩放后阅读偏移定位准确性的测试正文内容。"
        }
        val smallPages = paginator.paginateSync(
            chapterTitle = "第一章 测试",
            rawText = body,
            viewportWidthPx = 800,
            viewportHeightPx = 1200,
            fontSizePx = 42f,
            lineHeightPx = 70f,
            paragraphSpacingPx = 20f,
            firstLineIndentChars = 2,
            letterSpacingEm = 0.04f,
        )
        assertTrue(smallPages.size >= 3)
        val anchorOffset = smallPages[2].startCharOffset

        val largePages = paginator.paginateSync(
            chapterTitle = "第一章 测试",
            rawText = body,
            viewportWidthPx = 800,
            viewportHeightPx = 1200,
            fontSizePx = 68f,
            lineHeightPx = 112f,
            paragraphSpacingPx = 24f,
            firstLineIndentChars = 2,
            letterSpacingEm = 0.04f,
        )
        assertTrue(largePages.size > smallPages.size)
        val resolvedIdx = paginator.findPageIndexForCharOffset(largePages, anchorOffset)
        val resolvedPage = largePages[resolvedIdx]
        assertTrue(anchorOffset in resolvedPage.startCharOffset..resolvedPage.endCharOffset)
    }

    @Test
    fun localImporter_parsesMultiChapterTxtAndRealZipEpub() {
        val txt = (1..22).joinToString("\n\n") { i ->
            "第${i}章 风起青萍\n\n这是第${i}章的完整测试正文，用于验证本地 TXT 章节切分与 20+ 连续章节读取能力。".repeat(3)
        }
        val parsedTxt = LocalBookImporter.parseTxtText(txt, "本地测试小说", "/tmp/test.txt")
        assertEquals(22, parsedTxt.chapters.size)
        assertEquals(22, parsedTxt.contents.size)
        assertEquals("第1章 风起青萍", parsedTxt.chapters[0].title)
        assertEquals("第22章 风起青萍", parsedTxt.chapters[21].title)

        // Build a minimal real EPUB ZIP in memory and parse it
        val epubBytes = buildMinimalEpubZip()
        val parsedEpub = LocalBookImporter.parseEpubBytes(epubBytes, "Fallback", "/tmp/demo.epub")
        assertEquals("测试电子书", parsedEpub.book.title)
        assertEquals("测试作者", parsedEpub.book.author)
        assertEquals(2, parsedEpub.chapters.size)
        assertEquals("第一章 初遇", parsedEpub.chapters[0].title)
        assertTrue(parsedEpub.contents[0].text.contains("欢迎来到电子书第一章"))
    }

    @Test
    fun recommendationEngine_excludesShelvedAndDislikedAndCapsCategoryDominance() {
        val engine = NovelRecommendationEngine()
        val shelvedBook = NovelBook("b_shelf", "s", "S", "1", "u", "已在书架", "甲", category = NovelCategory.XUANHUAN)
        val dislikedBook = NovelBook("b_dislike", "s", "S", "2", "u", "不感兴趣", "乙", category = NovelCategory.XUANHUAN)
        val candidates = listOf(shelvedBook, dislikedBook) + (1..12).map { i ->
            val cat = when {
                i <= 8 -> NovelCategory.XUANHUAN
                i <= 10 -> NovelCategory.HISTORY
                else -> NovelCategory.SCIFI
            }
            NovelBook("b_$i", "s", "S", "$i", "u$i", "候选书$i", "作者$i", category = cat, popularityCount = (i * 100).toLong())
        }
        val profile = engine.buildTasteProfile(
            shelf = listOf(NovelShelfBook(shelvedBook.unifiedId, shelvedBook)),
            history = emptyList(),
            searchHistory = emptyList(),
            dislikedIds = setOf(dislikedBook.unifiedId),
        )
        val recs = engine.recommendDiscovery(candidates, profile, limit = 10)
        assertFalse(recs.any { it.unifiedId == "b_shelf" })
        assertFalse(recs.any { it.unifiedId == "b_dislike" })
        // Diversity cap ensures HISTORY / SCIFI are represented alongside XUANHUAN
        assertTrue(recs.map { it.category }.distinct().size >= 2)
    }

    private fun buildMinimalEpubZip(): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun add(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            add(
                "META-INF/container.xml",
                """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>"""
            )
            add(
                "OEBPS/content.opf",
                """<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>测试电子书</dc:title><dc:creator>测试作者</dc:creator></metadata><manifest><item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/><item id="c1" href="ch1.xhtml" media-type="application/xhtml+xml"/><item id="c2" href="ch2.xhtml" media-type="application/xhtml+xml"/></manifest><spine toc="ncx"><itemref idref="c1"/><itemref idref="c2"/></spine></package>"""
            )
            add(
                "OEBPS/toc.ncx",
                """<?xml version="1.0"?><ncx><navMap><navPoint id="p1"><navLabel><text>第一章 初遇</text></navLabel><content src="ch1.xhtml"/></navPoint><navPoint id="p2"><navLabel><text>第二章 启程</text></navLabel><content src="ch2.xhtml"/></navPoint></navMap></ncx>"""
            )
            add("OEBPS/ch1.xhtml", "<html><body><h1>第一章 初遇</h1><p>欢迎来到电子书第一章的测试正文内容，字数足够长以通过正文提取。</p></body></html>")
            add("OEBPS/ch2.xhtml", "<html><body><h1>第二章 启程</h1><p>这是第二章的正文内容，验证多章节顺序解析与阅读能力正常。</p></body></html>")
        }
        return baos.toByteArray()
    }
}
