package com.bilipure.music.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.BiliPureApp
import com.bilipure.music.core.ai.ExternalAccountSession
import com.bilipure.music.core.ai.ExternalMusicAuthService
import com.bilipure.music.core.ai.ExternalRemotePlaylist
import com.bilipure.music.core.recommendation.RecommendationProfileStore
import com.bilipure.music.domain.model.BiliUser
import com.bilipure.music.domain.model.ExternalPlatform
import com.bilipure.music.domain.model.Track
import com.bilipure.music.ui.components.ExternalAccountSyncSheet
import com.bilipure.music.ui.theme.BiliPurePalette
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Stitch-designed MikuMiku Personal Profile Hub (个人主页).
 * Combines MikuMiku account profile/avatar/MID editing, multi-platform account management
 * (Bilibili, NetEase, QQ Music, KuGou, DeepSeek AI, Web Community logins), and Cloud Heartbeat/Favorites sync.
 */
@Composable
internal fun MikuPersonalProfileScreen(
    currentBiliUser: BiliUser?,
    isDeepSeekConfigured: Boolean,
    deepSeekModelLabel: String,
    currentTrack: Track?,
    externalAuthService: ExternalMusicAuthService,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBiliQrLogin: () -> Unit,
    onOpenBiliProfile: () -> Unit,
    onLogoutBili: () -> Unit,
    onOpenDeepSeekConfig: () -> Unit,
    onOpenWebAccount: (title: String, url: String, sourceTag: String) -> Unit,
    onOpenAlgorithmCard: () -> Unit,
    onOpenLikedPlaylist: () -> Unit,
    onOpenLocalPlaylists: () -> Unit,
    onStartExternalMultiSync: (List<ExternalRemotePlaylist>, ExternalAccountSession) -> Unit,
    onOpenFeatureIntro: () -> Unit = {},
) {
    val activityCtx = LocalContext.current
    val ctx = activityCtx.applicationContext
    val biliApp = ctx as? BiliPureApp
    val palette = LocalBiliPurePalette.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    val localFavorites by (biliApp?.libraryRepository?.favorites?.collectAsState()
        ?: remember { mutableStateOf(emptyList<Track>()) })
    val localPlaylists by (biliApp?.libraryRepository?.playlists?.collectAsState()
        ?: remember { mutableStateOf(emptyList()) })
    LaunchedEffect(Unit) {
        RecommendationProfileStore.ensureInitialized(ctx)
    }
    val algoProfiles by RecommendationProfileStore.profiles.collectAsState()
    val activeAlgoProfile by RecommendationProfileStore.activeProfile.collectAsState()
    val externalSessions by externalAuthService.sessions.collectAsState()
    val flowSnapshot by MikuSession.snapshotFlow.collectAsState()

    var snapshot by remember { mutableStateOf(flowSnapshot ?: MikuSession.peekCachedSnapshot()) }
    var logged by remember { mutableStateOf(snapshot != null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    var showAuthModal by remember { mutableStateOf(false) }
    var showEditProfile by remember { mutableStateOf(false) }
    var activeExternalPlatform by remember { mutableStateOf<ExternalPlatform?>(null) }
    var expandHeartbeatPreview by remember { mutableStateOf(false) }

    // Top-level Activity gallery picker (HyperOS 2.0 / Android 15 safe!) -> opens interactive circular cropper
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var pickingAvatar by remember { mutableStateOf(false) }
    var pickedAvatarNonce by remember { mutableIntStateOf(0) }
    var pickedAvatarData by remember { mutableStateOf<String?>(null) }
    var pickedAvatarError by remember { mutableStateOf("") }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        pickedAvatarError = ""
        pendingCropUri = uri
    }

    LaunchedEffect(flowSnapshot) {
        if (flowSnapshot != null) {
            snapshot = flowSnapshot
            logged = true
        }
    }

    fun showInfo(text: String) {
        message = text
        isError = false
    }

    fun showErr(text: String) {
        message = text
        isError = true
    }

    fun runTask(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = ""
        isError = false
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showErr(describeAccountFailure(e))
            } finally {
                try {
                    logged = withContext(Dispatchers.IO) { MikuSession.active(ctx) }
                    if (!logged) snapshot = null
                } finally {
                    busy = false
                }
            }
        }
    }

    suspend fun reload(f: Favorite? = null, delete: Boolean = false) {
        snapshot = withContext(Dispatchers.IO) { MikuSession.load(ctx, f, delete) }
    }

    LaunchedEffect(Unit) {
        val (active, cached) = withContext(Dispatchers.IO) {
            val isActive = MikuSession.active(ctx)
            val snap = if (isActive) MikuSession.cachedSnapshot(ctx) else null
            isActive to snap
        }
        logged = active
        if (!active) {
            snapshot = null
        } else if (cached != null && cached.mid > 0L) {
            snapshot = cached
        } else {
            if (cached != null) snapshot = cached
            runTask { reload() }
        }
    }

    val connectedPlatformCount = remember(currentBiliUser, externalSessions, isDeepSeekConfigured) {
        var count = 0
        if (currentBiliUser != null) count++
        if (externalSessions[ExternalPlatform.NETEASE] != null) count++
        if (externalSessions[ExternalPlatform.QQ_MUSIC] != null) count++
        if (externalSessions[ExternalPlatform.KUGOU] != null) count++
        if (isDeepSeekConfigured) count++
        count
    }

    val cardShadow = if (palette.isDark) 0.dp else 10.dp
    val cardShape = RoundedCornerShape(26.dp)
    val heroShape = RoundedCornerShape(28.dp)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // 1. Stitch Top Navigation Bar: Back | 个人主页 | Sync + Settings
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MikuCircleActionButton(
                    palette = palette,
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    enabled = !busy,
                    onClick = onBack,
                )
                Text(
                    text = "个人主页",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 18.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = palette.textPrimary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MikuCircleActionButton(
                        palette = palette,
                        icon = Icons.Rounded.CloudSync,
                        contentDescription = "同步云端",
                        enabled = !busy,
                        loading = busy,
                        onClick = {
                            if (logged) {
                                runTask {
                                    reload()
                                    showInfo("已同步最新账号资料与云端心动歌单")
                                }
                            } else {
                                showAuthModal = true
                            }
                        },
                    )
                    MikuCircleActionButton(
                        palette = palette,
                        icon = Icons.Rounded.Settings,
                        contentDescription = "设置",
                        enabled = !busy,
                        onClick = onOpenSettings,
                    )
                }
            }

            if (message.isNotEmpty()) {
                MikuStatusBanner(palette = palette, message = message, isError = isError)
            }

            // 2. Stitch Hero Profile Card (Avatar + Name + MID + Edit + 4-Column Stats)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = if (palette.isDark) 0.dp else 12.dp,
                        shape = heroShape,
                        ambientColor = Color.Black.copy(alpha = 0.06f),
                        spotColor = Color.Black.copy(alpha = 0.07f),
                    )
                    .clip(heroShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                if (palette.isDark) palette.bgSurface else palette.accentSoft.copy(alpha = 0.32f),
                                palette.bgSurface,
                                palette.bgSurface,
                            ),
                        ),
                    )
                    .border(1.dp, palette.glassBorder, heroShape)
                    .padding(horizontal = 18.dp, vertical = 20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    val data = snapshot
                    if (logged && data != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .clickable(enabled = !busy) { showEditProfile = true },
                            ) {
                                MikuAvatarBadge(
                                    avatarPath = data.avatarPath,
                                    size = 66.dp,
                                    cornerRadius = 33.dp,
                                    palette = palette,
                                )
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .align(Alignment.BottomEnd)
                                        .clip(CircleShape)
                                        .background(palette.accentFill)
                                        .border(2.dp, palette.bgSurface, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CameraAlt,
                                        contentDescription = "更换头像",
                                        tint = palette.onAccentFill,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = data.nickname,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    ),
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(palette.accentSoft)
                                        .padding(horizontal = 9.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(palette.accent),
                                    )
                                    Text(
                                        text = "云端同步已连接",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = palette.roseChipText,
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(palette.bgElevated)
                                        .clickable {
                                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("MikuMiku MID", data.displayMid))
                                            showInfo("已复制 MID：${data.displayMid}")
                                        }
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Text(
                                        text = "MID · ${data.displayMid}",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = FontFamily.Monospace,
                                        ),
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "复制 MID",
                                        tint = palette.textMuted,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                onClick = { showEditProfile = true },
                                enabled = !busy,
                                shape = CircleShape,
                                color = palette.accentSoft,
                            ) {
                                Text(
                                    text = "编辑资料",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = palette.roseChipText,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                )
                            }
                        }
                    } else {
                        // Guest CTA Hero
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(CircleShape)
                                    .background(palette.accentSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "登录 MikuMiku 账号",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 17.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = "同步心动歌单、头像资料与专属 MID",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                                    color = palette.textSecondary,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = { showAuthModal = true },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.accentFill,
                                    contentColor = palette.onAccentFill,
                                ),
                                modifier = Modifier.height(38.dp),
                            ) {
                                Text(
                                    text = "去登录",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = palette.divider, thickness = 0.8.dp)

                    // 4-Column Stats Strip (exact Stitch design)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        ProfileStatColumn(
                            palette = palette,
                            value = (snapshot?.cloudAlgorithmProfileCount?.takeIf { it > 0 } ?: algoProfiles.size).toString(),
                            label = "算法方案",
                            onClick = onOpenAlgorithmCard,
                            modifier = Modifier.weight(1f),
                        )
                        ProfileStatColumn(
                            palette = palette,
                            value = (snapshot?.heartbeatTracks?.size ?: localFavorites.size).toString(),
                            label = "云端心动",
                            onClick = onOpenLikedPlaylist,
                            modifier = Modifier.weight(1f),
                        )
                        ProfileStatColumn(
                            palette = palette,
                            value = localPlaylists.size.toString(),
                            label = "自建歌单",
                            onClick = onOpenLocalPlaylists,
                            modifier = Modifier.weight(1f),
                        )
                        ProfileStatColumn(
                            palette = palette,
                            value = connectedPlatformCount.toString(),
                            label = "已绑平台",
                            onClick = {},
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // 3. Section: 多平台账号管理 (Unified Login & Account Manager)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "多平台账号管理",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = palette.textPrimary,
                )
                Text(
                    text = "统一管理各平台登录状态",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = palette.textMuted,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = cardShadow,
                        shape = cardShape,
                        ambientColor = Color.Black.copy(alpha = 0.05f),
                        spotColor = Color.Black.copy(alpha = 0.06f),
                    )
                    .clip(cardShape)
                    .background(palette.bgSurface)
                    .border(1.dp, palette.glassBorder, cardShape),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Row 1: Bilibili
                    PlatformAccountRow(
                        palette = palette,
                        icon = Icons.Rounded.LiveTv,
                        iconBg = if (palette.isDark) Color(0xFF331524) else Color(0xFFFCE8F0),
                        iconTint = Color(0xFFFB7299),
                        title = "哔哩哔哩",
                        subtitle = if (currentBiliUser != null) {
                            "已登录 · ${currentBiliUser.name}"
                        } else {
                            "视频、直播与 B 站收藏夹 · 未登录"
                        },
                        primaryLabel = if (currentBiliUser != null) "进入主页" else "去登录",
                        primaryHighlighted = currentBiliUser == null,
                        onPrimaryClick = {
                            if (currentBiliUser != null) onOpenBiliProfile() else onOpenBiliQrLogin()
                        },
                        secondaryLabel = if (currentBiliUser != null) "退出" else null,
                        onSecondaryClick = if (currentBiliUser != null) {
                            {
                                onLogoutBili()
                                showInfo("已退出哔哩哔哩账号")
                            }
                        } else null,
                    )
                    HorizontalDivider(
                        color = palette.divider,
                        thickness = 0.7.dp,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )

                    // Row 2: NetEase Cloud Music
                    val netease = externalSessions[ExternalPlatform.NETEASE]
                    PlatformAccountRow(
                        palette = palette,
                        icon = Icons.Rounded.MusicNote,
                        iconBg = if (palette.isDark) Color(0xFF36161B) else Color(0xFFFDECEC),
                        iconTint = Color(0xFFE63946),
                        title = "网易云音乐",
                        subtitle = if (netease != null) {
                            "已连接 · ${netease.nickname.ifBlank { netease.userId }}"
                        } else {
                            "歌单同步 · 未登录"
                        },
                        primaryLabel = if (netease != null) "管理" else "去登录",
                        primaryHighlighted = netease == null,
                        onPrimaryClick = { activeExternalPlatform = ExternalPlatform.NETEASE },
                        secondaryLabel = if (netease != null) "退出" else null,
                        onSecondaryClick = if (netease != null) {
                            {
                                externalAuthService.logout(ExternalPlatform.NETEASE)
                                showInfo("已退出网易云音乐账号")
                            }
                        } else null,
                    )
                    HorizontalDivider(
                        color = palette.divider,
                        thickness = 0.7.dp,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )

                    // Row 3: QQ Music
                    val qq = externalSessions[ExternalPlatform.QQ_MUSIC]
                    PlatformAccountRow(
                        palette = palette,
                        icon = Icons.Rounded.QueueMusic,
                        iconBg = if (palette.isDark) Color(0xFF142E24) else Color(0xFFE8F7F0),
                        iconTint = Color(0xFF16A34A),
                        title = "QQ 音乐",
                        subtitle = if (qq != null) {
                            "已连接 · ${qq.nickname.ifBlank { qq.userId }}"
                        } else {
                            "歌单同步 · 未登录"
                        },
                        primaryLabel = if (qq != null) "管理" else "去登录",
                        primaryHighlighted = qq == null,
                        onPrimaryClick = { activeExternalPlatform = ExternalPlatform.QQ_MUSIC },
                        secondaryLabel = if (qq != null) "退出" else null,
                        onSecondaryClick = if (qq != null) {
                            {
                                externalAuthService.logout(ExternalPlatform.QQ_MUSIC)
                                showInfo("已退出 QQ 音乐账号")
                            }
                        } else null,
                    )
                    HorizontalDivider(
                        color = palette.divider,
                        thickness = 0.7.dp,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )

                    // Row 4: KuGou Music
                    val kugou = externalSessions[ExternalPlatform.KUGOU]
                    PlatformAccountRow(
                        palette = palette,
                        icon = Icons.Rounded.Headphones,
                        iconBg = if (palette.isDark) Color(0xFF132638) else Color(0xFFE8F4FE),
                        iconTint = Color(0xFF2B95E8),
                        title = "酷狗音乐",
                        subtitle = if (kugou != null) {
                            "已连接 · ${kugou.nickname.ifBlank { kugou.userId }}"
                        } else {
                            "歌单同步 · 未登录"
                        },
                        primaryLabel = if (kugou != null) "管理" else "去登录",
                        primaryHighlighted = kugou == null,
                        onPrimaryClick = { activeExternalPlatform = ExternalPlatform.KUGOU },
                        secondaryLabel = if (kugou != null) "退出" else null,
                        onSecondaryClick = if (kugou != null) {
                            {
                                externalAuthService.logout(ExternalPlatform.KUGOU)
                                showInfo("已退出酷狗音乐账号")
                            }
                        } else null,
                    )
                    HorizontalDivider(
                        color = palette.divider,
                        thickness = 0.7.dp,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )

                    // Row 5: DeepSeek AI
                    PlatformAccountRow(
                        palette = palette,
                        icon = com.bilipure.music.ui.components.DeepSeekIcons.Whale,
                        iconBg = palette.accent.copy(alpha = if (palette.isDark) 0.16f else 0.12f),
                        iconTint = palette.accent,
                        title = "DeepSeek AI",
                        subtitle = if (isDeepSeekConfigured) {
                            "智能推荐与识词 · $deepSeekModelLabel"
                        } else {
                            "智能推荐与识词 · 未配置"
                        },
                        primaryLabel = "配置",
                        primaryHighlighted = !isDeepSeekConfigured,
                        onPrimaryClick = onOpenDeepSeekConfig,
                    )

                    // Bottom Web Community Quick-Login Strip
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.bgElevated.copy(alpha = if (palette.isDark) 0.55f else 0.65f))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "社区网页登录",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = palette.textSecondary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val webChips = listOf(
                                Triple("Reddit", "https://www.reddit.com/login/", "profile_reddit"),
                                Triple("Pixiv", "https://accounts.pixiv.net/login", "profile_pixiv"),
                                Triple("Pinterest", "https://www.pinterest.com/login/", "profile_pinterest"),
                                Triple("知乎", "https://www.zhihu.com/signin", "profile_zhihu"),
                            )
                            webChips.forEach { (label, url, tag) ->
                                Surface(
                                    onClick = { onOpenWebAccount("$label 登录", url, tag) },
                                    shape = CircleShape,
                                    color = palette.bgSurface,
                                    border = BorderStroke(0.8.dp, palette.glassBorder),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = palette.textPrimary,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Section: 云端数据与同步 (Cloud Heartbeat Playlist + Cloud Favorites)
            val data = snapshot
            if (logged && data != null) {
                Text(
                    text = "云端数据与同步",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = palette.textPrimary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )

                // Algorithm Recommendation Platform Data Cloud Sync Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(cardShadow, cardShape, ambientColor = Color.Black.copy(alpha = 0.05f))
                        .clip(cardShape)
                        .background(palette.bgSurface)
                        .border(1.dp, palette.glassBorder, cardShape)
                        .padding(18.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (palette.isDark) Color(0xFF201A38) else Color(0xFFF0ECFE)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = Color(0xFF7C5CFC),
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "算法推荐云同步",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = if (data.hasCloudRecommendationConfig) {
                                        "自动同步已开启 ·「${activeAlgoProfile.name}」· 云端 ${data.cloudAlgorithmProfileCount} 套"
                                    } else {
                                        "自动同步已开启 · 修改算法后自动备份云端"
                                    },
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Surface(
                                onClick = onOpenAlgorithmCard,
                                shape = CircleShape,
                                color = palette.bgElevated,
                            ) {
                                Text(
                                    text = "去调教",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = palette.textSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = {
                                    runTask {
                                        val json = withContext(Dispatchers.IO) {
                                            RecommendationProfileStore.exportCloudStateJson(ctx)
                                        }
                                        snapshot = withContext(Dispatchers.IO) {
                                            MikuSession.syncRecommendationConfig(ctx, json)
                                        }
                                        showInfo("已将本机 ${algoProfiles.size} 套算法推荐与平台权重保存到云端")
                                    }
                                },
                                enabled = !busy,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.accentFill,
                                    contentColor = palette.onAccentFill,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                            ) {
                                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("保存算法到云端", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            Surface(
                                onClick = {
                                    if (!data.hasCloudRecommendationConfig) {
                                        showErr("云端尚未保存算法配置，可先上传本机算法数据")
                                    } else {
                                        runTask {
                                            val count = withContext(Dispatchers.IO) {
                                                RecommendationProfileStore.importCloudStateJson(ctx, data.recommendationConfigJson)
                                            }
                                            showInfo("已从云端恢复 $count 套算法方案及平台权重到本机")
                                        }
                                    }
                                },
                                enabled = !busy && data.hasCloudRecommendationConfig,
                                shape = CircleShape,
                                color = if (!busy && data.hasCloudRecommendationConfig) palette.accentSoft else palette.bgElevated,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.CloudDownload,
                                        contentDescription = null,
                                        tint = if (data.hasCloudRecommendationConfig) palette.roseChipText else palette.textMuted,
                                        modifier = Modifier.size(17.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "恢复到本机",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (data.hasCloudRecommendationConfig) palette.roseChipText else palette.textMuted,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                // Cloud Heartbeat Playlist Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(cardShadow, cardShape, ambientColor = Color.Black.copy(alpha = 0.05f))
                        .clip(cardShape)
                        .background(palette.bgSurface)
                        .border(1.dp, palette.glassBorder, cardShape)
                        .padding(18.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.accentSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Favorite,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "云端心动歌单",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = "自动同步已开启 · 本机 ${localFavorites.size} 首 · 云端 ${data.heartbeatTracks.size} 首",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                                    color = palette.textSecondary,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = {
                                    val toUpload = localFavorites.mapNotNull { it.toCloudTrack() }
                                    runTask {
                                        snapshot = withContext(Dispatchers.IO) {
                                            MikuSession.syncHeartbeatPlaylist(ctx, toUpload)
                                        }
                                        showInfo("已将本机 ${toUpload.size} 首心动歌单保存到云端")
                                    }
                                },
                                enabled = !busy,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.accentFill,
                                    contentColor = palette.onAccentFill,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                            ) {
                                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("保存到云端", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            Surface(
                                onClick = {
                                    val repo = biliApp?.libraryRepository
                                    val cloudTracks = data.heartbeatTracks
                                    if (repo == null) {
                                        showErr("本地曲库未就绪")
                                    } else if (cloudTracks.isEmpty()) {
                                        showErr("云端心动歌单当前为空")
                                    } else {
                                        runTask {
                                            val converted = cloudTracks.mapNotNull { it.toLocalTrack() }
                                            val added = repo.importFavorites(converted)
                                            val skipped = (converted.size - added).coerceAtLeast(0)
                                            showInfo(
                                                if (added > 0) "已恢复 $added 首到本机红心歌单" + if (skipped > 0) "（跳过 $skipped 首已有）" else ""
                                                else "云端 ${converted.size} 首歌曲均已在本机红心歌单中"
                                            )
                                        }
                                    }
                                },
                                enabled = !busy && data.heartbeatTracks.isNotEmpty(),
                                shape = CircleShape,
                                color = if (!busy && data.heartbeatTracks.isNotEmpty()) palette.accentSoft else palette.bgElevated,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.CloudDownload,
                                        contentDescription = null,
                                        tint = if (data.heartbeatTracks.isNotEmpty()) palette.roseChipText else palette.textMuted,
                                        modifier = Modifier.size(17.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "恢复到本机",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (data.heartbeatTracks.isNotEmpty()) palette.roseChipText else palette.textMuted,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        if (data.heartbeatTracks.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { expandHeartbeatPreview = !expandHeartbeatPreview }
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (expandHeartbeatPreview) "收起云端曲目" else "查看云端心动歌单（${data.heartbeatTracks.size} 首）",
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp),
                                    color = palette.textSecondary,
                                )
                                Icon(
                                    imageVector = if (expandHeartbeatPreview) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = palette.textMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            if (expandHeartbeatPreview) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(palette.bgElevated)
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    data.heartbeatTracks.take(25).forEachIndexed { idx, item ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Text(
                                                text = "${idx + 1}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                                color = palette.textMuted,
                                                modifier = Modifier.width(22.dp),
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.title.ifBlank { item.trackId },
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = palette.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = listOfNotNull(
                                                        item.artist.takeIf { it.isNotBlank() },
                                                        item.trackId,
                                                    ).joinToString(" · "),
                                                    style = MaterialTheme.typography.labelSmall,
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
                }

                // 5. Subtle Centered Bottom Logout Button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "退出 MikuMiku 账号",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = palette.textMuted,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = !busy) {
                                runTask {
                                    val ok = withContext(Dispatchers.IO) { MikuSession.logout(ctx) }
                                    showInfo(
                                        (if (ok) "已安全退出 MikuMiku 账号" else "仅本机退出，服务端未确认") +
                                            "，已签发凭证到期前仍可能有效"
                                    )
                                }
                            }
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
            }

            // Feature Introduction Replay Card (always accessible for both signed-in & guest users!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
                    .shadow(cardShadow, cardShape, ambientColor = Color.Black.copy(alpha = 0.05f))
                    .clip(cardShape)
                    .background(palette.bgSurface)
                    .border(1.dp, palette.glassBorder, cardShape)
                    .clickable { onOpenFeatureIntro() }
                    .padding(horizontal = 18.dp, vertical = 15.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "功能介绍",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "重新查看 MikuMiku 5 页核心亮点介绍卡片",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.accentSoft)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "查看",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.roseChipText,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = palette.roseChipText,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }

        // MikuMiku Auth Modal (Sign In / Sign Up / Forgot Password)
        if (showAuthModal) {
            MikuAccountModal(
                track = currentTrack,
                pickingAvatar = pickingAvatar,
                pickedAvatarNonce = pickedAvatarNonce,
                pickedAvatarData = pickedAvatarData,
                pickedAvatarError = pickedAvatarError,
                onLaunchAvatarPicker = {
                    pickedAvatarError = ""
                    avatarPicker.launch("image/*")
                },
                onDismiss = {
                    showAuthModal = false
                    scope.launch {
                        val (active, cached) = withContext(Dispatchers.IO) {
                            val isActive = MikuSession.active(ctx)
                            val snap = if (isActive) MikuSession.cachedSnapshot(ctx) else null
                            isActive to snap
                        }
                        logged = active
                        snapshot = cached
                    }
                },
            )
        }

        // Edit Profile Modal (Avatar + Nickname + Read-only MID)
        val editData = snapshot
        if (showEditProfile && editData != null) {
            MikuEditProfileDialog(
                palette = palette,
                snapshot = editData,
                busy = busy,
                picking = pickingAvatar,
                pickedAvatarNonce = pickedAvatarNonce,
                pickedAvatarData = pickedAvatarData,
                pickedAvatarError = pickedAvatarError,
                onLaunchAvatarPicker = {
                    pickedAvatarError = ""
                    avatarPicker.launch("image/*")
                },
                onDismiss = { if (!busy && !pickingAvatar) showEditProfile = false },
                onSave = { nextNick, nextAvatar ->
                    runTask {
                        snapshot = withContext(Dispatchers.IO) {
                            MikuSession.updateProfile(ctx, nextNick, nextAvatar)
                        }
                        showEditProfile = false
                        showInfo("已保存个人资料并同步至云端")
                    }
                },
            )
        }

        // Interactive Circular Avatar Cropper
        pendingCropUri?.let { cropUri ->
            MikuAvatarCropDialog(
                uri = cropUri,
                palette = palette,
                onCancel = { pendingCropUri = null },
                onCropped = { dataUri ->
                    pickedAvatarData = dataUri
                    pickedAvatarError = ""
                    pickedAvatarNonce += 1
                    pendingCropUri = null
                },
                onError = { err ->
                    pickedAvatarError = err
                    pickedAvatarNonce += 1
                    pendingCropUri = null
                },
            )
        }

        // External Music Platform QR Login / Account Management Sheet (NetEase / QQ Music / KuGou)
        activeExternalPlatform?.let { plat ->
            ExternalAccountSyncSheet(
                platform = plat,
                authService = externalAuthService,
                onStartMultiSync = { selectedPlaylists, session ->
                    onStartExternalMultiSync(selectedPlaylists, session)
                    activeExternalPlatform = null
                    showInfo("已开始同步 ${selectedPlaylists.size} 个${plat.label}歌单")
                },
                onDismiss = { activeExternalPlatform = null },
            )
        }
    }
}

@Composable
private fun ProfileStatColumn(
    palette: BiliPurePalette,
    value: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
            ),
            color = palette.textPrimary,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = palette.textSecondary,
        )
    }
}

@Composable
private fun PlatformAccountRow(
    palette: BiliPurePalette,
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    primaryLabel: String,
    primaryHighlighted: Boolean,
    onPrimaryClick: () -> Unit,
    secondaryLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPrimaryClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onPrimaryClick,
                shape = CircleShape,
                color = if (primaryHighlighted) palette.accentSoft else palette.bgElevated,
            ) {
                Text(
                    text = primaryLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = if (primaryHighlighted) palette.roseChipText else palette.textPrimary,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                )
            }
            if (secondaryLabel != null && onSecondaryClick != null) {
                Surface(
                    onClick = onSecondaryClick,
                    shape = CircleShape,
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, palette.divider),
                ) {
                    Text(
                        text = secondaryLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = palette.textSecondary,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}
