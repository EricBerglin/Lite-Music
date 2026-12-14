package com.bilipure.music.core.ai

import com.bilipure.music.core.network.asArr
import com.bilipure.music.core.network.asObj
import com.bilipure.music.core.network.str
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.domain.model.DeepSeekModel
import kotlinx.coroutines.Dispatchers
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
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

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
    ): JsonObject = withContext(Dispatchers.IO) {
        val raw = chatRaw(
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            expectJson = true,
            maxTokens = maxTokens,
        )
        extractJsonObject(raw)
            ?: throw IOException("DeepSeek 返回内容不是有效 JSON：${raw.take(120)}")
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

        fun buildPayload(includeJsonFormat: Boolean): String = buildJsonObject {
            put("model", modelId)
            if (isOpenAiReasoning) {
                put("max_completion_tokens", effectiveMaxTokens)
            } else {
                put("max_tokens", effectiveMaxTokens)
            }
            if (!isReasonerOnly) {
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

        fun executeCall(includeJsonFormat: Boolean): Pair<Int, String> {
            val req = Request.Builder()
                .url(endpoint)
                .header("Authorization", "Bearer $apiKey")
                .header("Content-Type", "application/json")
                .post(buildPayload(includeJsonFormat).toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            return client.newCall(req).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        }

        var (httpCode, bodyStr) = executeCall(includeJsonFormat = expectJson)
        // Auto-fallback for third-party providers (e.g. MiniMax / some Kimi or custom relays)
        // that reject `response_format: {type: "json_object"}` with HTTP 400
        if (httpCode == 400 && expectJson &&
            (bodyStr.contains("response_format", ignoreCase = true) ||
                bodyStr.contains("json_object", ignoreCase = true) ||
                bodyStr.contains("invalid", ignoreCase = true))
        ) {
            val retry = executeCall(includeJsonFormat = false)
            httpCode = retry.first
            bodyStr = retry.second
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
