package com.bilipure.music.ui.screens.browser

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bilipure.music.core.browser.BrowserTab
import com.bilipure.music.core.browser.BrowserUrlHandler
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Safari-style Card Tab Manager for GeckoView:
 * - Separate Normal & Incognito mode switcher
 * - Real-time thumbnails (never stored for Incognito), swipe-to-close, pin tab, reorder (move left/right)
 * - Restore recently closed tab & batch close (preserving pinned tabs)
 * - Displays active GeckoView session pool count
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BrowserTabsScreen(
    tabs: List<BrowserTab>,
    activeTabId: String?,
    canRestoreClosed: Boolean,
    livePoolCount: Int,
    maxPoolCount: Int,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onTogglePinTab: (String) -> Unit = {},
    onMoveTab: (tabId: String, delta: Int) -> Unit = { _, _ -> },
    onNewTab: (incognito: Boolean) -> Unit,
    onRestoreClosed: () -> Unit,
    onCloseAll: (incognitoOnly: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current
    val activeIsIncognito = remember(tabs, activeTabId) {
        tabs.firstOrNull { it.id == activeTabId }?.isIncognito ?: false
    }
    var viewingIncognito by remember { mutableStateOf(activeIsIncognito) }
    var longPressTab by remember { mutableStateOf<BrowserTab?>(null) }

    val normalTabs = remember(tabs) { tabs.filterNot { it.isIncognito } }
    val incognitoTabs = remember(tabs) { tabs.filter { it.isIncognito } }
    val visibleTabs = if (viewingIncognito) incognitoTabs else normalTabs

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = if (viewingIncognito) "无痕标签 (${incognitoTabs.size})" else "普通标签 (${normalTabs.size})",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Text(
                    text = "GeckoView 活跃会话 $livePoolCount / $maxPoolCount · 长按卡片可固定或排序",
                    fontSize = 10.8.sp,
                    color = palette.textMuted,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (canRestoreClosed && !viewingIncognito) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(palette.bgElevated)
                            .clickable(onClick = onRestoreClosed),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Restore, contentDescription = "恢复最近关闭", tint = palette.accent, modifier = Modifier.size(19.dp))
                    }
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(palette.bgElevated)
                        .clickable { onCloseAll(viewingIncognito) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.DeleteSweep, contentDescription = "关闭全部标签", tint = palette.textSecondary, modifier = Modifier.size(19.dp))
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(palette.bgElevated)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "返回", tint = palette.textPrimary, modifier = Modifier.size(19.dp))
                }
            }
        }

        // Normal vs Incognito segmented switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.bgElevated)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(false to "普通 (${normalTabs.size})", true to "无痕 (${incognitoTabs.size})").forEach { (isInc, label) ->
                val selected = viewingIncognito == isInc
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (selected) palette.bgSurface else Color.Transparent)
                        .clickable { viewingIncognito = isInc }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 12.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) palette.accent else palette.textSecondary,
                    )
                }
            }
        }

        if (visibleTabs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Shield, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(32.dp))
                    Text(
                        text = if (viewingIncognito) "暂无无痕标签页，点击下方按钮新建" else "暂无标签页",
                        fontSize = 13.5.sp,
                        color = palette.textMuted,
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(visibleTabs, key = { it.id }) { tab ->
                    val isActive = tab.id == activeTabId
                    var offsetX by remember(tab.id) { mutableFloatStateOf(0f) }

                    Column(
                        modifier = Modifier
                            .offset { IntOffset(offsetX.roundToInt(), 0) }
                            .draggable(
                                orientation = Orientation.Horizontal,
                                state = rememberDraggableState { delta -> offsetX += delta },
                                onDragStopped = {
                                    if (abs(offsetX) > 140f && !tab.isPinned) {
                                        onCloseTab(tab.id)
                                    } else {
                                        offsetX = 0f
                                    }
                                },
                            )
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (tab.isIncognito) Color(0xFF23262F) else palette.bgSurface)
                            .border(
                                width = if (isActive) 1.8.dp else 0.7.dp,
                                color = if (isActive) palette.accent else palette.divider,
                                shape = RoundedCornerShape(16.dp),
                            )
                            .combinedClickable(
                                onClick = {
                                    onSelectTab(tab.id)
                                    onDismiss()
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    longPressTab = tab
                                },
                            ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = when {
                                    tab.isPinned -> Icons.Outlined.PushPin
                                    tab.isIncognito -> Icons.Outlined.Shield
                                    else -> Icons.Outlined.Language
                                },
                                contentDescription = null,
                                tint = if (tab.isPinned || tab.isIncognito || isActive) palette.accent else palette.textMuted,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = tab.title.ifBlank { "主页" },
                                fontSize = 12.2.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                color = if (tab.isIncognito) Color(0xFFF3F4F6) else palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .clickable { onCloseTab(tab.id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "关闭标签",
                                    tint = if (tab.isIncognito) Color(0xFF9CA3AF) else palette.textMuted,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.92f)
                                .padding(horizontal = 8.dp)
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (tab.isIncognito) Color(0xFF171920) else palette.bgElevated),
                            contentAlignment = Alignment.Center,
                        ) {
                            val thumbFile = tab.thumbnailPath.takeIf { !tab.isIncognito && it.isNotBlank() }?.let { File(it) }
                            if (thumbFile != null && thumbFile.exists()) {
                                AsyncImage(
                                    model = thumbFile,
                                    contentDescription = tab.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = if (tab.isIncognito) Icons.Outlined.Shield else Icons.Outlined.Language,
                                        contentDescription = null,
                                        tint = palette.textMuted.copy(alpha = 0.55f),
                                        modifier = Modifier.size(26.dp),
                                    )
                                    Text(
                                        text = if (tab.isHomePage) "起始页" else BrowserUrlHandler.extractHost(tab.url).ifBlank { tab.url },
                                        fontSize = 11.sp,
                                        color = if (tab.isIncognito) Color(0xFF9CA3AF) else palette.textMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = palette.divider)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(19.dp))
                    .background(palette.accentFill)
                    .clickable {
                        onNewTab(false)
                        onDismiss()
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, tint = palette.onAccentFill, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(4.dp))
                Text("新建标签页", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.onAccentFill)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(19.dp))
                    .background(palette.bgElevated)
                    .border(0.6.dp, palette.divider, RoundedCornerShape(19.dp))
                    .clickable {
                        onNewTab(true)
                        onDismiss()
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Outlined.Shield, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(17.dp))
                Spacer(Modifier.size(4.dp))
                Text("新建无痕页", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
            }
        }
    }

    val target = longPressTab
    if (target != null) {
        AlertDialog(
            onDismissRequest = { longPressTab = null },
            containerColor = palette.bgSurface,
            title = { Text(target.title.ifBlank { "标签页操作" }, fontWeight = FontWeight.Bold, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(target.url, fontSize = 11.5.sp, color = palette.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { onTogglePinTab(target.id); longPressTab = null }) {
                            Text(if (target.isPinned) "取消固定" else "固定标签", color = palette.accent, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { onMoveTab(target.id, -1); longPressTab = null }) { Text("前移", color = palette.textPrimary) }
                        TextButton(onClick = { onMoveTab(target.id, +1); longPressTab = null }) { Text("后移", color = palette.textPrimary) }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { onCloseTab(target.id); longPressTab = null }) { Text("关闭标签", color = palette.danger) }
            },
            confirmButton = {
                TextButton(onClick = { longPressTab = null }) { Text("取消", color = palette.textSecondary) }
            },
        )
    }
}
