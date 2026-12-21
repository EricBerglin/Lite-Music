package com.bilipure.music.ui.screens.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.ui.theme.LocalBiliPurePalette

/**
 * Via-inspired ultra-minimal 48dp bottom bar with strictly 5 crisp linear icons (NO extra text, NO heavy shadows):
 * `[Back]  [Forward]  [Home]  [Tabs Count]  [Menu]`
 */
@Composable
fun BrowserBottomBar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    tabCount: Int,
    isIncognito: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onHome: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val bgColor = if (isIncognito) {
        if (palette.isDark) Color(0xFF191B22) else Color(0xFF23262F)
    } else {
        palette.bgSurface
    }
    val iconActive = if (isIncognito) Color(0xFFF3F4F6) else palette.textPrimary
    val iconDisabled = if (isIncognito) Color(0xFF525866) else palette.textMuted.copy(alpha = 0.36f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(bgColor)
            .navigationBarsPadding(),
    ) {
        HorizontalDivider(
            thickness = 0.5.dp,
            color = palette.divider.copy(alpha = if (isIncognito) 0.25f else 0.55f),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            // 1. Back
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    contentDescription = "后退",
                    tint = if (canGoBack) iconActive else iconActive.copy(alpha = 0.65f),
                    modifier = Modifier.size(24.dp),
                )
            }

            // 2. Forward
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(enabled = canGoForward, onClick = onForward),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = "前进",
                    tint = if (canGoForward) iconActive else iconDisabled,
                    modifier = Modifier.size(24.dp),
                )
            }

            // 3. Home
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onHome),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Home,
                    contentDescription = "主页",
                    tint = iconActive,
                    modifier = Modifier.size(22.dp),
                )
            }

            // 4. Tabs (Via-style square badge displaying live tab count)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenTabs),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(21.dp)
                        .border(
                            width = 1.6.dp,
                            color = if (isIncognito) palette.accent else iconActive,
                            shape = RoundedCornerShape(5.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (tabCount > 99) "99" else tabCount.coerceAtLeast(1).toString(),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isIncognito) palette.accent else iconActive,
                        maxLines = 1,
                    )
                }
            }

            // 5. Menu
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenMenu),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Menu,
                    contentDescription = "菜单",
                    tint = iconActive,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
