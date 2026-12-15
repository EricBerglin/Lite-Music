package com.bilipure.music

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.ArtistProfile
import com.bilipure.music.domain.model.BiliArticleItem
import com.bilipure.music.domain.model.BiliFavFolder
import com.bilipure.music.domain.model.BiliFollowing
import com.bilipure.music.domain.model.BiliUser
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.HomeCuratedPlaylist
import com.bilipure.music.domain.model.HomeMoodTab
import com.bilipure.music.domain.model.Playlist
import com.bilipure.music.domain.model.Track
import com.bilipure.music.ui.components.DeepSeekConfigDialog
import com.bilipure.music.ui.components.DownloadToPhoneSheet
import com.bilipure.music.ui.components.EqualizerSheet
import com.bilipure.music.ui.components.FloatingBottomNav
import com.bilipure.music.ui.components.FloatingMiniPlayer
import com.bilipure.music.ui.components.MainTab
import com.bilipure.music.ui.components.MajorSplashOverlay
import com.bilipure.music.ui.components.MultiPagePickerSheet
import com.bilipure.music.ui.components.PlaylistPickerSheet
import com.bilipure.music.ui.components.QrLoginDialog
import com.bilipure.music.ui.components.SleepTimerSheet
import com.bilipure.music.ui.components.ThemeSwitcherSheet
import com.bilipure.music.ui.components.TrackActionSheet
import com.bilipure.music.ui.components.VideoCommentsSheet
import com.bilipure.music.ui.components.WhiteCardCompactMiniPlayerPill
import com.bilipure.music.ui.components.WhiteCardFloatingDock
import com.bilipure.music.ui.screens.AiMatchScreen
import com.bilipure.music.ui.screens.ArticleSearchScreen
import com.bilipure.music.ui.screens.ArtistDetailScreen
import com.bilipure.music.ui.screens.BiliArticleColumnScreen
import com.bilipure.music.ui.screens.BiliArticleReaderScreen
import com.bilipure.music.ui.screens.BiliFavFoldersListScreen
import com.bilipure.music.ui.screens.CollectionDetailScreen
import com.bilipure.music.ui.screens.FollowingsScreen
import com.bilipure.music.ui.screens.HomeScreen
import com.bilipure.music.ui.screens.LibraryScreen
import com.bilipure.music.ui.screens.LittleTvFeedScreen
import com.bilipure.music.ui.screens.LittleTvPlayerScreen
import com.bilipure.music.ui.screens.LocalPlaylistsListScreen
import com.bilipure.music.ui.screens.NowPlayingScreen
import com.bilipure.music.ui.screens.PureWhiteHomeScreen
import com.bilipure.music.ui.screens.PureWhiteMineScreen
import com.bilipure.music.ui.screens.SearchScreen
import com.bilipure.music.ui.screens.SettingsScreen
import com.bilipure.music.ui.theme.AppLanguage
import com.bilipure.music.ui.theme.BiliPureMotion
import com.bilipure.music.ui.theme.BiliPureTheme
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.LocalPlayerHapticConfig
import com.bilipure.music.ui.theme.PlayerHapticConfig
import com.bilipure.music.ui.theme.localizedLabel
import com.bilipure.music.ui.theme.paletteFor
import com.bilipure.music.ui.theme.rememberDynamicCoverColors
import com.bilipure.music.ui.theme.tr
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private data class BiliFolderSyncUiState(
    val folderTitle: String,
    val isRunning: Boolean = true,
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val currentTrackTitle: String = "",
    val report: com.bilipure.music.core.network.BiliApiService.BiliFolderSyncReport? = null,
    val errorMessage: String? = null,
)

private data class LocalDownloadUiState(
    val trackTitle: String,
    val formatLabel: String,
    val stageText: String = "准备下载…",
    val progress: Float = 0f,
    val isRunning: Boolean = true,
    val result: com.bilipure.music.player.LocalDownloadResult? = null,
    val errorMessage: String? = null,
)

private sealed class SubPage {
    data object Search : SubPage()
    data object AiMatch : SubPage()
    data object Settings : SubPage()
    data object Liked : SubPage()
    data object Offline : SubPage()
    data object History : SubPage()
    data object LocalPlaylistsList : SubPage()
    data object BiliFavList : SubPage()
    data object Followings : SubPage()
    data class LocalPlaylist(val playlist: Playlist) : SubPage()
    data class BiliFavoriteFolder(val folder: BiliFavFolder) : SubPage()
    data class CuratedPlaylist(val curated: HomeCuratedPlaylist) : SubPage()
    data class Artist(val mid: Long) : SubPage()
    data class ArticleSearch(val initialQuery: String = "") : SubPage()
    data class ArticleReader(
        val article: BiliArticleItem,
        val scrollToComments: Boolean = false,
    ) : SubPage()
    data object LittleTv : SubPage()
    data class LittleTvPlayer(val video: BiliVideoItem) : SubPage()
}

class MainActivity : ComponentActivity() {

    private val incomingSharedText = MutableStateFlow<String?>(null)

    private val notificationPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Media playback works regardless; notification shows if granted */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashView ->
                splashView.remove()
            }
        }
        requestNotificationPermissionIfNeeded()
        handleIncomingIntent(intent)

        val app = application as BiliPureApp
        setContent {
            val themeId by app.preferences.themeId.collectAsState()
            val language by app.preferences.language.collectAsState()
            val volumeHapticEnabled by app.preferences.volumeHapticEnabled.collectAsState()
            val seekHapticEnabled by app.preferences.seekHapticEnabled.collectAsState()
            val splashCustomImagePath by app.preferences.splashCustomImagePath.collectAsState()
            val palettePreview = remember(themeId) { paletteFor(themeId) }
            var showSplash by rememberSaveable { mutableStateOf(true) }
            val hasCustomSplash = remember(splashCustomImagePath) {
                splashCustomImagePath.isNotBlank() &&
                    java.io.File(splashCustomImagePath).let { it.exists() && it.length() > 0L }
            }

            LaunchedEffect(themeId) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val mode = if (themeId.isDark) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO
                    getSystemService(UiModeManager::class.java)?.setApplicationNightMode(mode)
                }
            }

            LaunchedEffect(palettePreview.isDark, showSplash, hasCustomSplash) {
                val useDarkBars = palettePreview.isDark || (showSplash && hasCustomSplash)
                val style = if (useDarkBars) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            BiliPureTheme(themeId = themeId, language = language) {
                CompositionLocalProvider(
                    LocalPlayerHapticConfig provides PlayerHapticConfig(
                        volumeProgressiveEnabled = volumeHapticEnabled,
                        seekUniformEnabled = seekHapticEnabled,
                    ),
                ) {
                    BiliPureRootShell(
                        app = app,
                        incomingSharedText = incomingSharedText,
                        showSplash = showSplash,
                        onRequestPreviewSplash = { showSplash = true },
                        onSplashFinished = { showSplash = false },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        getSystemService(NotificationManager::class.java)?.cancel(BILI_LOGIN_RETURN_NOTIFICATION_ID)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!text.isNullOrBlank()) {
                incomingSharedText.value = text
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

private const val BILI_LOGIN_RETURN_NOTIFICATION_ID = 8931
private const val BILI_LOGIN_RETURN_CHANNEL = "bili_login_return"

private fun showBiliLoginReturnNotification(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return

    val notifications = context.getSystemService(NotificationManager::class.java) ?: return
    if (!notifications.areNotificationsEnabled()) return
    notifications.createNotificationChannel(
        NotificationChannel(BILI_LOGIN_RETURN_CHANNEL, "哔哩哔哩登录", NotificationManager.IMPORTANCE_HIGH),
    )

    val returnIntent = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    val returnAction = PendingIntent.getActivity(
        context,
        BILI_LOGIN_RETURN_NOTIFICATION_ID,
        returnIntent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val notification = Notification.Builder(context, BILI_LOGIN_RETURN_CHANNEL)
        .setSmallIcon(android.R.drawable.stat_notify_sync)
        .setContentTitle("哔哩哔哩授权成功")
        .setContentText("点此返回 Lite Music")
        .setContentIntent(returnAction)
        .setAutoCancel(true)
        .setTimeoutAfter(120_000L)
        .build()
    notifications.notify(BILI_LOGIN_RETURN_NOTIFICATION_ID, notification)
}

@Composable
private fun BiliPureRootShell(
    app: BiliPureApp,
    incomingSharedText: MutableStateFlow<String?>,
    showSplash: Boolean,
    onRequestPreviewSplash: () -> Unit,
    onSplashFinished: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()

    val themeId by app.preferences.themeId.collectAsState()
    val language by app.preferences.language.collectAsState()
    val playerStyle by app.preferences.playerStyle.collectAsState()
    val preferredQuality by app.preferences.audioQuality.collectAsState()
    val autoPlayNext by app.preferences.autoPlayNext.collectAsState()
    val cleanTitleEnabled by app.preferences.cleanTitleEnabled.collectAsState()
    val volumeHapticEnabled by app.preferences.volumeHapticEnabled.collectAsState()
    val seekHapticEnabled by app.preferences.seekHapticEnabled.collectAsState()
    val ambientBgEnabled by app.preferences.ambientBgEnabled.collectAsState()
    val glassEffectEnabled by app.preferences.glassEffectEnabled.collectAsState()
    val splashDurationMs by app.preferences.splashDurationMs.collectAsState()
    val splashCustomImagePath by app.preferences.splashCustomImagePath.collectAsState()
    val splashCustomSlogan by app.preferences.splashCustomSlogan.collectAsState()
    val splashShowLogo by app.preferences.splashShowLogo.collectAsState()
    val splashShowSlogan by app.preferences.splashShowSlogan.collectAsState()
    val splashHapticEnabled by app.preferences.splashHapticEnabled.collectAsState()
    val showLyricTranslation by app.preferences.showLyricTranslation.collectAsState()
    val autoAiLyrics by app.preferences.autoAiLyrics.collectAsState()
    val searchHistory by app.preferences.searchHistory.collectAsState()
    val articleSearchHistory by app.preferences.articleSearchHistory.collectAsState()
    val playlistOrder by app.preferences.playlistOrder.collectAsState()
    val articleFeedback by app.preferences.articleFeedback.collectAsState()
    val deepSeekApiKey by app.preferences.deepSeekApiKey.collectAsState()
    val deepSeekBaseUrl by app.preferences.deepSeekBaseUrl.collectAsState()
    val deepSeekModel by app.preferences.deepSeekModel.collectAsState()
    val deepSeekCustomModel by app.preferences.deepSeekCustomModel.collectAsState()
    val isDeepSeekConfigured = deepSeekApiKey.isNotBlank()
    val aiProviderLabel = com.bilipure.music.core.ai.DeepSeekClient.detectProviderLabel(deepSeekBaseUrl)
    val deepSeekModelDisplayLabel = if (aiProviderLabel == "DeepSeek") {
        deepSeekCustomModel.ifBlank { deepSeekModel.displayName }
    } else {
        "$aiProviderLabel · ${deepSeekCustomModel.ifBlank { deepSeekModel.shortLabel }}"
    }
    val deepSeekModelShortLabel = deepSeekCustomModel.ifBlank { deepSeekModel.shortLabel }

    val playbackState by app.playerController.state.collectAsState()
    val favorites by app.libraryRepository.favorites.collectAsState()
    val favoriteKeys by app.libraryRepository.favoriteKeys.collectAsState()
    val history by app.libraryRepository.history.collectAsState()
    val localPlaylists by app.libraryRepository.playlists.collectAsState()
    val offlineRecords by app.libraryRepository.offlineRecords.collectAsState()
    val offlineMap by app.libraryRepository.offlineMap.collectAsState()
    val downloadProgressMap by app.offlineCacheManager.downloadingProgress.collectAsState()
    val streamCacheStats by app.streamCacheManager.stats.collectAsState()
    val streamCachedEntries by app.streamCacheManager.cachedEntries.collectAsState()
    val streamCacheLimitMb by app.preferences.streamCacheLimitMb.collectAsState()

    // Unified time-sorted Cached Music list (auto-cached played songs + any legacy offline files, newest first)
    val cachedMusicTracks = remember(streamCachedEntries, offlineRecords, history, favorites) {
        val knownTracks = buildList {
            addAll(history)
            addAll(favorites)
            offlineRecords.forEach { add(it.track) }
        }
        val autoPairs = app.streamCacheManager.resolveDisplayTracks(streamCachedEntries, knownTracks)
        val legacyPairs = offlineRecords.map { it.track to it.downloadedAt }
        val latestByKey = LinkedHashMap<String, Pair<Track, Long>>()
        (autoPairs + legacyPairs)
            .sortedByDescending { it.second }
            .forEach { pair ->
                val k = pair.first.uniqueKey
                if (!latestByKey.containsKey(k)) {
                    latestByKey[k] = pair
                }
            }
        latestByKey.values.map { it.first }
    }
    val allCachedKeys = remember(cachedMusicTracks, offlineMap) {
        offlineMap.keys + cachedMusicTracks.map { it.uniqueKey }
    }
    val totalCachedMusicBytes = streamCacheStats.totalBytes + app.libraryRepository.totalOfflineSizeBytes()

    val sharedText by incomingSharedText.collectAsState()

    var selectedTab by remember { mutableStateOf(MainTab.HOME) }
    var subPage by remember { mutableStateOf<SubPage?>(null) }
    var returnSubPageAfterArtist by remember { mutableStateOf<SubPage?>(null) }
    var returnSubPageAfterArticleReader by remember { mutableStateOf<SubPage?>(null) }
    var showNowPlaying by remember { mutableStateOf(false) }

    // 2-page HorizontalPager on Home: Page 0 = Bilibili Graphic Column (left), Page 1 = Music Home (default)
    val homePagerState = rememberPagerState(initialPage = 1, pageCount = { 2 })

    // Bilibili Graphic Column (DeepSeek search & curation + infinite scroll & anti-duplicate tracking) state
    var articleTopic by remember { mutableStateOf(ArticleTopicTab.ALL) }
    var articleItems by remember { mutableStateOf<List<BiliArticleItem>>(emptyList()) }
    var articleSummaryHint by remember { mutableStateOf("") }
    var articleUsedAi by remember { mutableStateOf(false) }
    var isArticlesLoading by remember { mutableStateOf(false) }
    var isArticlesLoadingMore by remember { mutableStateOf(false) }
    var hasMoreArticles by remember { mutableStateOf(true) }
    var articlePage by remember { mutableStateOf(1) }
    var articleDynamicOffset by remember { mutableStateOf("") }
    var articleSearchInput by remember { mutableStateOf("") }
    var activeArticleSearch by remember { mutableStateOf("") }
    var articleSearchPage by remember { mutableStateOf(1) }
    var articleRequestSeq by remember { mutableStateOf(0) }
    // Dedicated Post Search screen state (persists seamlessly when reading a post and returning)
    var dedicatedArticleSearchQuery by remember { mutableStateOf("") }
    var dedicatedArticleActiveQuery by remember { mutableStateOf("") }
    var dedicatedArticleSearchResults by remember { mutableStateOf<List<BiliArticleItem>>(emptyList()) }
    var dedicatedArticleSearchHint by remember { mutableStateOf("") }
    var dedicatedArticleSearchUsedAi by remember { mutableStateOf(false) }
    var dedicatedArticleSearchLoading by remember { mutableStateOf(false) }
    var dedicatedArticleSearchLoadingMore by remember { mutableStateOf(false) }
    var dedicatedArticleSearchHasMore by remember { mutableStateOf(true) }
    var dedicatedArticleSearchPage by remember { mutableStateOf(1) }
    var dedicatedArticleSearchError by remember { mutableStateOf<String?>(null) }
    var dedicatedArticleSearchSeq by remember { mutableStateOf(0) }
    // Remembers advancing page cursor per topic so every pull-to-refresh surfaces brand-new posts
    val articleTopicRefreshCursors = remember { mutableStateMapOf<ArticleTopicTab, Int>() }

    // Home feed & AI Curation state
    var selectedHomeMood by remember { mutableStateOf(HomeMoodTab.ALL) }
    var recommendations by remember { mutableStateOf<List<Track>>(emptyList()) }
    var ranking by remember { mutableStateOf<List<Track>>(emptyList()) }
    var moodRanking by remember { mutableStateOf<List<Track>>(emptyList()) }
    var aiCuratedPlaylists by remember { mutableStateOf<List<HomeCuratedPlaylist>>(emptyList()) }
    var aiTasteSummary by remember { mutableStateOf<String?>(null) }
    var isAiCurating by remember { mutableStateOf(false) }
    var homeLoading by remember { mutableStateOf(true) }
    var homeError by remember { mutableStateOf<String?>(null) }

    // Pure White Card Home dedicated 4x10 single-track streams + independent AI Mix taste engine
    var isPureWhitePullRefreshing by remember { mutableStateOf(false) }
    var aiMixTasteTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var jpTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var jpPage by remember { mutableStateOf(1) }
    var isRefreshingJp by remember { mutableStateOf(false) }
    var englishChartTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var enPage by remember { mutableStateOf(1) }
    var isRefreshingEn by remember { mutableStateOf(false) }
    var instrumentalChartTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var instPage by remember { mutableStateOf(1) }
    var isRefreshingInst by remember { mutableStateOf(false) }
    var chineseChartTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var cnPage by remember { mutableStateOf(1) }
    var isRefreshingCn by remember { mutableStateOf(false) }

    // Bilibili account & cloud favorites / followings
    var currentUser by remember { mutableStateOf<BiliUser?>(null) }
    var biliFavFolders by remember { mutableStateOf<List<BiliFavFolder>>(emptyList()) }
    var loadingFavFolders by remember { mutableStateOf(false) }
    var followings by remember { mutableStateOf<List<BiliFollowing>>(emptyList()) }
    var followingsPage by remember { mutableStateOf(1) }
    var followingsHasMore by remember { mutableStateOf(false) }
    var loadingFollowings by remember { mutableStateOf(false) }

    // Subpage dynamic content
    var subPageTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var subPageLoading by remember { mutableStateOf(false) }
    var artistProfile by remember { mutableStateOf<ArtistProfile?>(null) }

    // Sheets & Dialogs
    var actionSheetTrack by remember { mutableStateOf<Track?>(null) }
    var playlistPickerTrack by remember { mutableStateOf<Track?>(null) }
    var multiPageTrack by remember { mutableStateOf<Track?>(null) }
    var multiPageList by remember { mutableStateOf<List<Track>>(emptyList()) }
    var multiPageLoading by remember { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var showThemeSwitcher by remember { mutableStateOf(false) }
    var showQrLogin by remember { mutableStateOf(false) }
    var showDeepSeekConfig by remember { mutableStateOf(false) }
    var biliFolderSyncUi by remember { mutableStateOf<BiliFolderSyncUiState?>(null) }
    var biliFolderSyncJob by remember { mutableStateOf<Job?>(null) }
    var downloadSheetTrack by remember { mutableStateOf<Track?>(null) }
    var localDownloadUi by remember { mutableStateOf<LocalDownloadUiState?>(null) }
    var localDownloadJob by remember { mutableStateOf<Job?>(null) }
    var commentsTrack by remember { mutableStateOf<Track?>(null) }

    fun loadHomeFeed(mood: HomeMoodTab = selectedHomeMood) {
        scope.launch {
            homeLoading = true
            homeError = null
            if (mood == HomeMoodTab.ALL) {
                runCatching {
                    coroutineScope {
                        val recJob = async { app.biliApi.getMusicRecommendations() }
                        val rankJob = async { app.biliApi.getMusicRanking() }
                        recJob.await() to rankJob.await()
                    }
                }.onSuccess { (recs, ranks) ->
                    recommendations = recs
                    ranking = ranks
                }.onFailure { err ->
                    homeError = err.message ?: "网络连接失败"
                }
            } else {
                runCatching {
                    val isGuest = !app.cookieJar.isLoggedIn()
                    val pg = if (isGuest) (1..4).random() else 1
                    val list = app.biliApi.searchTracks(mood.searchKeyword, page = pg)
                    if (isGuest) list.shuffled() else list
                }.onSuccess { list ->
                    moodRanking = list
                }.onFailure { err ->
                    homeError = err.message ?: "网络连接失败"
                }
            }
            homeLoading = false
        }
    }

    fun runHomeAiCuration(mood: HomeMoodTab = selectedHomeMood, userTriggered: Boolean = false) {
        if (!isDeepSeekConfigured) {
            if (userTriggered) {
                showDeepSeekConfig = true
                Toast.makeText(context, "配置 DeepSeek API Key 即可根据你的歌单 AI 智能推荐", Toast.LENGTH_LONG).show()
            }
            return
        }
        if (isAiCurating) return
        scope.launch {
            isAiCurating = true
            runCatching {
                val snapshots = localPlaylists.take(5).map { pl ->
                    pl.name to app.libraryRepository.getPlaylistTracks(pl.id)
                }
                app.aiMusicService.curateHomePlaylists(
                    playlistSnapshots = snapshots,
                    favorites = favorites,
                    history = history,
                    mood = mood,
                )
            }.onSuccess { res ->
                if (res.playlists.isNotEmpty()) {
                    aiCuratedPlaylists = res.playlists
                    aiTasteSummary = res.tasteSummary
                    if (userTriggered) {
                        Toast.makeText(context, "AI 已根据你的歌单更新私人推荐", Toast.LENGTH_SHORT).show()
                    }
                }
            }.onFailure { err ->
                if (userTriggered) {
                    Toast.makeText(context, "AI 推荐失败：${err.message}", Toast.LENGTH_LONG).show()
                }
            }
            isAiCurating = false
        }
    }

    fun loadUserAndFavorites() {
        if (!app.cookieJar.isLoggedIn()) {
            currentUser = null
            biliFavFolders = emptyList()
            loadingFavFolders = false
            return
        }
        scope.launch {
            val user = app.passportService.fetchCurrentUser()
            currentUser = user
            if (user != null) {
                loadingFavFolders = true
                biliFavFolders = runCatching { app.biliApi.getUserFavFolders(user.mid) }.getOrDefault(emptyList())
                loadingFavFolders = false
            } else {
                biliFavFolders = emptyList()
            }
        }
    }

    fun loadFollowings(reset: Boolean) {
        val user = currentUser ?: return
        scope.launch {
            loadingFollowings = true
            val nextPage = if (reset) 1 else followingsPage + 1
            runCatching { app.biliApi.getUserFollowings(user.mid, page = nextPage) }
                .onSuccess { (items, hasMore) ->
                    followings = if (reset) items else (followings + items).distinctBy { it.mid }
                    followingsPage = nextPage
                    followingsHasMore = hasMore
                }
            loadingFollowings = false
        }
    }

    val compilationFilterRegex = remember {
        Regex("(盘点|合集|歌单|串烧|精选集|playlist|30分钟|1小时|一小时|杀疯全网|top\\s*\\d+|听前奏|月度歌单)", RegexOption.IGNORE_CASE)
    }

    fun filterSingleTracks(raw: List<Track>): List<Track> {
        val clean = raw
            .distinctBy { it.uniqueKey }
            .filter { t ->
                val durOk = t.durationSec == 0 || t.durationSec in 65..480
                val titleOk = !compilationFilterRegex.containsMatchIn(t.title)
                durOk && titleOk
            }
        return if (clean.size >= 12) clean else raw.distinctBy { it.uniqueKey }
    }

    suspend fun fetchFortySingles(queries: List<String>, pageBase: Int): List<Track> = coroutineScope {
        val jobs = queries.mapIndexed { idx, q ->
            val pg = ((pageBase + idx - 1) % 6) + 1
            async { runCatching { app.biliApi.searchTracks(q, page = pg) }.getOrDefault(emptyList()) }
        }
        val combined = jobs.flatMap { it.await() }
        filterSingleTracks(combined).shuffled().take(40)
    }

    fun loadPureWhiteExtraStreams(forceRefresh: Boolean = false) {
        scope.launch {
            if (!forceRefresh && jpTracks.size >= 20 && englishChartTracks.size >= 20 && instrumentalChartTracks.size >= 20) {
                return@launch
            }
            isRefreshingJp = true
            isRefreshingEn = true
            isRefreshingInst = true
            isRefreshingCn = true
            runCatching {
                coroutineScope {
                    val isGuestRandom = !app.cookieJar.isLoggedIn()
                    val guestRandomSeeds = listOf(
                        "深夜 独立音乐 单曲", "R&B 宝藏 单曲 现场", "CITY POP 日系 单曲",
                        "民谣 吉他 治愈 单曲", "华语 宝藏 现场 无损", "电子 氛围 节奏 单曲",
                        "动漫 神曲 Hi-Res 无损", "爵士 蓝调 放松 单曲", "粤语 经典 现场 单曲",
                    )
                    val tasteArtists = (favorites + history)
                        .map { it.artist.trim() }
                        .filter { it.length in 2..16 }
                        .distinct()
                        .take(3)
                    val aiSeedQueries = when {
                        isGuestRandom -> guestRandomSeeds.shuffled().take(3)
                        tasteArtists.isNotEmpty() -> tasteArtists.map { "$it 歌曲 现场" } + listOf("小众 宝藏 单曲 Hi-Res")
                        else -> guestRandomSeeds.shuffled().take(3)
                    }
                    val aiPageBase = if (isGuestRandom) (1..6).random() else 1
                    val jpBase = if (isGuestRandom) (1..6).random() else jpPage
                    val enBase = if (isGuestRandom) (1..6).random() else enPage
                    val instBase = if (isGuestRandom) (1..6).random() else instPage
                    val cnBase = if (isGuestRandom) (1..6).random() else cnPage

                    val aiJob = async { fetchFortySingles(aiSeedQueries, pageBase = aiPageBase) }
                    val jpJob = async { fetchFortySingles(listOf("日语 单曲 完整版", "J-POP 现场 单曲", "日文歌 Hi-Res 无损"), jpBase) }
                    val enJob = async { fetchFortySingles(listOf("英文歌 单曲 无损", "欧美 流行 单曲 现场", "英文 歌曲 MV 完整版"), enBase) }
                    val instJob = async { fetchFortySingles(listOf("纯音乐 钢琴 单曲", "吉他 指弹 治愈 单曲", "轻音乐 氛围 纯音"), instBase) }
                    val cnJob = async { fetchFortySingles(listOf("华语 流行 单曲 现场", "国语 经典 单曲 无损", "华语 R&B 单曲"), cnBase) }
                    listOf(aiJob.await(), jpJob.await(), enJob.await(), instJob.await(), cnJob.await())
                }
            }.onSuccess { lists ->
                if (lists[0].isNotEmpty()) aiMixTasteTracks = lists[0]
                if (lists[1].isNotEmpty()) jpTracks = lists[1]
                if (lists[2].isNotEmpty()) englishChartTracks = lists[2]
                if (lists[3].isNotEmpty()) instrumentalChartTracks = lists[3]
                if (lists[4].isNotEmpty()) chineseChartTracks = lists[4]
            }
            isRefreshingJp = false
            isRefreshingEn = false
            isRefreshingInst = false
            isRefreshingCn = false
        }
    }

    fun refreshJpBatch() {
        if (isRefreshingJp) return
        scope.launch {
            isRefreshingJp = true
            val nextPage = if (jpPage >= 6) 1 else jpPage + 1
            val batch = fetchFortySingles(listOf("日语 单曲 完整版", "J-POP 现场 单曲", "动漫 歌曲 单曲 无损"), nextPage)
            if (batch.isNotEmpty()) {
                jpPage = nextPage
                jpTracks = batch
            }
            isRefreshingJp = false
        }
    }

    fun refreshEnglishBatch() {
        if (isRefreshingEn) return
        scope.launch {
            isRefreshingEn = true
            val nextPage = if (enPage >= 6) 1 else enPage + 1
            val batch = fetchFortySingles(listOf("英文歌 单曲 无损", "欧美 流行 单曲 现场", "英文 歌曲 MV 完整版"), nextPage)
            if (batch.isNotEmpty()) {
                enPage = nextPage
                englishChartTracks = batch
            }
            isRefreshingEn = false
        }
    }

    fun refreshInstrumentalBatch() {
        if (isRefreshingInst) return
        scope.launch {
            isRefreshingInst = true
            val nextPage = if (instPage >= 6) 1 else instPage + 1
            val batch = fetchFortySingles(listOf("纯音乐 钢琴 单曲", "吉他 指弹 治愈 单曲", "轻音乐 氛围 纯音"), nextPage)
            if (batch.isNotEmpty()) {
                instPage = nextPage
                instrumentalChartTracks = batch
            }
            isRefreshingInst = false
        }
    }

    fun refreshChineseBatch() {
        if (isRefreshingCn) return
        scope.launch {
            isRefreshingCn = true
            val nextPage = if (cnPage >= 6) 1 else cnPage + 1
            val batch = fetchFortySingles(listOf("华语 流行 单曲 现场", "国语 经典 单曲 无损", "华语 R&B 单曲"), nextPage)
            if (batch.isNotEmpty()) {
                cnPage = nextPage
                chineseChartTracks = batch
            }
            isRefreshingCn = false
        }
    }

    fun performBiliLogout() {
        scope.launch {
            app.passportService.logout()
            currentUser = null
            biliFavFolders = emptyList()
            followings = emptyList()
            // Switch column & music recommendations cleanly into guest random mode
            app.aiMusicService.invalidateColumnPrefetch(null)
            app.aiMusicService.invalidateVideoPrefetch(null)
            Toast.makeText(context, tr(language, "已退出 B 站账号登录，已切换为游客随机推送模式", "Signed out of Bilibili · Guest random mode enabled"), Toast.LENGTH_SHORT).show()
        }
    }

    fun schedulePrimaryTabsPrewarm() {
        val tasteHints = (favorites + history)
            .map { it.artist.trim() }
            .filter { it.length in 2..16 }
            .distinct()
            .take(5)
        val seedDynamicMids = (
            followings.map { it.mid } +
                favorites.map { it.artistMid } +
                history.map { it.artistMid }
            ).filter { it > 0L }.distinct().take(12)
        app.aiMusicService.prewarmSecondaryPrimaryTabs(
            excludeTopic = articleTopic,
            tasteHints = tasteHints,
            feedbackProfile = app.preferences.articleFeedback.value,
            seedDynamicMids = seedDynamicMids,
            seenIds = app.preferences.getSeenArticleIds(),
        )
    }

    fun scheduleArticlePrefetch(
        topic: ArticleTopicTab,
        nextPage: Int,
        nextDynOffset: String = "",
    ) {
        val tasteHints = (favorites + history)
            .map { it.artist.trim() }
            .filter { it.length in 2..16 }
            .distinct()
            .take(5)
        val seedDynamicMids = (
            followings.map { it.mid } +
                favorites.map { it.artistMid } +
                history.map { it.artistMid }
            ).filter { it > 0L }.distinct().take(12)
        app.aiMusicService.ensureColumnReservoirFilled(
            topic = topic,
            tasteHints = tasteHints,
            startPage = nextPage,
            feedbackProfile = app.preferences.articleFeedback.value,
            seedDynamicMids = seedDynamicMids,
            seenIds = app.preferences.getSeenArticleIds(),
            dynamicOffset = nextDynOffset,
            targetPoolSize = com.bilipure.music.core.ai.BiliAiMusicService.COLUMN_RESERVOIR_TARGET,
        )
    }

    fun loadArticleColumn(
        topic: ArticleTopicTab = articleTopic,
        page: Int? = null,
        clearCurrent: Boolean = false,
        advanceCursor: Boolean = false,
    ) {
        val reqId = ++articleRequestSeq
        val prevCursor = articleTopicRefreshCursors[topic] ?: 0
        val resolvedPage = when {
            page != null -> page.coerceAtLeast(1)
            advanceCursor -> if (prevCursor >= 24) 1 else prevCursor + 1
            else -> prevCursor.coerceAtLeast(1)
        }
        val activeIdsBeforeRefresh = if (topic == articleTopic) articleItems.map { it.id }.toSet() else emptySet()
        articleTopic = topic
        activeArticleSearch = ""
        hasMoreArticles = true
        isArticlesLoadingMore = false

        // Instant 0ms pop of 15 curated posts from the 45-post background reservoir!
        val prefetched = app.aiMusicService.popReservoirBatch(
            topic = topic,
            count = com.bilipure.music.core.ai.BiliAiMusicService.COLUMN_PAGE_SIZE,
            feedbackProfile = app.preferences.articleFeedback.value,
            activeFeedIds = activeIdsBeforeRefresh,
        )
        if (prefetched != null) {
            val (prefetchedPage, result) = prefetched
            articleTopicRefreshCursors[topic] = prefetchedPage
            articlePage = prefetchedPage
            articleItems = result.articles
            app.preferences.recordSeenArticleIds(result.articles.map { it.id })
            if (result.nextDynamicOffset.isNotBlank()) {
                articleDynamicOffset = result.nextDynamicOffset
            }
            articleSummaryHint = result.summaryHint
            articleUsedAi = result.usedAi
            hasMoreArticles = result.hasMore && result.articles.isNotEmpty()
            isArticlesLoading = false
            scope.launch {
                val enriched = runCatching { app.biliApi.enrichArticleAuthors(result.articles) }
                    .getOrDefault(result.articles)
                if (reqId == articleRequestSeq) {
                    val byId = enriched.associateBy { it.id }
                    articleItems = articleItems.map { byId[it.id] ?: it }
                }
            }
            // Silently top the background reservoir right back up to 45 posts!
            val upcomingPage = if (prefetchedPage >= 24) 1 else prefetchedPage + 1
            scheduleArticlePrefetch(topic, upcomingPage, articleDynamicOffset)
            return
        }

        articleTopicRefreshCursors[topic] = resolvedPage
        articlePage = resolvedPage
        if (!advanceCursor || clearCurrent) {
            articleDynamicOffset = ""
        }
        if (clearCurrent) {
            articleItems = emptyList()
        }
        isArticlesLoading = true
        scope.launch {
            // If splash/background refiller is mid-flight finishing Batch #1, reuse it instead of duplicating calls!
            val awaited = app.aiMusicService.popOrAwaitReservoirBatch(
                topic = topic,
                count = com.bilipure.music.core.ai.BiliAiMusicService.COLUMN_PAGE_SIZE,
                feedbackProfile = app.preferences.articleFeedback.value,
                activeFeedIds = activeIdsBeforeRefresh,
            )
            if (awaited != null && reqId == articleRequestSeq) {
                val (awaitedPage, res) = awaited
                articleTopicRefreshCursors[topic] = awaitedPage
                articlePage = awaitedPage
                articleItems = res.articles
                app.preferences.recordSeenArticleIds(res.articles.map { it.id })
                if (res.nextDynamicOffset.isNotBlank()) {
                    articleDynamicOffset = res.nextDynamicOffset
                }
                articleSummaryHint = res.summaryHint
                articleUsedAi = res.usedAi
                hasMoreArticles = res.hasMore && res.articles.isNotEmpty()
                isArticlesLoading = false
                scope.launch {
                    val enriched = runCatching { app.biliApi.enrichArticleAuthors(res.articles) }
                        .getOrDefault(res.articles)
                    if (reqId == articleRequestSeq) {
                        val byId = enriched.associateBy { it.id }
                        articleItems = articleItems.map { byId[it.id] ?: it }
                    }
                }
                val upcomingPage = if (awaitedPage >= 24) 1 else awaitedPage + 1
                scheduleArticlePrefetch(topic, upcomingPage, articleDynamicOffset)
                return@launch
            }

            val tasteHints = (favorites + history)
                .map { it.artist.trim() }
                .filter { it.length in 2..16 }
                .distinct()
                .take(5)
            val seedDynamicMids = (
                followings.map { it.mid } +
                    favorites.map { it.artistMid } +
                    history.map { it.artistMid }
                ).filter { it > 0L }.distinct().take(12)
            val seenIds = app.preferences.getSeenArticleIds()
            val result = runCatching {
                app.aiMusicService.curateBiliArticles(
                    topic = topic,
                    tasteHints = tasteHints,
                    page = resolvedPage,
                    feedbackProfile = app.preferences.articleFeedback.value,
                    seedDynamicMids = seedDynamicMids,
                    excludeIds = seenIds,
                    activeFeedIds = emptySet(),
                    dynamicOffset = if (advanceCursor) articleDynamicOffset else "",
                    targetCount = 15,
                    isAppend = false,
                )
            }.getOrElse { err ->
                com.bilipure.music.domain.model.ArticleCurationResult(
                    articles = emptyList(),
                    summaryHint = "加载失败：${err.message ?: "请检查网络后重试"}",
                    usedAi = false,
                    hasMore = false,
                )
            }
            if (reqId == articleRequestSeq) {
                if (result.articles.isNotEmpty() || clearCurrent) {
                    articleItems = result.articles
                }
                if (result.articles.isNotEmpty()) {
                    app.preferences.recordSeenArticleIds(result.articles.map { it.id })
                }
                if (result.nextDynamicOffset.isNotBlank()) {
                    articleDynamicOffset = result.nextDynamicOffset
                }
                articleSummaryHint = result.summaryHint
                articleUsedAi = result.usedAi
                hasMoreArticles = result.hasMore && result.articles.isNotEmpty()
                isArticlesLoading = false
                if (result.articles.isNotEmpty()) {
                    scope.launch {
                        val enriched = runCatching { app.biliApi.enrichArticleAuthors(result.articles) }
                            .getOrDefault(result.articles)
                        if (reqId == articleRequestSeq) {
                            val byId = enriched.associateBy { it.id }
                            articleItems = articleItems.map { byId[it.id] ?: it }
                        }
                    }
                    // Silently pre-warm the NEXT batch so pull-to-refresh & scroll load-more are instant!
                    val upcomingPage = if (resolvedPage >= 24) 1 else resolvedPage + 1
                    scheduleArticlePrefetch(topic, upcomingPage, articleDynamicOffset)
                }
            }
        }
    }

    fun loadMoreArticleColumn() {
        if (isArticlesLoading || isArticlesLoadingMore || !hasMoreArticles) return
        val reqId = articleRequestSeq
        isArticlesLoadingMore = true
        val currentIds = articleItems.map { it.id }.toSet()

        if (activeArticleSearch.isNotBlank()) {
            val query = activeArticleSearch
            val nextSearchPage = articleSearchPage + 1
            scope.launch {
                val result = runCatching {
                    app.aiMusicService.aiSearchBiliArticles(
                        query = query,
                        page = nextSearchPage,
                        excludeIds = currentIds,
                        targetCount = 15,
                    )
                }.getOrNull()
                if (reqId == articleRequestSeq) {
                    val fresh = result?.articles.orEmpty().filterNot { it.id in currentIds }
                    if (fresh.isNotEmpty()) {
                        articleSearchPage = nextSearchPage
                        articleItems = articleItems + fresh
                        hasMoreArticles = result?.hasMore ?: false
                        scope.launch {
                            val enriched = runCatching { app.biliApi.enrichArticleAuthors(fresh) }
                                .getOrDefault(fresh)
                            if (reqId == articleRequestSeq) {
                                val byId = enriched.associateBy { it.id }
                                articleItems = articleItems.map { byId[it.id] ?: it }
                            }
                        }
                    } else {
                        hasMoreArticles = false
                    }
                    isArticlesLoadingMore = false
                }
            }
            return
        }

        val topic = articleTopic
        val nextPage = if (articlePage >= 24) 1 else articlePage + 1

        // Instant 0ms pop of next 15 curated posts from the 45-post reservoir (EXACT same algorithm!)
        val prefetchedMore = app.aiMusicService.popReservoirBatch(
            topic = topic,
            count = com.bilipure.music.core.ai.BiliAiMusicService.COLUMN_PAGE_SIZE,
            feedbackProfile = app.preferences.articleFeedback.value,
            activeFeedIds = currentIds,
        )
        if (prefetchedMore != null) {
            val (prefetchedPage, result) = prefetchedMore
            val fresh = result.articles.filterNot { it.id in currentIds }
            if (fresh.isNotEmpty()) {
                articlePage = prefetchedPage
                articleTopicRefreshCursors[topic] = prefetchedPage
                articleItems = articleItems + fresh
                app.preferences.recordSeenArticleIds(fresh.map { it.id })
                if (result.nextDynamicOffset.isNotBlank()) {
                    articleDynamicOffset = result.nextDynamicOffset
                }
                hasMoreArticles = result.hasMore
                isArticlesLoadingMore = false
                scope.launch {
                    val enriched = runCatching { app.biliApi.enrichArticleAuthors(fresh) }
                        .getOrDefault(fresh)
                    if (reqId == articleRequestSeq) {
                        val byId = enriched.associateBy { it.id }
                        articleItems = articleItems.map { byId[it.id] ?: it }
                    }
                }
                // Silently replenish reservoir back to 45 posts in background!
                val upcomingPage = if (prefetchedPage >= 24) 1 else prefetchedPage + 1
                scheduleArticlePrefetch(topic, upcomingPage, articleDynamicOffset)
                return
            }
        }

        scope.launch {
            val tasteHints = (favorites + history)
                .map { it.artist.trim() }
                .filter { it.length in 2..16 }
                .distinct()
                .take(5)
            val seedDynamicMids = (
                followings.map { it.mid } +
                    favorites.map { it.artistMid } +
                    history.map { it.artistMid }
                ).filter { it > 0L }.distinct().take(12)
            val seenIds = app.preferences.getSeenArticleIds()
            val result = runCatching {
                // Use the EXACT same full curation algorithm (`isAppend = false`) as initial load & refresh!
                app.aiMusicService.curateBiliArticles(
                    topic = topic,
                    tasteHints = tasteHints,
                    page = nextPage,
                    feedbackProfile = app.preferences.articleFeedback.value,
                    seedDynamicMids = seedDynamicMids,
                    excludeIds = seenIds,
                    activeFeedIds = currentIds,
                    dynamicOffset = articleDynamicOffset,
                    targetCount = com.bilipure.music.core.ai.BiliAiMusicService.COLUMN_PAGE_SIZE,
                    isAppend = false,
                )
            }.getOrNull()
            if (reqId == articleRequestSeq) {
                val fresh = result?.articles.orEmpty().filterNot { it.id in currentIds }
                if (fresh.isNotEmpty()) {
                    articlePage = nextPage
                    articleTopicRefreshCursors[topic] = nextPage
                    articleItems = articleItems + fresh
                    app.preferences.recordSeenArticleIds(fresh.map { it.id })
                    if (result != null && result.nextDynamicOffset.isNotBlank()) {
                        articleDynamicOffset = result.nextDynamicOffset
                    }
                    hasMoreArticles = result?.hasMore ?: true
                    scope.launch {
                        val enriched = runCatching { app.biliApi.enrichArticleAuthors(fresh) }
                            .getOrDefault(fresh)
                        if (reqId == articleRequestSeq) {
                            val byId = enriched.associateBy { it.id }
                            articleItems = articleItems.map { byId[it.id] ?: it }
                        }
                    }
                    scheduleArticlePrefetch(topic, nextPage + 1, articleDynamicOffset)
                } else {
                    hasMoreArticles = false
                }
                isArticlesLoadingMore = false
            }
        }
    }

    fun searchArticleColumn(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) {
            loadArticleColumn(topic = articleTopic, clearCurrent = true)
            return
        }
        val reqId = ++articleRequestSeq
        articleSearchInput = clean
        activeArticleSearch = clean
        articleSearchPage = 1
        hasMoreArticles = true
        isArticlesLoadingMore = false
        articleItems = emptyList()
        isArticlesLoading = true
        scope.launch {
            val result = runCatching {
                app.aiMusicService.aiSearchBiliArticles(query = clean, page = 1, targetCount = 15)
            }.getOrElse { err ->
                com.bilipure.music.domain.model.ArticleCurationResult(
                    articles = emptyList(),
                    summaryHint = "检索失败：${err.message ?: "请稍后重试"}",
                    usedAi = false,
                    hasMore = false,
                )
            }
            if (reqId == articleRequestSeq) {
                articleItems = result.articles
                articleSummaryHint = result.summaryHint
                articleUsedAi = result.usedAi
                hasMoreArticles = result.hasMore && result.articles.isNotEmpty()
                isArticlesLoading = false
                if (result.articles.isNotEmpty()) {
                    scope.launch {
                        val enriched = runCatching { app.biliApi.enrichArticleAuthors(result.articles) }
                            .getOrDefault(result.articles)
                        if (reqId == articleRequestSeq) {
                            val byId = enriched.associateBy { it.id }
                            articleItems = articleItems.map { byId[it.id] ?: it }
                        }
                    }
                }
            }
        }
    }

    fun clearDedicatedArticleSearch() {
        dedicatedArticleSearchSeq++
        dedicatedArticleSearchQuery = ""
        dedicatedArticleActiveQuery = ""
        dedicatedArticleSearchResults = emptyList()
        dedicatedArticleSearchHint = ""
        dedicatedArticleSearchUsedAi = false
        dedicatedArticleSearchLoading = false
        dedicatedArticleSearchLoadingMore = false
        dedicatedArticleSearchHasMore = true
        dedicatedArticleSearchPage = 1
        dedicatedArticleSearchError = null
    }

    fun runDedicatedArticleSearch(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) {
            clearDedicatedArticleSearch()
            return
        }
        val reqId = ++dedicatedArticleSearchSeq
        dedicatedArticleSearchQuery = clean
        dedicatedArticleActiveQuery = clean
        dedicatedArticleSearchPage = 1
        dedicatedArticleSearchHasMore = true
        dedicatedArticleSearchLoadingMore = false
        dedicatedArticleSearchResults = emptyList()
        dedicatedArticleSearchError = null
        dedicatedArticleSearchLoading = true
        app.preferences.addArticleSearchQuery(clean)
        scope.launch {
            runCatching {
                app.aiMusicService.aiSearchBiliArticles(query = clean, page = 1, targetCount = 15)
            }.onSuccess { result ->
                if (reqId == dedicatedArticleSearchSeq) {
                    dedicatedArticleSearchResults = result.articles
                    dedicatedArticleSearchHint = result.summaryHint
                    dedicatedArticleSearchUsedAi = result.usedAi
                    dedicatedArticleSearchHasMore = result.hasMore && result.articles.isNotEmpty()
                    dedicatedArticleSearchLoading = false
                    if (result.articles.isNotEmpty()) {
                        scope.launch {
                            val enriched = runCatching { app.biliApi.enrichArticleAuthors(result.articles) }
                                .getOrDefault(result.articles)
                            if (reqId == dedicatedArticleSearchSeq) {
                                val byId = enriched.associateBy { it.id }
                                dedicatedArticleSearchResults = dedicatedArticleSearchResults.map { byId[it.id] ?: it }
                            }
                        }
                    }
                }
            }.onFailure { err ->
                if (reqId == dedicatedArticleSearchSeq) {
                    dedicatedArticleSearchError = err.message ?: "搜索失败，请稍后重试"
                    dedicatedArticleSearchHasMore = false
                    dedicatedArticleSearchLoading = false
                }
            }
        }
    }

    fun loadMoreDedicatedArticleSearch() {
        if (dedicatedArticleSearchLoading || dedicatedArticleSearchLoadingMore || !dedicatedArticleSearchHasMore) return
        val active = dedicatedArticleActiveQuery.trim()
        if (active.isBlank()) return
        val reqId = dedicatedArticleSearchSeq
        val nextPage = dedicatedArticleSearchPage + 1
        val currentIds = dedicatedArticleSearchResults.map { it.id }.toSet()
        dedicatedArticleSearchLoadingMore = true
        scope.launch {
            val result = runCatching {
                app.aiMusicService.aiSearchBiliArticles(
                    query = active,
                    page = nextPage,
                    excludeIds = currentIds,
                    targetCount = 15,
                )
            }.getOrNull()
            if (reqId == dedicatedArticleSearchSeq) {
                val fresh = result?.articles.orEmpty().filterNot { it.id in currentIds }
                if (fresh.isNotEmpty()) {
                    dedicatedArticleSearchPage = nextPage
                    dedicatedArticleSearchResults = dedicatedArticleSearchResults + fresh
                    dedicatedArticleSearchHasMore = result?.hasMore ?: false
                    scope.launch {
                        val enriched = runCatching { app.biliApi.enrichArticleAuthors(fresh) }
                            .getOrDefault(fresh)
                        if (reqId == dedicatedArticleSearchSeq) {
                            val byId = enriched.associateBy { it.id }
                            dedicatedArticleSearchResults = dedicatedArticleSearchResults.map { byId[it.id] ?: it }
                        }
                    }
                } else {
                    dedicatedArticleSearchHasMore = false
                }
                dedicatedArticleSearchLoadingMore = false
            }
        }
    }

    fun toggleFeedArticleLike(item: BiliArticleItem) {
        val nextLiked = !item.isLiked
        val nextCount = (item.likeCount + if (nextLiked) 1L else -1L).coerceAtLeast(0L)
        val optimistic = item.copy(isLiked = nextLiked, likeCount = nextCount)
        articleItems = articleItems.map { if (it.id == item.id) optimistic else it }
        dedicatedArticleSearchResults = dedicatedArticleSearchResults.map { if (it.id == item.id) optimistic else it }
        scope.launch {
            val res = if (item.isDynamic) {
                app.biliApi.toggleDynamicLike(dynamicId = item.dynamicId, like = nextLiked)
            } else {
                app.biliApi.toggleArticleLike(cvId = item.id, like = nextLiked)
            }
            res.onFailure { err ->
                articleItems = articleItems.map { if (it.id == item.id) item else it }
                dedicatedArticleSearchResults = dedicatedArticleSearchResults.map { if (it.id == item.id) item else it }
                Toast.makeText(context, err.message ?: "点赞失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Trigger Bilibili Graphic Column loading the instant the user swipes right toward Page 0
    LaunchedEffect(homePagerState.targetPage, selectedTab) {
        if (selectedTab == MainTab.HOME && homePagerState.targetPage == 0 && articleItems.isEmpty() && !isArticlesLoading) {
            loadArticleColumn(topic = articleTopic, page = 1, clearCurrent = false)
        }
    }

    LaunchedEffect(Unit) {
        loadHomeFeed(HomeMoodTab.ALL)
        loadUserAndFavorites()
        // Immediately start filling the 90-post reservoir for active tab DURING the 2.2s splash screen,
        // then stagger-warm all other top primary tabs (用户日常/空间动态/游戏专区/二次元/游戏攻略/科技数码)!
        scheduleArticlePrefetch(topic = articleTopic, nextPage = 1, nextDynOffset = "")
        schedulePrimaryTabsPrewarm()
    }

    LaunchedEffect(Unit) {
        if (selectedTab != MainTab.HOME && selectedTab != MainTab.MINE) {
            selectedTab = MainTab.HOME
        }
        loadPureWhiteExtraStreams(forceRefresh = false)
    }

    LaunchedEffect(isDeepSeekConfigured, deepSeekModel, deepSeekCustomModel) {
        if (isDeepSeekConfigured && aiCuratedPlaylists.isEmpty()) {
            runHomeAiCuration(selectedHomeMood, userTriggered = false)
        }
    }

    LaunchedEffect(sharedText) {
        if (!sharedText.isNullOrBlank()) {
            showNowPlaying = false
            subPage = SubPage.Search
        }
    }

    LaunchedEffect(subPage) {
        when (val sp = subPage) {
            SubPage.Followings -> {
                if (followings.isEmpty()) loadFollowings(reset = true)
            }
            SubPage.BiliFavList -> {
                if (biliFavFolders.isEmpty() && currentUser != null) loadUserAndFavorites()
            }
            is SubPage.LocalPlaylist -> {
                subPageLoading = true
                subPageTracks = app.libraryRepository.getPlaylistTracks(sp.playlist.id)
                subPageLoading = false
            }
            is SubPage.BiliFavoriteFolder -> {
                subPageLoading = true
                subPageTracks = runCatching {
                    val collected = mutableListOf<Track>()
                    var page = 1
                    var hasMore = true
                    while (hasMore && page <= 5) {
                        val (batch, more) = app.biliApi.getFavFolderTracks(sp.folder.mediaId, page = page)
                        collected += batch
                        hasMore = more
                        page++
                    }
                    collected
                }.getOrDefault(emptyList())
                subPageLoading = false
            }
            is SubPage.Artist -> {
                subPageLoading = true
                artistProfile = runCatching { app.biliApi.getArtistProfile(sp.mid) }.getOrNull()
                subPageLoading = false
            }
            else -> Unit
        }
    }

    LaunchedEffect(showNowPlaying) {
        if (!showNowPlaying) {
            (context as? Activity)?.let { act ->
                if (act.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
        }
    }

    BackHandler(enabled = showNowPlaying || subPage != null || (selectedTab == MainTab.HOME && homePagerState.currentPage == 0)) {
        when {
            showNowPlaying -> {
                val act = context as? Activity
                val isCurrentlyLandscape =
                    context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
                        act?.requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                if (act != null && isCurrentlyLandscape) {
                    // Always return straight to the portrait Now Playing screen instead of Home
                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                } else {
                    showNowPlaying = false
                }
            }
            subPage != null -> {
                if (subPage is SubPage.Artist && returnSubPageAfterArtist != null) {
                    subPage = returnSubPageAfterArtist
                    returnSubPageAfterArtist = null
                } else if (subPage is SubPage.ArticleReader && returnSubPageAfterArticleReader != null) {
                    subPage = returnSubPageAfterArticleReader
                    returnSubPageAfterArticleReader = null
                } else {
                    if (subPage is SubPage.ArticleSearch) {
                        clearDedicatedArticleSearch()
                    }
                    returnSubPageAfterArticleReader = null
                    subPage = null
                }
            }
            selectedTab == MainTab.HOME && homePagerState.currentPage == 0 -> {
                scope.launch { homePagerState.animateScrollToPage(1) }
            }
        }
    }

    val coverColors = rememberDynamicCoverColors(
        coverUrl = playbackState.currentTrack?.coverUrl,
        fallbackPalette = palette,
    )

    val hasMiniPlayer = playbackState.currentTrack != null
    val bottomBarClearance = PaddingValues(
        bottom = when {
            palette.isPureWhiteCard && (subPage == SubPage.Settings || subPage == SubPage.Search || subPage is SubPage.ArticleSearch) -> 24.dp
            palette.isPureWhiteCard -> 88.dp
            hasMiniPlayer -> 168.dp
            else -> 104.dp
        }
    )

    // Physics-driven interactive NowPlaying sheet (0f = collapsed, 1f = full screen)
    var rootHeightPx by remember { mutableFloatStateOf(2200f) }
    val sheetProgress = remember { Animatable(0f) }
    LaunchedEffect(showNowPlaying, playbackState.currentTrack != null) {
        val target = if (showNowPlaying && playbackState.currentTrack != null) 1f else 0f
        sheetProgress.animateTo(target, animationSpec = BiliPureMotion.sheetSpring())
    }

    val pullToDismissModifier = Modifier.pointerInput(rootHeightPx) {
        var accumulatedDragY = 0f
        detectVerticalDragGestures(
            onDragStart = { accumulatedDragY = 0f },
            onVerticalDrag = { _, dragAmount ->
                accumulatedDragY = (accumulatedDragY + dragAmount).coerceAtLeast(0f)
                val nextProgress = (1f - (accumulatedDragY / rootHeightPx.coerceAtLeast(1f))).coerceIn(0f, 1f)
                scope.launch { sheetProgress.snapTo(nextProgress) }
            },
            onDragEnd = {
                val shouldClose = sheetProgress.value < 0.78f
                if (shouldClose) {
                    showNowPlaying = false
                } else {
                    scope.launch { sheetProgress.animateTo(1f, animationSpec = BiliPureMotion.sheetSpring()) }
                }
            },
            onDragCancel = {
                scope.launch { sheetProgress.animateTo(1f, animationSpec = BiliPureMotion.sheetSpring()) }
            },
        )
    }

    fun triggerDownloadOrDelete(track: Track) {
        if (track.uniqueKey in offlineMap) {
            app.libraryRepository.deleteOfflineRecord(track.uniqueKey)
            Toast.makeText(context, "已删除离线缓存", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "开始离线缓存：${track.effectiveTitle(cleanTitleEnabled)}", Toast.LENGTH_SHORT).show()
            app.offlineCacheManager.downloadTrack(track) { res ->
                scope.launch {
                    res.onSuccess {
                        Toast.makeText(context, "离线缓存完成", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, "缓存失败：${err.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    fun inspectTrackPages(track: Track) {
        multiPageTrack = track
        multiPageList = emptyList()
        multiPageLoading = true
        scope.launch {
            runCatching {
                val detail = app.biliApi.getVideoDetail(track.bvid)
                app.biliApi.videoDetailToTracks(detail)
            }.onSuccess { pages ->
                multiPageList = pages
            }.onFailure {
                Toast.makeText(context, "获取分集失败：${it.message}", Toast.LENGTH_SHORT).show()
                multiPageTrack = null
            }
            multiPageLoading = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { if (it.height > 0) rootHeightPx = it.height.toFloat() }
            .background(Color.Black),
    ) {
        // Main app layer scales down gently (1.0f -> 0.94f) when NowPlaying sheet expands (iOS Apple Music depth!)
        val clampedSheet = sheetProgress.value.coerceIn(0f, 1f)
        val bgScale = 1f - 0.055f * clampedSheet
        val bgCorner = (24f * clampedSheet).dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = bgScale
                    scaleY = bgScale
                }
                .clip(RoundedCornerShape(bgCorner))
                .background(
                    if (ambientBgEnabled) {
                        Brush.verticalGradient(
                            0.0f to palette.ambientTop.copy(alpha = if (palette.isDark) 0.72f else 0.72f),
                            0.36f to palette.bgCanvas,
                            1.0f to palette.bgCanvas,
                        )
                    } else {
                        Brush.verticalGradient(listOf(palette.bgCanvas, palette.bgCanvas))
                    }
                ),
        ) {
            // Smooth GPU-composited transitions between Tabs and SubPages
            val navTarget: Any = subPage ?: selectedTab
            AnimatedContent(
                targetState = navTarget,
                transitionSpec = {
                    (fadeIn(tween(210, easing = BiliPureMotion.PageEasing)) +
                        scaleIn(initialScale = 0.985f, animationSpec = tween(210, easing = BiliPureMotion.PageEasing)))
                        .togetherWith(fadeOut(tween(130)))
                },
                label = "mainNav",
            ) { target ->
                if (target is SubPage) {
                    when (target) {
                        SubPage.Search -> SearchScreen(
                            api = app.biliApi,
                            searchHistory = searchHistory,
                            playbackState = playbackState,
                            cleanTitleEnabled = cleanTitleEnabled,
                            offlineKeys = offlineMap.keys,
                            initialSharedQuery = sharedText,
                            onSharedQueryConsumed = { incomingSharedText.value = null },
                            bottomContentPadding = bottomBarClearance,
                            onSaveHistory = { app.preferences.addSearchQuery(it) },
                            onRemoveHistory = { app.preferences.removeSearchQuery(it) },
                            onClearHistory = { app.preferences.clearSearchHistory() },
                            onPlayTrack = { t, q -> app.playerController.playTrack(t, q) },
                            onTrackMore = { actionSheetTrack = it },
                            onBack = { subPage = null },
                            favoriteKeys = favoriteKeys,
                            onToggleFavorite = { t -> app.libraryRepository.toggleFavorite(t) },
                        )

                        SubPage.AiMatch -> AiMatchScreen(
                            store = app.playlistMatchStore,
                            authService = app.externalMusicAuthService,
                            isDeepSeekConfigured = isDeepSeekConfigured,
                            deepSeekModelShortLabel = deepSeekModelShortLabel,
                            favoriteKeys = favoriteKeys,
                            playbackState = playbackState,
                            cleanTitleEnabled = cleanTitleEnabled,
                            bottomContentPadding = bottomBarClearance,
                            onOpenDeepSeekConfig = { showDeepSeekConfig = true },
                            onPlayTrack = { t, q -> app.playerController.playTrack(t, q) },
                            onToggleFavorite = { t -> app.libraryRepository.toggleFavorite(t) },
                            onAddToPlaylist = { t -> playlistPickerTrack = t },
                            onSaveTracksAsPlaylist = { name, desc, tracks ->
                                scope.launch {
                                    app.libraryRepository.createPlaylist(
                                        name = name,
                                        description = desc,
                                        initialTracks = tracks,
                                    )
                                }
                            },
                            onOpenLocalPlaylist = { plId ->
                                app.libraryRepository.playlists.value
                                    .firstOrNull { it.id == plId }
                                    ?.let { pl -> subPage = SubPage.LocalPlaylist(pl) }
                            },
                            onBack = { subPage = null },
                        )

                        SubPage.LittleTv -> LittleTvFeedScreen(
                            biliApi = app.biliApi,
                            aiMusicService = app.aiMusicService,
                            onOpenVideo = { video ->
                                subPage = SubPage.LittleTvPlayer(video)
                            },
                            onPlayAudioOnly = { track ->
                                app.playerController.playTrack(track, listOf(track))
                                subPage = null
                                showNowPlaying = true
                            },
                            onExitToMusic = { subPage = null },
                        )

                        is SubPage.LittleTvPlayer -> LittleTvPlayerScreen(
                            initialVideo = target.video,
                            biliHttp = app.httpClient,
                            biliApi = app.biliApi,
                            preferences = app.preferences,
                            onPauseBackgroundMusic = { app.playerController.pause() },
                            onPlayAudioOnly = { track ->
                                app.playerController.playTrack(track, listOf(track))
                                subPage = null
                                showNowPlaying = true
                            },
                            onOpenAuthorProfile = { mid ->
                                returnSubPageAfterArtist = target
                                subPage = SubPage.Artist(mid)
                            },
                            onBack = { subPage = SubPage.LittleTv },
                        )

                        SubPage.Settings -> SettingsScreen(
                            currentTheme = themeId,
                            currentLanguage = language,
                            currentPlayerStyle = playerStyle,
                            currentUser = currentUser,
                            isDeepSeekConfigured = isDeepSeekConfigured,
                            deepSeekModelLabel = deepSeekModelDisplayLabel,
                            preferredQuality = preferredQuality,
                            autoPlayNext = autoPlayNext,
                            cleanTitleEnabled = cleanTitleEnabled,
                            volumeHapticEnabled = volumeHapticEnabled,
                            seekHapticEnabled = seekHapticEnabled,
                            ambientBgEnabled = ambientBgEnabled,
                            glassEffectEnabled = glassEffectEnabled,
                            splashDurationMs = splashDurationMs,
                            splashCustomImagePath = splashCustomImagePath,
                            splashCustomSlogan = splashCustomSlogan,
                            splashShowLogo = splashShowLogo,
                            splashShowSlogan = splashShowSlogan,
                            splashHapticEnabled = splashHapticEnabled,
                            showLyricTranslation = showLyricTranslation,
                            autoAiLyrics = autoAiLyrics,
                            eqEnabled = playbackState.eqEnabled,
                            eqPreset = playbackState.eqPreset,
                            sleepTimerRemainingSec = playbackState.sleepTimerRemainingSec,
                            offlineSizeBytes = totalCachedMusicBytes,
                            offlineCount = cachedMusicTracks.size,
                            streamCacheBytes = streamCacheStats.totalBytes,
                            streamCacheCount = streamCacheStats.trackCount,
                            streamCacheLimitMb = streamCacheLimitMb,
                            historyCount = history.size,
                            aiTasteSummary = aiTasteSummary,
                            isAiCurating = isAiCurating,
                            bottomContentPadding = bottomBarClearance,
                            onOpenThemeSwitcher = { showThemeSwitcher = true },
                            onSelectLanguage = { app.preferences.setLanguage(it) },
                            onSelectPlayerStyle = { app.preferences.setPlayerStyle(it) },
                            onSelectQuality = { q ->
                                app.preferences.setAudioQuality(q)
                                app.playerController.reloadCurrentStreamForQualityChange()
                            },
                            onToggleAutoPlayNext = { app.preferences.setAutoPlayNext(it) },
                            onToggleCleanTitle = { app.preferences.setCleanTitleEnabled(it) },
                            onToggleVolumeHaptic = { app.preferences.setVolumeHapticEnabled(it) },
                            onToggleSeekHaptic = { app.preferences.setSeekHapticEnabled(it) },
                            onToggleAmbientBg = { app.preferences.setAmbientBgEnabled(it) },
                            onToggleGlassEffect = { app.preferences.setGlassEffectEnabled(it) },
                            onUpdateSplashDuration = { app.preferences.setSplashDurationMs(it) },
                            onUpdateSplashImagePath = { app.preferences.setSplashCustomImagePath(it) },
                            onUpdateSplashSlogan = { app.preferences.setSplashCustomSlogan(it) },
                            onToggleSplashShowLogo = { app.preferences.setSplashShowLogo(it) },
                            onToggleSplashShowSlogan = { app.preferences.setSplashShowSlogan(it) },
                            onToggleSplashHaptic = { app.preferences.setSplashHapticEnabled(it) },
                            onPreviewSplash = onRequestPreviewSplash,
                            onToggleLyricTranslation = { app.playerController.setLyricTranslationEnabled(it) },
                            onToggleAutoAiLyrics = { app.preferences.setAutoAiLyrics(it) },
                            onOpenDeepSeekConfig = { showDeepSeekConfig = true },
                            onOpenEqualizer = { showEqualizer = true },
                            onOpenSleepTimer = { showSleepTimer = true },
                            onOpenOffline = { subPage = SubPage.Offline },
                            onRebuildTasteProfile = { runHomeAiCuration(selectedHomeMood, userTriggered = true) },
                            onOpenQrLogin = { showQrLogin = true },
                            onLogout = { performBiliLogout() },
                            onClearOfflineCache = { app.libraryRepository.clearAllOffline() },
                            onUpdateStreamCacheLimitMb = { app.preferences.setStreamCacheLimitMb(it) },
                            onClearStreamCache = { app.streamCacheManager.clearAllCache() },
                            onClearLyricsCache = { app.lyricsRepository.clearCache() },
                            onClearHistory = { app.libraryRepository.clearHistory() },
                            onClearSearchHistory = {
                            app.preferences.clearSearchHistory()
                            app.preferences.clearArticleSearchHistory()
                        },
                            onBack = { subPage = null },
                        )

                        SubPage.LocalPlaylistsList -> LocalPlaylistsListScreen(
                            playlists = localPlaylists,
                            playlistOrder = playlistOrder,
                            likedCount = favorites.size,
                            likedCoverUrl = favorites.firstOrNull()?.coverUrl.orEmpty(),
                            isBiliLoggedIn = currentUser != null,
                            bottomContentPadding = bottomBarClearance,
                            onUpdatePlaylistOrder = { app.preferences.setPlaylistOrder(it) },
                            onBack = { subPage = null },
                            onOpenLiked = { subPage = SubPage.Liked },
                            onOpenPlaylist = { subPage = SubPage.LocalPlaylist(it) },
                            onCreatePlaylist = { name ->
                                scope.launch { app.libraryRepository.createPlaylist(name) }
                            },
                            onOpenQrLogin = { showQrLogin = true },
                            onSyncPlaylistToBili = { plId, folderTitle, isPrivate ->
                                biliFolderSyncJob?.cancel()
                                biliFolderSyncUi = BiliFolderSyncUiState(
                                    folderTitle = folderTitle,
                                    isRunning = true,
                                    currentTrackTitle = "正在读取本地歌单…",
                                )
                                biliFolderSyncJob = scope.launch {
                                    val tracksToSync = if (plId == null) {
                                        favorites
                                    } else {
                                        app.libraryRepository.getPlaylistTracks(plId)
                                    }
                                    biliFolderSyncUi = BiliFolderSyncUiState(
                                        folderTitle = folderTitle,
                                        isRunning = true,
                                        currentIndex = 0,
                                        totalCount = tracksToSync.size,
                                        currentTrackTitle = "正在 B 站新建收藏夹…",
                                    )
                                    val result = app.biliApi.syncPlaylistToNewBiliFavFolder(
                                        folderTitle = folderTitle,
                                        tracks = tracksToSync,
                                        isPrivate = isPrivate,
                                        onProgress = { cur, total, title ->
                                            biliFolderSyncUi = BiliFolderSyncUiState(
                                                folderTitle = folderTitle,
                                                isRunning = true,
                                                currentIndex = cur,
                                                totalCount = total,
                                                currentTrackTitle = title,
                                            )
                                        },
                                    )
                                    result.onSuccess { report ->
                                        biliFolderSyncUi = BiliFolderSyncUiState(
                                            folderTitle = report.folderTitle,
                                            isRunning = false,
                                            currentIndex = report.totalTracks,
                                            totalCount = report.totalTracks,
                                            report = report,
                                        )
                                        loadUserAndFavorites()
                                    }.onFailure { err ->
                                        biliFolderSyncUi = BiliFolderSyncUiState(
                                            folderTitle = folderTitle,
                                            isRunning = false,
                                            errorMessage = err.message ?: "同步到 B 站收藏夹失败",
                                        )
                                    }
                                }
                            },
                        )

                        SubPage.BiliFavList -> BiliFavFoldersListScreen(
                            folders = biliFavFolders,
                            isLoading = loadingFavFolders,
                            bottomContentPadding = bottomBarClearance,
                            onBack = { subPage = null },
                            onRefresh = { loadUserAndFavorites() },
                            onOpenFolder = { subPage = SubPage.BiliFavoriteFolder(it) },
                        )

                        SubPage.Followings -> FollowingsScreen(
                            followings = followings,
                            isLoading = loadingFollowings,
                            hasMore = followingsHasMore,
                            bottomContentPadding = bottomBarClearance,
                            onBack = { subPage = null },
                            onLoadMore = { loadFollowings(reset = false) },
                            onOpenArtist = { mid -> subPage = SubPage.Artist(mid) },
                        )

                        SubPage.Liked -> CollectionDetailScreen(
                            title = tr("红心歌单", "Red Heart Playlist"),
                            subtitle = tr("${favorites.size} 首红心收藏 · 置顶歌单", "${favorites.size} red-heart tracks · Pinned"),
                            coverUrl = favorites.firstOrNull()?.coverUrl.orEmpty(),
                            tracks = favorites,
                            isLoading = false,
                            playbackState = playbackState,
                            cleanTitleEnabled = cleanTitleEnabled,
                            offlineKeys = offlineMap.keys,
                            bottomContentPadding = bottomBarClearance,
                            onBack = { subPage = null },
                            onPlayAll = { shuffle -> app.playerController.playQueue(favorites, 0, shuffle) },
                            onPlayTrack = { t, q -> app.playerController.playTrack(t, q) },
                            onTrackMore = { actionSheetTrack = it },
                        )

                        SubPage.Offline -> CollectionDetailScreen(
                            title = tr("缓存音乐", "Cached Music"),
                            subtitle = tr(
                                "${cachedMusicTracks.size} 首 · ${com.bilipure.music.core.util.Formatters.formatFileSize(totalCachedMusicBytes)} · 按缓存时间排序",
                                "${cachedMusicTracks.size} tracks · ${com.bilipure.music.core.util.Formatters.formatFileSize(totalCachedMusicBytes)} · Sorted by time",
                            ),
                            coverUrl = cachedMusicTracks.firstOrNull()?.coverUrl.orEmpty(),
                            tracks = cachedMusicTracks,
                            isLoading = false,
                            playbackState = playbackState,
                            cleanTitleEnabled = cleanTitleEnabled,
                            offlineKeys = allCachedKeys,
                            bottomContentPadding = bottomBarClearance,
                            secondaryActionLabel = if (cachedMusicTracks.isNotEmpty()) tr("清空全部缓存", "Clear All Cache") else null,
                            onSecondaryAction = if (cachedMusicTracks.isNotEmpty()) {
                                {
                                    app.streamCacheManager.clearAllCache()
                                    app.libraryRepository.clearAllOffline()
                                    Toast.makeText(context, tr(language, "已清空全部缓存音乐", "All cached music cleared"), Toast.LENGTH_SHORT).show()
                                }
                            } else null,
                            onBack = { subPage = null },
                            onPlayAll = { shuffle -> app.playerController.playQueue(cachedMusicTracks, 0, shuffle) },
                            onPlayTrack = { t, q -> app.playerController.playTrack(t, q) },
                            onTrackMore = { actionSheetTrack = it },
                        )

                        SubPage.History -> CollectionDetailScreen(
                            title = tr("最近播放", "Play History"),
                            subtitle = tr("${history.size} 条播放记录", "${history.size} recent plays"),
                            coverUrl = history.firstOrNull()?.coverUrl.orEmpty(),
                            tracks = history,
                            isLoading = false,
                            playbackState = playbackState,
                            cleanTitleEnabled = cleanTitleEnabled,
                            offlineKeys = offlineMap.keys,
                            bottomContentPadding = bottomBarClearance,
                            secondaryActionLabel = tr("清空播放历史", "Clear Play History"),
                            onSecondaryAction = {
                                app.libraryRepository.clearHistory()
                                Toast.makeText(context, tr(language, "播放历史已清空", "Play history cleared"), Toast.LENGTH_SHORT).show()
                            },
                            onBack = { subPage = null },
                            onPlayAll = { shuffle -> app.playerController.playQueue(history, 0, shuffle) },
                            onPlayTrack = { t, q -> app.playerController.playTrack(t, q) },
                            onTrackMore = { actionSheetTrack = it },
                        )

                        is SubPage.LocalPlaylist -> CollectionDetailScreen(
                            title = target.playlist.name,
                            subtitle = tr("${subPageTracks.size} 首歌曲", "${subPageTracks.size} tracks"),
                            coverUrl = target.playlist.coverUrl,
                            tracks = subPageTracks,
                            isLoading = subPageLoading,
                            playbackState = playbackState,
                            cleanTitleEnabled = cleanTitleEnabled,
                            offlineKeys = offlineMap.keys,
                            bottomContentPadding = bottomBarClearance,
                            canDeleteCollection = true,
                            onDeleteCollection = {
                                app.libraryRepository.deletePlaylist(target.playlist.id)
                                subPage = null
                                Toast.makeText(context, tr(language, "已删除歌单", "Playlist deleted"), Toast.LENGTH_SHORT).show()
                            },
                            onBack = { subPage = null },
                            onPlayAll = { shuffle -> app.playerController.playQueue(subPageTracks, 0, shuffle) },
                            onPlayTrack = { t, q -> app.playerController.playTrack(t, q) },
                            onTrackMore = { actionSheetTrack = it },
                        )

                        is SubPage.BiliFavoriteFolder -> CollectionDetailScreen(
                            title = target.folder.title,
                            subtitle = tr("B 站云端收藏夹 · ${subPageTracks.size} 首", "Bilibili Cloud Folder · ${subPageTracks.size} tracks"),
                            coverUrl = target.folder.coverUrl,
                            tracks = subPageTracks,
                            isLoading = subPageLoading,
                            playbackState = playbackState,
                            cleanTitleEnabled = cleanTitleEnabled,
                            offlineKeys = offlineMap.keys,
                            bottomContentPadding = bottomBarClearance,
                            secondaryActionLabel = tr("一键导入为本地歌单", "Import as Local Playlist"),
                            onSecondaryAction = {
                                scope.launch {
                                    app.libraryRepository.createPlaylist(
                                        name = target.folder.title,
                                        description = "导入自 B 站收藏夹",
                                        initialTracks = subPageTracks,
                                        isBiliSynced = true,
                                        biliMediaId = target.folder.mediaId,
                                    )
                                    Toast.makeText(context, "已导入到本地歌单：${target.folder.title}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onBack = { subPage = null },
                            onPlayAll = { shuffle -> app.playerController.playQueue(subPageTracks, 0, shuffle) },
                            onPlayTrack = { t, q -> app.playerController.playTrack(t, q) },
                            onTrackMore = { actionSheetTrack = it },
                        )

                        is SubPage.CuratedPlaylist -> CollectionDetailScreen(
                            title = target.curated.title,
                            subtitle = target.curated.subtitle,
                            coverUrl = target.curated.coverUrl,
                            tracks = target.curated.tracks,
                            isLoading = false,
                            playbackState = playbackState,
                            cleanTitleEnabled = cleanTitleEnabled,
                            offlineKeys = offlineMap.keys,
                            bottomContentPadding = bottomBarClearance,
                            secondaryActionLabel = "存为本地歌单",
                            onSecondaryAction = {
                                scope.launch {
                                    app.libraryRepository.createPlaylist(
                                        name = target.curated.title,
                                        description = target.curated.subtitle,
                                        initialTracks = target.curated.tracks,
                                    )
                                    Toast.makeText(context, "已保存为本地歌单：${target.curated.title}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onBack = { subPage = null },
                            onPlayAll = { shuffle -> app.playerController.playQueue(target.curated.tracks, 0, shuffle) },
                            onPlayTrack = { t, q -> app.playerController.playTrack(t, q) },
                            onTrackMore = { actionSheetTrack = it },
                        )

                        is SubPage.Artist -> ArtistDetailScreen(
                            artist = artistProfile,
                            isLoading = subPageLoading,
                            playbackState = playbackState,
                            cleanTitleEnabled = cleanTitleEnabled,
                            offlineKeys = offlineMap.keys,
                            bottomContentPadding = bottomBarClearance,
                            onBack = {
                                if (returnSubPageAfterArtist != null) {
                                    subPage = returnSubPageAfterArtist
                                    returnSubPageAfterArtist = null
                                } else {
                                    subPage = null
                                }
                            },
                            onPlayTrack = { t, q -> app.playerController.playTrack(t, q) },
                            onTrackMore = { actionSheetTrack = it },
                        )

                        is SubPage.ArticleSearch -> ArticleSearchScreen(
                            api = app.biliApi,
                            query = dedicatedArticleSearchQuery,
                            activeQuery = dedicatedArticleActiveQuery,
                            results = dedicatedArticleSearchResults,
                            summaryHint = dedicatedArticleSearchHint,
                            usedAi = dedicatedArticleSearchUsedAi,
                            isLoading = dedicatedArticleSearchLoading,
                            isLoadingMore = dedicatedArticleSearchLoadingMore,
                            hasMore = dedicatedArticleSearchHasMore,
                            errorMsg = dedicatedArticleSearchError,
                            searchHistory = articleSearchHistory,
                            feedbackProfile = articleFeedback,
                            initialQuery = target.initialQuery,
                            bottomContentPadding = bottomBarClearance,
                            onQueryChange = { dedicatedArticleSearchQuery = it },
                            onExecuteSearch = { q -> runDedicatedArticleSearch(q) },
                            onClearSearch = { clearDedicatedArticleSearch() },
                            onLoadMore = { loadMoreDedicatedArticleSearch() },
                            onRemoveHistory = { app.preferences.removeArticleSearchQuery(it) },
                            onClearHistory = { app.preferences.clearArticleSearchHistory() },
                            onOpenArticle = { item ->
                                returnSubPageAfterArticleReader = SubPage.ArticleSearch()
                                subPage = SubPage.ArticleReader(item, scrollToComments = false)
                            },
                            onOpenArticleComments = { item ->
                                returnSubPageAfterArticleReader = SubPage.ArticleSearch()
                                subPage = SubPage.ArticleReader(item, scrollToComments = true)
                            },
                            onToggleArticleLike = { item -> toggleFeedArticleLike(item) },
                            onSubmitArticleFeedback = { item, hideCard, likedTags, likedAuthors, dislikedTags, dislikedAuthors, reasons, mutedKw ->
                                app.aiMusicService.invalidateColumnPrefetch()
                                app.preferences.applyArticleFeedback(
                                    hideArticleId = if (hideCard) item.id else null,
                                    addLikedTags = likedTags,
                                    addLikedAuthors = likedAuthors,
                                    addDislikedTags = dislikedTags,
                                    addDislikedAuthors = dislikedAuthors,
                                    addDislikedReasons = reasons,
                                    addMutedKeyword = mutedKw,
                                )
                                scheduleArticlePrefetch(articleTopic, articlePage + 1, articleDynamicOffset)
                                if (hideCard) {
                                    dedicatedArticleSearchResults = dedicatedArticleSearchResults.filterNot { it.id == item.id }
                                    articleItems = articleItems.filterNot { it.id == item.id }
                                    Toast.makeText(context, "已反馈给 AI，将减少类似内容推荐", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "已记住你的喜好，AI 将多推荐此类图文", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onRemoveFeedbackItem = { likedTag, dislikedTag, dislikedAuthor, mutedKw ->
                                app.aiMusicService.invalidateColumnPrefetch()
                                app.preferences.removeArticleFeedbackItem(
                                    likedTag = likedTag,
                                    dislikedTag = dislikedTag,
                                    dislikedAuthor = dislikedAuthor,
                                    mutedKeyword = mutedKw,
                                )
                            },
                            onClearFeedbackProfile = {
                                app.aiMusicService.invalidateColumnPrefetch()
                                app.preferences.clearArticleFeedback()
                            },
                            onBack = {
                                clearDedicatedArticleSearch()
                                returnSubPageAfterArticleReader = null
                                subPage = null
                            },
                        )

                        is SubPage.ArticleReader -> BiliArticleReaderScreen(
                            article = target.article,
                            biliApi = app.biliApi,
                            aiMusicService = app.aiMusicService,
                            bottomBarClearance = bottomBarClearance.calculateBottomPadding(),
                            scrollToCommentsInitially = target.scrollToComments,
                            onArticleUpdated = { updated ->
                                articleItems = articleItems.map { if (it.id == updated.id) updated else it }
                                dedicatedArticleSearchResults = dedicatedArticleSearchResults.map { if (it.id == updated.id) updated else it }
                            },
                            onOpenAuthorProfile = { mid ->
                                returnSubPageAfterArtist = target
                                subPage = SubPage.Artist(mid)
                            },
                            onSearchRelated = { query ->
                                returnSubPageAfterArtist = null
                                returnSubPageAfterArticleReader = null
                                selectedTab = MainTab.HOME
                                scope.launch { homePagerState.scrollToPage(0) }
                                clearDedicatedArticleSearch()
                                subPage = SubPage.ArticleSearch(initialQuery = query)
                            },
                            onBack = {
                                returnSubPageAfterArtist = null
                                if (returnSubPageAfterArticleReader != null) {
                                    subPage = returnSubPageAfterArticleReader
                                    returnSubPageAfterArticleReader = null
                                } else {
                                    subPage = null
                                }
                            },
                        )
                    }
                } else {
                    when (target as MainTab) {
                        MainTab.HOME -> {
                            val activeRanking = if (selectedHomeMood == HomeMoodTab.ALL) ranking else moodRanking.ifEmpty { ranking }
                            val fallbackCurated = remember(recommendations, activeRanking, selectedHomeMood) {
                                val pool = (if (selectedHomeMood == HomeMoodTab.ALL) recommendations + ranking else moodRanking)
                                    .distinctBy { it.uniqueKey }
                                if (pool.isEmpty()) emptyList() else {
                                    val c1 = pool.take(12)
                                    val c2 = pool.drop(6).take(12).ifEmpty { c1 }
                                    val c3 = pool.drop(12).take(12).ifEmpty { c1.reversed() }
                                    val moodName = tr(language, selectedHomeMood.label, when (selectedHomeMood) {
                                        HomeMoodTab.ALL -> "Daily"
                                        HomeMoodTab.CHINESE -> "Mandopop"
                                        HomeMoodTab.JAPANESE -> "J-Pop"
                                        HomeMoodTab.INSTRUMENTAL -> "Pure"
                                        HomeMoodTab.LIVE -> "Live"
                                    })
                                    listOf(
                                        HomeCuratedPlaylist(
                                            id = "fb_daily_${selectedHomeMood.id}",
                                            title = if (selectedHomeMood == HomeMoodTab.ALL) {
                                                tr(language, "每日私人推荐", "Daily Mix")
                                            } else {
                                                tr(language, "${moodName}每日精选", "$moodName Mix")
                                            },
                                            subtitle = tr(language, "${c1.size}首 · 专属口味", "${c1.size} tracks · For You"),
                                            tag = tr(language, "每日精选", "Daily Pick"),
                                            coverUrl = c1.firstOrNull()?.coverUrl.orEmpty(),
                                            tracks = c1,
                                            isAiGenerated = false,
                                        ),
                                        HomeCuratedPlaylist(
                                            id = "fb_hires_${selectedHomeMood.id}",
                                            title = tr(language, "Hi-Res 臻品现场", "Hi-Res Master Stage"),
                                            subtitle = tr(language, "${c2.size}首 · 高品音质", "${c2.size} tracks · Lossless"),
                                            tag = tr(language, "母带现场", "Hi-Res Live"),
                                            coverUrl = c2.firstOrNull()?.coverUrl.orEmpty(),
                                            tracks = c2,
                                            isAiGenerated = false,
                                        ),
                                        HomeCuratedPlaylist(
                                            id = "fb_night_${selectedHomeMood.id}",
                                            title = tr(language, "深夜静谧纯音", "Midnight Ambient"),
                                            subtitle = tr(language, "${c3.size}首 · 沉浸氛围", "${c3.size} tracks · Chill"),
                                            tag = tr(language, "氛围特辑", "Atmosphere"),
                                            coverUrl = c3.firstOrNull()?.coverUrl.orEmpty(),
                                            tracks = c3,
                                            isAiGenerated = false,
                                        ),
                                    )
                                }
                            }
                            val displayCurated = aiCuratedPlaylists.ifEmpty { fallbackCurated }

                            HorizontalPager(
                                state = homePagerState,
                                beyondViewportPageCount = 1,
                                modifier = Modifier.fillMaxSize(),
                            ) { page ->
                                if (page == 0) {
                                    BiliArticleColumnScreen(
                                        selectedTopic = articleTopic,
                                        articles = articleItems,
                                        summaryHint = articleSummaryHint,
                                        usedAi = articleUsedAi,
                                        isLoading = isArticlesLoading,
                                        isLoadingMore = isArticlesLoadingMore,
                                        hasMoreArticles = hasMoreArticles,
                                        hasDeepSeekKey = isDeepSeekConfigured,
                                        searchQuery = articleSearchInput,
                                        activeSearchQuery = activeArticleSearch,
                                        bottomBarClearance = 20.dp,
                                        feedbackProfile = articleFeedback,
                                        onSearchQueryChange = { articleSearchInput = it },
                                        onSubmitSearch = { q -> searchArticleColumn(q) },
                                        onClearSearch = {
                                            articleSearchInput = ""
                                            if (activeArticleSearch.isNotBlank()) {
                                                loadArticleColumn(topic = articleTopic, clearCurrent = true)
                                            }
                                        },
                                        onOpenSearch = {
                                            clearDedicatedArticleSearch()
                                            returnSubPageAfterArticleReader = null
                                            subPage = SubPage.ArticleSearch()
                                        },
                                        onSelectTopic = { tab ->
                                            articleSearchInput = ""
                                            loadArticleColumn(topic = tab, clearCurrent = true)
                                        },
                                        onRefresh = {
                                            if (activeArticleSearch.isNotBlank()) {
                                                searchArticleColumn(activeArticleSearch)
                                            } else {
                                                loadArticleColumn(
                                                    topic = articleTopic,
                                                    clearCurrent = false,
                                                    advanceCursor = true,
                                                )
                                            }
                                        },
                                        onLoadMore = { loadMoreArticleColumn() },
                                        onOpenArticle = { item -> subPage = SubPage.ArticleReader(item, scrollToComments = false) },
                                        onOpenArticleComments = { item -> subPage = SubPage.ArticleReader(item, scrollToComments = true) },
                                        onToggleArticleLike = { item -> toggleFeedArticleLike(item) },
                                        onSubmitArticleFeedback = { item, hideCard, likedTags, likedAuthors, dislikedTags, dislikedAuthors, reasons, mutedKw ->
                                            app.aiMusicService.invalidateColumnPrefetch()
                                            app.preferences.applyArticleFeedback(
                                                hideArticleId = if (hideCard) item.id else null,
                                                addLikedTags = likedTags,
                                                addLikedAuthors = likedAuthors,
                                                addDislikedTags = dislikedTags,
                                                addDislikedAuthors = dislikedAuthors,
                                                addDislikedReasons = reasons,
                                                addMutedKeyword = mutedKw,
                                            )
                                            // Immediately refill the 45-post reservoir using the new AI preferences
                                            scheduleArticlePrefetch(articleTopic, articlePage + 1, articleDynamicOffset)
                                            if (hideCard) {
                                                articleItems = articleItems.filterNot { it.id == item.id }
                                                Toast.makeText(context, "已反馈给 AI，将减少类似内容推荐", Toast.LENGTH_SHORT).show()
                                            } else {
                                                Toast.makeText(context, "已记住你的喜好，AI 将多推荐此类图文", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        onRemoveFeedbackItem = { likedTag, dislikedTag, dislikedAuthor, mutedKw ->
                                            app.aiMusicService.invalidateColumnPrefetch()
                                            app.preferences.removeArticleFeedbackItem(
                                                likedTag = likedTag,
                                                dislikedTag = dislikedTag,
                                                dislikedAuthor = dislikedAuthor,
                                                mutedKeyword = mutedKw,
                                            )
                                        },
                                        onClearFeedbackProfile = {
                                            app.aiMusicService.invalidateColumnPrefetch()
                                            app.preferences.clearArticleFeedback()
                                        },
                                        onOpenDeepSeekConfig = { showDeepSeekConfig = true },
                                        onSwipeBackToHome = {
                                            scope.launch { homePagerState.animateScrollToPage(1) }
                                        },
                                    )
                                } else {
                                    PureWhiteHomeScreen(
                                        dailyTracks = filterSingleTracks(ranking + recommendations),
                                        aiMixTracks = aiMixTasteTracks,
                                        curatedPlaylists = displayCurated,
                                        favorites = favorites,
                                        favoriteKeys = favoriteKeys,
                                        jpTracks = jpTracks,
                                        isRefreshingJp = isRefreshingJp,
                                        englishTracks = englishChartTracks,
                                        isRefreshingEnglish = isRefreshingEn,
                                        instrumentalTracks = instrumentalChartTracks,
                                        isRefreshingInstrumental = isRefreshingInst,
                                        chineseTracks = chineseChartTracks,
                                        isRefreshingChinese = isRefreshingCn,
                                        isRefreshing = isPureWhitePullRefreshing,
                                        playbackState = playbackState,
                                        cleanTitleEnabled = cleanTitleEnabled,
                                        bottomContentPadding = bottomBarClearance,
                                        onPullRefresh = {
                                            if (!isPureWhitePullRefreshing) {
                                                scope.launch {
                                                    isPureWhitePullRefreshing = true
                                                    val startedAt = System.currentTimeMillis()
                                                    runCatching {
                                                        withTimeoutOrNull(3200L) {
                                                            coroutineScope {
                                                                val recJob = async { runCatching { app.biliApi.getMusicRecommendations() }.getOrNull() }
                                                                val rankJob = async { runCatching { app.biliApi.getMusicRanking() }.getOrNull() }
                                                                val recs = recJob.await()
                                                                val ranks = rankJob.await()
                                                                if (!recs.isNullOrEmpty()) recommendations = recs
                                                                if (!ranks.isNullOrEmpty()) ranking = ranks
                                                            }
                                                        }
                                                    }
                                                    // Refresh 4x10 streams & DeepSeek AI asynchronously so slow LLM calls never hold pull-space open
                                                    loadPureWhiteExtraStreams(forceRefresh = true)
                                                    if (isDeepSeekConfigured) {
                                                        runHomeAiCuration(HomeMoodTab.ALL, userTriggered = false)
                                                    }
                                                    val elapsed = System.currentTimeMillis() - startedAt
                                                    if (elapsed < 480L) {
                                                        delay(480L - elapsed)
                                                    }
                                                    isPureWhitePullRefreshing = false
                                                }
                                            }
                                        },
                                        onOpenLittleTv = { subPage = SubPage.LittleTv },
                                        onRefreshJp = { refreshJpBatch() },
                                        onRefreshEnglish = { refreshEnglishBatch() },
                                        onRefreshInstrumental = { refreshInstrumentalBatch() },
                                        onRefreshChinese = { refreshChineseBatch() },
                                        onOpenAiMatch = { subPage = SubPage.AiMatch },
                                        onOpenSearch = { subPage = SubPage.Search },
                                        onOpenCuratedPlaylist = { card -> subPage = SubPage.CuratedPlaylist(card) },
                                        onPlayCuratedPlaylist = { card ->
                                            if (card.tracks.isNotEmpty()) {
                                                app.playerController.playQueue(card.tracks, 0, shuffle = false)
                                            }
                                        },
                                        onPlayTrack = { t, q -> app.playerController.playTrack(t, q) },
                                        onToggleFavorite = { t -> app.libraryRepository.toggleFavorite(t) },
                                    )
                                }
                            }
                        }

                        MainTab.PLAYLIST -> AiMatchScreen(
                            store = app.playlistMatchStore,
                            authService = app.externalMusicAuthService,
                            isDeepSeekConfigured = isDeepSeekConfigured,
                            deepSeekModelShortLabel = deepSeekModelShortLabel,
                            favoriteKeys = favoriteKeys,
                            playbackState = playbackState,
                            cleanTitleEnabled = cleanTitleEnabled,
                            bottomContentPadding = bottomBarClearance,
                            onOpenDeepSeekConfig = { showDeepSeekConfig = true },
                            onPlayTrack = { t, q -> app.playerController.playTrack(t, q) },
                            onToggleFavorite = { t -> app.libraryRepository.toggleFavorite(t) },
                            onAddToPlaylist = { t -> playlistPickerTrack = t },
                            onSaveTracksAsPlaylist = { name, desc, tracks ->
                                scope.launch {
                                    app.libraryRepository.createPlaylist(
                                        name = name,
                                        description = desc,
                                        initialTracks = tracks,
                                    )
                                }
                            },
                            onOpenLocalPlaylist = { plId ->
                                app.libraryRepository.playlists.value
                                    .firstOrNull { it.id == plId }
                                    ?.let { pl -> subPage = SubPage.LocalPlaylist(pl) }
                            },
                        )

                        MainTab.MINE -> PureWhiteMineScreen(
                            likedCount = favorites.size,
                            likedCoverUrl = favorites.firstOrNull()?.coverUrl.orEmpty(),
                            historyCount = history.size,
                            historyCoverUrl = history.firstOrNull()?.coverUrl.orEmpty(),
                            offlineCount = cachedMusicTracks.size,
                            offlineCoverUrl = cachedMusicTracks.firstOrNull()?.coverUrl.orEmpty(),
                            offlineSizeBytes = totalCachedMusicBytes,
                            localPlaylists = localPlaylists,
                            playlistOrder = playlistOrder,
                            currentUser = currentUser,
                            biliFavFolders = biliFavFolders,
                            isDeepSeekConfigured = isDeepSeekConfigured,
                            deepSeekModelLabel = deepSeekModelDisplayLabel,
                            bottomContentPadding = bottomBarClearance,
                            onOpenSettings = { subPage = SubPage.Settings },
                            onToggleDarkMode = app.preferences::toggleDarkMode,
                            onOpenQrLogin = { showQrLogin = true },
                            onLogout = { performBiliLogout() },
                            onOpenDeepSeekConfig = { showDeepSeekConfig = true },
                            onOpenLiked = { subPage = SubPage.Liked },
                            onPlayLiked = {
                                if (favorites.isNotEmpty()) {
                                    app.playerController.playQueue(favorites, 0, shuffle = false)
                                }
                            },
                            onOpenHistory = { subPage = SubPage.History },
                            onPlayHistory = {
                                if (history.isNotEmpty()) {
                                    app.playerController.playQueue(history, 0, shuffle = false)
                                }
                            },
                            onOpenOffline = { subPage = SubPage.Offline },
                            onPlayOffline = {
                                val offlineTracks = offlineRecords.map { it.track }
                                if (offlineTracks.isNotEmpty()) {
                                    app.playerController.playQueue(offlineTracks, 0, shuffle = false)
                                }
                            },
                            onOpenLocalPlaylistsList = { subPage = SubPage.LocalPlaylistsList },
                            onOpenLocalPlaylist = { subPage = SubPage.LocalPlaylist(it) },
                            onCreatePlaylist = { name ->
                                scope.launch { app.libraryRepository.createPlaylist(name) }
                            },
                            onOpenBiliFavList = { subPage = SubPage.BiliFavList },
                            onOpenBiliFavFolder = { subPage = SubPage.BiliFavoriteFolder(it) },
                            onStartRoam = {
                                app.playerController.startRoamRadio()
                                showNowPlaying = true
                            },
                            onOpenFollowings = { subPage = SubPage.Followings },
                            onSyncPlaylistToBili = { plId, folderTitle, isPrivate ->
                                biliFolderSyncJob?.cancel()
                                biliFolderSyncUi = BiliFolderSyncUiState(
                                    folderTitle = folderTitle,
                                    isRunning = true,
                                    currentTrackTitle = "正在读取本地歌单…",
                                )
                                biliFolderSyncJob = scope.launch {
                                    val tracksToSync = if (plId == null) {
                                        favorites
                                    } else {
                                        app.libraryRepository.getPlaylistTracks(plId)
                                    }
                                    biliFolderSyncUi = BiliFolderSyncUiState(
                                        folderTitle = folderTitle,
                                        isRunning = true,
                                        currentIndex = 0,
                                        totalCount = tracksToSync.size,
                                        currentTrackTitle = "正在 B 站新建收藏夹…",
                                    )
                                    val result = app.biliApi.syncPlaylistToNewBiliFavFolder(
                                        folderTitle = folderTitle,
                                        tracks = tracksToSync,
                                        isPrivate = isPrivate,
                                        onProgress = { cur, total, title ->
                                            biliFolderSyncUi = BiliFolderSyncUiState(
                                                folderTitle = folderTitle,
                                                isRunning = true,
                                                currentIndex = cur,
                                                totalCount = total,
                                                currentTrackTitle = title,
                                            )
                                        },
                                    )
                                    result.onSuccess { report ->
                                        biliFolderSyncUi = BiliFolderSyncUiState(
                                            folderTitle = report.folderTitle,
                                            isRunning = false,
                                            currentIndex = report.totalTracks,
                                            totalCount = report.totalTracks,
                                            report = report,
                                        )
                                        loadUserAndFavorites()
                                    }.onFailure { err ->
                                        biliFolderSyncUi = BiliFolderSyncUiState(
                                            folderTitle = folderTitle,
                                            isRunning = false,
                                            errorMessage = err.message ?: "同步到 B 站收藏夹失败",
                                        )
                                    }
                                }
                            },
                        )

                        MainTab.SETTINGS -> SettingsScreen(
                            currentTheme = themeId,
                            currentLanguage = language,
                            currentPlayerStyle = playerStyle,
                            currentUser = currentUser,
                            isDeepSeekConfigured = isDeepSeekConfigured,
                            deepSeekModelLabel = deepSeekModelDisplayLabel,
                            preferredQuality = preferredQuality,
                            autoPlayNext = autoPlayNext,
                            cleanTitleEnabled = cleanTitleEnabled,
                            volumeHapticEnabled = volumeHapticEnabled,
                            seekHapticEnabled = seekHapticEnabled,
                            ambientBgEnabled = ambientBgEnabled,
                            glassEffectEnabled = glassEffectEnabled,
                            splashDurationMs = splashDurationMs,
                            splashCustomImagePath = splashCustomImagePath,
                            splashCustomSlogan = splashCustomSlogan,
                            splashShowLogo = splashShowLogo,
                            splashShowSlogan = splashShowSlogan,
                            splashHapticEnabled = splashHapticEnabled,
                            showLyricTranslation = showLyricTranslation,
                            autoAiLyrics = autoAiLyrics,
                            eqEnabled = playbackState.eqEnabled,
                            eqPreset = playbackState.eqPreset,
                            sleepTimerRemainingSec = playbackState.sleepTimerRemainingSec,
                            offlineSizeBytes = totalCachedMusicBytes,
                            offlineCount = cachedMusicTracks.size,
                            streamCacheBytes = streamCacheStats.totalBytes,
                            streamCacheCount = streamCacheStats.trackCount,
                            streamCacheLimitMb = streamCacheLimitMb,
                            historyCount = history.size,
                            aiTasteSummary = aiTasteSummary,
                            isAiCurating = isAiCurating,
                            bottomContentPadding = bottomBarClearance,
                            onOpenThemeSwitcher = { showThemeSwitcher = true },
                            onSelectLanguage = { app.preferences.setLanguage(it) },
                            onSelectPlayerStyle = { app.preferences.setPlayerStyle(it) },
                            onSelectQuality = { q ->
                                app.preferences.setAudioQuality(q)
                                app.playerController.reloadCurrentStreamForQualityChange()
                            },
                            onToggleAutoPlayNext = { app.preferences.setAutoPlayNext(it) },
                            onToggleCleanTitle = { app.preferences.setCleanTitleEnabled(it) },
                            onToggleVolumeHaptic = { app.preferences.setVolumeHapticEnabled(it) },
                            onToggleSeekHaptic = { app.preferences.setSeekHapticEnabled(it) },
                            onToggleAmbientBg = { app.preferences.setAmbientBgEnabled(it) },
                            onToggleGlassEffect = { app.preferences.setGlassEffectEnabled(it) },
                            onUpdateSplashDuration = { app.preferences.setSplashDurationMs(it) },
                            onUpdateSplashImagePath = { app.preferences.setSplashCustomImagePath(it) },
                            onUpdateSplashSlogan = { app.preferences.setSplashCustomSlogan(it) },
                            onToggleSplashShowLogo = { app.preferences.setSplashShowLogo(it) },
                            onToggleSplashShowSlogan = { app.preferences.setSplashShowSlogan(it) },
                            onToggleSplashHaptic = { app.preferences.setSplashHapticEnabled(it) },
                            onPreviewSplash = onRequestPreviewSplash,
                            onToggleLyricTranslation = { app.playerController.setLyricTranslationEnabled(it) },
                            onToggleAutoAiLyrics = { app.preferences.setAutoAiLyrics(it) },
                            onOpenDeepSeekConfig = { showDeepSeekConfig = true },
                            onOpenEqualizer = { showEqualizer = true },
                            onOpenSleepTimer = { showSleepTimer = true },
                            onOpenOffline = { subPage = SubPage.Offline },
                            onRebuildTasteProfile = { runHomeAiCuration(selectedHomeMood, userTriggered = true) },
                            onOpenQrLogin = { showQrLogin = true },
                            onLogout = {
                                scope.launch {
                                    app.passportService.logout()
                                    currentUser = null
                                    biliFavFolders = emptyList()
                                    followings = emptyList()
                                    Toast.makeText(context, "已退出 B 站账号登录", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onClearOfflineCache = { app.libraryRepository.clearAllOffline() },
                            onUpdateStreamCacheLimitMb = { app.preferences.setStreamCacheLimitMb(it) },
                            onClearStreamCache = { app.streamCacheManager.clearAllCache() },
                            onClearLyricsCache = { app.lyricsRepository.clearCache() },
                            onClearHistory = { app.libraryRepository.clearHistory() },
                            onClearSearchHistory = {
                            app.preferences.clearSearchHistory()
                            app.preferences.clearArticleSearchHistory()
                        },
                        )
                    }
                }
            }

            // Bottom Floating Mini Player + Floating Navigation Dock (hidden when browsing Bilibili Graphic Column!)
            val showBottomDock = subPage == null && !(selectedTab == MainTab.HOME && homePagerState.currentPage == 0)
            AnimatedVisibility(
                visible = showBottomDock,
                enter = slideInVertically(tween(220)) { it } + fadeIn(tween(180)),
                exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(140)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            ) {
                // Subtle mist gradient fade behind the 3-part floating dock so scrolled white cards softly recede
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.45f to palette.bgCanvas.copy(alpha = 0.78f),
                                1.0f to palette.bgCanvas.copy(alpha = 0.96f),
                            )
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    WhiteCardFloatingDock(
                        selectedTab = selectedTab,
                        playbackState = playbackState,
                        cleanTitleEnabled = cleanTitleEnabled,
                        onSelectHome = {
                            subPage = null
                            if (selectedTab == MainTab.HOME && homePagerState.currentPage != 1) {
                                scope.launch { homePagerState.animateScrollToPage(1) }
                            } else {
                                selectedTab = MainTab.HOME
                            }
                        },
                        onSelectMine = {
                            subPage = null
                            selectedTab = MainTab.MINE
                        },
                        onOpenNowPlaying = { showNowPlaying = true },
                        onSkipPrevious = { app.playerController.skipPrevious(restartCurrentIfPastIntro = false) },
                        onSkipNext = { app.playerController.skipNext() },
                        onFallbackPlay = {
                            val seed = (recommendations + ranking).firstOrNull()
                            if (seed != null) {
                                app.playerController.playTrack(seed, (recommendations + ranking).take(20))
                            } else {
                                subPage = SubPage.Search
                            }
                        },
                    )
                }
            }
            if (subPage != null && subPage != SubPage.Settings && subPage != SubPage.Search && subPage !is SubPage.ArticleSearch && subPage !is SubPage.ArticleReader && subPage != SubPage.LittleTv && subPage !is SubPage.LittleTvPlayer && playbackState.currentTrack != null) {
                // Subpages (AI Match, Collections): centered compact pure-white Mini Player pill only (hidden on Search & Settings!)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    WhiteCardCompactMiniPlayerPill(
                        track = playbackState.currentTrack!!,
                        cleanTitleEnabled = cleanTitleEnabled,
                        onClick = { showNowPlaying = true },
                        canSwipeTracks = playbackState.queue.size > 1,
                        onSkipPrevious = { app.playerController.skipPrevious(restartCurrentIfPastIntro = false) },
                        onSkipNext = { app.playerController.skipNext() },
                    )
                }
            }
        }

        // Scrim + Interactive Physics-Driven Full-Screen Now Playing Sheet
        val curTrack = playbackState.currentTrack
        if (sheetProgress.value > 0.005f && curTrack != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f * clampedSheet)),
            )
            val sheetCorner = (28f * (1f - clampedSheet)).dp
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = (1f - sheetProgress.value).coerceAtLeast(0f) * rootHeightPx
                    }
                    .clip(RoundedCornerShape(topStart = sheetCorner, topEnd = sheetCorner)),
            ) {
                NowPlayingScreen(
                    state = playbackState,
                    positionFlow = app.playerController.playbackPositionMs,
                    playerStyle = playerStyle,
                    preferredQuality = preferredQuality,
                    cleanTitleEnabled = cleanTitleEnabled,
                    coverColors = coverColors,
                    isFavorite = curTrack.uniqueKey in favoriteKeys,
                    isCached = curTrack.uniqueKey in offlineMap,
                    downloadProgress = downloadProgressMap[curTrack.uniqueKey],
                    sheetDragModifier = pullToDismissModifier,
                    onCollapse = { showNowPlaying = false },
                    onTogglePlayPause = { app.playerController.togglePlayPause() },
                    onSkipPrevious = { app.playerController.skipPrevious() },
                    onSkipNext = { app.playerController.skipNext() },
                    onSeekTo = { app.playerController.seekTo(it) },
                    onCyclePlayMode = { app.playerController.cyclePlayMode() },
                    onToggleFavorite = { app.libraryRepository.toggleFavorite(curTrack) },
                    onOpenMore = { actionSheetTrack = it },
                    onOpenArtist = { mid ->
                        if (mid > 0L) {
                            showNowPlaying = false
                            subPage = SubPage.Artist(mid)
                        } else if (curTrack.bvid.isNotBlank()) {
                            scope.launch {
                                val resolvedMid = runCatching {
                                    app.biliApi.getVideoDetail(curTrack.bvid).artistMid
                                }.getOrDefault(0L)
                                if (resolvedMid > 0L) {
                                    showNowPlaying = false
                                    subPage = SubPage.Artist(resolvedMid)
                                } else {
                                    Toast.makeText(context, tr(language, "暂未获取到该歌手主页", "Artist profile unavailable"), Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    },
                    onOpenEqualizer = { showEqualizer = true },
                    onOpenSleepTimer = { showSleepTimer = true },
                    onOpenComments = { commentsTrack = it },
                    onSelectQuality = { q ->
                        app.preferences.setAudioQuality(q)
                        app.playerController.reloadCurrentStreamForQualityChange()
                    },
                    onDownloadOrDelete = { triggerDownloadOrDelete(it) },
                    onSelectQueueIndex = { app.playerController.playIndex(it) },
                    onRemoveQueueIndex = { app.playerController.removeFromQueue(it) },
                    onClearQueue = {
                        app.playerController.clearQueue()
                        showNowPlaying = false
                    },
                    onRefreshLyrics = { app.playerController.loadLyrics(curTrack, forceRefresh = true) },
                    onSearchManualLyrics = { kw -> app.playerController.searchManualLyrics(kw) },
                    onSelectLyricSource = { app.playerController.selectLyricCandidate(it) },
                    onAdjustLyricOffset = { app.playerController.adjustLyricOffset(it) },
                    onToggleLyricTranslation = { app.playerController.toggleLyricTranslation() },
                    onAiRecognizeLyrics = {
                        app.playerController.aiRecognizeLyrics {
                            showDeepSeekConfig = true
                            Toast.makeText(context, "请先配置 DeepSeek API Key 启用 AI 识词", Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
        }

        if (showSplash) {
            MajorSplashOverlay(
                durationMs = splashDurationMs,
                customImagePath = splashCustomImagePath,
                customSlogan = splashCustomSlogan,
                showLogoOnCustom = splashShowLogo,
                showSlogan = splashShowSlogan,
                hapticEnabled = splashHapticEnabled,
                onFinished = onSplashFinished,
            )
        }
    }

    // --- Global Bottom Sheets & Dialogs ---

    actionSheetTrack?.let { track ->
        val localPl = (subPage as? SubPage.LocalPlaylist)?.playlist
        TrackActionSheet(
            track = track,
            cleanTitleEnabled = cleanTitleEnabled,
            isFavorite = track.uniqueKey in favoriteKeys,
            isCached = track.uniqueKey in offlineMap,
            downloadProgress = downloadProgressMap[track.uniqueKey],
            sleepTimerRemainingSec = playbackState.sleepTimerRemainingSec,
            onDismiss = { actionSheetTrack = null },
            onPlayNext = {
                app.playerController.addToPlayNext(track)
                Toast.makeText(context, "已加入下一首播放", Toast.LENGTH_SHORT).show()
            },
            onToggleFavorite = { app.libraryRepository.toggleFavorite(track) },
            onAddToPlaylist = { playlistPickerTrack = track },
            onInspectPages = { inspectTrackPages(track) },
            onOpenComments = { commentsTrack = track },
            onOpenSleepTimer = { showSleepTimer = true },
            onDownloadOrDelete = { triggerDownloadOrDelete(track) },
            onDownloadToPhone = { downloadSheetTrack = track },
            onStartRoam = {
                app.playerController.startRoamRadio(seedTrack = track)
                showNowPlaying = true
            },
            onOpenArtist = {
                showNowPlaying = false
                subPage = SubPage.Artist(track.artistMid)
            },
            extraRemoveLabel = when {
                localPl != null -> "从歌单「${localPl.name}」移除"
                subPage == SubPage.Offline -> tr(language, "删除缓存", "Delete Cached Audio")
                else -> null
            },
            onExtraRemove = when {
                localPl != null -> {
                    {
                        app.libraryRepository.removeTrackFromPlaylist(localPl.id, track.uniqueKey)
                        subPageTracks = subPageTracks.filterNot { it.uniqueKey == track.uniqueKey }
                    }
                }
                subPage == SubPage.Offline -> {
                    {
                        app.streamCacheManager.deleteCachedTrack(track.uniqueKey)
                        app.libraryRepository.deleteOfflineRecord(track.uniqueKey)
                        Toast.makeText(
                            context,
                            tr(language, "已删除「${track.effectiveTitle(cleanTitleEnabled)}」的缓存", "Deleted cached audio"),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
                else -> null
            },
        )
    }

    playlistPickerTrack?.let { track ->
        PlaylistPickerSheet(
            playlists = localPlaylists,
            onDismiss = { playlistPickerTrack = null },
            onSelectPlaylist = { pl ->
                app.libraryRepository.addTrackToPlaylist(pl.id, track)
                Toast.makeText(context, "已添加到「${pl.name}」", Toast.LENGTH_SHORT).show()
            },
            onCreatePlaylist = { name ->
                scope.launch {
                    app.libraryRepository.createPlaylist(name, initialTracks = listOf(track))
                    Toast.makeText(context, "已新建歌单「$name」并添加歌曲", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }

    multiPageTrack?.let { track ->
        MultiPagePickerSheet(
            title = track.effectiveTitle(cleanTitleEnabled),
            tracks = multiPageList,
            isLoading = multiPageLoading,
            onDismiss = { multiPageTrack = null },
            onPlayTrack = { selected, allPages ->
                app.playerController.playTrack(selected, allPages)
            },
        )
    }

    if (showSleepTimer) {
        SleepTimerSheet(
            remainingSec = playbackState.sleepTimerRemainingSec,
            onDismiss = { showSleepTimer = false },
            onSelectMinutes = { mins ->
                app.playerController.setSleepTimer(mins)
                val msg = if (mins == 0) "已关闭睡眠定时" else "将在 $mins 分钟后自动暂停"
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            },
        )
    }

    if (showEqualizer) {
        EqualizerSheet(
            enabled = playbackState.eqEnabled,
            activePreset = playbackState.eqPreset,
            bands = playbackState.eqBands,
            onDismiss = { showEqualizer = false },
            onToggleEnabled = { app.playerController.setEqEnabled(it) },
            onSelectPreset = { app.playerController.selectEqPreset(it) },
            onBandChange = { idx, mb -> app.playerController.setEqBandLevel(idx, mb) },
        )
    }

    if (showThemeSwitcher) {
        ThemeSwitcherSheet(
            currentTheme = themeId,
            onDismiss = { showThemeSwitcher = false },
            onSelectTheme = { app.preferences.setTheme(it) },
        )
    }

    if (showQrLogin) {
        QrLoginDialog(
            passportService = app.passportService,
            onDismiss = { showQrLogin = false },
            onLoginSuccess = { openedConfirmation ->
                showQrLogin = false
                app.aiMusicService.invalidateColumnPrefetch(null)
                app.aiMusicService.invalidateVideoPrefetch(null)
                loadUserAndFavorites()
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    Toast.makeText(context, "B 站账号登录成功！正在同步收藏夹", Toast.LENGTH_SHORT).show()
                } else if (openedConfirmation) {
                    scope.launch {
                        delay(650L)
                        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                            showBiliLoginReturnNotification(context)
                        }
                    }
                }
            },
        )
    }

    if (showDeepSeekConfig) {
        DeepSeekConfigDialog(
            initialApiKey = deepSeekApiKey,
            initialBaseUrl = deepSeekBaseUrl,
            initialModel = deepSeekModel,
            initialCustomModelId = deepSeekCustomModel,
            deepSeekClient = app.deepSeekClient,
            onDismiss = { showDeepSeekConfig = false },
            onSave = { key, url, model, customId ->
                app.preferences.setDeepSeekConfig(key, url, model, customId)
                showDeepSeekConfig = false
                val label = customId.ifBlank { model.displayName }
                Toast.makeText(
                    context,
                    if (key.isNotBlank()) "DeepSeek 配置已保存（$label）" else "已清除 DeepSeek API Key",
                    Toast.LENGTH_SHORT,
                ).show()
            },
        )
    }

    commentsTrack?.let { targetTrack ->
        val isCurrent = playbackState.currentTrack?.bvid == targetTrack.bvid
        VideoCommentsSheet(
            track = targetTrack,
            cleanTitleEnabled = cleanTitleEnabled,
            api = app.biliApi,
            isCurrentPlayingTrack = isCurrent,
            onSeekToMs = if (isCurrent) { ms ->
                app.playerController.seekTo(ms)
                Toast.makeText(context, "已空降到 ${com.bilipure.music.core.util.Formatters.formatTimeMs(ms)}", Toast.LENGTH_SHORT).show()
            } else null,
            onDismiss = { commentsTrack = null },
        )
    }

    downloadSheetTrack?.let { targetTrack ->
        DownloadToPhoneSheet(
            track = targetTrack,
            cleanTitleEnabled = cleanTitleEnabled,
            defaultQuality = preferredQuality,
            onDismiss = { downloadSheetTrack = null },
            onStartDownload = { chosenQuality, chosenFormat ->
                localDownloadJob?.cancel()
                val titleStr = targetTrack.effectiveTitle(cleanTitleEnabled)
                localDownloadUi = LocalDownloadUiState(
                    trackTitle = titleStr,
                    formatLabel = chosenFormat.label,
                    stageText = "正在准备下载…",
                    progress = 0.02f,
                    isRunning = true,
                )
                localDownloadJob = scope.launch {
                    val res = app.localAudioDownloader.downloadToPhone(
                        track = targetTrack,
                        preferredQuality = chosenQuality,
                        format = chosenFormat,
                        cleanTitle = cleanTitleEnabled,
                        onProgress = { stage, p ->
                            localDownloadUi = LocalDownloadUiState(
                                trackTitle = titleStr,
                                formatLabel = chosenFormat.label,
                                stageText = stage,
                                progress = p,
                                isRunning = true,
                            )
                        },
                    )
                    res.onSuccess { done ->
                        localDownloadUi = LocalDownloadUiState(
                            trackTitle = titleStr,
                            formatLabel = done.format.label,
                            stageText = "下载完成",
                            progress = 1f,
                            isRunning = false,
                            result = done,
                        )
                    }.onFailure { err ->
                        localDownloadUi = LocalDownloadUiState(
                            trackTitle = titleStr,
                            formatLabel = chosenFormat.label,
                            isRunning = false,
                            errorMessage = err.message ?: "下载到本地失败，请稍后重试",
                        )
                    }
                }
            },
        )
    }

    localDownloadUi?.let { dlState ->
        val palette = LocalBiliPurePalette.current
        AlertDialog(
            onDismissRequest = { if (!dlState.isRunning) localDownloadUi = null },
            containerColor = palette.bgSurface,
            title = {
                Text(
                    text = when {
                        dlState.isRunning -> tr("正在下载到本地手机", "Downloading to Phone")
                        dlState.result != null -> tr("已下载到手机", "Downloaded to Phone")
                        else -> tr("下载失败", "Download Failed")
                    },
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    when {
                        dlState.isRunning -> {
                            Text(
                                text = "${dlState.trackTitle} (${dlState.formatLabel})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { dlState.progress.coerceIn(0f, 1f) },
                                color = palette.accent,
                                trackColor = palette.accentSoft,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "${dlState.stageText} ${(dlState.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                            )
                        }
                        dlState.result != null -> {
                            val r = dlState.result
                            Text(
                                text = "文件已保存至手机本地：\n${r.relativeFolder}/${r.displayName}\n\n实际音质：${r.actualQualityLabel} · 格式：${r.format.label} · 大小：${com.bilipure.music.core.util.Formatters.formatFileSize(r.sizeBytes)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                        }
                        else -> {
                            Text(
                                text = dlState.errorMessage ?: "下载失败",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.danger,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (dlState.isRunning) {
                    TextButton(
                        onClick = {
                            localDownloadJob?.cancel()
                            localDownloadJob = null
                            localDownloadUi = null
                        },
                    ) {
                        Text(tr("取消", "Cancel"), color = palette.danger)
                    }
                } else {
                    Button(
                        onClick = { localDownloadUi = null },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentFill,
                            contentColor = palette.onAccentFill,
                        ),
                    ) {
                        Text(tr("好的", "Done"))
                    }
                }
            },
        )
    }

    biliFolderSyncUi?.let { syncState ->
        val palette = LocalBiliPurePalette.current
        AlertDialog(
            onDismissRequest = {
                if (!syncState.isRunning) {
                    biliFolderSyncUi = null
                }
            },
            containerColor = palette.bgSurface,
            title = {
                Text(
                    text = when {
                        syncState.isRunning -> tr("正在同步到 B 站收藏夹", "Syncing to Bilibili")
                        syncState.report != null -> tr("已同步到 B 站收藏夹", "Synced to Bilibili")
                        else -> tr("同步失败", "Sync Failed")
                    },
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    when {
                        syncState.isRunning -> {
                            Text(
                                text = tr(
                                    "目标收藏夹：「${syncState.folderTitle}」",
                                    "Target folder: ${syncState.folderTitle}",
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(10.dp))
                            if (syncState.totalCount > 0) {
                                val progress = (syncState.currentIndex.toFloat() / syncState.totalCount.toFloat())
                                    .coerceIn(0f, 1f)
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = palette.accent,
                                    trackColor = palette.accentSoft,
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)),
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "${syncState.currentIndex} / ${syncState.totalCount} · ${syncState.currentTrackTitle}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            } else {
                                LinearProgressIndicator(
                                    color = palette.accent,
                                    trackColor = palette.accentSoft,
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)),
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = syncState.currentTrackTitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                )
                            }
                        }

                        syncState.report != null -> {
                            val r = syncState.report
                            Text(
                                text = buildString {
                                    append("已在你的 B 站账号下新建收藏夹「${r.folderTitle}」。\n\n")
                                    if (r.totalTracks == 0) {
                                        append("已创建空收藏夹，可直接在「B站收藏夹」查看。")
                                    } else {
                                        append("成功同步 ${r.syncedCount} / ${r.totalTracks} 首歌曲")
                                        if (r.skippedCount > 0) append("，跳过 ${r.skippedCount} 首")
                                        if (r.failedCount > 0) append("，失败 ${r.failedCount} 首")
                                        append("。\n已为你刷新「B站收藏夹」列表。")
                                    }
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                        }

                        else -> {
                            Text(
                                text = syncState.errorMessage ?: "同步失败，请检查 B 站登录状态与网络后重试。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.danger,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (syncState.isRunning) {
                    TextButton(
                        onClick = {
                            biliFolderSyncJob?.cancel()
                            biliFolderSyncJob = null
                            biliFolderSyncUi = null
                            loadUserAndFavorites()
                            Toast.makeText(context, "已停止同步（已同步部分保留在 B 站收藏夹）", Toast.LENGTH_SHORT).show()
                        },
                    ) {
                        Text(tr("停止同步", "Stop"), color = palette.danger)
                    }
                } else {
                    Button(
                        onClick = { biliFolderSyncUi = null },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentFill,
                            contentColor = palette.onAccentFill,
                        ),
                    ) {
                        Text(tr("好的", "Done"))
                    }
                }
            },
        )
    }
}
