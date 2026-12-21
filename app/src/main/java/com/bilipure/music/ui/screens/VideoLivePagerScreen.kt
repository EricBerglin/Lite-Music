package com.bilipure.music.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.ai.BiliAiMusicService
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LiveRepository
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.live.twitch.TWITCH_BRAND_COLOR_HEX
import com.bilipure.music.core.live.twitch.TwitchProvider
import com.bilipure.music.core.network.BiliApiService
import com.bilipure.music.core.preload.ContentReserveManager
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.domain.model.BiliVideoItem
import com.bilipure.music.domain.model.LittleTvTab
import com.bilipure.music.domain.model.Track
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.comicPaperBackground
import com.bilipure.music.ui.theme.pressableScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Unified HorizontalPager Host for Little TV Video Feed (Page 0) <-> Bilibili Live Feed (Page 1):
 * - Finger-tracked real-time HorizontalPager swipe (left swipe from Video -> Live; right swipe -> Video)
 * - Shared minimalist collapsible top bar: `[小电视]  [直播]  [追番]       [搜索] [音乐]`
 * - Smooth pager-fraction-interpolated selection colors & indicator pill
 * - Preserves completely independent state, categories, scroll positions, and search entry for both pages
 * - Back navigation hierarchy: LiveHome (Page 1) -> LittleTv (Page 0) -> Music Home
 */
@Composable
fun VideoLivePagerScreen(
    biliApi: BiliApiService,
    aiMusicService: BiliAiMusicService,
    liveRepository: LiveRepository,
    twitchRepository: LiveRepository? = null,
    twitchProvider: TwitchProvider? = null,
    preferences: AppPreferences? = null,
    reserveManager: ContentReserveManager? = null,
    initialPage: Int = 0,
    onPageChanged: (Int) -> Unit = {},
    initialSelectedVideoTab: LittleTvTab = LittleTvTab.HOME,
    onSelectVideoTab: (LittleTvTab) -> Unit = {},
    cachedTabVideos: MutableMap<LittleTvTab, List<BiliVideoItem>>? = null,
    cachedTabScrollPos: MutableMap<LittleTvTab, Pair<Int, Int>>? = null,
    liveHomeUiCache: LiveHomeUiCache,
    twitchHomeUiCache: TwitchHomeUiCache = remember { TwitchHomeUiCache() },
    selectedLivePlatform: LivePlatform = LivePlatform.BILIBILI,
    onSelectLivePlatform: (LivePlatform) -> Unit = {},
    isBiliLoggedIn: Boolean,
    onOpenVideoSearch: () -> Unit,
    onOpenLiveSearch: () -> Unit,
    onOpenMyProfile: () -> Unit,
    onOpenAnimeHub: () -> Unit,
    onOpenQrLogin: () -> Unit,
    onOpenVideo: (BiliVideoItem) -> Unit,
    onOpenLiveRoom: (LiveRoom) -> Unit,
    onPlayAudioOnly: (Track) -> Unit,
    onExitToMusic: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val biliPink = palette.brandAccent

    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, 1),
        pageCount = { 2 },
    )
    var isTopHeaderVisible by remember { mutableStateOf(true) }

    LaunchedEffect(pagerState.currentPage) {
        onPageChanged(pagerState.currentPage)
        // Always reveal header cleanly when switching between Video and Live
        isTopHeaderVisible = true
    }

    // Lightweight idle live metadata prefetch when user browses Little TV video feed
    LaunchedEffect(Unit) {
        delay(2_200L)
        if (liveHomeUiCache.categories.isEmpty() || liveHomeUiCache.roomsByKey["recommend"].isNullOrEmpty()) {
            runCatching { liveRepository.warmUpHomeMetadataIfIdle() }
        }
    }

    // Exact BackHandler hierarchy: Page 1 (Live) -> Page 0 (Video) -> Music Home
    BackHandler {
        if (pagerState.currentPage == 1) {
            scope.launch { pagerState.animateScrollToPage(0) }
        } else {
            onExitToMusic()
        }
    }

    // Smooth 0f..1f progress following finger drag in real time
    val liveFraction = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
    val videoTitleColor = lerp(palette.textPrimary, palette.textSecondary, liveFraction)
    val liveTitleColor = lerp(palette.textSecondary, palette.accent, liveFraction)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.feedPageBg)
            .comicPaperBackground(palette)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Shared Minimalist Collapsible Top Bar: [小电视] [直播] [追番]      [搜索] [音乐]
        AnimatedVisibility(
            visible = isTopHeaderVisible,
            enter = expandVertically(tween(200, easing = FastOutSlowInEasing)) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(130)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // [小电视] tab (tapping on Page 1 switches to Video; tapping on Page 0 opens My Profile!)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .pressableScale(0.96f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (pagerState.currentPage == 0) {
                                    onOpenMyProfile()
                                } else {
                                    scope.launch { pagerState.animateScrollToPage(0) }
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            BiliPinkLittleTvIcon(
                                size = 26.dp,
                                pinkColor = lerp(biliPink, palette.textMuted, liveFraction * 0.55f),
                            )
                            Text(
                                text = "小电视",
                                fontSize = (19.5f - liveFraction * 2.5f).sp,
                                fontWeight = if (liveFraction < 0.5f) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = videoTitleColor,
                                letterSpacing = (-0.2).sp,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .width((20f * (1f - liveFraction)).dp)
                                .height(2.4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(palette.accent.copy(alpha = (1f - liveFraction).coerceIn(0f, 1f))),
                        )
                    }

                    // [直播] tab
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .pressableScale(0.96f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch { pagerState.animateScrollToPage(1) }
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "直播",
                            fontSize = (16.5f + liveFraction * 3.0f).sp,
                            fontWeight = if (liveFraction >= 0.5f) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = liveTitleColor,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Spacer(Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .width((20f * liveFraction).dp)
                                .height(2.4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(palette.accent.copy(alpha = liveFraction.coerceIn(0f, 1f))),
                        )
                    }

                    // [追番] pill (preserves Kazumi companion 100%)
                    Box(
                        modifier = Modifier
                            .height(26.dp)
                            .pressableScale(0.95f)
                            .clip(RoundedCornerShape(50))
                            .background(biliPink.copy(alpha = if (palette.isDark) 0.18f else 0.11f))
                            .border(
                                width = 0.8.dp,
                                color = biliPink.copy(alpha = if (palette.isDark) 0.42f else 0.28f),
                                shape = RoundedCornerShape(50),
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenAnimeHub()
                            }
                            .padding(horizontal = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "追番",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = biliPink,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                // Right actions: context-aware Search (Video vs Live) + Return to Music pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .pressableScale()
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (pagerState.currentPage == 1) {
                                    onOpenLiveSearch()
                                } else {
                                    onOpenVideoSearch()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = if (pagerState.currentPage == 1) "搜索直播" else "搜索视频",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .height(30.dp)
                            .pressableScale()
                            .clip(RoundedCornerShape(50))
                            .background(palette.bgElevated)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onExitToMusic()
                            }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "音乐",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        // Finger-tracked HorizontalPager: Page 0 = Little TV Video Feed, Page 1 = Bilibili Live Feed
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) { page ->
            if (page == 0) {
                LittleTvFeedScreen(
                    biliApi = biliApi,
                    aiMusicService = aiMusicService,
                    reserveManager = reserveManager,
                    initialSelectedTab = initialSelectedVideoTab,
                    onSelectTab = onSelectVideoTab,
                    cachedTabVideos = cachedTabVideos,
                    cachedTabScrollPos = cachedTabScrollPos,
                    onOpenSearch = onOpenVideoSearch,
                    onOpenMyProfile = onOpenMyProfile,
                    onOpenAnimeHub = onOpenAnimeHub,
                    onOpenQrLogin = onOpenQrLogin,
                    onOpenVideo = onOpenVideo,
                    onPlayAudioOnly = onPlayAudioOnly,
                    onExitToMusic = onExitToMusic,
                    embeddedInPager = true,
                    onTopHeaderVisibilityChange = { vis ->
                        if (pagerState.currentPage == 0) isTopHeaderVisible = vis
                    },
                )
            } else {
                val hasTwitch = twitchRepository != null && twitchProvider != null && preferences != null
                val twitchPurple = Color(TWITCH_BRAND_COLOR_HEX)
                Column(modifier = Modifier.fillMaxSize()) {
                    if (hasTwitch) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(palette.bgElevated)
                                    .border(0.7.dp, palette.divider, RoundedCornerShape(50))
                                    .padding(3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                val biliSelected = selectedLivePlatform == LivePlatform.BILIBILI
                                val twitchSelected = selectedLivePlatform == LivePlatform.TWITCH

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (biliSelected) palette.accentFill else Color.Transparent)
                                        .clickable {
                                            if (!biliSelected) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                isTopHeaderVisible = true
                                                onSelectLivePlatform(LivePlatform.BILIBILI)
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 5.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "哔哩哔哩",
                                        fontSize = 12.sp,
                                        fontWeight = if (biliSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (biliSelected) palette.onAccentFill else palette.textSecondary,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (twitchSelected) twitchPurple else Color.Transparent)
                                        .clickable {
                                            if (!twitchSelected) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                isTopHeaderVisible = true
                                                onSelectLivePlatform(LivePlatform.TWITCH)
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 5.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(if (twitchSelected) Color.White else twitchPurple),
                                        )
                                        Text(
                                            text = "Twitch",
                                            fontSize = 12.sp,
                                            fontWeight = if (twitchSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (twitchSelected) Color.White else palette.textSecondary,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }

                            Text(
                                text = if (selectedLivePlatform == LivePlatform.TWITCH) "游客聚合" else "官方分区",
                                fontSize = 11.sp,
                                color = palette.textMuted,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        if (selectedLivePlatform == LivePlatform.TWITCH && twitchRepository != null && twitchProvider != null && preferences != null) {
                            TwitchLiveHomePane(
                                twitchRepository = twitchRepository,
                                twitchProvider = twitchProvider,
                                preferences = preferences,
                                uiCache = twitchHomeUiCache,
                                onOpenRoom = onOpenLiveRoom,
                            )
                        } else {
                            LiveHomeScreen(
                                liveRepository = liveRepository,
                                isBiliLoggedIn = isBiliLoggedIn,
                                uiCache = liveHomeUiCache,
                                onOpenRoom = onOpenLiveRoom,
                                onTopHeaderVisibilityChange = { vis ->
                                    if (pagerState.currentPage == 1) isTopHeaderVisible = vis
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
