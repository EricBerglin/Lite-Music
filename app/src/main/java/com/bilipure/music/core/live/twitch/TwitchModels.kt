package com.bilipure.music.core.live.twitch

import kotlinx.serialization.Serializable

/**
 * Twitch brand recognition accent (#9146FF), scoped strictly to Twitch widgets
 * without altering MikuMiku's global app theme.
 */
const val TWITCH_BRAND_COLOR_HEX = 0xFF9146FF

@Serializable
enum class TwitchLanguageFilter(
    val id: String,
    val labelZh: String,
    val apiCode: String?,
) {
    ALL("all", "全部", null),
    ZH("zh", "中文", "zh"),
    EN("en", "英文", "en"),
    JA("ja", "日文", "ja"),
    KO("ko", "韩文", "ko"),
    OTHER("other", "其他", null);

    companion object {
        val MAJOR_CODES: Set<String> = setOf("zh", "en", "ja", "ko")

        fun fromId(raw: String?): TwitchLanguageFilter =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: ALL

        fun displayBadge(code: String?): String = when (code?.trim()?.lowercase()) {
            "zh" -> "中文"
            "en" -> "EN"
            "ja" -> "日本語"
            "ko" -> "한국어"
            "es" -> "ES"
            "fr" -> "FR"
            "de" -> "DE"
            "ru" -> "RU"
            "pt" -> "PT"
            null, "" -> ""
            else -> code.trim().uppercase().take(4)
        }
    }
}

@Serializable
data class TwitchGameItem(
    val id: String,
    val name: String,
    val boxArtUrl: String = "",
)

@Serializable
data class TwitchStreamItem(
    val id: String,
    val userId: String,
    val userLogin: String,
    val userName: String,
    val gameId: String = "",
    val gameName: String = "",
    val title: String = "",
    val viewerCount: Long = 0L,
    val startedAt: String = "",
    val language: String = "",
    val thumbnailUrl: String = "",
    val profileImageUrl: String = "",
    val broadcasterDescription: String = "",
)

@Serializable
data class TwitchChannelSearchItem(
    val id: String,
    val broadcasterLogin: String,
    val displayName: String,
    val gameId: String = "",
    val gameName: String = "",
    val isLive: Boolean = false,
    val title: String = "",
    val thumbnailUrl: String = "",
    val language: String = "",
)

@Serializable
data class TwitchUserItem(
    val id: String,
    val login: String,
    val displayName: String,
    val description: String = "",
    val profileImageUrl: String = "",
    val offlineImageUrl: String = "",
)

@Serializable
data class TwitchChannelInfoItem(
    val broadcasterId: String,
    val broadcasterLogin: String,
    val broadcasterName: String,
    val broadcasterLanguage: String = "",
    val gameId: String = "",
    val gameName: String = "",
    val title: String = "",
)

@Serializable
data class TwitchLiveStatusItem(
    val userLogin: String,
    val userId: String = "",
    val isLive: Boolean = false,
    val title: String = "",
    val gameName: String = "",
    val viewerCount: Long = 0L,
    val thumbnailUrl: String = "",
    val language: String = "",
)

@Serializable
data class TwitchWorkerHealth(
    val ok: Boolean = false,
    val credentialsConfigured: Boolean = false,
    val embedHost: String = "",
)

data class TwitchEmbedQuality(
    val group: String,
    val name: String,
)

enum class TwitchEmbedPlayState(val labelZh: String) {
    INITIALIZING("正在加载官方播放器…"),
    READY_WAITING_PLAY("播放器已就绪，点击画面播放"),
    PLAYING("正在播放"),
    PAUSED("已暂停"),
    OFFLINE("主播当前未开播"),
    ENDED("直播已结束"),
    ERROR("播放器加载失败"),
}

data class TwitchChatEmoteSpan(
    val emoteId: String,
    val startIndex: Int,
    val endIndex: Int,
) {
    val imageUrl: String
        get() = "https://static-cdn.jtvnw.net/emoticons/v2/$emoteId/default/dark/1.0"
}

data class TwitchChatMessage(
    val id: String,
    val userName: String,
    val text: String,
    val translatedText: String = "",
    val colorRgb: Int = 0xFF9146FF.toInt(),
    val badges: List<String> = emptyList(),
    val emotes: List<TwitchChatEmoteSpan> = emptyList(),
    val receivedAtMs: Long = System.currentTimeMillis(),
)

class TwitchApiException(
    val httpCode: Int,
    val errorCode: String,
    override val message: String,
) : Exception(message)
