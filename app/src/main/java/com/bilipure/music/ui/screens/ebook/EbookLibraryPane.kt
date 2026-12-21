package com.bilipure.music.ui.screens.ebook

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.ebook.EbookDownloadRecord
import com.bilipure.music.core.ebook.EbookItem
import com.bilipure.music.core.ebook.EbookLibraryFeed
import com.bilipure.music.core.ebook.EbookMetadataParser
import com.bilipure.music.core.ebook.EbookRepository
import com.bilipure.music.core.ebook.EbookSourceManager
import com.bilipure.music.core.novel.NovelBook
import com.bilipure.music.ui.screens.novel.NovelEmptyStateCard
import com.bilipure.music.ui.screens.novel.NovelHorizontalBookCard
import com.bilipure.music.ui.screens.novel.NovelSectionHeader
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.launch

/**
 * Ebook Library Channel Pane inside MikuMiku's Novel Module:
 * - Top 4 quick entries: [在线书库] [本地导入] [我的下载] [书库管理]
 * - Dedicated Z-Library Official Custom Tabs quick banner (transparently separated from OPDS catalogs)
 * - Unified Continue Reading + Recently Added Local Ebooks + Real OPDS/Public Domain categories:
 *   热门电子书 / 文学经典 / 计算机与编程 / 人文历史 / 心理与哲学 / 科学与技术.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EbookLibraryPane(
    ebookRepository: EbookRepository,
    onOpenEbookSearch: () -> Unit,
    onOpenEbookDetail: (EbookItem) -> Unit,
    onOpenSourceManager: () -> Unit,
    onOpenInAppBrowser: (url: String, title: String) -> Unit = { _, _ -> },
    onOpenShelfBookReader: (NovelBook, String, Int, Int) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val bookshelf by ebookRepository.novelRepository.bookshelf.collectAsState()
    val downloads by ebookRepository.downloads.collectAsState()
    val sources by ebookRepository.sources.collectAsState()

    val localEbooks = remember(bookshelf) {
        bookshelf.filter { it.book.isLocal || it.groupName == "电子书" }
    }
    val continueReadingEbooks = remember(localEbooks) {
        localEbooks.filter { it.lastReadAtMs > 0L }.sortedByDescending { it.lastReadAtMs }.take(6)
    }
    val recentAddedEbooks = remember(localEbooks) {
        localEbooks.sortedByDescending { it.addedAtMs }.take(8)
    }

    var feed by remember { mutableStateOf(EbookLibraryFeed()) }
    var isLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isImporting by remember { mutableStateOf(false) }

    var showImportOptionsSheet by remember { mutableStateOf(false) }
    var showDownloadsSheet by remember { mutableStateOf(false) }
    var pendingDeleteDownload by remember { mutableStateOf<EbookDownloadRecord?>(null) }

    // Batch multi-file SAF picker
    val batchFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            isImporting = true
            scope.launch {
                val sum = ebookRepository.importLocalUris(context, uris)
                isImporting = false
                val msg = buildString {
                    append("成功导入 ${sum.importedBooks.size} 本电子书")
                    if (sum.duplicateCount > 0) append("，跳过重复 ${sum.duplicateCount} 本")
                    if (sum.unsupportedFiles.isNotEmpty()) append("，暂不支持 ${sum.unsupportedFiles.size} 个文件")
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    // User-authorized SAF folder scanner (no MANAGE_EXTERNAL_STORAGE!)
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri != null) {
            isImporting = true
            scope.launch {
                val sum = ebookRepository.scanLocalFolder(context, treeUri)
                isImporting = false
                Toast.makeText(
                    context,
                    "扫描完成：新增导入 ${sum.importedBooks.size} 本，跳过重复 ${sum.duplicateCount} 本",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    fun load(force: Boolean) {
        scope.launch {
            if (force) isRefreshing = true else if (feed.popularBooks.isEmpty()) isLoading = true
            val res = runCatching { ebookRepository.loadLibraryFeed(forceRefresh = force) }.getOrNull()
            if (res != null) feed = res
            isLoading = false
            isRefreshing = false
        }
    }

    LaunchedEffect(Unit) {
        ebookRepository.ensureInitialized()
        load(force = false)
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { load(force = true) },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // 1. Top 4 Quick Actions: [在线书库] [本地导入] [我的下载] [书库管理]
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EbookQuickTile(Icons.Rounded.Search, "在线书库", Modifier.weight(1f), onOpenEbookSearch)
                    EbookQuickTile(Icons.Rounded.FileUpload, "本地导入", Modifier.weight(1f)) { showImportOptionsSheet = true }
                    EbookQuickTile(Icons.Rounded.CloudDownload, "我的下载", Modifier.weight(1f)) { showDownloadsSheet = true }
                    EbookQuickTile(Icons.Rounded.Dns, "书库管理", Modifier.weight(1f), onOpenSourceManager)
                }
            }

            if (isImporting) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accentSoft)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = palette.accent, modifier = Modifier.size(16.dp))
                        Text("正在解析本地电子书元数据、目录与封面…", fontSize = 12.5.sp, color = palette.accent)
                    }
                }
            }

            // 2. Z-Library Official Custom Tabs Card (compliant, user-controlled, zero credential proxying)
            item {
                val zlibSrc = sources.firstOrNull { it.id == EbookSourceManager.SOURCE_ZLIB_OFFICIAL }
                val targetUrl = zlibSrc?.baseUrl ?: "https://z-lib.by/"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .pressableScale(0.985f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (palette.isDark) palette.bgSurface else Color.White)
                        .border(0.6.dp, palette.glassBorder, RoundedCornerShape(14.dp))
                        .clickable { onOpenInAppBrowser(targetUrl, "Z-Library") }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Language, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Z-Library 原站访问（内置浏览器）", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                        Text(
                            text = "直达内置浏览器安全浏览与下载 EPUB/PDF，下载完成后可一键加入 MikuMiku 统一书架",
                            fontSize = 11.5.sp,
                            color = palette.textMuted,
                            maxLines = 2,
                        )
                    }
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                }
            }

            // 3. Continue Reading Ebooks (shared unified shelf)
            if (continueReadingEbooks.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        NovelSectionHeader("继续阅读")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(continueReadingEbooks, key = { it.unifiedId }) { entry ->
                                NovelHorizontalBookCard(
                                    book = entry.book,
                                    badgeText = "${entry.book.localFormat} ${(entry.progressPercent * 100).toInt()}%",
                                    onClick = { onOpenShelfBookReader(entry.book, entry.activeSourceId, entry.currentChapterIndex, entry.charOffset) },
                                )
                            }
                        }
                    }
                }
            }

            // 4. Recently Added Local / Downloaded Ebooks
            if (recentAddedEbooks.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        NovelSectionHeader("最近添加（本地与已下载）", actionLabel = "导入更多", onAction = { showImportOptionsSheet = true })
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(recentAddedEbooks, key = { it.unifiedId }) { entry ->
                                NovelHorizontalBookCard(
                                    book = entry.book,
                                    badgeText = entry.book.localFormat,
                                    onClick = { onOpenShelfBookReader(entry.book, entry.activeSourceId, entry.currentChapterIndex, entry.charOffset) },
                                )
                            }
                        }
                    }
                }
            }

            feed.warningMessage?.let { warn ->
                item {
                    Text(
                        text = warn,
                        fontSize = 12.sp,
                        color = palette.textMuted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.softPillBg)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            if (isLoading && feed.popularBooks.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(strokeWidth = 2.5.dp, color = palette.accent, modifier = Modifier.size(26.dp))
                            Text("正在连接 OPDS 与公版电子书库…", fontSize = 12.5.sp, color = palette.textMuted)
                        }
                    }
                }
            }

            // 5. Real OPDS & Public Domain Sections (ONLY rendered when real data is present!)
            val sections = listOf(
                "热门电子书（OPDS / 公版）" to feed.popularBooks,
                "文学经典" to feed.literatureBooks,
                "计算机与编程" to feed.csBooks,
                "人文历史" to feed.historyBooks,
                "心理与哲学" to feed.philosophyBooks,
                "科学与技术" to feed.scienceBooks,
            )
            sections.forEach { (secTitle, books) ->
                if (books.isNotEmpty()) {
                    item(key = secTitle) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            NovelSectionHeader(secTitle, actionLabel = "搜索更多", onAction = onOpenEbookSearch)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(books, key = { it.id }) { item ->
                                    NovelHorizontalBookCard(
                                        book = item.toUnifiedShelfBook(),
                                        badgeText = item.format.label,
                                        onClick = { onOpenEbookDetail(item) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Local Import Options Bottom Sheet
    if (showImportOptionsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showImportOptionsSheet = false },
            containerColor = if (palette.isDark) palette.bgSurface else Color.White,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("导入本地电子书（自动去重）", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                Text("原生支持 EPUB（含插图）、PDF、TXT；自动校验 SHA-256 哈希与 ISBN 防止重复导入。", fontSize = 12.sp, color = palette.textMuted)

                EbookSheetActionRow(
                    icon = Icons.Rounded.FileUpload,
                    title = "批量选择电子书文件",
                    subtitle = "通过系统文件选择器一次勾选多本 EPUB / PDF / TXT",
                ) {
                    showImportOptionsSheet = false
                    batchFilePicker.launch(arrayOf("application/epub+zip", "application/pdf", "text/plain", "*/*"))
                }
                EbookSheetActionRow(
                    icon = Icons.Rounded.FolderOpen,
                    title = "扫描授权文件夹",
                    subtitle = "仅访问你主动授权的目录，不申请全部文件访问权限",
                ) {
                    showImportOptionsSheet = false
                    folderPicker.launch(null)
                }
            }
        }
    }

    // My Downloads Bottom Sheet
    if (showDownloadsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDownloadsSheet = false },
            containerColor = if (palette.isDark) palette.bgSurface else Color.White,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(460.dp)
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("我的下载（${downloads.size}）", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                if (downloads.isEmpty()) {
                    NovelEmptyStateCard("暂无下载记录", "在电子书详情页下载公版或 OPDS 电子书后会自动出现在此处并加入书架")
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(downloads, key = { it.id }) { rec ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.softPillBg)
                                    .clickable {
                                        val shelfEntry = ebookRepository.novelRepository.getShelfEntry(rec.ebookId)
                                        if (shelfEntry != null) {
                                            showDownloadsSheet = false
                                            onOpenShelfBookReader(shelfEntry.book, shelfEntry.activeSourceId, shelfEntry.currentChapterIndex, shelfEntry.charOffset)
                                        }
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(rec.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${rec.format.label} · ${EbookMetadataParser.formatFileSize(rec.fileSizeBytes)} · ${rec.sourceName}",
                                        fontSize = 11.5.sp,
                                        color = palette.textMuted,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "删除",
                                    tint = Color(0xFFEF4444),
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clickable { pendingDeleteDownload = rec },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Separate "Remove Record Only" vs "Also Delete Local File" dialog!
    pendingDeleteDownload?.let { rec ->
        AlertDialog(
            onDismissRequest = { pendingDeleteDownload = null },
            title = { Text("管理已下载电子书", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = { Text("请选择仅删除下载记录，还是同时删除应用私有目录中的本地文件《${rec.title}》？", fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    pendingDeleteDownload = null
                    scope.launch { ebookRepository.deleteDownloadRecord(rec, deleteLocalFile = true) }
                }) { Text("同时删除文件", color = Color(0xFFEF4444)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingDeleteDownload = null
                    scope.launch { ebookRepository.deleteDownloadRecord(rec, deleteLocalFile = false) }
                }) { Text("仅移除记录") }
            },
        )
    }
}

@Composable
private fun EbookQuickTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .pressableScale(0.96f)
            .clip(shape)
            .background(if (palette.isDark) palette.bgSurface else Color.White)
            .border(0.6.dp, palette.glassBorder, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = label, tint = palette.accent, modifier = Modifier.size(20.dp))
        Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary, maxLines = 1)
    }
}

@Composable
private fun EbookSheetActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.softPillBg)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
            Text(subtitle, fontSize = 11.5.sp, color = palette.textMuted)
        }
    }
}
