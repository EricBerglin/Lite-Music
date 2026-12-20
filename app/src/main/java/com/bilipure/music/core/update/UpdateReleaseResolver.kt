package com.bilipure.music.core.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Minimal transport abstraction so multi-route release resolution can be tested deterministically on JVM.
 */
interface UpdateHttpTransport {
    suspend fun getString(url: String, headers: Map<String, String> = emptyMap()): String
}

class UpdateHttpException(
    val httpCode: Int,
    override val message: String,
) : IOException(message)

/**
 * Multi-route official Release & `update.json` resolver:
 * - Route A: GitHub Official Releases API
 * - Route B: GitHub Official Static Latest Manifest (`/releases/latest/download/update.json`)
 * - Route C1: Verified Primary Mirror (`cdn.gh-proxy.org`) static manifest
 * - Route C2: Verified Backup Mirror (`hk.gh-proxy.org`) static manifest
 *
 * Features:
 * - Supports AUTO (fast failover + stale mirror detection), OFFICIAL-only, and MIRROR-only modes
 * - Remembers fastest successful route & latency via [UpdateSourceManager]
 * - When multiple routes return valid manifests, chooses the highest trusted `versionCode` (identifies stale mirror cache!)
 * - Strictly excludes drafts, prereleases, and test tags; compares strictly by numeric `versionCode`
 * - Validates HTTPS host allowlist, schema integrity, and optional ECDSA P-256 manifest signature
 * - Never misreports network failures as "already up to date".
 */
class UpdateReleaseResolver(
    private val transport: UpdateHttpTransport,
    private val sourceManager: UpdateSourceManager = UpdateSourceManager(),
    private val publicKeySpkiBase64: String = UpdateConstants.MANIFEST_PUBLIC_KEY_SPKI_BASE64,
    private val releasesPageUrl: String = UpdateConstants.RELEASES_PAGE_URL,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private sealed class RouteAttemptResult {
        data class Resolved(
            val manifest: UpdateManifest,
            val releaseUrl: String,
            val releaseBody: String,
            val route: UpdateRouteKind,
            val latencyMs: Long,
            val sigStatus: ManifestSignatureStatus,
        ) : RouteAttemptResult()

        data class MissingManifest(
            val releaseTag: String,
            val releaseUrl: String,
            val message: String,
            val route: UpdateRouteKind,
        ) : RouteAttemptResult()

        data class Failed(
            val error: Throwable,
            val route: UpdateRouteKind,
        ) : RouteAttemptResult()
    }

    suspend fun checkLatestRelease(
        currentVersionCode: Long,
        currentVersionName: String,
        sourcePreference: UpdateSourcePreference = UpdateSourcePreference.AUTO,
    ): UpdateCheckOutcome {
        val routes = sourceManager.planVersionCheckRoutes(sourcePreference)
        if (routes.isEmpty()) {
            return UpdateCheckOutcome.Failed(
                reason = "未配置可用的更新检查线路",
                isTimeout = false,
                releaseUrl = releasesPageUrl,
            )
        }

        val outcome = withTimeoutOrNull(UpdateConstants.OVERALL_CHECK_TIMEOUT_MS) {
            if (sourcePreference == UpdateSourcePreference.AUTO && routes.size > 1) {
                resolveAutoMultiRoute(routes, currentVersionCode, currentVersionName)
            } else {
                resolveSequentialRoutes(routes, currentVersionCode, currentVersionName)
            }
        }

        return outcome ?: UpdateCheckOutcome.Failed(
            reason = "检查更新整体超时，请检查网络环境或切换更新线路后重试",
            isTimeout = true,
            releaseUrl = releasesPageUrl,
        )
    }

    /**
     * AUTO mode:
     * Runs routes with hedged concurrency so a blocked GitHub API in Mainland China doesn't block
     * the mirror static manifest, while also cross-checking an official route when a mirror wins
     * first so stale mirror caches are detected and superseded by a newer official manifest!
     */
    private suspend fun resolveAutoMultiRoute(
        routes: List<VersionCheckRouteCandidate>,
        currentVersionCode: Long,
        currentVersionName: String,
    ): UpdateCheckOutcome = coroutineScope {
        val resolvedList = mutableListOf<RouteAttemptResult.Resolved>()
        var missingResult: RouteAttemptResult.MissingManifest? = null
        val failures = mutableListOf<RouteAttemptResult.Failed>()

        // Launch primary route immediately; hedge remaining routes after a short stagger (300ms)
        val jobs = routes.mapIndexed { idx, candidate ->
            async {
                if (idx > 0) delay((idx * 250L).coerceAtMost(750L))
                attemptRoute(candidate)
            }
        }

        // Collect all results bounded by per-route timeout (fast when healthy, resilient when blocked)
        for (job in jobs) {
            val res = try {
                withTimeoutOrNull(UpdateConstants.ROUTE_READ_TIMEOUT_MS + 1_500L) { job.await() }
                    ?: RouteAttemptResult.Failed(SocketTimeoutException("线路响应超时"), UpdateRouteKind.OFFICIAL_API)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                RouteAttemptResult.Failed(t, UpdateRouteKind.OFFICIAL_API)
            }

            when (res) {
                is RouteAttemptResult.Resolved -> {
                    resolvedList += res
                    // If an official route already returned a newer version, no need to wait for slower backup mirrors!
                    if (!res.route.isMirror && res.manifest.versionCode > currentVersionCode) {
                        jobs.forEach { if (it.isActive) it.cancel() }
                        break
                    }
                    // If we already have BOTH an official and a mirror response, we have full freshness certainty
                    if (resolvedList.any { !it.route.isMirror } && resolvedList.any { it.route.isMirror }) {
                        jobs.forEach { if (it.isActive) it.cancel() }
                        break
                    }
                }
                is RouteAttemptResult.MissingManifest -> {
                    if (missingResult == null) missingResult = res
                }
                is RouteAttemptResult.Failed -> {
                    failures += res
                }
            }
        }
        jobs.forEach { if (it.isActive) it.cancel() }

        finalizeOutcome(resolvedList, missingResult, failures, currentVersionCode, currentVersionName)
    }

    private suspend fun resolveSequentialRoutes(
        routes: List<VersionCheckRouteCandidate>,
        currentVersionCode: Long,
        currentVersionName: String,
    ): UpdateCheckOutcome {
        val resolvedList = mutableListOf<RouteAttemptResult.Resolved>()
        var missingResult: RouteAttemptResult.MissingManifest? = null
        val failures = mutableListOf<RouteAttemptResult.Failed>()

        for (candidate in routes) {
            val res = withTimeoutOrNull(UpdateConstants.ROUTE_READ_TIMEOUT_MS + 1_500L) {
                attemptRoute(candidate)
            } ?: RouteAttemptResult.Failed(SocketTimeoutException("线路响应超时"), candidate.route)

            when (res) {
                is RouteAttemptResult.Resolved -> {
                    resolvedList += res
                    break
                }
                is RouteAttemptResult.MissingManifest -> {
                    if (missingResult == null) missingResult = res
                }
                is RouteAttemptResult.Failed -> {
                    failures += res
                }
            }
        }
        return finalizeOutcome(resolvedList, missingResult, failures, currentVersionCode, currentVersionName)
    }

    private fun finalizeOutcome(
        resolvedList: List<RouteAttemptResult.Resolved>,
        missingResult: RouteAttemptResult.MissingManifest?,
        failures: List<RouteAttemptResult.Failed>,
        currentVersionCode: Long,
        currentVersionName: String,
    ): UpdateCheckOutcome {
        if (resolvedList.isNotEmpty()) {
            // Detect mirror staleness when multiple routes returned different versionCodes
            val maxVersionCode = resolvedList.maxOf { it.manifest.versionCode }
            val mirrorReturnedOlder = resolvedList.any { it.route.isMirror && it.manifest.versionCode < maxVersionCode }

            // Prefer the highest trusted versionCode; break ties by official source first, then lowest latency
            val winner = resolvedList
                .filter { it.manifest.versionCode == maxVersionCode }
                .sortedWith(
                    compareBy<RouteAttemptResult.Resolved> { it.route.isMirror }
                        .thenBy { it.latencyMs }
                )
                .first()

            sourceManager.recordRouteSuccess(winner.route, winner.latencyMs)

            if (winner.manifest.versionCode > currentVersionCode) {
                val notes = winner.manifest.releaseNotes.trim()
                    .ifBlank { winner.releaseBody }
                    .ifBlank { "包含最新功能优化与问题修复，建议更新至 v${winner.manifest.versionName}。" }
                return UpdateCheckOutcome.UpdateAvailable(
                    AvailableUpdateInfo(
                        manifest = winner.manifest,
                        releasePageUrl = winner.releaseUrl,
                        displayNotes = notes,
                        resolvedViaRoute = winner.route,
                        checkLatencyMs = winner.latencyMs,
                        signatureStatus = winner.sigStatus,
                        staleMirrorDetected = mirrorReturnedOlder,
                    )
                )
            }

            return UpdateCheckOutcome.UpToDate(
                currentVersionName = currentVersionName,
                currentVersionCode = currentVersionCode,
                latestVersionName = winner.manifest.versionName,
                latestVersionCode = winner.manifest.versionCode,
                resolvedViaRoute = winner.route,
            )
        }

        if (missingResult != null) {
            return UpdateCheckOutcome.ManifestMissing(
                releaseTag = missingResult.releaseTag,
                releaseUrl = missingResult.releaseUrl,
                message = missingResult.message,
            )
        }

        return classifyAggregatedFailures(failures)
    }

    private suspend fun attemptRoute(candidate: VersionCheckRouteCandidate): RouteAttemptResult {
        val startMs = clockMs()
        return try {
            if (candidate.isGitHubApi) {
                attemptGitHubReleasesApi(candidate, startMs)
            } else {
                attemptStaticManifestUrl(candidate, startMs)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            RouteAttemptResult.Failed(t, candidate.route)
        }
    }

    private suspend fun attemptGitHubReleasesApi(
        candidate: VersionCheckRouteCandidate,
        startMs: Long,
    ): RouteAttemptResult {
        val apiHeaders = mapOf(
            "Accept" to "application/vnd.github+json",
            "User-Agent" to UpdateConstants.USER_AGENT,
        )
        val releasesRaw = transport.getString(candidate.url, apiHeaders)
        if (releasesRaw.length > UpdateConstants.MAX_MANIFEST_BYTES * 2) {
            return RouteAttemptResult.Failed(IOException("GitHub 接口响应过大"), candidate.route)
        }
        val releaseElements = try {
            json.parseToJsonElement(releasesRaw) as? JsonArray
                ?: return RouteAttemptResult.Failed(IOException("GitHub 发布接口返回格式异常"), candidate.route)
        } catch (t: Throwable) {
            return RouteAttemptResult.Failed(IOException("无法解析 GitHub 发布信息", t), candidate.route)
        }

        // Ignore all drafts and prereleases; take the newest official Release
        val latestOfficial = releaseElements
            .mapNotNull { it as? JsonObject }
            .firstOrNull { rel ->
                !rel.boolField("draft") && !rel.boolField("prerelease")
            }
            ?: return RouteAttemptResult.Failed(IOException("仓库暂未找到正式发布的版本"), candidate.route)

        val tagName = latestOfficial.strField("tag_name").ifBlank { "最新版本" }
        val htmlUrl = latestOfficial.strField("html_url").ifBlank { releasesPageUrl }
        val releaseBody = latestOfficial.strField("body").trim()
        val publishedAt = latestOfficial.strField("published_at")

        val assets = (latestOfficial["assets"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val manifestAsset = assets.firstOrNull { asset ->
            asset.strField("name").equals(UpdateConstants.UPDATE_MANIFEST_ASSET_NAME, ignoreCase = true)
        }
        if (manifestAsset == null) {
            return RouteAttemptResult.MissingManifest(
                releaseTag = tagName,
                releaseUrl = htmlUrl,
                message = "最新正式版（$tagName）未附带应用内更新清单（update.json），请前往 GitHub 发布页查看并手动下载。",
                route = candidate.route,
            )
        }

        val manifestUrl = manifestAsset.strField("browser_download_url")
        if (!UpdateManifestVerifier.isAllowedUrl(manifestUrl, allowMirrors = false)) {
            return RouteAttemptResult.MissingManifest(
                releaseTag = tagName,
                releaseUrl = htmlUrl,
                message = "最新正式版（$tagName）的更新清单地址异常，请前往 GitHub 发布页查看。",
                route = candidate.route,
            )
        }

        val manifestRaw = transport.getString(
            url = manifestUrl,
            headers = mapOf(
                "Accept" to "application/json, text/plain, */*",
                "User-Agent" to UpdateConstants.USER_AGENT,
            ),
        )
        return parseAndValidateManifest(
            raw = manifestRaw,
            route = candidate.route,
            startMs = startMs,
            fallbackTag = tagName,
            fallbackReleaseUrl = htmlUrl,
            fallbackBody = releaseBody,
            fallbackPublishedAt = publishedAt,
        )
    }

    private suspend fun attemptStaticManifestUrl(
        candidate: VersionCheckRouteCandidate,
        startMs: Long,
    ): RouteAttemptResult {
        if (!UpdateManifestVerifier.isAllowedUrl(candidate.url, allowMirrors = true)) {
            return RouteAttemptResult.Failed(IOException("线路地址未通过白名单校验"), candidate.route)
        }
        val manifestRaw = transport.getString(
            url = candidate.url,
            headers = mapOf(
                "Accept" to "application/json, text/plain, */*",
                "User-Agent" to UpdateConstants.USER_AGENT,
            ),
        )
        return parseAndValidateManifest(
            raw = manifestRaw,
            route = candidate.route,
            startMs = startMs,
            fallbackTag = "",
            fallbackReleaseUrl = releasesPageUrl,
            fallbackBody = "",
            fallbackPublishedAt = "",
        )
    }

    private fun parseAndValidateManifest(
        raw: String,
        route: UpdateRouteKind,
        startMs: Long,
        fallbackTag: String,
        fallbackReleaseUrl: String,
        fallbackBody: String,
        fallbackPublishedAt: String,
    ): RouteAttemptResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > UpdateConstants.MAX_MANIFEST_BYTES) {
            return RouteAttemptResult.Failed(IOException("更新清单大小异常"), route)
        }
        if (trimmed.startsWith("<", ignoreCase = true) || trimmed.contains("<html", ignoreCase = true)) {
            return RouteAttemptResult.Failed(IOException("线路返回了 HTML 网页而非 update.json"), route)
        }
        val manifest = try {
            json.decodeFromString(UpdateManifest.serializer(), trimmed)
        } catch (t: Throwable) {
            return RouteAttemptResult.Failed(IOException("更新清单（update.json）格式损坏", t), route)
        }

        val (validationErr, sigStatus) = UpdateManifestVerifier.validateManifest(manifest, publicKeySpkiBase64)
        if (validationErr != null) {
            return RouteAttemptResult.Failed(IOException(validationErr), route)
        }

        val effectiveReleaseUrl = manifest.releaseUrl.takeIf {
            UpdateManifestVerifier.isAllowedUrl(it, allowMirrors = false)
        } ?: fallbackReleaseUrl
        val merged = manifest.copy(
            tagName = manifest.tagName.ifBlank { fallbackTag },
            releaseUrl = effectiveReleaseUrl,
            publishedAt = manifest.publishedAt.ifBlank { fallbackPublishedAt },
        )
        val latency = (clockMs() - startMs).coerceAtLeast(1L)
        return RouteAttemptResult.Resolved(
            manifest = merged,
            releaseUrl = effectiveReleaseUrl,
            releaseBody = fallbackBody,
            route = route,
            latencyMs = latency,
            sigStatus = sigStatus,
        )
    }

    private fun classifyAggregatedFailures(failures: List<RouteAttemptResult.Failed>): UpdateCheckOutcome.Failed {
        if (failures.isEmpty()) {
            return UpdateCheckOutcome.Failed(
                reason = "检查更新失败，请稍后重试或打开发布页查看",
                isTimeout = false,
                releaseUrl = releasesPageUrl,
            )
        }
        val allTimeouts = failures.all { it.error is SocketTimeoutException || it.error is InterruptedIOException }
        val anyTimeout = failures.any { it.error is SocketTimeoutException || it.error is InterruptedIOException }
        val firstErr = failures.first().error

        val msg = when {
            allTimeouts -> "连接更新服务器与加速镜像均超时，请检查网络环境后重试或打开发布页"
            failures.all { it.error is UnknownHostException } -> "无法解析更新服务器域名，请检查网络连接后重试"
            failures.any { it.error.message?.contains("数字签名") == true } ->
                "更新清单数字签名校验未通过，已拒绝安装来源"
            failures.all { (it.error as? UpdateHttpException)?.httpCode == 404 } ->
                "当前最新正式版尚未附带 update.json 清单，请打开发布页手动查看"
            firstErr is UpdateHttpException -> {
                when (firstErr.httpCode) {
                    403 -> "GitHub API 访问受限（403）且备用线路不可用，请稍后重试或打开发布页"
                    404 -> "未找到可用更新清单（404），请前往发布页确认"
                    in 500..599 -> "更新服务暂时不可用（HTTP ${firstErr.httpCode}），请稍后重试"
                    else -> "检查更新失败（HTTP ${firstErr.httpCode}），请切换线路重试或打开发布页"
                }
            }
            else -> "检查更新失败：${firstErr.message?.take(80) ?: "网络连接异常"}"
        }
        return UpdateCheckOutcome.Failed(
            reason = msg,
            isTimeout = anyTimeout,
            releaseUrl = releasesPageUrl,
        )
    }

    private fun JsonObject.strField(key: String): String =
        this[key]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

    private fun JsonObject.boolField(key: String): Boolean =
        this[key]?.jsonPrimitive?.booleanOrNull == true
}
