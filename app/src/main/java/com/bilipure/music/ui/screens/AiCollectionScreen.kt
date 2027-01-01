package com.bilipure.music.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Subject
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.ai.AiCollectionKind
import com.bilipure.music.core.ai.AiCollectionRecord
import com.bilipure.music.core.ai.AiCollectionStore
import com.bilipure.music.core.ai.DeepSeekClient
import com.bilipure.music.ui.components.WhiteCardRefreshLoader
import com.bilipure.music.ui.components.formatRelativeFeedTime
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlinx.coroutines.launch

/**
 * Settings -> 「AI 收藏」 screen:
 * - Strictly separates 「AI 分析」（简短）and 「AI 总结」（长篇）via top segmented tabs
 * - Tapping any saved record opens its full content and allows continuing multi-turn DeepSeek chat
 *   directly grounded in the saved analysis/summary & source context.
 */
@Composable
fun AiCollectionScreen(
    deepSeekClient: DeepSeekClient,
    isDeepSeekConfigured: Boolean,
    onOpenDeepSeekConfig: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val palette = LocalBiliPurePalette.current
    val records by AiCollectionStore.records.collectAsState()

    LaunchedEffect(Unit) {
        AiCollectionStore.ensureInitialized(context)
    }

    var selectedKind by remember { mutableStateOf(AiCollectionKind.SUMMARY) }
    var activeRecordId by remember { mutableStateOf<String?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val activeRecord = remember(records, activeRecordId) {
        activeRecordId?.let { id -> records.firstOrNull { it.id == id } }
    }

    BackHandler(enabled = activeRecord != null) {
        activeRecordId = null
    }

    if (activeRecord != null) {
        AiCollectionDetailChatScreen(
            record = activeRecord,
            deepSeekClient = deepSeekClient,
            isDeepSeekConfigured = isDeepSeekConfigured,
            onOpenDeepSeekConfig = onOpenDeepSeekConfig,
            onDelete = {
                AiCollectionStore.delete(context, activeRecord.id)
                activeRecordId = null
                Toast.makeText(context, "已删除该条 AI 收藏", Toast.LENGTH_SHORT).show()
            },
            onBack = { activeRecordId = null },
        )
        return
    }

    val analysisList = remember(records) { records.filter { it.kind == AiCollectionKind.ANALYSIS } }
    val summaryList = remember(records) { records.filter { it.kind == AiCollectionKind.SUMMARY } }
    val visibleList = if (selectedKind == AiCollectionKind.ANALYSIS) analysisList else summaryList
    val accent = palette.brandAccent

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(palette.bgSurface)
                        .border(0.7.dp, palette.glassBorder, CircleShape)
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Column {
                    Text(
                        text = "AI 收藏",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "AI 分析 ${analysisList.size} 条 · AI 总结 ${summaryList.size} 条",
                        fontSize = 12.sp,
                        color = palette.textMuted,
                    )
                }
            }

            if (visibleList.isNotEmpty()) {
                Text(
                    text = "清空当前",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.textSecondary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { showClearConfirm = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        // Two-tab Segmented Switcher: 「AI 分析（简短）」 vs 「AI 总结（长篇）」
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.bgSurface)
                .border(0.7.dp, palette.glassBorder, RoundedCornerShape(16.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                Triple(AiCollectionKind.ANALYSIS, "AI 分析（简短）", analysisList.size),
                Triple(AiCollectionKind.SUMMARY, "AI 总结（长篇）", summaryList.size),
            ).forEach { (kind, label, count) ->
                val selected = selectedKind == kind
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) accent.copy(alpha = if (palette.isDark) 0.22f else 0.14f) else Color.Transparent)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedKind = kind
                        }
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (kind == AiCollectionKind.ANALYSIS) Icons.Rounded.Bolt else Icons.AutoMirrored.Rounded.Subject,
                        contentDescription = null,
                        tint = if (selected) accent else palette.textMuted,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "$label · $count",
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) accent else palette.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        if (visibleList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(accent.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (selectedKind == AiCollectionKind.ANALYSIS) Icons.Rounded.Bolt else Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Text(
                        text = if (selectedKind == AiCollectionKind.ANALYSIS) "还没有收藏的 AI 分析" else "还没有收藏的 AI 总结",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = if (selectedKind == AiCollectionKind.ANALYSIS) {
                            "在视频评论区或视频 AI 助手中使用「AI 分析（简短）」后，会自动归档到这里。"
                        } else {
                            "在视频评论区或视频 AI 助手中使用「AI 总结（长篇）」后，会自动归档到这里，点进去还能继续跟 DeepSeek 对话。"
                        },
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = palette.textSecondary,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(visibleList, key = { it.id }) { item ->
                    val turnPairs = item.followUps.count { it.role == "user" }
                    val relTime = remember(item.updatedAtMs) { formatRelativeFeedTime(item.updatedAtMs / 1000L) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(palette.bgSurface)
                            .border(0.7.dp, palette.glassBorder, RoundedCornerShape(18.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activeRecordId = item.id
                            }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(accent.copy(alpha = 0.14f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                ) {
                                    Text(
                                        text = item.kind.shortBadge,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = accent,
                                    )
                                }
                                if (item.authorName.isNotBlank()) {
                                    Text(
                                        text = item.authorName,
                                        fontSize = 12.sp,
                                        color = palette.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (relTime.isNotBlank()) {
                                    Text(
                                        text = "· $relTime",
                                        fontSize = 11.5.sp,
                                        color = palette.textMuted,
                                        maxLines = 1,
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "删除",
                                tint = palette.textMuted,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable {
                                        AiCollectionStore.delete(context, item.id)
                                        Toast.makeText(context, "已删除", Toast.LENGTH_SHORT).show()
                                    },
                            )
                        }

                        Text(
                            text = item.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Text(
                            text = item.content.replace("\n", " ").trim(),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = palette.textSecondary,
                            maxLines = if (item.kind == AiCollectionKind.SUMMARY) 3 else 2,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = item.modelLabel.ifBlank { "DeepSeek AI" },
                                fontSize = 11.sp,
                                color = palette.textMuted,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChatBubbleOutline,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = if (turnPairs > 0) "已续聊 $turnPairs 轮 · 继续对话" else "点进继续与 DeepSeek 对话",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = accent,
                                )
                            }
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
            title = { Text("清空「${selectedKind.labelZh}」", color = palette.textPrimary) },
            text = { Text("确定要清空当前分类下的所有收藏及续聊记录吗？此操作不可撤销。", color = palette.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    AiCollectionStore.clearByKind(context, selectedKind)
                    showClearConfirm = false
                    Toast.makeText(context, "已清空 ${selectedKind.labelZh}", Toast.LENGTH_SHORT).show()
                }) {
                    Text("确认清空", color = palette.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("取消", color = palette.textSecondary)
                }
            },
        )
    }
}

@Composable
private fun AiCollectionDetailChatScreen(
    record: AiCollectionRecord,
    deepSeekClient: DeepSeekClient,
    isDeepSeekConfigured: Boolean,
    onOpenDeepSeekConfig: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val palette = LocalBiliPurePalette.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    val accent = palette.brandAccent

    var inputDraft by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }

    LaunchedEffect(record.followUps.size, isSending) {
        val total = 1 + record.followUps.size + if (isSending) 1 else 0
        if (total > 1) {
            runCatching { listState.animateScrollToItem(total - 1) }
        }
    }

    fun sendFollowUp(questionRaw: String) {
        val q = questionRaw.trim()
        if (q.isBlank() || isSending) return
        if (!isDeepSeekConfigured && !deepSeekClient.isConfigured()) {
            Toast.makeText(context, "请先配置 DeepSeek API Key", Toast.LENGTH_SHORT).show()
            onOpenDeepSeekConfig()
            return
        }
        inputDraft = ""
        keyboard?.hide()
        isSending = true
        scope.launch {
            val sysPrompt = buildString {
                appendLine("你是 MikuMiku 内置的 DeepSeek 智能对话助手。")
                appendLine("用户正在回顾之前收藏的一篇「${record.kind.labelZh}」，并希望沿着上次的${record.kind.labelZh}继续深入探讨。")
                appendLine("内容标题：《${record.title}》")
                if (record.authorName.isNotBlank()) appendLine("作者/UP主：${record.authorName}")
                if (record.contextBrief.isNotBlank()) {
                    appendLine("原始背景摘要：")
                    appendLine(record.contextBrief.take(1600))
                }
                appendLine("上次生成的「${record.kind.labelZh}」正文：")
                appendLine(record.content.take(3600))
                appendLine("请结合以上背景与历史对话，用自然、有条理、直接可落地的方式回答用户的新追问，避免空泛套话。")
            }
            val turns = buildList {
                record.followUps.takeLast(12).forEach { t ->
                    add(t.role to t.content)
                }
                add("user" to q)
            }
            val reply = runCatching {
                deepSeekClient.chatConversation(
                    systemPrompt = sysPrompt,
                    turns = turns,
                    maxTokens = 2600,
                )
            }.getOrElse { err ->
                "续聊失败：${err.message ?: "请检查网络或 DeepSeek API Key"}"
            }
            AiCollectionStore.appendFollowUpTurn(
                context = context,
                recordId = record.id,
                userQuestion = q,
                assistantReply = reply.replace("**", "").trim(),
            )
            isSending = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Detail Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(palette.bgSurface)
                        .border(0.7.dp, palette.glassBorder, CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = palette.textPrimary, modifier = Modifier.size(19.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.kind.labelZh,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                    )
                    Text(
                        text = record.title,
                        fontSize = 12.sp,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(palette.bgSurface)
                        .clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText(record.kind.labelZh, "${record.title}\n\n${record.content}"))
                            Toast.makeText(context, "已复制${record.kind.labelZh}", Toast.LENGTH_SHORT).show()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "复制", tint = palette.textSecondary, modifier = Modifier.size(17.dp))
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(palette.bgSurface)
                        .clickable(onClick = onDelete),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }

        HorizontalDivider(color = palette.divider.copy(alpha = 0.6f), thickness = 0.6.dp)

        // Original Summary/Analysis Card + Persisted DeepSeek Follow-up Conversation
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "origin_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.bgSurface)
                        .border(0.8.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.16f))
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = record.kind.labelZh,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                            )
                        }
                        if (record.authorName.isNotBlank()) {
                            Text(
                                text = record.authorName,
                                fontSize = 12.sp,
                                color = palette.textMuted,
                            )
                        }
                        if (record.modelLabel.isNotBlank()) {
                            Text(
                                text = "· ${record.modelLabel}",
                                fontSize = 11.5.sp,
                                color = palette.textMuted,
                            )
                        }
                    }

                    Text(
                        text = record.title,
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )

                    HorizontalDivider(color = palette.divider.copy(alpha = 0.5f), thickness = 0.5.dp)

                    Text(
                        text = record.content,
                        fontSize = 14.5.sp,
                        lineHeight = 23.sp,
                        color = palette.textPrimary.copy(alpha = 0.94f),
                    )
                }
            }

            if (record.followUps.isNotEmpty()) {
                item(key = "chat_divider") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = palette.divider.copy(alpha = 0.5f), thickness = 0.5.dp)
                        Text(
                            text = "DeepSeek 续聊记录",
                            fontSize = 11.5.sp,
                            color = palette.textMuted,
                            fontWeight = FontWeight.Medium,
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f), color = palette.divider.copy(alpha = 0.5f), thickness = 0.5.dp)
                    }
                }
            }

            items(record.followUps.indices.toList(), key = { "turn_${record.id}_$it" }) { idx ->
                val turn = record.followUps[idx]
                if (turn.role == "user") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
                                .background(accent.copy(alpha = if (palette.isDark) 0.24f else 0.14f))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = turn.content,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.bgSurface)
                            .border(0.7.dp, palette.glassBorder, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                            Text("DeepSeek 追问回复", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = accent)
                        }
                        Text(
                            text = turn.content,
                            fontSize = 14.sp,
                            lineHeight = 22.sp,
                            color = palette.textPrimary,
                        )
                    }
                }
            }

            if (isSending) {
                item(key = "thinking") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(vertical = 6.dp),
                    ) {
                        WhiteCardRefreshLoader(badgeSize = 26.dp, iconSize = 14.dp, tint = accent)
                        Text("DeepSeek 正在沿着上次内容继续思考…", fontSize = 12.5.sp, color = palette.textSecondary)
                    }
                }
            }
        }

        // Quick Follow-up Suggestion Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "展开讲讲最核心的要点",
                "提炼成可执行行动清单",
                "有哪些容易忽略的坑或反面观点？",
            ).forEach { quickPrompt ->
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.bgSurface)
                        .border(0.7.dp, palette.glassBorder, CircleShape)
                        .clickable(enabled = !isSending) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            sendFollowUp(quickPrompt)
                        }
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                ) {
                    Text(quickPrompt, fontSize = 12.sp, color = palette.textSecondary)
                }
            }
        }

        // Bottom Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.bgSurface)
                .border(0.6.dp, palette.divider.copy(alpha = 0.5f))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(palette.bgElevated)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                if (inputDraft.isBlank()) {
                    Text(
                        text = "沿着上次的${record.kind.labelZh}继续问 DeepSeek…",
                        fontSize = 13.5.sp,
                        color = palette.textMuted,
                    )
                }
                BasicTextField(
                    value = inputDraft,
                    onValueChange = { inputDraft = it },
                    textStyle = TextStyle(
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    ),
                    cursorBrush = SolidColor(accent),
                    singleLine = false,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { sendFollowUp(inputDraft) }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (inputDraft.isNotBlank() && !isSending) accent else palette.bgElevated)
                    .clickable(enabled = inputDraft.isNotBlank() && !isSending) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        sendFollowUp(inputDraft)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "发送",
                    tint = if (inputDraft.isNotBlank() && !isSending) Color.White else palette.textMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
