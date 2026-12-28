package com.bilipure.music.core.live.twitch

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * Pure URL trust validator for Twitch WebView popups & OAuth redirects:
 * - Strictly requires HTTPS
 * - Strictly allowlists official Twitch domains (`twitch.tv` and `*.twitch.tv`)
 * - Rejects arbitrary third-party redirects, javascript:, intent:, or cleartext http:// URLs!
 */
object TwitchAuthUrlValidator {
    private val TRUSTED_HOST_SUFFIXES = listOf(".twitch.tv")
    private val TRUSTED_EXACT_HOSTS = setOf("twitch.tv", "id.twitch.tv", "www.twitch.tv", "m.twitch.tv", "passport.twitch.tv")

    fun isTrustedTwitchAuthUrl(rawUrl: String?): Boolean {
        val clean = rawUrl?.trim().orEmpty()
        if (!clean.startsWith("https://", ignoreCase = true)) return false
        val host = runCatching { java.net.URI(clean).host.orEmpty().lowercase() }.getOrDefault("")
        if (host.isBlank()) return false
        return host in TRUSTED_EXACT_HOSTS || TRUSTED_HOST_SUFFIXES.any { host.endsWith(it) }
    }
}

/**
 * Official Twitch OAuth 2.0 Authorization Code Manager (Confidential Client via Worker):
 * - NEVER embeds `TWITCH_CLIENT_SECRET` in the APK.
 * - NEVER receives long-lived tokens via deep-link URLs (only short-lived one-time `code` + CSRF `state`).
 * - Encrypts `accessToken` & `refreshToken` via Android Keystore (`TwitchTokenVault`).
 * - Strictly separates OAuth API authentication from WebView player cookies (never injects tokens into WebView cookies).
 * - Requests minimal scope `user:read:follows` to sync official followed channels & live followed streams.
 */
class TwitchAuthManager(
    private val workerBaseUrlProvider: () -> String,
    private val storage: TwitchSessionStorage,
    private val httpCall: (suspend (method: String, url: String, headers: Map<String, String>, jsonBody: String?) -> Pair<Int, String>)? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val okHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val _account = MutableStateFlow<TwitchAccountProfile?>(null)
    val account: StateFlow<TwitchAccountProfile?> = _account.asStateFlow()

    private val _canSendChat = MutableStateFlow(false)
    val canSendChat: StateFlow<Boolean> = _canSendChat.asStateFlow()

    private val _followedChannels = MutableStateFlow<List<TwitchFollowedChannel>>(emptyList())
    val followedChannels: StateFlow<List<TwitchFollowedChannel>> = _followedChannels.asStateFlow()

    private val _isSyncingFollows = MutableStateFlow(false)
    val isSyncingFollows: StateFlow<Boolean> = _isSyncingFollows.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    @Volatile
    private var pendingOAuthState: String? = null

    @Volatile
    private var pendingStateCreatedAtMs: Long = 0L

    @Volatile
    private var loadedFromVault = false

    fun ensureLoaded() {
        if (loadedFromVault) return
        loadedFromVault = true
        val saved = storage.loadSession()
        if (saved != null) {
            _account.value = saved.profile
            _canSendChat.value = hasChatEditScope(saved.scopes)
            _followedChannels.value = storage.loadFollowedCache(saved.profile.userId)
        }
    }

    suspend fun getValidChatCredentials(): Pair<String, String>? {
        ensureLoaded()
        val session = storage.loadSession() ?: return null
        if (!hasChatEditScope(session.scopes)) {
            _canSendChat.value = false
            return null
        }
        val valid = runCatching { ensureValidAccessToken(session) }.getOrNull() ?: return null
        return valid.profile.login to valid.accessToken
    }

    private fun hasChatEditScope(scopes: List<String>): Boolean =
        scopes.any { it.equals("chat:edit", ignoreCase = true) }

    fun clearAuthError() {
        _authError.value = null
    }

    /**
     * Generates a fresh cryptographically strong CSRF `state` and returns the Worker OAuth start URL
     * to open in Custom Tabs / System Browser.
     */
    fun buildOAuthStartUrl(forceVerify: Boolean = false): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        val state = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        pendingOAuthState = state
        pendingStateCreatedAtMs = clockMs()
        val base = TwitchApiService.resolveEffectiveWorkerUrl(workerBaseUrlProvider())
        val forceParam = if (forceVerify) "&force_verify=true" else ""
        return "$base/api/twitch/oauth/start?state=$state$forceParam"
    }

    /**
     * Handles `mikumiku://twitch/oauth-callback?code=...&state=...` returned from Custom Tabs.
     */
    suspend fun handleOAuthCallbackUri(uri: Uri): Result<TwitchAccountProfile> {
        val errorParam = uri.getQueryParameter("error")?.trim().orEmpty()
        if (errorParam.isNotBlank()) {
            val desc = uri.getQueryParameter("error_description")?.trim().orEmpty()
            val msg = if (errorParam == "access_denied") "你已取消 Twitch 账号授权" else "Twitch 授权失败：$errorParam $desc".trim()
            _authError.value = msg
            return Result.failure(IllegalStateException(msg))
        }
        val code = uri.getQueryParameter("code")?.trim().orEmpty()
        val state = uri.getQueryParameter("state")?.trim().orEmpty()
        return completeAuthorizationCode(code = code, returnedState = state)
    }

    /**
     * Pure JVM-testable code + state exchange (exchanges one-time code via Worker POST, never receives token in URL!).
     */
    suspend fun completeAuthorizationCode(code: String, returnedState: String): Result<TwitchAccountProfile> {
        val expectedState = pendingOAuthState
        val stateAge = clockMs() - pendingStateCreatedAtMs
        pendingOAuthState = null

        if (expectedState.isNullOrBlank() || returnedState != expectedState || stateAge > OAUTH_STATE_TTL_MS) {
            val msg = "授权状态校验失败（state 不匹配或已过期），请重新发起登录"
            _authError.value = msg
            return Result.failure(SecurityException(msg))
        }
        if (code.length < 8) {
            val msg = "未收到有效的 Twitch 授权码"
            _authError.value = msg
            return Result.failure(IllegalArgumentException(msg))
        }

        return runCatching {
            val base = TwitchApiService.resolveEffectiveWorkerUrl(workerBaseUrlProvider())
            val payload = """{"code":${kotlinx.serialization.json.JsonPrimitive(code)}}"""
            val (httpCode, body) = executeHttp("POST", "$base/api/twitch/oauth/exchange", emptyMap(), payload)
            val obj = parseJsonOrThrow(httpCode, body)
            val accessToken = obj["access_token"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val refreshToken = obj["refresh_token"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val expiresInSec = obj["expires_in"]?.jsonPrimitive?.longOrNull ?: 14_400L
            val userObj = obj["user"]?.jsonObject
                ?: throw TwitchApiException(502, "OAUTH_USER_MISSING", "授权成功但未能获取 Twitch 账号资料")
            if (accessToken.isBlank()) {
                throw TwitchApiException(502, "OAUTH_TOKEN_EMPTY", "授权接口未返回有效令牌")
            }
            val profile = TwitchAccountProfile(
                userId = userObj["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                login = userObj["login"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(),
                displayName = userObj["display_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    .ifBlank { userObj["login"]?.jsonPrimitive?.contentOrNull.orEmpty() },
                profileImageUrl = userObj["profile_image_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                description = userObj["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
            if (profile.userId.isBlank() || profile.login.isBlank()) {
                throw TwitchApiException(502, "OAUTH_USER_INVALID", "无法解析 Twitch 账号信息")
            }
            val scopes = obj["scope"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
            val stored = TwitchStoredSession(
                profile = profile,
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAtMs = clockMs() + expiresInSec * 1000L,
                scopes = scopes,
            )
            storage.saveSession(stored)
            _account.value = profile
            _canSendChat.value = hasChatEditScope(scopes)
            _followedChannels.value = storage.loadFollowedCache(profile.userId)
            _authError.value = null
            // Immediately sync followed channels after login
            runCatching { syncFollowedChannels() }
            profile
        }.onFailure { err ->
            _authError.value = err.message ?: "Twitch 登录失败"
        }
    }

    /**
     * Paginates ALL followed channels (`GET /helix/channels/followed`) and merges live status
     * (`GET /helix/streams/followed`), deduplicating by `broadcasterId` and sorting live channels first.
     */
    suspend fun syncFollowedChannels(): Result<List<TwitchFollowedChannel>> {
        ensureLoaded()
        val session = storage.loadSession() ?: return Result.failure(IllegalStateException("尚未登录 Twitch 账号"))
        _isSyncingFollows.value = true
        return try {
            val validSession = ensureValidAccessToken(session)
            val base = TwitchApiService.resolveEffectiveWorkerUrl(workerBaseUrlProvider())
            val userId = validSession.profile.userId
            val authHeaders = mapOf("Authorization" to "Bearer ${validSession.accessToken}")

            // 1. Fetch ALL followed channels with pagination (up to 10 pages / 1000 follows safety cap)
            val followedMap = LinkedHashMap<String, TwitchFollowedChannel>()
            var cursor: String? = null
            var pages = 0
            do {
                val qs = buildString {
                    append("user_id=").append(userId).append("&first=100")
                    if (!cursor.isNullOrBlank()) append("&after=").append(cursor)
                }
                val (code, body) = executeHttpWithRefresh(validSession, "GET", "$base/api/twitch/me/followed-channels?$qs", null)
                val obj = parseJsonOrThrow(code, body)
                obj["data"]?.jsonArray.orEmpty().forEach { el ->
                    val o = el.jsonObject
                    val bid = o["broadcaster_id"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val login = o["broadcaster_login"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                    if (bid.isNotBlank() && login.isNotBlank() && bid !in followedMap) {
                        followedMap[bid] = TwitchFollowedChannel(
                            broadcasterId = bid,
                            broadcasterLogin = login,
                            broadcasterName = o["broadcaster_name"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { login },
                            followedAt = o["followed_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                            isLive = false,
                        )
                    }
                }
                cursor = obj["pagination"]?.jsonObject?.get("cursor")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                pages++
            } while (!cursor.isNullOrBlank() && pages < 10)

            // 2. Fetch currently LIVE followed streams (paginated)
            val liveByBroadcasterId = LinkedHashMap<String, JsonObject>()
            var liveCursor: String? = null
            var livePages = 0
            do {
                val qs = buildString {
                    append("user_id=").append(userId).append("&first=100")
                    if (!liveCursor.isNullOrBlank()) append("&after=").append(liveCursor)
                }
                val (code, body) = executeHttpWithRefresh(storage.loadSession() ?: validSession, "GET", "$base/api/twitch/me/followed-streams?$qs", null)
                val obj = parseJsonOrThrow(code, body)
                obj["data"]?.jsonArray.orEmpty().forEach { el ->
                    val o = el.jsonObject
                    val uid = o["user_id"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (uid.isNotBlank()) liveByBroadcasterId[uid] = o
                }
                liveCursor = obj["pagination"]?.jsonObject?.get("cursor")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                livePages++
            } while (!liveCursor.isNullOrBlank() && livePages < 5)

            // 3. Enrich avatars for offline broadcasters too (first 50)
            val missingAvatarIds = followedMap.keys.filter { it !in liveByBroadcasterId }.take(50)
            val avatarById = HashMap<String, String>()
            if (missingAvatarIds.isNotEmpty()) {
                val qIds = missingAvatarIds.joinToString("&") { "id=$it" }
                runCatching {
                    val (uCode, uBody) = executeHttp("GET", "$base/api/twitch/users?$qIds", authHeaders, null)
                    if (uCode == 200) {
                        val uObj = json.parseToJsonElement(uBody).jsonObject
                        uObj["data"]?.jsonArray.orEmpty().forEach { el ->
                            val u = el.jsonObject
                            val id = u["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            val pic = u["profile_image_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            if (id.isNotBlank() && pic.isNotBlank()) avatarById[id] = pic
                        }
                    }
                }
            }

            // 4. Merge & deduplicate by broadcasterId, live channels sorted first by viewer count!
            val merged = followedMap.values.map { ch ->
                val live = liveByBroadcasterId[ch.broadcasterId]
                if (live != null) {
                    val thumbTemplate = live["thumbnail_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    ch.copy(
                        isLive = true,
                        liveTitle = live["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        gameId = live["game_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        gameName = live["game_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        viewerCount = live["viewer_count"]?.jsonPrimitive?.longOrNull ?: 0L,
                        language = live["language"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        thumbnailUrl = if (thumbTemplate.isNotBlank()) TwitchCategoryMapper.resolveThumbnailUrl(thumbTemplate) else "",
                        avatarUrl = live["profile_image_url"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { avatarById[ch.broadcasterId].orEmpty() },
                    )
                } else {
                    ch.copy(
                        isLive = false,
                        avatarUrl = avatarById[ch.broadcasterId].orEmpty(),
                    )
                }
            }.sortedWith(
                compareBy<TwitchFollowedChannel> { if (it.isLive) 0 else 1 }
                    .thenByDescending { it.viewerCount }
                    .thenBy { it.broadcasterName.lowercase() },
            )

            storage.saveFollowedCache(userId, merged)
            _followedChannels.value = merged
            _authError.value = null
            Result.success(merged)
        } catch (err: Throwable) {
            if (err is TwitchApiException && err.httpCode == 401) {
                storage.clearSession()
                _account.value = null
                _canSendChat.value = false
                _followedChannels.value = emptyList()
                _authError.value = "Twitch 登录授权已失效，请重新登录"
            } else {
                _authError.value = err.message ?: "同步关注列表失败"
            }
            Result.failure(err)
        } finally {
            _isSyncingFollows.value = false
        }
    }

    suspend fun signOut() {
        val current = storage.loadSession()
        if (current != null) {
            val base = TwitchApiService.resolveEffectiveWorkerUrl(workerBaseUrlProvider())
            runCatching {
                val payload = """{"token":${kotlinx.serialization.json.JsonPrimitive(current.accessToken)}}"""
                executeHttp("POST", "$base/api/twitch/oauth/revoke", emptyMap(), payload)
            }
            storage.clearFollowedCache(current.profile.userId)
        }
        storage.clearSession()
        _account.value = null
        _canSendChat.value = false
        _followedChannels.value = emptyList()
        _authError.value = null
    }

    private suspend fun ensureValidAccessToken(session: TwitchStoredSession): TwitchStoredSession {
        if (clockMs() < session.expiresAtMs - 120_000L) return session
        return refreshSession(session)
    }

    private suspend fun refreshSession(session: TwitchStoredSession): TwitchStoredSession {
        if (session.refreshToken.isBlank()) {
            throw TwitchApiException(401, "TWITCH_SESSION_EXPIRED", "登录已过期，请重新登录 Twitch")
        }
        val base = TwitchApiService.resolveEffectiveWorkerUrl(workerBaseUrlProvider())
        val payload = """{"refresh_token":${kotlinx.serialization.json.JsonPrimitive(session.refreshToken)}}"""
        val (code, body) = executeHttp("POST", "$base/api/twitch/oauth/refresh", emptyMap(), payload)
        if (code == 401 || code == 400) {
            throw TwitchApiException(401, "TWITCH_REFRESH_FAILED", "Twitch 授权已失效，请重新登录")
        }
        val obj = parseJsonOrThrow(code, body)
        val newAccess = obj["access_token"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val newRefresh = obj["refresh_token"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { session.refreshToken }
        val expiresInSec = obj["expires_in"]?.jsonPrimitive?.longOrNull ?: 14_400L
        if (newAccess.isBlank()) {
            throw TwitchApiException(401, "TWITCH_REFRESH_EMPTY", "续期令牌为空，请重新登录")
        }
        val updated = session.copy(
            accessToken = newAccess,
            refreshToken = newRefresh,
            expiresAtMs = clockMs() + expiresInSec * 1000L,
        )
        storage.saveSession(updated)
        return updated
    }

    private suspend fun executeHttpWithRefresh(
        session: TwitchStoredSession,
        method: String,
        url: String,
        jsonBody: String?,
    ): Pair<Int, String> {
        val (code, body) = executeHttp(method, url, mapOf("Authorization" to "Bearer ${session.accessToken}"), jsonBody)
        if (code != 401) return code to body
        val refreshed = refreshSession(session)
        return executeHttp(method, url, mapOf("Authorization" to "Bearer ${refreshed.accessToken}"), jsonBody)
    }

    private suspend fun executeHttp(
        method: String,
        url: String,
        headers: Map<String, String>,
        jsonBody: String?,
    ): Pair<Int, String> {
        httpCall?.let { return it(method, url, headers, jsonBody) }
        return withContext(Dispatchers.IO) {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "MikuMiku-Android-TwitchAuth/1.0")
            headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            if (method.equals("POST", ignoreCase = true)) {
                val body = (jsonBody ?: "{}").toRequestBody("application/json; charset=utf-8".toMediaType())
                reqBuilder.post(body)
            } else {
                reqBuilder.get()
            }
            try {
                okHttp.newCall(reqBuilder.build()).execute().use { resp ->
                    resp.code to (resp.body?.string().orEmpty())
                }
            } catch (e: IOException) {
                throw TwitchApiException(0, "NETWORK_ERROR", "连接 Twitch 授权服务失败：${e.message?.take(60)}")
            }
        }
    }

    private fun parseJsonOrThrow(httpCode: Int, rawBody: String): JsonObject {
        val obj = runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull()
        if (httpCode in 200..299 && obj != null) return obj
        val errCode = obj?.get("error")?.jsonPrimitive?.contentOrNull ?: "HTTP_$httpCode"
        val errMsg = obj?.get("message")?.jsonPrimitive?.contentOrNull
            ?: when (httpCode) {
                401 -> "Twitch 授权已失效，请重新登录"
                404 -> "当前 Cloudflare Worker 尚未更新 OAuth 授权接口，请部署最新 services/twitch-worker 后重试"
                429 -> "请求过于频繁，请稍后重试"
                503 -> "服务端尚未完成 Twitch OAuth 配置"
                else -> "Twitch 账号服务异常 (HTTP $httpCode)"
            }
        throw TwitchApiException(httpCode, errCode, errMsg)
    }

    companion object {
        const val DEEP_LINK_SCHEME = "mikumiku"
        const val DEEP_LINK_HOST = "twitch"
        const val DEEP_LINK_PATH = "/oauth-callback"
        const val WORKER_OAUTH_CALLBACK_PATH = "/api/twitch/oauth/callback"
        private const val OAUTH_STATE_TTL_MS = 10 * 60 * 1000L // 10 minutes
    }
}
