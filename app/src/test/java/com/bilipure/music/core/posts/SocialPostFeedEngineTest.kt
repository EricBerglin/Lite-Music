package com.bilipure.music.core.posts

import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.BiliArticleItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialPostFeedEngineTest {

    private fun makeDynamic(
        id: Long,
        authorMid: Long = 1000L + id,
        authorName: String = "作者$id",
        title: String = "今天去图书馆学习了两小时",
        body: String = "今天去图书馆学习了两小时\n\n感觉专注度高了很多",
        images: List<String> = emptyList(),
        dims: List<String> = emptyList(),
        bvid: String = "",
        duration: String = "",
        isPortrait: Boolean = false,
        followed: Boolean = true,
        supplemental: Boolean = false,
        pubSec: Long = 1_735_000_000L - id * 60L,
        isSynthesizedTitle: Boolean = true,
        isForward: Boolean = false,
        forwardComment: String = "",
        origId: String = "",
        origAuthor: String = "",
        origBody: String = "",
        origBvid: String = "",
        origUnavailable: Boolean = false,
    ): BiliArticleItem = BiliArticleItem(
        id = id,
        title = title,
        summary = body.take(80),
        coverUrl = images.firstOrNull().orEmpty(),
        imageUrls = images,
        authorName = authorName,
        authorMid = authorMid,
        authorAvatar = "//i0.hdslb.com/bfs/face/user_$authorMid.jpg",
        publishTimeSec = pubSec,
        likeCount = 42L,
        replyCount = 8L,
        isAuthorFollowed = followed,
        isSupplementalDynamic = supplemental,
        dynamicId = id.toString(),
        origContentId = origId,
        commentOid = id,
        commentType = if (bvid.isNotBlank()) 1 else 17,
        fullBodyText = body,
        dynamicBvid = bvid,
        videoDurationText = duration,
        isSynthesizedTitle = isSynthesizedTitle,
        isForwardDynamic = isForward,
        forwardCommentText = forwardComment,
        origAuthorName = origAuthor,
        origBodyText = origBody,
        origVideoBvid = origBvid,
        origUnavailable = origUnavailable,
        imageDimensions = dims,
        isVideoPortrait = isPortrait,
    )

    private fun makeArticle(
        cvId: Long,
        authorMid: Long = 2000L + cvId,
        authorName: String = "专栏作者$cvId",
        title: String = "深度评测：$cvId",
        summary: String = "这是一篇高质量实用教程与真实体验分享",
        images: List<String> = emptyList(),
        pubSec: Long = 1_735_000_000L - cvId * 120L,
    ): BiliArticleItem = BiliArticleItem(
        id = cvId,
        title = title,
        summary = summary,
        coverUrl = images.firstOrNull().orEmpty(),
        imageUrls = images,
        authorName = authorName,
        authorMid = authorMid,
        authorAvatar = "http://i1.hdslb.com/bfs/face/art_$authorMid.jpg",
        categoryName = "科技数码",
        viewCount = 12_000L,
        likeCount = 320L,
        replyCount = 45L,
        publishTimeSec = pubSec,
    )

    @Test
    fun `classifier suppresses redundant synthesized title and normalizes avatar HTTPS`() {
        val raw = makeDynamic(
            id = 101L,
            title = "今天去图书馆学习了两小时",
            body = "今天去图书馆学习了两小时\n\n\n\n感觉非常舒服",
            isSynthesizedTitle = true,
        )
        val post = SocialPostClassifier.classify(raw, PostSource.DAILY)
        assertEquals(PostContentType.TEXT, post.contentType)
        assertEquals("", post.title)
        assertEquals("今天去图书馆学习了两小时\n\n感觉非常舒服", post.bodyText)
        assertEquals("https://i0.hdslb.com/bfs/face/user_1101.jpg", post.author.avatarUrl)
        assertEquals(
            "https://i0.hdslb.com/bfs/face/user_1101.jpg@96w_96h_1c_1s.webp",
            SocialPostClassifier.toBiliAvatarUrl(post.author.avatarUrl),
        )
    }

    @Test
    fun `classifier distinguishes single image, 9-image gallery, GIF, portrait video, and article`() {
        val singleImg = SocialPostClassifier.classify(
            makeDynamic(id = 1L, images = listOf("https://i0.hdslb.com/a.jpg"), dims = listOf("800x2000")),
            PostSource.DAILY,
        )
        assertEquals(PostContentType.IMAGE, singleImg.contentType)
        assertTrue(singleImg.media[0].isTallImage)

        val nineGallery = SocialPostClassifier.classify(
            makeDynamic(id = 2L, images = (1..9).map { "https://i0.hdslb.com/p$it.jpg" }),
            PostSource.DYNAMICS,
        )
        assertEquals(PostContentType.GALLERY, nineGallery.contentType)
        assertEquals(9, nineGallery.media.size)

        val gifPost = SocialPostClassifier.classify(
            makeDynamic(id = 3L, images = listOf("https://i0.hdslb.com/cat.gif")),
            PostSource.DAILY,
        )
        assertEquals(PostContentType.GIF, gifPost.contentType)
        assertTrue(gifPost.media[0].isGif)

        val portraitVideo = SocialPostClassifier.classify(
            makeDynamic(
                id = 4L,
                title = "日落延时摄影",
                body = "日落延时摄影",
                images = listOf("https://i0.hdslb.com/v.jpg"),
                bvid = "BV1xx411c7mD",
                duration = "02:16",
                isPortrait = true,
            ),
            PostSource.DYNAMICS,
        )
        assertEquals(PostContentType.VIDEO, portraitVideo.contentType)
        assertEquals(1, portraitVideo.media.size)
        assertTrue(portraitVideo.media[0].isVideoCover)
        assertTrue(portraitVideo.media[0].isPortrait)
        assertEquals("", portraitVideo.title) // No duplicate title when caption equals video title

        val noImageArticle = SocialPostClassifier.classify(
            makeArticle(cvId = 500L, images = emptyList()),
            PostSource.FEATURED,
        )
        assertEquals(PostContentType.ARTICLE, noImageArticle.contentType)
        assertTrue(noImageArticle.media.isEmpty())
    }

    @Test
    fun `classifier handles structured quote, bare forward, and unavailable original`() {
        val quote = SocialPostClassifier.classify(
            makeDynamic(
                id = 201L,
                isForward = true,
                forwardComment = "这份分镜笔记真的太实用了！",
                origId = "999",
                origAuthor = "纸上电影社",
                origBody = "镜头高度决定叙事视角",
                origBvid = "BV1ab411c7mE",
            ),
            PostSource.DYNAMICS,
        )
        assertEquals(PostContentType.QUOTE, quote.contentType)
        assertFalse(quote.isPlainForwardWithoutComment)
        assertEquals("这份分镜笔记真的太实用了！", quote.bodyText)
        assertNotNull(quote.quote)
        assertEquals("纸上电影社", quote.quote!!.authorName)
        assertEquals("BV1ab411c7mE", quote.quote!!.origBvid)

        val bare = SocialPostClassifier.classify(
            makeDynamic(
                id = 202L,
                isForward = true,
                forwardComment = "转发动态",
                origId = "999",
                origAuthor = "纸上电影社",
                origBody = "原帖正文",
            ),
            PostSource.DYNAMICS,
        )
        assertEquals(PostContentType.FORWARD, bare.contentType)
        assertTrue(bare.isPlainForwardWithoutComment)
        assertEquals("", bare.bodyText)

        val unavailable = SocialPostClassifier.classify(
            makeDynamic(
                id = 203L,
                isForward = true,
                forwardComment = "太可惜了原帖没了",
                origId = "888",
                origUnavailable = true,
            ),
            PostSource.DYNAMICS,
        )
        assertTrue(unavailable.quote?.isUnavailable == true)
        assertEquals("太可惜了原帖没了", unavailable.bodyText)
    }

    @Test
    fun `cross-source dedup merges provenance, prioritizes dynamics, and preserves distinct quotes`() {
        val sameArticle = makeArticle(cvId = 8001L)
        val featArt = SocialPostClassifier.classify(sameArticle, PostSource.FEATURED)
        val dailyArt = SocialPostClassifier.classify(sameArticle, PostSource.DAILY)

        // Same video BV in Featured + Dynamics -> keep Dynamics copy once
        val dynVideo = SocialPostClassifier.classify(
            makeDynamic(id = 301L, bvid = "BV1SameVid999", images = listOf("https://i0.hdslb.com/v1.jpg"), authorMid = 10L),
            PostSource.DYNAMICS,
        )
        val featVideo = SocialPostClassifier.classify(
            makeDynamic(id = 302L, bvid = "BV1SameVid999", images = listOf("https://i0.hdslb.com/v1.jpg"), authorMid = 10L),
            PostSource.FEATURED,
        )
        // Independent quote commenting on the same video -> MUST be kept!
        val quoteVideo = SocialPostClassifier.classify(
            makeDynamic(
                id = 303L,
                authorMid = 20L,
                isForward = true,
                forwardComment = "我来补充一下第3分钟的细节",
                origId = "301",
                origAuthor = "作者301",
                origBody = "原视频",
                origBvid = "BV1SameVid999",
            ),
            PostSource.DYNAMICS,
        )

        val merged = SocialPostMixer.mergeAndDeduplicate(
            featured = listOf(featArt, featVideo),
            daily = listOf(dailyArt),
            dynamics = listOf(dynVideo, quoteVideo),
        )
        // 1 merged article + 1 merged video dynamic + 1 independent quote = 3
        assertEquals(3, merged.size)
        val mergedArt = merged.first { it.stableId == "bili:article:8001" }
        assertEquals(setOf(PostSource.FEATURED, PostSource.DAILY), mergedArt.sources)
        assertEquals(PostSource.DAILY, mergedArt.primarySource)
        assertTrue(merged.any { it.stableId == "bili:dynamic:303" })
    }

    @Test
    fun `three consecutive pages of ForYou have zero duplicate stableIds and enforce diversity`() {
        val featured = (1L..30L).map { SocialPostClassifier.classify(makeArticle(cvId = 1000L + it, authorMid = 100L + it), PostSource.FEATURED) }
        val daily = (1L..20L).map { SocialPostClassifier.classify(makeDynamic(id = 2000L + it, authorMid = 200L + it, followed = false), PostSource.DAILY) }
        val dynamics = (1L..25L).map {
            val isVid = it % 2L == 0L
            SocialPostClassifier.classify(
                makeDynamic(
                    id = 3000L + it,
                    authorMid = 300L + it,
                    bvid = if (isVid) "BV1Vid000$it" else "",
                    images = listOf("https://i0.hdslb.com/d$it.jpg"),
                    followed = true,
                ),
                PostSource.DYNAMICS,
            )
        }

        val shownIds = HashSet<String>()
        val shownBvids = HashSet<String>()
        val allPages = mutableListOf<PostFeedItem>()

        for (page in 0 until 3) {
            val res = SocialPostMixer.mixForYou(
                SocialPostMixer.MixRequest(
                    featured = featured,
                    daily = daily,
                    dynamics = dynamics,
                    alreadyDisplayedStableIds = shownIds,
                    alreadyDisplayedVideoBvids = shownBvids,
                    targetCount = 20,
                    isFirstPage = page == 0,
                )
            )
            assertEquals(20, res.items.size)
            res.items.forEach { item ->
                assertTrue("Duplicate stableId ${item.stableId}", shownIds.add(item.stableId))
                if (item.videoBvid.isNotBlank()) shownBvids.add(item.videoBvid)
            }
            if (page == 0) {
                // First 5 items must contain at least 1 dynamic and 1 daily post
                val top5Sources = res.items.take(5).map { it.primarySource }.toSet()
                assertTrue(PostSource.DYNAMICS in top5Sources)
                assertTrue(PostSource.DAILY in top5Sources)
                // No consecutive same author
                for (i in 1 until res.items.size) {
                    assertFalse(res.items[i].author.mid == res.items[i - 1].author.mid)
                }
                // First 10 items have <= 3 videos and no consecutive videos
                val first10 = res.items.take(10)
                assertTrue(first10.count { it.isVideo } <= 3)
                for (i in 1 until first10.size) {
                    assertFalse(first10[i].isVideo && first10[i - 1].isVideo)
                }
            }
            allPages += res.items
        }
        assertEquals(60, allPages.map { it.stableId }.toSet().size)
    }

    @Test
    fun `strict following rejects unfollowed strangers and keeps true chronological order`() {
        val followedOld = SocialPostClassifier.classify(
            makeDynamic(id = 1L, authorMid = 11L, followed = true, supplemental = true, pubSec = 1_700_000_100L),
            PostSource.FOLLOWING_HISTORY,
            verifiedFollowedMids = setOf(11L, 12L),
        )
        val followedNew = SocialPostClassifier.classify(
            makeDynamic(id = 2L, authorMid = 12L, followed = true, supplemental = false, pubSec = 1_700_000_900L),
            PostSource.DYNAMICS,
            verifiedFollowedMids = setOf(11L, 12L),
        )
        val stranger = SocialPostClassifier.classify(
            makeDynamic(id = 3L, authorMid = 999L, followed = false, supplemental = true, pubSec = 1_700_001_500L),
            PostSource.DYNAMICS,
            verifiedFollowedMids = setOf(11L, 12L),
        )

        val result = SocialPostMixer.filterStrictFollowing(
            items = listOf(followedOld, stranger, followedNew),
            verifiedFollowedMids = setOf(11L, 12L),
            feedback = ArticleFeedbackProfile(),
        )
        assertEquals(2, result.size)
        assertEquals(listOf("bili:dynamic:2", "bili:dynamic:1"), result.map { it.stableId })
        assertNull(result.firstOrNull { it.author.mid == 999L })
    }

    @Test
    fun `one failed source still lets other two sources serve full feed and respects user feedback`() {
        val daily = (1L..12L).map { SocialPostClassifier.classify(makeDynamic(id = 500L + it, authorMid = 50L + it, authorName = if (it == 1L) "屏蔽作者" else "正常作者$it"), PostSource.DAILY) }
        val dynamics = (1L..12L).map { SocialPostClassifier.classify(makeDynamic(id = 600L + it, authorMid = 60L + it, body = if (it == 2L) "这是广告关键词测试" else "正常分享$it"), PostSource.DYNAMICS) }

        val feedback = ArticleFeedbackProfile(
            dislikedAuthors = listOf("屏蔽作者"),
            mutedKeywords = listOf("广告关键词"),
            hiddenArticleIds = listOf(502L),
        )
        val res = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = emptyList(), // Simulated featured outage
                daily = daily,
                dynamics = dynamics,
                feedback = feedback,
                targetCount = 15,
            )
        )
        assertEquals(15, res.items.size)
        assertTrue(res.items.none { it.author.name == "屏蔽作者" })
        assertTrue(res.items.none { it.bodyText.contains("广告关键词") })
        assertTrue(res.items.none { it.rawArticle.id == 502L })
    }

    @Test
    fun `session dedup blocks previously refreshed posts and collapses near-duplicate copies`() {
        val batch1 = (1L..6L).map {
            SocialPostClassifier.classify(
                makeDynamic(
                    id = 7000L + it,
                    authorMid = 700L + it,
                    body = "原神枫丹版本全新探索体验分享第${it}期内容详解",
                    images = listOf("https://i0.hdslb.com/bfs/new_dyn/unique_$it.jpg"),
                ),
                PostSource.DYNAMICS,
            )
        }
        val firstMix = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = emptyList(),
                daily = emptyList(),
                dynamics = batch1,
                targetCount = 6,
                isFirstPage = true,
            )
        )
        assertEquals(6, firstMix.items.size)

        // Simulate manual pull-to-refresh: same posts + 1 near-duplicate repost + 2 genuinely new posts
        val nearDupRepost = SocialPostClassifier.classify(
            makeDynamic(
                id = 8888L,
                authorMid = 9999L,
                body = "原神枫丹版本全新探索体验分享第1期内容详解",
                images = listOf("https://i0.hdslb.com/bfs/new_dyn/unique_1.jpg"),
            ),
            PostSource.DAILY,
        )
        val fresh1 = SocialPostClassifier.classify(
            makeArticle(cvId = 9101L, title = "独立游戏美术风格年度盘点与构图技巧", authorMid = 811L),
            PostSource.FEATURED,
        )
        val fresh2 = SocialPostClassifier.classify(
            makeDynamic(
                id = 9102L,
                authorMid = 812L,
                body = "周末去杭州西湖拍了一组秋日银杏人像胶片照片",
                images = listOf("https://i0.hdslb.com/bfs/new_dyn/ginkgo_9102.jpg"),
            ),
            PostSource.DYNAMICS,
        )

        val secondMix = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = listOf(fresh1),
                daily = listOf(nearDupRepost),
                dynamics = batch1 + fresh2,
                sessionSeenStableIds = firstMix.items.map { it.stableId }.toSet(),
                sessionSeenCanonicalIds = firstMix.items.map { it.rawArticle.canonicalRecId }.toSet(),
                sessionSeenFingerprints = firstMix.items.map { SocialPostMixer.fingerprintOf(it) },
                targetCount = 10,
                isFirstPage = false,
            )
        )
        // Only the 2 genuinely fresh items survive; all 6 previously shown + the near-duplicate repost are dropped!
        assertEquals(setOf(fresh1.stableId, fresh2.stableId), secondMix.items.map { it.stableId }.toSet())
    }

    @Test
    fun `append never backfills seen items while cold empty first page has anti-blank safeguard`() {
        val seenPost = SocialPostClassifier.classify(
            makeArticle(cvId = 9501L, title = "已看过的深度专栏内容评测", authorMid = 951L),
            PostSource.FEATURED,
        )
        val appendMix = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = listOf(seenPost),
                daily = emptyList(),
                dynamics = emptyList(),
                sessionSeenStableIds = setOf(seenPost.stableId),
                targetCount = 10,
                isFirstPage = false,
            )
        )
        assertTrue("Append must NEVER backfill session-seen posts", appendMix.items.isEmpty())

        val coldFirstMix = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = listOf(seenPost),
                daily = emptyList(),
                dynamics = emptyList(),
                sessionSeenStableIds = setOf(seenPost.stableId),
                targetCount = 10,
                isFirstPage = true,
            )
        )
        assertEquals("Cold empty first page should never render blank", 1, coldFirstMix.items.size)
    }

    @Test
    fun `classifier strips Bilibili auto-generated blue notebook banner while keeping real user photos`() {
        val autoBannerArticle = makeArticle(
            cvId = 54617165L,
            title = "技术分析入门 84 ｜ 实战纪律与交易心理：止损设置",
            summary = "止损以K线形态被破坏为依据。锤子线的止损放在下影最低点下方。",
            images = listOf("https://i0.hdslb.com/bfs/new_dyn/banner/0fc22d239b692411f2d488c2fc1ee9df3706974873062158.png"),
        )
        val classifiedPureText = SocialPostClassifier.classify(autoBannerArticle, PostSource.FEATURED)
        assertTrue("Auto-generated /bfs/new_dyn/banner/ cover must be stripped", classifiedPureText.media.isEmpty())

        val realPhotoArticle = makeArticle(
            cvId = 54252347L,
            title = "杭州秋日胶片摄影记录",
            summary = "周末拍的一组银杏胶片。",
            images = listOf("https://i0.hdslb.com/bfs/new_dyn/6d16317f7ebbd8a28dc4c65f25c127dc3546956265687783.png"),
        )
        val classifiedWithPhoto = SocialPostClassifier.classify(realPhotoArticle, PostSource.FEATURED)
        assertEquals("Real user /bfs/new_dyn/<hash>.png photo must be preserved", 1, classifiedWithPhoto.media.size)
    }
}
