package com.bilipure.music.core.browser

import java.net.URI
import java.net.URLEncoder
import java.util.Locale

/**
 * Smart omnibox URL/search classifier, scheme security validator, and sensitive-page guard.
 * Pure Kotlin (100% JVM unit-testable without Android dependencies).
 */
object BrowserUrlHandler {

    private val IPV4_REGEX = Regex("^(\\d{1,3}\\.){3}\\d{1,3}(:\\d{1,5})?(/.*)?$")
    private val DOMAIN_REGEX = Regex(
        "^(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\\.)+[a-zA-Z]{2,24}(?::\\d{1,5})?(?:/.*)?$"
    )
    private val LOCALHOST_REGEX = Regex("^localhost(?::\\d{1,5})?(?:/.*)?$", RegexOption.IGNORE_CASE)

    private val DANGEROUS_SCHEMES = setOf(
        "javascript",
        "file",
        "content",
        "data",
        "vbscript",
        "blob",
        "about",
    )

    private val EXTERNAL_APP_SCHEMES = setOf(
        "intent",
        "tel",
        "mailto",
        "sms",
        "market",
        "alipays",
        "alipay",
        "weixin",
        "wechat",
        "mqqapi",
        "tbopen",
        "tmall",
        "bilibili",
        "zhihu",
        "snssdk1128",
        "orpheus",
        "baiduboxapp",
        "kazumi",
    )

    private val SENSITIVE_HOST_KEYWORDS = listOf(
        "alipay", "wechatpay", "wxpay", "paypal", "stripe", "unionpay",
        "bank", "icbc", "cmbchina", "ccb.com", "abchina", "boc.cn", "spdb",
        "accounts.google", "appleid.apple", "login.", "passport.", "signin.", "oauth.", "sso.", "auth.",
    )

    private val SENSITIVE_PATH_KEYWORDS = listOf(
        "/login", "/signin", "/sign-in", "/oauth", "/checkout", "/pay", "/payment",
        "/cashier", "/billing", "/password", "/account/security", "/wallet", "/transfer",
    )

    sealed class ResolvedInput {
        data class NavigateUrl(val url: String) : ResolvedInput()
        data class SearchQuery(val query: String, val searchUrl: String) : ResolvedInput()
        data class Blocked(val reason: String) : ResolvedInput()
    }

    /**
     * Classifies omnibox input into a safe URL, search query URL, or blocked dangerous scheme.
     */
    fun resolveOmniboxInput(
        rawInput: String,
        engine: BrowserSearchEngine = BrowserSearchEngine.BING,
        customSearchTemplate: String = engine.searchUrlTemplate,
    ): ResolvedInput {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return ResolvedInput.NavigateUrl(BrowserTab.ABOUT_HOME_URL)
        }
        if (trimmed.equals(BrowserTab.ABOUT_HOME_URL, ignoreCase = true)) {
            return ResolvedInput.NavigateUrl(BrowserTab.ABOUT_HOME_URL)
        }

        // Check explicit scheme
        val colonIdx = trimmed.indexOf(':')
        if (colonIdx > 0 && trimmed.substring(0, colonIdx).all { it.isLetterOrDigit() || it == '+' || it == '-' || it == '.' }) {
            val scheme = trimmed.substring(0, colonIdx).lowercase(Locale.ROOT)
            if (scheme == "http" || scheme == "https") {
                return ResolvedInput.NavigateUrl(trimmed)
            }
            if (scheme in DANGEROUS_SCHEMES) {
                return ResolvedInput.Blocked("已拦截不安全的协议：$scheme:")
            }
            // Bare host:port like localhost:8080 or example.com:8443
            if (LOCALHOST_REGEX.matches(trimmed) || IPV4_REGEX.matches(trimmed) || DOMAIN_REGEX.matches(trimmed)) {
                val prefix = if (LOCALHOST_REGEX.matches(trimmed) || IPV4_REGEX.matches(trimmed)) "http://" else "https://"
                return ResolvedInput.NavigateUrl(prefix + trimmed)
            }
            return ResolvedInput.Blocked("不支持直接打开协议：$scheme:")
        }

        // No whitespace -> check if bare domain / IP / localhost
        if (!trimmed.any { it.isWhitespace() }) {
            if (LOCALHOST_REGEX.matches(trimmed) || IPV4_REGEX.matches(trimmed)) {
                return ResolvedInput.NavigateUrl("http://$trimmed")
            }
            if (DOMAIN_REGEX.matches(trimmed)) {
                return ResolvedInput.NavigateUrl("https://$trimmed")
            }
        }

        // Otherwise treat as search query
        val template = if (engine == BrowserSearchEngine.CUSTOM && customSearchTemplate.contains("%s")) {
            customSearchTemplate.trim()
        } else {
            engine.searchUrlTemplate
        }
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val finalUrl = if (template.contains("%s")) {
            template.replace("%s", encoded)
        } else {
            "$template$encoded"
        }
        return ResolvedInput.SearchQuery(query = trimmed, searchUrl = finalUrl)
    }

    fun isSafeWebUrl(url: String?): Boolean {
        val clean = url?.trim().orEmpty()
        return clean.startsWith("https://", ignoreCase = true) || clean.startsWith("http://", ignoreCase = true)
    }

    fun isExternalAppScheme(url: String?): Boolean {
        val clean = url?.trim().orEmpty()
        val colonIdx = clean.indexOf(':')
        if (colonIdx <= 0) return false
        val scheme = clean.substring(0, colonIdx).lowercase(Locale.ROOT)
        if (scheme == "http" || scheme == "https") return false
        return scheme in EXTERNAL_APP_SCHEMES || scheme !in DANGEROUS_SCHEMES
    }

    fun extractScheme(url: String?): String {
        val clean = url?.trim().orEmpty()
        val idx = clean.indexOf(':')
        return if (idx > 0) clean.substring(0, idx).lowercase(Locale.ROOT) else ""
    }

    fun extractHost(url: String?): String {
        val clean = url?.trim().orEmpty()
        if (clean.isBlank() || clean == BrowserTab.ABOUT_HOME_URL) return ""
        return runCatching {
            URI(clean).host?.lowercase(Locale.ROOT)?.removePrefix("www.").orEmpty()
        }.getOrElse {
            clean.removePrefix("https://").removePrefix("http://")
                .substringBefore('/').substringBefore('?').substringBefore(':')
                .lowercase(Locale.ROOT).removePrefix("www.")
        }
    }

    fun extractRawHost(url: String?): String {
        val clean = url?.trim().orEmpty()
        if (clean.isBlank() || clean == BrowserTab.ABOUT_HOME_URL) return ""
        return runCatching {
            URI(clean).host?.lowercase(Locale.ROOT).orEmpty()
        }.getOrElse { "" }
    }

    fun securityStateForUrl(url: String?, hasSslError: Boolean = false): BrowserSecurityState {
        val clean = url?.trim().orEmpty()
        return when {
            clean.isBlank() || clean == BrowserTab.ABOUT_HOME_URL -> BrowserSecurityState.HOME
            hasSslError -> BrowserSecurityState.SSL_ERROR
            clean.startsWith("https://", ignoreCase = true) -> BrowserSecurityState.SECURE_HTTPS
            clean.startsWith("http://", ignoreCase = true) -> BrowserSecurityState.INSECURE_HTTP
            else -> BrowserSecurityState.INSECURE_HTTP
        }
    }

    /**
     * Strict privacy guard for the AI Webpage Assistant:
     * Never allows uploading login, account, OAuth, banking, payment, or private local pages to any AI model.
     */
    fun isSensitivePageForAi(url: String?, title: String = ""): Boolean {
        val clean = url?.trim().orEmpty()
        if (!isSafeWebUrl(clean)) return true
        val lowerUrl = clean.lowercase(Locale.ROOT)
        val rawHost = extractRawHost(clean)
        if (rawHost.isBlank() || rawHost == "localhost" || rawHost.startsWith("127.") || rawHost.startsWith("192.168.") || rawHost.startsWith("10.")) {
            return true
        }
        if (SENSITIVE_HOST_KEYWORDS.any { rawHost.contains(it) }) return true
        val path = runCatching { URI(clean).path?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
        if (SENSITIVE_PATH_KEYWORDS.any { path.contains(it) }) return true
        val lowerTitle = title.lowercase(Locale.ROOT)
        val sensitiveTitleTerms = listOf("登录", "收银台", "支付", "付款", "密码", "验证码", "银行", "checkout", "sign in", "log in", "payment")
        if (sensitiveTitleTerms.any { lowerTitle.contains(it) }) return true
        if (lowerUrl.contains("token=") || lowerUrl.contains("password=") || lowerUrl.contains("secret=")) return true
        return false
    }

    /**
     * Generates a clean safe filename from URL and Content-Disposition header.
     */
    fun resolveDownloadFileName(
        url: String,
        contentDisposition: String? = null,
        mimeType: String? = null,
    ): String {
        // 1. Try filename*=UTF-8''... or filename="..."
        val disp = contentDisposition.orEmpty()
        val utf8Match = Regex("filename\\*=UTF-8''([^;\\r\\n]+)", RegexOption.IGNORE_CASE).find(disp)
        val rawName = when {
            utf8Match != null -> runCatching {
                java.net.URLDecoder.decode(utf8Match.groupValues[1].trim(), "UTF-8")
            }.getOrDefault(utf8Match.groupValues[1].trim())
            else -> {
                val plainMatch = Regex("filename=\"?([^\";\\r\\n]+)\"?", RegexOption.IGNORE_CASE).find(disp)
                if (plainMatch != null) {
                    plainMatch.groupValues[1].trim()
                } else {
                    val pathSeg = runCatching { URI(url).path.orEmpty() }.getOrDefault("")
                        .substringAfterLast('/')
                        .substringBefore('?')
                        .trim()
                    runCatching { java.net.URLDecoder.decode(pathSeg, "UTF-8") }.getOrDefault(pathSeg)
                }
            }
        }
        val cleaned = rawName
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_")
            .trim()
            .take(120)
            .ifBlank { "download_${System.currentTimeMillis()}" }

        if (cleaned.contains('.')) return cleaned
        val ext = when (mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)) {
            "application/epub+zip" -> ".epub"
            "application/pdf" -> ".pdf"
            "text/plain" -> ".txt"
            "image/jpeg" -> ".jpg"
            "image/png" -> ".png"
            "image/webp" -> ".webp"
            "application/zip" -> ".zip"
            "application/vnd.android.package-archive" -> ".apk"
            else -> ""
        }
        return cleaned + ext
    }
}
