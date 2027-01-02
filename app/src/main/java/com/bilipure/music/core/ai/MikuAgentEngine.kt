package com.bilipure.music.core.ai

import android.content.Context
import com.bilipure.music.core.live.FollowedLiveRailController
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.network.asArr
import com.bilipure.music.core.network.bool
import com.bilipure.music.core.network.str
import com.bilipure.music.core.recommendation.AlgorithmStudioMapper
import com.bilipure.music.core.recommendation.RecommendationProfileStore
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class AgentVideoCard(
    val bvid: String,
    val aid: Long = 0L,
    val title: String,
    val authorName: String = "",
    val authorMid: Long = 0L,
    val authorAvatar: String = "",
    val coverUrl: String = "",
    val durationSec: Int = 0,
    val viewCount: Long = 0L,
    val desc: String = "",
    val tname: String = "",
) {
    fun toBiliVideoItem(): BiliVideoItem = BiliVideoItem(
        bvid = bvid,
        aid = aid,
        title = title,
        desc = desc,
        coverUrl = coverUrl,
        authorName = authorName.ifBlank { "B站UP主" },
        authorMid = authorMid,
        authorAvatar = authorAvatar,
        durationSec = durationSec,
        viewCount = viewCount,
        tname = tname,
    )
}

@Serializable
data class AgentTrackCard(
    val bvid: String,
    val aid: Long = 0L,
    val title: String,
    val cleanTitle: String = "",
    val artist: String = "",
    val artistMid: Long = 0L,
    val coverUrl: String = "",
    val durationSec: Int = 0,
) {
    fun toTrack(): Track = Track(
        bvid = bvid,
        aid = aid,
        title = title,
        cleanTitle = cleanTitle.ifBlank { title },
        artist = artist.ifBlank { "B站UP主" },
        artistMid = artistMid,
        coverUrl = coverUrl,
        durationSec = durationSec,
    )
}

@Serializable
data class AgentLiveCard(
    val platformId: String,
    val platformName: String,
    val roomId: String,
    val title: String,
    val anchorName: String,
    val anchorUid: Long = 0L,
    val coverUrl: String = "",
    val areaName: String = "",
    val viewerCount: Long = 0L,
) {
    fun toLiveRoom(): LiveRoom {
        val plat = LivePlatform.entries.firstOrNull { it.name.equals(platformId, ignoreCase = true) }
            ?: LivePlatform.BILIBILI
        return LiveRoom(
            platform = plat,
            roomId = roomId,
            title = title,
            anchorName = anchorName,
            anchorUid = anchorUid,
            coverUrl = coverUrl,
            areaName = areaName,
            viewerCount = viewerCount,
            popularity = viewerCount,
        )
    }
}

@Serializable
data class AgentActionChip(
    val actionId: String,
    val label: String,
)

enum class MikuAgentToolKind {
    NONE,
    SEARCH_VIDEOS,
    SEARCH_MUSIC,
    CHECK_LIVE,
    TUNE_ALGORITHM,
    NAVIGATE,
}

data class MikuAgentPlan(
    val tool: MikuAgentToolKind,
    val queries: List<String> = emptyList(),
    val autoPlay: Boolean = false,
    val boostCategories: List<String> = emptyList(),
    val reduceCategories: List<String> = emptyList(),
    val navTarget: String = "",
)

data class MikuAgentExecutionResult(
    val toolExecuted: MikuAgentToolKind = MikuAgentToolKind.NONE,
    val badgeSummary: String = "",
    val groundedContextForLlm: String = "",
    val videoCards: List<AgentVideoCard> = emptyList(),
    val trackCards: List<AgentTrackCard> = emptyList(),
    val liveCards: List<AgentLiveCard> = emptyList(),
    val actionChips: List<AgentActionChip> = emptyList(),
    val autoPlayTracks: List<Track> = emptyList(),
    val immediateNavTarget: String? = null,
)

/**
 * MikuMiku In-App Agent Tool Planner & Executor for the centered DeepSeek AI Assistant.
 *
 * Design:
 * - Zero overhead on normal Q&A (fast deterministic pre-filter skips planner when no app-tool intent exists).
 * - Hybrid JSON planner + deterministic local fallback so tool invocation works reliably across ALL models
 *   (including DeepSeek R1 / V4 / V3 / custom OpenAI-compatible relays) while keeping live streaming
 *   Chain-of-Thought intact in the final response.
 * - Executes REAL MikuMiku capabilities: Bilibili video search, Bilibili music search & auto-play,
 *   multi-platform followed live check, Algorithm Studio profile tuning, and in-app navigation.
 */
object MikuAgentEngine {

    private val VIDEO_INTENT_KEYWORDS = listOf(
        "视频", "教程", "解说", "测评", "评测", "纪录片", "混剪", "鬼畜", "攻略",
        "入门", "避坑", "科普", "vlog", "合集", "up主", "UP主", "b站", "B站",
        "想看", "看点", "找几个", "搜一下", "搜一搜", "推荐几个", "推荐一些",
    )

    private val MUSIC_INTENT_KEYWORDS = listOf(
        "放一首", "播放", "听歌", "歌单", "纯音乐", "轻音乐", "歌曲", "音乐",
        "想听", "bgm", "BGM", "ost", "OST", "单曲", "来一首", "切歌",
    )

    private val LIVE_INTENT_KEYWORDS = listOf(
        "谁在直播", "直播间", "开播", "主播在播", "关注的主播", "看直播",
    )

    private val ALGO_INTENT_KEYWORDS = listOf(
        "推荐算法", "算法工作室", "少推", "多推", "不想看", "减少推荐", "增加推荐", "调教推荐", "定制算法",
    )

    private val NAV_TARGETS = listOf(
        "algorithm_studio" to listOf("打开算法工作室", "去算法工作室", "进入算法工作室"),
        "ai_collection" to listOf("打开AI收藏", "打开ai收藏", "看我的AI收藏", "看ai收藏"),
        "message_center" to listOf("打开消息", "查看私信", "看消息通知", "打开私信"),
        "vertical_video" to listOf("打开竖屏", "刷竖屏", "看竖屏视频"),
        "posts" to listOf("打开帖子", "去帖子区", "看帖子"),
        "live_hall" to listOf("打开直播大厅", "去直播页"),
        "music_home" to listOf("回音乐首页", "打开音乐页", "去听歌页"),
        "sunny_mode_on" to listOf("晴天模式", "白蓝主题", "白蓝模式"),
        "sunny_mode_off" to listOf("深色模式", "黑粉主题", "暗黑模式"),
    )

    private val KNOWN_CATEGORIES = listOf(
        "科技", "数码", "编程", "知识", "学习", "动漫", "动画", "番剧",
        "游戏", "音乐", "生活", "美食", "影视", "摄影", "运动", "娱乐", "鬼畜", "舞蹈",
    )

    /**
     * Fast pure intent pre-check so ordinary Q&A / coding / writing prompts incur zero extra latency.
     */
    fun detectCandidateIntent(prompt: String): MikuAgentToolKind {
        val text = prompt.trim()
        if (text.isBlank()) return MikuAgentToolKind.NONE
        val lower = text.lowercase()

        for ((_, phrases) in NAV_TARGETS) {
            if (phrases.any { text.contains(it, ignoreCase = true) }) {
                return MikuAgentToolKind.NAVIGATE
            }
        }
        if (ALGO_INTENT_KEYWORDS.any { text.contains(it, ignoreCase = true) } &&
            !text.contains("怎么写") && !text.contains("提示词")
        ) {
            return MikuAgentToolKind.TUNE_ALGORITHM
        }
        if (LIVE_INTENT_KEYWORDS.any { text.contains(it, ignoreCase = true) }) {
            return MikuAgentToolKind.CHECK_LIVE
        }
        val hasMusic = MUSIC_INTENT_KEYWORDS.any { lower.contains(it.lowercase()) }
        val hasVideo = VIDEO_INTENT_KEYWORDS.any { lower.contains(it.lowercase()) }

        // If user specifically asks to play/recommend music without explicitly asking for videos
        if (hasMusic && !lower.contains("视频")) {
            return MikuAgentToolKind.SEARCH_MUSIC
        }
        if (hasVideo) {
            // Avoid triggering video search on pure abstract questions unless asking to watch/recommend/find
            val actionVerb = listOf("想看", "推荐", "找", "搜", "看点", "来点", "给我", "有没有", "视频", "教程", "测评", "解说")
            if (actionVerb.any { lower.contains(it) }) {
                return MikuAgentToolKind.SEARCH_VIDEOS
            }
        }
        return MikuAgentToolKind.NONE
    }

    /**
     * Pure deterministic fallback planner used if LLM JSON planning fails or is skipped.
     */
    fun buildLocalFallbackPlan(prompt: String, candidate: MikuAgentToolKind): MikuAgentPlan {
        val trimmed = prompt.trim()
        return when (candidate) {
            MikuAgentToolKind.NAVIGATE -> {
                val target = NAV_TARGETS.firstOrNull { (_, phrases) ->
                    phrases.any { trimmed.contains(it, ignoreCase = true) }
                }?.first.orEmpty()
                MikuAgentPlan(tool = MikuAgentToolKind.NAVIGATE, navTarget = target)
            }
            MikuAgentToolKind.CHECK_LIVE -> MikuAgentPlan(tool = MikuAgentToolKind.CHECK_LIVE)
            MikuAgentToolKind.TUNE_ALGORITHM -> {
                val boost = mutableListOf<String>()
                val reduce = mutableListOf<String>()
                val reduceIdx = listOf("少推", "减少", "不想看", "别推").mapNotNull { kw ->
                    trimmed.indexOf(kw).takeIf { it >= 0 }
                }.minOrNull()
                KNOWN_CATEGORIES.forEach { cat ->
                    val idx = trimmed.indexOf(cat)
                    if (idx >= 0) {
                        if (reduceIdx != null && idx > reduceIdx) reduce.add(cat) else boost.add(cat)
                    }
                }
                MikuAgentPlan(
                    tool = MikuAgentToolKind.TUNE_ALGORITHM,
                    boostCategories = boost.distinct(),
                    reduceCategories = reduce.distinct(),
                )
            }
            MikuAgentToolKind.SEARCH_MUSIC -> {
                val autoPlay = listOf("放一首", "直接播放", "帮我播", "播放", "来一首").any { trimmed.contains(it) }
                val query = extractFallbackQuery(trimmed).ifBlank { "轻音乐 氛围" }
                MikuAgentPlan(tool = MikuAgentToolKind.SEARCH_MUSIC, queries = listOf(query), autoPlay = autoPlay)
            }
            MikuAgentToolKind.SEARCH_VIDEOS -> {
                val query = extractFallbackQuery(trimmed).ifBlank { trimmed.take(24) }
                MikuAgentPlan(tool = MikuAgentToolKind.SEARCH_VIDEOS, queries = listOf(query))
            }
            MikuAgentToolKind.NONE -> MikuAgentPlan(tool = MikuAgentToolKind.NONE)
        }
    }

    internal fun extractFallbackQuery(raw: String): String {
        val cleaned = raw
            .replace(Regex("(请|帮我|给我|我想看|想看|推荐几个|推荐一些|推荐|找几个|搜一下|搜一搜|有没有|关于|相关的|相关内容|的视频|视频|放一首|直接播放|帮我播|播放|来一首|适合|的歌单|歌单|歌曲|音乐|谢谢|一下|一些|几个)"), " ")
            .replace(Regex("[，。！？、,.!?：:\"'“”‘’（）()]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.take(28)
    }

    internal fun rankAndPickVideos(rawLists: List<List<BiliVideoItem>>, maxCount: Int = 5): List<AgentVideoCard> {
        val seen = LinkedHashSet<String>()
        val merged = mutableListOf<BiliVideoItem>()
        // Round-robin interleave queries first so multi-query results stay diverse
        val maxLen = rawLists.maxOfOrNull { it.size } ?: 0
        for (idx in 0 until maxLen) {
            for (list in rawLists) {
                val item = list.getOrNull(idx) ?: continue
                if (item.bvid.isBlank() || item.title.isBlank()) continue
                if (seen.add(item.bvid)) {
                    merged.add(item)
                }
            }
        }
        return merged
            .sortedByDescending { v ->
                var score = 0.0
                if (v.durationSec in 45..3600) score += 2.0 else if (v.durationSec >= 20) score += 0.8
                score += kotlin.math.ln((v.viewCount.coerceAtLeast(1L) + 10L).toDouble()) * 0.45
                if (v.coverUrl.isNotBlank()) score += 0.5
                score
            }
            .take(maxCount)
            .map { v ->
                AgentVideoCard(
                    bvid = v.bvid,
                    aid = v.aid,
                    title = v.title,
                    authorName = v.authorName,
                    authorMid = v.authorMid,
                    authorAvatar = v.authorAvatar,
                    coverUrl = v.coverUrl,
                    durationSec = v.durationSec,
                    viewCount = v.viewCount,
                    desc = v.desc.take(160),
                    tname = v.tname,
                )
            }
    }

    suspend fun planAndExecute(
        context: Context,
        userPrompt: String,
        deepSeekClient: DeepSeekClient,
        biliApi: BiliApiService?,
        followedLiveRailController: FollowedLiveRailController?,
        onStatusUpdate: (String) -> Unit = {},
    ): MikuAgentExecutionResult {
        val candidate = detectCandidateIntent(userPrompt)
        if (candidate == MikuAgentToolKind.NONE) return MikuAgentExecutionResult()

        // Step 1: Plan structured tool arguments (LLM JSON planner for media/algo; instant local for nav/live)
        val plan = when (candidate) {
            MikuAgentToolKind.NAVIGATE, MikuAgentToolKind.CHECK_LIVE -> {
                buildLocalFallbackPlan(userPrompt, candidate)
            }
            else -> {
                onStatusUpdate("DeepSeek Agent 正在理解意图并规划工具调用…")
                planWithDeepSeekOrFallback(userPrompt, candidate, deepSeekClient)
            }
        }

        if (plan.tool == MikuAgentToolKind.NONE) return MikuAgentExecutionResult()

        // Step 2: Execute real MikuMiku in-app tool
        return when (plan.tool) {
            MikuAgentToolKind.SEARCH_VIDEOS -> executeVideoSearch(plan, biliApi, onStatusUpdate)
            MikuAgentToolKind.SEARCH_MUSIC -> executeMusicSearch(plan, biliApi, onStatusUpdate)
            MikuAgentToolKind.CHECK_LIVE -> executeCheckLive(followedLiveRailController, onStatusUpdate)
            MikuAgentToolKind.TUNE_ALGORITHM -> executeTuneAlgorithm(context, plan, onStatusUpdate)
            MikuAgentToolKind.NAVIGATE -> executeNavigate(plan)
            MikuAgentToolKind.NONE -> MikuAgentExecutionResult()
        }
    }

    private suspend fun planWithDeepSeekOrFallback(
        userPrompt: String,
        candidate: MikuAgentToolKind,
        deepSeekClient: DeepSeekClient,
    ): MikuAgentPlan {
        val fallback = buildLocalFallbackPlan(userPrompt, candidate)
        if (!deepSeekClient.isConfigured()) return fallback
        return try {
            val sys = """
                你是 MikuMiku 应用内 Agent 工具规划器。请严格只返回一行 JSON，不要输出任何解释。
                可用 tool：
                - "search_videos": 用户想看/想找/求推荐某类视频。输出 queries（1~2个精准的 B 站搜索词，每个2~14字）。
                - "search_music": 用户想听歌/求推荐歌曲或歌单。输出 queries（1~2个精准搜歌词）和 autoPlay（用户说"直接播放/放一首/来一首"时为 true，仅推荐歌单时为 false）。
                - "tune_algorithm": 用户想调整 MikuMiku 推荐算法偏好。输出 boostCategories 和 reduceCategories（从 [科技,数码,知识,动漫,游戏,音乐,生活,美食,影视,摄影,娱乐] 中选）。
                - "none": 只是普通聊天问答，不需要调用任何应用工具。
                返回格式：{"tool":"...","queries":["..."],"autoPlay":false,"boostCategories":[],"reduceCategories":[]}
            """.trimIndent()
            val obj = deepSeekClient.chatJson(
                systemPrompt = sys,
                userPrompt = userPrompt,
                maxTokens = 220,
            )

            val toolName = obj.str("tool").lowercase()
            val toolKind = when (toolName) {
                "search_videos" -> MikuAgentToolKind.SEARCH_VIDEOS
                "search_music" -> MikuAgentToolKind.SEARCH_MUSIC
                "tune_algorithm" -> MikuAgentToolKind.TUNE_ALGORITHM
                "check_live" -> MikuAgentToolKind.CHECK_LIVE
                "none" -> MikuAgentToolKind.NONE
                else -> fallback.tool
            }
            val queries = obj["queries"].asArr()
                ?.mapNotNull { runCatching { it.jsonPrimitive.content.trim() }.getOrNull() }
                ?.filter { it.isNotBlank() }
                ?.take(2)
                .orEmpty()
                .ifEmpty { fallback.queries }
            val boost = obj["boostCategories"].asArr()
                ?.mapNotNull { runCatching { it.jsonPrimitive.content.trim() }.getOrNull() }
                ?.filter { it.isNotBlank() }
                .orEmpty()
                .ifEmpty { fallback.boostCategories }
            val reduce = obj["reduceCategories"].asArr()
                ?.mapNotNull { runCatching { it.jsonPrimitive.content.trim() }.getOrNull() }
                ?.filter { it.isNotBlank() }
                .orEmpty()
                .ifEmpty { fallback.reduceCategories }

            MikuAgentPlan(
                tool = toolKind,
                queries = queries,
                autoPlay = obj.bool("autoPlay", fallback.autoPlay),
                boostCategories = boost,
                reduceCategories = reduce,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            fallback
        }
    }

    private suspend fun executeVideoSearch(
        plan: MikuAgentPlan,
        biliApi: BiliApiService?,
        onStatusUpdate: (String) -> Unit,
    ): MikuAgentExecutionResult {
        if (biliApi == null || plan.queries.isEmpty()) return MikuAgentExecutionResult()
        val queriesLabel = plan.queries.joinToString("」「")
        onStatusUpdate("正在为你检索 B 站相关视频：「$queriesLabel」…")

        val lists = withContext(Dispatchers.IO) {
            coroutineScope {
                plan.queries.take(2).map { q ->
                    async {
                        runCatching { biliApi.searchVideos(keyword = q, page = 1, order = "totalrank") }
                            .getOrDefault(emptyList())
                    }
                }.awaitAll()
            }
        }
        val picked = rankAndPickVideos(lists, maxCount = 5)
        if (picked.isEmpty()) {
            return MikuAgentExecutionResult(
                toolExecuted = MikuAgentToolKind.SEARCH_VIDEOS,
                badgeSummary = "未检索到匹配的 B 站视频",
                groundedContextForLlm = "【应用内工具结果】已尝试在 B 站搜索「$queriesLabel」，但暂未返回有效结果。请如实告知并给出可尝试的关键词建议。",
            )
        }

        val grounded = buildString {
            appendLine("【应用内工具已执行：search_videos】")
            appendLine("已根据关键词「$queriesLabel」在 B 站检索到以下 ${picked.size} 个真实可播放视频（前端将直接把它们渲染成可点击视频卡片附在你的回复下方）：")
            picked.forEachIndexed { idx, v ->
                val plays = Formatters.formatPlayCount(v.viewCount)
                val dur = if (v.durationSec > 0) "${v.durationSec / 60}:${"%02d".format(v.durationSec % 60)}" else ""
                appendLine("${idx + 1}. 《${v.title}》 | UP主：${v.authorName} | 播放：$plays $dur")
            }
            appendLine("请你结合用户需求，用自然清晰、简洁有价值的语气串讲并推荐这几个视频的看点，不要编造上面清单以外的视频或 BV 号，也不要输出 Markdown 链接。")
        }

        return MikuAgentExecutionResult(
            toolExecuted = MikuAgentToolKind.SEARCH_VIDEOS,
            badgeSummary = "已全站检索 ${picked.size} 个相关视频 · 点击卡片直达播放",
            groundedContextForLlm = grounded,
            videoCards = picked,
        )
    }

    private suspend fun executeMusicSearch(
        plan: MikuAgentPlan,
        biliApi: BiliApiService?,
        onStatusUpdate: (String) -> Unit,
    ): MikuAgentExecutionResult {
        if (biliApi == null || plan.queries.isEmpty()) return MikuAgentExecutionResult()
        val queriesLabel = plan.queries.joinToString("」「")
        onStatusUpdate("正在为你检索 B 站音源：「$queriesLabel」…")

        val rawTracks = withContext(Dispatchers.IO) {
            coroutineScope {
                plan.queries.take(2).map { q ->
                    async {
                        runCatching { biliApi.searchTracks(keyword = q, page = 1) }
                            .getOrDefault(emptyList())
                    }
                }.awaitAll().flatten()
            }
        }
        val seen = LinkedHashSet<String>()
        val pickedTracks = rawTracks
            .filter { it.bvid.isNotBlank() && it.title.isNotBlank() && seen.add(it.bvid) }
            .take(5)
        if (pickedTracks.isEmpty()) {
            return MikuAgentExecutionResult(
                toolExecuted = MikuAgentToolKind.SEARCH_MUSIC,
                badgeSummary = "未找到匹配音源",
            )
        }

        val cards = pickedTracks.map { t ->
            AgentTrackCard(
                bvid = t.bvid,
                aid = t.aid,
                title = t.title,
                cleanTitle = t.cleanTitle,
                artist = t.artist,
                artistMid = t.artistMid,
                coverUrl = t.coverUrl,
                durationSec = t.durationSec,
            )
        }

        val grounded = buildString {
            appendLine("【应用内工具已执行：search_music】")
            if (plan.autoPlay) {
                appendLine("已自动开始播放第一首《${pickedTracks.first().cleanTitle.ifBlank { pickedTracks.first().title }}》。")
            }
            appendLine("已为你找到以下 ${cards.size} 首真实可播放音源（前端将在回复下方渲染可点击播放卡片）：")
            cards.forEachIndexed { idx, t ->
                appendLine("${idx + 1}. 《${t.cleanTitle.ifBlank { t.title }}》 - ${t.artist}")
            }
            appendLine("请用温暖简洁的口吻介绍这几首曲目的听感亮点，不要虚构清单外歌曲。")
        }

        return MikuAgentExecutionResult(
            toolExecuted = MikuAgentToolKind.SEARCH_MUSIC,
            badgeSummary = if (plan.autoPlay) {
                "已为你开始播放并整理 ${cards.size} 首音源"
            } else {
                "已为你检索 ${cards.size} 首真实音源 · 点击即播"
            },
            groundedContextForLlm = grounded,
            trackCards = cards,
            autoPlayTracks = if (plan.autoPlay) pickedTracks else emptyList(),
        )
    }

    private suspend fun executeCheckLive(
        controller: FollowedLiveRailController?,
        onStatusUpdate: (String) -> Unit,
    ): MikuAgentExecutionResult {
        if (controller == null) return MikuAgentExecutionResult()
        onStatusUpdate("正在查询全平台关注主播开播状态…")
        var items = controller.uiState.value.items
        if (items.isEmpty()) {
            controller.refreshNow(force = false)
            kotlinx.coroutines.delay(500L)
            items = controller.uiState.value.items
        }
        val liveCards = items.take(5).map { item ->
            AgentLiveCard(
                platformId = item.platform.name,
                platformName = item.platform.displayName,
                roomId = item.roomId,
                title = item.room.title.ifBlank { "${item.anchorName} 的直播间" },
                anchorName = item.anchorName,
                anchorUid = item.anchorUid,
                coverUrl = item.room.coverUrl.ifBlank { item.anchorAvatar },
                areaName = item.room.areaName,
                viewerCount = item.room.viewerCount ?: item.room.popularity,
            )
        }

        val grounded = if (liveCards.isEmpty()) {
            "【应用内工具已执行：check_live】当前关注的各平台主播暂无正在开播的房间。请礼貌告知用户，并提示可以前往直播大厅逛逛。"
        } else {
            buildString {
                appendLine("【应用内工具已执行：check_live】")
                appendLine("当前共有 ${items.size} 位关注主播正在直播，以下展示前 ${liveCards.size} 个（前端会渲染可点击进房卡片）：")
                liveCards.forEachIndexed { idx, l ->
                    appendLine("${idx + 1}. [${l.platformName}] ${l.anchorName}：《${l.title}》")
                }
                appendLine("请简洁汇报当前开播情况。")
            }
        }

        return MikuAgentExecutionResult(
            toolExecuted = MikuAgentToolKind.CHECK_LIVE,
            badgeSummary = if (liveCards.isEmpty()) "当前暂无关注主播开播" else "检测到 ${items.size} 位关注主播正在直播",
            groundedContextForLlm = grounded,
            liveCards = liveCards,
            actionChips = listOf(AgentActionChip("open_live_hall", "前往直播大厅")),
        )
    }

    private fun executeTuneAlgorithm(
        context: Context,
        plan: MikuAgentPlan,
        onStatusUpdate: (String) -> Unit,
    ): MikuAgentExecutionResult {
        if (plan.boostCategories.isEmpty() && plan.reduceCategories.isEmpty()) {
            return MikuAgentExecutionResult(
                toolExecuted = MikuAgentToolKind.TUNE_ALGORITHM,
                badgeSummary = "可直接前往算法工作室微调偏好",
                groundedContextForLlm = "【应用内工具提示】用户希望调整推荐算法，但未指定具体分区。请简短说明如何调整，并引导点击下方「打开算法工作室」按钮。",
                actionChips = listOf(AgentActionChip("open_algorithm_studio", "打开算法工作室")),
            )
        }
        onStatusUpdate("正在更新算法工作室推荐偏好…")
        RecommendationProfileStore.ensureInitialized(context)
        var draft = RecommendationProfileStore.activeProfile.value
        val appliedChanges = mutableListOf<String>()

        plan.boostCategories.forEach { rawCat ->
            val mapped = mapToStudioCategory(rawCat)
            draft = AlgorithmStudioMapper.setVideoCategoryLevel(
                profile = draft,
                category = mapped,
                level = AlgorithmStudioMapper.InterestLevel.LOVE,
            )
            appliedChanges.add("↑ 提高「$mapped」推荐权重")
        }
        plan.reduceCategories.forEach { rawCat ->
            val mapped = mapToStudioCategory(rawCat)
            draft = AlgorithmStudioMapper.setVideoCategoryLevel(
                profile = draft,
                category = mapped,
                level = AlgorithmStudioMapper.InterestLevel.BLOCKED,
            )
            appliedChanges.add("↓ 降低「$mapped」推荐权重")
        }
        draft = AlgorithmStudioMapper.ensureExplicitEngineWhenNeeded(draft)
        RecommendationProfileStore.saveProfile(context, draft, activate = true)

        val summaryLine = appliedChanges.distinct().joinToString("；")
        return MikuAgentExecutionResult(
            toolExecuted = MikuAgentToolKind.TUNE_ALGORITHM,
            badgeSummary = "已应用算法偏好：$summaryLine",
            groundedContextForLlm = "【应用内工具已执行：tune_algorithm】已成功为用户的「${draft.name}」推荐方案保存并生效以下调整：$summaryLine。请简短确认已生效并提醒刷新推荐流即可看到变化。",
            actionChips = listOf(
                AgentActionChip("open_algorithm_studio", "查看算法工作室"),
                AgentActionChip("open_video_home", "回到推荐流查看"),
            ),
        )
    }

    private fun mapToStudioCategory(raw: String): String = when {
        raw.contains("科技") || raw.contains("数码") || raw.contains("编程") -> "科技数码"
        raw.contains("知识") || raw.contains("学习") -> "知识"
        raw.contains("动漫") || raw.contains("动画") || raw.contains("番") -> "动画"
        raw.contains("游戏") -> "游戏"
        raw.contains("音乐") -> "音乐"
        raw.contains("美食") -> "美食"
        raw.contains("影视") -> "影视"
        raw.contains("摄影") || raw.contains("生活") -> "生活"
        raw.contains("舞蹈") -> "舞蹈"
        raw.contains("鬼畜") -> "鬼畜"
        raw.contains("运动") -> "运动"
        else -> raw
    }

    private fun executeNavigate(plan: MikuAgentPlan): MikuAgentExecutionResult {
        val label = when (plan.navTarget) {
            "algorithm_studio" -> "已为你打开算法工作室"
            "ai_collection" -> "已为你打开 AI 收藏"
            "message_center" -> "已为你打开消息中心"
            "vertical_video" -> "已为你打开竖屏视频"
            "posts" -> "已为你切换到帖子专区"
            "live_hall" -> "已为你切换到直播大厅"
            "music_home" -> "已为你切换到音乐首页"
            "sunny_mode_on" -> "已为你切换到晴天模式（白蓝配色）"
            "sunny_mode_off" -> "已为你切换到深色模式（黑粉配色）"
            else -> ""
        }
        if (label.isBlank()) return MikuAgentExecutionResult()
        return MikuAgentExecutionResult(
            toolExecuted = MikuAgentToolKind.NAVIGATE,
            badgeSummary = label,
            groundedContextForLlm = "【应用内工具已执行：navigate】$label。请用一句话简短回复确认。",
            immediateNavTarget = plan.navTarget,
        )
    }
}
