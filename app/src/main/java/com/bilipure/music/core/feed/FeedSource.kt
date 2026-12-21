package com.bilipure.music.core.feed

import kotlinx.serialization.Serializable

/**
 * Eight supported content sources for MikuMiku's unified multi-platform graphic/article feed.
 */
@Serializable
enum class FeedPlatform(
    val id: String,
    val displayName: String,
    val enName: String,
    val defaultMixWeight: Double,
    val requiresApiKey: Boolean = false,
    val defaultTtlMs: Long = 12L * 3600_000L,
) {
    BILIBILI(
        id = "bilibili",
        displayName = "B站",
        enName = "Bilibili",
        defaultMixWeight = 0.40,
        defaultTtlMs = 24L * 3600_000L,
    ),
    ZHIHU(
        id = "zhihu",
        displayName = "知乎",
        enName = "Zhihu",
        defaultMixWeight = 0.14,
        requiresApiKey = false,
        defaultTtlMs = 12L * 3600_000L,
    ),
    GCORES(
        id = "gcores",
        displayName = "机核",
        enName = "GCORES",
        defaultMixWeight = 0.10,
        defaultTtlMs = 18L * 3600_000L,
    ),
    CHUAPP(
        id = "chuapp",
        displayName = "触乐",
        enName = "Chuapp",
        defaultMixWeight = 0.08,
        defaultTtlMs = 18L * 3600_000L,
    ),
    ITHOME(
        id = "ithome",
        displayName = "IT之家",
        enName = "ITHome",
        defaultMixWeight = 0.08,
        defaultTtlMs = 8L * 3600_000L,
    ),
    IFANR(
        id = "ifanr",
        displayName = "爱范儿",
        enName = "Ifanr",
        defaultMixWeight = 0.07,
        defaultTtlMs = 12L * 3600_000L,
    ),
    V2EX(
        id = "v2ex",
        displayName = "V2EX",
        enName = "V2EX",
        defaultMixWeight = 0.07,
        defaultTtlMs = 6L * 3600_000L,
    ),
    BANGUMI(
        id = "bangumi",
        displayName = "Bangumi",
        enName = "Bangumi",
        defaultMixWeight = 0.05,
        defaultTtlMs = 24L * 3600_000L,
    );

    companion object {
        fun fromId(id: String?): FeedPlatform? = entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) }

        val allIds: Set<String> get() = entries.map { it.id }.toSet()
        val thirdPartyPlatforms: List<FeedPlatform> get() = listOf(ZHIHU, GCORES, CHUAPP, ITHOME, IFANR, V2EX, BANGUMI)
        val thirdPartyIds: Set<String> get() = thirdPartyPlatforms.map { it.id }.toSet()
    }
}

@Serializable
enum class FeedContentType(val id: String) {
    ARTICLE("article"),
    DYNAMIC("dynamic"),
    ANSWER("answer"),
    QUESTION("question"),
    DAILY("daily"),
    TOPIC("topic"),
    NEWS("news"),
    SUBJECT("subject"),
}

@Serializable
enum class FeedCardLayoutType {
    MULTI_IMAGE,    // Type A: Bilibili dynamics/daily/photo/illustration (1 square / 2 pair / 3 grid +N)
    LANDSCAPE_NEWS, // Type B: GCORES/Chuapp/ITHome/Ifanr/Zhihu Daily 16:9 landscape cover + summary
    TEXT_ONLY,      // Type C: V2EX/imageless posts (clean title + 3-line summary, zero fake cover)
    ANIME_SUBJECT,  // Type D: Bangumi anime subject (left vertical poster + right score/air/synopsis)
    ZHIHU_HOT,      // Type E: Zhihu Hot List question (rank badge + title + optional summary + enclosure cover)
}

enum class ZhihuSourceHealthState(val labelZh: String) {
    BASIC_AVAILABLE("基础订阅可用"),
    OFFICIAL_API_NOT_CONFIGURED("官方API未配置"),
    OFFICIAL_API_READY("官方API正常"),
    NETWORK_ERROR("网络暂时异常"),
    PUBLIC_INSTANCES_UNAVAILABLE("公共实例不可用"),
    RATE_LIMITED("接口暂时限流"),
}

/**
 * Explicit capability declaration per provider so UI & business logic never fake unsupported actions.
 */
@Serializable
data class FeedSourceCapabilities(
    val supportsFullBody: Boolean = false,
    val supportsComments: Boolean = false,
    val supportsNativeLike: Boolean = false,
    val supportsNativeFavorite: Boolean = false,
    val supportsAuthorProfile: Boolean = false,
    val supportsMultiImage: Boolean = false,
    val supportsOnlineSearch: Boolean = false,
    val supportsPagination: Boolean = false,
    val providesRealHeatMetrics: Boolean = false,
    val requiresApiKey: Boolean = false,
)

@Serializable
data class FeedSourceStateRecord(
    val platformId: String,
    val etag: String = "",
    val lastModified: String = "",
    val lastSuccessAtMs: Long = 0L,
    val lastErrorAtMs: Long = 0L,
    val lastErrorMessage: String = "",
    val consecutiveFailures: Int = 0,
    val cooldownUntilMs: Long = 0L,
    val cursorPage: Int = 1,
    val cursorToken: String = "",
    val cachedItemCount: Int = 0,
)

data class FeedSourceStatusInfo(
    val platform: FeedPlatform,
    val enabled: Boolean,
    val configured: Boolean,
    val lastSuccessAtMs: Long,
    val cachedCount: Int,
    val isTemporarilyUnavailable: Boolean,
    val lastErrorMessage: String,
)
