package com.bilipure.music.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.BiliFavFolder
import com.bilipure.music.domain.model.BiliUser
import com.bilipure.music.domain.model.Playlist
import com.bilipure.music.ui.components.CoverArtwork
import com.bilipure.music.ui.components.DeepSeekAnimeBadge
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.comicHardShadow
import com.bilipure.music.ui.theme.pressableScale
import com.bilipure.music.ui.theme.tr
import com.eric.changheng.model.TimerMode
import com.eric.changheng.model.TimerPhase
import com.eric.changheng.service.FocusTimerService
import com.eric.changheng.ui.components.ChanghengBrandMark

/**
 * Lite Music 「纯白卡片」主题专属我的页 — 1:1 还原 Stitch 定稿 (`white_card_mine_v2`):
 * 1. 顶栏：左上角「常恒」品牌入口（含独立运行态计时胶囊）+ 右上角深浅色切换与设置按钮
 * 2. 账号与 DeepSeek AI 整合白卡（账号行右上角带「退出 / 登录」胶囊 + 下半区粉色鲸鱼 DeepSeek AI 引擎入口）
 * 3. 三列带唱片叠层露出效果的快捷白卡：`喜欢`、`最近`、`离线` + 右下角快捷播放圆钮
 * 4. `自建歌单 N | B站收藏夹` 切换 + 右侧 3 枚极简图标（`+` 新建、`≡` 排序、`⊞` 更多工具抽屉收纳漫游模式/我的关注/收藏夹同步/AI配置）
 * 5. 纯净歌单列表 + 底部居中纯白 `展开全部` 胶囊
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PureWhiteMineScreen(
    likedCount: Int,
    likedCoverUrl: String,
    historyCount: Int,
    historyCoverUrl: String,
    offlineCount: Int,
    offlineCoverUrl: String,
    offlineSizeBytes: Long,
    localPlaylists: List<Playlist>,
    playlistOrder: List<String>,
    currentUser: BiliUser?,
    biliFavFolders: List<BiliFavFolder>,
    isDeepSeekConfigured: Boolean,
    deepSeekModelLabel: String,
    bottomContentPadding: PaddingValues,
    onOpenSettings: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onOpenQrLogin: () -> Unit,
    onLogout: () -> Unit,
    onOpenDeepSeekConfig: () -> Unit,
    onOpenChangheng: () -> Unit = {},
    onOpenLiked: () -> Unit,
    onPlayLiked: () -> Unit,
    onOpenHistory: () -> Unit,
    onPlayHistory: () -> Unit,
    onOpenOffline: () -> Unit,
    onPlayOffline: () -> Unit,
    onOpenLocalPlaylistsList: () -> Unit,
    onOpenLocalPlaylist: (Playlist) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onOpenBiliFavList: () -> Unit,
    onOpenBiliFavFolder: (BiliFavFolder) -> Unit,
    onStartRoam: () -> Unit,
    onOpenFollowings: () -> Unit,
    onSyncPlaylistToBili: (playlistId: Long?, folderTitle: String, isPrivate: Boolean) -> Unit = { _, _, _ -> },
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    var showBiliTab by remember { mutableStateOf(false) }
    var expandAll by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var showMoreToolsSheet by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var longPressedPlaylist by remember { mutableStateOf<LocalPlaylistSyncTarget?>(null) }
    var syncDialogTarget by remember { mutableStateOf<LocalPlaylistSyncTarget?>(null) }

    val orderedPlaylists = remember(localPlaylists, playlistOrder) {
        if (playlistOrder.isEmpty()) localPlaylists else {
            val rank = playlistOrder.withIndex().associate { it.value to it.index }
            localPlaylists.sortedBy { rank[it.id.toString()] ?: Int.MAX_VALUE }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 26.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // 1. Top Header: Interactive Changheng (常恒) Entry + Floating Theme & Settings Buttons
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ChanghengMineHeaderEntry(
                    onClick = onOpenChangheng,
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val themeAction = if (palette.isDark) {
                        tr("切换到浅色模式", "Switch to light mode")
                    } else {
                        tr("切换到深色模式", "Switch to dark mode")
                    }
                    MineHeaderButton(label = themeAction, onClick = onToggleDarkMode) {
                        Crossfade(
                            targetState = palette.isDark,
                            animationSpec = tween(360),
                            label = "mineThemeIcon",
                        ) { isDark ->
                            Icon(
                                imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = null,
                                tint = palette.textPrimary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }
                    MineHeaderButton(label = tr("设置", "Settings"), onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = palette.textPrimary,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
            }
        }

        // 2. Profile + DeepSeek AI Summary Card
        item {
            val cardShape = if (palette.isComicCard) RoundedCornerShape(3.dp) else RoundedCornerShape(24.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .then(
                        if (palette.isComicCard) {
                            Modifier.comicHardShadow(palette, offsetX = 4.dp, offsetY = 4.dp, cornerRadius = 3.dp)
                        } else {
                            Modifier.shadow(
                                elevation = 10.dp,
                                shape = cardShape,
                                ambientColor = Color(0x14111216),
                                spotColor = Color(0x10111216),
                            )
                        }
                    )
                    .clip(cardShape)
                    .background(palette.bgSurface)
                    .then(
                        if (palette.isComicCard) Modifier.border(2.dp, palette.comicBorder, cardShape) else Modifier
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Upper Tier: Avatar + Username + VIP Badge + Logout/Login Pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { if (currentUser == null) onOpenQrLogin() },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, palette.accent.copy(alpha = 0.5f), CircleShape)
                            .background(palette.bgElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (currentUser != null && currentUser.avatarUrl.isNotBlank()) {
                            AsyncImage(
                                model = currentUser.avatarUrl,
                                contentDescription = currentUser.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = palette.textMuted,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }

                    Spacer(Modifier.width(13.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = currentUser?.name ?: tr("点击登录 B 站账号", "Sign in to Bilibili"),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (currentUser != null) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(palette.accentSoft)
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = currentUser.vipLabel.ifBlank {
                                            if (currentUser.isVip) tr("大会员", "VIP") else tr("已登录", "Signed in")
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = palette.accent,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = if (currentUser != null) {
                                "UID ${currentUser.mid}"
                            } else {
                                tr("登录后解锁 Hi-Res 音质与云端收藏夹", "Unlock Hi-Res audio & cloud folders")
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(Modifier.width(8.dp))

                    // Logout / Login Pill right inside Mine profile card
                    if (currentUser != null) {
                        Box(
                            modifier = Modifier
                                .pressableScale()
                                .clip(RoundedCornerShape(50))
                                .background(palette.bgElevated)
                                .border(0.8.dp, palette.divider, RoundedCornerShape(50))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showLogoutConfirm = true
                                }
                                .padding(horizontal = 13.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = tr("退出", "Sign out"),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = palette.danger,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .pressableScale()
                                .clip(RoundedCornerShape(50))
                                .background(palette.accentFill)
                                .clickable(onClick = onOpenQrLogin)
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = tr("登录", "Sign in"),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = palette.onAccentFill,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                // Lower Tier: Inset Rounded DeepSeek AI Engine Banner (with Sakura-Pink Whale!)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressableScale(0.985f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.bgElevated)
                        .clickable(onClick = onOpenDeepSeekConfig)
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DeepSeekAnimeBadge(size = 38.dp, cornerRadius = 11.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = tr("DeepSeek AI 引擎", "DeepSeek AI Engine"),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = palette.textPrimary,
                            )
                            if (isDeepSeekConfigured) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(palette.accent),
                                )
                            }
                        }
                        Text(
                            text = if (isDeepSeekConfigured) {
                                tr("$deepSeekModelLabel 已连接", "$deepSeekModelLabel ready")
                            } else {
                                tr("点击配置 API Key，解锁私人推荐与 AI 识词", "Tap to configure API Key for AI features")
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.5.sp),
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = palette.textMuted,
                        modifier = Modifier.size(19.dp),
                    )
                }

            }
        }

        // 3. Three-Column Quick Library White Cards (喜欢 / 最近 / 离线)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                WhiteQuickSleeveCard(
                    title = tr("喜欢", "Liked"),
                    count = likedCount,
                    coverUrl = likedCoverUrl,
                    sleeveTint = palette.accentSoft,
                    onClick = onOpenLiked,
                    onQuickPlay = onPlayLiked,
                    modifier = Modifier.weight(1f),
                )
                WhiteQuickSleeveCard(
                    title = tr("最近", "Recent"),
                    count = historyCount,
                    coverUrl = historyCoverUrl,
                    sleeveTint = if (palette.isDark) palette.bgElevated else Color(0xFFE6EAF0),
                    onClick = onOpenHistory,
                    onQuickPlay = onPlayHistory,
                    modifier = Modifier.weight(1f),
                )
                WhiteQuickSleeveCard(
                    title = tr("离线", "Offline"),
                    count = offlineCount,
                    coverUrl = offlineCoverUrl,
                    sleeveTint = if (palette.isDark) palette.bgElevated else Color(0xFFE8ECF2),
                    useDiscPlaceholder = offlineCoverUrl.isBlank(),
                    onClick = onOpenOffline,
                    onQuickPlay = onPlayOffline,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 4. Playlists Header Row: 「自建歌单 N | B站收藏夹」 + Right 3 Icons (+ / ≡ / ⊞ More Tools)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = tr("自建歌单", "Playlists"),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = if (!showBiliTab) FontWeight.ExtraBold else FontWeight.Medium,
                        ),
                        color = if (!showBiliTab) palette.textPrimary else palette.textMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showBiliTab = false }
                            .padding(vertical = 2.dp),
                    )
                    Text(
                        text = tr("B站收藏夹", "Bili Folders"),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = if (showBiliTab) FontWeight.ExtraBold else FontWeight.Medium,
                        ),
                        color = if (showBiliTab) palette.textPrimary else palette.textMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showBiliTab = true }
                            .padding(vertical = 2.dp),
                    )
                }

                // Right 3 minimal outline icons: + (New), ≡ (Sort), ⊞ (More Tools Sheet)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .pressableScale()
                            .clip(CircleShape)
                            .clickable { showCreateDialog = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddBox,
                            contentDescription = tr("新建歌单", "New Playlist"),
                            tint = palette.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .pressableScale()
                            .clip(CircleShape)
                            .clickable(onClick = onOpenLocalPlaylistsList),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = tr("管理排序", "Sort"),
                            tint = palette.textSecondary,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    // 3rd Icon: More Tools (漫游模式 / 我的关注 / B站收藏夹同步 / DeepSeek AI)
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .pressableScale()
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showMoreToolsSheet = true
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GridView,
                            contentDescription = tr("更多功能", "More Tools"),
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // 5. Playlist Rows directly on mist canvas: Pinned 「红心歌单」 ALWAYS #1 + custom playlists + 「展开全部」 pill
        if (!showBiliTab) {
            // Pinned #1 Red-Heart Playlist (auto-collects every red-hearted track in real time!)
            item(key = "pinned_red_heart_playlist") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = { onOpenLiked() },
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
                        .padding(horizontal = 20.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .shadow(
                                elevation = 4.dp,
                                shape = RoundedCornerShape(14.dp),
                                ambientColor = Color(0x16FF4D6D),
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (likedCoverUrl.isNotBlank()) {
                            CoverArtwork(
                                url = likedCoverUrl,
                                cornerRadius = 14.dp,
                                modifier = Modifier.fillMaxSize(),
                            )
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
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = tr("红心歌单", "Red Heart"),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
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
                                    maxLines = 1,
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tr("${likedCount}首 · 听歌红心自动归纳", "$likedCount tracks · Auto-synced likes"),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            val visiblePlaylists = if (expandAll) orderedPlaylists else orderedPlaylists.take(3)
            if (visiblePlaylists.isNotEmpty()) {
                items(visiblePlaylists, key = { it.id }) { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = { onOpenLocalPlaylist(pl) },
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
                            .padding(horizontal = 20.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverArtwork(
                            url = pl.coverUrl,
                            cornerRadius = 14.dp,
                            modifier = Modifier
                                .size(56.dp)
                                .shadow(
                                    elevation = 4.dp,
                                    shape = RoundedCornerShape(14.dp),
                                    ambientColor = Color(0x12111216),
                                ),
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pl.name,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tr("${pl.trackCount}首", "${pl.trackCount} tracks"),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                                color = palette.textSecondary,
                            )
                        }
                    }
                }
            }
            if (orderedPlaylists.size > 3) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .pressableScale()
                                .shadow(
                                    elevation = 6.dp,
                                    shape = RoundedCornerShape(50),
                                    ambientColor = Color(0x14111216),
                                    spotColor = Color(0x10111216),
                                )
                                .clip(RoundedCornerShape(50))
                                .background(palette.bgSurface)
                                .clickable { expandAll = !expandAll }
                                .padding(horizontal = 24.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = if (expandAll) tr("收起列表", "Show Less") else tr("展开全部", "Expand All"),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = palette.textPrimary,
                            )
                        }
                    }
                }
            }
        } else {
            // Bilibili Cloud Favorite Folders tab
            if (currentUser == null) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .pressableScale()
                                .clip(RoundedCornerShape(50))
                                .background(palette.accentSoft)
                                .clickable(onClick = onOpenQrLogin)
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = tr("登录 B 站同步云端收藏夹", "Sign in to sync Bilibili folders"),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.accent,
                            )
                        }
                    }
                }
            } else if (biliFavFolders.isEmpty()) {
                item {
                    Text(
                        text = tr("暂无可显示的 B 站收藏夹", "No Bilibili folders found"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textMuted,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
            } else {
                val visibleFolders = if (expandAll) biliFavFolders else biliFavFolders.take(4)
                items(visibleFolders, key = { it.mediaId }) { folder ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenBiliFavFolder(folder) }
                            .padding(horizontal = 20.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverArtwork(
                            url = folder.coverUrl,
                            cornerRadius = 14.dp,
                            modifier = Modifier.size(56.dp),
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = folder.title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tr("${folder.mediaCount} 个投稿 · B 站云端", "${folder.mediaCount} videos · Bilibili"),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                                color = palette.textSecondary,
                            )
                        }
                    }
                }
                if (biliFavFolders.size > 4) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .pressableScale()
                                    .shadow(6.dp, RoundedCornerShape(50), ambientColor = Color(0x14111216))
                                    .clip(RoundedCornerShape(50))
                                    .background(palette.bgSurface)
                                    .clickable { expandAll = !expandAll }
                                    .padding(horizontal = 24.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = if (expandAll) tr("收起列表", "Show Less") else tr("展开全部", "Expand All"),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = palette.textPrimary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Long-press Playlist Options Sheet (Sync to Bilibili Favorite Folder)
    longPressedPlaylist?.let { target ->
        LocalPlaylistActionSheet(
            target = target,
            isLoggedIn = currentUser != null,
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

    // Logout Confirmation Dialog (prevents accidental tap on 「退出」)
    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            containerColor = palette.bgSurface,
            title = { Text(tr("退出 B 站账号", "Sign Out of Bilibili"), fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                Text(
                    text = tr("确定要退出当前登录的 B 站账号吗？退出后将暂停云端收藏夹同步与高品音质权限。", "Are you sure you want to sign out? Cloud folder sync and VIP audio quality will pause."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutConfirm = false
                        onLogout()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.danger, contentColor = palette.onAccent),
                ) {
                    Text(tr("确认退出", "Sign Out"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text(tr("取消", "Cancel"), color = palette.textSecondary)
                }
            },
        )
    }

    // Create Playlist Dialog
    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = palette.bgSurface,
            title = { Text(tr("新建本地歌单", "New Playlist"), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    placeholder = { Text(tr("输入歌单名称", "Playlist name")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newPlaylistName.trim()
                        if (trimmed.isNotEmpty()) {
                            onCreatePlaylist(trimmed)
                            newPlaylistName = ""
                            showCreateDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill),
                ) {
                    Text(tr("创建", "Create"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(tr("取消", "Cancel"), color = palette.textSecondary)
                }
            },
        )
    }

    // More Tools Bottom Sheet (opened by 3rd ⊞ icon next to + and ≡)
    if (showMoreToolsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMoreToolsSheet = false },
            containerColor = palette.bgCanvas,
            contentColor = palette.textPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = tr("更多功能", "More Tools"),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = palette.textPrimary,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(6.dp, RoundedCornerShape(22.dp), ambientColor = Color(0x12111216))
                        .clip(RoundedCornerShape(22.dp))
                        .background(palette.bgSurface),
                ) {
                    WhiteMoreToolRow(
                        icon = Icons.Rounded.Radio,
                        title = tr("漫游模式", "Roam Radio"),
                        subtitle = tr("开启个性化无限音乐电台", "Personalized endless radio"),
                        onClick = {
                            showMoreToolsSheet = false
                            onStartRoam()
                        },
                    )
                    HorizontalDivider(color = palette.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    WhiteMoreToolRow(
                        icon = null,
                        usePinkDeepSeek = true,
                        title = tr("DeepSeek AI 配置", "DeepSeek AI Setup"),
                        subtitle = if (isDeepSeekConfigured) {
                            tr("$deepSeekModelLabel · 已连接", "$deepSeekModelLabel · Connected")
                        } else {
                            tr("配置 API Key 启用 AI 推荐与识词", "Configure API Key for AI features")
                        },
                        onClick = {
                            showMoreToolsSheet = false
                            onOpenDeepSeekConfig()
                        },
                    )
                    HorizontalDivider(color = palette.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    WhiteMoreToolRow(
                        icon = Icons.Rounded.People,
                        title = tr("我的关注", "Following Creators"),
                        subtitle = tr("查看关注的音乐 UP 主与投稿", "Followed music creators & uploads"),
                        onClick = {
                            showMoreToolsSheet = false
                            if (currentUser != null) onOpenFollowings() else onOpenQrLogin()
                        },
                    )
                    HorizontalDivider(color = palette.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    WhiteMoreToolRow(
                        icon = Icons.Rounded.CloudSync,
                        title = tr("B 站收藏夹同步", "Bilibili Cloud Folders"),
                        subtitle = tr("已同步 ${biliFavFolders.size} 个云端收藏夹 · 离线 ${Formatters.formatFileSize(offlineSizeBytes)}", "${biliFavFolders.size} synced cloud folders"),
                        onClick = {
                            showMoreToolsSheet = false
                            if (currentUser != null) onOpenBiliFavList() else onOpenQrLogin()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ChanghengMineHeaderEntry(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val pillShape = if (palette.isComicCard) RoundedCornerShape(3.dp) else RoundedCornerShape(50)
    val entryLabel = tr("打开常恒", "Open Changheng")

    Box(
        modifier = modifier,
        contentAlignment = Alignment.CenterStart,
    ) {
        // Unified 42.dp floating white capsule pill (identical height, surface & shadow to right-side Moon & Settings pills)
        Row(
            modifier = Modifier
                .height(42.dp)
                .pressableScale(0.96f)
                .then(
                    if (palette.isComicCard) {
                        Modifier.comicHardShadow(palette, offsetX = 3.dp, offsetY = 3.dp, cornerRadius = 3.dp)
                    } else {
                        Modifier.shadow(
                            elevation = 6.dp,
                            shape = pillShape,
                            ambientColor = Color(0x14111216),
                            spotColor = Color(0x10111216),
                        )
                    }
                )
                .clip(pillShape)
                .background(palette.bgSurface)
                .then(
                    if (palette.isComicCard) Modifier.border(2.dp, palette.comicBorder, pillShape) else Modifier
                )
                .clickable(role = Role.Button) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
                .semantics { contentDescription = entryLabel }
                .padding(start = 13.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChanghengEightPointStarIcon(
                isDark = palette.isDark,
                size = 23.dp,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = tr("常恒", "Changheng"),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.5.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                ),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            ChanghengHeaderLiveBadge()
            Spacer(Modifier.width(3.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.textMuted.copy(alpha = 0.68f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * Changheng (常恒) monochrome emblem — renders the original Changheng default app icon
 * (3/4 rounded-cap circular progress ring + faint track + 4-pointed center star) in crisp B&W.
 */
@Composable
private fun ChanghengEightPointStarIcon(
    isDark: Boolean = false,
    size: androidx.compose.ui.unit.Dp = 23.dp,
) {
    val ink = if (isDark) Color(0xFFF5F5F7) else Color(0xFF18181B)
    val track = ink.copy(alpha = if (isDark) 0.22f else 0.16f)
    androidx.compose.foundation.Canvas(
        modifier = Modifier.size(size),
    ) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val strokeWidth = (w * 0.125f).coerceAtLeast(1.8f)
        val radius = (minOf(w, h) - strokeWidth) * 0.46f
        val arcTopLeft = androidx.compose.ui.geometry.Offset(cx - radius, cy - radius)
        val arcSize = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f)

        // Subtle full-circle background track
        drawCircle(
            color = track,
            radius = radius,
            center = androidx.compose.ui.geometry.Offset(cx, cy),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeWidth),
        )
        // Bold 270-degree rounded-cap progress arc (12 o'clock clockwise to 9 o'clock)
        drawArc(
            color = ink,
            startAngle = -90f,
            sweepAngle = 270f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = strokeWidth,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
            ),
        )
        // Crisp 4-pointed diamond star in center
        val outerR = radius * 0.46f
        val innerR = radius * 0.12f
        val starPath = androidx.compose.ui.graphics.Path().apply {
            moveTo(cx, cy - outerR)
            lineTo(cx + innerR, cy - innerR)
            lineTo(cx + outerR, cy)
            lineTo(cx + innerR, cy + innerR)
            lineTo(cx, cy + outerR)
            lineTo(cx - innerR, cy + innerR)
            lineTo(cx - outerR, cy)
            lineTo(cx - innerR, cy - innerR)
            close()
        }
        drawPath(path = starPath, color = ink)
    }
}

@Composable
private fun ChanghengHeaderLiveBadge() {
    val palette = LocalBiliPurePalette.current
    val timer by FocusTimerService.runtime.collectAsState()
    val sport by FocusTimerService.sport.collectAsState()
    val focusActive = timer.phase != TimerPhase.IDLE
    val sportActive = !focusActive && sport.phase != TimerPhase.IDLE
    val isRunning = (focusActive && timer.phase == TimerPhase.RUNNING) ||
        (sportActive && sport.phase == TimerPhase.RUNNING)
    val activeBadge = when {
        focusActive -> {
            val statusText = when {
                timer.phase != TimerPhase.RUNNING -> tr("已暂停", "Paused")
                timer.mode == TimerMode.FOCUS -> tr("专注中", "Focus")
                else -> tr("休息中", "Break")
            }
            "$statusText ${timer.formattedClock}"
        }
        sportActive -> {
            val statusText = if (sport.phase == TimerPhase.RUNNING) {
                tr("运动中", "Sport")
            } else {
                tr("已暂停", "Paused")
            }
            "$statusText ${sport.formattedClock}"
        }
        else -> null
    } ?: return

    val badgeShape = if (palette.isComicCard) RoundedCornerShape(4.dp) else RoundedCornerShape(50)
    Spacer(Modifier.width(8.dp))
    Row(
        modifier = Modifier
            .clip(badgeShape)
            .background(palette.accentSoft)
            .border(
                width = if (palette.isComicCard) 1.2.dp else 0.8.dp,
                color = if (palette.isComicCard) palette.comicBorder else palette.accent.copy(alpha = 0.24f),
                shape = badgeShape,
            )
            .padding(horizontal = 8.dp, vertical = 3.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(if (isRunning) palette.accent else palette.textMuted),
        )
        Text(
            text = activeBadge,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = if (isRunning) palette.accent else palette.textSecondary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun WhiteQuickSleeveCard(
    title: String,
    count: Int,
    coverUrl: String,
    sleeveTint: Color,
    useDiscPlaceholder: Boolean = false,
    onClick: () -> Unit,
    onQuickPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val shape = if (palette.isComicCard) RoundedCornerShape(3.dp) else RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .pressableScale(0.97f)
            .then(
                if (palette.isComicCard) {
                    Modifier.comicHardShadow(palette, offsetX = 3.5.dp, offsetY = 3.5.dp, cornerRadius = 3.dp)
                } else {
                    Modifier.shadow(
                        elevation = 8.dp,
                        shape = shape,
                        ambientColor = Color(0x14111216),
                        spotColor = Color(0x10111216),
                    )
                }
            )
            .clip(shape)
            .background(palette.bgSurface)
            .then(
                if (palette.isComicCard) Modifier.border(2.dp, palette.comicBorder, shape) else Modifier
            )
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Layered sleeve + cover artwork preview
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        ) {
            // Subtle peeking record sleeve behind right edge
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 6.dp, bottom = 6.dp, start = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(sleeveTint),
            )
            if (useDiscPlaceholder) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(end = 6.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.bgElevated),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(palette.bgSurface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Album,
                            contentDescription = null,
                            tint = palette.textPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            } else {
                CoverArtwork(
                    url = coverUrl,
                    cornerRadius = 14.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(end = 6.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = palette.textPrimary,
                    maxLines = 1,
                )
                Text(
                    text = "$count",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = palette.textMuted,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .pressableScale()
                    .clip(CircleShape)
                    .background(palette.bgElevated)
                    .clickable(onClick = onQuickPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = tr("播放", "Play"),
                    tint = palette.textPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun WhiteMoreToolRow(
    icon: ImageVector?,
    usePinkDeepSeek: Boolean = false,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (usePinkDeepSeek) {
            DeepSeekAnimeBadge(size = 40.dp, cornerRadius = 12.dp)
        } else if (icon != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
        Spacer(Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = palette.textPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.textMuted,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun MineHeaderButton(
    label: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val btnShape = if (palette.isComicCard) RoundedCornerShape(3.dp) else CircleShape
    Box(
        modifier = Modifier
            .size(42.dp)
            .pressableScale()
            .then(
                if (palette.isComicCard) {
                    Modifier.comicHardShadow(palette, offsetX = 3.dp, offsetY = 3.dp, cornerRadius = 3.dp)
                } else {
                    Modifier.shadow(
                        elevation = 6.dp,
                        shape = btnShape,
                        ambientColor = Color(0x14111216),
                        spotColor = Color(0x10111216),
                    )
                }
            )
            .clip(btnShape)
            .background(palette.bgSurface)
            .then(
                if (palette.isComicCard) Modifier.border(2.dp, palette.comicBorder, btnShape) else Modifier
            )
            .clickable(role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

internal data class LocalPlaylistSyncTarget(
    val playlistId: Long?, // null = pinned 红心歌单
    val name: String,
    val coverUrl: String,
    val trackCount: Int,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LocalPlaylistActionSheet(
    target: LocalPlaylistSyncTarget,
    isLoggedIn: Boolean,
    extraActionTitle: String? = null,
    extraActionSubtitle: String? = null,
    onExtraAction: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onRequestSyncToBili: () -> Unit,
    onOpenQrLogin: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.bgCanvas,
        contentColor = palette.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Selected Playlist Header Preview
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    if (target.coverUrl.isNotBlank()) {
                        CoverArtwork(
                            url = target.coverUrl,
                            cornerRadius = 12.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = if (target.playlistId == null) Icons.Rounded.Favorite else Icons.Rounded.Album,
                            contentDescription = null,
                            tint = if (target.playlistId == null) Color(0xFFFF4D6D) else palette.accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = target.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = tr("${target.trackCount} 首歌曲", "${target.trackCount} tracks"),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = palette.textSecondary,
                    )
                }
            }

            // Action Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(6.dp, RoundedCornerShape(22.dp), ambientColor = Color(0x12111216))
                    .clip(RoundedCornerShape(22.dp))
                    .background(palette.bgSurface),
            ) {
                WhiteMoreToolRow(
                    icon = Icons.Rounded.CloudSync,
                    title = tr("同步到 B 站收藏夹", "Sync to Bilibili Folder"),
                    subtitle = if (isLoggedIn) {
                        tr("以此歌单新建一个 B 站收藏夹并同步到账号", "Create a new Bilibili folder and sync all tracks")
                    } else {
                        tr("请先扫码登录 B 站账号后再同步", "Sign in to Bilibili first to sync")
                    },
                    onClick = {
                        if (isLoggedIn) onRequestSyncToBili() else onOpenQrLogin()
                    },
                )
                if (extraActionTitle != null && onExtraAction != null) {
                    HorizontalDivider(color = palette.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    WhiteMoreToolRow(
                        icon = Icons.AutoMirrored.Rounded.Sort,
                        title = extraActionTitle,
                        subtitle = extraActionSubtitle.orEmpty(),
                        onClick = onExtraAction,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SyncPlaylistToBiliDialog(
    target: LocalPlaylistSyncTarget,
    onDismiss: () -> Unit,
    onConfirm: (folderTitle: String, isPrivate: Boolean) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    var folderTitle by remember(target) { mutableStateOf(target.name.trim().take(20)) }
    var isPrivate by remember(target) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgSurface,
        title = {
            Text(
                text = tr("同步到 B 站收藏夹", "Sync to Bilibili Folder"),
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (target.trackCount > 0) {
                        tr(
                            "将在你的 B 站账号下新建收藏夹，并自动同步「${target.name}」中的 ${target.trackCount} 首歌曲。",
                            "Creates a new folder in your Bilibili account and syncs all ${target.trackCount} tracks.",
                        )
                    } else {
                        tr(
                            "当前歌单暂无歌曲，将为你先在 B 站账号下创建一个空收藏夹。",
                            "This playlist is empty; an empty Bilibili folder will be created.",
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
                OutlinedTextField(
                    value = folderTitle,
                    onValueChange = { if (it.length <= 20) folderTitle = it },
                    label = { Text(tr("新建 B 站收藏夹名称", "Bilibili Folder Name")) },
                    supportingText = {
                        Text(
                            text = "${folderTitle.length} / 20",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        false to tr("公开收藏夹", "Public"),
                        true to tr("私密收藏夹", "Private"),
                    ).forEach { (priv, label) ->
                        val selected = isPrivate == priv
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) palette.accentSoft else palette.bgElevated)
                                .border(
                                    width = if (selected) 1.dp else 0.8.dp,
                                    color = if (selected) palette.accent else palette.divider,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .clickable { isPrivate = priv }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (selected) palette.accent else palette.textSecondary,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = folderTitle.trim()
                    if (trimmed.isNotEmpty()) {
                        onConfirm(trimmed, isPrivate)
                    }
                },
                enabled = folderTitle.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accentFill,
                    contentColor = palette.onAccentFill,
                ),
            ) {
                Text(tr("新建并同步", "Create & Sync"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("取消", "Cancel"), color = palette.textSecondary)
            }
        },
    )
}
