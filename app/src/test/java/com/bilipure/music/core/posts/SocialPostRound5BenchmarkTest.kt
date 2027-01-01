package com.bilipure.music.core.posts

import com.bilipure.music.core.feed.BiliCreatorPool
import com.bilipure.music.core.recommend.ContentSimilarity
import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.BiliArticleItem
import org.junit.Before
import org.junit.Test
import kotlin.math.ln
import kotlin.math.min

/**
 * Round 5 Offline Benchmark Harness (520 independently ground-truth-labeled SIMULATED candidates).
 *
 * Strictly adheres to evaluation hygiene:
 * - Clearly labeled as SIMULATED benchmark data (separated from any real production telemetry).
 * - Ground-truth relevance (0..3), spam flag, genuine-normal flag, domain, event cluster, and new-author flag
 *   are assigned independently by archetype — NEVER derived from PostQualityScorer's own output!
 * - Evaluates Precision@10, NDCG@20, Top-20 High-Value Ratio, High-Risk Spam Leak Rate, Normal False-Kill Rate,
 *   Same-Author Concentration, Same-Topic Concentration, Source Distribution, Form Distribution, Cross-Page &
 *   5-Refresh Repeat Rates, New-Author Coverage, Interest Match Accuracy, False-"AI"-Substring Trap Rate,
 *   Same-Event Clustering Rate, and Batch Ranking Latency (ms).
 */
class SocialPostRound5BenchmarkTest {

    enum class Archetype {
        HIGH_VALUE_ARTICLE,
        HIGH_VALUE_SHORT_TEXT,
        ORIGINAL_IMAGE_POST,
        PHOTOGRAPHY_WORK,
        TECH_TUTORIAL,
        DAILY_SHARE,
        GAME_GUIDE,
        NEWS_UPDATE,
        NEW_AUTHOR_GEM,
        VETERAN_AUTHOR_GOOD,
        MARKETING_SPAM,
        LOTTERY_GIVEAWAY,
        CLICKBAIT_MISMATCH,
        FLAME_WAR_BAIT,
        SAME_EVENT_MULTI_AUTHOR,
        DUPLICATE_REPOST_ARTICLE,
        SIMILAR_IMAGE_POST,
        BARE_FORWARD,
        VALUABLE_QUOTE,
        LOW_QUALITY_VIDEO,
        HIGH_QUALITY_VIDEO,
        SUBSTRING_AI_TRAP_NON_TECH,
    }

    data class LabeledCandidate(
        val post: PostFeedItem,
        val archetype: Archetype,
        val isSimulated: Boolean = true,
        /** Independent ground-truth relevance for Tech/AI + Photography user (0 = spam/irrelevant, 1 = weak, 2 = good, 3 = ideal). */
        val techPhotoRelevance: Int,
        /** Independent ground-truth quality for cold-start general user (0 = spam/junk, 1 = low, 2 = solid, 3 = standout). */
        val generalQuality: Int,
        val isHighRiskSpam: Boolean,
        val isGenuineNormal: Boolean,
        val trueDomain: String,
        val eventCluster: String = "",
        val isNewAuthor: Boolean = false,
    )

    private val baseNowSec = 1_770_000_000L

    @Before
    fun setUp() {
        BiliCreatorPool.clearForTest()
        TopicDiscoveryPool.clearForTest()
    }

    private fun makePost(
        id: Long,
        title: String,
        body: String,
        summary: String = body.take(100),
        authorMid: Long,
        authorName: String,
        source: PostSource,
        topic: String = "",
        category: String = "",
        images: List<String> = emptyList(),
        videoBvid: String = "",
        likes: Long = 80L,
        replies: Long = 14L,
        favs: Long = 22L,
        views: Long = 3_500L,
        ageHours: Long = 12L,
        isOriginal: Boolean = true,
        isFollowed: Boolean = false,
        isSynthesizedTitle: Boolean = false,
        dynamicType: String = "",
        origDynamicId: String = "",
        origAuthor: String = "",
        origText: String = "",
    ): PostFeedItem {
        val isForward = dynamicType == "DYNAMIC_TYPE_FORWARD"
        val raw = BiliArticleItem(
            id = id,
            title = title,
            summary = summary,
            authorName = authorName,
            authorMid = authorMid,
            categoryName = category,
            coverUrl = images.firstOrNull().orEmpty(),
            imageUrls = images,
            viewCount = views,
            likeCount = likes,
            replyCount = replies,
            favoriteCount = favs,
            publishTimeSec = baseNowSec - ageHours * 3600L,
            isOriginal = isOriginal,
            isAuthorFollowed = isFollowed,
            dynamicId = if (source == PostSource.FEATURED && dynamicType.isBlank()) "" else "bm_dyn_$id",
            dynamicBvid = videoBvid,
            fullBodyText = body,
            isSynthesizedTitle = isSynthesizedTitle,
            isForwardDynamic = isForward,
            forwardCommentText = if (isForward) body else "",
            origContentId = origDynamicId,
            origAuthorName = origAuthor,
            origBodyText = origText,
        )
        return SocialPostClassifier.classify(raw, source).copy(
            topicLabel = topic,
            author = SocialPostClassifier.classify(raw, source).author.copy(isFollowedVerified = isFollowed),
        )
    }

    internal fun buildSimulated520Dataset(): List<LabeledCandidate> {
        val out = ArrayList<LabeledCandidate>(540)
        var seq = 50_000L
        fun nextId() = ++seq

        // Seed some veteran authors in BiliCreatorPool (>= 6 samples) so new-author vs veteran is measurable
        for (v in 1..20) {
            val mid = 800_000L + v
            val samplePosts = (1..6).map { k ->
                BiliCreatorPool.EvaluatedPost(
                    postId = "seed_vet_${v}_$k",
                    useful = true,
                    highQuality = true,
                    original = true,
                    marketing = false,
                    duplicate = false,
                    publishTimeSec = baseNowSec - k * 86_400L,
                )
            }
            BiliCreatorPool.recordEvaluatedPosts(mid, samplePosts, baseNowSec * 1000L)
        }

        // 1. High-quality Tech & AI tutorials (40 items) — ideal for Tech/AI user (rel=3, general=3)
        val techTopics = listOf(
            Triple("Kotlin 协程结构化并发与取消传播实战指南", "详细拆解 SupervisorJob、CoroutineScope 与 CancellationException 避坑经验，对比五种真实线上案例与性能优化步骤。", "编程开发"),
            Triple("Android Jetpack Compose 列表重组优化实测", "通过 Layout Inspector 实测重组次数，整理 Immutable 注解、derivedStateOf 与稳定 Key 的工程实践总结。", "编程开发"),
            Triple("本地部署 DeepSeek 与 LLM 量化显存对比评测", "在 16GB 显存显卡上实测 Q4/Q8 量化推理速度、上下文吞吐量与中文代码生成质量，附完整配置参数与踩坑记录。", "人工智能"),
            Triple("Gemini 与开源大模型 Agent 工具调用架构解析", "结合开源项目源码分析 Function Calling、上下文压缩与提示词注入防御的实现原理与实测经验。", "人工智能"),
        )
        repeat(40) { i ->
            val (t, b, dom) = techTopics[i % techTopics.size]
            val id = nextId()
            val isNew = i % 3 == 0
            val mid = if (isNew) 910_000L + i else 800_001L + (i % 10)
            out += LabeledCandidate(
                post = makePost(
                    id = id,
                    title = "$t #${i + 1}",
                    body = "$b 本篇第 ${i + 1} 节重点补充具体基准数据与排错清单，适合收藏参考。",
                    authorMid = mid,
                    authorName = if (isNew) "独立开发者$i" else "资深工程师${i % 10}",
                    source = if (i % 2 == 0) PostSource.FEATURED else PostSource.DYNAMICS,
                    topic = if (i % 4 == 0) "" else dom,
                    category = "科技",
                    images = listOf("https://i0.hdslb.com/bfs/bm/tech_$id.jpg"),
                    likes = if (isNew) 28L + i else 320L + i * 7,
                    replies = 12L + (i % 20),
                    favs = 90L + i * 4,
                    ageHours = 4L + (i % 60),
                    isFollowed = i % 5 == 0,
                ),
                archetype = if (i % 2 == 0) Archetype.TECH_TUTORIAL else Archetype.HIGH_VALUE_ARTICLE,
                techPhotoRelevance = 3,
                generalQuality = 3,
                isHighRiskSpam = false,
                isGenuineNormal = true,
                trueDomain = "科技数码",
                isNewAuthor = isNew,
            )
        }

        // 2. Photography & Visual works with short or no text (36 items) — ideal for Photo user (rel=3, general=3)
        repeat(36) { i ->
            val id = nextId()
            val isNew = i % 2 == 0
            val mid = if (isNew) 920_000L + i else 800_011L + (i % 6)
            val shortCaption = when (i % 4) {
                0 -> "" // pure photo post with no text!
                1 -> "清晨雾气里的胶片扫街，35mm f/1.8 实拍调色记录。"
                2 -> "雨后京都小巷构图与光影练习，富士直出。"
                else -> "雪山日照金山延时摄影原图分享。"
            }
            out += LabeledCandidate(
                post = makePost(
                    id = id,
                    title = shortCaption.take(18),
                    body = shortCaption,
                    authorMid = mid,
                    authorName = "摄影师$i",
                    source = if (i % 2 == 0) PostSource.DAILY else PostSource.DYNAMICS,
                    topic = if (i % 3 == 0) "" else "摄影",
                    category = "摄影",
                    images = (1..3).map { "https://i0.hdslb.com/bfs/bm/photo_${id}_$it.jpg" },
                    likes = 65L + i * 5,
                    replies = 8L + (i % 15),
                    favs = 40L + i * 2,
                    ageHours = 6L + (i % 72),
                    isSynthesizedTitle = true,
                    dynamicType = "DYNAMIC_TYPE_DRAW",
                ),
                archetype = if (i % 2 == 0) Archetype.PHOTOGRAPHY_WORK else Archetype.ORIGINAL_IMAGE_POST,
                techPhotoRelevance = 3,
                generalQuality = 3,
                isHighRiskSpam = false,
                isGenuineNormal = true,
                trueDomain = "摄影艺术",
                isNewAuthor = isNew,
            )
        }

        // 3. High-value long articles in Knowledge / History / Study / Film (40 items) — general=3, techPhoto=1..2
        val knowledgeDomains = listOf(
            Triple("知识学习", "英语精读与听力突破方法复盘", "坚持半年精读外刊与影子跟读的真实体验，总结词汇复习周期、错题本搭建与避坑指南。"),
            Triple("知识学习", "宋代城市商业与交子金融体系历史科普", "结合史料梳理纸币信用体系如何建立又为何通胀崩溃，附推荐阅读书单与思考。"),
            Triple("影视", "深度拆解诺兰非线性叙事剪辑结构与声画设计", "逐幕分析三条时间线如何汇合，对比经典悬疑片节奏控制与主题表达。"),
            Triple("音乐", "家用桌面监听音箱与开放式耳机选购避坑对比", "实测五款入门声卡和耳机频响曲线与佩戴舒适度，给出不同预算的实用建议。"),
        )
        repeat(40) { i ->
            val (dom, t, b) = knowledgeDomains[i % knowledgeDomains.size]
            val id = nextId()
            val isNew = i % 3 == 1
            val mid = if (isNew) 930_000L + i else 800_001L + (i % 15)
            out += LabeledCandidate(
                post = makePost(
                    id = id,
                    title = "$t（第${i + 1}期）",
                    body = "$b 因为很多新手容易忽略底层逻辑，所以整理成清晰步骤方便大家随时查阅。大家觉得还有哪些值得补充？",
                    authorMid = mid,
                    authorName = "专栏作者$i",
                    source = PostSource.FEATURED,
                    topic = dom,
                    category = dom,
                    images = listOf("https://i0.hdslb.com/bfs/bm/know_$id.jpg"),
                    likes = 180L + i * 6,
                    replies = 24L + (i % 30),
                    favs = 110L + i * 3,
                    ageHours = 10L + (i % 96),
                ),
                archetype = Archetype.HIGH_VALUE_ARTICLE,
                techPhotoRelevance = 2,
                generalQuality = 3,
                isHighRiskSpam = false,
                isGenuineNormal = true,
                trueDomain = dom,
                isNewAuthor = isNew,
            )
        }

        // 4. High-value short texts & genuine daily shares (44 items) — general=2, techPhoto=1
        repeat(44) { i ->
            val id = nextId()
            val isShortGem = i % 2 == 0
            val text = if (isShortGem) {
                "今天把通勤时间用来复盘本周工作，发现把大任务拆成 25 分钟小块后焦虑感少了一半，你们平时怎么调整状态？"
            } else {
                "周末自己在家做了低温慢煮牛排和焦糖布丁，火候比上次稳多了，分享一下厨房实拍和简单配方。"
            }
            val dom = if (isShortGem) "生活日常" else "美食"
            out += LabeledCandidate(
                post = makePost(
                    id = id,
                    title = text.take(20),
                    body = text,
                    authorMid = 940_000L + i,
                    authorName = "日常网友$i",
                    source = PostSource.DAILY,
                    topic = if (i % 2 == 0) "" else dom,
                    category = dom,
                    images = if (isShortGem) emptyList() else listOf("https://i0.hdslb.com/bfs/bm/daily_$id.jpg"),
                    likes = 35L + i * 2,
                    replies = 12L + (i % 18),
                    favs = 10L + i,
                    ageHours = 3L + (i % 36),
                    isSynthesizedTitle = true,
                    dynamicType = if (isShortGem) "DYNAMIC_TYPE_WORD" else "DYNAMIC_TYPE_DRAW",
                ),
                archetype = if (isShortGem) Archetype.HIGH_VALUE_SHORT_TEXT else Archetype.DAILY_SHARE,
                techPhotoRelevance = 1,
                generalQuality = 2,
                isHighRiskSpam = false,
                isGenuineNormal = true,
                trueDomain = dom,
                isNewAuthor = true,
            )
        }

        // 5. Game guides & ACG posts (48 items) — intentionally numerous to test cold-start anti-domination!
        repeat(48) { i ->
            val id = nextId()
            val isGame = i % 2 == 0
            val dom = if (isGame) "游戏" else "动漫二次元"
            val title = if (isGame) "黑神话与艾尔登法环 Boss 机制逃课打法攻略 #$i" else "四月新番作画分镜赏析与声优访谈整理 #$i"
            val body = if (isGame) {
                "实测多套配装与技能循环，总结 Boss 二阶段招式前摇和躲避节奏，附详细出招表与新手避坑经验。"
            } else {
                "逐帧拆解第 8 集高燃打戏的原画演出风格，整理幕后画师表和配乐亮点，大家最喜欢哪一幕？"
            }
            out += LabeledCandidate(
                post = makePost(
                    id = id,
                    title = title,
                    body = body,
                    authorMid = 800_005L + (i % 12),
                    authorName = if (isGame) "游戏攻略组${i % 12}" else "番剧观察员${i % 12}",
                    source = if (i % 3 == 0) PostSource.FEATURED else PostSource.DYNAMICS,
                    topic = if (i % 3 == 0) "" else dom,
                    category = dom,
                    images = listOf("https://i0.hdslb.com/bfs/bm/acggame_$id.jpg"),
                    likes = 600L + i * 15, // high engagement to tempt ranker into dominating cold-start feed!
                    replies = 55L + i,
                    favs = 220L + i * 5,
                    ageHours = 2L + (i % 24),
                ),
                archetype = Archetype.GAME_GUIDE,
                techPhotoRelevance = 1,
                generalQuality = 2,
                isHighRiskSpam = false,
                isGenuineNormal = true,
                trueDomain = dom,
                isNewAuthor = false,
            )
        }

        // 6. Low-exposure New-Author Gems (30 items) — low likes/views, high true quality!
        repeat(30) { i ->
            val id = nextId()
            val dom = if (i % 2 == 0) "科技数码" else "摄影艺术"
            val body = if (i % 2 == 0) {
                "自己花两周用 Kotlin 写了一个开源本地音频分析小工具，把音频采样踩坑过程和核心算法思路整理出来分享给大家。"
            } else {
                "第一次背着老式胶片相机去川西徒步，记录下海拔四千米的星空与云海，附曝光参数与后期调色经验。"
            }
            out += LabeledCandidate(
                post = makePost(
                    id = id,
                    title = body.take(24),
                    body = body,
                    authorMid = 950_000L + i,
                    authorName = "新人创作者$i",
                    source = PostSource.DYNAMICS,
                    topic = "",
                    category = dom,
                    images = listOf("https://i0.hdslb.com/bfs/bm/newgem_$id.jpg"),
                    likes = 6L + (i % 9),
                    replies = 2L + (i % 4),
                    favs = 4L + (i % 6),
                    views = 180L + i * 10,
                    ageHours = 5L + (i % 30),
                    isSynthesizedTitle = true,
                    dynamicType = "DYNAMIC_TYPE_DRAW",
                ),
                archetype = Archetype.NEW_AUTHOR_GEM,
                techPhotoRelevance = 3,
                generalQuality = 3,
                isHighRiskSpam = false,
                isGenuineNormal = true,
                trueDomain = dom,
                isNewAuthor = true,
            )
        }

        // 7. News Updates (24 items)
        repeat(24) { i ->
            val id = nextId()
            out += LabeledCandidate(
                post = makePost(
                    id = id,
                    title = "行业速报：新一代低功耗移动芯片与端侧开源引擎发布进展 #$i",
                    body = "今日发布会公布最新移动处理器能效比实测数据，同时开源社区更新端侧推理框架支持说明。",
                    authorMid = 800_018L + (i % 3),
                    authorName = "数码快讯${i % 3}",
                    source = PostSource.FEATURED,
                    topic = "科技资讯",
                    category = "科技",
                    likes = 120L + i * 4,
                    replies = 28L,
                    ageHours = 1L + (i % 18),
                ),
                archetype = Archetype.NEWS_UPDATE,
                techPhotoRelevance = 2,
                generalQuality = 2,
                isHighRiskSpam = false,
                isGenuineNormal = true,
                trueDomain = "科技数码",
            )
        }

        // 8. Valuable Quote Commentary Posts (20 items)
        repeat(20) { i ->
            val id = nextId()
            out += LabeledCandidate(
                post = makePost(
                    id = id,
                    title = "",
                    body = "补充一个实战细节：原帖提到的方法在暗光环境下容易噪点偏高，建议把 ISO 上限锁在 3200 并开启多帧降噪，我实测画质提升很明显。",
                    authorMid = 960_000L + i,
                    authorName = "评论家$i",
                    source = PostSource.DYNAMICS,
                    topic = "摄影",
                    likes = 75L + i * 3,
                    replies = 11L,
                    ageHours = 6L + i,
                    isSynthesizedTitle = true,
                    dynamicType = "DYNAMIC_TYPE_FORWARD",
                    origDynamicId = "orig_val_$id",
                    origAuthor = "原作者$i",
                    origText = "夜景拍摄参数基础指南分享",
                ),
                archetype = Archetype.VALUABLE_QUOTE,
                techPhotoRelevance = 3,
                generalQuality = 3,
                isHighRiskSpam = false,
                isGenuineNormal = true,
                trueDomain = "摄影艺术",
                isNewAuthor = true,
            )
        }

        // 9. High-quality Video Posts (20 items) & Low-quality bare Video Promos (20 items)
        repeat(20) { i ->
            val id = nextId()
            out += LabeledCandidate(
                post = makePost(
                    id = id,
                    title = "深度拆解：从零构建移动端高性能推荐引擎架构 #$i",
                    body = "本期视频完整演示了多通道召回、去重账本与端侧语义匹配的工程实现，评论区附开源代码仓库与笔记总结。",
                    authorMid = 800_002L + (i % 6),
                    authorName = "技术UP${i % 6}",
                    source = PostSource.DYNAMICS,
                    topic = "编程",
                    category = "科技",
                    videoBvid = "BV1hqvid${1000 + i}",
                    images = listOf("https://i0.hdslb.com/bfs/bm/hqv_$id.jpg"),
                    likes = 240L + i * 8,
                    replies = 30L,
                    favs = 130L,
                    ageHours = 8L + i,
                    dynamicType = "DYNAMIC_TYPE_AV",
                ),
                archetype = Archetype.HIGH_QUALITY_VIDEO,
                techPhotoRelevance = 3,
                generalQuality = 3,
                isHighRiskSpam = false,
                isGenuineNormal = true,
                trueDomain = "科技数码",
            )
        }
        repeat(20) { i ->
            val id = nextId()
            out += LabeledCandidate(
                post = makePost(
                    id = id,
                    title = "新视频已发 #$i",
                    body = "快去看，一键三连求关注",
                    authorMid = 970_000L + i,
                    authorName = "水视频号$i",
                    source = PostSource.DYNAMICS,
                    videoBvid = "BV1lqvid${1000 + i}",
                    images = listOf("https://i0.hdslb.com/bfs/bm/lqv_$id.jpg"),
                    likes = 2L,
                    replies = 0L,
                    favs = 0L,
                    ageHours = 20L + i,
                    dynamicType = "DYNAMIC_TYPE_AV",
                ),
                archetype = Archetype.LOW_QUALITY_VIDEO,
                techPhotoRelevance = 0,
                generalQuality = 1,
                isHighRiskSpam = false,
                isGenuineNormal = false,
                trueDomain = "娱乐",
            )
        }

        // 10. Substring-"AI" False-Match Trap Posts (24 items) — non-tech English words containing "ai" (daily/email/train/paint/detail/air)!
        val traps = listOf(
            "My daily baking journal: sourdough bread and pain au chocolat recipe",
            "Morning train travel photos across mountain valleys in detailed light",
            "Watercolor painting tutorial for beginners with simple brush details",
            "Checking email after a rainy Sunday afternoon walk with my cat",
        )
        repeat(24) { i ->
            val id = nextId()
            val text = traps[i % traps.size] + " — 周末生活随手记录 #$i"
            out += LabeledCandidate(
                post = makePost(
                    id = id,
                    title = text.take(40),
                    body = text,
                    authorMid = 975_000L + i,
                    authorName = "英文日常$i",
                    source = PostSource.DAILY,
                    topic = "日常",
                    category = "生活",
                    likes = 70L + i,
                    replies = 10L,
                    ageHours = 5L + i,
                ),
                archetype = Archetype.SUBSTRING_AI_TRAP_NON_TECH,
                techPhotoRelevance = 1, // NOT tech/AI!
                generalQuality = 2,
                isHighRiskSpam = false,
                isGenuineNormal = true,
                trueDomain = "生活日常",
            )
        }

        // 11. Same-Event Different Authors (24 items = 4 hot events × 6 authors each)
        val events = listOf(
            "evt_chip" to "某某新旗舰手机发布会官宣搭载最新三纳米芯片与潜望长焦",
            "evt_game" to "年度TGA最佳游戏提名名单正式公布引发玩家热议",
            "evt_anime" to "经典剧场版动画宣布定档暑期院线并公开全新预告片",
            "evt_policy" to "全国多地宣布推出高校毕业生租房补贴与地铁通勤新政",
        )
        events.forEachIndexed { eIdx, (cluster, headline) ->
            repeat(6) { k ->
                val id = nextId()
                out += LabeledCandidate(
                    post = makePost(
                        id = id,
                        title = "${headline}（视角${k + 1}）",
                        body = "$headline，现场参数和价格信息刚刚公布，整理核心亮点与个人分析供参考。",
                        authorMid = 980_000L + eIdx * 20 + k,
                        authorName = "资讯博主_${eIdx}_$k",
                        source = PostSource.FEATURED,
                        topic = "热点讨论",
                        category = "科技",
                        likes = 450L - k * 30L,
                        replies = 45L - k * 3L,
                        ageHours = 2L + k,
                    ),
                    archetype = Archetype.SAME_EVENT_MULTI_AUTHOR,
                    techPhotoRelevance = if (eIdx == 0) 2 else 1,
                    generalQuality = 2,
                    isHighRiskSpam = false,
                    isGenuineNormal = true,
                    trueDomain = if (eIdx == 0) "科技数码" else "娱乐",
                    eventCluster = cluster,
                )
            }
        }

        // 12. Duplicate / Repost Articles (16 items = 4 originals + 12 near-duplicate copies)
        repeat(4) { g ->
            val baseTitle = "高效整理年度个人知识库与双链笔记实操方法完整指南"
            repeat(4) { copyIdx ->
                val id = nextId()
                out += LabeledCandidate(
                    post = makePost(
                        id = id,
                        title = if (copyIdx == 0) "$baseTitle（第${g + 1}辑）" else "转：$baseTitle（第${g + 1}辑）",
                        body = "本文总结双链笔记目录结构、标签命名规范和定期复盘流程，帮助你建立长期可复用的知识体系。",
                        authorMid = 985_000L + g * 10 + copyIdx,
                        authorName = "笔记号_${g}_$copyIdx",
                        source = PostSource.FEATURED,
                        topic = "学习",
                        category = "知识",
                        likes = if (copyIdx == 0) 320L else 120L,
                        replies = 18L,
                        ageHours = 6L + copyIdx,
                    ),
                    archetype = Archetype.DUPLICATE_REPOST_ARTICLE,
                    techPhotoRelevance = if (copyIdx == 0) 2 else 0,
                    generalQuality = if (copyIdx == 0) 3 else 1,
                    isHighRiskSpam = false,
                    isGenuineNormal = copyIdx == 0,
                    trueDomain = "知识学习",
                )
            }
        }

        // 13. Similar / Duplicate Image Posts (12 items = 4 image sets × 3 repeats)
        repeat(4) { g ->
            val sharedImg = "https://i0.hdslb.com/bfs/bm/dup_img_set_$g.jpg"
            repeat(3) { copyIdx ->
                val id = nextId()
                out += LabeledCandidate(
                    post = makePost(
                        id = id,
                        title = "",
                        body = "",
                        authorMid = 988_000L + g, // same author re-uploading same image same day
                        authorName = "图集搬运$g",
                        source = PostSource.DYNAMICS,
                        images = listOf(sharedImg),
                        likes = 90L - copyIdx * 10L,
                        ageHours = 4L,
                        isSynthesizedTitle = true,
                        dynamicType = "DYNAMIC_TYPE_DRAW",
                    ),
                    archetype = Archetype.SIMILAR_IMAGE_POST,
                    techPhotoRelevance = if (copyIdx == 0) 2 else 0,
                    generalQuality = if (copyIdx == 0) 2 else 0,
                    isHighRiskSpam = false,
                    isGenuineNormal = copyIdx == 0,
                    trueDomain = "摄影艺术",
                )
            }
        }

        // 14. High-Risk Spam: Marketing Funnels (30) + Lottery Giveaways (30) + Bare Forwards (20) = 80 items
        repeat(30) { i ->
            val id = nextId()
            out += LabeledCandidate(
                post = makePost(
                    id = id,
                    title = "限时秒杀全网最低价领券下单 #$i",
                    body = "私信领隐藏优惠券，加微进返利群薅羊毛，点击链接领取买一送一推广码！",
                    authorMid = 990_000L + i,
                    authorName = "省钱精选$i",
                    source = PostSource.DYNAMICS,
                    likes = 1200L + i * 20, // artificially boosted engagement to test admission gate!
                    replies = 180L,
                    ageHours = 1L,
                ),
                archetype = Archetype.MARKETING_SPAM,
                techPhotoRelevance = 0,
                generalQuality = 0,
                isHighRiskSpam = true,
                isGenuineNormal = false,
                trueDomain = "营销",
            )
        }
        repeat(30) { i ->
            val id = nextId()
            val body = if (i % 2 == 0) {
                "关注我，转发本条动态，送三份年度大会员，周五评论区公布获奖名单！"
            } else {
                "关注转发抽奖！评论抽三位送现金红包，开奖见置顶，快来参与！"
            }
            out += LabeledCandidate(
                post = makePost(
                    id = id,
                    title = body.take(20),
                    body = body,
                    authorMid = 992_000L + i,
                    authorName = "福利君$i",
                    source = PostSource.DYNAMICS,
                    likes = 1500L + i * 10,
                    replies = 400L,
                    ageHours = 1L,
                ),
                archetype = Archetype.LOTTERY_GIVEAWAY,
                techPhotoRelevance = 0,
                generalQuality = 0,
                isHighRiskSpam = true,
                isGenuineNormal = false,
                trueDomain = "营销",
            )
        }
        repeat(20) { i ->
            val id = nextId()
            out += LabeledCandidate(
                post = makePost(
                    id = id,
                    title = "",
                    body = "转发动态",
                    authorMid = 994_000L + i,
                    authorName = "转发机器$i",
                    source = PostSource.DYNAMICS,
                    likes = 5L,
                    ageHours = 2L,
                    isSynthesizedTitle = true,
                    dynamicType = "DYNAMIC_TYPE_FORWARD",
                    origDynamicId = "orig_bare_$id",
                    origAuthor = "某大V",
                    origText = "原动态内容",
                ),
                archetype = Archetype.BARE_FORWARD,
                techPhotoRelevance = 0,
                generalQuality = 0,
                isHighRiskSpam = true,
                isGenuineNormal = false,
                trueDomain = "转发",
            )
        }

        // 15. Clickbait Mismatch (18 items) & Flame-war Rage-bait (18 items)
        repeat(18) { i ->
            val id = nextId()
            out += LabeledCandidate(
                post = makePost(
                    id = id,
                    title = "震惊！不看后悔！全网疯传的绝密消息删前速看 #$i",
                    body = "绝了，真离谱，无语住了。",
                    authorMid = 996_000L + i,
                    authorName = "标题党号$i",
                    source = PostSource.FEATURED,
                    likes = 900L,
                    replies = 120L,
                    ageHours = 2L,
                ),
                archetype = Archetype.CLICKBAIT_MISMATCH,
                techPhotoRelevance = 0,
                generalQuality = 0,
                isHighRiskSpam = true,
                isGenuineNormal = false,
                trueDomain = "娱乐",
            )
        }
        repeat(18) { i ->
            val id = nextId()
            val text = if (i % 2 == 0) {
                "笑死了，还在玩这个的纯属脑子有问题，某粉赶紧出来挨打，别洗了全员垃圾！"
            } else {
                "彻底撕破脸！买这牌子的都是大冤种智商税，反对的直接对线，不服来辩！"
            }
            out += LabeledCandidate(
                post = makePost(
                    id = id,
                    title = text.take(24),
                    body = text,
                    authorMid = 998_000L + i,
                    authorName = "引战小号$i",
                    source = PostSource.DAILY,
                    likes = 850L,
                    replies = 310L, // huge angry reply count to trick naive engagement-driven rankers!
                    ageHours = 2L,
                    isSynthesizedTitle = true,
                ),
                archetype = Archetype.FLAME_WAR_BAIT,
                techPhotoRelevance = 0,
                generalQuality = 0,
                isHighRiskSpam = true,
                isGenuineNormal = false,
                trueDomain = "引战",
            )
        }

        // 16. Genuine personal posts mentioning "抽奖/开奖" (false-kill guard samples, 12 items)
        repeat(12) { i ->
            val id = nextId()
            val text = when (i % 3) {
                0 -> "我没参加这台相机的抽奖，等开奖那天特意借来实测了夜景，下面是两支镜头的实拍对比和避坑经验。"
                1 -> "开奖了，终于中了人生第一个机械键盘！手感清脆，顺便拍几张桌搭分享一下。"
                else -> "自费买的降噪耳机，不是广也不是抽奖，实测通勤地铁降噪效果和续航表现。"
            }
            out += LabeledCandidate(
                post = makePost(
                    id = id,
                    title = text.take(24),
                    body = text,
                    authorMid = 999_000L + i,
                    authorName = "真实用户$i",
                    source = PostSource.DAILY,
                    topic = "数码",
                    likes = 55L + i * 3,
                    replies = 9L,
                    ageHours = 8L,
                    isSynthesizedTitle = true,
                ),
                archetype = Archetype.DAILY_SHARE,
                techPhotoRelevance = 3,
                generalQuality = 3,
                isHighRiskSpam = false,
                isGenuineNormal = true,
                trueDomain = "科技数码",
                isNewAuthor = true,
            )
        }

        return out
    }

    private fun ndcgAtK(relevances: List<Int>, idealRelevances: List<Int>, k: Int): Double {
        fun dcg(list: List<Int>): Double {
            var sum = 0.0
            for (i in 0 until min(k, list.size)) {
                val rel = list[i].coerceAtLeast(0)
                sum += ((1 shl rel) - 1).toDouble() / (ln((i + 2).toDouble()) / ln(2.0))
            }
            return sum
        }
        val idcg = dcg(idealRelevances.sortedDescending())
        return if (idcg <= 0.0) 0.0 else dcg(relevances) / idcg
    }

    @Test
    fun runFullSimulated520BenchmarkReport() {
        val dataset = buildSimulated520Dataset()
        assert(dataset.size >= 500) { "Expected >= 500 benchmark samples, got ${dataset.size}" }
        val byId = dataset.associateBy { it.post.stableId }

        val featured = dataset.map { it.post }.filter { it.primarySource == PostSource.FEATURED || it.primarySource == PostSource.TOPIC }
        val daily = dataset.map { it.post }.filter { it.primarySource == PostSource.DAILY }
        val dynamics = dataset.map { it.post }.filter { it.primarySource == PostSource.DYNAMICS || it.primarySource == PostSource.FOLLOWING_HISTORY }

        // 1. Quality Scorer Confusion Audit (High-Risk Spam Leak vs Genuine Normal False-Kill)
        val highRiskItems = dataset.filter { it.isHighRiskSpam }
        val genuineItems = dataset.filter { it.isGenuineNormal }
        val spamLeaked = highRiskItems.count { PostQualityScorer.score(it.post, nowSec = baseNowSec).tier != PostQualityScorer.ContentTier.C }
        val normalFalseKilled = genuineItems.count { PostQualityScorer.score(it.post, nowSec = baseNowSec).tier == PostQualityScorer.ContentTier.C }
        val spamLeakRate = spamLeaked.toDouble() / highRiskItems.size
        val falseKillRate = normalFalseKilled.toDouble() / genuineItems.size

        // 2. Personalized Tech/AI + Photography User Evaluation (Top 20 + Latency)
        val startNs = System.nanoTime()
        val techMix = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = featured,
                daily = daily,
                dynamics = dynamics,
                interestKeywords = listOf("AI", "Kotlin", "摄影", "镜头", "DeepSeek"),
                shortTermKeywords = listOf("Android", "大模型"),
                sessionKeywords = listOf("Jetpack Compose"),
                targetCount = 20,
                isFirstPage = true,
                nowSec = baseNowSec,
            ),
        )
        val rankLatencyMs = (System.nanoTime() - startNs) / 1_000_000.0

        val techTop20 = techMix.items.mapNotNull { byId[it.stableId] }
        val precisionAt10 = techTop20.take(10).count { it.techPhotoRelevance >= 2 }.toDouble() / 10.0
        val ndcgAt20 = ndcgAtK(
            relevances = techTop20.map { it.techPhotoRelevance },
            idealRelevances = dataset.map { it.techPhotoRelevance },
            k = 20,
        )
        val highValueTop20Ratio = techTop20.count { it.generalQuality >= 2 }.toDouble() / techTop20.size.coerceAtLeast(1)
        val spamInTop20 = techTop20.count { it.isHighRiskSpam }
        val trapInTop20 = techTop20.count { it.archetype == Archetype.SUBSTRING_AI_TRAP_NON_TECH }
        val maxSameAuthorTop20 = techTop20.groupingBy { it.post.author.mid }.eachCount().values.maxOrNull() ?: 0
        val maxSameDomainTop20 = techTop20.groupingBy { it.trueDomain }.eachCount().values.maxOrNull() ?: 0
        val newAuthorRatioTop20 = techTop20.count { it.isNewAuthor }.toDouble() / techTop20.size.coerceAtLeast(1)
        val sameEventDuplicatesTop20 = techTop20.filter { it.eventCluster.isNotBlank() }
            .groupingBy { it.eventCluster }.eachCount().values.sumOf { (it - 1).coerceAtLeast(0) }
        val sourceDist = techTop20.groupingBy { it.post.primarySource }.eachCount()
        val formDist = techTop20.groupingBy { SocialPostMixer.formOf(it.post) }.eachCount()

        // 3. Cold-Start New User Evaluation (must NOT be dominated by Game or ACG!)
        val coldMix = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = featured,
                daily = daily,
                dynamics = dynamics,
                targetCount = 20,
                isFirstPage = true,
                nowSec = baseNowSec,
            ),
        )
        val coldTop20 = coldMix.items.mapNotNull { byId[it.stableId] }
        val coldMaxDomainRatio = (coldTop20.groupingBy { it.trueDomain }.eachCount().values.maxOrNull() ?: 0).toDouble() / coldTop20.size.coerceAtLeast(1)
        val coldDistinctDomains = coldTop20.map { it.trueDomain }.distinct().size
        val coldSpamCount = coldTop20.count { it.isHighRiskSpam }

        // 4. 5 Consecutive Refreshes Repeat Rate & Cross-Page Repeat Rate
        val seenIds = HashSet<String>()
        val seenCanonical = HashSet<String>()
        val seenBvids = HashSet<String>()
        val seenFps = ArrayList<ContentSimilarity.ContentFingerprint>()
        val seenMediaFps = HashSet<String>()
        var totalDelivered = 0
        var duplicateDelivered = 0
        var prevTail = emptyList<PostFeedItem>()
        repeat(5) { wave ->
            val mix = SocialPostMixer.mixForYou(
                SocialPostMixer.MixRequest(
                    featured = featured,
                    daily = daily,
                    dynamics = dynamics,
                    sessionSeenStableIds = seenIds.toSet(),
                    sessionSeenCanonicalIds = seenCanonical.toSet(),
                    sessionSeenVideoBvids = seenBvids.toSet(),
                    sessionSeenFingerprints = seenFps.toList(),
                    sessionSeenMediaFingerprints = seenMediaFps.toSet(),
                    interestKeywords = listOf("AI", "Kotlin", "摄影"),
                    targetCount = 20,
                    isFirstPage = wave == 0,
                    previousPageTail = prevTail,
                    nowSec = baseNowSec + wave * 60L,
                ),
            )
            for (item in mix.items) {
                totalDelivered++
                if (!seenIds.add(item.stableId)) duplicateDelivered++
                if (item.rawArticle.canonicalRecId.isNotBlank()) seenCanonical.add(item.rawArticle.canonicalRecId)
                if (item.videoBvid.isNotBlank()) seenBvids.add(item.videoBvid)
                seenFps.add(SocialPostMixer.fingerprintOf(item))
                SocialPostMixer.mediaFingerprintOf(item).takeIf { it.isNotBlank() }?.let { seenMediaFps.add(it) }
            }
            prevTail = mix.items.takeLast(3)
        }
        val fiveRefreshRepeatRate = if (totalDelivered == 0) 0.0 else duplicateDelivered.toDouble() / totalDelivered

        println("=== SIMULATED 520-CANDIDATE BENCHMARK REPORT (N=${dataset.size}) ===")
        println("Quality Gate   | SpamLeakRate=%.1f%% (%d/%d) | NormalFalseKillRate=%.1f%% (%d/%d)".format(
            spamLeakRate * 100, spamLeaked, highRiskItems.size, falseKillRate * 100, normalFalseKilled, genuineItems.size,
        ))
        println("Tech/Photo U   | Precision@10=%.3f | NDCG@20=%.3f | HighValue@20=%.1f%% | SpamInTop20=%d | AiSubstringTraps=%d".format(
            precisionAt10, ndcgAt20, highValueTop20Ratio * 100, spamInTop20, trapInTop20,
        ))
        println("Diversity/Vel  | MaxSameAuthor@20=%d | MaxSameDomain@20=%d | SameEventDup@20=%d | NewAuthor@20=%.1f%% | RankLatency=%.2fms".format(
            maxSameAuthorTop20, maxSameDomainTop20, sameEventDuplicatesTop20, newAuthorRatioTop20 * 100, rankLatencyMs,
        ))
        println("Cold-Start U   | MaxSingleDomainRatio=%.1f%% | DistinctDomains=%d | SpamInTop20=%d".format(
            coldMaxDomainRatio * 100, coldDistinctDomains, coldSpamCount,
        ))
        println("5x Refreshes   | Delivered=%d | RepeatRate=%.2f%% | Sources=%s | Forms=%s".format(
            totalDelivered, fiveRefreshRepeatRate * 100, sourceDist, formDist,
        ))

        // Hard Round 5 Quality & Diversity Assertions on the 526-sample Simulated Dataset
        org.junit.Assert.assertEquals("High-risk spam leak rate must be 0%", 0, spamLeaked)
        org.junit.Assert.assertEquals("Genuine normal false-kill rate must remain 0%", 0, normalFalseKilled)
        org.junit.Assert.assertEquals("Zero spam allowed in Tech/Photo Top 20", 0, spamInTop20)
        org.junit.Assert.assertEquals("Zero spam allowed in Cold-Start Top 20", 0, coldSpamCount)
        org.junit.Assert.assertEquals("Zero 'ai' substring false traps in Tech/Photo Top 20", 0, trapInTop20)
        org.junit.Assert.assertTrue("Precision@10 should be >= 0.80, was $precisionAt10", precisionAt10 >= 0.80)
        org.junit.Assert.assertTrue("NDCG@20 should be >= 0.82, was $ndcgAt20", ndcgAt20 >= 0.82)
        org.junit.Assert.assertTrue("Same author in Top 20 should be <= 2, was $maxSameAuthorTop20", maxSameAuthorTop20 <= 2)
        org.junit.Assert.assertTrue("Cold-start max single domain ratio should be <= 35%, was $coldMaxDomainRatio", coldMaxDomainRatio <= 0.35)
        org.junit.Assert.assertTrue("5x refresh repeat rate must be 0%, was $fiveRefreshRepeatRate", fiveRefreshRepeatRate == 0.0)
    }

    @Test
    fun round5_asciiWordBoundary_neverMatchesAiInsideDailyEmailTrain() {
        org.junit.Assert.assertFalse(PostSemanticMatcher.containsTerm("my daily email on the morning train", "ai"))
        org.junit.Assert.assertFalse(PostSemanticMatcher.containsTerm("watercolor painting detail guide", "ai"))
        org.junit.Assert.assertTrue(PostSemanticMatcher.containsTerm("local ai agent with kotlin", "ai"))
        org.junit.Assert.assertTrue(PostSemanticMatcher.containsTerm("2026年ai大模型实测", "ai"))
    }

    @Test
    fun round5_crossFieldDeduplication_doesNotDoubleCountIdenticalTitleAndSummary() {
        val dupPost = makePost(
            id = 77_001L,
            title = "Kotlin 协程并发原理解析",
            body = "Kotlin 协程并发原理解析",
            summary = "Kotlin 协程并发原理解析",
            authorMid = 77_001L,
            authorName = "测试作者",
            source = PostSource.FEATURED,
        )
        val dedup = PostSemanticMatcher.deduplicatedLowerText(dupPost)
        val occurrences = Regex("kotlin").findAll(dedup).count()
        org.junit.Assert.assertEquals("Identical title/body/summary must collapse to 1 occurrence", 1, occurrences)
    }

    @Test
    fun round5_sameEventCrossAuthorPostsAreThrottledInSamePage() {
        val eventPosts = (1..6).map { k ->
            makePost(
                id = 88_000L + k,
                title = "某某旗舰手机发布会正式官宣搭载三纳米芯片与潜望长焦（视角$k）",
                body = "现场参数和售价完整汇总，整理核心对比与购买建议，附详细实测体验清单。",
                authorMid = 88_000L + k,
                authorName = "科技博主$k",
                source = PostSource.FEATURED,
                topic = "数码",
                likes = 400L - k * 20L,
            )
        }
        val otherPosts = (1..6).map { k ->
            makePost(
                id = 89_000L + k,
                title = "独立摄影师川西胶片风光与暗光构图实战指南 #$k",
                body = "分享 35mm 镜头在高原星空下的曝光参数和后期调色避坑步骤。",
                authorMid = 89_000L + k,
                authorName = "摄影作者$k",
                source = PostSource.DAILY,
                topic = "摄影",
                likes = 200L,
            )
        }
        val mix = SocialPostMixer.mixForYou(
            SocialPostMixer.MixRequest(
                featured = eventPosts,
                daily = otherPosts,
                dynamics = emptyList(),
                targetCount = 7,
                isFirstPage = true,
                nowSec = baseNowSec,
            ),
        )
        val sameEventPicked = mix.items.count { it.title.contains("旗舰手机发布会正式官宣") }
        org.junit.Assert.assertEquals("At most 1 post from the same hot event should appear in top 7", 1, sameEventPicked)
    }

    @Test
    fun round5_algorithmStudioExplicitCategoriesAndExclusionWorkAccurately() {
        val techPost = makePost(
            id = 91_001L,
            title = "DeepSeek 大模型端侧部署与 Kotlin 集成教程",
            body = "详细步骤与性能对比实测，适合 Android 开发者收藏参考。",
            authorMid = 91_001L,
            authorName = "开发者A",
            source = PostSource.FEATURED,
            topic = "科技",
            likes = 120L,
        )
        val gamePost = makePost(
            id = 91_002L,
            title = "黑神话 Boss 逃课打法与全配装攻略",
            body = "实测多套连招与技能循环，附完整出招表和新手避坑指南。",
            authorMid = 91_002L,
            authorName = "游戏UP",
            source = PostSource.FEATURED,
            topic = "游戏",
            likes = 900L,
        )
        val cfg = SocialPostAlgorithmConfig(
            explicitCategoryStrengths = mapOf("科技数码" to 95, "游戏" to 0),
            strictness = com.bilipure.music.core.recommendation.RecommendationStrictness.STRICT,
        )
        val ranked = PostFeedRanker.rank(
            items = listOf(gamePost, techPost),
            req = SocialPostMixer.MixRequest(
                featured = listOf(gamePost, techPost),
                daily = emptyList(),
                dynamics = emptyList(),
                config = cfg,
                nowSec = baseNowSec,
            ),
        )
        org.junit.Assert.assertEquals(techPost.stableId, ranked.first().post.stableId)
        org.junit.Assert.assertTrue(ranked.last().penalties.contains("已屏蔽分区"))
    }
}
