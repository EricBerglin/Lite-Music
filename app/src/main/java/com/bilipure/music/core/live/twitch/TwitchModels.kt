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
    READY("播放器已就绪"),
    WAITING_USER("等待点击画面播放"),
    BUFFERING("正在缓冲…"),
    PLAYING("正在播放"),
    PAUSED("已暂停"),
    BLOCKED("播放受限，请点击播放或静音起播"),
    STALL("播放停滞，正在重试…"),
    OFFLINE("主播当前未开播"),
    ENDED("直播已结束"),
    ERROR("播放器加载失败"),
}

enum class TwitchEmbedStartMode(
    val id: String,
    val labelZh: String,
    val autoplay: Boolean,
    val muted: Boolean,
) {
    /** Scheme B: official muted autoplay (user taps to unmute); falls back to user tap if blocked. */
    MUTED_AUTOPLAY("muted_autoplay", "静音起播模式", autoplay = true, muted = true),

    /** Scheme A: manual user tap inside official Twitch player with audio enabled. */
    MANUAL_CLICK("manual_click", "兼容手动模式", autoplay = false, muted = false),
}

/**
 * User-selectable Twitch quality preference (persisted in AppPreferences):
 * - AUTO (default): Twitch native ABR + conservative step-down/step-up
 * - SMOOTH_FIRST: prefers 360p/480p from real available qualities
 * - BALANCED: prefers 720p 30FPS from real available qualities
 * - HD_FIRST: prefers 1080p (or highest available) when network healthy
 * - MANUAL: user explicitly chose a specific stream quality — NEVER overridden!
 */
enum class TwitchQualityPreference(
    val id: String,
    val labelZh: String,
    val queryParam: String,
) {
    AUTO("auto", "智能自动（推荐）", "auto"),
    SMOOTH_FIRST("smooth", "流畅优先（360P/480P）", "smooth"),
    BALANCED("balanced", "均衡模式（720P 30FPS）", "balanced"),
    HD_FIRST("hd", "高清优先（1080P）", "hd"),
    MANUAL("manual", "手动选择", "auto");

    companion object {
        fun fromId(raw: String?): TwitchQualityPreference =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: AUTO
    }
}

/**
 * User-selectable Twitch audio startup policy (persisted in AppPreferences):
 * - REMEMBER_LAST (default): remembers last mute state (first-time defaults to UNMUTED!)
 * - ALWAYS_UNMUTED: always starts with audio enabled
 * - ALWAYS_MUTED: always starts muted
 */
enum class TwitchAudioPreference(
    val id: String,
    val labelZh: String,
) {
    REMEMBER_LAST("remember_last", "记住上次声音状态"),
    ALWAYS_UNMUTED("always_unmuted", "默认开启声音"),
    ALWAYS_MUTED("always_muted", "默认静音");

    fun resolveInitialMuted(lastMuted: Boolean): Boolean = when (this) {
        ALWAYS_UNMUTED -> false
        ALWAYS_MUTED -> true
        REMEMBER_LAST -> lastMuted
    }

    companion object {
        fun fromId(raw: String?): TwitchAudioPreference =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: REMEMBER_LAST
    }
}

/**
 * Conservative playback recovery state machine (explicitly guards official ad transitions!).
 */
enum class TwitchRecoveryState(val labelZh: String) {
    NORMAL("正常播放"),
    BRIEF_BUFFERING("短暂缓冲"),
    SUSPECTED_STALL("疑似停滞"),
    CONFIRMED_STALL("确认停滞"),
    RECOVERING("恢复播放中"),
    RECOVERY_FAILED("恢复失败");

    companion object {
        fun fromWire(raw: String?): TwitchRecoveryState =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: NORMAL
    }
}

@Serializable
data class TwitchAccountProfile(
    val userId: String,
    val login: String,
    val displayName: String,
    val profileImageUrl: String = "",
    val description: String = "",
)

@Serializable
data class TwitchStoredSession(
    val profile: TwitchAccountProfile,
    val accessToken: String,
    val refreshToken: String = "",
    val expiresAtMs: Long = 0L,
    val scopes: List<String> = emptyList(),
)

@Serializable
data class TwitchFollowedChannel(
    val broadcasterId: String,
    val broadcasterLogin: String,
    val broadcasterName: String,
    val followedAt: String = "",
    val isLive: Boolean = false,
    val liveTitle: String = "",
    val gameId: String = "",
    val gameName: String = "",
    val viewerCount: Long = 0L,
    val language: String = "",
    val thumbnailUrl: String = "",
    val avatarUrl: String = "",
)

/**
 * Complete T0–T7 live room startup latency telemetry (all values in ms relative to T0 room click).
 */
data class TwitchStartupTimings(
    val t0ClickMs: Long = System.currentTimeMillis(),
    val t1PageAppearMs: Long? = null,
    val t2WebViewReadyMs: Long? = null,
    val t3PageLoadedMs: Long? = null,
    val t4SdkReadyMs: Long? = null,
    val t5PlayMs: Long? = null,
    val t6PlayingMs: Long? = null,
    val t7FirstStatsMs: Long? = null,
    val usedPrewarmedWebView: Boolean = false,
) {
    fun formatSummary(): String {
        val parts = mutableListOf<String>()
        parts += if (usedPrewarmedWebView) "预热命中" else "冷创建"
        t2WebViewReadyMs?.let { parts += "T2=${it}ms" }
        t3PageLoadedMs?.let { parts += "T3=${it}ms" }
        t4SdkReadyMs?.let { parts += "T4=${it}ms" }
        t6PlayingMs?.let { parts += "首帧T6=${it}ms" }
        t7FirstStatsMs?.let { parts += "稳定T7=${it}ms" }
        return parts.joinToString(" · ")
    }
}

data class TwitchPlayerDiagnostics(
    val state: TwitchEmbedPlayState = TwitchEmbedPlayState.INITIALIZING,
    val recoveryState: TwitchRecoveryState = TwitchRecoveryState.NORMAL,
    val lastEvent: String = "",
    val isMuted: Boolean = false,
    val isPaused: Boolean = true,
    val viewportWidthPx: Int = 0,
    val viewportHeightPx: Int = 0,
    val iframeWidthPx: Int = 0,
    val iframeHeightPx: Int = 0,
    val workerPageVersion: Int = 1,
    val errorDetail: String = "",
    val adOrTransitionActive: Boolean = false,
    val autoSwitchCount: Int = 0,
    val stutterReason: String = "",
    val videoResolution: String = "",
    val fps: Int = -1,
    val playbackRateKbps: Int = -1,
    val bufferSizeSec: Double = -1.0,
    val skippedFrames: Int = -1,
    val codecs: String = "",
    val stutterCount: Int = 0,
    val totalStutterMs: Long = 0L,
) {
    /**
     * Generates a strictly sanitized diagnostic text block (ZERO tokens, cookies, signed URLs, or secrets).
     */
    fun buildSanitizedReport(channelLogin: String, timings: TwitchStartupTimings): String = buildString {
        appendLine("MikuMiku Twitch 播放诊断（已脱敏）")
        appendLine("频道: $channelLogin")
        appendLine("播放状态: ${state.labelZh} / 恢复状态: ${recoveryState.labelZh}")
        appendLine("声音状态: ${if (isMuted) "静音" else "有声"} | 广告/切流保护: ${if (adOrTransitionActive) "是" else "否"}")
        appendLine("当前分辨率: ${videoResolution.ifBlank { "未知" }}")
        appendLine("当前帧率: ${if (fps >= 0) "$fps FPS" else "未知"}")
        appendLine("视频码率: ${if (playbackRateKbps >= 0) "$playbackRateKbps kbps" else "未知"}")
        appendLine("缓冲时长: ${if (bufferSizeSec >= 0.0) String.format(java.util.Locale.US, "%.1fs", bufferSizeSec) else "未知"}")
        appendLine("累计掉帧: ${if (skippedFrames >= 0) "$skippedFrames" else "未知"}")
        if (codecs.isNotBlank()) appendLine("解码格式: $codecs")
        appendLine("首帧耗时: ${timings.t6PlayingMs?.let { "${it}ms" } ?: "未完成"} (${timings.formatSummary()})")
        appendLine("卡顿次数: $stutterCount | 累计卡顿时间: ${totalStutterMs}ms | 自动切档: $autoSwitchCount 次")
        appendLine("视口/播放器尺寸: ${viewportWidthPx}x${viewportHeightPx} / ${iframeWidthPx}x${iframeHeightPx}")
        appendLine("Worker 播放器版本: v$workerPageVersion")
        if (errorDetail.isNotBlank()) appendLine("错误摘要: $errorDetail")
    }.trimEnd()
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
