package com.bilipure.music.ui.screens.novel

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.ebook.EbookItem
import com.bilipure.music.core.ebook.EbookRepository
import com.bilipure.music.core.ebook.EbookSourceManager
import com.bilipure.music.core.novel.NovelBook
import com.bilipure.music.core.novel.NovelRepository
import com.bilipure.music.core.novel.NovelShelfBook
import com.bilipure.music.core.novel.NovelShelfSortMode
import com.bilipure.music.core.novel.NovelShelfViewMode
import com.bilipure.music.core.novel.NovelWebSite
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.launch
import java.util.UUID

private val NOVEL_CHANNELS = listOf("小说", "书架")
private fun novelRouteLabel(index: Int): String =
    "线路" + (listOf("一", "二", "三", "四", "五", "六", "七", "八", "九", "十").getOrNull(index) ?: (index + 1).toString())

/**
 * Streamlined Novel Module Home:
 * - Only 2 focused channels via [HorizontalPager]:
 *   - Page 0: 「书站」— Direct website cards powered by MikuMiku's built-in Chromium browser (tap to open immediately,
 *     with full Add / Edit / Delete / Reset management).
 *   - Page 1: 「书架」— Local TXT / EPUB / PDF bookshelf with native reading progress & offline support.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovelHomeScreen(
    repository: NovelRepository,
    ebookRepository: EbookRepository? = null,
    preferences: AppPreferences,
    initialChannel: Int = 0,
    onChannelChanged: (Int) -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenEbookSearch: () -> Unit = {},
    onOpenEbookDetail: (EbookItem) -> Unit = {},
    onOpenEbookSourceManager: () -> Unit = {},
    onOpenInAppBrowser: (url: String, title: String) -> Unit = { _, _ -> },
    onOpenDetail: (NovelBook) -> Unit,
    onOpenReader: (book: NovelBook, sourceId: String, chapterIndex: Int, charOffset: Int) -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val bookshelf by repository.bookshelf.collectAsState()
    val history by repository.history.collectAsState()
    val webSites by preferences.novelWebSites.collectAsState()

    val pagerState = rememberPagerState(initialPage = initialChannel.coerceIn(0, NOVEL_CHANNELS.lastIndex)) { NOVEL_CHANNELS.size }

    var showMoreSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var editingSite by remember { mutableStateOf<NovelWebSite?>(null) }
    var showSiteEditorDialog by remember { mutableStateOf(false) }
    var isImportingLocal by remember { mutableStateOf(false) }

    // SAF local TXT / EPUB / PDF importer
    val localBookPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            isImportingLocal = true
            scope.launch {
                if (ebookRepository != null) {
                    val summary = ebookRepository.importLocalUris(context, listOf(uri))
                    isImportingLocal = false
                    val imported = summary.importedBooks.firstOrNull()
                    when {
                        imported != null -> {
                            Toast.makeText(context, "已导入《${imported.title}》到书架", Toast.LENGTH_SHORT).show()
                            pagerState.animateScrollToPage(1)
                        }
                        summary.duplicateCount > 0 -> {
                            Toast.makeText(context, "该书籍已在书架中", Toast.LENGTH_SHORT).show()
                            pagerState.animateScrollToPage(1)
                        }
                        else -> {
                            val fallback = repository.importLocalBook(context, uri)
                            fallback.onSuccess { entry ->
                                Toast.makeText(context, "已导入《${entry.book.title}》（${entry.totalChapters} 章）", Toast.LENGTH_SHORT).show()
                                pagerState.animateScrollToPage(1)
                            }.onFailure { err ->
                                val msg = summary.unsupportedFiles.firstOrNull() ?: summary.errors.firstOrNull() ?: err.message ?: "导入失败"
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                } else {
                    val res = repository.importLocalBook(context, uri)
                    isImportingLocal = false
                    res.onSuccess { entry ->
                        Toast.makeText(context, "已导入《${entry.book.title}》（${entry.totalChapters} 章）", Toast.LENGTH_SHORT).show()
                        pagerState.animateScrollToPage(1)
                    }.onFailure { err ->
                        Toast.makeText(context, "导入失败：${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        repository.ensureInitialized()
    }
    LaunchedEffect(pagerState.currentPage) {
        onChannelChanged(pagerState.currentPage)
    }

    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.feedPageBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // 1. Minimalist Top Bar: [返回]   小说   [+ 添加/导入] [更多]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = palette.textPrimary, modifier = Modifier.size(22.dp))
            }

            Text(
                text = "阅读专区",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable {
                            if (pagerState.currentPage == 0) {
                                editingSite = null
                                showSiteEditorDialog = true
                            } else {
                                localBookPicker.launch(arrayOf("text/plain", "application/epub+zip", "application/pdf", "*/*"))
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = if (pagerState.currentPage == 0) "添加网站" else "导入本地书籍",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable { showMoreSheet = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "更多", tint = palette.textPrimary, modifier = Modifier.size(21.dp))
                }
            }
        }

        // 2. Reading tabs with direct access to Z-Library.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val currentFloat = pagerState.currentPage + pagerState.currentPageOffsetFraction
            (NOVEL_CHANNELS + "Z-Library").forEachIndexed { idx, label ->
                val externalTab = idx == NOVEL_CHANNELS.size
                val proximity = if (externalTab) 0f else (1f - kotlin.math.abs(currentFloat - idx)).coerceIn(0f, 1f)
                val textColor = lerp(palette.textSecondary, palette.accent, proximity)
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            if (externalTab) {
                                val url = ebookRepository?.sources?.value
                                    ?.firstOrNull { it.id == EbookSourceManager.SOURCE_ZLIB_OFFICIAL }
                                    ?.baseUrl?.takeIf { it.isNotBlank() } ?: "https://z-lib.by/"
                                onOpenInAppBrowser(url, "Z-Library")
                            } else {
                                scope.launch { pagerState.animateScrollToPage(idx) }
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = label,
                        fontSize = 14.5.sp,
                        fontWeight = if (proximity > 0.55f) FontWeight.Bold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width((22f * proximity).dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(palette.accent.copy(alpha = proximity)),
                    )
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = palette.divider)

        if (isImportingLocal) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.accentSoft)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(strokeWidth = 2.dp, color = palette.accent, modifier = Modifier.size(16.dp))
                Text("正在解析本地书籍目录与章节，请稍候…", fontSize = 12.5.sp, color = palette.accent)
            }
        }

        // 3. Swipeable 2-Channel Pager
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { page ->
            when (page) {
                0 -> NovelWebSitesPane(
                    sites = webSites,
                    onOpenSite = { site -> onOpenInAppBrowser(site.url, novelRouteLabel(webSites.indexOf(site).coerceAtLeast(0))) },
                    onAddSite = {
                        editingSite = null
                        showSiteEditorDialog = true
                    },
                    onEditSite = { site ->
                        editingSite = site
                        showSiteEditorDialog = true
                    },
                    onDeleteSite = { site ->
                        preferences.deleteNovelWebSite(site.id)
                        Toast.makeText(context, "已移除「${site.name}」", Toast.LENGTH_SHORT).show()
                    },
                    onResetDefaults = {
                        preferences.resetNovelWebSites()
                        Toast.makeText(context, "已恢复默认小说入口", Toast.LENGTH_SHORT).show()
                    },
                )

                1 -> NovelBookshelfPane(
                    bookshelf = bookshelf,
                    repository = repository,
                    onOpenReader = onOpenReader,
                    onOpenDetail = onOpenDetail,
                    onImportLocal = {
                        localBookPicker.launch(arrayOf("text/plain", "application/epub+zip", "application/pdf", "*/*"))
                    },
                    onGoSites = { scope.launch { pagerState.animateScrollToPage(0) } },
                )
            }
        }
    }

    // Add / Edit Direct WebSite Dialog
    if (showSiteEditorDialog) {
        NovelWebSiteEditorDialog(
            initial = editingSite,
            onDismiss = { showSiteEditorDialog = false },
            onSave = { name, url, note ->
                val normalized = NovelWebSite.normalizeUrl(url)
                if (!normalized.startsWith("https://", ignoreCase = true) && !normalized.startsWith("http://", ignoreCase = true)) {
                    Toast.makeText(context, "请输入有效的网站链接", Toast.LENGTH_SHORT).show()
                    return@NovelWebSiteEditorDialog
                }
                val target = editingSite?.copy(
                    name = name.trim(),
                    url = normalized,
                    note = note.trim(),
                ) ?: NovelWebSite(
                    id = "site_${UUID.randomUUID().toString().take(8)}",
                    name = name.trim(),
                    url = normalized,
                    note = note.trim().ifBlank { "内置浏览器直达 · 支持阅读模式" },
                    isBuiltIn = false,
                )
                preferences.upsertNovelWebSite(target)
                showSiteEditorDialog = false
                Toast.makeText(context, if (editingSite != null) "已保存修改" else "已添加「${target.name.ifBlank { target.hostLabel }}」", Toast.LENGTH_SHORT).show()
            },
        )
    }

    // More Menu Bottom Sheet
    if (showMoreSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMoreSheet = false },
            containerColor = if (palette.isDark) palette.bgSurface else Color.White,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("小说工具与管理", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                NovelMoreRow(Icons.Rounded.Add, "添加小说网站", "添加到「小说」列表，点击直接用内置浏览器访问") {
                    showMoreSheet = false
                    editingSite = null
                    showSiteEditorDialog = true
                }
                NovelMoreRow(Icons.Rounded.FileUpload, "导入本地 TXT / EPUB / PDF", "支持自动识别编码、章节切分与原生离线阅读") {
                    showMoreSheet = false
                    localBookPicker.launch(arrayOf("text/plain", "application/epub+zip", "application/pdf", "*/*"))
                }
                NovelMoreRow(Icons.Rounded.History, "本地阅读历史（${history.size} 本）", "查看最近阅读记录并一键续读") {
                    showMoreSheet = false
                    showHistorySheet = true
                }
                NovelMoreRow(Icons.Rounded.Refresh, "恢复默认小说入口", "重新恢复笔趣阁02、66lai、ncjjjz 默认入口") {
                    showMoreSheet = false
                    preferences.resetNovelWebSites()
                    Toast.makeText(context, "已恢复默认小说入口", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Reading History Sheet
    if (showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            containerColor = if (palette.isDark) palette.bgSurface else Color.White,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(480.dp)
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("阅读历史", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    if (history.isNotEmpty()) {
                        Text(
                            text = "清空",
                            fontSize = 13.sp,
                            color = palette.accent,
                            modifier = Modifier.clickable {
                                scope.launch { repository.clearHistory() }
                            },
                        )
                    }
                }
                if (history.isEmpty()) {
                    NovelEmptyStateCard("暂无阅读记录", "导入并阅读本地书籍后将自动记录进度")
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(history, key = { it.unifiedId }) { h ->
                            NovelListRowCard(
                                book = h.book.copy(
                                    latestChapter = if (h.lastChapterTitle.isNotBlank()) "上次读到：${h.lastChapterTitle}" else h.book.latestChapter,
                                ),
                                onClick = {
                                    showHistorySheet = false
                                    onOpenReader(h.book, h.book.sourceId, h.lastChapterIndex, h.charOffset)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NovelWebSitesPane(
    sites: List<NovelWebSite>,
    onOpenSite: (NovelWebSite) -> Unit,
    onAddSite: () -> Unit,
    onEditSite: (NovelWebSite) -> Unit,
    onDeleteSite: (NovelWebSite) -> Unit,
    onResetDefaults: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    var pendingDeleteSite by remember { mutableStateOf<NovelWebSite?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (sites.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NovelEmptyStateCard(
                        title = "还没有书站",
                        subtitle = "点击下方按钮添加你常用的小说网站，随时用内置浏览器一键直达",
                        actionLabel = "添加网站",
                        onAction = onAddSite,
                    )
                    Text(
                        text = "恢复默认小说入口",
                        fontSize = 13.sp,
                        color = palette.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onResetDefaults)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        } else {
            itemsIndexed(sites, key = { _, site -> site.id }) { index, site ->
                val shape = RoundedCornerShape(16.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressableScale(0.98f)
                        .clip(shape)
                        .background(if (palette.isDark) palette.bgSurface else Color.White)
                        .border(0.6.dp, palette.glassBorder, shape)
                        .clickable { onOpenSite(site) }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Language, contentDescription = null,
                            tint = palette.accent, modifier = Modifier.size(22.dp))
                    }

                    Text(
                        text = novelRouteLabel(index),
                        modifier = Modifier.weight(1f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable { onEditSite(site) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "编辑", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable { pendingDeleteSite = site },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", tint = palette.textMuted, modifier = Modifier.size(17.dp))
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "打开",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }

    pendingDeleteSite?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSite = null },
            containerColor = palette.bgSurface,
            title = { Text("移除书站", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = { Text("确定要从书站列表移除「${target.name}」吗？后续可随时重新添加或恢复默认。", fontSize = 13.sp, color = palette.textSecondary) },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSite = null }) {
                    Text("取消", color = palette.textSecondary)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDeleteSite = null
                    onDeleteSite(target)
                }) {
                    Text("移除", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
private fun NovelWebSiteEditorDialog(
    initial: NovelWebSite?,
    onDismiss: () -> Unit,
    onSave: (name: String, url: String, note: String) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    var nameInput by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var urlInput by remember(initial) { mutableStateOf(initial?.url.orEmpty()) }
    var noteInput by remember(initial) { mutableStateOf(initial?.note.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgSurface,
        title = {
            Text(
                text = if (initial != null) "编辑书站" else "添加小说网站",
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("网站名称") },
                    placeholder = { Text("例如：笔趣阁 / 轻小说站") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("网站地址（URL）") },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text("备注（可选）") },
                    placeholder = { Text("例如：内置浏览器直达") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = palette.textSecondary)
            }
        },
        confirmButton = {
            TextButton(
                enabled = urlInput.trim().isNotBlank(),
                onClick = { onSave(nameInput, urlInput, noteInput) },
            ) {
                Text("保存", color = palette.accent, fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
private fun NovelBookshelfPane(
    bookshelf: List<NovelShelfBook>,
    repository: NovelRepository,
    onOpenReader: (NovelBook, String, Int, Int) -> Unit,
    onOpenDetail: (NovelBook) -> Unit,
    onImportLocal: () -> Unit,
    onGoSites: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var viewMode by remember { mutableStateOf(NovelShelfViewMode.GRID) }
    var sortMode by remember { mutableStateOf(NovelShelfSortMode.RECENT_READ) }
    var selectedGroup by remember { mutableStateOf("全部") }
    var batchMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateMapOf<String, Boolean>() }
    var isRefreshingUpdates by remember { mutableStateOf(false) }

    val groups = remember(bookshelf) {
        listOf("全部") + bookshelf.map { it.groupName }.distinct()
    }

    val filtered = remember(bookshelf, selectedGroup, sortMode) {
        val base = if (selectedGroup == "全部") bookshelf else bookshelf.filter { it.groupName == selectedGroup }
        val comparator = when (sortMode) {
            NovelShelfSortMode.RECENT_READ -> compareByDescending<NovelShelfBook> { it.isPinned }.thenByDescending { it.lastReadAtMs }.thenByDescending { it.addedAtMs }
            NovelShelfSortMode.RECENT_UPDATE -> compareByDescending<NovelShelfBook> { it.isPinned }.thenByDescending { it.hasUnreadUpdate }.thenByDescending { it.lastUpdatedAtMs }
            NovelShelfSortMode.PROGRESS -> compareByDescending<NovelShelfBook> { it.isPinned }.thenByDescending { it.progressPercent }
            NovelShelfSortMode.ADDED_AT -> compareByDescending<NovelShelfBook> { it.isPinned }.thenByDescending { it.addedAtMs }
        }
        base.sortedWith(comparator)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(groups) { grp ->
                    val sel = grp == selectedGroup
                    Text(
                        text = grp,
                        fontSize = 12.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (sel) palette.onAccent else palette.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (sel) palette.accent else palette.softPillBg)
                            .clickable { selectedGroup = grp }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = sortMode.labelZh,
                    fontSize = 11.5.sp,
                    color = palette.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.softPillBg)
                        .clickable {
                            val vals = NovelShelfSortMode.entries
                            sortMode = vals[(vals.indexOf(sortMode) + 1) % vals.size]
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .clickable {
                            viewMode = if (viewMode == NovelShelfViewMode.GRID) NovelShelfViewMode.LIST else NovelShelfViewMode.GRID
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (viewMode == NovelShelfViewMode.GRID) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                        contentDescription = "切换视图",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = if (batchMode) "完成" else "管理",
                    fontSize = 12.sp,
                    color = palette.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            batchMode = !batchMode
                            selectedIds.clear()
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }

        if (batchMode && selectedIds.any { it.value }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.accentSoft)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val chosen = selectedIds.filterValues { it }.keys.toList()
                Text("已选 ${chosen.size} 本", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.accent)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("置顶/取消", fontSize = 13.sp, color = palette.textPrimary, modifier = Modifier.clickable {
                        scope.launch {
                            chosen.forEach { repository.togglePinShelfBook(it) }
                            selectedIds.clear()
                            batchMode = false
                        }
                    })
                    Text("移出书架", fontSize = 13.sp, color = Color(0xFFEF4444), fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable {
                        scope.launch {
                            chosen.forEach { repository.removeFromBookshelf(it) }
                            selectedIds.clear()
                            batchMode = false
                        }
                    })
                }
            }
        }

        @OptIn(ExperimentalMaterial3Api::class)
        PullToRefreshBox(
            isRefreshing = isRefreshingUpdates,
            onRefresh = {
                isRefreshingUpdates = true
                scope.launch {
                    val count = runCatching { repository.checkShelfUpdates() }.getOrDefault(0)
                    isRefreshingUpdates = false
                    Toast.makeText(context, if (count > 0) "发现 $count 本书有新章节" else "书架已是最新状态", Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.weight(1f),
        ) {
            if (filtered.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    NovelEmptyStateCard(
                        title = "书架还是空的",
                        subtitle = "导入本地 TXT / EPUB / PDF 电子书，或在「书站」用内置浏览器直接在线看",
                        actionLabel = "导入本地 TXT / EPUB / PDF",
                        onAction = onImportLocal,
                    )
                    Text(
                        text = "去书站逛逛",
                        fontSize = 13.sp,
                        color = palette.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onGoSites)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            } else if (viewMode == NovelShelfViewMode.GRID) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(filtered, key = { it.unifiedId }) { entry ->
                        val isSelected = selectedIds[entry.unifiedId] == true
                        Column(
                            modifier = Modifier
                                .pressableScale(0.96f)
                                .clickable {
                                    if (batchMode) {
                                        selectedIds[entry.unifiedId] = !isSelected
                                    } else {
                                        onOpenReader(entry.book, entry.activeSourceId, entry.currentChapterIndex, entry.charOffset)
                                    }
                                },
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box {
                                NovelCoverImage(
                                    book = entry.book,
                                    modifier = Modifier.fillMaxWidth(),
                                    badgeText = when {
                                        entry.hasUnreadUpdate -> "更新"
                                        entry.isPinned -> "置顶"
                                        entry.book.localFormat.isNotBlank() -> entry.book.localFormat
                                        else -> null
                                    },
                                )
                                if (batchMode) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = if (isSelected) palette.accent else Color.White.copy(alpha = 0.7f),
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(6.dp)
                                            .size(20.dp),
                                    )
                                }
                            }
                            Text(
                                text = entry.book.title,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 16.sp,
                            )
                            Text(
                                text = if (entry.totalChapters > 0) {
                                    "已读 ${(entry.progressPercent * 100).toInt()}%"
                                } else {
                                    entry.book.author.ifBlank { "未开始" }
                                },
                                fontSize = 10.5.sp,
                                color = palette.textMuted,
                                maxLines = 1,
                            )
                        }
                    }
                    item {
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onImportLocal),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(128.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.softPillBg)
                                    .border(0.8.dp, palette.glassBorder, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "导入本地", tint = palette.textMuted, modifier = Modifier.size(28.dp))
                            }
                            Text("导入本地", fontSize = 12.sp, color = palette.textMuted)
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(filtered, key = { it.unifiedId }) { entry ->
                        val isSelected = selectedIds[entry.unifiedId] == true
                        NovelListRowCard(
                            book = entry.book.copy(
                                latestChapter = if (entry.currentChapterTitle.isNotBlank()) {
                                    "读至：${entry.currentChapterTitle}（${(entry.progressPercent * 100).toInt()}%）"
                                } else {
                                    entry.latestChapterTitle
                                },
                            ),
                            onClick = {
                                if (batchMode) {
                                    selectedIds[entry.unifiedId] = !isSelected
                                } else {
                                    onOpenReader(entry.book, entry.activeSourceId, entry.currentChapterIndex, entry.charOffset)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NovelMoreRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary)
            Text(subtitle, fontSize = 11.5.sp, color = palette.textMuted)
        }
    }
}
