package com.bilipure.music.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.bilipure.music.core.recommend.RecommendationConfig
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Real viewport exposure & dwell tracker for LazyColumn recommendation feeds:
 * - Measures each item's ACTUAL visible area fraction within the viewport (`visiblePx / itemSizePx`).
 * - Only fires [onGenuineExposure] when an item stays >= 50% visible for >= 1,000 ms (prevents
 *   prefetched or off-screen cards from ever being falsely marked as seen!).
 * - Fires [onDwell3s] when an item stays >= 50% visible for >= 3,000 ms (+1 interest signal).
 * - Fires [onFastSwipe] when an item enters and leaves the viewport in < 850 ms without being clicked
 *   (-1 weak negative signal; does NOT trigger persistent exposure cooldown).
 */
@Composable
fun <T> LazyListExposureTracker(
    listState: LazyListState,
    enabled: Boolean,
    items: List<T>,
    itemKey: (T) -> Any,
    onGenuineExposure: (T) -> Unit,
    onDwell3s: (T) -> Unit = {},
    onFastSwipe: (T) -> Unit = {},
    onDwell8s: (T) -> Unit = {},
) {
    val latestItems by rememberUpdatedState(items)
    val latestExposure by rememberUpdatedState(onGenuineExposure)
    val latestDwell by rememberUpdatedState(onDwell3s)
    val latestDwell8 by rememberUpdatedState(onDwell8s)
    val latestFastSwipe by rememberUpdatedState(onFastSwipe)

    val activeTimers = remember { HashMap<Any, Pair<Long, Job>>() }
    val exposedKeys = remember { HashSet<Any>() }
    val dwelledKeys = remember { HashSet<Any>() }
    val dwelled8Keys = remember { HashSet<Any>() }

    DisposableEffect(enabled) {
        onDispose {
            activeTimers.values.forEach { (_, job) -> job.cancel() }
            activeTimers.clear()
        }
    }

    LaunchedEffect(listState, enabled) {
        if (!enabled) {
            activeTimers.values.forEach { (_, job) -> job.cancel() }
            activeTimers.clear()
            return@LaunchedEffect
        }
        snapshotFlow {
            val info = listState.layoutInfo
            val vpStart = info.viewportStartOffset
            val vpEnd = info.viewportEndOffset
            val qualifiedKeys = LinkedHashSet<Any>()
            for (itemInfo in info.visibleItemsInfo) {
                val size = itemInfo.size
                if (size <= 0) continue
                val start = maxOf(itemInfo.offset, vpStart)
                val end = minOf(itemInfo.offset + size, vpEnd)
                val visiblePx = (end - start).coerceAtLeast(0)
                val ratio = visiblePx.toFloat() / size.toFloat()
                if (ratio >= RecommendationConfig.EXPOSURE_MIN_VISIBLE_RATIO) {
                    qualifiedKeys += itemInfo.key
                }
            }
            qualifiedKeys.toSet()
        }
            .distinctUntilChanged()
            .collect { visibleNow ->
                val byKey = latestItems.associateBy(itemKey)
                val now = System.currentTimeMillis()

                // 1. Cancel timers for cards that left the >= 50% viewport; detect fast swipe if < 850ms
                val leaving = activeTimers.keys.filterNot { it in visibleNow }
                for (k in leaving) {
                    val pair = activeTimers.remove(k) ?: continue
                    pair.second.cancel()
                    val elapsed = now - pair.first
                    if (elapsed in 120L..RecommendationConfig.FAST_SWIPE_MAX_DURATION_MS && k !in exposedKeys) {
                        byKey[k]?.let { latestFastSwipe(it) }
                    }
                }

                // 2. Start exposure + dwell timers for newly >= 50% visible recommendation cards
                for (k in visibleNow) {
                    if (k in activeTimers) continue
                    val targetItem = byKey[k] ?: continue
                    val job = launch {
                        if (k !in exposedKeys) {
                            delay(RecommendationConfig.EXPOSURE_MIN_DURATION_MS)
                            exposedKeys += k
                            latestExposure(targetItem)
                        }
                        if (k !in dwelledKeys) {
                            val remaining = (RecommendationConfig.DWELL_POSITIVE_DURATION_MS -
                                RecommendationConfig.EXPOSURE_MIN_DURATION_MS).coerceAtLeast(0L)
                            if (remaining > 0L) delay(remaining)
                            dwelledKeys += k
                            latestDwell(targetItem)
                        }
                        if (k !in dwelled8Keys) {
                            delay(5_000L)
                            dwelled8Keys += k
                            latestDwell8(targetItem)
                        }
                    }
                    activeTimers[k] = now to job
                }
            }
    }
}
