package com.bilipure.music.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.SwipeDown
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewQuilt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.ui.theme.LocalReducedMotion
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.launch

// Obsidian Sakura tokens matching our Stitch Onboarding Designs
private val OnbCanvas = Color(0xFF0E0E12)
private val OnbSurface = Color(0xFF16161D)
private val OnbSurfaceHigh = Color(0xFF1F1F28)
private val OnbHairline = Color(0x16FFFFFF)
private val OnbPink = Color(0xFFFF6B9D)
private val OnbPinkSoft = Color(0x22FF6B9D)
private val OnbInk = Color(0xFFF3F3F7)
private val OnbSubInk = Color(0xFFA0A0AE)

private data class OnboardingFeatureChip(
    val icon: ImageVector,
    val label: String,
)

private data class OnboardingPageSpec(
    val badge: String,
    val headline: String,
    val subtitle: String,
    val chips: List<OnboardingFeatureChip>,
)

private val ONBOARDING_PAGES = listOf(
    OnboardingPageSpec(
        badge = "MikuMiku · 01 / 05",
        headline = "从听歌到看视频，只需一次下拉",
        subtitle = "一楼是纯净音乐空间，下拉直达二楼视频、直播与图文社区，一滑切换全场景影音体验。",
        chips = listOf(
            OnboardingFeatureChip(Icons.Rounded.Headphones, "一楼纯净音乐"),
            OnboardingFeatureChip(Icons.Rounded.LiveTv, "二楼视频直播"),
            OnboardingFeatureChip(Icons.Rounded.Forum, "X 风格图文流"),
            OnboardingFeatureChip(Icons.Rounded.SwipeDown, "丝滑手势直达"),
        ),
    ),
    OnboardingPageSpec(
        badge = "AI 算法工作室 · 02 / 05",
        headline = "你的推荐，由你决定",
        subtitle = "一句话让 AI 定制你的专属算法，自由调节平台权重、兴趣分区、探索比例与去重规则。",
        chips = listOf(
            OnboardingFeatureChip(com.bilipure.music.ui.components.DeepSeekIcons.Whale, "自然语言定制"),
            OnboardingFeatureChip(Icons.Rounded.Tune, "AI 辅助校准"),
            OnboardingFeatureChip(Icons.Rounded.Hub, "多维兴趣画像"),
            OnboardingFeatureChip(Icons.Rounded.CloudSync, "多模型自由接入"),
        ),
    ),
    OnboardingPageSpec(
        badge = "全平台聚合 · 03 / 05",
        headline = "一个应用，聚合多个影音娱乐平台",
        subtitle = "融合 B站、AcFun、虎牙、斗鱼、Twitch、YouTube 精彩视频与直播，关注主播开播统一胶囊提醒。",
        chips = listOf(
            OnboardingFeatureChip(com.bilipure.music.ui.components.DeepSeekIcons.Whale, "跨平台混合推荐"),
            OnboardingFeatureChip(Icons.Rounded.NotificationsActive, "开播胶囊聚合"),
            OnboardingFeatureChip(Icons.Rounded.ViewQuilt, "竖屏/单双列布局"),
            OnboardingFeatureChip(Icons.Rounded.Movie, "独立追番入口"),
        ),
    ),
    OnboardingPageSpec(
        badge = "音乐空间 · 04 / 05",
        headline = "导入熟悉的歌单，重新发现音乐",
        subtitle = "一键重建跨平台歌单并智能匹配音源；支持透明唱片、黑胶、樱花飘落、双语歌词与均衡器。",
        chips = listOf(
            OnboardingFeatureChip(Icons.Rounded.QueueMusic, "跨平台歌单重建"),
            OnboardingFeatureChip(com.bilipure.music.ui.components.DeepSeekIcons.Whale, "AI 识歌与心动推荐"),
            OnboardingFeatureChip(Icons.Rounded.Album, "多款唱片样式"),
            OnboardingFeatureChip(Icons.Rounded.DownloadDone, "离线缓存与定时"),
        ),
    ),
    OnboardingPageSpec(
        badge = "AI 与扩展生态 · 05 / 05",
        headline = "不止影音，更是你的 AI 随身空间",
        subtitle = "融合 AI 内容分析与总结、电子书阅读、内置浏览器与云端同步，随时可在「个人主页 · 功能介绍」再次回顾。",
        chips = emptyList(),
    ),
)

/**
 * Full-screen Stitch-designed 5-card feature onboarding carousel (Obsidian Sakura design system).
 * - Automatically shown on first launch (`isReplay = false`).
 * - Replayable anytime via MikuMiku Account Profile -> 「功能介绍」 (`isReplay = true`).
 */
@Composable
fun MikuOnboardingScreen(
    isReplay: Boolean = false,
    onFinish: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val reducedMotion = LocalReducedMotion.current
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { ONBOARDING_PAGES.size })

    BackHandler(enabled = true) {
        if (pagerState.currentPage > 0) {
            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
        } else {
            onFinish()
        }
    }

    val spinTransition = rememberInfiniteTransition(label = "onbVinyl")
    val vinylAngle by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "vinylAngle",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OnbCanvas)
            .background(
                Brush.radialGradient(
                    colors = listOf(OnbPink.copy(alpha = 0.14f), Color.Transparent),
                    radius = 900f,
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: page badge + skip/close
            val activeSpec = ONBOARDING_PAGES[pagerState.currentPage]
            val isLastPage = pagerState.currentPage == ONBOARDING_PAGES.lastIndex
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(OnbSurfaceHigh)
                        .border(0.7.dp, OnbHairline, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(OnbPink),
                    )
                    Text(
                        text = activeSpec.badge,
                        color = OnbInk.copy(alpha = 0.90f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                if (isLastPage && !isReplay) {
                    Text(
                        text = "随时可在个人主页重看",
                        color = OnbSubInk,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                } else {
                    Text(
                        text = if (isReplay) "关闭" else "跳过",
                        color = OnbInk.copy(alpha = 0.85f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onFinish()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            // Swipeable 5-page horizontal carousel
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { pageIdx ->
                val spec = ONBOARDING_PAGES[pageIdx]
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Spacer(Modifier.height(10.dp))

                    // Hero Visual Showcase matching each Stitch card
                    when (pageIdx) {
                        0 -> DualFloorHeroVisual(vinylAngle = if (reducedMotion) 0f else vinylAngle)
                        1 -> AiStudioHeroVisual()
                        2 -> MultiPlatformHeroVisual()
                        3 -> MusicPlaylistHeroVisual(vinylAngle = if (reducedMotion) 0f else vinylAngle)
                        else -> EcosystemBentoHeroVisual()
                    }

                    Spacer(Modifier.height(22.dp))

                    // Typography & 2x2 Feature Pills
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = spec.headline,
                            color = OnbInk,
                            fontSize = 25.sp,
                            lineHeight = 33.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = spec.subtitle,
                            color = OnbSubInk,
                            fontSize = 14.sp,
                            lineHeight = 22.sp,
                        )

                        if (spec.chips.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                spec.chips.chunked(2).forEach { rowChips ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        rowChips.forEach { chip ->
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(OnbSurface)
                                                    .border(0.7.dp, OnbHairline, RoundedCornerShape(14.dp))
                                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(
                                                    imageVector = chip.icon,
                                                    contentDescription = null,
                                                    tint = OnbPink,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Text(
                                                    text = chip.label,
                                                    color = OnbInk.copy(alpha = 0.92f),
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                }
            }

            // Bottom Footer: 5-segment progress pill + Primary CTA
            if (isLastPage) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    OnboardingProgressDots(
                        total = ONBOARDING_PAGES.size,
                        current = pagerState.currentPage,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .pressableScale(0.97f)
                            .shadow(16.dp, CircleShape, ambientColor = OnbPink.copy(alpha = 0.35f), spotColor = OnbPink.copy(alpha = 0.45f))
                            .clip(CircleShape)
                            .background(OnbPink)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onFinish()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = if (isReplay) "返回个人主页" else "开启 MikuMiku 之旅",
                                color = Color(0xFF1D0410),
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = Color(0xFF1D0410),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    OnboardingProgressDots(
                        total = ONBOARDING_PAGES.size,
                        current = pagerState.currentPage,
                    )
                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .pressableScale(0.96f)
                            .shadow(14.dp, CircleShape, ambientColor = OnbPink.copy(alpha = 0.3f), spotColor = OnbPink.copy(alpha = 0.4f))
                            .clip(CircleShape)
                            .background(OnbPink)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch {
                                    pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(ONBOARDING_PAGES.lastIndex))
                                }
                            }
                            .padding(horizontal = 28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "下一页",
                                color = Color(0xFF1D0410),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = Color(0xFF1D0410),
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingProgressDots(
    total: Int,
    current: Int,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        repeat(total) { idx ->
            val active = idx == current
            val w by animateDpAsState(
                targetValue = if (active) 24.dp else 6.dp,
                animationSpec = tween(220),
                label = "onbDotW",
            )
            Box(
                modifier = Modifier
                    .width(w)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(if (active) OnbPink else Color(0xFF3A3A46)),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Card 1 Hero Visual: Dual-Floor Spatial Architecture
// ---------------------------------------------------------------------------
@Composable
private fun DualFloorHeroVisual(vinylAngle: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(OnbSurface)
            .border(0.8.dp, OnbHairline, RoundedCornerShape(24.dp))
            .padding(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // 1F Music card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(OnbSurfaceHigh)
                    .border(0.7.dp, OnbHairline, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(OnbPinkSoft)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = OnbPink, modifier = Modifier.size(12.dp))
                        Text("1F 音乐空间", color = OnbPink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text("Hi-Res · 无损音源", color = OnbSubInk, fontSize = 11.sp)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Spinning Obsidian Sakura Vinyl Disc
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .rotate(vinylAngle)
                            .clip(CircleShape)
                            .background(Color(0xFF0A0A0E))
                            .border(2.dp, Color(0xFF2B2B36), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .border(1.dp, Color(0xFF22222B), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(OnbPink),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF0E0E12)),
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("夜に駆ける (Into The Night)", color = OnbInk, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("YOASOBI · THE BOOK", color = OnbSubInk, fontSize = 11.5.sp, maxLines = 1)
                        Spacer(Modifier.height(2.dp))
                        Text("沈むように溶けてゆくように", color = OnbPink.copy(alpha = 0.92f), fontSize = 11.5.sp, maxLines = 1)
                        Text("如同沉溺般 逐渐融化消散", color = OnbSubInk, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }

            // Pull-down Gesture Pill Bridge
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(OnbPink)
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("下拉进入二楼", color = Color(0xFF1D0410), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Icon(Icons.Rounded.KeyboardDoubleArrowDown, contentDescription = null, tint = Color(0xFF1D0410), modifier = Modifier.size(14.dp))
                }
            }

            // 2F Community Preview Row
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("2F 全场景社区", color = OnbInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("视频 · 直播 · 图文", color = OnbSubInk, fontSize = 11.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MiniFloorPreviewTile(
                        badge = "04:12",
                        badgeLive = false,
                        title = "MV 现场直拍",
                        sub = "4K 60fps",
                        modifier = Modifier.weight(1f),
                    )
                    MiniFloorPreviewTile(
                        badge = "LIVE",
                        badgeLive = true,
                        title = "深夜歌回电台",
                        sub = "1.2w 在听",
                        modifier = Modifier.weight(1f),
                    )
                    MiniFloorPreviewTile(
                        badge = "帖子",
                        badgeLive = false,
                        title = "@Miku酱",
                        sub = "新专辑循环中!",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniFloorPreviewTile(
    badge: String,
    badgeLive: Boolean,
    title: String,
    sub: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(OnbSurfaceHigh)
            .border(0.6.dp, OnbHairline, RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (badgeLive) OnbPinkSoft else Color(0xFF2B2B36))
                .padding(horizontal = 7.dp, vertical = 2.dp),
        ) {
            Text(
                text = if (badgeLive) "● LIVE" else badge,
                color = if (badgeLive) OnbPink else OnbSubInk,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Text(title, color = OnbInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(sub, color = OnbSubInk, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------------------------------------------------------------------------
// Card 2 Hero Visual: AI Algorithm Studio
// ---------------------------------------------------------------------------
@Composable
private fun AiStudioHeroVisual() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(OnbSurface)
            .border(0.8.dp, OnbHairline, RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // AI Natural Language Prompt Input Mockup
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(OnbSurfaceHigh)
                .border(0.8.dp, OnbPink.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(com.bilipure.music.ui.components.DeepSeekIcons.Whale, contentDescription = null, tint = OnbPink, modifier = Modifier.size(16.dp))
            Text(
                text = "最近想多看摄影与科技教程，减少水帖",
                color = OnbInk,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(OnbPink),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = Color(0xFF1D0410), modifier = Modifier.size(15.dp))
            }
        }

        // Three glowing Sakura Sliders
        StudioPreviewSlider(label = "兴趣匹配", percent = 85)
        StudioPreviewSlider(label = "探索新内容", percent = 40)
        StudioPreviewSlider(label = "平台权重", percent = 65)

        // Three dynamic interest layer chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("长期画像" to false, "近期偏好" to true, "当前会话" to false).forEach { (label, active) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (active) OnbPinkSoft else OnbSurfaceHigh)
                        .border(0.8.dp, if (active) OnbPink.copy(alpha = 0.55f) else OnbHairline, CircleShape)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (active) OnbPink else OnbSubInk,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioPreviewSlider(label: String, percent: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, color = OnbInk, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text("$percent%", color = OnbPink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(Color(0xFF282834)),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(percent / 100f)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(OnbPink.copy(alpha = 0.78f), OnbPink))),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Card 3 Hero Visual: Multi-Platform Live Capsules + Mixed Bento
// ---------------------------------------------------------------------------
@Composable
private fun MultiPlatformHeroVisual() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(OnbSurface)
            .border(0.8.dp, OnbHairline, RoundedCornerShape(24.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Multi-platform live capsule rail
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                Triple("B站", Color(0xFFFB7299), "直播中"),
                Triple("虎牙", Color(0xFFFFA928), "直播中"),
                Triple("斗鱼", Color(0xFFFF6D2C), "直播中"),
                Triple("Twitch", Color(0xFF9146FF), "LIVE"),
            ).forEach { (plat, color, status) ->
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(OnbSurfaceHigh)
                        .border(0.8.dp, color.copy(alpha = 0.40f), CircleShape)
                        .padding(horizontal = 7.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(color),
                    )
                    Column {
                        Text(plat, color = OnbInk, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(status, color = color, fontSize = 8.5.sp, maxLines = 1)
                    }
                }
            }
        }

        // 2-column Bento showcase
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(OnbSurfaceHigh)
                        .border(0.7.dp, OnbHairline, RoundedCornerShape(16.dp))
                        .padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("B站 · 视频", color = OnbPink, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                        Text("12:48", color = OnbSubInk, fontSize = 10.5.sp)
                    }
                    Text("独立动画视觉赏析与分镜拆解", color = OnbInk, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp)
                    Text("18.4万播放", color = OnbSubInk, fontSize = 10.5.sp)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(OnbSurfaceHigh)
                        .border(0.7.dp, OnbHairline, RoundedCornerShape(16.dp))
                        .padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text("@Kuro_Studio · 2m", color = OnbPink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text("今晚 20:00 新曲 MV 同步首播，欢迎来直播间互动…", color = OnbInk.copy(alpha = 0.90f), fontSize = 11.5.sp, lineHeight = 16.sp, maxLines = 2)
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF2B1836), Color(0xFF1D1A2B), Color(0xFF36172B)),
                            ),
                        )
                        .border(0.8.dp, OnbPink.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                        .padding(11.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .clip(CircleShape)
                            .background(Color(0x88000000))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text("竖屏精选", color = OnbInk, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(
                        modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Live 现场高能片段", color = OnbInk, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = OnbPink, modifier = Modifier.size(18.dp))
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(OnbSurfaceHigh)
                        .border(0.7.dp, OnbHairline, RoundedCornerShape(16.dp))
                        .padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("追番 · 更新至 08", color = OnbPink, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("星穹彼岸的回响", color = OnbInk, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("每周五 23:00 更新", color = OnbSubInk, fontSize = 10.5.sp)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Card 4 Hero Visual: Cross-Platform Playlist Reconstruction + Vinyl Lyrics
// ---------------------------------------------------------------------------
@Composable
private fun MusicPlaylistHeroVisual(vinylAngle: Float) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(OnbSurface)
            .border(0.8.dp, OnbHairline, RoundedCornerShape(24.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Upper playlist migration card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(OnbSurfaceHigh)
                .border(0.7.dp, OnbHairline, RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SourceMiniTag("网易云")
                    SourceMiniTag("QQ音乐")
                    SourceMiniTag("酷狗")
                }
                Text("跨平台歌单智能识别", color = OnbSubInk, fontSize = 11.sp)
            }
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = OnbPink, modifier = Modifier.size(16.dp))
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(OnbPinkSoft)
                    .border(0.8.dp, OnbPink.copy(alpha = 0.45f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = OnbPink, modifier = Modifier.size(12.dp))
                Text("智能锁源", color = OnbPink, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Lower Vinyl & Bilingual Lyrics preview
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(OnbSurfaceHigh)
                .border(0.7.dp, OnbHairline, RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF101016)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .rotate(vinylAngle)
                        .clip(CircleShape)
                        .background(Color(0xFF07070A))
                        .border(2.dp, Color(0xFF282834), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(OnbPink),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF0E0E12)),
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = OnbPink, modifier = Modifier.size(13.dp))
                    Text("双语实时歌词", color = OnbPink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                Text("桜色の風が吹く街で", color = OnbInk, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                Text("在樱花色微风吹拂的街道上", color = OnbSubInk, fontSize = 12.sp)
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF2C2C38)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.62f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(OnbPink),
                        )
                    }
                    Text("02:14", color = OnbSubInk, fontSize = 10.5.sp)
                }
            }
        }
    }
}

@Composable
private fun SourceMiniTag(label: String) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xFF282834))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(label, color = OnbInk.copy(alpha = 0.88f), fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
    }
}

// ---------------------------------------------------------------------------
// Card 5 Hero Visual: 2x2 AI & Ecosystem Bento
// ---------------------------------------------------------------------------
@Composable
private fun EcosystemBentoHeroVisual() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(OnbSurface)
            .border(0.8.dp, OnbHairline, RoundedCornerShape(24.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            EcosystemTile(
                icon = com.bilipure.music.ui.components.DeepSeekIcons.Whale,
                title = "AI 分析与长文总结",
                sub = "自动存入 AI 收藏 · DeepSeek 续聊",
                modifier = Modifier.weight(1f),
            )
            EcosystemTile(
                icon = Icons.AutoMirrored.Rounded.MenuBook,
                title = "小说阅读与电子书",
                sub = "本地书架 · Z-Library · 知乎",
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            EcosystemTile(
                icon = Icons.Rounded.Language,
                title = "内置纯净浏览器",
                sub = "阅读模式 · 广告拦截 · 多标签",
                modifier = Modifier.weight(1f),
            )
            EcosystemTile(
                icon = Icons.Rounded.CloudSync,
                title = "个性体验与生态联动",
                sub = "云同步 · 磨砂动效 · 常恒专注",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun EcosystemTile(
    icon: ImageVector,
    title: String,
    sub: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(OnbSurfaceHigh)
            .border(0.7.dp, OnbHairline, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(OnbPinkSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = OnbPink, modifier = Modifier.size(19.dp))
        }
        Text(
            text = title,
            color = OnbInk,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 18.sp,
        )
        Text(
            text = sub,
            color = OnbSubInk,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
    }
}
