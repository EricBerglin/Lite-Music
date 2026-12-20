package com.bilipure.music.core.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * Planned download candidate with explicit route metadata.
 */
data class DownloadRouteCandidate(
    val route: UpdateRouteKind,
    val url: String,
)

/**
 * Planned version-check candidate route.
 */
data class VersionCheckRouteCandidate(
    val route: UpdateRouteKind,
    val url: String,
    val isGitHubApi: Boolean,
)

/**
 * Streaming download response abstraction for JVM unit testing & OkHttp production transport.
 */
interface UpdateStreamResponse : Closeable {
    val httpCode: Int
    val contentType: String
    val contentLength: Long
    val contentRange: String?
    val inputStream: InputStream
}

interface UpdateDownloadTransport {
    suspend fun openStream(url: String, headers: Map<String, String>): UpdateStreamResponse
}

data class DownloadProgressEvent(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val route: UpdateRouteKind,
    val isSwitchingRoute: Boolean = false,
)

data class ApkDownloadResult(
    val file: File,
    val usedRoute: UpdateRouteKind,
    val bytesDownloadedThisRun: Long,
    val resumedFromBytes: Long,
)

/**
 * Centralized multi-source route planner & latency tracker:
 * - Constructs official & verified mirror URLs for both version check and APK downloads
 * - Tracks last successful route + latency so AUTO mode prefers the proven fast path
 * - Never permits unverified hosts or non-HTTPS URLs.
 */
class UpdateSourceManager(
    initialLastFastestRoute: UpdateRouteKind? = null,
    initialLastLatencyMs: Long = 0L,
    private val onPersistRouteMetric: (UpdateRouteKind, Long) -> Unit = { _, _ -> },
) {
    @Volatile
    var lastSuccessfulRoute: UpdateRouteKind? = initialLastFastestRoute
        private set

    @Volatile
    var lastLatencyMs: Long = initialLastLatencyMs
        private set

    fun recordRouteSuccess(route: UpdateRouteKind, latencyMs: Long) {
        lastSuccessfulRoute = route
        lastLatencyMs = latencyMs.coerceAtLeast(1L)
        onPersistRouteMetric(route, lastLatencyMs)
    }

    /**
     * Builds mirror URL strictly from verified [UpdateConstants.MIRROR_PREFIXES] wrapping an official GitHub URL.
     */
    fun buildMirrorUrl(officialGitHubUrl: String, mirrorIndex: Int = 0): String {
        val prefix = UpdateConstants.MIRROR_PREFIXES.getOrElse(mirrorIndex) { UpdateConstants.MIRROR_PREFIXES.first() }
        val cleanUrl = officialGitHubUrl.trim()
        require(UpdateManifestVerifier.isAllowedUrl(cleanUrl, allowMirrors = false)) {
            "Refusing to mirror untrusted URL: $cleanUrl"
        }
        return prefix + cleanUrl
    }

    /**
     * Orders version-check routes according to user preference and remembered route latency.
     */
    fun planVersionCheckRoutes(preference: UpdateSourcePreference): List<VersionCheckRouteCandidate> {
        val officialApi = VersionCheckRouteCandidate(
            route = UpdateRouteKind.OFFICIAL_API,
            url = UpdateConstants.GITHUB_RELEASES_API_URL,
            isGitHubApi = true,
        )
        val officialStatic = VersionCheckRouteCandidate(
            route = UpdateRouteKind.OFFICIAL_STATIC,
            url = UpdateConstants.GITHUB_LATEST_MANIFEST_URL,
            isGitHubApi = false,
        )
        val mirrorPrimary = VersionCheckRouteCandidate(
            route = UpdateRouteKind.MIRROR_PRIMARY,
            url = buildMirrorUrl(UpdateConstants.GITHUB_LATEST_MANIFEST_URL, 0),
            isGitHubApi = false,
        )
        val mirrorBackup = VersionCheckRouteCandidate(
            route = UpdateRouteKind.MIRROR_BACKUP,
            url = buildMirrorUrl(UpdateConstants.GITHUB_LATEST_MANIFEST_URL, 1),
            isGitHubApi = false,
        )

        return when (preference) {
            UpdateSourcePreference.OFFICIAL -> listOf(officialApi, officialStatic)
            UpdateSourcePreference.MIRROR -> listOf(mirrorPrimary, mirrorBackup)
            UpdateSourcePreference.AUTO -> {
                val base = listOf(mirrorPrimary, officialApi, officialStatic, mirrorBackup)
                val remembered = lastSuccessfulRoute
                if (remembered != null) {
                    val preferred = base.filter { it.route == remembered }
                    val rest = base.filter { it.route != remembered }
                    preferred + rest
                } else {
                    base
                }
            }
        }
    }

    /**
     * Orders APK download candidate routes according to user preference & recent successful route.
     */
    fun planApkDownloadRoutes(
        officialDownloadUrl: String,
        preference: UpdateSourcePreference,
    ): List<DownloadRouteCandidate> {
        require(UpdateManifestVerifier.isOfficialReleaseDownloadUrl(officialDownloadUrl)) {
            "Untrusted APK download URL: $officialDownloadUrl"
        }
        val official = DownloadRouteCandidate(UpdateRouteKind.OFFICIAL_STATIC, officialDownloadUrl)
        val mirrorPrimary = DownloadRouteCandidate(
            UpdateRouteKind.MIRROR_PRIMARY,
            buildMirrorUrl(officialDownloadUrl, 0),
        )
        val mirrorBackup = DownloadRouteCandidate(
            UpdateRouteKind.MIRROR_BACKUP,
            buildMirrorUrl(officialDownloadUrl, 1),
        )

        return when (preference) {
            UpdateSourcePreference.OFFICIAL -> listOf(official)
            UpdateSourcePreference.MIRROR -> listOf(mirrorPrimary, mirrorBackup)
            UpdateSourcePreference.AUTO -> {
                val remembered = lastSuccessfulRoute
                when (remembered) {
                    UpdateRouteKind.OFFICIAL_API, UpdateRouteKind.OFFICIAL_STATIC ->
                        listOf(official, mirrorPrimary, mirrorBackup)
                    UpdateRouteKind.MIRROR_BACKUP ->
                        listOf(mirrorBackup, mirrorPrimary, official)
                    else ->
                        listOf(mirrorPrimary, official, mirrorBackup)
                }
            }
        }
    }

    companion object {
        /**
         * Creates a strictly isolated OkHttpClient for update operations ONLY:
         * - NO CookieJar (never sends Bilibili cookies!)
         * - NO Bilibili headers or AI API keys
         * - Enforces HTTPS + host allowlist on every request and every redirect hop
         * - Uses default platform TLS trust store (never trusts arbitrary/self-signed certs).
         */
        fun createIsolatedUpdateOkHttpClient(
            connectTimeoutMs: Long,
            readTimeoutMs: Long,
            callTimeoutMs: Long = 0L,
        ): OkHttpClient {
            val hostGuardInterceptor = Interceptor { chain ->
                val req = chain.request()
                val urlStr = req.url.toString()
                if (!UpdateManifestVerifier.isAllowedRedirectTarget(urlStr)) {
                    throw IOException("已阻止访问未在白名单内的不安全地址：${req.url.host}")
                }
                // Strip any accidental sensitive headers
                val cleanReq = req.newBuilder()
                    .removeHeader("Cookie")
                    .removeHeader("Authorization")
                    .header("User-Agent", UpdateConstants.USER_AGENT)
                    .build()
                val resp = chain.proceed(cleanReq)
                val location = resp.header("Location")
                if (resp.isRedirect && !location.isNullOrBlank()) {
                    val resolved = req.url.resolve(location)?.toString().orEmpty()
                    if (!UpdateManifestVerifier.isAllowedRedirectTarget(resolved)) {
                        resp.close()
                        throw IOException("已阻止重定向至不受信任的主机")
                    }
                }
                resp
            }

            return OkHttpClient.Builder()
                .connectTimeout(connectTimeoutMs, TimeUnit.MILLISECONDS)
                .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
                .apply {
                    if (callTimeoutMs > 0L) callTimeout(callTimeoutMs, TimeUnit.MILLISECONDS)
                }
                .followRedirects(true)
                .followSslRedirects(true)
                .addNetworkInterceptor(hostGuardInterceptor)
                .build()
        }
    }
}

/**
 * Production OkHttp implementation of [UpdateDownloadTransport].
 */
class OkHttpUpdateDownloadTransport(
    private val client: OkHttpClient,
) : UpdateDownloadTransport {
    override suspend fun openStream(url: String, headers: Map<String, String>): UpdateStreamResponse =
        withContext(Dispatchers.IO) {
            if (!UpdateManifestVerifier.isAllowedUrl(url, allowMirrors = true)) {
                throw IOException("下载地址未通过安全白名单校验")
            }
            val builder = Request.Builder().url(url).get()
            headers.forEach { (k, v) -> builder.header(k, v) }
            val resp: Response = client.newCall(builder.build()).execute()
            val body = resp.body
            if (body == null) {
                resp.close()
                throw IOException("下载响应内容为空")
            }
            object : UpdateStreamResponse {
                override val httpCode: Int = resp.code
                override val contentType: String = resp.header("Content-Type").orEmpty()
                override val contentLength: Long = body.contentLength()
                override val contentRange: String? = resp.header("Content-Range")
                override val inputStream: InputStream = body.byteStream()
                override fun close() {
                    resp.close()
                }
            }
        }
}

/**
 * Multi-route resumable APK downloader with:
 * - Automatic failover across candidate routes (Official <-> Mirror)
 * - HTTP Range (`206 Partial Content`) + strict `Content-Range` validation
 * - Cross-route partial file identity guard (`.part.meta` stores versionCode + sha256 + size + fileName)
 * - Automatic full restart when server returns `200 OK` (no range support)
 * - Immediate rejection of HTML error pages (`text/html`, non-ZIP magic bytes at offset 0)
 * - Strict max APK size guard & bounded retry per route
 * - Real-time speed calculation and throttled progress callbacks.
 */
class UpdateApkDownloader(
    private val transport: UpdateDownloadTransport,
    private val sourceManager: UpdateSourceManager,
    private val maxRetriesPerRoute: Int = 2,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    suspend fun downloadApk(
        update: AvailableUpdateInfo,
        asset: UpdateAssetItem,
        preference: UpdateSourcePreference,
        targetFile: File,
        onProgress: (DownloadProgressEvent) -> Unit,
    ): ApkDownloadResult {
        val routes = sourceManager.planApkDownloadRoutes(asset.downloadUrl, preference)
        require(routes.isNotEmpty()) { "无可用的下载线路" }

        val partFile = File(targetFile.parentFile, "${targetFile.name}.part")
        val metaFile = File(targetFile.parentFile, "${targetFile.name}.part.meta")
        val expectedIdentity = buildPartIdentity(update.versionCode, asset)

        // Verify existing .part file belongs to the EXACT same version + variant + sha256 before resuming!
        if (partFile.exists()) {
            val savedIdentity = runCatching { if (metaFile.exists()) metaFile.readText().trim() else "" }.getOrDefault("")
            if (savedIdentity != expectedIdentity || partFile.length() > asset.sizeBytes || partFile.length() > UpdateConstants.MAX_APK_BYTES) {
                runCatching { partFile.delete() }
                runCatching { metaFile.delete() }
            }
        }

        val initialPartBytes = if (partFile.exists()) partFile.length() else 0L
        var lastError: Throwable? = null

        for ((routeIdx, candidate) in routes.withIndex()) {
            if (routeIdx > 0) {
                onProgress(
                    DownloadProgressEvent(
                        downloadedBytes = if (partFile.exists()) partFile.length() else 0L,
                        totalBytes = asset.sizeBytes,
                        speedBytesPerSec = 0L,
                        route = candidate.route,
                        isSwitchingRoute = true,
                    )
                )
            }

            var attempt = 0
            while (attempt < maxRetriesPerRoute) {
                attempt++
                coroutineContext.ensureActive()
                val attemptStartMs = clockMs()
                try {
                    val bytesThisAttempt = downloadFromRoute(
                        candidate = candidate,
                        asset = asset,
                        expectedIdentity = expectedIdentity,
                        partFile = partFile,
                        metaFile = metaFile,
                        onProgress = onProgress,
                    )
                    // Download completed to expected length -> promote .part to targetFile atomically
                    if (targetFile.exists()) targetFile.delete()
                    if (!partFile.renameTo(targetFile)) {
                        partFile.copyTo(targetFile, overwrite = true)
                        partFile.delete()
                    }
                    runCatching { metaFile.delete() }
                    sourceManager.recordRouteSuccess(candidate.route, (clockMs() - attemptStartMs).coerceAtLeast(1L))
                    return ApkDownloadResult(
                        file = targetFile,
                        usedRoute = candidate.route,
                        bytesDownloadedThisRun = bytesThisAttempt,
                        resumedFromBytes = initialPartBytes,
                    )
                } catch (ce: CancellationException) {
                    // Keep valid .part + .part.meta on pause/cancel so later retry can resume cleanly?
                    // Only if user explicitly cancels we still leave no corrupted file if < 4KB.
                    if (partFile.exists() && partFile.length() < 4096L) {
                        runCatching { partFile.delete() }
                        runCatching { metaFile.delete() }
                    }
                    throw ce
                } catch (e: HtmlOrInvalidContentException) {
                    // Mirror returned an HTML error/challenge page: wipe any corrupted start bytes and switch route immediately!
                    lastError = e
                    runCatching { partFile.delete() }
                    runCatching { metaFile.delete() }
                    break
                } catch (e: OversizedApkException) {
                    lastError = e
                    runCatching { partFile.delete() }
                    runCatching { metaFile.delete() }
                    break
                } catch (e: Throwable) {
                    lastError = e
                    // On 404/403/416, switch route immediately without wasting retries on same route
                    if (e is UpdateHttpException && e.httpCode in setOf(403, 404, 410)) {
                        break
                    }
                    if (e is UpdateHttpException && e.httpCode == 416) {
                        runCatching { partFile.delete() }
                        runCatching { metaFile.delete() }
                    }
                }
            }
        }

        throw buildFriendlyDownloadFailure(lastError, routes.size)
    }

    private suspend fun downloadFromRoute(
        candidate: DownloadRouteCandidate,
        asset: UpdateAssetItem,
        expectedIdentity: String,
        partFile: File,
        metaFile: File,
        onProgress: (DownloadProgressEvent) -> Unit,
    ): Long {
        val resumeOffset = if (partFile.exists() && partFile.length() in 1L until asset.sizeBytes) {
            partFile.length()
        } else {
            if (partFile.exists() && partFile.length() >= asset.sizeBytes) {
                return 0L
            }
            0L
        }

        val headers = LinkedHashMap<String, String>()
        headers["User-Agent"] = UpdateConstants.USER_AGENT
        headers["Accept"] = "application/vnd.android.package-archive, application/octet-stream, */*"
        if (resumeOffset > 0L) {
            headers["Range"] = "bytes=$resumeOffset-"
        }

        val resp = transport.openStream(candidate.url, headers)
        resp.use { r ->
            val code = r.httpCode
            if (code != 200 && code != 206) {
                throw UpdateHttpException(code, "HTTP $code")
            }

            // Reject HTML / JSON error pages immediately (common when public mirrors return rate-limit/block pages!)
            val ctLower = r.contentType.lowercase()
            if (ctLower.contains("text/html") || ctLower.contains("application/xhtml") ||
                ctLower.contains("text/plain") || ctLower.contains("application/json")
            ) {
                throw HtmlOrInvalidContentException("下载线路返回了网页错误页而非 APK 安装包（${r.contentType}）")
            }

            val appendMode: Boolean
            var downloaded: Long
            val totalExpected: Long

            if (resumeOffset > 0L && code == 206) {
                val parsedRange = parseContentRange(r.contentRange)
                    ?: throw IOException("断点续传响应缺少有效的 Content-Range 头")
                if (parsedRange.start != resumeOffset) {
                    throw IOException("断点续传起始字节不匹配（期望 $resumeOffset，实际 ${parsedRange.start}）")
                }
                if (parsedRange.total > 0L && asset.sizeBytes > 0L && parsedRange.total != asset.sizeBytes) {
                    throw IOException("切换线路后检测到远端文件大小不一致，已拒绝拼接")
                }
                appendMode = true
                downloaded = resumeOffset
                totalExpected = parsedRange.total.takeIf { it > 0L } ?: asset.sizeBytes
            } else {
                // Either fresh download or server ignored Range and returned 200 OK -> restart cleanly from byte 0
                if (resumeOffset > 0L) {
                    runCatching { partFile.delete() }
                }
                appendMode = false
                downloaded = 0L
                val bodyLen = r.contentLength
                if (bodyLen > UpdateConstants.MAX_APK_BYTES) {
                    throw OversizedApkException("远端响应大小超过安全上限（${bodyLen} 字节）")
                }
                totalExpected = bodyLen.takeIf { it > 0L } ?: asset.sizeBytes
            }

            if (totalExpected > UpdateConstants.MAX_APK_BYTES) {
                throw OversizedApkException("安装包声明大小超过安全上限")
            }

            // Record identity metadata before writing bytes so later resume can verify consistency
            runCatching { metaFile.writeText(expectedIdentity) }

            var bytesWrittenThisCall = 0L
            var checkedMagic = appendMode && downloaded >= 4L
            val magicBuf = ByteArray(4)
            var magicCount = 0

            val startSpeedMs = clockMs()
            var lastSpeedSampleMs = startSpeedMs
            var lastSpeedSampleBytes = downloaded
            var currentSpeedBps = 0L
            var lastEmitMs = 0L

            FileOutputStream(partFile, appendMode).use { out ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    coroutineContext.ensureActive()
                    val n = r.inputStream.read(buf)
                    if (n < 0) break
                    if (n == 0) continue

                    // Validate APK/ZIP magic header ("PK\x03\x04") on the very first 4 bytes to catch HTML error pages
                    if (!checkedMagic) {
                        val copyLen = minOf(4 - magicCount, n)
                        System.arraycopy(buf, 0, magicBuf, magicCount, copyLen)
                        magicCount += copyLen
                        if (magicCount >= 4) {
                            checkedMagic = true
                            val isZip = magicBuf[0] == 0x50.toByte() &&
                                magicBuf[1] == 0x4B.toByte() &&
                                magicBuf[2] == 0x03.toByte() &&
                                magicBuf[3] == 0x04.toByte()
                            if (!isZip) {
                                throw HtmlOrInvalidContentException("下载内容不是有效的 APK 文件（可能为镜像错误页）")
                            }
                        }
                    }

                    downloaded += n
                    bytesWrittenThisCall += n

                    if (downloaded > UpdateConstants.MAX_APK_BYTES ||
                        (asset.sizeBytes > 0L && downloaded > asset.sizeBytes + 4096L)
                    ) {
                        throw OversizedApkException("下载数据超过预期安装包大小，已中止下载")
                    }

                    out.write(buf, 0, n)

                    val now = clockMs()
                    val dtSpeed = now - lastSpeedSampleMs
                    if (dtSpeed >= 400L) {
                        val deltaBytes = (downloaded - lastSpeedSampleBytes).coerceAtLeast(0L)
                        currentSpeedBps = (deltaBytes * 1000L) / dtSpeed.coerceAtLeast(1L)
                        lastSpeedSampleMs = now
                        lastSpeedSampleBytes = downloaded
                    }
                    if (now - lastEmitMs >= 150L || (totalExpected > 0L && downloaded >= totalExpected)) {
                        lastEmitMs = now
                        onProgress(
                            DownloadProgressEvent(
                                downloadedBytes = downloaded,
                                totalBytes = totalExpected,
                                speedBytesPerSec = currentSpeedBps,
                                route = candidate.route,
                                isSwitchingRoute = false,
                            )
                        )
                    }
                }
                out.flush()
            }

            if (asset.sizeBytes > 0L && downloaded < asset.sizeBytes) {
                throw IOException("安装包下载未完成（已接收 $downloaded / ${asset.sizeBytes} 字节）")
            }
            return bytesWrittenThisCall
        }
    }

    private fun buildPartIdentity(versionCode: Long, asset: UpdateAssetItem): String =
        "$versionCode|${asset.variant}|${asset.apkFileName}|${asset.sizeBytes}|${asset.sha256.lowercase()}"

    private fun buildFriendlyDownloadFailure(lastError: Throwable?, routesTried: Int): IOException {
        val multiHint = if (routesTried > 1) "所有可用线路均下载失败：" else ""
        val detail = when (lastError) {
            is HtmlOrInvalidContentException -> lastError.message ?: "镜像返回异常页面"
            is OversizedApkException -> lastError.message ?: "安装包体积异常"
            is SocketTimeoutException, is InterruptedIOException -> "下载连接超时，请检查网络或切换线路后重试"
            is UnknownHostException -> "无法连接更新服务器，请检查网络连接后重试"
            is UpdateHttpException -> "服务器返回异常（HTTP ${lastError.httpCode}）"
            else -> lastError?.message?.take(90) ?: "网络连接中断"
        }
        return IOException("$multiHint$detail", lastError)
    }

    data class ParsedContentRange(val start: Long, val end: Long, val total: Long)

    class HtmlOrInvalidContentException(message: String) : IOException(message)
    class OversizedApkException(message: String) : IOException(message)

    companion object {
        private val CONTENT_RANGE_REGEX = Regex("""^bytes\s+(\d+)-(\d+)/(\d+|\*)$""", RegexOption.IGNORE_CASE)

        fun parseContentRange(header: String?): ParsedContentRange? {
            val raw = header?.trim().orEmpty()
            val m = CONTENT_RANGE_REGEX.matchEntire(raw) ?: return null
            val start = m.groupValues[1].toLongOrNull() ?: return null
            val end = m.groupValues[2].toLongOrNull() ?: return null
            val total = if (m.groupValues[3] == "*") -1L else m.groupValues[3].toLongOrNull() ?: return null
            if (start > end) return null
            return ParsedContentRange(start, end, total)
        }
    }
}
