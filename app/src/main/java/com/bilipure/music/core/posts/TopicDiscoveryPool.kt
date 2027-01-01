package com.bilipure.music.core.posts

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.exp

/**
 * Passive topic discovery & post-level quality registry built strictly from real Bilibili topic IDs
 * and names returned in live responses. Never invents topic IDs.
 *
 * Round 3 Upgrades:
 * - Classifies every discovered topic into one of 7 content domains:
 *   `daily`, `tech`, `knowledge`, `visual`, `music`, `discussion`, `game`.
 * - Every category branch in `BiliApiService.getTopicDynamicsFeed` pulls dynamically discovered topics
 *   matching that category (no longer confined to the default `else` branch!).
 * - Evaluates topic quality on a strict post-level denominator (`totalPosts`):
 *   high-quality rate, originality rate, marketing/lottery rate, duplicate rate, unique authors,
 *   real recency (`lastActiveAtMs`), and actual recall success rate — never confusing HTTP 200 with high quality.
 * - Configurable 5-bucket topic selection:
 *   35% user interest + 25% proven high quality + 20% active discussion + 15% fresh/adjacent + 5% stale explore.
 */
object TopicDiscoveryPool {
    private const val PREFS_NAME = "bilipure_bili_topic_pool_v2"
    private const val KEY_TOPICS_JSON = "discovered_topics_v2"
    private const val MAX_TOPICS = 96

    data class TopicBucketRatios(
        val interest: Double = 0.35,
        val provenQuality: Double = 0.25,
        val activeDiscussion: Double = 0.20,
        val freshAdjacent: Double = 0.15,
        val staleExplore: Double = 0.05,
    )

    data class EvaluatedTopicPost(
        val authorMid: Long,
        val useful: Boolean,
        val highQuality: Boolean,
        val original: Boolean,
        val marketing: Boolean,
        val duplicate: Boolean,
        val publishTimeSec: Long = 0L,
    )

    data class TopicStat(
        val id: Long,
        val name: String,
        val category: String = "discussion",
        val totalPosts: Int = 0,
        val usefulPosts: Int = 0,
        val highQualityPosts: Int = 0,
        val originalPosts: Int = 0,
        val marketingPosts: Int = 0,
        val duplicatePosts: Int = 0,
        val uniqueAuthors: Int = 0,
        val recallAttempts: Int = 0,
        val recallSuccesses: Int = 0,
        val lastActiveAtMs: Long = 0L,
        val lastPolledAt: Long = 0L,
        val discoveredAtMs: Long = 0L,
    ) {
        // Legacy compatibility aliases for existing callers/tests
        val seen: Int get() = totalPosts
        val useful: Int get() = usefulPosts
        val original: Int get() = originalPosts
        val duplicates: Int get() = duplicatePosts
    }

    private val topics = ConcurrentHashMap<Long, TopicStat>()
    private val topicAuthorSets = ConcurrentHashMap<Long, MutableSet<Long>>()
    @Volatile private var prefs: SharedPreferences? = null
    @Volatile private var dirtyCount = 0

    fun ensureInitialized(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        loadFromPrefs(sp)
    }

    /**
     * Infers one of the 7 real content domains from a Bilibili topic name + optional category hint.
     */
    fun inferCategory(name: String, hint: String = ""): String {
        val h = hint.trim().lowercase()
        val n = name.trim().lowercase()
        if (n.isNotBlank()) {
            when {
                TECH_KEYWORDS.any { n.contains(it) } -> return "tech"
                KNOWLEDGE_KEYWORDS.any { n.contains(it) } -> return "knowledge"
                VISUAL_KEYWORDS.any { n.contains(it) } -> return "visual"
                MUSIC_KEYWORDS.any { n.contains(it) } -> return "music"
                GAME_KEYWORDS.any { n.contains(it) } -> return "game"
                DAILY_KEYWORDS.any { n.contains(it) } -> return "daily"
                DISCUSSION_KEYWORDS.any { n.contains(it) } -> return "discussion"
            }
        }
        return when (h) {
            "tech", "knowledge", "visual", "music", "game", "daily", "discussion" -> h
            else -> "discussion"
        }
    }

    /**
     * Records a batch of real evaluated posts fetched from a topic, updating every quality metric
     * strictly on the same post-level denominator (`totalPosts`).
     */
    fun recordTopicBatch(
        id: Long,
        name: String,
        posts: List<EvaluatedTopicPost>,
        categoryHint: String = "",
        recallSucceeded: Boolean = posts.isNotEmpty(),
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (id <= 0L || name.isBlank()) return
        val cleanName = name.trim().take(24)
        val prev = topics[id]
        val inferred = if (prev != null && prev.category != "discussion") prev.category else inferCategory(cleanName, categoryHint)
        val authors = topicAuthorSets.getOrPut(id) { ConcurrentHashMap.newKeySet() }
        var newestPublishMs = prev?.lastActiveAtMs ?: 0L
        var usefulDelta = 0
        var highQDelta = 0
        var origDelta = 0
        var mktDelta = 0
        var dupDelta = 0
        for (p in posts) {
            if (p.authorMid > 0L && authors.size < 120) authors.add(p.authorMid)
            if (p.useful) usefulDelta++
            if (p.highQuality) highQDelta++
            if (p.original) origDelta++
            if (p.marketing) mktDelta++
            if (p.duplicate) dupDelta++
            if (p.publishTimeSec > 0L) {
                val ms = p.publishTimeSec * 1000L
                if (ms > newestPublishMs) newestPublishMs = ms
            }
        }
        topics[id] = TopicStat(
            id = id,
            name = cleanName,
            category = inferred,
            totalPosts = (prev?.totalPosts ?: 0) + posts.size,
            usefulPosts = (prev?.usefulPosts ?: 0) + usefulDelta,
            highQualityPosts = (prev?.highQualityPosts ?: 0) + highQDelta,
            originalPosts = (prev?.originalPosts ?: 0) + origDelta,
            marketingPosts = (prev?.marketingPosts ?: 0) + mktDelta,
            duplicatePosts = (prev?.duplicatePosts ?: 0) + dupDelta,
            uniqueAuthors = maxOf(prev?.uniqueAuthors ?: 0, authors.size),
            recallAttempts = (prev?.recallAttempts ?: 0) + 1,
            recallSuccesses = (prev?.recallSuccesses ?: 0) + if (recallSucceeded) 1 else 0,
            lastActiveAtMs = newestPublishMs,
            lastPolledAt = nowMs,
            discoveredAtMs = prev?.discoveredAtMs?.takeIf { it > 0L } ?: nowMs,
        )
        trimIfNeeded()
        dirtyCount++
        if (dirtyCount >= 4) {
            dirtyCount = 0
            persistAsync()
        }
    }

    /**
     * Passive single-post observation (e.g., harvesting a topic ID from a space dynamic or card).
     */
    fun observe(
        id: Long,
        name: String,
        useful: Boolean,
        original: Boolean = useful,
        duplicate: Boolean = false,
        marketing: Boolean = false,
        authorMid: Long = 0L,
        categoryHint: String = "",
        publishTimeSec: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (id <= 0L || name.isBlank()) return
        val cleanName = name.trim().take(24)
        val prev = topics[id]
        val inferred = if (prev != null && prev.category != "discussion") prev.category else inferCategory(cleanName, categoryHint)
        val authors = topicAuthorSets.getOrPut(id) { ConcurrentHashMap.newKeySet() }
        if (authorMid > 0L && authors.size < 120) authors.add(authorMid)
        val pubMs = if (publishTimeSec > 0L) publishTimeSec * 1000L else 0L
        topics[id] = TopicStat(
            id = id,
            name = cleanName,
            category = inferred,
            totalPosts = (prev?.totalPosts ?: 0) + 1,
            usefulPosts = (prev?.usefulPosts ?: 0) + if (useful) 1 else 0,
            highQualityPosts = (prev?.highQualityPosts ?: 0) + if (useful && original && !marketing) 1 else 0,
            originalPosts = (prev?.originalPosts ?: 0) + if (original) 1 else 0,
            marketingPosts = (prev?.marketingPosts ?: 0) + if (marketing) 1 else 0,
            duplicatePosts = (prev?.duplicatePosts ?: 0) + if (duplicate) 1 else 0,
            uniqueAuthors = maxOf(prev?.uniqueAuthors ?: 0, authors.size),
            recallAttempts = prev?.recallAttempts ?: 0,
            recallSuccesses = prev?.recallSuccesses ?: 0,
            lastActiveAtMs = maxOf(prev?.lastActiveAtMs ?: 0L, pubMs),
            lastPolledAt = prev?.lastPolledAt ?: 0L,
            discoveredAtMs = prev?.discoveredAtMs?.takeIf { it > 0L } ?: nowMs,
        )
        trimIfNeeded()
        dirtyCount++
        if (dirtyCount >= 6) {
            dirtyCount = 0
            persistAsync()
        }
    }

    fun markPolled(id: Long, nowMs: Long = System.currentTimeMillis()) {
        val prev = topics[id] ?: return
        topics[id] = prev.copy(lastPolledAt = nowMs)
        persistAsync()
    }

    /**
     * Bayesian-smoothed post-level topic quality score in `[0.08, 0.98]`.
     * All rates divide by the same denominator (`totalPosts + priorW`).
     */
    fun usefulRate(id: Long): Double {
        val stat = topics[id] ?: return 0.50
        val priorW = 4.0
        val denom = stat.totalPosts + priorW
        val usefulRatio = (stat.usefulPosts + priorW * 0.50) / denom
        val highQRatio = (stat.highQualityPosts + priorW * 0.35) / denom
        val origRatio = (stat.originalPosts + priorW * 0.55) / denom
        val mktRatio = (stat.marketingPosts + priorW * 0.08) / denom
        val dupRatio = (stat.duplicatePosts + priorW * 0.06) / denom
        val authorDiversity = (stat.uniqueAuthors / 10.0).coerceIn(0.0, 1.0)
        val recallSuccess = if (stat.recallAttempts > 0) {
            (stat.recallSuccesses + 1.0) / (stat.recallAttempts + 2.0)
        } else 0.65
        val score = usefulRatio * 0.34 +
            highQRatio * 0.22 +
            origRatio * 0.20 +
            authorDiversity * 0.12 +
            recallSuccess * 0.12 -
            mktRatio * 0.42 -
            dupRatio * 0.22
        return score.coerceIn(0.08, 0.98)
    }

    /**
     * Multi-factor recall priority blending objective topic quality, user interest match
     * (including account-scoped topic affinity), recency activity, and stale exploration fairness.
     */
    fun recallPriority(
        id: Long,
        name: String,
        interestKeywords: List<String> = emptyList(),
        accountTopicPrefs: Map<String, Double> = emptyMap(),
        ratios: TopicBucketRatios = TopicBucketRatios(),
        nowMs: Long = System.currentTimeMillis(),
    ): Double {
        val stat = topics[id]
        val quality = usefulRate(id)
        val lower = name.lowercase()
        val kwMatch = interestKeywords.any { it.length >= 2 && lower.contains(it.lowercase()) }
        val accountPref = accountTopicPrefs.entries.firstOrNull { (k, _) ->
            k.length >= 2 && (lower.contains(k) || k.contains(lower))
        }?.value ?: 0.0
        val interestSignal = ((if (kwMatch) 0.70 else 0.15) + accountPref * 0.55).coerceIn(0.0, 1.0)

        val activeAgeHours = if ((stat?.lastActiveAtMs ?: 0L) > 0L) {
            ((nowMs - stat!!.lastActiveAtMs).coerceAtLeast(0L) / 3_600_000.0)
        } else 36.0
        val activeSignal = exp(-activeAgeHours / 72.0).coerceIn(0.15, 1.0)

        val isFresh = stat == null || stat.totalPosts < 5
        val adjacentMatch = adjacentKeywordsFor(interestKeywords).any { lower.contains(it) }
        val freshAdjacentSignal = when {
            isFresh && adjacentMatch -> 0.95
            adjacentMatch -> 0.75
            isFresh -> 0.65
            else -> 0.20
        }

        val lastPolled = stat?.lastPolledAt ?: 0L
        val minsSincePoll = if (lastPolled <= 0L) 180.0 else ((nowMs - lastPolled).coerceAtLeast(0L) / 60_000.0)
        val staleSignal = (minsSincePoll / 120.0).coerceIn(0.0, 1.0)

        val totalW = (ratios.interest + ratios.provenQuality + ratios.activeDiscussion + ratios.freshAdjacent + ratios.staleExplore)
            .coerceAtLeast(0.01)
        val blended = (
            interestSignal * ratios.interest +
                quality * ratios.provenQuality +
                activeSignal * ratios.activeDiscussion +
                freshAdjacentSignal * ratios.freshAdjacent +
                staleSignal * ratios.staleExplore
            ) / totalW
        // Explicit user negative feedback still depresses a topic strongly
        val negPenalty = if (accountPref < -0.20) accountPref * 0.45 else 0.0
        return (blended + negPenalty).coerceIn(0.04, 1.35)
    }

    /**
     * Returns discovered real topics belonging to [category] (or related adjacent domains),
     * excluding low-quality spam-heavy topics (`usefulRate < 0.28`).
     */
    fun discoveredPairsForCategory(
        category: String,
        limit: Int = 8,
        interestKeywords: List<String> = emptyList(),
        accountTopicPrefs: Map<String, Double> = emptyMap(),
        nowMs: Long = System.currentTimeMillis(),
    ): List<Pair<Long, String>> {
        val norm = category.trim().lowercase()
        val matching = topics.values.filter { stat ->
            val okQuality = stat.totalPosts < 3 || usefulRate(stat.id) >= 0.28
            okQuality && (
                norm.isBlank() ||
                    stat.category == norm ||
                    (norm == "knowledge" && stat.category == "tech") ||
                    (norm == "tech" && stat.category == "knowledge")
                )
        }
        return matching
            .sortedWith(
                compareByDescending<TopicStat> {
                    recallPriority(it.id, it.name, interestKeywords, accountTopicPrefs, nowMs = nowMs)
                }.thenBy { it.lastPolledAt },
            )
            .take(limit)
            .map { it.id to it.name }
    }

    fun discoveredPairs(limit: Int = 16): List<Pair<Long, String>> =
        topics.values
            .filter { it.totalPosts < 3 || usefulRate(it.id) >= 0.28 }
            .sortedWith(compareByDescending<TopicStat> { usefulRate(it.id) }.thenBy { it.lastPolledAt })
            .take(limit)
            .map { it.id to it.name }

    /**
     * Selects a balanced topic batch from [candidates] combining seed topics and dynamically discovered topics
     * using the 5-bucket strategy (`35% interest / 25% quality / 20% active / 15% fresh / 5% stale`).
     */
    fun selectTopics(
        candidates: List<Pair<Long, String>>,
        count: Int,
        page: Int,
        interestKeywords: List<String> = emptyList(),
        accountTopicPrefs: Map<String, Double> = emptyMap(),
        ratios: TopicBucketRatios = TopicBucketRatios(),
        nowMs: Long = System.currentTimeMillis(),
    ): List<Pair<Long, String>> {
        val distinct = candidates.distinctBy { it.first }
        if (distinct.isEmpty() || count <= 0) return emptyList()
        if (distinct.size <= count) return distinct

        val ranked = distinct.sortedWith(
            compareByDescending<Pair<Long, String>> {
                recallPriority(it.first, it.second, interestKeywords, accountTopicPrefs, ratios, nowMs)
            }.thenBy { topics[it.first]?.lastPolledAt ?: 0L }.thenBy { it.first },
        )
        val out = ArrayList<Pair<Long, String>>(count)
        val used = HashSet<Long>()
        val startIdx = Math.floorMod((page - 1).coerceAtLeast(0) * count, ranked.size)

        // Slot 0: rotate through top-ranked priority topics so every page explores cleanly
        val primary = ranked[startIdx % ranked.size]
        out += primary
        used += primary.first

        // Remaining slots: favor least-recently-polled fresh/discovered topic when available
        if (out.size < count) {
            val freshCandidates = distinct
                .filter { it.first !in used }
                .sortedWith(
                    compareBy<Pair<Long, String>> { topics[it.first]?.lastPolledAt ?: 0L }
                        .thenByDescending { recallPriority(it.first, it.second, interestKeywords, accountTopicPrefs, ratios, nowMs) },
                )
            for (cand in freshCandidates) {
                if (out.size >= count) break
                out += cand
                used += cand.first
            }
        }
        return out
    }

    /**
     * Maps user interest keywords into an appropriate topic category hint (used especially by
     * `PostContentFilter.VIDEO` so video filtering follows user interests instead of hardcoded "game").
     */
    fun inferPreferredCategoryFromInterests(
        interestKeywords: List<String>,
        rotationSeed: Int = 0,
    ): String {
        if (interestKeywords.isEmpty()) {
            val rotation = listOf("daily", "tech", "knowledge", "visual", "music", "discussion", "game")
            return rotation[Math.floorMod(rotationSeed, rotation.size)]
        }
        val joined = interestKeywords.joinToString(" ").lowercase()
        val scores = linkedMapOf(
            "tech" to TECH_KEYWORDS.count { joined.contains(it) },
            "knowledge" to KNOWLEDGE_KEYWORDS.count { joined.contains(it) },
            "visual" to VISUAL_KEYWORDS.count { joined.contains(it) },
            "music" to MUSIC_KEYWORDS.count { joined.contains(it) },
            "daily" to DAILY_KEYWORDS.count { joined.contains(it) },
            "game" to GAME_KEYWORDS.count { joined.contains(it) },
            "discussion" to DISCUSSION_KEYWORDS.count { joined.contains(it) },
        )
        val best = scores.maxByOrNull { it.value }
        return if (best != null && best.value > 0) best.key else {
            val rotation = listOf("tech", "daily", "knowledge", "visual", "music")
            rotation[Math.floorMod(rotationSeed, rotation.size)]
        }
    }

    private fun adjacentKeywordsFor(interestKeywords: List<String>): List<String> {
        if (interestKeywords.isEmpty()) return emptyList()
        val joined = interestKeywords.joinToString(" ").lowercase()
        return buildList {
            if (listOf("编程", "代码", "开发", "android", "kotlin", "python", "软件").any { joined.contains(it) }) {
                addAll(listOf("ai", "开源", "效率", "工具", "数码", "架构"))
            }
            if (listOf("摄影", "相机", "镜头", "拍照", "修图").any { joined.contains(it) }) {
                addAll(listOf("旅行", "风景", "构图", "器材", "设计", "日常"))
            }
            if (listOf("动漫", "二次元", "番剧", "插画", "绘画").any { joined.contains(it) }) {
                addAll(listOf("手绘", "模型", "手办", "配音", "同人", "动画"))
            }
            if (listOf("音乐", "乐器", "钢琴", "吉他", "唱歌", "耳机").any { joined.contains(it) }) {
                addAll(listOf("编曲", "现场", "耳机", "音频", "live", "乐理"))
            }
            if (listOf("美食", "猫", "宠物", "生活", "日常").any { joined.contains(it) }) {
                addAll(listOf("做饭", "城市", "旅行", "桌搭", "记录"))
            }
        }
    }

    fun snapshot(): List<TopicStat> = topics.values.sortedByDescending { usefulRate(it.id) }

    fun clearForTest() {
        topics.clear()
        topicAuthorSets.clear()
        dirtyCount = 0
    }

    private fun trimIfNeeded() {
        if (topics.size <= MAX_TOPICS) return
        val drop = topics.values
            .sortedWith(compareBy<TopicStat> { usefulRate(it.id) }.thenBy { it.lastPolledAt })
            .take(topics.size - MAX_TOPICS)
        drop.forEach {
            topics.remove(it.id)
            topicAuthorSets.remove(it.id)
        }
    }

    private fun loadFromPrefs(sp: SharedPreferences) {
        val raw = sp.getString(KEY_TOPICS_JSON, null) ?: return
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optLong("id", 0L)
                val name = o.optString("n", "").trim()
                if (id <= 0L || name.isBlank()) continue
                val cat = o.optString("c", "").ifBlank { inferCategory(name) }
                topics[id] = TopicStat(
                    id = id,
                    name = name,
                    category = cat,
                    totalPosts = o.optInt("s", 0),
                    usefulPosts = o.optInt("u", 0),
                    highQualityPosts = o.optInt("hq", 0),
                    originalPosts = o.optInt("o", 0),
                    marketingPosts = o.optInt("m", 0),
                    duplicatePosts = o.optInt("d", 0),
                    uniqueAuthors = o.optInt("ua", 0),
                    recallAttempts = o.optInt("ra", 0),
                    recallSuccesses = o.optInt("rs", 0),
                    lastActiveAtMs = o.optLong("la", 0L),
                    lastPolledAt = o.optLong("p", 0L),
                    discoveredAtMs = o.optLong("da", 0L),
                )
            }
        }
    }

    private fun persistAsync() {
        val sp = prefs ?: return
        runCatching {
            val arr = JSONArray()
            topics.values.take(MAX_TOPICS).forEach { s ->
                arr.put(
                    JSONObject()
                        .put("id", s.id)
                        .put("n", s.name)
                        .put("c", s.category)
                        .put("s", s.totalPosts)
                        .put("u", s.usefulPosts)
                        .put("hq", s.highQualityPosts)
                        .put("o", s.originalPosts)
                        .put("m", s.marketingPosts)
                        .put("d", s.duplicatePosts)
                        .put("ua", s.uniqueAuthors)
                        .put("ra", s.recallAttempts)
                        .put("rs", s.recallSuccesses)
                        .put("la", s.lastActiveAtMs)
                        .put("p", s.lastPolledAt)
                        .put("da", s.discoveredAtMs)
                )
            }
            sp.edit().putString(KEY_TOPICS_JSON, arr.toString()).apply()
        }
    }

    private val TECH_KEYWORDS = listOf(
        "ai", "数码", "手机", "电脑", "软件", "编程", "开源", "代码", "科技", "极客",
        "桌搭", "效率", "硬件", "评测", "测评", "安卓", "linux", "python", "算法", "模型",
    )
    private val KNOWLEDGE_KEYWORDS = listOf(
        "学习", "教程", "知识", "英语", "考研", "考试", "职场", "经验", "历史", "人文",
        "心理", "科学", "科普", "读书", "方法", "指南", "面试", "成长", "笔记",
    )
    private val VISUAL_KEYWORDS = listOf(
        "摄影", "画", "插画", "手绘", "彩铅", "动漫", "二次元", "设计", "手工", "模型",
        "手办", "风景", "构图", "壁纸", "作品", "返图", "板绘", "原画", "cos",
    )
    private val MUSIC_KEYWORDS = listOf(
        "音乐", "歌", "乐器", "钢琴", "吉他", "耳机", "编曲", "演唱", "live", "翻唱",
        "电台", "音频", "hifi", "爵士", "摇滚", "vocaloid", "初音",
    )
    private val DAILY_KEYWORDS = listOf(
        "日常", "生活", "美食", "猫", "狗", "宠物", "萌宠", "旅行", "校园", "做饭",
        "探店", "城市", "见闻", "日记", "记录", "随拍", "吃", "喝", "咖啡",
    )
    private val GAME_KEYWORDS = listOf(
        "游戏", "攻略", "电竞", "抽卡", "原神", "明日方舟", "星穹铁道", "鸣潮", "独立游戏",
        "steam", "switch", "主机", "实况", "副本", "开荒", "bug",
    )
    private val DISCUSSION_KEYWORDS = listOf(
        "讨论", "观点", "话题", "吐槽", "趣事", "幽默", "问答", "聊聊", "体验", "分享",
    )
}
