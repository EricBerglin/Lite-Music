package com.bilipure.music

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.util.VelocityTracker
import com.bilipure.music.ui.theme.LocalReducedMotion
import com.bilipure.music.ui.theme.NavMotionResolver
import com.bilipure.music.ui.theme.NavRouteRole
import com.bilipure.music.ui.theme.rememberEffectiveReducedMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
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
import androidx.compose.runtime.mutableIntStateOf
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
import com.bilipure.music.core.music.HomeMusicRecommendationEngine
import com.bilipure.music.core.music.MusicBehaviorType
import com.bilipure.music.core.music.MusicCandidate
import com.bilipure.music.core.music.MusicZone
import com.bilipure.music.core.recommend.RecBehaviorType
import com.bilipure.music.core.recommend.RecContentType
import com.bilipure.music.core.recommend.RecommendationConfig
import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.ArtistProfile
import com.bilipure.music.domain.model.BiliArticleItem
import com.bilipure.music.domain.model.BiliFavFolder
import com.bilipure.music.domain.model.BiliFollowing
import com.bilipure.music.domain.model.BiliUser
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.HomeCuratedPlaylist
import com.bilipure.music.domain.model.HomeMoodTab
import com.bilipure.music.domain.model.LittleTvTab
import com.bilipure.music.domain.model.Playlist
import com.bilipure.music.domain.model.Track
import com.bilipure.music.ui.components.AppUpdateDialogHost
import com.bilipure.music.ui.components.DeepSeekConfigDialog
import com.bilipure.music.ui.components.DownloadToPhoneSheet
import com.bilipure.music.ui.components.EqualizerSheet
import com.bilipure.music.ui.components.FloatingBottomNav
import com.bilipure.music.ui.components.FloatingMiniPlayer
import com.bilipure.music.ui.components.KazumiCompanionSheet
import com.bilipure.music.ui.components.MainTab
import com.bilipure.music.core.feed.FeedItem
import com.bilipure.music.core.feed.FeedPlatform
import com.bilipure.music.core.feed.FeedSearchSort
import com.bilipure.music.core.feed.FeedSourceStatusInfo
import com.bilipure.music.ui.components.BuiltInSplashPreset
import com.bilipure.music.ui.components.ExternalFeedReaderScreen
import com.bilipure.music.ui.components.LocalFeedBookmarksSheet
import com.bilipure.music.ui.components.openExternalUrlInCustomTab
import com.bilipure.music.ui.components.openZhihuUrlPreferringApp
import com.bilipure.music.ui.screens.ZhihuReaderScreen
import com.bilipure.music.ui.components.MajorSplashOverlay
import com.bilipure.music.ui.components.SPLASH_MODE_ROTATE
import com.bilipure.music.ui.components.resolveBuiltInSplashPreset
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
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.ui.screens.LittleTvFeedScreen
import com.bilipure.music.ui.screens.LittleTvPlayerScreen
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.ui.screens.LiveHomeUiCache
import com.bilipure.music.ui.screens.LivePlayerScreen
import com.bilipure.music.ui.screens.LiveSearchScreen
import com.bilipure.music.ui.screens.TwitchHomeUiCache
import com.bilipure.music.ui.screens.TwitchPlayerScreen
import com.bilipure.music.ui.screens.VideoLivePagerScreen
import com.bilipure.music.ui.screens.novel.NovelModuleHost
import com.bilipure.music.core.browser.BrowserLaunchRequest
import com.bilipure.music.ui.screens.browser.BrowserScreen
import com.bilipure.music.ui.screens.LocalPlaylistsListScreen
import com.bilipure.music.ui.screens.MikuPersonalProfileScreen
import com.bilipure.music.ui.screens.MyBiliProfileScreen
import com.bilipure.music.ui.screens.MyBiliProfileTab
import com.bilipure.music.ui.screens.NowPlayingScreen
import com.bilipure.music.ui.screens.PureWhiteHomeScreen
import com.bilipure.music.ui.screens.PureWhiteMineScreen
import com.bilipure.music.ui.screens.SearchScreen
import com.bilipure.music.ui.screens.SettingsScreen
import com.bilipure.music.ui.screens.VideoSearchScreen
import com.bilipure.music.ui.theme.AppLanguage
import com.bilipure.music.ui.theme.BiliPureMotion
import com.bilipure.music.ui.theme.BiliPureTheme
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.comicPaperBackground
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
    data object Followers : SubPage()
    data class LocalPlaylist(val playlist: Playlist) : SubPage()
    data class BiliFavoriteFolder(val folder: BiliFavFolder) : SubPage()
    data class CuratedPlaylist(val curated: HomeCuratedPlaylist) : SubPage()
    data class Artist(val mid: Long) : SubPage()
    data class ArticleSearch(val initialQuery: String = "") : SubPage()
    data class ArticleReader(
        val article: BiliArticleItem,
        val scrollToComments: Boolean = false,
    ) : SubPage()
    data class ExternalFeedReader(
        val item: FeedItem,
    ) : SubPage()
    data class ZhihuWebReader(
        val url: String,
        val title: String,
        val returnTo: SubPage? = null,
    ) : SubPage()
    data class Browser(
        val request: BrowserLaunchRequest = BrowserLaunchRequest(),
        val returnTo: SubPage? = null,
    ) : SubPage()
    data object LittleTv : SubPage()
    data object AlgorithmCard : SubPage()
    data class VerticalVideoFeed(val anchorVideo: BiliVideoItem? = null) : SubPage()
    data object YouTubeWebChannel : SubPage()
    data object TwitchWebChannel : SubPage()
    data object LittleTvSearch : SubPage()
    data object LiveSearch : SubPage()
    data object Novel : SubPage()
    data object MyBiliProfile : SubPage()
    data object MikuProfile : SubPage()
    data class AiCollection(val returnTo: SubPage? = null) : SubPage()
    data object BiliMessageCenter : SubPage()
    data object DeepSeekChat : SubPage()
    data class LittleTvPlayer(val video: BiliVideoItem, val startInLandscape: Boolean = false) : SubPage()
    data class LivePlayer(val room: LiveRoom) : SubPage()
}

private fun mapNavTargetToRole(target: Any): NavRouteRole = when (target) {
    MainTab.HOME -> NavRouteRole.MUSIC_ROOT_HOME
    MainTab.MINE, MainTab.SETTINGS -> NavRouteRole.MUSIC_ROOT_MINE
    SubPage.LittleTv -> NavRouteRole.VIDEO_FLOOR_HOME
    is SubPage.VerticalVideoFeed -> NavRouteRole.VERTICAL_VIDEO_FEED
    is SubPage.LittleTvPlayer, is SubPage.LivePlayer -> NavRouteRole.MEDIA_PLAYER
    SubPage.Search,
    is SubPage.ArticleSearch,
    SubPage.LittleTvSearch,
    SubPage.LiveSearch,
    SubPage.AlgorithmCard,
    SubPage.Settings,
    SubPage.AiMatch,
    SubPage.DeepSeekChat,
    -> NavRouteRole.MODAL_TASK
    else -> NavRouteRole.STANDARD_DETAIL
}

private fun isDarkMediaRoute(target: Any): Boolean = when (target) {
    SubPage.LittleTv,
    SubPage.AlgorithmCard,
    SubPage.DeepSeekChat,
    SubPage.LittleTvSearch,
    SubPage.LiveSearch,
    SubPage.YouTubeWebChannel,
    SubPage.TwitchWebChannel,
    is SubPage.VerticalVideoFeed,
    is SubPage.LittleTvPlayer,
    is SubPage.LivePlayer,
    -> true
    else -> false
}

class MainActivity : ComponentActivity() {

    private val incomingSharedText = MutableStateFlow<String?>(null)
    private val incomingEbookUri = MutableStateFlow<android.net.Uri?>(null)
    private val incomingTwitchOAuthUri = MutableStateFlow<android.net.Uri?>(null)

    private val kazumiPackageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_PACKAGE_ADDED) {
                val pkg = intent.data?.schemeSpecificPart.orEmpty()
                if (pkg.isNotBlank()) {
                    (application as? BiliPureApp)?.kazumiCompanionManager?.onPackageAdded(pkg)
                }
            }
        }
    }
    private var isKazumiReceiverRegistered = false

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
            val videoSunnyMode by app.preferences.videoSunnyMode.collectAsState()
            val language by app.preferences.language.collectAsState()
            val volumeHapticEnabled by app.preferences.volumeHapticEnabled.collectAsState()
            val seekHapticEnabled by app.preferences.seekHapticEnabled.collectAsState()
            val splashCustomImagePath by app.preferences.splashCustomImagePath.collectAsState()
            val splashBuiltInMode by app.preferences.splashBuiltInMode.collectAsState()
            val palettePreview = remember(themeId) { paletteFor(themeId) }
            var showSplash by rememberSaveable { mutableStateOf(true) }
            var activeSplashRotationIdx by rememberSaveable {
                mutableStateOf(app.preferences.consumeNextSplashRotationIndex(BuiltInSplashPreset.entries.size))
            }
            val activeBuiltInSplashPreset = remember(splashBuiltInMode, activeSplashRotationIdx) {
                resolveBuiltInSplashPreset(splashBuiltInMode, activeSplashRotationIdx)
            }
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

            LaunchedEffect(palettePreview.isDark, showSplash, hasCustomSplash, activeBuiltInSplashPreset) {
                val useDarkBars = if (showSplash) {
                    if (hasCustomSplash) true else !activeBuiltInSplashPreset.useLightStatusBar
                } else {
                    palettePreview.isDark
                }
                val style = if (useDarkBars) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            BiliPureTheme(themeId = themeId, language = language) {
                CompositionLocalProvider(
                    com.bilipure.music.ui.theme.LocalVideoSunnyMode provides videoSunnyMode,
                    LocalPlayerHapticConfig provides PlayerHapticConfig(
                        volumeProgressiveEnabled = volumeHapticEnabled,
                        seekUniformEnabled = seekHapticEnabled,
                    ),
                ) {
                    BiliPureRootShell(
                        app = app,
                        incomingSharedText = incomingSharedText,
                        incomingEbookUri = incomingEbookUri,
                        incomingTwitchOAuthUri = incomingTwitchOAuthUri,
                        showSplash = showSplash,
                        activeBuiltInSplashPreset = activeBuiltInSplashPreset,
                        onRequestPreviewSplash = {
                            if (splashBuiltInMode == SPLASH_MODE_ROTATE) {
                                activeSplashRotationIdx = app.preferences.consumeNextSplashRotationIndex(
                                    BuiltInSplashPreset.entries.size,
                                )
                            }
                            showSplash = true
                        },
                        onSplashFinished = { showSplash = false },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (!isKazumiReceiverRegistered) {
            val filter = IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply {
                addDataScheme("package")
            }
            ContextCompat.registerReceiver(
                this,
                kazumiPackageReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED,
            )
            isKazumiReceiverRegistered = true
        }
    }

    override fun onResume() {
        super.onResume()
        getSystemService(NotificationManager::class.java)?.cancel(BILI_LOGIN_RETURN_NOTIFICATION_ID)
        val app = application as? BiliPureApp
        app?.appUpdateManager?.onHostActivityResumed(this)
        app?.kazumiCompanionManager?.onHostActivityResumed(this)
        if (com.eric.changheng.sidebar.QuickNotesSidebarService.isSidebarEnabled(this) &&
            android.provider.Settings.canDrawOverlays(this)
        ) {
            com.eric.changheng.sidebar.QuickNotesSidebarService.start(this)
        }
    }

    override fun onStop() {
        super.onStop()
        if (isKazumiReceiverRegistered) {
            runCatching { unregisterReceiver(kazumiPackageReceiver) }
            isKazumiReceiverRegistered = false
        }
        val app = application as? BiliPureApp ?: return
        app.onAppMovedToBackground()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            runCatching { app.recommendationEngine.flushNowSync() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                intent.data?.let { uri ->
                    if (uri.scheme.equals(com.bilipure.music.core.live.twitch.TwitchAuthManager.DEEP_LINK_SCHEME, ignoreCase = true) &&
                        uri.host.equals(com.bilipure.music.core.live.twitch.TwitchAuthManager.DEEP_LINK_HOST, ignoreCase = true) &&
                        uri.path.orEmpty().startsWith(com.bilipure.music.core.live.twitch.TwitchAuthManager.DEEP_LINK_PATH)
                    ) {
                        incomingTwitchOAuthUri.value = uri
                    } else {
                        incomingEbookUri.value = uri
                    }
                }
            }
            Intent.ACTION_SEND -> {
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM) as? android.net.Uri
                }
                if (streamUri != null) {
                    incomingEbookUri.value = streamUri
                } else if (intent.type == "text/plain") {
                    val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!text.isNullOrBlank()) {
                        incomingSharedText.value = text
                    }
                }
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
        .setContentText("点此返回 MikuMiku")
        .setContentIntent(returnAction)
        .setAutoCancel(true)
        .setTimeoutAfter(120_000L)
        .build()
    notifications.notify(BILI_LOGIN_RETURN_NOTIFICATION_ID, notification)
}

@Composable
private fun BoundSettingsScreen(
    accountTrack: com.bilipure.music.domain.model.Track? = null,
    app: BiliPureApp,
    currentUser: BiliUser?,
    isDeepSeekConfigured: Boolean,
    deepSeekModelLabel: String,
    eqEnabled: Boolean,
    eqPreset: com.bilipure.music.domain.model.EqPreset,
    sleepTimerRemainingSec: Int,
    offlineSizeBytes: Long,
    offlineCount: Int,
    streamCacheBytes: Long,
    streamCacheCount: Int,
    historyCount: Int,
    aiTasteSummary: String?,
    isAiCurating: Boolean,
    reserveCacheBytes: Long,
    reserveCacheSummary: String,
    feedSourceStatuses: List<FeedSourceStatusInfo>,
    openFeedSourceManagerInitially: Boolean,
    currentVersionDisplay: String,
    updateAvailableVersion: String?,
    bottomContentPadding: PaddingValues,
    onOpenThemeSwitcher: () -> Unit,
    onPreviewSplash: () -> Unit,
    onOpenDeepSeekConfig: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenOffline: () -> Unit,
    onRebuildTasteProfile: () -> Unit,
    onOpenQrLogin: () -> Unit,
    onLogout: () -> Unit,
    onRefreshReserveStats: () -> Unit,
    onRefreshFeedSourceStatuses: () -> Unit,
    onReloadUnifiedFeed: () -> Unit,
    onOpenBuiltInBrowser: () -> Unit = {},
    onOpenAiCollection: () -> Unit = {},
    onOpenFeatureIntro: () -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        com.bilipure.music.core.ai.AiCollectionStore.ensureInitialized(context)
    }
    val aiCollectionRecords by com.bilipure.music.core.ai.AiCollectionStore.records.collectAsState()
    val aiAnalysisSavedCount = remember(aiCollectionRecords) {
        aiCollectionRecords.count { it.kind == com.bilipure.music.core.ai.AiCollectionKind.ANALYSIS }
    }
    val aiSummarySavedCount = remember(aiCollectionRecords) {
        aiCollectionRecords.count { it.kind == com.bilipure.music.core.ai.AiCollectionKind.SUMMARY }
    }
    val themeId by app.preferences.themeId.collectAsState()
    val videoSunnyMode by app.preferences.videoSunnyMode.collectAsState()
    val aiAdSkipEnabled by app.preferences.aiAdSkipEnabled.collectAsState()
    val aiAdAutoSkip by app.preferences.aiAdAutoSkip.collectAsState()
    val language by app.preferences.language.collectAsState()
    val playerStyle by app.preferences.playerStyle.collectAsState()
    val preferredQuality by app.preferences.audioQuality.collectAsState()
    val autoPlayNext by app.preferences.autoPlayNext.collectAsState()
    val cleanTitleEnabled by app.preferences.cleanTitleEnabled.collectAsState()
    val volumeHapticEnabled by app.preferences.volumeHapticEnabled.collectAsState()
    val seekHapticEnabled by app.preferences.seekHapticEnabled.collectAsState()
    val ambientBgEnabled by app.preferences.ambientBgEnabled.collectAsState()
    val glassEffectEnabled by app.preferences.glassEffectEnabled.collectAsState()
    val reducedMotionEnabled by app.preferences.reducedMotionEnabled.collectAsState()
    val splashDurationMs by app.preferences.splashDurationMs.collectAsState()
    val splashBuiltInMode by app.preferences.splashBuiltInMode.collectAsState()
    val splashRotationIndex by app.preferences.splashRotationIndex.collectAsState()
    val splashCustomImagePath by app.preferences.splashCustomImagePath.collectAsState()
    val splashCustomSlogan by app.preferences.splashCustomSlogan.collectAsState()
    val splashShowLogo by app.preferences.splashShowLogo.collectAsState()
    val splashShowSlogan by app.preferences.splashShowSlogan.collectAsState()
    val splashHapticEnabled by app.preferences.splashHapticEnabled.collectAsState()
    val showLyricTranslation by app.preferences.showLyricTranslation.collectAsState()
    val autoAiLyrics by app.preferences.autoAiLyrics.collectAsState()
    val streamCacheLimitMb by app.preferences.streamCacheLimitMb.collectAsState()
    val smartPreloadEnabled by app.preferences.smartPreloadEnabled.collectAsState()
    val backgroundPreloadEnabled by app.preferences.backgroundPreloadEnabled.collectAsState()
    val preloadWifiOnly by app.preferences.preloadWifiOnly.collectAsState()
    val preloadPauseOnLowBattery by app.preferences.preloadPauseOnLowBattery.collectAsState()
    val backgroundPreloadIntervalHours by app.preferences.backgroundPreloadIntervalHours.collectAsState()
    val enabledFeedPlatforms by app.preferences.enabledFeedPlatforms.collectAsState()
    val zhihuAccessSecret by app.preferences.zhihuAccessSecret.collectAsState()
    val zhihuHotEnabled by app.preferences.zhihuHotEnabled.collectAsState()
    val zhihuDailyEnabled by app.preferences.zhihuDailyEnabled.collectAsState()
    val zhihuOfficialApiEnabled by app.preferences.zhihuOfficialApiEnabled.collectAsState()
    val zhihuCustomRssHubUrl by app.preferences.zhihuCustomRssHubUrl.collectAsState()
    val zhihuReadingMode by app.preferences.zhihuReadingMode.collectAsState()
    val zhihuAutoOpenWebOnSummary by app.preferences.zhihuAutoOpenWebOnSummary.collectAsState()
    val articleFeedback by app.preferences.articleFeedback.collectAsState()
    val autoUpdateCheckEnabled by app.preferences.autoUpdateCheckEnabled.collectAsState()
    val updateSourcePreference by app.preferences.updateSourcePreference.collectAsState()
    val updatePackageVariant by app.preferences.updatePackageVariant.collectAsState()
    val ignoredUpdateVersionCode by app.preferences.ignoredUpdateVersionCode.collectAsState()

    SettingsScreen(
        accountTrack = accountTrack,
        currentTheme = themeId,
        videoSunnyMode = videoSunnyMode,
        onToggleVideoSunnyMode = { app.preferences.setVideoSunnyMode(it) },
        aiAdSkipEnabled = aiAdSkipEnabled,
        onToggleAiAdSkip = { app.preferences.setAiAdSkipEnabled(it) },
        aiAdAutoSkip = aiAdAutoSkip,
        onToggleAiAdAutoSkip = { app.preferences.setAiAdAutoSkip(it) },
        aiAnalysisSavedCount = aiAnalysisSavedCount,
        aiSummarySavedCount = aiSummarySavedCount,
        onOpenAiCollection = onOpenAiCollection,
        onOpenFeatureIntro = onOpenFeatureIntro,
        currentLanguage = language,
        currentPlayerStyle = playerStyle,
        currentUser = currentUser,
        isDeepSeekConfigured = isDeepSeekConfigured,
        deepSeekModelLabel = deepSeekModelLabel,
        preferredQuality = preferredQuality,
        autoPlayNext = autoPlayNext,
        cleanTitleEnabled = cleanTitleEnabled,
        volumeHapticEnabled = volumeHapticEnabled,
        seekHapticEnabled = seekHapticEnabled,
        ambientBgEnabled = ambientBgEnabled,
        glassEffectEnabled = glassEffectEnabled,
        reducedMotionEnabled = reducedMotionEnabled,
        splashDurationMs = splashDurationMs,
        splashBuiltInMode = splashBuiltInMode,
        splashRotationIndex = splashRotationIndex,
        splashCustomImagePath = splashCustomImagePath,
        splashCustomSlogan = splashCustomSlogan,
        splashShowLogo = splashShowLogo,
        splashShowSlogan = splashShowSlogan,
        splashHapticEnabled = splashHapticEnabled,
        showLyricTranslation = showLyricTranslation,
        autoAiLyrics = autoAiLyrics,
        eqEnabled = eqEnabled,
        eqPreset = eqPreset,
        sleepTimerRemainingSec = sleepTimerRemainingSec,
        offlineSizeBytes = offlineSizeBytes,
        offlineCount = offlineCount,
        streamCacheBytes = streamCacheBytes,
        streamCacheCount = streamCacheCount,
        streamCacheLimitMb = streamCacheLimitMb,
        historyCount = historyCount,
        aiTasteSummary = aiTasteSummary,
        isAiCurating = isAiCurating,
        bottomContentPadding = bottomContentPadding,
        onOpenThemeSwitcher = onOpenThemeSwitcher,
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
        onToggleReducedMotion = { app.preferences.setReducedMotionEnabled(it) },
        onUpdateSplashDuration = { app.preferences.setSplashDurationMs(it) },
        onUpdateSplashBuiltInMode = { app.preferences.setSplashBuiltInMode(it) },
        onUpdateSplashImagePath = { app.preferences.setSplashCustomImagePath(it) },
        onUpdateSplashSlogan = { app.preferences.setSplashCustomSlogan(it) },
        onToggleSplashShowLogo = { app.preferences.setSplashShowLogo(it) },
        onToggleSplashShowSlogan = { app.preferences.setSplashShowSlogan(it) },
        onToggleSplashHaptic = { app.preferences.setSplashHapticEnabled(it) },
        onPreviewSplash = onPreviewSplash,
        onToggleLyricTranslation = { app.playerController.setLyricTranslationEnabled(it) },
        onToggleAutoAiLyrics = { app.preferences.setAutoAiLyrics(it) },
        onOpenDeepSeekConfig = onOpenDeepSeekConfig,
        onOpenEqualizer = onOpenEqualizer,
        onOpenSleepTimer = onOpenSleepTimer,
        onOpenOffline = onOpenOffline,
        onRebuildTasteProfile = onRebuildTasteProfile,
        onOpenQrLogin = onOpenQrLogin,
        onLogout = onLogout,
        onClearOfflineCache = { app.libraryRepository.clearAllOffline() },
        onUpdateStreamCacheLimitMb = { app.preferences.setStreamCacheLimitMb(it) },
        onClearStreamCache = { app.streamCacheManager.clearAllCache() },
        onClearLyricsCache = { app.lyricsRepository.clearCache() },
        onClearHistory = { app.libraryRepository.clearHistory() },
        onClearSearchHistory = {
            app.preferences.clearSearchHistory()
            app.preferences.clearArticleSearchHistory()
            app.preferences.clearVideoSearchHistory()
        },
        smartPreloadEnabled = smartPreloadEnabled,
        backgroundPreloadEnabled = backgroundPreloadEnabled,
        preloadWifiOnly = preloadWifiOnly,
        preloadPauseOnLowBattery = preloadPauseOnLowBattery,
        backgroundPreloadIntervalHours = backgroundPreloadIntervalHours,
        reserveCacheBytes = reserveCacheBytes,
        reserveCacheSummary = reserveCacheSummary,
        onToggleSmartPreload = { enabled ->
            app.preferences.setSmartPreloadEnabled(enabled)
            app.syncBackgroundPreloadWork()
        },
        onToggleBackgroundPreload = { enabled ->
            app.preferences.setBackgroundPreloadEnabled(enabled)
            app.syncBackgroundPreloadWork()
        },
        onTogglePreloadWifiOnly = { enabled ->
            app.preferences.setPreloadWifiOnly(enabled)
            app.syncBackgroundPreloadWork()
        },
        onTogglePreloadLowBattery = { enabled ->
            app.preferences.setPreloadPauseOnLowBattery(enabled)
            app.syncBackgroundPreloadWork()
        },
        onSelectBackgroundPreloadIntervalHours = { hours ->
            app.preferences.setBackgroundPreloadIntervalHours(hours)
            app.syncBackgroundPreloadWork()
        },
        onRefreshReserveStats = onRefreshReserveStats,
        onClearReserveCache = {
            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                app.contentReserveManager.clearRecommendationReserveCache()
                onRefreshReserveStats()
            }
        },
        feedSourceStatuses = feedSourceStatuses,
        zhihuEnabled = FeedPlatform.ZHIHU.id in enabledFeedPlatforms,
        zhihuHotEnabled = zhihuHotEnabled,
        zhihuDailyEnabled = zhihuDailyEnabled,
        zhihuOfficialApiEnabled = zhihuOfficialApiEnabled,
        zhihuAccessSecret = zhihuAccessSecret,
        zhihuCustomRssHubUrl = zhihuCustomRssHubUrl,
        zhihuReadingMode = zhihuReadingMode,
        zhihuAutoOpenWebOnSummary = zhihuAutoOpenWebOnSummary,
        zhihuHealthState = app.zhihuFeedProvider.currentStatusSummary(),
        articleFeedbackProfile = articleFeedback,
        openFeedSourceManagerInitially = openFeedSourceManagerInitially,
        onToggleFeedPlatform = { plat, enabled ->
            app.preferences.setFeedPlatformEnabled(plat.id, enabled)
            onRefreshFeedSourceStatuses()
            onReloadUnifiedFeed()
        },
        onResetFeedPlatformsDefault = {
            app.preferences.resetFeedPlatformDefaults()
            onRefreshFeedSourceStatuses()
            onReloadUnifiedFeed()
        },
        onToggleZhihuHot = { enabled ->
            app.preferences.setZhihuHotEnabled(enabled)
            onRefreshFeedSourceStatuses()
        },
        onToggleZhihuDaily = { enabled ->
            app.preferences.setZhihuDailyEnabled(enabled)
            onRefreshFeedSourceStatuses()
        },
        onToggleZhihuOfficialApi = { enabled ->
            app.preferences.setZhihuOfficialApiEnabled(enabled)
            onRefreshFeedSourceStatuses()
        },
        onSaveZhihuAccessSecret = { secret ->
            app.preferences.setZhihuAccessSecret(secret)
            onRefreshFeedSourceStatuses()
        },
        onSaveZhihuCustomRssHubUrl = { url ->
            app.preferences.setZhihuCustomRssHubUrl(url)
            app.rssHubSourceManager.clearHeaders()
            onRefreshFeedSourceStatuses()
        },
        onSelectZhihuReadingMode = { mode ->
            app.preferences.setZhihuReadingMode(mode)
        },
        onToggleZhihuAutoOpenWebOnSummary = { enabled ->
            app.preferences.setZhihuAutoOpenWebOnSummary(enabled)
        },
        onValidateCustomRssHubUrl = { url ->
            if (app.rssHubSourceManager.validateCustomBaseUrl(url) == null) {
                "仅支持合法的公网 HTTPS 地址（不支持 HTTP、本地或内网地址）"
            } else {
                null
            }
        },
        onTestZhihuConnection = { secret ->
            val res = app.zhihuFeedProvider.testOfficialApiConnection(secret)
            onRefreshFeedSourceStatuses()
            res
        },
        onClearZhihuCacheOnly = {
            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                app.feedAggregator.clearPlatformCache(FeedPlatform.ZHIHU)
                app.zhihuFeedProvider.clearDetailCache()
                app.rssHubSourceManager.clearHeaders()
                onRefreshFeedSourceStatuses()
            }
        },
        onRemoveFeedBlockedItem = { author, kw ->
            app.preferences.removeArticleFeedbackItem(dislikedAuthor = author, mutedKeyword = kw)
        },
        onResetFeedInterestProfile = {
            app.aiMusicService.invalidateColumnPrefetch()
            app.preferences.clearArticleFeedback()
        },
        onClearMultiFeedCacheOnly = {
            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                app.feedAggregator.clearFeedCacheOnly()
                onRefreshFeedSourceStatuses()
            }
        },
        currentVersionDisplay = currentVersionDisplay,
        updateAvailableVersion = updateAvailableVersion,
        isInAppUpdateEnabled = app.appUpdateManager.isInAppUpdateEnabled,
        autoUpdateCheckEnabled = autoUpdateCheckEnabled,
        updateSourcePreference = updateSourcePreference,
        updatePackageVariant = updatePackageVariant,
        ignoredUpdateVersionCode = ignoredUpdateVersionCode,
        onToggleAutoUpdateCheck = { app.preferences.setAutoUpdateCheckEnabled(it) },
        onSelectUpdateSource = { app.preferences.setUpdateSourcePreference(it) },
        onSelectUpdateVariant = { app.preferences.setUpdatePackageVariant(it) },
        onClearIgnoredUpdateVersion = { app.appUpdateManager.clearIgnoredVersion() },
        onOpenGitHubReleasesPage = { app.appUpdateManager.openReleasesPage(context) },
        onCheckForUpdate = { app.appUpdateManager.checkForUpdateManually() },
        onOpenBuiltInBrowser = onOpenBuiltInBrowser,
        onBack = onBack,
    )
}

@Composable
private fun BiliPureRootShell(
    app: BiliPureApp,
    incomingSharedText: MutableStateFlow<String?>,
    incomingEbookUri: MutableStateFlow<android.net.Uri?>,
    incomingTwitchOAuthUri: MutableStateFlow<android.net.Uri?>,
    showSplash: Boolean,
    activeBuiltInSplashPreset: BuiltInSplashPreset,
    onRequestPreviewSplash: () -> Unit,
    onSplashFinished: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()

    val themeId by app.preferences.themeId.collectAsState()
    val videoSunnyMode by app.preferences.videoSunnyMode.collectAsState()
    val aiAdSkipEnabled by app.preferences.aiAdSkipEnabled.collectAsState()
    val aiAdAutoSkip by app.preferences.aiAdAutoSkip.collectAsState()
    val language by app.preferences.language.collectAsState()
    val playerStyle by app.preferences.playerStyle.collectAsState()
    val sakuraEnabled by app.preferences.sakuraEnabled.collectAsState()
    val preferredQuality by app.preferences.audioQuality.collectAsState()
    val autoPlayNext by app.preferences.autoPlayNext.collectAsState()
    val cleanTitleEnabled by app.preferences.cleanTitleEnabled.collectAsState()
    val volumeHapticEnabled by app.preferences.volumeHapticEnabled.collectAsState()
    val seekHapticEnabled by app.preferences.seekHapticEnabled.collectAsState()
    val ambientBgEnabled by app.preferences.ambientBgEnabled.collectAsState()
    val glassEffectEnabled by app.preferences.glassEffectEnabled.collectAsState()
    val reducedMotionPref by app.preferences.reducedMotionEnabled.collectAsState()
    val effectiveReducedMotion = rememberEffectiveReducedMotion(reducedMotionPref)
    val splashDurationMs by app.preferences.splashDurationMs.collectAsState()
    val splashBuiltInMode by app.preferences.splashBuiltInMode.collectAsState()
    val splashRotationIndex by app.preferences.splashRotationIndex.collectAsState()
    val splashCustomImagePath by app.preferences.splashCustomImagePath.collectAsState()
    val splashCustomSlogan by app.preferences.splashCustomSlogan.collectAsState()
    val splashShowLogo by app.preferences.splashShowLogo.collectAsState()
    val splashShowSlogan by app.preferences.splashShowSlogan.collectAsState()
    val splashHapticEnabled by app.preferences.splashHapticEnabled.collectAsState()
    val showLyricTranslation by app.preferences.showLyricTranslation.collectAsState()
    val autoAiLyrics by app.preferences.autoAiLyrics.collectAsState()
    val searchHistory by app.preferences.searchHistory.collectAsState()
    val articleSearchHistory by app.preferences.articleSearchHistory.collectAsState()
    val videoSearchHistory by app.preferences.videoSearchHistory.collectAsState()
    val liveSearchHistory by app.preferences.liveSearchHistory.collectAsState()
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
    val smartPreloadEnabled by app.preferences.smartPreloadEnabled.collectAsState()
    val backgroundPreloadEnabled by app.preferences.backgroundPreloadEnabled.collectAsState()
    val preloadWifiOnly by app.preferences.preloadWifiOnly.collectAsState()
    val preloadPauseOnLowBattery by app.preferences.preloadPauseOnLowBattery.collectAsState()
    val backgroundPreloadIntervalHours by app.preferences.backgroundPreloadIntervalHours.collectAsState()
    val enabledFeedPlatforms by app.preferences.enabledFeedPlatforms.collectAsState()
    val selectedFeedFilterPlatforms by app.preferences.selectedFeedFilterPlatforms.collectAsState()
    val otherChannelSelectedPlatformIds by app.preferences.otherChannelSelectedPlatforms.collectAsState()
    val selectedOtherPlatforms = remember(otherChannelSelectedPlatformIds, enabledFeedPlatforms) {
        otherChannelSelectedPlatformIds
            .mapNotNull { FeedPlatform.fromId(it) }
            .filter { it != FeedPlatform.BILIBILI && it.id in enabledFeedPlatforms }
            .toSet()
    }
    val zhihuAccessSecret by app.preferences.zhihuAccessSecret.collectAsState()
    val zhihuHotEnabled by app.preferences.zhihuHotEnabled.collectAsState()
    val zhihuDailyEnabled by app.preferences.zhihuDailyEnabled.collectAsState()
    val zhihuOfficialApiEnabled by app.preferences.zhihuOfficialApiEnabled.collectAsState()
    val zhihuCustomRssHubUrl by app.preferences.zhihuCustomRssHubUrl.collectAsState()
    val zhihuReadingMode by app.preferences.zhihuReadingMode.collectAsState()
    val zhihuAutoOpenWebOnSummary by app.preferences.zhihuAutoOpenWebOnSummary.collectAsState()
    var openFeedSourceManagerOnSettings by remember { mutableStateOf(false) }
    var feedSourceStatuses by remember { mutableStateOf<List<FeedSourceStatusInfo>>(emptyList()) }
    fun refreshFeedSourceStatuses() {
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            feedSourceStatuses = app.feedAggregator.getAllSourceStatuses(app.preferences.enabledFeedPlatforms.value)
        }
    }
    LaunchedEffect(enabledFeedPlatforms, zhihuAccessSecret, zhihuHotEnabled, zhihuDailyEnabled, zhihuOfficialApiEnabled, zhihuCustomRssHubUrl) {
        refreshFeedSourceStatuses()
    }
    var reserveInventory by remember {
        mutableStateOf(
            com.bilipure.music.core.preload.ReserveInventorySnapshot(
                accountId = 0L,
                countsByPool = emptyMap(),
                totalAvailableItems = 0,
                estimatedStorageBytes = 0L,
            )
        )
    }
    fun refreshReserveInventoryStats() {
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            reserveInventory = app.contentReserveManager.getInventorySnapshot()
        }
    }
    val reserveCacheSummaryText = remember(reserveInventory, language) {
        tr(
            language,
            "储备共 ${reserveInventory.totalAvailableItems} 条 · 帖子 ${reserveInventory.totalArticleCount} · 视频 ${reserveInventory.totalVideoCount} · 榜/日推/心动 ${reserveInventory.totalMusicZoneCount + reserveInventory.daily24Count + reserveInventory.heartbeatCount}",
            "${reserveInventory.totalAvailableItems} reserved · Posts ${reserveInventory.totalArticleCount} · Videos ${reserveInventory.totalVideoCount} · Music ${reserveInventory.totalMusicZoneCount + reserveInventory.daily24Count + reserveInventory.heartbeatCount}",
        )
    }
    val updateUiState by app.appUpdateManager.uiState.collectAsState()
    val latestDiscoveredUpdate by app.appUpdateManager.latestDiscoveredUpdate.collectAsState()
    val autoUpdateCheckEnabled by app.preferences.autoUpdateCheckEnabled.collectAsState()
    val updateSourcePreference by app.preferences.updateSourcePreference.collectAsState()
    val updatePackageVariant by app.preferences.updatePackageVariant.collectAsState()
    val ignoredUpdateVersionCode by app.preferences.ignoredUpdateVersionCode.collectAsState()
    val currentVersionDisplay = remember(app) {
        "v${app.appUpdateManager.currentVersionName}"
    }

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
    val pendingEbookUri by incomingEbookUri.collectAsState()

    var selectedTab by remember { mutableStateOf(MainTab.HOME) }
    var subPage by remember { mutableStateOf<SubPage?>(SubPage.LittleTv) }

    LaunchedEffect(pendingEbookUri) {
        if (pendingEbookUri != null) {
            subPage = SubPage.Novel
        }
    }
    var returnSubPageAfterArtist by remember { mutableStateOf<SubPage?>(null) }
    var returnSubPageAfterArticleReader by remember { mutableStateOf<SubPage?>(null) }
    var returnSubPageAfterVideoPlayer by remember { mutableStateOf<SubPage?>(null) }
    var returnSubPageAfterLivePlayer by remember { mutableStateOf<SubPage?>(null) }
    var returnSubPageAfterMyProfile by remember { mutableStateOf<SubPage?>(null) }
    var showFeatureOnboardingReplay by rememberSaveable { mutableStateOf(false) }
    val hasSeenFeatureOnboarding by app.preferences.hasSeenFeatureOnboarding.collectAsState()
    var returnSubPageAfterMikuProfile by remember { mutableStateOf<SubPage?>(null) }
    var returnSubPageAfterAiMatch by remember { mutableStateOf<SubPage?>(null) }
    var returnSubPageAfterRelations by remember { mutableStateOf<SubPage?>(null) }
    var returnSubPageAfterSettings by remember { mutableStateOf<SubPage?>(null) }
    var returnSubPageAfterHistory by remember { mutableStateOf<SubPage?>(null) }
    var returnSubPageAfterBiliFav by remember { mutableStateOf<SubPage?>(null) }
    var reopenMoreDrawerOnLittleTv by remember { mutableStateOf(false) }
    var myBiliProfileTab by remember { mutableStateOf(MyBiliProfileTab.HISTORY) }
    var littleTvSelectedTab by remember { mutableStateOf(LittleTvTab.HOME) }
    var littleTvPagerPage by remember { mutableStateOf(0) }
    val littleTvTabCache = remember { mutableStateMapOf<LittleTvTab, List<BiliVideoItem>>() }
    val littleTvTabScrollPos = remember { mutableStateMapOf<LittleTvTab, Pair<Int, Int>>() }
    val liveHomeUiCache = remember { LiveHomeUiCache() }
    val twitchHomeUiCache = remember { TwitchHomeUiCache() }
    var selectedLivePlatform by remember { mutableStateOf(LivePlatform.BILIBILI) }

    LaunchedEffect(incomingTwitchOAuthUri) {
        incomingTwitchOAuthUri.collect { oauthUri ->
            if (oauthUri == null) return@collect
            incomingTwitchOAuthUri.value = null
            selectedLivePlatform = LivePlatform.TWITCH
            littleTvPagerPage = 1
            subPage = SubPage.LittleTv
            app.twitchAuthManager.handleOAuthCallbackUri(oauthUri)
                .onSuccess { profile ->
                    Toast.makeText(context, "已登录 Twitch：${profile.displayName}", Toast.LENGTH_SHORT).show()
                }
                .onFailure { err ->
                    Toast.makeText(context, err.message ?: "Twitch 登录未完成", Toast.LENGTH_LONG).show()
                }
        }
    }
    var musicWasPlayingBeforeLive by remember { mutableStateOf(false) }
    var showNowPlaying by remember { mutableStateOf(false) }

    // 2-page HorizontalPager on Home: Page 0 = Bilibili Graphic Column (left), Page 1 = Music Home (default)
    val homePagerState = rememberPagerState(initialPage = 1, pageCount = { 2 })

    // Bilibili Graphic Column (DeepSeek search & curation + infinite scroll & anti-duplicate tracking) state
    var articleTopic by remember { mutableStateOf(ArticleTopicTab.ALL) }
    var articleItems by remember { mutableStateOf<List<BiliArticleItem>>(emptyList()) }
    var unifiedFeedItems by remember { mutableStateOf<List<FeedItem>>(emptyList()) }
    // Independent RAM caches per Bilibili channel & per 「其他」 third-party platform (0ms instant tab switching, zero white screen!)
    val biliTopicMemoryCache = remember { mutableStateMapOf<ArticleTopicTab, List<BiliArticleItem>>() }
    val otherPlatformMemoryCache = remember { mutableStateMapOf<String, List<FeedItem>>() }
    var showLocalFeedBookmarksSheet by remember { mutableStateOf(false) }
    var articleSummaryHint by remember { mutableStateOf("") }
    var articleUsedAi by remember { mutableStateOf(false) }
    var isArticlesLoading by remember { mutableStateOf(false) }
    var isArticlesLoadingMore by remember { mutableStateOf(false) }
    var hasMoreArticles by remember { mutableStateOf(true) }
    var articlePage by remember { mutableStateOf(1) }
    var articleDynamicOffset by remember { mutableStateOf("") }
    // Session-wide seen article IDs (never reset on pull-to-refresh; cleared only on Bilibili account change)
    val articleSessionSeenIds = remember { mutableSetOf<Long>() }
    var articleSearchInput by remember { mutableStateOf("") }
    var activeArticleSearch by remember { mutableStateOf("") }
    var articleSearchPage by remember { mutableStateOf(1) }
    var articleRequestSeq by remember { mutableStateOf(0) }
    var articleFeedAtTop by remember { mutableStateOf(true) }
    var activeUnifiedFeedJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // Dedicated Post Search screen state (persists seamlessly when reading a post and returning)
    var dedicatedArticleSearchQuery by remember { mutableStateOf("") }
    var dedicatedArticleActiveQuery by remember { mutableStateOf("") }
    var dedicatedArticleSearchResults by remember { mutableStateOf<List<BiliArticleItem>>(emptyList()) }
    var dedicatedFeedSearchResults by remember { mutableStateOf<List<FeedItem>>(emptyList()) }
    var dedicatedFeedSearchSort by remember { mutableStateOf(FeedSearchSort.RELEVANCE) }
    var dedicatedFeedSearchPlatform by remember { mutableStateOf<FeedPlatform?>(null) }
    var dedicatedArticleSearchHint by remember { mutableStateOf("") }
    var dedicatedArticleSearchUsedAi by remember { mutableStateOf(false) }
    var dedicatedArticleSearchLoading by remember { mutableStateOf(false) }
    var dedicatedArticleSearchLoadingMore by remember { mutableStateOf(false) }
    var dedicatedArticleSearchHasMore by remember { mutableStateOf(true) }
    var dedicatedArticleSearchPage by remember { mutableStateOf(1) }
    var dedicatedArticleSearchError by remember { mutableStateOf<String?>(null) }
    var dedicatedArticleSearchSeq by remember { mutableStateOf(0) }
    // Dedicated Little TV Video Search screen state (persists cleanly when watching a video and returning)
    var dedicatedVideoSearchQuery by remember { mutableStateOf("") }
    var dedicatedVideoActiveQuery by remember { mutableStateOf("") }
    var dedicatedVideoSearchResults by remember { mutableStateOf<List<BiliVideoItem>>(emptyList()) }
    var dedicatedVideoSearchLoading by remember { mutableStateOf(false) }
    var dedicatedVideoSearchLoadingMore by remember { mutableStateOf(false) }
    var dedicatedVideoSearchHasMore by remember { mutableStateOf(true) }
    var dedicatedVideoSearchPage by remember { mutableStateOf(1) }
    var dedicatedVideoSearchError by remember { mutableStateOf<String?>(null) }
    var dedicatedVideoSearchSeq by remember { mutableStateOf(0) }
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

    // Pure White Card Home dedicated 4x10 single-track streams + independent Daily 24 / AI Mix taste engine
    var isPureWhitePullRefreshing by remember { mutableStateOf(false) }
    var aiMixTasteTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var daily24Tracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var topFavTracks by remember { mutableStateOf<List<Track>>(emptyList()) }

    fun toggleFavoriteWithLearning(track: Track) {
        val willAdd = track.uniqueKey !in favoriteKeys
        app.libraryRepository.toggleFavorite(track)
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                app.musicBehaviorTracker.recordBehavior(
                    track = track,
                    behavior = if (willAdd) MusicBehaviorType.ADD_RED_HEART else MusicBehaviorType.REMOVE_RED_HEART,
                )
                val updatedFavs = if (willAdd) {
                    listOf(track) + favorites.filterNot { it.uniqueKey == track.uniqueKey }
                } else {
                    favorites.filterNot { it.uniqueKey == track.uniqueKey }
                }
                app.musicTasteProfileManager.rebuildFromRedHeartPlaylist(updatedFavs, force = true)
                if (willAdd) {
                    app.contentReserveManager.onFavoriteAdded(track)
                } else {
                    app.contentReserveManager.onTasteChanged()
                }
            }
        }
    }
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

    LaunchedEffect(Unit) {
        val (cachedToday, cachedJp, cachedEn, cachedInst, cachedCn) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val d24 = app.dailyRecommendationEngine.loadCachedForToday()
                ?.takeIf { it.isNotEmpty() }
                ?: app.dailyRecommendationEngine.loadFallbackCache()
            listOf(
                d24,
                app.musicZonePoolManager.loadCachedDisplayTracks(MusicZone.JAPANESE),
                app.musicZonePoolManager.loadCachedDisplayTracks(MusicZone.ENGLISH),
                app.musicZonePoolManager.loadCachedDisplayTracks(MusicZone.INSTRUMENTAL),
                app.musicZonePoolManager.loadCachedDisplayTracks(MusicZone.CHINESE),
            )
        }
        if (cachedToday.isNotEmpty() && daily24Tracks.isEmpty()) daily24Tracks = cachedToday
        if (cachedJp.isNotEmpty() && jpTracks.isEmpty()) jpTracks = cachedJp
        if (cachedEn.isNotEmpty() && englishChartTracks.isEmpty()) englishChartTracks = cachedEn
        if (cachedInst.isNotEmpty() && instrumentalChartTracks.isEmpty()) instrumentalChartTracks = cachedInst
        if (cachedCn.isNotEmpty() && chineseChartTracks.isEmpty()) chineseChartTracks = cachedCn
    }

    // Bilibili account & cloud favorites / followings
    var currentUser by remember { mutableStateOf<BiliUser?>(null) }
    var biliFavFolders by remember { mutableStateOf<List<BiliFavFolder>>(emptyList()) }
    var loadingFavFolders by remember { mutableStateOf(false) }
    var followings by remember { mutableStateOf<List<BiliFollowing>>(emptyList()) }
    var followingsPage by remember { mutableStateOf(1) }
    var followingsHasMore by remember { mutableStateOf(false) }
    var loadingFollowings by remember { mutableStateOf(false) }
    var followers by remember { mutableStateOf<List<BiliFollowing>>(emptyList()) }
    var followersPage by remember { mutableStateOf(1) }
    var followersHasMore by remember { mutableStateOf(false) }
    var loadingFollowers by remember { mutableStateOf(false) }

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

    fun loadFollowers(reset: Boolean) {
        val user = currentUser ?: return
        scope.launch {
            loadingFollowers = true
            val nextPage = if (reset) 1 else followersPage + 1
            runCatching { app.biliApi.getUserFollowers(user.mid, page = nextPage) }
                .onSuccess { (items, hasMore) ->
                    followers = if (reset) items else (followers + items).distinctBy { it.mid }
                    followersPage = nextPage
                    followersHasMore = hasMore
                }
            loadingFollowers = false
        }
    }

    fun filterSingleTracks(raw: List<Track>): List<Track> {
        return raw
            .distinctBy { it.uniqueKey }
            .filter { t ->
                app.homeMusicEngine.classifier.isCleanSingle(MusicCandidate(track = t))
            }
    }

    fun loadPureWhiteExtraStreams(forceRefresh: Boolean = false) {
        scope.launch {
            if (!forceRefresh && daily24Tracks.size >= 24 && jpTracks.size >= 20 && englishChartTracks.size >= 20 && instrumentalChartTracks.size >= 15 && chineseChartTracks.size >= 20) {
                return@launch
            }
            isRefreshingJp = true
            isRefreshingEn = true
            isRefreshingInst = true
            isRefreshingCn = true
            try {
                val tasteSnap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    app.musicTasteProfileManager.rebuildFromRedHeartPlaylist(favorites)
                }
                val behaviorSnap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    app.musicBehaviorTracker.buildSummary()
                }

                // 1. Fetch shared official charts & artist pool first (never throws out the whole scope)
                val (officialToplist, zoneRanking, artistCandidates) = coroutineScope {
                    val officialToplistJob = async {
                        runCatching { app.biliApi.getOfficialMusicToplistCandidates() }.getOrDefault(emptyList())
                    }
                    val zoneRankingJob = async {
                        runCatching { app.biliApi.getMusicZoneRankingCandidates() }.getOrDefault(emptyList())
                    }
                    val artistPoolJob = async {
                        val topArtists = tasteSnap.topArtists(2)
                        topArtists.flatMap { artist ->
                            runCatching {
                                app.biliApi.searchMusicCandidates(artist, page = 1)
                            }.getOrDefault(emptyList())
                        }
                    }
                    Triple(officialToplistJob.await(), zoneRankingJob.await(), artistPoolJob.await())
                }

                // Seed official toplist & zone ranking into all 4 zone reservoirs (zero extra requests!)
                app.musicZonePoolManager.ingestSharedCandidates(
                    officialToplist + zoneRanking + artistCandidates + (ranking + recommendations).map { MusicCandidate(track = it) }
                )

                // 2. Load each of the 4 zones INDEPENDENTLY (staggered 180ms to avoid Bilibili burst 412)
                //    and update UI progressively as soon as EACH zone finishes!
                val collectedZoneCandidates = java.util.Collections.synchronizedList(mutableListOf<MusicCandidate>())
                coroutineScope {
                    fun launchZone(zone: MusicZone, staggerMs: Long, onDone: (List<Track>) -> Unit, onFinishFlag: () -> Unit) = launch zoneLoad@{
                        try {
                            if (staggerMs > 0L) delay(staggerMs)
                            val hasCachedPage = when (zone) {
                                MusicZone.JAPANESE -> jpTracks.isNotEmpty()
                                MusicZone.ENGLISH -> englishChartTracks.isNotEmpty()
                                MusicZone.CHINESE -> chineseChartTracks.isNotEmpty()
                                MusicZone.INSTRUMENTAL -> instrumentalChartTracks.isNotEmpty()
                            }
                            if (!forceRefresh && hasCachedPage) {
                                val saved = app.musicZonePoolManager.getPersistedState(zone)
                                val age = System.currentTimeMillis() - (saved.history.firstOrNull()?.shownAtMs ?: 0L)
                                if (saved.lastDisplayedTracks.size >= 10 && age in 0L..3_600_000L) return@zoneLoad
                            }
                            val res = runCatching {
                                app.musicZonePoolManager.loadOrRefreshZone(
                                    zone = zone,
                                    isRefresh = forceRefresh,
                                    tasteSnapshot = tasteSnap,
                                    behaviorSummary = behaviorSnap,
                                )
                            }.getOrNull()
                            if (res != null) {
                                collectedZoneCandidates.addAll(res.rawFetchedCandidates)
                                if (res.tracks.isNotEmpty()) {
                                    collectedZoneCandidates.addAll(res.tracks.map { MusicCandidate(track = it) })
                                    onDone(res.tracks)
                                    launch(kotlinx.coroutines.Dispatchers.IO) {
                                        val pooled = app.musicZonePoolManager.snapshotQualifiedTracks(
                                            zone,
                                            limit = com.bilipure.music.core.preload.ContentReserveConfig.MUSIC_ZONE_TARGET,
                                        )
                                        app.contentReserveManager.ingestMusicZoneTracks(
                                            zone = zone,
                                            tracks = (pooled + res.tracks).distinctBy { it.bvid },
                                            source = "home_sync",
                                        )
                                    }
                                }
                            }
                        } finally {
                            onFinishFlag()
                        }
                    }

                    launchZone(MusicZone.JAPANESE, 0L, { jpTracks = it }, { isRefreshingJp = false })
                    launchZone(MusicZone.ENGLISH, 320L, { englishChartTracks = it }, { isRefreshingEn = false })
                    launchZone(MusicZone.INSTRUMENTAL, 640L, { instrumentalChartTracks = it }, { isRefreshingInst = false })
                    launchZone(MusicZone.CHINESE, 960L, { chineseChartTracks = it }, { isRefreshingCn = false })
                }

                // 3. Build Daily 24, Top Fav, AI Mix cleanly with all collected candidates
                runCatching {
                    val tasteProfile = app.homeMusicEngine.buildUserTasteProfile(
                        favorites = favorites,
                        history = history,
                    )
                    val hotSupplemental = zoneRanking + recommendations.map { MusicCandidate(track = it) }
                    val allZoneCandidates = collectedZoneCandidates.toList()
                    val reserveDailyPool = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        app.contentReserveManager.loadDaily24ReserveCandidates()
                    }
                    val builtDaily24 = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        app.dailyRecommendationEngine.generateDaily24(
                            redHeartTracks = favorites,
                            historyTracks = history,
                            officialToplist = officialToplist,
                            hotZonePool = hotSupplemental + reserveDailyPool,
                            tasteDiscoveryPool = allZoneCandidates + reserveDailyPool,
                            artistPool = artistCandidates,
                            explorePool = allZoneCandidates,
                            forceRefresh = forceRefresh,
                        )
                    }
                    if (builtDaily24.isNotEmpty()) daily24Tracks = builtDaily24
                    launch(kotlinx.coroutines.Dispatchers.IO) {
                        val candidateTracks = (officialToplist + zoneRanking + artistCandidates + allZoneCandidates)
                            .map { it.track }
                            .distinctBy { it.bvid }
                            .take(com.bilipure.music.core.preload.ContentReserveConfig.DAILY24_TARGET)
                        if (candidateTracks.isNotEmpty()) {
                            app.contentReserveManager.ingestDaily24Candidates(candidateTracks, source = "home_sync")
                        }
                    }
                    val dailyBvids = builtDaily24.map { it.bvid }.toSet()

                    val richPool = (zoneRanking + officialToplist + allZoneCandidates)
                    val builtTopFav = app.homeMusicEngine.buildTopFav(
                        candidatePool = richPool,
                        tasteProfile = tasteProfile,
                        excludeBvids = dailyBvids,
                        limit = 30,
                    )
                    if (builtTopFav.isNotEmpty()) topFavTracks = builtTopFav
                    val topFavBvids = builtTopFav.map { it.bvid }.toSet()

                    val aiPriority = aiCuratedPlaylists.firstOrNull { it.isAiGenerated }?.tracks.orEmpty()
                    val builtAiMix = app.homeMusicEngine.buildAiMix(
                        candidatePool = richPool,
                        tasteProfile = tasteProfile,
                        excludeBvids = dailyBvids + topFavBvids,
                        aiCuratedPriorityTracks = aiPriority,
                        limit = 24,
                    )
                    if (builtAiMix.isNotEmpty()) aiMixTasteTracks = builtAiMix
                }
            } finally {
                isRefreshingJp = false
                isRefreshingEn = false
                isRefreshingInst = false
                isRefreshingCn = false
            }
        }
    }

    fun refreshSingleZone(zone: MusicZone) {
        val alreadyBusy = when (zone) {
            MusicZone.JAPANESE -> isRefreshingJp
            MusicZone.ENGLISH -> isRefreshingEn
            MusicZone.INSTRUMENTAL -> isRefreshingInst
            MusicZone.CHINESE -> isRefreshingCn
        }
        if (alreadyBusy) return
        scope.launch {
            when (zone) {
                MusicZone.JAPANESE -> isRefreshingJp = true
                MusicZone.ENGLISH -> isRefreshingEn = true
                MusicZone.INSTRUMENTAL -> isRefreshingInst = true
                MusicZone.CHINESE -> isRefreshingCn = true
            }
            val result = runCatching {
                val tasteSnap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    app.musicTasteProfileManager.rebuildFromRedHeartPlaylist(favorites)
                }
                val behaviorSnap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    app.musicBehaviorTracker.buildSummary()
                }
                app.musicZonePoolManager.loadOrRefreshZone(
                    zone = zone,
                    isRefresh = true,
                    tasteSnapshot = tasteSnap,
                    behaviorSummary = behaviorSnap,
                )
            }.getOrNull()

            if (result != null && result.tracks.isNotEmpty()) {
                when (zone) {
                    MusicZone.JAPANESE -> jpTracks = result.tracks
                    MusicZone.ENGLISH -> englishChartTracks = result.tracks
                    MusicZone.INSTRUMENTAL -> instrumentalChartTracks = result.tracks
                    MusicZone.CHINESE -> chineseChartTracks = result.tracks
                }
                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    app.contentReserveManager.recordPoolVisit(com.bilipure.music.core.preload.ContentReserveConfig.musicZonePoolKey(zone))
                    val pooled = app.musicZonePoolManager.snapshotQualifiedTracks(
                        zone,
                        limit = com.bilipure.music.core.preload.ContentReserveConfig.MUSIC_ZONE_TARGET,
                    )
                    app.contentReserveManager.ingestMusicZoneTracks(
                        zone = zone,
                        tracks = (pooled + result.tracks).distinctBy { it.bvid },
                        source = "zone_refresh",
                    )
                }
            } else if (result?.networkFailed == true) {
                Toast.makeText(
                    context,
                    tr(language, "网络暂时不可用，已保留当前推荐", "Network unavailable · Kept current list"),
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                Toast.makeText(
                    context,
                    tr(language, "暂未获取到更多新歌，请稍后再试", "No more new songs right now · Try again shortly"),
                    Toast.LENGTH_SHORT,
                ).show()
            }

            when (zone) {
                MusicZone.JAPANESE -> isRefreshingJp = false
                MusicZone.ENGLISH -> isRefreshingEn = false
                MusicZone.INSTRUMENTAL -> isRefreshingInst = false
                MusicZone.CHINESE -> isRefreshingCn = false
            }
        }
    }

    fun refreshJpBatch() = refreshSingleZone(MusicZone.JAPANESE)

    fun refreshEnglishBatch() = refreshSingleZone(MusicZone.ENGLISH)

    fun refreshInstrumentalBatch() = refreshSingleZone(MusicZone.INSTRUMENTAL)

    fun refreshChineseBatch() = refreshSingleZone(MusicZone.CHINESE)

    fun performBiliLogout() {
        scope.launch {
            app.passportService.logout()
            currentUser = null
            biliFavFolders = emptyList()
            followings = emptyList()
            followers = emptyList()
            // Switch column & music recommendations cleanly into guest random mode
            app.aiMusicService.invalidateColumnPrefetch(null)
            app.aiMusicService.invalidateVideoPrefetch(null)
            app.musicZonePoolManager.clearInMemoryReservoirs()
            app.preloadScheduler.cancelAllBackground("account_logout")
            refreshReserveInventoryStats()
            Toast.makeText(context, tr(language, "已退出 B 站账号登录，已切换为游客随机推送模式", "Signed out of Bilibili · Guest random mode enabled"), Toast.LENGTH_SHORT).show()
        }
    }

    val articleCache = remember { com.bilipure.music.core.recommend.ArticlePreviewCache(app.cacheDir) }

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
            seenIds = emptySet(),
            dynamicOffset = nextDynOffset,
            targetPoolSize = 30,
        )
    }

    fun resolveActiveFeedPlatforms(topic: ArticleTopicTab): Set<FeedPlatform> = setOf(FeedPlatform.BILIBILI)

    fun isMultiPlatformFeedActive(topic: ArticleTopicTab): Boolean = false

    LaunchedEffect(articleItems, articleTopic) {
        if (articleTopic != ArticleTopicTab.OTHER && articleItems.isNotEmpty()) {
            biliTopicMemoryCache[articleTopic] = articleItems
        }
    }

    var followingOwner by remember { mutableStateOf(0L) }
    var followingSupplementPage by remember { mutableStateOf(0) }
    val socialPostController = remember { com.bilipure.music.core.posts.SocialPostFeedController(app) }
    fun loadFollowing(request: Int, append: Boolean) {
        val owner = app.cookieJar.dedeUserId()
        val loggedIn = owner > 0 && app.cookieJar.isLoggedIn()
        if (followingOwner != owner) {
            articleItems = emptyList()
            articleDynamicOffset = ""
            followingSupplementPage = 0
        }
        if (!append) {
            followingSupplementPage = 0
        }
        followingOwner = owner
        articleUsedAi = false
        isArticlesLoading = !append
        isArticlesLoadingMore = append
        val existingList = if (append) articleItems else emptyList()
        val existingIds = existingList.map { it.id }.toHashSet()
        val feedback = app.preferences.articleFeedback.value
        val seedMids = (
            followings.map { it.mid } +
                favorites.map { it.artistMid } +
                history.map { it.artistMid }
            ).filter { it > 0L }.distinct().take(16)

        fun passesFollowingFilter(post: BiliArticleItem): Boolean {
            if (post.id in feedback.hiddenArticleIds) return false
            if (post.authorName in feedback.dislikedAuthors) return false
            if (feedback.mutedKeywords.any { it.isNotBlank() && (post.title + post.fullBodyText).contains(it, true) }) return false
            return true
        }

        scope.launch {
            var cursor = if (append) articleDynamicOffset else ""
            val latestBatch = linkedMapOf<Long, BiliArticleItem>()
            var supplementalBatch = emptyList<BiliArticleItem>()
            var failed = false
            try {
                if (loggedIn && (!append || cursor.isNotBlank())) {
                    for (wave in 0..2) {
                        if (request != articleRequestSeq || owner != app.cookieJar.dedeUserId()) return@launch
                        val (items, next) = app.biliApi.followingPage(cursor)
                        for (post in items) {
                            if (!passesFollowingFilter(post)) continue
                            latestBatch[post.id] = post
                        }
                        cursor = next
                        if (cursor.isBlank() || latestBatch.keys.count { it !in existingIds } >= 6) break
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            }

            val needSupplement = !loggedIn ||
                (!append && latestBatch.size < 6) ||
                (append && cursor.isBlank() && latestBatch.keys.none { it !in existingIds }) ||
                (loggedIn && failed && existingList.isEmpty())

            if (needSupplement) {
                if (request != articleRequestSeq) return@launch
                val nextSupPage = followingSupplementPage + 1
                val supRaw = runCatching {
                    app.biliApi.getSupplementalSpaceDynamics(
                        seedMids = seedMids,
                        page = nextSupPage,
                        excludeIds = existingIds + latestBatch.keys,
                    )
                }.getOrDefault(emptyList())
                supplementalBatch = supRaw.filter { passesFollowingFilter(it) }
                if (supplementalBatch.isNotEmpty()) {
                    followingSupplementPage = nextSupPage
                }
            }

            if (request == articleRequestSeq) {
                isArticlesLoading = false
                isArticlesLoadingMore = false
                if (loggedIn && (owner != app.cookieJar.dedeUserId() || !app.cookieJar.isLoggedIn())) {
                    articleItems = emptyList()
                    articleSummaryHint = "账号已变化，请刷新关注动态"
                    hasMoreArticles = false
                } else {
                    val existingPrimary = existingList.filterNot { it.isSupplementalDynamic }
                    val existingSup = existingList.filter { it.isSupplementalDynamic }
                    val mergedPrimary = (latestBatch.values + existingPrimary)
                        .distinctBy { it.id }
                        .sortedByDescending { it.publishTimeSec }
                    val primaryIds = mergedPrimary.map { it.id }.toHashSet()
                    val mergedSup = (existingSup + supplementalBatch)
                        .filterNot { it.id in primaryIds }
                        .distinctBy { it.id }
                    val combined = mergedPrimary + mergedSup
                    if (combined.isNotEmpty() || !failed) {
                        articleItems = combined
                        articleDynamicOffset = cursor
                        hasMoreArticles = cursor.isNotBlank() || supplementalBatch.isNotEmpty() || (!append && combined.isNotEmpty())
                    } else {
                        hasMoreArticles = false
                    }
                    articleSummaryHint = when {
                        !loggedIn && combined.isNotEmpty() -> "登录 B 站后优先展示关注 UP 主最新图文与视频，当前为你推荐往期动态"
                        !loggedIn -> "登录 B 站后查看关注 UP 主的图文与视频"
                        failed && combined.isEmpty() -> "关注动态加载失败，请下拉重试"
                        mergedPrimary.isEmpty() && mergedSup.isNotEmpty() -> "关注的 UP 主暂无最新动态，已为你推荐往期动态作为补充"
                        mergedPrimary.isNotEmpty() && mergedSup.isNotEmpty() -> "已展示关注 UP 主最新图文与视频，下方补充往期动态"
                        combined.isEmpty() -> "关注的 UP 主暂时没有可展示的动态"
                        else -> ""
                    }
                }
            }
        }
    }

    fun loadArticleColumn(
        topic: ArticleTopicTab = articleTopic,
        page: Int? = null,
        clearCurrent: Boolean = false,
        advanceCursor: Boolean = false,
    ) {
        val reqId = ++articleRequestSeq
        val previousHasMore = hasMoreArticles
        val previousOffset = articleDynamicOffset
        val prevCursor = articleTopicRefreshCursors[topic] ?: 0
        val resolvedPage = when {
            page != null -> page.coerceAtLeast(1)
            advanceCursor -> if (prevCursor >= RecommendationConfig.MAX_COLUMN_RECALL_PAGE) 1 else prevCursor + 1
            else -> prevCursor.coerceAtLeast(1)
        }
        val sameFeed = topic == articleTopic && activeArticleSearch.isBlank()
        val account = app.cookieJar.dedeUserId()
        fun cachePage(items: List<BiliArticleItem>) {
            items.forEach { if (it.id > 0L) articleSessionSeenIds.add(it.id) }
            scope.launch(kotlinx.coroutines.Dispatchers.IO) { articleCache.save(topic, account, items) }
        }
        val activeIdsBeforeRefresh = if (sameFeed) articleItems.map { it.id }.toSet() else emptySet()
        articleTopic = topic
        activeArticleSearch = ""
        hasMoreArticles = true
        isArticlesLoadingMore = false

        if (topic == ArticleTopicTab.DYNAMICS) {
            if (!sameFeed) articleItems = emptyList()
            loadFollowing(reqId, false)
            return
        }

        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            app.contentReserveManager.recordPoolVisit(com.bilipure.music.core.preload.ContentReserveConfig.articlePoolKey(topic))
        }

        // Layer 1 (RAM fast path): Instant 0ms pop from rolling in-memory reservoir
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
            cachePage(result.articles)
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
            val upcomingPage = if (prefetchedPage >= RecommendationConfig.MAX_COLUMN_RECALL_PAGE) 1 else prefetchedPage + 1
            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                app.contentReserveManager.ingestArticles(
                    topic = topic,
                    items = result.articles,
                    source = "ram_hit",
                    nextPageCursor = upcomingPage,
                    nextOffsetCursor = articleDynamicOffset,
                    markConsumed = true,
                )
                app.contentReserveManager.maybeScheduleArticleRefill(
                    topic = topic,
                    priority = com.bilipure.music.core.preload.PreloadPriority.P2_ACTIVE_PARTITION,
                )
            }
            return
        }

        articleTopicRefreshCursors[topic] = resolvedPage
        articlePage = resolvedPage
        if (!advanceCursor || clearCurrent) {
            articleDynamicOffset = ""
        }
        if (!sameFeed) {
            // Instant RAM cache hit on Bilibili channel switch -> zero white screen!
            val ramTopicHit = biliTopicMemoryCache[topic].orEmpty()
            if (ramTopicHit.isNotEmpty() && !advanceCursor && !clearCurrent) {
                articleItems = ramTopicHit
                isArticlesLoading = false
                hasMoreArticles = true
                return
            }
            articleItems = ramTopicHit
        }
        isArticlesLoading = true
        scope.launch {
            // Layer 1 & 2: Instant persistent SQLite reserve pop (<100ms target, works offline & post-process-death!)
            val reserveHit = if (topic != ArticleTopicTab.DYNAMICS && topic != ArticleTopicTab.ACG) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    app.recommendationEngine.ensureInitialized()
                    app.contentReserveManager.popArticleBatch(
                        topic = topic,
                        count = com.bilipure.music.core.ai.BiliAiMusicService.COLUMN_PAGE_SIZE,
                        feedbackProfile = app.preferences.articleFeedback.value,
                        activeFeedIds = activeIdsBeforeRefresh,
                        allowSecondaryLayer = !advanceCursor,
                    )
                }
            } else null
            if (reqId != articleRequestSeq) return@launch
            if (reserveHit != null && reserveHit.items.size >= 6) {
                articleTopicRefreshCursors[topic] = reserveHit.nextPageCursor
                articlePage = reserveHit.nextPageCursor
                articleItems = reserveHit.items
                cachePage(reserveHit.items)
                if (reserveHit.nextOffsetCursor.isNotBlank()) {
                    articleDynamicOffset = reserveHit.nextOffsetCursor
                }
                articleSummaryHint = if (reserveHit.layer == 1) {
                    "已为你秒出 ${reserveHit.items.size} 篇全新储备图文"
                } else {
                    "已为你展示 ${reserveHit.items.size} 篇本地储备图文"
                }
                articleUsedAi = false
                hasMoreArticles = true
                isArticlesLoading = false
                scope.launch {
                    val enriched = runCatching { app.biliApi.enrichArticleAuthors(reserveHit.items) }
                        .getOrDefault(reserveHit.items)
                    if (reqId == articleRequestSeq) {
                        val byId = enriched.associateBy { it.id }
                        articleItems = articleItems.map { byId[it.id] ?: it }
                    }
                }
                if (reserveHit.needsRefill) {
                    scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        app.contentReserveManager.maybeScheduleArticleRefill(
                            topic = topic,
                            priority = com.bilipure.music.core.preload.PreloadPriority.P2_ACTIVE_PARTITION,
                        )
                    }
                }
                val upcomingReservePage = if (reserveHit.nextPageCursor >= RecommendationConfig.MAX_COLUMN_RECALL_PAGE) 1 else reserveHit.nextPageCursor + 1
                scheduleArticlePrefetch(topic, upcomingReservePage, articleDynamicOffset)
                return@launch
            }

            if (articleItems.isEmpty() && topic != ArticleTopicTab.DYNAMICS && topic != ArticleTopicTab.ACG) {
                val cached = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    app.recommendationEngine.ensureInitialized()
                    articleCache.load(topic, account, app.preferences.articleFeedback.value).filter {
                        com.bilipure.music.core.ai.ArticleRelevance.accepts(topic, it)
                    }.filterNot {
                        app.recommendationEngine.isPermanentlyDisliked(RecContentType.ARTICLE, it.canonicalRecId, it.secondaryRecId)
                    }
                }
                if (reqId != articleRequestSeq) return@launch
                if (cached.isNotEmpty()) articleItems = cached
            }
            // If splash/background refiller is mid-flight finishing Batch #1, reuse it instead of duplicating calls!
            val awaited = if (topic != ArticleTopicTab.ACG) {
                app.aiMusicService.popOrAwaitReservoirBatch(
                    topic = topic,
                    count = com.bilipure.music.core.ai.BiliAiMusicService.COLUMN_PAGE_SIZE,
                    feedbackProfile = app.preferences.articleFeedback.value,
                    activeFeedIds = activeIdsBeforeRefresh,
                )
            } else null
            if (reqId != articleRequestSeq) return@launch
            if (awaited != null) {
                val (awaitedPage, res) = awaited
                articleTopicRefreshCursors[topic] = awaitedPage
                articlePage = awaitedPage
                articleItems = res.articles
                cachePage(res.articles)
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
                val upcomingPage = if (awaitedPage >= RecommendationConfig.MAX_COLUMN_RECALL_PAGE) 1 else awaitedPage + 1
                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    app.contentReserveManager.ingestArticles(topic, res.articles, source = "awaited", nextPageCursor = upcomingPage, nextOffsetCursor = articleDynamicOffset, markConsumed = true)
                    app.contentReserveManager.maybeScheduleArticleRefill(topic, priority = com.bilipure.music.core.preload.PreloadPriority.P2_ACTIVE_PARTITION)
                }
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
            val seenIds = articleSessionSeenIds.toSet()
            val result = runCatching {
                app.preloadScheduler.runForegroundPriority {
                    app.aiMusicService.curateBiliArticles(
                        topic = topic,
                        tasteHints = tasteHints,
                        page = resolvedPage,
                        feedbackProfile = app.preferences.articleFeedback.value,
                        seedDynamicMids = seedDynamicMids,
                        excludeIds = seenIds,
                        activeFeedIds = activeIdsBeforeRefresh,
                        dynamicOffset = if (advanceCursor) articleDynamicOffset else "",
                        targetCount = 15,
                        isAppend = false,
                    )
                }
            }.getOrElse { err ->
                com.bilipure.music.domain.model.ArticleCurationResult(
                    articles = emptyList(),
                    summaryHint = "加载失败：${err.message ?: "请检查网络后重试"}",
                    usedAi = false,
                    hasMore = false,
                )
            }
            if (reqId == articleRequestSeq) {
                if (result.articles.isNotEmpty()) {
                    articleItems = result.articles
                    cachePage(result.articles)
                    val upcomingPage = if (resolvedPage >= RecommendationConfig.MAX_COLUMN_RECALL_PAGE) 1 else resolvedPage + 1
                    scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        app.contentReserveManager.ingestArticles(
                            topic = topic,
                            items = result.articles,
                            source = "online",
                            nextPageCursor = upcomingPage,
                            nextOffsetCursor = result.nextDynamicOffset.ifBlank { articleDynamicOffset },
                            markConsumed = true,
                        )
                        app.contentReserveManager.maybeScheduleArticleRefill(
                            topic = topic,
                            priority = com.bilipure.music.core.preload.PreloadPriority.P2_ACTIVE_PARTITION,
                        )
                    }
                } else if (articleItems.isNotEmpty()) {
                    articleTopicRefreshCursors[topic] = prevCursor
                    articlePage = prevCursor.coerceAtLeast(1)
                    if (sameFeed) {
                        articleDynamicOffset = previousOffset
                        hasMoreArticles = previousHasMore
                    }
                    isArticlesLoading = false
                    articleSummaryHint = "暂未获取到新内容，已保留上次的帖子"
                    return@launch
                } else if (topic != ArticleTopicTab.DYNAMICS && topic != ArticleTopicTab.ACG) {
                    // Layer 2 secondary reserve safeguard if screen was completely blank during offline/rate-limit
                    val fallbackReserve = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        app.contentReserveManager.popArticleBatch(
                            topic = topic,
                            count = com.bilipure.music.core.ai.BiliAiMusicService.COLUMN_PAGE_SIZE,
                            feedbackProfile = app.preferences.articleFeedback.value,
                            activeFeedIds = emptySet(),
                            allowSecondaryLayer = true,
                        )?.items.orEmpty()
                    }
                    if (fallbackReserve.isNotEmpty()) {
                        articleItems = fallbackReserve
                        articleSummaryHint = "网络受限，已为你展示本地储备内容"
                        isArticlesLoading = false
                        return@launch
                    }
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
                    val upcomingOnlinePage = if (resolvedPage >= RecommendationConfig.MAX_COLUMN_RECALL_PAGE) 1 else resolvedPage + 1
                    scheduleArticlePrefetch(topic, upcomingOnlinePage, articleDynamicOffset)
                }
            }
        }
    }

    fun loadMoreArticleColumn() {
        if (isArticlesLoading || isArticlesLoadingMore || !hasMoreArticles) return
        val reqId = articleRequestSeq
        isArticlesLoadingMore = true
        if (articleTopic == ArticleTopicTab.DYNAMICS && activeArticleSearch.isBlank()) {
            loadFollowing(reqId, true)
            return
        }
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
        val nextPage = if (articlePage >= RecommendationConfig.MAX_COLUMN_RECALL_PAGE) 1 else articlePage + 1

        // Instant 0ms pop of next 15 curated posts from the 150-post reservoir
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
                val upcomingPage = if (prefetchedPage >= RecommendationConfig.MAX_COLUMN_RECALL_PAGE) 1 else prefetchedPage + 1
                scheduleArticlePrefetch(topic, upcomingPage, articleDynamicOffset)
                return
            }
        }

        scope.launch {
            if (topic != ArticleTopicTab.DYNAMICS && topic != ArticleTopicTab.ACG) {
                val reserveMore = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    app.contentReserveManager.popArticleBatch(
                        topic = topic,
                        count = com.bilipure.music.core.ai.BiliAiMusicService.COLUMN_PAGE_SIZE,
                        feedbackProfile = app.preferences.articleFeedback.value,
                        activeFeedIds = currentIds,
                        allowSecondaryLayer = false,
                    )
                }
                if (reqId != articleRequestSeq) return@launch
                if (reserveMore != null) {
                    val fresh = reserveMore.items.filterNot { it.id in currentIds }
                    if (fresh.isNotEmpty()) {
                        articlePage = reserveMore.nextPageCursor
                        articleTopicRefreshCursors[topic] = reserveMore.nextPageCursor
                        articleItems = articleItems + fresh
                        if (reserveMore.nextOffsetCursor.isNotBlank()) articleDynamicOffset = reserveMore.nextOffsetCursor
                        hasMoreArticles = true
                        isArticlesLoadingMore = false
                        scope.launch {
                            val enriched = runCatching { app.biliApi.enrichArticleAuthors(fresh) }.getOrDefault(fresh)
                            if (reqId == articleRequestSeq) {
                                val byId = enriched.associateBy { it.id }
                                articleItems = articleItems.map { byId[it.id] ?: it }
                            }
                        }
                        if (reserveMore.needsRefill) {
                            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                app.contentReserveManager.maybeScheduleArticleRefill(
                                    topic = topic,
                                    priority = com.bilipure.music.core.preload.PreloadPriority.P2_ACTIVE_PARTITION,
                                )
                            }
                        }
                        return@launch
                    }
                }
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
            val seenIds = articleSessionSeenIds.toSet()
            val result = runCatching {
                // Keep `isAppend = true` so infinite scroll NEVER triggers cooldown relaxation & duplicate backfill!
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
                    isAppend = true,
                )
            }.getOrNull()
            if (reqId == articleRequestSeq) {
                val fresh = result?.articles.orEmpty().filterNot { it.id in currentIds }
                if (fresh.isNotEmpty()) {
                    fresh.forEach { if (it.id > 0L) articleSessionSeenIds.add(it.id) }
                    articlePage = nextPage
                    articleTopicRefreshCursors[topic] = nextPage
                    articleItems = articleItems + fresh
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

    fun loadUnifiedFeed(
        topic: ArticleTopicTab = articleTopic,
        forceRefresh: Boolean = false,
        clearCurrent: Boolean = false,
    ) {
        val activePlatforms = resolveActiveFeedPlatforms(topic)
        if (activePlatforms.size == 1 && FeedPlatform.BILIBILI in activePlatforms) {
            activeUnifiedFeedJob?.cancel()
            loadArticleColumn(
                topic = topic,
                clearCurrent = clearCurrent,
                advanceCursor = forceRefresh,
            )
            return
        }
        val reqId = ++articleRequestSeq
        activeUnifiedFeedJob?.cancel()
        val otherKey = activePlatforms.map { it.id }.sorted().joinToString(",").ifBlank { "all" }
        val cachedOtherRam = otherPlatformMemoryCache[otherKey].orEmpty()
        val sameFeed = topic == articleTopic && activeArticleSearch.isBlank()
        val prevVisibleIds = if (sameFeed && forceRefresh) unifiedFeedItems.map { it.globalId }.toSet() else emptySet()
        articleTopic = topic
        activeArticleSearch = ""
        hasMoreArticles = true
        isArticlesLoadingMore = false
        if (!forceRefresh && cachedOtherRam.isNotEmpty() && !clearCurrent) {
            unifiedFeedItems = cachedOtherRam
            isArticlesLoading = false
            return
        }
        if (clearCurrent || !sameFeed) {
            unifiedFeedItems = cachedOtherRam
        }
        isArticlesLoading = true

        val tasteHints = (favorites + history)
            .map { it.artist.trim() }
            .filter { it.length in 2..16 }
            .distinct()
            .take(5)
        val seedMids = (followings.map { it.mid } + favorites.map { it.artistMid } + history.map { it.artistMid })
            .filter { it > 0L }.distinct().take(10)

        activeUnifiedFeedJob = scope.launch {
            var gotFreshUpdate = false
            var lastResponse: com.bilipure.music.core.feed.AggregatedFeedResponse? = null
            runCatching {
                app.feedAggregator.loadFeedProgressive(
                    topic = topic,
                    activePlatforms = activePlatforms,
                    feedback = app.preferences.articleFeedback.value,
                    tasteHints = tasteHints,
                    seedDynamicMids = seedMids,
                    currentlyVisibleIds = prevVisibleIds,
                    forceRefresh = forceRefresh,
                    page = if (forceRefresh) (articlePage + 1) else 1,
                    targetCount = 20,
                ).collect { res ->
                    if (reqId != articleRequestSeq) return@collect
                    lastResponse = res
                    when (res.stage) {
                        com.bilipure.music.core.feed.FeedEmissionStage.LOCAL_CACHE -> {
                            if (res.items.isNotEmpty() && (!forceRefresh || unifiedFeedItems.isEmpty())) {
                                unifiedFeedItems = res.items
                                otherPlatformMemoryCache[otherKey] = res.items
                                hasMoreArticles = res.hasMore
                                if (!forceRefresh) isArticlesLoading = false
                            }
                        }
                        com.bilipure.music.core.feed.FeedEmissionStage.PROGRESSIVE_FIRST_PAINT -> {
                            if (res.items.isNotEmpty()) {
                                gotFreshUpdate = true
                                unifiedFeedItems = res.items
                                otherPlatformMemoryCache[otherKey] = res.items
                                articleSummaryHint = res.summaryHint
                                articleUsedAi = false
                                hasMoreArticles = res.hasMore
                                isArticlesLoading = false
                            }
                        }
                        com.bilipure.music.core.feed.FeedEmissionStage.BACKGROUND_TOPUP -> {
                            // Never jump scroll position if the user has already scrolled down!
                            if (res.items.isNotEmpty() && (unifiedFeedItems.isEmpty() || articleFeedAtTop)) {
                                gotFreshUpdate = true
                                unifiedFeedItems = res.items
                                otherPlatformMemoryCache[otherKey] = res.items
                                articleSummaryHint = res.summaryHint
                                hasMoreArticles = res.hasMore
                            }
                        }
                        com.bilipure.music.core.feed.FeedEmissionStage.FINAL_SETTLED -> {
                            if (res.items.isNotEmpty() && (!gotFreshUpdate || unifiedFeedItems.isEmpty() || articleFeedAtTop)) {
                                gotFreshUpdate = true
                                unifiedFeedItems = res.items
                                otherPlatformMemoryCache[otherKey] = res.items
                                articleSummaryHint = res.summaryHint
                                articleUsedAi = false
                                hasMoreArticles = res.hasMore
                            }
                        }
                    }
                }
                if (reqId == articleRequestSeq) {
                    if (gotFreshUpdate && forceRefresh) {
                        articlePage += 1
                    }
                    val finalRes = lastResponse
                    if (finalRes?.noMoreFreshContent == true && forceRefresh && !gotFreshUpdate && unifiedFeedItems.isNotEmpty()) {
                        Toast.makeText(context, "暂时没有更多新内容，已保留当前列表", Toast.LENGTH_SHORT).show()
                    } else if (unifiedFeedItems.isEmpty()) {
                        articleSummaryHint = finalRes?.summaryHint?.ifBlank { "当前分类暂无更多内容，可稍后下拉重试" } ?: "当前分类暂无更多内容，可稍后下拉重试"
                    }
                    isArticlesLoading = false
                    val biliOnes = unifiedFeedItems.mapNotNull { it.biliExtra }
                    if (biliOnes.isNotEmpty()) {
                        scope.launch {
                            val enriched = runCatching { app.biliApi.enrichArticleAuthors(biliOnes) }.getOrDefault(biliOnes)
                            if (reqId == articleRequestSeq) {
                                val byId = enriched.associateBy { it.id }
                                unifiedFeedItems = unifiedFeedItems.map { fi ->
                                    val b = fi.biliExtra
                                    val upd = if (b != null) byId[b.id] else null
                                    if (upd != null) fi.copy(authorAvatar = upd.authorAvatar.ifBlank { fi.authorAvatar }, biliExtra = upd) else fi
                                }
                            }
                        }
                    }
                    refreshFeedSourceStatuses()
                }
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                if (reqId == articleRequestSeq) {
                    if (unifiedFeedItems.isEmpty()) {
                        articleSummaryHint = "当前网络暂不可用，请稍后下拉重试"
                    } else if (forceRefresh) {
                        Toast.makeText(context, "网络波动，已保留当前列表", Toast.LENGTH_SHORT).show()
                    }
                    isArticlesLoading = false
                    refreshFeedSourceStatuses()
                }
            }
        }
    }
    LaunchedEffect(currentUser?.mid) {
        articleSessionSeenIds.clear()
        app.biliMessageController.syncAccountScope()
        app.followedLiveRailController.onAccountStateChanged()
        if (articleTopic == ArticleTopicTab.DYNAMICS && followingOwner != app.cookieJar.dedeUserId()) {
            loadArticleColumn(ArticleTopicTab.DYNAMICS)
        }
    }


    fun loadMoreUnifiedFeed() {
        val activePlatforms = resolveActiveFeedPlatforms(articleTopic)
        if (activePlatforms.size == 1 && FeedPlatform.BILIBILI in activePlatforms) {
            loadMoreArticleColumn()
            return
        }
        if (isArticlesLoading || isArticlesLoadingMore || !hasMoreArticles) return
        val reqId = articleRequestSeq
        val existingIds = unifiedFeedItems.map { it.globalId }.toSet()
        isArticlesLoadingMore = true
        scope.launch {
            val nextPage = articlePage + 1
            val res = runCatching {
                app.feedAggregator.loadFeed(
                    topic = articleTopic,
                    activePlatforms = activePlatforms,
                    feedback = app.preferences.articleFeedback.value,
                    excludeGlobalIds = existingIds,
                    forceRefresh = false,
                    page = nextPage,
                    targetCount = 16,
                )
            }.getOrNull()
            if (reqId == articleRequestSeq) {
                val fresh = res?.items.orEmpty().filterNot { it.globalId in existingIds }
                if (fresh.isNotEmpty()) {
                    articlePage = nextPage
                    unifiedFeedItems = unifiedFeedItems + fresh
                    hasMoreArticles = res?.hasMore ?: false
                } else {
                    hasMoreArticles = false
                }
                isArticlesLoadingMore = false
                refreshFeedSourceStatuses()
            }
        }
    }

    fun toggleUnifiedFeedBookmark(item: FeedItem) {
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val nowBookmarked = app.feedAggregator.toggleLocalBookmark(item)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                unifiedFeedItems = unifiedFeedItems.map {
                    if (it.globalId == item.globalId) it.copy(isLocalBookmarked = nowBookmarked) else it
                }
                dedicatedFeedSearchResults = dedicatedFeedSearchResults.map {
                    if (it.globalId == item.globalId) it.copy(isLocalBookmarked = nowBookmarked) else it
                }
                Toast.makeText(
                    context,
                    if (nowBookmarked) "已收藏至本地书签" else "已取消本地收藏",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    fun applyUnifiedFeedFeedback(
        item: FeedItem,
        hideCard: Boolean,
        likedTags: List<String>,
        likedAuthors: List<String>,
        dislikedTags: List<String>,
        dislikedAuthors: List<String>,
        reasons: List<String>,
        mutedKw: String?,
        reducePlatform: FeedPlatform?,
        disablePlatform: FeedPlatform?,
    ) {
        app.aiMusicService.invalidateColumnPrefetch()
        if (hideCard) {
            app.feedAggregator.recordBehavior(item, RecBehaviorType.DISLIKE)
        } else if (likedTags.isNotEmpty() || likedAuthors.isNotEmpty()) {
            app.feedAggregator.recordBehavior(item, RecBehaviorType.LIKE)
        }
        app.preferences.applyArticleFeedback(
            hideArticleId = if (hideCard) item.biliExtra?.id else null,
            hideGlobalId = if (hideCard) item.globalId else null,
            addLikedTags = likedTags,
            addLikedAuthors = likedAuthors,
            addDislikedTags = dislikedTags,
            addDislikedAuthors = dislikedAuthors,
            addDislikedReasons = reasons,
            addMutedKeyword = mutedKw,
            addReducedPlatform = reducePlatform?.id,
        )
        if (disablePlatform != null) {
            app.preferences.setFeedPlatformEnabled(disablePlatform.id, false)
            unifiedFeedItems = unifiedFeedItems.filterNot { it.platform == disablePlatform }
            dedicatedFeedSearchResults = dedicatedFeedSearchResults.filterNot { it.platform == disablePlatform }
            refreshFeedSourceStatuses()
            Toast.makeText(context, "已关闭「${disablePlatform.displayName}」内容源，并停止其后台拉取", Toast.LENGTH_SHORT).show()
            return
        }
        if (hideCard) {
            unifiedFeedItems = unifiedFeedItems.filterNot { it.globalId == item.globalId }
            dedicatedFeedSearchResults = dedicatedFeedSearchResults.filterNot { it.globalId == item.globalId }
            item.biliExtra?.let { b -> articleItems = articleItems.filterNot { it.id == b.id } }
            Toast.makeText(context, "已记录反馈，将减少类似内容推荐", Toast.LENGTH_SHORT).show()
        } else if (reducePlatform != null) {
            Toast.makeText(context, "已降低「${reducePlatform.displayName}」推荐权重", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "已记住你的偏好，将多推荐此类内容", Toast.LENGTH_SHORT).show()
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
        dedicatedFeedSearchResults = emptyList()
        dedicatedArticleSearchHint = ""
        dedicatedArticleSearchUsedAi = false
        dedicatedArticleSearchLoading = false
        dedicatedArticleSearchLoadingMore = false
        dedicatedArticleSearchHasMore = true
        dedicatedArticleSearchPage = 1
        dedicatedArticleSearchError = null
    }

    fun runDedicatedArticleSearch(
        query: String,
        sort: FeedSearchSort = dedicatedFeedSearchSort,
        platformFilter: FeedPlatform? = dedicatedFeedSearchPlatform,
    ) {
        val clean = query.trim()
        if (clean.isBlank()) {
            clearDedicatedArticleSearch()
            return
        }
        val reqId = ++dedicatedArticleSearchSeq
        dedicatedArticleSearchQuery = clean
        dedicatedArticleActiveQuery = clean
        dedicatedFeedSearchSort = sort
        dedicatedFeedSearchPlatform = platformFilter
        dedicatedArticleSearchPage = 1
        dedicatedArticleSearchHasMore = false
        dedicatedArticleSearchLoadingMore = false
        dedicatedArticleSearchResults = emptyList()
        dedicatedFeedSearchResults = emptyList()
        dedicatedArticleSearchError = null
        dedicatedArticleSearchLoading = true
        app.preferences.addArticleSearchQuery(clean)
        val searchPlatforms = setOf(FeedPlatform.BILIBILI)
        scope.launch {
            runCatching {
                app.feedAggregator.searchUnified(
                    query = clean,
                    activePlatforms = searchPlatforms,
                    sort = sort,
                    feedback = app.preferences.articleFeedback.value,
                    limit = 32,
                )
            }.onSuccess { found ->
                if (reqId == dedicatedArticleSearchSeq) {
                    dedicatedFeedSearchResults = found
                    val platformsFound = found.map { it.platform.displayName }.distinct()
                    dedicatedArticleSearchHint = if (platformsFound.isNotEmpty()) {
                        "来自 ${platformsFound.joinToString(" · ")}"
                    } else ""
                    dedicatedArticleSearchUsedAi = false
                    dedicatedArticleSearchHasMore = false
                    dedicatedArticleSearchLoading = false
                    val biliHits = found.mapNotNull { it.biliExtra }
                    if (biliHits.isNotEmpty()) {
                        scope.launch {
                            val enriched = runCatching { app.biliApi.enrichArticleAuthors(biliHits) }.getOrDefault(biliHits)
                            if (reqId == dedicatedArticleSearchSeq) {
                                val byId = enriched.associateBy { it.id }
                                dedicatedFeedSearchResults = dedicatedFeedSearchResults.map { fi ->
                                    val b = fi.biliExtra
                                    val upd = if (b != null) byId[b.id] else null
                                    if (upd != null) fi.copy(authorAvatar = upd.authorAvatar.ifBlank { fi.authorAvatar }, biliExtra = upd) else fi
                                }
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

    fun clearDedicatedVideoSearch() {
        dedicatedVideoSearchSeq++
        dedicatedVideoSearchQuery = ""
        dedicatedVideoActiveQuery = ""
        dedicatedVideoSearchResults = emptyList()
        dedicatedVideoSearchLoading = false
        dedicatedVideoSearchLoadingMore = false
        dedicatedVideoSearchHasMore = true
        dedicatedVideoSearchPage = 1
        dedicatedVideoSearchError = null
    }

    fun runDedicatedVideoSearch(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) {
            clearDedicatedVideoSearch()
            return
        }
        val reqId = ++dedicatedVideoSearchSeq
        dedicatedVideoSearchQuery = clean
        dedicatedVideoActiveQuery = clean
        dedicatedVideoSearchPage = 1
        dedicatedVideoSearchHasMore = true
        dedicatedVideoSearchLoadingMore = false
        dedicatedVideoSearchResults = emptyList()
        dedicatedVideoSearchError = null
        dedicatedVideoSearchLoading = true
        app.preferences.addVideoSearchQuery(clean)
        scope.launch {
            runCatching {
                app.biliApi.searchVideos(clean, page = 1)
            }.onSuccess { found ->
                if (reqId == dedicatedVideoSearchSeq) {
                    dedicatedVideoSearchResults = found
                    dedicatedVideoSearchHasMore = found.size >= 8
                    dedicatedVideoSearchLoading = false
                    if (found.isNotEmpty()) {
                        scope.launch {
                            val enriched = runCatching { app.biliApi.enrichVideoAuthors(found) }
                                .getOrDefault(found)
                            if (reqId == dedicatedVideoSearchSeq) {
                                val byBv = enriched.associateBy { it.bvid }
                                dedicatedVideoSearchResults = dedicatedVideoSearchResults.map { byBv[it.bvid] ?: it }
                            }
                        }
                    }
                }
            }.onFailure { err ->
                if (reqId == dedicatedVideoSearchSeq) {
                    dedicatedVideoSearchError = err.message ?: "搜索失败，请稍后重试"
                    dedicatedVideoSearchHasMore = false
                    dedicatedVideoSearchLoading = false
                }
            }
        }
    }

    fun loadMoreDedicatedVideoSearch() {
        if (dedicatedVideoSearchLoading || dedicatedVideoSearchLoadingMore || !dedicatedVideoSearchHasMore) return
        val active = dedicatedVideoActiveQuery.trim()
        if (active.isBlank()) return
        val reqId = dedicatedVideoSearchSeq
        val nextPage = dedicatedVideoSearchPage + 1
        val currentBvids = dedicatedVideoSearchResults.map { it.bvid }.toSet()
        dedicatedVideoSearchLoadingMore = true
        scope.launch {
            val fresh = runCatching { app.biliApi.searchVideos(active, page = nextPage) }
                .getOrDefault(emptyList())
                .filterNot { it.bvid in currentBvids }
            if (reqId == dedicatedVideoSearchSeq) {
                if (fresh.isNotEmpty()) {
                    dedicatedVideoSearchPage = nextPage
                    dedicatedVideoSearchResults = dedicatedVideoSearchResults + fresh
                    dedicatedVideoSearchHasMore = fresh.size >= 6
                    scope.launch {
                        val enriched = runCatching { app.biliApi.enrichVideoAuthors(fresh) }
                            .getOrDefault(fresh)
                        if (reqId == dedicatedVideoSearchSeq) {
                            val byBv = enriched.associateBy { it.bvid }
                            dedicatedVideoSearchResults = dedicatedVideoSearchResults.map { byBv[it.bvid] ?: it }
                        }
                    }
                } else {
                    dedicatedVideoSearchHasMore = false
                }
                dedicatedVideoSearchLoadingMore = false
            }
        }
    }

    fun toggleFeedArticleLike(item: BiliArticleItem) {
        val nextLiked = !item.isLiked
        val nextCount = (item.likeCount + if (nextLiked) 1L else -1L).coerceAtLeast(0L)
        val optimistic = item.copy(isLiked = nextLiked, likeCount = nextCount)
        articleItems = articleItems.map { if (it.id == item.id) optimistic else it }
        unifiedFeedItems = unifiedFeedItems.map { fi ->
            if (fi.biliExtra?.id == item.id) fi.copy(likeCount = nextCount, biliExtra = optimistic) else fi
        }
        dedicatedFeedSearchResults = dedicatedFeedSearchResults.map { fi ->
            if (fi.biliExtra?.id == item.id) fi.copy(likeCount = nextCount, biliExtra = optimistic) else fi
        }
        scope.launch {
            val res = if (item.isDynamic) {
                app.biliApi.toggleDynamicLike(dynamicId = item.dynamicId, like = nextLiked)
            } else {
                app.biliApi.toggleArticleLike(cvId = item.id, like = nextLiked)
            }
            res.onSuccess {
                if (nextLiked) {
                    app.recommendationEngine.recordBehavior(
                        type = RecContentType.ARTICLE,
                        contentId = item.canonicalRecId,
                        behavior = RecBehaviorType.LIKE,
                        title = item.title,
                        authorMid = item.authorMid,
                        category = item.categoryName,
                        secondaryId = item.secondaryRecId,
                        coverUrl = item.coverUrl,
                        tags = item.tags,
                    )
                }
            }.onFailure { err ->
                articleItems = articleItems.map { if (it.id == item.id) item else it }
                unifiedFeedItems = unifiedFeedItems.map { fi ->
                    if (fi.biliExtra?.id == item.id) fi.copy(likeCount = item.likeCount, biliExtra = item) else fi
                }
                dedicatedFeedSearchResults = dedicatedFeedSearchResults.map { fi ->
                    if (fi.biliExtra?.id == item.id) fi.copy(likeCount = item.likeCount, biliExtra = item) else fi
                }
                Toast.makeText(context, err.message ?: "点赞失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Trigger 1st-floor Graphic Post Column loading the instant the user swipes right toward Page 0
    // (Loads ONLY Bilibili on default channels; third-party sources load ONLY when entering 「其他」!)
    LaunchedEffect(homePagerState.targetPage, selectedTab, subPage) {
        val activeListEmpty = if (articleTopic == ArticleTopicTab.OTHER) unifiedFeedItems.isEmpty() else articleItems.isEmpty()
        val isHomeArticleVisible = subPage == null && selectedTab == MainTab.HOME && homePagerState.targetPage == 0
        if (isHomeArticleVisible && activeListEmpty && !isArticlesLoading) {
            loadUnifiedFeed(topic = articleTopic, forceRefresh = false, clearCurrent = false)
        }
    }

    // Proactive 2nd-floor Social Posts prewarm:
    // - On Page 2 (帖子): initialize immediately
    // - On Page 1 (直播, directly adjacent): warm after 250ms so swiping right to 帖子 is 0ms instant
    // - On Page 0 (视频): warm silently after 1.6s (after video first-frame settles)
    LaunchedEffect(subPage, littleTvPagerPage, currentUser?.mid, followings.size) {
        if (subPage != SubPage.LittleTv) return@LaunchedEffect
        val seedMids = followings.map { it.mid }
        val loggedIn = currentUser != null && app.cookieJar.isLoggedIn()
        when (littleTvPagerPage) {
            2 -> {
                socialPostController.onPageVisibilityChanged(true)
                socialPostController.ensureInitialized(
                    followedSeedMids = seedMids,
                    isBiliLoggedIn = loggedIn,
                    isPageVisible = true,
                )
            }
            1 -> {
                socialPostController.onPageVisibilityChanged(false)
                kotlinx.coroutines.delay(250L)
                socialPostController.prewarmInBackground(
                    followedSeedMids = seedMids,
                    isBiliLoggedIn = loggedIn,
                )
            }
            else -> {
                socialPostController.onPageVisibilityChanged(false)
                kotlinx.coroutines.delay(650L)
                socialPostController.prewarmInBackground(
                    followedSeedMids = seedMids,
                    isBiliLoggedIn = loggedIn,
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        loadHomeFeed(HomeMoodTab.ALL)
        loadUserAndFavorites()
        // Daily silent background update check (strictly official release builds only; max once/24h)
        app.appUpdateManager.checkForUpdateOnLaunch()
    }

    LaunchedEffect(Unit) {
        if (selectedTab != MainTab.HOME && selectedTab != MainTab.MINE) {
            selectedTab = MainTab.HOME
        }
        loadPureWhiteExtraStreams(forceRefresh = false)
        // Deferred post-splash inventory check: never bursts all partitions on cold start!
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            kotlinx.coroutines.delay(4_000L)
            refreshReserveInventoryStats()
            app.contentReserveManager.scheduleDeferredColdStartCheck(
                activeArticleTopic = articleTopic,
                activeVideoTab = littleTvSelectedTab,
                favoritesProvider = { app.libraryRepository.favorites.value },
            )
        }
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
                if (artistProfile?.mid != sp.mid) {
                    artistProfile = null
                }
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

    // Track explicit back-navigation intent & Android 15 Predictive Back gesture progress (GPU-only!)
    var lastNavWasBack by remember { mutableStateOf(false) }
    val predictiveBackProgress = remember { Animatable(0f) }
    var predictiveBackEdge by remember { mutableIntStateOf(0) } // 0 = left edge, 1 = right edge

    fun performBackNavigation() {
        lastNavWasBack = true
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
                } else if (subPage is SubPage.Browser) {
                    val bTarget = subPage as SubPage.Browser
                    if (bTarget.returnTo != null) {
                        subPage = bTarget.returnTo
                    } else if (returnSubPageAfterArticleReader != null) {
                        subPage = returnSubPageAfterArticleReader
                        returnSubPageAfterArticleReader = null
                    } else {
                        subPage = null
                    }
                } else if (subPage is SubPage.ZhihuWebReader) {
                    val webTarget = subPage as SubPage.ZhihuWebReader
                    subPage = webTarget.returnTo ?: returnSubPageAfterArticleReader
                    if (webTarget.returnTo == null) returnSubPageAfterArticleReader = null
                } else if ((subPage is SubPage.ArticleReader || subPage is SubPage.ExternalFeedReader) && returnSubPageAfterArticleReader != null) {
                    subPage = returnSubPageAfterArticleReader
                    returnSubPageAfterArticleReader = null
                } else if (subPage is SubPage.LittleTvPlayer && returnSubPageAfterVideoPlayer != null) {
                    subPage = returnSubPageAfterVideoPlayer
                    returnSubPageAfterVideoPlayer = null
                } else if (subPage is SubPage.LivePlayer) {
                    subPage = returnSubPageAfterLivePlayer ?: SubPage.LittleTv
                    returnSubPageAfterLivePlayer = null
                } else if (subPage == SubPage.LiveSearch) {
                    littleTvPagerPage = 1
                    returnSubPageAfterLivePlayer = null
                    subPage = SubPage.LittleTv
                } else if (subPage == SubPage.LittleTvSearch) {
                    clearDedicatedVideoSearch()
                    returnSubPageAfterVideoPlayer = null
                    subPage = SubPage.LittleTv
                } else if (subPage == SubPage.YouTubeWebChannel || subPage == SubPage.TwitchWebChannel || subPage is SubPage.VerticalVideoFeed || subPage == SubPage.AlgorithmCard) {
                    subPage = SubPage.LittleTv
                } else if (subPage == SubPage.BiliMessageCenter || subPage == SubPage.DeepSeekChat) {
                    subPage = SubPage.LittleTv
                } else if (subPage == SubPage.Settings) {
                    openFeedSourceManagerOnSettings = false
                    subPage = returnSubPageAfterSettings
                    returnSubPageAfterSettings = null
                } else if (subPage == SubPage.History && returnSubPageAfterHistory != null) {
                    subPage = returnSubPageAfterHistory
                    returnSubPageAfterHistory = null
                } else if (subPage == SubPage.BiliFavList && returnSubPageAfterBiliFav != null) {
                    subPage = returnSubPageAfterBiliFav
                    returnSubPageAfterBiliFav = null
                } else if (subPage == SubPage.MyBiliProfile) {
                    subPage = returnSubPageAfterMyProfile
                    returnSubPageAfterMyProfile = null
                } else if (subPage == SubPage.MikuProfile) {
                    subPage = returnSubPageAfterMikuProfile
                    returnSubPageAfterMikuProfile = null
                } else if (subPage == SubPage.AiMatch) {
                    subPage = returnSubPageAfterAiMatch
                    returnSubPageAfterAiMatch = null
                } else if ((subPage == SubPage.Followings || subPage == SubPage.Followers) && returnSubPageAfterRelations != null) {
                    subPage = returnSubPageAfterRelations
                    returnSubPageAfterRelations = null
                } else if (subPage is SubPage.ArticleSearch) {
                    clearDedicatedArticleSearch()
                    if (returnSubPageAfterArticleReader != null) {
                        subPage = returnSubPageAfterArticleReader
                        returnSubPageAfterArticleReader = null
                    } else {
                        subPage = SubPage.LittleTv
                    }
                } else {
                    returnSubPageAfterArticleReader = null
                    subPage = null
                }
            }
            selectedTab == MainTab.HOME && homePagerState.currentPage == 0 -> {
                scope.launch { homePagerState.animateScrollToPage(1) }
            }
            subPage == null -> {
                // Video Home is now the primary entry screen; pressing Back from Music returns to Video Home
                subPage = SubPage.LittleTv
            }
        }
    }

    BackHandler(enabled = showNowPlaying || subPage != SubPage.LittleTv) {
        performBackNavigation()
    }

    val coverColors = rememberDynamicCoverColors(
        coverUrl = playbackState.currentTrack?.coverUrl,
        fallbackPalette = palette,
    )

    val hasMiniPlayer = playbackState.currentTrack != null
    val bottomBarClearance = PaddingValues(
        bottom = when {
            palette.isPureWhiteCard && (subPage == SubPage.Settings || subPage == SubPage.Search || subPage is SubPage.ArticleSearch || subPage == SubPage.LittleTvSearch || subPage == SubPage.LiveSearch || subPage == SubPage.Novel || subPage == SubPage.MyBiliProfile || subPage is SubPage.Browser) -> 24.dp
            palette.isPureWhiteCard -> 88.dp
            hasMiniPlayer -> 168.dp
            else -> 104.dp
        }
    )

    // Physics-driven interactive NowPlaying sheet (0f = collapsed, 1f = full screen)
    var rootHeightPx by remember { mutableFloatStateOf(2200f) }
    val sheetProgress = remember { Animatable(0f) }
    var sheetAnimJob by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(showNowPlaying, playbackState.currentTrack != null, effectiveReducedMotion) {
        val target = if (showNowPlaying && playbackState.currentTrack != null) 1f else 0f
        sheetAnimJob?.cancel()
        if (effectiveReducedMotion) {
            sheetProgress.animateTo(target, animationSpec = tween(BiliPureMotion.REDUCED_FADE_MS))
        } else {
            sheetProgress.animateTo(target, animationSpec = BiliPureMotion.sheetSpring())
        }
    }

    val pullToDismissModifier = Modifier.pointerInput(rootHeightPx, effectiveReducedMotion) {
        val velocityTracker = VelocityTracker()
        var dragStartProgress = 1f
        var accumulatedDragY = 0f
        detectVerticalDragGestures(
            onDragStart = {
                sheetAnimJob?.cancel()
                velocityTracker.resetTracking()
                dragStartProgress = sheetProgress.value.coerceIn(0f, 1f)
                accumulatedDragY = 0f
            },
            onVerticalDrag = { change, dragAmount ->
                velocityTracker.addPosition(change.uptimeMillis, change.position)
                accumulatedDragY += dragAmount
                val deltaProgress = accumulatedDragY / rootHeightPx.coerceAtLeast(1f)
                val nextProgress = (dragStartProgress - deltaProgress).coerceIn(0f, 1f)
                sheetAnimJob?.cancel()
                sheetAnimJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    sheetProgress.snapTo(nextProgress)
                }
            },
            onDragEnd = {
                val velocityY = velocityTracker.calculateVelocity().y
                val shouldClose = velocityY > 1050f || sheetProgress.value < 0.78f
                if (shouldClose) {
                    showNowPlaying = false
                } else {
                    sheetAnimJob?.cancel()
                    sheetAnimJob = scope.launch {
                        if (effectiveReducedMotion) {
                            sheetProgress.animateTo(1f, animationSpec = tween(BiliPureMotion.REDUCED_FADE_MS))
                        } else {
                            sheetProgress.animateTo(1f, animationSpec = BiliPureMotion.sheetSpring())
                        }
                    }
                }
            },
            onDragCancel = {
                sheetAnimJob?.cancel()
                sheetAnimJob = scope.launch {
                    sheetProgress.animateTo(1f, animationSpec = BiliPureMotion.sheetSpring())
                }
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

    val isNowPlayingLayerVisible by remember { derivedStateOf { sheetProgress.value > 0.005f } }

    CompositionLocalProvider(LocalReducedMotion provides effectiveReducedMotion) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { if (it.height > 0) rootHeightPx = it.height.toFloat() }
            .background(Color.Black),
    ) {
        // Main app layer scales down gently (1.0f -> 0.945f) in pure GPU graphicsLayer — zero per-frame root recomposition!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = sheetProgress.value.coerceIn(0f, 1f)
                    val s = if (effectiveReducedMotion) 1f else (1f - 0.055f * p)
                    scaleX = s
                    scaleY = s
                    if (p > 0.002f && !effectiveReducedMotion) {
                        clip = true
                        shape = RoundedCornerShape((24f * p).dp)
                    }
                }
                .background(
                    if (ambientBgEnabled && !palette.isComicCard) {
                        Brush.verticalGradient(
                            0.0f to palette.ambientTop.copy(alpha = 0.72f),
                            0.36f to palette.bgCanvas,
                            1.0f to palette.bgCanvas,
                        )
                    } else {
                        Brush.verticalGradient(listOf(palette.bgCanvas, palette.bgCanvas))
                    }
                )
                .comicPaperBackground(palette),
        ) {
            // Instant screen switch (global monotonous page-transition motion engine disabled)
            val navTarget: Any = subPage ?: selectedTab
            InstantNavContainer(
                target = navTarget,
                modifier = Modifier
                    .fillMaxSize()
                    // Keep pure black canvas under dark video/live routes so white theme bgCanvas NEVER flashes through!
                    .background(if (isDarkMediaRoute(navTarget)) Color.Black else Color.Transparent),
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
                            onPlayTrack = { t, q ->
                                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                    runCatching { app.musicBehaviorTracker.recordBehavior(t, MusicBehaviorType.SEARCH_AND_PLAY) }
                                }
                                app.playerController.playTrack(t, q)
                            },
                            onTrackMore = { actionSheetTrack = it },
                            onBack = { subPage = null },
                            favoriteKeys = favoriteKeys,
                            onToggleFavorite = { t -> toggleFavoriteWithLearning(t) },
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
                            onToggleFavorite = { t -> toggleFavoriteWithLearning(t) },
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
                            onBack = {
                                subPage = returnSubPageAfterAiMatch
                                returnSubPageAfterAiMatch = null
                            },
                        )

                        SubPage.LittleTv -> VideoLivePagerScreen(
                            biliApi = app.biliApi,
                            aiMusicService = app.aiMusicService,
                            liveRepository = app.liveRepository,
                            douyinRepository = app.douyinLiveRepository,
                            huyaRepository = app.huyaLiveRepository,
                            douyuRepository = app.douyuLiveRepository,
                            acFunRepository = app.acFunLiveRepository,
                            youTubeRepository = app.youTubeLiveRepository,
                            twitchRepository = app.twitchLiveRepository,
                            twitchProvider = app.twitchProvider,
                            twitchAuthManager = app.twitchAuthManager,
                            preferences = app.preferences,
                            reserveManager = app.contentReserveManager,
                            followedLiveRailController = app.followedLiveRailController,
                            biliMessageController = app.biliMessageController,
                            initialPage = littleTvPagerPage,
                            initialShowMoreDrawer = reopenMoreDrawerOnLittleTv,
                            onConsumedInitialMoreDrawer = { reopenMoreDrawerOnLittleTv = false },
                            onPageChanged = { littleTvPagerPage = it },
                            initialSelectedVideoTab = littleTvSelectedTab,
                            onSelectVideoTab = { littleTvSelectedTab = it },
                            cachedTabVideos = littleTvTabCache,
                            cachedTabScrollPos = littleTvTabScrollPos,
                            liveHomeUiCache = liveHomeUiCache,
                            twitchHomeUiCache = twitchHomeUiCache,
                            selectedLivePlatform = selectedLivePlatform,
                            onSelectLivePlatform = { selectedLivePlatform = it },
                            isBiliLoggedIn = currentUser != null,
                            onOpenVideoSearch = {
                                clearDedicatedVideoSearch()
                                returnSubPageAfterVideoPlayer = null
                                subPage = SubPage.LittleTvSearch
                            },
                            onOpenLiveSearch = {
                                littleTvPagerPage = 1
                                returnSubPageAfterLivePlayer = null
                                subPage = SubPage.LiveSearch
                            },
                            onOpenArticleSearch = {
                                littleTvPagerPage = 2
                                clearDedicatedArticleSearch()
                                dedicatedFeedSearchPlatform = FeedPlatform.BILIBILI
                                returnSubPageAfterArticleReader = SubPage.LittleTv
                                subPage = SubPage.ArticleSearch()
                            },
                            articleColumnContent = { topPad, fullClearance, headerReveal, bottomClearance, isPostsActive, postsRetap, onHeaderVis ->
                                val followedLiveUi by app.followedLiveRailController.uiState.collectAsState()
                                val knownBiliLiveByUid = remember(followedLiveUi.items) {
                                    followedLiveUi.items
                                        .asSequence()
                                        .filter { it.platform == LivePlatform.BILIBILI && it.anchorUid > 0L && it.room.status.isLive }
                                        .associate { it.anchorUid to it.room }
                                }
                                com.bilipure.music.ui.screens.SocialPostFeedScreen(
                                    controller = socialPostController,
                                    biliApi = app.biliApi,
                                    biliHttp = app.httpClient,
                                    followedSeedMids = remember(followings) { followings.map { it.mid } },
                                    isBiliLoggedIn = currentUser != null && app.cookieJar.isLoggedIn(),
                                    isActivePage = isPostsActive,
                                    activeTabRetapSeq = postsRetap,
                                    topContentPadding = topPad,
                                    fullTopClearance = fullClearance,
                                    headerRevealFractionOverride = headerReveal,
                                    bottomBarClearance = bottomClearance,
                                    onTopHeaderVisibilityChange = onHeaderVis,
                                    onOpenQrLogin = { showQrLogin = true },
                                    knownLiveRoomsByUid = knownBiliLiveByUid,
                                    onOpenLiveRoom = { room ->
                                        littleTvPagerPage = 2
                                        returnSubPageAfterLivePlayer = SubPage.LittleTv
                                        subPage = SubPage.LivePlayer(room)
                                    },
                                    onOpenAuthorProfile = { mid ->
                                        if (mid > 0L) {
                                            littleTvPagerPage = 2
                                            returnSubPageAfterArtist = SubPage.LittleTv
                                            subPage = SubPage.Artist(mid)
                                        }
                                    },
                                    onOpenArticleReader = { bili, scrollToComments ->
                                        littleTvPagerPage = 2
                                        returnSubPageAfterArticleReader = SubPage.LittleTv
                                        app.recommendationEngine.recordBehavior(
                                            type = RecContentType.ARTICLE,
                                            contentId = bili.canonicalRecId,
                                            behavior = if (scrollToComments) RecBehaviorType.OPEN_COMMENTS else RecBehaviorType.CLICK,
                                            title = bili.title,
                                            authorMid = bili.authorMid,
                                            category = bili.categoryName.ifBlank { "social_posts" },
                                            secondaryId = bili.secondaryRecId,
                                            coverUrl = bili.coverUrl,
                                        )
                                        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                            app.contentReserveManager.onArticleOpened(ArticleTopicTab.ALL, bili)
                                        }
                                        subPage = SubPage.ArticleReader(bili, scrollToComments = scrollToComments)
                                    },
                                    onOpenDynamicVideo = { post ->
                                        littleTvPagerPage = 2
                                        returnSubPageAfterVideoPlayer = SubPage.LittleTv
                                        subPage = SubPage.LittleTvPlayer(
                                            BiliVideoItem(
                                                bvid = post.dynamicBvid,
                                                title = post.title,
                                                coverUrl = post.coverUrl,
                                                authorName = post.authorName,
                                                authorMid = post.authorMid,
                                                authorAvatar = post.authorAvatar,
                                                desc = post.fullBodyText,
                                                publishTimeSec = post.publishTimeSec,
                                                isPortrait = post.isVideoPortrait,
                                            ),
                                        )
                                    },
                                )
                            },
                            onOpenMessageCenter = {
                                reopenMoreDrawerOnLittleTv = true
                                subPage = SubPage.BiliMessageCenter
                            },
                            onOpenAiAssistant = {
                                subPage = SubPage.DeepSeekChat
                            },
                            onOpenAuthorProfile = { mid ->
                                if (mid > 0L) {
                                    returnSubPageAfterArtist = SubPage.LittleTv
                                    subPage = SubPage.Artist(mid)
                                }
                            },
                            onOpenAnchorWebUrl = { url, title ->
                                subPage = SubPage.Browser(
                                    request = BrowserLaunchRequest(
                                        initialUrl = url,
                                        titleHint = title,
                                        openDirectlyWithoutHome = true,
                                        sourceTag = "live_anchor_profile",
                                    ),
                                    returnTo = SubPage.LittleTv,
                                )
                            },
                            onOpenLiveRoomFromCapsule = { room ->
                                // Preserve user's current page (Video 0 or Posts 2) when returning from live room!
                                returnSubPageAfterLivePlayer = SubPage.LittleTv
                                subPage = SubPage.LivePlayer(room)
                            },
                            onOpenSettings = {
                                returnSubPageAfterSettings = SubPage.LittleTv
                                reopenMoreDrawerOnLittleTv = true
                                subPage = SubPage.Settings
                            },
                            onOpenHistory = {
                                returnSubPageAfterHistory = SubPage.LittleTv
                                subPage = SubPage.History
                            },
                            onOpenBiliFavList = {
                                returnSubPageAfterBiliFav = SubPage.LittleTv
                                subPage = SubPage.BiliFavList
                            },
                            onOpenMyProfile = {
                                returnSubPageAfterMyProfile = SubPage.LittleTv
                                subPage = SubPage.MyBiliProfile
                            },
                            onOpenMikuProfile = {
                                returnSubPageAfterMikuProfile = SubPage.LittleTv
                                reopenMoreDrawerOnLittleTv = true
                                subPage = SubPage.MikuProfile
                            },
                            onOpenAnimeHub = {
                                app.kazumiCompanionManager.onAnimeEntryClicked(context)
                            },
                            onOpenQrLogin = { showQrLogin = true },
                            onOpenVideo = { video ->
                                if (video.isPortrait && !video.isYouTube) {
                                    subPage = SubPage.VerticalVideoFeed(anchorVideo = video)
                                } else {
                                    returnSubPageAfterVideoPlayer = null
                                    subPage = SubPage.LittleTvPlayer(video, startInLandscape = true)
                                }
                            },
                            onOpenVerticalFeed = {
                                subPage = SubPage.VerticalVideoFeed()
                            },
                            onOpenYouTubeChannel = {
                                subPage = SubPage.YouTubeWebChannel
                            },
                            onOpenTwitchChannel = {
                                subPage = SubPage.TwitchWebChannel
                            },
                            onOpenAlgorithmCard = {
                                subPage = SubPage.AlgorithmCard
                            },
                            onOpenLiveRoom = { room ->
                                littleTvPagerPage = 1
                                returnSubPageAfterLivePlayer = SubPage.LittleTv
                                subPage = SubPage.LivePlayer(room)
                            },
                            onPlayAudioOnly = { track ->
                                app.playerController.playTrack(track, listOf(track))
                                subPage = null
                                showNowPlaying = true
                            },
                            onOpenArticleColumn = {
                                littleTvPagerPage = 0
                                subPage = null
                                selectedTab = MainTab.HOME
                                scope.launch { homePagerState.animateScrollToPage(0) }
                            },
                            onOpenNovel = {
                                subPage = SubPage.Novel
                            },
                            onOpenAiMatch = {
                                returnSubPageAfterAiMatch = SubPage.LittleTv
                                subPage = SubPage.AiMatch
                            },
                            onOpenNovelRouteOne = {
                                subPage = SubPage.Browser(
                                    request = BrowserLaunchRequest(
                                        initialUrl = "https://shu9999.com/%E7%AC%94%E8%B6%A3%E9%98%8102/",
                                        titleHint = "小说 · 线路一",
                                        openDirectlyWithoutHome = true,
                                        sourceTag = "novel_route_1",
                                        immersiveMode = true,
                                    ),
                                    returnTo = SubPage.LittleTv,
                                )
                            },
                            onOpenZLibrary = {
                                val savedCustom = context.applicationContext
                                    .getSharedPreferences("miku_zlib_prefs", android.content.Context.MODE_PRIVATE)
                                    .getString("custom_domain", "")
                                    .orEmpty()
                                    .trim()
                                val zlibUrl = savedCustom.ifBlank {
                                    app.ebookSourceManager.sources.value
                                        .firstOrNull { it.id == com.bilipure.music.core.ebook.EbookSourceManager.SOURCE_ZLIB_OFFICIAL }
                                        ?.baseUrl?.takeIf { it.isNotBlank() } ?: "https://z-lib.by/"
                                }
                                subPage = SubPage.Browser(
                                    request = BrowserLaunchRequest(
                                        initialUrl = zlibUrl,
                                        titleHint = "Z-Library",
                                        openDirectlyWithoutHome = true,
                                        sourceTag = "zlibrary",
                                        immersiveMode = true,
                                    ),
                                    returnTo = SubPage.LittleTv,
                                )
                            },
                            onOpenBrowser = {
                                subPage = SubPage.Browser(returnTo = SubPage.LittleTv)
                            },
                            onOpenLifeGuide = {
                                subPage = SubPage.Browser(
                                    request = BrowserLaunchRequest(
                                        initialUrl = "https://eternity4719.github.io/HowToLiveBetter/",
                                        titleHint = "高性价比人生指南",
                                        sourceTag = "life_guide",
                                    ),
                                    returnTo = SubPage.LittleTv,
                                )
                            },
                            onOpenKomiStore = {
                                val launched = launchCompanionAppOrNull(
                                    context = context,
                                    candidates = listOf(
                                        "zed.rainxch.githubstore" to "zed.rainxch.githubstore.MainActivity",
                                    ),
                                )
                                if (!launched) {
                                    Toast.makeText(context, "未检测到 Komi Store，已为你打开官方下载页", Toast.LENGTH_SHORT).show()
                                    subPage = SubPage.Browser(
                                        request = BrowserLaunchRequest(
                                            initialUrl = "https://github.com/komi-store/komi-store/releases/latest",
                                            titleHint = "Komi Store 官方下载",
                                            sourceTag = "komi_store",
                                        ),
                                        returnTo = SubPage.LittleTv,
                                    )
                                }
                            },
                            onOpenZhihuPlus = {
                                val launched = launchCompanionAppOrNull(
                                    context = context,
                                    candidates = listOf(
                                        "com.github.zly2006.zhplus" to "com.github.zly2006.zhihu.MainActivity",
                                        "com.github.zly2006.zhplus.lite" to "com.github.zly2006.zhihu.MainActivity",
                                    ),
                                )
                                if (!launched) {
                                    Toast.makeText(context, "未检测到知乎++，已为你打开官方下载页", Toast.LENGTH_SHORT).show()
                                    subPage = SubPage.Browser(
                                        request = BrowserLaunchRequest(
                                            initialUrl = "https://github.com/zly2006/zhihu-plus-plus/releases/latest",
                                            titleHint = "知乎++ 官方下载",
                                            sourceTag = "zhihu_plus",
                                        ),
                                        returnTo = SubPage.LittleTv,
                                    )
                                }
                            },
                            onOpenChangheng = {
                                context.startActivity(
                                    Intent(context, com.eric.changheng.ChanghengHostActivity::class.java),
                                )
                            },
                            onExitToMusic = {
                                littleTvPagerPage = 0
                                subPage = null
                            },
                        )

                        is SubPage.VerticalVideoFeed -> com.bilipure.music.ui.screens.VerticalVideoFeedScreen(
                            biliHttp = app.httpClient,
                            biliApi = app.biliApi,
                            aiMusicService = app.aiMusicService,
                            liveRepositories = mapOf(
                                com.bilipure.music.core.live.LivePlatform.BILIBILI to app.liveRepository,
                                com.bilipure.music.core.live.LivePlatform.HUYA to app.huyaLiveRepository,
                                com.bilipure.music.core.live.LivePlatform.DOUYU to app.douyuLiveRepository,
                            ),
                            anchorVideo = target.anchorVideo,
                            initialVideos = littleTvTabCache[LittleTvTab.HOME].orEmpty(),
                            onOpenVideoDetail = { video ->
                                returnSubPageAfterVideoPlayer = target
                                subPage = SubPage.LittleTvPlayer(video, startInLandscape = false)
                            },
                            onOpenFullscreenVideo = { video ->
                                returnSubPageAfterVideoPlayer = target
                                subPage = SubPage.LittleTvPlayer(video, startInLandscape = true)
                            },
                            onOpenAuthorProfile = { mid ->
                                if (mid > 0L) {
                                    returnSubPageAfterArtist = target
                                    subPage = SubPage.Artist(mid)
                                }
                            },
                            onOpenLiveRoom = { room ->
                                returnSubPageAfterLivePlayer = target
                                subPage = SubPage.LivePlayer(room)
                            },
                            onOpenVideoSearch = {
                                clearDedicatedVideoSearch()
                                returnSubPageAfterVideoPlayer = null
                                subPage = SubPage.LittleTvSearch
                            },
                            onPlayAudioOnly = { track ->
                                app.playerController.playTrack(track, listOf(track))
                                subPage = null
                                showNowPlaying = true
                            },
                            onPauseBackgroundMusic = {
                                if (app.playerController.state.value.isPlaying) {
                                    app.playerController.pause()
                                }
                            },
                            onBack = { subPage = SubPage.LittleTv },
                        )

                        SubPage.YouTubeWebChannel -> com.bilipure.music.ui.screens.YouTubeWebChannelScreen(
                            onPauseBackgroundMusic = {
                                if (app.playerController.state.value.isPlaying) {
                                    app.playerController.pause()
                                }
                            },
                            onBack = { subPage = SubPage.LittleTv },
                        )

                        SubPage.AlgorithmCard -> com.bilipure.music.ui.screens.DarkPurpleThemeScope {
                            com.bilipure.music.ui.screens.AlgorithmCardScreen(
                                isInternationalAvailable = com.bilipure.music.core.network.NetworkRegionDetector.isInternationalAvailable.collectAsState().value,
                                aiMusicService = app.aiMusicService,
                                appPreferences = app.preferences,
                                activeOwnerMid = app.cookieJar.dedeUserId(),
                                onOpenAiSettings = { showDeepSeekConfig = true },
                                onBack = { subPage = SubPage.LittleTv },
                            )
                        }

                        SubPage.BiliMessageCenter -> com.bilipure.music.ui.screens.DarkPurpleThemeScope {
                            com.bilipure.music.ui.screens.BiliMessageCenterScreen(
                                controller = app.biliMessageController,
                                isBiliLoggedIn = currentUser != null && app.cookieJar.isLoggedIn(),
                                ownerMid = app.cookieJar.dedeUserId(),
                                onBack = { subPage = SubPage.LittleTv },
                                onOpenQrLogin = { showQrLogin = true },
                                onOpenOfficialWebUrl = { url, title ->
                                    subPage = SubPage.Browser(
                                        request = BrowserLaunchRequest(
                                            initialUrl = url,
                                            titleHint = title,
                                            openDirectlyWithoutHome = true,
                                            sourceTag = "bili_message_center",
                                        ),
                                        returnTo = SubPage.BiliMessageCenter,
                                    )
                                },
                                onOpenAuthorProfile = { mid ->
                                    if (mid > 0L) {
                                        returnSubPageAfterArtist = SubPage.BiliMessageCenter
                                        subPage = SubPage.Artist(mid)
                                    }
                                },
                                onOpenMyFavorites = {
                                    subPage = SubPage.BiliFavList
                                },
                            )
                        }

                        SubPage.DeepSeekChat -> com.bilipure.music.ui.screens.DarkPurpleThemeScope {
                            val msgUi by app.biliMessageController.uiState.collectAsState()
                            com.bilipure.music.ui.screens.DeepSeekAssistantScreen(
                                deepSeekClient = app.deepSeekClient,
                                biliApi = app.biliApi,
                                followedLiveRailController = app.followedLiveRailController,
                                isDeepSeekConfigured = isDeepSeekConfigured,
                                isBiliLoggedIn = currentUser != null && app.cookieJar.isLoggedIn(),
                                unreadSummary = msgUi.unread,
                                onOpenMikuProfile = {
                                    returnSubPageAfterMikuProfile = SubPage.DeepSeekChat
                                    subPage = SubPage.MikuProfile
                                },
                                onOpenDeepSeekConfig = { showDeepSeekConfig = true },
                                onOpenAiCollection = {
                                    subPage = SubPage.AiCollection(returnTo = SubPage.DeepSeekChat)
                                },
                                onOpenVideo = { video ->
                                    returnSubPageAfterVideoPlayer = SubPage.DeepSeekChat
                                    subPage = SubPage.LittleTvPlayer(video)
                                },
                                onPlayTrack = { track, queue ->
                                    app.playerController.playTrack(track, queue.ifEmpty { listOf(track) })
                                    android.widget.Toast.makeText(
                                        context,
                                        "正在播放：${track.cleanTitle.ifBlank { track.title }}",
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                },
                                onOpenLiveRoom = { room ->
                                    returnSubPageAfterLivePlayer = SubPage.DeepSeekChat
                                    subPage = SubPage.LivePlayer(room)
                                },
                                onAgentNavigate = { targetId ->
                                    when (targetId) {
                                        "open_algorithm_studio", "algorithm_studio" -> subPage = SubPage.AlgorithmCard
                                        "open_ai_collection", "ai_collection" -> subPage = SubPage.AiCollection(returnTo = SubPage.DeepSeekChat)
                                        "open_message_center", "message_center" -> subPage = SubPage.BiliMessageCenter
                                        "open_vertical_video", "vertical_video" -> subPage = SubPage.VerticalVideoFeed()
                                        "open_video_home" -> {
                                            littleTvPagerPage = 0
                                            subPage = SubPage.LittleTv
                                        }
                                        "open_live_hall", "live_hall" -> {
                                            littleTvPagerPage = 1
                                            subPage = SubPage.LittleTv
                                        }
                                        "open_posts", "posts" -> {
                                            littleTvPagerPage = 2
                                            subPage = SubPage.LittleTv
                                        }
                                        "open_music_home", "music_home" -> subPage = null
                                        "sunny_mode_on" -> app.preferences.setVideoSunnyMode(true)
                                        "sunny_mode_off" -> app.preferences.setVideoSunnyMode(false)
                                    }
                                },
                                onPauseBackgroundMusic = {
                                    if (app.playerController.state.value.isPlaying) {
                                        app.playerController.pause()
                                    }
                                },
                                onBottomTabClick = { tab ->
                                    when (tab) {
                                        com.bilipure.music.ui.components.MikuBottomNavTab.HOME -> {
                                            littleTvPagerPage = 0
                                            subPage = SubPage.LittleTv
                                        }
                                        com.bilipure.music.ui.components.MikuBottomNavTab.VERTICAL_VIDEO -> {
                                            subPage = SubPage.VerticalVideoFeed()
                                        }
                                        com.bilipure.music.ui.components.MikuBottomNavTab.AI_ASSISTANT -> Unit
                                        com.bilipure.music.ui.components.MikuBottomNavTab.POSTS -> {
                                            littleTvPagerPage = 2
                                            subPage = SubPage.LittleTv
                                        }
                                        com.bilipure.music.ui.components.MikuBottomNavTab.MUSIC -> {
                                            subPage = null
                                        }
                                    }
                                },
                                onBack = { subPage = SubPage.LittleTv },
                            )
                        }

                        SubPage.TwitchWebChannel -> com.bilipure.music.ui.screens.TwitchWebChannelScreen(
                            onPauseBackgroundMusic = {
                                if (app.playerController.state.value.isPlaying) {
                                    app.playerController.pause()
                                }
                            },
                            onBack = { subPage = SubPage.LittleTv },
                        )

                        SubPage.LiveSearch -> com.bilipure.music.ui.screens.DarkPurpleThemeScope {
                        LiveSearchScreen(
                            liveRepository = app.liveRepositoryFor(selectedLivePlatform),
                            searchHistory = liveSearchHistory,
                            onSaveHistory = { app.preferences.addLiveSearchQuery(it) },
                            onRemoveHistory = { app.preferences.removeLiveSearchQuery(it) },
                            onClearHistory = { app.preferences.clearLiveSearchHistory() },
                            onOpenRoom = { room ->
                                returnSubPageAfterLivePlayer = SubPage.LiveSearch
                                subPage = SubPage.LivePlayer(room)
                            },
                            onBack = {
                                littleTvPagerPage = 1
                                returnSubPageAfterLivePlayer = null
                                subPage = SubPage.LittleTv
                            },
                        )
                        }

                        is SubPage.LivePlayer -> {
                            val enterLiveAudioHandoff = {
                                val wasPlaying = app.playerController.state.value.isPlaying
                                musicWasPlayingBeforeLive = wasPlaying
                                if (wasPlaying) app.playerController.pause()
                            }
                            val exitLiveAudioHandoff = {
                                if (musicWasPlayingBeforeLive) {
                                    musicWasPlayingBeforeLive = false
                                    if (!app.playerController.state.value.isPlaying && app.playerController.state.value.currentTrack != null) {
                                        app.playerController.togglePlayPause()
                                    }
                                }
                            }
                            val backFromLive = {
                                subPage = returnSubPageAfterLivePlayer ?: SubPage.LittleTv
                                returnSubPageAfterLivePlayer = null
                            }
                            if (target.room.platform == LivePlatform.YOUTUBE) {
                                com.bilipure.music.ui.screens.YouTubeLivePlayerScreen(
                                    initialRoom = target.room,
                                    youTubeLiveRepository = app.youTubeLiveRepository,
                                    onOpenInAppBrowser = { url, title ->
                                        subPage = SubPage.Browser(
                                            request = BrowserLaunchRequest(
                                                initialUrl = url,
                                                titleHint = title,
                                                openDirectlyWithoutHome = true,
                                                sourceTag = "youtube_live",
                                            ),
                                            returnTo = target,
                                        )
                                    },
                                    onEnterLivePlayback = enterLiveAudioHandoff,
                                    onExitLivePlayback = exitLiveAudioHandoff,
                                    onBack = backFromLive,
                                )
                            } else if (target.room.platform == LivePlatform.TWITCH) {
                                TwitchPlayerScreen(
                                    initialRoom = target.room,
                                    twitchProvider = app.twitchProvider,
                                    twitchRepository = app.twitchLiveRepository,
                                    preferences = app.preferences,
                                    twitchAuthManager = app.twitchAuthManager,
                                    onOpenInAppBrowser = { url, title ->
                                        subPage = SubPage.Browser(
                                            request = BrowserLaunchRequest(
                                                initialUrl = url,
                                                titleHint = title,
                                                openDirectlyWithoutHome = true,
                                                sourceTag = "twitch_live",
                                            ),
                                            returnTo = target,
                                        )
                                    },
                                    onEnterLivePlayback = enterLiveAudioHandoff,
                                    onExitLivePlayback = exitLiveAudioHandoff,
                                    onBack = backFromLive,
                                )
                            } else {
                                LivePlayerScreen(
                                    initialRoom = target.room,
                                    biliHttp = app.httpClient,
                                    liveRepository = app.liveRepositoryFor(target.room.platform),
                                    preferences = app.preferences,
                                    isBiliLoggedIn = target.room.platform == LivePlatform.BILIBILI && currentUser != null,
                                    onEnterLivePlayback = enterLiveAudioHandoff,
                                    onExitLivePlayback = exitLiveAudioHandoff,
                                    onBack = backFromLive,
                                )
                            }
                        }

                        SubPage.Novel -> NovelModuleHost(
                            repository = app.novelRepository,
                            ebookRepository = app.ebookRepository,
                            preferences = app.preferences,
                            playbackState = playbackState,
                            userPlaylists = localPlaylists,
                            incomingFileUri = pendingEbookUri,
                            onConsumeIncomingFileUri = { incomingEbookUri.value = null },
                            onToggleMusicPlayPause = { app.playerController.togglePlayPause() },
                            onMusicPrev = { app.playerController.skipPrevious(restartCurrentIfPastIntro = false) },
                            onMusicNext = { app.playerController.skipNext() },
                            onPauseMusicForTts = {
                                if (app.playerController.state.value.isPlaying) {
                                    app.playerController.pause()
                                }
                            },
                            onPlayCompanionPlaylist = { plIdStr ->
                                val plId = plIdStr.toLongOrNull() ?: return@NovelModuleHost
                                scope.launch {
                                    val tracks = app.libraryRepository.getPlaylistTracks(plId)
                                    if (tracks.isNotEmpty()) {
                                        app.playerController.playQueue(tracks, 0, shuffle = false)
                                    }
                                }
                            },
                            onOpenInAppBrowser = { url, title ->
                                subPage = SubPage.Browser(
                                    request = BrowserLaunchRequest(
                                        initialUrl = url,
                                        titleHint = title,
                                        openDirectlyWithoutHome = true,
                                        sourceTag = "novel_site",
                                    ),
                                    returnTo = SubPage.Novel,
                                )
                            },
                            onExitToMusicHome = { subPage = null },
                        )


                        is SubPage.Browser -> BrowserScreen(
                            browserManager = app.browserManager,
                            ebookRepository = app.ebookRepository,
                            launchRequest = target.request,
                            onPauseMusicForWebMedia = {
                                if (app.playerController.state.value.isPlaying) {
                                    app.playerController.pause()
                                }
                            },
                            onExitBrowser = {
                                if (target.returnTo != null) {
                                    subPage = target.returnTo
                                } else if (returnSubPageAfterArticleReader != null) {
                                    subPage = returnSubPageAfterArticleReader
                                    returnSubPageAfterArticleReader = null
                                } else {
                                    subPage = null
                                }
                            },
                        )

                        SubPage.MyBiliProfile -> com.bilipure.music.ui.screens.DarkPurpleThemeScope {
                            MyBiliProfileScreen(
                                currentUser = currentUser,
                                initialFavFolders = biliFavFolders,
                                selectedTab = myBiliProfileTab,
                                onSelectTab = { myBiliProfileTab = it },
                                biliApi = app.biliApi,
                                bottomContentPadding = bottomBarClearance,
                                onOpenQrLogin = { showQrLogin = true },
                                onOpenFollowings = {
                                    returnSubPageAfterRelations = SubPage.MyBiliProfile
                                    if (followings.isEmpty() && !loadingFollowings) {
                                        loadFollowings(reset = true)
                                    }
                                    subPage = SubPage.Followings
                                },
                                onOpenFollowers = {
                                    returnSubPageAfterRelations = SubPage.MyBiliProfile
                                    loadFollowers(reset = true)
                                    subPage = SubPage.Followers
                                },
                                onOpenVideo = { video ->
                                    returnSubPageAfterVideoPlayer = SubPage.MyBiliProfile
                                    subPage = SubPage.LittleTvPlayer(video)
                                },
                                onPlayAudioOnly = { track ->
                                    app.playerController.playTrack(track, listOf(track))
                                    subPage = null
                                    showNowPlaying = true
                                },
                                onOpenArticle = { article ->
                                    returnSubPageAfterArticleReader = SubPage.MyBiliProfile
                                    subPage = SubPage.ArticleReader(article, scrollToComments = false)
                                },
                                onBack = {
                                    subPage = returnSubPageAfterMyProfile
                                    returnSubPageAfterMyProfile = null
                                },
                            )
                        }

                        SubPage.MikuProfile -> MikuPersonalProfileScreen(
                            currentBiliUser = currentUser,
                            isDeepSeekConfigured = isDeepSeekConfigured,
                            deepSeekModelLabel = deepSeekModelDisplayLabel,
                            currentTrack = playbackState.currentTrack,
                            externalAuthService = app.externalMusicAuthService,
                            onBack = {
                                subPage = returnSubPageAfterMikuProfile
                                returnSubPageAfterMikuProfile = null
                            },
                            onOpenSettings = {
                                returnSubPageAfterSettings = SubPage.MikuProfile
                                subPage = SubPage.Settings
                            },
                            onOpenBiliQrLogin = { showQrLogin = true },
                            onOpenBiliProfile = {
                                returnSubPageAfterMyProfile = SubPage.MikuProfile
                                subPage = SubPage.MyBiliProfile
                            },
                            onLogoutBili = { performBiliLogout() },
                            onOpenDeepSeekConfig = { showDeepSeekConfig = true },
                            onOpenWebAccount = { title, url, sourceTag ->
                                subPage = SubPage.Browser(
                                    request = BrowserLaunchRequest(
                                        initialUrl = url,
                                        titleHint = title,
                                        openDirectlyWithoutHome = true,
                                        sourceTag = sourceTag,
                                    ),
                                    returnTo = SubPage.MikuProfile,
                                )
                            },
                            onOpenAlgorithmCard = {
                                subPage = SubPage.AlgorithmCard
                            },
                            onOpenLikedPlaylist = {
                                subPage = SubPage.Liked
                            },
                            onOpenLocalPlaylists = {
                                subPage = SubPage.LocalPlaylistsList
                            },
                            onStartExternalMultiSync = { selectedPlaylists, session ->
                                app.playlistMatchStore.syncMultipleRemotePlaylists(selectedPlaylists, session)
                            },
                            onOpenFeatureIntro = { showFeatureOnboardingReplay = true },
                        )

                        is SubPage.AiCollection -> com.bilipure.music.ui.screens.AiCollectionScreen(
                            deepSeekClient = app.deepSeekClient,
                            isDeepSeekConfigured = isDeepSeekConfigured,
                            onOpenDeepSeekConfig = { showDeepSeekConfig = true },
                            onBack = { subPage = target.returnTo },
                        )

                        SubPage.LittleTvSearch -> com.bilipure.music.ui.screens.DarkPurpleThemeScope {
                        VideoSearchScreen(
                            api = app.biliApi,
                            query = dedicatedVideoSearchQuery,
                            activeQuery = dedicatedVideoActiveQuery,
                            results = dedicatedVideoSearchResults,
                            isLoading = dedicatedVideoSearchLoading,
                            isLoadingMore = dedicatedVideoSearchLoadingMore,
                            hasMore = dedicatedVideoSearchHasMore,
                            errorMsg = dedicatedVideoSearchError,
                            searchHistory = videoSearchHistory,
                            bottomContentPadding = bottomBarClearance,
                            onQueryChange = { dedicatedVideoSearchQuery = it },
                            onExecuteSearch = { q -> runDedicatedVideoSearch(q) },
                            onClearSearch = { clearDedicatedVideoSearch() },
                            onLoadMore = { loadMoreDedicatedVideoSearch() },
                            onRemoveHistory = { app.preferences.removeVideoSearchQuery(it) },
                            onClearHistory = { app.preferences.clearVideoSearchHistory() },
                            onOpenVideo = { video ->
                                returnSubPageAfterVideoPlayer = SubPage.LittleTvSearch
                                subPage = SubPage.LittleTvPlayer(video)
                            },
                            onPlayAudioOnly = { track ->
                                app.playerController.playTrack(track, listOf(track))
                                subPage = null
                                showNowPlaying = true
                            },
                            onBack = {
                                clearDedicatedVideoSearch()
                                returnSubPageAfterVideoPlayer = null
                                subPage = SubPage.LittleTv
                            },
                        )
                        }

                        is SubPage.LittleTvPlayer -> {
                            val isSunnyPlayer = com.bilipure.music.ui.theme.LocalVideoSunnyMode.current
                            val playerFloorPalette = remember(isSunnyPlayer) {
                                com.bilipure.music.ui.theme.videoFloorPalette(isSunnyPlayer)
                            }
                            CompositionLocalProvider(LocalBiliPurePalette provides playerFloorPalette) {
                                LittleTvPlayerScreen(
                                    initialVideo = target.video,
                                    startInLandscape = target.startInLandscape,
                                    biliHttp = app.httpClient,
                                    biliApi = app.biliApi,
                                    aiMusicService = app.aiMusicService,
                                    preferences = app.preferences,
                                    reserveManager = app.contentReserveManager,
                                    isDeepSeekConfigured = isDeepSeekConfigured,
                                    onOpenDeepSeekConfig = { showDeepSeekConfig = true },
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
                                    onBack = {
                                        if (returnSubPageAfterVideoPlayer != null) {
                                            subPage = returnSubPageAfterVideoPlayer
                                            returnSubPageAfterVideoPlayer = null
                                        } else {
                                            subPage = SubPage.LittleTv
                                        }
                                    },
                                )
                            }
                        }

                        SubPage.Settings -> BoundSettingsScreen(
                            accountTrack = playbackState.currentTrack,
                            app = app,
                            currentUser = currentUser,
                            isDeepSeekConfigured = isDeepSeekConfigured,
                            deepSeekModelLabel = deepSeekModelDisplayLabel,
                            eqEnabled = playbackState.eqEnabled,
                            eqPreset = playbackState.eqPreset,
                            sleepTimerRemainingSec = playbackState.sleepTimerRemainingSec,
                            offlineSizeBytes = totalCachedMusicBytes,
                            offlineCount = cachedMusicTracks.size,
                            streamCacheBytes = streamCacheStats.totalBytes,
                            streamCacheCount = streamCacheStats.trackCount,
                            historyCount = history.size,
                            aiTasteSummary = aiTasteSummary,
                            isAiCurating = isAiCurating,
                            reserveCacheBytes = reserveInventory.estimatedStorageBytes,
                            reserveCacheSummary = reserveCacheSummaryText,
                            feedSourceStatuses = feedSourceStatuses,
                            openFeedSourceManagerInitially = openFeedSourceManagerOnSettings,
                            currentVersionDisplay = currentVersionDisplay,
                            updateAvailableVersion = latestDiscoveredUpdate?.versionName,
                            bottomContentPadding = bottomBarClearance,
                            onOpenThemeSwitcher = { showThemeSwitcher = true },
                            onPreviewSplash = onRequestPreviewSplash,
                            onOpenDeepSeekConfig = { showDeepSeekConfig = true },
                            onOpenEqualizer = { showEqualizer = true },
                            onOpenSleepTimer = { showSleepTimer = true },
                            onOpenOffline = { subPage = SubPage.Offline },
                            onRebuildTasteProfile = { runHomeAiCuration(selectedHomeMood, userTriggered = true) },
                            onOpenQrLogin = { showQrLogin = true },
                            onLogout = { performBiliLogout() },
                            onRefreshReserveStats = { refreshReserveInventoryStats() },
                            onRefreshFeedSourceStatuses = { refreshFeedSourceStatuses() },
                            onReloadUnifiedFeed = { loadUnifiedFeed(topic = articleTopic, forceRefresh = false, clearCurrent = true) },
                            onOpenBuiltInBrowser = {
                                subPage = SubPage.Browser(
                                    request = com.bilipure.music.core.browser.BrowserLaunchRequest(sourceTag = "settings"),
                                    returnTo = SubPage.Settings,
                                )
                            },
                            onOpenAiCollection = {
                                subPage = SubPage.AiCollection(returnTo = SubPage.Settings)
                            },
                            onOpenFeatureIntro = { showFeatureOnboardingReplay = true },
                            onBack = {
                                openFeedSourceManagerOnSettings = false
                                subPage = returnSubPageAfterSettings
                                returnSubPageAfterSettings = null
                            },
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
                            onBack = {
                                subPage = returnSubPageAfterBiliFav
                                returnSubPageAfterBiliFav = null
                            },
                            onRefresh = { loadUserAndFavorites() },
                            onOpenFolder = { subPage = SubPage.BiliFavoriteFolder(it) },
                        )

                        SubPage.Followings -> FollowingsScreen(
                            followings = followings,
                            isLoading = loadingFollowings,
                            hasMore = followingsHasMore,
                            bottomContentPadding = bottomBarClearance,
                            title = tr("我的关注", "Following"),
                            subtitle = tr("点击 UP 主浏览其主页投稿", "Tap any creator to browse uploads"),
                            emptyText = tr("暂无关注的 UP 主或需要重新登录 B 站", "No followed creators yet, or sign in again."),
                            loadMoreLabel = tr("加载更多关注", "Load More"),
                            onBack = {
                                subPage = returnSubPageAfterRelations
                                returnSubPageAfterRelations = null
                            },
                            onLoadMore = { loadFollowings(reset = false) },
                            onOpenArtist = { mid ->
                                returnSubPageAfterArtist = SubPage.Followings
                                subPage = SubPage.Artist(mid)
                            },
                        )

                        SubPage.Followers -> FollowingsScreen(
                            followings = followers,
                            isLoading = loadingFollowers,
                            hasMore = followersHasMore,
                            bottomContentPadding = bottomBarClearance,
                            title = tr("我的粉丝", "Followers"),
                            subtitle = tr("点击用户浏览其主页投稿", "Tap any user to browse uploads"),
                            emptyText = tr("暂无粉丝或需要重新登录 B 站", "No followers yet, or sign in again."),
                            loadMoreLabel = tr("加载更多粉丝", "Load More"),
                            onBack = {
                                subPage = returnSubPageAfterRelations
                                returnSubPageAfterRelations = null
                            },
                            onLoadMore = { loadFollowers(reset = false) },
                            onOpenArtist = { mid ->
                                returnSubPageAfterArtist = SubPage.Followers
                                subPage = SubPage.Artist(mid)
                            },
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
                            onBack = {
                                subPage = returnSubPageAfterHistory
                                returnSubPageAfterHistory = null
                            },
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

                        is SubPage.Artist -> {
                            var artistFollowBusy by remember(target.mid) { mutableStateOf(false) }
                            var artistVideoPage by remember(target.mid) { mutableIntStateOf(1) }
                            var artistLoadingMore by remember(target.mid) { mutableStateOf(false) }
                            var artistHasMore by remember(target.mid) { mutableStateOf(true) }
                            val isArtistFollowed = (artistProfile?.mid == target.mid && artistProfile?.isFollowed == true) ||
                                followings.any { it.mid == target.mid }
                            val resolvedTracksCount = artistProfile?.tracks?.size ?: 0
                            val resolvedTotalCount = artistProfile?.totalVideoCount ?: 0
                            val canLoadMoreArtist = artistHasMore &&
                                resolvedTracksCount > 0 &&
                                (resolvedTotalCount <= 0 || resolvedTracksCount < resolvedTotalCount)
                            ArtistDetailScreen(
                                artist = artistProfile,
                                targetMid = target.mid,
                                isLoading = subPageLoading,
                                isLoadingMore = artistLoadingMore,
                                hasMoreVideos = canLoadMoreArtist,
                                isFollowed = isArtistFollowed,
                                isFollowBusy = artistFollowBusy,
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
                                onToggleFollow = {
                                    if (!artistFollowBusy) {
                                        val mid = artistProfile?.mid?.takeIf { it > 0L } ?: target.mid
                                        val nextFollow = !isArtistFollowed
                                        artistFollowBusy = true
                                        scope.launch {
                                            val res = app.biliApi.toggleFollowUser(mid, nextFollow)
                                            artistFollowBusy = false
                                            res.onSuccess {
                                                artistProfile = artistProfile?.let {
                                                    if (it.mid == mid) {
                                                        val delta = if (nextFollow) 1L else -1L
                                                        it.copy(
                                                            isFollowed = nextFollow,
                                                            followerCount = (it.followerCount + delta).coerceAtLeast(0L),
                                                        )
                                                    } else it
                                                }
                                                followings = if (nextFollow) {
                                                    if (followings.any { it.mid == mid }) followings
                                                    else listOf(
                                                        BiliFollowing(
                                                            mid = mid,
                                                            name = artistProfile?.name.orEmpty().ifBlank { "UP主" },
                                                            avatarUrl = artistProfile?.avatarUrl.orEmpty(),
                                                            sign = artistProfile?.sign.orEmpty(),
                                                        )
                                                    ) + followings
                                                } else {
                                                    followings.filterNot { it.mid == mid }
                                                }
                                                Toast.makeText(
                                                    context,
                                                    if (nextFollow) "已关注" else "已取消关注",
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }.onFailure { err ->
                                                Toast.makeText(
                                                    context,
                                                    err.message ?: "关注操作失败",
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        }
                                    }
                                },
                                onSendMessage = { dmMid, dmName ->
                                    if (dmMid > 0L) {
                                        subPage = SubPage.Browser(
                                            request = BrowserLaunchRequest(
                                                initialUrl = "https://message.bilibili.com/#/whisper/mid$dmMid",
                                                titleHint = "私信 $dmName",
                                                openDirectlyWithoutHome = true,
                                                sourceTag = "artist_dm",
                                            ),
                                            returnTo = SubPage.Artist(dmMid),
                                        )
                                    }
                                },
                                onLoadMoreVideos = {
                                    if (!artistLoadingMore && canLoadMoreArtist) {
                                        val mid = artistProfile?.mid?.takeIf { it > 0L } ?: target.mid
                                        val nextPage = artistVideoPage + 1
                                        artistLoadingMore = true
                                        scope.launch {
                                            val (more, hasMore) = app.biliApi.getArtistVideosPage(
                                                mid = mid,
                                                page = nextPage,
                                                fallbackArtistName = artistProfile?.name.orEmpty(),
                                            )
                                            artistLoadingMore = false
                                            artistVideoPage = nextPage
                                            artistHasMore = hasMore && more.isNotEmpty()
                                            if (more.isNotEmpty()) {
                                                artistProfile = artistProfile?.let { cur ->
                                                    if (cur.mid != mid) cur
                                                    else {
                                                        val seen = cur.tracks.mapTo(HashSet()) { it.bvid }
                                                        cur.copy(tracks = cur.tracks + more.filterNot { it.bvid in seen })
                                                    }
                                                }
                                            }
                                        }
                                    }
                                },
                                onPlayTrack = { t, q -> app.playerController.playTrack(t, q) },
                                onOpenVideo = { track ->
                                    val artist = artistProfile
                                    val videoItem = BiliVideoItem(
                                        bvid = track.bvid,
                                        aid = track.aid,
                                        cid = track.cid,
                                        title = track.title,
                                        coverUrl = track.coverUrl,
                                        authorName = track.artist.ifBlank { artist?.name.orEmpty() },
                                        authorMid = track.artistMid.takeIf { it > 0L } ?: (artist?.mid ?: target.mid),
                                        authorAvatar = artist?.avatarUrl.orEmpty(),
                                        durationSec = track.durationSec,
                                        viewCount = track.playCount,
                                    )
                                    returnSubPageAfterVideoPlayer = SubPage.Artist(target.mid)
                                    subPage = SubPage.LittleTvPlayer(videoItem)
                                },
                                onTrackMore = { actionSheetTrack = it },
                            )
                        }

                        is SubPage.ArticleSearch -> com.bilipure.music.ui.screens.DarkPurpleThemeScope {
                        ArticleSearchScreen(
                            api = app.biliApi,
                            query = dedicatedArticleSearchQuery,
                            activeQuery = dedicatedArticleActiveQuery,
                            results = dedicatedFeedSearchResults,
                            sortMode = dedicatedFeedSearchSort,
                            selectedPlatformFilter = dedicatedFeedSearchPlatform,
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
                            onSelectSort = { sort ->
                                dedicatedFeedSearchSort = sort
                                if (dedicatedArticleActiveQuery.isNotBlank()) {
                                    runDedicatedArticleSearch(dedicatedArticleActiveQuery, sort = sort, platformFilter = dedicatedFeedSearchPlatform)
                                }
                            },
                            onSelectPlatformFilter = { plat ->
                                dedicatedFeedSearchPlatform = plat
                                if (dedicatedArticleActiveQuery.isNotBlank()) {
                                    runDedicatedArticleSearch(dedicatedArticleActiveQuery, sort = dedicatedFeedSearchSort, platformFilter = plat)
                                }
                            },
                            onExecuteSearch = { q -> runDedicatedArticleSearch(q) },
                            onClearSearch = { clearDedicatedArticleSearch() },
                            onLoadMore = { loadMoreDedicatedArticleSearch() },
                            onRemoveHistory = { app.preferences.removeArticleSearchQuery(it) },
                            onClearHistory = { app.preferences.clearArticleSearchHistory() },
                            onOpenFeedItem = { feedItem ->
                                returnSubPageAfterArticleReader = SubPage.ArticleSearch()
                                val bili = feedItem.biliExtra
                                if (feedItem.platform == FeedPlatform.BILIBILI && bili != null) {
                                    subPage = SubPage.ArticleReader(bili, scrollToComments = false)
                                } else if (feedItem.platform == FeedPlatform.ZHIHU && feedItem.originalUrl.isNotBlank()) {
                                    when (zhihuReadingMode) {
                                        com.bilipure.music.core.feed.zhihu.ZhihuReadingMode.NATIVE_FIRST ->
                                            subPage = SubPage.ExternalFeedReader(feedItem)
                                        com.bilipure.music.core.feed.zhihu.ZhihuReadingMode.IN_APP_WEB_FIRST ->
                                            subPage = SubPage.Browser(
                                                request = BrowserLaunchRequest(
                                                    initialUrl = feedItem.originalUrl,
                                                    titleHint = feedItem.title,
                                                    openDirectlyWithoutHome = true,
                                                    sourceTag = "zhihu",
                                                ),
                                                returnTo = SubPage.ArticleSearch(),
                                            )
                                        com.bilipure.music.core.feed.zhihu.ZhihuReadingMode.EXTERNAL_BROWSER ->
                                            openExternalUrlInCustomTab(context, feedItem.originalUrl)
                                        com.bilipure.music.core.feed.zhihu.ZhihuReadingMode.ZHIHU_APP ->
                                            openZhihuUrlPreferringApp(context, feedItem.originalUrl)
                                    }
                                } else {
                                    subPage = SubPage.ExternalFeedReader(feedItem)
                                }
                            },
                            onOpenFeedComments = { feedItem ->
                                returnSubPageAfterArticleReader = SubPage.ArticleSearch()
                                val bili = feedItem.biliExtra
                                if (feedItem.platform == FeedPlatform.BILIBILI && bili != null) {
                                    subPage = SubPage.ArticleReader(bili, scrollToComments = true)
                                } else {
                                    subPage = SubPage.ExternalFeedReader(feedItem)
                                }
                            },
                            onToggleFeedLike = { feedItem ->
                                feedItem.biliExtra?.let { toggleFeedArticleLike(it) }
                            },
                            onToggleFeedBookmark = { feedItem -> toggleUnifiedFeedBookmark(feedItem) },
                            onOpenAnimeHub = { app.kazumiCompanionManager.onAnimeEntryClicked(context) },
                            onSubmitFeedFeedback = { item, hideCard, likedTags, likedAuthors, dislikedTags, dislikedAuthors, reasons, mutedKw, reducePlat, disablePlat ->
                                applyUnifiedFeedFeedback(item, hideCard, likedTags, likedAuthors, dislikedTags, dislikedAuthors, reasons, mutedKw, reducePlat, disablePlat)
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
                                if (returnSubPageAfterArticleReader != null) {
                                    subPage = returnSubPageAfterArticleReader
                                    returnSubPageAfterArticleReader = null
                                } else {
                                    subPage = SubPage.LittleTv
                                }
                            },
                        )
                        }

                        is SubPage.ExternalFeedReader -> com.bilipure.music.ui.screens.DarkPurpleThemeScope {
                            if (target.item.platform == FeedPlatform.ZHIHU) {
                                ZhihuReaderScreen(
                                    item = target.item,
                                    zhihuProvider = app.zhihuFeedProvider,
                                    feedAggregator = app.feedAggregator,
                                    readingMode = zhihuReadingMode,
                                    autoOpenWebOnSummary = zhihuAutoOpenWebOnSummary,
                                    bottomBarClearance = bottomBarClearance.calculateBottomPadding(),
                                    onToggleBookmark = { toggleUnifiedFeedBookmark(it) },
                                    onOpenInAppWeb = { webUrl, webTitle ->
                                        subPage = SubPage.Browser(
                                            request = BrowserLaunchRequest(
                                                initialUrl = webUrl,
                                                titleHint = webTitle,
                                                openDirectlyWithoutHome = true,
                                                sourceTag = "zhihu",
                                            ),
                                            returnTo = target,
                                        )
                                    },
                                    onBack = {
                                        if (returnSubPageAfterArticleReader != null) {
                                            subPage = returnSubPageAfterArticleReader
                                            returnSubPageAfterArticleReader = null
                                        } else {
                                            subPage = null
                                        }
                                    },
                                )
                            } else {
                                ExternalFeedReaderScreen(
                                    item = target.item,
                                    feedAggregator = app.feedAggregator,
                                    bottomBarClearance = bottomBarClearance.calculateBottomPadding(),
                                    onToggleBookmark = { toggleUnifiedFeedBookmark(it) },
                                    onOpenAnimeHub = { app.kazumiCompanionManager.onAnimeEntryClicked(context) },
                                    onOpenOriginalUrl = { webUrl, webTitle ->
                                        subPage = SubPage.Browser(
                                            request = BrowserLaunchRequest(
                                                initialUrl = webUrl,
                                                titleHint = webTitle,
                                                openDirectlyWithoutHome = true,
                                                sourceTag = "feed_original",
                                            ),
                                            returnTo = target,
                                        )
                                    },
                                    onBack = {
                                        if (returnSubPageAfterArticleReader != null) {
                                            subPage = returnSubPageAfterArticleReader
                                            returnSubPageAfterArticleReader = null
                                        } else {
                                            subPage = null
                                        }
                                    },
                                )
                            }
                        }

                        is SubPage.ZhihuWebReader -> BrowserScreen(
                            browserManager = app.browserManager,
                            ebookRepository = app.ebookRepository,
                            launchRequest = BrowserLaunchRequest(
                                initialUrl = target.url,
                                titleHint = target.title,
                                openDirectlyWithoutHome = true,
                                sourceTag = "zhihu",
                            ),
                            onPauseMusicForWebMedia = {
                                if (app.playerController.state.value.isPlaying) {
                                    app.playerController.pause()
                                }
                            },
                            onExitBrowser = {
                                if (target.returnTo != null) {
                                    subPage = target.returnTo
                                } else if (returnSubPageAfterArticleReader != null) {
                                    subPage = returnSubPageAfterArticleReader
                                    returnSubPageAfterArticleReader = null
                                } else {
                                    subPage = null
                                }
                            },
                        )

                        is SubPage.ArticleReader -> com.bilipure.music.ui.screens.DarkPurpleThemeScope {
                        BiliArticleReaderScreen(
                            article = target.article,
                            biliApi = app.biliApi,
                            aiMusicService = app.aiMusicService,
                            bottomBarClearance = bottomBarClearance.calculateBottomPadding(),
                            scrollToCommentsInitially = target.scrollToComments,
                            onArticleUpdated = { updated ->
                                articleItems = articleItems.map { if (it.id == updated.id) updated else it }
                                unifiedFeedItems = unifiedFeedItems.map { fi ->
                                    if (fi.biliExtra?.id == updated.id) fi.copy(likeCount = updated.likeCount, biliExtra = updated) else fi
                                }
                                dedicatedFeedSearchResults = dedicatedFeedSearchResults.map { fi ->
                                    if (fi.biliExtra?.id == updated.id) fi.copy(likeCount = updated.likeCount, biliExtra = updated) else fi
                                }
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
                                    subPage = SubPage.LittleTv
                                }
                            },
                        )
                        }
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
                                        biliArticles = articleItems,
                                        otherFeedItems = unifiedFeedItems,
                                        selectedOtherPlatforms = selectedOtherPlatforms,
                                        enabledPlatformIds = enabledFeedPlatforms,
                                        sourceStatuses = feedSourceStatuses,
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
                                                loadUnifiedFeed(topic = articleTopic, forceRefresh = false, clearCurrent = false)
                                            }
                                        },
                                        onOpenSearch = {
                                            clearDedicatedArticleSearch()
                                            dedicatedFeedSearchPlatform = FeedPlatform.BILIBILI
                                            returnSubPageAfterArticleReader = null
                                            subPage = SubPage.ArticleSearch()
                                        },
                                        onOpenMyProfile = {
                                            returnSubPageAfterMyProfile = null
                                            subPage = SubPage.MyBiliProfile
                                        },
                                        onOpenAuthorProfile = { mid ->
                                            if (mid > 0L) {
                                                returnSubPageAfterArtist = null
                                                subPage = SubPage.Artist(mid)
                                            }
                                        },
                                        onOpenSourceManager = {
                                            openFeedSourceManagerOnSettings = true
                                            refreshFeedSourceStatuses()
                                            subPage = SubPage.Settings
                                        },
                                        onOpenLocalBookmarks = {
                                            showLocalFeedBookmarksSheet = true
                                        },
                                        onUpdateOtherPlatforms = { plats ->
                                            app.preferences.setOtherChannelSelectedPlatforms(plats.map { it.id }.toSet())
                                            loadUnifiedFeed(topic = ArticleTopicTab.OTHER, forceRefresh = false, clearCurrent = false)
                                        },
                                        onToggleThirdPartyPlatformEnabled = { plat, enabled ->
                                            app.preferences.setFeedPlatformEnabled(plat.id, enabled)
                                            loadUnifiedFeed(topic = ArticleTopicTab.OTHER, forceRefresh = false, clearCurrent = false)
                                        },
                                        onSelectTopic = { tab ->
                                            articleSearchInput = ""
                                            loadUnifiedFeed(topic = tab, forceRefresh = false, clearCurrent = false)
                                        },
                                        onRefresh = {
                                            if (activeArticleSearch.isNotBlank()) {
                                                searchArticleColumn(activeArticleSearch)
                                            } else {
                                                loadUnifiedFeed(
                                                    topic = articleTopic,
                                                    forceRefresh = true,
                                                    clearCurrent = false,
                                                )
                                            }
                                        },
                                        onLoadMore = { loadMoreUnifiedFeed() },
                                        onOpenDynamicVideo = { post ->
                                            returnSubPageAfterVideoPlayer = null
                                            subPage = SubPage.LittleTvPlayer(BiliVideoItem(
                                                bvid = post.dynamicBvid, title = post.title, coverUrl = post.coverUrl,
                                                authorName = post.authorName, authorMid = post.authorMid, authorAvatar = post.authorAvatar,
                                                desc = post.fullBodyText, publishTimeSec = post.publishTimeSec,
                                            ))
                                        },
                                        onOpenBiliArticle = { bili ->
                                            app.recommendationEngine.recordBehavior(
                                                type = RecContentType.ARTICLE,
                                                contentId = bili.canonicalRecId,
                                                behavior = RecBehaviorType.CLICK,
                                                title = bili.title,
                                                authorMid = bili.authorMid,
                                                category = articleTopic.id,
                                                secondaryId = bili.secondaryRecId,
                                                coverUrl = bili.coverUrl,
                                            )
                                            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                                app.contentReserveManager.onArticleOpened(articleTopic, bili)
                                            }
                                            subPage = SubPage.ArticleReader(bili, scrollToComments = false)
                                        },
                                        onOpenBiliComments = { bili ->
                                            app.recommendationEngine.recordBehavior(
                                                type = RecContentType.ARTICLE,
                                                contentId = bili.canonicalRecId,
                                                behavior = RecBehaviorType.OPEN_COMMENTS,
                                                title = bili.title,
                                                authorMid = bili.authorMid,
                                                category = articleTopic.id,
                                                secondaryId = bili.secondaryRecId,
                                                coverUrl = bili.coverUrl,
                                            )
                                            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                                app.contentReserveManager.onArticleOpened(articleTopic, bili)
                                            }
                                            subPage = SubPage.ArticleReader(bili, scrollToComments = true)
                                        },
                                        onToggleBiliLike = { bili -> toggleFeedArticleLike(bili) },
                                        onBiliGenuineExposure = { bili ->
                                            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                                app.contentReserveManager.onArticleGenuineExposure(articleTopic, bili)
                                            }
                                        },
                                        onBiliDwell3s = { bili ->
                                            app.recommendationEngine.recordBehavior(
                                                type = RecContentType.ARTICLE,
                                                contentId = bili.canonicalRecId,
                                                behavior = RecBehaviorType.DWELL_3S,
                                                title = bili.title,
                                                authorMid = bili.authorMid,
                                                category = articleTopic.id,
                                                dwellMs = RecommendationConfig.DWELL_POSITIVE_DURATION_MS,
                                            )
                                        },
                                        onBiliFastSwipe = { bili ->
                                            app.recommendationEngine.recordBehavior(
                                                type = RecContentType.ARTICLE,
                                                contentId = bili.canonicalRecId,
                                                behavior = RecBehaviorType.FAST_SWIPE,
                                                title = bili.title,
                                                authorMid = bili.authorMid,
                                                category = articleTopic.id,
                                            )
                                        },
                                        onSubmitBiliFeedback = { bili, hideCard, likedTags, likedAuthors, dislikedTags, dislikedAuthors, reasons, mutedKw ->
                                            val asFeed = FeedItem.fromBilibiliArticle(bili, defaultTopic = articleTopic)
                                            applyUnifiedFeedFeedback(
                                                item = asFeed,
                                                hideCard = hideCard,
                                                likedTags = likedTags,
                                                likedAuthors = likedAuthors,
                                                dislikedTags = dislikedTags,
                                                dislikedAuthors = dislikedAuthors,
                                                reasons = reasons,
                                                mutedKw = mutedKw,
                                                reducePlatform = null,
                                                disablePlatform = null,
                                            )
                                            if (hideCard) {
                                                biliTopicMemoryCache[articleTopic] = articleItems
                                            }
                                        },
                                        onOpenFeedItem = { feedItem ->
                                            app.feedAggregator.recordBehavior(feedItem, RecBehaviorType.CLICK)
                                            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                                app.feedAggregator.recordGenuineExposure(feedItem, viewed = true)
                                            }
                                            if (feedItem.platform == FeedPlatform.ZHIHU && feedItem.originalUrl.isNotBlank()) {
                                                when (zhihuReadingMode) {
                                                    com.bilipure.music.core.feed.zhihu.ZhihuReadingMode.NATIVE_FIRST ->
                                                        subPage = SubPage.ExternalFeedReader(feedItem)
                                                    com.bilipure.music.core.feed.zhihu.ZhihuReadingMode.IN_APP_WEB_FIRST ->
                                                        subPage = SubPage.Browser(
                                                            request = BrowserLaunchRequest(
                                                                initialUrl = feedItem.originalUrl,
                                                                titleHint = feedItem.title,
                                                                openDirectlyWithoutHome = true,
                                                                sourceTag = "zhihu",
                                                            ),
                                                        )
                                                    com.bilipure.music.core.feed.zhihu.ZhihuReadingMode.EXTERNAL_BROWSER ->
                                                        openExternalUrlInCustomTab(context, feedItem.originalUrl)
                                                    com.bilipure.music.core.feed.zhihu.ZhihuReadingMode.ZHIHU_APP ->
                                                        openZhihuUrlPreferringApp(context, feedItem.originalUrl)
                                                }
                                            } else {
                                                subPage = SubPage.ExternalFeedReader(feedItem)
                                            }
                                        },
                                        onOpenFeedComments = { feedItem ->
                                            app.feedAggregator.recordBehavior(feedItem, RecBehaviorType.OPEN_COMMENTS)
                                            subPage = SubPage.ExternalFeedReader(feedItem)
                                        },
                                        onToggleFeedLike = { feedItem ->
                                            feedItem.biliExtra?.let { toggleFeedArticleLike(it) }
                                        },
                                        onToggleFeedBookmark = { feedItem -> toggleUnifiedFeedBookmark(feedItem) },
                                        onOpenAnimeHub = { app.kazumiCompanionManager.onAnimeEntryClicked(context) },
                                        onFeedGenuineExposure = { feedItem ->
                                            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                                app.feedAggregator.recordGenuineExposure(feedItem, viewed = false)
                                            }
                                        },
                                        onFeedDwell3s = { feedItem ->
                                            app.feedAggregator.recordBehavior(feedItem, RecBehaviorType.DWELL_3S, RecommendationConfig.DWELL_POSITIVE_DURATION_MS)
                                        },
                                        onFeedFastSwipe = { feedItem ->
                                            app.feedAggregator.recordBehavior(feedItem, RecBehaviorType.FAST_SWIPE)
                                        },
                                        onSubmitFeedFeedback = { item, hideCard, likedTags, likedAuthors, dislikedTags, dislikedAuthors, reasons, mutedKw, reducePlat, disablePlat ->
                                            applyUnifiedFeedFeedback(item, hideCard, likedTags, likedAuthors, dislikedTags, dislikedAuthors, reasons, mutedKw, reducePlat, disablePlat)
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
                                        onScrollTopChanged = { atTop -> articleFeedAtTop = atTop },
                                        onOpenReddit = {
                                            subPage = SubPage.Browser(
                                                request = BrowserLaunchRequest(
                                                    initialUrl = "https://www.reddit.com/",
                                                    titleHint = "Reddit",
                                                    openDirectlyWithoutHome = true,
                                                    sourceTag = "article_reddit",
                                                    immersiveMode = true,
                                                ),
                                            )
                                        },
                                        onOpenPinterest = {
                                            subPage = SubPage.Browser(
                                                request = BrowserLaunchRequest(
                                                    initialUrl = "https://www.pinterest.com/",
                                                    titleHint = "Pinterest",
                                                    openDirectlyWithoutHome = true,
                                                    sourceTag = "article_pinterest",
                                                    immersiveMode = true,
                                                ),
                                            )
                                        },
                                        onOpenPixiv = {
                                            subPage = SubPage.Browser(
                                                request = BrowserLaunchRequest(
                                                    initialUrl = "https://www.pixiv.net/",
                                                    titleHint = "Pixiv",
                                                    openDirectlyWithoutHome = true,
                                                    sourceTag = "article_pixiv",
                                                    immersiveMode = true,
                                                ),
                                            )
                                        },
                                        onOpenDeepSeekConfig = { showDeepSeekConfig = true },
                                        onSwipeBackToHome = {
                                            scope.launch { homePagerState.animateScrollToPage(1) }
                                        },
                                    )
                                } else {
                                    PureWhiteHomeScreen(
                                        dailyTracks = daily24Tracks.ifEmpty { filterSingleTracks(ranking + recommendations).take(24) },
                                        aiMixTracks = aiMixTasteTracks,
                                        topFavTracks = topFavTracks,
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
                                        onOpenNovel = { subPage = SubPage.Novel },
                                        onOpenSearch = { subPage = SubPage.Search },
                                        onOpenCuratedPlaylist = { card -> subPage = SubPage.CuratedPlaylist(card) },
                                        onPlayCuratedPlaylist = { card ->
                                            if (card.tracks.isNotEmpty()) {
                                                app.playerController.playQueue(card.tracks, 0, shuffle = false)
                                            }
                                        },
                                        onPlayTrack = { t, q -> app.playerController.playTrack(t, q) },
                                        onToggleFavorite = { t -> toggleFavoriteWithLearning(t) },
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
                            onToggleFavorite = { t -> toggleFavoriteWithLearning(t) },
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
                            onOpenChangheng = {
                                context.startActivity(
                                    Intent(context, com.eric.changheng.ChanghengHostActivity::class.java),
                                )
                            },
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
                            onOpenFollowings = {
                                returnSubPageAfterRelations = null
                                subPage = SubPage.Followings
                            },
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

                        MainTab.SETTINGS -> BoundSettingsScreen(
                            accountTrack = playbackState.currentTrack,
                            app = app,
                            currentUser = currentUser,
                            isDeepSeekConfigured = isDeepSeekConfigured,
                            deepSeekModelLabel = deepSeekModelDisplayLabel,
                            eqEnabled = playbackState.eqEnabled,
                            eqPreset = playbackState.eqPreset,
                            sleepTimerRemainingSec = playbackState.sleepTimerRemainingSec,
                            offlineSizeBytes = totalCachedMusicBytes,
                            offlineCount = cachedMusicTracks.size,
                            streamCacheBytes = streamCacheStats.totalBytes,
                            streamCacheCount = streamCacheStats.trackCount,
                            historyCount = history.size,
                            aiTasteSummary = aiTasteSummary,
                            isAiCurating = isAiCurating,
                            reserveCacheBytes = reserveInventory.estimatedStorageBytes,
                            reserveCacheSummary = reserveCacheSummaryText,
                            feedSourceStatuses = feedSourceStatuses,
                            openFeedSourceManagerInitially = openFeedSourceManagerOnSettings,
                            currentVersionDisplay = currentVersionDisplay,
                            updateAvailableVersion = latestDiscoveredUpdate?.versionName,
                            bottomContentPadding = bottomBarClearance,
                            onOpenThemeSwitcher = { showThemeSwitcher = true },
                            onPreviewSplash = onRequestPreviewSplash,
                            onOpenDeepSeekConfig = { showDeepSeekConfig = true },
                            onOpenEqualizer = { showEqualizer = true },
                            onOpenSleepTimer = { showSleepTimer = true },
                            onOpenOffline = { subPage = SubPage.Offline },
                            onRebuildTasteProfile = { runHomeAiCuration(selectedHomeMood, userTriggered = true) },
                            onOpenQrLogin = { showQrLogin = true },
                            onLogout = { performBiliLogout() },
                            onRefreshReserveStats = { refreshReserveInventoryStats() },
                            onRefreshFeedSourceStatuses = { refreshFeedSourceStatuses() },
                            onReloadUnifiedFeed = { loadUnifiedFeed(topic = articleTopic, forceRefresh = false, clearCurrent = true) },
                            onOpenBuiltInBrowser = {
                                subPage = SubPage.Browser(
                                    request = com.bilipure.music.core.browser.BrowserLaunchRequest(sourceTag = "settings"),
                                    returnTo = null,
                                )
                            },
                            onOpenAiCollection = {
                                subPage = SubPage.AiCollection(returnTo = null)
                            },
                            onOpenFeatureIntro = { showFeatureOnboardingReplay = true },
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
            if (subPage != null && subPage != SubPage.Settings && subPage !is SubPage.AiCollection && subPage != SubPage.BiliMessageCenter && subPage != SubPage.DeepSeekChat && subPage != SubPage.Search && subPage !is SubPage.ArticleSearch && subPage !is SubPage.ArticleReader && subPage != SubPage.LittleTv && subPage != SubPage.AlgorithmCard && subPage !is SubPage.VerticalVideoFeed && subPage != SubPage.YouTubeWebChannel && subPage != SubPage.TwitchWebChannel && subPage != SubPage.LittleTvSearch && subPage != SubPage.LiveSearch && subPage != SubPage.Novel && subPage != SubPage.MyBiliProfile && subPage != SubPage.MikuProfile && subPage !is SubPage.LittleTvPlayer && subPage !is SubPage.LivePlayer && subPage !is SubPage.Browser && subPage !is SubPage.ZhihuWebReader && playbackState.currentTrack != null) {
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

        // Scrim + Interactive Physics-Driven Full-Screen Now Playing Sheet (GPU-only reads!)
        val curTrack = playbackState.currentTrack
        if (isNowPlayingLayerVisible && curTrack != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val p = sheetProgress.value.coerceIn(0f, 1f)
                        drawRect(Color.Black.copy(alpha = 0.45f * p))
                    },
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = sheetProgress.value.coerceIn(0f, 1f)
                        translationY = (1f - p) * rootHeightPx
                        if (p < 0.995f && !effectiveReducedMotion) {
                            clip = true
                            val corner = (28f * (1f - p)).dp
                            shape = RoundedCornerShape(topStart = corner, topEnd = corner)
                        }
                    },
            ) {
                NowPlayingScreen(
                    state = playbackState,
                    positionFlow = app.playerController.playbackPositionMs,
                    playerStyle = playerStyle,
                    sakuraEnabled = sakuraEnabled,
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
                    onToggleFavorite = { toggleFavoriteWithLearning(curTrack) },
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
                    onResetLyricOffset = { app.playerController.resetLyricOffset() },
                    onCalibrateLyricToLine = { idx ->
                        app.playerController.calibrateLyricToLine(idx)
                        Toast.makeText(context, tr(language, "已校准至当前演唱句", "Calibrated to current line"), Toast.LENGTH_SHORT).show()
                    },
                    onResetLyricsToAutoMatch = { app.playerController.resetLyricsToAutoMatch() },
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
                builtInPreset = activeBuiltInSplashPreset,
                customImagePath = splashCustomImagePath,
                customSlogan = splashCustomSlogan,
                showLogoOnCustom = splashShowLogo,
                showSlogan = splashShowSlogan,
                hapticEnabled = splashHapticEnabled,
                onFinished = onSplashFinished,
            )
        } else if (!hasSeenFeatureOnboarding || showFeatureOnboardingReplay) {
            com.bilipure.music.ui.screens.MikuOnboardingScreen(
                isReplay = showFeatureOnboardingReplay && hasSeenFeatureOnboarding,
                onFinish = {
                    if (!hasSeenFeatureOnboarding) {
                        app.preferences.setHasSeenFeatureOnboarding(true)
                    }
                    showFeatureOnboardingReplay = false
                },
            )
        }
    }
    } // End LocalReducedMotion CompositionLocalProvider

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
            sakuraEnabled = sakuraEnabled.takeIf { showNowPlaying && playerStyle == com.bilipure.music.domain.model.PlayerStyle.PURE_WHITE_CARD },
            onToggleSakura = app.preferences::setSakuraEnabled,
            onDismiss = { actionSheetTrack = null },
            onPlayNext = {
                app.playerController.addToPlayNext(track)
                Toast.makeText(context, "已加入下一首播放", Toast.LENGTH_SHORT).show()
            },
            onToggleFavorite = { toggleFavoriteWithLearning(track) },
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
                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { app.musicBehaviorTracker.recordBehavior(track, MusicBehaviorType.ADD_TO_PLAYLIST) }
                }
                Toast.makeText(context, "已添加到「${pl.name}」", Toast.LENGTH_SHORT).show()
            },
            onCreatePlaylist = { name ->
                scope.launch {
                    app.libraryRepository.createPlaylist(name, initialTracks = listOf(track))
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { app.musicBehaviorTracker.recordBehavior(track, MusicBehaviorType.ADD_TO_PLAYLIST) }
                    }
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
        val loudnessNormEnabled by app.preferences.loudnessNormalizationEnabled.collectAsState()
        val crossfadeSeconds by app.preferences.crossfadeSeconds.collectAsState()
        EqualizerSheet(
            enabled = playbackState.eqEnabled,
            activePreset = playbackState.eqPreset,
            bands = playbackState.eqBands,
            loudnessNormEnabled = loudnessNormEnabled,
            crossfadeSeconds = crossfadeSeconds,
            onDismiss = { showEqualizer = false },
            onToggleEnabled = { app.playerController.setEqEnabled(it) },
            onSelectPreset = { app.playerController.selectEqPreset(it) },
            onBandChange = { idx, mb -> app.playerController.setEqBandLevel(idx, mb) },
            onToggleLoudnessNorm = { app.playerController.setLoudnessNormalizationEnabled(it) },
            onSelectCrossfadeSeconds = { app.playerController.setCrossfadeSeconds(it) },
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
            loadProviderApiKey = { slot -> app.preferences.getAiProviderApiKey(slot) },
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
            aiMusicService = app.aiMusicService,
            videoTitle = targetTrack.title,
            videoAuthor = targetTrack.artist,
            videoDurationSec = targetTrack.durationSec,
            isDeepSeekConfigured = isDeepSeekConfigured,
            onOpenDeepSeekConfig = { showDeepSeekConfig = true },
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
                        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            runCatching { app.musicBehaviorTracker.recordBehavior(targetTrack, MusicBehaviorType.MANUAL_DOWNLOAD) }
                        }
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

    if (showLocalFeedBookmarksSheet) {
        LocalFeedBookmarksSheet(
            feedAggregator = app.feedAggregator,
            onOpenItem = { bm ->
                if (bm.platform == FeedPlatform.ZHIHU && bm.originalUrl.isNotBlank()) {
                    when (zhihuReadingMode) {
                        com.bilipure.music.core.feed.zhihu.ZhihuReadingMode.NATIVE_FIRST ->
                            subPage = SubPage.ExternalFeedReader(bm)
                        com.bilipure.music.core.feed.zhihu.ZhihuReadingMode.IN_APP_WEB_FIRST ->
                            subPage = SubPage.Browser(
                                request = BrowserLaunchRequest(
                                    initialUrl = bm.originalUrl,
                                    titleHint = bm.title,
                                    openDirectlyWithoutHome = true,
                                    sourceTag = "zhihu_bookmark",
                                ),
                            )
                        com.bilipure.music.core.feed.zhihu.ZhihuReadingMode.EXTERNAL_BROWSER ->
                            openExternalUrlInCustomTab(context, bm.originalUrl)
                        com.bilipure.music.core.feed.zhihu.ZhihuReadingMode.ZHIHU_APP ->
                            openZhihuUrlPreferringApp(context, bm.originalUrl)
                    }
                } else {
                    subPage = SubPage.ExternalFeedReader(bm)
                }
            },
            onBookmarkToggled = { bm -> toggleUnifiedFeedBookmark(bm) },
            onDismiss = { showLocalFeedBookmarksSheet = false },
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

    AppUpdateDialogHost(
        state = updateUiState,
        onSelectVariant = { variant -> app.appUpdateManager.selectDialogVariant(variant) },
        onSelectSource = { source -> app.appUpdateManager.selectDialogSource(source) },
        onIgnoreVersion = { code -> app.appUpdateManager.ignoreVersion(code) },
        onStartDownload = { info, variant, source ->
            app.appUpdateManager.startDownloadAndInstall(info, variant, source)
        },
        onCancelDownload = { app.appUpdateManager.cancelDownload() },
        onRetryManualCheck = { app.appUpdateManager.checkForUpdateManually() },
        onOpenPermissionSettings = { app.appUpdateManager.openInstallPermissionSettings(context) },
        onLaunchInstall = { apkFile, info, variant ->
            app.appUpdateManager.launchSystemInstaller(context, apkFile, info, variant)
        },
        onOpenReleasesPage = { url -> app.appUpdateManager.openReleasesPage(context, url) },
        onDismiss = { app.appUpdateManager.dismissDialog() },
    )

    KazumiCompanionSheet(
        manager = app.kazumiCompanionManager,
    )
}

/**
 * HyperOS/Android-15 immune companion app launcher (identical to KazumiCompanionManager):
 * - First attempts `getLaunchIntentForPackage(pkg)`
 * - Falls back to direct explicit `ComponentName(pkg, activityClass)` launch so OEM package-query
 *   restrictions never block launching an already-installed companion app.
 */
private fun launchCompanionAppOrNull(
    context: Context,
    candidates: List<Pair<String, String>>,
): Boolean {
    for ((pkg, activityClass) in candidates) {
        val launchIntent = runCatching { context.packageManager.getLaunchIntentForPackage(pkg) }.getOrNull()
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = runCatching { context.startActivity(launchIntent) }.isSuccess
            if (ok) return true
        }
        val explicitIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = android.content.ComponentName(pkg, activityClass)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val okExplicit = runCatching { context.startActivity(explicitIntent) }.isSuccess
        if (okExplicit) return true
    }
    return false
}

/**
 * Non-inline zero-transition route container that keeps [BiliPureRootShell] bytecode split cleanly
 * while disabling the monotonous global screen-switching animation engine.
 */
@Composable
private fun InstantNavContainer(
    target: Any,
    modifier: Modifier = Modifier,
    content: @Composable (Any) -> Unit,
) {
    Box(modifier = modifier) {
        content(target)
    }
}
