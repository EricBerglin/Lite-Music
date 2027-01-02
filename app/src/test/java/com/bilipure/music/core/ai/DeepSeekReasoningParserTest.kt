package com.bilipure.music.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DeepSeekReasoningParserTest {

    @Test
    fun `splitThinkTags extracts closed and streaming think tags and merges external reasoning`() {
        val (r1, c1) = splitThinkTags(
            rawContent = "<think>先分析问题背景，再拆解核心步骤。</think>\n这是最终清晰回答。",
        )
        assertEquals("先分析问题背景，再拆解核心步骤。", r1)
        assertEquals("这是最终清晰回答。", c1)

        val (r2, c2) = splitThinkTags(
            rawContent = "<think>正在逐步推导公式，尚未闭合",
        )
        assertEquals("正在逐步推导公式，尚未闭合", r2)
        assertEquals("", c2)

        val (r3, c3) = splitThinkTags(
            rawContent = "直接给出的答案",
            externalReasoning = "来自 DeepSeek reasoning_content 的思考链",
        )
        assertEquals("来自 DeepSeek reasoning_content 的思考链", r3)
        assertEquals("直接给出的答案", c3)
    }

    @Test
    fun `DeepSeekChatStore persists reasoning chain and thinking duration across disk reload`() {
        val tmpFile = File.createTempFile("deepseek_chat_reasoning_", ".json").apply { deleteOnExit() }
        DeepSeekChatStore.resetForTests()

        val saved = DeepSeekChatStore.saveTurnToFile(
            file = tmpFile,
            threadId = null,
            userText = "解释一下 Kotlin 协程结构化并发",
            assistantText = "结构化并发保证子协程生命周期严格绑定父作用域。",
            modelLabel = "DeepSeek · 深度思考",
            reasoning = "1. 先说明 CoroutineScope 与 Job 父子层级；2. 再举取消传播和异常处理。",
            thinkingDurationMs = 2_400L,
            now = 1_700_000_000_000L,
        )

        val reloaded = DeepSeekChatStore.loadFromFile(tmpFile)
        assertEquals(1, reloaded.size)
        val bot = reloaded.first().messages.last()
        assertEquals(saved.id, reloaded.first().id)
        assertEquals("assistant", bot.role)
        assertTrue(bot.reasoning.contains("CoroutineScope"))
        assertEquals(2_400L, bot.thinkingDurationMs)
    }

    @Test
    fun `VoiceSentenceChunker streams complete Chinese clauses early and strips markdown`() {
        val chunker = VoiceSentenceChunker()
        val first = chunker.consume("**你好**，这是第一句完整的话。这是第二句还没写完")
        assertEquals(1, first.size)
        assertEquals("你好 ，这是第一句完整的话。", first[0])

        val second = chunker.consume("**你好**，这是第一句完整的话。这是第二句还没写完，现在写完了！")
        assertEquals(1, second.size)
        assertEquals("这是第二句还没写完，现在写完了！", second[0])

        val tail = chunker.flushRemainder("**你好**，这是第一句完整的话。这是第二句还没写完，现在写完了！最后一句收尾")
        assertEquals(1, tail.size)
        assertEquals("最后一句收尾", tail[0])
    }
}
