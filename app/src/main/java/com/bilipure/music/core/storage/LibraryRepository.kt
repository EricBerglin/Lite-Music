package com.bilipure.music.core.storage

import com.bilipure.music.domain.model.Playlist
import com.bilipure.music.domain.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Single source of truth for user's local library:
 * Liked Songs, Play History, Local Playlists, Offline Cache records, and Taste Profile.
 */
class LibraryRepository(
    private val db: BiliPureDatabase,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _favorites = MutableStateFlow<List<Track>>(emptyList())
    val favorites: StateFlow<List<Track>> = _favorites.asStateFlow()

    private val _favoriteKeys = MutableStateFlow<Set<String>>(emptySet())
    val favoriteKeys: StateFlow<Set<String>> = _favoriteKeys.asStateFlow()

    private val _history = MutableStateFlow<List<Track>>(emptyList())
    val history: StateFlow<List<Track>> = _history.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _offlineRecords = MutableStateFlow<List<OfflineRecord>>(emptyList())
    val offlineRecords: StateFlow<List<OfflineRecord>> = _offlineRecords.asStateFlow()

    private val _offlineMap = MutableStateFlow<Map<String, OfflineRecord>>(emptyMap())
    val offlineMap: StateFlow<Map<String, OfflineRecord>> = _offlineMap.asStateFlow()

    var onFavoritesMutated: ((List<Track>) -> Unit)? = null

    init {
        refreshAll()
    }

    fun refreshAll() {
        scope.launch {
            val favs = db.getFavorites()
            _favorites.value = favs
            _favoriteKeys.value = favs.map { it.uniqueKey }.toSet()

            _history.value = db.getHistory()
            _playlists.value = db.getPlaylists()

            val offline = db.getOfflineRecords().filter { File(it.filePath).exists() }
            _offlineRecords.value = offline
            _offlineMap.value = offline.associateBy { it.track.uniqueKey }
        }
    }

    fun isFavorite(track: Track): Boolean = track.uniqueKey in _favoriteKeys.value

    fun toggleFavorite(track: Track) {
        scope.launch {
            if (track.uniqueKey in _favoriteKeys.value) {
                db.removeFavorite(track.uniqueKey)
            } else {
                db.upsertFavorite(track)
                recordTasteSignal(track, weight = 3.0)
            }
            val favs = db.getFavorites()
            _favorites.value = favs
            _favoriteKeys.value = favs.map { it.uniqueKey }.toSet()
            onFavoritesMutated?.invoke(favs)
        }
    }

    suspend fun importFavorites(tracks: List<Track>): Int = withContext(Dispatchers.IO) {
        if (tracks.isEmpty()) return@withContext 0
        val existingKeys = db.getFavorites().mapTo(HashSet()) { it.uniqueKey }
        var added = 0
        for (track in tracks) {
            if (track.bvid.isBlank()) continue
            if (existingKeys.add(track.uniqueKey)) {
                db.upsertFavorite(track)
                added += 1
            }
        }
        if (added > 0) {
            val favs = db.getFavorites()
            _favorites.value = favs
            _favoriteKeys.value = favs.map { it.uniqueKey }.toSet()
        }
        added
    }

    fun recordPlay(track: Track) {
        scope.launch {
            db.recordHistory(track)
            recordTasteSignal(track, weight = 1.2)
            _history.value = db.getHistory()
        }
    }

    fun clearHistory() {
        scope.launch {
            db.clearHistory()
            _history.value = emptyList()
        }
    }

    suspend fun createPlaylist(
        name: String,
        description: String = "",
        initialTracks: List<Track> = emptyList(),
        isBiliSynced: Boolean = false,
        biliMediaId: Long = 0L,
    ): Long = withContext(Dispatchers.IO) {
        val cover = initialTracks.firstOrNull { it.coverUrl.isNotBlank() }?.coverUrl.orEmpty()
        val id = db.createPlaylist(name, description, cover, isBiliSynced, biliMediaId)
        if (initialTracks.isNotEmpty()) {
            db.addTracksToPlaylist(id, initialTracks)
        }
        _playlists.value = db.getPlaylists()
        id
    }

    /**
     * Creates or updates a local playlist in 「我的自建歌单」 when syncing playlists
     * from NetEase / QQ Music / KuGou so re-syncing the same playlist appends cleanly
     * without duplicating playlist cards.
     */
    suspend fun upsertSyncedPlaylist(
        name: String,
        description: String,
        coverUrl: String,
        tracks: List<Track>,
    ): Long = withContext(Dispatchers.IO) {
        val cleanName = name.trim().ifBlank { "同步歌单" }
        val existing = db.getPlaylists().firstOrNull {
            it.name.equals(cleanName, ignoreCase = true) && !it.isBiliSynced
        }
        val id = if (existing != null) {
            if (tracks.isNotEmpty()) {
                db.addTracksToPlaylist(existing.id, tracks)
            }
            existing.id
        } else {
            val effectiveCover = coverUrl.ifBlank {
                tracks.firstOrNull { it.coverUrl.isNotBlank() }?.coverUrl.orEmpty()
            }
            val newId = db.createPlaylist(cleanName, description, effectiveCover, isBiliSynced = false, biliMediaId = 0L)
            if (tracks.isNotEmpty()) {
                db.addTracksToPlaylist(newId, tracks)
            }
            newId
        }
        _playlists.value = db.getPlaylists()
        id
    }

    fun renamePlaylist(playlistId: Long, newName: String, newDesc: String = "") {
        scope.launch {
            db.renamePlaylist(playlistId, newName, newDesc)
            _playlists.value = db.getPlaylists()
        }
    }

    fun deletePlaylist(playlistId: Long) {
        scope.launch {
            db.deletePlaylist(playlistId)
            _playlists.value = db.getPlaylists()
        }
    }

    suspend fun getPlaylistTracks(playlistId: Long): List<Track> = withContext(Dispatchers.IO) {
        db.getPlaylistTracks(playlistId)
    }

    fun addTrackToPlaylist(playlistId: Long, track: Track) {
        scope.launch {
            db.addTrackToPlaylist(playlistId, track)
            _playlists.value = db.getPlaylists()
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, uniqueKey: String) {
        scope.launch {
            db.removeTrackFromPlaylist(playlistId, uniqueKey)
            _playlists.value = db.getPlaylists()
        }
    }

    fun saveOfflineRecord(record: OfflineRecord) {
        scope.launch {
            db.upsertOfflineRecord(record)
            reloadOffline()
        }
    }

    fun deleteOfflineRecord(uniqueKey: String) {
        scope.launch {
            _offlineMap.value[uniqueKey]?.let { rec ->
                runCatching { File(rec.filePath).delete() }
            }
            db.removeOfflineRecord(uniqueKey)
            reloadOffline()
        }
    }

    fun clearAllOffline() {
        scope.launch {
            _offlineRecords.value.forEach { rec ->
                runCatching { File(rec.filePath).delete() }
            }
            db.clearOfflineRecords()
            reloadOffline()
        }
    }

    fun getOfflineFile(track: Track): File? {
        val rec = _offlineMap.value[track.uniqueKey] ?: return null
        val f = File(rec.filePath)
        return if (f.exists() && f.length() > 1024L) f else null
    }

    fun totalOfflineSizeBytes(): Long =
        _offlineRecords.value.sumOf { it.fileSizeBytes }

    suspend fun getTopTasteWeights(): Map<String, Double> = withContext(Dispatchers.IO) {
        db.getTopTasteWeights()
    }

    private fun reloadOffline() {
        val offline = db.getOfflineRecords().filter { File(it.filePath).exists() }
        _offlineRecords.value = offline
        _offlineMap.value = offline.associateBy { it.track.uniqueKey }
    }

    private fun recordTasteSignal(track: Track, weight: Double) {
        val tokens = extractTasteTokens(track)
        db.bumpTasteTokens(tokens, weight)
    }

    companion object {
        fun extractTasteTokens(track: Track): List<String> {
            val tokens = mutableListOf<String>()
            if (track.artist.isNotBlank()) {
                tokens += "ar:${track.artist.lowercase()}"
            }
            val text = (track.cleanTitle.ifBlank { track.title }).lowercase()
            val cleaned = text.replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            // Word tokens (English/digits)
            cleaned.split(Regex("\\s+"))
                .filter { it.length >= 2 }
                .forEach { tokens += "w:$it" }
            // CJK 2-grams for Chinese/Japanese music similarity
            val cjk = cleaned.filter { it.code in 0x4E00..0x9FFF || it.code in 0x3040..0x30FF }
            for (i in 0 until (cjk.length - 1).coerceAtMost(14)) {
                tokens += "g:${cjk.substring(i, i + 2)}"
            }
            return tokens.distinct().take(24)
        }
    }
}
