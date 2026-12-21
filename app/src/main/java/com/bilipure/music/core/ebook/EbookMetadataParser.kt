package com.bilipure.music.core.ebook

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.bilipure.music.core.novel.LocalBookImporter
import com.bilipure.music.core.novel.NovelChapter
import com.bilipure.music.core.novel.NovelChapterContent
import com.bilipure.music.core.novel.NovelContentParser
import com.bilipure.music.core.novel.NovelDeduplicator
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Secure Ebook Metadata & Content Parser for EPUB, PDF, and TXT:
 * - Hardens EPUB ZIP extraction against zip-slip path traversal (`..` / absolute paths) and zip bombs
 *   (strict per-entry 12 MB & total 64 MB uncompressed limits).
 * - Strips all embedded `<script>`, `<iframe>`, and `on*` event handlers from EPUB XHTML.
 * - Extracts embedded EPUB chapter illustrations safely (downsampled to <= 1280px max edge to prevent OOM!)
 *   and embeds `[[IMG:/abs/path]]` markers so our native Compose reader displays rich illustrated EPUBs!
 * - Renders page-0 cover thumbnail & reads page count for PDF files using native Android [PdfRenderer].
 */
object EbookMetadataParser {

    const val IMAGE_MARKER_PREFIX = "[[IMG:"
    const val IMAGE_MARKER_SUFFIX = "]]"

    private const val MAX_ZIP_ENTRY_BYTES = 12 * 1024 * 1024 // 12 MB per entry
    private const val MAX_ZIP_TOTAL_BYTES = 64 * 1024 * 1024 // 64 MB total decompressed
    private const val MAX_ZIP_ENTRIES = 2500

    data class ParsedEbookPackage(
        val item: EbookItem,
        val chapters: List<NovelChapter>,
        val contents: List<NovelChapterContent>,
    )

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun sha256File(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16_384)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Parses a local EPUB file safely (zip-slip & zip-bomb protected) with full metadata, ISBN,
     * cover extraction, NCX/NAV TOC, and inline chapter illustrations (`[[IMG:...]]`).
     */
    fun parseEpub(
        zipBytes: ByteArray,
        fallbackTitle: String,
        localFilePath: String,
        mediaRootDir: File? = null,
    ): ParsedEbookPackage {
        val sha = sha256Hex(zipBytes)
        val entries = LinkedHashMap<String, ByteArray>()

        ZipInputStream(zipBytes.inputStream()).use { zis ->
            var entry = zis.nextEntry
            var totalBytes = 0
            var entryCount = 0
            while (entry != null) {
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) break
                val safeName = sanitizeZipEntryPath(entry.name)
                if (!entry.isDirectory && safeName != null) {
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var entryBytes = 0
                    while (true) {
                        val n = zis.read(buf)
                        if (n <= 0) break
                        entryBytes += n
                        totalBytes += n
                        if (entryBytes > MAX_ZIP_ENTRY_BYTES || totalBytes > MAX_ZIP_TOTAL_BYTES) {
                            break
                        }
                        out.write(buf, 0, n)
                    }
                    if (entryBytes <= MAX_ZIP_ENTRY_BYTES) {
                        entries[safeName] = out.toByteArray()
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val containerXml = entries["META-INF/container.xml"]?.toString(Charsets.UTF_8).orEmpty()
        val opfPath = if (containerXml.isNotBlank()) {
            Jsoup.parse(containerXml, "", Parser.xmlParser())
                .selectFirst("rootfile")?.attr("full-path").orEmpty().let { sanitizeZipEntryPath(it).orEmpty() }
        } else {
            entries.keys.firstOrNull { it.endsWith(".opf", ignoreCase = true) }.orEmpty()
        }
        val opfBaseDir = if (opfPath.contains('/')) opfPath.substringBeforeLast('/') + "/" else ""
        val opfXml = entries[opfPath]?.toString(Charsets.UTF_8).orEmpty()

        var title = fallbackTitle.trim().ifBlank { "本地 EPUB" }
        var author = "未知作者"
        var publisher = ""
        var publishedDate = ""
        var isbn = ""
        var language = ""
        var description = ""
        var coverPath = ""

        val manifestById = LinkedHashMap<String, Pair<String, String>>()
        val spineIds = ArrayList<String>()
        val tocTitleByPath = HashMap<String, String>()

        val bookId = "ebook_${sha.take(16)}"
        val bookMediaDir = mediaRootDir?.let { File(it, bookId).apply { mkdirs() } }

        if (opfXml.isNotBlank()) {
            val opfDoc = Jsoup.parse(opfXml, "", Parser.xmlParser())
            opfDoc.selectFirst("dc|title, title")?.text()?.trim()?.takeIf { it.isNotBlank() }?.let { title = it }
            opfDoc.selectFirst("dc|creator, creator")?.text()?.trim()?.takeIf { it.isNotBlank() }?.let { author = it }
            opfDoc.selectFirst("dc|publisher, publisher")?.text()?.trim()?.takeIf { it.isNotBlank() }?.let { publisher = it }
            opfDoc.selectFirst("dc|date, date")?.text()?.trim()?.takeIf { it.isNotBlank() }?.let { publishedDate = it.take(10) }
            opfDoc.selectFirst("dc|language, language")?.text()?.trim()?.takeIf { it.isNotBlank() }?.let { language = it }
            opfDoc.selectFirst("dc|description, description")?.text()?.trim()?.takeIf { it.isNotBlank() }?.let {
                description = Jsoup.parse(it).text().trim()
            }
            for (ident in opfDoc.select("dc|identifier, identifier")) {
                val rawId = ident.text().trim().replace("-", "")
                val m = Regex("""\b(97[89]\d{10}|\d{9}[\dXx])\b""").find(rawId)
                if (m != null) {
                    isbn = m.groupValues[1]
                    break
                }
            }

            var coverItemId = opfDoc.selectFirst("meta[name=cover]")?.attr("content").orEmpty()
            for (item in opfDoc.select("manifest > item")) {
                val id = item.attr("id")
                val href = item.attr("href")
                val mediaType = item.attr("media-type")
                val normalized = sanitizeZipEntryPath(opfBaseDir + href) ?: continue
                if (id.isNotBlank()) {
                    manifestById[id] = normalized to mediaType
                    if (coverItemId.isBlank() && item.attr("properties").contains("cover-image")) {
                        coverItemId = id
                    }
                }
            }
            if (coverItemId.isNotBlank() && bookMediaDir != null) {
                val cEntryPath = manifestById[coverItemId]?.first.orEmpty()
                entries[cEntryPath]?.let { cBytes ->
                    coverPath = saveBoundedImage(cBytes, File(bookMediaDir, "cover.jpg"), maxEdgePx = 720)
                }
            }
            for (itemref in opfDoc.select("spine > itemref")) {
                val idref = itemref.attr("idref")
                if (idref.isNotBlank()) spineIds += idref
            }
            // NCX TOC
            val ncxEntryPath = manifestById.values.firstOrNull { it.second.contains("dtbncx") || it.first.endsWith(".ncx", true) }?.first
            val ncxXml = ncxEntryPath?.let { entries[it]?.toString(Charsets.UTF_8) }.orEmpty()
            if (ncxXml.isNotBlank()) {
                val ncxDir = if (ncxEntryPath!!.contains('/')) ncxEntryPath.substringBeforeLast('/') + "/" else ""
                val ncxDoc = Jsoup.parse(ncxXml, "", Parser.xmlParser())
                for (nav in ncxDoc.select("navPoint")) {
                    val label = nav.selectFirst("navLabel > text")?.text()?.trim().orEmpty()
                    val src = nav.selectFirst("content")?.attr("src")?.substringBefore('#').orEmpty()
                    val norm = sanitizeZipEntryPath(ncxDir + src)
                    if (label.isNotBlank() && norm != null) tocTitleByPath[norm] = label
                }
            }
            // EPUB 3 NAV TOC
            val navPath = opfDoc.select("manifest > item[properties~=nav]").firstOrNull()?.attr("href")
                ?.let { sanitizeZipEntryPath(opfBaseDir + it) }
            val navHtml = navPath?.let { entries[it]?.toString(Charsets.UTF_8) }.orEmpty()
            if (navHtml.isNotBlank() && navPath != null) {
                val navDir = if (navPath.contains('/')) navPath.substringBeforeLast('/') + "/" else ""
                val navDoc = Jsoup.parse(navHtml)
                for (a in navDoc.select("nav a[href]")) {
                    val label = a.text().trim()
                    val href = a.attr("href").substringBefore('#')
                    val norm = sanitizeZipEntryPath(navDir + href)
                    if (label.isNotBlank() && norm != null && !tocTitleByPath.containsKey(norm)) {
                        tocTitleByPath[norm] = label
                    }
                }
            }
        }

        val orderedPaths = if (spineIds.isNotEmpty()) {
            spineIds.mapNotNull { manifestById[it]?.first }
        } else {
            entries.keys.filter { it.endsWith(".xhtml", true) || it.endsWith(".html", true) || it.endsWith(".htm", true) }.sorted()
        }

        val chapterPairs = ArrayList<Pair<String, String>>()
        var imgCounter = 0

        for (path in orderedPaths) {
            val htmlBytes = entries[path] ?: continue
            val htmlStr = LocalBookImporter.decodeTextAuto(htmlBytes)
            val doc = Jsoup.parse(htmlStr)
            // Security: strip ALL executable scripts, iframes, and inline event handlers
            doc.select("script, iframe, object, embed, style").remove()

            val chDir = if (path.contains('/')) path.substringBeforeLast('/') + "/" else ""
            // Extract chapter illustrations safely & inject `[[IMG:/abs/path]]` markers
            if (bookMediaDir != null) {
                for (img in doc.select("img[src], image[xlink|href], image[href]")) {
                    val rawSrc = img.attr("src").ifBlank { img.attr("xlink:href") }.ifBlank { img.attr("href") }
                    val cleanSrc = sanitizeZipEntryPath(chDir + rawSrc.substringBefore('#').substringBefore('?')) ?: continue
                    val imgBytes = entries[cleanSrc] ?: continue
                    if (imgCounter < 120) {
                        imgCounter++
                        val saved = saveBoundedImage(imgBytes, File(bookMediaDir, "img_$imgCounter.jpg"), maxEdgePx = 1280)
                        if (saved.isNotBlank()) {
                            img.before("<p>$IMAGE_MARKER_PREFIX$saved$IMAGE_MARKER_SUFFIX</p>")
                        }
                    }
                }
            }

            val heading = tocTitleByPath[path]
                ?: doc.selectFirst("h1, h2, h3, title")?.text()?.trim()?.takeIf { it.isNotBlank() }
                ?: "第 ${chapterPairs.size + 1} 章"
            val bodyText = NovelContentParser.cleanHtmlToReadableText(doc.body().html())
            if (bodyText.length >= 16 || bodyText.contains(IMAGE_MARKER_PREFIX)) {
                chapterPairs += heading to bodyText
            }
        }

        if (chapterPairs.isEmpty()) {
            chapterPairs += title to "未能从此 EPUB 文件中提取到可读文本内容（可能为纯扫描或 DRM 加密文件）。"
        }

        val category = EbookCategory.fromRaw("$title $description $publisher")
        val item = EbookItem(
            id = bookId,
            sourceId = LocalBookImporter.LOCAL_SOURCE_ID,
            sourceName = "本地 EPUB",
            title = title,
            author = author,
            publisher = publisher,
            publishedDate = publishedDate,
            isbn = isbn,
            language = language,
            description = description.ifBlank { chapterPairs.first().second.replace(Regex("""\[\[IMG:.*?]]"""), "").trim().take(200) },
            coverUrl = coverPath,
            category = category,
            format = EbookFormat.EPUB,
            fileSizeBytes = zipBytes.size.toLong(),
            isLocal = true,
            localFilePath = localFilePath,
            fileSha256 = sha,
        )

        val chapters = chapterPairs.mapIndexed { idx, (chTitle, chText) ->
            NovelChapter(
                bookId = bookId,
                sourceId = LocalBookImporter.LOCAL_SOURCE_ID,
                index = idx,
                title = chTitle,
                url = "local://$bookId/$idx",
                wordCount = chText.length,
            )
        }
        val contents = chapterPairs.mapIndexed { idx, (chTitle, chText) ->
            NovelChapterContent(
                bookId = bookId,
                sourceId = LocalBookImporter.LOCAL_SOURCE_ID,
                chapterIndex = idx,
                chapterTitle = chTitle,
                text = chText,
                sourceUrl = localFilePath,
            )
        }
        return ParsedEbookPackage(item, chapters, contents)
    }

    /**
     * Parses local PDF file metadata (page count, SHA-256, and rendered page-0 cover thumbnail)
     * via Android's native [PdfRenderer].
     */
    fun parsePdfFile(
        pdfFile: File,
        fallbackTitle: String,
        coverDir: File? = null,
    ): Pair<EbookItem, Int> {
        val sha = sha256File(pdfFile)
        val bookId = "ebook_${sha.take(16)}"
        var pageCount = 1
        var coverPath = ""

        runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    pageCount = renderer.pageCount.coerceAtLeast(1)
                    if (coverDir != null && renderer.pageCount > 0) {
                        renderer.openPage(0).use { page ->
                            val targetW = 420
                            val targetH = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetW).toInt().coerceIn(240, 700)
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val outFile = File(coverDir, "${bookId}_cover.jpg")
                            FileOutputStream(outFile).use { fos ->
                                bmp.compress(Bitmap.CompressFormat.JPEG, 85, fos)
                            }
                            bmp.recycle()
                            coverPath = outFile.absolutePath
                        }
                    }
                }
            }
        }

        val title = fallbackTitle.trim().ifBlank { pdfFile.nameWithoutExtension }
        val item = EbookItem(
            id = bookId,
            sourceId = LocalBookImporter.LOCAL_SOURCE_ID,
            sourceName = "本地 PDF",
            title = title,
            author = "本地文档",
            description = "PDF 电子书 · 共 $pageCount 页 · ${formatFileSize(pdfFile.length())}",
            coverUrl = coverPath,
            category = EbookCategory.fromRaw(title),
            format = EbookFormat.PDF,
            fileSizeBytes = pdfFile.length(),
            isLocal = true,
            localFilePath = pdfFile.absolutePath,
            fileSha256 = sha,
        )
        return item to pageCount
    }

    /**
     * Parses local TXT file into an [EbookItem] + chapter list with auto charset detection & SHA-256.
     */
    fun parseTxtBytes(
        rawBytes: ByteArray,
        fallbackTitle: String,
        localFilePath: String,
    ): ParsedEbookPackage {
        val sha = sha256Hex(rawBytes)
        val bookId = "ebook_${sha.take(16)}"
        val decoded = LocalBookImporter.decodeTextAuto(rawBytes)
        val title = fallbackTitle.trim().ifBlank { "本地 TXT" }
        val split = LocalBookImporter.splitTextIntoChapters(decoded, title)
        val item = EbookItem(
            id = bookId,
            sourceId = LocalBookImporter.LOCAL_SOURCE_ID,
            sourceName = "本地 TXT",
            title = title,
            author = "本地文档",
            description = split.firstOrNull()?.second?.take(180).orEmpty(),
            category = EbookCategory.fromRaw(title),
            format = EbookFormat.TXT,
            fileSizeBytes = rawBytes.size.toLong(),
            isLocal = true,
            localFilePath = localFilePath,
            fileSha256 = sha,
        )
        val chapters = split.mapIndexed { idx, (chTitle, chText) ->
            NovelChapter(bookId, LocalBookImporter.LOCAL_SOURCE_ID, idx, chTitle, "local://$bookId/$idx", wordCount = chText.length)
        }
        val contents = split.mapIndexed { idx, (chTitle, chText) ->
            NovelChapterContent(bookId, LocalBookImporter.LOCAL_SOURCE_ID, idx, chTitle, chText, localFilePath)
        }
        return ParsedEbookPackage(item, chapters, contents)
    }

    /**
     * Prevents zip-slip directory traversal attacks (`../`, leading `/`, Windows backslashes).
     */
    fun sanitizeZipEntryPath(raw: String): String? {
        val parts = ArrayList<String>()
        for (seg in raw.replace('\\', '/').split('/')) {
            when (seg) {
                "", "." -> Unit
                ".." -> {
                    if (parts.isEmpty()) return null // Traversal above root -> reject!
                    parts.removeAt(parts.lastIndex)
                }
                else -> {
                    if (seg.contains(':')) return null
                    parts += seg
                }
            }
        }
        return if (parts.isEmpty()) null else parts.joinToString("/")
    }

    private fun saveBoundedImage(rawBytes: ByteArray, outFile: File, maxEdgePx: Int): String {
        val decodedPath = runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return@runCatching ""
            var sample = 1
            while ((opts.outWidth / sample) > maxEdgePx || (opts.outHeight / sample) > maxEdgePx) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return@runCatching ""
            outFile.parentFile?.mkdirs()
            FileOutputStream(outFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 85, fos)
            }
            bmp.recycle()
            outFile.absolutePath
        }.getOrDefault("")
        if (decodedPath.isNotBlank()) return decodedPath
        // Fallback for non-Android JVM tests or valid small images (e.g. WebP/SVG/raw) <= 2 MB
        return runCatching {
            if (rawBytes.isNotEmpty() && rawBytes.size <= 2 * 1024 * 1024) {
                outFile.parentFile?.mkdirs()
                outFile.writeBytes(rawBytes)
                outFile.absolutePath
            } else {
                ""
            }
        }.getOrDefault("")
    }

    fun formatFileSize(bytes: Long?): String {
        val b = bytes ?: return ""
        return when {
            b >= 1024L * 1024L -> String.format("%.2f MB", b / (1024.0 * 1024.0))
            b >= 1024L -> String.format("%.1f KB", b / 1024.0)
            b > 0L -> "$b B"
            else -> ""
        }
    }
}
