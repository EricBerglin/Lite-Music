package com.bilipure.music.core.feed

import com.bilipure.music.domain.model.ArticleTopicTab
import java.util.Locale

data class FeedClassificationResult(
    val primaryCategory: ArticleTopicTab,
    val secondaryCategory: String,
    val entityTags: List<String>,
    val confidence: Double,
)

/**
 * 3-Tier Local Intelligent Content Classification Engine:
 * - Tier 1: Main channel ([ArticleTopicTab])
 * - Tier 2: Sub-topic (e.g., 二次元游戏 / Steam游戏 / 小米与HyperOS / AI工具 / 新番 / 游戏音乐)
 * - Tier 3: Entity & interest tags (原神 / 星穹铁道 / 明日方舟 / 终末地 / 鸣潮 / 绝区零 / Steam / DeepSeek / Android / 小米 / 初音未来...)
 *
 * Works 100% locally without requiring any AI API key.
 */
class FeedCategoryClassifier {

    private val entityDictionary: List<Pair<String, List<String>>> = listOf(
        "原神" to listOf("原神", "genshin", "雷电将军", "枫丹", "纳塔", "璃月", "须弥", "提瓦特"),
        "星穹铁道" to listOf("星穹铁道", "崩铁", "star rail", "匹诺康尼", "翁法罗斯"),
        "明日方舟" to listOf("明日方舟", "arknights", "罗德岛", "泰拉"),
        "终末地" to listOf("终末地", "endfield"),
        "鸣潮" to listOf("鸣潮", "wuthering waves"),
        "绝区零" to listOf("绝区零", "zzz", "zenless"),
        "Steam" to listOf("steam", "v社", "valve", "steam deck", "夏促", "冬促", "特卖"),
        "Nintendo" to listOf("任天堂", "switch", "ns2", "塞尔达", "马力欧", "宝可梦", "喷射战士"),
        "PlayStation" to listOf("ps5", "playstation", "索尼互动", "psn"),
        "DeepSeek" to listOf("deepseek", "深度求索"),
        "AI大模型" to listOf("openai", "chatgpt", "gpt-", "claude", "gemini", "llm", "大模型", "qwen", "通义", "智能体", "agent", "mcp"),
        "Android" to listOf("android", "安卓", "鸿蒙", "harmonyos", "pixel"),
        "小米" to listOf("小米", "redmi", "红米", "hyperos", "澎湃os", "雷军", "su7"),
        "苹果" to listOf("iphone", "ipad", "macbook", "macos", "ios", "apple", "苹果", "vision pro", "m4", "m5"),
        "显卡硬件" to listOf("rtx", "nvidia", "英伟达", "amd", "ryzen", "锐龙", "intel", "显卡", "cpu", "主板", "ssd"),
        "初音未来" to listOf("初音未来", "miku", "vocaloid", "v家", "术力口", "镜音", "巡音"),
        "黑神话" to listOf("黑神话", "悟空", "游戏科学"),
        "独立游戏" to listOf("独立游戏", "肉鸽", "roguelike", "类银河", "像素风", "steam新品节"),
    )

    private data class SubTopicRule(
        val tab: ArticleTopicTab,
        val subTopic: String,
        val titleWeight: Double,
        val strongKeywords: List<String>,
        val normalKeywords: List<String> = emptyList(),
    )

    private val rules: List<SubTopicRule> = listOf(
        // High-precision intent rules first so specific sub-intents win over generic entity names!
        // e.g. 「原神雷电将军同人绘画」 -> 画师二创 / 二次元游戏
        SubTopicRule(
            tab = ArticleTopicTab.ILLUSTRATION,
            subTopic = "同人创作",
            titleWeight = 3.2,
            strongKeywords = listOf("同人绘画", "同人图", "同人画", "插画", "画师", "板绘", "手绘", "线稿", "oc设定", "立绘赏析", "约稿", "厚涂"),
            normalKeywords = listOf("二创", "绘", "原画", "美图", "cosplay", "画集"),
        ),
        // e.g. 「原神雷电将军圣遗物搭配」 -> 游戏攻略 / 角色培养
        SubTopicRule(
            tab = ArticleTopicTab.GAME,
            subTopic = "角色培养",
            titleWeight = 3.1,
            strongKeywords = listOf("圣遗物", "配队", "命座", "遗器", "光锥", "声骸", "驱动盘", "干员测评", "基建", "一图流", "保姆级", "全收集", "打法攻略", "通关攻略", "加点", "出装"),
            normalKeywords = listOf("攻略", "教程", "路线", "宝箱", "深渊", "boss打法", "养成", "技能解析"),
        ),
        // e.g. 「原神枫丹交响音乐会」 or 「有哪些让人百听不厌的歌曲？」 -> 音乐世界
        SubTopicRule(
            tab = ArticleTopicTab.MUSIC_WORLD,
            subTopic = "游戏音乐",
            titleWeight = 3.0,
            strongKeywords = listOf("交响音乐会", "音乐会", "原声带", "ost", "游戏音乐", "乐评", "专辑评测", "单曲赏析", "编曲", "混音", "钢琴曲", "吉他谱", "初音未来", "vocaloid", "术力口", "live现场", "百听不厌的歌", "歌曲", "歌单", "演唱会"),
            normalKeywords = listOf("音乐", "歌手", "乐队", "唱片", "黑胶", "耳机音质", "hifi", "单曲", "专辑"),
        ),
        // AI Frontier
        SubTopicRule(
            tab = ArticleTopicTab.AI_FRONTIER,
            subTopic = "AI工具",
            titleWeight = 2.8,
            strongKeywords = listOf("deepseek", "openai", "chatgpt", "claude", "gemini", "大模型", "人工智能", "ai模型", "ai工具", "智能体", "agent", "开源模型", "sora", "文生视频", "ai编程", "mcp", "新模型", "token"),
            normalKeywords = listOf("ai", "算力", "gpu训练", "推理", "多模态", "机器学习"),
        ),
        // Gaming verticals
        SubTopicRule(
            tab = ArticleTopicTab.GAME_ZONE,
            subTopic = "独立游戏",
            titleWeight = 2.4,
            strongKeywords = listOf("独立游戏", "肉鸽", "roguelike", "类银河恶魔城", "steam新品节", "核周报", "核聚变", "触乐"),
            normalKeywords = listOf("indie", "像素", "独游"),
        ),
        SubTopicRule(
            tab = ArticleTopicTab.GAME_ZONE,
            subTopic = "Steam游戏",
            titleWeight = 2.3,
            strongKeywords = listOf("steam", "史低", "喜加一", "游戏折扣", "特卖", "发售日", "实机演示", "试玩评测", "版本前瞻", "前瞻直播"),
            normalKeywords = listOf("单机", "主机", "ps5", "switch", "xbox", "任天堂", "3a", "rpg", "游戏评测", "dlc", "重制版", "玩家", "电竞"),
        ),
        SubTopicRule(
            tab = ArticleTopicTab.GAME_ZONE,
            subTopic = "二次元游戏",
            titleWeight = 2.2,
            strongKeywords = listOf("原神", "星穹铁道", "明日方舟", "终末地", "鸣潮", "绝区零", "崩坏", "碧蓝档案", "蔚蓝档案", "尘白禁区", "少前"),
            normalKeywords = listOf("二游", "卡池", "抽卡", "版本更新", "前瞻"),
        ),
        // ACG
        SubTopicRule(
            tab = ArticleTopicTab.ACG,
            subTopic = "新番动画",
            titleWeight = 2.6,
            strongKeywords = listOf("新番", "番剧", "每日放送", "动画评分", "漫评", "动漫", "bangumi", "剧场版", "声优", "cv", "轻小说", "漫画", "京阿尼", "ufotable", "mappa", "日本动画", "国漫"),
            normalKeywords = listOf("二次元", "动画", "番", "宅", "手办", "谷子"),
        ),
        // Tech verticals
        SubTopicRule(
            tab = ArticleTopicTab.TECH,
            subTopic = "小米与HyperOS",
            titleWeight = 2.6,
            strongKeywords = listOf("小米", "redmi", "红米", "hyperos", "澎湃os", "xiaomi"),
            normalKeywords = listOf("米家", "雷军"),
        ),
        SubTopicRule(
            tab = ArticleTopicTab.TECH,
            subTopic = "安卓手机",
            titleWeight = 2.4,
            strongKeywords = listOf("android", "安卓", "骁龙", "天玑", "一加", "oppo", "vivo", "华为", "鸿蒙", "三星", "旗舰机", "旗舰手机", "手机评测"),
            normalKeywords = listOf("手机", "芯片", "电池", "快充", "屏幕"),
        ),
        SubTopicRule(
            tab = ArticleTopicTab.TECH,
            subTopic = "苹果设备",
            titleWeight = 2.4,
            strongKeywords = listOf("iphone", "ipad", "macbook", "macos", "ios", "apple", "苹果", "airpods", "vision pro"),
            normalKeywords = listOf("mac", "safari", "app store"),
        ),
        SubTopicRule(
            tab = ArticleTopicTab.TECH,
            subTopic = "电脑硬件",
            titleWeight = 2.5,
            strongKeywords = listOf("rtx", "显卡", "nvidia", "英伟达", "amd", "锐龙", "intel", "cpu", "主板", "固态硬盘", "ssd", "内存", "显示器", "机械键盘", "笔记本", "装机"),
            normalKeywords = listOf("硬件", "外设", "散热", "跑分"),
        ),
        SubTopicRule(
            tab = ArticleTopicTab.TECH,
            subTopic = "软件应用",
            titleWeight = 2.2,
            strongKeywords = listOf("开源", "github", "app推荐", "软件分享", "效率工具", "docker", "linux", "windows", "浏览器", "插件", "kotlin", "python", "rust"),
            normalKeywords = listOf("编程", "代码", "开发", "服务器", "nas", "数码", "科技"),
        ),
        // Q&A (kept lower weight than domain-specific verticals so "如何评价原神/DeepSeek/电影" routes to the true domain!)
        SubTopicRule(
            tab = ArticleTopicTab.QA,
            subTopic = "知识问答",
            titleWeight = 1.2,
            strongKeywords = listOf("科普", "原理", "冷知识", "是什么原理", "科学解释", "注意事项"),
            normalKeywords = listOf("如何评价", "怎么看待", "为什么", "有哪些", "是什么体验", "怎么选", "值得买吗", "求推荐", "请教", "问答"),
        ),
        // Lifestyle & specialized channels
        SubTopicRule(
            tab = ArticleTopicTab.MOVIES,
            subTopic = "影视影评",
            titleWeight = 2.5,
            strongKeywords = listOf("影评", "电影", "剧集", "美剧", "日剧", "纪录片", "票房", "导演", "奥斯卡", "豆瓣高分", "电视剧"),
        ),
        SubTopicRule(
            tab = ArticleTopicTab.PHOTOGRAPHY,
            subTopic = "摄影美学",
            titleWeight = 2.4,
            strongKeywords = listOf("摄影", "相机", "镜头", "富士", "索尼微单", "佳能", "尼康", "扫街", "风光摄影", "人像摄影", "调色", "胶片"),
        ),
        SubTopicRule(
            tab = ArticleTopicTab.NOVEL,
            subTopic = "小说文学",
            titleWeight = 2.3,
            strongKeywords = listOf("书评", "小说", "轻小说", "文学", "读书笔记", "好书推荐", "科幻小说", "推理小说"),
        ),
        SubTopicRule(
            tab = ArticleTopicTab.FOOD,
            subTopic = "美食探店",
            titleWeight = 2.4,
            strongKeywords = listOf("美食", "探店", "食谱", "做饭", "甜品", "咖啡", "奶茶", "火锅", "烧烤", "烘焙"),
        ),
        SubTopicRule(
            tab = ArticleTopicTab.PETS,
            subTopic = "萌宠日常",
            titleWeight = 2.4,
            strongKeywords = listOf("猫咪", "养猫", "小狗", "养狗", "萌宠", "宠物", "铲屎官", "猫粮"),
        ),
        SubTopicRule(
            tab = ArticleTopicTab.HISTORY,
            subTopic = "人文历史",
            titleWeight = 2.4,
            strongKeywords = listOf("历史", "文物", "博物馆", "考古", "古代", "朝代", "世界史", "人文", "哲学"),
        ),
        SubTopicRule(
            tab = ArticleTopicTab.STUDY,
            subTopic = "学习笔记",
            titleWeight = 2.3,
            strongKeywords = listOf("学习笔记", "考研", "英语学习", "词汇", "阅读方法", "复盘", "学习方法", "笔记整理", "专升本", "备考"),
        ),
        SubTopicRule(
            tab = ArticleTopicTab.AUTO_SPORTS,
            subTopic = "汽车运动",
            titleWeight = 2.4,
            strongKeywords = listOf("新能源", "试驾", "车评", "电动车", "比亚迪", "特斯拉", "健身", "增肌", "跑步", "骑行", "马拉松", "羽毛球", "篮球"),
        ),
        SubTopicRule(
            tab = ArticleTopicTab.DAILY,
            subTopic = "生活日常",
            titleWeight = 2.2,
            strongKeywords = listOf("日常", "生活", "随拍", "独处", "年轻人", "旅行", "游记", "吐槽", "职场", "租房", "搬家", "上班", "校园", "周末", "社交", "人际关系"),
            normalKeywords = listOf("分享", "工作", "朋友", "家庭", "情绪"),
        ),
    )

    fun classify(item: FeedItem): FeedClassificationResult {
        // Hard structural shortcuts first
        if (item.platform == FeedPlatform.BILIBILI && item.contentType == FeedContentType.DYNAMIC) {
            val entities = extractEntities(item.title + " " + item.summary)
            return FeedClassificationResult(
                primaryCategory = ArticleTopicTab.DYNAMICS,
                secondaryCategory = "空间动态",
                entityTags = entities,
                confidence = 0.98,
            )
        }
        if (item.platform == FeedPlatform.BANGUMI || item.contentType == FeedContentType.SUBJECT) {
            val entities = extractEntities(item.title + " " + item.summary)
            return FeedClassificationResult(
                primaryCategory = ArticleTopicTab.ACG,
                secondaryCategory = "新番",
                entityTags = (listOf("新番", "动画") + entities).distinct(),
                confidence = 0.98,
            )
        }

        val titleLower = item.title.lowercase(Locale.ROOT)
        val rawCatLower = (item.rawCategory + " " + item.tags.joinToString(" ")).lowercase(Locale.ROOT)
        val summaryLower = item.summary.take(360).lowercase(Locale.ROOT)
        val entities = extractEntities("$titleLower $rawCatLower $summaryLower")

        var bestTab = defaultTabForPlatform(item.platform, rawCatLower)
        var bestSub = defaultSubTopicForPlatform(item.platform)
        var bestScore = 0.0

        for (rule in rules) {
            var score = 0.0
            for (kw in rule.strongKeywords) {
                if (titleLower.contains(kw)) score += 4.0 * rule.titleWeight
                if (rawCatLower.contains(kw)) score += 2.6
                if (summaryLower.contains(kw)) score += 1.2
            }
            for (kw in rule.normalKeywords) {
                if (titleLower.contains(kw)) score += 1.8 * rule.titleWeight
                if (rawCatLower.contains(kw)) score += 1.2
                if (summaryLower.contains(kw)) score += 0.55
            }
            if (score > bestScore) {
                bestScore = score
                bestTab = rule.tab
                bestSub = rule.subTopic
            }
        }

        // Preserve secondary game context when an ACG/art/music/guide post mentions a known game entity
        val hasGameEntity = entities.any { it in setOf("原神", "星穹铁道", "明日方舟", "终末地", "鸣潮", "绝区零") }
        val resolvedSub = when {
            bestTab == ArticleTopicTab.ILLUSTRATION && hasGameEntity -> "二次元游戏"
            bestTab == ArticleTopicTab.GAME && hasGameEntity -> "角色培养"
            bestTab == ArticleTopicTab.GAME_ZONE && (titleLower.contains("前瞻") || titleLower.contains("版本")) -> "版本资讯"
            else -> bestSub
        }

        val extraMultiTags = buildList {
            addAll(entities)
            // Preserve reliable secondary Q&A tag for genuine advice/how-to/science questions (e.g. 「第一次装机有哪些注意事项？」)
            if (bestTab != ArticleTopicTab.QA &&
                (titleLower.contains("注意事项") || titleLower.contains("为什么") || titleLower.contains("科普") || titleLower.contains("怎么选") || titleLower.contains("值得购买吗"))
            ) {
                add("知识问答")
            }
        }.distinct()

        val confidence = when {
            bestScore >= 10.0 -> 0.94
            bestScore >= 6.0 -> 0.85
            bestScore >= 3.0 -> 0.74
            else -> 0.58
        }
        return FeedClassificationResult(
            primaryCategory = bestTab,
            secondaryCategory = resolvedSub,
            entityTags = extraMultiTags,
            confidence = confidence,
        )
    }

    fun enrich(item: FeedItem): FeedItem {
        val result = classify(item)
        val mergedTags = (result.entityTags + item.tags + listOfNotNull(result.secondaryCategory.takeIf { it.isNotBlank() }))
            .map { it.trim() }
            .filter { it.length in 1..20 }
            .distinct()
            .take(8)
        return item.copy(
            primaryCategory = result.primaryCategory.id,
            secondaryCategory = result.secondaryCategory,
            tags = mergedTags,
        )
    }

    /**
     * Strict category isolation (fixes cross-category bleeding):
     * Only primary category matches + explicitly verified parent-child / multi-tag relations are admitted.
     */
    fun matchesTopic(item: FeedItem, topic: ArticleTopicTab): Boolean = when (topic) {
        ArticleTopicTab.ALL -> true
        ArticleTopicTab.HOT_LIST -> {
            item.capabilities.providesRealHeatMetrics ||
                (item.heatRank != null && item.heatRank > 0) ||
                item.popularityScore >= 72.0
        }
        ArticleTopicTab.DYNAMICS -> item.platform == FeedPlatform.BILIBILI && item.contentType == FeedContentType.DYNAMIC
        ArticleTopicTab.GAME_ZONE -> {
            item.primaryCategory == ArticleTopicTab.GAME_ZONE.id ||
                item.primaryCategory == ArticleTopicTab.GAME.id
        }
        ArticleTopicTab.GAME -> item.primaryCategory == ArticleTopicTab.GAME.id
        ArticleTopicTab.TECH -> {
            item.primaryCategory == ArticleTopicTab.TECH.id ||
                item.primaryCategory == ArticleTopicTab.AI_FRONTIER.id
        }
        ArticleTopicTab.AI_FRONTIER -> item.primaryCategory == ArticleTopicTab.AI_FRONTIER.id
        ArticleTopicTab.ACG -> {
            item.primaryCategory == ArticleTopicTab.ACG.id ||
                item.primaryCategory == ArticleTopicTab.ILLUSTRATION.id ||
                item.platform == FeedPlatform.BANGUMI
        }
        ArticleTopicTab.MUSIC_WORLD -> item.primaryCategory == ArticleTopicTab.MUSIC_WORLD.id
        ArticleTopicTab.QA -> {
            item.primaryCategory == ArticleTopicTab.QA.id ||
                "知识问答" in item.tags ||
                (item.platform == FeedPlatform.V2EX && item.rawCategory.contains("问与答"))
        }
        ArticleTopicTab.OTHER -> item.platform != FeedPlatform.BILIBILI
        ArticleTopicTab.DAILY -> {
            item.primaryCategory == ArticleTopicTab.DAILY.id ||
                (item.platform == FeedPlatform.V2EX && item.rawCategory in setOf("生活", "分享发现", "职场话题", "城市"))
        }
        else -> item.primaryCategory == topic.id
    }

    fun extractEntities(text: String): List<String> {
        val lower = text.lowercase(Locale.ROOT)
        val out = ArrayList<String>(4)
        for ((canonical, aliases) in entityDictionary) {
            if (aliases.any { lower.contains(it) }) {
                out += canonical
            }
        }
        return out.distinct().take(5)
    }

    private fun defaultTabForPlatform(platform: FeedPlatform, rawCatLower: String): ArticleTopicTab = when (platform) {
        FeedPlatform.GCORES, FeedPlatform.CHUAPP -> ArticleTopicTab.GAME_ZONE
        FeedPlatform.ITHOME, FeedPlatform.IFANR -> ArticleTopicTab.TECH
        FeedPlatform.BANGUMI -> ArticleTopicTab.ACG
        FeedPlatform.ZHIHU -> ArticleTopicTab.QA
        FeedPlatform.V2EX -> {
            if (rawCatLower.contains("生活") || rawCatLower.contains("职场") || rawCatLower.contains("日常")) {
                ArticleTopicTab.DAILY
            } else if (rawCatLower.contains("问与答") || rawCatLower.contains("qna")) {
                ArticleTopicTab.QA
            } else {
                ArticleTopicTab.TECH
            }
        }
        FeedPlatform.BILIBILI -> ArticleTopicTab.ALL
    }

    private fun defaultSubTopicForPlatform(platform: FeedPlatform): String = when (platform) {
        FeedPlatform.GCORES -> "游戏文化"
        FeedPlatform.CHUAPP -> "游戏评测"
        FeedPlatform.ITHOME -> "科技数码"
        FeedPlatform.IFANR -> "消费电子"
        FeedPlatform.BANGUMI -> "新番"
        FeedPlatform.ZHIHU -> "知识问答"
        FeedPlatform.V2EX -> "社区讨论"
        FeedPlatform.BILIBILI -> "精选专栏"
    }
}
