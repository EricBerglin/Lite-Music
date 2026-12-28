package com.bilipure.music.core.ai

import com.bilipure.music.domain.model.ArticleTopicTab
import com.bilipure.music.domain.model.BiliArticleItem

internal object ArticleRelevance {
    private val topics = mapOf(
        ArticleTopicTab.STUDY to "学习方法|学习笔记|笔记整理|读书笔记|课程笔记|知识点|复习|备考|真题|错题|解题|考研|高考|中考|英语学习|单词|四六级|四级考试|六级考试|雅思|托福|数学|物理课|自学|编程入门|公开课|网课|学习计划|考试经验|学习资料|学习经验|背诵|学习专区",
        ArticleTopicTab.GAME to "配队|出装|通关|打法|加点|副本|圣遗物|遗器搭配|角色培养|抽取建议|上分技巧|全收集|技能连招|游戏攻略|阵容搭配|一图流|开荒",
        ArticleTopicTab.ACG to "动画|动漫|番剧|新番|追番|漫画|轻小说|二次元|声优|漫评|同人图|cosplay|国创|日漫|手办|漫展",
        ArticleTopicTab.DAILY to "我的一天|生活记录|生活碎片|日记|随笔|日常分享|今日份|上班日常|校园生活|生活日常|用户日常|生活随记|碎碎念|个人记录|随拍|记录生活|vlog",
        ArticleTopicTab.TECH to "科技|数码|手机|电脑|软件|开源|芯片|显卡|处理器|大模型|人工智能|机器人|硬件|笔记本电脑|安卓|耳机|相机评测|智能设备|固态硬盘|cpu|gpu|iphone",
        ArticleTopicTab.MOVIES to "电影|影视|影评|电视剧|纪录片|导演|院线|票房|剧评|观后感|美剧|韩剧|网剧|豆瓣评分|演员|剧集",
        ArticleTopicTab.FOOD to "美食|探店|食谱|做饭|甜品|火锅|咖啡|奶茶|餐厅|菜谱|家常菜|烘焙|小吃|料理|早餐|午餐|晚餐|夜宵|下饭菜|烧烤"
    ).mapValues { it.value.split('|') }
    private val games = listOf("原神","崩铁","明日方舟","鸣潮","王者荣耀","游戏","英雄联盟","绝区零","steam","塞尔达")
    private val guides = listOf("攻略","教程","技巧","养成","指南","路线")

    // 0 is ambiguous, -1 is a conflicting topic. Prefer titles over incidental mentions.
    fun score(topic: ArticleTopicTab, item: BiliArticleItem): Int {
        if (topic !in topics) return 0
        val title = item.title.lowercase()
        val meta = (item.categoryName + " " + item.tags.joinToString(" ")).lowercase()
        val summary = item.summary.take(160).lowercase()
        val game = games.any { title.contains(it) || meta.contains(it) }
        var own = 0
        var rival = 0
        for ((tab, terms) in topics) {
            var value = (if (terms.any(title::contains)) 5 else 0) +
                (if (terms.any(meta::contains)) 3 else 0) +
                (if (terms.any(summary::contains)) 1 else 0)
            if (tab == ArticleTopicTab.GAME && game && guides.any(title::contains)) value += 6
            if (tab == topic) own = value else rival = maxOf(rival, value)
        }
        if (topic == ArticleTopicTab.GAME && own < 3) return -1
        if (topic == ArticleTopicTab.STUDY && (own < 3 || game && rival >= 5)) return -1
        if (rival >= 3 && rival > own) return -1
        return own
    }

    private val spam = listOf("加群领取","扫码进群","私信领资料","私信领取","加我微信","评论区扣1","互赞互粉","求三连互关","点击返利","兼职日结","有偿代做","引流推广")
    private val bait = listOf("震惊","不看后悔","速看速删","看完就删","没想到吧","家人们谁懂","求互粉","求关注","水一帖","水个帖","每日打卡")
    private val useful = listOf("教程","步骤","实测","对比","避坑","复盘","解析","攻略","指南","详解","清单","入门","解决方法","经验分享","知识点","笔记","评测","做法","配方","测评","原理","技巧","真题")

    fun accepts(topic: ArticleTopicTab, item: BiliArticleItem): Boolean {
        if (topic == ArticleTopicTab.DYNAMICS) return true
        val text = item.title + " " + item.summary.take(200)
        return spam.none(text::contains) && score(topic, item) >= 0
    }

    fun boost(topic: ArticleTopicTab, item: BiliArticleItem): Double {
        if (topic == ArticleTopicTab.DYNAMICS) return 0.0
        val views = item.viewCount.coerceAtLeast(0L).toDouble()
        val saves = item.favoriteCount.coerceAtLeast(0L).toDouble()
        val likes = item.likeCount.coerceAtLeast(0L).toDouble()
        val popularity = (kotlin.math.ln1p(views) / 12.0).coerceAtMost(1.0)
        // Smooth sparse feedback so a handful of clicks cannot dominate the list.
        val engagement = if (views > 0) ((3*saves + likes) / (views + 400) * 6).coerceAtMost(1.0) else 0.0
        val practical = useful.any(item.title::contains)
        val substance = item.summary.trim().length >= 70 || item.imageUrls.size >= 3 || saves >= 10
        val quality = (if (practical && substance) 0.13 else if (practical || substance) 0.05 else 0.0)
        val penalty = if (bait.any(item.title::contains)) 0.42 else 0.0
        return score(topic, item) * 0.042 + 0.16 * popularity + 0.16 * engagement + quality - penalty
    }
}
