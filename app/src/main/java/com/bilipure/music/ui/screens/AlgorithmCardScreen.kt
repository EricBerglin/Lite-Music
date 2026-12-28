package com.bilipure.music.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Nightlife
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.bilipure.music.R
import com.bilipure.music.core.ai.BiliAiMusicService
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.player.PlaybackPreloadCoordinator
import com.bilipure.music.core.recommendation.AiCalibrationMode
import com.bilipure.music.core.recommendation.AiRecommendationCalibrator
import com.bilipure.music.core.recommendation.AlgorithmCardStore
import com.bilipure.music.core.recommendation.PlatformWeightConfig
import com.bilipure.music.core.recommendation.RecommendationProfile
import com.bilipure.music.core.recommendation.RecommendationProfileStore
import com.bilipure.music.core.recommendation.RecommendationStrictness
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// Stitch Dark-Purple Algorithm Studio Design Tokens
private val StudioBg = Color(0xFF060608)
private val StudioCardBg = Color(0xFF111116)
private val StudioCardElevated = Color(0xFF171720)
private val StudioPillBg = Color(0xFF1A1A23)
private val StudioBorderSubtle = Color(0x1EFFFFFF)
private val StudioBorderPurple = Color(0x45A855F7)
private val StudioPurpleFill = Color(0xFF8B5CF6)
private val StudioPurpleBright = Color(0xFFA855F7)
private val StudioPurpleLight = Color(0xFFD8B4FE)
private val StudioPurpleSoftBg = Color(0x248B5CF6)
private val StudioTextPrimary = Color(0xFFF5F5F7)
private val StudioTextSecondary = Color(0xFFA8A8B3)
private val StudioTextMuted = Color(0xFF7B7B86)
private val StudioDanger = Color(0xFFF87171)
private val StudioDangerBg = Color(0x26EF4444)

/**
 * 「算法工作室」(Algorithm Studio) — 4-Page Stitch Obsidian-Black & Electric-Purple Redesign.
 *
 * 4 Focused Pages (swipeable via HorizontalPager + top pill segmented control):
 * - Page 0 (`方案`): Profile carousel, quick AI NL prompt bar, Video/Live mix ratio + per-scene expander, per-platform weights
 * - Page 1 (`分区`): Video/Live segmented toggle, strictness selector, 24 custom lit/dim animated category icons, on-demand strength tuner, keyword/author rules modal
 * - Page 2 (`AI调教`): Natural-language algorithm editor, live diff preview card, AI calibration intensity & bias analyzer, 3 collapsible advanced parameter accordions
 * - Page 3 (`画像`): Transparent local interest profile (30d / 3d / session), actual vs target mix distribution, privacy & reset controls, quiet developer diagnostics dialog
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlgorithmCardScreen(
    isInternationalAvailable: Boolean,
    aiMusicService: BiliAiMusicService? = null,
    onBack: () -> Unit,
) {
    val outerPalette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        RecommendationProfileStore.ensureInitialized(context)
        AlgorithmCardStore.ensureInitialized(context)
    }

    val allProfiles by RecommendationProfileStore.profiles.collectAsState()
    val storedProfile by RecommendationProfileStore.activeProfile.collectAsState()

    // Editable draft bound to active profile
    var draft by remember(storedProfile.id, storedProfile.profileVersion) { mutableStateOf(storedProfile) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 4 })

    // Page 1 state
    var quickAiText by remember { mutableStateOf("") }
    var showSceneRatios by remember { mutableStateOf(false) }

    // Page 2 state
    var categoryTabIndex by remember { mutableIntStateOf(0) } // 0=视频分区, 1=直播兴趣
    var focusedVideoCategory by remember(draft.id) {
        mutableStateOf(
            draft.videoCategoryStrengths.entries
                .filter { it.value > 0 }
                .maxByOrNull { it.value }?.key
                ?: "科技数码",
        )
    }
    var focusedLiveInterest by remember(draft.id) {
        mutableStateOf(
            draft.liveInterestStrengths.entries
                .filter { it.value > 0 }
                .maxByOrNull { it.value }?.key
                ?: AlgorithmCardStore.ALL_LIVE_INTERESTS.first().label,
        )
    }

    // Page 3 state
    var nlInputText by remember { mutableStateOf("") }
    var isRunningNl by remember { mutableStateOf(false) }
    var nlProposal by remember { mutableStateOf<AiRecommendationCalibrator.NaturalLanguageProposal?>(null) }
    var isRunningBias by remember { mutableStateOf(false) }
    var biasReport by remember { mutableStateOf<AiRecommendationCalibrator.BiasAnalysisReport?>(null) }
    var expandedAccordion by remember { mutableIntStateOf(-1) } // -1=none, 0=duration/age, 1=diversity/cooldown, 2=learning

    // Page 4 state
    var profileTierTab by remember { mutableIntStateOf(0) } // 0=30d, 1=3d, 2=session
    var profileRefreshTick by remember { mutableIntStateOf(0) }

    // Modals & Overflow Menu state
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showNewProfileDialog by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonText by remember { mutableStateOf("") }
    var showRulesDialog by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }
    var showResetProfileConfirm by remember { mutableStateOf(false) }

    // Lock status & nav bar icons to light on obsidian screen
    val hostActivity = remember(context) {
        var c = context
        while (c is ContextWrapper) {
            if (c is Activity) break
            c = c.baseContext
        }
        c as? Activity
    }
    LaunchedEffect(hostActivity) {
        val win = hostActivity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(win, win.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
    }
    DisposableEffect(hostActivity, outerPalette.isDark) {
        onDispose {
            hostActivity?.window?.let { win ->
                val controller = WindowCompat.getInsetsController(win, win.decorView)
                controller.isAppearanceLightStatusBars = !outerPalette.isDark
                controller.isAppearanceLightNavigationBars = !outerPalette.isDark
            }
        }
    }

    val availableLivePlatforms = remember(isInternationalAvailable) {
        buildList {
            add(LivePlatform.BILIBILI to "B站")
            add(LivePlatform.HUYA to "虎牙")
            add(LivePlatform.DOUYU to "斗鱼")
            add(LivePlatform.ACFUN to "AcFun")
            if (isInternationalAvailable) {
                add(LivePlatform.YOUTUBE to "YouTube")
                add(LivePlatform.TWITCH to "Twitch")
            }
        }
    }
    val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val isAiReady = remember(aiMusicService) {
        aiMusicService?.aiRecommendationCalibrator?.isConfigured() == true
    }

    fun triggerAiNlGeneration(prompt: String) {
        val clean = prompt.trim()
        if (clean.isBlank()) {
            Toast.makeText(context, "请先输入你想看的内容描述", Toast.LENGTH_SHORT).show()
            return
        }
        val svc = aiMusicService
        if (svc == null) {
            Toast.makeText(context, "AI 服务未初始化", Toast.LENGTH_SHORT).show()
            return
        }
        if (isRunningNl) return
        isRunningNl = true
        scope.launch {
            val res = svc.aiRecommendationCalibrator.generateProfileFromNaturalLanguage(clean, draft)
            isRunningNl = false
            res.onSuccess {
                nlProposal = it
            }.onFailure {
                Toast.makeText(context, it.message ?: "生成方案失败，请检查 AI API Key 设置", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBg),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // 1. Minimalist Top Bar (Back | 算法工作室 | Overflow Menu)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .pressableScale(0.92f)
                        .clip(CircleShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBack()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = StudioTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Text(
                    text = "算法工作室",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = StudioTextPrimary,
                    letterSpacing = 0.5.sp,
                )

                Box {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .pressableScale(0.92f)
                            .clip(CircleShape)
                            .clickable { showOverflowMenu = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "方案管理",
                            tint = StudioTextPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        containerColor = Color(0xFF181822),
                    ) {
                        DropdownMenuItem(
                            text = { Text("新建方案", color = StudioTextPrimary, fontSize = 14.sp) },
                            onClick = {
                                showOverflowMenu = false
                                newProfileName = ""
                                showNewProfileDialog = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("复制当前方案", color = StudioTextPrimary, fontSize = 14.sp) },
                            onClick = {
                                showOverflowMenu = false
                                RecommendationProfileStore.duplicateProfile(context, draft.id)
                                Toast.makeText(context, "已复制为新方案", Toast.LENGTH_SHORT).show()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "撤销上次修改",
                                    color = if (RecommendationProfileStore.canUndo(draft.id)) StudioPurpleLight else StudioTextMuted,
                                    fontSize = 14.sp,
                                )
                            },
                            enabled = RecommendationProfileStore.canUndo(draft.id),
                            onClick = {
                                showOverflowMenu = false
                                RecommendationProfileStore.undoLastChange(context, draft.id)?.let {
                                    draft = it
                                    Toast.makeText(context, "已撤销上次修改", Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                        if (draft.isPreset) {
                            DropdownMenuItem(
                                text = { Text("恢复预设默认参数", color = StudioTextPrimary, fontSize = 14.sp) },
                                onClick = {
                                    showOverflowMenu = false
                                    RecommendationProfileStore.restorePresetDefaults(context, draft.id)?.let {
                                        draft = it
                                        Toast.makeText(context, "已恢复默认参数", Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text("删除当前自定义方案", color = StudioDanger, fontSize = 14.sp) },
                                onClick = {
                                    showOverflowMenu = false
                                    RecommendationProfileStore.deleteCustomProfile(context, draft.id)
                                    Toast.makeText(context, "已删除自定义方案", Toast.LENGTH_SHORT).show()
                                },
                            )
                        }
                        HorizontalDivider(color = StudioBorderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            text = { Text("导出方案 JSON", color = StudioTextSecondary, fontSize = 13.5.sp) },
                            onClick = {
                                showOverflowMenu = false
                                val json = RecommendationProfileStore.exportProfileJson(draft)
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("algorithm_profile", json))
                                Toast.makeText(context, "方案 JSON 已复制（不含隐私与密钥）", Toast.LENGTH_SHORT).show()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("导入方案 JSON", color = StudioTextSecondary, fontSize = 13.5.sp) },
                            onClick = {
                                showOverflowMenu = false
                                importJsonText = ""
                                showImportDialog = true
                            },
                        )
                    }
                }
            }

            // 2. Unified 4-Tab Pill Segmented Control (方案 | 分区 | AI调教 | 画像)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(StudioCardBg)
                    .border(0.8.dp, StudioBorderSubtle, RoundedCornerShape(50))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf("方案", "分区", "AI调教", "画像").forEachIndexed { idx, label ->
                    val selected = pagerState.currentPage == idx
                    val pillBg by animateColorAsState(
                        targetValue = if (selected) StudioPurpleFill else Color.Transparent,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "tabPillBg",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(pillBg)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch { pagerState.animateScrollToPage(idx) }
                            }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else StudioTextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // 3. Swipeable 4-Page HorizontalPager
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
                beyondViewportPageCount = 1,
            ) { page ->
                when (page) {
                    0 -> OverviewAndRatiosPage(
                        allProfiles = allProfiles,
                        draft = draft,
                        quickAiText = quickAiText,
                        onQuickAiTextChange = { quickAiText = it },
                        onQuickAiSubmit = {
                            if (quickAiText.isNotBlank()) {
                                nlInputText = quickAiText
                                val prompt = quickAiText
                                quickAiText = ""
                                scope.launch { pagerState.animateScrollToPage(2) }
                                triggerAiNlGeneration(prompt)
                            } else {
                                scope.launch { pagerState.animateScrollToPage(2) }
                            }
                        },
                        showSceneRatios = showSceneRatios,
                        onToggleSceneRatios = { showSceneRatios = !showSceneRatios },
                        availableLivePlatforms = availableLivePlatforms,
                        navBottomPad = navBottomPad,
                        onSelectProfile = { profId ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            RecommendationProfileStore.selectProfile(context, profId)
                        },
                        onCreateNewProfile = {
                            newProfileName = ""
                            showNewProfileDialog = true
                        },
                        onUpdateDraft = { draft = it },
                    )

                    1 -> CategoriesAndWeightsPage(
                        draft = draft,
                        categoryTabIndex = categoryTabIndex,
                        onCategoryTabChange = { categoryTabIndex = it },
                        focusedVideoCategory = focusedVideoCategory,
                        onFocusVideoCategory = { focusedVideoCategory = it },
                        focusedLiveInterest = focusedLiveInterest,
                        onFocusLiveInterest = { focusedLiveInterest = it },
                        navBottomPad = navBottomPad,
                        onOpenRulesSheet = { showRulesDialog = true },
                        onUpdateDraft = { draft = it },
                    )

                    2 -> AiTuningAndAdvancedPage(
                        draft = draft,
                        isAiReady = isAiReady,
                        nlInputText = nlInputText,
                        onNlInputChange = { nlInputText = it },
                        isRunningNl = isRunningNl,
                        nlProposal = nlProposal,
                        onRunNl = { triggerAiNlGeneration(nlInputText) },
                        onDismissProposal = { nlProposal = null },
                        onApplyProposal = {
                            nlProposal?.let { prop ->
                                draft = prop.proposedProfile
                                nlProposal = null
                                Toast.makeText(context, "已应用 AI 建议到当前草稿", Toast.LENGTH_SHORT).show()
                            }
                        },
                        isRunningBias = isRunningBias,
                        onRunBiasAnalysis = {
                            val svc = aiMusicService
                            if (svc == null) {
                                Toast.makeText(context, "AI 服务未初始化", Toast.LENGTH_SHORT).show()
                            } else if (!isRunningBias) {
                                isRunningBias = true
                                scope.launch {
                                    val snap = svc.unifiedRecommendationEngine.interestManager.buildProfileSnapshot(draft)
                                    val res = svc.aiRecommendationCalibrator.analyzeRecommendationBias(draft, snap)
                                    isRunningBias = false
                                    res.onSuccess { biasReport = it }
                                        .onFailure { Toast.makeText(context, it.message ?: "校准分析失败", Toast.LENGTH_SHORT).show() }
                                }
                            }
                        },
                        expandedAccordion = expandedAccordion,
                        onToggleAccordion = { idx -> expandedAccordion = if (expandedAccordion == idx) -1 else idx },
                        navBottomPad = navBottomPad,
                        onUpdateDraft = { draft = it },
                    )

                    3 -> InterestProfilePage(
                        draft = draft,
                        aiMusicService = aiMusicService,
                        tierTab = profileTierTab,
                        onTierTabChange = { profileTierTab = it },
                        refreshTick = profileRefreshTick,
                        navBottomPad = navBottomPad,
                        onToggleAutoLearn = { enabled ->
                            draft = draft.copy(autoLearnBehavior = enabled)
                            aiMusicService?.unifiedRecommendationEngine?.interestManager?.isLearningPaused = !enabled
                        },
                        onOpenBlocklist = { showRulesDialog = true },
                        onClearRecent = {
                            aiMusicService?.unifiedRecommendationEngine?.interestManager?.clearRecentInterest(draft.id)
                            profileRefreshTick++
                            Toast.makeText(context, "已清除近期 3 天与本次会话兴趣记录", Toast.LENGTH_SHORT).show()
                        },
                        onRequestResetAll = { showResetProfileConfirm = true },
                        onOpenDiagnostics = { showDiagnosticsDialog = true },
                    )
                }
            }
        }

        // 4. Bottom Sticky Primary CTA (floating over gradient fade)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0xE8060608), StudioBg),
                    ),
                )
                .padding(horizontal = 16.dp)
                .padding(top = 18.dp, bottom = 14.dp + navBottomPad),
        ) {
            val canSave = draft.hasAnyEnabledSource()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .pressableScale(0.97f)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (canSave) {
                            Brush.horizontalGradient(listOf(Color(0xFF7C3AED), StudioPurpleFill, StudioPurpleBright))
                        } else {
                            Brush.horizontalGradient(listOf(Color(0xFF32323A), Color(0xFF32323A)))
                        },
                    )
                    .clickable(enabled = canSave) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        RecommendationProfileStore.saveProfile(context, draft, activate = true)
                        Toast.makeText(context, "已应用方案「${draft.name}」", Toast.LENGTH_SHORT).show()
                        onBack()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (canSave) "应用当前算法并返回" else "请至少启用一个视频或直播来源",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
        }
    }

    // ==================== Modal Dialogs ====================

    // 1. Create New Profile
    if (showNewProfileDialog) {
        AlertDialog(
            onDismissRequest = { showNewProfileDialog = false },
            containerColor = StudioCardBg,
            title = { Text("新建推荐方案", color = StudioTextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = {
                OutlinedTextField(
                    value = newProfileName,
                    onValueChange = { newProfileName = it },
                    placeholder = { Text("例如：周末放松 / 编程学习", color = StudioTextMuted, fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = studioTextFieldColors(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val created = RecommendationProfileStore.createProfile(context, newProfileName, draft)
                    draft = created
                    showNewProfileDialog = false
                }) { Text("创建", color = StudioPurpleBright, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showNewProfileDialog = false }) { Text("取消", color = StudioTextSecondary) }
            },
        )
    }

    // 2. Import JSON
    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = StudioCardBg,
            title = { Text("导入方案 JSON", color = StudioTextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = {
                OutlinedTextField(
                    value = importJsonText,
                    onValueChange = { importJsonText = it },
                    placeholder = { Text("粘贴导出的方案 JSON…", color = StudioTextMuted, fontSize = 12.5.sp) },
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                    colors = studioTextFieldColors(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    RecommendationProfileStore.importProfileJson(context, importJsonText)
                        .onSuccess {
                            draft = it
                            showImportDialog = false
                            Toast.makeText(context, "已导入方案「${it.name}」", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure {
                            Toast.makeText(context, it.message ?: "JSON 格式错误", Toast.LENGTH_SHORT).show()
                        }
                }) { Text("导入", color = StudioPurpleBright, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("取消", color = StudioTextSecondary) }
            },
        )
    }

    // 3. Keywords & Author Preference / Blocklist Modal
    if (showRulesDialog) {
        KeywordsAndAuthorsDialog(
            draft = draft,
            onUpdateDraft = { draft = it },
            onDismiss = { showRulesDialog = false },
        )
    }

    // 4. AI Bias Analysis Report Dialog
    biasReport?.let { rep ->
        AlertDialog(
            onDismissRequest = { biasReport = null },
            containerColor = StudioCardBg,
            title = { Text("推荐偏差诊断报告", color = StudioTextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(rep.headline, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = StudioPurpleLight)
                    rep.insights.forEach { ins ->
                        Text("• $ins", fontSize = 12.5.sp, color = StudioTextSecondary, lineHeight = 18.sp)
                    }
                    if (rep.suggestedChanges.isNotEmpty()) {
                        HorizontalDivider(color = StudioBorderSubtle)
                        Text("建议调整", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = StudioTextPrimary)
                        rep.suggestedChanges.forEach { ch ->
                            Text("→ $ch", fontSize = 12.5.sp, color = Color(0xFFA7F3D0), lineHeight = 18.sp)
                        }
                    }
                }
            },
            confirmButton = {
                if (rep.suggestedProfile != null) {
                    TextButton(onClick = {
                        draft = rep.suggestedProfile
                        biasReport = null
                        Toast.makeText(context, "已采纳 AI 校准建议到草稿", Toast.LENGTH_SHORT).show()
                    }) { Text("采纳建议", color = StudioPurpleBright, fontWeight = FontWeight.Bold) }
                }
            },
            dismissButton = {
                TextButton(onClick = { biasReport = null }) { Text("关闭", color = StudioTextSecondary) }
            },
        )
    }

    // 5. Reset All Learned Interest Confirmation
    if (showResetProfileConfirm) {
        AlertDialog(
            onDismissRequest = { showResetProfileConfirm = false },
            containerColor = StudioCardBg,
            title = { Text("重置全部兴趣画像？", color = StudioTextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = {
                Text(
                    text = "将清空端侧记录的长期、近期与会话兴趣分数，不会删除你手动配置的算法方案和屏蔽名单。",
                    fontSize = 13.sp,
                    color = StudioTextSecondary,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    aiMusicService?.unifiedRecommendationEngine?.interestManager?.resetAllLearnedInterest()
                    profileRefreshTick++
                    showResetProfileConfirm = false
                    Toast.makeText(context, "已重置本地学习画像", Toast.LENGTH_SHORT).show()
                }) { Text("确认重置", color = StudioDanger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showResetProfileConfirm = false }) { Text("取消", color = StudioTextSecondary) }
            },
        )
    }

    // 6. Quiet Developer Diagnostics Dialog
    if (showDiagnosticsDialog) {
        val diagSnap = remember(draft.id, profileRefreshTick) {
            aiMusicService?.unifiedRecommendationEngine?.diagnosticsSnapshot(draft)
        }
        val playDiag = remember(profileRefreshTick) { PlaybackPreloadCoordinator.snapshot() }
        AlertDialog(
            onDismissRequest = { showDiagnosticsDialog = false },
            containerColor = StudioCardBg,
            title = { Text("本地推荐与播放诊断指标", color = StudioTextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (diagSnap != null) {
                        DiagMetricRow("当前方案", diagSnap.activeProfileName)
                        DiagMetricRow("多源召回耗时", "${diagSnap.lastRecallLatencyMs} ms")
                        DiagMetricRow("硬过滤 / 全局去重", "淘汰 ${diagSnap.hardFilteredCount} · 拦截 ${diagSnap.dedupFilteredCount}")
                        DiagMetricRow("直播窗口占比", "实际 ${diagSnap.actualLiveRatioPercent}% / 目标 ${diagSnap.targetLiveRatioPercent}%（样本 ${diagSnap.recentWindowSampleCount}）")
                        if (diagSnap.recallCountsByPlatform.isNotEmpty()) {
                            val str = diagSnap.recallCountsByPlatform.entries.joinToString(" · ") { "${it.key}:${it.value}" }
                            DiagMetricRow("各源累计召回", str)
                        }
                        diagSnap.aiMetrics?.let { ai ->
                            DiagMetricRow("AI 校准统计", "今日 ${ai.totalCallsToday} 次 · 缓存命中 ${ai.cacheHits} · ${ai.lastLatencyMs}ms")
                        }
                    } else {
                        Text("引擎尚未采集诊断数据", fontSize = 12.5.sp, color = StudioTextMuted)
                    }
                    HorizontalDivider(color = StudioBorderSubtle)
                    DiagMetricRow("网络评估", playDiag.networkTier.label)
                    DiagMetricRow("平均首帧 / 重缓冲", "${playDiag.avgTtffMs}ms / ${playDiag.rebufferCount}次")
                    DiagMetricRow("预加载命中", "${playDiag.preloadHits} / ${playDiag.preloadAttempts}")
                    DiagMetricRow("活跃播放器数", "${playDiag.activePlayerCount}")
                }
            },
            confirmButton = {
                TextButton(onClick = { showDiagnosticsDialog = false }) {
                    Text("关闭", color = StudioPurpleBright, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

// ============================================================================
// PAGE 1: 方案与比例 (Overview & Ratios)
// ============================================================================
@Composable
private fun OverviewAndRatiosPage(
    allProfiles: List<RecommendationProfile>,
    draft: RecommendationProfile,
    quickAiText: String,
    onQuickAiTextChange: (String) -> Unit,
    onQuickAiSubmit: () -> Unit,
    showSceneRatios: Boolean,
    onToggleSceneRatios: () -> Unit,
    availableLivePlatforms: List<Pair<LivePlatform, String>>,
    navBottomPad: androidx.compose.ui.unit.Dp,
    onSelectProfile: (String) -> Unit,
    onCreateNewProfile: () -> Unit,
    onUpdateDraft: (RecommendationProfile) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 8.dp, bottom = 104.dp + navBottomPad),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. Horizontal Profile Card Carousel
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(allProfiles, key = { it.id }) { prof ->
                val selected = prof.id == draft.id
                val borderCol by animateColorAsState(
                    targetValue = if (selected) StudioPurpleBright else StudioBorderSubtle,
                    animationSpec = tween(220),
                    label = "profBorder",
                )
                Column(
                    modifier = Modifier
                        .width(172.dp)
                        .height(106.dp)
                        .pressableScale(0.96f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selected) Color(0xFF151222) else StudioCardBg)
                        .border(if (selected) 1.1.dp else 0.8.dp, borderCol, RoundedCornerShape(20.dp))
                        .clickable { onSelectProfile(prof.id) }
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(StudioPurpleSoftBg)
                                    .border(0.7.dp, StudioBorderPurple, RoundedCornerShape(50))
                                    .padding(horizontal = 9.dp, vertical = 3.dp),
                            ) {
                                Text("使用中", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = StudioPurpleLight)
                            }
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = StudioPurpleBright,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF3F3F4E)),
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = StudioTextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = prof.name,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = StudioTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = shortProfileSubtitle(prof),
                            fontSize = 11.5.sp,
                            color = StudioTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            item(key = "add_profile_card") {
                Column(
                    modifier = Modifier
                        .width(116.dp)
                        .height(106.dp)
                        .pressableScale(0.95f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF100E18))
                        .border(0.9.dp, StudioBorderPurple, RoundedCornerShape(20.dp))
                        .clickable(onClick = onCreateNewProfile)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(StudioPurpleSoftBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = StudioPurpleLight, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("新建方案", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = StudioPurpleLight)
                }
            }
        }

        // 2. Quick AI Natural-Language Prompt Capsule
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(52.dp)
                .clip(RoundedCornerShape(50))
                .background(StudioCardBg)
                .border(0.9.dp, Color(0x388B5CF6), RoundedCornerShape(50))
                .padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = StudioPurpleBright,
                modifier = Modifier.size(18.dp),
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (quickAiText.isEmpty()) {
                    Text("告诉 AI 你最近想看什么...", fontSize = 13.5.sp, color = StudioTextMuted)
                }
                BasicTextField(
                    value = quickAiText,
                    onValueChange = onQuickAiTextChange,
                    singleLine = true,
                    textStyle = TextStyle(color = StudioTextPrimary, fontSize = 13.5.sp),
                    cursorBrush = SolidColor(StudioPurpleBright),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .pressableScale(0.9f)
                    .clip(CircleShape)
                    .background(StudioPurpleFill)
                    .clickable(onClick = onQuickAiSubmit),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowUpward,
                    contentDescription = "发送给 AI",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // 3. Video vs Live Mix Ratio Card
        val videoPct = (100 - draft.homeLiveRatioPercent).coerceIn(0, 100)
        StudioSectionCard(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("视频与直播比例", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = StudioTextPrimary)
                Text(
                    text = "视频 ${videoPct}% · 直播 ${draft.homeLiveRatioPercent}%",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = StudioPurpleBright,
                )
            }

            // Sleek visual ratio slider (purple = video share, dark track = live share)
            Slider(
                value = videoPct.toFloat(),
                onValueChange = { v ->
                    val livePct = (100 - v.roundToInt()).coerceIn(0, 100)
                    onUpdateDraft(draft.copy(homeLiveRatioPercent = livePct))
                },
                valueRange = 0f..100f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = StudioPurpleFill,
                    inactiveTrackColor = Color(0xFF282834),
                ),
                modifier = Modifier.height(28.dp),
            )

            // 5 Quick Ratio Presets in a single tidy row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    0 to "纯视频",
                    20 to "80/20",
                    30 to "70/30",
                    50 to "50/50",
                    100 to "纯直播",
                ).forEach { (livePct, label) ->
                    val sel = draft.homeLiveRatioPercent == livePct
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .pressableScale(0.95f)
                            .clip(RoundedCornerShape(50))
                            .background(if (sel) StudioPurpleFill else StudioPillBg)
                            .clickable { onUpdateDraft(draft.copy(homeLiveRatioPercent = livePct)) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.5.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) Color.White else StudioTextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }

            HorizontalDivider(color = StudioBorderSubtle, modifier = Modifier.padding(top = 4.dp))

            // Expandable per-scene ratio & mode setting
            val chevronRot by animateFloatAsState(
                targetValue = if (showSceneRatios) 90f else 0f,
                animationSpec = tween(220),
                label = "sceneChevron",
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleSceneRatios)
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "分场景比例设置（首页 / 竖屏 / 横屏）",
                    fontSize = 12.5.sp,
                    color = StudioTextSecondary,
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = StudioTextMuted,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = chevronRot },
                )
            }

            AnimatedVisibility(
                visible = showSceneRatios,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CompactSliderRow("首页直播占比", draft.homeLiveRatioPercent, 0..100, "%") {
                        onUpdateDraft(draft.copy(homeLiveRatioPercent = it))
                    }
                    CompactSliderRow("竖屏刷视频直播占比", draft.verticalLiveRatioPercent, 0..100, "%") {
                        onUpdateDraft(draft.copy(verticalLiveRatioPercent = it))
                    }
                    CompactSliderRow("横屏连播直播占比", draft.landscapeLiveRatioPercent, 0..100, "%") {
                        onUpdateDraft(draft.copy(landscapeLiveRatioPercent = it))
                    }
                    HorizontalDivider(color = StudioBorderSubtle)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(true to "默认智能引擎", false to "自定义规则核心").forEach { (isDef, label) ->
                            val sel = draft.isDefaultMode == isDef
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (sel) StudioPurpleSoftBg else StudioPillBg)
                                    .border(0.9.dp, if (sel) StudioPurpleBright else Color.Transparent, RoundedCornerShape(12.dp))
                                    .clickable { onUpdateDraft(draft.copy(isDefaultMode = isDef)) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (sel) StudioPurpleLight else StudioTextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Video & Live Platform Weights Card
        val videoKeys = listOf("bilibili" to "B站", "acfun" to "AcFun")
        val videoWeightSum = videoKeys.sumOf { (k, _) ->
            val cfg = draft.videoPlatforms[k] ?: PlatformWeightConfig(enabled = k == "bilibili", weight = 50)
            if (cfg.enabled) cfg.weight.coerceAtLeast(1) else 0
        }
        val liveWeightSum = availableLivePlatforms.sumOf { (plat, _) ->
            val cfg = draft.livePlatforms[plat.name] ?: PlatformWeightConfig(enabled = false, weight = 20)
            if (cfg.enabled) cfg.weight.coerceAtLeast(1) else 0
        }

        StudioSectionCard(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text("视频平台", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = StudioTextMuted)
            videoKeys.forEach { (key, label) ->
                val cfg = draft.videoPlatforms[key] ?: PlatformWeightConfig(enabled = key == "bilibili", weight = 50)
                val sharePct = if (cfg.enabled && videoWeightSum > 0) {
                    ((cfg.weight.coerceAtLeast(1).toFloat() / videoWeightSum) * 100f).roundToInt()
                } else 0
                PlatformWeightBarRow(
                    label = label,
                    sharePercent = sharePct,
                    config = cfg,
                    onChange = { next ->
                        onUpdateDraft(draft.copy(videoPlatforms = draft.videoPlatforms + (key to next)))
                    },
                )
            }

            HorizontalDivider(color = StudioBorderSubtle, modifier = Modifier.padding(vertical = 4.dp))

            Text("直播平台", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = StudioTextMuted)
            availableLivePlatforms.forEach { (plat, label) ->
                val cfg = draft.livePlatforms[plat.name] ?: PlatformWeightConfig(enabled = false, weight = 20)
                val sharePct = if (cfg.enabled && liveWeightSum > 0) {
                    ((cfg.weight.coerceAtLeast(1).toFloat() / liveWeightSum) * 100f).roundToInt()
                } else 0
                PlatformWeightBarRow(
                    label = label,
                    sharePercent = sharePct,
                    config = cfg,
                    onChange = { next ->
                        onUpdateDraft(draft.copy(livePlatforms = draft.livePlatforms + (plat.name to next)))
                    },
                )
            }

            if (!draft.hasAnyEnabledSource()) {
                Text(
                    text = "你已关闭全部视频与直播平台，应用前请至少开启一个可用来源。",
                    fontSize = 12.sp,
                    color = StudioDanger,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

// ============================================================================
// PAGE 2: 分区与权重 (Categories & Weights — keeping all 24 custom lit/dim icons!)
// ============================================================================
@Composable
private fun CategoriesAndWeightsPage(
    draft: RecommendationProfile,
    categoryTabIndex: Int,
    onCategoryTabChange: (Int) -> Unit,
    focusedVideoCategory: String,
    onFocusVideoCategory: (String) -> Unit,
    focusedLiveInterest: String,
    onFocusLiveInterest: (String) -> Unit,
    navBottomPad: androidx.compose.ui.unit.Dp,
    onOpenRulesSheet: () -> Unit,
    onUpdateDraft: (RecommendationProfile) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val totalRuleCount = draft.includeKeywords.size + draft.excludeKeywords.size +
        draft.preferredAuthors.size + draft.blockedAuthors.size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 6.dp, bottom = 104.dp + navBottomPad),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Video Category vs Live Interest Switch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(StudioCardBg)
                .border(0.8.dp, StudioBorderSubtle, RoundedCornerShape(50))
                .padding(4.dp),
        ) {
            listOf("视频分区", "直播兴趣").forEachIndexed { idx, title ->
                val sel = categoryTabIndex == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(if (sel) StudioPurpleFill else Color.Transparent)
                        .clickable { onCategoryTabChange(idx) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = title,
                        fontSize = 13.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                        color = if (sel) Color.White else StudioTextSecondary,
                    )
                }
            }
        }

        // 2. 3-Option Strictness Selector + 1-line subtitle
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RecommendationStrictness.entries.forEach { st ->
                    val sel = draft.strictness == st
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .pressableScale(0.96f)
                            .clip(RoundedCornerShape(50))
                            .background(if (sel) StudioPurpleFill else StudioCardBg)
                            .border(0.8.dp, if (sel) StudioPurpleBright else StudioBorderSubtle, RoundedCornerShape(50))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdateDraft(draft.copy(strictness = st))
                            }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = st.label,
                            fontSize = 12.5.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) Color.White else StudioTextSecondary,
                        )
                    }
                }
            }
            Text(
                text = draft.strictness.desc,
                fontSize = 11.5.sp,
                color = StudioTextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // 3. 4-Column Icon Matrix (24 Custom Lit/Dim Animated Icons for Video, 9 Live Cards for Live)
        if (categoryTabIndex == 0) {
            val cats = AlgorithmCardStore.ALL_VIDEO_CATEGORIES
            val rows = cats.chunked(4)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEachIndexed { rIdx, rowSpecs ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowSpecs.forEachIndexed { cIdx, spec ->
                            val globalIdx = rIdx * 4 + cIdx
                            val strength = draft.videoCategoryStrengths[spec.label]
                            val isSelected = (strength ?: -1) > 0
                            val isExcluded = strength == 0
                            val isFocused = focusedVideoCategory == spec.label
                            val iconPair = categoryIconDrawablePair(globalIdx)

                            CategoryIconTile(
                                label = spec.label,
                                strength = strength,
                                isFocused = isFocused,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val nextMap = draft.videoCategoryStrengths.toMutableMap()
                                    if (!isFocused) {
                                        onFocusVideoCategory(spec.label)
                                        if (strength == null) {
                                            nextMap[spec.label] = 75
                                            onUpdateDraft(draft.copy(videoCategoryStrengths = nextMap))
                                        }
                                    } else {
                                        when {
                                            strength == null -> nextMap[spec.label] = 75
                                            strength in 1..85 -> nextMap[spec.label] = 95
                                            strength > 85 -> nextMap[spec.label] = 0
                                            else -> nextMap.remove(spec.label)
                                        }
                                        onUpdateDraft(draft.copy(videoCategoryStrengths = nextMap))
                                    }
                                },
                                iconContent = {
                                    val scale by animateFloatAsState(
                                        targetValue = if (isSelected) 1.07f else 0.94f,
                                        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
                                        label = "catIconScale",
                                    )
                                    Crossfade(
                                        targetState = isSelected,
                                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                                        label = "catIconCrossfade",
                                    ) { lit ->
                                        Image(
                                            painter = painterResource(if (lit) iconPair.first else iconPair.second),
                                            contentDescription = spec.label,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .size(42.dp)
                                                .graphicsLayer {
                                                    scaleX = scale
                                                    scaleY = scale
                                                    alpha = if (isExcluded) 0.42f else 1f
                                                },
                                        )
                                    }
                                },
                            )
                        }
                        repeat(4 - rowSpecs.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            // Contextual On-Demand Weight Tuner Card (for focused Video Category)
            ContextualWeightTunerCard(
                categoryName = focusedVideoCategory,
                strength = draft.videoCategoryStrengths[focusedVideoCategory],
                onSetStrength = { next ->
                    val m = draft.videoCategoryStrengths.toMutableMap()
                    if (next == null) m.remove(focusedVideoCategory) else m[focusedVideoCategory] = next
                    onUpdateDraft(draft.copy(videoCategoryStrengths = m))
                },
            )
        } else {
            val lives = AlgorithmCardStore.ALL_LIVE_INTERESTS
            val rows = lives.chunked(3)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { rowSpecs ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowSpecs.forEach { spec ->
                            val strength = draft.liveInterestStrengths[spec.label]
                            val isSelected = (strength ?: -1) > 0
                            val isExcluded = strength == 0
                            val isFocused = focusedLiveInterest == spec.label
                            CategoryIconTile(
                                label = spec.label,
                                strength = strength,
                                isFocused = isFocused,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val nextMap = draft.liveInterestStrengths.toMutableMap()
                                    if (!isFocused) {
                                        onFocusLiveInterest(spec.label)
                                        if (strength == null) {
                                            nextMap[spec.label] = 75
                                            onUpdateDraft(draft.copy(liveInterestStrengths = nextMap))
                                        }
                                    } else {
                                        when {
                                            strength == null -> nextMap[spec.label] = 75
                                            strength in 1..85 -> nextMap[spec.label] = 95
                                            strength > 85 -> nextMap[spec.label] = 0
                                            else -> nextMap.remove(spec.label)
                                        }
                                        onUpdateDraft(draft.copy(liveInterestStrengths = nextMap))
                                    }
                                },
                                iconContent = {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    isExcluded -> StudioDangerBg
                                                    isSelected -> StudioPurpleSoftBg
                                                    else -> StudioPillBg
                                                },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = liveInterestIcon(spec.label),
                                            contentDescription = spec.label,
                                            tint = when {
                                                isExcluded -> StudioDanger
                                                isSelected -> StudioPurpleLight
                                                else -> StudioTextSecondary
                                            },
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                },
                            )
                        }
                        repeat(3 - rowSpecs.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            // Contextual On-Demand Weight Tuner Card (for focused Live Interest)
            ContextualWeightTunerCard(
                categoryName = focusedLiveInterest,
                strength = draft.liveInterestStrengths[focusedLiveInterest],
                onSetStrength = { next ->
                    val m = draft.liveInterestStrengths.toMutableMap()
                    if (next == null) m.remove(focusedLiveInterest) else m[focusedLiveInterest] = next
                    onUpdateDraft(draft.copy(liveInterestStrengths = m))
                },
            )
        }

        // 4. Clean Entry Row for Keywords & Author Rules Modal
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressableScale(0.98f)
                .clip(RoundedCornerShape(18.dp))
                .background(StudioCardBg)
                .border(0.8.dp, StudioBorderSubtle, RoundedCornerShape(18.dp))
                .clickable(onClick = onOpenRulesSheet)
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Tune, contentDescription = null, tint = StudioPurpleBright, modifier = Modifier.size(20.dp))
                Text("关键词与作者偏好", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = StudioTextPrimary)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(StudioPillBg)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = if (totalRuleCount > 0) "已设 $totalRuleCount 条规则" else "未设置",
                        fontSize = 11.5.sp,
                        color = if (totalRuleCount > 0) StudioPurpleLight else StudioTextMuted,
                    )
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = StudioTextMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

// ============================================================================
// PAGE 3: AI调教与高级参数 (AI Tuning & Collapsible Advanced Accordions)
// ============================================================================
@Composable
private fun AiTuningAndAdvancedPage(
    draft: RecommendationProfile,
    isAiReady: Boolean,
    nlInputText: String,
    onNlInputChange: (String) -> Unit,
    isRunningNl: Boolean,
    nlProposal: AiRecommendationCalibrator.NaturalLanguageProposal?,
    onRunNl: () -> Unit,
    onDismissProposal: () -> Unit,
    onApplyProposal: () -> Unit,
    isRunningBias: Boolean,
    onRunBiasAnalysis: () -> Unit,
    expandedAccordion: Int,
    onToggleAccordion: (Int) -> Unit,
    navBottomPad: androidx.compose.ui.unit.Dp,
    onUpdateDraft: (RecommendationProfile) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 6.dp, bottom = 104.dp + navBottomPad),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Hero Natural Language Algorithm Tuning Card
        StudioSectionCard(borderColor = StudioBorderPurple) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = StudioPurpleBright, modifier = Modifier.size(18.dp))
                    Text("自然语言调教算法", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = StudioTextPrimary)
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (isAiReady) StudioPurpleSoftBg else StudioPillBg)
                        .border(0.7.dp, if (isAiReady) StudioBorderPurple else StudioBorderSubtle, RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (isAiReady) StudioPurpleBright else Color(0xFFF59E0B)),
                    )
                    Text(
                        text = if (isAiReady) "DeepSeek 已就绪" else "未配置 API Key",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isAiReady) StudioPurpleLight else StudioTextSecondary,
                    )
                }
            }

            OutlinedTextField(
                value = nlInputText,
                onValueChange = onNlInputChange,
                placeholder = {
                    Text(
                        text = "最近想专注学 Android 和 Kotlin，多推技术实战，偶尔看看游戏直播，少推带货和营销号",
                        fontSize = 13.sp,
                        color = StudioTextMuted,
                        lineHeight = 19.sp,
                    )
                },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFF0A0A0E),
                    unfocusedContainerColor = Color(0xFF0A0A0E),
                    focusedTextColor = StudioTextPrimary,
                    unfocusedTextColor = StudioTextPrimary,
                    focusedBorderColor = StudioPurpleBright,
                    unfocusedBorderColor = Color(0x26FFFFFF),
                    cursorColor = StudioPurpleBright,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            // Horizontal Quick Prompt Chips
            val quickPrompts = listOf(
                "专注编程学习" to "最近想专注学习编程与 Android/Kotlin 实战教程，减少娱乐八卦和带货内容",
                "轻松二次元" to "多推荐高分新番、动画手书、初音未来音乐和宅舞，适量推虚拟主播直播",
                "优质纪录片" to "以高质量纪录片、历史人文和深度科普长视频为主，关闭直播混排",
                "屏蔽带货营销" to "保持当前风格，强力屏蔽带货、营销号、标题党和低质搬运内容",
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(quickPrompts, key = { it.first }) { (chipLabel, fullPrompt) ->
                    Box(
                        modifier = Modifier
                            .pressableScale(0.95f)
                            .clip(RoundedCornerShape(50))
                            .background(StudioPillBg)
                            .border(0.7.dp, StudioBorderSubtle, RoundedCornerShape(50))
                            .clickable { onNlInputChange(fullPrompt) }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(chipLabel, fontSize = 11.5.sp, color = StudioTextSecondary)
                    }
                }
            }

            // Primary Generate CTA
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pressableScale(0.97f)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (!isRunningNl) Brush.horizontalGradient(listOf(Color(0xFF7C3AED), StudioPurpleFill, StudioPurpleBright))
                        else Brush.horizontalGradient(listOf(Color(0xFF4C1D95), Color(0xFF4C1D95))),
                    )
                    .clickable(enabled = !isRunningNl, onClick = onRunNl),
                contentAlignment = Alignment.Center,
            ) {
                if (isRunningNl) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                        Text("AI 正在分析并生成参数方案…", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text("生成推荐调整方案", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }

        // 2. AI Suggested Changes Preview Card
        AnimatedVisibility(
            visible = nlProposal != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            nlProposal?.let { prop ->
                StudioSectionCard(borderColor = StudioBorderPurple) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("AI 建议变更预览", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = StudioTextPrimary)
                        Text("${prop.changesSummary.size} 项待确认", fontSize = 11.5.sp, color = StudioTextMuted)
                    }
                    if (prop.summary.isNotBlank()) {
                        Text(prop.summary, fontSize = 12.5.sp, color = StudioPurpleLight)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        prop.changesSummary.forEach { change ->
                            val isBlock = change.contains("排除") || change.contains("屏蔽") || change.contains("关闭")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(StudioCardElevated)
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (isBlock) StudioDanger else StudioPurpleBright),
                                    )
                                    Text(change, fontSize = 12.5.sp, color = StudioTextPrimary, lineHeight = 18.sp)
                                }
                                Icon(
                                    imageVector = if (isBlock) Icons.Rounded.Block else Icons.Rounded.TrendingUp,
                                    contentDescription = null,
                                    tint = if (isBlock) StudioTextMuted else StudioPurpleBright,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(0.75f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(50))
                                .background(StudioPillBg)
                                .clickable(onClick = onDismissProposal),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("撤销", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = StudioTextSecondary)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1.25f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(50))
                                .background(StudioPurpleFill)
                                .clickable(onClick = onApplyProposal),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("应用这组建议", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }

        // 3. AI Calibration Intensity & Bias Calibration Card
        StudioSectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("AI 校准强度", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = StudioTextSecondary)
                Text(
                    text = "当前：${shortAiModeLabel(draft.aiCalibrationMode)}",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = StudioPurpleBright,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF0C0C11))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                AiCalibrationMode.entries.forEach { mode ->
                    val sel = draft.aiCalibrationMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(if (sel) StudioPurpleFill else Color.Transparent)
                            .clickable { onUpdateDraft(draft.copy(aiCalibrationMode = mode)) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = shortAiModeLabel(mode),
                            fontSize = 11.5.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) Color.White else StudioTextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = draft.aiCalibrationMode != AiCalibrationMode.OFF) {
                CompactSliderRow("AI 校准影响权重", draft.aiCalibrationStrength, 0..100, "%") {
                    onUpdateDraft(draft.copy(aiCalibrationStrength = it))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressableScale(0.98f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(StudioCardElevated)
                    .clickable(enabled = !isRunningBias, onClick = onRunBiasAnalysis)
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isRunningBias) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), color = StudioPurpleBright, strokeWidth = 2.dp)
                    }
                    Text(
                        text = if (isRunningBias) "正在分析近期推荐偏差…" else "分析近期偏差 · 校准我的推荐",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = StudioTextPrimary,
                    )
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = StudioTextMuted, modifier = Modifier.size(18.dp))
            }
        }

        // 4. Three Collapsible Advanced Parameter Accordions (clean & clutter-free!)
        val durationSummary = buildString {
            append(
                when {
                    draft.minDurationSec == 0 && draft.maxDurationSec == 0 -> "不限时长"
                    draft.maxDurationSec == 0 -> "≥${draft.minDurationSec}秒"
                    else -> "${draft.minDurationSec}~${draft.maxDurationSec}秒"
                },
            )
            append(" · ")
            append(if (draft.maxPublishAgeDays == 0) "不限发布时间" else "近${draft.maxPublishAgeDays}天")
        }
        val diversitySummary = "探索 ${draft.exploreRatioPercent}% · 已看 ${draft.cooldownExposedDays} 天不重复"
        val learningSummary = "${if (draft.autoLearnBehavior) "已开启自动学习" else "已暂停学习"} · ${if (draft.shareLongTermInterest) "共享长期画像" else "方案独立画像"}"

        StudioSectionCard {
            CollapsibleAccordionSection(
                title = "时长与发布时间范围",
                subtitle = durationSummary,
                expanded = expandedAccordion == 0,
                onToggle = { onToggleAccordion(0) },
            ) {
                CompactSliderRow("最小时长（0=不限）", draft.minDurationSec, 0..1800, "秒") {
                    onUpdateDraft(draft.copy(minDurationSec = it))
                }
                CompactSliderRow("最大时长（0=不限）", draft.maxDurationSec, 0..7200, "秒") {
                    onUpdateDraft(draft.copy(maxDurationSec = it))
                }
                CompactSliderRow("发布时间上限（0=不限）", draft.maxPublishAgeDays, 0..365, "天") {
                    onUpdateDraft(draft.copy(maxPublishAgeDays = it))
                }
                CompactSliderRow("内容新鲜度偏好", draft.freshnessPreference, 0..100, "") {
                    onUpdateDraft(draft.copy(freshnessPreference = it))
                }
                CompactSliderRow("热门程度偏好", draft.popularityPreference, 0..100, "") {
                    onUpdateDraft(draft.copy(popularityPreference = it))
                }
                CompactSliderRow("内容质量要求", draft.qualityRequirement, 0..100, "") {
                    onUpdateDraft(draft.copy(qualityRequirement = it))
                }
            }

            HorizontalDivider(color = StudioBorderSubtle)

            CollapsibleAccordionSection(
                title = "多样性与已看冷却",
                subtitle = diversitySummary,
                expanded = expandedAccordion == 1,
                onToggle = { onToggleAccordion(1) },
            ) {
                CompactSliderRow("兴趣匹配强度", draft.interestMatchStrength, 0..100, "") {
                    onUpdateDraft(draft.copy(interestMatchStrength = it))
                }
                CompactSliderRow("陌生内容探索比例", draft.exploreRatioPercent, 0..50, "%") {
                    onUpdateDraft(draft.copy(exploreRatioPercent = it))
                }
                CompactSliderRow("新作者发现比例", draft.newAuthorRatioPercent, 0..100, "%") {
                    onUpdateDraft(draft.copy(newAuthorRatioPercent = it))
                }
                CompactSliderRow("关注作者推荐比例", draft.followedAuthorRatioPercent, 0..100, "%") {
                    onUpdateDraft(draft.copy(followedAuthorRatioPercent = it))
                }
                CompactSliderRow("同作者最大连续出现", draft.maxConsecutiveSameAuthor, 1..5, "条") {
                    onUpdateDraft(draft.copy(maxConsecutiveSameAuthor = it))
                }
                CompactSliderRow("同主题最大连续出现", draft.maxConsecutiveSameTopic, 1..5, "条") {
                    onUpdateDraft(draft.copy(maxConsecutiveSameTopic = it))
                }
                CompactSliderRow("已曝光冷却时间", draft.cooldownExposedDays, 0..30, "天") {
                    onUpdateDraft(draft.copy(cooldownExposedDays = it))
                }
            }

            HorizontalDivider(color = StudioBorderSubtle)

            CollapsibleAccordionSection(
                title = "行为学习与画像共享",
                subtitle = learningSummary,
                expanded = expandedAccordion == 2,
                onToggle = { onToggleAccordion(2) },
            ) {
                StudioSwitchRow(
                    title = "自动学习观看行为",
                    subtitle = "依据真实有效观看、点赞收藏持续优化推荐",
                    checked = draft.autoLearnBehavior,
                    onCheckedChange = { onUpdateDraft(draft.copy(autoLearnBehavior = it)) },
                )
                StudioSwitchRow(
                    title = "共享长期兴趣画像",
                    subtitle = "关闭后本方案仅使用独立的短期兴趣",
                    checked = draft.shareLongTermInterest,
                    onCheckedChange = { onUpdateDraft(draft.copy(shareLongTermInterest = it)) },
                )
            }
        }
    }
}

// ============================================================================
// PAGE 4: 我的兴趣画像 (Transparent Interest Profile & Quiet Diagnostics)
// ============================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InterestProfilePage(
    draft: RecommendationProfile,
    aiMusicService: BiliAiMusicService?,
    tierTab: Int,
    onTierTabChange: (Int) -> Unit,
    refreshTick: Int,
    navBottomPad: androidx.compose.ui.unit.Dp,
    onToggleAutoLearn: (Boolean) -> Unit,
    onOpenBlocklist: () -> Unit,
    onClearRecent: () -> Unit,
    onRequestResetAll: () -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    val unified = aiMusicService?.unifiedRecommendationEngine
    val tierInterests = remember(draft.id, tierTab, refreshTick) {
        unified?.interestManager?.buildTierTopInterests(draft, tierTab, 6).orEmpty()
    }
    val snapshot = remember(draft.id, refreshTick) {
        unified?.interestManager?.buildProfileSnapshot(draft)
    }
    val diagSnap = remember(draft.id, refreshTick) {
        unified?.diagnosticsSnapshot(draft)
    }
    val blockedCount = draft.excludeKeywords.size + draft.blockedAuthors.size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 6.dp, bottom = 104.dp + navBottomPad),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. "算法眼中的你" Card
        StudioSectionCard(borderColor = StudioBorderPurple) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("算法眼中的你", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = StudioTextPrimary)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = StudioPurpleLight, modifier = Modifier.size(13.dp))
                    Text("纯端侧本地学习 · 隐私数据仅存本机", fontSize = 11.5.sp, color = StudioTextMuted)
                }
            }

            // 3-Tier Timeframe Pill Switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF0A0A0F))
                    .border(0.7.dp, StudioBorderSubtle, RoundedCornerShape(50))
                    .padding(3.dp),
            ) {
                listOf("长期兴趣 (30天)", "近期兴趣 (3天)", "本次会话").forEachIndexed { idx, label ->
                    val sel = tierTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(if (sel) StudioPurpleFill else Color.Transparent)
                            .clickable { onTierTabChange(idx) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.5.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) Color.White else StudioTextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (tierInterests.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0B0B10))
                        .padding(16.dp),
                ) {
                    Text(
                        text = "当前阶段行为样本较少。正常浏览、观看或点赞几个视频后，这里会实时展示端侧算法对你的真实理解。",
                        fontSize = 12.5.sp,
                        color = StudioTextMuted,
                        lineHeight = 19.sp,
                    )
                }
            } else {
                val maxScore = tierInterests.maxOfOrNull { it.second }?.coerceAtLeast(1.0) ?: 1.0
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    tierInterests.forEach { (cat, rawScore) ->
                        val ratio = (rawScore / maxScore).toFloat().coerceIn(0.08f, 1f)
                        val displayPct = (ratio * 100f).roundToInt()
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(cat, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = StudioTextPrimary)
                                Text("$displayPct%", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = StudioPurpleBright)
                            }
                            PurpleProgressTrack(fraction = ratio)
                        }
                    }
                }
            }

            if (snapshot != null && (snapshot.totalEffectiveWatches > 0 || snapshot.totalLikesOrFavs > 0)) {
                Text(
                    text = "累计有效观看 ${snapshot.totalEffectiveWatches} 次 · 点赞收藏 ${snapshot.totalLikesOrFavs} 次 · 负反馈 ${snapshot.totalNegativeFeedbacks} 次",
                    fontSize = 11.sp,
                    color = StudioTextMuted,
                )
            }
        }

        // 2. "推荐比例透明度" Card (Real 100-item sliding window distribution)
        val sampleCount = diagSnap?.recentWindowSampleCount ?: 0
        val actualLivePct = diagSnap?.actualLiveRatioPercent ?: 0
        val actualVideoPct = (100 - actualLivePct).coerceIn(0, 100)
        val targetVideoPct = (100 - draft.homeLiveRatioPercent).coerceIn(0, 100)

        StudioSectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("推荐比例透明度", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = StudioTextPrimary)
                Text(
                    text = if (sampleCount > 0) "近 $sampleCount 条实际分布" else "近 100 条实际分布",
                    fontSize = 11.5.sp,
                    color = StudioTextMuted,
                )
            }

            if (sampleCount == 0) {
                Text(
                    text = "尚未采集到推荐样本，返回首页刷新浏览后将自动统计真实视频/直播及平台分布。",
                    fontSize = 12.sp,
                    color = StudioTextMuted,
                    lineHeight = 18.sp,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "视频 ${actualVideoPct}% (目标 ${targetVideoPct}%)",
                            fontSize = 13.sp,
                            color = StudioTextPrimary,
                        )
                        PurpleProgressTrack(fraction = actualVideoPct / 100f)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "直播 ${actualLivePct}% (目标 ${draft.homeLiveRatioPercent}%)",
                            fontSize = 13.sp,
                            color = StudioTextPrimary,
                        )
                        PurpleProgressTrack(fraction = actualLivePct / 100f)
                    }
                }

                val shares = diagSnap?.actualCombinedPlatformShares.orEmpty()
                if (shares.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        shares.forEach { (platformLabel, share) ->
                            val pct = (share * 100.0).roundToInt()
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(StudioPillBg)
                                    .border(0.7.dp, StudioBorderSubtle, RoundedCornerShape(50))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text("$platformLabel $pct%", fontSize = 11.5.sp, color = StudioTextSecondary)
                            }
                        }
                    }
                }
            }
        }

        // 3. Privacy & Learning Controls Card
        StudioSectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("自动学习观看行为", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = StudioTextPrimary)
                Switch(
                    checked = draft.autoLearnBehavior,
                    onCheckedChange = onToggleAutoLearn,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = StudioPurpleFill,
                        uncheckedThumbColor = StudioTextSecondary,
                        uncheckedTrackColor = StudioPillBg,
                    ),
                )
            }

            HorizontalDivider(color = StudioBorderSubtle)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenBlocklist)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.Block, contentDescription = null, tint = StudioTextSecondary, modifier = Modifier.size(18.dp))
                    Text("管理屏蔽名单（作者 / 关键词）", fontSize = 13.5.sp, color = StudioTextPrimary)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(StudioPillBg)
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    ) {
                        Text("$blockedCount 项", fontSize = 11.sp, color = StudioTextSecondary)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = StudioTextMuted, modifier = Modifier.size(18.dp))
                }
            }

            HorizontalDivider(color = StudioBorderSubtle)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClearRecent)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = StudioTextSecondary, modifier = Modifier.size(18.dp))
                    Text("清除近期 3 天兴趣记录", fontSize = 13.5.sp, color = StudioTextPrimary)
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = StudioTextMuted, modifier = Modifier.size(18.dp))
            }

            HorizontalDivider(color = StudioBorderSubtle)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onRequestResetAll)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = StudioDanger, modifier = Modifier.size(18.dp))
                    Text("重置全部兴趣画像", fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = StudioDanger)
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = StudioTextMuted, modifier = Modifier.size(18.dp))
            }
        }

        // 4. Quiet Footer Link for Developer Diagnostics
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "查看本地推荐诊断指标 ›",
                fontSize = 12.sp,
                color = StudioTextMuted,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenDiagnostics)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

// ============================================================================
// Reusable Stitch Dark-Purple Components
// ============================================================================

@Composable
private fun StudioSectionCard(
    modifier: Modifier = Modifier,
    borderColor: Color = StudioBorderSubtle,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(StudioCardBg)
            .border(0.8.dp, borderColor, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        content()
    }
}

@Composable
private fun PlatformWeightBarRow(
    label: String,
    sharePercent: Int,
    config: PlatformWeightConfig,
    onChange: (PlatformWeightConfig) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = label,
                    fontSize = 14.sp,
                    fontWeight = if (config.enabled) FontWeight.Bold else FontWeight.Medium,
                    color = if (config.enabled) StudioTextPrimary else StudioTextMuted,
                )
                if (config.enabled) {
                    Text(
                        text = "$sharePercent%",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = StudioPurpleBright,
                    )
                }
            }
            Switch(
                checked = config.enabled,
                onCheckedChange = { onChange(config.copy(enabled = it)) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = StudioPurpleFill,
                    uncheckedThumbColor = StudioTextSecondary,
                    uncheckedTrackColor = StudioPillBg,
                ),
            )
        }
        AnimatedVisibility(visible = config.enabled) {
            Slider(
                value = config.weight.toFloat(),
                onValueChange = { onChange(config.copy(weight = it.roundToInt())) },
                valueRange = 0f..100f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = StudioPurpleFill,
                    inactiveTrackColor = Color(0xFF252530),
                ),
                modifier = Modifier.height(26.dp),
            )
        }
    }
}

@Composable
private fun CategoryIconTile(
    label: String,
    strength: Int?,
    isFocused: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    iconContent: @Composable () -> Unit,
) {
    val isSelected = (strength ?: -1) > 0
    val isExcluded = strength == 0

    val tileBg by animateColorAsState(
        targetValue = when {
            isExcluded -> Color(0xFF1D1014)
            isFocused -> Color(0xFF1A132B)
            isSelected -> Color(0xFF141120)
            else -> StudioCardBg
        },
        animationSpec = tween(200),
        label = "tileBg",
    )
    val tileBorder by animateColorAsState(
        targetValue = when {
            isFocused -> StudioPurpleBright
            isExcluded -> Color(0x70EF4444)
            isSelected -> Color(0x558B5CF6)
            else -> StudioBorderSubtle
        },
        animationSpec = tween(200),
        label = "tileBorder",
    )

    Box(
        modifier = modifier
            .pressableScale(0.94f)
            .clip(RoundedCornerShape(18.dp))
            .background(tileBg)
            .border(if (isFocused) 1.25.dp else 0.8.dp, tileBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 4.dp),
    ) {
        // Top-right numeric or "排除" badge
        if (strength != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        when {
                            isExcluded -> Color(0xFF2C1A1E)
                            isFocused -> StudioPurpleFill
                            else -> Color(0xFF271E3E)
                        },
                    )
                    .padding(horizontal = 6.dp, vertical = 1.5.dp),
            ) {
                Text(
                    text = if (isExcluded) "排除" else "$strength",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        isExcluded -> Color(0xFFFCA5A5)
                        isFocused -> Color.White
                        else -> StudioPurpleLight
                    },
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            iconContent()
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.Medium,
                color = when {
                    isExcluded -> Color(0xFFFCA5A5)
                    isSelected || isFocused -> StudioTextPrimary
                    else -> StudioTextSecondary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ContextualWeightTunerCard(
    categoryName: String,
    strength: Int?,
    onSetStrength: (Int?) -> Unit,
) {
    val sliderVal = (strength ?: 50).coerceIn(0, 100)
    StudioSectionCard(borderColor = StudioBorderPurple) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (strength == 0) StudioDanger else StudioPurpleBright),
                )
                Text(
                    text = "$categoryName · ${shortStrengthLabel(strength)}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = StudioTextPrimary,
                )
            }
            if (strength != null) {
                Text(
                    text = "恢复未设",
                    fontSize = 11.5.sp,
                    color = StudioTextMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSetStrength(null) }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            } else {
                Text("权重微调", fontSize = 11.5.sp, color = StudioTextMuted)
            }
        }

        // 5 Quick Strength Level Pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                0 to "排除 0",
                25 to "偶尔 25",
                50 to "正常 50",
                75 to "重点 75",
                95 to "核心 95",
            ).forEach { (presetVal, label) ->
                val sel = strength != null && when (presetVal) {
                    0 -> strength == 0
                    25 -> strength in 1..35
                    50 -> strength in 36..62
                    75 -> strength in 63..85
                    else -> strength > 85
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(if (sel) StudioPurpleFill else StudioPillBg)
                        .clickable { onSetStrength(presetVal) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 10.5.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                        color = if (sel) Color.White else StudioTextSecondary,
                        maxLines = 1,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Slider(
                value = sliderVal.toFloat(),
                onValueChange = { onSetStrength(it.roundToInt()) },
                valueRange = 0f..100f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = StudioPurpleFill,
                    inactiveTrackColor = Color(0xFF282834),
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp),
            )
            Text(
                text = if (strength == null) "--" else "$strength",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = StudioPurpleBright,
                modifier = Modifier.width(28.dp),
                textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
private fun CollapsibleAccordionSection(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    val rot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(220),
        label = "accordionRot",
    )
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = StudioTextPrimary)
                Text(subtitle, fontSize = 11.5.sp, color = StudioTextMuted)
            }
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = StudioTextSecondary,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer { rotationZ = rot },
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(
                modifier = Modifier.padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun CompactSliderRow(
    label: String,
    value: Int,
    range: IntRange,
    unit: String,
    onChange: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 12.5.sp, color = StudioTextSecondary)
            Text("$value$unit", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = StudioPurpleLight)
        }
        Slider(
            value = value.coerceIn(range.first, range.last).toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = StudioPurpleFill,
                inactiveTrackColor = Color(0xFF282834),
            ),
            modifier = Modifier.height(26.dp),
        )
    }
}

@Composable
private fun StudioSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = StudioTextPrimary)
            Text(subtitle, fontSize = 11.5.sp, color = StudioTextMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = StudioPurpleFill,
                uncheckedThumbColor = StudioTextSecondary,
                uncheckedTrackColor = StudioPillBg,
            ),
        )
    }
}

@Composable
private fun PurpleProgressTrack(fraction: Float) {
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(7.dp)
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF1F1F29)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(clamped)
                .fillMaxHeight()
                .clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(listOf(StudioPurpleFill, StudioPurpleBright))),
        )
    }
}

@Composable
private fun DiagMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, fontSize = 12.sp, color = StudioTextMuted)
        Spacer(Modifier.width(8.dp))
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = StudioTextPrimary, textAlign = TextAlign.End)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeywordsAndAuthorsDialog(
    draft: RecommendationProfile,
    onUpdateDraft: (RecommendationProfile) -> Unit,
    onDismiss: () -> Unit,
) {
    var includeKw by remember { mutableStateOf("") }
    var excludeKw by remember { mutableStateOf("") }
    var prefAuthor by remember { mutableStateOf("") }
    var blockAuthor by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioCardBg,
        title = { Text("关键词与作者偏好", color = StudioTextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                RuleTagInputSection(
                    title = "喜爱关键词（提高召回与权重）",
                    placeholder = "例如：Kotlin、初音未来、摄影",
                    input = includeKw,
                    onInputChange = { includeKw = it },
                    items = draft.includeKeywords,
                    isDanger = false,
                    onAdd = { v ->
                        onUpdateDraft(draft.copy(includeKeywords = (draft.includeKeywords + v).distinct()))
                        includeKw = ""
                    },
                    onRemove = { v ->
                        onUpdateDraft(draft.copy(includeKeywords = draft.includeKeywords - v))
                    },
                )
                HorizontalDivider(color = StudioBorderSubtle)
                RuleTagInputSection(
                    title = "排除关键词（硬过滤屏蔽）",
                    placeholder = "例如：带货、营销、八卦",
                    input = excludeKw,
                    onInputChange = { excludeKw = it },
                    items = draft.excludeKeywords,
                    isDanger = true,
                    onAdd = { v ->
                        onUpdateDraft(draft.copy(excludeKeywords = (draft.excludeKeywords + v).distinct()))
                        excludeKw = ""
                    },
                    onRemove = { v ->
                        onUpdateDraft(draft.copy(excludeKeywords = draft.excludeKeywords - v))
                    },
                )
                HorizontalDivider(color = StudioBorderSubtle)
                RuleTagInputSection(
                    title = "偏好作者（优先推荐）",
                    placeholder = "输入 UP 主或主播名称",
                    input = prefAuthor,
                    onInputChange = { prefAuthor = it },
                    items = draft.preferredAuthors,
                    isDanger = false,
                    onAdd = { v ->
                        onUpdateDraft(draft.copy(preferredAuthors = (draft.preferredAuthors + v).distinct()))
                        prefAuthor = ""
                    },
                    onRemove = { v ->
                        onUpdateDraft(draft.copy(preferredAuthors = draft.preferredAuthors - v))
                    },
                )
                HorizontalDivider(color = StudioBorderSubtle)
                RuleTagInputSection(
                    title = "屏蔽作者（永久过滤）",
                    placeholder = "输入要屏蔽的作者名称",
                    input = blockAuthor,
                    onInputChange = { blockAuthor = it },
                    items = draft.blockedAuthors,
                    isDanger = true,
                    onAdd = { v ->
                        onUpdateDraft(draft.copy(blockedAuthors = (draft.blockedAuthors + v).distinct()))
                        blockAuthor = ""
                    },
                    onRemove = { v ->
                        onUpdateDraft(draft.copy(blockedAuthors = draft.blockedAuthors - v))
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完成", color = StudioPurpleBright, fontWeight = FontWeight.Bold)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleTagInputSection(
    title: String,
    placeholder: String,
    input: String,
    onInputChange: (String) -> Unit,
    items: List<String>,
    isDanger: Boolean,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = StudioTextSecondary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                placeholder = { Text(placeholder, fontSize = 11.5.sp, color = StudioTextMuted) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = studioTextFieldColors(),
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(StudioPurpleFill)
                    .clickable {
                        val clean = input.trim()
                        if (clean.isNotBlank()) onAdd(clean)
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text("添加", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
        if (items.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items.forEach { tag ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (isDanger) StudioDangerBg else StudioPurpleSoftBg)
                            .clickable { onRemove(tag) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(tag, fontSize = 11.5.sp, color = if (isDanger) Color(0xFFFCA5A5) else StudioPurpleLight)
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = StudioTextSecondary, modifier = Modifier.size(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun studioTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = StudioTextPrimary,
    unfocusedTextColor = StudioTextPrimary,
    focusedBorderColor = StudioPurpleBright,
    unfocusedBorderColor = Color(0x28FFFFFF),
    cursorColor = StudioPurpleBright,
)

private fun shortProfileSubtitle(prof: RecommendationProfile): String {
    if (prof.isDefaultMode) return "端侧持续学习"
    val topCats = prof.positiveVideoCategories().entries
        .sortedByDescending { it.value }
        .take(3)
        .map { it.key }
    return if (topCats.isNotEmpty()) {
        topCats.joinToString(" · ")
    } else {
        prof.description.ifBlank { "自定义推荐方案" }
    }
}

private fun shortStrengthLabel(value: Int?): String = when {
    value == null -> "未设置"
    value == 0 -> "明确排除 0"
    value <= 30 -> "偶尔推荐 $value"
    value <= 60 -> "正常推荐 $value"
    value <= 85 -> "重点推荐 $value"
    else -> "核心兴趣 $value"
}

private fun shortAiModeLabel(mode: AiCalibrationMode): String = when (mode) {
    AiCalibrationMode.OFF -> "关闭"
    AiCalibrationMode.WIFI_ONLY -> "仅Wi-Fi"
    AiCalibrationMode.TOKEN_SAVER -> "省Token"
    AiCalibrationMode.STANDARD -> "标准"
    AiCalibrationMode.DEEP -> "深度"
}

private fun liveInterestIcon(label: String): ImageVector = when (label) {
    "游戏电竞" -> Icons.Rounded.SportsEsports
    "美女" -> Icons.Rounded.AutoAwesome
    "虚拟主播" -> Icons.Rounded.Face
    "音乐电台" -> Icons.Rounded.MusicNote
    "舞蹈才艺" -> Icons.Rounded.Nightlife
    "科技学习" -> Icons.Rounded.School
    "户外美食" -> Icons.Rounded.Restaurant
    "体育赛事" -> Icons.Rounded.SportsBasketball
    else -> Icons.Rounded.Forum
}

private fun categoryIconDrawablePair(index: Int): Pair<Int, Int> = when (index) {
    0 -> R.drawable.ic_algo_cat_00_on to R.drawable.ic_algo_cat_00_off
    1 -> R.drawable.ic_algo_cat_01_on to R.drawable.ic_algo_cat_01_off
    2 -> R.drawable.ic_algo_cat_02_on to R.drawable.ic_algo_cat_02_off
    3 -> R.drawable.ic_algo_cat_03_on to R.drawable.ic_algo_cat_03_off
    4 -> R.drawable.ic_algo_cat_04_on to R.drawable.ic_algo_cat_04_off
    5 -> R.drawable.ic_algo_cat_05_on to R.drawable.ic_algo_cat_05_off
    6 -> R.drawable.ic_algo_cat_06_on to R.drawable.ic_algo_cat_06_off
    7 -> R.drawable.ic_algo_cat_07_on to R.drawable.ic_algo_cat_07_off
    8 -> R.drawable.ic_algo_cat_08_on to R.drawable.ic_algo_cat_08_off
    9 -> R.drawable.ic_algo_cat_09_on to R.drawable.ic_algo_cat_09_off
    10 -> R.drawable.ic_algo_cat_10_on to R.drawable.ic_algo_cat_10_off
    11 -> R.drawable.ic_algo_cat_11_on to R.drawable.ic_algo_cat_11_off
    12 -> R.drawable.ic_algo_cat_12_on to R.drawable.ic_algo_cat_12_off
    13 -> R.drawable.ic_algo_cat_13_on to R.drawable.ic_algo_cat_13_off
    14 -> R.drawable.ic_algo_cat_14_on to R.drawable.ic_algo_cat_14_off
    15 -> R.drawable.ic_algo_cat_15_on to R.drawable.ic_algo_cat_15_off
    16 -> R.drawable.ic_algo_cat_16_on to R.drawable.ic_algo_cat_16_off
    17 -> R.drawable.ic_algo_cat_17_on to R.drawable.ic_algo_cat_17_off
    18 -> R.drawable.ic_algo_cat_18_on to R.drawable.ic_algo_cat_18_off
    19 -> R.drawable.ic_algo_cat_19_on to R.drawable.ic_algo_cat_19_off
    20 -> R.drawable.ic_algo_cat_20_on to R.drawable.ic_algo_cat_20_off
    21 -> R.drawable.ic_algo_cat_21_on to R.drawable.ic_algo_cat_21_off
    22 -> R.drawable.ic_algo_cat_22_on to R.drawable.ic_algo_cat_22_off
    else -> R.drawable.ic_algo_cat_23_on to R.drawable.ic_algo_cat_23_off
}
