package com.bilipure.music.core.live

import android.webkit.CookieManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URLDecoder

data class LivePlatformAccount(
    val platform: LivePlatform,
    val isLoggedIn: Boolean = false,
    val displayName: String = "",
    val uid: String = "",
)

/**
 * Manages official WebView Cookie sessions for Huya (虎牙), Douyu (斗鱼), and AcFun (A站) live platforms.
 * Never handles or stores user passwords directly — login completes inside each platform's official web page.
 */
object MultiPlatformLiveAuthManager {

    private val _accounts = MutableStateFlow<Map<LivePlatform, LivePlatformAccount>>(emptyMap())
    val accounts: StateFlow<Map<LivePlatform, LivePlatformAccount>> = _accounts.asStateFlow()

    fun refreshAll() {
        val next = LinkedHashMap<LivePlatform, LivePlatformAccount>()
        listOf(LivePlatform.DOUYIN, LivePlatform.HUYA, LivePlatform.DOUYU, LivePlatform.ACFUN).forEach { p ->
            next[p] = inspectPlatformCookie(p)
        }
        _accounts.value = next
    }

    fun refresh(platform: LivePlatform): LivePlatformAccount {
        val info = inspectPlatformCookie(platform)
        _accounts.value = _accounts.value.toMutableMap().apply { put(platform, info) }
        return info
    }

    fun getCookieHeader(platform: LivePlatform): String {
        val domains = domainsFor(platform)
        val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return ""
        return domains.mapNotNull { cm.getCookie(it)?.takeIf { c -> c.isNotBlank() } }
            .firstOrNull()
            .orEmpty()
    }

    fun loginUrlFor(platform: LivePlatform): String = when (platform) {
        LivePlatform.DOUYIN -> "https://www.douyin.com/user/self"
        LivePlatform.HUYA -> "https://i.huya.com/"
        LivePlatform.DOUYU -> "https://passport.douyu.com/member/login?client_id=1&state=https%3A%2F%2Fm.douyu.com%2F"
        LivePlatform.ACFUN -> "https://www.acfun.cn/login/"
        else -> ""
    }

    fun logout(platform: LivePlatform) {
        runCatching {
            val cm = CookieManager.getInstance()
            domainsFor(platform).forEach { domain ->
                val raw = cm.getCookie(domain).orEmpty()
                raw.split(';').forEach { pair ->
                    val name = pair.substringBefore('=').trim()
                    if (name.isNotBlank()) {
                        cm.setCookie(domain, "$name=; Max-Age=0; Path=/")
                    }
                }
            }
            cm.flush()
        }
        _accounts.value = _accounts.value.toMutableMap().apply {
            put(platform, LivePlatformAccount(platform = platform, isLoggedIn = false))
        }
    }

    private fun domainsFor(platform: LivePlatform): List<String> = when (platform) {
        LivePlatform.DOUYIN -> listOf("https://live.douyin.com", "https://www.douyin.com", "https://sso.douyin.com", "https://douyin.com")
        LivePlatform.HUYA -> listOf("https://i.huya.com", "https://www.huya.com", "https://m.huya.com", "https://huya.com")
        LivePlatform.DOUYU -> listOf("https://www.douyu.com", "https://m.douyu.com", "https://passport.douyu.com")
        LivePlatform.ACFUN -> listOf("https://www.acfun.cn", "https://m.acfun.cn", "https://live.acfun.cn")
        else -> emptyList()
    }

    private fun inspectPlatformCookie(platform: LivePlatform): LivePlatformAccount {
        val cm = runCatching { CookieManager.getInstance() }.getOrNull()
            ?: return LivePlatformAccount(platform = platform, isLoggedIn = false)
        val merged = LinkedHashMap<String, String>()
        domainsFor(platform).forEach { d ->
            cm.getCookie(d).orEmpty().split(';').forEach { part ->
                val idx = part.indexOf('=')
                if (idx > 0) {
                    val k = part.substring(0, idx).trim()
                    val v = part.substring(idx + 1).trim()
                    if (v.isNotBlank()) merged[k] = v
                }
            }
        }
        return when (platform) {
            LivePlatform.DOUYIN -> {
                val sid = merged["sessionid"].orEmpty().ifBlank { merged["sessionid_ss"].orEmpty() }
                val uid = merged["uid_tt"].orEmpty().ifBlank { merged["uid_tt_ss"].orEmpty() }
                val authStatus = merged["passport_auth_status"].orEmpty()
                val loggedIn = sid.isNotBlank() || uid.isNotBlank() || authStatus.isNotBlank()
                LivePlatformAccount(
                    platform = platform,
                    isLoggedIn = loggedIn,
                    displayName = if (loggedIn) "抖音用户" else "",
                    uid = uid.ifBlank { sid.take(10) },
                )
            }
            LivePlatform.HUYA -> {
                val uid = merged["yyuid"].orEmpty().ifBlank { merged["udb_uid"].orEmpty() }
                val loggedIn = uid.isNotBlank() && uid != "0"
                val rawNick = merged["username"].orEmpty().ifBlank { merged["udb_biztoken"].orEmpty().take(0) }
                val decodedNick = runCatching { URLDecoder.decode(rawNick, "UTF-8") }.getOrDefault(rawNick)
                LivePlatformAccount(
                    platform = platform,
                    isLoggedIn = loggedIn,
                    displayName = if (loggedIn) decodedNick.ifBlank { "虎牙用户" } else "",
                    uid = uid,
                )
            }
            LivePlatform.DOUYU -> {
                val uid = merged["acf_uid"].orEmpty()
                val auth = merged["acf_auth"].orEmpty()
                val loggedIn = uid.isNotBlank() && auth.isNotBlank()
                val rawNick = merged["acf_nickname"].orEmpty().ifBlank { merged["acf_username"].orEmpty() }
                val decodedNick = runCatching { URLDecoder.decode(rawNick, "UTF-8") }.getOrDefault(rawNick)
                LivePlatformAccount(
                    platform = platform,
                    isLoggedIn = loggedIn,
                    displayName = if (loggedIn) decodedNick.ifBlank { "斗鱼用户" } else "",
                    uid = uid,
                )
            }
            LivePlatform.ACFUN -> {
                val authKey = merged["auth_key"].orEmpty()
                val passToken = merged["acPasstoken"].orEmpty()
                val loggedIn = authKey.isNotBlank() && passToken.isNotBlank()
                val rawNick = merged["ac_username"].orEmpty()
                val decodedNick = runCatching { URLDecoder.decode(rawNick, "UTF-8") }.getOrDefault(rawNick)
                LivePlatformAccount(
                    platform = platform,
                    isLoggedIn = loggedIn,
                    displayName = if (loggedIn) decodedNick.ifBlank { "A站用户" } else "",
                    uid = authKey,
                )
            }
            else -> LivePlatformAccount(platform = platform, isLoggedIn = false)
        }
    }
}
