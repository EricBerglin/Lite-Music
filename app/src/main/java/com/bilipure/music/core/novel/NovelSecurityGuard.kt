package com.bilipure.music.core.novel

import com.bilipure.music.core.network.SmartDualStackDns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.URI
import java.nio.charset.Charset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Security & SSRF guard for all Novel network requests and imported BookSource rules:
 * - Enforces HTTPS (blocks cleartext HTTP for remote rules and imports).
 * - Blocks localhost, loopback, private RFC1918, link-local, and IPv6 ULA/loopback addresses.
 * - Validates redirect targets against the source's allowed domain list.
 * - Caps response bodies to prevent OOM or hostile payload bombs.
 * - Explicitly forbids untrusted script rules (`<js>`, `@js:`, `java.`).
 */
object NovelSecurityGuard {
    const val MAX_RESPONSE_BYTES = 4 * 1024 * 1024 // 4 MB cap for HTML/JSON/text responses
    const val MAX_RULE_IMPORT_BYTES = 2 * 1024 * 1024 // 2 MB cap for imported JSON rules
    const val MAX_REDIRECTS = 4

    private val FORBIDDEN_SCRIPT_PATTERNS = listOf(
        Regex("<js>", RegexOption.IGNORE_CASE),
        Regex("</js>", RegexOption.IGNORE_CASE),
        Regex("@js:", RegexOption.IGNORE_CASE),
        Regex("""\bjava\.[a-zA-Z]"""),
        Regex("""\bRuntime\.getRuntime"""),
        Regex("""javascript:""", RegexOption.IGNORE_CASE),
    )

    fun containsForbiddenScript(ruleText: String?): Boolean {
        if (ruleText.isNullOrBlank()) return false
        return FORBIDDEN_SCRIPT_PATTERNS.any { it.containsMatchIn(ruleText) }
    }

    fun extractHost(url: String): String =
        runCatching { URI(url.trim()).host.orEmpty().lowercase() }.getOrDefault("")

    fun isSafeRemoteUrl(
        rawUrl: String,
        allowedDomains: List<String> = emptyList(),
        requireHttps: Boolean = true,
    ): Boolean {
        val parsed = rawUrl.trim().toHttpUrlOrNull() ?: return false
        if (requireHttps && !parsed.isHttps) return false
        if (!parsed.isHttps && parsed.scheme != "http") return false
        val host = parsed.host.lowercase()
        if (host.isBlank() || isPrivateOrLocalHost(host)) return false
        if (allowedDomains.isNotEmpty()) {
            val matched = allowedDomains.any { allowed ->
                val clean = allowed.trim().lowercase().removePrefix(".")
                clean.isNotBlank() && (host == clean || host.endsWith(".$clean"))
            }
            if (!matched) return false
        }
        return true
    }

    fun isPrivateOrLocalHost(host: String): Boolean {
        val h = host.trim().lowercase().trim('[', ']')
        if (h.isBlank()) return true
        if (h == "localhost" || h.endsWith(".localhost") || h.endsWith(".local") || h.endsWith(".internal")) return true
        if (h == "::1" || h == "0:0:0:0:0:0:0:1" || h.startsWith("fe80:") || h.startsWith("fc") || h.startsWith("fd")) return true

        // Literal IPv4 fast check (works offline without DNS lookup)
        val ipv4Parts = h.split('.')
        if (ipv4Parts.size == 4 && ipv4Parts.all { it.toIntOrNull() in 0..255 }) {
            val a = ipv4Parts[0].toInt()
            val b = ipv4Parts[1].toInt()
            if (a == 0 || a == 10 || a == 127) return true
            if (a == 169 && b == 254) return true
            if (a == 172 && b in 16..31) return true
            if (a == 192 && b == 168) return true
            if (a == 100 && b in 64..127) return true // CGNAT
            return false
        }
        return false
    }

    fun verifyResolvedAddressesSafe(host: String): Boolean {
        if (isPrivateOrLocalHost(host)) return false
        return runCatching {
            val addrs = InetAddress.getAllByName(host)
            addrs.isNotEmpty() && addrs.none { addr ->
                addr.isAnyLocalAddress ||
                    addr.isLoopbackAddress ||
                    addr.isLinkLocalAddress ||
                    addr.isSiteLocalAddress ||
                    addr.isMulticastAddress ||
                    isPrivateOrLocalHost(addr.hostAddress.orEmpty())
            }
        }.getOrDefault(false)
    }
}

/**
 * Isolated, strictly cookie-free & credential-free OkHttpClient for the Novel Reader module.
 * - NEVER attaches Bilibili CookieJar, SESSDATA, DeepSeek API Key, or Zhihu secrets.
 * - Uses strict default Android TLS certificate validation (NEVER trusts self-signed/invalid certs).
 * - Manually inspects redirects to prevent cross-domain hijacking or SSRF redirect bypasses.
 * - Enforces per-host polite request pacing and bounded response size.
 */
class NovelHttpClient(
    private val smartDns: SmartDualStackDns = SmartDualStackDns(),
) {
    private val pool = ConnectionPool(6, 2, TimeUnit.MINUTES)
    private val hostLastRequestMs = ConcurrentHashMap<String, Long>()

    val client: OkHttpClient = OkHttpClient.Builder()
        .dns(smartDns)
        .connectionPool(pool)
        .dispatcher(Dispatcher().apply { maxRequests = 16; maxRequestsPerHost = 4 })
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(14, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(false) // Handled manually with SSRF + domain allowlist verification!
        .followSslRedirects(false)
        .build()

    data class NovelHttpResponse(
        val code: Int,
        val finalUrl: String,
        val contentType: String,
        val bodyBytes: ByteArray,
        val latencyMs: Long,
    ) {
        fun decodeText(preferredCharset: String = "UTF-8"): String {
            if (bodyBytes.isEmpty()) return ""
            val headerCharset = Regex("""charset=([A-Za-z0-9_\-]+)""", RegexOption.IGNORE_CASE)
                .find(contentType)?.groupValues?.getOrNull(1)
            val candidates = listOfNotNull(headerCharset, preferredCharset.takeIf { it.isNotBlank() }, "UTF-8", "GB18030", "GBK")
                .distinct()
            for (name in candidates) {
                val cs = runCatching { Charset.forName(name) }.getOrNull() ?: continue
                val decoded = runCatching { String(bodyBytes, cs) }.getOrNull() ?: continue
                val replacementRatio = decoded.count { it == '\uFFFD' }.toDouble() / decoded.length.coerceAtLeast(1)
                if (replacementRatio < 0.02) return decoded
            }
            return String(bodyBytes, Charsets.UTF_8)
        }
    }

    suspend fun get(
        url: String,
        allowedDomains: List<String> = emptyList(),
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = 10_000L,
        minIntervalMs: Long = 0L,
        maxBytes: Int = NovelSecurityGuard.MAX_RESPONSE_BYTES,
        userAgent: String = DEFAULT_READER_UA,
    ): NovelHttpResponse = withContext(Dispatchers.IO) {
        var currentUrl = url.trim()
        val startNs = System.nanoTime()

        for (hop in 0..NovelSecurityGuard.MAX_REDIRECTS) {
            if (!NovelSecurityGuard.isSafeRemoteUrl(currentUrl, allowedDomains, requireHttps = true)) {
                throw IOException("已拦截不安全或超出允许域名的请求：$currentUrl")
            }
            val host = NovelSecurityGuard.extractHost(currentUrl)
            if (!NovelSecurityGuard.verifyResolvedAddressesSafe(host)) {
                throw IOException("已拦截内网或无效主机：$host")
            }

            if (minIntervalMs > 0L) {
                val now = System.currentTimeMillis()
                val last = hostLastRequestMs[host] ?: 0L
                val wait = (last + minIntervalMs) - now
                if (wait in 1L..2_500L) {
                    kotlinx.coroutines.delay(wait)
                }
                hostLastRequestMs[host] = System.currentTimeMillis()
            }

            val reqBuilder = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", userAgent)
                .header("Accept", "application/json, text/html, text/plain, application/xml;q=0.9, */*;q=0.8")
                .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
                .removeHeader("Cookie")
                .removeHeader("Authorization")

            headers.forEach { (k, v) ->
                val lower = k.lowercase()
                // Never allow custom headers to smuggle platform credentials
                if (lower != "cookie" && lower != "authorization") {
                    reqBuilder.header(k, v)
                }
            }

            val callClient = if (timeoutMs in 2_000L..30_000L) {
                client.newBuilder()
                    .connectTimeout(timeoutMs.coerceAtMost(10_000L), TimeUnit.MILLISECONDS)
                    .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                    .build()
            } else {
                client
            }

            callClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code in 301..308) {
                    val loc = resp.header("Location").orEmpty()
                    val resolved = resp.request.url.resolve(loc)?.toString()
                        ?: throw IOException("重定向地址无效")
                    currentUrl = resolved
                    continue
                }
                if (!resp.isSuccessful) {
                    throw IOException("HTTP ${resp.code}: ${resp.message}")
                }
                val body = resp.body ?: throw IOException("空响应体")
                val bytes = readBoundedBytes(body.byteStream(), maxBytes)
                val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                return@withContext NovelHttpResponse(
                    code = resp.code,
                    finalUrl = resp.request.url.toString(),
                    contentType = resp.header("Content-Type").orEmpty(),
                    bodyBytes = bytes,
                    latencyMs = latencyMs,
                )
            }
        }
        throw IOException("重定向次数过多：$url")
    }

    fun onNetworkSwitch() {
        pool.evictAll()
    }

    private fun readBoundedBytes(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        input.use { stream ->
            while (true) {
                val n = stream.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxBytes) {
                    throw IOException("响应体超过安全上限（${maxBytes / 1024} KB）")
                }
                out.write(buf, 0, n)
            }
        }
        return out.toByteArray()
    }

    companion object {
        const val DEFAULT_READER_UA =
            "MikuMikuNovelReader/1.2 (Android; OpenAccessReader; https://github.com/EricBerglin/Lite-Music)"
    }
}
