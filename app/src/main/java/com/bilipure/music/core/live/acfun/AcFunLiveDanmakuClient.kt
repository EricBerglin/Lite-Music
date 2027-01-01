package com.bilipure.music.core.live.acfun

import com.bilipure.music.core.live.LiveDanmakuAuth
import com.bilipure.music.core.live.LiveDanmakuClient
import com.bilipure.music.core.live.LiveDanmakuConnectionState
import com.bilipure.music.core.live.LiveDanmakuKind
import com.bilipure.music.core.live.LiveDanmakuMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.GZIPInputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure-Kotlin real-time AcFun Live Danmaku WebSocket Client (`wss://klink-newproduct-ws1.kwaizt.com/`).
 * Implements AcFun / Kuaishou ZT Live's KLink Protobuf + AES-128-CBC WebSocket protocol:
 * 1. `Basic.Register` (encrypted with `acSecurity`) -> receives `sessKey` & `instanceId`
 * 2. `Global.ZtLiveInteractive.CsCmd` (`ZtLiveCsEnterRoom`) -> joins live room signal group
 * 3. Periodic `Basic.KeepAlive` + `ZtLiveCsHeartbeat`
 * 4. Decodes `Push.ZtLiveInteractive.Message` (`ZtLiveScActionSignal` -> `CommonActionSignalComment`,
 *    with automatic GZIP decompression) into `LiveDanmakuMessage`.
 * Completely decoupled from ExoPlayer so danmaku network glitches never disrupt video playback.
 */
class AcFunLiveDanmakuClient(
    private val httpClient: OkHttpClient,
) : LiveDanmakuClient {

    private val _connectionState = MutableStateFlow(LiveDanmakuConnectionState.IDLE)
    override val connectionState: StateFlow<LiveDanmakuConnectionState> = _connectionState.asStateFlow()

    private val _messages = MutableSharedFlow<LiveDanmakuMessage>(extraBufferCapacity = 128)
    override val messages: Flow<LiveDanmakuMessage> = _messages.asSharedFlow()

    private val wsClient: OkHttpClient = httpClient.newBuilder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val seqGenerator = AtomicLong(1L)
    private val msgIdGenerator = AtomicLong(1L)

    @Volatile private var currentParams: AcFunDanmakuSessionParams? = null
    @Volatile private var activeSocket: WebSocket? = null
    @Volatile private var stopped: Boolean = true
    @Volatile private var sessionKey: ByteArray? = null
    @Volatile private var instanceId: Long = 0L
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private var reconnectAttempts: Int = 0

    internal data class AcFunDanmakuSessionParams(
        val userId: Long,
        val did: String,
        val liveId: String,
        val enterRoomAttach: String,
        val ticket: String,
        val securityKey: ByteArray,
        val visitorSt: String,
    )

    companion object {
        private const val ACFUN_WS_URL = "wss://klink-newproduct-ws1.kwaizt.com/"
        private const val APP_ID = 13
        private const val HEARTBEAT_INTERVAL_MS = 10_000L
        private const val MAX_RECONNECT_ATTEMPTS = 5

        private val MAGIC_BYTES = byteArrayOf(0xAB.toByte(), 0xCD.toByte(), 0x00, 0x01)
        private val secureRandom = SecureRandom()

        internal fun packAuthToken(
            liveId: String,
            enterRoomAttach: String,
            ticket: String,
            acSecurity: String,
            visitorSt: String,
        ): String = listOf(liveId, enterRoomAttach, ticket, acSecurity, visitorSt).joinToString("|")

        internal fun unpackAuth(auth: LiveDanmakuAuth): AcFunDanmakuSessionParams? {
            val parts = auth.token.split("|")
            if (parts.size < 5) return null
            val liveId = parts[0].trim()
            val enterRoomAttach = parts[1].trim()
            val ticket = parts[2].trim()
            val acSecurity = parts[3].trim()
            val visitorSt = parts[4].trim()
            if (auth.uid <= 0L || liveId.isBlank() || ticket.isBlank() || acSecurity.isBlank()) return null
            val keyBytes = runCatching { Base64.getDecoder().decode(acSecurity) }.getOrNull() ?: return null
            if (keyBytes.size != 16) return null
            return AcFunDanmakuSessionParams(
                userId = auth.uid,
                did = auth.buvid.ifBlank { "web_mikumiku" },
                liveId = liveId,
                enterRoomAttach = enterRoomAttach,
                ticket = ticket,
                securityKey = keyBytes,
                visitorSt = visitorSt,
            )
        }

        internal fun encryptAesCbc(plain: ByteArray, key: ByteArray): ByteArray {
            val iv = ByteArray(16).also { secureRandom.nextBytes(it) }
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
            val encrypted = cipher.doFinal(plain)
            return iv + encrypted
        }

        internal fun decryptAesCbc(data: ByteArray, key: ByteArray): ByteArray? {
            if (data.size <= 16) return null
            return runCatching {
                val iv = data.copyOfRange(0, 16)
                val body = data.copyOfRange(16, data.size)
                val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
                cipher.doFinal(body)
            }.getOrNull()
        }

        internal fun encodeKLinkPacket(
            headerBytes: ByteArray,
            payloadBytes: ByteArray,
            aesKey: ByteArray,
        ): ByteArray {
            val encryptedBody = encryptAesCbc(payloadBytes, aesKey)
            val buf = ByteBuffer.allocate(12 + headerBytes.size + encryptedBody.size).order(ByteOrder.BIG_ENDIAN)
            buf.put(MAGIC_BYTES)
            buf.putInt(headerBytes.size)
            buf.putInt(encryptedBody.size)
            buf.put(headerBytes)
            buf.put(encryptedBody)
            return buf.array()
        }

        internal fun buildPacketHeader(
            uid: Long,
            seqId: Long,
            instanceId: Long,
            encryptionMode: Int,
            decodedPayloadLen: Int,
            visitorSt: String = "",
            includeTokenInfo: Boolean = false,
        ): ByteArray = ProtoWriter().apply {
            writeVarint(1, APP_ID.toLong())
            writeVarint(2, uid)
            if (instanceId != 0L) writeVarint(3, instanceId)
            writeVarint(7, decodedPayloadLen.toLong())
            writeVarint(8, encryptionMode.toLong())
            if (includeTokenInfo && visitorSt.isNotBlank()) {
                val tokenInfo = ProtoWriter().apply {
                    writeVarint(1, 1L) // kServiceToken
                    writeBytes(2, visitorSt.toByteArray(Charsets.UTF_8))
                }.toByteArray()
                writeBytes(9, tokenInfo)
            }
            writeVarint(10, seqId)
            writeString(12, "ACFUN_APP")
        }.toByteArray()

        internal fun buildUpstreamPayload(
            command: String,
            seqId: Long,
            payloadData: ByteArray,
            subBiz: String = "mainApp",
        ): ByteArray = ProtoWriter().apply {
            writeString(1, command)
            writeVarint(2, seqId)
            writeVarint(3, 1L) // retryCount
            writeBytes(4, payloadData)
            writeString(5, subBiz)
        }.toByteArray()

        internal fun buildRegisterPacket(params: AcFunDanmakuSessionParams, seqId: Long): ByteArray {
            val registerReq = ProtoWriter().apply {
                // AppInfo (field 1): appName, sdkVersion, appVersion
                writeBytes(
                    1,
                    ProtoWriter().apply {
                        writeString(1, "AcFun")
                        writeString(2, "1.1.0")
                        writeString(3, "6.11.0.1234")
                    }.toByteArray(),
                )
                // DeviceInfo (field 2): platformType=10 (H5/Web), deviceId
                writeBytes(
                    2,
                    ProtoWriter().apply {
                        writeVarint(1, 10L)
                        writeString(3, params.did)
                    }.toByteArray(),
                )
                writeVarint(5, 1L) // presenceStatus = kPresenceOnline
                writeVarint(6, 1L) // appActiveStatus = kAppInForeground
            }.toByteArray()
            val upstream = buildUpstreamPayload("Basic.Register", seqId, registerReq)
            val header = buildPacketHeader(
                uid = params.userId,
                seqId = seqId,
                instanceId = 0L,
                encryptionMode = 1, // kEncryptionServiceToken
                decodedPayloadLen = upstream.size,
                visitorSt = params.visitorSt,
                includeTokenInfo = true,
            )
            return encodeKLinkPacket(header, upstream, params.securityKey)
        }

        internal fun buildEnterRoomPacket(
            params: AcFunDanmakuSessionParams,
            sessKey: ByteArray,
            instanceId: Long,
            seqId: Long,
        ): ByteArray {
            val enterReq = ProtoWriter().apply {
                writeString(4, params.enterRoomAttach)
                writeString(5, "kwai-acfun-live-link")
            }.toByteArray()
            val csCmd = ProtoWriter().apply {
                writeString(1, "ZtLiveCsEnterRoom")
                writeBytes(2, enterReq)
                writeString(3, params.ticket)
                writeString(4, params.liveId)
            }.toByteArray()
            val upstream = buildUpstreamPayload("Global.ZtLiveInteractive.CsCmd", seqId, csCmd)
            val header = buildPacketHeader(
                uid = params.userId,
                seqId = seqId,
                instanceId = instanceId,
                encryptionMode = 2, // kEncryptionSessionKey
                decodedPayloadLen = upstream.size,
            )
            return encodeKLinkPacket(header, upstream, sessKey)
        }

        internal fun buildPushAckPacket(
            params: AcFunDanmakuSessionParams,
            sessKey: ByteArray,
            instanceId: Long,
            seqId: Long,
        ): ByteArray {
            val upstream = buildUpstreamPayload("Push.ZtLiveInteractive.Message", seqId, ByteArray(0))
            val header = buildPacketHeader(
                uid = params.userId,
                seqId = seqId,
                instanceId = instanceId,
                encryptionMode = 2,
                decodedPayloadLen = upstream.size,
            )
            return encodeKLinkPacket(header, upstream, sessKey)
        }

        internal fun buildKeepAlivePacket(
            params: AcFunDanmakuSessionParams,
            sessKey: ByteArray,
            instanceId: Long,
            seqId: Long,
        ): ByteArray {
            val keepAliveReq = ProtoWriter().apply {
                writeVarint(1, 1L)
                writeVarint(2, 1L)
            }.toByteArray()
            val upstream = buildUpstreamPayload("Basic.KeepAlive", seqId, keepAliveReq)
            val header = buildPacketHeader(
                uid = params.userId,
                seqId = seqId,
                instanceId = instanceId,
                encryptionMode = 2,
                decodedPayloadLen = upstream.size,
            )
            return encodeKLinkPacket(header, upstream, sessKey)
        }

        internal fun buildLiveHeartbeatPacket(
            params: AcFunDanmakuSessionParams,
            sessKey: ByteArray,
            instanceId: Long,
            seqId: Long,
        ): ByteArray {
            val hbReq = ProtoWriter().apply {
                writeVarint(1, System.currentTimeMillis())
                writeVarint(2, seqId)
            }.toByteArray()
            val csCmd = ProtoWriter().apply {
                writeString(1, "ZtLiveCsHeartbeat")
                writeBytes(2, hbReq)
                writeString(3, params.ticket)
                writeString(4, params.liveId)
            }.toByteArray()
            val upstream = buildUpstreamPayload("Global.ZtLiveInteractive.CsCmd", seqId, csCmd)
            val header = buildPacketHeader(
                uid = params.userId,
                seqId = seqId,
                instanceId = instanceId,
                encryptionMode = 2,
                decodedPayloadLen = upstream.size,
            )
            return encodeKLinkPacket(header, upstream, sessKey)
        }

        /**
         * Decodes a `ZtLiveScMessage` protobuf payload (handles both raw and GZIP-compressed payloads)
         * and extracts all `CommonActionSignalComment` live danmaku messages.
         */
        internal fun decodeZtLiveScMessage(
            scMessageBytes: ByteArray,
            nextId: () -> Long,
        ): List<LiveDanmakuMessage> {
            val scFields = ProtoReader(scMessageBytes).readAllFields()
            val msgType = scFields.firstString(1)
            if (msgType != "ZtLiveScActionSignal") return emptyList()
            val compressionType = scFields.firstVarint(2).toInt()
            val rawPayload = scFields.firstBytes(3) ?: return emptyList()
            val payload = if (compressionType == 2) gunzipSafely(rawPayload) else rawPayload

            val actionSignal = ProtoReader(payload).readAllFields()
            val items = actionSignal.allBytes(1)
            val out = ArrayList<LiveDanmakuMessage>(items.size)
            for (itemBytes in items) {
                val itemFields = ProtoReader(itemBytes).readAllFields()
                val signalType = itemFields.firstString(1)
                if (signalType != "CommonActionSignalComment") continue
                for (commentBytes in itemFields.allBytes(2)) {
                    val cFields = ProtoReader(commentBytes).readAllFields()
                    val content = cFields.firstString(1).trim()
                    if (content.isBlank()) continue
                    val userBytes = cFields.firstBytes(3)
                    val nick = if (userBytes != null) {
                        ProtoReader(userBytes).readAllFields().firstString(2).trim().ifBlank { "Acer" }
                    } else {
                        "Acer"
                    }
                    out += LiveDanmakuMessage(
                        id = nextId(),
                        kind = LiveDanmakuKind.CHAT,
                        userName = nick,
                        text = content,
                        colorRgb = 0xFFFFFF,
                    )
                }
            }
            return out
        }

        private fun gunzipSafely(data: ByteArray): ByteArray = runCatching {
            GZIPInputStream(ByteArrayInputStream(data)).use { it.readBytes() }
        }.getOrDefault(data)
    }

    override fun start(auth: LiveDanmakuAuth) {
        val params = unpackAuth(auth)
        if (params == null) {
            _connectionState.value = LiveDanmakuConnectionState.IDLE
            return
        }
        currentParams = params
        stopped = false
        sessionKey = null
        instanceId = 0L
        reconnectAttempts = 0
        reconnectJob?.cancel()
        connectSocket(params)
    }

    override fun stop() {
        stopped = true
        heartbeatJob?.cancel()
        reconnectJob?.cancel()
        activeSocket?.close(1000, "closed")
        activeSocket = null
        sessionKey = null
        _connectionState.value = LiveDanmakuConnectionState.STOPPED
    }

    private fun connectSocket(params: AcFunDanmakuSessionParams) {
        if (stopped) return
        activeSocket?.cancel()
        heartbeatJob?.cancel()
        sessionKey = null
        _connectionState.value = if (reconnectAttempts == 0) {
            LiveDanmakuConnectionState.CONNECTING
        } else {
            LiveDanmakuConnectionState.RECONNECTING
        }

        val req = Request.Builder()
            .url(ACFUN_WS_URL)
            .header("Origin", "https://live.acfun.cn")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
            )
            .build()

        activeSocket = wsClient.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (stopped) {
                        webSocket.close(1000, "stopped")
                        return
                    }
                    reconnectAttempts = 0
                    val regPacket = buildRegisterPacket(params, seqGenerator.getAndIncrement())
                    webSocket.send(regPacket.toByteString())
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    if (stopped) return
                    runCatching { handleDownstreamFrame(webSocket, params, bytes.toByteArray()) }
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

    private fun handleDownstreamFrame(
        webSocket: WebSocket,
        params: AcFunDanmakuSessionParams,
        raw: ByteArray,
    ) {
        if (raw.size < 12) return
        val bb = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN)
        // Skip 4-byte magic
        bb.position(4)
        val headerLen = bb.int
        val bodyLen = bb.int
        if (headerLen < 0 || bodyLen <= 0 || 12 + headerLen + bodyLen > raw.size) return

        val headerBytes = raw.copyOfRange(12, 12 + headerLen)
        val encryptedBody = raw.copyOfRange(12 + headerLen, 12 + headerLen + bodyLen)
        val headerFields = ProtoReader(headerBytes).readAllFields()
        val encMode = headerFields.firstVarint(8).toInt()
        val key = when (encMode) {
            1 -> params.securityKey
            2 -> sessionKey ?: params.securityKey
            else -> null
        }
        val plainBody = if (key != null) decryptAesCbc(encryptedBody, key) ?: return else encryptedBody
        val downstream = ProtoReader(plainBody).readAllFields()
        val command = downstream.firstString(1)
        val downstreamSeqId = downstream.firstVarint(2)
        val payloadData = downstream.firstBytes(4) ?: return

        when (command) {
            "Basic.Register" -> {
                val regResp = ProtoReader(payloadData).readAllFields()
                val sKey = regResp.firstBytes(2)
                val instId = regResp.firstVarint(3)
                if (sKey != null && sKey.size == 16) {
                    sessionKey = sKey
                    instanceId = instId
                    _connectionState.value = LiveDanmakuConnectionState.CONNECTED
                    val enterPkt = buildEnterRoomPacket(params, sKey, instId, seqGenerator.getAndIncrement())
                    webSocket.send(enterPkt.toByteString())
                    startHeartbeat(webSocket, params, sKey, instId)
                }
            }

            "Global.ZtLiveInteractive.CsCmd" -> {
                val sKey = sessionKey ?: return
                val liveHb = buildLiveHeartbeatPacket(params, sKey, instanceId, seqGenerator.getAndIncrement())
                webSocket.send(liveHb.toByteString())
            }

            "Push.ZtLiveInteractive.Message" -> {
                sessionKey?.let { sKey ->
                    val ackSeq = if (downstreamSeqId > 0L) downstreamSeqId else seqGenerator.getAndIncrement()
                    val ack = buildPushAckPacket(params, sKey, instanceId, ackSeq)
                    webSocket.send(ack.toByteString())
                }
                val msgs = decodeZtLiveScMessage(payloadData) { msgIdGenerator.getAndIncrement() }
                msgs.forEach { _messages.tryEmit(it) }
            }
        }
    }

    private fun startHeartbeat(
        webSocket: WebSocket,
        params: AcFunDanmakuSessionParams,
        sessKey: ByteArray,
        instId: Long,
    ) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            var tick = 0
            while (isActive && !stopped) {
                delay(HEARTBEAT_INTERVAL_MS)
                runCatching {
                    val liveHb = buildLiveHeartbeatPacket(params, sessKey, instId, seqGenerator.getAndIncrement())
                    webSocket.send(liveHb.toByteString())
                    if (++tick % 5 == 0) {
                        val ka = buildKeepAlivePacket(params, sessKey, instId, seqGenerator.getAndIncrement())
                        webSocket.send(ka.toByteString())
                    }
                }
            }
        }
    }

    private fun scheduleReconnect() {
        if (stopped) return
        val params = currentParams ?: return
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
            if (!stopped) connectSocket(params)
        }
    }
}

/**
 * Minimal self-contained Protobuf wire writer (zero external protobuf runtime needed).
 */
internal class ProtoWriter {
    private val out = ByteArrayOutputStream(64)

    fun writeVarint(fieldNumber: Int, value: Long) {
        writeRawVarint(((fieldNumber shl 3) or 0).toLong())
        writeRawVarint(value)
    }

    fun writeBytes(fieldNumber: Int, bytes: ByteArray) {
        writeRawVarint(((fieldNumber shl 3) or 2).toLong())
        writeRawVarint(bytes.size.toLong())
        out.write(bytes)
    }

    fun writeString(fieldNumber: Int, value: String) {
        writeBytes(fieldNumber, value.toByteArray(Charsets.UTF_8))
    }

    private fun writeRawVarint(raw: Long) {
        var v = raw
        while ((v and 0x7FL.inv()) != 0L) {
            out.write(((v and 0x7FL) or 0x80L).toInt())
            v = v ushr 7
        }
        out.write(v.toInt())
    }

    fun toByteArray(): ByteArray = out.toByteArray()
}

internal class ProtoFieldMap(
    private val varints: Map<Int, List<Long>>,
    private val bytesMap: Map<Int, List<ByteArray>>,
) {
    fun firstVarint(field: Int): Long = varints[field]?.firstOrNull() ?: 0L
    fun firstBytes(field: Int): ByteArray? = bytesMap[field]?.firstOrNull()
    fun allBytes(field: Int): List<ByteArray> = bytesMap[field].orEmpty()
    fun firstString(field: Int): String = firstBytes(field)?.toString(Charsets.UTF_8).orEmpty()
}

/**
 * Minimal self-contained Protobuf wire reader.
 */
internal class ProtoReader(private val data: ByteArray) {
    private var pos = 0

    fun readAllFields(): ProtoFieldMap {
        val varints = HashMap<Int, MutableList<Long>>()
        val bytesMap = HashMap<Int, MutableList<ByteArray>>()
        while (pos < data.size) {
            val tag = readRawVarint().toInt()
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07
            if (fieldNum <= 0) break
            when (wireType) {
                0 -> varints.getOrPut(fieldNum) { mutableListOf() }.add(readRawVarint())
                1 -> pos = (pos + 8).coerceAtMost(data.size)
                2 -> {
                    val len = readRawVarint().toInt().coerceIn(0, (data.size - pos).coerceAtLeast(0))
                    val slice = data.copyOfRange(pos, pos + len)
                    pos += len
                    bytesMap.getOrPut(fieldNum) { mutableListOf() }.add(slice)
                }
                5 -> pos = (pos + 4).coerceAtMost(data.size)
                else -> break
            }
        }
        return ProtoFieldMap(varints, bytesMap)
    }

    private fun readRawVarint(): Long {
        var result = 0L
        var shift = 0
        while (pos < data.size && shift < 64) {
            val b = data[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) break
            shift += 7
        }
        return result
    }
}
