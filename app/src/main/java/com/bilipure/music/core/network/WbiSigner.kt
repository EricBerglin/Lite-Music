package com.bilipure.music.core.network

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class WbiKeys(
    val imgKey: String,
    val subKey: String,
    val mixinKey: String,
    val fetchedAtMs: Long,
)

/**
 * Implements Bilibili's WBI request signing and WebTicket HMAC-SHA256 helper.
 */
class WbiSigner(
    private val keyFetcher: suspend (force: Boolean) -> WbiKeys?,
    private val ttlMs: Long = 6L * 60L * 60L * 1000L,
) {
    private val mutex = Mutex()
    @Volatile
    private var cached: WbiKeys? = null
    @Volatile
    private var bustNext: Boolean = false

    fun seedKeys(imgKey: String, subKey: String) {
        if (imgKey.length + subKey.length < 64) return
        cached = WbiKeys(
            imgKey = imgKey,
            subKey = subKey,
            mixinKey = mixinKeyOf(imgKey, subKey),
            fetchedAtMs = System.currentTimeMillis(),
        )
        bustNext = false
    }

    fun invalidate() {
        cached = null
        bustNext = true
    }

    suspend fun signParams(
        params: Map<String, String>,
        forceRefresh: Boolean = false,
    ): String {
        val keys = getKeys(forceRefresh) ?: return encodeUnsigned(params)
        val wts = System.currentTimeMillis() / 1000L
        return signWithKeys(params, keys.mixinKey, wts)
    }

    private suspend fun getKeys(force: Boolean): WbiKeys? {
        val now = System.currentTimeMillis()
        val current = cached
        if (!force && !bustNext && current != null && (now - current.fetchedAtMs) < ttlMs) {
            return current
        }
        return mutex.withLock {
            val recheck = cached
            val shouldBust = force || bustNext
            if (!shouldBust && recheck != null && (System.currentTimeMillis() - recheck.fetchedAtMs) < ttlMs) {
                return@withLock recheck
            }
            val fetched = keyFetcher(shouldBust)
            if (fetched != null) {
                cached = fetched
                bustNext = false
            }
            fetched ?: cached
        }
    }

    companion object {
        private val MIXIN_KEY_ENC_TAB = intArrayOf(
            46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
            27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
            37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4,
            22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34, 44, 52,
        )

        private val RESERVED_FILTER = Regex("[!'()*]")

        fun extractKeyFromUrl(url: String?): String? {
            if (url.isNullOrBlank()) return null
            val fileName = url.substringAfterLast('/')
            val key = fileName.substringBefore('.')
            return key.ifBlank { null }
        }

        fun mixinKeyOf(imgKey: String, subKey: String): String {
            val raw = imgKey + subKey
            require(raw.length >= 64) { "Invalid WBI key length: ${raw.length}" }
            return buildString(32) {
                for (i in 0 until 32) {
                    append(raw[MIXIN_KEY_ENC_TAB[i]])
                }
            }
        }

        fun signWithKeys(
            params: Map<String, String>,
            mixinKey: String,
            wts: Long,
        ): String {
            val merged = LinkedHashMap<String, String>(params.size + 1)
            params.forEach { (k, v) -> merged[k] = v }
            merged["wts"] = wts.toString()

            val sortedQuery = merged.keys.sorted().joinToString("&") { key ->
                val filtered = RESERVED_FILTER.replace(merged[key].orEmpty(), "")
                "${encodeUriComponent(key)}=${encodeUriComponent(filtered)}"
            }
            val wRid = md5Hex(sortedQuery + mixinKey)
            return "$sortedQuery&w_rid=$wRid"
        }

        fun encodeUnsigned(params: Map<String, String>): String =
            params.entries.joinToString("&") { (k, v) ->
                "${encodeUriComponent(k)}=${encodeUriComponent(v)}"
            }

        private fun encodeUriComponent(value: String): String =
            URLEncoder.encode(value, StandardCharsets.UTF_8.name())
                .replace("+", "%20")
                .replace("%7E", "~")

        fun md5Hex(input: String): String {
            val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(StandardCharsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun webTicketHexSign(tsSeconds: Long, secretKey: String = "XgwSnGZ1p"): String {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(secretKey.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
            val bytes = mac.doFinal("ts$tsSeconds".toByteArray(StandardCharsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
