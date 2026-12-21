package com.bilipure.music.ui.screens.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.layout.ContentScale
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
 * Card-based multi-tab manager supporting:
 * - Tab thumbnails (non-incognito only), site badge, title, close button & horizontal swipe-to-close
 * - Normal / Incognito new tab creation, restore recently closed tab, and batch close all
 * - Live WebView memory-pool indicator
 */
@Composable
fun BrowserTabsScreen(
    tabs: List<BrowserTab>,
    activeTabId: String?,
    canRestoreClosed: Boolean,
    livePoolCount: Int,
    maxPoolCount: Int,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: (incognito: Boolean) -> Unit,
    onRestoreClosed: () -> Unit,
    onCloseAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "标签页 (${tabs.size})",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Text(
                    text = "活跃内核 $livePoolCount / $maxPoolCount · 后台自动冻结省内存",
                    fontSize = 11.sp,
                    color = palette.textMuted,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (canRestoreClosed) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(palette.bgElevated)
                            .clickable(onClick = onRestoreClosed),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Restore,
                            contentDescription = "恢复最近关闭",
                            tint = palette.accent,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(palette.bgElevated)
                        .clickable(onClick = onCloseAll),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteSweep,
                        contentDescription = "关闭全部标签",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(palette.bgElevated)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "返回",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }

        // Card grid
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(tabs, key = { it.id }) { tab ->
                val isActive = tab.id == activeTabId
                var offsetX by remember(tab.id) { mutableFloatStateOf(0f) }

                Column(
                    modifier = Modifier
                        .offset { IntOffset(offsetX.roundToInt(), 0) }
                        .draggable(
                            orientation = Orientation.Horizontal,
                            state = rememberDraggableState { delta -> offsetX += delta },
                            onDragStopped = {
                                if (abs(offsetX) > 150f) {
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
                        .clickable {
                            onSelectTab(tab.id)
                            onDismiss()
                        },
                ) {
                    // Card header: favicon/incognito + title + close button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (tab.isIncognito) Icons.Outlined.Shield else Icons.Outlined.Language,
                            contentDescription = null,
                            tint = if (tab.isIncognito || isActive) palette.accent else palette.textMuted,
                            modifier = Modifier.size(15.dp),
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

                    // Preview thumbnail or clean URL placeholder (incognito NEVER shows thumbnails!)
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

        HorizontalDivider(thickness = 0.5.dp, color = palette.divider)

        // Bottom actions: New Tab & New Incognito Tab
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
}
