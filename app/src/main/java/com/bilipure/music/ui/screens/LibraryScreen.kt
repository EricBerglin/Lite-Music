package com.bilipure.music.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.BiliFavFolder
import com.bilipure.music.domain.model.BiliUser
import com.bilipure.music.domain.model.Playlist
import com.bilipure.music.ui.components.CoverArtwork
import com.bilipure.music.ui.components.CreatePlaylistDialog
import com.bilipure.music.ui.components.DeepSeekAnimeBadge
import com.bilipure.music.ui.components.FrostedCard
import com.bilipure.music.ui.theme.LocalAppLanguage
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import com.bilipure.music.ui.theme.tr

private sealed class MineQuickCardItem(
    val orderKey: String,
    val title: String,
    val coverUrl: String,
    val countText: String,
) {
    class Local(val playlist: Playlist) : MineQuickCardItem(
        orderKey = "pl_${playlist.id}",
        title = playlist.name,
        coverUrl = playlist.coverUrl,
        countText = "${playlist.trackCount} 首",
    )

    class BiliFav(val folder: BiliFavFolder) : MineQuickCardItem(
        orderKey = "fav_${folder.mediaId}",
        title = folder.title,
        coverUrl = folder.coverUrl,
        countText = "${folder.mediaCount} 首",
    )
}

/**
 * 「我的」Tab matching Figure 1's clean grouped-card aesthetic:
 * - Top account header + horizontal quick playlist/fav cards (long-press any card to reorder!)
 * - 「音乐库」grouped card: 播放历史 / 我的收藏 / 我的歌单 / 离线缓存
 * - 「更多」grouped card: 漫游模式 / DeepSeek AI 配置 / 我的关注 / Bilibili 收藏夹同步
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    likedCount: Int,
    historyCount: Int,
    offlineCount: Int,
    offlineSizeBytes: Long,
    localPlaylists: List<Playlist>,
    currentUser: BiliUser?,
    biliFavFolders: List<BiliFavFolder>,
    playlistOrder: List<String>,
    isDeepSeekConfigured: Boolean,
    deepSeekModelLabel: String,
    bottomContentPadding: PaddingValues,
    onUpdatePlaylistOrder: (List<String>) -> Unit,
    onOpenLiked: () -> Unit,
    onOpenOffline: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenLocalPlaylistsList: () -> Unit,
    onOpenLocalPlaylist: (Playlist) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onStartRoam: () -> Unit,
    onOpenFollowings: () -> Unit,
    onOpenBiliFavList: () -> Unit,
    onOpenBiliFavFolder: (BiliFavFolder) -> Unit,
    onOpenDeepSeekConfig: () -> Unit,
    onOpenQrLogin: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val lang = LocalAppLanguage.current
    val haptic = LocalHapticFeedback.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var isReorderMode by remember { mutableStateOf(false) }

    // Merge local playlists & Bilibili fav folders and apply user's persisted custom order
    val orderedCards = remember(localPlaylists, biliFavFolders, playlistOrder) {
        val all = localPlaylists.map { MineQuickCardItem.Local(it) } +
            biliFavFolders.map { MineQuickCardItem.BiliFav(it) }
        if (playlistOrder.isEmpty()) {
            all
        } else {
            val rankMap = playlistOrder.withIndex().associate { it.value to it.index }
            all.sortedWith(compareBy<MineQuickCardItem> { rankMap[it.orderKey] ?: Int.MAX_VALUE })
        }
    }

    fun moveCard(fromIndex: Int, toIndex: Int) {
        if (fromIndex !in orderedCards.indices || toIndex !in orderedCards.indices || fromIndex == toIndex) return
        val keys = orderedCards.map { it.orderKey }.toMutableList()
        val moved = keys.removeAt(fromIndex)
        keys.add(toIndex, moved)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onUpdatePlaylistOrder(keys)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Header Row: 「我的」 + Bilibili Account Pill
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = tr("我的", "Library"),
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = palette.textPrimary,
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.glassSurface)
                        .border(0.8.dp, palette.glassBorder, RoundedCornerShape(20.dp))
                        .clickable { if (currentUser == null) onOpenQrLogin() else onOpenBiliFavList() }
                        .padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (currentUser != null) {
                        CoverArtwork(
                            url = currentUser.avatarUrl,
                            cornerRadius = 14.dp,
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape),
                        )
                        Text(
                            text = currentUser.name,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(palette.accentSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Text(
                            text = tr("登录 B 站", "Sign in"),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.accent,
                        )
                    }
                }
            }
        }

        // Top Horizontal Quick Cards (Long-press any card to reorder!)
        if (orderedCards.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isReorderMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = tr("调整歌单顺序（点击左右箭头或置顶）", "Reorder playlists (arrows or pin)"),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.accent,
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.accent)
                                    .clickable { isReorderMode = false }
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = tr("完成", "Done"),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = palette.onAccent,
                                )
                            }
                        }
                    }

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(orderedCards, key = { _, card -> card.orderKey }) { idx, card ->
                            val trackCountNum = when (card) {
                                is MineQuickCardItem.Local -> card.playlist.trackCount
                                is MineQuickCardItem.BiliFav -> card.folder.mediaCount
                            }
                            QuickCollectionThumbCard(
                                coverUrl = card.coverUrl,
                                title = card.title,
                                countText = tr("$trackCountNum 首", "$trackCountNum tracks"),
                                isReorderMode = isReorderMode,
                                canMoveLeft = idx > 0,
                                canMoveRight = idx < orderedCards.lastIndex,
                                onMoveLeft = { moveCard(idx, idx - 1) },
                                onMoveRight = { moveCard(idx, idx + 1) },
                                onPinTop = { moveCard(idx, 0) },
                                onClick = {
                                    if (!isReorderMode) {
                                        when (card) {
                                            is MineQuickCardItem.Local -> onOpenLocalPlaylist(card.playlist)
                                            is MineQuickCardItem.BiliFav -> onOpenBiliFavFolder(card.folder)
                                        }
                                    }
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    isReorderMode = !isReorderMode
                                },
                                modifier = Modifier.animateItem(),
                            )
                        }
                        item(key = "q_add") {
                            Column(
                                modifier = Modifier
                                    .width(114.dp)
                                    .pressableScale()
                                    .clickable { showCreateDialog = true },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(114.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(palette.glassSurface)
                                        .border(0.9.dp, palette.glassBorder, RoundedCornerShape(16.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "新建歌单",
                                        tint = palette.accent,
                                        modifier = Modifier.size(30.dp),
                                    )
                                }
                                Spacer(Modifier.height(7.dp))
                                Text(
                                    text = tr("新建歌单", "New Playlist"),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                )
                                Text(
                                    text = tr("本地整理", "Local"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textMuted,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section 1: 音乐库 (with subtle vertical accent indicator bar like Figure 1)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(16.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(palette.accent.copy(alpha = 0.85f)),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = tr("音乐库", "Music Library"),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                        ),
                        color = palette.textSecondary,
                    )
                }

                FrostedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                    ) {
                        MineGroupedRow(
                            icon = Icons.Rounded.History,
                            title = tr("播放历史", "Play History"),
                            subtitle = tr("$historyCount 首", "$historyCount tracks"),
                            badgeBgDark = palette.accentSoft,
                            badgeTintDark = palette.accent,
                            onClick = onOpenHistory,
                        )
                        HorizontalDivider(
                            color = palette.divider.copy(alpha = 0.55f),
                            thickness = 0.6.dp,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        MineGroupedRow(
                            icon = Icons.Rounded.Favorite,
                            title = tr("我的收藏", "Favorites"),
                            subtitle = tr("$likedCount 首", "$likedCount tracks"),
                            badgeBgDark = Color(0xFF361D2B),
                            badgeTintDark = palette.accent,
                            onClick = onOpenLiked,
                        )
                        HorizontalDivider(
                            color = palette.divider.copy(alpha = 0.55f),
                            thickness = 0.6.dp,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        MineGroupedRow(
                            icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                            title = tr("我的歌单", "My Playlists"),
                            subtitle = tr("${localPlaylists.size} 个歌单", "${localPlaylists.size} playlists"),
                            badgeBgDark = Color(0xFF332319),
                            badgeTintDark = Color(0xFFF5A46E),
                            onClick = onOpenLocalPlaylistsList,
                        )
                        HorizontalDivider(
                            color = palette.divider.copy(alpha = 0.55f),
                            thickness = 0.6.dp,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        MineGroupedRow(
                            icon = Icons.Rounded.CloudDone,
                            title = tr("离线缓存", "Offline Cache"),
                            subtitle = if (offlineCount > 0) {
                                tr(
                                    "$offlineCount 首 · ${Formatters.formatFileSize(offlineSizeBytes)}",
                                    "$offlineCount tracks · ${Formatters.formatFileSize(offlineSizeBytes)}",
                                )
                            } else {
                                tr("查看已下载到本地的音乐", "View downloaded offline tracks")
                            },
                            badgeBgDark = Color(0xFF25233D),
                            badgeTintDark = Color(0xFFB7A6F6),
                            onClick = onOpenOffline,
                        )
                    }
                }
            }
        }

        // Section 2: 更多 (matching Fig 3 with warm amber accent bar + distinct multi-tint icons!)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(16.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (palette.isDark) palette.accentSecondary else palette.accent.copy(alpha = 0.85f)),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = tr("更多", "More"),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                        ),
                        color = palette.textPrimary.copy(alpha = 0.90f),
                    )
                }

                FrostedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                    ) {
                        MineGroupedRow(
                            icon = Icons.Rounded.Radio,
                            title = tr("漫游模式", "Roam Radio"),
                            subtitle = tr("开启个性化无限音乐电台", "Endless personalized music discovery"),
                            badgeBgDark = Color(0xFF332319),
                            badgeTintDark = Color(0xFFF5A46E),
                            onClick = onStartRoam,
                        )
                        HorizontalDivider(
                            color = palette.divider.copy(alpha = 0.55f),
                            thickness = 0.6.dp,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenDeepSeekConfig)
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DeepSeekAnimeBadge(size = 40.dp, cornerRadius = 12.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr("DeepSeek AI 配置", "DeepSeek AI Setup"),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                    ),
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (isDeepSeekConfigured) {
                                        tr("$deepSeekModelLabel · 已连接", "$deepSeekModelLabel · Connected")
                                    } else {
                                        tr("绑定 API Key 解锁 AI 歌单匹配与识词", "Connect API Key for AI match & lyrics")
                                    },
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = palette.textMuted.copy(alpha = 0.72f),
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        HorizontalDivider(
                            color = palette.divider.copy(alpha = 0.55f),
                            thickness = 0.6.dp,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        MineGroupedRow(
                            icon = Icons.Rounded.Groups,
                            title = tr("我的关注", "Following"),
                            subtitle = tr("查看关注的音乐 UP 主与投稿", "Browse followed creators' music uploads"),
                            badgeBgDark = palette.accentSoft,
                            badgeTintDark = palette.accent,
                            trailingStatus = if (currentUser == null) tr("需登录", "Sign in") else null,
                            onClick = {
                                if (currentUser == null) onOpenQrLogin() else onOpenFollowings()
                            },
                        )
                        HorizontalDivider(
                            color = palette.divider.copy(alpha = 0.55f),
                            thickness = 0.6.dp,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        MineGroupedRow(
                            icon = Icons.Rounded.Sync,
                            title = tr("B 站收藏夹同步", "Bilibili Favorites Sync"),
                            subtitle = if (currentUser != null && biliFavFolders.isNotEmpty()) {
                                tr("已同步 ${biliFavFolders.size} 个云端收藏夹", "Synced ${biliFavFolders.size} cloud folders")
                            } else {
                                tr("从 Bilibili 收藏夹导入歌单", "Import tracks from Bilibili cloud folders")
                            },
                            badgeBgDark = Color(0xFF252836),
                            badgeTintDark = Color(0xFFC2C8D8),
                            trailingStatus = if (currentUser == null) tr("需登录", "Sign in") else null,
                            onClick = {
                                if (currentUser == null) onOpenQrLogin() else onOpenBiliFavList()
                            },
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name ->
                onCreatePlaylist(name)
                showCreateDialog = false
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickCollectionThumbCard(
    coverUrl: String,
    title: String,
    countText: String,
    isReorderMode: Boolean,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onPinTop: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    Column(
        modifier = modifier
            .width(114.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Box(
            modifier = Modifier
                .size(114.dp)
                .clip(RoundedCornerShape(16.dp))
                .then(
                    if (isReorderMode) {
                        Modifier.border(1.8.dp, palette.accent, RoundedCornerShape(16.dp))
                    } else {
                        Modifier
                    }
                ),
        ) {
            CoverArtwork(
                url = coverUrl,
                cornerRadius = 16.dp,
                modifier = Modifier.fillMaxSize(),
            )
            if (isReorderMode && canMoveLeft) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                        .clickable(onClick = onPinTop),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerticalAlignTop,
                        contentDescription = "置顶",
                        tint = palette.onAccent,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (isReorderMode) palette.accent else palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = countText,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textMuted,
            maxLines = 1,
        )
        if (isReorderMode) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (canMoveLeft) palette.accentSoft else palette.bgElevated.copy(alpha = 0.5f))
                        .clickable(enabled = canMoveLeft, onClick = onMoveLeft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "左移",
                        tint = if (canMoveLeft) palette.accent else palette.textMuted.copy(alpha = 0.4f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (canMoveRight) palette.accentSoft else palette.bgElevated.copy(alpha = 0.5f))
                        .clickable(enabled = canMoveRight, onClick = onMoveRight),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "右移",
                        tint = if (canMoveRight) palette.accent else palette.textMuted.copy(alpha = 0.4f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MineGroupedRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeBgDark: Color? = null,
    badgeTintDark: Color? = null,
    trailingStatus: String? = null,
    trailingHighlighted: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val tileBg = if (palette.isDark && badgeBgDark != null) badgeBgDark else palette.accentSoft
    val tileTint = if (palette.isDark && badgeTintDark != null) badgeTintDark else palette.accent
    val tileBorder = if (palette.isDark && badgeTintDark != null) badgeTintDark.copy(alpha = 0.22f) else palette.accent.copy(alpha = 0.22f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Color-coded rounded-square icon tile matching Fig 3
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tileBg)
                .border(0.65.dp, tileBorder, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tileTint,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                ),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!trailingStatus.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailingStatus,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (trailingHighlighted) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = if (trailingHighlighted) palette.success else palette.textMuted,
            )
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = palette.textMuted.copy(alpha = 0.72f),
            modifier = Modifier.size(19.dp),
        )
    }
}
