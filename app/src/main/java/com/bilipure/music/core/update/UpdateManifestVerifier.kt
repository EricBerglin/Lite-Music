package com.bilipure.music.core.update

import java.net.URI
import java.security.KeyFactory
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Cryptographic & host-allowlist verification for update manifests and download URLs:
 * - Enforces HTTPS-only and strict host allowlist (never trusts arbitrary remote URLs or redirects)
 * - Verifies ECDSA P-256 (`SHA256withECDSA`) detached manifest signatures (native on Android 8.0+ & JDK 21)
 * - Validates official release repository path prefixes on all download URLs
 * - Rejects prerelease / draft / test version tags in static manifests.
 */
object UpdateManifestVerifier {

    private val SHA256_REGEX = Regex("^[0-9a-fA-F]{64}$")
    private val UNSAFE_TAG_REGEX = Regex("(?i)(alpha|beta|rc\\d*|dev|opt|debug|snapshot|draft)")

    /**
     * Deterministic canonical byte representation signed by GitHub Actions and verified on-device.
     * Matches the exact field order generated in `.github/workflows/android-release.yml`.
     */
    fun canonicalPayload(manifest: UpdateManifest): ByteArray {
        val sb = StringBuilder()
        sb.append("v1\n")
        sb.append("packageName=").append(manifest.packageName.trim()).append('\n')
        sb.append("versionCode=").append(manifest.versionCode).append('\n')
        sb.append("versionName=").append(manifest.versionName.trim()).append('\n')
        sb.append("tagName=").append(manifest.tagName.trim()).append('\n')
        sb.append("apkFileName=").append(manifest.apkFileName.trim()).append('\n')
        sb.append("downloadUrl=").append(manifest.downloadUrl.trim()).append('\n')
        sb.append("sizeBytes=").append(manifest.sizeBytes).append('\n')
        sb.append("sha256=").append(manifest.sha256.trim().lowercase()).append('\n')
        manifest.assets
            .sortedBy { it.variant.lowercase() }
            .forEach { a ->
                sb.append("asset=")
                    .append(a.variant.trim().lowercase()).append('|')
                    .append(a.abi.trim().lowercase()).append('|')
                    .append(a.apkFileName.trim()).append('|')
                    .append(a.downloadUrl.trim()).append('|')
                    .append(a.sizeBytes).append('|')
                    .append(a.sha256.trim().lowercase()).append('\n')
            }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    /**
     * Verifies `manifestSignature` against [publicKeySpkiBase64] (X.509 SPKI ECDSA P-256).
     * - If [publicKeySpkiBase64] is blank, returns [ManifestSignatureStatus.NOT_CONFIGURED]
     *   (transition mode; APK integrity & pinned official release cert still strictly enforced).
     * - If [publicKeySpkiBase64] is configured, returns [ManifestSignatureStatus.VERIFIED] only if
     *   the signature is present and cryptographically valid; otherwise [ManifestSignatureStatus.INVALID].
     */
    fun verifyManifestSignature(
        manifest: UpdateManifest,
        publicKeySpkiBase64: String = UpdateConstants.MANIFEST_PUBLIC_KEY_SPKI_BASE64,
    ): ManifestSignatureStatus {
        val cleanPub = publicKeySpkiBase64.trim()
        if (cleanPub.isBlank()) return ManifestSignatureStatus.NOT_CONFIGURED
        val sigB64 = manifest.manifestSignature.trim()
        if (sigB64.isBlank()) return ManifestSignatureStatus.INVALID
        return runCatching {
            val keyBytes = decodeBase64(cleanPub)
            val sigBytes = decodeBase64(sigB64)
            val pubKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(keyBytes))
            val verifier = Signature.getInstance("SHA256withECDSA")
            verifier.initVerify(pubKey)
            verifier.update(canonicalPayload(manifest))
            if (verifier.verify(sigBytes)) ManifestSignatureStatus.VERIFIED else ManifestSignatureStatus.INVALID
        }.getOrDefault(ManifestSignatureStatus.INVALID)
    }

    /**
     * Helper used in JVM unit tests to produce authentic ECDSA P-256 signatures matching CI.
     */
    internal fun signManifestForTest(manifest: UpdateManifest, privateKey: PrivateKey): String {
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(privateKey)
        signer.update(canonicalPayload(manifest))
        return Base64.getEncoder().encodeToString(signer.sign())
    }

    private fun decodeBase64(raw: String): ByteArray {
        val compact = raw.replace(Regex("\\s+"), "")
        return Base64.getDecoder().decode(compact)
    }

    /**
     * Validates that a URL uses HTTPS and points ONLY to an allowlisted official or mirror host.
     */
    fun isAllowedUrl(url: String, allowMirrors: Boolean = true): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase()?.trim().orEmpty()
        if (host.isBlank()) return false
        if (host in UpdateConstants.ALLOWED_OFFICIAL_HOSTS) return true
        if (allowMirrors && host in UpdateConstants.ALLOWED_MIRROR_HOSTS) {
            // Mirror URL must strictly wrap an official GitHub repository URL!
            val path = uri.rawPath.orEmpty()
            return path.startsWith("/https://github.com/${UpdateConstants.GITHUB_OWNER}/${UpdateConstants.GITHUB_REPO}/", ignoreCase = true) ||
                path.startsWith("/https://raw.githubusercontent.com/${UpdateConstants.GITHUB_OWNER}/${UpdateConstants.GITHUB_REPO}/", ignoreCase = true)
        }
        return false
    }

    /**
     * Validates that an official APK download URL points specifically to our GitHub Releases path.
     */
    fun isOfficialReleaseDownloadUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith(UpdateConstants.GITHUB_RELEASE_DOWNLOAD_PREFIX, ignoreCase = true)) {
            return false
        }
        return isAllowedUrl(trimmed, allowMirrors = false)
    }

    /**
     * Validates that a redirect hop host is strictly HTTPS and in our combined host allowlist.
     */
    fun isAllowedRedirectTarget(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        val host = runCatching { URI(trimmed).host?.lowercase()?.trim() }.getOrNull().orEmpty()
        return host in UpdateConstants.ALL_ALLOWED_HOSTS
    }

    /**
     * Validates all required manifest fields, download URLs, asset checksums, official package name,
     * and excludes prerelease/test/draft tags. Returns error message if invalid, or null if valid.
     */
    fun validateManifest(
        manifest: UpdateManifest,
        publicKeySpkiBase64: String = UpdateConstants.MANIFEST_PUBLIC_KEY_SPKI_BASE64,
    ): Pair<String?, ManifestSignatureStatus> {
        if (manifest.versionCode <= 0L) return "更新清单缺少有效的 versionCode" to ManifestSignatureStatus.INVALID
        if (manifest.versionName.isBlank()) return "更新清单缺少有效的版本号" to ManifestSignatureStatus.INVALID
        if (UNSAFE_TAG_REGEX.containsMatchIn(manifest.versionName) ||
            (manifest.tagName.isNotBlank() && UNSAFE_TAG_REGEX.containsMatchIn(manifest.tagName))
        ) {
            return "已自动忽略预发布或测试版本（${manifest.tagName.ifBlank { manifest.versionName }}）" to ManifestSignatureStatus.INVALID
        }
        if (manifest.packageName.isNotBlank() && manifest.packageName != UpdateConstants.OFFICIAL_PACKAGE_NAME) {
            return "更新清单包名不匹配（${manifest.packageName}）" to ManifestSignatureStatus.INVALID
        }
        if (manifest.apkFileName.isBlank() || !manifest.apkFileName.endsWith(".apk", ignoreCase = true)) {
            return "更新清单缺少有效的 APK 文件名" to ManifestSignatureStatus.INVALID
        }
        if (!isOfficialReleaseDownloadUrl(manifest.downloadUrl)) {
            return "更新清单的官方下载地址不在受信任仓库范围内" to ManifestSignatureStatus.INVALID
        }
        if (manifest.sizeBytes <= 0L || manifest.sizeBytes > UpdateConstants.MAX_APK_BYTES) {
            return "更新清单的 APK 文件大小异常" to ManifestSignatureStatus.INVALID
        }
        if (!SHA256_REGEX.matches(manifest.sha256.trim())) {
            return "更新清单缺少有效的 SHA-256 校验值" to ManifestSignatureStatus.INVALID
        }

        for (asset in manifest.assets) {
            if (asset.apkFileName.isBlank() || !asset.apkFileName.endsWith(".apk", ignoreCase = true)) {
                return "更新清单包含无效的变体文件名" to ManifestSignatureStatus.INVALID
            }
            if (!isOfficialReleaseDownloadUrl(asset.downloadUrl)) {
                return "更新清单包含不受信任的变体下载地址" to ManifestSignatureStatus.INVALID
            }
            if (asset.sizeBytes <= 0L || asset.sizeBytes > UpdateConstants.MAX_APK_BYTES) {
                return "更新清单变体文件大小异常" to ManifestSignatureStatus.INVALID
            }
            if (!SHA256_REGEX.matches(asset.sha256.trim())) {
                return "更新清单变体缺少有效的 SHA-256 校验值" to ManifestSignatureStatus.INVALID
            }
        }

        val sigStatus = verifyManifestSignature(manifest, publicKeySpkiBase64)
        if (sigStatus == ManifestSignatureStatus.INVALID) {
            return "更新清单数字签名校验失败，已拒绝不可信更新来源" to ManifestSignatureStatus.INVALID
        }
        return null to sigStatus
    }
}
