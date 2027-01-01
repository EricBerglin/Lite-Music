package com.bilipure.music.core.posts

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Local, deterministic post quality & intent-aware 4-tier admission model (S / A / B / C).
 *
 * Round 4 Upgrade — Lightweight Multi-Signal Intent Risk Classification:
 * Distinguishes organizer giveaway/commercial spam from genuine user shares across 6 dimensions:
 * 1. Action inducement (关注我 / 转发本条 / 评论抽 / 私信领 / 扫码进群)
 * 2. Reward incentive (送三份会员 / 红包 / 现金 / 奖品 / 福利 / 优惠券)
 * 3. Activity organization (抽三位 / 公布获奖名单 / 开奖见置顶 / 截止时间)
 * 4. Commercial redirect (加微 / 返利群 / 下单链接 / 代刷 / 领券下单)
 * 5. Genuine sharing protection (否定语义 "没参加", 第一人称体验, 实测/对比/避坑, 中奖日常感言)
 * 6. Context semantics (organizer vs participant/reviewer/casual discussant)
 *
 * Tiers:
 * - S: high-value original tutorials, deep reviews, standout visual works, substantive discussions.
 * - A: quality shares, interesting photo/text posts, authentic personal experience.
 * - B: normal daily life, casual discussion, light shares (never false-killed for short length or low likes).
 * - C: high-confidence giveaway/marketing spam, bare zero-comment forwards, link-only/repeated spam -> HARD REJECTED!
 */
object PostQualityScorer {

    enum class ContentTier { S, A, B, C }

    data class IntentSignals(
        val actionInducement: Int = 0,
        val rewardIncentive: Int = 0,
        val activityOrganization: Int = 0,
        val commercialRedirect: Int = 0,
        val sharingProtection: Int = 0,
        val hasNegationContext: Boolean = false,
        val hasWinnerDailyContext: Boolean = false,
    )

    data class QualityBreakdown(
        val information: Double,
        val originality: Double,
        val practical: Double,
        val engagement: Double,
        val freshness: Double,
        val risk: Double,
        val total: Double,
        val reasons: List<String>,
        val contentQuality: Double = total,
        val discussionValue: Double = 0.0,
        val tier: ContentTier = ContentTier.A,
        val intentSignals: IntentSignals = IntentSignals(),
    )

    // 1. Action inducement signals (organizer asking audience to perform engagement/funnel actions)
    private val actionInducementPatterns = listOf(
        Regex("关注.{0,4}转发|转发.{0,4}关注"),
        Regex("关注我|点个关注|先关注"),
        Regex("转发本条|转发此条|转发这条|转发并|转发参与|点赞转发|转发点赞|三连转发|一键三连.{0,6}(?:抽|送)"),
        Regex("评论区?抽|留言抽|评论参与|评论区?留言.{0,6}(?:送|抽|领)"),
        Regex("私信领|私信获取|扫码进群|加群领|点击链接领|戳链接"),
    )

    // 2. Reward incentive signals
    private val rewardPatterns = listOf(
        Regex("送[一二两三四五六七八九十\\d]+[份个套张台盒件位名]?|赠送[一二两三四五六七八九十\\d]*|免费送|免费领"),
        Regex("大会员|月卡|季卡|年卡|会员|红包|现金|周边|礼盒|奖品|福利|大礼|优惠券|返现|代金券"),
    )

    // 3. Activity organization signals (structured giveaway administration)
    private val activityOrgPatterns = listOf(
        Regex("[抽揪选][一二两三四五六七八九十\\d]+[位名个份人]"),
        Regex("公布.{0,4}(?:获奖|中奖)?名单|获奖名单|中奖名单"),
        Regex("开奖见|置顶开奖|开奖时间|截止.{0,6}开奖|自动开奖|随机抽|随机选|参与条件|抽奖规则"),
    )

    // 4. Commercial redirect / affiliate funnel signals
    private val commercialSignals = listOf(
        "加微", "加v", "vx:", "微信群", "返利群", "兼职日结", "薅羊毛",
        "扫码进群", "全网最低价", "限时秒杀", "代刷", "招代理", "下单链接",
        "拼团价", "领券下单", "买一送一", "私信领", "私信获取", "推广码", "带货", "点击链接领取",
    )

    // 5. Genuine sharing protection signals (negation, first-person real experience, winner celebration)
    private val negationPatterns = listOf(
        Regex("没参加|没参与|未参加|不参加|没抽中|没中奖|不是广|非广|无广|自费|自己买|借来"),
    )
    private val winnerDailyPatterns = listOf(
        Regex("终于中了|中了人生|第一次中|居然中了|抽到了|中奖了.*开心|运气真好"),
    )
    private val practicalSignals = listOf(
        "教程", "步骤", "方法", "避坑", "经验", "对比", "实测", "实拍", "指南", "怎么", "如何",
        "注意", "原因", "结果", "总结", "清单", "配置", "参数", "工具", "开源", "技巧", "测评",
        "评测", "攻略", "维修", "原理", "复盘", "拆机", "清晰", "清楚", "手感", "体验",
    )
    private val infoSignals = listOf("因为", "所以", "但是", "发现", "后来", "具体", "比如", "例如", "首先", "然后", "其实", "个人觉得")
    private val structuredSignals = listOf("一、", "二、", "1.", "2.", "第一步", "第二步", "核心", "要点", "目录", "附", "清单")
    private val photographyArtSignals = listOf("摄影", "胶片", "实拍", "光影", "构图", "直出", "调色", "延时", "原图", "扫街", "插画", "手绘", "板绘", "风景", "星空")
    private val discussionSignals = listOf("怎么看", "大家觉得", "你们觉得", "有没有人", "讨论", "如何评价", "建议", "经验分享", "最喜欢", "怎么调整")
    private val clickbaitSignals = listOf("震惊", "必看", "不看后悔", "绝了", "速看", "删前速看", "全网疯传", "绝密消息", "惊呆了", "太吓人")
    private val flameWarPatterns = listOf(
        Regex("脑子有问题|纯属弱智|纯属脑残|全员垃圾|都是垃圾|都是大冤种|大冤种"),
        Regex("出来挨打|别洗了|彻底撕破脸|反对的直接对线|不服来辩|直接对线"),
        Regex("玩.{0,6}的都是.{0,4}(?:傻|蠢|弱智|脑残|废物)|买.{0,6}的都是.{0,4}(?:冤种|智商税|傻)"),
        Regex("某粉.{0,6}(?:出来|滚|闭嘴|垃圾)|笑死了.*(?:有问题|弱智|智商税)"),
    )
    private val barePromoSignals = listOf("三连", "一键三连", "求关注", "点个关注", "视频已发", "新视频", "快去看")

    fun score(
        post: PostFeedItem,
        peerEngagements: List<Double> = emptyList(),
        nowSec: Long = System.currentTimeMillis() / 1000L,
    ): QualityBreakdown {
        val text = visibleText(post)
        val lower = text.lowercase()
        val reasons = ArrayList<String>(6)

        val information = informationScore(post, text, lower)
        val originality = originalityScore(post, lower)
        val practical = practicalScore(post, lower)
        val engagement = engagementScore(post, peerEngagements)
        val freshness = freshnessScore(post, nowSec)
        val discussionValue = discussionScore(post, lower)
        val (risk, signals) = evaluateIntentRisk(post, lower, reasons)

        // Separate pure intrinsic content quality from marketing risk
        var intrinsic = 0.36 * information +
            0.28 * originality +
            0.20 * practical +
            0.06 * discussionValue +
            0.10 * (1.0 - risk)
        if (post.isPlainForwardWithoutComment) {
            intrinsic -= 0.30
            reasons += "无实质评论的转发"
        }
        if (risk >= 0.55) intrinsic -= 0.25
        val contentQuality = intrinsic.coerceIn(0.02, 1.0)

        var total = 0.26 * information +
            0.22 * originality +
            0.16 * practical +
            0.14 * engagement +
            0.12 * freshness +
            0.04 * discussionValue +
            0.06 * (1.0 - risk)
        if (post.isPlainForwardWithoutComment) total -= 0.28
        if (risk >= 0.55) total -= 0.22
        val clampedTotal = total.coerceIn(0.02, 1.0)

        val tier = classifyTier(
            post = post,
            contentQuality = contentQuality,
            information = information,
            originality = originality,
            practical = practical,
            discussionValue = discussionValue,
            risk = risk,
        )

        return QualityBreakdown(
            information = information,
            originality = originality,
            practical = practical,
            engagement = engagement,
            freshness = freshness,
            risk = risk,
            total = clampedTotal,
            reasons = reasons,
            contentQuality = contentQuality,
            discussionValue = discussionValue,
            tier = tier,
            intentSignals = signals,
        )
    }

    private fun classifyTier(
        post: PostFeedItem,
        contentQuality: Double,
        information: Double,
        originality: Double,
        practical: Double,
        discussionValue: Double,
        risk: Double,
    ): ContentTier {
        // C-tier: high-confidence spam/giveaway/commercial funnel or bare zero-comment forward
        if (post.isPlainForwardWithoutComment) return ContentTier.C
        if (risk >= 0.55) return ContentTier.C

        val photoCount = post.media.count { !it.isVideoCover }
        // S-tier: standout tutorials, deep analysis, rich discussions, high-craft multi-photo works
        if (risk < 0.20 && (
                contentQuality >= 0.72 ||
                    (practical >= 0.56 && information >= 0.64) ||
                    (discussionValue >= 0.55 && contentQuality >= 0.60) ||
                    (photoCount >= 3 && originality >= 0.78)
                )
        ) {
            return ContentTier.S
        }

        // A-tier: genuine sharing, interesting photos/text, authentic experience
        if (risk < 0.35 && (contentQuality >= 0.48 || photoCount >= 1)) {
            return ContentTier.A
        }

        // B-tier: normal daily life, casual discussion, light shares, or mildly suspicious soft-downranked posts
        return ContentTier.B
    }

    fun engagementRaw(post: PostFeedItem): Double? {
        val likes = post.likeCount
        val replies = post.replyCount
        val favs = post.favoriteCount
        val views = post.rawArticle.viewCount.takeIf { it > 0L }
        if (likes == null && replies == null && favs == null && views == null) return null
        return ln(
            1.0 +
                (likes ?: 0L) * 3.0 +
                (replies ?: 0L) * 5.0 +
                (favs ?: 0L) * 4.0 +
                (views ?: 0L) * 0.04,
        )
    }

    fun visibleText(post: PostFeedItem): String =
        listOf(post.title, post.bodyText, post.summaryText, post.quote?.bodyText.orEmpty())
            .filter { it.isNotBlank() }
            .joinToString("\n")

    private fun informationScore(post: PostFeedItem, text: String, lower: String): Double {
        val len = text.length
        val photoCount = post.media.count { !it.isVideoCover }
        val imageOnly = photoCount > 0 && len < 10
        if (imageOnly) {
            return when {
                photoCount >= 4 -> 0.84
                photoCount >= 3 -> 0.80
                photoCount >= 2 -> 0.74
                else -> 0.68
            }
        }
        var score = when {
            len >= 180 -> 0.86
            len >= 70 -> 0.75
            len >= 24 -> 0.64
            len >= 8 -> 0.54
            else -> 0.34
        }
        if (photoCount >= 3) score += 0.06
        if (infoSignals.count { lower.contains(it) } >= 2) score += 0.08
        // Format-aware enrichments:
        // 1. Columns/Articles: reward structured writing, rich body, and high save-to-like knowledge ratio
        if (post.contentType == PostContentType.ARTICLE) {
            if (post.summaryText.length >= 40 || len >= 40) score += 0.06
            if (structuredSignals.count { lower.contains(it) } >= 2) score += 0.07
            val likes = post.likeCount ?: 0L
            val favs = post.favoriteCount ?: 0L
            if (favs >= 20L && likes > 0L && favs.toDouble() / (likes.toDouble() + 5.0) >= 0.25) {
                score += 0.06
            }
        }
        // 2. Photography / Visual posts: reward genuine original visual craft even with short caption
        if (photoCount > 0 && photographyArtSignals.any { lower.contains(it) }) {
            score += 0.08
        }
        // 3. Valuable Quote Commentary
        if (post.contentType == PostContentType.QUOTE && post.bodyText.length >= 12) score += 0.08
        // 4. Informative Video posts vs bare promo stubs
        if (post.contentType == PostContentType.VIDEO && post.bodyText.length >= 30 && practicalSignals.any { lower.contains(it) }) {
            score += 0.08
        }
        return score.coerceIn(0.05, 1.0)
    }

    private fun originalityScore(post: PostFeedItem, lower: String): Double {
        val photoCount = post.media.count { !it.isVideoCover }
        var score = when (post.contentType) {
            PostContentType.QUOTE -> if (post.bodyText.length >= 16) 0.82 else 0.58
            PostContentType.FORWARD -> 0.20
            PostContentType.GALLERY -> if (photoCount >= 4) 0.84 else 0.80
            PostContentType.IMAGE, PostContentType.GIF -> 0.78
            PostContentType.ARTICLE -> 0.76
            PostContentType.VIDEO -> if (post.bodyText.length >= 16) 0.64 else 0.42
            PostContentType.TEXT -> 0.72
        }
        if (post.rawArticle.isOriginal) score += 0.06
        if (barePromoSignals.any { lower.contains(it) } && post.bodyText.length < 28) score -= 0.16
        return score.coerceIn(0.05, 1.0)
    }

    private fun practicalScore(post: PostFeedItem, lower: String): Double {
        val hits = practicalSignals.count { lower.contains(it) }
        val photoCount = post.media.count { !it.isVideoCover }
        val hasPhotoArtSignal = photoCount > 0 && photographyArtSignals.any { lower.contains(it) }
        var score = (0.28 + hits * 0.12).coerceAtMost(0.94)
        if (post.contentType == PostContentType.ARTICLE) score += 0.06
        // Visual / photography posts are valued for aesthetic craft rather than text tutorial length
        if (photoCount >= 3 || hasPhotoArtSignal) {
            score = max(score, 0.74)
        } else if (photoCount >= 1 && hits == 0 && post.bodyText.length < 24) {
            score = max(score, 0.58)
        }
        return score.coerceIn(0.05, 1.0)
    }

    private fun discussionScore(post: PostFeedItem, lower: String): Double {
        val replies = post.replyCount ?: 0L
        val likes = post.likeCount ?: 0L
        var score = 0.20
        if (replies >= 15L) score += 0.35
        else if (replies >= 5L) score += 0.20
        if (likes > 0L && replies > 0L) {
            val replyRatio = replies.toDouble() / (likes.toDouble() + 5.0)
            if (replyRatio >= 0.12) score += 0.20
        }
        if (discussionSignals.any { lower.contains(it) }) score += 0.18
        return score.coerceIn(0.0, 1.0)
    }

    private fun engagementScore(post: PostFeedItem, peers: List<Double>): Double {
        val raw = engagementRaw(post) ?: return 0.45
        if (peers.size < 3) {
            return (raw / (raw + 4.0)).coerceIn(0.15, 0.9)
        }
        val sorted = peers.sorted()
        val rank = sorted.indexOfLast { it <= raw }.coerceAtLeast(0)
        val percentile = rank.toDouble() / (sorted.size - 1).coerceAtLeast(1)
        val prior = 0.45
        val weight = sorted.size.toDouble() / (sorted.size + 6.0)
        return (prior * (1.0 - weight) + percentile * weight).coerceIn(0.05, 1.0)
    }

    private fun freshnessScore(post: PostFeedItem, nowSec: Long): Double {
        val ageHours = if (post.publishTimeSec > 0L) max(0.0, (nowSec - post.publishTimeSec) / 3600.0) else 48.0
        val lowerTopic = post.topicLabel.lowercase()
        val halfLife = when {
            post.contentType == PostContentType.ARTICLE -> 120.0
            lowerTopic.contains("教程") || lowerTopic.contains("学习") || lowerTopic.contains("ai") -> 96.0
            post.media.any { !it.isVideoCover } && post.bodyText.length < 48 -> 72.0
            lowerTopic.contains("资讯") || lowerTopic.contains("热") || lowerTopic.contains("讨论") -> 18.0
            else -> 36.0
        }
        return (1.0 / (1.0 + ageHours / halfLife)).coerceIn(0.05, 1.0)
    }

    /**
     * Multi-signal intent risk evaluation (0.0 .. 1.0).
     * High-confidence C-tier threshold is `risk >= 0.55`.
     */
    private fun evaluateIntentRisk(
        post: PostFeedItem,
        lower: String,
        reasons: MutableList<String>,
    ): Pair<Double, IntentSignals> {
        val actionHits = actionInducementPatterns.count { it.containsMatchIn(lower) }
        val rewardHits = rewardPatterns.count { it.containsMatchIn(lower) }
        val orgHits = activityOrgPatterns.count { it.containsMatchIn(lower) }
        val commercialHits = commercialSignals.count { lower.contains(it) }
        val hasNegation = negationPatterns.any { it.containsMatchIn(lower) }
        val hasWinnerDaily = winnerDailyPatterns.any { it.containsMatchIn(lower) }
        val practicalHits = practicalSignals.count { lower.contains(it) }
        val hasFirstPerson = lower.contains("我") || lower.contains("自己") || lower.contains("个人")
        val protectionScore = (if (hasNegation) 2 else 0) +
            (if (hasWinnerDaily) 2 else 0) +
            practicalHits.coerceAtMost(3) +
            (if (hasFirstPerson && actionHits == 0 && commercialHits == 0) 1 else 0)

        val signals = IntentSignals(
            actionInducement = actionHits,
            rewardIncentive = rewardHits,
            activityOrganization = orgHits,
            commercialRedirect = commercialHits,
            sharingProtection = protectionScore,
            hasNegationContext = hasNegation,
            hasWinnerDailyContext = hasWinnerDaily,
        )

        var risk = 0.0

        // Rule 1: Organizer Giveaway Intent (Action inducement + Reward or Organization, e.g. Sample A & Sample C)
        if (actionHits >= 1 && (rewardHits >= 1 || orgHits >= 1)) {
            risk += 0.72
            reasons += "互动引流抽奖/送礼活动"
        } else if (actionHits >= 2 && lower.contains("抽")) {
            risk += 0.68
            reasons += "多重互动诱导抽奖"
        } else if (rewardHits >= 1 && orgHits >= 1 && !hasNegation && !hasWinnerDaily) {
            risk += 0.62
            reasons += "组织型送礼开奖活动"
        }

        // Rule 2: Commercial Funnel / Spam Redirect
        if (commercialHits >= 2 || (commercialHits >= 1 && actionHits >= 1)) {
            risk += 0.70
            reasons += "明确商业导流/营销特征"
        } else if (commercialHits == 1 && protectionScore == 0) {
            // Doubtful single commercial word: mild downrank, NOT hard C-tier ban
            risk += 0.28
            reasons += "疑似营销推广词"
        }

        // Rule 3: Structural Spam (link-only, repeated chunk spam, bare forward)
        val linkOnly = (lower.contains("http") || lower.contains("b23.tv")) && post.bodyText.length < 28 && post.media.isEmpty()
        if (linkOnly) {
            risk += 0.65
            reasons += "只有链接且缺少说明"
        }
        if (post.isPlainForwardWithoutComment) {
            risk += 0.65
        }
        if (repeatedChunk(post.bodyText)) {
            risk += 0.70
            reasons += "正文重复刷屏"
        }

        // Rule 4: Sensational Clickbait + Empty/Mismatch Body & Flame-War Rage-Bait Detection
        val clickbaitHits = clickbaitSignals.count { lower.contains(it) }
        val photoCount = post.media.count { !it.isVideoCover }
        if (clickbaitHits >= 2 && post.bodyText.length < 32 && practicalHits == 0 && photoCount == 0) {
            risk += 0.65
            reasons += "标题党且正文空洞"
        } else if (clickbaitHits >= 1 && post.bodyText.length < 40 && practicalHits == 0) {
            risk += 0.22
            reasons += "标题党倾向"
        }

        val flameHits = flameWarPatterns.count { it.containsMatchIn(lower) }
        if (flameHits >= 2 || (flameHits >= 1 && practicalHits == 0 && post.bodyText.length < 120)) {
            risk += 0.72
            reasons += "引战/情绪煽动内容"
        } else if (flameHits == 1) {
            risk += 0.24
            reasons += "偏激表达降权"
        }

        if (post.contentType == PostContentType.VIDEO &&
            (post.bodyText.length < 8 || (barePromoSignals.any { lower.contains(it) } && post.bodyText.length < 24)) &&
            (post.likeCount ?: 0L) < 10L
        ) {
            risk += 0.24
            reasons += "视频动态缺少说明"
        }

        // Rule 5: Context Protection — genuine first-person shares, negations ("没参加抽奖"),
        // practical reviews (Sample B & D), and personal winner celebrations (Sample E)
        if (actionHits == 0 && commercialHits == 0 && flameHits == 0 && clickbaitHits < 2 && !linkOnly && !post.isPlainForwardWithoutComment) {
            if (hasNegation || hasWinnerDaily) {
                risk = min(risk, 0.08)
            } else if (practicalHits >= 1) {
                risk = (risk - 0.18).coerceAtLeast(0.0)
            }
        }

        return risk.coerceIn(0.0, 1.0) to signals
    }

    private fun repeatedChunk(text: String): Boolean {
        val compact = text.replace(Regex("\\s+"), "")
        if (compact.length < 24) return false
        val chunk = compact.take(8)
        return compact.windowed(8, 8).count { it == chunk } >= 3
    }
}
