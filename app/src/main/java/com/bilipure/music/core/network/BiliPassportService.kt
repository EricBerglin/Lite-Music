package com.bilipure.music.core.network

import com.bilipure.music.core.util.AvBvConverter
import com.bilipure.music.domain.model.BiliUser
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class QrLoginSession(
    val url: String,
    val qrcodeKey: String,
)

sealed class QrPollResult {
    data object WaitingScan : QrPollResult()
    data object ScannedWaitingConfirm : QrPollResult()
    data object Expired : QrPollResult()
    data object Success : QrPollResult()
    data class Error(val message: String) : QrPollResult()
}

/**
 * Bilibili Passport QR login, current user inspection, and clean logout.
 */
class BiliPassportService(
    private val http: BiliHttpClient,
) {
    suspend fun generateQrSession(): QrLoginSession {
        val root = http.getBiliJson(
            baseUrl = "https://passport.bilibili.com/x/passport-login/web/qrcode/generate",
            signed = false,
        )
        val data = root["data"].asObj() ?: throw BiliApiException(-1, "获取登录二维码失败")
        val url = data.str("url")
        val key = data.str("qrcode_key")
        if (url.isBlank() || key.isBlank()) {
            throw BiliApiException(-1, "二维码参数为空")
        }
        return QrLoginSession(url = url, qrcodeKey = key)
    }

    suspend fun pollQrStatus(qrcodeKey: String): QrPollResult {
        return runCatching {
            val root = http.getBiliJson(
                baseUrl = "https://passport.bilibili.com/x/passport-login/web/qrcode/poll",
                params = mapOf("qrcode_key" to qrcodeKey),
                signed = false,
            )
            val data = root["data"].asObj() ?: return QrPollResult.Error("返回数据异常")
            val code = data.int("code", -1)
            when (code) {
                0 -> {
                    http.wbiSigner.invalidate()
                    QrPollResult.Success
                }
                86101 -> QrPollResult.WaitingScan
                86090 -> QrPollResult.ScannedWaitingConfirm
                86038 -> QrPollResult.Expired
                else -> QrPollResult.Error(data.str("message").ifBlank { "扫码状态异常 ($code)" })
            }
        }.getOrElse { e ->
            QrPollResult.Error(e.message ?: "网络异常")
        }
    }

    suspend fun fetchCurrentUser(): BiliUser? {
        if (!http.cookieJar.isLoggedIn()) return null
        return runCatching {
            val root = http.getRawJson("https://api.bilibili.com/x/web-interface/nav").asObj() ?: return@runCatching null
            val data = root["data"].asObj() ?: return@runCatching null
            // Seed WBI keys opportunistically
            val wbiImg = data["wbi_img"].asObj()
            val imgKey = WbiSigner.extractKeyFromUrl(wbiImg?.str("img_url"))
            val subKey = WbiSigner.extractKeyFromUrl(wbiImg?.str("sub_url"))
            if (imgKey != null && subKey != null) {
                http.wbiSigner.seedKeys(imgKey, subKey)
            }
            val isLogin = data.bool("isLogin", false)
            if (!isLogin) return@runCatching null

            val vipStatus = data.int("vipStatus", 0)
            val vipLabel = data["vip_label"].asObj()?.str("text").orEmpty()
            BiliUser(
                mid = data.long("mid"),
                name = data.str("uname"),
                avatarUrl = AvBvConverter.normalizeImageUrl(data.str("face")),
                isVip = vipStatus == 1,
                vipLabel = vipLabel,
            )
        }.getOrNull()
    }

    suspend fun logout() {
        runCatching {
            val csrf = http.cookieJar.csrfToken()
            if (csrf.isNotBlank()) {
                http.postForm(
                    url = "https://passport.bilibili.com/login/exit/v2",
                    fields = mapOf("biliCSRF" to csrf),
                )
            }
        }
        http.cookieJar.clearSessionCookies()
        http.wbiSigner.invalidate()
        // Re-verify authentic guest buvid3 + b_nut cookies immediately so unlogged-in search works right after logout
        runCatching { http.bootstrapDevice(forceRefresh = true) }
    }
}
