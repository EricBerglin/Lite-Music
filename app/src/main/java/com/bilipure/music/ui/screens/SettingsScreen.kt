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
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.WbSunny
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
import androidx.compose.material.icons.rounded.Loop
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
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
import com.bilipure.music.core.feed.FeedPlatform
import com.bilipure.music.core.feed.FeedSourceStatusInfo
import com.bilipure.music.core.feed.RssHubSourceManager
import com.bilipure.music.core.feed.ZhihuSourceHealthState
import com.bilipure.music.core.feed.zhihu.ZhihuReadingMode
import com.bilipure.music.core.feed.providers.ZhihuConnectionTestResult
import com.bilipure.music.core.update.UpdatePackageVariant
import com.bilipure.music.core.update.UpdateSourcePreference
import com.bilipure.music.core.util.Formatters
import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.AudioQuality
import com.bilipure.music.domain.model.BiliUser
import com.bilipure.music.domain.model.EqPreset
import com.bilipure.music.domain.model.PlayerStyle
import com.bilipure.music.ui.components.BuiltInSplashPreset
import com.bilipure.music.ui.components.CoverArtwork
import com.bilipure.music.ui.components.DeepSeekAnimeBadge
import com.bilipure.music.ui.components.FrostedCard
import com.bilipure.music.ui.components.QualityBadge
import com.bilipure.music.ui.components.SPLASH_MODE_ROTATE
import com.bilipure.music.ui.components.formatRelativeFeedTime
import com.bilipure.music.ui.components.resolveBuiltInSplashPreset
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
    accountTrack: com.bilipure.music.domain.model.Track? = null,
    currentTheme: AppThemeId,
    videoSunnyMode: Boolean = false,
    onToggleVideoSunnyMode: (Boolean) -> Unit = {},
    aiAdSkipEnabled: Boolean = true,
    onToggleAiAdSkip: (Boolean) -> Unit = {},
    aiAdAutoSkip: Boolean = false,
    onToggleAiAdAutoSkip: (Boolean) -> Unit = {},
    aiAnalysisSavedCount: Int = 0,
    aiSummarySavedCount: Int = 0,
    onOpenAiCollection: () -> Unit = {},
    onOpenFeatureIntro: () -> Unit = {},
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
    reducedMotionEnabled: Boolean = false,
    splashDurationMs: Int,
    splashBuiltInMode: String = SPLASH_MODE_ROTATE,
    splashRotationIndex: Int = 0,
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
    onToggleReducedMotion: (Boolean) -> Unit = {},
    onUpdateSplashDuration: (Int) -> Unit,
    onUpdateSplashBuiltInMode: (String) -> Unit = {},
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
    // Multi-platform Graphic Feed & Recommendation Management
    feedSourceStatuses: List<FeedSourceStatusInfo> = emptyList(),
    zhihuEnabled: Boolean = true,
    zhihuHotEnabled: Boolean = true,
    zhihuDailyEnabled: Boolean = true,
    zhihuOfficialApiEnabled: Boolean = false,
    zhihuAccessSecret: String = "",
    zhihuCustomRssHubUrl: String = "",
    zhihuReadingMode: ZhihuReadingMode = ZhihuReadingMode.NATIVE_FIRST,
    zhihuAutoOpenWebOnSummary: Boolean = false,
    zhihuHealthState: ZhihuSourceHealthState = ZhihuSourceHealthState.BASIC_AVAILABLE,
    articleFeedbackProfile: ArticleFeedbackProfile = ArticleFeedbackProfile(),
    openFeedSourceManagerInitially: Boolean = false,
    onToggleFeedPlatform: (FeedPlatform, Boolean) -> Unit = { _, _ -> },
    onResetFeedPlatformsDefault: () -> Unit = {},
    onToggleZhihuHot: (Boolean) -> Unit = {},
    onToggleZhihuDaily: (Boolean) -> Unit = {},
    onToggleZhihuOfficialApi: (Boolean) -> Unit = {},
    onSaveZhihuAccessSecret: (String) -> Unit = {},
    onSaveZhihuCustomRssHubUrl: (String) -> Unit = {},
    onSelectZhihuReadingMode: (ZhihuReadingMode) -> Unit = {},
    onToggleZhihuAutoOpenWebOnSummary: (Boolean) -> Unit = {},
    onValidateCustomRssHubUrl: (String) -> String? = { null },
    onTestZhihuConnection: suspend (String) -> ZhihuConnectionTestResult = {
        ZhihuConnectionTestResult(false, com.bilipure.music.core.feed.providers.ZhihuApiErrorKind.MISSING_KEY, "未配置")
    },
    onClearZhihuCacheOnly: () -> Unit = {},
    onRemoveFeedBlockedItem: (dislikedAuthor: String?, mutedKeyword: String?) -> Unit = { _, _ -> },
    onResetFeedInterestProfile: () -> Unit = {},
    onClearMultiFeedCacheOnly: () -> Unit = {},
    currentVersionDisplay: String = "v1.4.0",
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
    onOpenBuiltInBrowser: () -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val settingsScope = rememberCoroutineScope()

    var showQualitySheet by remember { mutableStateOf(false) }
    var showStreamCacheSheet by remember { mutableStateOf(false) }
    var showPlayerStyleSheet by remember { mutableStateOf(false) }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showSplashSheet by remember { mutableStateOf(false) }
    var showDataSheet by remember { mutableStateOf(false) }
    var showPreloadIntervalSheet by remember { mutableStateOf(false) }
    var showReserveCacheDialog by remember { mutableStateOf(false) }
    var showFeedSourcesSheet by remember(openFeedSourceManagerInitially) { mutableStateOf(openFeedSourceManagerInitially) }
    var showZhihuApiDialog by remember { mutableStateOf(false) }
    var showBlockedFeedDialog by remember { mutableStateOf(false) }
    var showResetFeedProfileConfirm by remember { mutableStateOf(false) }
    var showAppUpdateSheet by remember { mutableStateOf(false) }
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

        item { SettingsGroupSection(title = "MikuMiku") { MikuAccount(accountTrack) } }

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

                val aiCollectionTotal = aiAnalysisSavedCount + aiSummarySavedCount
                SettingsNavRow(
                    icon = com.bilipure.music.ui.components.DeepSeekIcons.Whale,
                    title = tr("AI 收藏", "AI Collection"),
                    subtitle = if (aiCollectionTotal > 0) {
                        tr(
                            "AI 分析 $aiAnalysisSavedCount 条 · AI 总结 $aiSummarySavedCount 条 · 点击可继续与 DeepSeek 对话",
                            "$aiAnalysisSavedCount Analyses · $aiSummarySavedCount Summaries · Continue chatting with DeepSeek",
                        )
                    } else {
                        tr(
                            "自动收藏每次简短 AI 分析与长篇 AI 总结，支持点进继续与 DeepSeek 续聊",
                            "Auto-saves AI Analyses & long AI Summaries with DeepSeek follow-up chat",
                        )
                    },
                    trailingText = if (aiCollectionTotal > 0) tr("$aiCollectionTotal 条", "$aiCollectionTotal") else tr("查看", "Open"),
                    trailingHighlight = aiCollectionTotal > 0,
                    onClick = onOpenAiCollection,
                )

                SettingsSwitchRow(
                    icon = com.bilipure.music.ui.components.DeepSeekIcons.Whale,
                    title = tr("AI 视频内广告识别跳过", "AI In-Video Ad Detection"),
                    subtitle = tr(
                        "通过 DeepSeek 分析字幕、章节与弹幕，识别视频内恰饭硬广并一键跳过",
                        "Detect in-video sponsor segments via DeepSeek for one-tap skipping",
                    ),
                    checked = aiAdSkipEnabled,
                    onCheckedChange = onToggleAiAdSkip,
                )
                if (aiAdSkipEnabled) {
                    SettingsSwitchRow(
                        icon = Icons.Rounded.FastForward,
                        title = tr("高置信广告自动跳过", "Auto-Skip High-Confidence Ads"),
                        subtitle = tr(
                            "开启后命中高置信度推广片段自动跳过，并提供撤销返回按钮",
                            "Automatically skip high-confidence sponsor segments with undo pill",
                        ),
                        checked = aiAdAutoSkip,
                        onCheckedChange = onToggleAiAdAutoSkip,
                    )
                }
            }
        }
        }

        // Built-in GeckoView Browser & Changheng Global Quick-Notes Edge Sidebar
        item {
            var sidebarEnabled by remember {
                mutableStateOf(
                    com.eric.changheng.sidebar.QuickNotesSidebarService.isSidebarEnabled(context) &&
                        android.provider.Settings.canDrawOverlays(context),
                )
            }
            val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
            androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
                val obs = androidx.lifecycle.LifecycleEventObserver { _, ev ->
                    if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                        val canDraw = android.provider.Settings.canDrawOverlays(context)
                        val prefOn = com.eric.changheng.sidebar.QuickNotesSidebarService.isSidebarEnabled(context)
                        if (prefOn && canDraw) {
                            com.eric.changheng.sidebar.QuickNotesSidebarService.start(context)
                        }
                        sidebarEnabled = prefOn && canDraw
                    }
                }
                lifecycleOwner.lifecycle.addObserver(obs)
                onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
            }
            SettingsGroupSection(title = tr("更新与工具", "Updates & Tools")) {
                SettingsNavRow(
                    icon = Icons.Rounded.SystemUpdate,
                    title = tr("应用更新", "App Updates"),
                    subtitle = when {
                        !updateAvailableVersion.isNullOrBlank() ->
                            tr(
                                "发现新版本 v$updateAvailableVersion · 当前 $currentVersionDisplay · 点击查看更新设置",
                                "Update v$updateAvailableVersion available · Current $currentVersionDisplay",
                            )
                        else ->
                            tr(
                                "当前 $currentVersionDisplay · ${updateSourcePreference.labelZh} · ${updatePackageVariant.labelZh}",
                                "Current $currentVersionDisplay · ${updateSourcePreference.labelEn} · ${updatePackageVariant.labelEn}",
                            )
                    },
                    trailingText = if (!updateAvailableVersion.isNullOrBlank()) "v$updateAvailableVersion" else tr("更新", "Update"),
                    trailingHighlight = true,
                    onClick = { showAppUpdateSheet = true },
                )
                SettingsSwitchRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = tr("常恒速记全局侧边栏", "Changheng Quick-Notes Sidebar"),
                    subtitle = tr(
                        "屏幕边缘白色半透明小竖条，长按上下调位，滑出随时记笔记与待办",
                        "Floating white translucent edge bar across apps · long-press to reposition",
                    ),
                    checked = sidebarEnabled,
                    onCheckedChange = { enable ->
                        if (enable) {
                            if (android.provider.Settings.canDrawOverlays(context)) {
                                com.eric.changheng.sidebar.QuickNotesSidebarService.start(context)
                                sidebarEnabled = true
                                Toast.makeText(context, "已开启常恒速记侧边栏（长按边缘竖条可上下调位）", Toast.LENGTH_SHORT).show()
                            } else {
                                com.eric.changheng.sidebar.QuickNotesSidebarService.setSidebarEnabled(context, true)
                                Toast.makeText(context, "请先授予「显示在其他应用上层」权限", Toast.LENGTH_LONG).show()
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent(
                                            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            android.net.Uri.parse("package:${context.packageName}"),
                                        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            }
                        } else {
                            com.eric.changheng.sidebar.QuickNotesSidebarService.stop(context)
                            sidebarEnabled = false
                        }
                    },
                )
                if (sidebarEnabled) {
                    SettingsNavRow(
                        icon = Icons.Rounded.AutoAwesome,
                        title = tr("预览常恒速记面板", "Preview Quick-Notes Panel"),
                        subtitle = tr("立即呼出全屏磨砂笔记与待办速记界面", "Open frosted Quick-Notes & Todos overlay now"),
                        trailingText = tr("打开", "Open"),
                        trailingHighlight = true,
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(context, com.eric.changheng.sidebar.QuickNotesOverlayActivity::class.java),
                                )
                            }
                        },
                    )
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

                SettingsSwitchRow(
                    icon = Icons.Rounded.WbSunny,
                    title = tr("二楼视频区晴天模式（白蓝）", "2F Video Sunny Mode (White & Blue)"),
                    subtitle = tr(
                        "将二楼视频、直播、帖子、搜索、侧边栏与算法工作室切换为晴空白蓝风格",
                        "Switch all 2nd-floor Video/Posts/Live/Drawer/Studio screens to Sunny White-Blue",
                    ),
                    checked = videoSunnyMode,
                    onCheckedChange = onToggleVideoSunnyMode,
                )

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
                val builtInModeLabel = when {
                    splashBuiltInMode == SPLASH_MODE_ROTATE -> tr("三图轮播", "3-Art Rotate")
                    else -> {
                        val preset = resolveBuiltInSplashPreset(splashBuiltInMode, splashRotationIndex)
                        tr(preset.labelZh, preset.labelEn)
                    }
                }
                SettingsNavRow(
                    icon = Icons.Rounded.Image,
                    title = tr("自定义开屏画面", "Splash Screen"),
                    subtitle = tr(
                        "三张内置开屏轮播/单选、自定义壁纸、停留时长与振动反馈",
                        "3 built-in splashes (rotate/pin), custom wallpaper, duration & haptics",
                    ),
                    trailingText = if (hasCustomSplash) {
                        tr("自定义 · $secStr", "Custom · $secStr")
                    } else {
                        "$builtInModeLabel · $secStr"
                    },
                    trailingHighlight = hasCustomSplash || splashBuiltInMode == SPLASH_MODE_ROTATE,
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

                SettingsSwitchRow(
                    icon = androidx.compose.material.icons.Icons.Rounded.AutoAwesome,
                    title = tr("减少动态效果", "Reduce Motion"),
                    subtitle = tr("减弱页面位移、弹性缩放与视差，优先轻快直达", "Simplify page slides, spring bounces & parallax"),
                    checked = reducedMotionEnabled,
                    onCheckedChange = onToggleReducedMotion,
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

        // Section 4.6: 帖子推荐与偏好（纯 B 站帖子专区）
        item {
            SettingsGroupSection(title = tr("帖子推荐", "Post Recommendations")) {
                val blockedTotal = articleFeedbackProfile.dislikedAuthors.size + articleFeedbackProfile.mutedKeywords.size
                SettingsNavRow(
                    icon = Icons.Rounded.NotificationsOff,
                    title = tr("屏蔽作者与关键词管理", "Blocked Authors & Keywords"),
                    subtitle = if (blockedTotal > 0) {
                        tr(
                            "已屏蔽 ${articleFeedbackProfile.dislikedAuthors.size} 位作者 · ${articleFeedbackProfile.mutedKeywords.size} 个关键词",
                            "${articleFeedbackProfile.dislikedAuthors.size} authors · ${articleFeedbackProfile.mutedKeywords.size} keywords muted",
                        )
                    } else {
                        tr("暂无已屏蔽的作者或关键词", "No blocked authors or muted keywords")
                    },
                    onClick = { showBlockedFeedDialog = true },
                )
                SettingsNavRow(
                    icon = Icons.Rounded.RestartAlt,
                    title = tr("重置帖子推荐兴趣画像", "Reset Post Interest Profile"),
                    subtitle = tr("清除已学习的帖子兴趣偏好与屏蔽历史（需二次确认）", "Reset learned post preferences (confirmation required)"),
                    onClick = { showResetFeedProfileConfirm = true },
                )
                val feedCacheClearedMsg = tr("已清理帖子缓存", "Post cache cleared")
                SettingsNavRow(
                    icon = Icons.Rounded.DeleteSweep,
                    title = tr("清理帖子缓存", "Clear Post Cache"),
                    subtitle = tr("仅清理帖子缓存与拉取状态，不影响音乐缓存、歌单与账号", "Clears post cache only; music, playlists & login stay intact"),
                    onClick = {
                        onClearMultiFeedCacheOnly()
                        Toast.makeText(context, feedCacheClearedMsg, Toast.LENGTH_SHORT).show()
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

        // Section 6: 关于
        item {
            SettingsGroupSection(title = tr("关于", "About")) {
                SettingsNavRow(
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    title = tr("查看 GitHub 发布页", "View GitHub Releases"),
                    subtitle = tr("前往 EricBerglin/Lite-Music 手动查看或下载历史版本", "Open official releases page in browser"),
                    onClick = onOpenGitHubReleasesPage,
                )
                SettingsNavRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = tr("功能介绍", "Feature Tour"),
                    subtitle = tr("重新浏览 MikuMiku 5 页开屏功能亮点介绍卡片", "Replay MikuMiku 5-card feature onboarding tour"),
                    trailingText = tr("查看", "View"),
                    onClick = onOpenFeatureIntro,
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
        val isRotateMode = customFile == null && splashBuiltInMode == SPLASH_MODE_ROTATE
        val previewPreset = remember(splashBuiltInMode, splashRotationIndex) {
            resolveBuiltInSplashPreset(splashBuiltInMode, splashRotationIndex)
        }
        val secStrSheet = String.format("%.1f 秒", splashDurationMs / 1000f)
        val secStrSheetEn = String.format("%.1fs", splashDurationMs / 1000f)
        val resetToast = tr("已恢复默认三图轮播开屏", "Reset to 3-artwork splash rotation")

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
                    tr("支持三张内置高清开屏轮番播放或固定单张，也可从相册自选图片", "Rotate or pin 3 built-in HD splashes, or pick any photo from gallery"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )

                // Live Miniature Preview Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(186.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (customFile != null) Color(0xFF07070B) else previewPreset.fallbackColor)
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
                    } else {
                        Image(
                            painter = painterResource(id = previewPreset.drawableRes),
                            contentDescription = previewPreset.labelZh,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0x990E1216))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = if (isRotateMode) {
                                    tr("三图轮播 · $secStrSheet", "3-Art Rotate · $secStrSheetEn")
                                } else {
                                    tr("${previewPreset.labelZh} · $secStrSheet", "${previewPreset.labelEn} · $secStrSheetEn")
                                },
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
                                color = Color(0xFFF2F4FA),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = tr("Hi-Res 无损音质 · DeepSeek AI 驱动", "Hi-Res Lossless · DeepSeek AI"),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = Color.White.copy(alpha = 0.54f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Built-in 3-Artwork Rotation & Single-Art Selector
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            tr("内置高清开屏", "Built-in HD Splashes"),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary,
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (isRotateMode) palette.accent else palette.bgElevated)
                                .border(
                                    0.8.dp,
                                    if (isRotateMode) palette.accent else palette.divider,
                                    RoundedCornerShape(50),
                                )
                                .clickable {
                                    if (customFile != null) {
                                        runCatching { customFile.delete() }
                                        onUpdateSplashImagePath("")
                                    }
                                    onUpdateSplashBuiltInMode(SPLASH_MODE_ROTATE)
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Loop,
                                contentDescription = null,
                                tint = if (isRotateMode) palette.onAccent else palette.textSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = tr("三图轮番播放", "Rotate All 3"),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isRotateMode) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (isRotateMode) palette.onAccent else palette.textSecondary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BuiltInSplashPreset.entries.forEachIndexed { idx, preset ->
                            val isPinnedSelected = customFile == null && splashBuiltInMode == preset.id
                            val isActiveInRotate = isRotateMode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(132.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(preset.fallbackColor)
                                    .border(
                                        width = if (isPinnedSelected) 2.dp else if (isActiveInRotate) 1.2.dp else 0.8.dp,
                                        color = when {
                                            isPinnedSelected -> palette.accent
                                            isActiveInRotate -> palette.accent.copy(alpha = 0.55f)
                                            else -> palette.divider
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                    )
                                    .clickable {
                                        if (customFile != null) {
                                            runCatching { customFile.delete() }
                                            onUpdateSplashImagePath("")
                                        }
                                        onUpdateSplashBuiltInMode(preset.id)
                                    },
                            ) {
                                Image(
                                    painter = painterResource(id = preset.drawableRes),
                                    contentDescription = preset.labelZh,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                // Top-right badge: checkmark if pinned, or sequence number 1/2/3 when rotating
                                if (isPinnedSelected || isActiveInRotate) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(palette.accent),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (isPinnedSelected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = palette.onAccent,
                                                modifier = Modifier.size(13.dp),
                                            )
                                        } else {
                                            Text(
                                                text = "${idx + 1}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                                color = palette.onAccent,
                                            )
                                        }
                                    }
                                }
                                // Bottom label scrim
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .background(
                                            Brush.verticalGradient(
                                                0f to Color.Transparent,
                                                1f to Color.Black.copy(alpha = 0.72f),
                                            )
                                        )
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = tr(preset.labelZh, preset.labelEn),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (isPinnedSelected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 11.sp,
                                        ),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = if (isRotateMode) {
                            tr("当前为三图轮播：每次启动或预览都会自动切换下一张开屏，点任意卡片可固定单张", "Rotation active: advances automatically on each launch or preview; tap any card to pin")
                        } else if (customFile == null) {
                            tr("当前已固定「${previewPreset.labelZh}」，点击右上角「三图轮番播放」可恢复轮播", "Pinned to ${previewPreset.labelEn}; tap Rotate All 3 to cycle")
                        } else {
                            tr("当前使用相册图片，点击上方卡片或「三图轮番播放」可切回内置开屏", "Using gallery photo; tap any built-in option to switch back")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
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
                    if (customFile != null || splashBuiltInMode != SPLASH_MODE_ROTATE) {
                        Row(
                            modifier = Modifier
                                .height(44.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.bgElevated)
                                .border(0.8.dp, palette.glassBorder, RoundedCornerShape(16.dp))
                                .clickable {
                                    if (customFile != null) {
                                        runCatching { customFile.delete() }
                                        onUpdateSplashImagePath("")
                                    }
                                    onUpdateSplashBuiltInMode(SPLASH_MODE_ROTATE)
                                    Toast.makeText(context, resetToast, Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(17.dp))
                            Text(tr("恢复轮播", "Reset"), style = MaterialTheme.typography.labelMedium, color = palette.textPrimary, maxLines = 1, softWrap = false)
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

    // --- Multi-Platform Feed Sources Manager Sheet ---
    if (showFeedSourcesSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFeedSourcesSheet = false },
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
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("内容来源管理", "Content Sources"), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onResetFeedPlatformsDefault) {
                        Text(tr("恢复默认", "Reset"), color = palette.accent)
                    }
                }
                Text(
                    tr("开启或关闭任意内容来源。关闭后将立即停止该平台的后台请求；普通用户无需任何配置即可使用全部公开来源。", "Toggle any source on/off. Disabling immediately halts background fetches."),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
                val listToShow = feedSourceStatuses.ifEmpty {
                    FeedPlatform.entries.map {
                        FeedSourceStatusInfo(
                            platform = it,
                            enabled = true,
                            configured = !it.requiresApiKey,
                            lastSuccessAtMs = 0L,
                            cachedCount = 0,
                            isTemporarilyUnavailable = false,
                            lastErrorMessage = "",
                        )
                    }
                }
                listToShow.forEach { st ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.bgElevated)
                            .border(0.7.dp, palette.divider, RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(st.platform.displayName, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                if (st.platform.requiresApiKey) {
                                    Text(
                                        text = if (st.configured) tr("已配密钥", "API Ready") else tr("需配密钥", "API Key Needed"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (st.configured) palette.accent else palette.textMuted,
                                    )
                                }
                                if (st.isTemporarilyUnavailable) {
                                    Text(
                                        text = tr("临时冷却中", "Cooldown"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.danger,
                                    )
                                }
                            }
                            val lastSync = if (st.lastSuccessAtMs > 0L) {
                                "最近更新 ${formatRelativeFeedTime(st.lastSuccessAtMs / 1000L)}"
                            } else {
                                "尚未同步"
                            }
                            Text(
                                text = "本地储备 ${st.cachedCount} 篇 · $lastSync",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                            )
                        }
                        Switch(
                            checked = st.enabled,
                            onCheckedChange = { checked -> onToggleFeedPlatform(st.platform, checked) },
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                        )
                    }
                }
            }
        }
    }

    // --- Zhihu Dual-Mode Settings Sheet (Free Basic RSS + Optional Official API Enhancement) ---
    if (showZhihuApiDialog) {
        var secretDraft by remember(zhihuAccessSecret) { mutableStateOf(zhihuAccessSecret) }
        var customRssDraft by remember(zhihuCustomRssHubUrl) { mutableStateOf(zhihuCustomRssHubUrl) }
        var showAdvancedRssHub by remember { mutableStateOf(false) }
        var customUrlError by remember { mutableStateOf<String?>(null) }
        var isTestingZhihu by remember { mutableStateOf(false) }
        var zhihuTestResult by remember { mutableStateOf<ZhihuConnectionTestResult?>(null) }
        val zhihuStatus = feedSourceStatuses.firstOrNull { it.platform == FeedPlatform.ZHIHU }
        val lastSyncText = if ((zhihuStatus?.lastSuccessAtMs ?: 0L) > 0L) {
            formatRelativeFeedTime((zhihuStatus?.lastSuccessAtMs ?: 0L) / 1000L)
        } else {
            tr("尚未同步", "Not synced yet")
        }

        ModalBottomSheet(
            onDismissRequest = { showZhihuApiDialog = false },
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("知乎内容源设置", "Zhihu Source Settings"), style = MaterialTheme.typography.titleLarge)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(palette.accentSoft)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = if (!zhihuEnabled) tr("已关闭", "Off") else zhihuHealthState.labelZh,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accent,
                        )
                    }
                }

                // Stock & Last Updated Summary Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.bgElevated)
                        .border(0.7.dp, palette.divider, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = tr(
                            "本地储备 ${zhihuStatus?.cachedCount ?: 0} 篇 · 最近更新：$lastSyncText",
                            "Cached ${zhihuStatus?.cachedCount ?: 0} items · Updated: $lastSyncText",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = tr(
                            "默认开启「RSSHub 免费基础模式」（知乎热榜 + 知乎日报），无需登录知乎或配置任何密钥。",
                            "Free RSSHub Basic Mode (Hot + Daily) works out of the box with zero login or API key.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }

                // Core Toggles Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.bgElevated)
                        .border(0.7.dp, palette.divider, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(tr("启用知乎内容源", "Enable Zhihu Feed"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(tr("关闭后立即停止知乎网络请求", "Stop all Zhihu requests when off"), style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                        }
                        Switch(
                            checked = zhihuEnabled,
                            onCheckedChange = { onToggleFeedPlatform(FeedPlatform.ZHIHU, it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                        )
                    }
                    HorizontalDivider(color = palette.divider)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(tr("知乎热榜", "Zhihu Hot List"), style = MaterialTheme.typography.bodyMedium)
                            Text(tr("按真实主题分流到游戏、二次元、日常、科技、AI 等频道", "Auto-routed across Gaming, ACG, Daily, Tech & AI channels"), style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                        }
                        Switch(
                            checked = zhihuHotEnabled,
                            enabled = zhihuEnabled,
                            onCheckedChange = onToggleZhihuHot,
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                        )
                    }
                    HorizontalDivider(color = palette.divider)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(tr("知乎日报", "Zhihu Daily"), style = MaterialTheme.typography.bodyMedium)
                            Text(tr("精选长图文，支持应用内安全排版阅读", "Curated editorial stories with native reader"), style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                        }
                        Switch(
                            checked = zhihuDailyEnabled,
                            enabled = zhihuEnabled,
                            onCheckedChange = onToggleZhihuDaily,
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                        )
                    }
                    HorizontalDivider(color = palette.divider)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(tr("知乎官方 API 增强模式（可选）", "Official API Enhancement (Optional)"), style = MaterialTheme.typography.bodyMedium)
                            Text(tr("配置个人 Access Secret 后补充搜索与回答摘要，失败时自动回退基础模式", "Optional developer.zhihu.com enhancement with automatic RSS fallback"), style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                        }
                        Switch(
                            checked = zhihuOfficialApiEnabled,
                            enabled = zhihuEnabled,
                            onCheckedChange = onToggleZhihuOfficialApi,
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                        )
                    }
                    HorizontalDivider(color = palette.divider)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(tr("确认仅摘要时自动打开完整原文", "Auto-open in-app web for summaries"), style = MaterialTheme.typography.bodyMedium)
                            Text(tr("当接口仅返回摘要时，自动进入 MikuMiku 内置网页阅读全文", "Automatically switch to in-app web reader when only summary is returned"), style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                        }
                        Switch(
                            checked = zhihuAutoOpenWebOnSummary,
                            enabled = zhihuEnabled,
                            onCheckedChange = onToggleZhihuAutoOpenWebOnSummary,
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                        )
                    }
                }

                // Zhihu Reading Mode Preference Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.bgElevated)
                        .border(0.7.dp, palette.divider, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        tr("知乎打开方式", "Zhihu Reading Mode"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                    ZhihuReadingMode.entries.forEach { mode ->
                        val selected = zhihuReadingMode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) palette.accentSoft else palette.bgSurface)
                                .border(
                                    width = if (selected) 1.dp else 0.6.dp,
                                    color = if (selected) palette.accent else palette.divider,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable { onSelectZhihuReadingMode(mode) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = mode.labelZh,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) palette.accent else palette.textPrimary,
                                )
                                Text(
                                    text = mode.descZh,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary,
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

                // Optional Official API Access Secret + Test Connection
                if (zhihuOfficialApiEnabled || zhihuAccessSecret.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.bgElevated)
                            .border(0.7.dp, palette.divider, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            tr("知乎开放平台 Access Secret（仅存本机）", "Zhihu Open Platform Access Secret (Local Only)"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        OutlinedTextField(
                            value = secretDraft,
                            onValueChange = { secretDraft = it },
                            label = { Text("Access Secret") },
                            placeholder = { Text(tr("粘贴 developer.zhihu.com 创建的密钥（可留空）", "Paste Access Secret (optional)")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    onSaveZhihuAccessSecret(secretDraft)
                                    Toast.makeText(
                                        context,
                                        if (secretDraft.isBlank()) "已清除密钥（基础订阅模式不受影响）" else "已保存知乎 Access Secret",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill),
                                modifier = Modifier.weight(1f).height(40.dp),
                            ) {
                                Text(tr("保存密钥", "Save Key"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = {
                                    if (isTestingZhihu) return@Button
                                    isTestingZhihu = true
                                    zhihuTestResult = null
                                    settingsScope.launch {
                                        zhihuTestResult = runCatching { onTestZhihuConnection(secretDraft) }.getOrElse { err ->
                                            ZhihuConnectionTestResult(
                                                ok = false,
                                                errorKind = com.bilipure.music.core.feed.providers.ZhihuApiErrorKind.NETWORK_ERROR,
                                                message = "连接异常：${err.message ?: "请检查网络"}",
                                            )
                                        }
                                        isTestingZhihu = false
                                    }
                                },
                                enabled = !isTestingZhihu,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accentSoft, contentColor = palette.accent),
                                modifier = Modifier.weight(1f).height(40.dp),
                            ) {
                                Text(
                                    text = if (isTestingZhihu) tr("测试中…", "Testing…") else tr("测试知乎连接", "Test Connection"),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        zhihuTestResult?.let { res ->
                            Text(
                                text = res.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (res.ok) palette.accent else palette.danger,
                            )
                        }
                    }
                }

                // Collapsible Advanced RSSHub Instance Settings (collapsed by default)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.bgElevated)
                        .border(0.7.dp, palette.divider, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAdvancedRssHub = !showAdvancedRssHub },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                tr("高级选项 · RSSHub 实例设置", "Advanced · RSSHub Instance"),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                if (zhihuCustomRssHubUrl.isNotBlank()) "已自定义：$zhihuCustomRssHubUrl"
                                else tr("默认多线路自动容错（展开可配置自建 HTTPS 实例）", "Auto multi-instance failover (tap to configure custom HTTPS)"),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = if (showAdvancedRssHub) tr("收起", "Hide") else tr("展开", "Expand"),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.accent,
                        )
                    }
                    if (showAdvancedRssHub) {
                        Text(
                            text = tr(
                                "内置公共实例属于第三方公益节点（hub.slarker.me / rsshub.rss.tips / rsshub.ktachibana.party），不保证永久可用，应用不会向其发送任何 Cookie 或密钥。如自建了 RSSHub，可在下方填写 HTTPS 根地址优先使用。",
                                "Built-in public RSSHub nodes are third-party services; zero cookies or secrets are ever sent. Optionally enter your own HTTPS RSSHub base URL below.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                        OutlinedTextField(
                            value = customRssDraft,
                            onValueChange = {
                                customRssDraft = it
                                customUrlError = null
                            },
                            label = { Text(tr("自定义 RSSHub 实例（可选，仅支持 HTTPS）", "Custom RSSHub Base URL (HTTPS)")) },
                            placeholder = { Text("https://rsshub.example.com") },
                            singleLine = true,
                            isError = customUrlError != null,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        customUrlError?.let { err ->
                            Text(err, style = MaterialTheme.typography.labelSmall, color = palette.danger)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val trimmed = customRssDraft.trim()
                                    if (trimmed.isBlank()) {
                                        onSaveZhihuCustomRssHubUrl("")
                                        customUrlError = null
                                        Toast.makeText(context, "已恢复默认公共 RSSHub 线路", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val err = onValidateCustomRssHubUrl(trimmed)
                                        if (err != null) {
                                            customUrlError = err
                                        } else {
                                            onSaveZhihuCustomRssHubUrl(trimmed)
                                            customUrlError = null
                                            Toast.makeText(context, "已保存自定义 RSSHub 实例", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill),
                                modifier = Modifier.weight(1f).height(38.dp),
                            ) {
                                Text(tr("保存实例", "Save Instance"), fontSize = 12.5.sp)
                            }
                            if (zhihuCustomRssHubUrl.isNotBlank()) {
                                TextButton(
                                    onClick = {
                                        customRssDraft = ""
                                        customUrlError = null
                                        onSaveZhihuCustomRssHubUrl("")
                                        Toast.makeText(context, "已清空自定义实例", Toast.LENGTH_SHORT).show()
                                    },
                                ) {
                                    Text(tr("恢复默认", "Reset"), color = palette.textSecondary)
                                }
                            }
                        }
                    }
                }

                // Clear Zhihu Cache Only Button
                val clearZhihuCacheToast = tr("已清理知乎本地缓存（不影响其他平台与收藏）", "Zhihu cache cleared")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = {
                            onClearZhihuCacheOnly()
                            Toast.makeText(context, clearZhihuCacheToast, Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.bgElevated, contentColor = palette.textPrimary),
                        modifier = Modifier.weight(1f).height(42.dp),
                    ) {
                        Text(tr("清理知乎缓存", "Clear Zhihu Cache"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = { showZhihuApiDialog = false },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill),
                        modifier = Modifier.weight(1f).height(42.dp),
                    ) {
                        Text(tr("完成", "Done"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    // --- Blocked Authors & Keywords Manager Dialog ---
    if (showBlockedFeedDialog) {
        AlertDialog(
            onDismissRequest = { showBlockedFeedDialog = false },
            containerColor = palette.bgSurface,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = { Text(tr("屏蔽作者与关键词", "Blocked Authors & Keywords")) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (articleFeedbackProfile.dislikedAuthors.isEmpty() && articleFeedbackProfile.mutedKeywords.isEmpty()) {
                        Text(tr("当前没有已屏蔽的作者或关键词。", "No blocked authors or keywords."))
                    } else {
                        if (articleFeedbackProfile.dislikedAuthors.isNotEmpty()) {
                            Text(tr("已屏蔽作者（点击移除）：", "Blocked authors (tap to remove):"), fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                            articleFeedbackProfile.dislikedAuthors.forEach { author ->
                                TextButton(onClick = { onRemoveFeedBlockedItem(author, null) }) {
                                    Text("✕ $author", color = palette.textSecondary)
                                }
                            }
                        }
                        if (articleFeedbackProfile.mutedKeywords.isNotEmpty()) {
                            Text(tr("已屏蔽关键词（点击移除）：", "Muted keywords (tap to remove):"), fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                            articleFeedbackProfile.mutedKeywords.forEach { kw ->
                                TextButton(onClick = { onRemoveFeedBlockedItem(null, kw) }) {
                                    Text("✕ $kw", color = palette.textSecondary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBlockedFeedDialog = false }) {
                    Text(tr("完成", "Done"), color = palette.accent)
                }
            },
        )
    }

    // --- Reset Feed Interest Profile Confirmation Dialog ---
    if (showResetFeedProfileConfirm) {
        val resetFeedProfileToast = tr("已重置图文推荐画像", "Feed interest profile reset")
        AlertDialog(
            onDismissRequest = { showResetFeedProfileConfirm = false },
            containerColor = palette.bgSurface,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = { Text(tr("重置图文推荐兴趣画像？", "Reset Feed Interest Profile?")) },
            text = {
                Text(tr("将清空所有图文偏好标签、屏蔽作者、屏蔽关键词和平台降权记录，不会影响歌单、音乐画像和账号登录。", "Clears feed preferences, blocked authors & muted keywords. Music taste, playlists & login are untouched."))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onResetFeedInterestProfile()
                        showResetFeedProfileConfirm = false
                        Toast.makeText(context, resetFeedProfileToast, Toast.LENGTH_SHORT).show()
                    },
                ) {
                    Text(tr("确认重置", "Reset"), color = palette.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetFeedProfileConfirm = false }) {
                    Text(tr("取消", "Cancel"), color = palette.textSecondary)
                }
            },
        )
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

    // --- Unified App Update Hub Sheet ---
    if (showAppUpdateSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAppUpdateSheet = false },
            containerColor = palette.bgSurface,
            contentColor = palette.textPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(tr("应用更新", "App Updates"), style = MaterialTheme.typography.titleLarge)
                Text(
                    text = if (!updateAvailableVersion.isNullOrBlank()) {
                        tr("发现新版本 v$updateAvailableVersion · 当前 $currentVersionDisplay", "New version v$updateAvailableVersion available · Current $currentVersionDisplay")
                    } else {
                        tr("当前版本 $currentVersionDisplay · 统一管理更新检测、线路与安装包类型", "Current $currentVersionDisplay · Manage update check, route & package type")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
                Spacer(Modifier.height(2.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.bgElevated)
                        .border(0.7.dp, palette.divider, RoundedCornerShape(18.dp)),
                ) {
                    SettingsNavRow(
                        icon = Icons.Rounded.SystemUpdate,
                        title = tr("检查更新", "Check for Updates"),
                        subtitle = if (!updateAvailableVersion.isNullOrBlank()) {
                            tr("发现新版本 v$updateAvailableVersion · 点击立即更新", "Update v$updateAvailableVersion available · Tap to update")
                        } else {
                            tr("点击立即手动多线路检测新版本", "Tap to check multi-route updates now")
                        },
                        trailingText = if (!updateAvailableVersion.isNullOrBlank()) "v$updateAvailableVersion" else tr("检测", "Check"),
                        trailingHighlight = true,
                        onClick = {
                            showAppUpdateSheet = false
                            onCheckForUpdate()
                        },
                    )
                    HorizontalDivider(color = palette.divider.copy(alpha = 0.6f), thickness = 0.6.dp)
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Update,
                        title = tr("自动检查更新", "Auto-Check for Updates"),
                        subtitle = if (autoUpdateCheckEnabled) {
                            tr("已开启 · 每 24 小时静默检测新版本并弹窗提醒", "On · Silently checks every 24 hours")
                        } else {
                            tr("已关闭 · 仅手动点击「检查更新」时检测", "Off · Manual check only")
                        },
                        checked = autoUpdateCheckEnabled,
                        onCheckedChange = onToggleAutoUpdateCheck,
                    )
                    HorizontalDivider(color = palette.divider.copy(alpha = 0.6f), thickness = 0.6.dp)
                    SettingsSelectorRow(
                        icon = Icons.Rounded.Dns,
                        title = tr("更新线路", "Update Route"),
                        subtitle = tr("中国大陆建议保持「自动选择」或「加速镜像源」", "Auto or CDN Mirror recommended in Mainland China"),
                        valueLabel = tr(updateSourcePreference.labelZh, updateSourcePreference.labelEn),
                        onClick = { showUpdateSourceSheet = true },
                    )
                    HorizontalDivider(color = palette.divider.copy(alpha = 0.6f), thickness = 0.6.dp)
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
                        HorizontalDivider(color = palette.divider.copy(alpha = 0.6f), thickness = 0.6.dp)
                        SettingsNavRow(
                            icon = Icons.Rounded.NotificationsOff,
                            title = tr("已忽略构建号 $ignoredUpdateVersionCode", "Ignored Build $ignoredUpdateVersionCode"),
                            subtitle = tr("点击恢复此版本的自动更新提醒", "Tap to restore update prompts for this build"),
                            trailingText = tr("恢复", "Reset"),
                            trailingHighlight = true,
                            onClick = {
                                onClearIgnoredUpdateVersion()
                                Toast.makeText(context, "已恢复更新提醒", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                }
            }
        }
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
                "• v1.6.1 DeepSeek 实时思考链、语音通话、应用内 Agent 与二楼双列/底栏视觉精修\n  - DeepSeek AI 助手全面升级：支持实时流式思考链（reasoning_content / <think> 自动展开与耗时统计）、全屏免提语音通话（「开始说话」实时字幕 + 首句流式播报 + 音量粒子鲸鱼律动）\n  - 新增 MikuMiku 应用内 Agent 工具调用：对话直接全站搜片挂可点视频卡片、搜歌与一键播放、查询多平台关注主播开播卡片、一句话调教算法工作室以及快捷切换页面/主题\n  - 全应用 AI 图标统一升级为随当前主题色联动的 DeepSeek 鲸鱼图标；DeepSeek 对话首页居中徽标升级为纯黑白鲸鱼 + 环绕粒子动效\n  - 二楼视频双列模式重构为无描边 B 站 16:10.5 比例卡片，每隔 5 行穿插一条由自定义推荐算法排序的横屏直播卡片（支持无声实时画面预览，平台标签移至下方简介区并按平台分色）\n  - 底部导航栏升级为无分割线小黑盒比例（首页 / 竖屏 / 居中 DeepSeek 胶囊 / 帖子 / 音乐），消息中心移至顶栏搜索右侧并隐藏私信底栏音乐胶囊，帖子外层热评支持直接点击红心点赞\n\n• v1.6.0 底部 DeepSeek AI 助手、AI 收藏续聊、新手功能引导与二楼全面升级\n  - 新增底部居中「DeepSeek AI 助手」入口：参考 X/Grok 极简对话布局，支持自动/深度思考/极速/推理模式切换、历史对话持久化与一键收藏至 AI 收藏\n  - 升级视频与评论 AI 解析：明确拆分「AI 分析（简短速览）」与「AI 总结（深度长文）」，每次生成自动归档至「设置 → AI 收藏」，支持点开任意历史记录继续与 DeepSeek 深度追问\n  - 新增首次启动 5 屏功能引导卡片（Obsidian Sakura 视觉），并支持在 MikuMiku 个人主页随时回看「功能介绍」\n  - 二楼视频专区新增「晴天模式（白蓝配色）」、顶部多平台关注主播聚合胶囊、X 风格 5 图标渐变磨砂底栏、B 站消息通知中心与重构「更多」侧边栏\n  - 帖子信息流完成五轮算法与 120Hz 滑动/图片加载性能优化：强化兴趣语义匹配与营销抽奖过滤，新增游戏/动漫/学习/美食分区与 UP 主热评预览、直播状态及头像框展示\n  - 新增 AI 智能跳过视频内嵌广告片段（含横竖屏黄色进度条标记）、虎牙实时弹幕协议修复、个人主页 X 风格改版与评论区炫彩等级名牌\n\n• v1.5.0 独立 MikuMiku 账号云同步、智能算法工作室与多平台直播扩展\n  - 新增独立 MikuMiku 账号体系（含 6 位专属 MID、相册裁切头像、心动歌单与算法偏好云同步）\n  - 全新设计「算法工作室」：支持自然语言一句话定制推荐算法、多套方案切换、兴趣分区与高级参数精细调教\n  - 扩展虎牙、斗鱼、AcFun、YouTube 与 Twitch 多平台直播聚合与本地关注管理\n\n• v1.4.0 新增 Twitch 直播聚合、轻量内置浏览器与精简帖子分区\n  - 新增 Twitch 直播聚合模块：直播页顶部支持「哔哩哔哩 / Twitch」一键切换，内置官方聚合服务免登录免配置直接浏览，支持游戏分类、语言筛选、匿名实时聊天（可选 AI 翻译）与本地关注/观看历史\n  - 新增自主轻量级内置浏览器（参考 Via 极简设计）：在「我的」页独立入口，支持快捷导航、多标签页、书签、历史、下载管理、无痕模式与广告拦截，并供知乎原文、电子书与第三方图文统一调用\n  - 精简帖子专区：严格恢复原版 B 站一级频道布局，并将第三方来源统一收纳至「其他」频道的「全部来源 ⌄」半屏面板\n\n• v1.3.0 直播、小说与电子书库上线，帖子分区重塑与更新系统优化\n  - 新增独立「直播」模块：小电视页面左滑直达 B 站直播，支持多清晰度、线路切换与实时弹幕\n  - 新增独立「小说阅读」与「电子书库」模块：支持书架同步、多书源聚合搜索、EPUB/PDF/TXT 本地导入、OPDS 书库与沉浸式阅读器\n  - 帖子专栏重构：恢复原版纯净 B 站图文帖子与完整互动体验，并将知乎（含全文/内嵌网页阅读）、机核、触乐、IT之家、爱范儿、V2EX、Bangumi 统一收纳至独立「其他」频道\n  - 开屏升级为三张高清壁纸轮播，支持在设置中自由切换模式\n  - 优化应用内检测更新：解锁全版本手动多线路检测与自动检查更新开关控制\n\n• v1.2.0 品牌升级 MikuMiku、智能储备与多线路自主更新\n  - 全面更名为 MikuMiku，新增天蓝小电视图标、1:1 高清圆角开屏画面与 5 套深浅双模主题（纯白 / 天蓝 / 薄荷青绿 / 白红 / 卡片风）\n  - 新增全应用智能内容储备与 WorkManager 后台低频预加载，帖子/视频/音乐四区榜刷新更快不白屏\n  - 重构心动模式为纯新歌个性化发现（排除已收藏及换 UP 搬运），首页每日推荐升级为 Daily 24\n  - 升级应用内自主更新：支持官方源与经验证加速镜像多线路查询与 HTTP Range 断点续传、轻量/完整双版本切换与 ECDSA 清单数字签名校验\n  - 追番模块升级为与官方原版 Kazumi 独立运行、独立更新架构\n\n• v1.1.0 小电视视频空间与帖子专栏升级\n  - 新增首页下拉二楼「小电视」视频空间、5 档画面比例调节、B 站实时弹幕与独立帖子搜索页\n\n• v1.0.0 首次开源正式版\n  - 原生 Kotlin + Compose 打造，支持游客听歌、跨平台歌单匹配、双语歌词、自动缓存与独立下载",
                "• v1.6.1 DeepSeek Live Thinking Chain, Voice Call, In-App Agent & 2F Feed/Nav Polish\n  - Upgraded DeepSeek Assistant with live streaming Chain-of-Thought (reasoning_content / <think> with duration timer), plus full-screen hands-free Voice Call (real-time ASR + sentence-streaming TTS + voice-reactive monochrome particle whale)\n  - Added MikuMiku In-App Agent tool calling: ask naturally to search & attach clickable Bilibili video cards, search & play music tracks, inspect multi-platform followed live streams, tune Algorithm Studio weights, or switch screens/themes\n  - Unified all AI icons across the app to the theme-colored DeepSeek whale icon, with a monochrome black-and-white particle whale centerpiece on DeepSeek chat\n  - Refined 2F dual-column video cards to borderless Bilibili 16:10.5 proportions, interleaving a custom-algorithm-ranked landscape live card every 5 rows with silent real-time preview and per-platform colored info badges\n  - Upgraded the divider-free bottom nav bar to Heybox proportions (Home / Vertical Video / Centered DeepSeek / Posts / Music), moved Message Center to the top-right bar, removed the floating music pill in messages, and enabled direct inline hot-comment liking in Posts\n\n• v1.6.0 Centered DeepSeek AI Assistant, AI Collection Follow-ups, Onboarding & 2F Overhaul\n  - Added centered X/Grok-style DeepSeek AI Assistant tab in the 2nd-floor bottom bar with Auto/Deep/Fast/Reasoner modes, persisted chat threads & one-tap saving to AI Collection\n  - Separated short AI Analysis from long-form AI Summary across videos & comments, auto-saving every generation into Settings → AI Collection with multi-turn DeepSeek follow-up chat\n  - Added 5-card Obsidian Sakura first-launch feature onboarding with replay entry on MikuMiku Personal Profile\n  - Added Sunny White-Blue mode for 2nd-floor Video/Posts, multi-platform Live Capsules, 5-icon frosted bottom nav bar, Bilibili Message Center & redesigned More drawer\n  - Completed 5-round Posts recommendation & 120Hz scroll/image performance optimization with topic tabs (Gaming/Anime/Study/Food), top comment previews & live status indicators\n  - Added AI ad-segment skipping (with yellow timeline markers in portrait & landscape), Huya live danmaku protocol fixes, X-style user profile & gradient level badges\n\n• v1.5.0 MikuMiku Account Cloud Sync, Algorithm Studio & Multi-Platform Live\n  - Added MikuMiku account with 6-digit MID, cropped avatar upload, Heartbeat playlist & algorithm cloud sync\n  - Redesigned Algorithm Studio with natural-language AI tuning, preset switching, topic interests & advanced controls\n  - Expanded multi-platform live aggregation across Bilibili, Huya, Douyu, AcFun, YouTube & Twitch\n\n• v1.4.0 Twitch Live Aggregation, Lightweight Built-in Browser & Streamlined Post Tabs\n  - Added Twitch live streaming module with Bilibili / Twitch switcher, zero-config built-in public gateway, categories, language filters, anonymous read-only IRC chat (optional AI translation), and local follows/history\n  - Added native Via-inspired lightweight browser accessible from Mine and shared across Zhihu articles, Z-Library/ebook links & third-party feeds with multi-tabs, bookmarks, history, downloads, incognito mode & ad blocking\n  - Streamlined post zone back to the original clean Bilibili tabs with a compact bottom-sheet source selector under Other\n\n• v1.3.0 Live Streaming, Novel & Ebook Library, Post Zone Overhaul & Updater Fixes\n  - Added native Bilibili Live streaming module with swipe navigation from Little TV, quality/route switching & real-time danmaku\n  - Added Novel Reader & Ebook Library with bookshelf, multi-source search, EPUB/PDF/TXT import, OPDS catalogs & immersive reader\n  - Restored pure native Bilibili post tabs & interactions, consolidating Zhihu (with full-text/in-app web reader), GCORES, Chuapp, ITHome, Ifanr, V2EX & Bangumi into a dedicated Other channel\n  - Upgraded splash screen to 3-artwork rotation with customizable settings\n  - Enabled manual multi-route update checks across builds with explicit auto-check toggle\n\n• v1.2.0 MikuMiku Rebrand, Smart Reserves & Multi-Route Updater\n  - Rebranded to MikuMiku with Sky Blue icon, crisp rounded splash, and 5 dual-mode light/dark themes\n  - Added persistent SQLite content reserves + battery-friendly WorkManager preloading across posts, videos & music\n  - Upgraded Heartbeat mode to pure new-track discovery and Daily 24 recommendations\n  - Upgraded in-app updater with multi-route checking, HTTP Range resumable downloads, Lite/Full edition selector, and ECDSA manifest signature verification\n  - Upgraded Anime Hub to independent companion launch with official Kazumi\n\n• v1.1.0 Little TV Video Space & Post Column Upgrade\n  - Added pull-down Little TV video feed, 5 aspect modes, real-time danmaku & dedicated post search\n\n• v1.0.0 Initial Open-Source Release\n  - Guest-ready Bilibili audio player, cross-platform playlist sync, bilingual lyrics & offline downloads",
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
