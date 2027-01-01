package com.bilipure.music.core.posts

/**
 * Lightweight, zero-allocation-friendly on-device semantic understanding & 3-level interest matcher
 * for the 2nd-floor Posts recommendation engine.
 *
 * Capabilities:
 * 1. 3-level interest hierarchy:
 *    - Level 1 (Primary Domain): 科技数码 / 知识学习 / 摄影艺术 / 生活日常 / 游戏 / 动漫二次元 / 音乐 / 影视 / 美食 / 职场财经 / 体育运动
 *    - Level 2 (Sub-Domain): 人工智能 / 编程开发 / 手机硬件 / 摄影器材 / 绘画插画 / 历史人文 / 考试升学 / 游戏攻略 / 番剧动漫 / 美食探店 / ...
 *    - Level 3 (Synonyms, abbreviations & entity aliases): e.g. `ai/人工智能/大模型/llm/deepseek/gemini`, `android/kotlin/compose`.
 * 2. Strict ASCII word-boundary matching for short/English tokens so `"daily"`, `"email"`, `"train"`,
 *    `"detail"`, `"paint"`, or `"air"` NEVER false-match `"ai"` or `"ar"`.
 * 3. Cross-field text deduplication across title, body, summary, and quote so repeated snippets are never double-counted.
 * 4. 4-level semantic match classification: EXACT, ADJACENT, WEAK, NONE.
 */
object PostSemanticMatcher {

    enum class MatchLevel(val baseScore: Double) {
        EXACT(1.0),
        ADJACENT(0.58),
        WEAK(0.24),
        NONE(0.0),
    }

    data class DomainInference(
        val primaryDomain: String,
        val subDomains: Set<String>,
        val confidence: Double,
    )

    data class SemanticMatchResult(
        val level: MatchLevel,
        val exactHits: Int,
        val adjacentHits: Int,
        val matchedDomains: Set<String>,
        val score: Double,
    )

    private data class SubDomainDef(
        val primary: String,
        val sub: String,
        val terms: List<String>,
    )

    private val subDomainDefs: List<SubDomainDef> = listOf(
        // 科技数码
        SubDomainDef("科技数码", "人工智能", listOf("ai", "人工智能", "大模型", "llm", "deepseek", "gemini", "gpt", "claude", "agent", "prompt", "aigc", "量化", "推理", "机器学习", "深度学习", "神经网络", "开源模型")),
        SubDomainDef("科技数码", "编程开发", listOf("编程", "代码", "开发", "kotlin", "android", "jetpack", "compose", "python", "java", "rust", "golang", "linux", "github", "开源", "前端", "后端", "算法", "架构", "协程", "并发", "软件", "效率工具", "api", "sdk")),
        SubDomainDef("科技数码", "手机硬件", listOf("数码", "手机", "芯片", "显卡", "电脑", "笔记本", "桌搭", "外设", "机械键盘", "键盘", "鼠标", "显示器", "耳机", "降噪", "旗舰", "处理器", "硬件", "拆机", "测评", "评测")),
        // 摄影艺术
        SubDomainDef("摄影艺术", "摄影器材", listOf("摄影", "相机", "镜头", "胶片", "微单", "扫街", "构图", "调色", "修图", "lightroom", "延时", "风光", "光影", "直出", "富士", "索尼", "佳能", "尼康", "曝光", "iso", "夜景", "实拍")),
        SubDomainDef("摄影艺术", "绘画插画", listOf("插画", "绘画", "画师", "板绘", "厚涂", "素描", "手绘", "水彩", "原画", "设计", "排版", "ui", "ux", "视觉", "手工")),
        // 知识学习
        SubDomainDef("知识学习", "考试升学", listOf("学习", "英语", "精读", "听力", "单词", "考研", "考公", "专升本", "高考", "雅思", "托福", "复习", "刷题", "笔记", "双链笔记", "知识库", "方法论", "效率", "自律", "时间管理")),
        SubDomainDef("知识学习", "人文科普", listOf("历史", "科普", "科学", "人文", "哲学", "心理学", "经济学", "社会学", "读书", "书单", "书评", "文献", "论文", "博物馆", "文物", "物理", "数学", "生物", "医学")),
        // 职场财经
        SubDomainDef("职场财经", "职场成长", listOf("职场", "面试", "简历", "打工", "副业", "复盘", "项目管理", "沟通", "理财", "基金", "财经", "商业", "租房")),
        // 游戏
        SubDomainDef("游戏", "游戏攻略", listOf("游戏", "攻略", "boss", "配装", "黑神话", "艾尔登法环", "原神", "星穹铁道", "鸣潮", "明日方舟", "绝区零", "steam", "switch", "ps5", "独立游戏", "单机", "手游", "电竞", "英雄联盟", "lol", "王者荣耀", "实机", "dlc", "mod", "tga")),
        // 动漫二次元
        SubDomainDef("动漫二次元", "番剧动漫", listOf("动漫", "番剧", "新番", "动画", "国漫", "漫画", "轻小说", "二次元", "声优", "作画", "分镜", "手办", "高达", "同人", "cos", "cosplay", "初音", "miku", "vocaloid", "vtuber", "剧场版")),
        // 音乐
        SubDomainDef("音乐", "音乐现场", listOf("音乐", "乐器", "编曲", "翻唱", "演奏", "吉他", "钢琴", "音箱", "监听", "声卡", "演唱会", "live", "歌单", "专辑", "bgm", "ost")),
        // 影视
        SubDomainDef("影视", "影视影评", listOf("电影", "影视", "影评", "纪录片", "剪辑", "导演", "叙事", "剧集", "院线", "预告片", "悬疑片", "科幻片")),
        // 美食
        SubDomainDef("美食", "美食烹饪", listOf("美食", "做饭", "下厨", "厨房", "食谱", "菜谱", "探店", "烘焙", "甜品", "牛排", "布丁", "咖啡", "奶茶", "火锅", "烧烤", "拉面", "家常菜", "配方", "baking", "recipe")),
        // 生活日常
        SubDomainDef("生活日常", "日常旅行", listOf("日常", "生活", "通勤", "周末", "旅行", "游记", "徒步", "川西", "城市", "漫步", "萌宠", "猫咪", "小猫", "小狗", "宠物", "宿舍", "校园", "朋友", "心情", "吐槽", "随拍")),
        // 体育运动
        SubDomainDef("体育运动", "健身运动", listOf("健身", "增肌", "减脂", "跑步", "骑行", "篮球", "足球", "羽毛球", "游泳", "户外", "登山")),
    )

    private val adjacentPrimaryDomains: Map<String, Set<String>> = mapOf(
        "科技数码" to setOf("知识学习", "摄影艺术", "职场财经"),
        "摄影艺术" to setOf("科技数码", "生活日常", "动漫二次元"),
        "知识学习" to setOf("科技数码", "职场财经", "影视"),
        "生活日常" to setOf("美食", "摄影艺术", "职场财经", "体育运动"),
        "游戏" to setOf("动漫二次元", "科技数码"),
        "动漫二次元" to setOf("游戏", "摄影艺术", "音乐", "影视"),
        "音乐" to setOf("影视", "动漫二次元", "生活日常"),
        "影视" to setOf("音乐", "动漫二次元", "知识学习"),
        "美食" to setOf("生活日常", "摄影艺术"),
        "职场财经" to setOf("知识学习", "科技数码", "生活日常"),
        "体育运动" to setOf("生活日常", "美食"),
    )

    /** Map Algorithm Studio category labels & common short aliases to L1 Primary Domains. */
    private val categoryLabelToPrimary: Map<String, String> = mapOf(
        "科技" to "科技数码",
        "数码" to "科技数码",
        "科技数码" to "科技数码",
        "ai" to "科技数码",
        "人工智能" to "科技数码",
        "编程" to "科技数码",
        "软件" to "科技数码",
        "知识" to "知识学习",
        "学习" to "知识学习",
        "知识科普" to "知识学习",
        "人文历史" to "知识学习",
        "历史" to "知识学习",
        "科普" to "知识学习",
        "校园" to "知识学习",
        "摄影" to "摄影艺术",
        "摄影美学" to "摄影艺术",
        "绘画" to "摄影艺术",
        "插画" to "摄影艺术",
        "设计" to "摄影艺术",
        "生活" to "生活日常",
        "日常" to "生活日常",
        "萌宠" to "生活日常",
        "旅行" to "生活日常",
        "游戏" to "游戏",
        "游戏电竞" to "游戏",
        "电竞" to "游戏",
        "动漫" to "动漫二次元",
        "二次元" to "动漫二次元",
        "番剧" to "动漫二次元",
        "动画" to "动漫二次元",
        "音乐" to "音乐",
        "影视" to "影视",
        "影视影评" to "影视",
        "电影" to "影视",
        "纪录片" to "影视",
        "美食" to "美食",
        "美食探店" to "美食",
        "职场" to "职场财经",
        "财经" to "职场财经",
        "体育" to "体育运动",
        "运动" to "体育运动",
        "健身" to "体育运动",
        "汽车" to "科技数码",
    )

    /**
     * Boundary-safe term matching:
     * - Pure ASCII terms (e.g. "ai", "ui", "llm", "go", "mod", "cos") require non-alphanumeric boundaries
     *   on both sides so "daily" / "email" / "train" / "detail" NEVER match "ai"!
     * - CJK / mixed terms use fast case-insensitive substring matching.
     */
    fun containsTerm(lowerText: String, rawTerm: String): Boolean {
        val term = rawTerm.trim().lowercase()
        if (term.isEmpty() || lowerText.isEmpty()) return false
        val isPureAscii = term.all { it.code < 128 }
        if (!isPureAscii) {
            return lowerText.contains(term)
        }
        var idx = lowerText.indexOf(term)
        while (idx >= 0) {
            val prevOk = idx == 0 || !isAsciiAlphaNum(lowerText[idx - 1])
            val end = idx + term.length
            val nextOk = end >= lowerText.length || !isAsciiAlphaNum(lowerText[end])
            if (prevOk && nextOk) return true
            idx = lowerText.indexOf(term, idx + 1)
        }
        return false
    }

    private fun isAsciiAlphaNum(c: Char): Boolean =
        (c in 'a'..'z') || (c in 'A'..'Z') || (c in '0'..'9')

    /**
     * Builds deduplicated lowercase text across title, body, summary, topic, category, tags, and quote
     * so an identical sentence duplicated in title + body + summary is NEVER counted multiple times.
     */
    fun deduplicatedLowerText(post: PostFeedItem): String {
        val chunks = ArrayList<String>(7)
        fun addUnique(raw: String) {
            val clean = raw.trim().replace(Regex("\\s+"), " ").lowercase()
            if (clean.length < 2) return
            // Skip if already fully covered by an existing longer chunk
            if (chunks.any { existing -> existing.contains(clean) }) return
            // Replace shorter existing chunks fully covered by this longer chunk
            chunks.removeAll { existing -> clean.contains(existing) }
            chunks += clean
        }
        addUnique(post.title)
        addUnique(post.bodyText)
        addUnique(post.summaryText)
        addUnique(post.topicLabel)
        addUnique(post.rawArticle.categoryName)
        if (post.rawArticle.tags.isNotEmpty()) {
            addUnique(post.rawArticle.tags.joinToString(" "))
        }
        post.quote?.let { q ->
            if (!q.isUnavailable) {
                addUnique(q.title)
                addUnique(q.bodyText)
            }
        }
        return chunks.joinToString(" | ")
    }

    /** Infers primary L1 domain and matched L2 sub-domains from deduplicated post text + metadata. */
    fun inferDomain(post: PostFeedItem, lowerDedupText: String = deduplicatedLowerText(post)): DomainInference {
        val domainScores = LinkedHashMap<String, Double>()
        val matchedSubs = LinkedHashSet<String>()

        // 1. Platform category / topic label prior (weight 1.3)
        val metaCandidates = listOf(post.rawArticle.categoryName, post.topicLabel)
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
        for (meta in metaCandidates) {
            for ((label, primary) in categoryLabelToPrimary) {
                if (containsTerm(meta, label)) {
                    domainScores[primary] = (domainScores[primary] ?: 0.0) + 1.3
                }
            }
        }

        // 2. Sub-domain term hits across deduplicated text (capped per sub-domain to prevent keyword stuffing)
        for (def in subDomainDefs) {
            var hits = 0
            for (term in def.terms) {
                if (containsTerm(lowerDedupText, term)) {
                    hits++
                    if (hits >= 3) break
                }
            }
            if (hits > 0) {
                matchedSubs += def.sub
                val gain = when (hits) {
                    1 -> 1.0
                    2 -> 1.75
                    else -> 2.35
                }
                domainScores[def.primary] = (domainScores[def.primary] ?: 0.0) + gain
            }
        }

        val best = domainScores.maxByOrNull { it.value }
        return if (best != null && best.value >= 1.0) {
            DomainInference(
                primaryDomain = best.key,
                subDomains = matchedSubs,
                confidence = (best.value / (best.value + 1.5)).coerceIn(0.35, 0.98),
            )
        } else {
            val fallback = when {
                post.media.any { !it.isVideoCover } && post.bodyText.length < 24 -> "摄影艺术"
                else -> "生活日常"
            }
            DomainInference(primaryDomain = fallback, subDomains = emptySet(), confidence = 0.25)
        }
    }

    /** Resolves a keyword or Algorithm Studio category name to its L1 Primary Domain + L2 Sub-Domains. */
    fun mapInterestToHierarchy(rawKeyword: String): Pair<Set<String>, Set<String>> {
        val clean = rawKeyword.trim().lowercase()
        if (clean.isEmpty()) return emptySet<String>() to emptySet()
        val primaries = LinkedHashSet<String>()
        val subs = LinkedHashSet<String>()
        for ((label, primary) in categoryLabelToPrimary) {
            if (clean == label || containsTerm(clean, label)) {
                primaries += primary
            }
        }
        for (def in subDomainDefs) {
            if (clean == def.sub.lowercase() || def.terms.any { it == clean || containsTerm(clean, it) }) {
                primaries += def.primary
                subs += def.sub
            }
        }
        return primaries to subs
    }

    /**
     * Evaluates semantic match between a candidate post and a set of user interest keywords.
     * Returns EXACT / ADJACENT / WEAK / NONE with calibrated score in [0.0, 1.0].
     */
    fun matchKeywords(
        post: PostFeedItem,
        keywords: List<String>,
        lowerDedupText: String = deduplicatedLowerText(post),
        domain: DomainInference = inferDomain(post, lowerDedupText),
    ): SemanticMatchResult {
        if (keywords.isEmpty()) {
            return SemanticMatchResult(MatchLevel.NONE, 0, 0, emptySet(), 0.0)
        }

        var exactHits = 0
        val userPrimaries = LinkedHashSet<String>()
        val userSubs = LinkedHashSet<String>()

        for (rawKw in keywords) {
            val kw = rawKw.trim().lowercase()
            if (kw.length < 2) continue
            if (containsTerm(lowerDedupText, kw)) {
                exactHits++
            }
            val (pSet, sSet) = mapInterestToHierarchy(kw)
            userPrimaries += pSet
            userSubs += sSet
        }

        // Sub-domain semantic equivalence (e.g. user likes "AI" -> post talks about "DeepSeek/大模型/LLM")
        val sameSubHits = domain.subDomains.count { it in userSubs }
        val samePrimary = domain.primaryDomain in userPrimaries && domain.confidence >= 0.40
        val adjacentHits = userPrimaries.count { up ->
            adjacentPrimaryDomains[up]?.contains(domain.primaryDomain) == true
        }

        val effectiveExact = exactHits + sameSubHits
        val level = when {
            effectiveExact >= 1 -> MatchLevel.EXACT
            samePrimary -> MatchLevel.ADJACENT // same L1 umbrella, different L2
            adjacentHits >= 1 && domain.confidence >= 0.45 -> MatchLevel.ADJACENT
            adjacentHits >= 1 -> MatchLevel.WEAK
            else -> MatchLevel.NONE
        }

        val score = when (level) {
            MatchLevel.EXACT -> (0.74 + (effectiveExact - 1) * 0.12 + if (samePrimary) 0.08 else 0.0).coerceAtMost(1.0)
            MatchLevel.ADJACENT -> if (samePrimary) 0.52 else (0.38 + (adjacentHits - 1) * 0.06).coerceAtMost(0.48)
            MatchLevel.WEAK -> 0.20
            MatchLevel.NONE -> 0.06
        }

        return SemanticMatchResult(
            level = level,
            exactHits = effectiveExact,
            adjacentHits = adjacentHits + if (samePrimary) 1 else 0,
            matchedDomains = buildSet {
                if (samePrimary) add(domain.primaryDomain)
                domain.subDomains.filter { it in userSubs }.forEach { add(it) }
            },
            score = score,
        )
    }

    /**
     * Evaluates Algorithm Studio explicit category strengths (`videoCategoryStrengths`:
     * absent = unset, 0 = explicitly excluded, 1..100 = explicit interest boost).
     * Returns `(explicitExcluded: Boolean, explicitBoost: Double)`.
     */
    fun evaluateExplicitCategories(
        domain: DomainInference,
        explicitCategoryStrengths: Map<String, Int>,
    ): Pair<Boolean, Double> {
        if (explicitCategoryStrengths.isEmpty()) return false to 0.0

        var maxBoost = 0.0
        var explicitlyBlocked = false
        for ((catLabel, strength) in explicitCategoryStrengths) {
            val (primaries, subs) = mapInterestToHierarchy(catLabel)
            val matches = domain.primaryDomain in primaries || domain.subDomains.any { it in subs }
            if (!matches) continue
            if (strength <= 0 && domain.confidence >= 0.45) {
                explicitlyBlocked = true
            } else if (strength > 0) {
                val scaled = (strength.coerceIn(1, 100) / 100.0) * 0.34
                if (scaled > maxBoost) maxBoost = scaled
            }
        }
        return (explicitlyBlocked && maxBoost <= 0.0) to maxBoost
    }

    /** Extracts lightweight normalized keywords from a post for account-scoped interest learning. */
    fun extractLearningKeywords(post: PostFeedItem): List<String> {
        val text = deduplicatedLowerText(post)
        val domain = inferDomain(post, text)
        val out = LinkedHashSet<String>()
        if (post.topicLabel.trim().length >= 2) out += post.topicLabel.trim().lowercase()
        domain.subDomains.take(2).forEach { out += it }
        if (out.isEmpty() && domain.confidence >= 0.40) out += domain.primaryDomain
        return out.take(3).toList()
    }

    /**
     * Extracts normalized event tokens from real titled headlines (`title.length >= 14`)
     * to detect same-event news/hot-topic posts from different authors without false-matching
     * short captionless dynamics or numbered series body text.
     */
    fun eventTokens(post: PostFeedItem): Set<String> {
        val cleanTitle = post.title.trim()
        if (cleanTitle.length < 14) return emptySet()
        val raw = cleanTitle
            .lowercase()
            .replace(Regex("[（(][^）)]{1,12}[）)]"), "") // drop "(视角1)" / "(第2期)" suffixes
            .replace(Regex("#\\d+"), "")
            .replace(Regex("[^\\p{IsHan}a-z0-9]"), "")
        if (raw.length < 12) return emptySet()
        val head = raw.take(36)
        val grams = HashSet<String>(head.length)
        for (i in 0 until head.length - 1) {
            grams += head.substring(i, i + 2)
        }
        return grams
    }

    fun isSameEventCluster(a: Set<String>, b: Set<String>): Boolean {
        if (a.size < 10 || b.size < 10) return false
        val inter = a.count { it in b }
        if (inter < 8) return false
        val union = a.size + b.size - inter
        return union > 0 && inter.toDouble() / union.toDouble() >= 0.55
    }
}
