package com.bilipure.music.core.ai

import com.bilipure.music.domain.model.BiliVideoAiContext
import com.bilipure.music.domain.model.BiliVideoChapter
import com.bilipure.music.domain.model.BiliVideoSubtitleLine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoAdDetectorTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun parseAndSanitizeAiResponse_filtersLowConfidenceShortAndFullVideoFalsePositives() {
        val raw = json.parseToJsonElement(
            """
            {
              "ads": [
                {"start_sec": 90, "end_sec": 150, "label": "某品牌耳机推广", "confidence": 0.92},
                {"start_sec": 200, "end_sec": 205, "label": "太短误判", "confidence": 0.95},
                {"start_sec": 240, "end_sec": 290, "label": "低置信猜测", "confidence": 0.45},
                {"start_sec": 10, "end_sec": 580, "label": "整期产品评测误判", "confidence": 0.88}
              ]
            }
            """.trimIndent(),
        ).jsonObject

        val result = VideoAdDetector.parseAndSanitizeAiResponse(raw, durationSec = 600)
        assertEquals(1, result.size)
        assertEquals(90, result.first().startSec)
        assertEquals(150, result.first().endSec)
        assertEquals("某品牌耳机推广", result.first().label)
    }

    @Test
    fun sanitizeSegments_mergesAdjacentAndOverlappingAdSegments() {
        val merged = VideoAdDetector.sanitizeSegments(
            raw = listOf(
                VideoAdSegment(startSec = 100, endSec = 130, label = "口播A", confidence = 0.82),
                VideoAdSegment(startSec = 132, endSec = 165, label = "口播B", confidence = 0.91),
            ),
            durationSec = 600,
        )
        assertEquals(1, merged.size)
        assertEquals(100, merged.first().startSec)
        assertEquals(165, merged.first().endSec)
        assertEquals(0.91, merged.first().confidence, 0.001)
    }

    @Test
    fun detectLocalHeuristicSegments_findsExplicitSponsorChapter() {
        val ctx = BiliVideoAiContext(
            bvid = "BV1testChapter",
            title = "一周数码体验分享",
            authorName = "测试UP",
            durationSec = 500,
            chapters = listOf(
                BiliVideoChapter("开场引入", 0),
                BiliVideoChapter("恰饭推广", 120),
                BiliVideoChapter("正片实测", 185),
            ),
        )

        val segs = VideoAdDetector.detectLocalHeuristicSegments(ctx)
        assertEquals(1, segs.size)
        assertEquals(120, segs.first().startSec)
        assertEquals(185, segs.first().endSec)
    }

    @Test
    fun detectLocalHeuristicSegments_pairsCommunityAirdropWithSponsorDanmaku() {
        val ctx = BiliVideoAiContext(
            bvid = "BV1testAirdrop",
            title = "深度科普视频",
            authorName = "科普UP",
            durationSec = 600,
            sampledDanmakus = listOf(
                142 to "哈哈哈丝滑小连招",
                145 to "恰饭时间到",
                148 to "感谢金主爸爸",
            ),
            topComments = listOf(
                "课代表指路，空降 03:20 回到正片！",
            ),
        )

        val segs = VideoAdDetector.detectLocalHeuristicSegments(ctx)
        assertEquals(1, segs.size)
        assertEquals(148, segs.first().startSec)
        assertEquals(200, segs.first().endSec)
    }

    @Test
    fun buildAdEvidencePrompt_includesSponsorDanmakusAndTimestampedSubtitles() {
        val ctx = BiliVideoAiContext(
            bvid = "BV1prompt",
            title = "AI 工具盘点",
            authorName = "效率UP",
            durationSec = 420,
            sampledDanmakus = listOf(
                85 to "丝滑小连招恰饭",
                140 to "空降成功",
            ),
            subtitles = listOf(
                BiliVideoSubtitleLine(84.0, 88.0, "说到效率就不得不提今天的赞助商"),
                BiliVideoSubtitleLine(138.0, 142.0, "点击评论区置顶蓝链即可领券"),
            ),
        )

        val prompt = VideoAdDetector.buildAdEvidencePrompt(ctx)
        assertTrue(prompt.contains("疑似恰饭/空降弹幕线索"))
        assertTrue(prompt.contains("[85s"))
        assertTrue(prompt.contains("[84s]"))
        assertTrue(prompt.contains("赞助商"))
    }
}
