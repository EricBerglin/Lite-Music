package com.bilipure.music.core.feed

import com.bilipure.music.core.feed.providers.BangumiFeedProvider
import com.bilipure.music.core.feed.providers.ExternalFeedHttp
import com.bilipure.music.core.feed.providers.V2exFeedProvider
import com.bilipure.music.core.feed.providers.ZhihuApiErrorKind
import com.bilipure.music.core.feed.providers.ZhihuFeedProvider
import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.ArticleTopicTab
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class MultiPlatformFeedTest {

    @Test
    fun test01_rssAndAtomSafeParsing_enclosureExtraction_andHtmlRejection() {
        val rssXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/" xmlns:dc="http://purl.org/dc/elements/1.1/">
              <channel>
                <title>机核</title>
                <link>https://www.gcores.com</link>
                <item>
                  <title><![CDATA[《黑神话》与独立游戏美术深度赏析]]></title>
                  <link>https://www.gcores.com/articles/199001?utm_source=rss&amp;utm_medium=feed</link>
                  <dc:creator>西楼</dc:creator>
                  <pubDate>Sun, 20 Dec 2026 09:00:00 +0800</pubDate>
                  <enclosure url="https://image.gcores.com/cover1.jpg" type="image/jpeg"/>
                  <category>游戏文化</category>
                  <description><![CDATA[<p>这是一段高质量的游戏美术评测摘要。</p>]]></description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val feed = SafeRssParser.parseWithChannel(rssXml)
        assertNotNull(feed)
        assertEquals("机核", feed!!.channelTitle)
        assertEquals(1, feed.entries.size)
        assertEquals("《黑神话》与独立游戏美术深度赏析", feed.entries[0].title)
        assertEquals("西楼", feed.entries[0].author)
        assertEquals("https://image.gcores.com/cover1.jpg", feed.entries[0].enclosureUrl)
        assertEquals("https://image.gcores.com/cover1.jpg", feed.entries[0].coverUrl)
        assertEquals("https://www.gcores.com/articles/199001", ExternalFeedHttp.canonicalizeUrl(feed.entries[0].link))
        assertTrue(feed.entries[0].pubDateSec > 0L)

        // Reject HTML disguised as RSS
        assertNull(SafeRssParser.parseWithChannel("<!DOCTYPE html><html><body>502 Bad Gateway</body></html>"))
    }

    @Test
    fun test02_htmlSanitizer_removesScriptsIframesAndPromoFooters() {
        val maliciousHtml = """
            <p>第一段正文内容。</p>
            <script>alert('xss')</script>
            <iframe src="https://evil.example/embed"></iframe>
            <p onclick="steal()">第二段含事件属性<a href="javascript:alert(1)">危险链接</a></p>
            <img src="https://img.example.com/photo.jpg" onerror="alert(2)"/>
            <p>#欢迎关注爱范儿官方微信公众号：爱范儿（微信号：ifanr），更多精彩内容第一时间为您奉上。</p>
        """.trimIndent()

        val safeHtml = FeedHtmlSanitizer.sanitizeHtml(maliciousHtml)
        assertFalse(safeHtml.contains("<script", ignoreCase = true))
        assertFalse(safeHtml.contains("<iframe", ignoreCase = true))
        assertFalse(safeHtml.contains("onclick", ignoreCase = true))
        assertFalse(safeHtml.contains("onerror", ignoreCase = true))
        assertFalse(safeHtml.contains("javascript:", ignoreCase = true))

        val (blocks, imgs) = FeedHtmlSanitizer.extractNativeBlocks(maliciousHtml)
        assertTrue(blocks.isNotEmpty())
        assertEquals(listOf("https://img.example.com/photo.jpg"), imgs)
        val plain = FeedHtmlSanitizer.stripHtmlToPlainText(maliciousHtml)
        assertFalse(plain.contains("欢迎关注爱范儿官方微信公众号"))
    }

    @Test
    fun test03_v2exBangumiAndZhihuOfficialApi_pascalCaseParsingAndIdIsolation() {
        val client = OkHttpClient()
        val now = 1_797_760_000_000L

        val v2exJson = """
            [{"id":112233,"title":"小米 HyperOS 2.0 续航实测体验分享","url":"https://www.v2ex.com/t/112233","content":"连续使用两周的真实感受。","content_rendered":"<p>连续使用两周的真实感受。</p>","replies":186,"created":1797750000,"last_modified":1797755000,"node":{"name":"android","title":"Android","parent_node_name":"tech"},"member":{"id":99,"username":"dev_lin","avatar_large":"https://cdn.v2ex.com/avatar/99.png"}}]
        """.trimIndent()
        val v2exItems = V2exFeedProvider(client).parseTopicsJson(v2exJson, isHotList = true, nowMs = now)
        assertEquals("v2ex:topic:112233", v2exItems[0].globalId)
        assertEquals(186L, v2exItems[0].commentCount)
        assertNull(v2exItems[0].likeCount)

        val bgmJson = """
            [{"weekday":{"en":"Sun","cn":"星期日","id":7},"items":[{"id":112233,"url":"http://bgm.tv/subject/112233","type":2,"name":"Frieren S2","name_cn":"葬送的芙莉莲 第二季","summary":"勇者一行之后的全新旅程。","air_date":"2026-10-04","rating":{"total":4200,"score":8.9},"images":{"large":"http://lain.bgm.tv/pic/cover/l/112233.jpg"},"collection":{"doing":8600}}]}]
        """.trimIndent()
        val bgmItems = BangumiFeedProvider(client).parseCalendarJson(bgmJson, nowMs = now)
        assertEquals("bangumi:subject:112233", bgmItems[0].globalId)
        assertEquals(FeedCardLayoutType.ANIME_SUBJECT, bgmItems[0].resolveCardLayout())

        // Official developer.zhihu.com zhihu_search PascalCase schema
        val zhihuSearchJson = """
            {
              "Code": 0,
              "Message": "ok",
              "Data": {
                "Items": [
                  {
                    "ContentType": "answer",
                    "ContentToken": "112233",
                    "Title": "如何评价 DeepSeek 最新开源推理模型？",
                    "ContentText": "实测推理速度与代码能力显著提升。",
                    "VoteUpCount": 2380,
                    "CommentCount": 312,
                    "Url": "https://www.zhihu.com/question/888/answer/112233",
                    "AuthorName": "算法研究员"
                  }
                ],
                "Paging": {"IsEnd": false, "NextOffset": "10"}
              }
            }
        """.trimIndent()
        val zhihuProvider = ZhihuFeedProvider(client)
        val searchItems = zhihuProvider.parseOfficialSearchJson(zhihuSearchJson, nowMs = now)
        assertEquals(1, searchItems.size)
        assertEquals("zhihu:answer:112233", searchItems[0].globalId)
        assertEquals(2380L, searchItems[0].likeCount)
        assertEquals(312L, searchItems[0].commentCount)
        assertNull(searchItems[0].viewCount)
        assertEquals("算法研究员", searchItems[0].authorName)

        // Official developer.zhihu.com question_answers schema — answers WITHOUT standalone Title MUST be kept!
        val zhihuAnswersJson = """
            {
              "Code": 0,
              "Message": "ok",
              "Data": {
                "Items": [
                  {
                    "ContentType": "answer",
                    "ContentToken": "998877",
                    "Url": "https://www.zhihu.com/question/888/answer/998877",
                    "Summary": "从量化部署角度来看，这套模型在 16GB 显存上已经很实用。",
                    "VoteUpCount": 910,
                    "CommentCount": 42
                  }
                ],
                "Paging": {"IsEnd": false, "NextOffset": "20"}
              }
            }
        """.trimIndent()
        val answersPage = zhihuProvider.parseOfficialQuestionAnswersJson(zhihuAnswersJson)
        assertEquals(1, answersPage.answers.size)
        assertEquals("998877", answersPage.answers[0].contentToken)
        assertEquals(910L, answersPage.answers[0].voteUpCount)
        assertFalse(answersPage.isEnd)
        assertEquals("20", answersPage.nextOffset)

        // Same numeric ID 112233 across 3 platforms produces 3 distinct global IDs
        val ids = setOf(v2exItems[0].globalId, bgmItems[0].globalId, searchItems[0].globalId)
        assertEquals(3, ids.size)
    }

    @Test
    fun test04_zhihuHotRssParsing_enclosureCoversEmptySummariesRealPubDate() {
        val now = 1_797_760_000_000L
        val hotXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:dc="http://purl.org/dc/elements/1.1/">
              <channel>
                <title><![CDATA[知乎热榜]]></title>
                <link>https://www.zhihu.com/billboard</link>
                <item>
                  <title><![CDATA[如何评价原神最新版本？]]></title>
                  <description><![CDATA[新地图与剧情演出引发大量玩家讨论。]]></description>
                  <link>https://www.zhihu.com/question/2118036115684979768</link>
                  <pubDate>Sun, 20 Dec 2026 08:30:00 GMT</pubDate>
                  <dc:creator><![CDATA[用户]]></dc:creator>
                  <enclosure url="https://picx.zhimg.com/v2-abc123_b.jpg" type="image/jpeg"/>
                </item>
                <item>
                  <title><![CDATA[如何评价 DeepSeek 最新模型的技术架构？]]></title>
                  <description><![CDATA[]]></description>
                  <link>https://www.zhihu.com/question/2118036115684979999</link>
                  <pubDate>Sun, 20 Dec 2026 07:15:00 GMT</pubDate>
                  <dc:creator><![CDATA[知乎用户]]></dc:creator>
                  <enclosure url="https://pic1.zhimg.com/v2-xyz999_b.webp" type="image/webp"/>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val provider = ZhihuFeedProvider(OkHttpClient())
        val parsed = SafeRssParser.parseWithChannel(hotXml)!!
        val items = provider.parseHotRssFeed(parsed, now)

        assertEquals(2, items.size)
        val first = items[0]
        assertEquals("zhihu:question:2118036115684979768", first.globalId)
        assertEquals(FeedContentType.QUESTION, first.contentType)
        assertEquals(1, first.heatRank)
        assertEquals("知乎热榜", first.authorName) // generic "用户" normalized cleanly
        assertEquals("https://picx.zhimg.com/v2-abc123_b.jpg", first.coverUrl) // enclosure extracted!
        assertEquals("新地图与剧情演出引发大量玩家讨论。", first.summary)
        assertTrue(first.publishTimeSec > 0L)
        assertNotEquals(now / 1000L, first.publishTimeSec) // real pubDate, NOT crawl time
        assertNull(first.likeCount)
        assertNull(first.commentCount)
        assertNull(first.viewCount)
        assertEquals(FeedCardLayoutType.ZHIHU_HOT, first.resolveCardLayout())

        val second = items[1]
        assertEquals(2, second.heatRank)
        assertEquals("", second.summary) // empty summary stays cleanly empty!
        assertEquals("https://pic1.zhimg.com/v2-xyz999_b.webp", second.coverUrl)
        assertEquals("知乎热榜", second.authorName)
    }

    @Test
    fun test05_zhihuDailyRssParsing_htmlBodyAndDistinctDailyId() {
        val now = 1_797_760_000_000L
        val dailyXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:dc="http://purl.org/dc/elements/1.1/">
              <channel>
                <title><![CDATA[知乎日报]]></title>
                <link>https://daily.zhihu.com</link>
                <item>
                  <title><![CDATA[瞎扯 · 如何正确地吐槽]]></title>
                  <description><![CDATA[<p>第一段精选内容，介绍日常生活中的有趣观察。</p><blockquote>这是一条来自知乎日报的精彩引用。</blockquote><figure><img src="https://picx.zhimg.com/daily-img-1.jpg"/></figure>]]></description>
                  <link>https://daily.zhihu.com/story/9794803</link>
                  <pubDate>Sun, 20 Dec 2026 06:00:00 GMT</pubDate>
                  <dc:creator><![CDATA[知乎用户]]></dc:creator>
                  <enclosure url="https://picx.zhimg.com/daily-cover-9794803.jpg" type="image/jpeg"/>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val provider = ZhihuFeedProvider(OkHttpClient())
        val parsed = SafeRssParser.parseWithChannel(dailyXml)!!
        val items = provider.parseDailyRssFeed(parsed, now)

        assertEquals(1, items.size)
        val item = items[0]
        assertEquals("zhihu:daily:9794803", item.globalId)
        assertEquals(FeedContentType.DAILY, item.contentType)
        assertEquals("知乎日报", item.authorName)
        assertNull(item.heatRank) // Daily MUST NOT fake a hot list rank!
        assertEquals("https://picx.zhimg.com/daily-cover-9794803.jpg", item.coverUrl)
        assertTrue(item.availableBodyHtml.contains("精选内容"))
        assertTrue(item.imageUrls.contains("https://picx.zhimg.com/daily-img-1.jpg"))
        assertEquals(FeedCardLayoutType.LANDSCAPE_NEWS, item.resolveCardLayout())
    }

    @Test
    fun test06_rssHubFailover_304_htmlIn200_429RetryAfter_customUrlValidation() = runBlocking {
        val validHotXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0"><channel><title>知乎热榜</title><link>https://www.zhihu.com/billboard</link>
            <item><title>测试热榜问题一</title><link>https://www.zhihu.com/question/555111</link><pubDate>Sun, 20 Dec 2026 08:00:00 GMT</pubDate></item>
            </channel></rss>
        """.trimIndent()

        var leakedCookieOrAuth = false
        val callCount = AtomicInteger(0)
        val mockClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                if (req.header("Cookie") != null || req.header("Authorization") != null) {
                    leakedCookieOrAuth = true
                }
                val host = req.url.host
                val attempt = callCount.incrementAndGet()
                val (code, body, extraHeaders) = when {
                    host == "hub.slarker.me" && attempt == 1 ->
                        Triple(200, "<!DOCTYPE html><html><body>Cloudflare Challenge</body></html>", emptyMap<String, String>())
                    host == "rsshub.rss.tips" && req.header("If-None-Match") == "\"etag-hot-1\"" ->
                        Triple(304, "", mapOf("ETag" to "\"etag-hot-1\""))
                    host == "rsshub.rss.tips" ->
                        Triple(200, validHotXml, mapOf("ETag" to "\"etag-hot-1\""))
                    host == "rsshub.ktachibana.party" ->
                        Triple(429, "Too Many Requests", mapOf("Retry-After" to "120"))
                    else -> Triple(503, "Service Unavailable", emptyMap<String, String>())
                }
                val builder = Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("mock")
                    .body(body.toResponseBody("application/xml".toMediaType()))
                extraHeaders.forEach { (k, v) -> builder.header(k, v) }
                builder.build()
            })
            .build()

        val manager = RssHubSourceManager(mockClient)
        // Attempt 1: hub.slarker.me returns HTML-in-200 -> rejected -> fails over to rsshub.rss.tips -> succeeds!
        val first = manager.fetchRoute(
            routePath = "/zhihu/hot",
            defaultInstances = RssHubSourceManager.ZHIHU_HOT_INSTANCES,
            expectedHostKeyword = "zhihu.com",
        )
        assertEquals(FeedFetchStatus.SUCCESS, first.status)
        assertEquals("https://rsshub.rss.tips", first.usedInstance)
        assertEquals(1, first.parsedFeed?.entries?.size)
        assertFalse("Must NEVER leak Cookie or Authorization to public RSSHub!", leakedCookieOrAuth)

        // Attempt 2: prefers recently succeeded rsshub.rss.tips + sends ETag -> gets 304 NOT_MODIFIED!
        val second = manager.fetchRoute(
            routePath = "/zhihu/hot",
            defaultInstances = RssHubSourceManager.ZHIHU_HOT_INSTANCES,
            expectedHostKeyword = "zhihu.com",
        )
        assertEquals(FeedFetchStatus.NOT_MODIFIED, second.status)
        assertEquals("https://rsshub.rss.tips", second.usedInstance)

        // Attempt 3: 429 Retry-After pauses instance cleanly
        val limited = manager.fetchRoute(
            routePath = "/zhihu/hot",
            defaultInstances = listOf("https://rsshub.ktachibana.party"),
            expectedHostKeyword = "zhihu.com",
        )
        assertEquals(FeedFetchStatus.RATE_LIMITED, limited.status)
        assertTrue(limited.retryAfterMs >= 120_000L)

        // Custom RSSHub URL validation (HTTPS only, reject localhost & private LAN)
        assertEquals("https://rsshub.example.com", manager.validateCustomBaseUrl("https://rsshub.example.com/"))
        assertNull(manager.validateCustomBaseUrl("http://rsshub.example.com"))
        assertNull(manager.validateCustomBaseUrl("https://127.0.0.1"))
        assertNull(manager.validateCustomBaseUrl("https://192.168.1.5"))
        assertNull(manager.validateCustomBaseUrl("https://localhost:1200"))
    }

    @Test
    fun test07_zhihuBasicModeWithoutKey_andMultiInstanceSameQuestionMerge() = runBlocking {
        val now = 1_797_760_000_000L
        val hotXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0"><channel><title>知乎热榜</title><link>https://www.zhihu.com/billboard</link>
            <item><title>如何评价原神最新版本？</title><description>版本玩法与剧情表现出色。</description><link>https://www.zhihu.com/question/777888</link><pubDate>Sun, 20 Dec 2026 08:00:00 GMT</pubDate><enclosure url="https://picx.zhimg.com/hot1.jpg" type="image/jpeg"/></item>
            <item><title>如何评价原神最新版本？</title><description></description><link>https://www.zhihu.com/question/777888?utm_source=mirror</link><pubDate>Sun, 20 Dec 2026 08:00:00 GMT</pubDate></item>
            </channel></rss>
        """.trimIndent()
        val dailyXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0"><channel><title>知乎日报</title><link>https://daily.zhihu.com</link>
            <item><title>为什么猫咪总喜欢钻纸箱？</title><description><![CDATA[<p>动物行为学研究给出了有趣的解释。</p>]]></description><link>https://daily.zhihu.com/story/9795001</link><pubDate>Sun, 20 Dec 2026 07:00:00 GMT</pubDate><enclosure url="https://picx.zhimg.com/cat.jpg" type="image/jpeg"/></item>
            </channel></rss>
        """.trimIndent()

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val path = chain.request().url.encodedPath
                val body = when {
                    path.endsWith("/zhihu/hot") -> hotXml
                    path.endsWith("/zhihu/daily") -> dailyXml
                    else -> """{"Code":401,"Message":"unauthorized"}"""
                }
                val code = if (path.endsWith("/zhihu/hot") || path.endsWith("/zhihu/daily")) 200 else 401
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("mock")
                    .body(body.toResponseBody("application/xml".toMediaType()))
                    .build()
            }
            .build()

        // Zero Access Secret -> Basic RSS Mode MUST work out-of-the-box!
        val basicProvider = ZhihuFeedProvider(
            officialApiClient = mockClient,
            rssHubManager = RssHubSourceManager(mockClient, clockMs = { now }),
            accessSecretProvider = { "" },
            officialApiEnabledProvider = { false },
            hotRssEnabledProvider = { true },
            dailyRssEnabledProvider = { true },
            clockMs = { now },
        )
        assertTrue(basicProvider.isConfigured())
        val res = basicProvider.fetchFeed(FeedFetchRequest(topic = ArticleTopicTab.ALL))
        assertEquals(FeedFetchStatus.SUCCESS, res.status)
        // Duplicate question 777888 merged into ONE item keeping the richer summary & cover!
        val hotItems = res.items.filter { it.contentType == FeedContentType.QUESTION }
        val dailyItems = res.items.filter { it.contentType == FeedContentType.DAILY }
        assertEquals(1, hotItems.size)
        assertEquals("zhihu:question:777888", hotItems[0].globalId)
        assertEquals("https://picx.zhimg.com/hot1.jpg", hotItems[0].coverUrl)
        assertEquals(1, dailyItems.size)
        assertEquals("zhihu:daily:9795001", dailyItems[0].globalId)

        // Official API enabled with invalid key -> falls back cleanly to Basic RSS Mode!
        val fallbackProvider = ZhihuFeedProvider(
            officialApiClient = mockClient,
            rssHubManager = RssHubSourceManager(mockClient, clockMs = { now }),
            accessSecretProvider = { "bad_secret" },
            officialApiEnabledProvider = { true },
            clockMs = { now },
        )
        val fallbackRes = fallbackProvider.fetchFeed(FeedFetchRequest(topic = ArticleTopicTab.ALL))
        assertEquals(FeedFetchStatus.SUCCESS, fallbackRes.status)
        assertEquals(2, fallbackRes.items.size)
    }

    @Test
    fun test08_zhihuMultiChannelClassification_matchesAll8PromptExamples() {
        val classifier = FeedCategoryClassifier()

        fun classifyZhihu(title: String) = classifier.classify(
            sampleItem("zhihu", title.hashCode().toString(), title, summary = "")
        )

        assertEquals(ArticleTopicTab.GAME_ZONE, classifyZhihu("如何评价原神最新版本？").primaryCategory)
        assertEquals(ArticleTopicTab.ACG, classifyZhihu("有哪些值得推荐的日本动画？").primaryCategory)
        assertEquals(ArticleTopicTab.DAILY, classifyZhihu("为什么现在年轻人喜欢独处？").primaryCategory)
        assertEquals(ArticleTopicTab.TECH, classifyZhihu("如何评价DeepSeek新模型？").primaryCategory)
        assertEquals(ArticleTopicTab.TECH, classifyZhihu("小米最新旗舰手机值得购买吗？").primaryCategory)
        assertEquals(ArticleTopicTab.ACG, classifyZhihu("有哪些让人百听不厌的歌曲？").primaryCategory)
        assertEquals(ArticleTopicTab.MOVIES, classifyZhihu("如何评价某部电影？").primaryCategory)

        val pcBuild = classifyZhihu("第一次装机有哪些注意事项？")
        assertEquals(ArticleTopicTab.TECH, pcBuild.primaryCategory)
        assertTrue("Expected QA multi-tag for advice question, got ${pcBuild.entityTags}", "知识问答" in pcBuild.entityTags)
    }

    @Test
    fun test09_zhihuHotRssScoring_usesRankWithoutFakingLikes() {
        val now = 1_797_760_000_000L
        val scorer = FeedQualityScorer(clockMs = { now })
        val rank1 = sampleItem("zhihu", "q1", "热榜第一重磅科技突破讨论", pubSec = now / 1000L - 1800)
            .copy(contentType = FeedContentType.QUESTION, heatRank = 1, likeCount = null)
        val rank25 = sampleItem("zhihu", "q25", "热榜靠后普通话题讨论", pubSec = now / 1000L - 1800)
            .copy(contentType = FeedContentType.QUESTION, heatRank = 25, likeCount = null)
        val scored = scorer.scoreBatch(listOf(rank1, rank25))
        assertTrue("Rank #1 (${scored[0].qualityScore}) must outrank Rank #25 (${scored[1].qualityScore})", scored[0].qualityScore > scored[1].qualityScore)
        assertNull(scored[0].likeCount) // never fake likes
    }

    @Test
    fun test10_progressiveFirstScreenLoading_fastSourceNotBlockedBySlowSource() = runBlocking {
        val store = InMemoryFeedStore()
        val health = FeedSourceHealthManager(store)

        val fastTitles = listOf(
            "骁龙旗舰平台能效曲线与温度实测分析", "小米澎湃系统动效调度底层更新解读",
            "固态硬盘主控与石墨烯散热对比评测", "开源大模型端侧量化推理提速经验",
            "高刷护眼调光屏护眼方案实测对比", "安卓冷启动编译优化工程实践记录",
            "笔记本液金散热模组长期稳定性观察", "无线降噪耳机无损传输协议演进综述",
        )
        val slowTitles = listOf(
            "黑神话悟空战斗系统与镜头调度复盘", "空洞骑士丝之歌关卡艺术风格探讨",
            "塞尔达王国之泪物理引擎隐藏细节", "博德之门三分支叙事结构深度拆解",
            "星露谷物语十年独立开发历程回顾", "最终幻想重生配乐编曲动机解析",
        )

        val fastProvider = fakeProvider(FeedPlatform.ITHOME) {
            delay(15L)
            FeedFetchResult(
                FeedPlatform.ITHOME,
                FeedFetchStatus.SUCCESS,
                fastTitles.mapIndexed { i, title -> sampleItem("ithome", "fast_$i", title, author = "快编$i") },
            )
        }
        val slowProvider = fakeProvider(FeedPlatform.GCORES) {
            delay(450L)
            FeedFetchResult(
                FeedPlatform.GCORES,
                FeedFetchStatus.SUCCESS,
                slowTitles.mapIndexed { i, title -> sampleItem("gcores", "slow_$i", title, author = "慢编$i") },
            )
        }

        val aggregator = FeedAggregator(
            providersList = listOf(fastProvider, slowProvider),
            store = store,
            healthManager = health,
            perProviderTimeoutMs = 2_000L,
        )

        val started = System.currentTimeMillis()
        var firstPaintElapsed = Long.MAX_VALUE
        val emissions = aggregator.loadFeedProgressive(
            topic = ArticleTopicTab.ALL,
            activePlatforms = setOf(FeedPlatform.ITHOME, FeedPlatform.GCORES),
            feedback = ArticleFeedbackProfile(),
            targetCount = 14,
        ).toList().also { list ->
            list.firstOrNull { it.stage == FeedEmissionStage.PROGRESSIVE_FIRST_PAINT }?.let {
                firstPaintElapsed = it.elapsedMs
            }
        }

        val totalElapsed = System.currentTimeMillis() - started
        val firstPaint = emissions.firstOrNull { it.stage == FeedEmissionStage.PROGRESSIVE_FIRST_PAINT }
        val finalEmission = emissions.lastOrNull()

        assertNotNull("Expected PROGRESSIVE_FIRST_PAINT before slow provider finished", firstPaint)
        assertTrue("First paint (${firstPaintElapsed}ms) should arrive well before 450ms slow provider!", firstPaintElapsed < 320L)
        assertTrue(
            "Slow provider should top up in final emission (stage=${finalEmission?.stage}, total=${totalElapsed}ms)",
            finalEmission != null && finalEmission.stage == FeedEmissionStage.BACKGROUND_TOPUP && finalEmission.items.any { it.platform == FeedPlatform.GCORES },
        )
    }

    @Test
    fun test11_repeatRefreshEliminated_usesRealExposedIdsAndNeverReshowsVisibleCards() = runBlocking {
        val store = InMemoryFeedStore()
        val health = FeedSourceHealthManager(store)

        val distinctTitles = listOf(
            "氮化镓百瓦桌面充电站发热与纹波实测", "机械键盘磁轴触发行程与延迟体验",
            "便携高刷副屏一线通色准对比评测", "家庭路由器双宽带负载均衡配置笔记",
            "迷你主机静音风道改造与温度记录", "外置桌面声卡推力与底噪听感分享",
            "墨水屏阅读器手写延迟与排版优化", "智能手表双频定位与续航一周体验",
            "蓝牙音箱小空间声学摆位调音心得", "雷电四移动固态硬盘持续写入测试",
            "外接显卡坞帧率损耗与供电实测", "复古定焦镜头人文扫街样张点评",
        )
        val allItems = distinctTitles.mapIndexed { idx, title ->
            sampleItem("ithome", "u${idx + 1}", title, author = "编辑${idx + 1}")
        }
        val aggregator = FeedAggregator(
            providersList = listOf(
                fakeProvider(FeedPlatform.ITHOME) { FeedFetchResult(FeedPlatform.ITHOME, FeedFetchStatus.SUCCESS, allItems) },
            ),
            store = store,
            healthManager = health,
        )

        val batch1 = aggregator.loadFeed(
            topic = ArticleTopicTab.ALL,
            activePlatforms = setOf(FeedPlatform.ITHOME),
            feedback = ArticleFeedbackProfile(),
            targetCount = 8,
        )
        assertEquals(8, batch1.items.size)
        // Mark batch1 as genuinely exposed in store
        batch1.items.forEach { aggregator.recordGenuineExposure(it, viewed = false) }
        val batch1Ids = batch1.items.map { it.globalId }.toSet()

        // Refresh 2: MUST return ONLY the 4 remaining unseen items — ZERO items from batch1!
        val batch2 = aggregator.loadFeed(
            topic = ArticleTopicTab.ALL,
            activePlatforms = setOf(FeedPlatform.ITHOME),
            feedback = ArticleFeedbackProfile(),
            excludeGlobalIds = batch1Ids,
            forceRefresh = true,
            targetCount = 8,
        )
        assertEquals(4, batch2.items.size)
        assertTrue("Refresh MUST NOT re-show visible/exposed cards!", batch2.items.none { it.globalId in batch1Ids })

        // Mark batch2 exposed too -> pool now exhausted
        batch2.items.forEach { aggregator.recordGenuineExposure(it, viewed = false) }
        val allSeenIds = batch1Ids + batch2.items.map { it.globalId }

        // Refresh 3: MUST signal noMoreFreshContent instead of shuffling old cards!
        val batch3 = aggregator.loadFeed(
            topic = ArticleTopicTab.ALL,
            activePlatforms = setOf(FeedPlatform.ITHOME),
            feedback = ArticleFeedbackProfile(),
            excludeGlobalIds = allSeenIds,
            forceRefresh = true,
            targetCount = 8,
        )
        assertTrue("Exhausted pool must report noMoreFreshContent=true instead of re-shuffling", batch3.noMoreFreshContent)
        assertTrue(batch3.items.isEmpty())
    }

    @Test
    fun test12_strictCategoryIsolation_noCrossCategoryBleedWhenNichePoolIsSmall() = runBlocking {
        val store = InMemoryFeedStore()
        val health = FeedSourceHealthManager(store)

        val mixedItems = listOf(
            sampleItem("bilibili", "m1", "周杰伦经典专辑编曲与交响音乐会赏析", author = "乐评1"),
            sampleItem("zhihu", "m2", "有哪些让人百听不厌的歌曲和神级 OST？", author = "知乎热榜"),
            sampleItem("ithome", "t1", "小米旗舰手机骁龙芯片续航实测", author = "数码1"),
            sampleItem("ithome", "t2", "显卡散热器液金导热深度评测", author = "数码2"),
            sampleItem("gcores", "g1", "黑神话悟空Boss战机制拆解攻略", author = "游戏1"),
            sampleItem("gcores", "g2", "艾尔登法环DLC地图结构与剧情分析", author = "游戏2"),
            sampleItem("ifanr", "a1", "DeepSeek 开源大模型推理速度实测", author = "AI编辑"),
        )
        val aggregator = FeedAggregator(
            providersList = listOf(
                fakeProvider(FeedPlatform.BILIBILI) { FeedFetchResult(FeedPlatform.BILIBILI, FeedFetchStatus.SUCCESS, mixedItems.filter { it.platform == FeedPlatform.BILIBILI }) },
                fakeProvider(FeedPlatform.ZHIHU) { FeedFetchResult(FeedPlatform.ZHIHU, FeedFetchStatus.SUCCESS, mixedItems.filter { it.platform == FeedPlatform.ZHIHU }) },
                fakeProvider(FeedPlatform.ITHOME) { FeedFetchResult(FeedPlatform.ITHOME, FeedFetchStatus.SUCCESS, mixedItems.filter { it.platform == FeedPlatform.ITHOME }) },
                fakeProvider(FeedPlatform.GCORES) { FeedFetchResult(FeedPlatform.GCORES, FeedFetchStatus.SUCCESS, mixedItems.filter { it.platform == FeedPlatform.GCORES }) },
                fakeProvider(FeedPlatform.IFANR) { FeedFetchResult(FeedPlatform.IFANR, FeedFetchStatus.SUCCESS, mixedItems.filter { it.platform == FeedPlatform.IFANR }) },
            ),
            store = store,
            healthManager = health,
        )

        val acgMusicTab = aggregator.loadFeed(
            topic = ArticleTopicTab.ACG,
            activePlatforms = setOf(FeedPlatform.BILIBILI, FeedPlatform.ZHIHU, FeedPlatform.ITHOME, FeedPlatform.GCORES, FeedPlatform.IFANR),
            feedback = ArticleFeedbackProfile(),
            targetCount = 15,
        )
        // Strictly ONLY the 2 ACG/music items — ZERO tech/game/AI cross-bleed!
        assertEquals(2, acgMusicTab.items.size)
        assertTrue(acgMusicTab.items.all { it.primaryCategory == ArticleTopicTab.ACG.id })
    }

    @Test
    fun test13_qualityFilter_andCrossPlatformDedup() {
        val filter = FeedQualityFilter()
        val spam = sampleItem("ithome", "s1", "震惊！限时秒杀点击领券立减500元手慢无！！！", "淘宝口令进群领取返利链接加微信扫码关注")
        assertFalse(filter.evaluate(spam).allowed)

        val legit = sampleItem("ifanr", "l1", "苹果调整 App Store 广告展示策略，开发者营收结构迎来新变化", "爱范儿深度分析本次应用商店规则更新。")
        assertTrue(filter.evaluate(legit).allowed)

        val dedup = FeedDeduplicator()
        val classifier = FeedCategoryClassifier()
        val nowSec = 1_797_760_000L
        val ithomeNews = classifier.enrich(sampleItem("ithome", "10", "小米 16 旗舰手机正式发布，搭载全新澎湃 OS", pubSec = nowSec, quality = 78.0))
        val ifanrNews = classifier.enrich(sampleItem("ifanr", "20", "【快讯】小米 16 旗舰手机今日正式发布：全新澎湃 OS 亮相", pubSec = nowSec + 600, quality = 86.0))
        val review = classifier.enrich(sampleItem("gcores", "30", "小米 16 一周深度实测体验评测：游戏帧率与续航到底值不值得买", pubSec = nowSec + 1200, quality = 88.0))

        val kept = dedup.deduplicate(listOf(ithomeNews, ifanrNews, review), classifier = classifier)
        assertEquals(2, kept.size)
        assertTrue(kept.any { it.globalId == ifanrNews.globalId })
        assertTrue(kept.any { it.globalId == review.globalId })
    }

    @Test
    fun test14_faultIsolation_zhihuDisabledZeroRequests_andOfflineStaleCacheRetained() = runBlocking {
        val store = InMemoryFeedStore()
        val health = FeedSourceHealthManager(store)
        val zhihuCalls = AtomicInteger(0)

        val countingZhihu = fakeProvider(FeedPlatform.ZHIHU) {
            zhihuCalls.incrementAndGet()
            FeedFetchResult(FeedPlatform.ZHIHU, FeedFetchStatus.FAILED, errorMessage = "all public instances down")
        }
        val v2exTitles = listOf(
            "大家平时写本地知识库最顺手的开源笔记软件推荐",
            "换了人体工学椅三个月后的真实腰椎支撑体验",
            "家庭内网搭建影音服务器与硬盘休眠方案求助",
            "业余时间独立开发小众效率工具的半年复盘总结",
            "通勤主动降噪头戴式耳机横向对比与选购心得",
            "北方冬季室内无雾加湿器滤网清洗与噪音实测",
        )
        val healthyV2ex = fakeProvider(FeedPlatform.V2EX) {
            FeedFetchResult(
                FeedPlatform.V2EX,
                FeedFetchStatus.SUCCESS,
                v2exTitles.mapIndexed { i, title -> sampleItem("v2ex", "v${i + 1}", title, author = "v友${i + 1}") },
            )
        }

        val aggregator = FeedAggregator(
            providersList = listOf(countingZhihu, healthyV2ex),
            store = store,
            healthManager = health,
        )

        // When Zhihu is disabled (not in activePlatforms), ZERO Zhihu requests may fire!
        val withoutZhihu = aggregator.loadFeed(
            topic = ArticleTopicTab.ALL,
            activePlatforms = setOf(FeedPlatform.V2EX),
            feedback = ArticleFeedbackProfile(),
            targetCount = 10,
        )
        assertEquals(0, zhihuCalls.get())
        assertEquals(6, withoutZhihu.items.size)

        // Pre-seed stale Zhihu cache; on a fresh session where all Zhihu instances fail,
        // cached Zhihu survives AND healthy V2EX loads unaffected!
        val aggregator2 = FeedAggregator(
            providersList = listOf(countingZhihu, healthyV2ex),
            store = store,
            healthManager = FeedSourceHealthManager(store),
        )
        val cachedZhihu = FeedCategoryClassifier().enrich(
            sampleItem("zhihu", "cached1", "离线缓存保留的知乎热榜问题", author = "知乎热榜")
                .copy(contentType = FeedContentType.QUESTION, heatRank = 2, expiresAtMs = System.currentTimeMillis() - 60_000L)
        )
        store.upsertItems(listOf(cachedZhihu))

        val withFailingZhihu = aggregator2.loadFeed(
            topic = ArticleTopicTab.ALL,
            activePlatforms = setOf(FeedPlatform.ZHIHU, FeedPlatform.V2EX),
            feedback = ArticleFeedbackProfile(),
            forceRefresh = true,
            targetCount = 10,
        )
        assertEquals(1, zhihuCalls.get())
        assertTrue(withFailingZhihu.items.any { it.platform == FeedPlatform.V2EX })
        assertTrue(withFailingZhihu.items.any { it.globalId == cachedZhihu.globalId })
    }

    @Test
    fun test15_zhihuOfficialApiErrorClassification() = runBlocking {
        fun providerReturning(code: Int, body: String): ZhihuFeedProvider {
            val mock = OkHttpClient.Builder().addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("mock")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }.build()
            return ZhihuFeedProvider(mock)
        }

        assertEquals(ZhihuApiErrorKind.MISSING_KEY, providerReturning(200, "{}").testOfficialApiConnection("").errorKind)
        assertEquals(ZhihuApiErrorKind.INVALID_KEY, providerReturning(401, """{"Code":401,"Message":"invalid key"}""").testOfficialApiConnection("k").errorKind)
        assertEquals(ZhihuApiErrorKind.RATE_LIMITED, providerReturning(429, """{"Code":429,"Message":"rate limited"}""").testOfficialApiConnection("k").errorKind)
        assertEquals(ZhihuApiErrorKind.QUOTA_EXCEEDED, providerReturning(200, """{"Code":40301,"Message":"quota exceeded"}""").testOfficialApiConnection("k").errorKind)
        val okRes = providerReturning(
            200,
            """{"Code":0,"Message":"ok","Data":{"Items":[{"ContentType":"answer","ContentToken":"1","Title":"测试","ContentText":"正文","VoteUpCount":12,"CommentCount":2,"Url":"https://www.zhihu.com/question/1/answer/1"}]}}""",
        ).testOfficialApiConnection("valid-test-key")
        assertTrue(okRes.ok)
        assertEquals(ZhihuApiErrorKind.NONE, okRes.errorKind)
        assertEquals(1, okRes.sampleCount)
    }

    private fun fakeProvider(
        platform: FeedPlatform,
        handler: suspend (FeedFetchRequest) -> FeedFetchResult,
    ): FeedProvider = object : FeedProvider {
        override val platform: FeedPlatform = platform
        override val capabilities: FeedSourceCapabilities = FeedSourceCapabilities(
            providesRealHeatMetrics = platform == FeedPlatform.BILIBILI || platform == FeedPlatform.V2EX,
        )
        override suspend fun fetchFeed(request: FeedFetchRequest): FeedFetchResult = handler(request)
    }

    private fun sampleItem(
        platformId: String,
        id: String,
        title: String,
        summary: String = "这是一段用于测试多平台内容分类、评分与去重能力的真实结构摘要文本。",
        author: String = "测试作者",
        pubSec: Long = System.currentTimeMillis() / 1000L - 1800L,
        likeCount: Long? = null,
        commentCount: Long? = null,
        quality: Double = 75.0,
    ): FeedItem {
        val plat = FeedPlatform.fromId(platformId) ?: FeedPlatform.BILIBILI
        return FeedItem(
            globalId = FeedItem.makeGlobalId(plat, FeedContentType.ARTICLE, id),
            platform = plat,
            originalId = id,
            contentType = FeedContentType.ARTICLE,
            authorName = author,
            title = title,
            summary = summary,
            originalUrl = "https://${plat.id}.example.com/item/$id",
            publishTimeSec = pubSec,
            likeCount = likeCount,
            commentCount = commentCount,
            qualityScore = quality,
            ingestedAtMs = pubSec * 1000L,
            expiresAtMs = pubSec * 1000L + 24L * 3600_000L,
            capabilities = FeedSourceCapabilities(
                providesRealHeatMetrics = likeCount != null || commentCount != null,
            ),
        )
    }
}
