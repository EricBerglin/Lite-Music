package com.bilipure.music.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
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
import com.bilipure.music.core.ai.AgentActionChip
import com.bilipure.music.core.ai.AgentLiveCard
import com.bilipure.music.core.ai.AgentTrackCard
import com.bilipure.music.core.ai.AgentVideoCard
import com.bilipure.music.core.ai.AiCollectionKind
import com.bilipure.music.core.ai.AiCollectionStore
import com.bilipure.music.core.ai.DeepSeekChatMessage
import com.bilipure.music.core.ai.DeepSeekChatStore
import com.bilipure.music.core.ai.DeepSeekClient
import com.bilipure.music.core.ai.DeepSeekVoiceCallController
import com.bilipure.music.core.ai.MikuAgentEngine
import com.bilipure.music.core.ai.MikuAgentExecutionResult
import com.bilipure.music.core.ai.VoiceCallPhase
import com.bilipure.music.core.ai.VoiceCallUiState
import com.bilipure.music.core.live.FollowedLiveRailController
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.message.BiliMessageUnreadSummary
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.DeepSeekModel
import com.bilipure.music.domain.model.Track
import com.bilipure.music.domain.model.VideoAiThinkingDepth
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import com.bilipure.music.ui.components.DeepSeekIcons
import com.bilipure.music.ui.components.MikuBottomNavTab
import com.bilipure.music.ui.components.MikuBottomNavigationBar
import com.bilipure.music.ui.components.MonochromeDeepSeekParticleEmblem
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
        icon = DeepSeekIcons.Whale,
        label = "深度分析一个问题",
        prompt = "请帮我用结构化思维深度分析：如何高效地系统学习一项新技能并建立正反馈？",
    ),
    QuickPromptSuggestion(
        icon = Icons.Rounded.SmartDisplay,
        label = "帮我推荐值得看的视频",
        prompt = "我想看几个高信息量的科技数码或实用效率科普视频，帮我直接推荐几个能看的",
    ),
    QuickPromptSuggestion(
        icon = Icons.Rounded.MusicNote,
        label = "按心情推荐可播歌单",
        prompt = "我现在想安静专注一会儿，帮我推荐几首旋律高级的日系器乐或轻音乐",
    ),
    QuickPromptSuggestion(
        icon = Icons.Rounded.Tune,
        label = "帮我调教推荐算法",
        prompt = "帮我把推荐算法调成多推科技和知识，少推娱乐和游戏",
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
    biliApi: BiliApiService? = null,
    followedLiveRailController: FollowedLiveRailController? = null,
    isDeepSeekConfigured: Boolean,
    isBiliLoggedIn: Boolean,
    unreadSummary: BiliMessageUnreadSummary,
    onOpenMikuProfile: () -> Unit,
    onOpenDeepSeekConfig: () -> Unit,
    onOpenAiCollection: () -> Unit,
    onOpenVideo: (BiliVideoItem) -> Unit = {},
    onPlayTrack: (Track, List<Track>) -> Unit = { _, _ -> },
    onOpenLiveRoom: (LiveRoom) -> Unit = {},
    onAgentNavigate: (String) -> Unit = {},
    onPauseBackgroundMusic: () -> Unit = {},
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
    var streamingReasoning by remember { mutableStateOf("") }
    var streamingContent by remember { mutableStateOf("") }
    var streamingThinkingMs by remember { mutableLongStateOf(0L) }
    var agentStatusText by remember { mutableStateOf("") }
    var streamingAgentResult by remember { mutableStateOf<MikuAgentExecutionResult?>(null) }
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

    val voiceController = remember(context, deepSeekClient) {
        DeepSeekVoiceCallController(
            context = context,
            deepSeekClient = deepSeekClient,
            scope = scope,
            getHistoryTurns = {
                val cur = activeThreadId?.let { id -> DeepSeekChatStore.threads.value.firstOrNull { it.id == id } }?.messages
                    ?: draftMessages
                cur.map { it.role to it.content }
            },
            getModelAndDepth = { selectedMode.model to selectedMode.depth },
            onTurnCompleted = { userText, assistantText, reasoning, thinkingMs ->
                val savedThread = DeepSeekChatStore.saveTurn(
                    context = context,
                    threadId = activeThreadId,
                    userText = userText,
                    assistantText = assistantText,
                    modelLabel = "DeepSeek · ${selectedMode.label} · 语音",
                    reasoning = reasoning,
                    thinkingDurationMs = thinkingMs,
                )
                activeThreadId = savedThread.id
                draftMessages = savedThread.messages
            },
        )
    }
    val voiceState by voiceController.state.collectAsState()
    DisposableEffect(voiceController) {
        onDispose { voiceController.release() }
    }

    fun launchVoiceCall() {
        if (!isDeepSeekConfigured && !deepSeekClient.isConfigured()) {
            Toast.makeText(context, "请先配置 DeepSeek API Key", Toast.LENGTH_SHORT).show()
            onOpenDeepSeekConfig()
            return
        }
        keyboard?.hide()
        onPauseBackgroundMusic()
        voiceController.startCall()
    }

    val recordAudioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            launchVoiceCall()
        } else {
            Toast.makeText(context, "需要麦克风权限才能开启语音通话", Toast.LENGTH_SHORT).show()
        }
    }

    fun requestAndStartVoiceCall() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchVoiceCall()
        } else {
            recordAudioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    BackHandler(enabled = true) {
        if (voiceState.isActive) {
            voiceController.endCall()
        } else {
            onBack()
        }
    }

    LaunchedEffect(displayedMessages.size, isThinking, streamingReasoning.length / 80, streamingContent.length / 80) {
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
        streamingReasoning = ""
        streamingContent = ""
        streamingThinkingMs = 0L
        agentStatusText = ""
        streamingAgentResult = null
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
        streamingReasoning = ""
        streamingContent = ""
        streamingThinkingMs = 0L
        agentStatusText = ""
        streamingAgentResult = null
        isThinking = true
        val modeSnap = selectedMode
        val threadIdSnap = activeThreadId

        scope.launch {
            // Phase 1: MikuMiku In-App Agent Tool Planning & Execution (zero latency on normal Q&A!)
            val agentResult = runCatching {
                MikuAgentEngine.planAndExecute(
                    context = context,
                    userPrompt = q,
                    deepSeekClient = deepSeekClient,
                    biliApi = biliApi,
                    followedLiveRailController = followedLiveRailController,
                    onStatusUpdate = { status -> agentStatusText = status },
                )
            }.getOrElse { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                MikuAgentExecutionResult()
            }
            streamingAgentResult = agentResult
            if (agentResult.autoPlayTracks.isNotEmpty()) {
                onPlayTrack(agentResult.autoPlayTracks.first(), agentResult.autoPlayTracks)
            }
            agentStatusText = ""

            // Phase 2: Stream DeepSeek answer (with live Chain-of-Thought) grounded in real tool outputs
            val sysPrompt = buildString {
                appendLine("你是 MikuMiku 内置的 DeepSeek 智能助手（具备应用内 Agent 能力：可帮用户全站找视频、搜歌并播放、查主播直播、调教算法工作室和页面跳转）。")
                appendLine("请用自然、清晰、有信息量且直接可执行的简体中文回答用户问题，避免冗余废话。")
                if (agentResult.groundedContextForLlm.isNotBlank()) {
                    appendLine()
                    appendLine(agentResult.groundedContextForLlm)
                }
            }
            val turns = buildList {
                historyBefore.takeLast(14).forEach { m ->
                    add(m.role to m.content)
                }
                add("user" to q)
            }
            val replyResult = runCatching {
                deepSeekClient.chatConversationStream(
                    systemPrompt = sysPrompt,
                    turns = turns,
                    maxTokens = 3200,
                    overrideModel = modeSnap.model,
                    thinkingDepth = modeSnap.depth,
                    onStreamUpdate = { rSoFar, cSoFar, tMs ->
                        streamingReasoning = rSoFar
                        streamingContent = cSoFar.replace("**", "")
                        streamingThinkingMs = tMs
                    },
                )
            }
            val reply = replyResult.getOrElse { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                com.bilipure.music.core.ai.DeepSeekChatReply(
                    content = if (agentResult.videoCards.isNotEmpty() || agentResult.trackCards.isNotEmpty() || agentResult.liveCards.isNotEmpty()) {
                        agentResult.badgeSummary.ifBlank { "已为你检索到以下真实内容，点击卡片可直接打开：" }
                    } else {
                        "回复失败：${err.message ?: "请检查网络或 DeepSeek API Key"}"
                    },
                    reasoning = streamingReasoning,
                    thinkingDurationMs = streamingThinkingMs,
                )
            }
            val cleanReply = reply.content.replace("**", "").trim()
            val cleanReasoning = reply.reasoning.trim()
            val savedThread = DeepSeekChatStore.saveTurn(
                context = context,
                threadId = threadIdSnap,
                userText = q,
                assistantText = cleanReply,
                modelLabel = "DeepSeek · ${modeSnap.label}",
                reasoning = cleanReasoning,
                thinkingDurationMs = reply.thinkingDurationMs,
                agentSummary = agentResult.badgeSummary,
                videoCards = agentResult.videoCards,
                trackCards = agentResult.trackCards,
                liveCards = agentResult.liveCards,
                actionChips = agentResult.actionChips,
            )
            activeThreadId = savedThread.id
            draftMessages = savedThread.messages
            streamingReasoning = ""
            streamingContent = ""
            streamingThinkingMs = 0L
            agentStatusText = ""
            streamingAgentResult = null
            isThinking = false
            agentResult.immediateNavTarget?.let { navTarget ->
                onAgentNavigate(navTarget)
            }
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
                    // Centered monochrome (black & white) DeepSeek Whale emblem with ambient particle motion
                    MonochromeDeepSeekParticleEmblem(
                        isDark = isDark,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(bottom = 86.dp),
                    )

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
                                        Icon(DeepSeekIcons.Whale, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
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
                                if (msg.agentSummary.isNotBlank()) {
                                    AgentToolStatusBadge(
                                        summary = msg.agentSummary,
                                        accent = accent,
                                        pillBg = pillBg,
                                        borderCol = borderCol,
                                    )
                                }
                                if (msg.reasoning.isNotBlank()) {
                                    DeepSeekThinkingChainCard(
                                        reasoningText = msg.reasoning,
                                        thinkingDurationMs = msg.thinkingDurationMs,
                                        isStreaming = false,
                                        isDark = isDark,
                                        accent = accent,
                                        ink = ink,
                                        subInk = subInk,
                                        borderCol = borderCol,
                                        initialExpanded = false,
                                    )
                                }
                                Text(
                                    text = msg.content,
                                    color = ink,
                                    fontSize = 14.5.sp,
                                    lineHeight = 22.5.sp,
                                )
                                DeepSeekAgentAttachmentsBlock(
                                    videoCards = msg.videoCards,
                                    trackCards = msg.trackCards,
                                    liveCards = msg.liveCards,
                                    actionChips = msg.actionChips,
                                    isDark = isDark,
                                    pillBg = pillBg,
                                    borderCol = borderCol,
                                    ink = ink,
                                    subInk = subInk,
                                    accent = accent,
                                    onOpenVideo = onOpenVideo,
                                    onPlayTrack = onPlayTrack,
                                    onOpenLiveRoom = onOpenLiveRoom,
                                    onActionClick = onAgentNavigate,
                                )
                            }
                        }
                    }

                    if (isThinking) {
                        item(key = "ds_thinking") {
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
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    WhiteCardRefreshLoader(badgeSize = 22.dp, iconSize = 12.dp, tint = accent)
                                    Text(
                                        text = when {
                                            agentStatusText.isNotBlank() -> agentStatusText
                                            streamingContent.isNotBlank() -> "DeepSeek（${selectedMode.label}）正在生成回答…"
                                            streamingReasoning.isNotBlank() -> "DeepSeek（${selectedMode.label}）深度思考中…"
                                            else -> "DeepSeek（${selectedMode.label}）正在思考…"
                                        },
                                        color = accent,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                val liveAgent = streamingAgentResult
                                if (liveAgent != null && liveAgent.badgeSummary.isNotBlank()) {
                                    AgentToolStatusBadge(
                                        summary = liveAgent.badgeSummary,
                                        accent = accent,
                                        pillBg = pillBg,
                                        borderCol = borderCol,
                                    )
                                }
                                if (streamingReasoning.isNotBlank()) {
                                    DeepSeekThinkingChainCard(
                                        reasoningText = streamingReasoning,
                                        thinkingDurationMs = streamingThinkingMs,
                                        isStreaming = streamingContent.isBlank(),
                                        isDark = isDark,
                                        accent = accent,
                                        ink = ink,
                                        subInk = subInk,
                                        borderCol = borderCol,
                                        initialExpanded = true,
                                    )
                                }
                                if (streamingContent.isNotBlank()) {
                                    Text(
                                        text = streamingContent,
                                        color = ink,
                                        fontSize = 14.5.sp,
                                        lineHeight = 22.5.sp,
                                    )
                                }
                                if (liveAgent != null) {
                                    DeepSeekAgentAttachmentsBlock(
                                        videoCards = liveAgent.videoCards,
                                        trackCards = liveAgent.trackCards,
                                        liveCards = liveAgent.liveCards,
                                        actionChips = liveAgent.actionChips,
                                        isDark = isDark,
                                        pillBg = pillBg,
                                        borderCol = borderCol,
                                        ink = ink,
                                        subInk = subInk,
                                        accent = accent,
                                        onOpenVideo = onOpenVideo,
                                        onPlayTrack = onPlayTrack,
                                        onOpenLiveRoom = onOpenLiveRoom,
                                        onActionClick = onAgentNavigate,
                                    )
                                }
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

                // Bottom toolbar row inside composer card: [+] [🚀 自动 ▾]    [AI 收藏] [开始说话 / 发送]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RocketLaunch,
                                contentDescription = null,
                                tint = ink,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = selectedMode.label,
                                color = ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = subInk,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                                .padding(horizontal = 9.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = "AI 收藏",
                                color = subInk,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }

                        val canSend = inputText.isNotBlank() && !isThinking
                        val isVoiceCta = inputText.isBlank() && isDeepSeekConfigured && !isThinking
                        val ctaBg = when {
                            (canSend || isVoiceCta) && isDark -> Color.White
                            (canSend || isVoiceCta) -> accent
                            isDark -> Color(0xFF25272F)
                            else -> Color(0xFFDCE8F8)
                        }
                        val ctaInk = when {
                            (canSend || isVoiceCta) && isDark -> Color.Black
                            (canSend || isVoiceCta) -> Color.White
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
                                        requestAndStartVoiceCall()
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (isVoiceCta) Icons.Rounded.GraphicEq else Icons.AutoMirrored.Rounded.Send,
                                contentDescription = if (isVoiceCta) "开始说话" else "发送",
                                tint = ctaInk,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = when {
                                    !isDeepSeekConfigured -> "配置 API"
                                    isVoiceCta -> "开始说话"
                                    else -> "发送"
                                },
                                color = ctaInk,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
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

        // Full-Screen Immersive DeepSeek Voice Call Overlay
        AnimatedVisibility(
            visible = voiceState.isActive,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            DeepSeekVoiceCallOverlay(
                state = voiceState,
                modeLabel = selectedMode.label,
                isDark = isDark,
                pageBg = pageBg,
                cardBg = cardBg,
                pillBg = pillBg,
                borderCol = borderCol,
                ink = ink,
                subInk = subInk,
                accent = accent,
                onToggleMute = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    voiceController.toggleMute()
                },
                onInterruptOrListen = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    voiceController.interruptAndListen()
                },
                onHangUp = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    voiceController.endCall()
                },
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

/**
 * Official DeepSeek-style collapsible Chain-of-Thought (思考链) card rendered directly above
 * the assistant's final answer. Expands live while streaming reasoning tokens, and collapses
 * cleanly to a one-tap summary chip once the answer is complete.
 */
@Composable
private fun DeepSeekThinkingChainCard(
    reasoningText: String,
    thinkingDurationMs: Long,
    isStreaming: Boolean,
    isDark: Boolean,
    accent: Color,
    ink: Color,
    subInk: Color,
    borderCol: Color,
    initialExpanded: Boolean,
) {
    var expanded by remember(initialExpanded) { mutableStateOf(initialExpanded) }
    val bg = if (isDark) Color(0xFF1A1C23) else Color(0xFFF1F6FD)
    val durationLabel = remember(thinkingDurationMs) {
        if (thinkingDurationMs >= 500L) {
            val sec = thinkingDurationMs / 1000.0
            String.format(java.util.Locale.US, "（用时 %.1f 秒）", sec)
        } else {
            ""
        }
    }
    val headerText = if (isStreaming) {
        "正在深度思考$durationLabel"
    } else {
        "已深度思考$durationLabel"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(0.6.dp, borderCol, RoundedCornerShape(12.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Psychology,
                    contentDescription = null,
                    tint = if (isStreaming) accent else subInk,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = headerText,
                    color = if (isStreaming) accent else ink.copy(alpha = 0.82f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (expanded) "收起思考过程" else "展开思考过程",
                tint = subInk,
                modifier = Modifier.size(17.dp),
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(16.dp)
                        .clip(CircleShape)
                        .background(if (isStreaming) accent.copy(alpha = 0.72f) else subInk.copy(alpha = 0.36f)),
                )
                Text(
                    text = reasoningText,
                    color = subInk,
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun DeepSeekVoiceCallOverlay(
    state: VoiceCallUiState,
    modeLabel: String,
    isDark: Boolean,
    pageBg: Color,
    cardBg: Color,
    pillBg: Color,
    borderCol: Color,
    ink: Color,
    subInk: Color,
    accent: Color,
    onToggleMute: () -> Unit,
    onInterruptOrListen: () -> Unit,
    onHangUp: () -> Unit,
) {
    val scrollState = rememberScrollState()
    LaunchedEffect(state.liveAssistantText.length / 40, state.liveReasoningText.length / 60, state.liveUserText) {
        runCatching { scrollState.animateScrollTo(scrollState.maxValue) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Top status header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = DeepSeekIcons.Whale,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "DeepSeek 语音通话",
                    color = ink,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(pillBg)
                    .border(0.6.dp, borderCol, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = if (state.turnCount > 0) "$modeLabel · ${state.turnCount} 轮" else modeLabel,
                    color = subInk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        // Reactive Monochrome Whale + Orbiting Particles Centerpiece (tap to interrupt/listen)
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onInterruptOrListen),
            contentAlignment = Alignment.Center,
        ) {
            MonochromeDeepSeekParticleEmblem(
                isDark = isDark,
                canvasSize = 224.dp,
                whaleSize = 84.dp,
                audioLevel = state.audioLevel,
            )
        }

        Spacer(Modifier.height(6.dp))

        // Live phase pill
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(pillBg)
                .border(0.6.dp, borderCol, CircleShape)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (state.phase == VoiceCallPhase.THINKING) {
                WhiteCardRefreshLoader(badgeSize = 16.dp, iconSize = 10.dp, tint = accent)
            }
            Text(
                text = state.statusHint.ifBlank { "正在聆听…" },
                color = if (state.phase == VoiceCallPhase.ERROR) Color(0xFFFF6B6B) else ink.copy(alpha = 0.88f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(14.dp))

        // Scrollable live subtitles + collapsible Chain-of-Thought
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.liveUserText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(pillBg)
                        .border(0.6.dp, borderCol, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = "你：${state.liveUserText}",
                        color = ink,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                }
            }

            if (state.liveReasoningText.isNotBlank()) {
                DeepSeekThinkingChainCard(
                    reasoningText = state.liveReasoningText,
                    thinkingDurationMs = state.liveThinkingMs,
                    isStreaming = state.phase == VoiceCallPhase.THINKING && state.liveAssistantText.isBlank(),
                    isDark = isDark,
                    accent = accent,
                    ink = ink,
                    subInk = subInk,
                    borderCol = borderCol,
                    initialExpanded = false,
                )
            }

            if (state.liveAssistantText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(cardBg)
                        .border(0.7.dp, borderCol, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = state.liveAssistantText,
                        color = ink,
                        fontSize = 14.5.sp,
                        lineHeight = 22.sp,
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Bottom 3 Call Controls: [Mute]  [Interrupt / Speak]  [Hang Up]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .pressableScale(0.92f)
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(if (state.isMuted) accent.copy(alpha = 0.22f) else pillBg)
                        .border(0.8.dp, if (state.isMuted) accent else borderCol, CircleShape)
                        .clickable(onClick = onToggleMute),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (state.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = if (state.isMuted) "取消静音" else "静音",
                        tint = if (state.isMuted) accent else ink,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Text(
                    text = if (state.isMuted) "已静音" else "静音",
                    color = subInk,
                    fontSize = 12.sp,
                )
            }

            val isBusy = state.phase == VoiceCallPhase.THINKING || state.phase == VoiceCallPhase.SPEAKING
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .pressableScale(0.92f)
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(if (isDark) Color.White else accent)
                        .clickable(onClick = onInterruptOrListen),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isBusy) Icons.Rounded.Stop else Icons.Rounded.GraphicEq,
                        contentDescription = if (isBusy) "打断说话" else "重新聆听",
                        tint = if (isDark) Color.Black else Color.White,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Text(
                    text = if (isBusy) "打断说话" else "重新聆听",
                    color = ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .pressableScale(0.92f)
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE53935))
                        .clickable(onClick = onHangUp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallEnd,
                        contentDescription = "挂断",
                        tint = Color.White,
                        modifier = Modifier.size(25.dp),
                    )
                }
                Text(
                    text = "挂断",
                    color = subInk,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun AgentToolStatusBadge(
    summary: String,
    accent: Color,
    pillBg: Color,
    borderCol: Color,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.12f))
            .border(0.6.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = summary,
            color = accent,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DeepSeekAgentAttachmentsBlock(
    videoCards: List<AgentVideoCard>,
    trackCards: List<AgentTrackCard>,
    liveCards: List<AgentLiveCard>,
    actionChips: List<AgentActionChip>,
    isDark: Boolean,
    pillBg: Color,
    borderCol: Color,
    ink: Color,
    subInk: Color,
    accent: Color,
    onOpenVideo: (BiliVideoItem) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenLiveRoom: (LiveRoom) -> Unit,
    onActionClick: (String) -> Unit,
) {
    val itemBg = if (isDark) Color(0xFF1C1E26) else Color(0xFFF6FAFF)

    if (videoCards.isNotEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            videoCards.forEach { v ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressableScale(0.98f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(itemBg)
                        .border(0.6.dp, borderCol, RoundedCornerShape(12.dp))
                        .clickable { onOpenVideo(v.toBiliVideoItem()) }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(104.dp)
                            .height(62.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(pillBg),
                    ) {
                        if (v.coverUrl.isNotBlank()) {
                            AsyncImage(
                                model = v.coverUrl,
                                contentDescription = v.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        if (v.durationSec > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xAA000000))
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = "${v.durationSec / 60}:${"%02d".format(v.durationSec % 60)}",
                                    color = Color.White,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = v.title,
                            color = ink,
                            fontSize = 13.5.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = buildString {
                            append(v.authorName.ifBlank { "B站UP主" })
                            if (v.viewCount > 0L) {
                                append(" · ")
                                append(Formatters.formatPlayCount(v.viewCount))
                                append("观看")
                            }
                        }
                        Text(
                            text = meta,
                            color = subInk,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    if (trackCards.isNotEmpty()) {
        val trackModels = remember(trackCards) { trackCards.map { it.toTrack() } }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            trackCards.forEachIndexed { idx, t ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressableScale(0.98f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(itemBg)
                        .border(0.6.dp, borderCol, RoundedCornerShape(12.dp))
                        .clickable { onPlayTrack(trackModels[idx], trackModels) }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(pillBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (t.coverUrl.isNotBlank()) {
                            AsyncImage(
                                model = t.coverUrl,
                                contentDescription = t.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = t.cleanTitle.ifBlank { t.title },
                            color = ink,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = t.artist.ifBlank { "B站音源" },
                            color = subInk,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "播放",
                            tint = accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }

    if (liveCards.isNotEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            liveCards.forEach { l ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressableScale(0.98f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(itemBg)
                        .border(0.6.dp, borderCol, RoundedCornerShape(12.dp))
                        .clickable { onOpenLiveRoom(l.toLiveRoom()) }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(96.dp)
                            .height(58.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(pillBg),
                    ) {
                        if (l.coverUrl.isNotBlank()) {
                            AsyncImage(
                                model = l.coverUrl,
                                contentDescription = l.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(accent)
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = "LIVE · ${l.platformName}",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = l.title,
                            color = ink,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = listOf(l.anchorName, l.areaName).filter { it.isNotBlank() }.joinToString(" · "),
                            color = subInk,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    if (actionChips.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            actionChips.forEach { chip ->
                Box(
                    modifier = Modifier
                        .pressableScale(0.96f)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f))
                        .border(0.6.dp, accent.copy(alpha = 0.35f), CircleShape)
                        .clickable { onActionClick(chip.actionId) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = chip.label,
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
