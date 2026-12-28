package com.bilipure.music.core.live

import com.bilipure.music.core.live.twitch.InMemoryTwitchSessionStorage
import com.bilipure.music.core.live.twitch.TwitchApiException
import com.bilipure.music.core.live.twitch.TwitchApiService
import com.bilipure.music.core.live.twitch.TwitchAudioPreference
import com.bilipure.music.core.live.twitch.TwitchAuthManager
import com.bilipure.music.core.live.twitch.TwitchAuthUrlValidator
import com.bilipure.music.core.live.twitch.TwitchCategoryMapper
import com.bilipure.music.core.live.twitch.TwitchChatClient
import com.bilipure.music.core.live.twitch.TwitchEmbedPlayState
import com.bilipure.music.core.live.twitch.TwitchEmbedStartMode
import com.bilipure.music.core.live.twitch.TwitchGameItem
import com.bilipure.music.core.live.twitch.TwitchLanguageFilter
import com.bilipure.music.core.live.twitch.TwitchPlaybackAdapter
import com.bilipure.music.core.live.twitch.TwitchPlayerDiagnostics
import com.bilipure.music.core.live.twitch.TwitchProvider
import com.bilipure.music.core.live.twitch.TwitchQualityPreference
import com.bilipure.music.core.live.twitch.TwitchRecoveryState
import com.bilipure.music.core.live.twitch.TwitchStartupTimings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TwitchLiveModuleTest {

    @Test
    fun playbackAdapter_selectsOfficialEmbedWithHttpsWorker_andFallsBackCleanly() {
        val embed = TwitchPlaybackAdapter.resolvePlaybackMode(
            channelLogin = "@Shroud",
            workerBaseUrl = "https://custom-twitch.example.org/",
            webViewSupportsEmbed = true,
        )
        assertTrue(embed is LivePlaybackMode.OfficialEmbed)
        embed as LivePlaybackMode.OfficialEmbed
        assertEquals("shroud", embed.channelLogin)
        assertEquals("https://custom-twitch.example.org/player?channel=shroud&autoplay=true&muted=true", embed.embedUrl)
        assertEquals("custom-twitch.example.org", embed.parentDomain)
        assertEquals("https://www.twitch.tv/shroud", embed.officialChannelUrl)

        // Manual click compatibility mode (Scheme A: autoplay=false, muted=false)
        val manualEmbed = TwitchPlaybackAdapter.resolvePlaybackMode(
            channelLogin = "shroud",
            workerBaseUrl = "",
            webViewSupportsEmbed = true,
            startMode = TwitchEmbedStartMode.MANUAL_CLICK,
        )
        assertTrue(manualEmbed is LivePlaybackMode.OfficialEmbed)
        assertEquals(
            "${TwitchApiService.DEFAULT_OFFICIAL_WORKER_URL}/player?channel=shroud&autoplay=false&muted=false",
            (manualEmbed as LivePlaybackMode.OfficialEmbed).embedUrl,
        )

        // Blank worker URL automatically uses built-in official HTTPS Worker URL -> OfficialEmbed!
        val defaultOfficial = TwitchPlaybackAdapter.resolvePlaybackMode(
            channelLogin = "shroud",
            workerBaseUrl = "",
            webViewSupportsEmbed = true,
        )
        assertTrue(defaultOfficial is LivePlaybackMode.OfficialEmbed)
        assertEquals(
            "${TwitchApiService.DEFAULT_OFFICIAL_WORKER_URL}/player?channel=shroud&autoplay=true&muted=true",
            (defaultOfficial as LivePlaybackMode.OfficialEmbed).embedUrl,
        )

        // Quality preference query parameter encoding (SMOOTH_FIRST / HD_FIRST vs AUTO)
        val smoothEmbed = TwitchPlaybackAdapter.resolvePlaybackMode(
            channelLogin = "shroud",
            qualityPreference = TwitchQualityPreference.SMOOTH_FIRST,
        ) as LivePlaybackMode.OfficialEmbed
        assertTrue(smoothEmbed.embedUrl.endsWith("&qpref=smooth"))

        val hdEmbed = TwitchPlaybackAdapter.resolvePlaybackMode(
            channelLogin = "shroud",
            qualityPreference = TwitchQualityPreference.HD_FIRST,
        ) as LivePlaybackMode.OfficialEmbed
        assertTrue(hdEmbed.embedUrl.endsWith("&qpref=hd"))

        val timingsSummary = TwitchStartupTimings(
            t0ClickMs = 1000L,
            t1PageAppearMs = 12L,
            t2WebViewReadyMs = 8L,
            t3PageLoadedMs = 950L,
            t4SdkReadyMs = 2100L,
            t6PlayingMs = 4200L,
            t7FirstStatsMs = 4350L,
            usedPrewarmedWebView = true,
        ).formatSummary()
        assertTrue(timingsSummary.contains("预热命中"))
        assertTrue(timingsSummary.contains("T2=8ms"))
        assertTrue(timingsSummary.contains("首帧T6=4200ms"))

        // Non-HTTPS or unsupported WebView falls back cleanly to OfficialWebPage — NEVER fakes an HLS URL!
        val fallbackHttp = TwitchPlaybackAdapter.resolvePlaybackMode(
            channelLogin = "shroud",
            workerBaseUrl = "http://insecure.example.com",
            webViewSupportsEmbed = true,
        )
        assertTrue(fallbackHttp is LivePlaybackMode.OfficialWebPage)
        assertEquals("https://m.twitch.tv/shroud", (fallbackHttp as LivePlaybackMode.OfficialWebPage).officialChannelUrl)

        val fallbackUnsupported = TwitchPlaybackAdapter.resolvePlaybackMode(
            channelLogin = "shroud",
            workerBaseUrl = "https://mikumiku-twitch-worker.mikumiku-live.workers.dev",
            webViewSupportsEmbed = false,
        )
        assertTrue(fallbackUnsupported is LivePlaybackMode.OfficialWebPage)
    }

    @Test
    fun playbackAdapter_parsesTwitchChannelLinksAndRejectsInvalidInput() {
        assertEquals("shroud", TwitchPlaybackAdapter.parseChannelLoginFromInput("https://www.twitch.tv/Shroud"))
        assertEquals("faker", TwitchPlaybackAdapter.parseChannelLoginFromInput("https://m.twitch.tv/Faker?sr=a"))
        assertEquals("ironmouse", TwitchPlaybackAdapter.parseChannelLoginFromInput("twitch.tv/ironmouse/about"))
        assertEquals("k4sen", TwitchPlaybackAdapter.parseChannelLoginFromInput("@k4sen"))
        assertNull(TwitchPlaybackAdapter.parseChannelLoginFromInput("Just Chatting"))
        assertNull(TwitchPlaybackAdapter.parseChannelLoginFromInput(""))
    }

    @Test
    fun categoryMapper_separatesGamesFromLifestyleAndFormatsArtworkTemplates() {
        val games = listOf(
            TwitchGameItem("509658", "Just Chatting", "https://static-cdn.jtvnw.net/ttv-boxart/509658-{width}x{height}.jpg"),
            TwitchGameItem("21779", "League of Legends", "https://static-cdn.jtvnw.net/ttv-boxart/21779-{width}x{height}.jpg"),
            TwitchGameItem("26936", "Music", "https://static-cdn.jtvnw.net/ttv-boxart/26936-{width}x{height}.jpg"),
        )
        val categories = TwitchCategoryMapper.toLiveCategories(games)
        assertEquals(2, categories.size)
        assertEquals("games", categories[0].id)
        assertEquals(listOf("21779"), categories[0].children.map { it.id })
        assertEquals("https://static-cdn.jtvnw.net/ttv-boxart/21779-216x288.jpg", categories[0].children[0].picUrl)

        assertEquals("lifestyle", categories[1].id)
        assertEquals(listOf("509658", "26936"), categories[1].children.map { it.id })
        assertEquals(
            "https://static-cdn.jtvnw.net/previews-ttv/live_user_shroud-640x360.jpg",
            TwitchCategoryMapper.resolveThumbnailUrl("https://static-cdn.jtvnw.net/previews-ttv/live_user_shroud-{width}x{height}.jpg"),
        )
    }

    @Test
    fun chatClient_parsesIrcV3PrivMsgTagsEmotesColorsAndTranslationDetection() {
        val line = "@badge-info=subscriber/12;badges=broadcaster/1,subscriber/12;color=#9146FF;display-name=MikuFan;emotes=25:0-4/1902:13-17;id=msg-42 :mikufan!mikufan@mikufan.tmi.twitch.tv PRIVMSG #shroud :Kappa hello! Keepo"
        val parsed = TwitchChatClient.parsePrivMsgLine(line)
        assertNotNull(parsed)
        parsed!!
        assertEquals("msg-42", parsed.id)
        assertEquals("MikuFan", parsed.userName)
        assertEquals("Kappa hello! Keepo", parsed.text)
        assertEquals(0xFF9146FF.toInt(), parsed.colorRgb)
        assertEquals(listOf("broadcaster", "subscriber"), parsed.badges)
        assertEquals(2, parsed.emotes.size)
        assertEquals("25", parsed.emotes[0].emoteId)
        assertEquals(0, parsed.emotes[0].startIndex)
        assertEquals(4, parsed.emotes[0].endIndex)
        assertEquals("https://static-cdn.jtvnw.net/emoticons/v2/25/default/dark/1.0", parsed.emotes[0].imageUrl)
        assertEquals("1902", parsed.emotes[1].emoteId)

        assertTrue(TwitchChatClient.needsChineseTranslation("Hello everyone, welcome to the stream!"))
        assertTrue(TwitchChatClient.needsChineseTranslation("こんばんは！今日も配信ありがとう"))
        assertTrue(TwitchChatClient.needsChineseTranslation("안녕하세요 오늘 방송 재밌어요"))
        assertFalse(TwitchChatClient.needsChineseTranslation("今天直播好精彩哈哈哈"))
        assertFalse(TwitchChatClient.needsChineseTranslation("GG"))
    }

    @Test
    fun providerAndApiService_parseWorkerResponsesLanguageFilterAndBatchStatus() = runBlocking {
        val requestedUrls = mutableListOf<String>()
        val api = TwitchApiService(
            baseUrlProvider = { "https://mikumiku-twitch.example.workers.dev" },
            httpGet = { url ->
                requestedUrls += url
                when {
                    url.contains("/api/twitch/streams") -> 200 to """
                        {
                          "data": [
                            {
                              "id": "9001",
                              "user_id": "101",
                              "user_login": "alpha_zh",
                              "user_name": "AlphaZH",
                              "game_id": "21779",
                              "game_name": "League of Legends",
                              "title": "Rank Climb Live",
                              "viewer_count": 4321,
                              "started_at": "2026-12-21T02:00:00Z",
                              "language": "zh",
                              "thumbnail_url": "https://static-cdn.jtvnw.net/previews-ttv/live_user_alpha_zh-{width}x{height}.jpg",
                              "tags": ["Chinese", "Ranked"]
                            },
                            {
                              "id": "9002",
                              "user_id": "102",
                              "user_login": "beta_en",
                              "user_name": "BetaEN",
                              "game_id": "509658",
                              "game_name": "Just Chatting",
                              "title": "Chill Music & Talk",
                              "viewer_count": 980,
                              "started_at": "2026-12-21T02:10:00Z",
                              "language": "en",
                              "thumbnail_url": "https://static-cdn.jtvnw.net/previews-ttv/live_user_beta_en-{width}x{height}.jpg",
                              "tags": ["English"]
                            }
                          ],
                          "pagination": { "cursor": "eyJiIjpudWxsfQ==" }
                        }
                    """.trimIndent()

                    url.contains("/api/twitch/status") -> 200 to """
                        {
                          "data": [
                            {
                              "user_login": "alpha_zh",
                              "is_live": true,
                              "title": "Rank Climb Live",
                              "game_name": "League of Legends",
                              "viewer_count": 4500
                            },
                            {
                              "user_login": "offline_streamer",
                              "is_live": false
                            }
                          ]
                        }
                    """.trimIndent()

                    url.contains("/api/twitch/users") -> 200 to """
                        {
                          "data": [
                            {
                              "id": "101",
                              "login": "alpha_zh",
                              "display_name": "AlphaZH",
                              "description": "Welcome to my Twitch channel!",
                              "profile_image_url": "https://static-cdn.jtvnw.net/jtv_user_pictures/alpha-profile.png"
                            }
                          ]
                        }
                    """.trimIndent()

                    url.contains("/api/twitch/channels") -> 200 to """
                        {
                          "data": [
                            {
                              "broadcaster_id": "101",
                              "broadcaster_login": "alpha_zh",
                              "broadcaster_name": "AlphaZH",
                              "game_id": "21779",
                              "game_name": "League of Legends",
                              "title": "Rank Climb Live",
                              "broadcaster_language": "zh"
                            }
                          ]
                        }
                    """.trimIndent()

                    else -> 404 to """{"error":"NOT_FOUND"}"""
                }
            },
        )
        val provider = TwitchProvider(api)

        provider.activeLanguageFilter = TwitchLanguageFilter.ZH
        val page = provider.getRecommendedRooms(page = 1)
        // Strict client-side language filter excludes beta_en and keeps only alpha_zh
        assertEquals(1, page.rooms.size)
        assertTrue(page.hasMore)
        assertEquals(LivePlatform.TWITCH, page.rooms[0].platform)
        assertEquals("alpha_zh", page.rooms[0].channelLogin)
        assertEquals(4321L, page.rooms[0].viewerCount)
        assertEquals("zh", page.rooms[0].language)
        assertTrue(requestedUrls.first().contains("language=zh"))

        val batchStatuses = provider.getBatchLiveStatuses(listOf("alpha_zh", "offline_streamer"))
        assertEquals(LiveRoomStatus.LIVE, batchStatuses["alpha_zh"])
        assertEquals(LiveRoomStatus.OFFLINE, batchStatuses["offline_streamer"])

        val detail = provider.getRoomDetail("alpha_zh")
        assertEquals(LivePlatform.TWITCH, detail.platform)
        assertEquals(LiveRoomStatus.LIVE, detail.status)
        assertEquals("AlphaZH", detail.anchorName)
        assertEquals("Welcome to my Twitch channel!", detail.description)
        assertEquals("https://www.twitch.tv/alpha_zh", detail.roomUrl)

        val playMode = provider.resolvePlaybackMode("alpha_zh")
        assertTrue(playMode is LivePlaybackMode.OfficialEmbed)
        val playInfo = provider.getPlayInfo("alpha_zh")
        assertTrue(playInfo.lines.isEmpty()) // NEVER invents fake HLS lines!
    }

    @Test
    fun apiService_defaultsToOfficialUrl_migratesLegacySubdomain_andPreservesCustomDomain() = runBlocking {
        val official = TwitchApiService.DEFAULT_OFFICIAL_WORKER_URL
        assertEquals("https://mikumiku-twitch-worker.mikumiku-live.workers.dev", official)
        assertEquals(official, TwitchApiService.resolveEffectiveWorkerUrl(""))
        assertEquals(official, TwitchApiService.resolveEffectiveWorkerUrl("   "))
        assertEquals(official, TwitchApiService.resolveEffectiveWorkerUrl("https://mikumiku-twitch-worker.old-subdomain.workers.dev/"))
        assertEquals(official, TwitchApiService.resolveEffectiveWorkerUrl("https://mikumiku-twitch-worker.mikumiku-live.workers.dev/"))
        assertEquals("https://custom-twitch.example.org", TwitchApiService.resolveEffectiveWorkerUrl("https://custom-twitch.example.org/"))
        assertEquals("https://my-gateway.myuser.workers.dev", TwitchApiService.resolveEffectiveWorkerUrl("https://my-gateway.myuser.workers.dev"))

        // Malformed custom URL throws SERVICE_NOT_CONFIGURED cleanly
        val badApi = TwitchApiService(baseUrlProvider = { "ftp://invalid-scheme" })
        assertFalse(badApi.isConfigured)
        var caught: TwitchApiException? = null
        try {
            badApi.getStreams()
        } catch (e: TwitchApiException) {
            caught = e
        }
        assertNotNull(caught)
        assertEquals("SERVICE_NOT_CONFIGURED", caught!!.errorCode)
    }

    @Test
    fun repository_isolatesBilibiliAndTwitchFollowsAndErrorsOnSharedStore() = runBlocking {
        val sharedStore = InMemoryLiveLocalStore()

        val fakeBiliProvider = object : LiveProvider {
            override val platform: LivePlatform = LivePlatform.BILIBILI
            override suspend fun getCategories(): List<LiveCategory> = emptyList()
            override suspend fun getRecommendedRooms(page: Int): LiveRoomPage =
                LiveRoomPage(
                    rooms = listOf(
                        LiveRoom(
                            platform = LivePlatform.BILIBILI,
                            roomId = "21496316",
                            title = "B站正常直播间",
                            coverUrl = "https://example.com/bili.jpg",
                            anchorName = "B站主播",
                            status = LiveRoomStatus.LIVE,
                        ),
                    ),
                    hasMore = false,
                    nextPage = page + 1,
                )
            override suspend fun getCategoryRooms(parentAreaId: String, areaId: String, page: Int): LiveRoomPage =
                LiveRoomPage(emptyList<LiveRoom>(), hasMore = false, nextPage = page + 1)
            override suspend fun searchRoomsAndAnchors(keyword: String, page: Int): LiveSearchResult =
                LiveSearchResult(rooms = emptyList(), anchors = emptyList())
            override suspend fun searchAnchors(keyword: String, page: Int): Pair<List<LiveAnchor>, Boolean> =
                emptyList<LiveAnchor>() to false
            override suspend fun getRoomDetail(roomId: String): LiveRoomDetail = error("unused")
            override suspend fun getPlayInfo(realRoomId: String, preferredQn: Int): LivePlayInfo = error("unused")
            override suspend fun getLiveStatus(roomId: String): LiveRoomStatus = LiveRoomStatus.LIVE
            override fun createDanmakuClient(): LiveDanmakuClient = object : LiveDanmakuClient {
                override val connectionState: StateFlow<LiveDanmakuConnectionState> = MutableStateFlow(LiveDanmakuConnectionState.IDLE)
                override val messages: Flow<LiveDanmakuMessage> = MutableSharedFlow()
                override fun start(auth: LiveDanmakuAuth) = Unit
                override fun stop() = Unit
            }
            override fun parseRoomIdFromInput(rawInput: String): String? = null
        }

        // Twitch worker fails with HTTP 503 — must NOT break Bilibili repository!
        val failingTwitchApi = TwitchApiService(
            baseUrlProvider = { "https://mikumiku-twitch.example.workers.dev" },
            httpGet = { _ -> 503 to """{"error":"TWITCH_CREDENTIALS_MISSING"}""" },
        )
        val biliRepo = LiveRepository(fakeBiliProvider, sharedStore)
        val twitchRepo = LiveRepository(TwitchProvider(failingTwitchApi), sharedStore)

        biliRepo.toggleLocalFollow(
            LiveRoomDetail(
                platform = LivePlatform.BILIBILI,
                roomId = "21496316",
                title = "B站直播",
                anchorName = "B站主播",
                status = LiveRoomStatus.LIVE,
            ),
        )
        twitchRepo.toggleLocalFollow(
            LiveRoomDetail(
                platform = LivePlatform.TWITCH,
                roomId = "shroud",
                title = "Twitch Stream",
                anchorName = "shroud",
                channelLogin = "shroud",
                status = LiveRoomStatus.LIVE,
            ),
        )

        // Each platform repository only sees its own follows & watch history!
        assertEquals(listOf("bilibili:21496316"), biliRepo.followedAnchors.value.map { it.globalId })
        assertEquals(listOf("twitch:shroud"), twitchRepo.followedAnchors.value.map { it.globalId })

        twitchRepo.recordWatchHistory(
            LiveRoomDetail(
                platform = LivePlatform.TWITCH,
                roomId = "shroud",
                title = "Twitch Stream",
                anchorName = "shroud",
                channelLogin = "shroud",
                status = LiveRoomStatus.LIVE,
            ),
        )
        assertEquals(listOf("twitch:shroud"), twitchRepo.watchHistory.value.map { it.globalId })
        assertTrue(biliRepo.watchHistory.value.isEmpty())

        // Twitch failure does not affect Bilibili recommended feed
        var twitchFailed = false
        try {
            twitchRepo.getRecommendedRooms(page = 1, forceRefresh = true)
        } catch (_: Throwable) {
            twitchFailed = true
        }
        assertTrue(twitchFailed)

        val biliRooms = biliRepo.getRecommendedRooms(page = 1, forceRefresh = true)
        assertEquals(1, biliRooms.rooms.size)
        assertEquals("21496316", biliRooms.rooms[0].roomId)
    }

    @Test
    fun authUrlValidator_allowsOnlyOfficialHttpsTwitchHosts() {
        assertTrue(TwitchAuthUrlValidator.isTrustedTwitchAuthUrl("https://id.twitch.tv/oauth2/authorize?client_id=abc"))
        assertTrue(TwitchAuthUrlValidator.isTrustedTwitchAuthUrl("https://www.twitch.tv/login"))
        assertTrue(TwitchAuthUrlValidator.isTrustedTwitchAuthUrl("https://passport.twitch.tv/authorize"))
        assertTrue(TwitchAuthUrlValidator.isTrustedTwitchAuthUrl("https://twitch.tv/shroud"))

        assertFalse(TwitchAuthUrlValidator.isTrustedTwitchAuthUrl("http://id.twitch.tv/oauth2/authorize"))
        assertFalse(TwitchAuthUrlValidator.isTrustedTwitchAuthUrl("https://evil-twitch.tv/login"))
        assertFalse(TwitchAuthUrlValidator.isTrustedTwitchAuthUrl("https://twitch.tv.attacker.com/login"))
        assertFalse(TwitchAuthUrlValidator.isTrustedTwitchAuthUrl("javascript:alert(1)"))
        assertFalse(TwitchAuthUrlValidator.isTrustedTwitchAuthUrl(""))
    }

    @Test
    fun audioPreferenceAndBalancedQuality_resolveUnmutedAndBalancedUrls() {
        assertFalse(TwitchAudioPreference.REMEMBER_LAST.resolveInitialMuted(lastMuted = false))
        assertTrue(TwitchAudioPreference.REMEMBER_LAST.resolveInitialMuted(lastMuted = true))
        assertFalse(TwitchAudioPreference.ALWAYS_UNMUTED.resolveInitialMuted(lastMuted = true))
        assertTrue(TwitchAudioPreference.ALWAYS_MUTED.resolveInitialMuted(lastMuted = false))

        val balancedUnmuted = TwitchPlaybackAdapter.resolvePlaybackMode(
            channelLogin = "shroud",
            startMode = TwitchEmbedStartMode.MUTED_AUTOPLAY,
            qualityPreference = TwitchQualityPreference.BALANCED,
            initialMuted = false,
        ) as LivePlaybackMode.OfficialEmbed
        assertTrue(balancedUnmuted.embedUrl.contains("&autoplay=true&muted=false&qpref=balanced"))
    }

    @Test
    fun twitchAuthManager_enforcesCsrfState_exchangesCode_syncsPaginatedFollows_refreshesAndSignsOut() = runBlocking {
        val storage = InMemoryTwitchSessionStorage()
        var fakeNow = 1_700_000_000_000L
        val calls = mutableListOf<String>()
        var refreshCalled = false
        var revokeCalled = false

        val authManager = TwitchAuthManager(
            workerBaseUrlProvider = { "https://mikumiku-twitch-worker.mikumiku-live.workers.dev" },
            storage = storage,
            clockMs = { fakeNow },
            httpCall = { method, url, headers, _ ->
                calls += "$method $url"
                when {
                    url.endsWith("/api/twitch/oauth/exchange") -> 200 to """
                        {
                          "access_token": "tok_initial_secret_12345",
                          "refresh_token": "ref_secret_99999",
                          "expires_in": 3600,
                          "scope": ["user:read:follows"],
                          "user": {
                            "id": "555",
                            "login": "miku_user",
                            "display_name": "MikuUser",
                            "profile_image_url": "https://static-cdn.jtvnw.net/u/555.png"
                          }
                        }
                    """.trimIndent()

                    url.endsWith("/api/twitch/oauth/refresh") -> {
                        refreshCalled = true
                        200 to """
                            {
                              "access_token": "tok_refreshed_67890",
                              "refresh_token": "ref_secret_new",
                              "expires_in": 7200
                            }
                        """.trimIndent()
                    }

                    url.endsWith("/api/twitch/oauth/revoke") -> {
                        revokeCalled = true
                        200 to """{"ok":true}"""
                    }

                    url.contains("/api/twitch/me/followed-channels") && !url.contains("after=p2") -> {
                        if (headers["Authorization"] == "Bearer tok_expired") {
                            401 to """{"error":"TWITCH_USER_UNAUTHORIZED"}"""
                        } else {
                            200 to """
                                {
                                  "data": [
                                    {"broadcaster_id": "10", "broadcaster_login": "offline_one", "broadcaster_name": "OfflineOne", "followed_at": "2026-01-01T00:00:00Z"},
                                    {"broadcaster_id": "20", "broadcaster_login": "live_star", "broadcaster_name": "LiveStar", "followed_at": "2026-02-01T00:00:00Z"}
                                  ],
                                  "pagination": {"cursor": "p2"}
                                }
                            """.trimIndent()
                        }
                    }

                    url.contains("/api/twitch/me/followed-channels") && url.contains("after=p2") -> 200 to """
                        {
                          "data": [
                            {"broadcaster_id": "20", "broadcaster_login": "live_star", "broadcaster_name": "LiveStar"},
                            {"broadcaster_id": "30", "broadcaster_login": "live_top", "broadcaster_name": "LiveTop"}
                          ],
                          "pagination": {}
                        }
                    """.trimIndent()

                    url.contains("/api/twitch/me/followed-streams") -> 200 to """
                        {
                          "data": [
                            {
                              "user_id": "20",
                              "user_login": "live_star",
                              "title": "Speedrun Live",
                              "game_id": "509658",
                              "game_name": "Just Chatting",
                              "viewer_count": 1200,
                              "language": "zh",
                              "thumbnail_url": "https://static-cdn.jtvnw.net/live_star-{width}x{height}.jpg",
                              "profile_image_url": "https://static-cdn.jtvnw.net/avatar_20.png"
                            },
                            {
                              "user_id": "30",
                              "user_login": "live_top",
                              "title": "Top Stream",
                              "game_id": "21779",
                              "game_name": "League of Legends",
                              "viewer_count": 9800,
                              "language": "en",
                              "thumbnail_url": "https://static-cdn.jtvnw.net/live_top-{width}x{height}.jpg",
                              "profile_image_url": "https://static-cdn.jtvnw.net/avatar_30.png"
                            }
                          ],
                          "pagination": {}
                        }
                    """.trimIndent()

                    url.contains("/api/twitch/users") -> 200 to """
                        {
                          "data": [
                            {"id": "10", "profile_image_url": "https://static-cdn.jtvnw.net/avatar_10.png"}
                          ]
                        }
                    """.trimIndent()

                    else -> 404 to """{"error":"NOT_FOUND"}"""
                }
            },
        )

        val startUrl = authManager.buildOAuthStartUrl(forceVerify = false)
        assertTrue(startUrl.startsWith("https://mikumiku-twitch-worker.mikumiku-live.workers.dev/api/twitch/oauth/start?state="))
        val generatedState = startUrl.substringAfter("state=").substringBefore("&")

        // Mismatched CSRF state MUST be rejected!
        val badResult = authManager.completeAuthorizationCode("valid_auth_code_123", "wrong_state_value")
        assertTrue(badResult.isFailure)
        assertNull(authManager.account.value)

        // Generate fresh state and complete valid exchange + paginated follow sync
        val startUrl2 = authManager.buildOAuthStartUrl(forceVerify = true)
        assertTrue(startUrl2.contains("force_verify=true"))
        val validState = startUrl2.substringAfter("state=").substringBefore("&")
        val okResult = authManager.completeAuthorizationCode("valid_auth_code_12345", validState)
        assertTrue(okResult.isSuccess)
        assertEquals("MikuUser", authManager.account.value?.displayName)

        // Verify deduplication by broadcasterId (id=20 appeared on both pages) + live-first viewer sort!
        val follows = authManager.followedChannels.value
        assertEquals(3, follows.size)
        assertEquals(listOf("30", "20", "10"), follows.map { it.broadcasterId })
        assertTrue(follows[0].isLive)
        assertTrue(follows[1].isLive)
        assertFalse(follows[2].isLive)
        assertEquals("https://static-cdn.jtvnw.net/avatar_10.png", follows[2].avatarUrl)

        // Fast-forward clock past token expiration -> sync triggers automatic refresh!
        fakeNow += 4_000_000L
        val resync = authManager.syncFollowedChannels()
        assertTrue(resync.isSuccess)
        assertTrue(refreshCalled)
        assertEquals("tok_refreshed_67890", storage.loadSession()?.accessToken)

        // Sign out revokes token and clears session + cached follows
        authManager.signOut()
        assertTrue(revokeCalled)
        assertNull(authManager.account.value)
        assertTrue(authManager.followedChannels.value.isEmpty())
        assertNull(storage.loadSession())
    }

    @Test
    fun diagnosticsReport_formatsAllMetricsAndContainsZeroSecrets() {
        val diag = TwitchPlayerDiagnostics(
            state = TwitchEmbedPlayState.PLAYING,
            recoveryState = TwitchRecoveryState.NORMAL,
            isMuted = false,
            viewportWidthPx = 1080,
            viewportHeightPx = 608,
            iframeWidthPx = 1080,
            iframeHeightPx = 608,
            workerPageVersion = 3,
            videoResolution = "1280x720",
            fps = 60,
            playbackRateKbps = 4200,
            bufferSizeSec = 3.6,
            skippedFrames = 2,
            codecs = "avc1,mp4a",
            stutterCount = 1,
            totalStutterMs = 2400L,
            autoSwitchCount = 1,
        )
        val timings = TwitchStartupTimings(t0ClickMs = 1000L, t6PlayingMs = 1850L, usedPrewarmedWebView = true)
        val report = diag.buildSanitizedReport("shroud", timings)
        assertTrue(report.contains("1280x720"))
        assertTrue(report.contains("60 FPS"))
        assertTrue(report.contains("4200 kbps"))
        assertTrue(report.contains("3.6s"))
        assertTrue(report.contains("1850ms"))
        assertTrue(report.contains("卡顿次数: 1"))
        assertTrue(report.contains("v3"))
        assertFalse(report.contains("Bearer"))
        assertFalse(report.contains("Cookie"))
        assertFalse(report.contains("client_secret"))
    }
}
