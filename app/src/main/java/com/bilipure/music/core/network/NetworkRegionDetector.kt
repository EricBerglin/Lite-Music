package com.bilipure.music.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Lightweight, privacy-safe international network reachability detector.
 * - Probes `https://www.youtube.com/generate_204` with a strict 2.5s timeout (no cookies, no personal data).
 * - On Mainland China direct networks (where YouTube/Twitch are unreachable), `isInternationalAvailable`
 *   stays `false` so YouTube and Twitch entries are cleanly hidden.
 * - Re-checks automatically on screen entry when the cached probe is older than 90 seconds, so turning
 *   a VPN/proxy on or off seamlessly shows/hides YouTube & Twitch without restarting the app.
 */
object NetworkRegionDetector {

    private const val PROBE_URL = "https://www.youtube.com/generate_204"
    private const val CACHE_TTL_MS = 90_000L

    private val probeClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .callTimeout(3000, TimeUnit.MILLISECONDS)
        .followRedirects(false)
        .build()

    private val _isInternationalAvailable = MutableStateFlow(false)
    val isInternationalAvailable: StateFlow<Boolean> = _isInternationalAvailable.asStateFlow()

    @Volatile
    private var lastCheckedAtMs: Long = 0L

    @Volatile
    private var checking: Boolean = false

    suspend fun refreshIfStale(force: Boolean = false): Boolean {
        val now = System.currentTimeMillis()
        if (!force && lastCheckedAtMs > 0L && (now - lastCheckedAtMs) < CACHE_TTL_MS) {
            return _isInternationalAvailable.value
        }
        if (checking) return _isInternationalAvailable.value
        checking = true
        return try {
            val reachable = withContext(Dispatchers.IO) {
                runCatching {
                    val req = Request.Builder()
                        .url(PROBE_URL)
                        .head()
                        .build()
                    probeClient.newCall(req).execute().use { resp ->
                        resp.code in 200..399
                    }
                }.getOrDefault(false)
            }
            _isInternationalAvailable.value = reachable
            lastCheckedAtMs = System.currentTimeMillis()
            reachable
        } finally {
            checking = false
        }
    }
}
