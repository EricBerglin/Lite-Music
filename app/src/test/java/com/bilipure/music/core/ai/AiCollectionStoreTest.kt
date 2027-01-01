package com.bilipure.music.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AiCollectionStoreTest {

    @Test
    fun `separates short analysis and long summary for the same video and persists DeepSeek follow-up turns`() {
        val tmpFile = File.createTempFile("ai_collection_test_", ".json").apply { deleteOnExit() }
        AiCollectionStore.resetForTests()

        val analysis = AiCollectionStore.saveOrUpdateToFile(
            file = tmpFile,
            kind = AiCollectionKind.ANALYSIS,
            sourceId = "BV1xx411c7mD",
            title = "Kotlin Coroutines 实战进阶",
            authorName = "Android 架构师",
            content = "简短分析：围绕结构化并发与取消传播拆解了 3 个实战常见坑。",
            contextBrief = "分区：科技数码；简介：协程取消与异常传播",
            modelLabel = "DeepSeek · V4 Flash",
            nowMs = 1_000_000L,
        )

        val summary = AiCollectionStore.saveOrUpdateToFile(
            file = tmpFile,
            kind = AiCollectionKind.SUMMARY,
            sourceId = "BV1xx411c7mD",
            title = "Kotlin Coroutines 实战进阶",
            authorName = "Android 架构师",
            content = "一、核心主旨……\n二、详细拆解（500字长文）……\n三、实战清单……",
            contextBrief = "分区：科技数码；字幕节选：CancellationException 不应被 runCatching 吞掉",
            modelLabel = "DeepSeek · V4 Pro",
            nowMs = 1_001_000L,
        )

        // Same video MUST keep AI Analysis and AI Summary as two separate records!
        val all = AiCollectionStore.records.value
        assertEquals(2, all.size)
        assertEquals(1, all.count { it.kind == AiCollectionKind.ANALYSIS })
        assertEquals(1, all.count { it.kind == AiCollectionKind.SUMMARY })

        // Appending multi-turn DeepSeek follow-up to the saved summary persists cleanly
        val updated = AiCollectionStore.appendFollowUpTurnToFile(
            file = tmpFile,
            recordId = summary.id,
            userQuestion = "runCatching 吞掉 CancellationException 怎么改最简洁？",
            assistantReply = "建议在 catch (e: CancellationException) 时直接 throw e，或使用专用的 runSuspendCatching 包装函数。",
            nowMs = 1_002_000L,
        )
        assertNotNull(updated)
        assertEquals(2, updated!!.followUps.size)
        assertEquals("user", updated.followUps[0].role)
        assertEquals("assistant", updated.followUps[1].role)

        // Reload from disk JSON and verify full round-trip fidelity
        val reloaded = AiCollectionStore.loadFromFile(tmpFile)
        assertEquals(2, reloaded.size)
        val reloadedSummary = reloaded.first { it.id == summary.id }
        val reloadedAnalysis = reloaded.first { it.id == analysis.id }
        assertEquals(AiCollectionKind.SUMMARY, reloadedSummary.kind)
        assertEquals(AiCollectionKind.ANALYSIS, reloadedAnalysis.kind)
        assertEquals(2, reloadedSummary.followUps.size)
        assertTrue(reloadedSummary.followUps[1].content.contains("CancellationException"))
    }
}
