package com.bilipure.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LivePlatformVisualStyle
import com.bilipure.music.core.recommendation.RecommendationProfileStore
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.ui.screens.MikuAvatarBadge
import com.bilipure.music.ui.screens.MikuSession
import com.bilipure.music.ui.theme.AppThemeFamily
import com.bilipure.music.ui.theme.AppThemeId
import com.bilipure.music.ui.theme.BiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
internal data class MikuDrawerTokens(
    val isDark: Boolean,
    val backdrop: Color,
    val backdropTopTint: Color,
    val rimHighlight: Color,
    val hairline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val iconMono: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentBorder: Color,
    val algoGradStart: Color,
    val algoGradEnd: Color,
    val algoPillBg: Color,
    val sheetBg: Color,
    val sheetCard: Color,
)

internal fun resolveDrawerTokens(outerPalette: BiliPurePalette): MikuDrawerTokens {
    val isDark = outerPalette.isDark
    val isSunnyBlue = !isDark && outerPalette.brandAccent == com.bilipure.music.ui.theme.VideoFloorColors.SunnyAccent
    val isNonPinkCustom = outerPalette.isAccentVariant && outerPalette.accent != Color(0xFFFF5C93)
    val customAccent = if (isSunnyBlue) com.bilipure.music.ui.theme.VideoFloorColors.SunnyAccent else if (isNonPinkCustom) outerPalette.accent else null
    return if (isDark) {
        val accent = customAccent ?: Color(0xFFFF5C93)
        MikuDrawerTokens(
            isDark = true,
            backdrop = Color(0xF20D0D13),
            backdropTopTint = accent.copy(alpha = 0.08f),
            rimHighlight = Color(0x24FFFFFF),
            hairline = Color(0x14FFFFFF),
            textPrimary = Color(0xFFF5F5F7),
            textSecondary = Color(0xFFA0A0AE),
            textMuted = Color(0xFF727282),
            iconMono = Color(0xFFE6E6EE),
            accent = accent,
            accentSoft = accent.copy(alpha = 0.16f),
            accentBorder = accent.copy(alpha = 0.45f),
            algoGradStart = if (customAccent == null) Color(0xFF281520) else Color(0xFF1A1E2A),
            algoGradEnd = Color(0xFF15141C),
            algoPillBg = accent.copy(alpha = 0.18f),
            sheetBg = Color(0xFF13131A),
            sheetCard = Color(0xFF1C1C26),
        )
    } else {
        val accent = customAccent ?: Color(0xFF1D8BFF)
        MikuDrawerTokens(
            isDark = false,
            backdrop = Color(0xF7F4F9FF),
            backdropTopTint = accent.copy(alpha = 0.08f),
            rimHighlight = Color(0x221D8BFF),
            hairline = Color(0x161D8BFF),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF475569),
            textMuted = Color(0xFF7B8CA3),
            iconMono = Color(0xFF1E293B),
            accent = accent,
            accentSoft = accent.copy(alpha = 0.12f),
            accentBorder = accent.copy(alpha = 0.40f),
            algoGradStart = Color(0xFFE3F1FF),
            algoGradEnd = Color(0xFFF7FBFF),
            algoPillBg = accent.copy(alpha = 0.13f),
            sheetBg = Color(0xFFF4F9FF),
            sheetCard = Color.White,
        )
    }
}

/**
 * Stitch-Redesigned MikuMiku 2nd-Floor Personal Hub Side Drawer (Obsidian Sakura / Light Adaptive).
 *
 * 6-Section Clean Hierarchy (zero nested card soup, single focal brand card):
 * 1. Account Header (MikuMiku identity strictly isolated from Bilibili/Twitch)
 * 2. Featured Brand Card — 「算法工作室」 showing live active profile from [RecommendationProfileStore]
 * 3. Customizable 「常用功能」 4x2 borderless monochrome grid + drag/accessible Editor
 * 4. 「直播平台」 4-column brand circles (reusing [LivePlatformVisualStyle] + real live count badges)
 * 5. 「探索更多」 borderless single-column tools list
 * 6. Fixed Bottom Utility Bar (「设置」 / 「深色模式」 / 「首页布局」) above system gesture insets
 */
@Composable
fun MikuMoreDrawer(
    outerPalette: BiliPurePalette,
    drawerPaletteForAvatar: BiliPurePalette,
    isDrawerVisible: Boolean,
    preferences: AppPreferences?,
    isDoubleColumn: Boolean,
    showFollowedLiveCapsules: Boolean,
    availableLivePlatforms: List<LivePlatform>,
    selectedLivePlatform: LivePlatform,
    isOnLivePage: Boolean,
    liveCountByPlatform: Map<LivePlatform, Int>,
    availableActionIds: Set<String>,
    unreadBadgeText: String? = null,
    onCloseDrawer: () -> Unit,
    onOpenMikuProfile: () -> Unit,
    onOpenMessageCenter: () -> Unit = {},
    onOpenAlgorithmCard: () -> Unit,
    onExecuteAction: (String) -> Unit,
    onSelectLivePlatform: (LivePlatform) -> Unit,
    onOpenLiveHall: () -> Unit,
    onOpenSettings: () -> Unit,
    onSetDoubleColumn: (Boolean) -> Unit,
    onSetShowFollowedLiveCapsules: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appCtx = context.applicationContext
    val haptic = LocalHapticFeedback.current
    val tokens = remember(outerPalette) { resolveDrawerTokens(outerPalette) }

    val activeProfile by RecommendationProfileStore.activeProfile.collectAsState()
    val savedQuickIdsFlow = preferences?.drawerQuickActionIds
    val savedQuickIds = if (savedQuickIdsFlow != null) savedQuickIdsFlow.collectAsState().value else null
    val currentThemeFlow = preferences?.themeId
    val currentThemeId = if (currentThemeFlow != null) currentThemeFlow.collectAsState().value else outerPalette.id
    val videoSunnyFlow = preferences?.videoSunnyMode
    val isVideoSunnyMode = if (videoSunnyFlow != null) {
        videoSunnyFlow.collectAsState().value
    } else {
        com.bilipure.music.ui.theme.LocalVideoSunnyMode.current
    }

    val quickActions = remember(savedQuickIds, availableActionIds) {
        MikuDrawerActionRegistry.resolveQuickActions(savedQuickIds, availableActionIds)
    }
    val pinnedQuickIdSet = remember(quickActions) { quickActions.map { it.stableId }.toSet() }
    val exploreItems = remember(pinnedQuickIdSet, availableActionIds) {
        MikuDrawerActionRegistry.resolveExploreItems(pinnedQuickIdSet, availableActionIds)
    }

    // MikuMiku account snapshot (strictly MikuMiku identity, never mixing Bilibili/Twitch!)
    val mikuFlow by MikuSession.snapshotFlow.collectAsState()
    var mikuSnap by remember { mutableStateOf(mikuFlow ?: MikuSession.peekCachedSnapshot()) }
    LaunchedEffect(isDrawerVisible, mikuFlow) {
        if (mikuFlow != null) {
            mikuSnap = mikuFlow
        } else if (isDrawerVisible) {
            mikuSnap = withContext(Dispatchers.IO) { MikuSession.cachedSnapshot(appCtx) }
        }
    }

    var showQuickEditor by remember { mutableStateOf(false) }
    var showLayoutSheet by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var showAllPlatformsSheet by remember { mutableStateOf(false) }

    val drawerShape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)
    val primaryLiveRow = remember(availableLivePlatforms) {
        val primaryOrder = listOf(LivePlatform.BILIBILI, LivePlatform.HUYA, LivePlatform.DOUYU, LivePlatform.ACFUN)
        primaryOrder.filter { it in availableLivePlatforms }.ifEmpty { availableLivePlatforms.take(4) }
    }
    val extraLivePlatforms = remember(availableLivePlatforms, primaryLiveRow) {
        availableLivePlatforms.filterNot { it in primaryLiveRow }
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(drawerShape)
            .then(
                if (tokens.isDark) {
                    Modifier.background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xF6050507),
                                Color(0xF30E0E14),
                                Color(0xF01B1A24),
                            ),
                        ),
                    )
                } else {
                    Modifier.background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xF7E4F2FF),
                                Color(0xF7F3F9FF),
                                Color(0xFAFFFFFF),
                            ),
                        ),
                    )
                },
            )
            .background(
                Brush.radialGradient(
                    colors = listOf(tokens.backdropTopTint, Color.Transparent),
                    center = Offset(120f, 140f),
                    radius = 620f,
                ),
            )
            .border(width = 0.75.dp, color = tokens.rimHighlight, shape = drawerShape),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Scrollable Main Body (Sections 1..5)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .statusBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                // 1. Account Header (X-inspired minimal profile row)
                MikuDrawerAccountHeader(
                    snap = mikuSnap,
                    tokens = tokens,
                    avatarPalette = drawerPaletteForAvatar,
                    unreadBadgeText = unreadBadgeText,
                    onProfileClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCloseDrawer()
                        onOpenMikuProfile()
                    },
                    onMessageClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCloseDrawer()
                        onOpenMessageCenter()
                    },
                    onSettingsClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCloseDrawer()
                        onOpenSettings()
                    },
                )

                // 2. Single Focal Brand Card — 「算法工作室」
                MikuAlgorithmEntryCard(
                    activeProfileName = activeProfile.name,
                    tokens = tokens,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCloseDrawer()
                        onOpenAlgorithmCard()
                    },
                )

                // 3. Customizable 「常用功能」 Borderless 4x2 Grid
                MikuQuickActionGrid(
                    actions = quickActions,
                    tokens = tokens,
                    onEditClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showQuickEditor = true
                    },
                    onActionClick = { spec ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCloseDrawer()
                        onExecuteAction(spec.stableId)
                    },
                )

                HorizontalDivider(color = tokens.hairline, thickness = 0.6.dp)

                // 4. 「直播平台」 4-Column Brand Circles + 「全部 >」
                MikuLivePlatformSection(
                    primaryPlatforms = primaryLiveRow,
                    hasExtraPlatforms = extraLivePlatforms.isNotEmpty(),
                    selectedPlatform = selectedLivePlatform,
                    isOnLivePage = isOnLivePage,
                    liveCountByPlatform = liveCountByPlatform,
                    tokens = tokens,
                    onPlatformClick = { plat ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCloseDrawer()
                        onSelectLivePlatform(plat)
                    },
                    onAllClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (extraLivePlatforms.isNotEmpty()) {
                            showAllPlatformsSheet = true
                        } else {
                            onCloseDrawer()
                            onOpenLiveHall()
                        }
                    },
                )

                if (exploreItems.isNotEmpty()) {
                    HorizontalDivider(color = tokens.hairline, thickness = 0.6.dp)

                    // 5. 「探索更多」 Borderless Single-Column List
                    MikuExploreSection(
                        items = exploreItems,
                        tokens = tokens,
                        onItemClick = { spec ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCloseDrawer()
                            onExecuteAction(spec.stableId)
                        },
                    )
                }

                Spacer(Modifier.height(6.dp))
            }

            // 6. Fixed Bottom Utility Bar (Independent of Scroll, respects NavigationBars Insets!)
            MikuDrawerBottomTools(
                tokens = tokens,
                isDarkActive = !isVideoSunnyMode,
                onSettingsClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCloseDrawer()
                    onOpenSettings()
                },
                onThemeClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showThemeSheet = true
                },
                onLayoutClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showLayoutSheet = true
                },
            )
        }
    }

    // Sub-Sheets (Quick Action Editor, Layout Sheet, Theme Mode Sheet, All Live Platforms Sheet)
    if (showQuickEditor) {
        MikuQuickActionEditorSheet(
            initialSelectedIds = quickActions.map { it.stableId },
            availableIds = availableActionIds,
            tokens = tokens,
            onDismiss = { showQuickEditor = false },
            onSave = { nextIds ->
                preferences?.setDrawerQuickActionIds(nextIds)
                showQuickEditor = false
            },
            onRestoreDefault = {
                preferences?.resetDrawerQuickActionIds()
            },
        )
    }

    if (showLayoutSheet) {
        MikuDrawerLayoutSheet(
            isDoubleColumn = isDoubleColumn,
            showFollowedLiveCapsules = showFollowedLiveCapsules,
            tokens = tokens,
            onSelectDoubleColumn = onSetDoubleColumn,
            onToggleLiveCapsules = onSetShowFollowedLiveCapsules,
            onDismiss = { showLayoutSheet = false },
        )
    }

    if (showThemeSheet && preferences != null) {
        MikuDrawerThemeSheet(
            currentThemeId = currentThemeId,
            isVideoSunnyMode = isVideoSunnyMode,
            tokens = tokens,
            onSelectVideoSunnyMode = { sunny ->
                preferences.setVideoSunnyMode(sunny)
                showThemeSheet = false
            },
            onSelectTheme = { next ->
                preferences.setTheme(next)
                showThemeSheet = false
            },
            onDismiss = { showThemeSheet = false },
        )
    }

    if (showAllPlatformsSheet) {
        MikuAllLivePlatformsSheet(
            platforms = availableLivePlatforms,
            liveCountByPlatform = liveCountByPlatform,
            tokens = tokens,
            onSelectPlatform = { plat ->
                showAllPlatformsSheet = false
                onCloseDrawer()
                onSelectLivePlatform(plat)
            },
            onOpenLiveHall = {
                showAllPlatformsSheet = false
                onCloseDrawer()
                onOpenLiveHall()
            },
            onDismiss = { showAllPlatformsSheet = false },
        )
    }
}

// =========================================================================
// Section 1: Minimalist Account Header
// =========================================================================

@Composable
private fun MikuDrawerAccountHeader(
    snap: com.bilipure.music.ui.screens.Snapshot?,
    tokens: MikuDrawerTokens,
    avatarPalette: BiliPurePalette,
    unreadBadgeText: String? = null,
    onProfileClick: () -> Unit,
    onMessageClick: () -> Unit = {},
    onSettingsClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onProfileClick)
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (snap != null) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .border(1.3.dp, tokens.accentBorder, CircleShape)
                        .padding(2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    MikuAvatarBadge(
                        avatarPath = snap.avatarPath,
                        size = 48.dp,
                        cornerRadius = 24.dp,
                        palette = avatarPalette,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = snap.nickname,
                        color = tokens.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "查看个人主页",
                            color = tokens.textSecondary,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = tokens.textMuted,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(tokens.accentSoft)
                        .border(1.dp, tokens.accentBorder, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = "登录 MikuMiku",
                        tint = tokens.accent,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = "登录 MikuMiku",
                        color = tokens.textPrimary,
                        fontSize = 17.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    Text(
                        text = "登录后管理你的个人数据",
                        color = tokens.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .pressableScale(0.92f)
                    .clip(CircleShape)
                    .clickable(onClick = onMessageClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Outlined.MailOutline,
                    contentDescription = "消息通知",
                    tint = tokens.iconMono,
                    modifier = Modifier.size(21.dp),
                )
                if (!unreadBadgeText.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 5.dp, end = 4.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(tokens.accent),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .pressableScale(0.92f)
                    .clip(CircleShape)
                    .clickable(onClick = onSettingsClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "设置",
                    tint = tokens.iconMono,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

// =========================================================================
// Section 2: Single Featured Brand Card — 「算法工作室」
// =========================================================================

@Composable
private fun MikuAlgorithmEntryCard(
    activeProfileName: String,
    tokens: MikuDrawerTokens,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 96.dp)
            .pressableScale(0.97f)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(tokens.algoGradStart, tokens.algoGradEnd)))
            .border(0.85.dp, tokens.accentBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = DeepSeekIcons.Whale,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "算法工作室",
                        color = tokens.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = tokens.textSecondary,
                    modifier = Modifier.size(19.dp),
                )
            }

            Text(
                text = "你的推荐，由你决定",
                color = tokens.textSecondary,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(tokens.algoPillBg)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "当前方案 · ${activeProfileName.ifBlank { "默认智能推荐" }}",
                    color = tokens.accent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// =========================================================================
// Section 3: Customizable Borderless 4x2 Quick Action Grid
// =========================================================================

@Composable
private fun MikuQuickActionGrid(
    actions: List<MikuDrawerActionSpec>,
    tokens: MikuDrawerTokens,
    onEditClick: () -> Unit,
    onActionClick: (MikuDrawerActionSpec) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "常用功能",
                color = tokens.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "编辑",
                color = tokens.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onEditClick)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            )
        }

        if (actions.isEmpty()) {
            Text(
                text = "暂未添加常用功能，点击右上角「编辑」自由定制",
                color = tokens.textMuted,
                fontSize = 12.5.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onEditClick)
                    .padding(vertical = 8.dp),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                actions.chunked(4).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        rowItems.forEach { spec ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .pressableScale(0.94f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onActionClick(spec) }
                                    .padding(vertical = 8.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Icon(
                                    imageVector = spec.icon,
                                    contentDescription = spec.title,
                                    tint = tokens.iconMono,
                                    modifier = Modifier.size(24.dp),
                                )
                                Text(
                                    text = spec.title,
                                    color = tokens.textSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        repeat((4 - rowItems.size).coerceAtLeast(0)) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// Section 4: Multi-Platform Live Brand Circles
// =========================================================================

@Composable
private fun MikuLivePlatformSection(
    primaryPlatforms: List<LivePlatform>,
    hasExtraPlatforms: Boolean,
    selectedPlatform: LivePlatform,
    isOnLivePage: Boolean,
    liveCountByPlatform: Map<LivePlatform, Int>,
    tokens: MikuDrawerTokens,
    onPlatformClick: (LivePlatform) -> Unit,
    onAllClick: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "直播平台",
                color = tokens.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onAllClick)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (hasExtraPlatforms) "全部平台" else "全部",
                    color = tokens.textSecondary,
                    fontSize = 12.5.sp,
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = tokens.textMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            primaryPlatforms.forEach { plat ->
                val style = remember(plat) { LivePlatformVisualStyle.of(plat) }
                val liveCount = liveCountByPlatform[plat] ?: 0
                val isSelected = isOnLivePage && selectedPlatform == plat
                val shortLabel = when (plat) {
                    LivePlatform.BILIBILI -> "B站"
                    LivePlatform.HUYA -> "虎牙"
                    LivePlatform.DOUYU -> "斗鱼"
                    LivePlatform.ACFUN -> "A站"
                    else -> plat.displayName
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .pressableScale(0.94f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onPlatformClick(plat) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(style.brandColor.copy(alpha = if (tokens.isDark) 0.92f else 0.95f))
                                .then(
                                    if (isSelected) {
                                        Modifier.border(2.dp, tokens.textPrimary, CircleShape)
                                    } else Modifier,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            val letterTint = if (plat == LivePlatform.DOUYU) Color(0xFF1F1602) else Color.White
                            Text(
                                text = style.shortBadge,
                                color = letterTint,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }

                        if (liveCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 4.dp, y = (-3).dp)
                                    .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                                    .clip(CircleShape)
                                    .background(tokens.accent)
                                    .border(1.4.dp, tokens.backdrop, CircleShape)
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (liveCount > 99) "99+" else liveCount.toString(),
                                    color = Color.White,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    Text(
                        text = shortLabel,
                        color = if (isSelected) tokens.textPrimary else tokens.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
            }
            repeat((4 - primaryPlatforms.size).coerceAtLeast(0)) {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

// =========================================================================
// Section 5: 「探索更多」 Borderless Single-Column List
// =========================================================================

@Composable
private fun MikuExploreSection(
    items: List<MikuDrawerActionSpec>,
    tokens: MikuDrawerTokens,
    onItemClick: (MikuDrawerActionSpec) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "探索更多",
            color = tokens.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 6.dp),
        )

        items.forEach { spec ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .pressableScale(0.98f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onItemClick(spec) }
                    .padding(horizontal = 2.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = spec.icon,
                    contentDescription = spec.title,
                    tint = tokens.iconMono,
                    modifier = Modifier.size(21.dp),
                )
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = spec.title,
                        color = tokens.textPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (spec.subtitle.isNotBlank()) {
                        Text(
                            text = spec.subtitle,
                            color = tokens.textMuted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = tokens.textMuted,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

// =========================================================================
// Section 6: Fixed Bottom Utility Bar
// =========================================================================

@Composable
private fun MikuDrawerBottomTools(
    tokens: MikuDrawerTokens,
    isDarkActive: Boolean,
    onSettingsClick: () -> Unit,
    onThemeClick: () -> Unit,
    onLayoutClick: () -> Unit,
) {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = tokens.hairline, thickness = 0.6.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = navBottom + 10.dp, start = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DrawerBottomToolItem(
                icon = Icons.Outlined.Settings,
                label = "设置",
                tint = tokens.iconMono,
                labelColor = tokens.textSecondary,
                onClick = onSettingsClick,
                modifier = Modifier.weight(1f),
            )
            DrawerBottomToolItem(
                icon = if (isDarkActive) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                label = if (isDarkActive) "暗夜黑粉" else "晴天白蓝",
                tint = tokens.accent,
                labelColor = tokens.accent,
                onClick = onThemeClick,
                modifier = Modifier.weight(1f),
            )
            DrawerBottomToolItem(
                icon = Icons.Outlined.GridView,
                label = "首页布局",
                tint = tokens.iconMono,
                labelColor = tokens.textSecondary,
                onClick = onLayoutClick,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DrawerBottomToolItem(
    icon: ImageVector,
    label: String,
    tint: Color,
    labelColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .pressableScale(0.94f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
        Text(text = label, color = labelColor, fontSize = 11.5.sp, maxLines = 1)
    }
}

// =========================================================================
// Sheet 1: Custom Quick Action Editor (Drag + Accessible ↑/↓ + Restore Default)
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MikuQuickActionEditorSheet(
    initialSelectedIds: List<String>,
    availableIds: Set<String>,
    tokens: MikuDrawerTokens,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
    onRestoreDefault: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val rowHeightPx = with(density) { 52.dp.toPx() }
    var draftIds by remember(initialSelectedIds) { mutableStateOf(initialSelectedIds) }
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragAccumY by remember { mutableFloatStateOf(0f) }

    val selectedSpecs = remember(draftIds, availableIds) {
        MikuDrawerActionRegistry.resolveQuickActions(draftIds, availableIds)
    }
    val candidates = remember(draftIds, availableIds) {
        MikuDrawerActionRegistry.availableCandidates(draftIds, availableIds)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tokens.sheetBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header: Cancel | Title | Restore Default + Save
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "取消",
                    color = tokens.textSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
                Text(
                    text = "自定义常用功能 (${draftIds.size}/${MikuDrawerActionRegistry.MAX_QUICK_ACTIONS})",
                    color = tokens.textPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tokens.accent)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSave(draftIds)
                        }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text("保存", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // My Quick Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("我的常用功能（长按拖动或点箭头排序）", color = tokens.textSecondary, fontSize = 12.5.sp)
                    Text(
                        text = "恢复默认",
                        color = tokens.accent,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRestoreDefault()
                                draftIds = MikuDrawerActionRegistry.DEFAULT_QUICK_IDS.filter { it in availableIds }
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }

                if (selectedSpecs.isEmpty()) {
                    Text(
                        text = "已清空常用功能，可从下方添加最多 8 个入口",
                        color = tokens.textMuted,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        selectedSpecs.forEachIndexed { index, spec ->
                            val isDragging = draggingIndex == index
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        if (isDragging) {
                                            scaleX = 1.02f
                                            scaleY = 1.02f
                                        }
                                    }
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isDragging) tokens.accentSoft else tokens.sheetCard)
                                    .border(
                                        width = if (isDragging) 1.dp else 0.5.dp,
                                        color = if (isDragging) tokens.accent else tokens.hairline,
                                        shape = RoundedCornerShape(12.dp),
                                    )
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                // Long-press drag handle
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = "拖动排序",
                                    tint = tokens.textMuted,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .pointerInput(spec.stableId, index, draftIds.size) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    draggingIndex = index
                                                    dragAccumY = 0f
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragAccumY += dragAmount.y
                                                    if (dragAccumY >= rowHeightPx * 0.75f && draggingIndex in 0 until draftIds.lastIndex) {
                                                        val target = draggingIndex + 1
                                                        draftIds = MikuDrawerActionRegistry.moveQuickId(draftIds, draggingIndex, target)
                                                        draggingIndex = target
                                                        dragAccumY = 0f
                                                    } else if (dragAccumY <= -rowHeightPx * 0.75f && draggingIndex > 0) {
                                                        val target = draggingIndex - 1
                                                        draftIds = MikuDrawerActionRegistry.moveQuickId(draftIds, draggingIndex, target)
                                                        draggingIndex = target
                                                        dragAccumY = 0f
                                                    }
                                                },
                                                onDragEnd = { draggingIndex = -1; dragAccumY = 0f },
                                                onDragCancel = { draggingIndex = -1; dragAccumY = 0f },
                                            )
                                        },
                                )
                                Icon(spec.icon, contentDescription = null, tint = tokens.iconMono, modifier = Modifier.size(19.dp))
                                Text(
                                    text = spec.title,
                                    color = tokens.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f),
                                )
                                // Accessible Up/Down buttons
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = index > 0) {
                                            draftIds = MikuDrawerActionRegistry.moveQuickId(draftIds, index, index - 1)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.KeyboardArrowUp,
                                        contentDescription = "上移",
                                        tint = if (index > 0) tokens.textSecondary else tokens.textMuted.copy(alpha = 0.3f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = index < selectedSpecs.lastIndex) {
                                            draftIds = MikuDrawerActionRegistry.moveQuickId(draftIds, index, index + 1)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "下移",
                                        tint = if (index < selectedSpecs.lastIndex) tokens.textSecondary else tokens.textMuted.copy(alpha = 0.3f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            draftIds = MikuDrawerActionRegistry.removeQuickId(draftIds, spec.stableId)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "移除", tint = tokens.textMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = tokens.hairline, thickness = 0.6.dp)

                // More available actions to add
                Text("更多可添加功能", color = tokens.textSecondary, fontSize = 12.5.sp)
                val canAddMore = draftIds.size < MikuDrawerActionRegistry.MAX_QUICK_ACTIONS
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    candidates.forEach { spec ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(tokens.sheetCard)
                                .border(0.5.dp, tokens.hairline, RoundedCornerShape(12.dp))
                                .clickable(enabled = canAddMore) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    draftIds = MikuDrawerActionRegistry.addQuickId(draftIds, spec.stableId)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(spec.icon, contentDescription = null, tint = tokens.iconMono, modifier = Modifier.size(19.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(spec.title, color = tokens.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                if (spec.subtitle.isNotBlank()) {
                                    Text(spec.subtitle, color = tokens.textMuted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "添加",
                                tint = if (canAddMore) tokens.accent else tokens.textMuted.copy(alpha = 0.35f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

// =========================================================================
// Sheet 2: Home Layout Settings Sheet (Single/Double Schematic + Live Capsules)
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MikuDrawerLayoutSheet(
    isDoubleColumn: Boolean,
    showFollowedLiveCapsules: Boolean,
    tokens: MikuDrawerTokens,
    onSelectDoubleColumn: (Boolean) -> Unit,
    onToggleLiveCapsules: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tokens.sheetBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("首页布局设置", color = tokens.textPrimary, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)

            Text("视频推荐排版", color = tokens.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LayoutSchematicCard(
                    title = "单列预览",
                    subtitle = "大封面自动预览",
                    selected = !isDoubleColumn,
                    isDouble = false,
                    tokens = tokens,
                    onClick = {
                        if (isDoubleColumn) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectDoubleColumn(false)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                LayoutSchematicCard(
                    title = "双列瀑布流",
                    subtitle = "一次浏览更多视频",
                    selected = isDoubleColumn,
                    isDouble = true,
                    tokens = tokens,
                    onClick = {
                        if (!isDoubleColumn) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectDoubleColumn(true)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            HorizontalDivider(color = tokens.hairline, thickness = 0.6.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("显示关注直播胶囊", color = tokens.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "在推荐与帖子页顶部展示正在直播的关注主播；关闭后将停止独立后台刷新。",
                        color = tokens.textMuted,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = showFollowedLiveCapsules,
                    onCheckedChange = { enabled ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleLiveCapsules(enabled)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = tokens.accent,
                        uncheckedThumbColor = tokens.textMuted,
                        uncheckedTrackColor = tokens.sheetCard,
                    ),
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun LayoutSchematicCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    isDouble: Boolean,
    tokens: MikuDrawerTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .pressableScale(0.97f)
            .clip(shape)
            .background(if (selected) tokens.accentSoft else tokens.sheetCard)
            .border(
                width = if (selected) 1.4.dp else 0.7.dp,
                color = if (selected) tokens.accent else tokens.hairline,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Mini wireframe schematic
        val blockColor = if (selected) tokens.accent.copy(alpha = 0.35f) else tokens.textMuted.copy(alpha = 0.22f)
        if (!isDouble) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().height(54.dp)) {
                Box(Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(6.dp)).background(blockColor))
                Box(Modifier.fillMaxWidth(0.7f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(blockColor))
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().height(54.dp)) {
                repeat(2) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(6.dp)).background(blockColor))
                        Box(Modifier.fillMaxWidth(0.8f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(blockColor))
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(title, color = tokens.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = tokens.textMuted, fontSize = 11.sp)
            }
            if (selected) {
                Box(
                    modifier = Modifier.size(20.dp).clip(CircleShape).background(tokens.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                }
            }
        }
    }
}

// =========================================================================
// Sheet 3: Theme Mode Sheet (Wired Directly to Global AppPreferences.themeId)
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MikuDrawerThemeSheet(
    currentThemeId: AppThemeId,
    isVideoSunnyMode: Boolean,
    tokens: MikuDrawerTokens,
    onSelectVideoSunnyMode: (Boolean) -> Unit,
    onSelectTheme: (AppThemeId) -> Unit,
    onDismiss: () -> Unit,
) {
    val family = remember(currentThemeId) { AppThemeFamily.of(currentThemeId) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tokens.sheetBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("二楼视频区外观", color = tokens.textPrimary, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
            Text("覆盖视频首页、直播、帖子、搜索、侧边栏、算法工作室、个人主页与评论区", color = tokens.textMuted, fontSize = 12.sp)

            val videoModes = listOf(
                Triple(false, "暗夜模式（黑粉色）", "深邃暗黑底色 · 樱花粉点缀，夜间沉浸观感"),
                Triple(true, "晴天模式（白蓝色）", "晴空白蓝渐变 · 晴空蓝点缀，白天清爽通透"),
            )
            videoModes.forEach { (sunny, title, desc) ->
                val selected = isVideoSunnyMode == sunny
                val previewBg = if (sunny) Color(0xFFEAF4FF) else Color(0xFF0E0E14)
                val previewDot = if (sunny) Color(0xFF1D8BFF) else Color(0xFFFF5C93)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) tokens.accentSoft else tokens.sheetCard)
                        .border(if (selected) 1.2.dp else 0.6.dp, if (selected) tokens.accent else tokens.hairline, RoundedCornerShape(14.dp))
                        .clickable { onSelectVideoSunnyMode(sunny) }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(previewBg)
                            .border(1.2.dp, previewDot, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(previewDot),
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, color = tokens.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(desc, color = tokens.textMuted, fontSize = 12.sp)
                    }
                    if (selected) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(20.dp))
                    }
                }
            }

            HorizontalDivider(color = tokens.hairline, thickness = 0.6.dp, modifier = Modifier.padding(vertical = 4.dp))
            Text("一楼音乐区明暗", color = tokens.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val musicOptions = listOf(
                    family.lightTheme to "音乐浅色",
                    family.darkTheme to "音乐深色",
                )
                musicOptions.forEach { (targetTheme, title) ->
                    val selected = currentThemeId == targetTheme
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) tokens.accentSoft else tokens.sheetCard)
                            .border(if (selected) 1.dp else 0.6.dp, if (selected) tokens.accent else tokens.hairline, RoundedCornerShape(12.dp))
                            .clickable { onSelectTheme(targetTheme) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(title, color = if (selected) tokens.accent else tokens.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

// =========================================================================
// Sheet 4: All Live Platforms Sheet (Includes International Twitch / YouTube when available)
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MikuAllLivePlatformsSheet(
    platforms: List<LivePlatform>,
    liveCountByPlatform: Map<LivePlatform, Int>,
    tokens: MikuDrawerTokens,
    onSelectPlatform: (LivePlatform) -> Unit,
    onOpenLiveHall: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tokens.sheetBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("全部直播平台", color = tokens.textPrimary, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "进入直播大厅 >",
                    color = tokens.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable(onClick = onOpenLiveHall).padding(4.dp),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                platforms.forEach { plat ->
                    val style = remember(plat) { LivePlatformVisualStyle.of(plat) }
                    val liveCount = liveCountByPlatform[plat] ?: 0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.sheetCard)
                            .border(0.6.dp, tokens.hairline, RoundedCornerShape(14.dp))
                            .clickable { onSelectPlatform(plat) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier.size(36.dp).clip(CircleShape).background(style.brandColor),
                            contentAlignment = Alignment.Center,
                        ) {
                            val fg = if (plat == LivePlatform.DOUYU) Color(0xFF1F1602) else Color.White
                            Text(style.shortBadge, color = fg, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(plat.displayName, color = tokens.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                            if (liveCount > 0) {
                                Text("$liveCount 位关注主播正在直播", color = tokens.accent, fontSize = 12.sp)
                            }
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = tokens.textMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
