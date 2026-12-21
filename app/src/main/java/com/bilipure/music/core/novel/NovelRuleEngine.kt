package com.bilipure.music.core.novel

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.URI

/**
 * Safe Declarative Rule Engine inspired by standard CSS/Jsoup + Regex + JSONPath book source grammars:
 * - Supports standard CSS selectors (`div.book-item > a@text`, `img@src`, `a@href`, `@html`, `@attr(data-src)`).
 * - Supports common Legado-style declarative shorthands (`class.item.0@tag.a.0@text`, `id.content@html`, `tag.p@text`).
 * - Supports chained `##regex##replacement` post-processing and `||` fallback chains.
 * - Supports `$.a.b[0].c` JSONPath traversal for JSON endpoints.
 * - STRICTLY FORBIDS `<js>`, `@js:`, `java.`, or shell execution.
 */
object NovelRuleEngine {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun selectElements(html: String, baseUrl: String, listRule: String): List<Element> {
        val cleanRule = listRule.trim()
        if (cleanRule.isBlank() || NovelSecurityGuard.containsForbiddenScript(cleanRule)) return emptyList()
        val doc = Jsoup.parse(html, baseUrl)
        val alternatives = cleanRule.split("||").map { it.trim() }.filter { it.isNotBlank() }
        for (alt in alternatives) {
            val found = selectElementsFromRoot(doc, alt)
            if (found.isNotEmpty()) return found
        }
        return emptyList()
    }

    fun extractString(element: Element, rule: String, baseUrl: String = ""): String {
        val cleanRule = rule.trim()
        if (cleanRule.isBlank() || NovelSecurityGuard.containsForbiddenScript(cleanRule)) return ""
        val alternatives = cleanRule.split("||").map { it.trim() }.filter { it.isNotBlank() }
        for (alt in alternatives) {
            val value = evaluateSingleHtmlRule(element, alt, baseUrl)
            if (value.isNotBlank()) return value
        }
        return ""
    }

    fun extractStringFromHtml(html: String, baseUrl: String, rule: String): String {
        val doc = Jsoup.parse(html, baseUrl)
        return extractString(doc, rule, baseUrl)
    }

    fun extractJsonArray(rawJson: String, pathRule: String): List<JsonElement> {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return emptyList()
        val target = resolveJsonPath(root, pathRule.trim()) ?: return emptyList()
        return when (target) {
            is JsonArray -> target.toList()
            else -> listOf(target)
        }
    }

    fun extractJsonString(element: JsonElement, pathRule: String): String {
        val clean = pathRule.trim()
        if (clean.isBlank() || NovelSecurityGuard.containsForbiddenScript(clean)) return ""
        val parts = clean.split("##")
        val path = parts[0].trim()
        val resolved = resolveJsonPath(element, path)
        var text = when (resolved) {
            is JsonPrimitive -> resolved.contentOrNull.orEmpty()
            is JsonArray -> resolved.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.joinToString(" ")
            else -> ""
        }
        if (parts.size >= 2) {
            val pattern = parts[1]
            val repl = parts.getOrElse(2) { "" }
            text = runCatching { text.replace(Regex(pattern), repl) }.getOrDefault(text)
        }
        return text.trim()
    }

    fun resolveUrl(baseUrl: String, candidate: String): String {
        val c = candidate.trim()
        if (c.isBlank()) return ""
        if (c.startsWith("https://") || c.startsWith("http://")) return c
        if (c.startsWith("//")) return "https:$c"
        return runCatching { URI(baseUrl).resolve(c).toString() }.getOrDefault(c)
    }

    private fun evaluateSingleHtmlRule(root: Element, rawRule: String, baseUrl: String): String {
        val regexParts = rawRule.split("##")
        val selectorChain = regexParts[0].trim()
        val segments = selectorChain.split("@").map { it.trim() }.filter { it.isNotBlank() }
        if (segments.isEmpty()) return ""

        var current: List<Element> = listOf(root)
        var attrMode = "text"

        for ((idx, seg) in segments.withIndex()) {
            val isLast = idx == segments.lastIndex
            if (isLast && isTerminalExtractor(seg)) {
                attrMode = seg.lowercase()
                break
            }
            val next = ArrayList<Element>()
            for (el in current) {
                next += selectSegment(el, seg)
            }
            current = next
            if (current.isEmpty()) return ""
        }

        var extracted = when {
            attrMode == "text" -> current.joinToString("\n") { it.text().trim() }.trim()
            attrMode == "textnodes" -> current.joinToString("\n") { el ->
                el.textNodes().map { it.text().trim() }.filter { it.isNotBlank() }.joinToString("\n")
            }.trim()
            attrMode == "html" -> current.joinToString("\n") { it.html() }.trim()
            attrMode == "outerhtml" -> current.joinToString("\n") { it.outerHtml() }.trim()
            attrMode == "href" || attrMode == "src" -> {
                val raw = current.firstOrNull()?.attr(attrMode).orEmpty().trim()
                if (baseUrl.isNotBlank()) resolveUrl(baseUrl, raw) else raw
            }
            attrMode.startsWith("attr(") && attrMode.endsWith(")") -> {
                val attrName = attrMode.removePrefix("attr(").removeSuffix(")").trim()
                val raw = current.firstOrNull()?.attr(attrName).orEmpty().trim()
                if ((attrName.contains("src") || attrName.contains("href") || attrName.contains("url")) && baseUrl.isNotBlank()) {
                    resolveUrl(baseUrl, raw)
                } else {
                    raw
                }
            }
            else -> current.firstOrNull()?.attr(attrMode).orEmpty().trim()
        }

        if (regexParts.size >= 2) {
            val pattern = regexParts[1]
            val replacement = regexParts.getOrElse(2) { "" }
            extracted = runCatching { extracted.replace(Regex(pattern), replacement) }.getOrDefault(extracted)
        }
        return extracted.trim()
    }

    private fun isTerminalExtractor(segment: String): Boolean {
        val low = segment.lowercase()
        return low in setOf("text", "textnodes", "html", "outerhtml", "href", "src", "content", "title", "alt", "data-src", "data-original") ||
            (low.startsWith("attr(") && low.endsWith(")"))
    }

    private fun selectElementsFromRoot(root: Element, rule: String): List<Element> {
        val segments = rule.split("@").map { it.trim() }.filter { it.isNotBlank() }
        var current = listOf(root)
        for (seg in segments) {
            if (isTerminalExtractor(seg)) break
            val next = ArrayList<Element>()
            for (el in current) {
                next += selectSegment(el, seg)
            }
            current = next
            if (current.isEmpty()) break
        }
        return current
    }

    private fun selectSegment(el: Element, segment: String): List<Element> {
        // Support Legado shorthand: class.foo.0 / id.bar / tag.li.1
        val dotParts = segment.split(".")
        if (dotParts.size >= 2 && dotParts[0] in setOf("class", "id", "tag")) {
            val kind = dotParts[0]
            val target = dotParts[1]
            val index = dotParts.getOrNull(2)?.toIntOrNull()
            val matched = when (kind) {
                "class" -> el.getElementsByClass(target).toList()
                "id" -> listOfNotNull(el.getElementById(target))
                "tag" -> el.getElementsByTag(target).toList()
                else -> emptyList()
            }
            return if (index != null) {
                val resolvedIdx = if (index < 0) matched.size + index else index
                listOfNotNull(matched.getOrNull(resolvedIdx))
            } else {
                matched
            }
        }
        // Standard CSS selector with optional `.N` index suffix e.g. `ul.list > li`
        return runCatching { el.select(segment).toList() }.getOrDefault(emptyList())
    }

    private fun resolveJsonPath(root: JsonElement, rawPath: String): JsonElement? {
        val clean = rawPath.removePrefix("$").removePrefix(".")
        if (clean.isBlank()) return root
        val tokens = clean.split(".")
        var cur: JsonElement? = root
        for (tok in tokens) {
            if (cur == null) return null
            val arrayMatch = Regex("""^([A-Za-z0-9_\-]*)\[(\d+)]$""").matchEntire(tok)
            if (arrayMatch != null) {
                val field = arrayMatch.groupValues[1]
                val idx = arrayMatch.groupValues[2].toIntOrNull() ?: return null
                if (field.isNotBlank()) {
                    cur = (cur as? JsonObject)?.get(field)
                }
                cur = (cur as? JsonArray)?.getOrNull(idx)
            } else {
                cur = (cur as? JsonObject)?.get(tok)
            }
        }
        return cur
    }
}

/**
 * Cleans HTML chapter bodies into crisp, readable paragraphs and validates content quality
 * to detect empty pages, garbled mojibake, or stub anti-bot placeholders.
 */
object NovelContentParser {

    private val MULTI_BLANK_LINE = Regex("""\n{3,}""")
    private val HTML_BR = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val HTML_P_END = Regex("""</(p|div|li|h[1-6]|blockquote)>""", RegexOption.IGNORE_CASE)

    fun cleanHtmlToReadableText(rawHtml: String, replaceRegex: String = ""): String {
        if (rawHtml.isBlank()) return ""
        val pre = rawHtml
            .replace(HTML_BR, "\n")
            .replace(HTML_P_END, "\n\n")
        val doc = Jsoup.parseBodyFragment(pre)
        // Strip non-reading MediaWiki / web chrome elements cleanly
        doc.select(
            "script, style, noscript, iframe, nav, footer, header, .mw-editsection, .navbox, .ws-header, .ws-noexport, .noprint, .toc, #toc, table.headertemplate"
        ).remove()
        doc.outputSettings().prettyPrint(false)

        val rawLines = doc.body().wholeText().lines()
        val paragraphs = ArrayList<String>(rawLines.size)
        for (line in rawLines) {
            val cleaned = line
                .replace('\u00A0', ' ')
                .replace('\u3000', ' ')
                .trim()
            if (cleaned.isNotBlank()) {
                paragraphs += cleaned
            }
        }
        var result = paragraphs.joinToString("\n\n")
            .replace(MULTI_BLANK_LINE, "\n\n")
            .trim()

        if (replaceRegex.isNotBlank() && !NovelSecurityGuard.containsForbiddenScript(replaceRegex)) {
            val parts = replaceRegex.split("##")
            val pattern = parts.getOrNull(0).orEmpty()
            val repl = parts.getOrElse(1) { "" }
            if (pattern.isNotBlank()) {
                result = runCatching { result.replace(Regex(pattern), repl) }.getOrDefault(result)
            }
        }
        return result.trim()
    }

    data class QualityAssessment(
        val isUsable: Boolean,
        val qualityScore: Double,
        val reason: String = "",
    )

    fun assessContentQuality(text: String): QualityAssessment {
        val clean = text.trim()
        if (clean.length < 60) {
            return QualityAssessment(false, 0.05, "正文过短或为空")
        }
        val badChars = clean.count { it == '\uFFFD' || it == '\u0000' }
        val badRatio = badChars.toDouble() / clean.length.coerceAtLeast(1)
        if (badRatio > 0.03) {
            return QualityAssessment(false, 0.10, "正文存在明显乱码")
        }
        val paragraphs = clean.split("\n\n").map { it.trim() }.filter { it.length > 20 }
        if (paragraphs.size >= 6) {
            val uniqueRatio = paragraphs.distinct().size.toDouble() / paragraphs.size.toDouble()
            if (uniqueRatio < 0.45) {
                return QualityAssessment(false, 0.20, "正文内容异常重复")
            }
        }
        val lower = clean.lowercase()
        if (lower.contains("verify you are human") || lower.contains("cloudflare") && clean.length < 400) {
            return QualityAssessment(false, 0.05, "页面被访问验证拦截")
        }
        val lengthFactor = when {
            clean.length >= 1200 -> 1.0
            clean.length >= 400 -> 0.88
            else -> 0.72
        }
        return QualityAssessment(true, lengthFactor, "")
    }
}
