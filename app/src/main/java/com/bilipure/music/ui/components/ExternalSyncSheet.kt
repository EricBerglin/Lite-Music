package com.bilipure.music.ui.components

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bilipure.music.core.ai.ExternalAccountSession
import com.bilipure.music.core.ai.ExternalMusicAuthService
import com.bilipure.music.core.ai.ExternalQrPollResult
import com.bilipure.music.core.ai.ExternalQrSession
import com.bilipure.music.core.ai.ExternalRemotePlaylist
import com.bilipure.music.core.ai.QqQrSubMode
import com.bilipure.music.domain.model.ExternalPlatform
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale
import com.bilipure.music.ui.theme.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Interactive Modal Sheet for scanning QR code to sign into NetEase Cloud Music,
 * QQ Music (QQ / WeChat), or KuGou Music, then selecting multiple playlists to
 * batch-sync and save directly into 「我的自建歌单」.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExternalAccountSyncSheet(
    platform: ExternalPlatform,
    authService: ExternalMusicAuthService,
    onStartMultiSync: (List<ExternalRemotePlaylist>, ExternalAccountSession) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val allSessions by authService.sessions.collectAsState()
    val currentSession = allSessions[platform]

    var forceQrMode by remember(platform) { mutableStateOf(currentSession == null) }
    var qqSubMode by remember(platform) { mutableStateOf(QqQrSubMode.QQ) }
    var qrRefreshKey by remember(platform) { mutableIntStateOf(0) }

    var qrSession by remember(platform, qqSubMode, qrRefreshKey) { mutableStateOf<ExternalQrSession?>(null) }
    var isLoadingQr by remember(platform, qqSubMode, qrRefreshKey) { mutableStateOf(false) }
    var qrError by remember(platform, qqSubMode, qrRefreshKey) { mutableStateOf<String?>(null) }
    var qrStatusText by remember(platform, qqSubMode, qrRefreshKey) { mutableStateOf("") }
    var qrScanned by remember(platform, qqSubMode, qrRefreshKey) { mutableStateOf(false) }
    var qrExpired by remember(platform, qqSubMode, qrRefreshKey) { mutableStateOf(false) }

    var savedQr by remember(qrSession) { mutableStateOf(false) }

    // Account playlist state (when logged in)
    var playlistsRefreshKey by remember(platform) { mutableIntStateOf(0) }
    var remotePlaylists by remember(platform) { mutableStateOf<List<ExternalRemotePlaylist>>(emptyList()) }
    var isLoadingPlaylists by remember(platform) { mutableStateOf(false) }
    var playlistsError by remember(platform) { mutableStateOf<String?>(null) }
    var selectedIds by remember(platform) { mutableStateOf<Set<String>>(emptySet()) }

    val showQrView = forceQrMode || currentSession == null

    val platformTitle = when (platform) {
        ExternalPlatform.NETEASE -> tr("网易云音乐", "NetEase Cloud Music")
        ExternalPlatform.QQ_MUSIC -> tr("QQ 音乐", "QQ Music")
        ExternalPlatform.KUGOU -> tr("酷狗音乐", "KuGou Music")
        ExternalPlatform.TEXT -> tr("外部歌单", "External Playlist")
    }

    val scanHint = when (platform) {
        ExternalPlatform.NETEASE -> tr("打开「网易云音乐 App」扫一扫登录", "Scan with NetEase Cloud Music App")
        ExternalPlatform.QQ_MUSIC -> if (qqSubMode == QqQrSubMode.WECHAT) {
            tr("打开「微信」扫一扫授权登录 QQ 音乐", "Scan with WeChat to sign in to QQ Music")
        } else {
            tr("打开「手机 QQ」扫一扫授权登录 QQ 音乐", "Scan with QQ App to sign in to QQ Music")
        }
        ExternalPlatform.KUGOU -> tr("打开「酷狗音乐 App」扫一扫登录", "Scan with KuGou Music App")
        ExternalPlatform.TEXT -> ""
    }

    val scanApp = when (platform) {
        ExternalPlatform.NETEASE -> tr("网易云音乐", "NetEase Cloud Music")
        ExternalPlatform.QQ_MUSIC -> if (qqSubMode == QqQrSubMode.WECHAT) tr("微信", "WeChat") else "QQ"
        ExternalPlatform.KUGOU -> tr("酷狗音乐", "KuGou Music")
        ExternalPlatform.TEXT -> ""
    }
    val albumScanHint = tr("在${scanApp}的扫一扫里选择相册二维码", "Open Scan in $scanApp and select the saved QR from your gallery")

    val saveQrFailed = tr("保存失败，请截图扫码", "Could not save the QR. Take a screenshot to scan it.")
    val openScanAppManually = tr("二维码已保存，请手动打开$scanApp 扫码", "QR saved. Open $scanApp to scan it.")

    // 1. Generate QR whenever in QR view
    LaunchedEffect(showQrView, platform, qqSubMode, qrRefreshKey) {
        if (!showQrView) return@LaunchedEffect
        isLoadingQr = true
        qrError = null
        qrExpired = false
        qrScanned = false
        qrStatusText = scanHint
        qrSession = null
        runCatching { authService.generateQr(platform, qqSubMode) }
            .onSuccess { qr ->
                qrSession = qr
                isLoadingQr = false
            }
            .onFailure { err ->
                isLoadingQr = false
                qrError = err.message ?: "获取二维码失败，请稍后重试"
            }
    }

    // 2. Poll QR login status
    LaunchedEffect(qrSession, showQrView) {
        val activeQr = qrSession ?: return@LaunchedEffect
        if (!showQrView) return@LaunchedEffect
        while (isActive && !qrExpired) {
            delay(if (activeQr.platform == ExternalPlatform.QQ_MUSIC && activeQr.qqSubMode == QqQrSubMode.WECHAT) 600L else 1800L)
            when (val res = authService.pollQr(activeQr)) {
                ExternalQrPollResult.WaitingScan -> {
                    qrScanned = false
                    qrStatusText = if (savedQr) albumScanHint else scanHint
                }
                ExternalQrPollResult.ScannedWaitingConfirm -> {
                    qrScanned = true
                    qrStatusText = "已扫码，请在手机端点击确认登录"
                }
                ExternalQrPollResult.Expired -> {
                    qrExpired = true
                    qrScanned = false
                    qrStatusText = "二维码已过期，点击刷新"
                }
                is ExternalQrPollResult.Success -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    forceQrMode = false
                    playlistsRefreshKey++
                    Toast.makeText(context, "已登录 ${res.session.nickname}", Toast.LENGTH_SHORT).show()
                    break
                }
                is ExternalQrPollResult.Error -> {
                    qrStatusText = res.message
                }
            }
        }
    }

    // 3. Fetch user's playlists once logged in
    LaunchedEffect(currentSession, showQrView, playlistsRefreshKey) {
        val session = currentSession ?: return@LaunchedEffect
        if (showQrView) return@LaunchedEffect
        isLoadingPlaylists = true
        playlistsError = null
        runCatching { authService.fetchUserPlaylists(session) }
            .onSuccess { list ->
                remotePlaylists = list
                isLoadingPlaylists = false
                if (list.isEmpty()) {
                    playlistsError = "未获取到该账号下的公开或自建歌单"
                }
            }
            .onFailure { err ->
                isLoadingPlaylists = false
                playlistsError = err.message ?: "获取歌单列表失败，可尝试重新扫码"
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
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(palette.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCode2,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Column {
                        Text(
                            text = if (showQrView) "$platformTitle · ${tr("扫码登录", "QR Sign In")}" else "$platformTitle · ${tr("选择同步歌单", "Select Playlists")}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp,
                            ),
                            color = palette.textPrimary,
                        )
                        Text(
                            text = if (showQrView) {
                                tr("登录后可勾选多个歌单，一键同步到「我的自建歌单」", "Sync multiple playlists directly to My Playlists")
                            } else {
                                tr("支持一次多选歌单，匹配后自动保存至「我的自建歌单」", "Multi-select playlists to match & auto-save")
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = palette.textMuted,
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

            if (showQrView) {
                // QQ Music sub-mode toggle: QQ 扫码 | 微信扫码
                if (platform == ExternalPlatform.QQ_MUSIC) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(palette.bgElevated)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        QqQrSubMode.entries.forEach { sub ->
                            val active = sub == qqSubMode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (active) palette.bgSurface else Color.Transparent)
                                    .clickable {
                                        if (qqSubMode != sub) {
                                            qqSubMode = sub
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = sub.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (active) palette.accent else palette.textSecondary,
                                )
                            }
                        }
                    }
                }

                // QR Frame
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(226.dp)
                            .shadow(10.dp, RoundedCornerShape(24.dp), ambientColor = if (palette.isDark || palette.isAccentVariant) palette.accent.copy(alpha = 0.10f) else Color(0x18FF4D8D))
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color.White)
                            .border(1.dp, palette.accent.copy(alpha = 0.22f), RoundedCornerShape(24.dp))
                            .clickable(enabled = qrExpired || qrError != null) { qrRefreshKey++ }
                            .padding(14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = qrSession?.qrBitmap
                        when {
                            isLoadingQr -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SpinningRefreshArrow(spinning = true, iconSize = 26.dp, tint = palette.accent)
                                    Text(
                                        text = tr("正在生成二维码…", "Generating QR…"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textMuted,
                                    )
                                }
                            }
                            qrError != null -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(12.dp),
                                ) {
                                    Text(
                                        text = qrError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.danger,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        text = tr("点击重试", "Tap to retry"),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = palette.accent,
                                    )
                                }
                            }
                            bmp != null -> {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "$platformTitle QR",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (qrExpired) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(palette.bgSurface.copy(alpha = 0.96f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = null,
                                                tint = palette.accent,
                                                modifier = Modifier.size(28.dp),
                                            )
                                            Text(
                                                text = tr("二维码已过期，点击刷新", "Expired · Tap to refresh"),
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = palette.textPrimary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Status Pill
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (qrScanned) palette.accentSoft else palette.bgElevated)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = qrStatusText.ifBlank { scanHint },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (qrScanned) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (qrScanned) palette.accent else palette.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }

                    val bmp = qrSession?.qrBitmap
                    val qrReady = bmp != null && !qrExpired
                    if (scanApp.isNotEmpty() && bmp != null) {
                        Button(
                            onClick = {
                                savedQr = savedQr || saveQrBitmapToGallery(context, bmp, platform.id)
                                if (savedQr) {
                                    if (!qrScanned) qrStatusText = albumScanHint
                                    val opened = openExternalQrScanner(context, platform, qqSubMode)
                                    Toast.makeText(
                                        context,
                                        if (opened) albumScanHint
                                        else openScanAppManually,
                                        Toast.LENGTH_LONG,
                                    ).show()
                                } else {
                                    Toast.makeText(
                                        context,
                                        saveQrFailed,
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = qrReady,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accentFill,
                                contentColor = palette.onAccentFill,
                            ),
                        ) {
                            Text(tr("保存并打开$scanApp", "Save and open $scanApp"))
                        }
                    }

                    // Action Row: Save QR to Gallery + Refresh QR
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .pressableScale()
                                .clip(RoundedCornerShape(21.dp))
                                .background(palette.accentSoft)
                                .border(0.8.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(21.dp))
                                .clickable(enabled = qrReady) {
                                    if (bmp != null) {
                                        savedQr = savedQr || saveQrBitmapToGallery(context, bmp, platform.id)
                                        Toast.makeText(
                                            context,
                                            if (savedQr) albumScanHint else saveQrFailed,
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = tr("保存到相册扫码", "Save QR"),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.accent,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }

                        Row(
                            modifier = Modifier
                                .height(42.dp)
                                .pressableScale()
                                .clip(RoundedCornerShape(21.dp))
                                .background(palette.bgElevated)
                                .border(0.8.dp, palette.divider, RoundedCornerShape(21.dp))
                                .clickable { qrRefreshKey++ }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = palette.textPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = tr("刷新", "Refresh"),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textPrimary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    if (currentSession != null) {
                        Text(
                            text = tr("返回已登录账号（${currentSession.nickname}）", "Back to signed-in account"),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { forceQrMode = false }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            } else {
                // Signed-in Account Card + Multi-Playlist Selector
                val session = currentSession!!
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.bgCanvas)
                        .border(0.8.dp, palette.divider, RoundedCornerShape(18.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(palette.bgElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (session.avatarUrl.isNotBlank()) {
                            AsyncImage(
                                model = session.avatarUrl,
                                contentDescription = session.nickname,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                            )
                        } else {
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = session.nickname,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$platformTitle · ID ${session.userId}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.bgSurface)
                                .border(0.8.dp, palette.divider, RoundedCornerShape(50))
                                .clickable { forceQrMode = true }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = tr("重扫", "Rescan"),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textSecondary,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.bgSurface)
                                .border(0.8.dp, palette.divider, RoundedCornerShape(50))
                                .clickable {
                                    authService.logout(platform)
                                    remotePlaylists = emptyList()
                                    selectedIds = emptySet()
                                    forceQrMode = true
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = tr("退出", "Logout"),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.danger,
                            )
                        }
                    }
                }

                // Toolbar: Count + Select All + Refresh
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = tr(
                            "共 ${remotePlaylists.size} 个歌单 · 已选 ${selectedIds.size} 个",
                            "${remotePlaylists.size} playlists · ${selectedIds.size} selected",
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textSecondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (remotePlaylists.isNotEmpty()) {
                            val allSelected = selectedIds.size == remotePlaylists.size
                            Text(
                                text = if (allSelected) tr("取消全选", "Clear") else tr("全选", "Select All"),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedIds = if (allSelected) emptySet()
                                        else remotePlaylists.map { "${it.id}_${it.dirId}" }.toSet()
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(palette.bgElevated)
                                .clickable { playlistsRefreshKey++ },
                            contentAlignment = Alignment.Center,
                        ) {
                            SpinningRefreshArrow(
                                spinning = isLoadingPlaylists,
                                iconSize = 15.dp,
                                tint = palette.accent,
                            )
                        }
                    }
                }

                // Playlist Multi-Select List
                when {
                    isLoadingPlaylists && remotePlaylists.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SpinningRefreshArrow(spinning = true, iconSize = 24.dp, tint = palette.accent)
                                Text(
                                    text = tr("正在拉取账号歌单…", "Loading your playlists…"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textMuted,
                                )
                            }
                        }
                    }
                    playlistsError != null && remotePlaylists.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = playlistsError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.danger,
                                textAlign = TextAlign.Center,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(palette.bgElevated)
                                        .clickable { playlistsRefreshKey++ }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                ) {
                                    Text(tr("重试", "Retry"), style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(palette.accentSoft)
                                        .clickable { forceQrMode = true }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                ) {
                                    Text(tr("重新扫码登录", "Rescan QR"), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = palette.accent)
                                }
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 160.dp, max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            items(remotePlaylists, key = { "${it.id}_${it.dirId}_${it.globalCollectionId}" }) { pl ->
                                val key = "${pl.id}_${pl.dirId}"
                                val checked = key in selectedIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (checked) palette.accentSoft.copy(alpha = 0.5f) else Color.Transparent)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedIds = if (checked) selectedIds - key else selectedIds + key
                                        }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(if (checked) palette.accent else Color.Transparent)
                                            .border(
                                                width = if (checked) 0.dp else 1.4.dp,
                                                color = if (checked) Color.Transparent else palette.textMuted.copy(alpha = 0.55f),
                                                shape = CircleShape,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (checked) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = palette.onAccent,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    CoverArtwork(
                                        url = pl.coverUrl,
                                        cornerRadius = 10.dp,
                                        modifier = Modifier.size(46.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = pl.name,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 14.sp,
                                            ),
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "${pl.trackCount} ${tr("首", "tracks")} · ${if (pl.isCreatedByUser) tr("自建", "Created") else tr("收藏", "Saved")}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                            color = palette.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    color = palette.divider.copy(alpha = 0.45f),
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(start = 40.dp),
                                )
                            }
                        }

                        // Primary CTA: Start Batch Multi-Playlist Sync
                        val chosenList = remotePlaylists.filter { "${it.id}_${it.dirId}" in selectedIds }
                        Button(
                            onClick = {
                                if (chosenList.isNotEmpty()) {
                                    onStartMultiSync(chosenList, session)
                                    onDismiss()
                                }
                            },
                            enabled = chosenList.isNotEmpty(),
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accentFill,
                                contentColor = palette.onAccentFill,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (chosenList.isEmpty()) {
                                    tr("请勾选要同步的歌单", "Select playlists to sync")
                                } else {
                                    tr(
                                        "一键同步匹配 ${chosenList.size} 个歌单到自建歌单",
                                        "Sync & Match ${chosenList.size} Playlists",
                                    )
                                },
                                fontWeight = FontWeight.Bold,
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

private fun openExternalQrScanner(
    context: Context,
    platform: ExternalPlatform,
    qqSubMode: QqQrSubMode,
): Boolean {
    val packages = when (platform) {
        ExternalPlatform.NETEASE -> listOf("com.netease.cloudmusic")
        ExternalPlatform.QQ_MUSIC -> if (qqSubMode == QqQrSubMode.WECHAT) {
            listOf("com.tencent.mm")
        } else {
            listOf("com.tencent.mobileqq")
        }
        ExternalPlatform.KUGOU -> listOf("com.kugou.android", "com.kugou.android.lite")
        ExternalPlatform.TEXT -> return false
    }
    val scanUri = when {
        platform != ExternalPlatform.QQ_MUSIC -> null
        qqSubMode == QqQrSubMode.WECHAT -> Uri.parse("weixin://dl/scan")
        else -> Uri.parse("mqqapi://qrcode/scan_qrcode?version=1&src_type=app")
    }

    fun launch(intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    return packages.any { packageName ->
        val scanIntent = scanUri?.let { Intent(Intent.ACTION_VIEW, it).setPackage(packageName) }
        (scanIntent != null && launch(scanIntent)) ||
            context.packageManager.getLaunchIntentForPackage(packageName)?.let(::launch) == true
    }
}

private fun saveQrBitmapToGallery(context: Context, bitmap: Bitmap, platformId: String): Boolean {
    return runCatching {
        // Wrap QR onto a crisp 640x640 pure-white canvas with generous quiet-zone margin
        // so NetEase / QQ / WeChat / KuGou in-app album scanners recognize it immediately.
        val outSize = 640
        val pad = 56
        val framed = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(framed)
        canvas.drawColor(android.graphics.Color.WHITE)
        val paint = Paint().apply { isFilterBitmap = false }
        canvas.drawBitmap(bitmap, null, Rect(pad, pad, outSize - pad, outSize - pad), paint)

        val fileName = "LiteMusic_${platformId}_qr_${System.currentTimeMillis()}.png"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/LiteMusic")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                framed.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "LiteMusic")
            dir.mkdirs()
            val f = File(dir, fileName)
            FileOutputStream(f).use { out -> framed.compress(Bitmap.CompressFormat.PNG, 100, out) }
            true
        }
    }.getOrDefault(false)
}
