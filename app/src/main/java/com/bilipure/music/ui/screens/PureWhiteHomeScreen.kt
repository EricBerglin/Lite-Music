package com.bilipure.music.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.R
import com.bilipure.music.domain.model.HomeCuratedPlaylist
import com.bilipure.music.domain.model.Track
import com.bilipure.music.player.PlaybackUiState
import com.bilipure.music.ui.components.BiliLikeBurstIcon
import com.bilipure.music.ui.components.CoverArtwork
import com.bilipure.music.ui.components.SpinningRefreshArrow
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import com.bilipure.music.ui.theme.tr
import kotlinx.coroutines.isActive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

private val HeroDisplayFont = FontFamily(
    Font(R.font.hero_display_extrabold, FontWeight.ExtraBold),
)

private data class WhiteHeroCardModel(
    val id: String,
    val subtitle: String,
    val displayTitle: String,
    val coverUrl: String,
    val miniCovers: List<String>,
    val playlist: HomeCuratedPlaylist,
)

/**
 * Lite Music 「纯白卡片」主题专属首页（精调版）：
 * 1. 极简顶栏：左上淡粉 `≡♪ 歌单` 椭圆胶囊 + 右上缩短纯白搜索胶囊 + 居中三颗粉色下拉小球
 * 2. 画框大白卡横滑：
 *    - `Daily 30`（算法 A：B 站全站热榜 + 每日日期种子轮换）
 *    - `AI Mix`（算法 B：DeepSeek / 个人收听画像关联，强制剔除 Daily 30 重复曲目与封面）
 *    - `Top Fav`（我的收藏 / 独立高赞精选）
 * 3. `日语专区 ▶` + `↻`：一次推 4 组 × 每组 10 首歌（白卡展示每组精选 3 首 + 点开完整 10 首）
 * 4. `英文推荐榜 ▶` + `↻`：独立专区，同款 4 组 × 10 首横滑白卡 + 换一批
 * 5. `私藏 / AI 歌单`：方形圆角封面横滑
 * 6. `纯音推荐榜 ▶` + `↻`：拆至私藏歌单下方，同款 4 组 × 10 首横滑白卡 + 换一批
 * 7. `华语推荐榜 ▶` + `↻`：同款 4 组 × 10 首横滑白卡 + 换一批
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PureWhiteHomeScreen(
    dailyTracks: List<Track>,
    aiMixTracks: List<Track>,
    curatedPlaylists: List<HomeCuratedPlaylist>,
    favorites: List<Track>,
    favoriteKeys: Set<String>,
    jpTracks: List<Track>,
    isRefreshingJp: Boolean,
    englishTracks: List<Track>,
    isRefreshingEnglish: Boolean,
    instrumentalTracks: List<Track>,
    isRefreshingInstrumental: Boolean,
    chineseTracks: List<Track>,
    isRefreshingChinese: Boolean,
    isRefreshing: Boolean,
    playbackState: PlaybackUiState,
    cleanTitleEnabled: Boolean,
    bottomContentPadding: PaddingValues,
    onPullRefresh: () -> Unit,
    onOpenLittleTv: () -> Unit = {},
    onRefreshJp: () -> Unit,
    onRefreshEnglish: () -> Unit,
    onRefreshInstrumental: () -> Unit,
    onRefreshChinese: () -> Unit,
    onOpenAiMatch: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenCuratedPlaylist: (HomeCuratedPlaylist) -> Unit,
    onPlayCuratedPlaylist: (HomeCuratedPlaylist) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (Track) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val pullState = rememberPullToRefreshState()
    val listState = rememberLazyListState()
    val isScrolledDown by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 36 }
    }
    val iconRotation = remember { Animatable(0f) }
    val todaySeed = remember {
        SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()).toLongOrNull() ?: 20261209L
    }

    // === Engine A: Daily 30 (Deterministic daily-date shuffle of official Bilibili hot ranking + fresh recs) ===
    val daily30 = remember(dailyTracks, todaySeed) {
        dailyTracks.distinctBy { it.uniqueKey }.shuffled(Random(todaySeed)).take(30)
    }
    val dailyKeys = remember(daily30) { daily30.map { it.uniqueKey }.toSet() }
    val dailyCover = daily30.firstOrNull()?.coverUrl.orEmpty()

    // === Engine B: AI Mix (DeepSeek AI curated or personal listening-DNA taste stream, strictly excluding Daily 30!) ===
    val aiCuratedFirst = remember(curatedPlaylists, dailyKeys, dailyCover) {
        curatedPlaylists.firstOrNull { pl ->
            pl.isAiGenerated && pl.tracks.isNotEmpty()
        }
    }
    val aiMixPool = remember(aiCuratedFirst, aiMixTracks, jpTracks, englishTracks, dailyKeys, dailyCover) {
        val raw = when {
            aiCuratedFirst != null -> aiCuratedFirst.tracks
            aiMixTracks.isNotEmpty() -> aiMixTracks
            else -> (jpTracks.take(15) + englishTracks.take(15))
        }
        val deduped = raw
            .distinctBy { it.uniqueKey }
            .filterNot { it.uniqueKey in dailyKeys }
            .ifEmpty { raw.distinctBy { it.uniqueKey } }
        // Guarantee distinct cover artwork from Daily 30!
        val distinctLeadIdx = deduped.indexOfFirst { it.coverUrl.isNotBlank() && it.coverUrl != dailyCover }
        if (distinctLeadIdx > 0) {
            listOf(deduped[distinctLeadIdx]) + deduped.filterIndexed { i, _ -> i != distinctLeadIdx }
        } else {
            deduped
        }.take(24)
    }
    val aiCover = aiMixPool.firstOrNull()?.coverUrl.orEmpty()

    // === Card 3: Top Fav (User's Favorites or distinct high-praise pool) ===
    val topFavPool = remember(favorites, chineseTracks, dailyKeys, dailyCover, aiCover) {
        val raw = if (favorites.size >= 3) {
            favorites
        } else {
            chineseTracks.filterNot { it.uniqueKey in dailyKeys }.ifEmpty { dailyTracks.reversed() }
        }
        val distinctLeadIdx = raw.indexOfFirst {
            it.coverUrl.isNotBlank() && it.coverUrl != dailyCover && it.coverUrl != aiCover
        }
        if (distinctLeadIdx > 0) {
            listOf(raw[distinctLeadIdx]) + raw.filterIndexed { i, _ -> i != distinctLeadIdx }
        } else {
            raw
        }.take(30)
    }

    val dailySubLabel = tr("每日推荐", "Daily Picks")
    val aiSubLabel = tr("私人精选", "Personal Mix")
    val favSubLabel = tr("高赞热藏", "Most Loved")
    val heroCards = remember(daily30, aiMixPool, aiCuratedFirst, topFavPool, dailySubLabel, aiSubLabel, favSubLabel) {
        val dailyPlaylist = HomeCuratedPlaylist(
            id = "pw_daily_30",
            title = "每日推荐 30 首",
            subtitle = "Daily 30 · 每日全站热榜轮换机制",
            tag = "Daily 30",
            coverUrl = daily30.firstOrNull()?.coverUrl.orEmpty(),
            tracks = daily30,
            isAiGenerated = false,
        )
        val aiPlaylist = HomeCuratedPlaylist(
            id = "pw_ai_mix",
            title = aiCuratedFirst?.title ?: "AI 私人精选",
            subtitle = aiCuratedFirst?.subtitle ?: "AI Mix · 基于你的收听画像定制",
            tag = "AI Mix",
            coverUrl = aiMixPool.firstOrNull()?.coverUrl.orEmpty(),
            tracks = aiMixPool,
            isAiGenerated = true,
        )
        val favPlaylist = HomeCuratedPlaylist(
            id = "pw_top_fav",
            title = "高赞热藏",
            subtitle = "Top Fav · 单曲循环私藏精选",
            tag = "Top Fav",
            coverUrl = topFavPool.firstOrNull()?.coverUrl.orEmpty(),
            tracks = topFavPool,
            isAiGenerated = false,
        )
        listOf(
            WhiteHeroCardModel(
                id = "hero_daily30",
                subtitle = dailySubLabel,
                displayTitle = "Daily 30",
                coverUrl = dailyPlaylist.coverUrl,
                miniCovers = dailyPlaylist.tracks.drop(1).map { it.coverUrl }.filter { it.isNotBlank() }.distinct().take(3)
                    .ifEmpty { dailyPlaylist.tracks.map { it.coverUrl }.filter { it.isNotBlank() }.take(3) },
                playlist = dailyPlaylist,
            ),
            WhiteHeroCardModel(
                id = "hero_aimix",
                subtitle = aiSubLabel,
                displayTitle = "AI Mix",
                coverUrl = aiPlaylist.coverUrl,
                miniCovers = aiPlaylist.tracks.drop(1).map { it.coverUrl }.filter { it.isNotBlank() }.distinct().take(3)
                    .ifEmpty { aiPlaylist.tracks.map { it.coverUrl }.filter { it.isNotBlank() }.take(3) },
                playlist = aiPlaylist,
            ),
            WhiteHeroCardModel(
                id = "hero_topfav",
                subtitle = favSubLabel,
                displayTitle = "Top Fav",
                coverUrl = favPlaylist.coverUrl,
                miniCovers = favPlaylist.tracks.drop(1).map { it.coverUrl }.filter { it.isNotBlank() }.distinct().take(3)
                    .ifEmpty { favPlaylist.tracks.map { it.coverUrl }.filter { it.isNotBlank() }.take(3) },
                playlist = favPlaylist,
            ),
        )
    }

    // Build 4 groups × 10 tracks for each independent zone
    val jpGroups = remember(jpTracks, dailyTracks) { buildFourGroupsOfTen(jpTracks, dailyTracks) }
    val englishGroups = remember(englishTracks, dailyTracks) { buildFourGroupsOfTen(englishTracks, dailyTracks) }
    val instrumentalGroups = remember(instrumentalTracks, dailyTracks) { buildFourGroupsOfTen(instrumentalTracks, dailyTracks) }
    val chineseGroups = remember(chineseTracks, dailyTracks) { buildFourGroupsOfTen(chineseTracks, dailyTracks) }

    val rawPullFraction = pullState.distanceFraction.coerceAtLeast(0f)
    val pullFraction = rawPullFraction.coerceAtMost(2.5f)
    val secondFloorThreshold = 1.85f
    var thresholdCrossed by remember { mutableStateOf(false) }
    var secondFloorArmed by remember { mutableStateOf(false) }
    LaunchedEffect(rawPullFraction, isRefreshing) {
        if (!isRefreshing && rawPullFraction >= 1f && !thresholdCrossed) {
            thresholdCrossed = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else if (rawPullFraction < 0.08f && !isRefreshing) {
            thresholdCrossed = false
        }
        if (!isRefreshing && rawPullFraction >= secondFloorThreshold && !secondFloorArmed) {
            secondFloorArmed = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        } else if (rawPullFraction < secondFloorThreshold - 0.18f && !isRefreshing) {
            secondFloorArmed = false
        }
    }
    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            while (isActive) {
                val start = iconRotation.value
                iconRotation.animateTo(
                    targetValue = start + 360f,
                    animationSpec = tween(durationMillis = 760, easing = LinearEasing),
                )
            }
        }
    }
    LaunchedEffect(pullFraction, isRefreshing) {
        if (!isRefreshing) {
            iconRotation.snapTo(pullFraction.coerceAtMost(1.5f) * 320f)
        }
    }

    val targetSpaceDp = when {
        isScrolledDown -> 0.dp
        isRefreshing -> 60.dp
        rawPullFraction > 0.01f -> {
            val raw = when {
                rawPullFraction <= 1f -> rawPullFraction * 66f
                rawPullFraction < secondFloorThreshold -> 66f + (rawPullFraction - 1f) * 58f
                else -> 115f + (rawPullFraction - secondFloorThreshold) * 36f
            }
            raw.coerceAtMost(148f).dp
        }
        else -> 0.dp
    }
    val pullSpaceDp by animateDpAsState(
        targetValue = targetSpaceDp,
        animationSpec = if (!isRefreshing && rawPullFraction > 0.01f && !isScrolledDown) {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh)
        } else {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
        },
        label = "pwPullSpaceDp",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas)
            .statusBarsPadding(),
    ) {
        // 1. Pinned Minimal Top Bar: Left pastel pink 「歌单」 pill + Right shorter white search pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 12.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .height(38.dp)
                    .pressableScale()
                    .clip(RoundedCornerShape(50))
                    .background(palette.accentSoft)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenAiMatch()
                    }
                    .padding(horizontal = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = tr("歌单", "Match"),
                    tint = palette.accent,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = tr("歌单", "Match"),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = palette.accent,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth(0.46f)
                    .height(38.dp)
                    .pressableScale(0.98f)
                    .shadow(
                        elevation = 4.dp,
                        shape = RoundedCornerShape(50),
                        ambientColor = Color(0x12111216),
                        spotColor = Color(0x10111216),
                    )
                    .clip(RoundedCornerShape(50))
                    .background(palette.bgSurface)
                    .clickable(onClick = onOpenSearch)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = tr("搜索", "Search"),
                    tint = palette.textSecondary,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = tr("搜索歌曲", "Search"),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = palette.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Scrollable Feed with Two-Stage Pull-Down: Stage 1 Refresh -> Stage 2 ("二楼") Little TV Portal!
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                if (secondFloorArmed || rawPullFraction >= secondFloorThreshold) {
                    secondFloorArmed = false
                    onOpenLittleTv()
                } else {
                    onPullRefresh()
                }
            },
            state = pullState,
            indicator = {},
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (pullSpaceDp > 0.5.dp) {
                    val reveal = (pullSpaceDp.value / 48f).coerceIn(0f, 1f)
                    val badgeScale = 0.72f + 0.28f * reveal
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(pullSpaceDp)
                            .clipToBounds(),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (secondFloorArmed && !isRefreshing) {
                            // Stage 2: Second-Floor Portal Banner -> Pink Little TV!
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(palette.accentSoft)
                                        .border(
                                            0.9.dp,
                                            Color(0xFFFB7299).copy(alpha = 0.35f),
                                            RoundedCornerShape(50),
                                        )
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    BiliPinkLittleTvIcon(size = 24.dp)
                                    Text(
                                        text = "松手进入小电视",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFFFB7299),
                                    )
                                }
                                Text(
                                    text = "主页 · 二次元 · 学习 · 初音未来",
                                    fontSize = 11.sp,
                                    color = palette.textMuted,
                                )
                            }
                        } else {
                            // Stage 1: Clean Rotating Sakura-Pink Arrow + subtle 2nd-floor pull hint
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .graphicsLayer {
                                            alpha = reveal
                                            scaleX = badgeScale
                                            scaleY = badgeScale
                                        }
                                        .size(36.dp)
                                        .shadow(
                                            elevation = 3.dp,
                                            shape = CircleShape,
                                            ambientColor = Color(0x14111216),
                                            spotColor = Color(0x0E111216),
                                        )
                                        .clip(CircleShape)
                                        .background(palette.bgSurface)
                                        .border(0.6.dp, (if (palette.isDark) palette.glassBorder else Color(0x10111216)), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = tr("下拉刷新", "Refresh"),
                                        tint = palette.accent,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .graphicsLayer {
                                                rotationZ = iconRotation.value
                                            },
                                    )
                                }
                                if (!isRefreshing && rawPullFraction > 1.05f) {
                                    Text(
                                        text = "继续下拉进入小电视",
                                        fontSize = 11.sp,
                                        color = palette.textMuted,
                                    )
                                }
                            }
                        }
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(
                        top = 8.dp,
                        bottom = bottomContentPadding.calculateBottomPadding() + 34.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                // 2. Widened Tall Rose-Vinyl Editorial White Hero Cards (332dp × 182dp, Zero Redundancy)
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(heroCards, key = { it.id }) { card ->
                        val cardShape = RoundedCornerShape(26.dp)
                        Box(
                            modifier = Modifier
                                .width(332.dp)
                                .height(182.dp)
                                .pressableScale(0.98f)
                                .shadow(
                                    elevation = 10.dp,
                                    shape = cardShape,
                                    ambientColor = Color(0x16111216),
                                    spotColor = Color(0x12111216),
                                )
                                .clip(cardShape)
                                .background(
                                    Brush.horizontalGradient(
                                        0.0f to palette.bgSurface,
                                        0.52f to palette.bgSurface,
                                        1.0f to when {
                                            palette.isDark -> palette.bgElevated
                                            palette.isAccentVariant -> palette.accentSoft
                                            else -> Color(0xFFFFF1F6)
                                        },
                                    )
                                )
                                .border(1.dp, (if (palette.isDark || palette.isAccentVariant) palette.glassBorder else Color(0xFFF9E0EB)), cardShape)
                                .clickable { onOpenCuratedPlaylist(card.playlist) },
                        ) {
                            // Top-right corner aura + 3 whisper-thin concentric rose arcs (strictly confined to corner, never crossing text)
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val cornerCenter = Offset(size.width - 2.dp.toPx(), 2.dp.toPx())
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(if (palette.isDark || palette.isAccentVariant) palette.accent.copy(alpha = 0.12f) else Color(0x52FFE0EE), Color.Transparent),
                                        center = cornerCenter,
                                        radius = 128.dp.toPx(),
                                    ),
                                    radius = 128.dp.toPx(),
                                    center = cornerCenter,
                                )
                                listOf(34.dp, 50.dp, 66.dp).forEachIndexed { idx, rDp ->
                                    drawCircle(
                                        color = (if (palette.isDark || palette.isAccentVariant) palette.accent else Color(0xFFF0A2BE)).copy(alpha = 0.34f - idx * 0.06f),
                                        radius = rDp.toPx(),
                                        center = cornerCenter,
                                        style = Stroke(width = 0.9.dp.toPx()),
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 15.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // Left: 142dp square sleeve + lush 20dp brushed metallic rose-pink peeking vinyl record
                                Box(
                                    modifier = Modifier
                                        .width(162.dp)
                                        .fillMaxHeight(),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    // Brushed rose-pink grooved vinyl peeking behind right edge of cover
                                    Canvas(
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .size(128.dp),
                                    ) {
                                        val c = Offset(size.width / 2f, size.height / 2f)
                                        val maxR = size.minDimension / 2f
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                colors = when {
                                                    palette.isAccentVariant -> listOf(
                                                        palette.accentSecondary,
                                                        palette.accent,
                                                        palette.accentFill,
                                                        lerp(palette.accentFill, Color.Black, 0.35f),
                                                    )
                                                    palette.isDark -> listOf(palette.accent, Color(0xFF9B6ADB), palette.accentFill, Color(0xFF452278))
                                                    else -> listOf(Color(0xFFFFEBF3), Color(0xFFF6C2D7), Color(0xFFEC9EBE), Color(0xFFE285AB))
                                                },
                                                center = Offset(size.width * 0.42f, size.height * 0.36f),
                                                radius = maxR * 1.15f,
                                            ),
                                            radius = maxR,
                                            center = c,
                                        )
                                        // Fine concentric micro-grooves
                                        listOf(0.88f, 0.78f, 0.68f, 0.58f, 0.48f).forEach { frac ->
                                            drawCircle(
                                                color = Color.White.copy(alpha = 0.28f),
                                                radius = maxR * frac,
                                                center = c,
                                                style = Stroke(width = 0.7.dp.toPx()),
                                            )
                                        }
                                        // Inner pearl label ring
                                        drawCircle(
                                            color = if (palette.isDark || palette.isAccentVariant) palette.accentSecondary else Color(0xFFFFF4F8),
                                            radius = maxR * 0.30f,
                                            center = c,
                                        )
                                        drawCircle(
                                            color = Color.White.copy(alpha = 0.55f),
                                            radius = maxR - 0.6.dp.toPx(),
                                            center = c,
                                            style = Stroke(width = 0.9.dp.toPx()),
                                        )
                                    }

                                    // Crisp square album sleeve floating cleanly above vinyl
                                    CoverArtwork(
                                        url = card.coverUrl,
                                        cornerRadius = 18.dp,
                                        modifier = Modifier
                                            .align(Alignment.CenterStart)
                                            .size(142.dp)
                                            .shadow(
                                                elevation = 9.dp,
                                                shape = RoundedCornerShape(18.dp),
                                                ambientColor = Color(0x22111216),
                                                spotColor = Color(0x1C111216),
                                            ),
                                    )
                                }

                                Spacer(Modifier.width(10.dp))

                                // Right: Zero-Redundancy 3-Tier Editorial Stack with generous breathing room
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .padding(vertical = 2.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = card.subtitle,
                                        modifier = Modifier.offset(x = 6.dp, y = (-3).dp),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Normal,
                                        ),
                                        color = if (palette.isDark) palette.textSecondary else Color(0xFF555966),
                                        maxLines = 1,
                                        softWrap = false,
                                    )

                                    // Middle: Bold Pitch-Black Geometric ExtraBold Display Title
                                    Text(
                                        text = card.displayTitle,
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontFamily = HeroDisplayFont,
                                            fontSize = 25.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = (-0.7).sp,
                                        ),
                                        color = if (palette.isDark) palette.textPrimary else Color.Black,
                                        maxLines = 1,
                                        softWrap = false,
                                    )

                                    // Bottom Row: Overlapping 3 mini circular covers ONLY (no track count!) + glowing sakura play pill
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        if (card.miniCovers.isNotEmpty()) {
                                            Box(
                                                modifier = Modifier
                                                    .width((22 + (card.miniCovers.size - 1) * 14).dp)
                                                    .height(22.dp),
                                            ) {
                                                card.miniCovers.forEachIndexed { idx, url ->
                                                    Box(
                                                        modifier = Modifier
                                                            .offset(x = (idx * 14).dp)
                                                            .size(22.dp)
                                                            .clip(CircleShape)
                                                            .background(palette.bgSurface)
                                                            .border(1.5.dp, palette.bgSurface, CircleShape)
                                                            .padding(1.2.dp),
                                                    ) {
                                                        CoverArtwork(
                                                            url = url,
                                                            cornerRadius = 11.dp,
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .clip(CircleShape),
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            Spacer(Modifier.width(1.dp))
                                        }

                                        Box(
                                            modifier = Modifier
                                                .width(48.dp)
                                                .height(31.dp)
                                                .pressableScale()
                                                .shadow(
                                                    elevation = 6.dp,
                                                    shape = RoundedCornerShape(50),
                                                    ambientColor = palette.accent.copy(alpha = 0.35f),
                                                    spotColor = palette.accent.copy(alpha = 0.35f),
                                                )
                                                .clip(RoundedCornerShape(50))
                                                .background(palette.accentFill)
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onPlayCuratedPlaylist(card.playlist)
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = tr("播放", "Play"),
                                                tint = palette.onAccentFill,
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. 「日语专区 ▶」 + ↻ (4 groups × 10 tracks)
            if (jpGroups.isNotEmpty()) {
                item {
                    WhiteFourByTenZoneSection(
                        zoneId = "jp",
                        title = tr("日语专区", "J-Pop Picks"),
                        groups = jpGroups,
                        isRefreshing = isRefreshingJp,
                        favoriteKeys = favoriteKeys,
                        playbackState = playbackState,
                        cleanTitleEnabled = cleanTitleEnabled,
                        onRefresh = onRefreshJp,
                        onOpenGroup = onOpenCuratedPlaylist,
                        onPlayTrack = onPlayTrack,
                        onToggleFavorite = onToggleFavorite,
                    )
                }
            }

            // 4. 「英文推荐榜 ▶」 + ↻ (Replaces old cramped 排行榜! Dedicated 4 groups × 10 tracks)
            if (englishGroups.isNotEmpty()) {
                item {
                    WhiteFourByTenZoneSection(
                        zoneId = "en",
                        title = tr("英文推荐榜", "English Picks"),
                        groups = englishGroups,
                        isRefreshing = isRefreshingEnglish,
                        favoriteKeys = favoriteKeys,
                        playbackState = playbackState,
                        cleanTitleEnabled = cleanTitleEnabled,
                        onRefresh = onRefreshEnglish,
                        onOpenGroup = onOpenCuratedPlaylist,
                        onPlayTrack = onPlayTrack,
                        onToggleFavorite = onToggleFavorite,
                    )
                }
            }

            // 5. 「私藏 / AI 歌单」 Horizontal Square Cover Strip
            if (curatedPlaylists.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = tr("私藏 / AI 歌单", "Curated & AI Playlists"),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = if (palette.isDark) palette.textPrimary else Color(0xFF1C1E24),
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(curatedPlaylists, key = { it.id }) { pl ->
                                Column(
                                    modifier = Modifier
                                        .width(114.dp)
                                        .pressableScale(0.97f)
                                        .clickable { onOpenCuratedPlaylist(pl) },
                                ) {
                                    CoverArtwork(
                                        url = pl.coverUrl,
                                        cornerRadius = 18.dp,
                                        modifier = Modifier
                                            .size(114.dp)
                                            .shadow(
                                                elevation = 6.dp,
                                                shape = RoundedCornerShape(18.dp),
                                                ambientColor = Color(0x14111216),
                                            ),
                                    )
                                    Spacer(Modifier.height(7.dp))
                                    Text(
                                        text = pl.title,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Light,
                                        ),
                                        color = if (palette.isDark) palette.textPrimary else Color(0xFF323540),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 6. 「纯音推荐榜 ▶」 + ↻ (Split cleanly BELOW 私藏 / AI 歌单! 4 groups × 10 tracks)
            if (instrumentalGroups.isNotEmpty()) {
                item {
                    WhiteFourByTenZoneSection(
                        zoneId = "inst",
                        title = tr("纯音推荐榜", "Pure Instrumental"),
                        groups = instrumentalGroups,
                        isRefreshing = isRefreshingInstrumental,
                        favoriteKeys = favoriteKeys,
                        playbackState = playbackState,
                        cleanTitleEnabled = cleanTitleEnabled,
                        onRefresh = onRefreshInstrumental,
                        onOpenGroup = onOpenCuratedPlaylist,
                        onPlayTrack = onPlayTrack,
                        onToggleFavorite = onToggleFavorite,
                    )
                }
            }

            // 7. 「华语推荐榜 ▶」 + ↻ (Right below 纯音推荐榜! 4 groups × 10 tracks)
            if (chineseGroups.isNotEmpty()) {
                item {
                    WhiteFourByTenZoneSection(
                        zoneId = "cn",
                        title = tr("华语推荐榜", "Mandopop Picks"),
                        groups = chineseGroups,
                        isRefreshing = isRefreshingChinese,
                        favoriteKeys = favoriteKeys,
                        playbackState = playbackState,
                        cleanTitleEnabled = cleanTitleEnabled,
                        onRefresh = onRefreshChinese,
                        onOpenGroup = onOpenCuratedPlaylist,
                        onPlayTrack = onPlayTrack,
                        onToggleFavorite = onToggleFavorite,
                    )
                }
            }
            }
            }
        }
    }
}

/**
 * Splits a stream into 4 distinct groups of 10 tracks each (40 tracks total when available,
 * gracefully distributing smaller pools so all 4 swipeable white cards always look full & even).
 */
private fun buildFourGroupsOfTen(primary: List<Track>, fallback: List<Track>): List<List<Track>> {
    val merged = (primary + fallback).distinctBy { it.uniqueKey }
    if (merged.isEmpty()) return emptyList()
    val targetPool = merged.take(40)
    if (targetPool.size >= 40) {
        return targetPool.chunked(10).take(4)
    }
    // If fewer than 40 tracks loaded so far, still form up to 4 clean non-empty groups of up to 10 songs
    val groups = mutableListOf<List<Track>>()
    val step = (targetPool.size / 4).coerceAtLeast(3)
    var idx = 0
    while (groups.size < 4 && idx < targetPool.size) {
        val end = (idx + 10).coerceAtMost(targetPool.size)
        groups += targetPool.subList(idx, end)
        idx += step
    }
    return groups
}

/**
 * Reusable Pure White Card 4-Groups × 10-Tracks Discovery Carousel:
 * - Header: Bold section title + ▶ play-all on left, floating white ↻ refresh button on right
 * - 4 swipeable white cards; each card represents 1 group of 10 songs:
 *   - Shows 3 crisp preview tracks with cover, title, artist, and ♡ one-tap favorite
 *   - Tapping any song plays it inside that group's full 10-track queue
 *   - Compact subtle footer pill ("第 N 组 · 完整 10 首 ›") opens all 10 tracks of that group
 */
@Composable
private fun WhiteFourByTenZoneSection(
    zoneId: String,
    title: String,
    groups: List<List<Track>>,
    isRefreshing: Boolean,
    favoriteKeys: Set<String>,
    playbackState: PlaybackUiState,
    cleanTitleEnabled: Boolean,
    onRefresh: () -> Unit,
    onOpenGroup: (HomeCuratedPlaylist) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (Track) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val allFlat = remember(groups) { groups.flatten().distinctBy { it.uniqueKey } }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        if (allFlat.isNotEmpty()) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPlayTrack(allFlat.first(), allFlat)
                        }
                    }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = if (palette.isDark) palette.textPrimary else Color(0xFF1C1E24),
                )
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = tr("播放全部", "Play All"),
                    tint = if (palette.isDark) palette.textPrimary else Color(0xFF2B2E36),
                    modifier = Modifier.size(16.dp),
                )
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .pressableScale()
                    .shadow(
                        elevation = 3.dp,
                        shape = CircleShape,
                        ambientColor = Color(0x14111216),
                        spotColor = Color(0x0E111216),
                    )
                    .clip(CircleShape)
                    .background(palette.bgSurface)
                    .border(0.6.dp, (if (palette.isDark) palette.glassBorder else Color(0x10111216)), CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRefresh()
                    },
                contentAlignment = Alignment.Center,
            ) {
                SpinningRefreshArrow(
                    spinning = isRefreshing,
                    iconSize = 18.dp,
                    tint = if (isRefreshing) palette.accent else palette.textSecondary,
                    contentDescription = tr("换一批", "Refresh"),
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(groups) { groupIdx, groupTracks ->
                val cardShape = RoundedCornerShape(22.dp)
                val groupPlaylist = HomeCuratedPlaylist(
                    id = "pw_${zoneId}_g${groupIdx + 1}",
                    title = "$title · 第 ${groupIdx + 1} 组",
                    subtitle = tr("本组精选 ${groupTracks.size} 首单曲", "${groupTracks.size} curated tracks"),
                    tag = title,
                    coverUrl = groupTracks.firstOrNull()?.coverUrl.orEmpty(),
                    tracks = groupTracks,
                    isAiGenerated = false,
                )
                Column(
                    modifier = Modifier
                        .width(310.dp)
                        .shadow(
                            elevation = 8.dp,
                            shape = cardShape,
                            ambientColor = Color(0x14111216),
                            spotColor = Color(0x10111216),
                        )
                        .clip(cardShape)
                        .background(palette.bgSurface)
                        .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    groupTracks.take(3).forEach { track ->
                        val isCurrent = playbackState.currentTrack?.uniqueKey == track.uniqueKey
                        val isFav = track.uniqueKey in favoriteKeys
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onPlayTrack(track, groupTracks) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CoverArtwork(
                                url = track.coverUrl,
                                cornerRadius = 12.dp,
                                modifier = Modifier.size(52.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.effectiveTitle(cleanTitleEnabled),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.sp,
                                        fontWeight = if (isCurrent) FontWeight.Normal else FontWeight.Light,
                                    ),
                                    color = if (isCurrent) palette.accent else if (palette.isDark) palette.textPrimary else Color(0xFF22242C),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = track.artist.ifBlank { "Bilibili" },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Light,
                                    ),
                                    color = if (palette.isDark) palette.textMuted else Color(0xFF949AA8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .pressableScale()
                                    .clickable(
                                        interactionSource = null,
                                        indication = null,
                                    ) {
                                        onToggleFavorite(track)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                BiliLikeBurstIcon(
                                    liked = isFav,
                                    activeIcon = Icons.Rounded.Favorite,
                                    inactiveIcon = Icons.Rounded.FavoriteBorder,
                                    activeTint = palette.accent,
                                    inactiveTint = if (palette.isDark) palette.textMuted else Color(0xFFC8CDD6),
                                    contentDescription = tr("收藏", "Favorite"),
                                    iconSize = 18.dp,
                                    itemKey = track.uniqueKey,
                                    tiltDegrees = -14f,
                                )
                            }
                        }
                    }

                    // Compact group footer: shows "第 N 组 · 共 10 首 ›" to expand all 10 tracks of this group
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.bgElevated.copy(alpha = 0.72f))
                            .clickable { onOpenGroup(groupPlaylist) }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = tr("第 ${groupIdx + 1} / ${groups.size} 组 · 本组 ${groupTracks.size} 首", "Set ${groupIdx + 1}/${groups.size} · ${groupTracks.size} tracks"),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Light,
                            ),
                            color = if (palette.isDark) palette.textMuted else Color(0xFF949AA8),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = tr("查看全部", "View all"),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Normal,
                                ),
                                color = palette.accent,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
