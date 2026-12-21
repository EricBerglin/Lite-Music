package com.bilipure.music.core.feed.providers

import com.bilipure.music.core.feed.FeedContentType
import com.bilipure.music.core.feed.FeedPlatform
import okhttp3.OkHttpClient

/**
 * 机核 GCORES official RSS feed (https://www.gcores.com/rss)
 * Gaming culture, ACG, indie games, reviews & podcast notes.
 */
internal class GcoresFeedProvider(
    client: OkHttpClient,
) : BaseRssFeedProvider(
    client = client,
    platform = FeedPlatform.GCORES,
    feedUrl = "https://www.gcores.com/rss",
    defaultAuthor = "机核",
    defaultCategory = "游戏文化",
    contentType = FeedContentType.ARTICLE,
    extraTags = listOf("机核", "游戏文化"),
)

/**
 * 触乐 Chuapp official RSS feed (https://www.chuapp.com/feed)
 * Deep gaming features, player stories, game dev & industry analysis.
 */
internal class ChuappFeedProvider(
    client: OkHttpClient,
) : BaseRssFeedProvider(
    client = client,
    platform = FeedPlatform.CHUAPP,
    feedUrl = "https://www.chuapp.com/feed",
    defaultAuthor = "触乐",
    defaultCategory = "游戏深度",
    contentType = FeedContentType.ARTICLE,
    extraTags = listOf("触乐", "游戏评测"),
)

/**
 * IT之家 official RSS feed (https://www.ithome.com/rss/)
 * Smartphones, Android, Xiaomi/HyperOS, PC hardware, AI & tech news.
 */
internal class ITHomeFeedProvider(
    client: OkHttpClient,
) : BaseRssFeedProvider(
    client = client,
    platform = FeedPlatform.ITHOME,
    feedUrl = "https://www.ithome.com/rss/",
    defaultAuthor = "IT之家",
    defaultCategory = "科技数码",
    contentType = FeedContentType.NEWS,
    extraTags = listOf("IT之家", "科技资讯"),
)

/**
 * 爱范儿 Ifanr official RSS feed (https://www.ifanr.com/feed)
 * AI, consumer electronics, digital lifestyle, apps & product design.
 */
internal class IfanrFeedProvider(
    client: OkHttpClient,
) : BaseRssFeedProvider(
    client = client,
    platform = FeedPlatform.IFANR,
    feedUrl = "https://www.ifanr.com/feed",
    defaultAuthor = "爱范儿",
    defaultCategory = "科技生活",
    contentType = FeedContentType.ARTICLE,
    extraTags = listOf("爱范儿", "消费电子"),
)
