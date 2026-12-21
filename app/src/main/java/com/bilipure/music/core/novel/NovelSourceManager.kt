package com.bilipure.music.core.novel

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Manages built-in open-access book sources, transparent external reference diagnostics,
 * and user-imported declarative JSON book sources (including safe Legado-compatible JSON import/export & rollback).
 */
class NovelSourceManager(
    private val database: NovelDatabase,
    private val http: NovelHttpClient,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val _sources = MutableStateFlow<List<NovelBookSource>>(emptyList())
    val sources: StateFlow<List<NovelBookSource>> = _sources.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val existing = database.loadAllSources().associateBy { it.id }.toMutableMap()
            var changed = false
            for (builtin in builtInSources()) {
                if (!existing.containsKey(builtin.id)) {
                    database.upsertSource(builtin)
                    existing[builtin.id] = builtin
                    changed = true
                }
            }
            _sources.value = sortSources(if (changed) database.loadAllSources() else existing.values.toList())
            loaded = true
        }
    }

    fun getEnabledSearchSources(): List<NovelBookSource> {
        ensureLoaded()
        return _sources.value.filter { it.enabled && it.supportsSearch && it.type != NovelSourceType.EXTERNAL_REFERENCE }
    }

    fun getSourceById(sourceId: String): NovelBookSource? {
        ensureLoaded()
        return _sources.value.firstOrNull { it.id == sourceId }
    }

    fun toggleSourceEnabled(sourceId: String, enabled: Boolean) {
        ensureLoaded()
        val current = getSourceById(sourceId) ?: return
        // External diagnostic reference sites with broken TLS / verification gates cannot be enabled for scraping
        val safeEnabled = if (current.type == NovelSourceType.EXTERNAL_REFERENCE) false else enabled
        val updated = current.copy(enabled = safeEnabled, updatedAtMs = System.currentTimeMillis())
        database.upsertSource(updated)
        _sources.value = sortSources(database.loadAllSources())
    }

    fun updateSourceGroup(sourceId: String, newGroup: String) {
        ensureLoaded()
        val current = getSourceById(sourceId) ?: return
        val updated = current.copy(
            group = newGroup.trim().ifBlank { "默认分组" },
            updatedAtMs = System.currentTimeMillis(),
        )
        database.upsertSource(updated)
        _sources.value = sortSources(database.loadAllSources())
    }

    fun deleteSource(sourceId: String): Boolean {
        ensureLoaded()
        val current = getSourceById(sourceId) ?: return false
        if (current.isBuiltIn) return false
        database.deleteSource(sourceId)
        _sources.value = sortSources(database.loadAllSources())
        return true
    }

    fun rollbackSource(sourceId: String): NovelBookSource? {
        ensureLoaded()
        val restored = database.rollbackSource(sourceId)
        if (restored != null) {
            _sources.value = sortSources(database.loadAllSources())
        }
        return restored
    }

    fun exportSourcesJson(sourceIds: Set<String>? = null): String {
        ensureLoaded()
        val list = _sources.value.filter { sourceIds == null || it.id in sourceIds }
        return json.encodeToString(list)
    }

    /**
     * Imports declarative book sources from either MikuMiku JSON or standard Legado-style JSON.
     * - STRICTLY validates HTTPS URLs and rejects private/local IPs.
     * - STRICTLY rejects sources containing `<js>`, `@js:`, or `java.` scripts and reports clear warnings!
     */
    fun importFromJsonText(rawText: String): NovelSourceImportResult {
        ensureLoaded()
        val trimmed = rawText.trim()
        if (trimmed.isBlank()) {
            return NovelSourceImportResult(emptyList(), listOf("导入内容为空"))
        }
        val element = runCatching { json.parseToJsonElement(trimmed) }.getOrElse {
            return NovelSourceImportResult(emptyList(), listOf("JSON 格式解析失败：${it.message}"))
        }
        val objects = when (element) {
            is JsonArray -> element.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
            is JsonObject -> listOf(element)
            else -> emptyList()
        }
        if (objects.isEmpty()) {
            return NovelSourceImportResult(emptyList(), listOf("未检测到有效的书源 JSON 对象"))
        }

        val imported = ArrayList<NovelBookSource>()
        val warnings = ArrayList<String>()

        for ((index, obj) in objects.withIndex()) {
            val parsed = parseBookSourceObject(obj, index)
            if (parsed.second != null) {
                warnings += parsed.second!!
                continue
            }
            val src = parsed.first ?: continue
            val existing = getSourceById(src.id)
            val versioned = if (existing != null) {
                src.copy(ruleVersion = existing.ruleVersion + 1, updatedAtMs = System.currentTimeMillis())
            } else {
                src
            }
            database.upsertSource(versioned)
            imported += versioned
        }
        if (imported.isNotEmpty()) {
            _sources.value = sortSources(database.loadAllSources())
        }
        return NovelSourceImportResult(imported = imported, skippedWarnings = warnings)
    }

    suspend fun importFromHttpsUrl(rawUrl: String): NovelSourceImportResult = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (!NovelSecurityGuard.isSafeRemoteUrl(url, requireHttps = true)) {
            return@withContext NovelSourceImportResult(
                emptyList(),
                listOf("仅允许通过安全的公网 HTTPS 链接导入书源规则"),
            )
        }
        val resp = runCatching {
            http.get(
                url = url,
                timeoutMs = 12_000L,
                maxBytes = NovelSecurityGuard.MAX_RULE_IMPORT_BYTES,
            )
        }.getOrElse { err ->
            return@withContext NovelSourceImportResult(
                emptyList(),
                listOf("下载规则失败：${err.message ?: "网络异常"}"),
            )
        }
        importFromJsonText(resp.decodeText("UTF-8"))
    }

    private fun parseBookSourceObject(obj: JsonObject, index: Int): Pair<NovelBookSource?, String?> {
        // 1. Try native MikuMiku NovelBookSource format first
        if (obj.containsKey("baseUrl") && obj.containsKey("id")) {
            val native = runCatching { json.decodeFromJsonElement(NovelBookSource.serializer(), obj) }.getOrNull()
            if (native != null) {
                val err = validateDeclarativeSource(native)
                return if (err != null) null to "${native.name}: $err" else native.copy(isBuiltIn = false) to null
            }
        }

        // 2. Parse Legado-compatible declarative JSON schema (`bookSourceUrl`, `bookSourceName`, `ruleSearch`, ...)
        val name = obj.strVal("bookSourceName").ifBlank { obj.strVal("name") }
        val baseUrl = obj.strVal("bookSourceUrl").ifBlank { obj.strVal("baseUrl") }.trimEnd('/')
        if (name.isBlank() || baseUrl.isBlank()) {
            return null to "第 ${index + 1} 条缺少书源名称或基础域名"
        }
        if (!NovelSecurityGuard.isSafeRemoteUrl(baseUrl, requireHttps = true)) {
            return null to "$name：仅支持公网 HTTPS 域名（已拦截非 HTTPS 或内网地址）"
        }

        val searchObj = obj["ruleSearch"] as? JsonObject
        val infoObj = obj["ruleBookInfo"] as? JsonObject
        val tocObj = obj["ruleToc"] as? JsonObject
        val contentObj = obj["ruleContent"] as? JsonObject

        val searchUrl = obj.strVal("searchUrl")
        val searchRule = if (searchUrl.isNotBlank() && searchObj != null) {
            NovelSearchRule(
                urlTemplate = searchUrl,
                listSelector = searchObj.strVal("bookList"),
                titleRule = searchObj.strVal("name"),
                authorRule = searchObj.strVal("author"),
                bookUrlRule = searchObj.strVal("bookUrl"),
                coverUrlRule = searchObj.strVal("coverUrl"),
                introRule = searchObj.strVal("intro"),
                categoryRule = searchObj.strVal("kind"),
                latestChapterRule = searchObj.strVal("lastChapter"),
            )
        } else null

        val bookInfoRule = infoObj?.let {
            NovelBookInfoRule(
                titleRule = it.strVal("name"),
                authorRule = it.strVal("author"),
                coverUrlRule = it.strVal("coverUrl"),
                introRule = it.strVal("intro"),
                categoryRule = it.strVal("kind"),
                latestChapterRule = it.strVal("lastChapter"),
                tocUrlRule = it.strVal("tocUrl"),
            )
        }

        val tocRule = tocObj?.let {
            NovelTocRule(
                chapterListSelector = it.strVal("chapterList"),
                chapterNameRule = it.strVal("chapterName"),
                chapterUrlRule = it.strVal("chapterUrl"),
                nextTocUrlRule = it.strVal("nextTocUrl"),
            )
        }

        val contentRule = contentObj?.let {
            NovelContentRule(
                contentRule = it.strVal("content"),
                nextContentUrlRule = it.strVal("nextContentUrl"),
                replaceRegex = it.strVal("replaceRegex"),
            )
        }

        val host = NovelSecurityGuard.extractHost(baseUrl)
        val source = NovelBookSource(
            id = "custom_${NovelDeduplicator.buildUnifiedId(name, host, baseUrl).removePrefix("novel_")}",
            name = name,
            baseUrl = baseUrl,
            group = obj.strVal("bookSourceGroup").ifBlank { "用户导入" },
            type = NovelSourceType.DECLARATIVE_RULE,
            enabled = obj["enabled"]?.jsonPrimitive?.booleanOrNull ?: true,
            supportsSearch = searchRule != null,
            supportsExplore = false,
            supportsContent = contentRule != null && !contentRule.contentRule.isBlank(),
            allowOfflineCache = true,
            charset = obj.strVal("charset").ifBlank { "UTF-8" },
            allowedDomains = listOfNotNull(host.takeIf { it.isNotBlank() }),
            searchRule = searchRule,
            bookInfoRule = bookInfoRule,
            tocRule = tocRule,
            contentRule = contentRule,
            isBuiltIn = false,
            licenseNote = "用户自主导入的声明式书源规则",
        )

        val err = validateDeclarativeSource(source)
        return if (err != null) null to "$name：$err" else source to null
    }

    private fun validateDeclarativeSource(src: NovelBookSource): String? {
        if (!NovelSecurityGuard.isSafeRemoteUrl(src.baseUrl, requireHttps = true)) {
            return "基础域名必须为合法公网 HTTPS 地址"
        }
        val allRuleStrings = listOfNotNull(
            src.searchRule?.urlTemplate,
            src.searchRule?.listSelector,
            src.searchRule?.titleRule,
            src.searchRule?.authorRule,
            src.searchRule?.bookUrlRule,
            src.bookInfoRule?.titleRule,
            src.bookInfoRule?.introRule,
            src.bookInfoRule?.tocUrlRule,
            src.tocRule?.chapterListSelector,
            src.tocRule?.chapterNameRule,
            src.tocRule?.chapterUrlRule,
            src.contentRule?.contentRule,
            src.contentRule?.nextContentUrlRule,
            src.contentRule?.replaceRegex,
        )
        if (allRuleStrings.any { NovelSecurityGuard.containsForbiddenScript(it) }) {
            return "包含 <js> / @js: 等动态脚本，出于安全策略拒绝执行（仅支持声明式 CSS/正则/JSONPath 规则）"
        }
        return null
    }

    private fun sortSources(list: List<NovelBookSource>): List<NovelBookSource> {
        return list.sortedWith(
            compareBy<NovelBookSource> {
                when (it.type) {
                    NovelSourceType.WIKISOURCE_API -> 0
                    NovelSourceType.GUTENDEX_API -> 1
                    NovelSourceType.DECLARATIVE_RULE -> 2
                    NovelSourceType.LOCAL_FILE -> 3
                    NovelSourceType.EXTERNAL_REFERENCE -> 4
                }
            }.thenByDescending { it.enabled }.thenBy { it.name }
        )
    }

    private fun JsonObject.strVal(key: String): String =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull.orEmpty().trim() }.getOrDefault("")

    companion object {
        const val SOURCE_WIKISOURCE_ZH = "builtin_wikisource_zh"
        const val SOURCE_GUTENBERG_ZH = "builtin_gutenberg_zh"
        const val SOURCE_GUTENBERG_WORLD = "builtin_gutenberg_world"
        const val SOURCE_REF_NCJJJZ = "ref_ncjjjz"
        const val SOURCE_REF_SHU9999 = "ref_shu9999"
        const val SOURCE_REF_66LAI = "ref_66lai"
        const val SOURCE_REF_22BIQU = "ref_22biqu"

        fun builtInSources(): List<NovelBookSource> = listOf(
            NovelBookSource(
                id = SOURCE_WIKISOURCE_ZH,
                name = "维基文库 · 中文名著",
                baseUrl = "https://zh.wikisource.org",
                group = "公版与开放书库",
                type = NovelSourceType.WIKISOURCE_API,
                enabled = true,
                supportsSearch = true,
                supportsExplore = true,
                supportsContent = true,
                allowOfflineCache = true,
                allowedDomains = listOf("zh.wikisource.org", "upload.wikimedia.org"),
                isBuiltIn = true,
                licenseNote = "公版作品 / CC BY-SA 4.0（维基媒体官方公开 API）",
            ),
            NovelBookSource(
                id = SOURCE_GUTENBERG_ZH,
                name = "古登堡计划 · 中文公版",
                baseUrl = "https://gutendex.com",
                group = "公版与开放书库",
                type = NovelSourceType.GUTENDEX_API,
                enabled = true,
                supportsSearch = true,
                supportsExplore = true,
                supportsContent = true,
                allowOfflineCache = true,
                allowedDomains = listOf("gutendex.com", "www.gutenberg.org", "gutenberg.org"),
                isBuiltIn = true,
                licenseNote = "Project Gutenberg 公共领域公版图书",
            ),
            NovelBookSource(
                id = SOURCE_GUTENBERG_WORLD,
                name = "Project Gutenberg · 世界名著",
                baseUrl = "https://gutendex.com",
                group = "公版与开放书库",
                type = NovelSourceType.GUTENDEX_API,
                enabled = true,
                supportsSearch = true,
                supportsExplore = true,
                supportsContent = true,
                allowOfflineCache = true,
                allowedDomains = listOf("gutendex.com", "www.gutenberg.org", "gutenberg.org"),
                isBuiltIn = true,
                licenseNote = "Project Gutenberg 79,000+ 公共领域英文/多语种原版书",
            ),
            // Transparent diagnostic reference entries for the 4 probed user sites (auto-disabled per security & compliance)
            NovelBookSource(
                id = SOURCE_REF_66LAI,
                name = "66lai（仅外站打开）",
                baseUrl = "https://www.66lai.com",
                group = "不可直连参考站",
                type = NovelSourceType.EXTERNAL_REFERENCE,
                enabled = false,
                supportsSearch = false,
                supportsExplore = false,
                supportsContent = false,
                allowOfflineCache = false,
                isBuiltIn = true,
                externalOnlyReason = "联网实测：章节页跳转至 /user/verify.html 校验页且版权授权不明，已自动停用抓取（可点击在浏览器中打开）。",
            ),
            NovelBookSource(
                id = SOURCE_REF_SHU9999,
                name = "shu9999（仅外站打开）",
                baseUrl = "https://shu9999.com/%E7%AC%94%E8%B6%A3%E9%98%8102/",
                group = "不可直连参考站",
                type = NovelSourceType.EXTERNAL_REFERENCE,
                enabled = false,
                supportsSearch = false,
                supportsExplore = false,
                supportsContent = false,
                allowOfflineCache = false,
                isBuiltIn = true,
                externalOnlyReason = "联网实测：页面整页经过 JS 动态解码（html_b/atob）且授权不明，禁止执行不明脚本，已自动停用。",
            ),
            NovelBookSource(
                id = SOURCE_REF_NCJJJZ,
                name = "ncjjjz（TLS 异常已停用）",
                baseUrl = "https://www.ncjjjz.com",
                group = "不可直连参考站",
                type = NovelSourceType.EXTERNAL_REFERENCE,
                enabled = false,
                supportsSearch = false,
                supportsExplore = false,
                supportsContent = false,
                allowOfflineCache = false,
                isBuiltIn = true,
                externalOnlyReason = "联网实测：HTTPS 握手异常（SSL UNEXPECTED_EOF），严格禁止关闭证书校验，已自动停用。",
            ),
            NovelBookSource(
                id = SOURCE_REF_22BIQU,
                name = "22biqu（域名停放已停用）",
                baseUrl = "https://www.22biqu.com",
                group = "不可直连参考站",
                type = NovelSourceType.EXTERNAL_REFERENCE,
                enabled = false,
                supportsSearch = false,
                supportsExplore = false,
                supportsContent = false,
                allowOfflineCache = false,
                isBuiltIn = true,
                externalOnlyReason = "联网实测：当前返回 Namecheap 域名停放页，已不再提供小说服务，已自动停用。",
            ),
        )
    }
}
