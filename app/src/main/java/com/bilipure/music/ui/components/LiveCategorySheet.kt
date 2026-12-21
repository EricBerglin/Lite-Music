package com.bilipure.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilipure.music.core.live.LiveCategory
import com.bilipure.music.core.live.LiveSubCategory
import com.bilipure.music.ui.theme.LocalBiliPurePalette

/**
 * Dynamic 2-level Bilibili Live Category Picker Sheet:
 * - Renders ONLY real parent categories & sub-categories returned by `Area/getList` (zero hardcoded IDs!).
 * - Supports selecting either an entire parent area ("全部") or any specific sub-category (e.g. 原神 / 虚拟歌手).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LiveCategorySheet(
    categories: List<LiveCategory>,
    selectedParentId: String?,
    selectedSubId: String?,
    onSelectParentAll: (LiveCategory) -> Unit,
    onSelectSubCategory: (LiveCategory, LiveSubCategory) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val haptic = LocalHapticFeedback.current

    val initialParent = remember(categories, selectedParentId) {
        categories.firstOrNull { it.id == selectedParentId } ?: categories.firstOrNull()
    }
    var activeParentId by remember(initialParent) { mutableStateOf(initialParent?.id.orEmpty()) }
    val activeParent = categories.firstOrNull { it.id == activeParentId } ?: categories.firstOrNull()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (palette.isDark) palette.bgSurface else Color.White,
        contentColor = palette.textPrimary,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "全部直播分区",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Text(
                    text = "共 ${categories.size} 个大区",
                    fontSize = 11.5.sp,
                    color = palette.textMuted,
                )
            }

            if (categories.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("暂未获取到直播分区列表", fontSize = 13.sp, color = palette.textSecondary)
                }
            } else {
                // Level 1: Parent category pills
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(categories, key = { it.id }) { cat ->
                        val active = cat.id == activeParent?.id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) palette.accentFill else palette.bgElevated)
                                .border(
                                    0.7.dp,
                                    if (active) Color.Transparent else palette.divider,
                                    RoundedCornerShape(50),
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    activeParentId = cat.id
                                }
                                .padding(horizontal = 13.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = cat.name,
                                fontSize = 12.8.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) palette.onAccentFill else palette.textPrimary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                HorizontalDivider(color = palette.divider, thickness = 0.7.dp)

                // Level 2: Dynamic sub-categories under active parent
                if (activeParent != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val isAllInParent = selectedParentId == activeParent.id && (selectedSubId.isNullOrBlank() || selectedSubId == "0")
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            // Parent "全部" pill
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isAllInParent) palette.accentSoft else palette.bgElevated)
                                    .border(
                                        width = if (isAllInParent) 1.dp else 0.7.dp,
                                        color = if (isAllInParent) palette.accent else palette.divider,
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectParentAll(activeParent)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = "全部${activeParent.name}",
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isAllInParent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isAllInParent) palette.accent else palette.textPrimary,
                                    maxLines = 1,
                                )
                            }

                            activeParent.children.forEach { sub ->
                                val selected = selectedParentId == activeParent.id && selectedSubId == sub.id
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) palette.accentSoft else palette.bgElevated)
                                        .border(
                                            width = if (selected) 1.dp else 0.7.dp,
                                            color = if (selected) palette.accent else palette.divider,
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectSubCategory(activeParent, sub)
                                            onDismiss()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = sub.name,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) palette.accent else palette.textPrimary,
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
}
