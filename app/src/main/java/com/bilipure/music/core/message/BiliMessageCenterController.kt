package com.bilipure.music.core.message

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BiliMessageCenterUiState(
    val isLoggedIn: Boolean = false,
    val ownerMid: Long = 0L,
    val selectedTab: BiliMessageTab = BiliMessageTab.DIRECT_MESSAGES,
    val unread: BiliMessageUnreadSummary = BiliMessageUnreadSummary(),
    val dmSessions: List<BiliDmSession> = emptyList(),
    val replies: List<BiliNotificationItem> = emptyList(),
    val mentions: List<BiliNotificationItem> = emptyList(),
    val likes: List<BiliNotificationItem> = emptyList(),
    val systemNotices: List<BiliNotificationItem> = emptyList(),
    val activeDmSession: BiliDmSession? = null,
    val activeDmMessages: List<BiliDmMessageItem> = emptyList(),
    val isLoadingTab: Boolean = false,
    val isLoadingThread: Boolean = false,
    val tabError: String? = null,
    val threadError: String? = null,
)

/**
 * In-memory, strictly account-scoped state controller for the Bilibili Message & Notification Center.
 *
 * Security & privacy invariants:
 * - Strictly in-memory cache; ZERO disk dumps of DM bodies, ZERO logging of private content,
 *   ZERO AI recommendation usage.
 * - Immediately wipes all cached sessions, notifications, and unread counts when Bilibili logs out
 *   or switches to another MID, and bumps `accountGen` so stale responses from the previous account
 *   can NEVER leak into the new account!
 * - NEVER auto-marks all notifications as read just by opening the Message Center; DM read ack only
 *   fires when the user actually opens a specific conversation, and only updates local unread count
 *   after the server ack succeeds!
 */
class BiliMessageCenterController(
    private val dataSource: BiliMessageDataSource,
    private val isLoggedInProvider: () -> Boolean,
    private val ownerMidProvider: () -> Long,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _uiState = MutableStateFlow(BiliMessageCenterUiState())
    val uiState: StateFlow<BiliMessageCenterUiState> = _uiState.asStateFlow()

    @Volatile private var accountGen: Long = 0L
    @Volatile private var lastUnreadRefreshMs: Long = 0L
    private var unreadJob: Job? = null
    private var tabJob: Job? = null
    private var threadJob: Job? = null

    fun syncAccountScope(): Boolean {
        val loggedIn = isLoggedInProvider()
        val mid = if (loggedIn) ownerMidProvider() else 0L
        val cur = _uiState.value
        if (cur.isLoggedIn != loggedIn || cur.ownerMid != mid) {
            // Account changed or logged out -> wipe ALL private data immediately & invalidate in-flight jobs
            accountGen++
            unreadJob?.cancel()
            tabJob?.cancel()
            threadJob?.cancel()
            lastUnreadRefreshMs = 0L
            _uiState.value = BiliMessageCenterUiState(
                isLoggedIn = loggedIn,
                ownerMid = mid,
                selectedTab = cur.selectedTab,
            )
            return true
        }
        return false
    }

    fun refreshUnreadIfStale(force: Boolean = false) {
        syncAccountScope()
        val state = _uiState.value
        if (!state.isLoggedIn || state.ownerMid <= 0L) return
        val now = clockMs()
        if (!force && lastUnreadRefreshMs > 0L && (now - lastUnreadRefreshMs) < UNREAD_MIN_INTERVAL_MS) {
            return
        }
        val genAtStart = accountGen
        val midAtStart = state.ownerMid
        unreadJob?.cancel()
        unreadJob = scope.launch {
            refreshUnreadInternal(genAtStart, midAtStart)
        }
    }

    suspend fun refreshUnreadSyncForTest() {
        syncAccountScope()
        val state = _uiState.value
        if (!state.isLoggedIn || state.ownerMid <= 0L) return
        refreshUnreadInternal(accountGen, state.ownerMid)
    }

    private suspend fun refreshUnreadInternal(genAtStart: Long, midAtStart: Long) {
        try {
            val summary = dataSource.fetchUnreadSummary()
            if (genAtStart != accountGen || !isLoggedInProvider() || ownerMidProvider() != midAtStart) return
            lastUnreadRefreshMs = clockMs()
            _uiState.value = _uiState.value.copy(unread = summary)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Keep accurate previous state; never fabricate unread counts
        }
    }

    fun selectTab(tab: BiliMessageTab, forceRefresh: Boolean = false) {
        syncAccountScope()
        _uiState.value = _uiState.value.copy(
            selectedTab = tab,
            activeDmSession = null,
            activeDmMessages = emptyList(),
            threadError = null,
            tabError = null,
        )
        loadCurrentTab(forceRefresh = forceRefresh)
    }

    fun loadCurrentTab(forceRefresh: Boolean = false) {
        syncAccountScope()
        val state = _uiState.value
        if (!state.isLoggedIn || state.ownerMid <= 0L) return
        val tab = state.selectedTab
        if (!forceRefresh) {
            val alreadyHasData = when (tab) {
                BiliMessageTab.DIRECT_MESSAGES -> state.dmSessions.isNotEmpty()
                BiliMessageTab.REPLIES -> state.replies.isNotEmpty()
                BiliMessageTab.MENTIONS -> state.mentions.isNotEmpty()
                BiliMessageTab.LIKES_AND_FAVS -> state.likes.isNotEmpty()
                BiliMessageTab.SYSTEM -> state.systemNotices.isNotEmpty()
            }
            if (alreadyHasData) return
        }
        val genAtStart = accountGen
        val midAtStart = state.ownerMid
        tabJob?.cancel()
        tabJob = scope.launch {
            loadTabInternal(tab, genAtStart, midAtStart)
        }
    }

    suspend fun loadTabSyncForTest(tab: BiliMessageTab) {
        syncAccountScope()
        val state = _uiState.value
        _uiState.value = state.copy(selectedTab = tab, tabError = null)
        if (!state.isLoggedIn || state.ownerMid <= 0L) return
        loadTabInternal(tab, accountGen, state.ownerMid)
    }

    private suspend fun loadTabInternal(tab: BiliMessageTab, genAtStart: Long, midAtStart: Long) {
        _uiState.value = _uiState.value.copy(isLoadingTab = true, tabError = null)
        try {
            when (tab) {
                BiliMessageTab.DIRECT_MESSAGES -> {
                    val sessions = dataSource.fetchDmSessions(size = 30)
                    if (genAtStart != accountGen || ownerMidProvider() != midAtStart) return
                    _uiState.value = _uiState.value.copy(dmSessions = sessions, isLoadingTab = false, tabError = null)
                }
                BiliMessageTab.REPLIES -> {
                    val list = dataSource.fetchReplies()
                    if (genAtStart != accountGen || ownerMidProvider() != midAtStart) return
                    _uiState.value = _uiState.value.copy(replies = list, isLoadingTab = false, tabError = null)
                }
                BiliMessageTab.MENTIONS -> {
                    val list = dataSource.fetchMentions()
                    if (genAtStart != accountGen || ownerMidProvider() != midAtStart) return
                    _uiState.value = _uiState.value.copy(mentions = list, isLoadingTab = false, tabError = null)
                }
                BiliMessageTab.LIKES_AND_FAVS -> {
                    val list = dataSource.fetchLikes()
                    if (genAtStart != accountGen || ownerMidProvider() != midAtStart) return
                    _uiState.value = _uiState.value.copy(likes = list, isLoadingTab = false, tabError = null)
                }
                BiliMessageTab.SYSTEM -> {
                    val list = dataSource.fetchSystemNotices()
                    if (genAtStart != accountGen || ownerMidProvider() != midAtStart) return
                    _uiState.value = _uiState.value.copy(systemNotices = list, isLoadingTab = false, tabError = null)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Throwable) {
            if (genAtStart != accountGen || ownerMidProvider() != midAtStart) return
            _uiState.value = _uiState.value.copy(
                isLoadingTab = false,
                tabError = e.message?.takeIf { it.isNotBlank() } ?: "消息加载失败，请重试或通过官方消息页查看",
            )
        }
    }

    fun openDmSession(session: BiliDmSession) {
        syncAccountScope()
        val state = _uiState.value
        if (!state.isLoggedIn || state.ownerMid <= 0L) return
        _uiState.value = state.copy(
            activeDmSession = session,
            activeDmMessages = emptyList(),
            isLoadingThread = true,
            threadError = null,
        )
        val genAtStart = accountGen
        val midAtStart = state.ownerMid
        threadJob?.cancel()
        threadJob = scope.launch {
            try {
                val msgs = dataSource.fetchSessionMessages(talkerId = session.talkerId, myMid = midAtStart, size = 30)
                if (genAtStart != accountGen || ownerMidProvider() != midAtStart) return@launch
                _uiState.value = _uiState.value.copy(
                    activeDmMessages = msgs,
                    isLoadingThread = false,
                    threadError = null,
                )
                // Only ack read cursor when user actually opened this session AND server ack succeeds!
                if (session.unreadCount > 0 && session.maxSeqno > 0L) {
                    val acked = dataSource.ackDmSession(
                        talkerId = session.talkerId,
                        sessionType = session.sessionType,
                        ackSeqno = session.maxSeqno,
                    )
                    if (acked && genAtStart == accountGen && ownerMidProvider() == midAtStart) {
                        val updatedSessions = _uiState.value.dmSessions.map { s ->
                            if (s.talkerId == session.talkerId) s.copy(unreadCount = 0, ackSeqno = session.maxSeqno) else s
                        }
                        _uiState.value = _uiState.value.copy(dmSessions = updatedSessions)
                        refreshUnreadInternal(genAtStart, midAtStart)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                if (genAtStart != accountGen || ownerMidProvider() != midAtStart) return@launch
                _uiState.value = _uiState.value.copy(
                    isLoadingThread = false,
                    threadError = e.message?.takeIf { it.isNotBlank() } ?: "拉取会话消息失败，可在官方消息页查看",
                )
            }
        }
    }

    fun closeDmSession() {
        threadJob?.cancel()
        _uiState.value = _uiState.value.copy(
            activeDmSession = null,
            activeDmMessages = emptyList(),
            isLoadingThread = false,
            threadError = null,
        )
    }

    fun clearAll() {
        accountGen++
        unreadJob?.cancel()
        tabJob?.cancel()
        threadJob?.cancel()
        lastUnreadRefreshMs = 0L
        _uiState.value = BiliMessageCenterUiState(
            isLoggedIn = isLoggedInProvider(),
            ownerMid = if (isLoggedInProvider()) ownerMidProvider() else 0L,
        )
    }

    companion object {
        private const val UNREAD_MIN_INTERVAL_MS = 45_000L
    }
}
