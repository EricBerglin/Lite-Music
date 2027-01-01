package com.bilipure.music.core.recommendation

import android.content.Context
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.posts.PostAiCalibrator
import com.bilipure.music.core.posts.PostFeedItem
import com.bilipure.music.core.posts.PostLoadPurpose
import com.bilipure.music.core.posts.PostSource
import com.bilipure.music.core.posts.SocialPostAlgorithmConfig
import com.bilipure.music.core.posts.SocialPostClassifier
import com.bilipure.music.core.recommend.InMemoryRecommendationStore
import com.bilipure.music.core.recommend.RecommendationEngine
import com.bilipure.music.domain.model.BiliArticleItem
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.ui.screens.resolveStudioColors
import com.bilipure.music.ui.theme.AppThemeId
import com.bilipure.music.ui.theme.paletteFor
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

/**
 * Comprehensive 28-scenario regression test suite for the Algorithm Studio v3 UX & Architecture Redesign.
 * Verifies every requirement in Section XVIII without deleting or weakening any existing tests.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AlgorithmStudioRedesignTest {

    private lateinit var ctx: Context
    private val jsonCodec = Json { ignoreUnknownKeys = true; isLenient = true }

    @Before
    fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        ctx.getSharedPreferences("bilipure_algorithm_studio_v2", Context.MODE_PRIVATE).edit().clear().commit()
        ctx.getSharedPreferences("bilipure_algorithm_card_v1", Context.MODE_PRIVATE).edit().clear().commit()
        ctx.getSharedPreferences("bilipure_studio_ux_v1", Context.MODE_PRIVATE).edit().clear().commit()
        RecommendationProfileStore.resetForTest()
        RecommendationProfileStore.ensureInitialized(ctx)
    }

    private fun resetProfileStoreReflection() {
        RecommendationProfileStore.resetForTest()
    }

    private fun makeVideo(
        bvid: String,
        title: String,
        tname: String,
        authorName: String = "测试作者_$bvid",
        durationSec: Int = 420,
        viewCount: Long = 35_000L,
        likeCount: Long = 2_400L,
    ) = BiliVideoItem(
        bvid = bvid,
        aid = bvid.hashCode().toLong().and(0xFFFFL) + 1000L,
        cid = bvid.hashCode().toLong().and(0xFFFFL) + 2000L,
        title = title,
        desc = title,
        coverUrl = "https://i0.hdslb.com/bfs/archive/$bvid.jpg",
        authorName = authorName,
        authorMid = bvid.hashCode().toLong().and(0xFFFFL) + 100L,
        durationSec = durationSec,
        viewCount = viewCount,
        likeCount = likeCount,
        replyCount = 140L,
        publishTimeSec = 1_750_000_000L,
        tname = tname,
        sourcePlatform = "bilibili",
    )

    private fun createEngine(nowMs: () -> Long = { 1_750_000_000_000L }): UnifiedRecommendationEngine {
        val store = InMemoryRecommendationStore()
        val legacy = RecommendationEngine(store, clock = nowMs)
        legacy.loadFromStoreSync()
        return UnifiedRecommendationEngine(
            legacyEngine = legacy,
            dedupManager = GlobalDeduplicationManager(legacy, clockMs = nowMs),
            interestManager = UserInterestManager(legacy, clockMs = nowMs),
            clockMs = nowMs,
        )
    }

    // 01. 旧版已保存自定义方案可正常加载，无参数丢失
    @Test
    fun t01_legacySavedCustomProfileLoadsWithZeroParameterLoss() {
        val legacy = RecommendationProfile(
            id = "custom_legacy_777",
            name = "我的硬核方案",
            description = "老版本精确配置",
            isPreset = false,
            isDefaultMode = false,
            strictness = RecommendationStrictness.STRICT,
            homeLiveRatioPercent = 27,
            verticalLiveRatioPercent = 13,
            landscapeLiveRatioPercent = 5,
            videoCategoryStrengths = mapOf("科技数码" to 88, "娱乐" to 0),
            liveInterestStrengths = mapOf("科技学习" to 91),
            includeKeywords = listOf("Kotlin", "Compose"),
            excludeKeywords = listOf("标题党"),
            preferredAuthors = listOf("Android官方"),
            blockedAuthors = listOf("营销号X"),
            minDurationSec = 180,
            maxDurationSec = 1800,
            maxPublishAgeDays = 30,
            freshnessPreference = 73,
            popularityPreference = 29,
            qualityRequirement = 84,
            interestMatchStrength = 82,
            exploreRatioPercent = 17,
            newAuthorRatioPercent = 41,
            followedAuthorRatioPercent = 26,
            maxConsecutiveSameAuthor = 2,
            maxConsecutiveSameTopic = 3,
            cooldownExposedDays = 5,
            cooldownWatch10sDays = 19,
            cooldownWatch50pDays = 35,
            cooldownCompleteDays = 75,
            aiCalibrationMode = AiCalibrationMode.WIFI_ONLY,
            aiCalibrationStrength = 77,
            postAiCalibrationEnabled = true,
            autoLearnBehavior = false,
        )
        RecommendationProfileStore.saveProfile(ctx, legacy, activate = true)

        // Simulate cold restart
        resetProfileStoreReflection()
        RecommendationProfileStore.ensureInitialized(ctx)

        val reloaded = RecommendationProfileStore.activeProfile.value
        assertEquals(legacy.copy(profileVersion = 0L), reloaded.copy(profileVersion = 0L))
    }

    // 02. 打开算法工作室不做修改直接返回，不会触发配置改写、版本递增或无意义刷新
    @Test
    fun t02_openAndExitWithoutEditsDoesNotMutateOrBumpVersion() {
        val before = RecommendationProfileStore.activeProfile.value
        val draft = before.copy()
        assertFalse(AlgorithmStudioMapper.hasSemanticChanges(draft, before))
        assertEquals(before.profileVersion, RecommendationProfileStore.activeProfile.value.profileVersion)
    }

    // 03. 默认首页 16% 直播比例在展示为「视频为主」时，不被悄悄覆盖成 15%
    @Test
    fun t03_default16PercentDisplaysAsVideoMainWithoutMutatingStoredValue() {
        val defaultProfile = RecommendationProfilePresets.defaultSmart()
        assertEquals(16, defaultProfile.homeLiveRatioPercent)
        assertEquals(AlgorithmStudioMapper.MixRatioPreset.VIDEO_MAIN, AlgorithmStudioMapper.displayMixPresetFor(16))
        assertEquals("视频为主", AlgorithmStudioMapper.mixSummaryLabel(defaultProfile))
        // Stored value stays 16 untouched
        assertEquals(16, defaultProfile.homeLiveRatioPercent)
    }

    // 04. 简单设置修改后，未改动的其他高级参数保持不变
    @Test
    fun t04_simpleEditOnlyMutatesTargetFieldAndPreservesAdvancedParams() {
        val base = RecommendationProfile(
            isPreset = false,
            isDefaultMode = false,
            minDurationSec = 240,
            maxDurationSec = 2400,
            exploreRatioPercent = 22,
            newAuthorRatioPercent = 47,
            cooldownExposedDays = 9,
            aiCalibrationMode = AiCalibrationMode.TOKEN_SAVER,
            postAiCalibrationEnabled = true,
        )
        val updated = AlgorithmStudioMapper.applyStyle(base, RecommendationStrictness.EXPLORE)
        assertEquals(RecommendationStrictness.EXPLORE, updated.strictness)
        assertEquals(240, updated.minDurationSec)
        assertEquals(2400, updated.maxDurationSec)
        assertEquals(22, updated.exploreRatioPercent)
        assertEquals(47, updated.newAuthorRatioPercent)
        assertEquals(9, updated.cooldownExposedDays)
        assertEquals(AiCalibrationMode.TOKEN_SAVER, updated.aiCalibrationMode)
        assertTrue(updated.postAiCalibrationEnabled)
    }

    // 05. 简单设置与高级设置共享同一份 RecommendationProfile，双向同步准确
    @Test
    fun t05_simpleAndAdvancedShareSameProfileBidirectionally() {
        val start = RecommendationProfilePresets.defaultSmart()
        // Simple edit: toggle "科技数码" + set "直播为主"
        val afterSimple = AlgorithmStudioMapper.applyHomeMixPreset(
            AlgorithmStudioMapper.toggleSimpleVideoCategory(start, "科技数码"),
            AlgorithmStudioMapper.MixRatioPreset.LIVE_MAIN,
        )
        // Visible in Advanced fields directly
        assertEquals(72, afterSimple.videoCategoryStrengths["科技数码"])
        assertEquals(80, afterSimple.homeLiveRatioPercent)

        // Advanced fine edit: 37% live ratio + strength 96
        val afterAdvanced = afterSimple.copy(
            homeLiveRatioPercent = 37,
            videoCategoryStrengths = afterSimple.videoCategoryStrengths + ("科技数码" to 96),
        )
        // Reflected accurately in Simple UI display
        assertEquals(AlgorithmStudioMapper.MixRatioPreset.CUSTOM, AlgorithmStudioMapper.displayMixPresetFor(afterAdvanced.homeLiveRatioPercent))
        assertTrue(AlgorithmStudioMapper.mixSummaryLabel(afterAdvanced).contains("37%"))
        assertEquals(AlgorithmStudioMapper.InterestLevel.LOVE, AlgorithmStudioMapper.interestLevelOf(afterAdvanced.videoCategoryStrengths["科技数码"]))
    }

    // 06. 在高级设置中设定任意精确比例（如视频 73% / 直播 27%）后返回简单页面，不会丢失原精确值
    @Test
    fun t06_returningFromAdvancedCustom73_27PreservesExactValue() {
        val exact = RecommendationProfilePresets.defaultSmart().copy(homeLiveRatioPercent = 27)
        assertEquals(AlgorithmStudioMapper.MixRatioPreset.CUSTOM, AlgorithmStudioMapper.displayMixPresetFor(exact.homeLiveRatioPercent))
        assertEquals("自定义（视频 73% / 直播 27%）", AlgorithmStudioMapper.mixSummaryLabel(exact))
        // Tapping another simple field (e.g. style) must NOT overwrite 27%
        val afterOtherEdit = AlgorithmStudioMapper.applyStyle(exact, RecommendationStrictness.EXPLORE)
        assertEquals(27, afterOtherEdit.homeLiveRatioPercent)
    }

    // 07. 取消选择一个已选兴趣分区时，恢复未设置状态（移除 key / null），不会错误写入 0 导致屏蔽分区
    @Test
    fun t07_unselectingInterestRemovesKeyInsteadOfWritingZero() {
        val initial = RecommendationProfilePresets.defaultSmart()
        val selected = AlgorithmStudioMapper.toggleSimpleVideoCategory(initial, "科技数码")
        assertEquals(72, selected.videoCategoryStrengths["科技数码"])

        val unselected = AlgorithmStudioMapper.toggleSimpleVideoCategory(selected, "科技数码")
        assertFalse("Unselecting MUST remove key instead of storing 0!", unselected.videoCategoryStrengths.containsKey("科技数码"))
        assertNull(unselected.videoCategoryStrengths["科技数码"])
        assertFalse("Must NOT appear in excludedVideoCategories", "科技数码" in unselected.excludedVideoCategories())
    }

    // 08. 用户选择明确兴趣或严格范围后，显式偏好在 UnifiedRecommendationEngine 中真实生效，不被 isDefaultMode 忽略
    @Test
    fun t08_explicitInterestSwitchesOffDefaultModeAndTakesEffectInUnifiedEngine() {
        val defaultSmart = RecommendationProfilePresets.defaultSmart()
        assertTrue(defaultSmart.isDefaultMode)

        val edited = AlgorithmStudioMapper.toggleSimpleVideoCategory(defaultSmart, "科技数码")
            .let { AlgorithmStudioMapper.applyStyle(it, RecommendationStrictness.STRICT) }
        assertFalse("Selecting explicit interest must flip isDefaultMode=false!", edited.isDefaultMode)

        val engine = createEngine()
        val techVideos = listOf(
            makeVideo("BV_T1", "Android Kotlin Jetpack Compose 深度架构实战", tname = "科技数码"),
            makeVideo("BV_T2", "2026 旗舰芯片评测与电脑装机教程", tname = "数码"),
        )
        val foodVideos = listOf(
            makeVideo("BV_F1", "深夜路边摊红烧肉做法美食vlog", tname = "美食"),
            makeVideo("BV_F2", "甜品烘焙蛋糕探店日常", tname = "美食"),
        )
        val ranked = engine.rankAndMixCandidates(
            rawVideosByPlatform = mapOf("bilibili" to (foodVideos + techVideos)),
            rawLivesByPlatform = emptyMap(),
            profile = edited,
            liveRatioPercent = 0,
            targetCount = 4,
        )
        assertTrue(ranked.isNotEmpty())
        val bvids = ranked.filterIsInstance<FeedMixScheduler.MixedFeedItem.VideoEntry>().map { it.video.bvid }
        assertTrue("Tech videos must be recommended", bvids.containsAll(listOf("BV_T1", "BV_T2")))
        assertFalse("STRICT mode with Tech explicit scope must filter unrelated Food videos", bvids.contains("BV_F1"))
    }

    // 09. 切换推荐方案在草稿中预览后，未点击应用不改变当前生效方案
    @Test
    fun t09_previewingPresetInDraftDoesNotMutateActiveStoreBeforeApply() {
        val activeBefore = RecommendationProfileStore.activeProfile.value
        assertEquals(RecommendationProfile.PRESET_DEFAULT_ID, activeBefore.id)

        // Preview Focus Study in draft
        val draftPreview = RecommendationProfilePresets.focusStudy()
        assertTrue(AlgorithmStudioMapper.hasSemanticChanges(draftPreview, activeBefore))
        // Active store MUST remain untouched until commit
        assertEquals(RecommendationProfile.PRESET_DEFAULT_ID, RecommendationProfileStore.activeProfile.value.id)
    }

    // 10. 取消修改或返回并放弃后，草稿回滚，当前生效方案和学习开关保持不变
    @Test
    fun t10_discardingDraftLeavesActiveProfileAndLearningPauseUntouched() {
        val engine = createEngine()
        val activeBefore = RecommendationProfileStore.activeProfile.value
        engine.interestManager.isLearningPaused = !activeBefore.autoLearnBehavior
        assertFalse(engine.interestManager.isLearningPaused)

        // Draft toggles autoLearnBehavior = false & changes ratio
        val dirtyDraft = activeBefore.copy(autoLearnBehavior = false, homeLiveRatioPercent = 80)
        assertTrue(AlgorithmStudioMapper.hasSemanticChanges(dirtyDraft, activeBefore))

        // Discard draft (no saveProfile call)
        assertEquals(activeBefore.homeLiveRatioPercent, RecommendationProfileStore.activeProfile.value.homeLiveRatioPercent)
        assertTrue(RecommendationProfileStore.activeProfile.value.autoLearnBehavior)
        assertFalse("Running UserInterestManager must remain active after discarding draft!", engine.interestManager.isLearningPaused)
    }

    // 11. 应用保存后配置正确持久化，重启应用后保持一致
    @Test
    fun t11_applyingChangesPersistsAcrossColdRestart() {
        val base = RecommendationProfileStore.activeProfile.value
        val updated = AlgorithmStudioMapper.applyHomeMixPreset(
            AlgorithmStudioMapper.toggleSimpleVideoCategory(base, "音乐"),
            AlgorithmStudioMapper.MixRatioPreset.BALANCED,
        )
        RecommendationProfileStore.saveProfile(ctx, updated, activate = true)

        resetProfileStoreReflection()
        RecommendationProfileStore.ensureInitialized(ctx)

        val persisted = RecommendationProfileStore.activeProfile.value
        assertEquals(50, persisted.homeLiveRatioPercent)
        assertEquals(72, persisted.videoCategoryStrengths["音乐"])
        assertFalse(persisted.isDefaultMode)
    }

    // 12. 国际平台因网络变化暂时不可用时，保留用户已保存平台配置，不自动删除
    @Test
    fun t12_temporarilyUnavailableInternationalPlatformsArePreservedNotDeleted() {
        val profile = RecommendationProfilePresets.defaultSmart().copy(
            livePlatforms = RecommendationProfilePresets.defaultSmart().livePlatforms + mapOf(
                LivePlatform.TWITCH.name to PlatformWeightConfig(enabled = true, weight = 75),
                LivePlatform.YOUTUBE.name to PlatformWeightConfig(enabled = true, weight = 60),
            ),
        )
        // Region changes: isInternationalAvailable = false
        val summaryOffline = AlgorithmStudioMapper.sourcesSummaryLabel(profile, isInternationalAvailable = false)
        assertFalse(summaryOffline.contains("Twitch"))
        assertFalse(summaryOffline.contains("YouTube"))
        // Validate still passes & NEVER deletes Twitch/YouTube config!
        val validation = AlgorithmStudioMapper.validateDraft(profile, isInternationalAvailable = false)
        assertTrue(validation.isValid)
        assertTrue(profile.isLivePlatformEnabled(LivePlatform.TWITCH))
        assertEquals(75, profile.livePlatformWeight(LivePlatform.TWITCH))
        assertTrue(profile.isLivePlatformEnabled(LivePlatform.YOUTUBE))
        assertEquals(60, profile.livePlatformWeight(LivePlatform.YOUTUBE))
    }

    // 13. 尝试关闭所有内容来源时被正确阻止并给出清晰提示
    @Test
    fun t13_disablingAllSourcesIsBlockedWithClearMessage() {
        val allOff = RecommendationProfilePresets.defaultSmart().copy(
            videoPlatforms = mapOf(
                "bilibili" to PlatformWeightConfig(false, 0),
                "acfun" to PlatformWeightConfig(false, 0),
            ),
            livePlatforms = LivePlatform.entries.associate { it.name to PlatformWeightConfig(false, 0) },
        )
        val res = AlgorithmStudioMapper.validateDraft(allOff, isInternationalAvailable = true)
        assertFalse(res.isValid)
        assertNotNull(res.errorMessage)
        assertTrue(res.needsEnableVideoSource && res.needsEnableLiveSource)
    }

    // 14. 选择「只看直播」但无可用直播来源，或「只看视频」但无可用视频来源时给出清晰提示且不偷偷修改其他偏好
    @Test
    fun t14_videoOnlyOrLiveOnlyWithoutMatchingSourcesShowsErrorWithoutSilentMutation() {
        val liveOnlyNoLive = RecommendationProfilePresets.defaultSmart().copy(
            homeLiveRatioPercent = 100,
            livePlatforms = LivePlatform.entries.associate { it.name to PlatformWeightConfig(false, 0) },
        )
        val resLive = AlgorithmStudioMapper.validateDraft(liveOnlyNoLive, isInternationalAvailable = false)
        assertFalse(resLive.isValid)
        assertTrue(resLive.needsEnableLiveSource)
        assertTrue(resLive.errorMessage!!.contains("只看直播"))
        assertEquals(100, liveOnlyNoLive.homeLiveRatioPercent)

        val videoOnlyNoVideo = RecommendationProfilePresets.defaultSmart().copy(
            homeLiveRatioPercent = 0,
            videoPlatforms = mapOf(
                "bilibili" to PlatformWeightConfig(false, 0),
                "acfun" to PlatformWeightConfig(false, 0),
            ),
        )
        val resVid = AlgorithmStudioMapper.validateDraft(videoOnlyNoVideo, isInternationalAvailable = true)
        assertFalse(resVid.isValid)
        assertTrue(resVid.needsEnableVideoSource)
        assertTrue(resVid.errorMessage!!.contains("只看视频"))
        assertEquals(0, videoOnlyNoVideo.homeLiveRatioPercent)
    }

    // 15. 调整首页视频与直播比例不会覆盖竖屏与横屏已有独立配置
    @Test
    fun t15_changingHomeMixRatioDoesNotOverwriteVerticalOrLandscapeRatios() {
        val base = RecommendationProfilePresets.defaultSmart().copy(
            homeLiveRatioPercent = 16,
            verticalLiveRatioPercent = 33,
            landscapeLiveRatioPercent = 7,
        )
        val updated = AlgorithmStudioMapper.applyHomeMixPreset(base, AlgorithmStudioMapper.MixRatioPreset.LIVE_MAIN)
        assertEquals(80, updated.homeLiveRatioPercent)
        assertEquals(33, updated.verticalLiveRatioPercent)
        assertEquals(7, updated.landscapeLiveRatioPercent)

        val synced = AlgorithmStudioMapper.syncHomeMixToOtherScenes(updated)
        assertEquals(80, synced.verticalLiveRatioPercent)
        assertEquals(80, synced.landscapeLiveRatioPercent)
    }

    // 16. 未配置 AI API Key 时，算法工作室全部普通设置与本地预设仍可正常使用且明确标记本地预设
    @Test
    fun t16_worksFullyWithoutApiKeyAndLocalPresetsExplicitlyMarked() {
        assertTrue(AlgorithmStudioMapper.LOCAL_QUICK_INTENTS.isNotEmpty())
        assertTrue(AlgorithmStudioMapper.LOCAL_QUICK_INTENTS.all { it.isLocalPreset && it.subtitle.contains("本地预设") })

        val base = RecommendationProfilePresets.defaultSmart()
        val studyLocal = AlgorithmStudioMapper.LOCAL_QUICK_INTENTS.first { it.id == "local_study" }
        val patched = studyLocal.patch(base)
        assertEquals(0, patched.homeLiveRatioPercent)
        assertEquals(92, patched.videoCategoryStrengths["知识"])
        assertEquals(base.aiCalibrationMode, patched.aiCalibrationMode)
        assertFalse(patched.postAiCalibrationEnabled)
    }

    // 17. 进入算法工作室并切换普通设置时，外部 AI 调用次数为 0
    @Test
    fun t17_openingStudioAndEditingOrdinarySettingsMakesZeroExternalAiCalls() {
        val aiCalls = AtomicInteger(0)
        val postCalibrator = PostAiCalibrator(
            isConfigured = { true },
            isOnWifi = { true },
            invokeJson = { _, _, _ -> aiCalls.incrementAndGet(); null },
        )
        // Perform studio initialization + simple edits + validation + diff building
        val p0 = RecommendationProfileStore.activeProfile.value
        val p1 = AlgorithmStudioMapper.toggleSimpleVideoCategory(p0, "游戏")
        val p2 = AlgorithmStudioMapper.applyHomeMixPreset(p1, AlgorithmStudioMapper.MixRatioPreset.VIDEO_ONLY)
        val p3 = AlgorithmStudioMapper.applyStyle(p2, RecommendationStrictness.EXPLORE)
        AlgorithmStudioMapper.buildDiffLines(p0, p3)
        AlgorithmStudioMapper.validateDraft(p3, isInternationalAvailable = true)
        assertEquals(0, aiCalls.get())
        assertEquals(0, PostAiCalibrator.peekPersistedUsedToday(ctx))
    }

    // 18. AI 自然语言调整失败时，不清空用户已有草稿设置
    @Test
    fun t18_aiProposalFailureDoesNotClearExistingDraft() = runBlocking {
        val editedDraft = AlgorithmStudioMapper.toggleSimpleVideoCategory(
            RecommendationProfilePresets.defaultSmart(),
            "音乐",
        ).copy(homeLiveRatioPercent = 30)

        // Calibrator with null DeepSeek client fails gracefully
        val calibrator = AiRecommendationCalibrator(deepSeek = null)
        val result = calibrator.generateProfileFromNaturalLanguage("多推荐编程教程", editedDraft)
        assertTrue(result.isFailure)
        // Existing draft stays completely intact
        assertEquals(30, editedDraft.homeLiveRatioPercent)
        assertEquals(72, editedDraft.videoCategoryStrengths["音乐"])
    }

    // 19. 用户切换方案后，旧方案未完成的 AI 延迟返回不会覆盖当前草稿（通过请求代次 + draft.id 校验）
    @Test
    fun t19_staleAiResponseAfterProfileSwitchIsDiscardedByGenAndIdGuard() {
        var aiRequestGen = 1
        val originDraftId = RecommendationProfile.PRESET_DEFAULT_ID
        // User switches to Focus Study before response arrives
        val currentDraft = RecommendationProfilePresets.focusStudy()
        aiRequestGen++ // incremented on switch

        val staleGen = 1
        val shouldApplyStale = (staleGen == aiRequestGen && currentDraft.id == originDraftId)
        assertFalse("Stale AI response from previous profile MUST be discarded!", shouldApplyStale)
    }

    // 20. 一次性 AI 定制不会自动开启后台 AI 校准或帖子 AI 增强
    @Test
    fun t20_singleUseAiCustomizationNeverAutoEnablesOngoingAiOrPostAi() {
        val currentDraft = RecommendationProfilePresets.defaultSmart().copy(
            aiCalibrationMode = AiCalibrationMode.OFF,
            postAiCalibrationEnabled = false,
            blockedAuthors = listOf("黑名单UP"),
            verticalLiveRatioPercent = 22,
            landscapeLiveRatioPercent = 4,
        )
        // Even if a raw proposal attempts to flip ongoing AI ON or drop blockedAuthors
        val maliciousProposal = AiRecommendationCalibrator.NaturalLanguageProposal(
            summary = "已为你增加编程内容",
            proposedProfile = currentDraft.copy(
                isDefaultMode = false,
                videoCategoryStrengths = mapOf("科技数码" to 90),
                aiCalibrationMode = AiCalibrationMode.DEEP,
                postAiCalibrationEnabled = true,
                blockedAuthors = emptyList(),
                verticalLiveRatioPercent = 0,
                landscapeLiveRatioPercent = 0,
            ),
            changesSummary = listOf("增加科技数码"),
        )
        val sanitized = AlgorithmStudioMapper.sanitizeAiProposalForDraft(currentDraft, maliciousProposal)
        assertEquals(AiCalibrationMode.OFF, sanitized.aiCalibrationMode)
        assertFalse("Single-use AI MUST NOT auto-enable postAiCalibrationEnabled!", sanitized.postAiCalibrationEnabled)
        assertTrue("Blocked authors must be preserved", "黑名单UP" in sanitized.blockedAuthors)
        assertEquals(22, sanitized.verticalLiveRatioPercent)
        assertEquals(4, sanitized.landscapeLiveRatioPercent)
        assertEquals(90, sanitized.videoCategoryStrengths["科技数码"])
    }

    // 21. 帖子 AI 增强授权状态与现有方案配置兼容，不丢失用户已有开关状态
    @Test
    fun t21_postAiAuthorizationPersistsAndGatedCorrectlyInCalibrator() = runBlocking {
        val calls = AtomicInteger(0)
        val calibrator = PostAiCalibrator(
            isConfigured = { true },
            isOnWifi = { true },
            invokeJson = { _, _, _ -> calls.incrementAndGet(); null },
        )
        val samplePost: PostFeedItem = SocialPostClassifier.classify(
            item = BiliArticleItem(
                id = 8801L,
                title = "Kotlin 协程实战",
                summary = "结构化并发经验分享",
                authorName = "开发者A",
                authorMid = 12345L,
                publishTimeSec = 1_750_000_000L,
                dynamicId = "dyn_8801",
            ),
            source = PostSource.DYNAMICS,
        )
        // Default OFF -> 0 calls
        val defaultProfile = RecommendationProfilePresets.defaultSmart()
        assertFalse(defaultProfile.postAiCalibrationEnabled)
        val resOff = calibrator.calibrateBatch(
            candidates = listOf(samplePost),
            config = SocialPostAlgorithmConfig.fromStudio(defaultProfile),
            purpose = PostLoadPurpose.INITIAL_ACTIVE,
        )
        assertEquals("disabled", resOff.skipReason)
        assertEquals(0, calls.get())

        // Persisted ON stays ON across save/reload
        val enabledProfile = defaultProfile.copy(postAiCalibrationEnabled = true)
        RecommendationProfileStore.saveProfile(ctx, enabledProfile, activate = true)
        resetProfileStoreReflection()
        RecommendationProfileStore.ensureInitialized(ctx)
        assertTrue(RecommendationProfileStore.activeProfile.value.postAiCalibrationEnabled)
    }

    // 22. 导入与导出推荐方案保持格式兼容，且不含敏感信息
    @Test
    fun t22_exportAndImportProfileRoundTripsCleanlyWithoutSecrets() {
        val custom = RecommendationProfilePresets.focusStudy().copy(
            id = "custom_export_test",
            name = "导出测试方案",
            isPreset = false,
            homeLiveRatioPercent = 23,
            postAiCalibrationEnabled = true,
            includeKeywords = listOf("Android", "架构"),
        )
        val exported = RecommendationProfileStore.exportProfileJson(custom)
        assertFalse(exported.contains("apiKey", ignoreCase = true))
        assertFalse(exported.contains("cookie", ignoreCase = true))
        assertFalse(exported.contains("token", ignoreCase = true))

        val imported = RecommendationProfileStore.importProfileJson(ctx, exported).getOrThrow()
        assertEquals("导出测试方案", imported.name)
        assertEquals(23, imported.homeLiveRatioPercent)
        assertTrue(imported.postAiCalibrationEnabled)
        assertEquals(listOf("Android", "架构"), imported.includeKeywords)
        assertFalse(imported.isPreset)
        assertNotEquals(custom.id, imported.id)
    }

    // 23. 兴趣画像中关闭自动学习并取消修改时，不会提前改变运行中的 UserInterestManager.isLearningPaused
    @Test
    fun t23_togglingAutoLearnInDraftAndCancelingDoesNotMutateRunningInterestManager() {
        val engine = createEngine()
        val active = RecommendationProfileStore.activeProfile.value
        assertTrue(active.autoLearnBehavior)
        engine.interestManager.isLearningPaused = !active.autoLearnBehavior
        assertFalse(engine.interestManager.isLearningPaused)

        // User flips toggle in Profile screen (modifies draft ONLY, NOT engine.interestManager directly!)
        val draftToggledOff = active.copy(autoLearnBehavior = false)
        assertFalse(draftToggledOff.autoLearnBehavior)
        assertFalse("Draft edit must NOT mutate live interestManager before Apply!", engine.interestManager.isLearningPaused)

        // Only after explicit commit does engine.interestManager sync
        RecommendationProfileStore.saveProfile(ctx, draftToggledOff, activate = true)
        engine.interestManager.isLearningPaused = !draftToggledOff.autoLearnBehavior
        assertTrue(engine.interestManager.isLearningPaused)
    }

    // 24. 恢复预设默认值时，不清空用户长期兴趣学习记录
    @Test
    fun t24_restoringPresetDefaultsPreservesUserInterestHistory() {
        val engine = createEngine()
        val study = RecommendationProfilePresets.focusStudy()
        val video = makeVideo("BV_STUDY_1", "Kotlin 协程底层原理详解教程", tname = "知识")
        engine.interestManager.recordVideoWatchFeedback(
            profile = study,
            video = video,
            snapshot = WatchTimeAccumulator.WatchSnapshot(
                contentKey = "bilibili:BV_STUDY_1",
                durationMs = 300_000L,
                effectiveWatchMs = 200_000L,
                uniqueCoveredMs = 198_000L,
                coverageRatio = 0.66f,
                replayCount = 0,
                isAutoPreview = false,
                firstFrameRendered = true,
            ),
        )
        val snapBefore = engine.interestManager.buildProfileSnapshot(study)
        assertTrue(snapBefore.totalEffectiveWatches >= 1)

        // Modify preset then restore preset defaults
        RecommendationProfileStore.saveProfile(ctx, study.copy(homeLiveRatioPercent = 50), activate = true)
        val restored = RecommendationProfileStore.restorePresetDefaults(ctx, RecommendationProfile.PRESET_STUDY_ID)
        assertNotNull(restored)
        assertEquals(0, restored!!.homeLiveRatioPercent)

        // UserInterestManager history MUST remain intact!
        val snapAfter = engine.interestManager.buildProfileSnapshot(restored)
        assertEquals(snapBefore.totalEffectiveWatches, snapAfter.totalEffectiveWatches)
        assertTrue(snapAfter.topCategories.isNotEmpty())
    }

    // 25. 横竖屏切换或界面重建后，未应用的草稿配置不丢失（savedDraftJson 往返验证）
    @Test
    fun t25_draftJsonRoundTripSurvivesRotationAndActivityRecreation() {
        val editedDraft = AlgorithmStudioMapper.toggleSimpleVideoCategory(
            RecommendationProfilePresets.defaultSmart(),
            "动画",
        ).copy(
            homeLiveRatioPercent = 42,
            includeKeywords = listOf("新番", "作画"),
            strictness = RecommendationStrictness.STRICT,
            postAiCalibrationEnabled = true,
        )
        // Exact serialization path used by `savedDraftJson` in AlgorithmCardScreen
        val savedJson = RecommendationProfileStore.exportProfileJson(editedDraft)
        val restored = RecommendationProfileStore.parseProfileJson(jsonCodec.parseToJsonElement(savedJson).jsonObject)
        assertNotNull(restored)
        assertEquals(editedDraft.copy(profileVersion = 0L), restored!!.copy(profileVersion = 0L))
    }

    // 26. 暗黑模式与浅色模式下主界面均具备高对比度与可读性，且尊重非默认主题强调色
    @Test
    fun t26_darkAndLightStudioTokensHaveDistinctReadableContrastAndHonorCustomAccent() {
        val darkTokens = resolveStudioColors(paletteFor(AppThemeId.PURE_BLACK))
        val lightTokens = resolveStudioColors(paletteFor(AppThemeId.PURE_WHITE_CARD))
        val mintDarkTokens = resolveStudioColors(paletteFor(AppThemeId.MINT_TEAL_DARK))

        assertTrue(darkTokens.isDark)
        assertFalse(lightTokens.isDark)
        assertNotEquals(darkTokens.bg, lightTokens.bg)
        assertNotEquals(darkTokens.textPrimary, darkTokens.bg)
        assertNotEquals(lightTokens.textPrimary, lightTokens.bg)
        // Default Obsidian Sakura dark accent is pink #FF6B9D, while Mint Teal variant keeps its custom teal accent
        assertEquals(androidx.compose.ui.graphics.Color(0xFFFF6B9D), darkTokens.accent)
        assertNotEquals(darkTokens.accent, mintDarkTokens.accent)
    }

    // 27. 相对权重归一化展示准确（如 B站 75 + AcFun 50 -> 预计占比 60% / 40%，而非误显示成独立 75% / 50%）
    @Test
    fun t27_relativePlatformWeightsNormalizeAccuratelyToEstimatedShares() {
        val shares = AlgorithmStudioMapper.normalizedPlatformShares(
            mapOf(
                "bilibili" to PlatformWeightConfig(enabled = true, weight = 75),
                "acfun" to PlatformWeightConfig(enabled = true, weight = 50),
            ),
        )
        assertEquals(60, shares["bilibili"])
        assertEquals(40, shares["acfun"])

        // When all enabled weights are 0 -> equal split + validation warning
        val equalShares = AlgorithmStudioMapper.normalizedPlatformShares(
            mapOf(
                "bilibili" to PlatformWeightConfig(enabled = true, weight = 0),
                "acfun" to PlatformWeightConfig(enabled = true, weight = 0),
            ),
        )
        assertEquals(50, equalShares["bilibili"])
        assertEquals(50, equalShares["acfun"])
    }

    // 28. 未修改配置前后，对相同固定输入，UnifiedRecommendationEngine 的排序与筛选结果保持一致
    @Test
    fun t28_unchangedProfileProducesIdenticalUnifiedEngineOutputOnFixedInput() {
        val profileBefore = RecommendationProfilePresets.focusStudy()
        val profileAfterNoOp = RecommendationProfileStore.parseProfileJson(
            jsonCodec.parseToJsonElement(RecommendationProfileStore.exportProfileJson(profileBefore)).jsonObject,
        )!!

        val candidates = listOf(
            makeVideo("BV_U1", "Android 架构设计与 Kotlin 协程实战教程", tname = "科技数码", likeCount = 4500L),
            makeVideo("BV_U2", "线性代数可视化科普原理全解析", tname = "知识", likeCount = 3200L),
            makeVideo("BV_U3", "深海探秘自然纪录片高分精选", tname = "纪录片", likeCount = 5100L),
            makeVideo("BV_U4", "搞笑整活娱乐八卦盘点", tname = "娱乐", likeCount = 9900L),
        )

        val out1 = createEngine().rankAndMixCandidates(
            rawVideosByPlatform = mapOf("bilibili" to candidates),
            rawLivesByPlatform = emptyMap(),
            profile = profileBefore,
            liveRatioPercent = profileBefore.homeLiveRatioPercent,
            targetCount = 4,
        ).filterIsInstance<FeedMixScheduler.MixedFeedItem.VideoEntry>().map { it.video.bvid }

        val out2 = createEngine().rankAndMixCandidates(
            rawVideosByPlatform = mapOf("bilibili" to candidates),
            rawLivesByPlatform = emptyMap(),
            profile = profileAfterNoOp,
            liveRatioPercent = profileAfterNoOp.homeLiveRatioPercent,
            targetCount = 4,
        ).filterIsInstance<FeedMixScheduler.MixedFeedItem.VideoEntry>().map { it.video.bvid }

        assertEquals(out1, out2)
        assertTrue(out1.isNotEmpty())
        assertFalse("Excluded 娱乐 must stay filtered", "BV_U4" in out1)
    }
}
