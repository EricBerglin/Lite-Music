package com.bilipure.music.core.feed.zhihu

import com.bilipure.music.core.feed.SafeRssParser
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.safety.Safelist
import java.util.Locale

/**
 * Lossless, security-hardened HTML sanitizer & rich block parser tailored for Zhihu content:
 * - Resolves lazy-loaded Zhihu images (`data-original`, `data-actualsrc`, `data-src`) BEFORE sanitization
 *   so valid high-resolution images are NEVER stripped!
 * - Preserves exact DOM order of interleaved text & images inside `<p>` / `<figure>` / `<div>`.
 * - Preserves headings, quotes, ordered/unordered lists, bold, italic, inline code, and `<pre><code>` blocks.
 * - Strictly removes `<script>`, `<iframe>`, `<object>`, `<embed>`, `<style>`, forms, and `javascript:` URIs.
 * - Never truncates normal articles/answers; applies only an explicit safety cap (1.5 MB HTML / 1,500 blocks).
 */
object ZhihuHtmlBlockParser {

    const val MAX_SAFE_HTML_CHARS = 1_500_000
    const val MAX_SAFE_BLOCKS = 1_500

    private val SAFE_ZHIHU_LIST: Safelist = Safelist.relaxed()
        .removeTags("iframe", "script", "style", "object", "embed", "form", "input", "button", "noscript")
        .addTags("figure", "figcaption", "section", "article", "hr")
        .addAttributes("img", "src", "alt", "title", "data-original", "data-actualsrc", "data-src")
        .addAttributes("code", "class")
        .addProtocols("img", "src", "http", "https")
        .addProtocols("a", "href", "http", "https")

    private val TRACKING_IMAGE_KEYWORDS = listOf(
        "qrcode", "qr_code", "wechat_qr", "beacon", "pixel", "1x1", "spacer.gif", "hm.baidu.com", "doubleclick",
    )

    private val BOILERPLATE_PATTERNS = listOf(
        Regex("查看知乎讨论\\s*$"),
        Regex("点击查看原文\\s*$"),
        Regex("阅读原文\\s*$"),
    )

    /**
     * Promotes Zhihu lazy-load image attributes (`data-original`, `data-actualsrc`, `data-src`)
     * into `src` before running Jsoup.clean, eliminating silent image loss on Zhihu HTML.
     */
    fun sanitizePreservingFullContent(rawHtml: String): String {
        if (rawHtml.isBlank()) return ""
        val bounded = if (rawHtml.length > MAX_SAFE_HTML_CHARS) {
            rawHtml.take(MAX_SAFE_HTML_CHARS)
        } else {
            rawHtml
        }
        return runCatching {
            val doc = Jsoup.parseBodyFragment(bounded)
            doc.select("script, style, iframe, object, embed, noscript, form").remove()
            for (img in doc.select("img")) {
                val best = pickBestImageUrl(img)
                if (best.isNotBlank()) {
                    img.attr("src", best)
                } else {
                    img.remove()
                }
            }
            Jsoup.clean(doc.body().html(), SAFE_ZHIHU_LIST)
        }.getOrDefault("")
    }

    /**
     * Extracts complete, untruncated plain text with natural paragraph breaks preserved.
     * NEVER caps at 240 or 480 characters.
     */
    fun htmlToFullPlainText(rawHtml: String): String {
        if (rawHtml.isBlank()) return ""
        val parsed = parseRichBlocks(rawHtml)
        if (parsed.first.isEmpty()) {
            return runCatching { Jsoup.parse(rawHtml).text().trim() }.getOrDefault(rawHtml.trim())
        }
        return parsed.first.mapNotNull { block ->
            when (block) {
                is ZhihuRichBlock.Heading -> block.text
                is ZhihuRichBlock.Paragraph -> block.plainText
                is ZhihuRichBlock.Quote -> block.text
                is ZhihuRichBlock.ListItem -> {
                    val prefix = if (block.ordered) "${block.index}. " else "• "
                    prefix + block.plainText
                }
                is ZhihuRichBlock.CodeBlock -> block.code
                is ZhihuRichBlock.Image -> null
                ZhihuRichBlock.Divider -> null
            }
        }.filter { it.isNotBlank() }.joinToString("\n\n")
    }

    /**
     * Converts sanitized HTML or plain multi-paragraph text into ordered [ZhihuRichBlock]s + distinct image URLs.
     */
    fun parseRichBlocks(
        rawHtmlOrText: String,
        maxBlocks: Int = MAX_SAFE_BLOCKS,
    ): Pair<List<ZhihuRichBlock>, List<String>> {
        if (rawHtmlOrText.isBlank()) return emptyList<ZhihuRichBlock>() to emptyList()

        // Plain text fast path (preserves natural paragraphs without mangling whitespace)
        if (!rawHtmlOrText.contains('<') || !rawHtmlOrText.contains('>')) {
            val paragraphs = rawHtmlOrText
                .replace("\r\n", "\n")
                .split(Regex("\n{2,}|\n"))
                .map { cleanTextLine(it) }
                .filter { it.isNotBlank() }
                .take(maxBlocks)
                .map { ZhihuRichBlock.Paragraph(listOf(ZhihuInlineSpan(it))) }
            return paragraphs to emptyList()
        }

        val cleanHtml = sanitizePreservingFullContent(rawHtmlOrText)
        if (cleanHtml.isBlank()) return emptyList<ZhihuRichBlock>() to emptyList()

        val doc = Jsoup.parseBodyFragment(cleanHtml)
        val blocks = ArrayList<ZhihuRichBlock>()
        val images = ArrayList<String>()

        fun emitImage(img: Element, explicitCaption: String = "") {
            if (blocks.size >= maxBlocks) return
            val url = pickBestImageUrl(img)
            if (url.isBlank()) return
            val lower = url.lowercase(Locale.ROOT)
            if (TRACKING_IMAGE_KEYWORDS.any { lower.contains(it) }) return
            val w = img.attr("width").toIntOrNull()
            val h = img.attr("height").toIntOrNull()
            if ((w != null && w in 1..36) || (h != null && h in 1..36)) return
            val cap = explicitCaption.ifBlank { img.attr("alt").trim() }
            blocks += ZhihuRichBlock.Image(url = url, caption = cap)
            images += url
        }

        fun emitParagraphSpans(spans: List<ZhihuInlineSpan>) {
            if (blocks.size >= maxBlocks) return
            val normalized = normalizeSpans(spans)
            if (normalized.isNotEmpty()) {
                blocks += ZhihuRichBlock.Paragraph(normalized)
            }
        }

        fun emitMixedInlineContainer(container: Element) {
            val buffer = ArrayList<ZhihuInlineSpan>()

            fun flushBuffer() {
                if (buffer.isNotEmpty()) {
                    emitParagraphSpans(buffer.toList())
                    buffer.clear()
                }
            }

            fun collectInline(node: Node, bold: Boolean, italic: Boolean, code: Boolean, link: String) {
                if (blocks.size >= maxBlocks) return
                when (node) {
                    is TextNode -> {
                        val txt = node.text().replace('\u00A0', ' ')
                        if (txt.isNotEmpty()) {
                            buffer += ZhihuInlineSpan(txt, bold = bold, italic = italic, code = code, linkUrl = link)
                        }
                    }
                    is Element -> {
                        when (node.tagName().lowercase(Locale.ROOT)) {
                            "br" -> flushBuffer()
                            "img" -> {
                                flushBuffer()
                                emitImage(node)
                            }
                            "strong", "b" -> node.childNodes().forEach { collectInline(it, true, italic, code, link) }
                            "em", "i" -> node.childNodes().forEach { collectInline(it, bold, true, code, link) }
                            "code" -> node.childNodes().forEach { collectInline(it, bold, italic, true, link) }
                            "a" -> {
                                val href = node.attr("href").trim()
                                node.childNodes().forEach { collectInline(it, bold, italic, code, href.ifBlank { link }) }
                            }
                            else -> node.childNodes().forEach { collectInline(it, bold, italic, code, link) }
                        }
                    }
                }
            }

            container.childNodes().forEach { collectInline(it, false, false, false, "") }
            flushBuffer()
        }

        fun collectListItemSpans(li: Element): Pair<List<ZhihuInlineSpan>, List<Element>> {
            val spans = ArrayList<ZhihuInlineSpan>()
            val imgs = ArrayList<Element>()
            fun rec(node: Node, bold: Boolean, italic: Boolean, code: Boolean, link: String) {
                when (node) {
                    is TextNode -> {
                        val t = node.text().replace('\u00A0', ' ')
                        if (t.isNotEmpty()) spans += ZhihuInlineSpan(t, bold, italic, code, link)
                    }
                    is Element -> when (node.tagName().lowercase(Locale.ROOT)) {
                        "img" -> imgs += node
                        "strong", "b" -> node.childNodes().forEach { rec(it, true, italic, code, link) }
                        "em", "i" -> node.childNodes().forEach { rec(it, bold, true, code, link) }
                        "code" -> node.childNodes().forEach { rec(it, bold, italic, true, link) }
                        "a" -> {
                            val href = node.attr("href").trim()
                            node.childNodes().forEach { rec(it, bold, italic, code, href.ifBlank { link }) }
                        }
                        "ul", "ol" -> Unit // nested lists walked separately
                        else -> node.childNodes().forEach { rec(it, bold, italic, code, link) }
                    }
                }
            }
            li.childNodes().forEach { rec(it, false, false, false, "") }
            return normalizeSpans(spans) to imgs
        }

        fun walk(node: Node) {
            if (blocks.size >= maxBlocks) return
            when (node) {
                is TextNode -> {
                    val txt = cleanTextLine(node.text())
                    if (txt.length >= 2) {
                        blocks += ZhihuRichBlock.Paragraph(listOf(ZhihuInlineSpan(txt)))
                    }
                }
                is Element -> {
                    when (val tag = node.tagName().lowercase(Locale.ROOT)) {
                        "h1", "h2", "h3", "h4", "h5" -> {
                            val txt = cleanTextLine(node.text())
                            if (txt.isNotBlank()) {
                                val lvl = tag.removePrefix("h").toIntOrNull() ?: 2
                                blocks += ZhihuRichBlock.Heading(txt, level = lvl)
                            }
                        }
                        "blockquote" -> {
                            val txt = cleanTextLine(node.text())
                            if (txt.isNotBlank()) {
                                blocks += ZhihuRichBlock.Quote(txt)
                            }
                        }
                        "pre" -> {
                            val codeEl = node.selectFirst("code")
                            val codeText = (codeEl?.wholeText() ?: node.wholeText()).trimEnd()
                            val lang = codeEl?.className().orEmpty()
                                .substringAfter("language-", "")
                                .substringBefore(' ')
                                .trim()
                            if (codeText.isNotBlank()) {
                                blocks += ZhihuRichBlock.CodeBlock(codeText, language = lang)
                            }
                        }
                        "hr" -> {
                            blocks += ZhihuRichBlock.Divider
                        }
                        "figure" -> {
                            val cap = cleanTextLine(node.selectFirst("figcaption")?.text().orEmpty())
                            val imgs = node.select("img")
                            if (imgs.isNotEmpty()) {
                                imgs.forEachIndexed { i, img ->
                                    emitImage(img, if (i == imgs.lastIndex) cap else "")
                                }
                            } else if (cap.isNotBlank()) {
                                blocks += ZhihuRichBlock.Quote(cap)
                            }
                        }
                        "img" -> {
                            emitImage(node)
                        }
                        "ul", "ol" -> {
                            val ordered = tag == "ol"
                            val startNum = node.attr("start").toIntOrNull() ?: 1
                            var idx = startNum
                            for (child in node.children()) {
                                if (blocks.size >= maxBlocks) break
                                if (child.tagName().equals("li", ignoreCase = true)) {
                                    val (spans, imgs) = collectListItemSpans(child)
                                    if (spans.isNotEmpty()) {
                                        blocks += ZhihuRichBlock.ListItem(ordered = ordered, index = idx, segments = spans)
                                        idx++
                                    }
                                    imgs.forEach { emitImage(it) }
                                    child.children().filter {
                                        it.tagName().equals("ul", true) || it.tagName().equals("ol", true)
                                    }.forEach { walk(it) }
                                } else {
                                    walk(child)
                                }
                            }
                        }
                        "p" -> {
                            emitMixedInlineContainer(node)
                        }
                        "figcaption" -> {
                            val txt = cleanTextLine(node.text())
                            if (txt.isNotBlank()) blocks += ZhihuRichBlock.Quote(txt)
                        }
                        else -> {
                            // Container (div, section, article, span, etc.):
                            // if it contains only inline nodes (no block children), emit cleanly as a paragraph
                            val hasBlockChildren = node.children().any {
                                it.tagName().lowercase(Locale.ROOT) in BLOCK_TAGS
                            }
                            if (!hasBlockChildren && (node.text().isNotBlank() || node.select("img").isNotEmpty())) {
                                emitMixedInlineContainer(node)
                            } else {
                                node.childNodes().forEach { walk(it) }
                            }
                        }
                    }
                }
            }
        }

        doc.body().childNodes().forEach { walk(it) }
        return blocks to images.distinct()
    }

    fun extractAllImageUrls(rawHtml: String, limit: Int = 60): List<String> {
        if (rawHtml.isBlank()) return emptyList()
        return runCatching {
            val doc = Jsoup.parseBodyFragment(rawHtml)
            doc.select("img").mapNotNull { img ->
                val url = pickBestImageUrl(img)
                if (url.isBlank()) return@mapNotNull null
                val lower = url.lowercase(Locale.ROOT)
                if (TRACKING_IMAGE_KEYWORDS.any { lower.contains(it) }) return@mapNotNull null
                val w = img.attr("width").toIntOrNull()
                val h = img.attr("height").toIntOrNull()
                if ((w != null && w in 1..36) || (h != null && h in 1..36)) return@mapNotNull null
                url
            }.distinct().take(limit)
        }.getOrDefault(emptyList())
    }

    private fun pickBestImageUrl(img: Element): String {
        val candidates = listOf(
            img.attr("data-original"),
            img.attr("data-actualsrc"),
            img.attr("data-src"),
            img.attr("src"),
        )
        for (raw in candidates) {
            val clean = raw.trim()
            if (clean.isBlank() || clean.startsWith("data:", ignoreCase = true)) continue
            val norm = SafeRssParser.normalizeImageUrl(clean)
            if (norm.isNotBlank()) return norm
        }
        return ""
    }

    private fun cleanTextLine(raw: String): String {
        var text = raw.replace('\u00A0', ' ').replace(Regex("\\s+"), " ").trim()
        for (pat in BOILERPLATE_PATTERNS) {
            text = pat.replace(text, "").trim()
        }
        return text
    }

    private fun normalizeSpans(raw: List<ZhihuInlineSpan>): List<ZhihuInlineSpan> {
        if (raw.isEmpty()) return emptyList()
        val merged = ArrayList<ZhihuInlineSpan>(raw.size)
        for (seg in raw) {
            val collapsed = seg.text.replace(Regex("\\s+"), " ")
            if (collapsed.isEmpty()) continue
            val prev = merged.lastOrNull()
            if (prev != null && prev.bold == seg.bold && prev.italic == seg.italic &&
                prev.code == seg.code && prev.linkUrl == seg.linkUrl
            ) {
                merged[merged.lastIndex] = prev.copy(text = prev.text + collapsed)
            } else {
                merged += seg.copy(text = collapsed)
            }
        }
        // Trim outer leading/trailing spaces & strip trailing boilerplate
        if (merged.isEmpty()) return emptyList()
        merged[0] = merged[0].copy(text = merged[0].text.trimStart())
        merged[merged.lastIndex] = merged[merged.lastIndex].copy(text = merged[merged.lastIndex].text.trimEnd())
        val filtered = merged.filter { it.text.isNotEmpty() }
        val joined = filtered.joinToString("") { it.text }.trim()
        if (joined.isBlank() || BOILERPLATE_PATTERNS.any { it.matches(joined) }) return emptyList()
        return filtered
    }

    private val BLOCK_TAGS = setOf(
        "p", "div", "section", "article", "h1", "h2", "h3", "h4", "h5", "h6",
        "blockquote", "pre", "ul", "ol", "li", "figure", "figcaption", "hr", "table",
    )
}
