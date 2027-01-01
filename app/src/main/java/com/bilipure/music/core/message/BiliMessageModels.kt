package com.bilipure.music.core.message

/**
 * Tabs in the Bilibili Personal Message & Notification Center.
 */
enum class BiliMessageTab(val label: String, val webUrl: String) {
    DIRECT_MESSAGES("私信", "https://message.bilibili.com/#/whisper"),
    REPLIES("回复", "https://message.bilibili.com/#/reply"),
    MENTIONS("@我的", "https://message.bilibili.com/#/at"),
    LIKES_AND_FAVS("赞和收藏", "https://message.bilibili.com/#/love"),
    SYSTEM("系统通知", "https://message.bilibili.com/#/system"),
}

/**
 * Exact unread counters returned by Bilibili's official unread endpoints.
 * Guarantees zero double-counting between aggregate counts and per-tab sub-counts.
 */
data class BiliMessageUnreadSummary(
    val dmFollowUnread: Int = 0,
    val dmUnfollowUnread: Int = 0,
    val replyUnread: Int = 0,
    val atUnread: Int = 0,
    val likeUnread: Int = 0,
    val systemUnread: Int = 0,
    val hasUnknownUnreadDot: Boolean = false,
    val fetchedAtMs: Long = 0L,
) {
    val dmUnread: Int get() = (dmFollowUnread + dmUnfollowUnread).coerceAtLeast(0)
    val totalUnread: Int
        get() = (dmUnread + replyUnread.coerceAtLeast(0) + atUnread.coerceAtLeast(0) +
            likeUnread.coerceAtLeast(0) + systemUnread.coerceAtLeast(0)).coerceAtLeast(0)

    fun badgeText(): String? = when {
        totalUnread > 99 -> "99+"
        totalUnread > 0 -> totalUnread.toString()
        else -> null
    }

    fun tabUnreadCount(tab: BiliMessageTab): Int = when (tab) {
        BiliMessageTab.DIRECT_MESSAGES -> dmUnread
        BiliMessageTab.REPLIES -> replyUnread.coerceAtLeast(0)
        BiliMessageTab.MENTIONS -> atUnread.coerceAtLeast(0)
        BiliMessageTab.LIKES_AND_FAVS -> likeUnread.coerceAtLeast(0)
        BiliMessageTab.SYSTEM -> systemUnread.coerceAtLeast(0)
    }
}

/**
 * Real Bilibili private DM conversation summary (`session_svr/get_sessions`).
 */
data class BiliDmSession(
    val talkerId: Long,
    val sessionType: Int = 1,
    val talkerName: String,
    val talkerAvatar: String = "",
    val lastMessagePreview: String = "",
    val lastMessageTimestampSec: Long = 0L,
    val unreadCount: Int = 0,
    val maxSeqno: Long = 0L,
    val ackSeqno: Long = 0L,
    val isOfficialAccount: Boolean = false,
) {
    val officialWebUrl: String get() = "https://message.bilibili.com/#/whisper/mid$talkerId"
}

/**
 * Real Bilibili private DM message entry (`svr_sync/fetch_session_msgs`).
 */
data class BiliDmMessageItem(
    val msgKey: Long,
    val msgSeqno: Long,
    val senderUid: Long,
    val msgType: Int,
    val previewText: String,
    val imageUrl: String = "",
    val timestampSec: Long,
    val isFromSelf: Boolean,
)

enum class BiliNotificationKind {
    REPLY,
    AT_MENTION,
    LIKE,
    SYSTEM,
}

/**
 * Real Bilibili interaction or system notification item (`/x/msgfeed/reply`, `/at`, `/like`, `/sys-msg`).
 * Strictly distinguishes received interaction notifications from user's own bookmarks/favorites.
 */
data class BiliNotificationItem(
    val id: String,
    val kind: BiliNotificationKind,
    val senderMid: Long = 0L,
    val senderName: String = "",
    val senderAvatar: String = "",
    val extraUserCount: Int = 0,
    val title: String = "",
    val body: String = "",
    val targetTitle: String = "",
    val targetCoverUrl: String = "",
    val targetUri: String = "",
    val targetBusiness: String = "",
    val timestampSec: Long = 0L,
    val isUnread: Boolean = false,
)
