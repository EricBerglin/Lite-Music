package com.bilipure.music.core.live.twitch

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Isolated network client for MikuMiku's Cloudflare Workers Twitch Gateway.
 * - Uses its own standalone OkHttpClient (ZERO Bilibili cookies, ZERO Twitch secrets on client!)
 * - Supports unit testing via injectable [httpGet] transport.
 */
class TwitchApiService(
    private val baseUrlProvider: () -> String = { DEFAULT_OFFICIAL_WORKER_URL },
    private val httpGet: (suspend (url: String) -> Pair<Int, String>)? = null,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val okHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    val isConfigured: Boolean
        get() {
            val base = currentBaseUrl()
            return base.startsWith("https://", ignoreCase = true) || base.startsWith("http://127.0.0.1") || base.startsWith("http://localhost")
        }

    fun currentBaseUrl(): String = resolveEffectiveWorkerUrl(baseUrlProvider())

    private fun requireBaseUrl(): String {
        val clean = currentBaseUrl()
        if (!isConfigured || clean.toHttpUrlOrNull() == null) {
            throw TwitchApiException(
                httpCode = 503,
                errorCode = "SERVICE_NOT_CONFIGURED",
                message = "自定义 Twitch 服务地址格式无效，请在右上角高级设置中填写有效 HTTPS 地址或恢复默认官方地址。",
            )
        }
        return clean
    }

    suspend fun checkHealth(): TwitchWorkerHealth {
        val obj = getJsonObject("/api/twitch/health")
        return TwitchWorkerHealth(
            ok = obj["ok"]?.jsonPrimitive?.booleanOrNull == true,
            credentialsConfigured = obj["credentialsConfigured"]?.jsonPrimitive?.booleanOrNull == true,
            embedHost = obj["embedHost"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        )
    }

    suspend fun getStreams(
        gameId: String? = null,
        language: String? = null,
        first: Int = 20,
        after: String? = null,
        userLogins: List<String> = emptyList(),
    ): Pair<List<TwitchStreamItem>, String?> {
        val params = mutableListOf<Pair<String, String>>("first" to first.coerceIn(1, 40).toString())
        if (!gameId.isNullOrBlank()) params += "game_id" to gameId.trim()
        if (!language.isNullOrBlank()) params += "language" to language.trim().lowercase()
        if (!after.isNullOrBlank()) params += "after" to after.trim()
        userLogins.take(50).forEach { login ->
            if (login.isNotBlank()) params += "user_login" to login.trim().lowercase()
        }
        val obj = getJsonObject("/api/twitch/streams", params)
        val items = obj["data"]?.jsonArray?.mapNotNull { parseStream(it.jsonObject) }.orEmpty()
        val cursor = obj["pagination"]?.jsonObject?.get("cursor")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        return items to cursor
    }

    suspend fun getTopGames(first: Int = 30, after: String? = null): Pair<List<TwitchGameItem>, String?> {
        val params = mutableListOf<Pair<String, String>>("first" to first.coerceIn(1, 50).toString())
        if (!after.isNullOrBlank()) params += "after" to after.trim()
        val obj = getJsonObject("/api/twitch/games", params)
        val items = obj["data"]?.jsonArray?.mapNotNull { parseGame(it.jsonObject) }.orEmpty()
        val cursor = obj["pagination"]?.jsonObject?.get("cursor")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        return items to cursor
    }

    suspend fun searchChannels(
        query: String,
        liveOnly: Boolean = false,
        first: Int = 20,
        after: String? = null,
    ): Pair<List<TwitchChannelSearchItem>, String?> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList<TwitchChannelSearchItem>() to null
        val params = mutableListOf<Pair<String, String>>(
            "query" to clean,
            "first" to first.coerceIn(1, 40).toString(),
        )
        if (liveOnly) params += "live_only" to "true"
        if (!after.isNullOrBlank()) params += "after" to after.trim()
        val obj = getJsonObject("/api/twitch/search/channels", params)
        val items = obj["data"]?.jsonArray?.mapNotNull { parseChannelSearch(it.jsonObject) }.orEmpty()
        val cursor = obj["pagination"]?.jsonObject?.get("cursor")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        return items to cursor
    }

    suspend fun searchCategories(query: String, first: Int = 20): List<TwitchGameItem> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val obj = getJsonObject("/api/twitch/search/categories", listOf("query" to clean, "first" to first.coerceIn(1, 40).toString()))
        return obj["data"]?.jsonArray?.mapNotNull { parseGame(it.jsonObject) }.orEmpty()
    }

    suspend fun getUsers(logins: List<String> = emptyList(), ids: List<String> = emptyList()): List<TwitchUserItem> {
        val params = mutableListOf<Pair<String, String>>()
        logins.take(50).forEach { if (it.isNotBlank()) params += "login" to it.trim().lowercase() }
        ids.take(50).forEach { if (it.isNotBlank()) params += "id" to it.trim() }
        if (params.isEmpty()) return emptyList()
        val obj = getJsonObject("/api/twitch/users", params)
        return obj["data"]?.jsonArray?.mapNotNull { parseUser(it.jsonObject) }.orEmpty()
    }

    suspend fun getChannels(broadcasterIds: List<String>): List<TwitchChannelInfoItem> {
        val params = broadcasterIds.filter { it.isNotBlank() }.take(50).map { "broadcaster_id" to it.trim() }
        if (params.isEmpty()) return emptyList()
        val obj = getJsonObject("/api/twitch/channels", params)
        return obj["data"]?.jsonArray?.mapNotNull { parseChannelInfo(it.jsonObject) }.orEmpty()
    }

    suspend fun getBatchStatuses(userLogins: List<String>): List<TwitchLiveStatusItem> {
        val clean = userLogins.map { it.trim().lowercase() }.filter { TwitchPlaybackAdapter.isValidChannelLogin(it) }.distinct().take(50)
        if (clean.isEmpty()) return emptyList()
        val params = clean.map { "user_login" to it }
        val obj = getJsonObject("/api/twitch/status", params)
        return obj["data"]?.jsonArray?.mapNotNull { parseStatus(it.jsonObject) }.orEmpty()
    }

    private suspend fun getJsonObject(
        path: String,
        params: List<Pair<String, String>> = emptyList(),
    ): JsonObject = withContext(Dispatchers.IO) {
        val base = requireBaseUrl()
        val urlBuilder = "$base$path".toHttpUrlOrNull()?.newBuilder()
            ?: throw TwitchApiException(400, "INVALID_BASE_URL", "Twitch 服务端地址格式无效")
        params.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        val finalUrl = urlBuilder.build().toString()

        val (code, bodyText) = if (httpGet != null) {
            httpGet.invoke(finalUrl)
        } else {
            val req = Request.Builder()
                .url(finalUrl)
                .header("Accept", "application/json")
                .header("User-Agent", "MikuMiku-Android/1.3")
                .build()
            try {
                okHttp.newCall(req).execute().use { resp ->
                    resp.code to (resp.body?.string().orEmpty())
                }
            } catch (e: IOException) {
                throw TwitchApiException(0, "NETWORK_ERROR", "连接 Twitch 服务端失败：${e.message?.take(60) ?: "请检查网络"}")
            }
        }

        if (code !in 200..299) {
            val parsedErr = runCatching { json.parseToJsonElement(bodyText).jsonObject }.getOrNull()
            val errCode = parsedErr?.get("error")?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "HTTP_$code" }
            val errMsg = parsedErr?.get("message")?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank {
                when (code) {
                    401 -> "Twitch 服务端凭证认证失败 (401)"
                    403 -> "Twitch API 访问受限 (403)"
                    429 -> "请求过于频繁，请稍后重试 (429)"
                    503 -> "Twitch 服务端尚未配置应用凭证 (503)"
                    else -> "Twitch 服务异常 (HTTP $code)"
                }
            }
            throw TwitchApiException(code, errCode, errMsg)
        }

        runCatching { json.parseToJsonElement(bodyText).jsonObject }.getOrElse {
            throw TwitchApiException(502, "INVALID_JSON", "Twitch 服务端返回了非 JSON 数据")
        }
    }

    private fun parseStream(o: JsonObject): TwitchStreamItem? {
        val login = o["user_login"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (login.isBlank()) return null
        return TwitchStreamItem(
            id = o["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            userId = o["user_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            userLogin = login.lowercase(),
            userName = o["user_name"]?.jsonPrimitive?.contentOrNull?.ifBlank { login } ?: login,
            gameId = o["game_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            gameName = o["game_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            viewerCount = o["viewer_count"]?.jsonPrimitive?.longOrNull ?: 0L,
            startedAt = o["started_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            language = o["language"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            thumbnailUrl = o["thumbnail_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            profileImageUrl = o["profile_image_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            broadcasterDescription = o["broadcaster_description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        )
    }

    private fun parseGame(o: JsonObject): TwitchGameItem? {
        val id = o["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val name = o["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (id.isBlank() || name.isBlank()) return null
        return TwitchGameItem(
            id = id,
            name = name,
            boxArtUrl = o["box_art_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        )
    }

    private fun parseChannelSearch(o: JsonObject): TwitchChannelSearchItem? {
        val login = o["broadcaster_login"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (login.isBlank()) return null
        return TwitchChannelSearchItem(
            id = o["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            broadcasterLogin = login.lowercase(),
            displayName = o["display_name"]?.jsonPrimitive?.contentOrNull?.ifBlank { login } ?: login,
            gameId = o["game_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            gameName = o["game_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            isLive = o["is_live"]?.jsonPrimitive?.booleanOrNull == true,
            title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            thumbnailUrl = o["thumbnail_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            language = o["broadcaster_language"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        )
    }

    private fun parseUser(o: JsonObject): TwitchUserItem? {
        val id = o["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val login = o["login"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (id.isBlank() || login.isBlank()) return null
        return TwitchUserItem(
            id = id,
            login = login.lowercase(),
            displayName = o["display_name"]?.jsonPrimitive?.contentOrNull?.ifBlank { login } ?: login,
            description = o["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            profileImageUrl = o["profile_image_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            offlineImageUrl = o["offline_image_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        )
    }

    private fun parseChannelInfo(o: JsonObject): TwitchChannelInfoItem? {
        val id = o["broadcaster_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (id.isBlank()) return null
        return TwitchChannelInfoItem(
            broadcasterId = id,
            broadcasterLogin = o["broadcaster_login"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(),
            broadcasterName = o["broadcaster_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            broadcasterLanguage = o["broadcaster_language"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            gameId = o["game_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            gameName = o["game_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        )
    }

    private fun parseStatus(o: JsonObject): TwitchLiveStatusItem? {
        val login = o["user_login"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (login.isBlank()) return null
        return TwitchLiveStatusItem(
            userLogin = login.lowercase(),
            userId = o["user_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            isLive = o["is_live"]?.jsonPrimitive?.booleanOrNull == true,
            title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            gameName = o["game_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            viewerCount = o["viewer_count"]?.jsonPrimitive?.longOrNull ?: 0L,
            thumbnailUrl = o["thumbnail_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            language = o["language"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        )
    }

    companion object {
        const val DEFAULT_OFFICIAL_WORKER_URL = "https://mikumiku-twitch-worker.mikumiku-live.workers.dev"
        private const val OFFICIAL_WORKER_HOST = "mikumiku-twitch-worker.mikumiku-live.workers.dev"

        /**
         * Matches any legacy official Cloudflare Workers subdomain (`mikumiku-twitch-worker.<old-subdomain>.workers.dev`)
         * without hardcoding any private identifier, migrating old installs to [DEFAULT_OFFICIAL_WORKER_URL]
         * while preserving user-configured custom domains.
         */
        private val LEGACY_OFFICIAL_WORKER_HOST_REGEX =
            Regex("^mikumiku-twitch-worker\\.[^.]+\\.workers\\.dev$", RegexOption.IGNORE_CASE)

        fun resolveEffectiveWorkerUrl(rawSavedUrl: String?): String {
            val clean = rawSavedUrl?.trim()?.trimEnd('/').orEmpty()
            if (clean.isBlank()) return DEFAULT_OFFICIAL_WORKER_URL
            val host = clean.toHttpUrlOrNull()?.host.orEmpty()
            if (host.isNotBlank() &&
                !host.equals(OFFICIAL_WORKER_HOST, ignoreCase = true) &&
                LEGACY_OFFICIAL_WORKER_HOST_REGEX.matches(host)
            ) {
                return DEFAULT_OFFICIAL_WORKER_URL
            }
            return clean
        }
    }
}
