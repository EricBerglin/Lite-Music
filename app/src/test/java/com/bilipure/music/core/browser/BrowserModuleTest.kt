package com.bilipure.music.core.browser

import com.bilipure.music.core.feed.FeedPlatform
import com.bilipure.music.domain.model.ArticleTopicTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying:
 * 1. Part 1: Original Bilibili post primary tabs restored cleanly + ONLY 「其他」 appended (7 third-party sources)
 * 2. Part 2: Omnibox URL vs Search classifier, dangerous scheme blocking, sensitive-page AI privacy guard,
 *    download filename/ebook detection, Ad/Tracker blocker + per-site whitelist + EasyList import,
 *    and Native Reading Mode HTML extraction.
 */
class BrowserModuleTest {

    @Test
    fun test01_postChannelRestoration_matchesOriginalBilibiliPrimaryPlusOtherOnly() {
        val expectedBiliPrimary = listOf(
            "精选推荐",
            "用户日常",
            "空间动态",
            "二次元",
            "游戏攻略",
            "科技数码",
            "学习专区", "影视影评", "美食探店",
        )
        assertEquals(expectedBiliPrimary, ArticleTopicTab.biliPrimaryTabs.map { it.label })
        assertEquals(expectedBiliPrimary, ArticleTopicTab.primaryTabs.map { it.label })

        // Verify bloated third-party-era primary categories are completely gone
        val allIds = ArticleTopicTab.entries.map { it.id }.toSet()
        assertFalse("hot_list" in allIds)
        assertFalse("qa" in allIds)
        assertFalse("music_world" in allIds)
        assertFalse("ai_frontier" in allIds)

        // Verify 「其他」 consolidates all 7 third-party platforms
        assertEquals(
            listOf("知乎", "机核", "触乐", "IT之家", "爱范儿", "V2EX", "Bangumi"),
            FeedPlatform.thirdPartyPlatforms.map { it.displayName },
        )
    }

    @Test
    fun test02_omniboxUrlVsSearchClassification_andSchemeSafety() {
        // Explicit HTTPS URL
        val httpsRes = BrowserUrlHandler.resolveOmniboxInput("https://z-lib.by/")
        assertTrue(httpsRes is BrowserUrlHandler.ResolvedInput.NavigateUrl)
        assertEquals("https://z-lib.by/", (httpsRes as BrowserUrlHandler.ResolvedInput.NavigateUrl).url)

        // Bare domain upgrades to HTTPS
        val bareDomain = BrowserUrlHandler.resolveOmniboxInput("github.com/EricBerglin/Lite-Music")
        assertEquals(
            "https://github.com/EricBerglin/Lite-Music",
            (bareDomain as BrowserUrlHandler.ResolvedInput.NavigateUrl).url,
        )

        // Localhost / IPv4 upgrades to HTTP
        val local = BrowserUrlHandler.resolveOmniboxInput("localhost:8080/test")
        assertEquals("http://localhost:8080/test", (local as BrowserUrlHandler.ResolvedInput.NavigateUrl).url)

        // Keywords route to configured search engine
        val query = BrowserUrlHandler.resolveOmniboxInput("MikuMiku Kotlin 浏览器", BrowserSearchEngine.BING)
        assertTrue(query is BrowserUrlHandler.ResolvedInput.SearchQuery)
        assertTrue((query as BrowserUrlHandler.ResolvedInput.SearchQuery).searchUrl.startsWith("https://cn.bing.com/search?q="))

        // Dangerous schemes are strictly blocked
        assertTrue(BrowserUrlHandler.resolveOmniboxInput("javascript:alert(1)") is BrowserUrlHandler.ResolvedInput.Blocked)
        assertTrue(BrowserUrlHandler.resolveOmniboxInput("file:///data/data/com.bilipure.music/shared_prefs") is BrowserUrlHandler.ResolvedInput.Blocked)
        assertTrue(BrowserUrlHandler.resolveOmniboxInput("content://com.bilipure.music.fileprovider/test") is BrowserUrlHandler.ResolvedInput.Blocked)

        // External app schemes detected for confirmation dialog
        assertTrue(BrowserUrlHandler.isExternalAppScheme("zhihu://question/12345"))
        assertTrue(BrowserUrlHandler.isExternalAppScheme("intent://example#Intent;end"))
        assertFalse(BrowserUrlHandler.isExternalAppScheme("https://www.zhihu.com/question/12345"))
    }

    @Test
    fun test03_sensitivePageGuard_blocksLoginPaymentBankingAndLocalPagesForAi() {
        assertTrue(BrowserUrlHandler.isSensitivePageForAi("https://passport.bilibili.com/login", "登录"))
        assertTrue(BrowserUrlHandler.isSensitivePageForAi("https://cashier.alipay.com/checkout", "支付宝收银台"))
        assertTrue(BrowserUrlHandler.isSensitivePageForAi("https://192.168.1.1/admin", "路由器"))
        assertTrue(BrowserUrlHandler.isSensitivePageForAi("https://example.com/user?token=abc123", "主页"))

        assertFalse(BrowserUrlHandler.isSensitivePageForAi("https://www.zhihu.com/question/123456", "如何评价 Kotlin 协程"))
        assertFalse(BrowserUrlHandler.isSensitivePageForAi("https://www.gcores.com/articles/199999", "独立游戏评测"))
    }

    @Test
    fun test04_adBlocker_filtersAdsTrackersRespectsWhitelistAndNeverBlocksMainFrame() {
        val blocker = BrowserAdBlocker()

        // Never blocks main-frame user navigation
        assertEquals(
            BrowserAdBlocker.BlockReason.NONE,
            blocker.evaluateRequest(
                requestUrl = "https://doubleclick.net/",
                pageHost = "doubleclick.net",
                isMainFrame = true,
                adBlockEnabled = true,
                trackerBlockEnabled = true,
            ),
        )

        // Blocks sub-resource ad & tracker domains
        assertEquals(
            BrowserAdBlocker.BlockReason.AD_DOMAIN,
            blocker.evaluateRequest(
                requestUrl = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
                pageHost = "zhihu.com",
                isMainFrame = false,
                adBlockEnabled = true,
                trackerBlockEnabled = true,
            ),
        )
        assertEquals(
            BrowserAdBlocker.BlockReason.TRACKER_DOMAIN,
            blocker.evaluateRequest(
                requestUrl = "https://hm.baidu.com/hm.js?123",
                pageHost = "ithome.com",
                isMainFrame = false,
                adBlockEnabled = false,
                trackerBlockEnabled = true,
            ),
        )

        // Respects per-site whitelist
        blocker.setSiteWhitelisted("ithome.com", true)
        assertEquals(
            BrowserAdBlocker.BlockReason.NONE,
            blocker.evaluateRequest(
                requestUrl = "https://hm.baidu.com/hm.js?123",
                pageHost = "www.ithome.com",
                isMainFrame = false,
                adBlockEnabled = true,
                trackerBlockEnabled = true,
            ),
        )

        // Custom EasyList / Hosts rule import
        val added = blocker.addCustomRules("||spam-banner.example.org^\n0.0.0.0 metrics.example.net")
        assertEquals(2, added)
        assertEquals(
            BrowserAdBlocker.BlockReason.CUSTOM_RULE,
            blocker.evaluateRequest(
                requestUrl = "https://sub.spam-banner.example.org/ad.js",
                pageHost = "zhihu.com",
                isMainFrame = false,
                adBlockEnabled = true,
                trackerBlockEnabled = true,
            ),
        )
    }

    @Test
    fun test05_downloadFileNameAndEbookTypeDetection() {
        val epubName = BrowserUrlHandler.resolveDownloadFileName(
            url = "https://z-lib.by/dl/98765",
            contentDisposition = "attachment; filename*=UTF-8''%E4%B8%89%E4%BD%93.epub",
            mimeType = "application/epub+zip",
        )
        assertEquals("三体.epub", epubName)

        val dlItem = BrowserDownloadItem(
            id = "dl-1",
            url = "https://z-lib.by/dl/98765",
            fileName = epubName,
            mimeType = "application/epub+zip",
            savePath = "/tmp/三体.epub",
            sourceHost = "z-lib.by",
        )
        assertTrue(dlItem.isSupportedEbook)
        assertFalse(dlItem.isApkFile)

        val apkItem = dlItem.copy(fileName = "unknown.apk", mimeType = "application/vnd.android.package-archive")
        assertTrue(apkItem.isApkFile)
        assertFalse(apkItem.isSupportedEbook)
    }

    @Test
    fun test06_webReaderExtractor_extractsCleanArticleAndStripsAdsScripts() {
        val html = """
            <html>
            <head>
                <title>独立游戏设计谈 - 机核</title>
                <meta property="og:site_name" content="机核 GCORES" />
                <meta name="author" content="测试作者" />
            </head>
            <body>
                <nav><a href="/">首页</a><a href="/news">资讯</a></nav>
                <div class="ad">限时广告推广不要错过</div>
                <article>
                    <h1>为什么优秀的独立游戏总能打动玩家</h1>
                    <p>第一段正文内容：在有限的开发预算与人手下，独立游戏团队往往会聚焦于最核心的玩法循环与情绪表达。</p>
                    <p>第二段正文内容：通过克制而精准的美术风格、音乐节奏以及关卡设计，小体量作品也能带来令人难忘的体验。</p>
                    <script>window.alert('evil');</script>
                </article>
                <footer>版权所有</footer>
            </body>
            </html>
        """.trimIndent()

        val article = WebReaderExtractor.extractFromHtml(html, "https://www.gcores.com/articles/123456")
        assertNotNull(article)
        assertEquals("为什么优秀的独立游戏总能打动玩家", article!!.title)
        assertEquals("测试作者", article.author)
        assertEquals("机核 GCORES", article.siteName)
        assertEquals(2, article.paragraphs.size)
        assertFalse(article.paragraphs.any { it.contains("限时广告") || it.contains("alert") })

        // Very short / empty non-article HTML returns null honestly
        assertNull(WebReaderExtractor.extractFromHtml("<html><body><div>Hi</div></body></html>", "https://example.com"))
    }

    @Test
    fun test07_geckoViewExtensionsAndSettingsPerSiteIsolation() {
        val defaults = BrowserSettingsState()
        assertEquals(BrowserProtectionLevel.STANDARD, defaults.protectionLevel)
        assertEquals(BrowserAddressBarPosition.TOP, defaults.addressBarPosition)
        assertEquals(BrowserAutoplayPolicy.BLOCK_AUDIO, defaults.autoplayPolicy)
        assertTrue(defaults.httpsOnlyMode)
        assertEquals(6, BrowserExtensionId.entries.size)
        assertTrue(defaults.isExtensionActiveForHost(BrowserExtensionId.READER_MODE, "www.zhihu.com"))
        assertFalse(defaults.isExtensionActiveForHost(BrowserExtensionId.DARK_MODE, "www.zhihu.com"))

        // Per-site disable overrides global enable cleanly
        val perSiteDisabled = defaults.copy(
            extensionDisabledHosts = mapOf(BrowserExtensionId.PAGE_CLEANER.id to setOf("zhihu.com")),
        )
        assertFalse(perSiteDisabled.isExtensionActiveForHost(BrowserExtensionId.PAGE_CLEANER, "www.zhihu.com"))
        assertTrue(perSiteDisabled.isExtensionActiveForHost(BrowserExtensionId.PAGE_CLEANER, "www.gcores.com"))
    }

    @Test
    fun test08_readerBlocksTtsAndBilingualParsing() {
        val article = WebReaderArticle(
            url = "https://www.zhihu.com/question/12345",
            title = "测试知乎问答",
            blocks = listOf(
                ReaderBlock(kind = "heading", text = "核心观点"),
                ReaderBlock(kind = "paragraph", text = "这是一段完整的正文回答内容。"),
                ReaderBlock(kind = "image", text = "配图", url = "https://pic1.zhimg.com/test.jpg"),
                ReaderBlock(kind = "quote", text = "引用的一段原文说明"),
            ),
        )
        assertEquals(4, article.effectiveBlocks.size)
        val tts = article.plainTextForTts()
        assertTrue(tts.contains("测试知乎问答"))
        assertTrue(tts.contains("这是一段完整的正文回答内容。"))
        assertFalse(tts.contains("zhimg.com"))

        val pairs = BrowserAiAssistant.parseBilingualPairs(
            """
            1.
            原文：Hello GeckoView world
            译文：你好 GeckoView 世界
            2.
            原文：Fast and private browsing
            译文：快速且私密的浏览体验
            """.trimIndent()
        )
        assertEquals(2, pairs.size)
        assertEquals("Hello GeckoView world", pairs[0].first)
        assertEquals("你好 GeckoView 世界", pairs[0].second)
    }
}
