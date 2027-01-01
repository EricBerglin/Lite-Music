package com.bilipure.music.ui.screens

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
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
class MikuAuthFlowTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val store = object : TokenStore {
        var saved: JSONObject? = null
        override fun save(value: JSONObject?) { saved = value }
        override fun read() = saved
    }
    private val tokens = 200 to """{"access_token":"a","refresh_token":"r","expires_in":7200}"""
    private val routes = mutableMapOf(
        "/auth/v1/verification" to (200 to """{"verification_id":"vid-1","expires_in":600}"""),
        "/auth/v1/verification/verify" to (200 to """{"verification_token":"proof-token","expires_in":600}"""),
        "/auth/v1/signup" to tokens,
        "/auth/v1/signin" to tokens,
        "/auth/v1/reset" to (200 to "{}"),
    )
    private val calls = mutableListOf<Pair<String, JSONObject>>()
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val req = chain.request()
        val path = req.url.encodedPath
        val buf = okio.Buffer()
        req.body?.writeTo(buf)
        val raw = buf.readUtf8()
        calls += path to JSONObject(raw.ifBlank { "{}" })
        val (status, body) = routes[path] ?: error(path)
        Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(status)
            .message("fixture").body(body.toResponseBody()).build()
    }.build()
    private val api = AccountClient({ store }, "https://fixture.invalid", client)

    private fun failure(block: () -> Unit): String =
        assertThrows(AccountError::class.java) { block() }.reason

    private fun cbError(code: String, desc: String) =
        JSONObject().put("code", code).put("error", code.lowercase())
            .put("error_description", desc).put("requestId", "req-42").toString()

    @Test fun signupSendsDocumentedFields() {
        val id = api.send(" a@example.com ", true)
        api.login(ctx, " a@example.com ", id, " 123456 ", "Miku2026pass")
        assertEquals("ANY", calls[0].second.getString("target"))
        assertEquals("a@example.com", calls[0].second.getString("email"))
        assertEquals("123456", calls[1].second.getString("verification_code"))
        val signup = calls[2].second
        assertEquals("a@example.com", signup.getString("email"))
        assertEquals("proof-token", signup.getString("verification_token"))
        assertEquals("Miku2026pass", signup.getString("password"))
        assertTrue(api.active(ctx))
        assertEquals("", api.reusableVerification("a@example.com", true))
    }

    @Test fun unknownSignupAndCodeLoginErrorsExposeServerCause() {
        routes["/auth/v1/signup"] = 403 to cbError("PERMISSION_DENIED", "registration closed")
        val reg = failure { api.login(ctx, "a@example.com", "vid-1", "123456", "Miku2026pass") }
        assertEquals("注册失败（HTTP 403 · PERMISSION_DENIED：registration closed；请求 ID req-42）", reg)

        routes["/auth/v1/signin"] = 400 to cbError("FAILED_PRECONDITION", "something specific")
        val login = failure { api.login(ctx, "a@example.com", "vid-1", "123456", null) }
        assertTrue(login, login.startsWith("登录失败") && login.contains("something specific"))
    }

    @Test fun unregisteredEmailIsExplainedAndDoesNotStartCooldown() {
        routes["/auth/v1/verification"] = 400 to cbError("FAILED_PRECONDITION", "账号不存在")
        val msg = failure { api.send("new@example.com", false) }
        assertTrue(msg, msg.contains("尚未注册") && msg.contains("FAILED_PRECONDITION"))
        assertEquals(0, api.sendCooldownSeconds())
        routes["/auth/v1/verification"] = 200 to """{"verification_id":"vid-2"}"""
        assertEquals("vid-2", api.send("new@example.com", true))
        assertTrue(api.sendCooldownSeconds() in 1..60)
    }

    @Test fun registeringExistingEmailStopsEarlyAndKeepsCodeForLogin() {
        routes["/auth/v1/verification"] = 200 to """{"verification_id":"vid-3","is_user":true}"""
        assertTrue(failure { api.send("old@example.com", true) }.contains("已注册"))
        assertEquals("", api.reusableVerification("old@example.com", true))
        assertEquals("vid-3", api.reusableVerification("old@example.com", false))
        assertEquals("", api.reusableVerification("other@example.com", false))
    }

    @Test fun rejectedPasswordKeepsVerifiedTokenForRetry() {
        routes["/auth/v1/signup"] = 400 to cbError("INVALID_ARGUMENT", "password is too simple")
        val msg = failure { api.login(ctx, "a@example.com", "vid-1", "123456", "abcd1234") }
        assertTrue(msg, msg.startsWith("新密码不符合要求") && msg.contains("password is too simple"))
        routes["/auth/v1/signup"] = tokens
        api.login(ctx, "a@example.com", "vid-1", "123456", "Miku#2026pass")
        assertEquals(1, calls.count { it.first == "/auth/v1/verification/verify" })
        assertTrue(api.active(ctx))
    }

    @Test fun staleProofIsDiscarded() {
        val id = api.send("a@example.com", true)
        routes["/auth/v1/signup"] = 400 to cbError("INVALID_ARGUMENT", "verification_token expired")
        assertTrue(failure { api.login(ctx, "a@example.com", id, "123456", "Miku2026pass") }.contains("重新获取验证码"))
        assertEquals("", api.reusableVerification("a@example.com", true))
    }

    @Test fun passwordLoginDistinguishesCaptchaFromWrongPassword() {
        routes["/auth/v1/signin"] = 400 to cbError("CAPTCHA_REQUIRED", "captcha needed")
        assertTrue(failure { api.loginWithPassword(ctx, "a@example.com", "whatever") }.contains("图形验证"))
        routes["/auth/v1/signin"] = 400 to cbError("INVALID_USERNAME_OR_PASSWORD", "Username or password incorrect.")
        assertTrue(failure { api.loginWithPassword(ctx, "a@example.com", "whatever") }.startsWith("邮箱或密码错误"))
    }

    @Test fun malformedAndEnvelopeResponsesAreReported() {
        routes["/auth/v1/signin"] = 200 to cbError("USER_BLOCKED", "blocked")
        assertTrue(failure { api.loginWithPassword(ctx, "a@example.com", "pw") }.contains("停用"))
        routes["/auth/v1/signin"] = 200 to """{"access_token":"a"}"""
        assertTrue(failure { api.loginWithPassword(ctx, "a@example.com", "pw") }.contains("refresh_token"))
        routes["/auth/v1/signin"] = 200 to "<html>portal</html>"
        assertTrue(failure { api.loginWithPassword(ctx, "a@example.com", "pw") }.contains("/auth/v1/signin"))
        routes["/auth/v1/signin"] = 502 to "<html>bad gateway</html>"
        assertEquals("认证服务暂不可用，请稍后再试（HTTP 502）", failure { api.loginWithPassword(ctx, "a@example.com", "pw") })
    }

    @Test fun secretsAreRedactedFromServerDetail() {
        routes["/auth/v1/signin"] = 400 to cbError("ODD", "rejected Hunter2Secret")
        assertFalse(failure { api.loginWithPassword(ctx, "a@example.com", "Hunter2Secret") }.contains("Hunter2Secret"))
    }

    @Test fun backendNestedErrorCodeIsShown() {
        api.loginWithPassword(ctx, "a@example.com", "pw")
        routes["/v1/me"] = 503 to """{"error":{"code":"service_unavailable"}}"""
        assertEquals("云端请求 GET /v1/me 失败（HTTP 503 · service_unavailable）", failure { api.load(ctx) })
    }

    @Test fun resetReportsPartialSuccess() {
        routes["/auth/v1/signin"] = 400 to cbError("CAPTCHA_REQUIRED", "x")
        assertTrue(failure { api.resetPassword(ctx, "a@example.com", "vid-1", "123456", "Miku2026pass") }
            .startsWith("密码已重置"))
    }

    @Test fun failuresKeepTheirCause() {
        assertTrue(describeAccountFailure(java.net.SocketTimeoutException("timeout")).contains("超时"))
        assertTrue(describeAccountFailure(java.net.UnknownHostException("host.x")).contains("host.x"))
        assertTrue(describeAccountFailure(IllegalStateException("boom")).contains("boom"))
        val json = runCatching { JSONObject().getString("nickname") }.exceptionOrNull()!!
        assertEquals("服务返回的数据缺少字段 nickname", describeAccountFailure(json))
    }

    @Test fun formValidationExplainsEachProblem() {
        fun check(mode: MikuAuthMode, email: String = "a@example.com", proof: Boolean = true,
                  code: String = "123456", pwd: String = "Miku2026pass", confirm: String = pwd) =
            MikuAuthRules.formError(mode, email, proof, code, pwd, confirm)
        MikuAuthMode.values().forEach { assertNull(check(it)) }
        assertEquals("请输入邮箱地址", check(MikuAuthMode.PASSWORD_LOGIN, email = ""))
        assertNotNull(MikuAuthRules.emailError("a+b@example.com"))
        assertNull(check(MikuAuthMode.PASSWORD_LOGIN, pwd = "x"))
        assertEquals("请先点击“获取验证码”", check(MikuAuthMode.REGISTER, proof = false))
        assertEquals("验证码应为 6 位数字", check(MikuAuthMode.CODE_LOGIN, code = "123"))
        assertNotNull(check(MikuAuthMode.REGISTER, pwd = "abc123"))
        assertNotNull(check(MikuAuthMode.REGISTER, pwd = "12345678"))
        assertNotNull(check(MikuAuthMode.REGISTER, pwd = "abc 12345"))
        assertEquals("两次输入的新密码不一致", check(MikuAuthMode.FORGOT_PASSWORD, confirm = "other1234"))
    }
}
