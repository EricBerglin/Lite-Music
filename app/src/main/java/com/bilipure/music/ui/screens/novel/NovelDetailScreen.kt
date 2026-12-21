package com.bilipure.music.ui.screens.novel

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.novel.NovelBook
import com.bilipure.music.core.novel.NovelChapter
import com.bilipure.music.core.novel.NovelRepository
import com.bilipure.music.core.novel.NovelSourceBinding
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.launch

/**
 * Clean Minimalist Novel Detail Screen:
 * - Displays 3:4 Cover, Title, Author, Category, Status, Intro, Latest Chapter, Available Source Count.
 * - Actions: [加入书架 / 已在书架], [开始阅读 / 继续阅读], [章节目录], [切换书源].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovelDetailScreen(
    initialBook: NovelBook,
    repository: NovelRepository,
    onStartReading: (book: NovelBook, sourceId: String, chapterIndex: Int, charOffset: Int) -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val bookshelf by repository.bookshelf.collectAsState()
    val history by repository.history.collectAsState()

    var book by remember(initialBook.unifiedId) { mutableStateOf(initialBook) }
    var activeSourceId by remember(initialBook.unifiedId) {
        mutableStateOf(repository.getShelfEntry(initialBook.unifiedId)?.activeSourceId ?: initialBook.sourceId)
    }
    var chapters by remember(initialBook.unifiedId) { mutableStateOf<List<NovelChapter>>(emptyList()) }
    var isLoadingToc by remember(initialBook.unifiedId) { mutableStateOf(true) }
    var tocReversed by remember { mutableStateOf(false) }
    var showTocSheet by remember { mutableStateOf(false) }
    var showSourceSheet by remember { mutableStateOf(false) }
    var introExpanded by remember { mutableStateOf(false) }

    val shelfEntry = remember(bookshelf, book.unifiedId) {
        bookshelf.firstOrNull { it.unifiedId == book.unifiedId }
    }
    val historyEntry = remember(history, book.unifiedId) {
        history.firstOrNull { it.unifiedId == book.unifiedId }
    }
    val resumeChapterIndex = shelfEntry?.currentChapterIndex ?: historyEntry?.lastChapterIndex ?: 0
    val resumeCharOffset = shelfEntry?.charOffset ?: historyEntry?.charOffset ?: 0
    val hasReadBefore = (shelfEntry?.lastReadAtMs ?: 0L) > 0L || (historyEntry?.lastReadAtMs ?: 0L) > 0L

    LaunchedEffect(initialBook.unifiedId, activeSourceId) {
        repository.ensureInitialized()
        isLoadingToc = true
        val detailed = runCatching { repository.getBookDetail(book) }.getOrDefault(book)
        book = detailed
        val toc = runCatching { repository.getChapters(detailed, sourceId = activeSourceId) }.getOrDefault(emptyList())
        chapters = toc
        if (toc.isNotEmpty() && book.latestChapter.isBlank()) {
            book = book.copy(latestChapter = toc.last().title, chapterCount = toc.size)
        }
        isLoadingToc = false
    }

    BackHandler(onBack = onBack)

    val bindings = remember(book) {
        val list = book.alternateSources.ifEmpty {
            listOf(
                NovelSourceBinding(
                    sourceId = book.sourceId,
                    sourceName = book.sourceName,
                    originBookId = book.originBookId,
                    bookUrl = book.bookUrl,
                    latestChapter = book.latestChapter,
                    chapterCount = chapters.size,
                    supportsContent = !book.externalOnly,
                )
            )
        }
        list.distinctBy { it.sourceId }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.feedPageBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top App Bar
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
            Text("书籍详情", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            if (book.bookUrl.startsWith("http")) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable { openNovelExternalUrl(context, book.bookUrl) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "浏览器打开", tint = palette.textSecondary, modifier = Modifier.size(20.dp))
                }
            } else {
                Spacer(modifier = Modifier.width(38.dp))
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Book Hero Card
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top,
            ) {
                NovelCoverImage(
                    book = book,
                    modifier = Modifier.width(106.dp),
                    cornerRadius = 12.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = book.title,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 24.sp,
                    )
                    Text(
                        text = book.author.ifBlank { "佚名" },
                        fontSize = 13.5.sp,
                        color = palette.textSecondary,
                        fontWeight = FontWeight.Medium,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = book.category.labelZh,
                            fontSize = 11.sp,
                            color = palette.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.accentSoft)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                        Text(
                            text = book.status.labelZh,
                            fontSize = 11.sp,
                            color = palette.textMuted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.softPillBg)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        text = "可用书源：${bindings.size} 个 · 当前：${bindings.firstOrNull { it.sourceId == activeSourceId }?.sourceName ?: book.sourceName}",
                        fontSize = 11.5.sp,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (book.popularityLabel.isNotBlank()) {
                        Text(book.popularityLabel, fontSize = 11.5.sp, color = palette.textSecondary)
                    }
                    if (book.licenseNote.isNotBlank()) {
                        Text(book.licenseNote, fontSize = 10.5.sp, color = palette.textMuted, maxLines = 2)
                    }
                }
            }

            // Primary Actions: [加入书架] [开始阅读]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .pressableScale(0.97f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (palette.isDark) palette.bgSurface else Color.White)
                        .border(0.8.dp, palette.glassBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            scope.launch {
                                if (shelfEntry != null) {
                                    repository.removeFromBookshelf(book.unifiedId)
                                    Toast.makeText(context, "已移出书架", Toast.LENGTH_SHORT).show()
                                } else {
                                    repository.addToBookshelf(book)
                                    Toast.makeText(context, "已加入书架", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (shelfEntry != null) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                        contentDescription = null,
                        tint = if (shelfEntry != null) palette.accent else palette.textPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (shelfEntry != null) "已在书架" else "加入书架",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (shelfEntry != null) palette.accent else palette.textPrimary,
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1.2f)
                        .height(44.dp)
                        .pressableScale(0.97f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.accent)
                        .clickable {
                            if (book.externalOnly) {
                                openNovelExternalUrl(context, book.bookUrl)
                            } else {
                                onStartReading(book, activeSourceId, resumeChapterIndex, resumeCharOffset)
                            }
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = palette.onAccent, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = when {
                            book.externalOnly -> "浏览器阅读原站"
                            hasReadBefore -> "继续阅读"
                            else -> "开始阅读"
                        },
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.onAccent,
                    )
                }
            }

            // Secondary Actions: [章节目录] [切换书源]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.softPillBg)
                        .clickable { showTocSheet = true }
                        .padding(vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isLoadingToc) "加载目录…" else "章节目录 (${chapters.size})",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary,
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.softPillBg)
                        .clickable { showSourceSheet = true }
                        .padding(vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "切换书源 (${bindings.size})",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary,
                    )
                }
            }

            // Book Intro Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (palette.isDark) palette.bgSurface else Color.White)
                    .border(0.6.dp, palette.glassBorder, RoundedCornerShape(14.dp))
                    .clickable { introExpanded = !introExpanded }
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("作品简介", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                Text(
                    text = book.intro.ifBlank { "暂无简介，点击开始阅读即可浏览正文。" },
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = palette.textSecondary,
                    maxLines = if (introExpanded) 30 else 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Latest & Preview Chapters Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (palette.isDark) palette.bgSurface else Color.White)
                    .border(0.6.dp, palette.glassBorder, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("章节预览", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    Text(
                        text = "查看全部",
                        fontSize = 12.5.sp,
                        color = palette.accent,
                        modifier = Modifier.clickable { showTocSheet = true },
                    )
                }
                if (isLoadingToc) {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = palette.accent, modifier = Modifier.size(22.dp))
                    }
                } else if (chapters.isEmpty()) {
                    Text("暂未获取到章节目录，请尝试切换书源或刷新。", fontSize = 12.5.sp, color = palette.textMuted)
                } else {
                    chapters.take(6).forEach { ch ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onStartReading(book, activeSourceId, ch.index, 0) }
                                .padding(vertical = 7.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = ch.title,
                                fontSize = 13.sp,
                                color = if (hasReadBefore && ch.index == resumeChapterIndex) palette.accent else palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (hasReadBefore && ch.index == resumeChapterIndex) {
                                Text("上次读到", fontSize = 11.sp, color = palette.accent)
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showTocSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTocSheet = false },
            containerColor = if (palette.isDark) palette.bgSurface else Color.White,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            val ordered = if (tocReversed) chapters.asReversed() else chapters
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(520.dp)
                    .navigationBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("章节目录（共 ${chapters.size} 章）", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    Text(
                        text = if (tocReversed) "正序" else "倒序",
                        fontSize = 13.sp,
                        color = palette.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { tocReversed = !tocReversed }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                ) {
                    items(ordered, key = { "${it.sourceId}:${it.index}" }) { ch ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showTocSheet = false
                                    onStartReading(book, activeSourceId, ch.index, 0)
                                }
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = ch.title,
                                fontSize = 13.5.sp,
                                fontWeight = if (ch.index == resumeChapterIndex) FontWeight.Bold else FontWeight.Normal,
                                color = if (ch.index == resumeChapterIndex) palette.accent else palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text("#${ch.index + 1}", fontSize = 11.sp, color = palette.textMuted)
                        }
                        HorizontalDivider(thickness = 0.4.dp, color = palette.divider)
                    }
                }
            }
        }
    }

    if (showSourceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSourceSheet = false },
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
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("切换书源", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                bindings.forEach { b ->
                    val selected = b.sourceId == activeSourceId
                    val health = repository.healthManager.score(b.sourceId).toInt()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) palette.accentSoft else palette.softPillBg)
                            .clickable {
                                activeSourceId = b.sourceId
                                showSourceSheet = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = b.sourceName,
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) palette.accent else palette.textPrimary,
                            )
                            Text(
                                text = "健康度 $health 分${if (b.latestChapter.isNotBlank()) " · ${b.latestChapter}" else ""}",
                                fontSize = 11.5.sp,
                                color = palette.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (selected) {
                            Text("当前", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.accent)
                        }
                    }
                }
            }
        }
    }
}
