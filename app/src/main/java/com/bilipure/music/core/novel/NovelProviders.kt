package com.bilipure.music.core.novel

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.jsoup.Jsoup
import java.net.URLEncoder

interface NovelSourceAdapter {
    suspend fun search(source: NovelBookSource, query: String, page: Int = 1): List<NovelBook>
    suspend fun explore(source: NovelBookSource, category: NovelCategory? = null, page: Int = 1): List<NovelBook>
    suspend fun fetchDetail(source: NovelBookSource, book: NovelBook): NovelBook
    suspend fun fetchChapters(source: NovelBookSource, book: NovelBook): List<NovelChapter>
    suspend fun fetchChapterContent(source: NovelBookSource, book: NovelBook, chapter: NovelChapter): NovelChapterContent
    suspend fun checkHealth(source: NovelBookSource): NovelSourceCheckResult
}

/**
 * Built-in Official Chinese Wikisource Adapter (`zh.wikisource.org/w/api.php`):
 * - CC BY-SA 4.0 / Public Domain Chinese classical & chaptered novels.
 * - Real search, real category browsing, real 100+ chapter TOCs, real full chapter text.
 */
class WikisourceNovelAdapter(
    private val http: NovelHttpClient,
) : NovelSourceAdapter {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override suspend fun search(source: NovelBookSource, query: String, page: Int): List<NovelBook> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val offset = ((page - 1).coerceAtLeast(0)) * 12
        val url = "https://zh.wikisource.org/w/api.php?action=query&list=search&srsearch=${enc(clean)}&srnamespace=0&srlimit=16&sroffset=$offset&format=json"
        val resp = http.get(url, allowedDomains = source.allowedDomains, timeoutMs = source.timeoutMs)
        val root = json.parseToJsonElement(resp.decodeText()).jsonObject
        val items = root["query"]?.jsonObject?.get("search")?.jsonArray.orEmpty()
        val results = ArrayList<NovelBook>()
        val seenTitles = HashSet<String>()
        for (el in items) {
            val obj = el.jsonObject
            val rawTitle = obj.str("title")
            if (rawTitle.isBlank() || rawTitle.contains("(消歧義)") || rawTitle.contains("(消歧义)")) continue
            // Collapse chapter subpages like `紅樓夢/第001回` back to the root work title `紅樓夢`
            val rootTitle = rawTitle.substringBefore('/').trim()
            if (rootTitle.isBlank() || !seenTitles.add(rootTitle)) continue
            val snippet = Jsoup.parse(obj.str("snippet")).text().trim()
            val pageId = obj["pageid"]?.jsonPrimitive?.longOrNull?.toString() ?: rootTitle
            results += buildWikisourceBook(source, rootTitle, pageId, snippet)
        }
        return results
    }

    override suspend fun explore(source: NovelBookSource, category: NovelCategory?, page: Int): List<NovelBook> {
        val wikiCat = when (category) {
            NovelCategory.HISTORY -> "Category:明朝小說"
            NovelCategory.WUXIA -> "Category:清朝小說"
            NovelCategory.MYSTERY -> "Category:文言小說"
            NovelCategory.ANCIENT_ROMANCE -> "Category:清朝小說"
            else -> if (page % 2 == 1) "Category:清朝小說" else "Category:明朝小說"
        }
        val url = "https://zh.wikisource.org/w/api.php?action=query&list=categorymembers&cmtitle=${enc(wikiCat)}&cmnamespace=0&cmlimit=24&format=json"
        val resp = http.get(url, allowedDomains = source.allowedDomains, timeoutMs = source.timeoutMs)
        val root = json.parseToJsonElement(resp.decodeText()).jsonObject
        val members = root["query"]?.jsonObject?.get("categorymembers")?.jsonArray.orEmpty()
        val books = ArrayList<NovelBook>()
        // Ensure canonical Chinese classics appear cleanly on page 1 general explore
        if (category == null && page == 1) {
            CLASSIC_SHOWCASE.forEach { (title, author, cat, intro) ->
                books += NovelBook(
                    unifiedId = NovelDeduplicator.buildUnifiedId(title, author, "ws:$title"),
                    sourceId = source.id,
                    sourceName = source.name,
                    originBookId = title,
                    bookUrl = "https://zh.wikisource.org/wiki/${enc(title)}",
                    title = title,
                    author = author,
                    intro = intro,
                    category = cat,
                    rawCategory = cat.labelZh,
                    status = NovelStatus.COMPLETED,
                    licenseNote = source.licenseNote,
                )
            }
        }
        val existingIds = books.mapTo(HashSet()) { it.originBookId }
        for (el in members) {
            val obj = el.jsonObject
            val title = obj.str("title")
            if (title.isBlank() || title.contains("/") || title.contains("消歧") || title in existingIds) continue
            existingIds += title
            books += buildWikisourceBook(source, title, title, "维基文库公版古典文学作品，支持完整目录与原生正文阅读。")
        }
        return books
    }

    override suspend fun fetchDetail(source: NovelBookSource, book: NovelBook): NovelBook {
        val pageTitle = book.originBookId.ifBlank { book.title }
        val url = "https://zh.wikisource.org/w/api.php?action=parse&page=${enc(pageTitle)}&prop=text|links&format=json"
        val resp = http.get(url, allowedDomains = source.allowedDomains, timeoutMs = source.timeoutMs)
        val parseObj = json.parseToJsonElement(resp.decodeText()).jsonObject["parse"]?.jsonObject ?: return book
        val rawHtml = parseObj["text"]?.jsonObject?.str("*").orEmpty()
        val cleaned = NovelContentParser.cleanHtmlToReadableText(rawHtml)
        val intro = if (book.intro.length >= 24) book.intro else cleaned.take(240).ifBlank { book.intro }
        val chapters = extractSubpageLinks(parseObj, pageTitle, book.unifiedId, source.id)
        return book.copy(
            intro = intro,
            chapterCount = chapters.size.coerceAtLeast(1),
            latestChapter = chapters.lastOrNull()?.title.orEmpty(),
            status = NovelStatus.COMPLETED,
        )
    }

    override suspend fun fetchChapters(source: NovelBookSource, book: NovelBook): List<NovelChapter> {
        val pageTitle = book.originBookId.ifBlank { book.title }
        val url = "https://zh.wikisource.org/w/api.php?action=parse&page=${enc(pageTitle)}&prop=links&format=json"
        val resp = http.get(url, allowedDomains = source.allowedDomains, timeoutMs = source.timeoutMs)
        val parseObj = json.parseToJsonElement(resp.decodeText()).jsonObject["parse"]?.jsonObject ?: return emptyList()
        val subChapters = extractSubpageLinks(parseObj, pageTitle, book.unifiedId, source.id)
        if (subChapters.isNotEmpty()) return subChapters
        // Single-page work on Wikisource (e.g., short classical story)
        return listOf(
            NovelChapter(
                bookId = book.unifiedId,
                sourceId = source.id,
                index = 0,
                title = pageTitle,
                url = pageTitle,
            )
        )
    }

    override suspend fun fetchChapterContent(
        source: NovelBookSource,
        book: NovelBook,
        chapter: NovelChapter,
    ): NovelChapterContent {
        val pageKey = chapter.url.ifBlank { chapter.title }
        val url = "https://zh.wikisource.org/w/api.php?action=parse&page=${enc(pageKey)}&prop=text&format=json"
        val resp = http.get(url, allowedDomains = source.allowedDomains, timeoutMs = source.timeoutMs)
        val parseObj = json.parseToJsonElement(resp.decodeText()).jsonObject["parse"]?.jsonObject
        val rawHtml = parseObj?.get("text")?.jsonObject?.str("*").orEmpty()
        val text = NovelContentParser.cleanHtmlToReadableText(rawHtml)
        return NovelChapterContent(
            bookId = book.unifiedId,
            sourceId = source.id,
            chapterIndex = chapter.index,
            chapterTitle = chapter.title,
            text = text,
            sourceUrl = "https://zh.wikisource.org/wiki/${enc(pageKey)}",
        )
    }

    override suspend fun checkHealth(source: NovelBookSource): NovelSourceCheckResult {
        val t0 = System.currentTimeMillis()
        return runCatching {
            val hits = search(source, "红楼梦", 1)
            val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            NovelSourceCheckResult(
                sourceId = source.id,
                ok = hits.isNotEmpty(),
                latencyMs = dt,
                message = if (hits.isNotEmpty()) "连接正常，返回 ${hits.size} 部作品" else "接口无结果",
                sampleBookCount = hits.size,
            )
        }.getOrElse { err ->
            NovelSourceCheckResult(source.id, false, System.currentTimeMillis() - t0, err.message ?: "检测失败")
        }
    }

    private fun extractSubpageLinks(
        parseObj: JsonObject,
        rootTitle: String,
        bookId: String,
        sourceId: String,
    ): List<NovelChapter> {
        val prefix = "$rootTitle/"
        val rawLinks = parseObj["links"]?.jsonArray.orEmpty()
            .mapNotNull { el ->
                val obj = el.jsonObject
                val ns = obj["ns"]?.jsonPrimitive?.intOrNull ?: -1
                val exists = obj.containsKey("exists")
                val target = obj.str("*")
                if (ns == 0 && exists && target.startsWith(prefix)) target else null
            }
            .distinct()

        return rawLinks.mapIndexed { idx, fullTitle ->
            val shortLabel = fullTitle.removePrefix(prefix).trim().ifBlank { "第 ${idx + 1} 章" }
            NovelChapter(
                bookId = bookId,
                sourceId = sourceId,
                index = idx,
                title = shortLabel,
                url = fullTitle,
            )
        }
    }

    private fun buildWikisourceBook(
        source: NovelBookSource,
        title: String,
        originId: String,
        snippet: String,
    ): NovelBook {
        val known = CLASSIC_META_LOOKUP[NovelDeduplicator.normalizeTitle(title)]
        val author = known?.first ?: "维基文库公版"
        val cat = known?.second ?: NovelCategory.fromRaw(title)
        return NovelBook(
            unifiedId = NovelDeduplicator.buildUnifiedId(title, author, "ws:$originId"),
            sourceId = source.id,
            sourceName = source.name,
            originBookId = title,
            bookUrl = "https://zh.wikisource.org/wiki/${enc(title)}",
            title = title,
            author = author,
            intro = snippet,
            category = cat,
            rawCategory = cat.labelZh,
            status = NovelStatus.COMPLETED,
            licenseNote = source.licenseNote,
        )
    }

    private fun JsonObject.str(key: String): String =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull.orEmpty() }.getOrDefault("")

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    companion object {
        private val CLASSIC_SHOWCASE = listOf(
            Quad("紅樓夢", "曹雪芹", NovelCategory.ANCIENT_ROMANCE, "中国古典四大名著之一，以贾、史、王、薛四大家族兴衰为背景，共一百二十回。"),
            Quad("三國演義", "羅貫中", NovelCategory.HISTORY, "中国古典四大名著之一，演绎东汉末年至西晋初年魏蜀吴群雄逐鹿史诗。"),
            Quad("西遊記", "吳承恩", NovelCategory.XUANHUAN, "中国古典神魔长篇小说巅峰之作，讲述唐僧师徒四人西天取经八十一难。"),
            Quad("水滸傳", "施耐庵", NovelCategory.WUXIA, "梁山泊一百零八位好汉聚义江湖、替天行道的豪侠史诗。"),
            Quad("封神演義", "許仲琳", NovelCategory.XUANHUAN, "商周交替之际阐截二教斗法、武王伐纣封神的东方奇幻长篇。"),
            Quad("儒林外史", "吳敬梓", NovelCategory.URBAN, "清代讽刺长篇小说代表作，生动刻画科举制度下的文人百态。"),
            Quad("三俠五義", "石玉昆", NovelCategory.WUXIA, "包拯断案与南侠展昭、五鼠侠客行侠仗义的经典公案武侠名著。"),
            Quad("鏡花緣", "李汝珍", NovelCategory.XUANHUAN, "海外奇国漫游与才女传奇交织的清代浪漫奇幻长篇。"),
        )

        private val CLASSIC_META_LOOKUP = mapOf(
            "红楼梦" to ("曹雪芹" to NovelCategory.ANCIENT_ROMANCE),
            "三国演义" to ("罗贯中" to NovelCategory.HISTORY),
            "西游记" to ("吴承恩" to NovelCategory.XUANHUAN),
            "水浒传" to ("施耐庵" to NovelCategory.WUXIA),
            "封神演义" to ("许仲琳" to NovelCategory.XUANHUAN),
            "儒林外史" to ("吴敬梓" to NovelCategory.URBAN),
            "三侠五义" to ("石玉昆" to NovelCategory.WUXIA),
            "镜花缘" to ("李汝珍" to NovelCategory.XUANHUAN),
            "聊斋志异" to ("蒲松龄" to NovelCategory.MYSTERY),
            "东周列国志" to ("冯梦龙" to NovelCategory.HISTORY),
        )

        private data class Quad(val title: String, val author: String, val cat: NovelCategory, val intro: String)
    }
}

/**
 * Built-in Official Project Gutenberg Adapter via Gutendex (`gutendex.com/books/`):
 * - 444 Chinese public-domain books + 79,800+ world public-domain books.
 * - Real `download_count` popularity ranking, real cover art, and real full HTML/TXT reading with automatic chapter splitting!
 */
class GutenbergNovelAdapter(
    private val http: NovelHttpClient,
    private val languageFilter: String?, // "zh" for Chinese shelf, null for World shelf
) : NovelSourceAdapter {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val parsedBookCache = java.util.concurrent.ConcurrentHashMap<String, List<Pair<String, String>>>()

    override suspend fun search(source: NovelBookSource, query: String, page: Int): List<NovelBook> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val langParam = if (!languageFilter.isNullOrBlank()) "languages=$languageFilter&" else ""
        val url = "https://gutendex.com/books/?${langParam}search=${enc(clean)}&page=${page.coerceAtLeast(1)}"
        val resp = http.get(url, allowedDomains = source.allowedDomains, timeoutMs = 18_000L)
        return parseGutendexList(source, resp.decodeText())
    }

    override suspend fun explore(source: NovelBookSource, category: NovelCategory?, page: Int): List<NovelBook> {
        val langParam = if (!languageFilter.isNullOrBlank()) "languages=$languageFilter&" else ""
        val topicParam = when (category) {
            NovelCategory.SCIFI -> "topic=science+fiction&"
            NovelCategory.MYSTERY -> "topic=detective&"
            NovelCategory.XUANHUAN -> "topic=fantasy&"
            NovelCategory.HISTORY -> "topic=history&"
            NovelCategory.MODERN_ROMANCE, NovelCategory.ANCIENT_ROMANCE -> "topic=romance&"
            else -> ""
        }
        val url = "https://gutendex.com/books/?${langParam}${topicParam}page=${page.coerceAtLeast(1)}"
        val resp = http.get(url, allowedDomains = source.allowedDomains, timeoutMs = 18_000L)
        return parseGutendexList(source, resp.decodeText())
    }

    override suspend fun fetchDetail(source: NovelBookSource, book: NovelBook): NovelBook {
        val id = book.originBookId.trim()
        if (id.isBlank()) return book
        val url = "https://gutendex.com/books/$id"
        val resp = runCatching { http.get(url, allowedDomains = source.allowedDomains, timeoutMs = 15_000L) }.getOrNull()
            ?: return book
        val obj = runCatching { json.parseToJsonElement(resp.decodeText()).jsonObject }.getOrNull() ?: return book
        return parseSingleBook(source, obj) ?: book
    }

    override suspend fun fetchChapters(source: NovelBookSource, book: NovelBook): List<NovelChapter> {
        val sections = loadAndSplitFullText(source, book)
        return sections.mapIndexed { idx, (title, text) ->
            NovelChapter(
                bookId = book.unifiedId,
                sourceId = source.id,
                index = idx,
                title = title,
                url = "${book.bookUrl}#$idx",
                wordCount = text.length,
            )
        }
    }

    override suspend fun fetchChapterContent(
        source: NovelBookSource,
        book: NovelBook,
        chapter: NovelChapter,
    ): NovelChapterContent {
        val sections = loadAndSplitFullText(source, book)
        val pair = sections.getOrNull(chapter.index) ?: (chapter.title to "")
        return NovelChapterContent(
            bookId = book.unifiedId,
            sourceId = source.id,
            chapterIndex = chapter.index,
            chapterTitle = pair.first,
            text = pair.second,
            sourceUrl = book.bookUrl,
        )
    }

    override suspend fun checkHealth(source: NovelBookSource): NovelSourceCheckResult {
        val t0 = System.currentTimeMillis()
        return runCatching {
            val books = explore(source, null, 1)
            val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            NovelSourceCheckResult(
                sourceId = source.id,
                ok = books.isNotEmpty(),
                latencyMs = dt,
                message = if (books.isNotEmpty()) "连接正常，返回 ${books.size} 部公版图书" else "无结果",
                sampleBookCount = books.size,
            )
        }.getOrElse { err ->
            NovelSourceCheckResult(source.id, false, System.currentTimeMillis() - t0, err.message ?: "检测失败")
        }
    }

    private suspend fun loadAndSplitFullText(
        source: NovelBookSource,
        book: NovelBook,
    ): List<Pair<String, String>> {
        val cacheKey = "${source.id}:${book.originBookId}"
        parsedBookCache[cacheKey]?.let { return it }

        val targetUrl = book.bookUrl
        val resp = http.get(
            url = targetUrl,
            allowedDomains = source.allowedDomains,
            timeoutMs = 20_000L,
            maxBytes = NovelSecurityGuard.MAX_RESPONSE_BYTES,
        )
        val raw = resp.decodeText("UTF-8")
        val plain = if (resp.contentType.contains("html", ignoreCase = true) || raw.trimStart().startsWith("<")) {
            NovelContentParser.cleanHtmlToReadableText(raw)
        } else {
            raw.replace("\r\n", "\n").replace("\r", "\n")
        }
        val stripped = stripGutenbergBoilerplate(plain)
        val chapters = LocalBookImporter.splitTextIntoChapters(stripped, book.title)
        if (chapters.isNotEmpty()) {
            parsedBookCache[cacheKey] = chapters
        }
        return chapters
    }

    private fun stripGutenbergBoilerplate(text: String): String {
        val startMarker = Regex("""\*\*\*\s*START OF (THE|THIS) PROJECT GUTENBERG EBOOK.*?\*\*\*""", RegexOption.IGNORE_CASE)
        val endMarker = Regex("""\*\*\*\s*END OF (THE|THIS) PROJECT GUTENBERG EBOOK.*?\*\*\*""", RegexOption.IGNORE_CASE)
        val afterStart = startMarker.find(text)?.let { text.substring(it.range.last + 1) } ?: text
        val beforeEnd = endMarker.find(afterStart)?.let { afterStart.substring(0, it.range.first) } ?: afterStart
        return beforeEnd.trim()
    }

    private fun parseGutendexList(source: NovelBookSource, rawJson: String): List<NovelBook> {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
        val arr = root["results"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { el -> runCatching { parseSingleBook(source, el.jsonObject) }.getOrNull() }
    }

    private fun parseSingleBook(source: NovelBookSource, obj: JsonObject): NovelBook? {
        val id = obj["id"]?.jsonPrimitive?.longOrNull?.toString() ?: return null
        val title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        if (title.isBlank()) return null

        val authors = obj["authors"]?.jsonArray.orEmpty().mapNotNull { a ->
            a.jsonObject["name"]?.jsonPrimitive?.contentOrNull?.trim()
        }
        val author = authors.joinToString(" / ").ifBlank { "佚名" }
        val formats = obj["formats"]?.jsonObject ?: JsonObject(emptyMap())
        val cover = formats["image/jpeg"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val textUrl = formats.entries.firstOrNull { (k, v) ->
            k.startsWith("text/plain") && !v.jsonPrimitive.contentOrNull.orEmpty().endsWith(".zip")
        }?.value?.jsonPrimitive?.contentOrNull
            ?: formats.entries.firstOrNull { (k, v) ->
                k.startsWith("text/html") && !v.jsonPrimitive.contentOrNull.orEmpty().endsWith(".zip")
            }?.value?.jsonPrimitive?.contentOrNull
            ?: return null

        val summaries = obj["summaries"]?.jsonArray.orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }
        val subjects = obj["subjects"]?.jsonArray.orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }
        val bookshelves = obj["bookshelves"]?.jsonArray.orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }
        val rawCat = (bookshelves + subjects).joinToString(" ")
        val dlCount = obj["download_count"]?.jsonPrimitive?.longOrNull

        return NovelBook(
            unifiedId = NovelDeduplicator.buildUnifiedId(title, author, "pg:$id"),
            sourceId = source.id,
            sourceName = source.name,
            originBookId = id,
            bookUrl = textUrl.replace("http://", "https://"),
            title = title,
            author = author,
            coverUrl = cover.replace("http://", "https://"),
            intro = summaries.firstOrNull().orEmpty().ifBlank { subjects.take(3).joinToString(" · ") },
            category = NovelCategory.fromRaw("$title $rawCat"),
            rawCategory = bookshelves.firstOrNull().orEmpty().ifBlank { subjects.firstOrNull().orEmpty() },
            status = NovelStatus.COMPLETED,
            popularityCount = dlCount,
            popularityLabel = if (dlCount != null && dlCount > 0) "下载 $dlCount" else "",
            licenseNote = source.licenseNote,
        )
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}

/**
 * Safe Declarative Rule Adapter for user-imported JSON BookSources:
 * - Evaluates CSS/Jsoup + Regex + JSONPath rules ONLY (no untrusted JS/Shell).
 * - Respects `allowedDomains`, HTTPS enforcement, rate limits, and 6-page pagination cap.
 */
class DeclarativeRuleNovelAdapter(
    private val http: NovelHttpClient,
) : NovelSourceAdapter {

    override suspend fun search(source: NovelBookSource, query: String, page: Int): List<NovelBook> {
        val rule = source.searchRule ?: return emptyList()
        if (rule.urlTemplate.isBlank() || rule.listSelector.isBlank()) return emptyList()
        val encoded = URLEncoder.encode(query.trim(), source.charset.ifBlank { "UTF-8" })
        val rawUrl = rule.urlTemplate
            .replace("{{key}}", encoded)
            .replace("{{page}}", page.coerceAtLeast(1).toString())
        val fullUrl = NovelRuleEngine.resolveUrl(source.baseUrl, rawUrl)
        val resp = http.get(
            url = fullUrl,
            allowedDomains = effectiveDomains(source),
            headers = source.headers,
            timeoutMs = source.timeoutMs,
            minIntervalMs = source.requestIntervalMs,
        )
        val body = resp.decodeText(source.charset)
        val elements = NovelRuleEngine.selectElements(body, resp.finalUrl, rule.listSelector)
        return elements.mapNotNull { el ->
            val title = NovelRuleEngine.extractString(el, rule.titleRule, resp.finalUrl)
            val bookUrl = NovelRuleEngine.extractString(el, rule.bookUrlRule, resp.finalUrl)
            if (title.isBlank() || bookUrl.isBlank()) return@mapNotNull null
            val author = NovelRuleEngine.extractString(el, rule.authorRule, resp.finalUrl).ifBlank { "未知作者" }
            val cover = NovelRuleEngine.extractString(el, rule.coverUrlRule, resp.finalUrl)
            val intro = NovelRuleEngine.extractString(el, rule.introRule, resp.finalUrl)
            val rawCat = NovelRuleEngine.extractString(el, rule.categoryRule, resp.finalUrl)
            val latest = NovelRuleEngine.extractString(el, rule.latestChapterRule, resp.finalUrl)
            NovelBook(
                unifiedId = NovelDeduplicator.buildUnifiedId(title, author, "${source.id}:$bookUrl"),
                sourceId = source.id,
                sourceName = source.name,
                originBookId = bookUrl,
                bookUrl = bookUrl,
                title = title,
                author = author,
                coverUrl = cover,
                intro = intro,
                category = NovelCategory.fromRaw(rawCat),
                rawCategory = rawCat,
                latestChapter = latest,
                licenseNote = source.licenseNote,
            )
        }
    }

    override suspend fun explore(source: NovelBookSource, category: NovelCategory?, page: Int): List<NovelBook> {
        val rule = source.exploreRule ?: return emptyList()
        val entryUrl = category?.let { rule.entries[it.labelZh] ?: rule.entries[it.id] }
            ?: rule.entries.values.firstOrNull()
            ?: return emptyList()
        val fullUrl = NovelRuleEngine.resolveUrl(source.baseUrl, entryUrl.replace("{{page}}", page.coerceAtLeast(1).toString()))
        val resp = http.get(fullUrl, allowedDomains = effectiveDomains(source), headers = source.headers, timeoutMs = source.timeoutMs)
        val body = resp.decodeText(source.charset)
        return NovelRuleEngine.selectElements(body, resp.finalUrl, rule.listSelector).mapNotNull { el ->
            val title = NovelRuleEngine.extractString(el, rule.titleRule, resp.finalUrl)
            val bookUrl = NovelRuleEngine.extractString(el, rule.bookUrlRule, resp.finalUrl)
            if (title.isBlank() || bookUrl.isBlank()) return@mapNotNull null
            val author = NovelRuleEngine.extractString(el, rule.authorRule, resp.finalUrl).ifBlank { "未知作者" }
            NovelBook(
                unifiedId = NovelDeduplicator.buildUnifiedId(title, author, "${source.id}:$bookUrl"),
                sourceId = source.id,
                sourceName = source.name,
                originBookId = bookUrl,
                bookUrl = bookUrl,
                title = title,
                author = author,
                coverUrl = NovelRuleEngine.extractString(el, rule.coverUrlRule, resp.finalUrl),
                intro = NovelRuleEngine.extractString(el, rule.introRule, resp.finalUrl),
                category = category ?: NovelCategory.fromRaw(NovelRuleEngine.extractString(el, rule.categoryRule, resp.finalUrl)),
                latestChapter = NovelRuleEngine.extractString(el, rule.latestChapterRule, resp.finalUrl),
                licenseNote = source.licenseNote,
            )
        }
    }

    override suspend fun fetchDetail(source: NovelBookSource, book: NovelBook): NovelBook {
        val rule = source.bookInfoRule ?: return book
        val resp = http.get(book.bookUrl, allowedDomains = effectiveDomains(source), headers = source.headers, timeoutMs = source.timeoutMs)
        val html = resp.decodeText(source.charset)
        return book.copy(
            title = NovelRuleEngine.extractStringFromHtml(html, resp.finalUrl, rule.titleRule).ifBlank { book.title },
            author = NovelRuleEngine.extractStringFromHtml(html, resp.finalUrl, rule.authorRule).ifBlank { book.author },
            coverUrl = NovelRuleEngine.extractStringFromHtml(html, resp.finalUrl, rule.coverUrlRule).ifBlank { book.coverUrl },
            intro = NovelRuleEngine.extractStringFromHtml(html, resp.finalUrl, rule.introRule).ifBlank { book.intro },
            latestChapter = NovelRuleEngine.extractStringFromHtml(html, resp.finalUrl, rule.latestChapterRule).ifBlank { book.latestChapter },
        )
    }

    override suspend fun fetchChapters(source: NovelBookSource, book: NovelBook): List<NovelChapter> {
        val tocRule = source.tocRule ?: return emptyList()
        if (tocRule.chapterListSelector.isBlank()) return emptyList()
        var currentUrl = book.bookUrl
        val infoTocRule = source.bookInfoRule?.tocUrlRule.orEmpty()
        if (infoTocRule.isNotBlank()) {
            val infoResp = http.get(book.bookUrl, allowedDomains = effectiveDomains(source), headers = source.headers, timeoutMs = source.timeoutMs)
            val resolvedToc = NovelRuleEngine.extractStringFromHtml(infoResp.decodeText(source.charset), infoResp.finalUrl, infoTocRule)
            if (resolvedToc.isNotBlank()) currentUrl = resolvedToc
        }

        val chapters = ArrayList<NovelChapter>()
        val visited = HashSet<String>()
        var pageGuard = 0
        while (currentUrl.isNotBlank() && visited.add(currentUrl) && pageGuard < 8) {
            pageGuard++
            val resp = http.get(currentUrl, allowedDomains = effectiveDomains(source), headers = source.headers, timeoutMs = source.timeoutMs)
            val html = resp.decodeText(source.charset)
            val elems = NovelRuleEngine.selectElements(html, resp.finalUrl, tocRule.chapterListSelector)
            for (el in elems) {
                val name = NovelRuleEngine.extractString(el, tocRule.chapterNameRule, resp.finalUrl)
                val url = NovelRuleEngine.extractString(el, tocRule.chapterUrlRule, resp.finalUrl)
                if (name.isNotBlank() && url.isNotBlank()) {
                    chapters += NovelChapter(
                        bookId = book.unifiedId,
                        sourceId = source.id,
                        index = chapters.size,
                        title = name,
                        url = url,
                    )
                }
            }
            currentUrl = if (tocRule.nextTocUrlRule.isNotBlank()) {
                NovelRuleEngine.extractStringFromHtml(html, resp.finalUrl, tocRule.nextTocUrlRule)
            } else {
                ""
            }
        }
        return chapters
    }

    override suspend fun fetchChapterContent(
        source: NovelBookSource,
        book: NovelBook,
        chapter: NovelChapter,
    ): NovelChapterContent {
        val rule = source.contentRule ?: return NovelChapterContent(book.unifiedId, source.id, chapter.index, chapter.title, "")
        var curUrl = chapter.url
        val visited = HashSet<String>()
        val parts = ArrayList<String>()
        var pageGuard = 0
        while (curUrl.isNotBlank() && visited.add(curUrl) && pageGuard < 6) {
            pageGuard++
            val resp = http.get(curUrl, allowedDomains = effectiveDomains(source), headers = source.headers, timeoutMs = source.timeoutMs, minIntervalMs = source.requestIntervalMs)
            val html = resp.decodeText(source.charset)
            val rawFrag = NovelRuleEngine.extractStringFromHtml(html, resp.finalUrl, rule.contentRule)
            val cleaned = NovelContentParser.cleanHtmlToReadableText(rawFrag, rule.replaceRegex)
            if (cleaned.isNotBlank()) parts += cleaned
            curUrl = if (rule.nextContentUrlRule.isNotBlank()) {
                NovelRuleEngine.extractStringFromHtml(html, resp.finalUrl, rule.nextContentUrlRule)
            } else {
                ""
            }
        }
        return NovelChapterContent(
            bookId = book.unifiedId,
            sourceId = source.id,
            chapterIndex = chapter.index,
            chapterTitle = chapter.title,
            text = parts.joinToString("\n\n"),
            sourceUrl = chapter.url,
        )
    }

    override suspend fun checkHealth(source: NovelBookSource): NovelSourceCheckResult {
        val t0 = System.currentTimeMillis()
        return runCatching {
            val hits = search(source, "修仙", 1)
            NovelSourceCheckResult(source.id, hits.isNotEmpty(), System.currentTimeMillis() - t0, "返回 ${hits.size} 条结果", hits.size)
        }.getOrElse { err ->
            NovelSourceCheckResult(source.id, false, System.currentTimeMillis() - t0, err.message ?: "检测失败")
        }
    }

    private fun effectiveDomains(source: NovelBookSource): List<String> {
        if (source.allowedDomains.isNotEmpty()) return source.allowedDomains
        val h = NovelSecurityGuard.extractHost(source.baseUrl)
        return if (h.isNotBlank()) listOf(h) else emptyList()
    }
}
