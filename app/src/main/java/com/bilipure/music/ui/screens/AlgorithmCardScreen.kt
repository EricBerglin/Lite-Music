package com.bilipure.music.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.bilipure.music.core.ai.BiliAiMusicService
import com.bilipure.music.core.recommendation.AiRecommendationCalibrator
import com.bilipure.music.core.recommendation.AlgorithmCardStore
import com.bilipure.music.core.recommendation.AlgorithmStudioMapper
import com.bilipure.music.core.recommendation.RecommendationProfile
import com.bilipure.music.core.recommendation.RecommendationProfileStore
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/**
 * 「算法工作室」(Algorithm Studio v3) — Stitch "Obsidian Sakura" Single-Page Progressive Redesign.
 *
 * 3-Tier Unified Architecture (all sharing the exact same [RecommendationProfile] schema):
 * - Level 1: Single clean preference Home (AI Hero + Compact Presets + Interest Chips + 4 Grouped Rows)
 * - Level 2: Natural-language AI customization with human-readable preview & explicit confirmation
 * - Level 3: Full Advanced Customization (7 collapsible groups preserving 100% of parameters)
 *
 * Strict UX & Data Guarantees:
 * - Unified Draft / Dirty / Apply model: NO mutations hit active store or running engine until 「应用推荐设置」!
 * - Rotation & Activity-recreation safe via `rememberSaveable` JSON draft persistence.
 * - Version conflict guard if cloud/external updated the active profile during editing.
 * - Supports both Dark Mode (Obsidian Sakura) and Light Mode seamlessly following outer app theme.
 * - ZERO external AI calls on opening Studio; stale AI responses discarded if preset changed mid-flight.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlgorithmCardScreen(
    isInternationalAvailable: Boolean,
    aiMusicService: BiliAiMusicService? = null,
    appPreferences: AppPreferences? = null,
    activeOwnerMid: Long = 0L,
    onOpenAiSettings: () -> Unit = {},
    onBack: () -> Unit,
) {
    val outerPalette = LocalBiliPurePalette.current
    val colors = rememberStudioColors(outerPalette)
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        RecommendationProfileStore.ensureInitialized(context)
        AlgorithmCardStore.ensureInitialized(context)
    }

    val allProfiles by RecommendationProfileStore.profiles.collectAsState()
    val activeProfile by RecommendationProfileStore.activeProfile.collectAsState()

    // Rotation/recreation-safe draft state persisted via rememberSaveable JSON
    val saveJson = remember { Json { ignoreUnknownKeys = true; isLenient = true } }
    var savedDraftJson by rememberSaveable { mutableStateOf("") }
    var baseProfileId by rememberSaveable { mutableStateOf(activeProfile.id) }
    var baseProfileVersion by rememberSaveable { mutableLongStateOf(activeProfile.profileVersion) }

    var draft by remember {
        val restored = if (savedDraftJson.isNotBlank()) {
            runCatching {
                RecommendationProfileStore.parseProfileJson(saveJson.parseToJsonElement(savedDraftJson).jsonObject)
            }.getOrNull()
        } else null
        mutableStateOf(restored ?: activeProfile)
    }

    fun updateDraft(next: RecommendationProfile) {
        draft = next
        savedDraftJson = RecommendationProfileStore.exportProfileJson(next)
    }

    // Keep baseline synced ONLY if user hasn't modified anything yet
    val isDirty = remember(draft, activeProfile) {
        draft.id != activeProfile.id || AlgorithmStudioMapper.hasSemanticChanges(activeProfile, draft)
    }
    LaunchedEffect(activeProfile.id, activeProfile.profileVersion) {
        if (!isDirty) {
            draft = activeProfile
            savedDraftJson = ""
            baseProfileId = activeProfile.id
            baseProfileVersion = activeProfile.profileVersion
        }
    }

    // Stable initial home interest chip ordering (never jumps mid-tap!)
    val homeInterestOrder = remember(draft.id) {
        AlgorithmStudioMapper.initialHomeInterestOrder(draft)
    }

    // Sub-route & bottom sheet navigation state
    var subRouteName by rememberSaveable { mutableStateOf(StudioSubRoute.HOME.name) }
    val subRoute = runCatching { StudioSubRoute.valueOf(subRouteName) }.getOrDefault(StudioSubRoute.HOME)
    fun navigateTo(route: StudioSubRoute) { subRouteName = route.name }

    var showMixRatioSheet by remember { mutableStateOf(false) }
    var showSourcesSheet by remember { mutableStateOf(false) }
    var showStyleSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showUnsavedConfirm by remember { mutableStateOf(false) }
    var showVersionConflictConfirm by remember { mutableStateOf(false) }
    var showFirstTimeGuide by remember {
        mutableStateOf(AlgorithmStudioMapper.shouldShowFirstTimeGuide(context, activeProfile, allProfiles))
    }

    // AI Natural Language state (strictly single-use with generation/id guard against stale responses!)
    var aiInputText by rememberSaveable { mutableStateOf("") }
    var isRunningAi by remember { mutableStateOf(false) }
    var aiRequestGen by remember { mutableIntStateOf(0) }
    var pendingProposal by remember { mutableStateOf<PendingStudioProposal?>(null) }
    var isRunningBias by remember { mutableStateOf(false) }
    var biasReport by remember { mutableStateOf<AiRecommendationCalibrator.BiasAnalysisReport?>(null) }

    // Dialogs
    var showNewProfileDialog by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }
    var saveAsCustomFromDraft by remember { mutableStateOf(false) }
    var renameTargetProfile by remember { mutableStateOf<RecommendationProfile?>(null) }
    var renameText by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonText by remember { mutableStateOf("") }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }

    val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val isAiConfigured = remember(aiMusicService) {
        aiMusicService?.aiRecommendationCalibrator?.isConfigured() == true
    }

    // Match system status & nav bar icons to current light/dark studio palette (without changing global theme!)
    val hostActivity = remember(context) {
        var c = context
        while (c is ContextWrapper) {
            if (c is Activity) break
            c = c.baseContext
        }
        c as? Activity
    }
    LaunchedEffect(hostActivity, colors.isDark) {
        val win = hostActivity?.window ?: return@LaunchedEffect
        val ctrl = WindowCompat.getInsetsController(win, win.decorView)
        ctrl.isAppearanceLightStatusBars = !colors.isDark
        ctrl.isAppearanceLightNavigationBars = !colors.isDark
    }
    DisposableEffect(hostActivity, outerPalette.isDark) {
        onDispose {
            hostActivity?.window?.let { win ->
                val ctrl = WindowCompat.getInsetsController(win, win.decorView)
                ctrl.isAppearanceLightStatusBars = !outerPalette.isDark
                ctrl.isAppearanceLightNavigationBars = !outerPalette.isDark
            }
        }
    }

    fun commitDraftToStore(forceOverwriteOnConflict: Boolean = false) {
        val validation = AlgorithmStudioMapper.validateDraft(draft, isInternationalAvailable)
        if (!validation.isValid) {
            Toast.makeText(context, validation.errorMessage ?: "当前配置无效", Toast.LENGTH_LONG).show()
            if (validation.needsEnableVideoSource || validation.needsEnableLiveSource) {
                showSourcesSheet = true
            }
            return
        }
        // Version conflict guard: if activeProfile changed externally while editing
        val hasVersionConflict = !forceOverwriteOnConflict &&
            activeProfile.id == baseProfileId &&
            activeProfile.profileVersion != baseProfileVersion
        if (hasVersionConflict) {
            showVersionConflictConfirm = true
            return
        }

        // Single atomic save + runtime sync + clean return (no duplicate writes!)
        if (isDirty) {
            RecommendationProfileStore.saveProfile(context, draft, activate = true)
            aiMusicService?.unifiedRecommendationEngine?.interestManager?.isLearningPaused = !draft.autoLearnBehavior
            savedDraftJson = ""
            Toast.makeText(context, "推荐设置已更新", Toast.LENGTH_SHORT).show()
        }
        onBack()
    }

    fun requestExitStudio() {
        if (subRoute != StudioSubRoute.HOME) {
            navigateTo(StudioSubRoute.HOME)
            return
        }
        if (isDirty) {
            showUnsavedConfirm = true
        } else {
            onBack()
        }
    }

    // Unified Android system back handling (identical to top back arrow!)
    BackHandler { requestExitStudio() }

    fun triggerRealAiCustomization(promptText: String) {
        val clean = promptText.trim()
        if (clean.isBlank()) {
            Toast.makeText(context, "请先告诉 AI 你想看什么内容", Toast.LENGTH_SHORT).show()
            return
        }
        val svc = aiMusicService
        if (svc == null || !svc.aiRecommendationCalibrator.isConfigured()) {
            Toast.makeText(context, "尚未配置 AI API Key，可先使用下方快捷预设或前往配置", Toast.LENGTH_SHORT).show()
            return
        }
        if (isRunningAi) return
        val reqGen = ++aiRequestGen
        val draftSnapshot = draft
        isRunningAi = true
        scope.launch {
            try {
                val res = svc.aiRecommendationCalibrator.generateProfileFromNaturalLanguage(clean, draftSnapshot)
                isRunningAi = false
                // Discard stale AI result if user switched profile or triggered a newer request!
                if (reqGen != aiRequestGen || draft.id != draftSnapshot.id) return@launch
                res.onSuccess { prop ->
                    val sanitized = AlgorithmStudioMapper.sanitizeAiProposalForDraft(draft, prop)
                    pendingProposal = PendingStudioProposal(
                        headline = prop.summary,
                        proposedProfile = sanitized,
                        isLocalPreset = false,
                        fallbackLines = prop.changesSummary,
                    )
                }.onFailure { err ->
                    // Never clear user's existing draft on AI failure!
                    Toast.makeText(context, err.message ?: "AI 生成失败，已保留你当前的设置", Toast.LENGTH_SHORT).show()
                }
            } catch (e: CancellationException) {
                isRunningAi = false
                throw e
            }
        }
    }

    // Route Dispatcher
    when (subRoute) {
        StudioSubRoute.ALL_INTERESTS -> AllInterestsPickerScreen(
            draft = draft,
            colors = colors,
            navBottomPad = navBottomPad,
            onUpdateDraft = ::updateDraft,
            onBack = { navigateTo(StudioSubRoute.HOME) },
        )

        StudioSubRoute.ALL_PRESETS -> AllPresetsManagerScreen(
            allProfiles = allProfiles,
            activeProfileId = activeProfile.id,
            draft = draft,
            colors = colors,
            navBottomPad = navBottomPad,
            onPreviewProfile = { prof ->
                // Preview in draft ONLY — never overwrites active store until Apply!
                aiRequestGen++ // invalidate any in-flight AI request for previous profile
                isRunningAi = false
                updateDraft(prof)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                navigateTo(StudioSubRoute.HOME)
            },
            onRequestCreateNew = {
                saveAsCustomFromDraft = false
                newProfileName = ""
                showNewProfileDialog = true
            },
            onSaveDraftAsCustom = {
                saveAsCustomFromDraft = true
                newProfileName = "${draft.name}（自定义）"
                showNewProfileDialog = true
            },
            onDuplicate = { sourceId ->
                RecommendationProfileStore.duplicateProfile(context, sourceId)?.let { created ->
                    updateDraft(created)
                    Toast.makeText(context, "已复制为「${created.name}」", Toast.LENGTH_SHORT).show()
                }
            },
            onRenameCustom = { prof ->
                renameTargetProfile = prof
                renameText = prof.name
            },
            onDeleteCustom = { id ->
                if (RecommendationProfileStore.deleteCustomProfile(context, id)) {
                    updateDraft(RecommendationProfileStore.activeProfile.value)
                    Toast.makeText(context, "已删除自定义方案", Toast.LENGTH_SHORT).show()
                }
            },
            onRestorePreset = { id ->
                // Restores preset parameters cleanly without touching user interest history!
                RecommendationProfileStore.restorePresetDefaults(context, id)?.let { restored ->
                    updateDraft(restored)
                    Toast.makeText(context, "已恢复预设默认参数（未清除你的兴趣画像）", Toast.LENGTH_SHORT).show()
                }
            },
            onUndo = { id ->
                RecommendationProfileStore.undoLastChange(context, id)?.let { undone ->
                    updateDraft(undone)
                    Toast.makeText(context, "已撤销上次保存的修改", Toast.LENGTH_SHORT).show()
                }
            },
            onExport = { prof ->
                val exported = RecommendationProfileStore.exportProfileJson(prof)
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("mikumiku_algorithm_profile", exported))
                Toast.makeText(context, "方案 JSON 已复制（不含隐私与密钥）", Toast.LENGTH_SHORT).show()
            },
            onRequestImport = {
                importJsonText = ""
                showImportDialog = true
            },
            onBack = { navigateTo(StudioSubRoute.HOME) },
        )

        StudioSubRoute.DISLIKES_RULES -> DislikesAndRulesScreen(
            draft = draft,
            appPreferences = appPreferences,
            activeOwnerMid = activeOwnerMid,
            colors = colors,
            navBottomPad = navBottomPad,
            onUpdateDraft = ::updateDraft,
            onBack = { navigateTo(StudioSubRoute.HOME) },
        )

        StudioSubRoute.INTEREST_PROFILE -> InterestProfileScreen(
            draft = draft,
            aiMusicService = aiMusicService,
            colors = colors,
            navBottomPad = navBottomPad,
            onUpdateDraft = ::updateDraft,
            onOpenRules = { navigateTo(StudioSubRoute.DISLIKES_RULES) },
            onOpenDiagnostics = { showDiagnosticsDialog = true },
            onBack = { navigateTo(StudioSubRoute.HOME) },
        )

        StudioSubRoute.ADVANCED -> AdvancedCustomizationScreen(
            draft = draft,
            isInternationalAvailable = isInternationalAvailable,
            aiMusicService = aiMusicService,
            isRunningBias = isRunningBias,
            colors = colors,
            navBottomPad = navBottomPad,
            onUpdateDraft = ::updateDraft,
            onRunBiasAnalysis = {
                val svc = aiMusicService
                if (svc == null || !svc.aiRecommendationCalibrator.isConfigured()) {
                    Toast.makeText(context, "请先配置 AI API Key 再运行偏差分析", Toast.LENGTH_SHORT).show()
                } else if (!isRunningBias) {
                    isRunningBias = true
                    scope.launch {
                        val snap = svc.unifiedRecommendationEngine.interestManager.buildProfileSnapshot(draft)
                        val res = svc.aiRecommendationCalibrator.analyzeRecommendationBias(draft, snap)
                        isRunningBias = false
                        res.onSuccess { biasReport = it }
                            .onFailure { Toast.makeText(context, it.message ?: "偏差分析失败", Toast.LENGTH_SHORT).show() }
                    }
                }
            },
            onOpenInterests = { navigateTo(StudioSubRoute.ALL_INTERESTS) },
            onOpenRules = { navigateTo(StudioSubRoute.DISLIKES_RULES) },
            onOpenSources = { showSourcesSheet = true },
            onOpenPresets = { navigateTo(StudioSubRoute.ALL_PRESETS) },
            onOpenDiagnostics = { showDiagnosticsDialog = true },
            onBack = { navigateTo(StudioSubRoute.HOME) },
        )

        StudioSubRoute.HOME -> {
            // Compute real interest summary ONLY from local memory (zero network/AI calls!)
            val interestSnapshot = remember(aiMusicService, draft.id) {
                aiMusicService?.unifiedRecommendationEngine?.interestManager?.buildProfileSnapshot(draft)
            }
            val interestHeadline = remember(interestSnapshot) {
                AlgorithmStudioMapper.interestHeadlineSummary(interestSnapshot)
            }
            val validation = remember(draft, isInternationalAvailable) {
                AlgorithmStudioMapper.validateDraft(draft, isInternationalAvailable)
            }
            // Show active/draft preset + 2 popular presets on Home (clean 3-card Stitch strip!)
            val homePresets = remember(allProfiles, draft.id) {
                val prioritizedIds = listOf(
                    draft.id,
                    RecommendationProfile.PRESET_DEFAULT_ID,
                    RecommendationProfile.PRESET_STUDY_ID,
                    RecommendationProfile.PRESET_ACG_ID,
                    RecommendationProfile.PRESET_EXPLORE_ID,
                ).distinct()
                prioritizedIds.mapNotNull { id -> allProfiles.firstOrNull { it.id == id } }.take(3)
            }

            Box(modifier = Modifier.fillMaxSize().studioBackdrop(colors)) {
                Column(modifier = Modifier.fillMaxSize()) {
                    StudioTopHeader(
                        title = "算法工作室",
                        colors = colors,
                        onBack = ::requestExitStudio,
                        trailing = {
                            Box {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .pressableScale(0.92f)
                                        .clip(CircleShape)
                                        .clickable { showOverflowMenu = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "更多选项", tint = colors.textPrimary, modifier = Modifier.size(22.dp))
                                }
                                DropdownMenu(
                                    expanded = showOverflowMenu,
                                    onDismissRequest = { showOverflowMenu = false },
                                    containerColor = colors.elevated,
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("全部推荐方案", color = colors.textPrimary, fontSize = 14.sp) },
                                        onClick = { showOverflowMenu = false; navigateTo(StudioSubRoute.ALL_PRESETS) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("另存为自定义方案", color = colors.textPrimary, fontSize = 14.sp) },
                                        onClick = {
                                            showOverflowMenu = false
                                            saveAsCustomFromDraft = true
                                            newProfileName = "${draft.name}（自定义）"
                                            showNewProfileDialog = true
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("撤销上次修改", color = if (RecommendationProfileStore.canUndo(draft.id)) colors.accent else colors.textMuted, fontSize = 14.sp) },
                                        enabled = RecommendationProfileStore.canUndo(draft.id),
                                        onClick = {
                                            showOverflowMenu = false
                                            RecommendationProfileStore.undoLastChange(context, draft.id)?.let {
                                                updateDraft(it)
                                                Toast.makeText(context, "已撤销上次修改", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("配置 AI API Key", color = colors.textSecondary, fontSize = 13.5.sp) },
                                        onClick = { showOverflowMenu = false; onOpenAiSettings() },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("开发者诊断信息", color = colors.textMuted, fontSize = 13.sp) },
                                        onClick = { showOverflowMenu = false; showDiagnosticsDialog = true },
                                    )
                                }
                            }
                        },
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .imePadding()
                            .padding(horizontal = 18.dp)
                            .padding(top = 6.dp, bottom = 108.dp + navBottomPad),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        // Optional Lightweight First-Time Guide (skippable, never blocks!)
                        AnimatedVisibility(visible = showFirstTimeGuide) {
                            TonalCard(colors = colors, containerColor = colors.aiCardBg, contentPadding = PaddingValues(16.dp)) {
                                Text("让推荐更懂你", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                Text(
                                    "挑几个喜欢的标签，或者直接告诉 AI 你最近想看什么，不用理解任何复杂参数。",
                                    fontSize = 13.sp,
                                    color = colors.textSecondary,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(colors.accent)
                                            .clickable {
                                                AlgorithmStudioMapper.markFirstTimeGuideDismissed(context)
                                                showFirstTimeGuide = false
                                                navigateTo(StudioSubRoute.ALL_INTERESTS)
                                            }
                                            .padding(horizontal = 16.dp, vertical = 9.dp),
                                    ) {
                                        Text("选择兴趣", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.onAccent)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(colors.elevated)
                                            .clickable {
                                                AlgorithmStudioMapper.markFirstTimeGuideDismissed(context)
                                                showFirstTimeGuide = false
                                            }
                                            .padding(horizontal = 14.dp, vertical = 9.dp),
                                    ) {
                                        Text("直接使用智能推荐", fontSize = 13.sp, color = colors.textSecondary)
                                    }
                                }
                            }
                        }

                        // Section 1: Stitch AI Natural Language Customization Hero Card
                        TonalCard(colors = colors, containerColor = colors.aiCardBg, contentPadding = PaddingValues(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Icon(com.bilipure.music.ui.components.DeepSeekIcons.Whale, contentDescription = null, tint = colors.accent, modifier = Modifier.size(19.dp))
                                    Text("今天想看点什么？", fontSize = 16.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                }
                                if (!isAiConfigured) {
                                    Text(
                                        text = "配置 AI >",
                                        fontSize = 12.sp,
                                        color = colors.accent,
                                        modifier = Modifier.clickable(onClick = onOpenAiSettings).padding(vertical = 2.dp),
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.elevated)
                                    .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    if (aiInputText.isEmpty()) {
                                        Text(
                                            text = if (isAiConfigured) "告诉 AI 你的喜好，比如：最近想学编程，减少娱乐…" else "未配置 AI 时仍可使用下方本地预设与全部设置…",
                                            fontSize = 13.5.sp,
                                            color = colors.textMuted,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    BasicTextField(
                                        value = aiInputText,
                                        onValueChange = { aiInputText = it },
                                        textStyle = TextStyle(color = colors.textPrimary, fontSize = 14.sp, lineHeight = 20.sp),
                                        cursorBrush = SolidColor(colors.accent),
                                        maxLines = 4,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .pressableScale(0.92f)
                                        .clip(CircleShape)
                                        .background(if (aiInputText.isNotBlank() && isAiConfigured) colors.accent else colors.accentSoft)
                                        .clickable(enabled = !isRunningAi) {
                                            if (!isAiConfigured) {
                                                Toast.makeText(context, "未配置 AI API Key，请先在右上角配置或使用下方快捷预设", Toast.LENGTH_SHORT).show()
                                            } else {
                                                triggerRealAiCustomization(aiInputText)
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isRunningAi) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = colors.onAccent, strokeWidth = 2.dp)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowUpward,
                                            contentDescription = "发送给 AI",
                                            tint = if (aiInputText.isNotBlank() && isAiConfigured) colors.onAccent else colors.accent,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                            }

                            // Single horizontal row of compact local quick-intent pills (explicitly marked local!)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(AlgorithmStudioMapper.LOCAL_QUICK_INTENTS, key = { it.id }) { intent ->
                                    Box(
                                        modifier = Modifier
                                            .height(34.dp)
                                            .pressableScale(0.95f)
                                            .clip(RoundedCornerShape(50))
                                            .background(colors.elevated)
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val patched = intent.patch(draft)
                                                pendingProposal = PendingStudioProposal(
                                                    headline = intent.subtitle,
                                                    proposedProfile = patched,
                                                    isLocalPreset = true,
                                                    fallbackLines = intent.humanChanges,
                                                )
                                            }
                                            .padding(horizontal = 13.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(intent.label, fontSize = 12.5.sp, color = colors.textSecondary, maxLines = 1)
                                    }
                                }
                            }
                        }

                        // Section 2: My Recommendation Presets (3 compact Stitch cards + "全部 >")
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("我的推荐方案", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { navigateTo(StudioSubRoute.ALL_PRESETS) }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("全部", fontSize = 13.sp, color = colors.textSecondary)
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                homePresets.forEach { prof ->
                                    val selected = prof.id == draft.id
                                    val cardBg by animateColorAsState(
                                        targetValue = if (selected) colors.aiCardBg else colors.card,
                                        animationSpec = tween(200),
                                        label = "presetCardBg",
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 104.dp)
                                            .pressableScale(0.96f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(cardBg)
                                            .border(if (selected) 1.2.dp else 0.7.dp, if (selected) colors.accentBorder else colors.hairline, RoundedCornerShape(16.dp))
                                            .clickable {
                                                if (prof.id != draft.id) {
                                                    aiRequestGen++ // cancel/ignore stale AI generation from prior profile
                                                    isRunningAi = false
                                                    updateDraft(prof)
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            }
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = concisePresetTitle(prof),
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (selected) {
                                                Icon(Icons.Rounded.CheckCircle, contentDescription = "已选", tint = colors.accent, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = concisePresetSubtitle(prof),
                                            fontSize = 11.5.sp,
                                            color = colors.textSecondary,
                                            lineHeight = 16.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        // Section 3: What Do You Like? (Stitch 2-row 4-col sleek pill grid)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("你喜欢什么？", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                Text("点选想多看的内容，再次点击取消", fontSize = 12.sp, color = colors.textMuted)
                            }

                            val row1 = homeInterestOrder.take(4)
                            val row2 = homeInterestOrder.drop(4).take(3)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row1.forEach { catKey ->
                                    HomeQuickInterestChip(
                                        label = AlgorithmStudioMapper.shortCategoryDisplayName(catKey),
                                        selected = (draft.videoCategoryStrengths[catKey] ?: 0) > 0,
                                        blocked = draft.videoCategoryStrengths[catKey] == 0,
                                        colors = colors,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            updateDraft(AlgorithmStudioMapper.toggleSimpleVideoCategory(draft, catKey))
                                        },
                                    )
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row2.forEach { catKey ->
                                    HomeQuickInterestChip(
                                        label = AlgorithmStudioMapper.shortCategoryDisplayName(catKey),
                                        selected = (draft.videoCategoryStrengths[catKey] ?: 0) > 0,
                                        blocked = draft.videoCategoryStrengths[catKey] == 0,
                                        colors = colors,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            updateDraft(AlgorithmStudioMapper.toggleSimpleVideoCategory(draft, catKey))
                                        },
                                    )
                                }
                                // 8th slot: "更多 +" -> opens Stitch redesigned All Interests screen
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .pressableScale(0.95f)
                                        .clip(RoundedCornerShape(50))
                                        .border(0.9.dp, colors.hairline, RoundedCornerShape(50))
                                        .clickable { navigateTo(StudioSubRoute.ALL_INTERESTS) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("更多 +", fontSize = 13.sp, color = colors.textSecondary, maxLines = 1)
                                }
                            }
                        }

                        // Section 4: Unified Preference Group (4 sleek rows in 1 tonal card)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("推荐偏好", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            TonalCard(colors = colors, contentPadding = PaddingValues(0.dp)) {
                                StudioPreferenceRow(
                                    icon = Icons.Rounded.PlayCircleOutline,
                                    title = "视频与直播",
                                    valueText = AlgorithmStudioMapper.mixSummaryLabel(draft),
                                    colors = colors,
                                    onClick = { showMixRatioSheet = true },
                                )
                                HorizontalDivider(color = colors.hairline, modifier = Modifier.padding(horizontal = 18.dp))
                                StudioPreferenceRow(
                                    icon = Icons.Rounded.Devices,
                                    title = "内容来源",
                                    valueText = AlgorithmStudioMapper.sourcesSummaryLabel(draft, isInternationalAvailable),
                                    colors = colors,
                                    onClick = { showSourcesSheet = true },
                                )
                                HorizontalDivider(color = colors.hairline, modifier = Modifier.padding(horizontal = 18.dp))
                                StudioPreferenceRow(
                                    icon = Icons.Rounded.Tune,
                                    title = "推荐风格",
                                    valueText = AlgorithmStudioMapper.styleDisplayName(draft.strictness),
                                    colors = colors,
                                    onClick = { showStyleSheet = true },
                                )
                                HorizontalDivider(color = colors.hairline, modifier = Modifier.padding(horizontal = 18.dp))
                                val ruleCount = draft.blockedAuthors.size + draft.excludeKeywords.size + draft.excludedVideoCategories().size
                                StudioPreferenceRow(
                                    icon = Icons.Rounded.VisibilityOff,
                                    title = "不感兴趣",
                                    valueText = if (ruleCount > 0) "已屏蔽 $ruleCount 项" else "管理屏蔽内容",
                                    colors = colors,
                                    onClick = { navigateTo(StudioSubRoute.DISLIKES_RULES) },
                                )
                            }
                        }

                        // Section 5: Insights & Advanced Power Controls (1 clean grouped card)
                        TonalCard(colors = colors, contentPadding = PaddingValues(0.dp)) {
                            StudioPreferenceRow(
                                icon = Icons.Rounded.Insights,
                                title = "我的兴趣画像",
                                valueText = "",
                                subtitle = interestHeadline,
                                colors = colors,
                                onClick = { navigateTo(StudioSubRoute.INTEREST_PROFILE) },
                            )
                            HorizontalDivider(color = colors.hairline, modifier = Modifier.padding(horizontal = 18.dp))
                            StudioPreferenceRow(
                                icon = Icons.Rounded.Tune,
                                title = "高级自定义",
                                valueText = "",
                                subtitle = "精细控制时长、冷却、AI 校准与参数",
                                colors = colors,
                                onClick = { navigateTo(StudioSubRoute.ADVANCED) },
                            )
                        }

                        // Non-blocking warning banner if draft has e.g. 0-weight enabled platforms
                        validation.warningMessage?.let { warn ->
                            Text(warn, fontSize = 12.sp, color = colors.textMuted)
                        }
                    }
                }

                // Bottom Sticky Action Area (clear visual distinction between dirty vs clean state)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, colors.bg.copy(alpha = 0.94f), colors.bg)))
                        .padding(horizontal = 18.dp)
                        .padding(top = 16.dp, bottom = 14.dp + navBottomPad),
                ) {
                    val ctaEnabled = !isDirty || validation.isValid
                    val ctaBg = when {
                        !ctaEnabled -> colors.elevated
                        isDirty -> colors.accent
                        else -> colors.card
                    }
                    val ctaFg = when {
                        !ctaEnabled -> colors.textMuted
                        isDirty -> colors.onAccent
                        else -> colors.textPrimary
                    }
                    val ctaText = when {
                        !validation.isValid -> validation.errorMessage ?: "请检查内容来源设置"
                        isDirty -> "应用推荐设置"
                        else -> "完成"
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .pressableScale(0.97f)
                            .clip(RoundedCornerShape(50))
                            .background(ctaBg)
                            .border(if (!isDirty && ctaEnabled) 0.9.dp else 0.dp, colors.hairline, RoundedCornerShape(50))
                            .clickable(enabled = ctaEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                commitDraftToStore()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(ctaText, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ctaFg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    // ==================== Bottom Sheets ====================

    if (showMixRatioSheet) {
        MixRatioBottomSheet(
            draft = draft,
            colors = colors,
            onUpdateDraft = ::updateDraft,
            onDismiss = { showMixRatioSheet = false },
        )
    }

    if (showSourcesSheet) {
        ContentSourcesBottomSheet(
            draft = draft,
            isInternationalAvailable = isInternationalAvailable,
            colors = colors,
            onUpdateDraft = ::updateDraft,
            onDismiss = { showSourcesSheet = false },
        )
    }

    if (showStyleSheet) {
        StyleSelectorBottomSheet(
            draft = draft,
            colors = colors,
            onSelectStyle = { style -> updateDraft(AlgorithmStudioMapper.applyStyle(draft, style)) },
            onDismiss = { showStyleSheet = false },
        )
    }

    pendingProposal?.let { prop ->
        val diffLines = remember(draft, prop.proposedProfile) {
            AlgorithmStudioMapper.buildDiffLines(draft, prop.proposedProfile)
        }
        AiProposalBottomSheet(
            headline = prop.headline,
            isLocalPreset = prop.isLocalPreset,
            diffLines = diffLines,
            fallbackSummaryLines = prop.fallbackLines,
            colors = colors,
            onReadjust = { pendingProposal = null },
            onAdopt = {
                updateDraft(prop.proposedProfile)
                pendingProposal = null
                aiInputText = ""
                Toast.makeText(context, "已采纳到当前草稿，点击「应用推荐设置」生效", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { pendingProposal = null },
        )
    }

    // ==================== Dialogs ====================

    if (showUnsavedConfirm) {
        AlertDialog(
            onDismissRequest = { showUnsavedConfirm = false },
            containerColor = colors.card,
            title = { Text("要保存这次调整吗？", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("你有尚未应用的推荐设置修改，退出后草稿不会被保存。", color = colors.textSecondary, fontSize = 13.5.sp) },
            confirmButton = {
                TextButton(onClick = { showUnsavedConfirm = false; commitDraftToStore() }) {
                    Text("应用设置", color = colors.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showUnsavedConfirm = false
                        savedDraftJson = ""
                        draft = activeProfile
                        onBack()
                    }) { Text("放弃修改", color = colors.danger) }
                    TextButton(onClick = { showUnsavedConfirm = false }) { Text("继续编辑", color = colors.textSecondary) }
                }
            },
        )
    }

    if (showVersionConflictConfirm) {
        AlertDialog(
            onDismissRequest = { showVersionConflictConfirm = false },
            containerColor = colors.card,
            title = { Text("检测到配置已在其他位置更新", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("编辑期间云端或其他页面更新了当前方案，是否仍用你的本地草稿覆盖？", color = colors.textSecondary, fontSize = 13.5.sp) },
            confirmButton = {
                TextButton(onClick = { showVersionConflictConfirm = false; commitDraftToStore(forceOverwriteOnConflict = true) }) {
                    Text("使用本地草稿", color = colors.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showVersionConflictConfirm = false
                    updateDraft(activeProfile)
                    baseProfileVersion = activeProfile.profileVersion
                }) { Text("改用最新配置", color = colors.textSecondary) }
            },
        )
    }

    if (showNewProfileDialog) {
        AlertDialog(
            onDismissRequest = { showNewProfileDialog = false },
            containerColor = colors.card,
            title = { Text(if (saveAsCustomFromDraft) "另存为自定义方案" else "新建推荐方案", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newProfileName,
                    onValueChange = { newProfileName = it },
                    singleLine = true,
                    placeholder = { Text("输入方案名称，例如：深夜编程", color = colors.textMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.hairline,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val created = RecommendationProfileStore.createProfile(
                        context = context,
                        name = newProfileName,
                        base = if (saveAsCustomFromDraft) draft else null,
                    )
                    updateDraft(created)
                    baseProfileId = created.id
                    baseProfileVersion = created.profileVersion
                    showNewProfileDialog = false
                    Toast.makeText(context, "已创建方案「${created.name}」", Toast.LENGTH_SHORT).show()
                }) { Text("创建", color = colors.accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showNewProfileDialog = false }) { Text("取消", color = colors.textSecondary) }
            },
        )
    }

    renameTargetProfile?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTargetProfile = null },
            containerColor = colors.card,
            title = { Text("重命名方案", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.hairline,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = renameText.trim()
                    if (clean.isNotBlank()) {
                        val updated = target.copy(name = clean.take(20))
                        RecommendationProfileStore.saveProfile(context, updated, activate = (target.id == activeProfile.id))
                        if (draft.id == target.id) updateDraft(draft.copy(name = clean.take(20)))
                    }
                    renameTargetProfile = null
                }) { Text("保存", color = colors.accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { renameTargetProfile = null }) { Text("取消", color = colors.textSecondary) }
            },
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = colors.card,
            title = { Text("导入推荐方案 JSON", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = importJsonText,
                    onValueChange = { importJsonText = it },
                    maxLines = 6,
                    placeholder = { Text("粘贴导出的方案 JSON…", color = colors.textMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.hairline,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    RecommendationProfileStore.importProfileJson(context, importJsonText)
                        .onSuccess { imported ->
                            updateDraft(imported)
                            showImportDialog = false
                            Toast.makeText(context, "已导入方案「${imported.name}」", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure { Toast.makeText(context, it.message ?: "JSON 格式无效", Toast.LENGTH_SHORT).show() }
                }) { Text("导入", color = colors.accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("取消", color = colors.textSecondary) }
            },
        )
    }

    biasReport?.let { report ->
        AlertDialog(
            onDismissRequest = { biasReport = null },
            containerColor = colors.card,
            title = { Text(report.headline, color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    report.insights.forEach { Text("• $it", color = colors.textSecondary, fontSize = 13.sp) }
                    if (report.suggestedChanges.isNotEmpty()) {
                        HorizontalDivider(color = colors.hairline)
                        report.suggestedChanges.forEach { Text("→ $it", color = colors.accent, fontSize = 12.5.sp) }
                    }
                }
            },
            confirmButton = {
                if (report.suggestedProfile != null) {
                    TextButton(onClick = {
                        updateDraft(report.suggestedProfile)
                        biasReport = null
                        Toast.makeText(context, "已将校准建议写入草稿", Toast.LENGTH_SHORT).show()
                    }) { Text("采纳建议", color = colors.accent, fontWeight = FontWeight.Bold) }
                } else {
                    TextButton(onClick = { biasReport = null }) { Text("知道了", color = colors.accent) }
                }
            },
            dismissButton = {
                if (report.suggestedProfile != null) {
                    TextButton(onClick = { biasReport = null }) { Text("关闭", color = colors.textSecondary) }
                }
            },
        )
    }

    if (showDiagnosticsDialog) {
        val diag = remember(aiMusicService, draft) {
            aiMusicService?.unifiedRecommendationEngine?.diagnosticsSnapshot(draft)
        }
        AlertDialog(
            onDismissRequest = { showDiagnosticsDialog = false },
            containerColor = colors.card,
            title = { Text("开发者推荐诊断信息", color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("方案 ID：${draft.id}", color = colors.textSecondary, fontSize = 12.5.sp)
                    Text("引擎模式：${if (draft.isDefaultMode) "DEFAULT" else "EXPLICIT_CUSTOM"} / ${draft.strictness.name}", color = colors.textSecondary, fontSize = 12.5.sp)
                    Text("首页/竖屏/横屏直播比：${draft.homeLiveRatioPercent}% / ${draft.verticalLiveRatioPercent}% / ${draft.landscapeLiveRatioPercent}%", color = colors.textSecondary, fontSize = 12.5.sp)
                    Text("帖子 AI 独立授权：${if (draft.postAiCalibrationEnabled) "开启" else "关闭"}（${draft.aiCalibrationMode.name}）", color = colors.textSecondary, fontSize = 12.5.sp)
                    if (diag != null) {
                        HorizontalDivider(color = colors.hairline)
                        Text("去重拦截：${diag.dedupFilteredCount} · 规则过滤：${diag.hardFilteredCount}", color = colors.textMuted, fontSize = 12.sp)
                        Text("AI 今日调用：${diag.aiMetrics?.totalCallsToday ?: 0} · 缓存命中：${diag.aiMetrics?.cacheHits ?: 0}", color = colors.textMuted, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDiagnosticsDialog = false }) { Text("关闭", color = colors.accent) }
            },
        )
    }
}

private data class PendingStudioProposal(
    val headline: String,
    val proposedProfile: RecommendationProfile,
    val isLocalPreset: Boolean,
    val fallbackLines: List<String>,
)

@Composable
private fun HomeQuickInterestChip(
    label: String,
    selected: Boolean,
    blocked: Boolean,
    colors: StudioColors,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        targetValue = when {
            blocked -> colors.dangerSoft
            selected -> colors.accentSoft
            else -> colors.card
        },
        animationSpec = tween(180),
        label = "homeChipBg",
    )
    Row(
        modifier = modifier
            .height(38.dp)
            .pressableScale(0.95f)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(
                width = if (selected || blocked) 0.9.dp else 0.dp,
                color = if (blocked) colors.danger.copy(alpha = 0.4f) else if (selected) colors.accentBorder else Color.Transparent,
                shape = RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = "已选", tint = colors.accent, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(3.dp))
        }
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (blocked) colors.danger else if (selected) colors.accent else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun concisePresetTitle(prof: RecommendationProfile): String = when (prof.id) {
    RecommendationProfile.PRESET_DEFAULT_ID -> "智能推荐"
    RecommendationProfile.PRESET_ACG_ID -> "二次元"
    RecommendationProfile.PRESET_EXPLORE_ID -> "发现新内容"
    else -> prof.name
}

private fun concisePresetSubtitle(prof: RecommendationProfile): String = when (prof.id) {
    RecommendationProfile.PRESET_DEFAULT_ID -> "根据你的喜好自动调整"
    RecommendationProfile.PRESET_STUDY_ID -> "更多知识与实用内容"
    RecommendationProfile.PRESET_ACG_ID -> "动漫、番剧与相关创作"
    RecommendationProfile.PRESET_EXPLORE_ID -> "探索更多没看过的领域"
    else -> prof.description.ifBlank { AlgorithmStudioMapper.mixSummaryLabel(prof) }
}
