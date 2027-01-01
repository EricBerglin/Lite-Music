package com.bilipure.music.ui.components

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.bilipure.music.core.ai.BiliAiMusicService
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.BiliComment
import com.bilipure.music.domain.model.BiliEmote
import com.bilipure.music.domain.model.BiliVideoAiContext
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.CommentSortMode
import com.bilipure.music.domain.model.Track
import com.bilipure.music.domain.model.UploadedBiliImage
import com.bilipure.music.domain.model.VideoAiChatMessage
import com.bilipure.music.ui.theme.AppThemeId
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.paletteFor
import com.bilipure.music.ui.theme.pressableScale
import com.bilipure.music.ui.theme.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

private val timestampJumpRegex = Regex("""(?<!\d)(\d{1,2})[:：](\d{2})(?!\d)""")

internal const val SUB_REPLY_STEP = 5

internal data class SubReplyExpansionState(
    val fetched: List<BiliComment> = emptyList(),
    val visibleCount: Int = 0,
    val nextPage: Int = 1,
    val hasMoreFromServer: Boolean = true,
)

internal data class CommentReplyTarget(
    val rootComment: BiliComment,
    val parentComment: BiliComment,
) {
    val isSubReply: Boolean
        get() = parentComment.rpid != rootComment.rpid
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoCommentsSheet(
    track: Track,
    cleanTitleEnabled: Boolean,
    api: BiliApiService,
    isCurrentPlayingTrack: Boolean,
    onSeekToMs: ((Long) -> Unit)?,
    onDismiss: () -> Unit,
    aiMusicService: BiliAiMusicService? = null,
    videoTitle: String = "",
    videoDesc: String = "",
    videoAuthor: String = "",
    videoTname: String = "",
    videoDurationSec: Int = 0,
    isDeepSeekConfigured: Boolean = false,
    onOpenDeepSeekConfig: (() -> Unit)? = null,
    embeddedInSidePanel: Boolean = false,
    initialTab: Int = 0,
) {
    val outerPalette = LocalBiliPurePalette.current
    val isSunnyVideo = com.bilipure.music.ui.theme.LocalVideoSunnyMode.current
    val palette = when {
        embeddedInSidePanel -> remember(isSunnyVideo) {
            com.bilipure.music.ui.theme.videoFloorPalette(isSunny = isSunnyVideo)
        }
        outerPalette.isDark -> remember {
            com.bilipure.music.ui.theme.videoFloorPalette(isSunny = false)
        }
        else -> outerPalette
    }
    val sheetAccent = palette.brandAccent
    val sheetAccentFill = palette.accentFill
    val effectiveDeepSeekConfigured = isDeepSeekConfigured || (aiMusicService?.isAiConfigured() == true)
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var selectedSheetTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) } // 0 = 评论, 1 = AI 分析/总结
    var aiModeKind by remember { mutableStateOf(com.bilipure.music.core.ai.AiCollectionKind.ANALYSIS) }
    var aiSummaryParagraph by remember { mutableStateOf("") }
    var aiHighlightQuote by remember { mutableStateOf("") }
    var aiCommentPulse by remember { mutableStateOf("") }
    var aiLongSummaryText by remember { mutableStateOf("") }
    var isAiAnalyzing by remember { mutableStateOf(false) }
    var isAiSummarizing by remember { mutableStateOf(false) }
    var aiAnalysisDoneForBvid by remember { mutableStateOf("") }
    var aiSummaryDoneForBvid by remember { mutableStateOf("") }
    var savedAnalysisRecordId by remember(track.bvid) { mutableStateOf<String?>(null) }
    var savedSummaryRecordId by remember(track.bvid) { mutableStateOf<String?>(null) }
    var aiFollowUpInput by remember { mutableStateOf("") }
    var isAiFollowUpLoading by remember { mutableStateOf(false) }
    val aiFollowUpMessages = remember { mutableStateListOf<Pair<String, String>>() }

    var sortMode by remember { mutableStateOf(CommentSortMode.HOT) }
    var comments by remember { mutableStateOf<List<BiliComment>>(emptyList()) }
    var totalCount by remember { mutableStateOf(0L) }
    var resolvedAid by remember { mutableStateOf(track.aid) }
    var currentPage by remember { mutableIntStateOf(1) }
    var hasMore by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var previewGallery by remember { mutableStateOf<ImageGalleryState?>(null) }

    // Real Bilibili comment / reply composer state
    var showComposer by remember { mutableStateOf(false) }
    var replyTarget by remember { mutableStateOf<CommentReplyTarget?>(null) }
    var commentDraft by remember { mutableStateOf("") }
    var isPosting by remember { mutableStateOf(false) }
    var biliEmotes by remember { mutableStateOf<List<BiliEmote>>(emptyList()) }
    val emoteMap = remember(biliEmotes) { biliEmotes.associate { it.text to it.url } }

    LaunchedEffect(Unit) {
        biliEmotes = api.getDefaultBiliEmotes()
    }

    // Progressive 5-by-5 sub-reply expansion state per root rpid
    val expandedSubs = remember { mutableStateMapOf<Long, SubReplyExpansionState>() }
    val loadingSubRpids = remember { mutableStateMapOf<Long, Boolean>() }
    // Optimistic like state overrides keyed by rpid -> (isLiked, likeCount)
    val likedOverrides = remember { mutableStateMapOf<Long, Pair<Boolean, Long>>() }
    val likingRpids = remember { mutableStateMapOf<Long, Boolean>() }

    fun loadFirstPage(mode: CommentSortMode) {
        scope.launch {
            isLoading = true
            errorMsg = null
            currentPage = 1
            expandedSubs.clear()
            runCatching {
                api.getVideoComments(bvid = track.bvid, aid = resolvedAid, sortMode = mode, page = 1)
            }.onSuccess { res ->
                resolvedAid = res.aid
                totalCount = res.totalCount
                comments = res.comments
                hasMore = res.hasMore
            }.onFailure { err ->
                errorMsg = err.message ?: "加载评论失败，请稍后重试"
            }
            isLoading = false
        }
    }

    fun toggleLikeForComment(target: BiliComment) {
        if (likingRpids[target.rpid] == true) return
        val currentState = likedOverrides[target.rpid] ?: (target.isLiked to target.likeCount)
        val nextLiked = !currentState.first
        val nextCount = (currentState.second + if (nextLiked) 1L else -1L).coerceAtLeast(0L)
        likedOverrides[target.rpid] = nextLiked to nextCount
        likingRpids[target.rpid] = true
        scope.launch {
            val oid = target.aid.takeIf { it > 0L } ?: resolvedAid
            api.toggleCommentLike(oid = oid, rpid = target.rpid, like = nextLiked, replyType = 1)
                .onFailure { err ->
                    likedOverrides[target.rpid] = currentState
                    Toast.makeText(context, err.message ?: "点赞失败", Toast.LENGTH_SHORT).show()
                }
            likingRpids[target.rpid] = false
        }
    }

    fun submitComment(uploadedImages: List<UploadedBiliImage>) {
        val cleanText = commentDraft.trim()
        if ((cleanText.isBlank() && uploadedImages.isEmpty()) || isPosting || resolvedAid <= 0L) return
        isPosting = true
        val targetReply = replyTarget
        val finalMessage = if (
            targetReply != null &&
            targetReply.isSubReply &&
            cleanText.isNotBlank() &&
            !cleanText.startsWith("回复 @")
        ) {
            "回复 @${targetReply.parentComment.userName} :$cleanText"
        } else {
            cleanText
        }
        scope.launch {
            api.postComment(
                oid = resolvedAid,
                message = finalMessage,
                replyType = 1,
                rootRpid = targetReply?.rootComment?.rpid ?: 0L,
                parentRpid = targetReply?.parentComment?.rpid ?: 0L,
                pictures = uploadedImages,
            ).onSuccess { posted ->
                commentDraft = ""
                showComposer = false
                replyTarget = null
                totalCount += 1L
                if (targetReply == null) {
                    if (posted != null) {
                        comments = listOf(posted) + comments.filterNot { it.rpid == posted.rpid }
                    } else {
                        sortMode = CommentSortMode.LATEST
                        loadFirstPage(CommentSortMode.LATEST)
                    }
                } else if (posted != null) {
                    val root = targetReply.rootComment
                    val existing = expandedSubs[root.rpid]
                    val merged = listOf(posted) + (existing?.fetched ?: root.subReplies)
                    expandedSubs[root.rpid] = SubReplyExpansionState(
                        fetched = merged.distinctBy { it.rpid },
                        visibleCount = (existing?.visibleCount ?: root.subReplies.size) + 1,
                        nextPage = existing?.nextPage ?: 1,
                        hasMoreFromServer = existing?.hasMoreFromServer ?: (root.replyCount > root.subReplies.size),
                    )
                    comments = comments.map {
                        if (it.rpid == root.rpid) it.copy(replyCount = it.replyCount + 1) else it
                    }
                }
                Toast.makeText(context, "评论已发布并同步至 B 站", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "发表评论失败", Toast.LENGTH_SHORT).show()
            }
            isPosting = false
        }
    }

    LaunchedEffect(track.bvid, sortMode) {
        loadFirstPage(sortMode)
    }

    val topQuotedComments = remember(comments) {
        comments
            .filter { it.message.trim().isNotBlank() }
            .sortedByDescending { it.likeCount }
            .take(2)
    }

    fun runAiVideoAnalysis(force: Boolean = false) {
        if (aiMusicService == null) return
        if (!force && aiAnalysisDoneForBvid == track.bvid && aiSummaryParagraph.isNotBlank()) return
        val resolvedTitle = videoTitle.ifBlank { track.title }
        val resolvedAuthor = videoAuthor.ifBlank { track.artist }
        val resolvedDuration = if (videoDurationSec > 0) videoDurationSec else track.durationSec

        if (!effectiveDeepSeekConfigured) {
            aiSummaryParagraph = buildString {
                append("《$resolvedTitle》")
                if (resolvedAuthor.isNotBlank()) append("由 UP 主「$resolvedAuthor」发布")
                if (videoTname.isNotBlank()) append("，归属「$videoTname」分区")
                append("。")
                if (videoDesc.isNotBlank()) {
                    append(videoDesc.trim().replace("\n", " ").take(110))
                }
            }
            aiHighlightQuote = if (videoDesc.isNotBlank()) {
                "简介亮点：${videoDesc.trim().replace("\n", " ").take(100)}"
            } else {
                "看点提示：配置 DeepSeek API 后可自动结合视频字幕、章节与热门评论生成深度 AI 解析。"
            }
            aiCommentPulse = if (topQuotedComments.isNotEmpty()) {
                "评论区已有 ${if (totalCount > 0) totalCount else comments.size} 条互动，以下为当前点赞最高的两条代表性热评："
            } else {
                "评论区讨论正在酝酿中，欢迎发表你的看法。"
            }
            aiAnalysisDoneForBvid = track.bvid
            return
        }

        isAiAnalyzing = true
        val snapComments = comments.sortedByDescending { it.likeCount }.take(5)
        scope.launch {
            val ctx = runCatching {
                api.getVideoAiContext(
                    video = BiliVideoItem(
                        bvid = track.bvid,
                        aid = resolvedAid,
                        cid = track.cid,
                        title = resolvedTitle,
                        authorName = resolvedAuthor,
                        durationSec = resolvedDuration,
                        desc = videoDesc,
                        tname = videoTname,
                    ),
                )
            }.getOrElse {
                BiliVideoAiContext(
                    bvid = track.bvid,
                    title = resolvedTitle,
                    authorName = resolvedAuthor,
                    durationSec = resolvedDuration,
                    desc = videoDesc,
                    tname = videoTname,
                )
            }
            val commentsBrief = snapComments.mapIndexed { idx, c ->
                "${idx + 1}. ${c.userName}（${c.likeCount}赞）：${c.message.replace("\n", " ").take(90)}"
            }.joinToString("\n")
            val prompt = buildString {
                appendLine("请像抖音「AI 解析」那样，用自然简洁的中文分三段输出（严格保留方括号标签，不要使用 Markdown 标题符号）：")
                appendLine("[核心解析] 用 2 句精炼概括视频核心内容与看点。")
                appendLine("[背景延伸] 用 1~2 句补充关键背景、出处或核心细节。")
                appendLine("[评论风向] 用 1~2 句概括评论区观众的主要观点与情绪共鸣。")
                if (commentsBrief.isNotBlank()) {
                    appendLine("参考高赞评论：")
                    appendLine(commentsBrief)
                }
            }
            val raw = runCatching {
                aiMusicService.askAboutVideo(
                    ctx = ctx,
                    history = emptyList(),
                    question = prompt,
                    isSummaryRequest = true,
                )
            }.getOrNull()

            if (!raw.isNullOrBlank()) {
                val clean = raw.replace("**", "").trim()
                val p1 = Regex("""\[核心解析\]([\s\S]*?)(?=\[背景延伸\]|\[评论风向\]|$)""").find(clean)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                val p2 = Regex("""\[背景延伸\]([\s\S]*?)(?=\[评论风向\]|$)""").find(clean)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                val p3 = Regex("""\[评论风向\]([\s\S]*?)$""").find(clean)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                if (p1.isNotBlank() || p2.isNotBlank() || p3.isNotBlank()) {
                    aiSummaryParagraph = p1.ifBlank { clean.take(140) }
                    aiHighlightQuote = p2
                    aiCommentPulse = p3
                } else {
                    val paras = clean.split(Regex("\n+")).map { it.trim() }.filter { it.isNotBlank() }
                    aiSummaryParagraph = paras.getOrNull(0).orEmpty()
                    aiHighlightQuote = paras.getOrNull(1).orEmpty()
                    aiCommentPulse = paras.drop(2).joinToString(" ")
                }
                aiAnalysisDoneForBvid = track.bvid
                val combinedAnalysis = listOf(aiSummaryParagraph, aiHighlightQuote, aiCommentPulse)
                    .filter { it.isNotBlank() }
                    .joinToString("\n\n")
                if (combinedAnalysis.isNotBlank()) {
                    val saved = com.bilipure.music.core.ai.AiCollectionStore.saveOrUpdate(
                        context = context,
                        kind = com.bilipure.music.core.ai.AiCollectionKind.ANALYSIS,
                        sourceId = track.bvid,
                        title = resolvedTitle,
                        authorName = resolvedAuthor,
                        content = combinedAnalysis,
                        contextBrief = buildString {
                            if (videoTname.isNotBlank()) append("分区：$videoTname；")
                            if (videoDesc.isNotBlank()) append("简介：${videoDesc.take(360)}；")
                            if (commentsBrief.isNotBlank()) append("热评：$commentsBrief")
                        },
                        modelLabel = "DeepSeek · 简短分析",
                        sourceType = "video",
                    )
                    savedAnalysisRecordId = saved.id
                }
            } else {
                aiSummaryParagraph = "《$resolvedTitle》——暂时无法连接到 AI 服务，已为你精选评论区高赞观点："
                aiHighlightQuote = ""
                aiCommentPulse = ""
            }
            isAiAnalyzing = false
        }
    }

    fun runAiVideoLongSummary(force: Boolean = false) {
        if (aiMusicService == null) return
        if (!force && aiSummaryDoneForBvid == track.bvid && aiLongSummaryText.isNotBlank()) return
        val resolvedTitle = videoTitle.ifBlank { track.title }
        val resolvedAuthor = videoAuthor.ifBlank { track.artist }
        val resolvedDuration = if (videoDurationSec > 0) videoDurationSec else track.durationSec

        if (!effectiveDeepSeekConfigured) {
            aiLongSummaryText = "配置 DeepSeek API Key 后，可结合视频字幕、章节、简介与高赞评论生成结构化长篇 AI 总结，并自动存入「设置 → AI 收藏」供随时追问。"
            aiSummaryDoneForBvid = track.bvid
            return
        }

        isAiSummarizing = true
        val snapComments = comments.sortedByDescending { it.likeCount }.take(8)
        scope.launch {
            val ctx = runCatching {
                api.getVideoAiContext(
                    video = BiliVideoItem(
                        bvid = track.bvid,
                        aid = resolvedAid,
                        cid = track.cid,
                        title = resolvedTitle,
                        authorName = resolvedAuthor,
                        durationSec = resolvedDuration,
                        desc = videoDesc,
                        tname = videoTname,
                    ),
                )
            }.getOrElse {
                BiliVideoAiContext(
                    bvid = track.bvid,
                    title = resolvedTitle,
                    authorName = resolvedAuthor,
                    durationSec = resolvedDuration,
                    desc = videoDesc,
                    tname = videoTname,
                )
            }
            val commentsBrief = snapComments.mapIndexed { idx, c ->
                "${idx + 1}. ${c.userName}（${c.likeCount}赞）：${c.message.replace("\n", " ").take(110)}"
            }.joinToString("\n")
            val prompt = buildString {
                appendLine("请为该视频撰写一份【全面详尽的结构化 AI 总结】（约 600~1000 字，逻辑清晰、信息量充足，不要使用 Markdown # 标题符号）：")
                appendLine("一、核心主旨与背景：概括视频要解决的核心问题、背景脉络与创作者立场。")
                appendLine("二、详细内容拆解：按逻辑分 3~5 条逐一展开视频中的关键观点、方法步骤、案例或干货细节。")
                appendLine("三、观众讨论与补充视角：结合高赞评论提炼有价值的补充、争议或共鸣点。")
                appendLine("四、结论与延伸建议：总结最值得记住的收获或行动建议。")
                if (commentsBrief.isNotBlank()) {
                    appendLine("参考高赞评论：")
                    appendLine(commentsBrief)
                }
            }
            val raw = runCatching {
                aiMusicService.askAboutVideo(
                    ctx = ctx,
                    history = emptyList(),
                    question = prompt,
                    isSummaryRequest = true,
                )
            }.getOrNull()

            if (!raw.isNullOrBlank()) {
                val clean = raw.replace("**", "").trim()
                aiLongSummaryText = clean
                aiSummaryDoneForBvid = track.bvid
                val saved = com.bilipure.music.core.ai.AiCollectionStore.saveOrUpdate(
                    context = context,
                    kind = com.bilipure.music.core.ai.AiCollectionKind.SUMMARY,
                    sourceId = track.bvid,
                    title = resolvedTitle,
                    authorName = resolvedAuthor,
                    content = clean,
                    contextBrief = buildString {
                        if (videoTname.isNotBlank()) append("分区：$videoTname；")
                        if (videoDesc.isNotBlank()) append("简介：${videoDesc.take(400)}；")
                        if (ctx.subtitles.isNotEmpty()) append("字幕：${ctx.subtitles.take(12).joinToString(" ") { it.content }.take(600)}")
                    },
                    modelLabel = "DeepSeek · 深度总结",
                    sourceType = "video",
                )
                savedSummaryRecordId = saved.id
            } else {
                aiLongSummaryText = "暂时无法连接到 DeepSeek 生成长篇总结，请检查网络或 API Key 后点击「重新生成」。"
            }
            isAiSummarizing = false
        }
    }

    fun sendAiFollowUp() {
        val q = aiFollowUpInput.trim()
        if (q.isBlank() || isAiFollowUpLoading || aiMusicService == null) return
        if (!effectiveDeepSeekConfigured) {
            onOpenDeepSeekConfig?.invoke()
            Toast.makeText(context, "请先配置 DeepSeek API Key", Toast.LENGTH_SHORT).show()
            return
        }
        aiFollowUpInput = ""
        isAiFollowUpLoading = true
        val resolvedTitle = videoTitle.ifBlank { track.title }
        val resolvedAuthor = videoAuthor.ifBlank { track.artist }
        val resolvedDuration = if (videoDurationSec > 0) videoDurationSec else track.durationSec
        val activeBaseContent = if (aiModeKind == com.bilipure.music.core.ai.AiCollectionKind.SUMMARY) {
            aiLongSummaryText
        } else {
            listOf(aiSummaryParagraph, aiHighlightQuote, aiCommentPulse).filter { it.isNotBlank() }.joinToString("\n")
        }
        val activeRecordId = if (aiModeKind == com.bilipure.music.core.ai.AiCollectionKind.SUMMARY) {
            savedSummaryRecordId ?: savedAnalysisRecordId
        } else {
            savedAnalysisRecordId ?: savedSummaryRecordId
        }
        val priorHistory = buildList {
            var seq = 1L
            if (activeBaseContent.isNotBlank()) {
                add(VideoAiChatMessage(id = seq++, isUser = false, text = activeBaseContent))
            }
            aiFollowUpMessages.forEach { (prevQ, prevA) ->
                add(VideoAiChatMessage(id = seq++, isUser = true, text = prevQ))
                add(VideoAiChatMessage(id = seq++, isUser = false, text = prevA))
            }
        }
        scope.launch {
            val ctx = BiliVideoAiContext(
                bvid = track.bvid,
                title = resolvedTitle,
                authorName = resolvedAuthor,
                durationSec = resolvedDuration,
                desc = videoDesc,
                tname = videoTname,
            )
            val reply = runCatching {
                aiMusicService.askAboutVideo(
                    ctx = ctx,
                    history = priorHistory,
                    question = q,
                    isSummaryRequest = false,
                )
            }.getOrElse { err -> err.message ?: "AI 暂时无法回答，请稍后再试" }
            val cleanReply = reply.replace("**", "").trim()
            aiFollowUpMessages.add(q to cleanReply)
            if (activeRecordId != null) {
                com.bilipure.music.core.ai.AiCollectionStore.appendFollowUpTurn(
                    context = context,
                    recordId = activeRecordId,
                    userQuestion = q,
                    assistantReply = cleanReply,
                )
            }
            isAiFollowUpLoading = false
        }
    }

    LaunchedEffect(selectedSheetTab, aiModeKind, track.bvid, comments.size) {
        if (selectedSheetTab == 1 && aiMusicService != null) {
            if (aiModeKind == com.bilipure.music.core.ai.AiCollectionKind.ANALYSIS &&
                aiAnalysisDoneForBvid != track.bvid && !isAiAnalyzing
            ) {
                runAiVideoAnalysis(force = false)
            } else if (aiModeKind == com.bilipure.music.core.ai.AiCollectionKind.SUMMARY &&
                aiSummaryDoneForBvid != track.bvid && !isAiSummarizing
            ) {
                runAiVideoLongSummary(force = false)
            }
        }
    }

    val sheetBg = if (palette.isDark) palette.bgSurface else Color(0xFFF6FAFF)

    @Composable
    fun CommentsPanelBody(modifier: Modifier = Modifier) {
        CompositionLocalProvider(LocalBiliPurePalette provides palette) {
        Column(
            modifier = modifier
                .background(sheetBg)
                .pointerInput(aiMusicService != null, selectedSheetTab) {
                    if (aiMusicService == null) return@pointerInput
                    var accumX = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { accumX = 0f },
                        onHorizontalDrag = { _, dragAmount ->
                            accumX += dragAmount
                        },
                        onDragEnd = {
                            if (selectedSheetTab == 0 && kotlin.math.abs(accumX) >= 85f) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedSheetTab = 1
                            } else if (selectedSheetTab == 1 && kotlin.math.abs(accumX) >= 85f) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedSheetTab = 0
                            }
                            accumX = 0f
                        },
                        onDragCancel = { accumX = 0f },
                    )
                },
        ) {
            // Douyin-style Header: [评论 <count>]  [AI 解析]   |   Right: Sort toggle / Refresh + Close (in side panel)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = if (embeddedInSidePanel) 8.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    val commentsSelected = selectedSheetTab == 0
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null,
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedSheetTab = 0
                            }
                            .padding(vertical = 4.dp),
                    ) {
                        val countSuffix = if (totalCount > 0L) " ${Formatters.formatPlayCount(totalCount)}" else ""
                        Text(
                            text = "评论$countSuffix",
                            fontSize = 15.sp,
                            fontWeight = if (commentsSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (commentsSelected) palette.textPrimary else palette.textMuted,
                        )
                        Spacer(Modifier.height(5.dp))
                        Box(
                            modifier = Modifier
                                .width(if (commentsSelected) 40.dp else 0.dp)
                                .height(2.6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (commentsSelected) sheetAccentFill else Color.Transparent),
                        )
                    }

                    if (aiMusicService != null) {
                        val aiSelected = selectedSheetTab == 1
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clickable(
                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedSheetTab = 1
                                }
                                .padding(vertical = 4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (aiSelected) sheetAccent else sheetAccentFill.copy(alpha = 0.8f),
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "AI 分析·总结",
                                    fontSize = 15.sp,
                                    fontWeight = if (aiSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (aiSelected) palette.textPrimary else palette.textMuted,
                                )
                            }
                            Spacer(Modifier.height(5.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (aiSelected) 46.dp else 0.dp)
                                    .height(2.6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (aiSelected) sheetAccentFill else Color.Transparent),
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (selectedSheetTab == 0) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.bgElevated)
                                .border(0.6.dp, palette.divider, RoundedCornerShape(50))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    sortMode = if (sortMode == CommentSortMode.HOT) CommentSortMode.LATEST else CommentSortMode.HOT
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (sortMode == CommentSortMode.HOT) "按热度" else "按时间",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textSecondary,
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.bgElevated)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (aiModeKind == com.bilipure.music.core.ai.AiCollectionKind.SUMMARY) {
                                        runAiVideoLongSummary(force = true)
                                    } else {
                                        runAiVideoAnalysis(force = true)
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "重新生成",
                                tint = sheetAccent,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (aiModeKind == com.bilipure.music.core.ai.AiCollectionKind.SUMMARY) "重新总结" else "重新分析",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textSecondary,
                            )
                        }
                    }

                    if (embeddedInSidePanel) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (palette.isDark) Color(0x26FFFFFF) else palette.bgElevated)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onDismiss()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "关闭",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                color = if (palette.isDark) palette.divider else Color(0xFFF1F3F6),
                thickness = 0.8.dp,
            )

            val commentsReducedMotion = com.bilipure.music.ui.theme.LocalReducedMotion.current
            AnimatedContent(
                targetState = if (selectedSheetTab == 1 && aiMusicService != null) 1 else 0,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                transitionSpec = {
                    if (commentsReducedMotion) {
                        fadeIn(tween(com.bilipure.music.ui.theme.BiliPureMotion.REDUCED_FADE_MS)) togetherWith
                            fadeOut(tween(com.bilipure.music.ui.theme.BiliPureMotion.REDUCED_FADE_MS))
                    } else {
                        val toAi = targetState > initialState
                        (slideInHorizontally(
                            animationSpec = tween(durationMillis = 260, easing = com.bilipure.music.ui.theme.BiliPureMotion.PageEasing),
                            initialOffsetX = { fullW -> if (toAi) (fullW * 0.40f).toInt() else -(fullW * 0.40f).toInt() },
                        ) + fadeIn(animationSpec = tween(durationMillis = 220, easing = com.bilipure.music.ui.theme.BiliPureMotion.PageEasing))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(durationMillis = 220, easing = com.bilipure.music.ui.theme.BiliPureMotion.PageEasing),
                                targetOffsetX = { fullW -> if (toAi) -(fullW * 0.30f).toInt() else (fullW * 0.30f).toInt() },
                            ) + fadeOut(animationSpec = tween(durationMillis = 160)))
                    }
                },
                label = "commentsAiTabTransition",
            ) { tabState ->
            if (tabState == 1 && aiMusicService != null) {
                Column(modifier = Modifier.fillMaxSize()) {
                // Douyin-style AI Analysis Pane + Top-2 Quoted High-Like Comments
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Segmented Switcher: 「AI 分析（简短）」 vs 「AI 总结（长篇）」 (separated & auto-saved to Settings -> AI 收藏)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.bgElevated)
                            .border(0.6.dp, palette.divider, RoundedCornerShape(12.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(
                            com.bilipure.music.core.ai.AiCollectionKind.ANALYSIS to "AI 分析（简短）",
                            com.bilipure.music.core.ai.AiCollectionKind.SUMMARY to "AI 总结（长篇）",
                        ).forEach { (kind, label) ->
                            val isSel = aiModeKind == kind
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (isSel) sheetAccent.copy(alpha = if (palette.isDark) 0.24f else 0.14f) else Color.Transparent)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        aiModeKind = kind
                                    }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) sheetAccent else palette.textSecondary,
                                )
                            }
                        }
                    }

                    val activeSaved = if (aiModeKind == com.bilipure.music.core.ai.AiCollectionKind.SUMMARY) {
                        savedSummaryRecordId != null
                    } else {
                        savedAnalysisRecordId != null
                    }
                    if (activeSaved) {
                        Text(
                            text = "✓ 已自动存入「设置 → AI 收藏 · ${aiModeKind.labelZh}」，可随时继续与 DeepSeek 对话",
                            fontSize = 11.5.sp,
                            color = sheetAccent.copy(alpha = 0.90f),
                        )
                    }

                    if (aiModeKind == com.bilipure.music.core.ai.AiCollectionKind.SUMMARY) {
                        if (isAiSummarizing) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    WhiteCardRefreshLoader(badgeSize = 38.dp, iconSize = 20.dp, tint = sheetAccent)
                                    Text(
                                        text = "DeepSeek 正在撰写结构化长篇 AI 总结…",
                                        fontSize = 12.5.sp,
                                        color = palette.textSecondary,
                                    )
                                }
                            }
                        } else if (aiLongSummaryText.isNotBlank()) {
                            Text(
                                text = aiLongSummaryText,
                                fontSize = 14.5.sp,
                                lineHeight = 23.5.sp,
                                color = palette.textPrimary,
                            )
                        }
                    } else if (isAiAnalyzing) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                WhiteCardRefreshLoader(badgeSize = 38.dp, iconSize = 20.dp, tint = sheetAccent)
                                Text(
                                    text = "AI 正在解析视频内容与高赞评论…",
                                    fontSize = 12.5.sp,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                    } else {
                        if (aiSummaryParagraph.isNotBlank()) {
                            Text(
                                text = aiSummaryParagraph,
                                fontSize = 14.5.sp,
                                lineHeight = 23.sp,
                                color = palette.textPrimary,
                            )
                        }

                        if (aiHighlightQuote.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(2.5.dp)
                                        .height(54.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(sheetAccent),
                                )
                                Text(
                                    text = aiHighlightQuote,
                                    fontSize = 13.8.sp,
                                    lineHeight = 22.sp,
                                    color = palette.textSecondary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        if (aiCommentPulse.isNotBlank()) {
                            Text(
                                text = aiCommentPulse,
                                fontSize = 14.sp,
                                lineHeight = 22.sp,
                                color = palette.textPrimary.copy(alpha = 0.92f),
                            )
                        }

                        // Top-2 High-Like Quoted Comments (Douyin vertical-line avatar + quote style!)
                        if (topQuotedComments.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .height((topQuotedComments.size * 34).dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(palette.divider.copy(alpha = 0.9f)),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    topQuotedComments.forEach { hot ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    selectedSheetTab = 0
                                                }
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            AsyncImage(
                                                model = hot.userAvatar,
                                                contentDescription = hot.userName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(palette.bgElevated),
                                            )
                                            Text(
                                                text = "${hot.message.replace("\n", " ").trim()} ”",
                                                fontSize = 13.sp,
                                                lineHeight = 19.sp,
                                                color = palette.textSecondary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (hot.likeCount > 0L) {
                                                Text(
                                                    text = "赞 ${Formatters.formatPlayCount(hot.likeCount)}",
                                                    fontSize = 10.5.sp,
                                                    color = sheetAccent,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (!effectiveDeepSeekConfigured && onOpenDeepSeekConfig != null) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(sheetAccentFill)
                                    .clickable { onOpenDeepSeekConfig() }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = "配置 DeepSeek 开启完整 AI 解析",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                            }
                        }

                        // Follow-up AI Q&A messages
                        aiFollowUpMessages.forEach { (q, a) ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.bgElevated)
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "问：$q",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.accentSecondary,
                                )
                                Text(
                                    text = a,
                                    fontSize = 13.5.sp,
                                    lineHeight = 21.sp,
                                    color = palette.textPrimary,
                                )
                            }
                        }
                        if (isAiFollowUpLoading) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                WhiteCardRefreshLoader(badgeSize = 24.dp, iconSize = 13.dp, tint = sheetAccent)
                                Text("AI 思考中…", fontSize = 12.sp, color = palette.textMuted)
                            }
                        }
                    }
                }

                // Bottom Douyin-style Floating "问 AI" Capsule Bar
                HorizontalDivider(color = if (palette.isDark) palette.divider else Color(0xFFF0F2F5), thickness = 0.7.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(sheetBg)
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(50))
                            .background(palette.bgElevated)
                            .border(0.8.dp, sheetAccent.copy(alpha = 0.28f), RoundedCornerShape(50))
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = sheetAccent,
                            modifier = Modifier.size(17.dp),
                        )
                        BasicTextField(
                            value = aiFollowUpInput,
                            onValueChange = { aiFollowUpInput = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                            ),
                            cursorBrush = SolidColor(sheetAccent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { sendAiFollowUp() }),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (aiFollowUpInput.isEmpty()) {
                                        Text(
                                            text = "问 AI 关于这个视频的问题…",
                                            fontSize = 13.sp,
                                            color = palette.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    inner()
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (aiFollowUpInput.isNotBlank()) sheetAccentFill else palette.bgElevated)
                            .clickable(enabled = aiFollowUpInput.isNotBlank() && !isAiFollowUpLoading) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                sendAiFollowUp()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "发送",
                            tint = if (aiFollowUpInput.isNotBlank()) Color.White else palette.textMuted,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
            when {
                isLoading -> {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            WhiteCardRefreshLoader(badgeSize = 38.dp, iconSize = 20.dp, tint = palette.accent)
                            Spacer(Modifier.height(10.dp))
                            Text(tr("正在加载 B 站评论…", "Loading comments…"), fontSize = 11.5.sp, color = palette.textSecondary)
                        }
                    }
                }
                !errorMsg.isNullOrBlank() && comments.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                            Text(errorMsg.orEmpty(), fontSize = 11.5.sp, color = palette.danger)
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = { loadFirstPage(sortMode) }) {
                                Text(tr("点击重试", "Tap to retry"), fontSize = 12.sp, color = palette.accent)
                            }
                        }
                    }
                }
                comments.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(34.dp))
                            Spacer(Modifier.height(8.dp))
                            Text(tr("暂无评论，来做第一个发言的人吧", "No comments yet"), fontSize = 11.5.sp, color = palette.textMuted)
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        items(comments, key = { it.rpid }) { comment ->
                            CommentCard(
                                comment = comment,
                                expansionState = expandedSubs[comment.rpid],
                                isLoadingReplies = loadingSubRpids[comment.rpid] == true,
                                canSeekTimestamp = isCurrentPlayingTrack && onSeekToMs != null,
                                likedOverrides = likedOverrides,
                                emoteMap = emoteMap,
                                onToggleCommentLike = { target -> toggleLikeForComment(target) },
                                onReplyClick = { target ->
                                    replyTarget = target
                                    showComposer = true
                                },
                                onPreviewImage = { urls, idx ->
                                    previewGallery = ImageGalleryState(urls = urls, initialIndex = idx)
                                },
                                onSeekToMs = { ms -> onSeekToMs?.invoke(ms) },
                                onExpandMoreReplies = {
                                    if (loadingSubRpids[comment.rpid] == true) return@CommentCard
                                    val existing = expandedSubs[comment.rpid]
                                    val targetVisible = if (existing == null) {
                                        comment.subReplies.size + SUB_REPLY_STEP
                                    } else {
                                        existing.visibleCount + SUB_REPLY_STEP
                                    }
                                    if (existing != null && (existing.fetched.size >= targetVisible || !existing.hasMoreFromServer)) {
                                        expandedSubs[comment.rpid] = existing.copy(
                                            visibleCount = targetVisible.coerceAtMost(existing.fetched.size),
                                        )
                                        return@CommentCard
                                    }
                                    loadingSubRpids[comment.rpid] = true
                                    scope.launch {
                                        val pageToFetch = existing?.nextPage ?: 1
                                        runCatching {
                                            api.getSubReplies(aid = comment.aid, rootRpid = comment.rpid, page = pageToFetch)
                                        }.onSuccess { (subs, serverHasMore) ->
                                            val prevList = existing?.fetched.orEmpty()
                                            val prevIds = prevList.map { it.rpid }.toSet()
                                            val merged = prevList + subs.filterNot { it.rpid in prevIds }
                                            val actualHasMore = serverHasMore && subs.isNotEmpty()
                                            expandedSubs[comment.rpid] = SubReplyExpansionState(
                                                fetched = merged,
                                                visibleCount = targetVisible.coerceAtMost(merged.size),
                                                nextPage = pageToFetch + 1,
                                                hasMoreFromServer = actualHasMore,
                                            )
                                        }
                                        loadingSubRpids[comment.rpid] = false
                                    }
                                },
                                onCollapseReplies = { expandedSubs.remove(comment.rpid) },
                            )
                        }

                        if (hasMore) {
                            item(key = "load_more") {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isLoadingMore) {
                                        WhiteCardRefreshLoader(badgeSize = 30.dp, iconSize = 17.dp, tint = palette.accent)
                                    } else {
                                        TextButton(
                                            onClick = {
                                                scope.launch {
                                                    isLoadingMore = true
                                                    val nextPage = currentPage + 1
                                                    runCatching {
                                                        api.getVideoComments(
                                                            bvid = track.bvid,
                                                            aid = resolvedAid,
                                                            sortMode = sortMode,
                                                            page = nextPage,
                                                        )
                                                    }.onSuccess { res ->
                                                        currentPage = nextPage
                                                        hasMore = res.hasMore
                                                        val existingIds = comments.map { it.rpid }.toSet()
                                                        comments = comments + res.comments.filterNot { it.rpid in existingIds }
                                                    }
                                                    isLoadingMore = false
                                                }
                                            },
                                        ) {
                                            Text(tr("加载更多评论", "Load more comments"), fontSize = 12.sp, color = palette.accent, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        } else {
                            item(key = "no_more") {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("暂无更多内容", fontSize = 11.sp, color = palette.textMuted.copy(alpha = 0.75f))
                                }
                            }
                        }
                    }
                }
            }

            // Sticky Bottom Comment Trigger Bar (syncs to Bilibili!)
            HorizontalDivider(color = if (palette.isDark) palette.divider else Color(0xFFF0F2F5), thickness = 0.7.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(sheetBg)
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(50))
                        .background(palette.bgElevated)
                        .border(0.7.dp, palette.divider, RoundedCornerShape(50))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            replyTarget = null
                            showComposer = true
                        }
                        .padding(start = 15.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (commentDraft.isNotBlank()) commentDraft else "来说点什么吧!",
                        fontSize = 13.sp,
                        color = if (commentDraft.isNotBlank()) palette.textPrimary else palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SentimentSatisfied,
                            contentDescription = "表情",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "发送",
                            tint = sheetAccentFill,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            }
            }
            }
        }
        }
    }

    if (embeddedInSidePanel) {
        CommentsPanelBody(modifier = Modifier.fillMaxSize())
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            containerColor = sheetBg,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            CommentsPanelBody(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.86f),
            )
        }
    }

    if (showComposer) {
        BiliCommentComposerSheet(
            api = api,
            placeholder = if (replyTarget != null) "回复 @${replyTarget!!.parentComment.userName}..." else "来说点什么吧!",
            draft = commentDraft,
            isPosting = isPosting,
            onDraftChange = { commentDraft = it },
            onSubmit = { pics -> submitComment(pics) },
            onDismiss = {
                if (!isPosting) {
                    showComposer = false
                    replyTarget = null
                }
            },
        )
    }

    previewGallery?.let { gallery ->
        ImageGalleryLightboxDialog(
            urls = gallery.urls,
            initialIndex = gallery.initialIndex,
            onDismiss = { previewGallery = null },
        )
    }
}

data class ImageGalleryState(
    val urls: List<String>,
    val initialIndex: Int = 0,
)

/**
 * Full-screen swipeable image gallery lightbox (`HorizontalPager`) for browsing
 * multiple pictures within the same comment (or post) by swiping left/right.
 */
@Composable
fun ImageGalleryLightboxDialog(
    urls: List<String>,
    initialIndex: Int = 0,
    onDismiss: () -> Unit,
) {
    if (urls.isEmpty()) return
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val safeInitial = initialIndex.coerceIn(0, urls.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { urls.size })
    var isSavingImage by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF008090C)),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            onClick = onDismiss,
                        )
                        .padding(horizontal = 14.dp, vertical = 56.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = urls[page],
                        contentDescription = "评论大图 ${page + 1}/${urls.size}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(10.dp)),
                    )
                }
            }

            if (urls.size > 1) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 14.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0x88000000))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "${pagerState.currentPage + 1} / ${urls.size}",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 10.dp, end = 14.dp)
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(0x88FFFFFF))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "关闭",
                    tint = Color.Black,
                    modifier = Modifier.size(20.dp),
                )
            }

            if (urls.size in 2..9) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 26.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(urls.size) { dotIdx ->
                        val active = dotIdx == pagerState.currentPage
                        Box(
                            modifier = Modifier
                                .size(if (active) 7.5.dp else 5.5.dp)
                                .clip(CircleShape)
                                .background(if (active) Color.White else Color(0x66FFFFFF)),
                        )
                    }
                }
            }

            // Save current image to local system gallery
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp, end = 16.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x9916181E))
                    .border(0.75.dp, Color(0x44FFFFFF), RoundedCornerShape(50))
                    .clickable(enabled = !isSavingImage) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val targetUrl = urls.getOrNull(pagerState.currentPage).orEmpty()
                        if (targetUrl.isBlank()) return@clickable
                        isSavingImage = true
                        scope.launch {
                            val result = saveImageUrlToGallery(context, targetUrl)
                            isSavingImage = false
                            result.onSuccess {
                                Toast.makeText(context, "已保存到本地相册", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "保存图片失败", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    .padding(horizontal = 13.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (isSavingImage) {
                    SpinningRefreshArrow(
                        spinning = true,
                        iconSize = 15.dp,
                        tint = Color.White,
                    )
                    Text(
                        text = "保存中…",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "保存到相册",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "保存",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

private val galleryDownloadClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
}

private suspend fun saveImageUrlToGallery(
    context: Context,
    rawUrl: String,
): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
        val normalizedUrl = when {
            rawUrl.startsWith("//") -> "https:$rawUrl"
            rawUrl.startsWith("http://") -> "https://${rawUrl.removePrefix("http://")}"
            else -> rawUrl
        }
        val req = Request.Builder()
            .url(normalizedUrl)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")
            .header("Referer", "https://www.bilibili.com/")
            .build()

        val (bytes, contentType) = galleryDownloadClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("下载失败 (HTTP ${resp.code})")
            }
            val bodyBytes = resp.body?.bytes()
            if (bodyBytes == null || bodyBytes.isEmpty()) {
                throw IllegalStateException("图片内容为空")
            }
            bodyBytes to (resp.header("Content-Type") ?: "")
        }

        val lowerUrl = normalizedUrl.substringBefore('?').lowercase()
        val (mimeType, ext) = when {
            contentType.contains("png", ignoreCase = true) || lowerUrl.endsWith(".png") -> "image/png" to "png"
            contentType.contains("webp", ignoreCase = true) || lowerUrl.endsWith(".webp") -> "image/webp" to "webp"
            contentType.contains("gif", ignoreCase = true) || lowerUrl.endsWith(".gif") -> "image/gif" to "gif"
            else -> "image/jpeg" to "jpg"
        }
        val fileName = "MikuMiku_${System.currentTimeMillis()}.$ext"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MikuMiku")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("无法创建相册文件")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: throw IllegalStateException("无法写入相册文件")
                val doneValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
            } catch (t: Throwable) {
                resolver.delete(uri, null, null)
                throw t
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "MikuMiku",
            )
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, fileName)
            outFile.writeBytes(bytes)
            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf(mimeType), null)
        }
        Unit
    }
}

/**
 * Official Bilibili user level badge (LV0–LV6) with authentic official Bilibili color calibration
 * and tiered translucent flowing light effects:
 * - LV6: translucent rainbow flowing sheen & border glow
 * - LV5: translucent golden flowing sheen & border glow
 * - LV4/LV3/LV2/LV0-1: level-tinted translucent flowing shimmer
 */
@Composable
fun BiliLevelBadge(
    level: Int,
    modifier: Modifier = Modifier,
) {
    val clamped = level.coerceIn(0, 6)
    val bgColor = when {
        clamped >= 6 -> Color(0xFFFF0000)
        clamped == 5 -> Color(0xFFFF6C00)
        clamped == 4 -> Color(0xFFFFB37C)
        clamped == 3 -> Color(0xFF92D1E5)
        clamped == 2 -> Color(0xFF95DDB2)
        else -> Color(0xFFBFBFBF)
    }
    val sheenColors = remember(clamped) {
        when {
            // LV6: 七彩透明流光
            clamped >= 6 -> listOf(
                Color.Transparent,
                Color(0x88FF4D8D),
                Color(0x90FFA726),
                Color(0x8CFFEB3B),
                Color(0x844ADE80),
                Color(0x8C38BDF8),
                Color(0x8CFF5C93),
                Color.Transparent,
            )
            // LV5: 金色透明流光
            clamped == 5 -> listOf(
                Color.Transparent,
                Color(0x70FFD54F),
                Color(0xB8FFF8D6),
                Color(0x88FFCA28),
                Color(0x55FFB300),
                Color.Transparent,
            )
            // LV4: 暖杏琥珀透明流光
            clamped == 4 -> listOf(
                Color.Transparent,
                Color(0x58FFE0B2),
                Color(0x80FFFFFF),
                Color(0x50FFD180),
                Color.Transparent,
            )
            // LV3: 冰蓝透明流光
            clamped == 3 -> listOf(
                Color.Transparent,
                Color(0x58B3E5FC),
                Color(0x80FFFFFF),
                Color(0x5081D4FA),
                Color.Transparent,
            )
            // LV2: 薄荷翡翠透明流光
            clamped == 2 -> listOf(
                Color.Transparent,
                Color(0x55C8F7DC),
                Color(0x78FFFFFF),
                Color(0x4CA7F3D0),
                Color.Transparent,
            )
            // LV0/1: 淡银白透明扫光
            else -> listOf(
                Color.Transparent,
                Color(0x48FFFFFF),
                Color.Transparent,
            )
        }
    }
    val borderColors = remember(clamped) {
        when {
            clamped >= 6 -> listOf(
                Color(0xAAFF4D8D),
                Color(0xAAFFEB3B),
                Color(0xAA38BDF8),
                Color(0xAAFF5C93),
                Color(0xAAFF4D8D),
            )
            clamped == 5 -> listOf(
                Color(0x77FFD54F),
                Color(0xCCFFF8D6),
                Color(0x88FFB300),
                Color(0x77FFD54F),
            )
            else -> null
        }
    }
    val durationMs = when {
        clamped >= 6 -> 2200
        clamped == 5 -> 2500
        clamped == 4 -> 2900
        clamped == 3 -> 3100
        clamped == 2 -> 3300
        else -> 3800
    }
    val transition = rememberInfiniteTransition(label = "biliLevelShimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "biliLevelShimmerProgress",
    )
    Box(
        modifier = modifier
            .height(14.5.dp)
            .widthIn(min = 27.dp)
            .clip(RoundedCornerShape(3.5.dp))
            .drawBehind {
                drawRect(color = bgColor)
                val w = size.width
                val h = size.height
                val bandWidth = if (clamped >= 6) w * 1.45f else w * 1.05f
                val travel = w + bandWidth * 2f
                val startX = -bandWidth + travel * progress
                drawRect(
                    brush = Brush.linearGradient(
                        colors = sheenColors,
                        start = Offset(startX, 0f),
                        end = Offset(startX + bandWidth, h),
                    ),
                )
            }
            .drawWithContent {
                drawContent()
                val w = size.width
                val h = size.height
                val bandWidth = if (clamped >= 6) w * 1.15f else w * 0.85f
                val travel = w + bandWidth * 2f
                val startX = -bandWidth + travel * progress
                val topGlassAlpha = if (clamped >= 5) 0.24f else 0.14f
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = topGlassAlpha),
                            Color.Transparent,
                        ),
                        start = Offset(startX, 0f),
                        end = Offset(startX + bandWidth, h),
                    ),
                )
                if (borderColors != null) {
                    val borderOffset = w * 2f * progress
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = borderColors,
                            start = Offset(borderOffset - w, 0f),
                            end = Offset(borderOffset + w, h),
                        ),
                        cornerRadius = CornerRadius(3.5.dp.toPx(), 3.5.dp.toPx()),
                        style = Stroke(width = 0.85.dp.toPx()),
                    )
                }
            }
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Lv.$clamped",
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontSize = 9.sp,
                lineHeight = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                letterSpacing = 0.2.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Clean Heybox-style comments header:
 * Left: `评论 4` with crisp short underline indicator
 * Right: Minimal `⇅ 热门` / `⇅ 最新` toggle
 */
@Composable
internal fun HeyboxCommentsHeaderRow(
    totalCount: Long,
    sortMode: CommentSortMode,
    onToggleSort: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = "评论",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                if (totalCount > 0L) {
                    Text(
                        text = Formatters.formatPlayCount(totalCount).ifBlank { totalCount.toString() },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .height(2.2.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(palette.textPrimary),
            )
        }

        Row(
            modifier = Modifier
                .padding(bottom = 8.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onToggleSort)
                .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.SwapVert,
                contentDescription = "切换排序",
                tint = palette.textMuted,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = if (sortMode == CommentSortMode.HOT) "热门" else "最新",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textMuted,
            )
        }
    }
}

/**
 * Heybox-style Bilibili comment composer synced with official Bilibili Default Emotes (小黄脸) + Image Upload:
 * - Rounded input card ("来说点什么吧!") with optional image attachment preview
 * - Inside card bottom-right: ONLY [Emote] + [Image] + [发送] (matching Fig 1)
 * - Quick horizontal Bilibili yellow-face emote bar directly beneath the input box (matching Fig 1)
 * - Expandable full 7-column Bilibili default emote panel (最近使用 + 所有表情, matching Fig 2)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BiliCommentComposerSheet(
    api: BiliApiService,
    placeholder: String,
    draft: String,
    isPosting: Boolean,
    onDraftChange: (String) -> Unit,
    onSubmit: (List<UploadedBiliImage>) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    var emotes by remember { mutableStateOf<List<BiliEmote>>(emptyList()) }
    val recentEmotes = remember { mutableStateListOf<BiliEmote>() }
    var showEmoteGrid by remember { mutableStateOf(false) }
    var pickedImageUri by remember { mutableStateOf<Uri?>(null) }
    var isUploadingImage by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        emotes = api.getDefaultBiliEmotes()
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            pickedImageUri = uri
        }
    }

    fun insertEmote(emote: BiliEmote) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if ((draft.length + emote.text.length) <= 500) {
            onDraftChange(draft + emote.text)
        }
        recentEmotes.removeAll { it.text == emote.text }
        recentEmotes.add(0, emote)
        if (recentEmotes.size > 14) {
            recentEmotes.removeAt(recentEmotes.lastIndex)
        }
    }

    val busy = isPosting || isUploadingImage
    val canSend = (draft.isNotBlank() || pickedImageUri != null) && !busy

    ModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = if (palette.isDark) palette.bgSurface else Color.White,
        contentColor = palette.textPrimary,
        dragHandle = null,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        LaunchedEffect(Unit) {
            runCatching { focusRequester.requestFocus() }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(top = 12.dp),
        ) {
            // 1. Heybox-Style Rounded Input Card (`来说点什么吧!` + [表情] [图片] [发送])
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.bgElevated)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp),
                ) {
                    if (draft.isEmpty()) {
                        Text(
                            text = placeholder,
                            fontSize = 14.5.sp,
                            color = palette.textMuted,
                        )
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = { if (it.length <= 500) onDraftChange(it) },
                        textStyle = TextStyle(
                            color = palette.textPrimary,
                            fontSize = 14.5.sp,
                            lineHeight = 20.5.sp,
                        ),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxSize()
                            .focusRequester(focusRequester),
                    )
                }

                // Attached Image Thumbnail Preview
                val imgUri = pickedImageUri
                if (imgUri != null) {
                    Box(modifier = Modifier.size(64.dp)) {
                        AsyncImage(
                            model = imgUri,
                            contentDescription = "待发送图片",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.bgSurface),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(Color(0xB3000000))
                                .clickable(enabled = !busy) { pickedImageUri = null },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "移除图片",
                                tint = Color.White,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }

                // Card Bottom Action Strip: ONLY [Emote] + [Image] + [发送] (matching Fig 1!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                ) {
                    // Emote Panel Toggle
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showEmoteGrid = !showEmoteGrid
                                if (showEmoteGrid) {
                                    keyboard?.hide()
                                } else {
                                    runCatching { focusRequester.requestFocus() }
                                    keyboard?.show()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (showEmoteGrid) Icons.Rounded.Keyboard else Icons.Outlined.SentimentSatisfied,
                            contentDescription = "B站表情包",
                            tint = if (showEmoteGrid) palette.accent else palette.textMuted,
                            modifier = Modifier.size(23.dp),
                        )
                    }

                    Spacer(Modifier.width(10.dp))

                    // Pick Image Button
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !busy) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                imagePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Image,
                            contentDescription = "发送图片",
                            tint = if (pickedImageUri != null) palette.accent else palette.textMuted,
                            modifier = Modifier.size(23.dp),
                        )
                    }

                    Spacer(Modifier.width(14.dp))

                    // Send Button
                    Box(
                        modifier = Modifier
                            .pressableScale()
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (canSend) {
                                    if (palette.isDark) palette.accentFill else Color(0xFF1F222A)
                                } else {
                                    palette.bgSurface
                                }
                            )
                            .clickable(enabled = canSend) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val selectedUri = pickedImageUri
                                if (selectedUri == null) {
                                    onSubmit(emptyList())
                                } else {
                                    isUploadingImage = true
                                    scope.launch {
                                        val uploadRes = withContext(Dispatchers.IO) {
                                            runCatching {
                                                val mime = context.contentResolver.getType(selectedUri) ?: "image/jpeg"
                                                val bytes = context.contentResolver.openInputStream(selectedUri)?.use { it.readBytes() }
                                                    ?: throw IllegalStateException("无法读取所选图片")
                                                api.uploadCommentImage(bytes = bytes, mimeType = mime).getOrThrow()
                                            }
                                        }
                                        isUploadingImage = false
                                        uploadRes.onSuccess { uploaded ->
                                            pickedImageUri = null
                                            onSubmit(listOf(uploaded))
                                        }.onFailure { err ->
                                            Toast.makeText(context, err.message ?: "图片上传失败", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = when {
                                isUploadingImage -> "传图中…"
                                isPosting -> "发送中…"
                                else -> "发送"
                            },
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (canSend) Color.White else palette.textMuted,
                        )
                    }
                }
            }

            // 2. Quick Horizontal Bilibili Default Emote Row right beneath the input box (matching Fig 1!)
            if (emotes.isNotEmpty() && !showEmoteGrid) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items(emotes.take(18), key = { it.text }) { emote ->
                        AsyncImage(
                            model = emote.url,
                            contentDescription = emote.text,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { insertEmote(emote) },
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(10.dp))
            }

            // 3. Full Bilibili Official Default Emote Grid (最近使用 + 所有表情, matching Fig 2!)
            AnimatedVisibility(visible = showEmoteGrid) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(255.dp)
                        .background(if (palette.isDark) palette.bgElevated else Color(0xFFF7F8FA)),
                ) {
                    if (emotes.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            WhiteCardRefreshLoader(badgeSize = 34.dp, iconSize = 18.dp)
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(7),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            if (recentEmotes.isNotEmpty()) {
                                item(span = { GridItemSpan(maxLineSpan) }, key = "recent_hdr") {
                                    Text(
                                        text = "最近使用",
                                        fontSize = 12.sp,
                                        color = palette.textMuted,
                                    )
                                }
                                items(recentEmotes.take(7), key = { "rec_${it.text}" }) { emote ->
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { insertEmote(emote) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        AsyncImage(
                                            model = emote.url,
                                            contentDescription = emote.text,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.size(32.dp),
                                        )
                                    }
                                }
                            }

                            item(span = { GridItemSpan(maxLineSpan) }, key = "all_hdr") {
                                Text(
                                    text = "所有表情 · B站小黄脸",
                                    fontSize = 12.sp,
                                    color = palette.textMuted,
                                    modifier = Modifier.padding(top = if (recentEmotes.isNotEmpty()) 4.dp else 0.dp),
                                )
                            }

                            items(emotes, key = { "all_${it.text}" }) { emote ->
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { insertEmote(emote) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AsyncImage(
                                        model = emote.url,
                                        contentDescription = emote.text,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(32.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val biliEmoteTokenRegex = Regex("""\[[^\[\]]{1,12}]""")

private fun buildEmoteAnnotatedText(
    message: String,
    emoteMap: Map<String, String>,
): Pair<androidx.compose.ui.text.AnnotatedString, Map<String, InlineTextContent>> {
    if (emoteMap.isEmpty() || !message.contains('[')) {
        return buildAnnotatedString { append(message) } to emptyMap()
    }
    val inlineMap = linkedMapOf<String, InlineTextContent>()
    val annotated = buildAnnotatedString {
        var cursor = 0
        biliEmoteTokenRegex.findAll(message).forEach { match ->
            val token = match.value
            val url = emoteMap[token]
            if (url != null) {
                if (match.range.first > cursor) {
                    append(message.substring(cursor, match.range.first))
                }
                appendInlineContent(token, token)
                if (!inlineMap.containsKey(token)) {
                    inlineMap[token] = InlineTextContent(
                        placeholder = Placeholder(
                            width = 20.sp,
                            height = 20.sp,
                            placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                        ),
                    ) {
                        AsyncImage(
                            model = url,
                            contentDescription = token,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                cursor = match.range.last + 1
            }
        }
        if (cursor < message.length) {
            append(message.substring(cursor))
        }
    }
    return annotated to inlineMap
}

/**
 * Clean flat Heybox (小黑盒) comment item:
 * Left: 34dp circular avatar
 * Right: Author + colorful Lv badge + right-aligned ThumbUp & count -> Time·IP -> Crisp body -> Optional images -> Replies
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CommentCard(
    comment: BiliComment,
    expansionState: SubReplyExpansionState?,
    isLoadingReplies: Boolean,
    canSeekTimestamp: Boolean,
    likedOverrides: Map<Long, Pair<Boolean, Long>> = emptyMap(),
    emoteMap: Map<String, String> = emptyMap(),
    onToggleCommentLike: ((BiliComment) -> Unit)? = null,
    onReplyClick: ((CommentReplyTarget) -> Unit)? = null,
    onPreviewImage: ((urls: List<String>, initialIndex: Int) -> Unit)? = null,
    onSeekToMs: (Long) -> Unit,
    onExpandMoreReplies: () -> Unit,
    onCollapseReplies: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current

    val jumpTimestamps = remember(comment.message) {
        timestampJumpRegex.findAll(comment.message)
            .mapNotNull { m ->
                val min = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                val sec = m.groupValues[2].toIntOrNull() ?: return@mapNotNull null
                if (sec >= 60 || min >= 60) return@mapNotNull null
                val label = String.format("%02d:%02d", min, sec)
                label to ((min * 60L + sec) * 1000L)
            }
            .distinctBy { it.first }
            .take(3)
            .toList()
    }

    val rootLikePair = likedOverrides[comment.rpid] ?: (comment.isLiked to comment.likeCount)
    val rootLiked = rootLikePair.first
    val rootLikeCount = rootLikePair.second

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // Left: 34dp circular avatar
        CoverArtwork(
            url = comment.userAvatar,
            cornerRadius = 18.dp,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape),
        )

        Spacer(Modifier.width(10.dp))

        // Right: Author header + body + images + sub-replies
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = comment.userName,
                            fontSize = 11.5.sp,
                            lineHeight = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            style = androidx.compose.ui.text.TextStyle(
                                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                            ),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (comment.userLevel > 0) {
                            BiliLevelBadge(level = comment.userLevel)
                        }
                        if (comment.isUpAuthor) {
                            Box(
                                modifier = Modifier
                                    .height(16.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (palette.isDark) Color(0xFFE84A85) else palette.accentFill)
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "UP主",
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 9.sp,
                                        lineHeight = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                        if (comment.isPinned) {
                            Box(
                                modifier = Modifier
                                    .height(16.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (palette.isDark) Color(0xFF24242E) else palette.accentSoft)
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "置顶",
                                    style = TextStyle(
                                        fontSize = 9.sp,
                                        lineHeight = 9.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (palette.isDark) Color(0xFFB5B5BD) else palette.accent,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }

                    val meta = buildString {
                        append(comment.timeDesc)
                        if (comment.location.isNotBlank()) {
                            if (isNotEmpty()) append("·")
                            append(comment.location)
                        }
                    }
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            fontSize = 9.2.sp,
                            lineHeight = 10.8.sp,
                            style = androidx.compose.ui.text.TextStyle(
                                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                            ),
                            color = palette.textMuted,
                        )
                    }
                }

                // Right-aligned interactive Like icon + count (matching Heybox clean style)
                Row(
                    modifier = Modifier
                        .then(
                            if (onToggleCommentLike != null) {
                                Modifier.clickable(
                                    interactionSource = null,
                                    indication = null,
                                ) {
                                    onToggleCommentLike(comment)
                                }
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 5.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BiliLikeBurstIcon(
                        liked = rootLiked,
                        activeIcon = Icons.Rounded.ThumbUp,
                        inactiveIcon = Icons.Outlined.ThumbUp,
                        activeTint = palette.accent,
                        inactiveTint = palette.textMuted.copy(alpha = 0.72f),
                        contentDescription = "点赞",
                        iconSize = 15.5.dp,
                        itemKey = comment.rpid,
                        tiltDegrees = -20f,
                    )
                    AnimatedLikeCountText(
                        count = rootLikeCount,
                        displayText = if (rootLikeCount > 0L) {
                            Formatters.formatPlayCount(rootLikeCount).ifBlank { rootLikeCount.toString() }
                        } else {
                            "0"
                        },
                        fontSize = 11.sp,
                        fontWeight = if (rootLiked) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (rootLiked) palette.accent else palette.textMuted,
                    )
                }
            }

            // Crisp comment body text with inline Bilibili default yellow-face emote stickers!
            Spacer(Modifier.height(3.dp))
            val (annotatedBody, inlineEmotes) = remember(comment.message, emoteMap) {
                buildEmoteAnnotatedText(comment.message, emoteMap)
            }
            Text(
                text = annotatedBody,
                inlineContent = inlineEmotes,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = palette.textPrimary,
                modifier = if (onReplyClick != null) {
                    Modifier.clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onReplyClick(CommentReplyTarget(rootComment = comment, parentComment = comment))
                    }
                } else {
                    Modifier
                },
            )

            // Comment attached images / memes (tap any image to open swipeable gallery of all pictures in this comment!)
            if (comment.pictures.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                val visiblePics = comment.pictures.take(3)
                val extraCount = (comment.pictures.size - visiblePics.size).coerceAtLeast(0)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    visiblePics.forEachIndexed { idx, picUrl ->
                        Box(
                            modifier = Modifier
                                .size(104.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.bgElevated)
                                .clickable { onPreviewImage?.invoke(comment.pictures, idx) },
                        ) {
                            AsyncImage(
                                model = picUrl,
                                contentDescription = "评论配图 ${idx + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (idx == visiblePics.lastIndex && extraCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color(0x66000000)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "+$extraCount",
                                        color = Color.White,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Clickable Bilibili "空降坐标" pills for songs
            if (canSeekTimestamp && jumpTimestamps.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    jumpTimestamps.forEach { (label, ms) ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.accentSoft)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSeekToMs(ms)
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = tr("空降 $label", "Jump $label"),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.accent,
                            )
                        }
                    }
                }
            }

            // Sub-replies clean flat box with 5-by-5 progressive expansion
            val isExpanded = expansionState != null && expansionState.visibleCount > 0
            val subsToShow = if (isExpanded) {
                expansionState.fetched.take(expansionState.visibleCount)
            } else {
                comment.subReplies
            }
            val hasMoreReplies = if (!isExpanded) {
                comment.replyCount > comment.subReplies.size
            } else {
                expansionState.visibleCount < expansionState.fetched.size ||
                    (expansionState.hasMoreFromServer && expansionState.visibleCount < comment.replyCount)
            }
            val remainingEstimate = (comment.replyCount - subsToShow.size).coerceAtLeast(0)

            if (subsToShow.isNotEmpty() || comment.replyCount > 0) {
                Spacer(Modifier.height(9.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (palette.isDark) Color(0xFF181820) else palette.bgElevated.copy(alpha = 0.78f))
                        .border(
                            width = 0.6.dp,
                            color = if (palette.isDark) Color(0x1EFFFFFF) else Color.Transparent,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    subsToShow.forEach { sub ->
                        val subLikePair = likedOverrides[sub.rpid] ?: (sub.isLiked to sub.likeCount)
                        val subLiked = subLikePair.first
                        val subLikeCount = subLikePair.second
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .then(
                                        if (onReplyClick != null) {
                                            Modifier.clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onReplyClick(CommentReplyTarget(rootComment = comment, parentComment = sub))
                                            }
                                        } else {
                                            Modifier
                                        },
                                    ),
                            ) {
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(
                                            SpanStyle(
                                                color = if (sub.isUpAuthor) palette.accent else palette.textPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        ) {
                                            append(sub.userName)
                                            if (sub.isUpAuthor) append(" [UP]")
                                            append("：")
                                        }
                                        withStyle(SpanStyle(color = palette.textSecondary)) {
                                            append(sub.message)
                                        }
                                    },
                                    fontSize = 11.2.sp,
                                    lineHeight = 16.sp,
                                    maxLines = if (isExpanded) 8 else 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (sub.pictures.isNotEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    val subVisible = sub.pictures.take(3)
                                    val subExtra = (sub.pictures.size - subVisible.size).coerceAtLeast(0)
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        subVisible.forEachIndexed { idx, picUrl ->
                                            Box(
                                                modifier = Modifier
                                                    .size(64.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(palette.bgSurface)
                                                    .clickable { onPreviewImage?.invoke(sub.pictures, idx) },
                                            ) {
                                                AsyncImage(
                                                    model = picUrl,
                                                    contentDescription = "回复配图 ${idx + 1}",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                                if (idx == subVisible.lastIndex && subExtra > 0) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .background(Color(0x66000000)),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Text(
                                                            text = "+$subExtra",
                                                            color = Color.White,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Bold,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (onToggleCommentLike != null) {
                                Row(
                                    modifier = Modifier
                                        .clickable(
                                            interactionSource = null,
                                            indication = null,
                                        ) {
                                            onToggleCommentLike(sub)
                                        }
                                        .padding(horizontal = 3.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    BiliLikeBurstIcon(
                                        liked = subLiked,
                                        activeIcon = Icons.Rounded.ThumbUp,
                                        inactiveIcon = Icons.Outlined.ThumbUp,
                                        activeTint = palette.accent,
                                        inactiveTint = palette.textMuted,
                                        contentDescription = "点赞回复",
                                        iconSize = 13.dp,
                                        itemKey = sub.rpid,
                                        tiltDegrees = -20f,
                                    )
                                    if (subLikeCount > 0L) {
                                        AnimatedLikeCountText(
                                            count = subLikeCount,
                                            displayText = Formatters.formatPlayCount(subLikeCount).ifBlank { subLikeCount.toString() },
                                            fontSize = 10.sp,
                                            fontWeight = if (subLiked) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (subLiked) palette.accent else palette.textMuted,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (hasMoreReplies || isExpanded) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            if (hasMoreReplies) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(onClick = onExpandMoreReplies)
                                        .padding(vertical = 2.dp, horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (isLoadingReplies) {
                                        SpinningRefreshArrow(
                                            spinning = true,
                                            iconSize = 14.dp,
                                            tint = palette.accent,
                                        )
                                        Spacer(Modifier.width(5.dp))
                                    }
                                    val expandLabel = when {
                                        !isExpanded -> tr("展开更多回复（共 ${comment.replyCount} 条）›", "Show more (${comment.replyCount}) ›")
                                        remainingEstimate > 0 -> tr("继续展开（还有 $remainingEstimate 条）›", "Show 5 more ($remainingEstimate left) ›")
                                        else -> tr("继续展开 ›", "Show 5 more ›")
                                    }
                                    Text(
                                        text = expandLabel,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.accent,
                                    )
                                }
                            } else {
                                Spacer(Modifier.width(1.dp))
                            }

                            if (isExpanded) {
                                Text(
                                    text = tr("收起", "Collapse"),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.textMuted,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(onClick = onCollapseReplies)
                                        .padding(horizontal = 5.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
