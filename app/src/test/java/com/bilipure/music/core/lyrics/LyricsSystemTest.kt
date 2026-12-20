package com.bilipure.music.core.lyrics

import com.bilipure.music.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Repeatable unit tests for the refactored Lite Music Lyrics System:
 * - Bilibili title parsing (noise cleanup, 《》, Artist - Song, Song - Artist, mixed CN/EN, feat., multi-P)
 * - Candidate confidence scoring (same-name diff-artist, version conflicts, min threshold, instrumental)
 * - LRC parsing (ms/cs/ds, multi-timestamp, [offset:], duplicates, abnormal timestamps, plain text)
 * - Timeline binary search, -1 pre-intro guard, ±60s calibration, "当前唱到这一句", anchor auto-calibration
 * - Ordered 1-to-1 bilingual alignment & indexed online translation parser
 */
class LyricsSystemTest {

    private fun track(
        bvid: String = "BV1TEST0001",
        cid: Long = 1001L,
        title: String,
        artist: String = "音乐搬运工",
        durationSec: Int = 240,
        pageIndex: Int = 1,
        totalPages: Int = 1,
        pageTitle: String = "",
    ) = Track(
        bvid = bvid,
        cid = cid,
        title = title,
        artist = artist,
        durationSec = durationSec,
        pageIndex = pageIndex,
        totalPages = totalPages,
        pageTitle = pageTitle,
    )

    // 1. Bilibili title parser: mixed CN/EN, noise cleanup, 《》, multi-P, uploader exclusion
    @Test
    fun titleParserCleansBiliNoiseAndExtractsSongArtistAndMultiPage() {
        val noisy = track(
            title = "【4K Hi-Res 无损】周杰伦 - 《晴天 (Sunny Day)》 Official MV 动态歌词 耳机福利 #华语经典 @音乐君",
            artist = "Hi-Res音乐搬运馆",
        )
        val parsed = BiliMusicTitleParser.parse(noisy)
        assertEquals("晴天 (Sunny Day)", parsed.songName)
        assertEquals("周杰伦", parsed.artistName)
        assertTrue(parsed.searchQueries.first().contains("晴天"))
        assertTrue(parsed.searchQueries.first().contains("周杰伦"))
        assertFalse(parsed.isLikelyInstrumental)

        // Multi-P music anthology should use pageTitle rather than anthology container title
        val multiP = track(
            title = "YOASOBI 全专辑合集 30首无损",
            artist = "ACG搬运君",
            pageIndex = 3,
            totalPages = 30,
            pageTitle = "P3. YOASOBI - 夜に駆ける (Official Audio)",
        )
        val parsedP = BiliMusicTitleParser.parse(multiP)
        assertTrue("Expected 夜に駆ける, got ${parsedP.songName}", parsedP.songName.contains("夜に駆ける"))
        assertEquals("YOASOBI", parsedP.artistName)

        // Generic uploader name must NOT be treated as original singer
        val genericUp = track(
            title = "Lemon 完整版 高音质",
            artist = "搬运Music工作室",
        )
        val parsedGeneric = BiliMusicTitleParser.parse(genericUp)
        assertEquals("", parsedGeneric.artistName)
        assertEquals("Lemon", parsedGeneric.songName)

        // feat. stripping
        val collab = track(title = "米津玄師 - 打上花火 feat. DAOKO [MV]")
        val parsedCollab = BiliMusicTitleParser.parse(collab)
        assertEquals("打上花火", parsedCollab.songName)
        assertEquals("米津玄師", parsedCollab.artistName)
    }

    // 2. Candidate scoring: same-name diff-artist, version conflicts, min threshold, instrumental
    @Test
    fun candidateScorerDisambiguatesArtistsPenalizesVersionConflictsAndEnforcesThreshold() {
        // Same song name, different artist ("晴天" by 周杰伦 vs unrelated artist)
        val qJay = BiliMusicTitleParser.parse(track(title = "周杰伦 - 晴天", durationSec = 269))
        val rightArtist = LyricSourceOption("ne_1", "netease", "晴天", "周杰伦", durationSec = 269)
        val wrongArtist = LyricSourceOption("ne_2", "netease", "晴天", "路人甲", durationSec = 210)
        val speedUpVer = LyricSourceOption("ne_3", "netease", "晴天 (Speed Up 加速版)", "周杰伦", durationSec = 210)
        val instVer = LyricSourceOption("ne_4", "netease", "晴天 (纯伴奏 Instrumental)", "周杰伦", durationSec = 269)
        val completelyWrong = LyricSourceOption("ne_5", "netease", "完全不相关的歌", "未知歌手", durationSec = 180)

        val sRight = LyricsCandidateScorer.score(rightArtist, qJay, 269)
        val sWrongArtist = LyricsCandidateScorer.score(wrongArtist, qJay, 269)
        val sSpeedUp = LyricsCandidateScorer.score(speedUpVer, qJay, 269)
        val sInst = LyricsCandidateScorer.score(instVer, qJay, 269)
        val sWrong = LyricsCandidateScorer.score(completelyWrong, qJay, 269)

        assertTrue("Exact match should score high ($sRight)", sRight >= 85.0)
        assertTrue("Right artist ($sRight) must clearly beat wrong artist ($sWrongArtist)", sRight - sWrongArtist > 20.0)
        assertTrue("Speed-up version conflict must be heavily penalized ($sSpeedUp)", sSpeedUp < sRight - 30.0)
        assertTrue("Instrumental version conflict must be heavily penalized ($sInst)", sInst < LyricsCandidateScorer.MIN_AUTO_ACCEPT_SCORE)
        assertTrue("Completely wrong song must stay below auto-accept threshold ($sWrong)", sWrong < LyricsCandidateScorer.MIN_AUTO_ACCEPT_SCORE)

        // Pure instrumental track should reject vocal lyrics
        val qInst = BiliMusicTitleParser.parse(track(title = "久石让 - Summer 钢琴独奏 纯音乐", durationSec = 210))
        assertTrue(qInst.isLikelyInstrumental)
        val vocalCand = LyricSourceOption("ne_6", "netease", "Summer", "Calvin Harris", durationSec = 222)
        val sVocalForInst = LyricsCandidateScorer.score(vocalCand, qInst, 210)
        assertTrue("Vocal lyric for instrumental track must be rejected ($sVocalForInst)", sVocalForInst < LyricsCandidateScorer.MIN_AUTO_ACCEPT_SCORE)
    }

    // 3. LRC Parser: ms/cs/ds, multi-timestamp, [offset:], duplicates, abnormal timestamps, plain text
    @Test
    fun lrcParserHandlesTimestampsOffsetsDuplicatesAndPlainTextSafely() {
        val raw = """
            [ti:Test Song]
            [ar:Test Artist]
            [offset:500]
            [00:10.500][00:30.5]Chorus Line
            [00:15.25]Second Line
            [00:15.25]Second Line
            [00:20:50]Colon Fraction Line
            [999:99.00]Abnormal Timestamp
            [00:05.00]
        """.trimIndent()

        val lines = LrcParser.parse(raw)
        assertEquals(4, lines.size)
        // [offset:500] shifts timestamps earlier by 500ms
        assertEquals(10_000L, lines[0].timeMs)
        assertEquals("Chorus Line", lines[0].text)
        assertEquals(14_750L, lines[1].timeMs)
        assertEquals("Second Line", lines[1].text)
        assertEquals(20_000L, lines[2].timeMs)
        assertEquals("Colon Fraction Line", lines[2].text)
        assertEquals(30_000L, lines[3].timeMs)
        assertEquals("Chorus Line", lines[3].text)

        // Plain text lyrics MUST NOT fabricate fake timestamps!
        val plain = LrcParser.parsePlain("Line A\nLine B\nLine C")
        assertEquals(3, plain.size)
        assertTrue(plain.all { it.timeMs == -1L })
        assertEquals(-1, LyricsTimeline.findActiveIndex(plain, isSynced = false, playbackPositionMs = 5_000L))
    }

    // 4. Timeline binary search, pre-intro guard, 10s Bili intro calibration & anchor calibration
    @Test
    fun timelineBinarySearchPreIntroGuardAndCalibrationWorkAccurately() {
        val lines = listOf(
            LyricLine(10_000L, "第一句歌词"),
            LyricLine(14_000L, "第二句歌词"),
            LyricLine(14_400L, "快速说唱句"),
            LyricLine(20_000L, "最后一句歌词"),
        )

        // Before first line starts -> MUST return -1 (never highlight line 0 prematurely!)
        assertEquals(-1, LyricsTimeline.findActiveIndex(lines, isSynced = true, playbackPositionMs = 3_000L))
        assertEquals(0, LyricsTimeline.findActiveIndex(lines, isSynced = true, playbackPositionMs = 10_000L))
        assertEquals(1, LyricsTimeline.findActiveIndex(lines, isSynced = true, playbackPositionMs = 14_200L))
        assertEquals(2, LyricsTimeline.findActiveIndex(lines, isSynced = true, playbackPositionMs = 14_500L))
        assertEquals(3, LyricsTimeline.findActiveIndex(lines, isSynced = true, playbackPositionMs = 25_000L))

        // Fast rap line (400ms gap) shortens scroll animation duration
        val fastDur = LyricsTimeline.recommendedScrollDurationMs(lines, 1)
        val slowDur = LyricsTimeline.recommendedScrollDurationMs(lines, 2)
        assertTrue("Fast rap gap should animate faster ($fastDur < $slowDur)", fastDur < slowDur)

        // Bilibili video with 10s extra intro: song's line 0 (10s in original) is actually sung at 20s playback!
        val calibratedOffset = LyricsTimeline.computeCalibrationOffsetMs(lines, lineIndex = 0, currentPlaybackMs = 20_000L)
        assertEquals(-10_000L, calibratedOffset)
        // With -10_000ms offset applied, playback at 20_000ms maps to lyric time 10_000ms (index 0)!
        assertEquals(0, LyricsTimeline.findActiveIndex(lines, isSynced = true, playbackPositionMs = 20_000L, offsetMs = calibratedOffset!!))

        // Offset clamping supports full ±60s range
        assertEquals(60_000L, LyricsTimeline.computeCalibrationOffsetMs(listOf(LyricLine(90_000L, "X")), 0, 5_000L))
        assertEquals(-60_000L, LyricsTimeline.computeCalibrationOffsetMs(listOf(LyricLine(1_000L, "X")), 0, 80_000L))

        // Reliable CC subtitle anchors for a 10s extra intro video -> auto-calibrates to -10_000ms
        val ccAnchors = listOf(
            LyricLine(20_100L, "第一句歌词"),
            LyricLine(24_050L, "第二句歌词"),
            LyricLine(24_420L, "快速说唱句"),
            LyricLine(30_000L, "最后一句歌词"),
        )
        val autoOffset = LyricsTimeline.tryCalibrateOffsetFromAnchors(lines, ccAnchors)
        assertTrue("Expected ~ -10000ms auto offset, got $autoOffset", autoOffset != null && autoOffset in -10_200L..-9_800L)

        // Unreliable/inconsistent anchors MUST return null (never guess!)
        val chaoticAnchors = listOf(
            LyricLine(12_000L, "第一句歌词"),
            LyricLine(29_000L, "第二句歌词"),
            LyricLine(15_000L, "快速说唱句"),
            LyricLine(55_000L, "最后一句歌词"),
        )
        assertNull(LyricsTimeline.tryCalibrateOffsetFromAnchors(lines, chaoticAnchors))
    }

    // 5. Ordered 1-to-1 bilingual alignment & indexed online translation integrity
    @Test
    fun bilingualAlignmentIsOneToOneAndIndexedTranslationResistsLineDrops() {
        val main = listOf(
            LyricLine(10_000L, "夜に駆ける"),
            LyricLine(10_350L, "騒がしい日々に"), // 350ms later, no translation of its own
            LyricLine(15_000L, "笑えない君に"),
        )
        val trans = listOf(
            LyricLine(10_000L, "奔向夜晚"),
            LyricLine(15_120L, "向着无法展露笑颜的你"),
        )

        val aligned = LyricsTimeline.alignBilingual(main, trans)
        assertEquals("奔向夜晚", aligned[0].translation)
        assertNull("Translation must NOT be duplicated onto adjacent unmatched line!", aligned[1].translation)
        assertEquals("向着无法展露笑颜的你", aligned[2].translation)

        // Indexed online translation parser keeps exact line mapping even if translator drops line 1
        val payload = "[[0]] 奔向夜晚\n[[2]] 向着无法展露笑颜的你"
        val map = LyricsRepository.parseIndexedTranslationPayload(payload, expectedCount = 3)
        assertEquals("奔向夜晚", map[0])
        assertNull(map[1])
        assertEquals("向着无法展露笑颜的你", map[2])
    }
}
