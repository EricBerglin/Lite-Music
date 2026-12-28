package com.eric.changheng.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eric.changheng.model.MindMapNode
import com.eric.changheng.ui.i18n.LocalIsEnglish
import com.eric.changheng.ui.i18n.tr
import com.eric.changheng.ui.theme.LocalChanghengColors
import java.util.UUID

/**
 * Pure Kotlin Mind Map tree operations & markdown-to-mindmap parser (unit-tested).
 */
object MindMapOps {
  fun newNode(text: String, isEn: Boolean = false): MindMapNode = MindMapNode(
    id = "mm-${UUID.randomUUID().toString().take(6)}",
    text = text.trim().ifEmpty { if (isEn) "New Node" else "新节点" },
  )

  fun defaultRoot(title: String, isEn: Boolean): MindMapNode = MindMapNode(
    id = "mm-root",
    text = title.trim().ifEmpty { if (isEn) "Central Topic" else "中心主题" },
    children = listOf(
      newNode(if (isEn) "Key Point 1" else "核心要点 1"),
      newNode(if (isEn) "Key Point 2" else "核心要点 2"),
    ),
  )

  fun updateText(root: MindMapNode, targetId: String, newText: String): MindMapNode {
    if (root.id == targetId) return root.copy(text = newText.trim().ifEmpty { root.text })
    return root.copy(children = root.children.map { updateText(it, targetId, newText) })
  }

  fun addChild(root: MindMapNode, parentId: String, childText: String): MindMapNode {
    if (root.id == parentId) {
      return root.copy(children = root.children + newNode(childText))
    }
    return root.copy(children = root.children.map { addChild(it, parentId, childText) })
  }

  fun addSibling(root: MindMapNode, siblingId: String, text: String): MindMapNode {
    if (root.id == siblingId) return root // root has no sibling
    val idx = root.children.indexOfFirst { it.id == siblingId }
    if (idx >= 0) {
      val mut = root.children.toMutableList()
      mut.add(idx + 1, newNode(text))
      return root.copy(children = mut)
    }
    return root.copy(children = root.children.map { addSibling(it, siblingId, text) })
  }

  fun deleteNode(root: MindMapNode, targetId: String): MindMapNode {
    if (root.id == targetId) return root // never delete root
    return root.copy(
      children = root.children
        .filterNot { it.id == targetId }
        .map { deleteNode(it, targetId) },
    )
  }

  /**
   * Parses structured headings (# / ##) and bullets (- / • / 1.) from a note body into a MindMapNode tree.
   */
  fun fromNoteBody(title: String, body: String, isEn: Boolean): MindMapNode {
    val rootTitle = title.trim().ifEmpty { if (isEn) "Mind Map" else "思维导图" }
    val lines = body.lines().map { it.trim() }.filter { it.isNotBlank() }
    if (lines.isEmpty()) return defaultRoot(rootTitle, isEn)

    val topChildren = mutableListOf<MindMapNode>()
    var currentBranchTitle: String? = null
    val currentLeaves = mutableListOf<MindMapNode>()

    fun flushBranch() {
      val bt = currentBranchTitle ?: return
      topChildren.add(MindMapNode(id = "mm-${UUID.randomUUID().toString().take(6)}", text = bt, children = currentLeaves.toList()))
      currentBranchTitle = null
      currentLeaves.clear()
    }

    for (raw in lines.take(40)) {
      val clean = raw
        .removePrefix("### ")
        .removePrefix("## ")
        .removePrefix("# ")
        .removePrefix("> ")
        .replace(Regex("^[•\\-*+]\\s+"), "")
        .replace(Regex("^\\d+\\.\\s+"), "")
        .replace("**", "")
        .replace("==", "")
        .trim()
        .take(28)
      if (clean.isEmpty()) continue

      when {
        raw.startsWith("# ") || raw.startsWith("## ") -> {
          flushBranch()
          currentBranchTitle = clean
        }
        currentBranchTitle != null -> {
          currentLeaves.add(newNode(clean))
        }
        else -> {
          topChildren.add(newNode(clean))
        }
      }
    }
    flushBranch()
    return if (topChildren.isEmpty()) defaultRoot(rootTitle, isEn)
    else MindMapNode(id = "mm-root", text = rootTitle.take(24), children = topChildren)
  }
}

private data class PositionedMindNode(
  val node: MindMapNode,
  val depth: Int,
  val branchIndex: Int,
  val rect: Rect,
  val parentCenterRight: Offset?,
)

@Composable
fun NoteMindMapSection(
  root: MindMapNode,
  noteTitle: String,
  noteBody: String,
  onUpdateRoot: (MindMapNode) -> Unit,
  onRemoveMindMap: () -> Unit,
) {
  val c = LocalChanghengColors.current
  val isEn = LocalIsEnglish.current
  var graphMode by remember { mutableStateOf(true) } // true=脑图视图, false=大纲视图
  var selectedNodeId by remember(root.id) { mutableStateOf(root.id) }
  var editTarget by remember { mutableStateOf<Pair<String, String>?>(null) } // id to initialText
  var addChildTargetId by remember { mutableStateOf<String?>(null) }

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = c.surface,
    border = BorderStroke(1.dp, c.line),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      // Header + Outline/Graph Switcher
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Rounded.AccountTree, null, tint = c.accent, modifier = Modifier.size(17.dp))
          Text(tr("思维笔记", "Mind Map"), color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          Surface(
            onClick = { graphMode = !graphMode },
            shape = CircleShape,
            color = c.accentSoft,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                if (graphMode) Icons.AutoMirrored.Rounded.FormatListBulleted else Icons.Rounded.AccountTree,
                null,
                tint = c.accent,
                modifier = Modifier.size(14.dp),
              )
              Text(
                if (graphMode) tr("大纲视图", "Outline") else tr("脑图视图", "Graph"),
                color = c.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
          if (noteBody.isNotBlank()) {
            Surface(
              onClick = { onUpdateRoot(MindMapOps.fromNoteBody(noteTitle, noteBody, isEn = isEn)) },
              shape = CircleShape,
              color = c.surface2,
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = c.sport, modifier = Modifier.size(13.dp))
                Text(tr("从正文提取", "From Text"), color = c.muted, fontSize = 11.sp)
              }
            }
          }
          IconButton(onClick = onRemoveMindMap, modifier = Modifier.size(26.dp)) {
            Icon(Icons.Rounded.DeleteOutline, tr("移除思维导图", "Remove mind map"), tint = c.faint, modifier = Modifier.size(16.dp))
          }
        }
      }

      if (graphMode) {
        InteractiveMindMapCanvas(
          root = root,
          selectedNodeId = selectedNodeId,
          onSelectNode = { selectedNodeId = it },
          onDoubleTapNode = { node -> editTarget = node.id to node.text },
        )
        // Selected node quick action bar
        val selectedNode = remember(root, selectedNodeId) { findNodeById(root, selectedNodeId) ?: root }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = selectedNode.text,
            color = c.fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Surface(
            onClick = { addChildTargetId = selectedNode.id },
            shape = CircleShape,
            color = c.accentSoft,
          ) {
            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.Add, null, tint = c.accent, modifier = Modifier.size(14.dp))
              Text(tr("子节点", "Child"), color = c.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
          }
          Surface(
            onClick = { editTarget = selectedNode.id to selectedNode.text },
            shape = CircleShape,
            color = c.surface2,
          ) {
            Icon(Icons.Rounded.Edit, tr("编辑节点", "Edit"), tint = c.muted, modifier = Modifier.padding(6.dp).size(14.dp))
          }
          if (selectedNode.id != root.id) {
            Surface(
              onClick = {
                onUpdateRoot(MindMapOps.deleteNode(root, selectedNode.id))
                selectedNodeId = root.id
              },
              shape = CircleShape,
              color = c.surface2,
            ) {
              Icon(Icons.Rounded.DeleteOutline, tr("删除节点", "Delete"), tint = c.danger, modifier = Modifier.padding(6.dp).size(14.dp))
            }
          }
        }
      } else {
        // Outline Tree View
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlineNodeRows(
            node = root,
            depth = 0,
            isRoot = true,
            onEdit = { editTarget = it.id to it.text },
            onAddChild = { addChildTargetId = it.id },
            onAddSibling = { target ->
              onUpdateRoot(MindMapOps.addSibling(root, target.id, if (isEn) "New Branch" else "新分支"))
            },
            onDelete = { target ->
              onUpdateRoot(MindMapOps.deleteNode(root, target.id))
            },
          )
        }
      }
    }
  }

  // Edit Node Text Dialog
  editTarget?.let { (nodeId, initialText) ->
    var draft by remember(nodeId) { mutableStateOf(initialText) }
    AlertDialog(
      onDismissRequest = { editTarget = null },
      containerColor = c.surface,
      titleContentColor = c.fg,
      title = { Text(tr("编辑节点内容", "Edit Node"), fontWeight = FontWeight.Bold) },
      text = {
        OutlinedTextField(
          value = draft,
          onValueChange = { draft = it.take(36) },
          singleLine = true,
          placeholder = { Text(tr("输入节点文字", "Node text")) },
        )
      },
      confirmButton = {
        Button(
          onClick = {
            if (draft.isNotBlank()) onUpdateRoot(MindMapOps.updateText(root, nodeId, draft))
            editTarget = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
        ) { Text(tr("保存", "Save")) }
      },
      dismissButton = { TextButton(onClick = { editTarget = null }) { Text(tr("取消", "Cancel"), color = c.muted) } },
    )
  }

  // Add Child Node Dialog
  addChildTargetId?.let { parentId ->
    var draft by remember(parentId) { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { addChildTargetId = null },
      containerColor = c.surface,
      titleContentColor = c.fg,
      title = { Text(tr("添加子节点", "Add Child Node"), fontWeight = FontWeight.Bold) },
      text = {
        OutlinedTextField(
          value = draft,
          onValueChange = { draft = it.take(36) },
          singleLine = true,
          placeholder = { Text(tr("输入分支内容", "Branch label")) },
        )
      },
      confirmButton = {
        Button(
          onClick = {
            if (draft.isNotBlank()) onUpdateRoot(MindMapOps.addChild(root, parentId, draft))
            addChildTargetId = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
        ) { Text(tr("添加", "Add")) }
      },
      dismissButton = { TextButton(onClick = { addChildTargetId = null }) { Text(tr("取消", "Cancel"), color = c.muted) } },
    )
  }
}

@Composable
private fun InteractiveMindMapCanvas(
  root: MindMapNode,
  selectedNodeId: String,
  onSelectNode: (String) -> Unit,
  onDoubleTapNode: (MindMapNode) -> Unit,
) {
  val c = LocalChanghengColors.current
  val measurer = rememberTextMeasurer()
  var scale by remember { mutableFloatStateOf(1f) }
  var pan by remember { mutableStateOf(Offset(24f, 40f)) }

  val branchColors = remember(c.accent, c.sport, c.water, c.longBreak) {
    listOf(c.accent, c.sport, c.water, c.longBreak, Color(0xFFE07A5F))
  }

  // Compute deterministic horizontal tree layout in canvas logical coordinates
  val laidOut = remember(root) { layoutMindMapTree(root) }

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(270.dp)
      .clip(RoundedCornerShape(16.dp))
      .background(c.surface2)
      .pointerInput(Unit) {
        detectTransformGestures { _, panDelta, zoom, _ ->
          scale = (scale * zoom).coerceIn(0.55f, 2.2f)
          pan += panDelta
        }
      }
      .pointerInput(laidOut, scale, pan) {
        detectTapGestures(
          onTap = { tap ->
            val lx = (tap.x - pan.x) / scale
            val ly = (tap.y - pan.y) / scale
            laidOut.firstOrNull { it.rect.contains(Offset(lx, ly)) }?.let { onSelectNode(it.node.id) }
          },
          onDoubleTap = { tap ->
            val lx = (tap.x - pan.x) / scale
            val ly = (tap.y - pan.y) / scale
            laidOut.firstOrNull { it.rect.contains(Offset(lx, ly)) }?.let {
              onSelectNode(it.node.id)
              onDoubleTapNode(it.node)
            }
          },
        )
      },
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      // Draw curved Bézier branches
      laidOut.forEach { item ->
        val pStart = item.parentCenterRight ?: return@forEach
        val sx = pStart.x * scale + pan.x
        val sy = pStart.y * scale + pan.y
        val ex = item.rect.left * scale + pan.x
        val ey = item.rect.center.y * scale + pan.y
        val midX = (sx + ex) / 2f
        val bCol = branchColors[item.branchIndex % branchColors.size]
        val path = Path().apply {
          moveTo(sx, sy)
          cubicTo(midX, sy, midX, ey, ex, ey)
        }
        drawPath(path, color = bCol.copy(alpha = 0.72f), style = Stroke(width = (2.4f * scale).coerceIn(1.5f, 5f)))
      }

      // Draw rounded node cards
      laidOut.forEach { item ->
        val left = item.rect.left * scale + pan.x
        val top = item.rect.top * scale + pan.y
        val w = item.rect.width * scale
        val h = item.rect.height * scale
        val isRoot = item.depth == 0
        val isSel = item.node.id == selectedNodeId
        val bCol = branchColors[item.branchIndex % branchColors.size]

        val fillCol = when {
          isRoot -> c.accent
          isSel -> bCol.copy(alpha = 0.28f)
          else -> c.surface
        }
        val borderCol = when {
          isSel -> c.longBreak
          isRoot -> c.accent
          else -> bCol.copy(alpha = 0.65f)
        }
        drawRoundRect(
          color = fillCol,
          topLeft = Offset(left, top),
          size = Size(w, h),
          cornerRadius = CornerRadius(12f * scale, 12f * scale),
        )
        drawRoundRect(
          color = borderCol,
          topLeft = Offset(left, top),
          size = Size(w, h),
          cornerRadius = CornerRadius(12f * scale, 12f * scale),
          style = Stroke(width = (if (isSel) 2.6f else 1.4f) * scale),
        )

        val fontSizeSp = (if (isRoot) 13f else 11.5f) * scale.coerceIn(0.7f, 1.4f)
        val textLayout = measurer.measure(
          text = item.node.text,
          style = TextStyle(
            color = if (isRoot) Color.White else c.fg,
            fontSize = fontSizeSp.sp,
            fontWeight = if (isRoot || isSel) FontWeight.Bold else FontWeight.Medium,
          ),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          constraints = Constraints(maxWidth = (w - 14f * scale).toInt().coerceAtLeast(24)),
        )
        drawText(
          textLayoutResult = textLayout,
          topLeft = Offset(
            x = left + (w - textLayout.size.width) / 2f,
            y = top + (h - textLayout.size.height) / 2f,
          ),
        )
      }
    }

    // Center reset button
    Surface(
      onClick = { scale = 1f; pan = Offset(24f, 40f) },
      shape = CircleShape,
      color = c.surface.copy(alpha = 0.88f),
      border = BorderStroke(1.dp, c.line),
      modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
    ) {
      Icon(Icons.Rounded.CenterFocusStrong, tr("居中视图", "Center"), tint = c.muted, modifier = Modifier.padding(6.dp).size(16.dp))
    }
  }
}

@Composable
private fun OutlineNodeRows(
  node: MindMapNode,
  depth: Int,
  isRoot: Boolean,
  onEdit: (MindMapNode) -> Unit,
  onAddChild: (MindMapNode) -> Unit,
  onAddSibling: (MindMapNode) -> Unit,
  onDelete: (MindMapNode) -> Unit,
) {
  val c = LocalChanghengColors.current
  val dotColor = when (depth % 4) {
    0 -> c.accent
    1 -> c.sport
    2 -> c.water
    else -> c.longBreak
  }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = (depth * 18).dp)
      .clip(RoundedCornerShape(12.dp))
      .background(if (isRoot) c.accentSoft else c.surface2)
      .clickable { onEdit(node) }
      .padding(horizontal = 10.dp, vertical = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Box(Modifier.size(if (isRoot) 9.dp else 7.dp).clip(CircleShape).background(dotColor))
    Text(
      text = node.text,
      color = if (isRoot) c.accent else c.fg,
      fontSize = if (isRoot) 14.sp else 13.sp,
      fontWeight = if (isRoot) FontWeight.Bold else FontWeight.Medium,
      modifier = Modifier.weight(1f),
    )
    IconButton(onClick = { onAddChild(node) }, modifier = Modifier.size(26.dp)) {
      Icon(Icons.Rounded.SubdirectoryArrowRight, tr("添加子节点", "Add child"), tint = c.accent, modifier = Modifier.size(16.dp))
    }
    if (!isRoot) {
      IconButton(onClick = { onAddSibling(node) }, modifier = Modifier.size(26.dp)) {
        Icon(Icons.Rounded.Add, tr("添加同级", "Add sibling"), tint = c.muted, modifier = Modifier.size(16.dp))
      }
      IconButton(onClick = { onDelete(node) }, modifier = Modifier.size(26.dp)) {
        Icon(Icons.Rounded.DeleteOutline, tr("删除", "Delete"), tint = c.faint, modifier = Modifier.size(15.dp))
      }
    }
  }
  node.children.forEach { child ->
    OutlineNodeRows(
      node = child,
      depth = depth + 1,
      isRoot = false,
      onEdit = onEdit,
      onAddChild = onAddChild,
      onAddSibling = onAddSibling,
      onDelete = onDelete,
    )
  }
}

private fun layoutMindMapTree(root: MindMapNode): List<PositionedMindNode> {
  val result = mutableListOf<PositionedMindNode>()
  val nodeH = 44f
  val vGap = 18f
  val hGap = 56f

  fun subtreeHeight(n: MindMapNode): Float {
    if (n.children.isEmpty()) return nodeH
    return n.children.sumOf { subtreeHeight(it).toDouble() }.toFloat() + (n.children.size - 1) * vGap
  }

  fun place(n: MindMapNode, depth: Int, branchIdx: Int, leftX: Float, topY: Float, parentRight: Offset?) {
    val subH = subtreeHeight(n)
    val nodeW = (n.text.length * 20f + 56f).coerceIn(110f, 230f)
    val cy = topY + subH / 2f
    val rect = Rect(leftX, cy - nodeH / 2f, leftX + nodeW, cy + nodeH / 2f)
    result.add(PositionedMindNode(n, depth, branchIdx, rect, parentRight))

    var curY = topY
    val childParentAnchor = Offset(rect.right, rect.center.y)
    n.children.forEachIndexed { i, child ->
      val ch = subtreeHeight(child)
      val nextBranch = if (depth == 0) i else branchIdx
      place(child, depth + 1, nextBranch, rect.right + hGap, curY, childParentAnchor)
      curY += ch + vGap
    }
  }

  place(root, 0, 0, 12f, 12f, null)
  return result
}

private fun findNodeById(node: MindMapNode, id: String): MindMapNode? {
  if (node.id == id) return node
  for (ch in node.children) {
    findNodeById(ch, id)?.let { return it }
  }
  return null
}
