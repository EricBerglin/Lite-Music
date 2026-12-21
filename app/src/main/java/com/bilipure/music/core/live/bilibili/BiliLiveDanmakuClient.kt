package com.bilipure.music.core.live.bilibili

import com.bilipure.music.core.live.LiveDanmakuAuth
import com.bilipure.music.core.live.LiveDanmakuClient
import com.bilipure.music.core.live.LiveDanmakuConnectionState
import com.bilipure.music.core.live.LiveDanmakuKind
import com.bilipure.music.core.live.LiveDanmakuMessage
import com.bilipure.music.core.network.BiliHttpClient
import com.bilipure.music.core.network.asArr
import com.bilipure.music.core.network.asObj
import com.bilipure.music.core.network.int
import com.bilipure.music.core.network.str
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.brotli.dec.BrotliInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.Inflater

/**
 * Independent Kotlin OkHttp WebSocket client for Bilibili Live real-time danmaku:
 * - Implements the standard 16-byte big-endian framed protocol (Auth op=7, Heartbeat op=2,
 *   Heartbeat Ack / Popularity op=3, Notification op=5, Auth Ack op=8).
 * - Safely decompresses BOTH `protover=2` (Zlib) and `protover=3` (Brotli) with strict
 *   decompressed size caps (2 MB) and frame count caps to prevent memory spikes or zip bombs.
 * - Uses proper binary length-prefixed sub-packet parsing instead of fragile regex splitting.
 * - Completely decoupled from ExoPlayer: network/parse failures never affect video playback.
 */
class BiliLiveDanmakuClient(
    baseClient: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
) : LiveDanmakuClient {

    private val wsClient: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _connectionState = MutableStateFlow(LiveDanmakuConnectionState.IDLE)
    override val connectionState: StateFlow<LiveDanmakuConnectionState> = _connectionState.asStateFlow()

    // Bounded drop-oldest buffer guarantees high-burst rooms NEVER leak memory or block UI
    private val _messages = MutableSharedFlow<LiveDanmakuMessage>(
        replay = 0,
        extraBufferCapacity = 160,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val messages: Flow<LiveDanmakuMessage> = _messages.asSharedFlow()

    private val stopped = AtomicBoolean(false)
    private val msgIdGen = AtomicLong(1L)

    @Volatile
    private var activeAuth: LiveDanmakuAuth? = null

    @Volatile
    private var activeWebSocket: WebSocket? = null

    @Volatile
    private var heartbeatJob: Job? = null

    @Volatile
    private var reconnectJob: Job? = null

    @Volatile
    private var reconnectAttempts = 0

    override fun start(auth: LiveDanmakuAuth) {
        if (auth.realRoomId <= 0L) {
            _connectionState.value = LiveDanmakuConnectionState.DISCONNECTED
            return
        }
        stopped.set(false)
        activeAuth = auth
        reconnectAttempts = 0
        connectInternal(auth, hostIndex = 0)
    }

    override fun stop() {
        stopped.set(true)
        _connectionState.value = LiveDanmakuConnectionState.STOPPED
        reconnectJob?.cancel()
        heartbeatJob?.cancel()
        runCatching { activeWebSocket?.close(1000, "client_stop") }
        activeWebSocket = null
        scope.cancel()
    }

    private fun connectInternal(auth: LiveDanmakuAuth, hostIndex: Int) {
        if (stopped.get()) return
        heartbeatJob?.cancel()
        runCatching { activeWebSocket?.cancel() }

        val hosts = auth.hosts.ifEmpty {
            listOf(com.bilipure.music.core.live.LiveDanmakuHost("broadcastlv.chat.bilibili.com", 443))
        }
        val target = hosts[hostIndex % hosts.size]
        val wsUrl = "wss://${target.host}:${target.wssPort}/sub"

        _connectionState.value = if (reconnectAttempts == 0) {
            LiveDanmakuConnectionState.CONNECTING
        } else {
            LiveDanmakuConnectionState.RECONNECTING
        }

        val req = Request.Builder()
            .url(wsUrl)
            .header("User-Agent", BiliHttpClient.DESKTOP_UA)
            .header("Origin", BiliLiveApiService.LIVE_ORIGIN)
            .build()

        activeWebSocket = wsClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (stopped.get()) {
                    webSocket.close(1000, "stopped")
                    return
                }
                reconnectAttempts = 0
                _connectionState.value = LiveDanmakuConnectionState.CONNECTED
                val authPayload = buildAuthPacket(auth)
                webSocket.send(authPayload.toByteString())
                startHeartbeatLoop(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                if (stopped.get()) return
                val raw = bytes.toByteArray()
                if (raw.size > MAX_INBOUND_FRAME_BYTES) return
                runCatching {
                    val decoded = decodePacket(raw, json, msgIdGen::getAndIncrement)
                    for (m in decoded) {
                        _messages.tryEmit(m)
                        if (m.kind == LiveDanmakuKind.STREAM_ENDED) {
                            // Room went offline -> stop reconnecting cleanly
                            stopped.set(true)
                            _connectionState.value = LiveDanmakuConnectionState.STOPPED
                            heartbeatJob?.cancel()
                            webSocket.close(1000, "stream_ended")
                            return
                        }
                    }
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                heartbeatJob?.cancel()
                if (!stopped.get()) {
                    scheduleReconnect(auth)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                heartbeatJob?.cancel()
                if (!stopped.get()) {
                    scheduleReconnect(auth)
                }
            }
        })
    }

    private fun startHeartbeatLoop(ws: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && !stopped.get()) {
                delay(HEARTBEAT_INTERVAL_MS)
                if (stopped.get()) break
                val ok = runCatching { ws.send(buildHeartbeatPacket().toByteString()) }.getOrDefault(false)
                if (!ok) break
            }
        }
    }

    private fun scheduleReconnect(auth: LiveDanmakuAuth) {
        if (stopped.get()) return
        reconnectAttempts++
        if (reconnectAttempts > MAX_RECONNECT_ATTEMPTS) {
            _connectionState.value = LiveDanmakuConnectionState.DISCONNECTED
            return
        }
        _connectionState.value = LiveDanmakuConnectionState.RECONNECTING
        val backoffMs = (2_000L shl (reconnectAttempts - 1).coerceAtMost(4)).coerceAtMost(30_000L)
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(backoffMs)
            if (!stopped.get()) {
                connectInternal(auth, hostIndex = reconnectAttempts)
            }
        }
    }

    companion object {
        const val HEADER_LEN = 16
        const val OP_HEARTBEAT = 2
        const val OP_HEARTBEAT_REPLY = 3
        const val OP_NOTIFICATION = 5
        const val OP_AUTH = 7
        const val OP_AUTH_REPLY = 8

        const val PROTO_JSON = 0
        const val PROTO_HEARTBEAT_INT = 1
        const val PROTO_ZLIB = 2
        const val PROTO_BROTLI = 3

        private const val HEARTBEAT_INTERVAL_MS = 30_000L
        private const val MAX_RECONNECT_ATTEMPTS = 6
        private const val MAX_INBOUND_FRAME_BYTES = 1 * 1024 * 1024
        private const val MAX_DECOMPRESSED_BYTES = 2 * 1024 * 1024
        private const val MAX_MESSAGES_PER_PACKET = 120

        fun buildAuthPacket(auth: LiveDanmakuAuth): ByteArray {
            val payload = buildJsonObject {
                put("uid", auth.uid)
                put("roomid", auth.realRoomId)
                put("protover", PROTO_BROTLI)
                put("buvid", auth.buvid)
                put("platform", "web")
                put("type", 2)
                if (auth.token.isNotBlank()) {
                    put("key", auth.token)
                }
            }.toString()
            return encodePacket(OP_AUTH, payload.toByteArray(Charsets.UTF_8))
        }

        fun buildHeartbeatPacket(): ByteArray =
            encodePacket(OP_HEARTBEAT, "[object Object]".toByteArray(Charsets.UTF_8))

        fun encodePacket(operation: Int, body: ByteArray, protoVer: Int = 1): ByteArray {
            val totalLen = HEADER_LEN + body.size
            val buf = ByteBuffer.allocate(totalLen).order(ByteOrder.BIG_ENDIAN)
            buf.putInt(totalLen)
            buf.putShort(HEADER_LEN.toShort())
            buf.putShort(protoVer.toShort())
            buf.putInt(operation)
            buf.putInt(1) // sequence
            buf.put(body)
            return buf.array()
        }

        /**
         * Decodes a raw Bilibili Live WebSocket binary frame (including nested Zlib/Brotli bundles)
         * into structured [LiveDanmakuMessage]s. Pure & unit-testable.
         */
        fun decodePacket(
            raw: ByteArray,
            json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
            nextId: () -> Long = { System.nanoTime() },
            depth: Int = 0,
        ): List<LiveDanmakuMessage> {
            if (raw.size < HEADER_LEN || depth > 2) return emptyList()
            val out = ArrayList<LiveDanmakuMessage>(8)
            var offset = 0
            while (offset + HEADER_LEN <= raw.size && out.size < MAX_MESSAGES_PER_PACKET) {
                val bb = ByteBuffer.wrap(raw, offset, HEADER_LEN).order(ByteOrder.BIG_ENDIAN)
                val packetLen = bb.int
                val headerLen = bb.short.toInt() and 0xFFFF
                val protoVer = bb.short.toInt() and 0xFFFF
                val op = bb.int
                // val seq = bb.int

                if (packetLen < HEADER_LEN || headerLen < HEADER_LEN || offset + packetLen > raw.size) {
                    break
                }
                val bodyStart = offset + headerLen
                val bodyLen = packetLen - headerLen
                if (bodyLen < 0 || bodyStart + bodyLen > raw.size) break

                when (op) {
                    OP_HEARTBEAT_REPLY -> {
                        if (bodyLen >= 4) {
                            val pop = ByteBuffer.wrap(raw, bodyStart, 4).order(ByteOrder.BIG_ENDIAN).int.toLong()
                            out += LiveDanmakuMessage(
                                id = nextId(),
                                kind = LiveDanmakuKind.POPULARITY,
                                popularity = pop.coerceAtLeast(0L),
                            )
                        }
                    }
                    OP_NOTIFICATION -> {
                        val bodyBytes = raw.copyOfRange(bodyStart, bodyStart + bodyLen)
                        when (protoVer) {
                            PROTO_JSON -> {
                                parseCommandJson(String(bodyBytes, Charsets.UTF_8), json, nextId)?.let { out += it }
                            }
                            PROTO_ZLIB -> {
                                val inflated = inflateBounded(bodyBytes, MAX_DECOMPRESSED_BYTES)
                                if (inflated != null) {
                                    out += decodePacket(inflated, json, nextId, depth + 1)
                                }
                            }
                            PROTO_BROTLI -> {
                                val decompressed = decompressBrotliBounded(bodyBytes, MAX_DECOMPRESSED_BYTES)
                                if (decompressed != null) {
                                    out += decodePacket(decompressed, json, nextId, depth + 1)
                                }
                            }
                        }
                    }
                }
                offset += packetLen
            }
            return out.take(MAX_MESSAGES_PER_PACKET)
        }

        internal fun parseCommandJson(
            text: String,
            json: Json,
            nextId: () -> Long,
        ): LiveDanmakuMessage? {
            val obj = runCatching { json.parseToJsonElement(text).asObj() }.getOrNull() ?: return null
            val cmd = obj.str("cmd")
            return when {
                cmd.startsWith("DANMU_MSG") -> parseDanmuMsg(obj, nextId)
                cmd == "PREPARING" -> LiveDanmakuMessage(
                    id = nextId(),
                    kind = LiveDanmakuKind.STREAM_ENDED,
                    text = "主播已下播",
                )
                cmd == "LIVE" -> LiveDanmakuMessage(
                    id = nextId(),
                    kind = LiveDanmakuKind.STREAM_STARTED,
                    text = "主播已开播",
                )
                // Suppress noisy gift/entry/banner floods in Phase 1
                else -> null
            }
        }

        private fun parseDanmuMsg(obj: JsonObject, nextId: () -> Long): LiveDanmakuMessage? {
            val info = obj["info"].asArr() ?: return null
            if (info.size < 3) return null
            val text = runCatching { info[1].jsonPrimitive.contentOrNull }.getOrNull().orEmpty().trim()
            if (text.isBlank()) return null

            val meta = info[0].asArr()
            val colorRgb = runCatching { meta?.getOrNull(3)?.jsonPrimitive?.intOrNull }.getOrNull()
                ?.takeIf { it > 0 } ?: 0xFFFFFF

            val userArr = info[2].asArr()
            val userName = runCatching { userArr?.getOrNull(1)?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty().trim()

            // Optional fan medal (info[3] = [level, medalName, ...])
            val medalArr = info.getOrNull(3).asArr()
            val medalLevel = runCatching { medalArr?.getOrNull(0)?.jsonPrimitive?.intOrNull }.getOrNull() ?: 0
            val medalName = runCatching { medalArr?.getOrNull(1)?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty().trim()

            // Optional guard level (info[7])
            val guardLevel = runCatching { info.getOrNull(7)?.jsonPrimitive?.intOrNull }.getOrNull() ?: 0

            return LiveDanmakuMessage(
                id = nextId(),
                kind = LiveDanmakuKind.CHAT,
                userName = userName.ifBlank { "观众" },
                text = text,
                colorRgb = colorRgb,
                medalName = medalName,
                medalLevel = medalLevel,
                guardLevel = guardLevel,
            )
        }

        internal fun inflateBounded(input: ByteArray, maxBytes: Int): ByteArray? = runCatching {
            val inflater = Inflater()
            try {
                inflater.setInput(input)
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var total = 0
                while (!inflater.finished()) {
                    val count = inflater.inflate(buf)
                    if (count <= 0) {
                        if (inflater.needsInput() || inflater.needsDictionary()) break
                        continue
                    }
                    total += count
                    if (total > maxBytes) return null
                    out.write(buf, 0, count)
                }
                out.toByteArray()
            } finally {
                inflater.end()
            }
        }.getOrNull()

        internal fun decompressBrotliBounded(input: ByteArray, maxBytes: Int): ByteArray? = runCatching {
            BrotliInputStream(ByteArrayInputStream(input)).use { brotli ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var total = 0
                while (true) {
                    val count = brotli.read(buf)
                    if (count <= 0) break
                    total += count
                    if (total > maxBytes) return null
                    out.write(buf, 0, count)
                }
                out.toByteArray()
            }
        }.getOrNull()
    }
}
