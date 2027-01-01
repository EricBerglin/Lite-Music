package com.eric.changheng.data

import android.content.Context
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class DeepSeekAction(val labelZh: String, val labelEn: String) {
  PROOFREAD("校对", "Proofread"),
  EXTRACT_CHECKLIST("待办事项", "To-dos"),
  FORMAL("正式语气", "Formal"),
  SUMMARIZE("总结归纳", "Summarize"),
  POLISH("润色排版", "Polish"),
  CONTINUE("智能续写", "Continue"),
  GENERATE_MINDMAP("思维导图", "Mind Map"),
  TRANSLATE("中英互译", "Translate"),
  CUSTOM("自由提问", "Ask AI"),
}

data class DeepSeekChatTurn(
  val role: String, // "user" or "assistant"
  val content: String,
  val reasoning: String = "",
  val model: String = "",
  val latencyMs: Long = 0L,
)

data class DeepSeekResponse(
  val content: String,
  val reasoning: String = "",
  val model: String = "",
  val latencyMs: Long = 0L,
)

/**
 * Resilient OkHttp 4 DeepSeek OpenAI-compatible REST API client:
 * - Isolated OkHttp connection pool + dual-stack DNS caching + auto-eviction on Wi-Fi/5G switch
 * - Cancellable coroutine execution (cancelling UI/request immediately aborts underlying HTTP call)
 * - Exponential backoff retry on transient network/5xx/429 errors
 * - API key persisted exclusively in app-private SharedPreferences (never exported in JSON backups)
 */
class DeepSeekClient(
  context: Context,
  private val networkClients: NetworkClients = NetworkClients(context),
) {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val mikuPrefs = context.getSharedPreferences(MIKU_SHARED_PREFS_NAME, Context.MODE_PRIVATE)
  private val httpClient: OkHttpClient get() = networkClients.deepSeekClient

  fun getApiKey(): String {
    val own = prefs.getString(KEY_API_KEY, "").orEmpty().trim()
    if (own.isNotBlank()) return own
    return mikuPrefs.getString(KEY_API_KEY, "").orEmpty().trim()
  }

  fun getEffectiveBaseUrl(overrideBaseUrl: String = ""): String {
    val ownKey = prefs.getString(KEY_API_KEY, "").orEmpty().trim()
    if (ownKey.isNotBlank() && overrideBaseUrl.isNotBlank()) return overrideBaseUrl.trim()
    val mikuBase = mikuPrefs.getString(KEY_BASE_URL, "").orEmpty().trim()
    return mikuBase.ifBlank { overrideBaseUrl.trim().ifBlank { DEFAULT_BASE_URL } }
  }

  fun getEffectiveModel(overrideModel: String = ""): String {
    val ownKey = prefs.getString(KEY_API_KEY, "").orEmpty().trim()
    val raw = if (ownKey.isNotBlank() && overrideModel.isNotBlank()) {
      overrideModel.trim()
    } else {
      val custom = mikuPrefs.getString(KEY_CUSTOM_MODEL, "").orEmpty().trim()
      val baseModel = mikuPrefs.getString(KEY_MODEL, "").orEmpty().trim()
      custom.ifBlank { baseModel }.ifBlank { overrideModel.trim().ifBlank { DEFAULT_MODEL } }
    }
    return when (raw.lowercase()) {
      "deepseek-flash", "deepseek-v4-flash", "deepseek-v4.1-flash" -> DEFAULT_MODEL
      "deepseek-v4-pro" -> REASONER_MODEL
      else -> raw.ifBlank { DEFAULT_MODEL }
    }
  }

  fun saveApiKey(rawKey: String) {
    prefs.edit().putString(KEY_API_KEY, rawKey.trim()).apply()
  }

  fun hasApiKey(): Boolean = getApiKey().isNotBlank()

  suspend fun testConnection(
    baseUrl: String,
    apiKey: String,
    model: String,
    isEnglish: Boolean,
  ): Result<DeepSeekResponse> {
    val cleanKey = apiKey.trim()
    if (cleanKey.isBlank()) {
      return Result.failure(IllegalArgumentException(if (isEnglish) "Please enter your DeepSeek API key first" else "请先填写 DeepSeek API Key"))
    }
    return executeChatRequest(
      baseUrl = baseUrl,
      apiKey = cleanKey,
      model = model.ifBlank { DEFAULT_MODEL },
      systemPrompt = "You are a concise health-check assistant. Reply with OK.",
      userPrompt = "Reply with OK.",
      maxTokens = 16,
      temperature = 0.0,
      isEnglish = isEnglish,
      maxRetries = 1,
    )
  }

  suspend fun runNoteAction(
    baseUrl: String,
    model: String,
    action: DeepSeekAction,
    noteTitle: String,
    noteBody: String,
    customPrompt: String,
    isEnglish: Boolean,
  ): Result<DeepSeekResponse> {
    val apiKey = getApiKey()
    if (apiKey.isBlank()) {
      return Result.failure(IllegalStateException(if (isEnglish) "DeepSeek API key not configured yet" else "尚未配置 DeepSeek API Key"))
    }
    val (sysPrompt, usrPrompt) = buildPrompts(
      action = action,
      noteTitle = noteTitle,
      noteBody = noteBody,
      customPrompt = customPrompt,
      isEnglish = isEnglish,
    )
    return executeChatRequest(
      baseUrl = getEffectiveBaseUrl(baseUrl),
      apiKey = apiKey,
      model = getEffectiveModel(model),
      systemPrompt = sysPrompt,
      userPrompt = usrPrompt,
      maxTokens = 2048,
      temperature = if (action == DeepSeekAction.EXTRACT_CHECKLIST || action == DeepSeekAction.GENERATE_MINDMAP || action == DeepSeekAction.PROOFREAD) 0.3 else 0.7,
      isEnglish = isEnglish,
      maxRetries = 2,
    )
  }

  /**
   * Multi-turn conversational chat grounded in the currently opened note.
   */
  suspend fun runNoteChat(
    baseUrl: String,
    model: String,
    noteTitle: String,
    noteBody: String,
    history: List<DeepSeekChatTurn>,
    userMessage: String,
    isEnglish: Boolean,
  ): Result<DeepSeekResponse> {
    val apiKey = getApiKey()
    if (apiKey.isBlank()) {
      return Result.failure(IllegalStateException(if (isEnglish) "DeepSeek API key not configured yet" else "尚未配置 DeepSeek API Key"))
    }
    val langRule = if (isEnglish) "Respond in clear, natural English." else "请使用清晰、自然、简洁的中文回答。"
    val noteContext = buildString {
      if (noteTitle.isNotBlank()) append("标题 / Title: ").append(noteTitle.trim()).append("\n")
      if (noteBody.isNotBlank()) append("正文 / Content:\n").append(noteBody.trim().take(12_000))
    }.ifBlank { if (isEnglish) "(Empty note)" else "（当前笔记暂无正文）" }

    val sysPrompt = "You are DeepSeek AI integrated inside Changheng Xiaomi Notes. $langRule " +
      "Always ground your answers in the user's current note below when relevant, and support summarizing, proofreading, rewriting, extracting to-dos, and brainstorming.\n\n$noteContext"

    val messages = buildList {
      add("system" to sysPrompt)
      history.takeLast(8).forEach { turn ->
        if (turn.role == "user" || turn.role == "assistant") {
          add(turn.role to turn.content.take(4000))
        }
      }
      add("user" to userMessage.trim())
    }
    return executeMessagesRequest(
      baseUrl = getEffectiveBaseUrl(baseUrl),
      apiKey = apiKey,
      model = getEffectiveModel(model),
      messages = messages,
      maxTokens = 2048,
      temperature = 0.6,
      isEnglish = isEnglish,
      maxRetries = 2,
    )
  }

  private suspend fun executeChatRequest(
    baseUrl: String,
    apiKey: String,
    model: String,
    systemPrompt: String,
    userPrompt: String,
    maxTokens: Int,
    temperature: Double,
    isEnglish: Boolean,
    maxRetries: Int,
  ): Result<DeepSeekResponse> {
    val messages = buildList {
      if (systemPrompt.isNotBlank()) add("system" to systemPrompt)
      add("user" to userPrompt)
    }
    return executeMessagesRequest(
      baseUrl = baseUrl,
      apiKey = apiKey,
      model = model,
      messages = messages,
      maxTokens = maxTokens,
      temperature = temperature,
      isEnglish = isEnglish,
      maxRetries = maxRetries,
    )
  }

  private suspend fun executeMessagesRequest(
    baseUrl: String,
    apiKey: String,
    model: String,
    messages: List<Pair<String, String>>,
    maxTokens: Int,
    temperature: Double,
    isEnglish: Boolean,
    maxRetries: Int,
  ): Result<DeepSeekResponse> {
    val endpoint = normalizeCompletionsEndpoint(baseUrl)
    val payload = buildMessagesPayload(
      model = model,
      messages = messages,
      maxTokens = maxTokens,
      temperature = temperature,
    )
    val request = Request.Builder()
      .url(endpoint)
      .header("Authorization", "Bearer $apiKey")
      .header("Accept", "application/json")
      .post(payload.toRequestBody(JSON_MEDIA_TYPE))
      .build()

    var lastFailure: Throwable? = null
    for (attempt in 0..maxRetries) {
      if (attempt > 0) {
        val backoffMs = if (attempt == 1) 600L else 1400L
        delay(backoffMs)
      }
      val startMs = System.currentTimeMillis()
      val attemptResult = runCatching {
        val (code, bodyText) = httpClient.newCall(request).awaitString()
        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        if (code !in 200..299) {
          val retryable = code == 429 || code in 500..599
          val errMsg = extractErrorMessage(bodyText)
            ?: if (isEnglish) "HTTP $code error from DeepSeek API" else "DeepSeek API 返回错误（HTTP $code）"
          throw HttpStatusException(code, retryable, errMsg)
        }
        parseChatCompletionResponse(bodyText, fallbackModel = model, latencyMs = elapsed)
      }
      if (attemptResult.isSuccess) return attemptResult
      val err = attemptResult.exceptionOrNull()
      if (err is kotlinx.coroutines.CancellationException) throw err
      lastFailure = err
      val canRetry = when (err) {
        is HttpStatusException -> err.retryable
        is IOException -> true
        else -> false
      }
      if (!canRetry || attempt == maxRetries) break
    }
    return Result.failure(lastFailure ?: IllegalStateException("DeepSeek request failed"))
  }

  private class HttpStatusException(
    val code: Int,
    val retryable: Boolean,
    message: String,
  ) : IllegalStateException(message)

  private suspend fun Call.awaitString(): Pair<Int, String> = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { runCatching { cancel() } }
    enqueue(object : Callback {
      override fun onFailure(call: Call, e: IOException) {
        if (cont.isActive) cont.resumeWithException(e)
      }

      override fun onResponse(call: Call, response: Response) {
        response.use { res ->
          val text = runCatching { res.body?.string().orEmpty() }.getOrDefault("")
          if (cont.isActive) cont.resume(res.code to text)
        }
      }
    })
  }

  companion object {
    const val DEFAULT_BASE_URL = "https://api.deepseek.com"
    const val DEFAULT_MODEL = "deepseek-chat"
    const val REASONER_MODEL = "deepseek-reasoner"

    private const val PREFS_NAME = "changheng_ai_secrets"
    private const val MIKU_SHARED_PREFS_NAME = "bilipure_settings"
    private const val KEY_API_KEY = "deepseek_api_key"
    private const val KEY_BASE_URL = "deepseek_base_url"
    private const val KEY_MODEL = "deepseek_model"
    private const val KEY_CUSTOM_MODEL = "deepseek_custom_model"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }

    fun normalizeCompletionsEndpoint(rawBaseUrl: String): String {
      val trimmed = rawBaseUrl.trim().ifBlank { DEFAULT_BASE_URL }.trimEnd('/')
      return when {
        trimmed.endsWith("/chat/completions") -> trimmed
        trimmed.endsWith("/v1") -> "$trimmed/chat/completions"
        else -> "$trimmed/chat/completions"
      }
    }

    fun buildRequestPayload(
      model: String,
      systemPrompt: String,
      userPrompt: String,
      maxTokens: Int = 2048,
      temperature: Double = 0.7,
    ): String {
      val msgs = buildList {
        if (systemPrompt.isNotBlank()) add("system" to systemPrompt)
        add("user" to userPrompt)
      }
      return buildMessagesPayload(model, msgs, maxTokens, temperature)
    }

    fun buildMessagesPayload(
      model: String,
      messages: List<Pair<String, String>>,
      maxTokens: Int = 2048,
      temperature: Double = 0.7,
    ): String {
      val isReasoner = model.contains("reasoner", ignoreCase = true)
      val obj = buildJsonObject {
        put("model", JsonPrimitive(model))
        put("stream", JsonPrimitive(false))
        put("max_tokens", JsonPrimitive(maxTokens))
        if (!isReasoner) {
          put("temperature", JsonPrimitive(temperature))
        }
        put(
          "messages",
          buildJsonArray {
            messages.forEach { (role, content) ->
              add(
                buildJsonObject {
                  put("role", JsonPrimitive(role))
                  put("content", JsonPrimitive(content))
                }
              )
            }
          }
        )
      }
      return obj.toString()
    }

    fun parseChatCompletionResponse(
      rawJson: String,
      fallbackModel: String = DEFAULT_MODEL,
      latencyMs: Long = 0L,
    ): DeepSeekResponse {
      val root = jsonParser.parseToJsonElement(rawJson).jsonObject
      val modelName = root["model"]?.jsonPrimitive?.contentOrNull ?: fallbackModel
      val choices = root["choices"]?.jsonArray
        ?: throw IllegalStateException("Invalid API response: missing choices")
      val firstChoice = choices.firstOrNull()?.jsonObject
        ?: throw IllegalStateException("Empty API response")
      val message = firstChoice["message"]?.jsonObject
        ?: throw IllegalStateException("Missing message in API response")
      val content = message["content"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
      val reasoning = message["reasoning_content"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
      if (content.isBlank() && reasoning.isBlank()) {
        throw IllegalStateException("DeepSeek returned empty content")
      }
      return DeepSeekResponse(
        content = content.ifBlank { reasoning },
        reasoning = reasoning,
        model = modelName,
        latencyMs = latencyMs,
      )
    }

    fun extractErrorMessage(rawJson: String): String? = runCatching {
      val root = jsonParser.parseToJsonElement(rawJson).jsonObject
      val errObj = root["error"] as? JsonObject
      errObj?.get("message")?.jsonPrimitive?.contentOrNull
        ?: root["message"]?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    fun parseChecklistLines(raw: String): List<String> {
      return raw.lineSequence()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .map { line ->
          line
            .removePrefix("- [ ]")
            .removePrefix("- [x]")
            .removePrefix("- [X]")
            .removePrefix("* [ ]")
            .removePrefix("☐")
            .removePrefix("☑")
            .removePrefix("- ")
            .removePrefix("• ")
            .removePrefix("* ")
            .replace(Regex("^\\d+[.)、]\\s*"), "")
            .trim()
        }
        .filter { it.isNotBlank() && !it.startsWith("#") && it.length <= 120 }
        .distinct()
        .take(20)
        .toList()
    }

    fun buildPrompts(
      action: DeepSeekAction,
      noteTitle: String,
      noteBody: String,
      customPrompt: String,
      isEnglish: Boolean,
    ): Pair<String, String> {
      val langRule = if (isEnglish) "Respond in clear, natural English." else "请使用清晰、自然、简洁的中文回答。"
      val noteContext = buildString {
        if (noteTitle.isNotBlank()) append("标题 / Title: ").append(noteTitle.trim()).append("\n")
        if (noteBody.isNotBlank()) append("正文 / Content:\n").append(noteBody.trim().take(12_000))
      }.ifBlank { if (isEnglish) "(Empty note)" else "（当前笔记暂无正文）" }

      return when (action) {
        DeepSeekAction.PROOFREAD -> {
          "You are a careful proofreader inside Changheng Xiaomi Notes. $langRule Check the note for typos, grammar mistakes, punctuation issues, or unclear phrasing. List each issue concisely and provide a clean corrected version." to
            (if (isEnglish) "Check this note for errors and suggest corrections:\n\n$noteContext"
            else "帮我检查这篇笔记有没有错别字、语病或表述不清的地方，并给出修改建议：\n\n$noteContext")
        }
        DeepSeekAction.FORMAL -> {
          "You are a professional editor inside Changheng Xiaomi Notes. $langRule Rewrite the note into a clear, formal, well-structured tone while preserving every original meaning. Output only the rewritten text." to
            (if (isEnglish) "Rewrite this note in a formal tone:\n\n$noteContext"
            else "请把这篇笔记改成正式、专业、得体的书面语气，直接输出改写后的正文：\n\n$noteContext")
        }
        DeepSeekAction.SUMMARIZE -> {
          "You are an expert note-taking assistant inside Changheng Xiaomi Notes. $langRule Use concise bullet points and highlight core takeaways using ==key point==." to
            (if (isEnglish) "Summarize the following note into crisp key takeaways:\n\n$noteContext"
            else "请将下面这篇笔记提炼为核心摘要与关键要点：\n\n$noteContext")
        }
        DeepSeekAction.CONTINUE -> {
          "You are a thoughtful writing partner inside Changheng Xiaomi Notes. $langRule Match the tone and structure of the user's note and continue writing naturally without repeating existing paragraphs." to
            (if (isEnglish) "Continue writing from this note naturally:\n\n$noteContext"
            else "请顺着这篇笔记的思路和语气继续往下续写：\n\n$noteContext")
        }
        DeepSeekAction.POLISH -> {
          "You are a precision editor inside Changheng Xiaomi Notes. $langRule Improve clarity, fix typos, and structure the text cleanly using Markdown headings (# / ##), **bold**, ==highlight==, and bullet lists. Output only the polished note body." to
            (if (isEnglish) "Polish and format the following note cleanly:\n\n$noteContext"
            else "请帮我润色并排版以下笔记（适当使用 # 标题、**加粗**、==重点== 和列表），直接输出优化后的正文：\n\n$noteContext")
        }
        DeepSeekAction.EXTRACT_CHECKLIST -> {
          "You extract concrete, actionable to-do items from notes. $langRule Output ONLY one short task per line prefixed with '- ', no intro or outro." to
            (if (isEnglish) "Extract actionable checklist items from this note:\n\n$noteContext"
            else "请从下面笔记中提取出可直接执行的待办清单（每行一条，以「- 」开头，不要多余解释）：\n\n$noteContext")
        }
        DeepSeekAction.GENERATE_MINDMAP -> {
          "You organize notes into clean hierarchical mind map outlines. $langRule Output ONLY '# Main Branch' headings and '- Sub-point' bullets (2-5 main branches, 2-4 sub-points each), with no extra prose." to
            (if (isEnglish) "Convert this note into a clean hierarchical outline for a mind map:\n\n$noteContext"
            else "请把下面笔记整理成结构清晰的思维导图大纲（一级分支用「# 」，二级要点用「- 」，直接输出大纲不要废话）：\n\n$noteContext")
        }
        DeepSeekAction.TRANSLATE -> {
          "You are a bilingual Chinese-English translator. If the input is primarily Chinese, translate it to natural, idiomatic English; if primarily English, translate it to natural Chinese. Preserve formatting and output only the translation." to
            (if (isEnglish) "Translate the following note:\n\n$noteContext"
            else "请将以下笔记内容进行中英互译（中文译英文、英文译中文），直接输出译文：\n\n$noteContext")
        }
        DeepSeekAction.CUSTOM -> {
          "You are DeepSeek AI integrated inside Changheng Xiaomi Notes. $langRule Help the user brainstorm, explain concepts, organize study notes, or draft content directly based on their note." to
            buildString {
              append(customPrompt.trim().ifBlank { if (isEnglish) "Help me improve this note." else "帮我完善这篇笔记。" })
              if (noteTitle.isNotBlank() || noteBody.isNotBlank()) {
                append("\n\n---\n")
                append(noteContext)
              }
            }
        }
      }
    }
  }
}
