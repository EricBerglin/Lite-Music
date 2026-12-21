package com.bilipure.music.core.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.bilipure.music.BuildConfig
import com.bilipure.music.core.storage.AppPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException

/**
 * Centralized official-release-only in-app updater for MikuMiku:
 * - Strictly disabled in `debug` and `optimized` test builds (official `com.bilipure.music` isolated from `.debug`)
 * - Strictly isolated OkHttpClients (zero Bilibili cookies, zero AI API keys, HTTPS + host allowlist enforced)
 * - Multi-route version check (GitHub API + Official Static Manifest + Verified Mirrors) with stale-mirror detection
 * - Multi-route resumable APK download (HTTP Range 206 + Content-Range check + automatic failover + HTML rejection)
 * - Dual-edition support (Lite default for lean traffic, Full optional with bundled Kazumi asset)
 * - Mandatory pre-install security checks: SHA-256, exact size, packageName, versionCode, pinned cert, live installed cert.
 */
class AppUpdateManager(
    private val context: Context,
    private val prefs: AppPreferences,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Strictly isolated network clients — no CookieJar, no Bilibili headers, no AI keys, strict host allowlist.
    private val apiClient = UpdateSourceManager.createIsolatedUpdateOkHttpClient(
        connectTimeoutMs = UpdateConstants.ROUTE_CONNECT_TIMEOUT_MS,
        readTimeoutMs = UpdateConstants.ROUTE_READ_TIMEOUT_MS,
        callTimeoutMs = UpdateConstants.ROUTE_READ_TIMEOUT_MS + 2_500L,
    )

    private val downloadClient = UpdateSourceManager.createIsolatedUpdateOkHttpClient(
        connectTimeoutMs = UpdateConstants.DOWNLOAD_CONNECT_TIMEOUT_MS,
        readTimeoutMs = UpdateConstants.DOWNLOAD_READ_TIMEOUT_MS,
        callTimeoutMs = 0L,
    )

    val sourceManager = UpdateSourceManager(
        initialLastFastestRoute = prefs.getLastFastestUpdateRoute(),
        initialLastLatencyMs = prefs.getLastUpdateRouteLatencyMs(),
        onPersistRouteMetric = { route, latencyMs ->
            prefs.saveLastFastestUpdateRoute(route, latencyMs)
        },
    )

    private val resolver = UpdateReleaseResolver(
        transport = object : UpdateHttpTransport {
            override suspend fun getString(url: String, headers: Map<String, String>): String =
                withContext(Dispatchers.IO) {
                    if (!UpdateManifestVerifier.isAllowedUrl(url, allowMirrors = true)) {
                        throw IOException("地址不在更新白名单内")
                    }
                    val reqBuilder = Request.Builder().url(url).get()
                    headers.forEach { (k, v) -> reqBuilder.header(k, v) }
                    apiClient.newCall(reqBuilder.build()).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            throw UpdateHttpException(resp.code, "HTTP ${resp.code}")
                        }
                        body
                    }
                }
        },
        sourceManager = sourceManager,
    )

    private val downloader = UpdateApkDownloader(
        transport = OkHttpUpdateDownloadTransport(downloadClient),
        sourceManager = sourceManager,
    )

    private val updatesDir: File = File(context.cacheDir, "app_updates").apply { mkdirs() }

    private val _uiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private val _latestDiscoveredUpdate = MutableStateFlow<AvailableUpdateInfo?>(null)
    val latestDiscoveredUpdate: StateFlow<AvailableUpdateInfo?> = _latestDiscoveredUpdate.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    @Volatile
    private var pendingPermissionUpdate: AvailableUpdateInfo? = null

    @Volatile
    private var pendingPermissionVariant: UpdatePackageVariant = UpdatePackageVariant.LITE

    @Volatile
    private var pendingPermissionApkFile: File? = null

    /**
     * Strictly true ONLY for the official release variant (`com.bilipure.music` with `IN_APP_UPDATE_ENABLED = true`).
     */
    val isInAppUpdateEnabled: Boolean
        get() = shouldEnableInAppUpdate(
            buildConfigEnabled = BuildConfig.IN_APP_UPDATE_ENABLED,
            packageName = context.packageName,
        )

    val currentVersionName: String by lazy { loadCurrentVersionInfo().first }
    val currentVersionCode: Long by lazy { loadCurrentVersionInfo().second }
    private val installedAppCerts: List<String> by lazy { ApkIntegrityVerifier.inspectInstalledAppCerts(context) }

    private fun loadCurrentVersionInfo(): Pair<String, Long> {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            val name = info.versionName.orEmpty().ifBlank { "1.1.0" }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            name to code
        }.getOrDefault("1.1.0" to 2L)
    }

    /**
     * Background check after app startup:
     * - Runs whenever `autoUpdateCheckEnabled == true` (controlled by Settings -> 自动检查更新)
     * - Throttled to at most once every 24 hours
     * - Respects ignored versionCode (automatically resumes notifying when a newer versionCode arrives!)
     * - Silent on failure / missing update.json / up-to-date.
     */
    fun checkForUpdateOnLaunch() {
        val now = System.currentTimeMillis()
        if (!shouldRunAutoCheckOnLaunch(prefs.autoUpdateCheckEnabled.value, prefs.getLastAutoUpdateCheckMs(), now)) {
            return
        }
        if (checkJob?.isActive == true || downloadJob?.isActive == true) return

        prefs.setLastAutoUpdateCheckMs(now)
        val sourcePref = prefs.updateSourcePreference.value
        checkJob = scope.launch {
            val outcome = resolver.checkLatestRelease(
                currentVersionCode = currentVersionCode,
                currentVersionName = currentVersionName,
                sourcePreference = sourcePref,
            )
            if (outcome is UpdateCheckOutcome.UpdateAvailable) {
                _latestDiscoveredUpdate.value = outcome.update
                if (shouldSuppressAutoPrompt(outcome.update.versionCode, prefs.ignoredUpdateVersionCode.value)) {
                    return@launch
                }
                if (_uiState.value is UpdateUiState.Idle) {
                    val preferredVariant = resolveDefaultVariant(outcome.update)
                    _uiState.value = UpdateUiState.Available(
                        update = outcome.update,
                        currentVersionName = currentVersionName,
                        currentVersionCode = currentVersionCode,
                        selectedVariant = preferredVariant,
                        selectedSource = sourcePref,
                        isAutoCheck = true,
                        isOfficialReleaseBuild = isInAppUpdateEnabled,
                    )
                }
            }
        }
    }

    /**
     * User-initiated manual check from Settings -> About -> Check for Updates.
     * Works on all builds (both official release and local optimized/test builds),
     * bypassing the 24h auto-check throttle and ignored-version suppression.
     */
    fun checkForUpdateManually() {
        if (downloadJob?.isActive == true) return

        checkJob?.cancel()
        _uiState.value = UpdateUiState.Checking(isManual = true)
        val sourcePref = prefs.updateSourcePreference.value
        checkJob = scope.launch {
            val outcome = resolver.checkLatestRelease(
                currentVersionCode = currentVersionCode,
                currentVersionName = currentVersionName,
                sourcePreference = sourcePref,
            )
            when (outcome) {
                is UpdateCheckOutcome.UpdateAvailable -> {
                    _latestDiscoveredUpdate.value = outcome.update
                    val preferredVariant = resolveDefaultVariant(outcome.update)
                    _uiState.value = UpdateUiState.Available(
                        update = outcome.update,
                        currentVersionName = currentVersionName,
                        currentVersionCode = currentVersionCode,
                        selectedVariant = preferredVariant,
                        selectedSource = sourcePref,
                        isAutoCheck = false,
                        isOfficialReleaseBuild = isInAppUpdateEnabled,
                    )
                }
                is UpdateCheckOutcome.UpToDate -> {
                    _latestDiscoveredUpdate.value = null
                    _uiState.value = UpdateUiState.UpToDate(
                        currentVersionName = outcome.currentVersionName,
                        currentVersionCode = outcome.currentVersionCode,
                        latestVersionName = outcome.latestVersionName,
                        resolvedViaRoute = outcome.resolvedViaRoute,
                        isOfficialReleaseBuild = isInAppUpdateEnabled,
                    )
                }
                is UpdateCheckOutcome.ManifestMissing -> {
                    _uiState.value = UpdateUiState.ManifestMissing(
                        releaseTag = outcome.releaseTag,
                        releaseUrl = outcome.releaseUrl,
                        message = outcome.message,
                    )
                }
                is UpdateCheckOutcome.Failed -> {
                    _uiState.value = UpdateUiState.Error(
                        reason = outcome.reason,
                        updateForRetry = null,
                        releaseUrl = outcome.releaseUrl,
                    )
                }
                is UpdateCheckOutcome.DisabledInTestBuild -> {
                    _uiState.value = UpdateUiState.DisabledInTestBuild(
                        currentVersionName = outcome.currentVersionName,
                        currentVersionCode = outcome.currentVersionCode,
                        packageName = outcome.packageName,
                    )
                }
            }
        }
    }

    fun selectDialogVariant(variant: UpdatePackageVariant) {
        prefs.setUpdatePackageVariant(variant)
        val cur = _uiState.value
        if (cur is UpdateUiState.Available) {
            _uiState.value = cur.copy(selectedVariant = variant)
        }
    }

    fun selectDialogSource(source: UpdateSourcePreference) {
        prefs.setUpdateSourcePreference(source)
        val cur = _uiState.value
        if (cur is UpdateUiState.Available) {
            _uiState.value = cur.copy(selectedSource = source)
        }
    }

    fun ignoreVersion(versionCode: Long) {
        prefs.setIgnoredUpdateVersionCode(versionCode)
        dismissDialog()
    }

    fun clearIgnoredVersion() {
        prefs.setIgnoredUpdateVersionCode(0L)
    }

    /**
     * Downloads the chosen variant (Lite or Full) using multi-route failover & HTTP Range resume,
     * runs full integrity + official signing verification, and invokes Android's system installer.
     */
    fun startDownloadAndInstall(
        update: AvailableUpdateInfo,
        variant: UpdatePackageVariant = prefs.updatePackageVariant.value,
        sourcePreference: UpdateSourcePreference = prefs.updateSourcePreference.value,
    ) {
        downloadJob?.cancel()

        val asset = update.assetFor(variant)
        val effectiveVariant = asset.normalizedVariant
        val targetFile = targetApkFileFor(asset, update.versionName)

        downloadJob = scope.launch {
            // 1. Fast path: if exact verified APK is already cached locally, skip re-downloading
            if (targetFile.exists() && targetFile.length() == asset.sizeBytes) {
                _uiState.value = UpdateUiState.Verifying(update, effectiveVariant)
                val cachedCheck = verifyDownloadedApk(targetFile, update, asset)
                if (cachedCheck is ApkVerificationResult.Valid) {
                    proceedToInstallOrRequestPermission(update, effectiveVariant, targetFile)
                    return@launch
                } else {
                    runCatching { targetFile.delete() }
                }
            }

            // Clean stale APKs from older versions (keep active .part/.meta for Range resume!)
            cleanupOldUpdateFiles(
                keepNames = setOf(targetFile.name, "${targetFile.name}.part", "${targetFile.name}.part.meta")
            )

            val initialRoute = sourceManager.planApkDownloadRoutes(asset.downloadUrl, sourcePreference).first().route
            _uiState.value = UpdateUiState.Downloading(
                update = update,
                activeVariant = effectiveVariant,
                downloadedBytes = 0L,
                totalBytes = asset.sizeBytes,
                progress = 0f,
                speedBytesPerSec = 0L,
                activeRouteLabel = initialRoute.displayLabel,
            )

            try {
                downloader.downloadApk(
                    update = update,
                    asset = asset,
                    preference = sourcePreference,
                    targetFile = targetFile,
                    onProgress = { ev ->
                        val frac = if (ev.totalBytes > 0L) {
                            (ev.downloadedBytes.toFloat() / ev.totalBytes.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        _uiState.value = UpdateUiState.Downloading(
                            update = update,
                            activeVariant = effectiveVariant,
                            downloadedBytes = ev.downloadedBytes,
                            totalBytes = ev.totalBytes,
                            progress = frac,
                            speedBytesPerSec = ev.speedBytesPerSec,
                            activeRouteLabel = ev.route.displayLabel,
                            isSwitchingRoute = ev.isSwitchingRoute,
                        )
                    },
                )

                // 2. Mandatory pre-install integrity & signing verification
                _uiState.value = UpdateUiState.Verifying(update, effectiveVariant)
                when (val verify = verifyDownloadedApk(targetFile, update, asset)) {
                    ApkVerificationResult.Valid -> {
                        proceedToInstallOrRequestPermission(update, effectiveVariant, targetFile)
                    }
                    is ApkVerificationResult.Invalid -> {
                        // Delete untrusted APK immediately!
                        runCatching { targetFile.delete() }
                        _uiState.value = UpdateUiState.Error(
                            reason = verify.reason,
                            updateForRetry = update,
                            retryVariant = effectiveVariant,
                            retrySource = sourcePreference,
                            releaseUrl = update.releasePageUrl,
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _uiState.value = UpdateUiState.Error(
                    reason = t.message?.take(120) ?: "安装包下载失败，请切换线路重试或前往发布页下载",
                    updateForRetry = update,
                    retryVariant = effectiveVariant,
                    retrySource = sourcePreference,
                    releaseUrl = update.releasePageUrl,
                )
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        val cur = _uiState.value
        if (cur is UpdateUiState.Downloading) {
            _uiState.value = UpdateUiState.Available(
                update = cur.update,
                currentVersionName = currentVersionName,
                currentVersionCode = currentVersionCode,
                selectedVariant = cur.activeVariant,
                selectedSource = prefs.updateSourcePreference.value,
                isAutoCheck = false,
                isOfficialReleaseBuild = isInAppUpdateEnabled,
            )
        } else {
            _uiState.value = UpdateUiState.Idle
        }
    }

    fun dismissDialog() {
        val cur = _uiState.value
        if (cur is UpdateUiState.Downloading || cur is UpdateUiState.Verifying) return
        checkJob?.cancel()
        pendingPermissionUpdate = null
        pendingPermissionApkFile = null
        _uiState.value = UpdateUiState.Idle
    }

    fun openInstallPermissionSettings(hostContext: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            hostContext.startActivity(intent)
        }.onFailure {
            val fallback = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { hostContext.startActivity(fallback) }
        }
    }

    /**
     * Called from MainActivity.onResume(): seamlessly continues installing the verified APK after
     * user grants "Allow from this source" without re-downloading!
     */
    fun onHostActivityResumed(hostContext: Context) {
        val pendingUpdate = pendingPermissionUpdate ?: return
        val pendingVariant = pendingPermissionVariant
        val pendingApk = pendingPermissionApkFile ?: return
        if (!context.packageManager.canRequestPackageInstalls()) return

        pendingPermissionUpdate = null
        pendingPermissionApkFile = null

        scope.launch {
            _uiState.value = UpdateUiState.Verifying(pendingUpdate, pendingVariant)
            if (!pendingApk.exists()) {
                _uiState.value = UpdateUiState.Available(
                    update = pendingUpdate,
                    currentVersionName = currentVersionName,
                    currentVersionCode = currentVersionCode,
                    selectedVariant = pendingVariant,
                    selectedSource = prefs.updateSourcePreference.value,
                    isOfficialReleaseBuild = isInAppUpdateEnabled,
                )
                return@launch
            }
            val asset = pendingUpdate.assetFor(pendingVariant)
            when (val verify = verifyDownloadedApk(pendingApk, pendingUpdate, asset)) {
                ApkVerificationResult.Valid -> {
                    _uiState.value = UpdateUiState.ReadyToInstall(
                        update = pendingUpdate,
                        activeVariant = pendingVariant,
                        apkFile = pendingApk,
                        isOfficialReleaseBuild = isInAppUpdateEnabled,
                    )
                    withContext(Dispatchers.Main) {
                        launchSystemInstaller(hostContext, pendingApk, pendingUpdate, pendingVariant)
                    }
                }
                is ApkVerificationResult.Invalid -> {
                    runCatching { pendingApk.delete() }
                    _uiState.value = UpdateUiState.Error(
                        reason = verify.reason,
                        updateForRetry = pendingUpdate,
                        retryVariant = pendingVariant,
                        retrySource = prefs.updateSourcePreference.value,
                        releaseUrl = pendingUpdate.releasePageUrl,
                    )
                }
            }
        }
    }

    fun launchSystemInstaller(
        hostContext: Context,
        apkFile: File,
        update: AvailableUpdateInfo,
        variant: UpdatePackageVariant = prefs.updatePackageVariant.value,
    ) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            pendingPermissionUpdate = update
            pendingPermissionVariant = variant
            pendingPermissionApkFile = apkFile
            _uiState.value = UpdateUiState.NeedInstallPermission(update, variant, apkFile)
            return
        }
        runCatching {
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            hostContext.startActivity(intent)
        }.onFailure { err ->
            _uiState.value = UpdateUiState.Error(
                reason = "无法调起系统安装界面：${err.message?.take(60) ?: "请手动前往发布页下载安装"}",
                updateForRetry = update,
                retryVariant = variant,
                retrySource = prefs.updateSourcePreference.value,
                releaseUrl = update.releasePageUrl,
            )
        }
    }

    fun openReleasesPage(hostContext: Context, url: String = UpdateConstants.RELEASES_PAGE_URL) {
        val safeUrl = url.takeIf { UpdateManifestVerifier.isAllowedUrl(it, allowMirrors = false) }
            ?: UpdateConstants.RELEASES_PAGE_URL
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { hostContext.startActivity(intent) }
    }

    private fun resolveDefaultVariant(update: AvailableUpdateInfo): UpdatePackageVariant {
        val preferred = prefs.updatePackageVariant.value
        return if (update.manifest.hasVariant(preferred)) preferred else update.assetFor(preferred).normalizedVariant
    }

    private suspend fun proceedToInstallOrRequestPermission(
        update: AvailableUpdateInfo,
        variant: UpdatePackageVariant,
        apkFile: File,
    ) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            pendingPermissionUpdate = update
            pendingPermissionVariant = variant
            pendingPermissionApkFile = apkFile
            _uiState.value = UpdateUiState.NeedInstallPermission(update, variant, apkFile)
        } else {
            pendingPermissionUpdate = null
            pendingPermissionApkFile = null
            _uiState.value = UpdateUiState.ReadyToInstall(
                update = update,
                activeVariant = variant,
                apkFile = apkFile,
                isOfficialReleaseBuild = isInAppUpdateEnabled,
            )
            withContext(Dispatchers.Main) {
                launchSystemInstaller(context, apkFile, update, variant)
            }
        }
    }

    private fun verifyDownloadedApk(
        apkFile: File,
        update: AvailableUpdateInfo,
        asset: UpdateAssetItem,
    ): ApkVerificationResult {
        return ApkIntegrityVerifier.verifyApkFileAndMetadata(
            apkFile = apkFile,
            expectedManifest = update.manifest,
            currentInstalledVersionCode = currentVersionCode,
            expectedAsset = asset,
            expectedPackageName = UpdateConstants.OFFICIAL_PACKAGE_NAME,
            expectedCertSha256 = UpdateConstants.OFFICIAL_CERT_SHA256,
            // Official release builds additionally enforce cert consistency with the installed package;
            // local debug/optimized builds still verify the pinned OFFICIAL_CERT_SHA256 & OFFICIAL_PACKAGE_NAME.
            installedAppCertSha256List = if (isInAppUpdateEnabled) installedAppCerts else emptyList(),
            inspector = { file -> ApkIntegrityVerifier.inspectApkArchive(context, file) },
        )
    }

    private fun targetApkFileFor(asset: UpdateAssetItem, versionName: String): File {
        val safeName = asset.apkFileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "MikuMiku-v$versionName-${asset.variant}.apk" }
        return File(updatesDir, safeName)
    }

    private fun cleanupOldUpdateFiles(keepNames: Set<String>) {
        updatesDir.listFiles()?.forEach { file ->
            if (file.name !in keepNames) {
                runCatching { file.delete() }
            }
        }
    }

    companion object {
        fun shouldEnableInAppUpdate(buildConfigEnabled: Boolean, packageName: String): Boolean =
            buildConfigEnabled && packageName == UpdateConstants.OFFICIAL_PACKAGE_NAME

        fun shouldRunAutoCheck(lastCheckMs: Long, nowMs: Long): Boolean =
            lastCheckMs <= 0L || (nowMs - lastCheckMs) >= UpdateConstants.AUTO_CHECK_INTERVAL_MS

        fun shouldRunAutoCheckOnLaunch(
            autoCheckEnabled: Boolean,
            lastCheckMs: Long,
            nowMs: Long,
        ): Boolean = autoCheckEnabled && shouldRunAutoCheck(lastCheckMs, nowMs)

        fun shouldSuppressAutoPrompt(remoteVersionCode: Long, ignoredVersionCode: Long): Boolean =
            ignoredVersionCode > 0L && remoteVersionCode == ignoredVersionCode
    }
}
