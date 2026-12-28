package com.eric.changheng.sidebar

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eric.changheng.ChanghengHostActivity
import com.eric.changheng.ChanghengRuntimeContainer
import com.eric.changheng.data.ChanghengRepository
import com.eric.changheng.model.ChanghengPersistedState
import com.eric.changheng.model.NoteItem
import com.eric.changheng.model.TaskBucket
import com.eric.changheng.model.TaskItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Full-screen translucent frosted Quick Notes & Todos overlay (常恒速记侧边栏滑出页):
 * - Matches Xiaomi Notes「速记」frosted dark glass aesthetic with Android 12+ real window blur
 * - Upper section: `[+] 笔记 ^` + `[◎ 摘录]` clipboard clip pill + horizontal pinned/recent note cards
 * - Lower section: `[+] 待办` + vertical dark rounded checkbox cards
 * - Bottom bar: `已完成 N` expandable completed tasks footer
 * - Reads & writes live directly to [ChanghengRepository] so changes sync instantly with Changheng
 */
class QuickNotesOverlayActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.attributes = window.attributes.apply {
            dimAmount = 0.42f
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                blurBehindRadius = 64
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { window.setBackgroundBlurRadius(64) }
        }

        val fromLeft = intent?.getBooleanExtra(EXTRA_FROM_LEFT, true) ?: true

        setContent {
            QuickNotesOverlayScreen(
                fromLeft = fromLeft,
                onDismiss = { finishSilently() },
                onOpenFullChangheng = {
                    startActivity(
                        Intent(this, ChanghengHostActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        },
                    )
                    finishSilently()
                },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        QuickNotesSidebarService.setHandleTemporarilyVisible(this, false)
    }

    override fun onPause() {
        QuickNotesSidebarService.setHandleTemporarilyVisible(this, true)
        super.onPause()
    }

    private fun finishSilently() {
        finish()
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            overridePendingTransition(0, 0)
        }
    }

    companion object {
        const val EXTRA_FROM_LEFT = "from_left"
    }
}

private val AccentGold = Color(0xFFFFB800)
private val CardSurface = Color(0xD81D1E22)
private val CardBorder = Color(0x22FFFFFF)
private val PillSurface = Color(0x4AFFFFFF)
private val TextPrimaryLight = Color(0xFFF5F6FA)
private val TextSecondaryLight = Color(0xB8E6E8F0)
private val TextMutedLight = Color(0x88CFD3DE)

@Composable
private fun QuickNotesOverlayScreen(
    fromLeft: Boolean,
    onDismiss: () -> Unit,
    onOpenFullChangheng: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val repo = remember { ChanghengRuntimeContainer.getOrCreate(context).repository }

    var visible by remember { mutableStateOf(false) }
    var state by remember { mutableStateOf<ChanghengPersistedState?>(null) }
    var notesExpanded by remember { mutableStateOf(true) }
    var completedExpanded by remember { mutableStateOf(false) }

    // Inline quick-add Todo state
    var addingTodo by remember { mutableStateOf(false) }
    var todoDraft by remember { mutableStateOf("") }
    val todoFocusRequester = remember { FocusRequester() }

    // Quick Note Editor dialog (null = closed; empty id = new note)
    var editingNote by remember { mutableStateOf<NoteItem?>(null) }

    LaunchedEffect(Unit) {
        visible = true
        state = withContext(Dispatchers.IO) { repo.loadState() }
    }

    fun persistMutation(transform: (ChanghengPersistedState) -> ChanghengPersistedState) {
        val current = state ?: return
        val next = transform(current)
        state = next
        scope.launch(Dispatchers.IO) {
            repo.saveState(next)
        }
    }

    fun clipFromClipboard() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
        if (clipText.isBlank()) {
            Toast.makeText(context, "剪贴板为空，先复制文字后再点摘录", Toast.LENGTH_SHORT).show()
            return
        }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val firstLine = clipText.lineSequence().firstOrNull()?.trim().orEmpty()
        val title = firstLine.take(18).ifBlank { "剪贴板摘录" }
        val now = System.currentTimeMillis()
        val newNote = NoteItem(
            id = "note-${UUID.randomUUID()}",
            title = title,
            body = clipText,
            createdAt = now,
            updatedAt = now,
        )
        persistMutation { st -> st.copy(notes = listOf(newNote) + st.notes) }
        Toast.makeText(context, "已摘录到常恒笔记", Toast.LENGTH_SHORT).show()
    }

    fun submitNewTodo() {
        val title = todoDraft.trim()
        if (title.isBlank()) {
            addingTodo = false
            return
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val now = System.currentTimeMillis()
        val task = TaskItem(
            id = "task-${UUID.randomUUID()}",
            title = title,
            bucket = TaskBucket.TODAY,
            dateKey = ChanghengRepository.todayDateKey(now),
            createdAt = now,
        )
        persistMutation { st -> st.copy(tasks = listOf(task) + st.tasks) }
        todoDraft = ""
        addingTodo = false
    }

    BackHandler {
        when {
            editingNote != null -> editingNote = null
            addingTodo -> addingTodo = false
            else -> onDismiss()
        }
    }

    val allNotes = remember(state) {
        state?.notes
            .orEmpty()
            .filter { it.deletedAt == null && !it.isPrivate }
            .sortedWith(compareByDescending<NoteItem> { it.pinned }.thenByDescending { it.updatedAt })
    }
    val activeTasks = remember(state) {
        state?.tasks.orEmpty().filter { !it.completed }.sortedByDescending { it.createdAt }
    }
    val completedTasks = remember(state) {
        state?.tasks.orEmpty().filter { it.completed }.sortedByDescending { it.createdAt }
    }

    // Translucent ambient frosted backdrop (tapping empty bottom area dismisses)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xC6161421),
                        Color(0xBC1E1928),
                        Color(0xCC14141B),
                    ),
                ),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onDismiss() },
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180)) + slideInHorizontally(
                animationSpec = tween(220, easing = FastOutSlowInEasing),
                initialOffsetX = { if (fromLeft) -it / 5 else it / 5 },
            ),
            exit = fadeOut(tween(140)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { /* consume touches inside sheet */ },
            ) {
                // ── Top Section: [+] 笔记 ^        [◎ 摘录] ──
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Golden circle [+] new note button
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(AccentGold)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    editingNote = NoteItem(id = "", title = "", body = "")
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "新建笔记",
                                tint = Color.White,
                                modifier = Modifier.size(23.dp),
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { notesExpanded = !notesExpanded }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "笔记",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimaryLight,
                            )
                            Icon(
                                imageVector = if (notesExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = TextSecondaryLight,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    // Right frosted pill: [◎ 摘录]
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x523B3F4C))
                            .border(0.7.dp, Color(0x28FFFFFF), RoundedCornerShape(50))
                            .clickable { clipFromClipboard() }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RadioButtonChecked,
                            contentDescription = null,
                            tint = AccentGold,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "摘录",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimaryLight,
                        )
                    }
                }

                // ── Horizontal Note Cards Row ──
                AnimatedVisibility(
                    visible = notesExpanded,
                    enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(130)),
                ) {
                    if (allNotes.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(CardSurface)
                                .border(0.6.dp, CardBorder, RoundedCornerShape(20.dp))
                                .clickable { editingNote = NoteItem(id = "", title = "", body = "") }
                                .padding(horizontal = 18.dp, vertical = 22.dp),
                        ) {
                            Text(
                                text = "暂无常恒笔记，点击左上角「+」新建或点「摘录」快速收藏剪贴板内容",
                                fontSize = 13.5.sp,
                                color = TextMutedLight,
                            )
                        }
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(allNotes.take(24), key = { it.id }) { note ->
                                QuickNoteGlassCard(
                                    note = note,
                                    onClick = { editingNote = note },
                                    onTogglePin = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        persistMutation { st ->
                                            st.copy(
                                                notes = st.notes.map { n ->
                                                    if (n.id == note.id) n.copy(pinned = !n.pinned) else n
                                                },
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))

                // ── Middle Section Header: [+] 待办 ──
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(AccentGold)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    addingTodo = true
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "新建待办",
                                tint = Color.White,
                                modifier = Modifier.size(23.dp),
                            )
                        }
                        Text(
                            text = "待办",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimaryLight,
                        )
                    }

                    Text(
                        text = "打开常恒 ›",
                        fontSize = 12.5.sp,
                        color = TextMutedLight,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { onOpenFullChangheng() }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Inline Quick-Add Todo Input Card
                AnimatedVisibility(visible = addingTodo) {
                    LaunchedEffect(Unit) {
                        runCatching { todoFocusRequester.requestFocus() }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(CardSurface)
                            .border(1.dp, AccentGold.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (todoDraft.isEmpty()) {
                                Text("输入待办事项…", fontSize = 15.5.sp, color = TextMutedLight)
                            }
                            BasicTextField(
                                value = todoDraft,
                                onValueChange = { todoDraft = it },
                                singleLine = true,
                                textStyle = TextStyle(color = TextPrimaryLight, fontSize = 15.5.sp),
                                cursorBrush = SolidColor(AccentGold),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(todoFocusRequester),
                            )
                        }
                        Text(
                            text = "添加",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = AccentGold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { submitNewTodo() }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                // ── Vertical Todos List ──
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    if (activeTasks.isEmpty() && !addingTodo) {
                        item(key = "empty_todos") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(CardSurface)
                                    .border(0.6.dp, CardBorder, RoundedCornerShape(18.dp))
                                    .clickable { addingTodo = true }
                                    .padding(horizontal = 18.dp, vertical = 20.dp),
                            ) {
                                Text("当前没有未完成待办，点击「+」添加一条", fontSize = 14.sp, color = TextMutedLight)
                            }
                        }
                    } else {
                        items(activeTasks, key = { it.id }) { task ->
                            QuickTodoGlassCard(
                                task = task,
                                onToggle = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val today = ChanghengRepository.todayDateKey()
                                    persistMutation { st ->
                                        st.copy(
                                            tasks = st.tasks.map { t ->
                                                if (t.id == task.id) t.copy(completed = true, completedDateKey = today) else t
                                            },
                                        )
                                    }
                                },
                            )
                        }
                    }

                    if (completedExpanded && completedTasks.isNotEmpty()) {
                        items(completedTasks.take(30), key = { "done_${it.id}" }) { task ->
                            QuickTodoGlassCard(
                                task = task,
                                onToggle = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    persistMutation { st ->
                                        st.copy(
                                            tasks = st.tasks.map { t ->
                                                if (t.id == task.id) t.copy(completed = false, completedDateKey = "") else t
                                            },
                                        )
                                    }
                                },
                            )
                        }
                    }
                }

                // ── Bottom Footer: 已完成 N               ^ ──
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { completedExpanded = !completedExpanded }
                        .padding(horizontal = 22.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "已完成 ${completedTasks.size}",
                        fontSize = 14.sp,
                        color = TextMutedLight,
                    )
                    Icon(
                        imageVector = if (completedExpanded) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp,
                        contentDescription = null,
                        tint = TextSecondaryLight,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }

    // Inline Quick Note Create / Edit Dialog
    editingNote?.let { target ->
        var titleText by remember(target.id) { mutableStateOf(target.title) }
        var bodyText by remember(target.id) { mutableStateOf(target.body) }
        val isNew = target.id.isBlank()

        AlertDialog(
            onDismissRequest = { editingNote = null },
            containerColor = Color(0xFF1F2026),
            titleContentColor = TextPrimaryLight,
            textContentColor = TextPrimaryLight,
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (isNew) "速记新笔记" else "编辑常恒笔记", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    if (!isNew) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "删除",
                            tint = Color(0xFFFF6B81),
                            modifier = Modifier
                                .size(22.dp)
                                .clickable {
                                    persistMutation { st ->
                                        st.copy(
                                            notes = st.notes.map { n ->
                                                if (n.id == target.id) n.copy(deletedAt = System.currentTimeMillis()) else n
                                            },
                                        )
                                    }
                                    editingNote = null
                                },
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val tfColors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimaryLight,
                        unfocusedTextColor = TextPrimaryLight,
                        focusedBorderColor = AccentGold,
                        unfocusedBorderColor = Color(0x38FFFFFF),
                        cursorColor = AccentGold,
                    )
                    OutlinedTextField(
                        value = titleText,
                        onValueChange = { titleText = it },
                        placeholder = { Text("标题（可选）", color = TextMutedLight) },
                        singleLine = true,
                        colors = tfColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = bodyText,
                        onValueChange = { bodyText = it },
                        placeholder = { Text("写点什么…", color = TextMutedLight) },
                        minLines = 4,
                        maxLines = 8,
                        colors = tfColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { editingNote = null }) {
                    Text("取消", color = TextSecondaryLight)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val t = titleText.trim()
                        val b = bodyText.trim()
                        if (t.isNotBlank() || b.isNotBlank()) {
                            val now = System.currentTimeMillis()
                            if (isNew) {
                                val created = NoteItem(
                                    id = "note-${UUID.randomUUID()}",
                                    title = t.ifBlank { b.lineSequence().firstOrNull()?.take(16).orEmpty() },
                                    body = b,
                                    createdAt = now,
                                    updatedAt = now,
                                )
                                persistMutation { st -> st.copy(notes = listOf(created) + st.notes) }
                            } else {
                                persistMutation { st ->
                                    st.copy(
                                        notes = st.notes.map { n ->
                                            if (n.id == target.id) n.copy(title = t, body = b, updatedAt = now) else n
                                        },
                                    )
                                }
                            }
                        }
                        editingNote = null
                    },
                ) {
                    Text("保存", color = AccentGold, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
private fun QuickNoteGlassCard(
    note: NoteItem,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
) {
    val dateLabel = remember(note.updatedAt) {
        SimpleDateFormat("M月d日", Locale.CHINA).format(Date(note.updatedAt))
    }
    val displayTitle = note.title.ifBlank { note.body.lineSequence().firstOrNull()?.trim().orEmpty().ifBlank { "无标题笔记" } }
    val displayBody = note.body.trim().ifBlank {
        note.checklist.joinToString("\n") { (if (it.checked) "☑ " else "☐ ") + it.text }
    }

    Column(
        modifier = Modifier
            .width(158.dp)
            .height(178.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(CardSurface)
            .border(0.6.dp, CardBorder, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(
                text = displayTitle,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimaryLight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (displayBody.isNotBlank()) {
                Text(
                    text = displayBody,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                    color = TextSecondaryLight,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = dateLabel,
                fontSize = 12.sp,
                color = TextMutedLight,
            )
            Icon(
                imageVector = if (note.pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                contentDescription = if (note.pinned) "取消置顶" else "置顶",
                tint = if (note.pinned) AccentGold else TextMutedLight.copy(alpha = 0.65f),
                modifier = Modifier
                    .size(17.dp)
                    .clickable(onClick = onTogglePin),
            )
        }
    }
}

@Composable
private fun QuickTodoGlassCard(
    task: TaskItem,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CardSurface)
            .border(0.6.dp, CardBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(21.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(if (task.completed) AccentGold else Color.Transparent)
                .border(
                    width = 1.6.dp,
                    color = if (task.completed) AccentGold else Color(0x88CFD3DE),
                    shape = RoundedCornerShape(5.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (task.completed) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Text(
            text = task.title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            color = if (task.completed) TextMutedLight else TextPrimaryLight,
            textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
