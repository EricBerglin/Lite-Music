package com.bilipure.music.core.live.huya

import android.util.Log
import com.bilipure.music.core.live.HuyaDanmakuSessionInfo
import com.bilipure.music.core.live.LiveDanmakuAuth
import com.bilipure.music.core.live.LiveDanmakuClient
import com.bilipure.music.core.live.LiveDanmakuConnectionState
import com.bilipure.music.core.live.LiveDanmakuKind
import com.bilipure.music.core.live.LiveDanmakuMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.DataFormatException
import java.util.zip.Inflater
import kotlin.random.Random

internal class TarsDecodeException(
    val stage: String,
    message: String,
    cause: Throwable? = null,
) : RuntimeException("$stage: $message", cause)

internal data class HuyaDecodedFrame(
    val cmdType: Int,
    val registerAckCode: Int? = null,
    val registerAckMessage: String? = null,
    val isHeartbeatAck: Boolean = false,
    val messages: List<LiveDanmakuMessage> = emptyList(),
    val urisObserved: List<Long> = emptyList(),
    val nonChatCount: Int = 0,
    val itemParseErrors: Int = 0,
    val inflateErrors: Int = 0,
    val lastErrorStage: String? = null,
    val lastErrorSummary: String? = null,
)

/**
 * Pure-Kotlin real-time Huya Live Danmaku WebSocket Client (`wss://cdnws.api.huya.com`).
 *
 * Verified live wire protocol:
 * 1. Connect WebSocket to `wss://cdnws.api.huya.com`.
 * 2. Send `EWSCmdC2S_RegisterReq (cmdType=1)` carrying `WSUserInfo` (`ayyuid`, `bAnonymous=true`, `lTid=topChannelId`, `lSid=subChannelId`).
 * 3. Receive `EWSCmdS2C_RegisterRsp (cmdType=2)` with `iResCode=0` ("注册成功") to confirm subscription before marking CONNECTED.
 * 4. Send `EWSCmdC2S_HeartBeatReq (cmdType=20)` immediately and every 60s; server acknowledges with `cmdType=21`.
 * 5. Decode incoming `EWSCmdS2C_MsgPushReq (cmdType=7)` and `EWSCmdS2C_MsgPushReq_V2 (cmdType=22)` frames:
 *    - `uri=1400` (`MessageNotice`) -> `LiveDanmakuKind.CHAT`
 *    - `uri=8006` (`AttendeeCountNotice`) -> `LiveDanmakuKind.POPULARITY`
 *    - Non-chat URIs (gifts/system/notices) are counted safely without breaking the session.
 *
 * Completely decoupled from ExoPlayer so danmaku network events never interrupt video playback.
 */
class HuyaLiveDanmakuClient(
    private val httpClient: OkHttpClient,
    private val wsUrl: String = HUYA_WS_URL,
    private val heartbeatIntervalMs: Long = HEARTBEAT_INTERVAL_MS,
    private val reconnectBaseDelayMs: Long = RECONNECT_BASE_DELAY_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val debugLoggingEnabled: Boolean = false,
) : LiveDanmakuClient {

    private val _connectionState = MutableStateFlow(LiveDanmakuConnectionState.IDLE)
    override val connectionState: StateFlow<LiveDanmakuConnectionState> = _connectionState.asStateFlow()

    private val _diagnostics = MutableStateFlow(HuyaDanmakuDiagnostics())
    val diagnostics: StateFlow<HuyaDanmakuDiagnostics> = _diagnostics.asStateFlow()

    private val _messages = MutableSharedFlow<LiveDanmakuMessage>(
        replay = 0,
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val messages: Flow<LiveDanmakuMessage> = _messages.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val wsClient: OkHttpClient = httpClient.newBuilder()
        .pingInterval(0L, TimeUnit.SECONDS)
        .readTimeout(0L, TimeUnit.SECONDS)
        .build()
    private val idGenerator = AtomicLong(1L)
    private val connectionGeneration = AtomicLong(0L)

    private val cmdCountsMap = ConcurrentHashMap<Int, AtomicLong>()
    private val uriCountsMap = ConcurrentHashMap<Long, AtomicLong>()
    private val lastDiagLogAtMs = AtomicLong(0L)

    @Volatile private var currentAuth: LiveDanmakuAuth? = null
    @Volatile private var currentSession: HuyaDanmakuSessionInfo? = null
    @Volatile private var activeSocket: WebSocket? = null
    @Volatile private var stopped: Boolean = true
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null

    @Volatile private var reconnectAttempts: Int = 0

    companion object {
        private const val TAG = "HuyaDanmaku"
        internal const val HUYA_WS_URL = "wss://cdnws.api.huya.com"
        private const val HEARTBEAT_INTERVAL_MS = 60_000L
        private const val RECONNECT_BASE_DELAY_MS = 1_500L
        private const val RECONNECT_MAX_DELAY_MS = 20_000L
        private const val MAX_RECONNECT_ATTEMPTS = 6
        private const val DIAG_LOG_MIN_INTERVAL_MS = 15_000L

        internal const val CMD_REGISTER_REQ = 1
        internal const val CMD_REGISTER_RSP = 2
        internal const val CMD_MSG_PUSH_REQ = 7
        internal const val CMD_REGISTER_GROUP_REQ = 16
        internal const val CMD_REGISTER_GROUP_RSP = 17
        internal const val CMD_HEARTBEAT_GROUP_REQ = 18
        internal const val CMD_HEARTBEAT_GROUP_RSP = 19
        internal const val CMD_HEARTBEAT_REQ = 20
        internal const val CMD_HEARTBEAT_RSP = 21
        internal const val CMD_MSG_PUSH_REQ_V2 = 22

        internal const val URI_MESSAGE_NOTICE = 1400L
        internal const val URI_ONLINE_COUNT = 8006L

        internal const val MAX_FRAME_BYTES = 1_048_576
        internal const val MAX_INFLATED_BYTES = 524_288

        /**
         * Resolves a validated [HuyaDanmakuSessionInfo] from [LiveDanmakuAuth].
         * Prefers the strongly-typed [LiveDanmakuAuth.huyaSession]; falls back to explicit legacy fields
         * without fabricating random IDs.
         */
        internal fun resolveSessionInfo(auth: LiveDanmakuAuth): HuyaDanmakuSessionInfo {
            auth.huyaSession?.let { return it }
            val explicitTop = auth.token.trim().toLongOrNull()?.takeIf { it > 0L } ?: 0L
            val explicitSub = auth.buvid.trim().toLongOrNull()?.takeIf { it > 0L } ?: explicitTop
            val explicitUid = auth.uid.takeIf { it > 0L } ?: 0L
            return HuyaDanmakuSessionInfo(
                inputRoomId = auth.realRoomId.takeIf { it > 0L }?.toString().orEmpty(),
                profileRoomId = auth.realRoomId.takeIf { it > 0L }?.toString().orEmpty(),
                presenterUid = explicitUid,
                ayyuid = explicitUid,
                topChannelId = explicitTop,
                subChannelId = explicitSub,
                identitySource = if (explicitUid > 0L && explicitTop > 0L) "legacy_auth" else "incomplete",
            )
        }

        /**
         * Builds binary `WebSocketCommand(iCmdType=1, vData=WSUserInfo(...))` for joining a Huya live room.
         */
        internal fun encodeRegisterUserCommand(
            ayyuid: Long,
            topSid: Long,
            subSid: Long = topSid,
        ): ByteArray {
            val effectiveSub = subSid.takeIf { it > 0L } ?: topSid
            val userInfo = TarsWriter().apply {
                writeLong(0, ayyuid)
                writeInt(1, 1) // bAnonymous = true
                writeString(2, "") // sGuid
                writeString(3, "") // sToken
                writeLong(4, topSid) // lTid
                writeLong(5, effectiveSub) // lSid
                writeLong(6, 0L) // lGroupId
                writeLong(7, 0L) // lGroupType
            }.toByteArray()
            return TarsWriter().apply {
                writeInt(0, CMD_REGISTER_REQ)
                writeBytes(1, userInfo)
            }.toByteArray()
        }

        /** Legacy helper kept for compatibility tests (`iCmdType=16`). */
        internal fun encodeRegisterGroupCommand(
            presenterUid: Long,
            channelTopId: Long = 0L,
        ): ByteArray {
            val groups = LinkedHashSet<String>(4).apply {
                if (presenterUid > 0L) {
                    add("live:$presenterUid")
                    add("chat:$presenterUid")
                }
                if (channelTopId > 0L && channelTopId != presenterUid) {
                    add("live:$channelTopId")
                    add("chat:$channelTopId")
                }
            }.toList()
            val groupReq = TarsWriter().apply {
                writeStringList(0, groups)
                writeString(1, "")
            }.toByteArray()
            return TarsWriter().apply {
                writeInt(0, CMD_REGISTER_GROUP_REQ)
                writeBytes(1, groupReq)
            }.toByteArray()
        }

        /**
         * Builds binary `WebSocketCommand(iCmdType=20)` heartbeat frame (`00 14 1d 00 0c 2c 36 00 4c`).
         */
        internal fun encodeHeartbeatCommand(): ByteArray =
            TarsWriter().apply {
                writeInt(0, CMD_HEARTBEAT_REQ)
                writeBytes(1, ByteArray(0))
                writeInt(2, 0)
                writeString(3, "")
                writeInt(4, 0)
            }.toByteArray()

        /** Convenience wrapper returning decoded messages list (used by existing unit tests). */
        internal fun decodeWebSocketCommand(
            raw: ByteArray,
            nextId: () -> Long,
        ): List<LiveDanmakuMessage> = decodeWebSocketCommandDetailed(raw, nextId).messages

        /**
         * Parses any incoming Huya `WebSocketCommand` binary frame with full stage diagnostics
         * and per-message error isolation for batch pushes.
         */
        internal fun decodeWebSocketCommandDetailed(
            raw: ByteArray,
            nextId: () -> Long,
            nowMs: () -> Long = { System.currentTimeMillis() },
        ): HuyaDecodedFrame {
            if (raw.isEmpty()) {
                throw TarsDecodeException("frame_envelope", "Empty binary frame")
            }
            if (raw.size > MAX_FRAME_BYTES) {
                throw TarsDecodeException("frame_envelope", "Frame too large (${raw.size} bytes)")
            }
            val fields = TarsReader(raw).readStructFields()
            val cmdType = (fields[0] as? Number)?.toInt()
                ?: throw TarsDecodeException("ws_command", "Missing iCmdType tag 0")
            val vData = fields[1] as? ByteArray

            return when (cmdType) {
                CMD_REGISTER_RSP -> {
                    val rsp = if (vData != null && vData.isNotEmpty()) {
                        TarsReader(vData).readStructFields()
                    } else {
                        emptyMap()
                    }
                    val resCode = (rsp[0] as? Number)?.toInt() ?: 0
                    val msg = (rsp[2] as? String).orEmpty()
                    HuyaDecodedFrame(
                        cmdType = cmdType,
                        registerAckCode = resCode,
                        registerAckMessage = msg,
                    )
                }

                CMD_HEARTBEAT_RSP, CMD_HEARTBEAT_GROUP_RSP -> {
                    HuyaDecodedFrame(cmdType = cmdType, isHeartbeatAck = true)
                }

                CMD_REGISTER_GROUP_RSP -> {
                    val rsp = if (vData != null && vData.isNotEmpty()) {
                        runCatching { TarsReader(vData).readStructFields() }.getOrDefault(emptyMap())
                    } else {
                        emptyMap()
                    }
                    val resCode = (rsp[0] as? Number)?.toInt() ?: 0
                    HuyaDecodedFrame(
                        cmdType = cmdType,
                        registerAckCode = resCode,
                        nonChatCount = 1,
                    )
                }

                CMD_MSG_PUSH_REQ -> {
                    if (vData == null || vData.isEmpty()) {
                        return HuyaDecodedFrame(cmdType = cmdType, nonChatCount = 1)
                    }
                    decodePushMessageV1Detailed(vData, nextId, nowMs)
                }

                CMD_MSG_PUSH_REQ_V2 -> {
                    if (vData == null || vData.isEmpty()) {
                        return HuyaDecodedFrame(cmdType = cmdType, nonChatCount = 1)
                    }
                    decodePushMessageV2Detailed(vData, nextId, nowMs)
                }

                else -> {
                    HuyaDecodedFrame(cmdType = cmdType, nonChatCount = 1)
                }
            }
        }

        private fun decodePushMessageV1Detailed(
            vData: ByteArray,
            nextId: () -> Long,
            nowMs: () -> Long,
        ): HuyaDecodedFrame {
            val pushFields = TarsReader(vData).readStructFields()
            val uri = (pushFields[1] as? Number)?.toLong()
                ?: throw TarsDecodeException("push_v1", "Missing iUri tag 1")
            val rawMsg = pushFields[2] as? ByteArray
                ?: return HuyaDecodedFrame(cmdType = CMD_MSG_PUSH_REQ, urisObserved = listOf(uri), nonChatCount = 1)
            val protocolId = (pushFields[3] as? Number)?.toInt() ?: 0

            val (payload, inflateErr) = maybeDecompress(rawMsg, protocolId)
            if (inflateErr != null) {
                return HuyaDecodedFrame(
                    cmdType = CMD_MSG_PUSH_REQ,
                    urisObserved = listOf(uri),
                    inflateErrors = 1,
                    lastErrorStage = "push_v1_inflate",
                    lastErrorSummary = inflateErr,
                )
            }

            return when (uri) {
                URI_MESSAGE_NOTICE -> {
                    val msg = decodeMessageNotice(payload, nextId, nowMs)
                    if (msg != null) {
                        HuyaDecodedFrame(
                            cmdType = CMD_MSG_PUSH_REQ,
                            messages = listOf(msg),
                            urisObserved = listOf(uri),
                        )
                    } else {
                        HuyaDecodedFrame(cmdType = CMD_MSG_PUSH_REQ, urisObserved = listOf(uri), nonChatCount = 1)
                    }
                }
                URI_ONLINE_COUNT -> {
                    val popMsg = decodeOnlineCountNotice(payload, nextId, nowMs)
                    if (popMsg != null) {
                        HuyaDecodedFrame(
                            cmdType = CMD_MSG_PUSH_REQ,
                            messages = listOf(popMsg),
                            urisObserved = listOf(uri),
                        )
                    } else {
                        HuyaDecodedFrame(cmdType = CMD_MSG_PUSH_REQ, urisObserved = listOf(uri), nonChatCount = 1)
                    }
                }
                else -> {
                    HuyaDecodedFrame(cmdType = CMD_MSG_PUSH_REQ, urisObserved = listOf(uri), nonChatCount = 1)
                }
            }
        }

        private fun decodePushMessageV2Detailed(
            vData: ByteArray,
            nextId: () -> Long,
            nowMs: () -> Long,
        ): HuyaDecodedFrame {
            val v2Fields = TarsReader(vData).readStructFields()
            val items = v2Fields[1] as? List<*>
                ?: return HuyaDecodedFrame(cmdType = CMD_MSG_PUSH_REQ_V2, nonChatCount = 1)

            val out = ArrayList<LiveDanmakuMessage>(items.size.coerceAtMost(32))
            val uris = ArrayList<Long>(items.size.coerceAtMost(32))
            var nonChat = 0
            var itemErrors = 0
            var inflateErrors = 0
            var lastErrStage: String? = null
            var lastErrSummary: String? = null

            for (elem in items) {
                try {
                    @Suppress("UNCHECKED_CAST")
                    val itemMap = elem as? Map<Int, Any?> ?: continue
                    val uri = (itemMap[0] as? Number)?.toLong() ?: continue
                    uris += uri
                    val rawMsg = itemMap[1] as? ByteArray
                    if (rawMsg == null) {
                        nonChat++
                        continue
                    }
                    val protocolId = (itemMap[3] as? Number)?.toInt() ?: 0
                    val (payload, inflateErr) = maybeDecompress(rawMsg, protocolId)
                    if (inflateErr != null) {
                        inflateErrors++
                        lastErrStage = "push_v2_inflate"
                        lastErrSummary = inflateErr
                        continue
                    }
                    when (uri) {
                        URI_MESSAGE_NOTICE -> {
                            val msg = decodeMessageNotice(payload, nextId, nowMs)
                            if (msg != null) out += msg else nonChat++
                        }
                        URI_ONLINE_COUNT -> {
                            val popMsg = decodeOnlineCountNotice(payload, nextId, nowMs)
                            if (popMsg != null) out += popMsg else nonChat++
                        }
                        else -> nonChat++
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    itemErrors++
                    lastErrStage = "push_v2_item"
                    lastErrSummary = "${t.javaClass.simpleName}: ${t.message.orEmpty().take(80)}"
                }
            }

            return HuyaDecodedFrame(
                cmdType = CMD_MSG_PUSH_REQ_V2,
                messages = out,
                urisObserved = uris,
                nonChatCount = nonChat,
                itemParseErrors = itemErrors,
                inflateErrors = inflateErrors,
                lastErrorStage = lastErrStage,
                lastErrorSummary = lastErrSummary,
            )
        }

        internal fun decodeMessageNotice(
            payload: ByteArray,
            nextId: () -> Long,
            nowMs: () -> Long = { System.currentTimeMillis() },
        ): LiveDanmakuMessage? {
            if (payload.isEmpty()) return null
            val notice = TarsReader(payload).readStructFields()
            val rawContent = (notice[3] as? String).orEmpty()
            val content = sanitizeDanmakuText(rawContent)
            if (content.isBlank()) return null

            @Suppress("UNCHECKED_CAST")
            val sender = notice[0] as? Map<Int, Any?>
            val rawNick = (sender?.get(2) as? String).orEmpty()
            val nick = sanitizeDanmakuText(rawNick).ifBlank { "虎牙观众" }

            @Suppress("UNCHECKED_CAST")
            val format = notice[6] as? Map<Int, Any?>
            val colorRgb = extractBulletColorRgb(format)

            return LiveDanmakuMessage(
                id = nextId(),
                kind = LiveDanmakuKind.CHAT,
                userName = nick,
                text = content,
                colorRgb = colorRgb,
                receivedAtMs = nowMs(),
            )
        }

        internal fun decodeOnlineCountNotice(
            payload: ByteArray,
            nextId: () -> Long,
            nowMs: () -> Long = { System.currentTimeMillis() },
        ): LiveDanmakuMessage? {
            if (payload.isEmpty()) return null
            val fields = TarsReader(payload).readStructFields()
            val online = (fields[0] as? Number)?.toLong() ?: 0L
            if (online <= 0L) return null
            return LiveDanmakuMessage(
                id = nextId(),
                kind = LiveDanmakuKind.POPULARITY,
                popularity = online,
                receivedAtMs = nowMs(),
            )
        }

        /**
         * Extracts bullet font color from Huya `BulletFormat`:
         * - Tag 0 = `iFontColor` (positive 24-bit RGB, or -1 for default white)
         * - Tag 6 = `vColor` (optional RGB palette list when tag 0 is -1)
         */
        internal fun extractBulletColorRgb(format: Map<Int, Any?>?): Int {
            if (format == null) return 0xFFFFFF
            val primary = (format[0] as? Number)?.toInt() ?: -1
            if (primary > 0) return primary and 0xFFFFFF
            val palette = format[6] as? List<*>
            val paletteColor = (palette?.firstOrNull() as? Number)?.toInt() ?: -1
            if (paletteColor > 0) return paletteColor and 0xFFFFFF
            return 0xFFFFFF
        }

        internal fun sanitizeDanmakuText(raw: String): String {
            if (raw.isEmpty()) return ""
            val sb = StringBuilder(raw.length)
            for (ch in raw) {
                when {
                    ch == '\n' || ch == '\r' || ch == '\t' -> sb.append(' ')
                    ch.code < 0x20 || ch.code == 0x7F -> continue
                    else -> sb.append(ch)
                }
            }
            return sb.toString().trim()
        }

        /**
         * Checks RFC 1950 zlib stream header validity (deflate method=8, valid FCHECK mod 31 == 0).
         */
        internal fun isValidZlibHeader(bytes: ByteArray): Boolean {
            if (bytes.size < 2) return false
            val cmf = bytes[0].toInt() and 0xFF
            val flg = bytes[1].toInt() and 0xFF
            val cm = cmf and 0x0F
            val cinfo = (cmf ushr 4) and 0x0F
            if (cm != 8 || cinfo > 7) return false
            return ((cmf shl 8) or flg) % 31 == 0
        }

        /**
         * Decompresses payload ONLY when protocol flag indicates zlib compression (`protocolId == 1`)
         * or a valid RFC 1950 zlib header is present.
         * Returns `(payload, errorSummaryOrNull)`.
         */
        internal fun maybeDecompress(
            raw: ByteArray,
            protocolId: Int,
        ): Pair<ByteArray, String?> {
            val headerLooksZlib = isValidZlibHeader(raw)
            val explicitlyCompressed = protocolId == 1
            if (!explicitlyCompressed && !headerLooksZlib) {
                return raw to null
            }
            val inflated = inflateBounded(raw)
            if (inflated != null) {
                return inflated to null
            }
            // If only heuristically matched zlib header, fall back cleanly to raw bytes (might be coincidental Tars bytes)
            if (!explicitlyCompressed) {
                return raw to null
            }
            return raw to "zlib inflate failed (protocolId=$protocolId, len=${raw.size})"
        }

        internal fun inflateBounded(compressed: ByteArray): ByteArray? {
            if (compressed.isEmpty() || compressed.size > MAX_FRAME_BYTES) return null
            val inflater = Inflater()
            return try {
                inflater.setInput(compressed)
                val out = ByteArrayOutputStream(minOf(compressed.size * 2, 4096))
                val buf = ByteArray(1024)
                var totalOut = 0
                var iterations = 0
                while (!inflater.finished() && iterations < 1024) {
                    iterations++
                    val count = inflater.inflate(buf)
                    if (count > 0) {
                        totalOut += count
                        if (totalOut > MAX_INFLATED_BYTES) {
                            return null
                        }
                        out.write(buf, 0, count)
                    } else if (inflater.needsInput() || inflater.needsDictionary()) {
                        break
                    }
                }
                if (out.size() > 0 && inflater.finished()) out.toByteArray() else null
            } catch (_: DataFormatException) {
                null
            } finally {
                inflater.end()
            }
        }
    }

    override fun start(auth: LiveDanmakuAuth) {
        val session = resolveSessionInfo(auth)
        currentAuth = auth
        currentSession = session
        stopped = false
        reconnectAttempts = 0
        reconnectJob?.cancel()
        heartbeatJob?.cancel()
        cmdCountsMap.clear()
        uriCountsMap.clear()

        if (!session.isComplete) {
            val gen = connectionGeneration.incrementAndGet()
            activeSocket?.cancel()
            activeSocket = null
            _connectionState.value = LiveDanmakuConnectionState.DISCONNECTED
            _diagnostics.value = HuyaDanmakuDiagnostics(
                roomIdentityType = session.identitySource,
                identityComplete = false,
                roomId = session.profileRoomId.ifBlank { session.inputRoomId },
                topChannelId = session.topChannelId,
                subChannelId = session.subChannelId,
                stage = HuyaDanmakuStage.ERROR,
                publicState = LiveDanmakuConnectionState.DISCONNECTED,
                lastFailureStage = "identity_validation",
                lastFailureSummary = "Missing Huya room channel/presenter identity (gen=$gen)",
                disconnectReason = "identity_incomplete",
            )
            return
        }

        _diagnostics.value = HuyaDanmakuDiagnostics(
            roomIdentityType = session.identitySource,
            identityComplete = true,
            roomId = session.profileRoomId.ifBlank { session.inputRoomId },
            topChannelId = session.effectiveTopSid,
            subChannelId = session.effectiveSubSid,
            stage = HuyaDanmakuStage.CONNECTING,
            publicState = LiveDanmakuConnectionState.CONNECTING,
        )
        connectSocket(session)
    }

    /**
     * Manual danmaku-only reconnect without touching ExoPlayer or clearing room identity.
     */
    fun reconnect() {
        val auth = currentAuth ?: return
        start(auth)
    }

    /**
     * Resumes danmaku connection if app returns to foreground and socket dropped while backgrounded.
     */
    fun resumeIfDisconnected() {
        val auth = currentAuth ?: return
        if (stopped) return
        val stage = _diagnostics.value.stage
        if (stage == HuyaDanmakuStage.DISCONNECTED || stage == HuyaDanmakuStage.ERROR) {
            start(auth)
        }
    }

    override fun stop() {
        stopped = true
        connectionGeneration.incrementAndGet()
        heartbeatJob?.cancel()
        heartbeatJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        val sock = activeSocket
        activeSocket = null
        runCatching { sock?.close(1000, "closed") }
        _connectionState.value = LiveDanmakuConnectionState.STOPPED
        _diagnostics.update {
            it.copy(
                stage = HuyaDanmakuStage.STOPPED,
                publicState = LiveDanmakuConnectionState.STOPPED,
                disconnectReason = "user_stopped",
            )
        }
    }

    /** UI diagnostic instrumentation hooks (lightweight, non-blocking). */
    fun recordChatRoomReceived() {
        _diagnostics.update { it.copy(chatRoomReceivedCount = it.chatRoomReceivedCount + 1L) }
    }

    fun recordOverlayReceived() {
        _diagnostics.update { it.copy(overlayReceivedCount = it.overlayReceivedCount + 1L) }
    }

    fun recordOverlayRendered() {
        _diagnostics.update { it.copy(overlayRenderedCount = it.overlayRenderedCount + 1L) }
    }

    fun recordOverlayFiltered() {
        _diagnostics.update { it.copy(overlayFilteredCount = it.overlayFilteredCount + 1L) }
    }

    private fun connectSocket(session: HuyaDanmakuSessionInfo) {
        if (stopped) return
        val gen = connectionGeneration.incrementAndGet()
        activeSocket?.cancel()
        activeSocket = null
        heartbeatJob?.cancel()
        heartbeatJob = null

        val isRetry = reconnectAttempts > 0
        val nextPublic = if (isRetry) LiveDanmakuConnectionState.RECONNECTING else LiveDanmakuConnectionState.CONNECTING
        val nextStage = if (isRetry) HuyaDanmakuStage.RECONNECTING else HuyaDanmakuStage.CONNECTING
        _connectionState.value = nextPublic
        _diagnostics.update {
            it.copy(
                wsConnectAttempts = it.wsConnectAttempts + 1L,
                stage = nextStage,
                publicState = nextPublic,
                registerSendOk = false,
                registerAckReceived = false,
                registerAckCode = null,
                reconnectAttempts = reconnectAttempts,
            )
        }

        val req = Request.Builder()
            .url(wsUrl)
            .header("Origin", "https://www.huya.com")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
            )
            .build()

        val socket = wsClient.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (!isGenerationActive(gen)) {
                        runCatching { webSocket.close(1000, "stale_generation") }
                        return
                    }
                    // Do NOT mark CONNECTED here! Wait for server RegisterRsp (cmdType=2) or valid push data.
                    _diagnostics.update {
                        it.copy(
                            wsOpenCount = it.wsOpenCount + 1L,
                            stage = HuyaDanmakuStage.SOCKET_OPEN,
                            disconnectReason = "",
                        )
                    }

                    val regPayload = encodeRegisterUserCommand(
                        ayyuid = session.effectiveAyyuid,
                        topSid = session.effectiveTopSid,
                        subSid = session.effectiveSubSid,
                    )
                    val regSent = runCatching { webSocket.send(regPayload.toByteString()) }.getOrDefault(false)
                    if (!regSent) {
                        _diagnostics.update {
                            it.copy(
                                stage = HuyaDanmakuStage.ERROR,
                                registerSendOk = false,
                                lastFailureStage = "register_send",
                                lastFailureSummary = "WebSocket.send(RegisterReq) returned false",
                                disconnectReason = "register_send_failed",
                            )
                        }
                        runCatching { webSocket.cancel() }
                        scheduleReconnect(gen, "register_send_failed")
                        return
                    }

                    val hbPayload = encodeHeartbeatCommand()
                    val hbSent = runCatching { webSocket.send(hbPayload.toByteString()) }.getOrDefault(false)
                    _diagnostics.update {
                        it.copy(
                            stage = HuyaDanmakuStage.SUBSCRIBING,
                            registerSendOk = true,
                            heartbeatSentCount = it.heartbeatSentCount + if (hbSent) 1L else 0L,
                        )
                    }
                    startHeartbeat(webSocket, gen)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (!isGenerationActive(gen)) return
                    _diagnostics.update { it.copy(textFramesReceived = it.textFramesReceived + 1L) }
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    if (!isGenerationActive(gen)) return
                    handleBinaryFrame(gen, bytes.toByteArray())
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    runCatching { webSocket.close(code, reason) }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (!isGenerationActive(gen)) return
                    heartbeatJob?.cancel()
                    scheduleReconnect(gen, "ws_closed:$code")
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (!isGenerationActive(gen)) return
                    heartbeatJob?.cancel()
                    val reason = "ws_failure:${t.javaClass.simpleName}${response?.code?.let { "($it)" }.orEmpty()}"
                    scheduleReconnect(gen, reason)
                }
            },
        )
        if (isGenerationActive(gen)) {
            activeSocket = socket
        } else {
            runCatching { socket.cancel() }
        }
    }

    /**
     * Exposed internally so unit tests can feed captured/synthetic frames directly into the client state machine.
     */
    internal fun handleIncomingBinaryForTest(raw: ByteArray) {
        val gen = connectionGeneration.get()
        if (stopped) {
            stopped = false
        }
        handleBinaryFrame(gen, raw)
    }

    private fun handleBinaryFrame(gen: Long, raw: ByteArray) {
        if (!isGenerationActive(gen)) return
        val decoded = try {
            decodeWebSocketCommandDetailed(raw = raw, nextId = { idGenerator.getAndIncrement() }, nowMs = clockMs)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val stage = if (t is TarsDecodeException) t.stage else "frame_decode"
            val summary = "${t.javaClass.simpleName}: ${t.message.orEmpty().take(90)} (len=${raw.size})"
            _diagnostics.update {
                it.copy(
                    binaryFramesReceived = it.binaryFramesReceived + 1L,
                    parseFailureCount = it.parseFailureCount + 1L,
                    lastFailureStage = stage,
                    lastFailureSummary = summary,
                )
            }
            maybeLogRateLimitedDiagnostics()
            return
        }

        cmdCountsMap.computeIfAbsent(decoded.cmdType) { AtomicLong(0L) }.incrementAndGet()
        decoded.urisObserved.forEach { uri ->
            uriCountsMap.computeIfAbsent(uri) { AtomicLong(0L) }.incrementAndGet()
        }

        var chatCountDelta = 0L
        var popCountDelta = 0L
        var emitSuccessDelta = 0L
        var emitDroppedDelta = 0L
        val now = clockMs()

        for (msg in decoded.messages) {
            when (msg.kind) {
                LiveDanmakuKind.CHAT -> chatCountDelta++
                LiveDanmakuKind.POPULARITY -> popCountDelta++
                else -> Unit
            }
            if (_messages.tryEmit(msg)) {
                emitSuccessDelta++
            } else {
                emitDroppedDelta++
            }
        }

        // Handle RegisterRsp (cmdType=2) confirmation or rejection
        val ackCode = decoded.registerAckCode
        val registerConfirmedNow = decoded.cmdType == CMD_REGISTER_RSP && ackCode == 0
        val registerRejectedNow = decoded.cmdType == CMD_REGISTER_RSP && ackCode != null && ackCode != 0
        val businessDataReceived = decoded.cmdType == CMD_MSG_PUSH_REQ || decoded.cmdType == CMD_MSG_PUSH_REQ_V2

        if (registerConfirmedNow || (businessDataReceived && _connectionState.value != LiveDanmakuConnectionState.CONNECTED)) {
            reconnectAttempts = 0
            _connectionState.value = LiveDanmakuConnectionState.CONNECTED
        }

        _diagnostics.update { prev ->
            val nextStage = when {
                registerRejectedNow -> HuyaDanmakuStage.ERROR
                chatCountDelta > 0L -> HuyaDanmakuStage.RECEIVING
                registerConfirmedNow && prev.stage != HuyaDanmakuStage.RECEIVING -> HuyaDanmakuStage.SUBSCRIBED
                businessDataReceived && prev.stage in setOf(
                    HuyaDanmakuStage.CONNECTING,
                    HuyaDanmakuStage.SOCKET_OPEN,
                    HuyaDanmakuStage.SUBSCRIBING,
                    HuyaDanmakuStage.RECONNECTING,
                ) -> HuyaDanmakuStage.SUBSCRIBED
                else -> prev.stage
            }
            prev.copy(
                binaryFramesReceived = prev.binaryFramesReceived + 1L,
                stage = nextStage,
                publicState = _connectionState.value,
                registerAckReceived = prev.registerAckReceived || registerConfirmedNow,
                registerAckCode = if (decoded.cmdType == CMD_REGISTER_RSP) ackCode else prev.registerAckCode,
                heartbeatAckCount = prev.heartbeatAckCount + if (decoded.isHeartbeatAck) 1L else 0L,
                cmdTypeCounts = cmdCountsMap.mapValues { it.value.get() },
                uriCounts = uriCountsMap.mapValues { it.value.get() },
                validChatCount = prev.validChatCount + chatCountDelta,
                popularityUpdateCount = prev.popularityUpdateCount + popCountDelta,
                nonChatFrameCount = prev.nonChatFrameCount + decoded.nonChatCount,
                parseFailureCount = prev.parseFailureCount + decoded.itemParseErrors,
                inflateFailureCount = prev.inflateFailureCount + decoded.inflateErrors,
                lastFailureStage = decoded.lastErrorStage ?: prev.lastFailureStage,
                lastFailureSummary = decoded.lastErrorSummary ?: prev.lastFailureSummary,
                sharedFlowEmitSuccessCount = prev.sharedFlowEmitSuccessCount + emitSuccessDelta,
                sharedFlowEmitDroppedCount = prev.sharedFlowEmitDroppedCount + emitDroppedDelta,
                lastValidMessageAtMs = if (chatCountDelta > 0L || popCountDelta > 0L) now else prev.lastValidMessageAtMs,
                reconnectAttempts = reconnectAttempts,
            )
        }

        if (registerRejectedNow) {
            scheduleReconnect(gen, "register_rejected:$ackCode")
        }
        maybeLogRateLimitedDiagnostics()
    }

    private fun startHeartbeat(webSocket: WebSocket, gen: Long) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && isGenerationActive(gen)) {
                delay(heartbeatIntervalMs)
                if (!isGenerationActive(gen)) break
                val sent = runCatching { webSocket.send(encodeHeartbeatCommand().toByteString()) }.getOrDefault(false)
                if (sent) {
                    _diagnostics.update { it.copy(heartbeatSentCount = it.heartbeatSentCount + 1L) }
                } else {
                    _diagnostics.update {
                        it.copy(
                            lastFailureStage = "heartbeat_send",
                            lastFailureSummary = "WebSocket.send(HeartBeatReq) returned false",
                        )
                    }
                    runCatching { webSocket.cancel() }
                    scheduleReconnect(gen, "heartbeat_send_failed")
                    break
                }
            }
        }
    }

    private fun scheduleReconnect(expectedGen: Long, reason: String) {
        if (!isGenerationActive(expectedGen)) return
        val session = currentSession ?: return
        if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
            _connectionState.value = LiveDanmakuConnectionState.DISCONNECTED
            _diagnostics.update {
                it.copy(
                    stage = HuyaDanmakuStage.DISCONNECTED,
                    publicState = LiveDanmakuConnectionState.DISCONNECTED,
                    disconnectReason = reason,
                    reconnectAttempts = reconnectAttempts,
                )
            }
            return
        }
        reconnectAttempts++
        val exp = (reconnectAttempts - 1).coerceAtMost(4)
        val base = (reconnectBaseDelayMs * (1L shl exp)).coerceAtMost(RECONNECT_MAX_DELAY_MS)
        val jitter = Random.nextLong(0L, (base / 4L).coerceAtLeast(1L))
        val delayMs = (base + jitter).coerceAtMost(RECONNECT_MAX_DELAY_MS)

        _connectionState.value = LiveDanmakuConnectionState.RECONNECTING
        _diagnostics.update {
            it.copy(
                stage = HuyaDanmakuStage.RECONNECTING,
                publicState = LiveDanmakuConnectionState.RECONNECTING,
                disconnectReason = reason,
                reconnectAttempts = reconnectAttempts,
            )
        }
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            if (isGenerationActive(expectedGen)) {
                connectSocket(session)
            }
        }
    }

    private fun isGenerationActive(gen: Long): Boolean = !stopped && connectionGeneration.get() == gen

    private fun maybeLogRateLimitedDiagnostics() {
        if (!debugLoggingEnabled) return
        val now = clockMs()
        val prev = lastDiagLogAtMs.get()
        if (now - prev < DIAG_LOG_MIN_INTERVAL_MS) return
        if (lastDiagLogAtMs.compareAndSet(prev, now)) {
            runCatching { Log.d(TAG, _diagnostics.value.toCompactSummary()) }
        }
    }
}

/**
 * Minimal, self-contained Tars (JCE) binary writer supporting Huya WebSocket command framing.
 */
internal class TarsWriter {
    private val out = ByteArrayOutputStream(128)

    companion object {
        const val TYPE_BYTE = 0
        const val TYPE_SHORT = 1
        const val TYPE_INT = 2
        const val TYPE_LONG = 3
        const val TYPE_FLOAT = 4
        const val TYPE_DOUBLE = 5
        const val TYPE_STRING1 = 6
        const val TYPE_STRING4 = 7
        const val TYPE_MAP = 8
        const val TYPE_LIST = 9
        const val TYPE_STRUCT_BEGIN = 10
        const val TYPE_STRUCT_END = 11
        const val TYPE_ZERO_TAG = 12
        const val TYPE_SIMPLE_LIST = 13
    }

    fun writeHead(tag: Int, type: Int) {
        require(tag in 0..255) { "Tars tag out of range: $tag" }
        if (tag < 15) {
            out.write((tag shl 4) or (type and 0x0F))
        } else {
            out.write(0xF0 or (type and 0x0F))
            out.write(tag and 0xFF)
        }
    }

    fun writeInt(tag: Int, value: Int) {
        when {
            value == 0 -> writeHead(tag, TYPE_ZERO_TAG)
            value in Byte.MIN_VALUE..Byte.MAX_VALUE -> {
                writeHead(tag, TYPE_BYTE)
                out.write(value and 0xFF)
            }
            value in Short.MIN_VALUE..Short.MAX_VALUE -> {
                writeHead(tag, TYPE_SHORT)
                out.write((value ushr 8) and 0xFF)
                out.write(value and 0xFF)
            }
            else -> {
                writeHead(tag, TYPE_INT)
                val bb = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(value)
                out.write(bb.array())
            }
        }
    }

    fun writeLong(tag: Int, value: Long) {
        if (value in Int.MIN_VALUE..Int.MAX_VALUE) {
            writeInt(tag, value.toInt())
        } else {
            writeHead(tag, TYPE_LONG)
            val bb = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(value)
            out.write(bb.array())
        }
    }

    fun writeFloat(tag: Int, value: Float) {
        writeHead(tag, TYPE_FLOAT)
        val bb = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putFloat(value)
        out.write(bb.array())
    }

    fun writeDouble(tag: Int, value: Double) {
        writeHead(tag, TYPE_DOUBLE)
        val bb = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putDouble(value)
        out.write(bb.array())
    }

    fun writeString(tag: Int, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        if (bytes.size <= 255) {
            writeHead(tag, TYPE_STRING1)
            out.write(bytes.size)
        } else {
            writeHead(tag, TYPE_STRING4)
            val bb = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(bytes.size)
            out.write(bb.array())
        }
        out.write(bytes)
    }

    fun writeBytes(tag: Int, bytes: ByteArray) {
        writeHead(tag, TYPE_SIMPLE_LIST)
        writeHead(0, TYPE_BYTE)
        writeInt(0, bytes.size)
        out.write(bytes)
    }

    fun writeStringList(tag: Int, items: List<String>) {
        writeHead(tag, TYPE_LIST)
        writeInt(0, items.size)
        items.forEach { writeString(0, it) }
    }

    fun writeStruct(tag: Int, block: TarsWriter.() -> Unit) {
        writeHead(tag, TYPE_STRUCT_BEGIN)
        block()
        writeHead(0, TYPE_STRUCT_END)
    }

    fun toByteArray(): ByteArray = out.toByteArray()
}

/**
 * Hardened Tars (JCE) binary reader for decoding Huya frames safely with strict bounds,
 * nesting-depth limits, container size limits, and safe UTF-8 replacement decoding.
 */
internal class TarsReader(private val data: ByteArray) {
    private var pos = 0

    companion object {
        private const val MAX_NESTING_DEPTH = 16
        private const val MAX_CONTAINER_ITEMS = 4096
        private const val MAX_FIELD_BYTES = 524_288
    }

    fun readStructFields(stopOnStructEnd: Boolean = false, depth: Int = 0): Map<Int, Any?> {
        if (depth > MAX_NESTING_DEPTH) {
            throw TarsDecodeException("tars_depth", "Struct nesting depth exceeded $MAX_NESTING_DEPTH")
        }
        val result = LinkedHashMap<Int, Any?>()
        while (pos < data.size) {
            val (tag, type) = readHead()
            if (type == TarsWriter.TYPE_STRUCT_END) {
                if (stopOnStructEnd) return result else continue
            }
            val value = readValue(type, depth)
            result[tag] = value
        }
        if (stopOnStructEnd) {
            throw TarsDecodeException("tars_struct", "Unexpected EOF before STRUCT_END at depth=$depth")
        }
        return result
    }

    private fun readHead(): Pair<Int, Int> {
        ensureRemaining(1, "read_head")
        val b = data[pos++].toInt() and 0xFF
        val type = b and 0x0F
        val high = (b ushr 4) and 0x0F
        val tag = if (high == 15) {
            ensureRemaining(1, "read_ext_tag")
            data[pos++].toInt() and 0xFF
        } else {
            high
        }
        return tag to type
    }

    private fun readValue(type: Int, depth: Int): Any? = when (type) {
        TarsWriter.TYPE_ZERO_TAG -> 0L
        TarsWriter.TYPE_BYTE -> {
            ensureRemaining(1, "read_byte")
            data[pos++].toLong()
        }
        TarsWriter.TYPE_SHORT -> readShort().toLong()
        TarsWriter.TYPE_INT -> readInt().toLong()
        TarsWriter.TYPE_LONG -> readLong()
        TarsWriter.TYPE_FLOAT -> Float.fromBits(readInt())
        TarsWriter.TYPE_DOUBLE -> Double.fromBits(readLong())
        TarsWriter.TYPE_STRING1 -> {
            ensureRemaining(1, "read_string1_len")
            val len = data[pos++].toInt() and 0xFF
            readUtf8Safe(len)
        }
        TarsWriter.TYPE_STRING4 -> {
            val len = readInt()
            if (len < 0 || len > MAX_FIELD_BYTES) {
                throw TarsDecodeException("read_string4", "Invalid string4 length: $len")
            }
            readUtf8Safe(len)
        }
        TarsWriter.TYPE_STRUCT_BEGIN -> readStructFields(stopOnStructEnd = true, depth = depth + 1)
        TarsWriter.TYPE_SIMPLE_LIST -> {
            val (_, elemType) = readHead()
            if (elemType != TarsWriter.TYPE_BYTE) {
                throw TarsDecodeException("read_simple_list", "Unsupported SimpleList element type: $elemType")
            }
            val len = readIntField()
            if (len < 0 || len > MAX_FIELD_BYTES) {
                throw TarsDecodeException("read_simple_list", "Invalid SimpleList length: $len")
            }
            ensureRemaining(len, "read_simple_list_body")
            val slice = data.copyOfRange(pos, pos + len)
            pos += len
            slice
        }
        TarsWriter.TYPE_LIST -> {
            val size = readIntField()
            if (size < 0 || size > MAX_CONTAINER_ITEMS) {
                throw TarsDecodeException("read_list", "Invalid List size: $size")
            }
            val list = ArrayList<Any?>(size.coerceAtMost(64))
            repeat(size) {
                val (_, elemType) = readHead()
                list += readValue(elemType, depth + 1)
            }
            list
        }
        TarsWriter.TYPE_MAP -> {
            val size = readIntField()
            if (size < 0 || size > MAX_CONTAINER_ITEMS) {
                throw TarsDecodeException("read_map", "Invalid Map size: $size")
            }
            val map = LinkedHashMap<Any?, Any?>(size.coerceAtMost(64))
            repeat(size) {
                val (_, kType) = readHead()
                val k = readValue(kType, depth + 1)
                val (_, vType) = readHead()
                val v = readValue(vType, depth + 1)
                map[k] = v
            }
            map
        }
        else -> throw TarsDecodeException("read_value", "Unknown Tars wire type: $type at pos=$pos")
    }

    private fun readIntField(): Int {
        val (_, type) = readHead()
        return when (type) {
            TarsWriter.TYPE_ZERO_TAG -> 0
            TarsWriter.TYPE_BYTE -> {
                ensureRemaining(1, "read_int_field_byte")
                data[pos++].toInt()
            }
            TarsWriter.TYPE_SHORT -> readShort().toInt()
            TarsWriter.TYPE_INT -> readInt()
            TarsWriter.TYPE_LONG -> readLong().toInt()
            else -> throw TarsDecodeException("read_int_field", "Expected integer type, got $type")
        }
    }

    private fun readShort(): Short {
        ensureRemaining(2, "read_short")
        val v = ByteBuffer.wrap(data, pos, 2).order(ByteOrder.BIG_ENDIAN).short
        pos += 2
        return v
    }

    private fun readInt(): Int {
        ensureRemaining(4, "read_int")
        val v = ByteBuffer.wrap(data, pos, 4).order(ByteOrder.BIG_ENDIAN).int
        pos += 4
        return v
    }

    private fun readLong(): Long {
        ensureRemaining(8, "read_long")
        val v = ByteBuffer.wrap(data, pos, 8).order(ByteOrder.BIG_ENDIAN).long
        pos += 8
        return v
    }

    private fun readUtf8Safe(len: Int): String {
        ensureRemaining(len, "read_utf8")
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
        val str = try {
            decoder.decode(ByteBuffer.wrap(data, pos, len)).toString()
        } catch (_: CharacterCodingException) {
            String(data, pos, len, Charsets.UTF_8)
        }
        pos += len
        return str
    }

    private fun ensureRemaining(needed: Int, stage: String) {
        if (needed < 0 || pos + needed > data.size) {
            throw TarsDecodeException(stage, "Truncated input: need $needed bytes at pos=$pos, total=${data.size}")
        }
    }
}
