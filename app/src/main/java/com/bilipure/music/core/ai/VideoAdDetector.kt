package com.bilipure.music.core.ai

import com.bilipure.music.core.network.asArr
import com.bilipure.music.core.network.asObj
import com.bilipure.music.core.network.asPrim
import com.bilipure.music.domain.model.BiliVideoAiContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

data class VideoAdSegment(
    val startSec: Int,
    val endSec: Int,
    val label: String,
    val confidence: Double,
    val source: String = "DeepSeek AI",
) {
    val stableKey: String get() = "${startSec}_${endSec}"
    val durationSec: Int get() = (endSec - startSec).coerceAtLeast(0)
}

data class VideoAdDetectionResult(
    val bvid: String,
    val segments: List<VideoAdSegment>,
    val usedAi: Boolean,
    val summary: String,
)

/**
 * AI-powered in-video sponsorship / ad segment detector backed by MikuMiku's unified [DeepSeekClient],
 * with a deterministic local heuristic fallback for explicit sponsor chapters and community "空降" cues.
 */
class VideoAdDetector(
    private val deepSeek: DeepSeekClient?,
) {
    private val cacheLock = Any()
    private val cache = LinkedHashMap<String, VideoAdDetectionResult>(64, 0.75f, true)

    fun isAiConfigured(): Boolean = deepSeek?.isConfigured() == true

    fun peekCached(bvid: String): VideoAdDetectionResult? = synchronized(cacheLock) {
        cache[bvid]
    }

    suspend fun detectAdSegments(
        ctx: BiliVideoAiContext,
        forceRefresh: Boolean = false,
    ): VideoAdDetectionResult = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            peekCached(ctx.bvid)?.let { return@withContext it }
        }
        val durationSec = ctx.durationSec.coerceAtLeast(0)
        if (durationSec in 1 until MIN_VIDEO_DURATION_FOR_SCAN_SEC) {
            val empty = VideoAdDetectionResult(
                bvid = ctx.bvid,
                segments = emptyList(),
                usedAi = false,
                summary = "短视频无需跳过广告",
            )
            putCache(ctx.bvid, empty)
            return@withContext empty
        }

        val hasSignals = ctx.subtitles.isNotEmpty() ||
            ctx.chapters.isNotEmpty() ||
            ctx.sampledDanmakus.isNotEmpty() ||
            ctx.topComments.isNotEmpty() ||
            ctx.desc.isNotBlank()

        if (!hasSignals) {
            val empty = VideoAdDetectionResult(
                bvid = ctx.bvid,
                segments = emptyList(),
                usedAi = false,
                summary = "暂无足够字幕/章节信息可供分析",
            )
            return@withContext empty
        }

        val localSegments = detectLocalHeuristicSegments(ctx)

        if (deepSeek == null || !deepSeek.isConfigured()) {
            val result = VideoAdDetectionResult(
                bvid = ctx.bvid,
                segments = localSegments,
                usedAi = false,
                summary = if (localSegments.isNotEmpty()) {
                    "本地规则识别到 ${localSegments.size} 段疑似推广"
                } else {
                    "未配置 DeepSeek API，未发现明确广告章节"
                },
            )
            putCache(ctx.bvid, result)
            return@withContext result
        }

        val evidencePrompt = buildAdEvidencePrompt(ctx)
        val aiJson = withTimeoutOrNull(14_000L) {
            runCatching {
                deepSeek.chatJson(
                    systemPrompt = SYSTEM_PROMPT,
                    userPrompt = evidencePrompt,
                    maxTokens = 480,
                    useCache = !forceRefresh,
                )
            }.getOrNull()
        }

        val aiSegments = if (aiJson != null) {
            parseAndSanitizeAiResponse(aiJson, durationSec)
        } else {
            emptyList()
        }

        val finalSegments = if (aiSegments.isNotEmpty()) {
            aiSegments
        } else {
            localSegments
        }
        val result = VideoAdDetectionResult(
            bvid = ctx.bvid,
            segments = finalSegments,
            usedAi = aiJson != null,
            summary = when {
                aiSegments.isNotEmpty() -> "DeepSeek AI 识别到 ${aiSegments.size} 段广告推广"
                localSegments.isNotEmpty() -> "本地规则识别到 ${localSegments.size} 段广告推广"
                aiJson != null -> "DeepSeek AI 未发现植入广告"
                else -> "AI 分析暂不可用"
            },
        )
        putCache(ctx.bvid, result)
        result
    }

    private fun putCache(bvid: String, result: VideoAdDetectionResult) {
        if (bvid.isBlank()) return
        synchronized(cacheLock) {
            cache[bvid] = result
            while (cache.size > 64) {
                val oldest = cache.keys.firstOrNull() ?: break
                cache.remove(oldest)
            }
        }
    }

    companion object {
        private const val MIN_VIDEO_DURATION_FOR_SCAN_SEC = 45
        private const val MIN_AD_DURATION_SEC = 8
        private const val MIN_CONFIDENCE = 0.65
        private const val MAX_AD_RATIO_OF_VIDEO = 0.55

        private val SPONSOR_CUE_REGEX = Regex(
            """恰饭|金主|广告|赞助|空降|小连招|硬广|软广|推广|商单|带货|蓝链|置顶链接|领券|下单|优惠码|特惠|感谢.*赞助|丝滑|进度条君|广告结束""",
            RegexOption.IGNORE_CASE,
        )
        private val CHAPTER_AD_REGEX = Regex(
            """恰饭|广告|赞助|商业合作|推广|商单|好物推荐|品牌合作|硬广|软广""",
            RegexOption.IGNORE_CASE,
        )
        private val AIRDROP_TIME_REGEX = Regex(
            """(?:空降|跳过|广告结束|正片开始|指路)[^\d]{0,8}(\d{1,2})[:：](\d{2})""",
        )

        private val SYSTEM_PROMPT = """
你是专业的 B 站视频「恰饭广告 / 商业植入」时间段识别引擎。
请根据下方视频的真实字幕逐字稿、章节、弹幕线索、热评和简介，精准定位视频中的【付费推广 / 恰饭口播 / 品牌硬广 / 带货软广】时间段。

严格规则：
1. 只标注高置信度的商业广告/恰饭/口播推广片段（例如突然切入品牌产品介绍、引导点击评论区置顶蓝链/领券购买、弹幕刷“恰饭/丝滑小连招/感谢金主/空降”的区域）。
2. 如果整个视频本身就是产品评测、开箱、对比、横评或教程，绝对不要把整期视频标为广告；仅标出其中独立插播的无关赞助口播。
3. 不要把正常片头片尾、单纯求三连/点赞投币收藏、或剧情幽默标为广告。
4. 若无法确定或视频没有广告，直接返回空数组 `{"ads":[]}`，宁缺毋滥。
5. 严格只输出 JSON，不要输出任何额外解释：
{"ads":[{"start_sec":85,"end_sec":142,"label":"简短品牌或推广名(8字内)","confidence":0.92}]}
        """.trimIndent()

        internal fun buildAdEvidencePrompt(ctx: BiliVideoAiContext): String = buildString {
            appendLine("【视频基础信息】")
            appendLine("标题：${ctx.title}")
            if (ctx.authorName.isNotBlank()) appendLine("UP主：${ctx.authorName}")
            if (ctx.durationSec > 0) appendLine("总时长：${ctx.durationSec}秒（${ctx.formatTimestamp(ctx.durationSec)}）")
            if (ctx.desc.isNotBlank()) appendLine("简介：${ctx.desc.replace("\n", " ").take(320)}")

            if (ctx.chapters.isNotEmpty()) {
                appendLine("\n【章节时间轴】")
                ctx.chapters.take(24).forEach { ch ->
                    appendLine("[${ch.timestampSec}s / ${ctx.formatTimestamp(ch.timestampSec)}] ${ch.title}")
                }
            }

            // Prioritize sponsor/airdrop cue danmakus first so AI sees exact community timestamps!
            val cueDanmakus = ctx.sampledDanmakus.filter { (_, text) -> SPONSOR_CUE_REGEX.containsMatchIn(text) }
            if (cueDanmakus.isNotEmpty()) {
                appendLine("\n【疑似恰饭/空降弹幕线索】")
                cueDanmakus.take(24).forEach { (sec, text) ->
                    appendLine("[${sec}s / ${ctx.formatTimestamp(sec)}] $text")
                }
            } else if (ctx.sampledDanmakus.isNotEmpty()) {
                appendLine("\n【弹幕时间点采样】")
                ctx.sampledDanmakus.take(20).forEach { (sec, text) ->
                    appendLine("[${sec}s / ${ctx.formatTimestamp(sec)}] $text")
                }
            }

            val relevantComments = ctx.topComments.filter { c ->
                SPONSOR_CUE_REGEX.containsMatchIn(c) || AIRDROP_TIME_REGEX.containsMatchIn(c)
            }
            if (relevantComments.isNotEmpty()) {
                appendLine("\n【评论区空降/恰饭线索】")
                relevantComments.take(6).forEachIndexed { idx, c ->
                    appendLine("${idx + 1}. ${c.replace("\n", " ").take(140)}")
                }
            }

            if (ctx.subtitles.isNotEmpty()) {
                appendLine("\n【带秒数时间戳的字幕逐字稿】")
                val maxChars = 4800
                val sb = StringBuilder()
                val step = if (ctx.subtitles.size > 180) (ctx.subtitles.size / 150).coerceAtLeast(1) else 1
                var lastStampSec = -999
                var idx = 0
                while (idx < ctx.subtitles.size && sb.length < maxChars) {
                    val line = ctx.subtitles[idx]
                    val sec = line.fromSec.toInt().coerceAtLeast(0)
                    if (sec - lastStampSec >= 12 || idx == 0) {
                        sb.append('[').append(sec).append("s] ")
                        lastStampSec = sec
                    }
                    sb.append(line.content).append(' ')
                    idx += step
                }
                appendLine(sb.toString().trim())
            }
        }

        internal fun parseAndSanitizeAiResponse(
            obj: JsonObject,
            durationSec: Int,
        ): List<VideoAdSegment> {
            val rawAds = obj["ads"].asArr().orEmpty().mapNotNull { el ->
                val item = el.asObj() ?: return@mapNotNull null
                val start = item["start_sec"]?.asPrim()?.intOrNull
                    ?: item["startSec"]?.asPrim()?.intOrNull
                    ?: item["start"]?.asPrim()?.intOrNull
                    ?: return@mapNotNull null
                val end = item["end_sec"]?.asPrim()?.intOrNull
                    ?: item["endSec"]?.asPrim()?.intOrNull
                    ?: item["end"]?.asPrim()?.intOrNull
                    ?: return@mapNotNull null
                val confidence = item["confidence"]?.asPrim()?.doubleOrNull ?: 0.8
                val label = item["label"]?.asPrim()?.contentOrNull?.trim()
                    .orEmpty()
                    .ifBlank { "口播推广" }
                    .take(16)
                VideoAdSegment(
                    startSec = start,
                    endSec = end,
                    label = label,
                    confidence = confidence.coerceIn(0.0, 1.0),
                    source = "DeepSeek AI",
                )
            }
            return sanitizeSegments(rawAds, durationSec)
        }

        internal fun sanitizeSegments(
            raw: List<VideoAdSegment>,
            durationSec: Int,
        ): List<VideoAdSegment> {
            if (raw.isEmpty()) return emptyList()
            val maxBound = if (durationSec > 0) durationSec else Int.MAX_VALUE
            val valid = raw.mapNotNull { seg ->
                if (seg.confidence < MIN_CONFIDENCE) return@mapNotNull null
                val start = seg.startSec.coerceIn(0, maxBound)
                val end = seg.endSec.coerceIn(0, maxBound)
                val len = end - start
                if (len < MIN_AD_DURATION_SEC) return@mapNotNull null
                if (durationSec > 0 && len.toDouble() / durationSec.toDouble() > MAX_AD_RATIO_OF_VIDEO) {
                    return@mapNotNull null
                }
                seg.copy(startSec = start, endSec = end)
            }.sortedBy { it.startSec }

            if (valid.isEmpty()) return emptyList()

            // Merge overlapping or nearly touching segments (gap <= 4s)
            val merged = mutableListOf<VideoAdSegment>()
            for (seg in valid) {
                val prev = merged.lastOrNull()
                if (prev != null && seg.startSec <= prev.endSec + 4) {
                    val combinedEnd = maxOf(prev.endSec, seg.endSec)
                    if (durationSec <= 0 || (combinedEnd - prev.startSec).toDouble() / durationSec <= MAX_AD_RATIO_OF_VIDEO) {
                        merged[merged.lastIndex] = prev.copy(
                            endSec = combinedEnd,
                            confidence = maxOf(prev.confidence, seg.confidence),
                        )
                    }
                } else {
                    merged += seg
                }
            }
            return merged.take(4)
        }

        internal fun detectLocalHeuristicSegments(ctx: BiliVideoAiContext): List<VideoAdSegment> {
            val durationSec = ctx.durationSec.coerceAtLeast(0)
            val found = mutableListOf<VideoAdSegment>()

            // 1. Explicit creator/outline chapter labeled as ad / sponsor
            val sortedChapters = ctx.chapters.sortedBy { it.timestampSec }
            sortedChapters.forEachIndexed { idx, ch ->
                if (CHAPTER_AD_REGEX.containsMatchIn(ch.title)) {
                    val start = ch.timestampSec.coerceAtLeast(0)
                    val nextStart = sortedChapters.getOrNull(idx + 1)?.timestampSec
                        ?: if (durationSec > start) minOf(durationSec, start + 90) else start + 60
                    if (nextStart - start >= MIN_AD_DURATION_SEC) {
                        found += VideoAdSegment(
                            startSec = start,
                            endSec = nextStart,
                            label = ch.title.take(12).ifBlank { "章节推广" },
                            confidence = 0.85,
                            source = "章节识别",
                        )
                    }
                }
            }

            // 2. High-signal community "空降 MM:SS" target paired with sponsor danmaku spike right before it
            if (found.isEmpty()) {
                val sponsorDanmakuTimes = ctx.sampledDanmakus
                    .filter { (_, txt) -> SPONSOR_CUE_REGEX.containsMatchIn(txt) }
                    .map { it.first }
                    .sorted()
                val airdropTargets = (ctx.topComments + ctx.sampledDanmakus.map { it.second })
                    .flatMap { text ->
                        AIRDROP_TIME_REGEX.findAll(text).mapNotNull { m ->
                            val min = m.groupValues.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
                            val sec = m.groupValues.getOrNull(2)?.toIntOrNull() ?: return@mapNotNull null
                            if (sec in 0..59) min * 60 + sec else null
                        }.toList()
                    }
                    .filter { t -> durationSec <= 0 || t in 15 until durationSec }
                for (targetSec in airdropTargets.distinct()) {
                    val matchingCue = sponsorDanmakuTimes.lastOrNull { cueSec ->
                        cueSec in (targetSec - 150)..(targetSec - 10)
                    }
                    if (matchingCue != null) {
                        found += VideoAdSegment(
                            startSec = matchingCue,
                            endSec = targetSec,
                            label = "疑似恰饭推广",
                            confidence = 0.74,
                            source = "弹幕空降识别",
                        )
                        break
                    }
                }
            }

            return sanitizeSegments(found, durationSec)
        }
    }
}
