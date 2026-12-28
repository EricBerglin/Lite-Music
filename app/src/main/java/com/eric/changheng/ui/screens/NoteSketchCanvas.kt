package com.eric.changheng.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Create
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eric.changheng.ui.i18n.tr
import com.eric.changheng.ui.theme.LocalChanghengColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class SketchBrush {
  PEN,
  PENCIL,
  HIGHLIGHTER,
  ERASER,
}

data class SketchStroke(
  val points: List<Offset>,
  val color: Color,
  val widthPx: Float,
  val alpha: Float,
  val isEraser: Boolean = false,
)

/**
 * Pure geometric smart-shape snap ("一笔成形"):
 * Detects straight lines, closed circles/ellipses, or axis-aligned rectangles
 * when the user finishes a stroke with smart-shape assist enabled.
 */
object SketchShapeRecognizer {
  fun maybeSnap(points: List<Offset>): List<Offset> {
    if (points.size < 6) return points
    val first = points.first()
    val last = points.last()

    var pathLen = 0f
    var minX = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE
    var minY = Float.MAX_VALUE
    var maxY = -Float.MAX_VALUE
    for (i in points.indices) {
      val p = points[i]
      if (p.x < minX) minX = p.x
      if (p.x > maxX) maxX = p.x
      if (p.y < minY) minY = p.y
      if (p.y > maxY) maxY = p.y
      if (i > 0) pathLen += hypot(p.x - points[i - 1].x, p.y - points[i - 1].y)
    }
    if (pathLen < 60f) return points

    val directDist = hypot(last.x - first.x, last.y - first.y)
    // 1. Straight line check: path length closely matches endpoint distance
    if (directDist > 40f && pathLen / directDist < 1.12f) {
      return listOf(first, last)
    }

    val boxW = (maxX - minX).coerceAtLeast(1f)
    val boxH = (maxY - minY).coerceAtLeast(1f)
    val diag = hypot(boxW, boxH)
    val closed = directDist < diag * 0.28f

    if (closed && boxW > 45f && boxH > 45f) {
      val cx = (minX + maxX) / 2f
      val cy = (minY + maxY) / 2f
      val rx = boxW / 2f
      val ry = boxH / 2f

      // Measure normalized distance to ellipse vs bounding rectangle
      var ellipseErr = 0f
      var rectErr = 0f
      for (p in points) {
        val nx = (p.x - cx) / rx
        val ny = (p.y - cy) / ry
        ellipseErr += abs(hypot(nx, ny) - 1f)

        val dEdge = min(min(abs(p.x - minX), abs(p.x - maxX)), min(abs(p.y - minY), abs(p.y - maxY)))
        rectErr += dEdge / min(rx, ry).coerceAtLeast(1f)
      }
      val avgEllipseErr = ellipseErr / points.size
      val avgRectErr = rectErr / points.size

      if (avgEllipseErr < 0.20f && avgEllipseErr <= avgRectErr) {
        // Snap to clean 48-point ellipse (or circle if aspect is close to 1)
        val useCircle = abs(rx - ry) / max(rx, ry) < 0.22f
        val rFinalX = if (useCircle) (rx + ry) / 2f else rx
        val rFinalY = if (useCircle) (rx + ry) / 2f else ry
        return (0..48).map { i ->
          val a = (i.toDouble() / 48.0) * 2.0 * PI
          Offset(cx + (rFinalX * cos(a)).toFloat(), cy + (rFinalY * sin(a)).toFloat())
        }
      }
      if (avgRectErr < 0.22f) {
        // Snap to clean rectangle
        return listOf(
          Offset(minX, minY),
          Offset(maxX, minY),
          Offset(maxX, maxY),
          Offset(minX, maxY),
          Offset(minX, minY),
        )
      }
    }
    return points
  }
}

private val SKETCH_PALETTE = listOf(
  Color(0xFFEDEAE2), // Warm White
  Color(0xFF1C2421), // Deep Ink
  Color(0xFF2E8B74), // Imperial Jade
  Color(0xFFD8A15D), // Cinnabar Gold
  Color(0xFFE05A4F), // Coral Red
  Color(0xFF5B93E6), // Sky Blue
  Color(0xFF9C7CE8), // Violet
  Color(0xFFF2C94C), // Highlighter Yellow
)

@Composable
fun NoteSketchDialog(
  onDismiss: () -> Unit,
  onSaveBitmap: (Bitmap) -> Unit,
) {
  val c = LocalChanghengColors.current
  val canvasBg = if (c.isDark) Color(0xFF111816) else Color(0xFFFAF6EE)

  val strokes = remember { mutableStateListOf<SketchStroke>() }
  val redoStack = remember { mutableStateListOf<SketchStroke>() }
  var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }

  var brush by remember { mutableStateOf(SketchBrush.PEN) }
  var selectedColor by remember { mutableStateOf(if (c.isDark) Color(0xFFEDEAE2) else Color(0xFF1C2421)) }
  var strokeSizeIdx by remember { mutableIntStateOf(1) } // 0=thin, 1=med, 2=thick
  var smartShape by remember { mutableStateOf(true) }
  var canvasSize by remember { mutableStateOf(IntSize(1080, 1200)) }
  var strokeSeq by remember { mutableIntStateOf(0) }

  val baseWidths = listOf(5f, 10f, 18f)
  val currentWidth = when (brush) {
    SketchBrush.PEN -> baseWidths[strokeSizeIdx]
    SketchBrush.PENCIL -> baseWidths[strokeSizeIdx] * 0.72f
    SketchBrush.HIGHLIGHTER -> baseWidths[strokeSizeIdx] * 2.8f
    SketchBrush.ERASER -> baseWidths[strokeSizeIdx] * 3.2f
  }
  val currentAlpha = when (brush) {
    SketchBrush.PEN -> 1f
    SketchBrush.PENCIL -> 0.72f
    SketchBrush.HIGHLIGHTER -> 0.34f
    SketchBrush.ERASER -> 1f
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = false),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .background(c.bg)
        .statusBarsPadding()
        .navigationBarsPadding(),
    ) {
      // Top toolbar
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onDismiss) {
          Icon(Icons.Rounded.Close, contentDescription = tr("取消", "Cancel"), tint = c.fg)
        }
        Text(
          text = tr("涂鸦画板", "Sketch Canvas"),
          color = c.fg,
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = {
              if (strokes.isNotEmpty()) {
                redoStack.add(strokes.removeAt(strokes.lastIndex))
              }
            },
            enabled = strokes.isNotEmpty(),
          ) {
            Icon(Icons.AutoMirrored.Rounded.Undo, tr("撤销", "Undo"), tint = if (strokes.isNotEmpty()) c.fg else c.faint)
          }
          IconButton(
            onClick = {
              if (redoStack.isNotEmpty()) {
                strokes.add(redoStack.removeAt(redoStack.lastIndex))
              }
            },
            enabled = redoStack.isNotEmpty(),
          ) {
            Icon(Icons.AutoMirrored.Rounded.Redo, tr("重做", "Redo"), tint = if (redoStack.isNotEmpty()) c.fg else c.faint)
          }
          IconButton(
            onClick = {
              strokes.clear()
              redoStack.clear()
            },
            enabled = strokes.isNotEmpty(),
          ) {
            Icon(Icons.Rounded.DeleteSweep, tr("清空", "Clear"), tint = if (strokes.isNotEmpty()) c.danger else c.faint)
          }
          Surface(
            onClick = {
              if (strokes.isEmpty()) {
                onDismiss()
                return@Surface
              }
              val bmp = renderSketchToBitmap(
                width = canvasSize.width.coerceIn(480, 1440),
                height = canvasSize.height.coerceIn(480, 1800),
                bgColor = canvasBg,
                strokes = strokes.toList(),
              )
              onSaveBitmap(bmp)
            },
            shape = CircleShape,
            color = c.accent,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
              Text(tr("插入", "Insert"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }

      // Drawing area
      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .padding(horizontal = 14.dp)
          .clip(RoundedCornerShape(22.dp))
          .background(canvasBg)
          .border(1.dp, c.line, RoundedCornerShape(22.dp))
          .onSizeChanged { if (it.width > 100 && it.height > 100) canvasSize = it }
          .pointerInput(brush, selectedColor, currentWidth, currentAlpha, smartShape) {
            detectDragGestures(
              onDragStart = { start ->
                activePoints = listOf(start)
                strokeSeq++
              },
              onDrag = { change, _ ->
                change.consume()
                activePoints = activePoints + change.position
              },
              onDragEnd = {
                if (activePoints.size >= 2) {
                  val finalPts = if (smartShape && brush != SketchBrush.ERASER) {
                    SketchShapeRecognizer.maybeSnap(activePoints)
                  } else activePoints
                  strokes.add(
                    SketchStroke(
                      points = finalPts,
                      color = if (brush == SketchBrush.ERASER) canvasBg else selectedColor,
                      widthPx = currentWidth,
                      alpha = currentAlpha,
                      isEraser = brush == SketchBrush.ERASER,
                    )
                  )
                  redoStack.clear()
                }
                activePoints = emptyList()
              },
              onDragCancel = { activePoints = emptyList() },
            )
          },
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          // Subtle dot guide grid
          val step = 28.dp.toPx()
          val dotColor = c.line.copy(alpha = 0.55f)
          var y = step
          while (y < size.height) {
            var x = step
            while (x < size.width) {
              drawCircle(dotColor, radius = 1.2.dp.toPx(), center = Offset(x, y))
              x += step
            }
            y += step
          }

          fun drawStroke(s: SketchStroke) {
            if (s.points.size < 2) return
            val path = Path().apply {
              moveTo(s.points[0].x, s.points[0].y)
              for (i in 1 until s.points.size) {
                val prev = s.points[i - 1]
                val cur = s.points[i]
                quadraticTo(prev.x, prev.y, (prev.x + cur.x) / 2f, (prev.y + cur.y) / 2f)
              }
              lineTo(s.points.last().x, s.points.last().y)
            }
            drawPath(
              path = path,
              color = s.color.copy(alpha = s.alpha),
              style = Stroke(width = s.widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
          }

          strokes.forEach { drawStroke(it) }
          if (activePoints.size >= 2) {
            drawStroke(
              SketchStroke(
                points = activePoints,
                color = if (brush == SketchBrush.ERASER) canvasBg else selectedColor,
                widthPx = currentWidth,
                alpha = currentAlpha,
                isEraser = brush == SketchBrush.ERASER,
              )
            )
          }
        }

        if (strokes.isEmpty() && activePoints.isEmpty()) {
          Text(
            text = tr("自由手绘涂鸦 · 开启「一笔成形」可自动修正直线、圆与方框", "Draw freely · Smart Shape snaps lines, circles & boxes"),
            color = c.faint,
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.Center).padding(24.dp),
          )
        }
      }

      // Bottom brush & color dock
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .padding(14.dp),
        shape = RoundedCornerShape(22.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.line),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          // Brushes + Smart Shape
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              listOf(
                Triple(SketchBrush.PEN, tr("钢笔", "Pen"), Icons.Rounded.Create),
                Triple(SketchBrush.PENCIL, tr("铅笔", "Pencil"), Icons.Rounded.Edit),
                Triple(SketchBrush.HIGHLIGHTER, tr("荧光", "Glow"), Icons.Rounded.Brush),
                Triple(SketchBrush.ERASER, tr("橡皮", "Erase"), Icons.Rounded.DeleteSweep),
              ).forEach { (b, lbl, ico) ->
                val on = brush == b
                Surface(
                  onClick = { brush = b },
                  shape = CircleShape,
                  color = if (on) c.accentSoft else c.surface2,
                  border = BorderStroke(1.dp, if (on) c.accent else c.line),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Icon(ico, null, tint = if (on) c.accent else c.muted, modifier = Modifier.size(14.dp))
                    Text(lbl, color = if (on) c.accent else c.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                  }
                }
              }
            }

            // Smart shape toggle
            Surface(
              onClick = { smartShape = !smartShape },
              shape = CircleShape,
              color = if (smartShape) c.sportSoft else c.surface2,
              border = BorderStroke(1.dp, if (smartShape) c.sport else c.line),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Icon(Icons.Rounded.AutoFixHigh, null, tint = if (smartShape) c.sport else c.muted, modifier = Modifier.size(13.dp))
                Text(tr("一笔成形", "Snap"), color = if (smartShape) c.sport else c.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
              }
            }
          }

          // Colors + 3 Stroke Thickness Dots
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
              SKETCH_PALETTE.forEach { col ->
                val sel = selectedColor == col && brush != SketchBrush.ERASER
                Box(
                  modifier = Modifier
                    .size(if (sel) 26.dp else 22.dp)
                    .clip(CircleShape)
                    .background(col)
                    .border(
                      width = if (sel) 2.5.dp else 1.dp,
                      color = if (sel) c.accent else c.line2,
                      shape = CircleShape,
                    )
                    .clickable {
                      selectedColor = col
                      if (brush == SketchBrush.ERASER) brush = SketchBrush.PEN
                    },
                )
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
              listOf(6.dp, 10.dp, 14.dp).forEachIndexed { idx, sz ->
                val sel = strokeSizeIdx == idx
                Box(
                  modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(if (sel) c.accentSoft else c.surface2)
                    .clickable { strokeSizeIdx = idx },
                  contentAlignment = Alignment.Center,
                ) {
                  Box(Modifier.size(sz).clip(CircleShape).background(if (sel) c.accent else c.muted))
                }
              }
            }
          }
        }
      }
    }
  }
}

private fun renderSketchToBitmap(
  width: Int,
  height: Int,
  bgColor: Color,
  strokes: List<SketchStroke>,
): Bitmap {
  val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
  val canvas = AndroidCanvas(bmp)
  canvas.drawColor(bgColor.toArgb())

  val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
    style = AndroidPaint.Style.STROKE
    strokeCap = AndroidPaint.Cap.ROUND
    strokeJoin = AndroidPaint.Join.ROUND
  }
  strokes.forEach { s ->
    if (s.points.size < 2) return@forEach
    paint.color = s.color.copy(alpha = s.alpha).toArgb()
    paint.strokeWidth = s.widthPx
    val path = AndroidPath().apply {
      moveTo(s.points[0].x, s.points[0].y)
      for (i in 1 until s.points.size) {
        val prev = s.points[i - 1]
        val cur = s.points[i]
        quadTo(prev.x, prev.y, (prev.x + cur.x) / 2f, (prev.y + cur.y) / 2f)
      }
      lineTo(s.points.last().x, s.points.last().y)
    }
    canvas.drawPath(path, paint)
  }
  return bmp
}
