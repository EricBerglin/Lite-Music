package com.bilipure.music.core.network

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger

class NetworkResilienceTest {

    @Test
    fun smartDualStackDnsOrdersIpv4FirstCachesAndFallsBackOnTransientFailure() {
        val calls = AtomicInteger(0)
        var nowMs = 1_000_000L
        var shouldFail = false

        val v6 = InetAddress.getByName("2409:8938:68e:13c::1")
        val v4 = InetAddress.getByName("119.29.29.29")

        val fakeDelegate = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                calls.incrementAndGet()
                if (shouldFail) throw UnknownHostException("Transient DNS outage")
                return listOf(v6, v4)
            }
        }

        val dns = SmartDualStackDns(
            delegate = fakeDelegate,
            ttlMs = 180_000L,
            staleMaxMs = 900_000L,
            clockMs = { nowMs },
        )

        // First lookup resolves and orders IPv4 ahead of IPv6 (keeping both!)
        val res1 = dns.lookup("api.bilibili.com")
        assertEquals(2, res1.size)
        assertTrue(res1[0] is Inet4Address)
        assertTrue(res1[1] is Inet6Address)
        assertEquals(1, calls.get())

        // Second lookup within TTL hits cache (0 delegate calls)
        nowMs += 60_000L
        val res2 = dns.lookup("api.bilibili.com")
        assertEquals(res1, res2)
        assertEquals(1, calls.get())

        // After TTL expires + transient DNS failure -> stale-while-error fallback returns last known good IPs
        nowMs += 200_000L
        shouldFail = true
        val res3 = dns.lookup("api.bilibili.com")
        assertEquals(res1, res3)
        assertEquals(2, calls.get())

        // Eviction clears cache immediately (e.g. WiFi <-> Cellular switch)
        dns.evictAll()
        assertEquals(0, dns.cacheSize())
    }

    @Test
    fun requestCoalescerMergesConcurrentIdenticalRequestsIntoSingleExecution() = runBlocking {
        val coalescer = RequestCoalescer<String, String>()
        val executions = AtomicInteger(0)

        val results = (1..8).map {
            async {
                coalescer.execute("same_api_key") {
                    executions.incrementAndGet()
                    delay(60L)
                    "shared_payload"
                }
            }
        }.awaitAll()

        assertEquals(8, results.size)
        assertTrue(results.all { it == "shared_payload" })
        assertEquals("8 concurrent identical requests must coalesce into 1 execution", 1, executions.get())
        assertEquals(0, coalescer.inFlightCount())
    }
}
