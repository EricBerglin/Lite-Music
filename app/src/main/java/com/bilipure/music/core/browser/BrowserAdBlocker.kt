package com.bilipure.music.core.browser

import java.util.Locale
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Lightweight, MIT-compatible in-memory Ad & Tracker Blocker inspired by EasyList/EasyPrivacy domain filtering.
 * - O(1) domain suffix lookup for zero scroll/load jank on `shouldInterceptRequest`
 * - Separate toggles for Ads vs Trackers + per-site whitelist so users can fix any broken site in 1 tap
 * - Supports user-added custom domain rules (Adblock `||domain.com^` or plain hosts format)
 */
class BrowserAdBlocker {

    private val adDomains: MutableSet<String> = HashSet<String>().apply {
        addAll(DEFAULT_AD_DOMAINS)
    }
    private val trackerDomains: MutableSet<String> = HashSet<String>().apply {
        addAll(DEFAULT_TRACKER_DOMAINS)
    }
    private val customDomains = CopyOnWriteArraySet<String>()
    private val whitelistedPageHosts = CopyOnWriteArraySet<String>()

    fun updateWhitelistedHosts(hosts: Collection<String>) {
        whitelistedPageHosts.clear()
        hosts.forEach { h ->
            val clean = normalizeHost(h)
            if (clean.isNotBlank()) whitelistedPageHosts.add(clean)
        }
    }

    fun setSiteWhitelisted(pageHost: String, whitelisted: Boolean) {
        val clean = normalizeHost(pageHost)
        if (clean.isBlank()) return
        if (whitelisted) whitelistedPageHosts.add(clean) else whitelistedPageHosts.remove(clean)
    }

    fun isSiteWhitelisted(pageHost: String): Boolean =
        normalizeHost(pageHost) in whitelistedPageHosts

    /**
     * Imports user-supplied EasyList-style `||example.com^` or hosts-file rules.
     */
    fun addCustomRules(rulesText: String): Int {
        var added = 0
        rulesText.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isBlank() || line.startsWith("!") || line.startsWith("#")) return@forEach
            val parsedHost = when {
                line.startsWith("||") -> line.removePrefix("||")
                    .substringBefore('^').substringBefore('/').substringBefore('$')
                line.startsWith("0.0.0.0 ") || line.startsWith("127.0.0.1 ") -> line.substringAfter(' ').trim()
                else -> line.substringBefore('/').substringBefore('^')
            }
            val clean = normalizeHost(parsedHost)
            if (clean.contains('.') && clean.length in 4..120) {
                if (customDomains.add(clean)) added++
            }
        }
        return added
    }

    enum class BlockReason {
        NONE,
        AD_DOMAIN,
        AD_URL_PATTERN,
        TRACKER_DOMAIN,
        CUSTOM_RULE,
    }

    /**
     * Evaluates whether a sub-resource request should be blocked.
     * Never blocks top-level main-frame navigation requests for the user's chosen destination!
     */
    fun evaluateRequest(
        requestUrl: String,
        pageHost: String,
        isMainFrame: Boolean,
        adBlockEnabled: Boolean,
        trackerBlockEnabled: Boolean,
    ): BlockReason {
        if (isMainFrame) return BlockReason.NONE
        if (!adBlockEnabled && !trackerBlockEnabled) return BlockReason.NONE
        val normalizedPage = normalizeHost(pageHost)
        if (normalizedPage.isNotBlank() && normalizedPage in whitelistedPageHosts) {
            return BlockReason.NONE
        }
        val reqHost = normalizeHost(BrowserUrlHandler.extractRawHost(requestUrl))
        if (reqHost.isBlank()) return BlockReason.NONE

        // Never block same-origin primary resources purely by generic path heuristic
        if (matchesDomainSet(reqHost, customDomains)) {
            return BlockReason.CUSTOM_RULE
        }
        if (adBlockEnabled && matchesDomainSet(reqHost, adDomains)) {
            return BlockReason.AD_DOMAIN
        }
        if (trackerBlockEnabled && matchesDomainSet(reqHost, trackerDomains)) {
            return BlockReason.TRACKER_DOMAIN
        }
        if (adBlockEnabled && normalizedPage.isNotBlank() && !isSameSite(reqHost, normalizedPage)) {
            val lower = requestUrl.lowercase(Locale.ROOT)
            if (AD_URL_FRAGMENTS.any { lower.contains(it) }) {
                return BlockReason.AD_URL_PATTERN
            }
        }
        return BlockReason.NONE
    }

    private fun matchesDomainSet(host: String, domainSet: Set<String>): Boolean {
        var cur = host
        while (true) {
            if (cur in domainSet) return true
            val dot = cur.indexOf('.')
            if (dot < 0 || dot >= cur.length - 1) return false
            cur = cur.substring(dot + 1)
        }
    }

    private fun isSameSite(hostA: String, hostB: String): Boolean {
        if (hostA == hostB) return true
        return hostA.endsWith(".$hostB") || hostB.endsWith(".$hostA")
    }

    private fun normalizeHost(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).removePrefix("www.")

    fun ruleStats(): Pair<Int, Int> = (adDomains.size + customDomains.size) to trackerDomains.size

    companion object {
        // Independently curated common ad network domains (MIT-safe)
        private val DEFAULT_AD_DOMAINS = setOf(
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com",
            "adservice.google.com",
            "pagead2.googlesyndication.com",
            "tpc.googlesyndication.com",
            "pos.baidu.com",
            "cpro.baidu.com",
            "cpro.baidustatic.com",
            "dup.baidustatic.com",
            "eclick.baidu.com",
            "wn.pos.baidu.com",
            "als.baidu.com",
            "tanx.com",
            "alimama.com",
            "mmstat.com",
            "gdt.qq.com",
            "mi.gdt.qq.com",
            "e.qq.com",
            "pangle.io",
            "pangolin-sdk-toutiao.com",
            "ad.toutiao.com",
            "ads.twitter.com",
            "adnxs.com",
            "adsrvr.org",
            "pubmatic.com",
            "rubiconproject.com",
            "openx.net",
            "criteo.com",
            "criteo.net",
            "taboola.com",
            "outbrain.com",
            "mgid.com",
            "popads.net",
            "popcash.net",
            "propellerads.com",
            "exoclick.com",
            "juicyads.com",
            "adsterra.com",
            "revcontent.com",
            "media.net",
            "amazon-adsystem.com",
            "moatads.com",
            "casalemedia.com",
            "360yield.com",
            "mediav.com",
            "sogou.com.ads",
            "union.sogou.com",
            "ads.yahoo.com",
        )

        private val DEFAULT_TRACKER_DOMAINS = setOf(
            "google-analytics.com",
            "googletagmanager.com",
            "hm.baidu.com",
            "cnzz.com",
            "s11.cnzz.com",
            "v1.cnzz.com",
            "umeng.com",
            "sensorsdata.cn",
            "growingio.com",
            "hotjar.com",
            "mixpanel.com",
            "segment.io",
            "segment.com",
            "amplitude.com",
            "scorecardresearch.com",
            "quantserve.com",
            "newrelic.com",
            "nr-data.net",
            "clarity.ms",
            "connect.facebook.net",
            "pixel.facebook.com",
            "analytics.tiktok.com",
            "bat.bing.com",
            "mc.yandex.ru",
            "51.la",
            "js.users.51.la",
            "tongji.baidu.com",
            "tajs.qq.com",
            "beacon.qq.com",
        )

        private val AD_URL_FRAGMENTS = listOf(
            "/pagead/",
            "/adserver/",
            "/adsense/",
            "/adbanner",
            "/popunder",
            "doubleclick.net/gampad",
            "/banner_ad",
            "/advert/",
        )
    }
}
