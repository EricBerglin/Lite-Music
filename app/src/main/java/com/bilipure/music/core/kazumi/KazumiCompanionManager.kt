package com.bilipure.music.core.kazumi

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.bilipure.music.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

object KazumiCompanionConstants {
    const val PACKAGE_NAME: String = BuildConfig.KAZUMI_PACKAGE_NAME
    const val BUNDLED_VERSION_NAME: String = BuildConfig.KAZUMI_BUNDLED_VERSION
    const val BUNDLED_VERSION_CODE: Long = BuildConfig.KAZUMI_BUNDLED_VERSION_CODE
    const val ASSET_PATH: String = BuildConfig.KAZUMI_ASSET_PATH
    const val BUNDLED_APK_SHA256: String = BuildConfig.KAZUMI_BUNDLED_SHA256
    const val OFFICIAL_CERT_SHA256: String = BuildConfig.KAZUMI_OFFICIAL_CERT_SHA256
    const val IS_BUNDLED_EDITION: Boolean = BuildConfig.KAZUMI_BUNDLED

    const val OFFICIAL_REPO_URL = "https://github.com/Predidit/Kazumi"
    const val KAZUMI_MAIN_ACTIVITY = "com.example.kazumi.MainActivity"
    const val OFFICIAL_RELEASES_URL = "https://github.com/Predidit/Kazumi/releases/latest"
    const val OFFICIAL_SOURCE_ARCHIVE_URL =
        "https://github.com/Predidit/Kazumi/archive/refs/tags/${BuildConfig.KAZUMI_BUNDLED_VERSION}.tar.gz"
    const val GPL3_LICENSE_URL = "https://www.gnu.org/licenses/gpl-3.0.html"

    internal const val TEMP_CACHE_SUBDIR = "kazumi_installer"
    internal const val LEGACY_ANIME_PREFS_NAME = "lite_music_anime_hub_v1"
}

data class KazumiInstallStatus(
    val installed: Boolean,
    val versionName: String = "",
    val versionCode: Long = 0L,
    val matchesOfficialCert: Boolean = false,
)

data class LegacyAnimeRecord(
    val title: String,
    val detail: String = "",
    val isFavorite: Boolean = false,
)

sealed interface KazumiCompanionUiState {
    data object Idle : KazumiCompanionUiState
    data class NotInstalled(
        val isBundled: Boolean = KazumiCompanionConstants.IS_BUNDLED_EDITION,
        val bundledVersion: String = KazumiCompanionConstants.BUNDLED_VERSION_NAME,
    ) : KazumiCompanionUiState
    data object NeedInstallPermission : KazumiCompanionUiState
    data class Extracting(val progressPercent: Int) : KazumiCompanionUiState
    data object Verifying : KazumiCompanionUiState
    data object WaitingInstaller : KazumiCompanionUiState
    data class InstalledReady(
        val versionName: String,
        val autoLaunched: Boolean = false,
    ) : KazumiCompanionUiState
    data class Error(
        val reason: String,
        val canRetry: Boolean = true,
    ) : KazumiCompanionUiState
}

internal sealed interface KazumiApkVerifyResult {
    data object Valid : KazumiApkVerifyResult
    data class Invalid(val reason: String) : KazumiApkVerifyResult
}

/**
 * Manages the independent official Kazumi companion app lifecycle:
 * - Detects if official Kazumi (`com.predidit.kazumi`) is already installed (never downgrades/overwrites)
 * - Launches Kazumi directly with smooth Activity transition while preserving Lite Music state
 * - For first-time setup on Full edition: extracts unmodified official Kazumi APK from assets,
 *   verifies pinned SHA-256 + package name + official signing cert, invokes Android's system installer,
 *   auto-cleans temporary extracted APK, and opens Kazumi when installation completes.
 * - For Lite edition: directs user cleanly to official Kazumi GitHub Releases.
 * - Preserves legacy `lite_music_anime_hub_v1` favorites/history read-only so user data is never lost.
 */
class KazumiCompanionManager(
    private val appContext: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _uiState = MutableStateFlow<KazumiCompanionUiState>(KazumiCompanionUiState.Idle)
    val uiState: StateFlow<KazumiCompanionUiState> = _uiState.asStateFlow()

    private val _legacyRecords = MutableStateFlow<List<LegacyAnimeRecord>>(emptyList())
    val legacyRecords: StateFlow<List<LegacyAnimeRecord>> = _legacyRecords.asStateFlow()

    private var activeInstallJob: Job? = null
    private var pendingInstallAfterPermission = false
    private var waitingForSystemInstaller = false
    private var lastExtractedApkFile: File? = null

    init {
        _legacyRecords.value = readLegacyAnimeRecords()
        // If Kazumi is already installed from an earlier run, ensure no leftover temp APK remains
        if (isKazumiInstalled()) {
            cleanupTempInstallerCache()
        }
    }

    fun inspectInstalledKazumi(): KazumiInstallStatus {
        return inspectInstalledPackage(appContext.packageManager, KazumiCompanionConstants.PACKAGE_NAME)
    }

    fun isKazumiInstalled(): Boolean = inspectInstalledKazumi().installed

    /**
     * Primary entry point when user taps 「追番」 on LittleTvFeedScreen.
     * - Always attempts to launch an already-installed Kazumi FIRST (immune to HyperOS/OEM
     *   GET_INSTALLED_APPS restrictions that can hide package queries).
     * - Only opens the companion setup sheet when Kazumi is genuinely not installed.
     */
    fun onAnimeEntryClicked(hostContext: Context): Boolean {
        if (launchKazumi(hostContext)) {
            cleanupTempInstallerCache()
            return true
        }
        val status = inspectInstalledKazumi()
        if (status.installed) {
            cleanupTempInstallerCache()
            return launchKazumi(hostContext)
        }
        _legacyRecords.value = readLegacyAnimeRecords()
        _uiState.value = KazumiCompanionUiState.NotInstalled(
            isBundled = KazumiCompanionConstants.IS_BUNDLED_EDITION,
            bundledVersion = KazumiCompanionConstants.BUNDLED_VERSION_NAME,
        )
        return false
    }

    fun dismissSheet() {
        val cur = _uiState.value
        if (cur is KazumiCompanionUiState.Extracting || cur is KazumiCompanionUiState.Verifying) return
        pendingInstallAfterPermission = false
        waitingForSystemInstaller = false
        _uiState.value = KazumiCompanionUiState.Idle
    }

    fun startBundledInstall(hostContext: Context) {
        if (isKazumiInstalled()) {
            cleanupTempInstallerCache()
            val status = inspectInstalledKazumi()
            val launched = launchKazumi(hostContext)
            _uiState.value = KazumiCompanionUiState.InstalledReady(
                versionName = status.versionName.ifBlank { KazumiCompanionConstants.BUNDLED_VERSION_NAME },
                autoLaunched = launched,
            )
            return
        }

        if (!KazumiCompanionConstants.IS_BUNDLED_EDITION) {
            openOfficialReleasesPage(hostContext)
            return
        }

        if (!appContext.packageManager.canRequestPackageInstalls()) {
            pendingInstallAfterPermission = true
            _uiState.value = KazumiCompanionUiState.NeedInstallPermission
            return
        }

        if (activeInstallJob?.isActive == true) return
        activeInstallJob = scope.launch {
            _uiState.value = KazumiCompanionUiState.Extracting(0)
            val extractedResult = extractBundledKazumiApk { pct ->
                _uiState.value = KazumiCompanionUiState.Extracting(pct)
            }
            val apkFile = extractedResult.getOrElse { err ->
                _uiState.value = KazumiCompanionUiState.Error(
                    reason = "提取内置 Kazumi 安装包失败：${err.message?.take(60) ?: "存储空间不足或资源异常"}",
                    canRetry = true,
                )
                return@launch
            }

            _uiState.value = KazumiCompanionUiState.Verifying
            when (val verify = verifyExtractedKazumiApk(apkFile)) {
                KazumiApkVerifyResult.Valid -> {
                    lastExtractedApkFile = apkFile
                    waitingForSystemInstaller = true
                    _uiState.value = KazumiCompanionUiState.WaitingInstaller
                    withContext(Dispatchers.Main) {
                        invokeSystemInstaller(hostContext, apkFile)
                    }
                }
                is KazumiApkVerifyResult.Invalid -> {
                    runCatching { apkFile.delete() }
                    _uiState.value = KazumiCompanionUiState.Error(
                        reason = verify.reason,
                        canRetry = false,
                    )
                }
            }
        }
    }

    fun retryInvokeInstaller(hostContext: Context) {
        val existing = lastExtractedApkFile
        if (existing != null && existing.exists()) {
            if (!appContext.packageManager.canRequestPackageInstalls()) {
                pendingInstallAfterPermission = true
                _uiState.value = KazumiCompanionUiState.NeedInstallPermission
                return
            }
            waitingForSystemInstaller = true
            _uiState.value = KazumiCompanionUiState.WaitingInstaller
            invokeSystemInstaller(hostContext, existing)
        } else {
            startBundledInstall(hostContext)
        }
    }

    fun openInstallPermissionSettings(hostContext: Context) {
        pendingInstallAfterPermission = true
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${appContext.packageName}"),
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
     * Called from MainActivity.onResume():
     * 1. If Kazumi was just installed via system installer -> clean temp APK, mark InstalledReady,
     *    and auto-open Kazumi smoothly if system allows.
     * 2. If user just returned from granting "Allow from this source" -> auto-continue extraction & install.
     */
    fun onHostActivityResumed(hostContext: Context) {
        val status = inspectInstalledKazumi()
        if (status.installed) {
            if (waitingForSystemInstaller || _uiState.value !is KazumiCompanionUiState.Idle) {
                waitingForSystemInstaller = false
                pendingInstallAfterPermission = false
                cleanupTempInstallerCache()
                val launched = launchKazumi(hostContext)
                _uiState.value = KazumiCompanionUiState.InstalledReady(
                    versionName = status.versionName.ifBlank { KazumiCompanionConstants.BUNDLED_VERSION_NAME },
                    autoLaunched = launched,
                )
            }
            return
        }

        if (pendingInstallAfterPermission && appContext.packageManager.canRequestPackageInstalls()) {
            pendingInstallAfterPermission = false
            startBundledInstall(hostContext)
        }
    }

    /**
     * Called by MainActivity's dynamic ACTION_PACKAGE_ADDED receiver when Kazumi finishes installing.
     */
    fun onPackageAdded(packageName: String) {
        if (packageName != KazumiCompanionConstants.PACKAGE_NAME) return
        waitingForSystemInstaller = false
        pendingInstallAfterPermission = false
        cleanupTempInstallerCache()
        val status = inspectInstalledKazumi()
        _uiState.value = KazumiCompanionUiState.InstalledReady(
            versionName = status.versionName.ifBlank { KazumiCompanionConstants.BUNDLED_VERSION_NAME },
            autoLaunched = false,
        )
    }

    fun recheckAndOpenIfInstalled(hostContext: Context): Boolean {
        val status = inspectInstalledKazumi()
        if (!status.installed) return false
        waitingForSystemInstaller = false
        pendingInstallAfterPermission = false
        cleanupTempInstallerCache()
        val launched = launchKazumi(hostContext)
        _uiState.value = KazumiCompanionUiState.InstalledReady(
            versionName = status.versionName.ifBlank { KazumiCompanionConstants.BUNDLED_VERSION_NAME },
            autoLaunched = launched,
        )
        return launched
    }

    fun launchKazumi(hostContext: Context): Boolean {
        val pm = appContext.packageManager
        val candidates = listOfNotNull(
            pm.getLaunchIntentForPackage(KazumiCompanionConstants.PACKAGE_NAME),
            Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = ComponentName(
                    KazumiCompanionConstants.PACKAGE_NAME,
                    KazumiCompanionConstants.KAZUMI_MAIN_ACTIVITY,
                )
            },
            Intent(Intent.ACTION_VIEW, Uri.parse("kazumi://bangumi")).apply {
                `package` = KazumiCompanionConstants.PACKAGE_NAME
            },
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = runCatching {
                hostContext.startActivity(intent)
                if (hostContext is Activity) {
                    @Suppress("DEPRECATION")
                    hostContext.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
                }
                true
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    fun openExternalUrl(hostContext: Context, url: String) {
        if (!url.startsWith("https://")) return
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { hostContext.startActivity(intent) }
    }

    fun openOfficialReleasesPage(hostContext: Context) {
        openExternalUrl(hostContext, KazumiCompanionConstants.OFFICIAL_RELEASES_URL)
    }

    fun cleanupTempInstallerCache() {
        lastExtractedApkFile = null
        val dir = File(appContext.cacheDir, KazumiCompanionConstants.TEMP_CACHE_SUBDIR)
        if (dir.exists()) {
            runCatching { dir.deleteRecursively() }
        }
    }

    private fun invokeSystemInstaller(hostContext: Context, apkFile: File) {
        runCatching {
            val authority = "${appContext.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(appContext, authority, apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            hostContext.startActivity(intent)
        }.onFailure { err ->
            waitingForSystemInstaller = false
            _uiState.value = KazumiCompanionUiState.Error(
                reason = "无法调起系统安装界面：${err.message?.take(60) ?: "请手动前往官方发布页下载"}",
                canRetry = true,
            )
        }
    }

    private fun extractBundledKazumiApk(onProgress: (Int) -> Unit): Result<File> = runCatching {
        val dir = File(appContext.cacheDir, KazumiCompanionConstants.TEMP_CACHE_SUBDIR)
        if (!dir.exists()) dir.mkdirs()
        val targetFile = File(dir, "Kazumi_android_${KazumiCompanionConstants.BUNDLED_VERSION_NAME}.apk")
        val tmpFile = File(dir, "Kazumi_android_${KazumiCompanionConstants.BUNDLED_VERSION_NAME}.apk.part")
        if (tmpFile.exists()) tmpFile.delete()

        // Reuse already-extracted file if it still matches exact pinned SHA-256
        if (targetFile.exists() && computeFileSha256(targetFile).equals(KazumiCompanionConstants.BUNDLED_APK_SHA256, ignoreCase = true)) {
            onProgress(100)
            return@runCatching targetFile
        }

        val totalSize = runCatching {
            appContext.assets.openFd(KazumiCompanionConstants.ASSET_PATH).use { it.length }
        }.getOrDefault(0L)

        appContext.assets.open(KazumiCompanionConstants.ASSET_PATH).use { input ->
            FileOutputStream(tmpFile).use { output ->
                val buffer = ByteArray(65536)
                var copied = 0L
                var lastPct = -1
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    copied += read
                    if (totalSize > 0L) {
                        val pct = ((copied * 100L) / totalSize).toInt().coerceIn(0, 100)
                        if (pct != lastPct) {
                            lastPct = pct
                            onProgress(pct)
                        }
                    }
                }
                output.flush()
            }
        }
        onProgress(100)
        if (targetFile.exists()) targetFile.delete()
        if (!tmpFile.renameTo(targetFile)) {
            tmpFile.copyTo(targetFile, overwrite = true)
            tmpFile.delete()
        }
        targetFile
    }

    internal fun verifyExtractedKazumiApk(apkFile: File): KazumiApkVerifyResult {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return KazumiApkVerifyResult.Invalid("内置 Kazumi 安装包文件不存在或为空")
        }
        val actualSha256 = computeFileSha256(apkFile)
        if (!actualSha256.equals(KazumiCompanionConstants.BUNDLED_APK_SHA256, ignoreCase = true)) {
            return KazumiApkVerifyResult.Invalid("Kazumi 安装包 SHA-256 校验失败，已终止安装以保护安全")
        }

        val pm = appContext.packageManager
        val archiveInfo = readPackageArchiveInfo(pm, apkFile.absolutePath)
            ?: return KazumiApkVerifyResult.Invalid("无法解析 Kazumi 安装包清单")

        if (archiveInfo.packageName != KazumiCompanionConstants.PACKAGE_NAME) {
            return KazumiApkVerifyResult.Invalid("安装包包名异常（${archiveInfo.packageName}），已阻止安装")
        }

        val certDigests = extractCertSha256Digests(archiveInfo)
        val expectedCert = KazumiCompanionConstants.OFFICIAL_CERT_SHA256.lowercase()
        if (certDigests.none { it.equals(expectedCert, ignoreCase = true) }) {
            return KazumiApkVerifyResult.Invalid("Kazumi 官方签名证书校验不匹配，已阻止安装")
        }
        return KazumiApkVerifyResult.Valid
    }

    private fun readLegacyAnimeRecords(): List<LegacyAnimeRecord> {
        val prefs = appContext.getSharedPreferences(KazumiCompanionConstants.LEGACY_ANIME_PREFS_NAME, Context.MODE_PRIVATE)
        val results = mutableListOf<LegacyAnimeRecord>()
        val seenTitles = hashSetOf<String>()
        val jsonParser = Json { ignoreUnknownKeys = true }

        runCatching {
            val favRaw = prefs.getString("anime_favorites_v1", null).orEmpty()
            if (favRaw.isNotBlank()) {
                val arr = jsonParser.parseToJsonElement(favRaw).jsonArray
                arr.forEach { elem ->
                    val title = elem.jsonObject["title"]?.jsonPrimitive?.content?.trim().orEmpty()
                    if (title.isNotBlank() && seenTitles.add(title)) {
                        results += LegacyAnimeRecord(title = title, detail = "已收藏", isFavorite = true)
                    }
                }
            }
        }

        runCatching {
            val histRaw = prefs.getString("anime_watch_history_v1", null).orEmpty()
            if (histRaw.isNotBlank()) {
                val arr = jsonParser.parseToJsonElement(histRaw).jsonArray
                arr.forEach { elem ->
                    val obj = elem.jsonObject
                    val title = obj["title"]?.jsonPrimitive?.content?.trim().orEmpty()
                    val ep = obj["episodeTitle"]?.jsonPrimitive?.content?.trim().orEmpty()
                    if (title.isNotBlank() && seenTitles.add(title)) {
                        results += LegacyAnimeRecord(
                            title = title,
                            detail = if (ep.isNotBlank()) "看到 $ep" else "观看记录",
                            isFavorite = false,
                        )
                    }
                }
            }
        }
        return results
    }

    companion object {
        internal fun computeFileSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buf = ByteArray(65536)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        @Suppress("DEPRECATION")
        internal fun inspectInstalledPackage(pm: PackageManager, packageName: String): KazumiInstallStatus {
            val infoWithCerts = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(
                        packageName,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
                    )
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                } else {
                    pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
                }
            }.getOrNull()

            if (infoWithCerts != null) {
                val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    infoWithCerts.longVersionCode
                } else {
                    infoWithCerts.versionCode.toLong()
                }
                val certs = extractCertSha256Digests(infoWithCerts)
                val matchesOfficial = certs.any {
                    it.equals(KazumiCompanionConstants.OFFICIAL_CERT_SHA256, ignoreCase = true)
                }
                return KazumiInstallStatus(
                    installed = true,
                    versionName = infoWithCerts.versionName.orEmpty(),
                    versionCode = versionCode,
                    matchesOfficialCert = matchesOfficial,
                )
            }

            // Fallback 1: plain getPackageInfo without signing flags (avoids strict OEM privacy filters)
            val basicInfo = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
                } else {
                    pm.getPackageInfo(packageName, 0)
                }
            }.getOrNull()
            if (basicInfo != null) {
                val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    basicInfo.longVersionCode
                } else {
                    basicInfo.versionCode.toLong()
                }
                return KazumiInstallStatus(
                    installed = true,
                    versionName = basicInfo.versionName.orEmpty(),
                    versionCode = versionCode,
                    matchesOfficialCert = false,
                )
            }

            // Fallback 2: launch intent or deep link resolution
            val hasLaunchable = runCatching {
                pm.getLaunchIntentForPackage(packageName) != null ||
                    pm.resolveActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("kazumi://bangumi")).setPackage(packageName),
                        0,
                    ) != null
            }.getOrDefault(false)

            return KazumiInstallStatus(installed = hasLaunchable)
        }

        @Suppress("DEPRECATION")
        private fun readPackageArchiveInfo(pm: PackageManager, apkPath: String): PackageInfo? {
            return runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(
                        apkPath,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
                    )
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
                } else {
                    pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
                }
            }.getOrNull()
        }

        @Suppress("DEPRECATION")
        private fun extractCertSha256Digests(info: PackageInfo): List<String> {
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = info.signingInfo
                when {
                    signingInfo == null -> emptyList()
                    signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners?.toList().orEmpty()
                    else -> signingInfo.signingCertificateHistory?.toList().orEmpty()
                }
            } else {
                info.signatures?.toList().orEmpty()
            }
            val md = MessageDigest.getInstance("SHA-256")
            return signatures.map { sig ->
                md.reset()
                md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
            }
        }
    }
}
