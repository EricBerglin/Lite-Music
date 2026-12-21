package com.bilipure.music.core.ebook

import com.bilipure.music.core.novel.NovelDeduplicator
import com.bilipure.music.core.novel.NovelHttpClient
import com.bilipure.music.core.novel.NovelSecurityGuard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

/**
 * Per-source health, latency, failure cooldown, and backup-URL failover manager for Ebook sources.
 */
class EbookSourceHealthManager(
    private val persist: (EbookSourceHealth) -> Unit = {},
    initial: Map<String, EbookSourceHealth> = emptyMap(),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val map = ConcurrentHashMap<String, EbookSourceHealth>().apply { putAll(initial) }

    fun get(sourceId: String): EbookSourceHealth = map[sourceId] ?: EbookSourceHealth(sourceId = sourceId)

    fun isInCooldown(sourceId: String): Boolean = get(sourceId).cooldownUntilMs > clockMs()

    fun recordSuccess(sourceId: String, latencyMs: Long, activeUrl: String) {
        val updated = EbookSourceHealth(
            sourceId = sourceId,
            lastOk = true,
            lastLatencyMs = latencyMs.coerceAtLeast(1L),
            activeUrl = activeUrl,
            consecutiveFailures = 0,
            cooldownUntilMs = 0L,
            lastError = "",
            checkedAtMs = clockMs(),
        )
        map[sourceId] = updated
        persist(updated)
    }

    fun recordFailure(sourceId: String, error: String) {
        val prev = get(sourceId)
        val fails = prev.consecutiveFailures + 1
        val cooldown = if (fails >= 2) {
            clockMs() + (30_000L shl (fails - 2).coerceAtMost(3)).coerceAtMost(240_000L)
        } else 0L
        val updated = prev.copy(
            lastOk = false,
            consecutiveFailures = fails,
            cooldownUntilMs = cooldown,
            lastError = error.take(120),
            checkedAtMs = clockMs(),
        )
        map[sourceId] = updated
        persist(updated)
    }
}

/**
 * Extensible Ebook Source Manager:
 * - Built-in live-verified public-domain & OPDS 1.2 sources + transparent Z-Library Custom Tabs entry.
 * - Supports user-added OPDS 1.2/2.0, Calibre-Web, Kavita, and trusted HTTPS sites.
 * - Strictly enforces HTTPS + SSRF guard; NEVER shares credentials across different operators.
 */
class EbookSourceManager(
    private val database: EbookLibraryDatabase,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val _sources = MutableStateFlow<List<EbookSource>>(emptyList())
    val sources: StateFlow<List<EbookSource>> = _sources.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val existing = database.loadAllSources().associateBy { it.id }.toMutableMap()
            var changed = false
            for (b in builtInSources()) {
                if (!existing.containsKey(b.id)) {
                    database.upsertSource(b)
                    existing[b.id] = b
                    changed = true
                }
            }
            _sources.value = sortSources(if (changed) database.loadAllSources() else existing.values.toList())
            loaded = true
        }
    }

    fun getById(sourceId: String): EbookSource? {
        ensureLoaded()
        return _sources.value.firstOrNull { it.id == sourceId }
    }

    fun addOrUpdateSource(source: EbookSource): Result<EbookSource> {
        ensureLoaded()
        if (!NovelSecurityGuard.isSafeRemoteUrl(source.baseUrl, requireHttps = true)) {
            return Result.failure(IllegalArgumentException("仅允许添加合法的公网 HTTPS 书库地址"))
        }
        val safeBackups = source.backupUrls.filter { NovelSecurityGuard.isSafeRemoteUrl(it, requireHttps = true) }
        val hosts = (listOf(source.baseUrl) + safeBackups).mapNotNull {
            NovelSecurityGuard.extractHost(it).takeIf { h -> h.isNotBlank() }
        }.distinct()
        val id = source.id.ifBlank {
            "ebook_src_${NovelDeduplicator.buildUnifiedId(source.name, hosts.firstOrNull().orEmpty(), source.baseUrl).removePrefix("novel_")}"
        }
        val clean = source.copy(
            id = id,
            backupUrls = safeBackups,
            allowedDomains = (source.allowedDomains + hosts).distinct(),
            updatedAtMs = System.currentTimeMillis(),
        )
        database.upsertSource(clean)
        _sources.value = sortSources(database.loadAllSources())
        return Result.success(clean)
    }

    fun toggleEnabled(sourceId: String, enabled: Boolean) {
        val cur = getById(sourceId) ?: return
        database.upsertSource(cur.copy(enabled = enabled, updatedAtMs = System.currentTimeMillis()))
        _sources.value = sortSources(database.loadAllSources())
    }

    fun updatePriority(sourceId: String, priority: Int) {
        val cur = getById(sourceId) ?: return
        database.upsertSource(cur.copy(priority = priority.coerceIn(0, 100), updatedAtMs = System.currentTimeMillis()))
        _sources.value = sortSources(database.loadAllSources())
    }

    fun deleteSource(sourceId: String): Boolean {
        val cur = getById(sourceId) ?: return false
        if (cur.isBuiltIn) return false
        database.deleteSource(sourceId)
        _sources.value = sortSources(database.loadAllSources())
        return true
    }

    fun exportJson(): String {
        ensureLoaded()
        return json.encodeToString(_sources.value)
    }

    fun importJson(raw: String): Pair<Int, List<String>> {
        ensureLoaded()
        val parsed = runCatching { json.decodeFromString<List<EbookSource>>(raw.trim()) }.getOrElse {
            val single = runCatching { json.decodeFromString<EbookSource>(raw.trim()) }.getOrNull()
            if (single != null) listOf(single) else return 0 to listOf("JSON 格式无效：${it.message}")
        }
        var okCount = 0
        val warnings = ArrayList<String>()
        for (src in parsed) {
            val res = addOrUpdateSource(src.copy(isBuiltIn = false))
            if (res.isSuccess) okCount++ else warnings += "${src.name}: ${res.exceptionOrNull()?.message}"
        }
        return okCount to warnings
    }

    private fun sortSources(list: List<EbookSource>): List<EbookSource> =
        list.sortedWith(
            compareByDescending<EbookSource> { it.enabled }
                .thenByDescending { it.priority }
                .thenBy { it.name }
        )

    companion object {
        const val SOURCE_GUTENBERG_OPDS = "builtin_ebook_gutenberg_opds"
        const val SOURCE_GUTENDEX_EBOOKS = "builtin_ebook_gutendex"
        const val SOURCE_ZLIB_OFFICIAL = "builtin_ebook_zlibrary_entry"

        fun builtInSources(): List<EbookSource> = listOf(
            EbookSource(
                id = SOURCE_GUTENBERG_OPDS,
                name = "Project Gutenberg OPDS",
                baseUrl = "https://www.gutenberg.org/ebooks/search.opds/?sort_order=downloads",
                backupUrls = listOf("https://m.gutenberg.org/ebooks.opds/"),
                searchUrlTemplate = "https://www.gutenberg.org/ebooks/search.opds/?query={{key}}",
                type = EbookSourceType.OPDS_1_2,
                enabled = true,
                priority = 95,
                supportsSearch = true,
                supportsDirectDownload = true,
                requiresExternalBrowser = false,
                isBuiltIn = true,
                licenseNote = "Project Gutenberg 官方 OPDS 1.2 公共领域电子书目录（允许直接下载 EPUB/TXT）",
                allowedDomains = listOf("www.gutenberg.org", "m.gutenberg.org", "gutenberg.org"),
            ),
            EbookSource(
                id = SOURCE_GUTENDEX_EBOOKS,
                name = "Gutendex 公版电子书库",
                baseUrl = "https://gutendex.com/books/",
                searchUrlTemplate = "https://gutendex.com/books/?search={{key}}",
                type = EbookSourceType.PUBLIC_DOMAIN_API,
                enabled = true,
                priority = 90,
                supportsSearch = true,
                supportsDirectDownload = true,
                requiresExternalBrowser = false,
                isBuiltIn = true,
                licenseNote = "79,800+ 公版电子书（含 444 部中文公版与大量计算机/历史/哲学/科学名著，支持 EPUB 下载）",
                allowedDomains = listOf("gutendex.com", "www.gutenberg.org", "gutenberg.org"),
            ),
            EbookSource(
                id = SOURCE_ZLIB_OFFICIAL,
                name = "Z-Library（原站 Custom Tabs）",
                baseUrl = "https://z-lib.by/",
                type = EbookSourceType.OFFICIAL_WEBSITE,
                enabled = true,
                priority = 70,
                supportsSearch = false,
                supportsDirectDownload = false,
                requiresExternalBrowser = true,
                isBuiltIn = true,
                licenseNote = "原站访问入口：应用不收集账号密码、不代理登录、不绕过限制；自行下载后可通过「打开方式/本地导入」阅读。",
                diagnosticNote = "2026-12-20 实测 z-lib.by 返回 HTTP 503 且无官方公开第三方 API/OPDS；由用户在 Custom Tabs 中自行访问。",
                allowedDomains = listOf("z-lib.by"),
            ),
        )
    }
}
