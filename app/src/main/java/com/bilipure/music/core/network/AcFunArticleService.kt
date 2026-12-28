package com.bilipure.music.core.network

import com.bilipure.music.domain.model.BiliArticleBlock
import com.bilipure.music.domain.model.BiliArticleDetail
import com.bilipure.music.domain.model.BiliArticleItem
import com.bilipure.music.domain.model.BiliComment
import com.bilipure.music.domain.model.CommentPageResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Lightweight native AcFun (A站) Article Feed, Reader & Comment service
 * powering the 「二次元」 (ACG) tab in MikuMiku's Posts column.
 *
 * Uses AcFun's public PC article endpoints (zero login, zero WebView):
 * - Feed: POST https://www.acfun.cn/rest/pc-direct/article/feed
 * - Detail: GET https://www.acfun.cn/a/ac{articleId} -> window.articleInfo
 * - Comments: GET https://www.acfun.cn/rest/pc-direct/comment/list?sourceId={id}&sourceType=3&page={p}
 */
object AcFunArticleService {

    private const val FEED_URL = "https://www.acfun.cn/rest/pc-direct/article/feed"
    private const val REFERER = "https://www.acfun.cn/v/list164/index.htm"
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    // AcFun ACG article realms: 13=动漫杂谈, 14=美图转载, 15=漫画文学, 31=COS·潮玩
    private val ACG_REALM_IDS = listOf(13, 14, 15, 31)

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    data class AcFunFeedBatch(
        val items: List<BiliArticleItem>,
        val nextCursorToken: String,
        val hasMore: Boolean,
    )

    /**
     * Fetches a blended page of AcFun ACG articles across the 4 anime/ACG realms.
     * [cursorToken] encodes per-realm cursors as `13=...,14=...,15=...,31=...`.
     */
    suspend fun fetchAcgArticleFeed(
        page: Int = 1,
        cursorToken: String = "",
        limitPerRealm: Int = 6,
    ): AcFunFeedBatch = withContext(Dispatchers.IO) {
        val cursorMap = parseCursorToken(cursorToken)
        // Page 1 mixes weekly hotScore on 动漫杂谈/美图转载 with latest createTime for freshness
        val useHotOnFirstPage = page == 1 && cursorToken.isBlank()

        val realmResults = coroutineScope {
            ACG_REALM_IDS.map { realmId ->
                async {
                    val cur = cursorMap[realmId].orEmpty().ifBlank { "first_page" }
                    if (cur == "no_more") {
                        Triple(realmId, emptyList<BiliArticleItem>(), "no_more")
                    } else {
                        val sortType = if (useHotOnFirstPage && (realmId == 13 || realmId == 14)) "hotScore" else "createTime"
                        val timeRange = if (sortType == "hotScore") "oneWeek" else "all"
                        runCatching {
                            fetchSingleRealm(
                                realmId = realmId,
                                cursor = cur,
                                limit = limitPerRealm,
                                sortType = sortType,
                                timeRange = timeRange,
                            )
                        }.getOrElse {
                            Triple(realmId, emptyList(), cur)
                        }
                    }
                }
            }.awaitAll()
        }

        val nextCursors = LinkedHashMap<Int, String>()
        val buckets = mutableListOf<List<BiliArticleItem>>()
        for ((realmId, list, nextCur) in realmResults) {
            nextCursors[realmId] = nextCur.ifBlank { "no_more" }
            if (list.isNotEmpty()) buckets.add(list)
        }

        // Interleave across realms round-robin so 动漫杂谈 / 美图转载 / 漫画文学 / COS·潮玩 stay balanced
        val merged = ArrayList<BiliArticleItem>()
        val seen = HashSet<Long>()
        val maxLen = buckets.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (b in buckets) {
                val item = b.getOrNull(i) ?: continue
                if (seen.add(item.id)) {
                    merged.add(item)
                }
            }
        }

        val hasMore = nextCursors.values.any { it.isNotBlank() && it != "no_more" } && merged.isNotEmpty()
        AcFunFeedBatch(
            items = merged,
            nextCursorToken = encodeCursorToken(nextCursors),
            hasMore = hasMore,
        )
    }

    private fun fetchSingleRealm(
        realmId: Int,
        cursor: String,
        limit: Int,
        sortType: String,
        timeRange: String,
    ): Triple<Int, List<BiliArticleItem>, String> {
        val form = FormBody.Builder()
            .add("cursor", cursor)
            .add("onlyOriginal", "false")
            .add("limit", limit.toString())
            .add("sortType", sortType)
            .add("timeRange", timeRange)
            .add("realmId", realmId.toString())
            .build()

        val req = Request.Builder()
            .url(FEED_URL)
            .post(form)
            .header("User-Agent", UA)
            .header("Referer", REFERER)
            .header("Origin", "https://www.acfun.cn")
            .build()

        val bodyStr = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            resp.body?.string().orEmpty()
        }

        val root = json.parseToJsonElement(bodyStr).asObj() ?: return Triple(realmId, emptyList(), "no_more")
        if ((root.int("result", -1)) != 0) return Triple(realmId, emptyList(), "no_more")

        val nextCursor = root.str("cursor").ifBlank { "no_more" }
        val dataArr = root["data"] as? JsonArray ?: return Triple(realmId, emptyList(), nextCursor)

        val out = ArrayList<BiliArticleItem>(dataArr.size)
        for (el in dataArr) {
            val obj = el.asObj() ?: continue
            val articleId = obj.long("articleId", 0L)
            val title = obj.str("title").trim()
            if (articleId <= 0L || title.isBlank()) continue

            val coverInfo = obj["coverImgInfo"].asObj()
            val cover = normalizeImageUrl(
                coverInfo?.str("thumbnailImageCdnUrl").orEmpty()
                    .ifBlank { obj.str("coverUrl") }
            )
            val realmName = obj.str("realmName").ifBlank { defaultRealmName(realmId) }
            val desc = Jsoup.parse(obj.str("description")).text().trim()
            val createMs = obj.long("createTime", 0L)
            val pubSec = if (createMs > 10_000_000_000L) createMs / 1000L else createMs

            out.add(
                BiliArticleItem(
                    id = articleId,
                    title = title,
                    summary = desc,
                    coverUrl = cover,
                    imageUrls = if (cover.isNotBlank()) listOf(cover) else emptyList(),
                    authorName = obj.str("userName").ifBlank { "A站UP主" },
                    authorMid = obj.long("userId", 0L),
                    categoryName = "A站 · $realmName",
                    viewCount = obj.long("viewCount", 0L),
                    likeCount = obj.long("likeCount", 0L),
                    replyCount = obj.long("commentCount", 0L),
                    publishTimeSec = pubSec,
                    isOriginal = obj.bool("isOriginal", false),
                    tags = listOf("A站", realmName),
                    commentOid = articleId,
                    commentType = BiliArticleItem.ACFUN_COMMENT_TYPE,
                ),
            )
        }
        return Triple(realmId, out, nextCursor)
    }

    /**
     * Fetches full AcFun article detail by parsing `window.articleInfo` from the article page HTML.
     */
    suspend fun getArticleDetail(article: BiliArticleItem): BiliArticleDetail = withContext(Dispatchers.IO) {
        val url = "https://www.acfun.cn/a/ac${article.id}"
        val req = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", UA)
            .header("Referer", REFERER)
            .build()

        val html = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("A站文章加载失败 (HTTP ${resp.code})")
            resp.body?.string().orEmpty()
        }

        val infoJsonStr = extractWindowJson(html, "window.articleInfo")
            ?: error("未能解析 A 站文章正文数据")
        val info = json.parseToJsonElement(infoJsonStr).asObj()
            ?: error("A 站文章数据格式异常")

        val userObj = info["user"].asObj()
        val avatar = normalizeImageUrl(userObj?.str("headUrl").orEmpty())
        val authorName = userObj?.str("name").orEmpty().ifBlank { article.authorName }
        val authorMid = userObj?.long("id", article.authorMid) ?: article.authorMid

        val coverUrl = normalizeImageUrl(
            info.str("coverUrl").ifBlank {
                info["coverImgInfo"].asObj()?.str("thumbnailImageCdnUrl").orEmpty()
            }.ifBlank { article.coverUrl }
        )

        val realmName = info["realm"].asObj()?.str("realmName").orEmpty()
        val categoryName = if (realmName.isNotBlank()) "A站 · $realmName" else article.categoryName
        val createMs = info.long("createTimeMillis", 0L)
        val pubSec = if (createMs > 10_000_000_000L) createMs / 1000L else article.publishTimeSec

        val blocks = mutableListOf<BiliArticleBlock>()
        val originImages = linkedSetOf<String>()
        if (coverUrl.isNotBlank()) originImages.add(coverUrl)

        val parts = info["parts"] as? JsonArray
        if (parts != null) {
            for (partEl in parts) {
                val partObj = partEl.asObj() ?: continue
                val partTitle = partObj.str("title").trim()
                if (parts.size > 1 && partTitle.isNotBlank()) {
                    blocks.add(BiliArticleBlock.Heading(partTitle))
                }
                val contentHtml = partObj.str("content")
                if (contentHtml.isNotBlank()) {
                    parseHtmlToBlocks(contentHtml, blocks, originImages)
                }
            }
        }

        if (blocks.isEmpty()) {
            val fallbackDesc = Jsoup.parse(info.str("description")).text().trim().ifBlank { article.summary }
            if (fallbackDesc.isNotBlank()) {
                blocks.add(BiliArticleBlock.Paragraph(fallbackDesc))
            }
        }

        val updatedItem = article.copy(
            title = info.str("title").trim().ifBlank { article.title },
            coverUrl = coverUrl,
            imageUrls = originImages.toList().take(9),
            authorName = authorName,
            authorMid = authorMid,
            authorAvatar = avatar.ifBlank { article.authorAvatar },
            categoryName = categoryName,
            viewCount = info.long("viewCount", article.viewCount),
            likeCount = info.long("likeCount", article.likeCount).coerceAtLeast(info.long("bananaCount", 0L)),
            replyCount = info.long("commentCount", article.replyCount),
            favoriteCount = info.long("stowCount", article.favoriteCount),
            publishTimeSec = pubSec,
            commentOid = article.id,
            commentType = BiliArticleItem.ACFUN_COMMENT_TYPE,
        )

        BiliArticleDetail(
            item = updatedItem,
            blocks = blocks,
            originImages = originImages.toList(),
            readUrl = url,
        )
    }

    /**
     * Fetches AcFun article comments (sourceType=3).
     */
    suspend fun getArticleComments(
        articleId: Long,
        page: Int = 1,
    ): CommentPageResult = withContext(Dispatchers.IO) {
        if (articleId <= 0L) return@withContext CommentPageResult(0L, 0L, emptyList(), false)
        val url = "https://www.acfun.cn/rest/pc-direct/comment/list?sourceId=$articleId&sourceType=3&page=${page.coerceAtLeast(1)}"
        val req = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", UA)
            .header("Referer", "https://www.acfun.cn/a/ac$articleId")
            .build()

        val bodyStr = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("A站评论加载失败 (HTTP ${resp.code})")
            resp.body?.string().orEmpty()
        }

        val root = json.parseToJsonElement(bodyStr).asObj()
            ?: return@withContext CommentPageResult(articleId, 0L, emptyList(), false)
        if (root.int("result", -1) != 0) {
            return@withContext CommentPageResult(articleId, 0L, emptyList(), false)
        }

        val totalCount = root.long("totalCount", 0L)
        val totalPage = root.int("totalPage", 1)
        val curPage = root.int("curPage", page)
        val rootArr = root["rootComments"] as? JsonArray ?: JsonArray(emptyList())
        val subMap = root["subCommentsMap"].asObj()

        val comments = ArrayList<BiliComment>(rootArr.size)
        for (el in rootArr) {
            val c = el.asObj() ?: continue
            val cid = c.long("cid", 0L)
            if (cid <= 0L) continue
            val subReplies = parseSubComments(subMap?.get(cid.toString()).asObj(), articleId)
            comments.add(parseCommentObject(c, articleId, subReplies))
        }

        CommentPageResult(
            aid = articleId,
            totalCount = totalCount.coerceAtLeast(comments.size.toLong()),
            comments = comments,
            hasMore = curPage < totalPage && comments.isNotEmpty(),
        )
    }

    private fun parseSubComments(subWrapper: JsonObject?, articleId: Long): List<BiliComment> {
        val arr = subWrapper?.get("subComments") as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            if (obj.long("cid", 0L) <= 0L) return@mapNotNull null
            parseCommentObject(obj, articleId, emptyList())
        }.take(5)
    }

    private fun parseCommentObject(
        c: JsonObject,
        articleId: Long,
        subReplies: List<BiliComment>,
    ): BiliComment {
        val cid = c.long("cid", 0L)
        val headArr = c["headUrl"] as? JsonArray
        val avatar = normalizeImageUrl(headArr?.firstOrNull()?.asObj()?.str("url").orEmpty())
        val rawContent = c.str("content")
        val cleanText = cleanAcFunCommentText(rawContent)
        val ts = c.long("timestamp", 0L)
        val timeText = c.str("postDate").ifBlank { formatTimestamp(ts) }

        return BiliComment(
            rpid = cid,
            aid = articleId,
            userName = c.str("userName").ifBlank { "A站Acer" },
            userAvatar = avatar,
            userLevel = 0,
            isUpAuthor = c.bool("isUp", false),
            isPinned = c.bool("isHead", false),
            message = cleanText.ifBlank { "[表情]" },
            likeCount = c.long("likeCount", 0L),
            replyCount = c.int("subCommentCount", subReplies.size),
            timeDesc = timeText,
            location = c.str("ipLocation"),
            subReplies = subReplies,
        )
    }

    private fun parseHtmlToBlocks(
        html: String,
        blocks: MutableList<BiliArticleBlock>,
        originImages: LinkedHashSet<String>,
    ) {
        val doc = Jsoup.parseBodyFragment(html)
        val body = doc.body()

        fun walk(el: Element) {
            for (child in el.children()) {
                val tag = child.tagName().lowercase(Locale.ROOT)
                when (tag) {
                    "h1", "h2", "h3", "h4" -> {
                        val t = child.text().trim()
                        if (t.isNotBlank()) blocks.add(BiliArticleBlock.Heading(t))
                    }
                    "hr" -> blocks.add(BiliArticleBlock.Divider)
                    "blockquote" -> {
                        val t = child.text().trim()
                        if (t.isNotBlank()) blocks.add(BiliArticleBlock.Quote(t))
                    }
                    "img" -> {
                        val src = normalizeImageUrl(child.attr("src").ifBlank { child.attr("data-src") })
                        if (src.isNotBlank()) {
                            originImages.add(src)
                            blocks.add(BiliArticleBlock.Image(src, child.attr("alt").trim()))
                        }
                    }
                    "p", "div", "figure", "section", "li" -> {
                        val imgs = child.select("img")
                        val ownText = child.text().trim()
                        if (imgs.isEmpty()) {
                            if (ownText.isNotBlank()) {
                                blocks.add(BiliArticleBlock.Paragraph(ownText))
                            }
                        } else if (child.children().any { it.tagName().lowercase(Locale.ROOT) in setOf("p", "div", "figure", "blockquote", "h1", "h2", "h3") }) {
                            walk(child)
                        } else {
                            if (ownText.isNotBlank()) {
                                blocks.add(BiliArticleBlock.Paragraph(ownText))
                            }
                            for (img in imgs) {
                                val src = normalizeImageUrl(img.attr("src").ifBlank { img.attr("data-src") })
                                if (src.isNotBlank()) {
                                    originImages.add(src)
                                    blocks.add(BiliArticleBlock.Image(src, img.attr("alt").trim()))
                                }
                            }
                        }
                    }
                    else -> {
                        val imgs = child.select("img")
                        val txt = child.text().trim()
                        if (txt.isNotBlank()) blocks.add(BiliArticleBlock.Paragraph(txt))
                        for (img in imgs) {
                            val src = normalizeImageUrl(img.attr("src").ifBlank { img.attr("data-src") })
                            if (src.isNotBlank()) {
                                originImages.add(src)
                                blocks.add(BiliArticleBlock.Image(src, img.attr("alt").trim()))
                            }
                        }
                    }
                }
            }
        }

        walk(body)
        if (blocks.isEmpty()) {
            val plain = body.text().trim()
            if (plain.isNotBlank()) {
                blocks.add(BiliArticleBlock.Paragraph(plain))
            }
            for (img in body.select("img")) {
                val src = normalizeImageUrl(img.attr("src").ifBlank { img.attr("data-src") })
                if (src.isNotBlank()) {
                    originImages.add(src)
                    blocks.add(BiliArticleBlock.Image(src, img.attr("alt").trim()))
                }
            }
        }
    }

    private fun extractWindowJson(html: String, marker: String): String? {
        val idx = html.indexOf(marker)
        if (idx < 0) return null
        val start = html.indexOf('{', idx + marker.length)
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until html.length) {
            val ch = html[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
            } else {
                when (ch) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) {
                            return html.substring(start, i + 1)
                        }
                    }
                }
            }
        }
        return null
    }

    private fun cleanAcFunCommentText(raw: String): String {
        val noEmot = raw.replace(Regex("\\[emot=[^\\]]+\\]"), "[表情]")
            .replace(Regex("\\[at\\s+uid=\\d+\\](.*?)\\[/at\\]"), "$1")
            .replace(Regex("\\[img=[^\\]]*\\][^\\[]*\\[/img\\]"), "[图片]")
        return Jsoup.parse(noEmot).text().trim()
    }

    private fun formatTimestamp(ms: Long): String {
        if (ms <= 0L) return ""
        return runCatching {
            SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(ms))
        }.getOrDefault("")
    }

    private fun normalizeImageUrl(raw: String): String {
        val s = raw.trim()
        if (s.isBlank()) return ""
        return when {
            s.startsWith("//") -> "https:$s"
            s.startsWith("http://") -> "https://${s.removePrefix("http://")}"
            else -> s
        }
    }

    private fun defaultRealmName(realmId: Int): String = when (realmId) {
        13 -> "动漫杂谈"
        14 -> "美图转载"
        15 -> "漫画文学"
        31 -> "COS·潮玩"
        else -> "二次元"
    }

    private fun parseCursorToken(token: String): Map<Int, String> {
        if (token.isBlank()) return emptyMap()
        val map = LinkedHashMap<Int, String>()
        token.split('|').forEach { part ->
            val eq = part.indexOf('=')
            if (eq > 0) {
                val rid = part.substring(0, eq).toIntOrNull()
                val cur = part.substring(eq + 1)
                if (rid != null && cur.isNotBlank()) map[rid] = cur
            }
        }
        return map
    }

    private fun encodeCursorToken(map: Map<Int, String>): String =
        map.entries.joinToString("|") { "${it.key}=${it.value}" }

    private fun JsonElement?.asObj(): JsonObject? = this as? JsonObject
    private fun JsonObject.str(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.long(key: String, default: Long): Long = (this[key] as? JsonPrimitive)?.longOrNull ?: default
    private fun JsonObject.int(key: String, default: Int): Int = (this[key] as? JsonPrimitive)?.intOrNull ?: default
    private fun JsonObject.bool(key: String, default: Boolean): Boolean =
        (this[key] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: default
}
