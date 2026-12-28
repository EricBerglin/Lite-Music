package com.bilipure.music.core.live.douyu

import com.bilipure.music.core.live.LiveDanmakuAuth
import com.bilipure.music.core.live.LiveDanmakuClient
import com.bilipure.music.core.live.LiveDanmakuConnectionState
import com.bilipure.music.core.live.LiveDanmakuKind
import com.bilipure.music.core.live.LiveDanmakuMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicLong

/**
 * Pure-Kotlin real-time Douyu Live Danmaku WebSocket Client (`wss://danmuproxy.douyu.com:8506/`).
 * Implements Douyu's open binary STT framing (`loginreq` -> `joingroup` -> 45s `mrkl` heartbeat -> `chatmsg`).
 * Completely decoupled from ExoPlayer so chat reconnects never disrupt video playback.
 */
class DouyuLiveDanmakuClient(
    private val httpClient: OkHttpClient,
) : LiveDanmakuClient {

    private val _connectionState = MutableStateFlow(LiveDanmakuConnectionState.IDLE)
    override val connectionState: StateFlow<LiveDanmakuConnectionState> = _connectionState.asStateFlow()

    private val _messages = MutableSharedFlow<LiveDanmakuMessage>(extraBufferCapacity = 128)
    override val messages: Flow<LiveDanmakuMessage> = _messages.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val idGenerator = AtomicLong(1L)

    @Volatile private var currentAuth: LiveDanmakuAuth? = null
    @Volatile private var activeSocket: WebSocket? = null
    @Volatile private var stopped: Boolean = true
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private var reconnectAttempts: Int = 0

    companion object {
        private const val DOUYU_WS_URL = "wss://danmuproxy.douyu.com:8506/"
        private const val CLIENT_MSG_TYPE: Short = 689
        private const val HEARTBEAT_INTERVAL_MS = 45_000L
        private const val MAX_RECONNECT_ATTEMPTS = 5
    }

    override fun start(auth: LiveDanmakuAuth) {
        if (auth.realRoomId <= 0L) {
            _connectionState.value = LiveDanmakuConnectionState.IDLE
            return
        }
        currentAuth = auth
        stopped = false
        reconnectAttempts = 0
        reconnectJob?.cancel()
        connectSocket(auth)
    }

    override fun stop() {
        stopped = true
        heartbeatJob?.cancel()
        reconnectJob?.cancel()
        activeSocket?.close(1000, "closed")
        activeSocket = null
        _connectionState.value = LiveDanmakuConnectionState.STOPPED
    }

    private fun connectSocket(auth: LiveDanmakuAuth) {
        if (stopped) return
        activeSocket?.cancel()
        heartbeatJob?.cancel()
        _connectionState.value = if (reconnectAttempts == 0) {
            LiveDanmakuConnectionState.CONNECTING
        } else {
            LiveDanmakuConnectionState.RECONNECTING
        }

        val req = Request.Builder()
            .url(DOUYU_WS_URL)
            .header("Origin", "https://www.douyu.com")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
            )
            .build()

        activeSocket = httpClient.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (stopped) {
                        webSocket.close(1000, "stopped")
                        return
                    }
                    reconnectAttempts = 0
                    _connectionState.value = LiveDanmakuConnectionState.CONNECTED
                    webSocket.send(encodeDouyuPacket("type@=loginreq/roomid@=${auth.realRoomId}/"))
                    webSocket.send(encodeDouyuPacket("type@=joingroup/rid@=${auth.realRoomId}/gid@=-9999/"))
                    startHeartbeat(webSocket)
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    if (stopped) return
                    runCatching { decodeDouyuFrame(bytes.toByteArray()) }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(code, reason)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    heartbeatJob?.cancel()
                    if (!stopped) scheduleReconnect()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    heartbeatJob?.cancel()
                    if (!stopped) scheduleReconnect()
                }
            },
        )
    }

    private fun startHeartbeat(webSocket: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && !stopped) {
                delay(HEARTBEAT_INTERVAL_MS)
                runCatching { webSocket.send(encodeDouyuPacket("type@=mrkl/")) }
            }
        }
    }

    private fun scheduleReconnect() {
        if (stopped) return
        val auth = currentAuth ?: return
        if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
            _connectionState.value = LiveDanmakuConnectionState.DISCONNECTED
            return
        }
        reconnectAttempts++
        val delayMs = (1_500L * (1L shl (reconnectAttempts - 1).coerceAtMost(4))).coerceAtMost(15_000L)
        _connectionState.value = LiveDanmakuConnectionState.RECONNECTING
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            if (!stopped) connectSocket(auth)
        }
    }

    private fun encodeDouyuPacket(payload: String): ByteString {
        val bodyBytes = (payload + "\u0000").toByteArray(Charsets.UTF_8)
        val packetLen = bodyBytes.size + 8
        val out = ByteArrayOutputStream(packetLen + 4)
        val header = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(packetLen)
        header.putInt(packetLen)
        header.putShort(CLIENT_MSG_TYPE)
        header.putShort(0)
        out.write(header.array())
        out.write(bodyBytes)
        return out.toByteArray().toByteString()
    }

    private fun decodeDouyuFrame(raw: ByteArray) {
        var offset = 0
        while (offset + 12 <= raw.size) {
            val len = ByteBuffer.wrap(raw, offset, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (len <= 8 || offset + 4 + len > raw.size) break
            val payloadStart = offset + 12
            val payloadLen = (len - 8).coerceAtLeast(0)
            if (payloadStart + payloadLen <= raw.size && payloadLen > 0) {
                val text = String(raw, payloadStart, payloadLen, Charsets.UTF_8).trimEnd('\u0000')
                parseSttMessage(text)
            }
            offset += 4 + len
        }
    }

    private fun parseSttMessage(stt: String) {
        if (!stt.contains("type@=chatmsg/")) return
        val fields = HashMap<String, String>(16)
        stt.split('/').forEach { part ->
            val sep = part.indexOf("@=")
            if (sep > 0) {
                val k = part.substring(0, sep)
                val v = part.substring(sep + 2).replace("@S", "/").replace("@A", "@")
                fields[k] = v
            }
        }
        val txt = fields["txt"]?.trim().orEmpty()
        if (txt.isBlank()) return
        val nick = fields["nn"]?.trim().orEmpty().ifBlank { "斗鱼水友" }
        val badgeName = fields["bnn"]?.trim().orEmpty()
        val badgeLevel = fields["bl"]?.toIntOrNull() ?: 0
        val userLevel = fields["level"]?.toIntOrNull() ?: 0
        val colorRgb = when (fields["col"]?.toIntOrNull()) {
            1 -> 0xFF0000
            2 -> 0x1E87F0
            3 -> 0x7AC84B
            4 -> 0xFF7F00
            5 -> 0x9B39F4
            6 -> 0xFF69B4
            else -> 0xFFFFFF
        }
        val msg = LiveDanmakuMessage(
            id = idGenerator.getAndIncrement(),
            kind = LiveDanmakuKind.CHAT,
            userName = nick,
            text = txt,
            colorRgb = colorRgb,
            medalName = badgeName.ifBlank { if (userLevel > 0) "Lv.$userLevel" else "" },
            medalLevel = if (badgeName.isNotBlank()) badgeLevel else 0,
        )
        _messages.tryEmit(msg)
    }
}
