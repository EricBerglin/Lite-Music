package com.bilipure.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.domain.model.HomeCuratedPlaylist
import com.bilipure.music.domain.model.HomeMoodTab
import com.bilipure.music.domain.model.RoamMode
import com.bilipure.music.domain.model.Track
import com.bilipure.music.player.PlaybackUiState
import com.bilipure.music.ui.components.CoverArtwork
import com.bilipure.music.ui.components.FrostedCard
import com.bilipure.music.ui.components.TrackRow
import com.bilipure.music.ui.components.WhiteCardRefreshLoader
import com.bilipure.music.ui.theme.AppLanguage
import com.bilipure.music.ui.theme.LocalAppLanguage
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.localizedLabel
import com.bilipure.music.ui.theme.pressableScale
import com.bilipure.music.ui.theme.tr
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Major Music 「首页推荐」— Stitch Obsidian Glass & Scheme C Minimal Gallery Layout:
 * 1. Ultra-clean Greeting Header + sleek elongated Search Capsule (no brand/palette clutter)
 * 2. Mood / Genre filter capsule row (全部 / 华语 / 日系 / 纯音 / 现场)
 * 3. Hero Magazine Gallery Carousel ("为你精选" powered by DeepSeek AI playlist analysis)
 * 4. Compact Dual Capsule Action Bar (私人漫游 FM + 歌单匹配直达)
 * 5. Recently Played ("最近听过": 2x2 Obsidian Glass quick grid in Major Obsidian, square strip in Lucent)
 * 6. Official Bilibili Music Zone Hot Charts ("B 站音乐热度榜", elevated Stitch Obsidian Glass container in dark mode)
 * + Native pull-to-refresh to reload recommendations & charts anytime!
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    selectedMood: HomeMoodTab,
    curatedPlaylists: List<HomeCuratedPlaylist>,
    aiTasteSummary: String?,
    isAiCurating: Boolean,
    ranking: List<Track>,
    recentHistory: List<Track>,
    isLoading: Boolean,
    isRefreshing: Boolean,
    errorMessage: String?,
    playbackState: PlaybackUiState,
    cleanTitleEnabled: Boolean,
    offlineKeys: Set<String>,
    bottomContentPadding: PaddingValues,
    onSelectMood: (HomeMoodTab) -> Unit,
    onPullRefresh: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenAiMatch: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenCuratedPlaylist: (HomeCuratedPlaylist) -> Unit,
    onPlayCuratedPlaylist: (HomeCuratedPlaylist) -> Unit,
    onStartRoam: (RoamMode) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val lang = LocalAppLanguage.current
    val dateLabel = remember(lang) {
        if (lang == AppLanguage.EN) {
            SimpleDateFormat("MMM d · EEEE", Locale.ENGLISH).format(Date())
        } else {
            SimpleDateFormat("M月d日 · EEEE", Locale.CHINA).format(Date())
        }
    }
    val greeting = remember(lang) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (lang == AppLanguage.EN) {
            when (hour) {
                in 5..11 -> "Good Morning"
                in 12..17 -> "Good Afternoon"
                in 18..22 -> "Good Evening"
                else -> "Late Night"
            }
        } else {
            when (hour) {
                in 5..11 -> "早上好"
                in 12..13 -> "中午好"
                in 14..17 -> "下午好"
                in 18..22 -> "晚上好"
                else -> "夜深了"
            }
        }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onPullRefresh,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = 12.dp,
                bottom = bottomContentPadding.calculateBottomPadding() + 26.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // 1. Minimalist Header + Sleek Elongated Search Pill (no brand pill, no palette button)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column {
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                            color = palette.textSecondary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = greeting,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = 30.sp,
                                fontWeight = FontWeight.ExtraBold,
                            ),
                            color = palette.textPrimary,
                        )
                    }

                    // Sleek Minimalist Elongated Search Bar Capsule
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .pressableScale(0.985f)
                            .clip(RoundedCornerShape(21.dp))
                            .background(palette.glassSurface)
                            .border(0.8.dp, palette.glassBorder, RoundedCornerShape(21.dp))
                            .clickable(onClick = onOpenSearch)
                            .padding(horizontal = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "搜索",
                            tint = palette.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = tr("搜索歌曲、歌手或 BV 号", "Search songs, artists, or BV ID"),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                            color = palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // 2. Mood / Genre Filter Capsules (全部 / 华语 / 日系 / 纯音 / 现场)
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    items(HomeMoodTab.entries, key = { it.id }) { mood ->
                        val active = mood == selectedMood
                        Box(
                            modifier = Modifier
                                .pressableScale()
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (active) palette.accent else palette.glassSurface)
                                .border(
                                    width = 0.8.dp,
                                    color = if (active) palette.accent else palette.glassBorder,
                                    shape = RoundedCornerShape(20.dp),
                                )
                                .clickable { onSelectMood(mood) }
                                .padding(horizontal = 17.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = mood.localizedLabel(),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 13.sp,
                                ),
                                color = if (active) palette.onAccent else palette.textSecondary,
                            )
                        }
                    }
                }
            }

            // 3. Hero Centerpiece: Magazine Gallery Carousel ("为你精选" — clean header, no AI pill)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        Text(
                            text = tr("为你精选", "Curated for You"),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 21.sp,
                            ),
                            color = palette.textPrimary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = when {
                                isAiCurating -> tr("正在根据你的歌单更新私人推荐…", "Updating AI picks from your library…")
                                !aiTasteSummary.isNullOrBlank() -> aiTasteSummary
                                else -> tr("根据你的歌单与日常品位每日更新 · 下拉刷新", "Updated daily for your taste · Pull to refresh")
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (curatedPlaylists.isEmpty() && isLoading) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(240.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            WhiteCardRefreshLoader(badgeSize = 40.dp, iconSize = 22.dp, tint = palette.accent)
                        }
                    } else if (curatedPlaylists.isEmpty() && !errorMessage.isNullOrBlank()) {
                        FrostedCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            onClick = onPullRefresh,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(tr("加载失败：$errorMessage", "Load failed: $errorMessage"), style = MaterialTheme.typography.bodyMedium, color = palette.danger)
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                                    Text(tr("点击重试", "Tap to retry"), style = MaterialTheme.typography.labelMedium, color = palette.accent)
                                }
                            }
                        }
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(curatedPlaylists, key = { it.id }) { card ->
                                GalleryCuratedCard(
                                    playlist = card,
                                    onClick = { onOpenCuratedPlaylist(card) },
                                    onQuickPlay = { onPlayCuratedPlaylist(card) },
                                )
                            }
                        }
                    }
                }
            }

            // 4. Compact Dual Capsule Bar (私人漫游 FM | 歌单匹配直达)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Left pill: 私人漫游 FM
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .pressableScale()
                            .clip(RoundedCornerShape(26.dp))
                            .background(palette.glassSurface)
                            .border(0.8.dp, palette.glassBorder, RoundedCornerShape(26.dp))
                            .clickable { onStartRoam(playbackState.roamMode) }
                            .padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(palette.accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = palette.onAccent,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Spacer(Modifier.width(9.dp))
                        Text(
                            text = if (playbackState.isRoaming) tr("漫游中", "Roaming") else tr("私人漫游 FM", "Personal FM"),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                            ),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.Rounded.Radio,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }

                    // Right pill: 歌单匹配直达
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .pressableScale()
                            .clip(RoundedCornerShape(26.dp))
                            .background(palette.glassSurface)
                            .border(0.8.dp, palette.glassBorder, RoundedCornerShape(26.dp))
                            .clickable(onClick = onOpenAiMatch)
                            .padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(palette.accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = com.bilipure.music.ui.components.DeepSeekIcons.Whale,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Spacer(Modifier.width(9.dp))
                        Text(
                            text = tr("歌单匹配直达", "AI Match"),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                            ),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // 5. Recently Played ("最近听过": 2x2 Obsidian Glass quick cards in Major Obsidian matching Stitch Fig 2!)
            if (recentHistory.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = tr("最近听过", "Recently Played"),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = palette.textPrimary,
                            )
                            Text(
                                text = tr("全部", "All"),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onOpenHistory)
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                        }
                        if (palette.isDark && recentHistory.size >= 2) {
                            val topFour = recentHistory.take(4)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                topFour.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        pair.forEach { track ->
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .pressableScale(0.98f)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(palette.glassSurface)
                                                    .border(0.8.dp, palette.glassBorder, RoundedCornerShape(16.dp))
                                                    .clickable { onPlayTrack(track, recentHistory) }
                                                    .padding(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                CoverArtwork(
                                                    url = track.coverUrl,
                                                    cornerRadius = 10.dp,
                                                    modifier = Modifier.size(44.dp),
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = track.effectiveTitle(cleanTitleEnabled),
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 12.5.sp,
                                                        ),
                                                        color = palette.textPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        text = track.artist.ifBlank { "B站音乐" },
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                                        color = palette.textSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                        if (pair.size == 1) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(13.dp),
                            ) {
                                items(recentHistory.take(10), key = { "hist_${it.uniqueKey}" }) { track ->
                                    Column(
                                        modifier = Modifier
                                            .width(108.dp)
                                            .pressableScale()
                                            .clickable { onPlayTrack(track, recentHistory) },
                                    ) {
                                        CoverArtwork(
                                            url = track.coverUrl,
                                            cornerRadius = 16.dp,
                                            modifier = Modifier.size(108.dp),
                                        )
                                        Spacer(Modifier.height(7.dp))
                                        Text(
                                            text = track.effectiveTitle(cleanTitleEnabled),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp,
                                            ),
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(1.dp))
                                        Text(
                                            text = track.artist.ifBlank { "B站音乐" },
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                            color = palette.textMuted,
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

            // 6. Bilibili Official Music Zone Hot Charts ("B 站音乐热度榜")
            if (ranking.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val moodTitle = selectedMood.localizedLabel()
                        Text(
                            text = if (selectedMood == HomeMoodTab.ALL) {
                                tr("B 站音乐热度榜", "Bilibili Music Charts")
                            } else {
                                tr("${moodTitle}精选榜", "$moodTitle Top Picks")
                            },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary,
                        )
                        Text(
                            text = tr("播放全部", "Play All"),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onPlayTrack(ranking.first(), ranking) }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                    }
                }
                if (palette.isDark) {
                    // Stitch Figure 2 signature: Elevated Obsidian Glass card container wrapping the chart!
                    item {
                        val topCharts = ranking.take(20)
                        FrostedCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            shape = RoundedCornerShape(24.dp),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                            ) {
                                topCharts.forEachIndexed { index, track ->
                                    TrackRow(
                                        track = track,
                                        cleanTitleEnabled = cleanTitleEnabled,
                                        isCurrent = playbackState.currentTrack?.uniqueKey == track.uniqueKey,
                                        isPlaying = playbackState.isPlaying,
                                        isCached = track.uniqueKey in offlineKeys,
                                        rankNumber = index + 1,
                                        onClick = { onPlayTrack(track, ranking) },
                                        onMoreClick = { onTrackMore(track) },
                                    )
                                    if (index < topCharts.lastIndex) {
                                        HorizontalDivider(
                                            color = palette.divider.copy(alpha = 0.55f),
                                            thickness = 0.6.dp,
                                            modifier = Modifier.padding(start = 46.dp, end = 14.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    itemsIndexed(ranking.take(20), key = { _, t -> "rank_${t.uniqueKey}" }) { index, track ->
                        Column(modifier = Modifier.padding(horizontal = 10.dp)) {
                            TrackRow(
                                track = track,
                                cleanTitleEnabled = cleanTitleEnabled,
                                isCurrent = playbackState.currentTrack?.uniqueKey == track.uniqueKey,
                                isPlaying = playbackState.isPlaying,
                                isCached = track.uniqueKey in offlineKeys,
                                rankNumber = index + 1,
                                onClick = { onPlayTrack(track, ranking) },
                                onMoreClick = { onTrackMore(track) },
                            )
                            if (index < ranking.take(20).lastIndex) {
                                HorizontalDivider(
                                    color = palette.divider.copy(alpha = 0.45f),
                                    thickness = 0.6.dp,
                                    modifier = Modifier.padding(start = 48.dp, end = 16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryCuratedCard(
    playlist: HomeCuratedPlaylist,
    onClick: () -> Unit,
    onQuickPlay: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val shape = RoundedCornerShape(24.dp)

    Column(
        modifier = Modifier
            .width(252.dp)
            .pressableScale(0.98f)
            .clip(shape)
            .background(palette.bgSurface)
            .border(0.8.dp, palette.glassBorder, shape)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(236.dp),
        ) {
            CoverArtwork(
                url = playlist.coverUrl,
                cornerRadius = 0.dp,
                modifier = Modifier.fillMaxSize(),
            )
            // Soft bottom fade into caption block
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, palette.bgSurface)
                        )
                    ),
            )
            // Subtle top-left glass tag
            if (playlist.tag.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.46f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (playlist.isAiGenerated) {
                        Icon(
                            imageVector = com.bilipure.music.ui.components.DeepSeekIcons.Whale,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    Text(
                        text = playlist.tag,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.5.sp,
                        ),
                        color = Color.White.copy(alpha = 0.94f),
                    )
                }
            }
        }

        // Clean Editorial Footer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 15.dp, end = 12.dp, top = 4.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.5.sp,
                    ),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = playlist.subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .pressableScale()
                    .clip(CircleShape)
                    .background(palette.accentSoft)
                    .clickable(onClick = onQuickPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "播放歌单",
                    tint = palette.accent,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}
