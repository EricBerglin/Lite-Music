package com.eric.changheng.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eric.changheng.data.DeepSeekAction
import com.eric.changheng.data.DeepSeekChatTurn
import com.eric.changheng.data.DeepSeekClient
import com.eric.changheng.data.DeepSeekResponse
import com.eric.changheng.ui.i18n.LocalIsEnglish
import com.eric.changheng.ui.i18n.tr
import com.eric.changheng.ui.motion.pressableScale
import com.eric.changheng.ui.theme.LocalChanghengColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val XiaomiAmber = Color(0xFFFF9F0A)
val XiaomiAmberDark = Color(0xFFFFB020)

/**
 * Custom-drawn colorful HyperAI gradient 4-point sparkle icon (matching Screenshots 1, 2, 3).
 */
@Composable
fun HyperAiSparkleIcon(
  size: Dp = 22.dp,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier.size(size)) {
    val w = this.size.width
    val h = this.size.height

    val mainBrush = Brush.linearGradient(
      colors = listOf(Color(0xFFFFA552), Color(0xFFFF6E7F), Color(0xFFA77BFF), Color(0xFF5FA8FF)),
      start = Offset(0f, 0f),
      end = Offset(w, h),
    )

    // Large 4-point star (slightly right-up)
    val cx = w * 0.56f
    val cy = h * 0.44f
    val rOut = w * 0.38f
    val rIn = w * 0.11f
    val mainStar = Path().apply {
      moveTo(cx, cy - rOut)
      quadraticTo(cx + rIn * 0.4f, cy - rIn * 0.4f, cx + rOut, cy)
      quadraticTo(cx + rIn * 0.4f, cy + rIn * 0.4f, cx, cy + rOut)
      quadraticTo(cx - rIn * 0.4f, cy + rIn * 0.4f, cx - rOut, cy)
      quadraticTo(cx - rIn * 0.4f, cy - rIn * 0.4f, cx, cy - rOut)
      close()
    }
    drawPath(mainStar, brush = mainBrush)

    // Small companion star (bottom-left)
    val sx = w * 0.24f
    val sy = h * 0.74f
    val srOut = w * 0.17f
    val srIn = w * 0.05f
    val smallStar = Path().apply {
      moveTo(sx, sy - srOut)
      quadraticTo(sx + srIn * 0.4f, sy - srIn * 0.4f, sx + srOut, sy)
      quadraticTo(sx + srIn * 0.4f, sy + srIn * 0.4f, sx, sy + srOut)
      quadraticTo(sx - srIn * 0.4f, sy + srIn * 0.4f, sx - srOut, sy)
      quadraticTo(sx - srIn * 0.4f, sy - srIn * 0.4f, sx, sy - srOut)
      close()
    }
    drawPath(smallStar, brush = mainBrush)
  }
}

@Composable
fun DeepSeekSettingsDialog(
  initialApiKey: String,
  initialBaseUrl: String,
  initialModel: String,
  onTestConnection: suspend (baseUrl: String, apiKey: String, model: String) -> Result<DeepSeekResponse>,
  onSave: (apiKey: String, baseUrl: String, model: String) -> Unit,
  onDismiss: () -> Unit,
) {
  val c = LocalChanghengColors.current
  val isEn = LocalIsEnglish.current
  val scope = rememberCoroutineScope()
  val accent = if (c.isDark) XiaomiAmberDark else XiaomiAmber

  var apiKey by remember { mutableStateOf(initialApiKey) }
  var showKey by remember { mutableStateOf(false) }
  var baseUrl by remember { mutableStateOf(initialBaseUrl.ifBlank { DeepSeekClient.DEFAULT_BASE_URL }) }
  var model by remember { mutableStateOf(initialModel.ifBlank { DeepSeekClient.DEFAULT_MODEL }) }
  var testing by remember { mutableStateOf(false) }
  var testStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = c.surface,
    titleContentColor = c.fg,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HyperAiSparkleIcon(size = 20.dp)
        Text(tr("DeepSeek API 配置", "DeepSeek API Setup"), fontWeight = FontWeight.Bold, fontSize = 17.sp)
      }
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = tr(
            "API Key 仅保存在本机私密存储，不随 JSON 备份导出。可前往 platform.deepseek.com 创建密钥。",
            "Your API key is stored locally only and excluded from JSON backups. Create one at platform.deepseek.com.",
          ),
          color = c.muted,
          fontSize = 12.sp,
          lineHeight = 17.sp,
        )

        OutlinedTextField(
          value = apiKey,
          onValueChange = { apiKey = it.trim(); testStatus = null },
          label = { Text("DeepSeek API Key") },
          placeholder = { Text("sk-...", color = c.faint) },
          singleLine = true,
          visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
          trailingIcon = {
            IconButton(onClick = { showKey = !showKey }) {
              Icon(
                if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = null,
                tint = c.muted,
                modifier = Modifier.size(18.dp),
              )
            }
          },
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(tr("默认模型", "Model"), color = c.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
              DeepSeekClient.DEFAULT_MODEL to tr("V3 极速写作", "V3 Chat"),
              DeepSeekClient.REASONER_MODEL to tr("R1 深度思考", "R1 Reasoner"),
            ).forEach { (id, desc) ->
              val selected = model == id
              Surface(
                onClick = { model = id; testStatus = null },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                color = if (selected) accent.copy(alpha = 0.16f) else c.surface2,
                border = BorderStroke(1.dp, if (selected) accent else c.line),
              ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                  Text(id, color = if (selected) accent else c.fg, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                  Text(desc, color = c.muted, fontSize = 10.sp)
                }
              }
            }
          }
        }

        OutlinedTextField(
          value = baseUrl,
          onValueChange = { baseUrl = it.trim(); testStatus = null },
          label = { Text(tr("接口地址 (Base URL)", "Base URL")) },
          placeholder = { Text(DeepSeekClient.DEFAULT_BASE_URL, color = c.faint) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
        )

        OutlinedButton(
          onClick = {
            if (testing) return@OutlinedButton
            testing = true
            testStatus = null
            scope.launch {
              val res = withContext(Dispatchers.IO) {
                onTestConnection(baseUrl.ifBlank { DeepSeekClient.DEFAULT_BASE_URL }, apiKey, model)
              }
              testing = false
              testStatus = res.fold(
                onSuccess = { r ->
                  true to if (isEn) "Connected · ${r.model} · ${r.latencyMs}ms" else "连接成功 · ${r.model} · ${r.latencyMs}ms"
                },
                onFailure = { e ->
                  false to (e.message ?: if (isEn) "Connection failed" else "连接失败，请检查 Key 与网络")
                },
              )
            }
          },
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        ) {
          if (testing) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = accent)
            Spacer(Modifier.width(8.dp))
            Text(tr("正在测试连接…", "Testing connection..."), color = accent, fontSize = 13.sp)
          } else {
            Icon(Icons.Rounded.Key, null, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(tr("测试连接", "Test Connection"), color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
          }
        }

        testStatus?.let { (ok, msg) ->
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = if (ok) c.sport.copy(alpha = 0.14f) else c.danger.copy(alpha = 0.14f),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                null,
                tint = if (ok) c.sport else c.danger,
                modifier = Modifier.size(16.dp),
              )
              Text(msg, color = if (ok) c.sport else c.danger, fontSize = 12.sp)
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(apiKey.trim(), baseUrl.trim().ifBlank { DeepSeekClient.DEFAULT_BASE_URL }, model)
          onDismiss()
        },
        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF1A1408)),
        shape = RoundedCornerShape(12.dp),
      ) {
        Text(tr("保存配置", "Save"), fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(tr("取消", "Cancel"), color = c.muted)
      }
    },
  )
}

private data class AiQuickChipMeta(
  val action: DeepSeekAction,
  val icon: ImageVector,
  val tint: Color,
  val userDisplayZh: String,
  val userDisplayEn: String,
)

/**
 * Pixel-faithful HyperOS Xiaomi Notes AI Chat Bottom Sheet (Screenshot 4) powered by DeepSeek API:
 * - Empty state: "您可以这样问我" + stacked dark pill prompt cards
 * - Multi-turn conversation grounded in the current note (or standalone drafting)
 * - Bottom horizontal colored quick-action chips ("校对", "待办事项", "正式语气", "总结归纳", "润色排版", "思维导图", "中英互译")
 * - Bottom pill input bar ("[ + ]  发消息或输入指令…  [ Send ]")
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeepSeekAiAssistantDialog(
  noteTitle: String,
  noteBody: String,
  hasApiKey: Boolean,
  currentModel: String,
  inNoteEditor: Boolean,
  onToggleModel: (String) -> Unit,
  onOpenApiSettings: () -> Unit,
  onRunAction: suspend (action: DeepSeekAction, customPrompt: String) -> Result<DeepSeekResponse>,
  onRunChat: (suspend (history: List<DeepSeekChatTurn>, message: String) -> Result<DeepSeekResponse>)? = null,
  onAppendToBody: ((String) -> Unit)? = null,
  onReplaceBody: ((String) -> Unit)? = null,
  onImportChecklist: ((List<String>) -> Unit)? = null,
  onApplyMindMap: ((String) -> Unit)? = null,
  onCreateNoteFromAi: ((title: String, body: String, asMindMap: Boolean) -> Unit)? = null,
  onDismiss: () -> Unit,
) {
  val c = LocalChanghengColors.current
  val isEn = LocalIsEnglish.current
  val isDark = c.isDark
  val scope = rememberCoroutineScope()
  val clipboard = LocalClipboardManager.current
  val listState = rememberLazyListState()

  val sheetBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFFDFDFD)
  val pillCardBg = if (isDark) Color(0xFF28282B) else Color(0xFFF1F1F4)
  val inputBg = if (isDark) Color(0xFF2B2B2F) else Color(0xFFEEEEF2)
  val fg = if (isDark) Color(0xFFF4F4F6) else Color(0xFF19191C)
  val muted = if (isDark) Color(0xFF9A9AA3) else Color(0xFF707078)
  val faint = if (isDark) Color(0xFF6E6E77) else Color(0xFF9B9BA4)
  val line = if (isDark) Color(0x18FFFFFF) else Color(0x12000000)
  val accent = if (isDark) XiaomiAmberDark else XiaomiAmber

  val turns = remember { mutableStateListOf<DeepSeekChatTurn>() }
  var inputText by remember { mutableStateOf("") }
  var activeJob by remember { mutableStateOf<Job?>(null) }
  var loading by remember { mutableStateOf(false) }
  var errorMsg by remember { mutableStateOf<String?>(null) }
  var copiedIndex by remember { mutableStateOf<Int?>(null) }

  LaunchedEffect(turns.size, loading) {
    if (turns.isNotEmpty()) {
      listState.animateScrollToItem((turns.size - 1).coerceAtLeast(0))
    }
  }

  fun sendAction(action: DeepSeekAction, displayLabel: String) {
    if (!hasApiKey) {
      onOpenApiSettings()
      return
    }
    activeJob?.cancel()
    errorMsg = null
    turns.add(DeepSeekChatTurn(role = "user", content = displayLabel))
    loading = true
    activeJob = scope.launch {
      val res = withContext(Dispatchers.IO) { onRunAction(action, displayLabel) }
      loading = false
      res.onSuccess { r ->
        turns.add(
          DeepSeekChatTurn(
            role = "assistant",
            content = r.content,
            reasoning = r.reasoning,
            model = r.model,
            latencyMs = r.latencyMs,
          )
        )
      }.onFailure { err ->
        if (err !is kotlinx.coroutines.CancellationException) {
          errorMsg = err.message ?: if (isEn) "DeepSeek request failed" else "DeepSeek 请求失败"
        }
      }
    }
  }

  fun sendChatText(rawText: String) {
    val clean = rawText.trim()
    if (clean.isEmpty()) return
    if (!hasApiKey) {
      onOpenApiSettings()
      return
    }
    activeJob?.cancel()
    errorMsg = null
    val snapshotHistory = turns.toList()
    turns.add(DeepSeekChatTurn(role = "user", content = clean))
    inputText = ""
    loading = true
    activeJob = scope.launch {
      val res = withContext(Dispatchers.IO) {
        if (onRunChat != null) onRunChat(snapshotHistory, clean)
        else onRunAction(DeepSeekAction.CUSTOM, clean)
      }
      loading = false
      res.onSuccess { r ->
        turns.add(
          DeepSeekChatTurn(
            role = "assistant",
            content = r.content,
            reasoning = r.reasoning,
            model = r.model,
            latencyMs = r.latencyMs,
          )
        )
      }.onFailure { err ->
        if (err !is kotlinx.coroutines.CancellationException) {
          errorMsg = err.message ?: if (isEn) "DeepSeek request failed" else "DeepSeek 请求失败"
        }
      }
    }
  }

  val bottomQuickChips = remember {
    listOf(
      AiQuickChipMeta(DeepSeekAction.PROOFREAD, Icons.Outlined.FindInPage, Color(0xFF5FA8FF), "帮我检查这篇笔记有没有错误", "Check this note for errors"),
      AiQuickChipMeta(DeepSeekAction.EXTRACT_CHECKLIST, Icons.Outlined.CheckBox, Color(0xFFF59E42), "提取这篇笔记里的待办", "Extract to-dos from this note"),
      AiQuickChipMeta(DeepSeekAction.FORMAL, Icons.Outlined.EditNote, Color(0xFF5FA8FF), "把这篇笔记改成正式语气", "Rewrite in a formal tone"),
      AiQuickChipMeta(DeepSeekAction.SUMMARIZE, Icons.Outlined.Description, Color(0xFFFFB020), "总结归纳这篇笔记的核心内容", "Summarize the key points of this note"),
      AiQuickChipMeta(DeepSeekAction.POLISH, Icons.Rounded.AutoAwesome, Color(0xFFB388FF), "润色并优化这篇笔记的排版", "Polish and format this note"),
      AiQuickChipMeta(DeepSeekAction.GENERATE_MINDMAP, Icons.Rounded.AccountTree, Color(0xFF4FD1A0), "把这篇笔记整理成思维导图大纲", "Generate a mind map outline"),
      AiQuickChipMeta(DeepSeekAction.TRANSLATE, Icons.Outlined.Translate, Color(0xFF5EC8F2), "中英互译这篇笔记", "Translate this note"),
    )
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color(0x88000000))
        .clickable(onClick = onDismiss),
      contentAlignment = Alignment.BottomCenter,
    ) {
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .fillMaxHeight(0.90f)
          .statusBarsPadding()
          .clickable(enabled = false) {}
          .imePadding(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = sheetBg,
        border = BorderStroke(0.8.dp, line),
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(top = 10.dp, bottom = 12.dp),
        ) {
          // Top Drag Handle
          Box(
            modifier = Modifier
              .align(Alignment.CenterHorizontally)
              .width(42.dp)
              .height(4.dp)
              .clip(CircleShape)
              .background(faint.copy(alpha = 0.55f)),
          )

          // Discreet Top Right Controls (Model V3/R1 + API Settings + Close)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
              HyperAiSparkleIcon(size = 20.dp)
              Text(
                text = "DeepSeek AI",
                color = fg,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
              )
              if (!hasApiKey) {
                Surface(
                  onClick = onOpenApiSettings,
                  shape = CircleShape,
                  color = accent.copy(alpha = 0.16f),
                ) {
                  Text(
                    tr("未配置 Key", "Setup Key"),
                    color = accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              val isR1 = currentModel.contains("reasoner", ignoreCase = true)
              Surface(
                onClick = { onToggleModel(if (isR1) DeepSeekClient.DEFAULT_MODEL else DeepSeekClient.REASONER_MODEL) },
                shape = CircleShape,
                color = pillCardBg,
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(Icons.Rounded.Psychology, null, tint = accent, modifier = Modifier.size(13.dp))
                  Text(if (isR1) "R1" else "V3", color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
              }
              IconButton(onClick = onOpenApiSettings, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Settings, tr("API 设置", "API Settings"), tint = muted, modifier = Modifier.size(19.dp))
              }
              IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Close, tr("关闭", "Close"), tint = muted, modifier = Modifier.size(19.dp))
              }
            }
          }

          // Middle Area: Screenshot 4 Empty State ("您可以这样问我") OR Multi-Turn Conversation
          Box(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth(),
          ) {
            if (turns.isEmpty() && !loading && errorMsg == null) {
              Column(
                modifier = Modifier
                  .fillMaxSize()
                  .verticalScroll(rememberScrollState())
                  .padding(horizontal = 24.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                if (!hasApiKey) {
                  Surface(
                    onClick = onOpenApiSettings,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = accent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                  ) {
                    Row(
                      modifier = Modifier.padding(14.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      Icon(Icons.Rounded.Key, null, tint = accent, modifier = Modifier.size(20.dp))
                      Column {
                        Text(tr("点此先填入 DeepSeek API Key", "Tap to set your DeepSeek API Key"), color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(tr("配置一次即可随时总结、校对、润色并与当前笔记对话", "Enable summaries, proofreading, rewriting & Q&A"), color = muted, fontSize = 12.sp)
                      }
                    }
                  }
                  Spacer(Modifier.height(6.dp))
                }

                // Exact Screenshot 4 Heading: 您可以这样问我
                Text(
                  text = tr("您可以这样问我", "You can ask me"),
                  color = fg,
                  fontSize = 24.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(bottom = 6.dp),
                )

                val suggestedPrompts = remember(inNoteEditor, isEn) {
                  if (inNoteEditor) {
                    listOf(
                      Triple(DeepSeekAction.SUMMARIZE, "总结归纳这篇笔记的核心内容", "Summarize key points of this note"),
                      Triple(DeepSeekAction.PROOFREAD, "帮我检查这篇笔记有没有错误", "Check this note for errors"),
                      Triple(DeepSeekAction.EXTRACT_CHECKLIST, "提取这篇笔记里的待办", "Extract to-dos from this note"),
                      Triple(DeepSeekAction.FORMAL, "把这篇笔记改成正式语气", "Rewrite this note in a formal tone"),
                    )
                  } else {
                    listOf(
                      Triple(DeepSeekAction.CUSTOM, "帮我拟一份本周专注学习计划", "Draft a weekly study focus plan"),
                      Triple(DeepSeekAction.GENERATE_MINDMAP, "帮我整理一份英语复习思维导图", "Create an English review mind map"),
                      Triple(DeepSeekAction.EXTRACT_CHECKLIST, "把下面的想法拆解成待办清单", "Break down an idea into to-dos"),
                    )
                  }
                }

                suggestedPrompts.forEach { (act, zh, en) ->
                  val promptText = if (isEn) en else zh
                  Surface(
                    onClick = { sendAction(act, promptText) },
                    shape = RoundedCornerShape(22.dp),
                    color = pillCardBg,
                    modifier = Modifier.pressableScale(0.97f),
                  ) {
                    Text(
                      text = promptText,
                      color = fg.copy(alpha = 0.92f),
                      fontSize = 16.sp,
                      modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    )
                  }
                }
              }
            } else {
              LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                itemsIndexed(turns, key = { idx, _ -> idx }) { idx, turn ->
                  if (turn.role == "user") {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                      Surface(
                        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
                        color = accent.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                      ) {
                        Text(
                          text = turn.content,
                          color = fg,
                          fontSize = 15.sp,
                          lineHeight = 22.sp,
                          modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp),
                        )
                      }
                    }
                  } else {
                    var expandReasoning by remember(idx) { mutableStateOf(false) }
                    Surface(
                      modifier = Modifier.fillMaxWidth(),
                      shape = RoundedCornerShape(20.dp),
                      color = pillCardBg,
                      border = BorderStroke(0.8.dp, line),
                    ) {
                      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.SpaceBetween,
                          verticalAlignment = Alignment.CenterVertically,
                        ) {
                          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HyperAiSparkleIcon(size = 15.dp)
                            Text(
                              text = "${turn.model.ifBlank { currentModel }} · ${turn.latencyMs}ms",
                              color = accent,
                              fontSize = 11.sp,
                              fontWeight = FontWeight.SemiBold,
                            )
                          }
                          if (copiedIndex == idx) {
                            Text(tr("已复制", "Copied"), color = c.sport, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                          }
                        }

                        if (turn.reasoning.isNotBlank()) {
                          Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = sheetBg,
                          ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                              Row(
                                modifier = Modifier.fillMaxWidth().clickable { expandReasoning = !expandReasoning },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                              ) {
                                Text(tr("深度思考过程 (R1)", "Reasoning (R1)"), color = muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Icon(if (expandReasoning) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = faint, modifier = Modifier.size(18.dp))
                              }
                              AnimatedVisibility(visible = expandReasoning) {
                                Text(turn.reasoning, color = muted, fontSize = 12.sp, lineHeight = 18.sp)
                              }
                            }
                          }
                        }

                        Text(turn.content, color = fg, fontSize = 15.sp, lineHeight = 23.sp)
                        HorizontalDivider(color = line)

                        FlowRow(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.spacedBy(8.dp),
                          verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                          if (inNoteEditor) {
                            onAppendToBody?.let { cb ->
                              AiApplyChip(Icons.Rounded.Add, tr("追加到笔记", "Append"), accent, primary = true) {
                                cb(turn.content); onDismiss()
                              }
                            }
                            onReplaceBody?.let { cb ->
                              AiApplyChip(Icons.Rounded.SwapHoriz, tr("替换正文", "Replace"), fg) {
                                cb(turn.content); onDismiss()
                              }
                            }
                            onImportChecklist?.let { cb ->
                              val items = DeepSeekClient.parseChecklistLines(turn.content)
                              if (items.isNotEmpty()) {
                                AiApplyChip(Icons.Rounded.Checklist, tr("导入待办 (${items.size})", "Add ${items.size} To-dos"), c.sport) {
                                  cb(items); onDismiss()
                                }
                              }
                            }
                            onApplyMindMap?.let { cb ->
                              AiApplyChip(Icons.Rounded.AccountTree, tr("转为导图", "Mind Map"), accent) {
                                cb(turn.content); onDismiss()
                              }
                            }
                          } else {
                            onCreateNoteFromAi?.let { cb ->
                              val suggestedTitle = noteTitle.ifBlank {
                                turn.content.lineSequence().firstOrNull { it.isNotBlank() }?.removePrefix("#")?.trim()?.take(24)
                                  ?: if (isEn) "AI Note" else "DeepSeek 笔记"
                              }
                              AiApplyChip(Icons.Rounded.Add, tr("存为新笔记", "Save Note"), accent, primary = true) {
                                cb(suggestedTitle, turn.content, false); onDismiss()
                              }
                              AiApplyChip(Icons.Rounded.AccountTree, tr("存为思维笔记", "Mind Map"), c.sport) {
                                cb(suggestedTitle, turn.content, true); onDismiss()
                              }
                            }
                          }
                          AiApplyChip(Icons.Rounded.ContentCopy, tr("复制", "Copy"), muted) {
                            clipboard.setText(AnnotatedString(turn.content))
                            copiedIndex = idx
                          }
                        }
                      }
                    }
                  }
                }

                if (loading) {
                  item(key = "__loading__") {
                    Surface(
                      modifier = Modifier.fillMaxWidth(),
                      shape = RoundedCornerShape(18.dp),
                      color = pillCardBg,
                    ) {
                      Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                      ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.2.dp, color = accent)
                        Text(tr("DeepSeek 正在思考与归纳…", "DeepSeek is thinking..."), color = fg, fontSize = 14.sp)
                      }
                    }
                  }
                }

                errorMsg?.let { err ->
                  item(key = "__error__") {
                    Surface(
                      modifier = Modifier.fillMaxWidth(),
                      shape = RoundedCornerShape(16.dp),
                      color = c.danger.copy(alpha = 0.14f),
                    ) {
                      Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        Icon(Icons.Rounded.ErrorOutline, null, tint = c.danger, modifier = Modifier.size(18.dp))
                        Text(err, color = c.danger, fontSize = 13.sp, lineHeight = 19.sp)
                      }
                    }
                  }
                }
              }
            }
          }

          // Bottom Colored Quick-Action Chip Row (matching Screenshot 4: 校对 | 待办事项 | 正式语气 | 总结归纳 ...)
          LazyRow(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(bottomQuickChips, key = { it.action.name }) { chip ->
              Surface(
                onClick = { sendAction(chip.action, if (isEn) chip.userDisplayEn else chip.userDisplayZh) },
                shape = CircleShape,
                color = pillCardBg,
                modifier = Modifier.pressableScale(0.95f),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(chip.icon, null, tint = chip.tint, modifier = Modifier.size(16.dp))
                  Text(
                    text = if (isEn) chip.action.labelEn else chip.action.labelZh,
                    color = fg,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                  )
                }
              }
            }
          }

          // Bottom Pill Chat Input Bar (matching Screenshot 4: [ + ]  发消息或输入指令…  [ Send / Sparkle ])
          Surface(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp),
            shape = CircleShape,
            color = inputBg,
            border = BorderStroke(0.8.dp, line),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              // Left '+' resets conversation
              IconButton(
                onClick = {
                  activeJob?.cancel()
                  loading = false
                  errorMsg = null
                  turns.clear()
                },
                modifier = Modifier.size(36.dp),
              ) {
                Icon(Icons.Rounded.Add, tr("新对话", "New Chat"), tint = fg, modifier = Modifier.size(22.dp))
              }

              BasicTextField(
                value = inputText,
                onValueChange = { inputText = it.take(1000) },
                singleLine = true,
                textStyle = TextStyle(color = fg, fontSize = 15.sp),
                cursorBrush = SolidColor(accent),
                decorationBox = { inner ->
                  if (inputText.isEmpty()) {
                    Text(
                      tr("发消息或向 DeepSeek 提问…", "Message DeepSeek..."),
                      color = faint,
                      fontSize = 15.sp,
                    )
                  }
                  inner()
                },
                modifier = Modifier.weight(1f),
              )

              IconButton(
                onClick = {
                  if (inputText.isNotBlank()) sendChatText(inputText)
                  else sendAction(
                    DeepSeekAction.SUMMARIZE,
                    if (isEn) "Summarize this note" else "总结归纳这篇笔记的核心内容",
                  )
                },
                modifier = Modifier.size(38.dp).pressableScale(0.90f),
              ) {
                if (inputText.isNotBlank()) {
                  Icon(Icons.AutoMirrored.Rounded.Send, tr("发送", "Send"), tint = accent, modifier = Modifier.size(20.dp))
                } else {
                  HyperAiSparkleIcon(size = 20.dp)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AiApplyChip(
  icon: ImageVector,
  label: String,
  tint: Color,
  primary: Boolean = false,
  onClick: () -> Unit,
) {
  val c = LocalChanghengColors.current
  Surface(
    onClick = onClick,
    shape = CircleShape,
    color = if (primary) tint else c.surface,
    border = if (primary) null else BorderStroke(1.dp, c.line),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(icon, null, tint = if (primary) Color(0xFF1A1408) else tint, modifier = Modifier.size(14.dp))
      Text(
        label,
        color = if (primary) Color(0xFF1A1408) else c.fg,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}
