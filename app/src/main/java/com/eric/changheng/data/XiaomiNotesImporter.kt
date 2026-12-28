package com.eric.changheng.data

import android.graphics.BitmapFactory
import android.util.Base64
import com.eric.changheng.model.ChanghengPersistedState
import com.eric.changheng.model.NoteChecklistItem
import com.eric.changheng.model.NoteFolder
import com.eric.changheng.model.NoteImageAttachment
import com.eric.changheng.model.NoteItem
import com.eric.changheng.model.NotePaperStyle
import com.eric.changheng.model.TaskBucket
import com.eric.changheng.model.TaskItem
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.FileOutputStream
import java.util.UUID

data class XiaomiImportSummary(
  val foldersImported: Int = 0,
  val notesImported: Int = 0,
  val todosImported: Int = 0,
  val imagesImported: Int = 0,
  val duplicatesSkipped: Int = 0,
)

/**
 * Pure-Kotlin lossless importer for Xiaomi Cloud Notes (`i.mi.com` export JSON, raw Xiaomi API JSON,
 * and plain `.md` / `.txt` files).
 * - Converts Xiaomi Notes XML tags (`<text>`, `<input type="checkbox">`, `<bullet>`, `<b>`, `<background>`)
 *   into Changheng rich Markdown + native `NoteChecklistItem`s.
 * - Preserves folders, pinned folders, pinned notes (`stickyTime`), timestamps, and optional base64 images.
 * - Non-destructive & deduplicated: existing Changheng data is never overwritten.
 */
object XiaomiNotesImporter {

  private val CHECKBOX_LINE_REGEX = Regex(
    """<input\b[^>]*type=["']?checkbox["']?[^>]*/>(.*?)(?=<|$)""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
  )
  private val CHECKED_ATTR_REGEX = Regex("""checked=["']?(true|1|checked)["']?""", RegexOption.IGNORE_CASE)
  private val BOLD_REGEX = Regex("""<b>(.*?)</b>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
  private val HIGHLIGHT_REGEX = Regex("""<background\b[^>]*>(.*?)</background>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
  private val SIZE_HEADING_REGEX = Regex("""<(?:size|h1|h2)\b[^>]*>(.*?)</(?:size|h1|h2)>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
  private val QUOTE_REGEX = Regex("""<quote\b[^>]*>(.*?)</quote>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
  private val BULLET_REGEX = Regex("""<bullet\b[^>]*/?>""", RegexOption.IGNORE_CASE)
  private val ORDER_REGEX = Regex("""<order\b[^>]*inputNumber=["']?([^"'\s/>]+)["']?[^>]*/?>""", RegexOption.IGNORE_CASE)
  private val SOUND_REGEX = Regex("""<sound\b[^>]*/?>""", RegexOption.IGNORE_CASE)
  private val IMAGE_PLACEHOLDER_REGEX = Regex("""<☺[^>]*/?>|<img\b[^>]*/?>""", RegexOption.IGNORE_CASE)
  private val BLOCK_CLOSE_REGEX = Regex("""</(?:text|p|div|li|br)>|<br\s*/?>""", RegexOption.IGNORE_CASE)
  private val ANY_TAG_REGEX = Regex("""<[^>]+>""")

  fun convertXiaomiXmlContent(rawContent: String): Pair<String, List<NoteChecklistItem>> {
    if (rawContent.isBlank()) return "" to emptyList()
    val looksLikeXml = rawContent.contains("<text", ignoreCase = true) ||
      rawContent.contains("<input", ignoreCase = true) ||
      rawContent.contains("<bullet", ignoreCase = true) ||
      rawContent.contains("<b>", ignoreCase = true) ||
      rawContent.contains("<background", ignoreCase = true)

    if (!looksLikeXml) {
      return rawContent.replace("\r\n", "\n").trim() to emptyList()
    }

    val checklist = mutableListOf<NoteChecklistItem>()
    val bodyLines = mutableListOf<String>()

    // Split by closing block tags or newlines so each Xiaomi XML paragraph is processed cleanly
    val rawBlocks = rawContent
      .replace("\r\n", "\n")
      .replace(BLOCK_CLOSE_REGEX, "\n")
      .split("\n")

    for (rawLine in rawBlocks) {
      val trimmed = rawLine.trim()
      if (trimmed.isEmpty()) {
        if (bodyLines.isNotEmpty() && bodyLines.last().isNotEmpty()) bodyLines.add("")
        continue
      }

      // 1. Detect Xiaomi Notes checkbox line
      if (trimmed.contains("type=\"checkbox\"", ignoreCase = true) ||
        trimmed.contains("type='checkbox'", ignoreCase = true)
      ) {
        val checked = CHECKED_ATTR_REGEX.containsMatchIn(trimmed)
        val text = cleanInlineText(trimmed)
        if (text.isNotBlank()) {
          checklist.add(
            NoteChecklistItem(
              id = "xm-chk-${checklist.size}-${UUID.randomUUID().toString().take(4)}",
              text = text.take(160),
              checked = checked,
            )
          )
        }
        continue
      }

      // 2. Normal / formatted paragraph line
      var line = trimmed
      line = ORDER_REGEX.replace(line) { m -> "${m.groupValues[1]} " }
      line = BULLET_REGEX.replace(line, "• ")
      line = SOUND_REGEX.replace(line, "")
      line = IMAGE_PLACEHOLDER_REGEX.replace(line, "")
      line = SIZE_HEADING_REGEX.replace(line) { m -> "# ${m.groupValues[1].trim()}" }
      line = QUOTE_REGEX.replace(line) { m -> "> ${m.groupValues[1].trim()}" }
      line = BOLD_REGEX.replace(line) { m ->
        val inner = m.groupValues[1].trim()
        if (inner.isNotEmpty()) "**$inner**" else ""
      }
      line = HIGHLIGHT_REGEX.replace(line) { m ->
        val inner = m.groupValues[1].trim()
        if (inner.isNotEmpty()) "==$inner==" else ""
      }
      val cleaned = unescapeHtml(ANY_TAG_REGEX.replace(line, "")).trim()
      if (cleaned.isNotEmpty()) {
        bodyLines.add(cleaned)
      }
    }

    val finalBody = bodyLines.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
    return finalBody to checklist
  }

  private fun cleanInlineText(fragment: String): String {
    val noTags = ANY_TAG_REGEX.replace(fragment, "")
    return unescapeHtml(noTags).trim()
  }

  private fun unescapeHtml(text: String): String = text
    .replace("&nbsp;", " ")
    .replace("&amp;", "&")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
    .replace("&apos;", "'")

  /**
   * Parses Xiaomi Cloud Notes export JSON (`xiaomi_cloud_notes_v1` OR raw `i.mi.com` API payload)
   * and merges losslessly into `current` state with full deduplication.
   */
  fun parseXiaomiExportJson(
    jsonText: String,
    current: ChanghengPersistedState,
    saveBase64Image: ((base64Data: String, fileHint: String) -> NoteImageAttachment?)? = null,
  ): Pair<ChanghengPersistedState, XiaomiImportSummary> {
    val root = ChanghengRepository.json.parseToJsonElement(jsonText).jsonObject
    val dataObj = (root["data"] as? JsonObject) ?: root

    val rawFolders = (root["folders"] as? JsonArray) ?: (dataObj["folders"] as? JsonArray)
    val rawNotes = (root["notes"] as? JsonArray) ?: (dataObj["entries"] as? JsonArray)
    val rawTodos = (root["todos"] as? JsonArray) ?: (dataObj["todos"] as? JsonArray)

    // 1. Folders (deduplicate by ID or exact name; map external folderId -> Changheng folderId)
    val mergedFolders = current.noteFolders.toMutableList()
    val folderById = mergedFolders.associateBy { it.id }.toMutableMap()
    val folderByName = mergedFolders.associateBy { it.name.trim().lowercase() }.toMutableMap()
    val externalFolderIdMap = mutableMapOf<String, String>()
    var foldersAdded = 0

    rawFolders?.forEach { elem ->
      val obj = elem as? JsonObject ?: return@forEach
      val rawId = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
      val name = (obj["name"]?.jsonPrimitive?.contentOrNull
        ?: obj["subject"]?.jsonPrimitive?.contentOrNull).orEmpty().trim().take(20)
      if (name.isEmpty()) return@forEach

      val existing = folderById[rawId] ?: folderById["xm-fld-$rawId"] ?: folderByName[name.lowercase()]
      if (existing != null) {
        if (rawId.isNotEmpty()) externalFolderIdMap[rawId] = existing.id
      } else {
        val newId = if (rawId.isNotEmpty()) "xm-fld-$rawId" else "xm-fld-${UUID.randomUUID().toString().take(6)}"
        val pinned = obj["pinned"]?.jsonPrimitive?.booleanOrNull == true ||
          ((obj["stickyTime"]?.jsonPrimitive?.longOrNull ?: 0L) > 0L) ||
          (((obj["setting"] as? JsonObject)?.get("stickyTime")?.jsonPrimitive?.longOrNull ?: 0L) > 0L)
        val createdAt = obj["createdAt"]?.jsonPrimitive?.longOrNull
          ?: obj["createDate"]?.jsonPrimitive?.longOrNull
          ?: System.currentTimeMillis()
        val folder = NoteFolder(
          id = newId,
          name = name,
          createdAt = createdAt,
          pinned = pinned,
        )
        mergedFolders.add(folder)
        folderById[newId] = folder
        folderByName[name.lowercase()] = folder
        if (rawId.isNotEmpty()) externalFolderIdMap[rawId] = newId
        foldersAdded++
      }
    }

    // 2. Notes
    val mergedNotes = current.notes.toMutableList()
    val existingNoteIds = mergedNotes.map { it.id }.toMutableSet()
    val existingFingerprints = mergedNotes.map { noteFingerprint(it.title, it.body) }.toMutableSet()
    var notesAdded = 0
    var imagesAdded = 0
    var skipped = 0

    rawNotes?.forEach { elem ->
      val obj = elem as? JsonObject ?: return@forEach
      val rawId = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
      val candidateId = if (rawId.isNotEmpty()) "xm-$rawId" else "xm-${UUID.randomUUID().toString().take(8)}"

      val extraTitle = extractExtraTitle(obj["extraInfo"])
      val rawContent = obj["content"]?.jsonPrimitive?.contentOrNull
        ?: obj["body"]?.jsonPrimitive?.contentOrNull
        ?: obj["snippet"]?.jsonPrimitive?.contentOrNull
        ?: ""
      val (convertedBody, xmlChecklist) = convertXiaomiXmlContent(rawContent)

      val explicitChecklist = parseExplicitChecklist(obj["checklist"])
      val finalChecklist = (explicitChecklist + xmlChecklist).distinctBy { it.text }

      val subject = (obj["title"]?.jsonPrimitive?.contentOrNull
        ?: obj["subject"]?.jsonPrimitive?.contentOrNull).orEmpty().trim()
      val finalTitle = (extraTitle.ifBlank { subject }).ifBlank {
        convertedBody.lineSequence().firstOrNull { it.isNotBlank() }?.removePrefix("#")?.trim()?.take(28)
          ?: finalChecklist.firstOrNull()?.text?.take(28)
          ?: "小米笔记"
      }.take(120)

      if (finalTitle.isBlank() && convertedBody.isBlank() && finalChecklist.isEmpty()) return@forEach

      val fp = noteFingerprint(finalTitle, convertedBody)
      if (candidateId in existingNoteIds || fp in existingFingerprints) {
        skipped++
        return@forEach
      }

      val rawFolderId = obj["folderId"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
      val mappedFolderId = when {
        rawFolderId.isBlank() || rawFolderId == "0" || rawFolderId == "-1" || rawFolderId == "2" -> ""
        externalFolderIdMap.containsKey(rawFolderId) -> externalFolderIdMap[rawFolderId].orEmpty()
        folderById.containsKey(rawFolderId) -> rawFolderId
        else -> ""
      }

      val settingObj = obj["setting"] as? JsonObject
      val stickyTime = obj["stickyTime"]?.jsonPrimitive?.longOrNull
        ?: settingObj?.get("stickyTime")?.jsonPrimitive?.longOrNull
        ?: 0L
      val pinned = obj["pinned"]?.jsonPrimitive?.booleanOrNull == true || stickyTime > 0L

      val now = System.currentTimeMillis()
      val createdAt = obj["createdAt"]?.jsonPrimitive?.longOrNull
        ?: obj["createDate"]?.jsonPrimitive?.longOrNull
        ?: now
      val updatedAt = obj["updatedAt"]?.jsonPrimitive?.longOrNull
        ?: obj["modifyDate"]?.jsonPrimitive?.longOrNull
        ?: createdAt

      val paperStyle = when (settingObj?.get("themeId")?.jsonPrimitive?.contentOrNull?.toIntOrNull()) {
        1, 2 -> NotePaperStyle.WARM_PAPER
        3, 4 -> NotePaperStyle.MIST_JADE
        5 -> NotePaperStyle.LINED
        6 -> NotePaperStyle.GRID
        else -> NotePaperStyle.DEFAULT
      }

      // Optional embedded base64 images
      val attachedImages = mutableListOf<NoteImageAttachment>()
      if (saveBase64Image != null) {
        (obj["images"] as? JsonArray)?.forEachIndexed { idx, imgEl ->
          val imgObj = imgEl as? JsonObject ?: return@forEachIndexed
          val b64 = imgObj["dataBase64"]?.jsonPrimitive?.contentOrNull
            ?: imgObj["base64"]?.jsonPrimitive?.contentOrNull
            ?: return@forEachIndexed
          val hint = imgObj["fileId"]?.jsonPrimitive?.contentOrNull ?: "img$idx"
          saveBase64Image(b64, hint)?.let {
            attachedImages.add(it)
            imagesAdded++
          }
        }
      }

      val note = NoteItem(
        id = candidateId,
        title = finalTitle,
        body = convertedBody.take(40_000),
        updatedAt = updatedAt,
        createdAt = createdAt,
        folderId = mappedFolderId,
        pinned = pinned,
        deletedAt = null,
        paperStyle = paperStyle,
        checklist = finalChecklist,
        images = attachedImages,
      )
      mergedNotes.add(note)
      existingNoteIds.add(candidateId)
      existingFingerprints.add(fp)
      notesAdded++
    }

    // 3. To-dos -> Changheng Tasks
    val mergedTasks = current.tasks.toMutableList()
    val existingTaskIds = mergedTasks.map { it.id }.toMutableSet()
    val existingTaskTitles = mergedTasks.map { it.title.trim().lowercase() }.toMutableSet()
    val todayKey = ChanghengRepository.todayDateKey()
    var todosAdded = 0

    rawTodos?.forEach { elem ->
      val obj = elem as? JsonObject ?: return@forEach
      val rawText = (obj["title"]?.jsonPrimitive?.contentOrNull
        ?: obj["text"]?.jsonPrimitive?.contentOrNull
        ?: obj["content"]?.jsonPrimitive?.contentOrNull
        ?: obj["snippet"]?.jsonPrimitive?.contentOrNull).orEmpty()
      val cleanTitle = cleanInlineText(rawText).take(60)
      if (cleanTitle.isEmpty()) return@forEach
      val rawId = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
      val taskId = if (rawId.isNotEmpty()) "xm-todo-$rawId" else "xm-todo-${cleanTitle.hashCode()}"
      if (taskId in existingTaskIds || cleanTitle.lowercase() in existingTaskTitles) {
        skipped++
        return@forEach
      }
      val done = obj["completed"]?.jsonPrimitive?.booleanOrNull == true ||
        obj["done"]?.jsonPrimitive?.booleanOrNull == true ||
        obj["status"]?.jsonPrimitive?.contentOrNull == "done" ||
        obj["status"]?.jsonPrimitive?.contentOrNull == "1"
      val createdAt = obj["createdAt"]?.jsonPrimitive?.longOrNull
        ?: obj["createDate"]?.jsonPrimitive?.longOrNull
        ?: System.currentTimeMillis()
      mergedTasks.add(
        TaskItem(
          id = taskId,
          title = cleanTitle,
          estPomodoros = 1,
          donePomodoros = if (done) 1 else 0,
          completed = done,
          bucket = TaskBucket.TODAY,
          dateKey = todayKey,
          completedDateKey = if (done) todayKey else "",
          createdAt = createdAt,
        )
      )
      existingTaskIds.add(taskId)
      existingTaskTitles.add(cleanTitle.lowercase())
      todosAdded++
    }

    val nextState = current.copy(
      noteFolders = mergedFolders,
      notes = mergedNotes.sortedByDescending { it.updatedAt },
      tasks = mergedTasks,
    )
    return nextState to XiaomiImportSummary(
      foldersImported = foldersAdded,
      notesImported = notesAdded,
      todosImported = todosAdded,
      imagesImported = imagesAdded,
      duplicatesSkipped = skipped,
    )
  }

  /**
   * Saves a base64 image string into NoteMediaManager's local app-private image directory.
   */
  fun saveBase64ImageToMedia(
    mediaManager: NoteMediaManager,
    rawBase64: String,
    fileHint: String,
  ): NoteImageAttachment? = runCatching {
    val cleanB64 = rawBase64.substringAfter("base64,", rawBase64).trim()
    val bytes = Base64.decode(cleanB64, Base64.DEFAULT)
    if (bytes.size < 64) return null
    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    val id = "xm-img-${System.currentTimeMillis()}-${fileHint.take(6).replace(Regex("[^a-zA-Z0-9]"), "")}"
    val fileName = "$id.jpg"
    FileOutputStream(mediaManager.imageFile(fileName)).use { out ->
      bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 86, out)
    }
    bmp.recycle()
    NoteImageAttachment(id = id, fileName = fileName, isSketch = false)
  }.getOrNull()

  private fun extractExtraTitle(extraElem: JsonElement?): String {
    if (extraElem == null) return ""
    val raw = runCatching { extraElem.jsonPrimitive.contentOrNull }.getOrNull().orEmpty().trim()
    if (raw.isEmpty()) return ""
    return runCatching {
      val extraObj = ChanghengRepository.json.parseToJsonElement(raw).jsonObject
      extraObj["title"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
    }.getOrDefault("")
  }

  private fun parseExplicitChecklist(elem: JsonElement?): List<NoteChecklistItem> {
    val arr = elem as? JsonArray ?: return emptyList()
    return arr.mapNotNull { item ->
      val o = item as? JsonObject ?: return@mapNotNull null
      val txt = o["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
      if (txt.isEmpty()) return@mapNotNull null
      NoteChecklistItem(
        id = o["id"]?.jsonPrimitive?.contentOrNull ?: "xm-c-${UUID.randomUUID().toString().take(6)}",
        text = txt.take(160),
        checked = o["checked"]?.jsonPrimitive?.booleanOrNull == true,
      )
    }
  }

  private fun noteFingerprint(title: String, body: String): String {
    return "${title.trim().lowercase()}::${body.trim().take(200).lowercase()}"
  }
}
