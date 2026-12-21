package com.bilipure.music.core.novel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset
import java.util.zip.ZipInputStream

/**
 * Native Local TXT & EPUB Book Importer:
 * - Streams user-selected SAF URIs into app-private storage (never requires broad external storage permissions).
 * - TXT: auto-detects UTF-8 / UTF-16 / GB18030 / GBK encoding and splits chapters by Chinese/English headings or chunk fallback.
 * - EPUB: parses ZIP `META-INF/container.xml` -> OPF `<metadata>`, `<manifest>`, `<spine>`, NCX/NAV titles,
 *   cover image, and XHTML chapter text cleanly via Jsoup.
 */
object LocalBookImporter {

    const val LOCAL_SOURCE_ID = "local_import"
    private const val MAX_LOCAL_FILE_BYTES = 64 * 1024 * 1024 // 64 MB safety cap

    private val CHAPTER_HEADING_REGEX = Regex(
        """^\s*(第\s*[0-9零〇一二两三四五六七八九十百千万]+\s*[章节回卷集部篇话][^\n]{0,40}|Chapter\s+[0-9IVXLCDM]+[^\n]{0,50}|序章[^\n]{0,30}|楔子[^\n]{0,30}|番外[^\n]{0,30})\s*$""",
        RegexOption.IGNORE_CASE,
    )

    data class LocalImportOutput(
        val book: NovelBook,
        val chapters: List<NovelChapter>,
        val contents: List<NovelChapterContent>,
    )

    suspend fun importFromUri(context: Context, uri: Uri): LocalImportOutput = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(context, uri)
        val lower = displayName.lowercase()
        val rawBytes = readUriBytesBounded(context, uri, MAX_LOCAL_FILE_BYTES)
        val dir = File(context.filesDir, "novels_local").apply { mkdirs() }
        val safeName = displayName.replace(Regex("[^A-Za-z0-9\\u4e00-\\u9fff._\\-]"), "_").ifBlank { "book_${System.currentTimeMillis()}.txt" }
        val localFile = File(dir, "${System.currentTimeMillis()}_$safeName")
        localFile.writeBytes(rawBytes)

        return@withContext if (lower.endsWith(".epub") || isZipMagic(rawBytes)) {
            parseEpubBytes(rawBytes, displayName.substringBeforeLast('.'), localFile.absolutePath, dir)
        } else {
            val text = decodeTextAuto(rawBytes)
            parseTxtText(text, displayName.substringBeforeLast('.'), localFile.absolutePath)
        }
    }

    fun parseTxtText(
        rawText: String,
        fallbackTitle: String,
        localFilePath: String,
    ): LocalImportOutput {
        val title = fallbackTitle.trim().ifBlank { "本地文本书籍" }
        val split = splitTextIntoChapters(rawText, title)
        val unifiedId = NovelDeduplicator.buildUnifiedId(title, "本地导入", "local:$localFilePath")
        val book = NovelBook(
            unifiedId = unifiedId,
            sourceId = LOCAL_SOURCE_ID,
            sourceName = "本地 TXT",
            originBookId = localFilePath,
            bookUrl = localFilePath,
            title = title,
            author = "本地导入",
            intro = split.firstOrNull()?.second?.take(160).orEmpty(),
            category = NovelCategory.fromRaw(title),
            status = NovelStatus.COMPLETED,
            latestChapter = split.lastOrNull()?.first.orEmpty(),
            chapterCount = split.size,
            wordCount = split.sumOf { it.second.length.toLong() },
            isLocal = true,
            localFilePath = localFilePath,
            localFormat = "TXT",
        )
        val chapters = split.mapIndexed { idx, (chTitle, chText) ->
            NovelChapter(
                bookId = unifiedId,
                sourceId = LOCAL_SOURCE_ID,
                index = idx,
                title = chTitle,
                url = "local://$unifiedId/$idx",
                wordCount = chText.length,
            )
        }
        val contents = split.mapIndexed { idx, (chTitle, chText) ->
            NovelChapterContent(
                bookId = unifiedId,
                sourceId = LOCAL_SOURCE_ID,
                chapterIndex = idx,
                chapterTitle = chTitle,
                text = chText,
                sourceUrl = localFilePath,
            )
        }
        return LocalImportOutput(book, chapters, contents)
    }

    fun parseEpubBytes(
        zipBytes: ByteArray,
        fallbackTitle: String,
        localFilePath: String,
        coverDir: File? = null,
    ): LocalImportOutput {
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(zipBytes.inputStream()).use { zis ->
            var entry = zis.nextEntry
            var totalRead = 0
            while (entry != null) {
                if (!entry.isDirectory) {
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    while (true) {
                        val n = zis.read(buf)
                        if (n <= 0) break
                        totalRead += n
                        if (totalRead > MAX_LOCAL_FILE_BYTES) break
                        out.write(buf, 0, n)
                    }
                    entries[entry.name.trimStart('/')] = out.toByteArray()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        // 1. Locate OPF rootfile path via META-INF/container.xml
        val containerXml = entries["META-INF/container.xml"]?.toString(Charsets.UTF_8).orEmpty()
        val opfPath = if (containerXml.isNotBlank()) {
            val cDoc = Jsoup.parse(containerXml, "", Parser.xmlParser())
            cDoc.selectFirst("rootfile")?.attr("full-path").orEmpty().trimStart('/')
        } else {
            entries.keys.firstOrNull { it.endsWith(".opf", ignoreCase = true) }.orEmpty()
        }
        val opfBaseDir = if (opfPath.contains('/')) opfPath.substringBeforeLast('/') + "/" else ""
        val opfXml = entries[opfPath]?.toString(Charsets.UTF_8).orEmpty()

        var title = fallbackTitle.trim().ifBlank { "本地 EPUB 书籍" }
        var author = "本地导入"
        var intro = ""
        var coverPath = ""

        val manifestById = LinkedHashMap<String, Pair<String, String>>() // id -> (href, mediaType)
        val spineIds = ArrayList<String>()
        val ncxTitleByHref = HashMap<String, String>()

        if (opfXml.isNotBlank()) {
            val opfDoc = Jsoup.parse(opfXml, "", Parser.xmlParser())
            opfDoc.selectFirst("dc|title, title")?.text()?.trim()?.takeIf { it.isNotBlank() }?.let { title = it }
            opfDoc.selectFirst("dc|creator, creator")?.text()?.trim()?.takeIf { it.isNotBlank() }?.let { author = it }
            opfDoc.selectFirst("dc|description, description")?.text()?.trim()?.takeIf { it.isNotBlank() }?.let { intro = it }

            var coverItemId = opfDoc.selectFirst("meta[name=cover]")?.attr("content").orEmpty()
            for (item in opfDoc.select("manifest > item")) {
                val id = item.attr("id")
                val href = item.attr("href")
                val mediaType = item.attr("media-type")
                if (id.isNotBlank() && href.isNotBlank()) {
                    manifestById[id] = (opfBaseDir + href).normalizeZipPath() to mediaType
                    if (coverItemId.isBlank() && item.attr("properties").contains("cover-image")) {
                        coverItemId = id
                    }
                }
            }
            if (coverItemId.isNotBlank()) {
                val cEntryPath = manifestById[coverItemId]?.first.orEmpty()
                val cBytes = entries[cEntryPath]
                if (cBytes != null && coverDir != null) {
                    val cFile = File(coverDir, "cover_${System.currentTimeMillis()}.jpg")
                    runCatching {
                        cFile.writeBytes(cBytes)
                        coverPath = cFile.absolutePath
                    }
                }
            }
            for (itemref in opfDoc.select("spine > itemref")) {
                val idref = itemref.attr("idref")
                if (idref.isNotBlank()) spineIds += idref
            }
            // Parse NCX table of contents if present
            val ncxEntryPath = manifestById.values.firstOrNull { it.second.contains("dtbncx") || it.first.endsWith(".ncx", true) }?.first
            val ncxXml = ncxEntryPath?.let { entries[it]?.toString(Charsets.UTF_8) }.orEmpty()
            if (ncxXml.isNotBlank()) {
                val ncxDir = if (ncxEntryPath!!.contains('/')) ncxEntryPath.substringBeforeLast('/') + "/" else ""
                val ncxDoc = Jsoup.parse(ncxXml, "", Parser.xmlParser())
                for (nav in ncxDoc.select("navPoint")) {
                    val label = nav.selectFirst("navLabel > text")?.text()?.trim().orEmpty()
                    val src = nav.selectFirst("content")?.attr("src")?.substringBefore('#').orEmpty()
                    if (label.isNotBlank() && src.isNotBlank()) {
                        ncxTitleByHref[(ncxDir + src).normalizeZipPath()] = label
                    }
                }
            }
        }

        val chapterPairs = ArrayList<Pair<String, String>>()
        val orderedPaths = if (spineIds.isNotEmpty()) {
            spineIds.mapNotNull { manifestById[it]?.first }
        } else {
            entries.keys.filter { it.endsWith(".xhtml", true) || it.endsWith(".html", true) || it.endsWith(".htm", true) }.sorted()
        }

        for (path in orderedPaths) {
            val htmlBytes = entries[path] ?: continue
            val htmlStr = decodeTextAuto(htmlBytes)
            val doc = Jsoup.parse(htmlStr)
            val heading = ncxTitleByHref[path]
                ?: doc.selectFirst("h1, h2, h3, title")?.text()?.trim()?.takeIf { it.isNotBlank() }
                ?: "第 ${chapterPairs.size + 1} 章"
            val bodyText = NovelContentParser.cleanHtmlToReadableText(doc.body()?.html().orEmpty())
            if (bodyText.length >= 20) {
                chapterPairs += heading to bodyText
            }
        }
        if (chapterPairs.isEmpty()) {
            chapterPairs += title to "未能从此 EPUB 文件中提取到可读文本内容。"
        }

        val unifiedId = NovelDeduplicator.buildUnifiedId(title, author, "epub:$localFilePath")
        val book = NovelBook(
            unifiedId = unifiedId,
            sourceId = LOCAL_SOURCE_ID,
            sourceName = "本地 EPUB",
            originBookId = localFilePath,
            bookUrl = localFilePath,
            title = title,
            author = author,
            coverUrl = coverPath,
            intro = intro.ifBlank { chapterPairs.first().second.take(180) },
            category = NovelCategory.fromRaw(title),
            status = NovelStatus.COMPLETED,
            latestChapter = chapterPairs.last().first,
            chapterCount = chapterPairs.size,
            wordCount = chapterPairs.sumOf { it.second.length.toLong() },
            isLocal = true,
            localFilePath = localFilePath,
            localFormat = "EPUB",
        )
        val chapters = chapterPairs.mapIndexed { idx, (chTitle, chText) ->
            NovelChapter(
                bookId = unifiedId,
                sourceId = LOCAL_SOURCE_ID,
                index = idx,
                title = chTitle,
                url = "local://$unifiedId/$idx",
                wordCount = chText.length,
            )
        }
        val contents = chapterPairs.mapIndexed { idx, (chTitle, chText) ->
            NovelChapterContent(
                bookId = unifiedId,
                sourceId = LOCAL_SOURCE_ID,
                chapterIndex = idx,
                chapterTitle = chTitle,
                text = chText,
                sourceUrl = localFilePath,
            )
        }
        return LocalImportOutput(book, chapters, contents)
    }

    /**
     * Splits raw plain text into chapters by detecting Chinese/English chapter headings,
     * falling back to clean ~4,000-character paragraph-boundary chunks if no headings exist.
     */
    fun splitTextIntoChapters(rawText: String, fallbackTitle: String): List<Pair<String, String>> {
        val normalized = rawText.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (normalized.isBlank()) return emptyList()

        val lines = normalized.lines()
        val chapters = ArrayList<Pair<String, String>>()
        var currentTitle = "正文"
        val currentBuf = StringBuilder()
        var foundHeadingCount = 0

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.length in 2..60 && CHAPTER_HEADING_REGEX.matches(trimmed)) {
                if (currentBuf.isNotBlank() && currentBuf.length >= 40) {
                    chapters += currentTitle to currentBuf.toString().trim()
                }
                currentTitle = trimmed
                currentBuf.clear()
                foundHeadingCount++
            } else if (trimmed.isNotBlank()) {
                if (currentBuf.isNotEmpty()) currentBuf.append("\n\n")
                currentBuf.append(trimmed)
            }
        }
        if (currentBuf.isNotBlank()) {
            chapters += currentTitle to currentBuf.toString().trim()
        }

        if (foundHeadingCount >= 2 && chapters.size >= 2) {
            return chapters
        }

        // Fallback chunking on paragraph boundaries (~4,200 chars per section) for headingless texts
        val paragraphs = normalized.split(Regex("\n+")).map { it.trim() }.filter { it.isNotBlank() }
        val chunked = ArrayList<Pair<String, String>>()
        val buf = StringBuilder()
        for (p in paragraphs) {
            if (buf.length + p.length > 4200 && buf.isNotEmpty()) {
                chunked += "$fallbackTitle · 第 ${chunked.size + 1} 节" to buf.toString().trim()
                buf.clear()
            }
            if (buf.isNotEmpty()) buf.append("\n\n")
            buf.append(p)
        }
        if (buf.isNotEmpty()) {
            val label = if (chunked.isEmpty()) fallbackTitle else "$fallbackTitle · 第 ${chunked.size + 1} 节"
            chunked += label to buf.toString().trim()
        }
        return chunked
    }

    fun decodeTextAuto(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        val sampleLen = bytes.size.coerceAtMost(16_384)
        for (name in listOf("UTF-8", "GB18030", "GBK")) {
            val cs = runCatching { Charset.forName(name) }.getOrNull() ?: continue
            val sample = String(bytes, 0, sampleLen, cs)
            val bad = sample.count { it == '\uFFFD' }
            if (bad == 0 || (bad.toDouble() / sample.length.coerceAtLeast(1)) < 0.01) {
                return String(bytes, cs)
            }
        }
        return String(bytes, Charsets.UTF_8)
    }

    private fun isZipMagic(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) return c.getString(0).orEmpty()
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifBlank { "导入书籍.txt" }
    }

    private fun readUriBytesBounded(context: Context, uri: Uri, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16_384)
        var total = 0
        context.contentResolver.openInputStream(uri)?.use { input ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxBytes) {
                    throw IllegalArgumentException("文件体积超过 ${maxBytes / (1024 * 1024)} MB 上限")
                }
                out.write(buf, 0, n)
            }
        } ?: throw IllegalStateException("无法读取所选文件")
        return out.toByteArray()
    }

    private fun String.normalizeZipPath(): String {
        val parts = ArrayList<String>()
        for (seg in this.replace('\\', '/').split('/')) {
            when (seg) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts += seg
            }
        }
        return parts.joinToString("/")
    }
}
