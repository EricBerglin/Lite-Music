package com.bilipure.music.ui.screens.ebook

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.ebook.EbookRepository
import com.bilipure.music.core.ebook.EbookSource
import com.bilipure.music.core.ebook.EbookSourceTestResult
import com.bilipure.music.core.ebook.EbookSourceType
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlinx.coroutines.launch

/**
 * Ebook Source Management Screen:
 * - Add / Edit / Delete / Enable-Disable / Priority / Connection Test (with live latency) / Export & Import JSON.
 * - Supports OPDS 1.2, OPDS 2.0, Calibre-Web, Kavita, Public Domain API, and Official Custom Tabs websites.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EbookSourceManageScreen(
    repository: EbookRepository,
    onOpenInAppBrowser: ((url: String, title: String) -> Unit)? = null,
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sources by repository.sources.collectAsState()

    val testResults = remember { mutableStateMapOf<String, EbookSourceTestResult>() }
    val testingIds = remember { mutableStateMapOf<String, Boolean>() }

    var editingSource by remember { mutableStateOf<EbookSource?>(null) }
    var showAddEditDialog by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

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
            Text("电子书库管理", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            Box(
                modifier = Modifier.size(38.dp).clip(CircleShape).clickable {
                    editingSource = null
                    showAddEditDialog = true
                },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "添加书库", tint = palette.accent, modifier = Modifier.size(24.dp))
            }
        }

        // Import / Export Config Bar
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "添加 OPDS / Calibre / Kavita",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.onAccent,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.accent)
                    .clickable { editingSource = null; showAddEditDialog = true }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            Text(
                text = "剪贴板导入",
                fontSize = 12.sp,
                color = palette.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.accentSoft)
                    .clickable {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val raw = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                        val (okCount, warns) = repository.sourceManager.importJson(raw)
                        Toast.makeText(context, "导入 $okCount 个书库${if (warns.isNotEmpty()) "，跳过 ${warns.size} 条" else ""}", Toast.LENGTH_LONG).show()
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            Text(
                text = "导出配置",
                fontSize = 12.sp,
                color = palette.textPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.softPillBg)
                    .clickable {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("ebook_sources", repository.sourceManager.exportJson()))
                        Toast.makeText(context, "已导出电子书库配置 JSON 至剪贴板", Toast.LENGTH_SHORT).show()
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(sources, key = { it.id }) { src ->
                val shape = RoundedCornerShape(14.dp)
                val test = testResults[src.id]
                val isTesting = testingIds[src.id] == true
                val health = repository.healthManager.get(src.id)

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
                            Text(src.name, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                            Text(
                                text = "${src.type.labelZh} · 优先级 ${src.priority}${if (health.lastLatencyMs > 0L) " · ${health.lastLatencyMs}ms" else ""}",
                                fontSize = 11.5.sp,
                                color = palette.textMuted,
                            )
                        }
                        Switch(
                            checked = src.enabled,
                            onCheckedChange = { repository.sourceManager.toggleEnabled(src.id, it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                        )
                    }
                    Text(src.baseUrl, fontSize = 11.5.sp, color = palette.textSecondary, maxLines = 1)
                    if (src.licenseNote.isNotBlank()) Text(src.licenseNote, fontSize = 11.5.sp, color = palette.textMuted)
                    if (src.diagnosticNote.isNotBlank()) Text(src.diagnosticNote, fontSize = 11.5.sp, color = Color(0xFFD97706))
                    if (test != null) {
                        Text(
                            text = "${if (test.ok) "✓ 连接正常" else "✗ 连接受限"} (${test.latencyMs}ms)：${test.message}",
                            fontSize = 11.5.sp,
                            color = if (test.ok) Color(0xFF16A34A) else Color(0xFFEF4444),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (isTesting) "测速中…" else "连接测试",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.accentSoft)
                                .clickable(enabled = !isTesting) {
                                    testingIds[src.id] = true
                                    scope.launch {
                                        testResults[src.id] = repository.opdsProvider.testConnection(src)
                                        testingIds[src.id] = false
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                        if (src.requiresExternalBrowser) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.softPillBg)
                                    .clickable {
                                        if (onOpenInAppBrowser != null) {
                                            onOpenInAppBrowser(src.baseUrl, src.name)
                                        } else {
                                            CustomTabsHelper.openUrl(context, src.baseUrl)
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(13.dp))
                                Text("Custom Tabs 打开", fontSize = 12.sp, color = palette.textPrimary)
                            }
                        }
                        if (!src.isBuiltIn) {
                            Text("编辑", fontSize = 12.sp, color = palette.textSecondary, modifier = Modifier.clickable { editingSource = src; showAddEditDialog = true })
                            Text("删除", fontSize = 12.sp, color = Color(0xFFEF4444), modifier = Modifier.clickable { repository.sourceManager.deleteSource(src.id) })
                        }
                    }
                }
            }
        }
    }

    if (showAddEditDialog) {
        var name by remember(editingSource) { mutableStateOf(editingSource?.name.orEmpty()) }
        var baseUrl by remember(editingSource) { mutableStateOf(editingSource?.baseUrl.orEmpty()) }
        var searchTpl by remember(editingSource) { mutableStateOf(editingSource?.searchUrlTemplate.orEmpty()) }
        var type by remember(editingSource) { mutableStateOf(editingSource?.type ?: EbookSourceType.OPDS_1_2) }

        AlertDialog(
            onDismissRequest = { showAddEditDialog = false },
            title = { Text(if (editingSource == null) "添加在线电子书库" else "编辑电子书库", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("名称", fontSize = 12.sp, color = palette.textMuted)
                    DialogField(name, "例如：我的 Calibre-Web / Kavita") { name = it }
                    Text("HTTPS 书库地址", fontSize = 12.sp, color = palette.textMuted)
                    DialogField(baseUrl, "https://example.com/opds") { baseUrl = it }
                    Text("搜索模板（可选，用 {{key}} 占位）", fontSize = 12.sp, color = palette.textMuted)
                    DialogField(searchTpl, "https://example.com/opds/search?query={{key}}") { searchTpl = it }
                    Text("书库类型", fontSize = 12.sp, color = palette.textMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            EbookSourceType.OPDS_1_2,
                            EbookSourceType.OPDS_2_0,
                            EbookSourceType.CALIBRE_WEB,
                            EbookSourceType.KAVITA,
                            EbookSourceType.OFFICIAL_WEBSITE,
                        ).forEach { t ->
                            val sel = t == type
                            Text(
                                text = t.labelZh,
                                fontSize = 11.5.sp,
                                color = if (sel) palette.onAccent else palette.textSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) palette.accent else palette.softPillBg)
                                    .clickable { type = t }
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank() && baseUrl.isNotBlank(),
                    onClick = {
                        val res = repository.sourceManager.addOrUpdateSource(
                            EbookSource(
                                id = editingSource?.id.orEmpty(),
                                name = name.trim(),
                                baseUrl = baseUrl.trim(),
                                searchUrlTemplate = searchTpl.trim(),
                                type = type,
                                requiresExternalBrowser = type == EbookSourceType.OFFICIAL_WEBSITE,
                                supportsSearch = type != EbookSourceType.OFFICIAL_WEBSITE,
                                supportsDirectDownload = type != EbookSourceType.OFFICIAL_WEBSITE,
                            )
                        )
                        res.onSuccess {
                            showAddEditDialog = false
                            Toast.makeText(context, "已保存书库：${it.name}", Toast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "保存失败", Toast.LENGTH_LONG).show()
                        }
                    },
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showAddEditDialog = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun DialogField(value: String, placeholder: String, onChange: (String) -> Unit) {
    val palette = LocalBiliPurePalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.softPillBg)
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        if (value.isEmpty()) Text(placeholder, fontSize = 12.5.sp, color = palette.textMuted)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = 13.sp, color = palette.textPrimary),
            cursorBrush = SolidColor(palette.accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
