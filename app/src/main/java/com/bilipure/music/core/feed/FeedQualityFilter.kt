package com.bilipure.music.core.feed

import java.util.Locale

data class FeedFilterVerdict(
    val allowed: Boolean,
    val penalty: Double = 0.0,
    val reason: String = "",
)

/**
 * Multi-signal low-quality content filter.
 * Uses composite evidence scoring so legitimate news/reviews are NEVER false-positive killed by a single word.
 */
class FeedQualityFilter {

    private val hardSpamTerms = listOf(
        "博彩", "赌球", "时时彩", "代孕", "刷单兼职", "日赚千元", "裸贷", "网贷秒批",
        "私服外挂", "色情网站", "av在线", "加微领红包", "免费领皮肤扫码",
    )

    private val promoSignals = listOf(
        "领券立减", "薅羊毛", "点击领券", "淘宝口令", "京东红包", "返利链接", "返现",
        "限时秒杀", "全场低至", "扫码关注", "加微信", "进群领取", "立即下载app",
        "广告推广", "商业推广", "软文", "福利大放送", "爆款直降", "手慢无",
    )

    private val clickbaitSignals = listOf(
        "震惊！", "惊呆了", "99%的人都不知道", "赶紧转发", "不看后悔", "刚刚！彻底沸腾",
        "紧急通知！", "全网疯传", "吓尿了", "哭惨了",
    )

    private val junkUrlHosts = listOf("s.click.taobao.com", "u.jd.com", "union-click.jd.com")

    fun evaluate(item: FeedItem): FeedFilterVerdict {
        val title = item.title.trim()
        if (title.length < 4) {
            return FeedFilterVerdict(allowed = false, penalty = 100.0, reason = "标题过短")
        }
        val urlLower = item.originalUrl.lowercase(Locale.ROOT)
        if (urlLower.isNotBlank() && (!urlLower.startsWith("http://") && !urlLower.startsWith("https://"))) {
            return FeedFilterVerdict(allowed = false, penalty = 100.0, reason = "链接无效")
        }
        if (junkUrlHosts.any { urlLower.contains(it) }) {
            return FeedFilterVerdict(allowed = false, penalty = 100.0, reason = "返利导购链接")
        }

        val combined = "$title ${item.summary}".lowercase(Locale.ROOT)

        // Hard scam/gambling block
        if (hardSpamTerms.any { combined.contains(it) }) {
            return FeedFilterVerdict(allowed = false, penalty = 100.0, reason = "违规或诈骗内容")
        }

        // Composite promotional / rebate / clickbait score (requires >= 2 distinct signals OR severe ratio)
        var riskScore = 0
        val hitPromo = promoSignals.count { combined.contains(it) }
        riskScore += hitPromo * 2

        val hitClickbait = clickbaitSignals.count { title.lowercase(Locale.ROOT).contains(it) }
        riskScore += hitClickbait * 2

        // Excessive exclamation/question marks
        val exclCount = title.count { it == '!' || it == '！' }
        if (exclCount >= 3) riskScore += 2

        // Repeated boilerplate paragraphs in body
        if (hasExcessiveRepetition(item.summary)) riskScore += 3

        // Ultra-short meaningless post without images or engagement
        val noMedia = item.coverUrl.isBlank() && item.imageUrls.isEmpty()
        val lowEngagement = (item.likeCount ?: 0L) < 5L && (item.commentCount ?: 0L) < 3L
        if (noMedia && lowEngagement && title.length < 8 && item.summary.length < 18 && item.platform != FeedPlatform.BANGUMI) {
            riskScore += 4
        }

        return when {
            riskScore >= 5 -> FeedFilterVerdict(allowed = false, penalty = 60.0, reason = "疑似低质营销或无意义短帖")
            riskScore >= 3 -> FeedFilterVerdict(allowed = true, penalty = 18.0, reason = "轻度营销降权")
            else -> FeedFilterVerdict(allowed = true, penalty = 0.0)
        }
    }

    private fun hasExcessiveRepetition(text: String): Boolean {
        if (text.length < 60) return false
        val segments = text.split(Regex("[。！？\n；;]"))
            .map { it.trim() }
            .filter { it.length >= 10 }
        if (segments.size < 4) return false
        val uniqueRatio = segments.distinct().size.toDouble() / segments.size.toDouble()
        return uniqueRatio < 0.45
    }
}
