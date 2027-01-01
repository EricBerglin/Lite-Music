package com.bilipure.music.core.message

import com.bilipure.music.core.network.BiliApiException
import com.bilipure.music.core.network.BiliHttpClient
import com.bilipure.music.core.network.asArr
import com.bilipure.music.core.network.asObj
import com.bilipure.music.core.network.int
import com.bilipure.music.core.network.long
import com.bilipure.music.core.network.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Authentic Bilibili Personal Message & Notification API Service.
 *
 * Privacy & platform-compliance rules:
 * - Strictly uses the user's already-authenticated Bilibili Cookie session (`BiliHttpClient`).
 * - NEVER logs DM bodies, NEVER feeds messages to AI/recommendation engines, NEVER persists private
 *   messages to public caches or cross-account storage.
 * - NEVER fabricates "received favorite" notifications — Bilibili's public web `/x/msgfeed/like`
 *   endpoint only returns received likes, so UI transparently reflects platform capability.
 */
interface BiliMessageDataSource {
    suspend fun fetchUnreadSummary(): BiliMessageUnreadSummary
    suspend fun fetchDmSessions(size: Int = 30): List<BiliDmSession>
    suspend fun fetchSessionMessages(talkerId: Long, myMid: Long, size: Int = 30): List<BiliDmMessageItem>
    suspend fun ackDmSession(talkerId: Long, sessionType: Int, ackSeqno: Long): Boolean
    suspend fun fetchReplies(): List<BiliNotificationItem>
    suspend fun fetchMentions(): List<BiliNotificationItem>
    suspend fun fetchLikes(): List<BiliNotificationItem>
    suspend fun fetchSystemNotices(): List<BiliNotificationItem>
}

class BiliMessageService(
    private val http: BiliHttpClient,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) : BiliMessageDataSource {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    companion object {
        private const val MSG_REFERER = "https://message.bilibili.com/"
        private const val MSG_ORIGIN = "https://message.bilibili.com"

        /**
         * Safely extracts human-readable preview text from Bilibili's serialized DM `content` JSON
         * without throwing on unknown message types or leaking raw JSON noise.
         */
        fun parseDmContentPreview(msgType: Int, rawContent: String, jsonCodec: Json = Json { ignoreUnknownKeys = true; isLenient = true }): Pair<String, String> {
            val trimmed = rawContent.trim()
            if (trimmed.isBlank()) return "" to ""
            val obj = runCatching { jsonCodec.parseToJsonElement(trimmed).asObj() }.getOrNull()
            return when (msgType) {
                1 -> { // Plain text
                    val text = obj?.str("content")?.ifBlank { obj.str("text") } ?: trimmed
                    text to ""
                }
                2 -> { // Image
                    val imgUrl = normalizeImageUrl(obj?.str("url").orEmpty())
                    "[图片]" to imgUrl
                }
                5 -> "[已撤回一条消息]" to ""
                6 -> { // Sticker / custom emote
                    val desc = obj?.str("text")?.takeIf { it.isNotBlank() } ?: "[表情]"
                    val url = normalizeImageUrl(obj?.str("url").orEmpty())
                    desc to url
                }
                7 -> { // Shared video/dynamic/article card
                    val title = obj?.str("title").orEmpty().ifBlank { obj?.str("headline").orEmpty() }
                    (if (title.isNotBlank()) "[分享] $title" else "[分享内容]") to normalizeImageUrl(obj?.str("thumb").orEmpty())
                }
                10, 11, 12, 13 -> { // System / notification card in DM
                    val title = obj?.str("title").orEmpty()
                    val text = obj?.str("text").orEmpty()
                    val combined = listOf(title, text).filter { it.isNotBlank() }.joinToString(" · ")
                    (combined.ifBlank { "[通知卡片]" }) to ""
                }
                else -> {
                    val fallback = obj?.str("content")?.ifBlank { obj.str("title") }?.ifBlank { obj.str("text") }.orEmpty()
                    (fallback.ifBlank { "[不支持的消息类型，请在官方消息页查看]" }) to ""
                }
            }
        }

        private fun normalizeImageUrl(raw: String): String {
            val t = raw.trim()
            return when {
                t.isBlank() -> ""
                t.startsWith("//") -> "https:$t"
                t.startsWith("http://") -> t.replaceFirst("http://", "https://")
                else -> t
            }
        }
    }

    override suspend fun fetchUnreadSummary(): BiliMessageUnreadSummary = withContext(Dispatchers.IO) {
        if (!http.cookieJar.isLoggedIn()) return@withContext BiliMessageUnreadSummary(fetchedAtMs = clockMs())
        coroutineScope {
            val feedJob = async {
                runCatching {
                    http.getBiliJson(
                        baseUrl = "https://api.bilibili.com/x/msgfeed/unread",
                        params = mapOf("build" to "0", "mobi_app" to "web"),
                        referer = MSG_REFERER,
                        origin = MSG_ORIGIN,
                    )["data"].asObj()
                }.getOrNull()
            }
            val dmJob = async {
                runCatching {
                    http.getBiliJson(
                        baseUrl = "https://api.vc.bilibili.com/session_svr/v1/session_svr/single_unread",
                        params = mapOf("unread_type" to "0", "show_unfollow_list" to "1", "build" to "0", "mobi_app" to "web"),
                        referer = MSG_REFERER,
                        origin = MSG_ORIGIN,
                    )["data"].asObj()
                }.getOrNull()
            }
            val feedData = feedJob.await()
            val dmData = dmJob.await()
            BiliMessageUnreadSummary(
                dmFollowUnread = dmData?.int("follow_unread", 0)?.coerceAtLeast(0) ?: 0,
                dmUnfollowUnread = dmData?.int("unfollow_unread", 0)?.coerceAtLeast(0) ?: 0,
                replyUnread = feedData?.int("reply", 0)?.coerceAtLeast(0) ?: 0,
                atUnread = feedData?.int("at", 0)?.coerceAtLeast(0) ?: 0,
                likeUnread = feedData?.int("like", 0)?.coerceAtLeast(0) ?: 0,
                systemUnread = feedData?.int("sys_msg", 0)?.coerceAtLeast(0) ?: 0,
                fetchedAtMs = clockMs(),
            )
        }
    }

    override suspend fun fetchDmSessions(size: Int): List<BiliDmSession> = withContext(Dispatchers.IO) {
        if (!http.cookieJar.isLoggedIn()) return@withContext emptyList()
        val root = http.getBiliJson(
            baseUrl = "https://api.vc.bilibili.com/session_svr/v1/session_svr/get_sessions",
            params = mapOf(
                "session_type" to "1",
                "group_fold" to "1",
                "unfollow_fold" to "0",
                "sort_rule" to "2",
                "size" to size.coerceIn(10, 40).toString(),
                "build" to "0",
                "mobi_app" to "web",
            ),
            referer = MSG_REFERER,
            origin = MSG_ORIGIN,
        )
        val data = root["data"].asObj() ?: return@withContext emptyList()
        val list = data["session_list"].asArr().orEmpty()
        val rawSessions = list.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val talkerId = obj.long("talker_id", 0L)
            if (talkerId <= 0L) return@mapNotNull null
            val sessionType = obj.int("session_type", 1)
            val unread = obj.int("unread_count", 0).coerceAtLeast(0)
            val maxSeqno = obj.long("max_seqno", 0L)
            val ackSeqno = obj.long("ack_seqno", 0L)
            val accountInfo = obj["account_info"].asObj()
            val lastMsg = obj["last_msg"].asObj()
            val msgType = lastMsg?.int("msg_type", 1) ?: 1
            val rawContent = lastMsg?.str("content").orEmpty()
            val (preview, _) = parseDmContentPreview(msgType, rawContent, json)
            val ts = lastMsg?.long("timestamp", 0L)?.takeIf { it > 0L } ?: obj.long("session_ts", 0L) / 1_000_000L
            BiliDmSession(
                talkerId = talkerId,
                sessionType = sessionType,
                talkerName = accountInfo?.str("name").orEmpty(),
                talkerAvatar = normalizeImageUrl(accountInfo?.str("pic_url").orEmpty()),
                lastMessagePreview = preview.ifBlank { "点击查看会话" },
                lastMessageTimestampSec = ts,
                unreadCount = unread,
                maxSeqno = maxSeqno,
                ackSeqno = ackSeqno,
                isOfficialAccount = accountInfo != null,
            )
        }

        // Batch resolve user names & avatars for standard user talkers missing account_info
        val missingUids = rawSessions.filter { it.talkerName.isBlank() && it.sessionType == 1 }
            .map { it.talkerId }
            .distinct()
            .take(30)
        val userCards = if (missingUids.isNotEmpty()) fetchUserCardsBatch(missingUids) else emptyMap()
        rawSessions.map { s ->
            val card = userCards[s.talkerId]
            s.copy(
                talkerName = s.talkerName.ifBlank { card?.first?.takeIf { it.isNotBlank() } ?: "B站用户 ${s.talkerId}" },
                talkerAvatar = s.talkerAvatar.ifBlank { card?.second.orEmpty() },
            )
        }
    }

    private suspend fun fetchUserCardsBatch(uids: List<Long>): Map<Long, Pair<String, String>> {
        if (uids.isEmpty()) return emptyMap()
        return runCatching {
            val root = http.getBiliJson(
                baseUrl = "https://api.vc.bilibili.com/account/v1/user/cards",
                params = mapOf("uids" to uids.joinToString(",")),
                referer = MSG_REFERER,
                origin = MSG_ORIGIN,
            )
            val arr = root["data"].asArr().orEmpty()
            val out = HashMap<Long, Pair<String, String>>(arr.size)
            for (el in arr) {
                val obj = el.asObj() ?: continue
                val mid = obj.long("mid", 0L)
                if (mid > 0L) {
                    out[mid] = obj.str("name") to normalizeImageUrl(obj.str("face"))
                }
            }
            out
        }.getOrDefault(emptyMap())
    }

    override suspend fun fetchSessionMessages(talkerId: Long, myMid: Long, size: Int): List<BiliDmMessageItem> = withContext(Dispatchers.IO) {
        if (!http.cookieJar.isLoggedIn() || talkerId <= 0L) return@withContext emptyList()
        val root = http.getBiliJson(
            baseUrl = "https://api.vc.bilibili.com/svr_sync/v1/svr_sync/fetch_session_msgs",
            params = mapOf(
                "talker_id" to talkerId.toString(),
                "session_type" to "1",
                "size" to size.coerceIn(10, 40).toString(),
                "build" to "0",
                "mobi_app" to "web",
            ),
            referer = MSG_REFERER,
            origin = MSG_ORIGIN,
        )
        val data = root["data"].asObj() ?: return@withContext emptyList()
        val list = data["messages"].asArr().orEmpty()
        list.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val msgKey = obj.long("msg_key", 0L)
            val seqno = obj.long("msg_seqno", 0L)
            val senderUid = obj.long("sender_uid", 0L)
            val msgType = obj.int("msg_type", 1)
            val rawContent = obj.str("content")
            val (preview, imgUrl) = parseDmContentPreview(msgType, rawContent, json)
            val ts = obj.long("timestamp", 0L)
            BiliDmMessageItem(
                msgKey = msgKey,
                msgSeqno = seqno,
                senderUid = senderUid,
                msgType = msgType,
                previewText = preview,
                imageUrl = imgUrl,
                timestampSec = ts,
                isFromSelf = myMid > 0L && senderUid == myMid,
            )
        }.reversed() // Chronological order (oldest -> newest)
    }

    override suspend fun ackDmSession(talkerId: Long, sessionType: Int, ackSeqno: Long): Boolean = withContext(Dispatchers.IO) {
        val csrf = http.cookieJar.csrfToken()
        if (!http.cookieJar.isLoggedIn() || csrf.isBlank() || talkerId <= 0L || ackSeqno <= 0L) return@withContext false
        runCatching {
            val resp = http.postForm(
                url = "https://api.vc.bilibili.com/session_svr/v1/session_svr/update_ack",
                fields = mapOf(
                    "talker_id" to talkerId.toString(),
                    "session_type" to sessionType.toString(),
                    "ack_seqno" to ackSeqno.toString(),
                    "build" to "0",
                    "mobi_app" to "web",
                    "csrf_token" to csrf,
                    "csrf" to csrf,
                ),
            )
            resp.int("code", -1) == 0
        }.getOrDefault(false)
    }

    override suspend fun fetchReplies(): List<BiliNotificationItem> = withContext(Dispatchers.IO) {
        if (!http.cookieJar.isLoggedIn()) return@withContext emptyList()
        val root = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/msgfeed/reply",
            params = mapOf("build" to "0", "mobi_app" to "web"),
            referer = MSG_REFERER,
            origin = MSG_ORIGIN,
        )
        val items = root["data"].asObj()?.get("items").asArr().orEmpty()
        items.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val id = obj.long("id", 0L).takeIf { it > 0L }?.toString() ?: return@mapNotNull null
            val user = obj["user"].asObj()
            val item = obj["item"].asObj()
            BiliNotificationItem(
                id = "reply:$id",
                kind = BiliNotificationKind.REPLY,
                senderMid = user?.long("mid", 0L) ?: 0L,
                senderName = user?.str("nickname").orEmpty().ifBlank { "B站用户" },
                senderAvatar = normalizeImageUrl(user?.str("avatar").orEmpty()),
                title = "回复了你的${item?.str("business").orEmpty().ifBlank { "内容" }}",
                body = item?.str("source_content").orEmpty(),
                targetTitle = item?.str("title").orEmpty().ifBlank { item?.str("target_reply_content").orEmpty() },
                targetCoverUrl = normalizeImageUrl(item?.str("image").orEmpty()),
                targetUri = item?.str("uri").orEmpty().ifBlank { item?.str("native_uri").orEmpty() },
                targetBusiness = item?.str("business").orEmpty(),
                timestampSec = obj.long("reply_time", 0L),
            )
        }
    }

    override suspend fun fetchMentions(): List<BiliNotificationItem> = withContext(Dispatchers.IO) {
        if (!http.cookieJar.isLoggedIn()) return@withContext emptyList()
        val root = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/msgfeed/at",
            params = mapOf("build" to "0", "mobi_app" to "web"),
            referer = MSG_REFERER,
            origin = MSG_ORIGIN,
        )
        val items = root["data"].asObj()?.get("items").asArr().orEmpty()
        items.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val id = obj.long("id", 0L).takeIf { it > 0L }?.toString() ?: return@mapNotNull null
            val user = obj["user"].asObj()
            val item = obj["item"].asObj()
            BiliNotificationItem(
                id = "at:$id",
                kind = BiliNotificationKind.AT_MENTION,
                senderMid = user?.long("mid", 0L) ?: 0L,
                senderName = user?.str("nickname").orEmpty().ifBlank { "B站用户" },
                senderAvatar = normalizeImageUrl(user?.str("avatar").orEmpty()),
                title = "在${item?.str("business").orEmpty().ifBlank { "动态" }}中 @ 了你",
                body = item?.str("source_content").orEmpty(),
                targetTitle = item?.str("title").orEmpty(),
                targetCoverUrl = normalizeImageUrl(item?.str("image").orEmpty()),
                targetUri = item?.str("uri").orEmpty().ifBlank { item?.str("native_uri").orEmpty() },
                targetBusiness = item?.str("business").orEmpty(),
                timestampSec = obj.long("at_time", 0L),
            )
        }
    }

    override suspend fun fetchLikes(): List<BiliNotificationItem> = withContext(Dispatchers.IO) {
        if (!http.cookieJar.isLoggedIn()) return@withContext emptyList()
        val root = http.getBiliJson(
            baseUrl = "https://api.bilibili.com/x/msgfeed/like",
            params = mapOf("build" to "0", "mobi_app" to "web"),
            referer = MSG_REFERER,
            origin = MSG_ORIGIN,
        )
        val data = root["data"].asObj() ?: return@withContext emptyList()
        val latest = data["latest"].asObj()?.get("items").asArr().orEmpty()
        val total = data["total"].asObj()?.get("items").asArr().orEmpty()
        val seen = HashSet<String>()
        val result = ArrayList<BiliNotificationItem>()
        fun appendList(arr: List<JsonElement>, unreadFlag: Boolean) {
            for (el in arr) {
                val obj = el.asObj() ?: continue
                val id = obj.long("id", 0L).takeIf { it > 0L }?.toString() ?: continue
                val key = "like:$id"
                if (!seen.add(key)) continue
                val users = obj["users"].asArr().orEmpty()
                val firstUser = users.firstOrNull()?.asObj()
                val counts = obj.int("counts", users.size).coerceAtLeast(1)
                val item = obj["item"].asObj()
                val firstName = firstUser?.str("nickname").orEmpty().ifBlank { "B站用户" }
                val headline = if (counts > 1) "$firstName 等 $counts 人赞了你的${item?.str("business").orEmpty().ifBlank { "内容" }}"
                else "$firstName 赞了你的${item?.str("business").orEmpty().ifBlank { "内容" }}"
                result += BiliNotificationItem(
                    id = key,
                    kind = BiliNotificationKind.LIKE,
                    senderMid = firstUser?.long("mid", 0L) ?: 0L,
                    senderName = firstName,
                    senderAvatar = normalizeImageUrl(firstUser?.str("avatar").orEmpty()),
                    extraUserCount = (counts - 1).coerceAtLeast(0),
                    title = headline,
                    body = item?.str("title").orEmpty().ifBlank { item?.str("desc").orEmpty() },
                    targetTitle = item?.str("title").orEmpty(),
                    targetCoverUrl = normalizeImageUrl(item?.str("image").orEmpty()),
                    targetUri = item?.str("uri").orEmpty().ifBlank { item?.str("native_uri").orEmpty() },
                    targetBusiness = item?.str("business").orEmpty(),
                    timestampSec = obj.long("like_time", 0L),
                    isUnread = unreadFlag,
                )
            }
        }
        appendList(latest, unreadFlag = true)
        appendList(total, unreadFlag = false)
        result
    }

    override suspend fun fetchSystemNotices(): List<BiliNotificationItem> = withContext(Dispatchers.IO) {
        if (!http.cookieJar.isLoggedIn()) return@withContext emptyList()
        val csrf = http.cookieJar.csrfToken()
        val params = buildMap {
            put("page_size", "20")
            put("build", "0")
            put("mobi_app", "web")
            if (csrf.isNotBlank()) put("csrf", csrf)
        }
        val root = try {
            http.getBiliJson(
                baseUrl = "https://message.bilibili.com/x/sys-msg/query_user_notify",
                params = params,
                referer = MSG_REFERER,
                origin = MSG_ORIGIN,
            )
        } catch (_: BiliApiException) {
            return@withContext emptyList()
        }
        val data = root["data"].asObj() ?: return@withContext emptyList()
        val list = data["system_notify_list"].asArr().orEmpty()
        list.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val id = obj.long("id", 0L).takeIf { it > 0L }?.toString() ?: return@mapNotNull null
            BiliNotificationItem(
                id = "sys:$id",
                kind = BiliNotificationKind.SYSTEM,
                senderName = "哔哩哔哩系统通知",
                title = obj.str("title").ifBlank { "系统通知" },
                body = obj.str("content"),
                timestampSec = obj.long("time_at", 0L),
            )
        }
    }
}
