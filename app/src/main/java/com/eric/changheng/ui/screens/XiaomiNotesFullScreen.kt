package com.eric.changheng.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.eric.changheng.data.DeepSeekAction
import com.eric.changheng.data.DeepSeekChatTurn
import com.eric.changheng.data.DeepSeekResponse
import com.eric.changheng.data.NoteMediaManager
import com.eric.changheng.model.NoteFolder
import com.eric.changheng.model.NoteItem
import com.eric.changheng.model.NoteSortOrder
import com.eric.changheng.model.TaskBucket
import com.eric.changheng.model.TaskItem
import com.eric.changheng.ui.PendingNoteShare
import com.eric.changheng.ui.i18n.LocalIsEnglish
import com.eric.changheng.ui.i18n.displayLabel
import com.eric.changheng.ui.i18n.tr
import com.eric.changheng.ui.motion.pressableScale
import com.eric.changheng.ui.theme.LocalChanghengColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val MI_FILTER_ALL = "__ALL__"
private const val MI_FILTER_UNCAT = "__UNCAT__"
private const val MI_FILTER_PRIVATE = "__PRIVATE__"
private const val MI_FILTER_TRASH = "__TRASH__"

private val MiYellow = Color(0xFFF4B41A)
private val MiMicRed = Color(0xFFE8503A)

private enum class XiaomiPage {
  NOTES,
  TODOS,
}

private enum class XiaomiQuickTemplate {
  STANDARD,
  VOICE,
  SKETCH,
  MINDMAP,
}

/**
 * Pixel-faithful HyperOS Xiaomi Notes Standalone Screen matching user's 3 screenshots:
 * 1. Notes Home: Pure OLED black / light canvas, minimal top bar (`<` | `☑` `✨` `⋮`),
 *    large left "笔记" heading, pill "搜索" bar, horizontal [📁] + folder chip strip,
 *    2-column staggered masonry cards with "置顶 📌", and bottom-center floating 3-icon capsule [📎 | 🎤 | ＋].
 * 2. Todos Page (via top-right `☑`): `<` back, large left "待办" heading, "搜索待办" pill,
 *    20dp rounded cards with rounded-square checkboxes, collapsible "已完成 N", bottom-right yellow `+` FAB.
 * 3. Left Floating Rounded Folder Drawer (via [📁] pill): `✕` + `📁+`, "全部内容 / 未分类 / 最近删除",
 *    pinned folders with yellow pin icon 📌 + counts.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun XiaomiNotesFullScreen(
  notes: List<NoteItem>,
  folders: List<NoteFolder>,
  gridView: Boolean,
  sortOrder: NoteSortOrder,
  tasks: List<TaskItem>,
  incomingSharedNote: PendingNoteShare?,
  pendingOpenNoteId: String? = null,
  mediaManager: NoteMediaManager,
  deepSeekHasKey: Boolean,
  deepSeekApiKey: String,
  deepSeekBaseUrl: String,
  deepSeekModel: String,
  onExitNotes: () -> Unit,
  onConsumeSharedNote: () -> Unit,
  onConsumePendingOpenNoteId: () -> Unit = {},
  onToggleGridView: () -> Unit,
  onSetSortOrder: (NoteSortOrder) -> Unit,
  onSaveFullNote: (NoteItem) -> NoteItem?,
  onTogglePinNote: (String) -> Unit,
  onMoveNoteToTrash: (String) -> Unit,
  onMoveNotesToFolder: (List<String>, String) -> Unit,
  onBatchMoveNotesToTrash: (List<String>) -> Unit,
  onBatchPinNotes: (List<String>) -> Unit,
  onRestoreNoteFromTrash: (String) -> Unit,
  onPermanentlyDeleteNote: (String) -> Unit,
  onEmptyTrash: () -> Unit,
  onCreateFolder: (String) -> Unit,
  onTogglePinFolder: (String) -> Unit,
  onDeleteFolder: (String) -> Unit,
  onShareNoteText: (String, String, Boolean) -> Unit,
  onShareNoteLongImage: (NoteItem) -> Unit,
  onSendChecklistToTodayTask: (String) -> Unit,
  onPinNoteToHomeScreen: (NoteItem) -> Unit = {},
  onEmitNoteToast: (String, String) -> Unit = { _, _ -> },
  onImportXiaomiNotes: () -> Unit,
  onAddTask: (String, Int, TaskBucket) -> Unit,
  onToggleTask: (String) -> Unit,
  onDeleteTask: (String) -> Unit,
  onStartFocusTaskFromNotes: (TaskItem) -> Unit,
  onSaveDeepSeekConfig: (apiKey: String, baseUrl: String, model: String) -> Unit,
  onSetDeepSeekModel: (String) -> Unit,
  onTestDeepSeekConnection: suspend (baseUrl: String, apiKey: String, model: String) -> Result<DeepSeekResponse>,
  onRunDeepSeekAction: suspend (DeepSeekAction, String, String, String) -> Result<DeepSeekResponse>,
  onRunDeepSeekChat: (suspend (String, String, List<DeepSeekChatTurn>, String) -> Result<DeepSeekResponse>)? = null,
) {
  val c = LocalChanghengColors.current
  val isEn = LocalIsEnglish.current
  val isDark = c.isDark

  // Authentic HyperOS Xiaomi Notes OLED-Black / Crisp-Light tokens
  val miBg = if (isDark) Color(0xFF000000) else Color(0xFFF6F6F8)
  val miCard = if (isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
  val miDrawerBg = if (isDark) Color(0xFF1E1E20) else Color(0xFFFFFFFF)
  val miPill = if (isDark) Color(0xFF222225) else Color(0xFFEBEBEF)
  val miChipIdle = if (isDark) Color(0xFF2B2B2E) else Color(0xFFE9E9EE)
  val miChipActive = if (isDark) Color(0xFF3E3E42) else Color(0xFF1C1C1E)
  val miChipActiveFg = Color.White
  val miFg = if (isDark) Color(0xFFF5F5F7) else Color(0xFF19191C)
  val miMuted = if (isDark) Color(0xFF9A9AA3) else Color(0xFF72727A)
  val miFaint = if (isDark) Color(0xFF6B6B73) else Color(0xFF9E9EA8)
  val miLine = if (isDark) Color(0x1CFFFFFF) else Color(0x12000000)
  val miDockBg = if (isDark) Color(0xEB262629) else Color(0xF2FFFFFF)

  var currentPage by remember { mutableStateOf(XiaomiPage.NOTES) }
  var selectedFilter by remember { mutableStateOf(MI_FILTER_ALL) }
  var search by remember { mutableStateOf("") }
  var todoSearch by remember { mutableStateOf("") }
  var showFolderDrawer by remember { mutableStateOf(false) }
  var showMoreMenu by remember { mutableStateOf(false) }
  var showAttachSheet by remember { mutableStateOf(false) }
  var showCreateFolderDialog by remember { mutableStateOf(false) }
  var showEmptyTrashConfirm by remember { mutableStateOf(false) }
  var showMoveFolderDialog by remember { mutableStateOf(false) }
  var showQuickTodoDialog by remember { mutableStateOf(false) }
  var showHomeAiDialog by remember { mutableStateOf(false) }
  var showDeepSeekSettings by remember { mutableStateOf(false) }
  var managingFolder by remember { mutableStateOf<NoteFolder?>(null) }

  var multiSelectMode by remember { mutableStateOf(false) }
  var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

  var editingNote by remember { mutableStateOf<NoteItem?>(null) }
  var openSketchOnLaunch by remember { mutableStateOf(false) }
  var startVoiceOnLaunch by remember { mutableStateOf(false) }
  var trashActionNote by remember { mutableStateOf<NoteItem?>(null) }

  BackHandler {
    when {
      showFolderDrawer -> showFolderDrawer = false
      showAttachSheet -> showAttachSheet = false
      multiSelectMode -> { multiSelectMode = false; selectedIds = emptySet() }
      currentPage == XiaomiPage.TODOS -> currentPage = XiaomiPage.NOTES
      selectedFilter != MI_FILTER_ALL -> selectedFilter = MI_FILTER_ALL
      else -> onExitNotes()
    }
  }

  LaunchedEffect(incomingSharedNote) {
    if (incomingSharedNote != null) {
      currentPage = XiaomiPage.NOTES
      editingNote = NoteItem(id = "", title = incomingSharedNote.title, body = incomingSharedNote.body)
      onConsumeSharedNote()
    }
  }

  LaunchedEffect(pendingOpenNoteId, notes) {
    if (!pendingOpenNoteId.isNullOrBlank()) {
      val target = notes.find { it.id == pendingOpenNoteId && it.deletedAt == null }
      if (target != null) {
        currentPage = XiaomiPage.NOTES
        openSketchOnLaunch = false
        startVoiceOnLaunch = false
        editingNote = target
        onConsumePendingOpenNoteId()
      }
    }
  }

  val activeNotes = remember(notes) { notes.filter { it.deletedAt == null && !it.isPrivate } }
  val privateNotes = remember(notes) { notes.filter { it.deletedAt == null && it.isPrivate } }
  val trashedNotes = remember(notes) { notes.filter { it.deletedAt != null }.sortedByDescending { it.deletedAt ?: 0L } }
  val sortedFolders = remember(folders) {
    folders.sortedWith(compareByDescending<NoteFolder> { it.pinned }.thenBy { it.createdAt })
  }
  val folderMap = remember(folders) { folders.associateBy { it.id } }

  fun openNewNote(template: XiaomiQuickTemplate) {
    showAttachSheet = false
    val defaultFolder = if (selectedFilter.startsWith("__")) "" else selectedFilter
    openSketchOnLaunch = template == XiaomiQuickTemplate.SKETCH
    startVoiceOnLaunch = template == XiaomiQuickTemplate.VOICE
    editingNote = NoteItem(
      id = "",
      title = when (template) {
        XiaomiQuickTemplate.MINDMAP -> if (isEn) "Mind Map" else "思维笔记"
        XiaomiQuickTemplate.SKETCH -> if (isEn) "Sketch" else "手绘涂鸦"
        XiaomiQuickTemplate.VOICE -> if (isEn) "Voice Note" else "语音笔记"
        XiaomiQuickTemplate.STANDARD -> ""
      },
      body = "",
      folderId = defaultFolder,
      mindMap = if (template == XiaomiQuickTemplate.MINDMAP) MindMapOps.defaultRoot("", isEn) else null,
    )
  }

  val displayedNotes = remember(activeNotes, privateNotes, trashedNotes, selectedFilter, search, sortOrder) {
    val base = when (selectedFilter) {
      MI_FILTER_ALL -> activeNotes
      MI_FILTER_UNCAT -> activeNotes.filter { it.folderId.isBlank() }
      MI_FILTER_PRIVATE -> privateNotes
      MI_FILTER_TRASH -> trashedNotes
      else -> activeNotes.filter { it.folderId == selectedFilter }
    }
    val q = search.trim().lowercase()
    val searched = if (q.isEmpty()) base else base.filter { n ->
      n.title.lowercase().contains(q) ||
        n.body.lowercase().contains(q) ||
        n.checklist.any { it.text.lowercase().contains(q) } ||
        (n.mindMap?.let { mindMapContains(it, q) } == true)
    }
    if (selectedFilter == MI_FILTER_TRASH) {
      searched
    } else {
      searched.sortedWith(
        compareByDescending<NoteItem> { it.pinned }
          .thenByDescending { if (sortOrder == NoteSortOrder.CREATED) it.createdAt else it.updatedAt }
      )
    }
  }

  val pageHeading = when (selectedFilter) {
    MI_FILTER_ALL -> tr("笔记", "Notes")
    MI_FILTER_UNCAT -> tr("未分类", "Uncategorized")
    MI_FILTER_PRIVATE -> tr("私密笔记", "Private Notes")
    MI_FILTER_TRASH -> tr("最近删除", "Recently Deleted")
    else -> folderMap[selectedFilter]?.name ?: tr("笔记", "Notes")
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(miBg)
      .statusBarsPadding()
      .navigationBarsPadding(),
  ) {
    if (currentPage == XiaomiPage.NOTES) {
      // ================================================================
      // SCREENSHOT 1: HyperOS Xiaomi Notes Main Page
      // ================================================================
      Column(modifier = Modifier.fillMaxSize()) {
        // Minimal Top Icon Row
        if (multiSelectMode) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            TextButton(onClick = { multiSelectMode = false; selectedIds = emptySet() }) {
              Text(tr("取消", "Cancel"), color = miFg, fontSize = 15.sp)
            }
            Text(
              tr("已选择 ${selectedIds.size} 项", "${selectedIds.size} selected"),
              color = miFg,
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold,
            )
            TextButton(
              onClick = {
                selectedIds = if (selectedIds.size == displayedNotes.size) emptySet()
                else displayedNotes.map { it.id }.toSet()
              },
            ) {
              Text(
                if (selectedIds.size == displayedNotes.size && displayedNotes.isNotEmpty()) tr("全不选", "None") else tr("全选", "All"),
                color = MiYellow,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        } else {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            // Subtle back arrow to Changheng Home
            IconButton(onClick = onExitNotes) {
              Icon(
                Icons.AutoMirrored.Rounded.ArrowBackIos,
                contentDescription = tr("返回常恒", "Back to Changheng"),
                tint = miMuted,
                modifier = Modifier.size(19.dp),
              )
            }

            // Right: Todo checkbox icon (enters Screenshot 2), DeepSeek AI sparkle, More ⋮
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(onClick = { currentPage = XiaomiPage.TODOS }) {
                Icon(
                  Icons.Outlined.CheckBox,
                  contentDescription = tr("待办", "To-dos"),
                  tint = miFg,
                  modifier = Modifier.size(23.dp),
                )
              }
              IconButton(onClick = { showHomeAiDialog = true }) {
                Box {
                  Icon(
                    Icons.Rounded.AutoAwesome,
                    contentDescription = "DeepSeek AI",
                    tint = if (deepSeekHasKey) MiYellow else miMuted,
                    modifier = Modifier.size(21.dp),
                  )
                  if (deepSeekHasKey) {
                    Box(
                      modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(c.sport),
                    )
                  }
                }
              }
              Box {
                IconButton(onClick = { showMoreMenu = true }) {
                  Icon(Icons.Rounded.MoreVert, tr("更多", "More"), tint = miFg, modifier = Modifier.size(22.dp))
                }
                DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                  DropdownMenuItem(
                    leadingIcon = { Icon(if (gridView) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView, null, modifier = Modifier.size(18.dp)) },
                    text = { Text(if (gridView) tr("列表视图", "List View") else tr("宫格视图", "Grid View")) },
                    onClick = { showMoreMenu = false; onToggleGridView() },
                  )
                  DropdownMenuItem(
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, null, modifier = Modifier.size(18.dp)) },
                    text = {
                      Text(
                        if (sortOrder == NoteSortOrder.UPDATED) tr("按创建时间排序", "Sort by Created")
                        else tr("按修改时间排序", "Sort by Updated")
                      )
                    },
                    onClick = {
                      showMoreMenu = false
                      onSetSortOrder(if (sortOrder == NoteSortOrder.UPDATED) NoteSortOrder.CREATED else NoteSortOrder.UPDATED)
                    },
                  )
                  if (selectedFilter != MI_FILTER_TRASH && displayedNotes.isNotEmpty()) {
                    DropdownMenuItem(
                      leadingIcon = { Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(18.dp)) },
                      text = { Text(tr("批量管理", "Multi-Select")) },
                      onClick = { showMoreMenu = false; multiSelectMode = true; selectedIds = emptySet() },
                    )
                  }
                  DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.FileUpload, null, tint = MiYellow, modifier = Modifier.size(18.dp)) },
                    text = { Text(tr("导入小米笔记 (JSON/MD)", "Import Xiaomi Notes")) },
                    onClick = { showMoreMenu = false; onImportXiaomiNotes() },
                  )
                  DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.Settings, null, tint = MiYellow, modifier = Modifier.size(18.dp)) },
                    text = { Text(tr("DeepSeek API 设置", "DeepSeek API Setup")) },
                    onClick = { showMoreMenu = false; showDeepSeekSettings = true },
                  )
                }
              }
            }
          }
        }

        // Scrollable Notes Body
        Column(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 112.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          // Large Left-Aligned Heading: 笔记
          Text(
            text = pageHeading,
            color = miFg,
            fontSize = 31.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 6.dp, top = 2.dp),
          )

          // Pill Search Bar: 搜索
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            color = miPill,
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(Icons.Rounded.Search, null, tint = miFaint, modifier = Modifier.size(20.dp))
              BasicTextField(
                value = search,
                onValueChange = { search = it },
                singleLine = true,
                textStyle = TextStyle(color = miFg, fontSize = 15.sp),
                cursorBrush = SolidColor(MiYellow),
                decorationBox = { inner ->
                  if (search.isEmpty()) Text(tr("搜索", "Search"), color = miFaint, fontSize = 15.sp)
                  inner()
                },
                modifier = Modifier.weight(1f),
              )
              if (search.isNotEmpty()) {
                Icon(
                  Icons.Rounded.Close,
                  null,
                  tint = miMuted,
                  modifier = Modifier.size(18.dp).clickable { search = "" },
                )
              }
            }
          }

          // Horizontal Folder Pill Strip: [📁] [全部] [Folder1] [Folder2] ...
          LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            item(key = "__folder_drawer_btn__") {
              Surface(
                onClick = { showFolderDrawer = true },
                shape = CircleShape,
                color = miChipIdle,
                modifier = Modifier.pressableScale(0.94f),
              ) {
                Box(
                  modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(Icons.Outlined.Folder, tr("文件夹", "Folders"), tint = miFg, modifier = Modifier.size(20.dp))
                }
              }
            }
            item(key = MI_FILTER_ALL) {
              val active = selectedFilter == MI_FILTER_ALL
              Surface(
                onClick = { selectedFilter = MI_FILTER_ALL },
                shape = CircleShape,
                color = if (active) miChipActive else miChipIdle,
                modifier = Modifier.pressableScale(0.95f),
              ) {
                Text(
                  text = tr("全部", "All"),
                  color = if (active) miChipActiveFg else miMuted,
                  fontSize = 14.sp,
                  fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                  modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                )
              }
            }
            items(sortedFolders, key = { it.id }) { folder ->
              val active = selectedFilter == folder.id
              Surface(
                onClick = { selectedFilter = folder.id },
                shape = CircleShape,
                color = if (active) miChipActive else miChipIdle,
                modifier = Modifier.pressableScale(0.95f),
              ) {
                Text(
                  text = folder.name,
                  color = if (active) miChipActiveFg else miMuted,
                  fontSize = 14.sp,
                  fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                  modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                )
              }
            }
          }

          // Trash warning banner when in Recently Deleted
          if (selectedFilter == MI_FILTER_TRASH) {
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(18.dp),
              color = c.danger.copy(alpha = 0.13f),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  tr("最近删除中的笔记将在 30 天后自动永久清除", "Notes here are deleted permanently after 30 days"),
                  color = c.danger,
                  fontSize = 12.sp,
                  modifier = Modifier.weight(1f),
                )
                if (trashedNotes.isNotEmpty()) {
                  TextButton(onClick = { showEmptyTrashConfirm = true }) {
                    Text(tr("全部清空", "Empty"), color = c.danger, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }

          // Notes Masonry Grid / List
          if (displayedNotes.isEmpty()) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 72.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Outlined.Description, null, tint = miFaint.copy(alpha = 0.5f), modifier = Modifier.size(44.dp))
              Text(
                text = when {
                  selectedFilter == MI_FILTER_TRASH -> tr("最近删除为空", "Recently deleted is empty")
                  search.isNotBlank() -> tr("未找到相关笔记", "No matching notes")
                  else -> tr("还没有笔记，点下方 + 开始记录", "No notes yet — tap + below to start")
                },
                color = miMuted,
                fontSize = 14.sp,
              )
            }
          } else if (gridView) {
            val leftCol = displayedNotes.filterIndexed { i, _ -> i % 2 == 0 }
            val rightCol = displayedNotes.filterIndexed { i, _ -> i % 2 == 1 }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                leftCol.forEach { note ->
                  key(note.id) {
                    HyperOsNoteCard(
                      note = note,
                      mediaManager = mediaManager,
                      isTrash = selectedFilter == MI_FILTER_TRASH,
                      compact = true,
                      multiSelectMode = multiSelectMode,
                      selected = note.id in selectedIds,
                      cardDefaultBg = miCard,
                      fgDefault = miFg,
                      mutedDefault = miMuted,
                      faintDefault = miFaint,
                      isDark = isDark,
                      onClick = {
                        if (multiSelectMode) {
                          selectedIds = if (note.id in selectedIds) selectedIds - note.id else selectedIds + note.id
                        } else if (selectedFilter == MI_FILTER_TRASH) {
                          trashActionNote = note
                        } else {
                          openSketchOnLaunch = false
                          startVoiceOnLaunch = false
                          editingNote = note
                        }
                      },
                      onLongClick = {
                        if (selectedFilter != MI_FILTER_TRASH) {
                          multiSelectMode = true
                          selectedIds = selectedIds + note.id
                        } else {
                          trashActionNote = note
                        }
                      },
                    )
                  }
                }
              }
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rightCol.forEach { note ->
                  key(note.id) {
                    HyperOsNoteCard(
                      note = note,
                      mediaManager = mediaManager,
                      isTrash = selectedFilter == MI_FILTER_TRASH,
                      compact = true,
                      multiSelectMode = multiSelectMode,
                      selected = note.id in selectedIds,
                      cardDefaultBg = miCard,
                      fgDefault = miFg,
                      mutedDefault = miMuted,
                      faintDefault = miFaint,
                      isDark = isDark,
                      onClick = {
                        if (multiSelectMode) {
                          selectedIds = if (note.id in selectedIds) selectedIds - note.id else selectedIds + note.id
                        } else if (selectedFilter == MI_FILTER_TRASH) {
                          trashActionNote = note
                        } else {
                          openSketchOnLaunch = false
                          startVoiceOnLaunch = false
                          editingNote = note
                        }
                      },
                      onLongClick = {
                        if (selectedFilter != MI_FILTER_TRASH) {
                          multiSelectMode = true
                          selectedIds = selectedIds + note.id
                        } else {
                          trashActionNote = note
                        }
                      },
                    )
                  }
                }
              }
            }
          } else {
            displayedNotes.forEach { note ->
              key(note.id) {
                HyperOsNoteCard(
                  note = note,
                  mediaManager = mediaManager,
                  isTrash = selectedFilter == MI_FILTER_TRASH,
                  compact = false,
                  multiSelectMode = multiSelectMode,
                  selected = note.id in selectedIds,
                  cardDefaultBg = miCard,
                  fgDefault = miFg,
                  mutedDefault = miMuted,
                  faintDefault = miFaint,
                  isDark = isDark,
                  onClick = {
                    if (multiSelectMode) {
                      selectedIds = if (note.id in selectedIds) selectedIds - note.id else selectedIds + note.id
                    } else if (selectedFilter == MI_FILTER_TRASH) {
                      trashActionNote = note
                    } else {
                      openSketchOnLaunch = false
                      startVoiceOnLaunch = false
                      editingNote = note
                    }
                  },
                  onLongClick = {
                    if (selectedFilter != MI_FILTER_TRASH) {
                      multiSelectMode = true
                      selectedIds = selectedIds + note.id
                    } else {
                      trashActionNote = note
                    }
                  },
                )
              }
            }
          }
        }
      }

      // Multi-select batch bar OR Signature Bottom-Center 3-Icon Floating Glass Pill [📎 | 🎤 | ＋]
      if (multiSelectMode) {
        Surface(
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
          shape = RoundedCornerShape(24.dp),
          color = miCard,
          border = BorderStroke(1.dp, miLine),
          shadowElevation = 12.dp,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            BatchActionButton(Icons.Rounded.PushPin, tr("置顶", "Pin"), miFg, enabled = selectedIds.isNotEmpty()) {
              onBatchPinNotes(selectedIds.toList())
              multiSelectMode = false
              selectedIds = emptySet()
            }
            BatchActionButton(Icons.AutoMirrored.Rounded.DriveFileMove, tr("移动", "Move"), miFg, enabled = selectedIds.isNotEmpty()) {
              showMoveFolderDialog = true
            }
            BatchActionButton(Icons.Rounded.DeleteOutline, tr("删除", "Trash"), c.danger, enabled = selectedIds.isNotEmpty()) {
              onBatchMoveNotesToTrash(selectedIds.toList())
              multiSelectMode = false
              selectedIds = emptySet()
            }
          }
        }
      } else if (selectedFilter != MI_FILTER_TRASH) {
        Column(
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 18.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          // Expandable quick-tools menu above the 📎 icon
          AnimatedVisibility(
            visible = showAttachSheet,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
          ) {
            Surface(
              shape = RoundedCornerShape(22.dp),
              color = miDockBg,
              border = BorderStroke(1.dp, miLine),
              shadowElevation = 12.dp,
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
              ) {
                QuickDockOption(Icons.Rounded.Brush, tr("涂鸦", "Sketch"), c.water, miFg) {
                  openNewNote(XiaomiQuickTemplate.SKETCH)
                }
                QuickDockOption(Icons.Rounded.AccountTree, tr("导图", "MindMap"), MiYellow, miFg) {
                  openNewNote(XiaomiQuickTemplate.MINDMAP)
                }
                QuickDockOption(Icons.Rounded.AutoAwesome, "DeepSeek", MiYellow, miFg) {
                  showAttachSheet = false
                  showHomeAiDialog = true
                }
              }
            }
          }

          // Iconic HyperOS Bottom-Center Floating Glass Pill: [ 📎  |  🎤 (red)  |  ＋ ]
          Surface(
            shape = CircleShape,
            color = miDockBg,
            border = BorderStroke(1.dp, if (isDark) Color(0x28FFFFFF) else Color(0x16000000)),
            shadowElevation = 14.dp,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(26.dp),
            ) {
              IconButton(
                onClick = { showAttachSheet = !showAttachSheet },
                modifier = Modifier.size(46.dp).pressableScale(0.90f),
              ) {
                Icon(
                  Icons.Rounded.AttachFile,
                  contentDescription = tr("更多新建方式", "More creation modes"),
                  tint = if (showAttachSheet) MiYellow else miFg,
                  modifier = Modifier.size(24.dp),
                )
              }
              IconButton(
                onClick = { openNewNote(XiaomiQuickTemplate.VOICE) },
                modifier = Modifier.size(46.dp).pressableScale(0.90f),
              ) {
                Icon(
                  Icons.Rounded.Mic,
                  contentDescription = tr("语音笔记", "Voice Note"),
                  tint = MiMicRed,
                  modifier = Modifier.size(25.dp),
                )
              }
              IconButton(
                onClick = { openNewNote(XiaomiQuickTemplate.STANDARD) },
                modifier = Modifier.size(46.dp).pressableScale(0.90f),
              ) {
                Icon(
                  Icons.Rounded.Add,
                  contentDescription = tr("新建笔记", "New Note"),
                  tint = miFg,
                  modifier = Modifier.size(28.dp),
                )
              }
            }
          }
        }
      }
    } else {
      // ================================================================
      // SCREENSHOT 2: HyperOS Xiaomi Notes Standalone "待办" Page
      // ================================================================
      HyperOsTodosPage(
        tasks = tasks,
        search = todoSearch,
        onSearchChange = { todoSearch = it },
        miCard = miCard,
        miPill = miPill,
        miFg = miFg,
        miMuted = miMuted,
        miFaint = miFaint,
        miLine = miLine,
        onBack = { currentPage = XiaomiPage.NOTES },
        onToggleTask = onToggleTask,
        onDeleteTask = onDeleteTask,
        onStartFocus = { task ->
          onStartFocusTaskFromNotes(task)
          onExitNotes()
        },
        onOpenNewTodo = { showQuickTodoDialog = true },
      )
    }

    // ================================================================
    // SCREENSHOT 3: Left Floating Rounded Folder Drawer
    // ================================================================
    AnimatedVisibility(
      visible = showFolderDrawer,
      enter = fadeIn(tween(180)),
      exit = fadeOut(tween(160)),
      modifier = Modifier.fillMaxSize(),
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0x99000000))
          .clickable { showFolderDrawer = false },
      )
    }

    AnimatedVisibility(
      visible = showFolderDrawer,
      enter = slideInHorizontally(
        initialOffsetX = { -it },
        animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMedium),
      ) + fadeIn(tween(140)),
      exit = slideOutHorizontally(targetOffsetX = { -it }, animationSpec = tween(200)) + fadeOut(tween(140)),
      modifier = Modifier
        .fillMaxHeight()
        .fillMaxWidth(0.79f)
        .padding(start = 12.dp, top = 12.dp, bottom = 14.dp),
    ) {
      Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(28.dp),
        color = miDrawerBg,
        border = BorderStroke(1.dp, miLine),
        shadowElevation = 20.dp,
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
          // Drawer Top Bar: ✕ on left, 📁+ on right
          Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(onClick = { showFolderDrawer = false }) {
              Icon(Icons.Rounded.Close, tr("关闭", "Close"), tint = miFg, modifier = Modifier.size(24.dp))
            }
            IconButton(onClick = { showCreateFolderDialog = true }) {
              Icon(Icons.Rounded.CreateNewFolder, tr("新建文件夹", "New Folder"), tint = miFg, modifier = Modifier.size(24.dp))
            }
          }

          Column(
            modifier = Modifier
              .weight(1f)
              .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            DrawerFolderRow(
              icon = Icons.Outlined.Description,
              label = tr("全部内容", "All Notes"),
              count = activeNotes.size,
              pinned = false,
              selected = selectedFilter == MI_FILTER_ALL,
              fg = miFg,
              muted = miMuted,
              activeBg = miChipActive,
              onClick = { selectedFilter = MI_FILTER_ALL; showFolderDrawer = false },
            )
            DrawerFolderRow(
              icon = Icons.Outlined.Folder,
              label = tr("未分类", "Uncategorized"),
              count = activeNotes.count { it.folderId.isBlank() },
              pinned = false,
              selected = selectedFilter == MI_FILTER_UNCAT,
              fg = miFg,
              muted = miMuted,
              activeBg = miChipActive,
              onClick = { selectedFilter = MI_FILTER_UNCAT; showFolderDrawer = false },
            )
            DrawerFolderRow(
              icon = Icons.Outlined.Lock,
              label = tr("私密笔记", "Private Notes"),
              count = privateNotes.size,
              pinned = false,
              selected = selectedFilter == MI_FILTER_PRIVATE,
              fg = miFg,
              muted = miMuted,
              activeBg = miChipActive,
              onClick = { selectedFilter = MI_FILTER_PRIVATE; showFolderDrawer = false },
            )
            DrawerFolderRow(
              icon = Icons.Outlined.Delete,
              label = tr("最近删除", "Recently Deleted"),
              count = trashedNotes.size,
              pinned = false,
              selected = selectedFilter == MI_FILTER_TRASH,
              fg = miFg,
              muted = miMuted,
              activeBg = miChipActive,
              onClick = { selectedFilter = MI_FILTER_TRASH; showFolderDrawer = false },
            )

            HorizontalDivider(color = miLine, modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp))

            sortedFolders.forEach { folder ->
              val cnt = activeNotes.count { it.folderId == folder.id }
              DrawerFolderRow(
                icon = Icons.Outlined.Folder,
                label = folder.name,
                count = cnt,
                pinned = folder.pinned,
                selected = selectedFilter == folder.id,
                fg = miFg,
                muted = miMuted,
                activeBg = miChipActive,
                onClick = { selectedFilter = folder.id; showFolderDrawer = false },
                onLongClick = { managingFolder = folder },
              )
            }

            if (sortedFolders.isNotEmpty()) {
              Text(
                text = tr("长按文件夹可置顶或删除", "Long-press a folder to pin or delete"),
                color = miFaint,
                fontSize = 11.sp,
                modifier = Modifier.padding(start = 12.dp, top = 12.dp),
              )
            }
          }
        }
      }
    }
  }

  // Folder Long-Press Management Dialog (Pin / Delete)
  managingFolder?.let { f ->
    AlertDialog(
      onDismissRequest = { managingFolder = null },
      containerColor = miCard,
      titleContentColor = miFg,
      title = { Text(f.name, fontWeight = FontWeight.Bold) },
      text = { Text(tr("你可以置顶该文件夹（靠前显示并带黄色图钉），或将其删除。", "Pin this folder to top or delete it (notes move to Uncategorized)."), color = miMuted, fontSize = 13.sp) },
      confirmButton = {
        Button(
          onClick = { onTogglePinFolder(f.id); managingFolder = null },
          colors = ButtonDefaults.buttonColors(containerColor = MiYellow, contentColor = Color(0xFF1A1408)),
        ) {
          Icon(Icons.Rounded.PushPin, null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(if (f.pinned) tr("取消置顶", "Unpin") else tr("置顶文件夹", "Pin Folder"), fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = {
          if (selectedFilter == f.id) selectedFilter = MI_FILTER_ALL
          onDeleteFolder(f.id)
          managingFolder = null
        }) {
          Text(tr("删除文件夹", "Delete"), color = c.danger)
        }
      },
    )
  }

  // Create Folder Dialog
  if (showCreateFolderDialog) {
    var folderName by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showCreateFolderDialog = false },
      containerColor = miCard,
      titleContentColor = miFg,
      title = { Text(tr("新建文件夹", "New Folder"), fontWeight = FontWeight.Bold) },
      text = {
        OutlinedTextField(
          value = folderName,
          onValueChange = { folderName = it.take(20) },
          placeholder = { Text(tr("输入文件夹名称", "Folder name")) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            if (folderName.isNotBlank()) {
              onCreateFolder(folderName.trim())
              showCreateFolderDialog = false
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = MiYellow, contentColor = Color(0xFF1A1408)),
        ) { Text(tr("创建", "Create"), fontWeight = FontWeight.Bold) }
      },
      dismissButton = {
        TextButton(onClick = { showCreateFolderDialog = false }) { Text(tr("取消", "Cancel"), color = miMuted) }
      },
    )
  }

  // Move Selected Notes to Folder Dialog
  if (showMoveFolderDialog) {
    AlertDialog(
      onDismissRequest = { showMoveFolderDialog = false },
      containerColor = miCard,
      titleContentColor = miFg,
      title = { Text(tr("移动到文件夹", "Move to Folder"), fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          TextButton(
            onClick = {
              onMoveNotesToFolder(selectedIds.toList(), "")
              showMoveFolderDialog = false
              multiSelectMode = false
              selectedIds = emptySet()
            },
            modifier = Modifier.fillMaxWidth(),
          ) { Text(tr("未分类", "Uncategorized"), color = miFg) }
          sortedFolders.forEach { f ->
            TextButton(
              onClick = {
                onMoveNotesToFolder(selectedIds.toList(), f.id)
                showMoveFolderDialog = false
                multiSelectMode = false
                selectedIds = emptySet()
              },
              modifier = Modifier.fillMaxWidth(),
            ) { Text(f.name, color = miFg) }
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { showMoveFolderDialog = false }) { Text(tr("取消", "Cancel"), color = miMuted) }
      },
    )
  }

  // Empty Trash Confirm
  if (showEmptyTrashConfirm) {
    AlertDialog(
      onDismissRequest = { showEmptyTrashConfirm = false },
      containerColor = miCard,
      titleContentColor = miFg,
      title = { Text(tr("清空最近删除", "Empty Trash"), fontWeight = FontWeight.Bold) },
      text = { Text(tr("将永久删除 ${trashedNotes.size} 条笔记及其附件，无法恢复。", "Permanently delete ${trashedNotes.size} notes?"), color = miMuted) },
      confirmButton = {
        Button(
          onClick = { onEmptyTrash(); showEmptyTrashConfirm = false },
          colors = ButtonDefaults.buttonColors(containerColor = c.danger, contentColor = Color.White),
        ) { Text(tr("永久清空", "Empty")) }
      },
      dismissButton = {
        TextButton(onClick = { showEmptyTrashConfirm = false }) { Text(tr("取消", "Cancel"), color = miMuted) }
      },
    )
  }

  // Trash Note Action Dialog
  trashActionNote?.let { tn ->
    AlertDialog(
      onDismissRequest = { trashActionNote = null },
      containerColor = miCard,
      titleContentColor = miFg,
      title = { Text(tn.title.ifBlank { tr("无标题笔记", "Untitled") }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
      text = { Text(tr("你可以恢复此笔记，或将其彻底永久删除。", "Restore this note or permanently delete it."), color = miMuted, fontSize = 13.sp) },
      confirmButton = {
        Button(
          onClick = { onRestoreNoteFromTrash(tn.id); trashActionNote = null },
          colors = ButtonDefaults.buttonColors(containerColor = MiYellow, contentColor = Color(0xFF1A1408)),
        ) {
          Icon(Icons.Rounded.RestoreFromTrash, null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(tr("恢复笔记", "Restore"), fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { onPermanentlyDeleteNote(tn.id); trashActionNote = null }) {
          Icon(Icons.Rounded.DeleteForever, null, tint = c.danger, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(3.dp))
          Text(tr("彻底删除", "Delete Forever"), color = c.danger)
        }
      },
    )
  }

  // Quick Add To-do Dialog
  if (showQuickTodoDialog) {
    var todoText by remember { mutableStateOf("") }
    var bucket by remember { mutableStateOf(TaskBucket.TODAY) }
    AlertDialog(
      onDismissRequest = { showQuickTodoDialog = false },
      containerColor = miCard,
      titleContentColor = miFg,
      title = { Text(tr("新建待办", "New To-do"), fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedTextField(
            value = todoText,
            onValueChange = { todoText = it.take(60) },
            placeholder = { Text(tr("输入待办事项", "Enter a to-do")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TaskBucket.entries.forEach { b ->
              val sel = b == bucket
              Surface(
                onClick = { bucket = b },
                shape = CircleShape,
                color = if (sel) MiYellow.copy(alpha = 0.2f) else miPill,
              ) {
                Text(
                  b.displayLabel(),
                  color = if (sel) MiYellow else miMuted,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (todoText.isNotBlank()) {
              onAddTask(todoText.trim(), 1, bucket)
              showQuickTodoDialog = false
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = MiYellow, contentColor = Color(0xFF1A1408)),
        ) { Text(tr("完成", "Add"), fontWeight = FontWeight.Bold) }
      },
      dismissButton = {
        TextButton(onClick = { showQuickTodoDialog = false }) { Text(tr("取消", "Cancel"), color = miMuted) }
      },
    )
  }

  // DeepSeek AI Assistant from Notes Home
  if (showHomeAiDialog) {
    DeepSeekAiAssistantDialog(
      noteTitle = "",
      noteBody = "",
      hasApiKey = deepSeekHasKey,
      currentModel = deepSeekModel,
      inNoteEditor = false,
      onToggleModel = onSetDeepSeekModel,
      onOpenApiSettings = { showDeepSeekSettings = true },
      onRunAction = { action, prompt -> onRunDeepSeekAction(action, "", "", prompt) },
      onCreateNoteFromAi = { aiTitle, aiBody, asMindMap ->
        val created = NoteItem(
          id = "",
          title = aiTitle,
          body = aiBody,
          folderId = if (selectedFilter.startsWith("__")) "" else selectedFilter,
          mindMap = if (asMindMap) MindMapOps.fromNoteBody(aiTitle, aiBody, isEn) else null,
        )
        val saved = onSaveFullNote(created) ?: created
        showHomeAiDialog = false
        openSketchOnLaunch = false
        startVoiceOnLaunch = false
        editingNote = saved
      },
      onDismiss = { showHomeAiDialog = false },
    )
  }

  // DeepSeek API Settings Dialog
  if (showDeepSeekSettings) {
    DeepSeekSettingsDialog(
      initialApiKey = deepSeekApiKey,
      initialBaseUrl = deepSeekBaseUrl,
      initialModel = deepSeekModel,
      onTestConnection = onTestDeepSeekConnection,
      onSave = onSaveDeepSeekConfig,
      onDismiss = { showDeepSeekSettings = false },
    )
  }

  // Full-Screen Note Editor
  editingNote?.let { note ->
    NoteEditorFullScreenDialog(
      initialNote = note,
      folders = sortedFolders,
      mediaManager = mediaManager,
      autoOpenSketch = openSketchOnLaunch,
      autoStartVoice = startVoiceOnLaunch,
      deepSeekHasKey = deepSeekHasKey,
      deepSeekModel = deepSeekModel,
      onToggleDeepSeekModel = onSetDeepSeekModel,
      onOpenDeepSeekSettings = { showDeepSeekSettings = true },
      onRunDeepSeekAction = onRunDeepSeekAction,
      onRunDeepSeekChat = onRunDeepSeekChat,
      onPinToHomeScreen = onPinNoteToHomeScreen,
      onEmitToast = onEmitNoteToast,
      onDismiss = {
        editingNote = null
        openSketchOnLaunch = false
        startVoiceOnLaunch = false
      },
      onSave = onSaveFullNote,
      onMoveToTrash = { id ->
        onMoveNoteToTrash(id)
        editingNote = null
      },
      onShareText = onShareNoteText,
      onShareLongImage = onShareNoteLongImage,
      onSendChecklistToTodayTask = onSendChecklistToTodayTask,
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HyperOsNoteCard(
  note: NoteItem,
  mediaManager: NoteMediaManager,
  isTrash: Boolean,
  compact: Boolean,
  multiSelectMode: Boolean,
  selected: Boolean,
  cardDefaultBg: Color,
  fgDefault: Color,
  mutedDefault: Color,
  faintDefault: Color,
  isDark: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
) {
  val isEn = LocalIsEnglish.current
  val context = LocalContext.current
  val cardBg = paperCardColor(note.paperStyle, cardDefaultBg, isDark)
  val cardFg = paperForegroundColor(note.paperStyle, fgDefault, isDark)
  val cardMuted = paperMutedColor(note.paperStyle, mutedDefault, isDark)
  val firstImage = note.images.firstOrNull()
  val firstImageFile = remember(firstImage?.fileName) {
    firstImage?.let { mediaManager.imageFile(it.fileName) }?.takeIf { it.exists() }
  }

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .pressableScale(0.98f)
      .clip(RoundedCornerShape(20.dp))
      .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    shape = RoundedCornerShape(20.dp),
    color = cardBg,
    border = if (selected) BorderStroke(1.8.dp, MiYellow) else null,
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (multiSelectMode) {
          Icon(
            if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            null,
            tint = if (selected) MiYellow else faintDefault,
            modifier = Modifier.size(18.dp).padding(top = 2.dp),
          )
        }
        Text(
          text = note.title.ifBlank { tr("无标题笔记", "Untitled") },
          color = cardFg,
          fontSize = 17.sp,
          fontWeight = FontWeight.Bold,
          lineHeight = 23.sp,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
      }

      if (note.body.isNotBlank()) {
        val cleanPreview = remember(note.body) {
          note.body.replace("**", "").replace("==", "").replace(Regex("^#+\\s*", RegexOption.MULTILINE), "").trim()
        }
        Text(
          text = cleanPreview,
          color = cardMuted,
          fontSize = 14.sp,
          lineHeight = 21.sp,
          maxLines = if (compact) 5 else 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (note.checklist.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          note.checklist.take(3).forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(
                if (item.checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                null,
                tint = if (item.checked) MiYellow else cardMuted,
                modifier = Modifier.size(14.dp),
              )
              Text(
                item.text,
                color = if (item.checked) cardMuted.copy(alpha = 0.6f) else cardMuted,
                fontSize = 13.sp,
                textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      if (firstImageFile != null) {
        AsyncImage(
          model = remember(firstImageFile) {
            ImageRequest.Builder(context)
              .data(firstImageFile)
              .size(480)
              .crossfade(true)
              .build()
          },
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .fillMaxWidth()
            .height(if (compact) 104.dp else 140.dp)
            .clip(RoundedCornerShape(12.dp)),
        )
      }

      // Signature bottom footer: "置顶 📌" for pinned notes, clean date otherwise
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (note.pinned && !isTrash) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr("置顶", "Pinned"), color = cardMuted.copy(alpha = 0.85f), fontSize = 12.sp)
            Icon(Icons.Rounded.PushPin, null, tint = MiYellow, modifier = Modifier.size(13.dp))
          }
        } else {
          Text(
            text = formatXiaomiTimestamp(note.updatedAt, isEn),
            color = cardMuted.copy(alpha = 0.78f),
            fontSize = 12.sp,
            style = TextStyle(fontFeatureSettings = "tnum"),
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          if (note.audios.isNotEmpty()) {
            Icon(Icons.Rounded.Mic, null, tint = MiMicRed, modifier = Modifier.size(13.dp))
          }
          if (note.mindMap != null) {
            Icon(Icons.Rounded.AccountTree, null, tint = MiYellow, modifier = Modifier.size(13.dp))
          }
        }
      }
    }
  }
}

@Composable
private fun HyperOsTodosPage(
  tasks: List<TaskItem>,
  search: String,
  onSearchChange: (String) -> Unit,
  miCard: Color,
  miPill: Color,
  miFg: Color,
  miMuted: Color,
  miFaint: Color,
  miLine: Color,
  onBack: () -> Unit,
  onToggleTask: (String) -> Unit,
  onDeleteTask: (String) -> Unit,
  onStartFocus: (TaskItem) -> Unit,
  onOpenNewTodo: () -> Unit,
) {
  var showDone by remember { mutableStateOf(true) }
  val filtered = remember(tasks, search) {
    val q = search.trim().lowercase()
    if (q.isEmpty()) tasks else tasks.filter { it.title.lowercase().contains(q) }
  }
  val active = remember(filtered) { filtered.filter { !it.completed } }
  val done = remember(filtered) { filtered.filter { it.completed } }

  Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {
      // Top Back Arrow (<)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onBack) {
          Icon(Icons.AutoMirrored.Rounded.ArrowBackIos, tr("返回笔记", "Back to Notes"), tint = miFg, modifier = Modifier.size(20.dp))
        }
      }

      Column(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp)
          .padding(bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Large Left-Aligned Heading: 待办
        Text(
          text = tr("待办", "To-dos"),
          color = miFg,
          fontSize = 31.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(start = 6.dp, top = 2.dp),
        )

        // Pill Search Bar: 搜索待办
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = CircleShape,
          color = miPill,
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Rounded.Search, null, tint = miFaint, modifier = Modifier.size(20.dp))
            BasicTextField(
              value = search,
              onValueChange = onSearchChange,
              singleLine = true,
              textStyle = TextStyle(color = miFg, fontSize = 15.sp),
              cursorBrush = SolidColor(MiYellow),
              decorationBox = { inner ->
                if (search.isEmpty()) Text(tr("搜索待办", "Search to-dos"), color = miFaint, fontSize = 15.sp)
                inner()
              },
              modifier = Modifier.weight(1f),
            )
            if (search.isNotEmpty()) {
              Icon(Icons.Rounded.Close, null, tint = miMuted, modifier = Modifier.size(18.dp).clickable { onSearchChange("") })
            }
          }
        }

        if (active.isEmpty() && done.isEmpty()) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 72.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(tr("还没有待办事项，点右下角 + 添加", "No to-dos yet — tap + below to add"), color = miMuted, fontSize = 14.sp)
          }
        } else {
          // Active To-do Cards (authentic HyperOS 20dp rounded cards + rounded-square checkboxes)
          active.forEach { task ->
            key(task.id) {
              Surface(
                modifier = Modifier.fillMaxWidth().pressableScale(0.985f),
                shape = RoundedCornerShape(20.dp),
                color = miCard,
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleTask(task.id) }
                    .padding(horizontal = 18.dp, vertical = 20.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                  // Rounded-square empty checkbox (matching Screenshot 2!)
                  Box(
                    modifier = Modifier
                      .size(20.dp)
                      .clip(RoundedCornerShape(6.dp))
                      .border(1.8.dp, miFaint, RoundedCornerShape(6.dp)),
                  )
                  Text(
                    text = task.title,
                    color = miFg,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                  )
                  IconButton(onClick = { onStartFocus(task) }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.PlayArrow, tr("专注", "Focus"), tint = MiYellow, modifier = Modifier.size(20.dp))
                  }
                  IconButton(onClick = { onDeleteTask(task.id) }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, null, tint = miFaint.copy(alpha = 0.7f), modifier = Modifier.size(17.dp))
                  }
                }
              }
            }
          }

          // Collapsible Completed Section: 已完成 N    ^
          if (done.isNotEmpty()) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { showDone = !showDone }
                .padding(horizontal = 8.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = tr("已完成 ${done.size}", "Completed ${done.size}"),
                color = miMuted,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
              )
              Icon(
                if (showDone) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = miMuted,
                modifier = Modifier.size(20.dp),
              )
            }

            AnimatedVisibility(visible = showDone) {
              Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                done.forEach { task ->
                  key(task.id) {
                    Surface(
                      modifier = Modifier.fillMaxWidth(),
                      shape = RoundedCornerShape(20.dp),
                      color = miCard.copy(alpha = 0.72f),
                    ) {
                      Row(
                        modifier = Modifier
                          .fillMaxWidth()
                          .clickable { onToggleTask(task.id) }
                          .padding(horizontal = 18.dp, vertical = 19.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                      ) {
                        Box(
                          modifier = Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(miFaint.copy(alpha = 0.55f)),
                          contentAlignment = Alignment.Center,
                        ) {
                          Icon(Icons.Rounded.Check, null, tint = Color.Black, modifier = Modifier.size(14.dp))
                        }
                        Text(
                          text = task.title,
                          color = miFaint,
                          fontSize = 16.sp,
                          textDecoration = TextDecoration.LineThrough,
                          modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { onDeleteTask(task.id) }, modifier = Modifier.size(28.dp)) {
                          Icon(Icons.Rounded.DeleteOutline, null, tint = miFaint.copy(alpha = 0.5f), modifier = Modifier.size(16.dp))
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    // Bottom-right signature yellow circular `+` FAB (matching Screenshot 2!)
    Box(
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(end = 22.dp, bottom = 26.dp)
        .size(58.dp)
        .pressableScale(0.92f)
        .shadow(14.dp, CircleShape, ambientColor = MiYellow.copy(alpha = 0.4f), spotColor = MiYellow.copy(alpha = 0.4f))
        .clip(CircleShape)
        .background(MiYellow)
        .clickable(onClick = onOpenNewTodo),
      contentAlignment = Alignment.Center,
    ) {
      Icon(Icons.Rounded.Add, tr("新建待办", "New To-do"), tint = Color.White, modifier = Modifier.size(30.dp))
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerFolderRow(
  icon: ImageVector,
  label: String,
  count: Int,
  pinned: Boolean,
  selected: Boolean,
  fg: Color,
  muted: Color,
  activeBg: Color,
  onClick: () -> Unit,
  onLongClick: (() -> Unit)? = null,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .background(if (selected) activeBg else Color.Transparent)
      .combinedClickable(onClick = onClick, onLongClick = onLongClick)
      .padding(horizontal = 14.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
    Spacer(Modifier.width(14.dp))
    Text(
      text = label,
      color = fg,
      fontSize = 16.sp,
      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    if (pinned) {
      Icon(Icons.Rounded.PushPin, null, tint = MiYellow, modifier = Modifier.size(14.dp))
      Spacer(Modifier.width(8.dp))
    }
    Text(
      text = "$count",
      color = muted,
      fontSize = 14.sp,
      style = TextStyle(fontFeatureSettings = "tnum"),
    )
  }
}

@Composable
private fun QuickDockOption(
  icon: ImageVector,
  label: String,
  tint: Color,
  fg: Color,
  onClick: () -> Unit,
) {
  Column(
    modifier = Modifier
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
    Text(label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Medium)
  }
}

@Composable
private fun BatchActionButton(
  icon: ImageVector,
  label: String,
  tint: Color,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  val alpha = if (enabled) 1f else 0.35f
  Column(
    modifier = Modifier
      .clip(RoundedCornerShape(12.dp))
      .clickable(enabled = enabled, onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Icon(icon, null, tint = tint.copy(alpha = alpha), modifier = Modifier.size(20.dp))
    Text(label, color = tint.copy(alpha = alpha), fontSize = 11.sp, fontWeight = FontWeight.Medium)
  }
}

private fun formatXiaomiTimestamp(epochMs: Long, isEn: Boolean): String {
  val now = Calendar.getInstance()
  val target = Calendar.getInstance().apply { timeInMillis = epochMs }
  val sameDay = now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
    now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
  return if (sameDay) {
    val hm = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMs))
    if (isEn) "Today $hm" else "今天 $hm"
  } else if (now.get(Calendar.YEAR) == target.get(Calendar.YEAR)) {
    val pattern = if (isEn) "MMM d" else "M月d日"
    SimpleDateFormat(pattern, if (isEn) Locale.ENGLISH else Locale.CHINA).format(Date(epochMs))
  } else {
    SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(epochMs))
  }
}
