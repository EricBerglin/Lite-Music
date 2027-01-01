package com.bilipure.music.core.posts

import androidx.compose.runtime.Immutable
import com.bilipure.music.core.util.AvBvConverter
import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.BiliArticleItem

/**
 * Recommendation/recall source provenance (kept strictly separate from [PostContentType]).
 */
enum class PostSource(val id: String, val label: String) {
    FEATURED("featured", "精选推荐"),
    DAILY("daily", "用户日常"),
    DYNAMICS("dynamics", "空间动态"),
    FOLLOWING_HISTORY("following_history", "关注往期"),
    TOPIC("topic", "主题分区"),
}

/**
 * Rendering layout type determined strictly by the post's own content and attachments,
 * never by whichever tab happened to return it.
 */
enum class PostContentType(val id: String, val label: String) {
    TEXT("text", "纯文字"),
    IMAGE("image", "单图"),
    GALLERY("gallery", "多图"),
    VIDEO("video", "视频"),
    GIF("gif", "动图"),
    ARTICLE("article", "专栏"),
    FORWARD("forward", "转发"),
    QUOTE("quote", "引用"),
}

/**
 * Mutually exclusive content-form filter in the 2F Posts top bar.
 */
enum class PostContentFilter(val id: String, val label: String) {
    ALL("all", "全部内容"),
    TEXT("text", "纯文字"),
    IMAGE("image", "图文"),
    VIDEO("video", "视频"),
    ARTICLE("article", "专栏文章"),
}

/**
 * Top-level mode of the 2F Social Posts timeline.
 */
sealed class SocialPostMode(val cacheKey: String) {
    data object ForYou : SocialPostMode("for_you")
    data object Following : SocialPostMode("following")
    data class Topic(val tab: ArticleTopicTab) : SocialPostMode("topic_${tab.id}")

    companion object {
        /** Direct top-level topic channels displayed alongside 「为你推荐」 in the 2F Posts sub-bar. */
        val directTopicTabs: List<ArticleTopicTab> = listOf(
            ArticleTopicTab.GAME,
            ArticleTopicTab.ACG,
            ArticleTopicTab.STUDY,
            ArticleTopicTab.FOOD,
        )

        /** Six curated topic channels grouped inside the 「分区 ⌄」 selector. */
        val topicTabs: List<ArticleTopicTab> = listOf(
            ArticleTopicTab.ACG,
            ArticleTopicTab.GAME,
            ArticleTopicTab.TECH,
            ArticleTopicTab.STUDY,
            ArticleTopicTab.MOVIES,
            ArticleTopicTab.FOOD,
        )
    }
}

/**
 * High-precision domain accuracy filter for dedicated Posts topic tabs (游戏 / 动漫 / 学习 / 美食).
 * Prevents off-topic community dynamics or misclassified columns from polluting topic timelines.
 */
object SocialPostTopicFilter {

    private val GAME_CATEGORIES = setOf("游戏", "手游", "单机", "网游", "电竞", "电子竞技", "单机游戏", "手机游戏", "网络游戏", "桌游棋牌", "音游")
    private val GAME_KEYWORDS = listOf(
        "游戏", "手游", "单机", "主机", "steam", "switch", "ps5", "ps4", "xbox", "任天堂", "电竞",
        "攻略", "通关", "速通", "boss", "版本更新", "新版本", "赛季", "排位", "上分", "开黑", "氪金", "抽卡", "卡池",
        "英雄联盟", "lol", "王者荣耀", "原神", "星穹铁道", "崩坏", "绝区零", "鸣潮", "明日方舟", "蔚蓝档案", "碧蓝航线",
        "黑神话", "艾尔登法环", "只狼", "塞尔达", "宝可梦", "怪物猎人", "我的世界", "minecraft", "泰拉瑞亚",
        "cs2", "csgo", "valorant", "无畏契约", "apex", "pubg", "绝地求生", "和平精英", "三角洲", "逃离塔科夫",
        "洛克王国", "第五人格", "永劫无间", "炉石传说", "云顶之弈", "金铲铲", "魔兽世界", "ff14", "dnf", "逆水寒",
        "galgame", "rpg", "fps", "moba", "音游", "独立游戏", "实机演示", "试玩", "dlc", "mod", "手柄", "帧率",
    )

    private val ACG_CATEGORIES = setOf("动画", "番剧", "动漫", "漫画", "轻小说", "二次元", "国创", "国漫", "手办", "模玩", "周边")
    private val ACG_KEYWORDS = listOf(
        "动漫", "番剧", "新番", "老番", "追番", "动画", "国漫", "国创", "日漫", "漫画", "轻小说", "二次元",
        "漫展", "cos", "cosplay", "手办", "景品", "粘土人", "模型", "高达", "胶佬", "拼装", "声优", "cv",
        "同人", "插画", "画师", "板绘", "立绘", "约稿", "壁纸", "初音", "miku", "vocaloid", "术力口",
        "vtuber", "虚拟主播", "管人", "剧场版", "ova", "mad", "amv", "op", "ed", "宅舞",
        "京阿尼", "ufotable", "mappa", "骨头社", "海贼王", "火影", "柯南", "咒术回战", "鬼灭之刃", "进击的巨人",
        "孤独摇滚", "芙莉莲", "间谍过家家", "电锯人", "推子", "fate", "eva", "东方project", "lovelive", "邦邦", "mygo",
        "败犬女主", "胆大党", "药屋少女", "赛马娘", "舰娘",
    )

    private val STUDY_CATEGORIES = setOf("知识", "科普", "科学科普", "人文", "历史", "人文历史", "社科", "校园", "校园学习", "学习", "教育", "科技", "数码", "职场", "财经")
    private val STUDY_KEYWORDS = listOf(
        "学习", "教程", "教学", "笔记", "干货", "方法论", "指南", "避坑", "总结", "经验分享", "入门", "进阶",
        "考研", "考公", "考编", "专升本", "高考", "中考", "四六级", "雅思", "托福", "英语", "日语", "外语", "背单词", "语法", "口语",
        "数学", "高数", "线代", "概率论", "物理", "化学", "生物", "地理", "历史", "哲学", "心理学", "经济学", "社会学", "法律", "医学",
        "科普", "论文", "文献", "学术", "科研", "读书", "书单", "书评", "阅读", "复习", "刷题", "题库", "上岸", "奖学金", "大学", "专业",
        "编程", "代码", "算法", "数据结构", "python", "java", "kotlin", "c++", "rust", "golang", "前端", "后端", "linux", "开源", "github",
        "ai", "人工智能", "大模型", "llm", "prompt", "效率工具", "思维导图", "ppt", "excel", "剪辑教程", "摄影技巧", "自律", "时间管理", "记忆法",
    )

    private val FOOD_CATEGORIES = setOf("美食", "美食制作", "美食侦探", "美食测评", "田园美食", "美食记录")
    private val FOOD_KEYWORDS = listOf(
        "美食", "做饭", "下厨", "厨房", "食谱", "菜谱", "家常菜", "做法", "烹饪", "炒菜", "炖汤", "煲汤",
        "烘焙", "蛋糕", "面包", "甜品", "甜点", "布丁", "曲奇", "蛋挞", "奶茶", "果茶", "咖啡", "手冲", "拿铁",
        "探店", "好吃", "下饭", "吃货", "干饭", "复刻", "调味", "酱料", "秘制", "食材", "摆盘",
        "火锅", "串串", "烧烤", "烤肉", "麻辣烫", "冒菜", "螺蛳粉", "酸辣粉", "拉面", "面条", "意面", "炒饭", "盖饭", "焖饭",
        "饺子", "馄饨", "包子", "馒头", "煎饼", "早餐", "午餐", "晚餐", "夜宵", "宵夜", "便当", "减脂餐", "轻食",
        "零食", "水果", "海鲜", "龙虾", "螃蟹", "三文鱼", "牛肉", "牛排", "排骨", "五花肉", "红烧肉", "鸡翅", "炸鸡", "烤鸭",
        "汉堡", "披萨", "寿司", "刺身", "日料", "韩料", "川菜", "粤菜", "湘菜", "早茶", "点心", "小吃", "夜市", "空气炸锅", "电饭煲",
    )

    fun matchesTopicAccurately(post: PostFeedItem, tab: ArticleTopicTab): Boolean {
        if (tab == ArticleTopicTab.ALL || tab == ArticleTopicTab.DAILY) return true

        val cat = post.rawArticle.categoryName.trim().lowercase()
        val topic = post.topicLabel.trim().lowercase()
        val corpus = buildString {
            append(post.title).append(' ')
            append(post.bodyText).append(' ')
            append(post.summaryText).append(' ')
            append(post.topicLabel).append(' ')
            append(post.rawArticle.categoryName).append(' ')
            post.quote?.let {
                append(it.title).append(' ').append(it.bodyText)
            }
        }.lowercase()

        return when (tab) {
            ArticleTopicTab.GAME -> {
                val catHit = GAME_CATEGORIES.any { cat.contains(it) || topic.contains(it) }
                val kwHits = countKeywordHits(corpus, GAME_KEYWORDS)
                catHit || kwHits >= 1
            }
            ArticleTopicTab.ACG -> {
                val catHit = ACG_CATEGORIES.any { cat.contains(it) || topic.contains(it) }
                val kwHits = countKeywordHits(corpus, ACG_KEYWORDS)
                // Avoid pure hardware/food/study posts leaking into ACG
                val nonAcgCat = cat.contains("美食") || cat.contains("财经") || cat.contains("汽车")
                !nonAcgCat && (catHit || kwHits >= 1)
            }
            ArticleTopicTab.STUDY -> {
                val catHit = STUDY_CATEGORIES.any { cat.contains(it) || topic.contains(it) }
                val kwHits = countKeywordHits(corpus, STUDY_KEYWORDS)
                val offTopicCat = cat.contains("美食") || cat.contains("鬼畜") || cat.contains("娱乐")
                !offTopicCat && (catHit || kwHits >= 1)
            }
            ArticleTopicTab.FOOD -> {
                val catHit = FOOD_CATEGORIES.any { cat.contains(it) || topic.contains(it) }
                val kwHits = countKeywordHits(corpus, FOOD_KEYWORDS)
                val offTopicCat = cat.contains("游戏") || cat.contains("电竞") || cat.contains("科技") || cat.contains("数码")
                !offTopicCat && (catHit || kwHits >= 1)
            }
            else -> true
        }
    }

    private fun countKeywordHits(text: String, keywords: List<String>): Int {
        var hits = 0
        for (kw in keywords) {
            if (text.contains(kw)) {
                hits++
                if (hits >= 2) return hits
            }
        }
        return hits
    }
}

@Immutable
data class PostAuthor(
    val mid: Long,
    val name: String,
    val avatarUrl: String,
    val pendantUrl: String = "",
    val officialType: Int = -1,
    val level: Int = 0,
    /** True ONLY when backed by verified Bilibili follow relationship (never guessed or faked). */
    val isFollowedVerified: Boolean = false,
)

@Immutable
data class PostMedia(
    val url: String,
    val thumbnailUrl: String = url,
    val width: Int = 0,
    val height: Int = 0,
    val isGif: Boolean = false,
    val isVideoCover: Boolean = false,
    val bvid: String = "",
    val durationText: String = "",
    val videoTitle: String = "",
    val isPortrait: Boolean = false,
) {
    val aspectRatio: Float?
        get() = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else null

    val isTallImage: Boolean
        get() {
            val r = aspectRatio ?: return false
            return r < 0.56f
        }
}

@Immutable
data class PostQuote(
    val origDynamicId: String = "",
    val origBvid: String = "",
    val origArticleId: Long = 0L,
    val authorName: String = "",
    val authorMid: Long = 0L,
    val authorAvatar: String = "",
    val publishTimeSec: Long = 0L,
    val title: String = "",
    val bodyText: String = "",
    val media: List<PostMedia> = emptyList(),
    val isUnavailable: Boolean = false,
)

@Immutable
data class PostFeedItem(
    val stableId: String,
    val relatedContentKey: String,
    val contentType: PostContentType,
    val sources: Set<PostSource>,
    val primarySource: PostSource,
    val author: PostAuthor,
    val title: String,
    val bodyText: String,
    val summaryText: String,
    val media: List<PostMedia>,
    val quote: PostQuote?,
    val isPlainForwardWithoutComment: Boolean,
    val publishTimeSec: Long,
    val replyCount: Long?,
    val likeCount: Long?,
    val favoriteCount: Long?,
    val isLiked: Boolean,
    val isLocalBookmarked: Boolean,
    val recommendationReason: String,
    val topicLabel: String,
    val rawArticle: BiliArticleItem,
) {
    val isVideo: Boolean get() = contentType == PostContentType.VIDEO || media.any { it.isVideoCover && it.bvid.isNotBlank() }
    val videoBvid: String get() = rawArticle.dynamicBvid.ifBlank { media.firstOrNull { it.bvid.isNotBlank() }?.bvid.orEmpty() }
    val shareUrl: String
        get() = when {
            rawArticle.isAcFunArticle -> "https://www.acfun.cn/a/ac${rawArticle.id}"
            videoBvid.isNotBlank() -> "https://www.bilibili.com/video/$videoBvid"
            rawArticle.dynamicId.isNotBlank() -> "https://t.bilibili.com/${rawArticle.dynamicId}"
            else -> "https://www.bilibili.com/read/cv${rawArticle.id}"
        }

    fun matchesFilter(filter: PostContentFilter): Boolean = when (filter) {
        PostContentFilter.ALL -> true
        PostContentFilter.TEXT -> when (contentType) {
            PostContentType.TEXT -> true
            PostContentType.QUOTE, PostContentType.FORWARD -> media.isEmpty() && quote?.media.orEmpty().isEmpty()
            else -> false
        }
        PostContentFilter.IMAGE -> when (contentType) {
            PostContentType.IMAGE, PostContentType.GALLERY, PostContentType.GIF -> true
            PostContentType.QUOTE, PostContentType.FORWARD ->
                media.any { !it.isVideoCover } || quote?.media.orEmpty().any { !it.isVideoCover }
            else -> false
        }
        PostContentFilter.VIDEO -> contentType == PostContentType.VIDEO || videoBvid.isNotBlank()
        PostContentFilter.ARTICLE -> contentType == PostContentType.ARTICLE
    }
}

/**
 * Pure deterministic classifier that converts a [BiliArticleItem] into a normalized [PostFeedItem],
 * strictly separating content layout type from recommendation source and fixing:
 * - Synthesized/redundant title duplication on short dynamics
 * - Auto-generated text-banner URL heuristics (preserving genuine user screenshots)
 * - Video cover deduplication (video cover is NEVER duplicated as photo gallery)
 * - Structured forward/quote extraction
 * - Normalized HTTPS avatar & sized Bilibili CDN thumbnails
 */
object SocialPostClassifier {

    private val EXCESS_NEWLINES = Regex("\\n{3,}")
    private val TRAILING_SPACES_PER_LINE = Regex("[ \\t]+\\n")
    private val AUTO_BANNER_URL_MARKERS = listOf(
        "bfs/new_dyn/banner/",
        "bfs/new_dyn/text_card",
        "article_text_cover",
        "opus_text_card",
    )

    fun classify(
        item: BiliArticleItem,
        source: PostSource,
        verifiedFollowedMids: Set<Long> = emptySet(),
        bookmarkedGlobalIds: Set<String> = emptySet(),
    ): PostFeedItem {
        val stableId = buildStableId(item)
        val relatedKey = buildRelatedKey(item)

        val isVerifiedFollow = (item.isAuthorFollowed && !item.isSupplementalDynamic) ||
            (item.authorMid > 0L && item.authorMid in verifiedFollowedMids)

        val normAvatar = normalizeHttpsUrl(item.authorAvatar)
        val normPendant = normalizeHttpsUrl(item.authorPendantUrl)
        val author = PostAuthor(
            mid = item.authorMid,
            name = item.authorName.trim().ifBlank { "B站用户" },
            avatarUrl = normAvatar,
            pendantUrl = normPendant,
            officialType = item.authorOfficialType,
            level = item.authorLevel,
            isFollowedVerified = isVerifiedFollow,
        )

        val dimPairs = parseDimensions(item.imageDimensions)
        val isForward = item.isForwardDynamic ||
            (!item.isOriginal && item.isDynamic && item.origContentId.isNotBlank()) ||
            (item.isDynamic && item.fullBodyText.contains("//@") && item.origContentId.isNotBlank())

        // 1. Extract structured Quote / Forward inner post if present
        val quote: PostQuote? = if (isForward) buildQuote(item) else null
        val outerCommentText = if (isForward) {
            extractOuterForwardComment(item)
        } else {
            cleanBodyParagraphs(item.fullBodyText.ifBlank { item.summary })
        }
        val isPlainForward = isForward && isGenericBareForwardComment(outerCommentText)

        // 2. Determine media list (video NEVER duplicated as image gallery)
        val isVideoDynamic = !isForward && item.dynamicBvid.isNotBlank()
        val media: List<PostMedia> = when {
            isVideoDynamic -> {
                val cover = normalizeHttpsUrl(item.coverUrl.ifBlank { item.imageUrls.firstOrNull().orEmpty() })
                val (w, h) = dimPairs.firstOrNull() ?: (0 to 0)
                val portrait = item.isVideoPortrait || (w > 0 && h > 0 && h > w)
                if (cover.isNotBlank()) {
                    listOf(
                        PostMedia(
                            url = cover,
                            thumbnailUrl = toBiliThumbUrl(cover, width = 720),
                            width = w,
                            height = h,
                            isGif = false,
                            isVideoCover = true,
                            bvid = item.dynamicBvid,
                            durationText = item.videoDurationText.trim(),
                            videoTitle = item.title.trim(),
                            isPortrait = portrait,
                        )
                    )
                } else {
                    emptyList()
                }
            }
            isForward -> emptyList() // Forward media belongs inside quote card
            else -> {
                val rawImages = if (item.imageUrls.isNotEmpty()) item.imageUrls else listOfNotNull(item.coverUrl.takeIf { it.isNotBlank() })
                rawImages
                    .map { normalizeHttpsUrl(it) }
                    .filter { it.isNotBlank() && !isAutoGeneratedBannerUrl(it) }
                    .distinct()
                    .mapIndexed { idx, url ->
                        val (w, h) = dimPairs.getOrNull(idx) ?: (0 to 0)
                        val isGif = isGifUrl(url)
                        PostMedia(
                            url = url,
                            thumbnailUrl = if (isGif) url else toBiliThumbUrl(
                                url = url,
                                width = when {
                                    rawImages.size == 1 -> 720
                                    rawImages.size == 2 -> 480
                                    else -> 360
                                },
                            ),
                            width = w,
                            height = h,
                            isGif = isGif,
                            isVideoCover = false,
                            isPortrait = w > 0 && h > 0 && h > w,
                        )
                    }
            }
        }

        // 3. Classify contentType by strict priority:
        //    Forward/Quote wrapper -> Actual source type (Video / Article) -> Attachment metadata -> Fallback Text
        val contentType = when {
            isForward && isPlainForward -> PostContentType.FORWARD
            isForward -> PostContentType.QUOTE
            isVideoDynamic -> PostContentType.VIDEO
            !item.isDynamic -> PostContentType.ARTICLE
            media.any { it.isGif } -> PostContentType.GIF
            media.size == 1 -> PostContentType.IMAGE
            media.size >= 2 -> PostContentType.GALLERY
            else -> PostContentType.TEXT
        }

        // 4. Deduplicate synthesized/redundant title vs bodyText
        val cleanRawTitle = item.title.trim()
        val displayTitle: String
        val displayBody: String
        val displaySummary: String
        when (contentType) {
            PostContentType.ARTICLE -> {
                displayTitle = cleanRawTitle
                displaySummary = cleanBodyParagraphs(item.summary.ifBlank { item.fullBodyText })
                    .let { if (isDuplicateTitleBody(cleanRawTitle, it)) "" else it }
                displayBody = displaySummary
            }
            PostContentType.VIDEO -> {
                val cleanVideoCaption = cleanBodyParagraphs(item.fullBodyText.ifBlank { item.summary })
                // If dynamic caption repeats video title, show only once!
                if (cleanVideoCaption.isBlank() || isDuplicateTitleBody(cleanRawTitle, cleanVideoCaption)) {
                    displayTitle = ""
                    displayBody = cleanRawTitle
                } else {
                    displayTitle = cleanRawTitle
                    displayBody = cleanVideoCaption
                }
                displaySummary = ""
            }
            PostContentType.FORWARD, PostContentType.QUOTE -> {
                displayTitle = ""
                displayBody = if (isPlainForward) "" else outerCommentText
                displaySummary = ""
            }
            else -> {
                // Regular dynamic (TEXT / IMAGE / GALLERY / GIF): never show synthetic/duplicate title!
                val bodyCandidate = cleanBodyParagraphs(item.fullBodyText.ifBlank { item.summary })
                val syntheticTitle = item.isSynthesizedTitle ||
                    cleanRawTitle.endsWith("的图文动态") ||
                    cleanRawTitle.endsWith("的动态") ||
                    isDuplicateTitleBody(cleanRawTitle, bodyCandidate)
                displayTitle = if (syntheticTitle) "" else cleanRawTitle
                displayBody = bodyCandidate.ifBlank { if (!syntheticTitle) "" else cleanRawTitle }
                displaySummary = ""
            }
        }

        val globalBookmarkKey = "bili:${item.canonicalRecId}"
        val isBookmarked = item.isFavorited || globalBookmarkKey in bookmarkedGlobalIds || stableId in bookmarkedGlobalIds

        val reason = item.aiReason.trim().ifBlank {
            when (source) {
                PostSource.DYNAMICS -> if (isVerifiedFollow) "来自你关注的 UP 主最新动态" else "来自 B 站空间动态"
                PostSource.FOLLOWING_HISTORY -> "来自你关注的 UP 主往期动态"
                PostSource.DAILY -> "来自用户日常精选"
                PostSource.FEATURED -> "来自高质量精选推荐"
                PostSource.TOPIC -> "来自「${item.categoryName.ifBlank { "主题分区" }}」分区"
            }
        }

        return PostFeedItem(
            stableId = stableId,
            relatedContentKey = relatedKey,
            contentType = contentType,
            sources = setOf(source),
            primarySource = source,
            author = author,
            title = displayTitle,
            bodyText = displayBody,
            summaryText = displaySummary,
            media = media,
            quote = quote,
            isPlainForwardWithoutComment = isPlainForward,
            publishTimeSec = item.publishTimeSec,
            replyCount = item.replyCount.takeIf { it > 0L },
            likeCount = item.likeCount.takeIf { it > 0L },
            favoriteCount = item.favoriteCount.takeIf { it > 0L },
            isLiked = item.isLiked,
            isLocalBookmarked = isBookmarked,
            recommendationReason = reason,
            topicLabel = item.categoryName.trim(),
            rawArticle = item,
        )
    }

    fun buildStableId(item: BiliArticleItem): String = when {
        item.isAcFunArticle -> "acfun:article:${item.id}"
        item.dynamicId.isNotBlank() -> "bili:dynamic:${item.dynamicId.trim()}"
        item.dynamicBvid.isNotBlank() -> "bili:video:${item.dynamicBvid.trim()}"
        else -> "bili:article:${item.id}"
    }

    fun buildRelatedKey(item: BiliArticleItem): String = when {
        item.dynamicBvid.isNotBlank() -> "bili:video:${item.dynamicBvid.trim()}"
        item.origVideoBvid.isNotBlank() -> "bili:video:${item.origVideoBvid.trim()}"
        item.origContentId.isNotBlank() -> "bili:orig:${item.origContentId.trim()}"
        else -> buildStableId(item)
    }

    fun cleanBodyParagraphs(raw: String): String {
        if (raw.isBlank()) return ""
        return raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(TRAILING_SPACES_PER_LINE, "\n")
            .replace(EXCESS_NEWLINES, "\n\n")
            .trim()
    }

    fun isDuplicateTitleBody(title: String, body: String): Boolean {
        val t = normalizeCompare(title.removeSuffix("…").removeSuffix("..."))
        val b = normalizeCompare(body)
        if (t.isBlank() || b.isBlank()) return false
        if (t == b) return true
        if (t.length >= 6 && b.startsWith(t)) return true
        if (b.length >= 6 && t.startsWith(b)) return true
        return false
    }

    private fun normalizeCompare(s: String): String =
        s.lowercase().replace(Regex("[\\s\\p{P}\\p{S}]"), "")

    fun normalizeHttpsUrl(raw: String): String = AvBvConverter.normalizeImageUrl(raw)

    fun toBiliThumbUrl(url: String, width: Int): String {
        val clean = normalizeHttpsUrl(url)
        if (clean.isBlank()) return ""
        if (!clean.contains("hdslb.com", ignoreCase = true)) return clean
        if (clean.contains("@") || clean.contains("?") || isGifUrl(clean)) return clean
        return "$clean@${width}w.webp"
    }

    fun toBiliAvatarUrl(url: String, sizePx: Int = 96): String {
        val clean = normalizeHttpsUrl(url)
        if (clean.isBlank()) return ""
        if (!clean.contains("hdslb.com", ignoreCase = true)) return clean
        if (clean.contains("@") || clean.contains("?")) return clean
        return "$clean@${sizePx}w_${sizePx}h_1c_1s.webp"
    }

    fun isGifUrl(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('@').lowercase()
        return path.endsWith(".gif")
    }

    fun isAutoGeneratedBannerUrl(url: String): Boolean {
        val lower = url.lowercase()
        return AUTO_BANNER_URL_MARKERS.any { lower.contains(it) }
    }

    private fun parseDimensions(raw: List<String>): List<Pair<Int, Int>> =
        raw.map { token ->
            val parts = token.split('x', 'X')
            val w = parts.getOrNull(0)?.toIntOrNull() ?: 0
            val h = parts.getOrNull(1)?.toIntOrNull() ?: 0
            w to h
        }

    private fun extractOuterForwardComment(item: BiliArticleItem): String {
        if (item.forwardCommentText.isNotBlank()) {
            return cleanBodyParagraphs(item.forwardCommentText)
        }
        val full = item.fullBodyText
        val markerIdx = full.indexOf("//@")
        if (markerIdx >= 0) {
            return cleanBodyParagraphs(full.substring(0, markerIdx))
        }
        return cleanBodyParagraphs(full)
    }

    private fun isGenericBareForwardComment(comment: String): Boolean {
        val c = comment.trim()
        if (c.isEmpty()) return true
        return c in setOf("转发动态", "转发了动态", "转发微博", "转发", "repost", "RT")
    }

    private fun buildQuote(item: BiliArticleItem): PostQuote {
        if (item.origUnavailable) {
            return PostQuote(
                origDynamicId = item.origContentId,
                isUnavailable = true,
            )
        }
        // Prefer structured orig fields populated by BiliApiService; fall back gracefully for old cached items
        var origAuthor = item.origAuthorName.trim()
        var origBody = cleanBodyParagraphs(item.origBodyText)
        if (origAuthor.isBlank() && origBody.isBlank()) {
            val idx = item.fullBodyText.indexOf("//@")
            if (idx >= 0) {
                val tail = item.fullBodyText.substring(idx + 3)
                val colon = tail.indexOfAny(charArrayOf(':', '：'))
                if (colon in 1..30) {
                    origAuthor = tail.substring(0, colon).trim()
                    origBody = cleanBodyParagraphs(tail.substring(colon + 1))
                } else {
                    origBody = cleanBodyParagraphs(tail)
                }
            }
        }
        val origImages = (item.origImageUrls.ifEmpty { item.imageUrls })
            .map { normalizeHttpsUrl(it) }
            .filter { it.isNotBlank() && !isAutoGeneratedBannerUrl(it) }
            .distinct()
        val origMedia = if (item.origVideoBvid.isNotBlank() && origImages.isNotEmpty()) {
            listOf(
                PostMedia(
                    url = origImages.first(),
                    thumbnailUrl = toBiliThumbUrl(origImages.first(), 540),
                    isVideoCover = true,
                    bvid = item.origVideoBvid,
                    durationText = item.origVideoDurationText,
                    videoTitle = item.origTitle,
                )
            )
        } else {
            origImages.map { url ->
                val isGif = isGifUrl(url)
                PostMedia(
                    url = url,
                    thumbnailUrl = if (isGif) url else toBiliThumbUrl(url, 440),
                    isGif = isGif,
                )
            }
        }
        return PostQuote(
            origDynamicId = item.origContentId,
            origBvid = item.origVideoBvid,
            authorName = origAuthor.ifBlank { "原帖作者" },
            authorMid = item.origAuthorMid,
            authorAvatar = normalizeHttpsUrl(item.origAuthorAvatar),
            publishTimeSec = item.origPublishTimeSec,
            title = item.origTitle.trim(),
            bodyText = origBody.ifBlank { item.origTitle.trim() },
            media = origMedia,
            isUnavailable = origAuthor.isBlank() && origBody.isBlank() && origMedia.isEmpty(),
        )
    }
}
