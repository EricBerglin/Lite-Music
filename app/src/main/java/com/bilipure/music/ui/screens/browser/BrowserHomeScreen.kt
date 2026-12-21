package com.bilipure.music.ui.screens.browser

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bilipure.music.R
import com.bilipure.music.core.browser.BrowserHistoryEntry
import com.bilipure.music.core.browser.BrowserQuickDial
import com.bilipure.music.core.browser.BrowserSearchEngine
import com.bilipure.music.core.browser.BrowserSettingsState
import com.bilipure.music.core.browser.BrowserUrlHandler
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import java.io.File

/**
 * Via-inspired minimalist start page:
 * - Pure spacious canvas (zero ads, zero news feeds, zero hot search noise!)
 * - Centered MikuMiku emblem, rounded search capsule with switchable search engine,
 *   user-customizable Quick Dials (add / long-press edit, reorder, delete), and optional Recent Visits.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BrowserHomeScreen(
    settings: BrowserSettingsState,
    quickDials: List<BrowserQuickDial>,
    recentVisits: List<BrowserHistoryEntry>,
    isIncognito: Boolean,
    isTrueIncognitoSupported: Boolean,
    onSubmitQuery: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onSelectSearchEngine: (BrowserSearchEngine) -> Unit,
    onSaveQuickDial: (id: Long, title: String, url: String) -> Unit,
    onDeleteQuickDial: (Long) -> Unit,
    onMoveQuickDial: (id: Long, delta: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    var searchInput by remember { mutableStateOf("") }
    var showEngineMenu by remember { mutableStateOf(false) }
    var editingDial by remember { mutableStateOf<BrowserQuickDial?>(null) }
    var showAddDialDialog by remember { mutableStateOf(false) }
    var dialActionTarget by remember { mutableStateOf<BrowserQuickDial?>(null) }

    val customBgColor = remember(settings.customBackgroundHex, isIncognito, palette.bgCanvas) {
        if (isIncognito) {
            if (palette.isDark) Color(0xFF14161C) else Color(0xFF1E2028)
        } else {
            parseOptionalHexColor(settings.customBackgroundHex) ?: palette.bgCanvas
        }
    }
    val textPrimary = if (isIncognito) Color(0xFFF3F4F6) else palette.textPrimary
    val textMuted = if (isIncognito) Color(0xFF9CA3AF) else palette.textMuted
    val cardBg = if (isIncognito) Color(0xFF282C37) else palette.bgSurface

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(customBgColor),
    ) {
        val bgPath = settings.customBackgroundImagePath
        if (!isIncognito && bgPath.isNotBlank() && File(bgPath).exists()) {
            AsyncImage(
                model = File(bgPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.bgCanvas.copy(alpha = 0.58f)),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(64.dp))

            // Brand / Incognito Emblem
            if (isIncognito) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(palette.accent.copy(alpha = 0.16f))
                        .border(1.dp, palette.accent.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = "无痕模式",
                        tint = palette.accent,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "无痕浏览",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = textPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (isTrueIncognitoSupported) {
                        "已启用系统 WebView 独立无痕隔离环境，关闭无痕标签后自动彻底销毁 Cookie 与缓存，不保存历史与缩略图。"
                    } else {
                        "当前系统 WebView 版本暂不支持独立多配置文件隔离；无痕标签仍不会保存历史、表单与缩略图，建议升级 Android System WebView 获取完整 Cookie 隔离。"
                    },
                    fontSize = 11.8.sp,
                    lineHeight = 17.sp,
                    color = textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            } else {
                Image(
                    painter = painterResource(id = R.mipmap.ic_launcher),
                    contentDescription = "MikuMiku",
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(16.dp)),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "MikuMiku",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    color = textPrimary,
                    letterSpacing = 0.4.sp,
                )
            }

            Spacer(Modifier.height(28.dp))

            // Via-style Rounded Search Capsule
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .clip(RoundedCornerShape(23.dp))
                    .background(cardBg)
                    .border(
                        width = 0.7.dp,
                        color = palette.divider.copy(alpha = if (isIncognito) 0.35f else 0.75f),
                        shape = RoundedCornerShape(23.dp),
                    )
                    .padding(start = 12.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showEngineMenu = true }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = settings.searchEngine.labelZh,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accent,
                        )
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = "切换搜索引擎",
                            tint = palette.accent,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = showEngineMenu,
                        onDismissRequest = { showEngineMenu = false },
                        containerColor = palette.bgSurface,
                    ) {
                        BrowserSearchEngine.entries.forEach { engine ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = engine.labelZh,
                                        color = if (engine == settings.searchEngine) palette.accent else palette.textPrimary,
                                        fontWeight = if (engine == settings.searchEngine) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    showEngineMenu = false
                                    onSelectSearchEngine(engine)
                                },
                            )
                        }
                    }
                }

                BasicTextField(
                    value = searchInput,
                    onValueChange = { searchInput = it },
                    singleLine = true,
                    cursorBrush = SolidColor(palette.accent),
                    textStyle = TextStyle(
                        color = textPrimary,
                        fontSize = 14.sp,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            val q = searchInput.trim()
                            if (q.isNotEmpty()) {
                                onSubmitQuery(q)
                                searchInput = ""
                            }
                        }
                    ),
                    decorationBox = { inner ->
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                            if (searchInput.isEmpty()) {
                                Text(
                                    text = "搜索或输入网址",
                                    color = textMuted,
                                    fontSize = 13.5.sp,
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.weight(1f),
                )

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable {
                            val q = searchInput.trim()
                            if (q.isNotEmpty()) {
                                onSubmitQuery(q)
                                searchInput = ""
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "搜索",
                        tint = textMuted,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Spacer(Modifier.height(30.dp))

            // 4-Column Quick Dials Grid (plus "+ 添加" slot)
            val allSlots: List<BrowserQuickDial?> = quickDials + null
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                allSlots.chunked(4).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowItems.forEach { dial ->
                            if (dial != null) {
                                val badgeColor = parseOptionalHexColor(dial.iconColorHex) ?: palette.accent
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .combinedClickable(
                                            onClick = { onOpenUrl(dial.url) },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                dialActionTarget = dial
                                            },
                                        )
                                        .padding(vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(cardBg)
                                            .border(
                                                width = 0.6.dp,
                                                color = palette.divider.copy(alpha = if (isIncognito) 0.25f else 0.6f),
                                                shape = RoundedCornerShape(14.dp),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = dial.title.trim().take(1).uppercase(),
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeColor,
                                        )
                                    }
                                    Text(
                                        text = dial.title,
                                        fontSize = 11.5.sp,
                                        color = textPrimary.copy(alpha = 0.88f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { showAddDialDialog = true }
                                        .padding(vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(cardBg.copy(alpha = 0.7f))
                                            .border(
                                                width = 0.6.dp,
                                                color = palette.divider.copy(alpha = 0.5f),
                                                shape = RoundedCornerShape(14.dp),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Add,
                                            contentDescription = "添加快捷网址",
                                            tint = textMuted,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    Text(
                                        text = "添加",
                                        fontSize = 11.5.sp,
                                        color = textMuted,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        repeat(4 - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            // Optional Recent Visits (strictly hidden when toggle is OFF or in Incognito)
            if (!isIncognito && settings.showRecentVisitsOnHome && recentVisits.isNotEmpty()) {
                Spacer(Modifier.height(28.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = null,
                            tint = textMuted,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "最近访问",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = textMuted,
                        )
                    }
                    recentVisits.take(5).forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(cardBg.copy(alpha = 0.78f))
                                .clickable { onOpenUrl(entry.url) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = entry.host.ifBlank { BrowserUrlHandler.extractHost(entry.url) },
                                    fontSize = 11.sp,
                                    color = textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(48.dp))
        }
    }

    // Long-press quick dial action dialog (Edit / Move Left / Move Right / Delete)
    val actionDial = dialActionTarget
    if (actionDial != null) {
        AlertDialog(
            onDismissRequest = { dialActionTarget = null },
            containerColor = palette.bgSurface,
            title = { Text(actionDial.title, fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(actionDial.url, fontSize = 12.sp, color = palette.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            onMoveQuickDial(actionDial.id, -1)
                            dialActionTarget = null
                        }) { Text("前移", color = palette.textPrimary) }
                        TextButton(onClick = {
                            onMoveQuickDial(actionDial.id, +1)
                            dialActionTarget = null
                        }) { Text("后移", color = palette.textPrimary) }
                        TextButton(onClick = {
                            editingDial = actionDial
                            dialActionTarget = null
                        }) { Text("编辑", color = palette.accent) }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    onDeleteQuickDial(actionDial.id)
                    dialActionTarget = null
                }) { Text("删除", color = palette.danger) }
            },
            confirmButton = {
                TextButton(onClick = { dialActionTarget = null }) {
                    Text("关闭", color = palette.textSecondary)
                }
            },
        )
    }

    // Add or Edit Quick Dial dialog
    val editTarget = editingDial
    if (showAddDialDialog || editTarget != null) {
        var titleInput by remember(editTarget?.id, showAddDialDialog) { mutableStateOf(editTarget?.title.orEmpty()) }
        var urlInput by remember(editTarget?.id, showAddDialDialog) { mutableStateOf(editTarget?.url.orEmpty()) }
        AlertDialog(
            onDismissRequest = {
                showAddDialDialog = false
                editingDial = null
            },
            containerColor = palette.bgSurface,
            title = {
                Text(
                    text = if (editTarget != null) "编辑快捷网址" else "添加快捷网址",
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("网址（如 https://example.com）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddDialDialog = false
                    editingDial = null
                }) { Text("取消", color = palette.textSecondary) }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cleanUrl = urlInput.trim()
                    if (cleanUrl.isNotEmpty()) {
                        onSaveQuickDial(editTarget?.id ?: 0L, titleInput.trim(), cleanUrl)
                        showAddDialDialog = false
                        editingDial = null
                    }
                }) { Text("保存", color = palette.accent, fontWeight = FontWeight.Bold) }
            },
        )
    }
}

internal fun parseOptionalHexColor(hex: String?): Color? {
    val clean = hex?.trim().orEmpty()
    if (clean.isBlank()) return null
    return runCatching {
        Color(android.graphics.Color.parseColor(clean))
    }.getOrNull()
}
