package com.bilipure.music.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Nightlife
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TheaterComedy
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.ai.BiliAiMusicService
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.posts.PostAiCalibrator
import com.bilipure.music.core.recommendation.AiCalibrationMode
import com.bilipure.music.core.recommendation.AiRecommendationCalibrator
import com.bilipure.music.core.recommendation.AlgorithmCardStore
import com.bilipure.music.core.recommendation.AlgorithmStudioMapper
import com.bilipure.music.core.recommendation.PlatformWeightConfig
import com.bilipure.music.core.recommendation.RecommendationProfile
import com.bilipure.music.core.recommendation.RecommendationProfileStore
import com.bilipure.music.core.recommendation.RecommendationStrictness
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.ui.theme.BiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Stitch "Obsidian Sakura" Adaptive Token System supporting BOTH Dark Mode and Light Mode,
 * while automatically honoring non-default user theme accents (Mint Teal, Sky Blue, White Red, etc.).
 */
@Immutable
internal data class StudioColors(
    val isDark: Boolean,
    val bg: Color,
    val card: Color,
    val elevated: Color,
    val aiCardBg: Color,
    val pillBg: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentBorder: Color,
    val onAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val hairline: Color,
    val danger: Color,
    val dangerSoft: Color,
    val success: Color,
)

@Composable
internal fun rememberStudioColors(outerPalette: BiliPurePalette): StudioColors = remember(outerPalette) {
    resolveStudioColors(outerPalette)
}

internal fun resolveStudioColors(outerPalette: BiliPurePalette): StudioColors {
    val isDark = outerPalette.isDark
    val isSunnyBlue = !isDark && outerPalette.brandAccent == com.bilipure.music.ui.theme.VideoFloorColors.SunnyAccent
    val isNonPinkCustom = outerPalette.isAccentVariant && outerPalette.accent != Color(0xFFFF5C93)
    val customAccent = if (isSunnyBlue) com.bilipure.music.ui.theme.VideoFloorColors.SunnyAccent else if (isNonPinkCustom) outerPalette.accent else null
    return if (isDark) {
        val accent = customAccent ?: Color(0xFFFF6B9D)
        StudioColors(
            isDark = true,
            bg = Color(0xFF0B0B0F),
            card = Color(0xFF16161D),
            elevated = Color(0xFF1E1E28),
            aiCardBg = if (customAccent == null) Color(0xFF1A141A) else Color(0xFF181822),
            pillBg = Color(0xFF1E1E28),
            accent = accent,
            accentSoft = accent.copy(alpha = 0.14f),
            accentBorder = accent.copy(alpha = 0.55f),
            onAccent = Color(0xFF180810),
            textPrimary = Color(0xFFF5F5F7),
            textSecondary = Color(0xFFA2A2AE),
            textMuted = Color(0xFF70707E),
            hairline = Color(0x12FFFFFF),
            danger = Color(0xFFFF6B7A),
            dangerSoft = Color(0x22FF5C70),
            success = Color(0xFF4ADE80),
        )
    } else {
        val accent = customAccent ?: Color(0xFF1D8BFF)
        StudioColors(
            isDark = false,
            bg = Color(0xFFF4F9FF),
            card = Color(0xFFFFFFFF),
            elevated = Color(0xFFEAF3FE),
            aiCardBg = Color(0xFFE6F2FF),
            pillBg = Color(0xFFEAF3FE),
            accent = accent,
            accentSoft = accent.copy(alpha = 0.12f),
            accentBorder = accent.copy(alpha = 0.42f),
            onAccent = Color.White,
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF475569),
            textMuted = Color(0xFF7B8CA3),
            hairline = Color(0x181D8BFF),
            danger = Color(0xFFE54865),
            dangerSoft = Color(0x1AE54865),
            success = Color(0xFF16A34A),
        )
    }
}

internal fun Modifier.studioBackdrop(colors: StudioColors): Modifier =
    this.background(com.bilipure.music.ui.theme.videoFloorVerticalGradient(!colors.isDark))

internal enum class StudioSubRoute {
    HOME,
    ALL_PRESETS,
    ALL_INTERESTS,
    INTEREST_PROFILE,
    ADVANCED,
    DISLIKES_RULES,
}

// =========================================================================
// Shared Stitch Tonal Primitives
// =========================================================================

@Composable
internal fun StudioTopHeader(
    title: String,
    colors: StudioColors,
    onBack: () -> Unit,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .pressableScale(0.92f)
                .clip(CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回",
                tint = colors.textPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
        Text(
            text = title,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(modifier = Modifier.heightIn(min = 42.dp), contentAlignment = Alignment.CenterEnd) {
            if (trailing != null) trailing() else Spacer(Modifier.width(42.dp))
        }
    }
}

@Composable
internal fun TonalCard(
    colors: StudioColors,
    modifier: Modifier = Modifier,
    containerColor: Color = colors.card,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(containerColor)
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
internal fun StudioPreferenceRow(
    icon: ImageVector,
    title: String,
    valueText: String,
    colors: StudioColors,
    subtitle: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = colors.accent,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = colors.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (valueText.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = valueText,
                fontSize = 13.sp,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
internal fun StudioLabeledSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    colors: StudioColors,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
            Text(subtitle, fontSize = 12.sp, color = colors.textMuted, lineHeight = 16.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.accent,
                uncheckedThumbColor = colors.textSecondary,
                uncheckedTrackColor = colors.elevated,
            ),
        )
    }
}

@Composable
internal fun StudioCompactSlider(
    label: String,
    value: Int,
    range: IntRange,
    suffix: String,
    colors: StudioColors,
    helper: String? = null,
    onChange: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
            Text("$value$suffix", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.accent)
        }
        if (!helper.isNullOrBlank()) {
            Text(helper, fontSize = 11.5.sp, color = colors.textMuted, lineHeight = 15.sp)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt().coerceIn(range.first, range.last)) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.elevated,
            ),
            modifier = Modifier.height(28.dp),
        )
    }
}

@Composable
internal fun StudioAccordion(
    title: String,
    subtitle: String,
    expanded: Boolean,
    colors: StudioColors,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val rot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "accRot",
    )
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .clickable(onClick = onToggle)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                Text(subtitle, fontSize = 12.sp, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "收起" else "展开",
                tint = colors.textMuted,
                modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = rot },
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
        ) {
            Column(
                modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        }
    }
}

// =========================================================================
// Secondary Screen 1: Stitch-Redesigned 「选择你喜欢的内容」(All Interests)
// Replaces boxy 4-column sticker squares with breathable grouped vector pills!
// =========================================================================

private data class InterestGroupSpec(
    val title: String,
    val labels: List<String>,
)

private val VIDEO_INTEREST_GROUPS = listOf(
    InterestGroupSpec("二次元与创作", listOf("番剧", "动画", "国创", "鬼畜", "舞蹈")),
    InterestGroupSpec("科技与知识", listOf("科技数码", "知识", "纪录片", "资讯", "汽车")),
    InterestGroupSpec("影视与音乐", listOf("音乐", "电影", "电视剧", "影视", "小剧场", "综艺")),
    InterestGroupSpec("生活与娱乐", listOf("游戏", "美食", "vlog", "动物", "体育运动", "时尚美妆", "美女", "娱乐")),
)

internal fun vectorIconForVideoCategory(label: String): ImageVector = when (label) {
    "番剧", "电视剧" -> Icons.Rounded.Tv
    "动画", "国创" -> Icons.Rounded.AutoAwesome
    "鬼畜" -> Icons.Rounded.Bolt
    "舞蹈" -> Icons.Rounded.Nightlife
    "科技数码" -> Icons.Rounded.Devices
    "知识" -> Icons.Rounded.MenuBook
    "纪录片" -> Icons.Rounded.Videocam
    "资讯" -> Icons.Rounded.Newspaper
    "汽车" -> Icons.Rounded.DirectionsCar
    "音乐" -> Icons.Rounded.MusicNote
    "电影", "影视" -> Icons.Rounded.Movie
    "小剧场" -> Icons.Rounded.TheaterComedy
    "综艺" -> Icons.Rounded.Mic
    "游戏" -> Icons.Rounded.SportsEsports
    "美食" -> Icons.Rounded.Restaurant
    "vlog" -> Icons.Rounded.CameraAlt
    "动物" -> Icons.Rounded.Pets
    "体育运动" -> Icons.Rounded.SportsBasketball
    "时尚美妆" -> Icons.Rounded.Spa
    "美女" -> Icons.Rounded.Face
    "娱乐" -> Icons.Rounded.Forum
    else -> Icons.Rounded.Tune
}

internal fun vectorIconForLiveInterest(label: String): ImageVector = when (label) {
    "游戏电竞" -> Icons.Rounded.SportsEsports
    "美女" -> Icons.Rounded.Face
    "虚拟主播" -> Icons.Rounded.AutoAwesome
    "音乐电台" -> Icons.Rounded.MusicNote
    "舞蹈才艺" -> Icons.Rounded.Nightlife
    "科技学习" -> Icons.Rounded.School
    "户外美食" -> Icons.Rounded.Restaurant
    "体育赛事" -> Icons.Rounded.SportsBasketball
    else -> Icons.Rounded.Forum
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun AllInterestsPickerScreen(
    draft: RecommendationProfile,
    colors: StudioColors,
    navBottomPad: Dp,
    onUpdateDraft: (RecommendationProfile) -> Unit,
    onBack: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var tabIndex by remember { mutableIntStateOf(0) } // 0=视频兴趣, 1=直播兴趣
    var focusedItem by remember { mutableStateOf<Pair<Boolean, String>?>(null) } // (isVideo, label)
    var showExactSlider by remember { mutableStateOf(false) }

    val selectedCount = draft.positiveVideoCategories().size + draft.positiveLiveInterests().size
    val lovedItems = (draft.videoCategoryStrengths.filterValues { it >= 85 }.keys +
        draft.liveInterestStrengths.filterValues { it >= 85 }.keys).toList()
    val likedItems = (draft.videoCategoryStrengths.filterValues { it in 1..84 }.keys +
        draft.liveInterestStrengths.filterValues { it in 1..84 }.keys).toList()
    val blockedItems = (draft.videoCategoryStrengths.filterValues { it == 0 }.keys +
        draft.liveInterestStrengths.filterValues { it == 0 }.keys).toList()

    Box(modifier = Modifier.fillMaxSize().studioBackdrop(colors)) {
        Column(modifier = Modifier.fillMaxSize()) {
            StudioTopHeader(
                title = "选择你喜欢的内容",
                colors = colors,
                onBack = onBack,
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (selectedCount > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(colors.accentSoft)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text("已选 $selectedCount", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.accent)
                            }
                        }
                        Text(
                            text = "重置",
                            fontSize = 13.sp,
                            color = colors.textSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    onUpdateDraft(
                                        draft.copy(
                                            videoCategoryStrengths = emptyMap(),
                                            liveInterestStrengths = emptyMap(),
                                        ),
                                    )
                                    focusedItem = null
                                }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                        )
                    }
                },
            )

            // 2-Segment Capsule Toggle: 视频兴趣 | 直播兴趣
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(colors.card)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf("视频兴趣", "直播兴趣").forEachIndexed { idx, label ->
                    val sel = tabIndex == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(if (sel) colors.accentSoft else Color.Transparent)
                            .clickable {
                                tabIndex = idx
                                focusedItem = null
                                showExactSlider = false
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            fontSize = 14.sp,
                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (sel) colors.accent else colors.textSecondary,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .padding(top = 10.dp, bottom = (if (focusedItem != null) 210.dp else 110.dp) + navBottomPad),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // Active summary strip (removable micro-pills)
                if (lovedItems.isNotEmpty() || likedItems.isNotEmpty() || blockedItems.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (lovedItems.isNotEmpty()) {
                            item {
                                SummaryTagChip(
                                    text = "★ 非常喜欢：${lovedItems.take(2).joinToString("、")}${if (lovedItems.size > 2) "等" else ""}",
                                    bg = colors.accentSoft,
                                    border = colors.accentBorder,
                                    textColor = colors.accent,
                                    onClear = {
                                        val nextV = draft.videoCategoryStrengths.filterValues { it < 85 }
                                        val nextL = draft.liveInterestStrengths.filterValues { it < 85 }
                                        onUpdateDraft(draft.copy(videoCategoryStrengths = nextV, liveInterestStrengths = nextL))
                                    },
                                )
                            }
                        }
                        if (likedItems.isNotEmpty()) {
                            item {
                                SummaryTagChip(
                                    text = "✓ 喜欢：${likedItems.take(2).joinToString("、")}${if (likedItems.size > 2) "等" else ""}",
                                    bg = colors.elevated,
                                    border = colors.hairline,
                                    textColor = colors.textPrimary,
                                    onClear = {
                                        val nextV = draft.videoCategoryStrengths.filterValues { it !in 1..84 }
                                        val nextL = draft.liveInterestStrengths.filterValues { it !in 1..84 }
                                        onUpdateDraft(draft.copy(videoCategoryStrengths = nextV, liveInterestStrengths = nextL))
                                    },
                                )
                            }
                        }
                        if (blockedItems.isNotEmpty()) {
                            item {
                                SummaryTagChip(
                                    text = "⊘ 已屏蔽：${blockedItems.take(2).joinToString("、")}",
                                    bg = colors.dangerSoft,
                                    border = colors.danger.copy(alpha = 0.4f),
                                    textColor = colors.danger,
                                    onClear = {
                                        val nextV = draft.videoCategoryStrengths.filterValues { it != 0 }
                                        val nextL = draft.liveInterestStrengths.filterValues { it != 0 }
                                        onUpdateDraft(draft.copy(videoCategoryStrengths = nextV, liveInterestStrengths = nextL))
                                    },
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "点选切换喜欢（再点取消），长按设为「非常喜欢」或「明确屏蔽」",
                    fontSize = 12.sp,
                    color = colors.textMuted,
                )

                if (tabIndex == 0) {
                    VIDEO_INTEREST_GROUPS.forEach { group ->
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = group.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.textSecondary,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                group.labels.forEach { label ->
                                    val strength = draft.videoCategoryStrengths[label]
                                    val level = AlgorithmStudioMapper.interestLevelOf(strength)
                                    val isFocused = focusedItem == (true to label)
                                    StitchInterestPill(
                                        label = label,
                                        icon = vectorIconForVideoCategory(label),
                                        level = level,
                                        isFocused = isFocused,
                                        colors = colors,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onUpdateDraft(AlgorithmStudioMapper.toggleSimpleVideoCategory(draft, label))
                                        },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            focusedItem = true to label
                                            showExactSlider = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("直播频道兴趣", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.textSecondary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AlgorithmCardStore.ALL_LIVE_INTERESTS.forEach { spec ->
                                val strength = draft.liveInterestStrengths[spec.label]
                                val level = AlgorithmStudioMapper.interestLevelOf(strength)
                                val isFocused = focusedItem == (false to spec.label)
                                StitchInterestPill(
                                    label = spec.label,
                                    icon = vectorIconForLiveInterest(spec.label),
                                    level = level,
                                    isFocused = isFocused,
                                    colors = colors,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val nextLevel = if (level == AlgorithmStudioMapper.InterestLevel.LIKE ||
                                            level == AlgorithmStudioMapper.InterestLevel.LOVE
                                        ) AlgorithmStudioMapper.InterestLevel.UNSET else AlgorithmStudioMapper.InterestLevel.LIKE
                                        onUpdateDraft(AlgorithmStudioMapper.setLiveInterestLevel(draft, spec.label, nextLevel))
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        focusedItem = false to spec.label
                                        showExactSlider = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Contextual Floating Tuner (only when user long-pressed a tag) + Safe CTA
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(colors.bg.copy(alpha = 0.96f))
                .padding(horizontal = 18.dp)
                .padding(top = 10.dp, bottom = 14.dp + navBottomPad),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            focusedItem?.let { (isVideo, label) ->
                val curStrength = if (isVideo) draft.videoCategoryStrengths[label] else draft.liveInterestStrengths[label]
                val curLevel = AlgorithmStudioMapper.interestLevelOf(curStrength)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.elevated)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("精细调整 · $label", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭调整",
                            tint = colors.textMuted,
                            modifier = Modifier.size(18.dp).clickable { focusedItem = null },
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AlgorithmStudioMapper.InterestLevel.entries.forEach { lvl ->
                            val sel = curLevel == lvl
                            val isDanger = lvl == AlgorithmStudioMapper.InterestLevel.BLOCKED
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        when {
                                            sel && isDanger -> colors.dangerSoft
                                            sel -> colors.accentSoft
                                            else -> colors.card
                                        },
                                    )
                                    .border(
                                        width = if (sel) 1.dp else 0.dp,
                                        color = if (sel) (if (isDanger) colors.danger else colors.accentBorder) else Color.Transparent,
                                        shape = RoundedCornerShape(50),
                                    )
                                    .clickable {
                                        val updated = if (isVideo) {
                                            AlgorithmStudioMapper.setVideoCategoryLevel(draft, label, lvl)
                                        } else {
                                            AlgorithmStudioMapper.setLiveInterestLevel(draft, label, lvl)
                                        }
                                        onUpdateDraft(updated)
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = lvl.label,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                    color = when {
                                        sel && isDanger -> colors.danger
                                        sel -> colors.accent
                                        else -> colors.textSecondary
                                    },
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Text(
                            text = if (showExactSlider) "收起精确权重 ∧" else "精确权重调节 >",
                            fontSize = 12.sp,
                            color = colors.accent,
                            modifier = Modifier.clickable { showExactSlider = !showExactSlider }.padding(vertical = 2.dp),
                        )
                    }
                    AnimatedVisibility(visible = showExactSlider) {
                        StudioCompactSlider(
                            label = "精确权重（0=屏蔽，1-100=偏好）",
                            value = curStrength ?: 50,
                            range = 0..100,
                            suffix = "",
                            colors = colors,
                            onChange = { v ->
                                val next = if (isVideo) {
                                    AlgorithmStudioMapper.ensureExplicitEngineWhenNeeded(
                                        draft.copy(videoCategoryStrengths = draft.videoCategoryStrengths + (label to v)),
                                    )
                                } else {
                                    AlgorithmStudioMapper.ensureExplicitEngineWhenNeeded(
                                        draft.copy(liveInterestStrengths = draft.liveInterestStrengths + (label to v)),
                                    )
                                }
                                onUpdateDraft(next)
                            },
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .pressableScale(0.97f)
                    .clip(RoundedCornerShape(50))
                    .background(colors.accent)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Text("完成选择", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.onAccent)
            }
        }
    }
}

@Composable
private fun SummaryTagChip(
    text: String,
    bg: Color,
    border: Color,
    textColor: Color,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(0.8.dp, border, RoundedCornerShape(50))
            .clickable(onClick = onClear)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text, fontSize = 12.sp, color = textColor, maxLines = 1)
        Icon(Icons.Rounded.Close, contentDescription = "清除", tint = textColor, modifier = Modifier.size(13.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StitchInterestPill(
    label: String,
    icon: ImageVector,
    level: AlgorithmStudioMapper.InterestLevel,
    isFocused: Boolean,
    colors: StudioColors,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val isLoved = level == AlgorithmStudioMapper.InterestLevel.LOVE
    val isLiked = level == AlgorithmStudioMapper.InterestLevel.LIKE
    val isBlocked = level == AlgorithmStudioMapper.InterestLevel.BLOCKED
    val bg by animateColorAsState(
        targetValue = when {
            isBlocked -> colors.dangerSoft
            isLoved -> colors.accentSoft
            isLiked -> colors.accentSoft.copy(alpha = 0.09f)
            else -> colors.card
        },
        animationSpec = tween(180),
        label = "pillBg",
    )
    val borderColor = when {
        isFocused -> colors.accent
        isBlocked -> colors.danger.copy(alpha = 0.45f)
        isLoved -> colors.accentBorder
        isLiked -> colors.accent.copy(alpha = 0.30f)
        else -> colors.hairline
    }
    val fg = when {
        isBlocked -> colors.textMuted
        isLoved || isLiked -> colors.textPrimary
        else -> colors.textSecondary
    }
    val iconTint = when {
        isBlocked -> colors.danger
        isLoved || isLiked -> colors.accent
        else -> colors.textSecondary
    }

    Row(
        modifier = Modifier
            .heightIn(min = 42.dp)
            .pressableScale(0.96f)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(if (isLoved || isFocused) 1.1.dp else 0.7.dp, borderColor, RoundedCornerShape(50))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(17.dp))
        Text(
            text = label,
            fontSize = 13.5.sp,
            fontWeight = if (isLoved || isLiked) FontWeight.SemiBold else FontWeight.Normal,
            color = fg,
            textDecoration = if (isBlocked) TextDecoration.LineThrough else TextDecoration.None,
            maxLines = 1,
        )
        when (level) {
            AlgorithmStudioMapper.InterestLevel.LOVE -> Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = "非常喜欢",
                tint = colors.accent,
                modifier = Modifier.size(15.dp),
            )
            AlgorithmStudioMapper.InterestLevel.LIKE -> Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "喜欢",
                tint = colors.accent,
                modifier = Modifier.size(15.dp),
            )
            AlgorithmStudioMapper.InterestLevel.BLOCKED -> Icon(
                imageVector = Icons.Rounded.Block,
                contentDescription = "已屏蔽",
                tint = colors.danger,
                modifier = Modifier.size(14.dp),
            )
            AlgorithmStudioMapper.InterestLevel.UNSET -> Unit
        }
    }
}

// =========================================================================
// Secondary Screen 2: 「全部推荐方案」 (Full Preset & Custom Profile Manager)
// Preview in draft ONLY — never overwrites active profile before Apply!
// =========================================================================

@Composable
internal fun AllPresetsManagerScreen(
    allProfiles: List<RecommendationProfile>,
    activeProfileId: String,
    draft: RecommendationProfile,
    colors: StudioColors,
    navBottomPad: Dp,
    onPreviewProfile: (RecommendationProfile) -> Unit,
    onRequestCreateNew: () -> Unit,
    onSaveDraftAsCustom: () -> Unit,
    onDuplicate: (String) -> Unit,
    onRenameCustom: (RecommendationProfile) -> Unit,
    onDeleteCustom: (String) -> Unit,
    onRestorePreset: (String) -> Unit,
    onUndo: (String) -> Unit,
    onExport: (RecommendationProfile) -> Unit,
    onRequestImport: () -> Unit,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().studioBackdrop(colors)) {
        StudioTopHeader(
            title = "全部推荐方案",
            colors = colors,
            onBack = onBack,
            trailing = {
                Text(
                    text = "+ 新建",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accent,
                    modifier = Modifier.clickable(onClick = onRequestCreateNew).padding(horizontal = 8.dp, vertical = 6.dp),
                )
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 6.dp, bottom = 28.dp + navBottomPad),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "点击方案可先在草稿中预览，返回首页点击「应用推荐设置」后正式生效。",
                fontSize = 12.sp,
                color = colors.textMuted,
            )

            // If user modified a built-in preset in draft, offer Save As Custom so they don't overwrite the template
            if (draft.isPreset) {
                val origPreset = allProfiles.firstOrNull { it.id == draft.id }
                if (origPreset != null && AlgorithmStudioMapper.hasSemanticChanges(origPreset, draft)) {
                    TonalCard(colors = colors, containerColor = colors.aiCardBg, contentPadding = PaddingValues(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("你修改了内置预设「${draft.name}」", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                Text("可另存为独立自定义方案，保留原始模板不变", fontSize = 12.sp, color = colors.textSecondary)
                            }
                            TextButton(onClick = onSaveDraftAsCustom) {
                                Text("另存为", color = colors.accent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            allProfiles.forEach { prof ->
                val isPreviewing = prof.id == draft.id
                val isActive = prof.id == activeProfileId
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isPreviewing) colors.aiCardBg else colors.card)
                        .border(if (isPreviewing) 1.2.dp else 0.7.dp, if (isPreviewing) colors.accentBorder else colors.hairline, RoundedCornerShape(18.dp))
                        .clickable { onPreviewProfile(prof) }
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(prof.name, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            if (isActive) {
                                Box(
                                    modifier = Modifier.clip(RoundedCornerShape(50)).background(colors.accentSoft).padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text("当前生效", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = colors.accent)
                                }
                            } else if (isPreviewing) {
                                Box(
                                    modifier = Modifier.clip(RoundedCornerShape(50)).background(colors.elevated).padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text("预览中", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                                }
                            }
                        }
                        if (isPreviewing) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "已选中", tint = colors.accent, modifier = Modifier.size(20.dp))
                        }
                    }
                    Text(
                        text = prof.description.ifBlank { AlgorithmStudioMapper.mixSummaryLabel(prof) },
                        fontSize = 12.5.sp,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        SmallTextAction("复制", colors.textSecondary) { onDuplicate(prof.id) }
                        if (!prof.isPreset) {
                            SmallTextAction("重命名", colors.textSecondary) { onRenameCustom(prof) }
                            SmallTextAction("删除", colors.danger) { onDeleteCustom(prof.id) }
                        } else {
                            SmallTextAction("恢复默认", colors.textSecondary) { onRestorePreset(prof.id) }
                        }
                        if (RecommendationProfileStore.canUndo(prof.id)) {
                            SmallTextAction("撤销", colors.accent) { onUndo(prof.id) }
                        }
                        SmallTextAction("导出", colors.textMuted) { onExport(prof) }
                    }
                }
            }

            TonalCard(colors = colors, contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onRequestImport).padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("导入推荐方案（JSON）", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun SmallTextAction(label: String, color: Color, onClick: () -> Unit) {
    Text(
        text = label,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = color,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 4.dp),
    )
}

// =========================================================================
// Secondary Screen 3: 「不感兴趣与规则管理」 (Unified Block & Preference Rules)
// Clearly distinguishes Scheme-Level rules vs Account-Level feedback!
// =========================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DislikesAndRulesScreen(
    draft: RecommendationProfile,
    appPreferences: AppPreferences?,
    activeOwnerMid: Long,
    colors: StudioColors,
    navBottomPad: Dp,
    onUpdateDraft: (RecommendationProfile) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var incInput by remember { mutableStateOf("") }
    var excInput by remember { mutableStateOf("") }
    var prefAuthorInput by remember { mutableStateOf("") }
    var blockAuthorInput by remember { mutableStateOf("") }
    var accountTick by remember { mutableIntStateOf(0) }
    var showClearAllConfirm by remember { mutableStateOf(false) }

    val accountFeedback = remember(appPreferences, activeOwnerMid, accountTick) {
        appPreferences?.articleFeedbackFor(activeOwnerMid)
    }

    Column(modifier = Modifier.fillMaxSize().studioBackdrop(colors)) {
        StudioTopHeader(
            title = "不感兴趣与规则",
            colors = colors,
            onBack = onBack,
            trailing = {
                Text(
                    text = "清空",
                    fontSize = 13.sp,
                    color = colors.danger,
                    modifier = Modifier.clickable { showClearAllConfirm = true }.padding(horizontal = 8.dp, vertical = 6.dp),
                )
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 18.dp)
                .padding(top = 6.dp, bottom = 32.dp + navBottomPad),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TonalCard(colors = colors) {
                Text("当前推荐方案规则（随方案生效）", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.accent)
                TagEditorGroup(
                    title = "我想多看的关键词",
                    placeholder = "如：Kotlin、摄影、效率工具",
                    items = draft.includeKeywords,
                    input = incInput,
                    onInputChange = { incInput = it },
                    colors = colors,
                    isNegative = false,
                    onAdd = { kw ->
                        onUpdateDraft(
                            AlgorithmStudioMapper.ensureExplicitEngineWhenNeeded(
                                draft.copy(includeKeywords = (draft.includeKeywords + kw).distinct().take(20)),
                            ),
                        )
                    },
                    onRemove = { kw -> onUpdateDraft(draft.copy(includeKeywords = draft.includeKeywords - kw)) },
                )
                HorizontalDivider(color = colors.hairline)
                TagEditorGroup(
                    title = "我不想看的关键词",
                    placeholder = "如：带货、八卦、标题党",
                    items = draft.excludeKeywords,
                    input = excInput,
                    onInputChange = { excInput = it },
                    colors = colors,
                    isNegative = true,
                    onAdd = { kw -> onUpdateDraft(draft.copy(excludeKeywords = (draft.excludeKeywords + kw).distinct().take(20))) },
                    onRemove = { kw -> onUpdateDraft(draft.copy(excludeKeywords = draft.excludeKeywords - kw)) },
                )
                HorizontalDivider(color = colors.hairline)
                TagEditorGroup(
                    title = "偏好的作者",
                    placeholder = "输入 UP 主或主播名称",
                    items = draft.preferredAuthors,
                    input = prefAuthorInput,
                    onInputChange = { prefAuthorInput = it },
                    colors = colors,
                    isNegative = false,
                    onAdd = { a ->
                        onUpdateDraft(
                            AlgorithmStudioMapper.ensureExplicitEngineWhenNeeded(
                                draft.copy(preferredAuthors = (draft.preferredAuthors + a).distinct().take(20)),
                            ),
                        )
                    },
                    onRemove = { a -> onUpdateDraft(draft.copy(preferredAuthors = draft.preferredAuthors - a)) },
                )
                HorizontalDivider(color = colors.hairline)
                TagEditorGroup(
                    title = "已屏蔽的作者",
                    placeholder = "输入不再想看到的作者名",
                    items = draft.blockedAuthors,
                    input = blockAuthorInput,
                    onInputChange = { blockAuthorInput = it },
                    colors = colors,
                    isNegative = true,
                    onAdd = { a -> onUpdateDraft(draft.copy(blockedAuthors = (draft.blockedAuthors + a).distinct().take(30))) },
                    onRemove = { a -> onUpdateDraft(draft.copy(blockedAuthors = draft.blockedAuthors - a)) },
                )
            }

            // Blocked Categories in current draft
            val blockedVideoCats = draft.excludedVideoCategories().toList()
            val blockedLiveCats = draft.excludedLiveInterests().toList()
            if (blockedVideoCats.isNotEmpty() || blockedLiveCats.isNotEmpty()) {
                TonalCard(colors = colors) {
                    Text("已屏蔽的分区（点击解除）", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        blockedVideoCats.forEach { cat ->
                            RemovableRulePill("视频 · $cat", colors, isNegative = true) {
                                onUpdateDraft(AlgorithmStudioMapper.setVideoCategoryLevel(draft, cat, AlgorithmStudioMapper.InterestLevel.UNSET))
                            }
                        }
                        blockedLiveCats.forEach { cat ->
                            RemovableRulePill("直播 · $cat", colors, isNegative = true) {
                                onUpdateDraft(AlgorithmStudioMapper.setLiveInterestLevel(draft, cat, AlgorithmStudioMapper.InterestLevel.UNSET))
                            }
                        }
                    }
                }
            }

            // Account-scoped post/article feedback (isolated per Bilibili ownerMid!)
            if (accountFeedback != null) {
                val scopeLabel = if (activeOwnerMid > 0L) "当前账号（MID $activeOwnerMid）帖子屏蔽记录" else "游客模式帖子屏蔽记录"
                TonalCard(colors = colors) {
                    Text(scopeLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                    Text(
                        text = "以下记录按账号独立保存，不影响其他账号。",
                        fontSize = 11.5.sp,
                        color = colors.textMuted,
                    )
                    if (accountFeedback.dislikedAuthors.isNotEmpty()) {
                        Text("不再推荐的帖子作者", fontSize = 13.sp, color = colors.textPrimary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            accountFeedback.dislikedAuthors.forEach { author ->
                                RemovableRulePill(author, colors, isNegative = true) {
                                    appPreferences?.removeArticleFeedbackItem(dislikedAuthor = author, ownerMid = activeOwnerMid)
                                    accountTick++
                                }
                            }
                        }
                    }
                    if (accountFeedback.dislikedTags.isNotEmpty()) {
                        Text("不感兴趣的主题", fontSize = 13.sp, color = colors.textPrimary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            accountFeedback.dislikedTags.forEach { tag ->
                                RemovableRulePill(tag, colors, isNegative = true) {
                                    appPreferences?.removeArticleFeedbackItem(dislikedTag = tag, ownerMid = activeOwnerMid)
                                    accountTick++
                                }
                            }
                        }
                    }
                    if (accountFeedback.mutedKeywords.isNotEmpty()) {
                        Text("已屏蔽的帖子关键词", fontSize = 13.sp, color = colors.textPrimary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            accountFeedback.mutedKeywords.forEach { kw ->
                                RemovableRulePill(kw, colors, isNegative = true) {
                                    appPreferences?.removeArticleFeedbackItem(mutedKeyword = kw, ownerMid = activeOwnerMid)
                                    accountTick++
                                }
                            }
                        }
                    }
                    val hiddenTotal = accountFeedback.hiddenArticleIds.size + accountFeedback.hiddenGlobalIds.size
                    if (hiddenTotal > 0) {
                        Text("已隐藏单条帖子：$hiddenTotal 条", fontSize = 12.5.sp, color = colors.textSecondary)
                    } else if (accountFeedback.dislikedAuthors.isEmpty() && accountFeedback.dislikedTags.isEmpty() && accountFeedback.mutedKeywords.isEmpty()) {
                        Text("暂无账号级帖子屏蔽记录", fontSize = 12.5.sp, color = colors.textMuted)
                    }
                }
            }
        }
    }

    if (showClearAllConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            containerColor = colors.card,
            title = { Text("清空当前方案的屏蔽与规则？", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "将清空当前编辑草稿中的包含/排除关键词、偏好/屏蔽作者与已屏蔽分区；不会删除你的观看历史画像。",
                    color = colors.textSecondary,
                    fontSize = 13.5.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearAllConfirm = false
                        onUpdateDraft(
                            draft.copy(
                                includeKeywords = emptyList(),
                                excludeKeywords = emptyList(),
                                preferredAuthors = emptyList(),
                                blockedAuthors = emptyList(),
                                videoCategoryStrengths = draft.videoCategoryStrengths.filterValues { it > 0 },
                                liveInterestStrengths = draft.liveInterestStrengths.filterValues { it > 0 },
                            ),
                        )
                        Toast.makeText(context, "已清空当前草稿规则，应用后生效", Toast.LENGTH_SHORT).show()
                    },
                ) { Text("确认清空", color = colors.danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllConfirm = false }) { Text("取消", color = colors.textSecondary) }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagEditorGroup(
    title: String,
    placeholder: String,
    items: List<String>,
    input: String,
    onInputChange: (String) -> Unit,
    colors: StudioColors,
    isNegative: Boolean,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                singleLine = true,
                placeholder = { Text(placeholder, color = colors.textMuted, fontSize = 12.5.sp) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.hairline,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    cursorColor = colors.accent,
                ),
            )
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (input.isNotBlank()) colors.accentSoft else colors.elevated)
                    .clickable(enabled = input.isNotBlank()) {
                        val clean = input.trim()
                        if (clean.isNotBlank()) {
                            onAdd(clean)
                            onInputChange("")
                        }
                    }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("添加", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (input.isNotBlank()) colors.accent else colors.textMuted)
            }
        }
        if (items.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.forEach { tag ->
                    RemovableRulePill(tag, colors, isNegative = isNegative) { onRemove(tag) }
                }
            }
        }
    }
}

@Composable
private fun RemovableRulePill(
    label: String,
    colors: StudioColors,
    isNegative: Boolean,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (isNegative) colors.dangerSoft else colors.accentSoft)
            .clickable(onClick = onRemove)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(label, fontSize = 12.5.sp, color = if (isNegative) colors.danger else colors.accent)
        Icon(Icons.Rounded.Close, contentDescription = "移除", tint = if (isNegative) colors.danger else colors.accent, modifier = Modifier.size(13.dp))
    }
}

// =========================================================================
// Secondary Screen 4: 「我的兴趣画像」 (Readable Insights + Independent Resets)
// =========================================================================

@Composable
internal fun InterestProfileScreen(
    draft: RecommendationProfile,
    aiMusicService: BiliAiMusicService?,
    colors: StudioColors,
    navBottomPad: Dp,
    onUpdateDraft: (RecommendationProfile) -> Unit,
    onOpenRules: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var tierTab by remember { mutableIntStateOf(0) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val unified = aiMusicService?.unifiedRecommendationEngine
    val snapshot = remember(draft.id, draft.profileVersion, refreshTick) {
        unified?.interestManager?.buildProfileSnapshot(draft)
    }

    Column(modifier = Modifier.fillMaxSize().studioBackdrop(colors)) {
        StudioTopHeader(
            title = "我的兴趣画像",
            colors = colors,
            onBack = onBack,
            trailing = {
                Text(
                    text = "诊断",
                    fontSize = 13.sp,
                    color = colors.textMuted,
                    modifier = Modifier.clickable(onClick = onOpenDiagnostics).padding(horizontal = 8.dp, vertical = 6.dp),
                )
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 6.dp, bottom = 32.dp + navBottomPad),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Readable top interests visual bars (strictly from real local stats!)
            TonalCard(colors = colors) {
                Text("你最近喜欢的内容", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(colors.elevated).padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf("长期 (30天)", "近期 (3天)", "本次会话").forEachIndexed { idx, label ->
                        val sel = tierTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(if (sel) colors.accentSoft else Color.Transparent)
                                .clickable { tierTab = idx }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(label, fontSize = 12.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, color = if (sel) colors.accent else colors.textSecondary)
                        }
                    }
                }

                val cats = snapshot?.topCategories.orEmpty().take(6)
                if (cats.isEmpty()) {
                    Text("多看一些内容后，这里会逐渐了解你的喜好。", fontSize = 13.sp, color = colors.textMuted)
                } else {
                    val maxScore = cats.maxOf { it.second }.coerceAtLeast(1.0)
                    cats.forEach { (cat, score) ->
                        val ratio = (score / maxScore).toFloat().coerceIn(0.08f, 1f)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(cat, fontSize = 13.sp, color = colors.textPrimary, modifier = Modifier.width(68.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Box(
                                modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(50)).background(colors.elevated),
                            ) {
                                Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(ratio).clip(RoundedCornerShape(50)).background(colors.accent))
                            }
                        }
                    }
                }
            }

            // 2. Real viewing habit & behavior summary
            TonalCard(colors = colors) {
                Text("你的观看记录摘要", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                val watches = snapshot?.totalEffectiveWatches ?: 0
                val likes = snapshot?.totalLikesOrFavs ?: 0
                val negs = snapshot?.totalNegativeFeedbacks ?: 0
                if (watches == 0 && likes == 0 && negs == 0) {
                    Text("暂无足够的行为数据，正常浏览后将自动生成真实统计。", fontSize = 13.sp, color = colors.textMuted)
                } else {
                    Text("有效观看 $watches 次 · 点赞与收藏 $likes 次 · 不感兴趣 $negs 次", fontSize = 13.sp, color = colors.textSecondary)
                    val plats = snapshot?.platformExposureCounts.orEmpty()
                    if (plats.isNotEmpty()) {
                        val total = plats.values.sum().coerceAtLeast(1)
                        val line = plats.entries.sortedByDescending { it.value }.take(4).joinToString(" · ") {
                            "${it.key} ${(it.value * 100 / total)}%"
                        }
                        Text("近期实际来源分布：$line", fontSize = 12.5.sp, color = colors.textMuted)
                    }
                }
            }

            // 3. Auto-learn toggle (bound strictly to draft, never mutates running engine until Apply!)
            TonalCard(colors = colors) {
                StudioLabeledSwitch(
                    title = "自动学习我的兴趣",
                    subtitle = "根据有效观看和点赞慢慢优化推荐（点击首页「应用推荐设置」后生效）",
                    checked = draft.autoLearnBehavior,
                    colors = colors,
                    onCheckedChange = { enabled -> onUpdateDraft(draft.copy(autoLearnBehavior = enabled)) },
                )
                HorizontalDivider(color = colors.hairline)
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenRules).padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("管理不感兴趣与屏蔽内容", fontSize = 14.sp, color = colors.textPrimary)
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(18.dp))
                }
            }

            // 4. Independent history clearing (separate from resetting recommendation profile!)
            TonalCard(colors = colors) {
                Text("兴趣记录管理（独立于推荐方案）", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.elevated)
                            .clickable {
                                unified?.interestManager?.clearRecentInterest(draft.id)
                                refreshTick++
                                Toast.makeText(context, "已清除近 3 天与本次会话兴趣记录", Toast.LENGTH_SHORT).show()
                            }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("清除近期兴趣", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.dangerSoft)
                            .clickable { showResetConfirm = true }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("重置全部兴趣", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.danger)
                    }
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = colors.card,
            title = { Text("重置全部兴趣记录？", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "这会清空本地学习到的 30 天长期兴趣、3 天近期兴趣和会话统计。你的推荐方案参数、屏蔽规则和收藏歌单不会被删除。",
                    color = colors.textSecondary,
                    fontSize = 13.5.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        unified?.interestManager?.resetAllLearnedInterest()
                        refreshTick++
                        Toast.makeText(context, "已重置本地兴趣记录", Toast.LENGTH_SHORT).show()
                    },
                ) { Text("确认重置", color = colors.danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("取消", color = colors.textSecondary) }
            },
        )
    }
}

// =========================================================================
// Secondary Screen 5: 「高级自定义」 (ALL 7 Collapsible Power-User Groups!)
// Preserves 100% of RecommendationProfile fields with plain explanations!
// =========================================================================

@Composable
internal fun AdvancedCustomizationScreen(
    draft: RecommendationProfile,
    isInternationalAvailable: Boolean,
    aiMusicService: BiliAiMusicService?,
    isRunningBias: Boolean,
    colors: StudioColors,
    navBottomPad: Dp,
    onUpdateDraft: (RecommendationProfile) -> Unit,
    onRunBiasAnalysis: () -> Unit,
    onOpenInterests: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenPresets: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var expandedGroup by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize().studioBackdrop(colors)) {
        StudioTopHeader(title = "高级自定义", colors = colors, onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 6.dp, bottom = 36.dp + navBottomPad),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Group 1: 推荐引擎
            TonalCard(colors = colors, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                StudioAccordion(
                    title = "1. 推荐引擎",
                    subtitle = "${if (draft.isDefaultMode) "默认智能引擎" else "自定义规则引擎"} · ${AlgorithmStudioMapper.styleDisplayName(draft.strictness)}",
                    expanded = expandedGroup == 0,
                    colors = colors,
                    onToggle = { expandedGroup = if (expandedGroup == 0) -1 else 0 },
                ) {
                    StudioLabeledSwitch(
                        title = "使用默认智能引擎",
                        subtitle = "开启时完全交由行为学习自动推荐；关闭时启用你选择的兴趣与规则权重",
                        checked = draft.isDefaultMode,
                        colors = colors,
                        onCheckedChange = { onUpdateDraft(draft.copy(isDefaultMode = it)) },
                    )
                    StudioCompactSlider(
                        label = "兴趣匹配强度",
                        value = draft.interestMatchStrength,
                        range = 0..100,
                        suffix = "%",
                        helper = "提高后，系统会更优先展示与你明确兴趣高度相关的内容",
                        colors = colors,
                        onChange = { onUpdateDraft(draft.copy(interestMatchStrength = it)) },
                    )
                    StudioLabeledSwitch(
                        title = "行为学习",
                        subtitle = "允许根据你的观看、点赞与跳过自动微调推荐",
                        checked = draft.autoLearnBehavior,
                        colors = colors,
                        onCheckedChange = { onUpdateDraft(draft.copy(autoLearnBehavior = it)) },
                    )
                    StudioLabeledSwitch(
                        title = "跨方案共享长期兴趣",
                        subtitle = "关闭后，此方案将仅积累独立的短期偏好",
                        checked = draft.shareLongTermInterest,
                        colors = colors,
                        onCheckedChange = { onUpdateDraft(draft.copy(shareLongTermInterest = it)) },
                    )
                }
            }

            // Group 2: 内容比例
            TonalCard(colors = colors, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                StudioAccordion(
                    title = "2. 内容比例与来源权重",
                    subtitle = "首页直播 ${draft.homeLiveRatioPercent}% · 竖屏 ${draft.verticalLiveRatioPercent}% · 横屏 ${draft.landscapeLiveRatioPercent}%",
                    expanded = expandedGroup == 1,
                    colors = colors,
                    onToggle = { expandedGroup = if (expandedGroup == 1) -1 else 1 },
                ) {
                    StudioCompactSlider("首页直播比例", draft.homeLiveRatioPercent, 0..100, "%", colors) {
                        onUpdateDraft(draft.copy(homeLiveRatioPercent = it))
                    }
                    StudioCompactSlider("竖屏视频直播比例", draft.verticalLiveRatioPercent, 0..100, "%", colors) {
                        onUpdateDraft(draft.copy(verticalLiveRatioPercent = it))
                    }
                    StudioCompactSlider("横屏播放直播比例", draft.landscapeLiveRatioPercent, 0..100, "%", colors) {
                        onUpdateDraft(draft.copy(landscapeLiveRatioPercent = it))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenSources).padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("管理多平台开关与精确权重", fontSize = 13.5.sp, color = colors.accent, fontWeight = FontWeight.Medium)
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Group 3: 兴趣与规则
            TonalCard(colors = colors, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                StudioAccordion(
                    title = "3. 兴趣与规则",
                    subtitle = "已选 ${draft.positiveVideoCategories().size} 个视频分区 · ${draft.positiveLiveInterests().size} 个直播兴趣",
                    expanded = expandedGroup == 2,
                    colors = colors,
                    onToggle = { expandedGroup = if (expandedGroup == 2) -1 else 2 },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenInterests).padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("调整全部视频分区与直播兴趣权重", fontSize = 13.5.sp, color = colors.textPrimary)
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(18.dp))
                    }
                    HorizontalDivider(color = colors.hairline)
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenRules).padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("关键词与作者黑白名单", fontSize = 13.5.sp, color = colors.textPrimary)
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Group 4: 内容筛选
            TonalCard(colors = colors, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                StudioAccordion(
                    title = "4. 内容筛选与质量偏好",
                    subtitle = "质量要求 ${draft.qualityRequirement} · 新鲜度 ${draft.freshnessPreference}",
                    expanded = expandedGroup == 3,
                    colors = colors,
                    onToggle = { expandedGroup = if (expandedGroup == 3) -1 else 3 },
                ) {
                    StudioCompactSlider("最短视频时长（0=不限）", draft.minDurationSec, 0..1800, "秒", colors) {
                        onUpdateDraft(draft.copy(minDurationSec = it))
                    }
                    StudioCompactSlider("最长视频时长（0=不限）", draft.maxDurationSec, 0..7200, "秒", colors) {
                        onUpdateDraft(draft.copy(maxDurationSec = it))
                    }
                    StudioCompactSlider("最大发布天数（0=不限）", draft.maxPublishAgeDays, 0..365, "天", colors) {
                        onUpdateDraft(draft.copy(maxPublishAgeDays = it))
                    }
                    StudioCompactSlider("内容新鲜度偏好", draft.freshnessPreference, 0..100, "", colors) {
                        onUpdateDraft(draft.copy(freshnessPreference = it))
                    }
                    StudioCompactSlider("热门程度偏好", draft.popularityPreference, 0..100, "", colors) {
                        onUpdateDraft(draft.copy(popularityPreference = it))
                    }
                    StudioCompactSlider("内容质量要求", draft.qualityRequirement, 0..100, "", colors) {
                        onUpdateDraft(draft.copy(qualityRequirement = it))
                    }
                }
            }

            // Group 5: 多样性与重复控制
            TonalCard(colors = colors, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                StudioAccordion(
                    title = "5. 多样性与重复控制",
                    subtitle = "探索 ${draft.exploreRatioPercent}% · 已看 ${draft.cooldownExposedDays} 天不重复",
                    expanded = expandedGroup == 4,
                    colors = colors,
                    onToggle = { expandedGroup = if (expandedGroup == 4) -1 else 4 },
                ) {
                    StudioCompactSlider("新内容探索比例", draft.exploreRatioPercent, 0..50, "%", colors, "适当提高可发现更多跨领域好内容") {
                        onUpdateDraft(draft.copy(exploreRatioPercent = it))
                    }
                    StudioCompactSlider("新作者比例", draft.newAuthorRatioPercent, 0..100, "%", colors, "提高后更容易发现之前没看过的创作者") {
                        onUpdateDraft(draft.copy(newAuthorRatioPercent = it))
                    }
                    StudioCompactSlider("关注作者比例", draft.followedAuthorRatioPercent, 0..100, "%", colors) {
                        onUpdateDraft(draft.copy(followedAuthorRatioPercent = it))
                    }
                    StudioCompactSlider("同作者连续出现上限", draft.maxConsecutiveSameAuthor, 1..5, "条", colors) {
                        onUpdateDraft(draft.copy(maxConsecutiveSameAuthor = it))
                    }
                    StudioCompactSlider("同主题连续出现上限", draft.maxConsecutiveSameTopic, 1..5, "条", colors) {
                        onUpdateDraft(draft.copy(maxConsecutiveSameTopic = it))
                    }
                    StudioCompactSlider("已曝光内容冷却时间", draft.cooldownExposedDays, 0..30, "天", colors, "设置后，刷过的内容在这段时间内会尽量减少重复推荐") {
                        onUpdateDraft(draft.copy(cooldownExposedDays = it))
                    }
                    StudioCompactSlider("已观看内容冷却时间", draft.cooldownWatch10sDays, 1..60, "天", colors) {
                        onUpdateDraft(draft.copy(cooldownWatch10sDays = it))
                    }
                    StudioCompactSlider("已完整观看内容冷却时间", draft.cooldownCompleteDays, 1..180, "天", colors) {
                        onUpdateDraft(draft.copy(cooldownCompleteDays = it))
                    }
                }
            }

            // Group 6: AI 推荐增强 (preserves AiCalibrationMode, Post AI independent switch, real budget, bias analyzer)
            val postUsedToday = remember(draft.postAiCalibrationEnabled, draft.aiCalibrationMode) {
                PostAiCalibrator.peekPersistedUsedToday(context)
            }
            val postRemBudget = remember(draft.postAiCalibrationEnabled, draft.aiCalibrationMode, postUsedToday) {
                PostAiCalibrator.peekPersistedRemainingBudget(context, draft.aiCalibrationMode)
            }
            TonalCard(colors = colors, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                StudioAccordion(
                    title = "6. AI 推荐增强",
                    subtitle = "${draft.aiCalibrationMode.label} · 帖子 AI ${if (draft.postAiCalibrationEnabled) "已授权" else "关闭"}",
                    expanded = expandedGroup == 5,
                    colors = colors,
                    onToggle = { expandedGroup = if (expandedGroup == 5) -1 else 5 },
                ) {
                    Text("视频/综合 AI 校准模式", fontSize = 13.sp, color = colors.textSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(colors.elevated).padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        AiCalibrationMode.entries.forEach { mode ->
                            val sel = draft.aiCalibrationMode == mode
                            val shortName = when (mode) {
                                AiCalibrationMode.OFF -> "关闭"
                                AiCalibrationMode.WIFI_ONLY -> "Wi-Fi"
                                AiCalibrationMode.TOKEN_SAVER -> "省流"
                                AiCalibrationMode.STANDARD -> "标准"
                                AiCalibrationMode.DEEP -> "深度"
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (sel) colors.accent else Color.Transparent)
                                    .clickable { onUpdateDraft(draft.copy(aiCalibrationMode = mode)) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(shortName, fontSize = 11.5.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, color = if (sel) colors.onAccent else colors.textSecondary)
                            }
                        }
                    }
                    if (draft.aiCalibrationMode != AiCalibrationMode.OFF) {
                        StudioCompactSlider("AI 校准强度", draft.aiCalibrationStrength, 0..100, "%", colors) {
                            onUpdateDraft(draft.copy(aiCalibrationStrength = it))
                        }
                    }
                    StudioLabeledSwitch(
                        title = "帖子专区 AI 推荐增强",
                        subtitle = if (draft.postAiCalibrationEnabled && draft.aiCalibrationMode != AiCalibrationMode.OFF) {
                            "今日剩余 $postRemBudget/${draft.aiCalibrationMode.dailyCallBudget} 次（已用 $postUsedToday 次）· 后台预热不消耗额度"
                        } else {
                            "默认关闭 · 仅使用本地算法，后台预热不会调用外部 AI"
                        },
                        checked = draft.postAiCalibrationEnabled,
                        colors = colors,
                        onCheckedChange = { onUpdateDraft(draft.copy(postAiCalibrationEnabled = it)) },
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.elevated)
                            .clickable(enabled = !isRunningBias, onClick = onRunBiasAnalysis)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isRunningBias) {
                                CircularProgressIndicator(modifier = Modifier.size(15.dp), color = colors.accent, strokeWidth = 2.dp)
                            }
                            Text(if (isRunningBias) "正在分析近期推荐偏差…" else "AI 偏差分析 · 检查近期推荐结构", fontSize = 13.5.sp, color = colors.textPrimary)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Group 7: 方案与数据管理
            TonalCard(colors = colors, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                StudioAccordion(
                    title = "7. 方案与数据管理",
                    subtitle = "导入、导出、复制、撤销与诊断信息",
                    expanded = expandedGroup == 6,
                    colors = colors,
                    onToggle = { expandedGroup = if (expandedGroup == 6) -1 else 6 },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenPresets).padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("管理全部方案（复制 / 导出 / 导入 / 恢复默认）", fontSize = 13.5.sp, color = colors.textPrimary)
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(18.dp))
                    }
                    HorizontalDivider(color = colors.hairline)
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenDiagnostics).padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("开发者推荐诊断信息", fontSize = 13.5.sp, color = colors.textMuted)
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

// =========================================================================
// Bottom Sheets (Mix Ratio, Content Sources, Style, AI Proposal)
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MixRatioBottomSheet(
    draft: RecommendationProfile,
    colors: StudioColors,
    onUpdateDraft: (RecommendationProfile) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val currentPreset = AlgorithmStudioMapper.displayMixPresetFor(draft.homeLiveRatioPercent)
    var showCustomSlider by remember { mutableStateOf(currentPreset == AlgorithmStudioMapper.MixRatioPreset.CUSTOM) }
    var showPerScene by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.elevated,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("视频与直播比例", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Text("选择首页推荐的目标比例；当库存不足或网络受限时会自动尽力匹配。", fontSize = 12.sp, color = colors.textMuted)

            AlgorithmStudioMapper.MixRatioPreset.entries.forEach { preset ->
                val sel = if (showCustomSlider) preset == AlgorithmStudioMapper.MixRatioPreset.CUSTOM else currentPreset == preset
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (sel) colors.accentSoft else colors.card)
                        .border(if (sel) 1.dp else 0.dp, if (sel) colors.accentBorder else Color.Transparent, RoundedCornerShape(14.dp))
                        .clickable {
                            if (preset == AlgorithmStudioMapper.MixRatioPreset.CUSTOM) {
                                showCustomSlider = true
                            } else {
                                showCustomSlider = false
                                onUpdateDraft(AlgorithmStudioMapper.applyHomeMixPreset(draft, preset))
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(preset.label, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = if (sel) colors.accent else colors.textPrimary)
                        Text(preset.subtitle, fontSize = 12.sp, color = colors.textMuted)
                    }
                    if (sel) {
                        Icon(Icons.Rounded.Check, contentDescription = "已选", tint = colors.accent, modifier = Modifier.size(18.dp))
                    }
                }
            }

            AnimatedVisibility(visible = showCustomSlider) {
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.card).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "视频 ${100 - draft.homeLiveRatioPercent}% · 直播 ${draft.homeLiveRatioPercent}%",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accent,
                    )
                    Slider(
                        value = draft.homeLiveRatioPercent.toFloat(),
                        onValueChange = { onUpdateDraft(draft.copy(homeLiveRatioPercent = it.roundToInt().coerceIn(0, 100))) },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = colors.accent, inactiveTrackColor = colors.elevated),
                    )
                }
            }

            HorizontalDivider(color = colors.hairline)

            Row(
                modifier = Modifier.fillMaxWidth().clickable { showPerScene = !showPerScene }.padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("分别设置不同场景（竖屏 / 横屏）", fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = colors.textSecondary)
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(20.dp))
            }

            AnimatedVisibility(visible = showPerScene) {
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.card).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StudioCompactSlider("首页推荐直播比例", draft.homeLiveRatioPercent, 0..100, "%", colors) {
                        onUpdateDraft(draft.copy(homeLiveRatioPercent = it))
                    }
                    StudioCompactSlider("竖屏视频直播比例", draft.verticalLiveRatioPercent, 0..100, "%", colors) {
                        onUpdateDraft(draft.copy(verticalLiveRatioPercent = it))
                    }
                    StudioCompactSlider("横屏播放直播比例", draft.landscapeLiveRatioPercent, 0..100, "%", colors) {
                        onUpdateDraft(draft.copy(landscapeLiveRatioPercent = it))
                    }
                    TextButton(
                        onClick = { onUpdateDraft(AlgorithmStudioMapper.syncHomeMixToOtherScenes(draft)) },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text("同步首页比例到其他场景", color = colors.accent, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ContentSourcesBottomSheet(
    draft: RecommendationProfile,
    isInternationalAvailable: Boolean,
    colors: StudioColors,
    onUpdateDraft: (RecommendationProfile) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showWeightTuner by remember { mutableStateOf(false) }

    val videoShares = remember(draft.videoPlatforms) { AlgorithmStudioMapper.normalizedPlatformShares(draft.videoPlatforms) }
    val liveShares = remember(draft.livePlatforms) { AlgorithmStudioMapper.normalizedPlatformShares(draft.livePlatforms) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.elevated,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("内容来源", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)

            Text("视频来源", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
            TonalCard(colors = colors, containerColor = colors.card, contentPadding = PaddingValues(14.dp)) {
                listOf("bilibili" to "哔哩哔哩", "acfun" to "AcFun").forEachIndexed { idx, (key, label) ->
                    if (idx > 0) HorizontalDivider(color = colors.hairline)
                    val cfg = draft.videoPlatforms[key] ?: PlatformWeightConfig(enabled = key == "bilibili", weight = 50)
                    val share = videoShares[key]
                    PlatformSourceRow(
                        label = label,
                        enabled = cfg.enabled,
                        weight = cfg.weight,
                        estimatedShare = share,
                        showWeightTuner = showWeightTuner,
                        colors = colors,
                        onToggle = { on ->
                            onUpdateDraft(draft.copy(videoPlatforms = draft.videoPlatforms + (key to cfg.copy(enabled = on))))
                        },
                        onWeightChange = { w ->
                            onUpdateDraft(draft.copy(videoPlatforms = draft.videoPlatforms + (key to cfg.copy(weight = w))))
                        },
                    )
                }
            }

            Text("直播来源", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
            TonalCard(colors = colors, containerColor = colors.card, contentPadding = PaddingValues(14.dp)) {
                val allLives = listOf(
                    LivePlatform.BILIBILI to "哔哩哔哩直播",
                    LivePlatform.HUYA to "虎牙直播",
                    LivePlatform.DOUYU to "斗鱼直播",
                    LivePlatform.ACFUN to "AcFun 直播",
                    LivePlatform.YOUTUBE to "YouTube 直播",
                    LivePlatform.TWITCH to "Twitch 直播",
                )
                allLives.forEachIndexed { idx, (plat, label) ->
                    val isIntl = plat == LivePlatform.YOUTUBE || plat == LivePlatform.TWITCH
                    val unavailable = isIntl && !isInternationalAvailable
                    if (idx > 0) HorizontalDivider(color = colors.hairline)
                    val cfg = draft.livePlatforms[plat.name] ?: PlatformWeightConfig(enabled = false, weight = 10)
                    val share = if (!unavailable) liveShares[plat.name] else null
                    PlatformSourceRow(
                        label = label,
                        enabled = cfg.enabled,
                        weight = cfg.weight,
                        estimatedShare = share,
                        unavailableHint = if (unavailable) "当前网络暂不可用（已保留你的偏好）" else null,
                        showWeightTuner = showWeightTuner && !unavailable,
                        colors = colors,
                        onToggle = { on ->
                            onUpdateDraft(draft.copy(livePlatforms = draft.livePlatforms + (plat.name to cfg.copy(enabled = on))))
                        },
                        onWeightChange = { w ->
                            onUpdateDraft(draft.copy(livePlatforms = draft.livePlatforms + (plat.name to cfg.copy(weight = w))))
                        },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().clickable { showWeightTuner = !showWeightTuner }.padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (showWeightTuner) "收起来源偏好权重" else "调整来源偏好（相对权重）", fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = colors.accent)
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun PlatformSourceRow(
    label: String,
    enabled: Boolean,
    weight: Int,
    estimatedShare: Int?,
    unavailableHint: String? = null,
    showWeightTuner: Boolean,
    colors: StudioColors,
    onToggle: (Boolean) -> Unit,
    onWeightChange: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                val sub = unavailableHint ?: if (enabled && estimatedShare != null) "预计占比约 $estimatedShare%" else null
                if (sub != null) {
                    Text(sub, fontSize = 11.5.sp, color = colors.textMuted)
                }
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = colors.accent,
                    uncheckedThumbColor = colors.textSecondary,
                    uncheckedTrackColor = colors.elevated,
                ),
            )
        }
        AnimatedVisibility(visible = showWeightTuner && enabled) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val curTier = AlgorithmStudioMapper.platformTierOf(weight)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AlgorithmStudioMapper.PlatformTier.entries.forEach { tier ->
                        val sel = curTier == tier
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(if (sel) colors.accentSoft else colors.elevated)
                                .clickable { onWeightChange(tier.targetWeight) }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(tier.label, fontSize = 11.5.sp, color = if (sel) colors.accent else colors.textSecondary, maxLines = 1)
                        }
                    }
                }
                StudioCompactSlider("精确相对权重", weight, 0..100, "", colors, onChange = onWeightChange)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StyleSelectorBottomSheet(
    draft: RecommendationProfile,
    colors: StudioColors,
    onSelectStyle: (RecommendationStrictness) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.elevated,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("推荐风格", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Text("切换推荐风格不会绕过你已设置的屏蔽规则，也不会覆盖你手动调整的高级比例。", fontSize = 12.sp, color = colors.textMuted)
            RecommendationStrictness.entries.forEach { mode ->
                val sel = draft.strictness == mode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (sel) colors.accentSoft else colors.card)
                        .border(if (sel) 1.dp else 0.dp, if (sel) colors.accentBorder else Color.Transparent, RoundedCornerShape(14.dp))
                        .clickable {
                            onSelectStyle(mode)
                            onDismiss()
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(AlgorithmStudioMapper.styleDisplayName(mode), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (sel) colors.accent else colors.textPrimary)
                        Text(AlgorithmStudioMapper.styleDescription(mode), fontSize = 12.5.sp, color = colors.textSecondary)
                    }
                    if (sel) {
                        Icon(Icons.Rounded.Check, contentDescription = "已选", tint = colors.accent, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AiProposalBottomSheet(
    headline: String,
    isLocalPreset: Boolean,
    diffLines: List<AlgorithmStudioMapper.ProfileDiffLine>,
    fallbackSummaryLines: List<String>,
    colors: StudioColors,
    onReadjust: () -> Unit,
    onAdopt: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showTechnicalDiff by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.elevated,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(com.bilipure.music.ui.components.DeepSeekIcons.Whale, contentDescription = null, tint = colors.accent, modifier = Modifier.size(20.dp))
                Text(if (isLocalPreset) "本地快捷预设预览" else "我会这样调整你的推荐", fontSize = 17.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            }
            if (isLocalPreset) {
                Text("本地规则预设（未调用外部 AI 服务）", fontSize = 11.5.sp, color = colors.accent)
            }
            if (headline.isNotBlank()) {
                Text(headline, fontSize = 13.5.sp, color = colors.textSecondary)
            }

            TonalCard(colors = colors, containerColor = colors.card, contentPadding = PaddingValues(14.dp)) {
                if (diffLines.isNotEmpty()) {
                    diffLines.forEach { line ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                            Text(
                                text = line.direction,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = when (line.direction) {
                                    "↑" -> colors.accent
                                    "↓" -> colors.textSecondary
                                    "✓" -> colors.success
                                    else -> colors.textPrimary
                                },
                            )
                            Text(line.humanText, fontSize = 13.5.sp, color = colors.textPrimary)
                        }
                    }
                } else {
                    fallbackSummaryLines.forEach { item ->
                        Text("• $item", fontSize = 13.5.sp, color = colors.textPrimary)
                    }
                }
            }

            if (diffLines.isNotEmpty()) {
                Text(
                    text = if (showTechnicalDiff) "收起详细参数变化 ∧" else "查看详细变化 >",
                    fontSize = 12.5.sp,
                    color = colors.accent,
                    modifier = Modifier.clickable { showTechnicalDiff = !showTechnicalDiff }.padding(vertical = 2.dp),
                )
                AnimatedVisibility(visible = showTechnicalDiff) {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.card).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        diffLines.forEach { line ->
                            Text(line.technicalDetail, fontSize = 11.5.sp, color = colors.textMuted)
                        }
                    }
                }
            }

            Text("采纳后仅更新当前编辑草稿，不会自动开启后台 AI 校准；点击首页「应用推荐设置」后生效。", fontSize = 11.5.sp, color = colors.textMuted)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .weight(0.8f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colors.card)
                        .clickable(onClick = onReadjust),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("重新调整", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.textSecondary)
                }
                Box(
                    modifier = Modifier
                        .weight(1.2f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colors.accent)
                        .clickable(onClick = onAdopt),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("采纳建议", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = colors.onAccent)
                }
            }
        }
    }
}
