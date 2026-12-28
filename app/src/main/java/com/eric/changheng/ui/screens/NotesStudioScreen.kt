package com.eric.changheng.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.eric.changheng.data.DeepSeekAction
import com.eric.changheng.data.DeepSeekChatTurn
import com.eric.changheng.data.DeepSeekResponse
import com.eric.changheng.data.NoteMediaManager
import com.eric.changheng.model.MindMapNode
import com.eric.changheng.model.NoteChecklistItem
import com.eric.changheng.model.NoteFolder
import com.eric.changheng.model.NoteItem
import com.eric.changheng.model.NotePaperStyle
import com.eric.changheng.ui.i18n.LocalIsEnglish
import com.eric.changheng.ui.i18n.tr
import com.eric.changheng.ui.motion.SpringProgressBar
import com.eric.changheng.ui.motion.pressableScale
import com.eric.changheng.ui.theme.LocalChanghengColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

private val MiNoteGold = Color(0xFFF4B41A)
private val MiNoteDeleteRed = Color(0xFFE8503A)

// =========================================================================
// Full-Screen Immersive HyperOS Xiaomi Notes Viewer & Editor
// Matches Screenshots 1 (Edit + 6-icon pill), 2 (⋮ More menu), 3 (View + bottom AI chat bar)
// =========================================================================

@Composable
internal fun NoteEditorFullScreenDialog(
  initialNote: NoteItem,
  folders: List<NoteFolder>,
  mediaManager: NoteMediaManager,
  autoOpenSketch: Boolean,
  autoStartVoice: Boolean,
  deepSeekHasKey: Boolean = false,
  deepSeekModel: String = "deepseek-chat",
  onToggleDeepSeekModel: (String) -> Unit = {},
  onOpenDeepSeekSettings: () -> Unit = {},
  onRunDeepSeekAction: suspend (DeepSeekAction, String, String, String) -> Result<DeepSeekResponse> = { _, _, _, _ ->
    Result.failure(IllegalStateException("Not configured"))
  },
  onRunDeepSeekChat: (suspend (String, String, List<DeepSeekChatTurn>, String) -> Result<DeepSeekResponse>)? = null,
  onPinToHomeScreen: (NoteItem) -> Unit = {},
  onEmitToast: (zh: String, en: String) -> Unit = { _, _ -> },
  onDismiss: () -> Unit,
  onSave: (NoteItem) -> NoteItem?,
  onMoveToTrash: (String) -> Unit,
  onShareText: (String, String, Boolean) -> Unit,
  onShareLongImage: (NoteItem) -> Unit,
  onSendChecklistToTodayTask: (String) -> Unit,
) {
  val c = LocalChanghengColors.current
  val isEn = LocalIsEnglish.current
  val context = LocalContext.current

  var noteId by remember(initialNote.id) { mutableStateOf(initialNote.id) }
  var title by remember(initialNote.id) { mutableStateOf(initialNote.title) }
  var body by remember(initialNote.id) { mutableStateOf(initialNote.body) }
  val undoStack = remember(initialNote.id) { mutableStateListOf<String>() }
  val redoStack = remember(initialNote.id) { mutableStateListOf<String>() }
  fun updateBodyWithHistory(next: String) {
    if (next == body) return
    undoStack.add(body)
    if (undoStack.size > 40) undoStack.removeAt(0)
    redoStack.clear()
    body = next
  }

  var folderId by remember(initialNote.id) { mutableStateOf(initialNote.folderId) }
  var pinned by remember(initialNote.id) { mutableStateOf(initialNote.pinned) }
  var isPrivate by remember(initialNote.id) { mutableStateOf(initialNote.isPrivate) }
  var reminderAt by remember(initialNote.id) { mutableStateOf(initialNote.reminderAt) }
  var reminderFired by remember(initialNote.id) { mutableStateOf(initialNote.reminderFired) }
  var paperStyle by remember(initialNote.id) { mutableStateOf(initialNote.paperStyle) }
  var checklist by remember(initialNote.id) { mutableStateOf(initialNote.checklist) }
  var images by remember(initialNote.id) { mutableStateOf(initialNote.images) }
  var audios by remember(initialNote.id) { mutableStateOf(initialNote.audios) }
  var mindMap by remember(initialNote.id) { mutableStateOf(initialNote.mindMap) }

  // Existing notes open in View Mode (Screenshot 3 with bottom AI bar); new notes start in Edit Mode (Screenshot 1)
  var isEditing by remember(initialNote.id) {
    mutableStateOf(initialNote.id.isBlank() || autoOpenSketch || autoStartVoice)
  }
  var previewMode by remember { mutableStateOf(false) }
  var showPaperPicker by remember { mutableStateOf(false) }
  var showMoreMenu by remember { mutableStateOf(false) }
  var showShareMenu by remember { mutableStateOf(false) }
  var showMoveFolderDialog by remember { mutableStateOf(false) }
  var showReminderDialog by remember { mutableStateOf(false) }
  var showFormatBar by remember { mutableStateOf(false) }
  var showAttachBar by remember { mutableStateOf(false) }
  var showSketchDialog by remember { mutableStateOf(autoOpenSketch) }
  var showAiDialog by remember { mutableStateOf(false) }
  var zoomImageFile by remember { mutableStateOf<String?>(null) }
  var newChecklistDraft by remember { mutableStateOf("") }
  var showChecklistInput by remember { mutableStateOf(initialNote.checklist.isNotEmpty()) }

  // Voice recording & playback live state
  var isRecording by remember { mutableStateOf(false) }
  var recordSec by remember { mutableIntStateOf(0) }
  val waveBars = remember { mutableStateListOf<Float>().apply { repeat(20) { add(0.15f) } } }
  var playingAudioId by remember { mutableStateOf<String?>(null) }
  var playProgress by remember { mutableFloatStateOf(0f) }

  fun buildCurrentNote(): NoteItem = NoteItem(
    id = noteId,
    title = title,
    body = body,
    updatedAt = System.currentTimeMillis(),
    createdAt = initialNote.createdAt,
    folderId = folderId,
    pinned = pinned,
    isPrivate = isPrivate,
    reminderAt = reminderAt,
    reminderFired = reminderFired,
    deletedAt = null,
    paperStyle = paperStyle,
    checklist = checklist,
    images = images,
    audios = audios,
    mindMap = mindMap,
  )

  fun persistNote(): NoteItem? {
    val cur = buildCurrentNote()
    val hasAny = cur.title.isNotBlank() || cur.body.isNotBlank() || cur.checklist.isNotEmpty() ||
      cur.images.isNotEmpty() || cur.audios.isNotEmpty() || cur.mindMap != null
    if (!hasAny) return null
    val saved = onSave(cur)
    if (saved != null) noteId = saved.id
    return saved
  }

  fun beginVoiceRecording() {
    val res = mediaManager.startRecording()
    if (res.isSuccess) {
      isRecording = true
      recordSec = 0
    }
  }

  val micPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    if (granted) beginVoiceRecording()
  }

  fun requestOrStartRecording() {
    val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    if (ok) beginVoiceRecording() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
  }

  val imagePickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.GetContent(),
  ) { uri: Uri? ->
    if (uri != null) {
      mediaManager.importImageUri(uri).onSuccess { att ->
        images = images + att
        persistNote()
      }
    }
  }

  LaunchedEffect(autoStartVoice) {
    if (autoStartVoice) requestOrStartRecording()
  }

  LaunchedEffect(isRecording) {
    while (isRecording) {
      delay(120L)
      recordSec = mediaManager.currentRecordElapsedSec()
      val amp = mediaManager.currentRecordAmplitudeNormalized()
      if (waveBars.size >= 20) waveBars.removeAt(0)
      waveBars.add(amp)
    }
  }

  LaunchedEffect(playingAudioId) {
    while (playingAudioId != null) {
      delay(150L)
      if (mediaManager.currentlyPlayingId() != playingAudioId) {
        playingAudioId = null
        playProgress = 0f
      } else {
        playProgress = mediaManager.playbackProgress()
      }
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      mediaManager.stopPlayback()
      if (isRecording) mediaManager.stopRecording(save = false)
    }
  }

  val defaultCanvasBg = if (c.isDark) Color(0xFF000000) else Color(0xFFFFFFFF)
  val paperBg = paperBackgroundColor(paperStyle, defaultCanvasBg, c.isDark)
  val paperFg = paperForegroundColor(paperStyle, if (c.isDark) Color(0xFFF4F4F6) else Color(0xFF19191C), c.isDark)
  val paperMuted = paperMutedColor(paperStyle, if (c.isDark) Color(0xFF8E8E98) else Color(0xFF72727A), c.isDark)
  val paperLine = paperLineColor(paperStyle, if (c.isDark) Color(0x1CFFFFFF) else Color(0x14000000), c.isDark)
  val pillBarBg = if (c.isDark && paperStyle == NotePaperStyle.DEFAULT) Color(0xFF1E1E21)
    else if (paperStyle == NotePaperStyle.WARM_PAPER || paperStyle == NotePaperStyle.MIST_JADE) Color(0x14000000)
    else if (c.isDark) Color(0xFF1E1E21) else Color(0xFFF0F0F3)
  val menuBg = if (c.isDark) Color(0xFF252528) else Color(0xFFFFFFFF)

  val dateTimeText = remember(initialNote.updatedAt, isEn) {
    if (isEn) SimpleDateFormat("MMM d, yyyy HH:mm", Locale.ENGLISH).format(Date(initialNote.updatedAt))
    else SimpleDateFormat("yyyy年M月d日 HH:mm", Locale.CHINA).format(Date(initialNote.updatedAt))
  }
  val totalChars = title.length + body.length
  val curFolderName = folders.find { it.id == folderId }?.name

  Dialog(
    onDismissRequest = {
      persistNote()
      onDismiss()
    },
    properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = false),
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(paperBg)
        .statusBarsPadding()
        .navigationBarsPadding()
        .imePadding(),
    ) {
      // Live Paper Texture Pattern behind editor
      if (paperStyle == NotePaperStyle.GRID || paperStyle == NotePaperStyle.LINED || paperStyle == NotePaperStyle.DOTS) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val step = 28.dp.toPx()
          when (paperStyle) {
            NotePaperStyle.GRID -> {
              var x = step
              while (x < size.width) { drawLine(paperLine, Offset(x, 0f), Offset(x, size.height), 1f); x += step }
              var y = step
              while (y < size.height) { drawLine(paperLine, Offset(0f, y), Offset(size.width, y), 1f); y += step }
            }
            NotePaperStyle.LINED -> {
              var y = 120.dp.toPx()
              while (y < size.height) { drawLine(paperLine, Offset(18.dp.toPx(), y), Offset(size.width - 18.dp.toPx(), y), 1f); y += 30.dp.toPx() }
            }
            NotePaperStyle.DOTS -> {
              var y = step
              while (y < size.height) {
                var x = step
                while (x < size.width) { drawCircle(paperLine, 1.4.dp.toPx(), Offset(x, y)); x += step }
                y += step
              }
            }
            else -> Unit
          }
        }
      }

      Column(modifier = Modifier.fillMaxSize()) {
        // ============================================================
        // 1. Top Bar: Edit Mode (< | ↩ ↪ ✓) vs View Mode (< | 📤 ⋮)
        // ============================================================
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = { persistNote(); onDismiss() }) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBackIos, tr("保存并返回", "Save & Back"), tint = paperFg, modifier = Modifier.size(20.dp))
          }

          if (isEditing) {
            // Screenshot 1 Top-Right: Undo | Redo | Checkmark ✓
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              IconButton(
                onClick = {
                  if (undoStack.isNotEmpty()) {
                    redoStack.add(body)
                    body = undoStack.removeAt(undoStack.lastIndex)
                  }
                },
                enabled = undoStack.isNotEmpty(),
              ) {
                Icon(
                  Icons.AutoMirrored.Rounded.Undo,
                  tr("撤销", "Undo"),
                  tint = if (undoStack.isNotEmpty()) paperFg else paperMuted.copy(alpha = 0.35f),
                  modifier = Modifier.size(22.dp),
                )
              }
              IconButton(
                onClick = {
                  if (redoStack.isNotEmpty()) {
                    undoStack.add(body)
                    body = redoStack.removeAt(redoStack.lastIndex)
                  }
                },
                enabled = redoStack.isNotEmpty(),
              ) {
                Icon(
                  Icons.AutoMirrored.Rounded.Redo,
                  tr("重做", "Redo"),
                  tint = if (redoStack.isNotEmpty()) paperFg else paperMuted.copy(alpha = 0.35f),
                  modifier = Modifier.size(22.dp),
                )
              }
              IconButton(
                onClick = {
                  persistNote()
                  isEditing = false
                  showFormatBar = false
                  showAttachBar = false
                },
              ) {
                Icon(Icons.Rounded.Check, tr("完成编辑", "Done"), tint = paperFg, modifier = Modifier.size(25.dp))
              }
            }
          } else {
            // Screenshot 3 Top-Right: Share 📤 | More ⋮
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
              Box {
                IconButton(onClick = { showShareMenu = true }) {
                  Icon(Icons.Outlined.IosShare, tr("分享", "Share"), tint = paperFg, modifier = Modifier.size(22.dp))
                }
                DropdownMenu(
                  expanded = showShareMenu,
                  onDismissRequest = { showShareMenu = false },
                  containerColor = menuBg,
                  shape = RoundedCornerShape(20.dp),
                ) {
                  DropdownMenuItem(
                    text = { Text(tr("生成长图分享", "Share as Long Image"), color = paperFg, fontSize = 15.sp) },
                    onClick = {
                      showShareMenu = false
                      val saved = persistNote() ?: buildCurrentNote()
                      onShareLongImage(saved)
                    },
                  )
                  DropdownMenuItem(
                    text = { Text(tr("发送到小米笔记", "Send to Xiaomi Notes"), color = paperFg, fontSize = 15.sp) },
                    onClick = {
                      showShareMenu = false
                      onShareText(title, buildShareablePlainText(body, checklist, mindMap), true)
                    },
                  )
                  DropdownMenuItem(
                    text = { Text(tr("系统文字分享", "Share as Text"), color = paperFg, fontSize = 15.sp) },
                    onClick = {
                      showShareMenu = false
                      onShareText(title, buildShareablePlainText(body, checklist, mindMap), false)
                    },
                  )
                }
              }

              // Screenshot 2 Exact More Menu (⋮)
              Box {
                IconButton(onClick = { showMoreMenu = true }) {
                  Icon(Icons.Rounded.MoreVert, tr("更多", "More"), tint = paperFg, modifier = Modifier.size(23.dp))
                }
                DropdownMenu(
                  expanded = showMoreMenu,
                  onDismissRequest = { showMoreMenu = false },
                  containerColor = menuBg,
                  shape = RoundedCornerShape(24.dp),
                  modifier = Modifier.width(196.dp),
                ) {
                  DropdownMenuItem(
                    text = { Text(tr("更换背景", "Change Background"), color = paperFg, fontSize = 16.sp) },
                    onClick = { showMoreMenu = false; showPaperPicker = !showPaperPicker },
                  )
                  DropdownMenuItem(
                    text = { Text(if (pinned) tr("取消置顶", "Unpin Note") else tr("置顶笔记", "Pin Note"), color = paperFg, fontSize = 16.sp) },
                    onClick = {
                      showMoreMenu = false
                      pinned = !pinned
                      persistNote()
                      onEmitToast(if (pinned) "已置顶笔记" else "已取消置顶", if (pinned) "Note pinned" else "Note unpinned")
                    },
                  )
                  DropdownMenuItem(
                    text = { Text(if (isPrivate) tr("取消私密", "Remove Privacy") else tr("设为私密", "Set as Private"), color = paperFg, fontSize = 16.sp) },
                    onClick = {
                      showMoreMenu = false
                      isPrivate = !isPrivate
                      persistNote()
                      onEmitToast(
                        if (isPrivate) "已移入「私密笔记」" else "已取消私密并恢复显示",
                        if (isPrivate) "Moved to Private Notes" else "Removed from Private Notes",
                      )
                    },
                  )
                  DropdownMenuItem(
                    text = { Text(tr("移动到", "Move to Folder"), color = paperFg, fontSize = 16.sp) },
                    onClick = { showMoreMenu = false; showMoveFolderDialog = true },
                  )
                  DropdownMenuItem(
                    text = { Text(tr("设置提醒", "Set Reminder"), color = paperFg, fontSize = 16.sp) },
                    onClick = { showMoreMenu = false; showReminderDialog = true },
                  )
                  DropdownMenuItem(
                    text = { Text(tr("发送到桌面", "Pin to Home Screen"), color = paperFg, fontSize = 16.sp) },
                    onClick = {
                      showMoreMenu = false
                      val saved = persistNote() ?: buildCurrentNote()
                      onPinToHomeScreen(saved)
                    },
                  )
                  DropdownMenuItem(
                    text = { Text(tr("删除", "Delete"), color = MiNoteDeleteRed, fontSize = 16.sp, fontWeight = FontWeight.Medium) },
                    onClick = {
                      showMoreMenu = false
                      if (noteId.isNotBlank()) onMoveToTrash(noteId) else onDismiss()
                    },
                  )
                }
              }
            }
          }
        }

        // Optional Paper Style Selector Bar (when "更换背景" is tapped)
        AnimatedVisibility(visible = showPaperPicker) {
          LazyRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(NotePaperStyle.entries, key = { it.name }) { style ->
              val sel = paperStyle == style
              Surface(
                onClick = { paperStyle = style; persistNote() },
                shape = CircleShape,
                color = if (sel) MiNoteGold.copy(alpha = 0.2f) else pillBarBg,
                border = BorderStroke(1.dp, if (sel) MiNoteGold else paperLine),
              ) {
                Text(
                  text = if (isEn) style.labelEn else style.labelZh,
                  color = if (sel) MiNoteGold else paperMuted,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
              }
            }
          }
        }

        // ============================================================
        // 2. Scrollable Note Content Area
        // ============================================================
        Column(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 6.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          // Subtle Folder / Privacy / Reminder chip row (matching Screenshot 2: [📁 身体])
          if (!curFolderName.isNullOrBlank() || isPrivate || reminderAt != null) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (!curFolderName.isNullOrBlank()) {
                Surface(
                  onClick = { showMoveFolderDialog = true },
                  shape = RoundedCornerShape(10.dp),
                  color = pillBarBg,
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                  ) {
                    Icon(Icons.Outlined.Folder, null, tint = paperFg, modifier = Modifier.size(14.dp))
                    Text(curFolderName, color = paperFg, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                  }
                }
              }
              if (isPrivate) {
                Surface(shape = RoundedCornerShape(10.dp), color = MiNoteGold.copy(alpha = 0.16f)) {
                  Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Icon(Icons.Rounded.Lock, null, tint = MiNoteGold, modifier = Modifier.size(13.dp))
                    Text(tr("私密", "Private"), color = MiNoteGold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                  }
                }
              }
              reminderAt?.let { ts ->
                val remText = remember(ts, isEn) {
                  SimpleDateFormat(if (isEn) "MMM d HH:mm" else "M月d日 HH:mm", Locale.getDefault()).format(Date(ts))
                }
                Surface(
                  onClick = { showReminderDialog = true },
                  shape = RoundedCornerShape(10.dp),
                  color = c.accentSoft,
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Icon(Icons.Rounded.Alarm, null, tint = c.accent, modifier = Modifier.size(13.dp))
                    Text(remText, color = c.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                  }
                }
              }
            }
          }

          // Title
          if (isEditing) {
            BasicTextField(
              value = title,
              onValueChange = { title = it.take(120) },
              textStyle = TextStyle(color = paperFg, fontSize = 26.sp, fontWeight = FontWeight.Bold),
              cursorBrush = SolidColor(MiNoteGold),
              singleLine = false,
              maxLines = 3,
              decorationBox = { inner ->
                if (title.isEmpty()) Text(tr("未命名笔记", "Untitled Note"), color = paperMuted.copy(alpha = 0.45f), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                inner()
              },
              modifier = Modifier.fillMaxWidth(),
            )
          } else {
            Text(
              text = title.ifBlank { tr("未命名笔记", "Untitled Note") },
              color = if (title.isBlank()) paperMuted.copy(alpha = 0.45f) else paperFg,
              fontSize = 26.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier
                .fillMaxWidth()
                .clickable { isEditing = true },
            )
          }

          // Exact Xiaomi Metadata Line: 2026年12月20日 14:56 | 6字
          Text(
            text = "$dateTimeText  |  ${tr("${totalChars}字", "$totalChars chars")}",
            color = paperMuted,
            fontSize = 12.sp,
            style = TextStyle(fontFeatureSettings = "tnum"),
          )

          // Body: Rich Preview OR View Mode (tap to edit) OR Edit Mode (with Screenshot 1 "开始书写 或 [创建思维笔记]")
          if (previewMode) {
            RichNoteMarkdownPreview(
              body = body,
              textColor = paperFg,
              mutedColor = paperMuted,
              accentColor = MiNoteGold,
              highlightBg = MiNoteGold.copy(alpha = 0.28f),
            )
          } else if (!isEditing) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .clickable { isEditing = true }
                .padding(vertical = 4.dp),
            ) {
              if (body.isBlank()) {
                Text(
                  tr("点击此处开始编辑…", "Tap here to start editing..."),
                  color = paperMuted.copy(alpha = 0.45f),
                  fontSize = 16.sp,
                )
              } else {
                RichNoteMarkdownPreview(
                  body = body,
                  textColor = paperFg,
                  mutedColor = paperMuted,
                  accentColor = MiNoteGold,
                  highlightBg = MiNoteGold.copy(alpha = 0.28f),
                )
              }
            }
          } else {
            // Screenshot 1 Empty Hint: "开始书写 或 [☷ 创建思维笔记]"
            if (body.isEmpty() && mindMap == null) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 4.dp),
              ) {
                Text(
                  text = tr("开始书写 或", "Start writing or"),
                  color = paperMuted.copy(alpha = 0.65f),
                  fontSize = 16.sp,
                )
                Surface(
                  onClick = {
                    mindMap = MindMapOps.defaultRoot(title, isEn)
                    persistNote()
                  },
                  shape = RoundedCornerShape(10.dp),
                  color = Color(0x28F4B41A),
                  border = BorderStroke(0.8.dp, Color(0x55F4B41A)),
                  modifier = Modifier.pressableScale(0.95f),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                  ) {
                    Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, null, tint = MiNoteGold, modifier = Modifier.size(14.dp))
                    Text(
                      text = tr("创建思维笔记", "Create Mind Map"),
                      color = MiNoteGold,
                      fontSize = 13.sp,
                      fontWeight = FontWeight.SemiBold,
                    )
                  }
                }
              }
            }

            BasicTextField(
              value = body,
              onValueChange = { updateBodyWithHistory(it.take(25_000)) },
              textStyle = TextStyle(color = paperFg, fontSize = 17.sp, lineHeight = 27.sp),
              cursorBrush = SolidColor(MiNoteGold),
              decorationBox = { inner ->
                Box(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                  inner()
                }
              },
              modifier = Modifier.fillMaxWidth(),
            )
          }

          // 3. Inline Checklist Block (with "Send to Today's Pomodoro Tasks")
          if (showChecklistInput || checklist.isNotEmpty()) {
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(18.dp),
              color = pillBarBg,
              border = BorderStroke(0.8.dp, paperLine),
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    tr("待办清单 (${checklist.count { it.checked }}/${checklist.size})", "Checklist (${checklist.count { it.checked }}/${checklist.size})"),
                    color = paperMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
                checklist.forEach { item ->
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    IconButton(
                      onClick = {
                        checklist = checklist.map { if (it.id == item.id) it.copy(checked = !it.checked) else it }
                        persistNote()
                      },
                      modifier = Modifier.size(28.dp),
                    ) {
                      Icon(
                        if (item.checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        null,
                        tint = if (item.checked) MiNoteGold else paperMuted,
                        modifier = Modifier.size(19.dp),
                      )
                    }
                    Text(
                      text = item.text,
                      color = if (item.checked) paperMuted else paperFg,
                      fontSize = 14.sp,
                      textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None,
                      modifier = Modifier.weight(1f),
                    )
                    if (!item.checked) {
                      Surface(
                        onClick = { onSendChecklistToTodayTask(item.text) },
                        shape = CircleShape,
                        color = MiNoteGold.copy(alpha = 0.16f),
                      ) {
                        Row(
                          modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                          Text(tr("转番茄任务", "To Task"), color = MiNoteGold, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                          Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = MiNoteGold, modifier = Modifier.size(11.dp))
                        }
                      }
                    }
                    IconButton(
                      onClick = { checklist = checklist.filterNot { it.id == item.id }; persistNote() },
                      modifier = Modifier.size(26.dp),
                    ) {
                      Icon(Icons.Rounded.Close, null, tint = paperMuted, modifier = Modifier.size(15.dp))
                    }
                  }
                }
                if (isEditing || showChecklistInput) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    OutlinedTextField(
                      value = newChecklistDraft,
                      onValueChange = { newChecklistDraft = it.take(100) },
                      placeholder = { Text(tr("添加一条待办清单…", "Add checklist item..."), fontSize = 13.sp, color = paperMuted) },
                      singleLine = true,
                      modifier = Modifier.weight(1f),
                      shape = RoundedCornerShape(12.dp),
                    )
                    Surface(
                      onClick = {
                        val txt = newChecklistDraft.trim()
                        if (txt.isNotEmpty()) {
                          checklist = checklist + NoteChecklistItem(id = "chk-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(4)}", text = txt)
                          newChecklistDraft = ""
                          persistNote()
                        }
                      },
                      shape = CircleShape,
                      color = MiNoteGold,
                      modifier = Modifier.size(38.dp),
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Add, null, tint = Color(0xFF1A1408), modifier = Modifier.size(20.dp))
                      }
                    }
                  }
                }
              }
            }
          }

          // 4. Live Voice Recorder Panel & Attached Voice Memos
          if (isRecording) {
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(18.dp),
              color = MiNoteDeleteRed.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, MiNoteDeleteRed.copy(alpha = 0.45f)),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(MiNoteDeleteRed))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text(
                    tr("正在录音 · %02d:%02d".format(recordSec / 60, recordSec % 60), "Recording · %02d:%02d".format(recordSec / 60, recordSec % 60)),
                    color = MiNoteDeleteRed,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                  )
                  Row(
                    modifier = Modifier.fillMaxWidth().height(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    waveBars.forEach { h ->
                      Box(
                        modifier = Modifier
                          .weight(1f)
                          .height((h * 22f).coerceAtLeast(3f).dp)
                          .clip(CircleShape)
                          .background(MiNoteDeleteRed.copy(alpha = 0.85f)),
                      )
                    }
                  }
                }
                Surface(
                  onClick = {
                    val savedAudio = mediaManager.stopRecording(save = true)
                    isRecording = false
                    if (savedAudio != null) {
                      audios = audios + savedAudio
                      persistNote()
                    }
                  },
                  shape = CircleShape,
                  color = MiNoteDeleteRed,
                  modifier = Modifier.size(40.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Stop, tr("停止录音", "Stop recording"), tint = Color.White, modifier = Modifier.size(20.dp))
                  }
                }
              }
            }
          }

          if (audios.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              audios.forEachIndexed { idx, aud ->
                val isPlaying = playingAudioId == aud.id
                Surface(
                  modifier = Modifier.fillMaxWidth(),
                  shape = RoundedCornerShape(16.dp),
                  color = pillBarBg,
                  border = BorderStroke(0.8.dp, if (isPlaying) MiNoteGold else paperLine),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Surface(
                      onClick = {
                        val started = mediaManager.togglePlayAudio(aud) {
                          playingAudioId = null
                          playProgress = 0f
                        }
                        playingAudioId = if (started) aud.id else null
                      },
                      shape = CircleShape,
                      color = MiNoteGold.copy(alpha = 0.18f),
                      modifier = Modifier.size(36.dp),
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = MiNoteGold, modifier = Modifier.size(20.dp))
                      }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(tr("语音记录 #${idx + 1}", "Voice Memo #${idx + 1}"), color = paperFg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                          "%02d:%02d".format(aud.durationSec / 60, aud.durationSec % 60),
                          color = paperMuted,
                          fontSize = 11.sp,
                          style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                      }
                      SpringProgressBar(
                        progress = if (isPlaying) playProgress else 0f,
                        color = MiNoteGold,
                        trackColor = paperLine,
                        height = 4.dp,
                      )
                    }
                    IconButton(
                      onClick = {
                        if (isPlaying) {
                          mediaManager.stopPlayback()
                          playingAudioId = null
                        }
                        mediaManager.deleteAudioFile(aud.fileName)
                        audios = audios.filterNot { it.id == aud.id }
                        persistNote()
                      },
                      modifier = Modifier.size(28.dp),
                    ) {
                      Icon(Icons.Rounded.Close, null, tint = paperMuted, modifier = Modifier.size(16.dp))
                    }
                  }
                }
              }
            }
          }

          // 5. Images & Hand-Drawn Sketches Gallery (Coil 2 hardware-bitmap async decode)
          if (images.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              items(images, key = { it.id }) { img ->
                val imgFile = remember(img.fileName) { mediaManager.imageFile(img.fileName) }
                Box(
                  modifier = Modifier
                    .width(156.dp)
                    .height(156.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(pillBarBg)
                    .border(1.dp, paperLine, RoundedCornerShape(16.dp))
                    .clickable { zoomImageFile = img.fileName },
                ) {
                  AsyncImage(
                    model = remember(imgFile) {
                      ImageRequest.Builder(context)
                        .data(imgFile)
                        .size(540)
                        .crossfade(true)
                        .build()
                    },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                  )
                  if (img.isSketch) {
                    Box(
                      modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(Color(0xB8000000))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                      Text(tr("涂鸦", "Sketch"), color = Color.White, fontSize = 10.sp)
                    }
                  }
                  Surface(
                    onClick = {
                      mediaManager.deleteImageFile(img.fileName)
                      images = images.filterNot { it.id == img.id }
                      persistNote()
                    },
                    shape = CircleShape,
                    color = Color(0xB8000000),
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(Icons.Rounded.Close, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                  }
                }
              }
            }
          }

          // 6. Mind Map / Thinking Notes Section (Outline ↔ Graph)
          mindMap?.let { root ->
            NoteMindMapSection(
              root = root,
              noteTitle = title,
              noteBody = body,
              onUpdateRoot = { nextRoot -> mindMap = nextRoot; persistNote() },
              onRemoveMindMap = { mindMap = null; persistNote() },
            )
          }

          Spacer(Modifier.height(28.dp))
        }

        // ============================================================
        // 3. Bottom Area:
        //    - View Mode (Screenshot 3): Full-width AI Chat Bar "✨ 总结、润色、对话…"
        //    - Edit Mode (Screenshot 1): Floating 6-Icon Pill [✨ | 🎤 | 〰 | ☑ | 📎 | T]
        //                                + expandable Formatting Bar (`T`) & Attach Bar (`📎`)
        // ============================================================
        if (!isEditing) {
          // Screenshot 3 Exact Bottom AI Chat Bar
          Surface(
            onClick = { showAiDialog = true },
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 10.dp)
              .pressableScale(0.98f),
            shape = CircleShape,
            color = pillBarBg,
            border = BorderStroke(0.8.dp, paperLine),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 15.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              HyperAiSparkleIcon(size = 22.dp)
              Text(
                text = tr("总结、润色、对话…", "Summarize, polish, chat..."),
                color = paperMuted,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f),
              )
            }
          }
        } else {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            // Expandable Rich Formatting Bar (toggled by 'T')
            AnimatedVisibility(
              visible = showFormatBar,
              enter = fadeIn() + expandVertically(),
              exit = fadeOut() + shrinkVertically(),
            ) {
              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                color = pillBarBg,
                border = BorderStroke(0.8.dp, paperLine),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  FormatPill("H1", paperFg, paperLine) { updateBodyWithHistory(appendPrefixLine(body, "# ")) }
                  FormatPill("H2", paperFg, paperLine) { updateBodyWithHistory(appendPrefixLine(body, "## ")) }
                  FormatPill("B", paperFg, paperLine) {
                    val token = if (isEn) "**Bold**" else "**加粗**"
                    updateBodyWithHistory(body + if (body.isEmpty() || body.endsWith(" ") || body.endsWith("\n")) token else " $token")
                  }
                  FormatPill(tr("高亮", "Glow"), MiNoteGold, paperLine) {
                    val token = if (isEn) "==Highlight==" else "==重点=="
                    updateBodyWithHistory(body + if (body.isEmpty() || body.endsWith(" ") || body.endsWith("\n")) token else " $token")
                  }
                  FormatPill(tr("引用", "Quote"), paperFg, paperLine) { updateBodyWithHistory(appendPrefixLine(body, "> ")) }
                  FormatPill("•", paperFg, paperLine) { updateBodyWithHistory(appendPrefixLine(body, "• ")) }
                  FormatPill("1.", paperFg, paperLine) { updateBodyWithHistory(appendPrefixLine(body, "1. ")) }
                  FormatPill(if (previewMode) tr("编辑", "Edit") else tr("预览", "Preview"), MiNoteGold, paperLine) {
                    previewMode = !previewMode
                  }
                }
              }
            }

            // Expandable Attachment Bar (toggled by '📎')
            AnimatedVisibility(
              visible = showAttachBar,
              enter = fadeIn() + expandVertically(),
              exit = fadeOut() + shrinkVertically(),
            ) {
              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                color = pillBarBg,
                border = BorderStroke(0.8.dp, paperLine),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                  horizontalArrangement = Arrangement.SpaceEvenly,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  AttachPopupItem(Icons.Rounded.Image, tr("插入图片", "Photo"), paperFg) {
                    showAttachBar = false
                    imagePickerLauncher.launch("image/*")
                  }
                  AttachPopupItem(Icons.Rounded.AccountTree, tr("思维导图", "Mind Map"), MiNoteGold) {
                    showAttachBar = false
                    if (mindMap == null) {
                      mindMap = if (body.isNotBlank()) MindMapOps.fromNoteBody(title, body, isEn)
                      else MindMapOps.defaultRoot(title, isEn)
                      persistNote()
                    }
                  }
                  AttachPopupItem(if (previewMode) Icons.Rounded.Edit else Icons.Rounded.Visibility, if (previewMode) tr("返回编辑", "Edit") else tr("富文本预览", "Preview"), paperFg) {
                    showAttachBar = false
                    previewMode = !previewMode
                  }
                }
              }
            }

            // Screenshot 1 Exact 6-Icon Floating Pill Toolbar: [ ✨ | 🎤 | 〰 | ☑ | 📎 | T ]
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = CircleShape,
              color = pillBarBg,
              border = BorderStroke(0.8.dp, paperLine),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                // 1. DeepSeek AI Sparkle
                IconButton(
                  onClick = { showAiDialog = true },
                  modifier = Modifier.size(44.dp).pressableScale(0.90f),
                ) {
                  HyperAiSparkleIcon(size = 24.dp)
                }

                // 2. Voice Recording
                IconButton(
                  onClick = { if (!isRecording) requestOrStartRecording() },
                  modifier = Modifier.size(44.dp).pressableScale(0.90f),
                ) {
                  Icon(
                    if (isRecording) Icons.Rounded.Mic else Icons.Outlined.Mic,
                    contentDescription = tr("语音", "Voice"),
                    tint = if (isRecording) MiNoteDeleteRed else paperFg,
                    modifier = Modifier.size(24.dp),
                  )
                }

                // 3. Hand-Drawn Sketch Canvas (〰 squiggle)
                IconButton(
                  onClick = { showSketchDialog = true },
                  modifier = Modifier.size(44.dp).pressableScale(0.90f),
                ) {
                  Icon(
                    Icons.Rounded.Gesture,
                    contentDescription = tr("涂鸦", "Sketch"),
                    tint = paperFg,
                    modifier = Modifier.size(24.dp),
                  )
                }

                // 4. Checklist ☑
                IconButton(
                  onClick = { showChecklistInput = !showChecklistInput },
                  modifier = Modifier.size(44.dp).pressableScale(0.90f),
                ) {
                  Icon(
                    Icons.Outlined.CheckBox,
                    contentDescription = tr("清单", "Checklist"),
                    tint = if (showChecklistInput) MiNoteGold else paperFg,
                    modifier = Modifier.size(23.dp),
                  )
                }

                // 5. Paperclip Attachment 📎 (Photo / MindMap / Preview)
                IconButton(
                  onClick = {
                    showAttachBar = !showAttachBar
                    if (showAttachBar) showFormatBar = false
                  },
                  modifier = Modifier.size(44.dp).pressableScale(0.90f),
                ) {
                  Icon(
                    Icons.Rounded.AttachFile,
                    contentDescription = tr("附件", "Attach"),
                    tint = if (showAttachBar) MiNoteGold else paperFg,
                    modifier = Modifier.size(23.dp),
                  )
                }

                // 6. Typography 'T' (Rich Text Formatting Bar)
                IconButton(
                  onClick = {
                    showFormatBar = !showFormatBar
                    if (showFormatBar) showAttachBar = false
                  },
                  modifier = Modifier.size(44.dp).pressableScale(0.90f),
                ) {
                  Text(
                    text = "T",
                    color = if (showFormatBar) MiNoteGold else paperFg,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Medium,
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  // Move to Folder Dialog ("移动到")
  if (showMoveFolderDialog) {
    AlertDialog(
      onDismissRequest = { showMoveFolderDialog = false },
      containerColor = menuBg,
      titleContentColor = paperFg,
      title = { Text(tr("移动到文件夹", "Move to Folder"), fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          TextButton(
            onClick = { folderId = ""; showMoveFolderDialog = false; persistNote() },
            modifier = Modifier.fillMaxWidth(),
          ) { Text(tr("未分类", "Uncategorized"), color = if (folderId.isBlank()) MiNoteGold else paperFg) }
          folders.forEach { f ->
            TextButton(
              onClick = { folderId = f.id; showMoveFolderDialog = false; persistNote() },
              modifier = Modifier.fillMaxWidth(),
            ) { Text(f.name, color = if (folderId == f.id) MiNoteGold else paperFg) }
          }
        }
      },
      confirmButton = {},
      dismissButton = { TextButton(onClick = { showMoveFolderDialog = false }) { Text(tr("取消", "Cancel"), color = paperMuted) } },
    )
  }

  // Set Note Reminder Dialog ("设置提醒")
  if (showReminderDialog) {
    fun scheduleReminder(targetMs: Long, labelZh: String, labelEn: String) {
      reminderAt = targetMs
      reminderFired = false
      persistNote()
      showReminderDialog = false
      onEmitToast("已设置提醒：$labelZh", "Reminder set: $labelEn")
    }
    AlertDialog(
      onDismissRequest = { showReminderDialog = false },
      containerColor = menuBg,
      titleContentColor = paperFg,
      title = { Text(tr("设置笔记提醒", "Set Note Reminder"), fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          TextButton(
            onClick = { scheduleReminder(System.currentTimeMillis() + 15 * 60_000L, "15 分钟后", "in 15 min") },
            modifier = Modifier.fillMaxWidth(),
          ) { Text(tr("15 分钟后提醒", "In 15 minutes"), color = paperFg) }
          TextButton(
            onClick = { scheduleReminder(System.currentTimeMillis() + 60 * 60_000L, "1 小时后", "in 1 hour") },
            modifier = Modifier.fillMaxWidth(),
          ) { Text(tr("1 小时后提醒", "In 1 hour"), color = paperFg) }
          TextButton(
            onClick = {
              val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 20); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
              }
              scheduleReminder(cal.timeInMillis, "今晚 20:00", "Tonight 20:00")
            },
            modifier = Modifier.fillMaxWidth(),
          ) { Text(tr("今晚 20:00", "Tonight at 20:00"), color = paperFg) }
          TextButton(
            onClick = {
              val cal = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 8); set(Calendar.MINUTE, 30); set(Calendar.SECOND, 0)
              }
              scheduleReminder(cal.timeInMillis, "明早 08:30", "Tomorrow 08:30")
            },
            modifier = Modifier.fillMaxWidth(),
          ) { Text(tr("明早 08:30", "Tomorrow at 08:30"), color = paperFg) }
          if (reminderAt != null) {
            TextButton(
              onClick = {
                reminderAt = null
                reminderFired = false
                persistNote()
                showReminderDialog = false
                onEmitToast("已取消笔记提醒", "Note reminder cleared")
              },
              modifier = Modifier.fillMaxWidth(),
            ) { Text(tr("取消提醒", "Clear Reminder"), color = MiNoteDeleteRed) }
          }
        }
      },
      confirmButton = {},
      dismissButton = { TextButton(onClick = { showReminderDialog = false }) { Text(tr("关闭", "Close"), color = paperMuted) } },
    )
  }

  // DeepSeek HyperAI Multi-Turn Chat Sheet (Screenshot 4)
  if (showAiDialog) {
    DeepSeekAiAssistantDialog(
      noteTitle = title,
      noteBody = body,
      hasApiKey = deepSeekHasKey,
      currentModel = deepSeekModel,
      inNoteEditor = true,
      onToggleModel = onToggleDeepSeekModel,
      onOpenApiSettings = onOpenDeepSeekSettings,
      onRunAction = { action, prompt -> onRunDeepSeekAction(action, title, body, prompt) },
      onRunChat = onRunDeepSeekChat?.let { fn ->
        { history, msg -> fn(title, body, history, msg) }
      },
      onAppendToBody = { generated ->
        val next = if (body.isBlank()) generated else "$body\n\n$generated"
        updateBodyWithHistory(next.take(25_000))
        persistNote()
      },
      onReplaceBody = { generated ->
        updateBodyWithHistory(generated.take(25_000))
        persistNote()
      },
      onImportChecklist = { items ->
        val newItems = items.map { txt ->
          NoteChecklistItem(
            id = "chk-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(4)}",
            text = txt,
            checked = false,
          )
        }
        checklist = checklist + newItems
        showChecklistInput = true
        persistNote()
      },
      onApplyMindMap = { outline ->
        mindMap = MindMapOps.fromNoteBody(title, outline, isEn)
        persistNote()
      },
      onDismiss = { showAiDialog = false },
    )
  }

  // Sketch Dialog
  if (showSketchDialog) {
    NoteSketchDialog(
      onDismiss = { showSketchDialog = false },
      onSaveBitmap = { bmp ->
        mediaManager.saveSketchBitmap(bmp).onSuccess { att ->
          images = images + att
          persistNote()
        }
        bmp.recycle()
        showSketchDialog = false
      },
    )
  }

  // Full-Screen Image/Sketch Zoom Viewer (Coil 2 async decode)
  zoomImageFile?.let { fileName ->
    val fullFile = remember(fileName) { mediaManager.imageFile(fileName) }
    Dialog(
      onDismissRequest = { zoomImageFile = null },
      properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0xEB000000))
          .clickable { zoomImageFile = null },
        contentAlignment = Alignment.Center,
      ) {
        AsyncImage(
          model = remember(fullFile) {
            ImageRequest.Builder(context)
              .data(fullFile)
              .size(1600)
              .build()
          },
          contentDescription = null,
          contentScale = ContentScale.Fit,
          modifier = Modifier.fillMaxSize().padding(16.dp),
        )
        IconButton(
          onClick = { zoomImageFile = null },
          modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),
        ) {
          Icon(Icons.Rounded.Close, null, tint = Color.White)
        }
      }
    }
  }
}

@Composable
private fun AttachPopupItem(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  tint: Color,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .clip(CircleShape)
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    Icon(icon, null, tint = tint, modifier = Modifier.size(17.dp))
    Text(label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.Medium)
  }
}

@Composable
private fun FormatPill(label: String, fg: Color, line: Color, onClick: () -> Unit) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(10.dp),
    color = Color.Transparent,
    border = BorderStroke(0.8.dp, line),
  ) {
    Text(
      text = label,
      color = fg,
      fontSize = 12.sp,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
    )
  }
}

@Composable
private fun RichNoteMarkdownPreview(
  body: String,
  textColor: Color,
  mutedColor: Color,
  accentColor: Color,
  highlightBg: Color,
) {
  val lines = remember(body) { body.lines() }
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    lines.forEach { raw ->
      val trimmed = raw.trim()
      when {
        trimmed.startsWith("## ") -> {
          Text(
            text = trimmed.removePrefix("## ").trim(),
            color = textColor,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 26.sp,
          )
        }
        trimmed.startsWith("# ") -> {
          Text(
            text = trimmed.removePrefix("# ").trim(),
            color = textColor,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 29.sp,
          )
        }
        trimmed.startsWith("> ") -> {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .background(accentColor.copy(alpha = 0.08f))
              .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Box(Modifier.width(3.dp).height(18.dp).clip(CircleShape).background(accentColor))
            Text(
              text = parseInlineRichSpans(trimmed.removePrefix("> ").trim(), mutedColor, highlightBg),
              fontSize = 14.sp,
              fontStyle = FontStyle.Italic,
              lineHeight = 22.sp,
            )
          }
        }
        trimmed.isEmpty() -> Spacer(Modifier.height(4.dp))
        else -> {
          Text(
            text = parseInlineRichSpans(raw, textColor, highlightBg),
            fontSize = 17.sp,
            lineHeight = 27.sp,
          )
        }
      }
    }
  }
}

private fun parseInlineRichSpans(
  text: String,
  baseColor: Color,
  highlightBg: Color,
) = buildAnnotatedString {
  var i = 0
  while (i < text.length) {
    when {
      text.startsWith("**", i) -> {
        val end = text.indexOf("**", i + 2)
        if (end > i + 2) {
          withStyle(SpanStyle(color = baseColor, fontWeight = FontWeight.Bold)) {
            append(text.substring(i + 2, end))
          }
          i = end + 2
        } else {
          withStyle(SpanStyle(color = baseColor)) { append(text[i]) }
          i++
        }
      }
      text.startsWith("==", i) -> {
        val end = text.indexOf("==", i + 2)
        if (end > i + 2) {
          withStyle(SpanStyle(color = baseColor, background = highlightBg, fontWeight = FontWeight.Medium)) {
            append(text.substring(i + 2, end))
          }
          i = end + 2
        } else {
          withStyle(SpanStyle(color = baseColor)) { append(text[i]) }
          i++
        }
      }
      else -> {
        withStyle(SpanStyle(color = baseColor)) { append(text[i]) }
        i++
      }
    }
  }
}

private fun appendPrefixLine(current: String, prefix: String): String {
  return if (current.isEmpty() || current.endsWith("\n")) "$current$prefix" else "$current\n$prefix"
}

private fun buildShareablePlainText(
  body: String,
  checklist: List<NoteChecklistItem>,
  mindMap: MindMapNode?,
): String = buildString {
  if (body.isNotBlank()) append(body.trim())
  if (checklist.isNotEmpty()) {
    if (isNotEmpty()) append("\n\n")
    checklist.forEach { item ->
      append(if (item.checked) "[x] " else "[ ] ").append(item.text).append("\n")
    }
  }
  if (mindMap != null) {
    if (isNotEmpty()) append("\n")
    fun dump(n: MindMapNode, depth: Int) {
      append("  ".repeat(depth)).append("• ").append(n.text).append("\n")
      n.children.forEach { dump(it, depth + 1) }
    }
    dump(mindMap, 0)
  }
}.trim()

internal fun mindMapContains(node: MindMapNode, q: String): Boolean {
  if (node.text.lowercase().contains(q)) return true
  return node.children.any { mindMapContains(it, q) }
}

internal fun paperBackgroundColor(style: NotePaperStyle, defaultBg: Color, isDark: Boolean): Color = when (style) {
  NotePaperStyle.DEFAULT -> defaultBg
  NotePaperStyle.WARM_PAPER -> Color(0xFFF7F2E6)
  NotePaperStyle.MIST_JADE -> Color(0xFFECF4F1)
  NotePaperStyle.GRID, NotePaperStyle.LINED, NotePaperStyle.DOTS -> if (isDark) Color(0xFF141B19) else Color(0xFFFAF8F3)
}

internal fun paperCardColor(style: NotePaperStyle, defaultSurface: Color, isDark: Boolean): Color = when (style) {
  NotePaperStyle.DEFAULT -> defaultSurface
  NotePaperStyle.WARM_PAPER -> Color(0xFFF6EFE0)
  NotePaperStyle.MIST_JADE -> Color(0xFFE7F1ED)
  NotePaperStyle.GRID, NotePaperStyle.LINED, NotePaperStyle.DOTS -> if (isDark) Color(0xFF161F1D) else Color(0xFFFBF9F4)
}

internal fun paperForegroundColor(style: NotePaperStyle, defaultFg: Color, isDark: Boolean): Color = when (style) {
  NotePaperStyle.WARM_PAPER, NotePaperStyle.MIST_JADE -> Color(0xFF1D2421)
  NotePaperStyle.GRID, NotePaperStyle.LINED, NotePaperStyle.DOTS -> if (isDark) Color(0xFFEDEAE2) else Color(0xFF1D2421)
  NotePaperStyle.DEFAULT -> defaultFg
}

internal fun paperMutedColor(style: NotePaperStyle, defaultMuted: Color, isDark: Boolean): Color = when (style) {
  NotePaperStyle.WARM_PAPER, NotePaperStyle.MIST_JADE -> Color(0xFF5E6C66)
  NotePaperStyle.GRID, NotePaperStyle.LINED, NotePaperStyle.DOTS -> if (isDark) Color(0xFF8B9B95) else Color(0xFF5E6C66)
  NotePaperStyle.DEFAULT -> defaultMuted
}

internal fun paperLineColor(style: NotePaperStyle, defaultLine: Color, isDark: Boolean): Color = when (style) {
  NotePaperStyle.WARM_PAPER -> Color(0xFFE0D5C1)
  NotePaperStyle.MIST_JADE -> Color(0xFFCDE0D8)
  NotePaperStyle.GRID, NotePaperStyle.LINED, NotePaperStyle.DOTS -> if (isDark) Color(0xFF23322D) else Color(0xFFE2DAC8)
  NotePaperStyle.DEFAULT -> defaultLine
}
