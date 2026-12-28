package com.eric.changheng.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eric.changheng.data.ChanghengRepository
import com.eric.changheng.model.AmbientCategories
import com.eric.changheng.model.AmbientPreset
import com.eric.changheng.model.AmbientSoundItem
import com.eric.changheng.model.AmbientSoundSource
import com.eric.changheng.model.AppSettings
import com.eric.changheng.ui.i18n.categoryDisplayName
import com.eric.changheng.ui.i18n.displayBadge
import com.eric.changheng.ui.i18n.displayName
import com.eric.changheng.ui.i18n.tr
import com.eric.changheng.ui.motion.ExpandingTagChip
import com.eric.changheng.ui.motion.SpringSnapSlider
import com.eric.changheng.ui.theme.LocalChanghengColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmbientMixerBottomSheet(
  settings: AppSettings,
  allSounds: List<AmbientSoundItem>,
  presets: List<AmbientPreset>,
  isPreviewing: Boolean,
  importedTotalBytes: Long,
  onDismiss: () -> Unit,
  onToggleTrack: (String) -> Unit,
  onTrackVolume: (String, Int) -> Unit,
  onMasterVolume: (Int) -> Unit,
  onTogglePreview: () -> Unit,
  onClearMix: () -> Unit,
  onSavePreset: (String) -> Unit,
  onApplyPreset: (AmbientPreset) -> Unit,
  onDeletePreset: (String) -> Unit,
  onPickImportFiles: () -> Unit,
  onDeleteImport: (String) -> Unit,
) {
  val c = LocalChanghengColors.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedCat by remember { mutableStateOf(AmbientCategories.ALL) }
  var searchQuery by remember { mutableStateOf("") }
  var showPresetInput by remember { mutableStateOf(false) }
  var presetDraft by remember { mutableStateOf("") }

  val soundMap = remember(allSounds) { allSounds.associateBy { it.id } }
  val activeIds = remember(settings.ambientMix) { settings.ambientMix.map { it.id }.toSet() }
  val builtInCount = remember(allSounds) { allSounds.count { it.source != AmbientSoundSource.IMPORTED } }

  val filteredSounds = remember(allSounds, selectedCat, searchQuery) {
    val q = searchQuery.trim().lowercase()
    allSounds.filter { item ->
      val catOk = when (selectedCat) {
        AmbientCategories.ALL -> true
        AmbientCategories.MINE -> item.source == AmbientSoundSource.IMPORTED
        else -> item.group == selectedCat
      }
      val qOk = q.isEmpty() ||
        item.name.lowercase().contains(q) ||
        item.nameEn.lowercase().contains(q) ||
        item.group.lowercase().contains(q)
      catOk && qOk
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = c.surface,
    contentColor = c.fg,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 680.dp)
        .navigationBarsPadding()
        .padding(horizontal = 18.dp),
    ) {
      // Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(tr("声音库与混音", "Sound Library & Mixer"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.fg)
        IconButton(onClick = onDismiss) {
          Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = c.muted)
        }
      }

      Column(
        modifier = Modifier
          .weight(1f, fill = false)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // Active mix section
        SectionHeader(title = tr("当前混音", "Active Mix"), trailing = "${settings.ambientMix.size} / ${ChanghengRepository.MAX_TRACKS}")

        if (settings.ambientMix.isEmpty()) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = c.surface2,
            border = BorderStroke(1.dp, c.line),
          ) {
            Text(
              text = tr("点击下方任意声音卡片，最多可同时叠加 4 种声音", "Tap any sound below to mix up to 4 tracks together"),
              color = c.muted,
              fontSize = 13.sp,
              modifier = Modifier.padding(14.dp),
            )
          }
        } else {
          settings.ambientMix.forEach { track ->
            val item = soundMap[track.id]
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(16.dp),
              color = c.surface2,
              border = BorderStroke(1.dp, c.line),
            ) {
              Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                  ) {
                    Text(
                      text = item?.displayName() ?: track.id,
                      color = c.fg,
                      fontWeight = FontWeight.SemiBold,
                      fontSize = 14.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    if (item != null) SourceBadge(item.source)
                  }
                  IconButton(
                    onClick = { onToggleTrack(track.id) },
                    modifier = Modifier.size(28.dp),
                  ) {
                    Icon(Icons.Rounded.Close, contentDescription = tr("移除", "Remove"), tint = c.muted, modifier = Modifier.size(16.dp))
                  }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                  SpringSnapSlider(
                    value = track.volume.toFloat(),
                    onValueChange = { onTrackVolume(track.id, it.roundToInt()) },
                    valueRange = 0f..100f,
                    snapStep = 5f,
                    accentColor = c.accent,
                    trackColor = c.line2,
                    modifier = Modifier.weight(1f),
                  )
                  Spacer(Modifier.width(8.dp))
                  Text(
                    text = "${track.volume}%",
                    color = c.muted,
                    fontSize = 12.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.width(36.dp),
                  )
                }
              }
            }
          }
        }

        // Master volume
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(16.dp),
          color = c.surface2,
          border = BorderStroke(1.dp, c.line),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(tr("总音量", "Master"), color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(12.dp))
            SpringSnapSlider(
              value = settings.noiseVol.toFloat(),
              onValueChange = { onMasterVolume(it.roundToInt()) },
              valueRange = 10f..100f,
              snapStep = 5f,
              accentColor = c.accent,
              trackColor = c.line2,
              modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = "${settings.noiseVol}%",
              color = c.muted,
              fontSize = 12.sp,
              style = TextStyle(fontFeatureSettings = "tnum"),
              modifier = Modifier.width(36.dp),
            )
          }
        }

        // Action Buttons Row
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = onTogglePreview,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = if (isPreviewing) c.accent else c.surface2,
              contentColor = if (isPreviewing) Color.White else c.fg,
            ),
            contentPadding = PaddingValues(vertical = 10.dp),
          ) {
            Icon(
              imageVector = if (isPreviewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(if (isPreviewing) tr("停止试听", "Stop") else tr("试听混音", "Preview"), fontSize = 13.sp)
          }

          Button(
            onClick = { showPresetInput = !showPresetInput },
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.surface2, contentColor = c.fg),
            contentPadding = PaddingValues(vertical = 10.dp),
          ) {
            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(tr("保存预设", "Save preset"), fontSize = 13.sp)
          }

          Button(
            onClick = onClearMix,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.surface2, contentColor = c.muted),
            contentPadding = PaddingValues(vertical = 10.dp),
          ) {
            Text(tr("全部关闭", "Clear all"), fontSize = 13.sp)
          }
        }

        if (showPresetInput) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = presetDraft,
              onValueChange = { presetDraft = it.take(24) },
              placeholder = { Text(tr("例如：雨夜专注", "e.g. Rainy Night"), fontSize = 13.sp) },
              singleLine = true,
              modifier = Modifier.weight(1f),
              shape = RoundedCornerShape(14.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = c.accent,
                unfocusedBorderColor = c.line2,
              ),
            )
            Button(
              onClick = {
                onSavePreset(presetDraft)
                presetDraft = ""
                showPresetInput = false
              },
              shape = RoundedCornerShape(14.dp),
              colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
            ) {
              Text(tr("保存", "Save"))
            }
          }
        }

        // Saved presets
        SectionHeader(title = tr("常用混音预设", "Saved Presets"), trailing = tr("${presets.size} 组", "${presets.size} saved"))
        if (presets.isEmpty()) {
          Text(tr("还没有保存的混音预设", "No saved mix presets yet"), color = c.faint, fontSize = 12.sp)
        } else {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(presets, key = { it.id }) { p ->
              Surface(
                shape = CircleShape,
                color = c.surface2,
                border = BorderStroke(1.dp, c.line),
                modifier = Modifier.clickable { onApplyPreset(p) },
              ) {
                Row(
                  modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(p.name, color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                  Spacer(Modifier.width(4.dp))
                  IconButton(
                    onClick = { onDeletePreset(p.id) },
                    modifier = Modifier.size(22.dp),
                  ) {
                    Icon(Icons.Rounded.Close, contentDescription = tr("删除预设", "Delete preset"), tint = c.muted, modifier = Modifier.size(14.dp))
                  }
                }
              }
            }
          }
        }

        // Explore sound library
        SectionHeader(title = tr("探索声音", "Explore Sounds"), trailing = tr("$builtInCount 种内置", "$builtInCount built-in"))

        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text(tr("搜索声音名称", "Search sounds"), fontSize = 13.sp, color = c.faint) },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(16.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = c.surface2,
            unfocusedContainerColor = c.surface2,
            focusedBorderColor = c.accent,
            unfocusedBorderColor = c.line,
          ),
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp)) {
          items(AmbientCategories.BUILTIN_ORDER, key = { it }) { cat ->
            val on = cat == selectedCat
            ExpandingTagChip(
              label = categoryDisplayName(cat),
              selected = on,
              onClick = { selectedCat = cat },
              activeBg = c.fg,
              activeFg = c.surface,
              activeBorder = c.fg,
            )
          }
        }

        // Local audio import box when in "我的音频"
        if (selectedCat == AmbientCategories.MINE) {
          val usedMb = "%.1f".format(importedTotalBytes / (1024.0 * 1024.0))
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = c.surface2,
            border = BorderStroke(1.dp, c.line),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(tr("导入本机音频（离线播放）", "Import Local Audio (Offline)"), color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(tr("已用 $usedMb / 200 MB", "Used $usedMb / 200 MB"), color = c.muted, fontSize = 12.sp)
              }
              Text(
                text = tr(
                  "仅保存在当前手机本地，绝不上传网络。支持 MP3 / M4A / WAV / FLAC / OGG，单文件上限 50 MB。",
                  "Stored locally on this device only and never uploaded. Supports MP3 / M4A / WAV / FLAC / OGG up to 50 MB each.",
                ),
                color = c.muted,
                fontSize = 12.sp,
                lineHeight = 18.sp,
              )
              OutlinedButton(
                onClick = onPickImportFiles,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, c.accent),
              ) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(tr("选择手机音频文件", "Choose Audio Files"), color = c.accent, fontWeight = FontWeight.SemiBold)
              }
            }
          }
        }

        // 2-column grid of sound cards
        if (filteredSounds.isEmpty()) {
          Text(
            text = if (selectedCat == AmbientCategories.MINE) tr("还没有导入本地音频", "No imported audio yet") else tr("没有找到匹配的声音", "No matching sounds"),
            color = c.muted,
            fontSize = 13.sp,
            modifier = Modifier.padding(vertical = 16.dp),
          )
        } else {
          val rows = remember(filteredSounds) { filteredSounds.chunked(2) }
          rows.forEach { pair ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              pair.forEach { item ->
                val isSelected = item.id in activeIds
                Surface(
                  onClick = { onToggleTrack(item.id) },
                  modifier = Modifier.weight(1f),
                  shape = RoundedCornerShape(16.dp),
                  color = if (isSelected) c.accentSoft else c.surface2,
                  border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) c.accent else c.line,
                  ),
                ) {
                  Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Text(
                        text = item.displayName(),
                        color = if (isSelected) c.accent else c.fg,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                      )
                      if (item.source == AmbientSoundSource.IMPORTED) {
                        IconButton(
                          onClick = { onDeleteImport(item.id) },
                          modifier = Modifier.size(22.dp),
                        ) {
                          Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = tr("删除", "Delete"),
                            tint = c.muted,
                            modifier = Modifier.size(16.dp),
                          )
                        }
                      }
                    }
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      SourceBadge(item.source)
                      if (isSelected) {
                        Text(tr("已加入", "Active"), color = c.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                      }
                    }
                  }
                }
              }
              if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
          }
        }

        Spacer(Modifier.height(20.dp))
      }
    }
  }
}

@Composable
private fun SectionHeader(title: String, trailing: String) {
  val c = LocalChanghengColors.current
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(title, color = c.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    Text(trailing, color = c.faint, fontSize = 12.sp, style = TextStyle(fontFeatureSettings = "tnum"))
  }
}

@Composable
fun SourceBadge(source: AmbientSoundSource) {
  val c = LocalChanghengColors.current
  val (bg, fg) = when (source) {
    AmbientSoundSource.RECORDING -> c.badgeRecBg to c.badgeRecFg
    AmbientSoundSource.SYNTH -> c.badgeSynthBg to c.badgeSynthFg
    AmbientSoundSource.GENERATED -> c.surface3 to c.muted
    AmbientSoundSource.IMPORTED -> c.accentSoft to c.accent
  }
  Box(
    modifier = Modifier
      .clip(CircleShape)
      .background(bg)
      .padding(horizontal = 7.dp, vertical = 2.dp),
  ) {
    Text(source.displayBadge(), color = fg, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
  }
}
