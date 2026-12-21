package com.bilipure.music.ui.screens.novel

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.novel.NovelBook
import com.bilipure.music.core.novel.NovelBookSource
import com.bilipure.music.core.novel.NovelCategory
import com.bilipure.music.core.novel.NovelDiscoveryBundle
import com.bilipure.music.core.novel.NovelReaderConfig
import com.bilipure.music.core.novel.NovelRepository
import com.bilipure.music.core.novel.NovelShelfBook
import com.bilipure.music.core.novel.NovelShelfSortMode
import com.bilipure.music.core.novel.NovelShelfViewMode
import com.bilipure.music.core.novel.NovelSourceCheckResult
import com.bilipure.music.core.novel.NovelSourceType
import com.bilipure.music.core.ebook.EbookItem
import com.bilipure.music.core.ebook.EbookRepository
import com.bilipure.music.core.novel.NovelUpdateWorker
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.ui.screens.ebook.EbookLibraryPane
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.launch

private val NOVEL_CHANNELS = listOf("书架", "精选", "分类", "排行榜", "电子书", "书源")

/**
 * Independent Full-Screen Novel + Ebook Module Home:
 * - Top minimal bar: `[返回]     小说 / 电子书库          [搜索] [更多/管理]`
 * - 6 swipeable channels via [HorizontalPager] with finger-tracked indicator:
 *   `书架 ｜ 精选 ｜ 分类 ｜ 排行榜 ｜ 电子书 ｜ 书源`
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovelHomeScreen(
    repository: NovelRepository,
    ebookRepository: EbookRepository? = null,
    preferences: AppPreferences,
    initialChannel: Int = 1, // Default to 「精选」 or 「书架」 if shelf non-empty
    onChannelChanged: (Int) -> Unit = {},
    onOpenSearch: () -> Unit,
    onOpenEbookSearch: () -> Unit = onOpenSearch,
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
    val sources by repository.sources.collectAsState()
    val readerConfig by preferences.novelReaderConfig.collectAsState()

    val pagerState = rememberPagerState(initialPage = initialChannel.coerceIn(0, NOVEL_CHANNELS.lastIndex)) { NOVEL_CHANNELS.size }

    var showMoreSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showUpdateSettingsSheet by remember { mutableStateOf(false) }
    var isImportingLocal by remember { mutableStateOf(false) }

    // SAF local TXT / EPUB importer
    val localBookPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            isImportingLocal = true
            scope.launch {
                val res = repository.importLocalBook(context, uri)
                isImportingLocal = false
                res.onSuccess { entry ->
                    Toast.makeText(context, "已导入《${entry.book.title}》（${entry.totalChapters} 章）", Toast.LENGTH_SHORT).show()
                    pagerState.animateScrollToPage(0)
                }.onFailure { err ->
                    Toast.makeText(context, "导入失败：${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // SAF local JSON BookSource importer
    val jsonSourcePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                }.getOrDefault("")
                val result = repository.sourceManager.importFromJsonText(raw)
                val msg = buildString {
                    append("成功导入 ${result.imported.size} 个书源")
                    if (result.skippedWarnings.isNotEmpty()) {
                        append("，跳过 ${result.skippedWarnings.size} 条：${result.skippedWarnings.first()}")
                    }
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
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
        // 1. Minimalist Top Bar: [返回]  小说  [搜索] [更多]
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
                text = if (pagerState.currentPage == 4) "电子书库" else "小说",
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
                            if (pagerState.currentPage == 4) onOpenEbookSearch() else onOpenSearch()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = "搜索", tint = palette.textPrimary, modifier = Modifier.size(21.dp))
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable {
                            if (pagerState.currentPage == 4) onOpenEbookSourceManager() else showMoreSheet = true
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "更多", tint = palette.textPrimary, modifier = Modifier.size(21.dp))
                }
            }
        }

        // 2. 6-Channel Tab Row with smooth finger-tracked color & indicator
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val currentFloat = pagerState.currentPage + pagerState.currentPageOffsetFraction
            NOVEL_CHANNELS.forEachIndexed { idx, label ->
                val proximity = (1f - kotlin.math.abs(currentFloat - idx)).coerceIn(0f, 1f)
                val textColor = lerp(palette.textSecondary, palette.accent, proximity)
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { scope.launch { pagerState.animateScrollToPage(idx) } }
                        .padding(horizontal = 6.dp, vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = label,
                        fontSize = 13.5.sp,
                        fontWeight = if (proximity > 0.55f) FontWeight.Bold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width((18f * proximity).dp)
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

        // 3. Swipeable Channel Pages
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { page ->
            when (page) {
                0 -> NovelBookshelfPane(
                    bookshelf = bookshelf,
                    repository = repository,
                    onOpenReader = onOpenReader,
                    onOpenDetail = onOpenDetail,
                    onImportLocal = { localBookPicker.launch(arrayOf("text/plain", "application/epub+zip", "*/*")) },
                    onGoDiscover = { scope.launch { pagerState.animateScrollToPage(1) } },
                )
                1 -> NovelFeaturedPane(
                    repository = repository,
                    bookshelf = bookshelf,
                    history = history,
                    onOpenDetail = onOpenDetail,
                    onOpenReader = onOpenReader,
                    onOpenCategory = { scope.launch { pagerState.animateScrollToPage(2) } },
                    onOpenRanking = { scope.launch { pagerState.animateScrollToPage(3) } },
                )
                2 -> NovelCategoryPane(
                    repository = repository,
                    onOpenDetail = onOpenDetail,
                )
                3 -> NovelRankingPane(
                    repository = repository,
                    onOpenDetail = onOpenDetail,
                )
                4 -> if (ebookRepository != null) {
                    EbookLibraryPane(
                        ebookRepository = ebookRepository,
                        onOpenEbookSearch = onOpenEbookSearch,
                        onOpenEbookDetail = onOpenEbookDetail,
                        onOpenSourceManager = onOpenEbookSourceManager,
                        onOpenInAppBrowser = onOpenInAppBrowser,
                        onOpenShelfBookReader = onOpenReader,
                    )
                } else {
                    NovelEmptyStateCard("电子书库初始化中", "请稍候…")
                }
                5 -> NovelSourcePane(
                    sources = sources,
                    repository = repository,
                    onImportJsonFile = { jsonSourcePicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                )
            }
        }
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
                NovelMoreRow(Icons.Rounded.FileUpload, "导入本地 TXT / EPUB", "支持自动识别编码、章节切分与离线阅读") {
                    showMoreSheet = false
                    localBookPicker.launch(arrayOf("text/plain", "application/epub+zip", "*/*"))
                }
                NovelMoreRow(Icons.Rounded.History, "阅读历史（${history.size} 本）", "查看最近阅读记录并一键续读") {
                    showMoreSheet = false
                    showHistorySheet = true
                }
                NovelMoreRow(Icons.Rounded.Settings, "追更与缓存设置", "自动检查更新、仅 Wi-Fi、预加载与缓存清理") {
                    showMoreSheet = false
                    showUpdateSettingsSheet = true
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
                    NovelEmptyStateCard("暂无阅读记录", "开始阅读任意书籍后将自动记录进度")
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

    // Background Update & Cache Settings Sheet
    if (showUpdateSettingsSheet) {
        val cacheMb = remember(showUpdateSettingsSheet) {
            String.format("%.2f MB", repository.totalCacheBytes() / (1024.0 * 1024.0))
        }
        ModalBottomSheet(
            onDismissRequest = { showUpdateSettingsSheet = false },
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
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("追更与缓存设置", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                NovelToggleSettingRow("自动后台追更（WorkManager）", readerConfig.autoCheckUpdates) {
                    val updated = readerConfig.copy(autoCheckUpdates = it)
                    preferences.updateNovelReaderConfig(updated)
                    NovelUpdateWorker.syncSchedule(context, updated)
                }
                NovelToggleSettingRow("仅在 Wi-Fi 下检查更新", readerConfig.wifiOnlyUpdates) {
                    val updated = readerConfig.copy(wifiOnlyUpdates = it)
                    preferences.updateNovelReaderConfig(updated)
                    NovelUpdateWorker.syncSchedule(context, updated)
                }
                NovelToggleSettingRow("允许静默预加载后续 2 章", readerConfig.allowBackgroundPreload) {
                    preferences.updateNovelReaderConfig(readerConfig.copy(allowBackgroundPreload = it))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("章节文本缓存", fontSize = 14.sp, color = palette.textPrimary)
                        Text("当前已用 $cacheMb（上限 ${readerConfig.maxCacheMb} MB）", fontSize = 11.5.sp, color = palette.textMuted)
                    }
                    Text(
                        text = "清理缓存",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accentSoft)
                            .clickable {
                                repository.clearAllCache()
                                Toast.makeText(context, "已清理小说章节缓存（不影响书架与进度）", Toast.LENGTH_SHORT).show()
                                showUpdateSettingsSheet = false
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun NovelBookshelfPane(
    bookshelf: List<NovelShelfBook>,
    repository: NovelRepository,
    onOpenReader: (NovelBook, String, Int, Int) -> Unit,
    onOpenDetail: (NovelBook) -> Unit,
    onImportLocal: () -> Unit,
    onGoDiscover: () -> Unit,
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
        // Group + Toolbar Row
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
                        subtitle = "去「精选」发现公版好书，或导入本地 TXT / EPUB 电子书",
                        actionLabel = "导入本地 TXT / EPUB",
                        onAction = onImportLocal,
                    )
                    Text(
                        text = "去精选频道看看",
                        fontSize = 13.sp,
                        color = palette.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onGoDiscover)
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
                        // Quick "+ Local Import" tile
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NovelFeaturedPane(
    repository: NovelRepository,
    bookshelf: List<NovelShelfBook>,
    history: List<com.bilipure.music.core.novel.NovelHistoryEntry>,
    onOpenDetail: (NovelBook) -> Unit,
    onOpenReader: (NovelBook, String, Int, Int) -> Unit,
    onOpenCategory: () -> Unit,
    onOpenRanking: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val scope = rememberCoroutineScope()

    var bundle by remember { mutableStateOf(NovelDiscoveryBundle()) }
    var isLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }

    fun load(force: Boolean) {
        scope.launch {
            if (force) isRefreshing = true else if (bundle.heroFeatured.isEmpty()) isLoading = true
            val res = runCatching { repository.loadDiscovery(forceRefresh = force) }.getOrNull()
            if (res != null && (res.heroFeatured.isNotEmpty() || bundle.heroFeatured.isEmpty())) {
                bundle = res
            }
            isLoading = false
            isRefreshing = false
        }
    }

    LaunchedEffect(Unit) { load(force = false) }

    val continueReading = remember(bookshelf, history) {
        val fromShelf = bookshelf.filter { it.lastReadAtMs > 0L }.sortedByDescending { it.lastReadAtMs }.take(4)
        if (fromShelf.isNotEmpty()) {
            fromShelf.map { Triple(it.book, it.currentChapterIndex, it.charOffset) }
        } else {
            history.take(4).map { Triple(it.book, it.lastChapterIndex, it.charOffset) }
        }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { load(force = true) },
        modifier = Modifier.fillMaxSize(),
    ) {
        if (isLoading && bundle.heroFeatured.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(strokeWidth = 2.5.dp, color = palette.accent, modifier = Modifier.size(28.dp))
                    Text("正在加载公版开放书库…", fontSize = 13.sp, color = palette.textMuted)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                bundle.warningMessage?.let { warn ->
                    item {
                        Text(
                            text = warn,
                            fontSize = 12.sp,
                            color = palette.textMuted,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.softPillBg)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }

                // 1. Top Featured Hero Carousel
                if (bundle.heroFeatured.isNotEmpty()) {
                    item {
                        val heroPager = rememberPagerState { bundle.heroFeatured.size }
                        HorizontalPager(
                            state = heroPager,
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            pageSpacing = 12.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) { idx ->
                            val hero = bundle.heroFeatured[idx]
                            val shape = RoundedCornerShape(16.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(if (palette.isDark) palette.bgSurface else Color.White)
                                    .border(0.6.dp, palette.glassBorder, shape)
                                    .clickable { onOpenDetail(hero) }
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                NovelCoverImage(book = hero, modifier = Modifier.width(84.dp), cornerRadius = 10.dp)
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "精选推荐 · ${hero.category.labelZh}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.accent,
                                    )
                                    Text(
                                        text = hero.title,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = hero.author,
                                        fontSize = 12.sp,
                                        color = palette.textSecondary,
                                    )
                                    Text(
                                        text = hero.intro.ifBlank { hero.licenseNote },
                                        fontSize = 12.sp,
                                        color = palette.textMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        lineHeight = 17.sp,
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Continue Reading
                if (continueReading.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            NovelSectionHeader("继续阅读")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(continueReading, key = { it.first.unifiedId }) { (book, chIdx, offset) ->
                                    NovelHorizontalBookCard(
                                        book = book,
                                        badgeText = "第${chIdx + 1}章",
                                        onClick = { onOpenReader(book, book.sourceId, chIdx, offset) },
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Guess You Like (Personalized Engine)
                if (bundle.guessYouLike.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            NovelSectionHeader("猜你喜欢", actionLabel = "换一批", onAction = { load(force = true) })
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(bundle.guessYouLike, key = { it.unifiedId }) { book ->
                                    NovelHorizontalBookCard(book = book, onClick = { onOpenDetail(book) })
                                }
                            }
                        }
                    }
                }

                // 4. Genuine Popularity Books
                if (bundle.popularBooks.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            NovelSectionHeader("全站热门", actionLabel = "排行榜", onAction = onOpenRanking)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(bundle.popularBooks, key = { it.unifiedId }) { book ->
                                    NovelHorizontalBookCard(
                                        book = book,
                                        badgeText = book.popularityLabel.takeIf { it.isNotBlank() },
                                        onClick = { onOpenDetail(book) },
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. High-Quality Completed Classics
                if (bundle.completedClassics.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            NovelSectionHeader("高质量完结", actionLabel = "全部分类", onAction = onOpenCategory)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(bundle.completedClassics, key = { it.unifiedId }) { book ->
                                    NovelHorizontalBookCard(book = book, onClick = { onOpenDetail(book) })
                                }
                            }
                        }
                    }
                }

                // 6. Fantasy / Wuxia / Light Novel Picks
                if (bundle.acgAndLightBooks.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            NovelSectionHeader("奇幻武侠与轻小说")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(bundle.acgAndLightBooks, key = { it.unifiedId }) { book ->
                                    NovelHorizontalBookCard(book = book, onClick = { onOpenDetail(book) })
                                }
                            }
                        }
                    }
                }

                // 7. Dynamic Personalized Genre Section
                if (bundle.personalizedBooks.isNotEmpty() && bundle.personalizedTitle.isNotBlank()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            NovelSectionHeader(bundle.personalizedTitle)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(bundle.personalizedBooks, key = { it.unifiedId }) { book ->
                                    NovelHorizontalBookCard(book = book, onClick = { onOpenDetail(book) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NovelCategoryPane(
    repository: NovelRepository,
    onOpenDetail: (NovelBook) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    var selectedCategory by remember { mutableStateOf(NovelCategory.XUANHUAN) }
    var books by remember { mutableStateOf<List<NovelBook>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(selectedCategory) {
        isLoading = true
        books = runCatching { repository.loadCategoryBooks(selectedCategory, 1) }.getOrDefault(emptyList())
        isLoading = false
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(NovelCategory.entries) { cat ->
                val sel = cat == selectedCategory
                Text(
                    text = cat.labelZh,
                    fontSize = 12.5.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    color = if (sel) palette.onAccent else palette.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (sel) palette.accent else palette.softPillBg)
                        .clickable { selectedCategory = cat }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(strokeWidth = 2.5.dp, color = palette.accent, modifier = Modifier.size(26.dp))
            }
        } else if (books.isEmpty()) {
            NovelEmptyStateCard("该分类暂未加载到书目", "可切换其他分类或使用顶部聚合搜索")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(books, key = { it.unifiedId }) { book ->
                    NovelListRowCard(book = book, onClick = { onOpenDetail(book) })
                }
            }
        }
    }
}

@Composable
private fun NovelRankingPane(
    repository: NovelRepository,
    onOpenDetail: (NovelBook) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val tabs = listOf("zh_popular" to "中文公版热门", "world_popular" to "世界公版热门", "wikisource" to "维基文库综合")
    var selectedKind by remember { mutableStateOf("zh_popular") }
    var heading by remember { mutableStateOf("") }
    var books by remember { mutableStateOf<List<NovelBook>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(selectedKind) {
        isLoading = true
        val (title, list) = runCatching { repository.loadRankingBooks(selectedKind, 1) }.getOrDefault("" to emptyList())
        heading = title
        books = list
        isLoading = false
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tabs.forEach { (kind, label) ->
                val sel = kind == selectedKind
                Text(
                    text = label,
                    fontSize = 12.5.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    color = if (sel) palette.onAccent else palette.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (sel) palette.accent else palette.softPillBg)
                        .clickable { selectedKind = kind }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        if (heading.isNotBlank()) {
            Text(
                text = heading,
                fontSize = 12.sp,
                color = palette.textMuted,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp),
            )
        }
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(strokeWidth = 2.5.dp, color = palette.accent, modifier = Modifier.size(26.dp))
            }
        } else if (books.isEmpty()) {
            NovelEmptyStateCard("榜单暂未获取到数据", "请检查网络状态后重试")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(books, key = { _, b -> b.unifiedId }) { idx, book ->
                    NovelListRowCard(book = book, rankIndex = idx, onClick = { onOpenDetail(book) })
                }
            }
        }
    }
}

@Composable
private fun NovelSourcePane(
    sources: List<NovelBookSource>,
    repository: NovelRepository,
    onImportJsonFile: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val checkResults = remember { mutableStateMapOf<String, NovelSourceCheckResult>() }
    val checkingIds = remember { mutableStateMapOf<String, Boolean>() }
    var showUrlImportDialog by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf("") }
    var isDownloadingUrl by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Import / Export Action Row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                SourceToolbarPill("导入 JSON 文件", onClick = onImportJsonFile)
            }
            item {
                SourceToolbarPill("HTTPS 链接导入", onClick = { showUrlImportDialog = true })
            }
            item {
                SourceToolbarPill("剪贴板导入", onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val text = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    val res = repository.sourceManager.importFromJsonText(text)
                    val msg = buildString {
                        append("成功导入 ${res.imported.size} 个书源")
                        if (res.skippedWarnings.isNotEmpty()) append("，跳过 ${res.skippedWarnings.size} 条：${res.skippedWarnings.first()}")
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                })
            }
            item {
                SourceToolbarPill("导出全部 JSON", onClick = {
                    val jsonStr = repository.sourceManager.exportSourcesJson()
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("novel_sources", jsonStr))
                    Toast.makeText(context, "已复制全部书源 JSON 到剪贴板", Toast.LENGTH_SHORT).show()
                })
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(sources, key = { it.id }) { src ->
                val shape = RoundedCornerShape(14.dp)
                val healthScore = repository.healthManager.score(src.id).toInt()
                val checkRes = checkResults[src.id]
                val isChecking = checkingIds[src.id] == true
                val isExternalRef = src.type == NovelSourceType.EXTERNAL_REFERENCE

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(if (palette.isDark) palette.bgSurface else Color.White)
                        .border(0.6.dp, palette.glassBorder, shape)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(src.name, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                if (src.isBuiltIn && !isExternalRef) {
                                    Icon(Icons.Rounded.Verified, contentDescription = null, tint = palette.accent, modifier = Modifier.size(15.dp))
                                }
                            }
                            Text(
                                text = "${src.group} · ${src.type.labelZh}${if (!isExternalRef) " · 健康度 ${healthScore}分" else ""}",
                                fontSize = 11.5.sp,
                                color = palette.textMuted,
                            )
                        }
                        if (!isExternalRef) {
                            Switch(
                                checked = src.enabled,
                                onCheckedChange = { repository.sourceManager.toggleSourceEnabled(src.id, it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                            )
                        }
                    }

                    if (src.licenseNote.isNotBlank()) {
                        Text(src.licenseNote, fontSize = 11.5.sp, color = palette.textSecondary)
                    }
                    if (src.externalOnlyReason.isNotBlank()) {
                        Text(src.externalOnlyReason, fontSize = 11.5.sp, color = Color(0xFFD97706), lineHeight = 16.sp)
                    }
                    if (checkRes != null) {
                        Text(
                            text = "${if (checkRes.ok) "✓ 可用" else "✗ 不可用"} (${checkRes.latencyMs}ms)：${checkRes.message}",
                            fontSize = 11.5.sp,
                            color = if (checkRes.ok) Color(0xFF16A34A) else Color(0xFFEF4444),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!isExternalRef) {
                            Text(
                                text = if (isChecking) "检测中…" else "检测可用性",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.accentSoft)
                                    .clickable(enabled = !isChecking) {
                                        checkingIds[src.id] = true
                                        scope.launch {
                                            val r = repository.checkSourceAvailability(src)
                                            checkResults[src.id] = r
                                            checkingIds[src.id] = false
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.softPillBg)
                                    .clickable { openNovelExternalUrl(context, src.baseUrl) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(13.dp))
                                Text("在浏览器打开原站", fontSize = 12.sp, color = palette.textPrimary)
                            }
                        }

                        if (!src.isBuiltIn) {
                            if (src.ruleVersion > 1) {
                                Text(
                                    text = "回滚版本",
                                    fontSize = 12.sp,
                                    color = palette.textSecondary,
                                    modifier = Modifier.clickable {
                                        val restored = repository.sourceManager.rollbackSource(src.id)
                                        Toast.makeText(context, if (restored != null) "已回滚至上一版本" else "无可回滚版本", Toast.LENGTH_SHORT).show()
                                    },
                                )
                            }
                            Text(
                                text = "删除",
                                fontSize = 12.sp,
                                color = Color(0xFFEF4444),
                                modifier = Modifier.clickable {
                                    repository.sourceManager.deleteSource(src.id)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showUrlImportDialog) {
        AlertDialog(
            onDismissRequest = { if (!isDownloadingUrl) showUrlImportDialog = false },
            title = { Text("HTTPS 书源链接导入", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "仅支持公网 HTTPS 声明式 JSON 规则（自动拦截内网地址与含脚本的规则）",
                        fontSize = 12.sp,
                        color = palette.textMuted,
                    )
                    BasicTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 13.5.sp, color = palette.textPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.softPillBg)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isDownloadingUrl && urlInput.isNotBlank(),
                    onClick = {
                        isDownloadingUrl = true
                        scope.launch {
                            val res = repository.sourceManager.importFromHttpsUrl(urlInput)
                            isDownloadingUrl = false
                            showUrlImportDialog = false
                            val msg = buildString {
                                append("导入 ${res.imported.size} 个书源")
                                if (res.skippedWarnings.isNotEmpty()) append("：${res.skippedWarnings.first()}")
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    },
                ) {
                    Text(if (isDownloadingUrl) "导入中…" else "导入")
                }
            },
            dismissButton = {
                TextButton(enabled = !isDownloadingUrl, onClick = { showUrlImportDialog = false }) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun SourceToolbarPill(label: String, onClick: () -> Unit) {
    val palette = LocalBiliPurePalette.current
    Text(
        text = label,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.accent,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.accentSoft)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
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

@Composable
private fun NovelToggleSettingRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 14.sp, color = palette.textPrimary)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
        )
    }
}
