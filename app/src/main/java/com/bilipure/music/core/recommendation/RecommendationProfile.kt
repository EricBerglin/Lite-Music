package com.bilipure.music.core.recommendation

import android.content.Context
import android.content.SharedPreferences
import com.bilipure.music.core.live.LivePlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

enum class RecommendationStrictness(val label: String, val desc: String, val minConfidence: Double) {
    STRICT("严格模式", "仅推荐明确符合所选分区与规则的内容，不允许无关补位", 0.70),
    BALANCED("均衡模式", "围绕兴趣主线，保留少量关联领域探索", 0.50),
    EXPLORE("探索模式", "发现更多新主题与陌生作者，仍严格遵守屏蔽规则", 0.30),
}

enum class AiCalibrationMode(val label: String, val dailyCallBudget: Int, val wifiOnly: Boolean, val batchSize: Int) {
    OFF("关闭 AI", 0, false, 0),
    WIFI_ONLY("仅 Wi-Fi 校准", 40, true, 16),
    TOKEN_SAVER("省 Token", 20, false, 12),
    STANDARD("标准校准", 60, false, 18),
    DEEP("深度校准", 120, false, 24),
}

data class PlatformWeightConfig(
    val enabled: Boolean = true,
    val weight: Int = 50, // 0..100 relative weight
)

/**
 * Rich, user-editable Recommendation Algorithm Profile (Algorithm Studio v2).
 *
 * Distinguishes:
 * - Unset category (key absent from [videoCategoryStrengths]) vs explicit exclusion (value == 0)
 *   vs interest strength (1..100).
 * - Independent per-platform toggles & relative weights (0..100).
 * - Separate video/live mix ratios for Home, Vertical, and Landscape feeds.
 */
data class RecommendationProfile(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val profileVersion: Long = 1L,
    val id: String = PRESET_DEFAULT_ID,
    val name: String = "默认智能推荐",
    val description: String = "端侧行为学习 + 多通道均衡推荐",
    val isPreset: Boolean = true,
    val isDefaultMode: Boolean = true,
    val strictness: RecommendationStrictness = RecommendationStrictness.BALANCED,
    val shareLongTermInterest: Boolean = true,

    // Video platforms: "bilibili", "acfun"
    val videoPlatforms: Map<String, PlatformWeightConfig> = mapOf(
        "bilibili" to PlatformWeightConfig(enabled = true, weight = 80),
        "acfun" to PlatformWeightConfig(enabled = false, weight = 20),
    ),

    // Live platforms keyed by LivePlatform.name
    val livePlatforms: Map<String, PlatformWeightConfig> = mapOf(
        LivePlatform.BILIBILI.name to PlatformWeightConfig(enabled = true, weight = 40),
        LivePlatform.HUYA.name to PlatformWeightConfig(enabled = true, weight = 30),
        LivePlatform.DOUYU.name to PlatformWeightConfig(enabled = true, weight = 20),
        LivePlatform.ACFUN.name to PlatformWeightConfig(enabled = true, weight = 10),
        LivePlatform.YOUTUBE.name to PlatformWeightConfig(enabled = false, weight = 10),
        LivePlatform.TWITCH.name to PlatformWeightConfig(enabled = false, weight = 10),
    ),

    // Live mix ratios (0..100, where 0 = pure video, 100 = pure live)
    val homeLiveRatioPercent: Int = 16,       // replaces hardcoded 1-in-6 (~16.7%)
    val verticalLiveRatioPercent: Int = 10,   // replaces hardcoded 1-in-10 (10%)
    val landscapeLiveRatioPercent: Int = 0,   // pure video by default in landscape

    // Category interest strengths: absent = unset, 0 = explicitly excluded, 1..100 = interest strength
    val videoCategoryStrengths: Map<String, Int> = emptyMap(),
    val liveInterestStrengths: Map<String, Int> = emptyMap(),

    // Fine-grained rules
    val includeKeywords: List<String> = emptyList(),
    val excludeKeywords: List<String> = emptyList(),
    val preferredAuthors: List<String> = emptyList(),
    val blockedAuthors: List<String> = emptyList(),

    // Advanced tuning parameters (all participate directly in ranking/filtering!)
    val minDurationSec: Int = 0,              // 0 = no lower bound
    val maxDurationSec: Int = 0,              // 0 = no upper bound
    val maxPublishAgeDays: Int = 0,           // 0 = unlimited
    val freshnessPreference: Int = 55,        // 0..100
    val popularityPreference: Int = 45,       // 0..100
    val qualityRequirement: Int = 55,         // 0..100
    val interestMatchStrength: Int = 70,      // 0..100
    val exploreRatioPercent: Int = 10,        // 0..50
    val newAuthorRatioPercent: Int = 25,      // 0..100
    val followedAuthorRatioPercent: Int = 15, // 0..100
    val maxConsecutiveSameAuthor: Int = 1,    // 1..5
    val maxConsecutiveSameTopic: Int = 2,     // 1..5
    val cooldownExposedDays: Int = 3,         // 0..30
    val cooldownWatch10sDays: Int = 14,       // 1..60
    val cooldownWatch50pDays: Int = 30,       // 1..90
    val cooldownCompleteDays: Int = 60,       // 1..180
    val aiCalibrationMode: AiCalibrationMode = AiCalibrationMode.STANDARD,
    val aiCalibrationStrength: Int = 60,      // 0..100
    val postAiCalibrationEnabled: Boolean = false, // Explicit opt-in for 2F Posts AI enhancement (default OFF)
    val autoLearnBehavior: Boolean = true,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
        const val PRESET_DEFAULT_ID = "preset_default_smart"
        const val PRESET_DAILY_ID = "preset_my_daily"
        const val PRESET_ACG_ID = "preset_acg_world"
        const val PRESET_STUDY_ID = "preset_focus_study"
        const val PRESET_GAMING_ID = "preset_gaming_esports"
        const val PRESET_NIGHT_ID = "preset_late_night"
        const val PRESET_DOC_ID = "preset_quality_doc"
        const val PRESET_EXPLORE_ID = "preset_fresh_explore"
    }

    fun isVideoPlatformEnabled(platform: String): Boolean =
        videoPlatforms[platform.lowercase()]?.enabled == true

    fun videoPlatformWeight(platform: String): Int =
        videoPlatforms[platform.lowercase()]?.takeIf { it.enabled }?.weight?.coerceIn(0, 100) ?: 0

    fun enabledVideoPlatforms(): List<String> =
        videoPlatforms.entries.filter { it.value.enabled }.map { it.key }

    fun isLivePlatformEnabled(platform: LivePlatform): Boolean =
        livePlatforms[platform.name]?.enabled == true

    fun livePlatformWeight(platform: LivePlatform): Int =
        livePlatforms[platform.name]?.takeIf { it.enabled }?.weight?.coerceIn(0, 100) ?: 0

    fun enabledLivePlatforms(): Set<LivePlatform> =
        livePlatforms.entries.filter { it.value.enabled }.mapNotNull { entry ->
            runCatching { LivePlatform.valueOf(entry.key) }.getOrNull()
        }.toSet()

    fun hasAnyEnabledSource(): Boolean =
        enabledVideoPlatforms().isNotEmpty() || enabledLivePlatforms().isNotEmpty()

    /** Positive (>0) selected video categories. */
    fun positiveVideoCategories(): Map<String, Int> =
        videoCategoryStrengths.filterValues { it > 0 }

    /** Explicitly excluded (==0) video categories. */
    fun excludedVideoCategories(): Set<String> =
        videoCategoryStrengths.filterValues { it == 0 }.keys

    fun positiveLiveInterests(): Map<String, Int> =
        liveInterestStrengths.filterValues { it > 0 }

    fun excludedLiveInterests(): Set<String> =
        liveInterestStrengths.filterValues { it == 0 }.keys

    fun interestSignature(): String {
        val posCats = positiveVideoCategories().entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value}" }
        val excCats = excludedVideoCategories().sorted().joinToString(",")
        val incKw = includeKeywords.map { it.trim().lowercase() }.sorted().joinToString(",")
        val excKw = excludeKeywords.map { it.trim().lowercase() }.sorted().joinToString(",")
        return "$id|$strictness|$posCats|$excCats|$incKw|$excKw"
    }

    fun toLegacyAlgorithmCardProfile(): AlgorithmCardProfile = AlgorithmCardProfile(
        useDefaultAlgorithm = isDefaultMode,
        enableBiliVideo = isVideoPlatformEnabled("bilibili"),
        enableAcFunVideo = isVideoPlatformEnabled("acfun"),
        selectedVideoCategories = positiveVideoCategories().keys,
        enabledLivePlatforms = enabledLivePlatforms().map { it.name }.toSet(),
        selectedLiveInterests = positiveLiveInterests().keys,
        version = profileVersion,
    )

    fun toExportJson(): JsonObject = buildJsonObject {
        put("schemaVersion", schemaVersion)
        put("profileVersion", profileVersion)
        put("id", id)
        put("name", name)
        put("description", description)
        put("isPreset", isPreset)
        put("isDefaultMode", isDefaultMode)
        put("strictness", strictness.name)
        put("shareLongTermInterest", shareLongTermInterest)
        put("videoPlatforms", buildJsonObject {
            videoPlatforms.forEach { (k, v) ->
                put(k, buildJsonObject {
                    put("enabled", v.enabled)
                    put("weight", v.weight)
                })
            }
        })
        put("livePlatforms", buildJsonObject {
            livePlatforms.forEach { (k, v) ->
                put(k, buildJsonObject {
                    put("enabled", v.enabled)
                    put("weight", v.weight)
                })
            }
        })
        put("homeLiveRatioPercent", homeLiveRatioPercent)
        put("verticalLiveRatioPercent", verticalLiveRatioPercent)
        put("landscapeLiveRatioPercent", landscapeLiveRatioPercent)
        put("videoCategoryStrengths", buildJsonObject {
            videoCategoryStrengths.forEach { (k, v) -> put(k, v) }
        })
        put("liveInterestStrengths", buildJsonObject {
            liveInterestStrengths.forEach { (k, v) -> put(k, v) }
        })
        put("includeKeywords", buildJsonArray { includeKeywords.forEach { add(JsonPrimitive(it)) } })
        put("excludeKeywords", buildJsonArray { excludeKeywords.forEach { add(JsonPrimitive(it)) } })
        put("preferredAuthors", buildJsonArray { preferredAuthors.forEach { add(JsonPrimitive(it)) } })
        put("blockedAuthors", buildJsonArray { blockedAuthors.forEach { add(JsonPrimitive(it)) } })
        put("minDurationSec", minDurationSec)
        put("maxDurationSec", maxDurationSec)
        put("maxPublishAgeDays", maxPublishAgeDays)
        put("freshnessPreference", freshnessPreference)
        put("popularityPreference", popularityPreference)
        put("qualityRequirement", qualityRequirement)
        put("interestMatchStrength", interestMatchStrength)
        put("exploreRatioPercent", exploreRatioPercent)
        put("newAuthorRatioPercent", newAuthorRatioPercent)
        put("followedAuthorRatioPercent", followedAuthorRatioPercent)
        put("maxConsecutiveSameAuthor", maxConsecutiveSameAuthor)
        put("maxConsecutiveSameTopic", maxConsecutiveSameTopic)
        put("cooldownExposedDays", cooldownExposedDays)
        put("cooldownWatch10sDays", cooldownWatch10sDays)
        put("cooldownWatch50pDays", cooldownWatch50pDays)
        put("cooldownCompleteDays", cooldownCompleteDays)
        put("aiCalibrationMode", aiCalibrationMode.name)
        put("aiCalibrationStrength", aiCalibrationStrength)
        put("postAiCalibrationEnabled", postAiCalibrationEnabled)
        put("autoLearnBehavior", autoLearnBehavior)
    }
}

object RecommendationProfilePresets {

    fun allPresets(): List<RecommendationProfile> = listOf(
        defaultSmart(),
        myDaily(),
        acgWorld(),
        focusStudy(),
        gamingEsports(),
        lateNight(),
        qualityDoc(),
        freshExplore(),
    )

    fun presetById(id: String): RecommendationProfile? = allPresets().firstOrNull { it.id == id }

    fun defaultSmart() = RecommendationProfile(
        id = RecommendationProfile.PRESET_DEFAULT_ID,
        name = "默认智能推荐",
        description = "端侧行为学习 + 多通道均衡发现",
        isPreset = true,
        isDefaultMode = true,
        strictness = RecommendationStrictness.BALANCED,
        homeLiveRatioPercent = 16,
        verticalLiveRatioPercent = 10,
        landscapeLiveRatioPercent = 0,
    )

    fun myDaily() = RecommendationProfile(
        id = RecommendationProfile.PRESET_DAILY_ID,
        name = "我的日常",
        description = "轻松生活、美食、vlog 与精选科技娱乐",
        isPreset = true,
        isDefaultMode = false,
        strictness = RecommendationStrictness.BALANCED,
        homeLiveRatioPercent = 15,
        videoCategoryStrengths = mapOf(
            "vlog" to 80,
            "美食" to 80,
            "科技数码" to 70,
            "音乐" to 70,
            "动物" to 65,
            "娱乐" to 55,
        ),
        liveInterestStrengths = mapOf("音乐电台" to 75, "户外美食" to 70, "娱乐聊天" to 50),
    )

    fun acgWorld() = RecommendationProfile(
        id = RecommendationProfile.PRESET_ACG_ID,
        name = "二次元世界",
        description = "番剧、动画、国创、宅舞、鬼畜与虚拟主播",
        isPreset = true,
        isDefaultMode = false,
        strictness = RecommendationStrictness.STRICT,
        videoPlatforms = mapOf(
            "bilibili" to PlatformWeightConfig(true, 75),
            "acfun" to PlatformWeightConfig(true, 25),
        ),
        homeLiveRatioPercent = 15,
        videoCategoryStrengths = mapOf(
            "番剧" to 95,
            "动画" to 95,
            "国创" to 85,
            "舞蹈" to 75,
            "鬼畜" to 75,
            "音乐" to 80,
            "游戏" to 65,
        ),
        liveInterestStrengths = mapOf("虚拟主播" to 95, "舞蹈才艺" to 70, "音乐电台" to 65),
        includeKeywords = listOf("二次元", "新番", "初音未来", "MAD"),
    )

    fun focusStudy() = RecommendationProfile(
        id = RecommendationProfile.PRESET_STUDY_ID,
        name = "专注学习",
        description = "科技数码、知识科普、编程与硬核长视频，屏蔽娱乐八卦",
        isPreset = true,
        isDefaultMode = false,
        strictness = RecommendationStrictness.STRICT,
        homeLiveRatioPercent = 0,
        verticalLiveRatioPercent = 0,
        videoCategoryStrengths = mapOf(
            "知识" to 95,
            "科技数码" to 95,
            "纪录片" to 80,
            "娱乐" to 0,
            "鬼畜" to 0,
            "小剧场" to 0,
        ),
        liveInterestStrengths = mapOf("科技学习" to 90),
        includeKeywords = listOf("教程", "原理", "科普", "编程", "英语", "AI"),
        excludeKeywords = listOf("带货", "八卦", "营销", "整活"),
        minDurationSec = 180,
        qualityRequirement = 80,
        exploreRatioPercent = 5,
    )

    fun gamingEsports() = RecommendationProfile(
        id = RecommendationProfile.PRESET_GAMING_ID,
        name = "游戏电竞",
        description = "游戏攻略实况 + 虎牙/斗鱼/B站电竞直播高比例混排",
        isPreset = true,
        isDefaultMode = false,
        strictness = RecommendationStrictness.STRICT,
        homeLiveRatioPercent = 30,
        verticalLiveRatioPercent = 20,
        videoCategoryStrengths = mapOf("游戏" to 100, "科技数码" to 55, "鬼畜" to 45),
        liveInterestStrengths = mapOf("游戏电竞" to 100),
        livePlatforms = mapOf(
            LivePlatform.HUYA.name to PlatformWeightConfig(true, 35),
            LivePlatform.DOUYU.name to PlatformWeightConfig(true, 35),
            LivePlatform.BILIBILI.name to PlatformWeightConfig(true, 25),
            LivePlatform.ACFUN.name to PlatformWeightConfig(true, 5),
            LivePlatform.YOUTUBE.name to PlatformWeightConfig(false, 0),
            LivePlatform.TWITCH.name to PlatformWeightConfig(false, 0),
        ),
    )

    fun lateNight() = RecommendationProfile(
        id = RecommendationProfile.PRESET_NIGHT_ID,
        name = "深夜陪伴",
        description = "音乐电台、治愈萌宠、柔和 vlog 与深夜直播陪伴",
        isPreset = true,
        isDefaultMode = false,
        strictness = RecommendationStrictness.BALANCED,
        homeLiveRatioPercent = 25,
        videoCategoryStrengths = mapOf(
            "音乐" to 90,
            "vlog" to 80,
            "美食" to 75,
            "动物" to 80,
            "纪录片" to 70,
            "鬼畜" to 0,
        ),
        liveInterestStrengths = mapOf("音乐电台" to 95, "娱乐聊天" to 75, "虚拟主播" to 65),
        excludeKeywords = listOf("惊悚", "恐怖", "吵架"),
    )

    fun qualityDoc() = RecommendationProfile(
        id = RecommendationProfile.PRESET_DOC_ID,
        name = "优质纪录片",
        description = "高分纪录片、深度人文、影视解析与中长视频精选",
        isPreset = true,
        isDefaultMode = false,
        strictness = RecommendationStrictness.STRICT,
        homeLiveRatioPercent = 0,
        videoCategoryStrengths = mapOf(
            "纪录片" to 100,
            "知识" to 85,
            "电影" to 75,
            "影视" to 65,
        ),
        minDurationSec = 300,
        qualityRequirement = 85,
        freshnessPreference = 30,
    )

    fun freshExplore() = RecommendationProfile(
        id = RecommendationProfile.PRESET_EXPLORE_ID,
        name = "新鲜探索",
        description = "高新鲜度、高探索比例、发现陌生优质作者",
        isPreset = true,
        isDefaultMode = false,
        strictness = RecommendationStrictness.EXPLORE,
        homeLiveRatioPercent = 15,
        freshnessPreference = 85,
        exploreRatioPercent = 35,
        newAuthorRatioPercent = 65,
        maxPublishAgeDays = 14,
    )
}

/**
 * Multi-profile persisted store for 「算法工作室」.
 * Migrates seamlessly from legacy `bilipure_algorithm_card_v1` without losing user selections.
 */
object RecommendationProfileStore {

    private const val PREFS_NAME = "bilipure_algorithm_studio_v2"
    private const val KEY_STATE_JSON = "studio_state_json"

    private var prefs: SharedPreferences? = null

    private val _profiles = MutableStateFlow<List<RecommendationProfile>>(RecommendationProfilePresets.allPresets())
    val profiles: StateFlow<List<RecommendationProfile>> = _profiles.asStateFlow()

    private val _activeProfileId = MutableStateFlow(RecommendationProfile.PRESET_DEFAULT_ID)
    val activeProfileId: StateFlow<String> = _activeProfileId.asStateFlow()

    private val _activeProfile = MutableStateFlow(RecommendationProfilePresets.defaultSmart())
    val activeProfile: StateFlow<RecommendationProfile> = _activeProfile.asStateFlow()

    // Single-step undo buffer per profile
    private val undoSnapshots = HashMap<String, RecommendationProfile>()
    private var appContext: Context? = null
    internal var onLocalConfigMutated: ((Context, String) -> Unit)? = null

    fun ensureInitialized(context: Context) {
        if (prefs != null) return
        val appCtx = context.applicationContext
        appContext = appCtx
        val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        val raw = sp.getString(KEY_STATE_JSON, null)
        if (!raw.isNullOrBlank()) {
            loadStateJson(raw)
        } else {
            migrateFromLegacyStore(appCtx)
        }
        syncLegacyFacade()
    }

    internal fun resetForTest() {
        prefs = null
        undoSnapshots.clear()
        val defaults = RecommendationProfilePresets.allPresets()
        _profiles.value = defaults
        _activeProfileId.value = RecommendationProfile.PRESET_DEFAULT_ID
        _activeProfile.value = defaults.first()
    }

    private val jsonCodec = Json { ignoreUnknownKeys = true; isLenient = true; prettyPrint = true }

    private fun migrateFromLegacyStore(context: Context) {
        val presets = RecommendationProfilePresets.allPresets().toMutableList()
        val legacySp = context.getSharedPreferences("bilipure_algorithm_card_v1", Context.MODE_PRIVATE)
        val legacyRaw = legacySp.getString("profile_json", null)
        var targetActiveId = RecommendationProfile.PRESET_DEFAULT_ID
        if (!legacyRaw.isNullOrBlank()) {
            runCatching {
                val obj = jsonCodec.parseToJsonElement(legacyRaw).jsonObject
                val useDefault = obj.boolOr("useDefaultAlgorithm", true)
                val enableBili = obj.boolOr("enableBiliVideo", true)
                val enableAcFun = obj.boolOr("enableAcFunVideo", false)
                val selectedCats = readStringList(obj["selectedVideoCategories"] as? JsonArray)
                val enabledLives = readStringList(obj["enabledLivePlatforms"] as? JsonArray).toSet()
                val selectedLives = readStringList(obj["selectedLiveInterests"] as? JsonArray)

                val liveMap = LivePlatform.entries.associate { plat ->
                    val enabled = if (enabledLives.isEmpty()) true else plat.name in enabledLives
                    val w = when (plat) {
                        LivePlatform.BILIBILI -> 40
                        LivePlatform.HUYA -> 30
                        LivePlatform.DOUYU -> 20
                        LivePlatform.ACFUN -> 10
                        else -> 10
                    }
                    plat.name to PlatformWeightConfig(enabled = enabled, weight = w)
                }
                val videoMap = mapOf(
                    "bilibili" to PlatformWeightConfig(enabled = enableBili, weight = if (enableAcFun) 75 else 100),
                    "acfun" to PlatformWeightConfig(enabled = enableAcFun, weight = if (enableBili) 25 else 100),
                )
                val catStrengths = selectedCats.associateWith { 75 }
                val liveStrengths = selectedLives.associateWith { 75 }

                if (useDefault && selectedCats.isEmpty()) {
                    presets[0] = presets[0].copy(
                        videoPlatforms = videoMap,
                        livePlatforms = liveMap,
                        liveInterestStrengths = liveStrengths,
                        profileVersion = System.currentTimeMillis(),
                    )
                } else {
                    val migrated = RecommendationProfile(
                        id = "migrated_custom",
                        name = "我的自定义方案",
                        description = "从旧版算法推荐卡片自动迁移",
                        isPreset = false,
                        isDefaultMode = useDefault,
                        strictness = RecommendationStrictness.STRICT,
                        videoPlatforms = videoMap,
                        livePlatforms = liveMap,
                        videoCategoryStrengths = catStrengths,
                        liveInterestStrengths = liveStrengths,
                        profileVersion = System.currentTimeMillis(),
                    )
                    presets.add(1, migrated)
                    targetActiveId = migrated.id
                }
            }
        }
        _profiles.value = presets
        _activeProfileId.value = targetActiveId
        _activeProfile.value = presets.firstOrNull { it.id == targetActiveId } ?: presets.first()
        persist(triggerCloudSync = false)
    }

    fun selectProfile(context: Context, profileId: String) {
        ensureInitialized(context)
        val found = _profiles.value.firstOrNull { it.id == profileId } ?: return
        _activeProfileId.value = found.id
        _activeProfile.value = found
        persist()
        syncLegacyFacade()
    }

    fun saveProfile(context: Context, updated: RecommendationProfile, activate: Boolean = true) {
        ensureInitialized(context)
        val currentList = _profiles.value.toMutableList()
        val idx = currentList.indexOfFirst { it.id == updated.id }
        if (idx >= 0) {
            undoSnapshots[updated.id] = currentList[idx]
        }
        val stamped = updated.copy(
            schemaVersion = RecommendationProfile.CURRENT_SCHEMA_VERSION,
            profileVersion = System.currentTimeMillis(),
        )
        if (idx >= 0) {
            currentList[idx] = stamped
        } else {
            currentList.add(stamped)
        }
        _profiles.value = currentList
        if (activate || _activeProfileId.value == stamped.id) {
            _activeProfileId.value = stamped.id
            _activeProfile.value = stamped
        }
        persist()
        syncLegacyFacade()
    }

    fun createProfile(context: Context, name: String, base: RecommendationProfile? = null): RecommendationProfile {
        ensureInitialized(context)
        val template = base ?: RecommendationProfilePresets.defaultSmart()
        val created = template.copy(
            id = "custom_${System.currentTimeMillis()}",
            name = name.trim().ifBlank { "自定义方案 ${_profiles.value.size + 1}" },
            isPreset = false,
            isDefaultMode = false,
            profileVersion = System.currentTimeMillis(),
        )
        saveProfile(context, created, activate = true)
        return created
    }

    fun duplicateProfile(context: Context, sourceId: String): RecommendationProfile? {
        ensureInitialized(context)
        val src = _profiles.value.firstOrNull { it.id == sourceId } ?: return null
        return createProfile(context, "${src.name} (副本)", src)
    }

    fun deleteCustomProfile(context: Context, profileId: String): Boolean {
        ensureInitialized(context)
        val target = _profiles.value.firstOrNull { it.id == profileId } ?: return false
        if (target.isPreset) return false
        val nextList = _profiles.value.filterNot { it.id == profileId }
        _profiles.value = nextList
        if (_activeProfileId.value == profileId) {
            val fallback = nextList.firstOrNull() ?: RecommendationProfilePresets.defaultSmart()
            _activeProfileId.value = fallback.id
            _activeProfile.value = fallback
        }
        persist()
        syncLegacyFacade()
        return true
    }

    fun restorePresetDefaults(context: Context, profileId: String): RecommendationProfile? {
        ensureInitialized(context)
        val defaultPreset = RecommendationProfilePresets.presetById(profileId) ?: return null
        saveProfile(context, defaultPreset, activate = (_activeProfileId.value == profileId))
        return _activeProfile.value
    }

    fun canUndo(profileId: String): Boolean = undoSnapshots.containsKey(profileId)

    fun undoLastChange(context: Context, profileId: String): RecommendationProfile? {
        ensureInitialized(context)
        val prev = undoSnapshots.remove(profileId) ?: return null
        val stamped = prev.copy(profileVersion = System.currentTimeMillis())
        val list = _profiles.value.toMutableList()
        val idx = list.indexOfFirst { it.id == profileId }
        if (idx >= 0) list[idx] = stamped else list.add(stamped)
        _profiles.value = list
        if (_activeProfileId.value == profileId) {
            _activeProfile.value = stamped
        }
        persist()
        syncLegacyFacade()
        return stamped
    }

    /** Export single profile as clean JSON (strictly excludes API keys, cookies, tokens, history). */
    fun exportProfileJson(profile: RecommendationProfile): String =
        jsonCodec.encodeToString(JsonObject.serializer(), profile.toExportJson())

    /** Import single profile from JSON string; assigns safe custom ID if colliding with preset. */
    fun importProfileJson(context: Context, rawJson: String): Result<RecommendationProfile> = runCatching {
        ensureInitialized(context)
        val obj = jsonCodec.parseToJsonElement(rawJson.trim()).jsonObject
        val parsed = parseProfileJson(obj)
            ?: throw IllegalArgumentException("JSON 格式无效，无法解析推荐方案")
        val imported = parsed.copy(
            id = "imported_${System.currentTimeMillis()}",
            isPreset = false,
            profileVersion = System.currentTimeMillis(),
        )
        saveProfile(context, imported, activate = true)
        imported
    }

    /** Export entire Algorithm Studio state (active profile + all platform/zone/keyword configs) for MikuMiku cloud sync. */
    fun exportCloudStateJson(context: Context): String {
        ensureInitialized(context)
        val root = buildJsonObject {
            put("schemaVersion", RecommendationProfile.CURRENT_SCHEMA_VERSION)
            put("activeProfileId", _activeProfileId.value)
            put("profiles", buildJsonArray {
                _profiles.value.forEach { add(it.toExportJson()) }
            })
        }
        return root.toString()
    }

    /** Restore entire Algorithm Studio state from MikuMiku cloud sync JSON and persist locally. Returns restored profile count. */
    fun importCloudStateJson(context: Context, rawJson: String): Int {
        ensureInitialized(context)
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return 0
        val root = jsonCodec.parseToJsonElement(trimmed).jsonObject
        val arr = root["profiles"] as? JsonArray ?: return 0
        val loaded = ArrayList<RecommendationProfile>()
        for (el in arr) {
            val obj = el as? JsonObject ?: continue
            parseProfileJson(obj)?.let { loaded.add(it) }
        }
        if (loaded.isEmpty()) return 0
        val existingIds = loaded.map { it.id }.toSet()
        RecommendationProfilePresets.allPresets().forEach { preset ->
            if (preset.id !in existingIds) loaded.add(preset)
        }
        val activeId = root.strOr("activeProfileId", loaded.first().id)
        _profiles.value = loaded
        _activeProfileId.value = activeId
        _activeProfile.value = loaded.firstOrNull { it.id == activeId } ?: loaded.first()
        persist(triggerCloudSync = false)
        syncLegacyFacade()
        return loaded.size
    }

    private fun syncLegacyFacade() {
        AlgorithmCardStore.syncFromStudioProfile(_activeProfile.value)
    }

    private fun persist(triggerCloudSync: Boolean = true) {
        val sp = prefs ?: return
        val root = buildJsonObject {
            put("schemaVersion", RecommendationProfile.CURRENT_SCHEMA_VERSION)
            put("activeProfileId", _activeProfileId.value)
            put("profiles", buildJsonArray {
                _profiles.value.forEach { add(it.toExportJson()) }
            })
        }
        val encoded = root.toString()
        sp.edit().putString(KEY_STATE_JSON, encoded).apply()
        if (triggerCloudSync) {
            appContext?.let { ctx -> onLocalConfigMutated?.invoke(ctx, encoded) }
        }
    }

    private fun loadStateJson(raw: String) {
        runCatching {
            val root = jsonCodec.parseToJsonElement(raw).jsonObject
            val arr = root["profiles"] as? JsonArray ?: return
            val loaded = ArrayList<RecommendationProfile>()
            for (el in arr) {
                val obj = el as? JsonObject ?: continue
                parseProfileJson(obj)?.let { loaded.add(it) }
            }
            if (loaded.isEmpty()) return
            val existingIds = loaded.map { it.id }.toSet()
            RecommendationProfilePresets.allPresets().forEach { preset ->
                if (preset.id !in existingIds) loaded.add(preset)
            }
            val activeId = root.strOr("activeProfileId", loaded.first().id)
            _profiles.value = loaded
            _activeProfileId.value = activeId
            _activeProfile.value = loaded.firstOrNull { it.id == activeId } ?: loaded.first()
        }
    }

    internal fun parseProfileJson(obj: JsonObject): RecommendationProfile? = runCatching {
        val id = obj.strOr("id", "").ifBlank { "custom_${System.currentTimeMillis()}" }
        val name = obj.strOr("name", "").ifBlank { "未命名方案" }
        val strictness = runCatching {
            RecommendationStrictness.valueOf(obj.strOr("strictness", RecommendationStrictness.BALANCED.name))
        }.getOrDefault(RecommendationStrictness.BALANCED)
        val aiMode = runCatching {
            AiCalibrationMode.valueOf(obj.strOr("aiCalibrationMode", AiCalibrationMode.STANDARD.name))
        }.getOrDefault(AiCalibrationMode.STANDARD)

        fun readPlatformMap(key: String, defaults: Map<String, PlatformWeightConfig>): Map<String, PlatformWeightConfig> {
            val pObj = obj[key] as? JsonObject ?: return defaults
            val out = LinkedHashMap<String, PlatformWeightConfig>()
            pObj.forEach { (k, el) ->
                val item = el as? JsonObject ?: return@forEach
                out[k] = PlatformWeightConfig(
                    enabled = item.boolOr("enabled", true),
                    weight = item.intOr("weight", 50).coerceIn(0, 100),
                )
            }
            return out.ifEmpty { defaults }
        }

        fun readStrengthMap(key: String): Map<String, Int> {
            val sObj = obj[key] as? JsonObject ?: return emptyMap()
            val out = LinkedHashMap<String, Int>()
            sObj.forEach { (k, el) ->
                val v = (el as? JsonPrimitive)?.intOrNull ?: 0
                out[k] = v.coerceIn(0, 100)
            }
            return out
        }

        val defaults = RecommendationProfile()
        RecommendationProfile(
            schemaVersion = obj.intOr("schemaVersion", RecommendationProfile.CURRENT_SCHEMA_VERSION),
            profileVersion = obj.longOr("profileVersion", 1L),
            id = id,
            name = name,
            description = obj.strOr("description", ""),
            isPreset = obj.boolOr("isPreset", false),
            isDefaultMode = obj.boolOr("isDefaultMode", false),
            strictness = strictness,
            shareLongTermInterest = obj.boolOr("shareLongTermInterest", true),
            videoPlatforms = readPlatformMap("videoPlatforms", defaults.videoPlatforms),
            livePlatforms = readPlatformMap("livePlatforms", defaults.livePlatforms),
            homeLiveRatioPercent = obj.intOr("homeLiveRatioPercent", 16).coerceIn(0, 100),
            verticalLiveRatioPercent = obj.intOr("verticalLiveRatioPercent", 10).coerceIn(0, 100),
            landscapeLiveRatioPercent = obj.intOr("landscapeLiveRatioPercent", 0).coerceIn(0, 100),
            videoCategoryStrengths = readStrengthMap("videoCategoryStrengths"),
            liveInterestStrengths = readStrengthMap("liveInterestStrengths"),
            includeKeywords = readStringList(obj["includeKeywords"] as? JsonArray),
            excludeKeywords = readStringList(obj["excludeKeywords"] as? JsonArray),
            preferredAuthors = readStringList(obj["preferredAuthors"] as? JsonArray),
            blockedAuthors = readStringList(obj["blockedAuthors"] as? JsonArray),
            minDurationSec = obj.intOr("minDurationSec", 0).coerceAtLeast(0),
            maxDurationSec = obj.intOr("maxDurationSec", 0).coerceAtLeast(0),
            maxPublishAgeDays = obj.intOr("maxPublishAgeDays", 0).coerceAtLeast(0),
            freshnessPreference = obj.intOr("freshnessPreference", 55).coerceIn(0, 100),
            popularityPreference = obj.intOr("popularityPreference", 45).coerceIn(0, 100),
            qualityRequirement = obj.intOr("qualityRequirement", 55).coerceIn(0, 100),
            interestMatchStrength = obj.intOr("interestMatchStrength", 70).coerceIn(0, 100),
            exploreRatioPercent = obj.intOr("exploreRatioPercent", 10).coerceIn(0, 50),
            newAuthorRatioPercent = obj.intOr("newAuthorRatioPercent", 25).coerceIn(0, 100),
            followedAuthorRatioPercent = obj.intOr("followedAuthorRatioPercent", 15).coerceIn(0, 100),
            maxConsecutiveSameAuthor = obj.intOr("maxConsecutiveSameAuthor", 1).coerceIn(1, 5),
            maxConsecutiveSameTopic = obj.intOr("maxConsecutiveSameTopic", 2).coerceIn(1, 5),
            cooldownExposedDays = obj.intOr("cooldownExposedDays", 3).coerceIn(0, 30),
            cooldownWatch10sDays = obj.intOr("cooldownWatch10sDays", 14).coerceIn(1, 60),
            cooldownWatch50pDays = obj.intOr("cooldownWatch50pDays", 30).coerceIn(1, 90),
            cooldownCompleteDays = obj.intOr("cooldownCompleteDays", 60).coerceIn(1, 180),
            aiCalibrationMode = aiMode,
            aiCalibrationStrength = obj.intOr("aiCalibrationStrength", 60).coerceIn(0, 100),
            postAiCalibrationEnabled = obj.boolOr("postAiCalibrationEnabled", false),
            autoLearnBehavior = obj.boolOr("autoLearnBehavior", true),
        )
    }.getOrNull()

    private fun readStringList(arr: JsonArray?): List<String> {
        if (arr == null) return emptyList()
        return arr.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotBlank() } }
    }

    private fun JsonObject.strOr(key: String, def: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull ?: def

    private fun JsonObject.boolOr(key: String, def: Boolean): Boolean =
        (this[key] as? JsonPrimitive)?.booleanOrNull ?: def

    private fun JsonObject.intOr(key: String, def: Int): Int =
        (this[key] as? JsonPrimitive)?.intOrNull ?: def

    private fun JsonObject.longOr(key: String, def: Long): Long =
        (this[key] as? JsonPrimitive)?.longOrNull ?: def
}
