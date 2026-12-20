package com.bilipure.music.core.search

import com.bilipure.music.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRankingAndReaderTest {

    private fun track(
        bvid: String,
        title: String,
        artist: String,
        durationSec: Int = 240,
        playCount: Long = 100_000L,
    ) = Track(
        bvid = bvid,
        cid = 100L,
        title = title,
        artist = artist,
        durationSec = durationSec,
        playCount = playCount,
    )

    @Test
    fun aliasExpansionAndLocalSuggestionsResolvePinyinAndNicknames() {
        assertEquals("周杰伦", SearchRankingEngine.expandAliasQuery("zjl"))
        assertEquals("米津玄師", SearchRankingEngine.expandAliasQuery("mjxs"))
        assertEquals("夜に駆ける YOASOBI", SearchRankingEngine.expandAliasQuery("夜驱"))
        assertTrue("Local suggestions for 'zj' should include 周杰伦", "周杰伦" in SearchRankingEngine.localAliasSuggestions("zj"))
    }

    @Test
    fun searchRankerPromotesOfficialSinglesDemotesNoiseAndMergesDuplicates() {
        val raw = listOf(
            track("BV1LOOP", "晴天 1小时循环版 学习专用", "循环搬运君", durationSec = 3600, playCount = 800_000L),
            track("BV1TUT", "吉他教学：晴天和弦详解教程", "吉他老师", durationSec = 540, playCount = 300_000L),
            track("BV1ACC", "晴天 伴奏 Off Vocal 卡拉OK", "伴奏站", durationSec = 269, playCount = 200_000L),
            track("BV1REP", "【搬运】周杰伦 - 晴天", "路人搬运", durationSec = 269, playCount = 15_000L),
            track("BV1OFF", "周杰伦 - 晴天 官方MV 完整版 Hi-Res", "杰威尔音乐官方", durationSec = 269, playCount = 3_500_000L),
        )

        val ranked = SearchRankingEngine.rankAndDeduplicate("周杰伦 晴天", raw)
        assertEquals("Official single must rank #1", "BV1OFF", ranked.first().bvid)
        assertTrue("Low-play duplicate repost should be merged out", ranked.none { it.bvid == "BV1REP" })
        assertTrue(
            "Official single must outrank 1-hour loop and tutorial",
            ranked.indexOfFirst { it.bvid == "BV1OFF" } < ranked.indexOfFirst { it.bvid == "BV1LOOP" },
        )

        // When user explicitly searches for "晴天 伴奏", accompaniment should NOT be penalized out
        val rankedAcc = SearchRankingEngine.rankAndDeduplicate("晴天 伴奏", raw)
        assertTrue("Accompaniment should rank near top when explicitly queried", rankedAcc.take(2).any { it.bvid == "BV1ACC" })
    }

    @Test
    fun articleReadingPositionStoreSavesRestoresAndClearsTop() {
        ArticleReadingPositionStore.save(12345L, firstVisibleItemIndex = 7, firstVisibleItemScrollOffset = 220)
        assertEquals(7 to 220, ArticleReadingPositionStore.get(12345L))

        ArticleReadingPositionStore.save(12345L, firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 10)
        assertNull(ArticleReadingPositionStore.get(12345L))
    }
}
