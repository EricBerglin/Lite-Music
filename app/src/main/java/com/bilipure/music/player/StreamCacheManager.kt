package com.bilipure.music.player

import android.content.Context
import com.bilipure.music.core.network.BiliHttpClient
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.domain.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * Automatic played-track audio cache stored in `cacheDir/stream_cache`.
 *
 * Every played song is cached automatically so future plays launch instantly from local storage
 * without network latency or screen-off dropouts.
 *
 * Strictly respects the user-configured quota in [AppPreferences.streamCacheLimitMb]:
 * once total cached bytes reach the configured limit, new songs stop being cached while
 * previously cached songs remain intact until the user raises the limit or clears cache.
 */
class StreamCacheManager(
    context: Context,
    private val http: BiliHttpClient,
    private val prefs: AppPreferences,
) {
    data class CachedStream(
        val file: File,
        val qualityId: Int,
        val qualityLabel: String,
    )

    data class CacheStats(
        val trackCount: Int = 0,
        val totalBytes: Long = 0L,
    )

    @Serializable
    private data class CachedTrackMeta(
        val track: Track,
        val qualityLabel: String = "",
        val cachedAtMs: Long = 0L,
    )

    data class CachedTrackEntry(
        val track: Track?,
        val safeKey: String,
        val qualityId: Int,
        val qualityLabel: String,
        val fileSizeBytes: Long,
        val cachedAtMs: Long,
    )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val cacheDir = File(context.cacheDir, "stream_cache").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeKeys = ConcurrentHashMap<String, Boolean>()

    private val _stats = MutableStateFlow(computeStats())
    val stats: StateFlow<CacheStats> = _stats.asStateFlow()

    private val _cachedEntries = MutableStateFlow(loadCachedEntries())
    val cachedEntries: StateFlow<List<CachedTrackEntry>> = _cachedEntries.asStateFlow()

    fun safeKey(uniqueKey: String): String =
        uniqueKey.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private fun safeLabel(label: String): String =
        label.replace(Regex("[^A-Za-z0-9-]"), "").ifBlank { "AAC" }

    private fun metaFileFor(safeTrackKey: String): File =
        File(cacheDir, "$safeTrackKey.meta.json")

    private fun writeTrackMeta(track: Track, qualityLabel: String, cachedAtMs: Long = System.currentTimeMillis()) {
        val meta = CachedTrackMeta(track = track, qualityLabel = qualityLabel, cachedAtMs = cachedAtMs)
        runCatching {
            metaFileFor(safeKey(track.uniqueKey)).writeText(json.encodeToString(meta))
        }
    }

    private fun readTrackMeta(safeTrackKey: String): CachedTrackMeta? {
        val f = metaFileFor(safeTrackKey)
        if (!f.isFile || f.length() <= 2L) return null
        return runCatching {
            json.decodeFromString<CachedTrackMeta>(f.readText())
        }.getOrNull()
    }

    private fun loadCachedEntries(): List<CachedTrackEntry> {
        val audioFiles = cacheDir.listFiles { f ->
            f.isFile && f.name.endsWith(".m4s") && f.length() > MIN_VALID_BYTES
        }.orEmpty()
        if (audioFiles.isEmpty()) return emptyList()

        // Group by track safeKey in case multiple qualities exist; keep most recent file per song
        val grouped = audioFiles.groupBy { f -> f.name.substringBefore("__") }
        return grouped.mapNotNull { (sKey, files) ->
            if (sKey.isBlank()) return@mapNotNull null
            val latestFile = files.maxByOrNull { it.lastModified() } ?: return@mapNotNull null
            val parts = latestFile.name.removeSuffix(".m4s").split("__")
            val qId = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val qLabel = parts.getOrNull(2).orEmpty().ifBlank { "192K" }
            val meta = readTrackMeta(sKey)
            val totalSize = files.sumOf { it.length() }
            val timestamp = maxOf(latestFile.lastModified(), meta?.cachedAtMs ?: 0L)
            CachedTrackEntry(
                track = meta?.track,
                safeKey = sKey,
                qualityId = qId,
                qualityLabel = meta?.qualityLabel?.ifBlank { qLabel } ?: qLabel,
                fileSizeBytes = totalSize,
                cachedAtMs = timestamp,
            )
        }.sortedByDescending { it.cachedAtMs }
    }

    /**
     * Resolves all auto-cached entries into displayable [Track] + cachedAtMs pairs sorted newest-first.
     * For legacy `.m4s` files cached before metadata sidecars existed, matches them against [knownTracks]
     * (history / favorites / playlists) or constructs a clean playable fallback Track from the BV ID.
     */
    fun resolveDisplayTracks(
        entries: List<CachedTrackEntry>,
        knownTracks: List<Track>,
    ): List<Pair<Track, Long>> {
        if (entries.isEmpty()) return emptyList()
        val bySafeKey = HashMap<String, Track>(knownTracks.size)
        val byBvid = HashMap<String, Track>(knownTracks.size)
        knownTracks.forEach { t ->
            bySafeKey.putIfAbsent(safeKey(t.uniqueKey), t)
            if (t.bvid.isNotBlank()) byBvid.putIfAbsent(t.bvid, t)
        }
        return entries.mapNotNull { entry ->
            val resolved = entry.track
                ?: bySafeKey[entry.safeKey]
                ?: entry.safeKey.substringBefore("_").let { bvidPart ->
                    byBvid[bvidPart] ?: if (bvidPart.startsWith("BV", ignoreCase = true) && bvidPart.length >= 10) {
                        val cidPart = entry.safeKey.substringAfter("_", "").toLongOrNull() ?: 0L
                        Track(
                            bvid = bvidPart,
                            cid = cidPart,
                            title = "已缓存音轨 ($bvidPart)",
                            cleanTitle = "已缓存音轨 ($bvidPart)",
                            artist = "B站缓存",
                        )
                    } else null
                }
            resolved?.let { it to entry.cachedAtMs }
        }.sortedByDescending { it.second }
    }

    private fun computeStats(): CacheStats {
        val files = cacheDir.listFiles { f ->
            f.isFile && f.name.endsWith(".m4s") && f.length() > MIN_VALID_BYTES
        }.orEmpty()
        return CacheStats(
            trackCount = files.map { it.name.substringBefore("__") }.distinct().size,
            totalBytes = files.sumOf { it.length() },
        )
    }

    fun refreshStats() {
        _stats.value = computeStats()
        _cachedEntries.value = loadCachedEntries()
    }

    fun getMaxCacheBytes(): Long = prefs.streamCacheLimitMb.value.toLong() * 1024L * 1024L

    fun getTotalCacheSizeBytes(): Long = computeStats().totalBytes

    fun deleteCachedTrack(uniqueKey: String): Boolean {
        val sKey = safeKey(uniqueKey)
        val prefix = "${sKey}__"
        var deletedAny = false
        cacheDir.listFiles()?.forEach { f ->
            if (f.name.startsWith(prefix) || f.name == "$sKey.meta.json") {
                if (runCatching { f.delete() }.getOrDefault(false)) {
                    deletedAny = true
                }
            }
        }
        // Also remove any matching entry by bvid prefix if cid changed
        val bvidPrefix = "${uniqueKey.substringBefore("_")}__"
        if (bvidPrefix != prefix && uniqueKey.startsWith("BV", ignoreCase = true)) {
            cacheDir.listFiles()?.forEach { f ->
                if (f.name.startsWith(bvidPrefix) || f.name == "${uniqueKey.substringBefore("_")}.meta.json") {
                    if (runCatching { f.delete() }.getOrDefault(false)) {
                        deletedAny = true
                    }
                }
            }
        }
        refreshStats()
        return deletedAny
    }

    fun clearAllCache() {
        cacheDir.listFiles()?.forEach { runCatching { it.delete() } }
        activeKeys.clear()
        refreshStats()
    }

    /**
     * Returns a locally cached audio file for [track] if already fully downloaded.
     * When [preferredQualityCode] > 0, prefers matching quality first, then any cached quality.
     */
    fun getCachedStream(track: Track, preferredQualityCode: Int = 0): CachedStream? {
        val sKey = safeKey(track.uniqueKey)
        val prefix = "${sKey}__"
        val matches = cacheDir.listFiles { f ->
            f.isFile && f.name.startsWith(prefix) && f.name.endsWith(".m4s") && f.length() > MIN_VALID_BYTES
        }.orEmpty()
        if (matches.isEmpty()) return null

        val chosen = if (preferredQualityCode > 0) {
            matches.firstOrNull { it.name.contains("__${preferredQualityCode}__") }
                ?: matches.maxByOrNull { it.length() }
        } else {
            matches.maxByOrNull { it.lastModified() }
        } ?: return null

        val parts = chosen.name.removeSuffix(".m4s").split("__")
        val qId = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val qLabel = parts.getOrNull(2).orEmpty().ifBlank { "192K" }
        // Opportunistically backfill metadata sidecar for legacy cached files
        if (!metaFileFor(sKey).exists()) {
            writeTrackMeta(track, qLabel, chosen.lastModified())
            scope.launch { refreshStats() }
        }
        return CachedStream(file = chosen, qualityId = qId, qualityLabel = qLabel)
    }

    /**
     * Automatically caches the full audio track in the background.
     * If the configured cache quota is already reached (or this track would exceed remaining budget),
     * skips caching cleanly WITHOUT deleting previously cached songs.
     */
    fun cacheInBackground(
        track: Track,
        qualityId: Int,
        qualityLabel: String,
        urls: List<String>,
    ) {
        if (urls.isEmpty()) return
        val limitBytes = getMaxCacheBytes()
        if (limitBytes <= 0L) return

        val sKey = safeKey(track.uniqueKey)
        val key = "${sKey}__${qualityId}__${safeLabel(qualityLabel)}"
        val target = File(cacheDir, "$key.m4s")
        if (target.exists() && target.length() > MIN_VALID_BYTES) {
            if (!metaFileFor(sKey).exists()) {
                writeTrackMeta(track, qualityLabel, target.lastModified())
                scope.launch { refreshStats() }
            }
            return
        }

        // Strict non-evicting cap: once full, do NOT cache new songs
        val currentBytes = getTotalCacheSizeBytes()
        if (currentBytes >= limitBytes) return

        if (activeKeys.putIfAbsent(key, true) != null) return

        scope.launch {
            val part = File(cacheDir, "$key.part")
            try {
                cleanOrphanParts()
                val usedNow = getTotalCacheSizeBytes()
                val remainingBudget = (limitBytes - usedNow).coerceAtLeast(0L)
                if (remainingBudget <= MIN_VALID_BYTES) return@launch

                for (url in urls) {
                    val ok = downloadOnceWithinBudget(url, part, remainingBudget)
                    if (ok && part.length() > MIN_VALID_BYTES) {
                        // Re-check quota right before committing
                        if (getTotalCacheSizeBytes() + part.length() > getMaxCacheBytes()) {
                            runCatching { part.delete() }
                            break
                        }
                        if (target.exists()) target.delete()
                        if (!part.renameTo(target)) {
                            part.copyTo(target, overwrite = true)
                            part.delete()
                        }
                        writeTrackMeta(track, qualityLabel, System.currentTimeMillis())
                        refreshStats()
                        break
                    } else {
                        runCatching { part.delete() }
                    }
                }
            } catch (_: Throwable) {
                runCatching { part.delete() }
            } finally {
                activeKeys.remove(key)
            }
        }
    }

    private fun downloadOnceWithinBudget(
        url: String,
        dest: File,
        remainingBudgetBytes: Long,
    ): Boolean {
        val maxAllowed = minOf(MAX_SINGLE_FILE_BYTES, remainingBudgetBytes)
        if (maxAllowed <= MIN_VALID_BYTES) return false
        val req = Request.Builder().url(url).get().build()
        return runCatching {
            http.mediaClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val expectedLen = resp.body?.contentLength() ?: -1L
                // If file exceeds remaining cache space, stop caching without deleting existing songs
                if (expectedLen > maxAllowed) return@use false
                val stream = resp.body?.byteStream() ?: return@use false
                var total = 0L
                FileOutputStream(dest).use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = stream.read(buf)
                        if (read < 0) break
                        total += read
                        if (total > maxAllowed) return@use false
                        out.write(buf, 0, read)
                    }
                    out.flush()
                }
                if (expectedLen > 0L && total < (expectedLen * 0.98).toLong()) {
                    false
                } else {
                    total > MIN_VALID_BYTES
                }
            }
        }.getOrDefault(false)
    }

    private fun cleanOrphanParts() {
        val cutoff = System.currentTimeMillis() - 10 * 60 * 1000L
        cacheDir.listFiles { f -> f.isFile && f.name.endsWith(".part") && f.lastModified() < cutoff }
            ?.forEach { runCatching { it.delete() } }
    }

    companion object {
        private const val MIN_VALID_BYTES = 16L * 1024L
        private const val MAX_SINGLE_FILE_BYTES = 90L * 1024L * 1024L
    }
}
