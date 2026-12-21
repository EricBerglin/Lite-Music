package com.bilipure.music.ui.screens.ebook

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.bilipure.music.core.ebook.EbookItem
import com.bilipure.music.core.ebook.EbookMetadataParser
import com.bilipure.music.core.ebook.EbookRepository
import com.bilipure.music.core.ebook.EbookVersion
import com.bilipure.music.core.novel.NovelBook
import com.bilipure.music.ui.screens.novel.NovelCoverImage
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.launch

/**
 * Ebook Detail Screen:
 * - Displays full bibliographic metadata: Cover, Title, Author, Translator, Publisher, Date, ISBN,
 *   Description, File Size, Format, Language, and Source Name.
 * - Dynamically shows ONLY supported actions: [加入书架] [开始阅读] [下载] [选择版本] [访问原站].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EbookDetailScreen(
    initialItem: EbookItem,
    repository: EbookRepository,
    onOpenInAppBrowser: ((url: String, title: String) -> Unit)? = null,
    onOpenReader: (NovelBook, String, Int, Int) -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val bookshelf by repository.novelRepository.bookshelf.collectAsState()
    var item by remember(initialItem.id) { mutableStateOf(initialItem) }
    var selectedVersion by remember(initialItem.id) {
        mutableStateOf(initialItem.versions.firstOrNull())
    }
    var isDownloading by remember { mutableStateOf(false) }
    var showVersionSheet by remember { mutableStateOf(false) }

    val shelfEntry = remember(bookshelf, item.id) {
        bookshelf.firstOrNull { it.unifiedId == item.id }
    }

    LaunchedEffect(initialItem.id) {
        val src = repository.sourceManager.getById(initialItem.sourceId)
        if (src != null) {
            val enriched = runCatching { repository.opdsProvider.enrichOpdsDetail(src, initialItem) }.getOrDefault(initialItem)
            item = enriched
            if (selectedVersion == null) selectedVersion = enriched.versions.firstOrNull()
        }
    }

    BackHandler(onBack = onBack)

    val activeDownloadUrl = selectedVersion?.downloadUrl?.takeIf { it.isNotBlank() } ?: item.downloadUrl
    val activeFormat = selectedVersion?.format ?: item.format
    val canDirectDownload = activeDownloadUrl.isNotBlank() && activeFormat.isNativelyReadable
    val canOpenWebsite = item.sourcePageUrl.startsWith("http")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.feedPageBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = palette.textPrimary, modifier = Modifier.size(22.dp))
            }
            Text("电子书详情", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            Spacer(modifier = Modifier.width(38.dp))
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                NovelCoverImage(book = item.toUnifiedShelfBook(), modifier = Modifier.width(106.dp), cornerRadius = 12.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(item.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 23.sp)
                    Text(item.author.ifBlank { "佚名" }, fontSize = 13.5.sp, color = palette.textSecondary, fontWeight = FontWeight.Medium)
                    if (item.translator.isNotBlank()) Text("译者：${item.translator}", fontSize = 12.sp, color = palette.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = activeFormat.label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accent,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(palette.accentSoft).padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                        if (item.language.isNotBlank()) {
                            Text(
                                text = item.language,
                                fontSize = 11.sp,
                                color = palette.textSecondary,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(palette.softPillBg).padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text("来源：${item.sourceName}", fontSize = 11.5.sp, color = palette.textMuted)
                    if (item.downloadCount != null && item.downloadCount!! > 0) {
                        Text("公版下载量：${item.downloadCount}", fontSize = 11.5.sp, color = palette.textSecondary)
                    }
                }
            }

            // Primary Actions: [加入书架] + [开始阅读 / 下载阅读]
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                    repository.novelRepository.removeFromBookshelf(item.id)
                                    Toast.makeText(context, "已移出书架", Toast.LENGTH_SHORT).show()
                                } else {
                                    repository.novelRepository.addToBookshelf(item.toUnifiedShelfBook(), groupName = "电子书")
                                    Toast.makeText(context, "已加入统一书架", Toast.LENGTH_SHORT).show()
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
                    Spacer(Modifier.width(6.dp))
                    Text(if (shelfEntry != null) "已在书架" else "加入书架", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (shelfEntry != null) palette.accent else palette.textPrimary)
                }

                Row(
                    modifier = Modifier
                        .weight(1.2f)
                        .height(44.dp)
                        .pressableScale(0.97f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.accent)
                        .clickable(enabled = !isDownloading) {
                            val existingLocal = shelfEntry?.takeIf { it.book.isLocal && it.book.localFilePath.isNotBlank() }
                            if (existingLocal != null) {
                                onOpenReader(existingLocal.book, existingLocal.activeSourceId, existingLocal.currentChapterIndex, existingLocal.charOffset)
                            } else if (canDirectDownload) {
                                isDownloading = true
                                scope.launch {
                                    val res = repository.downloadAndImport(context, item, selectedVersion)
                                    isDownloading = false
                                    res.onSuccess { rec ->
                                        val entry = repository.novelRepository.getShelfEntry(rec.ebookId)
                                        if (entry != null) {
                                            Toast.makeText(context, "下载并解析完成，正在打开阅读器", Toast.LENGTH_SHORT).show()
                                            onOpenReader(entry.book, entry.activeSourceId, 0, 0)
                                        }
                                    }.onFailure { err ->
                                        Toast.makeText(context, "下载失败：${err.message}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            } else if (canOpenWebsite) {
                                if (onOpenInAppBrowser != null) {
                                    onOpenInAppBrowser(item.sourcePageUrl, item.title)
                                } else {
                                    CustomTabsHelper.openUrl(context, item.sourcePageUrl)
                                }
                            }
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isDownloading) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = palette.onAccent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("下载解析中…", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = palette.onAccent)
                    } else {
                        Icon(
                            imageVector = if (shelfEntry?.book?.isLocal == true) Icons.Rounded.PlayArrow else Icons.Rounded.CloudDownload,
                            contentDescription = null,
                            tint = palette.onAccent,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = when {
                                shelfEntry?.book?.isLocal == true -> "开始阅读"
                                canDirectDownload -> "下载并阅读"
                                else -> "访问原站"
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.onAccent,
                        )
                    }
                }
            }

            // Secondary Capability-Gated Actions: [选择版本] [访问原站]
            if (item.versions.size > 1 || canOpenWebsite) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (item.versions.size > 1) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.softPillBg)
                                .clickable { showVersionSheet = true }
                                .padding(vertical = 11.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("选择版本 (${item.versions.size})", fontSize = 13.sp, color = palette.textPrimary)
                        }
                    }
                    if (canOpenWebsite) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.softPillBg)
                                .clickable {
                                    if (onOpenInAppBrowser != null) {
                                        onOpenInAppBrowser(item.sourcePageUrl, item.title)
                                    } else {
                                        CustomTabsHelper.openUrl(context, item.sourcePageUrl)
                                    }
                                }
                                .padding(vertical = 11.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("访问原站", fontSize = 13.sp, color = palette.accent)
                        }
                    }
                }
            }

            // Bibliographic Metadata Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (palette.isDark) palette.bgSurface else Color.White)
                    .border(0.6.dp, palette.glassBorder, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("出版与文件信息", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                EbookMetaLine("分类", item.category.labelZh)
                if (item.publisher.isNotBlank()) EbookMetaLine("出版社", item.publisher)
                if (item.publishedDate.isNotBlank()) EbookMetaLine("出版日期", item.publishedDate)
                if (item.isbn.isNotBlank()) EbookMetaLine("ISBN", item.isbn)
                if (item.fileSizeBytes != null && item.fileSizeBytes!! > 0) EbookMetaLine("文件大小", EbookMetadataParser.formatFileSize(item.fileSizeBytes))
                if (item.licenseNote.isNotBlank()) EbookMetaLine("授权说明", item.licenseNote)
            }

            if (item.description.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (palette.isDark) palette.bgSurface else Color.White)
                        .border(0.6.dp, palette.glassBorder, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("内容简介", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    Text(item.description, fontSize = 13.sp, lineHeight = 20.sp, color = palette.textSecondary)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showVersionSheet) {
        ModalBottomSheet(
            onDismissRequest = { showVersionSheet = false },
            containerColor = if (palette.isDark) palette.bgSurface else Color.White,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("选择电子书格式与版本", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                item.versions.forEach { v ->
                    val sel = v == selectedVersion
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) palette.accentSoft else palette.softPillBg)
                            .clickable { selectedVersion = v; showVersionSheet = false }
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("${v.format.label}${if (v.language.isNotBlank()) " · ${v.language}" else ""}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (sel) palette.accent else palette.textPrimary)
                            Text(v.sourceName.ifBlank { item.sourceName }, fontSize = 11.5.sp, color = palette.textMuted)
                        }
                        if (sel) Text("已选", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.accent)
                    }
                }
            }
        }
    }
}

@Composable
private fun EbookMetaLine(label: String, value: String) {
    val palette = LocalBiliPurePalette.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 12.5.sp, color = palette.textMuted)
        Spacer(Modifier.width(12.dp))
        Text(value, fontSize = 12.5.sp, color = palette.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
