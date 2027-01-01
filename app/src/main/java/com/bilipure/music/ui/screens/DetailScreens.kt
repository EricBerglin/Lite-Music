package com.bilipure.music.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.blur
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import com.bilipure.music.core.util.Formatters
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.domain.model.ArtistProfile
import com.bilipure.music.domain.model.BiliFavFolder
import com.bilipure.music.domain.model.BiliFollowing
import com.bilipure.music.domain.model.Playlist
import com.bilipure.music.domain.model.Track
import com.bilipure.music.player.PlaybackUiState
import com.bilipure.music.ui.components.BiliLevelBadge
import com.bilipure.music.ui.components.CoverArtwork
import com.bilipure.music.ui.components.SpinningRefreshArrow
import com.bilipure.music.ui.components.WhiteCardRefreshLoader
import com.bilipure.music.ui.components.CreatePlaylistDialog
import com.bilipure.music.ui.components.FrostedCard
import com.bilipure.music.ui.components.TrackRow
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import com.bilipure.music.ui.theme.tr

@Composable
fun CollectionDetailScreen(
    title: String,
    subtitle: String,
    coverUrl: String,
    tracks: List<Track>,
    isLoading: Boolean,
    playbackState: PlaybackUiState,
    cleanTitleEnabled: Boolean,
    offlineKeys: Set<String>,
    bottomContentPadding: PaddingValues,
    canDeleteCollection: Boolean = false,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    onDeleteCollection: (() -> Unit)? = null,
    onBack: () -> Unit,
    onPlayAll: (Boolean) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
) {
    val palette = LocalBiliPurePalette.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas),
        contentPadding = PaddingValues(bottom = bottomContentPadding.calculateBottomPadding() + 24.dp),
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(palette.ambientTop, palette.bgCanvas)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = palette.textPrimary)
                        }
                        if (canDeleteCollection && onDeleteCollection != null) {
                            IconButton(onClick = onDeleteCollection) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除歌单", tint = palette.danger)
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverArtwork(
                            url = coverUrl.ifBlank { tracks.firstOrNull()?.coverUrl.orEmpty() },
                            cornerRadius = 18.dp,
                            modifier = Modifier.size(104.dp),
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineMedium,
                                color = palette.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { onPlayAll(false) },
                            enabled = tracks.isNotEmpty(),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill),
                            modifier = Modifier.weight(1f).height(46.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(tr("播放全部", "Play All"))
                        }
                        OutlinedButton(
                            onClick = { onPlayAll(true) },
                            enabled = tracks.isNotEmpty(),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(0.9.dp, palette.glassBorder),
                            modifier = Modifier.weight(1f).height(46.dp),
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("随机播放", "Shuffle"), color = palette.textPrimary)
                        }
                    }

                    if (secondaryActionLabel != null && onSecondaryAction != null && tracks.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onSecondaryAction,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(0.9.dp, palette.accent.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(secondaryActionLabel, color = palette.accent)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        if (isLoading) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                    WhiteCardRefreshLoader(badgeSize = 40.dp, iconSize = 22.dp, tint = palette.accent)
                }
            }
        } else if (tracks.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    Text(tr("这里还没有歌曲", "No tracks here yet"), style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                }
            }
        } else {
            items(tracks, key = { "col_${it.uniqueKey}" }) { track ->
                TrackRow(
                    track = track,
                    cleanTitleEnabled = cleanTitleEnabled,
                    isCurrent = playbackState.currentTrack?.uniqueKey == track.uniqueKey,
                    isPlaying = playbackState.isPlaying,
                    isCached = track.uniqueKey in offlineKeys,
                    onClick = { onPlayTrack(track, tracks) },
                    onMoreClick = { onTrackMore(track) },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }
    }
}

internal val UserSpaceBgColor = Color(0xFF141417)
internal val UserSpacePillBgColor = Color(0xFF24242B)
internal val UserSpaceButtonMutedColor = Color(0xFF2A2A33)
internal val UserSpaceFollowPinkColor = Color(0xFFFE2C55)

internal fun userSpaceBgColor(isSunny: Boolean): Color =
    if (isSunny) Color(0xFFF5FAFF) else UserSpaceBgColor

internal fun userSpacePillBgColor(isSunny: Boolean): Color =
    if (isSunny) Color(0xFFE6F1FD) else UserSpacePillBgColor

internal fun userSpaceButtonMutedColor(isSunny: Boolean): Color =
    if (isSunny) Color(0xFFEAF3FE) else UserSpaceButtonMutedColor

internal fun userSpaceFollowAccentColor(isSunny: Boolean): Color =
    if (isSunny) Color(0xFF1D8BFF) else UserSpaceFollowPinkColor

internal fun userSpaceAccentColor(isSunny: Boolean): Color =
    if (isSunny) Color(0xFF1D8BFF) else Color(0xFFFF5C93)

internal fun formatCompactProfileCount(count: Long): String {
    if (count <= 0L) return "0"
    return when {
        count >= 100_000_000L -> String.format("%.1f亿", count / 100_000_000.0).removeSuffix(".0亿").let {
            if (it.endsWith("亿")) it else "${it}亿"
        }
        count >= 10_000L -> {
            val w = count / 10_000.0
            val formatted = String.format("%.1f", w)
            if (formatted.endsWith(".0")) "${formatted.dropLast(2)}万" else "${formatted}万"
        }
        else -> count.toString()
    }
}

private tailrec fun Context.findDetailHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findDetailHostActivity()
    else -> null
}

/**
 * Shared Douyin-inspired dark immersive user space hero banner:
 * - Full-bleed user banner (`topPhotoUrl`, gracefully falling back to darkened avatar/ambient backdrop)
 * - Top overlay bar: left circular translucent Back button, right translucent "跳转B站" button
 * - Lower-left large circular avatar with crisp white border + bold name, level badge, and copyable UID
 */
@Composable
internal fun UserSpaceHeroBanner(
    displayName: String,
    mid: Long,
    avatarUrl: String,
    topPhotoUrl: String,
    level: Int,
    vipLabel: String = "",
    onBack: () -> Unit,
    onOpenBilibili: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val isSunny = com.bilipure.music.ui.theme.LocalVideoSunnyMode.current
    val spaceBg = userSpaceBgColor(isSunny)
    val hasBanner = topPhotoUrl.isNotBlank()
    val backdropModel = topPhotoUrl.ifBlank { avatarUrl }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(232.dp)
            .background(Color(0xFF1A1B22)),
    ) {
        if (backdropModel.isNotBlank()) {
            AsyncImage(
                model = backdropModel,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (!hasBanner) Modifier.blur(20.dp) else Modifier),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF232531),
                                Color(0xFF1A1822),
                                Color(0xFF141417),
                            ),
                        ),
                    ),
            )
        }

        // Smooth atmospheric top & bottom vignette melting into body background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0x88000000),
                        0.32f to Color(0x38000000),
                        0.68f to if (isSunny) Color(0xA60F172A) else Color(0xB8141417),
                        1.0f to spaceBg,
                    ),
                ),
        )

        // Top floating bar: Left Back circle, Right "跳转B站" pill (replacing 求更新/搜索/更多)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .pressableScale(0.92f)
                    .clip(CircleShape)
                    .background(Color(0x66000000))
                    .border(0.6.dp, Color(0x28FFFFFF), CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "返回",
                    tint = Color.White,
                    modifier = Modifier.size(25.dp),
                )
            }

            Row(
                modifier = Modifier
                    .height(36.dp)
                    .pressableScale(0.94f)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x66000000))
                    .border(0.7.dp, Color(0x38FFFFFF), RoundedCornerShape(50))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenBilibili()
                    }
                    .padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BiliPinkLittleTvIcon(
                    size = 18.dp,
                    pinkColor = userSpaceAccentColor(isSunny),
                )
                Text(
                    text = "跳转B站",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        // Lower-left Hero Identity Row: White-ring circular avatar + Name + UID copy
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF25252E))
                    .border(2.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (avatarUrl.isNotBlank()) {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                    )
                } else {
                    Text(
                        text = displayName.take(1).ifBlank { "B" },
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text(
                        text = displayName,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (level > 0) {
                        BiliLevelBadge(level = level)
                    }
                    if (vipLabel.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFFFF4D8D))
                                .padding(horizontal = 5.dp, vertical = 1.5.dp),
                        ) {
                            Text(
                                text = vipLabel,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (mid > 0L) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("bili_uid", mid.toString()))
                                Toast.makeText(context, "已复制 UID $mid", Toast.LENGTH_SHORT).show()
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = "UID：$mid",
                            fontSize = 12.sp,
                            color = Color(0xBDFFFFFF),
                            maxLines = 1,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "复制 UID",
                            tint = Color(0x99FFFFFF),
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun UserSpaceStatsRow(
    likesCount: Long,
    followingCount: Long,
    followerCount: Long,
    onClickFollowing: (() -> Unit)? = null,
    onClickFollower: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        UserSpaceStatItem(
            value = formatCompactProfileCount(likesCount),
            label = "获赞",
            onClick = null,
        )
        UserSpaceStatItem(
            value = formatCompactProfileCount(followingCount),
            label = "关注",
            onClick = onClickFollowing,
        )
        UserSpaceStatItem(
            value = formatCompactProfileCount(followerCount),
            label = "粉丝",
            onClick = onClickFollower,
        )
    }
}

@Composable
private fun UserSpaceStatItem(
    value: String,
    label: String,
    onClick: (() -> Unit)?,
) {
    val isSunny = com.bilipure.music.ui.theme.LocalVideoSunnyMode.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = value,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = if (isSunny) Color(0xFF0F172A) else Color.White,
            maxLines = 1,
        )
        Text(
            text = label,
            fontSize = 12.5.sp,
            color = if (isSunny) Color(0xFF64748B) else Color(0xFF9C9CA6),
            maxLines = 1,
            modifier = Modifier.padding(bottom = 1.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun UserSpaceVideoGridRow(
    rowTracks: List<Track>,
    cleanTitleEnabled: Boolean,
    onClickTrack: (Track) -> Unit,
    onLongClickTrack: ((Track) -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 1.5.dp),
        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
    ) {
        for (idx in 0 until 3) {
            val track = rowTracks.getOrNull(idx)
            if (track != null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(0.76f)
                        .background(Color(0xFF1E1E24))
                        .combinedClickable(
                            onClick = { onClickTrack(track) },
                            onLongClick = onLongClickTrack?.let { cb -> { cb(track) } },
                        ),
                ) {
                    if (track.coverUrl.isNotBlank()) {
                        AsyncImage(
                            model = track.coverUrl,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    // Subtle duration tag top-right
                    if (track.durationSec > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(5.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0x88000000))
                                .padding(horizontal = 4.dp, vertical = 1.5.dp),
                        ) {
                            Text(
                                text = Formatters.formatDurationSec(track.durationSec),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xE6FFFFFF),
                                maxLines = 1,
                            )
                        }
                    }
                    // Bottom gradient scrim + compact title + play count
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color(0x78000000), Color(0xD8000000)),
                                ),
                            )
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            val titleText = if (cleanTitleEnabled && track.cleanTitle.isNotBlank()) {
                                track.cleanTitle
                            } else {
                                track.title
                            }
                            if (titleText.isNotBlank()) {
                                Text(
                                    text = titleText,
                                    fontSize = 10.5.sp,
                                    lineHeight = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xF0FFFFFF),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = formatCompactProfileCount(track.playCount),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun ArtistDetailScreen(
    artist: ArtistProfile?,
    targetMid: Long = 0L,
    isLoading: Boolean,
    isLoadingMore: Boolean = false,
    hasMoreVideos: Boolean = false,
    isFollowed: Boolean = false,
    isFollowBusy: Boolean = false,
    playbackState: PlaybackUiState,
    cleanTitleEnabled: Boolean,
    offlineKeys: Set<String>,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onToggleFollow: (() -> Unit)? = null,
    onSendMessage: ((Long, String) -> Unit)? = null,
    onLoadMoreVideos: (() -> Unit)? = null,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenVideo: ((Track) -> Unit)? = null,
    onTrackMore: (Track) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val isSunny = com.bilipure.music.ui.theme.LocalVideoSunnyMode.current
    val spaceBg = userSpaceBgColor(isSunny)
    val spacePillBg = userSpacePillBgColor(isSunny)
    val spaceMutedBtn = userSpaceButtonMutedColor(isSunny)
    val spaceFollowColor = userSpaceFollowAccentColor(isSunny)
    val spaceAccent = userSpaceAccentColor(isSunny)
    val spaceInk = if (isSunny) Color(0xFF0F172A) else Color.White
    val spaceSubInk = if (isSunny) Color(0xFF475569) else Color(0xFFD2D2DA)
    val spaceMutedInk = if (isSunny) Color(0xFF64748B) else Color(0xFF8E8E98)
    val context = LocalContext.current
    val activity = remember(context) { context.findDetailHostActivity() }
    val haptic = LocalHapticFeedback.current
    val resolvedMid = artist?.mid?.takeIf { it > 0L } ?: targetMid
    val displayName = artist?.name?.takeIf { it.isNotBlank() } ?: tr("UP 主主页", "Creator Profile")
    val tracks = artist?.tracks.orEmpty()
    val totalCount = artist?.totalVideoCount?.takeIf { it > 0 } ?: tracks.size
    val chunkedTracks = remember(tracks) { tracks.chunked(3) }
    var bioExpanded by remember(resolvedMid) { mutableStateOf(false) }

    // Ensure status bar icons are crisp white over the dark immersive profile banner
    LaunchedEffect(activity) {
        val win = activity?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(win, win.decorView).isAppearanceLightStatusBars = false
    }
    DisposableEffect(activity, palette.isDark) {
        onDispose {
            activity?.window?.let { win ->
                WindowCompat.getInsetsController(win, win.decorView).isAppearanceLightStatusBars = !palette.isDark
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(spaceBg),
        contentPadding = PaddingValues(bottom = bottomContentPadding.calculateBottomPadding() + 28.dp),
    ) {
        // 1. Full-bleed dark immersive banner + back + "跳转B站" + avatar/name/UID
        item(key = "artist_hero_banner") {
            UserSpaceHeroBanner(
                displayName = displayName,
                mid = resolvedMid,
                avatarUrl = artist?.avatarUrl.orEmpty(),
                topPhotoUrl = artist?.topPhotoUrl.orEmpty(),
                level = artist?.level ?: 0,
                onBack = onBack,
                onOpenBilibili = { openBilibiliAppExternal(context, resolvedMid) },
            )
        }

        // 2. Stats row + Signature + Tag chips + Follow & DM Action Row + Works Tab Header
        item(key = "artist_meta_and_actions") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(spaceBg)
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.height(10.dp))
                UserSpaceStatsRow(
                    likesCount = artist?.likesCount ?: 0L,
                    followingCount = artist?.followingCount ?: 0L,
                    followerCount = artist?.followerCount ?: 0L,
                )

                val signText = artist?.sign.orEmpty().trim()
                if (signText.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = signText,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = spaceSubInk,
                        maxLines = if (bioExpanded) 8 else 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { bioExpanded = !bioExpanded },
                    )
                }

                // Compact metadata chips (only real data!)
                val chips = buildList {
                    if (!artist?.ipLocation.isNullOrBlank()) add("IP：${artist!!.ipLocation}")
                    if ((artist?.officialType ?: -1) in 0..1) {
                        add(if (artist?.officialType == 0) "个人认证" else "机构认证")
                    }
                    if ((artist?.level ?: 0) > 0) add("LV${artist!!.level}")
                }
                if (chips.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        chips.forEach { tag ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(spacePillBg)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = tag,
                                    fontSize = 11.5.sp,
                                    color = spaceSubInk,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                // Primary Action Row: Full-width "+ 关注" + square "私信" paper-plane button
                if (resolvedMid > 0L) {
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .pressableScale(0.97f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    when {
                                        isFollowed -> spaceMutedBtn
                                        else -> spaceFollowColor
                                    },
                                )
                                .then(
                                    if (isFollowed) {
                                        Modifier.border(0.7.dp, if (isSunny) Color(0x2E1D8BFF) else Color(0x28FFFFFF), RoundedCornerShape(8.dp))
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable(enabled = !isFollowBusy && onToggleFollow != null) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleFollow?.invoke()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                if (!isFollowed && !isFollowBusy) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else if (isFollowed && !isFollowBusy) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = spaceSubInk,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                                Text(
                                    text = when {
                                        isFollowBusy -> tr("处理中…", "...")
                                        isFollowed -> tr("已关注", "Following")
                                        else -> tr("关注", "Follow")
                                    },
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isFollowed) spaceInk else Color.White,
                                    maxLines = 1,
                                )
                            }
                        }

                        // Direct Message (私信) button matching screenshot's paper-plane icon
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .pressableScale(0.94f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(spaceMutedBtn)
                                .border(0.7.dp, if (isSunny) Color(0x2E1D8BFF) else Color(0x22FFFFFF), RoundedCornerShape(8.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (onSendMessage != null) {
                                        onSendMessage(resolvedMid, displayName)
                                    } else {
                                        openBilibiliAppExternal(context, resolvedMid)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "私信",
                                tint = spaceInk,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }

                // Works Section Header ("作品 N" + quick play-all audio trigger)
                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(horizontalAlignment = Alignment.Start) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = "作品",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = spaceInk,
                            )
                            Text(
                                text = totalCount.toString(),
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = spaceSubInk,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .width(28.dp)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (isSunny) spaceAccent else Color.White),
                        )
                    }

                    if (tracks.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(spacePillBg)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onPlayTrack(tracks.first(), tracks)
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = spaceAccent,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "连播音频",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = spaceSubInk,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        // 3. Published Videos 3-Column Edge-to-Edge Grid
        if (isLoading && tracks.isEmpty()) {
            item(key = "artist_loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 52.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    WhiteCardRefreshLoader(badgeSize = 38.dp, iconSize = 20.dp, tint = spaceFollowColor)
                }
            }
        } else if (tracks.isEmpty()) {
            item(key = "artist_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 56.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tr("暂时没有公开投稿视频", "No public videos yet"),
                        fontSize = 13.5.sp,
                        color = spaceMutedInk,
                    )
                }
            }
        } else {
            itemsIndexed(
                items = chunkedTracks,
                key = { rowIdx, row -> "art_grid_${rowIdx}_${row.firstOrNull()?.uniqueKey.orEmpty()}" },
            ) { _, rowTracks ->
                UserSpaceVideoGridRow(
                    rowTracks = rowTracks,
                    cleanTitleEnabled = cleanTitleEnabled,
                    onClickTrack = { track ->
                        if (onOpenVideo != null) {
                            onOpenVideo(track)
                        } else {
                            onPlayTrack(track, tracks)
                        }
                    },
                    onLongClickTrack = { track ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onTrackMore(track)
                    },
                )
            }

            if (hasMoreVideos && onLoadMoreVideos != null) {
                item(key = "artist_load_more") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isLoadingMore) {
                            WhiteCardRefreshLoader(badgeSize = 30.dp, iconSize = 16.dp, tint = spaceFollowColor)
                        } else {
                            TextButton(onClick = onLoadMoreVideos) {
                                Text(
                                    text = tr("加载更多作品", "Load more videos"),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = spaceAccent,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LocalPlaylistsListScreen(
    playlists: List<Playlist>,
    playlistOrder: List<String>,
    likedCount: Int = 0,
    likedCoverUrl: String = "",
    isBiliLoggedIn: Boolean = false,
    bottomContentPadding: PaddingValues,
    onUpdatePlaylistOrder: (List<String>) -> Unit,
    onBack: () -> Unit,
    onOpenLiked: () -> Unit = {},
    onOpenPlaylist: (Playlist) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onOpenQrLogin: () -> Unit = {},
    onSyncPlaylistToBili: (playlistId: Long?, folderTitle: String, isPrivate: Boolean) -> Unit = { _, _, _ -> },
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    var showCreate by remember { mutableStateOf(false) }
    var isReorderMode by remember { mutableStateOf(false) }
    var longPressedPlaylist by remember { mutableStateOf<LocalPlaylistSyncTarget?>(null) }
    var syncDialogTarget by remember { mutableStateOf<LocalPlaylistSyncTarget?>(null) }

    val orderedPlaylists = remember(playlists, playlistOrder) {
        if (playlistOrder.isEmpty()) playlists
        else {
            val rank = playlistOrder.withIndex().associate { it.value to it.index }
            playlists.sortedWith(compareBy { rank["pl_${it.id}"] ?: Int.MAX_VALUE })
        }
    }

    fun moveLocal(fromIdx: Int, toIdx: Int) {
        if (fromIdx !in orderedPlaylists.indices || toIdx !in orderedPlaylists.indices || fromIdx == toIdx) return
        val localKeys = orderedPlaylists.map { "pl_${it.id}" }.toMutableList()
        val moved = localKeys.removeAt(fromIdx)
        localKeys.add(toIdx, moved)
        // Preserve non-local keys (fav_*) in playlistOrder
        val otherKeys = playlistOrder.filterNot { it.startsWith("pl_") }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onUpdatePlaylistOrder(localKeys + otherKeys)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            top = 8.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = palette.textPrimary)
                    }
                    Column {
                        Text(tr("我的歌单", "My Playlists"), style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
                        if (orderedPlaylists.size > 1) {
                            Text(
                                text = if (isReorderMode) {
                                    tr("点击上下箭头调整顺序", "Use arrows to reorder")
                                } else {
                                    tr("长按任意歌单可同步至 B 站收藏夹或调整顺序", "Long-press to sync to Bilibili or reorder")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isReorderMode) palette.accent else palette.textMuted,
                            )
                        }
                    }
                }
                if (isReorderMode) {
                    TextButton(onClick = { isReorderMode = false }) {
                        Text(tr("完成", "Done"), color = palette.accent, fontWeight = FontWeight.Bold)
                    }
                } else {
                    TextButton(onClick = { showCreate = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("新建歌单", "New Playlist"), color = palette.accent, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Permanently pinned #1 Red-Heart Playlist (cannot be displaced by reorder)
        item(key = "pinned_red_heart_list") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .combinedClickable(
                        onClick = { if (!isReorderMode) onOpenLiked() },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            longPressedPlaylist = LocalPlaylistSyncTarget(
                                playlistId = null,
                                name = "红心歌单",
                                coverUrl = likedCoverUrl,
                                trackCount = likedCount,
                            )
                        },
                    )
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    if (likedCoverUrl.isNotBlank()) {
                        CoverArtwork(url = likedCoverUrl, cornerRadius = 12.dp, modifier = Modifier.fillMaxSize())
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0x36000000)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = Color(0xFFFF4D6D),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = Color(0xFFFF4D6D),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = tr("红心歌单", "Red Heart"),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(palette.accentSoft)
                                .padding(horizontal = 6.dp, vertical = 1.5.dp),
                        ) {
                            Text(
                                text = tr("置顶", "Pinned"),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accent,
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = tr("${likedCount} 首歌曲 · 听歌红心自动归纳", "$likedCount tracks · Auto-synced likes"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.textMuted)
            }
        }

        if (orderedPlaylists.isEmpty()) {
            item {
                FrostedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    onClick = { showCreate = true },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(tr("还没有本地歌单", "No local playlists yet"), style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Spacer(Modifier.height(6.dp))
                        Text(tr("点击这里新建歌单，或前往「歌单」页导入网易云 / QQ 音乐歌单", "Tap here to create one, or import from NetEase / QQ in Match"), style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    }
                }
            }
        } else {
            itemsIndexed(orderedPlaylists, key = { _, pl -> "lpl_${pl.id}" }) { idx, pl ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem()
                        .padding(horizontal = 14.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isReorderMode) palette.accentSoft.copy(alpha = 0.35f) else Color.Transparent)
                        .combinedClickable(
                            onClick = { if (!isReorderMode) onOpenPlaylist(pl) },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                longPressedPlaylist = LocalPlaylistSyncTarget(
                                    playlistId = pl.id,
                                    name = pl.name,
                                    coverUrl = pl.coverUrl,
                                    trackCount = pl.trackCount,
                                )
                            },
                        )
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverArtwork(url = pl.coverUrl, cornerRadius = 12.dp, modifier = Modifier.size(58.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pl.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        val countLabel = tr("${pl.trackCount} 首歌曲", "${pl.trackCount} tracks")
                        Text(
                            text = buildString {
                                append(countLabel)
                                if (pl.description.isNotBlank()) append(" · ${pl.description}")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (isReorderMode) {
                        IconButton(onClick = { moveLocal(idx, idx - 1) }, enabled = idx > 0) {
                            Icon(
                                Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "上移",
                                tint = if (idx > 0) palette.accent else palette.textMuted.copy(alpha = 0.35f),
                            )
                        }
                        IconButton(onClick = { moveLocal(idx, idx + 1) }, enabled = idx < orderedPlaylists.lastIndex) {
                            Icon(
                                Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "下移",
                                tint = if (idx < orderedPlaylists.lastIndex) palette.accent else palette.textMuted.copy(alpha = 0.35f),
                            )
                        }
                    } else {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.textMuted)
                    }
                }
            }
        }
    }

    if (showCreate) {
        CreatePlaylistDialog(
            onDismiss = { showCreate = false },
            onCreate = { name ->
                onCreatePlaylist(name)
                showCreate = false
            },
        )
    }

    longPressedPlaylist?.let { target ->
        LocalPlaylistActionSheet(
            target = target,
            isLoggedIn = isBiliLoggedIn,
            extraActionTitle = if (target.playlistId != null && orderedPlaylists.size > 1) {
                if (isReorderMode) tr("退出排序模式", "Exit Reorder Mode") else tr("调整歌单顺序", "Reorder Playlists")
            } else {
                null
            },
            extraActionSubtitle = if (target.playlistId != null && orderedPlaylists.size > 1) {
                tr("上下移动自建歌单的展示位置", "Move custom playlists up or down")
            } else {
                null
            },
            onExtraAction = {
                longPressedPlaylist = null
                isReorderMode = !isReorderMode
            },
            onDismiss = { longPressedPlaylist = null },
            onRequestSyncToBili = {
                longPressedPlaylist = null
                syncDialogTarget = target
            },
            onOpenQrLogin = {
                longPressedPlaylist = null
                onOpenQrLogin()
            },
        )
    }

    syncDialogTarget?.let { target ->
        SyncPlaylistToBiliDialog(
            target = target,
            onDismiss = { syncDialogTarget = null },
            onConfirm = { folderTitle, isPrivate ->
                syncDialogTarget = null
                onSyncPlaylistToBili(target.playlistId, folderTitle, isPrivate)
            },
        )
    }
}

@Composable
fun BiliFavFoldersListScreen(
    folders: List<BiliFavFolder>,
    isLoading: Boolean,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenFolder: (BiliFavFolder) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            top = 8.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = palette.textPrimary)
                    }
                    Text(tr("Bilibili 收藏夹", "Bilibili Favorites"), style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
                }
                IconButton(onClick = onRefresh) {
                    SpinningRefreshArrow(spinning = isLoading, iconSize = 22.dp, tint = palette.accent, contentDescription = "刷新")
                }
            }
        }

        if (isLoading) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    WhiteCardRefreshLoader(badgeSize = 40.dp, iconSize = 22.dp, tint = palette.accent)
                }
            }
        } else if (folders.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    Text(tr("暂未同步到收藏夹，点击右上角刷新试试", "No cloud folders yet. Tap refresh above."), style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                }
            }
        } else {
            items(folders, key = { "bfav_${it.mediaId}" }) { folder ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenFolder(folder) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.size(58.dp)) {
                        CoverArtwork(url = folder.coverUrl, cornerRadius = 12.dp, modifier = Modifier.fillMaxSize())
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(3.dp)
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(palette.accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.FolderSpecial, contentDescription = null, tint = palette.onAccent, modifier = Modifier.size(12.dp))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = folder.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tr("${folder.mediaCount} 个视频 · ${folder.creatorName}", "${folder.mediaCount} items · ${folder.creatorName}"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.textMuted)
                }
            }
        }
    }
}

@Composable
fun FollowingsScreen(
    followings: List<BiliFollowing>,
    isLoading: Boolean,
    hasMore: Boolean,
    bottomContentPadding: PaddingValues,
    title: String = tr("我的关注", "Following"),
    subtitle: String = tr("点击 UP 主浏览其主页投稿", "Tap any creator to browse uploads"),
    emptyText: String = tr("暂无关注的 UP 主或需要重新登录 B 站", "No followed creators yet, or sign in again."),
    loadMoreLabel: String = tr("加载更多关注", "Load More"),
    onBack: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenArtist: (Long) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            top = 8.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = palette.textPrimary)
                }
                Column {
                    Text(title, style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                }
            }
        }

        if (isLoading && followings.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    WhiteCardRefreshLoader(badgeSize = 40.dp, iconSize = 22.dp, tint = palette.accent)
                }
            }
        } else if (followings.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                }
            }
        } else {
            items(followings, key = { "up_${it.mid}" }) { up ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenArtist(up.mid) }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverArtwork(
                        url = up.avatarUrl,
                        cornerRadius = 26.dp,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = up.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (up.sign.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = up.sign,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.textMuted)
                }
            }

            if (hasMore) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isLoading) {
                            WhiteCardRefreshLoader(badgeSize = 32.dp, iconSize = 18.dp, tint = palette.accent)
                        } else {
                            TextButton(onClick = onLoadMore) {
                                Text(loadMoreLabel, color = palette.accent)
                            }
                        }
                    }
                }
            }
        }
    }
}
