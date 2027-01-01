package com.bilipure.music.core.recommendation

import android.content.Context
import com.bilipure.music.core.live.LivePlatform
import kotlin.math.abs

/**
 * Pure, deterministic state & bidirectional mapping layer for the redesigned 3-tier 「算法工作室」
 * (Level 1 Simple Settings <-> Level 2 AI Natural Language <-> Level 3 Advanced Customization).
 *
 * Guarantees:
 * - Single source of truth: every tier edits the exact same [RecommendationProfile] schema.
 * - Never mutates active engine state or persists until explicit [commitDraft].
 * - Never overwrites precise values (e.g. default 16% home live ratio stays 16% even when shown as "视频为主").
 * - Never deletes temporarily unavailable platform preferences when network region changes.
 * - Unselecting an interest removes the key (`null`), NEVER writing `0` (explicit block)!
 * - Explicitly choosing interests / keywords / STRICT automatically clears `isDefaultMode = false`
 *   so [UnifiedRecommendationEngine] applies `wExplicit` instead of silently ignoring them.
 * - Single-use AI customization NEVER auto-enables background AI calibration or Post AI enhancement.
 */
object AlgorithmStudioMapper {

    enum class MixRatioPreset(
        val id: String,
        val label: String,
        val subtitle: String,
        val targetHomeLivePercent: Int?, // null = custom
    ) {
        VIDEO_ONLY("video_only", "只看视频", "首页专注视频，不混入直播", 0),
        VIDEO_MAIN("video_main", "视频为主", "以视频为主，偶尔穿插优质直播", 15),
        BALANCED("balanced", "视频直播各半", "视频与直播均衡出现", 50),
        LIVE_MAIN("live_main", "直播为主", "以直播推荐为主，少量视频补充", 80),
        LIVE_ONLY("live_only", "只看直播", "首页专注直播，不混入视频", 100),
        CUSTOM("custom", "自定义比例", "按你设置的精确比例分配", null),
    }

    enum class InterestLevel(val label: String, val strengthValue: Int?) {
        UNSET("未设置", null),
        LIKE("喜欢", 72),
        LOVE("非常喜欢", 95),
        BLOCKED("明确屏蔽", 0),
    }

    enum class PlatformTier(val label: String, val targetWeight: Int) {
        LESS("少推荐", 20),
        NORMAL("正常", 50),
        MORE("多推荐", 75),
        PRIORITY("优先推荐", 95),
    }

    data class LocalIntentPreset(
        val id: String,
        val label: String,
        val subtitle: String,
        val isLocalPreset: Boolean = true,
        val patch: (RecommendationProfile) -> RecommendationProfile,
        val humanChanges: List<String>,
    )

    data class ValidationResult(
        val isValid: Boolean,
        val errorMessage: String? = null,
        val warningMessage: String? = null,
        val needsEnableVideoSource: Boolean = false,
        val needsEnableLiveSource: Boolean = false,
    )

    data class ProfileDiffLine(
        val direction: String, // "↑", "↓", "✓", "•"
        val humanText: String,
        val technicalDetail: String,
    )

    /**
     * Quick home-screen interest chips mapped strictly to real [AlgorithmCardStore.ALL_VIDEO_CATEGORIES] labels.
     */
    val HOME_CORE_VIDEO_CATEGORIES: List<String> = listOf(
        "科技数码",
        "动画",
        "游戏",
        "音乐",
        "知识",
        "vlog",
        "影视",
    )

    /**
     * Clean, concise labels for home interest chips while keeping underlying real category keys intact.
     */
    fun shortCategoryDisplayName(realKey: String): String = when (realKey) {
        "科技数码" -> "科技"
        "动画" -> "动漫"
        "知识" -> "知识"
        "vlog" -> "生活"
        else -> realKey
    }

    /**
     * Ordered home interest chips prioritizing user's active positive categories (snapshot once on screen entry
     * so chips NEVER jump around mid-tap!).
     */
    fun initialHomeInterestOrder(profile: RecommendationProfile): List<String> {
        val pos = profile.positiveVideoCategories().entries
            .sortedByDescending { it.value }
            .map { it.key }
            .filter { k -> AlgorithmCardStore.ALL_VIDEO_CATEGORIES.any { it.label == k } }
        return (pos + HOME_CORE_VIDEO_CATEGORIES).distinct().take(7)
    }

    /**
     * Maps any [RecommendationProfile.homeLiveRatioPercent] to a readable preset label WITHOUT mutating
     * the stored value (e.g., default 16% displays as "视频为主", while 16 remains untouched in storage!).
     */
    fun displayMixPresetFor(homeLivePercent: Int): MixRatioPreset = when (homeLivePercent) {
        0 -> MixRatioPreset.VIDEO_ONLY
        in 10..20 -> MixRatioPreset.VIDEO_MAIN
        in 45..55 -> MixRatioPreset.BALANCED
        in 75..85 -> MixRatioPreset.LIVE_MAIN
        100 -> MixRatioPreset.LIVE_ONLY
        else -> MixRatioPreset.CUSTOM
    }

    fun mixSummaryLabel(profile: RecommendationProfile): String {
        val preset = displayMixPresetFor(profile.homeLiveRatioPercent)
        return when (preset) {
            MixRatioPreset.CUSTOM -> "自定义（视频 ${100 - profile.homeLiveRatioPercent}% / 直播 ${profile.homeLiveRatioPercent}%）"
            else -> preset.label
        }
    }

    /**
     * Applies a user-selected [MixRatioPreset] ONLY to `homeLiveRatioPercent` —
     * NEVER overwrites `verticalLiveRatioPercent` or `landscapeLiveRatioPercent` unless user explicitly syncs!
     */
    fun applyHomeMixPreset(profile: RecommendationProfile, preset: MixRatioPreset): RecommendationProfile {
        val target = preset.targetHomeLivePercent ?: return profile
        return profile.copy(homeLiveRatioPercent = target.coerceIn(0, 100))
    }

    fun syncHomeMixToOtherScenes(profile: RecommendationProfile): RecommendationProfile =
        profile.copy(
            verticalLiveRatioPercent = profile.homeLiveRatioPercent,
            landscapeLiveRatioPercent = profile.homeLiveRatioPercent,
        )

    fun interestLevelOf(strength: Int?): InterestLevel = when {
        strength == null -> InterestLevel.UNSET
        strength == 0 -> InterestLevel.BLOCKED
        strength >= 85 -> InterestLevel.LOVE
        else -> InterestLevel.LIKE
    }

    /**
     * Toggles a video category on the Simple Home screen:
     * - Unset or Blocked -> LIKE (72) and ensures `isDefaultMode = false` so the engine honors it!
     * - Positive (> 0) -> REMOVES the key (`null` / UNSET), NEVER writing `0` (explicit block)!
     */
    fun toggleSimpleVideoCategory(profile: RecommendationProfile, category: String): RecommendationProfile {
        val next = profile.videoCategoryStrengths.toMutableMap()
        val cur = next[category]
        if (cur != null && cur > 0) {
            next.remove(category)
        } else {
            next[category] = InterestLevel.LIKE.strengthValue!!
        }
        return ensureExplicitEngineWhenNeeded(profile.copy(videoCategoryStrengths = next))
    }

    fun setVideoCategoryLevel(
        profile: RecommendationProfile,
        category: String,
        level: InterestLevel,
    ): RecommendationProfile {
        val next = profile.videoCategoryStrengths.toMutableMap()
        val target = level.strengthValue
        if (target == null) next.remove(category) else next[category] = target
        return ensureExplicitEngineWhenNeeded(profile.copy(videoCategoryStrengths = next))
    }

    fun setLiveInterestLevel(
        profile: RecommendationProfile,
        interest: String,
        level: InterestLevel,
    ): RecommendationProfile {
        val next = profile.liveInterestStrengths.toMutableMap()
        val target = level.strengthValue
        if (target == null) next.remove(interest) else next[interest] = target
        return ensureExplicitEngineWhenNeeded(profile.copy(liveInterestStrengths = next))
    }

    /**
     * Ensures that once the user has explicit positive interests, include keywords, preferred authors,
     * or STRICT strictness, `isDefaultMode` switches to `false` so [UnifiedRecommendationEngine]
     * actually applies `wExplicit` instead of silently ignoring them!
     */
    fun ensureExplicitEngineWhenNeeded(profile: RecommendationProfile): RecommendationProfile {
        if (!profile.isDefaultMode) return profile
        val hasExplicit = profile.positiveVideoCategories().isNotEmpty() ||
            profile.positiveLiveInterests().isNotEmpty() ||
            profile.includeKeywords.isNotEmpty() ||
            profile.preferredAuthors.isNotEmpty() ||
            profile.strictness == RecommendationStrictness.STRICT
        return if (hasExplicit) profile.copy(isDefaultMode = false) else profile
    }

    fun styleDisplayName(strictness: RecommendationStrictness): String = when (strictness) {
        RecommendationStrictness.STRICT -> "精准推荐"
        RecommendationStrictness.BALANCED -> "均衡推荐"
        RecommendationStrictness.EXPLORE -> "自由探索"
    }

    fun styleDescription(strictness: RecommendationStrictness): String = when (strictness) {
        RecommendationStrictness.STRICT -> "多推荐你已经明确喜欢的内容"
        RecommendationStrictness.BALANCED -> "以你的兴趣为主，偶尔发现新内容"
        RecommendationStrictness.EXPLORE -> "发现更多新领域和没看过的作者"
    }

    /**
     * Changes ONLY `strictness` (preserving user's fine-tuned exploration/new-author/interest sliders!).
     * If switching to STRICT while in default mode with interests, ensures explicit mode activates.
     */
    fun applyStyle(profile: RecommendationProfile, strictness: RecommendationStrictness): RecommendationProfile =
        ensureExplicitEngineWhenNeeded(profile.copy(strictness = strictness))

    fun platformTierOf(weight: Int): PlatformTier = when {
        weight <= 30 -> PlatformTier.LESS
        weight <= 62 -> PlatformTier.NORMAL
        weight <= 85 -> PlatformTier.MORE
        else -> PlatformTier.PRIORITY
    }

    /**
     * Normalizes relative weights of enabled platforms in a group into readable estimated share percentages (0..100).
     * Never mislabels raw relative weights (e.g., Bilibili=75, AcFun=50) as independent percentages!
     */
    fun normalizedPlatformShares(platforms: Map<String, PlatformWeightConfig>): Map<String, Int> {
        val enabled = platforms.filterValues { it.enabled }
        if (enabled.isEmpty()) return emptyMap()
        val sum = enabled.values.sumOf { it.weight.coerceAtLeast(0) }
        if (sum <= 0) {
            val equal = 100 / enabled.size
            return enabled.keys.associateWith { equal }
        }
        return enabled.mapValues { (_, cfg) ->
            ((cfg.weight.coerceAtLeast(0) * 100.0) / sum).toInt().coerceIn(0, 100)
        }
    }

    /**
     * Concise human summary for 「内容来源」 row on Studio Home, respecting region availability
     * without ever deleting saved unavailable international platforms.
     */
    fun sourcesSummaryLabel(profile: RecommendationProfile, isInternationalAvailable: Boolean): String {
        val names = buildList {
            if (profile.isVideoPlatformEnabled("bilibili") || profile.isLivePlatformEnabled(LivePlatform.BILIBILI)) add("B站")
            if (profile.isVideoPlatformEnabled("acfun") || profile.isLivePlatformEnabled(LivePlatform.ACFUN)) add("A站")
            if (profile.isLivePlatformEnabled(LivePlatform.HUYA)) add("虎牙")
            if (profile.isLivePlatformEnabled(LivePlatform.DOUYU)) add("斗鱼")
            if (isInternationalAvailable && profile.isLivePlatformEnabled(LivePlatform.YOUTUBE)) add("YouTube")
            if (isInternationalAvailable && profile.isLivePlatformEnabled(LivePlatform.TWITCH)) add("Twitch")
        }
        return when {
            names.isEmpty() -> "未启用来源"
            names.size <= 3 -> names.joinToString("、")
            else -> "${names.take(2).joinToString("、")}等 ${names.size} 个"
        }
    }

    /**
     * Validates a draft before committing:
     * - Blocks all-sources-disabled invalid states.
     * - Detects video-only with 0 video sources or live-only with 0 available live sources.
     * - Detects all enabled platform weights == 0.
     * - NEVER silently mutates user preferences to fix errors; returns clear actionable messages.
     */
    fun validateDraft(
        draft: RecommendationProfile,
        isInternationalAvailable: Boolean,
    ): ValidationResult {
        val enabledVideos = draft.enabledVideoPlatforms()
        val availableEnabledLives = draft.enabledLivePlatforms().filter { plat ->
            isInternationalAvailable || (plat != LivePlatform.YOUTUBE && plat != LivePlatform.TWITCH)
        }
        if (enabledVideos.isEmpty() && availableEnabledLives.isEmpty()) {
            return ValidationResult(
                isValid = false,
                errorMessage = "请至少开启一个可用的视频或直播内容来源",
                needsEnableVideoSource = true,
                needsEnableLiveSource = true,
            )
        }
        if (draft.homeLiveRatioPercent == 0 && enabledVideos.isEmpty()) {
            return ValidationResult(
                isValid = false,
                errorMessage = "当前设为「只看视频」，但还没有开启任何视频来源（如 B站 / AcFun）",
                needsEnableVideoSource = true,
            )
        }
        if (draft.homeLiveRatioPercent == 100 && availableEnabledLives.isEmpty()) {
            return ValidationResult(
                isValid = false,
                errorMessage = "当前设为「只看直播」，但目前没有可用的直播来源",
                needsEnableLiveSource = true,
            )
        }
        val videoWeightSum = enabledVideos.sumOf { draft.videoPlatformWeight(it) }
        val liveWeightSum = availableEnabledLives.sumOf { draft.livePlatformWeight(it) }
        val warning = when {
            enabledVideos.isNotEmpty() && videoWeightSum == 0 ->
                "已开启的视频来源权重均为 0，将自动按等权分配推荐"
            availableEnabledLives.isNotEmpty() && liveWeightSum == 0 ->
                "已开启的直播来源权重均为 0，将自动按等权分配推荐"
            else -> null
        }
        return ValidationResult(isValid = true, warningMessage = warning)
    }

    /**
     * Checks semantic equality between two profiles (ignoring volatile `profileVersion` timestamp),
     * powering accurate `isDirty` tracking so simply opening and backing out never writes or refreshes!
     */
    fun hasSemanticChanges(a: RecommendationProfile, b: RecommendationProfile): Boolean =
        a.copy(profileVersion = 0L) != b.copy(profileVersion = 0L)

    /**
     * Builds human-readable + technical diff lines between [before] and [after]
     * (used by AI suggestion preview, preset preview, and 「查看详细变化」).
     */
    fun buildDiffLines(before: RecommendationProfile, after: RecommendationProfile): List<ProfileDiffLine> {
        val out = ArrayList<ProfileDiffLine>()
        val allVideoKeys = (before.videoCategoryStrengths.keys + after.videoCategoryStrengths.keys).distinct()
        val addedPos = allVideoKeys.filter { (after.videoCategoryStrengths[it] ?: -1) > 0 && (before.videoCategoryStrengths[it] ?: -1) <= 0 }
        val addedBlock = allVideoKeys.filter { after.videoCategoryStrengths[it] == 0 && before.videoCategoryStrengths[it] != 0 }
        val boosted = allVideoKeys.filter {
            val b = before.videoCategoryStrengths[it] ?: 0
            val a = after.videoCategoryStrengths[it] ?: 0
            b > 0 && a > b + 5
        }
        val lowered = allVideoKeys.filter {
            val b = before.videoCategoryStrengths[it] ?: 0
            val a = after.videoCategoryStrengths[it] ?: -1
            b > 0 && a in 1 until (b - 5)
        }
        if (addedPos.isNotEmpty() || boosted.isNotEmpty()) {
            val labels = (addedPos + boosted).distinct().take(4).joinToString("、")
            out += ProfileDiffLine("↑", "增加 $labels 内容", "videoCategoryStrengths +${(addedPos + boosted).distinct().size}")
        }
        if (addedBlock.isNotEmpty() || lowered.isNotEmpty()) {
            val labels = (addedBlock + lowered).distinct().take(4).joinToString("、")
            out += ProfileDiffLine("↓", "减少 $labels 内容", "videoCategoryStrengths -${(addedBlock + lowered).distinct().size}")
        }
        if (before.homeLiveRatioPercent != after.homeLiveRatioPercent) {
            val dir = if (after.homeLiveRatioPercent > before.homeLiveRatioPercent) "↑" else "↓"
            val verb = if (after.homeLiveRatioPercent > before.homeLiveRatioPercent) "提高" else "减少"
            out += ProfileDiffLine(
                dir,
                "${verb}首页直播比例（${displayMixPresetFor(after.homeLiveRatioPercent).label}）",
                "homeLiveRatioPercent: ${before.homeLiveRatioPercent}% → ${after.homeLiveRatioPercent}%",
            )
        }
        if (before.strictness != after.strictness) {
            out += ProfileDiffLine(
                "•",
                "推荐风格调整为「${styleDisplayName(after.strictness)}」",
                "strictness: ${before.strictness.name} → ${after.strictness.name}",
            )
        }
        val newInc = after.includeKeywords - before.includeKeywords.toSet()
        if (newInc.isNotEmpty()) {
            out += ProfileDiffLine("↑", "优先关注关键词：${newInc.take(4).joinToString("、")}", "includeKeywords +${newInc.size}")
        }
        val newExc = after.excludeKeywords - before.excludeKeywords.toSet()
        if (newExc.isNotEmpty()) {
            out += ProfileDiffLine("↓", "过滤关键词：${newExc.take(4).joinToString("、")}", "excludeKeywords +${newExc.size}")
        }
        if (before.qualityRequirement != after.qualityRequirement && abs(after.qualityRequirement - before.qualityRequirement) >= 10) {
            val dir = if (after.qualityRequirement > before.qualityRequirement) "↑" else "↓"
            out += ProfileDiffLine(
                dir,
                if (after.qualityRequirement > before.qualityRequirement) "提高高质量内容要求" else "放宽内容质量门槛",
                "qualityRequirement: ${before.qualityRequirement} → ${after.qualityRequirement}",
            )
        }
        if (before.exploreRatioPercent != after.exploreRatioPercent) {
            val dir = if (after.exploreRatioPercent > before.exploreRatioPercent) "↑" else "↓"
            out += ProfileDiffLine(
                dir,
                if (after.exploreRatioPercent > before.exploreRatioPercent) "增加新内容探索比例" else "收紧探索，更聚焦核心兴趣",
                "exploreRatioPercent: ${before.exploreRatioPercent}% → ${after.exploreRatioPercent}%",
            )
        }
        if (before.blockedAuthors.isNotEmpty() && after.blockedAuthors.containsAll(before.blockedAuthors)) {
            out += ProfileDiffLine("✓", "保留你已屏蔽的 ${before.blockedAuthors.size} 位作者", "blockedAuthors preserved")
        }
        return out
    }

    /**
     * Ensures a single-use AI natural-language proposal NEVER silently flips on ongoing background
     * AI calibration (`aiCalibrationMode`) or Post AI enhancement (`postAiCalibrationEnabled`)!
     */
    fun sanitizeAiProposalForDraft(
        currentDraft: RecommendationProfile,
        proposal: AiRecommendationCalibrator.NaturalLanguageProposal,
    ): RecommendationProfile = proposal.proposedProfile.copy(
        id = currentDraft.id,
        isPreset = currentDraft.isPreset,
        // Preserve user's explicit ongoing AI & Post AI authorization strictly!
        aiCalibrationMode = currentDraft.aiCalibrationMode,
        aiCalibrationStrength = currentDraft.aiCalibrationStrength,
        postAiCalibrationEnabled = currentDraft.postAiCalibrationEnabled,
        // Preserve user's existing blocked authors and scene-specific ratios untouched
        blockedAuthors = (currentDraft.blockedAuthors + proposal.proposedProfile.blockedAuthors).distinct(),
        verticalLiveRatioPercent = currentDraft.verticalLiveRatioPercent,
        landscapeLiveRatioPercent = currentDraft.landscapeLiveRatioPercent,
    )

    /**
     * Explicitly labeled LOCAL quick-intent presets (never disguised as AI results!).
     * Users without an API key can use them cleanly; users WITH an API key can either apply
     * local quick presets or type any natural-language request to invoke real AI.
     */
    val LOCAL_QUICK_INTENTS: List<LocalIntentPreset> = listOf(
        LocalIntentPreset(
            id = "local_study",
            label = "学习充电",
            subtitle = "本地预设 · 科技、知识、编程与纪录片为主",
            patch = { base ->
                base.copy(
                    isDefaultMode = false,
                    strictness = RecommendationStrictness.BALANCED,
                    homeLiveRatioPercent = 0,
                    videoCategoryStrengths = base.videoCategoryStrengths + mapOf(
                        "知识" to 92,
                        "科技数码" to 92,
                        "纪录片" to 78,
                        "娱乐" to 0,
                    ),
                    qualityRequirement = maxOf(base.qualityRequirement, 75),
                )
            },
            humanChanges = listOf(
                "增加科技数码、知识科普与纪录片内容",
                "首页暂时关闭直播推荐，专注学习",
                "减少娱乐干扰并提高内容质量要求",
            ),
        ),
        LocalIntentPreset(
            id = "local_relax",
            label = "娱乐放松",
            subtitle = "本地预设 · 生活、美食、音乐、动物与轻松日常",
            patch = { base ->
                base.copy(
                    isDefaultMode = false,
                    strictness = RecommendationStrictness.BALANCED,
                    homeLiveRatioPercent = 15,
                    videoCategoryStrengths = base.videoCategoryStrengths + mapOf(
                        "vlog" to 82,
                        "美食" to 82,
                        "音乐" to 78,
                        "动物" to 76,
                        "娱乐" to 72,
                    ),
                )
            },
            humanChanges = listOf(
                "增加生活 vlog、美食、音乐与萌宠内容",
                "保持以视频为主，少量穿插轻松直播",
            ),
        ),
        LocalIntentPreset(
            id = "local_live",
            label = "看看直播",
            subtitle = "本地预设 · 提高首页直播比重",
            patch = { base ->
                base.copy(
                    isDefaultMode = false,
                    homeLiveRatioPercent = 80,
                )
            },
            humanChanges = listOf(
                "首页调整为「直播为主」（视频 20% / 直播 80%）",
                "保留你现有的竖屏、横屏设置与屏蔽规则",
            ),
        ),
        LocalIntentPreset(
            id = "local_explore",
            label = "发现新内容",
            subtitle = "本地预设 · 自由探索更多新领域与新作者",
            patch = { base ->
                base.copy(
                    strictness = RecommendationStrictness.EXPLORE,
                    exploreRatioPercent = maxOf(base.exploreRatioPercent, 30),
                    newAuthorRatioPercent = maxOf(base.newAuthorRatioPercent, 55),
                    freshnessPreference = maxOf(base.freshnessPreference, 75),
                )
            },
            humanChanges = listOf(
                "推荐风格切换为「自由探索」",
                "提高新内容探索与陌生优质作者比例",
            ),
        ),
    )

    /**
     * Generates a plain-language summary of the user's real learned interest profile for the Studio Home card.
     * NEVER fabricates data when history is sparse.
     */
    fun interestHeadlineSummary(snapshot: UserInterestManager.InterestProfileSnapshot?): String {
        val top = snapshot?.topCategories
            ?.filter { it.second > 0.25 }
            ?.take(3)
            ?.map { shortCategoryDisplayName(it.first) }
            .orEmpty()
        return if (top.isEmpty()) {
            "多看一些内容后，这里会逐渐了解你的喜好。"
        } else {
            "最近你更喜欢${top.joinToString("、")}"
        }
    }

    /**
     * First-time onboarding persistence helper (only shown once if user has never visited Studio
     * AND still has default untouched config).
     */
    private const val ONBOARDING_PREFS = "bilipure_studio_ux_v1"
    private const val KEY_SEEN_GUIDE = "seen_first_guide"

    fun shouldShowFirstTimeGuide(context: Context, activeProfile: RecommendationProfile, allProfiles: List<RecommendationProfile>): Boolean {
        val sp = context.applicationContext.getSharedPreferences(ONBOARDING_PREFS, Context.MODE_PRIVATE)
        if (sp.getBoolean(KEY_SEEN_GUIDE, false)) return false
        val hasCustomHistory = !activeProfile.isDefaultMode ||
            activeProfile.videoCategoryStrengths.isNotEmpty() ||
            activeProfile.liveInterestStrengths.isNotEmpty() ||
            activeProfile.includeKeywords.isNotEmpty() ||
            allProfiles.any { !it.isPreset }
        if (hasCustomHistory) {
            sp.edit().putBoolean(KEY_SEEN_GUIDE, true).apply()
            return false
        }
        return true
    }

    fun markFirstTimeGuideDismissed(context: Context) {
        context.applicationContext.getSharedPreferences(ONBOARDING_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SEEN_GUIDE, true)
            .apply()
    }
}
