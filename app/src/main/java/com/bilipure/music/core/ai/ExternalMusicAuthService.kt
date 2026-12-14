package com.bilipure.music.core.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.bilipure.music.core.network.BiliHttpClient
import com.bilipure.music.core.network.asArr
import com.bilipure.music.core.network.asObj
import com.bilipure.music.core.network.int
import com.bilipure.music.core.network.long
import com.bilipure.music.core.network.str
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.core.util.AvBvConverter
import com.bilipure.music.core.util.QrCodeGenerator
import com.bilipure.music.domain.model.ExternalPlatform
import com.bilipure.music.domain.model.ImportedPlaylist
import com.bilipure.music.domain.model.ImportedSong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

enum class QqQrSubMode(val label: String) {
    QQ("QQ 扫码"),
    WECHAT("微信扫码"),
}

@Serializable
data class ExternalAccountSession(
    val platformId: String,
    val userId: String,
    val nickname: String,
    val avatarUrl: String = "",
    // Platform-specific auth tokens
    val cookieHeader: String = "",   // NetEase MUSIC_U / __csrf
    val musicKey: String = "",       // QQ Music musickey / qm_keyst
    val encryptUin: String = "",     // QQ Music encryptUin
    val loginType: Int = 2,          // QQ Music: 2 = QQ, 1 = WeChat
    val kugouToken: String = "",     // KuGou token
) {
    val platform: ExternalPlatform
        get() = when (platformId) {
            ExternalPlatform.NETEASE.id -> ExternalPlatform.NETEASE
            ExternalPlatform.QQ_MUSIC.id -> ExternalPlatform.QQ_MUSIC
            ExternalPlatform.KUGOU.id -> ExternalPlatform.KUGOU
            else -> ExternalPlatform.NETEASE
        }
}

data class ExternalQrSession(
    val platform: ExternalPlatform,
    val qrBitmap: Bitmap?,
    val tokenKey: String,
    val qqSubMode: QqQrSubMode = QqQrSubMode.QQ,
    val extraMeta: String = "",
)

sealed class ExternalQrPollResult {
    data object WaitingScan : ExternalQrPollResult()
    data object ScannedWaitingConfirm : ExternalQrPollResult()
    data object Expired : ExternalQrPollResult()
    data class Success(val session: ExternalAccountSession) : ExternalQrPollResult()
    data class Error(val message: String) : ExternalQrPollResult()
}

data class ExternalRemotePlaylist(
    val platform: ExternalPlatform,
    val id: String,
    val name: String,
    val coverUrl: String = "",
    val trackCount: Int = 0,
    val creatorName: String = "",
    val isCreatedByUser: Boolean = true,
    val dirId: Int = 0,
    val globalCollectionId: String = "",
)

/**
 * QR code login, session persistence, account playlist listing, and authenticated track fetching
 * for NetEase Cloud Music, QQ Music (QQ & WeChat QR), and KuGou Music.
 */
class ExternalMusicAuthService(
    private val http: BiliHttpClient,
    private val prefs: AppPreferences,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val noRedirectClient = http.externalClient.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val wxPollClient = http.externalClient.newBuilder()
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val _sessions = MutableStateFlow<Map<ExternalPlatform, ExternalAccountSession>>(loadAllSessions())
    val sessions: StateFlow<Map<ExternalPlatform, ExternalAccountSession>> = _sessions.asStateFlow()

    fun getSession(platform: ExternalPlatform): ExternalAccountSession? = _sessions.value[platform]

    fun logout(platform: ExternalPlatform) {
        prefs.clearExternalSessionJson(platform.id)
        _sessions.update { it - platform }
    }

    private fun saveSession(session: ExternalAccountSession) {
        val raw = runCatching { json.encodeToString(session) }.getOrNull() ?: return
        prefs.saveExternalSessionJson(session.platformId, raw)
        _sessions.update { it + (session.platform to session) }
    }

    private fun loadAllSessions(): Map<ExternalPlatform, ExternalAccountSession> {
        val out = mutableMapOf<ExternalPlatform, ExternalAccountSession>()
        listOf(ExternalPlatform.NETEASE, ExternalPlatform.QQ_MUSIC, ExternalPlatform.KUGOU).forEach { plat ->
            val raw = prefs.loadExternalSessionJson(plat.id) ?: return@forEach
            val parsed = runCatching { json.decodeFromString<ExternalAccountSession>(raw) }.getOrNull()
            if (parsed != null && parsed.userId.isNotBlank()) {
                out[plat] = parsed
            }
        }
        return out
    }

    // =========================================================================
    // 1. Unified QR Generation & Polling
    // =========================================================================

    suspend fun generateQr(
        platform: ExternalPlatform,
        qqSubMode: QqQrSubMode = QqQrSubMode.QQ,
    ): ExternalQrSession = withContext(Dispatchers.IO) {
        when (platform) {
            ExternalPlatform.NETEASE -> createNetEaseQr()
            ExternalPlatform.QQ_MUSIC -> {
                if (qqSubMode == QqQrSubMode.WECHAT) createQqWeChatQr() else createQqQr()
            }
            ExternalPlatform.KUGOU -> createKuGouQr()
            ExternalPlatform.TEXT -> throw IOException("不支持的平台")
        }
    }

    suspend fun pollQr(qr: ExternalQrSession): ExternalQrPollResult = withContext(Dispatchers.IO) {
        runCatching {
            when (qr.platform) {
                ExternalPlatform.NETEASE -> pollNetEaseQr(qr)
                ExternalPlatform.QQ_MUSIC -> {
                    if (qr.qqSubMode == QqQrSubMode.WECHAT) pollQqWeChatQr(qr.tokenKey)
                    else pollQqQr(qr.tokenKey)
                }
                ExternalPlatform.KUGOU -> pollKuGouQr(qr.tokenKey)
                ExternalPlatform.TEXT -> ExternalQrPollResult.Error("不支持的平台")
            }
        }.getOrElse { err ->
            if (err is SocketTimeoutException) ExternalQrPollResult.WaitingScan
            else ExternalQrPollResult.Error(err.message ?: "网络异常")
        }
    }

    suspend fun fetchUserPlaylists(session: ExternalAccountSession): List<ExternalRemotePlaylist> =
        withContext(Dispatchers.IO) {
            when (session.platform) {
                ExternalPlatform.NETEASE -> fetchNetEaseUserPlaylists(session)
                ExternalPlatform.QQ_MUSIC -> fetchQqUserPlaylists(session)
                ExternalPlatform.KUGOU -> fetchKuGouUserPlaylists(session)
                ExternalPlatform.TEXT -> emptyList()
            }
        }

    suspend fun fetchRemotePlaylistTracks(
        remote: ExternalRemotePlaylist,
        session: ExternalAccountSession,
    ): ImportedPlaylist = withContext(Dispatchers.IO) {
        when (remote.platform) {
            ExternalPlatform.NETEASE -> fetchNetEasePlaylistTracks(remote, session)
            ExternalPlatform.QQ_MUSIC -> fetchQqPlaylistTracks(remote, session)
            ExternalPlatform.KUGOU -> fetchKuGouPlaylistTracks(remote, session)
            ExternalPlatform.TEXT -> throw IOException("不支持的平台")
        }
    }

    // =========================================================================
    // 2. NetEase Cloud Music QR Login (EAPI type=3 PC Client) + Playlists
    // =========================================================================

    private data class NetEaseEapiResponse(
        val root: JsonObject,
        val setCookies: Map<String, String>,
    )

    private fun generateNetEaseDeviceId(): String {
        val hex = "0123456789ABCDEF"
        val rnd = SecureRandom()
        return buildString(52) {
            repeat(52) { append(hex[rnd.nextInt(16)]) }
        }
    }

    private fun eapiEncrypt(uri: String, jsonText: String): String {
        val msg = "nobody${uri}use${jsonText}md5forencrypt"
        val digest = md5Hex(msg)
        val raw = "$uri-36cd479b6b5-$jsonText-36cd479b6b5-$digest"
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(NETEASE_EAPI_KEY.toByteArray(Charsets.UTF_8), "AES"))
        val encrypted = cipher.doFinal(raw.toByteArray(Charsets.UTF_8))
        return encrypted.joinToString("") { "%02X".format(it) }
    }

    private fun postNetEaseEapi(
        uri: String,
        payloadBuilder: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit,
        deviceId: String,
        nmtid: String = "",
        musicU: String = "",
        csrf: String = "",
    ): NetEaseEapiResponse {
        val nowMs = System.currentTimeMillis()
        val buildVer = (nowMs / 1000L).toString()
        val reqId = "${nowMs}_${(1000..9999).random()}"

        val headerObj = buildJsonObject {
            put("osver", "Microsoft-Windows-10-Professional-build-19045-64bit")
            put("deviceId", deviceId)
            put("os", "pc")
            put("appver", "3.1.17.204416")
            put("versioncode", "140")
            put("mobilename", "")
            put("buildver", buildVer)
            put("resolution", "1920x1080")
            put("__csrf", csrf)
            put("channel", "netease")
            put("requestId", reqId)
            if (musicU.isNotBlank()) put("MUSIC_U", musicU)
            if (nmtid.isNotBlank()) put("NMTID", nmtid)
        }

        val fullData = buildJsonObject {
            payloadBuilder()
            put("e_r", false)
            put("header", headerObj)
        }.toString()

        val encryptedHex = eapiEncrypt(uri, fullData)
        val cookieStr = buildString {
            append("os=pc; appver=3.1.17.204416; channel=netease; deviceId=").append(deviceId)
            if (nmtid.isNotBlank()) append("; NMTID=").append(nmtid)
            if (musicU.isNotBlank()) append("; MUSIC_U=").append(musicU)
            if (csrf.isNotBlank()) append("; __csrf=").append(csrf)
        }

        val eapiUrl = "https://interfacepc.music.163.com/eapi/${uri.removePrefix("/api/")}"
        val req = Request.Builder()
            .url(eapiUrl)
            .header("User-Agent", NETEASE_EAPI_UA)
            .header("Referer", "https://music.163.com/")
            .header("Cookie", cookieStr)
            .post(FormBody.Builder().add("params", encryptedHex).build())
            .build()

        return http.externalClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("网易云接口返回 HTTP ${resp.code}")
            val cookies = parseSetCookies(resp.headers("Set-Cookie"))
            val raw = resp.body?.string().orEmpty()
            val obj = runCatching { json.parseToJsonElement(raw).asObj() }.getOrNull()
                ?: throw IOException("网易云接口返回数据解析失败")
            NetEaseEapiResponse(root = obj, setCookies = cookies)
        }
    }

    private fun extractCookieField(cookieHeader: String, key: String): String {
        if (cookieHeader.isBlank()) return ""
        return cookieHeader.split(";")
            .map { it.trim() }
            .firstOrNull { it.startsWith("$key=") }
            ?.substringAfter('=')
            ?.trim()
            .orEmpty()
    }

    private fun createNetEaseQr(): ExternalQrSession {
        val deviceId = generateNetEaseDeviceId()
        val resp = postNetEaseEapi(
            uri = "/api/login/qrcode/unikey",
            payloadBuilder = { put("type", 3) },
            deviceId = deviceId,
        )
        val unikey = resp.root.str("unikey")
        if (unikey.isBlank()) throw IOException("网易云未返回有效二维码 Key (code=${resp.root.int("code", -1)})")
        val nmtid = resp.setCookies["NMTID"].orEmpty()
        val qrUrl = "https://music.163.com/login?codekey=$unikey"
        val bmp = QrCodeGenerator.generate(qrUrl, 560, margin = 3)
            ?: throw IOException("生成网易云二维码失败")
        return ExternalQrSession(
            platform = ExternalPlatform.NETEASE,
            qrBitmap = bmp,
            tokenKey = unikey,
            extraMeta = "$deviceId|$nmtid",
        )
    }

    private fun pollNetEaseQr(qr: ExternalQrSession): ExternalQrPollResult {
        val parts = qr.extraMeta.split("|")
        val deviceId = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: generateNetEaseDeviceId()
        val nmtid = parts.getOrNull(1).orEmpty()
        val resp = postNetEaseEapi(
            uri = "/api/login/qrcode/client/login",
            payloadBuilder = {
                put("key", qr.tokenKey)
                put("type", 3)
            },
            deviceId = deviceId,
            nmtid = nmtid,
        )
        val code = resp.root.int("code", -1)
        return when (code) {
            801 -> ExternalQrPollResult.WaitingScan
            802 -> ExternalQrPollResult.ScannedWaitingConfirm
            800 -> ExternalQrPollResult.Expired
            803 -> {
                val musicU = resp.setCookies["MUSIC_U"].orEmpty()
                val csrf = resp.setCookies["__csrf"].orEmpty()
                val finalNmtid = resp.setCookies["NMTID"].orEmpty().ifBlank { nmtid }
                if (musicU.isBlank()) {
                    return ExternalQrPollResult.Error("网易云未下发登录凭证，请刷新二维码重试")
                }
                val cookieStr = buildString {
                    append("MUSIC_U=").append(musicU)
                    append("; os=pc; deviceId=").append(deviceId)
                    if (csrf.isNotBlank()) append("; __csrf=").append(csrf)
                    if (finalNmtid.isNotBlank()) append("; NMTID=").append(finalNmtid)
                }
                val (uid, nick, avatar) = fetchNetEaseAccountProfile(
                    deviceId = deviceId,
                    nmtid = finalNmtid,
                    musicU = musicU,
                    csrf = csrf,
                )
                if (uid.isBlank()) {
                    return ExternalQrPollResult.Error("获取网易云用户信息失败，请重试")
                }
                val session = ExternalAccountSession(
                    platformId = ExternalPlatform.NETEASE.id,
                    userId = uid,
                    nickname = nick.ifBlank { "网易云用户" },
                    avatarUrl = avatar,
                    cookieHeader = cookieStr,
                )
                saveSession(session)
                ExternalQrPollResult.Success(session)
            }
            else -> ExternalQrPollResult.Error(resp.root.str("message").ifBlank { "扫码异常 ($code)" })
        }
    }

    private fun fetchNetEaseAccountProfile(
        deviceId: String,
        nmtid: String,
        musicU: String,
        csrf: String,
    ): Triple<String, String, String> {
        val endpoints = listOf("/api/w/nuser/account/get", "/api/nuser/account/get")
        for (ep in endpoints) {
            val res = runCatching {
                val r = postNetEaseEapi(
                    uri = ep,
                    payloadBuilder = {},
                    deviceId = deviceId,
                    nmtid = nmtid,
                    musicU = musicU,
                    csrf = csrf,
                ).root
                val account = r["account"].asObj()
                val profile = r["profile"].asObj()
                val uid = (account?.long("id") ?: profile?.long("userId") ?: 0L)
                    .takeIf { it > 0L }?.toString().orEmpty()
                val nick = profile?.str("nickname").orEmpty()
                val avatar = AvBvConverter.normalizeImageUrl(profile?.str("avatarUrl").orEmpty())
                if (uid.isNotBlank()) Triple(uid, nick, avatar) else null
            }.getOrNull()
            if (res != null) return res
        }
        return Triple("", "", "")
    }

    private fun fetchNetEaseUserPlaylists(session: ExternalAccountSession): List<ExternalRemotePlaylist> {
        val musicU = extractCookieField(session.cookieHeader, "MUSIC_U")
        val csrf = extractCookieField(session.cookieHeader, "__csrf")
        val nmtid = extractCookieField(session.cookieHeader, "NMTID")
        val deviceId = extractCookieField(session.cookieHeader, "deviceId").ifBlank { generateNetEaseDeviceId() }

        val root = postNetEaseEapi(
            uri = "/api/user/playlist",
            payloadBuilder = {
                put("uid", session.userId)
                put("limit", 100)
                put("offset", 0)
                put("includeVideo", true)
            },
            deviceId = deviceId,
            nmtid = nmtid,
            musicU = musicU,
            csrf = csrf,
        ).root
        val code = root.int("code", 200)
        if (code == 301 || code == 302) throw IOException("网易云登录已失效，请重新扫码")
        return root["playlist"].asArr().orEmpty().mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val id = obj.long("id")
            if (id <= 0L) return@mapNotNull null
            val trackCount = obj.int("trackCount", 0)
            if (trackCount <= 0) return@mapNotNull null
            val creatorObj = obj["creator"].asObj()
            val creatorId = creatorObj?.long("userId")?.toString().orEmpty()
            ExternalRemotePlaylist(
                platform = ExternalPlatform.NETEASE,
                id = id.toString(),
                name = obj.str("name").ifBlank { "网易云歌单 $id" },
                coverUrl = AvBvConverter.normalizeImageUrl(obj.str("coverImgUrl")),
                trackCount = trackCount,
                creatorName = creatorObj?.str("nickname").orEmpty(),
                isCreatedByUser = creatorId == session.userId,
            )
        }
    }

    private fun fetchNetEasePlaylistTracks(
        remote: ExternalRemotePlaylist,
        session: ExternalAccountSession,
    ): ImportedPlaylist {
        val musicU = extractCookieField(session.cookieHeader, "MUSIC_U")
        val csrf = extractCookieField(session.cookieHeader, "__csrf")
        val nmtid = extractCookieField(session.cookieHeader, "NMTID")
        val deviceId = extractCookieField(session.cookieHeader, "deviceId").ifBlank { generateNetEaseDeviceId() }

        val root = postNetEaseEapi(
            uri = "/api/v6/playlist/detail",
            payloadBuilder = {
                put("id", remote.id)
                put("n", 1000)
                put("s", 8)
            },
            deviceId = deviceId,
            nmtid = nmtid,
            musicU = musicU,
            csrf = csrf,
        ).root
        val plObj = root["playlist"].asObj()
            ?: throw IOException("无法读取歌单「${remote.name}」")
        val inline = plObj["tracks"].asArr().orEmpty().mapNotNull { parseNetEaseSong(it.asObj()) }
        val allIds = plObj["trackIds"].asArr().orEmpty()
            .mapNotNull { it.asObj()?.long("id")?.takeIf { id -> id > 0L } }
            .take(300)
        val songs = if (allIds.size > inline.size) {
            val detailed = fetchNetEaseSongDetails(allIds, session.cookieHeader)
            if (detailed.size >= inline.size) detailed else inline
        } else {
            inline
        }
        if (songs.isEmpty()) throw IOException("歌单「${remote.name}」暂无可同步曲目")
        return ImportedPlaylist(
            platform = ExternalPlatform.NETEASE,
            id = remote.id,
            name = remote.name,
            coverUrl = remote.coverUrl,
            description = "同步自网易云音乐",
            songs = songs,
        )
    }

    private fun fetchNetEaseSongDetails(ids: List<Long>, cookieHeader: String): List<ImportedSong> {
        val out = mutableListOf<ImportedSong>()
        ids.chunked(80).forEach { chunk ->
            val cJson = chunk.joinToString(prefix = "[", postfix = "]") { """{"id":$it}""" }
            val body = FormBody.Builder().add("c", cJson).build()
            val req = Request.Builder()
                .url("https://music.163.com/api/v3/song/detail")
                .header("Referer", "https://music.163.com/")
                .header("User-Agent", BiliHttpClient.DESKTOP_UA)
                .header("Cookie", cookieHeader)
                .post(body)
                .build()
            runCatching {
                http.externalClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val root = json.parseToJsonElement(resp.body?.string().orEmpty()).asObj() ?: return@use
                    root["songs"].asArr().orEmpty().forEach { el ->
                        parseNetEaseSong(el.asObj())?.let { out += it }
                    }
                }
            }
        }
        return out
    }

    private fun parseNetEaseSong(obj: JsonObject?): ImportedSong? {
        if (obj == null) return null
        val title = obj.str("name").trim()
        if (title.isBlank()) return null
        val artists = obj["ar"].asArr().orEmpty()
            .mapNotNull { it.asObj()?.str("name")?.takeIf { n -> n.isNotBlank() } }
            .joinToString(" / ")
        val album = obj["al"].asObj()?.str("name").orEmpty()
        val durationSec = (obj.long("dt") / 1000L).toInt()
        return ImportedSong(title = title, artist = artists, album = album, durationSec = durationSec)
    }

    // =========================================================================
    // 3. QQ Music QR Login (QQ & WeChat) + Playlists
    // =========================================================================

    private fun createQqQr(): ExternalQrSession {
        val url = "https://ssl.ptlogin2.qq.com/ptqrshow".toHttpUrl().newBuilder()
            .addQueryParameter("appid", "716027609")
            .addQueryParameter("e", "2")
            .addQueryParameter("l", "M")
            .addQueryParameter("s", "3")
            .addQueryParameter("d", "72")
            .addQueryParameter("v", "4")
            .addQueryParameter("t", Math.random().toString())
            .addQueryParameter("daid", "383")
            .addQueryParameter("pt_3rd_aid", "100497308")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", BiliHttpClient.DESKTOP_UA)
            .header("Referer", "https://xui.ptlogin2.qq.com/")
            .get()
            .build()
        http.externalClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("获取 QQ 登录二维码失败 (HTTP ${resp.code})")
            val cookies = parseSetCookies(resp.headers("Set-Cookie"))
            val qrsig = cookies["qrsig"].orEmpty()
            if (qrsig.isBlank()) throw IOException("未获取到 QQ 二维码校验凭证")
            val bytes = resp.body?.bytes() ?: throw IOException("QQ 二维码图片为空")
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: throw IOException("QQ 二维码图片解码失败")
            return ExternalQrSession(
                platform = ExternalPlatform.QQ_MUSIC,
                qrBitmap = bmp,
                tokenKey = qrsig,
                qqSubMode = QqQrSubMode.QQ,
            )
        }
    }

    private fun pollQqQr(qrsig: String): ExternalQrPollResult {
        val ptqrtoken = qqHash33(qrsig, 0)
        val url = "https://ssl.ptlogin2.qq.com/ptqrlogin".toHttpUrl().newBuilder()
            .addQueryParameter("u1", "https://graph.qq.com/oauth2.0/login_jump")
            .addQueryParameter("ptqrtoken", ptqrtoken.toString())
            .addQueryParameter("ptredirect", "0")
            .addQueryParameter("h", "1")
            .addQueryParameter("t", "1")
            .addQueryParameter("g", "1")
            .addQueryParameter("from_ui", "1")
            .addQueryParameter("ptlang", "2052")
            .addQueryParameter("action", "0-0-${System.currentTimeMillis()}")
            .addQueryParameter("js_ver", "20102616")
            .addQueryParameter("js_type", "1")
            .addQueryParameter("pt_uistyle", "40")
            .addQueryParameter("aid", "716027609")
            .addQueryParameter("daid", "383")
            .addQueryParameter("pt_3rd_aid", "100497308")
            .addQueryParameter("has_onekey", "1")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", BiliHttpClient.DESKTOP_UA)
            .header("Referer", "https://xui.ptlogin2.qq.com/")
            .header("Cookie", "qrsig=$qrsig")
            .get()
            .build()
        val bodyText = http.externalClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return ExternalQrPollResult.Error("QQ 扫码轮询失败 (HTTP ${resp.code})")
            resp.body?.string().orEmpty()
        }
        val inner = QQ_PTUI_CB_REGEX.find(bodyText)?.groupValues?.getOrNull(1)
            ?: return ExternalQrPollResult.Error("QQ 扫码状态解析失败")
        val args = QQ_ARGS_REGEX.findAll(inner).map { it.groupValues[1] }.toList()
        val code = args.getOrNull(0)?.toIntOrNull() ?: -1
        return when (code) {
            66 -> ExternalQrPollResult.WaitingScan
            67 -> ExternalQrPollResult.ScannedWaitingConfirm
            65 -> ExternalQrPollResult.Expired
            0 -> {
                val jumpUrl = args.getOrNull(2).orEmpty()
                val fallbackNick = args.getOrNull(5).orEmpty()
                val sigx = QQ_SIGX_REGEX.find(jumpUrl)?.groupValues?.getOrNull(1).orEmpty()
                val uin = QQ_UIN_REGEX.find(jumpUrl)?.groupValues?.getOrNull(1).orEmpty()
                if (sigx.isBlank() || uin.isBlank()) {
                    return ExternalQrPollResult.Error("解析 QQ 授权参数失败，请重试")
                }
                val session = authorizeQqMusicCredential(uin = uin, sigx = sigx, fallbackNick = fallbackNick)
                saveSession(session)
                ExternalQrPollResult.Success(session)
            }
            else -> ExternalQrPollResult.Error(args.getOrNull(4)?.ifBlank { "QQ 扫码异常 ($code)" } ?: "QQ 扫码异常")
        }
    }

    private fun authorizeQqMusicCredential(
        uin: String,
        sigx: String,
        fallbackNick: String,
    ): ExternalAccountSession {
        // Step 1: check_sig -> capture p_skey & cookies (no redirect)
        val checkUrl = "https://ssl.ptlogin2.graph.qq.com/check_sig".toHttpUrl().newBuilder()
            .addQueryParameter("uin", uin)
            .addQueryParameter("pttype", "1")
            .addQueryParameter("service", "ptqrlogin")
            .addQueryParameter("nodirect", "0")
            .addQueryParameter("ptsigx", sigx)
            .addQueryParameter("s_url", "https://graph.qq.com/oauth2.0/login_jump")
            .addQueryParameter("ptlang", "2052")
            .addQueryParameter("ptredirect", "100")
            .addQueryParameter("aid", "716027609")
            .addQueryParameter("daid", "383")
            .addQueryParameter("j_later", "0")
            .addQueryParameter("low_login_hour", "0")
            .addQueryParameter("regmaster", "0")
            .addQueryParameter("pt_login_type", "3")
            .addQueryParameter("pt_aid", "0")
            .addQueryParameter("pt_aaid", "16")
            .addQueryParameter("pt_light", "0")
            .addQueryParameter("pt_3rd_aid", "100497308")
            .build()
        val checkReq = Request.Builder()
            .url(checkUrl)
            .header("User-Agent", BiliHttpClient.DESKTOP_UA)
            .header("Referer", "https://xui.ptlogin2.qq.com/")
            .get()
            .build()
        val checkCookies = noRedirectClient.newCall(checkReq).execute().use { resp ->
            parseSetCookies(resp.headers("Set-Cookie"))
        }
        val pSkey = checkCookies["p_skey"].orEmpty()
        if (pSkey.isBlank()) throw IOException("QQ 授权校验失败（未获取到 p_skey）")

        // Step 2: graph.qq.com/oauth2.0/authorize -> Location header contains code=
        val cookieHeader = checkCookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
        val authForm = FormBody.Builder()
            .add("response_type", "code")
            .add("client_id", "100497308")
            .add("redirect_uri", "https://y.qq.com/portal/wx_redirect.html?login_type=1&surl=https://y.qq.com/")
            .add("scope", "get_user_info,get_app_friends")
            .add("state", "state")
            .add("switch", "")
            .add("from_ptlogin", "1")
            .add("src", "1")
            .add("update_auth", "1")
            .add("openapi", "1010_1030")
            .add("g_tk", qqHash33(pSkey, 5381).toString())
            .add("auth_time", System.currentTimeMillis().toString())
            .add("ui", UUID.randomUUID().toString())
            .build()
        val authReq = Request.Builder()
            .url("https://graph.qq.com/oauth2.0/authorize")
            .header("User-Agent", BiliHttpClient.DESKTOP_UA)
            .header("Referer", "https://graph.qq.com/oauth2.0/show")
            .header("Cookie", cookieHeader)
            .post(authForm)
            .build()
        val location = noRedirectClient.newCall(authReq).execute().use { resp ->
            resp.header("Location").orEmpty()
        }
        val oauthCode = Regex("""[?&]code=([^&]+)""").find(location)?.groupValues?.getOrNull(1).orEmpty()
        if (oauthCode.isBlank()) throw IOException("获取 QQ 音乐 OAuth 授权码失败")

        // Step 3: QQConnectLogin.LoginServer -> QQLogin via musicu.fcg
        val payload = buildJsonObject {
            put("comm", buildJsonObject {
                put("ct", 24)
                put("cv", 4747474)
                put("tmeLoginType", 2)
                put("format", "json")
                put("inCharset", "utf-8")
                put("outCharset", "utf-8")
                put("platform", "yqq.json")
            })
            put("req_0", buildJsonObject {
                put("module", "QQConnectLogin.LoginServer")
                put("method", "QQLogin")
                put("param", buildJsonObject { put("code", oauthCode) })
            })
        }.toString()
        val loginData = postQqMusicu(payload, null)["req_0"].asObj()?.get("data").asObj()
            ?: throw IOException("QQ 音乐登录凭证换取失败")
        return parseQqCredentialSession(loginData, loginType = 2, fallbackUin = uin, fallbackNick = fallbackNick)
    }

    private fun createQqWeChatQr(): ExternalQrSession {
        val pageUrl = "https://open.weixin.qq.com/connect/qrconnect".toHttpUrl().newBuilder()
            .addQueryParameter("appid", "wx48db31d50e334801")
            .addQueryParameter("redirect_uri", "https://y.qq.com/portal/wx_redirect.html?login_type=2&surl=https://y.qq.com/")
            .addQueryParameter("response_type", "code")
            .addQueryParameter("scope", "snsapi_login")
            .addQueryParameter("state", "STATE")
            .addQueryParameter("href", "https://y.qq.com/mediastyle/music_v17/src/css/popup_wechat.css#wechat_redirect")
            .build()
        val pageHtml = http.externalClient.newCall(
            Request.Builder().url(pageUrl).header("User-Agent", BiliHttpClient.DESKTOP_UA).get().build()
        ).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("获取微信扫码页面失败 (HTTP ${resp.code})")
            resp.body?.string().orEmpty()
        }
        val uuid = WX_UUID_REGEX.find(pageHtml)?.groupValues?.getOrNull(1).orEmpty()
        if (uuid.isBlank()) throw IOException("解析微信登录二维码标识失败")
        val qrReq = Request.Builder()
            .url("https://open.weixin.qq.com/connect/qrcode/$uuid")
            .header("User-Agent", BiliHttpClient.DESKTOP_UA)
            .header("Referer", "https://open.weixin.qq.com/connect/qrconnect")
            .get()
            .build()
        val bmp = http.externalClient.newCall(qrReq).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("下载微信二维码失败 (HTTP ${resp.code})")
            val bytes = resp.body?.bytes() ?: throw IOException("微信二维码图片为空")
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: throw IOException("微信二维码图片解码失败")
        }
        return ExternalQrSession(
            platform = ExternalPlatform.QQ_MUSIC,
            qrBitmap = bmp,
            tokenKey = uuid,
            qqSubMode = QqQrSubMode.WECHAT,
        )
    }

    private fun pollQqWeChatQr(uuid: String): ExternalQrPollResult {
        val url = "https://lp.open.weixin.qq.com/connect/l/qrconnect?uuid=$uuid&_=${System.currentTimeMillis()}"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", BiliHttpClient.DESKTOP_UA)
            .header("Referer", "https://open.weixin.qq.com/")
            .get()
            .build()
        val text = wxPollClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return ExternalQrPollResult.WaitingScan
            resp.body?.string().orEmpty()
        }
        val m = WX_STATUS_REGEX.find(text) ?: return ExternalQrPollResult.WaitingScan
        val errCode = m.groupValues[1].toIntOrNull() ?: 408
        val wxCode = m.groupValues[2]
        return when (errCode) {
            408 -> ExternalQrPollResult.WaitingScan
            404 -> ExternalQrPollResult.ScannedWaitingConfirm
            402, 403 -> ExternalQrPollResult.Expired
            405 -> {
                if (wxCode.isBlank()) return ExternalQrPollResult.Error("未获取到微信授权码")
                val payload = buildJsonObject {
                    put("comm", buildJsonObject {
                        put("ct", 24)
                        put("cv", 4747474)
                        put("tmeLoginType", 1)
                        put("format", "json")
                        put("inCharset", "utf-8")
                        put("outCharset", "utf-8")
                        put("platform", "yqq.json")
                    })
                    put("req_0", buildJsonObject {
                        put("module", "music.login.LoginServer")
                        put("method", "Login")
                        put("param", buildJsonObject {
                            put("code", wxCode)
                            put("strAppid", "wx48db31d50e334801")
                        })
                    })
                }.toString()
                val loginData = postQqMusicu(payload, null)["req_0"].asObj()?.get("data").asObj()
                    ?: throw IOException("微信登录 QQ 音乐凭证换取失败")
                val session = parseQqCredentialSession(loginData, loginType = 1, fallbackUin = "", fallbackNick = "微信用户")
                saveSession(session)
                ExternalQrPollResult.Success(session)
            }
            else -> ExternalQrPollResult.WaitingScan
        }
    }

    private fun parseQqCredentialSession(
        data: JsonObject,
        loginType: Int,
        fallbackUin: String,
        fallbackNick: String,
    ): ExternalAccountSession {
        val strMusicId = data.str("str_musicid").ifBlank {
            data.long("musicid").takeIf { it > 0L }?.toString().orEmpty()
        }.ifBlank { fallbackUin }
        val musicKey = data.str("musickey")
        if (strMusicId.isBlank() || musicKey.isBlank()) {
            val code = data.int("code", -1)
            throw IOException("QQ 音乐登录返回凭证无效 (code=$code)")
        }
        val encryptUin = data.str("encryptUin").ifBlank { data.str("euin") }
        val nick = data.str("nick").ifBlank { fallbackNick }.ifBlank { "QQ音乐用户" }
        val avatar = AvBvConverter.normalizeImageUrl(data.str("headurl"))
        return ExternalAccountSession(
            platformId = ExternalPlatform.QQ_MUSIC.id,
            userId = strMusicId,
            nickname = nick,
            avatarUrl = avatar,
            musicKey = musicKey,
            encryptUin = encryptUin,
            loginType = data.int("loginType", loginType),
        )
    }

    private fun fetchQqUserPlaylists(session: ExternalAccountSession): List<ExternalRemotePlaylist> {
        val gtk = qqHash33(session.musicKey, 5381)
        val payload = buildJsonObject {
            put("comm", buildQqComm(session, gtk))
            put("req_created", buildJsonObject {
                put("module", "music.musicasset.PlaylistBaseRead")
                put("method", "GetPlaylistByUin")
                put("param", buildJsonObject {
                    put("uin", session.userId)
                })
            })
            if (session.encryptUin.isNotBlank()) {
                put("req_fav", buildJsonObject {
                    put("module", "music.musicasset.PlaylistFavRead")
                    put("method", "CgiGetPlaylistFavInfo")
                    put("param", buildJsonObject {
                        put("uin", session.encryptUin)
                        put("offset", 0)
                        put("size", 100)
                    })
                })
            }
        }.toString()

        val root = postQqMusicu(payload, session)
        val result = mutableListOf<ExternalRemotePlaylist>()
        val seenKeys = mutableSetOf<String>()

        // 1. Created playlists (including dirId=201 "我喜欢")
        val createdData = root["req_created"].asObj()?.get("data").asObj()
        val createdCode = root["req_created"].asObj()?.int("code", 0) ?: 0
        if (createdCode == 1000 || createdCode == 104401) {
            throw IOException("QQ 音乐登录已过期，请重新扫码")
        }
        createdData?.get("v_playlist").asArr().orEmpty().forEach { el ->
            val obj = el.asObj() ?: return@forEach
            val tid = obj.long("tid").takeIf { it > 0L } ?: obj.long("id")
            val dirId = obj.int("dirId", obj.int("dirid", 0))
            val songNum = obj.int("songNum", obj.int("songnum", 0))
            val title = obj.str("dirName").ifBlank { obj.str("title") }.ifBlank {
                if (dirId == 201) "我喜欢" else ""
            }
            if (title.isBlank() || (tid <= 0L && dirId <= 0)) return@forEach
            if (songNum <= 0 && dirId != 201) return@forEach
            val dedup = "${tid}_$dirId"
            if (!seenKeys.add(dedup)) return@forEach
            val cover = AvBvConverter.normalizeImageUrl(
                obj.str("picUrl").ifBlank { obj.str("picurl") }.ifBlank { obj.str("bigpicUrl") }
            )
            result += ExternalRemotePlaylist(
                platform = ExternalPlatform.QQ_MUSIC,
                id = tid.toString(),
                name = title,
                coverUrl = cover,
                trackCount = songNum,
                creatorName = obj.str("nick").ifBlank { session.nickname },
                isCreatedByUser = true,
                dirId = dirId,
            )
        }

        // 2. Collected / favorited playlists
        val favData = root["req_fav"].asObj()?.get("data").asObj()
        favData?.get("v_list").asArr().orEmpty().forEach { el ->
            val obj = el.asObj() ?: return@forEach
            val tid = obj.long("tid").takeIf { it > 0L } ?: obj.long("id")
            val dirId = obj.int("dirId", obj.int("dirid", 0))
            val songNum = obj.int("songNum", obj.int("songnum", 0))
            val title = obj.str("title").ifBlank { obj.str("dirName") }
            if (tid <= 0L || title.isBlank() || songNum <= 0) return@forEach
            val dedup = "${tid}_$dirId"
            if (!seenKeys.add(dedup)) return@forEach
            val cover = AvBvConverter.normalizeImageUrl(
                obj.str("picUrl").ifBlank { obj.str("picurl") }.ifBlank { obj.str("logo") }
            )
            result += ExternalRemotePlaylist(
                platform = ExternalPlatform.QQ_MUSIC,
                id = tid.toString(),
                name = title,
                coverUrl = cover,
                trackCount = songNum,
                creatorName = obj.str("nickname").ifBlank { obj.str("nick") },
                isCreatedByUser = false,
                dirId = dirId,
            )
        }

        return result
    }

    private fun fetchQqPlaylistTracks(
        remote: ExternalRemotePlaylist,
        session: ExternalAccountSession,
    ): ImportedPlaylist {
        val gtk = qqHash33(session.musicKey, 5381)
        val disstidLong = remote.id.toLongOrNull() ?: 0L
        val payload = buildJsonObject {
            put("comm", buildQqComm(session, gtk))
            put("req_0", buildJsonObject {
                put("module", "music.srfDissInfo.DissInfo")
                put("method", "CgiGetDiss")
                put("param", buildJsonObject {
                    put("disstid", disstidLong)
                    put("dirid", remote.dirId)
                    put("tag", true)
                    put("song_begin", 0)
                    put("song_num", 150)
                    put("userinfo", true)
                    put("orderlist", true)
                    put("onlysonglist", false)
                    if (session.encryptUin.isNotBlank()) {
                        put("enc_host_uin", session.encryptUin)
                    }
                })
            })
        }.toString()

        val root = postQqMusicu(payload, session)
        val data = root["req_0"].asObj()?.get("data").asObj()
        val songs = data?.get("songlist").asArr().orEmpty().take(300).mapNotNull { el ->
            val s = el.asObj() ?: return@mapNotNull null
            val title = s.str("name").ifBlank { s.str("title") }.ifBlank { s.str("songname") }.trim()
            if (title.isBlank()) return@mapNotNull null
            val artist = s["singer"].asArr().orEmpty()
                .mapNotNull { it.asObj()?.str("name")?.takeIf { n -> n.isNotBlank() } }
                .joinToString(" / ")
            val album = s["album"].asObj()?.str("name").orEmpty().ifBlank { s.str("albumname") }
            val durationSec = s.int("interval")
            ImportedSong(title = title, artist = artist, album = album, durationSec = durationSec)
        }
        if (songs.isEmpty()) throw IOException("歌单「${remote.name}」暂无可同步曲目")
        return ImportedPlaylist(
            platform = ExternalPlatform.QQ_MUSIC,
            id = remote.id.ifBlank { "dir_${remote.dirId}" },
            name = remote.name,
            coverUrl = remote.coverUrl,
            description = "同步自 QQ 音乐",
            songs = songs,
        )
    }

    private fun buildQqComm(session: ExternalAccountSession, gtk: Int): JsonObject = buildJsonObject {
        put("ct", 24)
        put("cv", 4747474)
        put("uin", session.userId.toLongOrNull() ?: 0L)
        put("qq", session.userId)
        put("authst", session.musicKey)
        put("tmeLoginType", session.loginType)
        put("g_tk", gtk)
        put("g_tk_new_20200303", gtk)
        put("format", "json")
        put("inCharset", "utf-8")
        put("outCharset", "utf-8")
        put("notice", 0)
        put("needNewCode", 1)
        put("platform", "yqq.json")
    }

    private fun postQqMusicu(payloadJson: String, session: ExternalAccountSession?): JsonObject {
        val builder = Request.Builder()
            .url("https://u.y.qq.com/cgi-bin/musicu.fcg")
            .header("User-Agent", BiliHttpClient.DESKTOP_UA)
            .header("Referer", "https://y.qq.com/")
            .header("Origin", "https://y.qq.com")
            .post(payloadJson.toRequestBody(jsonMediaType))
        if (session != null && session.musicKey.isNotBlank()) {
            builder.header(
                "Cookie",
                "uin=${session.userId}; qm_keyst=${session.musicKey}; qqmusic_key=${session.musicKey}; tmeLoginType=${session.loginType}",
            )
        }
        return http.externalClient.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("QQ 音乐接口返回 HTTP ${resp.code}")
            json.parseToJsonElement(resp.body?.string().orEmpty()).asObj()
                ?: throw IOException("QQ 音乐数据解析失败")
        }
    }

    // =========================================================================
    // 4. KuGou Music QR Login + Playlists
    // =========================================================================

    private fun createKuGouQr(): ExternalQrSession {
        val ts = (System.currentTimeMillis() / 1000L).toString()
        val params = linkedMapOf(
            "appid" to KUGOU_APPID,
            "clienttime" to ts,
            "clientver" to KUGOU_CLIENTVER,
            "dfid" to "-",
            "mid" to KUGOU_MID,
            "plat" to "4",
            "qrcode_txt" to "https://h5.kugou.com/apps/loginQRCode/html/index.html?appid=$KUGOU_APPID&",
            "srcappid" to KUGOU_SRC_APPID,
            "type" to "1",
            "uuid" to "-",
        )
        params["signature"] = signKuGouWeb(params)
        val urlBuilder = "https://login-user.kugou.com/v2/qrcode".toHttpUrl().newBuilder()
        params.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", BiliHttpClient.DESKTOP_UA)
            .get()
            .build()
        val root = http.externalClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("酷狗获取二维码失败 (HTTP ${resp.code})")
            json.parseToJsonElement(resp.body?.string().orEmpty()).asObj()
                ?: throw IOException("酷狗二维码返回数据异常")
        }
        val data = root["data"].asObj() ?: throw IOException("酷狗二维码获取失败 (${root.int("error_code", -1)})")
        val qrcode = data.str("qrcode")
        if (qrcode.isBlank()) throw IOException("酷狗未返回有效二维码 Key")
        val imgRaw = data.str("qrcode_img")
        val bmp = decodeBase64Png(imgRaw)
            ?: QrCodeGenerator.generate("https://h5.kugou.com/apps/loginQRCode/html/index.html?appid=$KUGOU_APPID&qrcode=$qrcode", 560)
            ?: throw IOException("生成酷狗二维码失败")
        return ExternalQrSession(
            platform = ExternalPlatform.KUGOU,
            qrBitmap = bmp,
            tokenKey = qrcode,
        )
    }

    private fun pollKuGouQr(qrcode: String): ExternalQrPollResult {
        val ts = (System.currentTimeMillis() / 1000L).toString()
        val params = linkedMapOf(
            "appid" to KUGOU_APPID,
            "clienttime" to ts,
            "clientver" to KUGOU_CLIENTVER,
            "dfid" to "-",
            "mid" to KUGOU_MID,
            "plat" to "4",
            "qrcode" to qrcode,
            "srcappid" to KUGOU_SRC_APPID,
            "uuid" to "-",
        )
        params["signature"] = signKuGouWeb(params)
        val urlBuilder = "https://login-user.kugou.com/v2/get_userinfo_qrcode".toHttpUrl().newBuilder()
        params.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", BiliHttpClient.DESKTOP_UA)
            .get()
            .build()
        val root = http.externalClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return ExternalQrPollResult.Error("酷狗扫码轮询失败 (HTTP ${resp.code})")
            json.parseToJsonElement(resp.body?.string().orEmpty()).asObj()
                ?: return ExternalQrPollResult.Error("酷狗扫码状态解析失败")
        }
        val data = root["data"].asObj() ?: return ExternalQrPollResult.Error("酷狗扫码状态异常")
        return when (data.int("status", -1)) {
            1 -> ExternalQrPollResult.WaitingScan
            2 -> ExternalQrPollResult.ScannedWaitingConfirm
            0 -> ExternalQrPollResult.Expired
            4 -> {
                val uid = data.long("userid").takeIf { it > 0L }?.toString()
                    ?: data.str("userid")
                val token = data.str("token")
                if (uid.isBlank() || token.isBlank()) {
                    return ExternalQrPollResult.Error("酷狗未返回有效登录凭证，请重新扫码")
                }
                val nick = data.str("nickname").ifBlank { "酷狗用户" }
                val pic = normalizeKuGouImage(data.str("pic"))
                val session = ExternalAccountSession(
                    platformId = ExternalPlatform.KUGOU.id,
                    userId = uid,
                    nickname = nick,
                    avatarUrl = pic,
                    kugouToken = token,
                )
                saveSession(session)
                ExternalQrPollResult.Success(session)
            }
            else -> ExternalQrPollResult.WaitingScan
        }
    }

    private fun fetchKuGouUserPlaylists(session: ExternalAccountSession): List<ExternalRemotePlaylist> {
        val ts = (System.currentTimeMillis() / 1000L).toString()
        val uidLong = session.userId.toLongOrNull() ?: 0L
        val bodyJson = buildJsonObject {
            put("userid", uidLong)
            put("token", session.kugouToken)
            put("total_ver", 979)
            put("type", 2)
            put("page", 1)
            put("pagesize", 100)
        }.toString()

        val params = linkedMapOf(
            "appid" to KUGOU_APPID,
            "clienttime" to ts,
            "clientver" to KUGOU_CLIENTVER,
            "dfid" to "-",
            "mid" to KUGOU_MID,
            "plat" to "1",
            "token" to session.kugouToken,
            "userid" to session.userId,
            "uuid" to "-",
        )
        params["signature"] = signKuGouAndroid(params, bodyJson)

        val urlBuilder = "https://gateway.kugou.com/v7/get_all_list".toHttpUrl().newBuilder()
        params.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }

        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", BiliHttpClient.DESKTOP_UA)
            .header("x-router", "cloudlist.service.kugou.com")
            .header("dfid", "-")
            .header("mid", KUGOU_MID)
            .header("clienttime", ts)
            .header("kg-rc", "1")
            .header("kg-thash", "5d816a0")
            .header("kg-rec", "1")
            .header("kg-rf", "B9EDA08A64250DEFFBCADDEE00F8F25F")
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()

        val root = http.externalClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("获取酷狗歌单失败 (HTTP ${resp.code})")
            json.parseToJsonElement(resp.body?.string().orEmpty()).asObj()
                ?: throw IOException("酷狗歌单列表解析失败")
        }
        val errCode = root.int("error_code", 0)
        if (errCode == 20017 || errCode == 20018) {
            throw IOException("酷狗登录已过期，请重新扫码")
        }
        val infoArr = root["data"].asObj()?.get("info").asArr().orEmpty()
        val seen = mutableSetOf<String>()
        return infoArr.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val name = obj.str("name").trim()
            val gcid = obj.str("global_collection_id")
            val listId = obj.int("listid", 0)
            val count = obj.int("count", 0)
            // Skip system placeholders like "默认收藏" with 0 songs or empty entries
            if (name.isBlank() || count <= 0) return@mapNotNull null
            if (gcid.isBlank() && listId <= 0) return@mapNotNull null
            val dedupKey = gcid.ifBlank { "list_$listId" }
            if (!seen.add(dedupKey)) return@mapNotNull null
            val createUid = obj.long("list_create_userid").toString()
            ExternalRemotePlaylist(
                platform = ExternalPlatform.KUGOU,
                id = if (listId > 0) listId.toString() else gcid,
                name = name,
                coverUrl = normalizeKuGouImage(obj.str("pic").ifBlank { obj.str("imgurl") }),
                trackCount = count,
                creatorName = obj.str("list_create_username").ifBlank { session.nickname },
                isCreatedByUser = createUid == session.userId || obj.int("source", 1) == 1,
                globalCollectionId = gcid,
            )
        }
    }

    private fun fetchKuGouPlaylistTracks(
        remote: ExternalRemotePlaylist,
        session: ExternalAccountSession,
    ): ImportedPlaylist {
        val gcid = remote.globalCollectionId.ifBlank { remote.id }
        val ts = (System.currentTimeMillis() / 1000L).toString()
        val params = linkedMapOf(
            "appid" to KUGOU_APPID,
            "area_code" to "1",
            "begin_idx" to "0",
            "clienttime" to ts,
            "clientver" to KUGOU_CLIENTVER,
            "dfid" to "-",
            "extend_fields" to "abtags,hot_cmt,popularization",
            "global_collection_id" to gcid,
            "mid" to KUGOU_MID,
            "mode" to "1",
            "pagesize" to "300",
            "personal_switch" to "1",
            "plat" to "1",
            "token" to session.kugouToken,
            "type" to "1",
            "userid" to session.userId,
            "uuid" to "-",
        )
        params["signature"] = signKuGouAndroid(params, "")
        val urlBuilder = "https://gateway.kugou.com/pubsongs/v2/get_other_list_file_nofilt".toHttpUrl().newBuilder()
        params.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }

        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", BiliHttpClient.DESKTOP_UA)
            .header("dfid", "-")
            .header("mid", KUGOU_MID)
            .header("clienttime", ts)
            .header("kg-rc", "1")
            .header("kg-thash", "5d816a0")
            .header("kg-rec", "1")
            .header("kg-rf", "B9EDA08A64250DEFFBCADDEE00F8F25F")
            .get()
            .build()

        val songs = http.externalClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("读取酷狗歌单失败 (HTTP ${resp.code})")
            val root = json.parseToJsonElement(resp.body?.string().orEmpty()).asObj()
                ?: throw IOException("酷狗歌单曲目解析失败")
            val data = root["data"].asObj()
            val arr = data?.get("songs").asArr() ?: data?.get("info").asArr() ?: emptyList()
            arr.take(300).mapNotNull { parseKuGouSong(it.asObj()) }
        }
        if (songs.isEmpty()) throw IOException("歌单「${remote.name}」暂无可同步曲目")
        return ImportedPlaylist(
            platform = ExternalPlatform.KUGOU,
            id = gcid,
            name = remote.name,
            coverUrl = remote.coverUrl,
            description = "同步自酷狗音乐",
            songs = songs,
        )
    }

    private fun parseKuGouSong(obj: JsonObject?): ImportedSong? {
        if (obj == null) return null
        val filename = obj.str("name").ifBlank { obj.str("filename") }.trim()
        val explicitSong = obj.str("songname").ifBlank { obj.str("audio_name") }.trim()
        val explicitSinger = obj.str("singername").ifBlank {
            obj["singerinfo"].asArr().orEmpty()
                .mapNotNull { it.asObj()?.str("name")?.takeIf { n -> n.isNotBlank() } }
                .joinToString(" / ")
        }.trim()

        var title = explicitSong
        var artist = explicitSinger
        if ((title.isBlank() || artist.isBlank()) && filename.isNotBlank()) {
            val sepIdx = filename.indexOf(" - ")
            if (sepIdx > 0) {
                if (artist.isBlank()) artist = filename.substring(0, sepIdx).trim()
                if (title.isBlank()) title = filename.substring(sepIdx + 3).trim()
            } else if (title.isBlank()) {
                title = filename
            }
        }
        if (title.isBlank()) return null
        val album = obj.str("album_name").ifBlank { obj["albuminfo"].asObj()?.str("name").orEmpty() }
        val durationMs = obj.long("timelen")
        val durationSec = if (durationMs > 1000L) (durationMs / 1000L).toInt() else obj.int("duration")
        return ImportedSong(title = title, artist = artist, album = album, durationSec = durationSec)
    }

    // =========================================================================
    // 5. Crypto / Cookie / Image Helpers
    // =========================================================================

    private fun signKuGouWeb(params: Map<String, String>): String {
        val sorted = params.entries.sortedBy { it.key }.joinToString("") { "${it.key}=${it.value}" }
        return md5Hex("$KUGOU_WEB_SALT$sorted$KUGOU_WEB_SALT")
    }

    private fun signKuGouAndroid(params: Map<String, String>, body: String): String {
        val sorted = params.entries.sortedBy { it.key }.joinToString("") { "${it.key}=${it.value}" }
        return md5Hex("$KUGOU_ANDROID_SALT$sorted$body$KUGOU_ANDROID_SALT")
    }

    private fun md5Hex(input: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun qqHash33(str: String, seed: Int = 0): Int {
        var e = seed
        for (ch in str) {
            e += (e shl 5) + ch.code
        }
        return e and 0x7fffffff
    }

    private fun parseSetCookies(headers: List<String>): Map<String, String> {
        val out = linkedMapOf<String, String>()
        headers.forEach { header ->
            val firstPart = header.substringBefore(';').trim()
            val eq = firstPart.indexOf('=')
            if (eq > 0) {
                val k = firstPart.substring(0, eq).trim()
                val v = firstPart.substring(eq + 1).trim()
                if (k.isNotBlank() && v.isNotBlank()) {
                    out[k] = v
                }
            }
        }
        return out
    }

    private fun decodeBase64Png(dataUri: String): Bitmap? {
        if (dataUri.isBlank()) return null
        return runCatching {
            val pure = dataUri.substringAfter("base64,", dataUri).replace("\\/", "/")
            val bytes = Base64.decode(pure, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    private fun normalizeKuGouImage(raw: String): String {
        val trimmed = raw.trim().replace("{size}", "400")
        return AvBvConverter.normalizeImageUrl(trimmed)
    }

    companion object {
        private const val NETEASE_EAPI_KEY = "e82ckenh8dichen8"
        private const val NETEASE_EAPI_UA = "NeteaseMusic 9.0.90/5038 (iPhone; iOS 16.2; zh_CN)"

        private const val KUGOU_APPID = "1005"
        private const val KUGOU_SRC_APPID = "2919"
        private const val KUGOU_CLIENTVER = "20489"
        private const val KUGOU_MID = "21511157a05844bd085308bc76ef3343"
        private const val KUGOU_WEB_SALT = "NVPh5oo715z5DIWAeQlhMDsWXXQV4hwt"
        private const val KUGOU_ANDROID_SALT = "OIlwieks28dk2k092lksi2UIkp"

        private val QQ_PTUI_CB_REGEX = Regex("""ptuiCB\((.*?)\)""")
        private val QQ_ARGS_REGEX = Regex("""'((?:\\.|[^'])*)'""")
        private val QQ_SIGX_REGEX = Regex("""(?:\?|&)ptsigx=(.+?)&s_url""")
        private val QQ_UIN_REGEX = Regex("""(?:\?|&)uin=(.+?)&service""")
        private val WX_UUID_REGEX = Regex("""uuid=(.+?)"""")
        private val WX_STATUS_REGEX = Regex("""window\.wx_errcode=(\d+);window\.wx_code='([^']*)'""")
    }
}
