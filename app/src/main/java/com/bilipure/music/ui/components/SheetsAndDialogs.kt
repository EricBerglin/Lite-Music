package com.bilipure.music.ui.components

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.ai.DeepSeekClient
import com.bilipure.music.core.network.BiliPassportService
import com.bilipure.music.core.network.QrLoginSession
import com.bilipure.music.core.network.QrPollResult
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.core.util.QrCodeGenerator
import com.bilipure.music.domain.model.AudioQuality
import com.bilipure.music.domain.model.DeepSeekModel
import com.bilipure.music.domain.model.EqPreset
import com.bilipure.music.domain.model.EqualizerBandState
import com.bilipure.music.domain.model.Playlist
import com.bilipure.music.domain.model.Track
import com.bilipure.music.player.LocalAudioFormat
import com.bilipure.music.ui.theme.AppThemeFamily
import com.bilipure.music.ui.theme.AppThemeId
import com.bilipure.music.ui.theme.comicHardShadow
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.localizedLabel
import com.bilipure.music.ui.theme.localizedName
import com.bilipure.music.ui.theme.localizedSubtitle
import com.bilipure.music.ui.theme.paletteFor
import com.bilipure.music.ui.theme.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackActionSheet(
    track: Track,
    cleanTitleEnabled: Boolean,
    isFavorite: Boolean,
    isCached: Boolean,
    downloadProgress: Float?,
    sleepTimerRemainingSec: Int = 0,
    sakuraEnabled: Boolean? = null,
    onToggleSakura: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onInspectPages: () -> Unit,
    onOpenComments: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onDownloadOrDelete: () -> Unit,
    onDownloadToPhone: (() -> Unit)? = null,
    onStartRoam: () -> Unit,
    onOpenArtist: () -> Unit,
    extraRemoveLabel: String? = null,
    onExtraRemove: (() -> Unit)? = null,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val shareTitle = tr("分享歌曲", "Share Track")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.bgSurface,
        contentColor = palette.textPrimary,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoverArtwork(url = track.coverUrl, cornerRadius = 12.dp, modifier = Modifier.size(54.dp))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.effectiveTitle(cleanTitleEnabled),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${track.artist} · ${track.bvid}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        maxLines = 1,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = palette.divider)

            if (sakuraEnabled != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        tr("樱花飘落特效", "Falling Sakura"),
                        modifier = Modifier.weight(1f),
                        color = palette.textPrimary,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Switch(checked = sakuraEnabled, onCheckedChange = onToggleSakura)
                }
                HorizontalDivider(color = palette.divider)
            }

            // Player shortcuts
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 1. 收藏 (Collect to playlist)
                SheetQuickActionTile(
                    label = tr("收藏", "Save"),
                    icon = PlayerQuickIcon.Collect,
                    tint = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onAddToPlaylist()
                    },
                )

                // 2. 下载 (Download to phone Music/LiteMusic with format & quality picker — replaces old manual Cache icon!)
                SheetQuickActionTile(
                    label = tr("下载", "Download"),
                    icon = PlayerQuickIcon.Cache,
                    tint = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        if (onDownloadToPhone != null) {
                            onDownloadToPhone()
                        } else {
                            onDownloadOrDelete()
                        }
                    },
                )

                // 3. 分享 (Share)
                SheetQuickActionTile(
                    label = tr("分享", "Share"),
                    icon = PlayerQuickIcon.Share,
                    tint = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val shareText = "${track.effectiveTitle(cleanTitleEnabled)} - ${track.artist}\nhttps://www.bilibili.com/video/${track.bvid}"
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(send, shareTitle))
                        onDismiss()
                    },
                )

                // 4. 横屏 / 竖屏 (Landscape toggle)
                SheetQuickActionTile(
                    label = if (isLandscape) tr("竖屏", "Portrait") else tr("横屏", "Landscape"),
                    icon = if (isLandscape) PlayerQuickIcon.Portrait else PlayerQuickIcon.Landscape,
                    tint = if (isLandscape) palette.accent else palette.textPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val act = context.findHostActivity()
                        if (act != null) {
                            act.requestedOrientation = if (isLandscape) {
                                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            }
                        }
                        onDismiss()
                    },
                )
            }

            HorizontalDivider(color = palette.divider)
            Spacer(Modifier.height(6.dp))

            SheetActionItem(Icons.AutoMirrored.Rounded.QueueMusic, tr("下一首播放", "Play Next")) {
                onPlayNext(); onDismiss()
            }
            SheetActionItem(
                if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                if (isFavorite) tr("取消喜欢", "Remove from Favorites") else tr("添加到我喜欢", "Add to Favorites"),
                tint = if (isFavorite) palette.danger else palette.textPrimary,
            ) {
                onToggleFavorite(); onDismiss()
            }
            SheetActionItem(Icons.Rounded.FormatListNumbered, tr("查看多 P 分集 / 选集播放", "View Multi-Part Episodes")) {
                onDismiss(); onInspectPages()
            }
            SheetActionItem(Icons.Rounded.ChatBubbleOutline, tr("查看 B 站视频评论", "View Bilibili Comments")) {
                onDismiss(); onOpenComments()
            }
            SheetActionItem(
                icon = Icons.Rounded.Bedtime,
                label = if (sleepTimerRemainingSec > 0) {
                    tr("睡眠定时（剩余 ${Formatters.formatDurationSec(sleepTimerRemainingSec)}）", "Sleep Timer (${Formatters.formatDurationSec(sleepTimerRemainingSec)} left)")
                } else {
                    tr("睡眠定时", "Sleep Timer")
                },
                tint = if (sleepTimerRemainingSec > 0) palette.accent else palette.textPrimary,
            ) {
                onDismiss(); onOpenSleepTimer()
            }
            SheetActionItem(Icons.Rounded.Radio, tr("以此歌曲开启漫游电台", "Start Roam Radio from Track")) {
                onStartRoam(); onDismiss()
            }
            if (track.artistMid > 0L) {
                SheetActionItem(Icons.Rounded.Person, tr("查看 UP 主：${track.artist}", "View Creator: ${track.artist}")) {
                    onDismiss(); onOpenArtist()
                }
            }
            val copiedMsg = tr("已复制 ${track.bvid}", "Copied ${track.bvid}")
            SheetActionItem(Icons.Rounded.ContentCopy, tr("复制 BV 号 (${track.bvid})", "Copy BV ID (${track.bvid})")) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("bvid", track.bvid))
                Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                onDismiss()
            }
            if (extraRemoveLabel != null && onExtraRemove != null) {
                SheetActionItem(Icons.Rounded.DeleteOutline, extraRemoveLabel, tint = palette.danger) {
                    onExtraRemove(); onDismiss()
                }
            }
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

/**
 * Format + Quality picker sheet for downloading audio directly to the phone's
 * public `Music/LiteMusic/` folder (separate from in-app audio cache).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadToPhoneSheet(
    track: Track,
    cleanTitleEnabled: Boolean,
    defaultQuality: AudioQuality,
    onDismiss: () -> Unit,
    onStartDownload: (quality: AudioQuality, format: LocalAudioFormat) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    var selectedQuality by remember(track.uniqueKey) {
        mutableStateOf(if (defaultQuality == AudioQuality.AUTO) AudioQuality.HIGH_192K else defaultQuality)
    }
    var selectedFormat by remember(track.uniqueKey) { mutableStateOf(LocalAudioFormat.M4A) }

    val qualityOptions = listOf(
        AudioQuality.HI_RES,
        AudioQuality.HIGH_192K,
        AudioQuality.DOLBY,
        AudioQuality.STANDARD_132K,
        AudioQuality.LOW_64K,
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.bgSurface,
        contentColor = palette.textPrimary,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoverArtwork(url = track.coverUrl, cornerRadius = 12.dp, modifier = Modifier.size(48.dp))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("下载到本地手机", "Download to Phone"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "${track.effectiveTitle(cleanTitleEnabled)} · ${track.artist}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Destination badge
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.bgElevated)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = tr(
                        "保存路径：手机存储 / Music / MikuMiku（独立于应用内缓存）",
                        "Saves to: Phone Storage / Music / MikuMiku (separate from app cache)",
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                )
            }

            // 1. Quality Selector
            Text(
                text = tr("选择下载音质", "Audio Quality"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                qualityOptions.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowItems.forEach { q ->
                            val selected = selectedQuality == q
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
                                    .clickable { selectedQuality = q }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = q.localizedLabel(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) palette.accent else palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            // 2. File Format Selector
            Text(
                text = tr("选择文件格式", "File Format"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LocalAudioFormat.entries.forEach { fmt ->
                    val selected = selectedFormat == fmt
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) palette.accentSoft else palette.bgElevated)
                            .border(
                                width = if (selected) 1.dp else 0.8.dp,
                                color = if (selected) palette.accent else palette.divider,
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable {
                                selectedFormat = fmt
                                if (fmt == LocalAudioFormat.FLAC) {
                                    selectedQuality = AudioQuality.HI_RES
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ".${fmt.ext} (${fmt.label})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) palette.accent else palette.textPrimary,
                            )
                            Text(
                                text = fmt.desc,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
            Button(
                onClick = {
                    onDismiss()
                    onStartDownload(selectedQuality, selectedFormat)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accentFill,
                    contentColor = palette.onAccentFill,
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(46.dp),
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = tr(
                        "开始下载到手机 (${selectedFormat.label} · ${selectedQuality.localizedLabel()})",
                        "Download (${selectedFormat.label} · ${selectedQuality.localizedLabel()})",
                    ),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun SheetQuickActionTile(
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    icon: PlayerQuickIcon,
) {
    val outline = remember(icon) { PathParser().parsePathString(icon.outline).toPath() }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Canvas(modifier = Modifier.size(27.dp)) {
            scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
                drawPath(
                    path = outline,
                    color = tint,
                    style = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Normal,
            ),
            color = tint,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private enum class PlayerQuickIcon(val outline: String) {
    Collect(
        "M6 20V5.5A1.5 1.5 0 0 1 7.5 4H16.5A1.5 1.5 0 0 1 18 5.5V20L12 16.3Z " +
            "M9.5 10H14.5 M12 7.5V12.5",
    ),
    Cache(
        "M12 3.5V14 M8 10L12 14L16 10 " +
            "M4 14.5V17.5A2 2 0 0 0 6 19.5H18A2 2 0 0 0 20 17.5V14.5",
    ),
    Cached(
        "M8 10L10.7 12.7L16.5 6.9 " +
            "M4 14.5V17.5A2 2 0 0 0 6 19.5H18A2 2 0 0 0 20 17.5V14.5",
    ),
    Share(
        "M8.4 10.7L15.6 6.8 M8.4 13.3L15.6 17.2 " +
            "M9 12A2.5 2.5 0 1 1 4 12A2.5 2.5 0 1 1 9 12Z " +
            "M20.5 5.5A2.5 2.5 0 1 1 15.5 5.5A2.5 2.5 0 1 1 20.5 5.5Z " +
            "M20.5 18.5A2.5 2.5 0 1 1 15.5 18.5A2.5 2.5 0 1 1 20.5 18.5Z",
    ),
    Landscape(
        "M4.5 6H19.5A1.5 1.5 0 0 1 21 7.5V16.5A1.5 1.5 0 0 1 19.5 18H4.5" +
            "A1.5 1.5 0 0 1 3 16.5V7.5A1.5 1.5 0 0 1 4.5 6Z M17.5 10.5V13.5",
    ),
    Portrait(
        "M7.5 3H16.5A1.5 1.5 0 0 1 18 4.5V19.5A1.5 1.5 0 0 1 16.5 21H7.5" +
            "A1.5 1.5 0 0 1 6 19.5V4.5A1.5 1.5 0 0 1 7.5 3Z M10.5 17.5H13.5",
    ),
}

@Composable
private fun SheetActionItem(
    icon: ImageVector,
    label: String,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val fg = tint ?: palette.textPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = fg)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistPickerSheet(
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (Playlist) -> Unit,
    onCreatePlaylist: (String) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    var showCreate by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.bgSurface,
        contentColor = palette.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("收藏到歌单", "Add to Playlist"), style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                TextButton(onClick = { showCreate = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.accent)
                    Spacer(Modifier.width(4.dp))
                    Text(tr("新建歌单", "New"), color = palette.accent)
                }
            }
            Spacer(Modifier.height(8.dp))
            if (playlists.isEmpty()) {
                Text(
                    text = tr("还没有本地歌单，点击右上角「新建歌单」吧", "No local playlists yet. Tap New above to create one."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(playlists, key = { it.id }) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSelectPlaylist(pl)
                                    onDismiss()
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CoverArtwork(url = pl.coverUrl, cornerRadius = 10.dp, modifier = Modifier.size(46.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pl.name, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Text(tr("${pl.trackCount} 首歌曲", "${pl.trackCount} tracks"), style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                            }
                        }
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
}

@Composable
fun CreatePlaylistDialog(
    initialName: String = "",
    title: String = "",
    confirmLabel: String = "",
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    var name by remember { mutableStateOf(initialName) }
    val resolvedTitle = title.ifBlank { tr("新建本地歌单", "New Local Playlist") }
    val resolvedConfirm = confirmLabel.ifBlank { tr("创建", "Create") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgSurface,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textPrimary,
        title = { Text(resolvedTitle, style = MaterialTheme.typography.titleLarge) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text(tr("例如：深夜写作业 / 日系 ACG 精选", "e.g., Late Night Focus / J-Pop Favorites")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onCreate(name.trim()) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill),
            ) {
                Text(resolvedConfirm)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("取消", "Cancel"), color = palette.textSecondary)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiPagePickerSheet(
    title: String,
    tracks: List<Track>,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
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
            Text(
                text = tr("分集选曲 (${tracks.size}P)", "Episodes (${tracks.size}P)"),
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.dp))
            if (isLoading) {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    WhiteCardRefreshLoader(badgeSize = 40.dp, iconSize = 22.dp, tint = palette.accent)
                }
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                    items(tracks, key = { it.uniqueKey }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onPlayTrack(item, tracks)
                                    onDismiss()
                                }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            QualityBadge(label = "P${item.pageIndex}", highlighted = true)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = item.pageTitle.ifBlank { item.cleanTitle.ifBlank { item.title } },
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = Formatters.formatDurationSec(item.durationSec),
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheet(
    remainingSec: Int,
    onDismiss: () -> Unit,
    onSelectMinutes: (Int) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val options = listOf(
        0 to tr("关闭定时", "Turn Off"),
        15 to tr("15 分钟后", "15 minutes"),
        30 to tr("30 分钟后", "30 minutes"),
        45 to tr("45 分钟后", "45 minutes"),
        60 to tr("60 分钟后", "60 minutes"),
        90 to tr("90 分钟后", "90 minutes"),
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.bgSurface,
        contentColor = palette.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = palette.accent)
                Spacer(Modifier.width(10.dp))
                Text(tr("睡眠定时", "Sleep Timer"), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.weight(1f))
                if (remainingSec > 0) {
                    Text(
                        text = tr("剩余 ${Formatters.formatDurationSec(remainingSec)}", "${Formatters.formatDurationSec(remainingSec)} left"),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            options.forEach { (mins, label) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onSelectMinutes(mins)
                            onDismiss()
                        }
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(label, style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                    if (mins == 0 && remainingSec == 0) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerSheet(
    enabled: Boolean,
    activePreset: EqPreset,
    bands: List<EqualizerBandState>,
    loudnessNormEnabled: Boolean = false,
    crossfadeSeconds: Int = 0,
    onDismiss: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onBandChange: (Int, Int) -> Unit,
    onToggleLoudnessNorm: (Boolean) -> Unit = {},
    onSelectCrossfadeSeconds: (Int) -> Unit = {},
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
                .padding(bottom = 30.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = palette.accent)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(tr("硬件均衡器 EQ", "Hardware Equalizer (EQ)"), style = MaterialTheme.typography.titleLarge)
                        Text(tr("实时声学调校 · 播放时即时生效", "Real-time acoustic tuning during playback"), style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    }
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.onAccent,
                        checkedTrackColor = palette.accent,
                    ),
                )
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EqPreset.entries.forEach { preset ->
                    val selected = preset == activePreset
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) palette.accent else palette.bgElevated)
                            .clickable {
                                if (!enabled) onToggleEnabled(true)
                                onSelectPreset(preset)
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = preset.localizedLabel(),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (selected) palette.onAccent else palette.textPrimary,
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            val effectiveBands = bands.ifEmpty {
                listOf(
                    EqualizerBandState(0, 60, "60Hz", 0, -1500, 1500),
                    EqualizerBandState(1, 230, "230Hz", 0, -1500, 1500),
                    EqualizerBandState(2, 910, "910Hz", 0, -1500, 1500),
                    EqualizerBandState(3, 3600, "3.6kHz", 0, -1500, 1500),
                    EqualizerBandState(4, 14000, "14kHz", 0, -1500, 1500),
                )
            }
            effectiveBands.forEach { band ->
                val db = band.levelMb / 100f
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = band.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                        modifier = Modifier.width(52.dp),
                    )
                    Slider(
                        value = band.levelMb.toFloat(),
                        onValueChange = { newVal ->
                            if (!enabled) onToggleEnabled(true)
                            onBandChange(band.bandIndex, newVal.toInt())
                        },
                        valueRange = band.minMb.toFloat()..band.maxMb.toFloat(),
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = palette.accent,
                            activeTrackColor = palette.accent,
                            inactiveTrackColor = palette.divider,
                        ),
                    )
                    Text(
                        text = String.format("%+.1fdB", db),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (enabled) palette.accent else palette.textMuted,
                        modifier = Modifier.width(56.dp),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.bgElevated)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = tr("自动响度均衡与防削波", "Adaptive Loudness & Limiter"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textPrimary,
                    )
                    Text(
                        text = tr("减少不同歌曲音量突变 · 关闭时直出原音轨", "Balances track loudness · Off = bit-exact passthrough"),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
                Switch(
                    checked = loudnessNormEnabled,
                    onCheckedChange = onToggleLoudnessNorm,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.onAccent,
                        checkedTrackColor = palette.accent,
                    ),
                )
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = tr("切歌平滑淡入过渡", "Smooth Track Fade-In"),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = palette.textSecondary,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0, 1, 2, 3, 5, 8).forEach { sec ->
                    val selected = sec == crossfadeSeconds
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) palette.accent else palette.bgElevated)
                            .clickable { onSelectCrossfadeSeconds(sec) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = if (sec == 0) tr("关闭", "Off") else "${sec}s",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (selected) palette.onAccent else palette.textPrimary,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeSwitcherSheet(
    currentTheme: AppThemeId,
    onDismiss: () -> Unit,
    onSelectTheme: (AppThemeId) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.bgSurface,
        contentColor = palette.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 30.dp),
        ) {
            Text(tr("视觉主题切换", "Theme Switcher"), style = MaterialTheme.typography.titleLarge)
            Text(
                tr("每套主题均内置浅色 / 深色双模式，可在「我的」页右上角一键切换", "Each theme includes Light & Dark modes — switch anytime from Mine"),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
            Spacer(Modifier.height(16.dp))

            AppThemeFamily.entries.forEach { family ->
                val lightP = paletteFor(family.lightTheme)
                val darkP = paletteFor(family.darkTheme)
                val activeP = if (currentTheme.isDark) darkP else lightP
                val selected = family.contains(currentTheme)
                val isComicFamily = family == AppThemeFamily.COMIC_CARD
                val rowShape = if (palette.isComicCard) RoundedCornerShape(3.dp) else RoundedCornerShape(16.dp)
                val swatchShape = if (isComicFamily) RoundedCornerShape(4.dp) else CircleShape
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .comicHardShadow(palette, offsetX = 3.dp, offsetY = 3.dp, cornerRadius = 3.dp)
                        .clip(rowShape)
                        .background(if (selected) palette.accentSoft else palette.bgElevated)
                        .border(
                            width = if (palette.isComicCard) 2.dp else if (selected) 1.4.dp else 0.7.dp,
                            color = if (palette.isComicCard) palette.comicBorder else if (selected) palette.accent else palette.divider,
                            shape = rowShape,
                        )
                        .clickable {
                            onSelectTheme(family.resolveForMode(currentTheme.isDark))
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Split Light / Dark dual-mode visual swatch pill (square ink-framed for Comic Card!)
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(swatchShape)
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to lightP.bgCanvas,
                                    0.49f to lightP.bgCanvas,
                                    0.51f to darkP.bgCanvas,
                                    1.0f to darkP.bgSurface,
                                )
                            )
                            .border(2.dp, if (isComicFamily) lightP.comicBorder else activeP.accent, swatchShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(15.dp)
                                .clip(if (isComicFamily) RoundedCornerShape(2.dp) else CircleShape)
                                .background(Brush.linearGradient(listOf(lightP.accent, darkP.accent)))
                                .border(1.2.dp, Color.White.copy(alpha = 0.85f), if (isComicFamily) RoundedCornerShape(2.dp) else CircleShape),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = family.localizedName(),
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) palette.accent.copy(alpha = 0.16f) else palette.bgSurface)
                                    .border(0.6.dp, palette.glassBorder, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 1.5.dp),
                            ) {
                                Text(
                                    text = if (selected) {
                                        if (currentTheme.isDark) tr("当前深色", "Dark") else tr("当前浅色", "Light")
                                    } else {
                                        tr("浅 / 深", "Light / Dark")
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = if (selected) palette.roseChipText else palette.textMuted,
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = family.localizedSubtitle(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                    if (selected) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent)
                    }
                }
            }
        }
    }
}

@Composable
fun QrLoginDialog(
    passportService: BiliPassportService,
    onDismiss: () -> Unit,
    onLoginSuccess: (openedConfirmation: Boolean) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current

    var session by remember { mutableStateOf<QrLoginSession?>(null) }
    var statusText by remember { mutableStateOf("正在获取 B 站登录二维码…") }
    var isExpired by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }
    var reloadTrigger by remember { mutableStateOf(0) }
    var openedConfirmation by remember { mutableStateOf(false) }
    var choosingBiliApp by remember(session) { mutableStateOf(false) }

    LaunchedEffect(reloadTrigger) {
        isExpired = false
        openedConfirmation = false
        loadFailed = false
        session = null
        statusText = "正在获取 B 站登录二维码…"
        val fetched = runCatching { passportService.generateQrSession() }
            .onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                statusText = "登录二维码获取失败，请重试"
                loadFailed = true
            }
            .getOrNull() ?: return@LaunchedEffect
        session = fetched
        statusText = "用另一台设备扫码，或在本机打开哔哩哔哩确认"

        while (isActive) {
            delay(2000L)
            when (val res = passportService.pollQrStatus(fetched.qrcodeKey)) {
                QrPollResult.WaitingScan -> Unit
                QrPollResult.ScannedWaitingConfirm -> statusText = "已扫码，请在 B 站客户端点击「确认登录」"
                QrPollResult.Expired -> {
                    statusText = "二维码已过期，点击刷新重新获取"
                    isExpired = true
                    break
                }
                QrPollResult.Success -> {
                    statusText = "登录成功！正在同步账号信息…"
                    onLoginSuccess(openedConfirmation)
                    break
                }
                is QrPollResult.Error -> {
                    statusText = res.message
                }
            }
        }
    }

    val qrBitmap = remember(session?.url) {
        session?.url?.let { QrCodeGenerator.generate(it, 520) }
    }

    fun openConfirmation(qrUrl: String, packageName: String, allowWebFallback: Boolean = false) {
        statusText = launchBiliConfirmation(context, qrUrl, packageName, allowWebFallback) {
            openedConfirmation = true
        }
    }

    val qrUrl = session?.url
    if (choosingBiliApp && qrUrl != null && !isExpired) {
        AlertDialog(
            onDismissRequest = { choosingBiliApp = false },
            containerColor = palette.bgSurface,
            titleContentColor = palette.textPrimary,
            title = { Text("选择哔哩哔哩版本") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            choosingBiliApp = false
                            openConfirmation(qrUrl, BILI_MAINLAND_PACKAGE)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentFill,
                            contentColor = palette.onAccentFill,
                        ),
                    ) {
                        Text("中国大陆版")
                    }
                    OutlinedButton(
                        onClick = {
                            choosingBiliApp = false
                            openConfirmation(qrUrl, BILI_PLAY_PACKAGE)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Google Play 国际版", color = palette.textPrimary)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { choosingBiliApp = false }) {
                    Text("返回扫码", color = palette.textSecondary)
                }
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgSurface,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textPrimary,
        title = { Text("登录哔哩哔哩", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(210.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White)
                        .padding(10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "B站登录二维码",
                            modifier = Modifier.size(190.dp),
                        )
                    } else if (!loadFailed) {
                        WhiteCardRefreshLoader(badgeSize = 40.dp, iconSize = 22.dp, tint = palette.accent)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isExpired || loadFailed) palette.danger else palette.textSecondary,
                )
                Spacer(Modifier.height(12.dp))
                if (qrUrl != null && !isExpired) {
                    val hasAnyBiliApp = remember(context) {
                        val pm = context.packageManager
                        pm.getLaunchIntentForPackage(BILI_MAINLAND_PACKAGE) != null ||
                            pm.getLaunchIntentForPackage(BILI_PLAY_PACKAGE) != null
                    }
                    Button(
                        onClick = {
                            val packages = context.packageManager
                            if (packages.getLaunchIntentForPackage(BILI_MAINLAND_PACKAGE) != null &&
                                packages.getLaunchIntentForPackage(BILI_PLAY_PACKAGE) != null
                            ) {
                                choosingBiliApp = true
                            } else {
                                openConfirmation(qrUrl, BILI_MAINLAND_PACKAGE, allowWebFallback = true)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentFill,
                            contentColor = palette.onAccentFill,
                        ),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (hasAnyBiliApp) "在哔哩哔哩确认登录" else "在浏览器打开登录页")
                    }
                    if (!hasAnyBiliApp) {
                        Text(
                            text = "未检测到 B 站客户端，可直接在浏览器登录或用另一台设备扫码",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                        )
                    }
                    TextButton(onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("bili_qr_url", qrUrl))
                        Toast.makeText(context, "已复制本次登录链接", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("复制登录链接")
                    }
                }
            }
        },
        confirmButton = {
            if (isExpired || loadFailed) {
                Button(
                    onClick = { reloadTrigger++ },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (loadFailed) "重新获取" else "刷新二维码")
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("关闭", color = palette.textSecondary)
                }
            }
        },
    )
}

private const val BILI_MAINLAND_PACKAGE = "tv.danmaku.bili"
private const val BILI_PLAY_PACKAGE = "com.bilibili.app.in"

private fun launchBiliConfirmation(
    context: Context,
    qrUrl: String,
    packageName: String,
    allowWebFallback: Boolean,
    onOpened: () -> Unit,
): String {
    val uri = Uri.parse(qrUrl)
    if (uri.scheme != "https" || uri.encodedAuthority !in setOf("account.bilibili.com", "passport.bilibili.com")) {
        return "无法打开此登录链接，请使用哔哩哔哩 App 扫码"
    }

    val appUri = Uri.Builder()
        .scheme("bilibili")
        .authority("browser")
        .appendQueryParameter("url", qrUrl)
        .build()
    return when {
        openBiliLoginPage(context, appUri, packageName) || openBiliLoginPage(context, uri, packageName) -> {
            onOpened()
            "请在哔哩哔哩确认登录"
        }
        allowWebFallback && openBiliLoginPage(context, uri) -> {
            onOpened()
            "请按页面提示确认登录；无法确认时请扫码"
        }
        else -> "无法在此版本打开确认页，请返回扫码"
    }
}

private fun openBiliLoginPage(context: Context, uri: Uri, packageName: String? = null): Boolean {
    val intent = Intent(Intent.ACTION_VIEW, uri)
        .addCategory(Intent.CATEGORY_BROWSABLE)
        .setPackage(packageName)
    return try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

private enum class AiApiProviderPreset(
    val zhLabel: String,
    val enLabel: String,
    val defaultUrl: String,
    val consoleUrl: String,
    val suggestedModels: List<String>,
    val urlKeywords: List<String> = emptyList(),
) {
    DEEPSEEK(
        zhLabel = "DeepSeek 官方",
        enLabel = "DeepSeek",
        defaultUrl = AppPreferences.DEFAULT_DEEPSEEK_BASE_URL,
        consoleUrl = DeepSeekClient.PLATFORM_CONSOLE_URL,
        suggestedModels = emptyList(),
        urlKeywords = listOf("api.deepseek.com"),
    ),
    QWEN(
        zhLabel = "阿里千问",
        enLabel = "Qwen",
        defaultUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
        consoleUrl = "https://bailian.console.aliyun.com/?apiKey=1",
        suggestedModels = listOf(
            "qwen4-max",
            "qwen3.8-flash",
            "qwen3.8-max",
            "qwen3.7-plus",
            "qwen3.7-flash",
            "qwen-plus",
        ),
        urlKeywords = listOf("dashscope.aliyuncs.com", "aliyun"),
    ),
    ZHIPU(
        zhLabel = "智谱 GLM",
        enLabel = "Zhipu",
        defaultUrl = "https://open.bigmodel.cn/api/paas/v4",
        consoleUrl = "https://open.bigmodel.cn/usercenter/apikeys",
        suggestedModels = listOf(
            "glm-5.4",
            "glm-5.3-flash",
            "glm-5.3",
            "glm-4.7-flash",
            "glm-4.7",
            "glm-4.5-flash",
        ),
        urlKeywords = listOf("bigmodel.cn", "api.z.ai"),
    ),
    KIMI(
        zhLabel = "Kimi",
        enLabel = "Kimi",
        defaultUrl = "https://api.moonshot.cn/v1",
        consoleUrl = "https://platform.moonshot.cn/console/api-keys",
        suggestedModels = listOf(
            "kimi-k3.1-pro",
            "kimi-k3.1-pro-highspeed",
            "kimi-k3",
            "kimi-k2.5",
            "moonshot-v1-8k",
        ),
        urlKeywords = listOf("moonshot.cn", "moonshot.ai"),
    ),
    MINIMAX(
        zhLabel = "MiniMax",
        enLabel = "MiniMax",
        defaultUrl = "https://api.minimaxi.com/v1",
        consoleUrl = "https://platform.minimaxi.com/user-center/basic-information/interface-key",
        suggestedModels = listOf(
            "MiniMax-M4",
            "MiniMax-M4-Highspeed",
            "MiniMax-M3.1-Flash",
            "MiniMax-M3",
            "MiniMax-M2.5",
        ),
        urlKeywords = listOf("minimax"),
    ),
    SILICONFLOW(
        zhLabel = "硅基流动",
        enLabel = "SiliconFlow",
        defaultUrl = "https://api.siliconflow.cn/v1",
        consoleUrl = "https://cloud.siliconflow.cn/account/ak",
        suggestedModels = listOf(
            "deepseek-ai/DeepSeek-V4-Flash",
            "deepseek-ai/DeepSeek-V4-Pro",
            "deepseek-ai/DeepSeek-V3.2",
            "deepseek-ai/DeepSeek-R1",
            "Qwen/Qwen3-32B",
            "Qwen/Qwen3-30B-A3B-Instruct-2507",
        ),
        urlKeywords = listOf("siliconflow.cn", "siliconflow.com"),
    ),
    OPENAI(
        zhLabel = "OpenAI",
        enLabel = "OpenAI",
        defaultUrl = "https://api.openai.com/v1",
        consoleUrl = "https://platform.openai.com/api-keys",
        suggestedModels = listOf(
            "gpt-6.3-astra",
            "gpt-6.2-sol",
            "gpt-6.1-terra",
            "gpt-6-luna",
            "gpt-4.1-mini",
            "gpt-4o-mini",
        ),
        urlKeywords = listOf("api.openai.com"),
    ),
    CUSTOM(
        zhLabel = "自定义接口",
        enLabel = "Custom",
        defaultUrl = "",
        consoleUrl = DeepSeekClient.PLATFORM_CONSOLE_URL,
        suggestedModels = emptyList(),
    );

    companion object {
        val OTHER_PROVIDERS = listOf(QWEN, ZHIPU, KIMI, MINIMAX, SILICONFLOW, OPENAI, CUSTOM)

        fun detectFromUrl(url: String): AiApiProviderPreset {
            val clean = url.trim().lowercase()
            if (clean.isBlank()) return DEEPSEEK
            return entries.firstOrNull { preset ->
                preset.urlKeywords.any { kw -> clean.contains(kw) }
            } ?: CUSTOM
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DeepSeekConfigDialog(
    initialApiKey: String,
    initialBaseUrl: String,
    initialModel: DeepSeekModel,
    initialCustomModelId: String = "",
    loadProviderApiKey: (providerSlot: String) -> String = { "" },
    deepSeekClient: DeepSeekClient,
    onDismiss: () -> Unit,
    onSave: (apiKey: String, baseUrl: String, model: DeepSeekModel, customModelId: String) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val initialPreset = remember(initialBaseUrl) { AiApiProviderPreset.detectFromUrl(initialBaseUrl) }
    val providerKeyDrafts = remember(initialApiKey, initialBaseUrl) {
        mutableMapOf<String, String>().apply {
            this[initialPreset.name] = initialApiKey
        }
    }
    var apiKey by remember(initialApiKey) { mutableStateOf(initialApiKey) }
    var baseUrl by remember(initialBaseUrl) {
        mutableStateOf(initialBaseUrl.ifBlank { AppPreferences.DEFAULT_DEEPSEEK_BASE_URL })
    }
    var selectedModel by remember(initialModel) { mutableStateOf(initialModel) }
    var customModelId by remember(initialCustomModelId) { mutableStateOf(initialCustomModelId) }
    var showKey by remember { mutableStateOf(false) }

    var useOtherProviders by remember(initialBaseUrl) {
        mutableStateOf(initialPreset != AiApiProviderPreset.DEEPSEEK)
    }
    var selectedOtherPreset by remember(initialBaseUrl) {
        mutableStateOf(
            if (initialPreset != AiApiProviderPreset.DEEPSEEK) initialPreset else AiApiProviderPreset.QWEN
        )
    }
    var showAdvanced by remember(initialCustomModelId, initialBaseUrl) {
        mutableStateOf(initialPreset == AiApiProviderPreset.CUSTOM || initialCustomModelId.isNotBlank())
    }

    var isTesting by remember { mutableStateOf(false) }
    var isFetchingModels by remember { mutableStateOf(false) }
    var fetchedModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var testMessage by remember { mutableStateOf<String?>(null) }
    var testSuccess by remember { mutableStateOf<Boolean?>(null) }
    var balanceLabel by remember { mutableStateOf<String?>(null) }

    val activePreset = if (!useOtherProviders) {
        AiApiProviderPreset.DEEPSEEK
    } else {
        val detected = AiApiProviderPreset.detectFromUrl(baseUrl)
        if (detected != AiApiProviderPreset.DEEPSEEK) detected else selectedOtherPreset
    }
    val effectiveModelId = customModelId.trim().ifBlank {
        if (activePreset == AiApiProviderPreset.DEEPSEEK) {
            selectedModel.id
        } else {
            activePreset.suggestedModels.firstOrNull() ?: selectedModel.id
        }
    }

    // Fetch official DeepSeek balance unobtrusively when already configured
    LaunchedEffect(initialApiKey, initialBaseUrl) {
        if (initialApiKey.isNotBlank() &&
            (initialBaseUrl.isBlank() || initialBaseUrl.contains("api.deepseek.com", ignoreCase = true))
        ) {
            balanceLabel = deepSeekClient.fetchBalance(initialApiKey, initialBaseUrl)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.bgSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(palette.divider),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Clean Minimalist Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    DeepSeekAnimeBadge(size = 36.dp, cornerRadius = 12.dp)
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Text(
                                text = tr("DeepSeek AI 引擎", "DeepSeek AI Engine"),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.5.sp,
                                ),
                                color = palette.textPrimary,
                            )
                            val connected = apiKey.isNotBlank()
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (connected) palette.accentSoft else palette.bgElevated)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = when {
                                        !balanceLabel.isNullOrBlank() && activePreset == AiApiProviderPreset.DEEPSEEK ->
                                            tr("余额 $balanceLabel", "Bal $balanceLabel")
                                        connected -> tr(activePreset.zhLabel, activePreset.enLabel)
                                        else -> tr("未配置", "Not Set")
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = if (connected) palette.accent else palette.textMuted,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                        Text(
                            text = tr("以 DeepSeek 为主 · 兼容千问 / 智谱 / Kimi / MiniMax / OpenAI", "DeepSeek primary · Qwen / GLM / Kimi / MiniMax / OpenAI"),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(palette.bgElevated)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = tr("关闭", "Close"),
                        tint = palette.textSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            // Scrollable Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 470.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 2. Clean 2-Mode Switch: DeepSeek Official (Primary) vs Other Compatible API Platforms
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.bgCanvas)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val primaryTabs = listOf(
                        false to tr("DeepSeek 官方（主推荐）", "DeepSeek (Primary)"),
                        true to tr("其他模型 API 平台", "Other Providers"),
                    )
                    primaryTabs.forEach { (isOther, label) ->
                        val isActive = useOtherProviders == isOther
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isActive) palette.bgSurface else Color.Transparent)
                                .clickable {
                                    // Save current provider's draft key & load target provider's isolated key
                                    providerKeyDrafts[activePreset.name] = apiKey
                                    useOtherProviders = isOther
                                    fetchedModels = emptyList()
                                    testMessage = null
                                    testSuccess = null
                                    if (!isOther) {
                                        baseUrl = AppPreferences.DEFAULT_DEEPSEEK_BASE_URL
                                        customModelId = ""
                                        showAdvanced = false
                                        val nextSlot = AiApiProviderPreset.DEEPSEEK.name
                                        apiKey = providerKeyDrafts[nextSlot] ?: loadProviderApiKey(nextSlot)
                                    } else {
                                        val target = selectedOtherPreset
                                        baseUrl = target.defaultUrl
                                        customModelId = target.suggestedModels.firstOrNull().orEmpty()
                                        if (target == AiApiProviderPreset.CUSTOM) {
                                            showAdvanced = true
                                        }
                                        val nextSlot = target.name
                                        apiKey = providerKeyDrafts[nextSlot] ?: loadProviderApiKey(nextSlot)
                                    }
                                }
                                .padding(vertical = 8.5.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (isActive) palette.accent else palette.textSecondary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // 2b. Other Model Providers Selector Chips (Qwen / Zhipu / Kimi / MiniMax / SiliconFlow / OpenAI / Custom)
                if (useOtherProviders) {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(
                            text = tr("选择兼容平台", "Select Provider"),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary,
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            AiApiProviderPreset.OTHER_PROVIDERS.forEach { preset ->
                                val isPick = activePreset == preset
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (isPick) palette.accentSoft else palette.bgCanvas)
                                        .border(
                                            if (isPick) 1.1.dp else 0.7.dp,
                                            if (isPick) palette.accent else palette.divider,
                                            RoundedCornerShape(50),
                                        )
                                        .clickable {
                                            providerKeyDrafts[activePreset.name] = apiKey
                                            selectedOtherPreset = preset
                                            baseUrl = preset.defaultUrl
                                            customModelId = preset.suggestedModels.firstOrNull().orEmpty()
                                            fetchedModels = emptyList()
                                            testMessage = null
                                            testSuccess = null
                                            if (preset == AiApiProviderPreset.CUSTOM) {
                                                showAdvanced = true
                                            }
                                            apiKey = providerKeyDrafts[preset.name] ?: loadProviderApiKey(preset.name)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.5.dp),
                                ) {
                                    Text(
                                        text = tr(preset.zhLabel, preset.enLabel),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 12.sp,
                                            fontWeight = if (isPick) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (isPick) palette.accent else palette.textPrimary,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Clean Soft-Fill API Key Input Card
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${tr(activePreset.zhLabel, activePreset.enLabel)} API Key",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary,
                        )
                        if (activePreset != AiApiProviderPreset.CUSTOM) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(activePreset.consoleUrl))
                                            )
                                        }.onFailure {
                                            Toast.makeText(context, activePreset.consoleUrl, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = tr("前往官网获取 Key", "Get API Key"),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = palette.accent,
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.bgCanvas)
                            .border(
                                0.9.dp,
                                if (apiKey.isNotBlank()) palette.accent.copy(alpha = 0.28f) else palette.divider,
                                RoundedCornerShape(16.dp),
                            )
                            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (apiKey.isEmpty()) {
                                Text(
                                    text = "sk-xxxxxxxxxxxxxxxx",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textMuted,
                                )
                            }
                            BasicTextField(
                                value = apiKey,
                                onValueChange = { apiKey = it },
                                singleLine = true,
                                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                                cursorBrush = SolidColor(palette.accent),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (apiKey.isBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.bgSurface)
                                    .border(0.7.dp, palette.divider, RoundedCornerShape(10.dp))
                                    .clickable {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                                        if (clip.isNotBlank()) {
                                            apiKey = clip
                                            Toast.makeText(context, "已粘贴 API Key", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = palette.accent, modifier = Modifier.size(13.dp))
                                    Text(
                                        text = tr("粘贴", "Paste"),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = palette.accent,
                                    )
                                }
                            }
                        } else {
                            IconButton(
                                onClick = { showKey = !showKey },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showKey) "隐藏" else "显示",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    apiKey = ""
                                    balanceLabel = null
                                    testMessage = null
                                    testSuccess = null
                                },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = tr("清空", "Clear"),
                                    tint = palette.textMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }

                // 4. Context-Aware Model Selector (DeepSeek 2x2 Grid OR Selected Platform Quick Models)
                if (activePreset == AiApiProviderPreset.DEEPSEEK) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = tr("选择 DeepSeek 模型", "DeepSeek Model"),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary,
                        )
                        val modelMeta = listOf(
                            Triple(DeepSeekModel.V4_FLASH, "V4 Flash", tr("极速推荐", "Fastest")),
                            Triple(DeepSeekModel.V4_PRO, "V4 Pro", tr("旗舰品味", "Flagship")),
                            Triple(DeepSeekModel.CHAT_V3, "V3 Chat", tr("轻量稳定", "Stable")),
                            Triple(DeepSeekModel.REASONER_R1, "R1 推理", tr("深度思考", "Reasoning")),
                        )
                        modelMeta.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                pair.forEach { (model, title, tag) ->
                                    val selected = customModelId.isBlank() && model == selectedModel
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (selected) palette.accentSoft else palette.bgCanvas)
                                            .border(
                                                if (selected) 1.2.dp else 0.7.dp,
                                                if (selected) palette.accent else palette.divider,
                                                RoundedCornerShape(14.dp),
                                            )
                                            .clickable {
                                                selectedModel = model
                                                customModelId = ""
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = title,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.5.sp,
                                                ),
                                                color = if (selected) palette.accent else palette.textPrimary,
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                            Text(
                                                text = tag,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                                color = palette.textMuted,
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                        if (selected) {
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(CircleShape)
                                                    .background(palette.accent),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = palette.onAccent,
                                                    modifier = Modifier.size(12.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (activePreset.suggestedModels.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(
                            text = tr("推荐模型（${activePreset.zhLabel}）", "Recommended Models (${activePreset.enLabel})"),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary,
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            activePreset.suggestedModels.forEach { mid ->
                                val selected = effectiveModelId.equals(mid, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) palette.accentSoft else palette.bgCanvas)
                                        .border(
                                            if (selected) 1.1.dp else 0.7.dp,
                                            if (selected) palette.accent else palette.divider,
                                            RoundedCornerShape(12.dp),
                                        )
                                        .clickable { customModelId = mid }
                                        .padding(horizontal = 11.dp, vertical = 7.dp),
                                ) {
                                    Text(
                                        text = mid,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (selected) palette.accent else palette.textPrimary,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Collapsible Advanced Options (Base URL, Custom Model ID, Fetch Remote Models)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.bgCanvas.copy(alpha = 0.75f))
                        .border(0.7.dp, palette.divider, RoundedCornerShape(16.dp)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAdvanced = !showAdvanced }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("高级设置（接口地址 / 自定义模型）", "Advanced (Base URL / Custom Model)"),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textPrimary,
                            )
                            if (!showAdvanced) {
                                Text(
                                    text = "$effectiveModelId · ${baseUrl.removePrefix("https://").removePrefix("http://")}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    color = palette.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Icon(
                            imageVector = if (showAdvanced) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    if (showAdvanced) {
                        HorizontalDivider(color = palette.divider.copy(alpha = 0.6f), thickness = 0.6.dp)
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "API Base URL",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.textSecondary,
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.bgSurface)
                                        .border(0.7.dp, palette.divider, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    if (baseUrl.isEmpty()) {
                                        Text(
                                            text = AppPreferences.DEFAULT_DEEPSEEK_BASE_URL,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textMuted,
                                        )
                                    }
                                    BasicTextField(
                                        value = baseUrl,
                                        onValueChange = { baseUrl = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(color = palette.textPrimary),
                                        cursorBrush = SolidColor(palette.accent),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = tr("自定义模型 ID（可选）", "Custom Model ID (optional)"),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.textSecondary,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (apiKey.isNotBlank()) palette.accentSoft else palette.bgElevated)
                                            .clickable(enabled = !isFetchingModels && apiKey.isNotBlank()) {
                                                scope.launch {
                                                    isFetchingModels = true
                                                    deepSeekClient.fetchAvailableModels(
                                                        apiKey = apiKey.trim(),
                                                        baseUrl = baseUrl.trim().ifBlank { AppPreferences.DEFAULT_DEEPSEEK_BASE_URL },
                                                    ).onSuccess { list ->
                                                        fetchedModels = list
                                                        testSuccess = true
                                                        testMessage = "已拉取 ${list.size} 个可用模型"
                                                    }.onFailure { err ->
                                                        testSuccess = false
                                                        testMessage = err.message ?: "拉取失败"
                                                    }
                                                    isFetchingModels = false
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = if (isFetchingModels) tr("拉取中…", "Fetching…") else tr("拉取远端模型", "Fetch Models"),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = if (apiKey.isNotBlank()) palette.accent else palette.textMuted,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.bgSurface)
                                        .border(0.7.dp, palette.divider, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    if (customModelId.isEmpty()) {
                                        Text(
                                            text = tr("留空则使用上方选中预设（${selectedModel.id}）", "Leave blank for ${selectedModel.id}"),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    BasicTextField(
                                        value = customModelId,
                                        onValueChange = { customModelId = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(color = palette.textPrimary),
                                        cursorBrush = SolidColor(palette.accent),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }

                            if (fetchedModels.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    fetchedModels.forEach { mid ->
                                        val isPick = effectiveModelId.equals(mid, ignoreCase = true)
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(if (isPick) palette.accent else palette.bgSurface)
                                                .border(0.7.dp, if (isPick) palette.accent else palette.divider, RoundedCornerShape(50))
                                                .clickable { customModelId = mid }
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                        ) {
                                            Text(
                                                text = mid,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                                color = if (isPick) palette.onAccent else palette.textPrimary,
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

                // Inline Test/Fetch Feedback Pill
                if (!testMessage.isNullOrBlank()) {
                    val tintColor = when (testSuccess) {
                        true -> palette.success
                        false -> palette.danger
                        null -> palette.textSecondary
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(tintColor.copy(alpha = 0.10f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = testMessage.orEmpty(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = tintColor,
                        )
                    }
                }
            }

            // 6. Clean Bottom Action Bar: Test Pill + Primary Save Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .height(46.dp)
                        .clip(RoundedCornerShape(23.dp))
                        .background(palette.bgCanvas)
                        .border(0.8.dp, palette.divider, RoundedCornerShape(23.dp))
                        .clickable(enabled = !isTesting && apiKey.isNotBlank()) {
                            scope.launch {
                                isTesting = true
                                testMessage = "正在测试 $effectiveModelId 连通性…"
                                testSuccess = null
                                val cleanBase = baseUrl.trim().ifBlank { AppPreferences.DEFAULT_DEEPSEEK_BASE_URL }
                                deepSeekClient.testConnection(
                                    apiKey = apiKey.trim(),
                                    baseUrl = cleanBase,
                                    modelId = effectiveModelId,
                                ).onSuccess { okMsg ->
                                    testSuccess = true
                                    val bal = deepSeekClient.fetchBalance(apiKey.trim(), cleanBase)
                                    balanceLabel = bal
                                    testMessage = if (bal != null) "$okMsg · 余额 $bal" else okMsg
                                }.onFailure { err ->
                                    testSuccess = false
                                    testMessage = err.message ?: "连接失败"
                                }
                                isTesting = false
                            }
                        }
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (isTesting) {
                        SpinningRefreshArrow(spinning = true, iconSize = 16.dp, tint = palette.accent)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = tr("测试连接", "Test"),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = if (apiKey.isNotBlank()) palette.textPrimary else palette.textMuted,
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                Button(
                    onClick = {
                        val finalUrl = baseUrl.trim().ifBlank { AppPreferences.DEFAULT_DEEPSEEK_BASE_URL }
                        val finalCustomModel = if (activePreset == AiApiProviderPreset.DEEPSEEK) {
                            customModelId.trim()
                        } else {
                            customModelId.trim().ifBlank { activePreset.suggestedModels.firstOrNull().orEmpty() }
                        }
                        onSave(
                            apiKey.trim(),
                            finalUrl,
                            selectedModel,
                            finalCustomModel,
                        )
                    },
                    shape = RoundedCornerShape(23.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accentFill,
                        contentColor = palette.onAccentFill,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                ) {
                    Text(
                        text = tr("保存配置", "Save"),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
