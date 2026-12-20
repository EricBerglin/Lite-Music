package com.bilipure.music.core.recommend

/**
 * Centralized tunable parameters for Lite Music's video & article recommendation engine.
 * All cooldown windows, reservoir capacities, channel ratios, behavior weights, ranking weights,
 * and diversity constraints live here for easy adjustment and unit testing.
 */
object RecommendationConfig {
    const val DAY_MS = 24L * 60L * 60L * 1000L

    // --- 1. Persistent Dedup Retention & Cooldown Windows ---
    const val MAX_RECORDS_PER_TYPE = 20_000
    const val EXPOSURE_MIN_VISIBLE_RATIO = 0.50f
    const val EXPOSURE_MIN_DURATION_MS = 1_000L
    const val DWELL_POSITIVE_DURATION_MS = 3_000L
    const val FAST_SWIPE_MAX_DURATION_MS = 850L
    const val ARTICLE_DEEP_READ_MS = 15_000L
    const val VIDEO_WATCH_SHORT_MS = 10_000L

    const val COOLDOWN_EXPOSED_MS = 3L * DAY_MS           // 实际曝光 >= 1s：3 天内不重复
    const val COOLDOWN_ARTICLE_CLICK_MS = 14L * DAY_MS    // 点击过的图文：14 天内不重复
    const val COOLDOWN_VIDEO_WATCH_10S_MS = 14L * DAY_MS  // 观看 > 10s 的视频：14 天内不重复
    const val COOLDOWN_VIDEO_WATCH_50P_MS = 30L * DAY_MS  // 观看 >= 50% 的视频：30 天内不重复
    const val COOLDOWN_VIDEO_COMPLETE_MS = 60L * DAY_MS   // 完整观看(>= 90%)的视频：60 天内不重复
    const val COOLDOWN_ENGAGED_MS = 30L * DAY_MS          // 点赞/收藏内容：30 天内减少重复曝光

    const val VIDEO_COMPLETION_HALF = 0.50f
    const val VIDEO_COMPLETION_FULL = 0.90f

    // --- 2. Reservoir Pool Sizes & Recall Limits ---
    const val VIDEO_RESERVOIR_TARGET = 80       // 从 15 扩充至 80（60~100 区间）
    const val COLUMN_RESERVOIR_TARGET = 150     // 从 90 扩充至 150（120~180 区间）
    const val VIDEO_PAGE_SIZE = 15
    const val COLUMN_PAGE_SIZE = 15
    const val VIDEO_RESERVOIR_TTL_MS = 20L * 60L * 1000L
    const val COLUMN_RESERVOIR_TTL_MS = 20L * 60L * 1000L
    const val MAX_VIDEO_RECALL_PAGE = 60
    const val MAX_COLUMN_RECALL_PAGE = 60
    const val MAX_FALLBACK_WAVES = 3
    const val BACKGROUND_REFILL_BATCH_DELAY_MS = 2_400L

    // --- 3. Multi-Channel Home Mix Ratios (sum = 1.00) ---
    const val CHANNEL_PERSONALIZED = 0.35
    const val CHANNEL_LOCAL_INTEREST = 0.25
    const val CHANNEL_RECENT_FRESH = 0.15
    const val CHANNEL_POPULAR_QUALITY = 0.10
    const val CHANNEL_SIMILAR_CREATOR = 0.10
    const val CHANNEL_EXPLORATION = 0.05

    // --- 4. Local Interest Behavior Weights ---
    const val WEIGHT_FAST_SWIPE = -1.0
    const val WEIGHT_DWELL_3S = 1.0
    const val WEIGHT_CLICK = 2.0
    const val WEIGHT_READ_15S = 4.0
    const val WEIGHT_WATCH_50P = 5.0
    const val WEIGHT_WATCH_COMPLETE = 7.0
    const val WEIGHT_OPEN_COMMENTS = 2.0
    const val WEIGHT_LIKE = 8.0
    const val WEIGHT_FAVORITE = 12.0
    const val WEIGHT_DISLIKE = -20.0

    const val INTEREST_HALF_LIFE_DAYS = 14.0
    const val MAX_INTEREST_SCORE_ABS = 120.0

    // --- 5. Multi-Factor Ranking Weights (sum = 1.00) ---
    const val RANK_INTEREST = 0.35
    const val RANK_FRESHNESS = 0.20
    const val RANK_QUALITY = 0.15
    const val RANK_AUTHOR = 0.10
    const val RANK_DIVERSITY = 0.10
    const val RANK_EXPLORATION = 0.10

    // --- 6. Similarity Detection Thresholds ---
    const val SIMHASH_STRICT_HAMMING = 5
    const val SIMHASH_SOFT_HAMMING = 10
    const val JACCARD_STRICT_DUPLICATE = 0.76
    const val JACCARD_SOFT_SIMILAR = 0.50
    const val RECENT_FINGERPRINT_WINDOW = 260

    // --- 7. Author & Category Diversity Caps ---
    const val MAX_SAME_AUTHOR_IN_10 = 2
    const val MAX_SAME_AUTHOR_IN_30 = 3
    const val MAX_CONSECUTIVE_SAME_CATEGORY_HOME = 2

    // --- 8. Optional AI Enhancement Throttling (zero forced cost on routine refresh) ---
    const val OPTIONAL_AI_COOLDOWN_MS = 10L * 60L * 1000L
}
