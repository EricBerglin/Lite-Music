package com.eric.changheng.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Dual-stack DNS with short-lived caching (90s) and IPv4-first ordering on dual-stack mobile networks
 * while retaining full IPv6 fallback addresses. Cleared automatically on network switches.
 */
class DualStackCachingDns(
  private val ttlMs: Long = 90_000L,
) : Dns {
  private data class Entry(val addresses: List<InetAddress>, val expiresAtMs: Long)
  private val cache = ConcurrentHashMap<String, Entry>()

  override fun lookup(hostname: String): List<InetAddress> {
    val now = System.currentTimeMillis()
    cache[hostname]?.let { entry ->
      if (now < entry.expiresAtMs && entry.addresses.isNotEmpty()) {
        return entry.addresses
      }
    }
    val raw = Dns.SYSTEM.lookup(hostname)
    val ordered = raw.sortedByDescending { it is Inet4Address }
    if (ordered.isNotEmpty()) {
      cache[hostname] = Entry(ordered, now + ttlMs)
    }
    return ordered
  }

  fun clear() {
    cache.clear()
  }
}

/**
 * Isolated OkHttp 4 clients tailored for Changheng:
 * - `deepSeekClient`: dedicated pool for DeepSeek AI chat/reasoner API calls
 * - `imageClient`: isolated pool for Coil 2 image loading so image work never starves AI calls
 * - Automatically listens to Wi-Fi <-> 5G default network changes to evict stale sockets & DNS cache
 */
class NetworkClients(context: Context) {

  private val appContext = context.applicationContext
  private val dns = DualStackCachingDns()

  val deepSeekClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .dns(dns)
      .connectionPool(ConnectionPool(4, 3, TimeUnit.MINUTES))
      .connectTimeout(20, TimeUnit.SECONDS)
      .writeTimeout(30, TimeUnit.SECONDS)
      .readTimeout(90, TimeUnit.SECONDS)
      .retryOnConnectionFailure(true)
      .build()
  }

  val imageClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .dns(dns)
      .connectionPool(ConnectionPool(6, 2, TimeUnit.MINUTES))
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .retryOnConnectionFailure(true)
      .build()
  }

  init {
    registerNetworkChangeEviction()
  }

  private fun registerNetworkChangeEviction() {
    runCatching {
      val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
      cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
          evictIdleConnections()
        }

        override fun onLost(network: Network) {
          evictIdleConnections()
        }
      })
    }
  }

  fun evictIdleConnections() {
    dns.clear()
    runCatching { deepSeekClient.connectionPool.evictAll() }
    runCatching { imageClient.connectionPool.evictAll() }
  }
}
