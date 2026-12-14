package com.bilipure.music.core.network

import android.content.Context
import android.content.SharedPreferences
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Persistent CookieJar for Bilibili domains.
 * Maintains device fingerprint cookies (_uuid, b_lsid, b_nut, buvid3, buvid4, bili_ticket)
 * and user session cookies (SESSDATA, bili_jct, DedeUserID).
 */
class BiliCookieJar(context: Context) : CookieJar {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val store = ConcurrentHashMap<String, String>()
    private val random = SecureRandom()

    init {
        prefs.all.forEach { (k, v) ->
            if (v is String && v.isNotBlank()) {
                store[k] = v
            }
        }
        ensureDeviceIdentityCookies()
    }

    private fun ensureDeviceIdentityCookies() {
        var changed = false
        if (!store.containsKey("_uuid")) {
            store["_uuid"] = generateBiliUuid()
            changed = true
        }
        if (!store.containsKey("b_lsid")) {
            store["b_lsid"] = generateBLsid()
            changed = true
        }
        if (!store.containsKey("b_nut")) {
            store["b_nut"] = (System.currentTimeMillis() / 1000L).toString()
            changed = true
        }
        if (changed) persist()
    }

    private fun generateBiliUuid(): String {
        val raw = UUID.randomUUID().toString().uppercase()
        val tail = (System.currentTimeMillis() % 100000L).toString().padStart(5, '0')
        return "${raw}${tail}infoc"
    }

    private fun generateBLsid(): String {
        val hexChars = "0123456789ABCDEF"
        val sb = StringBuilder(8)
        repeat(8) { sb.append(hexChars[random.nextInt(16)]) }
        val tsHex = java.lang.Long.toHexString(System.currentTimeMillis()).uppercase()
        return "${sb}_${tsHex}"
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        var changed = false
        for (cookie in cookies) {
            if (cookie.value.isBlank() || cookie.expiresAt <= System.currentTimeMillis()) {
                if (store.remove(cookie.name) != null) changed = true
            } else {
                val prev = store.put(cookie.name, cookie.value)
                if (prev != cookie.value) changed = true
            }
        }
        if (changed) persist()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val host = url.host.lowercase()
        if (!isBiliDomain(host)) return emptyList()
        return store.entries.map { (name, value) ->
            Cookie.Builder()
                .name(name)
                .value(value)
                .domain("bilibili.com")
                .path("/")
                .build()
        }
    }

    fun putCookie(name: String, value: String) {
        if (value.isBlank()) return
        store[name] = value
        persist()
    }

    fun getCookie(name: String): String? = store[name]

    fun csrfToken(): String = store["bili_jct"].orEmpty()

    fun dedeUserId(): Long = store["DedeUserID"]?.toLongOrNull() ?: 0L

    fun isLoggedIn(): Boolean = !store["SESSDATA"].isNullOrBlank()

    /**
     * Full cookie header sent to Bilibili audio CDN endpoints.
     * CDN cache misses fall back to origin servers that verify cookies + Referer.
     */
    fun allCookieHeader(): String =
        store.entries.joinToString("; ") { (k, v) -> "$k=$v" }

    /**
     * Clears login session cookies while keeping device fingerprint cookies intact.
     */
    fun clearSessionCookies() {
        val keep = setOf("buvid3", "buvid4", "b_nut", "bili_ticket", "bili_ticket_expires", "_uuid", "b_lsid")
        val keysToRemove = store.keys.filter { it !in keep }
        keysToRemove.forEach { store.remove(it) }
        persist()
    }

    private fun isBiliDomain(host: String): Boolean {
        return host == "bilibili.com" ||
            host.endsWith(".bilibili.com") ||
            host.endsWith(".bilivideo.com") ||
            host.endsWith(".bilivideo.cn") ||
            host.endsWith(".hdslb.com") ||
            host.endsWith(".akamaized.net")
    }

    @Synchronized
    private fun persist() {
        val editor = prefs.edit().clear()
        store.forEach { (k, v) -> editor.putString(k, v) }
        editor.apply()
    }

    companion object {
        private const val PREFS_NAME = "bilipure_cookie_jar"
    }
}
