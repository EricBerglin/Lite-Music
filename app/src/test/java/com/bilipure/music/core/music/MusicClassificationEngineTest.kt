package com.bilipure.music.core.music

import com.bilipure.music.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicClassificationEngineTest {

    private val classifier = MusicClassificationEngine()

    private fun cand(
        bvid: String,
        title: String,
        artist: String = "音乐分享馆",
        realSinger: String = "",
        tags: List<String> = emptyList(),
        desc: String = "",
        tname: String = "音乐现场",
        lyrics: String = "",
        durationSec: Int = 230,
        playCount: Long = 350_000L,
        likeCount: Long = 18_000L,
        favCount: Long = 14_000L,
        coinCount: Long = 6_000L,
        officialRank: Int = 0,
        officialHeat: Long = 0L,
        isOfficialToplist: Boolean = false,
        publishTimeSec: Long = 1_760_000_000L,
    ): MusicCandidate = MusicCandidate(
        track = Track(
            bvid = bvid,
            title = title,
            artist = realSinger.ifBlank { artist },
            durationSec = durationSec,
            playCount = playCount,
        ),
        rawTitle = title,
        realSinger = realSinger,
        uploaderName = artist,
        tags = tags,
        description = desc,
        tname = tname,
        lyricsText = lyrics,
        officialRank = officialRank,
        officialHeat = officialHeat,
        playCount = playCount,
        likeCount = likeCount,
        favoriteCount = favCount,
        coinCount = coinCount,
        publishTimeSec = publishTimeSec,
        isOfficialToplist = isOfficialToplist,
    )

    @Test
    fun chineseZoneRejectsForeignSubtitlesAndAcceptsTrueChineseSongs() {
        val positive = listOf(
            cand("BV1ZH01", "周杰伦 - 晴天 官方MV 完整版", realSinger = "周杰伦", tags = listOf("华语流行", "国语")),
            cand("BV1ZH02", "陈奕迅《富士山下》粤语现场 无损", realSinger = "陈奕迅", tags = listOf("粤语", "港乐")),
            cand("BV1ZH03", "林俊杰 - 修炼爱情 Hi-Res 完整版", realSinger = "林俊杰", tags = listOf("华语经典")),
            cand("BV1ZH04", "陶喆 - 爱很简单 华语R&B 现场", realSinger = "陶喆", tags = listOf("华语R&B", "华语")),
            cand("BV1ZH05", "告五人 - 披星戴月的想你 华语独立音乐", realSinger = "告五人", tags = listOf("华语独立", "台湾流行")),
        )
        val negative = listOf(
            cand("BV1ZH_N1", "【中英字幕】Taylor Swift - Love Story 爱情故事", tags = listOf("欧美", "英文歌")),
            cand("BV1ZH_N2", "【中日双语】米津玄师 - Lemon 柠檬 完整版", tags = listOf("日语", "J-POP")),
            cand("BV1ZH_N3", "【中文字幕】超好听的韩语情歌", tags = listOf("韩语", "K-POP")),
            cand("BV1ZH_N4", "晴天 - 钢琴独奏 纯音乐 无人声", tags = listOf("纯音乐", "钢琴")),
            cand("BV1ZH_N5", "一首很好听的歌", artist = "普通UP主", tags = listOf("音乐")),
        )

        val posPassed = positive.count { classifier.evaluateForZone(it, MusicZone.CHINESE).passedThreshold }
        val negRejected = negative.count { !classifier.evaluateForZone(it, MusicZone.CHINESE).passedThreshold }

        assertEquals(positive.size, posPassed)
        assertEquals(negative.size, negRejected)
    }

    @Test
    fun englishZoneForbidsTitleOnlyAndRejectsJpKrZhEnglishTitledSongs() {
        val positive = listOf(
            cand("BV1EN01", "Adele - Rolling in the Deep Official MV", realSinger = "Adele", tags = listOf("欧美流行", "英文歌")),
            cand("BV1EN02", "The Weeknd - Blinding Lights 欧美金曲", realSinger = "The Weeknd", tags = listOf("欧美", "Billboard")),
            cand("BV1EN03", "Coldplay - Viva La Vida Live 欧美摇滚", realSinger = "Coldplay", tags = listOf("欧美摇滚", "英文")),
            cand("BV1EN04", "Taylor Swift - Cruel Summer 完整版", realSinger = "Taylor Swift", tags = listOf("欧美流行")),
        )
        val negative = listOf(
            cand("BV1EN_N1", "YOASOBI - Idol Official MV", realSinger = "YOASOBI", tags = listOf("J-POP", "日语")),
            cand("BV1EN_N2", "Kenshi Yonezu - Lemon", realSinger = "米津玄师", tags = listOf("日文", "动漫")),
            cand("BV1EN_N3", "Dynamite - 韩语热单 K-POP", tags = listOf("韩语", "K-POP")),
            cand("BV1EN_N4", "周杰伦 - Mojito 官方MV", realSinger = "周杰伦", tags = listOf("华语流行")),
            cand("BV1EN_N5", "Midnight City", artist = "神秘路人", tags = listOf("音乐")),
            cand("BV1EN_N6", "Adele - Someone Like You Instrumental 纯伴奏", realSinger = "Adele", tags = listOf("纯音乐", "伴奏")),
        )

        assertTrue(positive.all { classifier.evaluateForZone(it, MusicZone.ENGLISH).passedThreshold })
        assertTrue(negative.all { !classifier.evaluateForZone(it, MusicZone.ENGLISH).passedThreshold })
    }

    @Test
    fun japaneseZoneAcceptsTrueJpAndRejectsChineseCoversAndOffVocal() {
        val positive = listOf(
            cand("BV1JP01", "YOASOBI「アイドル」Official Music Video", realSinger = "YOASOBI", tags = listOf("日语", "J-POP", "动漫OP")),
            cand("BV1JP02", "米津玄師 - KICK BACK 日语完整版", realSinger = "米津玄师", tags = listOf("日摇", "动漫歌曲")),
            cand("BV1JP03", "Aimer - 残響散歌 现场完整版", realSinger = "Aimer", tags = listOf("日语", "番剧OP")),
            cand("BV1JP04", "藤井風 - 死ぬのがいいわ Live", realSinger = "藤井风", tags = listOf("J-POP", "日语")),
        )
        val negative = listOf(
            cand("BV1JP_N1", "【中文翻唱】打上花火 国语版翻唱", tags = listOf("翻唱", "中文翻唱")),
            cand("BV1JP_N2", "YOASOBI アイドル Off Vocal 纯伴奏 无人声", tags = listOf("伴奏", "纯音乐")),
            cand("BV1JP_N3", "Taylor Swift - Blank Space 欧美流行", realSinger = "Taylor Swift", tags = listOf("欧美")),
        )

        assertTrue(positive.all { classifier.evaluateForZone(it, MusicZone.JAPANESE).passedThreshold })
        assertTrue(negative.all { !classifier.evaluateForZone(it, MusicZone.JAPANESE).passedThreshold })
    }

    @Test
    fun instrumentalZoneHandlesNegationsAndRejectsVocalPianoSongs() {
        val positive = listOf(
            cand("BV1IN01", "久石让 - Summer 钢琴独奏 纯音乐 无人声", realSinger = "久石让", tags = listOf("纯音乐", "钢琴独奏"), tname = "演奏"),
            cand("BV1IN02", "押尾光太郎 - 黄昏 指弹吉他 器乐演奏 无人声", realSinger = "押尾光太郎", tags = listOf("纯音乐", "指弹吉他"), tname = "演奏"),
            cand("BV1IN03", "肖邦夜曲 Op.9 No.2 古典音乐 钢琴曲 无歌词", realSinger = "肖邦", tags = listOf("古典音乐", "纯音"), tname = "演奏"),
            cand("BV1IN04", "陈致逸 - 璃月 交响乐 纯音乐OST 无人声", realSinger = "陈致逸", tags = listOf("纯音乐", "交响乐"), tname = "演奏"),
        )
        val negative = listOf(
            cand("BV1IN_N1", "周杰伦 - 晴天 钢琴弹唱版 带歌词", realSinger = "周杰伦", tags = listOf("钢琴", "弹唱", "翻唱"), tname = "翻唱"),
            cand("BV1IN_N2", "夜曲 钢琴版 人声翻唱 中文字幕", tags = listOf("钢琴", "翻唱"), tname = "翻唱"),
            cand("BV1IN_N3", "动漫超燃BGM 合唱原唱版", tags = listOf("BGM", "OST"), tname = "音乐现场"),
            cand("BV1IN_N4", "孤独的钢琴曲 BGM", tags = listOf("BGM"), tname = "音乐综合"), // Weak signal only -> below 90 threshold
            cand(
                "BV1IN_N5",
                "夏日钢琴纯音乐",
                tags = listOf("纯音乐"),
                tname = "演奏",
                lyrics = "故事的小黄花 从出生那年就飘着 童年的荡秋千 随记忆一直晃到现在",
            ),
        )

        for (p in positive) {
            val res = classifier.evaluateForZone(p, MusicZone.INSTRUMENTAL)
            assertTrue("Expected pass for ${p.rawTitle} got ${res.confidence} (${res.rejectReason})", res.passedThreshold)
            assertTrue(res.confidence >= MusicClassificationConfig.THRESHOLD_INSTRUMENTAL)
        }
        for (n in negative) {
            val res = classifier.evaluateForZone(n, MusicZone.INSTRUMENTAL)
            assertFalse("Expected reject for ${n.rawTitle} got ${res.confidence}", res.passedThreshold)
        }
    }

    @Test
    fun qualityFilterRejectsCompilationsLoopsTutorialsReactionsAndShortClips() {
        val bad = listOf(
            cand("BV1BAD1", "2026全网最火50首华语流行歌单合集", tags = listOf("华语"), durationSec = 300),
            cand("BV1BAD2", "纯音乐钢琴曲 1小时循环播放 学习助眠", tags = listOf("纯音乐"), durationSec = 3600),
            cand("BV1BAD3", "晴天吉他弹唱教学 零基础简谱教程", tags = listOf("华语"), durationSec = 260),
            cand("BV1BAD4", "老外Reaction 第一次听周杰伦的反应视频", tags = listOf("华语"), durationSec = 280),
            cand("BV1BAD5", "华语神曲高潮片段版 30秒试听", tags = listOf("华语"), durationSec = 35),
            cand("BV1BAD6", "乐评盘点：年度TOP10日语神曲排行榜解说", tags = listOf("日语"), tname = "乐评盘点", durationSec = 240),
        )
        for (b in bad) {
            assertFalse("Expected quality reject for ${b.rawTitle}", classifier.isCleanSingle(b))
        }
    }

    @Test
    fun daily30TopFavAiMixAndNonOverlappingZoneGroupsWorkWithoutOverlapOrFallback() {
        val store = InMemoryMusicExposureStore()
        val engine = HomeMusicRecommendationEngine(classifier = classifier, exposureStore = store)

        val official = (1..15).map { i ->
            cand(
                bvid = "BV1TOP$i",
                title = "周杰伦 - 热门单曲$i 官方MV",
                realSinger = "华语歌手$i",
                tags = listOf("华语流行"),
                playCount = 1_500_000L - i * 30_000L,
                likeCount = 90_000L,
                favCount = 70_000L,
                coinCount = 30_000L,
                officialRank = i,
                officialHeat = 2_000_000L - i * 50_000L,
                isOfficialToplist = true,
            )
        }
        val lowPlayNoise = cand(
            bvid = "BV1LOW",
            title = "普通翻唱路人投稿",
            realSinger = "路人甲",
            playCount = 1_200L,
            likeCount = 20L,
            favCount = 5L,
        )
        val highFavGems = (1..15).map { i ->
            cand(
                bvid = "BV1GEM$i",
                title = "YOASOBI「宝藏曲$i」Official MV",
                realSinger = "日语歌手$i",
                tags = listOf("日语", "J-POP"),
                playCount = 180_000L,
                likeCount = 28_000L,
                favCount = 32_000L, // Very high fav rate!
                coinCount = 18_000L,
            )
        }
        val extraPool = (1..20).map { i ->
            cand(
                bvid = "BV1EXT$i",
                title = "Adele - Track $i Official MV",
                realSinger = "欧美歌手$i",
                tags = listOf("欧美流行", "英文歌"),
                playCount = 260_000L,
                likeCount = 15_000L,
                favCount = 12_000L,
                coinCount = 5_000L,
            )
        }

        // 1. Daily 30 excludes low-play ordinary uploads & stays deterministic on same day
        val dailyA = engine.buildDaily30(official, listOf(lowPlayNoise) + highFavGems, dayKey = "20261217")
        val dailyB = engine.buildDaily30(official, listOf(lowPlayNoise) + highFavGems, dayKey = "20261217")
        assertEquals(dailyA.map { it.bvid }, dailyB.map { it.bvid })
        assertFalse(dailyA.any { it.bvid == "BV1LOW" })

        val dailyBvids = dailyA.map { it.bvid }.toSet()
        val taste = engine.buildUserTasteProfile(favorites = listOf(highFavGems.first().track), history = emptyList())

        // 2. Top Fav excludes Daily 30 and ranks high-fav gems without dumping user's raw favorites
        val topFav = engine.buildTopFav(official + highFavGems + extraPool, taste, excludeBvids = dailyBvids, limit = 15)
        assertTrue(topFav.isNotEmpty())
        assertTrue(topFav.none { it.bvid in dailyBvids })

        // 3. AI Mix excludes BOTH Daily 30 and Top Fav (zero overlap)
        val topFavBvids = topFav.map { it.bvid }.toSet()
        val aiMix = engine.buildAiMix(official + highFavGems + extraPool, taste, excludeBvids = dailyBvids + topFavBvids, limit = 15)
        assertTrue(aiMix.isNotEmpty())
        assertTrue(aiMix.none { it.bvid in dailyBvids || it.bvid in topFavBvids })

        // 4. Zone curation with <40 songs produces STRICTLY non-overlapping groups + artist cap <= 2 per 10
        val jpPool = (1..22).map { i ->
            cand(
                bvid = "BV1JPPOOL$i",
                title = "YOASOBI「日系单曲$i」完整版",
                realSinger = if (i <= 5) "YOASOBI" else "日语歌手$i",
                tags = listOf("日语", "J-POP"),
            )
        }
        val report1 = engine.curateZone(MusicZone.JAPANESE, jpPool, targetCount = 40, isRefresh = false)
        val allIds = report1.groups.flatten().map { it.bvid }
        assertEquals("Groups must have zero overlap", allIds.size, allIds.toSet().size)
        for (group in report1.groups) {
            val counts = group.groupingBy { HomeMusicRecommendationEngine.normalizeArtistKey(it.artist) }.eachCount()
            assertTrue("Artist cap <= 2 per 10 violated: $counts", counts.values.all { it <= 2 })
        }

        // 5. Refresh prioritizes unseen tracks over recently exposed ones
        val freshJp = (101..115).map { i ->
            cand(
                bvid = "BV1JPFRESH$i",
                title = "Aimer「新曲$i」Official MV",
                realSinger = "新日语歌手$i",
                tags = listOf("日语", "J-POP"),
            )
        }
        val report2 = engine.curateZone(MusicZone.JAPANESE, jpPool + freshJp, targetCount = 15, isRefresh = true)
        val freshCountInRefresh = report2.tracks.count { it.bvid.startsWith("BV1JPFRESH") }
        assertTrue("Refresh should strongly prioritize unseen tracks (got $freshCountInRefresh/15)", freshCountInRefresh >= 12)
    }
}
