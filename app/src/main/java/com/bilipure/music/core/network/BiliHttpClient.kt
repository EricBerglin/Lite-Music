package com.bilipure.music.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

class BiliApiException(
    val code: Int,
    override val message: String,
) : IOException("Bilibili API Error ($code): $message")

/**
 * Unified HTTP transport for Bilibili APIs, media CDN streaming, and WBI auto-signing.
 */
class BiliHttpClient(
    val cookieJar: BiliCookieJar,
) {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    val smartDns = SmartDualStackDns()
    private val getCoalescer = RequestCoalescer<String, JsonObject>()

    private val apiPool = ConnectionPool(8, 3, TimeUnit.MINUTES)
    private val mediaPool = ConnectionPool(10, 5, TimeUnit.MINUTES)
    private val livePool = ConnectionPool(6, 3, TimeUnit.MINUTES)
    private val imagePool = ConnectionPool(8, 3, TimeUnit.MINUTES)
    private val externalPool = ConnectionPool(6, 2, TimeUnit.MINUTES)

    val apiClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .dns(smartDns)
        .connectionPool(apiPool)
        .dispatcher(Dispatcher().apply { maxRequests = 24; maxRequestsPerHost = 6 })
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor(TransientRetryInterceptor(maxRetries = 2, baseDelayMs = 220L))
        .addInterceptor { chain ->
            val orig = chain.request()
            val builder = orig.newBuilder()
            if (orig.header("User-Agent").isNullOrBlank()) {
                builder.header("User-Agent", DESKTOP_UA)
            }
            if (orig.header("Referer").isNullOrBlank()) {
                builder.header("Referer", BILI_REFERER)
            }
            if (orig.header("Origin").isNullOrBlank()) {
                builder.header("Origin", BILI_ORIGIN)
            }
            if (orig.header("Accept").isNullOrBlank()) {
                builder.header("Accept", "application/json, text/plain, */*")
            }
            if (orig.header("Accept-Language").isNullOrBlank()) {
                builder.header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
            }
            chain.proceed(builder.build())
        }
        .build()

    /**
     * Highest-priority dedicated OkHttpClient for ExoPlayer audio/video streaming and offline cache download.
     * Isolated connection pool & dispatcher so covers/API requests never starve playback!
     */
    val mediaClient: OkHttpClient = OkHttpClient.Builder()
        .dns(smartDns)
        .connectionPool(mediaPool)
        .dispatcher(Dispatcher().apply { maxRequests = 32; maxRequestsPerHost = 10 })
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor { chain ->
            val builder = chain.request().newBuilder()
                .header("User-Agent", DESKTOP_UA)
                .header("Referer", BILI_REFERER)
                .header("Origin", BILI_ORIGIN)
            val cookies = cookieJar.allCookieHeader()
            if (cookies.isNotBlank()) {
                builder.header("Cookie", cookies)
            }
            chain.proceed(builder.build())
        }
        .build()

    /**
     * Dedicated cookie-free OkHttpClient for live video CDN playback (HLS/FLV).
     * Explicitly strips account cookies so third-party live CDN hosts never receive SESSDATA or credentials.
     */
    val liveStreamClient: OkHttpClient = OkHttpClient.Builder()
        .dns(smartDns)
        .connectionPool(livePool)
        .dispatcher(Dispatcher().apply { maxRequests = 20; maxRequestsPerHost = 8 })
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor { chain ->
            val orig = chain.request()
            val builder = orig.newBuilder()
                .removeHeader("Cookie")
                .header("User-Agent", DESKTOP_UA)
                .header("Referer", "https://live.bilibili.com/")
                .header("Origin", "https://live.bilibili.com")
            chain.proceed(builder.build())
        }
        .build()

    /**
     * Dedicated OkHttpClient for Coil image loading (covers, avatars, article photos).
     * Separate dispatcher & pool prevents heavy image grids from delaying music/video playback.
     */
    val imageClient: OkHttpClient = OkHttpClient.Builder()
        .dns(smartDns)
        .connectionPool(imagePool)
        .dispatcher(Dispatcher().apply { maxRequests = 24; maxRequestsPerHost = 6 })
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val orig = chain.request()
            val builder = orig.newBuilder()
            if (orig.header("User-Agent").isNullOrBlank()) builder.header("User-Agent", DESKTOP_UA)
            if (orig.header("Referer").isNullOrBlank()) builder.header("Referer", BILI_REFERER)
            chain.proceed(builder.build())
        }
        .build()

    /**
     * Lightweight client for third-party lyrics / AI / GitHub APIs without Bilibili cookies/referer.
     */
    val externalClient: OkHttpClient = OkHttpClient.Builder()
        .dns(smartDns)
        .connectionPool(externalPool)
        .dispatcher(Dispatcher().apply { maxRequests = 16; maxRequestsPerHost = 4 })
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(14, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .build()

    /**
     * Evicts stale idle sockets and DNS cache entries immediately on WiFi <-> Cellular handoff.
     */
    fun onNetworkSwitch() {
        smartDns.evictAll()
        apiPool.evictAll()
        mediaPool.evictAll()
        livePool.evictAll()
        imagePool.evictAll()
        externalPool.evictAll()
    }

    val wbiSigner = WbiSigner(
        keyFetcher = { force -> fetchWbiKeys(force) }
    )

    private val bootstrapMutex = Mutex()

    @Volatile
    private var lastGuestRefreshMs: Long = 0L

    // Global anti-risk-control circuit breaker: if Bilibili returns -352/-412/-799,
    // immediately pause ALL background preloading for 3 minutes while keeping manual foreground requests working.
    @Volatile
    private var riskCooldownUntilMs: Long = 0L

    fun isInRiskCooldown(): Boolean = System.currentTimeMillis() < riskCooldownUntilMs

    fun riskCooldownRemainingMs(): Long = (riskCooldownUntilMs - System.currentTimeMillis()).coerceAtLeast(0L)

    fun tripRiskCooldown(durationMs: Long = 3 * 60 * 1000L) {
        val clamped = durationMs.coerceIn(30_000L, 30 * 60 * 1000L)
        val target = System.currentTimeMillis() + clamped
        if (target > riskCooldownUntilMs) {
            riskCooldownUntilMs = target
        }
    }

    private fun parseRetryAfterMs(headerValue: String?): Long? {
        val raw = headerValue?.trim().orEmpty()
        if (raw.isBlank()) return null
        raw.toLongOrNull()?.let { seconds ->
            return (seconds * 1000L).coerceIn(5_000L, 30 * 60 * 1000L)
        }
        return runCatching {
            val fmt = java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", java.util.Locale.US)
            val date = fmt.parse(raw) ?: return@runCatching null
            (date.time - System.currentTimeMillis()).coerceIn(5_000L, 30 * 60 * 1000L)
        }.getOrNull()
    }

    /**
     * Mutex-guarded guest device bootstrap:
     * 1. Visits https://www.bilibili.com/ once so Bilibili issues an authentic server-paired
     *    `buvid3` + `b_nut` Set-Cookie pair (required for unauthenticated search/type to avoid HTTP 412!).
     * 2. Calls `/x/frontend/finger/spi` to fill `buvid4` (and `buvid3` fallback).
     * 3. Calls `GenWebTicket` to seed `bili_ticket` + initial WBI keys.
     */
    suspend fun bootstrapDevice(forceRefresh: Boolean = false) = withContext(Dispatchers.IO) {
        val hasBuvid3 = !cookieJar.getCookie("buvid3").isNullOrBlank()
        val hasTicket = !cookieJar.getCookie("bili_ticket").isNullOrBlank()
        val now = System.currentTimeMillis()
        if (!forceRefresh && hasBuvid3 && hasTicket) return@withContext
        if (forceRefresh && (now - lastGuestRefreshMs) < 4_000L && hasBuvid3) return@withContext

        bootstrapMutex.withLock {
            val recheckBuvid3 = !cookieJar.getCookie("buvid3").isNullOrBlank()
            val recheckTicket = !cookieJar.getCookie("bili_ticket").isNullOrBlank()
            val lockedNow = System.currentTimeMillis()
            if (!forceRefresh && recheckBuvid3 && recheckTicket) return@withLock
            if (forceRefresh && (lockedNow - lastGuestRefreshMs) < 4_000L && recheckBuvid3) return@withLock

            withTimeoutOrNull(8_500L) {
                runCatching { warmUpHomepageCookies() }
                if (cookieJar.getCookie("buvid3").isNullOrBlank() || cookieJar.getCookie("buvid4").isNullOrBlank()) {
                    runCatching { fetchBuvid() }
                }
                if (cookieJar.getCookie("buvid3").isNullOrBlank()) {
                    val synthetic = "${UUID.randomUUID().toString().uppercase()}infoc"
                    cookieJar.putCookie("buvid3", synthetic)
                }
                runCatching { fetchWebTicket() }
            }
            lastGuestRefreshMs = System.currentTimeMillis()
        }
    }

    /**
     * Performs a lightweight GET to https://www.bilibili.com/ so Bilibili's edge issues
     * authentic server-paired `buvid3` + `b_nut` cookies into [cookieJar].
     */
    private suspend fun warmUpHomepageCookies() = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://www.bilibili.com/")
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Referer", "https://www.bilibili.com/")
            .get()
            .build()
        apiClient.newCall(req).execute().use { resp ->
            // Reading headers triggers CookieJar.saveFromResponse(buvid3, b_nut); close immediately without buffering full HTML
            resp.body?.close()
        }
    }

    private suspend fun fetchBuvid() = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://api.bilibili.com/x/frontend/finger/spi")
            .get()
            .build()
        apiClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use
            val body = resp.body?.string().orEmpty()
            val root = json.parseToJsonElement(body).asObj() ?: return@use
            if (root.int("code", -1) != 0) return@use
            val data = root["data"].asObj() ?: return@use
            data.str("b_3").takeIf { it.isNotBlank() }?.let { cookieJar.putCookie("buvid3", it) }
            data.str("b_4").takeIf { it.isNotBlank() }?.let { cookieJar.putCookie("buvid4", it) }
        }
    }

    private suspend fun fetchWebTicket(): WbiKeys? = withContext(Dispatchers.IO) {
        val ts = System.currentTimeMillis() / 1000L
        val hexSign = WbiSigner.webTicketHexSign(ts)
        val csrf = cookieJar.csrfToken()
        val url = "https://api.bilibili.com/bapis/bilibili.api.ticket.v1.Ticket/GenWebTicket" +
            "?key_id=ec02&hexsign=$hexSign&context[ts]=$ts&csrf=$csrf"
        val req = Request.Builder()
            .url(url)
            .post("".toRequestBody(null))
            .build()
        apiClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string().orEmpty()
            val root = json.parseToJsonElement(body).asObj() ?: return@use null
            if (root.int("code", -1) != 0) return@use null
            val data = root["data"].asObj() ?: return@use null
            val ticket = data.str("ticket")
            if (ticket.isNotBlank()) {
                cookieJar.putCookie("bili_ticket", ticket)
                val ttl = data.int("ttl", 259200)
                cookieJar.putCookie("bili_ticket_expires", (ts + ttl).toString())
            }
            val nav = data["nav"].asObj()
            val imgKey = WbiSigner.extractKeyFromUrl(nav?.str("img"))
            val subKey = WbiSigner.extractKeyFromUrl(nav?.str("sub"))
            if (imgKey != null && subKey != null && (imgKey.length + subKey.length) >= 64) {
                wbiSigner.seedKeys(imgKey, subKey)
                WbiKeys(imgKey, subKey, WbiSigner.mixinKeyOf(imgKey, subKey), System.currentTimeMillis())
            } else {
                null
            }
        }
    }

    private suspend fun fetchWbiKeys(force: Boolean): WbiKeys? = withContext(Dispatchers.IO) {
        if (!force) {
            runCatching { fetchWebTicket() }.getOrNull()?.let { return@withContext it }
        }
        val req = Request.Builder()
            .url("https://api.bilibili.com/x/web-interface/nav")
            .get()
            .build()
        runCatching {
            apiClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val root = json.parseToJsonElement(body).asObj() ?: return@use null
                val wbiImg = root["data"].asObj()?.get("wbi_img").asObj() ?: return@use null
                val imgKey = WbiSigner.extractKeyFromUrl(wbiImg.str("img_url"))
                val subKey = WbiSigner.extractKeyFromUrl(wbiImg.str("sub_url"))
                if (imgKey != null && subKey != null && (imgKey.length + subKey.length) >= 64) {
                    WbiKeys(imgKey, subKey, WbiSigner.mixinKeyOf(imgKey, subKey), System.currentTimeMillis())
                } else {
                    null
                }
            }
        }.getOrNull() ?: runCatching { fetchWebTicket() }.getOrNull()
    }

    suspend fun getBiliJson(
        baseUrl: String,
        params: Map<String, String> = emptyMap(),
        signed: Boolean = false,
        referer: String? = null,
        origin: String? = null,
    ): JsonObject {
        val coalesceKey = buildString {
            append(baseUrl)
            append('|')
            append(signed)
            if (params.isNotEmpty()) {
                append('|')
                params.entries.sortedBy { it.key }.forEach { (k, v) ->
                    append(k).append('=').append(v).append('&')
                }
            }
        }
        return getCoalescer.execute(coalesceKey) {
            getBiliJsonInternal(baseUrl, params, signed, referer, origin)
        }
    }

    private suspend fun getBiliJsonInternal(
        baseUrl: String,
        params: Map<String, String> = emptyMap(),
        signed: Boolean = false,
        referer: String? = null,
        origin: String? = null,
    ): JsonObject = withContext(Dispatchers.IO) {
        // Guarantee authentic buvid3 + b_nut cookies exist BEFORE the very first guest request fires
        if (cookieJar.getCookie("buvid3").isNullOrBlank()) {
            bootstrapDevice(forceRefresh = false)
        }

        suspend fun executeOnce(useSigned: Boolean, forceRefreshKeys: Boolean): Triple<Int, JsonObject, Long?> {
            val query = when {
                useSigned -> wbiSigner.signParams(params, forceRefresh = forceRefreshKeys)
                params.isNotEmpty() -> WbiSigner.encodeUnsigned(params)
                else -> ""
            }
            val finalUrl = if (query.isNotEmpty()) "$baseUrl?$query" else baseUrl
            val reqBuilder = Request.Builder().url(finalUrl).get()
            if (!referer.isNullOrBlank()) reqBuilder.header("Referer", referer)
            if (!origin.isNullOrBlank()) reqBuilder.header("Origin", origin)
            val request = reqBuilder.build()
            return apiClient.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val retryAfterMs = parseRetryAfterMs(resp.header("Retry-After"))
                if (resp.code == 412 || resp.code == 429) {
                    return@use Triple(resp.code, JsonObject(emptyMap()), retryAfterMs)
                }
                if (!resp.isSuccessful) {
                    throw IOException("HTTP ${resp.code} for $baseUrl")
                }
                val parsed = json.parseToJsonElement(raw).asObj() ?: JsonObject(emptyMap())
                Triple(resp.code, parsed, retryAfterMs)
            }
        }

        var (httpCode, obj, retryAfterMs) = executeOnce(useSigned = signed, forceRefreshKeys = false)
        val bizCode = obj.int("code", 0)
        if (httpCode == 412 || bizCode == -352 || bizCode == -412) {
            // Refresh authentic server-paired buvid3/b_nut + bili_ticket AND WBI keys before retrying
            bootstrapDevice(forceRefresh = true)
            wbiSigner.invalidate()
            val retry = executeOnce(useSigned = signed, forceRefreshKeys = true)
            httpCode = retry.first
            obj = retry.second
            retryAfterMs = retry.third ?: retryAfterMs
            val retryBiz = obj.int("code", 0)
            if (!signed && (httpCode == 412 || retryBiz == -352 || retryBiz == -412)) {
                val signedRetry = executeOnce(useSigned = true, forceRefreshKeys = false)
                httpCode = signedRetry.first
                obj = signedRetry.second
                retryAfterMs = signedRetry.third ?: retryAfterMs
            }
        }

        if (httpCode == 412 || httpCode == 429) {
            tripRiskCooldown(maxOf(retryAfterMs ?: 0L, 3 * 60 * 1000L))
            val code = if (httpCode == 429) -429 else -412
            val msg = if (httpCode == 429) "请求过于频繁，请稍后重试" else "请求被风控拦截，请稍后重试或扫码登录 B 站账号"
            throw BiliApiException(code, msg)
        }
        val finalCode = obj.int("code", 0)
        if (finalCode == -352 || finalCode == -412 || finalCode == -429 || finalCode == -799) {
            tripRiskCooldown(maxOf(retryAfterMs ?: 0L, 3 * 60 * 1000L))
        }
        if (finalCode != 0) {
            val msg = obj.str("message").ifBlank { obj.str("msg").ifBlank { "未知接口错误" } }
            throw BiliApiException(finalCode, msg)
        }
        obj
    }

    suspend fun getRawJson(url: String, client: OkHttpClient = apiClient): JsonElement =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                val raw = resp.body?.string().orEmpty()
                json.parseToJsonElement(raw)
            }
        }

    suspend fun postForm(url: String, fields: Map<String, String>): JsonObject =
        withContext(Dispatchers.IO) {
            val formBuilder = FormBody.Builder()
            fields.forEach { (k, v) -> formBuilder.add(k, v) }
            val req = Request.Builder().url(url).post(formBuilder.build()).build()
            apiClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (raw.isBlank()) JsonObject(emptyMap()) else json.parseToJsonElement(raw).jsonObject
            }
        }

    suspend fun postJson(url: String, jsonBody: String): JsonObject =
        withContext(Dispatchers.IO) {
            val body = jsonBody.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
            val req = Request.Builder()
                .url(url)
                .header("Origin", "https://www.bilibili.com")
                .header("Referer", "https://www.bilibili.com/")
                .post(body)
                .build()
            apiClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (raw.isBlank()) JsonObject(emptyMap()) else json.parseToJsonElement(raw).jsonObject
            }
        }

    suspend fun postMultipart(
        url: String,
        fileFieldName: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        fields: Map<String, String> = emptyMap(),
    ): JsonObject = withContext(Dispatchers.IO) {
        val bodyBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)
        fields.forEach { (k, v) -> bodyBuilder.addFormDataPart(k, v) }
        bodyBuilder.addFormDataPart(
            fileFieldName,
            fileName,
            bytes.toRequestBody(mimeType.toMediaTypeOrNull()),
        )
        val req = Request.Builder().url(url).post(bodyBuilder.build()).build()
        apiClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (raw.isBlank()) JsonObject(emptyMap()) else json.parseToJsonElement(raw).jsonObject
        }
    }

    suspend fun resolveRedirectUrl(shortUrl: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(shortUrl).get().build()
        apiClient.newCall(req).execute().use { resp ->
            resp.request.url.toString()
        }
    }

    companion object {
        const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        const val BILI_REFERER = "https://www.bilibili.com/"
        const val BILI_ORIGIN = "https://www.bilibili.com"
    }
}
