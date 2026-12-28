package com.bilipure.music.core.recommendation

import android.content.Context
import android.content.SharedPreferences
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.domain.model.BiliVideoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class AlgorithmCategorySpec(
    val label: String,
    val keywords: List<String>,
    val searchQuery: String,
)

data class AlgorithmCardProfile(
    val useDefaultAlgorithm: Boolean = true,
    val enableBiliVideo: Boolean = true,
    val enableAcFunVideo: Boolean = false,
    val selectedVideoCategories: Set<String> = emptySet(),
    val enabledLivePlatforms: Set<String> = setOf(
        LivePlatform.BILIBILI.name,
        LivePlatform.HUYA.name,
        LivePlatform.DOUYU.name,
        LivePlatform.ACFUN.name,
        LivePlatform.YOUTUBE.name,
        LivePlatform.TWITCH.name,
    ),
    val selectedLiveInterests: Set<String> = emptySet(),
    val version: Long = 0L,
) {
    val activeVideoSourceCount: Int
        get() = (if (enableBiliVideo) 1 else 0) + (if (enableAcFunVideo) 1 else 0)

    fun isLivePlatformEnabled(platform: LivePlatform): Boolean =
        enabledLivePlatforms.contains(platform.name)
}

/**
 * Editable & persisted Algorithm Recommendation Card store ("算法推荐").
 * Drives both 2nd-floor video feed recall/ranking and live platform/room recommendations.
 */
object AlgorithmCardStore {

    private const val PREFS_NAME = "bilipure_algorithm_card_v1"
    private const val KEY_PROFILE_JSON = "profile_json"

    val ALL_VIDEO_CATEGORIES: List<AlgorithmCategorySpec> = listOf(
        AlgorithmCategorySpec("番剧", listOf("番剧", "新番", "动漫", "二次元", "连载动画"), "新番 番剧 推荐"),
        AlgorithmCategorySpec("国创", listOf("国创", "国漫", "国产动画", "凡人修仙传", "斗破"), "国创 国漫 推荐"),
        AlgorithmCategorySpec("综艺", listOf("综艺", "真人秀", "脱口秀", "舞台"), "热门 综艺 名场面"),
        AlgorithmCategorySpec("动画", listOf("动画", "MAD", "AMV", "MMD", "手书", "动漫", "二次元"), "动画 二次元 精选"),
        AlgorithmCategorySpec("鬼畜", listOf("鬼畜", "调教", "人力", "音MAD", "鬼畜调教"), "鬼畜 精选"),
        AlgorithmCategorySpec("舞蹈", listOf("舞蹈", "宅舞", "街舞", "翻跳", "编舞", "古典舞"), "舞蹈 宅舞 翻跳"),
        AlgorithmCategorySpec("娱乐", listOf("娱乐", "明星", "搞笑", "整活", "吐槽", "沙雕"), "娱乐 搞笑 整活"),
        AlgorithmCategorySpec("科技数码", listOf("科技", "数码", "手机", "电脑", "AI", "评测", "装机", "硬件", "芯片"), "科技 数码 评测 AI"),
        AlgorithmCategorySpec("美食", listOf("美食", "探店", "做饭", "食谱", "烘焙", "吃播", "料理"), "美食 探店 制作"),
        AlgorithmCategorySpec("汽车", listOf("汽车", "新能源", "试驾", "机车", "改装", "评测"), "汽车 试驾 评测"),
        AlgorithmCategorySpec("体育运动", listOf("体育", "运动", "篮球", "足球", "健身", "NBA", "羽毛球", "跑步"), "体育 运动 健身 集锦"),
        AlgorithmCategorySpec("vlog", listOf("vlog", "日常", "旅行", "生活", "记录", "留学"), "vlog 日常 旅行"),
        AlgorithmCategorySpec("电影", listOf("电影", "解说", "影评", "大片", "悬疑", "科幻"), "高分 电影 解说"),
        AlgorithmCategorySpec("电视剧", listOf("电视剧", "美剧", "日剧", "韩剧", "国剧", "剧评"), "高分 电视剧 解说"),
        AlgorithmCategorySpec("纪录片", listOf("纪录片", "自然", "历史", "人文", "BBC", "地理", "宇宙"), "高分 纪录片 推荐"),
        AlgorithmCategorySpec("游戏", listOf("游戏", "实况", "电竞", "单机", "攻略", "原神", "黑神话", "英雄联盟", "手游"), "热门 游戏 实况 攻略"),
        AlgorithmCategorySpec("音乐", listOf("音乐", "翻唱", "演奏", "MV", "演唱会", "初音", "VOCALOID", "钢琴", "吉他"), "音乐 翻唱 演奏 LIVE"),
        AlgorithmCategorySpec("影视", listOf("影视", "混剪", "剪辑", "影评", "杂谈", "预告"), "影视 混剪 杂谈"),
        AlgorithmCategorySpec("知识", listOf("知识", "科普", "学习", "历史", "财经", "英语", "哲学", "心理", "数学"), "硬核 科普 知识 学习"),
        AlgorithmCategorySpec("资讯", listOf("资讯", "新闻", "时事", "热点", "国际", "观察"), "热点 资讯 深度解析"),
        AlgorithmCategorySpec("小剧场", listOf("小剧场", "短剧", "剧情", "反转", "情景剧"), "搞笑 小剧场 短剧"),
        AlgorithmCategorySpec("时尚美妆", listOf("时尚", "美妆", "穿搭", "护肤", "化妆", "造型"), "时尚 穿搭 美妆"),
        AlgorithmCategorySpec("动物", listOf("动物", "萌宠", "猫", "狗", "喵星人", "汪星人", "野生动物"), "萌宠 动物 治愈"),
        AlgorithmCategorySpec("美女", listOf("美女", "颜值", "小姐姐", "女神", "御姐", "甜妹", "纯欲", "穿搭", "汉服", "cos", "cosplay", "变装", "写真"), "高颜值 美女 小姐姐 变装 穿搭"),
    )

    val ALL_LIVE_INTERESTS: List<AlgorithmCategorySpec> = listOf(
        AlgorithmCategorySpec("游戏电竞", listOf("游戏", "电竞", "英雄联盟", "王者", "CS", "绝地求生", "无畏契约", "DOTA", "单机", "主机", "原神"), "游戏 电竞"),
        AlgorithmCategorySpec("美女", listOf("美女", "颜值", "小姐姐", "女神", "热舞", "甜妹", "颜值区", "御姐", "二次元"), "颜值 美女 直播"),
        AlgorithmCategorySpec("虚拟主播", listOf("虚拟", "VTB", "VTuber", "二次元", "虚拟主播", "虚拟偶像", "3D"), "虚拟主播"),
        AlgorithmCategorySpec("音乐电台", listOf("音乐", "唱见", "电台", "点歌", "乐器", "助眠", "翻唱"), "音乐 唱见 电台"),
        AlgorithmCategorySpec("舞蹈才艺", listOf("舞蹈", "才艺", "颜值", "宅舞", "热舞"), "舞蹈 才艺"),
        AlgorithmCategorySpec("科技学习", listOf("学习", "自习", "编程", "科技", "知识", "考研", "英语", "数码"), "学习 科技 知识"),
        AlgorithmCategorySpec("户外美食", listOf("户外", "美食", "探店", "旅行", "钓鱼", "吃播"), "户外 美食"),
        AlgorithmCategorySpec("体育赛事", listOf("体育", "赛事", "篮球", "足球", "NBA", "台球", "格斗"), "体育 赛事"),
        AlgorithmCategorySpec("娱乐聊天", listOf("娱乐", "聊天", "杂谈", "交友", "脱口秀", "语音"), "娱乐 聊天"),
    )

    private val videoCategoryByLabel: Map<String, AlgorithmCategorySpec> =
        ALL_VIDEO_CATEGORIES.associateBy { it.label }

    private val liveInterestByLabel: Map<String, AlgorithmCategorySpec> =
        ALL_LIVE_INTERESTS.associateBy { it.label }

    private var prefs: SharedPreferences? = null
    private val _profile = MutableStateFlow(AlgorithmCardProfile())
    val profile: StateFlow<AlgorithmCardProfile> = _profile.asStateFlow()

    fun ensureInitialized(context: Context) {
        RecommendationProfileStore.ensureInitialized(context)
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        _profile.value = RecommendationProfileStore.activeProfile.value.toLegacyAlgorithmCardProfile()
    }

    internal fun syncFromStudioProfile(studioProfile: RecommendationProfile) {
        _profile.value = studioProfile.toLegacyAlgorithmCardProfile()
    }

    fun save(context: Context, updated: AlgorithmCardProfile) {
        ensureInitialized(context)
        val currentStudio = RecommendationProfileStore.activeProfile.value
        val updatedVideoPlatforms = mapOf(
            "bilibili" to PlatformWeightConfig(
                enabled = updated.enableBiliVideo,
                weight = currentStudio.videoPlatforms["bilibili"]?.weight ?: 80,
            ),
            "acfun" to PlatformWeightConfig(
                enabled = updated.enableAcFunVideo,
                weight = currentStudio.videoPlatforms["acfun"]?.weight ?: 20,
            ),
        )
        val updatedLivePlatforms = LivePlatform.entries.associate { plat ->
            val prevW = currentStudio.livePlatforms[plat.name]?.weight ?: when (plat) {
                LivePlatform.BILIBILI -> 40
                LivePlatform.HUYA -> 30
                LivePlatform.DOUYU -> 20
                LivePlatform.ACFUN -> 10
                else -> 10
            }
            plat.name to PlatformWeightConfig(
                enabled = updated.enabledLivePlatforms.contains(plat.name),
                weight = prevW,
            )
        }
        val nextCatStrengths = updated.selectedVideoCategories.associateWith { cat ->
            (currentStudio.videoCategoryStrengths[cat] ?: 75).coerceAtLeast(1)
        }
        val nextLiveStrengths = updated.selectedLiveInterests.associateWith { cat ->
            (currentStudio.liveInterestStrengths[cat] ?: 75).coerceAtLeast(1)
        }
        RecommendationProfileStore.saveProfile(
            context = context,
            updated = currentStudio.copy(
                isDefaultMode = updated.useDefaultAlgorithm,
                videoPlatforms = updatedVideoPlatforms,
                livePlatforms = updatedLivePlatforms,
                videoCategoryStrengths = nextCatStrengths,
                liveInterestStrengths = nextLiveStrengths,
            ),
            activate = true,
        )
        val finalProfile = RecommendationProfileStore.activeProfile.value.toLegacyAlgorithmCardProfile()
        _profile.value = finalProfile
        prefs?.edit()?.putString(KEY_PROFILE_JSON, toJson(finalProfile))?.apply()
    }

    fun reset(context: Context) {
        RecommendationProfileStore.restorePresetDefaults(context, RecommendationProfile.PRESET_DEFAULT_ID)
        RecommendationProfileStore.selectProfile(context, RecommendationProfile.PRESET_DEFAULT_ID)
    }

    /**
     * Multi-feature category score using [ContentClassifier] (never relies on author nickname or AI tag!).
     * Returns 0..100; 0 means no match against user's selected categories.
     */
    fun scoreVideo(video: BiliVideoItem, profile: AlgorithmCardProfile = _profile.value): Int {
        if (profile.selectedVideoCategories.isEmpty()) return 0
        val cls = ContentClassifier.classifyVideo(video)
        var best = 0.0
        for (label in profile.selectedVideoCategories) {
            val conf = cls.confidenceFor(label)
            if (conf > best) best = conf
        }
        return (best * 100.0).toInt()
    }

    /**
     * Filters & re-ranks a video list against selected categories.
     * In strict mode (default for custom categories), drops zero-score / unrelated items instead of keeping them!
     */
    fun rankVideosByProfile(
        videos: List<BiliVideoItem>,
        profile: AlgorithmCardProfile = _profile.value,
        dropZeroScore: Boolean = !profile.useDefaultAlgorithm,
    ): List<BiliVideoItem> {
        if (profile.selectedVideoCategories.isEmpty() || videos.isEmpty()) return videos
        val scored = videos.mapIndexed { idx, v -> Triple(v, scoreVideo(v, profile), idx) }
        val filtered = if (dropZeroScore) scored.filter { it.second >= 35 } else scored
        return filtered
            .sortedWith(compareByDescending<Triple<BiliVideoItem, Int, Int>> { it.second }.thenBy { it.third })
            .map { it.first }
    }

    /** Picks up to [limit] search queries for the user's selected categories to actively recall matching videos. */
    fun pickRecallQueries(profile: AlgorithmCardProfile = _profile.value, limit: Int = 3): List<Pair<String, String>> {
        if (profile.selectedVideoCategories.isEmpty()) return emptyList()
        return profile.selectedVideoCategories
            .mapNotNull { label -> videoCategoryByLabel[label]?.let { label to it.searchQuery } }
            .shuffled()
            .take(limit)
    }

    /** Re-ranks live rooms so rooms matching the user's selected live interests appear first. */
    fun rankLiveRoomsByProfile(
        rooms: List<LiveRoom>,
        profile: AlgorithmCardProfile = _profile.value,
    ): List<LiveRoom> {
        if (profile.selectedLiveInterests.isEmpty() || rooms.size <= 1) return rooms
        return rooms
            .mapIndexed { idx, room ->
                val haystack = "${room.areaName} ${room.title} ${room.anchorName}".lowercase()
                var score = 0
                for (label in profile.selectedLiveInterests) {
                    val spec = liveInterestByLabel[label] ?: continue
                    for (kw in spec.keywords) {
                        if (haystack.contains(kw.lowercase())) score += 5
                    }
                }
                Triple(room, score, idx)
            }
            .sortedWith(compareByDescending<Triple<LiveRoom, Int, Int>> { it.second }.thenBy { it.third })
            .map { it.first }
    }

    private fun toJson(p: AlgorithmCardProfile): String {
        val obj = JSONObject()
        obj.put("useDefaultAlgorithm", p.useDefaultAlgorithm)
        obj.put("enableBiliVideo", p.enableBiliVideo)
        obj.put("enableAcFunVideo", p.enableAcFunVideo)
        obj.put("selectedVideoCategories", JSONArray(p.selectedVideoCategories.toList()))
        obj.put("enabledLivePlatforms", JSONArray(p.enabledLivePlatforms.toList()))
        obj.put("selectedLiveInterests", JSONArray(p.selectedLiveInterests.toList()))
        obj.put("version", p.version)
        return obj.toString()
    }

    private fun parseJson(raw: String): AlgorithmCardProfile? = runCatching {
        val obj = JSONObject(raw)
        fun readSet(key: String): Set<String> {
            val arr = obj.optJSONArray(key) ?: return emptySet()
            return buildSet {
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i)
                    if (s.isNotBlank()) add(s)
                }
            }
        }
        val liveSet = readSet("enabledLivePlatforms").ifEmpty {
            setOf(
                LivePlatform.BILIBILI.name,
                LivePlatform.HUYA.name,
                LivePlatform.DOUYU.name,
                LivePlatform.ACFUN.name,
                LivePlatform.YOUTUBE.name,
                LivePlatform.TWITCH.name,
            )
        }
        val selectedCats = readSet("selectedVideoCategories")
        AlgorithmCardProfile(
            useDefaultAlgorithm = obj.optBoolean("useDefaultAlgorithm", selectedCats.isEmpty()),
            enableBiliVideo = obj.optBoolean("enableBiliVideo", true),
            enableAcFunVideo = obj.optBoolean("enableAcFunVideo", false),
            selectedVideoCategories = selectedCats,
            enabledLivePlatforms = liveSet,
            selectedLiveInterests = readSet("selectedLiveInterests"),
            version = obj.optLong("version", 0L),
        )
    }.getOrNull()
}
