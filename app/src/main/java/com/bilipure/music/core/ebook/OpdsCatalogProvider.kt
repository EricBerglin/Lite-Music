package com.bilipure.music.core.ebook

import com.bilipure.music.core.novel.NovelHttpClient
import com.bilipure.music.core.novel.NovelRuleEngine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.net.URLEncoder

/**
 * Standards-compliant OPDS 1.2 (Atom XML), OPDS 2.0 (JSON), Calibre-Web, Kavita,
 * and Gutendex Public Domain Ebook Catalog Provider:
 * - Strictly enforces HTTPS + SSRF via [NovelHttpClient] (cookie-free, no Bilibili credentials!).
 * - Preserves distinct formats/editions in [EbookItem.versions] instead of collapsing them.
 * - Supports automatic backup URL failover for verified same-operator sources.
 */
class OpdsCatalogProvider(
    private val http: NovelHttpClient,
    private val healthManager: EbookSourceHealthManager,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun fetchCatalog(
        source: EbookSource,
        category: EbookCategory? = null,
        page: Int = 1,
    ): List<EbookItem> {
        if (source.requiresExternalBrowser) return emptyList()
        if (source.type == EbookSourceType.PUBLIC_DOMAIN_API) {
            return fetchGutendex(source, query = null, category = category, page = page)
        }
        val urlsToTry = buildCandidateUrls(source, category)
        var lastError: Throwable? = null
        for (url in urlsToTry) {
            val t0 = System.currentTimeMillis()
            val res = runCatching {
                http.get(url, allowedDomains = source.allowedDomains, timeoutMs = 15_000L)
            }
            if (res.isSuccess) {
                val resp = res.getOrThrow()
                val body = resp.decodeText("UTF-8")
                val parsed = parseOpdsResponse(source, body, resp.finalUrl, resp.contentType)
                healthManager.recordSuccess(source.id, System.currentTimeMillis() - t0, resp.finalUrl)
                return parsed
            } else {
                lastError = res.exceptionOrNull()
            }
        }
        healthManager.recordFailure(source.id, lastError?.message ?: "OPDS 目录拉取失败")
        throw lastError ?: IllegalStateException("无法连接书库 ${source.name}")
    }

    suspend fun search(
        source: EbookSource,
        query: String,
        page: Int = 1,
    ): List<EbookItem> {
        val clean = query.trim()
        if (clean.isBlank() || source.requiresExternalBrowser || !source.supportsSearch) return emptyList()
        if (source.type == EbookSourceType.PUBLIC_DOMAIN_API) {
            return fetchGutendex(source, query = clean, category = null, page = page)
        }
        val template = source.searchUrlTemplate.ifBlank {
            if (source.baseUrl.contains("?")) "${source.baseUrl}&query={{key}}" else "${source.baseUrl}?query={{key}}"
        }
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val targetUrl = template.replace("{{key}}", encoded).replace("{{page}}", page.coerceAtLeast(1).toString())
        val t0 = System.currentTimeMillis()
        return runCatching {
            val resp = http.get(targetUrl, allowedDomains = source.allowedDomains, timeoutMs = 15_000L)
            val items = parseOpdsResponse(source, resp.decodeText("UTF-8"), resp.finalUrl, resp.contentType)
            healthManager.recordSuccess(source.id, System.currentTimeMillis() - t0, resp.finalUrl)
            items
        }.getOrElse { err ->
            healthManager.recordFailure(source.id, err.message ?: "搜索失败")
            emptyList()
        }
    }

    /**
     * Resolves acquisition links for OPDS entries whose detail/download URLs sit behind a subsection OPDS feed
     * (such as Project Gutenberg `/ebooks/1342.opds`).
     */
    suspend fun enrichOpdsDetail(source: EbookSource, item: EbookItem): EbookItem {
        if (item.downloadUrl.isNotBlank() || !item.sourcePageUrl.endsWith(".opds")) return item
        return runCatching {
            val resp = http.get(item.sourcePageUrl, allowedDomains = source.allowedDomains, timeoutMs = 12_000L)
            val subItems = parseOpds12Atom(source, resp.decodeText("UTF-8"), resp.finalUrl)
            val versions = ArrayList<EbookVersion>()
            for (sub in subItems) {
                versions += sub.versions
                if (sub.downloadUrl.isNotBlank() && versions.none { it.downloadUrl == sub.downloadUrl }) {
                    versions += EbookVersion(
                        format = sub.format,
                        downloadUrl = sub.downloadUrl,
                        sourceId = source.id,
                        sourceName = source.name,
                    )
                }
            }
            val preferred = versions.firstOrNull { it.format == EbookFormat.EPUB }
                ?: versions.firstOrNull { it.format == EbookFormat.PDF }
                ?: versions.firstOrNull { it.format == EbookFormat.TXT }
                ?: versions.firstOrNull()
            item.copy(
                downloadUrl = preferred?.downloadUrl ?: item.downloadUrl,
                format = preferred?.format ?: item.format,
                versions = (item.versions + versions).distinctBy { it.downloadUrl },
            )
        }.getOrDefault(item)
    }

    suspend fun testConnection(source: EbookSource): EbookSourceTestResult {
        if (source.requiresExternalBrowser) {
            val t0 = System.currentTimeMillis()
            return runCatching {
                val resp = http.get(source.baseUrl, allowedDomains = source.allowedDomains, timeoutMs = 8_000L)
                EbookSourceTestResult(source.id, true, resp.latencyMs, resp.finalUrl, "原站可直连（HTTP ${resp.code}），支持 Custom Tabs 打开")
            }.getOrElse { err ->
                EbookSourceTestResult(source.id, false, System.currentTimeMillis() - t0, source.baseUrl, "原站当前连接受限：${err.message}")
            }
        }
        val t0 = System.currentTimeMillis()
        return runCatching {
            val list = fetchCatalog(source, null, 1)
            val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            EbookSourceTestResult(
                sourceId = source.id,
                ok = list.isNotEmpty(),
                latencyMs = dt,
                testedUrl = healthManager.get(source.id).activeUrl.ifBlank { source.baseUrl },
                message = if (list.isNotEmpty()) "连接正常，解析到 ${list.size} 本电子书" else "目录为空",
                sampleCount = list.size,
            )
        }.getOrElse { err ->
            EbookSourceTestResult(source.id, false, System.currentTimeMillis() - t0, source.baseUrl, err.message ?: "连接失败")
        }
    }

    fun parseOpdsResponse(
        source: EbookSource,
        rawText: String,
        baseUrl: String,
        contentType: String = "",
    ): List<EbookItem> {
        val trimmed = rawText.trimStart()
        return if (trimmed.startsWith("{") || contentType.contains("json", ignoreCase = true)) {
            parseOpds20Json(source, trimmed, baseUrl)
        } else {
            parseOpds12Atom(source, trimmed, baseUrl)
        }
    }

    /**
     * Parses standard OPDS 1.2 Atom XML (`<feed>` / `<entry>` / acquisition links / dcterms metadata).
     */
    fun parseOpds12Atom(source: EbookSource, xmlText: String, baseUrl: String): List<EbookItem> {
        val doc = Jsoup.parse(xmlText, baseUrl, Parser.xmlParser())
        val entries = doc.select("entry")
        val out = ArrayList<EbookItem>(entries.size)

        for (entry in entries) {
            val title = entry.selectFirst("title")?.text()?.trim().orEmpty()
            if (title.isBlank()) continue
            val authors = entry.select("author > name").map { it.text().trim() }.filter { it.isNotBlank() }
            val author = authors.joinToString(" / ")
            val summary = Jsoup.parse(
                entry.selectFirst("summary")?.text().orEmpty().ifBlank { entry.selectFirst("content")?.text().orEmpty() }
            ).text().trim()
            val publisher = entry.selectFirst("dcterms|publisher, publisher")?.text()?.trim().orEmpty()
            val issued = entry.selectFirst("dcterms|issued, published, updated")?.text()?.trim().orEmpty().take(10)
            val language = entry.selectFirst("dcterms|language, language")?.text()?.trim().orEmpty()
            val rawId = entry.selectFirst("dcterms|identifier, id")?.text()?.trim().orEmpty()
            val isbn = Regex("""\b(97[89]\d{10}|\d{9}[\dXx])\b""").find(rawId.replace("-", ""))?.groupValues?.getOrNull(1).orEmpty()
            val categoriesRaw = entry.select("category").joinToString(" ") { it.attr("label").ifBlank { it.attr("term") } }

            var coverUrl = ""
            var detailUrl = ""
            val versions = ArrayList<EbookVersion>()

            for (link in entry.select("link")) {
                val rel = link.attr("rel").lowercase()
                val type = link.attr("type").lowercase()
                val rawHref = link.attr("href").trim()
                if (rawHref.isBlank() || rawHref.startsWith("data:")) continue
                val href = NovelRuleEngine.resolveUrl(baseUrl, rawHref)

                when {
                    rel.contains("opds-spec.org/image") || type.startsWith("image/") -> {
                        if (coverUrl.isBlank() || !rel.contains("thumbnail")) coverUrl = href
                    }
                    rel.contains("opds-spec.org/acquisition") -> {
                        val fmt = EbookFormat.fromFileNameOrMime(href, type)
                        if (fmt != EbookFormat.UNKNOWN) {
                            versions += EbookVersion(
                                format = fmt,
                                downloadUrl = href,
                                language = language,
                                publisher = publisher,
                                year = issued.take(4),
                                sourceId = source.id,
                                sourceName = source.name,
                            )
                        }
                    }
                    rel == "subsection" || type.contains("opds-catalog") -> {
                        if (detailUrl.isBlank()) detailUrl = href
                    }
                    rel == "alternate" && type.contains("html") -> {
                        if (detailUrl.isBlank()) detailUrl = href
                    }
                }
            }

            // Skip pure navigation folder entries that have neither author nor acquisition link nor book .opds link
            val looksLikeBookSubsection = detailUrl.matches(Regex(""".*/ebooks/\d+\.opds$"""))
            if (versions.isEmpty() && author.isBlank() && !looksLikeBookSubsection) continue

            // For Gutenberg `/ebooks/1342.opds` entries, synthesize canonical public-domain EPUB & cover URLs cleanly
            val gutenbergId = Regex("""/ebooks/(\d+)\.opds$""").find(detailUrl)?.groupValues?.getOrNull(1)
            if (gutenbergId != null) {
                if (coverUrl.isBlank()) {
                    coverUrl = "https://www.gutenberg.org/cache/epub/$gutenbergId/pg$gutenbergId.cover.medium.jpg"
                }
                if (versions.isEmpty()) {
                    versions += EbookVersion(
                        format = EbookFormat.EPUB,
                        downloadUrl = "https://www.gutenberg.org/ebooks/$gutenbergId.epub3.images",
                        language = language.ifBlank { "en" },
                        sourceId = source.id,
                        sourceName = source.name,
                    )
                    versions += EbookVersion(
                        format = EbookFormat.TXT,
                        downloadUrl = "https://www.gutenberg.org/cache/epub/$gutenbergId/pg$gutenbergId.txt",
                        language = language.ifBlank { "en" },
                        sourceId = source.id,
                        sourceName = source.name,
                    )
                }
            }

            val preferred = versions.firstOrNull { it.format == EbookFormat.EPUB }
                ?: versions.firstOrNull { it.format == EbookFormat.PDF }
                ?: versions.firstOrNull { it.format == EbookFormat.TXT }
                ?: versions.firstOrNull()

            val stableId = "opds_${source.id}_${(rawId.ifBlank { "$title:$author" }).hashCode().toUInt().toString(16)}"
            out += EbookItem(
                id = stableId,
                sourceId = source.id,
                sourceName = source.name,
                title = title,
                author = author.ifBlank { "佚名" },
                publisher = publisher,
                publishedDate = issued,
                isbn = isbn,
                language = language,
                description = summary,
                coverUrl = coverUrl,
                category = EbookCategory.fromRaw("$title $categoriesRaw $summary"),
                format = preferred?.format ?: EbookFormat.EPUB,
                sourcePageUrl = if (gutenbergId != null) "https://www.gutenberg.org/ebooks/$gutenbergId" else detailUrl,
                downloadUrl = preferred?.downloadUrl.orEmpty(),
                licenseNote = source.licenseNote,
                versions = versions.distinctBy { "${it.format}:${it.downloadUrl}" },
            )
        }
        return out
    }

    /**
     * Parses standard OPDS 2.0 JSON (`publications`, `metadata`, `images`, `links`).
     */
    fun parseOpds20Json(source: EbookSource, jsonText: String, baseUrl: String): List<EbookItem> {
        val root = runCatching { json.parseToJsonElement(jsonText).jsonObject }.getOrNull() ?: return emptyList()
        val pubs = root["publications"]?.jsonArray ?: return emptyList()
        val out = ArrayList<EbookItem>(pubs.size)

        for (el in pubs) {
            val obj = runCatching { el.jsonObject }.getOrNull() ?: continue
            val meta = obj["metadata"]?.jsonObject ?: continue
            val title = meta.str("title")
            if (title.isBlank()) continue
            val author = meta["author"]?.let { aEl ->
                runCatching {
                    aEl.jsonArray.mapNotNull { it.jsonObject.str("name").takeIf { n -> n.isNotBlank() } }.joinToString(" / ")
                }.getOrElse {
                    runCatching { aEl.jsonObject.str("name") }.getOrElse { aEl.jsonPrimitive.contentOrNull.orEmpty() }
                }
            }.orEmpty()
            val publisher = meta.str("publisher")
            val published = meta.str("published").take(10)
            val language = meta.str("language")
            val desc = meta.str("description")
            val ident = meta.str("identifier")
            val isbn = Regex("""\b(97[89]\d{10}|\d{9}[\dXx])\b""").find(ident.replace("-", ""))?.groupValues?.getOrNull(1).orEmpty()

            val coverUrl = obj["images"]?.jsonArray.orEmpty().firstNotNullOfOrNull { imgEl ->
                imgEl.jsonObject.str("href").takeIf { it.isNotBlank() }?.let { NovelRuleEngine.resolveUrl(baseUrl, it) }
            }.orEmpty()

            val versions = obj["links"]?.jsonArray.orEmpty().mapNotNull { lEl ->
                val lObj = runCatching { lEl.jsonObject }.getOrNull() ?: return@mapNotNull null
                val rel = lObj.str("rel").lowercase()
                val type = lObj.str("type").lowercase()
                val href = lObj.str("href").takeIf { it.isNotBlank() }?.let { NovelRuleEngine.resolveUrl(baseUrl, it) }
                    ?: return@mapNotNull null
                if (!rel.contains("acquisition") && !type.contains("epub") && !type.contains("pdf")) return@mapNotNull null
                val fmt = EbookFormat.fromFileNameOrMime(href, type)
                if (fmt == EbookFormat.UNKNOWN) return@mapNotNull null
                EbookVersion(fmt, href, language = language, publisher = publisher, year = published.take(4), sourceId = source.id, sourceName = source.name)
            }
            val preferred = versions.firstOrNull { it.format == EbookFormat.EPUB } ?: versions.firstOrNull()
            out += EbookItem(
                id = "opds2_${source.id}_${(ident.ifBlank { "$title:$author" }).hashCode().toUInt().toString(16)}",
                sourceId = source.id,
                sourceName = source.name,
                title = title,
                author = author.ifBlank { "佚名" },
                publisher = publisher,
                publishedDate = published,
                isbn = isbn,
                language = language,
                description = desc,
                coverUrl = coverUrl,
                category = EbookCategory.fromRaw("$title $desc"),
                format = preferred?.format ?: EbookFormat.EPUB,
                downloadUrl = preferred?.downloadUrl.orEmpty(),
                licenseNote = source.licenseNote,
                versions = versions,
            )
        }
        return out
    }

    private suspend fun fetchGutendex(
        source: EbookSource,
        query: String?,
        category: EbookCategory?,
        page: Int,
    ): List<EbookItem> {
        val params = ArrayList<String>()
        if (!query.isNullOrBlank()) params += "search=${URLEncoder.encode(query, "UTF-8")}"
        if (category != null && category.opdsQueryTopic.isNotBlank()) {
            params += "topic=${URLEncoder.encode(category.opdsQueryTopic, "UTF-8")}"
        }
        params += "page=${page.coerceAtLeast(1)}"
        val url = "https://gutendex.com/books/?${params.joinToString("&")}"
        val t0 = System.currentTimeMillis()
        val resp = http.get(url, allowedDomains = source.allowedDomains, timeoutMs = 18_000L)
        val root = json.parseToJsonElement(resp.decodeText("UTF-8")).jsonObject
        val arr = root["results"]?.jsonArray.orEmpty()
        healthManager.recordSuccess(source.id, System.currentTimeMillis() - t0, resp.finalUrl)

        return arr.mapNotNull { el ->
            val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.longOrNull?.toString() ?: return@mapNotNull null
            val title = obj.str("title")
            if (title.isBlank()) return@mapNotNull null
            val author = obj["authors"]?.jsonArray.orEmpty()
                .mapNotNull { it.jsonObject.str("name").takeIf { n -> n.isNotBlank() } }
                .joinToString(" / ")
                .ifBlank { "佚名" }
            val langs = obj["languages"]?.jsonArray.orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }.joinToString(",")
            val summaries = obj["summaries"]?.jsonArray.orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }
            val subjects = obj["subjects"]?.jsonArray.orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }
            val dlCount = obj["download_count"]?.jsonPrimitive?.longOrNull
            val formats = obj["formats"]?.jsonObject ?: JsonObject(emptyMap())
            val cover = formats.str("image/jpeg").replace("http://", "https://")

            val versions = ArrayList<EbookVersion>()
            formats.entries.forEach { (mime, vEl) ->
                val link = vEl.jsonPrimitive.contentOrNull.orEmpty().replace("http://", "https://")
                if (link.isBlank() || link.endsWith(".zip")) return@forEach
                val fmt = when {
                    mime.contains("epub") -> EbookFormat.EPUB
                    mime.contains("pdf") -> EbookFormat.PDF
                    mime.startsWith("text/plain") -> EbookFormat.TXT
                    else -> EbookFormat.UNKNOWN
                }
                if (fmt != EbookFormat.UNKNOWN && versions.none { it.format == fmt }) {
                    versions += EbookVersion(fmt, link, language = langs, sourceId = source.id, sourceName = source.name)
                }
            }
            val pref = versions.firstOrNull { it.format == EbookFormat.EPUB } ?: versions.firstOrNull()
            EbookItem(
                id = "gutendex_$id",
                sourceId = source.id,
                sourceName = source.name,
                title = title,
                author = author,
                language = langs,
                description = summaries.firstOrNull().orEmpty().ifBlank { subjects.take(3).joinToString(" · ") },
                coverUrl = cover,
                category = category ?: EbookCategory.fromRaw("$title ${subjects.joinToString(" ")}"),
                format = pref?.format ?: EbookFormat.EPUB,
                sourcePageUrl = "https://www.gutenberg.org/ebooks/$id",
                downloadUrl = pref?.downloadUrl.orEmpty(),
                downloadCount = dlCount,
                licenseNote = source.licenseNote,
                versions = versions,
            )
        }
    }

    private fun buildCandidateUrls(source: EbookSource, category: EbookCategory?): List<String> {
        if (category != null && category.opdsQueryTopic.isNotBlank() && source.searchUrlTemplate.isNotBlank()) {
            val qUrl = source.searchUrlTemplate.replace("{{key}}", URLEncoder.encode(category.opdsQueryTopic, "UTF-8"))
            return listOf(qUrl, source.baseUrl)
        }
        return (listOf(source.baseUrl) + source.backupUrls).distinct()
    }

    private fun JsonObject.str(key: String): String =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull.orEmpty().trim() }.getOrDefault("")
}
