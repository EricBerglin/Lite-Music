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
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.BiliComment
import com.bilipure.music.domain.model.BiliEmote
import com.bilipure.music.domain.model.CommentSortMode
import com.bilipure.music.domain.model.Track
import com.bilipure.music.domain.model.UploadedBiliImage
import com.bilipure.music.ui.theme.LocalBiliPurePalette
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
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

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

    val sheetBg = if (palette.isDark) palette.bgSurface else Color.White

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetBg,
        contentColor = palette.textPrimary,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f),
        ) {
            // Heybox-style clean Comments Header (top video title removed for cleaner space)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
            ) {
                HeyboxCommentsHeaderRow(
                    totalCount = totalCount,
                    sortMode = sortMode,
                    onToggleSort = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        sortMode = if (sortMode == CommentSortMode.HOT) CommentSortMode.LATEST else CommentSortMode.HOT
                    },
                )
            }

            HorizontalDivider(
                color = if (palette.isDark) palette.divider else Color(0xFFF1F3F6),
                thickness = 0.8.dp,
            )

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
                            HorizontalDivider(
                                color = if (palette.isDark) palette.divider.copy(alpha = 0.5f) else Color(0xFFF2F4F7),
                                thickness = 0.7.dp,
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
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.bgElevated)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            replyTarget = null
                            showComposer = true
                        }
                        .padding(horizontal = 13.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = if (commentDraft.isNotBlank()) commentDraft else "来说点什么吧!",
                        fontSize = 12.5.sp,
                        color = if (commentDraft.isNotBlank()) palette.textPrimary else palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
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
 * Official Bilibili user level badge (LV0–LV6) with authentic official Bilibili color calibration:
 * LV0/1 gray (#BFBFBF), LV2 mint green (#95DDB2), LV3 sky blue (#92D1E5),
 * LV4 apricot orange (#FFB37C), LV5 vivid orange (#FF6C00), LV6 classic red (#FF0000).
 */
@Composable
fun BiliLevelBadge(
    level: Int,
    modifier: Modifier = Modifier,
) {
    val bgColor = when {
        level >= 6 -> Color(0xFFFF0000)
        level == 5 -> Color(0xFFFF6C00)
        level == 4 -> Color(0xFFFFB37C)
        level == 3 -> Color(0xFF92D1E5)
        level == 2 -> Color(0xFF95DDB2)
        else -> Color(0xFFBFBFBF)
    }
    Box(
        modifier = modifier
            .height(14.5.dp)
            .widthIn(min = 27.dp)
            .clip(RoundedCornerShape(3.5.dp))
            .background(bgColor)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Lv.${level.coerceIn(0, 6)}",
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
                                    .height(14.5.dp)
                                    .clip(RoundedCornerShape(3.5.dp))
                                    .background(palette.accentFill)
                                    .padding(horizontal = 3.5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "UP",
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 8.5.sp,
                                        lineHeight = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.onAccentFill,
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
                                    .height(14.5.dp)
                                    .clip(RoundedCornerShape(3.5.dp))
                                    .background(palette.accentSoft)
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "置顶",
                                    style = TextStyle(
                                        fontSize = 8.5.sp,
                                        lineHeight = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.accent,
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
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.bgElevated.copy(alpha = if (palette.isDark) 0.7f else 0.78f))
                        .padding(horizontal = 11.dp, vertical = 9.dp),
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
