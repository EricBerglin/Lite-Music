package com.bilipure.music.core.recommendation

import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.domain.model.BiliVideoItem
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln

/**
 * Platform-normalized content quality & freshness scorer for Videos and Live Rooms.
 *
 * Key design principles:
 * - Never compares raw view counts or live heat values directly across different platforms.
 * - Uses Bayesian smoothing for small-sample engagement rates so 30-view clips with 5 likes
 *   don't artificially outrank genuinely strong content.
 * - Missing stats fall back to neutral values / re-normalization instead of penalizing platforms.
 * - Penalizes clickbait / marketing / spam patterns.
 */
object ContentQualityScorer {

    private val clickbaitPatterns = listOf(
        "震惊", "全网都在", "不看后悔", "千万别", "竟然做出这种事", "看哭了", "泪目了",
        "紧急通知", "刚刚曝光", "速看马上删", "必看神作", "彻底疯了", "史诗级大瓜",
    )

    private val marketingPatterns = listOf(
        "带货", "限时秒杀", "领券", "下单", "拼团", "促销", "特价", "福利链接",
        "加vx", "加微信", "免费领取", "私信领", "薅羊毛", "返利",
    )

    data class QualityBreakdown(
        val qualityScore: Double,      // 0..1
        val freshnessScore: Double,    // 0..1
        val popularityScore: Double,   // 0..1
        val clickbaitRisk: Double,     // 0..1
        val marketingRisk: Double,     // 0..1
    )

    fun scoreVideo(
        video: BiliVideoItem,
        nowSec: Long = System.currentTimeMillis() / 1000L,
        authorHistoricalQuality: Double? = null,
    ): QualityBreakdown {
        val plat = ContentIdentity.videoPlatformOf(video)
        val titleLower = "${video.title} ${video.desc}".lowercase(Locale.ROOT)

        // Per-platform scale anchors so AcFun isn't penalized against Bilibili's larger traffic base
        val viewAnchor = when (plat) {
            "acfun" -> 200_000.0
            "youtube" -> 2_000_000.0
            else -> 1_200_000.0
        }
        val likeAnchor = when (plat) {
            "acfun" -> 12_000.0
            else -> 100_000.0
        }
        val replyAnchor = when (plat) {
            "acfun" -> 1_000.0
            else -> 8_000.0
        }

        // Handle missing stats neutrally
        val hasViews = video.viewCount > 0L
        val hasLikes = video.likeCount > 0L
        val hasReplies = video.replyCount > 0L

        val viewNorm = if (hasViews) {
            (ln(1.0 + video.viewCount.toDouble()) / ln(1.0 + viewAnchor)).coerceIn(0.0, 1.0)
        } else 0.50

        val likeNorm = if (hasLikes) {
            (ln(1.0 + video.likeCount.toDouble()) / ln(1.0 + likeAnchor)).coerceIn(0.0, 1.0)
        } else 0.50

        val replyNorm = if (hasReplies) {
            (ln(1.0 + video.replyCount.toDouble()) / ln(1.0 + replyAnchor)).coerceIn(0.0, 1.0)
        } else 0.50

        // Bayesian-smoothed like rate: prior = 0.045 over pseudo-count M = 300 views
        val bayesianLikeRate = if (hasViews && hasLikes) {
            val smoothed = (video.likeCount.toDouble() + 300.0 * 0.045) / (video.viewCount.toDouble() + 300.0)
            (smoothed / 0.09).coerceIn(0.0, 1.0)
        } else 0.50

        val bayesianReplyRate = if (hasViews && hasReplies) {
            val smoothed = (video.replyCount.toDouble() + 300.0 * 0.004) / (video.viewCount.toDouble() + 300.0)
            (smoothed / 0.012).coerceIn(0.0, 1.0)
        } else 0.50

        val freshness = if (video.publishTimeSec > 0L && nowSec >= video.publishTimeSec) {
            val ageHours = (nowSec - video.publishTimeSec).toDouble() / 3600.0
            when {
                ageHours <= 12.0 -> 1.0
                ageHours <= 24.0 -> 0.94
                ageHours <= 72.0 -> 0.82
                ageHours <= 168.0 -> 0.66
                ageHours <= 720.0 -> 0.46
                else -> (0.34 * exp(-(ageHours - 720.0) / 4320.0)).coerceAtLeast(0.10)
            }
        } else {
            0.52 // neutral when publish timestamp is absent
        }

        val clickbaitHits = clickbaitPatterns.count { titleLower.contains(it) }
        val marketingHits = marketingPatterns.count { titleLower.contains(it) }
        val clickbaitRisk = (clickbaitHits * 0.35 + if (video.title.count { it == '!' || it == '！' } >= 3) 0.2 else 0.0).coerceIn(0.0, 1.0)
        val marketingRisk = (marketingHits * 0.45).coerceIn(0.0, 1.0)

        val durationBonus = when {
            video.durationSec in 90..2400 -> 0.08
            video.durationSec in 30..89 -> 0.03
            video.durationSec in 1..15 -> -0.15
            else -> 0.0
        }

        val authorStability = authorHistoricalQuality?.coerceIn(0.0, 1.0) ?: 0.55
        val rawQuality = viewNorm * 0.20 +
            likeNorm * 0.18 +
            bayesianLikeRate * 0.26 +
            bayesianReplyRate * 0.14 +
            replyNorm * 0.08 +
            authorStability * 0.14 +
            durationBonus -
            clickbaitRisk * 0.25 -
            marketingRisk * 0.35

        val popularity = (viewNorm * 0.55 + likeNorm * 0.30 + replyNorm * 0.15).coerceIn(0.0, 1.0)

        return QualityBreakdown(
            qualityScore = rawQuality.coerceIn(0.0, 1.0),
            freshnessScore = freshness.coerceIn(0.0, 1.0),
            popularityScore = popularity,
            clickbaitRisk = clickbaitRisk,
            marketingRisk = marketingRisk,
        )
    }

    /**
     * Independent live room quality scorer.
     * Normalizes heat within each platform's own scale (never compares raw heat across platforms!).
     */
    fun scoreLiveRoom(
        room: LiveRoom,
        platformMaxHeat: Long,
        anchorAffinity: Double = 0.5,
        playSuccessRate: Double = 0.85,
    ): Double {
        val rawHeat = (room.viewerCount ?: room.popularity ?: 0L).coerceAtLeast(0L)
        val denom = ln(1.0 + platformMaxHeat.coerceAtLeast(1_000L).toDouble()).coerceAtLeast(1.0)
        val relativeHeat = if (rawHeat > 0L) {
            (ln(1.0 + rawHeat.toDouble()) / denom).coerceIn(0.0, 1.0)
        } else 0.45

        val liveStatusScore = if (room.status.isLive) 1.0 else 0.0
        val coverScore = if (room.coverUrl.isNotBlank()) 1.0 else 0.5
        val titleRisk = if (marketingPatterns.any { room.title.lowercase(Locale.ROOT).contains(it) }) 0.35 else 0.0

        return (liveStatusScore * 0.30 +
            relativeHeat * 0.25 +
            anchorAffinity.coerceIn(0.0, 1.0) * 0.22 +
            playSuccessRate.coerceIn(0.0, 1.0) * 0.15 +
            coverScore * 0.08 -
            titleRisk).coerceIn(0.0, 1.0)
    }
}
