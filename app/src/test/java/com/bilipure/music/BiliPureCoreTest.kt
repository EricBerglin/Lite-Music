package com.bilipure.music

import com.bilipure.music.core.lyrics.LrcParser
import com.bilipure.music.core.network.WbiSigner
import com.bilipure.music.core.util.AvBvConverter
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.core.util.TitleCleaner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BiliPureCoreTest {

    @Test
    fun testWbiOfficialMixinKeyAndSigning() {
        val imgKey = "7cd084941338484aae1ad9425b84077c"
        val subKey = "4932caff0ff746eab6f01bf08b70ac45"
        val mixin = WbiSigner.mixinKeyOf(imgKey, subKey)
        assertEquals("ea1db124af3c7062474693fa704f4ff8", mixin)

        val signed = WbiSigner.signWithKeys(
            params = mapOf("foo" to "114", "bar" to "514", "zab" to "1919810"),
            mixinKey = mixin,
            wts = 1702204169L,
        )
        assertEquals("bar=514&foo=114&wts=1702204169&zab=1919810&w_rid=8f6f2b5b3d485fe1886cec6a0be8c5d4", signed)
    }

    @Test
    fun testAvToBvConversion() {
        assertEquals("BV17x411w7KC", AvBvConverter.avToBv(170001L))
        assertEquals("BV17x411w7KC", AvBvConverter.extractBvid("https://www.bilibili.com/video/BV17x411w7KC?p=1"))
        assertEquals("https://b23.tv/abc123X", AvBvConverter.extractShortUrl("分享给你 https://b23.tv/abc123X 快来听"))
    }

    @Test
    fun testTitleCleaner() {
        val res = TitleCleaner.clean("【Hi-Res无损】【官方MV】米津玄师 - Lemon (中日双语字幕) 4K")
        assertTrue(res.tags.contains("Hi-Res"))
        assertEquals("米津玄师 - Lemon", res.title)
    }

    @Test
    fun testLrcParserWithBilingualTranslation() {
        val mainLrc = "[00:12.50]夢ならばどれほどよかったでしょう\n[00:18.00]未だにあなたのことを夢にみる"
        val transLrc = "[00:12.55]如果这一切都是梦境该有多好\n[00:18.10]至今仍会在梦中遇见你"
        val parsed = LrcParser.parse(mainLrc, transLrc)
        assertEquals(2, parsed.size)
        assertEquals(12_500L, parsed[0].timeMs)
        assertEquals("如果这一切都是梦境该有多好", parsed[0].translation)
        assertEquals("03:36", Formatters.formatDurationSec(216))
    }
}
