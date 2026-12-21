package com.bilipure.music.core.novel

import java.security.MessageDigest

/**
 * Cross-source Novel Fusion & Deduplication Engine:
 * - Normalizes Simplified <-> Traditional Chinese (for common literary characters), strips symbols/brackets.
 * - Combines normalized title + normalized author + intro similarity to fuse identical books across sources.
 * - STRICTLY preserves books with the same title written by DIFFERENT authors (never merges by title alone!).
 */
object NovelDeduplicator {

    private val TRAD_TO_SIMP = mapOf(
        '紅' to '红', '樓' to '楼', '夢' to '梦', '國' to '国', '義' to '义', '遊' to '游', '記' to '记',
        '滸' to '浒', '傳' to '传', '齋' to '斋', '異' to '异', '劍' to '剑', '俠' to '侠', '風' to '风',
        '雲' to '云', '龍' to '龙', '鳳' to '凤', '書' to '书', '說' to '说', '錄' to '录', '鏡' to '镜',
        '緣' to '缘', '東' to '东', '漢' to '汉', '唐' to '唐', '宋' to '宋', '明' to '明', '清' to '清',
        '聖' to '圣', '賢' to '贤', '師' to '师', '將' to '将', '軍' to '军', '戰' to '战', '鬥' to '斗',
        '氣' to '气', '靈' to '灵', '魂' to '魂', '魔' to '魔', '仙' to '仙', '神' to '神', '鬼' to '鬼',
        '變' to '变', '萬' to '万', '無' to '无', '雙' to '双', '長' to '长', '門' to '门', '開' to '开',
        '關' to '关', '陰' to '阴', '陽' to '阳', '華' to '华', '麗' to '丽', '詩' to '诗', '詞' to '词',
        '話' to '话', '語' to '语', '學' to '学', '藝' to '艺', '術' to '术', '機' to '机', '電' to '电',
        '愛' to '爱', '戀' to '恋', '情' to '情', '淚' to '泪', '歡' to '欢', '樂' to '乐', '殘' to '残',
        '寶' to '宝', '監' to '监', '場' to '场', '現' to '现', '驚' to '惊', '異' to '异', '編' to '编',
        '總' to '总', '會' to '会', '見' to '见', '聞' to '闻', '聽' to '听', '讀' to '读', '寫' to '写',
        '畫' to '画', '點' to '点', '線' to '线', '體' to '体', '實' to '实', '際' to '际', '時' to '时',
        '間' to '间', '歲' to '岁', '歷' to '历', '紀' to '纪', '號' to '号', '稱' to '称', '讚' to '赞',
        '賞' to '赏', '賜' to '赐', '貴' to '贵', '賊' to '贼', '盜' to '盗', '斬' to '斩', '殺' to '杀',
        '滅' to '灭', '絕' to '绝', '歸' to '归', '來' to '来', '還' to '还', '進' to '进', '遠' to '远',
        '邊' to '边', '過' to '过', '運' to '运', '動' to '动', '靜' to '静', '飛' to '飞', '躍' to '跃',
        '賈' to '贾', '揚' to '扬', '隱' to '隐', '識' to '识', '復' to '复', '舊' to '旧', '職' to '职',
        '寧' to '宁', '榮' to '荣', '壽' to '寿', '慶' to '庆', '孫' to '孙', '劉' to '刘', '張' to '张',
        '趙' to '赵', '陳' to '陈', '楊' to '杨', '黃' to '黄', '吳' to '吴', '鄭' to '郑', '許' to '许',
        '鄧' to '邓', '葉' to '叶', '蘇' to '苏', '盧' to '卢', '鍾' to '钟', '羅' to '罗', '韓' to '韩',
        '馮' to '冯', '蕭' to '萧', '蔣' to '蒋', '謝' to '谢', '顧' to '顾', '陸' to '陆', '錢' to '钱',
        '嚴' to '严', '衛' to '卫', '馬' to '马', '韋' to '韦', '漢' to '汉', '齊' to '齐', '魯' to '鲁',
    )

    private val SYMBOL_REGEX = Regex("""[\s《》〈〉「」『』【】\[\]()（）\-—·•:：,，.。!！?？'"]+""")
    private val AUTHOR_PREFIX_REGEX = Regex("""^(作者|著|编著|译|by)\s*[:：]?\s*""", RegexOption.IGNORE_CASE)

    fun toSimplified(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(TRAD_TO_SIMP[ch] ?: ch)
        }
        return sb.toString()
    }

    fun normalizeTitle(raw: String): String {
        val cleaned = toSimplified(raw)
            .replace(Regex("""（.*?）|\(.*?\)|【.*?】"""), "")
            .replace(SYMBOL_REGEX, "")
            .lowercase()
            .trim()
        return cleaned.ifBlank { toSimplified(raw).replace(SYMBOL_REGEX, "").lowercase().trim() }
    }

    fun normalizeAuthor(raw: String): String {
        return toSimplified(raw)
            .replace(AUTHOR_PREFIX_REGEX, "")
            .replace(Regex("""[（(].*?[）)]"""), "")
            .replace(SYMBOL_REGEX, "")
            .lowercase()
            .trim()
    }

    fun buildUnifiedId(title: String, author: String, fallbackOriginKey: String): String {
        val normTitle = normalizeTitle(title)
        val normAuthor = normalizeAuthor(author)
        val key = if (normAuthor.isNotBlank()) {
            "$normTitle::$normAuthor"
        } else {
            // Never merge unknown-author books across unrelated sources by title alone
            "$normTitle::origin::$fallbackOriginKey"
        }
        return "novel_${sha1Short(key)}"
    }

    /**
     * Checks whether two books represent the same work across different sources.
     * Enforces: normalized title must match AND authors must match (or both unknown with high intro similarity).
     */
    fun isSameWork(a: NovelBook, b: NovelBook): Boolean {
        if (a.unifiedId == b.unifiedId) return true
        val titleA = normalizeTitle(a.title)
        val titleB = normalizeTitle(b.title)
        if (titleA.isBlank() || titleA != titleB) return false

        val authorA = normalizeAuthor(a.author)
        val authorB = normalizeAuthor(b.author)
        if (authorA.isNotBlank() && authorB.isNotBlank()) {
            // Same title + DIFFERENT authors MUST remain separate books!
            return authorA == authorB || authorA.contains(authorB) || authorB.contains(authorA)
        }
        // If one or both lack author metadata, require meaningful intro overlap to merge
        return bigramSimilarity(a.intro, b.intro) >= 0.45
    }

    /**
     * Fuses multi-source search/discovery results into deduplicated cards with `alternateSources`.
     */
    fun fuseBooks(
        candidates: List<NovelBook>,
        healthScoreProvider: (String) -> Double = { 80.0 },
    ): List<NovelBook> {
        if (candidates.isEmpty()) return emptyList()
        val buckets = ArrayList<MutableList<NovelBook>>()
        for (book in candidates) {
            val match = buckets.firstOrNull { group -> isSameWork(group.first(), book) }
            if (match != null) {
                match += book
            } else {
                buckets += mutableListOf(book)
            }
        }
        return buckets.map { group ->
            val sorted = group.sortedWith(
                compareByDescending<NovelBook> { !it.externalOnly }
                    .thenByDescending { healthScoreProvider(it.sourceId) }
                    .thenByDescending { if (it.coverUrl.isNotBlank()) 1 else 0 }
                    .thenByDescending { it.intro.length }
            )
            val primary = sorted.first()
            val bindings = sorted.distinctBy { it.sourceId }.map { item ->
                NovelSourceBinding(
                    sourceId = item.sourceId,
                    sourceName = item.sourceName,
                    originBookId = item.originBookId,
                    bookUrl = item.bookUrl,
                    latestChapter = item.latestChapter,
                    chapterCount = item.chapterCount ?: 0,
                    supportsContent = !item.externalOnly,
                    healthScore = healthScoreProvider(item.sourceId),
                )
            }
            primary.copy(
                coverUrl = primary.coverUrl.ifBlank { sorted.firstNotNullOfOrNull { it.coverUrl.takeIf { u -> u.isNotBlank() } }.orEmpty() },
                intro = primary.intro.ifBlank { sorted.firstNotNullOfOrNull { it.intro.takeIf { s -> s.isNotBlank() } }.orEmpty() },
                latestChapter = primary.latestChapter.ifBlank { sorted.firstNotNullOfOrNull { it.latestChapter.takeIf { s -> s.isNotBlank() } }.orEmpty() },
                popularityCount = primary.popularityCount ?: sorted.firstNotNullOfOrNull { it.popularityCount },
                rating = primary.rating ?: sorted.firstNotNullOfOrNull { it.rating },
                alternateSources = bindings,
            )
        }
    }

    fun bigramSimilarity(a: String, b: String): Double {
        val sa = normalizeTitle(a)
        val sb = normalizeTitle(b)
        if (sa.length < 4 || sb.length < 4) return 0.0
        val setA = (0 until sa.length - 1).mapTo(HashSet()) { sa.substring(it, it + 2) }
        val setB = (0 until sb.length - 1).mapTo(HashSet()) { sb.substring(it, it + 2) }
        val inter = setA.count { it in setB }
        val union = setA.size + setB.size - inter
        return if (union <= 0) 0.0 else inter.toDouble() / union.toDouble()
    }

    private fun sha1Short(text: String): String {
        val bytes = MessageDigest.getInstance("SHA-1").digest(text.toByteArray(Charsets.UTF_8))
        return bytes.take(8).joinToString("") { "%02x".format(it) }
    }
}
