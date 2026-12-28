package com.bilipure.music.core.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.BiliVideoPlayResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Dual-direction pre-buffered ExoPlayer pool for landscape vertical video switching:
 * - Pre-resolves AND pre-buffers full-length streams for BOTH adjacent videos:
 *   1) `nextSlot` (upcoming recommended video when swiping UP)
 *   2) `prevSlot` (previous watched video when swiping DOWN)
 * - While dragging, the incoming card renders live frames directly from the pre-buffered slot.
 * - On swipe release, promotes the pre-buffered ExoPlayer directly into `activePlayer` in 0ms
 *   (and demotes the old `activePlayer` into the opposite slot so swiping back is ALSO 0ms!).
 */
@OptIn(UnstableApi::class)
class LandscapeAdjacentPreloadPool(
    private val context: Context,
    private val dataSourceFactory: OkHttpDataSource.Factory,
    initialPlayer: ExoPlayer,
) {
    data class SwapResult(
        val player: ExoPlayer,
        val playResult: BiliVideoPlayResult?,
        val activeIndex: Int,
    )

    private class Slot(
        var player: ExoPlayer,
        var bvid: String = "",
        var playResult: BiliVideoPlayResult? = null,
        var activeIndex: Int = 0,
        var firstFrameReady: Boolean = false,
        var listener: Player.Listener? = null,
    )

    var activePlayer: ExoPlayer = initialPlayer
        private set

    private var nextSlot: Slot? = null
    private var prevSlot: Slot? = null
    private var released = false

    // Reactive counter bumped whenever any slot renders its first frame so Compose updates incoming preview immediately
    var readyTick by mutableStateOf(0)
        private set

    private fun createPreloadPlayer(): ExoPlayer {
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        val tier = PlaybackPreloadCoordinator.currentNetworkTier()
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ tier.preloadTargetMs.coerceIn(3_000, 6_000),
                /* maxBufferMs = */ (tier.preloadTargetMs * 2).coerceIn(6_000, 12_000),
                /* bufferForPlaybackMs = */ tier.bufferForPlaybackMs,
                /* bufferForPlaybackAfterRebufferMs = */ tier.bufferForPlaybackAfterRebufferMs,
            )
            .setBackBuffer(2_000, false)
            .build()
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
        PlaybackPreloadCoordinator.onPlayerCreated()
        return ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(attrs, false)
            .setHandleAudioBecomingNoisy(true)
            .build().apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_OFF
                playWhenReady = false
            }
    }

    private fun ensureSlot(isNext: Boolean): Slot {
        val existing = if (isNext) nextSlot else prevSlot
        if (existing != null) return existing
        val created = Slot(player = createPreloadPlayer())
        attachSlotListener(created)
        if (isNext) nextSlot = created else prevSlot = created
        return created
    }

    private fun attachSlotListener(slot: Slot) {
        slot.listener?.let { slot.player.removeListener(it) }
        val l = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                if (slot.player !== activePlayer) {
                    slot.firstFrameReady = true
                    readyTick++
                }
            }
        }
        slot.listener = l
        slot.player.addListener(l)
    }

    private fun detachSlotListener(slot: Slot) {
        slot.listener?.let { slot.player.removeListener(it) }
        slot.listener = null
    }

    /**
     * One-active + one-prewarm (`nextSlot`) resource-friendly preloading:
     * - Respects `PlaybackPreloadCoordinator.isPreloadAllowedNow()` so P0 playback NEVER competes for bandwidth.
     * - For `prevSlot` (swipe down), only caches resolved stream URLs without spinning up a 3rd hardware decoder!
     * - Supports BOTH Bilibili DASH/MP4 and AcFun HLS streams.
     */
    suspend fun prewarmSlot(
        isNext: Boolean,
        target: BiliVideoItem?,
        biliApi: BiliApiService,
        acFunService: com.bilipure.music.core.video.acfun.AcFunVideoService? = null,
    ) {
        if (released || target == null || target.bvid.isBlank() || target.isYouTube) return
        if (!PlaybackPreloadCoordinator.isPreloadAllowedNow()) return

        // Default one-active + one-standby policy: only allocate a standby ExoPlayer decoder for `nextSlot`!
        // For `prevSlot`, pre-resolve & cache stream metadata so swipe-back is fast without 3 decoders.
        if (!isNext && prevSlot == null) {
            withContext(Dispatchers.IO) {
                val plat = com.bilipure.music.core.recommendation.ContentIdentity.videoPlatformOf(target)
                if (SharedVideoHandoffPool.getStreamCache(target.bvid, platform = plat) == null) {
                    if (target.isAcFun && acFunService != null) {
                        runCatching { acFunService.resolveVideoDetailAndStreams(target).playResult }
                            .getOrNull()?.let { SharedVideoHandoffPool.putStreamCache(target.bvid, it, platform = "acfun") }
                    } else if (!target.isAcFun) {
                        runCatching { biliApi.resolveVideoStreams(bvid = target.bvid, cid = target.cid, preferredQn = 64) }
                            .getOrNull()?.let { SharedVideoHandoffPool.putStreamCache(target.bvid, it, platform = "bilibili") }
                    }
                }
            }
            return
        }

        val existing = if (isNext) nextSlot else prevSlot
        if (existing != null && existing.bvid == target.bvid) return
        PlaybackPreloadCoordinator.recordPreloadAttempt()

        val plat = com.bilipure.music.core.recommendation.ContentIdentity.videoPlatformOf(target)
        val resolved = withContext(Dispatchers.IO) {
            val cached = SharedVideoHandoffPool.getStreamCache(target.bvid, platform = plat)
            if (cached != null && cached.options.isNotEmpty()) {
                cached
            } else if (target.isAcFun && acFunService != null) {
                runCatching { acFunService.resolveVideoDetailAndStreams(target).playResult }
                    .getOrNull()?.also { SharedVideoHandoffPool.putStreamCache(target.bvid, it, platform = "acfun") }
            } else if (!target.isAcFun) {
                runCatching {
                    biliApi.resolveVideoStreams(bvid = target.bvid, cid = target.cid, preferredQn = 64)
                }.getOrNull()?.also { res ->
                    SharedVideoHandoffPool.putStreamCache(target.bvid, res, platform = "bilibili")
                }
            } else null
        }

        if (released || !PlaybackPreloadCoordinator.isPreloadAllowedNow()) return

        val vUrl: String
        val aUrl: String
        val isHls: Boolean
        val activeIdx: Int
        if (resolved != null && resolved.options.isNotEmpty()) {
            activeIdx = resolved.activeIndex.coerceIn(0, resolved.options.lastIndex)
            val opt = resolved.options[activeIdx]
            vUrl = opt.videoUrl
            aUrl = opt.audioUrl
            isHls = opt.isHls || opt.videoUrl.contains(".m3u8", ignoreCase = true)
        } else if (!target.isAcFun) {
            val mp4 = withContext(Dispatchers.IO) {
                runCatching {
                    val cid = if (target.cid > 0L) target.cid else biliApi.getVideoDetail(target.bvid).cid
                    if (cid > 0L) biliApi.resolveVideoHtml5Fallback(target.bvid, cid) else null
                }.getOrNull()
            } ?: return
            activeIdx = 0
            vUrl = mp4.videoUrl
            aUrl = ""
            isHls = false
        } else {
            return
        }
        if (vUrl.isBlank() || released) return

        withContext(Dispatchers.Main) {
            if (released || !PlaybackPreloadCoordinator.isPreloadAllowedNow()) return@withContext
            val slot = ensureSlot(isNext)
            if (slot.bvid == target.bvid) return@withContext
            slot.bvid = target.bvid
            slot.playResult = resolved
            slot.activeIndex = activeIdx
            slot.firstFrameReady = false

            val mediaSource = if (isHls) {
                androidx.media3.exoplayer.hls.HlsMediaSource.Factory(dataSourceFactory)
                    .setAllowChunklessPreparation(true)
                    .createMediaSource(MediaItem.fromUri(vUrl))
            } else {
                val videoSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(vUrl))
                if (aUrl.isNotBlank()) {
                    val audioSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                        .createMediaSource(MediaItem.fromUri(aUrl))
                    MergingMediaSource(videoSource, audioSource)
                } else {
                    videoSource
                }
            }
            slot.player.volume = 0f
            slot.player.repeatMode = Player.REPEAT_MODE_OFF
            slot.player.setMediaSource(mediaSource, 0L)
            slot.player.playWhenReady = false
            slot.player.prepare()
        }
    }

    /** Returns the pre-buffered player & first-frame readiness for an incoming drag card, if preloaded. */
    fun getPreviewSlotFor(bvid: String): Pair<ExoPlayer, Boolean>? {
        if (bvid.isBlank()) return null
        nextSlot?.takeIf { it.bvid == bvid }?.let { return it.player to it.firstFrameReady }
        prevSlot?.takeIf { it.bvid == bvid }?.let { return it.player to it.firstFrameReady }
        return null
    }

    /** Gently plays the incoming slot muted while the user is actively dragging it into view; pauses when drag stops. */
    fun setDragPreviewPlaying(bvid: String?, playing: Boolean) {
        if (released) return
        listOfNotNull(nextSlot, prevSlot).forEach { slot ->
            if (slot.player !== activePlayer) {
                val shouldPlay = playing && bvid != null && slot.bvid == bvid
                slot.player.volume = 0f
                if (slot.player.playWhenReady != shouldPlay) {
                    slot.player.playWhenReady = shouldPlay
                }
            }
        }
    }

    /**
     * Promotes the matching pre-buffered slot (`nextSlot` or `prevSlot`) to `activePlayer` in 0ms!
     * Demotes the old `activePlayer` into the opposite slot (keeping its buffer alive for instant swipe-back).
     */
    fun trySwapTo(
        targetBvid: String,
        currentBvid: String,
        currentPlayResult: BiliVideoPlayResult?,
        currentActiveIndex: Int,
    ): SwapResult? {
        if (released || targetBvid.isBlank()) return null

        val matchingNext = nextSlot?.takeIf { it.bvid == targetBvid }
        val matchingPrev = prevSlot?.takeIf { it.bvid == targetBvid }
        val promotedSlot = matchingNext ?: matchingPrev ?: return null
        val wasNext = matchingNext != null

        val oldActive = activePlayer
        oldActive.volume = 0f
        oldActive.playWhenReady = false
        oldActive.clearVideoSurface()

        detachSlotListener(promotedSlot)
        val promotedPlayer = promotedSlot.player
        promotedPlayer.clearVideoSurface()
        val promotedResult = promotedSlot.playResult
        val promotedIdx = promotedSlot.activeIndex

        activePlayer = promotedPlayer
        promotedPlayer.volume = 1f
        promotedPlayer.repeatMode = Player.REPEAT_MODE_OFF
        promotedPlayer.playWhenReady = true

        // Demote old activePlayer into the opposite slot so swiping back is ALSO 0ms instant!
        val demotedSlot = Slot(
            player = oldActive,
            bvid = currentBvid,
            playResult = currentPlayResult,
            activeIndex = currentActiveIndex,
            firstFrameReady = true,
        )
        attachSlotListener(demotedSlot)

        if (wasNext) {
            // Recycle previous prevSlot player into idle nextSlot (to be prewarmed for the new next video)
            val recycledPrev = prevSlot
            prevSlot = demotedSlot
            if (recycledPrev != null && recycledPrev.player !== promotedPlayer && recycledPrev.player !== oldActive) {
                recycledPrev.bvid = ""
                recycledPrev.playResult = null
                recycledPrev.firstFrameReady = false
                recycledPrev.player.stop()
                recycledPrev.player.clearMediaItems()
                nextSlot = recycledPrev
            } else {
                nextSlot = null
            }
        } else {
            val recycledNext = nextSlot
            nextSlot = demotedSlot
            if (recycledNext != null && recycledNext.player !== promotedPlayer && recycledNext.player !== oldActive) {
                recycledNext.bvid = ""
                recycledNext.playResult = null
                recycledNext.firstFrameReady = false
                recycledNext.player.stop()
                recycledNext.player.clearMediaItems()
                prevSlot = recycledNext
            } else {
                prevSlot = null
            }
        }

        readyTick++
        PlaybackPreloadCoordinator.recordPreloadHit()
        return SwapResult(
            player = promotedPlayer,
            playResult = promotedResult,
            activeIndex = promotedIdx,
        )
    }

    fun pauseInactiveSlots() {
        listOfNotNull(nextSlot, prevSlot).forEach { slot ->
            if (slot.player !== activePlayer) {
                slot.player.volume = 0f
                slot.player.playWhenReady = false
            }
        }
    }

    fun releaseAll() {
        if (released) return
        released = true
        val distinctPlayers = buildSet {
            add(activePlayer)
            nextSlot?.let {
                detachSlotListener(it)
                add(it.player)
            }
            prevSlot?.let {
                detachSlotListener(it)
                add(it.player)
            }
        }
        nextSlot = null
        prevSlot = null
        distinctPlayers.forEach { p ->
            runCatching {
                p.stop()
                p.release()
            }
            PlaybackPreloadCoordinator.onPlayerReleased()
        }
    }
}
