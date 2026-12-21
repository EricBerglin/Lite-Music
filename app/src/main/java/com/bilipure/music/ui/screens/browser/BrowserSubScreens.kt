package com.bilipure.music.ui.screens.browser

import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.bilipure.music.core.browser.BrowserBookmark
import com.bilipure.music.core.browser.BrowserDownloadItem
import com.bilipure.music.core.browser.BrowserDownloadStatus
import com.bilipure.music.core.browser.BrowserHistoryEntry
import com.bilipure.music.core.browser.BrowserManager
import com.bilipure.music.core.browser.BrowserSearchEngine
import com.bilipure.music.core.browser.BrowserSettingsState
import com.bilipure.music.core.browser.BrowserSiteSetting
import com.bilipure.music.core.browser.BrowserUrlHandler
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun BrowserSubHeader(
    title: String,
    onBack: () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = palette.textPrimary, modifier = Modifier.size(21.dp))
        }
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
    HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
}

@Composable
fun BrowserHistoryScreen(
    history: List<BrowserHistoryEntry>,
    onOpenUrl: (String) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onClearAll: () -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    var query by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }
    val filtered = remember(history, query) {
        val q = query.trim().lowercase()
        if (q.isBlank()) history else history.filter {
            it.title.lowercase().contains(q) || it.url.lowercase().contains(q)
        }
    }
    val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        BrowserSubHeader(
            title = "浏览历史 (${history.size})",
            onBack = onBack,
            trailing = {
                if (history.isNotEmpty()) {
                    TextButton(onClick = { showClearConfirm = true }) {
                        Text("清空", color = palette.danger, fontSize = 13.sp)
                    }
                }
            },
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("搜索历史标题或网址", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        )
        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("暂无浏览历史", fontSize = 14.sp, color = palette.textMuted)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filtered, key = { it.id }) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.bgSurface)
                            .clickable {
                                onOpenUrl(entry.url)
                                onBack()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(entry.title, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${entry.host.ifBlank { BrowserUrlHandler.extractHost(entry.url) }} · ${fmt.format(Date(entry.visitedAtMs))}",
                                fontSize = 11.2.sp,
                                color = palette.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable { onDeleteItem(entry.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "删除", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = palette.bgSurface,
            title = { Text("清空浏览历史", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = { Text("仅清除内置浏览器的访问历史，不会影响 B 站登录、歌单或音乐记录。", color = palette.textSecondary) },
            dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("取消", color = palette.textSecondary) } },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    onClearAll()
                }) { Text("确认清空", color = palette.danger, fontWeight = FontWeight.Bold) }
            },
        )
    }
}

@Composable
fun BrowserBookmarkScreen(
    bookmarks: List<BrowserBookmark>,
    currentUrl: String,
    currentTitle: String,
    onOpenUrl: (String) -> Unit,
    onAddBookmark: (title: String, url: String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    var query by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    val filtered = remember(bookmarks, query) {
        val q = query.trim().lowercase()
        if (q.isBlank()) bookmarks else bookmarks.filter {
            it.title.lowercase().contains(q) || it.url.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        BrowserSubHeader(
            title = "网页收藏 (${bookmarks.size})",
            onBack = onBack,
            trailing = {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable { showAddDialog = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "添加收藏", tint = palette.accent, modifier = Modifier.size(21.dp))
                }
            },
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("搜索收藏标题或网址", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        )
        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(32.dp))
                    Text("暂无收藏网页", fontSize = 14.sp, color = palette.textMuted)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filtered, key = { it.id }) { bm ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.bgSurface)
                            .clickable {
                                onOpenUrl(bm.url)
                                onBack()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(bm.title, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(bm.url, fontSize = 11.2.sp, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable { onDeleteBookmark(bm.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "删除收藏", tint = palette.textMuted, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf(if (BrowserUrlHandler.isSafeWebUrl(currentUrl)) currentTitle else "") }
        var url by remember { mutableStateOf(if (BrowserUrlHandler.isSafeWebUrl(currentUrl)) currentUrl else "https://") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = palette.bgSurface,
            title = { Text("添加网页收藏", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("标题") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("网址") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("取消", color = palette.textSecondary) } },
            confirmButton = {
                TextButton(onClick = {
                    if (BrowserUrlHandler.isSafeWebUrl(url.trim())) {
                        onAddBookmark(title.trim(), url.trim())
                        showAddDialog = false
                    }
                }) { Text("保存", color = palette.accent, fontWeight = FontWeight.Bold) }
            },
        )
    }
}

@Composable
fun BrowserDownloadScreen(
    downloads: List<BrowserDownloadItem>,
    downloadsDirPath: String,
    onPause: (String) -> Unit,
    onResumeOrRetry: (String) -> Unit,
    onCancel: (String) -> Unit,
    onOpenFile: (BrowserDownloadItem) -> Unit,
    onImportEbook: (BrowserDownloadItem) -> Unit,
    onDeleteRecord: (id: String, deleteFile: Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    var deleteTarget by remember { mutableStateOf<BrowserDownloadItem?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        BrowserSubHeader(
            title = "下载管理 (${downloads.size})",
            onBack = onBack,
        )
        Text(
            text = "独立保存目录：$downloadsDirPath",
            fontSize = 11.sp,
            color = palette.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        if (downloads.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("暂无下载记录（支持断点续传与电子书一键入库）", fontSize = 13.5.sp, color = palette.textMuted)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(downloads, key = { it.id }) { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.bgSurface)
                            .border(0.6.dp, palette.divider, RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(item.fileName, fontSize = 13.8.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${item.sourceHost} · ${formatSizeLine(item)}",
                                    fontSize = 11.2.sp,
                                    color = palette.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .clickable { deleteTarget = item },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "删除", tint = palette.textMuted, modifier = Modifier.size(17.dp))
                            }
                        }

                        if (item.status == BrowserDownloadStatus.DOWNLOADING || item.status == BrowserDownloadStatus.PAUSED || item.status == BrowserDownloadStatus.QUEUED) {
                            LinearProgressIndicator(
                                progress = { item.progressFraction },
                                color = palette.accent,
                                trackColor = palette.bgElevated,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                            )
                            val meta = when (item.status) {
                                BrowserDownloadStatus.DOWNLOADING -> {
                                    val spd = formatSpeed(item.speedBytesPerSec)
                                    val eta = if (item.etaSeconds > 0L) " · 剩余 ${item.etaSeconds}s" else ""
                                    "下载中 · $spd$eta"
                                }
                                BrowserDownloadStatus.PAUSED -> if (item.supportsResume) "已暂停（支持断点续传）" else "已暂停"
                                else -> "等待开始…"
                            }
                            Text(meta, fontSize = 11.sp, color = palette.accent)
                        } else if (item.status == BrowserDownloadStatus.FAILED) {
                            Text(item.errorMessage.ifBlank { "下载失败" }, fontSize = 11.5.sp, color = palette.danger)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            when (item.status) {
                                BrowserDownloadStatus.DOWNLOADING, BrowserDownloadStatus.QUEUED -> {
                                    DownloadChip("暂停", Icons.Outlined.Pause, false) { onPause(item.id) }
                                    DownloadChip("取消", Icons.Outlined.Close, false) { onCancel(item.id) }
                                }
                                BrowserDownloadStatus.PAUSED, BrowserDownloadStatus.FAILED, BrowserDownloadStatus.CANCELLED -> {
                                    DownloadChip(if (item.status == BrowserDownloadStatus.PAUSED) "继续" else "重试", Icons.Outlined.PlayArrow, true) {
                                        onResumeOrRetry(item.id)
                                    }
                                }
                                BrowserDownloadStatus.COMPLETED -> {
                                    if (item.isSupportedEbook) {
                                        DownloadChip("加入书架", Icons.Outlined.MenuBook, true) { onImportEbook(item) }
                                    }
                                    DownloadChip("打开文件", Icons.Outlined.FolderOpen, !item.isSupportedEbook) { onOpenFile(item) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val del = deleteTarget
    if (del != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = palette.bgSurface,
            title = { Text("删除下载记录", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = { Text("是否同时删除本地已下载的文件「${del.fileName}」？", color = palette.textSecondary) },
            dismissButton = {
                TextButton(onClick = {
                    onDeleteRecord(del.id, false)
                    deleteTarget = null
                }) { Text("仅删记录", color = palette.textSecondary) }
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteRecord(del.id, true)
                    deleteTarget = null
                }) { Text("连同文件删除", color = palette.danger, fontWeight = FontWeight.Bold) }
            },
        )
    }
}

@Composable
private fun DownloadChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    highlight: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlight) palette.accentSoft else palette.bgElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (highlight) palette.accent else palette.textPrimary, modifier = Modifier.size(15.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (highlight) palette.accent else palette.textPrimary)
    }
}

@Composable
fun BrowserSettingsScreen(
    browserManager: BrowserManager,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val settings by browserManager.settings.state.collectAsState()
    var siteSettings by remember { mutableStateOf(browserManager.permissionManager.listAllSiteSettings()) }
    var showEngineDialog by remember { mutableStateOf(false) }
    var showHomeUrlDialog by remember { mutableStateOf(false) }
    var showBgDialog by remember { mutableStateOf(false) }
    var showAdRulesDialog by remember { mutableStateOf(false) }
    var showClearDataDialog by remember { mutableStateOf(false) }
    var showSiteSettingsDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        BrowserSubHeader(title = "浏览器设置", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { SettingSectionTitle("通用与主页") }
            item {
                SettingClickItem("搜索引擎", settings.searchEngine.labelZh) { showEngineDialog = true }
            }
            item {
                SettingClickItem(
                    "自定义主页网址",
                    settings.customHomeUrl.ifBlank { "默认使用 MikuMiku 极简起始页" },
                ) { showHomeUrlDialog = true }
            }
            item {
                SettingClickItem(
                    "主页背景色",
                    settings.customBackgroundHex.ifBlank { "跟随应用当前主题" },
                ) { showBgDialog = true }
            }
            item {
                SettingSwitchItem(
                    "首页显示最近访问",
                    "在极简起始页下方显示最近浏览的站点（无痕模式下自动隐藏）",
                    settings.showRecentVisitsOnHome,
                ) { v -> browserManager.settings.update { it.copy(showRecentVisitsOnHome = v) } }
            }
            item {
                SettingSwitchItem(
                    "启动时恢复上次会话",
                    "重新进入浏览器时自动恢复上次未关闭的普通标签页",
                    settings.restoreSessionOnStart,
                ) { v -> browserManager.settings.update { it.copy(restoreSessionOnStart = v) } }
            }

            item { SettingSectionTitle("排版与显示") }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.bgSurface)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("网页字体缩放", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary)
                        Text("${settings.fontSizePercent}%", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.accent)
                    }
                    Slider(
                        value = settings.fontSizePercent.toFloat(),
                        onValueChange = { pct ->
                            browserManager.settings.update { it.copy(fontSizePercent = (pct.toInt() / 5) * 5) }
                        },
                        valueRange = 75f..150f,
                    )
                }
            }
            item {
                SettingSwitchItem(
                    "下滑自动隐藏工具栏",
                    "向下滚动网页时平滑收起顶部地址栏与底部栏，上滑恢复",
                    settings.autoHideToolbars,
                ) { v -> browserManager.settings.update { it.copy(autoHideToolbars = v) } }
            }
            item {
                SettingSwitchItem(
                    "默认桌面版网站",
                    "新标签页默认请求桌面端网页排版",
                    settings.desktopModeDefault,
                ) { v -> browserManager.settings.update { it.copy(desktopModeDefault = v) } }
            }
            item {
                SettingSwitchItem(
                    "网页深色模式",
                    "在深色阅读环境下自动应用网页夜间渲染",
                    settings.forceWebDarkMode,
                ) { v -> browserManager.settings.update { it.copy(forceWebDarkMode = v) } }
            }

            item { SettingSectionTitle("隐私保护与广告过滤") }
            item {
                SettingSwitchItem(
                    "常见广告请求过滤",
                    "拦截广告联盟与恶意弹窗脚本（内置 ${browserManager.adBlocker.ruleStats().first} 条广告域规则）",
                    settings.adBlockEnabled,
                ) { v -> browserManager.settings.update { it.copy(adBlockEnabled = v) } }
            }
            item {
                SettingSwitchItem(
                    "跟踪器过滤",
                    "拦截第三方统计埋点与跨站追踪脚本（内置 ${browserManager.adBlocker.ruleStats().second} 条规则）",
                    settings.trackerBlockEnabled,
                ) { v -> browserManager.settings.update { it.copy(trackerBlockEnabled = v) } }
            }
            item {
                SettingSwitchItem(
                    "拦截第三方 Cookie",
                    "限制跨站广告与追踪器写入 Cookie，并与 B 站账号完全隔离",
                    settings.blockThirdPartyCookies,
                ) { v -> browserManager.settings.update { it.copy(blockThirdPartyCookies = v) } }
            }
            item {
                SettingSwitchItem(
                    "拦截恶意弹窗",
                    "阻止未经交互触发的广告新窗口",
                    settings.blockPopups,
                ) { v -> browserManager.settings.update { it.copy(blockPopups = v) } }
            }
            item {
                SettingSwitchItem(
                    "外部应用跳转确认",
                    "网页试图唤起外部 App 时先弹窗展示协议并征得同意",
                    settings.blockExternalAppAutoJump,
                ) { v -> browserManager.settings.update { it.copy(blockExternalAppAutoJump = v) } }
            }
            item {
                SettingClickItem("导入自定义过滤规则", "支持 EasyList (||domain.com^) 或 Hosts 格式") {
                    showAdRulesDialog = true
                }
            }
            item {
                SettingClickItem("网站独立设置与权限管理", "已配置 ${siteSettings.size} 个站点（白名单、摄像头/麦克风/定位权限）") {
                    siteSettings = browserManager.permissionManager.listAllSiteSettings()
                    showSiteSettingsDialog = true
                }
            }
            item {
                SettingClickItem(
                    "清除浏览数据",
                    if (browserManager.privacyManager.isMultiProfileSupported) {
                        "已启用系统 WebView 独立 Profile 隔离，清理绝不影响 B 站登录与歌单"
                    } else {
                        "清理浏览器缓存、Cookie 与历史（绝不影响 B 站 OkHttp 登录与本地歌单）"
                    },
                ) { showClearDataDialog = true }
            }
        }
    }

    if (showEngineDialog) {
        var customUrl by remember { mutableStateOf(settings.customSearchUrl) }
        AlertDialog(
            onDismissRequest = { showEngineDialog = false },
            containerColor = palette.bgSurface,
            title = { Text("选择搜索引擎", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BrowserSearchEngine.entries.forEach { engine ->
                        val active = engine == settings.searchEngine
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) palette.accentSoft else palette.bgElevated)
                                .clickable {
                                    browserManager.settings.update { it.copy(searchEngineId = engine.id) }
                                    if (engine != BrowserSearchEngine.CUSTOM) showEngineDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(engine.labelZh, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, color = if (active) palette.accent else palette.textPrimary)
                        }
                    }
                    if (settings.searchEngine == BrowserSearchEngine.CUSTOM) {
                        OutlinedTextField(
                            value = customUrl,
                            onValueChange = { customUrl = it },
                            label = { Text("搜索模板（包含 %s）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (customUrl.contains("%s")) {
                        browserManager.settings.update { it.copy(customSearchUrl = customUrl.trim()) }
                    }
                    showEngineDialog = false
                }) { Text("完成", color = palette.accent, fontWeight = FontWeight.Bold) }
            },
        )
    }

    if (showHomeUrlDialog) {
        var homeUrl by remember { mutableStateOf(settings.customHomeUrl) }
        AlertDialog(
            onDismissRequest = { showHomeUrlDialog = false },
            containerColor = palette.bgSurface,
            title = { Text("自定义主页地址", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                OutlinedTextField(
                    value = homeUrl,
                    onValueChange = { homeUrl = it },
                    label = { Text("留空则使用默认极简起始页") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = {
                TextButton(onClick = {
                    browserManager.settings.update { it.copy(customHomeUrl = "") }
                    showHomeUrlDialog = false
                }) { Text("恢复默认", color = palette.textSecondary) }
            },
            confirmButton = {
                TextButton(onClick = {
                    browserManager.settings.update { it.copy(customHomeUrl = homeUrl.trim()) }
                    showHomeUrlDialog = false
                }) { Text("保存", color = palette.accent, fontWeight = FontWeight.Bold) }
            },
        )
    }

    if (showBgDialog) {
        val presets = listOf(
            "" to "跟随应用主题",
            "#FAFBFD" to "极简柔白",
            "#F6F2E9" to "护眼纸暖",
            "#EEF6FA" to "清澈冰蓝",
            "#151820" to "静谧夜空",
        )
        AlertDialog(
            onDismissRequest = { showBgDialog = false },
            containerColor = palette.bgSurface,
            title = { Text("主页背景风格", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { (hex, label) ->
                        val active = settings.customBackgroundHex.equals(hex, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) palette.accentSoft else palette.bgElevated)
                                .clickable {
                                    browserManager.settings.update { it.copy(customBackgroundHex = hex) }
                                    showBgDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label, color = if (active) palette.accent else palette.textPrimary, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                            if (hex.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(parseOptionalHexColor(hex) ?: palette.bgCanvas)
                                        .border(0.6.dp, palette.divider, CircleShape),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBgDialog = false }) { Text("关闭", color = palette.textSecondary) } },
        )
    }

    if (showAdRulesDialog) {
        var rulesInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdRulesDialog = false },
            containerColor = palette.bgSurface,
            title = { Text("添加过滤规则", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                OutlinedTextField(
                    value = rulesInput,
                    onValueChange = { rulesInput = it },
                    placeholder = { Text("每行一条，如：\n||ads.example.com^\n0.0.0.0 tracker.example.com") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = { TextButton(onClick = { showAdRulesDialog = false }) { Text("取消", color = palette.textSecondary) } },
            confirmButton = {
                TextButton(onClick = {
                    val count = browserManager.addCustomAdRules(rulesInput)
                    Toast.makeText(context, "已新增 $count 条过滤规则", Toast.LENGTH_SHORT).show()
                    showAdRulesDialog = false
                }) { Text("导入", color = palette.accent, fontWeight = FontWeight.Bold) }
            },
        )
    }

    if (showSiteSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSiteSettingsDialog = false },
            containerColor = palette.bgSurface,
            title = { Text("网站独立设置与权限", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                if (siteSettings.isEmpty()) {
                    Text("暂无独立配置过的网站。访问任意网页后点击地址栏左侧锁图标即可单独设置白名单或权限。", fontSize = 13.sp, color = palette.textSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        siteSettings.take(15).forEach { s: BrowserSiteSetting ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.bgElevated)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.host, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                                    Text(
                                        text = buildString {
                                            if (s.adBlockWhitelisted) append("过滤白名单 · ")
                                            if (!s.jsEnabled) append("已禁用JS · ")
                                            append("相机:${s.cameraPermission.id} 麦:${s.micPermission.id} 定位:${s.locationPermission.id}")
                                        },
                                        fontSize = 10.8.sp,
                                        color = palette.textMuted,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "重置站点设置",
                                    tint = palette.danger,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable {
                                            browserManager.permissionManager.deleteSiteSetting(s.host)
                                            browserManager.adBlocker.setSiteWhitelisted(s.host, false)
                                            siteSettings = browserManager.permissionManager.listAllSiteSettings()
                                        },
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSiteSettingsDialog = false }) { Text("关闭", color = palette.accent) } },
        )
    }

    if (showClearDataDialog) {
        var clearHistory by remember { mutableStateOf(true) }
        var clearCookies by remember { mutableStateOf(true) }
        var clearCache by remember { mutableStateOf(true) }
        var clearSites by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showClearDataDialog = false },
            containerColor = palette.bgSurface,
            title = { Text("清除浏览数据", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("以下清理仅作用于独立浏览器沙箱，绝不会清除你的 B 站登录、收藏歌单、小说书架或 AI 密钥。", fontSize = 12.sp, color = palette.textMuted)
                    Spacer(Modifier.height(4.dp))
                    ClearOptionRow("浏览历史", clearHistory) { clearHistory = it }
                    ClearOptionRow("网站 Cookie 与本地存储", clearCookies) { clearCookies = it }
                    ClearOptionRow("网页缓存与缩略图", clearCache) { clearCache = it }
                    ClearOptionRow("网站独立权限与白名单", clearSites) { clearSites = it }
                }
            },
            dismissButton = { TextButton(onClick = { showClearDataDialog = false }) { Text("取消", color = palette.textSecondary) } },
            confirmButton = {
                TextButton(onClick = {
                    browserManager.clearBrowsingData(clearHistory, clearCookies, clearCache, clearSites)
                    siteSettings = browserManager.permissionManager.listAllSiteSettings()
                    Toast.makeText(context, "已清理选中的浏览器数据", Toast.LENGTH_SHORT).show()
                    showClearDataDialog = false
                }) { Text("立即清理", color = palette.danger, fontWeight = FontWeight.Bold) }
            },
        )
    }
}

@Composable
private fun ClearOptionRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, fontSize = 13.5.sp, color = palette.textPrimary)
    }
}

@Composable
private fun SettingSectionTitle(title: String) {
    val palette = LocalBiliPurePalette.current
    Text(
        text = title,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = palette.accent,
        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
    )
}

@Composable
private fun SettingClickItem(title: String, subtitle: String, onClick: () -> Unit) {
    val palette = LocalBiliPurePalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.bgSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary)
        Text(subtitle, fontSize = 11.8.sp, color = palette.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SettingSwitchItem(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.bgSurface)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary)
            Text(subtitle, fontSize = 11.5.sp, color = palette.textMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccentFill,
                checkedTrackColor = palette.accentFill,
            ),
        )
    }
}

private fun formatSizeLine(item: BrowserDownloadItem): String {
    val dl = formatBytes(item.downloadedBytes)
    val total = if (item.totalBytes > 0L) formatBytes(item.totalBytes) else "未知大小"
    return when (item.status) {
        BrowserDownloadStatus.COMPLETED -> total
        else -> "$dl / $total"
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(Locale.US, "%.2f MB", mb) else "${(bytes / 1024L).coerceAtLeast(1L)} KB"
}

private fun formatSpeed(bps: Long): String {
    if (bps <= 0L) return "连接中…"
    val mb = bps / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(Locale.US, "%.2f MB/s", mb) else "${(bps / 1024L).coerceAtLeast(1L)} KB/s"
}
