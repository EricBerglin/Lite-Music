package com.bilipure.music.core.recommendation

import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.domain.model.BiliVideoItem
import java.util.Locale

/**
 * Multi-feature content classifier mapping Bilibili & AcFun native partitions, titles, tags,
 * descriptions, and stable author history into unified internal categories, sub-topics,
 * content forms, and confidence scores `[0.0, 1.0]`.
 *
 * Strictly obeys:
 * - Feature weights: Platform partition 35% + Title 25% + Tags 20% + Desc 15% + Author stability 5%
 *   (re-normalized dynamically when fields are missing).
 * - NEVER uses `video.aiTag` (AI recommendation reason) as classification evidence (avoids feedback loop).
 * - NEVER classifies solely from author nickname (e.g. "科技美学" or "游戏王" nickname alone).
 * - Explicit disambiguation for common pitfalls (e.g. 游戏手机评测 != 游戏实况, AI翻唱 != 编程学习,
 *   电影解说 vs 完整电影, 游戏角色舞蹈 vs 游戏攻略, 数学考试直播 vs 娱乐聊天直播).
 */
object ContentClassifier {

    enum class ContentForm(val label: String) {
        TUTORIAL("教程讲解"),
        REVIEW("评测开箱"),
        EXPLAINER("解说影评"),
        FULL_FEATURE("完整正片"),
        PERFORMANCE("演奏/翻唱/舞台"),
        GAMEPLAY("实况/攻略"),
        VLOG_LIFE("日常记录"),
        NEWS_COMMENTARY("资讯观察"),
        COMEDY_SHORT("短剧/整活"),
        LIVE_STREAM("直播"),
        GENERAL("综合"),
    }

    data class ClassificationResult(
        val primaryCategory: String,
        val secondaryCategory: String?,
        val subTopics: List<String>,
        val contentForm: ContentForm,
        val categoryScores: Map<String, Double>, // category -> confidence [0.0, 1.0]
        val confidence: Double,
    ) {
        fun confidenceFor(category: String): Double = categoryScores[category] ?: 0.0
    }

    private data class CategoryRule(
        val id: String,
        val nativePartitions: Set<String>,
        val strongTerms: List<String>,
        val weakTerms: List<String>,
        val negativeTerms: List<String> = emptyList(),
        val subTopicRules: Map<String, List<String>> = emptyMap(),
    )

    private val videoRules: List<CategoryRule> = listOf(
        CategoryRule(
            id = "科技数码",
            nativePartitions = setOf("科技", "数码", "计算机技术", "软件应用", "极客diy", "手机平板", "电脑装机", "摄影摄像", "影音智能", "科学科普"),
            strongTerms = listOf("手机评测", "游戏手机", "芯片", "处理器", "骁龙", "天玑", "装机", "显卡", "rtx", "笔记本", "主板", "数码评测", "开箱评测", "鸿蒙", "android", "kotlin", "python", "编程", "代码", "算法", "架构", "大模型", "deepseek", "gpt", "llm", "开源项目"),
            weakTerms = listOf("科技", "数码", "手机", "电脑", "硬件", "ai", "软件", "开发", "评测", "耳机", "相机", "镜头"),
            negativeTerms = listOf("ai翻唱", "ai翻跳", "ai鬼畜", "ai绘画美女"),
            subTopicRules = mapOf(
                "手机" to listOf("手机", "iphone", "小米", "华为", "红米", "vivo", "oppo", "骁龙", "天玑"),
                "电脑硬件" to listOf("装机", "显卡", "cpu", "主板", "笔记本", "rtx", "内存", "显示器"),
                "人工智能" to listOf("大模型", "deepseek", "llm", "chatgpt", "agent", "机器学习", "深度学习"),
                "编程开发" to listOf("kotlin", "android", "python", "java", "rust", "代码", "编程", "前端", "后端", "github"),
                "数码评测" to listOf("评测", "开箱", "实测", "对比", "续航", "影像"),
            ),
        ),
        CategoryRule(
            id = "游戏",
            nativePartitions = setOf("游戏", "单机游戏", "电子竞技", "手机游戏", "网络游戏", "桌游棋牌", "gmv", "音游", "mugen"),
            strongTerms = listOf("实况", "通关", "速通", "boss", "无伤", "攻略", "解说", "电竞", "英雄联盟", "lol", "王者荣耀", "原神", "黑神话", "艾尔登法环", "赛博朋克", "cs2", "无畏契约", "steam", "switch", "星穹铁道", "鸣潮", "绝区零", "明日方舟"),
            weakTerms = listOf("游戏", "单机", "手游", "主机", "排位", "开黑", "抽卡", "副本", "皮肤"),
            negativeTerms = listOf("游戏手机评测", "手机评测", "显卡测试", "帧率测试", "宅舞", "翻跳", "mmd舞蹈"),
            subTopicRules = mapOf(
                "单机主机" to listOf("黑神话", "法环", "塞尔达", "steam", "switch", "ps5", "单机"),
                "电竞网游" to listOf("英雄联盟", "lol", "王者", "cs2", "无畏契约", "dota", "电竞"),
                "二游" to listOf("原神", "星穹铁道", "明日方舟", "鸣潮", "绝区零"),
            ),
        ),
        CategoryRule(
            id = "音乐",
            nativePartitions = setOf("音乐", "原创音乐", "翻唱", "演奏", "vocaloid·utau", "音乐现场", "mv", "乐评盘点", "音乐教学", "音乐综合"),
            strongTerms = listOf("翻唱", "ai翻唱", "演奏", "钢琴", "吉他", "小提琴", "架子鼓", "mv", "演唱会", "live现场", "初音未来", "vocaloid", "编曲", "混音", "原声带", "ost", "纯音乐", "bgm"),
            weakTerms = listOf("音乐", "歌曲", "单曲", "专辑", "主唱", "乐队", "电音", "交响"),
        ),
        CategoryRule(
            id = "舞蹈",
            nativePartitions = setOf("舞蹈", "宅舞", "街舞", "明星舞蹈", "中国舞", "舞室", "舞蹈综合", "舞蹈教程"),
            strongTerms = listOf("宅舞", "街舞", "翻跳", "编舞", "古典舞", "爵士舞", "现代舞", "舞蹈教程", "极乐净土", "练舞室", "mmd舞蹈", "角色舞蹈"),
            weakTerms = listOf("舞蹈", "跳舞", "舞见", "女团舞"),
        ),
        CategoryRule(
            id = "动画",
            nativePartitions = setOf("动画", "mad·amv", "mmd·3d", "短片·手书", "配音", "手办·模玩", "特摄", "动漫杂谈", "综合"),
            strongTerms = listOf("mad", "amv", "mmd", "手书", "作画", "分镜", "动漫杂谈", "二次元", "新番导视", "手办"),
            weakTerms = listOf("动画", "动漫", "声优", "配音"),
        ),
        CategoryRule(
            id = "番剧",
            nativePartitions = setOf("番剧", "连载动画", "完结动画", "资讯", "官方延伸"),
            strongTerms = listOf("番剧", "新番", "四月新番", "十月新番", "一月新番", "七月新番", "追番", "日漫", "完结番"),
            weakTerms = listOf("番", "动漫推荐", "异世界"),
        ),
        CategoryRule(
            id = "国创",
            nativePartitions = setOf("国创", "国产动画", "国产原创相关", "布袋戏", "动态漫·广播剧"),
            strongTerms = listOf("国创", "国漫", "国产动画", "凡人修仙传", "斗破苍穹", "吞噬星空", "雾山五行", "灵笼", "不良人"),
            weakTerms = listOf("国风动画", "修仙动画"),
        ),
        CategoryRule(
            id = "鬼畜",
            nativePartitions = setOf("鬼畜", "鬼畜调教", "音mad", "人力vocaloid", "鬼畜剧场", "教程演示"),
            strongTerms = listOf("鬼畜", "鬼畜调教", "音mad", "人力vocaloid", "鬼畜全明星", "鬼畜剧场"),
            weakTerms = listOf("调教", "鬼畜向"),
        ),
        CategoryRule(
            id = "知识",
            nativePartitions = setOf("知识", "科学科普", "社科·法律·心理", "人文历史", "财经商业", "校园学习", "职业职场", "设计·创意", "野生技能协会"),
            strongTerms = listOf("科普", "历史解析", "宏观经济", "财经", "哲学", "心理学", "数学", "物理", "考研", "英语口语", "专升本", "商业分析", "法律", "深度长文", "底层逻辑"),
            weakTerms = listOf("知识", "学习", "教程", "原理", "历史", "经济", "思维"),
        ),
        CategoryRule(
            id = "美食",
            nativePartitions = setOf("美食", "美食制作", "美食侦探", "美食测评", "田园美食", "美食记录"),
            strongTerms = listOf("探店", "食谱", "菜谱", "家常菜", "烘焙", "厨师", "私房菜", "夜市", "火锅", "烧烤", "吃播", "料理", "米其林"),
            weakTerms = listOf("美食", "做饭", "好吃", "餐厅", "小吃"),
        ),
        CategoryRule(
            id = "电影",
            nativePartitions = setOf("电影", "华语电影", "欧美电影", "日本电影", "其他国家"),
            strongTerms = listOf("电影解说", "影评", "高分电影", "科幻电影", "悬疑电影", "票房", "奥斯卡", "院线电影", "完整版电影"),
            weakTerms = listOf("电影", "大片", "导演", "主演"),
        ),
        CategoryRule(
            id = "电视剧",
            nativePartitions = setOf("电视剧", "国产剧", "海外剧"),
            strongTerms = listOf("电视剧", "美剧", "日剧", "韩剧", "国剧", "剧评", "追剧", "悬疑剧", "古装剧"),
            weakTerms = listOf("剧集", "大结局", "名场面"),
        ),
        CategoryRule(
            id = "纪录片",
            nativePartitions = setOf("纪录片", "人文·历史", "科学·探索·自然", "军事", "社会·美食·旅行"),
            strongTerms = listOf("纪录片", "bbc", "国家地理", "nhk", "自然纪录片", "人文纪录片", "宇宙探索", "荒野", "深海"),
            weakTerms = listOf("纪实", "探索", "自然界"),
        ),
        CategoryRule(
            id = "影视",
            nativePartitions = setOf("影视", "影视杂谈", "影视剪辑", "小剧场", "预告·资讯"),
            strongTerms = listOf("影视混剪", "影视剪辑", "影视杂谈", "拉片", "踩点混剪", "预告片"),
            weakTerms = listOf("影视", "混剪", "剪辑"),
        ),
        CategoryRule(
            id = "娱乐",
            nativePartitions = setOf("娱乐", "明星综合", "粉丝创作", "综艺", "搞笑"),
            strongTerms = listOf("搞笑", "整活", "吐槽", "沙雕", "名场面", "脱口秀", "喜剧", "明星"),
            weakTerms = listOf("娱乐", "爆笑", "反转"),
        ),
        CategoryRule(
            id = "综艺",
            nativePartitions = setOf("综艺"),
            strongTerms = listOf("综艺", "真人秀", "晚会", "舞台纯享", "歌手", "浪姐", "跑男"),
            weakTerms = listOf("节目", "嘉宾"),
        ),
        CategoryRule(
            id = "汽车",
            nativePartitions = setOf("汽车", "赛车", "改装玩车", "新能源车", "房车", "摩托车", "购车攻略", "汽车生活"),
            strongTerms = listOf("试驾", "新能源汽车", "电动车", "比亚迪", "特斯拉", "小米su7", "机车", "摩托车", "改装车", "百公里加速", "越野"),
            weakTerms = listOf("汽车", "新车", "车评", "自驾"),
        ),
        CategoryRule(
            id = "体育运动",
            nativePartitions = setOf("运动", "篮球", "足球", "健身", "竞技体育", "运动文化", "运动综合"),
            strongTerms = listOf("篮球", "足球", "nba", "英超", "欧冠", "健身", "减脂", "增肌", "羽毛球", "乒乓球", "马拉松", "格斗", "ufc", "f1"),
            weakTerms = listOf("体育", "运动", "训练", "赛事", "集锦"),
        ),
        CategoryRule(
            id = "vlog",
            nativePartitions = setOf("生活", "日常", "出行", "家居房产", "手工", "绘画"),
            strongTerms = listOf("vlog", "独居日常", "留学日常", "旅行vlog", "沉浸式", "一日三餐", "周末日常", "房间改造"),
            weakTerms = listOf("日常", "旅行", "生活", "记录", "打卡"),
        ),
        CategoryRule(
            id = "资讯",
            nativePartitions = setOf("资讯", "热点", "环球", "社会", "综合"),
            strongTerms = listOf("新闻", "时事", "国际局势", "热点追踪", "深度报道", "财经新闻", "地缘政治"),
            weakTerms = listOf("资讯", "热点", "观察", "通报"),
        ),
        CategoryRule(
            id = "小剧场",
            nativePartitions = setOf("小剧场", "短剧"),
            strongTerms = listOf("小剧场", "短剧", "情景剧", "微电影", "反转剧情"),
            weakTerms = listOf("剧情", "反转", "演绎"),
        ),
        CategoryRule(
            id = "时尚美妆",
            nativePartitions = setOf("时尚", "美妆护肤", "仿妆cos", "穿搭", "时尚潮流"),
            strongTerms = listOf("美妆", "穿搭", "护肤", "化妆教程", "仿妆", "ootd", "造型", "显瘦"),
            weakTerms = listOf("时尚", "妆容", "衣橱", "口红"),
        ),
        CategoryRule(
            id = "动物",
            nativePartitions = setOf("动物圈", "喵星人", "汪星人", "大熊猫", "野生动物", "爬宠", "动物综合"),
            strongTerms = listOf("喵星人", "汪星人", "小猫咪", "小狗", "金毛", "柯基", "柴犬", "大熊猫", "流浪猫", "萌宠"),
            weakTerms = listOf("动物", "猫", "狗", "宠物"),
        ),
        CategoryRule(
            id = "美女",
            nativePartitions = setOf("颜值", "时尚", "仿妆cos", "宅舞"),
            strongTerms = listOf("美女", "高颜值", "小姐姐", "御姐", "甜妹", "纯欲", "汉服变装", "cosplay", "写真", "变装"),
            weakTerms = listOf("颜值", "女神", "穿搭", "cos"),
        ),
    )

    private val liveRules: List<CategoryRule> = listOf(
        CategoryRule("游戏电竞", setOf("网游", "手游", "单机游戏", "英雄联盟", "王者荣耀", "无畏契约", "cs2", "绝地求生", "主机游戏"), listOf("英雄联盟", "lol", "王者", "cs", "无畏契约", "dota", "绝地求生", "原神", "排位", "巅峰赛", "赛事", "电竞"), listOf("游戏", "单机", "开黑", "上分")),
        CategoryRule("美女", setOf("颜值", "交友", "星秀", "热舞"), listOf("颜值", "美女", "小姐姐", "御姐", "甜妹", "热舞", "星秀", "纯欲"), listOf("女神", "连麦")),
        CategoryRule("虚拟主播", setOf("虚拟主播", "虚拟日常", "虚拟singer", "虚拟gamer"), listOf("虚拟主播", "vtb", "vtuber", "虚拟偶像", "3d回", "歌回", "杂谈回", "皮套"), listOf("虚拟", "二次元")),
        CategoryRule("音乐电台", setOf("电台", "唱见电台", "音乐", "配音"), listOf("唱见", "电台", "点歌", "弹唱", "钢琴", "吉他", "助眠", "翻唱"), listOf("音乐", "唱歌", "乐器")),
        CategoryRule("舞蹈才艺", setOf("舞见", "舞蹈", "才艺"), listOf("宅舞", "热舞", "爵士舞", "古典舞", "跳舞", "才艺"), listOf("舞蹈", "编舞")),
        CategoryRule("科技学习", setOf("知识", "学习", "科技", "职场"), listOf("自习室", "考研", "考公", "编程", "代码", "数学", "英语", "考试", "刷题", "讲课", "写代码"), listOf("学习", "科技", "知识", "数码")),
        CategoryRule("户外美食", setOf("户外", "美食", "旅行"), listOf("户外", "探店", "旅行", "钓鱼", "露营", "吃播", "做饭", "自驾"), listOf("美食", "街头", "旅游")),
        CategoryRule("体育赛事", setOf("体育", "赛事"), listOf("nba", "篮球", "足球", "英超", "欧冠", "台球", "斯诺克", "格斗", "羽毛球", "乒乓球"), listOf("体育", "赛事", "比赛")),
        CategoryRule("娱乐聊天", setOf("娱乐", "聊天", "脱口秀", "生活"), listOf("聊天", "杂谈", "脱口秀", "相亲", "语音厅", "连麦"), listOf("娱乐", "闲聊", "唠嗑"), negativeTerms = listOf("数学", "考试", "考研", "编程", "刷题", "自习")),
    )

    /**
     * Classifies a video using weighted multi-feature fusion:
     * Platform partition 35% + Title 25% + Tags 20% + Desc 15% + Author stable topic 5%.
     * Missing fields are re-normalized so incomplete metadata never penalizes a platform.
     */
    fun classifyVideo(
        video: BiliVideoItem,
        tags: List<String> = emptyList(),
        authorStableCategory: String? = null,
    ): ClassificationResult {
        val tname = video.tname.trim().lowercase(Locale.ROOT)
        val title = video.title.trim().lowercase(Locale.ROOT)
        val desc = video.desc.trim().lowercase(Locale.ROOT)
        val tagsText = tags.joinToString(" ").trim().lowercase(Locale.ROOT)
        val stableAuthorCat = authorStableCategory?.trim()?.lowercase(Locale.ROOT).orEmpty()

        // Active feature weights (re-normalized for missing fields)
        val wPart = if (tname.isNotBlank() && tname != "综合" && tname != "acfun" && tname != "推荐up") 0.35 else 0.0
        val wTitle = if (title.isNotBlank()) 0.25 else 0.0
        val wTags = if (tagsText.isNotBlank()) 0.20 else 0.0
        val wDesc = if (desc.isNotBlank()) 0.15 else 0.0
        val wAuthor = if (stableAuthorCat.isNotBlank()) 0.05 else 0.0
        val totalW = (wPart + wTitle + wTags + wDesc + wAuthor).coerceAtLeast(0.01)

        val scores = LinkedHashMap<String, Double>()
        val detectedSubTopics = LinkedHashSet<String>()

        for (rule in videoRules) {
            var partScore = 0.0
            if (wPart > 0.0) {
                partScore = when {
                    tname == rule.id.lowercase(Locale.ROOT) || tname in rule.nativePartitions -> 1.0
                    rule.nativePartitions.any { tname.contains(it) || it.contains(tname) } -> 0.75
                    else -> 0.0
                }
            }
            val titleScore = if (wTitle > 0.0) scoreTextAgainstRule(title, rule) else 0.0
            val tagsScore = if (wTags > 0.0) scoreTextAgainstRule(tagsText, rule) else 0.0
            val descScore = if (wDesc > 0.0) scoreTextAgainstRule(desc, rule) else 0.0
            val authorScore = if (wAuthor > 0.0 && stableAuthorCat == rule.id.lowercase(Locale.ROOT)) 1.0 else 0.0

            var fused = (partScore * wPart + titleScore * wTitle + tagsScore * wTags + descScore * wDesc + authorScore * wAuthor) / totalW

            // Strong title signal boost when native partition is missing/generic (e.g. AcFun or search results)
            if (wPart == 0.0 && titleScore >= 0.65) {
                fused = maxOf(fused, titleScore * 0.88)
            }
            // Apply explicit disambiguation penalties
            fused = applyVideoDisambiguation(rule.id, title, tname, desc, fused)

            if (fused > 0.05) {
                scores[rule.id] = fused.coerceIn(0.0, 1.0)
                rule.subTopicRules.forEach { (sub, kws) ->
                    if (kws.any { title.contains(it) || tagsText.contains(it) }) {
                        detectedSubTopics.add(sub)
                    }
                }
            }
        }

        val sorted = scores.entries.sortedByDescending { it.value }
        val primary = sorted.firstOrNull()?.key ?: video.tname.ifBlank { "综合" }
        val primaryConf = sorted.firstOrNull()?.value ?: 0.0
        val secondary = sorted.getOrNull(1)?.takeIf { it.value >= 0.35 }?.key

        return ClassificationResult(
            primaryCategory = primary,
            secondaryCategory = secondary,
            subTopics = detectedSubTopics.take(5),
            contentForm = detectContentForm(title, tname, video.durationSec),
            categoryScores = scores,
            confidence = primaryConf,
        )
    }

    fun classifyLiveRoom(room: LiveRoom): ClassificationResult {
        val area = room.areaName.trim().lowercase(Locale.ROOT)
        val title = room.title.trim().lowercase(Locale.ROOT)

        val wArea = if (area.isNotBlank()) 0.55 else 0.0
        val wTitle = if (title.isNotBlank()) 0.45 else 0.0
        val totalW = (wArea + wTitle).coerceAtLeast(0.01)

        val scores = LinkedHashMap<String, Double>()
        for (rule in liveRules) {
            val areaScore = if (wArea > 0.0) {
                when {
                    area == rule.id.lowercase(Locale.ROOT) || area in rule.nativePartitions -> 1.0
                    rule.nativePartitions.any { area.contains(it) } -> 0.80
                    else -> scoreTextAgainstRule(area, rule) * 0.7
                }
            } else 0.0
            val titleScore = if (wTitle > 0.0) scoreTextAgainstRule(title, rule) else 0.0
            var fused = (areaScore * wArea + titleScore * wTitle) / totalW

            // Disambiguation: math/exam study live stream must NOT be pushed into 娱乐聊天
            if (rule.id == "娱乐聊天" && listOf("数学", "考研", "考试", "刷题", "自习", "编程", "高数").any { title.contains(it) || area.contains(it) }) {
                fused *= 0.15
            }
            if (fused > 0.05) {
                scores[rule.id] = fused.coerceIn(0.0, 1.0)
            }
        }
        val sorted = scores.entries.sortedByDescending { it.value }
        return ClassificationResult(
            primaryCategory = sorted.firstOrNull()?.key ?: room.areaName.ifBlank { "娱乐聊天" },
            secondaryCategory = sorted.getOrNull(1)?.takeIf { it.value >= 0.35 }?.key,
            subTopics = emptyList(),
            contentForm = ContentForm.LIVE_STREAM,
            categoryScores = scores,
            confidence = sorted.firstOrNull()?.value ?: 0.0,
        )
    }

    private fun scoreTextAgainstRule(text: String, rule: CategoryRule): Double {
        if (text.isBlank()) return 0.0
        for (neg in rule.negativeTerms) {
            if (text.contains(neg)) return 0.05
        }
        var strongHits = 0
        for (kw in rule.strongTerms) {
            if (text.contains(kw)) strongHits++
        }
        var weakHits = 0
        for (kw in rule.weakTerms) {
            if (text.contains(kw)) weakHits++
        }
        if (strongHits == 0 && weakHits == 0) return 0.0
        return when {
            strongHits >= 2 -> 1.0
            strongHits == 1 && weakHits >= 1 -> 0.88
            strongHits == 1 -> 0.78
            weakHits >= 2 -> 0.62
            else -> 0.36 // single weak/generic word cannot alone give high confidence!
        }
    }

    private fun applyVideoDisambiguation(
        categoryId: String,
        title: String,
        tname: String,
        desc: String,
        rawScore: Double,
    ): Double {
        val text = "$title $desc"
        return when (categoryId) {
            "游戏" -> {
                // 游戏手机评测 / 显卡帧率测试 -> 属于科技数码，不应高分进游戏实况
                if ((text.contains("手机评测") || text.contains("游戏手机") || text.contains("开箱") || text.contains("续航测试")) &&
                    !text.contains("实况") && !text.contains("攻略")
                ) {
                    rawScore * 0.20
                } else if ((text.contains("宅舞") || text.contains("翻跳") || text.contains("mmd") || text.contains("舞蹈")) &&
                    !text.contains("攻略") && !text.contains("boss")
                ) {
                    // 游戏角色舞蹈 -> 归舞蹈，不归游戏攻略
                    rawScore * 0.30
                } else {
                    rawScore
                }
            }
            "科技数码" -> {
                // AI 翻唱 / AI 鬼畜 -> 不属于科技编程学习
                if (text.contains("ai翻唱") || text.contains("ai翻跳") || text.contains("ai鬼畜") ||
                    (text.contains("ai") && (text.contains("翻唱") || text.contains("cover") || tname.contains("翻唱")))
                ) {
                    rawScore * 0.15
                } else {
                    rawScore
                }
            }
            "知识" -> {
                if (text.contains("ai翻唱") || text.contains("鬼畜")) rawScore * 0.15 else rawScore
            }
            else -> rawScore
        }
    }

    private fun detectContentForm(title: String, tname: String, durationSec: Int): ContentForm = when {
        title.contains("解说") || title.contains("影评") || title.contains("一口气看完") -> ContentForm.EXPLAINER
        (title.contains("完整版") || title.contains("正片")) && durationSec >= 2400 -> ContentForm.FULL_FEATURE
        title.contains("评测") || title.contains("开箱") || title.contains("横评") -> ContentForm.REVIEW
        title.contains("教程") || title.contains("入门") || title.contains("实战") || title.contains("零基础") -> ContentForm.TUTORIAL
        title.contains("翻唱") || title.contains("演奏") || title.contains("翻跳") || title.contains("live") -> ContentForm.PERFORMANCE
        title.contains("攻略") || title.contains("实况") || title.contains("速通") || title.contains("无伤") -> ContentForm.GAMEPLAY
        title.contains("vlog") || title.contains("日常") -> ContentForm.VLOG_LIFE
        title.contains("短剧") || title.contains("小剧场") || title.contains("整活") -> ContentForm.COMEDY_SHORT
        tname.contains("资讯") || title.contains("新闻") -> ContentForm.NEWS_COMMENTARY
        else -> ContentForm.GENERAL
    }
}
