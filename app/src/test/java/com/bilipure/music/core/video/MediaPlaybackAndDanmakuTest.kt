package com.bilipure.music.core.video

import com.bilipure.music.domain.model.BiliDanmakuItem
import com.bilipure.music.player.LoudnessProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class MediaPlaybackAndDanmakuTest {

    private fun sineWave(amplitude: Double, count: Int = 2048): ShortArray =
        ShortArray(count) { i ->
            (sin(2.0 * Math.PI * i / 64.0) * amplitude * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
        }

    private fun rms(samples: ShortArray): Double {
        var sumSq = 0.0
        for (s in samples) {
            val n = s.toDouble() / 32768.0
            sumSq += n * n
        }
        return sqrt(sumSq / samples.size)
    }

    @Test
    fun loudnessProcessorNormalizesQuietAndLoudTracksWithoutClipping() {
        val quiet = sineWave(0.08)
        val loud = sineWave(0.85)

        val normQuiet = LoudnessProcessor.normalizePcm16(quiet)
        val normLoud = LoudnessProcessor.normalizePcm16(loud)

        val origGap = abs(rms(loud) - rms(quiet))
        val normGap = abs(rms(normLoud) - rms(normQuiet))
        assertTrue("Loudness normalization must shrink quiet/loud gap ($normGap < $origGap)", normGap < origGap * 0.45)

        // Soft-knee limiter prevents hard digital clipping even on 3.0x hot input
        val clipped = LoudnessProcessor.softClipSample(3.0)
        assertTrue("Soft-knee output must remain strictly below 1.0 (got $clipped)", clipped in 0.85..0.996)
        assertEquals(0.5, LoudnessProcessor.softClipSample(0.5), 1e-6)
    }

    @Test
    fun danmakuProcessorMergesBurstDuplicatesAndShedsExtremeDensity() {
        // 6 identical "哈哈哈" within 1.5s + 1 separate "哈哈哈" 5 seconds later
        val burst = List(6) { i ->
            BiliDanmakuItem(timeMs = 10_000L + i * 250L, mode = 1, fontSizeSp = 25, colorRgb = 0xFFFFFF, text = "哈哈哈")
        } + BiliDanmakuItem(timeMs = 16_000L, mode = 1, fontSizeSp = 25, colorRgb = 0xFFFFFF, text = "哈哈哈")

        val merged = DanmakuProcessor.optimize(burst, mergeWindowMs = 2_500L, maxPerSecond = 20)
        assertEquals(2, merged.size)
        assertEquals("哈哈哈 ×6", merged[0].text)
        assertEquals("哈哈哈", merged[1].text)

        // Density shedding: 80 unique danmakus inside 1 second must be capped to maxPerSecond=20
        val flood = List(80) { i ->
            BiliDanmakuItem(timeMs = 30_000L + i * 10L, mode = 1, fontSizeSp = 25, colorRgb = 0xFFFFFF, text = "弹幕内容$i")
        }
        val shed = DanmakuProcessor.optimize(flood, maxPerSecond = 20)
        assertEquals(20, shed.size)
    }

    @Test
    fun videoPlaybackPositionStoreSavesMidPositionAndClearsEdges() {
        VideoPlaybackPositionStore.save("BV1POS1", 101L, positionMs = 45_000L, durationMs = 120_000L)
        assertEquals(45_000L, VideoPlaybackPositionStore.get("BV1POS1", 101L))

        // Nearly finished (>=95%) clears saved position so next play starts from beginning
        VideoPlaybackPositionStore.save("BV1POS1", 101L, positionMs = 116_000L, durationMs = 120_000L)
        assertEquals(0L, VideoPlaybackPositionStore.get("BV1POS1", 101L))

        // Too close to start (<5s) is not saved
        VideoPlaybackPositionStore.save("BV1POS2", 202L, positionMs = 2_000L, durationMs = 120_000L)
        assertEquals(0L, VideoPlaybackPositionStore.get("BV1POS2", 202L))
    }
}
