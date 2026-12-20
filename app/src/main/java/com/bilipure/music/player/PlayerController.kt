package com.bilipure.music.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.PowerManager
import android.widget.Toast
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.bilipure.music.core.ai.BiliAiMusicService
import com.bilipure.music.core.lyrics.LyricSourceOption
import com.bilipure.music.core.lyrics.LyricsDocument
import com.bilipure.music.core.lyrics.LyricsRepository
import com.bilipure.music.core.lyrics.LyricsTimeline
import com.bilipure.music.core.music.HeartbeatRecommendationEngine
import com.bilipure.music.core.music.MusicBehaviorTracker
import com.bilipure.music.core.music.MusicBehaviorType
import com.bilipure.music.core.preload.ContentReserveConfig
import com.bilipure.music.core.preload.ContentReserveManager
import com.bilipure.music.core.preload.PreloadPriority
import com.bilipure.music.core.music.SkipInterruptReason
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.core.storage.LibraryRepository
import com.bilipure.music.domain.model.EqPreset
import com.bilipure.music.domain.model.EqualizerBandState
import com.bilipure.music.domain.model.PlayMode
import com.bilipure.music.domain.model.RoamMode
import com.bilipure.music.domain.model.Track
import com.bilipure.music.roam.RoamEngine
import com.bilipure.music.ui.theme.PlayerHaptics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val durationMs: Long = 0L,
    val activeQualityLabel: String = "",
    val isLocalCachePlaying: Boolean = false,
    val playMode: PlayMode = PlayMode.SEQUENCE,
    val isHeartbeatLoading: Boolean = false,
    val isRoaming: Boolean = false,
    val roamMode: RoamMode = RoamMode.BALANCED,
    val sleepTimerRemainingSec: Int = 0,
    val errorMessage: String? = null,
    val lyricsDocument: LyricsDocument? = null,
    val lyricCandidates: List<LyricSourceOption> = emptyList(),
    val isLyricsLoading: Boolean = false,
    val showLyricTranslation: Boolean = true,
    val isTranslatingLyrics: Boolean = false,
    val isAiRecognizingLyrics: Boolean = false,
    val aiLyricHint: String? = null,
    val eqEnabled: Boolean = false,
    val eqPreset: EqPreset = EqPreset.FLAT,
    val eqBands: List<EqualizerBandState> = emptyList(),
)

/**
 * Central playback coordinator (single source of truth for UI commands, queue,
 * stream resolution, roaming radio, lyrics synchronization, sleep timer, and EQ).
 */
class PlayerController(
    private val context: Context,
    private val api: BiliApiService,
    private val library: LibraryRepository,
    private val lyricsRepo: LyricsRepository,
    private val roamEngine: RoamEngine,
    private val aiService: BiliAiMusicService,
    private val prefs: AppPreferences,
    private val streamCache: StreamCacheManager,
    private val heartbeatEngine: HeartbeatRecommendationEngine = HeartbeatRecommendationEngine(),
    private val behaviorTracker: MusicBehaviorTracker = MusicBehaviorTracker(),
    private val reserveManager: ContentReserveManager? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(
        PlaybackUiState(
            playMode = prefs.playMode.value,
            roamMode = prefs.roamMode.value,
            showLyricTranslation = prefs.showLyricTranslation.value,
            eqEnabled = prefs.eqEnabled.value,
            eqPreset = prefs.eqPreset.value,
        )
    )
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    /**
     * High-frequency playback position stream decoupled from [state] so ticking progress
     * never forces the root UI tree, Home, Search, Library, or transitions to recompose.
     */
    private val _playbackPositionMs = MutableStateFlow(0L)
    val playbackPositionMs: StateFlow<Long> = _playbackPositionMs.asStateFlow()

    private var mediaController: MediaController? = null
    private var controllerInitJob: Job? = null
    private var playJob: Job? = null
    private var lyricsJob: Job? = null
    private var translateJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var progressTickerJob: Job? = null
    private var roamPrefetchJob: Job? = null
    private var heartbeatJob: Job? = null
    private var heartbeatReplacingQueue = false

    private fun sameQueue(a: List<Track>, b: List<Track>): Boolean =
        a === b || (a.size == b.size && a.indices.all { a[it].uniqueKey == b[it].uniqueKey })
    private var nextTrackPrefetchJob: Job? = null
    private var errorRecoveryJob: Job? = null
    private var fadeJob: Job? = null

    private data class PreResolvedStreamEntry(
        val cid: Long,
        val stream: com.bilipure.music.domain.model.AudioStreamResult,
        val preferredQualityCode: Int,
        val resolvedAtMs: Long,
    )
    private val preResolvedStreams = java.util.concurrent.ConcurrentHashMap<String, PreResolvedStreamEntry>()

    private var backupUrlsForCurrent: List<String> = emptyList()
    private var backupAttemptIndex: Int = 0
    private var streamRecoveryAttempted: Boolean = false
    private var lyricsRequestSeq: Long = 0L

    private fun acquireTransitionWakeLock(): PowerManager.WakeLock? = runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return@runCatching null
        pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LiteMusic:ScreenOffPlayback").apply {
            setReferenceCounted(false)
            acquire(15_000L)
        }
    }.getOrNull()

    private fun releaseWakeLockQuietly(wl: PowerManager.WakeLock?) {
        runCatching { if (wl != null && wl.isHeld) wl.release() }
    }

    private fun isSameSong(a: Track?, b: Track?): Boolean {
        if (a == null || b == null) return false
        return a.bvid == b.bvid && (a.cid == b.cid || a.cid == 0L || b.cid == 0L)
    }

    init {
        PlaybackService.onRemoteSkipNext = { scope.launch { skipNext(fromUser = true) } }
        PlaybackService.onRemoteSkipPrevious = { scope.launch { skipPrevious() } }
        restoreLastPlayedTrack()
        ensureControllerConnected()
        startProgressTicker()
    }

    /**
     * Restores the most recently played track from local history into paused/ready state on cold start
     * so the persistent Mini Player capsule immediately shows the user's last song upon opening the app.
     */
    private fun restoreLastPlayedTrack() {
        val immediate = library.history.value
        if (immediate.isNotEmpty() && _state.value.currentTrack == null) {
            val last = immediate.first()
            _state.update {
                it.copy(
                    currentTrack = last,
                    queue = immediate.take(30),
                    currentIndex = 0,
                    durationMs = last.durationSec * 1000L,
                    isPlaying = false,
                )
            }
            loadLyrics(last)
            return
        }
        scope.launch {
            library.history.collect { hist ->
                if (_state.value.currentTrack == null && hist.isNotEmpty()) {
                    val last = hist.first()
                    _state.update {
                        it.copy(
                            currentTrack = last,
                            queue = hist.take(30),
                            currentIndex = 0,
                            durationMs = last.durationSec * 1000L,
                            isPlaying = false,
                        )
                    }
                    loadLyrics(last)
                }
            }
        }
    }

    private fun ensureControllerConnected() {
        if (mediaController != null || controllerInitJob?.isActive == true) return
        controllerInitJob = scope.launch {
            runCatching {
                val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
                val controller = MediaController.Builder(context, token).buildAsync().await()
                controller.addListener(playerListener)
                mediaController = controller
            }
        }
    }

    private suspend fun awaitController(): MediaController? {
        mediaController?.let { return it }
        ensureControllerConnected()
        controllerInitJob?.join()
        return mediaController
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    reserveManager?.scheduler?.setAudioPlaybackBusy(true)
                    _state.update { it.copy(isBuffering = true) }
                }
                Player.STATE_READY -> {
                    reserveManager?.scheduler?.setAudioPlaybackBusy(false)
                    val dur = mediaController?.duration?.takeIf { it > 0L } ?: _state.value.durationMs
                    _state.update { it.copy(isBuffering = false, durationMs = dur, errorMessage = null) }
                    // Music is playing smoothly: quietly schedule low-stock P3 Heartbeat/Daily24 checks
                    if (mediaController?.isPlaying == true) {
                        scope.launch(Dispatchers.IO) {
                            reserveManager?.maybeScheduleHeartbeatRefill(
                                priority = PreloadPriority.P3_CORE_MUSIC,
                                isBackgroundWork = false,
                                allowAi = false,
                                favoritesProvider = { library.favorites.value },
                            )
                            reserveManager?.maybeScheduleDaily24Refill(
                                priority = PreloadPriority.P3_CORE_MUSIC,
                                isBackgroundWork = false,
                            )
                        }
                    }
                }
                Player.STATE_ENDED -> {
                    reserveManager?.scheduler?.setAudioPlaybackBusy(false)
                    _state.update { it.copy(isPlaying = false, isBuffering = false) }
                    scope.launch { onTrackEnded() }
                }
                Player.STATE_IDLE -> {
                    reserveManager?.scheduler?.setAudioPlaybackBusy(false)
                    _state.update { it.copy(isBuffering = false) }
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val current = _state.value.currentTrack
            val resumePosMs = _playbackPositionMs.value.coerceAtLeast(0L)

            // 1. Try clean backup CDN URLs seamlessly from the exact interrupted position!
            if (current != null && backupAttemptIndex < backupUrlsForCurrent.size) {
                val nextBackup = backupUrlsForCurrent[backupAttemptIndex++]
                errorRecoveryJob?.cancel()
                errorRecoveryJob = scope.launch {
                    _state.update { it.copy(isBuffering = true, errorMessage = null) }
                    startMediaPlayback(current, nextBackup, startPositionMs = resumePosMs)
                }
                return
            }

            // 2. Auto-recover once: prefer finished local stream cache, or re-sign fresh URL (falling back to 192K AAC)
            if (current != null && !streamRecoveryAttempted) {
                streamRecoveryAttempted = true
                errorRecoveryJob?.cancel()
                errorRecoveryJob = scope.launch {
                    val wl = acquireTransitionWakeLock()
                    try {
                        _state.update { it.copy(isBuffering = true, errorMessage = null) }
                        val localStream = streamCache.getCachedStream(current)
                        if (localStream != null) {
                            _state.update {
                                it.copy(
                                    activeQualityLabel = "${localStream.qualityLabel} · 本地缓",
                                    isLocalCachePlaying = true,
                                )
                            }
                            startMediaPlayback(current, Uri.fromFile(localStream.file).toString(), startPositionMs = resumePosMs)
                            return@launch
                        }

                        val resolvedCid = if (current.cid > 0L) current.cid else {
                            runCatching { api.getVideoDetail(current.bvid).cid }.getOrDefault(0L)
                        }
                        val fresh = runCatching {
                            api.resolveAudioStream(
                                bvid = current.bvid,
                                cid = resolvedCid,
                                preferredQuality = prefs.audioQuality.value,
                                avoidDolbyAndHiRes = true,
                            )
                        }.getOrNull()

                        if (fresh != null) {
                            backupUrlsForCurrent = fresh.backupUrls
                            backupAttemptIndex = 0
                            _state.update {
                                it.copy(
                                    activeQualityLabel = fresh.qualityLabel,
                                    isLocalCachePlaying = false,
                                )
                            }
                            streamCache.cacheInBackground(
                                track = current,
                                qualityId = fresh.qualityId,
                                qualityLabel = fresh.qualityLabel,
                                urls = listOf(fresh.url) + fresh.backupUrls,
                            )
                            startMediaPlayback(current, fresh.url, startPositionMs = resumePosMs)
                            return@launch
                        }

                        _state.update {
                            it.copy(
                                isPlaying = false,
                                isBuffering = false,
                                errorMessage = "播放出错：${error.errorCodeName}，请点击重试或切换音质",
                            )
                        }
                    } finally {
                        releaseWakeLockQuietly(wl)
                    }
                }
                return
            }

            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "播放出错：${error.errorCodeName}，请点击重试或切换音质",
                )
            }
        }
    }

    private fun startProgressTicker() {
        progressTickerJob?.cancel()
        progressTickerJob = scope.launch {
            while (isActive) {
                val ctrl = mediaController
                if (ctrl != null && (ctrl.isPlaying || _state.value.isBuffering)) {
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    _playbackPositionMs.value = pos
                    val dur = ctrl.duration.takeIf { it > 0L }
                    if (dur != null && dur != _state.value.durationMs) {
                        _state.update { it.copy(durationMs = dur) }
                    }
                }
                delay(120L)
            }
        }
    }

    fun playTrack(track: Track, newQueue: List<Track>? = null, enableRoam: Boolean = false) {
        val prevTrack = _state.value.currentTrack
        if (prevTrack != null && prevTrack.uniqueKey == track.uniqueKey && _playbackPositionMs.value > 15_000L) {
            scope.launch(Dispatchers.IO) {
                behaviorTracker.recordBehavior(
                    track = track,
                    behavior = MusicBehaviorType.MANUAL_REPLAY,
                )
            }
        }
        val queue = when {
            newQueue != null && newQueue.isNotEmpty() -> newQueue
            _state.value.queue.any { it.uniqueKey == track.uniqueKey } -> _state.value.queue
            else -> listOf(track) + _state.value.queue
        }
        val idx = queue.indexOfFirst { it.uniqueKey == track.uniqueKey }.coerceAtLeast(0)
        _state.update {
            it.copy(
                queue = queue,
                currentIndex = idx,
                isRoaming = enableRoam,
                errorMessage = null,
            )
        }
        playIndex(idx)
    }

    fun playQueue(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        val ordered = if (shuffle) tracks.shuffled() else tracks
        val safeIdx = startIndex.coerceIn(0, ordered.lastIndex)
        if (shuffle) {
            prefs.setPlayMode(PlayMode.SHUFFLE)
        }
        _state.update {
            it.copy(
                queue = ordered,
                currentIndex = safeIdx,
                playMode = if (shuffle) PlayMode.SHUFFLE else it.playMode,
                isRoaming = false,
                errorMessage = null,
            )
        }
        playIndex(safeIdx)
    }

    fun startRoamRadio(seedTrack: Track? = null, mode: RoamMode = _state.value.roamMode) {
        prefs.setRoamMode(mode)
        _state.update { it.copy(isRoaming = true, roamMode = mode, isBuffering = true, errorMessage = null) }
        scope.launch {
            val seed = seedTrack ?: _state.value.currentTrack
                ?: library.favorites.value.firstOrNull()
                ?: library.history.value.firstOrNull()
            val exclude = _state.value.queue.map { it.bvid }.toSet()
            val batch = runCatching {
                roamEngine.fetchNextRoamBatch(seed, mode, exclude, desiredCount = 10)
            }.getOrDefault(emptyList())

            if (batch.isEmpty()) {
                _state.update { it.copy(isBuffering = false, errorMessage = "漫游电台暂未获取到推荐歌曲，请检查网络") }
                return@launch
            }
            val startQueue = if (seedTrack != null) listOf(seedTrack) + batch.filterNot { it.bvid == seedTrack.bvid } else batch
            _state.update {
                it.copy(
                    queue = startQueue,
                    currentIndex = 0,
                    isRoaming = true,
                    roamMode = mode,
                )
            }
            playIndex(0)
        }
    }

    fun setRoamMode(mode: RoamMode) {
        prefs.setRoamMode(mode)
        _state.update { it.copy(roamMode = mode) }
    }

    fun addToPlayNext(track: Track) {
        val currentQueue = _state.value.queue.toMutableList()
        if (currentQueue.isEmpty()) {
            playTrack(track, listOf(track))
            return
        }
        val existingIdx = currentQueue.indexOfFirst { it.uniqueKey == track.uniqueKey }
        val curIdx = _state.value.currentIndex
        if (existingIdx == curIdx) return
        var adjustedCurIdx = curIdx
        if (existingIdx != -1) {
            currentQueue.removeAt(existingIdx)
            if (existingIdx < adjustedCurIdx) adjustedCurIdx--
        }
        val insertAt = (adjustedCurIdx + 1).coerceIn(0, currentQueue.size)
        currentQueue.add(insertAt, track)
        _state.update { it.copy(queue = currentQueue, currentIndex = adjustedCurIdx) }
    }

    fun removeFromQueue(index: Int) {
        val q = _state.value.queue.toMutableList()
        if (index !in q.indices) return
        val curIdx = _state.value.currentIndex
        q.removeAt(index)
        if (q.isEmpty()) {
            mediaController?.stop()
            _playbackPositionMs.value = 0L
            _state.update {
                it.copy(
                    queue = emptyList(),
                    currentTrack = null,
                    currentIndex = -1,
                    isPlaying = false,
                    durationMs = 0L,
                )
            }
            return
        }
        when {
            index < curIdx -> _state.update { it.copy(queue = q, currentIndex = curIdx - 1) }
            index == curIdx -> {
                val nextIdx = curIdx.coerceAtMost(q.lastIndex)
                _state.update { it.copy(queue = q, currentIndex = nextIdx) }
                playIndex(nextIdx)
            }
            else -> _state.update { it.copy(queue = q) }
        }
    }

    fun clearQueue() {
        mediaController?.stop()
        _playbackPositionMs.value = 0L
        _state.update {
            it.copy(
                queue = emptyList(),
                currentTrack = null,
                currentIndex = -1,
                isPlaying = false,
                isBuffering = false,
                durationMs = 0L,
                isRoaming = false,
            )
        }
    }

    fun playIndex(index: Int) {
        val queue = _state.value.queue
        if (index !in queue.indices) return
        val rawTrack = queue[index]

        playJob?.cancel()
        errorRecoveryJob?.cancel()
        nextTrackPrefetchJob?.cancel()
        backupUrlsForCurrent = emptyList()
        backupAttemptIndex = 0
        streamRecoveryAttempted = false
        _playbackPositionMs.value = 0L

        _state.update {
            it.copy(
                currentTrack = rawTrack,
                currentIndex = index,
                isBuffering = true,
                durationMs = rawTrack.durationSec * 1000L,
                errorMessage = null,
            )
        }

        loadLyrics(rawTrack)

        playJob = scope.launch {
            reserveManager?.scheduler?.setAudioPlaybackBusy(true)
            val wakeLock = acquireTransitionWakeLock()
            try {
                if (_state.value.playMode == PlayMode.HEARTBEAT) {
                    launch(Dispatchers.IO) { reserveManager?.onHeartbeatTrackPlayed(rawTrack) }
                }
                runCatching {
                    // 1. Permanent offline download takes instant priority!
                    val cachedFile = library.getOfflineFile(rawTrack)
                    if (cachedFile != null) {
                        val rec = library.offlineMap.value[rawTrack.uniqueKey]
                        _state.update {
                            it.copy(
                                activeQualityLabel = "${rec?.qualityLabel ?: "离线"} · 本地",
                                isLocalCachePlaying = true,
                            )
                        }
                        library.recordPlay(rawTrack)
                        startMediaPlayback(rawTrack, Uri.fromFile(cachedFile).toString())
                        maybePrefetchRoam(index)
                        maybePrefetchHeartbeat(index)
                        scheduleNextTrackPrefetch(index)
                        return@launch
                    }

                    // 2. Transparent LRU local stream cache hit (pre-cached song -> 0 network & bulletproof screen-off!)
                    val preferredCode = prefs.audioQuality.value.targetCode
                    val tempCached = streamCache.getCachedStream(rawTrack, preferredQualityCode = preferredCode)
                    if (tempCached != null) {
                        _state.update {
                            it.copy(
                                activeQualityLabel = "${tempCached.qualityLabel} · 本地缓",
                                isLocalCachePlaying = true,
                            )
                        }
                        library.recordPlay(rawTrack)
                        startMediaPlayback(rawTrack, Uri.fromFile(tempCached.file).toString())
                        maybePrefetchRoam(index)
                        maybePrefetchHeartbeat(index)
                        scheduleNextTrackPrefetch(index)
                        return@launch
                    }

                    // 3. Check pre-resolved next-track stream cache first (0ms API wait on manual skip / auto-next!)
                    val nowMs = System.currentTimeMillis()
                    val preEntry = preResolvedStreams[rawTrack.uniqueKey]?.takeIf {
                        it.preferredQualityCode == preferredCode && (nowMs - it.resolvedAtMs) < 20L * 60_000L
                    }
                    val effectiveTrack = when {
                        preEntry != null && rawTrack.cid <= 0L && preEntry.cid > 0L -> {
                            val updated = rawTrack.copy(cid = preEntry.cid)
                            updateTrackInQueue(index, updated)
                            updated
                        }
                        rawTrack.cid <= 0L -> {
                            val detail = api.getVideoDetail(rawTrack.bvid)
                            val updated = rawTrack.copy(
                                cid = detail.cid,
                                aid = detail.aid,
                                durationSec = detail.durationSec.takeIf { it > 0 } ?: rawTrack.durationSec,
                                totalPages = detail.pages.size.coerceAtLeast(1),
                            )
                            updateTrackInQueue(index, updated)
                            updated
                        }
                        else -> rawTrack
                    }

                    // 4. Resolve DASH audio stream via Bilibili API (or instant pre-resolved hit!)
                    val stream = preEntry?.stream ?: api.resolveAudioStream(
                        bvid = effectiveTrack.bvid,
                        cid = effectiveTrack.cid,
                        preferredQuality = prefs.audioQuality.value,
                    )
                    backupUrlsForCurrent = stream.backupUrls
                    backupAttemptIndex = 0
                    _state.update {
                        it.copy(
                            currentTrack = effectiveTrack,
                            activeQualityLabel = stream.qualityLabel,
                            isLocalCachePlaying = false,
                        )
                    }
                    // If CID / duration just resolved and we haven't matched lyrics yet (or duration was unknown),
                    // re-check lyrics so Bilibili CC subtitles and accurate duration scoring can participate!
                    if (rawTrack.cid <= 0L && effectiveTrack.cid > 0L) {
                        val curDoc = _state.value.lyricsDocument
                        if (curDoc == null && !_state.value.isLyricsLoading) {
                            loadLyrics(effectiveTrack)
                        } else if (curDoc != null && !curDoc.isManualSelection && rawTrack.durationSec <= 0 && effectiveTrack.durationSec > 0) {
                            loadLyrics(effectiveTrack, forceRefresh = true)
                        }
                    }
                    library.recordPlay(effectiveTrack)
                    startMediaPlayback(effectiveTrack, stream.url)
                    // Background-cache the full song to local flash so screen-off playback never stalls
                    streamCache.cacheInBackground(
                        track = effectiveTrack,
                        qualityId = stream.qualityId,
                        qualityLabel = stream.qualityLabel,
                        urls = listOf(stream.url) + stream.backupUrls,
                    )
                    maybePrefetchRoam(index)
                    maybePrefetchHeartbeat(index)
                    scheduleNextTrackPrefetch(index)
                }.onFailure { err ->
                    reserveManager?.scheduler?.setAudioPlaybackBusy(false)
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            isBuffering = false,
                            errorMessage = err.message ?: "音频解析失败，请稍后重试",
                        )
                    }
                }
            } finally {
                releaseWakeLockQuietly(wakeLock)
            }
        }
    }

    /**
     * Silently pre-resolves and caches the upcoming track into local flash while the current song is playing,
     * so automatic screen-off track transitions start instantly from local storage with zero network wait.
     */
    private fun scheduleNextTrackPrefetch(currentIdx: Int) {
        nextTrackPrefetchJob?.cancel()
        nextTrackPrefetchJob = scope.launch {
            delay(3_500L)
            val s = _state.value
            if (s.playMode == PlayMode.REPEAT_ONE || s.queue.size <= 1) return@launch
            if (s.playMode == PlayMode.HEARTBEAT && currentIdx + 1 >= s.queue.size) return@launch
            val nextIdx = if (currentIdx + 1 < s.queue.size) currentIdx + 1 else 0
            val nextTrack = s.queue.getOrNull(nextIdx) ?: return@launch
            if (library.getOfflineFile(nextTrack) != null) return@launch
            val preferredCode = prefs.audioQuality.value.targetCode
            if (streamCache.getCachedStream(nextTrack, preferredQualityCode = preferredCode) != null) return@launch

            runCatching {
                val cid = if (nextTrack.cid > 0L) nextTrack.cid else api.getVideoDetail(nextTrack.bvid).cid
                if (cid <= 0L) return@runCatching
                val stream = api.resolveAudioStream(
                    bvid = nextTrack.bvid,
                    cid = cid,
                    preferredQuality = prefs.audioQuality.value,
                )
                preResolvedStreams[nextTrack.uniqueKey] = PreResolvedStreamEntry(
                    cid = cid,
                    stream = stream,
                    preferredQualityCode = preferredCode,
                    resolvedAtMs = System.currentTimeMillis(),
                )
                if (preResolvedStreams.size > 16) {
                    val oldestKey = preResolvedStreams.entries.minByOrNull { it.value.resolvedAtMs }?.key
                    if (oldestKey != null) preResolvedStreams.remove(oldestKey)
                }
                streamCache.cacheInBackground(
                    track = nextTrack.copy(cid = cid),
                    qualityId = stream.qualityId,
                    qualityLabel = stream.qualityLabel,
                    urls = listOf(stream.url) + stream.backupUrls,
                )
            }
        }
    }

    private suspend fun startMediaPlayback(
        track: Track,
        uriString: String,
        startPositionMs: Long = 0L,
    ) {
        val controller = awaitController() ?: return
        val displayTitle = track.effectiveTitle(prefs.cleanTitleEnabled.value)
        val metadata = MediaMetadata.Builder()
            .setTitle(displayTitle)
            .setArtist(track.artist)
            .setArtworkUri(track.coverUrl.takeIf { it.isNotBlank() }?.let(Uri::parse))
            .build()
        val mediaItem = MediaItem.Builder()
            .setMediaId(track.uniqueKey)
            .setUri(uriString)
            .setMediaMetadata(metadata)
            .build()

        fadeJob?.cancel()
        val fadeSec = prefs.crossfadeSeconds.value
        if (fadeSec > 0 && startPositionMs == 0L) {
            controller.volume = 0.05f
        } else {
            controller.volume = 1.0f
        }
        if (startPositionMs > 0L) {
            controller.setMediaItem(mediaItem, startPositionMs)
        } else {
            controller.setMediaItem(mediaItem)
        }
        controller.prepare()
        controller.play()
        if (fadeSec > 0 && startPositionMs == 0L) {
            val totalFadeMs = (fadeSec * 1000L).coerceIn(400L, 8_000L)
            fadeJob = scope.launch {
                val steps = 16
                val stepMs = totalFadeMs / steps
                try {
                    for (i in 1..steps) {
                        delay(stepMs)
                        val frac = i.toFloat() / steps.toFloat()
                        // Smooth ease-in-out curve avoids abrupt start
                        controller.volume = (0.05f + 0.95f * frac).coerceIn(0.05f, 1.0f)
                    }
                } finally {
                    controller.volume = 1.0f
                }
            }
        }
    }

    fun setLoudnessNormalizationEnabled(enabled: Boolean) {
        prefs.setLoudnessNormalizationEnabled(enabled)
        PlaybackService.activeService?.setLoudnessNormalizationEnabled(enabled)
    }

    fun setCrossfadeSeconds(seconds: Int) {
        prefs.setCrossfadeSeconds(seconds)
    }

    fun pause() {
        fadeJob?.cancel()
        val ctrl = mediaController ?: return
        ctrl.volume = 1.0f
        if (ctrl.isPlaying) {
            ctrl.pause()
        }
    }

    fun togglePlayPause() {
        val ctrl = mediaController
        if (ctrl == null) {
            _state.value.currentTrack?.let { playIndex(_state.value.currentIndex) }
            return
        }
        if (ctrl.isPlaying) {
            ctrl.pause()
        } else {
            if (ctrl.playbackState == Player.STATE_IDLE || ctrl.playbackState == Player.STATE_ENDED) {
                val idx = _state.value.currentIndex
                if (idx >= 0) playIndex(idx)
            } else {
                ctrl.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        mediaController?.seekTo(clamped)
        _playbackPositionMs.value = clamped
    }

    fun skipNext(fromUser: Boolean = true) {
        val s = _state.value
        if (s.queue.isEmpty()) return
        // Record listening behavior feedback ONLY on genuine manual user skips (never on network errors, auto-next, or sleep timer!)
        if (fromUser && s.errorMessage == null && s.currentTrack != null) {
            val curTrack = s.currentTrack
            val posMs = _playbackPositionMs.value
            val durMs = s.durationMs.takeIf { it > 0L } ?: (curTrack.durationSec * 1000L)
            val sessionKey = "${curTrack.bvid}_${s.currentIndex}"
            if (posMs in 1L..9_999L && durMs >= 30_000L) {
                scope.launch(Dispatchers.IO) {
                    behaviorTracker.recordBehavior(
                        track = curTrack,
                        behavior = MusicBehaviorType.EARLY_SKIP_UNDER_10S,
                        reason = SkipInterruptReason.USER_MANUAL_SKIP,
                        sessionKey = sessionKey,
                    )
                }
            } else if (durMs >= 30_000L && posMs.toDouble() / durMs.toDouble() >= 0.80) {
                scope.launch(Dispatchers.IO) {
                    behaviorTracker.recordBehavior(
                        track = curTrack,
                        behavior = MusicBehaviorType.PLAY_OVER_80_PCT,
                        sessionKey = sessionKey,
                    )
                }
            }
        }
        if (s.playMode == PlayMode.HEARTBEAT) {
            val liked = library.favorites.value.mapTo(hashSetOf()) { it.bvid }
            val next = if (s.isHeartbeatLoading && heartbeatReplacingQueue) null
                else (s.currentIndex + 1 until s.queue.size).firstOrNull { s.queue[it].bvid !in liked }
            if (next != null) {
                playIndex(next)
            } else {
                maybePrefetchHeartbeat(s.currentIndex, force = true)
                val pending = heartbeatJob
                scope.launch {
                    pending?.join()
                    val now = _state.value
                    if (now.playMode != PlayMode.HEARTBEAT || now.currentIndex != s.currentIndex ||
                        now.currentTrack?.uniqueKey != s.currentTrack?.uniqueKey) return@launch
                    val blocked = library.favorites.value.mapTo(hashSetOf()) { it.bvid }
                    val index = (now.currentIndex + 1 until now.queue.size).firstOrNull { now.queue[it].bvid !in blocked }
                    if (index != null) playIndex(index)
                    else if (fromUser) Toast.makeText(context, "暂时没有新的心动推荐，请稍后重试", Toast.LENGTH_SHORT).show()
                }
            }
            return
        }
        val nextIndex = when {
            !fromUser && s.playMode == PlayMode.REPEAT_ONE -> s.currentIndex
            s.playMode == PlayMode.SHUFFLE && s.queue.size > 1 -> {
                var picked = Random.nextInt(s.queue.size)
                if (picked == s.currentIndex) picked = (picked + 1) % s.queue.size
                picked
            }
            s.currentIndex + 1 < s.queue.size -> s.currentIndex + 1
            else -> 0
        }
        playIndex(nextIndex)
    }

    fun skipPrevious(restartCurrentIfPastIntro: Boolean = true) {
        val s = _state.value
        if (s.queue.isEmpty()) return
        if (restartCurrentIfPastIntro && _playbackPositionMs.value > 5000L) {
            seekTo(0L)
            return
        }
        val prevIndex = if (s.currentIndex - 1 >= 0) s.currentIndex - 1 else s.queue.lastIndex
        playIndex(prevIndex)
    }

    private fun onTrackEnded() {
        val s = _state.value
        s.currentTrack?.let { finished ->
            if (s.errorMessage == null) {
                val sessionKey = "${finished.bvid}_${s.currentIndex}"
                scope.launch(Dispatchers.IO) {
                    behaviorTracker.recordBehavior(
                        track = finished,
                        behavior = MusicBehaviorType.COMPLETE_PLAY,
                        sessionKey = sessionKey,
                    )
                }
            }
        }
        if (prefs.autoPlayNext.value || s.playMode == PlayMode.REPEAT_ONE) {
            skipNext(fromUser = false)
        }
    }

    fun cyclePlayMode() {
        val next = _state.value.playMode.next()
        prefs.setPlayMode(next)
        if (next == PlayMode.REPEAT_ONE) {
            _state.value.currentTrack?.let { cur ->
                scope.launch(Dispatchers.IO) {
                    behaviorTracker.recordBehavior(
                        track = cur,
                        behavior = MusicBehaviorType.MANUAL_REPEAT_ONE,
                    )
                }
            }
        }
        if (next == PlayMode.HEARTBEAT) {
            PlayerHaptics.triggerHeartbeatEntrance(context)
            roamPrefetchJob?.cancel()
            _state.update { it.copy(playMode = next, isRoaming = false) }
            activateHeartbeatMode()
        } else {
            heartbeatJob?.cancel()
            _state.update { it.copy(playMode = next, isHeartbeatLoading = false) }
            Toast.makeText(context, next.label, Toast.LENGTH_SHORT).show()
        }
    }

    private fun activateHeartbeatMode() {
        heartbeatJob?.cancel()
        val redHeartTracks = library.favorites.value
        val cur = _state.value.currentTrack
        val hasAiKey = prefs.deepSeekApiKey.value.isNotBlank()
        val toastText = when {
            redHeartTracks.isEmpty() -> "心动模式 · 红心歌单暂无歌曲，结合当前曲目为你推荐"
            hasAiKey -> "已开启心动模式 · 结合完整红心画像与 AI 定制推荐"
            else -> "已开启心动模式 · 已按完整红心画像生成心动歌单"
        }
        Toast.makeText(context, toastText, Toast.LENGTH_SHORT).show()

        heartbeatReplacingQueue = true
        _state.update { it.copy(isHeartbeatLoading = true) }
        heartbeatJob = scope.launch {
            val currentBvidSet = cur?.bvid?.takeIf { it.isNotBlank() }?.let { setOf(it) } ?: emptySet()
            val currentCanonicalSet = cur?.let { setOf(heartbeatEngine.qualityFilter.canonicalKeyForTrack(it)) } ?: emptySet()
            val heartBvidSet = redHeartTracks.map { it.bvid }.toSet()

            // Layer 1: Instant pure-discovery pop from persistent SQLite Heartbeat reserve (60-song bank)
            val reserveHit = kotlinx.coroutines.withContext(Dispatchers.IO) {
                reserveManager?.recordPoolVisit(ContentReserveConfig.HEARTBEAT_POOL_KEY)
                reserveManager?.popHeartbeatBatch(
                    count = 10,
                    redHeartTracks = redHeartTracks,
                    excludeBvids = currentBvidSet + heartBvidSet,
                    excludeCanonicals = currentCanonicalSet,
                )
            }
            val aiPicks = if (reserveHit != null && reserveHit.items.size >= 4) {
                if (reserveHit.needsRefill) {
                    scope.launch(Dispatchers.IO) {
                        reserveManager?.maybeScheduleHeartbeatRefill(
                            priority = PreloadPriority.P3_CORE_MUSIC,
                            isBackgroundWork = false,
                            allowAi = false,
                            favoritesProvider = { library.favorites.value },
                        )
                    }
                }
                reserveHit.items
            } else {
                // Layer 3: Online pure-discovery recall (fetching extra to top up SQLite reserve too!)
                val fetched = runCatching {
                    aiService.recommendHeartbeatTracks(
                        redHeartTracks = redHeartTracks,
                        currentTrack = cur,
                        excludeBvids = currentBvidSet + heartBvidSet,
                        excludeCanonicalKeys = currentCanonicalSet,
                        desiredCount = 16,
                        allowAi = true,
                    )
                }.getOrDefault(emptyList())
                val merged = (reserveHit?.items.orEmpty() + fetched).distinctBy { it.bvid }
                if (merged.size > 10) {
                    scope.launch(Dispatchers.IO) {
                        reserveManager?.ingestHeartbeatTracks(
                            tracks = merged.drop(10),
                            redHeartTracks = library.favorites.value,
                            source = "heartbeat_online",
                        )
                    }
                }
                merged.take(10)
            }

            if (!isActive) return@launch
            val latest = _state.value
            if (latest.playMode != PlayMode.HEARTBEAT) return@launch
            val prefix = latest.queue.take((latest.currentIndex + 1).coerceIn(0, latest.queue.size))
            val upcoming = kotlinx.coroutines.withContext(Dispatchers.Default) {
                heartbeatEngine.discoveryQueue(aiPicks, library.favorites.value, prefix)
            }
            if (!sameQueue(_state.value.queue, latest.queue) || _state.value.currentIndex != latest.currentIndex) {
                _state.update { it.copy(isHeartbeatLoading = false) }
                return@launch
            }
            if (upcoming.isEmpty()) {
                _state.update { it.copy(queue = prefix, isHeartbeatLoading = false) }
                return@launch
            }

            val latestCur = latest.currentTrack
            if (latestCur == null || latest.queue.isEmpty() || latest.currentIndex !in latest.queue.indices) {
                _state.update {
                    it.copy(
                        queue = upcoming,
                        currentIndex = 0,
                        isHeartbeatLoading = false,
                        isRoaming = false,
                    )
                }
                playIndex(0)
            } else {
                _state.update {
                    it.copy(
                        queue = prefix + upcoming,
                        isHeartbeatLoading = false,
                    )
                }
            }
        }
    }

    private fun maybePrefetchHeartbeat(currentIdx: Int, force: Boolean = false) {
        val s = _state.value
        if (s.playMode != PlayMode.HEARTBEAT) return
        if (!force && s.queue.size - currentIdx > 3) return
        if (heartbeatJob?.isActive == true) return
        heartbeatReplacingQueue = false

        heartbeatJob = scope.launch {
            _state.update { it.copy(isHeartbeatLoading = true) }
            val redHeartTracks = library.favorites.value
            val cur = _state.value.currentTrack
            val existingQueue = _state.value.queue
            val existingBvids = existingQueue.map { it.bvid }.toSet()
            val existingCanonicals = existingQueue.map { heartbeatEngine.qualityFilter.canonicalKeyForTrack(it) }.toSet()

            // Layer 1: Instant pure-discovery pop from persistent SQLite Heartbeat reserve
            val reserveHit = kotlinx.coroutines.withContext(Dispatchers.IO) {
                reserveManager?.popHeartbeatBatch(
                    count = 8,
                    redHeartTracks = redHeartTracks,
                    excludeBvids = existingBvids + redHeartTracks.map { it.bvid },
                    excludeCanonicals = existingCanonicals,
                )
            }
            val aiMore = if (reserveHit != null && reserveHit.items.size >= 4) {
                if (reserveHit.needsRefill) {
                    scope.launch(Dispatchers.IO) {
                        reserveManager?.maybeScheduleHeartbeatRefill(
                            priority = PreloadPriority.P3_CORE_MUSIC,
                            isBackgroundWork = false,
                            allowAi = false,
                            favoritesProvider = { library.favorites.value },
                        )
                    }
                }
                reserveHit.items
            } else {
                val fetched = runCatching {
                    aiService.recommendHeartbeatTracks(
                        redHeartTracks = redHeartTracks,
                        currentTrack = cur,
                        excludeBvids = existingBvids + redHeartTracks.map { it.bvid },
                        excludeCanonicalKeys = existingCanonicals,
                        desiredCount = 14,
                        allowAi = true,
                    )
                }.getOrDefault(emptyList())
                val merged = (reserveHit?.items.orEmpty() + fetched).distinctBy { it.bvid }
                if (merged.size > 8) {
                    scope.launch(Dispatchers.IO) {
                        reserveManager?.ingestHeartbeatTracks(
                            tracks = merged.drop(8),
                            redHeartTracks = library.favorites.value,
                            source = "heartbeat_online",
                        )
                    }
                }
                merged.take(8)
            }

            if (!isActive) return@launch
            val blended = kotlinx.coroutines.withContext(Dispatchers.Default) {
                heartbeatEngine.discoveryQueue(aiMore, library.favorites.value, existingQueue)
            }
            if (_state.value.playMode == PlayMode.HEARTBEAT && sameQueue(_state.value.queue, existingQueue) && blended.isNotEmpty()) {
                _state.update { it.copy(queue = it.queue + blended, isHeartbeatLoading = false) }
            } else {
                _state.update { it.copy(isHeartbeatLoading = false) }
            }
        }
    }

    fun reloadCurrentStreamForQualityChange() {
        val idx = _state.value.currentIndex
        if (idx >= 0) playIndex(idx)
    }

    private fun maybePrefetchRoam(currentIdx: Int) {
        val s = _state.value
        if (!s.isRoaming) return
        if (s.queue.size - currentIdx > 3) return
        if (roamPrefetchJob?.isActive == true) return
        val seed = s.currentTrack ?: return

        roamPrefetchJob = scope.launch {
            val exclude = _state.value.queue.map { it.bvid }.toSet()
            val more = runCatching {
                roamEngine.fetchNextRoamBatch(seed, _state.value.roamMode, exclude, desiredCount = 6)
            }.getOrDefault(emptyList())
            if (more.isNotEmpty()) {
                _state.update { it.copy(queue = it.queue + more) }
            }
        }
    }

    private fun updateTrackInQueue(index: Int, updated: Track) {
        _state.update { s ->
            if (index !in s.queue.indices) s
            else s.copy(
                queue = s.queue.toMutableList().apply { set(index, updated) },
                currentTrack = if (s.currentIndex == index) updated else s.currentTrack,
            )
        }
    }

    // --- Sleep Timer ---

    fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _state.update { it.copy(sleepTimerRemainingSec = 0) }
            return
        }
        var remaining = minutes * 60
        _state.update { it.copy(sleepTimerRemainingSec = remaining) }
        sleepTimerJob = scope.launch {
            while (remaining > 0 && isActive) {
                delay(1000L)
                remaining--
                _state.update { it.copy(sleepTimerRemainingSec = remaining) }
            }
            if (remaining <= 0) {
                mediaController?.pause()
                _state.update { it.copy(sleepTimerRemainingSec = 0) }
            }
        }
    }

    // --- Lyrics ---

    fun loadLyrics(track: Track, forceRefresh: Boolean = false) {
        lyricsJob?.cancel()
        translateJob?.cancel()
        val reqId = ++lyricsRequestSeq
        _state.update {
            it.copy(
                lyricsDocument = null,
                lyricCandidates = emptyList(),
                isLyricsLoading = true,
                isTranslatingLyrics = false,
                isAiRecognizingLyrics = false,
                aiLyricHint = null,
            )
        }
        lyricsJob = scope.launch {
            val res = runCatching { lyricsRepo.loadLyricsForTrack(track, forceRefresh) }.getOrNull()
            if (reqId != lyricsRequestSeq || !isSameSong(_state.value.currentTrack, track)) return@launch
            val doc = res?.activeDocument
            if (doc == null && prefs.autoAiLyrics.value && prefs.hasDeepSeekKey()) {
                // Automatic AI Lyric Recognition fallback when normal search misses!
                runAiRecognizeLyricsInternal(track, reqId)
                return@launch
            }
            _state.update {
                it.copy(
                    lyricsDocument = doc,
                    lyricCandidates = res?.candidates.orEmpty(),
                    isLyricsLoading = false,
                    aiLyricHint = if (doc == null) res?.rejectedReason else it.aiLyricHint,
                )
            }
            if (doc != null && _state.value.showLyricTranslation && LyricsRepository.needsChineseTranslation(doc)) {
                triggerLyricsTranslation(track, doc, reqId)
            }
        }
    }

    fun aiRecognizeLyrics(onMissingKey: () -> Unit = {}) {
        val track = _state.value.currentTrack ?: return
        if (!prefs.hasDeepSeekKey()) {
            onMissingKey()
            return
        }
        lyricsJob?.cancel()
        translateJob?.cancel()
        val reqId = ++lyricsRequestSeq
        lyricsJob = scope.launch {
            runAiRecognizeLyricsInternal(track, reqId)
        }
    }

    private suspend fun runAiRecognizeLyricsInternal(track: Track, reqId: Long) {
        _state.update {
            it.copy(
                isLyricsLoading = true,
                isAiRecognizingLyrics = true,
                aiLyricHint = "DeepSeek AI 正在识别真实原曲名…",
            )
        }
        val recognized = runCatching { aiService.recognizeSongForLyrics(track) }.getOrNull()
        if (reqId != lyricsRequestSeq || !isSameSong(_state.value.currentTrack, track)) return

        if (recognized == null) {
            _state.update {
                it.copy(
                    isLyricsLoading = false,
                    isAiRecognizingLyrics = false,
                    aiLyricHint = "AI 识别失败，请检查 DeepSeek API 配置",
                )
            }
            return
        }

        val query = listOf(recognized.songTitle, recognized.artist)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        _state.update {
            it.copy(aiLyricHint = "AI 识别为：$query")
        }
        val res = runCatching { lyricsRepo.searchByManualKeyword(track, query, isManualUserChoice = false) }.getOrNull()
        if (reqId != lyricsRequestSeq || !isSameSong(_state.value.currentTrack, track)) return
        val doc = res?.activeDocument
        _state.update {
            it.copy(
                lyricsDocument = doc,
                lyricCandidates = res?.candidates.orEmpty(),
                isLyricsLoading = false,
                isAiRecognizingLyrics = false,
            )
        }
        if (doc != null && _state.value.showLyricTranslation && LyricsRepository.needsChineseTranslation(doc)) {
            triggerLyricsTranslation(track, doc, reqId)
        }
    }

    fun searchManualLyrics(keyword: String) {
        val track = _state.value.currentTrack ?: return
        lyricsJob?.cancel()
        translateJob?.cancel()
        val reqId = ++lyricsRequestSeq
        _state.update { it.copy(isLyricsLoading = true, isTranslatingLyrics = false) }
        lyricsJob = scope.launch {
            val res = runCatching { lyricsRepo.searchByManualKeyword(track, keyword) }.getOrNull()
            if (reqId != lyricsRequestSeq || !isSameSong(_state.value.currentTrack, track)) return@launch
            val doc = res?.activeDocument
            _state.update {
                it.copy(
                    lyricsDocument = doc,
                    lyricCandidates = res?.candidates.orEmpty(),
                    isLyricsLoading = false,
                    aiLyricHint = if (doc == null) res?.rejectedReason else it.aiLyricHint,
                )
            }
            if (doc != null && _state.value.showLyricTranslation && LyricsRepository.needsChineseTranslation(doc)) {
                triggerLyricsTranslation(track, doc, reqId)
            }
        }
    }

    fun selectLyricCandidate(option: LyricSourceOption) {
        val track = _state.value.currentTrack ?: return
        translateJob?.cancel()
        val reqId = ++lyricsRequestSeq
        _state.update { it.copy(isLyricsLoading = true, isTranslatingLyrics = false) }
        scope.launch {
            val doc = lyricsRepo.selectCandidate(track, option)
            if (reqId != lyricsRequestSeq || !isSameSong(_state.value.currentTrack, track)) return@launch
            _state.update { it.copy(lyricsDocument = doc, isLyricsLoading = false) }
            if (doc != null && _state.value.showLyricTranslation && LyricsRepository.needsChineseTranslation(doc)) {
                triggerLyricsTranslation(track, doc, reqId)
            }
        }
    }

    fun toggleLyricTranslation() {
        setLyricTranslationEnabled(!_state.value.showLyricTranslation)
    }

    fun setLyricTranslationEnabled(enabled: Boolean) {
        prefs.setShowLyricTranslation(enabled)
        _state.update { it.copy(showLyricTranslation = enabled) }
        if (enabled) {
            val track = _state.value.currentTrack ?: return
            val doc = _state.value.lyricsDocument ?: return
            if (!doc.hasTranslation) {
                triggerLyricsTranslation(track, doc, lyricsRequestSeq)
            }
        }
    }

    private fun triggerLyricsTranslation(track: Track, doc: LyricsDocument, reqId: Long) {
        translateJob?.cancel()
        _state.update { it.copy(isTranslatingLyrics = true) }
        translateJob = scope.launch {
            val translated = runCatching { lyricsRepo.translateDocument(track, doc) }.getOrNull()
            if (reqId != lyricsRequestSeq || !isSameSong(_state.value.currentTrack, track)) return@launch
            _state.update { cur ->
                val curDoc = cur.lyricsDocument
                val merged = if (translated != null && curDoc != null && curDoc.sourceId == translated.sourceId) {
                    // Never overwrite a user offset that was adjusted while translation was in flight!
                    translated.copy(
                        offsetMs = curDoc.offsetMs,
                        userOffsetMs = curDoc.userOffsetMs,
                    )
                } else {
                    curDoc
                }
                cur.copy(
                    lyricsDocument = merged,
                    isTranslatingLyrics = false,
                )
            }
        }
    }

    fun adjustLyricOffset(deltaMs: Long) {
        val track = _state.value.currentTrack ?: return
        val currentOffset = _state.value.lyricsDocument?.effectiveOffsetMs ?: 0L
        scope.launch {
            val updated = lyricsRepo.updateOffset(track, currentOffset + deltaMs)
            if (updated != null && isSameSong(_state.value.currentTrack, track)) {
                _state.update { it.copy(lyricsDocument = updated) }
            }
        }
    }

    fun resetLyricOffset() {
        val track = _state.value.currentTrack ?: return
        scope.launch {
            val updated = lyricsRepo.resetOffset(track)
            if (updated != null && isSameSong(_state.value.currentTrack, track)) {
                _state.update { it.copy(lyricsDocument = updated) }
            }
        }
    }

    /**
     * "当前唱到这一句": calibrates offset so [lineIndex] aligns to the exact current ExoPlayer position.
     */
    fun calibrateLyricToLine(lineIndex: Int) {
        val track = _state.value.currentTrack ?: return
        val doc = _state.value.lyricsDocument ?: return
        if (!doc.isSynced) return
        val posMs = _playbackPositionMs.value
        val newOffset = LyricsTimeline.computeCalibrationOffsetMs(
            lines = doc.lines,
            lineIndex = lineIndex,
            currentPlaybackMs = posMs,
            timeScale = doc.timeScale,
        ) ?: return
        scope.launch {
            val updated = lyricsRepo.updateOffset(track, newOffset)
            if (updated != null && isSameSong(_state.value.currentTrack, track)) {
                _state.update { it.copy(lyricsDocument = updated) }
            }
        }
    }

    fun resetLyricsToAutoMatch() {
        val track = _state.value.currentTrack ?: return
        lyricsJob?.cancel()
        translateJob?.cancel()
        val reqId = ++lyricsRequestSeq
        _state.update {
            it.copy(
                isLyricsLoading = true,
                isTranslatingLyrics = false,
                aiLyricHint = null,
            )
        }
        lyricsJob = scope.launch {
            val res = runCatching { lyricsRepo.resetToAutoMatch(track) }.getOrNull()
            if (reqId != lyricsRequestSeq || !isSameSong(_state.value.currentTrack, track)) return@launch
            val doc = res?.activeDocument
            _state.update {
                it.copy(
                    lyricsDocument = doc,
                    lyricCandidates = res?.candidates.orEmpty(),
                    isLyricsLoading = false,
                    aiLyricHint = if (doc == null) res?.rejectedReason else null,
                )
            }
            if (doc != null && _state.value.showLyricTranslation && LyricsRepository.needsChineseTranslation(doc)) {
                triggerLyricsTranslation(track, doc, reqId)
            }
        }
    }

    // --- Equalizer DSP ---

    fun onEqualizerAttached(bands: List<EqualizerBandState>) {
        _state.update {
            it.copy(
                eqEnabled = prefs.eqEnabled.value,
                eqPreset = prefs.eqPreset.value,
                eqBands = bands,
            )
        }
    }

    fun setEqEnabled(enabled: Boolean) {
        prefs.setEqEnabled(enabled)
        val bands = PlaybackService.activeService?.setEqualizerEnabled(enabled) ?: _state.value.eqBands
        _state.update { it.copy(eqEnabled = enabled, eqBands = bands) }
    }

    fun selectEqPreset(preset: EqPreset) {
        prefs.setEqPreset(preset)
        val bands = PlaybackService.activeService?.applyEqualizerPreset(preset) ?: _state.value.eqBands
        _state.update { it.copy(eqPreset = preset, eqBands = bands) }
    }

    fun setEqBandLevel(bandIndex: Int, levelMb: Int) {
        prefs.setEqPreset(EqPreset.CUSTOM)
        val bands = PlaybackService.activeService?.setBandLevel(bandIndex, levelMb)
            ?: _state.value.eqBands.map { if (it.bandIndex == bandIndex) it.copy(levelMb = levelMb) else it }
        prefs.saveCustomEqLevels(bands.map { it.levelMb })
        _state.update { it.copy(eqPreset = EqPreset.CUSTOM, eqBands = bands) }
    }
}
