package com.bilipure.music.core.live

import androidx.compose.ui.graphics.Color
import com.bilipure.music.core.live.twitch.TwitchFollowedChannel
import com.bilipure.music.core.message.BiliDmMessageItem
import com.bilipure.music.core.message.BiliDmSession
import com.bilipure.music.core.message.BiliMessageCenterController
import com.bilipure.music.core.message.BiliMessageDataSource
import com.bilipure.music.core.message.BiliMessageService
import com.bilipure.music.core.message.BiliMessageTab
import com.bilipure.music.core.message.BiliMessageUnreadSummary
import com.bilipure.music.core.message.BiliNotificationItem
import com.bilipure.music.core.message.BiliNotificationKind
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.ui.components.MikuBottomNavTab
import com.bilipure.music.ui.components.VideoSectionChromeState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

/**
 * Comprehensive regression test suite covering the X-style 4-Tab Bottom Nav, Scroll-Linked Chrome,
 * Cross-Platform Followed Live Capsules, and Bilibili Message & Notification Center.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class VideoSectionNavigationAndLiveRailTest {

    // =========================================================================
    // 1. X-Style 4-Tab Bottom Navigation & Scroll-Linked Chrome State Machine
    // =========================================================================

    @Test
    fun bottomNavHasExactlyFiveTabsWithCenteredAiAssistant() {
        assertEquals(
            listOf(
                MikuBottomNavTab.HOME,
                MikuBottomNavTab.VERTICAL_VIDEO,
                MikuBottomNavTab.AI_ASSISTANT,
                MikuBottomNavTab.POSTS,
                MikuBottomNavTab.MUSIC,
            ),
            MikuBottomNavTab.entries,
        )
    }

    @Test
    fun scrollChromeHidesOnDownwardScrollRecoversOnUpwardAndIgnoresHorizontalSwipe() {
        var nowMs = 10_000L
        val chrome = VideoSectionChromeState(
            hideThresholdPx = 84f,
            showThresholdPx = 48f,
            minToggleCooldownMs = 220L,
            clockMs = { nowMs },
        )
        assertTrue(chrome.isChromeVisible)

        // Horizontal swipe (live capsules / photo carousel) MUST NEVER hide chrome!
        assertTrue(chrome.onUserScrollDelta(dx = -200f, dy = -40f, isAtListTop = false))
        assertTrue(chrome.isChromeVisible)

        // Small downward jitter below threshold stays visible
        assertTrue(chrome.onUserScrollDelta(dx = 0f, dy = -30f, isAtListTop = false))
        assertTrue(chrome.isChromeVisible)

        // Crossing cumulative hide threshold hides smoothly
        assertFalse(chrome.onUserScrollDelta(dx = 0f, dy = -60f, isAtListTop = false))
        assertFalse(chrome.isChromeVisible)

        // Fast fling within cooldown must NOT flicker back visible immediately
        nowMs += 80L
        assertFalse(chrome.onUserScrollDelta(dx = 0f, dy = 120f, isAtListTop = false))
        assertFalse(chrome.isChromeVisible)

        // After cooldown, upward scroll above show threshold restores chrome
        nowMs += 200L
        assertTrue(chrome.onUserScrollDelta(dx = 0f, dy = 56f, isAtListTop = false))
        assertTrue(chrome.isChromeVisible)

        // Hiding again then reaching list top MUST force immediate full reveal
        nowMs += 300L
        assertFalse(chrome.onUserScrollDelta(dx = 0f, dy = -100f, isAtListTop = false))
        assertTrue(chrome.onUserScrollDelta(dx = 0f, dy = 0f, isAtListTop = true))
        assertTrue(chrome.isChromeVisible)
    }

    @Test
    fun scrollChromeIgnoresEventsWhenOverlayOrImeIsBlocking() {
        var nowMs = 20_000L
        val chrome = VideoSectionChromeState(hideThresholdPx = 60f, showThresholdPx = 40f, clockMs = { nowMs })
        assertTrue(chrome.onUserScrollDelta(dx = 0f, dy = -200f, isAtListTop = false, isOverlayBlocking = true))
        assertTrue(chrome.isChromeVisible)
    }

    // =========================================================================
    // 2. Platform Visual Styles (Exact Colors + Contrast)
    // =========================================================================

    @Test
    fun platformVisualStylesMatchExactBrandHexesAndReadableContrast() {
        val bili = LivePlatformVisualStyle.of(LivePlatform.BILIBILI)
        val huya = LivePlatformVisualStyle.of(LivePlatform.HUYA)
        val douyu = LivePlatformVisualStyle.of(LivePlatform.DOUYU)
        val acfun = LivePlatformVisualStyle.of(LivePlatform.ACFUN)
        val twitch = LivePlatformVisualStyle.of(LivePlatform.TWITCH)
        val yt = LivePlatformVisualStyle.of(LivePlatform.YOUTUBE)

        assertEquals(Color(0xFFFB7299), bili.brandColor)
        assertEquals(Color(0xFFFF8A00), huya.brandColor)
        assertEquals(Color(0xFFFFC928), douyu.brandColor)
        assertEquals(Color(0xFFFD4C5D), acfun.brandColor)
        assertEquals(Color(0xFF9146FF), twitch.brandColor)
        assertEquals(Color(0xFFFF0033), yt.brandColor)

        // Ensure all 4 primary CN platforms have distinct brand colors (never all unified purple)
        assertEquals(4, setOf(bili.brandHex, huya.brandHex, douyu.brandHex, acfun.brandHex).size)
        // Bright gold Douyu uses high-contrast dark text rather than white-on-yellow
        assertNotEquals(Color.White, douyu.textColor(isDark = true))
        assertNotEquals(douyu.gradientColors(isDark = true).first(), douyu.textColor(isDark = true))
    }

    // =========================================================================
    // 3. Cross-Platform Followed Live Aggregator & Rail Controller
    // =========================================================================

    @Test
    fun aggregatorFiltersNonLiveDedupsSameAnchorAndKeepsCrossPlatformSameNameDistinct() {
        val biliAccountLive = LiveRoom(
            platform = LivePlatform.BILIBILI,
            roomId = "10086",
            title = "B站直播中",
            coverUrl = "",
            anchorName = "小明",
            anchorAvatar = "https://avatar/bili.jpg",
            anchorUid = 555L,
            status = LiveRoomStatus.LIVE,
        )
        val biliOffline = LiveRoom(
            platform = LivePlatform.BILIBILI,
            roomId = "10087",
            title = "已下播",
            coverUrl = "",
            anchorName = "离线主播",
            anchorUid = 556L,
            status = LiveRoomStatus.OFFLINE,
        )
        val biliRound = LiveRoom(
            platform = LivePlatform.BILIBILI,
            roomId = "10088",
            title = "轮播回放",
            coverUrl = "",
            anchorName = "轮播主播",
            anchorUid = 557L,
            status = LiveRoomStatus.ROUND,
        )
        val localFollows = listOf(
            // Same B站 anchor as account live (should merge into 1 capsule!)
            LiveFollowedAnchor(
                globalId = "bilibili:10086",
                platform = LivePlatform.BILIBILI,
                anchorUid = 555L,
                roomId = "10086",
                anchorName = "小明",
                lastLiveStatus = LiveRoomStatus.LIVE,
                lastWatchedAtMs = 5_000L,
            ),
            // Different platform (虎牙) with SAME nickname "小明" -> MUST stay distinct!
            LiveFollowedAnchor(
                globalId = "huya:888999",
                platform = LivePlatform.HUYA,
                anchorUid = 999L,
                roomId = "888999",
                anchorName = "小明",
                lastLiveStatus = LiveRoomStatus.LIVE,
                lastWatchedAtMs = 9_000L,
            ),
            // Offline Douyu local follow -> MUST be excluded!
            LiveFollowedAnchor(
                globalId = "douyu:777",
                platform = LivePlatform.DOUYU,
                anchorUid = 777L,
                roomId = "777",
                anchorName = "未开播斗鱼",
                lastLiveStatus = LiveRoomStatus.OFFLINE,
            ),
            // Live AcFun local follow -> included
            LiveFollowedAnchor(
                globalId = "acfun:666",
                platform = LivePlatform.ACFUN,
                anchorUid = 666L,
                roomId = "666",
                anchorName = "A站主播",
                lastLiveStatus = LiveRoomStatus.LIVE,
                lastWatchedAtMs = 2_000L,
            ),
        )
        val twitchFollows = listOf(
            TwitchFollowedChannel(
                broadcasterId = "42",
                broadcasterLogin = "shroud",
                broadcasterName = "shroud",
                isLive = true,
                liveTitle = "FPS Live",
            ),
            TwitchFollowedChannel(
                broadcasterId = "43",
                broadcasterLogin = "offline_tw",
                broadcasterName = "OfflineTW",
                isLive = false,
            ),
        )

        val merged = FollowedLiveAggregator.mergeAndRank(
            accountLiveRooms = listOf(biliAccountLive, biliOffline, biliRound),
            localFollowedAnchors = localFollows,
            twitchFollowedChannels = twitchFollows,
            pinnedKeys = setOf("acfun:uid:666"),
        )

        // Expected: 4 live capsules (AcFun pinned first -> Huya watched 9000 -> Bili watched 5000 -> Twitch)
        assertEquals(4, merged.size)
        assertEquals(LivePlatform.ACFUN, merged[0].platform)
        assertTrue(merged[0].isPinned)
        assertEquals(LivePlatform.HUYA, merged[1].platform)
        assertEquals(LivePlatform.BILIBILI, merged[2].platform)
        assertTrue(merged[2].isFromPlatformAccount && merged[2].isFromLocalFollow)
        assertEquals("https://avatar/bili.jpg", merged[2].anchorAvatar)
        assertEquals(LivePlatform.TWITCH, merged[3].platform)
    }

    @Test
    fun aggregatorOrderIsStableRegardlessOfViewerCountFluctuations() {
        val r1 = LiveRoom(platform = LivePlatform.BILIBILI, roomId = "1", title = "A", coverUrl = "", anchorName = "A", anchorUid = 10L, popularity = 500L, status = LiveRoomStatus.LIVE)
        val r2 = LiveRoom(platform = LivePlatform.BILIBILI, roomId = "2", title = "B", coverUrl = "", anchorName = "B", anchorUid = 20L, popularity = 999_999L, status = LiveRoomStatus.LIVE)

        val order1 = FollowedLiveAggregator.mergeAndRank(listOf(r1, r2), emptyList()).map { it.dedupKey }
        val order2 = FollowedLiveAggregator.mergeAndRank(
            listOf(r1.copy(popularity = 5_000_000L), r2.copy(popularity = 10L)),
            emptyList(),
        ).map { it.dedupKey }
        assertEquals(order1, order2)
    }

    @Test
    fun aggregatorReturnsEmptyWhenNobodyIsLiveNeverFillsWithTrending() {
        val offlineOnly = listOf(
            LiveFollowedAnchor(globalId = "bilibili:1", platform = LivePlatform.BILIBILI, roomId = "1", anchorName = "Off", lastLiveStatus = LiveRoomStatus.OFFLINE),
        )
        val merged = FollowedLiveAggregator.mergeAndRank(emptyList(), offlineOnly)
        assertTrue(merged.isEmpty())
    }

    private class FakeLiveProvider(
        override val platform: LivePlatform,
        var followingRooms: List<LiveRoom> = emptyList(),
        var statusByRoomId: MutableMap<String, LiveRoomStatus> = mutableMapOf(),
        val followingCalls: AtomicInteger = AtomicInteger(0),
    ) : LiveProvider {
        override suspend fun getCategories(): List<LiveCategory> = emptyList()
        override suspend fun getRecommendedRooms(page: Int): LiveRoomPage = LiveRoomPage(emptyList(), false)
        override suspend fun getCategoryRooms(parentAreaId: String, areaId: String, page: Int): LiveRoomPage = LiveRoomPage(emptyList(), false)
        override suspend fun searchRoomsAndAnchors(keyword: String, page: Int): LiveSearchResult = LiveSearchResult(emptyList(), emptyList())
        override suspend fun searchAnchors(keyword: String, page: Int): Pair<List<LiveAnchor>, Boolean> = emptyList<LiveAnchor>() to false
        override suspend fun getRoomDetail(roomId: String): LiveRoomDetail = LiveRoomDetail(platform = platform, roomId = roomId, title = "")
        override suspend fun getPlayInfo(realRoomId: String, preferredQn: Int): LivePlayInfo = LivePlayInfo(realRoomId, LiveRoomStatus.OFFLINE, 0, emptyList(), emptyList())
        override suspend fun getLiveStatus(roomId: String): LiveRoomStatus = statusByRoomId[roomId] ?: LiveRoomStatus.OFFLINE
        override suspend fun getBatchLiveStatuses(roomIds: List<String>): Map<String, LiveRoomStatus> =
            roomIds.associateWith { statusByRoomId[it] ?: LiveRoomStatus.OFFLINE }
        override suspend fun getAccountFollowingLiveRooms(page: Int): LiveRoomPage {
            followingCalls.incrementAndGet()
            return LiveRoomPage(followingRooms, hasMore = false)
        }
        override fun createDanmakuClient(): LiveDanmakuClient = NoOpLiveDanmakuClient()
        override fun parseRoomIdFromInput(rawInput: String): String? = null
    }

    @Test
    fun liveRailControllerIsolatesAccountsRemovesEndedStreamsAndStopsWhenDisabled() = runBlocking {
        var loggedIn = true
        var ownerMid = 1001L
        var nowMs = 100_000L

        val biliProvider = FakeLiveProvider(
            platform = LivePlatform.BILIBILI,
            followingRooms = listOf(
                LiveRoom(platform = LivePlatform.BILIBILI, roomId = "2233", title = "A账号关注主播", coverUrl = "", anchorName = "主播A", anchorUid = 2233L, status = LiveRoomStatus.LIVE),
            ),
            statusByRoomId = mutableMapOf("2233" to LiveRoomStatus.LIVE),
        )
        val biliRepo = LiveRepository(provider = biliProvider, localStore = InMemoryLiveLocalStore(), clockMs = { nowMs })

        val controller = FollowedLiveRailController(
            repositoriesProvider = { mapOf(LivePlatform.BILIBILI to biliRepo) },
            isBiliLoggedInProvider = { loggedIn },
            biliOwnerMidProvider = { ownerMid },
            isInternationalAvailableProvider = { false },
            clockMs = { nowMs },
        )

        controller.refreshSyncForTest(force = true)
        assertEquals(1, controller.uiState.value.items.size)
        assertEquals("主播A", controller.uiState.value.items.first().anchorName)

        // Rapid non-forced call (e.g. Video <-> Posts switch) within MIN_REFRESH_GAP_MS does NOT duplicate network request!
        val callsBefore = biliProvider.followingCalls.get()
        nowMs += 2_000L
        controller.refreshSyncForTest(force = false)
        assertEquals(callsBefore, biliProvider.followingCalls.get())

        // Stale click check detects anchor went OFFLINE and removes it immediately!
        nowMs += 60_000L
        biliProvider.statusByRoomId["2233"] = LiveRoomStatus.OFFLINE
        val stillLive = controller.verifyStillLiveBeforeEnter(controller.uiState.value.items.first())
        assertFalse(stillLive)
        assertTrue(controller.uiState.value.items.isEmpty())

        // Reload for Account A, then switch to Account B -> A's private follows MUST vanish immediately!
        biliProvider.statusByRoomId["2233"] = LiveRoomStatus.LIVE
        controller.refreshSyncForTest(force = true)
        assertEquals(1, controller.uiState.value.items.size)

        ownerMid = 2002L
        biliProvider.followingRooms = emptyList()
        controller.onAccountStateChanged()
        assertTrue(controller.uiState.value.items.isEmpty())

        // Disabling feature stops polling & skips future refreshes
        val callsWhenDisabled = biliProvider.followingCalls.get()
        controller.setFeatureEnabled(false)
        controller.refreshSyncForTest(force = true)
        assertEquals(callsWhenDisabled, biliProvider.followingCalls.get())

        // AppPreferences toggle persists cleanly
        val prefs = AppPreferences(RuntimeEnvironment.getApplication())
        assertTrue(prefs.showFollowedLiveCapsules.value)
        prefs.setShowFollowedLiveCapsules(false)
        assertFalse(prefs.showFollowedLiveCapsules.value)
    }

    // =========================================================================
    // 4. Bilibili Message & Notification Center (Unread, Privacy, Isolation)
    // =========================================================================

    @Test
    fun unreadSummaryDeduplicatesFormats99PlusAndHidesWhenZero() {
        val zero = BiliMessageUnreadSummary()
        assertEquals(0, zero.totalUnread)
        assertNull(zero.badgeText())

        val normal = BiliMessageUnreadSummary(
            dmFollowUnread = 2,
            dmUnfollowUnread = 1,
            replyUnread = 4,
            atUnread = 1,
            likeUnread = 3,
            systemUnread = 1,
        )
        assertEquals(3, normal.dmUnread)
        assertEquals(12, normal.totalUnread)
        assertEquals("12", normal.badgeText())

        val overflow = BiliMessageUnreadSummary(dmFollowUnread = 40, replyUnread = 40, likeUnread = 30)
        assertEquals(110, overflow.totalUnread)
        assertEquals("99+", overflow.badgeText())
    }

    @Test
    fun dmContentPreviewSafelyParsesBiliMessageTypesWithoutRawJsonLeak() {
        assertEquals("你好世界" to "", BiliMessageService.parseDmContentPreview(1, """{"content":"你好世界"}"""))
        assertEquals("[图片]" to "https://i0.hdslb.com/test.jpg", BiliMessageService.parseDmContentPreview(2, """{"url":"//i0.hdslb.com/test.jpg"}"""))
        assertEquals("[已撤回一条消息]" to "", BiliMessageService.parseDmContentPreview(5, """{}"""))
        assertEquals("[分享] 测试视频" to "", BiliMessageService.parseDmContentPreview(7, """{"title":"测试视频"}"""))
        assertTrue(BiliMessageService.parseDmContentPreview(99, """{"foo":"bar"}""").first.contains("官方消息页"))
    }

    private class FakeBiliMessageDataSource : BiliMessageDataSource {
        var unreadByMid = mutableMapOf<Long, BiliMessageUnreadSummary>()
        var sessionsByMid = mutableMapOf<Long, List<BiliDmSession>>()
        var likesByMid = mutableMapOf<Long, List<BiliNotificationItem>>()
        var activeMidProvider: () -> Long = { 0L }
        var failNextTab = false
        var ackSucceeds = true
        val ackCalls = AtomicInteger(0)

        override suspend fun fetchUnreadSummary(): BiliMessageUnreadSummary =
            unreadByMid[activeMidProvider()] ?: BiliMessageUnreadSummary()

        override suspend fun fetchDmSessions(size: Int): List<BiliDmSession> {
            if (failNextTab) throw IllegalStateException("网络错误 503")
            return sessionsByMid[activeMidProvider()].orEmpty()
        }

        override suspend fun fetchSessionMessages(talkerId: Long, myMid: Long, size: Int): List<BiliDmMessageItem> =
            listOf(BiliDmMessageItem(1L, 10L, talkerId, 1, "真实私信内容", "", 1_750_000_000L, false))

        override suspend fun ackDmSession(talkerId: Long, sessionType: Int, ackSeqno: Long): Boolean {
            ackCalls.incrementAndGet()
            return ackSucceeds
        }

        override suspend fun fetchReplies(): List<BiliNotificationItem> = emptyList()
        override suspend fun fetchMentions(): List<BiliNotificationItem> = emptyList()
        override suspend fun fetchLikes(): List<BiliNotificationItem> {
            if (failNextTab) throw IllegalStateException("网络错误")
            return likesByMid[activeMidProvider()].orEmpty()
        }
        override suspend fun fetchSystemNotices(): List<BiliNotificationItem> = emptyList()
    }

    @Test
    fun messageControllerIsolatesAccountsNeverAutoMarksReadAndHandlesErrorsCleanly() = runBlocking {
        var loggedIn = false
        var ownerMid = 0L
        val ds = FakeBiliMessageDataSource().apply {
            activeMidProvider = { ownerMid }
            unreadByMid[101L] = BiliMessageUnreadSummary(dmFollowUnread = 2, likeUnread = 5)
            sessionsByMid[101L] = listOf(
                BiliDmSession(talkerId = 888L, talkerName = "UP主甲", lastMessagePreview = "嗨", unreadCount = 2, maxSeqno = 10L),
            )
            likesByMid[101L] = listOf(
                BiliNotificationItem(id = "like:1", kind = BiliNotificationKind.LIKE, senderName = "粉丝A", title = "赞了你的视频"),
            )
            unreadByMid[202L] = BiliMessageUnreadSummary(replyUnread = 1)
        }
        val controller = BiliMessageCenterController(
            dataSource = ds,
            isLoggedInProvider = { loggedIn },
            ownerMidProvider = { ownerMid },
        )

        // Logged out -> 0 unread, no sessions
        controller.refreshUnreadSyncForTest()
        assertFalse(controller.uiState.value.isLoggedIn)
        assertEquals(0, controller.uiState.value.unread.totalUnread)

        // Login Account 101 -> loads real unread & DM sessions WITHOUT auto-marking read!
        loggedIn = true
        ownerMid = 101L
        controller.refreshUnreadSyncForTest()
        controller.loadTabSyncForTest(BiliMessageTab.DIRECT_MESSAGES)
        assertEquals(7, controller.uiState.value.unread.totalUnread)
        assertEquals(1, controller.uiState.value.dmSessions.size)
        assertEquals(0, ds.ackCalls.get())

        // Switch to Account 202 -> Account 101's private DMs & unread MUST be wiped immediately (zero leak!)
        ownerMid = 202L
        controller.syncAccountScope()
        assertTrue(controller.uiState.value.dmSessions.isEmpty())
        assertEquals(0, controller.uiState.value.unread.totalUnread)

        // Error on Account 202 shows tabError and never leaks Account 101's data!
        ds.failNextTab = true
        controller.loadTabSyncForTest(BiliMessageTab.DIRECT_MESSAGES)
        assertTrue(controller.uiState.value.dmSessions.isEmpty())
        assertTrue(controller.uiState.value.tabError!!.contains("503"))
    }
}
