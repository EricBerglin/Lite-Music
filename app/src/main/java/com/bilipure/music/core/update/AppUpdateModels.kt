package com.bilipure.music.core.update

import kotlinx.serialization.Serializable
import java.io.File

/**
 * Centralized constants & verified mirror allowlist for official MikuMiku in-app updates.
 * All mirror hosts are explicitly whitelisted HTTPS endpoints; no arbitrary remote download hosts are allowed.
 */
object UpdateConstants {
    const val APP_DISPLAY_NAME = "MikuMiku"
    const val OFFICIAL_PACKAGE_NAME = "com.bilipure.music"
    const val OFFICIAL_CERT_SHA256 = "99e398c091510f5afee7b7d74210d27e572fe8a3198afc59c2f904089508eebf"
    const val GITHUB_OWNER = "EricBerglin"
    const val GITHUB_REPO = "Lite-Music"

    const val RELEASES_PAGE_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases"
    const val GITHUB_RELEASES_API_URL = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases?per_page=10"
    const val GITHUB_LATEST_MANIFEST_URL =
        "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/latest/download/update.json"
    const val GITHUB_RELEASE_DOWNLOAD_PREFIX =
        "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/download/"
    const val UPDATE_MANIFEST_ASSET_NAME = "update.json"

    /**
     * Verified public GitHub release mirrors supporting HTTPS, `/releases/latest/download/` redirects,
     * and HTTP `Range` (`206 Partial Content`).
     */
    val MIRROR_PREFIXES: List<String> = listOf(
        "https://cdn.gh-proxy.org/",
        "https://hk.gh-proxy.org/",
    )

    val ALLOWED_OFFICIAL_HOSTS: Set<String> = setOf(
        "api.github.com",
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com",
        "raw.githubusercontent.com",
    )

    val ALLOWED_MIRROR_HOSTS: Set<String> = setOf(
        "cdn.gh-proxy.org",
        "hk.gh-proxy.org",
        "gh-proxy.org",
    )

    val ALL_ALLOWED_HOSTS: Set<String> = ALLOWED_OFFICIAL_HOSTS + ALLOWED_MIRROR_HOSTS

    /**
     * Base64-encoded X.509 SPKI public key (ECDSA P-256 / SHA256withECDSA) for verifying
     * `update.json` `manifestSignature` independently from the APK signing certificate.
     * Paired with GitHub Actions secret `UPDATE_MANIFEST_SIGNING_KEY_PEM`.
     */
    const val MANIFEST_PUBLIC_KEY_SPKI_BASE64: String =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE20bN0euRloqDS9R/F4lFhQc3tzibGJiEWDCCyFTKhhmo+rUJv7gz9+XiEjFjFv/fySfFG/WmhA8QizwRpIJD6Q=="

    const val AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
    const val ROUTE_CONNECT_TIMEOUT_MS = 4_500L
    const val ROUTE_READ_TIMEOUT_MS = 6_000L
    const val OVERALL_CHECK_TIMEOUT_MS = 14_000L
    const val DOWNLOAD_CONNECT_TIMEOUT_MS = 10_000L
    const val DOWNLOAD_READ_TIMEOUT_MS = 15_000L
    const val MAX_MANIFEST_BYTES = 256L * 1024L
    const val MAX_APK_BYTES = 250L * 1024L * 1024L
    const val USER_AGENT = "MikuMiku-Android-Updater"
}

/**
 * User-selectable update route strategy.
 */
enum class UpdateSourcePreference(
    val id: String,
    val labelZh: String,
    val labelEn: String,
) {
    AUTO("auto", "自动选择", "Auto"),
    OFFICIAL("official", "GitHub 官方源", "GitHub Official"),
    MIRROR("mirror", "加速镜像源", "CDN Mirror");

    companion object {
        fun fromId(id: String?): UpdateSourcePreference =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO
    }
}

/**
 * Dual-edition official release package variant.
 */
enum class UpdatePackageVariant(
    val id: String,
    val labelZh: String,
    val labelEn: String,
    val shortNoteZh: String,
) {
    LITE(
        id = "lite",
        labelZh = "轻量版",
        labelEn = "Lite",
        shortNoteZh = "省流量 · 不含离线追番组件安装包（不影响已安装的 Kazumi）",
    ),
    FULL(
        id = "full",
        labelZh = "完整版",
        labelEn = "Full",
        shortNoteZh = "内置官方 Kazumi 离线安装资源 · 适合首次部署追番",
    );

    companion object {
        fun fromId(id: String?): UpdatePackageVariant =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: LITE
    }
}

/**
 * Concrete network route identity used for latency memory, failover, and UI display.
 */
enum class UpdateRouteKind(
    val id: String,
    val displayLabel: String,
    val isMirror: Boolean,
) {
    OFFICIAL_API("official_api", "GitHub 官方 API", false),
    OFFICIAL_STATIC("official_static", "GitHub 官方源", false),
    MIRROR_PRIMARY("mirror_cdn", "加速镜像 (cdn.gh-proxy.org)", true),
    MIRROR_BACKUP("mirror_hk", "备用镜像 (hk.gh-proxy.org)", true);

    companion object {
        fun fromId(id: String?): UpdateRouteKind? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}

/**
 * Per-variant asset descriptor inside `update.json` -> `assets`.
 */
@Serializable
data class UpdateAssetItem(
    val variant: String = "lite",
    val apkFileName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256: String,
    val abi: String = "arm64-v8a",
) {
    val normalizedVariant: UpdatePackageVariant
        get() = UpdatePackageVariant.fromId(variant)
}

/**
 * Schema of `update.json` uploaded alongside each official Release APK & `.sha256`.
 * 100% backwards-compatible with v1.x top-level fields while adding `packageName`, `assets`,
 * and `manifestSignature` for dual-edition + mirror-safe verification.
 */
@Serializable
data class UpdateManifest(
    val versionCode: Long,
    val versionName: String,
    val apkFileName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256: String,
    val packageName: String = UpdateConstants.OFFICIAL_PACKAGE_NAME,
    val releaseNotes: String = "",
    val tagName: String = "",
    val releaseUrl: String = "",
    val publishedAt: String = "",
    val assets: List<UpdateAssetItem> = emptyList(),
    val manifestSignature: String = "",
) {
    /**
     * Resolves the exact asset for [variant] without ever mixing Lite and Full checksums/sizes.
     * Falls back to legacy top-level fields when `assets` is absent.
     */
    fun resolveAsset(variant: UpdatePackageVariant): UpdateAssetItem {
        val exact = assets.firstOrNull { it.normalizedVariant == variant }
        if (exact != null) return exact
        if (assets.isNotEmpty()) return assets.first()
        val guessedVariant = if (apkFileName.contains("lite", ignoreCase = true)) {
            UpdatePackageVariant.LITE.id
        } else {
            UpdatePackageVariant.FULL.id
        }
        return UpdateAssetItem(
            variant = guessedVariant,
            apkFileName = apkFileName,
            downloadUrl = downloadUrl,
            sizeBytes = sizeBytes,
            sha256 = sha256,
            abi = "arm64-v8a",
        )
    }

    fun hasVariant(variant: UpdatePackageVariant): Boolean {
        if (assets.isEmpty()) return variant == resolveAsset(variant).normalizedVariant
        return assets.any { it.normalizedVariant == variant }
    }
}

enum class ManifestSignatureStatus {
    VERIFIED,
    NOT_CONFIGURED,
    INVALID,
}

data class AvailableUpdateInfo(
    val manifest: UpdateManifest,
    val releasePageUrl: String,
    val displayNotes: String,
    val resolvedViaRoute: UpdateRouteKind = UpdateRouteKind.OFFICIAL_API,
    val checkLatencyMs: Long = 0L,
    val signatureStatus: ManifestSignatureStatus = ManifestSignatureStatus.NOT_CONFIGURED,
    val staleMirrorDetected: Boolean = false,
) {
    val versionCode: Long get() = manifest.versionCode
    val versionName: String get() = manifest.versionName
    val apkFileName: String get() = manifest.apkFileName
    val downloadUrl: String get() = manifest.downloadUrl
    val sizeBytes: Long get() = manifest.sizeBytes
    val sha256: String get() = manifest.sha256.lowercase()

    fun assetFor(variant: UpdatePackageVariant): UpdateAssetItem = manifest.resolveAsset(variant)
    fun supportsDualEditions(): Boolean =
        manifest.hasVariant(UpdatePackageVariant.LITE) && manifest.hasVariant(UpdatePackageVariant.FULL)
}

sealed class UpdateCheckOutcome {
    data class UpdateAvailable(val update: AvailableUpdateInfo) : UpdateCheckOutcome()

    data class UpToDate(
        val currentVersionName: String,
        val currentVersionCode: Long,
        val latestVersionName: String,
        val latestVersionCode: Long,
        val resolvedViaRoute: UpdateRouteKind = UpdateRouteKind.OFFICIAL_API,
    ) : UpdateCheckOutcome()

    /**
     * Explicit compatibility outcome when the latest official GitHub Release predates `update.json`.
     * Never crashes and never misreports "already up to date".
     */
    data class ManifestMissing(
        val releaseTag: String,
        val releaseUrl: String,
        val message: String,
    ) : UpdateCheckOutcome()

    data class Failed(
        val reason: String,
        val isTimeout: Boolean,
        val releaseUrl: String = UpdateConstants.RELEASES_PAGE_URL,
    ) : UpdateCheckOutcome()

    data class DisabledInTestBuild(
        val currentVersionName: String,
        val currentVersionCode: Long,
        val packageName: String,
    ) : UpdateCheckOutcome()
}

data class InspectedApkInfo(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val signingCertSha256List: List<String>,
)

sealed class ApkVerificationResult {
    data object Valid : ApkVerificationResult()
    data class Invalid(val reason: String) : ApkVerificationResult()
}

sealed class UpdateUiState {
    data object Idle : UpdateUiState()
    data class Checking(val isManual: Boolean) : UpdateUiState()

    data class Available(
        val update: AvailableUpdateInfo,
        val currentVersionName: String,
        val currentVersionCode: Long,
        val selectedVariant: UpdatePackageVariant = UpdatePackageVariant.LITE,
        val selectedSource: UpdateSourcePreference = UpdateSourcePreference.AUTO,
        val isAutoCheck: Boolean = false,
        val isOfficialReleaseBuild: Boolean = true,
    ) : UpdateUiState()

    data class Downloading(
        val update: AvailableUpdateInfo,
        val activeVariant: UpdatePackageVariant,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val progress: Float,
        val speedBytesPerSec: Long = 0L,
        val activeRouteLabel: String = "",
        val isSwitchingRoute: Boolean = false,
    ) : UpdateUiState()

    data class Verifying(
        val update: AvailableUpdateInfo,
        val activeVariant: UpdatePackageVariant = UpdatePackageVariant.LITE,
    ) : UpdateUiState()

    data class ReadyToInstall(
        val update: AvailableUpdateInfo,
        val activeVariant: UpdatePackageVariant = UpdatePackageVariant.LITE,
        val apkFile: File,
        val isOfficialReleaseBuild: Boolean = true,
    ) : UpdateUiState()

    data class NeedInstallPermission(
        val update: AvailableUpdateInfo,
        val activeVariant: UpdatePackageVariant = UpdatePackageVariant.LITE,
        val apkFile: File,
    ) : UpdateUiState()

    data class UpToDate(
        val currentVersionName: String,
        val currentVersionCode: Long,
        val latestVersionName: String,
        val resolvedViaRoute: UpdateRouteKind = UpdateRouteKind.OFFICIAL_API,
        val isOfficialReleaseBuild: Boolean = true,
    ) : UpdateUiState()

    data class ManifestMissing(
        val releaseTag: String,
        val releaseUrl: String,
        val message: String,
    ) : UpdateUiState()

    data class DisabledInTestBuild(
        val currentVersionName: String,
        val currentVersionCode: Long,
        val packageName: String,
    ) : UpdateUiState()

    data class Error(
        val reason: String,
        val updateForRetry: AvailableUpdateInfo? = null,
        val retryVariant: UpdatePackageVariant = UpdatePackageVariant.LITE,
        val retrySource: UpdateSourcePreference = UpdateSourcePreference.AUTO,
        val releaseUrl: String = UpdateConstants.RELEASES_PAGE_URL,
    ) : UpdateUiState()
}
