package com.bilipure.music.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

/**
 * Dual-stack IPv4/IPv6 DNS resolver with TTL caching and stale-while-error fallback:
 * - Caches resolved addresses for [ttlMs] (default 3 minutes) to cut repeated DNS latency on mobile networks
 * - Orders IPv4 ahead of IPv6 on dual-stack hosts for Mainland China CDN reliability while keeping IPv6
 *   available for IPv6-only networks (never drops IPv6!)
 * - On transient DNS failure during WiFi<->5G handoff, falls back to stale entries up to [staleMaxMs] (15 min)
 * - Supports [evictAll] on network switch so new interface routes take effect immediately.
 */
class SmartDualStackDns(
    private val delegate: Dns = Dns.SYSTEM,
    private val ttlMs: Long = 3L * 60_000L,
    private val staleMaxMs: Long = 15L * 60_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) : Dns {

    private data class CacheEntry(
        val addresses: List<InetAddress>,
        val resolvedAtMs: Long,
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    /**
     * When a VPN/proxy (e.g. Clash/Mihomo/Sing-box TUN with Fake-IP) is active, bypass DNS caching
     * so dynamic Fake-IP mappings and proxy route switches take effect immediately.
     */
    @Volatile
    var bypassCache: Boolean = false

    override fun lookup(hostname: String): List<InetAddress> {
        if (bypassCache) {
            val raw = delegate.lookup(hostname)
            if (raw.isEmpty()) throw UnknownHostException("Empty DNS result for $hostname")
            return orderDualStack(raw)
        }

        val key = hostname.lowercase()
        val now = clockMs()
        val cached = cache[key]
        if (cached != null && (now - cached.resolvedAtMs) <= ttlMs && cached.addresses.isNotEmpty()) {
            return cached.addresses
        }

        return try {
            val raw = delegate.lookup(hostname)
            if (raw.isEmpty()) throw UnknownHostException("Empty DNS result for $hostname")
            val ordered = orderDualStack(raw)
            if (ordered.none { isSyntheticOrProxyIp(it) }) {
                cache[key] = CacheEntry(ordered, now)
            }
            ordered
        } catch (e: UnknownHostException) {
            // Transient DNS outage fallback: reuse recent known-good IPs if not too old
            if (cached != null && (now - cached.resolvedAtMs) <= staleMaxMs && cached.addresses.isNotEmpty()) {
                cached.addresses
            } else {
                throw e
            }
        }
    }

    private fun isSyntheticOrProxyIp(addr: InetAddress): Boolean {
        if (addr.isLoopbackAddress || addr.isLinkLocalAddress) return true
        val bytes = addr.address
        // RFC 2544 198.18.0.0/15 (commonly used as Fake-IP pool by Clash/Mihomo/Sing-box)
        if (bytes.size == 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 198 && (b1 == 18 || b1 == 19)) return true
        }
        return false
    }

    fun evictAll() {
        cache.clear()
    }

    fun cacheSize(): Int = cache.size

    companion object {
        /**
         * Interleaves IPv4 first, then IPv6 (preserving relative order within each family).
         * Keeps IPv6 intact so IPv6-only networks work seamlessly while preventing broken IPv6 blackholes
         * from stalling dual-stack Chinese mobile connections.
         */
        fun orderDualStack(addresses: List<InetAddress>): List<InetAddress> {
            val v4 = ArrayList<InetAddress>(addresses.size)
            val v6 = ArrayList<InetAddress>(addresses.size)
            for (addr in addresses) {
                when (addr) {
                    is Inet4Address -> v4 += addr
                    is Inet6Address -> v6 += addr
                    else -> v4 += addr
                }
            }
            if (v4.isEmpty()) return v6
            if (v6.isEmpty()) return v4
            return v4 + v6
        }
    }
}

/**
 * Bounded exponential-backoff retry interceptor for idempotent GET requests on transient IO / 5xx errors.
 * Never retries POST/mutations, never retries 4xx (like 412 risk control), and never loops infinitely.
 */
class TransientRetryInterceptor(
    private val maxRetries: Int = 2,
    private val baseDelayMs: Long = 220L,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!request.method.equals("GET", ignoreCase = true)) {
            return chain.proceed(request)
        }

        var attempt = 0
        var lastException: IOException? = null
        while (attempt <= maxRetries) {
            try {
                val response = chain.proceed(request)
                if (response.code !in 502..504 || attempt == maxRetries) {
                    return response
                }
                response.close()
            } catch (ioe: IOException) {
                lastException = ioe
                if (attempt == maxRetries || chain.call().isCanceled()) {
                    throw ioe
                }
            }
            attempt++
            val backoff = min(baseDelayMs * (1L shl (attempt - 1)), 1_200L)
            try {
                Thread.sleep(backoff)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                throw lastException ?: IOException("Interrupted during retry")
            }
        }
        throw lastException ?: IOException("Retry exhausted for ${request.url}")
    }
}

/**
 * Coalesces concurrent identical in-flight async requests so duplicate simultaneous calls
 * share a single network round-trip.
 */
class RequestCoalescer<K : Any, V> {
    private val inFlight = ConcurrentHashMap<K, CompletableDeferred<V>>()

    suspend fun execute(key: K, block: suspend () -> V): V {
        val newDeferred = CompletableDeferred<V>()
        val existing = inFlight.putIfAbsent(key, newDeferred)
        if (existing != null) {
            return existing.await()
        }
        return try {
            val result = block()
            newDeferred.complete(result)
            result
        } catch (t: Throwable) {
            newDeferred.completeExceptionally(t)
            throw t
        } finally {
            inFlight.remove(key, newDeferred)
        }
    }

    fun inFlightCount(): Int = inFlight.size
}

/**
 * Event-driven ConnectivityManager observer (zero polling, zero WakeLock) that tracks online/WiFi status
 * and triggers [onNetworkChanged] when switching between WiFi and Cellular so stale OkHttp sockets
 * and DNS caches are evicted immediately.
 */
class NetworkMonitor(
    context: Context,
    private val onNetworkChanged: () -> Unit,
    private val onVpnStateChanged: (Boolean) -> Unit = {},
) {
    private val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val _isOnline = MutableStateFlow(true)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _isWifi = MutableStateFlow(false)
    val isWifi: StateFlow<Boolean> = _isWifi.asStateFlow()

    private val _isUnmetered = MutableStateFlow(false)
    val isUnmetered: StateFlow<Boolean> = _isUnmetered.asStateFlow()

    private val _isVpnActive = MutableStateFlow(false)
    val isVpnActive: StateFlow<Boolean> = _isVpnActive.asStateFlow()

    @Volatile
    private var lastNetworkHandle: Long = -1L

    @Volatile
    private var lastVpnActive: Boolean? = null

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val handle = network.networkHandle
            val switched = lastNetworkHandle != -1L && lastNetworkHandle != handle
            lastNetworkHandle = handle
            val vpnToggled = updateCapabilities(network)
            if (switched || vpnToggled) onNetworkChanged()
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val vpnToggled = updateCapabilities(network, caps)
            if (vpnToggled) onNetworkChanged()
        }

        override fun onLost(network: Network) {
            val vpnToggled = refreshCurrentState()
            if (vpnToggled) onNetworkChanged()
        }
    }

    fun start() {
        val manager = cm ?: return
        refreshCurrentState()
        runCatching {
            // Default network callback tracks WiFi <-> Cellular AND VPN/proxy switches accurately
            manager.registerDefaultNetworkCallback(callback)
        }.onFailure {
            runCatching {
                val req = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                    .build()
                manager.registerNetworkCallback(req, callback)
            }
        }
    }

    private fun detectAnyVpnActive(capsHint: NetworkCapabilities? = null): Boolean {
        if (capsHint?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) return true
        val manager = cm ?: return false
        val activeCaps = runCatching { manager.activeNetwork?.let { manager.getNetworkCapabilities(it) } }.getOrNull()
        if (activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) return true
        @Suppress("DEPRECATION")
        return runCatching {
            manager.allNetworks.any { net ->
                manager.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
        }.getOrDefault(false)
    }

    private fun refreshCurrentState(): Boolean {
        val manager = cm ?: return false
        val active = manager.activeNetwork
        if (active == null) {
            _isOnline.value = false
            _isWifi.value = false
            _isUnmetered.value = false
            val vpnNow = detectAnyVpnActive()
            return applyVpnState(vpnNow)
        }
        lastNetworkHandle = active.networkHandle
        return updateCapabilities(active)
    }

    private fun updateCapabilities(network: Network, providedCaps: NetworkCapabilities? = null): Boolean {
        val caps = providedCaps ?: cm?.getNetworkCapabilities(network)
        val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val unmetered = wifi || caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
        val vpnNow = detectAnyVpnActive(caps)
        _isOnline.value = online
        _isWifi.value = wifi
        _isUnmetered.value = unmetered
        return applyVpnState(vpnNow)
    }

    private fun applyVpnState(vpnNow: Boolean): Boolean {
        _isVpnActive.value = vpnNow
        val prev = lastVpnActive
        lastVpnActive = vpnNow
        if (prev == null || prev != vpnNow) {
            onVpnStateChanged(vpnNow)
        }
        return prev != null && prev != vpnNow
    }
}
