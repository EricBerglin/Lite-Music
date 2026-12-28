package com.bilipure.music.ui.screens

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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

@Composable
fun ArtistDetailScreen(
    artist: ArtistProfile?,
    targetMid: Long = 0L,
    isLoading: Boolean,
    isFollowed: Boolean = false,
    isFollowBusy: Boolean = false,
    playbackState: PlaybackUiState,
    cleanTitleEnabled: Boolean,
    offlineKeys: Set<String>,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onToggleFollow: (() -> Unit)? = null,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenVideo: ((Track) -> Unit)? = null,
    onTrackMore: (Track) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val biliPink = palette.brandAccent
    val resolvedMid = artist?.mid?.takeIf { it > 0L } ?: targetMid
    val tracks = artist?.tracks.orEmpty()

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
                    .background(Brush.verticalGradient(listOf(palette.ambientTop, palette.bgCanvas)))
                    .statusBarsPadding()
                    .padding(16.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = palette.textPrimary)
                        }
                        Row(
                            modifier = Modifier
                                .height(34.dp)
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
                                    openBilibiliAppExternal(context, resolvedMid)
                                }
                                .padding(horizontal = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            BiliPinkLittleTvIcon(
                                size = 20.dp,
                                pinkColor = biliPink,
                            )
                            Text(
                                text = "小电视",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = biliPink,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    val displayName = artist?.name ?: tr("UP 主主页", "Creator Profile")
                    BiliAuthorAvatarWithFrame(
                        avatarUrl = artist?.avatarUrl.orEmpty(),
                        pendantUrl = artist?.pendantUrl.orEmpty(),
                        officialType = artist?.officialType ?: -1,
                        fallbackInitial = displayName.take(1).ifBlank { "B" },
                        avatarSize = 84.dp,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        val artistLevel = artist?.level ?: 0
                        if (artistLevel > 0) {
                            BiliLevelBadge(level = artistLevel)
                        }
                    }
                    if (!artist?.sign.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = artist.sign,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    if (tracks.isNotEmpty() || (resolvedMid > 0L && onToggleFollow != null)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (tracks.isNotEmpty()) {
                                Button(
                                    onClick = { onPlayTrack(tracks.first(), tracks) },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text(tr("播放全部投稿 (${tracks.size})", "Play All (${tracks.size})"))
                                }
                            }
                            if (resolvedMid > 0L && onToggleFollow != null) {
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleFollow()
                                    },
                                    enabled = !isFollowBusy,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (isFollowed) palette.divider else palette.accent.copy(alpha = 0.45f),
                                    ),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (isFollowed) palette.bgElevated else palette.accentSoft,
                                        contentColor = if (isFollowed) palette.textSecondary else palette.accent,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isFollowed) Icons.Rounded.Check else Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = when {
                                            isFollowBusy -> tr("处理中…", "...")
                                            isFollowed -> tr("已关注", "Following")
                                            else -> tr("关注", "Follow")
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isLoading) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                    WhiteCardRefreshLoader(badgeSize = 40.dp, iconSize = 22.dp, tint = palette.accent)
                }
            }
        } else {
            items(tracks, key = { "art_${it.uniqueKey}" }) { track ->
                TrackRow(
                    track = track,
                    cleanTitleEnabled = cleanTitleEnabled,
                    isCurrent = playbackState.currentTrack?.uniqueKey == track.uniqueKey,
                    isPlaying = playbackState.isPlaying,
                    isCached = track.uniqueKey in offlineKeys,
                    onClick = {
                        if (onOpenVideo != null) {
                            onOpenVideo(track)
                        } else {
                            onPlayTrack(track, tracks)
                        }
                    },
                    onMoreClick = { onTrackMore(track) },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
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
