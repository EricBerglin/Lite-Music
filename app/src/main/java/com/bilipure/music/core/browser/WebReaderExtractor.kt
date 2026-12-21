package com.bilipure.music.core.browser

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/**
 * Clean native Readability-style HTML article extractor for MikuMiku Browser's Reading Mode.
 * Operates strictly on the already-rendered public page DOM (never bypasses paywalls or logins).
 * Pure Kotlin + Jsoup (100% JVM unit-testable!).
 */
object WebReaderExtractor {

    private val NOISE_SELECTORS = listOf(
        "script", "style", "noscript", "iframe", "svg", "canvas", "form",
        "nav", "header", "footer", "aside", "button", "input", "select",
        ".ad", ".ads", ".advert", ".advertisement", ".banner", ".sidebar",
        ".related", ".recommend", ".comment", ".comments", "#comments",
        ".share", ".social", ".cookie", ".modal", ".popup",
    )

    fun extractFromHtml(html: String, sourceUrl: String, fallbackTitle: String = ""): WebReaderArticle? {
        if (html.isBlank()) return null
        val doc = runCatching { Jsoup.parse(html, sourceUrl) }.getOrNull() ?: return null

        val title = doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("h1")?.text()?.trim()?.takeIf { it.length in 2..140 }
            ?: doc.title().trim().ifBlank { fallbackTitle }
            ?: return null

        val author = doc.selectFirst("meta[name=author]")?.attr("content")?.trim()
            ?: doc.selectFirst("[rel=author], .author, .byline")?.text()?.trim().orEmpty()

        val siteName = doc.selectFirst("meta[property=og:site_name]")?.attr("content")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: BrowserUrlHandler.extractHost(sourceUrl)

        val leadImage = doc.selectFirst("meta[property=og:image]")?.attr("abs:content")?.trim()
            ?.takeIf { BrowserUrlHandler.isSafeWebUrl(it) }
            .orEmpty()

        // Strip noise nodes on a cloned body
        val body = doc.body()?.clone() ?: return null
        NOISE_SELECTORS.forEach { sel ->
            runCatching { body.select(sel).remove() }
        }

        val container = selectBestArticleContainer(body) ?: body
        val paragraphs = extractCleanParagraphs(container)
        if (paragraphs.isEmpty() || paragraphs.sumOf { it.length } < 60) {
            return null
        }

        return WebReaderArticle(
            url = sourceUrl,
            title = title,
            author = author.take(60),
            siteName = siteName.take(40),
            leadImageUrl = leadImage,
            paragraphs = paragraphs,
        )
    }

    private fun selectBestArticleContainer(body: Element): Element? {
        // Prefer semantic <article> or <main> if it has substantial text
        val semantic = body.select("article, main, [role=main], .article-content, .post-content, .entry-content, .RichContent-inner")
        val bestSemantic = semantic.maxByOrNull { scoreElement(it) }
        if (bestSemantic != null && scoreElement(bestSemantic) >= 120) {
            return bestSemantic
        }
        // Fallback to highest-scoring div/section
        return body.select("div, section")
            .maxByOrNull { scoreElement(it) }
            ?.takeIf { scoreElement(it) >= 80 }
    }

    private fun scoreElement(el: Element): Int {
        val pTextLen = el.select("p").sumOf { it.text().trim().length }
        val ownLen = el.text().trim().length
        val linkLen = el.select("a").sumOf { it.text().trim().length }
        val linkRatio = if (ownLen > 0) linkLen.toDouble() / ownLen.toDouble() else 1.0
        if (linkRatio > 0.45) return 0
        val pCount = el.select("p").count { it.text().trim().length >= 20 }
        return pTextLen + pCount * 35
    }

    private fun extractCleanParagraphs(container: Element): List<String> {
        val out = LinkedHashSet<String>()
        val blocks = container.select("h2, h3, h4, p, blockquote, li")
        blocks.forEach { el ->
            val text = el.text().replace(Regex("\\s+"), " ").trim()
            if (text.length >= 12) {
                val prefix = when (el.tagName().lowercase()) {
                    "h2", "h3", "h4" -> "## "
                    "blockquote" -> "> "
                    "li" -> "• "
                    else -> ""
                }
                out += (prefix + text)
            }
        }
        if (out.isEmpty()) {
            container.text().split('\n', '。').map { it.trim() }
                .filter { it.length >= 15 }
                .take(80)
                .forEach { out += it }
        }
        return out.take(250).toList()
    }
}
