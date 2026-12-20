package com.bilipure.music.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.kazumi.KazumiCompanionConstants
import com.bilipure.music.core.kazumi.KazumiCompanionManager
import com.bilipure.music.core.kazumi.KazumiCompanionUiState
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import com.bilipure.music.ui.theme.pressableScale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KazumiCompanionSheet(
    manager: KazumiCompanionManager,
) {
    val uiState by manager.uiState.collectAsState()
    val legacyRecords by manager.legacyRecords.collectAsState()
    if (uiState is KazumiCompanionUiState.Idle) return

    val palette = LocalBiliPurePalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val biliPink = palette.brandAccent
    val sheetBg = if (palette.isDark) palette.bgSurface else Color.White
    val cardBg = if (palette.isDark) palette.bgElevated else Color(0xFFF6F7FA)
    val cardBorder = if (palette.isDark) Color(0x22FFFFFF) else Color(0xFFE7E9EF)
    var showLegacyList by remember { mutableStateOf(false) }
    var showLicenseDetails by remember { mutableStateOf(false) }

    val canDismiss = uiState !is KazumiCompanionUiState.Extracting &&
        uiState !is KazumiCompanionUiState.Verifying

    ModalBottomSheet(
        onDismissRequest = { if (canDismiss) manager.dismissSheet() },
        containerColor = sheetBg,
        contentColor = palette.textPrimary,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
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
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(biliPink.copy(alpha = if (palette.isDark) 0.22f else 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LiveTv,
                            contentDescription = null,
                            tint = biliPink,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Kazumi 追番组件",
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "官方原版 v${KazumiCompanionConstants.BUNDLED_VERSION_NAME} · 独立运行 · 独立更新",
                            fontSize = 11.5.sp,
                            color = palette.textSecondary,
                        )
                    }
                }
                if (canDismiss) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable { manager.dismissSheet() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭",
                            tint = palette.textMuted,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }

            // State-driven Content
            when (val state = uiState) {
                is KazumiCompanionUiState.NotInstalled -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(cardBg)
                            .border(0.7.dp, cardBorder, RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (state.isBundled) {
                                "已内置官方原版 Kazumi（arm64-v8a，约 31.3 MB），无需重新联网下载。安装一次后，后续点击「追番」即可直接秒开。"
                            } else {
                                "当前为 MikuMiku 轻量版，未内置 Kazumi 安装包。你可以前往 Kazumi 官方 GitHub 发布页安装原版应用，装好后点击「追番」即可直接启动。"
                            },
                            fontSize = 12.8.sp,
                            lineHeight = 19.sp,
                            color = palette.textPrimary,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = biliPink,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "保留官方原版签名与 libmpv 播放器，互不覆盖、各自独立更新",
                                fontSize = 11.5.sp,
                                color = palette.textSecondary,
                            )
                        }
                    }

                    // Primary Action
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .pressableScale(0.98f)
                            .clip(RoundedCornerShape(13.dp))
                            .background(biliPink)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                manager.startBundledInstall(context)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (state.isBundled) Icons.Rounded.Download else Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = if (state.isBundled) "立即安装 Kazumi（免流量）" else "前往 Kazumi 官方下载页",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                        }
                    }

                    if (!state.isBundled) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(cardBg)
                                .border(0.7.dp, cardBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    if (!manager.recheckAndOpenIfInstalled(context)) {
                                        Toast.makeText(context, "尚未检测到已安装的 Kazumi", Toast.LENGTH_SHORT).show()
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "我已安装，立即检测并打开",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textPrimary,
                            )
                        }
                    }
                }

                KazumiCompanionUiState.NeedInstallPermission -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(cardBg)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = biliPink,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "需要开启「允许安装未知应用」权限",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                        }
                        Text(
                            text = "请在系统设置中允许 MikuMiku 调起系统安装界面，开启后返回本页面将自动继续安装 Kazumi。",
                            fontSize = 12.5.sp,
                            lineHeight = 18.5.sp,
                            color = palette.textSecondary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .pressableScale(0.98f)
                            .clip(RoundedCornerShape(13.dp))
                            .background(biliPink)
                            .clickable { manager.openInstallPermissionSettings(context) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "前往开启安装权限",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }

                is KazumiCompanionUiState.Extracting -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(cardBg)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "正在从本地提取官方 Kazumi 安装包…",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "${state.progressPercent}%",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = biliPink,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                            color = biliPink,
                            trackColor = biliPink.copy(alpha = 0.16f),
                        )
                    }
                }

                KazumiCompanionUiState.Verifying -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(cardBg)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "正在校验 SHA-256 与官方签名证书…",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.textPrimary,
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                            color = biliPink,
                            trackColor = biliPink.copy(alpha = 0.16f),
                        )
                    }
                }

                KazumiCompanionUiState.WaitingInstaller -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(cardBg)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "已校验通过并调起系统安装界面",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "请在系统弹窗中点击「安装」。安装完成后返回这里会自动清理临时文件并打开 Kazumi。",
                            fontSize = 12.5.sp,
                            lineHeight = 18.5.sp,
                            color = palette.textSecondary,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(cardBg)
                                .border(0.7.dp, cardBorder, RoundedCornerShape(12.dp))
                                .clickable { manager.retryInvokeInstaller(context) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("重新调起安装", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(biliPink)
                                .clickable {
                                    if (!manager.recheckAndOpenIfInstalled(context)) {
                                        Toast.makeText(context, "尚未检测到安装完成，请先在系统界面确认安装", Toast.LENGTH_SHORT).show()
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("已装好，打开 Kazumi", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }

                is KazumiCompanionUiState.InstalledReady -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(biliPink.copy(alpha = if (palette.isDark) 0.16f else 0.08f))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = biliPink,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Kazumi v${state.versionName} 已就绪",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "临时安装包已自动清理，后续点击「追番」将直接打开 Kazumi。",
                                fontSize = 12.sp,
                                color = palette.textSecondary,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .pressableScale(0.98f)
                            .clip(RoundedCornerShape(13.dp))
                            .background(biliPink)
                            .clickable {
                                manager.launchKazumi(context)
                                manager.dismissSheet()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("立即打开 Kazumi", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                is KazumiCompanionUiState.Error -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.danger.copy(alpha = 0.10f))
                            .padding(14.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = palette.danger,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = state.reason,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            color = palette.danger,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (state.canRetry && KazumiCompanionConstants.IS_BUNDLED_EDITION) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(biliPink)
                                    .clickable { manager.startBundledInstall(context) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("重试安装", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(cardBg)
                                .border(0.7.dp, cardBorder, RoundedCornerShape(12.dp))
                                .clickable { manager.openOfficialReleasesPage(context) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("打开官方发布页", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary)
                        }
                    }
                }

                KazumiCompanionUiState.Idle -> Unit
            }

            // Preserved Legacy Anime Records (if user had saved favorites/history before migration)
            if (legacyRecords.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(cardBg)
                        .border(0.7.dp, cardBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showLegacyList = !showLegacyList },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "已保留旧版追番记录（${legacyRecords.size} 条，点击复制番名去 Kazumi 搜索）",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = if (showLegacyList) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    if (showLegacyList) {
                        legacyRecords.take(15).forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("anime_title", item.title))
                                        Toast.makeText(context, "已复制「${item.title}」", Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(vertical = 4.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${item.title}${if (item.detail.isNotBlank()) " · ${item.detail}" else ""}",
                                    fontSize = 11.5.sp,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "复制番名",
                                    tint = palette.textMuted,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }

            // GPL-3.0 Open Source License & Source Code Notice
            HorizontalDivider(color = cardBorder, thickness = 0.6.dp)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showLicenseDetails = !showLicenseDetails },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "开源许可说明：Kazumi 采用 GNU GPL-3.0 协议（原版未修改再分发）",
                        fontSize = 11.sp,
                        color = palette.textMuted,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (showLicenseDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = palette.textMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
                if (showLicenseDetails) {
                    Text(
                        text = "MikuMiku（MIT 协议）与 Kazumi（GNU GPL-3.0 协议，Copyright © Predidit）作为两个完全独立的应用分发与运行，互不链接、互不共享凭证。内置的 Kazumi APK 为官方未经任何修改的原版发行包。",
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = palette.textSecondary,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = "Kazumi 仓库",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = biliPink,
                            modifier = Modifier.clickable {
                                manager.openExternalUrl(context, KazumiCompanionConstants.OFFICIAL_REPO_URL)
                            },
                        )
                        Text(
                            text = "v${KazumiCompanionConstants.BUNDLED_VERSION_NAME} 源码包",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = biliPink,
                            modifier = Modifier.clickable {
                                manager.openExternalUrl(context, KazumiCompanionConstants.OFFICIAL_SOURCE_ARCHIVE_URL)
                            },
                        )
                        Text(
                            text = "GPL-3.0 协议全文",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = biliPink,
                            modifier = Modifier.clickable {
                                manager.openExternalUrl(context, KazumiCompanionConstants.GPL3_LICENSE_URL)
                            },
                        )
                    }
                }
            }
        }
    }
}
