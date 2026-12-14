package com.bilipure.music.core.ai

import com.bilipure.music.core.storage.LibraryRepository
import com.bilipure.music.domain.model.AiMatchedSongItem
import com.bilipure.music.domain.model.ExactMatchResult
import com.bilipure.music.domain.model.ExactVersionPref
import com.bilipure.music.domain.model.ExternalPlatform
import com.bilipure.music.domain.model.ImportedPlaylist
import com.bilipure.music.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PlaylistTabMode(val label: String, val desc: String) {
    PLAYLIST_MATCH("歌单匹配", "整张歌单批量找源"),
    EXACT_MATCH("精确匹配", "单曲指定版本找源"),
}

enum class BatchSyncItemStatus {
    PENDING,
    FETCHING_TRACKS,
    MATCHING,
    SAVED,
    FAILED,
}

data class PlaylistSyncTaskItem(
    val remote: ExternalRemotePlaylist,
    val status: BatchSyncItemStatus = BatchSyncItemStatus.PENDING,
    val processedSongs: Int = 0,
    val totalSongs: Int = remote.trackCount,
    val matchedSongs: Int = 0,
    val savedLocalPlaylistId: Long? = null,
    val errorMessage: String? = null,
)

data class MultiPlaylistSyncState(
    val isRunning: Boolean = false,
    val platform: ExternalPlatform = ExternalPlatform.NETEASE,
    val tasks: List<PlaylistSyncTaskItem> = emptyList(),
    val statusBanner: String = "",
) {
    val completedCount: Int
        get() = tasks.count { it.status == BatchSyncItemStatus.SAVED }
    val totalCount: Int
        get() = tasks.size
}

data class PlaylistMatchUiState(
    val activeMode: PlaylistTabMode = PlaylistTabMode.PLAYLIST_MATCH,
    val preferredPlatform: ExternalPlatform = ExternalPlatform.NETEASE,
    val importInput: String = "",
    val isImporting: Boolean = false,
    val importError: String? = null,
    val importedPlaylist: ImportedPlaylist? = null,
    val matchedItems: List<AiMatchedSongItem> = emptyList(),
    val isMatching: Boolean = false,
    val matchCurrent: Int = 0,
    val matchTotal: Int = 0,
    val matchStatusText: String = "",
    // Batch multi-playlist account sync state
    val multiSync: MultiPlaylistSyncState? = null,
    // Mode 2: Exact Single-Track Match
    val exactTitle: String = "",
    val exactArtist: String = "",
    val exactPref: ExactVersionPref = ExactVersionPref.OFFICIAL,
    val isExactSearching: Boolean = false,
    val exactError: String? = null,
    val exactResult: ExactMatchResult? = null,
)

/**
 * Application-scoped state holder for the 「歌单」 tab (歌单匹配 + 精确匹配).
 * Preserves imported playlists, matched results, multi-playlist sync progress, and ongoing AI matching jobs across tab switches.
 */
class PlaylistMatchStore(
    private val importer: ExternalPlaylistImporter,
    private val authService: ExternalMusicAuthService,
    private val aiService: BiliAiMusicService,
    private val libraryRepository: LibraryRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaylistMatchUiState())
    val state: StateFlow<PlaylistMatchUiState> = _state.asStateFlow()

    private var matchingJob: Job? = null
    private var multiSyncJob: Job? = null
    private var exactJob: Job? = null

    fun setMode(mode: PlaylistTabMode) {
        _state.update { it.copy(activeMode = mode) }
    }

    fun setPreferredPlatform(platform: ExternalPlatform) {
        _state.update { it.copy(preferredPlatform = platform) }
    }

    fun setImportInput(input: String) {
        _state.update { it.copy(importInput = input, importError = null) }
    }

    fun parseAndStartMatch() {
        val raw = _state.value.importInput.trim()
        if (raw.isBlank()) {
            _state.update { it.copy(importError = "请先粘贴网易云 / QQ / 酷狗歌单链接、酷狗码或歌单 ID") }
            return
        }
        val platform = _state.value.preferredPlatform
        matchingJob?.cancel()
        scope.launch {
            _state.update { it.copy(isImporting = true, importError = null) }
            runCatching { importer.importFromInput(raw, platform) }
                .onSuccess { pl ->
                    _state.update {
                        it.copy(
                            isImporting = false,
                            importedPlaylist = pl,
                            matchedItems = emptyList(),
                            matchCurrent = 0,
                            matchTotal = 0,
                            matchStatusText = "",
                        )
                    }
                    startBatchMatch(pl, startIndex = 0, batchSize = 300)
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
                            isImporting = false,
                            importError = err.message ?: "歌单解析失败，请确认歌单设为公开",
                        )
                    }
                }
        }
    }

    fun continueNextBatch(batchSize: Int = 300) {
        val cur = _state.value
        val pl = cur.importedPlaylist ?: return
        if (cur.isMatching) return
        startBatchMatch(pl, startIndex = cur.matchedItems.size, batchSize = batchSize)
    }

    private fun startBatchMatch(pl: ImportedPlaylist, startIndex: Int, batchSize: Int) {
        val slice = pl.songs.drop(startIndex).take(batchSize)
        if (slice.isEmpty()) return
        matchingJob?.cancel()
        matchingJob = scope.launch {
            _state.update {
                it.copy(
                    matchedItems = if (startIndex == 0) emptyList() else it.matchedItems,
                    isMatching = true,
                    matchCurrent = 0,
                    matchTotal = slice.size,
                    matchStatusText = "准备匹配 ${slice.size} 首歌曲…",
                )
            }
            try {
                slice.forEachIndexed { idx, song ->
                    _state.update {
                        it.copy(
                            matchCurrent = idx + 1,
                            matchStatusText = "正在匹配 ${idx + 1} / ${slice.size} 首 · ${song.title}",
                        )
                    }
                    val item = try {
                        aiService.matchSongToBilibili(song)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        AiMatchedSongItem(
                            source = song,
                            candidates = emptyList(),
                            isChecked = false,
                            aiReason = "匹配超时，可稍后重试",
                        )
                    }
                    _state.update { it.copy(matchedItems = it.matchedItems + item) }
                }
                _state.update {
                    it.copy(
                        isMatching = false,
                        matchStatusText = "已完成 ${it.matchedItems.size} / ${pl.songs.size} 首 · 过滤鬼畜与杂音",
                    )
                }
            } catch (_: CancellationException) {
                _state.update {
                    it.copy(
                        isMatching = false,
                        matchStatusText = "已暂停匹配（保留已完成 ${it.matchedItems.size} 首）",
                    )
                }
            } finally {
                matchingJob = null
            }
        }
    }

    fun stopMatching() {
        matchingJob?.cancel()
    }

    /**
     * Batch-syncs multiple selected playlists from a signed-in external music account
     * (NetEase / QQ Music / KuGou), matches each track to Bilibili Hi-Fi sources,
     * and automatically saves every completed playlist into 「我的自建歌单」.
     */
    fun syncMultipleRemotePlaylists(
        remotePlaylists: List<ExternalRemotePlaylist>,
        session: ExternalAccountSession,
        maxSongsPerPlaylist: Int = 300,
    ) {
        if (remotePlaylists.isEmpty()) return
        matchingJob?.cancel()
        multiSyncJob?.cancel()

        val initialTasks = remotePlaylists.map { PlaylistSyncTaskItem(remote = it) }
        _state.update {
            it.copy(
                activeMode = PlaylistTabMode.PLAYLIST_MATCH,
                preferredPlatform = session.platform,
                importError = null,
                multiSync = MultiPlaylistSyncState(
                    isRunning = true,
                    platform = session.platform,
                    tasks = initialTasks,
                    statusBanner = "准备同步 ${remotePlaylists.size} 个${session.platform.label}歌单…",
                ),
            )
        }

        multiSyncJob = scope.launch {
            val matchCache = HashMap<String, AiMatchedSongItem>()
            var currentIndex = 0
            var activeImported: ImportedPlaylist? = null
            val activeMatchedTracks = mutableListOf<Track>()

            try {
                remotePlaylists.forEachIndexed { idx, remote ->
                    currentIndex = idx
                    activeImported = null
                    activeMatchedTracks.clear()

                    updateSyncTask(idx) {
                        it.copy(status = BatchSyncItemStatus.FETCHING_TRACKS, errorMessage = null)
                    }
                    updateSyncBanner("正在读取歌单 (${idx + 1}/${remotePlaylists.size}) · ${remote.name}")

                    val imported = runCatching {
                        authService.fetchRemotePlaylistTracks(remote, session)
                    }.getOrElse { err ->
                        updateSyncTask(idx) {
                            it.copy(
                                status = BatchSyncItemStatus.FAILED,
                                errorMessage = err.message ?: "读取歌单失败",
                            )
                        }
                        return@forEachIndexed
                    }

                    activeImported = imported
                    val slice = imported.songs.take(maxSongsPerPlaylist)
                    updateSyncTask(idx) {
                        it.copy(
                            status = BatchSyncItemStatus.MATCHING,
                            processedSongs = 0,
                            totalSongs = slice.size,
                            matchedSongs = 0,
                        )
                    }

                    // Mirror active playlist into the main preview list as well
                    _state.update {
                        it.copy(
                            importedPlaylist = imported,
                            matchedItems = emptyList(),
                            isMatching = true,
                            matchCurrent = 0,
                            matchTotal = slice.size,
                            matchStatusText = "批量同步 (${idx + 1}/${remotePlaylists.size}) · ${imported.name}",
                        )
                    }

                    val matchedItemsForPlaylist = mutableListOf<AiMatchedSongItem>()
                    slice.forEachIndexed { songIdx, song ->
                        updateSyncBanner(
                            "同步 (${idx + 1}/${remotePlaylists.size}) ${remote.name} · ${songIdx + 1}/${slice.size} ${song.title}"
                        )
                        val cacheKey = "${song.title.trim().lowercase()}|${song.artist.trim().lowercase()}"
                        val item = matchCache[cacheKey] ?: try {
                            aiService.matchSongToBilibili(song).also {
                                matchCache[cacheKey] = it
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            AiMatchedSongItem(
                                source = song,
                                candidates = emptyList(),
                                isChecked = false,
                                aiReason = "匹配超时，已跳过",
                            )
                        }
                        matchedItemsForPlaylist += item
                        item.selectedTrack?.let { activeMatchedTracks += it }

                        updateSyncTask(idx) {
                            it.copy(
                                processedSongs = songIdx + 1,
                                matchedSongs = activeMatchedTracks.size,
                            )
                        }
                        _state.update {
                            it.copy(
                                matchedItems = matchedItemsForPlaylist.toList(),
                                matchCurrent = songIdx + 1,
                                matchStatusText = "批量同步 (${idx + 1}/${remotePlaylists.size}) · 已匹配 ${activeMatchedTracks.size} 首",
                            )
                        }
                    }

                    if (activeMatchedTracks.isNotEmpty()) {
                        val savedId = libraryRepository.upsertSyncedPlaylist(
                            name = remote.name,
                            description = "同步自${session.platform.label}",
                            coverUrl = remote.coverUrl,
                            tracks = activeMatchedTracks.toList(),
                        )
                        updateSyncTask(idx) {
                            it.copy(
                                status = BatchSyncItemStatus.SAVED,
                                matchedSongs = activeMatchedTracks.size,
                                savedLocalPlaylistId = savedId,
                            )
                        }
                    } else {
                        updateSyncTask(idx) {
                            it.copy(
                                status = BatchSyncItemStatus.FAILED,
                                errorMessage = "暂未在 B 站匹配到可用音源",
                            )
                        }
                    }
                }

                val doneCount = _state.value.multiSync?.completedCount ?: 0
                _state.update {
                    it.copy(
                        isMatching = false,
                        matchStatusText = "批量同步完成 · 已保存 $doneCount 个歌单到「我的自建歌单」",
                        multiSync = it.multiSync?.copy(
                            isRunning = false,
                            statusBanner = "同步完成！已保存 $doneCount / ${remotePlaylists.size} 个歌单到「我的 → 自建歌单」",
                        ),
                    )
                }
            } catch (_: CancellationException) {
                // Save partial progress of the in-flight playlist if at least 1 track matched
                val partialPl = activeImported
                if (partialPl != null && activeMatchedTracks.isNotEmpty()) {
                    val partialId = runCatching {
                        libraryRepository.upsertSyncedPlaylist(
                            name = partialPl.name,
                            description = "同步自${session.platform.label}",
                            coverUrl = partialPl.coverUrl,
                            tracks = activeMatchedTracks.toList(),
                        )
                    }.getOrNull()
                    if (partialId != null) {
                        updateSyncTask(currentIndex) {
                            it.copy(
                                status = BatchSyncItemStatus.SAVED,
                                matchedSongs = activeMatchedTracks.size,
                                savedLocalPlaylistId = partialId,
                            )
                        }
                    }
                }
                val doneCount = _state.value.multiSync?.completedCount ?: 0
                _state.update {
                    it.copy(
                        isMatching = false,
                        matchStatusText = "已暂停批量同步（已保存 $doneCount 个歌单）",
                        multiSync = it.multiSync?.copy(
                            isRunning = false,
                            statusBanner = "已暂停 · 已保存 $doneCount 个歌单到「我的 → 自建歌单」",
                        ),
                    )
                }
            } finally {
                multiSyncJob = null
            }
        }
    }

    fun stopMultiSync() {
        multiSyncJob?.cancel()
    }

    fun dismissMultiSyncSummary() {
        _state.update { cur ->
            if (cur.multiSync?.isRunning == true) cur else cur.copy(multiSync = null)
        }
    }

    private fun updateSyncTask(index: Int, transform: (PlaylistSyncTaskItem) -> PlaylistSyncTaskItem) {
        _state.update { cur ->
            val ms = cur.multiSync ?: return@update cur
            val list = ms.tasks.toMutableList()
            if (index !in list.indices) return@update cur
            list[index] = transform(list[index])
            cur.copy(multiSync = ms.copy(tasks = list))
        }
    }

    private fun updateSyncBanner(text: String) {
        _state.update { cur ->
            val ms = cur.multiSync ?: return@update cur
            cur.copy(multiSync = ms.copy(statusBanner = text))
        }
    }

    fun toggleItemChecked(index: Int) {
        _state.update { cur ->
            val item = cur.matchedItems.getOrNull(index) ?: return@update cur
            if (item.selectedTrack == null) return@update cur
            val updated = cur.matchedItems.toMutableList().also { list ->
                list[index] = item.copy(isChecked = !item.isChecked)
            }
            cur.copy(matchedItems = updated)
        }
    }

    fun selectItemCandidate(index: Int, candidateIndex: Int) {
        _state.update { cur ->
            val item = cur.matchedItems.getOrNull(index) ?: return@update cur
            val updated = cur.matchedItems.toMutableList().also { list ->
                list[index] = item.copy(selectedIndex = candidateIndex, isChecked = true)
            }
            cur.copy(matchedItems = updated)
        }
    }

    // --- Mode 2: Exact Single-Track Match ---

    fun setExactTitle(title: String) {
        _state.update { it.copy(exactTitle = title, exactError = null) }
    }

    fun setExactArtist(artist: String) {
        _state.update { it.copy(exactArtist = artist) }
    }

    fun setExactPref(pref: ExactVersionPref) {
        _state.update { it.copy(exactPref = pref) }
    }

    fun runExactSingleMatch() {
        val cur = _state.value
        val title = cur.exactTitle.trim()
        if (title.isBlank()) {
            _state.update { it.copy(exactError = "请先输入歌曲名称") }
            return
        }
        exactJob?.cancel()
        exactJob = scope.launch {
            _state.update { it.copy(isExactSearching = true, exactError = null) }
            runCatching {
                aiService.matchExactSingleTrack(
                    songTitle = title,
                    artist = cur.exactArtist.trim(),
                    pref = cur.exactPref,
                )
            }.onSuccess { res ->
                _state.update { it.copy(isExactSearching = false, exactResult = res) }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isExactSearching = false,
                        exactError = err.message ?: "精确匹配失败，请稍后重试",
                    )
                }
            }
        }
    }

    fun selectExactCandidate(candidateIndex: Int) {
        _state.update { cur ->
            val res = cur.exactResult ?: return@update cur
            cur.copy(exactResult = res.copy(selectedIndex = candidateIndex))
        }
    }
}
