package com.bilipure.music.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class Track(
    val bvid: String,
    val cid: Long = 0L,
    val aid: Long = 0L,
    val title: String,
    val cleanTitle: String = "",
    val artist: String = "",
    val artistMid: Long = 0L,
    val coverUrl: String = "",
    val durationSec: Int = 0,
    val pageIndex: Int = 1,
    val pageTitle: String = "",
    val totalPages: Int = 1,
    val qualityTags: List<String> = emptyList(),
    val playCount: Long = 0L,
    val addedAt: Long = 0L,
) {
    val uniqueKey: String
        get() = if (cid > 0L) "${bvid}_${cid}" else bvid

    fun effectiveTitle(cleanEnabled: Boolean): String {
        val base = if (cleanEnabled && cleanTitle.isNotBlank()) cleanTitle else title
        return if (totalPages > 1 && pageTitle.isNotBlank() && pageTitle != title) {
            "$base · P$pageIndex $pageTitle"
        } else {
            base
        }
    }
}

enum class AudioQuality(
    val id: String,
    val label: String,
    val shortLabel: String,
    val description: String,
    val targetCode: Int,
) {
    AUTO("auto", "自动最高", "AUTO", "按账号权限自动选择最高可用音质", 0),
    HI_RES("hires", "Hi-Res 无损", "Hi-Res", "FLAC 无损音频（需大会员支持）", 30251),
    DOLBY("dolby", "杜比全景声", "Dolby", "杜比全景声音轨（需大会员支持）", 30250),
    HIGH_192K("192k", "高品 192K", "192K", "高清 AAC 192kbps（推荐日常）", 30280),
    STANDARD_132K("132k", "标准 132K", "132K", "均衡音质与流量占用", 30232),
    LOW_64K("64k", "省流 64K", "64K", "弱网环境流畅播放", 30216);

    companion object {
        fun fromId(id: String?): AudioQuality = entries.firstOrNull { it.id == id } ?: HIGH_192K
    }
}

data class AudioStreamResult(
    val url: String,
    val backupUrls: List<String> = emptyList(),
    val qualityId: Int = 30280,
    val qualityLabel: String = "192K",
    val bandwidth: Long = 0L,
    val mimeType: String = "audio/mp4",
    val isLocalCache: Boolean = false,
)

data class VideoPage(
    val cid: Long,
    val page: Int,
    val part: String,
    val durationSec: Int,
)

data class VideoDetail(
    val bvid: String,
    val aid: Long,
    val cid: Long,
    val title: String,
    val desc: String,
    val coverUrl: String,
    val artist: String,
    val artistMid: Long,
    val artistFace: String,
    val durationSec: Int,
    val playCount: Long,
    val pages: List<VideoPage>,
)

data class Playlist(
    val id: Long,
    val name: String,
    val description: String = "",
    val coverUrl: String = "",
    val trackCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val isBiliSynced: Boolean = false,
    val biliMediaId: Long = 0L,
)

data class BiliFavFolder(
    val mediaId: Long,
    val fid: Long,
    val title: String,
    val coverUrl: String,
    val mediaCount: Int,
    val creatorName: String,
    val isCollected: Boolean = false,
)

data class BiliUser(
    val mid: Long,
    val name: String,
    val avatarUrl: String,
    val isVip: Boolean = false,
    val vipLabel: String = "",
    val sign: String = "",
)

data class ArtistProfile(
    val mid: Long,
    val name: String,
    val avatarUrl: String,
    val sign: String = "",
    val tracks: List<Track> = emptyList(),
    val isFollowed: Boolean = false,
    val level: Int = 0,
    val pendantUrl: String = "",
    val officialType: Int = -1,
    val topPhotoUrl: String = "",
    val likesCount: Long = 0L,
    val followingCount: Long = 0L,
    val followerCount: Long = 0L,
    val totalVideoCount: Int = 0,
    val ipLocation: String = "",
)

enum class PlayMode(val label: String) {
    SEQUENCE("列表循环"),
    REPEAT_ONE("单曲循环"),
    SHUFFLE("随机播放"),
    HEARTBEAT("心动模式");

    fun next(): PlayMode = when (this) {
        SEQUENCE -> REPEAT_ONE
        REPEAT_ONE -> SHUFFLE
        SHUFFLE -> HEARTBEAT
        HEARTBEAT -> SEQUENCE
    }
}

enum class RoamMode(val id: String, val label: String, val subtitle: String) {
    SIMILAR("similar", "相似漫游", "贴近当前曲风与歌手，顺滑连播"),
    BALANCED("balanced", "平衡漫游", "熟悉口味与新鲜发现各占一半"),
    EXPLORE("explore", "探索漫游", "跳出舒适区，发掘宝藏翻唱与冷门好歌");

    companion object {
        fun fromId(id: String?): RoamMode = entries.firstOrNull { it.id == id } ?: BALANCED
    }
}

data class EqualizerBandState(
    val bandIndex: Int,
    val centerFreqHz: Int,
    val label: String,
    val levelMb: Int,
    val minMb: Int,
    val maxMb: Int,
)

enum class EqPreset(
    val id: String,
    val label: String,
    val subtitle: String,
    // Relative gain curve in [-1f, 1f] mapped across available hardware bands
    val curve: List<Float>,
) {
    FLAT("flat", "原声直出", "不加音染，忠实还原", listOf(0f, 0f, 0f, 0f, 0f)),
    VOCAL("vocal", "清澈人声", "突出中频齿音与细节", listOf(-0.15f, 0.10f, 0.45f, 0.35f, 0.15f)),
    BASS("bass", "澎湃低频", "增强鼓点与氛围下潜", listOf(0.55f, 0.35f, 0.0f, -0.05f, 0.10f)),
    ACG("acg", "通透二次元", "轻盈高频与明亮人声", listOf(0.20f, 0.05f, 0.25f, 0.40f, 0.45f)),
    NIGHT("night", "深夜柔光", "收敛刺耳高频，耐听护耳", listOf(0.15f, 0.20f, 0.05f, -0.20f, -0.35f)),
    CUSTOM("custom", "自定义", "手动精调每个频段", listOf(0f, 0f, 0f, 0f, 0f));

    companion object {
        fun fromId(id: String?): EqPreset = entries.firstOrNull { it.id == id } ?: FLAT
    }
}

enum class PlayerStyle(
    val id: String,
    val displayName: String,
    val subtitle: String,
) {
    PURE_WHITE_CARD("pure_white", "纯白卡片", "纯白画框封面 · 樱粉极简控键"),
    VINYL_DISC("vinyl", "经典黑胶", "深色黑胶 · 银白唱针"),
    WHITE_VINYL("white_vinyl", "纯白黑胶", "极简纯白皮带唱机");

    companion object {
        fun fromId(id: String?): PlayerStyle = entries.firstOrNull { it.id == id } ?: PURE_WHITE_CARD
    }
}

enum class CommentSortMode(val label: String, val legacySort: Int, val mainMode: Int) {
    HOT("最热", 2, 3),
    LATEST("最新", 0, 2),
}

data class BiliComment(
    val rpid: Long,
    val aid: Long,
    val userName: String,
    val userAvatar: String,
    val userLevel: Int,
    val isUpAuthor: Boolean = false,
    val isPinned: Boolean = false,
    val message: String,
    val likeCount: Long,
    val replyCount: Int,
    val timeDesc: String,
    val location: String = "",
    val isLiked: Boolean = false,
    val pictures: List<String> = emptyList(),
    val subReplies: List<BiliComment> = emptyList(),
)

data class BiliEmote(
    val text: String,
    val url: String,
)

data class UploadedBiliImage(
    val url: String,
    val width: Int,
    val height: Int,
    val sizeKb: Double,
)

data class CommentPageResult(
    val aid: Long,
    val totalCount: Long,
    val comments: List<BiliComment>,
    val hasMore: Boolean,
)

data class BiliFollowing(
    val mid: Long,
    val name: String,
    val avatarUrl: String,
    val sign: String = "",
)

enum class DeepSeekModel(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val subtitle: String,
) {
    V4_FLASH(
        id = "deepseek-flash",
        displayName = "DeepSeek-V4 Flash",
        shortLabel = "V4-flash",
        subtitle = "V4.1-Flash · 极速 1M 上下文，适合高效分析与总结",
    ),
    V4_PRO(
        id = "deepseek-v4-pro",
        displayName = "DeepSeek-V4 Pro",
        shortLabel = "V4-pro",
        subtitle = "V4-Pro 旗舰 · 深度推理与高阶理解，适合复杂剖析",
    ),
    REASONER_R1(
        id = "deepseek-reasoner",
        displayName = "DeepSeek-R1 (Reasoner)",
        shortLabel = "R1",
        subtitle = "经典深度推理模型，擅长多步逻辑推演",
    ),
    CHAT_V3(
        id = "deepseek-chat",
        displayName = "DeepSeek-V3 (Chat)",
        shortLabel = "V3",
        subtitle = "经典对话模型，轻量稳定直答",
    );

    companion object {
        fun fromId(id: String?): DeepSeekModel = when (id?.trim()?.lowercase()) {
            "deepseek-flash", "deepseek-v4-flash", "deepseek-v4.1-flash" -> V4_FLASH
            "deepseek-v4-pro" -> V4_PRO
            "deepseek-chat" -> CHAT_V3
            "deepseek-reasoner" -> REASONER_R1
            else -> V4_FLASH
        }
    }
}

enum class ExternalPlatform(val id: String, val label: String) {
    NETEASE("netease", "网易云音乐"),
    QQ_MUSIC("qq", "QQ 音乐"),
    KUGOU("kugou", "酷狗音乐"),
    TEXT("text", "文本歌单"),
}

data class ImportedSong(
    val title: String,
    val artist: String = "",
    val album: String = "",
    val durationSec: Int = 0,
)

data class ImportedPlaylist(
    val platform: ExternalPlatform,
    val id: String,
    val name: String,
    val coverUrl: String = "",
    val description: String = "",
    val songs: List<ImportedSong>,
)

data class AiMatchedSongItem(
    val source: ImportedSong,
    val candidates: List<Track> = emptyList(),
    val selectedIndex: Int = 0,
    val aiConfidence: Int = 0,
    val aiReason: String = "",
    val isChecked: Boolean = true,
    val usedAi: Boolean = false,
) {
    val selectedTrack: Track?
        get() = candidates.getOrNull(selectedIndex)
}

data class AiRecommendedItem(
    val title: String,
    val artist: String,
    val reason: String,
    val matchedTrack: Track? = null,
    val candidates: List<Track> = emptyList(),
)

data class AiRecognizedSong(
    val songTitle: String,
    val artist: String,
    val note: String = "",
)

enum class HomeMoodTab(val id: String, val label: String, val searchKeyword: String) {
    ALL("all", "全部", ""),
    CHINESE("chinese", "华语", "华语流行 Hi-Res 歌曲"),
    JAPANESE("japanese", "日系", "日语 歌曲 ACG 纯享"),
    INSTRUMENTAL("instrumental", "纯音", "纯音乐 钢琴 氛围 治愈"),
    LIVE("live", "现场", "Live 音乐现场 演唱会 Hi-Res"),
}

data class HomeCuratedPlaylist(
    val id: String,
    val title: String,
    val subtitle: String,
    val tag: String,
    val coverUrl: String,
    val tracks: List<Track>,
    val isAiGenerated: Boolean = false,
)

data class HomeAiCurationResult(
    val tasteSummary: String,
    val playlists: List<HomeCuratedPlaylist>,
    val isAiGenerated: Boolean,
)

enum class ExactVersionPref(
    val id: String,
    val label: String,
    val searchHint: String,
    val aiRequirement: String,
) {
    OFFICIAL("official", "官方原版", "官方 MV 原版", "严格优先官方 MV、原唱录音室原版或唱片公司官方投稿，坚决排除翻唱/鬼畜/混剪/变速"),
    SONY_MUSIC_CHINA(
        id = "sony_music_cn",
        label = "索尼音乐中国",
        searchHint = "索尼音乐中国 官方",
        aiRequirement = "严格优先 B 站官方认证账号「索尼音乐中国」（UID 486906719）及其索尼音乐官方矩阵账号（索尼音乐娱乐/Sony Music/THE FIRST TAKE）发布的官方正版完整单曲或官方 MV，坚决排除预告片、Teaser、花絮、采访、混剪与翻唱；若索尼音乐中国曲库确未收录该曲，则切换全站最佳官方正版音源并在结论中说明",
    ),
    UNIVERSAL_MUSIC_CHINA(
        id = "universal_music_cn",
        label = "环球音乐中国",
        searchHint = "环球音乐中国 官方",
        aiRequirement = "严格优先 B 站官方认证账号「环球音乐中国」（UID 669334488）及其环球音乐官方矩阵账号（Universal Music/UMG/宝丽金/Republic/Interscope/Def Jam）发布的官方正版完整单曲或官方 MV，坚决排除预告片、Teaser、花絮、采访、混剪与翻唱；若环球音乐中国曲库确未收录该曲，则切换全站最佳官方正版音源并在结论中说明",
    ),
    HIRES("hires", "Hi-Res 无损", "Hi-Res 无损 纯享", "严格优先 Hi-Res、FLAC、无损、杜比或母带级纯享音频，音质与完整度最高优先"),
    PURE("pure", "纯享版", "纯享 完整版 音频", "严格优先无念白、无片头片尾杂音、适合纯听歌循环的纯享完整版"),
    COVER("cover", "优质翻唱", "翻唱 治愈 高质量", "严格优先高口碑、人声清澈、编曲用心的优质翻唱版本"),
    INSTRUMENTAL("instrumental", "伴奏纯音", "伴奏 纯音乐 钢琴版", "严格优先官方伴奏、纯音乐或高质量乐器演奏版（无人声）");
}

data class ExactMatchResult(
    val songTitle: String,
    val artist: String,
    val pref: ExactVersionPref,
    val candidates: List<Track>,
    val selectedIndex: Int = 0,
    val confidence: Int = 0,
    val verdict: String = "",
    val usedAi: Boolean = false,
) {
    val selectedTrack: Track?
        get() = candidates.getOrNull(selectedIndex)
}

enum class ArticleTopicTab(
    val id: String,
    val label: String,
    val enLabel: String,
    val biliCid: Int,
    val seedQueries: List<String>,
    val isMoreCategory: Boolean = false,
) {
    ALL(
        id = "all",
        label = "精选推荐",
        enLabel = "For You",
        biliCid = 0,
        seedQueries = listOf("日常 分享 真实经历", "独立游戏 评测 推荐", "动画 深度解析 漫评", "AI 科技 数码 体验"),
    ),
    DAILY(
        id = "daily",
        label = "用户日常",
        enLabel = "Daily",
        biliCid = 3,
        seedQueries = listOf(
            "日常 分享 真实经历",
            "校园 生活 吐槽 记录",
            "美食 萌宠 随拍 日常",
            "打工人 大学生 日常 趣事",
            "旅行 见闻 生活 记录",
            "生活 日常 碎碎念 分享",
        ),
    ),
    DYNAMICS(
        id = "dynamics",
        label = "空间动态",
        enLabel = "Dynamics",
        biliCid = 0,
        seedQueries = listOf("B站 动态 日常 随拍", "UP主 空间动态 图文"),
    ),
    ACG(
        id = "acg",
        label = "二次元",
        enLabel = "ACG",
        biliCid = 2,
        seedQueries = listOf("动画 深度解析", "新番 漫评", "二次元 美术 设定", "漫画 推荐"),
    ),
    GAME(
        id = "game",
        label = "游戏攻略",
        enLabel = "Guides",
        biliCid = 1,
        seedQueries = listOf("游戏 攻略 一图流", "保姆级 教程 配队 攻略", "全收集 路线 攻略", "BOSS 打法 技巧 攻略"),
    ),
    TECH(
        id = "tech",
        label = "科技数码",
        enLabel = "Tech",
        biliCid = 17,
        seedQueries = listOf("AI 工具 评测", "数码 体验分享", "效率 软件 推荐", "科技 深度解读"),
    ),
    GAME_ZONE(
        id = "game_zone",
        label = "游戏专区",
        enLabel = "Gaming",
        biliCid = 1,
        seedQueries = listOf(
            "Steam 独立游戏 评测 推荐",
            "主机游戏 剧情 解析 杂谈",
            "单机大作 深度体验 感想",
            "任天堂 Switch PS5 游戏安利",
            "游戏 资讯 盘点 社区热议",
            "游戏 世界观 美术 设计 赏析",
        ),
    ),
    OTHER(
        id = "other",
        label = "其他",
        enLabel = "Other",
        biliCid = 0,
        seedQueries = emptyList(),
    ),
    // === 9 Additional Official Bilibili Categories under 「更多」 (exact original set from v1.1/v1.2) ===
    MOVIES(
        id = "movies",
        label = "影视影评",
        enLabel = "Movies",
        biliCid = 28,
        seedQueries = listOf("电影 深度影评 解析", "高分 剧集 推荐 影评", "纪录片 观后感 推荐", "冷门佳片 影评"),
        isMoreCategory = true,
    ),
    FOOD(
        id = "food",
        label = "美食探店",
        enLabel = "Food",
        biliCid = 13,
        seedQueries = listOf("美食 探店 分享", "家常菜 食谱 教程", "城市 宝藏小店 美食", "夜宵 甜品 测评"),
        isMoreCategory = true,
    ),
    PETS(
        id = "pets",
        label = "萌宠日常",
        enLabel = "Pets",
        biliCid = 21,
        seedQueries = listOf("猫咪 日常 萌宠", "养猫 养狗 经验分享", "小狗 搞笑 日常 随拍", "宠物 治愈 记录"),
        isMoreCategory = true,
    ),
    HISTORY(
        id = "history",
        label = "人文历史",
        enLabel = "History",
        biliCid = 25,
        seedQueries = listOf("历史 科普 深度长文", "冷知识 人文 故事", "中国历史 世界史 解析", "博物馆 文物 故事"),
        isMoreCategory = true,
    ),
    PHOTOGRAPHY(
        id = "photography",
        label = "摄影美学",
        enLabel = "Photo",
        biliCid = 38,
        seedQueries = listOf("摄影 扫街 分享", "相机 镜头 评测 调色", "旅行 风光 摄影 游记", "手机摄影 构图 技巧"),
        isMoreCategory = true,
    ),
    ILLUSTRATION(
        id = "illustration",
        label = "画师二创",
        enLabel = "Art",
        biliCid = 43,
        seedQueries = listOf("插画 画师 作品赏析", "同人 二创 绘画", "原创 OC 设定集", "板绘 美术 分享"),
        isMoreCategory = true,
    ),
    NOVEL(
        id = "novel",
        label = "小说文学",
        enLabel = "Novel",
        biliCid = 16,
        seedQueries = listOf("轻小说 推荐 书评", "短篇小说 原创 故事", "好书 推荐 读书笔记", "同人文 剧情 赏析"),
        isMoreCategory = true,
    ),
    STUDY(
        id = "study",
        label = "学习专区",
        enLabel = "Study",
        biliCid = 41,
        seedQueries = listOf("考研复习", "英语学习", "高考数学", "学习方法", "编程入门", "读书笔记", "四六级备考", "自学教程"),
    ),
    AUTO_SPORTS(
        id = "auto_sports",
        label = "汽车运动",
        enLabel = "Auto",
        biliCid = 27,
        seedQueries = listOf("汽车 评测 试驾体验", "新能源 车评 分享", "健身 增肌 训练笔记", "骑行 跑步 户外 装备"),
        isMoreCategory = true,
    );

    val isThirdPartyOther: Boolean get() = this == OTHER

    companion object {
        // Keep legacy IDs for stored items and external feed classification.
        val biliPrimaryTabs = listOf(ALL, DAILY, DYNAMICS, ACG, GAME, TECH, STUDY, MOVIES, FOOD)
        val primaryTabs get() = biliPrimaryTabs
        val biliAllTabs get() = biliPrimaryTabs
        val moreTabs get() = emptyList<ArticleTopicTab>()
    }
}

@Serializable
data class BiliArticleItem(
    val id: Long,
    val title: String,
    val summary: String = "",
    val coverUrl: String = "",
    val imageUrls: List<String> = emptyList(),
    val authorName: String = "",
    val authorMid: Long = 0L,
    val authorAvatar: String = "",
    val authorPendantUrl: String = "",
    // Bilibili official_verify.type: 0 = 个人认证(黄闪电), 1 = 机构/官方认证(蓝闪电), -1 = 无认证
    val authorOfficialType: Int = -1,
    val authorLevel: Int = 0,
    val categoryName: String = "",
    val viewCount: Long = 0L,
    val likeCount: Long = 0L,
    val replyCount: Long = 0L,
    val favoriteCount: Long = 0L,
    val publishTimeSec: Long = 0L,
    val ipLocation: String = "",
    val isOriginal: Boolean = false,
    val tags: List<String> = emptyList(),
    val isLiked: Boolean = false,
    val isFavorited: Boolean = false,
    val isAuthorFollowed: Boolean = false,
    val aiReason: String = "",
    val aiTag: String = "",
    // Non-blank when this item comes from Bilibili Space Dynamics (空间动态) instead of cv column
    val dynamicId: String = "",
    // Non-blank when a forwarded dynamic references an original dynamic/article/video ID
    val origContentId: String = "",
    val commentOid: Long = 0L,
    val commentType: Int = 12,
    val fullBodyText: String = "",
    val dynamicBvid: String = "",
    val videoDurationText: String = "",
    val danmakuCount: Long = 0L,
    val pubActionText: String = "",
    val isSupplementalDynamic: Boolean = false,
    // Structured metadata for 2F X-style social feed (all optional with safe defaults for old caches)
    val isSynthesizedTitle: Boolean = false,
    val isForwardDynamic: Boolean = false,
    val forwardCommentText: String = "",
    val origAuthorName: String = "",
    val origAuthorMid: Long = 0L,
    val origAuthorAvatar: String = "",
    val origPublishTimeSec: Long = 0L,
    val origTitle: String = "",
    val origBodyText: String = "",
    val origImageUrls: List<String> = emptyList(),
    val origVideoBvid: String = "",
    val origVideoDurationText: String = "",
    val origUnavailable: Boolean = false,
    val imageDimensions: List<String> = emptyList(),
    val isVideoPortrait: Boolean = false,
) {
    val isDynamic: Boolean get() = dynamicId.isNotBlank()
    val isAcFunArticle: Boolean get() = commentType == ACFUN_COMMENT_TYPE
    val effectiveCommentOid: Long get() = if (commentOid > 0L) commentOid else id
    val effectiveCommentType: Int get() = when {
        isAcFunArticle -> ACFUN_COMMENT_TYPE
        isDynamic && commentType > 0 -> commentType
        else -> 12
    }
    val canonicalRecId: String get() = when {
        isAcFunArticle -> "acfun:$id"
        dynamicId.isNotBlank() -> dynamicId
        else -> id.toString()
    }
    val secondaryRecId: String get() = origContentId.ifBlank { if (dynamicId.isNotBlank() && id > 0L) id.toString() else "" }

    companion object {
        const val ACFUN_COMMENT_TYPE: Int = 9003
    }
}

sealed class BiliArticleBlock {
    data class Heading(val text: String) : BiliArticleBlock()
    data class Paragraph(val text: String) : BiliArticleBlock()
    data class Quote(val text: String) : BiliArticleBlock()
    data class Image(val url: String, val caption: String = "") : BiliArticleBlock()
    data object Divider : BiliArticleBlock()
}

data class BiliArticleDetail(
    val item: BiliArticleItem,
    val blocks: List<BiliArticleBlock>,
    val originImages: List<String> = emptyList(),
    val readUrl: String = "https://www.bilibili.com/read/cv${item.id}",
)

data class ArticleCurationResult(
    val articles: List<BiliArticleItem>,
    val summaryHint: String = "",
    val usedAi: Boolean = false,
    val nextDynamicOffset: String = "",
    val hasMore: Boolean = true,
)

@Serializable
data class ArticleFeedbackProfile(
    val likedTags: List<String> = emptyList(),
    val likedAuthors: List<String> = emptyList(),
    val dislikedTags: List<String> = emptyList(),
    val dislikedAuthors: List<String> = emptyList(),
    val mutedKeywords: List<String> = emptyList(),
    val dislikedReasons: List<String> = emptyList(),
    val hiddenArticleIds: List<Long> = emptyList(),
    val hiddenGlobalIds: List<String> = emptyList(),
    val reducedPlatforms: List<String> = emptyList(),
) {
    val hasAnyPreference: Boolean
        get() = likedTags.isNotEmpty() ||
            likedAuthors.isNotEmpty() ||
            dislikedTags.isNotEmpty() ||
            dislikedAuthors.isNotEmpty() ||
            mutedKeywords.isNotEmpty() ||
            dislikedReasons.isNotEmpty() ||
            reducedPlatforms.isNotEmpty()
}

// =========================================================================
// Little TV (小电视) — YouTube-Style Bilibili Video Space Models
// =========================================================================

enum class LittleTvTab(
    val id: String,
    val label: String,
    val regionRid: Int,
    val seedQueries: List<String>,
) {
    HOME(
        id = "home",
        label = "主页",
        regionRid = 0,
        seedQueries = listOf(
            "高分 必看 深度长视频",
            "纪录片 人文 科普 精选",
            "科技 评测 体验 完整版",
            "宝藏 UP主 精选 视频",
        ),
    ),
    FOLLOWING(
        id = "following",
        label = "关注UP",
        regionRid = 0,
        seedQueries = emptyList(),
    ),
    RANKING(
        id = "ranking",
        label = "全区排行榜",
        regionRid = 0,
        seedQueries = emptyList(),
    ),
    STUDY(
        id = "study",
        label = "学习",
        regionRid = 36,
        seedQueries = listOf(
            "知识 科普 深度讲解",
            "英语 学习 方法 干货",
            "效率 学习 方法 干货",
            "历史 人文 纪录片 解读",
            "硬核 科学 思维 公开课",
        ),
    ),
    MIKU(
        id = "miku",
        label = "初音未来",
        regionRid = 0,
        seedQueries = listOf(
            "初音未来 MIKU 演唱会 现场",
            "初音未来 原创曲 PV 殿堂曲",
            "VOCALOID 初音未来 术力口",
            "初音未来 魔法未来 Live",
            "初音未来 翻调 精选 MV",
        ),
    ),
    DANCE(
        id = "dance",
        label = "舞蹈",
        regionRid = 129,
        seedQueries = listOf(
            "宅舞 翻跳 4K 纯享",
            "中国舞 古典舞 惊艳 舞台",
            "街舞 编舞 齐舞 现场",
            "韩舞 KPOP 翻跳 精选",
            "二次元 舞蹈 漫展 宅舞",
        ),
    ),
    KICHIKU(
        id = "kichiku",
        label = "鬼畜",
        regionRid = 119,
        seedQueries = listOf(
            "鬼畜调教 全明星 精选",
            "人力VOCALOID 鬼畜 翻唱",
            "鬼畜剧场 爆笑 名场面",
            "鬼畜 音MAD 高能 混剪",
            "经典 鬼畜 洗脑 整活",
        ),
    ),
    AI_CONTENT(
        id = "ai_content",
        label = "AI内容",
        regionRid = 188,
        seedQueries = listOf(
            "AI 大模型 最新前沿 实测",
            "DeepSeek Claude GPT AI 教程",
            "AI 绘画 视频生成 工作流",
            "AI Agent 编程 实战 应用",
            "人工智能 开源 模型 深度解析",
        ),
    ),
}

@Serializable
data class BiliVideoItem(
    val bvid: String,
    val aid: Long = 0L,
    val cid: Long = 0L,
    val title: String,
    val desc: String = "",
    val coverUrl: String = "",
    val authorName: String = "",
    val authorMid: Long = 0L,
    val authorAvatar: String = "",
    val authorPendantUrl: String = "",
    val authorOfficialType: Int = -1,
    val authorLevel: Int = 0,
    val durationSec: Int = 0,
    val viewCount: Long = 0L,
    val likeCount: Long = 0L,
    val coinCount: Long = 0L,
    val replyCount: Long = 0L,
    val favoriteCount: Long = 0L,
    val publishTimeSec: Long = 0L,
    val tname: String = "",
    val aiTag: String = "",
    val isLiked: Boolean = false,
    val isCoined: Boolean = false,
    val isFavorited: Boolean = false,
    val isAuthorFollowed: Boolean = false,
    val sourcePlatform: String = "bilibili",
    val isPortrait: Boolean = false,
) {
    val isAcFun: Boolean
        get() = sourcePlatform.equals("acfun", ignoreCase = true) ||
            bvid.startsWith("ac", ignoreCase = true)

    val isYouTube: Boolean
        get() = sourcePlatform.equals("youtube", ignoreCase = true) ||
            bvid.startsWith("yt_", ignoreCase = true)

    val youTubeVideoId: String
        get() = bvid.removePrefix("yt_").removePrefix("YT_").trim()

    fun toAudioTrack(): Track {
        return Track(
            bvid = bvid,
            cid = cid,
            aid = aid,
            title = title,
            cleanTitle = title,
            artist = authorName,
            artistMid = authorMid,
            coverUrl = coverUrl,
            durationSec = durationSec,
            playCount = viewCount,
        )
    }
}

data class BiliVideoQualityOption(
    val qn: Int,
    val label: String,
    val videoUrl: String,
    val videoBackups: List<String> = emptyList(),
    val audioUrl: String = "",
    val audioBackups: List<String> = emptyList(),
    val mimeType: String = "video/mp4",
    val isMuxedDurl: Boolean = false,
    val isHls: Boolean = false,
    val referer: String = "",
    val width: Int = 0,
    val height: Int = 0,
)

data class BiliVideoPlayResult(
    val cid: Long,
    val options: List<BiliVideoQualityOption>,
    val activeIndex: Int,
)

data class VideoCurationResult(
    val videos: List<BiliVideoItem>,
    val summaryHint: String = "",
    val usedAi: Boolean = false,
    val hasMore: Boolean = true,
)

enum class VideoAspectMode(
    val id: String,
    val label: String,
    val description: String,
) {
    FIT("fit", "适应", "保持视频原始比例，不变形不裁切"),
    CROP("crop", "铺满", "等比放大铺满画面，无黑边不变形"),
    FILL("fill", "拉伸", "强制拉伸填满播放区域"),
    RATIO_16_9("16_9", "16:9", "强制按 16:9 宽屏比例显示"),
    RATIO_4_3("4_3", "4:3", "强制按 4:3 传统比例显示");

    companion object {
        fun fromId(id: String?): VideoAspectMode =
            entries.firstOrNull { it.id == id } ?: FIT
    }
}

data class BiliDanmakuItem(
    val timeMs: Long,
    val text: String,
    // Bilibili mode: 1/2/3 = rolling, 4 = bottom fixed, 5 = top fixed
    val mode: Int = 1,
    val colorRgb: Int = 0xFFFFFF,
    val fontSizeSp: Int = 25,
)

@Serializable
data class DanmakuConfig(
    val enabled: Boolean = true,
    // 0.25f = 1/4屏, 0.50f = 半屏, 0.75f = 3/4屏, 1.0f = 全屏
    val areaFraction: Float = 0.50f,
    // 0.6f .. 1.5f (default 1.0f = 100%)
    val fontScale: Float = 1.0f,
    // 0.1f .. 1.0f (default 0.85f = 85%)
    val opacity: Float = 0.85f,
    // 0.5f .. 2.0f (default 1.0f = 适中)
    val speedMultiplier: Float = 1.0f,
)

data class BiliVideoSubtitleLine(
    val fromSec: Double,
    val toSec: Double,
    val content: String,
)

data class BiliVideoChapter(
    val title: String,
    val timestampSec: Int,
)

data class BiliVideoAiContext(
    val bvid: String,
    val title: String,
    val authorName: String,
    val durationSec: Int,
    val desc: String = "",
    val tname: String = "",
    val tags: List<String> = emptyList(),
    val officialSummary: String = "",
    val chapters: List<BiliVideoChapter> = emptyList(),
    val subtitles: List<BiliVideoSubtitleLine> = emptyList(),
    val topComments: List<String> = emptyList(),
    val sampledDanmakus: List<Pair<Int, String>> = emptyList(),
) {
    val sourceSummaryBadge: String
        get() = when {
            subtitles.isNotEmpty() && chapters.isNotEmpty() -> "已读取完整字幕与章节"
            subtitles.isNotEmpty() -> "已读取视频字幕（${subtitles.size}句）"
            officialSummary.isNotBlank() || chapters.isNotEmpty() -> "已读取视频大纲与分段"
            sampledDanmakus.isNotEmpty() || topComments.isNotEmpty() -> "已读取简介、弹幕与热评"
            else -> "基于视频基础信息"
        }

    fun formatTimestamp(sec: Int): String {
        val safe = sec.coerceAtLeast(0)
        val h = safe / 3600
        val m = (safe % 3600) / 60
        val s = safe % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

    fun buildPromptContext(): String = buildString {
        appendLine("【视频信息】")
        appendLine("标题：$title")
        if (authorName.isNotBlank()) appendLine("UP主：$authorName")
        if (tname.isNotBlank()) appendLine("分区：$tname")
        if (durationSec > 0) appendLine("总时长：${formatTimestamp(durationSec)}（共 ${durationSec} 秒）")
        if (tags.isNotEmpty()) appendLine("标签：${tags.take(10).joinToString("、")}")
        if (desc.isNotBlank()) appendLine("简介：${desc.replace("\n", " ").take(420)}")

        if (officialSummary.isNotBlank()) {
            appendLine("\n【官方内容概要】")
            appendLine(officialSummary.take(650))
        }

        if (chapters.isNotEmpty()) {
            appendLine("\n【视频章节与时间轴】")
            chapters.take(24).forEach { ch ->
                appendLine("[${formatTimestamp(ch.timestampSec)}] ${ch.title}")
            }
        }

        if (subtitles.isNotEmpty()) {
            appendLine("\n【视频真实字幕逐字稿（带时间轴）】")
            // Sample evenly if transcript is very long so the entire video timeline is covered inside ~5200 chars
            val maxChars = 5200
            val sb = StringBuilder()
            val step = if (subtitles.size > 160) (subtitles.size / 140).coerceAtLeast(1) else 1
            var lastStampSec = -999
            var idx = 0
            while (idx < subtitles.size && sb.length < maxChars) {
                val line = subtitles[idx]
                val sec = line.fromSec.toInt().coerceAtLeast(0)
                if (sec - lastStampSec >= 18 || idx == 0) {
                    sb.append('[').append(formatTimestamp(sec)).append("] ")
                    lastStampSec = sec
                }
                sb.append(line.content).append(' ')
                idx += step
            }
            appendLine(sb.toString().trim())
        }

        if (sampledDanmakus.isNotEmpty()) {
            appendLine("\n【高能弹幕时间点参考】")
            sampledDanmakus.take(36).forEach { (sec, text) ->
                appendLine("[${formatTimestamp(sec)}] $text")
            }
        }

        if (topComments.isNotEmpty()) {
            appendLine("\n【评论区高赞讨论】")
            topComments.take(8).forEachIndexed { i, c ->
                appendLine("${i + 1}. ${c.replace("\n", " ").take(140)}")
            }
        }
    }
}

data class VideoAiChatMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val modelLabel: String = "",
    val relatedVideos: List<BiliVideoItem> = emptyList(),
    val isError: Boolean = false,
)

enum class VideoAiThinkingDepth(
    val id: String,
    val shortLabel: String,
    val label: String,
    val badge: String,
    val description: String,
    val deepSeekEffort: String,
    val standardEffort: String,
    val maxTokens: Int,
) {
    LOW(
        id = "low",
        shortLabel = "低",
        label = "低深度",
        badge = "低 · 快速",
        description = "低思考预算，优先响应速度，精炼提炼核心结论",
        deepSeekEffort = "low",
        standardEffort = "low",
        maxTokens = 1600,
    ),
    MEDIUM(
        id = "medium",
        shortLabel = "中",
        label = "中深度",
        badge = "中 · 均衡",
        description = "中等思考预算，兼顾分析深度与速度，适合日常总结与追问",
        deepSeekEffort = "medium",
        standardEffort = "medium",
        maxTokens = 2800,
    ),
    HIGH(
        id = "high",
        shortLabel = "高",
        label = "高深度",
        badge = "高 · 深度",
        description = "最高思考预算，结合字幕、弹幕与热评系统拆解深层逻辑与细节",
        deepSeekEffort = "max",
        standardEffort = "high",
        maxTokens = 4800,
    );

    companion object {
        fun fromId(id: String?): VideoAiThinkingDepth = when (id?.trim()?.lowercase()) {
            "low", "fast" -> LOW
            "medium", "balanced" -> MEDIUM
            "high", "deep" -> HIGH
            else -> MEDIUM
        }
    }
}

data class BiliVideoFavFolderOption(
    val mediaId: Long,
    val title: String,
    val mediaCount: Int = 0,
    val isPrivate: Boolean = false,
    val containsVideo: Boolean = false,
)

data class BiliUserProfileMeta(
    val mid: Long,
    val name: String = "",
    val avatarUrl: String = "",
    val pendantUrl: String = "",
    val level: Int = 0,
    val officialType: Int = -1,
    val sign: String = "",
    val followerCount: Long = 0L,
    val followingCount: Long = 0L,
    val topPhotoUrl: String = "",
    val likesCount: Long = 0L,
)

data class BiliWatchHistoryItem(
    val video: BiliVideoItem,
    val progressSec: Int = 0,
    val viewAtSec: Long = 0L,
    val business: String = "archive",
)

data class BiliWatchHistoryPage(
    val items: List<BiliWatchHistoryItem>,
    val nextMax: Long = 0L,
    val nextViewAt: Long = 0L,
    val nextBusiness: String = "",
    val hasMore: Boolean = false,
)

data class BiliFavArticlePage(
    val items: List<BiliArticleItem>,
    val hasMore: Boolean = false,
)

data class BiliFollowingVideoPage(
    val videos: List<BiliVideoItem>,
    val nextOffset: String = "",
    val hasMore: Boolean = false,
)




