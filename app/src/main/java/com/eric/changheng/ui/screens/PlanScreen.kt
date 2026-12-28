package com.eric.changheng.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eric.changheng.model.CalendarEventItem
import com.eric.changheng.model.PlanSubTab
import com.eric.changheng.model.RoutineItem
import com.eric.changheng.model.RoutineKind
import com.eric.changheng.model.TaskBucket
import com.eric.changheng.model.TaskItem
import com.eric.changheng.ui.components.ChanghengSubNav
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import com.eric.changheng.ui.i18n.LocalIsEnglish
import com.eric.changheng.ui.i18n.defaultRoutineDisplayName
import com.eric.changheng.ui.i18n.displayLabel
import com.eric.changheng.ui.i18n.tr
import com.eric.changheng.ui.motion.AnimatedDisclosure
import com.eric.changheng.ui.motion.CurvedDeletableItem
import com.eric.changheng.ui.motion.LocalReducedMotion
import com.eric.changheng.ui.motion.SpringProgressBar
import kotlinx.coroutines.delay
import com.eric.changheng.ui.theme.LocalChanghengColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val WEEK_ZH = listOf("日", "一", "二", "三", "四", "五", "六")
private val WEEK_EN = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
private val WEEK_EN_SHORT = listOf("S", "M", "T", "W", "T", "F", "S")

@Composable
fun PlanRootScreen(
  subTab: PlanSubTab,
  onSelectSubTab: (PlanSubTab) -> Unit,
  tasks: List<TaskItem>,
  routines: List<RoutineItem>,
  calendarGranted: Boolean,
  calendarShow: Boolean,
  todayCalendarEvents: List<CalendarEventItem>,
  onAddTask: (String, Int, TaskBucket) -> Unit,
  onUpdateTask: (String, String, Int, TaskBucket) -> Unit,
  onToggleTask: (String) -> Unit,
  onDeleteTask: (String) -> Unit,
  onReorderTask: (String, String) -> Unit,
  onBulkCompleteTasks: (List<String>) -> Unit,
  onStartFocusTask: (TaskItem) -> Unit,
  onSaveRoutine: (String?, String, String, RoutineKind, List<Int>) -> Unit,
  onToggleRoutine: (String, Boolean) -> Unit,
  onDeleteRoutine: (String) -> Unit,
  onStartFromRoutine: (RoutineItem) -> Unit,
  onRefreshCalendar: () -> Unit,
  onOpenSystemCalendar: () -> Unit,
  scrollState: ScrollState = rememberScrollState(),
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(scrollState)
      .padding(horizontal = 20.dp)
      .padding(bottom = 116.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    ChanghengSubNav(
      labels = PlanSubTab.entries.map { it.displayLabel() },
      selectedIndex = PlanSubTab.entries.indexOf(subTab),
      onSelect = { onSelectSubTab(PlanSubTab.entries[it]) },
    )

    when (subTab) {
      PlanSubTab.TASKS -> TasksSubView(
        tasks = tasks,
        onAddTask = onAddTask,
        onUpdateTask = onUpdateTask,
        onToggleTask = onToggleTask,
        onDeleteTask = onDeleteTask,
        onReorderTask = onReorderTask,
        onBulkCompleteTasks = onBulkCompleteTasks,
        onStartFocusTask = onStartFocusTask,
      )
      PlanSubTab.ROUTINE -> RoutineAndCalendarSubView(
        routines = routines,
        calendarGranted = calendarGranted,
        calendarShow = calendarShow,
        todayCalendarEvents = todayCalendarEvents,
        onSaveRoutine = onSaveRoutine,
        onToggleRoutine = onToggleRoutine,
        onDeleteRoutine = onDeleteRoutine,
        onStartFromRoutine = onStartFromRoutine,
        onRefreshCalendar = onRefreshCalendar,
        onOpenSystemCalendar = onOpenSystemCalendar,
      )
    }
  }
}

@Composable
private fun TasksSubView(
  tasks: List<TaskItem>,
  onAddTask: (String, Int, TaskBucket) -> Unit,
  onUpdateTask: (String, String, Int, TaskBucket) -> Unit,
  onToggleTask: (String) -> Unit,
  onDeleteTask: (String) -> Unit,
  onReorderTask: (String, String) -> Unit,
  onBulkCompleteTasks: (List<String>) -> Unit,
  onStartFocusTask: (TaskItem) -> Unit,
) {
  val c = LocalChanghengColors.current
  val reducedMotion = LocalReducedMotion.current
  var selectedBucket by remember { mutableStateOf(TaskBucket.TODAY) }
  var draft by remember { mutableStateOf("") }
  var est by remember { mutableIntStateOf(1) }
  var showDone by remember { mutableStateOf(false) }
  var editingTask by remember { mutableStateOf<TaskItem?>(null) }
  var staggeredBulkIds by remember { mutableStateOf<List<String>>(emptyList()) }
  var bulkWaveSeq by remember { mutableIntStateOf(0) }

  // Drag-to-Reorder state (Pattern #2)
  var draggedId by remember { mutableStateOf<String?>(null) }
  var draggedFromIdx by remember { mutableIntStateOf(-1) }
  var dragOffsetY by remember { mutableFloatStateOf(0f) }
  var rowHeightPx by remember { mutableFloatStateOf(160f) }

  val todayList = remember(tasks) { tasks.filter { it.bucket == TaskBucket.TODAY || it.bucket == TaskBucket.DAILY } }
  val todayDone = todayList.count { it.completed }
  val todayProgress = if (todayList.isEmpty()) 0f else todayDone.toFloat() / todayList.size.toFloat()

  val bucketItems = remember(tasks, selectedBucket) {
    when (selectedBucket) {
      TaskBucket.TODAY -> tasks.filter { it.bucket == TaskBucket.TODAY || it.bucket == TaskBucket.DAILY }
      TaskBucket.TOMORROW -> tasks.filter { it.bucket == TaskBucket.TOMORROW }
      TaskBucket.DAILY -> tasks.filter { it.bucket == TaskBucket.DAILY }
    }
  }
  val activeItems = bucketItems.filter { !it.completed }
  val doneItems = bucketItems.filter { it.completed }

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(24.dp),
    color = c.surface,
    border = BorderStroke(1.dp, c.line),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(Brush.radialGradient(listOf(c.sport.copy(alpha = 0.16f), Color.Transparent), radius = 520f))
        .padding(20.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Rounded.Checklist, contentDescription = null, tint = c.sport, modifier = Modifier.size(16.dp))
          Text(tr("今日任务", "Today's Tasks"), color = c.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "$todayDone",
            color = c.fg,
            fontSize = 44.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum"),
          )
          Text(
            text = tr("/ ${todayList.size} 项完成", "/ ${todayList.size} done"),
            color = c.muted,
            fontSize = 14.sp,
            modifier = Modifier.padding(bottom = 8.dp),
          )
        }
        SpringProgressBar(
          progress = todayProgress,
          color = c.sport,
          trackColor = c.surface3,
          height = 6.dp,
        )
      }
    }
  }

  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    TaskBucket.entries.forEach { b ->
      val on = b == selectedBucket
      Surface(
        onClick = { selectedBucket = b },
        modifier = Modifier.weight(1f),
        shape = RoundedCornerShape(14.dp),
        color = if (on) c.sportSoft else c.surface2,
        border = BorderStroke(1.dp, if (on) c.sport.copy(alpha = 0.4f) else c.line),
      ) {
        Box(modifier = Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
          Text(b.displayLabel(), color = if (on) c.sport else c.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
      }
    }
  }

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(24.dp),
    color = c.surface,
    border = BorderStroke(1.dp, c.line),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      val placeholder = when (selectedBucket) {
        TaskBucket.TODAY -> tr("添加今天要做的事", "Add a task for today")
        TaskBucket.TOMORROW -> tr("添加明天要做的事", "Add a task for tomorrow")
        TaskBucket.DAILY -> tr("添加每天重复的任务", "Add a daily recurring task")
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = draft,
          onValueChange = { draft = it.take(60) },
          placeholder = { Text(placeholder, fontSize = 14.sp, color = c.faint) },
          singleLine = true,
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(14.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = c.surface2,
            unfocusedContainerColor = c.surface2,
            focusedBorderColor = c.sport,
            unfocusedBorderColor = c.line,
          ),
        )

        Surface(
          shape = RoundedCornerShape(14.dp),
          color = c.surface2,
          border = BorderStroke(1.dp, c.line),
        ) {
          Row(modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (est > 1) est-- }, modifier = Modifier.size(28.dp)) {
              Icon(Icons.Rounded.Remove, contentDescription = null, tint = c.muted, modifier = Modifier.size(15.dp))
            }
            Text("$est", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.padding(horizontal = 4.dp))
            IconButton(onClick = { if (est < 16) est++ }, modifier = Modifier.size(28.dp)) {
              Icon(Icons.Rounded.Add, contentDescription = null, tint = c.muted, modifier = Modifier.size(15.dp))
            }
          }
        }

        Surface(
          onClick = {
            if (draft.isNotBlank()) {
              onAddTask(draft, est, selectedBucket)
              draft = ""
              est = 1
            }
          },
          shape = RoundedCornerShape(14.dp),
          color = c.sport,
          modifier = Modifier.size(48.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = Color(0xFF0E1A15))
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(tr("预计 $est 个番茄", "Estimated: $est pomodoro(s)"), color = c.faint, fontSize = 12.sp)
        if (activeItems.size >= 2) {
          Surface(
            onClick = {
              val ids = activeItems.map { it.id }
              staggeredBulkIds = ids
              bulkWaveSeq++
              showDone = true
              onBulkCompleteTasks(ids)
            },
            shape = CircleShape,
            color = c.sportSoft,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(Icons.Rounded.DoneAll, null, tint = c.sport, modifier = Modifier.size(13.dp))
              Text(tr("全部完成", "Complete all"), color = c.sport, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
          }
        }
      }

      if (activeItems.isEmpty() && doneItems.isEmpty()) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(vertical = 22.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            tr("${selectedBucket.label}还没有任务", "No tasks for ${selectedBucket.displayLabel().lowercase()}"),
            color = c.muted,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
          )
          Text(tr("在上面写下要做的事", "Type something to get done above"), color = c.faint, fontSize = 12.sp)
        }
      } else {
        val targetDropIdx = if (draggedId != null && draggedFromIdx in activeItems.indices) {
          val deltaSlots = (dragOffsetY / rowHeightPx.coerceAtLeast(1f)).let { kotlin.math.round(it).toInt() }
          (draggedFromIdx + deltaSlots).coerceIn(0, (activeItems.size - 1).coerceAtLeast(0))
        } else -1

        activeItems.forEachIndexed { idx, task ->
          key(task.id) {
            if (idx > 0) HorizontalDivider(color = c.line)
            val isDragging = draggedId == task.id
            val siblingShiftTarget = when {
              draggedId == null || isDragging -> 0f
              draggedFromIdx < targetDropIdx && idx in (draggedFromIdx + 1)..targetDropIdx -> -rowHeightPx
              draggedFromIdx > targetDropIdx && idx in targetDropIdx until draggedFromIdx -> rowHeightPx
              else -> 0f
            }
            val siblingShiftY by animateFloatAsState(
              targetValue = siblingShiftTarget,
              animationSpec = if (reducedMotion) tween(0) else spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
              label = "taskReorderShift_${task.id}",
            )
            val liftScale by animateFloatAsState(
              targetValue = if (isDragging) 1.03f else 1f,
              animationSpec = if (reducedMotion) tween(0) else spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
              label = "taskLiftScale_${task.id}",
            )

            Box(
              modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { if (!isDragging && it.height > 20) rowHeightPx = it.height.toFloat() }
                .zIndex(if (isDragging) 10f else 0f)
                .graphicsLayer {
                  translationY = if (isDragging) dragOffsetY else siblingShiftY
                  scaleX = liftScale
                  scaleY = liftScale
                }
                .then(
                  if (isDragging) Modifier
                    .shadow(10.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.surface2)
                  else Modifier
                ),
            ) {
              CurvedDeletableItem(onDelete = { onDeleteTask(task.id) }) { triggerDelete ->
                TaskRowItem(
                  task = task,
                  showDragHandle = activeItems.size >= 2,
                  onDragStart = {
                    draggedId = task.id
                    draggedFromIdx = idx
                    dragOffsetY = 0f
                  },
                  onDragDelta = { dy -> dragOffsetY += dy },
                  onDragEnd = {
                    val destIdx = targetDropIdx
                    if (draggedFromIdx in activeItems.indices && destIdx in activeItems.indices && destIdx != draggedFromIdx) {
                      onReorderTask(task.id, activeItems[destIdx].id)
                    }
                    draggedId = null
                    draggedFromIdx = -1
                    dragOffsetY = 0f
                  },
                  staggerOrder = -1,
                  bulkWaveSeq = 0,
                  onToggle = { onToggleTask(task.id) },
                  onClickEdit = { editingTask = task },
                  onStartFocus = { onStartFocusTask(task) },
                  onDelete = triggerDelete,
                )
              }
            }
          }
        }
        if (doneItems.isNotEmpty()) {
          AnimatedDisclosure(
            expanded = showDone,
            onToggle = { showDone = !showDone },
            headerLabel = tr("已完成（${doneItems.size}）", "Completed (${doneItems.size})"),
            modifier = Modifier.padding(top = 6.dp),
          ) {
            doneItems.forEach { task ->
              key(task.id) {
                val staggerIdx = staggeredBulkIds.indexOf(task.id)
                CurvedDeletableItem(onDelete = { onDeleteTask(task.id) }) { triggerDelete ->
                  TaskRowItem(
                    task = task,
                    showDragHandle = false,
                    onDragStart = {},
                    onDragDelta = {},
                    onDragEnd = {},
                    staggerOrder = staggerIdx,
                    bulkWaveSeq = bulkWaveSeq,
                    onToggle = { onToggleTask(task.id) },
                    onClickEdit = { editingTask = task },
                    onStartFocus = { onStartFocusTask(task) },
                    onDelete = triggerDelete,
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  Text(
    text = tr(
      "点 ▶ 直接开始专注这件事，番茄会算到这项任务上\n没做完的任务会留到第二天",
      "Tap ▶ to focus directly on a task — pomodoros count toward it\nUnfinished tasks roll over to the next day",
    ),
    color = c.faint,
    fontSize = 12.sp,
    textAlign = TextAlign.Center,
    lineHeight = 18.sp,
    modifier = Modifier.fillMaxWidth(),
  )

  editingTask?.let { t ->
    var titleEdit by remember(t.id) { mutableStateOf(t.title) }
    var estEdit by remember(t.id) { mutableIntStateOf(t.estPomodoros) }
    var bucketEdit by remember(t.id) { mutableStateOf(t.bucket) }
    AlertDialog(
      onDismissRequest = { editingTask = null },
      containerColor = c.surface,
      titleContentColor = c.fg,
      title = { Text(tr("编辑任务", "Edit Task"), fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedTextField(value = titleEdit, onValueChange = { titleEdit = it.take(60) }, label = { Text(tr("任务内容", "Task title")) }, singleLine = true)
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("预计番茄：", "Est. pomodoros:"), color = c.muted, fontSize = 13.sp)
            OutlinedButton(onClick = { if (estEdit > 1) estEdit-- }) { Text("-") }
            Text("$estEdit", color = c.fg, fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = { if (estEdit < 16) estEdit++ }) { Text("+") }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TaskBucket.entries.forEach { b ->
              Surface(onClick = { bucketEdit = b }, shape = CircleShape, color = if (bucketEdit == b) c.sportSoft else c.surface2) {
                Text(b.displayLabel(), color = if (bucketEdit == b) c.sport else c.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = { onUpdateTask(t.id, titleEdit, estEdit, bucketEdit); editingTask = null },
          colors = ButtonDefaults.buttonColors(containerColor = c.sport, contentColor = Color(0xFF0E1A15)),
        ) { Text(tr("保存", "Save")) }
      },
      dismissButton = { TextButton(onClick = { editingTask = null }) { Text(tr("取消", "Cancel"), color = c.muted) } },
    )
  }
}

@Composable
private fun TaskRowItem(
  task: TaskItem,
  showDragHandle: Boolean,
  onDragStart: () -> Unit,
  onDragDelta: (Float) -> Unit,
  onDragEnd: () -> Unit,
  staggerOrder: Int,
  bulkWaveSeq: Int,
  onToggle: () -> Unit,
  onClickEdit: () -> Unit,
  onStartFocus: () -> Unit,
  onDelete: () -> Unit,
) {
  val c = LocalChanghengColors.current
  val reduced = LocalReducedMotion.current
  val checkScale = remember { Animatable(1f) }

  // Pattern #3: Staggered Bulk Selection elastic scale pop on newly completed items
  LaunchedEffect(bulkWaveSeq, staggerOrder) {
    if (!reduced && bulkWaveSeq > 0 && staggerOrder >= 0) {
      checkScale.snapTo(0.62f)
      delay(staggerOrder * 45L)
      checkScale.animateTo(1.26f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
      checkScale.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium))
    }
  }

  Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    if (showDragHandle) {
      Box(
        modifier = Modifier
          .size(28.dp)
          .pointerInput(task.id) {
            detectVerticalDragGestures(
              onDragStart = { onDragStart() },
              onDragEnd = { onDragEnd() },
              onDragCancel = { onDragEnd() },
              onVerticalDrag = { change, dragAmount ->
                change.consume()
                onDragDelta(dragAmount)
              },
            )
          },
        contentAlignment = Alignment.Center,
      ) {
        Icon(Icons.Rounded.DragIndicator, contentDescription = tr("拖拽排序", "Drag to reorder"), tint = c.faint, modifier = Modifier.size(16.dp))
      }
    }
    IconButton(onClick = onToggle, modifier = Modifier.size(36.dp)) {
      Icon(
        imageVector = if (task.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
        contentDescription = null,
        tint = if (task.completed) c.sport else c.muted,
        modifier = Modifier
          .size(22.dp)
          .graphicsLayer {
            scaleX = checkScale.value
            scaleY = checkScale.value
          },
      )
    }
    Column(modifier = Modifier.weight(1f).clickable { onClickEdit() }.padding(horizontal = 4.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = task.title,
          color = if (task.completed) c.faint else c.fg,
          fontSize = 15.sp,
          fontWeight = FontWeight.Medium,
          textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        if (task.bucket == TaskBucket.DAILY) {
          Box(modifier = Modifier.clip(CircleShape).background(c.surface2).padding(horizontal = 6.dp, vertical = 1.dp)) {
            Text(tr("每天", "Daily"), color = c.muted, fontSize = 10.sp)
          }
        }
      }
      Text(
        text = tr("番茄 ${task.donePomodoros}/${task.estPomodoros}", "${task.donePomodoros}/${task.estPomodoros} pomodoros"),
        color = c.faint,
        fontSize = 11.sp,
        style = TextStyle(fontFeatureSettings = "tnum"),
      )
    }
    if (!task.completed) {
      Surface(onClick = onStartFocus, shape = CircleShape, color = c.accentSoft) {
        Icon(Icons.Rounded.PlayArrow, null, tint = c.accent, modifier = Modifier.padding(7.dp).size(16.dp))
      }
    }
    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
      Icon(Icons.Rounded.DeleteOutline, null, tint = c.faint, modifier = Modifier.size(17.dp))
    }
  }
}

@Composable
private fun RoutineAndCalendarSubView(
  routines: List<RoutineItem>,
  calendarGranted: Boolean,
  calendarShow: Boolean,
  todayCalendarEvents: List<CalendarEventItem>,
  onSaveRoutine: (String?, String, String, RoutineKind, List<Int>) -> Unit,
  onToggleRoutine: (String, Boolean) -> Unit,
  onDeleteRoutine: (String) -> Unit,
  onStartFromRoutine: (RoutineItem) -> Unit,
  onRefreshCalendar: () -> Unit,
  onOpenSystemCalendar: () -> Unit,
) {
  val c = LocalChanghengColors.current
  val isEn = LocalIsEnglish.current
  var editingRoutine by remember { mutableStateOf<RoutineItem?>(null) }
  var creatingNew by remember { mutableStateOf(false) }

  val now = Calendar.getInstance()
  val todayDow = now.get(Calendar.DAY_OF_WEEK) - 1
  val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
  val dateHeader = remember(isEn) {
    val cal = Calendar.getInstance()
    if (isEn) {
      SimpleDateFormat("MMM d, EEE", Locale.ENGLISH).format(cal.time)
    } else {
      "${cal.get(Calendar.MONTH) + 1}月${cal.get(Calendar.DAY_OF_MONTH)}日 周${WEEK_ZH[cal.get(Calendar.DAY_OF_WEEK) - 1]}"
    }
  }

  val nextInfo = remember(routines, todayDow, nowMinutes, isEn) {
    var best: Triple<RoutineItem, String, Int>? = null
    for (offset in 0..7) {
      val d = (todayDow + offset) % 7
      val candidates = routines.filter { it.enabled && d in it.days }.sortedBy { it.time }
      for (r in candidates) {
        val parts = r.time.split(":")
        val mins = (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (parts.getOrNull(1)?.toIntOrNull() ?: 0)
        val delta = offset * 1440 + mins - nowMinutes
        if (delta > 0) {
          val dayLabel = when (offset) {
            0 -> if (isEn) "Today" else "今天"
            1 -> if (isEn) "Tomorrow" else "明天"
            else -> if (isEn) WEEK_EN[d] else "周${WEEK_ZH[d]}"
          }
          best = Triple(r, dayLabel, delta)
          break
        }
      }
      if (best != null) break
    }
    best
  }

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(24.dp),
    color = c.surface,
    border = BorderStroke(1.dp, c.line),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(Brush.radialGradient(listOf(c.longBreak.copy(alpha = 0.18f), Color.Transparent), radius = 520f))
        .padding(20.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Rounded.Alarm, null, tint = c.longBreak, modifier = Modifier.size(16.dp))
          Text(tr("下一项作息", "Next Routine"), color = c.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(nextInfo?.second ?: tr("今天", "Today"), color = c.muted, fontSize = 13.sp)
            Text(nextInfo?.first?.let { defaultRoutineDisplayName(it.name) } ?: tr("暂无安排", "No routine scheduled"), color = c.fg, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(nextInfo?.first?.time ?: tr("添加一项作息吧", "Add a routine item below"), color = c.faint, fontSize = 13.sp, style = TextStyle(fontFeatureSettings = "tnum"))
          }
          if (nextInfo != null) {
            val mins = nextInfo.third
            val countText = if (isEn) {
              if (mins < 60) "${mins}m" else "${mins / 60}h ${mins % 60}m"
            } else {
              if (mins < 60) "${mins}分" else "${mins / 60}时${mins % 60}分"
            }
            Column(horizontalAlignment = Alignment.End) {
              Text(countText, color = c.longBreak, fontSize = 22.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
              Text(tr("后开始", "from now"), color = c.faint, fontSize = 11.sp)
            }
          }
        }
      }
    }
  }

  if (calendarShow) {
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(22.dp),
      color = c.surface,
      border = BorderStroke(1.dp, c.line),
    ) {
      Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.CalendarMonth, null, tint = c.longBreak, modifier = Modifier.size(18.dp))
            Text(tr("今日日程", "Today's Calendar"), color = c.fg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
          }
          Surface(onClick = onRefreshCalendar, shape = RoundedCornerShape(12.dp), color = c.surface2) {
            Text(tr("刷新日程", "Refresh"), color = c.fg, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
          }
        }

        if (!calendarGranted) {
          Text(tr("在「我的 → 偏好设置 → 系统日历」授权后即可显示手机日历日程", "Grant calendar access in Me → Settings → System Calendar to view today's events."), color = c.muted, fontSize = 12.sp)
        } else if (todayCalendarEvents.isEmpty()) {
          Text(tr("今天系统日历暂无日程", "No calendar events today"), color = c.muted, fontSize = 13.sp)
        } else {
          todayCalendarEvents.forEachIndexed { idx, ev ->
            if (idx > 0) HorizontalDivider(color = c.line)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(ev.title, color = c.fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
              val timeRange = if (ev.allDay) tr("全天", "All day") else "${timeFmt.format(Date(ev.startMs))}–${timeFmt.format(Date(ev.endMs))}"
              Text(timeRange, color = c.muted, fontSize = 12.sp, style = TextStyle(fontFeatureSettings = "tnum"))
            }
          }
        }

        Surface(onClick = onOpenSystemCalendar, shape = RoundedCornerShape(12.dp), color = c.surface2) {
          Text(tr("打开系统日历", "Open System Calendar"), color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
        }
      }
    }
  }

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(22.dp),
    color = c.surface,
    border = BorderStroke(1.dp, c.line),
  ) {
    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(tr("今日作息", "Daily Routine"), color = c.fg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(dateHeader, color = c.muted, fontSize = 12.sp)
      }

      routines.forEachIndexed { idx, r ->
        if (idx > 0) HorizontalDivider(color = c.line)
        val dayText = when {
          r.days.size >= 7 -> tr("每天", "Every day")
          r.days.sorted() == listOf(1, 2, 3, 4, 5) -> tr("工作日", "Weekdays")
          r.days.sorted() == listOf(0, 6) -> tr("周末", "Weekends")
          else -> r.days.sorted().joinToString(" ") { if (isEn) WEEK_EN[it] else "周${WEEK_ZH[it]}" }
        }
        Row(
          modifier = Modifier.fillMaxWidth().clickable { editingRoutine = r }.padding(vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(r.time, color = if (r.enabled) c.fg else c.faint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, style = TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.width(48.dp))
          Box(Modifier.size(8.dp).clip(CircleShape).background(if (r.enabled) c.longBreak else c.line2))
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(defaultRoutineDisplayName(r.name), color = if (r.enabled) c.fg else c.faint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
              if (r.kind != RoutineKind.NORMAL) {
                Box(
                  modifier = Modifier.clip(CircleShape).background(if (r.kind == RoutineKind.FOCUS) c.accentSoft else c.sportSoft).padding(horizontal = 7.dp, vertical = 1.dp),
                ) {
                  Text(r.kind.displayLabel(), color = if (r.kind == RoutineKind.FOCUS) c.accent else c.sport, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
              }
            }
            Text("$dayText · ${if (r.enabled) tr("已开启", "On") else tr("已关闭", "Off")}", color = c.faint, fontSize = 12.sp)
          }
          if (r.enabled && r.kind != RoutineKind.NORMAL) {
            Surface(onClick = { onStartFromRoutine(r) }, shape = CircleShape, color = if (r.kind == RoutineKind.FOCUS) c.accentSoft else c.sportSoft) {
              Icon(Icons.Rounded.PlayArrow, null, tint = if (r.kind == RoutineKind.FOCUS) c.accent else c.sport, modifier = Modifier.padding(6.dp).size(16.dp))
            }
          }
          Switch(
            checked = r.enabled,
            onCheckedChange = { onToggleRoutine(r.id, it) },
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.longBreak),
          )
        }
      }

      OutlinedButton(onClick = { creatingNew = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, c.line2)) {
        Icon(Icons.Rounded.Add, null, tint = c.fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(tr("添加作息项", "Add Routine Item"), color = c.fg, fontWeight = FontWeight.SemiBold)
      }
    }
  }

  if (creatingNew || editingRoutine != null) {
    val target = editingRoutine
    var name by remember(target?.id) { mutableStateOf(target?.name ?: "") }
    var time by remember(target?.id) { mutableStateOf(target?.time ?: "08:00") }
    var kind by remember(target?.id) { mutableStateOf(target?.kind ?: RoutineKind.NORMAL) }
    var days by remember(target?.id) { mutableStateOf((target?.days ?: listOf(0, 1, 2, 3, 4, 5, 6)).toSet()) }
    val dayChips = if (isEn) WEEK_EN_SHORT else WEEK_ZH

    AlertDialog(
      onDismissRequest = { creatingNew = false; editingRoutine = null },
      containerColor = c.surface,
      titleContentColor = c.fg,
      title = { Text(if (target == null) tr("添加作息项", "Add Routine") else tr("编辑作息项", "Edit Routine"), fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedTextField(value = name, onValueChange = { name = it.take(30) }, label = { Text(tr("名称（如：晨读）", "Name (e.g. Reading)")) }, singleLine = true)
          OutlinedTextField(value = time, onValueChange = { time = it.take(5) }, label = { Text(tr("时间（HH:mm，如 08:30）", "Time (HH:mm, e.g. 08:30)")) }, singleLine = true)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoutineKind.entries.forEach { k ->
              Surface(onClick = { kind = k }, shape = CircleShape, color = if (kind == k) c.accentSoft else c.surface2) {
                Text(k.displayLabel(), color = if (kind == k) c.accent else c.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
              }
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            dayChips.forEachIndexed { idx, lbl ->
              val sel = idx in days
              Surface(
                onClick = { days = if (sel && days.size > 1) days - idx else days + idx },
                shape = CircleShape,
                color = if (sel) c.longBreak else c.surface2,
                modifier = Modifier.size(32.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text(lbl, color = if (sel) Color.White else c.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val cleanTime = if (time.matches(Regex("\\d{2}:\\d{2}"))) time else "08:00"
            onSaveRoutine(target?.id, name, cleanTime, kind, days.sorted())
            creatingNew = false
            editingRoutine = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = c.longBreak, contentColor = Color.White),
        ) { Text(tr("保存", "Save")) }
      },
      dismissButton = {
        Row {
          if (target != null) {
            TextButton(onClick = { onDeleteRoutine(target.id); editingRoutine = null }) { Text(tr("删除", "Delete"), color = c.danger) }
          }
          TextButton(onClick = { creatingNew = false; editingRoutine = null }) { Text(tr("取消", "Cancel"), color = c.muted) }
        }
      },
    )
  }
}
