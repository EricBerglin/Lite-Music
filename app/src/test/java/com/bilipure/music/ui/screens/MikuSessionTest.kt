package com.bilipure.music.ui.screens

import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MikuSessionTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val store = object : TokenStore {
        var saved: JSONObject? = null
        override fun save(value: JSONObject?) { saved = value }
        override fun read() = saved
    }
    private val paths = mutableListOf<String>()
    private val requestBodies = mutableListOf<String>()
    private var refreshStatus = 200
    private var signinStatus = 200
    private var signinBody = """{"access_token":"old","refresh_token":"r","expires_in":7200}"""
    private var resetStatus = 200
    private var resetBody = "{}"
    private var storedHeartbeatTracks = """[]"""
    private var storedRecConfig = """null"""
    private var storedNickname = "Test"
    private var storedAvatar = ""
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val req = chain.request()
        val path = req.url.encodedPath
        paths.add(path)
        val buf = okio.Buffer()
        req.body?.writeTo(buf)
        val rawReqBody = buf.readUtf8()
        requestBodies.add(rawReqBody)
        var status = 200
        val body = when (path) {
            "/auth/v1/verification" -> """{"verification_id":"test"}"""
            "/auth/v1/verification/verify" -> """{"verification_token":"proof"}"""
            "/auth/v1/signin" -> {
                status = signinStatus
                signinBody
            }
            "/auth/v1/reset" -> {
                status = resetStatus
                resetBody
            }
            "/auth/v1/signup" -> """{"access_token":"old","refresh_token":"r","expires_in":7200}"""
            "/auth/v1/token" -> {
                status = refreshStatus
                """{"access_token":"new","refresh_token":"rotated","expires_in":7200}"""
            }
            "/v1/me" -> {
                if (req.header("Authorization") == "Bearer old") status = 401
                if (req.method == "PUT") {
                    val obj = JSONObject(rawReqBody)
                    storedNickname = obj.getString("nickname")
                    storedAvatar = obj.optString("avatar_path", "")
                }
                JSONObject()
                    .put("id", "profile")
                    .put("mid", 999999L)
                    .put("nickname", storedNickname)
                    .put("avatar_path", storedAvatar)
                    .toString()
            }
            "/v1/favorites" -> """{"items":[]}"""
            "/v1/playlists" -> {
                if (req.method == "PUT") {
                    storedHeartbeatTracks = JSONObject(rawReqBody).getJSONArray("tracks").toString()
                    """{"ok":true,"name":"心动歌单","count":1,"updated_at":"2026-12-30T04:25:00Z"}"""
                } else {
                    """{"name":"心动歌单","updated_at":"2026-12-30T04:25:00Z","tracks":$storedHeartbeatTracks}"""
                }
            }
            "/v1/recommendation-config" -> {
                if (req.method == "PUT") {
                    storedRecConfig = JSONObject(rawReqBody).getJSONObject("config").toString()
                    """{"ok":true,"updated_at":"2026-12-30T09:10:00Z"}"""
                } else {
                    """{"config":$storedRecConfig,"updated_at":"2026-12-30T09:10:00Z"}"""
                }
            }
            "/auth/v1/user/signout" -> "{}"
            else -> error(path)
        }
        Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(status)
            .message("fixture").body(body.toResponseBody()).build()
    }.build()
    private fun api() = AccountClient({store},"https://fixture.invalid",client)
    @Test fun signupRestoreAndRotate() {
        val api = api()
        api.login(ctx,"a@example.invalid",api.send("a@example.invalid",true),"000000","test")
        assertTrue(paths.contains("/auth/v1/signup"))
        val restored = api()
        assertEquals("profile",restored.load(ctx).id)
        restored.load(ctx)
        assertEquals(1,paths.count { it == "/auth/v1/token" })
        assertEquals("rotated",store.read()?.getString("refresh_token"))
        assertTrue(restored.logout(ctx))
        assertFalse(restored.active(ctx))
    }
    @Test fun loginCannotFallBackToRegistration() {
        val api = api()
        api.login(ctx,"b@example.invalid",api.send("b@example.invalid",false),"000000",null)
        refreshStatus = 401
        assertThrows(AccountError::class.java) { api.load(ctx) }
        assertTrue(paths.contains("/auth/v1/signin"))
        assertFalse(paths.contains("/auth/v1/signup"))
        assertFalse(api.active(ctx))
    }
    @Test fun passwordLoginUsesUsernameFieldAndRestoresSession() {
        val api = api()
        api.loginWithPassword(ctx, "c@example.invalid", "Secret#1234")
        assertTrue(paths.contains("/auth/v1/signin"))
        assertFalse(paths.contains("/auth/v1/signup"))
        val sent = JSONObject(requestBodies.last())
        assertEquals("c@example.invalid", sent.getString("username"))
        assertEquals("Secret#1234", sent.getString("password"))
        assertEquals("profile", api.load(ctx).id)
    }
    @Test fun passwordLoginMapsPasswordNotSetAndNeverAutoRegisters() {
        val api = api()
        signinStatus = 400
        signinBody = """{"code":"PASSWORD_NOT_SET","error":"password_not_set"}"""
        val err = assertThrows(AccountError::class.java) {
            api.loginWithPassword(ctx, "nopwd@example.invalid", "Secret#1234")
        }
        assertEquals("该账号尚未设置密码，请改用邮箱验证码登录（HTTP 400 · PASSWORD_NOT_SET）", err.reason)
        assertFalse(paths.contains("/auth/v1/signup"))
        assertFalse(api.active(ctx))
    }
    @Test fun resetPasswordVerifiesOtpCallsResetWithNewPasswordAndSignsIn() {
        val api = api()
        val proof = api.send("d@example.invalid", false)
        api.resetPassword(ctx, "d@example.invalid", proof, "654321", "NewSecret#9876")
        assertTrue(paths.contains("/auth/v1/reset"))
        assertTrue(paths.contains("/auth/v1/signin"))
        assertFalse(paths.contains("/auth/v1/signup"))
        val resetIdx = paths.indexOf("/auth/v1/reset")
        val resetPayload = JSONObject(requestBodies[resetIdx])
        assertEquals("d@example.invalid", resetPayload.getString("email"))
        assertEquals("NewSecret#9876", resetPayload.getString("new_password"))
        assertEquals("proof", resetPayload.getString("verification_token"))
        assertEquals("profile", api.load(ctx).id)
    }
    @Test fun resetPasswordMapsWeakPasswordAndNeverAutoRegisters() {
        val api = api()
        resetStatus = 400
        resetBody = """{"code":"WEAK_PASSWORD","error":"weak_password"}"""
        val err = assertThrows(AccountError::class.java) {
            api.resetPassword(ctx, "d@example.invalid", "vid", "123456", "123")
        }
        assertTrue(err.reason, err.reason.startsWith("新密码不符合要求"))
        assertTrue(err.reason, err.reason.contains("HTTP 400 · WEAK_PASSWORD"))
        assertFalse(paths.contains("/auth/v1/signup"))
        assertFalse(api.active(ctx))
    }
    @Test fun cachedSnapshotPersistsAcrossClientRestartsAndClearsOnLogout() {
        val api = api()
        api.loginWithPassword(ctx, "cache@example.invalid", "Secret#1234")
        val loaded = api.load(ctx)
        assertEquals("profile", loaded.id)
        val countBeforeRestart = paths.size

        val restarted = api()
        val cached = restarted.cachedSnapshot(ctx)
        assertNotNull(cached)
        assertEquals("profile", cached?.id)
        assertEquals("Test", cached?.nickname)
        assertEquals(countBeforeRestart, paths.size)

        restarted.logout(ctx)
        assertNull(restarted.cachedSnapshot(ctx))
        assertNull(restarted.peekCachedSnapshot())
    }
    @Test fun syncHeartbeatPlaylistPersistsLocallyAndAcrossRestarts() {
        val api = api()
        api.loginWithPassword(ctx, "hb@example.invalid", "Secret#1234")
        api.load(ctx)
        val sample = listOf(
            CloudTrack("bilibili", "BV1Xupu6qEE8:42530636251", "再会", "Ayase", "https://i0.hdslb.com/a.jpg", 240),
            CloudTrack("bilibili", "BV1Xupu6qEE8:42530636251", "再会", "Ayase", "https://i0.hdslb.com/a.jpg", 240),
        )
        val updated = api.syncHeartbeatPlaylist(ctx, sample)
        assertEquals(1, updated.heartbeatTracks.size)
        assertEquals("再会", updated.heartbeatTracks[0].title)
        assertEquals("2026-12-30T04:25:00Z", updated.heartbeatUpdatedAt)

        val countAfterSync = paths.size
        val restarted = api()
        val cached = restarted.cachedSnapshot(ctx)
        assertNotNull(cached)
        assertEquals(1, cached!!.heartbeatTracks.size)
        assertEquals("BV1Xupu6qEE8:42530636251", cached.heartbeatTracks[0].trackId)
        assertEquals("再会", cached.heartbeatTracks[0].title)
        assertEquals(countAfterSync, paths.size)
    }
    @Test fun updateProfilePersistsNicknameAvatarAndImmutableMid() {
        val api = api()
        api.loginWithPassword(ctx, "profile@example.invalid", "Secret#1234")
        val initial = api.load(ctx)
        assertEquals(999999L, initial.mid)
        assertEquals("999999", initial.displayMid)

        val updated = api.updateProfile(ctx, "Eric", "preset:sakura")
        assertEquals("Eric", updated.nickname)
        assertEquals("preset:sakura", updated.avatarPath)
        assertEquals(999999L, updated.mid)

        val countAfterUpdate = paths.size
        val restarted = api()
        val cached = restarted.cachedSnapshot(ctx)
        assertNotNull(cached)
        assertEquals("Eric", cached!!.nickname)
        assertEquals("preset:sakura", cached.avatarPath)
        assertEquals(999999L, cached.mid)
        assertEquals(countAfterUpdate, paths.size)
    }
    @Test fun avatarCropProducesValidDataUriForCenterAndZoomedPan() {
        val bmp = android.graphics.Bitmap.createBitmap(600, 400, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.MAGENTA)
        try {
            val uri1 = cropBitmapToAvatarDataUri(bmp, cropSidePx = 300f, scale = 1f, offsetX = 0f, offsetY = 0f)
            assertTrue(uri1.startsWith("data:image/jpeg;base64,"))
            assertTrue(uri1.length <= 48064)

            val uri2 = cropBitmapToAvatarDataUri(bmp, cropSidePx = 300f, scale = 2.5f, offsetX = 120f, offsetY = -80f)
            assertTrue(uri2.startsWith("data:image/jpeg;base64,"))
            assertTrue(uri2.length <= 48064)
        } finally {
            bmp.recycle()
        }
    }
    @Test fun syncRecommendationConfigPersistsLocallyAndAcrossRestarts() {
        val api = api()
        api.loginWithPassword(ctx, "algo@example.invalid", "Secret#1234")
        api.load(ctx)
        val rawCfg = """{"schemaVersion":2,"activeProfileId":"preset_acg_world","profiles":[{"id":"preset_acg_world","name":"二次元番剧"}]}"""
        val updated = api.syncRecommendationConfig(ctx, rawCfg)
        assertTrue(updated.hasCloudRecommendationConfig)
        assertEquals(1, updated.cloudAlgorithmProfileCount)
        assertEquals("2026-12-30T09:10:00Z", updated.recommendationUpdatedAt)

        val countAfterSync = paths.size
        val restarted = api()
        val cached = restarted.cachedSnapshot(ctx)
        assertNotNull(cached)
        assertTrue(cached!!.hasCloudRecommendationConfig)
        assertEquals(1, cached.cloudAlgorithmProfileCount)
        assertEquals(countAfterSync, paths.size)
    }
}
