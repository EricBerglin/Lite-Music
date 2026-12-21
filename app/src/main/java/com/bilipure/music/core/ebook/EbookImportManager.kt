package com.bilipure.music.core.ebook

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.bilipure.music.core.novel.LocalBookImporter
import com.bilipure.music.core.novel.NovelDeduplicator
import com.bilipure.music.core.novel.NovelHttpClient
import com.bilipure.music.core.novel.NovelRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Local Ebook Import Manager (EPUB / PDF / TXT) + SAF Batch & Folder Tree Scanner:
 * - Zero `MANAGE_EXTERNAL_STORAGE` permission needed; strictly uses Android SAF URIs.
 * - Detects duplicates by SHA-256 file hash, ISBN, and normalized (title, author).
 * - Registers imported books directly into MikuMiku's unified Bookshelf (`NovelRepository`) so
 *   network novels, EPUBs, PDFs, and TXTs live together cleanly!
 * - Separates "移出书架" from "删除本地文件" so user files are never accidentally destroyed.
 */
class EbookImportManager(
    private val ebookDb: EbookLibraryDatabase,
    private val novelRepository: NovelRepository,
) {
    private val maxImportBytes = 96 * 1024 * 1024 // 96 MB cap (supports large textbooks & illustrated PDFs)

    suspend fun importUris(context: Context, uris: List<Uri>): EbookImportSummary = withContext(Dispatchers.IO) {
        val imported = ArrayList<EbookItem>()
        var duplicates = 0
        val unsupported = ArrayList<String>()
        val errors = ArrayList<String>()

        for (uri in uris) {
            runCatching {
                importSingleUri(context, uri)
            }.onSuccess { outcome ->
                when (outcome) {
                    is SingleImportOutcome.Imported -> imported += outcome.item
                    is SingleImportOutcome.Duplicate -> duplicates++
                    is SingleImportOutcome.Unsupported -> unsupported += outcome.name
                }
            }.onFailure { err ->
                errors += err.message ?: "导入失败"
            }
        }
        EbookImportSummary(imported, duplicates, unsupported, errors)
    }

    /**
     * Scans a user-authorized SAF directory tree (`ACTION_OPEN_DOCUMENT_TREE`) for EPUB, PDF, and TXT files.
     */
    suspend fun scanFolderTree(context: Context, treeUri: Uri, maxFiles: Int = 50): EbookImportSummary = withContext(Dispatchers.IO) {
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val candidateUris = ArrayList<Uri>()
        context.contentResolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext() && candidateUris.size < maxFiles) {
                val childId = cursor.getString(0) ?: continue
                val name = cursor.getString(1).orEmpty()
                val mime = cursor.getString(2).orEmpty()
                val fmt = EbookFormat.fromFileNameOrMime(name, mime)
                if (fmt.isNativelyReadable) {
                    candidateUris += DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                }
            }
        }
        importUris(context, candidateUris)
    }

    suspend fun importDownloadedFile(
        context: Context,
        localFile: File,
        fallbackTitle: String,
        format: EbookFormat,
        overrideCoverUrl: String = "",
        overrideAuthor: String = "",
        overrideDescription: String = "",
    ): EbookItem = withContext(Dispatchers.IO) {
        val mediaRoot = File(context.filesDir, "ebooks_media").apply { mkdirs() }
        val coverDir = File(context.filesDir, "ebooks_covers").apply { mkdirs() }
        when (format) {
            EbookFormat.EPUB -> {
                val parsed = EbookMetadataParser.parseEpub(localFile.readBytes(), fallbackTitle, localFile.absolutePath, mediaRoot)
                val finalItem = parsed.item.copy(
                    coverUrl = parsed.item.coverUrl.ifBlank { overrideCoverUrl },
                    author = if (parsed.item.author == "未知作者" && overrideAuthor.isNotBlank()) overrideAuthor else parsed.item.author,
                    description = parsed.item.description.ifBlank { overrideDescription },
                )
                registerParsedIntoUnifiedShelf(finalItem, parsed.chapters, parsed.contents)
                finalItem
            }
            EbookFormat.PDF -> {
                val (item, pageCount) = EbookMetadataParser.parsePdfFile(localFile, fallbackTitle, coverDir)
                val finalItem = item.copy(
                    coverUrl = item.coverUrl.ifBlank { overrideCoverUrl },
                    author = if (overrideAuthor.isNotBlank()) overrideAuthor else item.author,
                )
                registerPdfIntoUnifiedShelf(finalItem, pageCount)
                finalItem
            }
            EbookFormat.TXT -> {
                val parsed = EbookMetadataParser.parseTxtBytes(localFile.readBytes(), fallbackTitle, localFile.absolutePath)
                registerParsedIntoUnifiedShelf(parsed.item, parsed.chapters, parsed.contents)
                parsed.item
            }
            else -> throw IllegalArgumentException("暂不支持原生阅读 ${format.label} 格式")
        }
    }

    private sealed class SingleImportOutcome {
        data class Imported(val item: EbookItem) : SingleImportOutcome()
        data class Duplicate(val existingId: String) : SingleImportOutcome()
        data class Unsupported(val name: String) : SingleImportOutcome()
    }

    private suspend fun importSingleUri(context: Context, uri: Uri): SingleImportOutcome {
        val displayName = resolveName(context, uri)
        val mime = context.contentResolver.getType(uri).orEmpty()
        val format = EbookFormat.fromFileNameOrMime(displayName, mime)
        if (!format.isNativelyReadable) {
            return SingleImportOutcome.Unsupported("$displayName（${format.label} 暂不支持原生解析）")
        }

        val booksDir = File(context.filesDir, "ebooks_local").apply { mkdirs() }
        val mediaRoot = File(context.filesDir, "ebooks_media").apply { mkdirs() }
        val coverDir = File(context.filesDir, "ebooks_covers").apply { mkdirs() }
        val safeName = displayName.replace(Regex("[^A-Za-z0-9\\u4e00-\\u9fff._\\-]"), "_").ifBlank { "ebook.${format.ext}" }
        val destFile = File(booksDir, "${System.currentTimeMillis()}_$safeName")

        copyUriBounded(context, uri, destFile, maxImportBytes)
        val sha = EbookMetadataParser.sha256File(destFile)
        val existing = ebookDb.findExistingBookId(sha, "", "")
        if (existing != null && novelRepository.isInBookshelf(existing)) {
            destFile.delete()
            return SingleImportOutcome.Duplicate(existing)
        }

        val baseTitle = displayName.substringBeforeLast('.')
        return when (format) {
            EbookFormat.EPUB -> {
                val parsed = EbookMetadataParser.parseEpub(destFile.readBytes(), baseTitle, destFile.absolutePath, mediaRoot)
                registerParsedIntoUnifiedShelf(parsed.item, parsed.chapters, parsed.contents)
                SingleImportOutcome.Imported(parsed.item)
            }
            EbookFormat.PDF -> {
                val (item, pageCount) = EbookMetadataParser.parsePdfFile(destFile, baseTitle, coverDir)
                registerPdfIntoUnifiedShelf(item, pageCount)
                SingleImportOutcome.Imported(item)
            }
            EbookFormat.TXT -> {
                val parsed = EbookMetadataParser.parseTxtBytes(destFile.readBytes(), baseTitle, destFile.absolutePath)
                registerParsedIntoUnifiedShelf(parsed.item, parsed.chapters, parsed.contents)
                SingleImportOutcome.Imported(parsed.item)
            }
            else -> {
                destFile.delete()
                SingleImportOutcome.Unsupported(displayName)
            }
        }
    }

    private suspend fun registerParsedIntoUnifiedShelf(
        item: EbookItem,
        chapters: List<com.bilipure.music.core.novel.NovelChapter>,
        contents: List<com.bilipure.music.core.novel.NovelChapterContent>,
    ) {
        novelRepository.ensureInitialized()
        novelRepository.database.saveChapters(item.id, LocalBookImporter.LOCAL_SOURCE_ID, chapters)
        val maxCache = 256L * 1024L * 1024L
        contents.forEach { novelRepository.database.putCachedChapterContent(it, maxCache) }
        val shelfBook = item.toUnifiedShelfBook().copy(chapterCount = chapters.size, latestChapter = chapters.lastOrNull()?.title.orEmpty())
        novelRepository.addToBookshelf(shelfBook, groupName = "电子书")
        ebookDb.registerImportedFile(
            bookId = item.id,
            sha256 = item.fileSha256,
            isbn = item.isbn,
            normTitleAuthor = "${NovelDeduplicator.normalizeTitle(item.title)}::${NovelDeduplicator.normalizeAuthor(item.author)}",
            localFilePath = item.localFilePath,
            format = item.format,
        )
    }

    private suspend fun registerPdfIntoUnifiedShelf(item: EbookItem, pageCount: Int) {
        novelRepository.ensureInitialized()
        val shelfBook = item.toUnifiedShelfBook().copy(chapterCount = pageCount, latestChapter = "共 $pageCount 页")
        novelRepository.addToBookshelf(shelfBook, groupName = "电子书")
        ebookDb.registerImportedFile(
            bookId = item.id,
            sha256 = item.fileSha256,
            isbn = item.isbn,
            normTitleAuthor = "${NovelDeduplicator.normalizeTitle(item.title)}::${NovelDeduplicator.normalizeAuthor(item.author)}",
            localFilePath = item.localFilePath,
            format = EbookFormat.PDF,
        )
    }

    private fun resolveName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) return c.getString(0).orEmpty()
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifBlank { "ebook.epub" }
    }

    private fun copyUriBounded(context: Context, uri: Uri, dest: File, maxBytes: Int) {
        context.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { out ->
                val buf = ByteArray(16_384)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > maxBytes) {
                        dest.delete()
                        throw IllegalArgumentException("文件超过 ${maxBytes / (1024 * 1024)} MB 安全上限")
                    }
                    out.write(buf, 0, n)
                }
            }
        } ?: throw IllegalStateException("无法打开所选文件")
    }
}

/**
 * Authorized Public-Domain / OPDS Ebook Downloader:
 * - Downloads directly to app-private `filesDir/ebooks_downloads/` using cookie-free `NovelHttpClient`.
 * - Records download metadata and automatically imports natively supported formats into the unified bookshelf.
 */
class EbookDownloadManager(
    private val http: NovelHttpClient,
    private val ebookDb: EbookLibraryDatabase,
    private val importManager: EbookImportManager,
) {
    suspend fun downloadAndImport(
        context: Context,
        item: EbookItem,
        version: EbookVersion? = null,
        allowedDomains: List<String> = emptyList(),
    ): Result<EbookDownloadRecord> = withContext(Dispatchers.IO) {
        runCatching {
            val targetUrl = version?.downloadUrl?.takeIf { it.isNotBlank() } ?: item.downloadUrl
            val targetFormat = version?.format ?: item.format
            check(targetUrl.isNotBlank()) { "该书籍暂未提供直接下载地址" }
            check(targetFormat.isNativelyReadable) { "暂不支持下载并原生阅读 ${targetFormat.label} 格式" }

            val resp = http.get(
                url = targetUrl,
                allowedDomains = allowedDomains,
                timeoutMs = 30_000L,
                maxBytes = 48 * 1024 * 1024, // 48 MB cap for public-domain EPUB/PDF downloads
            )
            val dlDir = File(context.filesDir, "ebooks_downloads").apply { mkdirs() }
            val safeName = item.title.replace(Regex("[^A-Za-z0-9\\u4e00-\\u9fff._\\-]"), "_").take(40).ifBlank { "book" }
            val outFile = File(dlDir, "${System.currentTimeMillis()}_${safeName}.${targetFormat.ext}")
            outFile.writeBytes(resp.bodyBytes)

            val sha = EbookMetadataParser.sha256Hex(resp.bodyBytes)
            val importedItem = importManager.importDownloadedFile(
                context = context,
                localFile = outFile,
                fallbackTitle = item.title,
                format = targetFormat,
                overrideCoverUrl = item.coverUrl,
                overrideAuthor = item.author,
                overrideDescription = item.description,
            )

            val rec = EbookDownloadRecord(
                id = "dl_${sha.take(12)}_${System.currentTimeMillis()}",
                ebookId = importedItem.id,
                title = importedItem.title,
                author = importedItem.author,
                format = targetFormat,
                localFilePath = outFile.absolutePath,
                fileSizeBytes = outFile.length(),
                sha256 = sha,
                sourceName = item.sourceName,
            )
            ebookDb.upsertDownload(rec)
            rec
        }
    }
}
