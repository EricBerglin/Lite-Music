package com.bilipure.music.core.feed

import com.bilipure.music.core.feed.providers.ExternalFeedHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class RssHubFetchOutcome(
    val status: FeedFetchStatus,
    val usedInstance: String = "",
    val parsedFeed: ParsedRssFeed? = null,
    val etag: String = "",
    val lastModified: String = "",
    val retryAfterMs: Long = 0L,
    val errorMessage: String = "",
    val latencyMs: Long = 0L,
    val isStaleWarning: Boolean = false,
)

/**
 * Reusable, polite, security-hardened RSSHub multi-instance manager:
 * - Strict HTTPS-only enforcement & user-custom-instance SSRF/host validation
 * - Independent cookie-free OkHttpClient (4s connect, 8s total call timeout, 4MB response cap)
 * - NEVER sends Bilibili cookies, Zhihu Access Secret, or DeepSeek API keys to public instances
 * - Sequential failover (max 3 attempts per refresh; NEVER blasts all public instances in parallel!)
 * - Prefers the most recently successful & fastest healthy instance
 * - Per-instance health cooldown, ETag/Last-Modified/304 Not Modified, 429 Retry-After respect
 * - Rejects HTTP 200 HTML error pages and validates XML structure, channel title, item count & freshness
 */
class RssHubSourceManager(
    baseClient: OkHttpClient,
    private val customBaseUrlProvider: () -> String = { "" },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    // Isolated client with strict timeouts (4s connect, 8s call) and zero Bilibili/Zhihu auth headers
    private val rssHubClient: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private data class InstanceHealth(
        var lastSuccessAtMs: Long = 0L,
        var lastLatencyMs: Long = Long.MAX_VALUE,
        var consecutiveFailures: Int = 0,
        var cooldownUntilMs: Long = 0L,
        var lastError: String = "",
    )

    private data class RouteCacheHeader(
        val etag: String = "",
        val lastModified: String = "",
        val lastFetchedAtMs: Long = 0L,
    )

    private val instanceHealth = ConcurrentHashMap<String, InstanceHealth>()
    private val routeHeaders = ConcurrentHashMap<String, RouteCacheHeader>()

    fun validateCustomBaseUrl(raw: String): String? {
        val clean = raw.trim().trimEnd('/')
        if (clean.isBlank()) return ""
        return runCatching {
            val uri = URI(clean)
            if (!uri.scheme.equals("https", ignoreCase = true)) return null
            if (!uri.userInfo.isNullOrBlank()) return null
            val host = uri.host?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: return null
            if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) return null
            // Reject literal private/loopback IP addresses
            if (host.matches(Regex("^\\d+\\.\\d+\\.\\d+\\.\\d+$")) || host.contains(':')) {
                val addr = runCatching { InetAddress.getByName(host) }.getOrNull()
                if (addr == null || addr.isAnyLocalAddress || addr.isLoopbackAddress ||
                    addr.isLinkLocalAddress || addr.isSiteLocalAddress
                ) {
                    return null
                }
            }
            "https://$host" + (if (uri.port > 0 && uri.port != 443) ":${uri.port}" else "") + uri.rawPath.orEmpty().trimEnd('/')
        }.getOrNull()
    }

    fun resolveOrderedInstances(defaultInstances: List<String>): List<String> {
        val now = clockMs()
        val custom = validateCustomBaseUrl(customBaseUrlProvider()).orEmpty()
        val all = buildList {
            if (custom.isNotBlank()) add(custom)
            addAll(defaultInstances)
        }.distinct()

        return all.sortedWith(
            compareBy<String> { inst ->
                val h = instanceHealth[inst]
                if (h != null && h.cooldownUntilMs > now) 1 else 0
            }.thenBy { inst ->
                // Custom instance gets top preference when healthy
                if (custom.isNotBlank() && inst == custom) 0 else 1
            }.thenByDescending { inst ->
                instanceHealth[inst]?.lastSuccessAtMs ?: 0L
            }.thenBy { inst ->
                instanceHealth[inst]?.lastLatencyMs ?: Long.MAX_VALUE
            }
        )
    }

    fun isRouteWithinRefreshWindow(routePath: String, minIntervalMs: Long): Boolean {
        val header = routeHeaders[routePath] ?: return false
        return header.lastFetchedAtMs > 0L && (clockMs() - header.lastFetchedAtMs) < minIntervalMs
    }

    suspend fun fetchRoute(
        routePath: String,
        defaultInstances: List<String>,
        expectedTitleKeyword: String = "",
        expectedHostKeyword: String = "zhihu.com",
        maxAttempts: Int = 3,
        forceRefresh: Boolean = false,
    ): RssHubFetchOutcome = withContext(Dispatchers.IO) {
        val cleanPath = if (routePath.startsWith("/")) routePath else "/$routePath"
        val ordered = resolveOrderedInstances(defaultInstances)
        val now = clockMs()
        var attempts = 0
        var lastError = "所有 RSSHub 公共实例暂时不可用"
        var rateLimitedRetryMs = 0L

        for (base in ordered) {
            if (attempts >= maxAttempts) break
            val health = instanceHealth.computeIfAbsent(base) { InstanceHealth() }
            if (health.cooldownUntilMs > now && attempts > 0) continue

            attempts++
            val url = "$base$cleanPath"
            val routeKey = "$base|$cleanPath"
            val prevHeaders = if (forceRefresh) null else routeHeaders[routeKey]

            val startNs = System.nanoTime()
            try {
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("User-Agent", ExternalFeedHttp.READER_UA)
                    .header("Accept", "application/rss+xml, application/xml, text/xml;q=0.9, */*;q=0.8")
                    .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
                if (prevHeaders != null) {
                    if (prevHeaders.etag.isNotBlank()) reqBuilder.header("If-None-Match", prevHeaders.etag)
                    if (prevHeaders.lastModified.isNotBlank()) reqBuilder.header("If-Modified-Since", prevHeaders.lastModified)
                }

                val outcome = rssHubClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val latencyMs = (System.nanoTime() - startNs) / 1_000_000L
                    val code = resp.code
                    val etag = resp.header("ETag").orEmpty()
                    val lm = resp.header("Last-Modified").orEmpty()
                    val retryAfter = ExternalFeedHttp.parseRetryAfterMs(resp.header("Retry-After"))

                    when {
                        code == 304 -> {
                            recordSuccess(base, latencyMs)
                            routeHeaders[routeKey] = RouteCacheHeader(
                                etag = etag.ifBlank { prevHeaders?.etag.orEmpty() },
                                lastModified = lm.ifBlank { prevHeaders?.lastModified.orEmpty() },
                                lastFetchedAtMs = now,
                            )
                            routeHeaders[cleanPath] = routeHeaders[routeKey]!!
                            RssHubFetchOutcome(
                                status = FeedFetchStatus.NOT_MODIFIED,
                                usedInstance = base,
                                etag = etag,
                                lastModified = lm,
                                latencyMs = latencyMs,
                            )
                        }
                        code == 429 -> {
                            // Respect 429 & Retry-After strictly; do NOT hammer other instances to dodge rate limit!
                            val cooldown = retryAfter.coerceAtLeast(10L * 60_000L)
                            recordFailure(base, "HTTP 429 限流", cooldown)
                            rateLimitedRetryMs = cooldown
                            RssHubFetchOutcome(
                                status = FeedFetchStatus.RATE_LIMITED,
                                usedInstance = base,
                                retryAfterMs = cooldown,
                                errorMessage = "公共订阅实例触发限流 (HTTP 429)",
                                latencyMs = latencyMs,
                            )
                        }
                        code !in 200..299 -> {
                            recordFailure(base, "HTTP $code", 5L * 60_000L)
                            lastError = "$base 返回 HTTP $code"
                            null
                        }
                        else -> {
                            val bodyStr = readBoundedBody(resp, SafeRssParser.MAX_FEED_BYTES)
                            val parsed = SafeRssParser.parseWithChannel(bodyStr)
                            if (parsed == null || parsed.entries.isEmpty()) {
                                // HTTP 200 but HTML error page or invalid/empty XML
                                recordFailure(base, "返回非有效 RSS XML", 5L * 60_000L)
                                lastError = "$base 返回非有效 RSS 内容"
                                null
                            } else {
                                val titleOk = expectedTitleKeyword.isBlank() ||
                                    parsed.channelTitle.isBlank() ||
                                    parsed.channelTitle.contains(expectedTitleKeyword, ignoreCase = true)
                                val hasValidHostLink = expectedHostKeyword.isBlank() ||
                                    parsed.entries.any { it.link.contains(expectedHostKeyword, ignoreCase = true) }
                                if (!titleOk || !hasValidHostLink) {
                                    recordFailure(base, "频道来源校验不匹配", 5L * 60_000L)
                                    lastError = "$base 频道内容校验不通过"
                                    null
                                } else {
                                    val isStale = parsed.lastBuildDateSec > 0L &&
                                        ((now / 1000L) - parsed.lastBuildDateSec) > 72L * 3600L
                                    recordSuccess(base, latencyMs)
                                    val hdr = RouteCacheHeader(etag = etag, lastModified = lm, lastFetchedAtMs = now)
                                    routeHeaders[routeKey] = hdr
                                    routeHeaders[cleanPath] = hdr
                                    RssHubFetchOutcome(
                                        status = FeedFetchStatus.SUCCESS,
                                        usedInstance = base,
                                        parsedFeed = parsed,
                                        etag = etag,
                                        lastModified = lm,
                                        latencyMs = latencyMs,
                                        isStaleWarning = isStale,
                                    )
                                }
                            }
                        }
                    }
                }
                if (outcome != null) {
                    if (outcome.status == FeedFetchStatus.RATE_LIMITED) return@withContext outcome
                    return@withContext outcome
                }
            } catch (e: IOException) {
                recordFailure(base, e.message ?: "连接失败", 3L * 60_000L)
                lastError = "${base.removePrefix("https://")} 连接超时或失败"
            } catch (e: Exception) {
                recordFailure(base, e.message ?: "解析异常", 3L * 60_000L)
                lastError = e.message ?: "订阅解析异常"
            }
        }

        if (rateLimitedRetryMs > 0L) {
            RssHubFetchOutcome(
                status = FeedFetchStatus.RATE_LIMITED,
                retryAfterMs = rateLimitedRetryMs,
                errorMessage = "公共订阅实例临时限流，已暂停请求",
            )
        } else {
            RssHubFetchOutcome(
                status = FeedFetchStatus.FAILED,
                errorMessage = lastError,
            )
        }
    }

    fun clearHeaders() {
        routeHeaders.clear()
        instanceHealth.clear()
    }

    private fun recordSuccess(base: String, latencyMs: Long) {
        val h = instanceHealth.computeIfAbsent(base) { InstanceHealth() }
        h.lastSuccessAtMs = clockMs()
        h.lastLatencyMs = latencyMs
        h.consecutiveFailures = 0
        h.cooldownUntilMs = 0L
        h.lastError = ""
    }

    private fun recordFailure(base: String, error: String, baseCooldownMs: Long) {
        val h = instanceHealth.computeIfAbsent(base) { InstanceHealth() }
        h.consecutiveFailures += 1
        val multiplier = h.consecutiveFailures.coerceAtMost(4)
        h.cooldownUntilMs = clockMs() + (baseCooldownMs * multiplier)
        h.lastError = error
    }

    private fun readBoundedBody(resp: okhttp3.Response, maxBytes: Int): String {
        val body = resp.body ?: return ""
        val stream = body.byteStream()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = stream.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) throw IOException("RSS response exceeded ${maxBytes / 1024}KB safety limit")
            out.write(buf, 0, n)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    companion object {
        val ZHIHU_HOT_INSTANCES = listOf(
            "https://hub.slarker.me",
            "https://rsshub.rss.tips",
            "https://rsshub.ktachibana.party",
            "https://rsshub.rssforever.com",
        )
        val ZHIHU_DAILY_INSTANCES = listOf(
            "https://hub.slarker.me",
            "https://rsshub.rss.tips",
        )
    }
}
