package com.bilipure.music.core.video.youtube

import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest

data class YouTubeAccountState(
    val isLoggedIn: Boolean = false,
    val displayName: String = "",
    val handle: String = "",
    val avatarUrl: String = "",
)

data class YouTubeAuthHeaders(
    val isLoggedIn: Boolean,
    val cookieHeader: String = "",
    val authorizationHeader: String = "",
)

/**
 * Manages YouTube WebView Cookie session and `SAPISIDHASH` InnerTube authentication.
 * Never handles or stores the user's Google password directly — sign-in happens inside
 * Google's official login page, and logout clears cookies cleanly via [CookieManager].
 */
object YouTubeAuthManager {

    private const val YT_ORIGIN = "https://www.youtube.com"
    private const val WEB_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val _account = MutableStateFlow(YouTubeAccountState())
    val account: StateFlow<YouTubeAccountState> = _account.asStateFlow()

    fun getAuthHeaders(): YouTubeAuthHeaders {
        val cookie = runCatching {
            CookieManager.getInstance().getCookie(YT_ORIGIN).orEmpty()
        }.getOrDefault("")
        if (cookie.isBlank()) return YouTubeAuthHeaders(isLoggedIn = false)

        val cookieMap = parseCookies(cookie)
        val sapisid = cookieMap["SAPISID"]
            ?: cookieMap["__Secure-3PAPISID"]
            ?: cookieMap["__Secure-1PAPISID"]
            ?: return YouTubeAuthHeaders(isLoggedIn = false)

        val tsSec = System.currentTimeMillis() / 1000L
        val hash = sha1Hex("$tsSec $sapisid $YT_ORIGIN")
        return YouTubeAuthHeaders(
            isLoggedIn = true,
            cookieHeader = cookie,
            authorizationHeader = "SAPISIDHASH ${tsSec}_$hash",
        )
    }

    fun hasValidSessionCookie(): Boolean = getAuthHeaders().isLoggedIn

    suspend fun refreshAccountState(): YouTubeAccountState = withContext(Dispatchers.IO) {
        val auth = getAuthHeaders()
        if (!auth.isLoggedIn) {
            val empty = YouTubeAccountState(isLoggedIn = false)
            _account.value = empty
            return@withContext empty
        }
        val payload = """{"context":{"client":{"clientName":"WEB","clientVersion":"2.20250101.00.00","hl":"zh-TW","gl":"TW"}}}"""
        val req = Request.Builder()
            .url("$YT_ORIGIN/youtubei/v1/account/account_menu?prettyPrint=false")
            .header("User-Agent", WEB_UA)
            .header("Origin", YT_ORIGIN)
            .header("X-Origin", YT_ORIGIN)
            .header("Cookie", auth.cookieHeader)
            .header("Authorization", auth.authorizationHeader)
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        val parsed = runCatching {
            YouTubeLocalStreamProxy.sharedUpstreamClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                val root = json.parseToJsonElement(body)
                extractAccountHeader(root)
            }
        }.getOrNull()

        val next = parsed ?: YouTubeAccountState(
            isLoggedIn = true,
            displayName = "YouTube 账号",
        )
        _account.value = next
        next
    }

    fun logout() {
        runCatching {
            val cm = CookieManager.getInstance()
            listOf(
                "https://www.youtube.com",
                "https://m.youtube.com",
                "https://accounts.google.com",
                "https://google.com",
            ).forEach { domain ->
                val raw = cm.getCookie(domain).orEmpty()
                raw.split(';').forEach { pair ->
                    val name = pair.substringBefore('=').trim()
                    if (name.isNotBlank()) {
                        cm.setCookie(domain, "$name=; Max-Age=0; Path=/")
                    }
                }
            }
            cm.flush()
        }
        _account.value = YouTubeAccountState(isLoggedIn = false)
    }

    private fun extractAccountHeader(elem: JsonElement): YouTubeAccountState? {
        when (elem) {
            is JsonObject -> {
                val hdr = elem["activeAccountHeaderRenderer"] as? JsonObject
                if (hdr != null) {
                    val name = extractRuns(hdr["accountName"]).ifBlank { "YouTube 用户" }
                    val handle = extractRuns(hdr["channelHandle"])
                    val thumbs = (hdr["accountPhoto"] as? JsonObject)?.get("thumbnails") as? JsonArray
                    val avatar = (thumbs?.lastOrNull() as? JsonObject)
                        ?.let { (it["url"] as? JsonPrimitive)?.contentOrNull.orEmpty() }
                        .orEmpty()
                    return YouTubeAccountState(
                        isLoggedIn = true,
                        displayName = name,
                        handle = handle,
                        avatarUrl = avatar,
                    )
                }
                for (v in elem.values) {
                    extractAccountHeader(v)?.let { return it }
                }
            }
            is JsonArray -> {
                for (child in elem) {
                    extractAccountHeader(child)?.let { return it }
                }
            }
            else -> Unit
        }
        return null
    }

    private fun extractRuns(elem: JsonElement?): String {
        val obj = elem as? JsonObject ?: return ""
        (obj["simpleText"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let { return it }
        val runs = obj["runs"] as? JsonArray ?: return ""
        return runs.mapNotNull { ((it as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull }
            .joinToString("")
            .trim()
    }

    private fun parseCookies(raw: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        raw.split(';').forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                out[part.substring(0, idx).trim()] = part.substring(idx + 1).trim()
            }
        }
        return out
    }

    private fun sha1Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
