package com.bilipure.music

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.bilipure.music.core.ai.BiliAiMusicService
import com.bilipure.music.core.ai.DeepSeekClient
import com.bilipure.music.core.ai.ExternalMusicAuthService
import com.bilipure.music.core.ai.ExternalPlaylistImporter
import com.bilipure.music.core.ai.PlaylistMatchStore
import com.bilipure.music.core.feed.BiliCreatorPool
import com.bilipure.music.core.feed.FeedAggregator
import com.bilipure.music.core.feed.FeedPlatform
import com.bilipure.music.core.feed.FeedSourceHealthManager
import com.bilipure.music.core.feed.RssHubSourceManager
import com.bilipure.music.core.feed.SqliteFeedStore
import com.bilipure.music.core.feed.providers.BangumiFeedProvider
import com.bilipure.music.core.feed.providers.BilibiliFeedProvider
import com.bilipure.music.core.feed.providers.ChuappFeedProvider
import com.bilipure.music.core.feed.providers.GcoresFeedProvider
import com.bilipure.music.core.feed.providers.ITHomeFeedProvider
import com.bilipure.music.core.feed.providers.IfanrFeedProvider
import com.bilipure.music.core.feed.providers.V2exFeedProvider
import com.bilipure.music.core.feed.providers.ZhihuFeedProvider
import com.bilipure.music.core.ebook.EbookAiAssistant
import com.bilipure.music.core.ebook.EbookLibraryDatabase
import com.bilipure.music.core.ebook.EbookRepository
import com.bilipure.music.core.ebook.EbookSourceManager
import com.bilipure.music.core.kazumi.KazumiCompanionManager
import com.bilipure.music.core.live.LiveRepository
import com.bilipure.music.core.live.SqliteLiveLocalStore
import com.bilipure.music.core.live.bilibili.BiliLiveProvider
import com.bilipure.music.core.novel.NovelAiAssistant
import com.bilipure.music.core.novel.NovelDatabase
import com.bilipure.music.core.novel.NovelHttpClient
import com.bilipure.music.core.novel.NovelRepository
import com.bilipure.music.core.novel.NovelSourceManager
import com.bilipure.music.core.lyrics.LyricsRepository
import com.bilipure.music.core.music.DailyRecommendationEngine
import com.bilipure.music.core.music.FileZoneHistoryStore
import com.bilipure.music.core.music.HeartbeatRecommendationEngine
import com.bilipure.music.core.music.HomeMusicRecommendationEngine
import com.bilipure.music.core.music.MusicBehaviorTracker
import com.bilipure.music.core.music.MusicClassificationEngine
import com.bilipure.music.core.music.MusicCandidate
import com.bilipure.music.core.music.MusicCandidateRanker
import com.bilipure.music.core.music.MusicQualityFilter
import com.bilipure.music.core.music.MusicSimilarityEngine
import com.bilipure.music.core.music.MusicTasteProfileManager
import com.bilipure.music.core.music.MusicZone
import com.bilipure.music.core.music.MusicZonePoolManager
import com.bilipure.music.core.music.ZoneCandidateFetcher
import com.bilipure.music.core.music.PrefsMusicExposureStore
import com.bilipure.music.core.music.SqliteDailyRecommendationStore
import com.bilipure.music.core.music.SqliteMusicBehaviorStore
import com.bilipure.music.core.music.SqliteMusicTasteProfileStore
import com.bilipure.music.core.preload.AndroidPreloadEnvironmentProvider
import com.bilipure.music.core.preload.ContentReserveConfig
import com.bilipure.music.core.preload.ContentReserveManager
import com.bilipure.music.core.preload.PreloadScheduler
import com.bilipure.music.core.preload.ReserveRefillExecutor
import com.bilipure.music.core.preload.ReserveWorkScheduler
import com.bilipure.music.core.preload.SqliteContentReserveStore
import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.BiliArticleItem
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.LittleTvTab
import com.bilipure.music.domain.model.Track
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.network.BiliCookieJar
import com.bilipure.music.core.network.BiliHttpClient
import com.bilipure.music.core.network.BiliPassportService
import com.bilipure.music.core.network.NetworkMonitor
import com.bilipure.music.core.recommend.RecommendationEngine
import com.bilipure.music.core.recommend.SqliteRecommendationStore
import com.bilipure.music.core.recommendation.RecommendationProfileStore
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.core.storage.BiliPureDatabase
import com.bilipure.music.core.storage.LibraryRepository
import com.bilipure.music.core.update.AppUpdateManager
import com.bilipure.music.player.LocalAudioDownloader
import com.bilipure.music.player.OfflineCacheManager
import com.bilipure.music.player.PlayerController
import com.bilipure.music.player.StreamCacheManager
import com.bilipure.music.roam.RoamEngine
import com.bilipure.music.ui.screens.MikuSession
import com.bilipure.music.ui.screens.toCloudTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Single composition root for long-lived services (modeled after BiliMusic's app_providers.dart).
 */
class BiliPureApp : Application(), ImageLoaderFactory {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var preferences: AppPreferences
        private set
    lateinit var cookieJar: BiliCookieJar
        private set
    lateinit var httpClient: BiliHttpClient
        private set
    lateinit var networkMonitor: NetworkMonitor
        private set
    lateinit var biliApi: BiliApiService
        private set
    lateinit var passportService: BiliPassportService
        private set
    lateinit var database: BiliPureDatabase
        private set
    lateinit var libraryRepository: LibraryRepository
        private set
    lateinit var lyricsRepository: LyricsRepository
        private set
    lateinit var roamEngine: RoamEngine
        private set
    lateinit var deepSeekClient: DeepSeekClient
        private set
    // Deferred non-first-screen services for faster cold start
    val externalPlaylistImporter: ExternalPlaylistImporter by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        ExternalPlaylistImporter(httpClient)
    }
    val externalMusicAuthService: ExternalMusicAuthService by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        ExternalMusicAuthService(httpClient, preferences)
    }
    val playlistMatchStore: PlaylistMatchStore by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        PlaylistMatchStore(
            importer = externalPlaylistImporter,
            authService = externalMusicAuthService,
            aiService = aiMusicService,
            libraryRepository = libraryRepository,
        )
    }
    val localAudioDownloader: LocalAudioDownloader by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        LocalAudioDownloader(this, httpClient, biliApi)
    }
    val appUpdateManager: AppUpdateManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        AppUpdateManager(this, preferences)
    }
    val kazumiCompanionManager: KazumiCompanionManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        KazumiCompanionManager(this)
    }
    val liveProvider: BiliLiveProvider by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        BiliLiveProvider(httpClient)
    }
    val liveRepository: LiveRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        LiveRepository(liveProvider, SqliteLiveLocalStore(database))
    }
    val douyinLiveProvider: com.bilipure.music.core.live.douyin.DouyinLiveProvider by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.bilipure.music.core.live.douyin.DouyinLiveProvider()
    }
    val douyinLiveRepository: LiveRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        LiveRepository(douyinLiveProvider, SqliteLiveLocalStore(database))
    }
    val huyaLiveProvider: com.bilipure.music.core.live.huya.HuyaLiveProvider by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.bilipure.music.core.live.huya.HuyaLiveProvider()
    }
    val huyaLiveRepository: LiveRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        LiveRepository(huyaLiveProvider, SqliteLiveLocalStore(database))
    }
    val douyuJsSigner: com.bilipure.music.core.live.douyu.DouyuJsSigner by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.bilipure.music.core.live.douyu.DouyuJsSigner(this)
    }
    val douyuLiveProvider: com.bilipure.music.core.live.douyu.DouyuLiveProvider by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.bilipure.music.core.live.douyu.DouyuLiveProvider(douyuJsSigner)
    }
    val douyuLiveRepository: LiveRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        LiveRepository(douyuLiveProvider, SqliteLiveLocalStore(database))
    }
    val acFunLiveProvider: com.bilipure.music.core.live.acfun.AcFunLiveProvider by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.bilipure.music.core.live.acfun.AcFunLiveProvider()
    }
    val acFunLiveRepository: LiveRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        LiveRepository(acFunLiveProvider, SqliteLiveLocalStore(database))
    }
    val youTubeLiveProvider: com.bilipure.music.core.live.youtube.YouTubeLiveProvider by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.bilipure.music.core.live.youtube.YouTubeLiveProvider()
    }
    val youTubeLiveRepository: LiveRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        LiveRepository(youTubeLiveProvider, SqliteLiveLocalStore(database))
    }
    fun liveRepositoryFor(platform: com.bilipure.music.core.live.LivePlatform): LiveRepository = when (platform) {
        com.bilipure.music.core.live.LivePlatform.BILIBILI -> liveRepository
        com.bilipure.music.core.live.LivePlatform.DOUYIN -> douyinLiveRepository
        com.bilipure.music.core.live.LivePlatform.HUYA -> huyaLiveRepository
        com.bilipure.music.core.live.LivePlatform.DOUYU -> douyuLiveRepository
        com.bilipure.music.core.live.LivePlatform.ACFUN -> acFunLiveRepository
        com.bilipure.music.core.live.LivePlatform.YOUTUBE -> youTubeLiveRepository
        com.bilipure.music.core.live.LivePlatform.TWITCH -> twitchLiveRepository
    }
    val twitchApiService: com.bilipure.music.core.live.twitch.TwitchApiService by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.bilipure.music.core.live.twitch.TwitchApiService(
            baseUrlProvider = { preferences.twitchWorkerBaseUrl.value },
        )
    }
    val twitchProvider: com.bilipure.music.core.live.twitch.TwitchProvider by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.bilipure.music.core.live.twitch.TwitchProvider(
            apiService = twitchApiService,
            deepSeekClient = deepSeekClient,
        )
    }
    val twitchLiveRepository: LiveRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        LiveRepository(twitchProvider, SqliteLiveLocalStore(database))
    }
    val twitchAuthManager: com.bilipure.music.core.live.twitch.TwitchAuthManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.bilipure.music.core.live.twitch.TwitchAuthManager(
            workerBaseUrlProvider = { preferences.twitchWorkerBaseUrl.value },
            storage = com.bilipure.music.core.live.twitch.AndroidKeystoreTwitchSessionStorage(this),
        ).also { it.ensureLoaded() }
    }
    val novelDatabase: NovelDatabase by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        NovelDatabase(this)
    }
    val novelHttpClient: NovelHttpClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        NovelHttpClient(httpClient.smartDns)
    }
    val novelSourceManager: NovelSourceManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        NovelSourceManager(novelDatabase, novelHttpClient)
    }
    val novelAiAssistant: NovelAiAssistant by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        NovelAiAssistant(deepSeekClient)
    }
    val novelRepository: NovelRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        NovelRepository(
            database = novelDatabase,
            http = novelHttpClient,
            sourceManager = novelSourceManager,
            aiAssistant = novelAiAssistant,
            configProvider = { preferences.novelReaderConfig.value },
        )
    }
    val ebookDatabase: EbookLibraryDatabase by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        EbookLibraryDatabase(this)
    }
    val ebookSourceManager: EbookSourceManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        EbookSourceManager(ebookDatabase)
    }
    val ebookAiAssistant: EbookAiAssistant by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        EbookAiAssistant(deepSeekClient)
    }
    val ebookRepository: EbookRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        EbookRepository(
            database = ebookDatabase,
            http = novelHttpClient,
            sourceManager = ebookSourceManager,
            novelRepository = novelRepository,
            aiAssistant = ebookAiAssistant,
        )
    }
    val browserManager: com.bilipure.music.core.browser.BrowserManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.bilipure.music.core.browser.BrowserManager(this, deepSeekClient)
    }
    val biliMessageService: com.bilipure.music.core.message.BiliMessageService by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.bilipure.music.core.message.BiliMessageService(httpClient)
    }
    val biliMessageController: com.bilipure.music.core.message.BiliMessageCenterController by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.bilipure.music.core.message.BiliMessageCenterController(
            dataSource = biliMessageService,
            isLoggedInProvider = { cookieJar.isLoggedIn() },
            ownerMidProvider = { cookieJar.dedeUserId() },
        )
    }
    val followedLiveRailController: com.bilipure.music.core.live.FollowedLiveRailController by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.bilipure.music.core.live.FollowedLiveRailController(
            repositoriesProvider = {
                linkedMapOf(
                    com.bilipure.music.core.live.LivePlatform.BILIBILI to liveRepository,
                    com.bilipure.music.core.live.LivePlatform.HUYA to huyaLiveRepository,
                    com.bilipure.music.core.live.LivePlatform.DOUYU to douyuLiveRepository,
                    com.bilipure.music.core.live.LivePlatform.ACFUN to acFunLiveRepository,
                    com.bilipure.music.core.live.LivePlatform.YOUTUBE to youTubeLiveRepository,
                    com.bilipure.music.core.live.LivePlatform.TWITCH to twitchLiveRepository,
                )
            },
            isBiliLoggedInProvider = { cookieJar.isLoggedIn() },
            biliOwnerMidProvider = { cookieJar.dedeUserId() },
            isInternationalAvailableProvider = { com.bilipure.music.core.network.NetworkRegionDetector.isInternationalAvailable.value },
            twitchAuthManagerProvider = { twitchAuthManager },
            pinnedKeysProvider = { preferences.pinnedLiveCapsuleKeys.value },
            onTogglePinKey = { key -> preferences.togglePinnedLiveCapsule(key) },
        )
    }
    lateinit var recommendationEngine: RecommendationEngine
        private set
    lateinit var aiMusicService: BiliAiMusicService
        private set
    lateinit var offlineCacheManager: OfflineCacheManager
        private set
    lateinit var streamCacheManager: StreamCacheManager
        private set
    lateinit var homeMusicEngine: HomeMusicRecommendationEngine
        private set
    lateinit var musicSimilarityEngine: MusicSimilarityEngine
        private set
    lateinit var musicTasteProfileManager: MusicTasteProfileManager
        private set
    lateinit var musicBehaviorTracker: MusicBehaviorTracker
        private set
    lateinit var heartbeatEngine: HeartbeatRecommendationEngine
        private set
    lateinit var dailyRecommendationEngine: DailyRecommendationEngine
        private set
    lateinit var musicZonePoolManager: MusicZonePoolManager
        private set
    lateinit var preloadScheduler: PreloadScheduler
        private set
    lateinit var contentReserveManager: ContentReserveManager
        private set
    lateinit var rssHubSourceManager: RssHubSourceManager
        private set
    lateinit var zhihuFeedProvider: ZhihuFeedProvider
        private set
    lateinit var feedAggregator: FeedAggregator
        private set
    lateinit var reserveWorkScheduler: ReserveWorkScheduler
        private set
    lateinit var playerController: PlayerController
        private set

    override fun onCreate() {
        super.onCreate()

        preferences = AppPreferences(this)
        cookieJar = BiliCookieJar(this)
        httpClient = BiliHttpClient(cookieJar)
        networkMonitor = NetworkMonitor(
            context = this,
            onNetworkChanged = { httpClient.onNetworkSwitch() },
            onVpnStateChanged = { httpClient.setVpnActive(it) },
        ).also { it.start() }
        biliApi = BiliApiService(httpClient)
        passportService = BiliPassportService(httpClient)
        database = BiliPureDatabase(this)
        BiliCreatorPool.ensureInitialized(this)
        com.bilipure.music.core.posts.TopicDiscoveryPool.ensureInitialized(this)
        libraryRepository = LibraryRepository(database)
        RecommendationProfileStore.onLocalConfigMutated = { ctx, configJson ->
            MikuSession.scheduleAlgorithmAutoSync(ctx, configJson)
        }
        libraryRepository.onFavoritesMutated = { favs ->
            MikuSession.scheduleHeartbeatAutoSync(this, favs.mapNotNull { it.toCloudTrack() })
        }
        lyricsRepository = LyricsRepository(this, httpClient)
        roamEngine = RoamEngine(biliApi, libraryRepository)
        deepSeekClient = DeepSeekClient(preferences)
        recommendationEngine = RecommendationEngine(SqliteRecommendationStore(database))
        aiMusicService = BiliAiMusicService(deepSeekClient, biliApi, recommendationEngine)
        offlineCacheManager = OfflineCacheManager(this, httpClient, biliApi, libraryRepository, preferences)
        streamCacheManager = StreamCacheManager(this, httpClient, preferences)
        val musicClassifier = MusicClassificationEngine()
        val musicQualityFilter = MusicQualityFilter(musicClassifier)
        musicSimilarityEngine = MusicSimilarityEngine(musicClassifier, musicQualityFilter)
        musicTasteProfileManager = MusicTasteProfileManager(
            classifier = musicClassifier,
            qualityFilter = musicQualityFilter,
            store = SqliteMusicTasteProfileStore(database),
            similarityEngine = musicSimilarityEngine,
        )
        musicBehaviorTracker = MusicBehaviorTracker(
            qualityFilter = musicQualityFilter,
            store = SqliteMusicBehaviorStore(database),
        )
        val musicRanker = MusicCandidateRanker(musicClassifier, musicQualityFilter, musicSimilarityEngine)
        heartbeatEngine = HeartbeatRecommendationEngine(
            classifier = musicClassifier,
            qualityFilter = musicQualityFilter,
            similarityEngine = musicSimilarityEngine,
            tasteProfileManager = musicTasteProfileManager,
            behaviorTracker = musicBehaviorTracker,
            ranker = musicRanker,
        )
        dailyRecommendationEngine = DailyRecommendationEngine(
            classifier = musicClassifier,
            qualityFilter = musicQualityFilter,
            tasteProfileManager = musicTasteProfileManager,
            behaviorTracker = musicBehaviorTracker,
            ranker = musicRanker,
            store = SqliteDailyRecommendationStore(database),
        )
        homeMusicEngine = HomeMusicRecommendationEngine(
            classifier = musicClassifier,
            exposureStore = PrefsMusicExposureStore(this),
        )
        musicZonePoolManager = MusicZonePoolManager(
            classifier = musicClassifier,
            qualityFilter = musicQualityFilter,
            similarityEngine = musicSimilarityEngine,
            historyStore = FileZoneHistoryStore(this),
            fetcher = ZoneCandidateFetcher { query, page ->
                if (biliApi.isRiskControlActive()) throw java.io.IOException("Search temporarily limited")
                biliApi.searchMusicCandidates(query, page)
            },
            backgroundScope = appScope,
        )
        aiMusicService.attachHeartbeatEngine(heartbeatEngine)
        val feedStore = SqliteFeedStore(database)
        val feedHealthManager = FeedSourceHealthManager(feedStore)
        rssHubSourceManager = RssHubSourceManager(
            baseClient = httpClient.externalClient,
            customBaseUrlProvider = { preferences.zhihuCustomRssHubUrl.value },
        )
        zhihuFeedProvider = ZhihuFeedProvider(
            officialApiClient = httpClient.externalClient,
            rssHubManager = rssHubSourceManager,
            detailCacheStore = com.bilipure.music.core.feed.zhihu.SqliteZhihuDetailCacheStore(database),
            accessSecretProvider = { preferences.zhihuAccessSecret.value },
            officialApiEnabledProvider = { preferences.zhihuOfficialApiEnabled.value },
            hotRssEnabledProvider = { preferences.zhihuHotEnabled.value },
            dailyRssEnabledProvider = { preferences.zhihuDailyEnabled.value },
        )
        feedAggregator = FeedAggregator(
            providersList = listOf(
                BilibiliFeedProvider(aiMusicService, biliApi),
                zhihuFeedProvider,
                GcoresFeedProvider(httpClient.externalClient),
                ChuappFeedProvider(httpClient.externalClient),
                ITHomeFeedProvider(httpClient.externalClient),
                IfanrFeedProvider(httpClient.externalClient),
                V2exFeedProvider(httpClient.externalClient),
                BangumiFeedProvider(httpClient.externalClient),
            ),
            store = feedStore,
            healthManager = feedHealthManager,
            recommendationEngine = recommendationEngine,
        )
        preloadScheduler = PreloadScheduler(
            envProvider = AndroidPreloadEnvironmentProvider(
                context = this,
                smartPreloadEnabled = { preferences.smartPreloadEnabled.value },
                backgroundPreloadEnabled = { preferences.backgroundPreloadEnabled.value },
                wifiOnlyForBackground = { preferences.preloadWifiOnly.value },
                pauseOnLowBattery = { preferences.preloadPauseOnLowBattery.value },
                isOnline = { networkMonitor.isOnline.value },
                isUnmetered = { networkMonitor.isUnmetered.value },
                isRiskCooldown = { httpClient.isInRiskCooldown() },
                riskCooldownRemainingMs = { httpClient.riskCooldownRemainingMs() },
            ),
            scope = appScope,
            onRateLimitDetected = { cooldownMs -> httpClient.tripRiskCooldown(cooldownMs) },
        )
        contentReserveManager = ContentReserveManager(
            store = SqliteContentReserveStore(database),
            scheduler = preloadScheduler,
            recommendationEngine = recommendationEngine,
            qualityFilter = musicQualityFilter,
            accountIdProvider = { cookieJar.dedeUserId() },
            extraCacheDir = cacheDir,
            onClearInMemoryReservoirs = {
                aiMusicService.invalidateColumnPrefetch(null)
                aiMusicService.invalidateVideoPrefetch(null)
                musicZonePoolManager.clearInMemoryReservoirs()
            },
        )
        contentReserveManager.attachRefillExecutor(
            object : ReserveRefillExecutor {
                override suspend fun fetchArticles(
                    topic: ArticleTopicTab,
                    page: Int,
                    dynamicOffset: String,
                ): Pair<List<BiliArticleItem>, String> {
                    val tasteHints = (libraryRepository.favorites.value + libraryRepository.history.value)
                        .map { it.artist.trim() }
                        .filter { it.length in 2..16 }
                        .distinct()
                        .take(5)
                    val seedMids = (libraryRepository.favorites.value + libraryRepository.history.value)
                        .map { it.artistMid }
                        .filter { it > 0L }
                        .distinct()
                        .take(8)
                    val res = aiMusicService.curateBiliArticles(
                        topic = topic,
                        tasteHints = tasteHints,
                        page = page,
                        feedbackProfile = preferences.articleFeedback.value,
                        seedDynamicMids = seedMids,
                        excludeIds = emptySet(),
                        activeFeedIds = emptySet(),
                        dynamicOffset = dynamicOffset,
                        targetCount = 24,
                        isAppend = false,
                        isBackgroundPrefetch = true,
                    )
                    return res.articles to res.nextDynamicOffset
                }

                override suspend fun fetchVideos(tab: LittleTvTab, page: Int): List<BiliVideoItem> {
                    val res = aiMusicService.curateLittleTvVideos(
                        tab = tab,
                        page = page,
                        excludeBvids = emptySet(),
                        activeBvids = emptySet(),
                        targetCount = 24,
                        isBackgroundPrefetch = true,
                    )
                    return res.videos
                }

                override suspend fun fetchMusicZone(zone: MusicZone): List<Track> {
                    val tasteSnap = musicTasteProfileManager.rebuildFromRedHeartPlaylist(libraryRepository.favorites.value)
                    val behaviorSnap = musicBehaviorTracker.buildSummary()
                    val res = musicZonePoolManager.loadOrRefreshZone(
                        zone = zone,
                        isRefresh = true,
                        tasteSnapshot = tasteSnap,
                        behaviorSummary = behaviorSnap,
                        targetCount = 40,
                        allowBackgroundRefill = false,
                    )
                    val pooled = musicZonePoolManager.snapshotQualifiedTracks(zone, limit = ContentReserveConfig.MUSIC_ZONE_TARGET)
                    return (res.tracks + pooled).distinctBy { it.bvid }
                }

                override suspend fun fetchDaily24Candidates(): List<Track> {
                    val favs = libraryRepository.favorites.value
                    val tasteSnap = musicTasteProfileManager.rebuildFromRedHeartPlaylist(favs)
                    val toplist = runCatching { biliApi.getOfficialMusicToplistCandidates() }.getOrDefault(emptyList())
                    val zoneRank = runCatching { biliApi.getMusicZoneRankingCandidates() }.getOrDefault(emptyList())
                    val artistPicks = tasteSnap.topArtists(2).flatMap { artist ->
                        runCatching { biliApi.searchMusicCandidates(artist, page = 1) }.getOrDefault(emptyList())
                    }
                    return (toplist + zoneRank + artistPicks)
                        .filter { musicQualityFilter.isQualifiedSingle(it, allowLongClassical = true) }
                        .map { it.track }
                        .distinctBy { it.bvid }
                        .take(ContentReserveConfig.DAILY24_TARGET)
                }

                override suspend fun fetchHeartbeatCandidates(allowAi: Boolean): List<Track> {
                    val favs = libraryRepository.favorites.value
                    return aiMusicService.recommendHeartbeatTracks(
                        redHeartTracks = favs,
                        currentTrack = playerController.state.value.currentTrack,
                        excludeBvids = favs.map { it.bvid }.toSet(),
                        desiredCount = 20,
                        allowAi = allowAi,
                    )
                }
            }
        )
        reserveWorkScheduler = ReserveWorkScheduler(this)
        playerController = PlayerController(
            context = this,
            api = biliApi,
            library = libraryRepository,
            lyricsRepo = lyricsRepository,
            roamEngine = roamEngine,
            aiService = aiMusicService,
            prefs = preferences,
            streamCache = streamCacheManager,
            heartbeatEngine = heartbeatEngine,
            behaviorTracker = musicBehaviorTracker,
            reserveManager = contentReserveManager,
        )

        // Register WorkManager periodic refill schedule at app startup (NEVER in onDestroy!)
        syncBackgroundPreloadWork()

        // Non-blocking background device bootstrap + SQLite recommendation & Red-Heart taste profile warm-up
        appScope.launch {
            launch {
                recommendationEngine.ensureInitialized(preferences.getSeenArticleIds())
            }
            launch {
                runCatching {
                    musicTasteProfileManager.rebuildFromRedHeartPlaylist(libraryRepository.favorites.value)
                }
            }
            launch {
                // Hydrate in-memory MusicZonePoolManager from persistent SQLite reserve so offline/cold-start refreshes are instant
                runCatching {
                    contentReserveManager.store.pruneExpired(System.currentTimeMillis())
                    for (zone in MusicZone.entries) {
                        val seeded = contentReserveManager.loadMusicZoneSeedTracks(zone, limit = ContentReserveConfig.MUSIC_ZONE_TARGET)
                        if (seeded.isNotEmpty()) {
                            musicZonePoolManager.ingestSharedCandidates(seeded.map { MusicCandidate(track = it) })
                        }
                    }
                }
            }
            httpClient.bootstrapDevice()
        }
    }

    fun syncBackgroundPreloadWork() {
        val smartEnabled = preferences.smartPreloadEnabled.value
        val bgEnabled = preferences.backgroundPreloadEnabled.value
        if (!smartEnabled) {
            preloadScheduler.cancelAllBackground("smart_preload_disabled")
        }
        reserveWorkScheduler.syncPeriodicSchedule(
            smartPreloadEnabled = smartEnabled,
            backgroundPreloadEnabled = bgEnabled,
            wifiOnly = preferences.preloadWifiOnly.value,
            pauseOnLowBattery = preferences.preloadPauseOnLowBattery.value,
            intervalHours = preferences.backgroundPreloadIntervalHours.value,
        )
    }

    fun onAppMovedToBackground() {
        appScope.launch {
            val lowStock = runCatching { contentReserveManager.hasNoticeableLowInventory() }.getOrDefault(false)
            reserveWorkScheduler.scheduleDelayedBackgroundCheck(
                smartPreloadEnabled = preferences.smartPreloadEnabled.value,
                backgroundPreloadEnabled = preferences.backgroundPreloadEnabled.value,
                wifiOnly = preferences.preloadWifiOnly.value,
                pauseOnLowBattery = preferences.preloadPauseOnLowBattery.value,
                hasLowInventory = lowStock,
            )
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (com.bilipure.music.core.browser.GeckoRuntimeHost.isInitialized) {
            com.bilipure.music.core.browser.GeckoRuntimeHost.notifyMemoryPressure(level)
            if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
                runCatching { browserManager.tabManager.hibernateBackgroundSessions() }
            }
        }
    }

    /**
     * Global tuned Coil ImageLoader:
     * - Backed by isolated `httpClient.imageClient` so heavy image grids never starve audio/video playback
     * - Memory cache capped at 20% of available heap + 128MB disk cache + hardware bitmaps enabled
     */
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient { httpClient.imageClient }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(192L * 1024L * 1024L)
                    .build()
            }
            .allowHardware(true)
            .respectCacheHeaders(false)
            .crossfade(false)
            .build()
    }
}
