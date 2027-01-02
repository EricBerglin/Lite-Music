package com.bilipure.music.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.ai.BatchSyncItemStatus
import com.bilipure.music.core.ai.ExternalMusicAuthService
import com.bilipure.music.core.ai.PlaylistMatchStore
import com.bilipure.music.core.ai.PlaylistTabMode
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.ExactVersionPref
import com.bilipure.music.domain.model.ExternalPlatform
import com.bilipure.music.ui.components.ExternalAccountSyncSheet
import com.bilipure.music.ui.components.SpinningRefreshArrow
import com.bilipure.music.domain.model.Track
import com.bilipure.music.player.PlaybackUiState
import com.bilipure.music.ui.components.BiliLikeBurstIcon
import com.bilipure.music.ui.components.CoverArtwork
import com.bilipure.music.ui.components.DeepSeekAnimeBadge
import com.bilipure.music.ui.components.FrostedCard
import com.bilipure.music.ui.components.QualityBadge
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.localizedDesc
import com.bilipure.music.ui.theme.localizedLabel
import com.bilipure.music.ui.theme.pressableScale
import com.bilipure.music.ui.theme.tr

/**
 * 「歌单」Tab redesigned to match Stitch minimal gallery spec (`playlist_match_v1`):
 * - Backed by application-scoped [PlaylistMatchStore] so imported playlists, matched results,
 *   and ongoing background matching survive switching tabs!
 * - Mode 1: 歌单匹配 (Batch import NetEase / QQ Music playlists -> match Bilibili audio -> save as local playlist)
 * - Mode 2: 精确匹配 (Single-track precision source finder with version preference + AI lock-on + candidate comparison)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiMatchScreen(
    store: PlaylistMatchStore,
    authService: ExternalMusicAuthService,
    isDeepSeekConfigured: Boolean,
    deepSeekModelShortLabel: String,
    favoriteKeys: Set<String>,
    playbackState: PlaybackUiState,
    cleanTitleEnabled: Boolean,
    bottomContentPadding: PaddingValues,
    onOpenDeepSeekConfig: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onSaveTracksAsPlaylist: (String, String, List<Track>) -> Unit,
    onOpenLocalPlaylist: (Long) -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current

    val uiState by store.state.collectAsState()
    val externalSessions by authService.sessions.collectAsState()
    var candidatePickerIndex by remember { mutableStateOf<Int?>(null) }
    var qrSyncPlatform by remember { mutableStateOf<ExternalPlatform?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 26.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // 1. Editorial Header (Pure White Card uses circular Back + inline title + white DeepSeek pill)
        item {
            if (palette.isPureWhiteCard && onBack != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .pressableScale()
                                .shadow(6.dp, CircleShape, ambientColor = Color(0x14111216))
                                .clip(CircleShape)
                                .background(palette.bgSurface)
                                .clickable(onClick = onBack),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = tr("返回", "Back"),
                                tint = palette.textPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            text = tr("AI 歌单匹配", "AI Playlist Match"),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 21.sp,
                                fontWeight = FontWeight.ExtraBold,
                            ),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .pressableScale()
                            .shadow(6.dp, RoundedCornerShape(50), ambientColor = Color(0x14111216))
                            .clip(RoundedCornerShape(50))
                            .background(palette.bgSurface)
                            .clickable(onClick = onOpenDeepSeekConfig)
                            .padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DeepSeekAnimeBadge(size = 22.dp, cornerRadius = 11.dp)
                        Text(
                            text = if (isDeepSeekConfigured) {
                                tr("$deepSeekModelShortLabel · 已连接", "$deepSeekModelShortLabel · Ready")
                            } else {
                                tr("配置 AI", "Set AI")
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("跨平台智能音源", "Cross-Platform Smart Audio"),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                            color = palette.textSecondary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tr("歌单", "Match"),
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = 30.sp,
                                fontWeight = FontWeight.ExtraBold,
                            ),
                            color = palette.textPrimary,
                        )
                    }

                    // Right AI Model Status Pill with anime DeepSeek whale badge
                    Row(
                        modifier = Modifier
                            .pressableScale()
                            .clip(RoundedCornerShape(20.dp))
                            .background(palette.glassSurface)
                            .border(0.8.dp, palette.glassBorder, RoundedCornerShape(20.dp))
                            .clickable(onClick = onOpenDeepSeekConfig)
                            .padding(start = 5.dp, end = 11.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DeepSeekAnimeBadge(size = 22.dp, cornerRadius = 11.dp)
                        Text(
                            text = if (isDeepSeekConfigured) {
                                tr("$deepSeekModelShortLabel · 已连接", "$deepSeekModelShortLabel · Ready")
                            } else {
                                tr("配置 DeepSeek", "Set DeepSeek")
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }

        // 2. Clean Two-Segment Capsule Mode Switcher (`歌单匹配` | `精确匹配`)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(palette.glassSurface)
                    .border(0.8.dp, palette.glassBorder, RoundedCornerShape(26.dp))
                    .padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                PlaylistTabMode.entries.forEach { mode ->
                    val selected = mode == uiState.activeMode
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(22.dp))
                            .background(if (selected) palette.accent else Color.Transparent)
                            .clickable { store.setMode(mode) }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = mode.localizedLabel(),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                            ),
                            color = if (selected) palette.onAccent else palette.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = mode.localizedDesc(),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                            color = if (selected) palette.onAccent.copy(alpha = 0.85f) else palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // ============================================================
        // MODE 1: 歌单匹配 (Batch External Playlist -> Bilibili Matching)
        // ============================================================
        if (uiState.activeMode == PlaylistTabMode.PLAYLIST_MATCH) {
            item {
                FrostedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    shape = RoundedCornerShape(24.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = tr("导入歌单", "Import Playlist"),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.textPrimary,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Spacer(Modifier.width(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    ExternalPlatform.NETEASE to tr("网易云", "NetEase"),
                                    ExternalPlatform.QQ_MUSIC to tr("QQ音乐", "QQ"),
                                    ExternalPlatform.KUGOU to tr("酷狗", "KuGou"),
                                ).forEach { (plat, label) ->
                                    val selected = uiState.preferredPlatform == plat
                                    val isSignedIn = externalSessions.containsKey(plat)
                                    Row(
                                        modifier = Modifier
                                            .pressableScale()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) palette.accentSoft else palette.bgElevated)
                                            .border(
                                                0.7.dp,
                                                if (selected) palette.accent.copy(alpha = 0.65f) else palette.divider,
                                                RoundedCornerShape(12.dp),
                                            )
                                            .clickable {
                                                store.setPreferredPlatform(plat)
                                                qrSyncPlatform = plat
                                            }
                                            .padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        if (isSignedIn) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.5.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF22C55E)),
                                            )
                                        }
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (selected) palette.accent else palette.textSecondary,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 76.dp, max = 128.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.bgCanvas.copy(alpha = 0.65f))
                                .border(0.8.dp, palette.divider, RoundedCornerShape(16.dp))
                                .padding(13.dp),
                        ) {
                            if (uiState.importInput.isEmpty()) {
                                Text(
                                    text = tr(
                                        "粘贴网易云 / QQ / 酷狗歌单链接、酷狗码或歌单 ID…\n也支持每行输入「歌名 - 歌手」纯文本",
                                        "Paste NetEase / QQ / KuGou link, code, or ID…\nOr enter one 'Song - Artist' per line",
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textMuted,
                                )
                            }
                            BasicTextField(
                                value = uiState.importInput,
                                onValueChange = { store.setImportInput(it) },
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                                cursorBrush = SolidColor(palette.accent),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        if (!uiState.importError.isNullOrBlank()) {
                            Text(
                                text = uiState.importError.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.danger,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .pressableScale()
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(palette.bgElevated)
                                    .border(0.8.dp, palette.glassBorder, RoundedCornerShape(22.dp))
                                    .clickable {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                        if (clip.isNotBlank()) {
                                            store.setImportInput(clip)
                                            Toast.makeText(context, "已粘贴剪贴板内容", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "剪贴板为空", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                                Text(
                                    text = tr("粘贴", "Paste"),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }

                            Button(
                                onClick = {
                                    keyboard?.hide()
                                    store.parseAndStartMatch()
                                },
                                enabled = !uiState.isImporting,
                                shape = RoundedCornerShape(22.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill),
                                modifier = Modifier.weight(1f).height(44.dp),
                            ) {
                                if (uiState.isImporting) {
                                    SpinningRefreshArrow(spinning = true, iconSize = 18.dp, tint = palette.onAccent)
                                    Spacer(Modifier.width(8.dp))
                                    Text(tr("正在解析歌单…", "Parsing playlist…"), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                } else {
                                    Icon(com.bilipure.music.ui.components.DeepSeekIcons.Whale, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(tr("解析并开始匹配", "Parse & Match"), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }

            // Batch Multi-Playlist Account Sync Progress Card
            uiState.multiSync?.let { ms ->
                item {
                    FrostedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        shape = RoundedCornerShape(24.dp),
                        borderColor = palette.accent.copy(alpha = 0.35f),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(11.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    if (ms.isRunning) {
                                        SpinningRefreshArrow(spinning = true, iconSize = 17.dp, tint = palette.accent)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Text(
                                        text = tr(
                                            "多歌单同步 (${ms.completedCount}/${ms.totalCount})",
                                            "Batch Sync (${ms.completedCount}/${ms.totalCount})",
                                        ),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (ms.isRunning) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(palette.danger.copy(alpha = 0.12f))
                                            .clickable { store.stopMultiSync() }
                                            .padding(horizontal = 11.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = tr("暂停", "Stop"),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = palette.danger,
                                        )
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(palette.bgElevated)
                                            .clickable { store.dismissMultiSyncSummary() }
                                            .padding(horizontal = 11.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = tr("收起", "Dismiss"),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = palette.textSecondary,
                                        )
                                    }
                                }
                            }

                            if (ms.statusBanner.isNotBlank()) {
                                Text(
                                    text = ms.statusBanner,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ms.tasks.forEach { task ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(palette.bgCanvas.copy(alpha = 0.6f))
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        CoverArtwork(
                                            url = task.remote.coverUrl,
                                            cornerRadius = 9.dp,
                                            modifier = Modifier.size(38.dp),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = task.remote.name,
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                color = palette.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val subText = when (task.status) {
                                                BatchSyncItemStatus.PENDING -> tr("等待同步…", "Pending…")
                                                BatchSyncItemStatus.FETCHING_TRACKS -> tr("正在读取歌单曲目…", "Fetching tracks…")
                                                BatchSyncItemStatus.MATCHING -> tr(
                                                    "匹配中 ${task.processedSongs}/${task.totalSongs} · 已命中 ${task.matchedSongs} 首",
                                                    "Matching ${task.processedSongs}/${task.totalSongs} · ${task.matchedSongs} found",
                                                )
                                                BatchSyncItemStatus.SAVED -> tr(
                                                    "已存入「我的自建歌单」· ${task.matchedSongs} 首",
                                                    "Saved to My Playlists · ${task.matchedSongs} tracks",
                                                )
                                                BatchSyncItemStatus.FAILED -> task.errorMessage ?: tr("同步失败", "Failed")
                                            }
                                            Text(
                                                text = subText,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                                color = when (task.status) {
                                                    BatchSyncItemStatus.SAVED -> palette.accent
                                                    BatchSyncItemStatus.FAILED -> palette.danger
                                                    else -> palette.textMuted
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        when (task.status) {
                                            BatchSyncItemStatus.FETCHING_TRACKS, BatchSyncItemStatus.MATCHING -> {
                                                SpinningRefreshArrow(spinning = true, iconSize = 16.dp, tint = palette.accent)
                                            }
                                            BatchSyncItemStatus.SAVED -> {
                                                val savedId = task.savedLocalPlaylistId
                                                if (savedId != null) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(50))
                                                            .background(palette.accentSoft)
                                                            .clickable { onOpenLocalPlaylist(savedId) }
                                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                                    ) {
                                                        Text(
                                                            text = tr("打开 ›", "Open ›"),
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = palette.accent,
                                                        )
                                                    }
                                                }
                                            }
                                            else -> Unit
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Imported Playlist Summary Card
            uiState.importedPlaylist?.let { pl ->
                val checkedTracks = uiState.matchedItems.filter { it.isChecked }.mapNotNull { it.selectedTrack }
                val progressFrac = if (uiState.matchTotal > 0) {
                    (uiState.matchCurrent.toFloat() / uiState.matchTotal.toFloat()).coerceIn(0f, 1f)
                } else if (uiState.matchedItems.isNotEmpty()) {
                    1f
                } else {
                    0f
                }

                item {
                    FrostedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CoverArtwork(
                                    url = pl.coverUrl,
                                    cornerRadius = 16.dp,
                                    modifier = Modifier.size(72.dp),
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(palette.bgElevated)
                                            .padding(horizontal = 9.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(palette.accent))
                                        Text(
                                            text = "${pl.platform.localizedLabel()} · ${tr("${pl.songs.size}首", "${pl.songs.size} tracks")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textSecondary,
                                        )
                                    }
                                    Text(
                                        text = pl.name,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 16.5.sp),
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(palette.divider),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(progressFrac)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(
                                                    Brush.horizontalGradient(
                                                        listOf(palette.accent, palette.accentSecondary)
                                                    )
                                                ),
                                        )
                                    }
                                    Text(
                                        text = uiState.matchStatusText.ifBlank { "共 ${pl.songs.size} 首歌曲准备就绪" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (uiState.isMatching) {
                                    Button(
                                        onClick = { store.stopMatching() },
                                        shape = RoundedCornerShape(20.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = palette.danger, contentColor = palette.onAccent),
                                        modifier = Modifier.weight(1f).height(42.dp),
                                    ) {
                                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text(tr("暂停匹配", "Stop"), maxLines = 1, softWrap = false)
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .pressableScale()
                                            .clip(RoundedCornerShape(21.dp))
                                            .background(palette.bgElevated)
                                            .border(0.8.dp, palette.glassBorder, RoundedCornerShape(21.dp))
                                            .clickable(enabled = checkedTracks.isNotEmpty()) {
                                                if (checkedTracks.isNotEmpty()) {
                                                    onPlayTrack(checkedTracks.first(), checkedTracks)
                                                }
                                            }
                                            .padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        Icon(
                                            Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = if (checkedTracks.isNotEmpty()) palette.textPrimary else palette.textMuted,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = tr("试听全部", "Play All"),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (checkedTracks.isNotEmpty()) palette.textPrimary else palette.textMuted,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }

                                val savedToastMsg = tr(
                                    "已存为本地歌单「${pl.name}」（${checkedTracks.size} 首）",
                                    "Saved local playlist \"${pl.name}\" (${checkedTracks.size} tracks)",
                                )
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .pressableScale()
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(if (checkedTracks.isNotEmpty()) palette.accentSoft else palette.bgElevated)
                                        .border(
                                            0.8.dp,
                                            if (checkedTracks.isNotEmpty()) palette.accent.copy(alpha = 0.5f) else palette.divider,
                                            RoundedCornerShape(20.dp),
                                        )
                                        .clickable(enabled = checkedTracks.isNotEmpty()) {
                                            onSaveTracksAsPlaylist(
                                                pl.name,
                                                "Imported from ${pl.platform.label}",
                                                checkedTracks,
                                            )
                                            Toast.makeText(context, savedToastMsg, Toast.LENGTH_LONG).show()
                                        }
                                        .padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.PlaylistAdd,
                                        contentDescription = null,
                                        tint = if (checkedTracks.isNotEmpty()) palette.accent else palette.textMuted,
                                        modifier = Modifier.size(17.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = tr("存为歌单 (${checkedTracks.size})", "Save (${checkedTracks.size})"),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (checkedTracks.isNotEmpty()) palette.textPrimary else palette.textMuted,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }

                            // Top-pinned Continue Match CTA (no need to scroll to the bottom of 200+ tracks!)
                            val remainingCount = (pl.songs.size - uiState.matchedItems.size).coerceAtLeast(0)
                            if (!uiState.isMatching && remainingCount > 0) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(42.dp)
                                        .pressableScale()
                                        .clip(RoundedCornerShape(21.dp))
                                        .background(palette.accentFill)
                                        .clickable { store.continueNextBatch(300) }
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = palette.onAccentFill,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = tr(
                                            "继续匹配剩余 $remainingCount 首（已完成 ${uiState.matchedItems.size} / ${pl.songs.size}）",
                                            "Continue Matching $remainingCount Left (${uiState.matchedItems.size} / ${pl.songs.size})",
                                        ),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = palette.onAccentFill,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Airy Borderless Matched Tracks List matching Stitch `playlist_match_v1`
            if (uiState.matchedItems.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = tr("已匹配音源", "Matched Audio Sources"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary,
                        )
                        Text(
                            text = if (isDeepSeekConfigured) {
                                tr("AI 智能优选 · 已去重", "AI Picked · Deduplicated")
                            } else {
                                tr("智能优选 · 已去重", "Smart Picked · Deduplicated")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                        )
                    }
                }

                itemsIndexed(uiState.matchedItems, key = { idx, item -> "pm_${idx}_${item.source.title}" }) { idx, item ->
                    val chosen = item.selectedTrack
                    val isCurrent = chosen != null && playbackState.currentTrack?.uniqueKey == chosen.uniqueKey
                    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = chosen != null) {
                                    val playable = uiState.matchedItems.mapNotNull { it.selectedTrack }
                                    if (chosen != null) onPlayTrack(chosen, playable)
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Circular tactile checkmark toggle (matching Stitch)
                            val checked = item.isChecked && chosen != null
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(if (checked) palette.accent else Color.Transparent)
                                    .border(
                                        width = if (checked) 0.dp else 1.4.dp,
                                        color = if (checked) Color.Transparent else palette.textMuted.copy(alpha = 0.55f),
                                        shape = CircleShape,
                                    )
                                    .clickable(enabled = chosen != null) {
                                        store.toggleItemChecked(idx)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (checked) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = palette.onAccent,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }

                            Spacer(Modifier.width(12.dp))

                            CoverArtwork(
                                url = chosen?.coverUrl.orEmpty(),
                                cornerRadius = 12.dp,
                                modifier = Modifier.size(52.dp),
                            )

                            Spacer(Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = item.source.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (isCurrent) palette.accent else palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (item.aiConfidence > 0) {
                                        QualityBadge(
                                            label = if (item.usedAi) "AI ${item.aiConfidence}%" else "${item.aiConfidence}%",
                                            highlighted = item.aiConfidence >= 80,
                                        )
                                    }
                                    chosen?.qualityTags?.firstOrNull()?.let { tag ->
                                        QualityBadge(label = tag, highlighted = tag == "Hi-Res")
                                    }
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = if (chosen != null) {
                                        "${item.source.artist.ifBlank { chosen.artist }} · ${Formatters.formatDurationSec(chosen.durationSec)}"
                                    } else {
                                        "B 站暂未找到合适音源"
                                    },
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (item.aiReason.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = item.aiReason,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            if (item.candidates.size > 1) {
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(palette.bgElevated)
                                        .border(0.8.dp, palette.glassBorder, RoundedCornerShape(14.dp))
                                        .clickable { candidatePickerIndex = idx }
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = tr("换源", "Swap"),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                        if (idx < uiState.matchedItems.lastIndex) {
                            HorizontalDivider(
                                color = palette.divider.copy(alpha = 0.5f),
                                thickness = 0.6.dp,
                                modifier = Modifier.padding(start = 36.dp),
                            )
                        }
                    }
                }
            }
        }

        // ============================================================
        // MODE 2: 精确匹配 (Single-Track Precision Source Finder)
        // ============================================================
        if (uiState.activeMode == PlaylistTabMode.EXACT_MATCH) {
            item {
                FrostedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    shape = RoundedCornerShape(24.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = tr("单曲精确锁源", "Single-Track Precision Match"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary,
                        )

                        MinimalGlassInput(
                            value = uiState.exactTitle,
                            onValueChange = { store.setExactTitle(it) },
                            placeholder = tr("输入歌曲名称（例如：晴天 / 夜曲 / 群青）", "Enter song title (e.g., Nocturne / Yoru ni Kakeru)"),
                            imeAction = ImeAction.Next,
                        )

                        MinimalGlassInput(
                            value = uiState.exactArtist,
                            onValueChange = { store.setExactArtist(it) },
                            placeholder = tr("原唱歌手（选填，例如：周杰伦 / YOASOBI）", "Artist (optional, e.g., Jay Chou / YOASOBI)"),
                            imeAction = ImeAction.Search,
                            onImeDone = {
                                keyboard?.hide()
                                store.runExactSingleMatch()
                            },
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = tr("版本偏好", "Preferred Version"),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textSecondary,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ExactVersionPref.entries.forEach { pref ->
                                    val selected = pref == uiState.exactPref
                                    val isOfficialLabel = pref == ExactVersionPref.SONY_MUSIC_CHINA || pref == ExactVersionPref.UNIVERSAL_MUSIC_CHINA
                                    Box(
                                        modifier = Modifier
                                            .pressableScale()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(
                                                when {
                                                    selected -> palette.accent
                                                    isOfficialLabel -> palette.accentSoft
                                                    else -> palette.bgElevated
                                                }
                                            )
                                            .border(
                                                0.8.dp,
                                                when {
                                                    selected -> palette.accent
                                                    isOfficialLabel -> palette.accent.copy(alpha = 0.35f)
                                                    else -> palette.divider
                                                },
                                                RoundedCornerShape(16.dp),
                                            )
                                            .clickable { store.setExactPref(pref) }
                                            .padding(horizontal = 13.dp, vertical = 7.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            if (isOfficialLabel) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Verified,
                                                    contentDescription = null,
                                                    tint = if (selected) palette.onAccent else palette.accent,
                                                    modifier = Modifier.size(13.dp),
                                                )
                                            }
                                            Text(
                                                text = pref.localizedLabel(),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = if (selected || isOfficialLabel) FontWeight.Bold else FontWeight.Medium,
                                                    fontSize = 12.sp,
                                                ),
                                                color = when {
                                                    selected -> palette.onAccent
                                                    isOfficialLabel -> palette.accent
                                                    else -> palette.textSecondary
                                                },
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (!uiState.exactError.isNullOrBlank()) {
                            Text(
                                text = uiState.exactError.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.danger,
                            )
                        }

                        Button(
                            onClick = {
                                keyboard?.hide()
                                store.runExactSingleMatch()
                            },
                            enabled = !uiState.isExactSearching,
                            shape = RoundedCornerShape(22.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill),
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                        ) {
                            if (uiState.isExactSearching) {
                                SpinningRefreshArrow(spinning = true, iconSize = 19.dp, tint = palette.onAccent)
                                Spacer(Modifier.width(8.dp))
                                Text(tr("AI 正在严格比对版本与音质…", "AI verifying version & audio quality…"), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            } else {
                                Icon(com.bilipure.music.ui.components.DeepSeekIcons.Whale, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(tr("AI 精确锁定最佳音源", "Lock Best Audio Source"), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }

            // AI Best Match Showcase Card
            uiState.exactResult?.let { res ->
                val locked = res.selectedTrack
                if (locked != null) {
                    val isFav = locked.uniqueKey in favoriteKeys
                    item {
                        FrostedCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            shape = RoundedCornerShape(24.dp),
                            borderColor = palette.accent.copy(alpha = 0.42f),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(com.bilipure.music.ui.components.DeepSeekIcons.Whale, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = tr("AI 锁定最佳音源", "AI Best Match"),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = palette.accent,
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        QualityBadge(
                                            label = if (res.usedAi) tr("AI ${res.confidence}% 命中", "AI ${res.confidence}%") else tr("匹配 ${res.confidence}%", "${res.confidence}%"),
                                            highlighted = true,
                                        )
                                        QualityBadge(label = res.pref.localizedLabel())
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CoverArtwork(
                                        url = locked.coverUrl,
                                        cornerRadius = 16.dp,
                                        modifier = Modifier.size(76.dp),
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = locked.effectiveTitle(cleanTitleEnabled),
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp),
                                            color = palette.textPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${locked.artist} · ${Formatters.formatDurationSec(locked.durationSec)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = palette.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val isSonyVerified = locked.artistMid == 486906719L || locked.artist.contains("索尼音乐中国")
                                        val isUniversalVerified = locked.artistMid == 669334488L || locked.artist.contains("环球音乐中国")
                                        if (isSonyVerified || isUniversalVerified || locked.qualityTags.isNotEmpty()) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                if (isSonyVerified) {
                                                    QualityBadge(label = tr("索尼音乐官方库", "Sony Music Official"), highlighted = true)
                                                } else if (isUniversalVerified) {
                                                    QualityBadge(label = tr("环球音乐官方库", "Universal Music Official"), highlighted = true)
                                                }
                                                locked.qualityTags.take(2).forEach { tag ->
                                                    QualityBadge(label = tag, highlighted = tag == "Hi-Res")
                                                }
                                            }
                                        }
                                    }
                                }

                                // AI Verdict Strip
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(palette.bgCanvas.copy(alpha = 0.55f))
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                ) {
                                    Text(
                                        text = "判定：${res.verdict}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.textSecondary,
                                    )
                                }

                                // Action Row: 立即播放 / 收藏 / 加歌单 — compact custom pills with ZERO clipping!
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    // Primary: 立即播放
                                    Row(
                                        modifier = Modifier
                                            .weight(1.25f)
                                            .height(42.dp)
                                            .pressableScale()
                                            .clip(RoundedCornerShape(21.dp))
                                            .background(palette.accent)
                                            .clickable { onPlayTrack(locked, res.candidates) }
                                            .padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = palette.onAccent,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            text = tr("立即播放", "Play"),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                            ),
                                            color = palette.onAccent,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }

                                    Row(
                                        modifier = Modifier
                                            .weight(0.9f)
                                            .height(42.dp)
                                            .pressableScale()
                                            .clip(RoundedCornerShape(21.dp))
                                            .background(palette.bgElevated)
                                            .border(0.9.dp, palette.glassBorder, RoundedCornerShape(21.dp))
                                            .clickable { onToggleFavorite(locked) }
                                            .padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        BiliLikeBurstIcon(
                                            liked = isFav,
                                            activeIcon = Icons.Rounded.Favorite,
                                            inactiveIcon = Icons.Rounded.FavoriteBorder,
                                            activeTint = palette.danger,
                                            inactiveTint = palette.textPrimary,
                                            contentDescription = null,
                                            iconSize = 16.dp,
                                            itemKey = locked.uniqueKey,
                                            tiltDegrees = -14f,
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (isFav) tr("已收藏", "Liked") else tr("收藏", "Like"),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp,
                                            ),
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }

                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .pressableScale()
                                            .clip(RoundedCornerShape(21.dp))
                                            .background(palette.bgElevated)
                                            .border(0.9.dp, palette.glassBorder, RoundedCornerShape(21.dp))
                                            .clickable { onAddToPlaylist(locked) }
                                            .padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(17.dp),
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            text = tr("加歌单", "Add"),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp,
                                            ),
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Alternative Candidates Comparison List
                    if (res.candidates.size > 1) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = tr("其他候选音源对比", "Alternative Sources"),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = tr("共 ${res.candidates.size} 个版本", "${res.candidates.size} versions"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textMuted,
                                )
                            }
                        }

                        itemsIndexed(res.candidates, key = { i, t -> "ex_${i}_${t.uniqueKey}" }) { idx, cand ->
                            val isSelected = idx == res.selectedIndex
                            val isCurrent = playbackState.currentTrack?.uniqueKey == cand.uniqueKey
                            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onPlayTrack(cand, res.candidates) }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CoverArtwork(
                                        url = cand.coverUrl,
                                        cornerRadius = 11.dp,
                                        modifier = Modifier.size(48.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cand.effectiveTitle(cleanTitleEnabled),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (isCurrent || isSelected) palette.accent else palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "${cand.artist} · ${Formatters.formatDurationSec(cand.durationSec)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (isSelected) palette.accentSoft else palette.glassSurface)
                                            .border(
                                                0.8.dp,
                                                if (isSelected) palette.accent.copy(alpha = 0.6f) else palette.glassBorder,
                                                RoundedCornerShape(14.dp),
                                            )
                                            .clickable { store.selectExactCandidate(idx) }
                                            .padding(horizontal = 11.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = if (isSelected) tr("已锁定", "Locked") else tr("选用", "Use"),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (isSelected) palette.accent else palette.textSecondary,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                                if (idx < res.candidates.lastIndex) {
                                    HorizontalDivider(
                                        color = palette.divider.copy(alpha = 0.5f),
                                        thickness = 0.6.dp,
                                        modifier = Modifier.padding(start = 60.dp),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    item {
                        FrostedCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            shape = RoundedCornerShape(20.dp),
                        ) {
                            Text(
                                text = res.verdict,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                                modifier = Modifier.padding(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    // Candidate Picker Sheet for Mode 1 (歌单匹配 -> 换源)
    candidatePickerIndex?.let { idx ->
        val item = uiState.matchedItems.getOrNull(idx)
        if (item != null) {
            BiliCandidatePickerSheet(
                songTitle = "${item.source.title}${if (item.source.artist.isNotBlank()) " - ${item.source.artist}" else ""}",
                candidates = item.candidates,
                selectedIndex = item.selectedIndex,
                cleanTitleEnabled = cleanTitleEnabled,
                onDismiss = { candidatePickerIndex = null },
                onPreview = { track -> onPlayTrack(track, item.candidates) },
                onSelect = { newIdx ->
                    store.selectItemCandidate(idx, newIdx)
                    candidatePickerIndex = null
                },
            )
        }
    }

    // QR Code Login & Multi-Playlist Sync Sheet (NetEase / QQ Music / KuGou)
    qrSyncPlatform?.let { plat ->
        ExternalAccountSyncSheet(
            platform = plat,
            authService = authService,
            onStartMultiSync = { selectedPlaylists, session ->
                store.syncMultipleRemotePlaylists(selectedPlaylists, session)
            },
            onDismiss = { qrSyncPlatform = null },
        )
    }
}

@Composable
private fun MinimalGlassInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    imeAction: ImeAction = ImeAction.Done,
    onImeDone: (() -> Unit)? = null,
) {
    val palette = LocalBiliPurePalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(palette.bgCanvas.copy(alpha = 0.65f))
            .border(0.8.dp, palette.divider, RoundedCornerShape(15.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
            cursorBrush = SolidColor(palette.accent),
            keyboardOptions = KeyboardOptions(imeAction = imeAction),
            keyboardActions = KeyboardActions(
                onSearch = { onImeDone?.invoke() },
                onDone = { onImeDone?.invoke() },
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BiliCandidatePickerSheet(
    songTitle: String,
    candidates: List<Track>,
    selectedIndex: Int,
    cleanTitleEnabled: Boolean,
    onDismiss: () -> Unit,
    onPreview: (Track) -> Unit,
    onSelect: (Int) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.bgSurface,
        contentColor = palette.textPrimary,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(tr("切换 B 站候选音源", "Switch Bilibili Audio Source"), style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
            Text(songTitle, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier.heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(candidates, key = { i, t -> "cand_${i}_${t.uniqueKey}" }) { idx, track ->
                    val isSelected = idx == selectedIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isSelected) palette.accentSoft else palette.bgElevated.copy(alpha = 0.65f))
                            .border(
                                if (isSelected) 1.2.dp else 0.6.dp,
                                if (isSelected) palette.accent else palette.divider,
                                RoundedCornerShape(14.dp),
                            )
                            .clickable { onSelect(idx) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverArtwork(url = track.coverUrl, cornerRadius = 9.dp, modifier = Modifier.size(46.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.effectiveTitle(cleanTitleEnabled),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isSelected) palette.accent else palette.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${track.artist} · ${Formatters.formatDurationSec(track.durationSec)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                            )
                        }
                        IconButton(onClick = { onPreview(track) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "试听", tint = palette.accent)
                        }
                        if (isSelected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
