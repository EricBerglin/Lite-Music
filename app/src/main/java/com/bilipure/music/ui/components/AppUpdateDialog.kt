package com.bilipure.music.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.update.AvailableUpdateInfo
import com.bilipure.music.core.update.UpdateConstants
import com.bilipure.music.core.update.UpdatePackageVariant
import com.bilipure.music.core.update.UpdateSourcePreference
import com.bilipure.music.core.update.UpdateUiState
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import java.io.File

/**
 * Unified Material 3 dialog controller for official MikuMiku in-app updates:
 * - Adapts seamlessly to all 5 MikuMiku theme families & Dark Mode
 * - Supports Lite/Full variant toggle, Auto/Official/Mirror route selector, live speed & route badge,
 *   ignore-this-version, SHA-256 + official cert verification, and Android unknown-sources auto-resume.
 */
@Composable
fun AppUpdateDialogHost(
    state: UpdateUiState,
    onSelectVariant: (UpdatePackageVariant) -> Unit = {},
    onSelectSource: (UpdateSourcePreference) -> Unit = {},
    onIgnoreVersion: (Long) -> Unit = {},
    onStartDownload: (AvailableUpdateInfo, UpdatePackageVariant, UpdateSourcePreference) -> Unit,
    onCancelDownload: () -> Unit,
    onRetryManualCheck: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onLaunchInstall: (File, AvailableUpdateInfo, UpdatePackageVariant) -> Unit,
    onOpenReleasesPage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val accent = palette.accent

    when (state) {
        UpdateUiState.Idle -> Unit

        is UpdateUiState.Checking -> {
            if (!state.isManual) return
            AlertDialog(
                onDismissRequest = onDismiss,
                shape = RoundedCornerShape(24.dp),
                containerColor = palette.bgSurface,
                titleContentColor = palette.textPrimary,
                textContentColor = palette.textSecondary,
                title = { Text("检查更新", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(vertical = 8.dp),
                    ) {
                        CircularProgressIndicator(
                            color = accent,
                            strokeWidth = 2.6.dp,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = "正在通过多线路检查 MikuMiku 最新正式版…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) {
                        Text("取消", color = palette.textSecondary)
                    }
                },
            )
        }

        is UpdateUiState.Available -> {
            val update = state.update
            val selectedAsset = update.assetFor(state.selectedVariant)
            val dualEdition = update.supportsDualEditions()

            AlertDialog(
                onDismissRequest = onDismiss,
                shape = RoundedCornerShape(26.dp),
                containerColor = palette.bgSurface,
                titleContentColor = palette.textPrimary,
                textContentColor = palette.textSecondary,
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = "发现新版本",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                        Text(
                            text = "${UpdateConstants.APP_DISPLAY_NAME} v${update.versionName}  ·  当前 v${state.currentVersionName} → v${update.versionName}",
                            fontSize = 12.5.sp,
                            color = palette.textSecondary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Release notes card
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.bgElevated)
                                .border(0.6.dp, palette.divider, RoundedCornerShape(14.dp))
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = "更新内容",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = update.displayNotes,
                                fontSize = 12.8.sp,
                                lineHeight = 19.sp,
                                color = palette.textSecondary,
                            )
                        }

                        // Package Variant Selector (Lite vs Full)
                        if (dualEdition) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "安装包类型",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    UpdatePackageVariant.entries.forEach { variant ->
                                        val selected = state.selectedVariant == variant
                                        val asset = update.assetFor(variant)
                                        UpdateSelectorPill(
                                            label = "${variant.labelZh} (${formatUpdateBytes(asset.sizeBytes)})",
                                            selected = selected,
                                            accent = accent,
                                            modifier = Modifier.weight(1f),
                                            onClick = { onSelectVariant(variant) },
                                        )
                                    }
                                }
                                Text(
                                    text = state.selectedVariant.shortNoteZh,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    color = palette.textMuted,
                                )
                            }
                        }

                        // Download Route Selector (Auto / Official / Mirror)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "下载线路",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                UpdateSourcePreference.entries.forEach { src ->
                                    val selected = state.selectedSource == src
                                    UpdateSelectorPill(
                                        label = when (src) {
                                            UpdateSourcePreference.AUTO -> "自动选择"
                                            UpdateSourcePreference.OFFICIAL -> "官方源"
                                            UpdateSourcePreference.MIRROR -> "加速镜像"
                                        },
                                        selected = selected,
                                        accent = accent,
                                        modifier = Modifier.weight(1f),
                                        onClick = { onSelectSource(src) },
                                    )
                                }
                            }
                        }

                        // Compact size & security footer
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "安装包大小：${formatUpdateBytes(selectedAsset.sizeBytes)}",
                                fontSize = 11.8.sp,
                                color = palette.textSecondary,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "官方正式签名校验",
                                fontSize = 11.2.sp,
                                color = palette.textMuted,
                            )
                        }

                        if (!state.isOfficialReleaseBuild) {
                            Text(
                                text = "提示：当前运行本地测试包，点击「立即更新」将下载官方正式版（${UpdateConstants.OFFICIAL_PACKAGE_NAME}）并独立安装，不会影响当前测试版数据。",
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = palette.textMuted,
                            )
                        }
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = { onIgnoreVersion(update.versionCode) }) {
                            Text("忽略此版", color = palette.textMuted, fontSize = 12.5.sp)
                        }
                        TextButton(onClick = onDismiss) {
                            Text("稍后更新", color = palette.textSecondary)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onStartDownload(update, state.selectedVariant, state.selectedSource) },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = palette.onAccent,
                        ),
                    ) {
                        Text("立即更新", fontWeight = FontWeight.Bold)
                    }
                },
            )
        }

        is UpdateUiState.Downloading -> {
            val smoothProgress by animateFloatAsState(
                targetValue = state.progress.coerceIn(0f, 1f),
                animationSpec = tween(durationMillis = 160),
                label = "updateProgress",
            )
            val pct = (state.progress * 100f).toInt().coerceIn(0, 100)
            AlertDialog(
                onDismissRequest = { /* Keep modal while downloading; use Cancel button */ },
                shape = RoundedCornerShape(26.dp),
                containerColor = palette.bgSurface,
                titleContentColor = palette.textPrimary,
                textContentColor = palette.textSecondary,
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDownload,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = "正在下载 v${state.update.versionName}",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${formatUpdateBytes(state.downloadedBytes)} / ${formatUpdateBytes(state.totalBytes)}",
                                fontSize = 12.5.sp,
                                color = palette.textSecondary,
                            )
                            Text(
                                text = "$pct%",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { smoothProgress },
                            color = accent,
                            trackColor = palette.bgElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(50)),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (state.isSwitchingRoute) {
                                    "正在切换至 ${state.activeRouteLabel}…"
                                } else {
                                    "当前线路：${state.activeRouteLabel.ifBlank { "自动线路" }}"
                                },
                                fontSize = 11.5.sp,
                                color = palette.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = formatSpeedBytesPerSec(state.speedBytesPerSec),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textSecondary,
                            )
                        }
                        Text(
                            text = "${state.activeVariant.labelZh} · 下载完成后自动校验 SHA-256 与官方签名证书",
                            fontSize = 11.sp,
                            color = palette.textMuted,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = onCancelDownload) {
                        Text("取消下载", color = palette.danger, fontWeight = FontWeight.SemiBold)
                    }
                },
            )
        }

        is UpdateUiState.Verifying -> {
            AlertDialog(
                onDismissRequest = {},
                shape = RoundedCornerShape(24.dp),
                containerColor = palette.bgSurface,
                titleContentColor = palette.textPrimary,
                textContentColor = palette.textSecondary,
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp),
                        )
                        Text("正在验证安装包", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                    }
                },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(vertical = 8.dp),
                    ) {
                        CircularProgressIndicator(
                            color = accent,
                            strokeWidth = 2.6.dp,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = "正在核验安装包 SHA-256、文件大小、包名、版本号及官方正式签名证书…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                },
                confirmButton = {},
            )
        }

        is UpdateUiState.NeedInstallPermission -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                shape = RoundedCornerShape(24.dp),
                containerColor = palette.bgSurface,
                titleContentColor = palette.textPrimary,
                textContentColor = palette.textSecondary,
                title = { Text("需要开启安装权限", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
                text = {
                    Text(
                        text = "MikuMiku v${state.update.versionName}（${state.activeVariant.labelZh}）已下载并完成全部安全校验。\n\n请在系统设置中开启「允许来自此来源的应用」，授权后返回应用将自动继续安装，无需重新下载。",
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 20.sp,
                        color = palette.textSecondary,
                    )
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("稍后", color = palette.textSecondary)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = onOpenPermissionSettings,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = palette.onAccent,
                        ),
                    ) {
                        Text("前往开启权限", fontWeight = FontWeight.Bold)
                    }
                },
            )
        }

        is UpdateUiState.ReadyToInstall -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                shape = RoundedCornerShape(24.dp),
                containerColor = palette.bgSurface,
                titleContentColor = palette.textPrimary,
                textContentColor = palette.textSecondary,
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF22A06B),
                            modifier = Modifier.size(22.dp),
                        )
                        Text("安全校验通过", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                    }
                },
                text = {
                    Text(
                        text = if (state.isOfficialReleaseBuild) {
                            "MikuMiku v${state.update.versionName}（${state.activeVariant.labelZh}）已通过 SHA-256 与官方正式签名校验。请在系统安装器中确认覆盖更新，原有歌单、收藏、历史与登录状态都会完整保留。"
                        } else {
                            "MikuMiku v${state.update.versionName}（${state.activeVariant.labelZh}）已通过 SHA-256 与官方正式签名校验。当前为测试版环境，系统安装器将安装官方正式版，不会清除测试版原有数据。"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 20.sp,
                        color = palette.textSecondary,
                    )
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("关闭", color = palette.textSecondary)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onLaunchInstall(state.apkFile, state.update, state.activeVariant) },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = palette.onAccent,
                        ),
                    ) {
                        Text("立即安装", fontWeight = FontWeight.Bold)
                    }
                },
            )
        }

        is UpdateUiState.UpToDate -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                shape = RoundedCornerShape(24.dp),
                containerColor = palette.bgSurface,
                titleContentColor = palette.textPrimary,
                textContentColor = palette.textSecondary,
                title = { Text("已是最新版本", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
                text = {
                    Text(
                        text = if (state.isOfficialReleaseBuild) {
                            "当前已安装最新正式版 MikuMiku v${state.currentVersionName}（构建号 ${state.currentVersionCode}）。\n检查线路：${state.resolvedViaRoute.displayLabel}"
                        } else {
                            "当前版本 MikuMiku v${state.currentVersionName}（构建号 ${state.currentVersionCode}）已与远端最新正式版 v${state.latestVersionName} 同步。\n检查线路：${state.resolvedViaRoute.displayLabel}"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 20.sp,
                        color = palette.textSecondary,
                    )
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onOpenReleasesPage(UpdateConstants.RELEASES_PAGE_URL)
                        }
                    ) {
                        Text("查看发布页", color = palette.textSecondary)
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) {
                        Text("知道了", color = accent, fontWeight = FontWeight.SemiBold)
                    }
                },
            )
        }

        is UpdateUiState.ManifestMissing -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                shape = RoundedCornerShape(24.dp),
                containerColor = palette.bgSurface,
                titleContentColor = palette.textPrimary,
                textContentColor = palette.textSecondary,
                title = { Text("检测到发布版本 ${state.releaseTag}", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
                text = {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 20.sp,
                        color = palette.textSecondary,
                    )
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("知道了", color = palette.textSecondary)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenReleasesPage(state.releaseUrl)
                        },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = palette.onAccent,
                        ),
                    ) {
                        Text("打开发布页", fontWeight = FontWeight.Bold)
                    }
                },
            )
        }

        is UpdateUiState.DisabledInTestBuild -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                shape = RoundedCornerShape(24.dp),
                containerColor = palette.bgSurface,
                titleContentColor = palette.textPrimary,
                textContentColor = palette.textSecondary,
                title = { Text("测试版不支持应用内更新", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
                text = {
                    Text(
                        text = "当前运行的是测试版（${state.packageName} · v${state.currentVersionName}），应用内检查更新与覆盖安装仅在正式版（${UpdateConstants.OFFICIAL_PACKAGE_NAME}）中启用，以防止误覆盖测试环境与数据。",
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 20.sp,
                        color = palette.textSecondary,
                    )
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("知道了", color = palette.textSecondary)
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onOpenReleasesPage(UpdateConstants.RELEASES_PAGE_URL)
                        }
                    ) {
                        Text("查看发布页", color = accent, fontWeight = FontWeight.SemiBold)
                    }
                },
            )
        }

        is UpdateUiState.Error -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                shape = RoundedCornerShape(24.dp),
                containerColor = palette.bgSurface,
                titleContentColor = palette.textPrimary,
                textContentColor = palette.textSecondary,
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = palette.danger,
                            modifier = Modifier.size(22.dp),
                        )
                        Text("更新遇到问题", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                    }
                },
                text = {
                    Text(
                        text = state.reason,
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 20.sp,
                        color = palette.textSecondary,
                    )
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = onDismiss) {
                            Text("关闭", color = palette.textSecondary)
                        }
                        TextButton(
                            onClick = {
                                onDismiss()
                                onOpenReleasesPage(state.releaseUrl)
                            }
                        ) {
                            Text("打开发布页", color = palette.textPrimary)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val retryTarget = state.updateForRetry
                            if (retryTarget != null) {
                                onStartDownload(retryTarget, state.retryVariant, state.retrySource)
                            } else {
                                onRetryManualCheck()
                            }
                        },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = palette.onAccent,
                        ),
                    ) {
                        Text("重试", fontWeight = FontWeight.Bold)
                    }
                },
            )
        }
    }
}

@Composable
private fun UpdateSelectorPill(
    label: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) palette.accentSoft else palette.bgElevated)
            .border(
                width = if (selected) 1.2.dp else 0.7.dp,
                color = if (selected) accent else palette.divider,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 11.8.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) accent else palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun formatUpdateBytes(bytes: Long): String {
    if (bytes <= 0L) return "未知大小"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) "%.2f MB".format(mb) else "${(bytes / 1024L).coerceAtLeast(1L)} KB"
}

private fun formatSpeedBytesPerSec(bps: Long): String {
    if (bps <= 0L) return "连接中…"
    val mbps = bps / (1024.0 * 1024.0)
    return if (mbps >= 1.0) "%.2f MB/s".format(mbps) else "${(bps / 1024L).coerceAtLeast(1L)} KB/s"
}
