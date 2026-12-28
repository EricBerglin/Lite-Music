package com.eric.changheng.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.eric.changheng.model.MindMapNode
import com.eric.changheng.model.NoteAudioAttachment
import com.eric.changheng.model.NoteImageAttachment
import com.eric.changheng.model.NoteItem
import com.eric.changheng.model.NotePaperStyle
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Offline media manager for Changheng Notes Studio (Xiaomi Notes parity):
 * - Gallery image import & smart downscaling into app-private storage
 * - Hand-drawn sketch PNG persistence
 * - Real microphone voice note recording (.m4a AAC) with live amplitude metering & playback
 * - High-resolution Long Image rendering & FileProvider sharing ("生成长图分享")
 */
class NoteMediaManager(private val context: Context) {

  private val imagesDir: File
    get() = File(context.filesDir, "note_media/images").apply { if (!exists()) mkdirs() }

  private val audioDir: File
    get() = File(context.filesDir, "note_media/audio").apply { if (!exists()) mkdirs() }

  private val shareCacheDir: File
    get() = File(context.cacheDir, "shared_notes").apply { if (!exists()) mkdirs() }

  fun imageFile(fileName: String): File = File(imagesDir, fileName)
  fun audioFile(fileName: String): File = File(audioDir, fileName)

  // ---------- Image & Sketch Persistence ----------

  fun importImageUri(uri: Uri): Result<NoteImageAttachment> = runCatching {
    val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
      ?: error("Cannot read image")
    val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size)
      ?: error("Unsupported image format")
    val maxDim = 1600
    val scale = min(1f, maxDim.toFloat() / max(decoded.width, decoded.height).coerceAtLeast(1))
    val finalBmp = if (scale < 0.99f) {
      Bitmap.createScaledBitmap(
        decoded,
        (decoded.width * scale).roundToInt().coerceAtLeast(1),
        (decoded.height * scale).roundToInt().coerceAtLeast(1),
        true,
      ).also { if (it !== decoded) decoded.recycle() }
    } else decoded

    val id = "img-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(4)}"
    val fileName = "$id.jpg"
    FileOutputStream(imageFile(fileName)).use { out ->
      finalBmp.compress(Bitmap.CompressFormat.JPEG, 86, out)
    }
    finalBmp.recycle()
    NoteImageAttachment(id = id, fileName = fileName, isSketch = false)
  }

  fun saveSketchBitmap(bitmap: Bitmap): Result<NoteImageAttachment> = runCatching {
    val id = "sk-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(4)}"
    val fileName = "$id.png"
    FileOutputStream(imageFile(fileName)).use { out ->
      bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    }
    NoteImageAttachment(id = id, fileName = fileName, isSketch = true)
  }

  fun deleteImageFile(fileName: String) {
    runCatching { imageFile(fileName).delete() }
  }

  fun deleteAudioFile(fileName: String) {
    runCatching { audioFile(fileName).delete() }
  }

  fun loadThumbnailBitmap(fileName: String, maxSize: Int = 720): Bitmap? = runCatching {
    val f = imageFile(fileName)
    if (!f.exists()) return null
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.absolutePath, opts)
    var sample = 1
    while (opts.outWidth / sample > maxSize * 2 || opts.outHeight / sample > maxSize * 2) {
      sample *= 2
    }
    BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
  }.getOrNull()

  // ---------- Voice Memo Recorder ----------

  private var recorder: MediaRecorder? = null
  private var activeRecordFile: File? = null
  private var recordStartMs: Long = 0L

  fun startRecording(): Result<File> = runCatching {
    stopRecording(save = false)
    val id = "aud-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(4)}"
    val outFile = audioFile("$id.m4a")
    val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      MediaRecorder(context)
    } else {
      @Suppress("DEPRECATION")
      MediaRecorder()
    }
    mr.setAudioSource(MediaRecorder.AudioSource.MIC)
    mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
    mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
    mr.setAudioSamplingRate(44100)
    mr.setAudioEncodingBitRate(96000)
    mr.setOutputFile(outFile.absolutePath)
    mr.prepare()
    mr.start()
    recorder = mr
    activeRecordFile = outFile
    recordStartMs = System.currentTimeMillis()
    outFile
  }

  fun currentRecordAmplitudeNormalized(): Float {
    val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
    return (amp.toFloat() / 18000f).coerceIn(0.08f, 1f)
  }

  fun currentRecordElapsedSec(): Int {
    if (recordStartMs <= 0L) return 0
    return ((System.currentTimeMillis() - recordStartMs) / 1000L).toInt().coerceAtLeast(0)
  }

  fun stopRecording(save: Boolean): NoteAudioAttachment? {
    val mr = recorder
    val file = activeRecordFile
    val durSec = currentRecordElapsedSec().coerceAtLeast(1)
    recorder = null
    activeRecordFile = null
    recordStartMs = 0L

    if (mr != null) {
      runCatching { mr.stop() }
      runCatching { mr.reset() }
      runCatching { mr.release() }
    }
    if (!save || file == null || !file.exists() || file.length() < 256L) {
      runCatching { file?.delete() }
      return null
    }
    return NoteAudioAttachment(
      id = file.nameWithoutExtension,
      fileName = file.name,
      durationSec = durSec,
    )
  }

  // ---------- Voice Memo Player ----------

  private var player: MediaPlayer? = null
  private var playingAudioId: String? = null

  fun togglePlayAudio(
    attachment: NoteAudioAttachment,
    onCompleted: () -> Unit,
  ): Boolean {
    if (playingAudioId == attachment.id && player != null) {
      stopPlayback()
      return false
    }
    stopPlayback()
    val file = audioFile(attachment.fileName)
    if (!file.exists()) return false
    return runCatching {
      val mp = MediaPlayer().apply {
        setDataSource(file.absolutePath)
        setOnCompletionListener {
          stopPlayback()
          onCompleted()
        }
        prepare()
        start()
      }
      player = mp
      playingAudioId = attachment.id
      true
    }.getOrDefault(false)
  }

  fun playbackProgress(): Float {
    val mp = player ?: return 0f
    return runCatching {
      val dur = mp.duration.coerceAtLeast(1)
      (mp.currentPosition.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    }.getOrDefault(0f)
  }

  fun currentlyPlayingId(): String? = playingAudioId

  fun stopPlayback() {
    runCatching { player?.stop() }
    runCatching { player?.release() }
    player = null
    playingAudioId = null
  }

  // ---------- Long Image Export & Share ("生成长图分享") ----------

  fun renderAndShareLongImage(note: NoteItem, isEnglish: Boolean): Result<Unit> = runCatching {
    val bmp = renderNoteLongBitmap(note, isEnglish)
    val outFile = File(shareCacheDir, "changheng-note-${System.currentTimeMillis()}.png")
    FileOutputStream(outFile).use { out ->
      bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
    }
    bmp.recycle()

    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
      type = "image/png"
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_SUBJECT, note.title)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val chooser = Intent.createChooser(
      shareIntent,
      if (isEnglish) "Share Note Image" else "分享笔记长图",
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(chooser)
  }

  private fun renderNoteLongBitmap(note: NoteItem, isEnglish: Boolean): Bitmap {
    val width = 1080
    val padH = 72
    val contentW = width - padH * 2

    val bgColor = when (note.paperStyle) {
      NotePaperStyle.WARM_PAPER -> Color.parseColor("#F7F2E6")
      NotePaperStyle.MIST_JADE -> Color.parseColor("#EDF4F1")
      NotePaperStyle.GRID, NotePaperStyle.LINED, NotePaperStyle.DOTS -> Color.parseColor("#FAF8F3")
      NotePaperStyle.DEFAULT -> Color.parseColor("#141A18")
    }
    val isDarkPaper = note.paperStyle == NotePaperStyle.DEFAULT
    val fgColor = if (isDarkPaper) Color.parseColor("#EDEAE2") else Color.parseColor("#1D2421")
    val mutedColor = if (isDarkPaper) Color.parseColor("#8C9D97") else Color.parseColor("#65726C")
    val accentColor = if (isDarkPaper) Color.parseColor("#3AA187") else Color.parseColor("#2A7B67")
    val goldColor = if (isDarkPaper) Color.parseColor("#D8A15D") else Color.parseColor("#C58B43")
    val lineColor = if (isDarkPaper) Color.parseColor("#22322D") else Color.parseColor("#E2DAC8")

    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = fgColor
      textSize = 54f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = mutedColor
      textSize = 28f
    }
    val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = fgColor
      textSize = 36f
    }
    val checkPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = fgColor
      textSize = 34f
    }

    val titleLayout = StaticLayout.Builder.obtain(
      note.title.ifBlank { if (isEnglish) "Untitled Note" else "无标题笔记" },
      0,
      note.title.ifBlank { if (isEnglish) "Untitled Note" else "无标题笔记" }.length,
      titlePaint,
      contentW,
    ).setLineSpacing(10f, 1f).build()

    val cleanBody = note.body
      .replace(Regex("==(.+?)=="), "$1")
      .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
      .trim()

    val bodyLayout = if (cleanBody.isNotBlank()) {
      StaticLayout.Builder.obtain(cleanBody, 0, cleanBody.length, bodyPaint, contentW)
        .setLineSpacing(16f, 1f)
        .build()
    } else null

    val mindMapLines = note.mindMap?.let { flattenMindMap(it, 0) }.orEmpty()
    val mindMapText = mindMapLines.joinToString("\n")
    val mindMapLayout = if (mindMapText.isNotBlank()) {
      StaticLayout.Builder.obtain(mindMapText, 0, mindMapText.length, checkPaint, contentW - 36)
        .setLineSpacing(14f, 1f)
        .build()
    } else null

    // Load attached images scaled to fit width
    val scaledImages = note.images.mapNotNull { att ->
      val b = loadThumbnailBitmap(att.fileName, 1080) ?: return@mapNotNull null
      val targetH = ((b.height.toFloat() / b.width.coerceAtLeast(1)) * contentW).roundToInt().coerceIn(220, 1100)
      Bitmap.createScaledBitmap(b, contentW, targetH, true).also { if (it !== b) b.recycle() }
    }

    // Measure total height
    var totalH = 96 + titleLayout.height + 24 + 42 + 40
    if (bodyLayout != null) totalH += bodyLayout.height + 44
    if (note.checklist.isNotEmpty()) totalH += 44 + note.checklist.size * 58 + 32
    if (mindMapLayout != null) totalH += 56 + mindMapLayout.height + 56
    if (note.audios.isNotEmpty()) totalH += note.audios.size * 76 + 24
    scaledImages.forEach { totalH += it.height + 32 }
    totalH += 130
    val safeH = totalH.coerceIn(720, 12000)

    val outBmp = Bitmap.createBitmap(width, safeH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(outBmp)
    canvas.drawColor(bgColor)

    // Draw paper pattern
    val patternPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = lineColor
      strokeWidth = 2f
    }
    when (note.paperStyle) {
      NotePaperStyle.GRID -> {
        val step = 56f
        var x = step
        while (x < width) { canvas.drawLine(x, 0f, x, safeH.toFloat(), patternPaint); x += step }
        var y = step
        while (y < safeH) { canvas.drawLine(0f, y, width.toFloat(), y, patternPaint); y += step }
      }
      NotePaperStyle.LINED -> {
        var y = 160f
        while (y < safeH - 120) { canvas.drawLine(padH.toFloat(), y, (width - padH).toFloat(), y, patternPaint); y += 64f }
      }
      NotePaperStyle.DOTS -> {
        val step = 56f
        var y = step
        while (y < safeH) {
          var x = step
          while (x < width) { canvas.drawCircle(x, y, 2.5f, patternPaint); x += step }
          y += step
        }
      }
      else -> Unit
    }

    var cursorY = 90f
    // Top gold bar accent
    val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = goldColor }
    canvas.drawRoundRect(RectF(padH.toFloat(), cursorY - 26f, padH + 88f, cursorY - 18f), 6f, 6f, barPaint)

    canvas.save()
    canvas.translate(padH.toFloat(), cursorY)
    titleLayout.draw(canvas)
    canvas.restore()
    cursorY += titleLayout.height + 20f

    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    canvas.drawText(fmt.format(Date(note.updatedAt)), padH.toFloat(), cursorY + 24f, metaPaint)
    cursorY += 48f
    canvas.drawLine(padH.toFloat(), cursorY, (width - padH).toFloat(), cursorY, patternPaint)
    cursorY += 36f

    if (bodyLayout != null) {
      canvas.save()
      canvas.translate(padH.toFloat(), cursorY)
      bodyLayout.draw(canvas)
      canvas.restore()
      cursorY += bodyLayout.height + 44f
    }

    if (note.checklist.isNotEmpty()) {
      val headerP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        textSize = 30f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
      canvas.drawText(if (isEnglish) "CHECKLIST" else "清单事项", padH.toFloat(), cursorY + 26f, headerP)
      cursorY += 46f
      note.checklist.forEach { item ->
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = if (item.checked) accentColor else mutedColor
          style = if (item.checked) Paint.Style.FILL else Paint.Style.STROKE
          strokeWidth = 3f
        }
        canvas.drawRoundRect(RectF(padH.toFloat(), cursorY + 6f, padH + 32f, cursorY + 38f), 8f, 8f, boxPaint)
        val itemP = TextPaint(checkPaint).apply {
          color = if (item.checked) mutedColor else fgColor
          isStrikeThruText = item.checked
        }
        canvas.drawText(item.text.take(44), padH + 48f, cursorY + 34f, itemP)
        cursorY += 56f
      }
      cursorY += 24f
    }

    if (mindMapLayout != null) {
      val boxBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDarkPaper) Color.parseColor("#192421") else Color.parseColor("#EFE9DC")
      }
      val boxRect = RectF(padH.toFloat(), cursorY, (width - padH).toFloat(), cursorY + mindMapLayout.height + 76f)
      canvas.drawRoundRect(boxRect, 24f, 24f, boxBg)
      val hdr = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = goldColor
        textSize = 28f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
      canvas.drawText(if (isEnglish) "MIND MAP OUTLINE" else "思维导图大纲", padH + 24f, cursorY + 42f, hdr)
      canvas.save()
      canvas.translate(padH + 24f, cursorY + 60f)
      mindMapLayout.draw(canvas)
      canvas.restore()
      cursorY += mindMapLayout.height + 100f
    }

    if (note.audios.isNotEmpty()) {
      val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDarkPaper) Color.parseColor("#192421") else Color.parseColor("#EFE9DC")
      }
      note.audios.forEachIndexed { idx, aud ->
        canvas.drawRoundRect(RectF(padH.toFloat(), cursorY, (width - padH).toFloat(), cursorY + 60f), 18f, 18f, pillBg)
        val lbl = aud.label.ifBlank { if (isEnglish) "Voice Memo #${idx + 1}" else "语音备忘 #${idx + 1}" }
        canvas.drawText("🎙 $lbl · ${formatSec(aud.durationSec)}", padH + 22f, cursorY + 40f, metaPaint)
        cursorY += 74f
      }
      cursorY += 16f
    }

    scaledImages.forEach { bmp ->
      canvas.drawBitmap(bmp, padH.toFloat(), cursorY, null)
      cursorY += bmp.height + 32f
      bmp.recycle()
    }

    // Footer watermark
    val footY = safeH - 52f
    canvas.drawLine(padH.toFloat(), footY - 38f, (width - padH).toFloat(), footY - 38f, patternPaint)
    val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = goldColor
      textSize = 26f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    canvas.drawText(
      if (isEnglish) "✦ CHANGHENG NOTES" else "✦ 常恒笔记 · 如琢如磨",
      padH.toFloat(),
      footY,
      footPaint,
    )
    return outBmp
  }

  private fun flattenMindMap(node: MindMapNode, depth: Int): List<String> {
    val indent = "  ".repeat(depth)
    val bullet = when (depth) {
      0 -> "◆ "
      1 -> "├─ "
      else -> "• "
    }
    val out = mutableListOf("$indent$bullet${node.text}")
    node.children.forEach { out.addAll(flattenMindMap(it, depth + 1)) }
    return out
  }

  private fun formatSec(sec: Int): String = "%02d:%02d".format(sec / 60, sec % 60)
}
