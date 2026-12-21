package com.bilipure.music.core.feed.zhihu

import com.bilipure.music.core.feed.FeedContentType
import com.bilipure.music.core.feed.SafeRssParser
import com.bilipure.music.core.feed.providers.ZhihuFeedProvider
import com.bilipure.music.ui.screens.isAllowedZhihuNavigationHost
import com.bilipure.music.ui.screens.sanitizeZhihuWebUrl
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZhihuReadingFixTest {

    @Test
    fun hotRssAndOfficialSearch_neverTruncateFullTextAt240Or480WhileKeepingCompactFeedSummary() {
        val longProblemDesc = buildString {
            append("这是一个长度超过 1200 字的知乎热榜完整问题描述背景。")
            repeat(40) { idx ->
                append("第${idx + 1}段详细说明了事件的时间线、公开资料与核心争议焦点。")
            }
            append("【结尾校验标记-HOT-END】")
        }
        assertTrue(longProblemDesc.length > 1000)

        val hotXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0"><channel>
              <title>知乎热榜</title>
              <link>https://www.zhihu.com/hot</link>
              <item>
                <title>超长问题描述热榜测试</title>
                <link>https://www.zhihu.com/question/99887766</link>
                <description><![CDATA[<p>$longProblemDesc</p>]]></description>
                <enclosure url="https://picx.zhimg.com/v2-hot-cover.jpg" type="image/jpeg"/>
              </item>
            </channel></rss>
        """.trimIndent()

        val provider = ZhihuFeedProvider(OkHttpClient())
        val parsedFeed = SafeRssParser.parseWithChannel(hotXml)!!
        val hotItems = provider.parseHotRssFeed(parsedFeed, nowMs = 1_000_000L)
        assertEquals(1, hotItems.size)
        val item = hotItems[0]

        // Feed card summary stays compact (<= 160 chars)
        assertTrue("Feed summary should stay <= 160 chars, was ${item.summary.length}", item.summary.length <= 160)
        // Full text is NOT truncated at 240 chars and retains the ending marker!
        assertTrue("Full text must keep > 1000 chars, was ${item.fullText.length}", item.fullText.length > 1000)
        assertTrue(item.fullText.contains("【结尾校验标记-HOT-END】"))
        // Hot question truthfully remains SUMMARY because /zhihu/hot contains NO answers!
        assertEquals(ZhihuContentCompleteness.SUMMARY.id, item.contentCompleteness)
        assertEquals("99887766", item.questionId)

        // Official zhihu_search with > 3500 char article ContentText -> ZERO 240-char truncation!
        val longArticleText = "深度技术长文正文开始。".repeat(320) + "【长文结尾标记-3500】"
        assertTrue(longArticleText.length > 3200)
        val searchJson = """
            {
              "Code": 0,
              "Data": {
                "Items": [
                  {
                    "Title": "超过三千字的知乎专栏长文",
                    "ContentType": "article",
                    "ContentToken": "665416572",
                    "Url": "https://zhuanlan.zhihu.com/p/665416572",
                    "ContentText": "$longArticleText",
                    "VoteUpCount": 1280,
                    "CommentCount": 95,
                    "Author": { "Name": "技术作者", "AvatarUrl": "https://picx.zhimg.com/v2-av.jpg" }
                  }
                ]
              }
            }
        """.trimIndent()
        val searchItems = provider.parseOfficialSearchJson(searchJson, nowMs = 1_000_000L)
        assertEquals(1, searchItems.size)
        assertTrue(searchItems[0].summary.length <= 160)
        assertTrue("Search fullText truncated! len=${searchItems[0].fullText.length}", searchItems[0].fullText.length > 3200)
        assertTrue(searchItems[0].fullText.endsWith("【长文结尾标记-3500】"))
        assertEquals(ZhihuContentCompleteness.FULL.id, searchItems[0].contentCompleteness)
    }

    @Test
    fun officialQuestionAnswers_neverTruncatesAt480AndPaginatesWithTruthfulCompleteness() = runBlocking {
        val longAns1 = "第一条完整回答，详细论证方案与实验数据。".repeat(60) + "【回答一结尾】"
        val longAns2 = "第二条完整回答，补充边界条件与反例分析。".repeat(45) + "【回答二结尾】"
        assertTrue(longAns1.length > 1000)

        var requestedOffsets = mutableListOf<String>()
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                val offset = Regex("Offset=(\\d+)").find(url)?.groupValues?.getOrNull(1) ?: "0"
                requestedOffsets += offset
                val json = if (offset == "0") {
                    """
                    {
                      "Code": 0,
                      "Data": {
                        "Items": [
                          {
                            "ContentType": "answer",
                            "ContentToken": "ans_101",
                            "Url": "https://www.zhihu.com/question/556677/answer/101",
                            "Content": "<p>$longAns1</p>",
                            "VoteUpCount": 3200,
                            "CommentCount": 140,
                            "Author": { "Name": "答主甲" }
                          },
                          {
                            "ContentType": "answer",
                            "ContentToken": "ans_102",
                            "Url": "https://www.zhihu.com/question/556677/answer/102",
                            "Summary": "这是仅返回摘要的回答片段，不包含全文。",
                            "VoteUpCount": 420,
                            "CommentCount": 12,
                            "Author": { "Name": "答主乙" }
                          }
                        ],
                        "Paging": { "IsEnd": false, "NextOffset": "2" }
                      }
                    }
                    """.trimIndent()
                } else {
                    """
                    {
                      "Code": 0,
                      "Data": {
                        "Items": [
                          {
                            "ContentType": "answer",
                            "ContentToken": "ans_103",
                            "Url": "https://www.zhihu.com/question/556677/answer/103",
                            "ContentText": "$longAns2",
                            "VoteUpCount": 880,
                            "CommentCount": 33,
                            "Author": { "Name": "答主丙" }
                          }
                        ],
                        "Paging": { "IsEnd": true, "NextOffset": "" }
                      }
                    }
                    """.trimIndent()
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(json.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val cache = InMemoryZhihuDetailCacheStore()
        val provider = ZhihuFeedProvider(
            officialApiClient = mockClient,
            detailCacheStore = cache,
            accessSecretProvider = { "test-secret" },
            officialApiEnabledProvider = { true },
        )

        val qItem = com.bilipure.music.core.feed.FeedItem(
            globalId = "zhihu:question:556677",
            platform = com.bilipure.music.core.feed.FeedPlatform.ZHIHU,
            originalId = "556677",
            contentType = FeedContentType.QUESTION,
            title = "多回答分页测试问题",
            summary = "问题简述",
            questionId = "556677",
            originalUrl = "https://www.zhihu.com/question/556677",
        )

        val doc1 = provider.fetchZhihuDetail(qItem)
        assertEquals(2, doc1.answers.size)
        assertTrue(doc1.hasMoreAnswers)
        assertEquals("2", doc1.nextOffset)
        assertTrue(doc1.answers[0].fullText.length > 1000)
        assertTrue(doc1.answers[0].fullText.endsWith("【回答一结尾】"))
        assertEquals(ZhihuContentCompleteness.FULL, doc1.answers[0].completeness)
        assertEquals(ZhihuContentCompleteness.SUMMARY, doc1.answers[1].completeness)

        // Load page 2 of answers
        val doc2 = provider.loadMoreQuestionAnswers(doc1)
        assertEquals(3, doc2.answers.size)
        assertFalse(doc2.hasMoreAnswers)
        assertTrue(doc2.answers[2].fullText.endsWith("【回答二结尾】"))
        assertEquals(listOf("0", "2"), requestedOffsets)
    }

    @Test
    fun richHtmlParser_preservesLazyImagesDomOrderListsCodeBlocksAndStripsScripts() {
        val html = """
            <h2>核心结论</h2>
            <script>alert('xss')</script>
            <p>第一段正文包含<strong>加粗重点</strong>和<em>斜体强调</em>，随后穿插图片。</p>
            <figure>
              <img src="data:image/svg+xml;utf8,placeholder" data-original="https://pic1.zhimg.com/v2-img1.jpg" alt="图1说明"/>
              <figcaption>实验波形图 1</figcaption>
            </figure>
            <blockquote>这是一段权威论文引用内容。</blockquote>
            <ol>
              <li>第一步初始化配置</li>
              <li>第二步验证数据完整性</li>
            </ol>
            <pre><code class="language-kotlin">fun verify() = println("ok")</code></pre>
            <p>末尾图片前段落<img data-actualsrc="https://pic2.zhimg.com/v2-img2.jpg"/>末尾文字收尾</p>
        """.trimIndent()

        val (blocks, imgs) = ZhihuHtmlBlockParser.parseRichBlocks(html)
        assertEquals(listOf("https://pic1.zhimg.com/v2-img1.jpg", "https://pic2.zhimg.com/v2-img2.jpg"), imgs)
        assertFalse(blocks.any { it.toString().contains("alert('xss')") })

        assertTrue(blocks[0] is ZhihuRichBlock.Heading)
        val p1 = blocks[1] as ZhihuRichBlock.Paragraph
        assertTrue(p1.segments.any { it.bold && it.text.contains("加粗重点") })
        assertTrue(p1.segments.any { it.italic && it.text.contains("斜体强调") })

        val img1 = blocks[2] as ZhihuRichBlock.Image
        assertEquals("https://pic1.zhimg.com/v2-img1.jpg", img1.url)
        assertEquals("实验波形图 1", img1.caption)

        assertTrue(blocks[3] is ZhihuRichBlock.Quote)
        val li1 = blocks[4] as ZhihuRichBlock.ListItem
        val li2 = blocks[5] as ZhihuRichBlock.ListItem
        assertTrue(li1.ordered && li1.index == 1)
        assertTrue(li2.ordered && li2.index == 2)

        val code = blocks[6] as ZhihuRichBlock.CodeBlock
        assertEquals("kotlin", code.language)
        assertTrue(code.code.contains("fun verify()"))

        // Exact DOM order preserved for inline image inside <p>: text -> image -> text!
        val beforeImg = blocks[7] as ZhihuRichBlock.Paragraph
        val img2 = blocks[8] as ZhihuRichBlock.Image
        val afterImg = blocks[9] as ZhihuRichBlock.Paragraph
        assertTrue(beforeImg.plainText.contains("末尾图片前段落"))
        assertEquals("https://pic2.zhimg.com/v2-img2.jpg", img2.url)
        assertTrue(afterImg.plainText.contains("末尾文字收尾"))
    }

    @Test
    fun webReaderSecurity_allowsTrustedZhihuHttpsAndBlocksUnsafeSchemesAndHosts() {
        assertEquals("https://www.zhihu.com/question/12345", sanitizeZhihuWebUrl("https://www.zhihu.com/question/12345"))
        assertEquals("https://zhuanlan.zhihu.com/p/665416572", sanitizeZhihuWebUrl("http://zhuanlan.zhihu.com/p/665416572"))
        assertEquals("", sanitizeZhihuWebUrl("zhihu://question/12345"))
        assertEquals("", sanitizeZhihuWebUrl("javascript:alert(1)"))
        assertEquals("", sanitizeZhihuWebUrl("file:///data/data/com.bilipure.music/databases/bilipure_music.db"))
        assertEquals("", sanitizeZhihuWebUrl("https://evil-zhihu.com.attacker.org/phish"))
        assertTrue(isAllowedZhihuNavigationHost("daily.zhihu.com"))
        assertFalse(isAllowedZhihuNavigationHost("evilzhihu.com"))
    }
}
