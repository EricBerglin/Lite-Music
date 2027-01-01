package com.bilipure.music.core.posts

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Merges identical in-flight requests keyed by account, endpoint, params and cursor.
 * The first caller runs the block; later callers await the same result.
 */
class PostRequestCoalescer {
    private data class Flight<T>(val deferred: CompletableDeferred<T>)

    private val flights = ConcurrentHashMap<String, Flight<*>>()
    private val mutex = Mutex()
    private val networkCalls = AtomicInteger(0)
    private val mergedCalls = AtomicInteger(0)

    fun networkCallCount(): Int = networkCalls.get()
    fun mergedCallCount(): Int = mergedCalls.get()

    fun resetStats() {
        networkCalls.set(0)
        mergedCalls.set(0)
    }

    suspend fun <T> run(key: String, block: suspend () -> T): T {
        val existing = flights[key]
        if (existing != null) {
            mergedCalls.incrementAndGet()
            @Suppress("UNCHECKED_CAST")
            return (existing.deferred as CompletableDeferred<T>).await()
        }
        var isOwner = false
        val created: Flight<T> = mutex.withLock {
            val again = flights[key]
            if (again != null) {
                mergedCalls.incrementAndGet()
                @Suppress("UNCHECKED_CAST")
                return@withLock again as Flight<T>
            }
            val flight = Flight(CompletableDeferred<T>())
            flights[key] = flight
            isOwner = true
            flight
        }
        if (!isOwner) {
            return created.deferred.await()
        }
        networkCalls.incrementAndGet()
        return try {
            val value = block()
            created.deferred.complete(value)
            value
        } catch (t: Throwable) {
            created.deferred.completeExceptionally(t)
            throw t
        } finally {
            flights.remove(key, created)
        }
    }

    companion object {
        fun key(ownerMid: Long, endpoint: String, params: String, cursor: String): String =
            "$ownerMid|$endpoint|$params|$cursor"
    }
}
