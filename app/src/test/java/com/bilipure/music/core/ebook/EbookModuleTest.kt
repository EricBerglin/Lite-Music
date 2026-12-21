package com.bilipure.music.core.ebook

import com.bilipure.music.core.novel.NovelHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EbookModuleTest {

    @Test
    fun opds12AndOpds20Parsers_extractMetadataCoversAndMultipleFormats() {
        val provider = OpdsCatalogProvider(NovelHttpClient(), EbookSourceHealthManager())
        val src = EbookSourceManager.builtInSources().first { it.id == EbookSourceManager.SOURCE_GUTENBERG_OPDS }

        val atomXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom" xmlns:dcterms="http://purl.org/dc/terms/">
              <entry>
                <title>Authors</title>
                <link rel="subsection" type="application/atom+xml;profile=opds-catalog" href="/ebooks/authors/search.opds"/>
              </entry>
              <entry>
                <title>Pride and Prejudice</title>
                <author><name>Jane Austen</name></author>
                <dcterms:language>en</dcterms:language>
                <dcterms:identifier>urn:isbn:9780141439518</dcterms:identifier>
                <summary>Classic English literature novel.</summary>
                <link rel="subsection" type="application/atom+xml;profile=opds-catalog" href="/ebooks/1342.opds"/>
              </entry>
              <entry>
                <title>Clean Architecture Guide</title>
                <author><name>Robert Martin</name></author>
                <dcterms:publisher>Prentice Hall</dcterms:publisher>
                <dcterms:issued>2017-09-20</dcterms:issued>
                <link rel="http://opds-spec.org/image" type="image/jpeg" href="https://books.example/cover.jpg"/>
                <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="https://books.example/clean.epub"/>
                <link rel="http://opds-spec.org/acquisition" type="application/pdf" href="https://books.example/clean.pdf"/>
              </entry>
            </feed>
        """.trimIndent()

        val parsed12 = provider.parseOpds12Atom(src, atomXml, "https://www.gutenberg.org/ebooks/search.opds/")
        assertEquals(2, parsed12.size) // Folder entry "Authors" skipped cleanly!
        assertEquals("Pride and Prejudice", parsed12[0].title)
        assertEquals("9780141439518", parsed12[0].isbn)
        assertTrue(parsed12[0].downloadUrl.contains("1342"))
        assertEquals(2, parsed12[1].versions.size)
        assertTrue(parsed12[1].versions.any { it.format == EbookFormat.EPUB })
        assertTrue(parsed12[1].versions.any { it.format == EbookFormat.PDF })

        val opds20 = """
            {
              "publications": [
                {
                  "metadata": {
                    "title": "Deep Learning Notes",
                    "author": [{"name": "Ian Goodfellow"}],
                    "publisher": "MIT Press",
                    "published": "2016-11-18",
                    "language": "en",
                    "identifier": "urn:isbn:9780262035613"
                  },
                  "images": [{"href": "/covers/dl.jpg"}],
                  "links": [
                    {"rel": "http://opds-spec.org/acquisition", "type": "application/epub+zip", "href": "/dl.epub"}
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsed20 = provider.parseOpds20Json(src, opds20, "https://opds2.example.org/catalog.json")
        assertEquals(1, parsed20.size)
        assertEquals("Deep Learning Notes", parsed20[0].title)
        assertEquals("9780262035613", parsed20[0].isbn)
        assertEquals("https://opds2.example.org/dl.epub", parsed20[0].downloadUrl)
    }

    @Test
    fun metadataParser_blocksZipSlipStripsScriptsAndExtractsEpubIllustrationsAndGbkTxt() {
        assertNull(EbookMetadataParser.sanitizeZipEntryPath("../../etc/passwd"))
        assertNull(EbookMetadataParser.sanitizeZipEntryPath("C:\\windows\\system32"))
        assertEquals("OEBPS/images/fig1.jpg", EbookMetadataParser.sanitizeZipEntryPath("OEBPS/text/../images/fig1.jpg"))

        val tempDir = Files.createTempDirectory("mikumi_epub_test").toFile()
        try {
            val epubBytes = buildIllustratedSecureEpub()
            val parsed = EbookMetadataParser.parseEpub(epubBytes, "Fallback", "/tmp/illustrated.epub", tempDir)
            assertEquals("计算机科学导论", parsed.item.title)
            assertEquals("张教授", parsed.item.author)
            assertEquals("9780134685991", parsed.item.isbn)
            assertEquals(EbookCategory.COMPUTER_SCIENCE, parsed.item.category)
            assertEquals(1, parsed.chapters.size)
            val body = parsed.contents[0].text
            // Script stripped, illustration extracted with [[IMG:...]] marker!
            assertFalse(body.contains("evilScript"))
            assertTrue(body.contains(EbookMetadataParser.IMAGE_MARKER_PREFIX))
            assertTrue(body.contains("图灵机与可计算性基础"))
        } finally {
            tempDir.deleteRecursively()
        }

        // Chinese GBK encoded TXT auto-detection
        val chineseText = "第一章 算法之美\n\n这是采用 GBK 编码保存的中文电子书正文内容，用于验证编码自动识别无乱码。".repeat(3)
        val gbkBytes = chineseText.toByteArray(Charset.forName("GBK"))
        val txtParsed = EbookMetadataParser.parseTxtBytes(gbkBytes, "算法导读", "/tmp/gbk.txt")
        assertTrue(txtParsed.contents[0].text.contains("算法之美"))
        assertFalse(txtParsed.contents[0].text.contains('\uFFFD'))
    }

    @Test
    fun sourceHealthManager_tracksCooldownAndLatencyRecovery() {
        var now = 100_000L
        val mgr = EbookSourceHealthManager(clockMs = { now })
        mgr.recordFailure("s1", "timeout 1")
        assertFalse(mgr.isInCooldown("s1"))
        mgr.recordFailure("s1", "timeout 2")
        assertTrue(mgr.isInCooldown("s1"))

        mgr.recordSuccess("s1", 420L, "https://backup.example/opds")
        assertFalse(mgr.isInCooldown("s1"))
        assertEquals(420L, mgr.get("s1").lastLatencyMs)
        assertEquals("https://backup.example/opds", mgr.get("s1").activeUrl)
    }

    private fun buildIllustratedSecureEpub(): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun add(name: String, data: ByteArray) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
            add("../../evil.txt", "traversal".toByteArray())
            add(
                "META-INF/container.xml",
                """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""".toByteArray()
            )
            add(
                "OEBPS/content.opf",
                """<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>计算机科学导论</dc:title><dc:creator>张教授</dc:creator><dc:publisher>清华出版社</dc:publisher><dc:identifier>urn:isbn:978-0-13-468599-1</dc:identifier></metadata><manifest><item id="c1" href="ch1.xhtml" media-type="application/xhtml+xml"/><item id="i1" href="images/fig1.jpg" media-type="image/jpeg"/></manifest><spine><itemref idref="c1"/></spine></package>""".toByteArray()
            )
            add("OEBPS/images/fig1.jpg", byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
            add(
                "OEBPS/ch1.xhtml",
                """<html><body><h1>第一章 计算模型</h1><script>evilScript()</script><p>图灵机与可计算性基础是非常重要的核心章节。</p><img src="images/fig1.jpg"/></body></html>""".toByteArray()
            )
        }
        return baos.toByteArray()
    }
}
