package com.bilipure.music.ui.screens.browser

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.ui.theme.LocalBiliPurePalette

/**
 * Floating rounded 5-icon Via × Safari bottom toolbar:
 * `[Back (long-press history)] [Forward] [Home] [Tabs Count] [Menu (long-press quick actions)]`
 * Supports:
 * - Horizontal drag across toolbar to switch adjacent tabs
 * - Double-tap toolbar to scroll page to top
 * - Long-press Back to open tab back-history sheet
 * - Long-press Menu to trigger quick actions
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BrowserBottomBar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    tabCount: Int,
    isIncognito: Boolean,
    enableSwipeSwitchTab: Boolean = true,
    enableDoubleTapTop: Boolean = true,
    onBack: () -> Unit,
    onLongPressBack: () -> Unit = {},
    onForward: () -> Unit,
    onHome: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenMenu: () -> Unit,
    onLongPressMenu: () -> Unit = {},
    onSwipeSwitchTab: (delta: Int) -> Unit = {},
    onDoubleTapTop: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current

    val containerBg = if (isIncognito) {
        if (palette.isDark) Color(0xFF191B22) else Color(0xFF23262F)
    } else {
        palette.bgSurface
    }
    val iconActive = if (isIncognito) Color(0xFFF3F4F6) else palette.textPrimary
    val iconDisabled = if (isIncognito) Color(0xFF525866) else palette.textMuted.copy(alpha = 0.36f)
    var dragAccum by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(containerBg)
                .border(
                    width = 0.6.dp,
                    color = palette.divider.copy(alpha = if (isIncognito) 0.32f else 0.7f),
                    shape = RoundedCornerShape(24.dp),
                )
                .then(
                    if (enableSwipeSwitchTab) {
                        Modifier.pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { dragAccum = 0f },
                                onHorizontalDrag = { _, delta -> dragAccum += delta },
                                onDragEnd = {
                                    when {
                                        dragAccum > 90f -> {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSwipeSwitchTab(-1)
                                        }
                                        dragAccum < -90f -> {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSwipeSwitchTab(+1)
                                        }
                                    }
                                    dragAccum = 0f
                                },
                                onDragCancel = { dragAccum = 0f },
                            )
                        }
                    } else Modifier,
                )
                .then(
                    if (enableDoubleTapTop) {
                        Modifier.pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = { onDoubleTapTop() })
                        }
                    } else Modifier,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            // 1. Back (long press -> tab history)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = onBack,
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressBack()
                        },
                    ),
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

            // 4. Tabs Count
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

            // 5. Menu (long press -> quick actions)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = onOpenMenu,
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressMenu()
                        },
                    ),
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
