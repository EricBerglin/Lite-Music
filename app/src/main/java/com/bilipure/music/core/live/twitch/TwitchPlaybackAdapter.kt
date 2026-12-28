package com.bilipure.music.core.live.twitch

import com.bilipure.music.core.live.LivePlaybackMode
import java.net.URI

/**
 * Selects the legally supported, officially documented Twitch playback strategy:
 * 1. [LivePlaybackMode.OfficialEmbed] using the deployed HTTPS Cloudflare Worker `/player?channel=<login>`
 *    (which embeds official `https://player.twitch.tv/js/embed/v1.js` with valid `parent` domain).
 * 2. [LivePlaybackMode.OfficialWebPage] (`https://m.twitch.tv/<login>`) automatic fallback when
 *    embed host is not configured or WebView viewport cannot meet Twitch's 400x300 minimum embed spec.
 *
 * NEVER extracts unofficial GQL/Usher HLS URLs and NEVER forges `.m3u8` streams!
 */
object TwitchPlaybackAdapter {

    private val VALID_LOGIN_REGEX = Regex("^[a-zA-Z0-9_]{2,25}$")
    const val OFFICIAL_MIN_EMBED_WIDTH_DP = 400
    const val OFFICIAL_MIN_EMBED_HEIGHT_DP = 300

    fun isValidChannelLogin(login: String?): Boolean =
        !login.isNullOrBlank() && VALID_LOGIN_REGEX.matches(login.trim())

    fun normalizeChannelLogin(raw: String): String =
        raw.trim().lowercase().removePrefix("@")

    fun officialChannelUrl(channelLogin: String): String {
        val clean = normalizeChannelLogin(channelLogin)
        return "https://www.twitch.tv/$clean"
    }

    fun officialMobileChannelUrl(channelLogin: String): String {
        val clean = normalizeChannelLogin(channelLogin)
        return "https://m.twitch.tv/$clean"
    }

    /**
     * Resolves the best compliant playback mode for [channelLogin].
     *
     * @param workerBaseUrl Deployed HTTPS Cloudflare Worker base URL (e.g. `https://mikumiku-twitch-worker.xxx.workers.dev`)
     * @param webViewSupportsEmbed False when device WebView is incompatible or user explicitly chooses official web fallback
     */
    fun resolvePlaybackMode(
        channelLogin: String,
        workerBaseUrl: String = TwitchApiService.DEFAULT_OFFICIAL_WORKER_URL,
        webViewSupportsEmbed: Boolean = true,
        startMode: TwitchEmbedStartMode = TwitchEmbedStartMode.MUTED_AUTOPLAY,
        qualityPreference: TwitchQualityPreference = TwitchQualityPreference.AUTO,
        initialMuted: Boolean = startMode.muted,
    ): LivePlaybackMode {
        val cleanLogin = normalizeChannelLogin(channelLogin)
        val officialUrl = officialChannelUrl(cleanLogin)
        if (!isValidChannelLogin(cleanLogin)) {
            return LivePlaybackMode.OfficialWebPage(
                channelLogin = cleanLogin,
                officialChannelUrl = officialUrl,
                fallbackReason = "频道名称格式异常，已切换至官方网页模式",
            )
        }
        val cleanBase = TwitchApiService.resolveEffectiveWorkerUrl(workerBaseUrl)
        if (!webViewSupportsEmbed || !cleanBase.startsWith("https://", ignoreCase = true)) {
            val reason = if (!cleanBase.startsWith("https://", ignoreCase = true)) {
                "当前自定义服务地址非 HTTPS，已自动使用 Twitch 官方移动网页播放"
            } else {
                "当前窗口不支持嵌入式播放器，已切换至官方网页模式"
            }
            return LivePlaybackMode.OfficialWebPage(
                channelLogin = cleanLogin,
                officialChannelUrl = officialMobileChannelUrl(cleanLogin),
                fallbackReason = reason,
            )
        }
        val host = runCatching { URI(cleanBase).host.orEmpty() }.getOrDefault("")
        if (host.isBlank()) {
            return LivePlaybackMode.OfficialWebPage(
                channelLogin = cleanLogin,
                officialChannelUrl = officialMobileChannelUrl(cleanLogin),
                fallbackReason = "服务端域名无效，已切换至官方网页模式",
            )
        }
        val qParam = if (qualityPreference == TwitchQualityPreference.AUTO || qualityPreference == TwitchQualityPreference.MANUAL) {
            ""
        } else {
            "&qpref=${qualityPreference.queryParam}"
        }
        val query = "channel=$cleanLogin&autoplay=${startMode.autoplay}&muted=$initialMuted$qParam"
        return LivePlaybackMode.OfficialEmbed(
            channelLogin = cleanLogin,
            embedUrl = "$cleanBase/player?$query",
            parentDomain = host,
            officialChannelUrl = officialUrl,
        )
    }

    fun parseChannelLoginFromInput(rawInput: String): String? {
        val clean = rawInput.trim()
        if (clean.isBlank()) return null
        if (clean.startsWith("@")) {
            val handle = clean.drop(1).trim()
            if (isValidChannelLogin(handle)) return handle.lowercase()
        }
        val urlRegex = Regex("""(?:https?://)?(?:www\.|m\.)?twitch\.tv/([a-zA-Z0-9_]{2,25})(?:[/?#].*)?$""", RegexOption.IGNORE_CASE)
        urlRegex.find(clean)?.groupValues?.getOrNull(1)?.let { return it.lowercase() }
        return null
    }
}
