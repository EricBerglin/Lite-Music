package com.bilipure.music.core.browser

import com.bilipure.music.core.ai.DeepSeekClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * User-triggered AI Webpage Assistant reusing MikuMiku's configured [DeepSeekClient].
 * Strict privacy guarantees:
 * - ONLY executes on explicit user tap (never background/automatic)
 * - Strictly refuses sensitive/login/payment/banking/local URLs via [BrowserUrlHandler.isSensitivePageForAi]
 * - Fails gracefully when no AI Key is configured without impacting any browser feature
 */
class BrowserAiAssistant(
    private val deepSeekClient: DeepSeekClient,
) {
    val isConfigured: Boolean
        get() = deepSeekClient.isConfigured()

    enum class Action(val labelZh: String) {
        SUMMARY("网页摘要"),
        KEY_POINTS("重点提取"),
        TRANSLATE_ZH("翻译为中文"),
        EXPLAIN_SELECTION("解释选中内容"),
        QA("内容问答"),
    }

    sealed class AiResult {
        data class Success(val text: String) : AiResult()
        data class BlockedSensitive(val reason: String) : AiResult()
        data class NotConfigured(val reason: String) : AiResult()
        data class Error(val reason: String) : AiResult()
    }

    suspend fun runAction(
        action: Action,
        pageUrl: String,
        pageTitle: String,
        pageText: String,
        userQuestionOrSelection: String = "",
    ): AiResult = withContext(Dispatchers.IO) {
        if (!deepSeekClient.isConfigured()) {
            return@withContext AiResult.NotConfigured("尚未配置 DeepSeek AI 密钥，请先在「我的 → DeepSeek AI 引擎」中配置后使用。")
        }
        if (BrowserUrlHandler.isSensitivePageForAi(pageUrl, pageTitle)) {
            return@withContext AiResult.BlockedSensitive("为保护隐私，已禁止将登录、支付、银行或本地敏感页面内容发送至 AI 模型。")
        }
        val clippedBody = pageText.trim().take(7_000)
        if (clippedBody.isBlank() && userQuestionOrSelection.isBlank()) {
            return@withContext AiResult.Error("当前页面暂无可分析的正文内容")
        }

        val systemPrompt = "你是 MikuMiku 内置浏览器的简洁阅读助手。请用清晰、客观、无冗余废话的中文回答，严格依据用户提供的网页文本，不编造不存在的事实。"
        val userPrompt = when (action) {
            Action.SUMMARY -> "请用 3~5 句话总结以下网页的核心内容：\n标题：$pageTitle\n正文：\n$clippedBody"
            Action.KEY_POINTS -> "请以条列形式提取以下网页的 4~7 个关键要点：\n标题：$pageTitle\n正文：\n$clippedBody"
            Action.TRANSLATE_ZH -> "请将以下网页内容准确流畅地翻译为简体中文（保留关键专有名词和段落结构）：\n标题：$pageTitle\n内容：\n${userQuestionOrSelection.ifBlank { clippedBody }.take(5_000)}"
            Action.EXPLAIN_SELECTION -> "请结合网页上下文，通俗易懂地解释用户选中的文字：\n网页标题：$pageTitle\n选中文字：${userQuestionOrSelection.take(1_200)}\n页面上下文：${clippedBody.take(2_500)}"
            Action.QA -> "请根据以下网页内容回答用户的问题：\n网页标题：$pageTitle\n用户问题：${userQuestionOrSelection.take(600)}\n网页内容：\n$clippedBody"
        }

        val response = runCatching {
            deepSeekClient.chatRaw(
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                expectJson = false,
                maxTokens = 1200,
            )
        }.getOrNull()

        if (response.isNullOrBlank()) {
            AiResult.Error("AI 响应超时或接口暂不可用，请稍后重试")
        } else {
            AiResult.Success(response.trim())
        }
    }
}
