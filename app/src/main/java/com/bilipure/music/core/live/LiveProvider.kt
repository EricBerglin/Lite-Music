package com.bilipure.music.core.live

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Lightweight no-op danmaku client for platforms whose real-time chat protocol is not yet connected.
 * Keeps playback completely unaffected.
 */
class NoOpLiveDanmakuClient : LiveDanmakuClient {
    private val _state = MutableStateFlow(LiveDanmakuConnectionState.IDLE)
    override val connectionState: StateFlow<LiveDanmakuConnectionState> = _state.asStateFlow()
    override val messages: Flow<LiveDanmakuMessage> = emptyFlow()
    override fun start(auth: LiveDanmakuAuth) {
        _state.value = LiveDanmakuConnectionState.IDLE
    }
    override fun stop() {
        _state.value = LiveDanmakuConnectionState.STOPPED
    }
}

enum class LiveDanmakuConnectionState(val labelZh: String) {
    IDLE("未连接"),
    CONNECTING("连接中"),
    CONNECTED("已连接"),
    RECONNECTING("重连中"),
    DISCONNECTED("已断开"),
    STOPPED("已停止"),
}

/**
 * Decoupled real-time live danmaku client contract.
 * Completely independent of the video player so danmaku network glitches never interrupt playback.
 */
interface LiveDanmakuClient {
    val connectionState: StateFlow<LiveDanmakuConnectionState>
    val messages: Flow<LiveDanmakuMessage>
    fun start(auth: LiveDanmakuAuth)
    fun stop()
}

/**
 * Extensible Live Streaming Provider interface.
 * Modeled conceptually after Simple Live's LiveSite abstraction and implemented independently in Kotlin.
 */
interface LiveProvider {
    val platform: LivePlatform

    suspend fun getCategories(): List<LiveCategory>

    suspend fun getRecommendedRooms(page: Int = 1): LiveRoomPage

    suspend fun getCategoryRooms(
        parentAreaId: String,
        areaId: String = "0",
        page: Int = 1,
    ): LiveRoomPage

    suspend fun searchRoomsAndAnchors(
        keyword: String,
        page: Int = 1,
    ): LiveSearchResult

    suspend fun searchAnchors(
        keyword: String,
        page: Int = 1,
    ): Pair<List<LiveAnchor>, Boolean>

    suspend fun getRoomDetail(roomId: String): LiveRoomDetail

    suspend fun getPlayInfo(
        realRoomId: String,
        preferredQn: Int = 0,
    ): LivePlayInfo

    suspend fun getLiveStatus(roomId: String): LiveRoomStatus

    suspend fun getBatchLiveStatuses(roomIds: List<String>): Map<String, LiveRoomStatus> {
        val out = LinkedHashMap<String, LiveRoomStatus>()
        for (id in roomIds.distinct().take(20)) {
            runCatching { out[id] = getLiveStatus(id) }
        }
        return out
    }

    suspend fun getAccountFollowingLiveRooms(page: Int = 1): LiveRoomPage =
        LiveRoomPage(emptyList(), hasMore = false)

    fun createDanmakuClient(): LiveDanmakuClient

    /**
     * Recognizes user-pasted room IDs or official live room URLs (e.g. `live.bilibili.com/12345`).
     */
    fun parseRoomIdFromInput(rawInput: String): String?
}
