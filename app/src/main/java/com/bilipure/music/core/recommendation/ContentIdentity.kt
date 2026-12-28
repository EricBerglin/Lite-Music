package com.bilipure.music.core.recommendation

import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.domain.model.BiliVideoItem
import java.util.Locale

/**
 * Unified, platform-namespaced identity helpers ensuring Bilibili, AcFun, YouTube,
 * Huya, Douyu, Twitch content IDs, numeric IDs, author IDs, and live sessions NEVER collide.
 */
object ContentIdentity {

    fun videoPlatformOf(video: BiliVideoItem): String {
        val raw = video.sourcePlatform.trim().lowercase(Locale.ROOT)
        return when {
            raw == "acfun" || video.bvid.startsWith("ac", ignoreCase = true) -> "acfun"
            raw == "youtube" || video.bvid.startsWith("yt_", ignoreCase = true) -> "youtube"
            else -> "bilibili"
        }
    }

    /** Canonical global ID: e.g. `bilibili:video:BV1xx`, `acfun:video:ac12345`. */
    fun canonicalVideoId(video: BiliVideoItem): String {
        val plat = videoPlatformOf(video)
        val rawId = video.bvid.trim().ifBlank { "aid_${video.aid}" }
        return "$plat:video:$rawId"
    }

    fun canonicalVideoId(platform: String, rawId: String): String {
        val plat = platform.trim().lowercase(Locale.ROOT).ifBlank { "bilibili" }
        return "$plat:video:${rawId.trim()}"
    }

    /** Secondary ID isolated by platform so Bilibili aid=100 never collides with AcFun dougaId=100. */
    fun secondaryVideoId(video: BiliVideoItem): String {
        if (video.aid <= 0L) return ""
        val plat = videoPlatformOf(video)
        return "$plat:aid:${video.aid}"
    }

    /** Author ID isolated by platform so Bilibili mid=100 never collides with AcFun uid=100. */
    fun canonicalAuthorId(video: BiliVideoItem): String {
        val plat = videoPlatformOf(video)
        return if (video.authorMid > 0L) {
            "$plat:author:${video.authorMid}"
        } else {
            "$plat:author_name:${video.authorName.trim().lowercase(Locale.ROOT)}"
        }
    }

    fun canonicalAuthorId(platform: String, authorMid: Long, authorName: String = ""): String {
        val plat = platform.trim().lowercase(Locale.ROOT).ifBlank { "bilibili" }
        return if (authorMid > 0L) {
            "$plat:author:$authorMid"
        } else {
            "$plat:author_name:${authorName.trim().lowercase(Locale.ROOT)}"
        }
    }

    /** Canonical live room ID: e.g. `huya:live:123456`. */
    fun canonicalLiveRoomId(room: LiveRoom): String =
        "${room.platform.name.lowercase(Locale.ROOT)}:live:${room.roomId.trim()}"

    fun canonicalLiveRoomId(platform: LivePlatform, roomId: String): String =
        "${platform.name.lowercase(Locale.ROOT)}:live:${roomId.trim()}"

    fun canonicalLiveAnchorId(room: LiveRoom): String {
        val plat = room.platform.name.lowercase(Locale.ROOT)
        return if (room.anchorUid > 0L) {
            "$plat:anchor:${room.anchorUid}"
        } else {
            "$plat:anchor_room:${room.roomId.trim()}"
        }
    }

    /**
     * Derives a session fingerprint for a live broadcast.
     * When a platform doesn't expose a native broadcast session ID, combines liveStatus + roomId +
     * normalized title/start-time bucket so when an anchor goes offline and restarts a new stream,
     * the new session is eligible for recommendation again.
     */
    fun liveSessionKey(room: LiveRoom, nowMs: Long = System.currentTimeMillis()): String {
        val base = canonicalLiveRoomId(room)
        // 6-hour rolling window bucket combined with normalized title prefix distinguishes new broadcasts
        val timeBucket = nowMs / (6L * 60L * 60L * 1000L)
        val titleHash = room.title.trim().lowercase(Locale.ROOT).take(24).hashCode()
        return "$base:s_${timeBucket}_$titleHash"
    }

    /** Stream cache key isolating platform, id, cid/page, quality, and login state. */
    fun streamCacheKey(
        platform: String,
        videoId: String,
        cid: Long,
        preferredQn: Int,
        isLoggedIn: Boolean,
    ): String = "${platform.lowercase(Locale.ROOT)}:${videoId.trim()}:c$cid:q$preferredQn:u${if (isLoggedIn) 1 else 0}"
}
