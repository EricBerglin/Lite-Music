package com.bilipure.music.core.live.twitch

import com.bilipure.music.core.ai.DeepSeekClient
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
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * Official Anonymous Read-Only Twitch Chat Client over IRC WebSocket (`wss://irc-ws.chat.twitch.tv:443`).
 * - Requires ZERO Twitch user login or OAuth token (`NICK justinfan<digits>` read-only guest session)
 * - Requests `twitch.tv/tags twitch.tv/commands` for real nickname colors, badges, and official Twitch emotes
 * - Automatic exponential-backoff reconnect, PING/PONG keepalive, keyword filter, and optional user-enabled
 *   AI real-time translation (EN/JA/KO -> ZH via configured DeepSeekClient; OFF by default!).
 */
class TwitchChatClient(
    private val deepSeekClient: DeepSeekClient? = null,
) : LiveDanmakuClient {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val wsClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val _connectionState = MutableStateFlow(LiveDanmakuConnectionState.IDLE)
    override val connectionState: StateFlow<LiveDanmakuConnectionState> = _connectionState.asStateFlow()

    private val _messages = MutableSharedFlow<LiveDanmakuMessage>(extraBufferCapacity = 128)
    override val messages: Flow<LiveDanmakuMessage> = _messages.asSharedFlow()

    private val _twitchMessages = MutableSharedFlow<TwitchChatMessage>(extraBufferCapacity = 128)
    val twitchMessages: Flow<TwitchChatMessage> = _twitchMessages.asSharedFlow()

    private val _chatNotices = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val chatNotices: Flow<String> = _chatNotices.asSharedFlow()

    private val stopped = AtomicBoolean(true)
    private val seqId = AtomicLong(1L)

    @Volatile
    private var activeWebSocket: WebSocket? = null

    @Volatile
    private var currentChannel: String = ""

    @Volatile
    private var activeAuthLogin: String? = null

    @Volatile
    private var activeOAuthToken: String? = null

    @Volatile
    var isAuthenticated: Boolean = false
        private set

    @Volatile
    private var reconnectAttempts: Int = 0

    @Volatile
    var blockedKeywords: Set<String> = emptySet()

    @Volatile
    var aiTranslateEnabled: Boolean = false

    private var reconnectJob: Job? = null

    /**
     * Connects to a Twitch channel chat room. Uses authenticated IRC when `authLogin` +
     * `oauthAccessToken` (with `chat:edit` scope) are provided, otherwise falls back to
     * anonymous read-only mode.
     */
    fun startChannel(
        channelLogin: String,
        authLogin: String? = null,
        oauthAccessToken: String? = null,
    ) {
        val clean = TwitchPlaybackAdapter.normalizeChannelLogin(channelLogin)
        if (!TwitchPlaybackAdapter.isValidChannelLogin(clean)) return
        stop()
        currentChannel = clean
        activeAuthLogin = authLogin?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        activeOAuthToken = oauthAccessToken?.trim()?.removePrefix("oauth:")?.takeIf { it.isNotBlank() }
        stopped.set(false)
        reconnectAttempts = 0
        openSocket(clean)
    }

    fun sendMessage(text: String, displayName: String? = null): Result<Unit> {
        val clean = text.replace('\r', ' ').replace('\n', ' ').trim().take(500)
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("消息不能为空"))
        val channel = currentChannel
        val ws = activeWebSocket
        if (channel.isBlank() || ws == null || _connectionState.value != LiveDanmakuConnectionState.CONNECTED) {
            return Result.failure(IllegalStateException("聊天室尚未连接，请稍后重试"))
        }
        if (!isAuthenticated) {
            return Result.failure(IllegalStateException("当前未获得聊天发言权限，请先重新授权"))
        }
        val sent = ws.send("PRIVMSG #$channel :$clean")
        if (!sent) {
            return Result.failure(IllegalStateException("消息发送失败，请重试"))
        }
        val senderName = displayName?.trim()?.takeIf { it.isNotBlank() } ?: activeAuthLogin ?: "我"
        val localMsg = TwitchChatMessage(
            id = "self_${seqId.getAndIncrement()}_${System.currentTimeMillis()}",
            userName = senderName,
            text = clean,
            colorRgb = TWITCH_BRAND_COLOR_HEX.toInt(),
            receivedAtMs = System.currentTimeMillis(),
        )
        emitMessage(localMsg)
        return Result.success(Unit)
    }

    override fun start(auth: LiveDanmakuAuth) {
        val channel = auth.token.takeIf { TwitchPlaybackAdapter.isValidChannelLogin(it) } ?: return
        startChannel(channel)
    }

    override fun stop() {
        stopped.set(true)
        reconnectJob?.cancel()
        reconnectJob = null
        activeWebSocket?.close(1000, "closed")
        activeWebSocket = null
        isAuthenticated = false
        _connectionState.value = LiveDanmakuConnectionState.STOPPED
    }

    private fun openSocket(channel: String) {
        if (stopped.get()) return
        _connectionState.value = if (reconnectAttempts == 0) {
            LiveDanmakuConnectionState.CONNECTING
        } else {
            LiveDanmakuConnectionState.RECONNECTING
        }

        val req = Request.Builder().url(TWITCH_IRC_WSS_URL).build()
        activeWebSocket = wsClient.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (stopped.get()) {
                        webSocket.close(1000, "stopped")
                        return
                    }
                    reconnectAttempts = 0
                    val login = activeAuthLogin
                    val token = activeOAuthToken
                    webSocket.send("CAP REQ :twitch.tv/tags twitch.tv/commands")
                    if (!login.isNullOrBlank() && !token.isNullOrBlank()) {
                        webSocket.send("PASS oauth:$token")
                        webSocket.send("NICK $login")
                        isAuthenticated = true
                    } else {
                        val guestNick = "justinfan${Random.nextInt(10_000, 999_999)}"
                        webSocket.send("PASS SCHMOOPIIE")
                        webSocket.send("NICK $guestNick")
                        isAuthenticated = false
                    }
                    webSocket.send("JOIN #$channel")
                    _connectionState.value = LiveDanmakuConnectionState.CONNECTED
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (stopped.get()) return
                    text.lineSequence().forEach { rawLine ->
                        val line = rawLine.trim()
                        if (line.isEmpty()) return@forEach
                        if (line.startsWith("PING")) {
                            val token = line.substringAfter("PING", "").trim().ifBlank { ":tmi.twitch.tv" }
                            webSocket.send("PONG $token")
                            return@forEach
                        }
                        if (line.contains(" NOTICE ")) {
                            val notice = line.substringAfter(" NOTICE ", "").substringAfter(" :", "").trim()
                            if (notice.isNotBlank()) {
                                if (notice.contains("Login authentication failed", ignoreCase = true) ||
                                    notice.contains("Improperly formatted auth", ignoreCase = true)
                                ) {
                                    isAuthenticated = false
                                }
                                _chatNotices.tryEmit(notice)
                            }
                            return@forEach
                        }
                        val parsed = parsePrivMsgLine(line, seqId.getAndIncrement()) ?: return@forEach
                        if (shouldFilterOut(parsed.text)) return@forEach

                        emitMessage(parsed)
                        if (aiTranslateEnabled && deepSeekClient != null && deepSeekClient.isConfigured() && needsChineseTranslation(parsed.text)) {
                            scope.launch {
                                val translated = translateChatToChinese(deepSeekClient, parsed.text)
                                if (!translated.isNullOrBlank()) {
                                    _twitchMessages.tryEmit(parsed.copy(translatedText = translated))
                                }
                            }
                        }
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (stopped.get()) return
                    _connectionState.value = LiveDanmakuConnectionState.DISCONNECTED
                    scheduleReconnect(channel)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (stopped.get()) return
                    _connectionState.value = LiveDanmakuConnectionState.DISCONNECTED
                    scheduleReconnect(channel)
                }
            },
        )
    }

    private fun scheduleReconnect(channel: String) {
        if (stopped.get() || reconnectAttempts >= 6) return
        reconnectAttempts++
        val delayMs = (1_500L * (1 shl (reconnectAttempts - 1).coerceAtMost(4))).coerceAtMost(20_000L)
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            if (!stopped.get() && currentChannel == channel) {
                openSocket(channel)
            }
        }
    }

    private fun emitMessage(msg: TwitchChatMessage) {
        _twitchMessages.tryEmit(msg)
        _messages.tryEmit(
            LiveDanmakuMessage(
                id = msg.id.hashCode().toLong(),
                kind = LiveDanmakuKind.CHAT,
                userName = msg.userName,
                text = msg.text,
                colorRgb = msg.colorRgb and 0x00FFFFFF,
                receivedAtMs = msg.receivedAtMs,
            )
        )
    }

    private fun shouldFilterOut(text: String): Boolean {
        val kw = blockedKeywords
        if (kw.isEmpty()) return false
        val lower = text.lowercase()
        return kw.any { it.isNotBlank() && lower.contains(it.lowercase()) }
    }

    private suspend fun translateChatToChinese(client: DeepSeekClient, text: String): String? = runCatching {
        client.chatRaw(
            systemPrompt = "你是直播聊天实时翻译器。将输入的外语直播弹幕简短自然地翻译成中文，只输出译文，不要解释。",
            userPrompt = text.take(260),
            expectJson = false,
            maxTokens = 120,
        ).trim().take(200)
    }.getOrNull()

    companion object {
        const val TWITCH_IRC_WSS_URL = "wss://irc-ws.chat.twitch.tv:443"

        private val DEFAULT_NICK_COLORS = intArrayOf(
            0xFFFF6B6B.toInt(),
            0xFF60A5FA.toInt(),
            0xFF34D399.toInt(),
            0xFFFBBF24.toInt(),
            0xFFA78BFA.toInt(),
            0xFFF472B6.toInt(),
        )

        /**
         * Pure JVM-testable Twitch IRCv3 `PRIVMSG` line parser extracting display-name,
         * nickname color, badges, official emote spans (`emotes=id:start-end`), and message body.
         */
        fun parsePrivMsgLine(rawLine: String, fallbackSeq: Long = 1L): TwitchChatMessage? {
            if (!rawLine.contains(" PRIVMSG #")) return null
            var rest = rawLine
            val tags = HashMap<String, String>()
            if (rest.startsWith("@")) {
                val spaceIdx = rest.indexOf(' ')
                if (spaceIdx <= 1) return null
                val tagBlock = rest.substring(1, spaceIdx)
                tagBlock.split(';').forEach { pair ->
                    val eq = pair.indexOf('=')
                    if (eq > 0) {
                        tags[pair.substring(0, eq)] = pair.substring(eq + 1)
                    }
                }
                rest = rest.substring(spaceIdx + 1)
            }
            val privIdx = rest.indexOf(" PRIVMSG #")
            if (privIdx < 0) return null
            val prefix = rest.substring(0, privIdx)
            val fallbackUser = prefix.removePrefix(":").substringBefore('!').ifBlank { "viewer" }
            val afterChannel = rest.substring(privIdx + " PRIVMSG #".length)
            val msgColonIdx = afterChannel.indexOf(" :")
            if (msgColonIdx < 0) return null
            val body = afterChannel.substring(msgColonIdx + 2).trim()
            if (body.isBlank()) return null

            val displayName = tags["display-name"]?.takeIf { it.isNotBlank() } ?: fallbackUser
            val msgId = tags["id"]?.takeIf { it.isNotBlank() } ?: "tw_$fallbackSeq"
            val colorRgb = parseHexColorRgb(tags["color"]) ?: DEFAULT_NICK_COLORS[(displayName.hashCode() and 0x7FFFFFFF) % DEFAULT_NICK_COLORS.size]
            val badges = tags["badges"].orEmpty()
                .split(',')
                .mapNotNull { it.substringBefore('/').trim().takeIf { b -> b.isNotBlank() } }
            val emotes = parseEmoteTag(tags["emotes"].orEmpty())

            return TwitchChatMessage(
                id = msgId,
                userName = displayName,
                text = body,
                colorRgb = colorRgb,
                badges = badges,
                emotes = emotes,
            )
        }

        private fun parseHexColorRgb(raw: String?): Int? {
            val clean = raw?.trim()?.removePrefix("#").orEmpty()
            if (clean.length != 6) return null
            val rgb = clean.toIntOrNull(16) ?: return null
            return (0xFF shl 24) or rgb
        }

        private fun parseEmoteTag(raw: String): List<TwitchChatEmoteSpan> {
            if (raw.isBlank()) return emptyList()
            val out = mutableListOf<TwitchChatEmoteSpan>()
            raw.split('/').forEach { entry ->
                val colon = entry.indexOf(':')
                if (colon <= 0) return@forEach
                val emoteId = entry.substring(0, colon)
                val ranges = entry.substring(colon + 1)
                ranges.split(',').forEach { range ->
                    val dash = range.indexOf('-')
                    if (dash > 0) {
                        val s = range.substring(0, dash).toIntOrNull()
                        val e = range.substring(dash + 1).toIntOrNull()
                        if (s != null && e != null && e >= s) {
                            out += TwitchChatEmoteSpan(emoteId, s, e)
                        }
                    }
                }
            }
            return out.sortedBy { it.startIndex }
        }

        fun needsChineseTranslation(text: String): Boolean {
            if (text.length < 4) return false
            val cjkCount = text.count { ch -> ch in '\u4E00'..'\u9FFF' }
            if (cjkCount >= text.length / 3) return false
            val hasForeignLetters = text.any { ch ->
                (ch in 'A'..'Z') || (ch in 'a'..'z') ||
                    (ch in '\u3040'..'\u30FF') || // Japanese Hiragana / Katakana
                    (ch in '\uAC00'..'\uD7AF')    // Korean Hangul
            }
            return hasForeignLetters
        }
    }
}
