package com.bilipure.music.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LiveHelp
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Subject
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bilipure.music.core.ai.AiCollectionKind
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.BiliVideoAiContext
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.DeepSeekModel
import com.bilipure.music.domain.model.VideoAiChatMessage
import com.bilipure.music.domain.model.VideoAiThinkingDepth
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale

/**
 * YouTube-Ask-AI style DeepSeek Video Intelligence Bottom Sheet:
 * - Light scrim so the playing 16:9 video stays live & visible right above the sheet
 * - Clickable DeepSeek model & thinking-depth selector (`V4-flash` / `V4-pro` / `R1` / `V3` + 低/中/高)
 * - Initial state: 「总结视频」 + 「推荐相关内容」 + 3 DeepSeek-generated video-specific question cards
 * - Clean prose multi-turn Q&A grounded in real Bilibili subtitles, official chapters, danmaku & hot comments
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DeepSeekVideoAiSheet(
    video: BiliVideoItem,
    aiContext: BiliVideoAiContext?,
    isPreparingContext: Boolean,
    starterQuestions: List<String>,
    messages: List<VideoAiChatMessage>,
    isThinking: Boolean,
    isDeepSeekConfigured: Boolean,
    selectedModel: DeepSeekModel = DeepSeekModel.V4_FLASH,
    onSelectModel: (DeepSeekModel) -> Unit = {},
    thinkingDepth: VideoAiThinkingDepth = VideoAiThinkingDepth.MEDIUM,
    onSelectThinkingDepth: (VideoAiThinkingDepth) -> Unit = {},
    onAskQuestion: (question: String, isSummary: Boolean) -> Unit,
    onRequestAiMode: ((kind: AiCollectionKind) -> Unit)? = null,
    onRecommendRelated: () -> Unit,
    onClearChat: () -> Unit,
    onSelectRelatedVideo: (BiliVideoItem) -> Unit,
    onOpenDeepSeekConfig: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    val biliPink = palette.brandAccent

    var inputText by remember { mutableStateOf("") }
    var showModelDepthDialog by remember { mutableStateOf(false) }

    val sheetBg = if (palette.isDark) palette.bgSurface else Color.White
    val cardBorder = if (palette.isDark) Color(0x28FFFFFF) else Color(0xFFDDE0E6)
    val inputBg = if (palette.isDark) palette.bgElevated else Color(0xFFF1F2F5)
    val primaryInk = if (palette.isDark) palette.textPrimary else Color(0xFF14161A)

    LaunchedEffect(messages.size, isThinking) {
        if (messages.isNotEmpty()) {
            val targetIdx = (messages.size + if (isThinking) 1 else 0).coerceAtLeast(0)
            runCatching { listState.animateScrollToItem(targetIdx) }
        }
    }

    fun sendCurrentInput() {
        val clean = inputText.trim()
        if (clean.isBlank() || isThinking) return
        inputText = ""
        keyboard?.hide()
        onAskQuestion(clean, false)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetBg,
        contentColor = primaryInk,
        scrimColor = Color(0x26000000),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (palette.isDark) Color(0x3DFFFFFF) else Color(0xFFD5D8DF)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (messages.isNotEmpty()) Modifier.fillMaxHeight(0.72f) else Modifier)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            // Header Row: "询问有关此视频的问题" + clickable DeepSeek Model/Depth pill + Clear + Close `×`
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "询问有关此视频的问题",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // Clickable DeepSeek Model & Thinking Depth Selector Pill
                        Row(
                            modifier = Modifier
                                .pressableScale(0.95f)
                                .clip(RoundedCornerShape(50))
                                .background(biliPink.copy(alpha = if (palette.isDark) 0.18f else 0.11f))
                                .border(
                                    width = 0.75.dp,
                                    color = biliPink.copy(alpha = if (palette.isDark) 0.42f else 0.30f),
                                    shape = RoundedCornerShape(50),
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showModelDepthDialog = true
                                }
                                .padding(start = 7.dp, end = 5.dp, top = 2.5.dp, bottom = 2.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "选择 DeepSeek 模型与思考深度",
                                tint = biliPink,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "DeepSeek · ${selectedModel.shortLabel} · 深度${thinkingDepth.shortLabel}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = biliPink,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = biliPink,
                                modifier = Modifier.size(14.dp),
                            )
                        }

                        if (!isDeepSeekConfigured) {
                            Text(
                                text = "配置 Key",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = biliPink,
                                modifier = Modifier.clickable(onClick = onOpenDeepSeekConfig),
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (messages.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onClearChat()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "新对话",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭",
                            tint = primaryInk,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }

            HorizontalDivider(
                color = if (palette.isDark) Color(0x18FFFFFF) else Color(0xFFECEEF2),
                thickness = 0.7.dp,
            )

            // Main scrollable area: Starter Cards OR Multi-turn Chat Stream
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = messages.isNotEmpty()),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (messages.isEmpty()) {
                    // 1. 「AI 分析（简短速览）」 vs 「AI 总结（深度长文）」 — clearly separated & auto-saved to Settings -> AI 收藏
                    item(key = "starter_analysis_summary_split") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .pressableScale(0.97f)
                                    .clip(RoundedCornerShape(15.dp))
                                    .background(biliPink.copy(alpha = if (palette.isDark) 0.14f else 0.08f))
                                    .border(0.8.dp, biliPink.copy(alpha = 0.35f), RoundedCornerShape(15.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (onRequestAiMode != null) {
                                            onRequestAiMode(AiCollectionKind.ANALYSIS)
                                        } else {
                                            onAskQuestion("请用简短精炼的几句话快速分析这个视频的核心看点与亮点。", false)
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = biliPink, modifier = Modifier.size(16.dp))
                                    Text("AI 分析", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = primaryInk)
                                }
                                Text(
                                    text = "简短速览 · 核心看点与亮点",
                                    fontSize = 11.sp,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .pressableScale(0.97f)
                                    .clip(RoundedCornerShape(15.dp))
                                    .background(if (palette.isDark) palette.bgElevated else Color(0xFFF6F8FC))
                                    .border(0.8.dp, cardBorder, RoundedCornerShape(15.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (onRequestAiMode != null) {
                                            onRequestAiMode(AiCollectionKind.SUMMARY)
                                        } else {
                                            onAskQuestion("请详细全面地总结这个视频的核心内容、分段要点与关键结论。", true)
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Subject, contentDescription = null, tint = biliPink, modifier = Modifier.size(16.dp))
                                    Text("AI 总结", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = primaryInk)
                                }
                                Text(
                                    text = "深度长文 · 自动存入 AI 收藏",
                                    fontSize = 11.sp,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    // 2. 「推荐相关内容」
                    item(key = "starter_related") {
                        VideoAiPromptCard(
                            icon = Icons.Rounded.SmartDisplay,
                            text = "推荐相关内容",
                            borderColor = cardBorder,
                            textColor = primaryInk,
                            iconColor = primaryInk,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRecommendRelated()
                            },
                        )
                    }
                    // 3. Three Dynamic DeepSeek Video-Specific Questions
                    items(starterQuestions.take(3), key = { "sq_$it" }) { q ->
                        VideoAiPromptCard(
                            icon = Icons.AutoMirrored.Rounded.LiveHelp,
                            text = q,
                            borderColor = cardBorder,
                            textColor = primaryInk,
                            iconColor = primaryInk,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onAskQuestion(q, false)
                            },
                        )
                    }
                } else {
                    items(messages, key = { it.id }) { msg ->
                        if (msg.isUser) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
                                        .background(if (palette.isDark) biliPink.copy(alpha = 0.24f) else if (palette.isAccentVariant) palette.accentSoft else Color(0xFFFFEEF3))
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = msg.text,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        color = if (palette.isDark) Color.White else Color(0xFF1F2329),
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        } else {
                            // Clean DeepSeek Assistant Reply Card (no timestamp jump buttons)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (palette.isDark) palette.bgElevated else Color(0xFFF7F8FA))
                                    .border(0.7.dp, cardBorder, RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = biliPink,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = if (msg.modelLabel.isNotBlank()) "DeepSeek · ${msg.modelLabel}" else "DeepSeek 视频助手",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = biliPink,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "复制回答",
                                        tint = palette.textMuted,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                cm.setPrimaryClip(ClipData.newPlainText("ai_reply", msg.text))
                                                Toast.makeText(context, "已复制回答", Toast.LENGTH_SHORT).show()
                                            },
                                    )
                                }

                                Text(
                                    text = msg.text,
                                    fontSize = 14.sp,
                                    lineHeight = 21.5.sp,
                                    color = if (msg.isError) palette.danger else primaryInk,
                                )

                                // Clickable Related Videos inside 「推荐相关内容」 reply
                                if (msg.relatedVideos.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        msg.relatedVideos.take(4).forEach { rel ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(sheetBg)
                                                    .border(0.6.dp, cardBorder, RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onSelectRelatedVideo(rel)
                                                    }
                                                    .padding(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                AsyncImage(
                                                    model = rel.coverUrl,
                                                    contentDescription = rel.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .width(88.dp)
                                                        .aspectRatio(16f / 9f)
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(Color(0xFF1A1C22)),
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = rel.title,
                                                        fontSize = 12.5.sp,
                                                        lineHeight = 16.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = primaryInk,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Spacer(Modifier.height(3.dp))
                                                    Text(
                                                        text = "${rel.authorName} · ${Formatters.formatPlayCount(rel.viewCount)}观看",
                                                        fontSize = 11.sp,
                                                        color = palette.textSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isThinking) {
                        item(key = "ai_thinking") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (palette.isDark) palette.bgElevated else Color(0xFFF7F8FA))
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                WhiteCardRefreshLoader(badgeSize = 24.dp, iconSize = 14.dp, tint = biliPink)
                                Text(
                                    text = "DeepSeek ${selectedModel.shortLabel}（深度${thinkingDepth.shortLabel}）正在分析视频内容…",
                                    fontSize = 13.sp,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                    }

                    // Quick follow-up suggestions below the conversation
                    if (!isThinking) {
                        val remainingSuggestions = starterQuestions.filterNot { q ->
                            messages.any { it.isUser && it.text.contains(q) }
                        }.take(2)
                        if (remainingSuggestions.isNotEmpty()) {
                            item(key = "follow_up_chips") {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    remainingSuggestions.forEach { q ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .border(0.8.dp, cardBorder, RoundedCornerShape(50))
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onAskQuestion(q, false)
                                                }
                                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                        ) {
                                            Text(
                                                text = q,
                                                fontSize = 12.sp,
                                                color = palette.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Pinned Pill Input Bar (compact, no disclaimer or extra whitespace)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(sheetBg)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(50))
                            .background(inputBg)
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (inputText.isEmpty()) {
                            Text(
                                text = "提问…",
                                fontSize = 14.5.sp,
                                color = palette.textMuted,
                            )
                        }
                        BasicTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = primaryInk,
                                fontSize = 14.5.sp,
                            ),
                            cursorBrush = SolidColor(biliPink),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { sendCurrentInput() }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    val canSend = inputText.isNotBlank() && !isThinking
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .pressableScale()
                            .clip(CircleShape)
                            .clickable(enabled = canSend) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                sendCurrentInput()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "发送提问",
                            tint = if (canSend) biliPink else palette.textMuted.copy(alpha = 0.65f),
                            modifier = Modifier.size(23.dp),
                        )
                    }
                }
            }
        }
    }

    // Minimalist DeepSeek Model + Thinking Depth Config Dialog
    if (showModelDepthDialog) {
        Dialog(onDismissRequest = { showModelDepthDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(sheetBg)
                    .border(
                        width = 0.7.dp,
                        color = if (palette.isDark) Color(0x22FFFFFF) else Color(0x14000000),
                        shape = RoundedCornerShape(22.dp),
                    )
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = biliPink,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = "分析配置",
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryInk,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable { showModelDepthDialog = false },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭",
                            tint = palette.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Section 1: 2x2 Minimal Model Grid
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "模型",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textMuted,
                    )
                    val modelRows = DeepSeekModel.entries.chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        modelRows.forEach { rowModels ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowModels.forEach { model ->
                                    val isSelected = model == selectedModel
                                    val tag = when (model) {
                                        DeepSeekModel.V4_FLASH -> "极速"
                                        DeepSeekModel.V4_PRO -> "旗舰"
                                        DeepSeekModel.REASONER_R1 -> "深度推理"
                                        DeepSeekModel.CHAT_V3 -> "经典"
                                    }
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .pressableScale(0.97f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (isSelected) biliPink.copy(alpha = if (palette.isDark) 0.20f else 0.10f)
                                                else inputBg
                                            )
                                            .border(
                                                width = if (isSelected) 1.2.dp else 0.7.dp,
                                                color = if (isSelected) biliPink else cardBorder,
                                                shape = RoundedCornerShape(12.dp),
                                            )
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectModel(model)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = model.shortLabel,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) biliPink else primaryInk,
                                            maxLines = 1,
                                        )
                                        Text(
                                            text = tag,
                                            fontSize = 10.5.sp,
                                            color = if (isSelected) biliPink.copy(alpha = 0.85f) else palette.textMuted,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Section 2: Segmented Thinking Depth Bar
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "思考深度",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textMuted,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(inputBg)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        VideoAiThinkingDepth.entries.forEach { depth ->
                            val isSelected = depth == thinkingDepth
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .pressableScale(0.97f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (isSelected) biliPink else Color.Transparent)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectThinkingDepth(depth)
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = depth.shortLabel,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else palette.textSecondary,
                                )
                            }
                        }
                    }
                }

                // Primary Confirm Button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .pressableScale(0.98f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(biliPink)
                        .clickable {
                            showModelDepthDialog = false
                            Toast.makeText(
                                context,
                                "已设为 ${selectedModel.shortLabel} · 深度${thinkingDepth.shortLabel}",
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "完成",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoAiPromptCard(
    icon: ImageVector,
    text: String,
    borderColor: Color,
    textColor: Color,
    iconColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressableScale()
            .clip(RoundedCornerShape(16.dp))
            .border(0.95.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = textColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
