package com.bilipure.music.core.live.huya

import com.bilipure.music.core.live.LiveDanmakuConnectionState
import com.bilipure.music.core.live.LivePlatform

/**
 * Granular internal lifecycle stage for Huya real-time danmaku transport.
 * Prevents false "CONNECTED" reporting immediately after raw TCP/WebSocket handshake.
 */
enum class HuyaDanmakuStage(val labelZh: String) {
    IDLE("未启动"),
    CONNECTING("连接服务器中"),
    SOCKET_OPEN("通道已建立"),
    SUBSCRIBING("正在订阅频道"),
    SUBSCRIBED("已订阅频道"),
    RECEIVING("已接收实时弹幕"),
    RECONNECTING("重连中"),
    DISCONNECTED("已断开"),
    STOPPED("已停止"),
    ERROR("连接异常"),
}

/**
 * Anonymized, rate-limited observability snapshot for Huya danmaku pipeline debugging.
 * NEVER stores cookies, auth credentials, user PII, or raw chat contents.
 */
data class HuyaDanmakuDiagnostics(
    val platform: LivePlatform = LivePlatform.HUYA,
    val roomIdentityType: String = "unknown",
    val identityComplete: Boolean = false,
    val roomId: String = "",
    val topChannelId: Long = 0L,
    val subChannelId: Long = 0L,
    val wsConnectAttempts: Long = 0L,
    val wsOpenCount: Long = 0L,
    val stage: HuyaDanmakuStage = HuyaDanmakuStage.IDLE,
    val publicState: LiveDanmakuConnectionState = LiveDanmakuConnectionState.IDLE,
    val registerSendOk: Boolean = false,
    val registerAckReceived: Boolean = false,
    val registerAckCode: Int? = null,
    val heartbeatSentCount: Long = 0L,
    val heartbeatAckCount: Long = 0L,
    val binaryFramesReceived: Long = 0L,
    val textFramesReceived: Long = 0L,
    val cmdTypeCounts: Map<Int, Long> = emptyMap(),
    val uriCounts: Map<Long, Long> = emptyMap(),
    val validChatCount: Long = 0L,
    val popularityUpdateCount: Long = 0L,
    val nonChatFrameCount: Long = 0L,
    val parseFailureCount: Long = 0L,
    val inflateFailureCount: Long = 0L,
    val lastFailureStage: String = "",
    val lastFailureSummary: String = "",
    val sharedFlowEmitSuccessCount: Long = 0L,
    val sharedFlowEmitDroppedCount: Long = 0L,
    val chatRoomReceivedCount: Long = 0L,
    val overlayReceivedCount: Long = 0L,
    val overlayRenderedCount: Long = 0L,
    val overlayFilteredCount: Long = 0L,
    val lastValidMessageAtMs: Long = 0L,
    val disconnectReason: String = "",
    val reconnectAttempts: Int = 0,
) {
    fun toCompactSummary(): String = buildString {
        append("stage=").append(stage.name)
        append(" idOk=").append(identityComplete)
        append("(").append(roomIdentityType).append(")")
        append(" wsOpen=").append(wsOpenCount)
        append(" subAck=").append(registerAckReceived)
        if (registerAckCode != null) append("(code=").append(registerAckCode).append(")")
        append(" hb=").append(heartbeatSentCount).append("/").append(heartbeatAckCount)
        append(" bin=").append(binaryFramesReceived)
        append(" chat=").append(validChatCount)
        append(" nonChat=").append(nonChatFrameCount)
        append(" parseErr=").append(parseFailureCount)
        append(" inflateErr=").append(inflateFailureCount)
        append(" flow=").append(sharedFlowEmitSuccessCount).append("/drop=").append(sharedFlowEmitDroppedCount)
        append(" uiChat=").append(chatRoomReceivedCount)
        append(" uiOverlay=").append(overlayReceivedCount).append("/draw=").append(overlayRenderedCount)
        if (disconnectReason.isNotBlank()) append(" disc=").append(disconnectReason)
    }
}
