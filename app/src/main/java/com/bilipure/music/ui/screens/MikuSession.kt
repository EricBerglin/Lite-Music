package com.bilipure.music.ui.screens

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.bilipure.music.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val ENV = "mikumiku-test-d8gry3ixr966c42c1"
private const val AUTH = "https://$ENV.api.tcloudbasegateway.com/auth/v1"
internal class AccountError(val reason: String) : Exception(reason)
private class Status(
    val code: Int,
    val errorCode: String = "",
    val description: String = "",
    val requestId: String = "",
) : Exception() {
    /** Real server-side cause, appended to every user-facing message. */
    fun detail(includeDescription: Boolean = true, includeRequestId: Boolean = false): String {
        val head = listOf("HTTP $code", errorCode).filter { it.isNotBlank() }.joinToString(" · ")
        val sb = StringBuilder(head)
        if (includeDescription && description.isNotBlank()) sb.append("：").append(description)
        if (includeRequestId && requestId.isNotBlank()) sb.append("；请求 ID ").append(requestId)
        return "（$sb）"
    }
}

private fun JSONObject.text(key: String): String {
    val v = opt(key)
    return if (v == null || v == JSONObject.NULL || v is JSONObject || v is org.json.JSONArray) "" else v.toString().trim()
}

private val JWT_LIKE = Regex("eyJ[A-Za-z0-9_-]{8,}(\\.[A-Za-z0-9_-]*){1,2}")

private fun sanitizeDetail(raw: String, secrets: List<String> = emptyList()): String {
    var out = raw.replace(JWT_LIKE, "***")
    for (s in secrets) if (s.length >= 4) out = out.replace(s, "***")
    out = out.replace(Regex("\\s+"), " ").trim()
    return if (out.length > 180) out.take(180) + "…" else out
}

private fun parseStatus(code: Int, raw: String, headerRequestId: String?, sent: JSONObject?): Status {
    val obj = runCatching { JSONObject(raw) }.getOrNull()
    if (obj == null) {
        val plain = if (raw.trimStart().startsWith("<")) "" else sanitizeDetail(raw, secretsOf(sent))
        return Status(code, "", plain, headerRequestId.orEmpty())
    }
    val nested = obj.optJSONObject("error")
    val errCode = obj.text("code")
        .ifBlank { nested?.text("code").orEmpty() }
        .ifBlank { obj.text("error") }
        .ifBlank { obj.text("error_code") }
    val desc = obj.text("error_description")
        .ifBlank { nested?.text("message").orEmpty() }
        .ifBlank { obj.text("message") }
        .ifBlank { obj.text("msg") }
    val rid = obj.text("requestId").ifBlank { obj.text("request_id") }.ifBlank { headerRequestId.orEmpty() }
    return Status(code, sanitizeDetail(errCode), sanitizeDetail(desc, secretsOf(sent)), sanitizeDetail(rid))
}

private fun secretsOf(sent: JSONObject?): List<String> =
    listOf("password", "new_password", "verification_token", "verification_id", "refresh_token")
        .mapNotNull { (sent?.opt(it) as? String) }

/** Maps any failure from an account task to a message that keeps the underlying cause. */
internal fun describeAccountFailure(e: Throwable): String = when (e) {
    is AccountError -> e.reason
    is java.net.UnknownHostException -> "无法解析服务器地址，请检查网络或 DNS 后重试" + causeSuffix(e)
    is java.io.InterruptedIOException -> "请求超时，请检查网络后重试" + causeSuffix(e)
    is javax.net.ssl.SSLException -> "安全连接（TLS）建立失败，请检查系统时间或网络代理" + causeSuffix(e)
    is java.net.ConnectException, is java.net.NoRouteToHostException -> "无法连接服务器，请检查网络后重试" + causeSuffix(e)
    is IOException -> "连接中断，请检查网络后刷新确认" + causeSuffix(e)
    is org.json.JSONException -> {
        // org.json may embed the whole payload (including tokens) in its message.
        val field = Regex("No value for ([A-Za-z0-9_]+)|JSONObject\\[\"([A-Za-z0-9_]+)\"\\]")
            .find(e.message.orEmpty())?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }
        if (field != null) "服务返回的数据缺少字段 $field" else "服务返回的数据格式异常"
    }
    is java.security.GeneralSecurityException, is java.security.ProviderException ->
        "本机安全存储（Keystore）异常，请重试" + causeSuffix(e)
    else -> "操作失败（${e.javaClass.simpleName.ifBlank { "Exception" }}）" + causeSuffix(e)
}

private fun causeSuffix(e: Throwable): String {
    val msg = sanitizeDetail(e.message.orEmpty())
    return if (msg.isBlank()) "" else "（$msg）"
}

internal enum class MikuAuthMode { PASSWORD_LOGIN, CODE_LOGIN, REGISTER, FORGOT_PASSWORD }

/** Client-side checks for the auth form. Each function returns null when valid, or the reason to show. */
internal object MikuAuthRules {
    // Same pattern the CloudBase gateway enforces on SendVerificationCodeRequest.Email.
    private val EMAIL = Regex("[.0-9A-Za-z_-]{1,40}@[.0-9A-Za-z_-]{1,40}\\.[A-Za-z]{1,10}")
    private val CODE = Regex("[0-9]{6}")
    const val PASSWORD_HINT = "密码 8～32 位，需含字母和数字；建议同时包含大小写字母、数字和符号，且以字母或数字开头"

    fun emailError(email: String): String? {
        val e = email.trim()
        return when {
            e.isEmpty() -> "请输入邮箱地址"
            !EMAIL.matches(e) -> "邮箱格式不受支持：@ 前后各不超过 40 位，仅支持英文字母、数字和 . _ -"
            else -> null
        }
    }

    fun newPasswordError(password: String): String? = when {
        password.isBlank() -> "请设置密码"
        password.length < 8 || password.length > 32 -> "密码长度需为 8～32 位（当前 ${password.length} 位）"
        password.any { it !in '!'..'~' } -> "密码只能使用英文字母、数字和英文符号，不能包含空格或中文"
        password.none { it in 'a'..'z' || it in 'A'..'Z' } || password.none { it in '0'..'9' } ->
            "密码需同时包含字母和数字"
        else -> null
    }

    fun formError(
        mode: MikuAuthMode,
        email: String,
        proofReady: Boolean,
        code: String,
        password: String,
        confirmPassword: String,
    ): String? {
        emailError(email)?.let { return it }
        if (mode == MikuAuthMode.PASSWORD_LOGIN) {
            return when {
                password.isEmpty() -> "请输入登录密码"
                email.trim().length > 48 -> "邮箱超过 48 位，无法使用密码登录，请改用验证码登录"
                else -> null
            }
        }
        if (!proofReady) return "请先点击“获取验证码”"
        if (code.isBlank()) return "请输入邮箱验证码"
        if (!CODE.matches(code.trim())) return "验证码应为 6 位数字"
        if (mode == MikuAuthMode.CODE_LOGIN) return null
        newPasswordError(password)?.let { return it }
        if (mode == MikuAuthMode.FORGOT_PASSWORD) {
            if (confirmPassword.isEmpty()) return "请再次输入新密码"
            if (password != confirmPassword) return "两次输入的新密码不一致"
        }
        return null
    }
}
internal data class Favorite(val type: String, val source: String, val id: String)
internal data class CloudTrack(
    val source: String,
    val trackId: String,
    val title: String = "",
    val artist: String = "",
    val coverUrl: String = "",
    val durationSec: Int = 0,
) {
    fun toLocalTrack(): com.bilipure.music.domain.model.Track? {
        if (source != "bilibili") return null
        val parts = trackId.split(":", limit = 2)
        val bvid = parts[0].trim()
        if (!bvid.startsWith("BV")) return null
        val cid = parts.getOrNull(1)?.toLongOrNull() ?: 0L
        return com.bilipure.music.domain.model.Track(
            bvid = bvid,
            cid = cid,
            title = title.ifBlank { bvid },
            artist = artist,
            coverUrl = coverUrl,
            durationSec = durationSec.coerceAtLeast(0),
            addedAt = System.currentTimeMillis(),
        )
    }
}
internal fun com.bilipure.music.domain.model.Track.toCloudTrack(): CloudTrack? {
    val cleanBv = bvid.trim()
    if (!cleanBv.startsWith("BV")) return null
    val tid = if (cid > 0L) "$cleanBv:$cid" else cleanBv
    return CloudTrack(
        source = "bilibili",
        trackId = tid,
        title = title.take(200),
        artist = artist.take(100),
        coverUrl = coverUrl.take(500),
        durationSec = durationSec.coerceIn(0, 86400),
    )
}
internal data class Snapshot(
    val nickname: String,
    val id: String,
    val favorites: List<Favorite>,
    val heartbeatTracks: List<CloudTrack> = emptyList(),
    val heartbeatUpdatedAt: String = "",
    val mid: Long = 0L,
    val avatarPath: String = "",
    val recommendationConfigJson: String = "",
    val recommendationUpdatedAt: String = "",
) {
    val displayMid: String
        get() = if (mid > 0L) mid.toString() else if (id.length > 10) id.take(8) + "…" else id

    val hasCloudRecommendationConfig: Boolean
        get() = recommendationConfigJson.isNotBlank()

    val cloudAlgorithmProfileCount: Int
        get() = runCatching {
            if (recommendationConfigJson.isBlank()) 0
            else JSONObject(recommendationConfigJson).optJSONArray("profiles")?.length() ?: 0
        }.getOrDefault(0)
}

internal interface TokenStore {
    fun read(): JSONObject?
    fun save(value: JSONObject?)
}
private class Vault(context: Context) : TokenStore {
    private val file = AtomicFile(context.noBackupFilesDir.resolve("miku-session"))
    private fun key(): SecretKey {
        val alias = "miku-account-v1"
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return store.getKey(alias, null) as? SecretKey ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build())
            generateKey()
        }
    }
    override fun read(): JSONObject? {
        if (!file.baseFile.exists()) return null
        val raw = file.readFully()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
        return JSONObject(String(cipher.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8))
    }
    override fun save(value: JSONObject?) {
        if (value == null) { file.delete(); return }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val bytes = cipher.iv + cipher.doFinal(value.toString().toByteArray())
        val out = file.startWrite()
        try { out.write(bytes); file.finishWrite(out) }
        catch (e: IOException) { file.failWrite(out); throw e }
    }
}

// All entry points run on IO. Serialize account changes and token rotation across screens.
internal val MikuSession by lazy { AccountClient() }

internal class AccountClient(
    private val vaultFor: (Context) -> TokenStore = { Vault(it) },
    private val base: String = BuildConfig.MIKU_ACCOUNT_URL,
    private val http: OkHttpClient = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).callTimeout(15, TimeUnit.SECONDS).build(),
) {
    @Volatile private var nextSend = 0L
    private class SentCode(val email: String, val id: String, val existingUser: Boolean, val expires: Long)
    private class VerifiedCode(val id: String, val code: String, val token: String, val expires: Long)
    @Volatile private var sentCode: SentCode? = null
    private var verifiedCode: VerifiedCode? = null
    @Volatile private var memorySnapshot: Snapshot? = null
    private val _snapshotFlow = MutableStateFlow<Snapshot?>(null)
    val snapshotFlow: StateFlow<Snapshot?> = _snapshotFlow.asStateFlow()
    private val autoSyncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var algoAutoSyncJob: Job? = null
    @Volatile private var heartbeatAutoSyncJob: Job? = null

    private fun snapshotFile(ctx: Context) = ctx.noBackupFilesDir.resolve("miku-snapshot.json")

    private fun clearSnapshot(ctx: Context) {
        memorySnapshot = null
        _snapshotFlow.value = null
        runCatching { snapshotFile(ctx).delete() }
    }

    private fun saveSnapshot(ctx: Context, snapshot: Snapshot) {
        memorySnapshot = snapshot
        _snapshotFlow.value = snapshot
        runCatching {
            val items = org.json.JSONArray()
            for (fav in snapshot.favorites) {
                items.put(
                    JSONObject()
                        .put("media_type", fav.type)
                        .put("source", fav.source)
                        .put("item_id", fav.id)
                )
            }
            val hbItems = org.json.JSONArray()
            for (t in snapshot.heartbeatTracks) {
                hbItems.put(
                    JSONObject()
                        .put("source", t.source)
                        .put("track_id", t.trackId)
                        .put("title", t.title)
                        .put("artist", t.artist)
                        .put("cover_url", t.coverUrl)
                        .put("duration_sec", t.durationSec)
                )
            }
            val payload = JSONObject()
                .put("nickname", snapshot.nickname)
                .put("id", snapshot.id)
                .put("mid", snapshot.mid)
                .put("avatar_path", snapshot.avatarPath)
                .put("items", items)
                .put("heartbeat_tracks", hbItems)
                .put("heartbeat_updated_at", snapshot.heartbeatUpdatedAt)
                .put("recommendation_config_json", snapshot.recommendationConfigJson)
                .put("recommendation_updated_at", snapshot.recommendationUpdatedAt)
                .toString()
                .toByteArray(Charsets.UTF_8)
            val target = snapshotFile(ctx)
            target.parentFile?.mkdirs()
            val tmp = ctx.noBackupFilesDir.resolve("miku-snapshot.json.tmp")
            tmp.writeBytes(payload)
            try {
                java.nio.file.Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: Exception) {
                target.writeBytes(payload)
                tmp.delete()
            }
        }
    }

    fun peekCachedSnapshot(): Snapshot? = memorySnapshot

    @Synchronized fun cachedSnapshot(ctx: Context): Snapshot? {
        if (!active(ctx)) {
            clearSnapshot(ctx)
            return null
        }
        memorySnapshot?.let { return it }
        val file = snapshotFile(ctx)
        if (!file.exists()) return null
        val loaded = runCatching {
            val obj = JSONObject(String(file.readBytes(), Charsets.UTF_8))
            val rows = obj.optJSONArray("items") ?: org.json.JSONArray()
            val hbRows = obj.optJSONArray("heartbeat_tracks") ?: org.json.JSONArray()
            Snapshot(
                nickname = obj.getString("nickname"),
                id = obj.getString("id"),
                favorites = List(rows.length()) { i ->
                    val row = rows.getJSONObject(i)
                    Favorite(row.getString("media_type"), row.getString("source"), row.getString("item_id"))
                },
                heartbeatTracks = List(hbRows.length()) { i ->
                    val row = hbRows.getJSONObject(i)
                    CloudTrack(
                        source = row.getString("source"),
                        trackId = row.getString("track_id"),
                        title = row.optString("title", ""),
                        artist = row.optString("artist", ""),
                        coverUrl = row.optString("cover_url", ""),
                        durationSec = row.optInt("duration_sec", 0),
                    )
                },
                heartbeatUpdatedAt = obj.optString("heartbeat_updated_at", ""),
                mid = obj.optLong("mid", 0L),
                avatarPath = obj.optString("avatar_path", ""),
                recommendationConfigJson = obj.optString("recommendation_config_json", ""),
                recommendationUpdatedAt = obj.optString("recommendation_updated_at", ""),
            )
        }.getOrNull()
        if (loaded == null) clearSnapshot(ctx) else {
            memorySnapshot = loaded
            _snapshotFlow.value = loaded
        }
        return loaded
    }

    private fun request(url: String, method: String, body: JSONObject?, token: String? = null): JSONObject {
        require(url.startsWith("https://"))
        val req = Request.Builder().url(url).method(method,
            body?.toString()?.toRequestBody("application/json".toMediaType()))
        if (token != null) req.header("Authorization", "Bearer $token")
        http.newCall(req.build()).execute().use {
            val raw = it.body?.string().orEmpty()
            val rid = it.header("X-Request-Id")
            if (!it.isSuccessful) throw parseStatus(it.code, raw, rid, body)
            val obj = try {
                JSONObject(raw.ifBlank { "{}" })
            } catch (_: org.json.JSONException) {
                throw AccountError("服务返回了无法解析的内容（HTTP ${it.code} · ${it.request.url.encodedPath}）")
            }
            // Some gateways report failures inside a 2xx envelope.
            if (url.startsWith(AUTH) && (obj.text("error").isNotEmpty() || obj.text("error_description").isNotEmpty()) &&
                listOf("access_token", "verification_id", "verification_token").none { k -> obj.has(k) }
            ) throw parseStatus(it.code, raw, rid, body)
            return obj
        }
    }
    private fun auth(path: String, data: JSONObject) = try {
        request("$AUTH/$path", "POST", data)
    } catch (e: Status) {
        throw AccountError(authErrorMessage(path, data, e))
    }

    private fun authErrorMessage(path: String, data: JSONObject, e: Status): String {
        val c = e.errorCode.uppercase()
        val d = e.description.lowercase()
        val settingPassword = path == "signup" || path == "reset"
        val passwordLogin = path == "signin" && data.has("username")
        val stage = when (path) {
            "verification" -> "发送验证码失败"
            "verification/verify" -> "校验验证码失败"
            "signup" -> "注册失败"
            "reset" -> "重置密码失败"
            else -> "登录失败"
        }
        fun has(vararg words: String) = words.any { d.contains(it) }
        val known: String? = when {
            e.code == 429 || c == "RESOURCE_EXHAUSTED" || c == "RATE_LIMITED" -> "请求频繁，请稍后再试"
            c.startsWith("CAPTCHA") -> "操作过于频繁，认证服务要求图形验证，请稍后再试"
            c == "LOGIN_TYPE_DISABLED" || c == "UNIMPLEMENTED" || has("disabled by admin") ->
                "该登录/注册方式未在云开发控制台开启"
            e.code >= 500 -> "认证服务暂不可用，请稍后再试"
            c == "PASSWORD_NOT_SET" -> "该账号尚未设置密码，请改用邮箱验证码登录"
            c == "WEAK_PASSWORD" || c == "PASSWORD_TOO_WEAK" ||
                (settingPassword && !isStaleProof(e) && (c == "INVALID_PASSWORD" || has("password", "密码"))) ->
                "新密码不符合要求。${MikuAuthRules.PASSWORD_HINT}"
            c == "USER_BLOCKED" -> "该账号已被停用"
            c == "USER_PENDING" -> "该账号尚未激活"
            c == "INVALID_STATUS" || c == "MAX_ATTEMPTS_EXCEEDED" -> "尝试次数过多，账号暂时被锁定，请稍后再试"
            c == "INVALID_USERNAME_OR_PASSWORD" || (passwordLogin && c == "INVALID_PASSWORD") ->
                "邮箱或密码错误，请检查后重试"
            c == "NOT_FOUND" || c == "USER_NOT_FOUND" ||
                (path != "signup" && has("账号不存在", "用户不存在", "user not found", "not exist", "does not exist")) ->
                "该邮箱尚未注册，请先切换到“新用户注册”"
            path == "signup" && (c.endsWith("ALREADY_EXISTS") || e.code == 409 ||
                has("already exist", "already registered", "已存在", "已注册", "已被注册")) ->
                "该邮箱已注册，请直接登录"
            c == "INVALID_EMAIL" || has("request.email") -> "邮箱格式不受支持，请检查后重试"
            has("request.username") -> "该邮箱无法用于密码登录（需不超过 48 位），请改用验证码登录"
            path == "verification/verify" || c == "INVALID_VERIFICATION_CODE" -> "验证码错误或已过期，请检查或重新获取"
            path != "verification" && !passwordLogin && isStaleProof(e) -> "验证已失效，请重新获取验证码"
            else -> null
        }
        return if (known != null) known + e.detail() else stage + e.detail(includeRequestId = true)
    }

    private fun isStaleProof(e: Status): Boolean {
        val d = e.description.lowercase()
        return e.errorCode.uppercase() in setOf("UNAUTHENTICATED", "INVALID_GRANT") ||
            listOf("verification_token", "verification token", "jwt", "token expired", "token is expired", "验证码")
                .any { d.contains(it) }
    }

    private fun requireField(obj: JSONObject, field: String): String =
        obj.text(field).ifBlank { throw AccountError("认证服务返回的数据缺少字段 $field") }

    private fun ttlMillis(obj: JSONObject): Long = obj.optLong("expires_in", 600L).coerceIn(30L, 3600L) * 1000L

    /** Non-blocking so the UI can read it on the main thread. */
    fun sendCooldownSeconds(): Int {
        val left = nextSend - System.currentTimeMillis()
        return if (left <= 0) 0 else ((left + 999) / 1000).toInt()
    }

    /** A still-valid verification id for this email, e.g. after switching tabs or reopening the dialog. */
    fun reusableVerification(email: String, register: Boolean): String {
        val s = sentCode ?: return ""
        if (s.expires <= System.currentTimeMillis() || !s.email.equals(email.trim(), ignoreCase = true)) return ""
        return if (s.existingUser != register) s.id else ""
    }

    @Synchronized fun send(email: String, register: Boolean): String {
        val wait = sendCooldownSeconds()
        if (wait > 0) throw AccountError("请等待 $wait 秒后再获取验证码")
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank()) throw AccountError("请输入邮箱地址")
        val data = JSONObject().put("email", cleanEmail).put("target", if (register) "ANY" else "USER")
        val res = try {
            request("$AUTH/verification", "POST", data)
        } catch (e: Status) {
            // Only start the cooldown when the server actually limited us; other failures may retry at once.
            if (e.code == 429 || e.errorCode.equals("RESOURCE_EXHAUSTED", true)) {
                nextSend = System.currentTimeMillis() + 60000
            }
            throw AccountError(authErrorMessage("verification", data, e))
        }
        val id = requireField(res, "verification_id")
        val now = System.currentTimeMillis()
        nextSend = now + 60000
        val existing = !register || res.optBoolean("is_user", false)
        sentCode = SentCode(cleanEmail, id, existing, now + ttlMillis(res))
        verifiedCode = null
        if (register && existing) {
            throw AccountError("该邮箱已注册，无法重复注册。验证码已发送，切换到“验证码登录”即可直接使用")
        }
        return id
    }
    private fun save(v: TokenStore, response: JSONObject) {
        val value = JSONObject()
        for (field in listOf("access_token", "refresh_token"))
            value.put(field, response.getString(field).also { require(it.isNotBlank() && it != "null") })
        v.save(value.put("expires", System.currentTimeMillis() + response.getLong("expires_in") * 1000L))
    }
    private fun startSession(ctx: Context, response: JSONObject) {
        for (field in listOf("access_token", "refresh_token")) requireField(response, field)
        if (response.optLong("expires_in", 0L) <= 0L) throw AccountError("认证服务返回的数据缺少字段 expires_in")
        try {
            save(vaultFor(ctx), response)
        } catch (e: Exception) {
            throw AccountError("认证成功，但本机安全存储写入失败" + causeSuffix(e))
        }
        sentCode = null
        verifiedCode = null
        clearSnapshot(ctx)
    }
    private fun verify(verification: String, code: String): String {
        verifiedCode?.let {
            if (it.id == verification && it.code == code && it.expires > System.currentTimeMillis()) return it.token
        }
        verifiedCode = null
        val res = auth("verification/verify", JSONObject().put("verification_id", verification)
            .put("verification_code", code))
        val token = requireField(res, "verification_token")
        verifiedCode = VerifiedCode(verification, code, token, System.currentTimeMillis() + ttlMillis(res) - 15000)
        return token
    }
    /** Runs a step that consumes a verification token, keeping the token for retry when only the input was rejected. */
    private fun authWithProof(path: String, data: JSONObject): JSONObject = try {
        request("$AUTH/$path", "POST", data)
    } catch (e: Status) {
        if (isStaleProof(e)) {
            verifiedCode = null
            sentCode = null
        }
        throw AccountError(authErrorMessage(path, data, e))
    }
    @Synchronized fun login(ctx: Context, email: String, verification: String, code: String, password: String?) {
        val cleanEmail = email.trim()
        val cleanCode = code.trim()
        if (verification.isBlank()) throw AccountError("请先获取验证码")
        if (cleanCode.isBlank()) throw AccountError("请输入邮箱验证码")
        if (password != null && (cleanEmail.isBlank() || password.isBlank())) throw AccountError("请填写邮箱和密码")
        val data = JSONObject().put("verification_token", verify(verification, cleanCode))
        if (password != null) data.put("email", cleanEmail).put("password", password)
        startSession(ctx, authWithProof(if (password == null) "signin" else "signup", data))
    }
    @Synchronized fun loginWithPassword(ctx: Context, email: String, password: String) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || password.isEmpty()) throw AccountError("请输入邮箱和密码")
        val data = JSONObject().put("username", cleanEmail).put("password", password)
        startSession(ctx, auth("signin", data))
    }
    @Synchronized fun resetPassword(
        ctx: Context,
        email: String,
        verification: String,
        code: String,
        newPassword: String,
    ) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || verification.isBlank() || code.isBlank() || newPassword.isBlank()) {
            throw AccountError("请填写完整邮箱、验证码和新密码")
        }
        val proof = verify(verification, code.trim())
        authWithProof("reset", JSONObject()
            .put("email", cleanEmail)
            .put("new_password", newPassword)
            .put("verification_token", proof))
        sentCode = null
        verifiedCode = null
        try {
            startSession(ctx, auth("signin", JSONObject().put("username", cleanEmail).put("password", newPassword)))
        } catch (e: Exception) {
            throw AccountError("密码已重置，但自动登录失败，请返回密码登录。原因：${describeAccountFailure(e)}")
        }
    }
    @Synchronized fun logout(ctx: Context): Boolean {
        val vault = vaultFor(ctx)
        val old = runCatching { vault.read() }.getOrNull()
        vault.save(null)
        clearSnapshot(ctx)
        return runCatching { request("$AUTH/user/signout", "POST", JSONObject(), old!!.getString("access_token")) }.isSuccess
    }
    @Synchronized fun active(ctx: Context) = try { vaultFor(ctx).read() != null }
        catch (_: Exception) { vaultFor(ctx).save(null); clearSnapshot(ctx); false }

    private fun withApi(ctx: Context, block: ((String, String, JSONObject?) -> JSONObject) -> Unit) {
        val v = vaultFor(ctx)
        var session = v.read() ?: run { clearSnapshot(ctx); throw AccountError("请重新登录") }
        if (base.isBlank()) throw AccountError("已登录，测试环境尚未配置资料和收藏接口")
        fun expired(): Nothing {
            v.save(null)
            clearSnapshot(ctx)
            throw AccountError("会话已失效，请重新登录")
        }
        fun refresh() {
            try {
                val data = JSONObject().put("client_id", ENV).put("grant_type", "refresh_token")
                    .put("refresh_token", session.getString("refresh_token"))
                save(v, request("$AUTH/token", "POST", data))
                session = v.read() ?: expired()
            } catch (e: Status) {
                if (e.code in listOf(400, 401, 403)) expired()
                throw AccountError("刷新会话失败，请稍后重试" + e.detail())
            } catch (_: org.json.JSONException) { expired() }
        }
        fun api(path: String, method: String = "GET", data: JSONObject? = null): JSONObject {
            var refreshed = session.getLong("expires") <= System.currentTimeMillis() + 60000
            if (refreshed) refresh()
            while (true) {
                try { return request("$base/v1/$path", method, data, session.getString("access_token")) }
                catch (e: Status) {
                    if (e.code != 401) throw AccountError("云端请求 $method /v1/$path 失败" + e.detail())
                    if (refreshed) expired()
                    refresh()
                    refreshed = true
                }
            }
        }
        block(::api)
    }

    private fun parseHeartbeatResponse(res: JSONObject): Pair<List<CloudTrack>, String> {
        val arr = res.optJSONArray("tracks") ?: org.json.JSONArray()
        val tracks = List(arr.length()) { i ->
            val row = arr.getJSONObject(i)
            CloudTrack(
                source = row.getString("source"),
                trackId = row.getString("track_id"),
                title = row.optString("title", ""),
                artist = row.optString("artist", ""),
                coverUrl = row.optString("cover_url", ""),
                durationSec = row.optInt("duration_sec", 0),
            )
        }
        return tracks to res.optString("updated_at", "")
    }

    @Synchronized fun load(ctx: Context, change: Favorite? = null, remove: Boolean = false): Snapshot {
        lateinit var fresh: Snapshot
        withApi(ctx) { api ->
            val me = api("me", "GET", null)
            if (change != null) {
                api(
                    "favorites",
                    if (remove) "DELETE" else "PUT",
                    JSONObject().put("media_type", change.type).put("source", change.source).put("item_id", change.id),
                )
            }
            val rows = api("favorites", "GET", null).getJSONArray("items")
            val (hbTracks, hbUpdated) = runCatching { parseHeartbeatResponse(api("playlists", "GET", null)) }
                .getOrElse { emptyList<CloudTrack>() to "" }
            val (recConfigJson, recUpdated) = runCatching {
                val res = api("recommendation-config", "GET", null)
                val cfgObj = res.optJSONObject("config")
                (cfgObj?.toString() ?: "") to res.optString("updated_at", "")
            }.getOrElse { "" to "" }
            fresh = Snapshot(
                nickname = me.getString("nickname"),
                id = me.getString("id"),
                favorites = List(rows.length()) {
                    val row = rows.getJSONObject(it)
                    Favorite(row.getString("media_type"), row.getString("source"), row.getString("item_id"))
                },
                heartbeatTracks = hbTracks,
                heartbeatUpdatedAt = hbUpdated,
                mid = me.optLong("mid", 0L),
                avatarPath = me.optString("avatar_path", ""),
                recommendationConfigJson = recConfigJson,
                recommendationUpdatedAt = recUpdated,
            )
        }
        saveSnapshot(ctx, fresh)
        return fresh
    }

    @Synchronized fun syncRecommendationConfig(ctx: Context, configJson: String): Snapshot {
        val cfgObj = runCatching { JSONObject(configJson) }.getOrNull()
            ?: throw AccountError("算法配置数据格式异常，请重试")
        var updatedAt = ""
        withApi(ctx) { api ->
            val res = api("recommendation-config", "PUT", JSONObject().put("config", cfgObj))
            updatedAt = res.optString("updated_at", "")
        }
        val baseSnap = cachedSnapshot(ctx) ?: load(ctx)
        val updated = baseSnap.copy(
            recommendationConfigJson = cfgObj.toString(),
            recommendationUpdatedAt = updatedAt.ifBlank { baseSnap.recommendationUpdatedAt },
        )
        saveSnapshot(ctx, updated)
        return updated
    }

    @Synchronized fun updateProfile(ctx: Context, nickname: String, avatarPath: String): Snapshot {
        val cleanNick = nickname.trim()
        if (cleanNick.isEmpty() || cleanNick.length > 24) {
            throw AccountError("姓名/昵称长度需在 1～24 个字符之间")
        }
        var resNick = cleanNick
        var resAvatar = avatarPath
        var resMid = 0L
        withApi(ctx) { api ->
            val res = api(
                "me",
                "PUT",
                JSONObject()
                    .put("nickname", cleanNick)
                    .put("avatar_path", avatarPath),
            )
            resNick = res.optString("nickname", cleanNick).ifBlank { cleanNick }
            resAvatar = res.optString("avatar_path", avatarPath)
            resMid = res.optLong("mid", 0L)
        }
        val baseSnap = cachedSnapshot(ctx) ?: load(ctx)
        val updated = baseSnap.copy(
            nickname = resNick,
            avatarPath = resAvatar,
            mid = if (resMid > 0L) resMid else baseSnap.mid,
        )
        saveSnapshot(ctx, updated)
        return updated
    }

    @Synchronized fun syncHeartbeatPlaylist(ctx: Context, tracks: List<CloudTrack>): Snapshot {
        val deduped = LinkedHashMap<String, CloudTrack>()
        for (t in tracks) {
            if (deduped.size >= 500) break
            if (t.source.isBlank() || t.trackId.isBlank()) continue
            deduped.putIfAbsent("${t.source}|${t.trackId}", t)
        }
        val arr = org.json.JSONArray()
        for (t in deduped.values) {
            arr.put(
                JSONObject()
                    .put("source", t.source)
                    .put("track_id", t.trackId)
                    .put("title", t.title.take(200))
                    .put("artist", t.artist.take(100))
                    .put("cover_url", t.coverUrl.take(500))
                    .put("duration_sec", t.durationSec.coerceIn(0, 86400))
            )
        }
        var updatedAt = ""
        withApi(ctx) { api ->
            val res = api("playlists", "PUT", JSONObject().put("tracks", arr))
            updatedAt = res.optString("updated_at", "")
        }
        val baseSnap = cachedSnapshot(ctx) ?: load(ctx)
        val updated = baseSnap.copy(
            heartbeatTracks = deduped.values.toList(),
            heartbeatUpdatedAt = updatedAt.ifBlank { baseSnap.heartbeatUpdatedAt },
        )
        saveSnapshot(ctx, updated)
        return updated
    }

    /** Debounced background auto-sync when user edits Algorithm Studio parameters. */
    fun scheduleAlgorithmAutoSync(ctx: Context, configJson: String, delayMs: Long = 2000L) {
        val appCtx = ctx.applicationContext
        algoAutoSyncJob?.cancel()
        algoAutoSyncJob = autoSyncScope.launch {
            if (delayMs > 0L) delay(delayMs)
            if (!active(appCtx)) return@launch
            if (memorySnapshot?.recommendationConfigJson == configJson) return@launch
            runCatching { syncRecommendationConfig(appCtx, configJson) }
        }
    }

    /** Debounced background auto-sync when user toggles a red-heart track. */
    fun scheduleHeartbeatAutoSync(ctx: Context, tracks: List<CloudTrack>, delayMs: Long = 2500L) {
        val appCtx = ctx.applicationContext
        heartbeatAutoSyncJob?.cancel()
        heartbeatAutoSyncJob = autoSyncScope.launch {
            if (delayMs > 0L) delay(delayMs)
            if (!active(appCtx)) return@launch
            if (memorySnapshot?.heartbeatTracks == tracks) return@launch
            runCatching { syncHeartbeatPlaylist(appCtx, tracks) }
        }
    }
}
