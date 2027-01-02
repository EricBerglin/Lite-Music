package com.bilipure.music.core.ai

import com.bilipure.music.core.network.SmartDualStackDns
import com.bilipure.music.core.network.asArr
import com.bilipure.music.core.network.asObj
import com.bilipure.music.core.network.str
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.domain.model.DeepSeekModel
import com.bilipure.music.domain.model.VideoAiThinkingDepth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

data class AiUsageStats(
    val totalNetworkCalls: Int = 0,
    val cacheHits: Int = 0,
    val estimatedPromptChars: Long = 0L,
    val estimatedCompletionChars: Long = 0L,
)

data class DeepSeekChatReply(
    val content: String,
    val reasoning: String = "",
    val thinkingDurationMs: Long = 0L,
)

/**
 * Splits inline `<think>...</think>` blocks (including unclosed in-progress `<think>...` blocks
 * during live streaming) out of assistant content and merges them cleanly with provider-level
 * `reasoning_content`.
 *
 * @return Pair(reasoningText, cleanAnswerContent)
 */
internal fun splitThinkTags(
    rawContent: String,
    externalReasoning: String = "",
): Pair<String, String> {
    val openIdx = rawContent.indexOf("<think>", ignoreCase = true)
    if (openIdx < 0) {
        return externalReasoning.trim() to rawContent.trim()
    }
    val tagLen = "<think>".length
    val closeIdx = rawContent.indexOf("</think>", startIndex = openIdx + tagLen, ignoreCase = true)
    return if (closeIdx >= 0) {
        val inlineThink = rawContent.substring(openIdx + tagLen, closeIdx).trim()
        val before = rawContent.substring(0, openIdx)
        val after = rawContent.substring(closeIdx + "</think>".length)
        val combinedReasoning = listOf(externalReasoning.trim(), inlineThink)
            .filter { it.isNotBlank() }
            .joinToString("\n\n")
        val cleaned = (before + after)
            .replace(Regex("""(?is)<think>[\s\S]*?</think>"""), "")
            .trim()
        combinedReasoning to cleaned
    } else {
        // Still inside an unclosed <think>...</think> stream block
        val inlineThink = rawContent.substring(openIdx + tagLen).trim()
        val before = rawContent.substring(0, openIdx).trim()
        val combinedReasoning = listOf(externalReasoning.trim(), inlineThink)
            .filter { it.isNotBlank() }
            .joinToString("\n\n")
        combinedReasoning to before
    }
}

/**
 * Unified OpenAI-compatible AI API client.
 * Primary engine: DeepSeek Official API (`https://api.deepseek.com/v1`).
 * Also natively supports Alibaba Qwen (DashScope), Zhipu GLM, Kimi (Moonshot),
 * MiniMax, SiliconFlow, OpenAI, and any custom OpenAI-compatible Base URL.
 */
class DeepSeekClient(
    private val prefs: AppPreferences,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .dns(SmartDualStackDns())
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private data class CachedJsonReply(
        val obj: JsonObject,
        val cachedAtMs: Long,
    )
    private val jsonCacheLock = Any()
    private val jsonReplyCache = LinkedHashMap<String, CachedJsonReply>(32, 0.75f, true)
    private val _usageStats = MutableStateFlow(AiUsageStats())
    val usageStats: StateFlow<AiUsageStats> = _usageStats.asStateFlow()

    fun isConfigured(): Boolean = prefs.hasDeepSeekKey()

    suspend fun testConnection(
        apiKey: String = prefs.deepSeekApiKey.value,
        baseUrl: String = prefs.deepSeekBaseUrl.value,
        modelId: String = prefs.effectiveDeepSeekModelId(),
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanModel = modelId.trim().ifBlank { DeepSeekModel.V4_FLASH.id }
            val reply = chatRaw(
                systemPrompt = "你是一个简洁的助手。",
                userPrompt = "回复 OK 两个字母即可。",
                expectJson = false,
                overrideKey = apiKey,
                overrideBaseUrl = baseUrl,
                overrideModelId = cleanModel,
                maxTokens = 64,
            )
            "连接成功（$cleanModel）：${reply.trim().take(24)}"
        }
    }

    /**
     * Queries official DeepSeek Open Platform account balance via GET /user/balance.
     * Returns formatted balance label like "¥12.40" when using official api.deepseek.com, or null otherwise.
     */
    suspend fun fetchBalance(
        apiKey: String = prefs.deepSeekApiKey.value,
        baseUrl: String = prefs.deepSeekBaseUrl.value,
    ): String? = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val cleanBase = baseUrl.trim().trimEnd('/').ifBlank { AppPreferences.DEFAULT_DEEPSEEK_BASE_URL }
        if (cleanKey.isBlank() || !cleanBase.contains("api.deepseek.com", ignoreCase = true)) {
            return@withContext null
        }
        runCatching {
            val req = Request.Builder()
                .url("https://api.deepseek.com/user/balance")
                .header("Authorization", "Bearer $cleanKey")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = json.parseToJsonElement(resp.body?.string().orEmpty()).asObj() ?: return@use null
                val first = root["balance_infos"].asArr()?.firstOrNull().asObj() ?: return@use null
                val currency = first.str("currency")
                val total = first.str("total_balance")
                if (total.isBlank()) return@use null
                val symbol = when (currency.uppercase()) {
                    "CNY" -> "¥"
                    "USD" -> "$"
                    else -> "$currency "
                }
                "$symbol$total"
            }
        }.getOrNull()
    }

    suspend fun fetchAvailableModels(
        apiKey: String = prefs.deepSeekApiKey.value,
        baseUrl: String = prefs.deepSeekBaseUrl.value,
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            if (cleanKey.isBlank()) throw IOException("请先填写 API Key")
            val cleanBase = baseUrl.trim().trimEnd('/').ifBlank { AppPreferences.DEFAULT_DEEPSEEK_BASE_URL }
            val endpoint = when {
                cleanBase.endsWith("/chat/completions") -> cleanBase.removeSuffix("/chat/completions") + "/models"
                cleanBase.endsWith("/models") -> cleanBase
                else -> "$cleanBase/models"
            }
            val req = Request.Builder()
                .url(endpoint)
                .header("Authorization", "Bearer $cleanKey")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IOException("拉取模型列表失败（HTTP ${resp.code}）")
                }
                val root = json.parseToJsonElement(bodyStr).asObj()
                    ?: throw IOException("模型列表格式异常")
                root["data"].asArr().orEmpty()
                    .mapNotNull { it.asObj()?.str("id")?.takeIf { id -> id.isNotBlank() } }
                    .distinct()
            }
        }
    }

    suspend fun chatJson(
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int = 1800,
        useCache: Boolean = true,
    ): JsonObject = withContext(Dispatchers.IO) {
        val modelKey = prefs.effectiveDeepSeekModelId().trim()
        val cacheKey = "$modelKey|${systemPrompt.hashCode()}|${userPrompt.hashCode()}|${userPrompt.length}"
        val nowMs = System.currentTimeMillis()
        if (useCache) {
            synchronized(jsonCacheLock) {
                val hit = jsonReplyCache[cacheKey]
                if (hit != null && (nowMs - hit.cachedAtMs) <= 15L * 60_000L) {
                    _usageStats.update { it.copy(cacheHits = it.cacheHits + 1) }
                    return@withContext hit.obj
                }
            }
        }
        val raw = chatRaw(
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            expectJson = true,
            maxTokens = maxTokens,
        )
        _usageStats.update {
            it.copy(
                totalNetworkCalls = it.totalNetworkCalls + 1,
                estimatedPromptChars = it.estimatedPromptChars + systemPrompt.length + userPrompt.length,
                estimatedCompletionChars = it.estimatedCompletionChars + raw.length,
            )
        }
        val parsed = extractJsonObject(raw)
            ?: throw IOException("AI 返回内容不是有效 JSON：${raw.take(120)}")
        if (useCache) {
            synchronized(jsonCacheLock) {
                jsonReplyCache[cacheKey] = CachedJsonReply(parsed, nowMs)
                while (jsonReplyCache.size > 48) {
                    val oldest = jsonReplyCache.keys.firstOrNull() ?: break
                    jsonReplyCache.remove(oldest)
                }
            }
        }
        parsed
    }

    suspend fun chatConversation(
        systemPrompt: String,
        turns: List<Pair<String, String>>,
        maxTokens: Int = 2400,
        overrideModel: DeepSeekModel? = null,
        thinkingDepth: VideoAiThinkingDepth = VideoAiThinkingDepth.MEDIUM,
        temperature: Double = 0.45,
    ): String = withContext(Dispatchers.IO) {
        val apiKey = prefs.deepSeekApiKey.value.trim()
        if (apiKey.isBlank()) {
            throw IOException("请先在「我的 → AI 配置」填写 DeepSeek 或其他平台 API Key")
        }
        val baseUrl = prefs.deepSeekBaseUrl.value.trim().trimEnd('/')
            .ifBlank { AppPreferences.DEFAULT_DEEPSEEK_BASE_URL }
        val configuredModelId = prefs.effectiveDeepSeekModelId().trim()
            .ifBlank { DeepSeekModel.V4_FLASH.id }
        val requestedModelId = overrideModel?.id?.trim()?.takeIf { it.isNotBlank() } ?: configuredModelId
        val providerLabel = detectProviderLabel(baseUrl)
        val endpoint = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"
        val isOfficialDeepSeek = baseUrl.contains("deepseek.com", ignoreCase = true)
        val isSiliconFlow = baseUrl.contains("siliconflow", ignoreCase = true)

        fun executeForModel(
            targetModelId: String,
            includeThinkingParams: Boolean,
        ): Pair<Int, String> {
            val lowerModel = targetModelId.lowercase()
            val isOpenAiReasoning = lowerModel.startsWith("o1") ||
                lowerModel.startsWith("o3") ||
                lowerModel.startsWith("o4")
            val isReasonerOnly = isOpenAiReasoning ||
                lowerModel.contains("reasoner") ||
                lowerModel.contains("-r1") ||
                lowerModel.endsWith("r1")
            val isV4Model = lowerModel == "deepseek-flash" ||
                lowerModel.contains("v4-flash") ||
                lowerModel.contains("v4-pro") ||
                lowerModel.contains("v4")
            val effectiveMaxTokens = maxOf(
                maxTokens,
                when {
                    thinkingDepth == VideoAiThinkingDepth.HIGH -> 4800
                    isReasonerOnly || lowerModel.contains("pro") -> 3200
                    else -> thinkingDepth.maxTokens
                }
            )

            // Determine whether active Thinking Mode applies so we omit temperature per DeepSeek API spec
            val enableThinkingOnDeepSeek = isOfficialDeepSeek && includeThinkingParams && (
                isV4Model || isReasonerOnly || thinkingDepth != VideoAiThinkingDepth.LOW
            )

            val payload = buildJsonObject {
                put("model", targetModelId)
                if (isOpenAiReasoning) {
                    put("max_completion_tokens", effectiveMaxTokens)
                } else {
                    put("max_tokens", effectiveMaxTokens)
                }

                if (includeThinkingParams) {
                    if (isOfficialDeepSeek) {
                        when {
                            isV4Model -> {
                                put("thinking", buildJsonObject { put("type", "enabled") })
                                put("reasoning_effort", thinkingDepth.deepSeekEffort)
                            }
                            isReasonerOnly -> {
                                put("reasoning_effort", thinkingDepth.deepSeekEffort)
                            }
                            else -> {
                                // DeepSeek-V3 (deepseek-chat): LOW = non-thinking fast reply; MEDIUM/HIGH = thinking mode
                                if (thinkingDepth == VideoAiThinkingDepth.LOW) {
                                    put("thinking", buildJsonObject { put("type", "disabled") })
                                } else {
                                    put("thinking", buildJsonObject { put("type", "enabled") })
                                    put("reasoning_effort", thinkingDepth.deepSeekEffort)
                                }
                            }
                        }
                    } else if (isOpenAiReasoning || isReasonerOnly || isV4Model || thinkingDepth != VideoAiThinkingDepth.LOW) {
                        put("reasoning_effort", thinkingDepth.standardEffort)
                    }
                }

                // DeepSeek Thinking Mode & OpenAI o-series ignore or reject `temperature`
                if (!isReasonerOnly && !enableThinkingOnDeepSeek) {
                    put("temperature", temperature)
                }

                put(
                    "messages",
                    buildJsonArray {
                        add(buildJsonObject {
                            put("role", "system")
                            put("content", systemPrompt)
                        })
                        turns.forEach { (role, content) ->
                            if (content.isNotBlank()) {
                                add(buildJsonObject {
                                    put("role", role)
                                    put("content", content)
                                })
                            }
                        }
                    },
                )
            }.toString()

            val req = Request.Builder()
                .url(endpoint)
                .header("Authorization", "Bearer $apiKey")
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            return client.newCall(req).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        }

        // Map known model aliases for official DeepSeek / SiliconFlow so V4 alias names fall back cleanly
        // to live production endpoints (`deepseek-chat` / `deepseek-reasoner`) if an alias is not yet enabled.
        val candidateModels = buildList {
            if (isSiliconFlow && overrideModel != null) {
                when (overrideModel) {
                    DeepSeekModel.REASONER_R1 -> {
                        add("deepseek-ai/DeepSeek-R1")
                        add(requestedModelId)
                    }
                    DeepSeekModel.CHAT_V3 -> {
                        add("deepseek-ai/DeepSeek-V3")
                        add(requestedModelId)
                    }
                    else -> add(requestedModelId)
                }
            } else {
                add(requestedModelId)
                if (isOfficialDeepSeek) {
                    when (requestedModelId.lowercase()) {
                        "deepseek-flash" -> {
                            add("deepseek-v4-flash")
                            add("deepseek-chat")
                        }
                        "deepseek-v4-flash", "deepseek-v4.1-flash" -> {
                            add("deepseek-chat")
                        }
                        "deepseek-v4-pro" -> {
                            add("deepseek-reasoner")
                            add("deepseek-chat")
                        }
                    }
                }
            }
        }.distinct()

        var httpCode = 0
        var bodyStr = ""
        var activeModelId = candidateModels.first()
        for (modelCandidate in candidateModels) {
            activeModelId = modelCandidate
            val firstTry = executeForModel(modelCandidate, includeThinkingParams = true)
            httpCode = firstTry.first
            bodyStr = firstTry.second
            if (httpCode in 200..299) break

            val lowerErr = bodyStr.lowercase()
            val isParamRejected = httpCode == 400 && (
                lowerErr.contains("reasoning_effort") ||
                    lowerErr.contains("thinking") ||
                    lowerErr.contains("unknown") ||
                    lowerErr.contains("extra_forbidden") ||
                    lowerErr.contains("unrecognized")
                ) && !lowerErr.contains("model not exist") && !lowerErr.contains("model_not_found")
            if (isParamRejected) {
                val retryNoParams = executeForModel(modelCandidate, includeThinkingParams = false)
                httpCode = retryNoParams.first
                bodyStr = retryNoParams.second
                if (httpCode in 200..299) break
            }

            val isModelMissing = (httpCode == 400 || httpCode == 404) && (
                bodyStr.contains("model", ignoreCase = true) ||
                    bodyStr.contains("not exist", ignoreCase = true) ||
                    bodyStr.contains("not found", ignoreCase = true)
                )
            if (!isModelMissing) break
        }

        if (httpCode !in 200..299) {
            val errMsg = runCatching {
                json.parseToJsonElement(bodyStr).asObj()?.get("error").asObj()?.str("message")
            }.getOrNull().orEmpty()
            val friendly = when {
                httpCode == 401 -> "$providerLabel API Key 无效或已过期（401）"
                httpCode == 402 -> "$providerLabel 账户余额不足（402），请前往对应平台充值"
                httpCode == 429 -> "$providerLabel 请求过于频繁或额度超限（429），请稍后再试"
                (httpCode == 400 || httpCode == 404) &&
                    (errMsg.contains("model", ignoreCase = true) || bodyStr.contains("Model Not Exist", ignoreCase = true)) ->
                    "$providerLabel 当前接口暂不支持模型「$activeModelId」，请切换其他模型或核对接口地址"
                else -> "$providerLabel 接口错误 ($httpCode) ${errMsg.take(80)}"
            }
            throw IOException(friendly)
        }
        val root = json.parseToJsonElement(bodyStr).asObj()
            ?: throw IOException("$providerLabel 响应解析失败")
        val rawContent = root["choices"].asArr()
            ?.firstOrNull().asObj()
            ?.get("message").asObj()
            ?.str("content")
            .orEmpty()
        val content = rawContent
            .replace(Regex("""<think>[\s\S]*?</think>"""), "")
            .trim()
        if (content.isBlank()) throw IOException("$providerLabel 返回空内容")
        content
    }

    /**
     * Streams a multi-turn conversation from DeepSeek / OpenAI-compatible SSE endpoints,
     * surfacing live Chain-of-Thought (`reasoning_content`, `reasoning`, or `<think>...</think>`)
     * together with the answer text and measured thinking duration.
     *
     * Gracefully falls back if a third-party endpoint ignores `stream: true` and returns a normal
     * JSON completion payload.
     */
    suspend fun chatConversationStream(
        systemPrompt: String,
        turns: List<Pair<String, String>>,
        maxTokens: Int = 3200,
        overrideModel: DeepSeekModel? = null,
        thinkingDepth: VideoAiThinkingDepth = VideoAiThinkingDepth.MEDIUM,
        temperature: Double = 0.45,
        onStreamUpdate: (reasoningSoFar: String, contentSoFar: String, thinkingMs: Long) -> Unit = { _, _, _ -> },
    ): DeepSeekChatReply = withContext(Dispatchers.IO) {
        val apiKey = prefs.deepSeekApiKey.value.trim()
        if (apiKey.isBlank()) {
            throw IOException("请先在「我的 → AI 配置」填写 DeepSeek 或其他平台 API Key")
        }
        val baseUrl = prefs.deepSeekBaseUrl.value.trim().trimEnd('/')
            .ifBlank { AppPreferences.DEFAULT_DEEPSEEK_BASE_URL }
        val configuredModelId = prefs.effectiveDeepSeekModelId().trim()
            .ifBlank { DeepSeekModel.V4_FLASH.id }
        val requestedModelId = overrideModel?.id?.trim()?.takeIf { it.isNotBlank() } ?: configuredModelId
        val providerLabel = detectProviderLabel(baseUrl)
        val endpoint = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"
        val isOfficialDeepSeek = baseUrl.contains("deepseek.com", ignoreCase = true)
        val isSiliconFlow = baseUrl.contains("siliconflow", ignoreCase = true)

        fun buildRequest(
            targetModelId: String,
            includeThinkingParams: Boolean,
        ): Request {
            val lowerModel = targetModelId.lowercase()
            val isOpenAiReasoning = lowerModel.startsWith("o1") ||
                lowerModel.startsWith("o3") ||
                lowerModel.startsWith("o4")
            val isReasonerOnly = isOpenAiReasoning ||
                lowerModel.contains("reasoner") ||
                lowerModel.contains("-r1") ||
                lowerModel.endsWith("r1")
            val isV4Model = lowerModel == "deepseek-flash" ||
                lowerModel.contains("v4-flash") ||
                lowerModel.contains("v4-pro") ||
                lowerModel.contains("v4")
            val effectiveMaxTokens = maxOf(
                maxTokens,
                when {
                    thinkingDepth == VideoAiThinkingDepth.HIGH -> 4800
                    isReasonerOnly || lowerModel.contains("pro") -> 3600
                    else -> thinkingDepth.maxTokens
                },
            )
            val enableThinkingOnDeepSeek = isOfficialDeepSeek && includeThinkingParams && (
                isV4Model || isReasonerOnly || thinkingDepth != VideoAiThinkingDepth.LOW
            )

            val payload = buildJsonObject {
                put("model", targetModelId)
                put("stream", true)
                if (isOpenAiReasoning) {
                    put("max_completion_tokens", effectiveMaxTokens)
                } else {
                    put("max_tokens", effectiveMaxTokens)
                }
                if (includeThinkingParams) {
                    if (isOfficialDeepSeek) {
                        when {
                            isV4Model -> {
                                put("thinking", buildJsonObject { put("type", "enabled") })
                                put("reasoning_effort", thinkingDepth.deepSeekEffort)
                            }
                            isReasonerOnly -> {
                                put("reasoning_effort", thinkingDepth.deepSeekEffort)
                            }
                            else -> {
                                if (thinkingDepth == VideoAiThinkingDepth.LOW) {
                                    put("thinking", buildJsonObject { put("type", "disabled") })
                                } else {
                                    put("thinking", buildJsonObject { put("type", "enabled") })
                                    put("reasoning_effort", thinkingDepth.deepSeekEffort)
                                }
                            }
                        }
                    } else if (isOpenAiReasoning || isReasonerOnly || isV4Model || thinkingDepth != VideoAiThinkingDepth.LOW) {
                        put("reasoning_effort", thinkingDepth.standardEffort)
                    }
                }
                if (!isReasonerOnly && !enableThinkingOnDeepSeek) {
                    put("temperature", temperature)
                }
                put(
                    "messages",
                    buildJsonArray {
                        add(buildJsonObject {
                            put("role", "system")
                            put("content", systemPrompt)
                        })
                        turns.forEach { (role, content) ->
                            if (content.isNotBlank()) {
                                add(buildJsonObject {
                                    put("role", role)
                                    put("content", content)
                                })
                            }
                        }
                    },
                )
            }.toString()

            return Request.Builder()
                .url(endpoint)
                .header("Authorization", "Bearer $apiKey")
                .header("Content-Type", "application/json")
                .header("Accept", "text/event-stream, application/json")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
        }

        val candidateModels = buildList {
            if (isSiliconFlow && overrideModel != null) {
                when (overrideModel) {
                    DeepSeekModel.REASONER_R1 -> {
                        add("deepseek-ai/DeepSeek-R1")
                        add(requestedModelId)
                    }
                    DeepSeekModel.CHAT_V3 -> {
                        add("deepseek-ai/DeepSeek-V3")
                        add(requestedModelId)
                    }
                    else -> add(requestedModelId)
                }
            } else {
                add(requestedModelId)
                if (isOfficialDeepSeek) {
                    when (requestedModelId.lowercase()) {
                        "deepseek-flash" -> {
                            add("deepseek-v4-flash")
                            add("deepseek-chat")
                            if (thinkingDepth != VideoAiThinkingDepth.LOW) add("deepseek-reasoner")
                        }
                        "deepseek-v4-flash", "deepseek-v4.1-flash" -> {
                            add("deepseek-chat")
                            if (thinkingDepth != VideoAiThinkingDepth.LOW) add("deepseek-reasoner")
                        }
                        "deepseek-v4-pro" -> {
                            add("deepseek-reasoner")
                            add("deepseek-chat")
                        }
                    }
                }
            }
        }.distinct()

        fun consumeSuccessResponse(resp: okhttp3.Response): DeepSeekChatReply {
            val contentType = resp.header("Content-Type").orEmpty()
            val body = resp.body ?: throw IOException("$providerLabel 返回空响应体")

            // Non-SSE fallback (some OpenAI-compatible relays ignore stream=true)
            if (contentType.contains("application/json", ignoreCase = true) &&
                !contentType.contains("event-stream", ignoreCase = true)
            ) {
                val bodyStr = body.string()
                val root = json.parseToJsonElement(bodyStr).asObj()
                    ?: throw IOException("$providerLabel 响应解析失败")
                val msg = root["choices"].asArr()?.firstOrNull().asObj()?.get("message").asObj()
                val rawContent = msg?.str("content").orEmpty()
                val extReason = msg?.str("reasoning_content").orEmpty()
                    .ifBlank { msg?.str("reasoning").orEmpty() }
                val (reasoning, cleaned) = splitThinkTags(rawContent, extReason)
                if (cleaned.isBlank() && reasoning.isBlank()) throw IOException("$providerLabel 返回空内容")
                onStreamUpdate(reasoning, cleaned, 0L)
                return DeepSeekChatReply(
                    content = cleaned.ifBlank { reasoning },
                    reasoning = if (cleaned.isNotBlank()) reasoning else "",
                    thinkingDurationMs = 0L,
                )
            }

            val reasoningBuf = StringBuilder()
            val contentBuf = StringBuilder()
            var thinkStartMs = 0L
            var thinkEndMs = 0L
            var lastEmitMs = 0L

            fun currentThinkingMs(): Long {
                if (thinkStartMs <= 0L) return 0L
                val end = if (thinkEndMs > 0L) thinkEndMs else System.currentTimeMillis()
                return (end - thinkStartMs).coerceAtLeast(0L)
            }

            fun emitIfNeeded(force: Boolean = false) {
                val now = System.currentTimeMillis()
                if (!force && now - lastEmitMs < 55L) return
                lastEmitMs = now
                val (r, c) = splitThinkTags(contentBuf.toString(), reasoningBuf.toString())
                onStreamUpdate(r, c, currentThinkingMs())
            }

            body.charStream().buffered().use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith(":")) continue
                    val dataStr = when {
                        trimmed.startsWith("data:") -> trimmed.removePrefix("data:").trim()
                        trimmed.startsWith("{") -> trimmed
                        else -> continue
                    }
                    if (dataStr == "[DONE]") break
                    val obj = runCatching { json.parseToJsonElement(dataStr).asObj() }.getOrNull() ?: continue
                    val choice = obj["choices"].asArr()?.firstOrNull().asObj() ?: continue
                    val delta = choice["delta"].asObj() ?: choice["message"].asObj() ?: continue

                    val rChunk = delta.str("reasoning_content")
                        .ifEmpty { delta.str("reasoning") }
                    val cChunk = delta.str("content")

                    if (rChunk.isNotEmpty()) {
                        if (thinkStartMs == 0L) thinkStartMs = System.currentTimeMillis()
                        reasoningBuf.append(rChunk)
                    }
                    if (cChunk.isNotEmpty()) {
                        if (cChunk.contains("<think>", ignoreCase = true) && thinkStartMs == 0L) {
                            thinkStartMs = System.currentTimeMillis()
                        }
                        if (thinkStartMs > 0L && thinkEndMs == 0L && !cChunk.contains("<think>", ignoreCase = true)) {
                            val (_, previewAns) = splitThinkTags(contentBuf.toString() + cChunk, reasoningBuf.toString())
                            if (previewAns.isNotBlank()) {
                                thinkEndMs = System.currentTimeMillis()
                            }
                        }
                        contentBuf.append(cChunk)
                    }
                    if (rChunk.isNotEmpty() || cChunk.isNotEmpty()) {
                        emitIfNeeded(force = false)
                    }
                }
            }

            if (thinkStartMs > 0L && thinkEndMs == 0L) {
                thinkEndMs = System.currentTimeMillis()
            }
            emitIfNeeded(force = true)
            val (finalReasoning, finalContent) = splitThinkTags(contentBuf.toString(), reasoningBuf.toString())
            if (finalContent.isBlank() && finalReasoning.isBlank()) {
                throw IOException("$providerLabel 返回空内容")
            }
            return DeepSeekChatReply(
                content = finalContent.ifBlank { finalReasoning },
                reasoning = if (finalContent.isNotBlank()) finalReasoning else "",
                thinkingDurationMs = if (finalReasoning.isNotBlank()) currentThinkingMs() else 0L,
            )
        }

        var lastHttpCode = 0
        var lastErrBody = ""
        var activeModelId = candidateModels.first()
        for (modelCandidate in candidateModels) {
            activeModelId = modelCandidate
            var paramRejected = false
            client.newCall(buildRequest(modelCandidate, includeThinkingParams = true)).execute().use { resp ->
                lastHttpCode = resp.code
                if (resp.isSuccessful) {
                    return@withContext consumeSuccessResponse(resp)
                }
                lastErrBody = resp.body?.string().orEmpty()
                val lowerErr = lastErrBody.lowercase()
                paramRejected = lastHttpCode == 400 && (
                    lowerErr.contains("reasoning_effort") ||
                        lowerErr.contains("thinking") ||
                        lowerErr.contains("unknown") ||
                        lowerErr.contains("extra_forbidden") ||
                        lowerErr.contains("unrecognized")
                    ) && !lowerErr.contains("model not exist") && !lowerErr.contains("model_not_found")
            }
            if (paramRejected) {
                client.newCall(buildRequest(modelCandidate, includeThinkingParams = false)).execute().use { resp ->
                    lastHttpCode = resp.code
                    if (resp.isSuccessful) {
                        return@withContext consumeSuccessResponse(resp)
                    }
                    lastErrBody = resp.body?.string().orEmpty()
                }
            }
            val isModelMissing = (lastHttpCode == 400 || lastHttpCode == 404) && (
                lastErrBody.contains("model", ignoreCase = true) ||
                    lastErrBody.contains("not exist", ignoreCase = true) ||
                    lastErrBody.contains("not found", ignoreCase = true)
                )
            if (!isModelMissing) break
        }

        val errMsg = runCatching {
            json.parseToJsonElement(lastErrBody).asObj()?.get("error").asObj()?.str("message")
        }.getOrNull().orEmpty()
        val friendly = when {
            lastHttpCode == 401 -> "$providerLabel API Key 无效或已过期（401）"
            lastHttpCode == 402 -> "$providerLabel 账户余额不足（402），请前往对应平台充值"
            lastHttpCode == 429 -> "$providerLabel 请求过于频繁或额度超限（429），请稍后再试"
            (lastHttpCode == 400 || lastHttpCode == 404) &&
                (errMsg.contains("model", ignoreCase = true) || lastErrBody.contains("Model Not Exist", ignoreCase = true)) ->
                "$providerLabel 当前接口暂不支持模型「$activeModelId」，请切换其他模型或核对接口地址"
            else -> "$providerLabel 接口错误 ($lastHttpCode) ${errMsg.take(80)}"
        }
        throw IOException(friendly)
    }

    suspend fun chatRaw(
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean = false,
        overrideKey: String? = null,
        overrideBaseUrl: String? = null,
        overrideModelId: String? = null,
        maxTokens: Int = 1800,
    ): String = withContext(Dispatchers.IO) {
        val apiKey = (overrideKey ?: prefs.deepSeekApiKey.value).trim()
        if (apiKey.isBlank()) {
            throw IOException("请先在「设置 → DeepSeek AI 引擎」填写 DeepSeek API Key")
        }
        val baseUrl = (overrideBaseUrl ?: prefs.deepSeekBaseUrl.value).trim().trimEnd('/')
            .ifBlank { AppPreferences.DEFAULT_DEEPSEEK_BASE_URL }
        val modelId = (overrideModelId ?: prefs.effectiveDeepSeekModelId()).trim()
            .ifBlank { DeepSeekModel.V4_FLASH.id }
        val lowerModel = modelId.lowercase()
        val isOpenAiReasoning = lowerModel.startsWith("o1") ||
            lowerModel.startsWith("o3") ||
            lowerModel.startsWith("o4")
        val isReasonerOnly = isOpenAiReasoning ||
            lowerModel.contains("reasoner") ||
            lowerModel.contains("-r1") ||
            lowerModel.endsWith("r1")
        val isV4Lineup = lowerModel.contains("v4") || lowerModel.contains("flash")
        val effectiveMaxTokens = when {
            isReasonerOnly || lowerModel.contains("pro") -> maxOf(maxTokens, 2400)
            isV4Lineup -> maxOf(maxTokens, 1400)
            else -> maxTokens
        }
        val providerLabel = detectProviderLabel(baseUrl)

        val endpoint = when {
            baseUrl.endsWith("/chat/completions") -> baseUrl
            else -> "$baseUrl/chat/completions"
        }
        val isOfficialDeepSeek = baseUrl.contains("deepseek.com", ignoreCase = true)

        val candidateModels = buildList {
            add(modelId)
            if (isOfficialDeepSeek) {
                when (lowerModel) {
                    "deepseek-flash" -> {
                        add("deepseek-v4-flash")
                        add("deepseek-chat")
                    }
                    "deepseek-v4-flash", "deepseek-v4.1-flash" -> {
                        add("deepseek-chat")
                    }
                    "deepseek-v4-pro" -> {
                        add("deepseek-reasoner")
                        add("deepseek-chat")
                    }
                }
            }
        }.distinct()

        fun buildPayload(targetModelId: String, includeJsonFormat: Boolean): String = buildJsonObject {
            val lowerTarget = targetModelId.lowercase()
            val targetIsOpenAiReasoning = lowerTarget.startsWith("o1") ||
                lowerTarget.startsWith("o3") ||
                lowerTarget.startsWith("o4")
            val targetIsReasonerOnly = targetIsOpenAiReasoning ||
                lowerTarget.contains("reasoner") ||
                lowerTarget.contains("-r1") ||
                lowerTarget.endsWith("r1")
            put("model", targetModelId)
            if (targetIsOpenAiReasoning) {
                put("max_completion_tokens", effectiveMaxTokens)
            } else {
                put("max_tokens", effectiveMaxTokens)
            }
            if (!targetIsReasonerOnly) {
                put("temperature", 0.35)
                if (includeJsonFormat) {
                    put("response_format", buildJsonObject { put("type", "json_object") })
                }
            }
            put(
                "messages",
                buildJsonArray {
                    add(buildJsonObject {
                        put("role", "system")
                        put("content", systemPrompt)
                    })
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", userPrompt)
                    })
                },
            )
        }.toString()

        fun executeCall(targetModelId: String, includeJsonFormat: Boolean): Pair<Int, String> {
            val req = Request.Builder()
                .url(endpoint)
                .header("Authorization", "Bearer $apiKey")
                .header("Content-Type", "application/json")
                .post(buildPayload(targetModelId, includeJsonFormat).toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            return client.newCall(req).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        }

        var httpCode = 0
        var bodyStr = ""
        for (modelCandidate in candidateModels) {
            val firstTry = executeCall(modelCandidate, includeJsonFormat = expectJson)
            httpCode = firstTry.first
            bodyStr = firstTry.second
            if (httpCode in 200..299) break

            // Auto-fallback for third-party providers that reject `response_format: {type: "json_object"}`
            val isModelMissing = (httpCode == 400 || httpCode == 404) && (
                bodyStr.contains("model not exist", ignoreCase = true) ||
                    bodyStr.contains("model_not_found", ignoreCase = true) ||
                    (bodyStr.contains("model", ignoreCase = true) &&
                        (bodyStr.contains("not exist", ignoreCase = true) || bodyStr.contains("not found", ignoreCase = true)))
                )
            if (!isModelMissing && httpCode == 400 && expectJson &&
                (bodyStr.contains("response_format", ignoreCase = true) ||
                    bodyStr.contains("json_object", ignoreCase = true) ||
                    bodyStr.contains("invalid", ignoreCase = true))
            ) {
                val retry = executeCall(modelCandidate, includeJsonFormat = false)
                httpCode = retry.first
                bodyStr = retry.second
                if (httpCode in 200..299) break
            }
            if (!isModelMissing) break
        }

        if (httpCode !in 200..299) {
            val errMsg = runCatching {
                json.parseToJsonElement(bodyStr).asObj()?.get("error").asObj()?.str("message")
            }.getOrNull().orEmpty()
            val friendly = when (httpCode) {
                401 -> "$providerLabel API Key 无效或已过期（401）"
                402 -> "$providerLabel 账户余额不足（402），请前往对应平台充值"
                429 -> "$providerLabel 请求过于频繁或额度超限（429），请稍后再试"
                else -> "$providerLabel 接口错误 ($httpCode) ${errMsg.take(80)}"
            }
            throw IOException(friendly)
        }
        val root = json.parseToJsonElement(bodyStr).asObj()
            ?: throw IOException("$providerLabel 响应解析失败")
        val content = root["choices"].asArr()
            ?.firstOrNull().asObj()
            ?.get("message").asObj()
            ?.str("content")
            .orEmpty()
        if (content.isBlank()) throw IOException("$providerLabel 返回空内容")
        content
    }

    private fun extractJsonObject(raw: String): JsonObject? {
        val cleaned = raw
            .replace(Regex("""<think>[\s\S]*?</think>"""), "")
            .replace(Regex("""```json\s*"""), "")
            .replace("```", "")
            .trim()
        runCatching { json.parseToJsonElement(cleaned).asObj() }.getOrNull()?.let { return it }
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start >= 0 && end > start) {
            return runCatching { json.parseToJsonElement(cleaned.substring(start, end + 1)).asObj() }.getOrNull()
        }
        return null
    }

    companion object {
        const val PLATFORM_CONSOLE_URL = "https://platform.deepseek.com/api_keys"

        fun detectProviderLabel(baseUrl: String): String {
            val lower = baseUrl.trim().lowercase()
            return when {
                lower.isBlank() || lower.contains("deepseek.com") -> "DeepSeek"
                lower.contains("dashscope.aliyuncs.com") || lower.contains("aliyun") -> "通义千问"
                lower.contains("bigmodel.cn") || lower.contains("api.z.ai") -> "智谱 GLM"
                lower.contains("moonshot.cn") || lower.contains("moonshot.ai") -> "Kimi"
                lower.contains("minimax") -> "MiniMax"
                lower.contains("siliconflow.cn") || lower.contains("siliconflow.com") -> "硅基流动"
                lower.contains("openai.com") -> "OpenAI"
                else -> "AI 接口"
            }
        }
    }
}
