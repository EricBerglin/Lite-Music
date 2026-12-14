package com.bilipure.music

import android.app.Application
import com.bilipure.music.core.ai.BiliAiMusicService
import com.bilipure.music.core.ai.DeepSeekClient
import com.bilipure.music.core.ai.ExternalMusicAuthService
import com.bilipure.music.core.ai.ExternalPlaylistImporter
import com.bilipure.music.core.ai.PlaylistMatchStore
import com.bilipure.music.core.lyrics.LyricsRepository
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.network.BiliCookieJar
import com.bilipure.music.core.network.BiliHttpClient
import com.bilipure.music.core.network.BiliPassportService
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.core.storage.BiliPureDatabase
import com.bilipure.music.core.storage.LibraryRepository
import com.bilipure.music.player.LocalAudioDownloader
import com.bilipure.music.player.OfflineCacheManager
import com.bilipure.music.player.PlayerController
import com.bilipure.music.player.StreamCacheManager
import com.bilipure.music.roam.RoamEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Single composition root for long-lived services (modeled after BiliMusic's app_providers.dart).
 */
class BiliPureApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var preferences: AppPreferences
        private set
    lateinit var cookieJar: BiliCookieJar
        private set
    lateinit var httpClient: BiliHttpClient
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
    lateinit var externalPlaylistImporter: ExternalPlaylistImporter
        private set
    lateinit var externalMusicAuthService: ExternalMusicAuthService
        private set
    lateinit var aiMusicService: BiliAiMusicService
        private set
    lateinit var playlistMatchStore: PlaylistMatchStore
        private set
    lateinit var offlineCacheManager: OfflineCacheManager
        private set
    lateinit var streamCacheManager: StreamCacheManager
        private set
    lateinit var localAudioDownloader: LocalAudioDownloader
        private set
    lateinit var playerController: PlayerController
        private set

    override fun onCreate() {
        super.onCreate()

        preferences = AppPreferences(this)
        cookieJar = BiliCookieJar(this)
        httpClient = BiliHttpClient(cookieJar)
        biliApi = BiliApiService(httpClient)
        passportService = BiliPassportService(httpClient)
        database = BiliPureDatabase(this)
        libraryRepository = LibraryRepository(database)
        lyricsRepository = LyricsRepository(this, httpClient)
        roamEngine = RoamEngine(biliApi, libraryRepository)
        deepSeekClient = DeepSeekClient(preferences)
        externalPlaylistImporter = ExternalPlaylistImporter(httpClient)
        externalMusicAuthService = ExternalMusicAuthService(httpClient, preferences)
        aiMusicService = BiliAiMusicService(deepSeekClient, biliApi)
        playlistMatchStore = PlaylistMatchStore(
            importer = externalPlaylistImporter,
            authService = externalMusicAuthService,
            aiService = aiMusicService,
            libraryRepository = libraryRepository,
        )
        offlineCacheManager = OfflineCacheManager(this, httpClient, biliApi, libraryRepository, preferences)
        streamCacheManager = StreamCacheManager(this, httpClient, preferences)
        localAudioDownloader = LocalAudioDownloader(this, httpClient, biliApi)
        playerController = PlayerController(
            context = this,
            api = biliApi,
            library = libraryRepository,
            lyricsRepo = lyricsRepository,
            roamEngine = roamEngine,
            aiService = aiMusicService,
            prefs = preferences,
            streamCache = streamCacheManager,
        )

        // Non-blocking background device bootstrap (buvid3/buvid4 + bili_ticket + WBI keys)
        appScope.launch {
            httpClient.bootstrapDevice()
        }
    }
}
