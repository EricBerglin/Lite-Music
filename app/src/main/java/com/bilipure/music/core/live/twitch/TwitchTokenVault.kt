package com.bilipure.music.core.live.twitch

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore (AES-256-GCM) storage for Twitch OAuth user tokens.
 * - Never writes plaintext `access_token` or `refresh_token` to SharedPreferences or logs.
 * - Supports clean in-memory test implementation via [TwitchSessionStorage].
 */
interface TwitchSessionStorage {
    fun loadSession(): TwitchStoredSession?
    fun saveSession(session: TwitchStoredSession)
    fun clearSession()
    fun loadFollowedCache(userId: String): List<TwitchFollowedChannel>
    fun saveFollowedCache(userId: String, channels: List<TwitchFollowedChannel>)
    fun clearFollowedCache(userId: String)
}

class InMemoryTwitchSessionStorage : TwitchSessionStorage {
    private var session: TwitchStoredSession? = null
    private val followedByUser = LinkedHashMap<String, List<TwitchFollowedChannel>>()
    override fun loadSession(): TwitchStoredSession? = session
    override fun saveSession(session: TwitchStoredSession) { this.session = session }
    override fun clearSession() { session = null }
    override fun loadFollowedCache(userId: String): List<TwitchFollowedChannel> = followedByUser[userId].orEmpty()
    override fun saveFollowedCache(userId: String, channels: List<TwitchFollowedChannel>) { followedByUser[userId] = channels }
    override fun clearFollowedCache(userId: String) { followedByUser.remove(userId) }
}

class AndroidKeystoreTwitchSessionStorage(context: Context) : TwitchSessionStorage {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    override fun loadSession(): TwitchStoredSession? {
        val blob = prefs.getString(KEY_ENCRYPTED_SESSION, null)?.takeIf { it.isNotBlank() } ?: return null
        val decrypted = decryptString(blob) ?: return null
        return runCatching { json.decodeFromString<TwitchStoredSession>(decrypted) }.getOrNull()
    }

    override fun saveSession(session: TwitchStoredSession) {
        val plaintext = json.encodeToString(session)
        val encrypted = encryptString(plaintext) ?: return
        prefs.edit().putString(KEY_ENCRYPTED_SESSION, encrypted).apply()
    }

    override fun clearSession() {
        prefs.edit().remove(KEY_ENCRYPTED_SESSION).apply()
    }

    override fun loadFollowedCache(userId: String): List<TwitchFollowedChannel> {
        val key = followedCacheKey(userId)
        val raw = prefs.getString(key, null)?.takeIf { it.isNotBlank() } ?: return emptyList()
        return runCatching { json.decodeFromString<List<TwitchFollowedChannel>>(raw) }.getOrDefault(emptyList())
    }

    override fun saveFollowedCache(userId: String, channels: List<TwitchFollowedChannel>) {
        val key = followedCacheKey(userId)
        val raw = runCatching { json.encodeToString(channels) }.getOrNull() ?: return
        prefs.edit().putString(key, raw).apply()
    }

    override fun clearFollowedCache(userId: String) {
        prefs.edit().remove(followedCacheKey(userId)).apply()
    }

    private fun followedCacheKey(userId: String): String = "twitch_followed_cache_${userId.trim()}"

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private fun encryptString(plainText: String): String? = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrNull()

    private fun decryptString(encoded: String): String? = runCatching {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        if (combined.size < 16) return null
        val ivLen = combined[0].toInt() and 0xFF
        if (ivLen < 8 || combined.size <= 1 + ivLen) return null
        val iv = combined.copyOfRange(1, 1 + ivLen)
        val ciphertext = combined.copyOfRange(1 + ivLen, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrNull()

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "mikumiku_twitch_oauth_aes_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFS_NAME = "mikumiku_twitch_secure_vault"
        private const val KEY_ENCRYPTED_SESSION = "enc_twitch_session_v1"
    }
}
