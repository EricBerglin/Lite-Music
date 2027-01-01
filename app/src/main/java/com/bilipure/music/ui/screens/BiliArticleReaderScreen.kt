package com.bilipure.music.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.bilipure.music.core.search.ArticleReadingPositionStore
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.bilipure.music.core.ai.BiliAiMusicService
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.recommend.RecBehaviorType
import com.bilipure.music.core.recommend.RecContentType
import com.bilipure.music.core.recommend.RecommendationConfig
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.BiliArticleBlock
import com.bilipure.music.domain.model.BiliArticleDetail
import com.bilipure.music.domain.model.BiliArticleItem
import com.bilipure.music.domain.model.BiliComment
import com.bilipure.music.domain.model.BiliEmote
import com.bilipure.music.domain.model.CommentSortMode
import com.bilipure.music.domain.model.UploadedBiliImage
import com.bilipure.music.ui.components.AnimatedLikeCountText
import com.bilipure.music.ui.components.BiliCommentComposerSheet
import com.bilipure.music.ui.components.BiliLevelBadge
import com.bilipure.music.ui.components.BiliLikeBurstIcon
import com.bilipure.music.ui.components.CommentReplyTarget
import com.bilipure.music.ui.components.CommentCard
import com.bilipure.music.ui.components.HeyboxCommentsHeaderRow
import com.bilipure.music.ui.components.ImageGalleryLightboxDialog
import com.bilipure.music.ui.components.ImageGalleryState
import com.bilipure.music.ui.components.SUB_REPLY_STEP
import com.bilipure.music.ui.components.SubReplyExpansionState
import com.bilipure.music.ui.components.WhiteCardRefreshLoader
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.localizedLabel
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.launch

/**
 * Native in-app Bilibili Graphic Column reader with:
 * - Full Opus & HTML body rendering + tap-to-zoom image lightbox
 * - Interactive Bilibili Like & Favorite (synced directly to Bilibili account!)
 * - Full Bilibili Column Comments section (Hot/Latest sort, interactive comment & sub-reply like, 5-by-5 progressive sub-replies)
 * - Top Bilibili Little-TV capsule to open the original column on Bilibili
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BiliArticleReaderScreen(
    article: BiliArticleItem,
    biliApi: BiliApiService,
    aiMusicService: BiliAiMusicService,
    bottomBarClearance: Dp,
    scrollToCommentsInitially: Boolean = false,
    onArticleUpdated: (BiliArticleItem) -> Unit = {},
    onOpenAuthorProfile: (Long) -> Unit = {},
    onSearchRelated: (String) -> Unit = {},
    onBack: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val savedPos = remember(article.id) { ArticleReadingPositionStore.get(article.id) }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = savedPos?.first ?: 0,
        initialFirstVisibleItemScrollOffset = savedPos?.second ?: 0,
    )
    DisposableEffect(article.id, listState) {
        onDispose {
            ArticleReadingPositionStore.save(
                articleId = article.id,
                firstVisibleItemIndex = listState.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
            )
        }
    }
    val commentsPageListState = rememberLazyListState()
    val pagerState = rememberPagerState(
        initialPage = if (scrollToCommentsInitially) 1 else 0,
        pageCount = { 2 },
    )

    var detail by remember(article.id) { mutableStateOf<BiliArticleDetail?>(null) }
    var currentItem by remember(article.id) { mutableStateOf(article) }
    var isLoading by remember(article.id) { mutableStateOf(true) }
    var loadError by remember(article.id) { mutableStateOf<String?>(null) }
    var retryTick by remember(article.id) { mutableIntStateOf(0) }
    var previewGallery by remember { mutableStateOf<ImageGalleryState?>(null) }

    // Interactive Like / Favorite / Follow / Post-Comment state
    var isLikingArticle by remember(article.id) { mutableStateOf(false) }
    var isFavoritingArticle by remember(article.id) { mutableStateOf(false) }
    var isFollowingAuthor by remember(article.id) { mutableStateOf(false) }
    var showCommentComposer by remember(article.id) { mutableStateOf(false) }
    var replyTargetComment by remember(article.id) { mutableStateOf<CommentReplyTarget?>(null) }
    var commentDraft by remember(article.id) { mutableStateOf("") }
    var isPostingComment by remember(article.id) { mutableStateOf(false) }
    var biliEmotes by remember { mutableStateOf<List<BiliEmote>>(emptyList()) }
    val emoteMap = remember(biliEmotes) { biliEmotes.associate { it.text to it.url } }
    var relatedSearchQuery by remember(article.id) {
        mutableStateOf(extractLocalRelatedSearchQuery(article.title, article.categoryName))
    }

    // Track real article reading duration (>= 15s -> +4 interest weight) & comment tab viewing (+2 weight)
    DisposableEffect(article.id) {
        val enteredAtMs = System.currentTimeMillis()
        onDispose {
            val readMs = (System.currentTimeMillis() - enteredAtMs).coerceAtLeast(0L)
            if (readMs >= RecommendationConfig.ARTICLE_DEEP_READ_MS) {
                aiMusicService.recommendationEngine.recordBehavior(
                    type = RecContentType.ARTICLE,
                    contentId = currentItem.canonicalRecId,
                    behavior = RecBehaviorType.READ_15S,
                    title = currentItem.title,
                    authorMid = currentItem.authorMid,
                    category = currentItem.categoryName,
                    secondaryId = currentItem.secondaryRecId,
                    coverUrl = currentItem.coverUrl,
                    dwellMs = readMs,
                    tags = currentItem.tags,
                )
            }
        }
    }
    LaunchedEffect(pagerState.currentPage, article.id) {
        if (pagerState.currentPage == 1) {
            aiMusicService.recommendationEngine.recordBehavior(
                type = RecContentType.ARTICLE,
                contentId = currentItem.canonicalRecId,
                behavior = RecBehaviorType.OPEN_COMMENTS,
                title = currentItem.title,
                authorMid = currentItem.authorMid,
                category = currentItem.categoryName,
                secondaryId = currentItem.secondaryRecId,
                coverUrl = currentItem.coverUrl,
                tags = currentItem.tags,
            )
        }
    }

    LaunchedEffect(Unit) {
        biliEmotes = biliApi.getDefaultBiliEmotes()
    }

    // Article comments state (type = 12)
    var commentSort by remember(article.id) { mutableStateOf(CommentSortMode.HOT) }
    var comments by remember(article.id) { mutableStateOf<List<BiliComment>>(emptyList()) }
    var commentsTotal by remember(article.id) { mutableStateOf(article.replyCount) }
    var commentsPage by remember(article.id) { mutableIntStateOf(1) }
    var commentsHasMore by remember(article.id) { mutableStateOf(false) }
    var commentsLoading by remember(article.id) { mutableStateOf(true) }
    var commentsLoadingMore by remember(article.id) { mutableStateOf(false) }
    var commentsError by remember(article.id) { mutableStateOf<String?>(null) }

    val expandedSubs = remember(article.id) { mutableStateMapOf<Long, SubReplyExpansionState>() }
    val loadingSubRpids = remember(article.id) { mutableStateMapOf<Long, Boolean>() }
    val likedOverrides = remember(article.id) { mutableStateMapOf<Long, Pair<Boolean, Long>>() }
    val likingRpids = remember(article.id) { mutableStateMapOf<Long, Boolean>() }

    LaunchedEffect(article.id, retryTick) {
        isLoading = true
        loadError = null
        runCatching { biliApi.getArticleDetail(currentItem) }
            .onSuccess { fetched ->
                detail = fetched
                currentItem = fetched.item
                onArticleUpdated(fetched.item)
                isLoading = false
                // Refine the bottom "相关搜索" keyword with DeepSeek in the background (non-blocking)
                val bodySample = fetched.blocks
                    .filterIsInstance<BiliArticleBlock.Paragraph>()
                    .take(2)
                    .joinToString(" ") { it.text }
                    .ifBlank { fetched.item.summary }
                scope.launch {
                    aiMusicService.suggestRelatedArticleSearch(
                        title = fetched.item.title,
                        excerpt = bodySample,
                        categoryName = fetched.item.categoryName,
                    )?.let { aiQuery ->
                        relatedSearchQuery = aiQuery
                    }
                }
            }
            .onFailure { err ->
                loadError = err.message ?: "正文加载失败"
                isLoading = false
            }
    }

    fun loadCommentsFirstPage(mode: CommentSortMode, targetItem: BiliArticleItem = currentItem) {
        scope.launch {
            commentsLoading = true
            commentsError = null
            commentsPage = 1
            expandedSubs.clear()
            runCatching {
                biliApi.getArticleComments(
                    cvId = targetItem.effectiveCommentOid,
                    sortMode = mode,
                    page = 1,
                    replyType = targetItem.effectiveCommentType,
                )
            }.onSuccess { res ->
                comments = res.comments
                if (res.totalCount > 0L) commentsTotal = res.totalCount
                commentsHasMore = res.hasMore
            }.onFailure { err ->
                commentsError = err.message ?: "评论加载失败"
            }
            commentsLoading = false
        }
    }

    val resolvedCommentOid = currentItem.effectiveCommentOid
    val resolvedCommentType = currentItem.effectiveCommentType
    val waitingForOpusCommentMeta = currentItem.isDynamic && currentItem.commentOid <= 0L && detail == null && loadError == null

    LaunchedEffect(article.id, resolvedCommentOid, resolvedCommentType, waitingForOpusCommentMeta, commentSort) {
        if (!waitingForOpusCommentMeta) {
            loadCommentsFirstPage(commentSort, currentItem)
        }
    }

    val isOnCommentsPage by remember(pagerState) {
        derivedStateOf { pagerState.currentPage == 1 }
    }

    fun switchToContentPage() {
        scope.launch {
            if (pagerState.currentPage != 0) {
                pagerState.animateScrollToPage(0)
            } else {
                runCatching { listState.animateScrollToItem(0) }
            }
        }
    }

    fun switchToCommentsPage() {
        scope.launch {
            if (pagerState.currentPage != 1) {
                pagerState.animateScrollToPage(1)
            } else {
                runCatching { commentsPageListState.animateScrollToItem(0) }
            }
        }
    }

    fun expandSubRepliesFor(comment: BiliComment) {
        if (loadingSubRpids[comment.rpid] == true) return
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
            return
        }
        loadingSubRpids[comment.rpid] = true
        scope.launch {
            val pageToFetch = existing?.nextPage ?: 1
            runCatching {
                biliApi.getSubReplies(
                    aid = currentItem.effectiveCommentOid,
                    rootRpid = comment.rpid,
                    page = pageToFetch,
                    replyType = currentItem.effectiveCommentType,
                )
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
    }

    fun loadMoreCommentsPage() {
        if (commentsLoadingMore || !commentsHasMore) return
        scope.launch {
            commentsLoadingMore = true
            val nextPage = commentsPage + 1
            runCatching {
                biliApi.getArticleComments(
                    cvId = currentItem.effectiveCommentOid,
                    sortMode = commentSort,
                    page = nextPage,
                    replyType = currentItem.effectiveCommentType,
                )
            }.onSuccess { res ->
                commentsPage = nextPage
                commentsHasMore = res.hasMore
                val existingIds = comments.map { it.rpid }.toSet()
                comments = comments + res.comments.filterNot { it.rpid in existingIds }
            }
            commentsLoadingMore = false
        }
    }

    fun toggleArticleLike() {
        if (isLikingArticle) return
        val prev = currentItem
        val nextLiked = !prev.isLiked
        val nextCount = (prev.likeCount + if (nextLiked) 1L else -1L).coerceAtLeast(0L)
        val optimistic = prev.copy(isLiked = nextLiked, likeCount = nextCount)
        currentItem = optimistic
        onArticleUpdated(optimistic)
        isLikingArticle = true
        scope.launch {
            val likeRes = if (prev.isDynamic) {
                biliApi.toggleDynamicLike(dynamicId = prev.dynamicId, like = nextLiked)
            } else {
                biliApi.toggleArticleLike(cvId = prev.id, like = nextLiked)
            }
            likeRes
                .onSuccess {
                    if (nextLiked) {
                        aiMusicService.recommendationEngine.recordBehavior(
                            type = RecContentType.ARTICLE,
                            contentId = prev.canonicalRecId,
                            behavior = RecBehaviorType.LIKE,
                            title = prev.title,
                            authorMid = prev.authorMid,
                            category = prev.categoryName,
                            secondaryId = prev.secondaryRecId,
                            coverUrl = prev.coverUrl,
                            tags = prev.tags,
                        )
                    }
                    Toast.makeText(
                        context,
                        if (nextLiked) "已点赞并同步至 B 站" else "已取消点赞",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                .onFailure { err ->
                    currentItem = prev
                    onArticleUpdated(prev)
                    Toast.makeText(context, err.message ?: "点赞失败", Toast.LENGTH_SHORT).show()
                }
            isLikingArticle = false
        }
    }

    fun toggleArticleFavorite() {
        if (isFavoritingArticle) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val prev = currentItem
        val nextFav = !prev.isFavorited
        val nextCount = (prev.favoriteCount + if (nextFav) 1L else -1L).coerceAtLeast(0L)
        val optimistic = prev.copy(isFavorited = nextFav, favoriteCount = nextCount)
        currentItem = optimistic
        onArticleUpdated(optimistic)
        isFavoritingArticle = true
        scope.launch {
            val favRes = if (prev.isDynamic) {
                biliApi.toggleDynamicFavorite(dynamicId = prev.dynamicId, favorite = nextFav)
            } else {
                biliApi.toggleArticleFavorite(cvId = prev.id, favorite = nextFav)
            }
            favRes
                .onSuccess {
                    if (nextFav) {
                        aiMusicService.recommendationEngine.recordBehavior(
                            type = RecContentType.ARTICLE,
                            contentId = prev.canonicalRecId,
                            behavior = RecBehaviorType.FAVORITE,
                            title = prev.title,
                            authorMid = prev.authorMid,
                            category = prev.categoryName,
                            secondaryId = prev.secondaryRecId,
                            coverUrl = prev.coverUrl,
                            tags = prev.tags,
                        )
                    }
                    Toast.makeText(
                        context,
                        if (nextFav) "已收藏并同步至 B 站图文收藏夹" else "已取消 B 站图文收藏",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                .onFailure { err ->
                    currentItem = prev
                    onArticleUpdated(prev)
                    Toast.makeText(context, err.message ?: "同步 B 站收藏失败", Toast.LENGTH_SHORT).show()
                }
            isFavoritingArticle = false
        }
    }

    fun toggleFollowAuthor() {
        if (isFollowingAuthor || currentItem.authorMid <= 0L) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val prev = currentItem
        val nextFollowed = !prev.isAuthorFollowed
        val optimistic = prev.copy(isAuthorFollowed = nextFollowed)
        currentItem = optimistic
        onArticleUpdated(optimistic)
        isFollowingAuthor = true
        scope.launch {
            biliApi.toggleFollowUser(mid = prev.authorMid, follow = nextFollowed)
                .onSuccess {
                    Toast.makeText(
                        context,
                        if (nextFollowed) "已关注 ${prev.authorName.ifBlank { "作者" }} 并同步至 B 站" else "已取消关注",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                .onFailure { err ->
                    currentItem = prev
                    onArticleUpdated(prev)
                    Toast.makeText(context, err.message ?: "关注失败", Toast.LENGTH_SHORT).show()
                }
            isFollowingAuthor = false
        }
    }

    fun toggleCommentLike(target: BiliComment) {
        if (likingRpids[target.rpid] == true) return
        val prevState = likedOverrides[target.rpid] ?: (target.isLiked to target.likeCount)
        val nextLiked = !prevState.first
        val nextCount = (prevState.second + if (nextLiked) 1L else -1L).coerceAtLeast(0L)
        likedOverrides[target.rpid] = nextLiked to nextCount
        likingRpids[target.rpid] = true
        scope.launch {
            biliApi.toggleCommentLike(
                oid = currentItem.effectiveCommentOid,
                rpid = target.rpid,
                like = nextLiked,
                replyType = currentItem.effectiveCommentType,
            ).onFailure { err ->
                likedOverrides[target.rpid] = prevState
                Toast.makeText(context, err.message ?: "点赞失败", Toast.LENGTH_SHORT).show()
            }
            likingRpids[target.rpid] = false
        }
    }

    fun submitArticleComment(uploadedPictures: List<UploadedBiliImage>) {
        val text = commentDraft.trim()
        if ((text.isBlank() && uploadedPictures.isEmpty()) || isPostingComment) return
        isPostingComment = true
        val targetReply = replyTargetComment
        val finalMessage = if (
            targetReply != null &&
            targetReply.isSubReply &&
            text.isNotBlank() &&
            !text.startsWith("回复 @")
        ) {
            "回复 @${targetReply.parentComment.userName} :$text"
        } else {
            text
        }
        scope.launch {
            biliApi.postComment(
                oid = currentItem.effectiveCommentOid,
                message = finalMessage,
                replyType = currentItem.effectiveCommentType,
                rootRpid = targetReply?.rootComment?.rpid ?: 0L,
                parentRpid = targetReply?.parentComment?.rpid ?: 0L,
                pictures = uploadedPictures,
            )
                .onSuccess { posted ->
                    commentDraft = ""
                    showCommentComposer = false
                    replyTargetComment = null
                    commentsTotal += 1L
                    val updatedItem = currentItem.copy(replyCount = (currentItem.replyCount + 1L).coerceAtLeast(commentsTotal))
                    currentItem = updatedItem
                    onArticleUpdated(updatedItem)
                    if (targetReply == null) {
                        if (posted != null) {
                            comments = listOf(posted) + comments.filterNot { it.rpid == posted.rpid }
                        } else {
                            loadCommentsFirstPage(CommentSortMode.LATEST)
                            commentSort = CommentSortMode.LATEST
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
                    switchToCommentsPage()
                }
                .onFailure { err ->
                    Toast.makeText(context, err.message ?: "发表评论失败", Toast.LENGTH_SHORT).show()
                }
            isPostingComment = false
        }
    }

    val displayItem = currentItem
    var hiddenBanner by remember(displayItem.id, displayItem.coverUrl) { mutableStateOf(false) }
    val coverModel = remember(displayItem.coverUrl, context) {
        coil.request.ImageRequest.Builder(context).data(displayItem.coverUrl).allowHardware(false).build()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.feedPageBg)
            .statusBarsPadding(),
    ) {
        // Top App Bar: Back (left) + Spacious Centered 「正文 | 评论」 Tabs + Bilibili Little-TV Capsule (right)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(38.dp)
                    .pressableScale()
                    .clip(CircleShape)
                    .background(palette.bgElevated)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBack()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回专栏列表",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(19.dp),
                )
            }

            // Generously spaced centered 「正文 | 评论」 tabs synced with 2-page HorizontalPager
            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                ReaderTopTabItem(
                    label = "正文",
                    selected = !isOnCommentsPage,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        switchToContentPage()
                    },
                )
                ReaderTopTabItem(
                    label = "评论",
                    selected = isOnCommentsPage,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        switchToCommentsPage()
                    },
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(36.dp)
                    .pressableScale()
                    .clip(RoundedCornerShape(50))
                    .background(palette.bgElevated)
                    .border(
                        width = 0.7.dp,
                        color = if (palette.isDark) palette.divider else Color(0x14111216),
                        shape = RoundedCornerShape(50),
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        when {
                            displayItem.isAcFunArticle -> openAcFunArticle(context, displayItem.id)
                            displayItem.isDynamic -> openBilibiliDynamic(context, displayItem.dynamicId)
                            else -> openBilibiliArticle(context, displayItem.id)
                        }
                    }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.5.dp),
            ) {
                BilibiliTvIcon(
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (displayItem.isAcFunArticle) "A站原文" else "小电视",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    letterSpacing = 0.15.sp,
                    maxLines = 1,
                )
            }
        }

        HorizontalDivider(color = palette.divider, thickness = 0.6.dp)

        // Shared comments section builder used on BOTH Page 0 (inline below body) and Page 1 (dedicated right-side Comments page!)
        fun LazyListScope.renderArticleCommentsSection(
            keyPrefix: String,
            showTopDivider: Boolean,
        ) {
            item(key = "${keyPrefix}comments_header") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (showTopDivider) {
                        Spacer(Modifier.height(6.dp))
                        HorizontalDivider(
                            color = if (palette.isDark) palette.divider else Color(0xFFF1F3F6),
                            thickness = 6.dp,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    HeyboxCommentsHeaderRow(
                        totalCount = commentsTotal,
                        sortMode = commentSort,
                        onToggleSort = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            commentSort = if (commentSort == CommentSortMode.HOT) CommentSortMode.LATEST else CommentSortMode.HOT
                        },
                    )
                    HorizontalDivider(
                        color = if (palette.isDark) palette.divider else Color(0xFFF1F3F6),
                        thickness = 0.8.dp,
                    )
                }
            }

            when {
                commentsLoading -> {
                    item(key = "${keyPrefix}comments_loading") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            WhiteCardRefreshLoader(badgeSize = 30.dp, iconSize = 17.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "正在加载 B 站专栏评论…",
                                fontSize = 11.5.sp,
                                color = palette.textSecondary,
                            )
                        }
                    }
                }
                commentsError != null && comments.isEmpty() -> {
                    item(key = "${keyPrefix}comments_error") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = commentsError.orEmpty(),
                                fontSize = 11.5.sp,
                                color = palette.textSecondary,
                            )
                            TextButton(onClick = { loadCommentsFirstPage(commentSort) }) {
                                Text("点击重试", fontSize = 12.sp, color = palette.accent)
                            }
                        }
                    }
                }
                comments.isEmpty() -> {
                    item(key = "${keyPrefix}comments_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "暂无专栏评论",
                                fontSize = 11.5.sp,
                                color = palette.textMuted,
                            )
                        }
                    }
                }
                else -> {
                    items(comments, key = { "${keyPrefix}c_${it.rpid}" }) { comment ->
                        CommentCard(
                            comment = comment,
                            expansionState = expandedSubs[comment.rpid],
                            isLoadingReplies = loadingSubRpids[comment.rpid] == true,
                            canSeekTimestamp = false,
                            likedOverrides = likedOverrides,
                            emoteMap = emoteMap,
                            onToggleCommentLike = { target -> toggleCommentLike(target) },
                            onReplyClick = { target ->
                                replyTargetComment = target
                                showCommentComposer = true
                            },
                            onPreviewImage = { urls, idx ->
                                previewGallery = ImageGalleryState(urls = urls, initialIndex = idx)
                            },
                            onSeekToMs = {},
                            onExpandMoreReplies = { expandSubRepliesFor(comment) },
                            onCollapseReplies = { expandedSubs.remove(comment.rpid) },
                        )
                    }

                    if (commentsHasMore) {
                        item(key = "${keyPrefix}comments_load_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (commentsLoadingMore) {
                                    WhiteCardRefreshLoader(badgeSize = 30.dp, iconSize = 17.dp)
                                } else {
                                    TextButton(onClick = { loadMoreCommentsPage() }) {
                                        Text("加载更多评论", fontSize = 12.sp, color = palette.accent, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    } else {
                        item(key = "${keyPrefix}comments_no_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "暂无更多内容",
                                    fontSize = 11.sp,
                                    color = palette.textMuted.copy(alpha = 0.75f),
                                )
                            }
                        }
                    }
                }
            }
        }

        // True 2-page HorizontalPager:
        // Page 0 = Article Body + Inline Comments (even while scrolled in inline comments, swiping right slides to Page 1!)
        // Page 1 = Dedicated Full-Screen Comments Page synced with identical live comment data!
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) { page ->
            if (page == 0) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 18.dp,
                        end = 18.dp,
                        top = 16.dp,
                        bottom = 26.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
            // 1. Title
            item(key = "title") {
                Text(
                    text = displayItem.title,
                    fontSize = 18.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    letterSpacing = (-0.2).sp,
                )
            }

            // 2. Author (tap avatar/name -> Author Profile) & Follow Button (synced to Bilibili)
            item(key = "author_bar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = displayItem.authorMid > 0L) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenAuthorProfile(displayItem.authorMid)
                            }
                            .padding(end = 8.dp, top = 2.dp, bottom = 2.dp),
                    ) {
                        BiliAuthorAvatarWithFrame(
                            avatarUrl = postFace(displayItem),
                            pendantUrl = displayItem.authorPendantUrl,
                            officialType = displayItem.authorOfficialType,
                            fallbackInitial = displayItem.authorName.take(1).ifBlank { "B" },
                            avatarSize = 34.dp,
                        )
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = displayItem.authorName.ifBlank { "B站专栏作者" },
                                    fontSize = 13.8.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (displayItem.authorLevel > 0) {
                                    BiliLevelBadge(level = displayItem.authorLevel)
                                }
                            }
                            val dateStr = formatArticleDate(displayItem.publishTimeSec)
                            val metaSub = buildList {
                                add(if (displayItem.isDynamic) "空间动态" else "cv${displayItem.id}")
                                if (dateStr.isNotBlank()) add(dateStr)
                                if (displayItem.viewCount > 0L) {
                                    add("${Formatters.formatPlayCount(displayItem.viewCount)}阅读")
                                }
                            }.joinToString(" · ")
                            Text(
                                text = metaSub,
                                fontSize = 11.sp,
                                color = palette.textMuted,
                            )
                        }
                    }

                    if (displayItem.authorMid > 0L) {
                        val followed = displayItem.isAuthorFollowed
                        Box(
                            modifier = Modifier
                                .pressableScale()
                                .clip(RoundedCornerShape(50))
                                .background(if (followed) palette.bgElevated else palette.accentFill)
                                .border(
                                    width = if (followed) 0.7.dp else 0.dp,
                                    color = if (followed) palette.divider else Color.Transparent,
                                    shape = RoundedCornerShape(50),
                                )
                                .clickable(enabled = !isFollowingAuthor) { toggleFollowAuthor() }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (followed) "已关注" else "+ 关注",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (followed) palette.textSecondary else palette.onAccentFill,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // 3. Article Body Blocks (DeepSeek summary callout removed for cleaner reading)
            if (isLoading) {
                item(key = "loading") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        WhiteCardRefreshLoader(badgeSize = 40.dp, iconSize = 22.dp)
                        Text(
                            text = "正在加载专栏正文与高清配图…",
                            fontSize = 13.sp,
                            color = palette.textSecondary,
                        )
                    }
                }
            } else if (loadError != null && detail == null) {
                item(key = "error") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.bgElevated)
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = loadError ?: "专栏正文暂时无法加载",
                            fontSize = 13.5.sp,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier
                                    .pressableScale()
                                    .clip(RoundedCornerShape(50))
                                    .background(palette.bgSurface)
                                    .border(0.7.dp, palette.divider, RoundedCornerShape(50))
                                    .clickable { retryTick++ }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = "重试",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .pressableScale()
                                    .clip(RoundedCornerShape(50))
                                    .background(palette.accentFill)
                                    .clickable {
                                        if (displayItem.isAcFunArticle) openAcFunArticle(context, displayItem.id)
                                        else openBilibiliArticle(context, displayItem.id)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = if (displayItem.isAcFunArticle) "去 A 站阅读" else "去 B 站阅读",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.onAccentFill,
                                )
                            }
                        }
                    }
                }
            } else {
                val blocks = detail?.blocks.orEmpty()
                val firstImageInBlocks = blocks.filterIsInstance<BiliArticleBlock.Image>().firstOrNull()?.url
                val isAutoHeroCover = !displayItem.isDynamic &&
                    com.bilipure.music.core.posts.SocialPostClassifier.isAutoGeneratedBannerUrl(displayItem.coverUrl)
                if (!hiddenBanner && !isAutoHeroCover && displayItem.coverUrl.isNotBlank() && firstImageInBlocks != displayItem.coverUrl) {
                    item(key = "hero_cover") {
                        AsyncImage(
                            model = coverModel,
                            onSuccess = { state ->
                                if (!displayItem.isDynamic && isTextBanner(state.result.drawable)) hiddenBanner = true
                            },
                            contentDescription = displayItem.title,
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.bgElevated)
                                .clickable {
                                val allImgs = detail?.originImages?.takeIf { it.isNotEmpty() }
                                    ?: displayItem.imageUrls.takeIf { it.isNotEmpty() }
                                    ?: listOf(displayItem.coverUrl)
                                val idx = allImgs.indexOf(displayItem.coverUrl).coerceAtLeast(0)
                                previewGallery = ImageGalleryState(urls = allImgs, initialIndex = idx)
                            },
                        )
                    }
                }

                itemsIndexed(blocks, key = { idx, _ -> "blk_$idx" }) { _, block ->
                    when (block) {
                        is BiliArticleBlock.Heading -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, bottom = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(15.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(palette.accent),
                                )
                                Text(
                                    text = block.text,
                                    fontSize = 15.5.sp,
                                    lineHeight = 21.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary,
                                )
                            }
                        }

                        is BiliArticleBlock.Paragraph -> {
                            Text(
                                text = block.text,
                                fontSize = 13.8.sp,
                                lineHeight = 21.5.sp,
                                letterSpacing = 0.15.sp,
                                color = palette.textPrimary.copy(alpha = 0.92f),
                            )
                        }

                        is BiliArticleBlock.Quote -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.bgElevated)
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(19.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(palette.accent.copy(alpha = 0.7f)),
                                )
                                Text(
                                    text = block.text,
                                    fontSize = 12.8.sp,
                                    lineHeight = 19.5.sp,
                                    color = palette.textSecondary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        is BiliArticleBlock.Image -> {
                            val isAutoBannerBlock = !displayItem.isDynamic &&
                                com.bilipure.music.core.posts.SocialPostClassifier.isAutoGeneratedBannerUrl(block.url)
                            val checkCover = !displayItem.isDynamic && block.url == displayItem.coverUrl && block.caption.isBlank()
                            if (!isAutoBannerBlock && !(checkCover && hiddenBanner)) Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                AsyncImage(
                                    model = if (checkCover) coverModel else block.url,
                                    onSuccess = { state ->
                                        if (checkCover && isTextBanner(state.result.drawable)) hiddenBanner = true
                                    },
                                    contentDescription = block.caption.ifBlank { null },
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.bgElevated)
                                        .clickable {
                                        val allImgs = detail?.originImages?.filterNot { hiddenBanner && it == displayItem.coverUrl }?.takeIf { it.isNotEmpty() }
                                            ?: listOf(block.url)
                                        val idx = allImgs.indexOf(block.url).coerceAtLeast(0)
                                        previewGallery = ImageGalleryState(urls = allImgs, initialIndex = idx)
                                    },
                                )
                                if (block.caption.isNotBlank()) {
                                    Text(
                                        text = block.caption,
                                        fontSize = 11.sp,
                                        color = palette.textMuted,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }

                        BiliArticleBlock.Divider -> {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 6.dp, horizontal = 32.dp),
                                color = palette.divider,
                                thickness = 0.8.dp,
                            )
                        }
                    }
                }
            }

            // 5. Post Footer: Related Search Bar + Topic Tags + Publish Time · IP Location · Original (Heybox style!)
            if (relatedSearchQuery.isNotBlank()) {
                item(key = "related_search_bar") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // 🔍 相关搜索·xxx   去搜索 >
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pressableScale(pressedScale = 0.985f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.bgElevated)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSearchRelated(relatedSearchQuery)
                                }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = palette.textPrimary,
                                modifier = Modifier.size(17.dp),
                            )
                            Text(
                                text = "相关搜索·$relatedSearchQuery",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(1.dp),
                            ) {
                                Text(
                                    text = "去搜索",
                                    fontSize = 12.sp,
                                    color = palette.textMuted,
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "去搜索",
                                    tint = palette.textMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }

                        // Clickable # Topic Tags row (matching screenshot `# 盒友日常  # 大学`)
                        val footerTags = buildList {
                            displayItem.tags.forEach { if (it.isNotBlank()) add(it) }
                            if (isEmpty() && displayItem.categoryName.isNotBlank()) add(displayItem.categoryName)
                            if (displayItem.aiTag.isNotBlank() && displayItem.aiTag !in this) add(displayItem.aiTag)
                        }.take(4)
                        if (footerTags.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                footerTags.forEach { tag ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (palette.isDark) palette.bgElevated else Color(0xFFEEF4FA))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSearchRelated(tag)
                                            }
                                            .padding(horizontal = 9.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = "# $tag",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (palette.isDark) palette.accentSecondary else Color(0xFF2563A8),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }

                        // Publish Time · IP Location · Original (matching screenshot `11小时前·上海  原创`)
                        val relTime = formatRelativePublishTime(displayItem.publishTimeSec)
                        val timeAndIp = buildString {
                            if (relTime.isNotBlank()) append(relTime)
                            if (displayItem.ipLocation.isNotBlank()) {
                                if (isNotEmpty()) append("·")
                                append(displayItem.ipLocation)
                            }
                        }
                        if (timeAndIp.isNotBlank() || displayItem.isOriginal) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (timeAndIp.isNotBlank()) {
                                    Text(
                                        text = timeAndIp,
                                        fontSize = 12.sp,
                                        color = palette.textMuted,
                                    )
                                }
                                if (displayItem.isOriginal) {
                                    Text(
                                        text = "原创",
                                        fontSize = 12.sp,
                                        color = palette.textMuted.copy(alpha = 0.78f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 6 & 7. Inline Heybox-style Comments Section below body
            renderArticleCommentsSection(keyPrefix = "body_", showTopDivider = true)
        }
            } else {
                // Page 1: Dedicated Full-Screen Comments Page on the right side
                LazyColumn(
                    state = commentsPageListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 18.dp,
                        end = 18.dp,
                        top = 10.dp,
                        bottom = 26.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    renderArticleCommentsSection(keyPrefix = "tab_", showTopDivider = false)
                }
            }
        }

        // Sticky Bottom Bar (Heybox Fig 1): Comment input box + Like + Favorite + Direct-to-Comments
        HorizontalDivider(color = palette.divider, thickness = 0.6.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (palette.isDark) palette.bgSurface else Color.White)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Comment input trigger ("来说点什么吧!")
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.bgElevated)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        replyTargetComment = null
                        showCommentComposer = true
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

            // Like (with energetic Bilibili starburst + rolling count, synced to Bilibili)
            Column(
                modifier = Modifier
                    .clickable(
                        enabled = !isLikingArticle,
                        interactionSource = null,
                        indication = null,
                    ) { toggleArticleLike() }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(
                    modifier = Modifier.size(22.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BiliLikeBurstIcon(
                        liked = displayItem.isLiked,
                        activeIcon = Icons.Rounded.ThumbUp,
                        inactiveIcon = Icons.Outlined.ThumbUp,
                        activeTint = palette.accent,
                        inactiveTint = palette.textSecondary,
                        contentDescription = "点赞",
                        iconSize = 20.dp,
                        itemKey = displayItem.id,
                        tiltDegrees = -20f,
                    )
                }
                Box(
                    modifier = Modifier.height(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedLikeCountText(
                        count = displayItem.likeCount,
                        displayText = if (displayItem.likeCount > 0L) {
                            Formatters.formatPlayCount(displayItem.likeCount).ifBlank { displayItem.likeCount.toString() }
                        } else {
                            "点赞"
                        },
                        fontSize = 10.5.sp,
                        fontWeight = if (displayItem.isLiked) FontWeight.Bold else FontWeight.Medium,
                        color = if (displayItem.isLiked) palette.accent else palette.textSecondary,
                    )
                }
            }

            // Favorite (synced directly to Bilibili column favorites)
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !isFavoritingArticle) { toggleArticleFavorite() }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(
                    modifier = Modifier.size(22.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (displayItem.isFavorited) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = "收藏并同步B站",
                        tint = if (displayItem.isFavorited) palette.accent else palette.textSecondary,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Box(
                    modifier = Modifier.height(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (displayItem.isFavorited) {
                            if (displayItem.favoriteCount > 0L) {
                                Formatters.formatPlayCount(displayItem.favoriteCount).ifBlank { "已收藏" }
                            } else {
                                "已收藏"
                            }
                        } else {
                            "收藏"
                        },
                        fontSize = 10.5.sp,
                        fontWeight = if (displayItem.isFavorited) FontWeight.Bold else FontWeight.Medium,
                        color = if (displayItem.isFavorited) palette.accent else palette.textSecondary,
                        maxLines = 1,
                        style = TextStyle(
                            fontFeatureSettings = "tnum",
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                    )
                }
            }

            // Direct Switch to Comments Page (with live reply count)
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (isOnCommentsPage) switchToContentPage() else switchToCommentsPage()
                    }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(
                    modifier = Modifier.size(22.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChatBubble,
                        contentDescription = "直达评论区",
                        tint = if (isOnCommentsPage) palette.accent else palette.textSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Box(
                    modifier = Modifier.height(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (commentsTotal > 0L) {
                            Formatters.formatPlayCount(commentsTotal).ifBlank { commentsTotal.toString() }
                        } else {
                            "评论"
                        },
                        fontSize = 10.5.sp,
                        fontWeight = if (isOnCommentsPage) FontWeight.Bold else FontWeight.Medium,
                        color = if (isOnCommentsPage) palette.accent else palette.textSecondary,
                        maxLines = 1,
                        style = TextStyle(
                            fontFeatureSettings = "tnum",
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                    )
                }
            }
        }
    }

    // Comment Composer Modal Bottom Sheet (Heybox style with Bilibili Default Emotes + Image Upload!)
    if (showCommentComposer) {
        BiliCommentComposerSheet(
            api = biliApi,
            placeholder = if (replyTargetComment != null) {
                "回复 @${replyTargetComment!!.parentComment.userName}..."
            } else {
                "来说点什么吧!"
            },
            draft = commentDraft,
            isPosting = isPostingComment,
            onDraftChange = { commentDraft = it },
            onSubmit = { pics -> submitArticleComment(pics) },
            onDismiss = {
                if (!isPostingComment) {
                    showCommentComposer = false
                    replyTargetComment = null
                }
            },
        )
    }

    // Full-Screen Swipeable Image Gallery Lightbox
    previewGallery?.let { gallery ->
        ImageGalleryLightboxDialog(
            urls = gallery.urls,
            initialIndex = gallery.initialIndex,
            onDismiss = { previewGallery = null },
        )
    }
}

@Composable
private fun ReaderTopTabItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) palette.textPrimary else palette.textMuted,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .width(22.dp)
                .height(2.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (selected) palette.accent else Color.Transparent),
        )
    }
}

private fun formatRelativePublishTime(publishSec: Long): String {
    if (publishSec <= 0L) return ""
    val nowSec = System.currentTimeMillis() / 1000L
    val diff = (nowSec - publishSec).coerceAtLeast(0L)
    return when {
        diff < 60L -> "刚刚"
        diff < 3600L -> "${diff / 60L}分钟前"
        diff < 86_400L -> "${diff / 3600L}小时前"
        diff < 30L * 86_400L -> "${diff / 86_400L}天前"
        diff < 365L * 86_400L -> "${(diff / (30L * 86_400L)).coerceIn(1L, 11L)}个月前"
        else -> "${diff / (365L * 86_400L)}年前"
    }
}

private fun extractLocalRelatedSearchQuery(title: String, categoryName: String): String {
    val cleaned = title
        .replace(Regex("[【\\[（(][^】\\]）)]{1,8}[】\\]）)]"), " ")
        .replace(Regex("[！？!?。，,、；;：:\"'“”‘’《》…~—\\-]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
    val picked = cleaned.split(" ").firstOrNull { it.length >= 4 } ?: cleaned
    return picked.take(14).ifBlank { categoryName.ifBlank { "B站专栏" } }
}

internal fun openBilibiliDynamic(context: Context, dynamicId: String) {
    if (dynamicId.isBlank()) {
        Toast.makeText(context, "暂无动态链接", Toast.LENGTH_SHORT).show()
        return
    }
    val appUri = "bilibili://opus/detail/$dynamicId"
    val webUri = "https://t.bilibili.com/$dynamicId"
    val opened = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(appUri)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        true
    }.getOrDefault(false)
    if (!opened) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(webUri)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }.onFailure {
            Toast.makeText(context, "未找到可打开 B 站动态的应用", Toast.LENGTH_SHORT).show()
        }
    }
}

/**
 * Opens the original Bilibili graphic column directly in the Bilibili Android App
 * (`bilibili://article/<cvid>`), falling back cleanly to browser (`https://www.bilibili.com/read/cv<cvid>`).
 */
internal fun openBilibiliArticle(context: Context, cvId: Long) {
    if (cvId <= 0L) {
        Toast.makeText(context, "暂无专栏链接", Toast.LENGTH_SHORT).show()
        return
    }
    val appUri = "bilibili://article/$cvId"
    val webUri = "https://www.bilibili.com/read/cv$cvId"

    val opened = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(appUri)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        true
    }.getOrDefault(false)

    if (!opened) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(webUri)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }.onFailure {
            Toast.makeText(context, "未找到可打开 B 站专栏的应用", Toast.LENGTH_SHORT).show()
        }
    }
}

internal fun openAcFunArticle(context: Context, acId: Long) {
    if (acId <= 0L) {
        Toast.makeText(context, "暂无文章链接", Toast.LENGTH_SHORT).show()
        return
    }
    val webUri = "https://www.acfun.cn/a/ac$acId"
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(webUri)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }.onFailure {
        Toast.makeText(context, "未找到可打开 A 站文章的应用", Toast.LENGTH_SHORT).show()
    }
}
