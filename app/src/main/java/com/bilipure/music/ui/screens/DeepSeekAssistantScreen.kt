package com.bilipure.music.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.bilipure.music.core.ai.AiCollectionStore
import com.bilipure.music.core.ai.DeepSeekChatMessage
import com.bilipure.music.core.ai.DeepSeekChatStore
import com.bilipure.music.core.ai.DeepSeekClient
import com.bilipure.music.core.message.BiliMessageUnreadSummary
import com.bilipure.music.domain.model.DeepSeekModel
import com.bilipure.music.domain.model.VideoAiThinkingDepth
import com.bilipure.music.ui.components.MikuBottomNavTab
import com.bilipure.music.ui.components.MikuBottomNavigationBar
import com.bilipure.music.ui.components.WhiteCardRefreshLoader
import com.bilipure.music.ui.components.formatRelativeFeedTime
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.LocalVideoSunnyMode
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.launch

private enum class DeepSeekChatMode(
    val label: String,
    val desc: String,
    val model: DeepSeekModel,
    val depth: VideoAiThinkingDepth,
) {
    AUTO("自动", "V4 Flash 均衡速度与深度思考", DeepSeekModel.V4_FLASH, VideoAiThinkingDepth.MEDIUM),
    DEEP("深度思考", "V4 Pro 复杂分析与长文写作", DeepSeekModel.V4_PRO, VideoAiThinkingDepth.HIGH),
    FAST("极速", "V3 极速直出日常问答", DeepSeekModel.CHAT_V3, VideoAiThinkingDepth.LOW),
    REASON("推理", "R1 严谨逻辑与代码推演", DeepSeekModel.REASONER_R1, VideoAiThinkingDepth.HIGH),
}

private data class QuickPromptSuggestion(
    val icon: ImageVector,
    val label: String,
    val prompt: String,
)

private val DEEPSEEK_QUICK_PROMPTS = listOf(
    QuickPromptSuggestion(
        icon = Icons.Rounded.AutoAwesome,
        label = "深度分析一个问题",
        prompt = "请帮我用结构化思维深度分析：如何高效地系统学习一项新技能并建立正反馈？",
    ),
    QuickPromptSuggestion(
        icon = Icons.Rounded.SmartDisplay,
        label = "推荐值得看的视频方向",
        prompt = "请为我推荐 5 个 B 站上特别有信息量、适合提升眼界或实用技能的优质内容方向。",
    ),
    QuickPromptSuggestion(
        icon = Icons.Rounded.MusicNote,
        label = "按心情推荐歌单",
        prompt = "我现在想安静专注一会儿，请推荐 6 首旋律高级、适合循环听的日系/器乐/独立音乐并简述理由。",
    ),
    QuickPromptSuggestion(
        icon = Icons.Rounded.Tune,
        label = "帮我定制算法偏好",
        prompt = "我想把 MikuMiku 的推荐算法调得更有干货、少一点水帖和营销号，应该怎么写一句自然语言指令？",
    ),
)

/**
 * X / Grok-inspired centered DeepSeek AI Assistant screen accessible directly from the middle tab
 * of the 2nd-floor bottom navigation bar.
 *
 * Features:
 * - Pure OLED Dark (and Sunny White-Blue adaptive) minimalist canvas
 * - Top bar: Avatar/Profile | "DeepSeek" | History Sheet + New Chat
 * - Empty welcome state: centered geometric emblem + bottom-left stacked rounded suggestion pills
 * - Floating rounded composer card ("随便问点什么") with "+" new/collection button, mode selector pill ("自动 ▾"),
 *   and high-contrast pill Send CTA
 * - Persisted multi-turn conversation history + one-tap save into Settings -> AI 收藏
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeepSeekAssistantScreen(
    deepSeekClient: DeepSeekClient,
    isDeepSeekConfigured: Boolean,
    isBiliLoggedIn: Boolean,
    unreadSummary: BiliMessageUnreadSummary,
    onOpenMikuProfile: () -> Unit,
    onOpenDeepSeekConfig: () -> Unit,
    onOpenAiCollection: () -> Unit,
    onBottomTabClick: (MikuBottomNavTab) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val isSunny = LocalVideoSunnyMode.current
    val palette = remember(isSunny) { com.bilipure.music.ui.theme.videoFloorPalette(isSunny) }
    val isDark = !isSunny

    val threads by DeepSeekChatStore.threads.collectAsState()
    LaunchedEffect(Unit) {
        DeepSeekChatStore.ensureInitialized(context)
        AiCollectionStore.ensureInitialized(context)
    }

    var activeThreadId by remember { mutableStateOf<String?>(null) }
    var draftMessages by remember { mutableStateOf<List<DeepSeekChatMessage>>(emptyList()) }
    var inputText by remember { mutableStateOf("") }
    var isThinking by remember { mutableStateOf(false) }
    var selectedMode by remember { mutableStateOf(DeepSeekChatMode.AUTO) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showModeSheet by remember { mutableStateOf(false) }

    val activeThread = remember(threads, activeThreadId) {
        activeThreadId?.let { id -> threads.firstOrNull { it.id == id } }
    }
    val displayedMessages = activeThread?.messages ?: draftMessages
    val listState = rememberLazyListState()

    val pageBg = if (isDark) Color(0xFF000000) else Color(0xFFF6FAFF)
    val cardBg = if (isDark) Color(0xFF141519) else Color.White
    val pillBg = if (isDark) Color(0xFF18191E) else Color(0xFFEDF3FC)
    val borderCol = if (isDark) Color(0x1CFFFFFF) else Color(0x1C1D8BFF)
    val ink = if (isDark) Color(0xFFF2F3F7) else Color(0xFF0F172A)
    val subInk = if (isDark) Color(0xFF8A8E99) else Color(0xFF5B6B82)
    val accent = palette.brandAccent

    BackHandler(enabled = true) {
        onBack()
    }

    LaunchedEffect(displayedMessages.size, isThinking) {
        val total = displayedMessages.size + if (isThinking) 1 else 0
        if (total > 0) {
            runCatching { listState.animateScrollToItem(total - 1) }
        }
    }

    fun startNewChat() {
        if (isThinking) return
        activeThreadId = null
        draftMessages = emptyList()
        inputText = ""
    }

    fun sendPrompt(rawPrompt: String) {
        val q = rawPrompt.trim()
        if (q.isBlank() || isThinking) return
        if (!isDeepSeekConfigured && !deepSeekClient.isConfigured()) {
            Toast.makeText(context, "请先配置 DeepSeek API Key", Toast.LENGTH_SHORT).show()
            onOpenDeepSeekConfig()
            return
        }
        inputText = ""
        keyboard?.hide()
        val pendingUser = DeepSeekChatMessage(role = "user", content = q)
        val historyBefore = displayedMessages
        draftMessages = historyBefore + pendingUser
        isThinking = true
        val modeSnap = selectedMode
        val threadIdSnap = activeThreadId

        scope.launch {
            val sysPrompt = buildString {
                appendLine("你是 MikuMiku 内置的 DeepSeek 智能助手。")
                appendLine("请用自然、清晰、有信息量且直接可执行的简体中文回答用户问题，避免冗余废话。")
            }
            val turns = buildList {
                historyBefore.takeLast(14).forEach { m ->
                    add(m.role to m.content)
                }
                add("user" to q)
            }
            val reply = runCatching {
                deepSeekClient.chatConversation(
                    systemPrompt = sysPrompt,
                    turns = turns,
                    maxTokens = 3000,
                    overrideModel = modeSnap.model,
                    thinkingDepth = modeSnap.depth,
                )
            }.getOrElse { err ->
                "回复失败：${err.message ?: "请检查网络或 DeepSeek API Key"}"
            }
            val cleanReply = reply.replace("**", "").trim()
            val savedThread = DeepSeekChatStore.saveTurn(
                context = context,
                threadId = threadIdSnap,
                userText = q,
                assistantText = cleanReply,
                modelLabel = "DeepSeek · ${modeSnap.label}",
            )
            activeThreadId = savedThread.id
            draftMessages = savedThread.messages
            isThinking = false
        }
    }

    val cachedMikuUser = remember { MikuSession.peekCachedSnapshot() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding(),
        ) {
            // 1. X / Grok-style Minimalist Top Header: Avatar | DeepSeek | History + New Chat
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(pillBg)
                        .border(0.7.dp, borderCol, CircleShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenMikuProfile()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (cachedMikuUser != null) {
                        MikuAvatarBadge(
                            avatarPath = cachedMikuUser.avatarPath,
                            size = 34.dp,
                            cornerRadius = 17.dp,
                            palette = palette,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回",
                            tint = ink,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Text(
                    text = "DeepSeek",
                    color = ink,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showHistorySheet = true
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = "历史对话",
                            tint = ink,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (displayedMessages.isNotEmpty()) {
                                    startNewChat()
                                    Toast.makeText(context, "已开启新对话", Toast.LENGTH_SHORT).show()
                                } else {
                                    onOpenDeepSeekConfig()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (displayedMessages.isNotEmpty()) Icons.Rounded.EditNote else Icons.Rounded.Settings,
                            contentDescription = if (displayedMessages.isNotEmpty()) "新对话" else "API 设置",
                            tint = ink,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }

            // 2. Main Chat Area OR Grok-Style Empty Welcome Canvas
            if (displayedMessages.isEmpty() && !isThinking) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    // Centered minimalist geometric orbit-slash emblem (Grok-inspired clean watermark)
                    Canvas(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(bottom = 86.dp)
                            .size(92.dp),
                    ) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val r = size.minDimension * 0.34f
                        val emblemColor = if (isDark) Color(0xFF2C2E35) else Color(0xFFD0DEEE)
                        drawCircle(
                            color = emblemColor,
                            radius = r,
                            center = c,
                            style = Stroke(width = 7.dp.toPx()),
                        )
                        drawLine(
                            color = emblemColor,
                            start = Offset(c.x - r * 1.18f, c.y + r * 1.18f),
                            end = Offset(c.x + r * 1.18f, c.y - r * 1.18f),
                            strokeWidth = 6.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }

                    // Bottom-left stacked floating rounded suggestion pills
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DEEPSEEK_QUICK_PROMPTS.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .pressableScale(0.97f)
                                    .clip(CircleShape)
                                    .background(pillBg)
                                    .border(0.7.dp, borderCol, CircleShape)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        sendPrompt(item.prompt)
                                    }
                                    .padding(horizontal = 15.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = if (item == DEEPSEEK_QUICK_PROMPTS.first()) accent else ink.copy(alpha = 0.85f),
                                    modifier = Modifier.size(17.dp),
                                )
                                Text(
                                    text = item.label,
                                    color = ink,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(displayedMessages, key = { it.id }) { msg ->
                        if (msg.role == "user") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp))
                                        .background(if (isDark) Color(0xFF20222A) else accent.copy(alpha = 0.14f))
                                        .border(0.6.dp, borderCol, RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp))
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = msg.content,
                                        color = ink,
                                        fontSize = 14.5.sp,
                                        lineHeight = 21.sp,
                                    )
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(cardBg)
                                    .border(0.7.dp, borderCol, RoundedCornerShape(18.dp))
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
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = msg.modelLabel.ifBlank { "DeepSeek" },
                                            color = accent,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Icon(
                                            imageVector = Icons.Rounded.BookmarkAdd,
                                            contentDescription = "存入 AI 收藏",
                                            tint = subInk,
                                            modifier = Modifier
                                                .size(17.dp)
                                                .clickable {
                                                    val kind = if (msg.content.length >= 260) AiCollectionKind.SUMMARY else AiCollectionKind.ANALYSIS
                                                    AiCollectionStore.saveOrUpdate(
                                                        context = context,
                                                        kind = kind,
                                                        sourceId = msg.id,
                                                        title = activeThread?.title ?: "DeepSeek 对话记录",
                                                        authorName = "DeepSeek 助手",
                                                        content = msg.content,
                                                        modelLabel = msg.modelLabel.ifBlank { "DeepSeek" },
                                                        sourceType = "chat",
                                                    )
                                                    Toast.makeText(context, "已存入 设置 → AI 收藏（${kind.labelZh}）", Toast.LENGTH_SHORT).show()
                                                },
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "复制",
                                            tint = subInk,
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                    cm?.setPrimaryClip(ClipData.newPlainText("DeepSeek", msg.content))
                                                    Toast.makeText(context, "已复制回答", Toast.LENGTH_SHORT).show()
                                                },
                                        )
                                    }
                                }
                                Text(
                                    text = msg.content,
                                    color = ink,
                                    fontSize = 14.5.sp,
                                    lineHeight = 22.5.sp,
                                )
                            }
                        }
                    }

                    if (isThinking) {
                        item(key = "ds_thinking") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(vertical = 6.dp),
                            ) {
                                WhiteCardRefreshLoader(badgeSize = 26.dp, iconSize = 14.dp, tint = accent)
                                Text(
                                    text = "DeepSeek（${selectedMode.label}）正在思考…",
                                    color = subInk,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
            }

            // 3. Grok-style Floating Rounded Composer Card ("随便问点什么")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(cardBg)
                    .border(0.7.dp, borderCol, RoundedCornerShape(24.dp))
                    .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (inputText.isBlank()) {
                        Text(
                            text = "随便问点什么",
                            color = subInk,
                            fontSize = 16.sp,
                        )
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        textStyle = TextStyle(
                            color = ink,
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                        ),
                        cursorBrush = SolidColor(accent),
                        maxLines = 5,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { sendPrompt(inputText) }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Bottom toolbar row inside composer card: [+] [🚀 自动 ▾]    [AI 收藏] [发送 ↑]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(pillBg)
                                .border(0.6.dp, borderCol, CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    startNewChat()
                                    Toast.makeText(context, "已新建空白对话", Toast.LENGTH_SHORT).show()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "新对话", tint = ink, modifier = Modifier.size(19.dp))
                        }

                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(pillBg)
                                .border(0.6.dp, borderCol, CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showModeSheet = true
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RocketLaunch,
                                contentDescription = null,
                                tint = ink,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = selectedMode.label,
                                color = ink,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = subInk,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(pillBg)
                                .border(0.6.dp, borderCol, CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenAiCollection()
                                }
                                .padding(horizontal = 11.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = "AI 收藏",
                                color = subInk,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }

                        val canSend = inputText.isNotBlank() && !isThinking
                        val ctaBg = when {
                            canSend && isDark -> Color.White
                            canSend -> accent
                            isDark -> Color(0xFF25272F)
                            else -> Color(0xFFDCE8F8)
                        }
                        val ctaInk = when {
                            canSend && isDark -> Color.Black
                            canSend -> Color.White
                            else -> subInk
                        }
                        Row(
                            modifier = Modifier
                                .pressableScale(0.95f)
                                .clip(CircleShape)
                                .background(ctaBg)
                                .clickable(enabled = !isThinking) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (inputText.isNotBlank()) {
                                        sendPrompt(inputText)
                                    } else if (!isDeepSeekConfigured) {
                                        onOpenDeepSeekConfig()
                                    } else {
                                        Toast.makeText(context, "输入你想问 DeepSeek 的任何问题", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(horizontal = 15.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "发送",
                                tint = ctaInk,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = if (!isDeepSeekConfigured) "配置 API" else "发送",
                                color = ctaInk,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // 4. Unified 5-Tab Bottom Bar directly beneath (just like X's Grok screen!)
            MikuBottomNavigationBar(
                selectedTab = MikuBottomNavTab.AI_ASSISTANT,
                isVisible = true,
                isDark = isDark,
                accentColor = accent,
                unreadSummary = unreadSummary,
                isBiliLoggedIn = isBiliLoggedIn,
                onTabClick = onBottomTabClick,
            )
        }
    }

    // Model / Mode Selector Sheet
    if (showModeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showModeSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = cardBg,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 8.dp)
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("选择 DeepSeek 对话模式", color = ink, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                DeepSeekChatMode.entries.forEach { mode ->
                    val sel = mode == selectedMode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (sel) accent.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable {
                                selectedMode = mode
                                showModeSheet = false
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mode.label, color = if (sel) accent else ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(mode.desc, color = subInk, fontSize = 12.5.sp)
                        }
                        if (sel) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
        }
    }

    // History Drawer / Bottom Sheet
    if (showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = cardBg,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 8.dp)
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("DeepSeek 历史对话", color = ink, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "+ 新对话",
                        color = accent,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                startNewChat()
                                showHistorySheet = false
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }

                if (threads.isEmpty()) {
                    Text(
                        text = "暂无历史对话，发出第一条消息后会自动保存。",
                        color = subInk,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 20.dp),
                    )
                } else {
                    threads.take(20).forEach { thread ->
                        val isCurrent = thread.id == activeThreadId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isCurrent) accent.copy(alpha = 0.14f) else pillBg)
                                .clickable {
                                    activeThreadId = thread.id
                                    draftMessages = thread.messages
                                    showHistorySheet = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = thread.title,
                                    color = if (isCurrent) accent else ink,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${thread.messages.size / 2} 轮对话 · ${formatRelativeFeedTime(thread.updatedAtMs / 1000L)}",
                                    color = subInk,
                                    fontSize = 11.5.sp,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "删除对话",
                                tint = subInk,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable {
                                        DeepSeekChatStore.deleteThread(context, thread.id)
                                        if (activeThreadId == thread.id) startNewChat()
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}
