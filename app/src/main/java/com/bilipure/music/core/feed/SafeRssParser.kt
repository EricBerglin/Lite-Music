package com.bilipure.music.core.feed

import com.bilipure.music.domain.model.BiliArticleBlock
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.safety.Safelist
import org.w3c.dom.Document
import org.w3c.dom.NodeList
import org.xml.sax.InputSource
import java.io.StringReader
import java.text.SimpleDateFormat
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

data class RawFeedEntry(
    val guid: String,
    val title: String,
    val link: String,
    val author: String,
    val pubDateSec: Long,
    val updatedDateSec: Long,
    val descriptionHtml: String,
    val contentEncodedHtml: String,
    val coverUrl: String,
    val enclosureUrl: String = "",
    val enclosureType: String = "",
    val mediaImageUrls: List<String> = emptyList(),
    val categories: List<String> = emptyList(),
)

data class ParsedRssFeed(
    val channelTitle: String,
    val channelLink: String,
    val lastBuildDateSec: Long,
    val entries: List<RawFeedEntry>,
)

/**
 * XXE-hardened RSS 2.0 + Atom 1.0 XML parser.
 * Explicitly disables DOCTYPE declarations and external XML entities for security,
 * rejects HTML error pages returned with HTTP 200, and enforces a response size ceiling.
 */
object SafeRssParser {

    const val MAX_FEED_BYTES = 4 * 1024 * 1024

    fun parseWithChannel(xmlRaw: String): ParsedRssFeed? {
        if (xmlRaw.length > MAX_FEED_BYTES) return null
        val trimmed = xmlRaw.trim().trimStart('\uFEFF')
        if (trimmed.isBlank()) return null
        // Reject HTML error/redirect/Cloudflare pages disguised as HTTP 200 feeds
        val head = trimmed.take(400).lowercase(Locale.ROOT)
        if (head.startsWith("<!doctype html") || head.startsWith("<html") || head.contains("<head>")) {
            return null
        }
        val doc = parseXmlSafely(trimmed)
        if (doc != null) {
            val rootName = doc.documentElement?.localName ?: doc.documentElement?.nodeName.orEmpty()
            return if (rootName.equals("feed", ignoreCase = true)) {
                val title = firstChildText(doc.documentElement, "title").trim()
                val link = extractAtomLink(doc.documentElement)
                val updated = parseDateToEpochSec(firstChildText(doc.documentElement, "updated"))
                ParsedRssFeed(
                    channelTitle = title,
                    channelLink = link,
                    lastBuildDateSec = updated,
                    entries = parseAtomDocument(doc),
                )
            } else if (rootName.equals("rss", ignoreCase = true) || rootName.equals("rdf", ignoreCase = true)) {
                val channels = doc.getElementsByTagName("channel")
                val chanEl = if (channels.length > 0) channels.item(0) as? org.w3c.dom.Element else null
                val title = chanEl?.let { firstChildText(it, "title").trim() }.orEmpty()
                val link = chanEl?.let { firstChildText(it, "link").trim() }.orEmpty()
                val buildDate = chanEl?.let { parseDateToEpochSec(firstChildText(it, "lastBuildDate", "pubDate")) } ?: 0L
                ParsedRssFeed(
                    channelTitle = title,
                    channelLink = link,
                    lastBuildDateSec = buildDate,
                    entries = parseRssDocument(doc),
                )
            } else {
                null
            }
        }
        val fallback = parseFallbackWithJsoupXml(trimmed)
        if (fallback.isEmpty()) return null
        return ParsedRssFeed(channelTitle = "", channelLink = "", lastBuildDateSec = 0L, entries = fallback)
    }

    fun parse(xmlRaw: String): List<RawFeedEntry> = parseWithChannel(xmlRaw)?.entries.orEmpty()

    private fun parseXmlSafely(xml: String): Document? = runCatching {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
            isXIncludeAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        }
        val builder = factory.newDocumentBuilder()
        builder.parse(InputSource(StringReader(xml)))
    }.getOrNull()

    private fun parseRssDocument(doc: Document): List<RawFeedEntry> {
        val items: NodeList = doc.getElementsByTagName("item")
        val out = ArrayList<RawFeedEntry>(items.length)
        for (i in 0 until items.length) {
            val node = items.item(i) as? org.w3c.dom.Element ?: continue
            val title = firstChildText(node, "title").trim()
            if (title.isBlank()) continue
            val link = firstChildText(node, "link").trim()
            val guid = firstChildText(node, "guid").trim().ifBlank { link }
            val author = firstChildText(node, "author", "creator").trim()
            val pubDate = parseDateToEpochSec(firstChildText(node, "pubDate", "date"))
            val updated = parseDateToEpochSec(firstChildText(node, "updated")).takeIf { it > 0L } ?: pubDate
            val desc = firstChildText(node, "description")
            val contentEncoded = firstChildText(node, "encoded", "content")
            val (encUrl, encType) = extractEnclosure(node)
            val mediaUrls = extractAllMediaImages(node)
            val thumb = firstChildText(node, "thumb", "image").trim()
                .ifBlank { encUrl.takeIf { isLikelyImage(it, encType) }.orEmpty() }
                .ifBlank { mediaUrls.firstOrNull().orEmpty() }
            val categories = allChildTexts(node, "category")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()

            out += RawFeedEntry(
                guid = guid,
                title = FeedHtmlSanitizer.stripHtmlToPlainText(title),
                link = link,
                author = author,
                pubDateSec = pubDate,
                updatedDateSec = updated,
                descriptionHtml = desc,
                contentEncodedHtml = contentEncoded,
                coverUrl = normalizeImageUrl(thumb),
                enclosureUrl = normalizeImageUrl(encUrl),
                enclosureType = encType,
                mediaImageUrls = mediaUrls.map { normalizeImageUrl(it) }.filter { it.isNotBlank() }.distinct(),
                categories = categories,
            )
        }
        return out
    }

    private fun parseAtomDocument(doc: Document): List<RawFeedEntry> {
        val entries: NodeList = doc.getElementsByTagName("entry")
        val out = ArrayList<RawFeedEntry>(entries.length)
        for (i in 0 until entries.length) {
            val node = entries.item(i) as? org.w3c.dom.Element ?: continue
            val title = firstChildText(node, "title").trim()
            if (title.isBlank()) continue
            val link = extractAtomLink(node)
            val guid = firstChildText(node, "id").trim().ifBlank { link }
            val author = extractAtomAuthor(node)
            val pubDate = parseDateToEpochSec(firstChildText(node, "published", "updated"))
            val updated = parseDateToEpochSec(firstChildText(node, "updated")).takeIf { it > 0L } ?: pubDate
            val summary = firstChildText(node, "summary")
            val content = firstChildText(node, "content")
            val thumb = extractMediaUrl(node)
            val categories = extractAtomCategories(node)

            out += RawFeedEntry(
                guid = guid,
                title = FeedHtmlSanitizer.stripHtmlToPlainText(title),
                link = link,
                author = author,
                pubDateSec = pubDate,
                updatedDateSec = updated,
                descriptionHtml = summary,
                contentEncodedHtml = content,
                coverUrl = normalizeImageUrl(thumb),
                categories = categories,
            )
        }
        return out
    }

    /**
     * Tolerant fallback via Jsoup XML parser (never resolves external entities) for feeds with minor XML quirks.
     */
    private fun parseFallbackWithJsoupXml(xml: String): List<RawFeedEntry> = runCatching {
        val doc = Jsoup.parse(xml, "", org.jsoup.parser.Parser.xmlParser())
        val rssItems = doc.select("item")
        if (rssItems.isNotEmpty()) {
            rssItems.mapNotNull { el ->
                val title = el.selectFirst("title")?.text()?.trim().orEmpty()
                if (title.isBlank()) return@mapNotNull null
                val link = el.selectFirst("link")?.text()?.trim().orEmpty()
                val guid = el.selectFirst("guid")?.text()?.trim().orEmpty().ifBlank { link }
                val author = el.selectFirst("dc|creator, creator, author")?.text()?.trim().orEmpty()
                val pub = parseDateToEpochSec(el.selectFirst("pubDate")?.text().orEmpty())
                val desc = el.selectFirst("description")?.text().orEmpty()
                val encoded = el.selectFirst("content|encoded, encoded")?.text().orEmpty()
                val thumb = el.selectFirst("thumb, image")?.text()?.trim().orEmpty()
                    .ifBlank { el.selectFirst("enclosure[url]")?.attr("url").orEmpty() }
                val cats = el.select("category").map { it.text().trim() }.filter { it.isNotBlank() }.distinct()
                RawFeedEntry(
                    guid = guid,
                    title = FeedHtmlSanitizer.stripHtmlToPlainText(title),
                    link = link,
                    author = author,
                    pubDateSec = pub,
                    updatedDateSec = pub,
                    descriptionHtml = desc,
                    contentEncodedHtml = encoded,
                    coverUrl = normalizeImageUrl(thumb),
                    categories = cats,
                )
            }
        } else {
            doc.select("entry").mapNotNull { el ->
                val title = el.selectFirst("title")?.text()?.trim().orEmpty()
                if (title.isBlank()) return@mapNotNull null
                val link = el.selectFirst("link[rel=alternate]")?.attr("href")
                    ?: el.selectFirst("link[href]")?.attr("href").orEmpty()
                val guid = el.selectFirst("id")?.text()?.trim().orEmpty().ifBlank { link }
                val author = el.selectFirst("author > name, author")?.text()?.trim().orEmpty()
                val pub = parseDateToEpochSec(el.selectFirst("published, updated")?.text().orEmpty())
                val desc = el.selectFirst("summary")?.text().orEmpty()
                val content = el.selectFirst("content")?.text().orEmpty()
                val cats = el.select("category").mapNotNull { c ->
                    c.attr("label").ifBlank { c.attr("term").ifBlank { c.text() } }.trim().takeIf { it.isNotBlank() }
                }.distinct()
                RawFeedEntry(
                    guid = guid,
                    title = FeedHtmlSanitizer.stripHtmlToPlainText(title),
                    link = link,
                    author = author,
                    pubDateSec = pub,
                    updatedDateSec = pub,
                    descriptionHtml = desc,
                    contentEncodedHtml = content,
                    coverUrl = "",
                    categories = cats,
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun firstChildText(parent: org.w3c.dom.Element, vararg localNames: String): String {
        val children = parent.childNodes
        for (target in localNames) {
            for (i in 0 until children.length) {
                val child = children.item(i) as? org.w3c.dom.Element ?: continue
                val ln = child.localName ?: child.nodeName.substringAfter(':')
                if (ln.equals(target, ignoreCase = true)) {
                    val txt = child.textContent.orEmpty()
                    if (txt.isNotBlank()) return txt
                }
            }
        }
        return ""
    }

    private fun allChildTexts(parent: org.w3c.dom.Element, localName: String): List<String> {
        val out = ArrayList<String>()
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i) as? org.w3c.dom.Element ?: continue
            val ln = child.localName ?: child.nodeName.substringAfter(':')
            if (ln.equals(localName, ignoreCase = true)) {
                out += child.textContent.orEmpty()
            }
        }
        return out
    }

    private fun extractEnclosure(parent: org.w3c.dom.Element): Pair<String, String> {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i) as? org.w3c.dom.Element ?: continue
            val ln = child.localName ?: child.nodeName.substringAfter(':')
            if (ln.equals("enclosure", ignoreCase = true)) {
                val url = child.getAttribute("url").trim()
                val type = child.getAttribute("type").trim().lowercase(Locale.ROOT)
                if (url.isNotBlank()) return url to type
            }
        }
        return "" to ""
    }

    private fun extractAllMediaImages(parent: org.w3c.dom.Element): List<String> {
        val out = ArrayList<String>()
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i) as? org.w3c.dom.Element ?: continue
            val ln = child.localName ?: child.nodeName.substringAfter(':')
            if (ln.equals("enclosure", ignoreCase = true) ||
                ln.equals("content", ignoreCase = true) ||
                ln.equals("thumbnail", ignoreCase = true)
            ) {
                val url = child.getAttribute("url").trim()
                val type = child.getAttribute("type").lowercase(Locale.ROOT)
                if (url.isNotBlank() && isLikelyImage(url, type)) {
                    out += url
                }
            }
        }
        return out
    }

    private fun isLikelyImage(url: String, mimeType: String): Boolean {
        if (mimeType.startsWith("image/")) return true
        if (mimeType.isNotBlank()) return false
        val lower = url.substringBefore('?').lowercase(Locale.ROOT)
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
            lower.endsWith(".webp") || lower.endsWith(".gif") || lower.contains("zhimg.com")
    }

    private fun extractMediaUrl(parent: org.w3c.dom.Element): String =
        extractAllMediaImages(parent).firstOrNull().orEmpty()

    private fun extractAtomLink(parent: org.w3c.dom.Element): String {
        val children = parent.childNodes
        var fallback = ""
        for (i in 0 until children.length) {
            val child = children.item(i) as? org.w3c.dom.Element ?: continue
            val ln = child.localName ?: child.nodeName.substringAfter(':')
            if (ln.equals("link", ignoreCase = true)) {
                val href = child.getAttribute("href").trim()
                if (href.isBlank()) continue
                val rel = child.getAttribute("rel").trim()
                if (rel.isBlank() || rel.equals("alternate", ignoreCase = true)) return href
                if (fallback.isBlank()) fallback = href
            }
        }
        return fallback
    }

    private fun extractAtomAuthor(parent: org.w3c.dom.Element): String {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i) as? org.w3c.dom.Element ?: continue
            val ln = child.localName ?: child.nodeName.substringAfter(':')
            if (ln.equals("author", ignoreCase = true)) {
                val name = firstChildText(child, "name").trim()
                return name.ifBlank { child.textContent.orEmpty().trim() }
            }
        }
        return ""
    }

    private fun extractAtomCategories(parent: org.w3c.dom.Element): List<String> {
        val out = ArrayList<String>()
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i) as? org.w3c.dom.Element ?: continue
            val ln = child.localName ?: child.nodeName.substringAfter(':')
            if (ln.equals("category", ignoreCase = true)) {
                val value = child.getAttribute("label").trim()
                    .ifBlank { child.getAttribute("term").trim() }
                    .ifBlank { child.textContent.orEmpty().trim() }
                if (value.isNotBlank()) out += value
            }
        }
        return out.distinct()
    }

    fun normalizeImageUrl(raw: String): String {
        val clean = raw.trim()
        if (clean.isBlank()) return ""
        return when {
            clean.startsWith("//") -> "https:$clean"
            clean.startsWith("http://") -> "https://" + clean.removePrefix("http://")
            clean.startsWith("https://") -> clean
            else -> ""
        }
    }

    fun parseDateToEpochSec(raw: String): Long {
        val clean = raw.trim()
        if (clean.isBlank()) return 0L
        // 1. ISO-8601 (Atom / JSON)
        runCatching { return OffsetDateTime.parse(clean).toEpochSecond() }
        runCatching { return ZonedDateTime.parse(clean, DateTimeFormatter.RFC_1123_DATE_TIME).toEpochSecond() }
        // 2. Common RSS RFC-822 variants
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, d MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd",
        )
        for (pat in patterns) {
            runCatching {
                val sdf = SimpleDateFormat(pat, Locale.US).apply { isLenient = true }
                val dt = sdf.parse(clean)
                if (dt != null) return dt.time / 1000L
            }
        }
        return 0L
    }
}

/**
 * Strict HTML sanitizer & native block extractor for RSS/external article HTML.
 * Removes `<script>`, `<iframe>`, `<object>`, `<embed>`, `<style>`, inline event handlers (`on*`),
 * and dangerous URI schemes (`javascript:`, `vbscript:`, `data:`).
 */
object FeedHtmlSanitizer {

    private val SAFE_LIST: Safelist = Safelist.relaxed()
        .removeTags("iframe", "script", "style", "object", "embed", "form", "input", "button")
        .addAttributes("img", "src", "alt", "title")
        .addProtocols("img", "src", "http", "https")
        .addProtocols("a", "href", "http", "https")

    private val BOILERPLATE_PATTERNS = listOf(
        Regex("#?欢迎关注爱范儿官方微信公众号.*$", setOf(RegexOption.MULTILINE)),
        Regex("文章来源：?.*?转载请注明出处.*$", setOf(RegexOption.MULTILINE)),
        Regex("点击阅读原文.*$", setOf(RegexOption.MULTILINE)),
    )

    private val TRACKING_IMAGE_KEYWORDS = listOf(
        "qrcode", "qr_code", "wechat_qr", "beacon", "pixel", "1x1", "spacer.gif", "hm.baidu.com", "doubleclick",
    )

    fun sanitizeHtml(rawHtml: String): String {
        if (rawHtml.isBlank()) return ""
        return runCatching {
            val doc = Jsoup.parseBodyFragment(rawHtml)
            for (img in doc.select("img")) {
                val best = img.attr("data-original").ifBlank {
                    img.attr("data-actualsrc").ifBlank {
                        img.attr("data-src").ifBlank { img.attr("src") }
                    }
                }.trim()
                val normalized = SafeRssParser.normalizeImageUrl(best)
                if (normalized.isNotBlank() && !best.startsWith("data:", ignoreCase = true)) {
                    img.attr("src", normalized)
                }
            }
            Jsoup.clean(doc.body().html(), SAFE_LIST)
        }.getOrDefault("")
    }

    fun stripHtmlToFullPlainText(rawHtml: String, safetyLimitChars: Int = 300_000): String {
        if (rawHtml.isBlank()) return ""
        val bounded = if (rawHtml.length > safetyLimitChars * 2) rawHtml.take(safetyLimitChars * 2) else rawHtml
        val doc = runCatching { Jsoup.parseBodyFragment(bounded) }.getOrNull() ?: return bounded.take(safetyLimitChars).trim()
        doc.select("script, style, iframe, object, embed, noscript").remove()
        doc.select("br").append("\\n")
        doc.select("p, div, h1, h2, h3, h4, h5, li, blockquote, pre").prepend("\\n\\n")
        var text = doc.text().replace("\\n", "\n")
        for (pat in BOILERPLATE_PATTERNS) {
            text = pat.replace(text, "")
        }
        val normalized = text
            .lines()
            .map { it.replace(Regex("[ \\t\\u00A0]+"), " ").trim() }
            .filter { it.isNotBlank() }
            .joinToString("\n\n")
            .trim()
        return if (normalized.length > safetyLimitChars) normalized.take(safetyLimitChars) else normalized
    }

    fun stripHtmlToPlainText(rawHtml: String, maxChars: Int = 260): String {
        if (rawHtml.isBlank()) return ""
        var text = runCatching { Jsoup.parse(rawHtml).text() }.getOrDefault(rawHtml)
        for (pat in BOILERPLATE_PATTERNS) {
            text = pat.replace(text, "")
        }
        val compact = text.replace(Regex("\\s+"), " ").trim()
        return if (compact.length > maxChars) compact.take(maxChars - 1).trimEnd() + "…" else compact
    }

    fun extractImageUrls(rawHtml: String, limit: Int = 6): List<String> {
        if (rawHtml.isBlank()) return emptyList()
        return runCatching {
            val doc = Jsoup.parse(rawHtml)
            doc.select("img").mapNotNull { img ->
                val raw = img.attr("data-original").ifBlank {
                    img.attr("data-src").ifBlank { img.attr("src") }
                }.trim()
                val normalized = SafeRssParser.normalizeImageUrl(raw)
                if (normalized.isBlank()) return@mapNotNull null
                val lower = normalized.lowercase(Locale.ROOT)
                if (TRACKING_IMAGE_KEYWORDS.any { lower.contains(it) }) return@mapNotNull null
                val w = img.attr("width").toIntOrNull()
                val h = img.attr("height").toIntOrNull()
                if ((w != null && w in 1..40) || (h != null && h in 1..40)) return@mapNotNull null
                normalized
            }.distinct().take(limit)
        }.getOrDefault(emptyList())
    }

    /**
     * Converts sanitized HTML into native Compose-ready [BiliArticleBlock]s for smooth in-app reading.
     */
    fun extractNativeBlocks(rawHtml: String, maxBlocks: Int = 800): Pair<List<BiliArticleBlock>, List<String>> {
        if (rawHtml.isBlank()) return emptyList<BiliArticleBlock>() to emptyList()
        val cleanHtml = sanitizeHtml(rawHtml)
        val doc = Jsoup.parseBodyFragment(cleanHtml)
        val blocks = ArrayList<BiliArticleBlock>()
        val images = ArrayList<String>()

        fun emitParagraphText(rawText: String) {
            var clean = rawText
            for (pat in BOILERPLATE_PATTERNS) clean = pat.replace(clean, "")
            clean = clean.replace(Regex("\\s+"), " ").trim()
            if (clean.isNotBlank()) {
                blocks += BiliArticleBlock.Paragraph(clean)
            }
        }

        fun walk(node: Node) {
            if (blocks.size >= maxBlocks) return
            when (node) {
                is TextNode -> {
                    val txt = node.text().trim()
                    if (txt.length >= 2) emitParagraphText(txt)
                }
                is Element -> {
                    when (node.tagName().lowercase(Locale.ROOT)) {
                        "h1", "h2", "h3", "h4" -> {
                            val txt = node.text().trim()
                            if (txt.isNotBlank()) blocks += BiliArticleBlock.Heading(txt)
                        }
                        "blockquote" -> {
                            val txt = node.text().trim()
                            if (txt.isNotBlank()) blocks += BiliArticleBlock.Quote(txt)
                        }
                        "hr" -> {
                            blocks += BiliArticleBlock.Divider
                        }
                        "img" -> {
                            val url = SafeRssParser.normalizeImageUrl(node.attr("src"))
                            val lower = url.lowercase(Locale.ROOT)
                            if (url.isNotBlank() && TRACKING_IMAGE_KEYWORDS.none { lower.contains(it) }) {
                                val cap = node.attr("alt").trim()
                                blocks += BiliArticleBlock.Image(url = url, caption = cap)
                                images += url
                            }
                        }
                        "p", "li", "figcaption" -> {
                            // Extract embedded images inside <p> cleanly without dropping surrounding text
                            val imgs = node.select("img")
                            val txt = node.text().trim()
                            if (txt.isNotBlank()) {
                                val prefix = if (node.tagName().equals("li", true)) "• " else ""
                                emitParagraphText(prefix + txt)
                            }
                            imgs.forEach { img ->
                                val url = SafeRssParser.normalizeImageUrl(img.attr("src"))
                                val lower = url.lowercase(Locale.ROOT)
                                if (url.isNotBlank() && TRACKING_IMAGE_KEYWORDS.none { lower.contains(it) }) {
                                    blocks += BiliArticleBlock.Image(url = url, caption = img.attr("alt").trim())
                                    images += url
                                }
                            }
                        }
                        "pre", "code" -> {
                            val txt = node.text().trim()
                            if (txt.isNotBlank()) blocks += BiliArticleBlock.Quote(txt)
                        }
                        else -> {
                            node.childNodes().forEach { walk(it) }
                        }
                    }
                }
            }
        }

        doc.body().childNodes().forEach { walk(it) }
        return blocks to images.distinct()
    }
}
