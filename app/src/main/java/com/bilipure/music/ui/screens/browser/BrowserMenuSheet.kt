package com.bilipure.music.ui.screens.browser

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.ui.theme.LocalBiliPurePalette

enum class BrowserMenuAction {
    BOOKMARKS,
    HISTORY,
    DOWNLOADS,
    REFRESH,
    FIND_IN_PAGE,
    TRANSLATE,
    SHARE,
    COPY_LINK,
    DESKTOP_MODE,
    NIGHT_MODE,
    FULLSCREEN,
    READER_MODE,
    INCOGNITO,
    AD_BLOCK,
    TOOLBOX,
    SETTINGS,
}

/**
 * Via-inspired minimalist 4x4 grid bottom menu sheet.
 * Toggleable items highlight clearly in the current MikuMiku theme accent color.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserMenuSheet(
    isBookmarked: Boolean,
    isDesktopMode: Boolean,
    isNightMode: Boolean,
    isFullscreen: Boolean,
    isReaderMode: Boolean,
    isIncognito: Boolean,
    isAdBlockOn: Boolean,
    blockedAdsCount: Int,
    onAction: (BrowserMenuAction) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current

    data class MenuGridItem(
        val action: BrowserMenuAction,
        val label: String,
        val icon: ImageVector,
        val active: Boolean = false,
    )

    val items = listOf(
        // Row 1
        MenuGridItem(BrowserMenuAction.BOOKMARKS, "收藏", if (isBookmarked) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkAdd, isBookmarked),
        MenuGridItem(BrowserMenuAction.HISTORY, "历史", Icons.Outlined.History),
        MenuGridItem(BrowserMenuAction.DOWNLOADS, "下载", Icons.Outlined.Download),
        MenuGridItem(BrowserMenuAction.REFRESH, "刷新", Icons.Outlined.Refresh),
        // Row 2
        MenuGridItem(BrowserMenuAction.FIND_IN_PAGE, "查找", Icons.Outlined.FindInPage),
        MenuGridItem(BrowserMenuAction.TRANSLATE, "翻译", Icons.Outlined.Translate),
        MenuGridItem(BrowserMenuAction.SHARE, "分享", Icons.Outlined.Share),
        MenuGridItem(BrowserMenuAction.COPY_LINK, "复制链接", Icons.Outlined.ContentCopy),
        // Row 3
        MenuGridItem(BrowserMenuAction.DESKTOP_MODE, "桌面模式", Icons.Outlined.DesktopWindows, isDesktopMode),
        MenuGridItem(BrowserMenuAction.NIGHT_MODE, "夜间模式", Icons.Outlined.DarkMode, isNightMode),
        MenuGridItem(BrowserMenuAction.FULLSCREEN, "全屏", if (isFullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen, isFullscreen),
        MenuGridItem(BrowserMenuAction.READER_MODE, "阅读模式", Icons.Outlined.MenuBook, isReaderMode),
        // Row 4
        MenuGridItem(BrowserMenuAction.INCOGNITO, "无痕模式", Icons.Outlined.Shield, isIncognito),
        MenuGridItem(
            BrowserMenuAction.AD_BLOCK,
            if (blockedAdsCount > 0) "过滤($blockedAdsCount)" else "广告过滤",
            Icons.Outlined.Security,
            isAdBlockOn,
        ),
        MenuGridItem(BrowserMenuAction.TOOLBOX, "工具箱", Icons.Outlined.Build),
        MenuGridItem(BrowserMenuAction.SETTINGS, "设置", Icons.Outlined.Settings),
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.bgSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items.chunked(4).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    row.forEach { entry ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (entry.active) palette.accentSoft else palette.bgSurface)
                                .clickable {
                                    onDismiss()
                                    onAction(entry.action)
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = entry.icon,
                                contentDescription = entry.label,
                                tint = if (entry.active) palette.accent else palette.textPrimary.copy(alpha = 0.85f),
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = entry.label,
                                fontSize = 11.5.sp,
                                fontWeight = if (entry.active) FontWeight.Bold else FontWeight.Normal,
                                color = if (entry.active) palette.accent else palette.textSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}
