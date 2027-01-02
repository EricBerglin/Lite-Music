package com.bilipure.music.core.ai

import com.bilipure.music.domain.model.BiliVideoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MikuAgentEngineTest {

    @Test
    fun `detectCandidateIntent routes video, music, live, algorithm, nav, and plain Q&A accurately`() {
        assertEquals(MikuAgentToolKind.SEARCH_VIDEOS, MikuAgentEngine.detectCandidateIntent("我想看关于相机摄影布光的教学视频"))
        assertEquals(MikuAgentToolKind.SEARCH_MUSIC, MikuAgentEngine.detectCandidateIntent("帮我放一首适合学习听的纯音乐"))
        assertEquals(MikuAgentToolKind.CHECK_LIVE, MikuAgentEngine.detectCandidateIntent("看看我关注的主播现在谁在直播"))
        assertEquals(MikuAgentToolKind.TUNE_ALGORITHM, MikuAgentEngine.detectCandidateIntent("把推荐算法调一下，多推科技，少推游戏"))
        assertEquals(MikuAgentToolKind.NAVIGATE, MikuAgentEngine.detectCandidateIntent("帮我切换到晴天模式"))
        assertEquals(MikuAgentToolKind.NONE, MikuAgentEngine.detectCandidateIntent("解释一下什么是热力学第二定律"))
    }

    @Test
    fun `buildLocalFallbackPlan parses boost and reduce categories and extracts clean search query`() {
        val algoPlan = MikuAgentEngine.buildLocalFallbackPlan(
            "多推科技和摄影，少推游戏",
            MikuAgentToolKind.TUNE_ALGORITHM,
        )
        assertTrue(algoPlan.boostCategories.contains("科技"))
        assertTrue(algoPlan.boostCategories.contains("摄影"))
        assertTrue(algoPlan.reduceCategories.contains("游戏"))

        val videoPlan = MikuAgentEngine.buildLocalFallbackPlan(
            "请帮我推荐几个关于黑神话悟空深度解析的视频",
            MikuAgentToolKind.SEARCH_VIDEOS,
        )
        assertEquals(1, videoPlan.queries.size)
        assertTrue(videoPlan.queries.first().contains("黑神话悟空"))
    }

    @Test
    fun `rankAndPickVideos deduplicates bvids across queries and prioritizes quality videos`() {
        val q1 = listOf(
            BiliVideoItem(bvid = "BV1a", title = "摄影布光入门", authorName = "UP1", durationSec = 420, viewCount = 85_000L, coverUrl = "https://a.jpg"),
            BiliVideoItem(bvid = "BV1dup", title = "重复视频", authorName = "UP2", durationSec = 300, viewCount = 50_000L, coverUrl = "https://b.jpg"),
        )
        val q2 = listOf(
            BiliVideoItem(bvid = "BV1dup", title = "重复视频", authorName = "UP2", durationSec = 300, viewCount = 50_000L, coverUrl = "https://b.jpg"),
            BiliVideoItem(bvid = "BV1b", title = "夜景人像参数避坑", authorName = "UP3", durationSec = 600, viewCount = 210_000L, coverUrl = "https://c.jpg"),
        )
        val picked = MikuAgentEngine.rankAndPickVideos(listOf(q1, q2), maxCount = 5)
        assertEquals(3, picked.size)
        assertEquals("BV1b", picked.first().bvid)
    }

    @Test
    fun `DeepSeekChatStore persists attached Agent video and action cards across reload`() {
        val tmpFile = File.createTempFile("deepseek_agent_cards_", ".json").apply { deleteOnExit() }
        DeepSeekChatStore.resetForTests()

        val cards = listOf(
            AgentVideoCard(
                bvid = "BV1xx411c7mD",
                title = "《恶魔轮盘赌》游戏原声带",
                authorName = "Wayne_Chi",
                viewCount = 1_169_000L,
                durationSec = 510,
                coverUrl = "https://img.example.com/1.jpg",
            ),
        )
        DeepSeekChatStore.saveTurnToFile(
            file = tmpFile,
            threadId = null,
            userText = "我想看恶魔轮盘赌原声相关视频",
            assistantText = "为你精选了以下高播放相关视频，点击下方卡片即可观看。",
            modelLabel = "DeepSeek · 自动",
            agentSummary = "已全站检索 1 个相关视频 · 点击卡片直达播放",
            videoCards = cards,
            actionChips = listOf(AgentActionChip("open_video_home", "回到推荐流")),
            now = 1_700_000_000_000L,
        )

        val reloaded = DeepSeekChatStore.loadFromFile(tmpFile)
        assertEquals(1, reloaded.size)
        val bot = reloaded.first().messages.last()
        assertEquals(1, bot.videoCards.size)
        assertEquals("BV1xx411c7mD", bot.videoCards.first().bvid)
        assertEquals(1, bot.actionChips.size)
        assertTrue(bot.agentSummary.contains("1 个相关视频"))
    }
}
