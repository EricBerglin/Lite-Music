package com.bilipure.music.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bilipure.music.R
import com.bilipure.music.core.update.UpdatePackageVariant
import com.bilipure.music.core.update.UpdateSourcePreference
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.AudioQuality
import com.bilipure.music.domain.model.BiliUser
import com.bilipure.music.domain.model.EqPreset
import com.bilipure.music.domain.model.PlayerStyle
import com.bilipure.music.ui.components.CoverArtwork
import com.bilipure.music.ui.components.DeepSeekAnimeBadge
import com.bilipure.music.ui.components.FrostedCard
import com.bilipure.music.ui.components.QualityBadge
import com.bilipure.music.ui.components.saveCustomSplashImage
import java.io.File
import com.bilipure.music.ui.theme.AppLanguage
import com.bilipure.music.ui.theme.AppThemeId
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.comicHardShadow
import com.bilipure.music.ui.theme.localizedDesc
import com.bilipure.music.ui.theme.localizedLabel
import com.bilipure.music.ui.theme.localizedName
import com.bilipure.music.ui.theme.localizedSubtitle
import com.bilipure.music.ui.theme.paletteFor
import com.bilipure.music.ui.theme.pressableScale
import com.bilipure.music.ui.theme.tr

/**
 * Redesigned 「设置」Screen matching the clean grouped-card reference aesthetic:
 * - Compact header ("设置" + "Major Music 1.0.0 · Android")
 * - Unified rounded grouped cards with 40dp tinted square icons, crisp Switch toggles,
 *   3-dot theme preview selector, compact picker sheets, and functional data/about dialogs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentTheme: AppThemeId,
    currentLanguage: AppLanguage,
    currentPlayerStyle: PlayerStyle,
    currentUser: BiliUser?,
    isDeepSeekConfigured: Boolean,
    deepSeekModelLabel: String,
    preferredQuality: AudioQuality,
    autoPlayNext: Boolean,
    cleanTitleEnabled: Boolean,
    volumeHapticEnabled: Boolean = true,
    seekHapticEnabled: Boolean = true,
    ambientBgEnabled: Boolean,
    glassEffectEnabled: Boolean,
    splashDurationMs: Int,
    splashCustomImagePath: String,
    splashCustomSlogan: String,
    splashShowLogo: Boolean,
    splashShowSlogan: Boolean,
    splashHapticEnabled: Boolean,
    showLyricTranslation: Boolean,
    autoAiLyrics: Boolean,
    eqEnabled: Boolean,
    eqPreset: EqPreset,
    sleepTimerRemainingSec: Int,
    offlineSizeBytes: Long,
    offlineCount: Int,
    streamCacheBytes: Long = 0L,
    streamCacheCount: Int = 0,
    streamCacheLimitMb: Int = 500,
    historyCount: Int,
    aiTasteSummary: String?,
    isAiCurating: Boolean,
    bottomContentPadding: PaddingValues,
    onOpenThemeSwitcher: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectPlayerStyle: (PlayerStyle) -> Unit,
    onSelectQuality: (AudioQuality) -> Unit,
    onToggleAutoPlayNext: (Boolean) -> Unit,
    onToggleCleanTitle: (Boolean) -> Unit,
    onToggleVolumeHaptic: (Boolean) -> Unit = {},
    onToggleSeekHaptic: (Boolean) -> Unit = {},
    onToggleAmbientBg: (Boolean) -> Unit,
    onToggleGlassEffect: (Boolean) -> Unit,
    onUpdateSplashDuration: (Int) -> Unit,
    onUpdateSplashImagePath: (String) -> Unit,
    onUpdateSplashSlogan: (String) -> Unit,
    onToggleSplashShowLogo: (Boolean) -> Unit,
    onToggleSplashShowSlogan: (Boolean) -> Unit,
    onToggleSplashHaptic: (Boolean) -> Unit,
    onPreviewSplash: () -> Unit,
    onToggleLyricTranslation: (Boolean) -> Unit,
    onToggleAutoAiLyrics: (Boolean) -> Unit,
    onOpenDeepSeekConfig: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenOffline: () -> Unit,
    onRebuildTasteProfile: () -> Unit,
    onOpenQrLogin: () -> Unit,
    onLogout: () -> Unit,
    onClearOfflineCache: () -> Unit,
    onUpdateStreamCacheLimitMb: (Int) -> Unit = {},
    onClearStreamCache: () -> Unit = {},
    onClearLyricsCache: () -> Unit,
    onClearHistory: () -> Unit,
    onClearSearchHistory: () -> Unit,
    smartPreloadEnabled: Boolean = true,
    backgroundPreloadEnabled: Boolean = true,
    preloadWifiOnly: Boolean = true,
    preloadPauseOnLowBattery: Boolean = true,
    backgroundPreloadIntervalHours: Int = 2,
    reserveCacheBytes: Long = 0L,
    reserveCacheSummary: String = "",
    onToggleSmartPreload: (Boolean) -> Unit = {},
    onToggleBackgroundPreload: (Boolean) -> Unit = {},
    onTogglePreloadWifiOnly: (Boolean) -> Unit = {},
    onTogglePreloadLowBattery: (Boolean) -> Unit = {},
    onSelectBackgroundPreloadIntervalHours: (Int) -> Unit = {},
    onRefreshReserveStats: () -> Unit = {},
    onClearReserveCache: () -> Unit = {},
    currentVersionDisplay: String = "v1.2.0",
    updateAvailableVersion: String? = null,
    isInAppUpdateEnabled: Boolean = false,
    autoUpdateCheckEnabled: Boolean = true,
    updateSourcePreference: UpdateSourcePreference = UpdateSourcePreference.AUTO,
    updatePackageVariant: UpdatePackageVariant = UpdatePackageVariant.LITE,
    ignoredUpdateVersionCode: Long = 0L,
    onToggleAutoUpdateCheck: (Boolean) -> Unit = {},
    onSelectUpdateSource: (UpdateSourcePreference) -> Unit = {},
    onSelectUpdateVariant: (UpdatePackageVariant) -> Unit = {},
    onClearIgnoredUpdateVersion: () -> Unit = {},
    onOpenGitHubReleasesPage: () -> Unit = {},
    onCheckForUpdate: () -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current

    var showQualitySheet by remember { mutableStateOf(false) }
    var showStreamCacheSheet by remember { mutableStateOf(false) }
    var showPlayerStyleSheet by remember { mutableStateOf(false) }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showSplashSheet by remember { mutableStateOf(false) }
    var showDataSheet by remember { mutableStateOf(false) }
    var showPreloadIntervalSheet by remember { mutableStateOf(false) }
    var showReserveCacheDialog by remember { mutableStateOf(false) }
    var showUpdateSourceSheet by remember { mutableStateOf(false) }
    var showUpdateVariantSheet by remember { mutableStateOf(false) }
    var showTasteDialog by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var infoDialogType by remember { mutableStateOf<SettingsInfoDialogType?>(null) }

    val splashUpdatedToast = tr("已更新自定义开屏壁纸", "Custom splash image updated")
    val splashFailedToast = tr("读取图片失败，请换一张重试", "Failed to load image, please try another")
    val splashImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            val savedPath = saveCustomSplashImage(context, uri, splashCustomImagePath)
            if (savedPath != null) {
                onUpdateSplashImagePath(savedPath)
                Toast.makeText(context, splashUpdatedToast, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, splashFailedToast, Toast.LENGTH_SHORT).show()
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 26.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Header: Pure White Card -> Left circular back button, Right bold deep-black 「设置」 (NO subtitle!)
        item {
            if (palette.isPureWhiteCard && onBack != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val backShape = if (palette.isComicCard) RoundedCornerShape(3.dp) else CircleShape
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .pressableScale()
                            .then(
                                if (palette.isComicCard) {
                                    Modifier.comicHardShadow(palette, offsetX = 3.dp, offsetY = 3.dp, cornerRadius = 3.dp)
                                } else {
                                    Modifier.shadow(6.dp, backShape, ambientColor = Color(0x14111216))
                                }
                            )
                            .clip(backShape)
                            .background(palette.bgSurface)
                            .then(
                                if (palette.isComicCard) Modifier.border(2.dp, palette.comicBorder, backShape) else Modifier
                            )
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
                        text = tr("设置", "Settings"),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-0.3).sp,
                            shadow = Shadow(
                                color = if (palette.isDark) palette.textPrimary else Color.Black,
                                offset = Offset(0.75f, 0.35f),
                                blurRadius = 0.6f,
                            ),
                        ),
                        color = if (palette.isDark) palette.textPrimary else Color.Black,
                        modifier = Modifier.padding(end = 14.dp),
                    )
                }
            } else {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        text = tr("设置", "Settings"),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                        color = palette.textPrimary,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "MikuMiku $currentVersionDisplay · Android",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = palette.textMuted,
                    )
                }
            }
        }

        // Section 1: 账号与 AI (Hidden in Pure White Card because Mine already holds Account + Logout + DeepSeek AI!)
        if (!palette.isPureWhiteCard) {
            item {
            SettingsGroupSection(title = tr("账号与 AI", "Account & AI")) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { if (currentUser == null) onOpenQrLogin() }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (currentUser != null) {
                        // Circular 48dp avatar with rose ring + vibrant rose status dot at bottom-right
                        Box(modifier = Modifier.size(50.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .align(Alignment.Center)
                                    .clip(CircleShape)
                                    .border(
                                        width = 1.6.dp,
                                        color = if (palette.isDark) palette.accent.copy(alpha = 0.55f) else palette.accent.copy(alpha = 0.45f),
                                        shape = CircleShape,
                                    )
                                    .padding(2.dp),
                            ) {
                                CoverArtwork(
                                    url = currentUser.avatarUrl,
                                    cornerRadius = 22.dp,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .align(Alignment.BottomEnd)
                                    .clip(CircleShape)
                                    .background(palette.accent)
                                    .border(1.8.dp, palette.bgSurface, CircleShape),
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Text(
                                    text = currentUser.name,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.5.sp,
                                    ),
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (currentUser.isVip) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(palette.accentSoft)
                                            .border(
                                                0.7.dp,
                                                palette.accent.copy(alpha = 0.35f),
                                                RoundedCornerShape(12.dp),
                                            )
                                            .padding(horizontal = 9.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = currentUser.vipLabel.ifBlank { tr("大会员", "VIP") },
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 10.5.sp,
                                            ),
                                            color = if (palette.isDark) palette.roseChipText else palette.accent,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = tr("UID ${currentUser.mid} · 已同步收藏与高品权限", "UID ${currentUser.mid} · Synced & Hi-Res ready"),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        // Sleek dark capsule "退出" button matching Fig 2
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.bgElevated)
                                .border(0.7.dp, palette.glassBorder, RoundedCornerShape(50))
                                .clickable(onClick = { showLogoutConfirm = true })
                                .padding(horizontal = 15.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tr("退出", "Sign out"),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp,
                                ),
                                color = if (palette.isDark) Color(0xFFD5D9E6) else palette.danger,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    } else {
                        SettingsIconBadge(Icons.Rounded.QrCode2)
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("哔哩哔哩账号", "Bilibili Account"),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp),
                                color = palette.textPrimary,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tr("扫码同步收藏夹与无损音质权限", "Scan QR to sync favorites & Hi-Res audio"),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                                color = palette.textMuted,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.accentSoft)
                                .border(0.7.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .padding(horizontal = 13.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = tr("去登录", "Sign in"),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.roseChipText,
                            )
                        }
                    }
                }

                HorizontalDivider(
                    color = palette.divider.copy(alpha = 0.65f),
                    thickness = 0.6.dp,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenDeepSeekConfig)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DeepSeekAnimeBadge(size = 44.dp, cornerRadius = 13.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("DeepSeek AI 引擎", "DeepSeek AI Engine"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (isDeepSeekConfigured) {
                                tr("已连接 · 支持首页推荐、歌单匹配与 AI 识词", "Connected · Curation, matching & AI lyrics")
                            } else {
                                tr("配置 API Key 启用 V4 Flash / V4 Pro 智能引擎", "Add API Key for V4 Flash / V4 Pro AI")
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                            color = palette.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isDeepSeekConfigured) deepSeekModelLabel else tr("未配置", "Not set"),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                        ),
                        color = if (isDeepSeekConfigured) palette.roseChipText else palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = if (isDeepSeekConfigured) palette.roseChipText.copy(alpha = 0.85f) else palette.textMuted.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        }

        // Section 2: 播放
        item {
            SettingsGroupSection(title = tr("播放", "Playback")) {
                SettingsSwitchRow(
                    icon = Icons.Rounded.PlayArrow,
                    title = tr("自动播放下一首", "Auto-Play Next"),
                    subtitle = tr("当前歌曲播完后自动衔接下一首曲目", "Continue smoothly to the next queued track"),
                    checked = autoPlayNext,
                    onCheckedChange = onToggleAutoPlayNext,
                )
                SettingsSelectorRow(
                    icon = Icons.Rounded.HighQuality,
                    title = tr("首选 DASH 音质", "Audio Quality"),
                    subtitle = preferredQuality.localizedDesc(),
                    valueLabel = preferredQuality.shortLabel,
                    onClick = { showQualitySheet = true },
                )
                SettingsNavRow(
                    icon = Icons.Rounded.GraphicEq,
                    title = tr("均衡器 EQ 音效", "Equalizer (EQ)"),
                    subtitle = if (eqEnabled) {
                        tr("当前预设：${eqPreset.localizedLabel()}", "Preset: ${eqPreset.localizedLabel()}")
                    } else {
                        tr("原声直出 · 支持 5 段硬件声学调校", "Direct · 5-band acoustic EQ")
                    },
                    trailingText = if (eqEnabled) tr("已开启", "On") else tr("关闭", "Off"),
                    trailingHighlight = eqEnabled,
                    onClick = onOpenEqualizer,
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Bedtime,
                    title = tr("睡眠定时", "Sleep Timer"),
                    subtitle = if (sleepTimerRemainingSec > 0) {
                        tr("倒计时结束后自动暂停播放", "Playback pauses when countdown ends")
                    } else {
                        tr("设定入睡自动停止时间", "Automatically pause playback after a duration")
                    },
                    trailingText = if (sleepTimerRemainingSec > 0) Formatters.formatDurationSec(sleepTimerRemainingSec) else tr("关闭", "Off"),
                    trailingHighlight = sleepTimerRemainingSec > 0,
                    onClick = onOpenSleepTimer,
                )
                SettingsSwitchRow(
                    icon = Icons.Rounded.AutoFixHigh,
                    title = tr("智能歌名清洗", "Smart Title Cleaner"),
                    subtitle = tr("自动去除【MV】【4K】【中字】等冗余标签", "Strip [MV], [4K], and noisy tags automatically"),
                    checked = cleanTitleEnabled,
                    onCheckedChange = onToggleCleanTitle,
                )
                SettingsSwitchRow(
                    icon = Icons.Rounded.Vibration,
                    title = tr("音量条渐强触感", "Progressive Volume Haptics"),
                    subtitle = tr("拉动音量条时随音量细腻缓和、逐渐增强震感", "Velvety haptics scaling smoothly with volume"),
                    checked = volumeHapticEnabled,
                    onCheckedChange = onToggleVolumeHaptic,
                )
                SettingsSwitchRow(
                    icon = Icons.Rounded.LinearScale,
                    title = tr("进度条匀称触感", "Uniform Seek Bar Haptics"),
                    subtitle = tr("拖动播放进度条时提供匀称一致的机械刻度震感", "Steady, uniform tactile ticks while scrubbing"),
                    checked = seekHapticEnabled,
                    onCheckedChange = onToggleSeekHaptic,
                )
                val isBatteryUnrestricted = remember(context) {
                    runCatching {
                        val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
                        pm?.isIgnoringBatteryOptimizations(context.packageName) == true
                    }.getOrDefault(false)
                }
                SettingsNavRow(
                    icon = Icons.Rounded.BatteryChargingFull,
                    title = tr("息屏后台播放保活", "Screen-Off Playback Keep-Alive"),
                    subtitle = tr(
                        "已开启整首与下一首本地预缓存；点此将系统省电策略设为「无限制」",
                        "Full-track & next-track cache active; tap to set battery to Unrestricted",
                    ),
                    trailingText = if (isBatteryUnrestricted) tr("无限制", "Unrestricted") else tr("去设置", "Configure"),
                    trailingHighlight = isBatteryUnrestricted,
                    onClick = {
                        val opened = runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    android.net.Uri.parse("package:${context.packageName}"),
                                ).apply { addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK) }
                            )
                            true
                        }.getOrDefault(false)
                        if (!opened) {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                        .apply { addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK) }
                                )
                            }
                        }
                    },
                )
            }
        }

        // Section 3: 外观
        item {
            val activeThemePalette = paletteFor(currentTheme)
            SettingsGroupSection(title = tr("外观", "Appearance")) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenThemeSwitcher)
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingsIconBadge(Icons.Rounded.Palette)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("主题", "Theme"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp),
                            color = palette.textPrimary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = currentTheme.localizedSubtitle(),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                            color = palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(activeThemePalette.accent),
                        )
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(activeThemePalette.textPrimary.copy(alpha = 0.85f)),
                        )
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(activeThemePalette.accentSecondary),
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = currentTheme.localizedName(),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Icon(
                            imageVector = Icons.Rounded.UnfoldMore,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }

                // Language Switcher Row (简体中文 / English)
                SettingsSelectorRow(
                    icon = Icons.Rounded.Language,
                    title = tr("语言", "Language"),
                    subtitle = tr("切换简体中文或全英文界面", "Switch between Chinese and full English UI"),
                    valueLabel = currentLanguage.displayName,
                    onClick = { showLanguageSheet = true },
                )

                SettingsSelectorRow(
                    icon = Icons.Rounded.Album,
                    title = tr("播放页样式", "Player Style"),
                    subtitle = currentPlayerStyle.localizedSubtitle(),
                    valueLabel = currentPlayerStyle.localizedName(),
                    onClick = { showPlayerStyleSheet = true },
                )

                // Custom Splash Screen Studio Row
                val hasCustomSplash = remember(splashCustomImagePath) {
                    splashCustomImagePath.isNotBlank() && File(splashCustomImagePath).exists()
                }
                val secStr = String.format("%.1fs", splashDurationMs / 1000f)
                SettingsNavRow(
                    icon = Icons.Rounded.Image,
                    title = tr("自定义开屏画面", "Splash Screen"),
                    subtitle = tr(
                        "自定义开屏壁纸、底部标语、停留时长与振动反馈",
                        "Custom wallpaper, slogan, hold time & haptics",
                    ),
                    trailingText = if (hasCustomSplash) {
                        tr("自定义 · $secStr", "Custom · $secStr")
                    } else {
                        tr("默认 · $secStr", "Default · $secStr")
                    },
                    trailingHighlight = hasCustomSplash,
                    onClick = { showSplashSheet = true },
                )

                SettingsSwitchRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = tr("流体背景效果", "Ambient Top Glow"),
                    subtitle = tr("为页面顶部启用主题流光氛围背景", "Enable atmospheric gradient glow at top"),
                    checked = ambientBgEnabled,
                    onCheckedChange = onToggleAmbientBg,
                )

                SettingsSwitchRow(
                    icon = Icons.Rounded.BlurOn,
                    title = tr("毛玻璃效果", "Frosted Glass UI"),
                    subtitle = tr("为迷你播放器与悬浮底栏启用通透毛玻璃", "Enable translucent glass on mini-player & dock"),
                    checked = glassEffectEnabled,
                    onCheckedChange = onToggleGlassEffect,
                )
            }
        }

        // Section 4: 歌词
        item {
            SettingsGroupSection(title = tr("歌词", "Lyrics")) {
                SettingsSwitchRow(
                    icon = Icons.Rounded.Translate,
                    title = tr("显示歌词翻译", "Lyric Translations"),
                    subtitle = tr("播放外语歌曲时自动加载双语中文译文", "Automatically show bilingual translations"),
                    checked = showLyricTranslation,
                    onCheckedChange = onToggleLyricTranslation,
                )
                SettingsSwitchRow(
                    icon = Icons.Rounded.Lyrics,
                    title = tr("无歌词自动 AI 识词", "Auto AI Lyrics"),
                    subtitle = tr("常规匹配失败时自动由 DeepSeek 识别原曲名检索", "Identify track with DeepSeek when lyrics miss"),
                    checked = autoAiLyrics,
                    onCheckedChange = onToggleAutoAiLyrics,
                )
            }
        }

        // Section 4.5: 智能预加载
        item {
            SettingsGroupSection(title = tr("智能预加载", "Smart Preload")) {
                SettingsSwitchRow(
                    icon = Icons.Rounded.Bolt,
                    title = tr("智能内容储备", "Smart Content Reserve"),
                    subtitle = tr(
                        "本地持久化储备帖子、视频与歌单，刷新秒出不白屏",
                        "Persist posts, videos & music pools locally for instant refresh",
                    ),
                    checked = smartPreloadEnabled,
                    onCheckedChange = onToggleSmartPreload,
                )
                SettingsSwitchRow(
                    icon = Icons.Rounded.CloudSync,
                    title = tr("允许后台定时补充", "Background Scheduled Refill"),
                    subtitle = tr(
                        "退到后台后按系统省电策略低频补充库存（不调用付费 AI）",
                        "Low-frequency WorkManager refills in background (no paid AI)",
                    ),
                    checked = backgroundPreloadEnabled && smartPreloadEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && !smartPreloadEnabled) onToggleSmartPreload(true)
                        onToggleBackgroundPreload(enabled)
                    },
                )
                SettingsSwitchRow(
                    icon = Icons.Rounded.Wifi,
                    title = tr("后台仅 Wi-Fi 或非计费网络", "Wi-Fi / Unmetered Only"),
                    subtitle = tr(
                        "避免在移动流量下执行后台定时内容补充",
                        "Skip background scheduled refills on metered mobile data",
                    ),
                    checked = preloadWifiOnly,
                    onCheckedChange = onTogglePreloadWifiOnly,
                )
                SettingsSwitchRow(
                    icon = Icons.Rounded.BatterySaver,
                    title = tr("低电量暂停预加载", "Pause on Low Battery"),
                    subtitle = tr(
                        "电量低或开启省电模式时自动暂停后台预加载",
                        "Automatically pause background preloading when battery is low",
                    ),
                    checked = preloadPauseOnLowBattery,
                    onCheckedChange = onTogglePreloadLowBattery,
                )
                SettingsSelectorRow(
                    icon = Icons.Rounded.Schedule,
                    title = tr("后台更新频率", "Background Refill Interval"),
                    subtitle = tr(
                        "遵守 Android 15 / HyperOS 省电调度，间隔越长越省电",
                        "Respects OS power limits; longer intervals save more battery",
                    ),
                    valueLabel = tr("每 ${backgroundPreloadIntervalHours} 小时", "Every ${backgroundPreloadIntervalHours}h"),
                    onClick = { showPreloadIntervalSheet = true },
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Storage,
                    title = tr("推荐内容储备缓存", "Recommendation Reserve Cache"),
                    subtitle = if (reserveCacheSummary.isNotBlank()) {
                        reserveCacheSummary
                    } else {
                        tr(
                            "已占用 ${Formatters.formatFileSize(reserveCacheBytes)} · 点击查看或清空（不影响收藏与历史）",
                            "Using ${Formatters.formatFileSize(reserveCacheBytes)} · Tap to inspect or clear safely",
                        )
                    },
                    trailingText = Formatters.formatFileSize(reserveCacheBytes),
                    onClick = {
                        onRefreshReserveStats()
                        showReserveCacheDialog = true
                    },
                )
            }
        }

        // Section 5: 数据
        item {
            SettingsGroupSection(title = tr("数据", "Storage & Data")) {
                val limitLabel = formatCacheLimitMb(streamCacheLimitMb)
                val limitBytes = streamCacheLimitMb.toLong() * 1024L * 1024L
                val isCacheFull = limitBytes > 0L && streamCacheBytes >= limitBytes
                SettingsNavRow(
                    icon = Icons.Rounded.Storage,
                    title = tr("听歌自动缓存空间", "Auto-Cache Storage Limit"),
                    subtitle = if (streamCacheLimitMb <= 0) {
                        tr("已关闭自动缓存 · 仅在线流式播放", "Auto-cache disabled · Online streaming only")
                    } else if (isCacheFull) {
                        tr(
                            "已满（${Formatters.formatFileSize(streamCacheBytes)} / $limitLabel · $streamCacheCount 首）· 新歌不再缓存",
                            "Full (${Formatters.formatFileSize(streamCacheBytes)} / $limitLabel · $streamCacheCount tracks)",
                        )
                    } else {
                        tr(
                            "听过的歌自动缓存秒播 · 已用 ${Formatters.formatFileSize(streamCacheBytes)} / $limitLabel（$streamCacheCount 首）",
                            "Played tracks auto-cached · ${Formatters.formatFileSize(streamCacheBytes)} / $limitLabel ($streamCacheCount tracks)",
                        )
                    },
                    trailingText = if (isCacheFull) tr("已满", "Full") else limitLabel,
                    trailingHighlight = isCacheFull || streamCacheLimitMb > 0,
                    onClick = { showStreamCacheSheet = true },
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Download,
                    title = tr("缓存音乐", "Cached Music"),
                    subtitle = if (offlineCount > 0) {
                        tr(
                            "已缓存 $offlineCount 首 · 占用 ${Formatters.formatFileSize(offlineSizeBytes)} · 按时间排序",
                            "$offlineCount tracks · ${Formatters.formatFileSize(offlineSizeBytes)} · Sorted by time",
                        )
                    } else {
                        tr("查看听歌自动缓存的所有音乐，支持按时间查看与单首删除", "Browse auto-cached songs sorted by time & manage storage")
                    },
                    onClick = onOpenOffline,
                )
                SettingsNavRow(
                    icon = Icons.Rounded.AutoGraph,
                    title = tr("音乐画像", "AI Taste Profile"),
                    subtitle = aiTasteSummary?.takeIf { it.isNotBlank() }
                        ?: tr("口味关键词、AI 推荐依据与手动重建", "Taste keywords, AI recommendations & rebuild"),
                    onClick = { showTasteDialog = true },
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Storage,
                    title = tr("数据管理", "Data Management"),
                    subtitle = tr(
                        "查看本地缓存、历史记录（$historyCount 条）与清理",
                        "Inspect cache, history ($historyCount items) & clear",
                    ),
                    onClick = { showDataSheet = true },
                )
            }
        }

        // Section 6: 关于与更新
        item {
            SettingsGroupSection(title = tr("关于", "About & Updates")) {
                SettingsNavRow(
                    icon = Icons.Rounded.SystemUpdate,
                    title = tr("检查更新", "Check for Updates"),
                    subtitle = when {
                        !updateAvailableVersion.isNullOrBlank() ->
                            tr(
                                "发现新版本 v$updateAvailableVersion · 当前 $currentVersionDisplay（手动检查不受 24 小时限制）",
                                "Update v$updateAvailableVersion available · Current $currentVersionDisplay",
                            )
                        isInAppUpdateEnabled ->
                            tr(
                                "当前版本 $currentVersionDisplay · 点击立即多线路检查更新",
                                "Current $currentVersionDisplay · Check multi-route updates now",
                            )
                        else ->
                            tr(
                                "当前版本 $currentVersionDisplay（测试版 · 仅正式版启用覆盖安装）",
                                "Current $currentVersionDisplay (Test build · Release only)",
                            )
                    },
                    trailingText = if (!updateAvailableVersion.isNullOrBlank()) "v$updateAvailableVersion" else null,
                    trailingHighlight = !updateAvailableVersion.isNullOrBlank(),
                    onClick = onCheckForUpdate,
                )
                SettingsSwitchRow(
                    icon = Icons.Rounded.Update,
                    title = tr("启动时自动检查更新", "Auto-Check on Launch"),
                    subtitle = tr("每 24 小时最多自动检查一次，静默无打扰", "Checks silently at most once every 24 hours"),
                    checked = autoUpdateCheckEnabled,
                    onCheckedChange = onToggleAutoUpdateCheck,
                )
                SettingsSelectorRow(
                    icon = Icons.Rounded.Dns,
                    title = tr("更新线路", "Update Route"),
                    subtitle = tr("中国大陆建议保持「自动选择」或「加速镜像源」", "Auto or CDN Mirror recommended in Mainland China"),
                    valueLabel = tr(updateSourcePreference.labelZh, updateSourcePreference.labelEn),
                    onClick = { showUpdateSourceSheet = true },
                )
                SettingsSelectorRow(
                    icon = Icons.Rounded.InstallMobile,
                    title = tr("默认安装包类型", "Default Package Type"),
                    subtitle = tr(
                        "轻量版更省流量，不影响已安装的 Kazumi；完整版含离线追番组件",
                        "Lite saves data (keeps existing Kazumi); Full bundles Kazumi",
                    ),
                    valueLabel = tr(updatePackageVariant.labelZh, updatePackageVariant.labelEn),
                    onClick = { showUpdateVariantSheet = true },
                )
                if (ignoredUpdateVersionCode > 0L) {
                    SettingsNavRow(
                        icon = Icons.Rounded.NotificationsOff,
                        title = tr("已忽略构建号 $ignoredUpdateVersionCode", "Ignored Build $ignoredUpdateVersionCode"),
                        subtitle = tr("点击恢复此版本的自动更新提醒（新版本会自动恢复）", "Tap to restore update prompts for this build"),
                        trailingText = tr("恢复", "Reset"),
                        trailingHighlight = true,
                        onClick = {
                            onClearIgnoredUpdateVersion()
                            Toast.makeText(context, "已恢复更新提醒", Toast.LENGTH_SHORT).show()
                        },
                    )
                }
                SettingsNavRow(
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    title = tr("查看 GitHub 发布页", "View GitHub Releases"),
                    subtitle = tr("前往 EricBerglin/Lite-Music 手动查看或下载历史版本", "Open official releases page in browser"),
                    onClick = onOpenGitHubReleasesPage,
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Info,
                    title = tr("关于应用", "About MikuMiku"),
                    subtitle = tr("MikuMiku $currentVersionDisplay · 原生 Kotlin + Compose", "MikuMiku $currentVersionDisplay · Native Kotlin & Compose"),
                    onClick = { infoDialogType = SettingsInfoDialogType.ABOUT },
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Update,
                    title = tr("更新日志", "Changelog"),
                    subtitle = tr("查看版本更新记录与新增特性", "View release notes and new features"),
                    onClick = { infoDialogType = SettingsInfoDialogType.CHANGELOG },
                )
                SettingsNavRow(
                    icon = Icons.Rounded.PrivacyTip,
                    title = tr("隐私政策", "Privacy Policy"),
                    subtitle = tr("播放记录、账号与 API Key 只保存在本机", "History, cookies & API keys stay on-device"),
                    onClick = { infoDialogType = SettingsInfoDialogType.PRIVACY },
                )
            }
        }
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            containerColor = palette.bgSurface,
            title = { Text(tr("退出 B 站账号", "Sign Out of Bilibili"), color = palette.textPrimary) },
            text = {
                Text(
                    text = tr("确定要退出当前登录的 B 站账号吗？退出后将暂停云端收藏夹同步与高品音质权限。", "Are you sure you want to sign out?"),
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

    // --- Custom Splash Screen Bottom Sheet ---
    if (showSplashSheet) {
        var sloganDraft by remember(splashCustomSlogan) { mutableStateOf(splashCustomSlogan) }
        val customFile = remember(splashCustomImagePath) {
            splashCustomImagePath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        }
        val resetToast = tr("已恢复默认深黑徽标开屏", "Reset to default obsidian splash")

        ModalBottomSheet(
            onDismissRequest = { showSplashSheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(tr("自定义开屏画面", "Custom Splash Screen"), style = MaterialTheme.typography.titleLarge)
                Text(
                    tr("从相册挑选任意图片作为开屏壁纸，并自由调节停留时长与标语", "Pick any photo from gallery and customize hold duration & slogan"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )

                // Live Miniature Preview Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(186.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (customFile != null) Color(0xFF07070B) else if (palette.isDark) palette.bgCanvas else Color.White)
                        .border(0.9.dp, palette.glassBorder, RoundedCornerShape(20.dp)),
                ) {
                    if (customFile != null) {
                        AsyncImage(
                            model = customFile,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color.Black.copy(alpha = 0.2f),
                                        0.55f to Color.Black.copy(alpha = 0.2f),
                                        1.0f to Color.Black.copy(alpha = 0.78f),
                                    )
                                ),
                        )
                    }
                    if (customFile == null) {
                        Image(
                            painter = painterResource(id = R.drawable.miku_splash_poster),
                            contentDescription = "MikuMiku",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0x880E1216))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = tr("默认开屏 · 2.2 秒", "Default Splash · 2.2s"),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                            )
                        }
                    }
                    if (splashShowSlogan && customFile != null) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 14.dp, start = 12.dp, end = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = sloganDraft.ifBlank { tr("MikuMiku · 发现好音乐", "MikuMiku · Pure Sound") },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (customFile != null) Color(0xFFF2F4FA) else palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = tr("Hi-Res 无损音质 · DeepSeek AI 驱动", "Hi-Res Lossless · DeepSeek AI"),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = if (customFile != null) Color.White.copy(alpha = 0.54f) else palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Pick Photo / Reset Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { splashImagePicker.launch("image/*") },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill),
                        modifier = Modifier.weight(1f).height(44.dp),
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("选择相册图片", "Choose Photo"), maxLines = 1, softWrap = false)
                    }
                    if (customFile != null) {
                        Row(
                            modifier = Modifier
                                .height(44.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.bgElevated)
                                .border(0.8.dp, palette.glassBorder, RoundedCornerShape(16.dp))
                                .clickable {
                                    runCatching { customFile.delete() }
                                    onUpdateSplashImagePath("")
                                    Toast.makeText(context, resetToast, Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(17.dp))
                            Text(tr("恢复默认", "Reset"), style = MaterialTheme.typography.labelMedium, color = palette.textPrimary, maxLines = 1, softWrap = false)
                        }
                    }
                }

                // Splash Duration Selector (1.0s / 1.5s / 2.2s / 3.0s)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("开屏停留时长", "Hold Duration"), style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            1000 to "1.0s",
                            1500 to "1.5s",
                            2200 to "2.2s",
                            3000 to "3.0s",
                        ).forEach { (ms, label) ->
                            val selected = splashDurationMs == ms
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) palette.accent else palette.bgElevated)
                                    .border(
                                        0.8.dp,
                                        if (selected) palette.accent else palette.divider,
                                        RoundedCornerShape(14.dp),
                                    )
                                    .clickable { onUpdateSplashDuration(ms) }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (selected) palette.onAccent else palette.textSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }

                // Custom Slogan Input
                OutlinedTextField(
                    value = sloganDraft,
                    onValueChange = {
                        sloganDraft = it
                        onUpdateSplashSlogan(it)
                    },
                    label = { Text(tr("自定义底部标语（留空使用默认）", "Custom Slogan (optional)")) },
                    placeholder = { Text(tr("MikuMiku · 发现好音乐", "MikuMiku · Pure Sound")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Compact Switches inside Sheet
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.bgElevated.copy(alpha = 0.72f))
                        .border(0.7.dp, palette.divider, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(tr("显示底部标语", "Show Bottom Slogan"), style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                        Switch(
                            checked = splashShowSlogan,
                            onCheckedChange = onToggleSplashShowSlogan,
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                        )
                    }
                    HorizontalDivider(color = palette.divider)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(tr("开屏线性马达双段振动", "Splash Dual Haptic Feedback"), style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                        Switch(
                            checked = splashHapticEnabled,
                            onCheckedChange = onToggleSplashHaptic,
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                        )
                    }
                }

                // Live Preview Button
                Button(
                    onClick = {
                        showSplashSheet = false
                        onPreviewSplash()
                    },
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentSoft, contentColor = palette.accent),
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("立即预览开屏效果", "Preview Splash Now"), fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // --- Background Preload Interval Sheet ---
    if (showPreloadIntervalSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPreloadIntervalSheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(tr("后台更新频率", "Background Refill Interval"), style = MaterialTheme.typography.titleLarge)
                Text(
                    tr("仅在库存偏低且满足网络与电量条件时才执行轻量化补充", "Runs lightweight refills only when stock is low and constraints pass"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
                Spacer(Modifier.height(6.dp))
                listOf(
                    1 to tr("每 1 小时 · 储备最新鲜", "Every 1h · Freshest reserve"),
                    2 to tr("每 2 小时 · 均衡推荐（默认）", "Every 2h · Balanced (Default)"),
                    4 to tr("每 4 小时 · 更省电", "Every 4h · Battery friendly"),
                    8 to tr("每 8 小时 · 极简后台", "Every 8h · Minimal background"),
                ).forEach { (hours, desc) ->
                    val selected = hours == backgroundPreloadIntervalHours
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(15.dp))
                            .background(if (selected) palette.accentSoft else palette.bgElevated)
                            .border(
                                if (selected) 1.2.dp else 0.7.dp,
                                if (selected) palette.accent else palette.divider,
                                RoundedCornerShape(15.dp),
                            )
                            .clickable {
                                onSelectBackgroundPreloadIntervalHours(hours)
                                showPreloadIntervalSheet = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("每 $hours 小时", "Every ${hours}h"),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) palette.accent else palette.textPrimary,
                            )
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.labelSmall,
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

    // --- Reserve Cache Details & Safe Clear Dialog ---
    if (showReserveCacheDialog) {
        AlertDialog(
            onDismissRequest = { showReserveCacheDialog = false },
            containerColor = palette.bgSurface,
            title = { Text(tr("推荐内容储备缓存", "Recommendation Reserve Cache"), color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = tr(
                            "当前占用：${Formatters.formatFileSize(reserveCacheBytes)}",
                            "Current size: ${Formatters.formatFileSize(reserveCacheBytes)}",
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.accent,
                    )
                    if (reserveCacheSummary.isNotBlank()) {
                        Text(
                            text = reserveCacheSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                    Text(
                        text = tr(
                            "清空推荐内容缓存只会删除本地预加载的帖子、视频与排行榜储备元数据，不会影响你的红心收藏、自建歌单、播放历史、下载音乐或登录状态。",
                            "Clearing this cache removes only preloaded recommendation metadata. Favorites, playlists, play history, downloads, and sign-in are completely preserved.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearReserveCache()
                        showReserveCacheDialog = false
                        Toast.makeText(context, "已清空推荐内容储备缓存", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.danger, contentColor = palette.onAccent),
                ) {
                    Text(tr("清空推荐缓存", "Clear Reserve Cache"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showReserveCacheDialog = false }) {
                    Text(tr("关闭", "Close"), color = palette.textSecondary)
                }
            },
        )
    }

    // --- Update Route Picker Sheet ---
    if (showUpdateSourceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showUpdateSourceSheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(tr("更新线路", "Update Route"), style = MaterialTheme.typography.titleLarge)
                Text(
                    tr("所有线路下载的 APK 均必须通过 SHA-256 与官方正式签名校验", "All routes require strict SHA-256 & official signing cert verification"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
                Spacer(Modifier.height(6.dp))
                listOf(
                    UpdateSourcePreference.AUTO to tr("自动选择最快线路，官方与镜像互为容错兜底（默认）", "Auto-select fastest route with seamless failover (Default)"),
                    UpdateSourcePreference.OFFICIAL to tr("直连 GitHub 官方源，适合海外或代理网络环境", "Direct GitHub Official servers"),
                    UpdateSourcePreference.MIRROR to tr("使用经验证的公共加速镜像（cdn.gh-proxy.org / hk.gh-proxy.org）", "Verified HTTPS CDN mirrors for Mainland China"),
                ).forEach { (option, desc) ->
                    val selected = option == updateSourcePreference
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(15.dp))
                            .background(if (selected) palette.accentSoft else palette.bgElevated)
                            .border(
                                if (selected) 1.2.dp else 0.7.dp,
                                if (selected) palette.accent else palette.divider,
                                RoundedCornerShape(15.dp),
                            )
                            .clickable {
                                onSelectUpdateSource(option)
                                showUpdateSourceSheet = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr(option.labelZh, option.labelEn),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) palette.accent else palette.textPrimary,
                            )
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.labelSmall,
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

    // --- Default Package Variant Sheet ---
    if (showUpdateVariantSheet) {
        ModalBottomSheet(
            onDismissRequest = { showUpdateVariantSheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(tr("默认安装包类型", "Default Package Variant"), style = MaterialTheme.typography.titleLarge)
                Text(
                    tr("两种版本共用同一包名与正式签名，更新不会影响已独立安装的 Kazumi", "Both share the same official signature & never affect installed Kazumi"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
                Spacer(Modifier.height(6.dp))
                UpdatePackageVariant.entries.forEach { variant ->
                    val selected = variant == updatePackageVariant
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(15.dp))
                            .background(if (selected) palette.accentSoft else palette.bgElevated)
                            .border(
                                if (selected) 1.2.dp else 0.7.dp,
                                if (selected) palette.accent else palette.divider,
                                RoundedCornerShape(15.dp),
                            )
                            .clickable {
                                onSelectUpdateVariant(variant)
                                showUpdateVariantSheet = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr(variant.labelZh, variant.labelEn),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) palette.accent else palette.textPrimary,
                            )
                            Text(
                                text = variant.shortNoteZh,
                                style = MaterialTheme.typography.labelSmall,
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

    // --- Language Picker Bottom Sheet ---
    if (showLanguageSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLanguageSheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(tr("界面语言", "Interface Language"), style = MaterialTheme.typography.titleLarge)
                Text(
                    tr("切换后全应用界面立即生效，无需中断播放", "Applies immediately across all screens without stopping playback"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
                Spacer(Modifier.height(6.dp))
                AppLanguage.entries.forEach { langOption ->
                    val selected = langOption == currentLanguage
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(15.dp))
                            .background(if (selected) palette.accentSoft else palette.bgElevated)
                            .border(
                                if (selected) 1.2.dp else 0.7.dp,
                                if (selected) palette.accent else palette.divider,
                                RoundedCornerShape(15.dp),
                            )
                            .clickable {
                                onSelectLanguage(langOption)
                                showLanguageSheet = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = langOption.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) palette.accent else palette.textPrimary,
                            )
                            Text(
                                text = langOption.subtitle,
                                style = MaterialTheme.typography.labelSmall,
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

    // --- Quality Picker Bottom Sheet ---
    if (showQualitySheet) {
        ModalBottomSheet(
            onDismissRequest = { showQualitySheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(tr("首选 DASH 音质", "Preferred DASH Quality"), style = MaterialTheme.typography.titleLarge)
                Text(tr("切换后当前播放音轨会立即重新拉流生效", "Reloads current audio stream immediately"), style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                Spacer(Modifier.height(6.dp))
                AudioQuality.entries.forEach { q ->
                    val selected = q == preferredQuality
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(15.dp))
                            .background(if (selected) palette.accentSoft else palette.bgElevated)
                            .border(
                                if (selected) 1.2.dp else 0.7.dp,
                                if (selected) palette.accent else palette.divider,
                                RoundedCornerShape(15.dp),
                            )
                            .clickable {
                                onSelectQuality(q)
                                showQualitySheet = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(q.localizedLabel(), style = MaterialTheme.typography.titleMedium, color = if (selected) palette.accent else palette.textPrimary)
                            Text(q.localizedDesc(), style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                        }
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent)
                        }
                    }
                }
            }
        }
    }

    // --- Player Style Picker Bottom Sheet ---
    if (showPlayerStyleSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPlayerStyleSheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(tr("播放页样式", "Player Style"), style = MaterialTheme.typography.titleLarge)
                Text(tr("在纯白卡片、经典黑胶与纯白黑胶之间随时切换", "Switch between White Card, Dark Vinyl & Pure White Vinyl"), style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                Spacer(Modifier.height(6.dp))
                PlayerStyle.entries.forEach { style ->
                    val selected = style == currentPlayerStyle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(15.dp))
                            .background(if (selected) palette.accentSoft else palette.bgElevated)
                            .border(
                                if (selected) 1.2.dp else 0.7.dp,
                                if (selected) palette.accent else palette.divider,
                                RoundedCornerShape(15.dp),
                            )
                            .clickable {
                                onSelectPlayerStyle(style)
                                showPlayerStyleSheet = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(style.localizedName(), style = MaterialTheme.typography.titleMedium, color = if (selected) palette.accent else palette.textPrimary)
                            Text(style.localizedSubtitle(), style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                        }
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent)
                        }
                    }
                }
            }
        }
    }

    // --- Auto-Cache Limit Bottom Sheet ---
    if (showStreamCacheSheet) {
        val clearStreamMsg = tr("已清空听歌自动缓存", "Auto-cache cleared")
        val limitBytes = streamCacheLimitMb.toLong() * 1024L * 1024L
        val ratio = if (limitBytes > 0L) (streamCacheBytes.toFloat() / limitBytes.toFloat()).coerceIn(0f, 1f) else 0f
        val presets = listOf(
            200 to tr("200 MB", "200 MB"),
            500 to tr("500 MB（推荐）", "500 MB (Recommended)"),
            1024 to tr("1 GB", "1 GB"),
            2048 to tr("2 GB", "2 GB"),
            5120 to tr("5 GB", "5 GB"),
            0 to tr("关闭自动缓存", "Disable Auto-Cache"),
        )
        ModalBottomSheet(
            onDismissRequest = { showStreamCacheSheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = tr("听歌自动缓存空间", "Auto-Cache Storage Limit"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = tr(
                        "每首听过的歌会自动缓存到应用内部，下次播放直接秒播；达到上限后自动停止缓存新歌，不会删除已缓存歌曲。（与「下载到本地手机」相互独立）",
                        "Every played song is cached inside the app for instant replay. Caching stops once full without deleting existing cached songs.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )

                // Live usage bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.bgElevated)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = tr("当前已缓存 $streamCacheCount 首", "$streamCacheCount tracks cached"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "${Formatters.formatFileSize(streamCacheBytes)} / ${formatCacheLimitMb(streamCacheLimitMb)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (limitBytes > 0L && streamCacheBytes >= limitBytes) palette.danger else palette.accent,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { ratio },
                        color = if (limitBytes > 0L && streamCacheBytes >= limitBytes) palette.danger else palette.accent,
                        trackColor = palette.divider,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)),
                    )
                }

                presets.forEach { (mb, label) ->
                    val selected = streamCacheLimitMb == mb
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) palette.accentSoft else palette.bgElevated)
                            .clickable {
                                onUpdateStreamCacheLimitMb(mb)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) palette.accent else palette.textPrimary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent)
                        }
                    }
                }

                if (streamCacheBytes > 0L) {
                    Spacer(Modifier.height(2.dp))
                    Button(
                        onClick = {
                            onClearStreamCache()
                            Toast.makeText(context, clearStreamMsg, Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.bgElevated,
                            contentColor = palette.danger,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = tr("清空听歌自动缓存 (${Formatters.formatFileSize(streamCacheBytes)})", "Clear Auto-Cache (${Formatters.formatFileSize(streamCacheBytes)})"),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }

    // --- Data Management Bottom Sheet ---
    if (showDataSheet) {
        val clearStreamMsg = tr("听歌自动缓存已清空", "Auto-cache cleared")
        val clearOfflineMsg = tr("已清理全部缓存音乐", "All cached music cleared")
        val clearLyricsMsg = tr("歌词缓存已清空", "Lyrics cache cleared")
        val clearHistoryMsg = tr("播放历史已清空", "Play history cleared")
        val clearSearchMsg = tr("搜索历史已清空", "Search history cleared")
        ModalBottomSheet(
            onDismissRequest = { showDataSheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(tr("数据管理", "Data Management"), style = MaterialTheme.typography.titleLarge)
                Text(tr("所有缓存与历史记录均存储在本机，可按需单项清理", "All cache & history stay locally on your device"), style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                Spacer(Modifier.height(10.dp))

                DataCleanRow(
                    icon = Icons.Rounded.Storage,
                    title = tr("清理听歌自动缓存", "Clear Played Auto-Cache"),
                    subtitle = tr(
                        "已自动缓存 $streamCacheCount 首 · 占用 ${Formatters.formatFileSize(streamCacheBytes)} / ${formatCacheLimitMb(streamCacheLimitMb)}",
                        "$streamCacheCount auto-cached · ${Formatters.formatFileSize(streamCacheBytes)}",
                    ),
                    actionLabel = tr("清理", "Clear"),
                    onClick = {
                        onClearStreamCache()
                        Toast.makeText(context, clearStreamMsg, Toast.LENGTH_SHORT).show()
                    },
                )
                HorizontalDivider(color = palette.divider)
                DataCleanRow(
                    icon = Icons.Rounded.DeleteSweep,
                    title = tr("清理缓存音乐", "Clear Cached Music"),
                    subtitle = tr("已缓存 $offlineCount 首 · 占用 ${Formatters.formatFileSize(offlineSizeBytes)}", "$offlineCount tracks · ${Formatters.formatFileSize(offlineSizeBytes)}"),
                    actionLabel = tr("清理", "Clear"),
                    onClick = {
                        onClearStreamCache()
                        onClearOfflineCache()
                        Toast.makeText(context, clearOfflineMsg, Toast.LENGTH_SHORT).show()
                    },
                )
                HorizontalDivider(color = palette.divider)
                DataCleanRow(
                    icon = Icons.Rounded.Lyrics,
                    title = tr("清理歌词与翻译缓存", "Clear Lyrics Cache"),
                    subtitle = tr("下次播放时重新从网易云 / LRCLIB 拉取最新歌词", "Refetch fresh synced lyrics on next play"),
                    actionLabel = tr("清理", "Clear"),
                    onClick = {
                        onClearLyricsCache()
                        Toast.makeText(context, clearLyricsMsg, Toast.LENGTH_SHORT).show()
                    },
                )
                HorizontalDivider(color = palette.divider)
                DataCleanRow(
                    icon = Icons.Rounded.History,
                    title = tr("清空播放历史", "Clear Play History"),
                    subtitle = tr("当前共 $historyCount 条最近播放记录", "$historyCount recent history entries"),
                    actionLabel = tr("清空", "Clear"),
                    onClick = {
                        onClearHistory()
                        Toast.makeText(context, clearHistoryMsg, Toast.LENGTH_SHORT).show()
                    },
                )
                HorizontalDivider(color = palette.divider)
                DataCleanRow(
                    icon = Icons.Rounded.DeleteSweep,
                    title = tr("清空搜索历史", "Clear Search History"),
                    subtitle = tr("移除搜索页保存的全部历史关键词", "Remove all saved search queries"),
                    actionLabel = tr("清空", "Clear"),
                    onClick = {
                        onClearSearchHistory()
                        Toast.makeText(context, clearSearchMsg, Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }
    }

    // --- Taste Profile Dialog ---
    if (showTasteDialog) {
        AlertDialog(
            onDismissRequest = { showTasteDialog = false },
            containerColor = palette.bgSurface,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textPrimary,
            title = { Text(tr("AI 音乐画像", "AI Taste Profile"), style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = aiTasteSummary?.takeIf { it.isNotBlank() }
                            ?: if (isDeepSeekConfigured) {
                                tr(
                                    "尚未生成本次会话的 AI 口味画像，点击下方按钮即可基于你的本地歌单、我喜欢与最近听过立即分析。",
                                    "No AI taste summary generated yet. Tap below to analyze your playlists, favorites, and history.",
                                )
                            } else {
                                tr(
                                    "请先在「账号与 AI → DeepSeek AI 引擎」配置 API Key，开启基于大模型歌单分析的私人推荐画像。",
                                    "Configure your DeepSeek API Key in Account & AI to unlock personalized AI curation.",
                                )
                            },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = tr(
                            "当前模型：${if (isDeepSeekConfigured) deepSeekModelLabel else "未配置"}",
                            "Active model: ${if (isDeepSeekConfigured) deepSeekModelLabel else "Not set"}",
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accent,
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isAiCurating,
                    onClick = {
                        showTasteDialog = false
                        onRebuildTasteProfile()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill),
                ) {
                    Text(if (isDeepSeekConfigured) tr("立即重建画像", "Rebuild Now") else tr("去配置 AI", "Configure AI"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTasteDialog = false }) {
                    Text(tr("关闭", "Close"), color = palette.textSecondary)
                }
            },
        )
    }

    // --- About / Changelog / Privacy Info Dialog ---
    infoDialogType?.let { type ->
        val (dialogTitle, dialogBody) = when (type) {
            SettingsInfoDialogType.ABOUT -> tr("关于 MikuMiku", "About MikuMiku") to tr(
                "MikuMiku $currentVersionDisplay (Android)\n\n原生 Kotlin + Jetpack Compose + Media3 打造的极简高音质 B 站音乐与轻视听客户端。\n\n支持 WBI 签名与 DASH Hi-Res / 杜比音频流、多源逐字与双语歌词、三大视觉播放页、首页纯白/天蓝/薄荷青绿/白红/卡片风五套深浅双模主题、本地智能内容储备与后台预加载、心动纯新歌推荐与 Daily 24 每日精选、小电视原生视频与实时弹幕、独立图文帖子专栏、独立 Kazumi 追番联动，以及多线路高安全应用内自主更新。",
                "MikuMiku $currentVersionDisplay (Android)\n\nA native Kotlin + Jetpack Compose + Media3 hi-fi Bilibili music & light media client.\n\nFeatures WBI-signed DASH Hi-Res & Dolby streaming, synced bilingual lyrics, 5 dual-mode themes, persistent smart content reserves & WorkManager preloading, Heartbeat pure-discovery & Daily 24 recommendations, Little TV video & danmaku, Bilibili post column, independent Kazumi anime companion, and multi-route verified in-app updates.",
            )
            SettingsInfoDialogType.CHANGELOG -> tr("更新日志", "Changelog") to tr(
                "• v1.2.0 品牌升级 MikuMiku、智能储备与多线路自主更新\n  - 全面更名为 MikuMiku，新增天蓝小电视图标、1:1 高清圆角开屏画面与 5 套深浅双模主题（纯白 / 天蓝 / 薄荷青绿 / 白红 / 卡片风）\n  - 新增全应用智能内容储备与 WorkManager 后台低频预加载，帖子/视频/音乐四区榜刷新更快不白屏\n  - 重构心动模式为纯新歌个性化发现（排除已收藏及换 UP 搬运），首页每日推荐升级为 Daily 24\n  - 升级应用内自主更新：支持官方源与经验证加速镜像多线路查询与 HTTP Range 断点续传、轻量/完整双版本切换与 ECDSA 清单数字签名校验\n  - 追番模块升级为与官方原版 Kazumi 独立运行、独立更新架构\n\n• v1.1.0 小电视视频空间与帖子专栏升级\n  - 新增首页下拉二楼「小电视」视频空间、5 档画面比例调节、B 站实时弹幕与独立帖子搜索页\n\n• v1.0.0 首次开源正式版\n  - 原生 Kotlin + Compose 打造，支持游客听歌、跨平台歌单匹配、双语歌词、自动缓存与独立下载",
                "• v1.2.0 MikuMiku Rebrand, Smart Reserves & Multi-Route Updater\n  - Rebranded to MikuMiku with Sky Blue icon, crisp rounded splash, and 5 dual-mode light/dark themes\n  - Added persistent SQLite content reserves + battery-friendly WorkManager preloading across posts, videos & music\n  - Upgraded Heartbeat mode to pure new-track discovery and Daily 24 recommendations\n  - Upgraded in-app updater with multi-route checking, HTTP Range resumable downloads, Lite/Full edition selector, and ECDSA manifest signature verification\n  - Upgraded Anime Hub to independent companion launch with official Kazumi\n\n• v1.1.0 Little TV Video Space & Post Column Upgrade\n  - Added pull-down Little TV video feed, 5 aspect modes, real-time danmaku & dedicated post search\n\n• v1.0.0 Initial Open-Source Release\n  - Guest-ready Bilibili audio player, cross-platform playlist sync, bilingual lyrics & offline downloads",
            )
            SettingsInfoDialogType.PRIVACY -> tr("隐私政策", "Privacy Policy") to tr(
                "MikuMiku 高度重视你的隐私与数据主权：\n\n• 你的播放历史、本地歌单、离线缓存文件、B 站登录 Cookie 与 DeepSeek API Key 均仅保存在本机应用私有目录，不会上传至任何第三方中转服务器。\n• 仅在你主动使用 AI 推荐、歌单匹配或 AI 识词时，相关歌曲标题与歌单摘要才会直接发送至你所配置的 DeepSeek 官方或自定义接口。\n• 你可以随时在「设置 → 数据管理」或「退出账号」中一键彻底清除本机数据。",
                "MikuMiku respects your privacy and data ownership:\n\n• Your play history, local playlists, offline cache, Bilibili login cookies, and DeepSeek API Key are stored strictly on-device in private app storage.\n• Track metadata is sent directly to your configured DeepSeek endpoint only when you actively use AI curation, matching, or lyric recognition.\n• You can clear all local data or sign out anytime in Settings → Data Management.",
            )
        }
        AlertDialog(
            onDismissRequest = { infoDialogType = null },
            containerColor = palette.bgSurface,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textPrimary,
            title = { Text(dialogTitle, style = MaterialTheme.typography.titleLarge) },
            text = { Text(dialogBody, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary) },
            confirmButton = {
                TextButton(onClick = { infoDialogType = null }) {
                    Text(tr("知道了", "Got it"), color = palette.accent, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}

private enum class SettingsInfoDialogType { ABOUT, CHANGELOG, PRIVACY }

@Composable
private fun SettingsGroupSection(
    title: String,
    content: @Composable () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
            ),
            color = palette.textSecondary,
            modifier = Modifier.padding(start = 4.dp),
        )
        FrostedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsIconBadge(icon: ImageVector) {
    val palette = LocalBiliPurePalette.current
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.accentSoft)
            .border(0.7.dp, palette.accent.copy(alpha = if (palette.isDark) 0.30f else 0.22f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (palette.isDark) palette.roseChipText else palette.accent,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconBadge(icon)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                color = palette.textMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccent,
                checkedTrackColor = palette.accent,
                uncheckedThumbColor = palette.textMuted,
                uncheckedTrackColor = palette.bgElevated,
                uncheckedBorderColor = palette.divider,
            ),
        )
    }
}

@Composable
private fun SettingsSelectorRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    valueLabel: String,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconBadge(icon)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                color = palette.textMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = valueLabel,
            style = MaterialTheme.typography.labelMedium,
            color = palette.textSecondary,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.width(2.dp))
        Icon(
            imageVector = Icons.Rounded.UnfoldMore,
            contentDescription = null,
            tint = palette.textMuted,
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailingText: String? = null,
    trailingHighlight: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconBadge(icon)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                color = palette.textMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!trailingText.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (trailingHighlight) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = if (trailingHighlight) palette.accent else palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(3.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = palette.textMuted.copy(alpha = 0.72f),
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun DataCleanRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = actionLabel,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = palette.danger,
        )
    }
}

private fun formatCacheLimitMb(mb: Int): String = when {
    mb <= 0 -> "已关闭"
    mb >= 1024 && mb % 1024 == 0 -> "${mb / 1024} GB"
    mb >= 1024 -> String.format("%.1f GB", mb / 1024.0)
    else -> "$mb MB"
}
