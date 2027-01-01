package com.bilipure.music.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.live.LiveDanmakuConfig
import com.bilipure.music.core.live.LiveDanmakuKind
import com.bilipure.music.core.live.LiveDanmakuMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import java.util.concurrent.ConcurrentLinkedQueue

private class QueuedLiveDanmaku(
    val message: LiveDanmakuMessage,
    val enqueuedMonoMs: Long,
)

private class LiveActiveDanmakuSlot(
    val text: String,
    val colorRgb: Int,
    val lane: Int,
    val spawnTimeMs: Long,
    var textWidthPx: Float,
    var durationMs: Float,
)

/**
 * Decoupled real-time Live Danmaku Overlay:
 * - Uses an arrival-time queue with monotonic [SystemClock.elapsedRealtime] (NEVER relies on VOD timestamps or wall clock!).
 * - Incoming WebSocket danmaku are queued into a lock-free [ConcurrentLinkedQueue] without triggering
 *   Compose recomposition of the surrounding player tree!
 * - Renders directly onto native Canvas with pre-allocated Paints, lane collision avoidance,
 *   short-window duplicate filtering, keyword blocking, and burst shedding when room traffic spikes.
 */
@Composable
fun LiveDanmakuOverlay(
    roomKey: String,
    messageFlow: Flow<LiveDanmakuMessage>,
    isPlaying: Boolean,
    config: LiveDanmakuConfig,
    isLandscape: Boolean,
    modifier: Modifier = Modifier,
    onMessageReceived: (() -> Unit)? = null,
    onMessageRendered: (() -> Unit)? = null,
    onMessageFiltered: (() -> Unit)? = null,
) {
    if (!config.enabled) return

    val density = LocalDensity.current
    val pendingQueue = remember(roomKey) { ConcurrentLinkedQueue<QueuedLiveDanmaku>() }
    val activeSlots = remember(roomKey) { ArrayList<LiveActiveDanmakuSlot>(48) }
    val recentDedupMap = remember(roomKey) { HashMap<String, Long>(64) }
    var frameTick by remember(roomKey) { mutableLongStateOf(0L) }

    val latestConfig by rememberUpdatedState(config)
    val latestPlaying by rememberUpdatedState(isPlaying)
    val latestOnReceived by rememberUpdatedState(onMessageReceived)
    val latestOnRendered by rememberUpdatedState(onMessageRendered)
    val latestOnFiltered by rememberUpdatedState(onMessageFiltered)

    // Collect incoming real-time danmaku into lock-free queue (zero player recomposition!)
    LaunchedEffect(roomKey, messageFlow) {
        pendingQueue.clear()
        activeSlots.clear()
        recentDedupMap.clear()
        messageFlow.collect { msg ->
            if (msg.kind == LiveDanmakuKind.CHAT && msg.text.isNotBlank()) {
                latestOnReceived?.invoke()
                // Shed oldest queued messages under extreme bursts so memory stays flat
                while (pendingQueue.size >= 80) {
                    pendingQueue.poll()
                    latestOnFiltered?.invoke()
                }
                pendingQueue.offer(QueuedLiveDanmaku(msg, SystemClock.elapsedRealtime()))
            }
        }
    }

    // Smooth VSync frame ticker while playing
    LaunchedEffect(roomKey, isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        while (isActive) {
            withFrameNanos { nanos ->
                frameTick = nanos
            }
        }
    }

    val fillPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val strokePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    val baseSp = if (isLandscape) 18.0f else 13.5f
    val topInsetPx = with(density) { (if (isLandscape) 10.dp else 6.dp).toPx() }
    val horizontalGapPx = with(density) { (if (isLandscape) 32.dp else 20.dp).toPx() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        val tick = frameTick
        if (tick < 0L) return@Canvas
        val canvasW = size.width
        val canvasH = size.height
        if (canvasW <= 2f || canvasH <= 2f) return@Canvas

        val cfg = latestConfig
        val nowMs = SystemClock.elapsedRealtime()

        val fontSizePx = with(density) { (baseSp * cfg.fontScale).sp.toPx() }.coerceIn(18f, 90f)
        fillPaint.textSize = fontSizePx
        strokePaint.textSize = fontSizePx
        strokePaint.strokeWidth = (fontSizePx * 0.13f).coerceIn(1.8f, 4.4f)

        val fm = fillPaint.fontMetrics
        val lineHeightPx = (fm.descent - fm.ascent) * 1.25f
        val baselineOffset = -fm.ascent
        val usableH = ((canvasH - topInsetPx * 2f) * cfg.areaFraction).coerceAtLeast(lineHeightPx)
        val laneCount = (usableH / lineHeightPx).toInt().coerceIn(1, 18)
        val baseTraverseMs = (if (isLandscape) 7_800f else 6_000f) / cfg.speedMultiplier.coerceIn(0.5f, 2.0f)

        // 1. Prune finished slots
        val iter = activeSlots.iterator()
        while (iter.hasNext()) {
            val s = iter.next()
            if (nowMs - s.spawnTimeMs > s.durationMs) {
                iter.remove()
            }
        }

        // 2. Drain newly arrived messages up to density cap
        if (latestPlaying) {
            var spawned = 0
            while (spawned < 6 && activeSlots.size < cfg.maxActiveCount) {
                val queued = pendingQueue.poll() ?: break
                val msg = queued.message
                // Drop stale queued bursts older than 2.8s on monotonic clock
                if (nowMs - queued.enqueuedMonoMs > 2_800L) {
                    latestOnFiltered?.invoke()
                    continue
                }
                // Keyword block check
                if (cfg.blockedKeywords.any { kw -> kw.isNotBlank() && msg.text.contains(kw, ignoreCase = true) }) {
                    latestOnFiltered?.invoke()
                    continue
                }
                // Short-window duplicate filter (2.2s)
                if (cfg.dedupEnabled) {
                    val norm = msg.text.trim().lowercase()
                    val lastSeen = recentDedupMap[norm]
                    if (lastSeen != null && nowMs - lastSeen < 2_200L) {
                        latestOnFiltered?.invoke()
                        continue
                    }
                    recentDedupMap[norm] = nowMs
                    if (recentDedupMap.size > 120) {
                        recentDedupMap.entries.removeIf { nowMs - it.value > 5_000L }
                    }
                }

                val textW = fillPaint.measureText(msg.text)
                val duration = (baseTraverseMs * (1f + (textW / canvasW) * 0.25f)).coerceIn(2_400f, 15_000f)

                // Find first collision-free lane
                var chosenLane = -1
                for (lane in 0 until laneCount) {
                    val laneBlocked = activeSlots.any { slot ->
                        if (slot.lane != lane) return@any false
                        val elapsed = (nowMs - slot.spawnTimeMs).coerceAtLeast(0L).toFloat()
                        val progress = elapsed / slot.durationMs
                        val slotX = canvasW - progress * (canvasW + slot.textWidthPx)
                        val slotRight = slotX + slot.textWidthPx
                        slotRight + horizontalGapPx > canvasW
                    }
                    if (!laneBlocked) {
                        chosenLane = lane
                        break
                    }
                }
                if (chosenLane >= 0) {
                    activeSlots += LiveActiveDanmakuSlot(
                        text = msg.text,
                        colorRgb = msg.colorRgb,
                        lane = chosenLane,
                        spawnTimeMs = nowMs,
                        textWidthPx = textW,
                        durationMs = duration,
                    )
                    latestOnRendered?.invoke()
                    spawned++
                } else {
                    latestOnFiltered?.invoke()
                }
            }
        }

        // 3. Draw active danmaku slots
        val alphaInt = (cfg.opacity.coerceIn(0.15f, 1.0f) * 255f).toInt()
        val strokeAlphaInt = (alphaInt * 0.85f).toInt()
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            for (slot in activeSlots) {
                val elapsed = (nowMs - slot.spawnTimeMs).coerceAtLeast(0L).toFloat()
                val progress = (elapsed / slot.durationMs).coerceIn(0f, 1.05f)
                val x = canvasW - progress * (canvasW + slot.textWidthPx)
                val y = topInsetPx + slot.lane * lineHeightPx + baselineOffset
                strokePaint.color = (strokeAlphaInt shl 24) or 0x000000
                fillPaint.color = (alphaInt shl 24) or (slot.colorRgb and 0x00FFFFFF)
                native.drawText(slot.text, x, y, strokePaint)
                native.drawText(slot.text, x, y, fillPaint)
            }
        }
    }
}
