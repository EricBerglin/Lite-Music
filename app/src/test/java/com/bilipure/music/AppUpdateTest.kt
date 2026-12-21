package com.bilipure.music

import com.bilipure.music.core.update.ApkIntegrityVerifier
import com.bilipure.music.core.update.ApkVerificationResult
import com.bilipure.music.core.update.AppUpdateManager
import com.bilipure.music.core.update.AvailableUpdateInfo
import com.bilipure.music.core.update.InspectedApkInfo
import com.bilipure.music.core.update.ManifestSignatureStatus
import com.bilipure.music.core.update.UpdateApkDownloader
import com.bilipure.music.core.update.UpdateAssetItem
import com.bilipure.music.core.update.UpdateCheckOutcome
import com.bilipure.music.core.update.UpdateConstants
import com.bilipure.music.core.update.UpdateDownloadTransport
import com.bilipure.music.core.update.UpdateHttpException
import com.bilipure.music.core.update.UpdateHttpTransport
import com.bilipure.music.core.update.UpdateManifest
import com.bilipure.music.core.update.UpdateManifestVerifier
import com.bilipure.music.core.update.UpdatePackageVariant
import com.bilipure.music.core.update.UpdateReleaseResolver
import com.bilipure.music.core.update.UpdateRouteKind
import com.bilipure.music.core.update.UpdateSourceManager
import com.bilipure.music.core.update.UpdateSourcePreference
import com.bilipure.music.core.update.UpdateStreamResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.SocketTimeoutException
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger

class AppUpdateTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json { ignoreUnknownKeys = true }

    private val testKeyPair = KeyPairGenerator.getInstance("EC").apply {
        initialize(ECGenParameterSpec("secp256r1"))
    }.generateKeyPair()
    private val testPublicKeyB64: String = Base64.getEncoder().encodeToString(testKeyPair.public.encoded)

    private fun fakeZipApkBytes(tag: String, extraSize: Int = 8192): ByteArray {
        // Starts with authentic ZIP/APK magic header PK\x03\x04
        val header = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
        val payload = ("MikuMiku-APK-$tag-" + "A".repeat(extraSize)).toByteArray()
        return header + payload
    }

    private fun buildDualEditionManifest(
        versionCode: Long = 3L,
        versionName: String = "1.2.0",
        liteBytes: ByteArray = fakeZipApkBytes("lite-$versionName", 4096),
        fullBytes: ByteArray = fakeZipApkBytes("full-$versionName", 16384),
        signature: String = "",
    ): UpdateManifest {
        val tag = "v$versionName"
        val liteName = "Lite-Music-$tag-arm64-v8a-lite.apk"
        val fullName = "Lite-Music-$tag-arm64-v8a.apk"
        val liteUrl = "https://github.com/EricBerglin/Lite-Music/releases/download/$tag/$liteName"
        val fullUrl = "https://github.com/EricBerglin/Lite-Music/releases/download/$tag/$fullName"
        val liteSha = ApkIntegrityVerifier.computeBytesSha256(liteBytes)
        val fullSha = ApkIntegrityVerifier.computeBytesSha256(fullBytes)
        val unsigned = UpdateManifest(
            versionCode = versionCode,
            versionName = versionName,
            tagName = tag,
            packageName = UpdateConstants.OFFICIAL_PACKAGE_NAME,
            apkFileName = liteName,
            downloadUrl = liteUrl,
            sizeBytes = liteBytes.size.toLong(),
            sha256 = liteSha,
            releaseNotes = "新增多线路更新与轻量/完整双版本切换",
            releaseUrl = "https://github.com/EricBerglin/Lite-Music/releases/tag/$tag",
            assets = listOf(
                UpdateAssetItem("lite", liteName, liteUrl, liteBytes.size.toLong(), liteSha, "arm64-v8a"),
                UpdateAssetItem("full", fullName, fullUrl, fullBytes.size.toLong(), fullSha, "arm64-v8a"),
            ),
            manifestSignature = signature,
        )
        return if (signature.isBlank()) {
            unsigned.copy(manifestSignature = UpdateManifestVerifier.signManifestForTest(unsigned, testKeyPair.private))
        } else {
            unsigned
        }
    }

    private fun testResolver(transport: UpdateHttpTransport): UpdateReleaseResolver =
        UpdateReleaseResolver(
            transport = transport,
            publicKeySpkiBase64 = testPublicKeyB64,
        )

    // 1. GitHub 官方源正常时检查更新（同时忽略草稿和预发布，按数字 versionCode 比较）
    @Test
    fun scenario01_officialGitHubSourceResolvesUpdateAndIgnoresDraftPrerelease() = runTest {
        val manifest = buildDualEditionManifest(versionCode = 3L, versionName = "1.2.0")
        val manifestUrl = "https://github.com/EricBerglin/Lite-Music/releases/download/v1.2.0/update.json"
        val releasesJson = """
            [
              { "tag_name": "v1.3.0-draft", "draft": true, "prerelease": false, "assets": [] },
              { "tag_name": "v1.2.1-beta.1", "draft": false, "prerelease": true, "assets": [] },
              {
                "tag_name": "v1.2.0",
                "draft": false,
                "prerelease": false,
                "html_url": "https://github.com/EricBerglin/Lite-Music/releases/tag/v1.2.0",
                "body": "正式版发布日志",
                "assets": [{ "name": "update.json", "browser_download_url": "$manifestUrl" }]
              }
            ]
        """.trimIndent()

        val resolver = testResolver(
            transport = FakeTransport(
                mapOf(
                    UpdateConstants.GITHUB_RELEASES_API_URL to { releasesJson },
                    manifestUrl to { json.encodeToString(manifest) },
                )
            )
        )

        val outcome = resolver.checkLatestRelease(
            currentVersionCode = 2L,
            currentVersionName = "1.1.0",
            sourcePreference = UpdateSourcePreference.OFFICIAL,
        )
        assertTrue("Expected UpdateAvailable, got $outcome", outcome is UpdateCheckOutcome.UpdateAvailable)
        val avail = outcome as UpdateCheckOutcome.UpdateAvailable
        assertEquals(3L, avail.update.versionCode)
        assertEquals("1.2.0", avail.update.versionName)
        assertEquals(UpdateRouteKind.OFFICIAL_API, avail.update.resolvedViaRoute)
        assertTrue(avail.update.supportsDualEditions())
    }

    // 2. GitHub API 不可用时，从备用加速镜像静态清单获取版本信息
    @Test
    fun scenario02_fallbackToMirrorStaticManifestWhenGitHubApiBlocked() = runTest {
        val manifest = buildDualEditionManifest(versionCode = 3L, versionName = "1.2.0")
        val mirrorPrimaryUrl = UpdateConstants.MIRROR_PREFIXES[0] + UpdateConstants.GITHUB_LATEST_MANIFEST_URL

        val resolver = testResolver(
            transport = FakeTransport(
                mapOf(
                    UpdateConstants.GITHUB_RELEASES_API_URL to { throw SocketTimeoutException("GH API blocked") },
                    UpdateConstants.GITHUB_LATEST_MANIFEST_URL to { throw SocketTimeoutException("GH static blocked") },
                    mirrorPrimaryUrl to { json.encodeToString(manifest) },
                    (UpdateConstants.MIRROR_PREFIXES[1] + UpdateConstants.GITHUB_LATEST_MANIFEST_URL) to {
                        throw SocketTimeoutException("backup timeout")
                    },
                )
            )
        )

        val outcome = resolver.checkLatestRelease(
            currentVersionCode = 2L,
            currentVersionName = "1.1.0",
            sourcePreference = UpdateSourcePreference.AUTO,
        )
        assertTrue("Expected UpdateAvailable via mirror, got $outcome", outcome is UpdateCheckOutcome.UpdateAvailable)
        val avail = outcome as UpdateCheckOutcome.UpdateAvailable
        assertEquals(UpdateRouteKind.MIRROR_PRIMARY, avail.update.resolvedViaRoute)
        assertEquals(3L, avail.update.versionCode)
    }

    // 3. 官方 APK 下载失败时自动切换镜像
    @Test
    fun scenario03_officialApkDownloadFails_autoSwitchesToMirror() = runBlocking {
        val liteBytes = fakeZipApkBytes("lite-failover", 12_000)
        val manifest = buildDualEditionManifest(liteBytes = liteBytes)
        val asset = manifest.resolveAsset(UpdatePackageVariant.LITE)
        val update = AvailableUpdateInfo(manifest, manifest.releaseUrl, manifest.releaseNotes)

        // Force AUTO to try Official first by recording official as last fastest
        val sourceMgr = UpdateSourceManager(initialLastFastestRoute = UpdateRouteKind.OFFICIAL_STATIC)
        val mirrorUrl = sourceMgr.buildMirrorUrl(asset.downloadUrl, 0)
        val targetFile = tempFolder.newFile("out_official_to_mirror.apk").apply { delete() }

        val transport = FakeDownloadTransport(
            mapOf(
                asset.downloadUrl to { _ -> throw SocketTimeoutException("Official GitHub timeout") },
                mirrorUrl to { _ -> ByteStreamResponse(200, "application/vnd.android.package-archive", liteBytes) },
            )
        )

        val downloader = UpdateApkDownloader(transport, sourceMgr, maxRetriesPerRoute = 1)
        val result = downloader.downloadApk(update, asset, UpdateSourcePreference.AUTO, targetFile) {}
        assertEquals(UpdateRouteKind.MIRROR_PRIMARY, result.usedRoute)
        assertArrayEquals(liteBytes, targetFile.readBytes())
    }

    // 4. 镜像失败时回退官方源
    @Test
    fun scenario04_mirrorApkDownloadFails_fallsBackToOfficial() = runBlocking {
        val liteBytes = fakeZipApkBytes("mirror-to-official", 12_000)
        val manifest = buildDualEditionManifest(liteBytes = liteBytes)
        val asset = manifest.resolveAsset(UpdatePackageVariant.LITE)
        val update = AvailableUpdateInfo(manifest, manifest.releaseUrl, manifest.releaseNotes)

        val sourceMgr = UpdateSourceManager(initialLastFastestRoute = UpdateRouteKind.MIRROR_PRIMARY)
        val mirror1 = sourceMgr.buildMirrorUrl(asset.downloadUrl, 0)
        val mirror2 = sourceMgr.buildMirrorUrl(asset.downloadUrl, 1)
        val targetFile = tempFolder.newFile("out_mirror_to_official.apk").apply { delete() }

        val transport = FakeDownloadTransport(
            mapOf(
                mirror1 to { _ -> throw UpdateHttpException(502, "Mirror 502 Bad Gateway") },
                asset.downloadUrl to { _ -> ByteStreamResponse(200, "application/vnd.android.package-archive", liteBytes) },
                mirror2 to { _ -> throw IOException("Backup mirror offline") },
            )
        )

        val downloader = UpdateApkDownloader(transport, sourceMgr, maxRetriesPerRoute = 1)
        val result = downloader.downloadApk(update, asset, UpdateSourcePreference.AUTO, targetFile) {}
        assertEquals(UpdateRouteKind.OFFICIAL_STATIC, result.usedRoute)
        assertArrayEquals(liteBytes, targetFile.readBytes())
    }

    // 5. 两条（全部）线路均失败时正确提示，且不会误报为最新版本
    @Test
    fun scenario05_allRoutesFail_returnsFriendlyFailureNotUpToDate() = runBlocking {
        val resolver = UpdateReleaseResolver(
            transport = FakeTransport(
                mapOf(
                    UpdateConstants.GITHUB_RELEASES_API_URL to { throw SocketTimeoutException("timeout") },
                    UpdateConstants.GITHUB_LATEST_MANIFEST_URL to { throw SocketTimeoutException("timeout") },
                    (UpdateConstants.MIRROR_PREFIXES[0] + UpdateConstants.GITHUB_LATEST_MANIFEST_URL) to {
                        throw SocketTimeoutException("timeout")
                    },
                    (UpdateConstants.MIRROR_PREFIXES[1] + UpdateConstants.GITHUB_LATEST_MANIFEST_URL) to {
                        throw SocketTimeoutException("timeout")
                    },
                )
            )
        )
        val checkOutcome = resolver.checkLatestRelease(2L, "1.1.0", UpdateSourcePreference.AUTO)
        assertTrue("Expected Failed, got $checkOutcome", checkOutcome is UpdateCheckOutcome.Failed)
        assertTrue((checkOutcome as UpdateCheckOutcome.Failed).isTimeout)

        val liteBytes = fakeZipApkBytes("all-fail", 4096)
        val manifest = buildDualEditionManifest(liteBytes = liteBytes)
        val asset = manifest.resolveAsset(UpdatePackageVariant.LITE)
        val update = AvailableUpdateInfo(manifest, manifest.releaseUrl, manifest.releaseNotes)
        val sourceMgr = UpdateSourceManager()
        val targetFile = tempFolder.newFile("out_all_fail.apk").apply { delete() }

        val downloader = UpdateApkDownloader(
            transport = FakeDownloadTransport(
                mapOf(
                    asset.downloadUrl to { throw SocketTimeoutException("official fail") },
                    sourceMgr.buildMirrorUrl(asset.downloadUrl, 0) to { throw SocketTimeoutException("m1 fail") },
                    sourceMgr.buildMirrorUrl(asset.downloadUrl, 1) to { throw SocketTimeoutException("m2 fail") },
                )
            ),
            sourceManager = sourceMgr,
            maxRetriesPerRoute = 1,
        )
        try {
            downloader.downloadApk(update, asset, UpdateSourcePreference.AUTO, targetFile) {}
            fail("Expected IOException when all routes fail")
        } catch (e: IOException) {
            assertTrue("Message should mention all routes failed: ${e.message}", e.message!!.contains("所有可用线路均下载失败"))
        }
    }

    // 6. 镜像返回 HTML 错误页面时拒绝安装（并在 AUTO 下切换或全部报错）
    @Test
    fun scenario06_mirrorReturnsHtmlErrorPage_rejectedImmediately() = runBlocking {
        val liteBytes = fakeZipApkBytes("html-guard", 4096)
        val manifest = buildDualEditionManifest(liteBytes = liteBytes)
        val asset = manifest.resolveAsset(UpdatePackageVariant.LITE)
        val update = AvailableUpdateInfo(manifest, manifest.releaseUrl, manifest.releaseNotes)
        val sourceMgr = UpdateSourceManager()
        val htmlBody = "<!DOCTYPE html><html><body>503 Mirror Overloaded</body></html>".toByteArray()
        val targetFile = tempFolder.newFile("out_html_reject.apk").apply { delete() }

        val downloader = UpdateApkDownloader(
            transport = FakeDownloadTransport(
                mapOf(
                    // Test BOTH explicit text/html AND disguised octet-stream HTML without PK\x03\x04 magic!
                    sourceMgr.buildMirrorUrl(asset.downloadUrl, 0) to {
                        ByteStreamResponse(200, "text/html; charset=utf-8", htmlBody)
                    },
                    sourceMgr.buildMirrorUrl(asset.downloadUrl, 1) to {
                        ByteStreamResponse(200, "application/octet-stream", htmlBody)
                    },
                )
            ),
            sourceManager = sourceMgr,
            maxRetriesPerRoute = 1,
        )
        try {
            downloader.downloadApk(update, asset, UpdateSourcePreference.MIRROR, targetFile) {}
            fail("HTML error page must be rejected!")
        } catch (e: IOException) {
            assertFalse("Target APK must not be created from HTML", targetFile.exists())
            assertTrue("Expected HTML/invalid APK rejection, got: ${e.message}", e.message!!.contains("错误页") || e.message!!.contains("APK"))
        }
    }

    // 7. 更新清单 JSON 损坏时正确处理
    @Test
    fun scenario07_corruptedManifestJson_handledGracefully() = runTest {
        val mirrorUrl = UpdateConstants.MIRROR_PREFIXES[0] + UpdateConstants.GITHUB_LATEST_MANIFEST_URL
        val resolver = UpdateReleaseResolver(
            transport = FakeTransport(
                mapOf(
                    mirrorUrl to { "{broken json..." },
                    (UpdateConstants.MIRROR_PREFIXES[1] + UpdateConstants.GITHUB_LATEST_MANIFEST_URL) to { "<html>bad gateway</html>" },
                )
            )
        )
        val outcome = resolver.checkLatestRelease(2L, "1.1.0", UpdateSourcePreference.MIRROR)
        assertTrue("Expected Failed on corrupt manifest, got $outcome", outcome is UpdateCheckOutcome.Failed)
    }

    // 8. 镜像返回过期版本（缓存滞后）时，识别并优先采用官方更新版本
    @Test
    fun scenario08_staleMirrorVersionSupersededByNewerOfficialManifest() = runTest {
        val staleMirrorManifest = buildDualEditionManifest(versionCode = 3L, versionName = "1.2.0")
        val freshOfficialManifest = buildDualEditionManifest(versionCode = 4L, versionName = "1.3.0")
        val mirrorUrl = UpdateConstants.MIRROR_PREFIXES[0] + UpdateConstants.GITHUB_LATEST_MANIFEST_URL
        val officialManifestUrl = "https://github.com/EricBerglin/Lite-Music/releases/download/v1.3.0/update.json"
        val releasesJson = """
            [{
              "tag_name": "v1.3.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/EricBerglin/Lite-Music/releases/tag/v1.3.0",
              "assets": [{ "name": "update.json", "browser_download_url": "$officialManifestUrl" }]
            }]
        """.trimIndent()

        val resolver = testResolver(
            transport = FakeTransport(
                mapOf(
                    mirrorUrl to { json.encodeToString(staleMirrorManifest) },
                    UpdateConstants.GITHUB_RELEASES_API_URL to { releasesJson },
                    officialManifestUrl to { json.encodeToString(freshOfficialManifest) },
                    UpdateConstants.GITHUB_LATEST_MANIFEST_URL to { json.encodeToString(freshOfficialManifest) },
                    (UpdateConstants.MIRROR_PREFIXES[1] + UpdateConstants.GITHUB_LATEST_MANIFEST_URL) to {
                        json.encodeToString(staleMirrorManifest)
                    },
                )
            )
        )

        val outcome = resolver.checkLatestRelease(2L, "1.1.0", UpdateSourcePreference.AUTO)
        assertTrue("Expected UpdateAvailable, got $outcome", outcome is UpdateCheckOutcome.UpdateAvailable)
        val avail = (outcome as UpdateCheckOutcome.UpdateAvailable).update
        assertEquals("Should pick newer v1.3.0 (code 4) over stale mirror v1.2.0 (code 3)", 4L, avail.versionCode)
        assertEquals("1.3.0", avail.versionName)
        assertTrue("Stale mirror lag should be detected", avail.staleMirrorDetected)
    }

    // 9, 10, 11, 12. SHA-256、签名证书（含已安装正式签名一致校验）、包名、低版本严格拒绝
    @Test
    fun scenarios09to12_apkIntegrityVerifierRejectsTamperedHashCertPackageAndDowngrade() {
        val apkFile = tempFolder.newFile("Lite-Music-v1.2.0-arm64-v8a-lite.apk")
        val bytes = fakeZipApkBytes("verified-lite", 4096)
        apkFile.writeBytes(bytes)
        val manifest = buildDualEditionManifest(versionCode = 3L, versionName = "1.2.0", liteBytes = bytes)
        val liteAsset = manifest.resolveAsset(UpdatePackageVariant.LITE)

        val validInspector: (java.io.File) -> InspectedApkInfo = {
            InspectedApkInfo(
                packageName = UpdateConstants.OFFICIAL_PACKAGE_NAME,
                versionCode = 3L,
                versionName = "1.2.0",
                signingCertSha256List = listOf(UpdateConstants.OFFICIAL_CERT_SHA256.uppercase()),
            )
        }

        // Valid baseline passes
        val ok = ApkIntegrityVerifier.verifyApkFileAndMetadata(
            apkFile = apkFile,
            expectedManifest = manifest,
            currentInstalledVersionCode = 2L,
            expectedAsset = liteAsset,
            installedAppCertSha256List = listOf(UpdateConstants.OFFICIAL_CERT_SHA256),
            inspector = validInspector,
        )
        assertTrue("Expected Valid, got $ok", ok is ApkVerificationResult.Valid)

        // 9. SHA-256 mismatch rejected
        val badSha = ApkIntegrityVerifier.verifyApkFileAndMetadata(
            apkFile = apkFile,
            expectedManifest = manifest,
            currentInstalledVersionCode = 2L,
            expectedAsset = liteAsset.copy(sha256 = "0".repeat(64)),
            inspector = validInspector,
        )
        assertTrue(badSha is ApkVerificationResult.Invalid && badSha.reason.contains("SHA-256"))

        // 10a. Official pinned signing cert mismatch rejected
        val badCert = ApkIntegrityVerifier.verifyApkFileAndMetadata(
            apkFile = apkFile,
            expectedManifest = manifest,
            currentInstalledVersionCode = 2L,
            expectedAsset = liteAsset,
            inspector = { validInspector(it).copy(signingCertSha256List = listOf("a".repeat(64))) },
        )
        assertTrue(badCert is ApkVerificationResult.Invalid && badCert.reason.contains("签名证书"))

        // 10b. Live installed app signing cert mismatch rejected
        val mismatchInstalledCert = ApkIntegrityVerifier.verifyApkFileAndMetadata(
            apkFile = apkFile,
            expectedManifest = manifest,
            currentInstalledVersionCode = 2L,
            expectedAsset = liteAsset,
            installedAppCertSha256List = listOf("b".repeat(64)),
            inspector = validInspector,
        )
        assertTrue(mismatchInstalledCert is ApkVerificationResult.Invalid && mismatchInstalledCert.reason.contains("已安装"))

        // 11. Wrong / debug package name rejected
        val badPkg = ApkIntegrityVerifier.verifyApkFileAndMetadata(
            apkFile = apkFile,
            expectedManifest = manifest,
            currentInstalledVersionCode = 2L,
            expectedAsset = liteAsset,
            inspector = { validInspector(it).copy(packageName = "com.bilipure.music.debug") },
        )
        assertTrue(badPkg is ApkVerificationResult.Invalid && badPkg.reason.contains("包名"))

        // 12. Downgrade or equal versionCode rejected
        val downgrade = ApkIntegrityVerifier.verifyApkFileAndMetadata(
            apkFile = apkFile,
            expectedManifest = manifest,
            currentInstalledVersionCode = 3L,
            expectedAsset = liteAsset,
            inspector = validInspector,
        )
        assertTrue(downgrade is ApkVerificationResult.Invalid && downgrade.reason.contains("不高于"))
    }

    // 13. 网络中断后的 HTTP Range (206 + Content-Range) 断点续传 & 200 非续传自动重下
    @Test
    fun scenario13_httpRangeResume206AndNonRange200Fallback() = runBlocking {
        val fullPayload = fakeZipApkBytes("resumable-apk", 40_000)
        val manifest = buildDualEditionManifest(liteBytes = fullPayload)
        val asset = manifest.resolveAsset(UpdatePackageVariant.LITE)
        val update = AvailableUpdateInfo(manifest, manifest.releaseUrl, manifest.releaseNotes)
        val sourceMgr = UpdateSourceManager(initialLastFastestRoute = UpdateRouteKind.OFFICIAL_STATIC)
        val targetFile = tempFolder.newFile("resumed.apk").apply { delete() }

        val callCount = AtomicInteger(0)
        var observedRangeHeader: String? = null
        val transport = FakeDownloadTransport(
            mapOf(
                asset.downloadUrl to { headers ->
                    val n = callCount.incrementAndGet()
                    if (n == 1) {
                        // First call delivers first 10,000 bytes then drops connection mid-stream!
                        TruncatedStreamResponse(200, "application/vnd.android.package-archive", fullPayload, cutoffBytes = 10_000)
                    } else {
                        observedRangeHeader = headers["Range"]
                        assertEquals("bytes=10000-", observedRangeHeader)
                        val remaining = fullPayload.copyOfRange(10_000, fullPayload.size)
                        ByteStreamResponse(
                            httpCode = 206,
                            contentType = "application/vnd.android.package-archive",
                            bytes = remaining,
                            contentRange = "bytes 10000-${fullPayload.size - 1}/${fullPayload.size}",
                        )
                    }
                }
            )
        )

        val downloader = UpdateApkDownloader(transport, sourceMgr, maxRetriesPerRoute = 2)
        val res = downloader.downloadApk(update, asset, UpdateSourcePreference.OFFICIAL, targetFile) {}
        assertEquals("bytes=10000-", observedRangeHeader)
        assertArrayEquals(fullPayload, targetFile.readBytes())
        assertEquals(fullPayload.size - 10_000L, res.bytesDownloadedThisRun)

        // Also verify 200 OK (server ignores Range) cleanly redownloads from byte 0 without duplicating bytes!
        val target2 = tempFolder.newFile("non_range_restart.apk").apply { delete() }
        val count2 = AtomicInteger(0)
        val transport2 = FakeDownloadTransport(
            mapOf(
                asset.downloadUrl to { _ ->
                    if (count2.incrementAndGet() == 1) {
                        TruncatedStreamResponse(200, "application/vnd.android.package-archive", fullPayload, cutoffBytes = 8_000)
                    } else {
                        ByteStreamResponse(200, "application/vnd.android.package-archive", fullPayload)
                    }
                }
            )
        )
        val downloader2 = UpdateApkDownloader(transport2, sourceMgr, maxRetriesPerRoute = 2)
        downloader2.downloadApk(update, asset, UpdateSourcePreference.OFFICIAL, target2) {}
        assertArrayEquals(fullPayload, target2.readBytes())
    }

    // 14. 完整版与轻量版分别下载及校验（严禁混用 SHA-256 与文件大小）
    @Test
    fun scenario14_liteAndFullVariantsDownloadAndVerifyIndependently() = runBlocking {
        val liteBytes = fakeZipApkBytes("lite-edition", 6_000)
        val fullBytes = fakeZipApkBytes("full-edition-with-kazumi", 24_000)
        val manifest = buildDualEditionManifest(liteBytes = liteBytes, fullBytes = fullBytes)
        val liteAsset = manifest.resolveAsset(UpdatePackageVariant.LITE)
        val fullAsset = manifest.resolveAsset(UpdatePackageVariant.FULL)
        assertFalse(liteAsset.sha256.equals(fullAsset.sha256, ignoreCase = true))

        val update = AvailableUpdateInfo(manifest, manifest.releaseUrl, manifest.releaseNotes)
        val sourceMgr = UpdateSourceManager(initialLastFastestRoute = UpdateRouteKind.OFFICIAL_STATIC)
        val transport = FakeDownloadTransport(
            mapOf(
                liteAsset.downloadUrl to { ByteStreamResponse(200, "application/vnd.android.package-archive", liteBytes) },
                fullAsset.downloadUrl to { ByteStreamResponse(200, "application/vnd.android.package-archive", fullBytes) },
            )
        )
        val downloader = UpdateApkDownloader(transport, sourceMgr, maxRetriesPerRoute = 1)
        val liteFile = tempFolder.newFile("lite.apk").apply { delete() }
        val fullFile = tempFolder.newFile("full.apk").apply { delete() }

        downloader.downloadApk(update, liteAsset, UpdateSourcePreference.OFFICIAL, liteFile) {}
        downloader.downloadApk(update, fullAsset, UpdateSourcePreference.OFFICIAL, fullFile) {}

        val validInspector: (java.io.File) -> InspectedApkInfo = {
            InspectedApkInfo(UpdateConstants.OFFICIAL_PACKAGE_NAME, 3L, "1.2.0", listOf(UpdateConstants.OFFICIAL_CERT_SHA256))
        }
        assertTrue(ApkIntegrityVerifier.verifyApkFileAndMetadata(liteFile, manifest, 2L, liteAsset, inspector = validInspector) is ApkVerificationResult.Valid)
        assertTrue(ApkIntegrityVerifier.verifyApkFileAndMetadata(fullFile, manifest, 2L, fullAsset, inspector = validInspector) is ApkVerificationResult.Valid)

        // Cross-checking Lite file against Full asset checksum MUST fail!
        val crossCheck = ApkIntegrityVerifier.verifyApkFileAndMetadata(liteFile, manifest, 2L, fullAsset, inspector = validInspector)
        assertTrue("Lite file must NEVER pass Full asset verification", crossCheck is ApkVerificationResult.Invalid)
    }

    // 15, 16, 18. 自动检查 24 小时限制、忽略当前版本、正式版与测试版隔离
    @Test
    fun scenarios15_16_18_autoCheck24hThrottle_ignoreVersion_andTestBuildIsolation() {
        val now = 1_800_000_000_000L
        // 15. 24-hour throttle & auto-update switch gating
        assertTrue(AppUpdateManager.shouldRunAutoCheck(0L, now))
        assertFalse(AppUpdateManager.shouldRunAutoCheck(now - 23L * 3_600_000L, now))
        assertTrue(AppUpdateManager.shouldRunAutoCheck(now - 24L * 3_600_000L, now))
        assertTrue(AppUpdateManager.shouldRunAutoCheckOnLaunch(autoCheckEnabled = true, lastCheckMs = 0L, nowMs = now))
        assertFalse(AppUpdateManager.shouldRunAutoCheckOnLaunch(autoCheckEnabled = false, lastCheckMs = 0L, nowMs = now))
        assertFalse(AppUpdateManager.shouldRunAutoCheckOnLaunch(autoCheckEnabled = true, lastCheckMs = now - 3_600_000L, nowMs = now))

        // 16. Ignore specific versionCode, auto-resume on newer versionCode
        assertTrue(AppUpdateManager.shouldSuppressAutoPrompt(remoteVersionCode = 3L, ignoredVersionCode = 3L))
        assertFalse(AppUpdateManager.shouldSuppressAutoPrompt(remoteVersionCode = 4L, ignoredVersionCode = 3L))
        assertFalse(AppUpdateManager.shouldSuppressAutoPrompt(remoteVersionCode = 3L, ignoredVersionCode = 0L))

        // 18. Official vs Debug/Optimized isolation
        assertTrue(AppUpdateManager.shouldEnableInAppUpdate(true, "com.bilipure.music"))
        assertFalse(AppUpdateManager.shouldEnableInAppUpdate(false, "com.bilipure.music"))
        assertFalse(AppUpdateManager.shouldEnableInAppUpdate(true, "com.bilipure.music.debug"))
        assertFalse(AppUpdateManager.shouldEnableInAppUpdate(false, "com.bilipure.music.debug"))
    }

    // 17. 用户取消下载立即中止网络流
    @Test
    fun scenario17_userCancelsDownload_stopsTransferCleanly() = runBlocking {
        val bigPayload = fakeZipApkBytes("cancel-test", 200_000)
        val manifest = buildDualEditionManifest(liteBytes = bigPayload)
        val asset = manifest.resolveAsset(UpdatePackageVariant.LITE)
        val update = AvailableUpdateInfo(manifest, manifest.releaseUrl, manifest.releaseNotes)
        val sourceMgr = UpdateSourceManager(initialLastFastestRoute = UpdateRouteKind.OFFICIAL_STATIC)
        val targetFile = tempFolder.newFile("cancelled.apk").apply { delete() }

        val downloader = UpdateApkDownloader(
            transport = FakeDownloadTransport(
                mapOf(asset.downloadUrl to { SlowChunkStreamResponse(bigPayload) })
            ),
            sourceManager = sourceMgr,
            maxRetriesPerRoute = 1,
        )

        val job = async(kotlinx.coroutines.Dispatchers.IO) {
            downloader.downloadApk(update, asset, UpdateSourcePreference.OFFICIAL, targetFile) {}
        }
        delay(60L)
        job.cancel()
        try {
            job.await()
            fail("Expected CancellationException")
        } catch (_: CancellationException) {
            // Expected
        }
        assertFalse("Cancelled download must not produce final target APK", targetFile.exists())
    }

    // 19 & 20. ECDSA P-256 清单数字签名校验 + HTTPS 主机白名单安全校验
    @Test
    fun bonusSecurity_ecdsaManifestSignatureAndHostAllowlist() {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"))
        val kp = kpg.generateKeyPair()
        val pubB64 = Base64.getEncoder().encodeToString(kp.public.encoded)

        val unsigned = buildDualEditionManifest(versionCode = 3L, versionName = "1.2.0").copy(manifestSignature = "")
        val sig = UpdateManifestVerifier.signManifestForTest(unsigned, kp.private)
        val signed = unsigned.copy(manifestSignature = sig)

        assertEquals(ManifestSignatureStatus.VERIFIED, UpdateManifestVerifier.verifyManifestSignature(signed, pubB64))
        assertEquals(ManifestSignatureStatus.INVALID, UpdateManifestVerifier.verifyManifestSignature(unsigned, pubB64))
        // Tamper single byte of sha256 -> signature MUST fail
        val tampered = signed.copy(sha256 = "f".repeat(64))
        assertEquals(ManifestSignatureStatus.INVALID, UpdateManifestVerifier.verifyManifestSignature(tampered, pubB64))

        // Verify the real embedded production public key decodes cleanly and verifies an authentic OpenSSL SHA256withECDSA signature!
        assertTrue(UpdateConstants.MANIFEST_PUBLIC_KEY_SPKI_BASE64.isNotBlank())
        val prodPubKey = java.security.KeyFactory.getInstance("EC").generatePublic(
            java.security.spec.X509EncodedKeySpec(Base64.getDecoder().decode(UpdateConstants.MANIFEST_PUBLIC_KEY_SPKI_BASE64))
        )
        val openSslVerifier = java.security.Signature.getInstance("SHA256withECDSA")
        openSslVerifier.initVerify(prodPubKey)
        openSslVerifier.update("v1\npackageName=com.bilipure.music\n".toByteArray(Charsets.UTF_8))
        val openSslSig = Base64.getDecoder().decode("MEQCIDihGTdGahnQJttgcXoURtyAxs7+AiAEebs1zKmXsPgBAiB5s1FkThjshiVnMlQ/qOcQwSWGbziwhVi1eth5IcgFSQ==")
        assertTrue("Embedded production ECDSA public key must verify OpenSSL signature", openSslVerifier.verify(openSslSig))

        // Host allowlist enforcement
        assertTrue(UpdateManifestVerifier.isAllowedUrl("https://github.com/EricBerglin/Lite-Music/releases/latest/download/update.json"))
        assertTrue(UpdateManifestVerifier.isAllowedUrl("https://cdn.gh-proxy.org/https://github.com/EricBerglin/Lite-Music/releases/latest/download/update.json"))
        assertFalse("Plain HTTP must be rejected", UpdateManifestVerifier.isAllowedUrl("http://github.com/EricBerglin/Lite-Music/releases/latest/download/update.json"))
        assertFalse("Untrusted host must be rejected", UpdateManifestVerifier.isAllowedUrl("https://evil.example.com/update.json"))
        assertFalse("Mirror pointing to foreign repo must be rejected", UpdateManifestVerifier.isAllowedUrl("https://cdn.gh-proxy.org/https://github.com/OtherUser/FakeRepo/releases/download/v1/a.apk"))
    }

    // Legacy Release compatibility (v1.1.0 without update.json)
    @Test
    fun legacyReleaseWithoutUpdateJson_returnsManifestMissing() = runTest {
        val releasesJson = """
            [{
              "tag_name": "v1.1.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/EricBerglin/Lite-Music/releases/tag/v1.1.0",
              "assets": [{ "name": "Lite-Music-v1.1.0-arm64-v8a.apk", "browser_download_url": "https://github.com/EricBerglin/Lite-Music/releases/download/v1.1.0/Lite-Music-v1.1.0-arm64-v8a.apk" }]
            }]
        """.trimIndent()
        val resolver = UpdateReleaseResolver(
            transport = FakeTransport(
                mapOf(
                    UpdateConstants.GITHUB_RELEASES_API_URL to { releasesJson },
                    UpdateConstants.GITHUB_LATEST_MANIFEST_URL to { throw UpdateHttpException(404, "Not Found") },
                    (UpdateConstants.MIRROR_PREFIXES[0] + UpdateConstants.GITHUB_LATEST_MANIFEST_URL) to { throw UpdateHttpException(404, "Not Found") },
                    (UpdateConstants.MIRROR_PREFIXES[1] + UpdateConstants.GITHUB_LATEST_MANIFEST_URL) to { throw UpdateHttpException(404, "Not Found") },
                )
            )
        )
        val outcome = resolver.checkLatestRelease(1L, "1.0.0", UpdateSourcePreference.AUTO)
        assertTrue("Expected ManifestMissing, got $outcome", outcome is UpdateCheckOutcome.ManifestMissing)
    }

    // --- Test Fakes ---

    private class FakeTransport(
        private val routes: Map<String, () -> String>,
    ) : UpdateHttpTransport {
        override suspend fun getString(url: String, headers: Map<String, String>): String {
            val handler = routes[url] ?: throw UpdateHttpException(404, "Unexpected URL in test: $url")
            return handler()
        }
    }

    private class FakeDownloadTransport(
        private val routes: Map<String, (Map<String, String>) -> UpdateStreamResponse>,
    ) : UpdateDownloadTransport {
        override suspend fun openStream(url: String, headers: Map<String, String>): UpdateStreamResponse {
            val handler = routes[url] ?: throw UpdateHttpException(404, "Unexpected download URL: $url")
            return handler(headers)
        }
    }

    private class ByteStreamResponse(
        override val httpCode: Int,
        override val contentType: String,
        bytes: ByteArray,
        override val contentRange: String? = null,
    ) : UpdateStreamResponse {
        override val contentLength: Long = bytes.size.toLong()
        override val inputStream: InputStream = ByteArrayInputStream(bytes)
        override fun close() = inputStream.close()
    }

    private class TruncatedStreamResponse(
        override val httpCode: Int,
        override val contentType: String,
        private val fullBytes: ByteArray,
        private val cutoffBytes: Int,
    ) : UpdateStreamResponse {
        override val contentLength: Long = fullBytes.size.toLong()
        override val contentRange: String? = null
        override val inputStream: InputStream = object : InputStream() {
            private var pos = 0
            override fun read(): Int {
                if (pos >= cutoffBytes) throw IOException("Simulated mid-stream network drop")
                return fullBytes[pos++].toInt() and 0xFF
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (pos >= cutoffBytes) throw IOException("Simulated mid-stream network drop")
                val toRead = minOf(len, cutoffBytes - pos)
                System.arraycopy(fullBytes, pos, b, off, toRead)
                pos += toRead
                return toRead
            }
        }
        override fun close() = Unit
    }

    private class SlowChunkStreamResponse(
        private val bytes: ByteArray,
    ) : UpdateStreamResponse {
        override val httpCode: Int = 200
        override val contentType: String = "application/vnd.android.package-archive"
        override val contentLength: Long = bytes.size.toLong()
        override val contentRange: String? = null
        override val inputStream: InputStream = object : InputStream() {
            private var pos = 0
            override fun read(): Int {
                if (pos >= bytes.size) return -1
                return bytes[pos++].toInt() and 0xFF
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (pos >= bytes.size) return -1
                Thread.sleep(25L)
                val toRead = minOf(len, 1024, bytes.size - pos)
                System.arraycopy(bytes, pos, b, off, toRead)
                pos += toRead
                return toRead
            }
        }
        override fun close() = Unit
    }
}
