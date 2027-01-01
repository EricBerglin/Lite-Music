package com.bilipure.music.core.posts

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.Immutable
import coil.Coil
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import coil.size.Size
import com.bilipure.music.BiliPureApp
import com.bilipure.music.core.feed.BiliCreatorPool
import com.bilipure.music.core.feed.FeedItem
import com.bilipure.music.core.recommend.ContentSimilarity
import com.bilipure.music.core.recommend.RecBehaviorType
import com.bilipure.music.core.recommend.RecContentType
import com.bilipure.music.core.recommend.RecommendationConfig
import com.bilipure.music.core.recommendation.RecommendationProfileStore
import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.BiliArticleItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@Immutable
data class SocialPostUiState(
    val mode: SocialPostMode = SocialPostMode.ForYou,
    val filter: PostContentFilter = PostContentFilter.ALL,
    val items: List<PostFeedItem> = emptyList(),
    val pendingTopCount: Int = 0,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val isBiliLoggedIn: Boolean = false,
    val errorMessage: String? = null,
    val sourceStatusHint: String = "",
    val algorithmConfig: SocialPostAlgorithmConfig = SocialPostAlgorithmConfig(),
)

/**
 * Independent state & orchestration controller for the 2nd-floor (二楼) X-style Social Posts tab.
 *
 * Round 3 Guarantees:
 * - Hard 4-tier content admission (C-tier spam/lottery never enters ForYou or anti-blank fallback).
 * - Strict per-account isolation via [AccountCreatorPreferenceStore] + [PostExposureLedger] + seq/owner double-check.
 * - Explicit [PostLoadPurpose] threaded end-to-end: background prewarm, lookahead prefetch, and reserve refills
 *   produce ZERO external AI calls; opt-in AI calibrates upcoming buffered items asynchronously without blocking first paint.
 * - Channel-driven count-based progressive first paint: empty/failed/filtered-out sources never consume early paint.
 * - Non-blocking followings refresh on ForYou + clean replacement on refresh so unfollowed authors disappear from 「只看关注」.
 * - Persists page cursors + per-UP space offsets + per-topic offsets across cold starts.
 */
class SocialPostFeedController(
    private val app: BiliPureApp,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val requestSeq = AtomicInteger(0)

    private val _uiState = MutableStateFlow(
        SocialPostUiState(isBiliLoggedIn = app.cookieJar.isLoggedIn())
    )
    val uiState: StateFlow<SocialPostUiState> = _uiState.asStateFlow()

    // Account isolation
    @Volatile
    private var activeOwnerMid: Long = app.cookieJar.dedeUserId()
    @Volatile
    private var sharedRecEngineOwnerMid: Long = app.cookieJar.dedeUserId()

    // Per-source independent pagination & buffers for 「为你推荐」
    private class SourcePoolState {
        var page: Int = 1
        var dynamicOffset: String = ""
        var exhausted: Boolean = false
        var lastError: String? = null
        val buffer: MutableList<PostFeedItem> = mutableListOf()
    }

    private val featuredPool = SourcePoolState()
    private val dailyPool = SourcePoolState()
    private val dynamicsPool = SourcePoolState()
    private var topicRotationCursor: Int = 0
    private var refreshWaveCount: Int = 0

    // Strict 「只看关注」 state (supports 0..1000+ followings with UNKNOWN / PARTIAL / COMPLETE coverage)
    private var followingOffset: String = ""
    private var followingHistoryPage: Int = 0
    private var followingStreamExhausted: Boolean = false
    private var followingHistoryExhausted: Boolean = false
    private val followingAllItems = mutableListOf<PostFeedItem>()
    private val followingsRegistry = FollowingsRegistry()
    private var followingsSyncJob: Job? = null
    private val verifiedFollowedMids: Set<Long>
        get() = followingsRegistry.snapshot().mids

    // Off-screen HorizontalPager visibility guard: NEVER trigger external AI while Posts page is off-screen!
    @Volatile
    private var isPageCurrentlyVisible: Boolean = false

    // Per-topic independent pagination & buffers (with 1-page silent lookahead prefetch buffer)
    private class TopicFeedCache {
        var page: Int = 1
        var cursor: String = ""
        var hasMore: Boolean = true
        val rawItems: MutableList<PostFeedItem> = mutableListOf()
        val prefetchBuffer: MutableList<PostFeedItem> = mutableListOf()
    }

    private val topicCaches = ConcurrentHashMap<ArticleTopicTab, TopicFeedCache>()

    // Mode-level displayed list caches (scoped to activeOwnerMid)
    private val displayedForYouAll = mutableListOf<PostFeedItem>()
    private val pendingForYouBuffer = mutableListOf<PostFeedItem>()

    // Session-wide dedup ledger (account-isolated; NEVER wiped on pull-to-refresh!)
    private val sessionSeenStableIds = ConcurrentHashMap.newKeySet<String>()
    private val sessionSeenCanonicalIds = ConcurrentHashMap.newKeySet<String>()
    private val sessionSeenVideoBvids = ConcurrentHashMap.newKeySet<String>()
    private val sessionSeenArticleLongIds = ConcurrentHashMap.newKeySet<Long>()
    private val sessionSeenFingerprints = ArrayDeque<ContentSimilarity.ContentFingerprint>()
    private val sessionSeenMediaFingerprints = ConcurrentHashMap.newKeySet<String>()
    private val seenFpLock = Any()

    // Session exposure, Coil image warm dedup & local bookmark tracking (account-isolated)
    private val recentlyExposedMs = ConcurrentHashMap<String, Long>()
    private val localBookmarkedIds = ConcurrentHashMap.newKeySet<String>()
    private val warmedImageUrls = ConcurrentHashMap.newKeySet<String>()

    private var activeLoadJob: Job? = null
    private var avatarWarmJob: Job? = null
    private var prefetchNextPageJob: Job? = null
    private var aiCalibrationJob: Job? = null
    private val prefetchMutex = Mutex()
    private val bufferLock = Any()
    private val lastEmptyLoadMoreAtMs = AtomicLong(0L)

    private val exposureLedger = PostExposureLedger()
    private val accountPrefs = AccountCreatorPreferenceStore()
    @Volatile
    private var accountStateLoadedForMid: Long = Long.MIN_VALUE
    private val forYouRequests = PostRequestCoalescer()
    val diagnostics = PostFeedDiagnostics()
    private val aiCalibrator = PostAiCalibrator(
        isConfigured = { app.deepSeekClient.isConfigured() },
        isOnWifi = { isOnWifiNetwork() },
        invokeJson = { sys, usr, maxTokens -> app.deepSeekClient.chatJson(sys, usr, maxTokens) },
    )

    init {
        // Reactively sync Algorithm Studio changes into the 2nd-floor Posts recommendation config
        scope.launch {
            runCatching {
                RecommendationProfileStore.activeProfile.collect { profile ->
                    val mapped = SocialPostAlgorithmConfig.fromStudio(profile)
                    if (mapped != _uiState.value.algorithmConfig) {
                        _uiState.update { it.copy(algorithmConfig = mapped) }
                    }
                }
            }
        }
    }

    companion object {
        private const val MAX_SESSION_FINGERPRINTS = 400
        private const val MAX_WARMED_IMAGE_URLS = 400
        private const val FOR_YOU_PREFETCH_MIN_BUFFER = 22
        private const val FOR_YOU_FILTERED_PREFETCH_MIN = 12
        private const val LOAD_MORE_EMPTY_BACKOFF_MS = 2_500L
        private const val EARLY_PAINT_MIN_ITEMS = 3
        private const val EARLY_PAINT_TIMEOUT_MS = 950L
    }

    fun onPageVisibilityChanged(visible: Boolean) {
        isPageCurrentlyVisible = visible
        if (!visible) {
            aiCalibrationJob?.cancel()
        }
    }

    fun markAuthorUnfollowed(authorMid: Long) {
        followingsRegistry.markUnfollowed(activeOwnerMid, authorMid)
        followingAllItems.removeAll { it.author.mid == authorMid }
        if (_uiState.value.mode == SocialPostMode.Following) {
            _uiState.update { st -> st.copy(items = st.items.filterNot { it.author.mid == authorMid }) }
        }
    }

    fun markAuthorFollowed(authorMid: Long) {
        followingsRegistry.markFollowed(activeOwnerMid, authorMid)
    }

    fun followingsCoverage(): FollowingsCoverage = followingsRegistry.snapshot().coverage

    fun ensureInitialized(
        followedSeedMids: List<Long> = emptyList(),
        isBiliLoggedIn: Boolean = app.cookieJar.isLoggedIn(),
        isPageVisible: Boolean = true,
    ) {
        isPageCurrentlyVisible = isPageVisible
        aiCalibrator.ensureInitialized(app)
        val currentOwner = app.cookieJar.dedeUserId()
        val accountChanged = currentOwner != activeOwnerMid || isBiliLoggedIn != _uiState.value.isBiliLoggedIn
        val loadPurpose = if (isPageVisible) PostLoadPurpose.INITIAL_ACTIVE else PostLoadPurpose.BACKGROUND_PREWARM
        if (accountChanged) {
            onAccountChanged(currentOwner, isBiliLoggedIn, purpose = loadPurpose)
            if (followedSeedMids.isNotEmpty() && currentOwner > 0L) {
                followingsRegistry.mergeSeeds(currentOwner, followedSeedMids)
            }
            return
        }
        if (followedSeedMids.isNotEmpty() && currentOwner > 0L) {
            followingsRegistry.mergeSeeds(currentOwner, followedSeedMids)
        }
        syncAlgorithmStudio()
        // Load account-scoped persisted cooldowns, cursors, feedback, and personal preferences ONLY ONCE per account
        if (accountStateLoadedForMid != activeOwnerMid) {
            followingsRegistry.resetForAccount(activeOwnerMid)
            if (followedSeedMids.isNotEmpty() && activeOwnerMid > 0L) {
                followingsRegistry.mergeSeeds(activeOwnerMid, followedSeedMids)
            }
            app.preferences.switchArticleFeedbackAccount(activeOwnerMid)
            exposureLedger.load(app, activeOwnerMid)
            accountPrefs.load(app, activeOwnerMid)
            accountStateLoadedForMid = activeOwnerMid
            restorePersistedCursors()
        }
        if (_uiState.value.items.isEmpty() && !_uiState.value.isLoading) {
            refresh(forceNetwork = false, purpose = loadPurpose)
        }
    }

    private fun restorePersistedCursors() {
        val c = exposureLedger.persistedCursors
        synchronized(bufferLock) {
            if (featuredPool.page <= 1 && c.featuredPage > 1) featuredPool.page = c.featuredPage
            if (dailyPool.page <= 1 && c.dailyPage > 1) dailyPool.page = c.dailyPage
            if (dynamicsPool.page <= 1 && c.dynamicsPage > 1) dynamicsPool.page = c.dynamicsPage
            if (dynamicsPool.dynamicOffset.isBlank() && c.followingOffset.isNotBlank()) {
                dynamicsPool.dynamicOffset = c.followingOffset
            }
            if (topicRotationCursor == 0 && c.topicRotationCursor > 0) topicRotationCursor = c.topicRotationCursor
        }
        app.biliApi.importSocialPostOffsets(c.spaceOffsets, c.topicOffsets)
    }

    private fun persistCurrentCursors() {
        val (spaceOffs, topicOffs) = app.biliApi.exportSocialPostOffsets()
        val snap = synchronized(bufferLock) {
            PostExposureLedger.PersistedCursors(
                featuredPage = featuredPool.page,
                dailyPage = dailyPool.page,
                dynamicsPage = dynamicsPool.page,
                topicRotationCursor = topicRotationCursor,
                followingOffset = dynamicsPool.dynamicOffset,
                spaceOffsets = spaceOffs,
                topicOffsets = topicOffs,
            )
        }
        exposureLedger.updateCursors(snap)
        exposureLedger.save(app, activeOwnerMid)
    }

    fun isNetworkMetered(): Boolean = runCatching {
        val cm = app.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        cm?.isActiveNetworkMetered == true
    }.getOrDefault(false)

    /**
     * Real Wi-Fi transport detection (NOT simply `!isActiveNetworkMetered`, which can misclassify
     * unmetered cellular/VPN connections).
     */
    fun isOnWifiNetwork(): Boolean = runCatching {
        val cm = app.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@runCatching false
        val active = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(active) ?: return@runCatching false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }.getOrDefault(false)

    fun diagnosticsFor(stableId: String): PostFeedDiagnostics.ItemDiagnostics? =
        if (com.bilipure.music.BuildConfig.DEBUG) diagnostics.itemDiagnostics(stableId) else null

    fun aiStatusSummary(): String = aiCalibrator.statusSummary(_uiState.value.algorithmConfig)

    /**
     * Silently warms the 2nd-floor Social Posts feed while the user is browsing 2F Video or Live,
     * so swiping right to Page 2 (帖子) renders instantaneously with zero loading spinner.
     * Guaranteed ZERO external AI calls via [PostLoadPurpose.BACKGROUND_PREWARM].
     */
    fun prewarmInBackground(
        followedSeedMids: List<Long> = emptyList(),
        isBiliLoggedIn: Boolean = app.cookieJar.isLoggedIn(),
    ) {
        aiCalibrator.ensureInitialized(app)
        val currentOwner = app.cookieJar.dedeUserId()
        if (currentOwner != activeOwnerMid || isBiliLoggedIn != _uiState.value.isBiliLoggedIn) {
            onAccountChanged(currentOwner, isBiliLoggedIn, purpose = PostLoadPurpose.BACKGROUND_PREWARM)
            if (followedSeedMids.isNotEmpty() && currentOwner > 0L) {
                followingsRegistry.mergeSeeds(currentOwner, followedSeedMids)
            }
            return
        }
        if (accountStateLoadedForMid != activeOwnerMid) {
            followingsRegistry.resetForAccount(activeOwnerMid)
            app.preferences.switchArticleFeedbackAccount(activeOwnerMid)
            exposureLedger.load(app, activeOwnerMid)
            accountPrefs.load(app, activeOwnerMid)
            accountStateLoadedForMid = activeOwnerMid
            restorePersistedCursors()
        }
        if (followedSeedMids.isNotEmpty() && activeOwnerMid > 0L) {
            followingsRegistry.mergeSeeds(activeOwnerMid, followedSeedMids)
        }
        if (displayedForYouAll.isNotEmpty() || _uiState.value.isLoading || activeLoadJob?.isActive == true) {
            if (displayedForYouAll.isNotEmpty()) {
                scheduleNextPagePrefetchForYou(activeOwnerMid)
            }
            return
        }
        refresh(forceNetwork = false, purpose = PostLoadPurpose.BACKGROUND_PREWARM)
    }

    fun onAccountChanged(
        newOwnerMid: Long,
        loggedIn: Boolean,
        purpose: PostLoadPurpose = PostLoadPurpose.MANUAL_REFRESH,
    ) {
        activeLoadJob?.cancel()
        avatarWarmJob?.cancel()
        prefetchNextPageJob?.cancel()
        aiCalibrationJob?.cancel()
        followingsSyncJob?.cancel()
        requestSeq.incrementAndGet()
        activeOwnerMid = newOwnerMid

        // Wipe ALL account-scoped state to guarantee zero cross-account leakage
        followingsRegistry.resetForAccount(newOwnerMid)
        app.preferences.switchArticleFeedbackAccount(newOwnerMid)
        followingOffset = ""
        followingHistoryPage = 0
        followingStreamExhausted = false
        followingHistoryExhausted = false
        followingAllItems.clear()
        synchronized(bufferLock) {
            featuredPool.reset()
            dailyPool.reset()
            dynamicsPool.reset()
            topicCaches.clear()
            refreshWaveCount = 0
        }
        displayedForYouAll.clear()
        pendingForYouBuffer.clear()
        sessionSeenStableIds.clear()
        sessionSeenCanonicalIds.clear()
        sessionSeenVideoBvids.clear()
        sessionSeenArticleLongIds.clear()
        synchronized(seenFpLock) { sessionSeenFingerprints.clear() }
        sessionSeenMediaFingerprints.clear()
        recentlyExposedMs.clear()
        localBookmarkedIds.clear()
        warmedImageUrls.clear()
        lastEmptyLoadMoreAtMs.set(0L)

        // Load isolated ledger & personal preferences for the new account
        app.biliApi.resetSocialPostCursors()
        exposureLedger.load(app, newOwnerMid)
        accountPrefs.load(app, newOwnerMid)
        accountStateLoadedForMid = newOwnerMid
        restorePersistedCursors()
        forYouRequests.resetStats()
        diagnostics.clear()
        // Clear ONLY in-memory score cache; persisted daily AI budget MUST stay intact!
        aiCalibrator.clearCache()

        _uiState.update {
            it.copy(
                isBiliLoggedIn = loggedIn,
                items = emptyList(),
                pendingTopCount = 0,
                isLoading = false,
                isRefreshing = false,
                isLoadingMore = false,
                hasMore = true,
                errorMessage = null,
            )
        }
        if (loggedIn && newOwnerMid > 0L) {
            scheduleProgressiveFollowingsSync(newOwnerMid, restartFromPageOne = true)
        }
        val effectivePurpose = if (isPageCurrentlyVisible) purpose else PostLoadPurpose.BACKGROUND_PREWARM
        refresh(forceNetwork = effectivePurpose != PostLoadPurpose.BACKGROUND_PREWARM, purpose = effectivePurpose)
    }

    fun selectMode(mode: SocialPostMode) {
        if (_uiState.value.mode == mode) return
        activeLoadJob?.cancel()
        aiCalibrationJob?.cancel()
        requestSeq.incrementAndGet()
        val filter = _uiState.value.filter
        val cached = cachedItemsFor(mode, filter)
        _uiState.update {
            it.copy(
                mode = mode,
                items = cached,
                pendingTopCount = if (mode == SocialPostMode.ForYou) pendingForYouBuffer.size else 0,
                isLoading = cached.isEmpty(),
                isRefreshing = false,
                isLoadingMore = false,
                hasMore = hasMoreFor(mode),
                errorMessage = null,
            )
        }
        if (cached.isEmpty()) {
            loadMode(
                mode = mode,
                filter = filter,
                append = false,
                isManualRefresh = false,
                purpose = PostLoadPurpose.INITIAL_ACTIVE,
            )
        } else if (filter != PostContentFilter.ALL && cached.size < 6 && hasMoreFor(mode)) {
            loadMore()
        }
    }

    fun selectFilter(filter: PostContentFilter) {
        if (_uiState.value.filter == filter) return
        // Cancel stale in-flight load & bump seq so old requests CANNOT overwrite the new filter's page!
        activeLoadJob?.cancel()
        aiCalibrationJob?.cancel()
        requestSeq.incrementAndGet()
        val mode = _uiState.value.mode
        val filtered = cachedItemsFor(mode, filter)
        _uiState.update {
            it.copy(
                filter = filter,
                items = filtered,
                isLoading = filtered.isEmpty() && hasMoreFor(mode),
                isRefreshing = false,
                isLoadingMore = false,
                errorMessage = null,
            )
        }
        if (filtered.size < 6 && hasMoreFor(mode)) {
            loadMode(
                mode = mode,
                filter = filter,
                append = true,
                isManualRefresh = false,
                refillForFilter = true,
                purpose = PostLoadPurpose.LOAD_MORE,
            )
        }
    }

    fun refresh(
        forceNetwork: Boolean = true,
        purpose: PostLoadPurpose = if (forceNetwork) PostLoadPurpose.MANUAL_REFRESH else PostLoadPurpose.INITIAL_ACTIVE,
    ) {
        val state = _uiState.value
        val hasExisting = state.items.isNotEmpty()
        lastEmptyLoadMoreAtMs.set(0L)
        _uiState.update {
            it.copy(
                isLoading = !hasExisting,
                isRefreshing = hasExisting && forceNetwork,
                isLoadingMore = false,
                errorMessage = null,
                pendingTopCount = 0,
            )
        }
        loadMode(
            mode = state.mode,
            filter = state.filter,
            append = false,
            isManualRefresh = forceNetwork,
            purpose = purpose,
        )
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return
        val now = System.currentTimeMillis()
        if (now - lastEmptyLoadMoreAtMs.get() < LOAD_MORE_EMPTY_BACKOFF_MS) return
        _uiState.update { it.copy(isLoadingMore = true, errorMessage = null) }
        loadMode(
            mode = state.mode,
            filter = state.filter,
            append = true,
            isManualRefresh = false,
            purpose = PostLoadPurpose.LOAD_MORE,
        )
    }

    fun applyPendingTopUpdates() {
        if (pendingForYouBuffer.isEmpty() || _uiState.value.mode != SocialPostMode.ForYou) return
        val existingIds = displayedForYouAll.mapTo(HashSet()) { it.stableId }
        val toPrepend = pendingForYouBuffer.filter { it.stableId !in existingIds }
        pendingForYouBuffer.clear()
        if (toPrepend.isNotEmpty()) {
            displayedForYouAll.addAll(0, toPrepend)
        }
        val filtered = displayedForYouAll.filter { it.matchesFilter(_uiState.value.filter) }
        _uiState.update {
            it.copy(
                items = filtered,
                pendingTopCount = 0,
            )
        }
    }

    fun syncAlgorithmStudio() {
        val profile = runCatching {
            RecommendationProfileStore.activeProfile.value
        }.getOrNull() ?: return
        val mapped = SocialPostAlgorithmConfig.fromStudio(profile)
        if (mapped != _uiState.value.algorithmConfig) {
            _uiState.update { it.copy(algorithmConfig = mapped) }
        }
    }

    fun updateAlgorithmConfig(config: SocialPostAlgorithmConfig) {
        _uiState.update { it.copy(algorithmConfig = config) }
        if (_uiState.value.mode == SocialPostMode.ForYou) {
            refresh(forceNetwork = true, purpose = PostLoadPurpose.MANUAL_REFRESH)
        }
    }

    fun toggleLike(post: PostFeedItem, onFailureToast: (String) -> Unit) {
        val nextLiked = !post.isLiked
        val nextLikeCount = ((post.likeCount ?: 0L) + if (nextLiked) 1L else -1L).coerceAtLeast(0L)
        val optimistic = post.copy(
            isLiked = nextLiked,
            likeCount = nextLikeCount.takeIf { it > 0L },
            rawArticle = post.rawArticle.copy(isLiked = nextLiked, likeCount = nextLikeCount),
        )
        replaceItemInMemory(optimistic)

        scope.launch {
            val res = if (post.rawArticle.isDynamic) {
                app.biliApi.toggleDynamicLike(dynamicId = post.rawArticle.dynamicId, like = nextLiked)
            } else {
                app.biliApi.toggleArticleLike(cvId = post.rawArticle.id, like = nextLiked)
            }
            res.onSuccess {
                if (nextLiked) {
                    recordInteraction(post, behavior = RecBehaviorType.LIKE, strong = true, explicit = true)
                }
            }.onFailure { err ->
                replaceItemInMemory(post)
                withContext(Dispatchers.Main) {
                    onFailureToast(err.message ?: "点赞失败，请先登录 B 站账号")
                }
            }
        }
    }

    fun toggleLocalBookmark(post: PostFeedItem, onResultToast: (String) -> Unit) {
        scope.launch {
            val feedItem = FeedItem.fromBilibiliArticle(post.rawArticle, defaultTopic = ArticleTopicTab.ALL)
            val nowBookmarked = app.feedAggregator.toggleLocalBookmark(feedItem)
            if (nowBookmarked) {
                localBookmarkedIds.add(post.stableId)
                recordInteraction(post, behavior = RecBehaviorType.FAVORITE, strong = true, explicit = true)
            } else {
                localBookmarkedIds.remove(post.stableId)
            }
            replaceItemInMemory(post.copy(isLocalBookmarked = nowBookmarked))
            withContext(Dispatchers.Main) {
                onResultToast(if (nowBookmarked) "已收藏到本机书签" else "已取消本机收藏")
            }
        }
    }

    fun applyFeedback(
        post: PostFeedItem,
        hideCard: Boolean,
        dislikeAuthor: Boolean = false,
        dislikeTopic: Boolean = false,
        mutedKeyword: String? = null,
    ) {
        app.aiMusicService.invalidateColumnPrefetch()
        val owner = activeOwnerMid
        val updatedFeedback = app.preferences.applyArticleFeedbackFor(
            ownerMid = owner,
            hideArticleId = if (hideCard) post.rawArticle.id else null,
            hideGlobalId = if (hideCard) post.stableId else null,
            addDislikedTags = if (dislikeTopic && post.topicLabel.isNotBlank()) listOf(post.topicLabel) else emptyList(),
            addDislikedAuthors = if (dislikeAuthor && post.author.name.isNotBlank()) listOf(post.author.name) else emptyList(),
            addDislikedReasons = if (hideCard) listOf("不感兴趣") else emptyList(),
            addMutedKeyword = mutedKeyword?.trim()?.takeIf { it.isNotBlank() },
        )
        if (hideCard || dislikeAuthor || dislikeTopic || !mutedKeyword.isNullOrBlank()) {
            exposureLedger.mark(
                id = post.stableId,
                stage = PostExposureLedger.Stage.DISLIKED,
                mediaFingerprint = SocialPostMixer.mediaFingerprintOf(post),
            )
            exposureLedger.save(app, activeOwnerMid)
            val autoLearn = _uiState.value.algorithmConfig.autoLearnBehavior
            // Explicit user negative feedback ALWAYS applies to this account even when autoLearnBehavior == false!
            if (post.author.mid > 0L) {
                accountPrefs.recordAuthorSignal(
                    authorMid = post.author.mid,
                    delta = if (dislikeAuthor) -2.2 else -0.9,
                    explicit = true,
                    autoLearnEnabled = autoLearn,
                )
            }
            if (post.topicLabel.isNotBlank()) {
                accountPrefs.recordTopicSignal(
                    topic = post.topicLabel,
                    delta = if (dislikeTopic) -1.8 else -0.6,
                    explicit = true,
                    autoLearnEnabled = autoLearn,
                )
            }
            accountPrefs.save(app, activeOwnerMid)

            if (autoLearn) {
                app.recommendationEngine.recordBehavior(
                    type = RecContentType.ARTICLE,
                    contentId = post.rawArticle.canonicalRecId,
                    behavior = RecBehaviorType.DISLIKE,
                    title = post.rawArticle.title,
                    authorMid = post.author.mid,
                    category = post.topicLabel,
                    secondaryId = post.rawArticle.secondaryRecId,
                )
            }
            pruneByFeedback(updatedFeedback)
        }
    }

    fun recordGenuineExposure(post: PostFeedItem) {
        recentlyExposedMs[post.stableId] = System.currentTimeMillis()
        exposureLedger.mark(
            id = post.stableId,
            stage = PostExposureLedger.Stage.EXPOSED,
            mediaFingerprint = SocialPostMixer.mediaFingerprintOf(post),
        )
        if (_uiState.value.algorithmConfig.autoLearnBehavior) {
            app.recommendationEngine.recordGenuineExposure(
                type = RecContentType.ARTICLE,
                contentId = post.rawArticle.canonicalRecId,
                title = post.title.ifBlank { post.bodyText.take(48) },
                authorMid = post.author.mid,
                category = post.topicLabel,
                secondaryId = post.rawArticle.secondaryRecId,
                coverUrl = post.media.firstOrNull()?.url.orEmpty(),
            )
        }
        scope.launch {
            val topic = when (val m = _uiState.value.mode) {
                is SocialPostMode.Topic -> m.tab
                else -> ArticleTopicTab.ALL
            }
            app.contentReserveManager.onArticleGenuineExposure(topic, post.rawArticle)
        }
    }

    fun recordInteraction(
        post: PostFeedItem,
        behavior: RecBehaviorType = RecBehaviorType.CLICK,
        strong: Boolean = true,
        explicit: Boolean = behavior == RecBehaviorType.LIKE || behavior == RecBehaviorType.FAVORITE,
    ) {
        exposureLedger.mark(
            id = post.stableId,
            stage = if (strong) PostExposureLedger.Stage.ENGAGED else PostExposureLedger.Stage.READ,
            mediaFingerprint = SocialPostMixer.mediaFingerprintOf(post),
        )
        exposureLedger.save(app, activeOwnerMid)

        val autoLearn = _uiState.value.algorithmConfig.autoLearnBehavior
        val weight = when (behavior) {
            RecBehaviorType.FAVORITE -> 1.6
            RecBehaviorType.LIKE -> 1.3
            else -> if (strong) 0.9 else 0.5
        }
        if (post.author.mid > 0L) {
            accountPrefs.recordAuthorSignal(
                authorMid = post.author.mid,
                delta = weight,
                explicit = explicit,
                autoLearnEnabled = autoLearn,
            )
        }
        if (post.topicLabel.isNotBlank()) {
            accountPrefs.recordTopicSignal(
                topic = post.topicLabel,
                delta = weight,
                explicit = explicit,
                autoLearnEnabled = autoLearn,
            )
        }
        if (explicit || autoLearn) {
            accountPrefs.save(app, activeOwnerMid)
        }
        if (autoLearn) {
            app.recommendationEngine.recordBehavior(
                type = RecContentType.ARTICLE,
                contentId = post.rawArticle.canonicalRecId,
                behavior = behavior,
                title = post.rawArticle.title,
                authorMid = post.author.mid,
                category = post.topicLabel,
                secondaryId = post.rawArticle.secondaryRecId,
            )
        }
    }

    fun recordExpand(post: PostFeedItem) {
        recordInteraction(post, behavior = RecBehaviorType.CLICK, strong = true, explicit = false)
    }

    /**
     * Records an 8s genuine dwell with length/media normalization so long articles do not
     * inflate preference artificially, and NEVER mislabels an 8s dwell as `READ_15S`.
     */
    fun recordDwell8s(post: PostFeedItem) {
        exposureLedger.mark(
            id = post.stableId,
            stage = PostExposureLedger.Stage.READ,
            mediaFingerprint = SocialPostMixer.mediaFingerprintOf(post),
        )
        exposureLedger.save(app, activeOwnerMid)

        val autoLearn = _uiState.value.algorithmConfig.autoLearnBehavior
        if (!autoLearn) return

        // Length & media normalization: 8s on a concise post or visual card is a strong signal,
        // while 8s on a 1500-char column is a moderate signal.
        val textLen = post.title.length + post.bodyText.length
        val normFactor = when {
            post.contentType == PostContentType.ARTICLE && textLen > 240 -> 0.55
            post.media.size >= 3 -> 0.85
            textLen < 90 -> 0.90
            else -> 0.72
        }
        if (post.author.mid > 0L) {
            accountPrefs.recordAuthorSignal(
                authorMid = post.author.mid,
                delta = 0.75 * normFactor,
                explicit = false,
                autoLearnEnabled = true,
            )
        }
        val learnKeywords = PostSemanticMatcher.extractLearningKeywords(post)
        if (learnKeywords.isNotEmpty()) {
            learnKeywords.forEach { kw ->
                accountPrefs.recordTopicSignal(
                    topic = kw,
                    delta = 0.65 * normFactor,
                    explicit = false,
                    autoLearnEnabled = true,
                )
            }
        }
        accountPrefs.save(app, activeOwnerMid)

        app.recommendationEngine.recordBehavior(
            type = RecContentType.ARTICLE,
            contentId = post.rawArticle.canonicalRecId,
            behavior = RecBehaviorType.DWELL_3S,
            title = post.rawArticle.title,
            authorMid = post.author.mid,
            category = post.topicLabel,
            dwellMs = 8_000L,
        )
    }

    fun recordDwell3s(post: PostFeedItem) {
        recentlyExposedMs[post.stableId] = System.currentTimeMillis()
        val isShortOrVisual = (post.media.any { !it.isVideoCover } && post.bodyText.length < 40) ||
            (post.contentType == PostContentType.TEXT && post.bodyText.length < 60)
        if (isShortOrVisual) {
            exposureLedger.mark(
                id = post.stableId,
                stage = PostExposureLedger.Stage.READ,
                mediaFingerprint = SocialPostMixer.mediaFingerprintOf(post),
            )
            exposureLedger.save(app, activeOwnerMid)
        }
        val autoLearn = _uiState.value.algorithmConfig.autoLearnBehavior
        if (!autoLearn) return

        val delta = if (isShortOrVisual) 0.45 else 0.20
        if (post.author.mid > 0L) {
            accountPrefs.recordAuthorSignal(post.author.mid, delta = delta, explicit = false, autoLearnEnabled = true)
        }
        if (post.topicLabel.isNotBlank()) {
            accountPrefs.recordTopicSignal(post.topicLabel, delta = delta, explicit = false, autoLearnEnabled = true)
        }
        app.recommendationEngine.recordBehavior(
            type = RecContentType.ARTICLE,
            contentId = post.rawArticle.canonicalRecId,
            behavior = RecBehaviorType.DWELL_3S,
            title = post.rawArticle.title,
            authorMid = post.author.mid,
            category = post.topicLabel,
            dwellMs = RecommendationConfig.DWELL_POSITIVE_DURATION_MS,
        )
    }

    fun recordFastSwipe(post: PostFeedItem) {
        if (!_uiState.value.algorithmConfig.autoLearnBehavior) return
        if (post.author.mid > 0L) {
            accountPrefs.recordAuthorSignal(post.author.mid, delta = -0.18, explicit = false, autoLearnEnabled = true)
        }
        if (post.topicLabel.isNotBlank()) {
            accountPrefs.recordTopicSignal(post.topicLabel, delta = -0.15, explicit = false, autoLearnEnabled = true)
        }
        app.recommendationEngine.recordBehavior(
            type = RecContentType.ARTICLE,
            contentId = post.rawArticle.canonicalRecId,
            behavior = RecBehaviorType.FAST_SWIPE,
            title = post.rawArticle.title,
            authorMid = post.author.mid,
            category = post.topicLabel,
        )
    }

    // -------------------------------------------------------------------------
    // Core Loading Pipelines
    // -------------------------------------------------------------------------

    private fun loadMode(
        mode: SocialPostMode,
        filter: PostContentFilter,
        append: Boolean,
        isManualRefresh: Boolean,
        refillForFilter: Boolean = false,
        purpose: PostLoadPurpose = PostLoadPurpose.INITIAL_ACTIVE,
    ) {
        val seq = requestSeq.incrementAndGet()
        val ownerAtStart = activeOwnerMid
        activeLoadJob?.cancel()
        activeLoadJob = scope.launch {
            try {
                when (mode) {
                    SocialPostMode.ForYou -> loadForYouPipeline(seq, ownerAtStart, filter, append, isManualRefresh, refillForFilter, purpose)
                    SocialPostMode.Following -> loadFollowingPipeline(seq, ownerAtStart, filter, append, refillForFilter)
                    is SocialPostMode.Topic -> loadTopicPipeline(seq, ownerAtStart, mode.tab, filter, append, isManualRefresh, refillForFilter)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (seq == requestSeq.get() && ownerAtStart == activeOwnerMid) {
                    if (append) lastEmptyLoadMoreAtMs.set(System.currentTimeMillis())
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isLoadingMore = false,
                            errorMessage = e.message ?: "加载失败，请点击重试",
                        )
                    }
                }
            }
        }
    }

    private suspend fun loadForYouPipeline(
        seq: Int,
        ownerAtStart: Long,
        filter: PostContentFilter,
        append: Boolean,
        isManualRefresh: Boolean,
        refillForFilter: Boolean,
        purpose: PostLoadPurpose,
    ) {
        val loadStartMs = System.currentTimeMillis()
        var recordedFirstPaint = false
        val loggedIn = ownerAtStart > 0L && app.cookieJar.isLoggedIn()
        val feedback = app.preferences.articleFeedbackFor(ownerAtStart)
        val activeConfig = _uiState.value.algorithmConfig

        // Non-blocking progressive followings sync: NEVER stall public ForYou first paint!
        if (loggedIn && followingsRegistry.snapshot().coverage == FollowingsCoverage.UNKNOWN) {
            scheduleProgressiveFollowingsSync(ownerAtStart, restartFromPageOne = true)
        }

        if (!append) {
            if (isManualRefresh) {
                synchronized(bufferLock) {
                    refreshWaveCount++
                    // Separate latest head check from deep pagination: every 3rd manual refresh checks fresh head
                    // while preserving deep page cursors; other refreshes advance cleanly across pages.
                    if (refreshWaveCount % 3 == 0) {
                        dynamicsPool.dynamicOffset = ""
                    } else {
                        featuredPool.page = (featuredPool.page % 30) + 1
                        dailyPool.page = (dailyPool.page % 30) + 1
                        if (dynamicsPool.exhausted) dynamicsPool.dynamicOffset = ""
                        dynamicsPool.page = (dynamicsPool.page % 24) + 1
                    }
                    featuredPool.exhausted = false
                    dailyPool.exhausted = false
                    dynamicsPool.exhausted = false
                    pruneSeenFromBuffersLocked()
                }
            }
            // Fast path: show cached reserve articles immediately on cold start if available
            // Strictly passes safety, cooldown, filter, AND hard 4-tier quality gate (no C-tier!)
            if (!isManualRefresh && displayedForYouAll.isEmpty()) {
                val cachedReserve = runCatching {
                    app.contentReserveManager.popArticleBatch(
                        topic = ArticleTopicTab.ALL,
                        count = 12,
                        feedbackProfile = feedback,
                    )?.items.orEmpty()
                }.getOrDefault(emptyList())
                if (cachedReserve.isNotEmpty() && seq == requestSeq.get() && ownerAtStart == activeOwnerMid) {
                    val classified = cachedReserve.map {
                        SocialPostClassifier.classify(it, PostSource.FEATURED, verifiedFollowedMids, localBookmarkedIds)
                    }.filter {
                        SocialPostMixer.passesSafetyAndFeedback(it, feedback, activeConfig) &&
                            !isBlockedBySession(it) &&
                            PostQualityScorer.score(it).tier != PostQualityScorer.ContentTier.C
                    }
                    val matching = classified.filter { it.matchesFilter(filter) }
                    val heldBack = classified.filterNot { it.matchesFilter(filter) }
                    if (heldBack.isNotEmpty()) {
                        heldBack.forEach { exposureLedger.mark(it.stableId, PostExposureLedger.Stage.BUFFERED) }
                        synchronized(bufferLock) { featuredPool.buffer.addAll(heldBack) }
                    }
                    if (matching.isNotEmpty()) {
                        displayedForYouAll.addAll(matching)
                        recordDispatchedPosts(matching)
                        val visible = displayedForYouAll.filter { it.matchesFilter(filter) }
                        if (visible.isNotEmpty()) {
                            recordedFirstPaint = true
                            diagnostics.recordFirstPaintLatency(System.currentTimeMillis() - loadStartMs)
                            _uiState.update {
                                it.copy(
                                    items = visible,
                                    isLoading = false,
                                    isRefreshing = true,
                                )
                            }
                            warmUpcomingImagesAsync(visible, maxPosts = 6)
                        }
                    }
                }
            }
        }

        // Fast 0ms append path: if background lookahead prefetch already stocked enough unseen matching items, deliver immediately!
        if (append && !refillForFilter) {
            val fastDelivered = tryDeliverForYouFromPrefetchBuffer(
                seq = seq,
                ownerAtStart = ownerAtStart,
                filter = filter,
                loggedIn = loggedIn,
                feedback = feedback,
            )
            diagnostics.recordAppendOutcome(hitBuffer = fastDelivered)
            if (fastDelivered) {
                scheduleNextPagePrefetchForYou(ownerAtStart)
                return
            }
        }

        val maxWaves = if (refillForFilter) 3 else 1
        var anySourceSucceeded = false

        for (wave in 0 until maxWaves) {
            if (seq != requestSeq.get() || ownerAtStart != activeOwnerMid) return

            val waveSucceeded = fetchForYouWaveIntoBuffers(
                ownerAtStart = ownerAtStart,
                loggedIn = loggedIn,
                feedback = feedback,
                filter = filter,
                append = append,
                purpose = purpose,
                onPartialReady = if (!append && displayedForYouAll.isEmpty() && purpose != PostLoadPurpose.BACKGROUND_PREWARM) {
                    {
                        if (seq == requestSeq.get() && ownerAtStart == activeOwnerMid && displayedForYouAll.isEmpty()) {
                            val (f, d, dy) = synchronized(bufferLock) {
                                pruneSeenFromBuffersLocked()
                                Triple(featuredPool.buffer.toList(), dailyPool.buffer.toList(), dynamicsPool.buffer.toList())
                            }
                            val early = SocialPostMixer.mixForYou(
                                buildMixRequest(
                                    featured = f,
                                    daily = d,
                                    dynamics = dy,
                                    feedback = feedback,
                                    filter = filter,
                                    targetCount = 6,
                                    isFirstPage = true,
                                    config = _uiState.value.algorithmConfig,
                                ),
                            )
                            if (early.items.isNotEmpty()) {
                                synchronized(bufferLock) {
                                    featuredPool.buffer.removeAll { it.stableId in early.consumedStableIds }
                                    dailyPool.buffer.removeAll { it.stableId in early.consumedStableIds }
                                    dynamicsPool.buffer.removeAll { it.stableId in early.consumedStableIds }
                                }
                                displayedForYouAll.addAll(early.items)
                                recordDispatchedPosts(early.items)
                                diagnostics.recordMix(early)
                                if (!recordedFirstPaint) {
                                    recordedFirstPaint = true
                                    diagnostics.recordFirstPaintLatency(System.currentTimeMillis() - loadStartMs)
                                }
                                _uiState.update {
                                    it.copy(items = early.items, isLoading = false, isRefreshing = true)
                                }
                                warmUpcomingImagesAsync(early.items, maxPosts = 6)
                            }
                        }
                    }
                } else null,
            )
            if (waveSucceeded) anySourceSucceeded = true

            if (seq != requestSeq.get() || ownerAtStart != activeOwnerMid) return

            val alreadyShownIds = if (append || (!isManualRefresh && displayedForYouAll.isNotEmpty())) {
                displayedForYouAll.mapTo(HashSet()) { it.stableId }
            } else emptySet()
            val alreadyShownBvids = if (append || (!isManualRefresh && displayedForYouAll.isNotEmpty())) {
                displayedForYouAll.mapNotNull { it.videoBvid.takeIf(String::isNotBlank) }.toHashSet()
            } else emptySet()

            val (featSnap, dailySnap, dynSnap) = synchronized(bufferLock) {
                pruneSeenFromBuffersLocked()
                Triple(
                    featuredPool.buffer.toList(),
                    dailyPool.buffer.toList(),
                    dynamicsPool.buffer.toList(),
                )
            }

            // Local-first painting: NEVER block foreground display on external AI!
            // Also NEVER allow AI while the Posts HorizontalPager page is off-screen!
            val currentCfg = _uiState.value.algorithmConfig
            val cachedAi = if (currentCfg.aiCalibrationEnabled && purpose.allowsExternalAi && isPageCurrentlyVisible) {
                aiCalibrator.peekCachedScores(dynSnap + dailySnap + featSnap)
            } else {
                PostAiCalibrator.CalibrationResult()
            }

            val mix = SocialPostMixer.mixForYou(
                buildMixRequest(
                    featured = featSnap,
                    daily = dailySnap,
                    dynamics = dynSnap,
                    alreadyShownIds = alreadyShownIds,
                    alreadyShownBvids = alreadyShownBvids,
                    feedback = feedback,
                    filter = filter,
                    targetCount = 20,
                    isFirstPage = !append && wave == 0 && displayedForYouAll.isEmpty(),
                    previousPageTail = if (append || displayedForYouAll.isNotEmpty()) displayedForYouAll.takeLast(8) else emptyList(),
                    config = currentCfg,
                    aiCal = cachedAi,
                ),
            )
            diagnostics.recordMix(mix)

            // Consume ONLY picked items from buffers — non-matching filter candidates remain safely buffered!
            if (mix.consumedStableIds.isNotEmpty()) {
                synchronized(bufferLock) {
                    featuredPool.buffer.removeAll { it.stableId in mix.consumedStableIds }
                    dailyPool.buffer.removeAll { it.stableId in mix.consumedStableIds }
                    dynamicsPool.buffer.removeAll { it.stableId in mix.consumedStableIds }
                }
            }

            val newlyDelivered: List<PostFeedItem>
            if (!append && wave == 0) {
                if (displayedForYouAll.isNotEmpty() && !isManualRefresh) {
                    // Progressive early paint or cold-start reserve already on screen: append cleanly at tail (zero viewport jump!)
                    val existing = displayedForYouAll.mapTo(HashSet()) { it.stableId }
                    val fresh = mix.items.filter { it.stableId !in existing }
                    displayedForYouAll.addAll(fresh)
                    newlyDelivered = fresh
                } else if (isManualRefresh || displayedForYouAll.isEmpty()) {
                    if (mix.items.isNotEmpty()) {
                        displayedForYouAll.clear()
                        displayedForYouAll.addAll(mix.items)
                        pendingForYouBuffer.clear()
                        newlyDelivered = mix.items
                    } else {
                        // Never wipe existing screen into blank when refresh returns 0 new quality items!
                        newlyDelivered = emptyList()
                    }
                } else {
                    val existing = displayedForYouAll.mapTo(HashSet()) { it.stableId }
                    val fresh = mix.items.filter { it.stableId !in existing }
                    if (fresh.isNotEmpty()) {
                        pendingForYouBuffer.clear()
                        pendingForYouBuffer.addAll(fresh)
                    }
                    newlyDelivered = fresh
                }
            } else {
                val existing = displayedForYouAll.mapTo(HashSet()) { it.stableId }
                val fresh = mix.items.filter { it.stableId !in existing }
                displayedForYouAll.addAll(fresh)
                newlyDelivered = fresh
            }

            if (newlyDelivered.isNotEmpty()) {
                recordDispatchedPosts(newlyDelivered)
                if (!recordedFirstPaint && !append) {
                    recordedFirstPaint = true
                    diagnostics.recordFirstPaintLatency(System.currentTimeMillis() - loadStartMs)
                }
            } else if (append) {
                lastEmptyLoadMoreAtMs.set(System.currentTimeMillis())
            }

            val visible = displayedForYouAll.filter { it.matchesFilter(filter) }
            val anyPoolHasMore = synchronized(bufferLock) {
                !featuredPool.exhausted || !dailyPool.exhausted || !dynamicsPool.exhausted ||
                    featuredPool.buffer.isNotEmpty() || dailyPool.buffer.isNotEmpty() || dynamicsPool.buffer.isNotEmpty()
            }

            val hint = if (com.bilipure.music.BuildConfig.DEBUG) {
                diagnostics.formatDebugBar(
                    networkCalls = forYouRequests.networkCallCount(),
                    mergedCalls = forYouRequests.mergedCallCount(),
                    sourceCounts = mix.sourceCounts,
                )
            } else {
                buildString {
                    val f = mix.sourceCounts[PostSource.FEATURED] ?: 0
                    val d = mix.sourceCounts[PostSource.DAILY] ?: 0
                    val dy = mix.sourceCounts[PostSource.DYNAMICS] ?: 0
                    if (f + d + dy > 0) append("精选 $f · 日常 $d · 动态 $dy")
                }
            }

            _uiState.update {
                it.copy(
                    items = visible,
                    pendingTopCount = pendingForYouBuffer.size,
                    isLoading = false,
                    isRefreshing = false,
                    isLoadingMore = false,
                    hasMore = anyPoolHasMore,
                    isBiliLoggedIn = loggedIn,
                    sourceStatusHint = hint.ifBlank { it.sourceStatusHint },
                    errorMessage = if (!anySourceSucceeded && visible.isEmpty()) {
                        featuredPool.lastError ?: dailyPool.lastError ?: dynamicsPool.lastError ?: "加载失败，请检查网络后重试"
                    } else null,
                )
            }

            warmMissingAvatarsAsync(visible)
            warmUpcomingImagesAsync(newlyDelivered.ifEmpty { visible }, maxPosts = 8)

            // Opt-in async AI calibration strictly on UPCOMING buffered candidates AND ONLY while Posts page is visibly active!
            if (wave == 0 && purpose.allowsExternalAi && isPageCurrentlyVisible && currentCfg.aiCalibrationEnabled) {
                scheduleAsyncAiCalibrationForBuffer(ownerAtStart, filter, currentCfg, purpose)
            }

            if (!refillForFilter || visible.size >= 8 || !anyPoolHasMore) break
        }

        // Persist cross-cold-start cursors & proactively stock next-page candidate buffers!
        if (seq == requestSeq.get() && ownerAtStart == activeOwnerMid) {
            persistCurrentCursors()
            scheduleNextPagePrefetchForYou(ownerAtStart)
        }
    }

    private fun scopedLongTermKeywords(config: SocialPostAlgorithmConfig, limit: Int = 8): List<String> {
        val own = accountPrefs.topLongTermKeywords(limit)
        val allowSharedEngine = config.shareLongTermInterest &&
            activeOwnerMid > 0L &&
            activeOwnerMid == sharedRecEngineOwnerMid
        if (!allowSharedEngine) return own
        return (own + app.recommendationEngine.getTopInterestKeywords(limit)).distinct().take(limit)
    }

    private fun scopedLongTermAuthorMids(config: SocialPostAlgorithmConfig, limit: Int = 8): List<Long> {
        val own = accountPrefs.topLongTermAuthorMids(limit)
        val allowSharedEngine = config.shareLongTermInterest &&
            activeOwnerMid > 0L &&
            activeOwnerMid == sharedRecEngineOwnerMid
        if (!allowSharedEngine) return own
        return (own + app.recommendationEngine.getTopInterestAuthorMids(limit)).distinct().take(limit)
    }

    private fun buildMixRequest(
        featured: List<PostFeedItem>,
        daily: List<PostFeedItem>,
        dynamics: List<PostFeedItem>,
        alreadyShownIds: Set<String> = emptySet(),
        alreadyShownBvids: Set<String> = emptySet(),
        feedback: com.bilipure.music.domain.model.ArticleFeedbackProfile,
        filter: PostContentFilter,
        targetCount: Int,
        isFirstPage: Boolean,
        previousPageTail: List<PostFeedItem> = emptyList(),
        config: SocialPostAlgorithmConfig,
        aiCal: PostAiCalibrator.CalibrationResult = PostAiCalibrator.CalibrationResult(),
    ): SocialPostMixer.MixRequest = SocialPostMixer.MixRequest(
        featured = featured,
        daily = daily,
        dynamics = dynamics,
        alreadyDisplayedStableIds = alreadyShownIds,
        alreadyDisplayedVideoBvids = alreadyShownBvids,
        sessionSeenStableIds = sessionSeenStableIds.toSet(),
        sessionSeenCanonicalIds = sessionSeenCanonicalIds.toSet(),
        sessionSeenVideoBvids = sessionSeenVideoBvids.toSet(),
        sessionSeenFingerprints = snapshotSessionFingerprints(),
        sessionSeenMediaFingerprints = sessionSeenMediaFingerprints.toSet(),
        recentlyExposedIds = recentlyExposedMs,
        feedback = feedback,
        interestKeywords = scopedLongTermKeywords(config, 8),
        shortTermKeywords = accountPrefs.topShortTermKeywords(8),
        sessionKeywords = accountPrefs.topSessionKeywords(6),
        interestAuthorMids = scopedLongTermAuthorMids(config, 8),
        accountAuthorPrefs = accountPrefs.snapshotAuthorPrefs(),
        filter = filter,
        targetCount = targetCount,
        isFirstPage = isFirstPage,
        previousPageTail = previousPageTail,
        config = config,
        aiScoreDeltas = aiCal.scoreDeltas,
        aiReasonTags = aiCal.reasonTags,
    )

    /**
     * Asynchronously calibrates upcoming buffered (not yet displayed) candidates when user explicitly
     * opted into Post AI enhancement. Results populate [aiCalibrator] cache for the next page/refresh
     * without ever delaying first paint or mutating the visible viewport.
     */
    private fun scheduleAsyncAiCalibrationForBuffer(
        ownerAtStart: Long,
        filter: PostContentFilter,
        config: SocialPostAlgorithmConfig,
        purpose: PostLoadPurpose,
    ) {
        if (!isPageCurrentlyVisible || !purpose.allowsExternalAi || !config.aiCalibrationEnabled) return
        val upcoming = synchronized(bufferLock) {
            (dynamicsPool.buffer.take(4) + dailyPool.buffer.take(4) + featuredPool.buffer.take(6))
                .filter { it.matchesFilter(filter) && PostQualityScorer.score(it).tier != PostQualityScorer.ContentTier.C }
                .distinctBy { it.stableId }
        }
        if (upcoming.size < 4) return
        aiCalibrationJob?.cancel()
        aiCalibrationJob = scope.launch {
            if (ownerAtStart != activeOwnerMid || !isPageCurrentlyVisible) return@launch
            val res = aiCalibrator.calibrateBatch(
                candidates = upcoming,
                config = config,
                isBackgroundPrefetch = false,
                purpose = purpose,
            )
            if (ownerAtStart == activeOwnerMid) {
                diagnostics.recordAiCalibration(res)
            }
        }
    }

    /**
     * Fetches 1 directed multi-source wave into the 3 「为你推荐」 candidate buffers using
     * Channel-driven count-based progressive delivery:
     * - Each source delivers into buffers immediately upon completion.
     * - Empty/failed/C-tier/mismatched-filter sources NEVER consume the early-paint trigger.
     * - Fires [onPartialReady] as soon as >= 4 eligible filtered items accumulate (or when bounded
     *   timeout expires with >= 1 eligible item).
     */
    private suspend fun fetchForYouWaveIntoBuffers(
        ownerAtStart: Long,
        loggedIn: Boolean,
        feedback: com.bilipure.music.domain.model.ArticleFeedbackProfile,
        filter: PostContentFilter = PostContentFilter.ALL,
        append: Boolean,
        purpose: PostLoadPurpose,
        onPartialReady: (suspend () -> Unit)? = null,
    ): Boolean {
        val isBackgroundPrefetch = !purpose.allowsExternalAi
        val currentCfg = _uiState.value.algorithmConfig
        val interestKeywords = (
            scopedLongTermKeywords(currentCfg, 8) +
                accountPrefs.topShortTermKeywords(4)
            ).distinct().take(10)
        val accountTopicPrefs = accountPrefs.snapshotTopicPrefs()
        val interestMids = scopedLongTermAuthorMids(currentCfg, 8)
        val seedMids = (verifiedFollowedMids.take(8) + interestMids).distinct().take(12)
        val excludeLongIds = sessionSeenArticleLongIds.toSet()
        val activeLongIds = displayedForYouAll.mapTo(HashSet()) { it.rawArticle.id }
        val creatorRatios = currentCfg.creatorBucketRatios()

        val featPage = synchronized(bufferLock) { featuredPool.page }
        val dailyPage = synchronized(bufferLock) { dailyPool.page }
        val dynPage = synchronized(bufferLock) { dynamicsPool.page }
        val dynOffset = synchronized(bufferLock) { dynamicsPool.dynamicOffset }

        val needColumns = filter == PostContentFilter.ALL || filter == PostContentFilter.ARTICLE
        val needDaily = filter == PostContentFilter.ALL || filter == PostContentFilter.TEXT || filter == PostContentFilter.IMAGE
        val needDynamics = filter != PostContentFilter.ARTICLE
        val includeVideoInDyn = filter == PostContentFilter.ALL || filter == PostContentFilter.VIDEO

        // Snapshot session seen IDs BEFORE this wave's early-paint dispatches items,
        // so freshly painted posts from this wave are NEVER falsely marked duplicate in BiliCreatorPool!
        val seenBeforeWave = sessionSeenStableIds.toSet()

        val stageOnIngest = if (isBackgroundPrefetch) PostExposureLedger.Stage.PRELOADED else PostExposureLedger.Stage.BUFFERED
        val arrivalSignal = Channel<Int>(Channel.UNLIMITED)

        fun ingestBatch(source: PostSource, items: List<PostFeedItem>) {
            if (items.isEmpty() || ownerAtStart != activeOwnerMid) return
            // Drop high-confidence C-tier spam BEFORE entering candidate buffers so spam never clogs buffers
            val admissible = items.filter { PostQualityScorer.score(it).tier != PostQualityScorer.ContentTier.C }
            if (admissible.isEmpty()) return
            admissible.forEach { exposureLedger.mark(it.stableId, stageOnIngest) }
            synchronized(bufferLock) {
                val known = (dynamicsPool.buffer + dailyPool.buffer + featuredPool.buffer).mapTo(HashSet()) { it.stableId }
                val fresh = admissible.filterNot { isBlockedBySession(it) || it.stableId in known }
                when (source) {
                    PostSource.DYNAMICS, PostSource.FOLLOWING_HISTORY -> dynamicsPool.buffer.addAll(fresh)
                    PostSource.DAILY -> dailyPool.buffer.addAll(fresh)
                    PostSource.FEATURED, PostSource.TOPIC -> featuredPool.buffer.addAll(fresh)
                }
                pruneSeenFromBuffersLocked()
            }
        }

        fun countEligibleFilteredBuffered(): Int = synchronized(bufferLock) {
            (featuredPool.buffer + dailyPool.buffer + dynamicsPool.buffer).count { post ->
                post.matchesFilter(filter) &&
                    SocialPostMixer.passesSafetyAndFeedback(post, feedback, currentCfg) &&
                    !isBlockedBySession(post) &&
                    PostQualityScorer.score(post).tier != PostQualityScorer.ContentTier.C
            }
        }

        var anySucceeded = false
        coroutineScope {
            var activeSources = 0

            val featDef = async {
                try {
                    if (!needColumns || featuredPool.exhausted) return@async emptyList<PostFeedItem>()
                    val res = forYouRequests.run(
                        PostRequestCoalescer.key(ownerAtStart, "curate", "ALL", featPage.toString()),
                    ) {
                        app.aiMusicService.curateBiliArticles(
                            topic = ArticleTopicTab.ALL,
                            page = featPage,
                            feedbackProfile = feedback,
                            seedDynamicMids = emptyList(),
                            excludeIds = excludeLongIds,
                            activeFeedIds = activeLongIds,
                            targetCount = if (filter == PostContentFilter.ARTICLE) 20 else if (isBackgroundPrefetch) 14 else 16,
                            isAppend = append || isBackgroundPrefetch,
                            isBackgroundPrefetch = isBackgroundPrefetch,
                            markSessionDispatch = false,
                            includeCommunityDynamics = false,
                            allowOptionalAi = false,
                            dropSingleKeywordSpam = false,
                        )
                    }
                    synchronized(bufferLock) {
                        featuredPool.page = (featPage % RecommendationConfig.MAX_COLUMN_RECALL_PAGE) + 1
                        featuredPool.exhausted = !res.hasMore && res.articles.isEmpty()
                        featuredPool.lastError = null
                    }
                    val mapped = res.articles.map {
                        SocialPostClassifier.classify(it, PostSource.FEATURED, verifiedFollowedMids, localBookmarkedIds)
                    }
                    ingestBatch(PostSource.FEATURED, mapped)
                    mapped
                } catch (e: CancellationException) {
                    throw e
                } catch (err: Exception) {
                    featuredPool.lastError = err.message
                    emptyList()
                } finally {
                    arrivalSignal.trySend(1)
                }
            }.also { activeSources++ }

            val dailyDef = async {
                try {
                    if (!needDaily || dailyPool.exhausted) return@async emptyList<PostFeedItem>()
                    val res = forYouRequests.run(
                        PostRequestCoalescer.key(ownerAtStart, "curate", "DAILY", dailyPage.toString()),
                    ) {
                        app.aiMusicService.curateBiliArticles(
                            topic = ArticleTopicTab.DAILY,
                            page = dailyPage,
                            feedbackProfile = feedback,
                            excludeIds = excludeLongIds,
                            activeFeedIds = activeLongIds,
                            targetCount = if (isBackgroundPrefetch) 12 else 14,
                            isAppend = append || isBackgroundPrefetch,
                            isBackgroundPrefetch = isBackgroundPrefetch,
                            markSessionDispatch = false,
                            includeCommunityDynamics = false,
                            allowOptionalAi = false,
                            dropSingleKeywordSpam = false,
                        )
                    }
                    synchronized(bufferLock) {
                        dailyPool.page = (dailyPage % RecommendationConfig.MAX_COLUMN_RECALL_PAGE) + 1
                        dailyPool.exhausted = !res.hasMore && res.articles.isEmpty()
                        dailyPool.lastError = null
                    }
                    val mapped = res.articles.map {
                        SocialPostClassifier.classify(it, PostSource.DAILY, verifiedFollowedMids, localBookmarkedIds)
                    }
                    ingestBatch(PostSource.DAILY, mapped)
                    mapped
                } catch (e: CancellationException) {
                    throw e
                } catch (err: Exception) {
                    dailyPool.lastError = err.message
                    emptyList()
                } finally {
                    arrivalSignal.trySend(1)
                }
            }.also { activeSources++ }

            val dynDef = async {
                try {
                    if (!needDynamics || dynamicsPool.exhausted) return@async emptyList<PostFeedItem>()
                    val (followedRaw, followedHistoryRaw, nextOff, publicRaw) = coroutineScope {
                        val fDef = if (loggedIn) {
                            async {
                                try {
                                    forYouRequests.run(
                                        PostRequestCoalescer.key(ownerAtStart, "following", "foryou", dynOffset),
                                    ) { app.biliApi.followingPage(dynOffset) }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    emptyList<BiliArticleItem>() to ""
                                }
                            }
                        } else null

                        // Interleave verified followed UPs' space dynamics from the past ~1 year (non-chronological mix!)
                        val fhDef = if (loggedIn && verifiedFollowedMids.isNotEmpty()) {
                            async<List<BiliArticleItem>> {
                                try {
                                    val rotatedFollowed = verifiedFollowedMids.toList().shuffled()
                                    val rawHist = forYouRequests.run(
                                        PostRequestCoalescer.key(ownerAtStart, "following_hist", "foryou", dynPage.toString()),
                                    ) {
                                        app.biliApi.getFollowedCreatorsSpaceHistory(
                                            followedMids = rotatedFollowed,
                                            page = dynPage,
                                            excludeIds = excludeLongIds,
                                        )
                                    }
                                    val oneYearCutoffSec = (System.currentTimeMillis() / 1000L) - (370L * 86_400L)
                                    rawHist
                                        .filter { it.publishTimeSec <= 0L || it.publishTimeSec >= oneYearCutoffSec }
                                        .map { it.copy(isAuthorFollowed = true, isSupplementalDynamic = false) }
                                        .shuffled()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    emptyList()
                                }
                            }
                        } else null

                        val pDef = async {
                            try {
                                forYouRequests.run(
                                    PostRequestCoalescer.key(ownerAtStart, "space_dyn", "$includeVideoInDyn", dynPage.toString()),
                                ) {
                                    app.biliApi.getSpaceDynamicsFeed(
                                        seedMids = seedMids,
                                        page = dynPage,
                                        spaceCreatorBatchSize = if (isBackgroundPrefetch) 3 else 4,
                                        includeVideo = includeVideoInDyn,
                                        includeFollowingFeed = false,
                                        includeTopicFeed = false,
                                        creatorRatios = creatorRatios,
                                    ).first
                                }.map { it.copy(isSupplementalDynamic = true) }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                emptyList()
                            }
                        }

                        val (fItems, fNextOff) = fDef?.await() ?: (emptyList<BiliArticleItem>() to "")
                        val fastPublic = pDef.await()
                        // Fast-path early ingest: don't block first paint on slower 1-year followed space history!
                        if (onPartialReady != null && (fItems.isNotEmpty() || fastPublic.isNotEmpty())) {
                            val fastMapped = (fItems + fastPublic)
                                .distinctBy { it.dynamicId.ifBlank { it.id.toString() } }
                                .map { SocialPostClassifier.classify(it, PostSource.DYNAMICS, verifiedFollowedMids, localBookmarkedIds) }
                            ingestBatch(PostSource.DYNAMICS, fastMapped)
                            arrivalSignal.trySend(1)
                        }
                        val fhItems = fhDef?.await().orEmpty()
                        data class DynWaveQuad(
                            val followed: List<BiliArticleItem>,
                            val followedHist: List<BiliArticleItem>,
                            val nextOffset: String,
                            val pub: List<BiliArticleItem>,
                        )
                        DynWaveQuad(fItems, fhItems, fNextOff, fastPublic)
                    }
                    // Mix recent following + 1-year followed space history (non-chronological!) + public space dynamics
                    val interleavedFollowed = (followedRaw + followedHistoryRaw)
                        .distinctBy { it.dynamicId.ifBlank { it.id.toString() } }
                        .shuffled()
                    val combinedRaw = buildList(interleavedFollowed.size + publicRaw.size) {
                        addAll(interleavedFollowed)
                        addAll(publicRaw)
                    }.distinctBy { it.dynamicId.ifBlank { it.id.toString() } }

                    synchronized(bufferLock) {
                        if (nextOff.isNotBlank()) {
                            dynamicsPool.dynamicOffset = nextOff
                        } else if (loggedIn && followedRaw.isEmpty()) {
                            dynamicsPool.dynamicOffset = ""
                        }
                        dynamicsPool.page = (dynPage % 24) + 1
                        dynamicsPool.lastError = null
                        if (combinedRaw.isEmpty()) dynamicsPool.exhausted = true
                    }
                    val histKeys = followedHistoryRaw.mapTo(HashSet()) { it.dynamicId.ifBlank { it.id.toString() } }
                    val mapped = combinedRaw.map { rawItem ->
                        val rawKey = rawItem.dynamicId.ifBlank { rawItem.id.toString() }
                        val src = if (rawKey in histKeys) PostSource.FOLLOWING_HISTORY else PostSource.DYNAMICS
                        SocialPostClassifier.classify(rawItem, src, verifiedFollowedMids, localBookmarkedIds)
                    }
                    ingestBatch(PostSource.DYNAMICS, mapped)
                    mapped
                } catch (e: CancellationException) {
                    throw e
                } catch (err: Exception) {
                    dynamicsPool.lastError = err.message
                    emptyList()
                } finally {
                    arrivalSignal.trySend(1)
                }
            }.also { activeSources++ }

            // Directed Topic Dynamics pool:
            // - VIDEO filter follows user's interest keywords (NEVER hardcoded "game"!)
            // - ALL filter rotates across all 7 real domains
            val allDomains = listOf("visual", "daily", "tech", "knowledge", "music", "discussion", "game")
            val topicHint = when (filter) {
                PostContentFilter.IMAGE -> "visual"
                PostContentFilter.TEXT -> when (dynPage % 3) {
                    0 -> "knowledge"
                    1 -> "daily"
                    else -> "discussion"
                }
                PostContentFilter.VIDEO -> TopicDiscoveryPool.inferPreferredCategoryFromInterests(interestKeywords, dynPage)
                PostContentFilter.ARTICLE -> ""
                PostContentFilter.ALL -> {
                    if (interestKeywords.isNotEmpty() && dynPage % 2 == 0) {
                        TopicDiscoveryPool.inferPreferredCategoryFromInterests(interestKeywords, dynPage)
                    } else {
                        allDomains[Math.floorMod(dynPage, allDomains.size)]
                    }
                }
            }
            val everydayDef = async {
                try {
                    if (filter == PostContentFilter.ARTICLE || topicHint.isBlank()) return@async emptyList<PostFeedItem>()
                    val raw = forYouRequests.run(
                        PostRequestCoalescer.key(ownerAtStart, "topic_dyn", topicHint, dynPage.toString()),
                    ) {
                        app.biliApi.getTopicDynamicsFeed(
                            page = dynPage,
                            topicBatchSize = if (isBackgroundPrefetch) 1 else 2,
                            categoryHint = topicHint,
                            includeVideo = filter == PostContentFilter.VIDEO,
                            interestKeywords = interestKeywords,
                            accountTopicPrefs = accountTopicPrefs,
                        )
                    }
                    val mapped = raw.map {
                        SocialPostClassifier.classify(it, PostSource.DAILY, verifiedFollowedMids, localBookmarkedIds)
                    }
                    ingestBatch(PostSource.DAILY, mapped)
                    mapped
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                } finally {
                    arrivalSignal.trySend(1)
                }
            }.also { activeSources++ }

            val topicTabs = SocialPostMode.topicTabs
            val isColdInitialWave = !append && displayedForYouAll.isEmpty() && !isBackgroundPrefetch
            val pickedTopics = synchronized(bufferLock) {
                val count = when {
                    filter == PostContentFilter.ARTICLE -> 3
                    filter == PostContentFilter.VIDEO || filter == PostContentFilter.TEXT -> 0
                    isBackgroundPrefetch || isColdInitialWave -> 1
                    else -> 2
                }
                val list = (0 until count).map { idx -> topicTabs[(topicRotationCursor + idx) % topicTabs.size] }
                topicRotationCursor = (topicRotationCursor + count.coerceAtLeast(1)) % topicTabs.size
                list
            }

            val topicDefs = pickedTopics.map { topicTab ->
                async {
                    try {
                        val tPage = ((featPage - 1).coerceAtLeast(0) % 12) + 1
                        val res = forYouRequests.run(
                            PostRequestCoalescer.key(ownerAtStart, "curate", topicTab.name, tPage.toString()),
                        ) {
                            app.aiMusicService.curateBiliArticles(
                                topic = topicTab,
                                page = tPage,
                                feedbackProfile = feedback,
                                excludeIds = excludeLongIds,
                                activeFeedIds = activeLongIds,
                                targetCount = if (filter == PostContentFilter.ARTICLE) 10 else 8,
                                isAppend = append || isBackgroundPrefetch,
                                isBackgroundPrefetch = isBackgroundPrefetch,
                                markSessionDispatch = false,
                                includeCommunityDynamics = false,
                                allowOptionalAi = false,
                                dropSingleKeywordSpam = false,
                            )
                        }
                        val mapped = res.articles.map {
                            SocialPostClassifier.classify(
                                item = it.copy(categoryName = it.categoryName.ifBlank { topicTab.label }),
                                source = PostSource.FEATURED,
                                verifiedFollowedMids = verifiedFollowedMids,
                                bookmarkedGlobalIds = localBookmarkedIds,
                            )
                        }
                        ingestBatch(PostSource.FEATURED, mapped)
                        mapped
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    } finally {
                        arrivalSignal.trySend(1)
                    }
                }.also { activeSources++ }
            }

            // Count-driven progressive first paint: never wasted on empty/failed/spam sources!
            if (onPartialReady != null && !isBackgroundPrefetch) {
                var completed = 0
                var painted = false
                withTimeoutOrNull(EARLY_PAINT_TIMEOUT_MS) {
                    while (completed < activeSources) {
                        arrivalSignal.receive()
                        completed++
                        if (ownerAtStart != activeOwnerMid) break
                        if (countEligibleFilteredBuffered() >= EARLY_PAINT_MIN_ITEMS) {
                            painted = true
                            onPartialReady()
                            break
                        }
                    }
                }
                if (!painted && ownerAtStart == activeOwnerMid && countEligibleFilteredBuffered() > 0) {
                    onPartialReady()
                }
            }

            val dynBatch = dynDef.await()
            val dailyBatch = dailyDef.await()
            val featBatch = featDef.await()
            val topicBatches = topicDefs.flatMap { it.await() }
            val everyday = everydayDef.await()
            arrivalSignal.close()

            if (ownerAtStart != activeOwnerMid) return@coroutineScope

            if (dynBatch.isNotEmpty() || dailyBatch.isNotEmpty() || featBatch.isNotEmpty() ||
                topicBatches.isNotEmpty() || everyday.isNotEmpty()
            ) {
                anySucceeded = true
            }

            // Record batch-size & order invariant creator quality signals with real highQuality + pre-wave dedup!
            (dynBatch + everyday).groupBy { it.author.mid }.forEach { (mid, posts) ->
                if (mid <= 0L) return@forEach
                val evaluated = posts.map { post ->
                    val q = PostQualityScorer.score(post)
                    BiliCreatorPool.EvaluatedPost(
                        postId = post.stableId,
                        useful = q.tier != PostQualityScorer.ContentTier.C && q.contentQuality >= 0.48,
                        highQuality = q.tier == PostQualityScorer.ContentTier.S,
                        original = !post.isPlainForwardWithoutComment && q.originality >= 0.65,
                        marketing = q.tier == PostQualityScorer.ContentTier.C || q.risk >= 0.55,
                        duplicate = post.stableId in seenBeforeWave,
                        publishTimeSec = post.publishTimeSec,
                    )
                }
                BiliCreatorPool.recordEvaluatedPosts(mid, evaluated)
            }
        }
        return anySucceeded
    }

    private fun tryDeliverForYouFromPrefetchBuffer(
        seq: Int,
        ownerAtStart: Long,
        filter: PostContentFilter,
        loggedIn: Boolean,
        feedback: com.bilipure.music.domain.model.ArticleFeedbackProfile,
    ): Boolean {
        if (seq != requestSeq.get() || ownerAtStart != activeOwnerMid) return false
        val alreadyShownIds = displayedForYouAll.mapTo(HashSet()) { it.stableId }
        val alreadyShownBvids = displayedForYouAll.mapNotNull { it.videoBvid.takeIf(String::isNotBlank) }.toHashSet()
        val (featSnap, dailySnap, dynSnap) = synchronized(bufferLock) {
            pruneSeenFromBuffersLocked()
            Triple(featuredPool.buffer.toList(), dailyPool.buffer.toList(), dynamicsPool.buffer.toList())
        }
        val minAvailable = if (filter == PostContentFilter.ALL) 12 else 5
        val matchingCount = (featSnap + dailySnap + dynSnap).count { it.matchesFilter(filter) }
        if (matchingCount < minAvailable) return false

        val currentCfg = _uiState.value.algorithmConfig
        val cachedAi = if (currentCfg.aiCalibrationEnabled) {
            aiCalibrator.peekCachedScores(dynSnap + dailySnap + featSnap)
        } else {
            PostAiCalibrator.CalibrationResult()
        }

        val mix = SocialPostMixer.mixForYou(
            buildMixRequest(
                featured = featSnap,
                daily = dailySnap,
                dynamics = dynSnap,
                alreadyShownIds = alreadyShownIds,
                alreadyShownBvids = alreadyShownBvids,
                feedback = feedback,
                filter = filter,
                targetCount = 20,
                isFirstPage = false,
                previousPageTail = displayedForYouAll.takeLast(8),
                config = currentCfg,
                aiCal = cachedAi,
            ),
        )
        diagnostics.recordMix(mix)
        val freshAll = mix.items.filter { it.stableId !in alreadyShownIds && it.matchesFilter(filter) }
        val minRequired = if (filter == PostContentFilter.ALL) 10 else 5
        if (freshAll.size < minRequired) return false

        synchronized(bufferLock) {
            featuredPool.buffer.removeAll { it.stableId in mix.consumedStableIds }
            dailyPool.buffer.removeAll { it.stableId in mix.consumedStableIds }
            dynamicsPool.buffer.removeAll { it.stableId in mix.consumedStableIds }
        }
        displayedForYouAll.addAll(freshAll)
        recordDispatchedPosts(freshAll)

        val visible = displayedForYouAll.filter { it.matchesFilter(filter) }
        val anyPoolHasMore = synchronized(bufferLock) {
            !featuredPool.exhausted || !dailyPool.exhausted || !dynamicsPool.exhausted ||
                featuredPool.buffer.isNotEmpty() || dailyPool.buffer.isNotEmpty() || dynamicsPool.buffer.isNotEmpty()
        }
        _uiState.update {
            it.copy(
                items = visible,
                isLoading = false,
                isRefreshing = false,
                isLoadingMore = false,
                hasMore = anyPoolHasMore,
                isBiliLoggedIn = loggedIn,
                errorMessage = null,
            )
        }
        warmMissingAvatarsAsync(freshAll)
        warmUpcomingImagesAsync(freshAll, maxPosts = 8)
        return true
    }

    /**
     * Filter-aware next-page lookahead prefetch: counts remaining candidates matching the ACTIVE
     * [PostContentFilter], so e.g. 100 buffered videos will NOT block refilling when user chose 纯文字!
     * Strictly uses [PostLoadPurpose.BACKGROUND_PREFETCH] (ZERO external AI calls).
     */
    private fun scheduleNextPagePrefetchForYou(ownerAtStart: Long) {
        val activeFilter = _uiState.value.filter
        val minTarget = if (activeFilter == PostContentFilter.ALL) FOR_YOU_PREFETCH_MIN_BUFFER else FOR_YOU_FILTERED_PREFETCH_MIN
        val matchingBuffered = synchronized(bufferLock) {
            pruneSeenFromBuffersLocked()
            (featuredPool.buffer + dailyPool.buffer + dynamicsPool.buffer).count { it.matchesFilter(activeFilter) }
        }
        val allExhausted = synchronized(bufferLock) {
            featuredPool.exhausted && dailyPool.exhausted && dynamicsPool.exhausted
        }
        if (matchingBuffered >= minTarget || allExhausted) return
        if (prefetchNextPageJob?.isActive == true) return

        prefetchNextPageJob = scope.launch {
            prefetchMutex.withLock {
                if (ownerAtStart != activeOwnerMid) return@withLock
                val filterNow = _uiState.value.filter
                val targetNow = if (filterNow == PostContentFilter.ALL) FOR_YOU_PREFETCH_MIN_BUFFER else FOR_YOU_FILTERED_PREFETCH_MIN
                val currentMatching = synchronized(bufferLock) {
                    (featuredPool.buffer + dailyPool.buffer + dynamicsPool.buffer).count { it.matchesFilter(filterNow) }
                }
                if (currentMatching >= targetNow) return@withLock
                val loggedIn = ownerAtStart > 0L && app.cookieJar.isLoggedIn()
                val feedback = app.preferences.articleFeedbackFor(ownerAtStart)
                try {
                    fetchForYouWaveIntoBuffers(
                        ownerAtStart = ownerAtStart,
                        loggedIn = loggedIn,
                        feedback = feedback,
                        filter = filterNow,
                        append = true,
                        purpose = PostLoadPurpose.BACKGROUND_PREFETCH,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Best-effort background lookahead
                }
                val previewItems = synchronized(bufferLock) {
                    (dynamicsPool.buffer.take(3) + dailyPool.buffer.take(2) + featuredPool.buffer.take(3))
                        .filter { it.matchesFilter(filterNow) }
                }
                if (previewItems.isNotEmpty()) {
                    warmUpcomingImagesAsync(previewItems, maxPosts = 6)
                }
            }
        }
    }

    private suspend fun loadFollowingPipeline(
        seq: Int,
        ownerAtStart: Long,
        filter: PostContentFilter,
        append: Boolean,
        refillForFilter: Boolean,
    ) {
        val loggedIn = ownerAtStart > 0L && app.cookieJar.isLoggedIn()
        if (!loggedIn) {
            _uiState.update {
                it.copy(
                    items = emptyList(),
                    isLoading = false,
                    isRefreshing = false,
                    isLoadingMore = false,
                    hasMore = false,
                    isBiliLoggedIn = false,
                    errorMessage = null,
                )
            }
            return
        }

        if (!append) {
            followingOffset = ""
            followingHistoryPage = 0
            followingStreamExhausted = false
            followingHistoryExhausted = false
            followingAllItems.clear()
            exposureLedger.followingSeen.clear()
            // Sync initial wave of followings (up to 4 pages = 200 users) and continue remaining pages in background
            refreshVerifiedFollowedMidsWave(ownerAtStart, restartFromPageOne = true)
            if (followingsRegistry.snapshot().coverage == FollowingsCoverage.PARTIAL) {
                scheduleProgressiveFollowingsSync(ownerAtStart, restartFromPageOne = false)
            }
        } else if (followingsRegistry.snapshot().coverage == FollowingsCoverage.UNKNOWN) {
            refreshVerifiedFollowedMidsWave(ownerAtStart, restartFromPageOne = true)
        }

        val feedback = app.preferences.articleFeedbackFor(ownerAtStart)
        val maxWaves = if (refillForFilter) 3 else 2
        var failed = false
        var lastErr: String? = null

        for (wave in 0 until maxWaves) {
            if (seq != requestSeq.get() || ownerAtStart != activeOwnerMid) return

            val batch = mutableListOf<PostFeedItem>()
            if (!followingStreamExhausted) {
                try {
                    val (items, nextOff) = app.biliApi.followingPage(followingOffset)
                    followingOffset = nextOff
                    if (nextOff.isBlank()) followingStreamExhausted = true
                    items.forEach { raw ->
                        val signal = if (raw.isAuthorFollowed) FollowRelationSignal.FOLLOWED else FollowRelationSignal.UNKNOWN
                        if (followingsRegistry.isAllowedInFollowingFeed(raw.authorMid, signal, fromHistoryFallback = false)) {
                            batch += SocialPostClassifier.classify(
                                item = raw.copy(isSupplementalDynamic = false),
                                source = PostSource.DYNAMICS,
                                verifiedFollowedMids = verifiedFollowedMids,
                                bookmarkedGlobalIds = localBookmarkedIds,
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (err: Exception) {
                    failed = true
                    lastErr = err.message
                }
            }

            // If live stream is sparse/exhausted, supplement ONLY from verified followed creators' historical spaces
            val shouldLoadVerifiedHistory = _uiState.value.algorithmConfig.allowFollowingHistoryFallback &&
                verifiedFollowedMids.isNotEmpty() &&
                !followingHistoryExhausted &&
                (followingStreamExhausted || (batch.size < 4 && !append))

            if (shouldLoadVerifiedHistory) {
                val nextPage = followingHistoryPage + 1
                val excludeIds = (followingAllItems.map { it.rawArticle.id } + batch.map { it.rawArticle.id }).toHashSet()
                val histRaw = try {
                    app.biliApi.getFollowedCreatorsSpaceHistory(
                        followedMids = verifiedFollowedMids.toList(),
                        page = nextPage,
                        excludeIds = excludeIds,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
                if (histRaw.isNotEmpty()) {
                    followingHistoryPage = nextPage
                    histRaw.forEach { raw ->
                        if (followingsRegistry.isAllowedInFollowingFeed(raw.authorMid, FollowRelationSignal.FOLLOWED, fromHistoryFallback = true)) {
                            batch += SocialPostClassifier.classify(
                                item = raw,
                                source = PostSource.FOLLOWING_HISTORY,
                                verifiedFollowedMids = verifiedFollowedMids,
                                bookmarkedGlobalIds = localBookmarkedIds,
                            )
                        }
                    }
                } else {
                    followingHistoryExhausted = true
                }
            }

            val existingIds = followingAllItems.mapTo(HashSet()) { it.stableId }
            val accepted = SocialPostMixer.filterStrictFollowing(
                items = batch.filter { it.stableId !in exposureLedger.followingSeen },
                verifiedFollowedMids = verifiedFollowedMids,
                feedback = feedback,
                filter = PostContentFilter.ALL,
                alreadyDisplayedStableIds = existingIds,
                followingsRegistry = followingsRegistry,
            )
            accepted.forEach { exposureLedger.followingSeen.add(it.stableId) }
            if (accepted.isNotEmpty()) {
                followingAllItems.addAll(accepted)
                followingAllItems.sortByDescending { it.publishTimeSec }
            }

            val visible = followingAllItems.filter { it.matchesFilter(filter) }
            val more = !followingStreamExhausted || (!followingHistoryExhausted && verifiedFollowedMids.isNotEmpty())

            _uiState.update {
                it.copy(
                    items = visible,
                    isLoading = false,
                    isRefreshing = false,
                    isLoadingMore = false,
                    hasMore = more,
                    isBiliLoggedIn = true,
                    errorMessage = if (failed && visible.isEmpty()) (lastErr ?: "关注动态加载失败，请重试") else null,
                )
            }

            warmMissingAvatarsAsync(visible)

            if (visible.size >= 8 || !more) break
        }
    }

    private suspend fun loadTopicPipeline(
        seq: Int,
        ownerAtStart: Long,
        tab: ArticleTopicTab,
        filter: PostContentFilter,
        append: Boolean,
        isManualRefresh: Boolean,
        refillForFilter: Boolean,
    ) {
        val cache = topicCaches.getOrPut(tab) { TopicFeedCache() }
        val feedback = app.preferences.articleFeedbackFor(ownerAtStart)

        if (!append) {
            if (isManualRefresh) {
                cache.page = (cache.page % 24) + 1
                if (!cache.hasMore) cache.cursor = ""
                cache.hasMore = true
                cache.prefetchBuffer.clear()
            } else if (cache.rawItems.isNotEmpty()) {
                val visible = cache.rawItems.filter { it.matchesFilter(filter) }
                _uiState.update {
                    it.copy(items = visible, isLoading = false, isRefreshing = false, hasMore = cache.hasMore)
                }
                scheduleNextPagePrefetchTopic(ownerAtStart, tab)
                if (visible.size >= 6 || !cache.hasMore) return
            }
        } else if (!refillForFilter && cache.prefetchBuffer.isNotEmpty()) {
            val existingIds = cache.rawItems.mapTo(HashSet()) { it.stableId }
            val ready = synchronized(bufferLock) {
                val eligible = cache.prefetchBuffer.filter {
                    SocialPostMixer.passesSafetyAndFeedback(it, feedback, _uiState.value.algorithmConfig) &&
                        it.stableId !in existingIds &&
                        !isBlockedBySession(it)
                }
                val matched = eligible.filter { it.matchesFilter(filter) }
                val matchedIds = matched.mapTo(HashSet()) { it.stableId }
                cache.prefetchBuffer.removeAll { it.stableId in matchedIds || isBlockedBySession(it) }
                matched
            }
            if (ready.isNotEmpty()) {
                cache.rawItems.addAll(ready)
                recordDispatchedPosts(ready)
                val visible = cache.rawItems.filter { it.matchesFilter(filter) }
                _uiState.update {
                    it.copy(
                        items = visible,
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        hasMore = cache.hasMore,
                        errorMessage = null,
                    )
                }
                warmMissingAvatarsAsync(ready)
                warmUpcomingImagesAsync(ready, maxPosts = 8)
                scheduleNextPagePrefetchTopic(ownerAtStart, tab)
                return
            }
        }

        val isStrictTopicTab = tab in SocialPostMode.directTopicTabs
        val maxWaves = if (refillForFilter || isStrictTopicTab) 3 else 1
        val currentCfg = _uiState.value.algorithmConfig
        val loggedIn = _uiState.value.isBiliLoggedIn
        val topicHint = when (tab) {
            ArticleTopicTab.GAME -> "game"
            ArticleTopicTab.ACG -> "visual"
            ArticleTopicTab.STUDY -> "knowledge"
            ArticleTopicTab.FOOD -> "daily"
            ArticleTopicTab.TECH -> "tech"
            else -> "daily"
        }

        for (wave in 0 until maxWaves) {
            if (seq != requestSeq.get() || ownerAtStart != activeOwnerMid) return

            val (res, topicDynRaw, followedHistRaw) = coroutineScope {
                val colDef = async {
                    app.aiMusicService.curateBiliArticles(
                        topic = tab,
                        page = cache.page,
                        feedbackProfile = feedback,
                        excludeIds = sessionSeenArticleLongIds.toSet(),
                        activeFeedIds = cache.rawItems.mapTo(HashSet()) { it.rawArticle.id },
                        dynamicOffset = cache.cursor,
                        targetCount = if (isStrictTopicTab) 22 else 16,
                        isAppend = append,
                        markSessionDispatch = false,
                        includeCommunityDynamics = !isStrictTopicTab,
                        allowOptionalAi = false,
                        dropSingleKeywordSpam = tab == ArticleTopicTab.ACG,
                    )
                }
                val dynTopicDef = async {
                    runCatching {
                        app.biliApi.getTopicDynamicsFeed(
                            page = cache.page,
                            topicBatchSize = 2,
                            categoryHint = topicHint,
                            includeVideo = filter == PostContentFilter.ALL || filter == PostContentFilter.VIDEO,
                            interestKeywords = scopedLongTermKeywords(_uiState.value.algorithmConfig, 6),
                            accountTopicPrefs = accountPrefs.snapshotTopicPrefs(),
                        )
                    }.getOrDefault(emptyList())
                }
                val followedTopicDef = if (loggedIn && verifiedFollowedMids.isNotEmpty()) {
                    async<List<BiliArticleItem>> {
                        runCatching {
                            val rotated = verifiedFollowedMids.toList().shuffled()
                            val rawHist = app.biliApi.getFollowedCreatorsSpaceHistory(
                                followedMids = rotated,
                                page = cache.page,
                                excludeIds = sessionSeenArticleLongIds.toSet(),
                            )
                            val oneYearCutoffSec = (System.currentTimeMillis() / 1000L) - (370L * 86_400L)
                            rawHist
                                .filter { it.publishTimeSec <= 0L || it.publishTimeSec >= oneYearCutoffSec }
                                .map { it.copy(isAuthorFollowed = true, isSupplementalDynamic = false) }
                                .shuffled()
                        }.getOrDefault(emptyList())
                    }
                } else null

                Triple(colDef.await(), dynTopicDef.await(), followedTopicDef?.await().orEmpty())
            }
            cache.page = (cache.page % RecommendationConfig.MAX_COLUMN_RECALL_PAGE) + 1
            if (res.nextDynamicOffset.isNotBlank()) cache.cursor = res.nextDynamicOffset
            cache.hasMore = res.hasMore

            val existingIds = if (isManualRefresh && wave == 0) emptySet() else cache.rawItems.mapTo(HashSet()) { it.stableId }
            val existingBvids = if (isManualRefresh && wave == 0) emptySet() else cache.rawItems.mapNotNullTo(HashSet()) { it.videoBvid.takeIf { b -> b.isNotBlank() } }

            fun filterAccurate(items: List<PostFeedItem>): List<PostFeedItem> = items.filter { post ->
                SocialPostMixer.passesSafetyAndFeedback(post, feedback, currentCfg) &&
                    post.stableId !in existingIds &&
                    !isBlockedBySession(post) &&
                    PostQualityScorer.score(post).tier != PostQualityScorer.ContentTier.C &&
                    SocialPostTopicFilter.matchesTopicAccurately(post, tab)
            }

            val topicFeatured = filterAccurate(
                res.articles.map {
                    SocialPostClassifier.classify(it, PostSource.FEATURED, verifiedFollowedMids, localBookmarkedIds)
                },
            )
            val topicDaily = filterAccurate(
                topicDynRaw.map {
                    SocialPostClassifier.classify(it, PostSource.DAILY, verifiedFollowedMids, localBookmarkedIds)
                },
            )
            val memoryFollowedTopic = synchronized(bufferLock) {
                (dynamicsPool.buffer + displayedForYouAll)
                    .filter { it.author.isFollowedVerified }
                    .toList()
            }
            val topicFollowedDyn = filterAccurate(
                (
                    followedHistRaw.map {
                        SocialPostClassifier.classify(it, PostSource.FOLLOWING_HISTORY, verifiedFollowedMids, localBookmarkedIds)
                    } + memoryFollowedTopic
                    ).distinctBy { it.stableId }.shuffled(),
            )

            // Apply the EXACT SAME ForYou recommendation & mixing algorithm inside this topic partition!
            val mix = SocialPostMixer.mixForYou(
                buildMixRequest(
                    featured = topicFeatured,
                    daily = topicDaily,
                    dynamics = topicFollowedDyn,
                    alreadyShownIds = existingIds,
                    alreadyShownBvids = existingBvids,
                    feedback = feedback,
                    filter = filter,
                    targetCount = 18,
                    isFirstPage = !append && wave == 0 && cache.rawItems.isEmpty(),
                    previousPageTail = if (append || cache.rawItems.isNotEmpty()) cache.rawItems.takeLast(8) else emptyList(),
                    config = currentCfg,
                ),
            )
            val matchedNow = mix.items
            val allWaveCandidates = (topicFeatured + topicDaily + topicFollowedDyn).distinctBy { it.stableId }
            val heldBack = allWaveCandidates.filter { it.stableId !in mix.consumedStableIds && !it.matchesFilter(filter) }
            if (heldBack.isNotEmpty()) {
                heldBack.forEach { exposureLedger.mark(it.stableId, PostExposureLedger.Stage.BUFFERED) }
                synchronized(bufferLock) { cache.prefetchBuffer.addAll(heldBack) }
            }

            if (isManualRefresh && wave == 0) {
                if (matchedNow.isNotEmpty()) {
                    cache.rawItems.clear()
                    cache.rawItems.addAll(matchedNow)
                    recordDispatchedPosts(matchedNow)
                }
            } else if (matchedNow.isNotEmpty()) {
                cache.rawItems.addAll(matchedNow)
                recordDispatchedPosts(matchedNow)
            } else if (append) {
                lastEmptyLoadMoreAtMs.set(System.currentTimeMillis())
            }

            val visible = cache.rawItems.filter { it.matchesFilter(filter) }
            _uiState.update {
                it.copy(
                    items = visible,
                    isLoading = false,
                    isRefreshing = false,
                    isLoadingMore = false,
                    hasMore = cache.hasMore,
                    errorMessage = if (visible.isEmpty() && allWaveCandidates.isEmpty() && !cache.hasMore && res.summaryHint.contains("失败")) {
                        res.summaryHint
                    } else null,
                )
            }

            warmMissingAvatarsAsync(visible)
            warmUpcomingImagesAsync(matchedNow.ifEmpty { visible }, maxPosts = 8)
            val enoughNow = if (append) matchedNow.size >= 6 else visible.size >= 8
            if ((!refillForFilter && !isStrictTopicTab) || enoughNow || !cache.hasMore) break
        }

        if (seq == requestSeq.get() && ownerAtStart == activeOwnerMid && cache.hasMore) {
            scheduleNextPagePrefetchTopic(ownerAtStart, tab)
        }
    }

    private fun scheduleNextPagePrefetchTopic(ownerAtStart: Long, tab: ArticleTopicTab) {
        val cache = topicCaches[tab] ?: return
        val activeFilter = _uiState.value.filter
        val matching = synchronized(bufferLock) { cache.prefetchBuffer.count { it.matchesFilter(activeFilter) } }
        if (!cache.hasMore || matching >= 8) return
        if (prefetchNextPageJob?.isActive == true) return

        prefetchNextPageJob = scope.launch {
            prefetchMutex.withLock {
                if (ownerAtStart != activeOwnerMid || !cache.hasMore) return@withLock
                val feedback = app.preferences.articleFeedbackFor(ownerAtStart)
                val isStrictTopicTab = tab in SocialPostMode.directTopicTabs
                val res = runCatching {
                    app.aiMusicService.curateBiliArticles(
                        topic = tab,
                        page = cache.page,
                        feedbackProfile = feedback,
                        excludeIds = sessionSeenArticleLongIds.toSet(),
                        activeFeedIds = cache.rawItems.mapTo(HashSet()) { it.rawArticle.id },
                        dynamicOffset = cache.cursor,
                        targetCount = if (isStrictTopicTab) 22 else 16,
                        isAppend = true,
                        isBackgroundPrefetch = true,
                        markSessionDispatch = false,
                        includeCommunityDynamics = !isStrictTopicTab,
                        allowOptionalAi = false,
                    )
                }.getOrNull() ?: return@withLock
                if (ownerAtStart != activeOwnerMid) return@withLock

                cache.page = (cache.page % RecommendationConfig.MAX_COLUMN_RECALL_PAGE) + 1
                if (res.nextDynamicOffset.isNotBlank()) cache.cursor = res.nextDynamicOffset
                cache.hasMore = res.hasMore

                val fresh = res.articles.map {
                    SocialPostClassifier.classify(it, PostSource.TOPIC, verifiedFollowedMids, localBookmarkedIds)
                }.filter { post ->
                    SocialPostMixer.passesSafetyAndFeedback(post, feedback, _uiState.value.algorithmConfig) &&
                        PostQualityScorer.score(post).tier != PostQualityScorer.ContentTier.C &&
                        SocialPostTopicFilter.matchesTopicAccurately(post, tab)
                }
                if (fresh.isNotEmpty()) {
                    synchronized(bufferLock) {
                        cache.prefetchBuffer.addAll(fresh)
                    }
                    warmUpcomingImagesAsync(fresh, maxPosts = 6)
                }
            }
        }
    }

    private fun recordDispatchedPosts(items: List<PostFeedItem>) {
        if (items.isEmpty()) return
        val recPairs = ArrayList<Pair<String, String>>(items.size)
        for (item in items) {
            exposureLedger.mark(item.stableId, PostExposureLedger.Stage.DISPATCHED)
            sessionSeenStableIds.add(item.stableId)
            val cid = item.rawArticle.canonicalRecId
            val sid = item.rawArticle.secondaryRecId
            if (cid.isNotBlank()) sessionSeenCanonicalIds.add(cid)
            if (sid.isNotBlank()) sessionSeenCanonicalIds.add(sid)
            if (item.videoBvid.isNotBlank()) sessionSeenVideoBvids.add(item.videoBvid)
            if (item.rawArticle.id > 0L) sessionSeenArticleLongIds.add(item.rawArticle.id)
            recPairs += cid to sid

            val fp = SocialPostMixer.fingerprintOf(item)
            if (fp.normTitle.length >= 6 || fp.coverKey.isNotBlank()) {
                synchronized(seenFpLock) {
                    sessionSeenFingerprints.addFirst(fp)
                    while (sessionSeenFingerprints.size > MAX_SESSION_FINGERPRINTS) {
                        sessionSeenFingerprints.removeLast()
                    }
                }
            }
            if (fp.normTitle.length < 8) {
                val mfp = SocialPostMixer.mediaFingerprintOf(item)
                if (mfp.isNotBlank()) sessionSeenMediaFingerprints.add(mfp)
            }
        }
        // Sync dispatched IDs into RecommendationEngine so 1st-floor & 2nd-floor Post Zones never repeat each other!
        app.recommendationEngine.markDispatchedBatch(RecContentType.ARTICLE, recPairs)
    }

    private fun snapshotSessionFingerprints(): List<ContentSimilarity.ContentFingerprint> =
        synchronized(seenFpLock) { ArrayList(sessionSeenFingerprints) }

    private fun isBlockedBySession(post: PostFeedItem): Boolean {
        val cfg = _uiState.value.algorithmConfig
        val exposedCooldownMs = PostExposureLedger.exposedCooldownMsFromDays(cfg.cooldownExposedDays)
        val readCooldownMs = PostExposureLedger.readCooldownMsFromDays(cfg.cooldownReadDays)
        val engagedCooldownMs = PostExposureLedger.engagedCooldownMsFromDays(cfg.cooldownReadDays)
        if (exposureLedger.isCoolingDown(
                id = post.stableId,
                exposedCooldownMs = exposedCooldownMs,
                readCooldownMs = readCooldownMs,
                engagedCooldownMs = engagedCooldownMs,
            )
        ) {
            return true
        }
        val mediaFp = SocialPostMixer.mediaFingerprintOf(post)
        if (mediaFp.isNotBlank() && post.title.length < 8 && post.bodyText.length < 8 &&
            (mediaFp in sessionSeenMediaFingerprints || exposureLedger.isMediaFingerprintCoolingDown(mediaFp, readCooldownMs = readCooldownMs))
        ) {
            return true
        }
        if (post.stableId in sessionSeenStableIds) return true
        val isSubstantiveQuote = post.contentType == PostContentType.QUOTE && !post.isPlainForwardWithoutComment
        val cid = post.rawArticle.canonicalRecId
        val sid = if (isSubstantiveQuote) "" else post.rawArticle.secondaryRecId
        if (cid.isNotBlank() && cid in sessionSeenCanonicalIds) return true
        if (sid.isNotBlank() && sid in sessionSeenCanonicalIds) return true
        if (!isSubstantiveQuote && post.videoBvid.isNotBlank() && post.videoBvid in sessionSeenVideoBvids) return true
        if (!isSubstantiveQuote) {
            val fp = SocialPostMixer.fingerprintOf(post)
            val isArticle = post.contentType == PostContentType.ARTICLE
            if (fp.coverKey.isNotBlank() || fp.normTitle.length >= 24 || (isArticle && fp.normTitle.length >= 8)) {
                val fps = snapshotSessionFingerprints()
                if (fps.any { existing ->
                        (fp.coverKey.isNotBlank() && fp.coverKey == existing.coverKey && fp.normTitle.isNotBlank() && fp.normTitle == existing.normTitle) ||
                            (fp.authorMid > 0L && fp.authorMid == existing.authorMid && ContentSimilarity.isNearDuplicate(fp, existing)) ||
                            ((isArticle || (fp.normTitle.length >= 24 && existing.normTitle.length >= 24)) && ContentSimilarity.isNearDuplicate(fp, existing))
                    }
                ) return true
            }
        }
        return false
    }

    private fun pruneSeenFromBuffersLocked() {
        featuredPool.buffer.removeAll { isBlockedBySession(it) }
        dailyPool.buffer.removeAll { isBlockedBySession(it) }
        dynamicsPool.buffer.removeAll { isBlockedBySession(it) }
    }

    private fun warmUpcomingImagesAsync(items: List<PostFeedItem>, maxPosts: Int = 8) {
        if (items.isEmpty()) return
        val onWifi = isOnWifiNetwork()
        val budget = if (!onWifi) (maxPosts / 2).coerceAtLeast(3) else maxPosts
        val avatarUrls = ArrayList<String>(budget)
        val thumbPairs = ArrayList<Pair<String, Int>>(budget * 2)
        for (post in items.take(budget)) {
            val avatar = SocialPostClassifier.toBiliAvatarUrl(post.author.avatarUrl, 96)
            if (avatar.isNotBlank()) {
                if (warmedImageUrls.size > MAX_WARMED_IMAGE_URLS) warmedImageUrls.clear()
                if (warmedImageUrls.add(avatar)) avatarUrls += avatar
            }
            val mediaLimit = if (!onWifi) 1 else 2
            val targetPx = if (post.media.size == 1) 760 else if (post.media.size == 2) 480 else 380
            post.media.take(mediaLimit).forEach { m ->
                val thumb = m.thumbnailUrl.ifBlank { m.url }
                if (thumb.isNotBlank() && !m.isGif && warmedImageUrls.add(thumb)) {
                    thumbPairs += thumb to targetPx
                }
            }
        }
        if (avatarUrls.isEmpty() && thumbPairs.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            val loader = runCatching { Coil.imageLoader(app) }.getOrNull() ?: return@launch
            // Warm all tiny 96x96 WebP avatars FIRST so avatars snap on frame 0 before heavy photos queue
            for (url in avatarUrls) {
                runCatching {
                    loader.enqueue(
                        ImageRequest.Builder(app)
                            .data(url)
                            .size(Size(96, 96))
                            .scale(Scale.FILL)
                            .precision(Precision.INEXACT)
                            .memoryCacheKey(url)
                            .diskCacheKey(url)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .build()
                    )
                }
            }
            for ((url, targetPx) in thumbPairs) {
                runCatching {
                    loader.enqueue(
                        ImageRequest.Builder(app)
                            .data(url)
                            .size(Size(targetPx, targetPx))
                            .scale(Scale.FILL)
                            .precision(Precision.INEXACT)
                            .memoryCacheKey(url)
                            .diskCacheKey(url)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .build()
                    )
                }
            }
        }
    }

    /**
     * Fetches one bounded wave (up to 4 pages = 200 followings) into [followingsRegistry].
     * Sets [FollowingsCoverage.COMPLETE] ONLY when the API genuinely reaches the final page with zero errors.
     */
    private suspend fun refreshVerifiedFollowedMidsWave(
        ownerMid: Long,
        restartFromPageOne: Boolean,
        maxPagesThisWave: Int = 4,
    ) {
        if (ownerMid <= 0L || !app.cookieJar.isLoggedIn() || ownerMid != activeOwnerMid) return
        followingsRegistry.syncWave(
            ownerMid = ownerMid,
            restartFromPageOne = restartFromPageOne,
            maxPagesThisWave = maxPagesThisWave,
            maxTotalPagesCap = 25,
        ) { page ->
            try {
                if (ownerMid != activeOwnerMid) return@syncWave null
                val (list, hasMore) = app.biliApi.getUserFollowings(ownerMid, page = page, pageSize = 50)
                list.map { it.mid } to hasMore
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }

    /**
     * Continues syncing remaining followings pages (for users following 200..1000+ UPs) politely
     * in background waves without blocking first paint or bursting hundreds of requests.
     */
    private fun scheduleProgressiveFollowingsSync(ownerMid: Long, restartFromPageOne: Boolean) {
        if (ownerMid <= 0L || !app.cookieJar.isLoggedIn()) return
        followingsSyncJob?.cancel()
        followingsSyncJob = scope.launch {
            var restart = restartFromPageOne
            repeat(6) {
                if (ownerMid != activeOwnerMid) return@launch
                refreshVerifiedFollowedMidsWave(ownerMid, restartFromPageOne = restart, maxPagesThisWave = 4)
                restart = false
                if (followingsRegistry.snapshot().coverage == FollowingsCoverage.COMPLETE) return@launch
                kotlinx.coroutines.delay(180L)
            }
        }
    }

    private fun warmMissingAvatarsAsync(items: List<PostFeedItem>) {
        val missingMids = items
            .asSequence()
            .filter { it.author.avatarUrl.isBlank() && it.author.mid > 0L }
            .map { it.author.mid }
            .distinct()
            .take(6)
            .toList()
        if (missingMids.isEmpty()) return

        avatarWarmJob?.cancel()
        avatarWarmJob = scope.launch {
            val resolved = runCatching { app.biliApi.batchResolveAuthorFaces(missingMids) }.getOrDefault(emptyMap())
            if (resolved.isEmpty()) return@launch
            applyResolvedAvatars(resolved)
        }
    }

    private fun applyResolvedAvatars(faces: Map<Long, String>) {
        fun patch(list: MutableList<PostFeedItem>) {
            for (i in list.indices) {
                val p = list[i]
                if (p.author.avatarUrl.isBlank()) {
                    val f = faces[p.author.mid]
                    if (!f.isNullOrBlank()) {
                        list[i] = p.copy(
                            author = p.author.copy(avatarUrl = f),
                            rawArticle = p.rawArticle.copy(authorAvatar = f),
                        )
                    }
                }
            }
        }
        patch(displayedForYouAll)
        patch(followingAllItems)
        topicCaches.values.forEach { patch(it.rawItems) }

        _uiState.update { state ->
            state.copy(
                items = state.items.map { p ->
                    val f = if (p.author.avatarUrl.isBlank()) faces[p.author.mid] else null
                    if (!f.isNullOrBlank()) {
                        p.copy(
                            author = p.author.copy(avatarUrl = f),
                            rawArticle = p.rawArticle.copy(authorAvatar = f),
                        )
                    } else p
                }
            )
        }
    }

    private fun replaceItemInMemory(updated: PostFeedItem) {
        fun patch(list: MutableList<PostFeedItem>) {
            for (i in list.indices) {
                if (list[i].stableId == updated.stableId) list[i] = updated
            }
        }
        patch(displayedForYouAll)
        patch(followingAllItems)
        topicCaches.values.forEach { patch(it.rawItems) }
        _uiState.update { state ->
            state.copy(items = state.items.map { if (it.stableId == updated.stableId) updated else it })
        }
    }

    private fun pruneByFeedback(feedback: com.bilipure.music.domain.model.ArticleFeedbackProfile) {
        displayedForYouAll.removeAll { !SocialPostMixer.passesSafetyAndFeedback(it, feedback) }
        pendingForYouBuffer.removeAll { !SocialPostMixer.passesSafetyAndFeedback(it, feedback) }
        followingAllItems.removeAll { !SocialPostMixer.passesSafetyAndFeedback(it, feedback) }
        topicCaches.values.forEach { c -> c.rawItems.removeAll { !SocialPostMixer.passesSafetyAndFeedback(it, feedback) } }
        _uiState.update { state ->
            state.copy(
                items = state.items.filter { SocialPostMixer.passesSafetyAndFeedback(it, feedback) },
                pendingTopCount = if (state.mode == SocialPostMode.ForYou) pendingForYouBuffer.size else 0,
            )
        }
    }

    private fun cachedItemsFor(mode: SocialPostMode, filter: PostContentFilter): List<PostFeedItem> {
        val raw = when (mode) {
            SocialPostMode.ForYou -> displayedForYouAll
            SocialPostMode.Following -> followingAllItems
            is SocialPostMode.Topic -> topicCaches[mode.tab]?.rawItems.orEmpty()
        }
        return raw.filter { it.matchesFilter(filter) }
    }

    private fun hasMoreFor(mode: SocialPostMode): Boolean = when (mode) {
        SocialPostMode.ForYou -> !featuredPool.exhausted || !dailyPool.exhausted || !dynamicsPool.exhausted
        SocialPostMode.Following -> !followingStreamExhausted || !followingHistoryExhausted
        is SocialPostMode.Topic -> topicCaches[mode.tab]?.hasMore ?: true
    }

    private fun SourcePoolState.reset() {
        page = 1
        dynamicOffset = ""
        exhausted = false
        lastError = null
        buffer.clear()
    }
}
